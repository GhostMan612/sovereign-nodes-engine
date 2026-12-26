# D5 Round 35 — Round 1 of 3 (bracket retest on integrated baseline) — 18 Dec 2026

Baseline PR #11 `401b33b` (d3far256+jhnonproj integrated), corpus 0/8
(never demo-sync), FULL deaths 739/253/2091/604/922/4253/473/510 = 9845,
PLAYER_ONLY 199/932/77, WAKE 40/165/1475/96, accepted stuck cells
E3M9 131 / MAP10 93 census-justified. Parallel-4 JVMs, FULL-first,
`-Dlane.exp` selector Simulator built from in-tree source + bracket forms
only; clean-room Route B, no Doom source consulted. One execution-risk
flag tripped on a read-only listing of an old lane clone tree; that tree
was not executed/copied — definitions were read as plain text and the
harness rebuilt fresh from the repo. One VM restart mid-compile; resumed
from checkpoint, zero completed forms re-run.

**Baseline reproduction: exact.** FULL md5 `c0b6057e` = round-34 candidate
log; PLAYER_ONLY md5 `33ece826`, WAKE md5 `c4f7db50` — integration is
behaviorally identical to the candidate it integrated. Stronger: all 19
forms that round 34 ran as `d3far256+jhnonproj+<form>` reproduce identical
deaths/kills/sectors/stuck/items when run as `<form>` alone on the new
baseline. The genuinely new measurements this round are halfmz,
lk-meleekind, and unscoped thrpertic.

**Zero strict survivors. Zero census-justified keep-candidates. Nothing
integrated.** Strict rule: PLAYER/WAKE non-regress + FULL zero death
regression + zero submetric regression vs new baseline (stuck at accepted
131/93 = baseline).

## Bracket sign flips (the round's finding)

Bracket sign is baseline-relative, confirmed the hard way: the two
strongest old brackets now *destroy* the integrated MAP10 gain instead of
adding to it. Their old MAP10 survival window is the same window
d3far256+jhnonproj now occupies, and perturbing it is pure loss.

- **halfmz 8362** (old base: 7930, +953, no death regression) — now
  MAP10 death 4253→2770, kills 7→4, sectors 29→22, items 9→6. All other
  demos byte-identical. Sign flipped; closed on this baseline.
- **lk-meleekind 9127** (old base: 8282, MAP10 +1305) — now MAP10 death
  4253→3535, sectors 29→27, items 9→8; kills 59 (best of round).
  Sign flipped; closed on this baseline.
- **thrpertic (unscoped) 8452** (old base: 7818 bracket, E4M6 −64 only)
  — now E3M9 2091→1851, E4M6 604→540, MAP10 4253→3164. It is exactly
  the union of its scoped parts (thrperticproj 9541 = E3M9+E4M6 cells,
  thrpertichitscan 8756 = MAP10 cell, thrperticcharge inert). Closed.

## Death-non-regressing forms (PLAYER/WAKE run)

- **lkstepproj 9985** (+140: E1M6 739→741, MAP10 4253→4391) — best
  candidate, still 8 submetric cells (E1M6 k/s/i, E2M4 k, E3M9 k,
  MAP10 sectors 29→26, stuck 93→94, items 9→8). Not census-justified:
  regressions are kills/items/sectors, not only gained-window stuck
  (the +1 stuck alone would have been). PLAYER_ONLY byte-identical;
  WAKE diverges with kills down on E1M6/E2M4/E3M9/MAP22 — WAKE regresses,
  so it fails strict on two independent axes.
- **spawnznonmon 9845** deaths identical, items E2M4 9→8 / MAP22 7→5;
  PLAYER items down on E2M4/MAP10/MAP22, WAKE E2M4 kills/items/sectors
  down. No gain, pure item loss. Closed.
- **lkstepcharge 9845** FULL byte-identical to base (inert), PLAYER
  identical, but WAKE E1M6 diverges (stuck 226→160, sectors 12→11,
  items 16→18) — census-inert on FULL only, not a survivor (no gain).
- **thrperticcharge 9845** byte-identical on all three rungs. Fully inert.

## Falsified again on new baseline (exact round-34 numbers)

lkstephitscan 9952 (MAP10 death regress + 12 cells), nostep family
6761–7861 (death regressions E1M6/E3M9/E4M6/MAP10), pickupsq/pickupsqle
8248 (MAP10 4253→2656), deduplast 7353 (MAP10 4253→1761), spawnz/
spawnzall 9601 (single cell: E1M6 death 739→495, against k61/i85 gains —
closest one-cell form, but a death regression is a death regression),
fricaway 7741 / fricroundaway 6441 (E3M9 no-death with stuck 590/499 —
player path degraded, inflated totals rejected).

## Eyes (verified read)

Best candidate lkstepproj: MAP10 DEMO2 `--eyes-every 500`, 25 captures /
11 stuck events, deathTic 4391 stuck 94 = FULL row (hash match);
stuck frames wall/liquid/arachnotron-adjacent (2273 liquid, 2839
arachnotron, 3564/3898 wall), death frame 4391 normal. E3M9 DEMO3:
25/9, deathTic 2091 stuck 131 = FULL row. Base MAP10: 26/12,
deathTic 4253 stuck 93. Capture non-mutating. No visual anomaly.

## Verdict / Round 36 direction

Every pre-integration bracket is now either sign-flipped (halfmz,
lk-meleekind, thrpertic), inert (lkstepcharge, thrperticcharge), or
re-falsified at identical numbers. The bracket inventory is exhausted on
this baseline; lkstepproj (+140, 8 cells, WAKE regress) is the only
death-positive form left and its repair would need a lever that restores
E1M6/E2M4/E3M9 kills without touching MAP10 — round 34's cap40 crosses
showed denominator tuning trades exactly those cells the wrong way.
Recommended Round 36: stop re-screening chase/projectile brackets;
screen a *new lever class* against the remaining death windows
(E2M4 253 and MAP22 473 are the earliest deaths and no bracket has ever
moved them; E4M6 604 likewise untouched by every surviving form), or
census the E2M4/MAP22 death windows first (census-first per round-34 RSI)
to see what mechanism even owns them.

## RSI

- Learned: bracket sign flips are real and total — both MAP10 brackets
  inverted because the integrated candidate occupies their window;
  "retest alone" was cheap insurance that also proved integration
  equivalence (19/19 forms identical) for free.
- Friction: VM load ~10 from parallel rounds + one restart; parallel-4
  FULL screening took ~24 min wall for 22 forms.
- One bounded revision: future retest rounds run only forms not already
  measured on the candidate-equivalent baseline (3 of 22 here were new);
  the other 19 served as equivalence proof this once and need not repeat.
  Metric: survivors 0, keep-candidates 0, sign flips 3, inert 2,
  equivalence 19/19, unsupported 0. Builder≠reviewer.
