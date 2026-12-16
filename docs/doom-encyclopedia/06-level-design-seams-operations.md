# 06 — Level Design, Seams, and Operations

> **Correction (Glenn, 16 Dec 2026 01:29 CST): "Nah, let's keep the
> director."** The director stays built-in engine-core for UltraDooM
> (wave/arsenal scaling) and later Sovereign Nodes genealogy. Any
> "director deferred to Sovereign Nodes" wording below is superseded;
> authored anchors/presets are director inputs/defaults.

> **Lock (Glenn, 16 Dec 2026): physical stitch is maximal, with vista
> windows; director kept.** Physical stitching is the default ambition
> for every join — stitch as much of the campaign into continuous
> geometry as the §6.2 ceilings allow, and fall back to a virtual seam
> only where a gate genuinely fails, the transition must stay hidden, or
> the world/sky/music break demands theatre (§8). "Wherever feasible"
> below means maximal under those gates, not "only small same-theme
> pairs." Seam design includes **vista windows**: sightlines through
> windows/openings into the next mission's space before the player
> crosses, so a stitch reads as one continuous place the player can
> already see into `[design; exact placement per join is assumed until
> the seam atlas carries it]`. The director stays built-in (banner
> above) — maximal stitching does not remove director wave redesign in
> Continuous mode.

> **Scope.** How a Doom map is put together, how Doom levels are designed,
> and how Glenn's UltraDooM MegaWar stitches 175 campaign maps plus 21
> Master Levels hidden branches into roughly thirty **Operations** without
> turning the result into either a loading-screen slideshow or one fragile
> merged lump.
>
> **Clean-room rule for this chapter.** Documentation only. No official map
> geometry, layout, texture, sprite, music, or other asset is reproduced
> here. Aggregate numbers, dimensions, counts, and design grammar may cross
> into the repo; geometry never does. Official content, where Glenn uses
> it, stays in his personal bake on his own machine.
>
> **Labels.** `[verified]` = documented format fact or a decision recorded
> in the cited local design files. `[assumed]` = a working number or
> behaviour that still needs measurement or playtesting. `[design]` =
> UltraDooM / Sovereign design, including Glenn's direction of 16 Dec 2026;
> it is not a claim about vanilla Doom.

**Siblings:** [01 — Timeline and Maps](01-timeline-and-maps.md) ·
[02 — Monsters](02-monsters.md) ·
[04 — Mechanics and Specials](04-mechanics-and-specials.md) ·
[05 — ID24 / Boom / MBF21](05-id24-boom-mbf21.md) ·
[07 — Audio and Music](07-audio-and-music.md) ·
[08 — Engine and D5 Glossary](08-engine-and-d5-glossary.md) ·
[Index](INDEX.md)

---

## 1. The MegaWar shape in one page

`[design — Glenn, 16 Dec 2026]` The campaign is **175 campaign maps**
(secret maps included) **+ 21 Master Levels branches = 196 playable
maps**, grouped into **~30 Operations** of **4–7 missions each**, cut at
natural story, theme, or world breaks. An Operation is the session unit,
the chapter-select unit, the checkpoint/toll unit, and — in Arcade /
Power Fantasy — the permadeath-lives unit. It is deliberately smaller
than a whole episode and larger than a single map: long enough to feel
like a war, short enough to finish, quit, and resume without hostage
negotiations.

`[design — Glenn, 16 Dec 2026]` The stitching is **hybrid**:

- **Physical stitch wherever feasible** — two adjacent missions merged
  into one map lump in the personal bake, exit door opening directly
  into the next mission's start, when the feasibility gates in §6 all
  pass.
- **Virtual seams for impossible or hidden transitions** — an
  engine-generated connector (blast door, elevator, airlock, hell gate,
  drop shaft, tram, intermission airlock; §7) that disguises the load
  of the next exact map, used whenever a physical stitch would break a
  ceiling, a namespace, a sky, a secret, or the evidence chain.

This supersedes the earlier either/or framing (21 large MegaMaps of 8–9
missions, virtual seams everywhere) in the 16 Dec stitching brainstorm:
Glenn chose the ~30-Operation direction and the hybrid rule. The seam
machinery from that brainstorm is unchanged; only the grouping size and
the physical/virtual decision rule moved.

`[design]` Three modes run over the same Operations, and they must not
be confused with each other:

| Mode | Per-mission start | Enemy placement | Death / restart |
|---|---|---|---|
| **Classic** | Basic Doom: pistol start / authored entry state per level, as the original game presents it | Authored placements, untouched | Per-level, classic rules |
| **Continuous** | Weapons, health, and ammo carry across seams inside an Operation; a **toll** (resource tax) applies at Operation boundaries `[assumed: exact toll table is a playtest constant]` | **Director redesigns the waves** around the carried arsenal (§11); **Hell Escalates ON** | Respawn at the last seam checkpoint |
| **Power Fantasy / Arcade** | Full arsenal is the point; carrying power is a feature, not a balance problem | Authored/default placements against the full BFG-class arsenal are acceptable here — and only here | **Permadeath lives and restarts are per Operation**: burn your lives and the Operation restarts, not the war |

The director rule deserves emphasis because it is the easiest one to get
backwards: `[design]` in Continuous, leaving default monster placements
in front of a player who arrives carrying a full late-game arsenal makes
early and mid maps into a victory lap. The director therefore re-casts
encounters for the arsenal actually carried (§11). In Power Fantasy /
Arcade that same mismatch is the fantasy being sold, so it is left
alone. In Classic there is no carried arsenal, so there is nothing to
redesign.

---

## 2. Doom map anatomy

