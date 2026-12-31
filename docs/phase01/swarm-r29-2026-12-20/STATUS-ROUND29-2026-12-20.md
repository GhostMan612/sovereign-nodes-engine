# UltraDooM / Sovereign Nodes Engine — Round 29 integration

Date: 2026-12-20 (CST). Base `9f27276` (R28 head, draft
PR #11, JVM suite 746/746, Python 135/135, CI 8/8, corpus
0/8, D5 FULL 10823 parked, anchor `5eefbb22…`). Glenn
go-ahead despite flag
`call_01a295955df876bb856f3983cafe9afc` covered
implement/test/integrate/reviewer/Drive/git/CI/prune; no
new execution-risk flag tripped in integration. Clean-room
Route B: no Doom source consulted, no WAD/music/pack
payload in git, no BYO/import/SAF, no workflow edits, no
DNA headers. Demo-sync parked, not closed — not claimed.
PR #11 merge remains Glenn's call (not merged).

Lane patch `lane01-geometry-r29.patch` (118,650 B, sha256
`060473f1fac7d88150fb369d1ae533af26190788fcbb73388fb948dcab80c33a`,
13 files +1705/−178) applied clean on `9f27276`,
`git diff --check` clean. Feat commit `d23d63b`.

## What landed — trigger assemblies + void airlock

- **Trigger assemblies** (`StitchBake.kt`): pre-inert
  trigger facts (original special, kind SWITCH 11 /
  WALK_OVER 52 / GUN 197, front/back sector, endpoints)
  grouped into proven assemblies — same special/kind, same
  front+back sector, collinear and contiguous; gap/angle/
  kind/sector change = distinct assemblies, fail-closed.
  Explicit reviewed choice only via
  `StitchClusterSpec.triggerAssemblyChoices`; unchosen
  assemblies stay inert. COUNT denial clears only on one
  proven assembly or a valid spec choice — never
  nearest/longest. A multi-segment assembly still cannot
  true-graft (`CORRIDOR-TRIGGER-ASSEMBLY`); it airlocks.
- **Per-seam degradation** (`SeamCorridor.kt`): GRAFTED
  (existing proof unchanged) → VOID_AIRLOCK →
  HOST_DRIVEN_FALLBACK. Structural failures still deny
  synthesis whole; no seam synthesizing = Denied, input
  bake untouched. Hard-virtual seam kinds never
  graft/airlock.
- **Void airlock**: synthesized sector entirely in the
  512-unit void slab, four one-sided impassable
  sound-blocked walls, seam-tagged, floor/ceiling/flats/
  light inherited from the trigger front sector, special
  0, tag 60000+n, append-only (authored tables are exact
  prefixes, test-pinned), slab-BSP subsector,
  REJECT-isolated, blockmap rebuilt by the bake rule.
  Gates fail-closed to fallback (mainline physical seam,
  one chosen assembly, inert assembly lines, non-secret
  front sector, headroom ≥64, destination entry in bounds
  non-secret, void gap ≥256, thing-free rectangle).
  Labelled VOID_AIRLOCK / "NOT GRAFTED" in status, log,
  notes, smoke, EngineHost strings — never GRAFTED/GREEN.
- **Host** (`SeamHost.kt`, `EngineHost.kt`): modes
  GRAFTED / VOID_AIRLOCK / MIXED / HOST_DRIVEN_FALLBACK
  aggregate per-seam outcomes (e.g. `SEAM OP1-E1M1-E1M3:
  VOID AIRLOCK SEAMS=2 NOT GRAFTED`). Events
  `VOID_AIRLOCK_ENTERED` (chosen-assembly proximity →
  teleport to airlock west end facing east; no key
  reset/checkpoint) and `VOID_AIRLOCK_EXITED` (east
  threshold → destination entry; origin entry then fires
  key-reset/checkpoint exactly once). Proximity is to the
  chosen assembly only; `crossHostDriven` is
  fallback-only. One-way like fallback.
- **Smoke** (`MapSmoke.kt`): per-seam
  `seams=SEAM:..=VOID_AIRLOCK,...`; audit rules
  AIRLOCK-DENIED, CORRIDOR-TRIGGER-ASSEMBLY(-CHOICE),
  CORRIDOR-HARD-VIRTUAL. Graft denial reasons retained
  for every non-grafted seam.
- **Auto-stitch** (`scripts/auto_stitch.py`, schema /2):
  YELLOW-AIRLOCK bucket + `fallback_mode`
  graft|airlock|host per seam; census fields
  `trigger_assemblies`, `trigger_assembly_choice`,
  `airlock_proven`; GREEN stays true-graft-only (check
  enforces fallback_mode pairing).
  `docs/phase01/AUTO-STITCH.md` updated.

