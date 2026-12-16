# 02 — Monsters

*UltraDooM Encyclopedia. Clean-room documentation only: behavioural and
numerical facts about the classic games, plus Glenn's UltraDooM design layer.
No source listings, no decompiled material, no asset rips.*

**Siblings:** [INDEX](INDEX.md) ·
[01 Timeline & Maps](01-timeline-and-maps.md) ·
[03 Weapons & Items](03-weapons-and-items.md) ·
[04 Mechanics & Specials](04-mechanics-and-specials.md) ·
[05 ID24 / Boom / MBF21](05-id24-boom-mbf21.md) ·
[06 Level Design, Seams & Operations](06-level-design-seams-operations.md) ·
[07 Audio & Music](07-audio-and-music.md) ·
[08 Engine & D5 Glossary](08-engine-and-d5-glossary.md)

**Evidence labels used throughout:** **[verified]** = checked against
DoomWiki or the cited reference for this chapter; **[assumed]** = widely
documented value or UltraDooM design intent not re-verified here, treat as a
spec to confirm against the engine's definition registry before relying on it;
**[decided]** = Glenn's call, recorded 14 Dec 2026.

---

## 1. How to read the tables

- **Thing #** is the editor number a mapper places. It is *not* the internal
  type index, and for ID24 things it is stored signed in the map lump (see §3).
- **Speed** is given as the definition's speed field (map units per chase
  step) and, where verified, the resulting ground speed in map units/second.
  The two don't scale linearly across monsters because chase-state frame
  durations differ — a speed-8 zombieman and a speed-8 imp do not move at the
  same units/second. **[verified]**
- **Pain chance** is the nominal interrupt probability per damaging hit,
  expressed as `n/256`. Doom's pseudorandom table skews the true odds
  slightly. **[verified]** Pain is the real control stat: it is why the
  chaingun and chainsaw "stunlock" demons and why almost nothing stunlocks an
  arch-vile. See [04](04-mechanics-and-specials.md) for pain-state mechanics.
- **Damage** ranges are per projectile / per pellet / per melee swing unless
  stated. Monster hitscan rolls lower dice than the player's equivalent
  weapon (3–15 vs 5–15) — see [03](03-weapons-and-items.md).
- **First appearance** is the earliest map in the original campaigns on any
  skill, with skill-dependent cases noted. It describes the IWADs, not what
  the engine permits: Doom II monsters placed in a Doom I map are filtered by
  game version in vanilla, a rule UltraDooM's era pools (§8) reimplement as
  design rather than as a hard filter. **[assumed]**

## 2. The vanilla roster — Doom I + Doom II

### 2.1 Doom (1993) / The Ultimate Doom

| Monster | Thing # | HP | Speed field (≈ u/s) | Pain | Attacks (damage) | Drops | First appearance |
|---|---|---|---|---|---|---|---|
| Zombieman (former human) | 3004 | 20 | 8 (≈70) | 200/256 | Hitscan rifle 3–15 | Clip (5 bullets) | E1M1 Hangar |
| Shotgun guy (former human sergeant) | 9 | 30 | 8 (≈93) | 170/256 | Hitscan shotgun, 3 pellets × 3–15 | Shotgun (4 shells) | E1M1 on UV/NM; E1M3 on lower skills |
| Imp | 3001 | 60 | 8 (≈93) | 200/256 | Fireball 3–24; claw 3–24 | — | E1M1 Hangar |
| Demon ("pinky") | 3002 | 150 | 10 (≈175) | 180/256 | Bite 4–40 | — | E1M3 Toxin Refinery |
| Spectre | 58 | 150 | 10 (≈175) | 180/256 | Bite 4–40; permanently partially invisible (fuzz effect) | — | E1M3 on UV/NM; E1M9 on lower skills |
| Lost soul | 3006 | 100 | 8 (≈47; ≈700 charging) | 256/256 | Charge/ram 3–24; flies | — | E2M1 on lower skills; E2M2 on HMP+ |
| Cacodemon | 3005 | 400 | 8 (≈93) | 128/256 | Ball lightning 5–40; bite 10–60; flies | — | E2M1 on HMP+; E2M3 on lower skills |
| Baron of Hell | 3003 | 1000 | 8 (≈93) | 50/256 | Green fireball 8–64; claw 10–80 | — | E1M8 Phobos Anomaly (boss pair) |
| Cyberdemon | 16 | 4000 | 16 (≈187) | 20/256 | Rocket volleys (3), 20–160 direct + up to 128 splash | — | E2M8 Tower of Babel (boss) |
| Spiderdemon (Spider Mastermind) | 7 | 3000 | 12 (≈140) | 40/256 | Super chaingun hitscan, 3 pellets × 3–15 per burst step | — | E3M8 Dis (boss) |

