#!/usr/bin/env python3
"""Deterministic auto-stitcher batch compiler (Round 28, lane A).

Compiles the 196-map campaign census (175 chapter maps + 21 secret
branches, mirroring Campaign.kt) into 30 Operation manifests with
GREEN / YELLOW / RED seam buckets and an exact audit rule + reason
for every seam whose graft is denied or deferred.

Partition rule (deterministic, no hand list beyond the proven
Op1-Op3 roster and the R63 design Op5 roster): Op1 =
E1M1..E1M5+E1M9, Op2 = E1M6..E1M8+E2M1..E2M4, Op3 =
E2M5..E2M9+E3M1+E3M2 exactly as the existing stitch plans;
Op4 = E3M3..E3M8 with E3M9 inline after its host E3M6 (R61);
Op5 = E4M1,E4M2,E4M9,E4M3..E4M6 (operations-design roster,
Glenn approved R63; E4M9 inline after its host E4M2), OP06 =
E4M7+E4M8, the E4 remainder. (Design Op6 also carries SIGIL
E5M1-E5M4; adopting that here would
renumber every downstream Operation and drop the 30-Operation
total, so it stays a separate partition call -- E5/E6 keep
their balanced split.) Every remaining chapter segment is
split into ceil(n/7) Operations of balanced size (differ by
at most one, larger first), in route order with verified
secret legs inline (E1-E6 and the 32-map
MAP15->MAP31->MAP32->MAP16 legs from CampaignMaps). Branch maps
attach to their host map's Operation, so each of the 196 maps is
in exactly one manifest. Except Op5 (the R63 design roster
above), Op4 and Op6-Op30 are this compiler's generated
partition, NOT a transcription of any external Ops 4-30 document.

Bucket contract (fail-closed; mirrors ClusterPlan hard breaks and
SeamCorridor.planSeam gates):
  GREEN  mainline seam whose supplied census geometry passes every
         gate (exactly one inert trigger, one-sided vertical on the
         source east edge, aligned destination west-edge entry wall,
         floor step, clearance, non-secret portal, unsplit seg,
         void gap, entry sector) and whose cluster linedef/span
         caps are proven from supplied census counts.
  YELLOW mainline seam that may graft but is unverified: geometry,
         linedef census, or extents missing. Host-driven fallback
         until a real-pack census audit supplies them.
  RED    graft denied by rule: hard break (secret / secret-return /
         chapter / bridge / boss-exit / master branch),
         Operation boundary, a failed geometry gate, seam score
         below the planner floor, or a cluster cap exceeded.
  Skip seams (R49, Glenn 22 Dec 2026 lifted H-SKIP): the normal
  exit of a verified secret host past its secret map
  (E1M3->E1M4, E2M5->E2M6, E3M6->E3M7, E4M2->E4M3,
  E5M6->E5M7, E6M3->E6M4, MAP15->MAP16 in
  DOOM2/PLUTONIA/TNT)
  is ordinary mainline progression, not a hard break. It buckets
  exactly like a mainline seam -- same geometry gates, score
  floor, cluster caps, Operation-boundary denial -- and may
  cluster_join host and return map into one mainline cluster.
  The secret leg and its return stay hard breaks (H-SECRET /
  H-SECRET-RETURN, verbatim), the secret map stays a singleton
  cluster, never co-resident, and the return arrival stays
  virtual: secrecy is protected by those two breaks, not by
  splitting the mainline. Only verified SECRET_LEGS hosts get a
  skip seam; a nested secret host (MAP31) has none, its normal
  exit is the secret-return. Kind stays "skip" for audit.
  YELLOW-AIRLOCK (R29) graft denied/deferred but a host-assisted
         void airlock is census-proven (airlock_proven): one
         chosen trigger assembly, non-secret front/entry sectors,
         headroom, thing-free void rectangle. Explicitly NOT
         GREEN and never a graft claim; denials[] keeps the exact
         graft denial rules. Every seam also carries
         fallback_mode graft|airlock|host. R31: a seam score
         below the graft planner floor (S-SCORE) no longer
         pre-empts a census-proven airlock -- the score gates
         the graft, not the host-assisted crossing; hard
         breaks, Operation boundaries, and cluster caps still
         stay RED (never co-resident, never airlocked).
  Trigger assemblies (R30/R31, same grouping rule as the engine
  for official-pack re-census): trigger_assembly_grouping is
  "single" | "collinear-contiguous" (contiguous segments, same
  special/kind, one sector common to the wall) |
  "closed-perimeter" (one closed simple perimeter, same
  special/kind, same front sector, backs may differ) |
  "contiguous-chain" (R31: one open simple path turning a
  corner, same special/kind, same front sector, backs may
  differ) | "unified-all" (R34: explicit choice of ALL
  distinct assemblies as one trigger set -- every normal
  exit on the seam leads to the same next map, airlock
  fires on any segment; requires trigger_assembly_choice,
  assemblies > 1, segments == trigger_count). A multi-segment chosen
  assembly (trigger_assembly_segments > 1, or grouping other
  than "single") is airlock-at-best: G-TRIGGER-ASSEMBLY denies
  the graft, so GREEN stays true-graft-only (exactly one chosen
  segment). Distinct assemblies without an explicit choice can
  neither graft nor airlock, whatever airlock_proven claims.
  Airlock front headroom evidence (R38 schema /8;
  min-only /7 R37): geometry.airlock_front_min_headroom
  and geometry.airlock_trigger_min_unit_max_headroom
  (both required): the first is the minimum ceiling-floor
  over every chosen-assembly front sector and every
  sector-special-11 trigger sector; the second is the
  minimum over trigger units (one chosen assembly, or
  one sector-11 trigger sector) of that unit's maximum
  ceiling-floor (-1/-1 when no such sector resolves;
  unit value < pool minimum is inconsistent census and
  fails closed). Two gates, mirroring SeamCorridor:
  true graft stays strict -- pool minimum below
  MIN_CLEARANCE (56 = player height) denies the graft
  with G-FRONT-HEADROOM, GREEN true-graft-only. The void
  airlock ceiling is synthesized up to inherited
  floor + 56 (void sector only), so airlock standability
  is a per-trigger-unit existence proof: unit value
  below 56 (some chosen exit has every front/trigger
  sector below 56, the final-4 shape) denies the airlock
  with
  A-AIRLOCK-HEADROOM however airlock_proven claims --
  RED/host, synthesized ceiling never manufactures
  trigger reachability, dynamic-sector motion unproven.
  Absent evidence is missing geometry, never assumed.
  Adjacent-standable switch-reach (R77 schema /9, final-4
  lane): the recessed exit-switch alcove shape -- front
  sector static below 56, player presses the S1 switch
  from the standable neighbour (host proximity <= 48,
  use range 64), never entering the front sector. The
  R39 dynamic-sector premise is disproven on the final-4
  lumps (tag 0, no movers, headroom never rises).
  geometry.airlock_adjacent_reach_units (optional) lists
  one unit per chosen assembly: trigger_kind "switch",
  front_headroom (unit max), alcove_static (tag 0 or
  mover inventory proves no competing mover; teleport
  tags resolved, unknown specials deny -- producer
  fact), neighbour_headroom >= 56, neighbour_secret
  false, opening_impassable false, opening_width >= 32,
  alcove_depth + player radius 16 <= 48, and entry_path
  "sector-graph" (formal path proof) or "reviewed-choice"
  (explicit reviewed substitute) -- "unproven" never
  converts. R78 audit trail: "reviewed-choice" must carry
  entry_path_evidence, a non-empty string recording the
  Glenn decision reference (board/chat/date); a bare
  reviewed-choice is unauditable and fails closed. The
  field is optional otherwise and validated as a
  non-empty string when present (schema /9 compatible:
  no other unit field changes). A unit also passes by standability alone
  (front_headroom >= 56, the unified-all second unit).
  Every unit must pass, unit count must equal the
  assembly count, sector triggers must be zero, and
  min(front_headroom) must equal the unit min-of-max
  fact. Conversion is YELLOW-AIRLOCK at best:
  G-FRONT-HEADROOM is retained, GREEN stays
  true-graft-only. R79 reviewed-choice conversion:
  Glenn said "You decide" 29 Dec 2026; Phoenix call
  recorded as FINAL4_REVIEWED_CHOICE_EVIDENCE below --
  the outside-git producer emits reviewed-choice units
  carrying that exact evidence string on the final-4
  (DOOM2 MAP22>MAP23, TNT MAP04>MAP05, MAP20>MAP21,
  MAP26>MAP27), converting them RED -> YELLOW-AIRLOCK
  and dropping the host-driven shortcut for those
  seams. Expected re-census against the R71 baseline
  (GREEN 0 / YELLOW-AIRLOCK 116 / RED 112, denials
  791): GREEN 0 / YELLOW-AIRLOCK 120 / RED 108 (all
  structural), denials 787 (-4: only A-AIRLOCK-
  HEADROOM drops per seam; G-FRONT-HEADROOM is
  retained in the YELLOW-AIRLOCK denials[] as the
  graft denial, verified on the synthetic final-4
  shapes -- the red112 report's -8 double-counted
  the retained G- denial).
  Without the evidence string the same units stay
  RED/host -- authored completability is never
  assumed, and a bare reviewed-choice never converts.
  Sector-special-11 triggers (R36 schema /6, mirroring R35):
  geometry.sector_exit_triggers (required) counts authored
  damaging-exit sectors (special 11) in the source map. Any
  sector trigger denies the true graft (G-SECTOR-TRIGGER: no
  authored portal line to cut), airlock at best, GREEN stays
  true-graft-only. A sector-only seam (0 trigger lines, 0
  assemblies, grouping "sector-exit", segments 0) resolves
  with no choice (or the trivial unified choice); a single
  assembly beside sector triggers resolves unchosen; several
  assemblies beside sector triggers resolve only under the
  unified-all choice, which covers both -- an explicit
  single-assembly choice does not cover sector triggers and
  fails closed. Absent sector facts are missing geometry
  (YELLOW/host), never assumed zero.
Every YELLOW/RED seam carries denials[] with a stable rule id, a
human reason, and the evidence values the rule saw. GREEN seams
carry an empty denials list. Nothing here claims a graft happened:
GREEN means "eligible for SeamCorridor.graft to attempt", and the
default built-in census (no geometry) yields zero GREEN by design.

Input census (optional, real-pack opt-in, kept outside git): JSON
{"maps": [{"id", "linedefs", "width", "height"}...],
 "seams": [{"src", "dst", "seam_score", "geometry": {...}}...]}
Unknown maps/seams/fields, duplicates, and wrong types fail closed.
CI runs synthetic fixtures only; no WAD/music payload is read.

Usage:
  auto_stitch.py compile [--census FILE] --out DIR [--force]
  auto_stitch.py check --out DIR
"""
import hashlib
import json
import math
import os
import sys

SCHEMA = "sovereign-nodes-engine/auto-stitch/9"
MAX_OP_ROUTE_MAPS = 7
MAX_CLUSTER_LINEDEFS = 65_535      # ClusterPlan measured cap (R36:
                                   # u16 linedef-index ceiling, bake
                                   # measured at 42718 and 65535)
COORD_SPAN_LIMIT = 65_536          # int16 coordinate span
VOID_GAP = 512                     # StitchBake shelf void
SEAM_SCORE_FLOOR = 70              # stitch PLAN planner floor
# SeamCorridorOptions defaults.
PORTAL_WIDTH = 128
MIN_STUB = 32
MIN_GAP = 256
MAX_FLOOR_STEP = 24
# = Simulator.PLAYER_HEIGHT: playsim rejects headroom strictly
# below 56, so 56 fits / 55 does not (R35 headroom lane;
# pre-R35 64 was +8 margin no consumer needed).
MIN_CLEARANCE = 56

# Campaign.kt chapters, in locked story order: (id, title, mapCount).
CHAPTERS = [
    ("E1", "Knee-Deep in the Dead", 9),
    ("E2", "The Shores of Hell", 9),
    ("E3", "Inferno", 9),
    ("E4", "Thy Flesh Consumed", 9),
    ("E5", "SIGIL", 9),
    ("E6", "SIGIL II", 9),
    ("DOOM2", "Doom II: Hell on Earth", 32),
    ("NRFTL", "No Rest for the Living", 9),
    ("PLUTONIA", "The Plutonia Experiment", 32),
    ("TNT", "TNT: Evilution", 32),
    ("RUST", "Legacy of Rust", 16),
]

