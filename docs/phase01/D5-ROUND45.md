# D5 Round 45 — wake/sound + reaction decomposition on 10823 — 18 Dec 2026

Baseline PR #11 `2fa3113` docs (engine `44744bc`), FULL **10823**
824/253/2730/626/989/4409/482/510 md5 `af8b8825`, PLAYER
`33ece826`, WAKE `aca19299`, suite 209/209, anchor `5eefbb22`
— reproduced exact before any form; basecheck after census and
forms lane edits byte-identical `af8b8825`; unknown lane token
throws (fail closed, verified). Corpus **0/8 — demo-sync NOT
claimed.** Clean-room Route B. 24 FULL forms (forms-r45.txt,
full table reports/full-table-r45.md). Nothing integrated;
production unchanged.

## Census first (weak E1M6/E2M4/E4M6/MAP22/MAP23 + MAP10)
Detail census/CENSUS-R45.md. Weak wakes 117 pre-death:
soundinstant84, sight16, alertedsight10, soundpersist4 (E1M6
only), damage3; kind hs56/proj45/melee11/charge5; all target
player. Reaction gateblocks 86: sight39/alertedsight20/
persist10/soundinstant17 — look wakes dominate the gate.
E2M4 react gate = 6 soundinstant-shotgun only. ALERTSET weak
45 + MAP10 55, all soundinstant. Sound hops to 19 weak / 28
MAP10; cost1 hearings only E1M6/E2M4; door frontier live on
every flood. Sight near-miss (LOS, facing-blocked, unalerted)
33 checks; LOS>2048 zero. Idle never-woke at death weak 912,
MAP10 100 (alerted-idle 34/55).

## Verdict: zero strict survivors, zero candidates
Best table (FULL vs 10823):
- lookminus1-alerted **12413** (+1590): E3M9 2730→4543 with
  stuck152→523 (survival artifact), MAP22 +93, but death
  regressions E1M6 824→735, E4M6 626→554, MAP03 989→834 and
  17 reg cells. WAKE `a773262b` differs. Not a candidate
  (death regressions); census E3M9/MAP22 + WAKE rung run.
- alertwake-los **10836** (+13): zero death regressions
  (E1M6 824→837, rest equal), 7 reg cells (E1M6 kills/
  sectors/items, E2M4 kills/sectors/items — E2M4 pre-death
  census byte-identical to base, divergence is post-death).
  Census: only 2 alertedsoundlos wakes pre-death (E1M6 t704
  zombies dist784/837, lookTics2 — would wake 2 tics later
  at look expiry anyway). PLAYER byte-identical, WAKE
  `c71e6011` differs (k42/s187/st1358/i90 vs 44/186/1331/89).
  Candidate-shaped on deaths but not census-justified as
  documented behavior and WAKE-blocked — not recommended.
  Census+eyes run (eyes/ contact sheets, alertwake-los).
- Inert byte-identical `af8b8825` (9): rminus-sight,
  rminus-alerted, rminus-persist, rminus-proj,
  rminus-meleecharge, rplus-sound, reactdecwake-look,
  reactnojusthit-early, plus basecheck. Reaction −1 effect
  from R44 decomposes entirely to soundinstant/hitscan/
  shotgun/le512 scopes — all four **10762**, identical md5,
  only E2M4 253→192. Look-wake reaction timing is inert
  at −1 and harmful at +1 (rplus-look 10448, MAP03 −375).
- Wake timing sharp optimum: lookminus1 4228, lookplus1
  3677, sounddefer-gt896 6338, sightface128 8700 (E3M9
  −2123), sightdist1024 10179.
- Sound flood scope all harmful: soundhops8 6854,
  soundcost0 10514, sounddoor1 7941 (only MAP10
  4409→1527), soundpersist-off 10478 (E1M6 −345).

Wake/sound/reaction family falsified at bracket level like
lk/el and queue/exec/pain before it: every live direction
regresses or is inert; the two positives carry death
regressions or WAKE divergence + reg cells.

## Next
R46 recommendation: park D5 hunt at 10823 — four families
(82 R41-44 forms + 24 R45) falsified, remaining tokens are
same-family refinements (lookminus1-alerted decomposition
by map/type is artifact-chasing: E3M9 stuck523). Spend on
corpus acquisition (0/8 is the binding constraint) and
device proof; or Glenn names a genuinely new family
(movement/step cadence, projectile speed/aim) — wake/sound
should not be re-screened without new corpus evidence.
alertwake-los is the only keep-shaped token if Glenn wants
a WAKE-blocked keep-call, explicitly not recommended here.