**[verified]** — HP, damage, pain, speeds and first appearances cross-checked
against DoomWiki's Monster article and per-monster data boxes, and the
Skulltag enemy table (which states its stats are the PC engine constants
verified via DoomWiki). Thing numbers cross-checked against DoomWiki's
thing-types listing where shown there; the remainder are **[assumed]** pending
the registry audit in [08](08-engine-and-d5-glossary.md).

Notes that matter to the engine, not just the player:

- **Only former humans drop anything.** Every other vanilla monster drops
  nothing; ammo economy in a demon-only room is whatever the mapper placed.
  Dropped clips/weapons carry half the placed pickup's ammo (5 bullets,
  4 shells in a dropped shotgun). **[verified in part; drop amounts assumed]**
- **Lost souls** are the pain-chance ceiling (256/256 — every hit
  interrupts) and, from Doom 1.4 onward, neither respawn on Nightmare! nor
  count toward kill percentage. **[verified]** Any UltraDooM kill-% or
  director accounting must special-case them and anything that spawns them.
- **Spectre** is not a separate AI: it is the demon definition plus the
  partial-invisibility (fuzz) flag. The engine can apply that flag to any
  thing; vanilla only does so for the spectre and the player's blur artifact.
  **[verified]** This is the ancestor of the stealth-variant idea in §5.
- **Baron vs Hell Knight** (§2.2) share attacks and pain chance; the Knight
  is exactly half the HP. Palette/translation and sound pitch carry the
  distinction — the template for elite tinting in §6.

### 2.2 Doom II (1994) additions

| Monster | Thing # | HP | Speed field (≈ u/s) | Pain | Attacks (damage) | Drops | First appearance |
|---|---|---|---|---|---|---|---|
| Heavy weapon dude (chaingunner) | 65 | 70 | 8 (≈93) | 170/256 | Chaingun hitscan 3–15/round, sustained bursts | Chaingun (10 bullets) | MAP03 The Gantlet (skill-dependent; MAP04 on some skills) |
| Hell Knight | 69 | 500 | 8 (≈93) | 50/256 | Fireball 8–64; claw 10–80 (as Baron) | — | MAP05 The Waste Tunnels on UV/NM; MAP06 on lower skills |
| Revenant | 66 | 300 | 10 (≈175) | 100/256 | Missile 10–80, sometimes homing; punch 6–60 | — | MAP06 The Crusher |
| Mancubus | 67 | 600 | 8 (≈70) | 80/256 | Paired fireballs 8–64, wide spread pattern | — | MAP07 Dead Simple |
| Arachnotron | 68 | 500 | 12 (≈140) | 128/256 | Rapid plasma 5–40 | — | MAP07 Dead Simple |
| Pain elemental | 71 | 400 | 8 (≈93) | 128/256 | Spits lost souls (charge 3–24 each); death burst tries to release 3 more; flies | — | MAP08 Tricks and Traps |
| Arch-vile | 64 | 700 | 15 (≈263) | 10/256 | Flame attack 20 direct + 0–70 blast, line-of-sight timed; **resurrects dead monsters** | — | MAP11 Circle of Death |
| Wolfenstein SS | 84 | 50 | 8 (≈93) | 170/256 | Machine-gun hitscan 3–15, bursts | Clip (5 bullets) | MAP31 Wolfenstein (secret) |
| Commander Keen | 72 | 100 | 0 (hanging) | 256/256 **[assumed]** | None — a shootable effigy, not a combatant | — | MAP32 Grosse (secret) |
| Icon of Sin (final boss / "boss brain") | 88 | 250 (exposed brain) | 0 | 255/256 **[assumed]** | None directly; a separate shooter thing (89) launches spawn cubes at spawn spots (87) | — | MAP30 Icon of Sin |

**[verified]** as §2.1, except where marked. Design notes:

- **Pain elemental** is a summoner with a hard global cap: it stops spitting
  once 21 lost souls exist in the level, and its death burst obeys the same
  cap. **[verified]** UltraDooM's Summoner graft (§6) inherits the
  capped-spawn rule as a principle.
- **Arch-vile** is the fastest ground monster in Doom II (≈1.5× cyberdemon
  speed; on `-fast`/Nightmare! demons and spectres become fastest instead),
  has the lowest pain chance in the game, and its resurrection cannot raise
  lost souls, pain elementals, arch-viles themselves, or anything whose
  corpse was crushed/gibbed out of a resurrectable state. **[verified in
  part; resurrection exclusions assumed]** It is a priority-target lesson
  built into one definition: speed + near-uninterruptibility + undoing the
  player's kills.
- **Revenant missiles** home only sometimes (a tracer flag rolled per
  missile); the punch out-damages the missile's average at point blank.
  **[assumed]**
- **Keen and the Icon** are in the table because the engine must implement
  them, not because they fight: both exist to fire boss-death specials (§4).

## 3. The ID24 / Legacy of Rust six

Legacy of Rust (2024), the ID24 showcase episode in *Doom + Doom II*, added
the first official monsters since Doom II. ID24 is a superset of MBF21 (see
[05](05-id24-boom-mbf21.md)); its new things occupy editor numbers
**36864–36917**, stored in maps as the signed equivalents −28672…−28619.
The monster block is 36864–36871; decorations, obstacles, lights, sounds,
fuel ammo (36914–36915) and the two new weapons (36916–36917, see
[03](03-weapons-and-items.md)) fill the rest of the range. **[verified]**

> **Correction (16 Dec 2026):** the Legacy of Rust build in `id1.wad`
> places the ID24 monsters at **legacy editor numbers 3007–3014**, not at
> the ID24 spec numbers **36864–36917** (monster block 36864–36871)
> **[verified]**. A loader that only recognises the spec numbers will
> silently drop every Legacy monster; UltraDooM must alias both ranges.
> The per-monster mapping inside 3007–3014 is **[assumed]** sequential
> until checked against the census — verify before hardcoding it.

