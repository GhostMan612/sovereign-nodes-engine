# UltraDooM / Sovereign Nodes Engine — Round 41 integration

Date: 2026-12-21 (CST). Base `fedf4dc` (R40 head, draft
PR #11, JVM 814/814, Python 155/155, census GREEN 0 /
YELLOW-AIRLOCK 111 / RED 117, denials 767, clusters 85,
k=0, corpus 0/8 demo-sync PARKED not closed, D5 FULL
10823 parked, anchor `5eefbb22…`). Feat `6de18b8`.
Two lanes integrated: SIGIL (Python) + renderer (JVM).
Flagged device lane
`call_01a299bf1a2c7737998fe18feac2888b` untouched. No
WAD/music/pack payload in git, no BYO, no workflow
edits, no DNA headers. GREEN true-graft-only; airlock
NOT GRAFTED, labelled. PR #11 merge remains Glenn's
call — not merged.

## Lane SIGIL — hard seams stay hard in manifest check

E5/E6 lump naming is assumed and no secret leg is
verified for either chapter, so boss-exit
(E5M7→E5M8, E6M7→E6M8), unverified-secret-host
(E5M8→E5M9, E6M8→E6M9), chapter, and
Operation-boundary seams are RED/host — never grafted,
never airlocked, never co-resident, however perfect
the census geometry and airlock claim. Compile already
bucketed them so; manifest `check`
(`scripts/auto_stitch.py`) now enforces it directly —
previously clusters were unchecked, so a re-hashed
manifest claiming one GREEN cluster across E5M6..E5M9
passed, and a hard seam flipped to GREEN was caught
only if the denial report disagreed. `check` rejects
any hard-break/boundary seam not RED/host/unjoined,
any RED seam with `cluster_join`, YELLOW/RED without
host fallback, a cluster joining over a
missing/RED/unjoined seam or carrying a bucket its
inside seams do not derive (GREEN true-graft-only,
airlock NOT GRAFTED), clusters that do not partition
their Operation's maps exactly, and index totals that
do not match the manifests. Schema stays /8, no census
field added, no bucket rule changed, no conversion.

## Lane renderer — spectre fuzz / fake contrast / fire-sky

- **Spectre fuzz**: editor type 58 drew as a solid
  demon. Now `drawSprite(fuzz=true)` for type 58 only
  (keyed on type, not prefix; demon 3002 / dead-demon
  21 stay solid): each opaque texel writes the
  background pixel displaced vertically by a
  deterministic hash offset in {−1,0,+1} of (x, y,
  tic), darkened through colormap step 6. Column
  snapshot prevents smear cascade. Cosmetic only,
  never playsim RNG; same tic identical, shimmer
  animates across tics. Documented shape, not a
  byte-exact vanilla fuzz table (clean-room).
- **Fake contrast**: axis-aligned walls get the
  documented vanilla light step — north-south linedef
  (constant x) one step darker, east-west (constant
  y) one step brighter, diagonal unchanged; one step
  = 16 light units. Orientation off the linedef's own
  vertexes; missing/degenerate vertex fails closed to
  no adjustment. Walls only (incl. masked midtextures
  via shared seg shade); visplanes/sprites keep
  sector light. Golden frames hold only because
  synthetic fixture colormaps are identity — with a
  real COLORMAP, axis-aligned walls shift one step by
  design.
- **Fire-sky cache hardening**: key is now
  `(name, palette list)` (colliding-hash palettes no
  longer share a fire); bounded access-order LRU max
  8; tic going backwards re-primes a fresh fire;
  palette indices coerced 0..255 at the boundary;
  `fireUpdateTics` coerced ≥1 at the divide site
  (direct `SkyDef(fireUpdateTics=0)` previously
  divide-by-zero crashed); synchronized.
  `internal fireSkyCacheSize()` is the boundedness
  proof hook.

## Census

Not re-measured (no producer/schema/bucket-rule
change). R38 schema/8 census stands: **GREEN 0 /
YELLOW 0 / YELLOW-AIRLOCK 111 / RED 117**, denials
**767**, clusters **85**, k=0.

## Tests (integrator-run)

- JVM full suite **819/819** (= 814 + 5 new
  `RendererAuditR41Test`; manual kotlinc-direct route,
  Gradle distribution unreachable from VM:
  engine-core+vanilla+ext 789/789, tools-wad 30/30,
  0 skipped).
- Python **157/157** (scripts 56, qa 43,
  corpus-oracle 58).
- `qa_validate` on `docs/qa/runs` after this filing:
  see QA JSON.

## Open / Glenn calls

- PR #11 merge: Glenn's call, not merged.
- Device/real-WAD visual check owed at R41 head
  (spectre shimmer + corner contrast in a real
  COLORMAP; airlock walk/HUD), device UNTESTED R41
  head; flagged device lane
  `call_01a299bf1a2c7737998fe18feac2888b` untouched.
- Corpus 0/8 demo-sync PARKED not closed, no DNA
  headers; D5 FULL 10823 parked; anchor `5eefbb22…`
  unchanged.