# Campaign.kt secretBranches: (name, wadFile, author, hostChapter,
# hostMap, nestedIn). Host map keys use CampaignPosition.hostMapKey.
BRANCHES = [
    ("Attack", "ATTACK.WAD", "Tim Willits", "DOOM2", "MAP02", None),
    ("The Combine", "COMBINE.WAD", "Christen Klie", "DOOM2", "MAP04", None),
    ("The Catwalk", "CATWALK.WAD", "Christen Klie", "DOOM2", "MAP06", None),
    ("The Fistula", "FISTULA.WAD", "Christen Klie", "DOOM2", "MAP08", None),
    ("Subterra", "SUBTERRA.WAD", "Tom Mustaine", "DOOM2", "MAP09", None),
    ("Subspace", "SUBSPACE.WAD", "Tom Mustaine", "DOOM2", "MAP11", None),
    ("Canyon", "CANYON.WAD", "Tim Willits", "DOOM2", "MAP13", None),
    ("The Garrison", "GARRISON.WAD", "Christen Klie", "DOOM2", "MAP14", None),
    ("Paradox", "PARADOX.WAD", "Tom Mustaine", "DOOM2", "MAP17", None),
    ("Virgil's Lead", "VIRGIL.WAD", "John Anderson (Dr. Sleep)",
     "DOOM2", "MAP21", None),
    ("Minos' Judgement", "MINOS.WAD", "John Anderson (Dr. Sleep)",
     "DOOM2", "MAP22", None),
    ("Nessus", "NESSUS.WAD", "John Anderson (Dr. Sleep)",
     "DOOM2", "MAP25", None),
    ("Geryon", "GERYON.WAD", "John Anderson (Dr. Sleep)",
     "DOOM2", "MAP26", None),
    ("Vesperas", "VESPERAS.WAD", "John Anderson (Dr. Sleep)",
     "DOOM2", "MAP27", None),
    ("Mephisto's Maosoleum", "MEPHISTO.WAD", "Sverre Andre Kvernmo",
     "DOOM2", "MAP28", None),
    ("Bloodsea Keep", "BLOODSEA.WAD", "Sverre Andre Kvernmo",
     "DOOM2", "MAP29", None),
    ("The Express Elevator to Hell", "TEETH.WAD",
     "Sverre Andre Kvernmo", "NRFTL", "LEVEL4", None),
    ("Bad Dream", "TEETH.WAD", "Sverre Andre Kvernmo",
     "NRFTL", "LEVEL4", "The Express Elevator to Hell"),
    ("Black Tower", "BLACKTWR.WAD", "Sverre Andre Kvernmo",
     "PLUTONIA", "MAP29", None),
    ("Titan Manor", "MANOR.WAD", "Jim Flynn", "TNT", "MAP20", None),
    ("Trapped on Titan", "TTRAP.WAD", "Jim Flynn", "TNT", "MAP27", None),
]

# Verified secret legs only (CampaignMaps.secretLegs): chapter ->
# [(hostIndex, secretIndex, returnIndex)]. Chapters absent here
# fail closed: no secret host is invented for them.
SECRET_LEGS = {
    "E1": [(2, 8, 3)],
    "E2": [(4, 8, 5)],
    # R61: E3M6 secret exit measured, Glenn approved
    # 24 Dec 2026: E3M6->E3M9, return E3M7, skip
    # E3M6->E3M7. E3M8 hosts nothing.
    "E3": [(5, 8, 6)],
    # R63: E4M2 secret exit measured (sole special-51 line
    # in E4), Glenn approved 24 Dec 2026: E4M2->E4M9,
    # return E4M3, skip E4M2->E4M3. E4M8 hosts nothing;
    # the old E4M8>E4M9 unverified placeholder is retired.
    "E4": [(1, 8, 2)],
    # R64: E5M6 secret exit measured (special 124, the
    # SIGIL walk-over secret exit; registered EXIT_SECRET
    # in the engine and inert-not-trigger inside merged
    # lumps), Glenn approved 24 Dec 2026: E5M6->E5M9,
    # return E5M7, skip E5M6->E5M7. E5M8 hosts nothing;
    # the old E5M8>E5M9 unverified placeholder is retired.
    "E5": [(5, 8, 6)],
    # R64: E6M3 secret exit measured, Glenn approved
    # 24 Dec 2026: E6M3->E6M9, return E6M4, skip
    # E6M3->E6M4. E6M8 hosts nothing; the old E6M8>E6M9
    # unverified placeholder is retired.
    "E6": [(2, 8, 3)],
    "DOOM2": [(14, 30, 15), (30, 31, 15)],
    "PLUTONIA": [(14, 30, 15), (30, 31, 15)],
    "TNT": [(14, 30, 15), (30, 31, 15)],
}

# R49: "skip" is deliberately absent -- H-SKIP lifted (see
# module docstring). Secret / secret-return stay hard.
HARD_KIND_RULES = {
    "secret": "H-SECRET",
    "secret-return": "H-SECRET-RETURN",
    "chapter": "H-CHAPTER",
    "bridge": "H-BRIDGE",
    "boss-exit": "H-BOSS-EXIT",
    "master": "H-MASTER",
    "master-return": "H-MASTER-RETURN",
    "secret-host-unverified": "A-SECRET-HOST-UNVERIFIED",
}

GEOMETRY_FIELDS = {
    "trigger_count", "trigger_east_edge_vertical_one_sided",
    "dst_west_entry_wall", "y_overlap", "floor_step", "clearance",
    "portal_secret", "seg_unsplit", "void_gap",
    "entry_sector_resolved", "portal_width", "min_stub",
    # R29 assembly/airlock census facts (optional; absent = the
    # pre-R29 count rule and host fallback, fail closed).
    "trigger_assemblies", "trigger_assembly_choice",
    "airlock_proven",
    # R30 unified-assembly census facts: grouping proof kind and
    # the chosen assembly's segment count. Absent segment count
    # with trigger_count > 1 cannot prove a single-segment
    # graft, so GREEN fails closed to airlock/host.
    "trigger_assembly_grouping", "trigger_assembly_segments",
    # R36 sector-special-11 census fact (required, see
    # GEOMETRY_REQUIRED): count of authored damaging-exit
    # sectors in the source map.
    "sector_exit_triggers",
    # R38 airlock headroom evidence (required, see
    # GEOMETRY_REQUIRED): pool-minimum and per-trigger-
    # unit min-of-max front/trigger-sector ceiling-floor;
    # -1/-1 = no such sector resolves.
    "airlock_front_min_headroom",
    "airlock_trigger_min_unit_max_headroom",
    # R77 schema /9 adjacent-standable switch-reach units
    # (optional; absent = no adjacent proof, fail closed).
    "airlock_adjacent_reach_units",
}
# R77: one adjacent-reach unit per chosen assembly.
ADJACENT_UNIT_FIELDS = {
    "trigger_kind", "front_headroom", "alcove_static",
    "neighbour_headroom", "neighbour_secret",
    "opening_impassable", "opening_width", "alcove_depth",
    "entry_path",
}
ADJACENT_ENTRY_PATHS = {"sector-graph", "reviewed-choice",
                        "unproven"}
# R78: optional audit-trail field on a unit; required
# (non-empty string) when entry_path is "reviewed-choice".
ADJACENT_UNIT_OPTIONAL_FIELDS = {"entry_path_evidence"}
# R79: the recorded reviewed-choice decision for the
# final-4. The outside-git producer emits this exact
# string as entry_path_evidence on each low alcove unit
# of these seams; conversion is YELLOW-AIRLOCK at best
# and fail-closed without it (see module docstring).
FINAL4_REVIEWED_CHOICE_SEAMS = (
    ("DOOM2:MAP22", "DOOM2:MAP23"),
    ("TNT:MAP04", "TNT:MAP05"),
    ("TNT:MAP20", "TNT:MAP21"),
    ("TNT:MAP26", "TNT:MAP27"),
)
FINAL4_REVIEWED_CHOICE_EVIDENCE = (
    "Glenn 'You decide' 29 Dec 2026 (chat); Phoenix "
    "reviewed-choice: final-4 entry path accepted, "
    "RED->YELLOW-AIRLOCK (host shortcut dropped); "
    "adjacent-reach proof red112-2026-12-28/REPORT.md")
PLAYER_RADIUS = 16
HOST_PROXIMITY = 48       # SeamHost trigger proximity
USE_RANGE = 64            # Simulator.USE_RANGE
ASSEMBLY_GROUPINGS = {"single", "collinear-contiguous",
                      "closed-perimeter", "contiguous-chain",
                      "unified-all", "sector-exit"}
GEOMETRY_REQUIRED = [
    "trigger_count", "trigger_east_edge_vertical_one_sided",
    "dst_west_entry_wall", "y_overlap", "floor_step", "clearance",
    "portal_secret", "seg_unsplit", "void_gap",
    "entry_sector_resolved", "sector_exit_triggers",
    "airlock_front_min_headroom",
    "airlock_trigger_min_unit_max_headroom",
]


class Fail(Exception):
    pass


def lump_name(chapter, index):
    """CampaignMaps.mapName; SIGIL/NRFTL/RUST naming is assumed there."""
    if chapter in ("E1", "E2", "E3", "E4", "E5", "E6"):
        return "%sM%d" % (chapter, index + 1)
    return "MAP%02d" % (index + 1)


def finale_index(chapter, count):
    """CampaignPosition.normalFinaleIndex."""
    if chapter.startswith("E"):
        return 7
    if count == 32:
        return 29
    return count - 1


def secret_indices(chapter, count):
    if chapter.startswith("E"):
        return {8}
    if count == 32:
        return {30, 31}
    return set()


def route_indices(chapter, count):
    """Play order with verified secret legs inline after their host."""
    legs = SECRET_LEGS.get(chapter, [])
    inline_after = {}
    secret = set()
    for host, sec, _ret in legs:
        inline_after.setdefault(host, []).append(sec)
        secret.add(sec)
    route = []

    def emit(i):
        route.append(i)
        for sec in inline_after.get(i, []):
            emit(sec)  # nested leg: MAP31 hosts MAP32

    for i in range(count):
        if i not in secret:
            emit(i)
    return route


def build_roster():
    """All 196 maps: chapter maps in route order, then branches."""
    maps = {}
    chapter_route = {}
    for chapter, _title, count in CHAPTERS:
        fin = finale_index(chapter, count)
        secrets = secret_indices(chapter, count)
        hosts = {h for h, _s, _r in SECRET_LEGS.get(chapter, [])}
        route = []
        for idx in route_indices(chapter, count):
            lump = lump_name(chapter, idx)
            mid = "%s:%s" % (chapter, lump)
            role = ("secret" if idx in secrets else
                    "finale" if idx == fin else
                    "secret-host" if idx in hosts else "normal")
            maps[mid] = {
                "id": mid, "lump": lump, "chapter": chapter,
                "index": idx, "role": role,
                "linedefs": None, "width": None, "height": None,
            }
            route.append(mid)
        chapter_route[chapter] = route
    for name, wad, author, host_ch, host_map, nested in BRANCHES:
        mid = "BRANCH:%s" % name
        maps[mid] = {
            "id": mid, "lump": wad, "chapter": host_ch,
            "index": None,
            "role": "nested-branch" if nested else "branch",
            "branch_name": name, "author": author,
            "host_chapter": host_ch, "host_map": host_map,
            "nested_in": nested,
            "linedefs": None, "width": None, "height": None,
        }
    return maps, chapter_route


def balanced_chunks(seq):
    """ceil(n/7) chunks, sizes differ by <=1, larger first."""
    if not seq:
        return []
    n_ops = math.ceil(len(seq) / MAX_OP_ROUTE_MAPS)
    base, extra = divmod(len(seq), n_ops)
    chunks, pos = [], 0
    for i in range(n_ops):
        size = base + (1 if i < extra else 0)
        chunks.append(seq[pos:pos + size])
        pos += size
    return chunks


def partition_operations(chapter_route):
    """30 Operations: Op1-Op3 + design Op5 exact; Op4/OP06 are
    chapter remainders, E5 onward balanced per segment.

    Op4 is the E3 remainder (7 route maps, one chunk either
    way). R63: Op5 is the operations-design roster
    E4M1,E4M2,E4M9,E4M3..E4M6 (secret inline after host
    E4M2), so the E4M5>E4M6 seam is mainline inside Op5 and
    the Operation boundary moves to E4M6>E4M7; OP06 is the
    E4 remainder E4M7+E4M8. Design Op6 (E4M7,E4M8+E5M1-E5M4)
    is NOT adopted: it would renumber every downstream
    Operation and drop the 30-Operation total unless the
    whole partition becomes a design transcription, which
    is a separate call. E5 onward keep the balanced split.
    """
    e1, e2, e3, e4 = (chapter_route[c]
                      for c in ("E1", "E2", "E3", "E4"))
    ops = [e1[:6], e1[6:] + e2[:4], e2[4:] + e3[:2], e3[2:],
           e4[:7], e4[7:]]
    segments = [chapter_route[c] for c, _t, _n in CHAPTERS[4:]]
    for seg in segments:
        ops.extend(balanced_chunks(seg))
    return ops


def host_map_id(maps, branch):
    """Resolve a branch hostMap key to a roster map id."""
    for m in maps.values():
        if m["chapter"] != branch["host_chapter"] or m["index"] is None:
            continue
        key = ("LEVEL%d" % (m["index"] + 1)
               if branch["host_chapter"] == "NRFTL" else m["lump"])
        if key == branch["host_map"]:
            return m["id"]
    raise Fail("branch %s host %s:%s not in roster"
               % (branch["id"], branch["host_chapter"],
                  branch["host_map"]))


def _is_int(v):
    return isinstance(v, int) and not isinstance(v, bool)


def _strict_eq(a, b):
    # R48 hardening: Python bool == int (True == 1,
    # False == 0), so plain == let a re-hashed manifest
    # write index=false/true for index 0/1, or
    # operation_boundary=0/1 for false/true, and pass
    # exact-match re-derivation. Type must match too.
    return type(a) is type(b) and a == b


