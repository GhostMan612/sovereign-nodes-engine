# 01 — Timeline and Maps: The UltraDooM Campaign Canon

> **Scope.** This chapter is the map-and-story spine of Glenn's **UltraDooM**:
> a pure-Kotlin, clean-room Doom engine (the Sovereign Nodes Engine) shipping
> as a personal, baked-in campaign — no bring-your-own-WAD picker, no import
> flow. It records *which* maps exist, in *what* story order, *who* made them,
> *how official* each chapter is, where the secret levels hang, what each
> chapter's world looks and feels like, and how the whole war groups into
> operations for play sessions. Monsters live in [02-monsters.md](02-monsters.md),
> arsenal in [03-weapons-and-items.md](03-weapons-and-items.md), engine
> behaviour in [04-mechanics-and-specials.md](04-mechanics-and-specials.md) and
> [05-id24-boom-mbf21.md](05-id24-boom-mbf21.md), seam/operation design in
> [06-level-design-seams-operations.md](06-level-design-seams-operations.md),
> music in [07-audio-and-music.md](07-audio-and-music.md), terminology in
> [08-engine-and-d5-glossary.md](08-engine-and-d5-glossary.md), and the
> clean-room source rules in [09-sources-and-clean-room.md](09-sources-and-clean-room.md).
> Back to [INDEX.md](INDEX.md).
>
> **Clean-room note.** Everything here is documentation-level fact — titles,
> dates, authorship, story placement, map names — drawn from DoomWiki prose
> and tables and the project research files cited inline. No source code, no
> WAD data, no level geometry. See [09-sources-and-clean-room.md](09-sources-and-clean-room.md).

**Claim labels used throughout:** **verified** = stated by a cited source;
**assumed** = project design choice or inference, Glenn's to overrule;
**undocumented** = no authoritative source settles it (story dates are the
usual case — id Software never published a precise in-universe calendar).

---

## 1. The locked campaign order

Glenn's locked story order (master plan, Dec 2026) is:

```
E1 → E2 → E3 → E4 → SIGIL (E5) → SIGIL II (E6) → Doom II
   → No Rest for the Living → Plutonia → TNT → Legacy of Rust
```

with the **21 Master Levels as hidden secret branches**, not a chapter, and
**Doom 64 as a wishlist sibling** (separate engine lineage), **Doom 3 out**
entirely. This order is *story* order, not release order and not difficulty
order — the two places those disagree (Final Doom's internal order, SIGIL's
late arrival) are explained in §2.

| # | Chapter | Maps (incl. secrets) | World / theme in one line |
|---|---|---:|---|
| 1 | E1 Knee-Deep in the Dead | 9 | Phobos techbase, first blood |
| 2 | E2 The Shores of Hell | 9 | Deimos: techbase rotting into Hell |
| 3 | E3 Inferno | 9 | Hell proper — marble, fire, flesh |
| 4 | E4 Thy Flesh Consumed | 9 | Hell again, hardest Doom I |
| 5 | SIGIL (E5) | 9 | Baphomet's trap; Romero's Hell |
| 6 | SIGIL II (E6) | 9 | Deeper trap, darker still |
| 7 | Doom II: Hell on Earth | 32 | Earth invasion: city → Hell |
| 8 | No Rest for the Living | 9 | Earth mop-up, tight Nerve maps |
| 9 | The Plutonia Experiment | 32 | Jungle-ruin Earth, slaughter density |
| 10 | TNT: Evilution | 32 | Io moon base, industrial/technical |
| 11 | Legacy of Rust (2 episodes) | 16 | Forge-Hell / counterfeit Eden, ID24 |
| — | Master Levels (secret branches) | 21 | No story home; hidden off host maps |
| | **Campaign total** | **175** | |
| | **Playable total with branches** | **196** | |

Arithmetic is proved in §5.

---

## 2. Canonical timeline: dates, authors, officialness

Release order and story order diverge because later authors kept writing
*into* the gaps of the 1993–96 spine. The table below is in **story order**
(the UltraDooM play order), with release facts alongside.

