# UltraDooM — Level-Design Grammar Teardown

**Date:** 16 Dec 2026 · **Lane:** 2 (grammar) · **Status:** design teardown +
testable grammar rules. Personal, private, baked-in UltraDooM; no BYO/import.
**Clean-room Route B:** design grammar, patterns, and aggregate numbers only.
No copied layouts/geometry of official maps, no official assets, no per-map
invented statistics for maps not read as data.

**Thesis (Phoenix pushback, heard by Glenn):** do not redesign id's maps.
Redesign the connective tissue — seams, Operations, director waves, arsenal
economy — and write original levels in the same grammar. The faithful layer
(geometry, routes, placements, keys, switches, secrets, win conditions) is
untouched; everything UltraDooM adds is removable overlay / generated
connector / director casting. [verified — Operations v2 §1, encyclopedia
ch.06 §§1, 10–11, level-design plan §1]

**Locked inputs this doc builds on (not re-litigated):**

- **Director KEPT, engine-core** (Glenn, 16 Dec 01:29 CST). Any "director
  deferred to Sovereign Nodes" wording in Operations v2 / ch.06 body text is
  superseded by their correction banners. Authored anchors/presets are the
  director's inputs/defaults, not a replacement. [verified]
- **Death restarts the Operation + corpse-drop; keys never drop** (Glenn
  direction). Timer values, lives/Continue economy, respawn loadouts, and
  branch-death exception are proposals. [verified direction / assumed numbers]
- **~30 Operations, 196 maps once each** (175 campaign + 21 Master branches),
  hardest/finale last, bridge Operations at story turns. [verified as design]
- **HD/FHD widescreen default outside Classic/strict**; Classic/strict keeps
  320×200 golden reference. Display never changes playsim. [verified as design]
- **Master Levels = hidden secret branches**, peppered (secret-in-secret /
  built-on annex / nested / dual-door), skip-never-punishes. [verified as design]
- Era discipline, fixed monster HP/TTK (density + composition answer the
  arsenal, never sponge), pistol-start viability. [verified as design]

**Claim labels — used on every substantive claim:**

