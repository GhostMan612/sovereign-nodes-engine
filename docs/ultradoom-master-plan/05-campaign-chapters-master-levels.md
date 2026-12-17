# 05 — Campaign Chapters, Hidden Master Levels, Modes, Director & Toll

**UltraDooM Master Plan · the unified campaign**
**Date:** 15 Dec 2026 · **Status:** blueprint consolidating locked decisions.
Chapter order, Master placement, modes, and roster defaults are Glenn's
locks (13–14 Dec 2026); tuning numbers are proposals until playtested.

**Sources read for this blueprint**

- `~/workspace/your_files/pure-kotlin-doom-engine-spec-2026-12-13.md`
  Amendments 4–5
- `~/workspace/your_files/doom-campaign-chapter-order-research-2026-12-13.md`
- `~/workspace/your_files/master-levels-hidden-placement-2026-12-14.md`
  (LOCKED 14 Dec 2026 00:12 CST)
- `~/workspace/your_files/enemy-redesign-id24-roster-2026-12-14.md`
- `~/memory/topics/doom-engine.md` (M4/M10–M12 build record)

The campaign definition is **data** (UMAPINFO-shaped, doc 04 §3): chapters,
branches, carryover, and director tables are authored definitions the
engine interprets. That is why order swaps, branch overlays, and mode
switches cost configuration, not code — and why id's map lumps are never
edited.

---

## 1. Chapter order — story order, locked

Glenn's lock (13 Dec 23:53 CST): DoomWiki narrative order, with SIGIL,
No Rest for the Living, and Legacy of Rust where they officially or
unofficially belong. The one real fight in the research — Final Doom —
resolves **Plutonia → TNT** (manuals' story order: Plutonia's refounded
UAC and Gatekeeper, then TNT at least a year later under government
supervision on Io), even though difficulty order runs the other way. A
difficulty-order swap remains available as a setting because order is
data; story order is the default and the canon of this campaign.

| # | Chapter | Maps | Placement basis |
|---|---|---|---|
| 1 | **E1 Knee-Deep in the Dead** | 9 | Spine (1993) |
| 2 | **E2 The Shores of Hell** | 9 | Spine |
| 3 | **E3 Inferno** | 9 | Spine |
| 4 | **E4 Thy Flesh Consumed** | 9 | The Ultimate Doom (1995); ends discovering Hell invaded Earth |
| 5 | **SIGIL** (E5) | 9 | Romero's Episode 5, story-placed between E4 and Doom II; unofficial at birth (2019), officially distributed since Bethesda's 2020 curated add-on and the 2024 *Doom + Doom II* release |
| 6 | **SIGIL II** (E6) | 9 | Sequel to SIGIL (2023) |
| 7 | **Doom II: Hell on Earth** | 32 | Spine (1994); super shotgun, full roster incl. Arch-vile / Icon of Sin |
| 8 | **No Rest for the Living** | 9 | Nerve Software (2010); developer-stated placement immediately after Doom II, on Earth after Hell's forces seem vanquished |
| 9 | **The Plutonia Experiment** | 32 | Final Doom, story order first (see above) |
| 10 | **TNT: Evilution** | 32 | Final Doom, story order second; Io, Jupiter's moon |
| 11 | **Legacy of Rust** | 16 | id/Nightdive/MachineGames (8 Aug 2024), ID24-native; The Vulcan Abyss + Counterfeit Eden; chronology ca. 2050s, after Final Doom, before Doom 64 |

**Totals:** 175 campaign maps (secret levels included in counts) + 21
hidden Master Levels (§3) = **196 playable maps** in one continuous war.
Without Legacy the count is 159 + 21 = 180, matching the original research
arithmetic. Doom 64 is Glenn's wishlist sibling project (different engine,
controller problem) and Doom 3 is out — the campaign points at Doom 64's
door and stops there, honestly.

Per-chapter design notes:

