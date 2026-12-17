# 08 — Engine, D5 and Glossary

> **Encyclopedia navigation:** [Index](INDEX.md) ·
> [01 Timeline and maps](01-timeline-and-maps.md) ·
> [02 Monsters](02-monsters.md) ·
> [03 Weapons and items](03-weapons-and-items.md) ·
> [04 Mechanics and specials](04-mechanics-and-specials.md) ·
> [05 ID24, Boom and MBF21](05-id24-boom-mbf21.md) ·
> [06 Level design, seams and operations](06-level-design-seams-operations.md) ·
> [07 Audio and music](07-audio-and-music.md) ·
> **08 Engine, D5 and glossary** ·
> [09 Sources and clean-room](09-sources-and-clean-room.md)

*Snapshot date: 16 December 2026. Clean-room documentation only: architecture,
behaviour and project state. No source listings, and no code, tables or text
copied from any existing Doom engine, port, or emulator.*

## How to read the labels

- **Verified** — built and exercised, with the test or hash evidence named.
- **Assumed** — designed or approximated, not yet proved.
- **Untested** — written but not run in the proving environment. Headline
  case: **Android compile and device behaviour are untested — no Android SDK
  on the build VM.** The Android shell is code-complete at most until the
  laptop/device leg runs.

## 1. Project state snapshot — 16 December 2026

Glenn's engine is a **pure-Kotlin, clean-room reimplementation** of the classic
Doom engine (Route B: behaviour from documentation and black-box observation
only; the source of linuxdoom, Chocolate Doom, Mocha Doom, Managed Doom and
GZDoom is not read or copied). It is built as the **Sovereign Nodes Engine**,
with two modes on top: **UltraDooM**, the unified campaign, and **MegaDooM**,
the WAD-loader/megawad mode. The long path is: prove the engine on UltraDooM
first, then build the Sovereign Nodes game standalone on the proven engine.

| Item | State at 16 Dec 2026 | Label |
|---|---|---|
| Milestones M0–M11 | Built (scaffold → renderer → walkable → combat/AI → full game → sound/music → OPL → Boom → MBF21 → ID24 → Sovereign content → modern display) | Verified (JVM) |
| M12 Lane A | **Pass with carried partials** — campaign smoke across 11 chapters, regression wall, clean-room audit pass | Verified (JVM) |
| M12 Lane B | D5 strict demo-sync — in progress, corpus 0/8 (§6) | Verified as *not yet passing* |
| M12 Lane C | Laptop/device leg — owed | Untested |
| Demo APK D1–D5 | Built and pushed on PR #11, head `793163d`; fail-closed bake, splash/menus, recorded attract, persisted settings, no SAF/BYO gate | Verified (JVM); APK itself untested |
| JVM tests at demo build | **198/198** | Verified |
| Master plan | Draft PR #13 (master plan + blueprints) | Verified as drafted |
| D5 corpus | **0/8**, eight-death ladder **6977**, E1M1 reference hash `5eefbb22` | Verified |
| Android compile / APK install / device play | Not run — no SDK on VM; D6 laptop leg owed (bake → assemble → install → device checklist) | **Untested** |
| License / CI | Engine license not yet chosen (Glenn's call); no CI, so nothing merges under the standing green-plus-clean rule without Glenn's explicit no-CI exception | Verified as open |

**Repo / PR pointers.** Repository: `GhostMan612/sovereign-nodes-engine`.
Engine work lives on draft **PR #11** (`feat/phase01-m0-kotlin-doom-scaffold`,
head `793163d` at the demo-APK build). The master plan is draft **PR #13**
(`docs/ultradoom-master-plan`). Both are drafts; with no CI in the repo, merges
wait on Glenn's explicit exception. Verify heads live before acting on any
number in this table — this snapshot is a photograph, not a promise.

## 2. Architecture

### 2.1 Modules

The engine is a Gradle multi-module pure-Kotlin project. No NDK, no JNI: the
same core that runs JVM tests is the core that ships in the Android shell.

- **`engine-core`** — the deterministic heart: fixed-point math, playsim,
  renderer, registries, profiles, determinism-contract event bus, save
  format, director system. Platform-free; knows nothing about Android,
  windows, or audio devices.