`[verified]` A Doom map is not one blob. It is a marker lump (the map
name, e.g. an `ExMy` or `MAPxx` name) followed immediately, in order, by
a fixed sequence of data lumps: `THINGS`, `LINEDEFS`, `SIDEDEFS`,
`VERTEXES`, `SEGS`, `SSECTORS`, `NODES`, `SECTORS`, `REJECT`, and
`BLOCKMAP`. The first group is authored (or editor-generated from the
author's work); the BSP group (`SEGS`/`SSECTORS`/`NODES`), `REJECT`, and
`BLOCKMAP` are compiled by a node builder from the authored geometry.
Source: DoomWiki, "WAD" (map data lumps) —
https://doomwiki.org/w/index.php?title=WAD&stableid=208860

### 2.1 The five authored elements

`[verified]` Every Doom map, however baroque it looks in play, is built
from five element kinds. A linedef is always connected to two vertices
and has one or two sidedefs; a sidedef is always connected to one
sector; a sector has one or more sidedefs. Source: Doom Builder
documentation, "Terminology" —
https://documentation.help/Doom-Builder/terminology.html

| Element | What it is | What it carries |
|---|---|---|
| **Vertex** | A single 2D point | Integer X/Y coordinates. The base unit: everything else is built by joining vertices. |
| **Linedef** | A directed line between two vertices; every wall and every sector border is one | Start/end vertex, flags (impassable, two-sided, secret, block-monsters, …), an action **special** (door, lift, exit, teleporter, …), a **tag** naming the sector(s) it acts on, and front/back sidedef references. Direction matters: front is the right side of the line as drawn. |
| **Sidedef** | One face of a linedef | Upper, middle, and lower wall **textures**, X/Y texture offsets, and the **sector** that face belongs to. A one-sided linedef (solid wall) has only a front sidedef; a two-sided linedef (boundary between two sectors) has both. |
| **Sector** | A closed 2D area bounded by sidedefs | Floor height, ceiling height, floor flat, ceiling flat, light level, special (damage floor, secret, flicker, …), and tag. A sector is the unit of height, light, and floor behaviour — Doom's "rooms" are sectors, and a room with a step, a pit, and a raised platform is several sectors wearing one theme. |
| **Thing** | Anything that is not geometry | X/Y position, facing angle, type (player start, monster, weapon, ammo, decoration, …), and flags (skill levels, ambush/deaf, multiplayer-only, …). Things have no authored Z in the classic format; the engine drops them onto the floor (or hangs them from the ceiling) according to type. |

Three consequences follow from this anatomy, and they shape everything
later in this chapter:

1. **`[verified]` Doom is 2.5D, not true 3D.** A point on the map has
   exactly one floor height and one ceiling height, because it belongs
   to exactly one sector. There is no room-over-room in the classic
   format; "bridges" and "balconies" are sector-height tricks, mid
   textures, and (in later standards) 3D-floor extensions — see
   [05 — ID24 / Boom / MBF21](05-id24-boom-mbf21.md). Verticality in
   level design (§3) means height *differences between adjacent
   sectors*, lifts, stairs, and drops, never stacked playable space.
2. **`[verified]` Actions are wired by tag, not by reference.** A switch
   linedef does not point at a door; it carries a special and a tag, and
   every sector with that tag responds. Tags are small integers reused
   freely in every map — which is precisely why merging maps collides
   (§6).
3. **`[verified]` The map is the whole simulation unit.** Monsters,
   sector specials, sound propagation, and saves all scope to one map
   lump set. Anything that merges maps merges all of that state too.

### 2.2 The compiled structures: BSP, blockmap, REJECT

`[verified]` The engine does not render or collide against the authored
elements directly. A node builder compiles them:

- **BSP tree (`NODES`, `SSECTORS`, `SEGS`).** Binary space partitioning
  recursively splits the map with partition lines. Linedefs are cut into
  **segs** (the portion of a linedef bordering one subsector), segs are
  grouped into convex **subsectors**, and subsectors hang from the
  binary tree of **nodes**. At render time the engine walks the tree
  front-to-back from the camera, drawing subsectors nearest-first, which
  gives correct painter's-order walls and floors without a depth buffer.
  The BSP also answers "which sector is this point in?" for things,
  sound, and specials. Any structural geometry edit invalidates the
  BSP; it must be rebuilt. Source: DoomWiki, "Doom rendering engine" —
  https://doomwiki.org/w/index.php?title=Doom_rendering_engine&mobileaction=toggle_view_mobile
- **`BLOCKMAP`.** A uniform grid (128×128-unit blocks) listing which
  linedefs touch each block. Collision and hitscan queries only test
  lines in nearby blocks instead of the whole map. It is a pure
  acceleration structure: wrong blockmap, wrong collision.
- **`REJECT`.** A sector-to-sector visibility table: for each pair of
  sectors, whether anything in one can possibly see (or be alerted from)
  the other. It lets monster sight/sound checks reject most pairs
  instantly. It is optional and can be all-zeroes (everything
  potentially visible) at a performance cost — and, for stitching, a
  behavioural one: a merged map with a lazy REJECT wakes monsters
  through walls that were never meant to hear you (§6).

### 2.3 Textures, flats, and sky

`[verified]` Walls and floors use different art systems:

- **Wall textures** (on sidedefs) are composed from patches listed in
  `TEXTURE1`/`TEXTURE2` over the `PNAMES` patch list. A sidedef's upper
  texture fills the gap where the neighbouring ceiling is lower, the
  lower texture fills a floor step, and the middle texture is the wall
  itself (or, on a two-sided line, a see-through grate/curtain).
- **Flats** are the 64×64 floor/ceiling images named by sectors. Flat
  and texture namespaces are separate in vanilla; a name can exist in
  both and mean different art.
- **Sky** is a flat name (`F_SKY1` in Doom II style) with special
  meaning: a sector whose ceiling flat is the sky flat renders the
  episode/map sky texture instead of a ceiling, and walls against it
  clip in the distinctive Doom way. Which sky a map uses is campaign
  data (episode or `MAPINFO`-style assignment in later standards), not
  geometry — one more per-map property a physical stitch must somehow
  make singular (§6).

`[verified]` Vanilla static limits hover over all of this — 128
visplanes (unique floor/ceiling height+flat+light combinations visible
at once), 256 drawsegs, 128 visible sprites, a 64 KB blockmap, and
coordinate/index ceilings detailed in §6. Modern ports and the
Sovereign engine raise or remove most of them, but a map that only
works with limits removed is no longer vanilla-shaped, and that matters
for D5 evidence (§6, [08 — Engine and D5 Glossary](08-engine-and-d5-glossary.md)).
Source: DoomWiki, "Static limit" — https://doomwiki.org/wiki/Static_limit ;
"Vanilla Doom engine mapping reference" —
https://doomwiki.org/w/index.php?title=Vanilla_Doom_engine_mapping_reference&oldid=500543

---

## 3. Level design grammar

`[verified as genre practice; the specific ratios are assumed until the
metrics study in §12 lands]` Doom levels speak a grammar. A player who
has finished one episode can read any map in the war, because the same
sentences recur with different vocabulary (theme, roster, density). The
grammar has seven load-bearing parts.

### 3.1 Keys and locks

The classic structure is a **key hunt**: coloured keycards/skulls
(red, blue, yellow) gate doors of the same colour, forcing a route
through the map's branches in a designed order. Grammar rules:

- The locked door is shown (or its colour is telegraphed) *before* the
  key is found, so the player forms a goal.
- The key sits at the end of a branch that teaches or tests something —
  a new monster, a trap type, a resource decision — never as a bare
  fetch in an empty room.
- After the key, a **return trip** recontextualises known space: new
  monsters in old rooms, a shortcut opening, lights changed. Loops beat
  backtracking; a one-way drop or teleporter that lands the player near
  the locked door is the classic punctuation.
- Key count is a pacing dial: zero-key maps are sprints or arenas;
  three-key maps are expeditions. `[assumed]` Operation design should
  alternate them rather than stacking three expeditions back to back.

### 3.2 Secrets

`[verified]` A sector flagged secret counts toward the secret tally when
entered. `[design]` Grammar: secrets are **optional, telegraphed, and
never required**. The telegraph is a texture misalignment, a light
difference, a sound through a wall, an automap hint, a suspiciously
empty alcove. The reward is resources, a weapon early, a shortcut, or —
in UltraDooM — a Master Levels branch (§10). A secret that contains the
only copy of a required key is not a secret; it is a soft-lock with
extra steps. Secret density is also a difficulty valve: generous
secrets let a struggling player buy survival with curiosity.

### 3.3 Traps

The trap is Doom's signature sentence: **take the thing, the room
answers.** Monster closets open, walls lower, floors drop, lights die,
teleport ambushes arrive. Grammar rules:

- The trigger is a linedef crossed or a pickup taken; the response is
  tagged sectors and/or teleport destinations. (Specials catalogue:
  [04 — Mechanics and Specials](04-mechanics-and-specials.md).)
- A fair trap is survivable on first sight by movement: there is always
  somewhere to run that is not a corner. An unfair trap is a hitscan
  crossfire in a phone booth.
- Traps escalate across the war: closet of imps (E1) → teleporting
  revenants (Doom II) → arch-vile resurrection pressure (Plutonia).
  Roster roles are in [02 — Monsters](02-monsters.md).

### 3.4 Arenas

An arena is a sector group designed as a **combat bowl**: controlled
entries, cover pillars or height tiers, monster entry points (doors,
teleports, rising floors), and an exit that opens when the fight is
done (or that the player must fight *toward*). Grammar: arena size
scales with monster speed and projectile density; cover must break
line-of-sight, not just decorate; the player should be able to keep
moving in a loop, because Doom combat is strafing geometry. Slaughter
maps are arenas chained at high density; a boss pit is an arena with
one very large tenant.

### 3.5 Economy

`[verified as practice]` Every map is a budget: health, armour, and
ammo placed against monster hit-points placed, by skill level. Grammar:

- **Pistol-start viability** is the classic contract: the map must be
  completable from the entry state it advertises. Continuous mode
  relaxes this (you arrive rich), which is exactly why the director
  (§11) and the Operation toll exist.
- Ammo types are pacing: shells early, rockets for crowds, cells for
  the endgame. Starving one type forces weapon rotation; flooding all
  types deletes decisions.
- Health placement is a difficulty dial disguised as kindness: health
  *before* a fight is preparation, health *inside* an arena is a
  risk/reward route, health *after* is relief punctuation.
- Secrets and branches (§3.2, §10) pay in economy. Skipping them must
  never punish; finding them should be felt.

### 3.6 Pacing

A map — and, at MegaWar scale, an Operation — alternates **pressure
and release**: corridor fight → quiet key room → trap → arena → secret
breather → exit. Light level, music intensity
([07 — Audio and Music](07-audio-and-music.md)), and monster density
all ride the same curve. `[design]` The Operation is the pacing unit
Glenn actually feels: 4–7 missions should contain one opener, rising
middle missions, one set-piece or branch opportunity, and a finale
mission with a named-elite slot (§11). Two finales in a row is not
intensity; it is fatigue with better lighting.

### 3.7 Space reading

Underneath all of it: **sightlines, loops, and landmarks.** A good Doom
map can be navigated by memory because each area has a distinct height,
light, texture family, or sky exposure; because routes loop instead of
dead-ending; and because the player is regularly shown where they will
later be (a window onto the exit room, a ledge above the start). The
seam atlas (§4) records exactly the start/exit sightline data needed to
preserve this readability across a stitch.

---

## 4. The seam atlas

`[design]` The **seam atlas** is the planner's only input about official
maps, and it is the clean-room wall made concrete. It is extracted by
script — on Freedoom on the VM for pipeline development, on Glenn's
official WADs on the laptop for the personal bake — and what crosses
into the repo is **numbers and tags, never geometry**.

### 4.1 What the atlas records, per mission

| Group | Fields |
|---|---|
| **Exit room** | Exit mechanism (switch / walk-over line / secret exit), room bounds, door widths, floor/ceiling heights, light level, sky, music lump name |
| **Start room** | Player-start facing, room bounds, floor/ceiling heights, light level, first-sightline description (what the far seam door should reveal), distance to first monster contact `[assumed: measured, not eyeballed]` |
| **Economy** | Monster count and total HP by skill, ammo/health/armour totals by type, secret count, par time |
| **Theme** | Theme tag (techbase / hell / city / Io / forge / …), texture family, palette mood, sky identity |
| **Stitch headroom** | Vertex/linedef/sidedef/sector/thing counts, coordinate extents, tag range in use, special types in use — the inputs to the §6 feasibility gates |
| **Branch hooks** | Secret areas suitable for a Master branch overlay (§10), secret-exit destination if authored |

Example shape (illustrative values, not a real map):

```json
{
  "mission": "EXAMPLE-M1",
  "exit":  {"kind": "switch", "doorWidth": 64, "floor": 0, "ceil": 128,
            "light": 160, "sky": "sky1", "music": "example-track"},
  "start": {"facingDeg": 90, "floor": 0, "ceil": 96, "light": 192,
            "firstContactUnits": 512},
  "economy": {"monstersUV": 84, "monsterHpUV": 6120, "secrets": 3,
              "parSeconds": 95},
  "theme": ["techbase"],
  "headroom": {"vertices": 412, "linedefs": 530, "sidedefs": 690,
               "sectors": 96, "things": 210,
               "extentX": [-1024, 1536], "extentY": [-768, 1280],
               "maxTag": 17}
}
```

### 4.2 The wall, stated as rules

1. `[design]` Atlas output is numbers, names of lumps, and tags. No
   vertex lists, no linedef graphs, no screenshots of official maps, no
   texture/flat/sprite/music data enter the repo.
2. `[design]` The same extractor code runs on Freedoom (VM, shareable)
   and on official WADs (laptop, personal). Identical code path,
   different content zone. Prototypes are proven on Freedoom; the bake
   is proven on Glenn's machine.
3. `[design]` A repo scan gate (no geometry-shaped data, no commercial
   asset hashes) is part of acceptance, not a courtesy.
4. `[design]` Glenn curates joins from atlas data — keep / remix /
   reject, reasons recorded — the same curation loop as generated
   levels (§12).

---

## 5. Modes meet seams

`[design]` Seam behaviour is mode-aware, because the three modes (§1)
make different promises:

- **Classic:** seams are presentation only. The player still starts
  each mission in its authored entry state; the seam chamber is a
  corridor between pistol starts, and stats/intermission behave
  classically. Director off. Hell Escalates off.
- **Continuous:** carryover crosses every seam inside an Operation;
  the toll is charged at Operation boundaries; the director recomputes
  its budget at each mission entry (§11); seam crossing is the
  checkpoint. Hell Escalates ON.
- **Power Fantasy / Arcade:** carryover and full arsenal; director
  does not rebalance authored placements; lives are a per-Operation
  pool — exhaust them and the Operation restarts from its first seam,
  keeping the war's earlier Operations banked.

---

## 6. Physical stitch: feasibility and ceilings

`[verified]` Physically stitching two maps means: offset map B's
vertices so it sits beside map A, renumber B's sectors/tags/things into
A's namespace, concatenate linedefs/sidedefs, replace A's exit special
with a door into B's start room, and rebuild BSP, blockmap, and REJECT
for the merged lump. Mappers have merged maps this way for decades. It
is real, it is the most seamless join possible — the player can *see*
the next mission through the exit door — and it has hard ceilings.

### 6.1 The ceilings

| Ceiling | Limit | Why it bites a stitch |
|---|---|---|
| **Coordinates** `[verified]` | Signed 16-bit integral coordinates, −32768…32767; practical safe band is narrower (about ±16384) because fixed-point arithmetic loses precision at extremes | Two medium maps side by side already strain the band; a whole Operation in one lump blows through it. Source: https://doomwiki.org/wiki/Static_limit |
| **Indexes** `[verified]` | Vanilla signed-short fields cap vertices/linedefs/segs/sides/subsectors/nodes/sectors at 32767–32768; limit-removing interpretations read indexes unsigned, raising the cap to **65535** (65536 vertices) | Eight dense maps merged is a five-figure linedef count before the connector geometry. Even where 65535 is reachable, the merged map is no longer vanilla-shaped. Source: DoomWiki, "Seg" — https://doomwiki.org/w/index.php?title=Seg&diff=cur&oldid=85304&mobileaction=toggle_view_mobile |
| **Tag / special collisions** `[verified]` | Every map reuses tags 1…n and the same special types | Renumbering is mechanical; *proving* no switch now fires the wrong sector, no secret exit fires early, and no boss-death special (e.g. map-ending monster-death actions) triggers from the wrong mission is a per-join audit, forever |
| **Sky / music / texture collisions** `[verified]` | One map has one sky assignment and one music track; texture/flat names share a namespace per WAD | Missions with different skies or music cannot both be right inside one lump. Crossfades (§7, [07](07-audio-and-music.md)) need a seam moment a physical door does not provide |
| **BSP / monster-awake cost** `[verified mechanism; magnitude assumed until measured]` | One BSP, one blockmap, one REJECT, one thinker list for the whole merged lump | Renderer and playsim carry every mission every tic. Sound propagation and REJECT shortcuts can wake mission 6 while the player fights mission 2; every sector special in the lump is live state |
| **Save state** `[design]` | One save blob for the merged lump, or custom partial-state machinery | New failure modes either way; a corrupt save now costs an Operation, not a mission |
| **D5 evidence loss** `[design, on verified D5 rules]` | A merged map is a *new map* | Recorded demos do not replay on it, demo-sync corpus evidence does not transfer, and `VANILLA_STRICT` claims stop at the seam. See [08 — Engine and D5 Glossary](08-engine-and-d5-glossary.md) |

### 6.2 Feasibility gates — all must pass

`[design]` A join may be physically stitched only if **every** gate
passes, measured from atlas headroom data (§4), not asserted:

1. **Extent gate:** combined coordinate extents, after offsetting, sit
   inside the safe band with margin for the connector geometry.
2. **Index gate:** combined vertex/linedef/sidedef/sector/thing counts
   stay under the target profile's caps (vanilla-shaped if D5 evidence
   is to mean anything; unsigned-65535 only where Glenn accepts a
   limit-removed lump).