| Monster | Thing # (signed) | HP | Behaviour | UltraDooM role |
|---|---|---|---|---|
| Ghoul | 36864 (−28672) | 50 | Flies; fast projectiles 3–24. Based on an early lost-soul design — a lost soul that shoots back. | Aerial skirmisher |
| Banshee | 36865 (−28671) | 100 | Explodes on death **or on contact with the player**. Based on an unused "Blob"-like enemy. | Area-denial / suicide rusher |
| Mindweaver | 36866 (−28670) | 500 | Super chaingun; early arachnotron design, functions as a weaker spiderdemon. | Suppression artillery / gunner |
| Shocktrooper | 36867 (−28669) | 100 | Player-sprite-based; fires a plasma gun at a fast rate. | Gunner (chaingunner's plasma cousin) |
| Vassago | 36868 (−28668) | 1000 | Large winged demon; fireballs keep burning for a few seconds after impact. | Mobile boss-lite, zone control |
| Tyrant | 36869 (−28667) | 1000 | Smaller cyberdemon: green wires, no horns, organic leg. Fits in normal rooms. | Boss |
| Tyrant (Boss 1) | 36870 (−28666) | 1000 **[assumed = Tyrant]** | Boss-death-special variant (see §4). | Boss |
| Tyrant (Boss 2) | 36871 (−28665) | 1000 **[assumed = Tyrant]** | Second boss-death-special variant. | Boss |

**[verified]** — names, HP, thing numbers and behaviour summaries from
DoomWiki's ID24 and Legacy of Rust articles. Speed/pain/damage dice beyond
the ghoul's 3–24 are **[assumed]** here: UltraDooM treats the ID24 definitions
as data to be authored in the registry and audited against ID24 behaviour,
not as numbers this chapter invents. First appearances are within Legacy of
Rust's two episodes (*The Vulcan Abyss*, *Counterfeit Eden*); per-monster
first maps are **not verified** in this chapter and are deliberately not
guessed.

Why these six matter beyond their stats: they plug the vanilla roster's
holes. Vanilla has no flying shooter below cacodemon tier (ghoul), no
contact-explosion rusher (banshee), no plasma hitscan-pressure gunner
(shocktrooper), no mid-tier hitscan suppressor between chaingunner and
spiderdemon (mindweaver), and no boss that fits through a normal door
(tyrant). The director (§8) composes with roles, so each new definition
expands the composition space, not just the bestiary.

**Hell Escalates [decided]:** in Continuous mode the director may draw
ghouls, banshees and shocktroopers into late-campaign (Plutonia/TNT)
reinforcement pools — Hell learned new tricks by the end of the war. ON by
default in Continuous; off by default in Classic. Canonical in Legacy of
Rust regardless. Era pools are detailed in §8 and
[01](01-timeline-and-maps.md).

## 4. Bosses and boss-death specials

Vanilla boss fights are definitions plus a hard-coded death hook. When the
last monster of a boss type dies on the relevant map, a special fires.
UltraDooM must reproduce these exactly in Classic (they are load-bearing for
the original maps) and generalise them for director/named-elite finales.

| Map | Boss | On last death |
|---|---|---|
| E1M8 Phobos Anomaly | Pair of Barons of Hell ("Bruiser Brothers") | All sectors tagged **666** lower (the walls around the arena drop) |
| E2M8 Tower of Babel | Cyberdemon | Level ends (episode finale) |
| E3M8 Dis | Spiderdemon | Level ends |
| E4M8 Unto the Cruel | Spiderdemon **[assumed]** | Level ends **[assumed]** |
| E4M6 Against Thee Wickedly | Cyberdemon | Tag-666 grate (four columns) opens fast, exposing the exit switch |
| MAP07 Dead Simple (Doom II family) | Mancubi, then arachnotrons | Last mancubus: tag-**666** floors lower. Last arachnotron: tag-**667** floors raise |
| MAP32 Grosse | 4× Commander Keen | Tag-666 doors open, revealing the exit switch |
| MAP30 Icon of Sin (and TNT/Plutonia MAP30) | Icon of Sin | Brain death ends the level/game; TNT's MAP30 can be finished without killing it |

**[verified]** — DoomWiki Boss article, except E4M8 as marked.

The **Icon of Sin** deserves its own paragraph because it is three things
wearing one name: the shootable brain (88, 250 HP, hidden behind the wall
texture), the cube shooter (89) that periodically launches spawn cubes, and
the spawn spots (87) where cubes land and become monsters. In vanilla Doom II
the brain is damaged practically only by rocket splash through the opening —
the intended kill is a timing/positioning puzzle, not a DPS race.
**[verified in part]** UltraDooM note: any director logic that counts
"monsters remaining" must not count cube-spawned monsters as a finite pool,
and kill-% accounting around the Icon needs an explicit rule (see
[04](04-mechanics-and-specials.md)).

**Generalisation [assumed design]:** ID24 already generalises the hook —
UMAPINFO `bossaction`/`bossactionednum` let a map fire a line special when
all monsters of a named/numbered type die (see [05](05-id24-boom-mbf21.md)),
and the Tyrant Boss 1/Boss 2 thing numbers exist precisely so two separate
boss-death triggers can be told apart. UltraDooM's named elites (§6) use the
same mechanism: a finale is a definition with a boss-death hook, not a
scripted exception.

## 5. Friendly and stealth variants

Two variant axes exist in the wider classic-Doom ecosystem. Neither is
vanilla Doom I/II behaviour; both are cheap in a definition-registry engine
and both are traps if implemented carelessly.

- **Friendly monsters (MBF).** MBF adds a thing flag (bit 7, `0x0080`) marking
  a monster friendly: it targets other monsters instead of the player.
  **[verified — DoomWiki Thing article]** UltraDooM use **[assumed]**: co-op
  helpers, Sovereign-chapter guardians that fight *for* the node, and
  director "civil war" set-pieces. Cautions: friendly monsters must not count
  toward kill % the same way, must not be resurrectable into hostility by an
  arch-vile without a rule, and infighting target selection needs a faction
  field in the definition rather than a boolean hack.
- **Stealth / shadow variants.** Vanilla's only stealth is the spectre's
  fuzz flag (§2.1), which the engine can apply to any thing. **[verified]**
  The fuller "stealth monster" — invisible except while in pain or attacking
  — is a ZDoom-family actor flag, not Boom/MBF21/ID24. **[verified — ZDoom
  wiki]** UltraDooM position **[assumed]**: implement the fuzz/shadow flag as
  a definition property (ID24-native, spectre-compatible); treat
  attack-reveal stealth as an optional graft (§6) only if it reads clearly on
  a phone screen in the dark — readability is the gate, not fidelity to any
  port. PlayStation Doom's nightmare spectre (faster, tougher shadow demon)
  is the historical precedent for a stat-changed shadow variant.
  **[assumed]**

## 6. Elite grafts (director redesign)

**Principle [decided]: redesign = data, not code.** Every enemy is a
definition in the registry — HP, speed, radius, state machine, attacks,
pain/death behaviour, palette translation, director cost, role tags. Vanilla,
ID24, elite and Sovereign monsters register through the same API.
`VANILLA_STRICT` uses only the original definitions, untouched.

An **elite** is a definition variant generated from a base monster:

- **Stat promotion:** +50–100% HP, faster move/attack, palette-translated
  tint (ID24 translation support, see [05](05-id24-boom-mbf21.md)), larger
  director cost. **[decided design; exact multipliers assumed]**
- **One behaviour graft per elite**, readable at a glance:

| Graft | Behaviour | Counterplay it teaches |
|---|---|---|
| **Frenzied** | Pain chance near zero; charges | Stop trying to stunlock; use burst, splash, or terrain |
| **Volatile** | Banshee-style death explosion | Kill at range; don't chainsaw it; bait it into its own pack |
| **Summoner** | Periodic lost-soul/ghoul spawn, capped (pain-elemental rule, §2.2) | Priority target; cap means ignoring it is costly, not infinite |
| **Bulwark** | Frontal damage reduction | Flank it; BFG tracers and splash bypass the facing check **[assumed]** |
| **Sniper** | Projectile speed/accuracy up, slower fire rate | Strafe timing changes; cover breaks its long wind-up |

- **Named elites [decided]: everywhere** — Master Level branches *and* every
  chapter finale. Fixed definitions with intermission-name drops (the
  recorded example: "The Warden of Nessus" — not to be confused with the
  Sovereign Warden, §7). Trophy kills tracked in chapter select.
  **[decided 14 Dec 2026]**

Graft legibility rule **[assumed]**: tint + silhouette cue + sound cue must
identify the graft before it fires. An elite the player can't read is just a
HP sponge with a surprise, which is the failure mode this system exists to
avoid. Audio cues belong in [07](07-audio-and-music.md).

## 7. The Sovereign roster (prototype)

Sovereign Nodes' genealogy defects, given demon form. Same registry, same
director; in Sovereign chapters the genealogy state spends the budget.
**[decided: additions kept, 14 Dec 2026]** All stats below are
**[assumed/prototype]** — behaviour sketches are the design, numbers are to
be authored and playtested, not quoted from anywhere.

| Defect | Enemy | Behaviour sketch | Role |
|---|---|---|---|
| Missing birth record | **Graver** | Digs/spawns from ground anchors; melee rusher | Rusher |
| Missing death record | **Obituary Wailer** | Sonic wail = area denial; banshee-adjacent | Area-denial |
| Date contradiction | **Contract Breacher** | Elite grafts rotate; two timelines, two attack patterns | Skirmisher / elite chassis |
| Duplicate person | **Twin Shade** | Splits into two weaker copies on death — "merge" them by killing both | Skirmisher / summoner-adjacent |
| Unproven link | **Chainbreaker** | Charges along straight lines, breaks formations; kill it to "prove" the link | Rusher |
| Missing source | **Hollow Archivist** | Mindweaver-class suppressor guarding record pickups | Gunner / artillery |
| Sealed living node | **Warden** | **Non-hostile guardian; cannot be killed, must be routed around** | Area-denial (non-killable) |
| Still-in-trust parcel | **Trustbound** | Vassago-class zone controller anchored to its parcel sector; won't leave it | Artillery / area-denial |

The **Warden** is the load-bearing design: living people are sealed and
consent-gated in the nodes, so their guardian is not a kill target. The game
teaches the rule mechanically — no weapon, graft, barrel chain or director
event may make a Warden killable, and kill-%/director accounting must exclude
it explicitly rather than by accident. **[decided design]** It is also the
one roster entry where "friendly/stealth variant" thinking (§5) inverts: the
Warden is hostile to *passage*, not to the player.

Chapter pools **[decided design]**: E1–E4/SIGIL draw the Doom I roster only
(the director respects the era); Doom II onward the full Doom II roster;
Plutonia/TNT + Hell Escalates add ghoul/banshee/shocktrooper; Legacy of Rust
the full ID24 roster canonically; Sovereign chapters the Sovereign roster
plus elites, with the Doom roster as "legacy demons" where the fiction wants
them. Campaign order lives in [01](01-timeline-and-maps.md).

## 8. Role taxonomy and director counter-composition

Every definition carries role tags so the director composes fights, not
piles: **`fodder, rusher, skirmisher, gunner, artillery, tank, summoner,
area-denial, boss`**. **[decided]**

| Role | Job in a fight | Vanilla exemplars | ID24 / Sovereign exemplars |
|---|---|---|---|
| Fodder | Chip damage, ammo/health pacing, infight fuel | Zombieman, imp | Ghoul (light end) |
| Rusher | Close distance, deny kiting, punish rocket use up close | Demon, spectre, lost soul | Banshee, Graver, Chainbreaker |
| Skirmisher | Mobile mid-range pressure, flank angles | Imp, revenant, cacodemon | Ghoul, Twin Shade |
| Gunner | Hitscan/plasma lanes the player must break | Shotgun guy, chaingunner | Shocktrooper, Hollow Archivist |
| Artillery | Slow heavy projectiles that reshape movement | Mancubus, arachnotron, baron | Mindweaver, Trustbound |
| Tank | HP wall that anchors a formation | Baron, mancubus, arachnotron | Vassago |
| Summoner | Grows the fight if ignored | Pain elemental, arch-vile (resurrection) | Summoner-graft elites |
| Area-denial | Makes ground unsafe | Arch-vile flame, mancubus spread | Banshee, Obituary Wailer, Warden, Trustbound |
| Boss | Finale definition with a death hook (§4) | Cyberdemon, spiderdemon, Icon | Tyrant, named elites |

**Counter-composition [decided design]:** the director reads the player's
arsenal and answers it — cell hoarders meet cacodemon/ghoul swarms (many
mid-HP fliers that waste plasma overkill and BFG tracers), rocket stockpiles
meet close rushers (splash becomes self-harm), BFG campers meet spread
formations and Bulwarks (no single tracer fan clears the room). Rules that
keep this honest **[assumed]**:

1. Counter-composition *biases* the pool; it never hard-counters. A player
   who saved cells for the finale still gets to spend them.
2. Era pools (§7) are a hard filter; counter-composition operates inside
   them. Hell Escalates widens the pool, it does not break the era rule
   anywhere else.
3. Director cost, not headcount, is the budget: an elite (§6) costs its
   promoted definition's cost, a summoner costs its cap's worth of spawns,
   and a Warden costs area, not HP.
4. Classic mode: no director composition, no elites, no Hell Escalates —
   the maps as authored. Mode definitions are in
   [03](03-weapons-and-items.md) §7 and [04](04-mechanics-and-specials.md).

## 9. Sources

- DoomWiki — Monster: <https://doomwiki.org/wiki/Monster>
- DoomWiki — ID24: <https://doomwiki.org/wiki/ID24>
- DoomWiki — Boss: <https://doomwiki.org/wiki/Boss>
- DoomWiki — Legacy of Rust (via search extract):
  <https://doomwiki.org/w/index.php?title=Legacy_of_Rust&stableid=470736>
- DoomWiki — Thing (MBF friendly flag):
  <https://doomwiki.org/w/index.php?title=Thing&oldid=477158&mobileaction=toggle_view_mobile>
- DoomWiki — Partial invisibility effect:
  <https://doomwiki.org/w/index.php?title=Partial_invisibility_effect&mobileaction=toggle_view_mobile>
- Skulltag enemy table (stats stated as PC engine constants via DoomWiki):
  <https://www.skulltag.com/doom/enemies/>
- ZDoom Wiki — Actor flags (STEALTH):
  <https://zdoom.org/w/index.php?title=Actor_flags&oldid=15487>
- Glenn's design record: `enemy-redesign-id24-roster-2026-12-14.md`
  (decisions of 14 Dec 2026: Hell Escalates ON in Continuous, named elites
  everywhere, Sovereign additions kept).

*Next: [03 Weapons & Items](03-weapons-and-items.md) — what all of the above
is shot with, and what it drops.*
