# D5 Round 43 — crosses + imp refinements on 10823 — 18 Dec 2026

Baseline PR #11 `9ae23d7` docs (engine `44744bc`), FULL **10823**
824/253/2730/626/989/4409/482/510 md5 `af8b8825`, PLAYER
`33ece826`, WAKE `aca19299`. Corpus **0/8 — demo-sync NOT
claimed.** Clean-room Route B. 16 FULL forms (forms-r43.txt) +
basecheck2 byte-identical `af8b8825` after lane edit.

## Verdict: zero strict survivors, nothing integrated

- Imp refinement pinpoints mechanism: lkstepprojimpgt256 and
  lkstepprojimpplayer are byte-identical to lkstepprojimp
  (md5 `b495268b`, 11062, 8 cells); lkstepprojimpmon is a
  byte-identical no-op; lkstepprojimple256 10823 deaths
  identical, 2 cells. The whole +239/-114 trade is far
  (>256) player-target imps' lastKnown step-gating.
- Crosses change nothing: lkstepprojimp + el-top47 / lkgoalhs /
  lkstepcharge / lkgoalall / lk-sgcg all byte-identical
  `b495268b`; +el-top48 same deaths 9 cells; +halfmz same
  deaths/cells, hash differs. No plateau lever rescues E1M6
  or cleans cells.
- No-op crosses scored-identical: halfmz+el-top47,
  halfmz+lkgoalhs (md5 = halfmz), lk-sgcg+el-top47 and
  el-top49 byte-identical base. z plateau now 46-49.
  el-top44 10797 (E1M6 798) confirms cliff below 46.
- Census/eyes: best-form E1M6/MAP10 rows identical to
  R41/R42, so R41 census verdict (MAP10 HP1 survival
  artifact, E1M6 real regression) and eyes stand; no rerun.

## Three-round synthesis (41-43)

58 FULL forms on 10823, zero strict survivors, zero
integrations. Only positive mechanism is far player-target
imp lastKnown step-gating (+239 net, census-rejected).
Exec gate gt256/z46-49 plateau, lk-sg scope, cadence,
threshold, reaction, nostep, hsstrict, goal and charge
levers all falsified or no-op at this baseline. Production
unchanged since `44744bc`; suite 209/209 and anchor
`5eefbb22` stand from integration verification.

Next Glenn options: (1) accept lkstepprojimp despite census
(+239, E1M6 -114, 8 cells) — Phoenix recommends no;
(2) new lever family beyond lk/el (wake/queue/exec timing,
pain/threshold draws) in rounds 44+; (3) park D5 at 10823
and spend on corpus/device proof. Phoenix recommendation:
(2) one bracket round on queue/exec timing, else (3).