- **`vanilla`** — the classic content definitions registered through the same
  public API as everything else: things, states, weapons, specials, HUD and
  audio definitions for the Doom I/II/Final Doom line. Vanilla is not a
  special case in the core; it is the first tenant of the registry system.
- **`ext`** — extended content and behaviours: Boom/MBF21/ID24 feature sets,
  Sovereign roster and systems, campaign data (chapters, secret-branch
  overlay, director grafts). Everything here is profile- and compat-gated
  (§2.3, §2.4) so it can be provably inert when switched off.
- **`app-android`** — the Android shell: Compose UI, touch controls, audio
  output, file/bake integration. **Untested** (no SDK on the build VM).
- **`tools-wad`** — offline tooling: WAD inspection, render export, walk/replay
  harnesses. The D5 corpus harness lives in this tooling layer, not in the
  shipped engine.

### 2.2 Registries

Content is data, registered into typed registries rather than hard-coded into
switch statements: **things** (map objects), **states** (animation/action
frames), **weapons**, **AI behaviours**, **linedef and sector specials**,
**HUD elements**, **audio definitions** (chapter 07). DeHackEd/BEX patches,
DEHEXTRA ranges, ID24 definitions and Sovereign content all write into these
same registries — which is why a DeHackEd-modified monster and a Sovereign
elite are, mechanically, the same kind of object, and why collision-safe
number ranges matter (DEHEXTRA vs Sovereign/ID24 ranges were explicitly
deconflicted at M8; ID24 thing numbers sit at 36864–36917).

The registry design is the engine's main extensibility bet: new content is
new data plus, at most, a new registered behaviour — never a fork of the
playsim. It is also what makes the Sovereign Nodes endgame plausible: a
different game, on the same engine, expressed as different registered content.

### 2.3 Profiles: `VANILLA_STRICT` vs `SOVEREIGN_EXTENDED`

A **profile** is a whole-engine stance, chosen per mode/session:

- **`VANILLA_STRICT`** — classic behaviour only. Extended systems (director,
  Sovereign roster, dynamic audio, modern display extras that could affect
  play) are not merely unused but **provably inert**: the standing proof is
  that strict-mode replays produce hashes identical to the pre-extension
  baseline (the E1M1 hash `5eefbb22` is the current regression anchor, and
  each compat milestone M7–M9 re-proved strict-inertness at its level).
- **`SOVEREIGN_EXTENDED`** — everything switched on: director-driven waves
  and elites, Sovereign content, campaign carryover and branching, extended
  audio, modern display. This is UltraDooM campaign mode's home.

Profiles gate *systems*; compat levels (next section) gate *map/mod feature
sets*. The two axes are independent: an extended-profile session can still
load a strict vanilla map, and a strict session must refuse or neutralise
extended content rather than half-apply it.

### 2.4 Compat levels

A **compat level** declares which community feature standard a map/mod was
authored against, and therefore which behaviours the engine must reproduce —
including quirks. The ladder, as built M7–M9:

1. **Vanilla** — 1993–96 behaviour, limits and all (in strict profile).
2. **Boom** — generalised linedefs (all 20,608 combinations as registry data),
   sector special bits, extended specials 142–269, DeHackEd/BEX, MUSINFO,
   voodoo dolls.
3. **MBF21** (with DEHEXTRA) — extended DeHackEd frame machine and
   codepointers, thing/weapon flags, friendly monsters.
4. **ID24** — UMAPINFO, GAMECONF, SBARDEF, SKYDEFS, DEMOLOOP, ID24HACKED,
   music-change specials, the Legacy roster definitions.

Each level was landed with a **strict-inert proof**: at every lower level, the
reference replay hash is unchanged. A compat level is therefore not a
suggestion to the engine; it is a contract, and breaking a lower contract to
implement a higher one is treated as a regression, full stop.

### 2.5 Saves, demos, events

- **Saves** are versioned (SNSV format, v3 at the M8 milestone) with extension
  blobs, so extended-profile state can ride along without breaking strict
  loading. Save/load/continue is bit-exact in JVM tests (**verified**).