| Story # | Chapter | Released | Author(s) / studio | Officialness | Story placement basis |
|---|---|---|---|---|---|
| 1 | E1 Knee-Deep in the Dead | 10 Dec 1993 | id Software (Romero, Petersen, Hall et al.) | Official — *Doom* episode 1 (shareware) | Spine opener: Phobos anomaly |
| 2 | E2 The Shores of Hell | 10 Dec 1993 | id Software | Official — *Doom* episode 2 | Spine: Deimos has vanished into Hell |
| 3 | E3 Inferno | 10 Dec 1993 | id Software | Official — *Doom* episode 3 | Spine: through Hell to the Spiderdemon; ending reveals Earth invaded |
| 4 | E4 Thy Flesh Consumed | 30 Apr 1995 | id Software (incl. American McGee, Shawn Green, John Romero, Tim Willits) | Official — added by *The Ultimate Doom* re-release | Revenge episode between E3's ending and Doom II |
| 5 | SIGIL (E5) | 31 May 2019 (v1.0) | John Romero / Romero Games | **Born unofficial, adopted official**: first curated add-on for the Unity port (announced Dec 2019, shipped Jan 2020); included in *Doom + Doom II* 8 Aug 2024 as an official release | Romero's stated placement: Baphomet glitches the teleporter home after E4 |
| 6 | SIGIL II (E6) | 10 Dec 2023 | John Romero / Romero Games | Unofficial origin; distributed as official add-on in *Doom + Doom II* (2024) | Direct sequel to SIGIL |
| 7 | Doom II: Hell on Earth | 30 Sep 1994 (retail) | id Software | Official — second game | Spine: the Earth invasion E3's ending promised |
| 8 | No Rest for the Living | 26 May 2010 (Xbox Live Arcade) | Nerve Software (Arya Iwakura, Russell Meakim) | Official expansion (XBLA → BFG Edition → 2019/2024 re-releases) | Developer-stated: on Earth after Hell's forces seem vanquished — immediately after Doom II |
| 9 | The Plutonia Experiment | 17 Jun 1996 | Dario & Milo Casali (TeamTNT) | Official — half of *Final Doom* IWAD pair | Manual: UAC refounded after the invasion; gate experiments; the Gatekeeper |
| 10 | TNT: Evilution | 17/27 Jun 1996 (dates vary by source — **undocumented** to the day) | TeamTNT (many authors) | Official — other half of *Final Doom* | Manual: UAC under government supervision on Io, at least a year after Plutonia's UAC reformation |
| 11 | Legacy of Rust | 8 Aug 2024 | id Software + Nightdive Studios + MachineGames (lead: Xaser Acheron; mappers incl. Samuel Villarreal/Kaiser, Ethan Watson/GooberMan, Thomas Carter, Kevin Dunlop) | Official — newest canonical episode; first official episode since Doom II with new monsters and weapons | UAC facility ("Vassago's Rest" / New Eden) in a remote region of Hell, swallowed when the Ones Beneath awoke; chronology listings place it ca. 2050s, after Final Doom, before Doom 64 |
| — | Master Levels for Doom II | 26 Dec 1995 | Contracted authors: John Anderson (Dr. Sleep), Jim Flynn, Christen Klie, Sverre André Kvernmo (Cranium), Tom Mustaine, Tim Willits | Official product, **no timeline placement** — DoomWiki's chronology excludes them: levels have no story, incomplete stories, or presentation-only stories | None exists; UltraDooM placement is a design choice (§4.12) |
| — | Doom 64 (+ The Lost Levels, 2020) | 31 Mar 1997 | Midway Games under id supervision | Official, third mainline entry | Chronologically after everything above; **wishlist sibling** for UltraDooM, not in the campaign |
| — | Doom 3 | 2004 | id Software | Official, separate continuity | **Out** — not classic-engine, not in scope |