- **E1–E4 / SIGIL I–II (54 maps):** Doom I roster era. Director pools
  respect the era (§5); no Master branches host here — Master Levels are
  Doom II-roster maps and hiding one in E1 would break the early weapon/
  monster economy. SIGIL's Baphomet-glitch framing is the narrative hinge
  that keeps Doomguy in Hell for two more episodes before Earth.
- **Doom II (32):** the Earth war, then Hell. Hosts 16 of 21 Master
  branches — the hunt begins here, roughly one branch every 3–5 maps.
- **NRFTL (9):** Earth again, tighter. Hosts the Express Elevator / Bad
  Dream nested pair.
- **Plutonia (32):** hardest authored content in the campaign, arriving
  *before* TNT by story lock. This is precisely why the director and toll
  exist: a Continuous player reaches Plutonia armed, and the campaign
  answers with budget, not by flattening the maps. Hosts Black Tower late.
- **TNT (32):** Io. Hosts Jim Flynn's Titan pair — Saturn's moon answering
  Jupiter's; intermission text notes the UAC's other moon bases fell too.
- **Legacy of Rust (16):** finale, ID24 canonical — six new enemies
  (Ghoul, Banshee, Shocktrooper, Mindweaver, Vassago, Tyrant), flamethrower
  and Calamity Blade. **No Master branches hosted here**; Rust stays clean
  (Glenn may overrule; the machinery doesn't care).

Chapter-select and completion tracking treat chapters and branches
separately: finishing the story and finding 21/21 branches are different
trophies, and the UI says so.

## 2. Modes — Classic / Continuous / Power Fantasy

Confirmed by Glenn (Amendment 5). The player picks their war; switching
modes switches director configuration and roster tables, not engines.

| | **Classic** | **Continuous** (intended campaign) | **Power Fantasy** |
|---|---|---|---|
| Chapter start | Pistol-start each chapter | Full carryover, transition toll at boundaries | Carryover everything |
| Director | Off | **On** (intensity slider: Off/Light/Standard/Brutal) | Off |
| Hell Escalates | Off | **ON by default** (locked 14 Dec) | n/a |
| Feel | The 1993 way; maps as authored | One long war that pushes back | The BFG parade, on purpose |

Within a chapter, all modes keep classic map-to-map carryover. The modes
differ only at chapter boundaries and in whether Hell answers your arsenal.

**New Game+ (locked):** flamethrower and Calamity Blade carry *back* to E1
on NG+. Fuel economy and the blade-as-melee-slot-upgrade are part of
carryover design from the start, not bolted on when Rust ships.

**Named elites (locked):** every chapter finale and every Master branch
carries a named elite — fixed definition, intermission name-drop
("The Warden of Nessus" is the shape), trophy kill tracked in chapter
select. Elites are registry variants (doc 04 §3): +50–100% HP, faster
move/attack, palette-translated tint readable at a glance, one behavior
graft each — *Frenzied* (pain chance near zero, charges), *Volatile*
(death explosion), *Summoner* (capped Lost Soul/Ghoul spawns), *Bulwark*
(frontal damage reduction; flank it), *Sniper* (projectile speed/accuracy
up, fire rate down).

## 3. The 21 Master Levels — hidden, scattered, never a chapter

Master Levels for Doom II (26 Dec 1995): 20 WADs, 21 levels (TEETH.WAD
holds a secret level), by John Anderson (Dr. Sleep), Jim Flynn, Christen
Klie, Sverre André Kvernmo (Cranium), Tom Mustaine, and Tim Willits.
DoomWiki's chronology explicitly excludes them — no story placement
exists. So placement is a design choice, and Glenn's design is locked:

**Ground rules (locked 14 Dec 2026)**

1. **Secret branches, not a chapter.** Each Master Level hangs off a host
   campaign map via a secret exit overlaid as campaign data inside an
   existing secret area. id's map lumps are never edited. Exiting a branch
   returns to the next campaign map.
2. **Hosts start in Doom II** and run Doom II → NRFTL → Plutonia → TNT,
   roughly one branch every 3–5 maps: frequent enough to hunt, rare enough
   to feel secret.
3. **Theme first, difficulty second, author series kept together** — Dr.
   Sleep's Dante cantos stay in sequence through Doom II's Hell maps.
4. **Rewards pay, skipping never punishes:** ammo/health caches and early
   weapon access on return; director budget accounts for detour gains.
5. **Undiscovered ≠ locked forever:** a missed branch unlocks in chapter
   select after its host chapter completes, marked undiscovered until
   found in campaign; then replayable standalone. 21/21 is the hunter's
   trophy.
6. **Signalling:** a subtle Master Levels sigil marker in the host secret
   teaches hunters what to look for without a tutorial.

### Placement table (campaign order, locked)

**Doom II — the Earth war**

| # | Master Level | Author | Host | Why here |
|---|---|---|---|---|
| 1 | Attack | Tim Willits | MAP02 Underhalls | Small techbase raid; gentle first secret, teaches branches exist |
| 2 | The Combine | Christen Klie | MAP04 The Focus | Industrial machinery matches the Focus' plant rooms |
| 3 | The Catwalk | Christen Klie | MAP06 The Crusher | Catwalks over crushers — the host is about platforms and presses |
| 4 | The Fistula | Christen Klie | MAP08 Tricks and Traps | Tiny, nasty puzzle-box; short detour in the tricks chapter |
| 5 | Subterra | Tom Mustaine | MAP09 The Pit | Underground theme under the Pit's depths |
| 6 | Subspace | Tom Mustaine | MAP11 Circle of Death | Dimensional-weird map where Hell starts leaking into Earth |
| 7 | Canyon | Tim Willits | MAP13 Downtown | Outdoor canyon off the city maps; fresh air between streets |
| 8 | The Garrison | Christen Klie | MAP14 The Inmost Dens | Fortress assault; mid-war military target |
| 9 | Paradox | Tom Mustaine | MAP17 Tenements | Reality-bending map in the collapsing-city stretch |

**Doom II — Hell (Dr. Sleep's Dante sequence, in order)**

| # | Master Level | Author | Host | Why here |
|---|---|---|---|---|
| 10 | Virgil's Lead (Canto 3) | Dr. Sleep | MAP21 Nirvana | Virgil starts guiding Dante as Doomguy enters Hell proper |
| 11 | Minos' Judgement (Canto 4) | Dr. Sleep | MAP22 The Catacombs | Judgement among the dead |
| 12 | Nessus (Canto 5) | Dr. Sleep | MAP25 Bloodfalls | Nessus is the river of boiling blood; the host rhymes |
| 13 | Geryon (Canto 6) | Dr. Sleep | MAP26 The Abandoned Mines | Geryon ferries Dante down the cliff; mines are the descent |
| 14 | Vesperas (Canto 7) | Dr. Sleep | MAP27 Monster Condo | Evening prayers in the condo of monsters; last canto before endgame |
| 15 | Bloodsea Keep | Sverre Kvernmo | MAP29 The Living End | A keep on a sea of blood off the penultimate Hell map |
| 16 | Mephisto's Maosoleum | Sverre Kvernmo | MAP28 The Spirit World | Contains an Icon of Sin head — foreshadowing found *before* MAP30's real Icon (discovery order vs table order noted in the lock doc) |

**No Rest for the Living**

| # | Master Level | Author | Host | Why here |
|---|---|---|---|---|
| 17 | The Express Elevator to Hell | Sverre Kvernmo | Level 4 Hell Mountain | Elevator to Hell off Hell Mountain; the name does the work |
| 18 | Bad Dream | Sverre Kvernmo | *inside* Express Elevator | Original nested secret kept (TEETH.WAD MAP32): a secret inside a secret, tiny and brutal, exactly as shipped |

**Plutonia**

| # | Master Level | Author | Host | Why here |
|---|---|---|---|---|
| 19 | Black Tower | Sverre Kvernmo | MAP29 The Odyssey of Noises | Biggest, hardest Master Level in the hardest chapter, late; a black tower over the city of noises |

**TNT — the Titan pair comes home**

| # | Master Level | Author | Host | Why here |
|---|---|---|---|---|
| 20 | Titan Manor | Jim Flynn | MAP20 Central Processing | Huge puzzle manor as mid-TNT expedition; Flynn's architecture showcase |
| 21 | Trapped on Titan | Jim Flynn | MAP27 Mount Pain | Last hidden level, deep in TNT's Hell stretch; escaping Titan as the war nears its end |

**Difficulty-curve check:** early branches (Attack/Combine/Catwalk) are
survivable with the early Doom II arsenal; Black Tower and Bad Dream are
endgame-grade and placed accordingly. Director intensity applies inside
branches in Continuous mode. Smaller branches may alternatively embed as
hidden areas reached by portal from the host — same branch machinery,
shorter detour (Amendment 5 option, per-map choice).

**Sovereign reuse:** this branch machinery is exactly how Sovereign Nodes
side-missions hang off campaign maps later — genealogy detours as secret
branches. Same system, second war.

## 4. Transition toll — Hell takes its cut between fronts

Glenn's framing: carryover is cool, but walking into Plutonia with a capped
BFG flattens it. Redesigning early levels was rejected (breaks
authenticity, second project). The answer is two halves — toll at the
border, director inside the map (§5).

**Toll rules (Continuous only; percentages are tuning proposals, not
locks):**

- Weapons always carry across chapters. Backpack stays.
- At chapter boundaries, heavy ammo scales down — cells/rockets to roughly
  **25–40%** of carried stock; shells/bullets scale gentler or not at all.
- Health/armor reset toward **100/0** at boundaries.
- Within a chapter: full classic carryover, map to map, no toll.
- Narrative framing in intermission text: the trip between fronts costs
  you. The toll is diegetic, not a difficulty tax with a UI apology.
- Branch detours (§3) pay caches on return *after* any toll accounting, so
  hunting secrets is a real way to rebuild stock between fronts.
- NG+ flamethrower/Calamity Blade are exempt from weapon stripping (there
  is none) but their fuel/ammo tolls like other heavy stock — proposed,
  to be tuned by feel.

Classic mode has no toll because it has no carryover to toll. Power
Fantasy has carryover and explicitly no toll. The toll exists only where
the fiction says the war is continuous and the road is long.

## 5. The director — built-in, profile-gated, deterministic

The spawn director is **engine-core**, not a plugin (Amendment 5):
profile-gated (`VANILLA_STRICT` off — provably inert, verified M3;
campaign/Sovereign on), same budget/anchor/determinism machinery serving
Doom campaign balance now and Sovereign genealogy spawning later.
Switching modes switches configuration and roster tables, not engines.

### Budget math

```
Player Power Score = Σ weapon weights + ammo value + health/armor
                   + backpack + difficulty factor + chapter index
Map baseline       = authored monster HP/count by difficulty
Director budget    = max(0, player power − map baseline) × intensity
```

Computed at map start and on major pickups. A pistol-start player generates
~zero budget — the map plays as authored, which is also why Classic needs
no director. A BFG + 600 cells walking into an early map generates real
budget, and Hell spends it. Intensity slider (Off/Light/Standard/Brutal)
scales the spend; Light is the proposed default feel, Brutal is for Glenn.

### How budget gets spent

- **Reinforcement waves** triggered by progress — keys taken, kill %,
  area entered — never raw timers. Pressure follows the player's pace.
- **Anchor points:** existing monster positions, monster closets,
  out-of-sight sectors near the player. Teleport fog + sound: classic Doom
  language. Never on key/trigger-critical spots, never blocking exits,
  hard cap per map.
- **Tier upgrades:** some authored monsters spawn as elites (§2) instead
  of adding bodies — promotion over pile-up.
- **Counter-composition:** the director reads the arsenal and spends
  against your strongest answer, gently. Hoarding cells → Cacodemon/Lost
  Soul (later Ghoul) swarms that eat BFG shots inefficiently. Rocket
  stockpile → close-quarters pinkies. BFG camping → spread formations and
  Bulwarks. Role tags on every definition (`fodder, rusher, skirmisher,
  gunner, artillery, tank, summoner, area-denial, boss`) let it compose
  fights, not piles.
- **Sustainability:** director kills occasionally drop ammo/health.
  Fighting the extra war feeds the war; ignoring it starves you.
  Risk/reward, not pure punishment.

### Chapter-appropriate pools + Hell Escalates

- E1–E4 / SIGIL: Doom I roster only — the director respects the era.
- Doom II onward: full Doom II roster.
- Plutonia/TNT with **Hell Escalates ON (Continuous default, locked)**:
  Ghoul/Banshee/Shocktrooper join reinforcement pools — Hell learned new
  tricks by the end of the war. (Full ID24 roster stays canonical in
  Legacy of Rust: Ghoul 50 HP flying skirmisher, Banshee 100 suicide
  rusher, Shocktrooper 100 plasma gunner, Mindweaver 500 suppression,
  Vassago 1000 zone control, Tyrant 1000 room-sized Cyberdemon.)
- Sovereign chapters: Sovereign roster + elites; Doom roster as "legacy
  demons" where the fiction wants them.

### Hard rules (never break, any intensity)

1. **Never softlock:** no spawns in exit rooms after the exit trigger, no
   key-guardian replacements, budget caps scale with map size.
2. **Determinism is non-negotiable:** seed from campaign run + map; every
   director decision recorded in demo/save; replay exact. A director that
   can't replay is a bug, not a feature.
3. **Strict stays strict:** director code present but inert under
   `VANILLA_STRICT`, proven by anchor hash (doc 04 §3/§5), not by promise.
4. **Performance bounded:** wave sizes and live monster counts capped;
   M3 measured 0.16 ms/tic at 120 things headless — device numbers owed,
   not assumed.

### The Sovereign connection

The campaign director is the prototype of the Sovereign Nodes director:
same budget math, anchors, and determinism contract, but budget spent from
genealogy state — missing birth record → Graver wave; missing death →
Obituary Wailer; date contradiction → Contract Breacher elite; duplicate
person → Twin Shade; unproven link → Chainbreaker; missing source →
Hollow Archivist; sealed living node → **Warden, non-hostile and
non-killable, routed around — consent as game mechanic**; still-in-trust
parcel → Trustbound anchored to its sector. Roster kept by Glenn's lock
(14 Dec); M10 already proves gap→demon spawning, sealed concordance
ingestion, and the Warden consent aura headless. Building the director for
Plutonia balance builds it for Sovereign Nodes. One system, two wars.

## 6. Build state & proof gates for the campaign layer

**Verified (headless, PR #11 draft; device/playtest legs owed):**

- M4: campaign advance + carryover/toll/branch overlay/NG+ machinery,
  SNSV saves bit-exact; Freedoom E1M1→E1M2 Continuous verified.
- M0: campaign + 21-branch definitions present as data from the scaffold.
- M3/M11: director prototype inert under strict, wave+elite graft in
  Continuous replay-identical; director wired with trophy screen.
- M12 Lane A: campaign smoke across 11 chapters, regression wall,
  clean-room audit — PASS WITH CARRIED PARTIALS.

**Owed, in order:**

1. Glenn playtest on device (Moto G) — toll percentages, director
   intensity defaults, and branch signalling are feel decisions; telemetry
   stays local-only (deaths, time, ammo at exit per map) to tune budget
   curves against real runs.
2. Real-WAD campaign run in `personal` flavor (Glenn's WADs, never repo)
   vs Freedoom `public` flavor — same definitions, different content.
3. D5 corpus 8/8 before any "byte-for-byte" claim attaches to the campaign
   (doc 04 §5–§8; currently **0/8**, ladder 6977).
4. License/CI decisions before merge or distribution (Glenn's calls).

**Open questions this blueprint does not decide:** toll percentages and
intensity default (playtest); portal-embed vs secret-exit per small branch
(per-map authoring); Legacy hosting Master branches (currently no, Glenn
may overrule); difficulty-order setting prominence in UI.

*Previous: doc 04 — engine, ID24 clean-room, and the D5 proof this campaign
stands on.*
