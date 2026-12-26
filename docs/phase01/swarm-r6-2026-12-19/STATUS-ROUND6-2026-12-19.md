# UltraDooM / Sovereign Nodes Engine — Status (Round 6, integrated)

Date: 2026-12-19 (CST). Base `af0ebb7` (R5 QA record naming
integration `8dfa96d`, suite 506/506, anchor `5eefbb22`, corpus
0/8, D5 FULL 10823 parked). Clean-room Route B: no Doom source
consulted, no WAD/music/pack payload in git, no BYO/import/SAF.

Round 6 = R6 lane09 MegaDooM (the R5 flag-skipped lane, resumed
on Glenn's go-ahead) + Swarm B lanes 01–08 integrated in prep
order (03, 04+loose test, 06+loose test, 05 port + SVUL, 01, 02,
07 minus MediaPlayerDeck, 08 refreshed last); Swarm B lane09
hardened `~/workspace/swarm-harness` to v0.4.1 on its own track
(51/51, manifest regenerated). Builder ≠ reviewer: independent
review follows this integration.

## Integrated

| Lane | Change | Evidence |
|---|---|---|
| R6-09 MegaDooM | Spec eval-injection fix: `megadoom_catalog.py` sole parser, per-flag value validation, NUL argv plan; `bake-megadoom.sh` eval deleted; `tools-wad-headless.sh` gradle-free bake (opt-in); bake-pack argv arrays | catalog tests 10/10; hostile spec rejected, no marker; Freedoom headless bake anchor `5eefbb22` match (lane proof) |
| B03 ID24 | Legacy alias 3007–3014 → canonical ID24 things, gated ID24-only | +1 test; alias order ASSUMED sequential, Glenn confirm vs Legacy build |
| B04 save-fuzz | SNSV/seam/demo hardening: SNTC v3 (old decode), demo encode throws on unrepresentable, seam rideTics ≤21000, restore radius cap 8192 | +15 `SaveReplayFuzzTest` (loose file placed) |
| B06 director | Balance retune: budget cap placed·2/3, skill permille, NG+ +15%/tier, named-elite cap, boss-free inverse-cost waves, ≤3 area zones + dust fold, tranche 70%/min35, cooldown 6s, concurrency 10/6 same-input counted, mercy ×0.5 half-burned, summoner cap 4, carry cap 100 | +11 `DirectorBalanceTest` (loose, first compile here); sim-derived, playtest gates feel |
| B05 eyes | 38 decor editor numbers get sprite prefixes (2,000 invisible Freedoom things), STATIC_FRAME corpses, CEILING_HUNG hang, animated counts per-prefix | +4 `RendererDecorTest`; ported to R5 `ANIMATED_FRAMES` with counts from Freedoom lump presence (POL6/POL3/COL5/keys/ARM=2, GOR1/FCAN=3, TLMP/TLP2=4); fixture palette renumbered off R5 BON1 92–95 |
| B02 assets/music | SVUL expansion + music spec source under `docs/phase01/swarm-b-2026-12-19/`; `"SVUL" to 4` in `ANIMATED_FRAMES` (prep-corrected from retired ANIMATED_PREFIX) | source/spec only, payload regenerates; music unwired/unauditioned |
| B01 levels | UD02 "Second Bell" generator/validator/walk source in `docs/ultradoom-ud02/` | no WAD payload; MAP02 slot + campaign placement Glenn calls; bot died once in crypt, feel unproven |
| B07 android | Static-audit fixes (manifest, MainActivity, AndroidAudio, themes/icons, gradle template/properties); MediaPlayerDeck section dropped — file deleted in R5, not resurrected | Android compile/APK/device UNTESTED (no SDK); new pull-deck thread confinement unreviewed |
| B08 docs | R4 STATUS/DECISION-QUEUE historical corrections kept; README current-state refreshed to R5+R6 truth (not landed as R4/453) | docs only |
| B09 harness | v0.4.1: writer snapshot/idempotency/NaN/mission/tear/rescan fixes, reducer score-farming + round-bleed + malformed-event fixes, dashboard poller robustness | +19 tests, harness suite 51/51 verified at integration; fsync policy + torn-tail recovery Glenn calls; dashboard Space round-lifecycle repair still owed Space-side |

## Integrator fixes during suite gate

First full run: 517 core, 4 failures — all dispositioned, none
hidden: (1) RendererDecorTest palette renumber collided with wall
gradient (even values) → odd palette 91/97/99/101/103/105.
(2) DirectorBalanceTest mercy compared ledger spent (includes
175 burn) → compares wave spent 320<415, pins burn exactly.
(3) DirectorZonesTest mercy expectation pre-dated B6 → tranche
150, remaining = 600−spent−75 exact. (4) CombatTest M3-7 fixture
placed cost 10 → B6 budget 6 < cheapest 10 (dust by design) →
fixture given real-map placed scale (12 ambush imps, placed 310).
Stale mercy/surcharge comments corrected. Suite then re-run full.

## State

Suite **537/537** (517 core+vanilla+ext + 20 tools-wad; base 506
+1+15+11+4). Anchor `5eefbb22` replay match. Corpus **0/8 —
demo-sync NOT claimed**. D5 FULL **10823 parked**. Android/
device UNTESTED. PR #11 draft, no CI, unmerged.
