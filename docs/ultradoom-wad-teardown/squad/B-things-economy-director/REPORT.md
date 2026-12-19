# Team B — Things / Economy / Director (UltraDooM squad)

16 Dec 2026. Source: `~/workspace/wad-vault-local/DOOM.WAD`, Ultimate Doom
v1.9ud **[verified]** 12,408,292 B, MD5 `c4fe9fd920207691a9f493668e0a2083`,
SHA-256 `6fdf361847b46228cfebd9f3af09cd844282ac75f3edbb61ca4cb27103ce2e7f`,
mode 600, 2,306 lumps, 36 maps E1–E4. Director **kept** in UltraDooM
(locked). Route B clean-room.

**Boundaries honored:** aggregate statistics only. The parser reads thing
type+flags, sector special (secrets), linedef special (exits) and lump
sizes; position/angle bytes are never unpacked, stored or emitted. No
thing coordinates anywhere in this folder — anchor design is
relative/aggregate criteria only. No WAD/assets, nothing for git, no
extracts outside `wad-vault-local` (600). D5/main clones untouched. No
execution-risk flag tripped.

Labels: **[verified]** measured from the WAD this run · **[assumed]**
tuning/model proposal for playtest · **[model]** arithmetic on verified
counts under stated assumptions.

## 1. Thing census — all 36 maps, by type × skill

`data/01-thing-census-by-type-skill.csv` (1,492 map×type rows) +
`data/10-thing-type-totals.csv` (97 distinct types). Skill buckets are the
vanilla flags: easy = skills 1–2, medium = 3, hard = 4–5; multiplayer-only
(flag 16) and ambush/deaf (flag 8, hard) counted separately. A thing can
appear in several skill buckets, so buckets do not sum to record count.
Decor/obstacle types (46 types, 1,042 hard placements) are named
generically `decor_type_<n>` — registry names for decor are unverified in
our sources and are not guessed. Cross-check vs `census/census-doom.csv`:
**396 cells compared, 0 failures** (sectors/linedefs/things/secrets/
monsters/HP/health/ammo per map).

Headline totals **[verified]**, hard skill unless noted:

| Scope | Monsters E/M/H | Monster HP E/M/H | Avg HP/monster H | Health placed H | HP per health pt |
|---|---|---|---:|---:|---:|
| E1 | 239/567/926 | 13,480/31,450/54,250 | 58.6 | 4,070 | 13.3 |
| E2 | 350/565/744 | 41,770/68,480/98,570 | 132.5 | 3,485 | 28.3 |
| E3 | 315/522/697 | 45,890/78,150/108,340 | 155.4 | 4,167 | 26.0 |
| E4 | 474/708/878 | 56,070/93,120/136,040 | 154.9 | 3,333 | 40.8 |
| **All 36** | **1,378/2,362/3,245** | **157,210/271,200/397,200** | **122.4** | **15,055** | **26.4** |

Skill scaling is not uniform **[verified]**: hard/easy HP is 4.02× in E1
but only 2.36×/2.36×/2.43× in E2/E3/E4 — E1's easy mode is a true
tutorial (136 monsters in Op1 easy vs 558 hard), later episodes are
already dense on easy. Director PPS buckets must therefore be calibrated
per episode, not with one global skill multiplier.

Monster roster (hard, all 36): imp 974, shotgun guy 656, demon 443,
zombieman 384, lost soul 323, cacodemon 193, spectre 183, baron 82,
cyberdemon 5, spider mastermind 2. First appearances in campaign (Op)
order **[verified]**: imp/zombieman/shotgun guy E1M1 (shotgun guy easy/
medium only from E1M3), demon+spectre E1M3 hard (spectre easy/medium
E1M9), baron E1M8, cacodemon E2M1 hard/medium (E2M3 easy), lost soul
E2M2 hard/medium (E2M1 easy), cyberdemon E2M8, spider E3M8. These are
the era-pool gates in §5 — the director never debuts a monster early.

## 2. Monster HP / economy curves — episodes and Op1–Op5

`data/02-map-economy.csv` (36 maps), `data/03-episode-op-curves.csv`,
`data/04-monster-composition.csv` (585 map×skill×type rows).

