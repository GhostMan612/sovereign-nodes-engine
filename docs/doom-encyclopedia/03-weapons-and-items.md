# 03 — Weapons and Items

*UltraDooM Encyclopedia. Clean-room documentation only: behavioural and
numerical facts about the classic games, plus Glenn's UltraDooM design layer.
No source listings, no decompiled material, no asset rips.*

**Siblings:** [INDEX](INDEX.md) ·
[01 Timeline & Maps](01-timeline-and-maps.md) ·
[02 Monsters](02-monsters.md) ·
[04 Mechanics & Specials](04-mechanics-and-specials.md) ·
[05 ID24 / Boom / MBF21](05-id24-boom-mbf21.md) ·
[06 Level Design, Seams & Operations](06-level-design-seams-operations.md) ·
[07 Audio & Music](07-audio-and-music.md) ·
[08 Engine & D5 Glossary](08-engine-and-d5-glossary.md)

**Evidence labels:** **[verified]** = checked against DoomWiki or the cited
reference for this chapter; **[assumed]** = widely documented value or
UltraDooM design intent not re-verified here, confirm against the definition
registry before relying on it; **[decided]** = Glenn's call, 14 Dec 2026.

---

## 1. The arsenal, fist to BFG

Damage dice are the classic shorthand: `d3×5` means a 1–3 roll multiplied by
5 (so 5, 10 or 15 — never 7). Player hitscan rolls `d3×5` where monster
hitscan rolls `d3×3` (3–15); that asymmetry is why the player's pistol
out-trades a zombieman's rifle. See [02](02-monsters.md) §2. **[verified]**

| Weapon | Slot | Ammo / shot | Damage | Refire (held) | Spread / notes |
|---|---|---|---|---|---|
| Fist | 1 | — | `d10×2` = 2–20; **×10 under berserk** (20–200) | ≈17 tics (≈124/min) | Melee, 64-unit reach. Silent-ish: still alerts monsters that hear the swing **[assumed]** |
| Chainsaw | 1 | — | `d10×2` = 2–20 per bite | ≈4 tics (≈525/min) | Same roll as fist, ~4× as often; pulls the player's view toward the target and nudges them forward; no knockback on the victim |
| Pistol | 2 | 1 bullet | `d3×5` = 5–15 | ≈14 tics (150/min) | First shot of a burst perfectly accurate; held fire spreads |
| Shotgun | 3 | 1 shell | 7 pellets × `d3×5` = 35–105 | ≈37 tics (≈57/min) | Horizontal pellet spread only, no vertical |
| Super shotgun (Doom II) | 3 | 2 shells | 20 pellets × `d3×5` = 100–300 | ≈51 tics held (≈41/min) | Wider horizontal spread **and** vertical spread; close-range delete button, poor at range |
| Chaingun | 4 | 1 bullet | `d3×5` = 5–15 | ≈4 tics (≈525/min) | Fires in pairs; first pair accurate, then spread. The pain-stunlock tool (see [02](02-monsters.md) §1) |
| Rocket launcher | 5 | 1 rocket | Direct `d8×20` = 20–160, **plus** splash up to 128 falling with distance | ≈20 tics (105/min) | Projectile ≈700 u/s. Splash hurts the player; cyberdemons and spiderdemons are splash-immune **[assumed]** |
| Plasma gun | 6 | 1 cell | `d8×5` = 5–40 | ≈3 tics (700/min) | Fast projectile; highest sustained DPS of the "normal" guns |
| BFG9000 | 7 | 40 cells | Ball `d8×100` = 100–800 on impact, **plus 40 tracers** fanning from the player toward the ball's impact direction, roughly 49–87 each **[assumed range]** | ≈56/min | The tracers, not the ball, do most of the work — and they originate at the *player*, so positioning at impact time is the skill |

**[verified]** — damage dice, slots, ammo costs and refire rates cross-checked
against the Skulltag weapons table (stated as read from the released engine
constants via DoomWiki) and the classic Doom weapon-damage FAQ. Spread angles
are described qualitatively; exact angular values are **[assumed]** and
belong in the registry audit ([08](08-engine-and-d5-glossary.md)), because
pellet spread is where a clean-room engine most easily drifts from vanilla
feel without anyone noticing on paper.

Weapon-pickup ammo **[verified in part]**: a placed shotgun/chaingun comes
with 8 shells / 20 bullets, rocket launcher 2 rockets, plasma gun and BFG
40 cells each **[assumed for plasma/BFG]**; dropped weapons carry half
(4 shells, 10 bullets — see [02](02-monsters.md) §2.1). On I'm Too Young To
Die and Nightmare!, ammo pickups (including weapon contents) are doubled.
**[verified]**

