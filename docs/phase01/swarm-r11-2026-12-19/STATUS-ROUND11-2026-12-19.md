# UltraDooM / Sovereign Nodes Engine — Round 11 integration

Date: 2026-12-19 (CST). Base `fe1ee2c39c4a3b07545d04f9004d02ca71e1f360`
(R10 head, draft PR #11). Clean-room Route B: no Doom source
consulted, no WAD/music/pack payload in git, no BYO/import/SAF
(personal baked build straight to menu only).

## Integrated (3 lanes, in order, no conflicts)

- **Lane03 SVUL** (+653/−1): SVULSKY1 last-resort sky fallback in
  `Renderer.drawSky` (never shadows a commercial/episode sky);
  `svul-expansion-proof` CLI + script hash-gating the known
  original SVUL sets, differential in-engine proof (door/sky/HUD
  texture/flats/rotations 8/8/frame cycling, checkerPixels=0);
  4 new tests. Music D_SVUL01/02/03 not auditioned; SVULHUD1 has
  no HUD consumer yet (Glenn placement call); SVULSW01 unpaired
  legacy.
- **Lane05 device** (+382, docs/script/template): device
  acceptance package refreshed to the R10 cold-start core
  (`DEVICE-ACCEPTANCE-FE1EE2C.md`), read-only evidence recorder
  script, D15 device-acceptance JSON template. Nothing run on a
  real device.
- **Lane06 docs/QA** (+195/−38): README/START-HERE current state
  R1–R10/614, docs/qa template pointer to round11, R11 prep
  STATUS + QA template. Integrator refreshed counts to R11/618.

## Flag-excluded, untouched

Lane01 stitch, lane02 renderer, lane04 megadoom were
flag-stopped on clone/copy setup and were **not integrated, not
read, not retried or routed around**. They need Glenn's fresh
go-ahead naming the flagged step before any resume. Flagged
swarm-r8 reports were not read. Integrator tripped no flag.

## Verified at integration

- Prep: 3 lanes, 0 changed constants, 0 removed literals,
  0 flagged assertions, 11 untouched tests exercising changed
  classes (all ran in the suite).
- JVM suite **618/618**, 0 skipped (engine-core 550 +
  engine-vanilla 34 + engine-ext 8 + tools-wad 26; manual
  kotlinc 2.2.10 per-module + JUnit console, Gradle wrapper
  unavailable on VM). Base 614/614; +4 lane03 tests.
- Python **111/111** (corpus-oracle 58 + QA 43 + scripts 10).
- Anchor Freedoom E1M1 `e1m1-complete.txt` walk: tic 1244,
  HP 100, kills 5/17, level complete, stateSha256
  `5eefbb22e32b6a45faf138e8ea0a5f2311e8ac2e7e1290fd719e350d15ea57a8`,
  replay match=true — unchanged.
- Corpus **0/8 — demo-sync NOT claimed**. D5 FULL **10823
  parked**. Device **UNTESTED** (laptop bake → BLU B160V →
  Moto G 2025 owed; CI android-compile is compile evidence
  only). CI on the new head is recorded in the QA record /
  integrator report, not assumed here.

## Rollback

Revert the R11 integration commit (named in the D15 QA record
`docs/qa/runs/2026-12-19_swarm-r11.json`): restores the R10
tree; the only engine change is the SVULSKY1 sky fallback line,
no save-format or playsim change.

PR #11 merge remains Glenn's call after CI green on the final
head + independent review (builder ≠ reviewer).
