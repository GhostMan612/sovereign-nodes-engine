# D5 Round 44 — queue/exec timing + pain/threshold on 10823 — 18 Dec 2026

Baseline PR #11 `da50f84` docs (engine `44744bc`), FULL **10823**
824/253/2730/626/989/4409/482/510 md5 `af8b8825`, PLAYER
`33ece826`, WAKE `aca19299` — reproduced exact before any form;
basecheck after lane edit byte-identical `af8b8825`; unknown
lane token throws (fail closed, verified). Corpus **0/8 —
demo-sync NOT claimed.** Clean-room Route B. 24 FULL forms
(forms-r44.txt, full table reports/full-table-r44.md).
Nothing integrated; production unchanged.

## Census first (weak E1M6/E2M4/E4M6/MAP22/MAP23 + MAP10)
Detail census/CENSUS-R44.md. Weak QUEUE 131 (hs76/proj41/
melee14, player111/monster20, dist>256 61, justHit-at-queue
23); EXEC 124, exec-LOS blocked 8 (all far player); VOLLEY 0
weak+MAP10 (gated out); CONTREQUEUE 0 weak / 5 MAP10 (one
cont form); PAINROLL 43 entered33 pending-cancelled4;
THRESH retarget10 blocked-threshold8 (live E4M6/MAP23 only);
GATEBLOCK 338 cd/ja-dominated (cd147, cd+justAtk105,
react79), stepCounter0 only 32; JUSTHITCONSUME 23 all at
queue, 0 at decision step. MAP10 gateblock 1076, justAtk-only
1018 (stuck attackers).

## Verdict: zero strict survivors, zero candidates
No form exceeds 10823. Timing is a sharp optimum: every
windup ±1 (hs/proj/melee/gt256p), exec-delay, queue
stepCounter draw move/removal, and pain ±1/keep-pending form
collapses FULL to 3743–6919 — both directions, all scopes.
Baseline queue/exec/pain timing stands as-is.

Best non-inert forms (all regressions, none census-justified):
- reactminus1 **10762** (−61): only E2M4 death 253→192
  (4 cells); census: first damage t61 vs t100, shotgun
  volleys land a reaction tic earlier. Real regression.
- cdminus1hs **10344** (−479): E1M6 746, MAP03 588.
- cdplus1proj **10013** (−810); thrpertic retest **9890**
  (−933, E3M9/E4M6); thrretargetimm **9644** (MAP23 +184
  but E3M9 −1309); contwindplus1 **9280** (only MAP10
  4409→2866 — clean scope proof, wrong direction);
  painnojusthit **8222** (MAP10/MAP22 up, rest down).
- Inert byte-identical `af8b8825`: thr101,
  thrperstepunmoved — threshold expiry margin never binds
  at this baseline.
No positive form, so no census/eyes best-form leg (reactminus1
E2M4 census run instead, above). PLAYER/WAKE rung check not
owed (no survivor/candidate); base rungs reproduced exact.

## Next
Queue/exec/pain/threshold family falsified at bracket level
like lk/el before it (rounds 41–44: 82 forms, zero survivors
on 10823). Remaining untested narrow tokens (reactnojusthit,
cdminus1proj, thr99, painkeepja, contwindminus1, volley±1
inert here) are same-family refinements of falsified levers.
Phoenix recommendation: park D5 hunt at 10823, spend on
corpus/device proof; or Glenn names a new family (wake/
sound, movement/step cadence, projectile speed/aim) for
rounds 45+.