First appearances, for era-pool purposes ([01](01-timeline-and-maps.md),
[02](02-monsters.md) §7): shotgun E1M1 (secret), chainsaw and chaingun E1M2,
rocket launcher E1M3, plasma gun and BFG later in Doom I; super shotgun
MAP02 of Doom II. **[verified for shotgun/SSG/chaingun/chainsaw/rocket via
the weapons table; plasma/BFG first maps assumed]**

### 1.1 ID24 weapons: Incinerator and Calamity Blade

Legacy of Rust / ID24 add two weapons sharing a fifth ammo type, **fuel**
(see §2). Thing numbers 36917 (Incinerator) and 36916 (Calamity Blade /
"heatwave generator") close out the ID24 thing range 36864–36917.
**[verified]**

| Weapon | Slot | Ammo | Damage | Refire | Notes |
|---|---|---|---|---|---|
| **Incinerator** (the flamethrower) | 8 (6 in some carousels) | 1 fuel / burst | 5–40 impact, plus burning ground: 5 splash damage in a 64-unit radius on impact and five more times at 6-tic intervals over ≈44 tics | 1 burst / 3 tics (700/min) | Projectile ≈1400 u/s. Plasma-gun damage per hit plus damage-over-time; point-blank use burns the player. First in Legacy of Rust MAP15 (secret), first standard level MAP04 |
| **Calamity Blade** (heatwave generator) | 9 (7 in some carousels) | 10 fuel per charge level, 1–5 levels | Each level fires 3 ripping projectiles, 10–80 each, spread widening with charge (level 1: 3 projectiles over 10°; level 5: 15 over 70°) | 20 tics charge per level (105/min at level 1 down to 21/min at level 5) | Hold-to-charge; projectiles pierce and can hit repeatedly while passing through. Weak against fliers at very different heights. First in Legacy of Rust MAP06 |

**[verified]** — DoomWiki Incinerator, Calamity blade, Fuel can/tank
articles. Both weapons arrive with 20 fuel (40 on skills 1 & 5); fuel cap
150, or 300 with backpack. **[verified]** Despite the name, the Calamity
Blade is a ranged charge weapon, not a melee slot upgrade — UltraDooM design
notes that called it a "blade as melee slot upgrade" are superseded by the
verified behaviour above; if Glenn wants a true melee blade in Sovereign
chapters it is a *new* definition, not this one. **[flagged, not decided]**

> **Correction (16 Dec 2026):** the Calamity Blade is a **ranged
> hold-to-charge heatwave** weapon (charge levels fire ripping heatwave
> projectiles, table above) — **not melee**. Any design note, slot plan,
> or balance assumption treating it as a melee weapon is superseded.

**NG+ carry-back [decided]:** on New Game+, the flamethrower (Incinerator)
and Calamity Blade carry back into earlier chapters. Fuel economy must
therefore exist (or be gracefully absent) in chapters that never placed a
fuel pickup: the transition toll (§6) and director counter-composition
([02](02-monsters.md) §8) are the balancing levers, not confiscation.

## 2. Ammunition, caps, backpack

| Ammo | Small pickup | Large pickup | Cap | Cap with backpack | Feeds |
|---|---|---|---|---|---|
| Bullets | Clip 10 (dropped clip: 5) | Box of bullets 50 | 200 | 400 | Pistol, chaingun |
| Shells | 4 shells | Box of shells 20 | 50 | 100 | Shotgun, super shotgun |
| Rockets | Rocket 1 | Box of rockets 5 | 50 | 100 | Rocket launcher |
| Cells | Energy cell 20 | Cell pack 100 | 300 | 600 | Plasma gun, BFG9000 (40/shot) |
| Fuel (ID24) | Fuel can 10 | Fuel tank 50 | 150 | 300 | Incinerator, Calamity Blade |

**[verified]** — DoomWiki Ammo, Backpack, Fuel can/tank articles. Large
pickups are exactly 5× small; skills 1 and 5 double all ammo gains; picking
up ammo past the cap wastes the overflow (you receive only up to the cap and
the pickup is consumed). **[verified]**

The **backpack** (thing 8) doubles every cap and immediately grants one
small pickup of each ammo type (10 bullets, 4 shells, 1 rocket, 20 cells;
in Legacy of Rust, 10 fuel instead of cells). Repeat backpacks grant only
the ammo. In vanilla it lasts to the end of the episode (Doom I) or game
(Doom II). **[verified]** UltraDooM: backpack persistence across chapter
boundaries is part of the carryover rules in §6 — **[assumed]** it carries in
Continuous (it is equipment, not ammo) and resets in Classic episode starts,
matching vanilla.

