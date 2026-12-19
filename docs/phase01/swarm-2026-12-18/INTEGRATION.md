# Swarm-all integration — 18 Dec 2026 (PR #11)

Base: `18e2f4e` (draft, unmerged, no CI). Integrator applied all 12
lanes from `~/workspace/swarm-all-2026-12-18/` onto the PR #11 branch.
No BYO/import/SAF anywhere; personal baked pack only. No WAD/music/
payload in git (lane05 generated `.wad` + PNGs and lane10 contact
sheets excluded; lane10 aggregate report only).

## Integrated code

- **Lane01 Op1 pack** — patch applied clean: manifest v2 roles,
  PackLoader (hash-exact asset set, later-wins merge, TEXTURE/PNAMES
  merge fixes), EngineHost/MainActivity baked-pack load,
  `scripts/bake-pack.sh`, PackLoaderTest. Closes the Op1 multi-WAD
  pack runtime gap (APK no longer single-`demo.wad` by design;
  Android compile/device still UNTESTED, no SDK on VM).
- **Lane09 Android perf** — `core.diff` path-normalized, applied
  clean after lane01 (disjoint hunks in EngineHost/MainActivity):
  RETRO governor/profile fixes, Display/Renderer + tests. Host-side
  Android changes code-reviewed only, device UNTESTED.
- **Lane11 save/seam** — patch applied clean: SNSV **v13** appended
  block (old saves decode with defaults), trigger-edge/spawn/mover/
  projectile/scroller state saved, SaveSeamHardeningTest.
  Integrator fix: two pre-existing tests asserted SNSV version
  literal 12 (`Mbf21Test`, `Id24SimTest`) — updated to 13.
  Old-version fixtures v1..v12 still owed (lane11 report).
- **Lane04 DirectorZones** — new-files patch applied clean
  (dormant zones/named elites prototype, not wired into Simulator).
- **Lane07 MusicDeck** — `MusicDeck.kt` + `MusicDeckTest.kt` copied
  to `engine-core/.../audio/` (dual-deck controller, not wired; no
  OGG player yet). Integrator fix: JUnit mirror asserted
  `onMapStart(...).isNotEmpty()` after ID24 reset, contradicting
  the lane's own green harness (reset restores assignment lumps, so
  same-lump remap = no restart) — test corrected, code untouched.
- **Lane03 ArenaPad** — copied to `engine-core/.../core/ArenaPad.kt`,
  package corrected `sovereign.connective.pad` →
  `dev.sovereign.nodesengine.core`; state machine only, not wired,
  thing IDs 3110–3112 still proposed/unallocated.

## Integrated docs (`docs/phase01/swarm-2026-12-18/`)

- Lane02 stitch/masking PLAN + `stitch_mask.py` + tests (18/18
  re-run in-repo) + census/seam JSON (counts only).
- Lane05 original-asset README + procedural generator/validator
  (generated `.wad`/PNG outputs excluded — regenerate locally).
- Lane06 corpus REPORT + manifest schema/example/validator
  (validator re-run: entries=8 gated=0 errors=0 warnings=1;
  corpus still 0/8, demo-sync NOT claimed, D5 10823 parked).
- Lane08 Master dual-door REPORT/SPEC + `placement.json` +
  validator/tests (16/16 re-run; validator PASS 0 errors/5
  warnings; Glenn calls in SPEC §6 still owed).
- Lane10 eyes REPORT (aggregate only).
- Lane12 status doc + QA JSON (state as of base `18e2f4e`).
- Lane01/03/04/07/09/11 reports/specs for traceability.

## Verification (integrator, VM, JDK21/Kotlin 2.2.10)

- Full JVM suite: **263/263** (209 base + 54 new; first run
  260/263, the 3 failures were the SNSV-literal ×2 and MusicDeck
  mirror issues above, fixed and re-run green). 47 production
  sources compile.
- E1M1 anchor (Freedoom1, `e1m1-complete.txt`): tic 1244, HP 100,
  kills 5/17, levelComplete, state hash
  `5eefbb22e32b6a45faf138e8ea0a5f2311e8ac2e7e1290fd719e350d15ea57a8`
  — **unchanged**, replay match=true.
- Eyes: `--eyes-every 110`, 16 captures + contact sheet read by
  integrator: textured frames, automap progression legible, exit
  switch reached; 3 stuck events (script pauses, pre-existing).
- Python doc prototypes re-run: lane02 18/18, lane08 16/16,
  lane06 validator clean (1 known freedoom2 DEMO3 warning).

## Skipped / gaps

- Nothing skipped for breakage; all six code lanes integrated.
- Android compile/APK/device: UNTESTED (no SDK) — laptop leg owed:
  Freedoom bake via `scripts/bake-pack.sh` → `assemblePersonalDebug`
  → BLU B160V/Moto G acceptance (incl. lane09 RETRO governor proof).
- MusicDeck/DirectorZones/ArenaPad are unwired prototypes.
- SNSV v1..v12 fixtures owed before v13 ships beyond draft.
- Corpus 0/8, demo-sync not claimed; D5 parked at 10823.
- PR #11 remains draft, no CI — merge still gated.

Rollback: revert the swarm-all integration commit on PR #11.