3. **Namespace gate:** tags, specials, and thing types renumber
   cleanly, with an automated audit proving each special still targets
   exactly its authored sectors — including boss-death and secret-exit
   specials.
4. **Sky/music gate:** both missions share sky and music identity, or
   the transition is one Glenn accepts as a hard cut at a door.
5. **Awake-cost gate:** merged thinker/sector-special count and REJECT
   quality keep per-tic cost and monster-wake behaviour inside budget
   on Moto-class hardware `[assumed budget; measured on device]`.
6. **Theme gate:** the join reads as one place — same world, compatible
   texture families, heights that a door or short original connector
   can honestly bridge.
7. **Evidence gate:** losing per-mission D5/demo evidence for these two
   missions is accepted for this join (Classic mode can still load the
   exact separate maps; the stitch is a Continuous/Arcade presentation).

`[design]` In practice the gates pass most easily for **small,
same-theme, same-sky adjacent pairs** — early techbase missions, short
city maps — and rule out most cross-world joins, most Plutonia-density
joins, and anything involving a hidden branch. That is not a failure of
the hybrid rule; that is the hybrid rule working. **Correction
(16 Dec 2026):** per Glenn's maximal-stitch lock (banner at top), that
ease gradient is not a scope limit — every join is attempted as a
physical stitch first, with vista windows where geometry allows, and a
virtual seam is the documented fallback when a gate fails, not the
default for anything larger than a small pair. The physical prototype (Freedoom
E1M1→E1M2-style pair, merged and measured) exists to put numbers on
these gates: headroom consumed by just two small maps is the evidence
for where the line sits.

