# M2 Verification Report — Walkable Engine

Authorization: Glenn, 14 Dec 2026 01:43 CST ("Build M2 on the M0/M1
branch"), extending prior go-aheads for git/build commands in the clone.
Plan: `m2-walkable-engine-plan-2026-12-14.md` (workspace), work orders
M2-1..M2-7. Branch `feat/phase01-m0-kotlin-doom-scaffold`, draft PR #11.
No merge (no CI — standing rule). Main untouched at `fef4d04`.

## What M2 is
- M2-1 TicCmd + deterministic 35-tic simulator, separate playsim/cosmetic
  RNG (own LCG), SNTC v1 tic-stream record/replay. Vanilla demo
  byte-compatibility assessed, NOT claimed: vanilla demo ticcmds are
  4 bytes (forward/side/angleturn/buttons) with a coarser angleturn
  byte; our turn field is hundredths of a degree. A converter is
  possible but lossy until D5 (demo-sync strictness) is decided.
- M2-2 Player physics: thrust/friction/momentum, turning, view height
  41 + head bob (cosmetic, excluded from state hash), gravity, step-up
  24, fixed-point throughout. Thrust/friction tuned to documented
  terminal speeds (~8.3 walk / ~16.7 run u/tic), labeled approximation.
- M2-3 Collision: BLOCKMAP cell lists now parsed (documented format);
  circle-vs-linedef with wall sliding, impassable/two-sided opening
  rules, sector floor/ceiling checks, solid-thing blocking (registry
  radii + decoration subset), skill-flag thing filtering.
- M2-4 Line specials: registry-driven; vanilla table 1-137 as data in
  engine-vanilla (doors incl. key/blaze, lifts, floor/ceiling movers,
  stairs, crushers, teleports, exits, lights, scroll). Reserved
  Sovereign/ID24 ranges untouched. Movers with wait/return; closing
  doors reopen on the player. Donut/shortest-lower-texture/perpetual
  floor are simplified to nearest documented behavior, labeled in code.
- M2-5 Sector light specials (blink/flicker/oscillate), damaging-floor
  percentages flagged (damage is M3), animated flats/textures (subset
  of documented sequences, 8 tics/frame), scrolling walls.
- M2-6 `tools-wad walk <wad> <map> <script> <outdir>`: scripted
  directives (run/goto/face/use/wait/frame), frame PNGs, state.log,
  recorded walk.sntc; CLI replays the stream and fails on hash mismatch.
- M2-7 `tools-wad view <wad> <map>`: Swing dev viewer, WASD + Q/E turn +
  F/Space use + Shift run, 35 tics/sec. Compiles; UNVERIFIED visually
  (headless VM) — laptop leg for Glenn.
- Renderer fix found by walkthrough: closed two-sided doors carry their
  face on the upper texture (middle is often "-"); checkerboard door
  frame before, real door texture after.

## Tests (verified)
Environment: VM, Temurin JDK 21.0.13.1+2, Kotlin 2.2.10.
Gradle daemon IPC failed in this sandbox session ("Could not receive a
message from the daemon", also with --no-daemon), so modules were
compiled with the seeded Kotlin compiler embeddable jar in dependency
order and tested via JUnit Platform Console — same test classes Gradle
would run. `./gradlew test` on laptop/CI still owed (M0/M1 pattern).
- engine-core 40/40 (M1 29 + simulator 11): 10k-tic replay bit-exact +
  stream round-trip, top-speed bands, deterministic turn/bob, wall
  block/slide, 10k-input fuzz never escapes map bounds, 32-unit step
  blocked, manual door cycle, key door locked/open, lift lower/carry,
  teleport + exit switch, animated-flat/blink golden frames at
  tic 0/35/70, solid barrel blocks.
- engine-vanilla 2/2 (roster + line-special table), engine-ext 1/1,
  tools-wad 5/5. Total 48/48.

## Freedoom E1M1 walkthrough (M2-6, verified)
Script: `docs/phase01/scripts/e1m1-walk.txt`. Freedoom 0.13.0
workspace-only, not committed (freedoom1.wad sha256 in M1 report).
Route: spawn (-416,256) -> archway -> main hall -> south corridor ->
east hall -> manual door (linedef 599, special 1) -> through it.
359 tics, one SpecialActivated event (the door), replay hash match.
- spawn frame `c3dbc33ae3dd4725d29310fdd3635e745190a4adf74f8ad24b0953db5fa7ca87`
  (differs from M1 static hash: skill-filtered thing set in sim view)
- archway tic=46 frame `4e48803d875ce81b9b386aa4311578c5f29f27e1b5663fc69d419b935bf19f92`
- corridor tic=126 frame `53741809ec956de2f33f7fbfa5720cb4a6761900702140794c3fc159b7e64644`
- easthall tic=224 frame `8f9b96836a984599de4ea1b9fbabb91e2eb628505e2252c74e59a843cd27e18c`
- door-closed tic=266 x=983.5 y=-108.4 frame `d60b517a3eed9a523a1bab9bcb7fed4c3a3539321ede320da41b0e501552447f`
- door-open tic=338 frame `dfef0a28dbd6c29752d9ce5f36059827bd1f12c5e146242e97e164fbe4e85cd5`
- through-door tic=359 x=978.1 y=-211.2 frame `34c1319782a2ecbbc3d727e3403d473f3c240bb900abcec04a83ee0230e64089`
- final state `bbc670879c4f0595413303d83b1c0a97964f00337700b9eb099782fc9e55ab0f`
Frames eyeballed: spawn room, corridor, closed door face with zombie,
open door into lit hall, through-door view all geometrically correct.
Monsters are static solid obstacles in M2 (no AI until M3).

## Honest limits / untested
- No combat, weapons, monster AI, pickups, health (M3); no status bar/
  automap/sound/saves; app-android still placeholder, no APK/device.
- Desktop viewer compiled, not visually verified (headless VM).
- Movement constants are documented-value approximations, not
  demo-sync exact; D5 decision still Glenn's.
- Stairs chain, donut, crusher damage, floor-stop specials simplified.
- `./gradlew test` laptop/CI UNVERIFIED; Gradle daemon IPC broken in
  this sandbox session (manual kotlinc + JUnit Console used instead).
- Commercial IWADs UNVERIFIED (none on VM, none committed — by rule).

## Rollback
Draft PR branch only; main untouched. Revert M2 commits or delete
branch to roll back.
