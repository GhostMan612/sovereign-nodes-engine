# UltraDooM / Sovereign Nodes Engine — Round 36 integration

Date: 2026-12-21 (CST). Base `486c077` (R35 head, draft
PR #11, JVM 792/792, Python 146/146, census GREEN 0 /
YELLOW-AIRLOCK 97 / RED 131, denials 773, clusters 99,
corpus 0/8 demo-sync PARKED not closed, D5 FULL 10823
parked, anchor `5eefbb22…`). No WAD/music/pack payload in
git, no BYO, no workflow edits, no DNA headers. GREEN
true-graft-only; airlock NOT GRAFTED, labelled. PR #11
merge remains Glenn's call — not merged.

## Lane-cap — linedef cap 10,000 assumed -> 65,535 measured

Glenn go-ahead covering R35 flag-stop
`call_01a2974202097563ab7e7191f0a28852` taken as given.
Inventory: the assumed 10,000 cap lived in exactly two
live places (`ClusterPlan.MAX_CLUSTER_LINEDEFS` and its
`scripts/auto_stitch.py` mirror); no downstream code
truncates at 10,000 or any 16-bit width (all indices Int,
node children 31-bit since R32, BLOCKMAP rebuilt as
IntArray, baked lump in-memory only). Synthetic
measurement (VM, census ratio ~6 lines/sector): bake
42,718 linedefs 1.12–1.92 s / 39.9 MB heap, 65,535
1.41–1.63 s / 66.1 MB, LOS 0.35 / 0.56 ms per call;
singleton probes to 200,000 scale linearly, no cliff.
65,535 is the documented u16 linedef-index ceiling of
the seg/BLOCKMAP lump fields (0xFFFF terminator /
no-sidedef sentinel) — a chosen fail-closed bound, not
a measured failure point; device frame budget UNTESTED.
Cap raised in engine + Python mirror + MapSmoke audit
needle + AUTO-STITCH doc; +4 JVM `ClusterCapTest`
(65,535 pass / 65,536 deny, singleton exempt at 200,000,
42,718 bake whole, 65,536 bake denied whole), +2 Python.

## Lane-census — producer + schema /6 mirror of R35

Auto-stitch schema /5 -> /6: `geometry.sector_exit_triggers`
required (absent = missing geometry, never assumed
zero; negative fails closed), any sector trigger denies
true graft (`G-SECTOR-TRIGGER`, airlock at best), sector-
only / single-beside-sector / unified-covering-sector
resolution mirrors `SeamCorridor.resolveAssemblies`.
Outside-git producer: headroom gate is
`auto_stitch.MIN_CLEARANCE` (56) by construction, emits
sector-trigger counts, and (integrator) prints the cap
mirror `auto_stitch.MAX_CLUSTER_LINEDEFS` (65,535) so
drift is visible; consumer applies `C-LINEDEF-CAP` to
emitted linedef counts. +2 Python tests. Integrator
merge: one overlapping hunk (SCHEMA line adjacent to
cap constant) hand-merged, both changes preserved.

## Census — RE-MEASURED R36 with cap mirror (aggregate only)

228 seams, compile + check PASS, producer re-run
byte-identical, census input byte-identical to lane
input (only consumer cap changed the buckets):

- **GREEN 0 / YELLOW 0 / YELLOW-AIRLOCK 111 / RED 117**,
  clusters **85**, denials **759**.
- Pre-cap-mirror schema-/6 measure (lane): YA98/RED130,
  clusters 98, denials 772 (RUST:MAP07>MAP08 sector-exit
  conversion from R34 YA97/RED131; headroom flips
  NRFTL:MAP03>MAP04 + RUST:MAP12>MAP13 held RED by cap).
- Cap 65,535 converts exactly **13 seams RED ->
  YELLOW-AIRLOCK** (clusters 98 -> 85, denials 772 ->
  759, `C-LINEDEF-CAP` records 13 -> 0): E5:E5M3>E5M4,
  E5:E5M6>E5M7, E6:E6M3>E6M4, NRFTL:MAP03>MAP04,
  RUST:MAP02>MAP03, RUST:MAP03>MAP04, RUST:MAP05>MAP06,
  RUST:MAP08>MAP09, RUST:MAP09>MAP10, RUST:MAP12>MAP13,
  RUST:MAP13>MAP14 (42,718 join), RUST:MAP14>MAP15,
  TNT:MAP13>MAP14. No seam remains cap-denied; GREEN
  stays 0 measured — every conversion is airlock, NOT
  GRAFTED.
- Producer aggregate: 175 maps, 115 mainline seams,
  airlock_proven 111, sector-trigger seams 2 (7 trigger
  sectors), min_clearance 56, max_cluster_linedefs 65535.
- Default built-in census: GREEN 0 / YELLOW 115 /
  YELLOW-AIRLOCK 0 / RED 113, denials 696, check PASS.

## Verified (integrator-run)

- JVM suite **796/796** (792 + 4 ClusterCapTest), manual
  kotlinc 2.2.10 + JUnit console, `-Dsne.repoRoot` set.
  app-android compile CI-evidence only (no Android SDK).
- Python **150/150** (scripts 49 + qa 43 + corpus-oracle
  58; was 146, +2 cap +2 census).
- Anchor `5eefbb22…`: no anchor-path change (cap is a
  bake/plan gate, census is Python schema), suite
  replay/hash tests green; corpus 0/8 parked, FULL
  10823 parked, demo-sync NOT claimed.
- Smoke not re-run R36; Freedoom 68/0/128 (R34) and
  official 175/0/21 (R32) stand labelled. Real-pack
  MAP13+MAP14 bake/airlock synthetic-only (42,718);
  shelf-span gate for that join is a census fact the
  YA bucket already reflects, device walk owed.
- CI verified after push on exact head (PR #11).

## Limits / Glenn calls

- Device UNTESTED at R36 head: bake time/heap/LOS at
  42,718+ and airlock walk/HUD owed, incl. sector-11
  exit and a 56–63 headroom airlock.
- Raising cap past 65,535 wants device timing first.
- PR #11 merge Glenn's call.