| Label | Meaning |
|---|---|
| `[verified]` | Stated in encyclopedia ch.01/ch.06 or the three 16 Dec plan docs read for this lane, with section cited. "Verified as design" = a recorded Glenn/project decision, not a fact about vanilla Doom. |
| `[assumed]` | Genre-practice inference or a proposed tuning number. Needs playtest/measurement before it is load-bearing. |
| `[pending-inventory]` | Would be settled by the official-map inventory/seam atlas (laptop, Glenn's WADs; numbers only cross). Not asserted here. |
| `[pending-census]` | Would be settled/proxied by `census/CENSUS-SUMMARY.md` (Freedoom aggregates). **That file did not exist at check time for this lane** (census dir empty), so no claim below is census-verified; Freedoom is in any case a proxy for ratios, never evidence about a specific official map. |

**Sources read:** `ultradoom-level-design-complete-plan-2026-12-16.md`,
`ultradoom-operations-hybrid-design-2026-12-16.md` (v1),
`ultradoom-operations-timeline-deathdrop-2026-12-16.md` (v2 + director
correction), encyclopedia `06-level-design-seams-operations.md`,
`01-timeline-and-maps.md`. Where v1/v2/ch.06 disagree (mode names, director
in Power Fantasy, lives), the disagreement is flagged as a Glenn call (§4),
not silently resolved.

---

## 1. Per-episode / per-game pattern teardown

### 1.0 The shared grammar underneath all of them

Seven sentences recur in every chapter; chapters differ in vocabulary
(theme, roster, density), not syntax. [verified as genre practice, ch.06 §3;
specific ratios assumed until metrics study]

1. **Key hunt:** coloured key gates same-colour door; locked door shown /
   colour telegraphed before the key; key at the end of a branch that
   teaches/tests; return trip recontextualised (shortcut, new monsters,
   changed light); loops beat backtracking. Key count = pacing dial:
   0-key sprint/arena, 1-key standard, 2–3-key expedition. [verified ch.06
   §3.1; minute bands in level plan §2 assumed]
2. **Secrets:** optional, telegraphed (misaligned texture, light difference,
   sound, automap hint, empty alcove), never required; reward = resources,
   early weapon, shortcut, or (UltraDooM) Master branch. [verified ch.06 §3.2]
3. **Traps:** take-the-thing, the room answers — closets, lowering walls,
   dropping floors, lights die, teleport ambush. Fair = survivable on first
   sight by movement, escape that is not a corner; unfair = hitscan
   crossfire in a phone booth. [verified ch.06 §3.3]
4. **Arenas:** combat bowl, controlled entries, LOS-breaking cover, height
   tiers, monster entry points (doors/teleports/rising floors), exit opened
   by the fight or fought toward; strafing loop always exists; size scales
   with projectile density. [verified ch.06 §3.4]
5. **Economy:** placed health/armour/ammo vs placed monster HP by skill;
   pistol-start viable; ammo types pace weapon rotation; health before =
   preparation, inside = risk route, after = relief; secrets pay, skipping
   never punishes. [verified ch.06 §3.5]
6. **Pacing:** pressure/release alternation — corridor fight → quiet key
   room → trap → arena → secret breather → exit; light/music/density ride
   one curve. [verified ch.06 §3.6]
7. **Space reading:** distinct height/light/texture/sky per area, landmarks,
   sightline previews of later space (window to exit, ledge over start).
   [verified ch.06 §3.7]

What is **not** known from the sources read, for every chapter below:
per-map key counts, mean backtrack distance/time, secret counts and secret
trigger-type mix, par/map-length distributions, ammo/health/armour totals
vs monster HP, armour cadence (green/blue spacing), arena-trigger mix
(closet vs teleport vs crusher vs rising floor shares). All such quantities
are `[pending-inventory]` (official atlas) with Freedoom ratios
`[pending-census]` as proxy only. The teardown therefore describes
*structure and direction of travel*, which the encyclopedia documents, and
refuses to fabricate the numbers.

### 1.1 Summary matrix

| Chapter | Structure [verified theme/shape] | Signature pressure | Economy direction | Secret-level joint |
|---|---|---|---|---|
| E1 techbase | 9 maps, teaching episode, hub/loop techbase | First contact: possessed humans, imps; barrels/keys/secrets taught | Generous teaching curve [assumed direction] | E1M3→E1M9, rejoin E1M4 |
| E2 Deimos | 9 maps, techbase rotting into Hell | Roster deepens: Cacodemon, Lost Soul, Cyberdemon debut finale | Tightening [assumed] | E2M5→E2M9, rejoin E2M6 |
| E3 Hell | 9 maps, Hell proper, no UAC frame | Marble/fire/flesh arenas, Spider Mastermind finale | Cell/endgame weight rises [assumed] | E3M6→E3M9 (echo of E3M1), rejoin E3M7 |
| E4 | 9 maps, Hell, difficulty spike by design | Early Barons, architecture "like a wound" | Tight ammo [verified ch.01 §4.4] | E4M2→E4M9, rejoin E4M3 |
| SIGIL I | 9 maps, Romero Hell, compact puzzle-forward | E1-meets-E3 language, evil-eye teleporters | Stingy [verified ch.01 §4.5] | E5M6→E5M9, rejoin E5M7 |
| SIGIL II | 9 maps, darker/denser trap | ≥1 Cyberdemon every UV map; Spider HP ×3 (9000) [verified] | Hardest Doom I-roster chapter [verified] | E6M3→E6M9, rejoin E6M4 |
| Doom II | 32 maps, 3 sky acts (01–11 city / 12–20 burning city / 21–30 Hell) | Roster explosion + super shotgun; arena/trick set-pieces | Full combined-arms budget [assumed] | MAP15→31→32, rejoin MAP16 |
| No Rest | 9 maps, E1 shape with Doom II roster | Tight modern-classic; breather chapter | Breather between Doom II and Plutonia [verified] | L4→L9, rejoin L5 |
| Plutonia | 32 maps, jungle ruins → hellish → devil-hive sky bands | Slaughter density avant la lettre; Arch-vile/Revenant punctuation | Hardest authored chapter [verified] | MAP15→31→32, rejoin MAP16 |
| TNT | 32 maps, Io "real building" industrial | Labs/prison/mill/processing; technical, larger-feeling [assumed size] | Difficulty dip after Plutonia (story order) [verified] | MAP15→31→32, rejoin MAP16 |
| Legacy of Rust | 16 maps, 2 episodes × (7+1 secret), ID24 | 6 new monsters, flamethrower + Calamity Blade; forge-Hell → counterfeit Eden | New-roster finale; no Master branches [verified/design] | MAP02→15, MAP10→16 |

Map counts, secret joints, sky bands, themes, finales: [verified ch.01
§§1, 4.1–4.13, 5]. Everything quantitative beneath that row: pending, §1.0.

### 1.2 E1 — Knee-Deep in the Dead (Phobos techbase)

- **Structure:** teaching hub-and-loop techbase; clean grey base, nukage,
  hangars/computer stations; Hell only as wrongness at the edges until the
  E1M8 anomaly finale (Barons). Keys/secrets/barrels grammar taught here.
  [verified ch.01 §4.1] Hub-vs-linear ratio per map: [pending-inventory].
- **Key loops:** the canonical form — door/colour shown before key, key
  branch teaches one new thing, loop/shortcut return. [verified as grammar
  ch.06 §3.1; that E1 is where it is taught, ch.01 §4.1] Backtrack distances:
  [pending-inventory].
- **Arena triggers:** closet/trap escalation starts here (closet of imps is
  ch.06's E1 example); barrel clusters as authored area-denial. [verified
  ch.06 §3.3 example] Trigger-type mix: [pending-inventory].
- **Secrets:** telegraph doctrine established (misalignment/light/sound);
  secret *level* joint early (E1M3) so exploration pays inside the first
  Operation. [verified ch.01 §4.13; doctrine ch.06 §3.2] Wall-hump vs
  shootable vs platform vs timed mix: [pending-inventory].
- **Pacing:** opener→rising middles→boss finale inside 8 mainline maps;
  the model Operation shape (level plan §5). [verified as design pattern]
  Map-length curve: [pending-inventory] (par times are atlas fields, ch.06 §4.1).
- **Economy:** weapon firsts Shotgun, then Chainsaw/Chaingun in E1, Rocket
  late E1 [verified as UltraDooM arsenal schedule, v2 §5 — treat as design
  schedule, not a per-map placement claim]. Generosity trend (teaching =
  generous) [assumed]; armour cadence [pending-inventory].

### 1.3 E2 — The Shores of Hell (Deimos corruption)

- **Structure:** same 9-map episode skeleton, theme gradient techbase→Hell
  (marble/skin/fire bleeding into labs); "base stops being a safe word."
  [verified ch.01 §4.2] Design lesson: *theme gradient inside one episode*
  is a pacing device independent of difficulty. [assumed as generalisation]
- **Key loops / arenas:** grammar unchanged, roster deepens (Cacodemon,
  Lost Soul; Cyberdemon debut as E2M8 Tower of Babel finale — boss pit as
  arena with one large tenant). [verified ch.01 §4.2, ch.06 §3.4]
- **Secrets:** joint moves later (E2M5) vs E1 (E1M3) — secret-level
  placement is itself a pacing dial across episodes. [verified joints
  ch.01 §4.13; dial reading assumed]
- **Pacing/economy:** mid-episode secret, boss finale; Plasma enters the
  schedule E2/SIGIL band. [verified v2 §5 schedule] Tightening generosity
  [assumed]; all ratios [pending-inventory].

### 1.4 E3 — Inferno (Hell proper)

- **Structure:** UAC frame removed — marble temples, lava, flesh; arena/
  set-piece weight rises as "building" readability falls, so landmarks must
  come from height/light/sky instead of room function. [verified theme
  ch.01 §4.3; readability inference assumed, cf. ch.06 §3.7]
- **Key loops:** expedition end of the dial is available here (multi-key
  Hell maps); which maps carry how many keys: [pending-inventory]. Do not
  assert a 3-key count for any named E3 map from these sources.
- **Arena triggers:** boss pit finale (Spider Mastermind, Dis); secret
  level Warrens is a corrupted echo of Hell Keep — *recontextualised return*
  at episode scale, the same move as a key-return shortcut writ large.
  [verified ch.01 §4.3; reading assumed]
- **Secrets/pacing/economy:** joint latest of the original trilogy (E3M6).
  [verified] Cell-weapon endgame weight [assumed from ammo-type pacing,
  ch.06 §3.5]; health/armour cadence [pending-inventory].

### 1.5 E4 — Thy Flesh Consumed (revenge spike)

- **Structure:** Hell again, 1995, difficulty spike by design; tight ammo,
  early Barons. [verified ch.01 §4.4] Lesson: same grammar, economy valve
  turned down + heavy roster moved earlier = new chapter feel without new
  mechanics. [assumed generalisation — and exactly the director's lever, §2.3]
- **Key loops/arenas/secrets:** joint early again (E4M2→Fear), so the
  spike episode rewards exploration immediately. [verified joint]
  Trigger/secret-type mix [pending-inventory].
- **Pacing:** spike must not be stacked — in Operation terms E4 missions
  alternate with bridge relief (Ops 5–6 split across the SIGIL turn).
  [verified as v2 grouping design]
- **Economy:** tight ammo is the documented dial. [verified] Whether health
  or armour tightens with it: [pending-inventory] — do not assume all three.

### 1.6 SIGIL I (E5) and SIGIL II (E6) — Romero's trap

- **Structure:** compact, puzzle-forward, stingy; black marble/red sky,
  evil-eye teleporters; deliberate E1-meets-E3 language. SIGIL II darker,
  denser, Cyberdemon in every UV map, Spider Mastermind HP tripled in its
  own data. [verified ch.01 §§4.5–4.6]
- **Key loops:** puzzle-forward implies key/switch order is the puzzle, not
  just the route [assumed]; teleporter-as-connector replaces corridor
  backtrack [assumed from evil-eye teleporter motif]. Backtrack distance
  is therefore a *graph* distance, not a walk distance — inventory must
  record both. [design requirement, §2.1 CT-09]
- **Arena triggers:** boss-class tenants used as recurring pressure, not
  only finales (SIGIL II). [verified density claim] Director analogue:
  elite/heavy slot can recur, capped — never as phone-booth crossfire.
  [design, §2.3 DW-06]
- **Secrets:** joints E5M6 / E6M3 — late in I, early in II. [verified]
  Doctrine mix [pending-inventory].
- **Pacing/economy:** stingy + compact = short maps, high decision density;
  hardest Doom I-roster chapter (II) bridges to Doom II roster escalation.
  [verified ch.01 §4.6] BFG enters schedule SIGIL/Doom II finale-grade.
  [verified v2 §5 schedule] Exact generosity [pending-inventory].
- **Anti-lesson:** SIGIL II's tripled Spider HP is chapter data to support,
  not a model to copy — UltraDooM director never inflates HP/TTK.
  [verified design rule, v1 §4 / v2 §1]

### 1.7 Doom II — city act, burning-city act, Hell act

- **Structure:** 32 maps, three sky bands MAP01–11 / 12–20 / 21–30 as
  authored act breaks; urban/vertical architecture; super shotgun + roster
  explosion (Chaingunner, Revenant, Mancubus, Arachnotron, Pain Elemental,
  Arch-vile, Hell Knight). [verified ch.01 §4.7, v2 §4 era pools]
- **Key loops:** city maps support hub-and-spoke reading (streets as hub,
  buildings as key branches) [assumed genre reading]; Hell act reverts to
  expedition/arena-chain. Per-map topology class: [pending-inventory] —
  the atlas/topology classifier (§5) must label hub vs linear vs
  arena-chain per map before any ratio is quoted.
- **Arena triggers:** the set-piece chapter — MAP07 Dead Simple is an
  authored arena with tag-666 boss-death specials; MAP20 Gotcha! is an
  infight set-piece (Cyberdemon vs Spider). [verified ch.01 §4.7]
  Lesson: *authored set-pieces keep identity*; director adds pressure
  around them, never replaces tenant/shape. [verified ch.06 §11.3]
  Crusher as named mechanic (MAP06 The Crusher) [verified name/theme];
  crusher/teleport/closet/rising-floor shares [pending-inventory].
- **Secrets:** double joint MAP15→31→32 (secret inside secret level) —
  precedent generalised by Master peppering. [verified ch.01 §4.13, v2 §3]
  Master-branch hosts concentrate here (14 of 21) because Doom II roster/
  economy can carry them. [verified ch.06 §10]
- **Pacing:** arena/trick stretch (07–11) closes act 1; secret-exit
  Operation mid-act-2; Icon finale. [verified grouping readings ch.01 §6]
  Combat/rest alternation period: [pending-inventory].
- **Economy:** SSG is the era marker (Op9); Arch-vile late Op9/10 in
  director pools. [verified v2 §§4–5] Ammo/health generosity vs E1–E6:
  [pending-inventory]; do not claim "Doom II is generous" as fact.

### 1.8 No Rest for the Living — the breather

- **Structure:** 9-map E1 shape played with Doom II roster; Earth base →
  canyon → hell mountain/tomb; tight modern-classic. [verified ch.01 §4.8]
- **Grammar lesson:** episode *shape* (8+secret, finale last) is portable
  across rosters; breather placement after a finale chapter is pacing at
  campaign scale. [assumed generalisation from verified placement]
- **Key/arena/secret:** joint L4→L9; Express Elevator (+ nested Bad Dream)
  hosted at L4 Hell Mountain. [verified] All mixes [pending-inventory].
- **Economy:** breather ≠ free — director budget/toll carry felt curve;
  authored curve stays. [verified design ch.01 §6, ch.06 §9.1]

### 1.9 Plutonia — slaughter density, trap grammar

- **Structure:** jungle ruins → hellish (12–20) → devil-hive (21–30);
  slaughter-map density before the term; hardest authored chapter;
  Arch-viles/Revenants as punctuation; Hunted (MAP11) is an Arch-vile maze.
  [verified ch.01 §4.9]
- **Key loops:** trap-density chapter — key grab *is* the ambush trigger
  more often than the reward [assumed from trap-density design v2 §4 band
  label]; return trips re-cast by resurrection pressure (Arch-vile) rather
  than new geometry. [verified escalation example ch.06 §3.3]
- **Arena triggers:** teleporting Revenants → Arch-vile resurrection is
  ch.06's documented escalation ladder E1→Doom II→Plutonia. [verified]
  Arena-chain vs hub ratio [pending-inventory].
- **Secrets:** MAP15→31 Cyberden→32 Go 2 It; secret levels here are
  prestige/brutal (Op17 short/brutal ending Go 2 It in v2). [verified]
  Skip-never-punishes must therefore be enforced by *overlay* design, since
  authored secret difficulty is high. [design, §2.1]
- **Pacing/economy:** density is the economy sink; Hell Escalates leaks
  Ghoul/Banshee/Shocktrooper here in non-Classic. [verified design v1 §4]
  Supply ratio targets are assumed playtest numbers (v2 §5), not Plutonia
  measurements. [pending-inventory for authored ratios]

### 1.10 TNT: Evilution — the real building

- **Structure:** Io base as workplace — labs, prison, mill, shipping/
  processing, lunar mining; sky bands labs/base → night industrial →
  hellish. Most "real building" chapter, technical where Plutonia is
  natural. [verified ch.01 §4.10]
- **Key loops:** functional-building reading (room purpose = landmark)
  supports longer expedition maps without losing the player [assumed];
  Wormhole (MAP04) is a virtual-seam-by-design fiction jump in v2 stitch
  codes. [verified v2 §2] Map-length claim ("TNT maps are long") is
  [pending-inventory] until par/area data exists — do not quote it as fact.
- **Arena triggers:** industrial crossfire band label in v2 (Ops 20–24).
  [verified as design band] Trigger mix [pending-inventory].
- **Secrets:** MAP15→31 Pharaoh→32 Caribbean ends v2 Op22; Titan pair
  hosted late (MAP20/MAP27). [verified]
- **Pacing/economy:** authored difficulty dips after Plutonia under Glenn's
  story order (Plutonia→TNT); felt curve is director + toll, maps unedited.
  [verified ch.01 §2.1] This dip is the strongest argument for the director:
  without it, continuous carryover makes the dip a victory lap. [design]

### 1.11 Legacy of Rust — ID24 finale, new vocabulary

- **Structure:** 2 episodes × (7+1 secret); Vulcan Abyss forge-Hell →
  Counterfeit Eden false paradise; UAC colony inside Hell. [verified
  ch.01 §4.11] Episode break is a hard Operation seam (v2 Ops 25–27).
- **Roster/economy:** six new monsters (Ghoul, Banshee, Shocktrooper,
  Mindweaver, Vassago, Tyrant) + flamethrower/Calamity Blade — only chapter
  whose roster is unseen, by design. [verified ch.01 §4.11, v1 §4]
  Weapon-introduction grammar therefore restarts at the finale: teach new
  tools late, against new roles, in short episodes. [assumed reading]
- **Key/arena/secret:** joints early in each episode (MAP02, MAP10);
  no Master branches — finale stays clean. [verified/design]
  Trigger/secret/economy mixes [pending-inventory].
- **Seam lesson:** ID24 does not add 3D floors/slopes/portals/room-over-room;
  physical stitching stays inside classic constraints, virtual seams carry
  the rest. [verified v1 §3.1]

### 1.12 Cross-chapter curves (direction only, numbers pending)

- **Weapon introduction order** [verified as UltraDooM schedule v2 §5]:
  Shotgun Op1 → Chainsaw/Chaingun E1 → Rocket late E1 → Plasma E2/SIGIL →
  BFG SIGIL/Doom II finale-grade → Super Shotgun Op9 (Doom II marker) →
  flamethrower/Calamity Blade Legacy (NG+ carry-back locked). Re-issue
  earlier in later bands; uncarried weapons re-issued, never lost forever.
- **Monster introduction** [verified era pools v2 §4]: Doom I pool
  E1–SIGIL II (Baron E1 finale, Cyberdemon E2 finale) → Doom II pool Op9+
  (Arch-vile late) → Hell Escalates trio Plutonia/TNT non-Classic →
  ID24 six Legacy only. Once introduced, low tiers persist as
  flankers/chip/BFG-inefficient spread. [verified design]
- **Generosity curve:** teaching (E1) → tightening (E2–E3) → tight/stingy
  spikes (E4, SIGIL) → combined-arms (Doom II) → breather (NRFTL) →
  density sink (Plutonia) → dip (TNT) → new-roster reset (Legacy).
  Direction [assumed, anchored on verified tight/stingy/breather/hardest
  labels]; every ratio [pending-inventory]/[pending-census].
- **Armour cadence:** no source read documents green/blue spacing per
  chapter. [pending-inventory] Grammar rule OL-11 (§2.2) therefore sets an
  original-level cadence as a proposal, not a teardown fact.
- **Map-length curve within episode:** opener short/teaching, middles rise,
  finale set-piece — as Operation design [verified level plan §5];
  as authored fact per episode [pending-inventory] (par times).
- **Secret doctrine evolution:** telegraphed wall secrets (E1) → secret
  levels (all) → secret-in-secret levels (Doom II/Plutonia/TNT MAP31→32,
  Bad Dream nested) → peppered Master branches (UltraDooM overlay).
  [verified joints + design] Shootable/platform/timed shares per chapter
  [pending-inventory].


---

## 2. Design grammar rules (numbered, testable)

Conventions: each rule states the invariant and its test. Numbers from the
source docs are cited; new numbers are `[assumed]` starting values for
playtest, never teardown facts. "Validator" = level/seam/director harness
(level plan §6, ch.06 §12.3): reachability + key/door state search, secret
reachability, economy audit, bot playthrough, determinism, perf caps.

### 2.1 Connective tissue — seams, Master wings, Operation staging, corpse routing

The connective tissue is the only geometry UltraDooM authors inside the
campaign. It must be readable as *ours*, removable without trace, and
incapable of soft-locking id's maps.

- **CT-01 Faithful layer untouched.** No overlay edits authored geometry,
  routes, placements, keys, switches, secrets, or win conditions
  (boss-death, MAP07 specials, Icon become seam gates, never kill-all/key
  hunts). *Test:* Classic/strict run with overlays stripped replays
  authored maps hash-clean; overlay diff contains zero authored-lump edits.
  [verified design v2 §1, ch.06 §11.5.6]
- **CT-02 Seam chamber is inert.** Generated chamber (128×256 archetype,
  128–256u ride) contains no pickups, monsters, secrets, shortcuts, or
  director anchors; door width/heights/light matched or lerped from atlas
  exit/start data; music crossfades (ambience in seam, classic track on
  far side). *Test:* chamber thing/secret count = 0; anchor list ∩ chamber
  = ∅; sky/music correct in both directions (backtrack/respawn safe).
  [verified design ch.06 §7, level plan §3, v1 §3.2]
- **CT-03 Hybrid decision, in order.** Hidden/secret → virtual. World/sky/
  music break → virtual (typed: blast door/elevator/airlock/hell-gate/
  drop shaft/tram). Any physical-stitch hard-fail (extent/index/tag/sky/
  awake-cost/evidence, seam score < threshold, starting 70/100) → virtual.
  Else physical. Operation boundary → intermission airlock even if physical
  were feasible. *Test:* planner emits kind + gate measurements per join;
  graph validator proves all 196 reachable, no orphan branch, every
  Operation has entry + finale. [verified design ch.06 §8, v1 §3.3;
  threshold assumed]
- **CT-04 Physical stitch only where fiction is continuous** (techbase,
  starport/city, TNT plant, early Plutonia ruins per v2 stitch codes);
  Hell/sky-act/boss/Wormhole/Legacy/Master joins virtual by design.
  Translation only (90° rotation max), flat phase preserved (multiples of
  64 or ID24 compensation), tags disjoint + reserved seam range, derived
  lumps rebuilt. *Test:* §6.2 gates all pass measured, not asserted;
  merged lump exists only in personal bake, never committed. [verified
  v1 §3.2, v2 §2, ch.06 §6]
- **CT-05 Operation entry staging.** Entry = intermission airlock (stats,
  story card, toll accounting, named-elite card for the finale ahead) →
  seam into mission 1 start room with first-contact distance and facing
  preserved from atlas. Bridge Operations: original finale + end text in
  airlock, then aftermath walked into — no menu. *Test:* entry snapshot
  (loadout/PPS bucket/seed) recorded; death-restart restores it identically
  in Classic/Ironman (no adaptive weakening). [verified v2 §§1–2, ch.06 §7]
- **CT-06 Operation exit staging.** Finale mission (hardest last, named-
  elite slot) → hard cut to intermission airlock: tallies count original
  missions only; toll charged here, never mid-Operation; carry-slot choice
  here, never mid-mission. *Test:* denominators exclude seam/annex/director
  content; toll/carry UI unreachable mid-mission. [verified v2 §§2, 5]
- **CT-07 Built-on Master wing (annex) grammar.** 2–4 authored rooms grafted
  via an existing secret area, campaign-layer only: teaches branch gimmick
  low-stakes, re-arms to expected loadout (branch pistol-start viable),
  sells fiction, carries the sigil language. Other peppering types keep
  their shapes: secret-in-secret (second interrogation), nested (alternate
  entrance inside sibling Master, primary host unmoved), dual-door (way
  onward always open; trial fails soft, health-floored, back at doors).
  *Test:* every branch pistol-start completable via annex; way back always
  open keyless; no one-way drop without lift/teleporter; branch exit →
  next campaign map; pre-branch snapshot taken. [verified v2 §3]
- **CT-08 Discovery language, no markers.** Whisper (texture a shade off,
  sound through grate, automap won't close) → Sigil (consistent mark,
  learned by ~MAP08) → Scar (visible mark for backtrackers). No HUD
  markers; automap + memory are the interface. Classic Seam toggle strips
  annexes/trials to pure secret exits. *Test:* first-time hunter finds
  Attack (MAP02 host) with zero tutorial popups in playtest [assumed
  criterion]; toggle run contains zero annex geometry. [verified v2 §3]
- **CT-09 Skip-never-punishes, branch economy bounded.** Nothing essential
  branch-locked; 0-of-21 finishes the same campaign; branch pays cache/
  early weapon/lore and director budget accounts for detour gains.
  *Test:* economy audit with all branches skipped still pistol-start
  viable per mission; with all branches taken, PPS bucket rises at most
  one band [assumed bound]. [verified ch.06 §10, v2 §3]
- **CT-10 Corpse-drop recovery routing.** Death → Operation restart from
  entry snapshot, corpse at exact death spot (hazard/geometry snap to
  nearest floor), one corpse ever (second death overwrites), keys kept on
  respawn, respawn-issue gear never drops, active powerups/body health/
  armour lost. Retrieval route is the reset Operation itself — no special
  corpse corridor, no shortcut that only exists for retrieval (that would
  teach a route the living run doesn't have). *Test:* every reachable
  death point is corpse-reachable within timer with respawn loadout
  (design checklist + bot); impossible retrieval = bug, severity blocker.
  [verified direction; mechanics v2 §6 assumed numbers]
- **CT-11 Corpse timer is a routing budget, not a punishment clock.**
  Proposal on record: base 180/300/420s by mode + traversal estimate ×1.5,
  caps 360/480/600, kill extension +2s cap +30, first-death grace +50%,
  paused in menus/map/background. *Test:* telemetry recovery rate 60–80%
  target; <40% = tuning failure. Timer/lives remain Glenn proposals (§4).
  [assumed v2 §6]
- **CT-12 Backtrack honesty.** Virtual seam backtrack = one-mission snapshot
  reload, stated plainly; no see-through preview promised (portal preview
  is a stretch goal, playsim untouched). Secret/branch seams always
  virtual, unpreviewable. *Test:* ride back re-enters previous mission as
  left; snapshot discarded after next seam; memory bounded to one mission.
  [verified ch.06 §7.2]
- **CT-13 Seam counts never lie.** Kill/secret/item denominators, par, and
  story/intermission text are the authored missions'; seam/annex/director
  content tallies separately or not at all. *Test:* 100% run reports
  196/196 with branches 21/21 tracked separately. [verified v2 §1, ch.01 §5]

### 2.2 Original levels — extending UD01 "Cold Open" grammar

UD01 proved the loop: start dock (first contact, secret telegraph) →
corridor → sky hub atrium (crate cover, route choice) → key chamber
(blue key, ambush) / armory loop (shotgun, demons, green armour) → blue
door shown from hub before key → exit hall finale (Hell Knight + imps);
one telegraphed secret; four director anchors. [verified level plan §7]
Rules below generalise it; archetype size/height/light bands are level
plan §3 [assumed until census metrics replace them].

- **OL-01 Topology before geometry.** Author/validate the graph first:
  start → hub → key branch → locked gate → arena → optional secret branch
  → exit. Loops preferred over dead ends; graph validated before any
  sector exists. *Test:* validator BFS on graph: exit reachable only via
  key state; secret reachable; no orphan node. [verified level plan §2]
- **OL-02 Locked door shown before key.** Player sees the door or its
  colour (sightline, window, hub preview) before holding the key.
  *Test:* graph/sightline audit flags key-first-without-preview as defect;
  UD01 blue door from hub is the reference pass. [verified ch.06 §3.1]
- **OL-03 Key count is the pacing dial.** 0-key sprint/arena, 1-key
  standard mission (6–9 min), 2–3-key expedition/finale; alternate inside
  an Operation, never stack three expeditions; chapter = 5–7 missions
  opener → rising middles → set-piece/branch → named-elite finale.
  *Test:* Operation plan table shows alternation; bot clear-time in band.
  [verified design level plan §§2, 5; minutes assumed]
- **OL-04 Return trip recontextualised.** After key: shortcut opens, light
  changes, or director wave re-casts a known room. Unchanged empty
  backtrack is a defect. *Test:* backtrack audit — any return leg
  >45s [assumed] through unchanged, unpopulated space fails review;
  census backtrack distribution [pending-census] replaces 45s when present.
- **OL-05 Fair traps only.** Take-the-thing-the-room-answers, movement
  escape that is not a corner, no hitscan crossfire phone booths, trigger
  readable in hindsight. *Test:* bot + first-sight playtest: trap
  survivable by movement without prior knowledge; death heat-map cluster
  at a trap = redesign, not "git gud". [verified ch.06 §3.3]
- **OL-06 Arenas are strafing geometry.** LOS-breaking cover, loop path,
  controlled entries, exit fought toward; size scales with projectile
  density (arena bowl 640–1024², boss pit 768²+ archetypes). *Test:*
  cover audit (no point in bowl sees whole bowl), loop path exists with
  any one entry blocked. [verified ch.06 §3.4; sizes assumed]
- **OL-07 Economy is a budget, pistol-start always.** Placed supply vs
  placed monster HP in band for difficulty slot; secret rewards excluded
  from required budget; required items never in secrets. Supply-ratio
  starting targets: Classic Veteran ~1.15, Brutal 1.00, Arcade 1.45,
  Power Fantasy 1.70. *Test:* economy audit green on pistol start, skill 2
  and 4 bot runs ammo never negative. [verified contract ch.06 §3.5;
  ratios assumed v2 §5]
- **OL-08 Health placement has grammar.** Before fight = preparation,
  inside arena = risk route, after = relief. No health desert before a
  finale; no medkit parade after it. *Test:* placement audit tags each
  health item before/inside/after nearest arena; finale approach has
  preparation cache. [verified ch.06 §3.5; audit design assumed]
- **OL-09 Secrets telegraphed, paying, optional.** 2–5 per map starting
  band; telegraph = misaligned texture / light step / sound / automap
  hint; types rotate (wall-hump, shootable, platform, timed) so no single
  trick farms all — same anti-farm rule as Master peppering. *Test:*
  secret reachable in state search; reward felt (early weapon/armour/
  cache) but skipping still passes OL-07. [verified doctrine ch.06 §3.2;
  band assumed ch.06 §12.2; type mix pending-census]
- **OL-10 Space reading / Romero checks.** Each area distinct height/
  light/texture/sky; landmark per hub; sightline preview of later space;
  no two consecutive rooms read the same; every area earns its place
  (fight, secret, view, or decision) — corridor-only rooms shortened or
  armed. *Test:* room table (archetype, height, light, texture family)
  shows no identical adjacent pair; playtest navigation-by-memory check.
  [verified level plan §2]
- **OL-11 Armour cadence (proposal, no teardown basis).** Green armour
  before first sustained hitscan stretch, blue armour as secret/finale-
  preparation reward, never both in one room, never required. UD01
  (green in armory loop, blue in secret) is the template. *Test:* armour
  audit per mission; cadence numbers replaced when inventory lands.
  [assumed; pending-inventory]
- **OL-12 Era discipline in original chapters.** Roster/weapon pools by
  chapter band; Hell Escalates only where locked; HP/TTK never inflate —
  density/composition answer the arsenal. Theme kits skin archetypes
  (techbase/hell-marble/city/Io-industrial/forge/Sovereign variants).
  *Test:* pool audit — zero out-of-era things outside NG+/locked leaks.
  [verified design level plan §3, v2 §4]
- **OL-13 Validation harness, no exceptions.** Reachability incl. key/door
  state search + secret reachability + no-softlock; bot playthrough skill
  2 + 4 with death heat-map; economy audit; perf (visplane/drawseg, tic
  cost, awake caps); determinism (replay hash, director-off clean,
  same-seed byte-identical). Green report attached or level does not ship.
  Glenn curates keep/remix/reject; swarm never merges its own levels.
  [verified level plan §6, ch.06 §12.3]
- **OL-14 HD/FHD readability.** Original levels authored to read at HD/FHD
  widescreen Hor+ (default outside Classic/strict) and still read at
  320×200 strict: telegraphs, key colours, sigils legible at both.
  *Test:* screenshot pair per secret telegraph + locked door at both
  profiles; no vert-crop. [verified display design v1 §6]

### 2.3 Director wave placement — director kept, anchors are its inputs

Reconciliation: director is engine-core (Glenn correction). Authored
placement is lean-PPS truth — level plays well at director budget 0;
director only adds pressure for heavy arrivals, re-casting composition at
authored anchors. It never edits geometry, moves keys, or touches Classic.
[verified level plan §4, ch.06 §11]

- **DW-01 Natural spawn points only.** Anchors at trap closets, teleport
  destinations, arena entries, key-grab points, return-trip rooms — places
  the map already teaches monsters come from. Nothing spawns in sightline,
  seam chamber, or key/exit/secret tile; no spawn <192u or in LOS without
  fog/sound tell. *Test:* anchor validation (floor/headroom/damage/
  pathable, monster radii vs door widths); spawn-LOS audit per anchor.
  [verified ch.06 §11.3, v1 §4]
- **DW-02 Trigger respect.** Key-grab ambush fires on key grab; director
  chooses composition, not existence. Pulses on authored triggers only
  (zone/kill/switch/pickup/door/timer), never whole budget at once after
  early bands; Arch-vile/Pain usually late pulses. *Test:* trigger table
  per anchor; budget-spend log shows ≥2 pulses for surge/siege anchors.
  [verified ch.06 §11.3, v2 §4]
- **DW-03 Harder later, two scales.** Within Operation: opener anchors
  re-teach, finale anchors carry heavies/support + named elite. Across
  war: six escalation bands (Ops 1–5 basics → 6–8 SIGIL heavies → 9–14
  combined arms → 15–19 Plutonia trap density → 20–24 TNT crossfire →
  25–27 Legacy roster; 28–30 Master extremes). *Test:* budget/composition
  table monotone by Operation position except sanctioned breather/bridge
  relief. [verified v2 §4]
- **DW-04 Era pools, introduction order.** Pools per §1.12; once introduced
  a monster never disappears (low tiers stay flankers/chip); Hell
  Escalates trio only Plutonia/TNT non-Classic (forced NG+); ID24 six only
  Legacy (NG+ excepted). *Test:* pool audit per anchor/band; zero
  out-of-era spawns in Classic. [verified v2 §4, v1 §4]
- **DW-05 Budget from PPS, sub-linear.** PPS (weapon tier/role coverage +
  ammo depth + health/armour + powerups − toll) bucketed lean/standard/
  heavy/arsenal-complete; budget = baseline × bucket × Operation-position
  × Hell-Escalates, spent in monster points (Zombie1 … Arch-vile16, boss
  separate); wave budget scales √(PPI/PPIref) so being armed stays net
  advantageous. Unspendable budget logs, map doesn't bend; unspent budget
  does not bank. *Test:* deterministic seed+bucket+mission in save/demo
  header; same seed same waves, replay-hash stable; director-off =
  strict-shaped authored run. [verified ch.06 §§11.1–11.2, 11.5; weights
  assumed]
- **DW-06 Alive / hitscan / role caps (hard).** Simultaneous awake and
  projectile-source caps per profile (Moto-class perf + fairness);
  summoner/Arch-vile/hitscan per-anchor and per-mission ceilings;
  resurrection cannot stack unbounded. Starting numbers on record conflict
  and must be unified by playtest: active director cap 24 Arcade UV / 40
  Power Fantasy (v1) vs band alive caps ~10→20, finale ~16→32 (v2).
  Proposal: effective cap = min(band cap, mode cap); hitscan sub-cap
  ≤1/3 of alive cap [assumed — no source number]. *Test:* cap assertions
  in sim; 20-chaingunner deletion event impossible by construction.
  [verified caps exist ch.06 §11.5; numbers assumed/conflicting → §4]
- **DW-07 Counter-composition, never immunity.** Rocket-heavy → fast
  closers; cell-heavy → dispersed/teleporting/resurrection-supported;
  hitscan-heavy → projectile curtains. Counter share ≤40% of budget
  [assumed v1]; every carried weapon stays useful, none stays sufficient.
  *Test:* anti-dominance audit — no weapon best answer >35% anchors,
  BFG-optimal ≤10%. [verified ch.06 §11.4; bounds assumed v1 §4, v2 §5]
- **DW-08 Economy floor under director pressure.** Waves drop/leave enough
  (anchor caches, supply drops top up lowest relevant ammo) that a lean
  arrival is never soft-locked by a heavy-arrival budget; resurrected/
  spawned monsters drop nothing; relief (HP<25% delays wave + supply,
  cooldown) and debt (skipped budget → composition next arena, cap +50%,
  decays on death) bounded. *Test:* lean-arrival bot run with heavy
  bucket forced still completes; drop-farm audit zero. [verified ch.06
  §11.5.4, v1 §4; relief/debt numbers assumed]
- **DW-09 Elites are finale tenants.** Named-elite slot closes every
  Operation and Master branch; one per finale + honour guard from budget;
  elite = readable graft (+50% HP, +10–15% speed, cost ×2.5 starting
  values), trophy accounting; ≤1 named hunt per Operation outside finale.
  *Test:* elite count per mission ≤ cap; graft readable at HD and strict.
  [verified ch.06 §11.4; numbers assumed v1 §4]
- **DW-10 MegaWar quotas, anti-repeat.** Every roster monster spread across
  the war (≥5 maps/band post-introduction, ≥2 anchor types), share caps
  ~22% / floors ~2% (Spectre/Baron 1.5%), ≥6 pairings/band, ≥1 low-tier
  showcase anchor per Operation, harder later per Operation and band.
  *Test:* quota report over anchor tables before bake. [verified design
  v2 §4; percentages assumed]
- **DW-11 Sawtooth pacing.** Build → peak → relief; relief window 45s
  Arcade / 30s Power Fantasy starting values; two finales in a row is
  fatigue, not intensity. Wave types rotate: trickle/surge/siege/ambush
  (only where map teaches ambush grammar)/named hunt. *Test:* intensity
  timeline per Operation shows relief after each peak. [verified v1 §4,
  ch.06 §3.6; seconds assumed]
- **DW-12 Mode gating.** Classic: director off, authored placement,
  pistol-start chapters. Arcade/Continuous: carryover + toll + director.
  Power Fantasy: sources conflict — level plan §5 says no director, v1
  says bigger director. Until Glenn calls it (§4), implement profile flag,
  default per level plan (most recent), never hard-code. Ironman/permadeath
  orthogonal. [verified conflict; resolution pending Glenn]


---

## 3. Anti-patterns

### 3.1 What not to do to id's maps

- **AP-01 Redesigning id maps.** Moving keys, rebalancing placements,
  "fixing" Plutonia/TNT difficulty order by editing maps, flattening the
  TNT dip in geometry. The dip/spike/stinginess is authored truth; felt
  curve is director + toll + Operation cuts. [verified ch.06 §9.1.5]
- **AP-02 Victory-lap carryover.** Full arsenal vs default placements as
  the default continuous experience — BFG barely used, early maps deleted.
  That mismatch is Power Fantasy flavour only, never the default.
  [verified v1 §4, ch.06 §1]
- **AP-03 BFG-parade economy failure.** Flooding cells/cores so BFG is the
  best answer everywhere; or the inverse, starving cells so BFG is a
  museum piece. Defences: BFG cores proposal (shot = 40 cells + 1 core,
  max 3 Classic / 5 Arcade-PF, cores only authored caches/secrets/finale
  rooms, never drops), formations resist by spread/pillars/stagger, never
  BFG-resistant monsters, anti-dominance audit DW-07. [assumed design v2
  §5; Glenn call §4] Failure signature in telemetry: BFG-optimal anchors
  >10% or BFG fired <1×/Operation in Arcade. [assumed thresholds]
- **AP-04 HP sponge / TTK inflation.** Scaling monster HP to arsenal
  (copying SIGIL II Spider ×3 as a system). Fixed HP, density/composition/
  elites answer power; weapon math stays learnable war-wide. [verified]
- **AP-05 Immunity counters.** Monsters immune to the player's best weapon.
  Counter-composition only (DW-07). [verified ch.06 §11.4]
- **AP-06 Phone-booth crossfire.** Hitscan ambush with no movement escape,
  spawn in LOS/<192u without tell, whole budget in one pulse. [verified
  fairness ch.06 §§3.3, 11.3]
- **AP-07 Seam as loading screen / seam with loot.** Chamber that feels
  like a menu, or chamber containing pickups/monsters/secrets (breaks
  denominators, farming, CT-02). Also: physical stitch forced through a
  hard-fail gate to prove a point. [verified ch.06 §§7–8]
- **AP-08 Era leakage.** Doom II monsters in E1–SIGIL, Legacy gear before
  Legacy, Master branch in E1 (breaks early economy), Hell Escalates in
  Classic. NG+ exceptions only where locked. [verified v2 §1, ch.06 §10]
- **AP-09 Tutorialising discovery.** HUD markers/popups for secrets or
  Master branches; whisper→sigil→scar or nothing. [verified v2 §3]
- **AP-10 Stacked expeditions / stacked finales.** Three 3-key maps or two
  finale-grade missions back to back; repeat cost (time × difficulty) of
  death-restart-Operation makes this punishment, not intensity.
  [verified level plan §2, ch.06 §3.6]

### 3.2 Softlock risks (each needs a validator proof, not a promise)

- **AP-11 Required item in secret/branch.** Only copy of key/weapon/ammo
  needed to finish inside a secret, annex, or Master branch. [verified
  ch.06 §3.2]
- **AP-12 Key drops / corpse-gated progress.** Keys never drop (hard rule);
  corpse contents never required to re-enter/reach corpse; respawn loadout
  always sufficient for retrieval route (CT-10). Second-death corpse
  overwrite must never delete a progress item — by construction it can't,
  because progress items don't drop. [verified direction v2 §6]
- **AP-13 One-way branch/seam.** Annex/trial/branch with no keyless way
  back, one-way drop without lift/teleporter, trial fail = dead end
  instead of soft fail at doors, branch death restarting host Operation
  (proposed exception: branch restart — Glenn call, else nobody enters).
  [verified v2 §3]
- **AP-14 Director blocks progress.** Wave/elite/anchor making exit, key,
  or required switch unreachable; kill-all required where authored map
  didn't require it; anchor in geometry monster can't path out of (stuck
  monster = blocked door). [verified ch.06 §11.5.1]
- **AP-15 Economy softlock.** Lean arrival + heavy budget + no floor cache;
  toll charged mid-Operation; uncarried weapon lost forever instead of
  re-issued; BFG core required but only in skipped branch. [verified
  ch.06 §11.5.4, v2 §5]
- **AP-16 Stitch softlock.** Cross-map tag activation, secret exit firing
  early, boss-death special triggering from wrong mission, duplicate
  player starts, REJECT waking next mission through walls, sky/music
  wrong after backtrack. Physical joins need namespace audit forever.
  [verified ch.06 §6.1]
- **AP-17 Save/corpse state corruption.** Mid-seam save/load not exact,
  corpse timer running while backgrounded, death not committed to save
  instantly (quit-to-dodge), Ironman crash-farming. Atomic writes;
  crash recovery once per map, marked. [verified design v1 §5, v2 §6]
- **AP-18 Generated-level softlock.** Topology graph valid but geometry
  invalid (door/lift state search skipped), bot-unfinishable level shipped
  as "hard", secret unreachable, same-seed regeneration not byte-identical.
  Harness OL-13 is the only defence. [verified ch.06 §12.3]

---

## 4. Open Glenn calls

Feel targets and decisions only Glenn (playtest: Glenn + brother on Moto)
can settle. Each lists the current default so work can proceed.

1. **First original chapter theme** — techbase (UD01 extension), hell-marble,
   city, Io-industrial, forge, or Sovereign variant first? Default: techbase
   chapter proving UD01 grammar at 5–7 missions. [level plan §8]
2. **Mission length target** — 1-key standard 6–9 min, chapter mission
   6–12 min assumed; confirm feel vs Operation repeat cost under
   death-restart. [level plan §§2, 8]
3. **Secret density band** — 2–5/map assumed; wall-hump/shootable/platform/
   timed mix preference? [ch.06 §12.2]
4. **Director in Power Fantasy** — off (level plan §5, most recent) vs
   bigger (v1 §§4–5) vs player toggle. Blocks DW-12 default. 
5. **Mode naming** — Arcade succeeds Continuous (recommended v1) or both
   exist? Affects every profile label.
6. **Corpse timer / lives** — timer bases 180/300/420 + traversal ×1.5,
   first-death grace, keys-kept confirm; lives/Continue tokens under
   death-restart-Operation, or cut lives entirely? [v2 §§6–7]
7. **Master-branch death** — branch restart (recommended) vs host
   Operation restart. [v2 §3]
8. **BFG cores** — cores system vs vanilla cells-only, and Classic default.
   [v2 §5]
9. **Alive/hitscan caps unification** — v1 mode caps (24/40) vs v2 band
   caps (10→20, finale 16→32); proposed min() + hitscan ≤1/3 (DW-06)
   needs device + feel proof on Moto/BLU.
10. **Elite naming/grafts** — named-elite roster, Leech/Phase keep/cut/
    Sovereign-only, upgrade choice-of-3 at chapter boundaries or pure
    arsenal. [v1 §8, level plan §8]
11. **Master dual-door** — hidden branches + Trial Ops 28–30 both, or one
    form; nested alternate entrances (3 proposed) keep? Classic Seam
    toggle default? [v1 §8, v2 §7]
12. **Operation shape** — 30 with five bridges (v2) vs 32 natural (ch.06
    §9.2) vs 35–37 finales everywhere; short prestige Ops 17/26 keep?
13. **Physical-stitch threshold + first joins** — score ≥70 assumed; which
    Operations get physical-first treatment; portal preview stretch goal
    worth engine extension later? [v1 §8]
14. **Feel constants** — toll table, PPS bucket thresholds, relief/debt
    values, supply ratios, backtrack defect threshold (OL-04 45s assumed):
    all labelled assumed until playtest telemetry (QA D15 records).
15. **HD vs FHD default** — HD default + FHD auto (recommended) vs FHD
    default with governor rescue; interpolation latency on Moto decides.
    [v1 §§6, 8]

---

## 5. Pending data hooks (what settles the pending claims)

`census/CENSUS-SUMMARY.md` was absent at check time; this section is the
contract for when it (and the laptop seam atlas/inventory) lands. No rule
above waits on it — assumed numbers are placeholders with named replacements.

| Pending claim | Settled by | Rule(s) it retunes |
|---|---|---|
| Room area/height, corridor width distributions (Freedoom proxy) | census aggregates | OL-06, OL-10 archetype bands |
| Door/key/secret spacing; key count per map; backtrack distance/time | census proxy + official atlas | OL-02–OL-04, §1 key loops |
| Secret count/map; wall-hump/shootable/platform/timed mix | census proxy + inventory | OL-09, §1 secret doctrine |
| Monster HP per 10k u² by skill; composition shares | census proxy + atlas economy | DW-05, DW-10, OL-07 |
| Ammo/health/armour totals vs monster HP; armour cadence | atlas economy (official), census proxy | OL-07, OL-08, OL-11, AP-03 |
| Light histograms; height-change frequency | census proxy | OL-10 |
| Loop-vs-linear topology ratio; hub/linear/arena-chain class per map | topology classifier on atlas/graph | §1 structure, OL-01 |
| Arena trigger mix (closet/teleport/crusher/rising floor) | inventory of specials/anchors | §1 arenas, DW-01/DW-02 |
| Par/map-length curve within episode | atlas par times | OL-03, §1 pacing, CT-11 timer |
| Exit/start opening, heights, sky, music, tag ranges, headroom | seam atlas per mission | CT-02–CT-04 seam scoring |

Freedoom aggregates are a **proxy for ratios** in original-level grammar;
they never verify a claim about a specific official map. Official numbers
come only from the laptop atlas, numbers-only across the wall. [verified
ch.06 §§4, 12.1]

---

## 6. Acceptance for this grammar

- [ ] Every §2 rule has a validator test or a named playtest criterion;
      assumed numbers listed in §4.14 for Glenn tuning.
- [ ] Census summary, when present, is folded into §1/§5 and
      `[pending-census]` labels replaced with measured ratios (proxy
      caveat retained); official inventory replaces `[pending-inventory]`.
- [ ] UD01 playtest (Glenn + brother, Moto) verdicts recorded against
      OL-02/OL-05/OL-06/OL-09 and DW-01/DW-06 before chapter production.
- [ ] One seam walked end-to-end and one annex branch prototyped against
      CT-02/CT-07/CT-10, including corpse retrieval through the reset
      Operation.
- [ ] No geometry, assets, or invented per-map stats in this file or its
      successors; scan gate clean.

*Sources: level-design complete plan, Operations hybrid v1, Operations
timeline/death-drop v2 (director correction banner applied), encyclopedia
ch.01 (timeline/maps) and ch.06 (level design/seams/operations), all
16 Dec 2026. Census summary absent at check time — see §5.*