def adjacent_reach_verdict(units, assemblies, sector_triggers,
                           unit_max):
    """R77 schema /9 adjacent-standable switch-reach proof.

    Returns (proven, reasons). Fail closed on any gap: unit
    count must equal the chosen assembly count, no sector
    triggers, min(front_headroom) must equal the evidenced
    unit min-of-max, and every unit must pass by standability
    (front >= MIN_CLEARANCE) or by the full adjacent proof
    (switch trigger, static alcove, standable non-secret
    neighbour, passable opening >= 32 wide, alcove depth +
    player radius <= host proximity 48 and <= use range 64,
    entry path discharged -- never "unproven")."""
    reasons = []
    if not isinstance(units, list) or not units:
        return False, ["no adjacent-reach units supplied"]
    if assemblies is None or len(units) != assemblies:
        reasons.append("unit count %d != assembly count %s"
                       % (len(units), assemblies))
    if sector_triggers:
        reasons.append("sector-special-11 triggers present; "
                       "adjacent switch-reach never covers them")
    fronts = []
    for i, u in enumerate(units):
        if not isinstance(u, dict) or not (
                ADJACENT_UNIT_FIELDS <= set(u) <=
                ADJACENT_UNIT_FIELDS |
                ADJACENT_UNIT_OPTIONAL_FIELDS):
            reasons.append("unit %d fields %s != %s"
                           % (i, sorted(u) if isinstance(u, dict)
                              else type(u).__name__,
                              sorted(ADJACENT_UNIT_FIELDS)))
            continue
        if not _is_int(u["front_headroom"]) or \
                u["front_headroom"] < -1:
            reasons.append("unit %d front_headroom %r invalid"
                           % (i, u["front_headroom"]))
            continue
        fronts.append(u["front_headroom"])
        evidence = u.get("entry_path_evidence")
        if evidence is not None and not (
                isinstance(evidence, str) and evidence.strip()):
            reasons.append("unit %d entry_path_evidence %r is "
                           "not a non-empty string" % (i, evidence))
        if u["front_headroom"] >= MIN_CLEARANCE:
            continue  # standable unit: no adjacent proof needed
        if u["trigger_kind"] != "switch":
            reasons.append("unit %d trigger_kind %r is not "
                           "switch-press" % (i, u["trigger_kind"]))
        if u["alcove_static"] is not True:
            reasons.append("unit %d alcove not proven static "
                           "(mover inventory)" % i)
        if not _is_int(u["neighbour_headroom"]) or \
                u["neighbour_headroom"] < MIN_CLEARANCE:
            reasons.append("unit %d neighbour headroom %r < %d"
                           % (i, u["neighbour_headroom"],
                              MIN_CLEARANCE))
        if u["neighbour_secret"] is not False:
            reasons.append("unit %d neighbour secret/unproven" % i)
        if u["opening_impassable"] is not False:
            reasons.append("unit %d opening impassable/unproven" % i)
        if not _is_int(u["opening_width"]) or \
                u["opening_width"] < 32:
            reasons.append("unit %d opening width %r < 32"
                           % (i, u["opening_width"]))
        if not _is_int(u["alcove_depth"]) or \
                u["alcove_depth"] < 0 or \
                u["alcove_depth"] + PLAYER_RADIUS > HOST_PROXIMITY or \
                u["alcove_depth"] + PLAYER_RADIUS > USE_RANGE:
            reasons.append("unit %d alcove depth %r + radius %d "
                           "exceeds host proximity %d / use "
                           "range %d" % (i, u["alcove_depth"],
                                         PLAYER_RADIUS,
                                         HOST_PROXIMITY, USE_RANGE))
        # R78: isinstance first -- an unhashable list/dict
        # entry_path crashed the set-membership test with
        # TypeError instead of failing closed cleanly.
        if not isinstance(u["entry_path"], str) or \
                u["entry_path"] not in ADJACENT_ENTRY_PATHS or \
                u["entry_path"] == "unproven":
            reasons.append("unit %d entry path %r not discharged "
                           "(sector-graph proof or explicit "
                           "reviewed choice owed; authored "
                           "completability never assumed)"
                           % (i, u["entry_path"]))
        if u["entry_path"] == "reviewed-choice" and \
                evidence is None:
            reasons.append("unit %d reviewed-choice without "
                           "entry_path_evidence (Glenn decision "
                           "reference owed; unauditable choice "
                           "never converts)" % i)
    if fronts and unit_max is not None and \
            min(fronts) != unit_max:
        reasons.append("min unit front_headroom %d != evidenced "
                       "unit min-of-max %s; inconsistent census"
                       % (min(fronts), unit_max))
    return not reasons, reasons


def load_census(path, maps):
    """Strict census overlay; returns (map_fields, seam_fields)."""
    if path is None:
        return {}, {}
    with open(path, encoding="utf-8") as fh:
        text = fh.read()

    def no_dupes(pairs):
        obj = {}
        for k, v in pairs:
            if k in obj:
                raise Fail("census: duplicate key %r" % k)
            obj[k] = v
        return obj

    try:
        data = json.loads(text, object_pairs_hook=no_dupes)
    except (ValueError, Fail) as e:
        raise Fail("census: %s" % e)
    if not isinstance(data, dict) or set(data) - {"maps", "seams"}:
        raise Fail("census: top level must be an object with maps/seams")
    map_fields, seam_fields = {}, {}
    for entry in data.get("maps", []):
        if not isinstance(entry, dict) or \
                set(entry) - {"id", "linedefs", "width", "height"}:
            raise Fail("census map entry has unknown fields: %r" % entry)
        mid = entry.get("id")
        if mid not in maps:
            raise Fail("census: unknown map id %r (fail closed)" % mid)
        if mid in map_fields:
            raise Fail("census: duplicate map %s" % mid)
        fields = {}
        for f in ("linedefs", "width", "height"):
            v = entry.get(f)
            if v is not None and not (_is_int(v) and v > 0):
                raise Fail("census %s.%s must be a positive int or null"
                           % (mid, f))
            fields[f] = v
        map_fields[mid] = fields
    for entry in data.get("seams", []):
        if not isinstance(entry, dict) or set(entry) - {
                "src", "dst", "seam_score", "geometry"}:
            raise Fail("census seam entry has unknown fields: %r" % entry)
        src, dst = entry.get("src"), entry.get("dst")
        if src not in maps or dst not in maps:
            raise Fail("census: seam %r>%r names an unknown map"
                       % (src, dst))
        if (src, dst) in seam_fields:
            raise Fail("census: duplicate seam %s>%s" % (src, dst))
        score = entry.get("seam_score")
        if score is not None and not (_is_int(score) and 0 <= score <= 100):
            raise Fail("census seam %s>%s score must be int 0..100"
                       % (src, dst))
        geom = entry.get("geometry") or {}
        if not isinstance(geom, dict) or set(geom) - GEOMETRY_FIELDS:
            raise Fail("census seam %s>%s geometry has unknown fields"
                       % (src, dst))
        for f, v in geom.items():
            if f == "airlock_adjacent_reach_units":
                # R77: structured per-unit proof; shape is
                # validated by adjacent_reach_verdict at audit
                # time (a malformed proof denies the airlock,
                # it does not abort the census), but the
                # container type itself fails closed here.
                if not isinstance(v, list) or not all(
                        isinstance(u, dict) for u in v):
                    raise Fail("census seam %s>%s %s must be a "
                               "list of unit objects"
                               % (src, dst, f))
            elif f == "trigger_assembly_grouping":
                if v not in ASSEMBLY_GROUPINGS:
                    raise Fail("census seam %s>%s %s must be one "
                               "of %s" % (src, dst, f,
                                          sorted(ASSEMBLY_GROUPINGS)))
            elif f in ("trigger_east_edge_vertical_one_sided",
                     "dst_west_entry_wall", "portal_secret",
                     "seg_unsplit", "entry_sector_resolved",
                     "trigger_assembly_choice", "airlock_proven"):
                if not isinstance(v, bool):
                    raise Fail("census seam %s>%s %s must be bool"
                               % (src, dst, f))
            elif not _is_int(v):
                raise Fail("census seam %s>%s %s must be int"
                           % (src, dst, f))
            if f == "sector_exit_triggers" and v < 0:
                raise Fail("census seam %s>%s %s must be >= 0"
                           % (src, dst, f))
            # R40 lane E4: the census mirror must never be
            # weaker than SeamCorridor. Counts are counts
            # (negative/zero-assembly claims smuggled GREEN),
            # and portal_width/min_stub carry the engine
            # option ranges (even 64..256 / 8..256) -- a
            # negative value shrank the y-overlap need
            # below any real portal.
            if f in ("trigger_count", "trigger_assemblies",
                     "trigger_assembly_segments") and v < 0:
                raise Fail("census seam %s>%s %s must be >= 0"
                           % (src, dst, f))
            if f == "portal_width" and not (
                    64 <= v <= 256 and v % 2 == 0):
                raise Fail("census seam %s>%s portal_width "
                           "must be even 64..256 (engine "
                           "option range, fail closed)"
                           % (src, dst))
            if f == "min_stub" and not 8 <= v <= 256:
                raise Fail("census seam %s>%s min_stub must "
                           "be 8..256 (engine option range, "
                           "fail closed)" % (src, dst))
        # R38: pool min / unit min-of-max consistent pair.
        hmin = geom.get("airlock_front_min_headroom")
        hmax = geom.get("airlock_trigger_min_unit_max_headroom")
        if (hmin is not None and hmin < -1) or (
                hmax is not None and hmax < -1):
            raise Fail("census seam %s>%s airlock headroom "
                       "below the -1 no-sector sentinel "
                       "(%s/%s, fail closed)"
                       % (src, dst, hmin, hmax))
        if hmin is not None and hmax is not None and (
                hmax < hmin or (hmin == -1) != (hmax == -1)
                or hmin < -1 or hmax < -1):
            raise Fail("census seam %s>%s airlock front "
                       "headroom min/unit-max inconsistent "
                       "(%s/%s, fail closed)"
                       % (src, dst, hmin, hmax))
        seam_fields[(src, dst)] = {"seam_score": score, "geometry": geom}
    return map_fields, seam_fields


class Seam:
    def __init__(self, src, dst, kind):
        self.src, self.dst = src, dst
        self.kinds = [kind]
        self.operation = None        # owning Operation index (0-based)
        self.boundary = False
        self.denials = []            # {rule, reason, evidence}
        self.bucket = None
        self.cluster_join = False
        self.fallback_mode = "host"  # graft | airlock | host
        self.assembly_grouping = None
        self.assembly_segments = None
        self.trigger_assemblies = None
        self.trigger_count = None
        self.trigger_assembly_choice = None
        self.sector_exit_triggers = None
        self.airlock_front_min_headroom = None
        self.airlock_trigger_min_unit_max_headroom = None
        self.airlock_adjacent_reach_units = None
        self.airlock_adjacent_reach_proven = False

    @property
    def id(self):
        return "SEAM:%s>%s" % (self.src, self.dst)

    @property
    def kind(self):
        # Hard kinds outrank mainline for the primary label.
        for k in self.kinds:
            if k in HARD_KIND_RULES:
                return k
        return self.kinds[0]

    def deny(self, rule, reason, evidence=None):
        self.denials.append({"rule": rule, "reason": reason,
                             "evidence": evidence or {}})


def seam_kind(maps, src, dst):
    s, d = maps[src], maps[dst]
    for chapter, legs in SECRET_LEGS.items():
        for host, sec, ret in legs:
            if s["chapter"] == chapter and d["chapter"] == chapter:
                if s["index"] == host and d["index"] == sec:
                    return "secret"
                if s["index"] == sec and d["index"] == ret:
                    return "secret-return"
    if d["role"] == "secret":
        return "secret-host-unverified"
    if d["role"] == "finale":
        return "boss-exit"
    if s["chapter"] != d["chapter"]:
        return "bridge" if s["role"] == "finale" else "chapter"
    return "mainline"


def build_seams(maps, chapter_route, ops, op_of):
    seams = {}

    def add(src, dst, kind, operation, boundary=False):
        key = (src, dst)
        if key not in seams:
            seams[key] = Seam(src, dst, kind)
            seams[key].operation = operation
        seam = seams[key]
        if kind not in seam.kinds:
            seam.kinds.append(kind)
        seam.boundary = seam.boundary or boundary
        return seam

    # Consecutive route seams inside each Operation.
    for oi, route in enumerate(ops):
        for src, dst in zip(route, route[1:]):
            add(src, dst, seam_kind(maps, src, dst), oi)
    # Operation-boundary seams (route continuation across manifests).
    for oi in range(len(ops) - 1):
        src, dst = ops[oi][-1], ops[oi + 1][0]
        add(src, dst, seam_kind(maps, src, dst), oi, boundary=True)
    # Verified secret-leg skip + non-consecutive return seams.
    for chapter, legs in SECRET_LEGS.items():
        by_index = {maps[m]["index"]: m for m in chapter_route[chapter]}
        for host, sec, ret in legs:
            # Skip = normal exit past the secret. The nested leg's
            # host is itself a secret map (MAP31); its normal exit
            # is the secret-return below, not a skip.
            if host not in secret_indices(chapter, len(by_index)):
                # R49: skip is mainline, but a skip crossing an
                # Operation boundary still denies O-BOUNDARY and
                # never cluster-joins across manifests.
                add(by_index[host], by_index[ret], "skip",
                    op_of[by_index[host]],
                    boundary=op_of[by_index[host]]
                    != op_of[by_index[ret]])
            add(by_index[sec], by_index[ret], "secret-return",
                op_of[by_index[sec]])
    # Finale chapter-exit seams not already present (finale followed
    # in-route by an unverified secret map, e.g. NRFTL
    # MAP09 is the finale itself; E-chapter finales now
    # bridge directly since R64 retired the last
    # unverified-secret placeholders).
    chapter_ids = [c for c, _t, _n in CHAPTERS]
    for ci, chapter in enumerate(chapter_ids[:-1]):
        route = chapter_route[chapter]
        finale = next(m for m in route if maps[m]["role"] == "finale")
        nxt = chapter_route[chapter_ids[ci + 1]][0]
        if (finale, nxt) not in seams:
            add(finale, nxt, "chapter", op_of[finale])
    # Branch seams: host -> branch -> return (next route map after
    # host); nested branch hangs off its parent branch.
    branch_by_name = {m["branch_name"]: m for m in maps.values()
                      if m["index"] is None}
    for m in maps.values():
        if m["index"] is not None:
            continue
        host = host_map_id(maps, m)
        route = chapter_route[m["host_chapter"]]
        ret = route[route.index(host) + 1]
        if m["nested_in"]:
            parent = branch_by_name[m["nested_in"]]["id"]
            add(parent, m["id"], "master", op_of[m["id"]])
        else:
            add(host, m["id"], "master", op_of[m["id"]])
        add(m["id"], ret, "master-return", op_of[m["id"]])
    return seams