| Op | Maps | Monsters H | HP H | Avg HP | Health H | HP/health | Hitscan share H | Secrets | Keys H |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|
| Op1 Phobos Incursion | 6 | 558 | 29,570 | 53.0 | 2,464 | 12.0 | 55.0% | 30 | 10 |
| Op2 Anomaly Crossing | 7 | 703 | 62,240 | 88.5 | 3,357 | 18.5 | 34.0% | 41 | 14 |
| Op3 Tower and the Fall | 7 | 515 | 74,140 | 144.0 | 2,362 | 31.4 | 15.3% | 24 | 10 |
| Op4 Inferno | 7 | 591 | 95,210 | 161.1 | 3,539 | 26.9 | 19.0% | 29 | 12 |
| Op5 Thy Flesh: Vengeance | 7 | 654 | 98,990 | 151.4 | 2,233 | 44.3 | 31.8% | 36 | 14 |
| Op6 partial (E4M7–8) | 2 | 224 | 37,050 | 165.4 | 1,100 | 33.7 | 43.3% | 5 | 5 |

Findings:

- **Escalation is composition, not count** **[verified]**. Monster count
  is roughly flat Op1→Op5 (558→654) while HP rises 3.35× and avg
  HP/monster 53→151. This validates the locked director rule (density +
  composition, never HP sponge): the authored game already escalates
  exactly that way.
- **Hitscan share collapses then returns** **[verified]**: 55% of Op1
  monsters are hitscan (E1M1 86%, E1M2 77%), 15–19% in Op3–Op4 where
  flyers/heavies carry HP (E3 cacodemon = 28.1% of episode HP, baron
  16.6%), back to 32–43% in E4/Op5–6. E4's spike is barons (32.3% of E4
  HP) *plus* restored hitscan pressure — two dials at once.
- **Health tightens monotonically-ish** **[verified]**: HP per placed
  health point 12.0 (Op1) → 44.3 (Op5). Extremes: E4M1 places **9 health
  points** against 8,690 HP (carryover/berserk-or-die opener; no
  powerups hard), E3M8 places 0 (boss arena, blue armor only), E4M2 is
  the HP peak map (28,380 HP, 441 health). Any director wave on such
  maps without a supply floor is a softlock generator (§5 supply gate).
- **Barrels are an E1 weapon** **[verified]**: 206 of 321 hard barrels
  are in E1 (Op1 alone 138); Op3 has 1. Barrel clusters count as player
  splash in PPS for Op1–Op2 and are nearly absent as a resource later.
- **Ambush/deaf share** **[verified]**: 449/926 E1 monsters are deaf-flag
  (E1M1 28/29), E4 642/878 (73%). Director anchors that wake whole maps
  would destroy the authored first-contact grammar — anchors must be
  local (closet/teleport/return-leg), never global wake-ups.
- **Teleport destinations** **[verified]**: E1 has 3 total (Op1: 2, one
  each in E1M9/E1M5); E4 has 46. Op1 director anchors are therefore
  door/closet/return-leg anchors, not teleport anchors — teleport-based
  waves only become grammar-true from E2 onward.

## 3. Weapon / ammo / health arcs

`data/05-weapon-ammo-health-arc.csv` (campaign order, hard skill,
cumulative). Weapon first placements **[verified]**: shotgun E1M1 →
chaingun + chainsaw E1M2 → rocket launcher E1M3 → plasma gun E2M1 →
BFG9000 E3M3. No plasma/BFG/cells placed in Op1 (cells only via backpack
grant). Re-issue is dense: every weapon appears in ≥16 maps hard
(shotgun 27 placements/26 maps, chaingun 29, rocket 33, plasma 22,
chainsaw 16, BFG 10) — a lost/corpse-expired weapon is re-issued within
a mission or two, which is what makes corpse expiry non-softlocking (§7).

