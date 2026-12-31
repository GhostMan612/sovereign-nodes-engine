#!/usr/bin/env python3
"""UltraDooM physical-stitch cluster planner + automap/secret masking prototype.

Clean-room, original code. No WAD payload, no geometry: inputs are census
counts and seam metadata only. This is the reference logic to port into the
engine (Kotlin) once Glenn approves the rules in PLAN.md; it is not wired
into PR #11.

Two halves:
  1. Masking: decide, per linedef, whether the automap may draw it in a
     physically stitched cluster (several former maps in one lump).
  2. Planner/validator: greedily form maximal contiguous clusters under
     hard breaks and budgets, and validate a cluster plan against the
     stitch gates (secret/boss/bridge breaks, vista rules, mask coverage).
"""
from __future__ import annotations

import json
import sys
from dataclasses import dataclass, field
from enum import Enum

# --- Vanilla linedef flags (public map-format facts, values only) ----------
ML_BLOCKING = 0x0001
ML_BLOCKMONSTERS = 0x0002
ML_TWOSIDED = 0x0004
ML_SECRET = 0x0020        # draw as one-sided wall on automap
ML_SOUNDBLOCK = 0x0040
ML_DONTDRAW = 0x0080      # never on automap
ML_MAPPED = 0x0100        # always on automap

# --- Budgets (assumed caps pending BLOCKMAP/visplane measurement) ----------
MAX_CLUSTER_LINEDEFS = 10_000     # SIGIL subcluster cap from Ops design
MAX_INDEX = 32_767                # signed 16-bit index ceiling used in design
COORD_LIMIT = 32_768              # signed 16-bit coordinate ceiling
MIN_PHYSICAL_SCORE = 70           # seam-atlas score floor for a graft
VOID_GAP = 512                    # units of void between former maps in a lump


# ===========================================================================
# 1. Automap / secret masking
# ===========================================================================

class OriginState(Enum):
    UNENTERED = "unentered"   # former map not yet crossed into
    ACTIVE = "active"         # player currently inside it
    VISITED = "visited"       # entered before, player elsewhere in cluster


@dataclass(frozen=True)
class Line:
    id: int
    origin: str                       # former-map id, or "SEAM:<a>><b>"
    flags: int = 0
    seen: bool = False                # legitimately mapped (walked/sighted)
    seen_via_vista: bool = False      # sighted only through a vista aperture
    bounds_secret: str | None = None  # secret-sector id this line borders
    secret_interior: str | None = None  # secret-sector id this line is inside
    seam_role: str = "none"           # none|corridor|vista_aperture|threshold


@dataclass
class MaskState:
    """Everything the automap is allowed to know. Persisted in the save."""
    origin_state: dict[str, OriginState] = field(default_factory=dict)
    current_origin: str = ""
    computer_map_origins: set[str] = field(default_factory=set)  # scoped!
    secrets_entered: set[str] = field(default_factory=set)
    secrets_credited: set[str] = field(default_factory=set)
    seams_approached: set[str] = field(default_factory=set)  # seam origin ids
    iddt: int = 0  # 0 off, 1 lines, 2 lines+things. Dev cheat; taints run.

    def entered(self, origin: str) -> bool:
        return self.origin_state.get(origin, OriginState.UNENTERED) \
            is not OriginState.UNENTERED


@dataclass(frozen=True)
class Draw:
    draw: bool
    style: str   # hidden|wall|two-sided|secret-disguised|connector|grey|dev
    reason: str


HIDE = lambda r: Draw(False, "hidden", r)  # noqa: E731


def mark_seen(line: Line, via: str, state: MaskState) -> Line:
    """Record a sighting. Vista sightings never map far-side geometry.

    via: "walk" | "sight" | "vista". Returns the (possibly unchanged) line.
    This is the load-bearing rule: without it, looking through a vista
    window silently maps the next former map (and any secret in frame).
    """
    if via == "vista":
        if line.origin != state.current_origin or line.secret_interior:
            return Line(**{**line.__dict__, "seen_via_vista": True})
    return Line(**{**line.__dict__, "seen": True})


