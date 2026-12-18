# D5 Integration — lk-sg + el-top46 stack (10823) — 18 Dec 2026

Glenn keep-call (Phoenix decision under "you choose best, keep
going"): integrate round-40 candidate stack lk-sg + el-top46.
Baseline PR #11 head `6062582`, FULL 10158. Corpus 0/8 —
demo-sync NOT claimed. Clean-room Route B, no Doom source
consulted. Aggregate stats/hashes only; no WAD/music payload.

## Reproduction before production edit (verified)

Lane harness on `6062582`: base FULL 798/253/2091/626/989/4409/
482/510 = **10158**, md5 `b521150e`; stack `el-top46+lk-sg`
FULL 824/253/2730/626/989/4409/482/510 = **10823** (+665),
md5 `af8b8825`, 5 reg cells (E1M6 stuck4->5; E3M9 kills9->6,
sectors30->18, stuck131->152, items17->16 — post-death/survival
artifacts per round-40 census), zero death regression.
PLAYER_ONLY `33ece826` byte-identical; WAKE `aca19299`
k44/s186/st1331/i89 vs base k40/s165/st1475/i96 (items -7,
kills/sectors/stuck better).

## Production change (Simulator.kt, reversible)

1. lk-sg: shotgun (type 9) hitscan monsters refresh lastKnown
   only on chase-step tics (`stepDue`), not every tic; all other
   monsters keep every-tic refresh. Refresh moved after stepDue
   computation; no intervening lastKnown reads.
2. el-top46: exec-LOS target point of the el-gt256-player gate
   z+44 -> z+46.
Rollback: revert the integration commit (z back to 44, shotgun
lastKnown back to every-tic, FULL back to 10158).

## Verification on integrated build (verified)

- FULL **10823** deaths 824/253/2730/626/989/4409/482/510,
  k61/s144/st412/i95, md5 `af8b8825` byte-identical to lane
  stack. PLAYER_ONLY `33ece826` identical; WAKE `aca19299`
  k44/s186/st1331/i89.
- Suite **209/209** (200 core/vanilla/ext + 9 tools-wad).
- E1M1 anchor tic1244 HP100 kills5/17 stateSha256 `5eefbb22...`
  unchanged, replay match.
- Eyes: E1M6 base 84 captures/9 stuck death824, MAP10 29/15
  death4409; contact sheets read, no visual anomaly.
- Corpus **0/8** — demo-sync NOT claimed.

Next: D5 rounds 41-43 on the 10823 baseline.