def _trigger_count_ok(trigger_count, assemblies, choice,
                      sector_triggers):
    """Chosen-assembly count proof (R36 resolution mirrors
    SeamCorridor.resolveAssemblies): sector-only resolves
    unchosen (or trivial unified); one assembly beside sector
    triggers resolves unchosen; several assemblies beside
    sector triggers resolve only unified-all (covers both); a
    single-assembly choice beside sector triggers does not
    cover them. With no sector triggers the pre-R36 count
    rule is unchanged. Shared by audit_geometry (compile) and
    cmd_check (manifest re-derivation) so the two cannot
    drift apart."""
    sector_only = sector_triggers > 0 and trigger_count == 0
    if sector_only:
        return assemblies in (None, 0)
    if sector_triggers > 0:
        return (trigger_count >= 1
                and ((assemblies == 1 and not choice)
                     or (assemblies is None
                         and trigger_count == 1
                         and not choice)
                     or (assemblies is not None
                         and assemblies > 1 and choice)))
    return (trigger_count >= 1
            and (trigger_count == 1
                 or assemblies == 1
                 or (assemblies is not None
                     and assemblies > 1 and choice)))


def _grouping_consistent(trigger_count, assemblies, choice,
                         grouping, segments, sector_triggers):
    """Self-consistent grouping claim (R30/R31/R34/R40):
    assembly/segment counts physically possible against
    trigger_count, per-grouping segment bounds, sector-exit
    only sector-only, unified-all only with the explicit
    choice, assemblies > 1, and segments == trigger_count.
    Shared by audit_geometry and cmd_check (see
    _trigger_count_ok)."""
    sector_only = sector_triggers > 0 and trigger_count == 0
    return (
        # R40 lane E4: assembly count must be physically
        # possible -- zero assemblies beside recorded
        # trigger lines, or more assemblies than lines,
        # is an inconsistent claim, never GREEN/airlock.
        (assemblies is None or sector_only
         or 1 <= assemblies <= trigger_count)
        and (grouping is None or assemblies is not None
         or trigger_count == 1 or sector_only)
        and (segments is None
             or (segments == 0 and grouping == "sector-exit")
             or 1 <= segments <= trigger_count)
        and (grouping != "sector-exit"
             or (sector_only and segments == 0
                 and assemblies in (None, 0)))
        and (grouping != "single" or segments == 1)
        and (grouping != "collinear-contiguous"
             or (segments is not None and segments >= 2))
        and (grouping != "contiguous-chain"
             or (segments is not None and segments >= 2))
        and (grouping != "closed-perimeter"
             or (segments is not None and segments >= 3))
        and (grouping != "unified-all"
             or (choice and assemblies is not None
                 and assemblies > 1
                 and segments == trigger_count)))


def audit_geometry(seam, geom):
    """Append geometry denials; returns (result, count_ok) with
    result 'fail'|'missing'|'pass'. count_ok is the chosen-
    assembly proof an airlock also needs: exactly one assembly,
    or several with an explicit choice, at least one recorded
    trigger line, and a self-consistent grouping claim."""
    missing = [f for f in GEOMETRY_REQUIRED if f not in geom]
    if missing:
        seam.deny("A-GEOMETRY-UNVERIFIED",
                  "graft geometry unverified; missing census fields "
                  + ", ".join(missing)
                  + "; host-driven fallback until a real-pack audit "
                    "supplies them",
                  {"missing_fields": missing})
        return "missing", False
    failed = False

    def check(rule, ok, reason, evidence):
        nonlocal failed
        if not ok:
            failed = True
            seam.deny(rule, reason, evidence)

    need = geom.get("portal_width", PORTAL_WIDTH) \
        + 2 * geom.get("min_stub", MIN_STUB)
    assemblies = geom.get("trigger_assemblies")
    seam.trigger_assemblies = assemblies
    choice = geom.get("trigger_assembly_choice", False)
    seam.trigger_count = geom["trigger_count"]
    seam.trigger_assembly_choice = choice
    sector_triggers = geom["sector_exit_triggers"]
    seam.sector_exit_triggers = sector_triggers
    sector_only = sector_triggers > 0 and geom["trigger_count"] == 0
    count_ok = _trigger_count_ok(geom["trigger_count"], assemblies,
                                 choice, sector_triggers)
    check("G-TRIGGER-COUNT", count_ok,
          "want exactly 1 recorded trigger line assembly, have "
          "%d lines / %s assemblies (choice=%s, "
          "sector_exit_triggers=%d); explicit spec choice "
          "required, never nearest/longest; a single-assembly "
          "choice does not cover sector-special-11 triggers"
          % (geom["trigger_count"], assemblies, choice,
             sector_triggers),
          {"trigger_count": geom["trigger_count"],
           "trigger_assemblies": assemblies,
           "trigger_assembly_choice": choice,
           "sector_exit_triggers": sector_triggers})
    # R30: a multi-segment chosen assembly never true-grafts.
    # The chosen segment count is census-supplied, or 1 when a
    # single trigger line is the whole exit; anything else is
    # unproven and GREEN fails closed (airlock/host only).
    grouping = geom.get("trigger_assembly_grouping")
    segments = geom.get("trigger_assembly_segments")
    if segments is None and geom["trigger_count"] == 1:
        segments = 1
    if sector_only and segments is None:
        segments = 0
    if grouping is None and segments == 1:
        grouping = "single"
    if grouping is None and sector_only:
        grouping = "sector-exit"
    seam.assembly_grouping = grouping
    seam.assembly_segments = segments
    grouping_ok = _grouping_consistent(
        geom["trigger_count"], assemblies, choice, grouping,
        segments, sector_triggers)
    # Sector-only has no line assembly to cut; G-SECTOR-TRIGGER
    # below is its graft denial, not a second assembly denial.
    check("G-TRIGGER-ASSEMBLY",
          grouping_ok and (segments == 1 or sector_only),
          "chosen trigger assembly has %s segments "
          "(grouping=%s, consistent=%s); a multi-segment unified "
          "assembly airlocks at best, true graft cuts a single "
          "authored portal line only"
          % (segments, grouping, grouping_ok),
          {"trigger_count": geom["trigger_count"],
           "trigger_assembly_grouping": grouping,
           "trigger_assembly_segments": segments})
    check("G-SECTOR-TRIGGER", sector_triggers == 0,
          "%d sector-special-11 damaging-exit trigger sector(s): "
          "no authored portal line to cut; true graft cuts a "
          "single authored portal line only, sector triggers "
          "airlock at best (never GREEN/GRAFTED)"
          % sector_triggers,
          {"sector_exit_triggers": sector_triggers})
    check("G-TRIGGER-EDGE",
          geom["trigger_east_edge_vertical_one_sided"],
          "trigger line is not a one-sided vertical wall on the "
          "source east edge", {})
    check("G-ENTRY-WALL", geom["dst_west_entry_wall"],
          "no one-sided west-edge wall fronts the destination entry "
          "sector", {})
    check("G-Y-OVERLAP", geom["y_overlap"] >= need,
          "portal y-overlap %d < need %d for a straight corridor"
          % (geom["y_overlap"], need),
          {"y_overlap": geom["y_overlap"], "need": need})
    # R40 lane E4: engine gates abs(srcFloor - dstFloor);
    # a signed census step must not pass by being very
    # negative (floor_step=-1000 was GREEN).
    check("G-FLOOR-STEP",
          abs(geom["floor_step"]) <= MAX_FLOOR_STEP,
          "floor step %d exceeds maxFloorStep %d"
          % (geom["floor_step"], MAX_FLOOR_STEP),
          {"floor_step": geom["floor_step"]})
    check("G-CLEARANCE", geom["clearance"] >= MIN_CLEARANCE,
          "corridor headroom %d < minClearance %d"
          % (geom["clearance"], MIN_CLEARANCE),
          {"clearance": geom["clearance"]})
    # R38: split the R37 headroom gate into its two facts,
    # mirroring SeamCorridor. Graft (strict): a sub-56 pool
    # minimum denies the true graft -- corridor headroom
    # cannot exceed the front sector it cuts from, and an
    # inconsistent clearance fact must not smuggle GREEN.
    # Airlock (per-unit existence): the void ceiling is
    # synthesized to inherited floor + MIN_CLEARANCE, so
    # the remaining proof is one standable sector in every
    # trigger unit; unit min-of-max below 56 (final-4:
    # some exit every sector below 56) denies the airlock
    # however airlock_proven claims.
    # A YA seam therefore carries G-FRONT-HEADROOM as its
    # retained graft denial and never A-AIRLOCK-HEADROOM.
    front_min = geom["airlock_front_min_headroom"]
    unit_max = geom["airlock_trigger_min_unit_max_headroom"]
    seam.airlock_front_min_headroom = front_min
    seam.airlock_trigger_min_unit_max_headroom = unit_max
    check("G-FRONT-HEADROOM", front_min >= MIN_CLEARANCE,
          "minimum trigger front/trigger-sector headroom %d "
          "< minClearance %d (player height); true graft "
          "cuts a single authored portal line and its "
          "corridor cannot exceed that front headroom -- "
          "airlock-at-best, GREEN true-graft-only"
          % (front_min, MIN_CLEARANCE),
          {"airlock_front_min_headroom": front_min,
           "airlock_trigger_min_unit_max_headroom": unit_max,
           "min_clearance": MIN_CLEARANCE})
    # R77 schema /9: adjacent-standable switch-reach is the
    # alternative per-unit proof for the recessed alcove
    # shape. It converts the airlock gate only; the graft
    # gate above (G-FRONT-HEADROOM) is retained, so a
    # converted seam is YELLOW-AIRLOCK, never GREEN.
    units = geom.get("airlock_adjacent_reach_units")
    seam.airlock_adjacent_reach_units = units
    adjacent_proven, adjacent_reasons = (False, [])
    if units is not None:
        adjacent_proven, adjacent_reasons = \
            adjacent_reach_verdict(units, assemblies,
                                   sector_triggers, unit_max)
    seam.airlock_adjacent_reach_proven = adjacent_proven
    headroom_ok = unit_max >= MIN_CLEARANCE or adjacent_proven
    check("A-AIRLOCK-HEADROOM", headroom_ok,
          "trigger-unit min-of-max front/trigger-sector "
          "headroom %d (pool minimum %d) < minClearance %d "
          "(player height); some chosen exit has no "
          "standable trigger front/trigger sector proven "
          "and no adjacent-standable switch-reach proof "
          "discharged (%s) "
          "-- synthesized ceiling fixes only the "
          "void airlock sector, never trigger reachability; "
          "host-driven fallback, never GREEN/GRAFTED"
          % (unit_max, front_min, MIN_CLEARANCE,
             "; ".join(adjacent_reasons)
             or "no adjacent-reach units supplied"),
          {"airlock_front_min_headroom": front_min,
           "airlock_trigger_min_unit_max_headroom": unit_max,
           "min_clearance": MIN_CLEARANCE,
           "adjacent_reach_proven": adjacent_proven,
           "adjacent_reach_reasons": adjacent_reasons})
    check("G-PORTAL-SECRET", not geom["portal_secret"],
          "portal sector is secret (special 9); never cut", {})
    check("G-SEG-SPLIT", geom["seg_unsplit"],
          "portal line seg is split or not side-0; want exactly 1 "
          "unsplit side-0 seg", {})
    check("G-VOID-GAP", geom["void_gap"] >= MIN_GAP,
          "void gap %d < minGap %d" % (geom["void_gap"], MIN_GAP),
          {"void_gap": geom["void_gap"]})
    check("G-ENTRY-SECTOR", geom["entry_sector_resolved"],
          "destination entry point resolves to no sector", {})
    return ("fail" if failed else "pass"), \
        count_ok and grouping_ok and headroom_ok