- **Demos** are ticcmd streams (§5): record the inputs, replay the world.
  The attract mode in the demo APK is a recorded demo, not a video.
- **Events** flow one way out of the playsim (audio events, HUD, director
  observations) under the determinism contract: observers may read, never
  write (chapter 07, §11).

## 3. Renderer

### 3.1 The classic indexed pipeline

The reference renderer reproduces the classic software pipeline at
**320×200 indexed colour**:

- **PLAYPAL** — the palette lump: 14 palettes of 256 RGB colours (normal,
  damage tints, pickup tints, radiation-suit tint, …). Every pixel in the
  framebuffer is a palette *index*, not a colour; the palette is applied at
  display time. Palette flashes (red when hurt, gold on pickup) are therefore
  free: swap the palette, keep the frame.
- **COLORMAP** — light-diminishing tables: for each of 32 light levels, a
  256-entry remapping of palette indices toward darker shades, plus special
  maps (invulnerability's inverse map, for example). Distance shading is a
  table lookup per pixel: `index → colormap[level][index]`. This is why
  classic Doom lighting is banded and why its darkness has that particular
  greenish-brown falloff — it is palette arithmetic, not per-pixel lighting.
- **BSP traversal** — the map's binary space partition tree (built into the
  WAD by the node builder) is walked front-to-back from the camera, yielding
  wall segments (**segs**) in painter's order with solid-wall occlusion
  clipping, so nearer walls correctly hide farther ones without a depth
  buffer.
- **Visplanes** — floor and ceiling areas are collected during BSP traversal
  into visplanes: horizontal spans sharing a plane (height, texture, light).
  After walls, each visplane is filled span by span with perspective-correct
  flat mapping. The vanilla visplane limit (128) is a famous overflow crash
  in the original; a modern engine raises or removes it, but strict mode
  should know the limit exists.
- **Drawsegs** — the record of drawn wall segments, used to clip sprites and
  masked textures against walls already drawn (so a monster behind a
  half-height wall is correctly cut off at the waist).
- **Masked textures and sprites** — see-through wall textures (grates, fences)
  and thing sprites are drawn back-to-front after opaque geometry, clipped by
  drawsegs and the floor/ceiling clip arrays. Sprite frames are selected by
  viewing angle (8 rotations classic) and lit by sector light and colormap.
- **Fuzz** — the spectre/partial-invisibility effect: pixels are drawn by
  sampling a neighbouring already-drawn pixel through a darkening colormap,
  in a fixed pseudo-random pattern. It is a framebuffer trick, not alpha
  blending, and reproducing its exact pattern is a cosmetic-fidelity choice.
- **Sky** — drawn as a texture on visplanes marked as sky, scrolling with view
  angle; SKYDEFS (ID24) generalises sky assignment per map.

**Verified:** M1's static renderer produced recognisably correct golden frames
of Freedoom E1M1/E1M2/MAP01/MAP07/MAP15 start views; the 320×200 golden frame
has remained unchanged through M11's parameterised renderer — the regression
anchor for all display work.

### 3.2 Modern display

M11 parameterised the renderer rather than replacing it. The playsim never
changes; only the presentation does:

- **RETRO** — 320×200 indexed, integer-scaled, palette-exact. The reference.
- **HD640 / HD960** — the same pipeline rendered at higher internal
  resolution: more columns, finer visplane spans, same textures, same
  colormap logic. Walls get straighter, not different.
- **NATIVE** — render at device resolution (HD/FHD class panels), with
  **widescreen** field-of-view expansion: the horizontal FOV widens to fill
  16:9/19.5:9 screens instead of stretching or pillarboxing, with the
  understanding that widescreen reveals slightly more peripheral world — a
  presentation difference, accepted in extended profile, and never allowed
  to feed back into playsim decisions (monster sight checks use playsim
  angles, not screen edges).
- **Interpolation** — the playsim runs at 35 tics/second (§5); displays run at
  60–120 Hz. Render interpolation blends thing positions and camera between
  the last two tics for smooth motion. It is cosmetic in the strictest sense:
  interpolated positions are never written back, and disabling interpolation
  recovers exact tic-stepped motion.