def visible(line: Line, state: MaskState) -> Draw:
    """Automap draw decision for one linedef. Precedence is the spec."""
    is_seam = line.origin.startswith("SEAM:")

    # Dev cheat bypasses masking but is never a campaign state (validator
    # rejects iddt>0 in a release profile; run is tainted, see PLAN.md).
    if state.iddt >= 1:
        return Draw(True, "dev", "iddt")

    # R1. Unentered former map: hide everything, no exceptions. This beats
    # ML_MAPPED (authored always-draw), a computer map picked up in another
    # former map, and any vista sighting. The single most important rule:
    # in one lump, vanilla reveal scope is the whole cluster.
    if not is_seam and not state.entered(line.origin):
        return HIDE("origin-unentered")

    # R2. Seam connector geometry draws only once its threshold has been
    # approached from the near side; before that it would announce the join
    # (and the far map's existence/direction) early.
    if is_seam:
        if line.origin not in state.seams_approached:
            return HIDE("seam-not-approached")
        if line.flags & ML_DONTDRAW:
            return HIDE("dontdraw")
        return Draw(True, "connector", "seam-approached")

    # R3. Authored never-draw wins inside an entered map.
    if line.flags & ML_DONTDRAW:
        return HIDE("dontdraw")

    # R4. Secret interior: hidden until the secret is entered -- including
    # against a computer area map. (Deliberate UltraDooM divergence from
    # vanilla grey-reveal; Classic mode keeps per-map vanilla behaviour.)
    if line.secret_interior and line.secret_interior not in state.secrets_entered:
        return HIDE("secret-interior-unentered")

    computer = line.origin in state.computer_map_origins

    # R5. Secret boundary before entry: disguised as a plain one-sided wall,
    # and only if the player could legitimately know that wall exists
    # (seen it, or computer map for this origin). Never two-sided style,
    # which would announce a space behind it.
    if line.bounds_secret and line.bounds_secret not in state.secrets_entered:
        if line.seen or computer:
            return Draw(True, "secret-disguised", "secret-boundary")
        return HIDE("secret-boundary-unseen")

    # R6. Legitimately seen: normal draw. ML_SECRET lines keep the disguise
    # even after sighting, until their secret is entered (handled in R5 for
    # tagged boundaries; this covers authored secret-flag lines generally).
    if line.seen:
        if (line.flags & ML_SECRET) and not (
                line.bounds_secret and line.bounds_secret in state.secrets_entered):
            return Draw(True, "secret-disguised", "ml-secret")
        style = "two-sided" if line.flags & ML_TWOSIDED else "wall"
        return Draw(True, style, "seen")

    # R7. Computer area map: grey reveal scoped to the origin it was picked
    # up in. It does not spill across a seam into the next former map, and
    # R4/R5 above already kept secrets out of it.
    if computer:
        if line.flags & ML_SECRET:
            return Draw(True, "secret-disguised", "computer+ml-secret")
        return Draw(True, "grey", "computer-map-origin")

    # R8. Authored always-draw, but only inside an entered origin (R1 has
    # already masked it elsewhere -- an ML_MAPPED line in the next map is
    # exactly the leak a naive merge ships).
    if line.flags & ML_MAPPED:
        return Draw(True, "wall", "ml-mapped-entered")

    # R9. Vista-only sighting is not knowledge.
    if line.seen_via_vista:
        return HIDE("vista-only")

    return HIDE("unseen")


def thing_visible(origin: str, secret: str | None, state: MaskState) -> bool:
    """Automap things exist only under IDDT-2, and even then stay masked
    by origin/secret entry in a campaign profile (dev profile may lift)."""
    if state.iddt < 2:
        return False
    if not state.entered(origin):
        return False
    if secret and secret not in state.secrets_entered:
        return False
    return True