In Legacy of Rust, fuel *replaces* cells as pickups; in the ID24 spec proper,
fuel is a distinct fifth ammo type coexisting with cells. **[verified]**
UltraDooM follows the spec (five pools), because NG+ carry-back (§1.1) puts
fuel weapons into cell chapters and vice versa. **[assumed design]**

## 3. Health and armor

| Pickup | Thing # **[assumed]** | Effect |
|---|---|---|
| Health bonus (potion) | 2014 | +1 health, can raise to 200. Counts toward items % |
| Stimpack | 2011 | +10 health, only if below 100 |
| Medikit | 2012 | +25 health, only if below 100 |
| Soulsphere | 2013 | +100 health, can raise to 200. Counts toward items % |
| Armor bonus (shard) | 2015 | +1 armor, can raise to 200; does not change armor class **[assumed]** |
| Security armor (green) | 2018 | Sets armor to 100, class 1 (absorbs 1/3 of damage) |
| Combat armor (blue) | 2019 | Sets armor to 200, class 2 (absorbs 1/2 of damage) |
| Megasphere (Doom II) | 83 | Sets health **and** armor to 200, armor class 2 |

**[verified in effect; thing numbers assumed]** — DoomWiki Item article for
effects and the megasphere; armor absorption fractions are standard
documented behaviour. Rules that bite:

- Armor pickups *set*, they don't add: green armor at 150 blue armor is a
  downgrade the engine will happily let you take. **[assumed]** UltraDooM
  keeps vanilla behaviour in Classic; whether Continuous warns/refuses is an
  open UX call, not a mechanics change.
- Bonus pickups (health/armor +1) are the only way past 100 without a sphere,
  and the only health/armor that counts toward items % besides spheres.
- Health/armor above 100 is the real difficulty buffer the transition toll
  (§6) is priced against.

## 4. Powerups

| Powerup | Duration | Effect |
|---|---|---|
| Invulnerability | 30 s | Immune to damage (telefrag excepted **[assumed]**); inverted-grayscale view. Counts toward items % |
| Partial invisibility (blur artifact) | 60 s | Spectre fuzz on the player; monsters aim with wide random scatter. Can *hurt* against hitscanners/arch-viles by scattering fire into your strafe path. Counts toward items % |
| Radiation shielding suit (radsuit) | 60 s | Immune to damaging floors (strongest floors may still leak in vanilla **[assumed]**); green tint |
| Light amplification visor | 120 s | Full-bright vision everywhere. Counts toward items % |
| Computer area map | Rest of level | Reveals unvisited areas on the automap (mapper-hidden lines stay hidden). Counts toward items % |
| Berserk pack | Rest of level | Health set to 100 (if below); fist damage ×10 (§1); red tint fades. Counts toward items % |
| Backpack | Episode/game (vanilla) | §2. Not timed |

**[verified]** — DoomWiki Item article (durations, tints, items-% flags).
Design notes: powerups are *timed verbs*, and the director
([02](02-monsters.md) §8) should read an active invulnerability the way it
reads a hoarded BFG — as a reason to spread the formation, not to wait it
out. Berserk is the one powerup that changes a weapon definition (fist ×10)
rather than the player; in registry terms it is a fist-variant swap for the
level's duration. **[assumed design]**

## 5. Keys and barrels

**Keys.** Three colours — red, blue, yellow — each in keycard and skull-key
form; either form opens that colour's doors (the distinction is flavour and
mapper signalling, not mechanics). Keys are per-level in vanilla: they do
not carry between maps, let alone chapters. **[assumed — standard documented
behaviour]** UltraDooM keeps per-map keys in every mode; carryover (§6) is
about arsenal, never about skipping a chapter's locks. Thing numbers:
blue card 5, yellow card 6, red card 13, yellow skull 39, blue skull 40,
red skull 38. **[assumed]**

**Barrels** (thing 2035, exploding barrel): 20 HP; on death, explosion up to
128 damage falling with distance over a ≈128-unit radius — rocket-splash
rules without the direct-hit dice. **[assumed values, standard documented]**
Barrels chain-react, trigger monster infighting when a monster's attack sets
one off, and are the cheapest area-denial the *mapper* (or a Volatile elite,
[02](02-monsters.md) §6) can place. They do not count toward kill %. In
director terms a barrel cluster is pre-placed splash the player can spend —
counter-composition should count it as part of the player's arsenal for that
room. **[assumed design]**