**Untested:** all modern modes on real Android panels (refresh-rate behaviour,
thermal throttling, touch latency). JVM golden frames verify correctness of
the math, not the feel on a phone.

## 4. Playsim determinism

The **playsim** is the simulation: player movement, monster AI, weapons,
projectiles, doors, lifts, damage, pickups — everything that decides what
happens. Its determinism contract:

- **Fixed timestep:** 35 tics per second. One tic = one simulation step.
  Rendering and audio interpolate/observe; they do not step the world.
- **Fixed-point arithmetic:** positions and velocities are 16.16 fixed-point
  integers, not floats. Integer arithmetic is bit-identical on every CPU;
  floating-point is not guaranteed to be. This is the foundation of replay
  and demo-sync.
- **Seeded RNG with an index:** randomness comes from a deterministic table/
  generator advanced by an index counter. *How many* draws happen, and in
  what order, is part of the simulation state. A single extra or missing draw
  desynchronises every subsequent random decision — the central hazard of
  D5 (§6).
- **Thinker order:** every active object (monster, projectile, door, light
  effect) is a thinker updated once per tic in a defined order. Order is
  observable behaviour: who moves first decides collisions and kills.
- **Input as data:** the player's per-tic input is a **ticcmd** (forward/side
  move, turn, buttons). Record ticcmds + initial state and the entire game
  replays bit-exactly. Demos, attract mode, regression hashes and the D5
  corpus are all this one idea.
- **Hash anchors:** a replay's playsim state hashes to a short fingerprint
  (E1M1 reference: `5eefbb22`, completing at tic 1244 with HP 100). Any change
  that moves an anchor hash must justify itself; unexplained movement is a
  regression until proved otherwise.

**Verified:** ticcmd record/replay bit-exact from M2 onward; save/load
bit-exact; director inert under `VANILLA_STRICT`; audio on/off and bank
switches hash-identical (chapter 07). **Not claimed:** equivalence with the
original engine's playsim — that is precisely what D5 is testing, and it has
not passed yet.

## 5. D5, explained plainly

### 5.1 What D5 is

**D5 is the strict demo-sync gate**: before v1.0, the engine must replay a
corpus of **eight recorded demos** — ticcmd streams recorded against the
reference behaviour — and reproduce them *exactly*: same player path, same
monster decisions, same kills, same survival, tic for tic, to the end of each
demo. Glenn chose the strict version of this gate over a documented-
approximation standard. It is deliberately unforgiving, because a demo is an
unforgiving test: thousands of tics, each one a chance for a one-unit
position error or one extra RNG draw to compound into a different game.

### 5.2 What "corpus 0/8" means — and does not mean

**Corpus 0/8** means: of the eight corpus demos, **zero currently replay to
completion in sync**. Every demo eventually diverges — the player gets stuck
on a corner the reference slid past, or a monster wakes a tic early, or an
RNG consumer fires once too often, and from there the replay is a different
game that usually ends in the player's death.

It does **not** mean the engine is broken or unplayable. The campaign smokes
across 11 chapters (M12 Lane A pass), Freedoom E1M1 completes under scripted
play and replays bit-exactly against *itself*, and 198/198 JVM tests pass at
the demo build. Self-consistency is proved; **equivalence with the reference
playsim is not**. 0/8 is the honest score on the hardest test in the project,
and the standing rule is: **never claim demo-sync until the corpus says so.**

### 5.3 The ladder: eight-death 6977

Progress inside 0/8 is measured by the **ladder**: the sum, over the eight
demos, of the tic at which each replay dies/diverges (the "eight-death"
total). Higher is better — the replays survive longer before the accumulated
error kills them. Current ladder: **6977**, reached at round 15 and held
through round 29. For scale: round 5's player-only runs got stuck at
65–514 tics; the ladder has climbed from the low thousands (3017 at round 6)
through 4152 (rounds 9–11), 5261 (round 13) to 6977. The single biggest jump
was round 15 (+1716): the player's bounding-box footprint floor/ceiling —
the engine had been sampling floor height at the player's centre only, an
upstream movement bug that poisoned everything downstream.

### 5.4 The isolation ladder: FULL / PLAYER_ONLY / WEAPON / WAKE

To find *where* divergence begins, the harness replays each demo under
progressively stripped conditions:

- **FULL** — the whole game: player, monsters, weapons, sound propagation.
  The real score; the ladder number comes from here.
- **PLAYER_ONLY** — monsters and combat neutralised; only player movement and
  collision run. If the player still gets stuck, the bug is in movement/
  collision, full stop — no AI theory required. (Round 26's trace showed
  6 of 8 demos first diverge here: player path drift in movement/collision/
  thing-blocking. That relocated the hunt upstream of every RNG consumer.)
- **WEAPON** — weapon behaviour isolated: do shots kill on schedule where the
  path is clean? Separates aim/damage/RNG-draw questions from movement ones.
- **WAKE** — monster waking isolated: do monsters wake on the right tic, from
  sight and from sound? Wake timing is exquisitely sensitive to sight checks,
  sound-target propagation and RNG draw counts, so it gets its own rung.

A candidate fix must be judged on all rungs. A change that improves FULL but
wrecks WAKE is not a fix; it is a coincidence with good publicity.

### 5.5 The falsification rule

D5 rounds run under a strict method, because the search space of "things that
might be slightly different" is enormous and self-deception is cheap:

1. **One candidate at a time**, stated as a falsifiable claim ("the active-
   sound draw happens here, in this form").
2. **Measure all rungs** (FULL ladder, PLAYER_ONLY, WEAPON, WAKE) plus the
   E1M1 anchor hash.
3. **Keep only on evidence.** A candidate that does not improve the ladder, or
   improves one rung by wrecking another, is **reverted** — even if it is
   documented, plausible, or beloved. Documented behaviour that falsifies in
   isolation usually means a compensating behaviour is still missing; the
   pair must be found together or not at all.
4. **No oracle-shaped fixes.** A variant that only wins because it peeks at
   the expected outcome (round 15's corner-sampled variant, round 29's
   blood N=1 FULL-only gain to 7508) is rejected however good its number
   looks. The engine must be right for the right reason, or the next demo
   will expose it.
5. **Neutral refinements may stay** if they are principled and ladder-
   identical (several rounds kept such changes), but they are labelled
   neutral, never sold as progress.

### 5.6 Rounds trajectory, in brief

Twenty-nine rounds through 15 Dec 2026; corpus 0/8 after every one. The shape
of the hunt:

- **Rounds 2–6:** foundations — exact dice/weapons, monster cadence and
  attack states, RNG thinker-order cleanup, trigger/slide, blockmap sampling,
  wall sliding, use-ray range, thing z-collision. Ladder into the low 3000s.
- **Rounds 7–8:** monster direction-persistence kept (first monster-model
  change to move FULL materially, +12%); a bundled blood/active-draw
  experiment reverted under the falsification rule.
- **Rounds 9–14:** threshold/diagonal, flying ceiling/climb, trig midpoint,
  missile spawn draws, sound-target persistence; several documented behaviours
  kept corpus-neutral; sector-light ordering falsified and reverted. Ladder
  4152 → 5261.
- **Round 15:** the footprint breakthrough — player bbox floor/ceiling.
  Ladder 5261 → **6977**; E1M1 hash settled at `5eefbb22`.
- **Rounds 16–25:** the plateau. Entity/flying bounds kept ladder-identical;
  monster gravity-fall forms, reaction cadence variants, moveCount, spawn
  scopes — falsified or mixed-WAKE, reverted. The **blood/active** question
  was isolated and swept (below). Ladder never moved.
- **Round 26:** per-demo first-divergence tracing relocated the hunt upstream:
  most demos diverge in PLAYER_ONLY movement before any RNG consumer matters.
- **Rounds 27–29:** symmetric thing-overlap (PLAYER_ONLY-positive, FULL-
  collapsing — reverted, retest only with a compensating candidate); weapon
  aim forms (no movement); overlap compensators falsified. **Next impact:**
  monster chase step geometry / direction-choice exactness.

### 5.7 Blood and active: the undocumented pair

Two RNG consumers sit at the heart of the plateau, and they illustrate why
clean-room demo-sync is hard:

- **Active sound:** documented behaviour — a chasing monster has a 3/256
  chance per Chase call to play its active sound, consuming an RNG draw.
  Isolated at round 19 (blood excluded), it **falsified in every placement**:
  early, late, no-attack-only — all collapsed the ladder (6977 → 4167/4934/
  3810). The documented draw, alone, makes things worse.
- **Blood:** when a hitscan attack wounds a thing, blood puffs spawn — and
  spawning consumes RNG draws. That blood *exists* is verified; its exact
  form (how many draws, in what order, under what conditions) is
  **undocumented**. Round 20 swept N=1/2/3 draws plus puff parity: all
  falsified; N=1 with late active (6531) came closest but with bad WAKE.

The working interpretation: the pair compensates. Round 8's bundle (guessed
blood + active) and round 19's isolated active bracket the truth; a missing
compensating draw consumer — blood in some form not yet found, or a chase-
call cadence difference — is what the plateau is hiding. Until the pair is
found together, `activeSound` registry data stays **inert**: present,
documented, and deliberately not firing. That is the falsification rule
working as intended — the engine would rather be honestly stuck at 6977 than
coincidentally ahead on a guess.

