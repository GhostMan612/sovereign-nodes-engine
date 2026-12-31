# Deterministic auto-stitcher (Round 28 lane A)

`scripts/auto_stitch.py` compiles the 196-map campaign census
(175 chapter maps + 21 secret branches, mirroring `Campaign.kt`)
into 30 Operation manifests with GREEN / YELLOW /
YELLOW-AIRLOCK / RED seam buckets (schema auto-stitch/9, R77 adjacent-standable switch-reach; /8 R38: synthesized
void-airlock ceiling + per-trigger-unit standability proof; /7 R37
front-headroom minimum + RED decomposition; /6 R36 sector-special-11
triggers; /5 R34 unified-all grouping)
and an exact audit rule + reason for every denied or deferred graft.
It is a batch compiler only: it reads no WAD/music payload, bakes
nothing, and claims no graft acceptance. Demo-sync stays parked
(corpus 0/8, FULL 10524 re-baselined R72, anchor untouched).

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
  like assembly fronts (per-unit headroom ≥ 56 per R38
  below, sidedef present, non-secret entry).
- **Airlock front-headroom evidence (R38, schema /8)** —
  `geometry.airlock_front_min_headroom` and
  `geometry.airlock_trigger_min_unit_max_headroom` (both required;
  absent is missing geometry, never assumed; max < min
  fails the census closed) are, respectively, the pool
  minimum ceiling-floor over every chosen-assembly front
  sector and every sector-special-11 trigger sector, and
  the minimum over trigger units (one chosen assembly, or
  one sector-11 trigger sector) of that unit's maximum
  ceiling-floor (-1/-1 when no such sector resolves).
  R38 splits the R37 gate into
  its two facts, mirroring `SeamCorridor.planAirlock`:
  (1) true graft stays strict — minimum below 56 (=
  player height) denies the graft with
  `G-FRONT-HEADROOM`, GREEN true-graft-only, retained in
  a YELLOW-AIRLOCK seam's `denials[]`; (2) the void
  airlock ceiling is synthesized up to inherited
  floor + 56 (void sector only, int16-capped, authored
  sectors unchanged, walls one-sided/REJECT-isolated),
  so airlock standability is a per-trigger-unit existence
  proof (one standable segment front per assembly, every
  sector-11 trigger sector standable — R34/R35 preserved)
  — unit min-of-max below 56 denies
  the airlock with `A-AIRLOCK-HEADROOM` however
  `airlock_proven` claims, RED/host. Seam records echo
  min/unit-max; `check` rejects GREEN with sub-56/missing
  pool minimum, YELLOW-AIRLOCK with sub-56/missing unit
  min-of-max or carrying `A-AIRLOCK-HEADROOM`, and any
  unit value < pool minimum.
  Official census re-measured R38 (outside-git producer
  emits both facts; aggregate only): schema /7 step
  confirmed the R37 forecast exactly (**GREEN 0 /
  YELLOW-AIRLOCK 111 / RED 117**, clusters 85, denials
  **763**, RED 113 structural + 4 mainline
  DOOM2 MAP22>MAP23, TNT MAP04>MAP05, MAP20>MAP21,
  MAP26>MAP27, all four pool minima below 56, none
  missing); schema /8 then measured per-unit min-of-max
  below 56 on all four (k = 0 conversions): **GREEN 0 /
  YELLOW-AIRLOCK 111 / RED 117**, clusters **85**,
  denials **767** (each final-4 seam carries both
  `G-FRONT-HEADROOM` and `A-AIRLOCK-HEADROOM`). The
  synthesized ceiling therefore converts none of the
  final 4 — no standable trigger unit is proven for any
  of them; they stay RED/host. A schema-/7 census (min
  only) fails closed to YELLOW/host on the missing unit
  value — do not re-census with the old producer.
  **Real-pack census refreshed R71 (28 Dec 2026):**
  producer rebuilt with both headroom facts, the
  sector-special-11 fact and R49 skip-seam inclusion
  against the current roster (R61-R64 secret legs
  E3M6/E4M2/E5M6/E6M3, skips, moved boundaries), run
  twice byte-identical, compile + check PASS:
  **GREEN 0 / YELLOW-AIRLOCK 116 / RED 112**,
  clusters **80**, denials **791** (stale R38:
  111/117, 85, 767). Net +5 airlock = 9 skip seams
  YELLOW-AIRLOCK under R49 minus 4 mainline seams
  that became Operation boundaries (E3M2>E3M3,
  E4M6>E4M7, E5M5>E5M6, E6M4>E6M5); RED 108
  structural + the same final-4 mainline RED/host.
  GREEN stays 0 measured, airlock NOT GRAFTED.
  Detail: `swarm-r71-2026-12-28/STATUS-ROUND71-2026-12-28.md`.
  This is the pre-R79 baseline: the R79 reviewed-choice
  conversion (adjacent-reach bullet below) moves the
  final-4 to YELLOW-AIRLOCK. **Re-census VERIFIED R80
  (29 Dec 2026):** producer regenerated + persisted
  outside git, compile + check PASS — GREEN 0 /
  YELLOW-AIRLOCK 120 / RED 108, clusters 76, denials
  **786** correct-field (**787** in the legacy counting
  that produced this baseline; baseline denials are 790
  correct / 791 legacy — the extra legacy denial is one
  spurious `G-PORTAL-SECRET` from the carried
  tag-9-vs-special-9 `portal_secret` field defect on
  TNT MAP05>MAP06, unrelated to the final-4).
  **Dynamic-sector reachability: spec only, not
  implemented, no boolean accepted (R39 bound).** The
  final-4 unit min-of-max measured < 56 on all four
  (R38 census above; minima below 56, not a 48–55 band),
  so conversion would need lump-proven evidence that at
  trigger time some sector in every trigger unit reaches
  headroom ≥ 56 standable, with authored sectors never
  mutated by the proof, the result at best
  YELLOW-AIRLOCK / VOID_AIRLOCK labelled NOT GRAFTED
  (GREEN stays true-graft-only), and any gap denying to
  RED/host. The proof bound — every obligation, fail
  closed on any unknown — is:
  (1) mover inventory: per pool sector, its tag and
  every linedef special that can move its floor or
  ceiling (manual/tagged door, lift, crusher, floor/
  ceiling mover, generalized Boom forms, close-stay /
  close-delay-open door kinds), resolved against the
  engine registry, unknown specials denying;
  (2) no competing mover: no other inventoried mover
  can lower that headroom below 56 before or while the
  trigger fires, and neighbour sectors the target
  height derives from (door lowest-neighbour ceiling
  − 4, lift neighbour floors) are themselves static or
  proven under the same bound, acyclically;
  (3) activation reachability: the player can reach and
  fire the mover from a standable sector before the
  exit trigger, with key/switch/one-way/repeatability
  gating proven, not assumed from authored-map
  completability;
  (4) standable window: resulting floor/ceiling give
  headroom ≥ 56 with a walkable step in, the state
  latches or its wait/return timing provably covers
  reaching the kind-specific trigger point (switch
  press / walk-over crossing / gun LOS / sector-11
  occupancy at health < 11) inside the host proximity
  radius, and closing/crushing cannot trap or kill the
  player in the pool sector;
  (5) entry path: a sector-graph path from source entry
  to the activation and trigger points that does not
  over-approximate locked, one-way, or damaging
  sectors.
  Not implemented because none of (1)–(5) is discharged
  by the lump facts the bake/census currently carry:
  the final-4 geometry is aggregate-only in git (no
  per-sector mover inventory), activation and entry
  reachability are not modelled, and a Kotlin-only
  conversion would diverge from the census mirror — a
  future implementation must land engine proof,
  outside-git producer facts, and a schema bump
  together, then re-census before any k > 0 claim.
  Until then a census field claiming dynamic
  reachability (any spelling/value) is unknown in
  schema /9 and fails closed, and synthetic door /
  locked-door / tagged-lift shapes deny host fallback
  in `SeamAirlockCeilingTest`; converting would also
  drop the explicit host-driven shortcut for that seam,
  which is Glenn's design call, not a proof consequence.
