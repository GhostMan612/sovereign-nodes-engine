# D5 Constant Audit — demo-sync playsim constants

Glenn decided D5 strict (14 Dec 2026): strict demo-sync corpus
before v1.0. This audit tables every playsim constant that can move
a demo out of sync. Code mirror: `sim/ConstantAudit.kt` (test keeps
count/names honest). Sources are documentation only — DoomWiki
format/gameplay prose, Unofficial Doom Specs, Unofficial LMP Format
Description, secondary behavioral movement documentation. No Doom
source was consulted; no code listings were used.

Confidence: **EXACT** = documentation gives the value, code uses it.
**DOCUMENTED-RANGE** = band documented, dice/cadence ours.
**APPROX** = our approximation; a divergence source until corpus
evidence or better documentation settles it.

## Fixed in D5 (documented exact values)

| Constant | Was | Now | Source |
|---|---|---|---|
| Thrust per ticcmd unit | 2294 raw (tuned) | **2048 raw** (1/32 u/tic) | secondary behavioral movement documentation |
| Thrust/friction order | friction before move | **thrust → move → friction** | same |
| Air control | 1/8 thrust | **none** (thrust only on floor) | same |
| Stop speed | none | **1/16 u/tic both axes, no cmd → zero** | same |
| Side clamp | 40 (SR50 impossible) | **50** | DoomWiki straferunning prose |
| Turn conversion | ×119305 approx | **demo byte <<24; live exact 2³²/36000** | Unofficial LMP description |
| RNG | Numerical Recipes LCG (ours) | **256-byte table generated from documented LCG** (134775813/+1 mod 2²⁴, seed 1, high byte), advance-then-read, wrap, reset index 0, byte-modulo dice | DoomWiki RNG prose (multiplier/increment/table shape); generated sequence's first entries 0, 8, 109, 220, 222, 241, 149, 107, 75, 248 match documented values — that match is how seed/output-byte were verified, no table copied |

Friction 59392 (0xE800, 90.625%/tic, DoomWiki "Friction" prose)
was already exact. With thrust/order fixed, terminal speeds are
derived, not tuned: run ≈16.7, walk ≈8.3 u/tic (documented).

**These fixes change simulation hashes deliberately.** The E1M1
regression hash `c74e56cd…` (M3–M12) is superseded; new hash and
before/after are recorded in D5-VERIFICATION.md. Any hash recorded
before D5 (frames are unaffected — rendering unchanged; state,
save/load-continue, audio-run hashes move) must be re-baselined.

## Already exact

Tic rate 35/s; player radius/height/view/step 16/56/41/24;
forward 25/50, strafe 24/40/50 (note: DoomWiki demo table says
walk-forward 24 in one cell, gameplay/straferunning prose says 25;
we keep 25 and flag the discrepancy); momentum cap 30 u/tic/axis;
use/melee range 64; hitscan range 2048; projectile speeds
rocket/plasma/BFG 20/25/25 u/tic.

## Documented range, our dice/cadence

Damage dice (bullet (1..5)×3 documented band 3–15; others
(1..8)×(max/8) against documented bands); monster pain chance
(registry percent vs byte draw, threshold scaling ours); door
wait ~150 / lift wait ~105 tics (speeds approx); gravity
1 u/tic² nominal (application order player vs things inconsistent
— flagged, not changed without evidence); thing friction 0xE800
after move (projectile/airborne exemptions partial).

## Approximations — remaining desync sources, in expected impact order

1. **RNG call order/count** — our AI/combat structure vs vanilla
   thinker order. Not documented at call-site granularity. This is
   the main remaining desync source; corpus divergence reports
   (first divergent checkpoint) localize where it first bites.
2. **Monster cadence** — attack cooldowns/reaction timing
   (18–50 tics + RNG) are ours; behavior prose only.
3. **Monster chase** — continuous speed scaling vs documented
   state-cadence movement.
4. **Hitscan accuracy** — hitChance curve ours vs documented
   spread angles.
5. **Collision/slide corner cases** — circle-vs-segment + axis
   slide vs documented BLOCKMAP behavior.
6. **Splash falloff curve, sector-damage cadence** (32 tics ours).

Corpus pass is **not** claimed until demos complete in sync.
Freedoom attract-demo results are in D5-VERIFICATION.md, reported
as-is.

Round 15 (player path-drift, PLAYER_ONLY judged): bbox footprint
floor/ceiling kept (highest floor / lowest ceiling under the
square bbox); corner-sampled variant, approach-then-slide, and
z-move-before-gravity rejected/reverted on PLAYER_ONLY metrics.
See D5-ROUND15.md.

Round 16 (bbox footprint monsters/things, WAKE judged): entity
destination/momentum/flying/charge footprint bounds (opening
form) kept, FULL eight-death identical 6977, WAKE contact
identical; chase settle on footprint floor reverted (WAKE
kills 45->57, FULL 6977->4334, mixed WAKE). See D5-ROUND16.md.

Round 17 (monster z gravity/step-up, WAKE judged): gravity-fall
forms reverted (center step-up/footprint landing FULL
6977->5510; center landing 6977->5886; footprint fall with
step-up only on sector crossing 6977->5510 — WAKE kills rose
but sectors/stuck/items worsened); moved-only center settle
plus step-height rise cap kept, ladder identical 6977.
See D5-ROUND17.md.
