# Deterministic auto-stitcher (Round 28 lane A)

`scripts/auto_stitch.py` compiles the 196-map campaign census
(175 chapter maps + 21 secret branches, mirroring `Campaign.kt`)
into 30 Operation manifests with GREEN / YELLOW /
YELLOW-AIRLOCK / RED seam buckets (schema auto-stitch/7, R37: airlock front-headroom
evidence + RED decomposition; /6 R36 sector-special-11
triggers; /5 R34 unified-all grouping)
and an exact audit rule + reason for every denied or deferred graft.
It is a batch compiler only: it reads no WAD/music payload, bakes
nothing, and claims no graft acceptance. Demo-sync stays parked
(corpus 0/8, FULL 10823, anchor untouched).

## Partition

Op1–Op3 are the existing stitch-plan rosters exactly
(Op1 E1M1–E1M5+E1M9, Op2 E1M6–E1M8+E2M1–E2M4,
Op3 E2M5–E2M9+E3M1+E3M2, clusters included). Every remaining
chapter segment splits into `ceil(n/7)` Operations of balanced
size in route order, verified secret legs inline
(E1/E2; MAP15→MAP31→MAP32→MAP16 in the 32-map chapters).
Branch maps attach to their host map's Operation (nested Bad Dream
with its parent), so each of the 196 maps is in exactly one
manifest. Op4–Op30 are this generated partition, not a
transcription of any external Ops document.

## Buckets

- **GREEN** — mainline seam whose supplied census geometry passes
  every `SeamCorridor.planSeam` gate (exactly one chosen trigger
  segment — a multi-segment assembly can never be GREEN,
  one-sided vertical on the source east edge, aligned destination
  west-edge entry wall, floor step ≤ 24, clearance ≥ 56 (= player height; R35),
  non-secret portal, unsplit seg, void gap ≥ 256, entry sector
  resolved) with cluster linedef (≤ 65,535 measured cap, R36) and shelf-span
  (≤ 65,536) caps proven from supplied counts. GREEN means
  eligible for `SeamCorridor.graft` to attempt, nothing more.
- **YELLOW** — mainline seam that may graft but is unverified
  (geometry, linedef census, or extents missing). Host-driven
  fallback until a real-pack census audit supplies them.
- **YELLOW-AIRLOCK** (R29) — graft denied/deferred but a
  host-assisted void airlock is census-proven
  (`airlock_proven`: one chosen trigger assembly, non-secret
  front/entry sectors, headroom, thing-free void rectangle).
  Explicitly **not GREEN** and never a graft claim; `denials[]`
  keeps the exact graft denial rules. Every seam also carries
  `fallback_mode`: `graft` | `airlock` | `host`. Trigger count
  clears on assembly proof (`trigger_assemblies: 1`) or an
  explicit reviewed choice (`trigger_assembly_choice: true`
  with several assemblies) — never nearest/longest. Distinct
  assemblies without a choice can neither graft nor airlock,
  whatever `airlock_proven` claims.
- **Unified assemblies (R30, Glenn choice A; extended R31)** —
  the census uses the engine's grouping rule for official-pack
  re-census: `trigger_assembly_grouping` is `single`,
  `collinear-contiguous` (contiguous segments, same
  special/kind, one sector common to the wall — shared back
  with fronts differing, the E2M3→E2M4 five-segment shape, or
  R31 shared front with backs differing), `closed-perimeter`
  (one closed simple perimeter, same special/kind, same front
  sector, backs may differ — the E3M1→E3M2 four-side shape),
  or `contiguous-chain` (R31: one open simple path turning a
  corner, same special/kind, same front sector, backs may
  differ), with `trigger_assembly_segments` the chosen
  assembly's segment count. Multi-segment (or unproven segment
  count) denies the graft with `G-TRIGGER-ASSEMBLY`:
  airlock-at-best, GREEN stays true-graft-only. Inconsistent
  grouping claims (perimeter under 3 segments, chain/collinear
  under 2, segments over `trigger_count`, grouping without an
  assembly count) fail closed to host fallback. Seam records
  echo grouping/segments; `check` rejects a GREEN seam
  carrying a multi-segment assembly.
- **Sector-special-11 triggers (R36, mirroring R35)** —
  `geometry.sector_exit_triggers` (required; absent is
  missing geometry, never assumed zero) counts authored
  damaging-exit sectors (special 11) in the source map. Any
  sector trigger denies the true graft (`G-SECTOR-TRIGGER`:
  no authored portal line to cut), airlock-at-best, GREEN
  stays true-graft-only; seam records echo the count and
  `check` rejects a GREEN seam carrying one. Resolution
  mirrors `SeamCorridor.resolveAssemblies`: a sector-only
  seam (0 trigger lines, 0 assemblies, grouping
  `sector-exit`, segments 0) resolves unchosen or under the
  trivial unified choice; one assembly beside sector
  triggers resolves unchosen; several assemblies beside
  sector triggers resolve only under unified-all (covers
  both); an explicit single-assembly choice does not cover
  sector triggers and fails closed to host. The census
  producer (outside git, aggregate only) mirrors the R35
  headroom gate (`MIN_CLEARANCE` 56 = player height, not
  64) in its airlock proof and gates sector-trigger sectors
  like assembly fronts (headroom ≥ 56, sidedef present,
  non-secret entry).