def compile_all(census_path=None):
    maps, chapter_route = build_roster()
    map_fields, seam_fields = load_census(census_path, maps)
    for mid, fields in map_fields.items():
        maps[mid].update(fields)
    ops = partition_operations(chapter_route)
    op_of = {}
    for oi, route in enumerate(ops):
        for mid in route:
            op_of[mid] = oi
    branch_by_name = {m["branch_name"]: m for m in maps.values()
                      if m["index"] is None}
    for m in maps.values():
        if m["index"] is None:
            # Nested branch attaches with its parent (host op).
            root = m
            while root["nested_in"]:
                root = branch_by_name[root["nested_in"]]
            op_of[m["id"]] = op_of[host_map_id(maps, root)]
    seams = build_seams(maps, chapter_route, ops, op_of)
    for key in seam_fields:
        if key not in seams:
            raise Fail("census: seam %s>%s is not a campaign seam "
                       "(fail closed)" % key)

    # Bucket every seam.
    for seam in seams.values():
        hard = [k for k in seam.kinds if k in HARD_KIND_RULES]
        for kind in hard:
            seam.deny(HARD_KIND_RULES[kind],
                      "%s seam %s>%s is a hard break; never grafted, "
                      "never co-resident" % (kind, seam.src, seam.dst),
                      {"kind": kind})
        if seam.boundary:
            seam.deny("O-BOUNDARY",
                      "seam crosses an Operation boundary (OP%02d -> "
                      "OP%02d); graft denied, host-driven crossing"
                      % (seam.operation + 1, seam.operation + 2), {})
        if hard or seam.boundary:
            seam.bucket = "RED"
            continue
        fields = seam_fields.get((seam.src, seam.dst), {})
        score = fields.get("seam_score")
        score_fail = score is not None and score < SEAM_SCORE_FLOOR
        if score_fail:
            seam.deny("S-SCORE",
                      "seam score %d below planner floor %d; graft "
                      "demoted to virtual (a census-proven airlock "
                      "still crosses host-assisted, R31)"
                      % (score, SEAM_SCORE_FLOOR),
                      {"seam_score": score})
        geom_result, count_ok = audit_geometry(
            seam, fields.get("geometry") or {})
        unverified = geom_result == "missing"
        for mid in (seam.src, seam.dst):
            if maps[mid]["linedefs"] is None:
                seam.deny("A-CENSUS-UNVERIFIED",
                          "%s linedef census unverified; cluster cap "
                          "%d unproven" % (mid, MAX_CLUSTER_LINEDEFS),
                          {"map": mid})
                unverified = True
            if maps[mid]["width"] is None or maps[mid]["height"] is None:
                seam.deny("A-EXTENT-UNVERIFIED",
                          "%s extents unverified; shelf span unproven"
                          % mid, {"map": mid})
                unverified = True
        geom = fields.get("geometry") or {}
        # Airlock needs the chosen-assembly proof too: distinct
        # assemblies with no choice (or no trigger line at all)
        # fall back host-driven however the census labels them.
        # R38: count_ok also carries the evidenced trigger-
        # unit min-of-max headroom >= 56
        # (A-AIRLOCK-HEADROOM per-unit existence proof;
        # G-FRONT-HEADROOM pool-minimum gate
        # blocks GREEN only, retained as graft denial).
        airlock = bool(geom.get("airlock_proven")) and count_ok
        if geom_result == "pass" and not unverified \
                and not score_fail:
            seam.bucket = "GREEN"
            seam.fallback_mode = "graft"
        elif airlock and geom_result != "missing":
            # Graft denied/deferred (geometry and/or S-SCORE),
            # airlock census-proven: separate bucket, never
            # GREEN. Cluster caps below can still split this
            # seam back to RED -- not co-resident, no airlock.
            seam.bucket = "YELLOW-AIRLOCK"
            seam.fallback_mode = "airlock"
        elif geom_result == "fail" or score_fail:
            seam.bucket = "RED"
        else:
            seam.bucket = "YELLOW"

    # Candidate clusters: greedy grouping over the Operation's
    # mainline sequence (route order minus secret-role maps),
    # splitting on RED seams and on proven cap overflow. R49:
    # secret maps are always singleton clusters, never
    # co-resident; removing them from the sequence is what lets
    # a lifted skip seam (host -> return) join the mainline
    # cluster around the secret singleton. Adjacency with no
    # seam at all splits fail-closed -- no join is invented.
    # Order: mainline clusters in sequence order, then secret
    # singletons in route order, then branch singletons.
    clusters_by_op = []
    for oi, route in enumerate(ops):
        mainline = [m for m in route if maps[m]["role"] != "secret"]
        clusters = [[mainline[0]]] if mainline else []
        for src, dst in zip(mainline, mainline[1:]):
            seam = seams.get((src, dst))
            joined = clusters[-1] + [dst]
            if seam is None or seam.bucket == "RED":
                clusters.append([dst])
                continue
            lines = [maps[m]["linedefs"] for m in joined]
            widths = [maps[m]["width"] for m in joined]
            heights = [maps[m]["height"] for m in joined]
            if all(v is not None for v in lines) and \
                    sum(lines) > MAX_CLUSTER_LINEDEFS:
                seam.deny("C-LINEDEF-CAP",
                          "joining %s would take the cluster to %d "
                          "linedefs, over the %d measured cap; cluster "
                          "split here" % (dst, sum(lines),
                                          MAX_CLUSTER_LINEDEFS),
                          {"cluster_linedefs": sum(lines)})
                seam.bucket = "RED"
                seam.fallback_mode = "host"
                clusters.append([dst])
                continue
            if all(v is not None for v in widths):
                span_x = sum(widths) + VOID_GAP * (len(joined) - 1)
                span_y = max(heights) if all(
                    v is not None for v in heights) else None
                if span_x > COORD_SPAN_LIMIT or \
                        (span_y is not None
                         and span_y > COORD_SPAN_LIMIT):
                    seam.deny("C-SHELF-SPAN",
                              "joining %s would take the shelf span "
                              "to %dx%s, over the int16 span %d; "
                              "cluster split here"
                              % (dst, span_x, span_y, COORD_SPAN_LIMIT),
                              {"span_x": span_x, "span_y": span_y})
                    seam.bucket = "RED"
                    seam.fallback_mode = "host"
                    clusters.append([dst])
                    continue
            seam.cluster_join = True
            clusters[-1] = joined
        # Secret maps are always singleton clusters in their
        # host op (never co-resident, R49 secret leg virtual).
        clusters.extend([m] for m in route
                        if maps[m]["role"] == "secret")
        # Branch maps are always singleton clusters in their host op.
        branches = [m["id"] for m in maps.values()
                    if m["index"] is None and op_of[m["id"]] == oi]
        clusters.extend([b] for b in branches)
        clusters_by_op.append(clusters)

    return maps, ops, op_of, seams, clusters_by_op


def seam_record(seam, op_of):
    return {
        "id": seam.id, "src": seam.src, "dst": seam.dst,
        "kind": seam.kind, "kinds": seam.kinds,
        "bucket": seam.bucket,
        "fallback_mode": seam.fallback_mode,
        "operation": "OP%02d" % (seam.operation + 1),
        "dst_operation": "OP%02d" % (op_of[seam.dst] + 1),
        "operation_boundary": seam.boundary,
        "cluster_join": seam.cluster_join,
        "trigger_assembly_grouping": seam.assembly_grouping,
        "trigger_assembly_segments": seam.assembly_segments,
        # R78: echo the census assembly count so cmd_check
        # re-derives the adjacent-reach unit count against
        # an independent fact, not len(units) itself.
        # R78 re-review: trigger_count/choice echo too, so
        # check cross-validates assemblies vs grouping/
        # segments with the same helpers audit_geometry uses
        # (unified-all with assemblies <= 1, segments over
        # trigger_count, etc. fail closed however re-hashed).
        "trigger_assemblies": seam.trigger_assemblies,
        "trigger_count": seam.trigger_count,
        "trigger_assembly_choice": seam.trigger_assembly_choice,
        "sector_exit_triggers": seam.sector_exit_triggers,
        "airlock_front_min_headroom":
            seam.airlock_front_min_headroom,
        "airlock_trigger_min_unit_max_headroom":
            seam.airlock_trigger_min_unit_max_headroom,
        "airlock_adjacent_reach_units":
            seam.airlock_adjacent_reach_units,
        "airlock_adjacent_reach_proven":
            seam.airlock_adjacent_reach_proven,
        "denials": seam.denials,
    }


def manifests(census_path=None):
    maps, ops, op_of, seams, clusters_by_op = compile_all(census_path)
    seam_list = sorted(seams.values(),
                       key=lambda s: (s.operation, s.src, s.dst))
    docs = {}
    op_summaries = []
    for oi, route in enumerate(ops):
        op_id = "OP%02d" % (oi + 1)
        branches = [m["id"] for m in maps.values()
                    if m["index"] is None and op_of[m["id"]] == oi]
        op_seams = [s for s in seam_list if s.operation == oi]
        buckets = {b: sum(1 for s in op_seams if s.bucket == b)
                   for b in ("GREEN", "YELLOW", "YELLOW-AIRLOCK", "RED")}
        cluster_docs = []
        for ci, origins in enumerate(clusters_by_op[oi]):
            lines = [maps[m]["linedefs"] for m in origins]
            widths = [maps[m]["width"] for m in origins]
            inside = [seams[(a, b)] for a, b in zip(origins, origins[1:])
                      if (a, b) in seams]
            bucket = ("SINGLETON" if len(origins) == 1 else
                      "GREEN" if all(s.bucket == "GREEN" for s in inside)
                      else "YELLOW-AIRLOCK" if any(
                          s.bucket == "YELLOW-AIRLOCK" for s in inside)
                      else "YELLOW")
            cluster_docs.append({
                "id": "%s-C%d" % (op_id, ci + 1),
                "origins": origins, "bucket": bucket,
                "linedefs": (sum(lines) if all(
                    v is not None for v in lines) else None),
                "shelf_span_x": (sum(widths) + VOID_GAP * (len(origins) - 1)
                                 if all(v is not None for v in widths)
                                 else None),
            })
        doc = {
            "schema": SCHEMA, "operation": op_id,
            "route_maps": route, "branch_maps": branches,
            "maps": [maps[m] for m in route + branches],
            "clusters": cluster_docs,
            "seams": [seam_record(s, op_of) for s in op_seams],
            "seam_buckets": buckets,
            "claim_scope": "manifest only; GREEN = eligible for "
                           "SeamCorridor.graft to attempt, no graft "
                           "acceptance claimed; demo-sync parked",
        }
        docs["op-%02d.json" % (oi + 1)] = doc
        op_summaries.append({
            "operation": op_id, "file": "op-%02d.json" % (oi + 1),
            "route_maps": len(route), "branch_maps": len(branches),
            "maps": len(route) + len(branches),
            "clusters": len(cluster_docs), "seam_buckets": buckets,
        })

    groups = {}
    for seam in seam_list:
        for denial in seam.denials:
            g = groups.setdefault(denial["rule"], {
                "rule": denial["rule"], "count": 0, "seams": [],
                "buckets": {}})
            g["count"] += 1
            if seam.id not in g["seams"]:
                g["seams"].append(seam.id)
            g["buckets"][seam.bucket] = \
                g["buckets"].get(seam.bucket, 0) + 1
    totals = {
        "maps": len(maps),
        "chapter_maps": sum(1 for m in maps.values()
                            if m["index"] is not None),
        "branch_maps": sum(1 for m in maps.values()
                           if m["index"] is None),
        "operations": len(ops),
        "clusters": sum(len(c) for c in clusters_by_op),
        "seams": len(seam_list),
        "seam_buckets": {b: sum(1 for s in seam_list if s.bucket == b)
                         for b in ("GREEN", "YELLOW", "YELLOW-AIRLOCK", "RED")},
        "denials": sum(len(s.denials) for s in seam_list),
    }
    # R31: RED seams grouped by denial rule -- every rule a
    # RED seam carries (records), plus how many RED seams carry
    # that rule alone (sole_rule), so structural overlap (e.g.
    # hard break on an Operation boundary) is explicit and the
    # convertible mainline pool is separable from hard RED.
    red_groups = {}
    for seam in seam_list:
        if seam.bucket != "RED":
            continue
        rules = [d["rule"] for d in seam.denials]
        for rule in rules:
            g = red_groups.setdefault(rule, {
                "rule": rule, "seams": [], "sole_rule_seams": 0})
            if seam.id not in g["seams"]:
                g["seams"].append(seam.id)
            if len(rules) == 1:
                g["sole_rule_seams"] += 1
    # R37: exact RED decomposition. Structural RED (hard
    # break and/or Operation boundary) can never convert:
    # never co-resident, never airlocked. Mainline RED is
    # the only convertible pool, grouped by every denial
    # rule it carries with sole-rule counts, so the exact
    # remaining group (e.g. A-AIRLOCK-HEADROOM) is read off
    # the report instead of inferred from bucket totals.
    # The two classes partition RED: counts sum to the RED
    # total and no seam appears in both.
    def red_class(seam):
        if seam.boundary or any(k in HARD_KIND_RULES
                                for k in seam.kinds):
            return "structural"
        return "mainline"

    decomposition = {}
    for cls in ("structural", "mainline"):
        members = [seam for seam in seam_list
                   if seam.bucket == "RED"
                   and red_class(seam) == cls]
        rules = {}
        for seam in members:
            seam_rules = [d["rule"] for d in seam.denials]
            for rule in seam_rules:
                g = rules.setdefault(rule, {
                    "rule": rule, "seams": [],
                    "sole_rule_seams": 0})
                if seam.id not in g["seams"]:
                    g["seams"].append(seam.id)
                if len(seam_rules) == 1:
                    g["sole_rule_seams"] += 1
        decomposition[cls] = {
            "seams": len(members),
            "rules": [rules[r] for r in sorted(rules)],
        }
    denial_doc = {
        "schema": SCHEMA, "totals": totals,
        "groups": [groups[r] for r in sorted(groups)],
        "red_groups": [red_groups[r] for r in sorted(red_groups)],
        "red_decomposition": decomposition,
    }
    docs["denial-report.json"] = denial_doc
    index = {
        "schema": SCHEMA, "totals": totals,
        "operations": op_summaries,
        "denial_groups": [{"rule": g["rule"], "count": g["count"]}
                          for g in denial_doc["groups"]],
        "claim_scope": "deterministic manifests only; no graft "
                       "acceptance, no demo-sync claim (corpus 0/8, "
                       "FULL 10823 parked, anchor untouched)",
    }
    docs["index.json"] = index
    return docs, denial_doc


