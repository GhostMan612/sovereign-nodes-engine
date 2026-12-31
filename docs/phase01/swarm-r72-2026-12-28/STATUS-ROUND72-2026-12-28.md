# Round 72 — FULL re-baseline 10524 + skill-flag all-skills decision
# (28 Dec 2026, Glenn decision in chat)

Glenn chose: **re-baseline FULL to the re-measured 10524**
(bisect the drift, document cause) and **keep all-skills
placement** as a deliberate authored-intent deviation
(document + pinning tests, no strict change).

## FULL re-baseline: 10823 -> 10524

The parked 10823 (18 Dec, lk-sg+el-top46 stack at
`44744bc`, deaths 824/253/2730/626/989/4409/482/510) was
carried stale in QA through R70/R71. Re-measured at
`9dda87a` (28 Dec corpus lane, determinism re-verified):
**10524** = 854/253/2401/626/989/4409/482/510. Only
E1M6 (+30) and E3M9 (-329) moved; 6/8 exact. Corpus
still **0/8 gated, demo-sync NOT claimed** — FULL is a
death/survival proxy, not sync.

### Bisect (166 commits, 56 distinct engine states)

Endpoints re-verified by ladder: `44744bc` E1M6=824
E3M9=2730; `9dda87a`/`03e0ffc` E1M6=854 E3M9=2401.
Binary search over distinct source states, FULL-only
probes cross-checked against ladder mode:

- **E3M9 2730 -> 2401 first at `b62cb43`** (feat r65,
  Operation 4 + three engine fixes, 25 Dec). Predecessor
  state `1759042` (r64) still 2730, ladder-verified.
  The three R65 fixes: stairs chain follows the single
  documented next step instead of raising every neighbor
  (E3M3 player's-room bug); doors/ceilings/lifts check
  the whole player body, not just center sector;
  decorations 34/59-63 non-blocking (E3M2 start pin).
  Hunk-isolated (forward-apply each fix alone onto the
  parent, build, run): stairs alone 2730, whole-player
  alone 2730, **decoration-radii removal alone 2401** —
  types 34/59/60/61/62 no longer solid is the whole
  -329 on the E3M9 demo path (console player).
- **E1M6 824 -> 854 first at `493f299`** (feat r69,
  Operation 7 + seven engine fixes, 26 Dec).
  Predecessor `e1e9542` (r68) still 824. The seven R69
  fixes: perpetual floors 53/87 + stop 54/89; sinking
  floors 37/84 picture/type, 84/98 unswapped; shot-door
  46 tag; hitscan fires all crossed gun lines; floor 5
  amount + 119/128/129/130 speeds; missiles/hitscan
  past impassable railings; teleporter pad counts for
  both rooms. Hunk-isolated: gun-lines alone 824,
  floor/teleport/spec group alone 824, **impassable-flag
  vs shots alone 854** — specifically the
  `projectileLineBlocks` site (impassable two-sided lines
  no longer block projectiles) reproduces the whole
  +30; the twin hitscan site was not separately measured.
- No other commit in the range moved either demo:
  baseline held through r64 for both, E1M6 held through
  r68, E3M9 held at 2401 from r65 through r70.

Verdict: drift is explained by deliberate, Glenn-approved
engine fixes (R65/R69), not an unnoticed regression.
**New parked baseline: FULL 10524** (854/253/2401/626/
989/4409/482/510) at `9dda87a`, carried to this round's
head (comment + tests only, no behavior change; ladder
spot-check owed if behavior ever changes). Future QA
records 10524; historical 10823 records stand as dated.

## Skill-flag decision: keep all-skills (authored intent)

Finding (Claude, board 24 Dec; census R71): things with
no skill bits (`flags and 0x07 == 0`) are placed on
every skill by `Simulator`'s placement filter. Census:
DOOM.WAD 75 such things in 19 maps (E3M8 19 rockets,
E4M3 plasma gun, E4M8 cacodemon; DEMO2 5, DEMO3 6, so
commercial demos differ from strict behavior), DOOM2
70, SIGIL 13, NERVE 4, Freedoom 1/2 **zero** (D5 corpus
and FULL unaffected either way), SIGIL II/Plutonia/
TNT/Legacy zero. The E3M2 start pin no longer
reproduces (R65 decoration fix).

**Decision (Glenn, 28 Dec): keep all-skills placement**
as a deliberate authored-intent deviation — a thing
with no skill bits was placed by the map author to be
there. Not strict documented filtering. Implemented as
documentation + tests only; placement code unchanged:

- `Simulator.kt` placement filter carries the decision
  comment (census, corpus impact, do-not-fix warning).
- `SimulatorTest` +4 pinning tests: no-skill-bit thing
  placed on skills 1-5 (incl. ambush-bit-only 0x08);
  skill-bit mismatch not placed / matching bit placed
  (full 1-2/3/4-5 mapping); 0x10 not-in-single-player
  excluded even with no/full skill bits; player/coop/
  deathmatch starts never placed things. Probe barrel
  2035 (unregistered in harness, solid r10 fallback)
  isolates the flag filter from monster RNG/pickups.
- Local: SimulatorTest 30/30 (26 + 4 new). CI is
  authority for the full JVM suite.

Revisit only on a new Glenn decision; commercial-demo
evidence (DEMO2/DEMO3) matching strict behavior is
knowingly traded away, Freedoom corpus evidence is not.

## State

- Base `97ce8a7` (R71 census YA116/RED112). This round:
  comment + tests + docs/QA only, no behavior change.
- Corpus 0/8, demo-sync not claimed, FULL **10524**
  re-baselined. Census unchanged GREEN0/YA116/RED112.
- Merge Glenn's call; device untested this head.
  Op9/Op10 tables posted, Claude builds Thursday.
