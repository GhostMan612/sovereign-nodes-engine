# Decision queue — Round 6 (19 Dec 2026)

Carried Tier-1 Glenn calls unchanged: Q6 license/CI/signing,
Q21 device acceptance runner/timing, Q28 UD01 playtest. R5 queue:
`../swarm-r5-2026-12-19/DECISION-QUEUE.md`.

## New / reopened by Round 6

| # | Decision | Default shipped | Blocks |
|---|---|---|---|
| Q30 | ID24 Legacy alias order 3007=Ghoul…3014=Tyrant Boss2 assumed sequential | shipped gated ID24-only | Legacy-build confirm |
| Q31 | UD02 MAP02 slot + campaign placement; secret A validator-only, bot died once in crypt | source landed, unplaced | campaign order, playtest |
| Q32 | Director retune feel (sim-derived on synthetic archetypes, not measured maps); Sovereign species in wave pool; carry wiring (F8, capped 100, unconsumed) | tuned constants shipped | playtest verdict |
| Q33 | SVUL thing-3113/SVULSW01 gates; ANIMATED/SWITCHES Boom lumps have no engine parser; music unauditioned | spec/source landed, unwired | bake wiring |
| Q34 | Harness fsync policy + torn-tail recovery; dashboard Space round-lifecycle repair + baseline update | v0.4.1 shipped, policy unchanged | Space-side work |
| Q35 | MegaDooM spec `--pads` has no `--pad-txt` counterpart (fail-closed deny) | unchanged | pads-via-spec packs |
| Q36 | Save strictness: hand-edited SNSV/seam saves may now reject; demo encode throws on unrepresentable input | shipped (encoder saves unaffected) | host caller audit |
| Q37 | SovereignOggDeckPlayer thread confinement (start/stop/gain vs audio thread) unreviewed | shipped R5, B07 lock not ported | device proof |

## Resolved in Round 6 (shipped, do not re-ask)

| Item | Resolution |
|---|---|
| R5 lane09 MegaDooM flag-skip | Spec-eval fix + headless bake integrated on Glenn go-ahead; anchor reproduced |
| ANIMATED_PREFIX references | Retired R5; B05/B02 ported to per-prefix `ANIMATED_FRAMES` counts |
| MediaPlayerDeck lock (B07) | Moot — file deleted R5; section dropped, not resurrected |
| Harness v0.4.1 apply state (prep flag) | Verified clean in separate check, applied, 51/51 |
