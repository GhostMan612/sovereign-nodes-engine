# D5 Round 46 — movement/step cadence + projectile speed/aim on 10823 — 18 Dec 2026

Final round of the 3-round mandate (R44–46). Baseline PR #11 `fa7b0cb`
docs (engine `44744bc`), FULL **10823** 824/253/2730/626/989/4409/482/510
md5 `af8b8825`, PLAYER `33ece826`, WAKE `aca19299`, suite 209/209
(200 core/vanilla/ext + 9 tools-wad), anchor `5eefbb22` — reproduced
exact before any form; basecheck after census patch and basecheck2 after
forms patch byte-identical `af8b8825`; unknown lane token throws (fail
closed, verified). Corpus **0/8 — demo-sync NOT claimed.** Clean-room
Route B. 24 FULL forms (forms-r46.txt, full table
reports/full-table-r46.md). Nothing integrated; production unchanged.

## Census first (weak E1M6/E2M4/E4M6/MAP22/MAP23 + MAP10)
Detail census/CENSUS-R46.md. Weak chase steps 15,062 (MAP10 52,227);
kind proj 5295/hs 6614/melee 2608/charge 542; frameTics 2/3/4 and
speed 8/10 all live; target player ~all. Blocked weak 1003
(proj 477/melee 342/hs 184), MAP10 12,493. Random moveDir sweep weak
3618 steps; persisting 13,428; same-position stuck far monsters
dominate displacement (MAP10 demon 1621 steps one pos). StepCounter
zero-start weak 1524, negative-start 1043 but zero-blocked entries
only 12 (negative persists across blocked repeats; MAP10 432 entries/
9297 neg-starts). Projectile spawns weak 34 (imp 33, speed10 33,
spread0/homing/invis all zero — aim-spread draw placement gated out),
far>256 21/34, dz nonzero 30/34; impacts player6/wall9/monster18.
Prior falsified not re-screened: player friction, chase geometry
quantization/diagonal (R9), dist3dm (integrated), halfmz (inert),
lk goal cadence, nostep draw removal.

## Verdict: zero strict survivors, zero candidates
No form exceeds 10823. Best table (FULL vs 10823):
- blockedkeep0-meleecharge **10823** (=): all death/kill/sector/
  stuck/item cells equal, but final-state hash differs E3M9/MAP22 —
  divergence without gain, not a survivor/candidate.
- slopehalf-far **9923** (−900): E3M9 +45 but MAP10 4409→3561,
  MAP23 510→413 death regressions, 10 reg cells.
- projzplus16-far **9831** (−992): E4M6 626→406, MAP10 →3609.
- blockedkeep0-proj 7756, blockedreroll-hs 7403, projfwd16-far 7199
  — blocked-negative handling and spawn offset all harmful.
- Cadence ±1 every kind collapses: proj 4815/5499, hs 6071/3884,
  meleecharge 5279/4767. StepCounter reroll 0..14/0..16 proj
  4904/4690. Monster speed ±1 proj 4499/4220, +1 meleecharge 5272.
  moveDir hold/start draws: hold8-hs 5589, nodrawhold-proj 3722,
  startdesired-proj 5905. Projectile speed ±1 far 5097/6268,
  −1 imp 5770; spawn-draw removal far 4700.

Movement/step cadence + projectile speed/aim family falsified at
bracket level: baseline cadence, counter range, blocked-negative
paralysis, moveDir draws, monster speed, and projectile
speed/slope/z/offset/draw all stand as-is. No positive form, so no
census/eyes best-form leg; PLAYER/WAKE rung check not owed (no
survivor/candidate); base rungs reproduced exact.

## 3-round synthesis R44–46 (72 forms, zero survivors, zero candidates)
- R44 queue/exec timing + pain/threshold (24): no form >10823;
  best reactminus1 10762 (E2M4-only regression); every windup/exec/
  pain ±1 collapses 3743–6919. Timing is a sharp optimum.
- R45 wake/sound + reaction decomposition (24): lookminus1-alerted
  12413 carries 3 death regressions + stuck artifact;
  alertwake-los 10836 zero death-reg but WAKE-blocked, 7 reg cells,
  not census-justified, not recommended. Rest inert or harmful.
- R46 movement/step cadence + projectile speed/aim (24): no form
  >10823; best non-equal slopehalf-far 9923 with death regressions.
- Cumulative R41–46: 130 forms on 10823, zero strict survivors.
  Five families falsified (lk/el levers, queue/exec/pain, wake/
  sound/reaction, movement/cadence, projectile speed/aim). The
  10823 baseline (lk-sg + el-top46 stack) is a sharp local optimum
  under every scoped bracket tried; remaining tokens in these
  families are same-family refinements of falsified levers.

## Recommendation: park the D5 hunt at 10823
Binding constraint is corpus 0/8, not lever search. Spend next on
corpus acquisition (real demo corpus to score against) and device
proof (BLU B160V / Moto G rebuild + playtest, UD01). Reopen D5 only
with new corpus evidence or a genuinely new documented-behavior
family Glenn names. alertwake-los (R45) remains the only keep-shaped
token anywhere in R44–46, explicitly not recommended (WAKE-blocked).

Glenn call options: (1) park D5, corpus + device proof next
(recommended); (2) keep-call on alertwake-los despite WAKE block
(not recommended); (3) name a new family for R47+ against this
evidence.