def automap_bounds(lines: list[Line], state: MaskState,
                   coords: dict[int, tuple[int, int, int, int]],
                   margin: int = 256) -> tuple[int, int, int, int] | None:
    """Zoom/pan bounds from *revealed* lines only.

    Bounds from the whole cluster lump would leak the unentered map's
    extent and direction as empty space on the automap. Returns None when
    nothing is revealed (caller keeps follow-mode default scale).
    """
    xs, ys = [], []
    for ln in lines:
        if visible(ln, state).draw and ln.id in coords:
            x1, y1, x2, y2 = coords[ln.id]
            xs += [x1, x2]
            ys += [y1, y2]
    if not xs:
        return None
    return (min(xs) - margin, min(ys) - margin,
            max(xs) + margin, max(ys) + margin)


def enter_origin(state: MaskState, origin: str) -> None:
    """Cross a seam threshold into a former map (checkpoint point)."""
    for o, s in list(state.origin_state.items()):
        if s is OriginState.ACTIVE:
            state.origin_state[o] = OriginState.VISITED
    state.origin_state[origin] = OriginState.ACTIVE
    state.current_origin = origin


def enter_secret(state: MaskState, secret: str) -> bool:
    """Enter a secret sector. Returns True exactly once (credit event)."""
    first = secret not in state.secrets_credited
    state.secrets_entered.add(secret)
    state.secrets_credited.add(secret)
    return first


def merge_mask_states(a: MaskState, b: MaskState) -> MaskState:
    """Monotone union for backtrack-snapshot restore.

    Restoring an earlier snapshot must never un-reveal visited geometry
    nor reveal an origin the snapshot had not entered. Reveal knowledge
    only ever grows within an Operation run.
    """
    rank = {OriginState.UNENTERED: 0, OriginState.VISITED: 1,
            OriginState.ACTIVE: 2}
    origins = {}
    for o in set(a.origin_state) | set(b.origin_state):
        sa = a.origin_state.get(o, OriginState.UNENTERED)
        sb = b.origin_state.get(o, OriginState.UNENTERED)
        origins[o] = sa if rank[sa] >= rank[sb] else sb
    # Exactly one ACTIVE: the current origin of the newer state (b).
    for o in origins:
        if origins[o] is OriginState.ACTIVE and o != b.current_origin:
            origins[o] = OriginState.VISITED
    return MaskState(
        origin_state=origins,
        current_origin=b.current_origin,
        computer_map_origins=a.computer_map_origins | b.computer_map_origins,
        secrets_entered=a.secrets_entered | b.secrets_entered,
        secrets_credited=a.secrets_credited | b.secrets_credited,
        seams_approached=a.seams_approached | b.seams_approached,
        iddt=max(a.iddt, b.iddt),
    )


# ===========================================================================
# 2. Cluster planner + validator
# ===========================================================================

# Seam kinds that may never be a physical graft, whatever the atlas score.
HARD_VIRTUAL = {"secret", "secret-return", "skip", "bridge", "boss-exit",
                "master", "community", "chapter"}


@dataclass
class MapNode:
    id: str
    linedefs: int
    sectors: int = 0
    things: int = 0
    secret_map: bool = False     # whole map is a secret branch (E1M9 class)
    boss_exit: bool = False      # boss-death exit, no authored exit line
    extent: tuple[int, int] = (0, 0)  # (width, height) units, census/atlas


@dataclass
class Seam:
    src: str
    dst: str
    kind: str = "mainline"       # mainline|secret|skip|bridge|boss-exit|...
    score: int | None = None     # seam-atlas score
    vista: bool = True
    vista_target: str = "sky-landmark"  # sky-landmark|secret|master|community
    sound_blocked: bool = True
    reject_honest: bool = True
    key_reset: bool = True
    checkpoint: bool = True
    spawn_in_seam: bool = False


