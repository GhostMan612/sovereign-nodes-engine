# D5 Round 42 — decomposition + untried levers on 10823 — 18 Dec 2026

Baseline PR #11 `d96c0a7` docs (engine `44744bc`), FULL **10823**
824/253/2730/626/989/4409/482/510 md5 `af8b8825`, PLAYER
`33ece826`, WAKE `aca19299`. Corpus **0/8 — demo-sync NOT
claimed.** Clean-room Route B. 21 FULL forms (forms-r42.txt).
Lane-only selector additions lkstepprojimp/lkstepprojnoimp;
basecheck reproduced `af8b8825` byte-identical after lane edit.

## Verdict: zero strict survivors, nothing integrated

- **lkstepprojimp 11062 (+239), 8 cells** = entire lkstepproj
  mechanism: same deaths 710/.../4762, E1M6/MAP10 rows incl.
  hashes identical to lkstepproj; census identical verdict
  (MAP10 HP1-from-t3797 survival artifact, E1M6 death
  824->710 real). lkstepprojnoimp 10823 deaths identical,
  5 cells — non-imp projectile scope contributes only cells.
  Imp-only scope is cleaner but still census-rejected.
  Eyes: R41 lkstepproj eyes stand (identical E1M6/MAP10 rows).
- Byte-identical no-ops: lkstepcharge, lkgoalall,
  lk-sg+lk-player. halfmz scored-identical (all rows/cells
  equal, state hashes differ) — no gain.
- Target decomposition: lkstephitscanp 10697 = lkstephitscan
  (MAP03 863, player-target scope is the conflict);
  lkstephitscanm 10184 (E3M9 2091).
- Exec gate high side cliff confirmed: el-gt320 10045
  (MAP10 3631), el-gt512 9809, el-none 9935. gt256 is peak.
- Falsified again: thrpertic=thrperticproj 9890, react9 10448
  (MAP03 614), hsstrict 10488, nosteplight 7921,
  nostepvsmon 8559, lk-sg cad2 10184 / cad8 10514 /
  cadmove 10823+5cells / gt512-scope 10823+2cells.

## Next

Round 43: crosses of the only positive mechanism
(lkstepprojimp) with plateau/no-op levers (el-top47/48,
lk-sgcg-equivalent scope, halfmz, lkgoalhs) and imp-scope
refinements (distance/target) via new lane tokens, hunting a
form that keeps MAP10 without E1M6 loss. Production unchanged;
suite/anchor stand (209/209, 5eefbb22).