## 6. Glossary A–Z

**Active sound** — a monster's idle/chase vocalisation; in D5, a documented
3/256-per-Chase-call RNG consumer that falsifies in isolation (§5.7).

**Attract mode** — the demo loop on the title screen; recorded ticcmds, not
video.

**Bake** — building content into the app at build time. UltraDooM's personal
flavor bakes Glenn's own WADs/music in (fail-closed bake script + manifest);
nothing commercial enters git or a public package, and there is no BYO/import
gate in the personal build.

**Blockmap** — the map's collision grid: the level divided into 128×128-unit
blocks listing which lines/things intersect each, so movement collision checks
only nearby geometry.

**Blood** — puff things spawned when hitscan wounds a target; an RNG consumer
whose exact draw form is undocumented (§5.7).

**BSP / node** — binary space partition: the tree that splits the map by
partition lines. Each **node** stores a partition line and bounding boxes for
its two subtrees; leaves are subsectors. The renderer walks it front-to-back;
the playsim uses it to find which sector a point is in. (Not to be confused
with Sovereign *Nodes*, the genealogy/game project the engine will one day
carry.)

**Codepointer** — a named action attached to a state frame (fire weapon, chase,
explode…). DeHackEd's power comes from reassigning codepointers.

**COLORMAP** — light-diminishing index-remapping tables (§3.1).

**Compat level** — declared feature standard for a map/mod: Vanilla, Boom,
MBF21, ID24 (§2.4). A contract, including quirks.

**Cosmetic** — presentation-only: audio, interpolation, palette flashes,
fuzz pattern. Cosmetic systems observe the playsim and must never affect it.

**DeHackEd** — the classic patch format (`.deh`, or embedded `DEHACKED` lump)
for modifying thing properties, states, codepointers, text and more. Boom
added BEX extensions; MBF21/DEHEXTRA extended the ranges. UltraDooM applies
patches into its registries.

**Demo** — a recorded ticcmd stream plus setup (map, skill, version). Replays
the game exactly *iff* the playsim matches the recording engine's.

**Director** — UltraDooM's built-in encounter system (engine-core, profile-
gated): spawns waves, grafts elites, escalates. Provably inert under
`VANILLA_STRICT`; the same machinery is earmarked for Sovereign genealogy
spawning.

**Drawseg** — a drawn wall segment record, used to clip sprites/masked
textures (§3.1).

**Elite** — a named, tougher variant of a monster placed at chapter finales
and Master-branch levels, with trophy tracking. Extended-profile content.

**Flavor** — a build variant. **UltraDooM flavor**: the personal campaign
build, content baked in, straight to menu. **Sovereign Nodes flavor** (later):
the standalone Sovereign game on the proven engine. Engine first proved via
UltraDooM; Sovereign Nodes game second.

**Fuzz** — partial-invisibility framebuffer effect (§3.1).

**GENMIDI** — instrument-definition lump for OPL FM synthesis (chapter 07).

**IWAD / PWAD** — Internal WAD (the base game data: Doom, Doom II, Freedoom)
vs Patch WAD (add-on content layered over an IWAD; later lumps override
earlier ones of the same name).