def seam_verdict(seam: Seam, dst: MapNode) -> tuple[str, str]:
    """('physical'|'virtual', reason). Maximal, but hard breaks win."""
    if dst.secret_map or seam.kind in HARD_VIRTUAL:
        return "virtual", f"hard-break:{seam.kind if not dst.secret_map else 'secret-map'}"
    if seam.score is not None and seam.score < MIN_PHYSICAL_SCORE:
        return "virtual", f"score {seam.score} < {MIN_PHYSICAL_SCORE} (demote)"
    return "physical", "maximal graft"


def plan_clusters(maps: list[MapNode], seams: list[Seam],
                  budget: int = MAX_CLUSTER_LINEDEFS) -> list[dict]:
    """Greedy maximal contiguous clusters along the mainline order.

    `maps` is play order including secret branches; `seams` joins them.
    A cluster grows while the joining seam verdicts physical and the
    linedef budget holds. Boss-exit maps terminate a cluster (virtual
    out) and, by default, are not grafted into from the front either:
    the arena must not be vista/automap/sound revealed before entry
    (demotion gate, PLAN.md D2 -- Glenn call).
    """
    by_id = {m.id: m for m in maps}
    seam_by_pair = {(s.src, s.dst): s for s in seams}
    clusters: list[dict] = []
    cur: list[str] = []
    cur_lines = 0

    def flush(reason: str):
        nonlocal cur, cur_lines
        if cur:
            clusters.append({"maps": list(cur), "linedefs": cur_lines,
                             "closed_by": reason})
        cur, cur_lines = [], 0

    for i, m in enumerate(maps):
        if m.secret_map:
            flush("secret-branch")
            clusters.append({"maps": [m.id], "linedefs": m.linedefs,
                             "closed_by": "virtual-secret (never in a lump)",
                             "virtual_only": True})
            continue
        if cur:
            prev = by_id[cur[-1]]
            seam = seam_by_pair.get((prev.id, m.id))
            if seam is None:
                flush("no-seam-data")
            else:
                verdict, why = seam_verdict(seam, m)
                if m.boss_exit:
                    verdict, why = "virtual", "boss-arena inbound demoted (D2)"
                if verdict == "virtual":
                    flush(why)
                elif cur_lines + m.linedefs > budget:
                    flush(f"budget {cur_lines}+{m.linedefs} > {budget}")
        cur.append(m.id)
        cur_lines += m.linedefs
        if m.boss_exit:
            flush("boss-exit virtual out")
    flush("end-of-operation")
    return clusters