Ammo supply model **[model]**: placed ammo + weapon-pickup contents +
monster-drop potential (zombieman clip 5, shotgun guy 4 shells) +
backpack grants, converted at assumed expected damage (bullet 10×0.85,
shell 70×0.55 pellets-connect, rocket 110×0.70, cell 22.5×0.80).
Supply ratio = expected damage ÷ authored HP. It is an **upper bound**
(kill-all, collect-all, no cap waste — shell cap 50/100 alone wastes
much of E1's drop flood).

| Scope | Placed b/s/r/c (hard) | Supply-upper b/s/r/c | Supply ratio upper | Placed-only ratio |
|---|---|---|---:|---:|
| E1 | 3130/984/78/0 | 4460/2216/100/200 | 2.48 | 1.30 |
| E2 | 1420/916/218/760 | 1940/1204/236/1240 | 1.05 | 0.79 |
| E3 | 1830/828/179/1320 | 2175/1256/201/1840 | 1.07 | 0.78 |
| E4 | 1560/1092/400/3720 | 2145/2096/432/4360 | 1.55 | 1.13 |
| Op1 | 1840/512/44/0 | 2725/1224/58/120 | 2.60 | 1.31 |
| Op3 | 1020/644/201/720 | 1315/868/217/1000 | 1.07 | 0.84 |
| Op4 | 1590/696/168/1180 | 1885/1072/186/1660 | 1.07 | 0.78 |

- E1/Op1 is ammo-rich *because shotgun guys are ammo piñatas*
  **[verified counts, model ratio]**: drops more than double placed
  shells. Director waves in Op1 that add shotgun guys refund the player
  — composition guidance caps director hitscan (§5) partly for this.
- E2/E3 (Op3/Op4) placed-only ratio <0.85: drops, carryover, melee/
  berserk (6 berserks each in E2/E3/E4, 0 in E1), barrels and infighting
  are load-bearing. Pistol-start viability there is real but thin;
  director budget on top needs the supply floor (DW-08).
- Tightest maps **[model]**: E4M4 0.54, E4M1 0.58, E2M9 0.65 (8,000 HP
  at every skill — secret prestige), E3M8 0.73, E2M4 0.77, E2M6 0.81.
  These six get the supply gate in §5. Sensitivity: shell-connect
  0.55→0.75 lifts E1 ratio ~+0.5 and E3 ~+0.15; BFG crowd efficiency
  (cells worth far more than 22.5 in packs) lifts E3/E4 — conclusions
  (E1 rich, E2/E3 thin, named maps tightest) survive both.
- Armor arc **[verified]**: green/blue hard placements E1 18/7, E2 13/9,
  E3 7/8, E4 5/7; armor-bonus points collapse 256 (E1) → 42 (E3).
  Soulspheres steady 9–10/episode. Op1 is armor-generous (11 green,
  5 blue, 144 bonus points) — the teaching episode buffers hitscan
  chip; later Ops must not assume that buffer in PPS.
- Powerups **[verified]**: no berserk/invulnerability in E1 at all;
  invulnerability appears E2 (2) then E3 (8)/E4 (6). Director relief
  logic (delay wave at low HP) matters most exactly where authored
  invulnerability is absent: Op1–Op2.

## 4. Director points and budget formula [assumed tuning]

Monster points: zombieman 1, shotgun guy 2, imp 2, lost soul 3, demon 4,
spectre 5, cacodemon 8, baron 16; cyberdemon/spider are boss-separate,
never purchasable. Per-map heavy-arrival budget:

```
heavy_pts = clamp(round(4 + nonboss_hp_hard/350 + 1.5*op_position
                        + 3*(op-1)), 6, 64)
spend = lean ×0 · expected ×0.35 · heavy ×1.0 · arsenal ×1.7 (cap 80)
```

Rationale: authored placement is lean/expected truth (grammar DW-05), so
expected arrival spends only ~⅓; the budget pays mainly for heavy/
arsenal arrivals, sub-linearly, so being armed stays net advantageous.
Boss HP is excluded from the formula term so boss finales don't
double-pay (E3M8 nonboss HP is 1,800 of 4,800). Unspent budget does not
bank; unspendable budget logs. Same seed + PPS bucket = same waves.

**Supply gate [assumed, evidence §3]:** maps with supply-upper ratio
<0.80 (E4M4, E4M1, E2M9, E3M8, E2M4, E2M6) spend relief-only (supply
drops, delayed pulses) unless PPS = arsenal. Formula values in
`06b-director-budget-scaling-op1-op5.csv` are ceilings; the gate
overrides spend.

## 5. Op1 director budgets, caps, era pool

`data/06-director-budgets-op1.csv` + `data/07-anchor-criteria-op1.csv`
(23 anchor slots). Era pool **[verified gates]**: imp, zombieman,
shotgun guy from E1M1; demon/spectre only from E1M3 onward (spectre
hard debut; on easy/medium spectre waits for E1M9 — pool follows the
skill being played). No baron/cacodemon/lost soul in Op1 director
waves, ever: their debuts are authored beats (E1M8/E2M1/E2M2).

| Map | Pos | Authored H n/HP | Hitscan % | Ambush % | Barrels | Budget exp/heavy/arsenal | Alive cap | Hitscan cap | Pulses |
|---|---|---|---|---:|---:|---|---:|---:|---:|
| E1M1 Hangar | 1 | 29 / 900 | 86% | 97% | 6 | 3 / 8 / 14 | 6 | 2 | 3 |
| E1M2 Nuclear Plant | 2 | 79 / 2,380 | 77% | 70% | 24 | 5 / 14 / 24 | 8 | 3 | 4 |
| E1M3 Toxin Refinery | 3 | 131 / 6,140 | 57% | 24% | 28 | 9 / 26 / 44 | 10 | 3 | 4 |
| E1M9 Military Base* | 4 | 103 / 7,720 | 33% | 22% | 20 | 11 / 32 / 54 | 10 | 3 | 4 |
| E1M4 Command Control | 5 | 85 / 4,730 | 45% | 15% | 32 | 9 / 25 / 42 | 10 | 3 | 4 |
| E1M5 Phobos Lab | 6 | 131 / 7,700 | 56% | 64% | 28 | 12 / 35 / 60 | 12 | 4 | 4 |

*secret map, in-sequence. Lean PPS = 0 everywhere. Projectile and melee
sub-caps = alive/2 (3–6); heavy/flyer caps = 0 in Op1. Hitscan cap
≤⅓ alive (DW-06 min() rule). Relief window 45 s after each pulse.

Harder-later is two-scale **[verified authored + assumed budget]**:
authored HP rises 900→7,700 across Op1 with the secret spike at E1M9;
budget heavy pts rise 8→35, alive cap 6→12, and composition shifts from
hitscan-teaching (E1M1–2, director adds mostly imps) to demon/spectre
melee pressure (E1M3+). Composition guidance for every Op1 pulse:
hitscan ≤25% of director points (authored Op1 is already 55% hitscan —
director must not amplify it, and shotgun-guy drops refund shells);
imp/demon/spectre ≥60%; counter-composition ≤40% of points; spawned
monsters drop nothing (no drop-farming the piñata economy).

Anchor criteria (relative only, per slot in CSV): authored-beat anchors
only — key-grab return, hub re-entry, secret return, exit approach,
finale approach; never in player LOS at trigger; ≥192u from trigger
point or behind closed door/teleport tell; never on key/exit/secret
tile, never in seam chamber; floor/headroom/radius/path-out validated
for the largest pool member; escape loop + LOS-breaking cover within one
strafe; hitscan spawns need a sightline break; pulses >10 pts split
into ≥2 sub-pulses (kill-threshold or 12 s); E1M1 gets no anchor before
the first-weapon beat, and its 97% deaf authored set means director
spawns must not chain-wake the map. Anchor *locations* are authored/
validated at bake time against these criteria — none are extracted here.

Scaling beyond Op1 (`06b…csv`, 34 maps): heavy budget reaches 49 pts at
Op3 finale (E3M2), 58 at Op2 finale E2M4 (supply-gated), 64 (clamp) at
Op5 finale E4M6; alive caps 11→17 by Op5 finale, hitscan cap = alive/3.
Budget growth Op1→Op5 is ~1.8× at finales while authored HP grows
2.7× — deliberately sub-linear so late arsenal still feels powerful.

## 6. Elite placement — Op1 finales

`data/08-elite-plan-op1.csv`.

- **E1M5 Phobos Lab (Op1 finale): named elite demon** — graft +50% HP
  (150→225), +10% speed, cost ×2.5 = 10 pts from the finale pulse;
  honour guard imps + ≤2 shotgun guys inside hitscan cap 4. Heavy/
  arsenal PPS only; expected PPS gets the honour guard without the
  elite. Why demon: melee-priority lesson immediately before the E1M8
  Baron pair, without stealing the Baron's era debut. Kill not required
  to exit; never blocks key/exit; readable tint/scale at HD and strict.
- **E1M9 Military Base (secret): optional mini-elite spectre** — same
  graft (225 HP, 13 pts), exit-approach pulse, heavy/arsenal only. E1M9
  is already Op1's HP spike (7,720) with its thinnest health (226), so
  the elite is opt-in risk/reward; this is the ≤1 named hunt outside
  the finale (DW-09); nothing essential behind it.
- **E1M1–E1M4: no elite.** Weapon introductions carry the novelty;
  an elite here taxes pistol-start and teaches the wrong lesson.
- **Lookahead guard, E1M8 (Op2):** no director elite stacked on the
  authored Baron pair / tag-666 boss-death special; budget halved,
  honour guard only, hitscan cap 2. Same rule generalizes: authored
  boss finales (E2M8, E3M8, E4M6/E4M8) get guard/relief, not elites.

## 7. Corpse-drop tuning evidence

`data/09-corpse-drop-tuning.csv` (Op1–Op5, 34 maps). Traversal proxy
**[model — no coordinates, no path data]**: clear-minutes proxy from
sectors/keys/secrets/HP aggregates; retrieval estimate for a midpoint
death = 0.55×(prior maps in Op) + 0.35×(death map), with a fast variant
0.35/0.25 (known route, running). Required timer = 1.5× retrieval
(CT-11 grace factor). Absolute minutes need bot/playtest telemetry;
the *shape* of the conclusion is robust across both variants.

- **A single full-Operation timer at the proposed caps cannot work.**
  Required timer fits cap 360 s on only 6/34 maps, 480 s on 7/34,
  600 s on 9/34 (fast variant: 14/34 at 600 s). Finale deaths need
  1,555 s (Op1 E1M5) to 2,283 s (Op5 E4M6) at ×1.5 grace; even the fast
  variant needs 1,006–1,475 s. A 15–38-minute timer is not pressure,
  it's decoration — and death already punishes with full Op restart.
- **Segment timer works [assumed design]:** timer dormant while
  re-clearing prior missions, activates on entering the death mission.
  In-map segment requirement (×1.5) fits 360 s on **34/34 maps**
  (finale segments 57–289 s). Proposed: base 180/300/420 s by mode is
  then generous headroom over segment need; keep caps 360/480/600 as
  segment caps, kill extension +2 s capped +30 (first kills in the
  reset Op only; director-spawned/resurrected kills grant nothing —
  no farming), first-death grace +50%, paused in menus/map/background.
- **Secret-map corpse (E1M9/E2M9/E3M9/E4M9):** segment timer dormant
  until secret re-entry solves the re-find problem; skipping the secret
  forfeits the corpse at Op end — warn once at the rejoin mission entry.
  Progress is never at risk: **keys never drop** (hard rule), respawn-
  issue gear never drops, one corpse ever, second death overwrites.
- **Economy interaction [verified counts]:** corpse contents = arsenal/
  ammo above respawn issue. Expiry is survivable because weapon
  re-issue is dense (§3) and Op1 ammo is drop-rich; expiry bites hardest
  on heavy ammo (rockets/cells) in Op3–Op5 where placed supply is thin
  — exactly where the toll also bites. Do not stack toll + corpse expiry
  on the same transition: if the corpse expired in the finale, waive or
  halve that Op's exit toll **[assumed, Glenn call]**. Recovery-rate
  target stays 60–80% telemetry (CT-11); <40% = tuning failure.
- Retrieval route = the reset Operation itself; no corpse-only
  shortcuts (CT-10). Corpse snaps to nearest reachable floor from death
  spot (hazard/geometry), validator proves every reachable death point
  is corpse-reachable inside the segment timer with respawn loadout.

## 8. Glenn calls from Team B

1. **Corpse timer form:** segment timer (recommended, §7) vs full-Op
   timer at 15–38 min vs per-mission refresh. Blocks TD-07 numbers.
2. **Toll × corpse-expiry stacking** waiver (§7) — adopt or not.
3. **Budget constants:** heavy formula + PPS multipliers (0/0.35/1/1.7,
   arsenal cap 80) and Op1 caps (alive 6→12, hitscan ≤⅓) as playtest
   starting values, or retune before prototype.
4. **Supply gate** at ratio <0.80 (six named maps) — relief-only unless
   arsenal PPS.
5. **Elite grafts:** demon finale + spectre secret mini-elite in Op1;
   elite naming/tint language; +50% HP / +10% speed / ×2.5 cost.
6. **Director in Power Fantasy** (pre-existing conflict, grammar §4) —
   budgets here assume Arcade/Continuous; Power Fantasy would take the
   arsenal column as its expected column if Glenn keeps director there.

## 9. Files

Scripts: `scripts/thing_census.py` (regenerates all data, asserts WAD
hash/size, cross-checks prior census), `scripts/verify.py` (boundaries +
reconciliation + forbidden scan). Data: `01` thing census by type×skill ·
`02` map economy · `03` episode/Op curves · `04` monster composition ·
`05` weapon/ammo/health arc · `06` Op1 director budgets · `06b` budget
scaling Op1–Op5 · `07` anchor criteria Op1 · `08` elite plan Op1 ·
`09` corpse-drop tuning · `10` thing-type totals · `summary.json`.
Byte counts and verification output: see README.