def canonical(doc):
    return (json.dumps(doc, indent=2, sort_keys=True) + "\n").encode()


def denial_markdown(denial_doc):
    t = denial_doc["totals"]
    lines = [
        "# Auto-stitch grouped graft-denial report", "",
        "Maps %d (chapter %d + branch %d) | Operations %d | "
        "Clusters %d | Seams %d | GREEN %d YELLOW %d "
        "YELLOW-AIRLOCK %d RED %d | Denial records %d" % (
            t["maps"], t["chapter_maps"], t["branch_maps"],
            t["operations"], t["clusters"], t["seams"],
            t["seam_buckets"]["GREEN"], t["seam_buckets"]["YELLOW"],
            t["seam_buckets"]["YELLOW-AIRLOCK"],
            t["seam_buckets"]["RED"], t["denials"]),
        "", "| Rule | Count | Buckets |", "|---|---:|---|",
    ]
    for g in denial_doc["groups"]:
        buckets = ", ".join("%s %d" % kv
                            for kv in sorted(g["buckets"].items()))
        lines.append("| %s | %d | %s |" % (g["rule"], g["count"], buckets))
    lines.extend([
        "", "## RED seams by denial rule", "",
        "A RED seam is counted under every rule it carries; "
        "sole-rule counts the RED seams carrying that rule "
        "alone (overlap is explicit, e.g. hard break on an "
        "Operation boundary).", "",
        "| Rule | RED seams | Sole-rule RED |", "|---|---:|---:|",
    ])
    for g in denial_doc.get("red_groups", []):
        lines.append("| %s | %d | %d |" % (
            g["rule"], len(g["seams"]), g["sole_rule_seams"]))
    decomp = denial_doc.get("red_decomposition", {})
    if decomp:
        lines.extend([
            "", "## RED decomposition (structural vs mainline)",
            "",
            "Structural RED (hard break / Operation boundary) "
            "never converts; mainline RED is the only "
            "convertible pool. Classes partition RED.", "",
            "| Class | RED seams |", "|---|---:|",
            "| structural | %d |" % decomp["structural"]["seams"],
            "| mainline | %d |" % decomp["mainline"]["seams"],
        ])
        for cls in ("structural", "mainline"):
            lines.extend([
                "", "### %s RED by denial rule" % cls, "",
                "| Rule | RED seams | Sole-rule RED |",
                "|---|---:|---:|",
            ])
            for g in decomp[cls]["rules"]:
                lines.append("| %s | %d | %d |" % (
                    g["rule"], len(g["seams"]),
                    g["sole_rule_seams"]))
    lines.append("")
    for g in denial_doc["groups"]:
        lines.append("## %s (%d)" % (g["rule"], g["count"]))
        lines.append("")
        lines.extend("- %s" % s for s in g["seams"])
        lines.append("")
    return ("\n".join(lines)).encode()


def cmd_compile(args):
    census, out, force = None, None, False
    it = iter(args)
    for a in it:
        if a == "--census":
            census = next(it, None)
        elif a == "--out":
            out = next(it, None)
        elif a == "--force":
            force = True
        else:
            raise Fail("unknown argument %r" % a)
    if not out:
        raise Fail("compile requires --out DIR")
    docs, denial_doc = manifests(census)
    files = {name: canonical(doc) for name, doc in docs.items()}
    files["denial-report.md"] = denial_markdown(denial_doc)
    # Index hashes bind every other emitted file.
    index = json.loads(files["index.json"])
    index["files"] = {name: hashlib.sha256(data).hexdigest()
                      for name, data in sorted(files.items())
                      if name != "index.json"}
    files["index.json"] = canonical(index)
    if os.path.isdir(out) and os.listdir(out) and not force:
        raise Fail("%s is not empty; pass --force to overwrite" % out)
    os.makedirs(out, exist_ok=True)
    for name, data in sorted(files.items()):
        with open(os.path.join(out, name), "wb") as fh:
            fh.write(data)
    print(json.dumps({"out": out, "files": len(files),
                      "totals": index["totals"]}, sort_keys=True))
    return 0



def _check_chapter_structure(out, index, chapter):
    """Chapter structure is not manifest-editable.

    R43 lane NERVE (NRFTL) generalized R44 lane DOOM2,
    extended R45 lanes PLUTONIA + TNT, R46 lanes
    E1-E3 + RUST, R47 lanes E5/E6 (SIGIL) and the E4
    lane (last chapter): re-derive the
    chapter roster/seam skeleton from compile_all() --
    itself mirroring Campaign.kt /
    CampaignMaps plan data -- and require the manifests
    to match it exactly. Compile already buckets hard
    seams RED/host, but generic check trusted the
    written kind/kinds/role, so a re-hashed manifest
    relabelling a hard seam mainline GREEN (totals and
    denial report edited to agree), inventing/deleting
    a seam, moving a branch host, or writing
    negative/bool census numerics passed. No invented
    secret leg/map, no deleted or relabelled hard seam.
    Bucket/geometry claims stay with the generic check
    below; schema stays /8, no census re-measured.
    """
    maps, _ops, op_of, seams, _clusters = compile_all()
    chapter_ids = {mid for mid, m in maps.items()
                 if m["chapter"] == chapter}
    seen_maps, seen_seams, placement = {}, {}, {}
    for summary in index.get("operations", []):
        op_id = summary.get("operation")
        with open(os.path.join(out, summary.get("file", "")),
                  encoding="utf-8") as fh:
            doc = json.load(fh)
        for field, where in (("route_maps", "route"),
                             ("branch_maps", "branch")):
            for mid in doc.get(field, []):
                if mid in chapter_ids:
                    if mid in placement:
                        raise Fail("%s placed twice in %s "
                                   "structure; fail closed"
                                   % (mid, chapter))
                    placement[mid] = (op_id, where)
        for m in doc.get("maps", []):
            if m.get("chapter") == chapter or \
                    m.get("id") in chapter_ids:
                if m.get("id") in seen_maps:
                    raise Fail("%s duplicated in %s "
                               "structure; fail closed"
                               % (m.get("id"), chapter))
                seen_maps[m.get("id")] = (op_id, m)
        for s in doc.get("seams", []):
            if s.get("src") in chapter_ids or \
                    s.get("dst") in chapter_ids:
                key = (s.get("src"), s.get("dst"))
                if key in seen_seams:
                    raise Fail("%s duplicated in %s "
                               "structure; fail closed"
                               % (s.get("id"), chapter))
                seen_seams[key] = (op_id, s)
    if set(seen_maps) != chapter_ids:
        raise Fail("%s maps %s != roster %s; no invented "
                   "secret map, fail closed"
                   % (chapter, sorted(seen_maps),
                      sorted(chapter_ids)))
    for mid in sorted(chapter_ids):
        want = maps[mid]
        op_id, m = seen_maps[mid]
        want_op = "OP%02d" % (op_of[mid] + 1)
        want_where = "route" if want["index"] is not None \
            else "branch"
        if op_id != want_op or \
                placement.get(mid) != (want_op, want_where):
            raise Fail("%s in %s/%s, want %s/%s; %s "
                       "partition/host placement is fixed, "
                       "fail closed"
                       % (mid, op_id, placement.get(mid),
                          want_op, want_where, chapter))
        fields = ["lump", "chapter", "index", "role"]
        if want["index"] is None:
            fields += ["branch_name", "author", "host_chapter",
                       "host_map", "nested_in"]
        for f in fields:
            if not _strict_eq(m.get(f), want[f]):
                raise Fail("%s %s=%r, want %r; %s role/"
                           "host is plan data, not manifest "
                           "data, fail closed"
                           % (mid, f, m.get(f), want[f],
                              chapter))
        for f in ("linedefs", "width", "height"):
            v = m.get(f)
            if v is not None and not (_is_int(v) and v > 0):
                raise Fail("%s %s=%r must be a positive int "
                           "or null; fail closed" % (mid, f, v))
    expected = {(s.src, s.dst): s for s in seams.values()
                if s.src in chapter_ids or s.dst in chapter_ids}
    if set(seen_seams) != set(expected):
        raise Fail("%s seams missing %s invented %s; no "
                   "invented secret leg, fail closed"
                   % (chapter,
                      sorted(set(expected) - set(seen_seams)),
                      sorted(set(seen_seams) - set(expected))))
    for key in sorted(expected):
        want = expected[key]
        op_id, s = seen_seams[key]
        want_op = "OP%02d" % (want.operation + 1)
        if op_id != want_op or \
                not _strict_eq(s.get("id"), want.id) or \
                not _strict_eq(s.get("operation"), want_op) or \
                not _strict_eq(s.get("dst_operation"),
                               "OP%02d" % (op_of[want.dst] + 1)) or \
                not _strict_eq(s.get("kind"), want.kind) or \
                not _strict_eq(s.get("kinds"), want.kinds) or \
                not _strict_eq(s.get("operation_boundary"),
                               want.boundary):
            raise Fail("%s structure kind=%r kinds=%r "
                       "boundary=%r operation=%r, want %s %s "
                       "boundary=%s in %s; hard seams stay "
                       "hard however relabelled, fail closed"
                       % (want.id, s.get("kind"), s.get("kinds"),
                          s.get("operation_boundary"),
                          s.get("operation"), want.kind,
                          want.kinds, want.boundary, want_op))
        for f in ("sector_exit_triggers",
                  "trigger_assembly_segments",
                  "trigger_assemblies",
                  "airlock_front_min_headroom",
                  "airlock_trigger_min_unit_max_headroom"):
            v = s.get(f)
            if v is not None and not _is_int(v):
                raise Fail("%s %s=%r must be an int or null "
                           "(bool is not a count); fail closed"
                           % (want.id, f, v))
        if (s.get("sector_exit_triggers") or 0) < 0 or \
                (s.get("trigger_assembly_segments") or 0) < 0:
            raise Fail("%s negative trigger/segment count; "
                       "fail closed" % want.id)


def _check_operation_order(out, index):
    """Operation map order is not manifest-editable (R50 leftover,
    R74).

    The per-chapter structure check records placement as a dict,
    so reordering route_maps inside one operation (swap two maps,
    re-hash) passed check for every chapter identically -- probed
    E1 op-01 and E5 op-07 both PASS at d9c90cc. Route order is
    campaign order: re-derive it from compile_all() and require
    each operation doc's route_maps, branch_maps and maps[] id
    sequence to match exactly, generically for all operations /
    chapters (no per-chapter special case). Operation set must be
    complete and unduplicated too.
    """
    maps, ops, op_of, _seams, _clusters = compile_all()
    seen_ops = set()
    for summary in index.get("operations", []):
        op_id = summary.get("operation")
        if op_id in seen_ops:
            raise Fail("%s duplicated in index operations; "
                       "fail closed" % op_id)
        seen_ops.add(op_id)
        if not (isinstance(op_id, str) and op_id.startswith("OP")
                and op_id[2:].isdigit()):
            raise Fail("operation id %r malformed; fail closed"
                       % (op_id,))
        oi = int(op_id[2:]) - 1
        if not 0 <= oi < len(ops):
            raise Fail("%s outside plan operations; fail closed"
                       % op_id)
        with open(os.path.join(out, summary.get("file", "")),
                  encoding="utf-8") as fh:
            doc = json.load(fh)
        route = ops[oi]
        branches = [m["id"] for m in maps.values()
                    if m["index"] is None and op_of[m["id"]] == oi]
        for field, want in (("route_maps", route),
                            ("branch_maps", branches)):
            if doc.get(field) != want:
                raise Fail("%s %s=%r, want %r; intra-operation "
                           "map order is plan data, fail closed"
                           % (op_id, field, doc.get(field), want))
        map_ids = [m.get("id") for m in doc.get("maps", [])]
        if map_ids != route + branches:
            raise Fail("%s maps order=%r, want %r; intra-"
                       "operation map order is plan data, "
                       "fail closed"
                       % (op_id, map_ids, route + branches))
        if doc.get("operation") != op_id:
            raise Fail("%s doc operation=%r; fail closed"
                       % (op_id, doc.get("operation")))
    want_ops = {"OP%02d" % (oi + 1) for oi in range(len(ops))}
    if seen_ops != want_ops:
        raise Fail("index operations %s != plan %s; fail closed"
                   % (sorted(seen_ops), sorted(want_ops)))