- **Adjacent-standable switch-reach (R77, schema /9)** —
  the R39 dynamic premise is disproven on the final-4
  lumps (DOOM2 MAP22>MAP23, TNT MAP04>MAP05,
  MAP20>MAP21, MAP26>MAP27): every alcove front sector
  is tag 0 with no bounding specials and no tagged
  movers, static at 32/32/16/54, never reaching 56.
  The authored shape is a recessed exit-switch alcove
  pressed from the standable neighbour (host proximity
  <= 48, use range 64; worst-case centre distance
  32/24/28/24). Engine `planAirlock` and the census
  mirror now accept the per-unit proof in
  `auto_stitch.py` (switch only, static alcove, one
  opening >= 32 to a standable non-secret neighbour,
  no competing mover -- teleport tags resolved,
  depth + radius 16 <= 48, entry path discharged).
  Conversion is YELLOW-AIRLOCK at best,
  `G-FRONT-HEADROOM` retained, GREEN true-graft-only.
  **R79 reviewed-choice conversion (29 Dec 2026):**
  sector-graph BFS over openings/doors/teleports does
  not reach the neighbour on 3 of 4 without modelling
  keys/switch sequencing/lifts, and authored
  completability is never assumed, so the entry path
  is discharged by reviewed choice instead: Glenn
  said "You decide" 29 Dec 2026 and the Phoenix call
  is recorded verbatim as
  `FINAL4_REVIEWED_CHOICE_EVIDENCE` in
  `auto_stitch.py` ("Glenn 'You decide' 29 Dec 2026
  (chat); Phoenix reviewed-choice: final-4 entry path
  accepted, RED->YELLOW-AIRLOCK (host shortcut
  dropped); adjacent-reach proof
  red112-2026-12-28/REPORT.md"). The outside-git
  producer overlay emits `reviewed-choice` units
  carrying that exact evidence string on the final-4
  low alcove units (front/neighbour/depth/opening
  32/120/16/32, 32/72/8/32, 16/64/12/32, and MAP26
  unified-all standable 128 + 54/70/8/56), converting
  them RED -> YELLOW-AIRLOCK and dropping the
  host-driven shortcut for those seams. Expected
  re-census against the R71 baseline (GREEN 0 /
  YELLOW-AIRLOCK 116 / RED 112, denials 791):
  **GREEN 0 / YELLOW-AIRLOCK 120 / RED 108** (all
  structural), denials **787** (-4: only
  `A-AIRLOCK-HEADROOM` drops per seam;
  `G-FRONT-HEADROOM` is retained in the
  YELLOW-AIRLOCK `denials[]` -- the red112 report's
  -8 double-counted the retained G- denial, verified
  on the synthetic final-4 shapes in
  `test_final4_reviewed_choice_conversion_r79`).
  Full real-pack re-census VERIFIED at R80: producer
  regenerated from the vault packs and persisted
  outside git (`~/workspace/r79-final4-2026-12-29/`,
  aggregate only, re-run byte-identical); overlay =
  units + `airlock_proven` flip where the adjacent-reach
  units discharge the unit gate (literal units-only
  merge and stripped-evidence control both fail closed
  YA116/RED112). Result GREEN0/YA120/RED108, clusters
  76, denials 786 correct-field / 787 legacy (baseline
  790/791; legacy extra = spurious `G-PORTAL-SECRET`
  tag-9 defect, TNT MAP05>MAP06). Without the
  evidence string (missing/blank/whitespace) the same
  units stay RED/host. R78 audit
  trail: a `reviewed-choice` unit must carry
  `entry_path_evidence`, a non-empty string recording
  the Glenn decision reference (board comment / chat /
  date) -- a bare reviewed-choice is unauditable and
  fails closed in `adjacent_reach_verdict`; the field
  is optional on `sector-graph` units and validated as
  a non-empty string when present (schema /9
  compatible). Seam records also echo
  `trigger_assemblies` so `check` re-derives the
  adjacent-reach unit count against the census fact,
  not `len(units)`, plus `trigger_count` /
  `trigger_assembly_choice` so `check` cross-validates
  assemblies against grouping/segments on GREEN /
  YELLOW-AIRLOCK seams with the same helpers
  `audit_geometry` uses — a coordinated tamper (drop a
  unit and set `trigger_assemblies: 1` under a
  `unified-all` grouping, which requires assemblies > 1)
  and every other audit-denied combo (segments over
  `trigger_count`, perimeter under 3, unified-all without
  the choice) fail closed however re-hashed. RED stays
  exempt: an inconsistent census legitimately compiles
  RED/host because the audit denied it. R79 pins the
  converted MAP26 shape end-to-end: untampered
  compile + check rc0, coordinated drop
  (unit + `trigger_assemblies: 1`) and
  stripped/blanked `entry_path_evidence` in a
  re-hashed manifest both fail check rc1
  (`test_check_rejects_final4_reviewed_choice_tamper`);
  synthetic alcove shapes also airlock in
  `SeamAirlockCeilingTest`.
- **Structural RED is terminal by design** — master
  42 + secret 24 + boss-exit 11 + bridge 10 (+ chapter
  / boundary overlap) = 108 structural: branch/secret
  snapshot semantics, boss/chapter host loads. Future
  census attacks should not re-derive them; conversion
  would be a semantics redesign, not a stitch fix.
  The 21 sole-rule O-BOUNDARY mainline seams are a
  repartition decision (Glenn/Claude), not a proof gap.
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
               "airlock_front_min_headroom": 128,
               "airlock_trigger_min_unit_max_headroom": 128}}]
}
```

Partial census is allowed; unsupplied facts stay YELLOW. Unknown
maps/seams/fields, duplicates, and wrong types fail closed.
CI runs synthetic fixtures only (`scripts/test_auto_stitch.py`).

**Census mirror never weaker than the engine (R40 lane E4,
guards only, schema stays /8, no conversion).** The mirror
previously accepted shapes `SeamCorridor` denies, smuggling
GREEN/YELLOW-AIRLOCK: signed `floor_step` now gates by
magnitude (engine `abs(srcFloor - dstFloor)`; -1000 was
GREEN, -24 still passes), `portal_width`/`min_stub` carry
the engine option ranges (even 64..256 / 8..256; negative
values shrank the y-overlap need), trigger/assembly/segment
counts must be non-negative with a physically possible
assembly count (zero assemblies beside recorded lines, or
more assemblies than lines, denies `G-TRIGGER-ASSEMBLY`
RED/host however `airlock_proven` claims), and headroom
negatives are only the -1/-1 no-sector sentinel pair (any
other negative or half-sentinel fails census load and
manifest `check`). No census field added, no bucket rule
changed for in-range facts: the R38 census (GREEN 0 /
YELLOW-AIRLOCK 111 / RED 117, denials 767, final-4
RED/host, NOT GRAFTED) stands without re-measurement
unless the outside-git producer emitted out-of-range
values, which would now fail closed instead of bucketing.

**SIGIL hard seams stay hard in the manifest (R41 lane
SIGIL, guards only, schema stays /8, no conversion;
R64 supersedes the unverified-leg claim below: verified
legs E5M6→E5M9→E5M7 and E6M3→E6M9→E6M4, Glenn
approved, secret/secret-return hard, skips mainline,
E5M8/E6M8 host nothing).**
E5/E6 lump naming is assumed and (at R41) no secret leg
was verified for either chapter, so the boss-exit
(E5M7→E5M8, E6M7→E6M8), unverified-secret-host
(E5M8→E5M9, E6M8→E6M9), chapter, and Operation-boundary
seams are RED/host, never grafted, never airlocked,
never co-resident however perfect the census geometry
and airlock claim. Compile already bucketed them so;
manifest `check` now enforces it directly — previously
clusters were unchecked, so a re-hashed manifest
claiming one GREEN cluster across E5M6..E5M9 passed,
and a hard seam flipped to GREEN was caught only if
the denial report disagreed. `check` rejects any
hard-break/boundary seam not RED/host/unjoined, any
RED seam with `cluster_join`, YELLOW/RED without host
fallback, a cluster joining over a missing/RED/unjoined
seam or carrying a bucket its inside seams do not
derive (GREEN true-graft-only, airlock NOT GRAFTED),
clusters that do not partition their Operation's maps
exactly, and index totals that do not match the
manifests. No census field added, no bucket rule
changed: the R38 census stands without
re-measurement.

**NERVE structure is not manifest-editable (R43 lane
NERVE, guards only, schema stays /8, no conversion).**
Plan data: NRFTL is 9 maps (MAP01..MAP09, naming assumed)
between Doom II and Plutonia, MAP09 is the finale by the
generic `normalFinaleIndex` rule (no boss is named in
repo), and no in-chapter secret leg is listed for NRFTL
(E3–E6/NRFTL/RUST fail closed in `CampaignMaps`) — the
sole secret overlay is the Master pair hosted at LEVEL4
(Express Elevator, nested Bad Dream, return MAP05). The
bridge (Doom II MAP30→NRFTL MAP01, MAP09→Plutonia MAP01),
master/master-return, Operation-boundary (MAP05→MAP06),
and boss-exit (MAP08→MAP09) seams stay RED/host/unjoined
however perfect the census. Compile already bucketed
them so, but `check` trusted the written kind/kinds/role:
a re-hashed manifest relabelling MAP08→MAP09 mainline
GREEN (totals/report edited to agree) passed. `check`
now re-derives the NRFTL roster/seam skeleton
(`_check_nerve_structure`) and requires an exact match —
no invented secret leg/map, no deleted/relabelled hard
seam, no role/host/partition move, no negative/bool
census numerics. No census field added, no bucket rule
changed: census stands without re-measurement, GREEN
true-graft-only, airlock NOT GRAFTED.
