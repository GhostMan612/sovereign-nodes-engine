# M1 Verification Report — Static Renderer

Authorization: Glenn, 14 Dec 2026 01:17 CST ("Build M1 on the M0 branch"),
extending the 00:48 CST go-ahead for git/build commands in the clone.
Plan: `m1-static-renderer-plan-2026-12-14.md` (workspace), work orders
M1-1..M1-8. Branch `feat/phase01-m0-kotlin-doom-scaffold`, draft PR #11.
No merge (no CI — standing rule). Main untouched.

## What M1 is
- M1-1 Map lump loader: THINGS/LINEDEFS/SIDEDEFS/VERTEXES/SEGS/SSECTORS/
  NODES/SECTORS/REJECT/BLOCKMAP, typed errors, bounds-checked indices,
  BSP sector lookup.
- M1-2 Graphics: PLAYPAL/COLORMAP, PNAMES/TEXTURE1/2 composites, flats,
  picture format, sprite rotation/mirror resolution, ID24 unified
  Surface (texture/flat interchange), checker fallback for missing.
- M1-3 16.16 fixed-point + generated fine-angle trig (kotlin.math, no
  copied tables), point-on-side/box tests.
- M1-4 BSP front-to-back walls: solid-segment clipping, drawsegs,
  upper/middle/lower spans, pegging flags, COLORMAP light diminishing
  (formula is our approximation, labeled in code).
- M1-5 Visplane floors/ceilings, F_SKY1 sky (single-sky; SKYDEFS shape
  deferred), planes grow — no fixed visplane cap.
- M1-6 Masked mid-textures + static thing sprites, depth-sorted,
  drawseg column clipping. Fuzz/translucency deferred to playsim.
- M1-7 `tools-wad render <wad> <map> <x> <y> <angle> <out.png|ppm>`,
  deterministic export (PNG via ImageIO in tools only).
- M1-8 Freedoom verification below.

## Tests (verified)
Environment: VM, Temurin JDK 21.0.13.1+2, Gradle 8.14.3, Kotlin 2.2.10.
`gradle compileTestKotlin --offline` BUILD SUCCESSFUL (all modules;
Kotlin daemon fallback in-process, M0 sandbox pattern). Tests via JUnit
Platform Console (Gradle test-worker IPC broken in VM sandbox — laptop/
CI `./gradlew test` still owed):
- engine-core 29/29 (M0 12 + map/graphics 7 + renderer 7 + math 3),
  incl. golden-frame hashes for room/corridor/step fixtures, pegging
  variant, 2000-case map-lump mutation fuzz (typed errors, no throws).
- engine-vanilla 1/1, engine-ext 1/1, tools-wad 4/4. Total 35/35.

Golden frame SHA-256 (synthetic fixtures, camera origin facing east):
- room `8115ebec963aca20943c81b4cd9d95280e0f2720e1ad0aa0f4680e039c22c4b5`
- corridor `b1badde55a9706735ddb918db4778004cb6a4c59b3bb13998f97d54906ec29af`
- step `47618dff6b52367141e0e538b14b254fe9e787427b5ca1b1632685cd787bf5e6`
Synthetic frames eyeballed before locking hashes: corridor convergence,
masked bars/sky/sprite in step fixture all geometrically correct.
CLI render of synthetic step.wad reproduced the golden hash exactly.

## Freedoom verification (M1-8, verified)
Freedoom 0.13.0 downloaded to workspace only, NOT committed:
- freedoom1.wad sha256 `7323bcc168c5a45ff10749b339960e98314740a734c30d4b9f3337001f9e703d`
- freedoom2.wad sha256 `a8772e088847032510d97ba2312406a6998f21cbab44d4ff10696faa9c0ecd4b`
Player starts read from THINGS; frames rendered via tools-wad CLI and
eyeballed against the known start rooms:
- E1M1 (-416,256,0°) frame sha256 `b20e6db6de4b6c9cede7e5d6c859e25fe805b60583708bb5c964541939a17c9d`
- MAP01 (-192,-192,0°) frame sha256 `01bac8237e257a0895211c78669fb9cc2a638daaa39ff82f4d0ff67602ce8c71`
- E1M2 start frame sha256 `ce1937fd8cd815a670e00919f03a90d505aa30d37e3d08dd35a79338f206c54a`
- MAP07 start frame sha256 `e8384ff5a54b4dce54d5cc58e8c0eaa32f72daf8040ed3bbda60e72c6270c585`
- MAP15 start frame sha256 `158f2a871a9f19c19a492cf0942a5010f80705f80b9994e748a0f6693e491a6c`
All five are recognizably correct start views: geometry, textures,
flats, sky, masked grates, item/monster sprites in place. MAP07's
checker-pattern pillars were checked and are real Freedoom light-panel
textures — every MAP07 sidedef texture resolves, no checker fallback
in frame. Known discrepancies (filed, not silently copied): light
diminishing is approximate (E1M1 floor renders darker than reference);
sprite set is a documented subset (unknown thing types render nothing);
things stand on sector floor (no flying offsets); single-sky only.

## Honest limits / untested
- No movement, collision, playsim, status bar, automap, sound (M2/M3).
- app-android still JVM placeholder; no APK, device UNVERIFIED.
- `./gradlew test` on laptop/CI UNVERIFIED (sandbox IPC); dependency
  resolution from public repos UNVERIFIED (seeded local Maven, M0).
- Commercial IWADs UNVERIFIED (none on VM, none committed — by rule).
- Renderer float projection paths documented in code; fixed-point
  determinism conversion is M2+ (playsim owns demo sync).

## Rollback
Draft PR branch only; main untouched. Revert M1 commits or delete
branch to roll back.