Sources for this table: DoomWiki articles for
[SIGIL](https://doomwiki.org/w/index.php?title=SIGIL&stableid=501384),
[SIGIL II](https://doomwiki.org/w/index.php?title=SIGIL_II&curid=50613&oldid=569359),
[No Rest for the Living](https://www.doomwiki.net/w/index.php?title=No_Rest_for_the_Living&oldid=506266),
[TNT: Evilution](https://www.doomwiki.net/w/index.php?title=TNT:_Evilution&oldid=570877),
[The Plutonia Experiment](https://doomwiki.org/w/index.php?title=The_Plutonia_Experiment&diff=prev&oldid=55591),
[Legacy of Rust](https://doomwiki.org/w/index.php?title=Legacy_of_Rust&oldid=507993),
and the chronological listing at
[User:Rezalon/Sandbox1](https://doomwiki.org/w/index.php?title=User:Rezalon/Sandbox1&diff=prev&oldid=582576);
project research `doom-campaign-chapter-order-research-2026-12-13.md`. All
**verified** except where labelled.

### 2.1 The two ordering fights, settled for UltraDooM

**SIGIL / SIGIL II before Doom II (verified placement, adopted canon).**
Romero wrote SIGIL as Episode 5 sitting between Thy Flesh Consumed and
Doom II: the teleporter home from E4 is sabotaged by Baphomet's sigil, and
Doomguy is dragged back through Hell. SIGIL II continues that trap as
Episode 6. Both were unofficial at birth; Bethesda/id adoption (Unity-port
add-on 2020, *Doom + Doom II* inclusion 2024) makes them canon-shaped, and
Glenn's lock treats them as E5/E6 chapters, not bonus content. Engine
consequence: SIGIL II triples the Spider Mastermind's health (3000 → 9000)
in its own WAD data — a per-chapter roster tweak the registry must support;
see [02-monsters.md](02-monsters.md).

**Plutonia before TNT (story order beats difficulty order).** The two
*Final Doom* IWADs never reference each other, and common play order is
TNT → Plutonia because Plutonia is far harder. But the manuals imply the
reverse: Plutonia's UAC is newly refounded after the Earth invasion, while
TNT's Io base operates under government supervision at least a year after
that reformation. DoomWiki's chronology notes Plutonia "makes more sense
narratively" before TNT. Glenn's lock follows the manuals:
**Plutonia → TNT**, accepting the difficulty dip in TNT as authored truth;
the campaign director/toll systems (see
[06-level-design-seams-operations.md](06-level-design-seams-operations.md))
carry the *felt* curve without editing maps. An earlier research draft
proposed difficulty order with a story-order toggle; the lock supersedes it
— story order is the campaign.

**Legacy of Rust last (verified latest).** Released 8 Aug 2024 with
*Doom + Doom II*, built on the ID24 standard (superset of MBF21 — see
[05-id24-boom-mbf21.md](05-id24-boom-mbf21.md)), with six new enemies and two
new weapons (flamethrower, Calamity Blade — see
[02-monsters.md](02-monsters.md) and [03-weapons-and-items.md](03-weapons-and-items.md)).
Chronology listings put it ca. 2050s, after Final Doom and before Doom 64,
which makes it both the story finale and the engine-feature finale: the
campaign literally ends on the newest standard.

**In-universe dates are soft (undocumented/assumed).** Chronology listings
date the Doom/Doom II spine ca. 2049 and TNT/Legacy ca. 2050s, leaning on
manuals and later-series codex flashbacks. id never published a precise
calendar for the classic episodes; UltraDooM intermissions should treat
years as flavour, not fact.

---

## 3. How to read the map tables

- **Slot** is the map's lump/episode address as shipped (E1M1…, MAP01…).
  Legacy of Rust is labelled E1Mx/E2Mx in-game but uses MAPxx lumps; both
  are given.
- **Secret** marks secret levels and the maps holding their secret exits.
  Secret levels count in every total — they are playable campaign maps,
  reached by branch, rejoining the main line (mechanics in
  [04-mechanics-and-specials.md](04-mechanics-and-specials.md)).
- Map *names* are documentation facts. No geometry, thing placement, or
  WAD data is reproduced anywhere in this encyclopedia.

---

## 4. The chapters, map by map

### 4.1 E1 — Knee-Deep in the Dead (9 maps)

**World/theme.** The UAC's Phobos base: clean grey techbase, nukage pools,
hangars and computer stations, possessed humans and imps as the first
contact. The most "military sci-fi" chapter in the war — Hell is present
only as wrongness at the edges, until E1M8's Phobos Anomaly drops the floor
out. **Verified** theme progression; the episode is Doom's shareware face
and its level-design grammar (keys, secrets, barrels) is taught here.

| Slot | Map | Notes |
|---|---|---|
| E1M1 | Hangar | The most famous opening room in FPS history |
| E1M2 | Nuclear Plant | |
| E1M3 | Toxin Refinery | **Secret exit** → E1M9 |
| E1M4 | Command Control | |
| E1M5 | Phobos Lab | |
| E1M6 | Central Processing | |
| E1M7 | Computer Station | |
| E1M8 | Phobos Anomaly | Episode finale: Barons of Hell |
| E1M9 | Military Base | **Secret level** (from E1M3); rejoins at E1M4 |

### 4.2 E2 — The Shores of Hell (9 maps)

**World/theme.** Deimos, which has vanished from orbit and reappeared
floating over Hell. Techbase architecture progressively corrupted — marble,
skin, and fire bleeding into the labs — and the roster deepens (Cacodemons,
Lost Souls, the Cyberdemon debut in E2M8's Tower of Babel). The chapter
where "base" stops being a safe word.

| Slot | Map | Notes |
|---|---|---|
| E2M1 | Deimos Anomaly | |
| E2M2 | Containment Area | |
| E2M3 | Refinery | |
| E2M4 | Deimos Lab | |
| E2M5 | Command Center | **Secret exit** → E2M9 |
| E2M6 | Halls of the Damned | |
| E2M7 | Spawning Vats | |
| E2M8 | Tower of Babel | Episode finale: Cyberdemon |
| E2M9 | Fortress of Mystery | **Secret level** (from E2M5); rejoins at E2M6 |

### 4.3 E3 — Inferno (9 maps)

**World/theme.** Hell itself, no UAC frame left: marble temples, lava
lakes, flesh walls, the Slough and the Unholy Cathedral. E3M8 Dis ends with
the Spider Mastermind — and the famous ending: Doomguy returns to Earth to
find it invaded (and Daisy dead). That ending is the hinge the whole
campaign swings on.

| Slot | Map | Notes |
|---|---|---|
| E3M1 | Hell Keep | |
| E3M2 | Slough of Despair | |
| E3M3 | Pandemonium | |
| E3M4 | House of Pain | |
| E3M5 | Unholy Cathedral | |
| E3M6 | Mt. Erebus | **Secret exit** → E3M9 |
| E3M7 | Limbo | |
| E3M8 | Dis | Episode finale: Spider Mastermind |
| E3M9 | Warrens | **Secret level** (from E3M6); a corrupted echo of E3M1; rejoins at E3M7 |

### 4.4 E4 — Thy Flesh Consumed (9 maps)

**World/theme.** Still Hell, but meaner: the 1995 episode is a difficulty
spike by design — tight ammo, early Barons, architecture like a wound.
Story-wise it is revenge: Doomguy, having seen Earth burning, goes back in
to make Hell pay before the Doom II campaign proper. (Placement between E3
and Doom II is **verified**; exact geography is **undocumented** — the
manual is poetry, not cartography.)

| Slot | Map | Notes |
|---|---|---|
| E4M1 | Hell Beneath | |
| E4M2 | Perfect Hatred | **Secret exit** → E4M9 |
| E4M3 | Sever the Wicked | |
| E4M4 | Unruly Evil | |
| E4M5 | They Will Repent | |
| E4M6 | Against Thee Wickedly | |
| E4M7 | And Hell Followed | |
| E4M8 | Unto the Cruel | Episode finale |
| E4M9 | Fear | **Secret level** (from E4M2); rejoins at E4M3 |

### 4.5 SIGIL — Episode 5 (9 maps)

**World/theme.** Romero's Hell, 26 years on: black marble, red sky, evil-eye
teleporters, and a deliberate E1-meets-E3 design language — compact,
puzzle-forward, stingy. Baphomet's sigil has hijacked the teleporter home;
every map is the trap tightening. Buckethead/James Paddock music options
are covered in [07-audio-and-music.md](07-audio-and-music.md). Map list
**verified** via DoomWiki SIGIL.

| Slot | Map | Notes |
|---|---|---|
| E5M1 | Baphomet's Demesne | |
| E5M2 | Sheol | |
| E5M3 | Cages of the Damned | |
| E5M4 | Paths of Wretchedness | |
| E5M5 | Abaddon's Void | |
| E5M6 | Unspeakable Persecution | **Secret exit** → E5M9 |
| E5M7 | Nightmare Underworld | |
| E5M8 | Halls of Perdition | Episode finale: Spider Mastermind + Cyberdemon |
| E5M9 | Realm of Iblis | **Secret level** (from E5M6); rejoins at E5M7 |

Note: SIGIL was billed as "18 maps" because each single-player level
contains a separate deathmatch arena; the campaign count is 9 (**verified**).

### 4.6 SIGIL II — Episode 6 (9 maps)

**World/theme.** The trap deepens: darker, denser, a Cyberdemon in every
level on Ultra-Violence (**verified**), and a Spider Mastermind with
tripled health (9000) as the chapter's signature tweak. Romero's second
return is the hardest Doom I-roster chapter in the campaign — the bridge
that makes Doom II's roster escalation feel earned.

| Slot | Map | Notes |
|---|---|---|
| E6M1 | Cursed Darkness | |
| E6M2 | Violent Hatred | |
| E6M3 | Twilight Desolation | **Secret exit** → E6M9 |
| E6M4 | Fragments of Sanity | |
| E6M5 | Wrathful Reckoning | |
| E6M6 | Vengeance Unleashed | |
| E6M7 | Descent Into Terror | |
| E6M8 | Abyss of Despair | Episode finale |
| E6M9 | Shattered Homecoming | **Secret level** (from E6M3); rejoins at E6M4 |

Map list **verified** via DoomWiki SIGIL II.

### 4.7 Doom II: Hell on Earth (32 maps)

**World/theme.** Earth invaded: starport, city streets, downtown, tenements
— then the descent through the Spirit World to the Icon of Sin. The roster
explodes (super shotgun; Revenants, Mancubi, Arch-viles, Pain Elementals,
Arachnotrons, Hell Knights — [02-monsters.md](02-monsters.md)) and the
architecture goes urban and vertical. Three sky bands mark the acts:
MAP01–11 (city), MAP12–20 (burning city), MAP21–30 (Hell), plus the two
Wolfenstein secret levels. Those bands are the natural operation breaks
(§6).

| Slot | Map | Notes |
|---|---|---|
| MAP01 | Entryway | |
| MAP02 | Underhalls | Master branch host: Attack |
| MAP03 | The Gantlet | |
| MAP04 | The Focus | Master branch host: The Combine |
| MAP05 | The Waste Tunnels | |
| MAP06 | The Crusher | Master branch host: The Catwalk |
| MAP07 | Dead Simple | Arachnotron/Mancubus arena; tag-666 specials |
| MAP08 | Tricks and Traps | Master branch host: The Fistula |
| MAP09 | The Pit | Master branch host: Subterra |
| MAP10 | Refueling Base | |
| MAP11 | Circle of Death | ('O' of Destruction!); Master branch host: Subspace |
| MAP12 | The Factory | |
| MAP13 | Downtown | Master branch host: Canyon |
| MAP14 | The Inmost Dens | Master branch host: The Garrison |
| MAP15 | Industrial Zone | **Secret exit** → MAP31 |
| MAP16 | Suburbs | |
| MAP17 | Tenements | Master branch host: Paradox |
| MAP18 | The Courtyard | |
| MAP19 | The Citadel | |
| MAP20 | Gotcha! | Cyberdemon vs Spider Mastermind infight set-piece |
| MAP21 | Nirvana | Master branch host: Virgil's Lead |
| MAP22 | The Catacombs | Master branch host: Minos' Judgement |
| MAP23 | Barrels o' Fun | |
| MAP24 | The Chasm | |
| MAP25 | Bloodfalls | Master branch host: Nessus |
| MAP26 | The Abandoned Mines | Master branch host: Geryon |
| MAP27 | Monster Condo | Master branch host: Vesperas |
| MAP28 | The Spirit World | Master branch host: Mephisto's Maosoleum |
| MAP29 | The Living End | Master branch host: Bloodsea Keep |
| MAP30 | Icon of Sin | Chapter finale: the Icon / Romero head |
| MAP31 | Wolfenstein | **Secret level** (from MAP15); **secret exit** → MAP32 |
| MAP32 | Grosse | **Super-secret level** (from MAP31); rejoins at MAP16 |

Master-branch hosts are the locked 14 Dec 2026 placement (§4.12); they are
campaign-data overlays, never edits to id's maps.

### 4.8 No Rest for the Living (9 maps)

**World/theme.** Nerve Software's 2010 episode is a homage to E1's
nine-map shape, played with Doom II's roster: an Earth base, pain labs, a
canyon, a hell-mountain — Earth still smouldering after the Icon's fall.
Tight, modern-classic design; the campaign's breather chapter between
Doom II and Plutonia's brutality. Slots are MAP01–09 in the original
release (LEVEL01–09 in some ports — **verified** variance; UltraDooM uses
its own campaign addressing regardless).

| Slot | Map | Notes |
|---|---|---|
| Level 1 | The Earth Base | |
| Level 2 | The Pain Labs | |
| Level 3 | Canyon of the Dead | |
| Level 4 | Hell Mountain | **Secret exit** → Level 9; Master branch host: Express Elevator to Hell |
| Level 5 | Vivisection | |
| Level 6 | Inferno of Blood | |
| Level 7 | Baron's Banquet | |
| Level 8 | Tomb of Malevolence | Chapter finale |
| Level 9 | March of the Demons | **Secret level** (from Level 4); rejoins at Level 5 |

Map list **verified** via DoomWiki No Rest for the Living.

### 4.9 The Plutonia Experiment (32 maps)

**World/theme.** The Casali brothers' jungle-ruin Earth: brown stone,
green water, Aztec temples and devil-hives, with slaughter-map density
years before the term existed. The hardest authored chapter in the
campaign — Arch-viles and Revenants as punctuation. Sky bands as in
Doom II: MAP01–11 Earth, MAP12–20 hellish, MAP21–30 devil-hive, MAP31/32
secret. Story: the refounded UAC's quantum-accelerator gates tear open;
Doomguy kills the Gatekeeper (MAP30).

| Slot | Map | Notes |
|---|---|---|
| MAP01 | Congo | |
| MAP02 | Well of Souls | |
| MAP03 | Aztec | |
| MAP04 | Caged | |
| MAP05 | Ghost Town | |
| MAP06 | Baron's Lair | |
| MAP07 | Caughtyard | |
| MAP08 | Realm | |
| MAP09 | Abattoire | |
| MAP10 | Onslaught | |
| MAP11 | Hunted | Arch-vile maze |
| MAP12 | Speed | |
| MAP13 | The Crypt | |
| MAP14 | Genesis | |
| MAP15 | The Twilight | **Secret exit** → MAP31 |
| MAP16 | The Omen | |
| MAP17 | Compound | |
| MAP18 | Neurosphere | |
| MAP19 | NME | |
| MAP20 | The Death Domain | |
| MAP21 | Slayer | |
| MAP22 | Impossible Mission | |
| MAP23 | Tombstone | |
| MAP24 | The Final Frontier | |
| MAP25 | The Temple of Darkness | |
| MAP26 | Bunker | |
| MAP27 | Anti-Christ | |
| MAP28 | The Sewers | |
| MAP29 | The Odyssey of Noises | Master branch host: Black Tower |
| MAP30 | The Gateway of Hell | Chapter finale: the Gatekeeper |
| MAP31 | Cyberden | **Secret level** (from MAP15); **secret exit** → MAP32 |
| MAP32 | Go 2 It | **Super-secret level** (from MAP31); rejoins at MAP16 |

### 4.10 TNT: Evilution (32 maps)

**World/theme.** TeamTNT's Io base: the most "real building" chapter —
labs, a prison, a mill, shipping and processing plants, a lunar mining
project — technical and industrial where Plutonia is natural. Sky bands:
MAP01–11 labs/base, MAP12–20 nighttime industrial, MAP21–30 hellish,
MAP31/32 secret. Story: gateway research on Jupiter's moon Io, overrun
via a demonic supply ship; the finale is another Icon-class gatekeeper
fight (Last Call). Note the shipped spelling **"Hanger"** (MAP05) — not a
typo in this chapter (**verified**).

| Slot | Map | Notes |
|---|---|---|
| MAP01 | System Control | |
| MAP02 | Human BBQ | |
| MAP03 | Power Control | |
| MAP04 | Wormhole | |
| MAP05 | Hanger | [sic] as shipped |
| MAP06 | Open Season | |
| MAP07 | Prison | |
| MAP08 | Metal | |
| MAP09 | Stronghold | |
| MAP10 | Redemption | |
| MAP11 | Storage Facility | |
| MAP12 | Crater | |
| MAP13 | Nukage Processing | |
| MAP14 | Steel Works | |
| MAP15 | Dead Zone | **Secret exit** → MAP31 |
| MAP16 | Deepest Reaches | |
| MAP17 | Processing Area | |
| MAP18 | The Mill | |
| MAP19 | Shipping/Respawning | |
| MAP20 | Central Processing | Master branch host: Titan Manor |
| MAP21 | Administration Center | |
| MAP22 | Habitat | |
| MAP23 | Lunar Mining Project | |
| MAP24 | Quarry | |
| MAP25 | Baron's Den | |
| MAP26 | Ballistyx | |
| MAP27 | Mount Pain | Master branch host: Trapped on Titan |
| MAP28 | Heck | |
| MAP29 | River Styx | |
| MAP30 | Last Call | Chapter finale |
| MAP31 | Pharaoh | **Secret level** (from MAP15); **secret exit** → MAP32 |
| MAP32 | Caribbean | **Super-secret level** (from MAP31); rejoins at MAP16 |

### 4.11 Legacy of Rust (16 maps, 2 episodes)

**World/theme.** The 2024 finale: a UAC facility built in a remote region
of Hell — "Vassago's Rest," rebranded New Eden — swallowed when the Ones
Beneath awoke. *The Vulcan Abyss* is forge-Hell: scar gates, sanguine
wastes, coiled cities, ash mills. *Counterfeit Eden* is the false paradise
that ate it: second comings, soul silos, a panopticon. New monsters and
weapons (flamethrower, Calamity Blade) make it the only chapter whose
roster the player has never seen — by design, the war ends somewhere new.
Each episode is 7 main maps + 1 secret = 8; in-game labels are E1Mx/E2Mx,
lumps are MAP01–16. A MAP99 test map exists in the data and is **not**
campaign content (**verified**; excluded from all counts).

*The Vulcan Abyss* (episode 1):

| Lump | In-game | Map | Author | Notes |
|---|---|---|---|---|
| MAP01 | E1M1 | Scar Gate | Samuel Villarreal (Kaiser) | |
| MAP02 | E1M2 | Sanguine Wastes | Xaser Acheron | **Secret exit** → MAP15 |
| MAP03 | E1M3 | Spirit Drains | Thomas Carter | |
| MAP04 | E1M4 | Descending Inferno | Kaiser | |
| MAP05 | E1M5 | Creeping Hate | Kaiser | |
| MAP06 | E1M6 | The Coiled City | Xaser Acheron | |
| MAP07 | E1M7 | Forfeited Salvation | Kaiser | Episode finale |
| MAP15 | E1M8 | Ash Mill | Xaser Acheron | **Secret level** (from MAP02); rejoins at MAP03 |

*Counterfeit Eden* (episode 2):

| Lump | In-game | Map | Author | Notes |
|---|---|---|---|---|
| MAP08 | E2M1 | Second Coming | Ethan Watson (GooberMan) & Xaser Acheron | |
| MAP09 | E2M2 | Falsehood | Kaiser | |
| MAP10 | E2M3 | Dis Union | GooberMan | **Secret exit** → MAP16 |
| MAP11 | E2M4 | Echoes of Pain | Kaiser | |
| MAP12 | E2M5 | The Rack | Kaiser | |
| MAP13 | E2M6 | Soul Silo | Kevin Dunlop | |
| MAP14 | E2M7 | Brink | Xaser Acheron | Campaign finale |
| MAP16 | E2M8 | Panopticon | Xaser Acheron | **Secret level** (from MAP10); rejoins at MAP11 |

Map list and authorship **verified** via DoomWiki Legacy of Rust. No Master
branches are hosted here — Rust stays clean (**assumed**/locked design,
Glenn may overrule).

### 4.12 Master Levels — 21 hidden secret branches (not a chapter)

**What they are (verified).** *Master Levels for Doom II* (26 Dec 1995):
20 WADs containing 21 levels (TEETH.WAD holds a nested secret level), by
six contracted authors. No story placement exists — a few carry joke
presentation stories (Cabal: you are a betrayed Cyberdemon — note Cabal
itself did not ship in the final set; Inferno: rescue your girlfriend
Beatrice) which proves they were never campaign chapters.

**UltraDooM placement (locked 14 Dec 2026, assumed-by-design).** All 21 are
secret branches hanging off host campaign maps via secret-exit overlays in
existing secret areas — id's maps are never edited. Hosts start in Doom II
(the Master Levels are Doom II-roster maps; hiding one in E1 would break
the early weapon/monster economy) and scatter Doom II → NRFTL → Plutonia →
TNT, roughly one branch every 3–5 maps. Theme first, difficulty second,
author series kept together (Dr. Sleep's Dante cantos run in sequence
through Doom II's Hell). Exiting a branch returns to the next campaign
map; undiscovered branches unlock in chapter select after their host
chapter, marked undiscovered. Branch completion pays in caches/early
weapon access; skipping never punishes.

| # | Master Level | Author | Host map (branch entrance) | Why here |
|---|---|---|---|---|
| 1 | Attack | Tim Willits | Doom II MAP02 Underhalls | Small techbase raid; gentle first secret, teaches branches exist |
| 2 | The Combine | Christen Klie | Doom II MAP04 The Focus | Industrial machinery matches the Focus' plant rooms |
| 3 | The Catwalk | Christen Klie | Doom II MAP06 The Crusher | Catwalks over crushers |
| 4 | The Fistula | Christen Klie | Doom II MAP08 Tricks and Traps | Tiny nasty puzzle-box; short detour |
| 5 | Subterra | Tom Mustaine | Doom II MAP09 The Pit | Underground under the Pit |
| 6 | Subspace | Tom Mustaine | Doom II MAP11 Circle of Death | Dimensional-weird off the map where Hell leaks in |
| 7 | Canyon | Tim Willits | Doom II MAP13 Downtown | Outdoor canyon off the city maps |
| 8 | The Garrison | Christen Klie | Doom II MAP14 The Inmost Dens | Fortress assault, mid-war |
| 9 | Paradox | Tom Mustaine | Doom II MAP17 Tenements | Reality-bending in the collapsing-city stretch |
| 10 | Virgil's Lead (Canto 3) | John Anderson (Dr. Sleep) | Doom II MAP21 Nirvana | Virgil starts guiding as Doomguy enters Hell |
| 11 | Minos' Judgement (Canto 4) | Dr. Sleep | Doom II MAP22 The Catacombs | Judgement among the dead |
| 12 | Nessus (Canto 5) | Dr. Sleep | Doom II MAP25 Bloodfalls | River of boiling blood rhymes with host |
| 13 | Geryon (Canto 6) | Dr. Sleep | Doom II MAP26 The Abandoned Mines | The descent |
| 14 | Vesperas (Canto 7) | Dr. Sleep | Doom II MAP27 Monster Condo | Evening prayers; last canto |
| 15 | Bloodsea Keep | Sverre André Kvernmo (Cranium) | Doom II MAP29 The Living End | Keep on a sea of blood, penultimate Hell map |
| 16 | Mephisto's Maosoleum | Sverre Kvernmo | Doom II MAP28 The Spirit World | Contains an Icon head — foreshadowing before MAP30 (hosted from MAP28 so it is found first) |
| 17 | The Express Elevator to Hell | Sverre Kvernmo | NRFTL Level 4 Hell Mountain | The name does the work |
| 18 | Bad Dream | Sverre Kvernmo | *inside* Express Elevator | Original nested secret (TEETH.WAD MAP32): a secret inside a secret |
| 19 | Black Tower | Sverre Kvernmo | Plutonia MAP29 The Odyssey of Noises | Biggest, hardest Master Level in the hardest chapter, late |
| 20 | Titan Manor | Jim Flynn | TNT MAP20 Central Processing | Huge puzzle manor; Flynn architecture showcase |
| 21 | Trapped on Titan | Jim Flynn | TNT MAP27 Mount Pain | Last hidden level, deep in TNT's Hell stretch |

Source: `master-levels-hidden-placement-2026-12-14.md` (locked); roster and
authors **verified** against DoomWiki. The Titan pair finally gets a story
home: TNT is Io (Jupiter), Titan is Saturn's moon — intermission copy can
note the UAC's other moon bases fell too (**assumed** flavour).

### 4.13 Secret levels at a glance

| Chapter | Secret level(s) | Entrance | Rejoins |
|---|---|---|---|
| E1 | E1M9 Military Base | E1M3 | E1M4 |
| E2 | E2M9 Fortress of Mystery | E2M5 | E2M6 |
| E3 | E3M9 Warrens | E3M6 | E3M7 |
| E4 | E4M9 Fear | E4M2 | E4M3 |
| SIGIL | E5M9 Realm of Iblis | E5M6 | E5M7 |
| SIGIL II | E6M9 Shattered Homecoming | E6M3 | E6M4 |
| Doom II | MAP31 Wolfenstein → MAP32 Grosse | MAP15 → MAP31 | MAP16 |
| NRFTL | Level 9 March of the Demons | Level 4 | Level 5 |
| Plutonia | MAP31 Cyberden → MAP32 Go 2 It | MAP15 → MAP31 | MAP16 |
| TNT | MAP31 Pharaoh → MAP32 Caribbean | MAP15 → MAP31 | MAP16 |
| Legacy: Vulcan Abyss | MAP15 Ash Mill | MAP02 | MAP03 |
| Legacy: Counterfeit Eden | MAP16 Panopticon | MAP10 | MAP11 |
| Master branches | 21 branches (§4.12) | Host-map secret areas | Next campaign map |

That is 15 authored secret levels inside the 175, plus 21 hidden branches
outside it. Secret-exit mechanics (linedef types, MAP31→32 chaining,
episode M9 routing) are specified in
[04-mechanics-and-specials.md](04-mechanics-and-specials.md).

---

## 5. Totals arithmetic

| Block | Calculation | Maps |
|---|---|---:|
| Doom I episodes E1–E4 | 4 × 9 | 36 |
| SIGIL + SIGIL II (E5–E6) | 2 × 9 | 18 |
| Doom II | 30 + 2 secret | 32 |
| No Rest for the Living | 8 + 1 secret | 9 |
| Plutonia | 30 + 2 secret | 32 |
| TNT | 30 + 2 secret | 32 |
| Legacy of Rust | 2 episodes × (7 + 1 secret) | 16 |
| **Campaign total** | 36 + 18 + 32 + 9 + 32 + 32 + 16 | **175** |
| Master Levels (branches) | 20 WADs, TEETH.WAD holds 2 | 21 |
| **Playable total** | 175 + 21 | **196** |

Cross-checks: the six 9-map episodes give 54; the three 32-map IWADs give
96; 54 + 96 = 150; + 9 (NRFTL) + 16 (Legacy) = 175. Secret levels inside
the 175 (§4.13): E1–E6 contribute 6, Doom II 2, NRFTL 1, Plutonia 2,
TNT 2, Legacy 2 = **15 authored secret levels**, of which 3 are
super-secret (the MAP32s). Main-line-only playthrough (no secrets, no branches) is
175 − 15 = 160 maps; 100% completion is 196/196 with branches tracked
separately (21/21 is the hunter's trophy).

Excluded from every count, deliberately: Legacy of Rust MAP99 test map;
SIGIL/SIGIL II deathmatch arenas; Doom 64 and The Lost Levels (wishlist
sibling); Doom 3 (out); any community WAD beyond SIGIL I/II.

---

## 6. Operations grouping — the ~30-operation war

A 175-map campaign needs session-sized joints. Two groupings are on the
table (design source: `ultradoom-megamap-stitching-2026-12-16.md`; seam
mechanics in [06-level-design-seams-operations.md](06-level-design-seams-operations.md)):

- **Shape A — 21 MegaMaps** (8–9 missions each): each Doom I episode is
  one MegaMap, each 32-map IWAD splits into four acts of eight, NRFTL is
  one, Legacy's episodes are one each. 45–75 minute runs, checkpoint at
  every mission seam.
- **Shape B — ~30 operations** (4–9 missions each): the same table with
  the 32-map chapters split finer, along their authored sky bands.
  25–45 minute runs, more chapter-select entries.

The seam machinery is identical either way; the choice is feel, made after
the E1M1→E1M2 prototype. The operation table below is Shape B worked out
in full — it lands at **27 operations**, because the natural breaks
(episode boundaries, sky bands, secret-exit placement) refuse to divide
more evenly without sawing episodes in half. Splitting the six 9-map
episodes too would give 33 operations of 4–5; that is the honest range of
"~30" (**assumed** design, Glenn's call).

| Op | Operation | Missions | Theme / natural break | Master branches inside |
|---|---|---|---|---|
| 1 | E1 Knee-Deep in the Dead | E1M1–E1M8 (+E1M9) | Phobos techbase; episode = operation | — |
| 2 | E2 Shores of Hell | E2M1–E2M8 (+E2M9) | Deimos corruption | — |
| 3 | E3 Inferno | E3M1–E3M8 (+E3M9) | Hell proper | — |
| 4 | E4 Thy Flesh Consumed | E4M1–E4M8 (+E4M9) | Revenge spike | — |
| 5 | SIGIL | E5M1–E5M8 (+E5M9) | Baphomet's trap | — |
| 6 | SIGIL II | E6M1–E6M8 (+E6M9) | Deeper trap | — |
| 7 | Doom II: Earthfall | MAP01–MAP06 | City invasion opens; super shotgun era | Attack, Combine, Catwalk |
| 8 | Doom II: Tricks | MAP07–MAP11 | Arena/trick maps; sky band 1 closes | Fistula, Subterra, Subspace |
| 9 | Doom II: Downtown | MAP12–MAP16 (+MAP31/32) | Burning city; secret-exit op | Canyon, Garrison |
| 10 | Doom II: Tenements | MAP17–MAP20 | Collapsing city; sky band 2 closes | Paradox |
| 11 | Doom II: Descent | MAP21–MAP25 | Hell proper; Dante cantos begin | Virgil's Lead, Minos, Nessus |
| 12 | Doom II: Icon | MAP26–MAP30 | Hell endgame; Icon of Sin finale | Geryon, Vesperas, Mephisto, Bloodsea |
| 13 | No Rest for the Living | L1–L8 (+L9) | Earth mop-up; breather chapter | Express Elevator, Bad Dream (nested) |
| 14 | Plutonia: Congo | MAP01–MAP06 | Jungle-ruin opens hard | — |
| 15 | Plutonia: Hunted | MAP07–MAP11 | Earth band closes; Arch-vile maze | — |
| 16 | Plutonia: Twilight | MAP12–MAP16 (+MAP31/32) | Hellish band; secret-exit op | — |
| 17 | Plutonia: Neurosphere | MAP17–MAP20 | Hellish band closes | — |
| 18 | Plutonia: Slayer | MAP21–MAP25 | Devil-hive band | — |
| 19 | Plutonia: Gatekeeper | MAP26–MAP30 | Endgame; Odyssey of Noises | Black Tower |
| 20 | TNT: Io Landing | MAP01–MAP06 | Labs band opens | — |
| 21 | TNT: Stronghold | MAP07–MAP11 | Base band closes | — |
| 22 | TNT: Dead Zone | MAP12–MAP16 (+MAP31/32) | Night industrial; secret-exit op | — |
| 23 | TNT: Central | MAP17–MAP20 | Night band closes; Flynn country | Titan Manor |
| 24 | TNT: Mount Pain | MAP21–MAP25 | Hellish band | — |
| 25 | TNT: Last Call | MAP26–MAP30 | Io hell endgame | Trapped on Titan |
| 26 | Legacy: Vulcan Abyss | MAP01–MAP07 (+MAP15) | Forge-Hell; ID24 roster debut | — (Rust stays clean) |
| 27 | Legacy: Counterfeit Eden | MAP08–MAP14 (+MAP16) | False paradise; campaign finale | — |

Design notes (**assumed**, from the MegaMap stitching design):

- **Breaks follow the authored joints**: episode boundaries for the 9-map
  chapters, sky-band boundaries (MAP11/20/30) for the 32-map IWADs, with
  the MAP15 secret exit always inside its operation so MAP31/32 branch
  and rejoin without crossing an operation seam.
- **Every operation's last mission is a named-elite/finale slot**;
  operations 12, 19, 25, 27 end on the war's four great gates (Icon,
  Gatekeeper, Last Call, Brink).
- **Master density is uneven on purpose**: Doom II operations carry 2–4
  branches each (the hunt era), NRFTL the nested pair, Plutonia/TNT one
  late trophy each, Doom I and Legacy clean — exactly the locked scatter,
  now visible per operation.
- **Difficulty**: authored curve rises E1 → Plutonia, dips in TNT (story
  order lock), peaks again on Legacy's new roster. Director budget, toll,
  and carryover rules carry the felt curve; maps are never edited to
  flatten them. Classic mode feels the authored curve raw.
- **Seams are virtual**: missions stay byte-exact as authored; the join is
  engine-generated connector theatre (blast door, elevator, airlock, Hell
  gate) overlaid as campaign data. Physical geometry merging is rejected
  as the primary tool — coordinate/index ceilings, namespace collisions,
  and D5 demo-sync evidence all argue against it. Full reasoning in
  [06-level-design-seams-operations.md](06-level-design-seams-operations.md);
  D5 terms in [08-engine-and-d5-glossary.md](08-engine-and-d5-glossary.md).

---

## 7. What is *not* in the campaign

| Title | Status | Why |
|---|---|---|
| Doom 64 (1997) + The Lost Levels (2020) | Wishlist sibling | Chronologically next after Legacy of Rust, but a different engine lineage (Midway, coloured lighting, new sprites); a sibling project, not a chapter |
| Doom 3 (2004) + Resurrection of Evil | Out | Separate continuity, non-classic engine; Glenn's lock excludes it |
| Doom (2016), Doom Eternal, The Dark Ages | Out | Modern series; story kin, engine strangers |
| Community megawads (other than SIGIL I/II) | Out | UltraDooM is the canonical war, baked in; no BYO, no picker |
| Master Levels as a chapter | Rejected | No story placement exists; hidden branches instead (§4.12) |

---

## 8. Sources

Documentation/behavioural sources only; no code, no WAD data. Full
clean-room rules in [09-sources-and-clean-room.md](09-sources-and-clean-room.md).

- DoomWiki — SIGIL: https://doomwiki.org/w/index.php?title=SIGIL&stableid=501384
- DoomWiki — SIGIL II: https://doomwiki.org/w/index.php?title=SIGIL_II&curid=50613&oldid=569359
- DoomWiki — No Rest for the Living: https://www.doomwiki.net/w/index.php?title=No_Rest_for_the_Living&oldid=506266
- DoomWiki — TNT: Evilution: https://www.doomwiki.net/w/index.php?title=TNT:_Evilution&oldid=570877
- DoomWiki — The Plutonia Experiment: https://doomwiki.org/w/index.php?title=The_Plutonia_Experiment&diff=prev&oldid=55591
- DoomWiki — Legacy of Rust: https://doomwiki.org/w/index.php?title=Legacy_of_Rust&oldid=507993
- DoomWiki — chronological listing: https://doomwiki.org/w/index.php?title=User:Rezalon/Sandbox1&diff=prev&oldid=582576
- Project research (local): `doom-campaign-chapter-order-research-2026-12-13.md`,
  `master-levels-hidden-placement-2026-12-14.md`,
  `ultradoom-megamap-stitching-2026-12-16.md`

Sibling chapters: [INDEX.md](INDEX.md) ·
[02-monsters.md](02-monsters.md) ·
[03-weapons-and-items.md](03-weapons-and-items.md) ·
[04-mechanics-and-specials.md](04-mechanics-and-specials.md) ·
[05-id24-boom-mbf21.md](05-id24-boom-mbf21.md) ·
[06-level-design-seams-operations.md](06-level-design-seams-operations.md) ·
[07-audio-and-music.md](07-audio-and-music.md) ·
[08-engine-and-d5-glossary.md](08-engine-and-d5-glossary.md) ·
[09-sources-and-clean-room.md](09-sources-and-clean-room.md)