def validate_plan(maps: list[MapNode], seams: list[Seam],
                  clusters: list[dict], profile: dict | None = None) -> list[str]:
    """Return a list of gate failures; empty means the plan may be baked."""
    profile = profile or {}
    errs: list[str] = []
    by_id = {m.id: m for m in maps}

    # Masking profile gates: a stitched lump without these leaks by design.
    for key in ("origin_tags_complete", "computer_map_scoped_to_origin",
                "vista_mapped_suppression", "secret_interior_masked",
                "automap_bounds_from_revealed_only",
                "unentered_thinkers_dormant"):
        if not profile.get(key, False):
            errs.append(f"MASK: profile missing {key}")
    if profile.get("iddt_in_release", False):
        errs.append("MASK: IDDT enabled in release profile")

    seen_maps: list[str] = []
    for c in clusters:
        ids = c["maps"]
        seen_maps += ids
        total = sum(by_id[i].linedefs for i in ids)
        if total != c.get("linedefs"):
            errs.append(f"CLUSTER {ids}: linedef total {c.get('linedefs')} "
                        f"!= census sum {total}")
        if len(ids) > 1:
            if total > MAX_CLUSTER_LINEDEFS:
                errs.append(f"CLUSTER {ids}: {total} linedefs over "
                            f"{MAX_CLUSTER_LINEDEFS} assumed cap")
            for i in ids:
                if by_id[i].secret_map:
                    errs.append(f"CLUSTER {ids}: secret map {i} physically "
                                f"present (automap/secret leakage)")
                if by_id[i].boss_exit:
                    errs.append(f"CLUSTER {ids}: boss-exit map {i} grafted "
                                f"(arena reveal / death-exit seam)")
            # Shelf-packing extent: widths + void gaps must fit int16 span.
            span = sum(by_id[i].extent[0] for i in ids) \
                + VOID_GAP * (len(ids) - 1)
            if span > 2 * COORD_LIMIT:
                errs.append(f"CLUSTER {ids}: packed x-span {span} exceeds "
                            f"int16 coordinate span {2 * COORD_LIMIT}")
            # Tag renumber blocks: +1000 per former map, seam machinery
            # 60000+, tag 0 stays 0 -- blocks must not collide.
            blocks = [(n * 1000, n * 1000 + 999) for n in range(len(ids))]
            if blocks and blocks[-1][1] >= 60000:
                errs.append(f"CLUSTER {ids}: tag blocks reach seam range")

    if sorted(seen_maps) != sorted(by_id):
        errs.append(f"COVERAGE: clustered {sorted(seen_maps)} != "
                    f"operation {sorted(by_id)} (map dropped or duplicated)")

    for s in seams:
        dst = by_id.get(s.dst)
        if dst is None:
            errs.append(f"SEAM {s.src}->{s.dst}: unknown destination")
            continue
        verdict, _ = seam_verdict(s, dst)
        same_cluster = any(s.src in c["maps"] and s.dst in c["maps"]
                           and len(c["maps"]) > 1 for c in clusters)
        if same_cluster and verdict == "virtual":
            errs.append(f"SEAM {s.src}->{s.dst}: grafted but verdict virtual "
                        f"({s.kind})")
        if s.kind in ("secret", "secret-return", "master", "community") \
                and s.vista:
            errs.append(f"SEAM {s.src}->{s.dst}: vista on {s.kind} seam "
                        f"(secret never previewed)")
        if s.vista and s.vista_target in ("secret", "master", "community"):
            errs.append(f"SEAM {s.src}->{s.dst}: vista targets "
                        f"{s.vista_target}")
        if verdict == "physical" or same_cluster:
            if not s.sound_blocked:
                errs.append(f"SEAM {s.src}->{s.dst}: no sound-block pair "
                            f"(first shot wakes next map)")
            if not s.reject_honest:
                errs.append(f"SEAM {s.src}->{s.dst}: REJECT not honest "
                            f"across origins")
        if not s.key_reset:
            errs.append(f"SEAM {s.src}->{s.dst}: keys not reset")
        if not s.checkpoint:
            errs.append(f"SEAM {s.src}->{s.dst}: no destination checkpoint")
        if s.spawn_in_seam:
            errs.append(f"SEAM {s.src}->{s.dst}: director spawn in seam")
    return errs


def load_plan(path: str) -> tuple[list[MapNode], list[Seam], dict]:
    with open(path) as f:
        raw = json.load(f)
    maps = [MapNode(**{**m, "extent": tuple(m.get("extent", (0, 0)))})
            for m in raw["maps"]]
    seams = [Seam(**s) for s in raw["seams"]]
    return maps, seams, raw.get("profile", {})


def main(argv: list[str]) -> int:
    if len(argv) != 2:
        print("usage: stitch_mask.py <plan.json>", file=sys.stderr)
        return 2
    maps, seams, profile = load_plan(argv[1])
    clusters = plan_clusters(maps, seams)
    for c in clusters:
        tag = "VIRTUAL-ONLY" if c.get("virtual_only") else \
            ("CLUSTER" if len(c["maps"]) > 1 else "SINGLETON")
        print(f"{tag:12s} {'+'.join(c['maps']):28s} "
              f"{c['linedefs']:6d} linedefs  closed_by={c['closed_by']}")
    errs = validate_plan(maps, seams, clusters, profile)
    if errs:
        print("\nVALIDATION FAILED:")
        for e in errs:
            print(f"  - {e}")
        return 1
    print("\nVALIDATION PASS: all stitch/masking gates hold for this plan.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