## Verified at integration (integrator-run)

- JVM suite (manual kotlinc 2.2.10 embeddable + JUnit
  Platform Console, JDK 21, TMPDIR under `~/workspace/`,
  Freedoom env supplied; 126 engine + 22 tools-wad
  sources): **756 tests found, 756 successful, 0 failed,
  0 skipped/aborted**, 86 containers (746 base + 10 net
  new: SeamAirlockTest ×8, SeamStatusSurface airlock ×1,
  SeamHost distinct-fallback ×1). @Test 746 → 756,
  production_sources 66 → 66 via `review_packet.py
  counts` base `9f27276` → feat `d23d63b`.
- Python **138/138** (corpus-oracle 58 + QA 43 + scripts
  37; +3 auto-stitch airlock/assembly tests).
- Auto-stitch compile+check integrator-reproduced:
  196 maps, 30 Operations, 81 clusters, 228 seams,
  **GREEN 0 / YELLOW 115 / YELLOW-AIRLOCK 0 / RED 113**,
  **696 denial records**, 33 files, check PASS —
  unchanged from R28 plus the empty YELLOW-AIRLOCK bucket
  (no geometry supplied, no airlock claimed in census;
  bucket is fixture-proven in Python tests only).
- Freedoom 0.13.0 smoke (opt-in, phase 1+2, integrator
  run inside suite): roster 196, **pass 68 / fail 0 /
  notPresent 128**. Cluster outcomes: OP1-E1M1-E1M3
  VOID_AIRLOCK (2/2), OP1-E1M4-E1M5 VOID_AIRLOCK (1/1),
  OP2-E1M6-E1M7 VOID_AIRLOCK (1/1), OP2-E2M1-E2M4 MIXED
  (E2M1>E2M2 + E2M2>E2M3 airlock, E2M3>E2M4 fallback),
  OP3-E2M6-E2M7 VOID_AIRLOCK (1/1), OP3-E3M1-E3M2
  HOST_DRIVEN_FALLBACK (0/1). Total: **grafted 0/9,
  void-airlock 7/9 (labelled NOT GRAFTED), fallback
  2/9** (before: grafted 0/9, fallback 9/9). Denials:
  CORRIDOR-TRIGGER-LINE ×7 + CORRIDOR-TRIGGER-COUNT ×2 +
  AIRLOCK-DENIED ×2 (the two COUNT seams). No graft
  acceptance claimed; airlock is host-assisted, not a
  graft.
- Why the 2 fallbacks: E2M3>E2M4 has 5 distinct
  WALK_OVER assemblies (5 front sectors, shared back);
  E3M1>E3M2 has 4 WALK_OVER lines same front/back sector
  but not collinear-contiguous. Both need an explicit
  spec choice naming the intended exit — not guessed;
  that choice is a Glenn/review decision.
- Anchor unchanged: `5eefbb22…` tic 1244, no
  playsim/sim/save files in diff; anchor replay not
  re-run. Corpus **0/8 — demo-sync parked, not closed,
  NOT claimed**. D5 FULL **10823 parked**.

## Honest UNTESTED / limits

- **R29 head device-UNTESTED.** An earlier APK WAS
  installed/tested by Glenn; his 20 Dec 2026 14:05 CST
  screenshot showed graft denied / host-driven fallback
  on the shown clusters. Airlock walk (trigger teleport
  → walk → threshold teleport), HUD status/detail
  rendering, and Android compile (EngineHost `when`
  updates; CI evidence only) are owed at this head.
- Activation fidelity gap unchanged: proximity ≤48
  stands in for switch-press/walk-cross/gun activation
  (assembly kind now recorded on the bake for a later
  round). Airlock entry never fires from an unchosen
  assembly.
- Airlock is one-way; death/save inside the airlock,
  MaskState persistence, thinker dormancy, sky/music
  crossfade remain host/save duties. A cold restore
  inside an airlock can exit east but may skip
  origin-entry key-reset credit (pending seam needed).
- Slab BSP resolves void above/below the airlock
  rectangle to the airlock sector for `sectorIndexAt`
  (unreachable; same known limit as graft corridors);
  `originAt` is null there.
- True physical graft on real packs remains denied
  (interior exits); a bent-corridor/BSP-rebuild round is
  the only path to GRAFTED there. GREEN on a real pack
  unproven (no census geometry supplied).

## Rollback

Revert feat commit `d23d63b` plus this docs/QA commit;
no save-format/playsim/bake-format change (new bake
fields additive with defaults).

PR #11 merge remains Glenn's call after CI green on the
final head + independent review (reviewer lane separate;
no verdict in this record).