`[design]` One more boundary: a physical stitch of official maps
exists **only inside Glenn's personal bake**. The merged lump is
derived from his WADs on his machine; it is never committed, shared, or
shipped in a public build. What the repo holds is the stitch *planner*,
the atlas numbers, and Freedoom prototypes.

---

## 7. Virtual seams

`[design]` A virtual seam keeps each mission as its own exact map and
makes the join theatre: an engine-generated connector chamber, built
from a small kit of **original** connector templates skinned in the
outgoing/incoming theme kits, overlaid at load time as campaign data.
Id's lumps are never edited — the same overlay rule as Master branch
secret exits (§10).

Flow: the exit switch opens a door (or starts a lift) instead of an
intermission → the player enters the seam chamber → the door closes
behind them → **the chamber is the loading screen, disguised as
architecture**, while the next mission streams in → the far door opens
onto the next start room, with carryover exactly as the mode defines
(§5). `[assumed]` Chamber length 128–256 units, door width matched to
exit/start rooms from the atlas, ceiling height and lighting lerping
from mission A to mission B, music crossfading through the dynamic
deck ([07 — Audio and Music](07-audio-and-music.md)) — ambience in the
seam, classic track punching back in on the far side.

### 7.1 Seam types

| Seam | Feel | Use where |
|---|---|---|
| **Blast door** | Exit switch → door grinds open → short corridor → next start | Techbase-to-techbase, city, TNT interiors |
| **Elevator** | Cage/lift ride, flickering lights, floor counter | Vertical theme changes, Master branch returns, No Rest for the Living |
| **Airlock** | Cycle, hiss, pressure lights | Io/TNT, Legacy of Rust, Operation boundaries |
| **Hell gate** | Portal surface, whisper audio, screen-melt-lite | Entering Hell stretches (episode turns, Doom II's Hell act, Plutonia deep) |
| **Drop shaft** | Floor opens; fall into the next start | One-way descents, secret-branch exits |
| **Tram / transport** | Moving room, sky scrolling past windows | Long theme jumps (city → Hell, Earth → Io) |
| **Intermission airlock** | Full stats, story text, toll accounting | Operation boundaries only — the one seam allowed to feel like a chapter break |

### 7.2 Streaming, checkpoints, backtracking

- **Streaming during the ride.** `[design]` The next mission loads
  while the chamber cycles. On Moto-class storage a Doom map load is
  effectively instant, so the ride length is tuned for feel (music
  breath, lighting lerp), not necessity. If a load ever runs long, the
  chamber holds — a slow elevator, never a frozen screen.
- **Checkpoint = seam.** `[design]` Crossing a seam writes the
  checkpoint/save in the existing per-mission shape. Quit anywhere;
  resume at the seam chamber facing the next door. Death in mission N
  respawns at seam N−1 (Continuous) or mission start (Classic).
- **Backtrack snapshot.** `[design]` On seam cross, the previous
  mission's exit state (sector/monster/item snapshot) is retained —
  one mission of history, bounded memory — so the player can ride back
  and re-enter it as they left it. It is a reload, not a walk, and it
  is discarded after the next seam. Honest cost, stated plainly: you
  cannot see the next start room *through* a virtual seam door before
  crossing. Portal preview (two-map render through the doorway) is a
  cosmetic stretch goal; playsim is untouched either way.
- **Tallies.** `[design]` Kills/secrets/time tally per mission, display
  as a quick overlay per seam (optional) and in full at the
  intermission airlock. Secret-exit missions become branch seams off
  their host, rejoining at the next mainline seam — one system for all
  detours, Master branches included.
- **Failure isolation.** `[design]` A broken seam breaks one join, not
  an Operation-sized lump. Fix the seam data, re-bake, done. Director
  anchors are never placed in seam chambers (§11).

---

## 8. The hybrid decision rule

`[design — Glenn, 16 Dec 2026]` For every adjacent pair of missions
(and every branch join), in order:

1. **Hidden or secret transition?** → **Virtual seam.** A Master branch
   entrance, a secret exit, a nested secret: these must stay hidden,
   optional, and returnable. Physical geometry cannot hide.
2. **World / sky / music break?** (Phobos → Deimos, Earth → Hell,
   Earth → Io, episode turns) → **Virtual seam**, type matched to the
   break (hell gate, tram, airlock). The break is story; theatre is
   the correct tool.
3. **Any §6.2 feasibility gate fails?** (extent, index, namespace,
   awake-cost, evidence) → **Virtual seam.** No forcing a stitch
   through a ceiling to prove a point.
4. **All gates pass and the join reads as one place?** → **Physical
   stitch.** The player walks through a real door into the next
   mission, sightline intact.
5. **Operation boundary?** → **Intermission airlock** (virtual) even
   if a stitch were feasible, because the boundary carries toll,
   tallies, story, and Arcade lives accounting. `[assumed: Glenn may
   exempt same-world boundaries once the feel is proven on device.]`

`[design]` The planner emits, per join: seam kind, template, skin,
checkpoint/toll flags, and the gate measurements that decided it. The
graph validator then proves every mission reachable, no branch
orphaned, no Operation without an entry and a finale. Glenn curates
the joins that matter (the first techbase door above all) from that
report.

---

## 9. Operations: grouping principles and an example grouping

### 9.1 Principles

`[design]`

1. **Natural breaks first.** Story, theme, and world breaks choose the
   cuts; the 4–7 mission band is a guardrail, not a quota. Never cut
   mid-set-piece to hit a number, and never pad an Operation past a
   world break to reach one.
2. **Secret missions ride inside their host Operation** as branch
   seams, rejoining the mainline — they do not extend the Operation's
   mainline count.
3. **Master branches distribute by host** (§10); an Operation carrying
   3–5 branches (Doom II's hunt era) is a feature, and branch-free
   Operations (Doom I, Legacy) are a different, cleaner flavour.
4. **Finale rule:** every Operation's last mission is a named-elite
   slot (§11); the great gates (Icon, Plutonia endgame, TNT endgame,
   Legacy finale) close their Operations and their wars.
5. **Difficulty is authored; felt curve is director + toll.** Maps are
   never edited to flatten them. Classic feels the authored curve raw.
6. **Session feel:** 4–7 missions is roughly a 25–45 minute run
   `[assumed; mission lengths vary by chapter]`, with a seam
   checkpoint every mission. Length is atmosphere, not punishment.

### 9.2 Example grouping — 32 Operations

`[design — example, not locked]` Splitting each 8-mission episode/act
at its midpoint or natural hinge gives 32 Operations covering all 175
campaign maps (secret maps as branches) + 21 Master branches. "~30" is
the direction; 32 is what the natural breaks honestly produce without
cutting a story break or exceeding seven mainline missions. If Glenn
wants the count nearer 30, the honest lever is accepting an 8-mission
Operation at an intact episode (No Rest for the Living, a Legacy
episode), not slicing a world break.

| # | Operation (working name) | Missions | Master branches inside | Seam in |
|---|---|---|---|---|
| 1 | E1: Hangar to Command | E1M1–E1M4 | — | Blast door |
| 2 | E1: Phobos Anomaly | E1M5–E1M8 (+E1M9) | — | Blast door |
| 3 | E2: Deimos Landing | E2M1–E2M4 | — | Hell gate |
| 4 | E2: Tower of Babel | E2M5–E2M8 (+E2M9) | — | Blast door |
| 5 | E3: Hell Keep | E3M1–E3M4 | — | Hell gate |
| 6 | E3: Dis | E3M5–E3M8 (+E3M9) | — | Hell gate |
| 7 | E4: Hell Beneath | E4M1–E4M4 | — | Hell gate |
| 8 | E4: Unto the Cruel | E4M5–E4M8 (+E4M9) | — | Hell gate |
| 9 | SIGIL: Baphomet's Trap I | E5M1–E5M4 | — | Hell gate |
| 10 | SIGIL: Baphomet's Trap II | E5M5–E5M8 (+E5M9) | — | Hell gate |
| 11 | SIGIL II: Deeper Trap I | E6M1–E6M4 | — | Hell gate |
| 12 | SIGIL II: Deeper Trap II | E6M5–E6M8 (+E6M9) | — | Hell gate |
| 13 | Doom II: Earthfall | MAP01–MAP06 | Attack, Combine, Catwalk | Blast door |
| 14 | Doom II: The Pit | MAP07–MAP12 | Fistula, Subterra, Subspace | Blast door |
| 15 | Doom II: Downtown | MAP13–MAP18 | Canyon, Garrison, Paradox | Blast door |
| 16 | Doom II: The Gate | MAP19–MAP24 | Virgil's Lead, Minos' Judgement | Elevator |
| 17 | Doom II: Icon | MAP25–MAP30 (+MAP31/32) | Nessus, Geryon, Vesperas, Mephisto's Maosoleum, Bloodsea Keep | Hell gate |
| 18 | NRFTL: Earth, Again | Levels 1–4 | Express Elevator (+ Bad Dream nested) | Elevator |
| 19 | NRFTL: Hell Mountain's Price | Levels 5–8 (+secret) | — | Elevator |
| 20 | Plutonia: Gatekeeper I | MAP01–MAP06 | — | Blast door |
| 21 | Plutonia: Gatekeeper II | MAP07–MAP12 | — | Blast door |
| 22 | Plutonia: Gatekeeper III | MAP13–MAP18 | — | Blast door |
| 23 | Plutonia: Gatekeeper IV | MAP19–MAP24 | — | Hell gate |
| 24 | Plutonia: Odyssey | MAP25–MAP30 (+MAP31/32) | Black Tower | Hell gate |
| 25 | TNT: Io Landing | MAP01–MAP06 | — | Airlock |
| 26 | TNT: Central | MAP07–MAP12 | — | Airlock |
| 27 | TNT: Processing | MAP13–MAP18 | — | Airlock |
| 28 | TNT: Titan Country | MAP19–MAP24 | Titan Manor | Airlock |
| 29 | TNT: Mount Pain | MAP25–MAP30 (+MAP31/32) | Trapped on Titan | Hell gate |
| 30 | Legacy: Vulcan Abyss I | Episode 1, maps 1–4 | — (Rust stays clean) | Airlock |
| 31 | Legacy: Vulcan Abyss II | Episode 1, maps 5–8 | — | Airlock |
| 32 | Legacy: Counterfeit Eden | Episode 2, maps 1–8 → split 1–4 / 5–8 if the 7-cap is strict `[assumed: episode hinge TBD from atlas]` | — | Hell gate |

`[design]` Arithmetic check: 12 Doom I/SIGIL Operations (54 maps incl.
secrets) + 5 Doom II (32) + 2 NRFTL (9) + 5 Plutonia (32) + 5 TNT (32)
+ Legacy (16) = **175 campaign maps**, with all **21 Master branches**
hosted as tabled. Operation 32 is flagged rather than fudged: Legacy's
second episode either runs as one 8-mission finale Operation or splits
at its internal hinge, making 33 — Glenn's feel call once atlas
pacing data exists. Campaign order and chapter identity are in
[01 — Timeline and Maps](01-timeline-and-maps.md).

---

## 10. Master Levels branches

`[verified — locked by Glenn, 14 Dec 2026]` All 21 Master Levels are
**secret branches, not a chapter**. Each hangs off a host campaign map
via a secret exit overlaid as campaign data in an existing secret area;
id's map lumps are never edited. Exiting a branch returns to the next
campaign map. Undiscovered branches unlock in chapter select after
their host chapter, marked undiscovered; completion tracks 21/21 as
the hunter's trophy. Branch completion pays in ammo/health caches and
early weapon access on return; skipping never punishes; the director
budget accounts for detour gains.

`[verified — locked]` Ground rules: hosts start in Doom II (Master
Levels are Doom II-roster maps; hiding one in E1 would break the early
weapon/monster economy); theme first, difficulty second; author series
kept together (Dr. Sleep's Dante cantos stay in sequence); scatter runs
Doom II → NRFTL → Plutonia → TNT, roughly one branch every 3–5 maps;
Legacy of Rust hosts none — the finale stays clean.

| # | Master Level | Host | Why here (short) |
|---|---|---|---|
| 1 | Attack | Doom II MAP02 | Small techbase raid; gentle first secret, teaches branches exist |
| 2 | The Combine | Doom II MAP04 | Industrial machinery matches the Focus |
| 3 | The Catwalk | Doom II MAP06 | Catwalks over crushers; the host is platforms and presses |
| 4 | The Fistula | Doom II MAP08 | Tiny puzzle-box for the tricks stretch |
| 5 | Subterra | Doom II MAP09 | Underground theme under the Pit |
| 6 | Subspace | Doom II MAP11 | Dimensional-weird off Hell leaking into Earth |
| 7 | Canyon | Doom II MAP13 | Outdoor canyon off the city maps |
| 8 | The Garrison | Doom II MAP14 | Fortress assault off the dens |
| 9 | Paradox | Doom II MAP17 | Reality-bending in the collapsing city |
| 10 | Virgil's Lead | Doom II MAP21 | Dante's guide as Hell proper begins |
| 11 | Minos' Judgement | Doom II MAP22 | Judgement among the dead |
| 12 | Nessus | Doom II MAP25 | River of boiling blood; Bloodfalls rhymes |
| 13 | Geryon | Doom II MAP26 | The ferry down the cliff; mines are the descent |
| 14 | Vesperas | Doom II MAP27 | Evening prayers in the monster condo |
| 15 | Bloodsea Keep | Doom II MAP29 | Keep on a sea of blood, penultimate Hell |
| 16 | Mephisto's Maosoleum | Doom II MAP28 | Icon head as foreshadowing, found before MAP30 |
| 17 | The Express Elevator to Hell | NRFTL Level 4 | Elevator to Hell off Hell Mountain |
| 18 | Bad Dream | *inside* Express Elevator | Original nested secret: a secret inside a secret |
| 19 | Black Tower | Plutonia MAP29 | Biggest, hardest Master Level in the hardest chapter, late |
| 20 | Titan Manor | TNT MAP20 | Flynn's puzzle manor; Io/Titan moon-base story note |
| 21 | Trapped on Titan | TNT MAP27 | Last hidden level, deep in TNT's Hell stretch |

`[design]` Seam consequence: every branch join is a **virtual seam by
rule** (§8, rule 1) — elevator or drop shaft out, elevator back —
because a branch must stay hidden, optional, and returnable. Discovery
signalling is a subtle campaign marker (a Master sigil in the host
secret) that teaches hunters what to look for without a tutorial.
Director intensity applies inside branches in Continuous (§11).

---

## 11. Director wave redesign

`[design]` The director exists to solve one problem honestly: in
Continuous mode the player arrives at mission N carrying the arsenal of
mission N−1, so authored placements — balanced for a pistol start or a
chapter-local arsenal — stop being a fight. The director **redesigns
the waves around the carried arsenal**: it keeps the map's topology,
triggers, keys, secrets, and set-piece *shape*, and re-casts who shows
up, in what composition, at what pressure. It never edits geometry,
never moves a key, and never touches Classic or Power Fantasy/Arcade
placement (§1, §5).

### 11.1 Player Power Score

`[design; weights assumed until playtested]` At each mission entry (seam
cross), the director computes a **Player Power Score (PPS)** from what
actually crossed the seam:

```text
PPS = weaponTierScore        (best weapon carried, weighted by role coverage:
                              hitscan / splash / cell / melee)
    + ammoDepthScore         (ammo carried vs. mission economy baseline, capped)
    + healthArmourScore      (health + armour, capped — arriving at 200/200
                              is strong, not invincible)
    + powerupScore           (soulsphere/megaarmour/invulnerability carried in)
    − tollAlreadyPaid        (Operation-boundary toll reduces PPS before budgeting)
```

PPS is bucketed (e.g. *lean / standard / heavy / arsenal-complete*)
rather than used raw, so small pickup differences do not swing a whole
mission's casting. `[assumed]` Bucket thresholds are playtest
constants, tuned per chapter band: a "heavy" arrival in E2 is not a
"heavy" arrival in Plutonia.

### 11.2 Budget

`[design]` Each mission has an authored baseline (atlas economy, §4:
monster HP by skill, par time, arena count). The director's **budget**
is baseline × PPS-bucket multiplier × Operation-position multiplier
(opener lighter, finale heavier) × Hell Escalates factor. Budget is
spent in monster points, where a monster's cost reflects HP, speed,
attack type, and role ([02 — Monsters](02-monsters.md)) — an arch-vile
costs more than its HP because resurrection multiplies everyone else's
HP too. Unspent budget does not bank into the next mission; the toll
and the next PPS computation are the only carryover valves.

### 11.3 Anchors

`[design]` Waves are placed at **anchors**: pre-authored (for generated
levels, §12) or atlas-derived (for campaign maps) spawn regions tied to
the map's existing triggers — trap closets, teleport destinations,
arena entries, key-grab ambush points, return-trip rooms. Rules:

- Anchors respect the authored trigger: a key-grab ambush still fires
  on the key grab; the director chooses its composition, not its
  existence.
- Nothing spawns in the player's sightline, in a seam chamber, on a
  key/exit/secret-critical tile, or inside geometry a monster cannot
  path out of.
- Anchor capacity (floor area, door widths, monster radii) caps how
  much budget one anchor may spend; overflow moves to later anchors,
  never into a single phone-booth crossfire (§3.3 fairness).
- Authored set-pieces with identity (a boss pit, a signature trap)
  keep their shape and named tenant; the director adds pressure around
  them rather than replacing them.

### 11.4 Elites and counter-composition

- **Elites** `[design]`: named-elite slots close every Operation (§9.1)
  and appear in Master branches. An elite is a roster monster with a
  name, a health/attack modifier package, and trophy accounting — a
  finale tenant, not a random stat inflation. Elite count per mission
  is capped (finale: one, plus its honour guard from budget).
- **Counter-composition** `[design]`: the director answers the carried
  arsenal's *shape*, not just its size. Rocket-heavy arrival → more
  fast closers and hitscanners that punish splash at close range.
  Cell-heavy → dispersed, teleporting, or resurrection-supported waves
  that waste BFG shots. Hitscan-heavy → projectile curtains and
  armour pressure. The counter is composition, never immunity: every
  weapon the player carried stays useful; no single weapon stays
  sufficient.
- **Hell Escalates** `[design]`: in Continuous, later Operations draw
  from a widening roster pool (earlier chapters gain late-war roles at
  capped rates), so replaying the war's opening with a full arsenal
  meets a Hell that has also escalated. Pool widening is capped per
  chapter band so E1 never becomes Plutonia with different wallpaper.

### 11.5 Caps and hard rules

`[design]` These are invariants, tested, not tuning:

1. **Never block exits.** No wave, elite, or anchor may make an exit,
   key, or required switch unreachable, and no budget spend may
   require killing everything to proceed unless the authored map
   already did (boss-death specials).
2. **Awake cap:** simultaneous awake monsters and simultaneous
   projectile sources stay under per-profile caps (performance and
   fairness on Moto-class hardware) `[assumed values; measured]`.
3. **Role caps:** summoners, arch-viles, and hitscan squads have
   per-anchor and per-mission ceilings; resurrection pressure cannot
   stack unbounded.
4. **Economy floor:** director waves drop/leave enough ammo and health
   (via placement caches at anchors) that a lean arrival is never
   soft-locked by a heavy-arrival budget. The budget assumes the PPS
   it measured; if the player spends badly, the map still feeds them.
5. **Determinism:** director decisions derive from the run seed +
   PPS bucket + mission id, recorded in the save/demo header. Same
   seed, same waves, replay-hash stable. Director off =
   `VANILLA_STRICT`-shaped authored run, hash-clean
   ([08 — Engine and D5 Glossary](08-engine-and-d5-glossary.md)).
6. **No geometry edits, ever.** If a wave cannot be cast honestly at
   the map's anchors, budget goes unspent and the shortfall is logged
   for atlas review — the map is not bent to fit the director.

---

## 12. Original level generation swarm

`[design]` Sovereign Nodes and original MegaDooM content need levels we
own. The pipeline is a swarm around a formula, behind the same
clean-room wall as the seam atlas (§4). No level generator exists yet;
this is the spec it will be built to.

### 12.1 Metrics-only clean-room wall

`[design]` Agents measure Freedoom and Glenn's lawfully-owned WADs
locally and output **aggregate statistics only**: room area/height
distributions, corridor width/length, door/key/secret spacing, monster
count and composition per 10k square units by skill, ammo/health
economy ratios, light-level histograms, verticality frequency,
loop-vs-linear topology ratios. Numbers and ratios cross the wall;
layouts, screenshots of official maps, and assets never do. Deliverable
is a metrics document reproducible by script, with a source log stating
method. This is enough to derive a generation formula in the same
design language (§3) without cloning any map.

### 12.2 Topology graph and room archetypes

`[design]` Generation is a grammar, not random soup:

1. **Chapter template:** theme, target length 6–12 minutes
   `[assumed]`, difficulty-curve slot in its Operation (§9.1 pacing).
2. **Topology graph:** start → hub → key branch A → locked gate →
   arena → optional secret branch → exit, with loops preferred over
   dead ends at the ratio the metrics study measures. The graph is
   generated and validated before any geometry exists.
3. **Room archetypes:** arena, corridor fight, sniper gallery,
   crusher/trap room, resource cache, boss pit — each parameterised
   (size band, height band, cover density, light band, anchor layout
   for §11.3). Archetypes are original templates; theme kits skin
   them.
4. **Encounter budget:** director-style points by chapter/skill,
   composition by role taxonomy (fodder / rusher / gunner / artillery
   / tank / summoner), anchors out of sightlines, never
   key/trigger-critical.
5. **Economy:** ammo/health/armour ratios from metrics;
   pistol-start viable; Continuous-aware (director covers surplus).
6. **Secrets:** 2–5 per map `[assumed band]`, telegraphed
   (§3.2), rewards never required.

The generator is **seeded and deterministic**: seed in the save/demo
header, same seed = same level, replay-safe. Output is the engine's
native ID24-shaped map format via registries
([05 — ID24 / Boom / MBF21](05-id24-boom-mbf21.md)), with WAD export for
compatibility testing, and a lightweight top-down editor for
hand-finishing. Swarm production: parallel agents each own one chapter
slot, generate candidates, validate, hand-finish the best seed, submit
as a PR with its validation report; **Glenn curates keep / remix /
reject; the swarm never merges its own levels.**

### 12.3 Validation harness

`[design]` Every generated or hand-built level passes the harness, no
exceptions, and ships only with a green report attached:

- **Reachability:** start → keys → exit path exists (graph search +
  physics sim); secrets reachable; no soft-locks (door/lift state
  search over specials).
- **Bot playthrough:** a scripted agent completes the level on skill 2
  and skill 4; death spots heat-mapped; ammo economy never negative
  on pistol start. A level the bot cannot finish is not "hard"; it is
  broken until proven otherwise.
- **Economy audit:** placed health/ammo vs. placed monster HP inside
  the metrics band for its difficulty slot; secret rewards excluded
  from the required budget.
- **Performance:** visplane/drawseg counts within vanilla-ish budgets
  (§2.3), tic cost measured, awake-monster caps (§11.5) respected by
  construction.
- **Determinism:** replay hash stable; director-off run clean;
  same-seed regeneration byte-identical.

---

## 13. Sovereign Nodes level generation from genealogy gaps

`[design]` The Sovereign Nodes game reuses this entire machinery —
Operations, seams, branches, director, generator, harness — with a
different source of topology: **the genealogy graph itself**. Where the
record has a gap, the game has a mission.

- **Gaps as objectives.** `[design]` An unverified ancestor, a missing
  probate link, an allotment whose patent chain breaks, a household
  block not yet extracted: each is a level objective in the grammar of
  §3. The "key" is the deciding record; the "locked door" is the claim
  that cannot be asserted without it; the "secret" is the collateral
  branch that pays in context, never in required proof. A level is
  completable exactly when the gap is closable from verified sources —
  the validation harness (§12.3) checks reachability in the record
  graph the same way it checks reachability in a map graph.
- **Candidate vs. verified.** `[design]` Candidate data generates
  *exploration* space (branch seams, secret areas, rumour rooms);
  only verified data generates mainline topology. A candidate that
  later verifies promotes its branch to the mainline in a regenerated
  Operation; a candidate that falsifies collapses its branch — the
  level design *is* the evidence state, which is the point.
- **Consent gates.** `[design]` Living people are sealed and
  consent-gated in the underlying system, so they are sealed in level
  space too: a Warden consent gate is a locked door with no key in
  the level, by design, and the harness must prove no route around
  it. People's data is never loot, never a secret reward, never
  generated content.
- **Archetype skins.** `[design]` The §12.2 archetypes take Sovereign
  variants — burrow pits, consent gates, parcel anchors, household
  hubs — same grammar, Sovereign roster and theme kits. Genealogy
  state selects variants; it does not invent facts to fill a room.
- **Branch machinery reuse.** `[design]` Genealogy detours hang off
  campaign maps exactly as Master branches do (§10): secret-seam in,
  elevator back, reward in context and resources, skipping never
  punished. One system, second war.
- **Clean-room wall, second face.** `[design]` What crosses into
  generated levels is structure — counts, gaps, verified relationships
  as topology — under the same discipline as §12.1: the level encodes
  *that* a link is missing and *what kind* of record would close it,
  not private record contents. Sealed material stays sealed in every
  representation, map included.

---

## 14. Acceptance and open calls

`[design]` This chapter is done when the following are measurable, not
merely written:

- [ ] Seam atlas reproducible by script on Freedoom; zero geometry in
      repo (scan gate green).
- [ ] One virtual seam walked end-to-end (exit switch → chamber →
      next start), carryover exact, checkpoint save/load bit-exact,
      replay hash stable, strict anchor unchanged with seams off.
- [ ] One physical stitch prototype merged and measured; §6 gate
      headroom reported in numbers, verdict confirmed or overturned by
      evidence.
- [ ] Planner assigns all 175 missions + 21 branches to Operations;
      every join carries seam kind + gate measurements; graph
      validation proves reachability and no orphaned branches.
- [ ] Director: PPS buckets, budget, anchors, caps verified per
      Operation boundary in Continuous; exits never blocked (test, not
      promise); deterministic replay of a director run hash-identical.
- [ ] Generator + harness: 20 seeds across 3 themes pass reachability,
      bot, economy, and determinism gates; Glenn curation loop exercised.
- [ ] Full personal bake on the laptop from Glenn's WADs; Moto walk of
      Operation 1 start-to-finale with no loading screen, menu, or
      picker breaking the war.

Open Glenn calls queued by this chapter: exact Operation count (32 as
tabled vs. an 8-mission finale Operation nearer 30); toll table values;
seam stats presentation (silent tally vs. overlay vs. intermission
only); backtrack snapshot vs. one-way war; portal preview now or
parked; Legacy episode hinge for Operation 32.

---

## Sources

Local design record (read for this chapter, not edited):

- `~/workspace/your_files/ultradoom-megamap-stitching-2026-12-16.md` —
  seam types, atlas, ceilings, prototype plan (grouping/direction
  superseded by Glenn's ~30-Operation hybrid call, §1).
- `~/workspace/your_files/master-levels-hidden-placement-2026-12-14.md` —
  locked Master branch placement (§10).
- `~/workspace/your_files/sovereign-doom-work-orders-dynamic-music-2026-12-15.md`
  — clean-room metrics wall, generation formula, validation harness
  (§12); dynamic music cross-referenced to
  [07 — Audio and Music](07-audio-and-music.md).
- `~/workspace/your_files/ultradoom-operations-hybrid-design-2026-12-16.md`
  — ~30 Operations, hybrid stitch, modes (v1).
- `~/workspace/your_files/ultradoom-operations-timeline-deathdrop-2026-12-16.md`
  — v2: timeline-faithful Operation splits/stitch codes, Master peppering
  (secret-in-secret / annex / nested / dual-door), monster-wave + arsenal
  presets with director deferred to Sovereign Nodes **[superseded —
  director kept, see banner at top]**, death-restarts-
  Operation corpse-drop retrieval mechanics, Glenn calls queued.

Web (format facts only; no geometry or assets taken):

- DoomWiki, "WAD" (map data lumps) —
  https://doomwiki.org/w/index.php?title=WAD&stableid=208860
- Doom Builder documentation, "Terminology" —
  https://documentation.help/Doom-Builder/terminology.html
- DoomWiki, "Doom rendering engine" —
  https://doomwiki.org/w/index.php?title=Doom_rendering_engine&mobileaction=toggle_view_mobile
- DoomWiki, "Static limit" — https://doomwiki.org/wiki/Static_limit
- DoomWiki, "Vanilla Doom engine mapping reference" —
  https://doomwiki.org/w/index.php?title=Vanilla_Doom_engine_mapping_reference&oldid=500543
- DoomWiki, "Seg" (index ceilings) —
  https://doomwiki.org/w/index.php?title=Seg&diff=cur&oldid=85304&mobileaction=toggle_view_mobile