def cmd_check(args):
    out = None
    it = iter(args)
    for a in it:
        if a == "--out":
            out = next(it, None)
        else:
            raise Fail("unknown argument %r" % a)
    if not out:
        raise Fail("check requires --out DIR")
    with open(os.path.join(out, "index.json"), encoding="utf-8") as fh:
        index = json.load(fh)
    for name, digest in index["files"].items():
        with open(os.path.join(out, name), "rb") as fh:
            if hashlib.sha256(fh.read()).hexdigest() != digest:
                raise Fail("%s hash mismatch" % name)
    # R74: intra-operation route/branch/maps order, generic over
    # all operations/chapters (E1 and E5 probed identical).
    _check_operation_order(out, index)
    # R46 lane E1-E3: 9 maps each (E1M1..E1M9 etc.),
    # spanning OP01-OP04 with the proven Op1-Op3 roster.
    # Verified secret legs only where plan data lists
    # them: E1 E1M3->E1M9->E1M4 (+ E1M3->E1M4 skip),
    # E2 E2M5->E2M9->E2M6 (+ E2M5->E2M6 skip), and
    # E3 E3M6->E3M9->E3M7 (+ E3M6->E3M7 skip, R61:
    # measured E3M6 secret exit, Glenn approved;
    # E3M8 hosts nothing, no E3M8->E3M9 leg)
    # (CampaignMaps secretLegs). Boss-exit
    # E?M7->E?M8, finale E?M8, bridges E1M8->E2M1 /
    # E2M8->E3M1, chapter E3M8->E4M1, no Master
    # branches hosted in E1-E3. Same re-derivation, so
    # a relabelled secret/secret-return/skip/boss-exit/
    # bridge/chapter seam, invented or deleted seam,
    # wrong-host leg, role or placement flip, or
    # negative/bool numeric fails closed. No secret
    # leg/boss/cluster beyond that in-repo plan data;
    # GREEN stays true-graft-only.
    _check_chapter_structure(out, index, "E1")
    _check_chapter_structure(out, index, "E2")
    _check_chapter_structure(out, index, "E3")
    # E4 lane (Thy Flesh Consumed): 9 maps E4M1..E4M9,
    # OP05 design roster (E4M1,E4M2,E4M9,E4M3..E4M6) +
    # OP06 (E4M7,E4M8), E4M8 finale, E4M9 secret role.
    # R63 verified secret leg (measured E4M2 secret exit,
    # Glenn approved): E4M2->E4M9->E4M3 + E4M2->E4M3 skip
    # (CampaignMaps secretLegs); E4M8 hosts nothing and
    # no E4M8>E4M9 leg exists -- the retired unverified
    # placeholder. No Master branch hosts in E4
    # (Campaign.kt). Hard seams: secret E4M2>E4M9,
    # secret-return E4M9>E4M3, Operation boundary
    # E4M6>E4M7, boss-exit E4M7>E4M8, bridge E3M8>E4M1
    # in, bridge E4M8>E5M1 out. Same re-derivation, so a
    # relabelled secret/secret-return/skip/boss-exit/
    # boundary/bridge seam, invented/deleted seam,
    # wrong-host leg, E4M2/E4M9 role flip, placement
    # flip, or negative/bool numeric (incl. bool index,
    # _strict_eq) fails closed. Structure re-derivation
    # converts nothing; bucket/headroom claims stay
    # generic, GREEN true-graft-only, airlock NOT
    # GRAFTED, schema stays /8.
    _check_chapter_structure(out, index, "E4")
    _check_chapter_structure(out, index, "NRFTL")  # R43
    # R44 lane DOOM2: MAP01..MAP32, secret legs
    # MAP15->MAP31->MAP32->MAP16 + MAP15->MAP16 skip
    # (CampaignMaps), MAP30 finale, 16 Master branches
    # hosted MAP02..MAP29; same re-derivation, so a
    # relabelled secret/boss-exit/bridge/master seam,
    # invented seam, or moved branch fails closed.
    _check_chapter_structure(out, index, "DOOM2")
    # R45 lane PLUTONIA: MAP01..MAP32 between NRFTL and
    # TNT, secret legs MAP15->MAP31->MAP32->MAP16 +
    # MAP15->MAP16 skip (CampaignMaps secretLegs lists
    # PLUTONIA explicitly), MAP30 finale, Black Tower
    # Master branch hosted MAP29 (return MAP30); same
    # re-derivation, so a relabelled secret/boss-exit/
    # bridge/master seam, invented seam, role/host flip,
    # or negative/bool numeric fails closed. No secret
    # leg/boss/cluster beyond that in-repo plan data.
    _check_chapter_structure(out, index, "PLUTONIA")
    # R45 lane TNT: MAP01..MAP32, secret legs
    # MAP15->MAP31->MAP32->MAP16 + MAP15->MAP16 skip
    # (CampaignMaps secretLegs TNT), MAP30 finale, 2
    # Master branches hosted MAP20/MAP27 (Campaign.kt);
    # same re-derivation, so a relabelled secret/boss-
    # exit/bridge/master seam, invented seam, moved
    # branch host, or negative/bool numeric fails
    # closed. The final-4 headroom seams TNT
    # MAP04>MAP05, MAP20>MAP21, MAP26>MAP27 stay
    # RED/host -- structure re-derivation converts
    # nothing; bucket/headroom claims stay generic.
    _check_chapter_structure(out, index, "TNT")
    # R46 lane RUST: MAP01..MAP16, last chapter after
    # TNT (Campaign.kt mapCount 16; MAP## naming assumed
    # in CampaignMaps), OP28-OP30 (6/5/5), MAP16 finale
    # by the generic mapCount-1 rule (no boss named in
    # plan data). CampaignMaps secretLegs omits RUST --
    # fail closed, no secret leg/host is invented -- and
    # no Master branch hosts here (Campaign.kt). Hard
    # seams are only the TNT:MAP30 bridge in, the
    # OP28/OP29 boundaries MAP06>MAP07 + MAP11>MAP12,
    # and boss-exit MAP15>MAP16; same re-derivation, so
    # a relabelled boss-exit/boundary/bridge seam,
    # invented secret seam, role/host flip, or
    # negative/bool numeric fails closed. Structure
    # re-derivation converts nothing; bucket/headroom
    # claims stay generic, GREEN true-graft-only,
    # airlock NOT GRAFTED.
    _check_chapter_structure(out, index, "RUST")
    # R47 lanes E5/E6 (SIGIL / SIGIL II), R64 verified
    # secret legs: 9 maps each (Campaign.kt), E5
    # OP07-OP08 (5/4; E5M9 inline after host E5M6 in
    # OP08), E6 OP09-OP10 (5/4; E6M9 inline after host
    # E6M3 in OP09, so the Operation boundary moves
    # E6M5>E6M6 -> E6M4>E6M5), E?M8 finale, E?M9 secret
    # role. R64 (measured secret exits, Glenn approved):
    # E5M6->E5M9->E5M7 + E5M6->E5M7 skip and
    # E6M3->E6M9->E6M4 + E6M3->E6M4 skip (CampaignMaps
    # secretLegs); E5M8/E6M8 host nothing and no
    # E?M8>E?M9 leg exists -- the retired unverified
    # placeholders. No Master branch hosts in E5/E6
    # (Campaign.kt). Hard seams: secret E5M6>E5M9 /
    # E6M3>E6M9, secret-return E5M9>E5M7 / E6M9>E6M4,
    # boss-exit E?M7>E?M8, Operation boundary
    # E5M5>E5M6 / E6M4>E6M5, bridge E4M8>E5M1 in,
    # bridge E5M8>E6M1, bridge E6M8>DOOM2:MAP01 out.
    # Same re-derivation, so a relabelled secret/
    # secret-return/skip/boss-exit/boundary/bridge
    # seam, invented/deleted seam, wrong-host leg,
    # role/host flip, or negative/bool numeric fails
    # closed. Structure re-derivation converts
    # nothing; bucket/headroom claims stay generic,
    # GREEN true-graft-only, airlock NOT GRAFTED,
    # schema stays /8.
    _check_chapter_structure(out, index, "E5")
    _check_chapter_structure(out, index, "E6")
    seen_maps, seam_count = [], 0
    bucket_counts = {b: 0 for b in
                     ("GREEN", "YELLOW", "YELLOW-AIRLOCK", "RED")}
    denial_count, cluster_count = 0, 0
    red_by_rule = {}
    red_classes = {"structural": {}, "mainline": {}}
    red_class_counts = {"structural": 0, "mainline": 0}
    for summary in index["operations"]:
        with open(os.path.join(out, summary["file"]),
                  encoding="utf-8") as fh:
            doc = json.load(fh)
        seen_maps.extend(m["id"] for m in doc["maps"])
        for seam in doc["seams"]:
            seam_count += 1
            if seam["bucket"] not in bucket_counts:
                raise Fail("%s unknown bucket %r; fail closed"
                           % (seam["id"], seam["bucket"]))
            bucket_counts[seam["bucket"]] += 1
            denial_count += len(seam["denials"])
            # R48 hardening (bool/int equality): generic
            # check trusted truthiness/equality for seam
            # bools and numerics, so cluster_join=0,
            # operation_boundary=1, or (on seams no chapter
            # guard then covered, e.g. E4) sector_exit_triggers=
            # true / segments=true (== 1) / headroom=false
            # (== 0) passed a re-hashed manifest. Bools must
            # be bool, counts/headrooms int-or-null.
            for f in ("operation_boundary", "cluster_join"):
                if not isinstance(seam.get(f), bool):
                    raise Fail("%s %s=%r must be bool "
                               "(0/1 is not false/true); "
                               "fail closed"
                               % (seam["id"], f, seam.get(f)))
            for f in ("sector_exit_triggers",
                      "trigger_assembly_segments",
                      "trigger_assemblies",
                      "trigger_count",
                      "airlock_front_min_headroom",
                      "airlock_trigger_min_unit_max_headroom"):
                v = seam.get(f)
                if v is not None and not _is_int(v):
                    raise Fail("%s %s=%r must be an int or "
                               "null (bool is not a count); "
                               "fail closed" % (seam["id"], f, v))
            # R78 re-review: compile never emits a negative
            # count, an unknown grouping, or a non-bool choice
            # (the census rejects all three), so any bucket
            # carrying one is a tampered manifest. isinstance
            # first: an unhashable grouping must fail closed
            # cleanly, not crash set membership.
            for f in ("sector_exit_triggers",
                      "trigger_assembly_segments",
                      "trigger_assemblies", "trigger_count"):
                v = seam.get(f)
                if v is not None and v < 0:
                    raise Fail("%s %s=%r is negative; counts "
                               "are counts, fail closed"
                               % (seam["id"], f, v))
            if seam.get("trigger_assembly_choice") is not None \
                    and not isinstance(
                        seam.get("trigger_assembly_choice"), bool):
                raise Fail("%s trigger_assembly_choice=%r must "
                           "be bool or null; fail closed"
                           % (seam["id"],
                              seam.get("trigger_assembly_choice")))
            grouping = seam.get("trigger_assembly_grouping")
            if grouping is not None and not (
                    isinstance(grouping, str)
                    and grouping in ASSEMBLY_GROUPINGS):
                raise Fail("%s trigger_assembly_grouping=%r "
                           "is not a known grouping; fail "
                           "closed" % (seam["id"], grouping))
            # R78 re-review LOW residual: coordinated tamper
            # (drop one adjacent-reach unit AND set
            # trigger_assemblies=1) passed check although the
            # echoed grouping stayed unified-all/segments=2,
            # a combo audit_geometry denies (unified-all
            # requires assemblies > 1). Proof-bearing GREEN /
            # YELLOW-AIRLOCK seams must re-derive the same
            # count/grouping consistency compile required,
            # from the echoed trigger_count/assemblies/choice/
            # grouping/segments/sector facts; absent echoes
            # (pre-fix manifest) fail closed. RED is exempt:
            # an inconsistent census legitimately compiles
            # RED/host precisely because audit denied it, and
            # check must not reject compile's own RED output.
            if seam["bucket"] in ("GREEN", "YELLOW-AIRLOCK"):
                tc = seam.get("trigger_count")
                assemblies = seam.get("trigger_assemblies")
                choice = seam.get("trigger_assembly_choice")
                segments = seam.get("trigger_assembly_segments")
                sector = seam.get("sector_exit_triggers")
                if not _is_int(tc) \
                        or not isinstance(choice, bool) \
                        or not _is_int(sector):
                    raise Fail(
                        "%s %s without echoed trigger_count/"
                        "choice/sector facts (%r/%r/%r); "
                        "assembly proof unauditable, fail "
                        "closed" % (seam["id"], seam["bucket"],
                                    tc, choice, sector))
                if not _trigger_count_ok(tc, assemblies, choice,
                                         sector) \
                        or not _grouping_consistent(
                            tc, assemblies, choice, grouping,
                            segments, sector):
                    raise Fail(
                        "%s %s with inconsistent assembly claim "
                        "(trigger_count=%s, assemblies=%s, "
                        "choice=%s, grouping=%s, segments=%s, "
                        "sector_exit_triggers=%s); "
                        "audit_geometry denies this combo "
                        "(unified-all requires choice and "
                        "assemblies > 1 and segments == "
                        "trigger_count), fail closed"
                        % (seam["id"], seam["bucket"], tc,
                           assemblies, choice, grouping,
                           segments, sector))
                if seam["bucket"] == "GREEN" and (
                        segments != 1 or grouping != "single"
                        or sector != 0):
                    raise Fail(
                        "%s GREEN without a proven single "
                        "segment (grouping=%s, segments=%s, "
                        "sector_exit_triggers=%s); GREEN is "
                        "true-graft-only, fail closed"
                        % (seam["id"], grouping, segments,
                           sector))
            # R41 lane SIGIL: a hard break (secret / secret-
            # return / chapter / bridge / boss-exit /
            # R49: skip is mainline, not a hard break;
            # master / unverified secret host) or an
            # Operation-boundary seam is never grafted, never
            # airlocked, never co-resident -- however the
            # manifest is edited and re-hashed. Compile has
            # always bucketed these RED/host; check now says
            # so directly instead of relying on the denial
            # report disagreeing.
            hard_kinds = list(dict.fromkeys(
                k for k in [seam.get("kind")]
                + seam.get("kinds", []) if k in HARD_KIND_RULES))
            if hard_kinds or seam.get("operation_boundary"):
                if seam["bucket"] != "RED" or \
                        seam.get("fallback_mode") != "host" or \
                        seam.get("cluster_join"):
                    raise Fail(
                        "%s hard-break/boundary seam (%s) "
                        "bucketed %s/%s cluster_join=%s; hard "
                        "breaks stay RED/host, never grafted, "
                        "never airlocked, never co-resident "
                        "(no invented secret leg), fail closed"
                        % (seam["id"],
                           ",".join(hard_kinds) or "boundary",
                           seam["bucket"],
                           seam.get("fallback_mode"),
                           seam.get("cluster_join")))
            if seam["bucket"] == "RED" and seam.get("cluster_join"):
                raise Fail("%s RED with cluster_join; a denied "
                           "graft never joins a cluster, fail "
                           "closed" % seam["id"])
            if seam["bucket"] in ("YELLOW", "RED") and \
                    seam.get("fallback_mode") != "host":
                raise Fail("%s %s without host fallback_mode; "
                           "only GREEN grafts and only "
                           "YELLOW-AIRLOCK airlocks (NOT "
                           "GRAFTED), fail closed"
                           % (seam["id"], seam["bucket"]))
            if seam["bucket"] == "GREEN" and seam["denials"]:
                raise Fail("%s GREEN with denials" % seam["id"])
            if seam["bucket"] == "GREEN" and \
                    seam.get("fallback_mode") != "graft":
                raise Fail("%s GREEN without graft fallback_mode"
                           % seam["id"])
            if seam["bucket"] == "GREEN" and \
                    seam.get("sector_exit_triggers"):
                raise Fail("%s GREEN with sector-special-11 "
                           "trigger sectors; GREEN is "
                           "true-graft-only" % seam["id"])
            if seam["bucket"] == "GREEN" and (
                    seam.get("trigger_assembly_segments") not in
                    (None, 1)
                    or seam.get("trigger_assembly_grouping") not in
                    (None, "single")):
                raise Fail("%s GREEN with a multi-segment trigger "
                           "assembly; GREEN is true-graft-only"
                           % seam["id"])
            hmin = seam.get("airlock_front_min_headroom")
            hmax = seam.get("airlock_trigger_min_unit_max_headroom")
            if hmin is not None and hmax is not None and \
                    hmax < hmin:
                raise Fail("%s trigger-unit min-of-max "
                           "headroom %s < pool min %s; "
                           "inconsistent, fail closed"
                           % (seam["id"], hmax, hmin))
            # R40 lane E4: -1/-1 is the only negative
            # headroom pair (no sector resolves); any
            # other negative, or a half-sentinel pair,
            # is inconsistent however bucketed.
            if (hmin is not None and hmin < -1) or \
                    (hmax is not None and hmax < -1) or \
                    (hmin is not None and hmax is not None
                     and (hmin == -1) != (hmax == -1)):
                raise Fail("%s airlock headroom min/unit-max "
                           "%s/%s outside the -1/-1 sentinel "
                           "pair; inconsistent, fail closed"
                           % (seam["id"], hmin, hmax))
            # GREEN is true-graft-only: strict pool minimum.
            if seam["bucket"] == "GREEN" and (
                    hmin is None or hmin < MIN_CLEARANCE):
                raise Fail("%s GREEN with airlock front "
                           "headroom min %s < %d; GREEN is "
                           "true-graft-only, fail closed"
                           % (seam["id"], hmin, MIN_CLEARANCE))
            # YELLOW-AIRLOCK: per-unit existence proof
            # (synthesized void ceiling covers inheritance),
            # or R77 adjacent-standable switch-reach proof
            # re-derived from the echoed units -- the proven
            # flag alone is never trusted. R78: assembly count
            # is the echoed trigger_assemblies fact
            # (seam_record), never len(units) -- dropping a
            # unit from a re-hashed manifest now breaks the
            # count instead of tautologically re-deriving it.
            # Absent echo (pre-R78 manifest) fails closed.
            adjacent_ok = False
            units = seam.get("airlock_adjacent_reach_units")
            if units is not None:
                if not isinstance(units, list):
                    raise Fail("%s adjacent-reach units not a "
                               "list; fail closed" % seam["id"])
                adjacent_ok, reasons = adjacent_reach_verdict(
                    units, seam.get("trigger_assemblies"),
                    seam.get("sector_exit_triggers") or 0, hmax)
                if seam.get("airlock_adjacent_reach_proven") \
                        is not adjacent_ok:
                    raise Fail("%s adjacent-reach proven flag "
                               "%r != re-derived %r (%s); fail "
                               "closed" % (seam["id"],
                                           seam.get(
                                               "airlock_adjacent_"
                                               "reach_proven"),
                                           adjacent_ok,
                                           "; ".join(reasons)))
            elif seam.get("airlock_adjacent_reach_proven"):
                raise Fail("%s adjacent-reach proven without "
                           "units; fail closed" % seam["id"])
            if seam["bucket"] == "YELLOW-AIRLOCK" and (
                    hmax is None or (hmax < MIN_CLEARANCE
                                     and not adjacent_ok)):
                raise Fail("%s YELLOW-AIRLOCK with trigger-"
                           "unit min-of-max headroom %s < %d; "
                           "some chosen exit has no standable "
                           "trigger sector or adjacent-reach "
                           "proof, fail closed"
                           % (seam["id"], hmax, MIN_CLEARANCE))
            if seam["bucket"] == "YELLOW-AIRLOCK" and any(
                    d.get("rule") == "A-AIRLOCK-HEADROOM"
                    for d in seam["denials"]):
                raise Fail("%s YELLOW-AIRLOCK carrying "
                           "A-AIRLOCK-HEADROOM denial; "
                           "inconsistent, fail closed"
                           % seam["id"])
            if seam["bucket"] == "YELLOW-AIRLOCK" and \
                    seam.get("fallback_mode") != "airlock":
                raise Fail("%s YELLOW-AIRLOCK without airlock "
                           "fallback_mode" % seam["id"])
            if seam["bucket"] in ("YELLOW", "YELLOW-AIRLOCK",
                                  "RED") and not seam["denials"]:
                raise Fail("%s %s without an audit denial"
                           % (seam["id"], seam["bucket"]))
            for denial in seam["denials"]:
                if not denial.get("rule") or not denial.get("reason"):
                    raise Fail("%s denial missing rule/reason"
                               % seam["id"])
            if seam["bucket"] == "RED":
                cls = ("structural"
                       if seam.get("operation_boundary") or any(
                           k in HARD_KIND_RULES
                           for k in seam.get("kinds", []))
                       else "mainline")
                red_class_counts[cls] += 1
                for rule in [d["rule"] for d in seam["denials"]]:
                    red_by_rule.setdefault(rule, set()).add(
                        seam["id"])
                    red_classes[cls].setdefault(
                        rule, set()).add(seam["id"])
        # R41 lane SIGIL: clusters were unchecked -- a
        # re-hashed manifest could claim one GREEN cluster
        # across the SIGIL boss-exit and secret seams
        # (E5M6..E5M9) and pass. A cluster may
        # only join consecutive maps over a non-RED seam
        # that itself records cluster_join, its bucket must
        # be the one manifests() derives from its inside
        # seams, and clusters partition the Operation's
        # maps exactly (no invented or duplicated map).
        seam_by_pair = {(s["src"], s["dst"]): s
                        for s in doc["seams"]}
        clustered = []
        for cluster in doc["clusters"]:
            cluster_count += 1
            origins = cluster["origins"]
            if not origins:
                raise Fail("%s empty cluster; fail closed"
                           % cluster.get("id"))
            clustered.extend(origins)
            inside = []
            for src, dst in zip(origins, origins[1:]):
                seam = seam_by_pair.get((src, dst))
                if seam is None or seam["bucket"] == "RED" or \
                        not seam.get("cluster_join"):
                    raise Fail(
                        "%s cluster joins %s>%s over %s; a "
                        "cluster never crosses a hard break, "
                        "boundary, or denied seam (no "
                        "invented secret leg), fail closed"
                        % (cluster.get("id"), src, dst,
                           "no seam" if seam is None
                           else "%s cluster_join=%s"
                           % (seam["bucket"],
                              seam.get("cluster_join"))))
                inside.append(seam)
            want = ("SINGLETON" if len(origins) == 1 else
                    "GREEN" if all(s["bucket"] == "GREEN"
                                   for s in inside)
                    else "YELLOW-AIRLOCK" if any(
                        s["bucket"] == "YELLOW-AIRLOCK"
                        for s in inside)
                    else "YELLOW")
            if cluster["bucket"] != want:
                raise Fail("%s cluster bucket %s != %s derived "
                           "from its inside seams; GREEN is "
                           "true-graft-only, airlock NOT "
                           "GRAFTED, fail closed"
                           % (cluster.get("id"),
                              cluster["bucket"], want))
        if sorted(clustered) != sorted(
                m["id"] for m in doc["maps"]):
            raise Fail("%s clusters do not partition the "
                       "Operation maps exactly; fail closed"
                       % doc["operation"])
    if len(seen_maps) != 196 or len(set(seen_maps)) != 196:
        raise Fail("manifests cover %d maps (%d unique), want 196"
                   % (len(seen_maps), len(set(seen_maps))))
    if len(index["operations"]) != 30:
        raise Fail("want 30 operations, have %d"
                   % len(index["operations"]))
    if not _is_int(index["totals"].get("seams")) or \
            seam_count != index["totals"]["seams"]:
        raise Fail("seam count %d != index %d"
                   % (seam_count, index["totals"]["seams"]))
    # R41 lane SIGIL: index totals must match the manifests
    # they summarise, not merely hash-bind them.
    totals = index["totals"]
    if not isinstance(totals.get("seam_buckets"), dict) or \
            any(not _is_int(v)
                for v in totals["seam_buckets"].values()) or \
            not _is_int(totals.get("denials")) or \
            not _is_int(totals.get("clusters")) or \
            bucket_counts != totals["seam_buckets"] or \
            denial_count != totals["denials"] or \
            cluster_count != totals["clusters"]:
        raise Fail("index totals (buckets %s, denials %d, "
                   "clusters %d) do not match the manifests; "
                   "fail closed"
                   % (bucket_counts, denial_count, cluster_count))
    # R31: denial-report red_groups must match the manifests.
    with open(os.path.join(out, "denial-report.json"),
              encoding="utf-8") as fh:
        denial_doc = json.load(fh)
    reported = {g["rule"]: set(g["seams"])
                for g in denial_doc.get("red_groups", [])}
    if reported != red_by_rule:
        raise Fail("denial-report red_groups do not match the "
                   "RED seams in the manifests")
    # R37: red_decomposition must partition the manifests'
    # RED seams exactly (structural + mainline, per rule).
    decomp = denial_doc.get("red_decomposition")
    if not isinstance(decomp, dict) or \
            set(decomp) != {"structural", "mainline"}:
        raise Fail("denial-report red_decomposition missing "
                   "structural/mainline classes")
    for cls in ("structural", "mainline"):
        if not _is_int(decomp[cls].get("seams")) or \
                decomp[cls].get("seams") != red_class_counts[cls]:
            raise Fail("red_decomposition %s count %s != "
                       "manifests %d"
                       % (cls, decomp[cls].get("seams"),
                          red_class_counts[cls]))
        reported_cls = {g["rule"]: set(g["seams"])
                        for g in decomp[cls].get("rules", [])}
        if reported_cls != red_classes[cls]:
            raise Fail("red_decomposition %s rules do not "
                       "match the RED seams in the manifests"
                       % cls)
    print(json.dumps({"check": "PASS", "maps": 196, "operations": 30,
                      "seams": seam_count}, sort_keys=True))
    return 0


def main(argv):
    try:
        if len(argv) >= 2 and argv[1] == "compile":
            return cmd_compile(argv[2:])
        if len(argv) >= 2 and argv[1] == "check":
            return cmd_check(argv[2:])
        print(__doc__, file=sys.stderr)
        return 2
    except (Fail, OSError) as e:
        print("auto_stitch: %s" % e, file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