**Ladder** — D5 progress metric: summed survival/divergence tics across the
eight corpus demos. Currently 6977 (§5.3).

**Linedef / sidedef / sector** — map geometry primitives: a linedef is a wall
edge (with specials and flags), its sidedefs carry textures, and sectors are
the floor/ceiling regions between lines, each with heights, flats and light.

**Lump** — a named chunk inside a WAD (8-character name): a map, texture,
sound (`DS*`), music track (`D_*`), palette, or control lump (MUSINFO,
UMAPINFO…).

**MUS / MIDI** — sequenced music formats (chapter 07). MUS is DMX's compact
MIDI-like format: nine channels, 64 KiB, 140 Hz ticks.

**MUSINFO** — control lump mapping numbers to music lumps, triggered by
music-changer things in sectors (chapter 07).

**Operation** — in project usage, a bounded unit of engine work with its own
verification (a milestone lane, a D5 round, a bake). An operation is done
when its evidence says so, not when its code is written.

**PLAYPAL** — the 14×256-colour palette lump (§3.1).

**Playsim** — the deterministic simulation (§4). If it decides what happens,
it is playsim; if it only shows/sounds like what happens, it is cosmetic.

**Profile** — whole-engine stance: `VANILLA_STRICT` vs `SOVEREIGN_EXTENDED`
(§2.3).

**Registry** — typed content store (things, states, weapons, specials…)
that all content, vanilla included, registers into (§2.2).

**Seam** — a deliberate boundary where behaviour can be swapped or gated
without touching the core: the voice-bank seam (chapter 07), profile gates,
compat-level gates, the cosmetic/playsim boundary. Seams are where proofs
attach.

**Seg / subsector** — a seg is a wall segment fragment belonging to one
subsector (BSP leaf); subsectors reference their sector for floor/ceiling.

**Special** — a linedef or sector effect: door, lift, teleporter, exit,
music change… Numbered in vanilla, generalised in Boom, extended through
MBF21/ID24.

**State** — one animation/action frame of a thing or weapon: sprite, frame,
duration in tics, optional codepointer, next state.

**Thing** — any map object: monster, item, decoration, player start, music
changer. Editor number = thing type; runtime instance = mobj in classic
vocabulary.

**Tic** — one playsim step, 1/35 second. The atom of Doom time.

**Ticcmd** — one tic of player input (move, turn, buttons). Demos are ticcmd
streams; determinism is ticcmds + initial state + exact playsim.

**UMAPINFO** — ID24-era control lump declaring per-map properties (name,
music, sky, exits, episode structure) in text form, superseding hard-coded
tables for modern PWADs.

**Visplane** — a collected floor/ceiling span set sharing plane properties,
filled after walls (§3.1). Vanilla limit 128.

**WAD** — "Where's All the Data": the archive format holding lumps, with a
header and directory. IWAD/PWAD distinction above.

## 7. What would change this chapter

- D5 corpus moving off 0/8, or the ladder moving off 6977 — either rewrites §5
  and the snapshot table, and demo-sync may be claimed only then.
- The D6 laptop/device leg running: Android compile, APK install, device
  checklist. Until then every Android statement stays **untested**.
- License and CI decisions (Glenn's calls), which determine how PR #11 and
  PR #13 can land.
- Bank-B vs OPL default, director tuning, and other extended-profile defaults
  settling through play rather than design.

## Sources

- Doom community jargon (COLORMAP, PLAYPAL, DeHackEd, visplane) — <https://doomwiki.org/w/index.php?title=Doom_community_jargon&diff=next&oldid=102662>
- DeHackEd — <https://doomwiki.org/w/index.php?title=DeHackEd&stableid=464662>
- MUSINFO — <https://doomwiki.org/wiki/MUSINFO>
- MUS — <https://doomwiki.org/w/index.php?title=MUS&mobileaction=toggle_view_mobile>
- GENMIDI — <http://doomwiki.org/wiki/GENMIDI>

*Project-internal facts (milestones, heads, hashes, ladder) are from the
project record through 15–16 Dec 2026; verify PR heads live before acting.
Audio design and formats are covered in [chapter 07](07-audio-and-music.md).*