## 6. Carryover and the transition toll

Vanilla carryover is binary: within an episode/game everything carries;
between Doom I episodes (and on death-and-restart) you pistol-start —
100 health, pistol, 50 bullets. UltraDooM's campaign is one long chain of
chapters ([01](01-timeline-and-maps.md)), so binary carryover either
snowballs (Continuous with a full BFG from chapter 2 onward) or resets the
fantasy every chapter. The toll is the middle path.

**Transition toll [design, as briefed]:** at a chapter boundary in
**Continuous** mode, heavy ammo is taxed to roughly **one third** of what
the player carries in — rockets, cells and fuel are cut to ~1/3 (rounded,
with a small floor so a weapon is never carried in bone-dry **[assumed]**);
bullets and shells, health, armor, weapons and backpack carry untaxed.
Rationale: heavy ammo is the snowball currency (rockets/cells/fuel decide
finales), while bullets/shells are pacing currency the next chapter's maps
already budget for. The toll is announced on the intermission screen — a
visible price, never a silent confiscation — and named-elite finales
([02](02-monsters.md) §6) are where the player is *meant* to spend down
before paying it.

Open parameters, all **[assumed]** until playtested: exact fraction per ammo
type, whether armor above 100 decays to 100 at the boundary, whether the
toll scales with difficulty, and whether NG+ (§1.1) pays a steeper toll in
exchange for the carried-back ID24 weapons.

## 7. Modes

| Mode | Arsenal | Monsters / director | Death |
|---|---|---|---|
| **Classic** | Pistol-start per episode/chapter as authored; no ID24 weapons outside Legacy of Rust; no NG+ carry-back | Maps as authored. No director, no elites, Hell Escalates off | Vanilla: restart map pistol-start (or load) |
| **Continuous** | Full carryover between chapters minus the transition toll (§6); NG+ adds Incinerator/Calamity Blade carry-back **[decided]** | Director active: elites, counter-composition, era pools; **Hell Escalates ON by default [decided]** | Restart map with chapter-entry loadout **[assumed]** |
| **Power Fantasy** | Continuous carryover, toll waived or token **[assumed]** | Director composes *bigger*, not smarter: denser fodder, more named elites as trophy fights | Cheap respawn; the mode is a victory lap, not a test **[assumed]** |
| **Arcade (permadeath lives)** | Continuous carryover + toll, but the run is finite | Director as Continuous; score/trophy tracking per chapter | **Lives pool for the whole run**: death spends a life and restarts the chapter; out of lives ends the run (permadeath). Extra lives from score/soulsphere-class pickups **[assumed]** |

Mode is a *ruleset over the same definitions*, not four engines: Classic is
`VANILLA_STRICT` definitions with the director off; Continuous turns the
director and toll on; Power Fantasy and Arcade retune the same knobs
(toll, director budget, death cost) in opposite directions. **[assumed
design]** Anything that needs a code fork per mode is a design smell — it
should be a definition field or a director parameter (see
[04](04-mechanics-and-specials.md) and [08](08-engine-and-d5-glossary.md)).

## 8. Sources

- DoomWiki — Item: <https://doomwiki.org/w/index.php?title=Item&stableid=101072>
- DoomWiki — Backpack: <https://doomwiki.org/wiki/Backpack>
- DoomWiki — Ammo (via search extract):
  <https://doomwiki.org/w/index.php?title=Ammo&diff=559526&oldid=24912>
- DoomWiki — ID24: <https://doomwiki.org/wiki/ID24>
- DoomWiki — Incinerator: <https://doomwiki.org/wiki/Incinerator>
- DoomWiki — Calamity blade: <https://doomwiki.org/wiki/Calamity_blade>
- DoomWiki — Fuel can: <https://doomwiki.org/wiki/Fuel_can> ·
  Fuel tank: <https://doomwiki.org/wiki/Fuel_tank>
- Skulltag weapons table: <https://www.skulltag.com/doom/weapons/>
- Classic weapon-damage FAQ: <https://www.doom2.net/single/weaponfaq.html>
- Glenn's design record: `enemy-redesign-id24-roster-2026-12-14.md`
  (decisions of 14 Dec 2026: Hell Escalates ON in Continuous, NG+ weapon
  carry-back).

*Previous: [02 Monsters](02-monsters.md). Next:
[04 Mechanics & Specials](04-mechanics-and-specials.md) — pain, infighting,
and the specials these items trigger.*