- **Airlock front-headroom evidence (R37)** —
  `geometry.airlock_front_min_headroom` (required; absent
  is missing geometry, never assumed) is the minimum
  ceiling-floor over every chosen-assembly front sector
  and every sector-special-11 trigger sector (-1 when no
  such sector resolves). The synthesized airlock sector
  inherits the trigger front floor/ceiling exactly and
  `SeamCorridor.planAirlock` gates every front/trigger
  sector at `minClearance` 56 (= player height), so a
  minimum below 56 denies the airlock with the exact rule
  `A-AIRLOCK-HEADROOM` however `airlock_proven` claims --
  RED/host, GREEN stays true-graft-only. Seam records echo
  the minimum; `check` rejects a GREEN/YELLOW-AIRLOCK seam
  carrying a sub-56 (or missing) minimum. Official census
  R36 (schema /6): RED 117 = 113 structural + 4 mainline,
  all four front-headroom 48-55; schema /7 forecast is
  unchanged (GREEN 0/YELLOW-AIRLOCK 111/RED 117) once the
  outside-git producer emits the minimum -- the 111 proven
  airlocks pass >=56 by the producer's own gate, the 4
  stay RED under the named rule instead of an unlabelled
  boolean. No conversion is claimed: converting the 4
  would need a synthesized airlock ceiling or a
  dynamic-sector reachability proof, neither of which the
  census evidences.
- **RED** — graft denied by rule: hard break (secret,
  secret-return, skip, chapter, bridge, boss-exit, master branch),
  Operation boundary, failed geometry gate (`G-*`) without a
  census-proven airlock, seam score below the planner floor 70
  (`S-SCORE`) without a census-proven airlock (R31: the score
  gates the graft, not the host-assisted crossing), or cluster
  cap exceeded (`C-*`, cluster split at that seam; cap-split
  seams are not co-resident and never airlock).

Every YELLOW/YELLOW-AIRLOCK/RED seam carries `denials[]` with a stable rule id,
reason, and evidence values. The default built-in census has no
geometry, so it yields **0 GREEN / 115 YELLOW / 0 YELLOW-AIRLOCK /
113 RED** over
228 seams and 81 candidate clusters — honest, not a failure.

## Usage

```sh
python3 scripts/auto_stitch.py compile --out <dir>
python3 scripts/auto_stitch.py compile --census <census.json> --out <dir>
python3 scripts/auto_stitch.py check --out <dir>
```

Output is deterministic (no timestamps): `op-01.json` …
`op-30.json`, `index.json` (totals + sha256 of every other file),
`denial-report.json` and `denial-report.md` (denials grouped by
rule, R31 `red_groups`: RED seams by denial rule with
sole-rule counts, overlap explicit, and R37
`red_decomposition`: RED partitioned into structural
(hard break / Operation boundary -- never converts) vs
mainline (the only convertible pool), each grouped by
denial rule with sole-rule counts; the classes sum to the
RED total). `check` re-verifies hashes,
196 unique maps, 30 Operations, that every
YELLOW/YELLOW-AIRLOCK/RED seam has a rule + reason (GREEN
requires `fallback_mode: graft`, YELLOW-AIRLOCK requires
`fallback_mode: airlock`), that `red_groups` matches the
manifests' RED seams, and that `red_decomposition`
partitions them exactly.

## Census input (real-pack opt-in, outside git)

```json
{
  "maps": [{"id": "E1:E1M1", "linedefs": 486,
            "width": 2048, "height": 1536}],
  "seams": [{"src": "E1:E1M1", "dst": "E1:E1M2", "seam_score": 89,
             "geometry": {"trigger_count": 1,
               "trigger_east_edge_vertical_one_sided": true,
               "dst_west_entry_wall": true, "y_overlap": 256,
               "floor_step": 8, "clearance": 128,
               "portal_secret": false, "seg_unsplit": true,
               "void_gap": 512, "entry_sector_resolved": true,
               "sector_exit_triggers": 0,
               "airlock_front_min_headroom": 128}}]
}
```

Partial census is allowed; unsupplied facts stay YELLOW. Unknown
maps/seams/fields, duplicates, and wrong types fail closed.
CI runs synthetic fixtures only (`scripts/test_auto_stitch.py`).
