# 04 — Mechanics and Specials: The Vanilla Playsim

*UltraDooM Doom Encyclopedia. Siblings: [Index](INDEX.md) ·
[01 Timeline and Maps](01-timeline-and-maps.md) ·
[02 Monsters](02-monsters.md) ·
[03 Weapons and Items](03-weapons-and-items.md) ·
[05 ID24, Boom and MBF21](05-id24-boom-mbf21.md) ·
[06 Level Design, Seams and Operations](06-level-design-seams-operations.md) ·
[08 Engine and D5 Glossary](08-engine-and-d5-glossary.md) ·
[09 Sources and Clean Room](09-sources-and-clean-room.md).*

This chapter describes the classic Doom playsimulation — the deterministic
machine UltraDooM reimplements in pure Kotlin under the **VANILLA_STRICT**
profile, and extends, only behind compat gates, under
**SOVEREIGN_EXTENDED**. Compat levels referenced throughout are `VANILLA`,
`BOOM`, `MBF21`, and `ID24` (see
[05](05-id24-boom-mbf21.md)); everything in this chapter is the `VANILLA`
baseline unless a section says otherwise.

**Evidence labels.** Every load-bearing claim carries one of three labels:
**[Verified]** — documented in a cited public specification or reference;
**[Assumed]** — the working interpretation UltraDooM builds against, not yet
proven by a passing test; **[Undocumented]** — no public spec settles it, so
it is an open question for the D5 demo-sync work, not a fact. The D5 strict
demo-sync corpus currently stands at **0/8** (eight Freedoom demos), so no
claim in this chapter should be read as "proven by demo sync" until that
corpus passes; see [08](08-engine-and-d5-glossary.md).

**Clean-room note.** This is documentation and specification prose only. No
source code listings, no GPL code, and no reproduced data tables appear here.
Behaviour is described in words and numbers so it can be implemented from
this text plus the cited specs. See
[09](09-sources-and-clean-room.md) for the sourcing rules.

## 1. The tic: 35 Hz, fixed point, determinism

[Verified] The playsim advances in discrete **tics at 35 tics per second**.
Rendering may interpolate or run faster, but simulation state only changes
on tic boundaries. All positions, momenta, and heights are **16.16 fixed
point** (a signed 32-bit integer whose low 16 bits are the fraction; one map
unit = 65536). Angles are full-circle binary fractions (2^32 units per
revolution), and trigonometry comes from lookup tables, not floating point.
That combination — integer arithmetic, table trig, a fixed RNG sequence,
and input-only recording — is what makes demo playback and lockstep
multiplayer possible at all: two engines fed the same inputs must produce
bit-identical state, forever, or they desync.

Consequences UltraDooM treats as law in VANILLA_STRICT:

- No floating point anywhere in the playsim. A single `Float` rounding
  difference is a desync waiting for a long enough demo.
- Iteration order over things, sectors, and thinkers is part of the spec,
  even where no document says so [Assumed]. If two monsters act on the same
  tic, the order they act in decides who draws RNG first.
- Anything cosmetic (screen wipe, status-bar face, sound pitch) must draw
  from the cosmetic RNG stream, never the playsim stream (§4).

## 2. Ticcmds and the demo format

[Verified] Player input reaches the playsim as one **ticcmd** per player per
tic. A ticcmd carries a forward-move value, a side-move value, a turn
(angle delta), and a button byte (attack, use, weapon-change bits). Values
are small signed bytes in the recorded form; forward/side move nominally
range to ±50 for running (see straferunning, §3).

[Verified] A **demo** is a header followed by a stream of ticcmds — nothing
else. The classic format has a 13-byte header: demo version, skill level,
episode, map, deathmatch flag, respawn flag, fast-monsters flag,
no-monsters flag, the recording player's number, and one in-game flag per
player (four players maximum). After the header, each tic contributes
**4 bytes per player in game**: forward move, side move, the high byte of
the turn value (with a +128 bias applied before truncation), and buttons. A
single byte `0x80` marks the end. One player therefore records at
4 × 35 = 140 bytes per second.

Three details matter for a clean-room implementation:

1. **The turn is truncated.** Only the high byte of the turn survives
   recording, so playback turning is coarser than live mouse turning. The
   engine must apply the same truncation when recording and the same
   reconstruction when playing, or recorded and live runs diverge
   [Verified as format; exact reconstruction rounding Assumed].
2. **The header is the whole setup.** Skill, episode/map, and the
   respawn/fast/no-monsters flags come from the header, not from menus.
   Demo playback that consults current settings is wrong.
3. **No state is stored.** A demo is a proof obligation: replaying it must
   regenerate every monster decision, damage roll, and door timing from
   inputs alone. That is why the D5 corpus (0/8) is the strictest test
   UltraDooM has — a demo that stays in sync for minutes has exercised
   movement, collision, AI, RNG ordering, and specials simultaneously.

[Assumed] UltraDooM records and plays the classic format in VANILLA_STRICT.
Extended demo formats (per-compat-level headers, longer ticcmds) belong to
SOVEREIGN_EXTENDED and must never be written for a `VANILLA` session, so a
strict demo stays readable by any vanilla-faithful engine.

## 3. Player movement constants

[Verified] Movement is thrust-and-friction, not direct velocity control.
Each tic the player is on the ground, input adds thrust: forward and side
move values are each multiplied by **2048** (1/32 of a map unit per tic per
move step, in 16.16 terms) and applied along the facing angle and the
perpendicular respectively. Air control is absent in the classic sense —
thrust applies when grounded; airborne momentum simply persists under
gravity.

[Verified] Ground friction multiplies momentum by **0xE800** in 16.16
(59392/65536 ≈ 0.906) per tic, with a low-speed cutoff that zeroes momentum
below a small threshold so the player actually stops instead of creeping.
Terminal run speed is the equilibrium of thrust 50 × 2048 against that
friction, roughly 16–17 units per tic. Because forward and side thrust are
capped **separately** at 50, combining them exceeds the nominal cap:

- **SR40** — run forward (50) plus one strafe input (40): speed
  √(50² + 40²) ≈ 64 in input terms, at an angle to facing.
- **SR50** — run forward (50) plus two stacked strafe inputs reaching the
  50 cap: √(50² + 50²) ≈ 70.7, about 141% of run-forward speed, 45° off
  facing, and classically impossible to turn during, because the turn input
  is being consumed as the second strafe. Mouse strafing can reach the
  same cap directly [Verified].

[Verified] **Wallrunning**: sliding along certain walls (classically
north- and east-facing walls, an artefact of how the slide projection
rounds) adds thrust instead of merely preserving it, producing the fastest
speeds in the game. It is emergent arithmetic, not a designed feature —
which is exactly why VANILLA_STRICT must reproduce the arithmetic rather
than special-case the phenomenon. An implementation that "fixes" sliding
rounding silently deletes wallrunning and desyncs any demo that uses it.

[Verified] **Half-steps**: a single tic's momentum can exceed what collision
can safely test in one move, so large moves are split — the mover attempts
half the displacement, then the other half, recursively if needed. The
split points are observable behaviour: they decide which linedefs get
crossed (and therefore which walkover triggers fire) on a fast tic, and
where a sliding player ends up. Reproducing the split rule exactly is
[Assumed] pending D5; reproducing *some* split is not optional, because
without it fast things tunnel through walls the original would have hit.

Vertical movement is simpler: gravity accelerates falling things each tic,
landing snaps to the floor height under the thing's footprint (§5), and
there is no jump in vanilla. Step-up is handled by collision, not by the
player (§5).

## 4. Random numbers: table, streams, and open questions

[Verified] Vanilla randomness is a **fixed 256-byte table** walked by index.
Each draw advances the index by one (wrapping at 256) and returns that
table byte, 0–255. The table is not a permutation — values repeat with
uneven frequency — and it is not reproduced in this encyclopedia; an
implementation must take it from a legitimate specification source under
the clean-room rules in [09](09-sources-and-clean-room.md), not from memory
or from GPL source. Both indices reset to zero at level setup, and because
the index advances *before* the read, the first draw after a reset is the
table's second entry, not its first.

[Verified] There are **two streams over the one table**, with independent
indices:

- The **playsim stream** feeds everything that affects game state: damage
  rolls, monster decisions, pain chances, spread, respawn timing.
- The **cosmetic stream** feeds presentation only: screen wipe, sound pitch
  variation, intermission animation, status-bar behaviour.

Mixing them is a desync: a cosmetic draw from the playsim stream shifts
every subsequent damage roll in the level. Conversely, a playsim draw taken
from the cosmetic stream makes outcomes depend on presentation settings.

[Verified, with a warning] A **linear congruential generator (LCG)** is
documented in later community specifications and used by some extended
compat levels as a replacement or supplement RNG. It is **not** the vanilla
generator. Any compat level that substitutes an LCG changes every random
outcome and therefore cannot play vanilla demos; in UltraDooM an LCG, if
present at all, lives strictly behind `BOOM`-or-higher gating and is inert
in `VANILLA` (the inertness argument is developed in
[05](05-id24-boom-mbf21.md)).

[Undocumented] Two draw sites are not settled by the public specs this
chapter relies on, and are flagged here rather than guessed:

- **Blood spawning** — whether (and how many) playsim draws a blood puff
  consumes, and whether that depends on damage amount or thing type.
- **Monster active sounds** — whether the periodic "active" growl a chasing
  monster makes draws from the playsim stream, the cosmetic stream, or
  both, and on what cadence.

Both are exactly the kind of one-draw discrepancy that leaves a demo in sync
for thirty seconds and then diverges it. They stay [Undocumented] until a
spec citation or a D5 demo isolates them; UltraDooM must not paper over
them with a plausible choice presented as fact.

## 5. Collision: footprints, blockmap, sliding, steps

[Verified] A thing is not a point. It has a **radius**, and collision uses
the square **bounding-box footprint** of side 2 × radius centred on the
thing. For a candidate position, the engine computes, over every sector the
footprint overlaps, the highest floor and the lowest ceiling the footprint
would touch. The move is legal only if the thing fits between that floor
and ceiling (height check), the floor is not more than a **step height of
24 units** above the thing's current floor (step-up check), and — for
monsters, not the player — the floor does not drop away by more than the
allowed dropoff, which is why monsters will not walk off ledges the player
can drop from. The 24-unit step is why stairs are built in 24-or-less
rises and why a 25-unit ledge is a wall.

[Verified] Broad-phase lookup uses the **blockmap**: the map is divided
into 128 × 128-unit cells, each listing the linedefs and things that touch
it. A move only tests lines and things in the cells the footprint crosses.
The blockmap is generated data (built by the node builder, stored in the
map), and its cell-boundary quirks are behaviour: a thing exactly on a cell
edge may or may not be tested against a neighbour, and vanilla-faithful
engines reproduce the original cell assignment, including its off-by-one
character at boundaries [Assumed in detail].

[Verified] When a move is blocked, the engine **slides**: it retries with
only the x component, only the y component, and/or the momentum projected
along the blocking line, depending on what blocked it. Sliding is what lets
the player glide along walls instead of sticking to them, and its exact
projection arithmetic is the root of wallrunning (§3). Thing-versus-thing
collision is footprint overlap with height overlap; solid things block,
non-solid things (pickups, corpses, decorations flagged non-solid) do not,
and projectiles use their own smaller radius and die on contact (§8).

[Assumed] Teleporting, spawning, and respawning run the same footprint
legality test at the destination; a destination that fails (occupied,
too low a ceiling) makes the teleport fail or the spawn not happen, rather
than forcing overlap. The precise failure behaviour per special is part of
the specials audit (§9).

## 6. Monster AI

Monster behaviour is a state machine (see [02](02-monsters.md) for the
per-monster tables); this section covers the shared machinery.

**Looking.** [Verified] An idle monster periodically checks for a target:
it must have line of sight to a player (or hear one, below), within its
field of view for the sight check, and the sight line must not be blocked
by a one-sided line or a closed door. On acquiring a target it plays its
see-sound, enters its chase states, and its **reaction time** — classically
**8 tics** — must count down before it may attack, which is the brief
grace period between a monster noticing you and firing.

**Chasing.** [Verified] Chase movement is grid-directional: the monster
picks one of eight compass directions toward its target, moves at its speed
for a run of steps governed by a **move count**, then re-evaluates. When
blocked, or when the move count expires, it chooses a new direction,
preferring directions that close distance, with a random component in the
tie-breaking and in how long it persists. **Direction persistence** is the
visible result: monsters do not pathfind, they commit to a heading, bump
into geometry, slide, and re-choose — the familiar herding behaviour around
pillars and doorways. Flying monsters add vertical pursuit toward the
target's height; ground monsters are bound by the same step/dropoff rules
as §5, which is why a 25-unit ledge pens them in.

**Sound propagation.** [Verified] Player weapon fire (and certain other
noises) wakes monsters by **sector flood**: the sound spreads from the
player's sector through two-sided lines into neighbouring sectors,
marking them as sound-reached, until it has crossed **two sound-blocking
lines**, which stop it. A monster in a reached sector wakes and targets
the player even without line of sight. One sound-blocking line muffles;
two stop. Doors matter because a closed door sector still passes sound
unless its lines are flagged blocking.

**Ambush.** [Verified] A thing flagged **ambush** (deaf) ignores sound
entirely and wakes only on sight. Ambush monsters behind a door stay put
through a firefight on the other side until they see the player.

**Infighting.** [Verified] When a monster is damaged by another monster, it
may switch its target to its attacker — with a **threshold** counter that
prevents instant, constant retargeting: after switching, the monster
commits to the new target for a while before it can be stolen again.
Same-species damage classically does not provoke infighting (imps do not
turn on imps for a stray fireball), with specific exceptions documented
per-monster in [02](02-monsters.md). Player damage always re-targets the
monster onto the player, threshold notwithstanding [Assumed in edge cases].

**Pain and just-hit.** [Verified] Damage rolls against the monster's
**pain chance**; success interrupts it into its pain state, cancelling the
attack in progress. Separately, a **just-hit** flag is set when a monster
takes damage and influences its next chase decision — classically making
it more likely to close to melee or to change direction rather than stand
and trade shots. The exact interaction of just-hit with move count is
[Assumed] in detail.

**Missile probability.** [Verified] A chasing monster with a ranged attack
decides to fire based on distance, line of sight, reaction time having
expired, and a random draw: the farther the target, the lower the chance
per decision point, down to a floor; very close targets may suppress the
ranged attack in favour of melee for monsters that have one. This is a
playsim RNG draw (§4), so its cadence — how often the question is asked —
is as sync-critical as the probability itself.

## 7. (Reserved numbering note)

Sections continue below; numbering is stable for cross-references from
sibling chapters, so gaps are kept rather than renumbered.

## 8. Hitscan, projectiles, and autoaim

[Verified] **Hitscan** attacks (pistol, shotgun, chaingun, and monster
bullet attacks; see [03](03-weapons-and-items.md)) resolve instantly along
a ray. Each pellet draws spread from the playsim RNG and damage of the form
5 × (draw mod 3 + 1) — 5, 10, or 15 — for player bullets. The ray stops at
the first thing or wall it intersects, using the same footprint and
line-intersection rules as movement; a puff or blood spawn marks the impact
(and see the undocumented blood-draw question in §4).

[Verified] **Autoaim** is vertical, not horizontal: the engine searches a
small range of vertical slopes for a shootable thing near the crosshair
line and snaps the shot's slope to it, which is why you can hit monsters
above and below you without looking up or down — vanilla has no freelook.
Horizontal aim is exactly where you point. The slope search order and its
range limits are behaviour [Assumed in detail]: they decide which of two
stacked monsters eats a shotgun blast.

[Verified] **Projectiles** (fireballs, rockets, plasma, BFG tracers'
parent projectile) are things: they move each tic at their speed, collide
by footprint, and on impact apply direct damage and, for explosive types,
**splash damage** falling off with distance from the blast centre, blocked
by line of sight to the centre. A projectile's owner is remembered so it
does not immediately collide with its shooter and so infighting credit
(§6) goes to the right monster.

## 9. Linedef specials, vanilla 1–137

[Verified] A linedef carries a **special** (type) number and a **tag**; the
special says what happens, the tag says which sectors it happens to (tag 0
means the sector on the line's back side, for manual doors and the like).
Vanilla specials occupy **1–137** (with gaps). Trigger classes are encoded
in the number itself, in the traditional notation: **W** walkover,
**S** switch (use), **G** gun (shot), **P** push/manual door; **1**
one-time, **R** repeatable — so W1, WR, S1, SR, G1, GR, P1, PR. The full
table is in the cited references; the categories are:

| Category | What it does | Examples |
|---|---|---|
| Doors | Open/close/lock door sectors (§10) | 1 (DR), 26–28, 31–34 (locked), 117 (fast DR) |
| Floors | Raise/lower floors to neighbour-derived heights | 5, 15, 18–24, 30, 36–38, 45, 47, 55–65, 68–70 |
| Ceilings / crushers | Lower ceilings; crushers cycle and damage | 6, 25, 44, 49, 72, 73, 77 |
| Lifts | Lower-then-raise platforms (§10) | 10 (W1), 21 (S1), 62 (SR), 88 (WR) |
| Stairs | Raise a staircase of sectors step by step | 7, 8, 100, 127 |
| Donut | Lower a ring, raise the centre (§10) | 9 |
| Teleports | Move the crosser to a teleport destination thing | 39 (W1), 97 (WR), 125/126 (monster-only) |
| Exits | End the level, normal or secret | 11, 51 (secret), 52, 124 |
| Lighting | Set/blink/flicker tagged sector light | 12, 13, 17, 35, 79–81, 104 |
| Texture/type change | Copy floor texture and/or sector type from a neighbour | 15, 24, 30, 37, 45 (overlapping floor specials) |
| Scrolling | Scroll a wall texture | 48 |
| Boss / misc | Level-specific triggers (e.g. tag-666/667 style actions are hardcoded per map, not specials) | — |

> **Correction (16 Dec 2026):** exit special **124** was missing from the
> table above and is now listed with the exits. **[verified from census
> usage]** 124 occurs in maps as an exit special; **[assumed]** its exact
> semantics (trigger class, normal vs secret destination) are not
> asserted here — audit it against the linedef-type reference and census
> usage before hardcoding behaviour. Do not treat 11/51/52 as the
> complete vanilla exit set.

[Assumed] Category boundaries above are a teaching grouping, not a spec
artefact; several numbers combine a floor move with a texture/type change.
The authoritative per-number semantics are the linedef-type reference cited
below, and UltraDooM's specials table must be audited against it number by
number. Any number in 1–137 that vanilla leaves undefined must be inert in
`VANILLA` — not borrowed for Sovereign use (see the reserved-range rules in
[05](05-id24-boom-mbf21.md)).

**Switches and use.** [Verified] The use action casts a short ray from the
player, range **64 units**, and activates the first usable line it crosses
(switch specials, manual doors). If the first special line found is not
usable from this side, or a nearer line blocks, nothing happens — the
classic "pressing use against a wall of switches" behaviour. Switch lines
swap their texture to the "on" variant and, for repeatable switches, swap
back after a delay; one-time switches stay on. Locked doors check the
matching key (card vs skull are distinct in the specials that distinguish
them) and play the locked sound / show the message instead of opening.

## 10. Sector movers: doors, lifts, crushers, stairs, donut, teleports

[Verified] All sector motion is a **thinker** attached to a sector: each
tic it moves the floor or ceiling by its speed toward a target height,
handles waiting and reversing, and can be blocked by things standing in
the way. A sector has at most one floor thinker and one ceiling thinker in
vanilla; triggering a second action on a busy sector is ignored or replaces
according to the special — behaviour mappers rely on and engines must match
[Assumed in detail].

- **Doors** are ceiling movers: open raises the ceiling to 4 units below the
  lowest neighbouring ceiling; close lowers it to the floor. Standard door
  waits about 4 seconds before closing; fast doors move at double speed.
  A closing door that hits a thing reopens (unless it is a crusher-style or
  locked variant). Manual (P) doors act on the sector behind the line.
- **Lifts** lower the floor to the lowest neighbouring floor (or a defined
  target), wait about 3 seconds, then raise back. A lift blocked on the way
  up waits rather than crushing [Assumed per variant].
- **Crushers** are ceilings that lower to near the floor, damaging things
  they press (damage per tic while in contact, with the classic
  slow-down-on-contact for some types), then raise and repeat until stopped
  by a stop special. Silent crushers are a Boom extension, not vanilla
  ([05](05-id24-boom-mbf21.md)).
- **Stairs** raise a chain of sectors: starting from the tagged sector,
  each successive sector sharing the stair texture pattern rises one step
  higher (8 units per step for the standard types, 16 for the fast/steep
  variant), building the staircase over time rather than instantly.
- **Donut** (special 9): the tagged sector is the outer ring; its floor
  lowers to the lowest neighbouring floor while the inner sector (the one
  enclosed by the ring) rises to the highest neighbouring floor, with
  texture/type changes so the result looks like a platform rising out of a
  pit.
- **Teleports** move the crossing thing to the teleport-destination thing
  in a sector with the matching tag, preserving or setting facing per the
  destination, zeroing momentum classically, and spawning teleport fog at
  both ends. Monster-only variants (125/126) ignore the player. A blocked
  destination fails the teleport (§5) [Assumed].

## 11. Sector specials

[Verified] A sector's **type** field gives it standing behaviour independent
of any linedef: light effects (random blink, timed blink, flicker,
oscillation, synchronised variants), damaging floors (5, 10, or 20 damage
per second classically, applied on a per-second cadence while standing in
the sector, halved on the lowest skill, and negated by the radiation suit
for the weaker types), the **secret** flag (type 9), and the timed door
types (close after 30 seconds; open after 5 minutes). Linedef specials can
copy a sector type onto another sector or clear it, which is how a bridge
rising out of nukage stops damaging you. The vanilla type list is short
(0–17 with gaps); Boom generalises it into bit fields
([05](05-id24-boom-mbf21.md)).

**Secrets.** [Verified] Entering a secret sector marks it found once; the
intermission reports found/total. The secret is credited on entry, not on
exit, and a secret sector you merely see through a window does not count.

## 12. Intermission, nightmare, fast monsters

[Verified] **Intermission** tallies kills, items, and secrets as percentages
of the level totals, plus time against par. Totals are counted at level
start from placed things (with skill filtering applied); respawned monsters
do not increase the kill total beyond the original count in the classic
accounting [Assumed in edge cases]. Intermission animation draws from the
cosmetic RNG stream (§4) and must never touch the playsim stream — a demo
that continues into the next level depends on it.

[Verified] **Nightmare** skill combines: monsters respawn after a delay at
their spawn points (with teleport fog, and not if the spot is blocked),
monsters are fast (below), and ammo pickups give double. **Fast monsters**
(the `-fast` flag, also settable per-demo in the header, §2) shorten monster
state durations — classically halving many chase/attack frame times and
doubling projectile speed for the affected types — without changing damage.
Both flags live in the demo header, so playback must honour the header's
values, not the menu's.

## 13. Save format note

[Verified in outline] A vanilla save is a serialised snapshot of playsim
state — players, things, sector heights and types, thinkers, level time —
tagged with a version string, not an input recording. It is therefore
*not* interchangeable with a demo: a save resumes state, a demo re-derives
it. [Assumed] UltraDooM writes its own versioned save format under
SOVEREIGN_EXTENDED rules and does not promise byte compatibility with
vanilla saves; what it must promise is that loading a save restores the RNG
indices and thinker state exactly, or the resumed game is a different game.
Save compatibility across compat levels (a `BOOM` save loaded as `VANILLA`)
is refused rather than approximated [Assumed as policy].

## 14. What VANILLA_STRICT forbids

For the avoidance of doubt, in VANILLA_STRICT / `VANILLA` compat:

- No LCG substitution, no extra RNG draws, no cosmetic draws from the
  playsim stream (§4).
- No freelook, no jumping, no air control, no "fixed" sliding (§3).
- No Boom/MBF21/ID24 specials, sector bit-fields, or thing types; undefined
  vanilla numbers stay inert (§9, [05](05-id24-boom-mbf21.md)).
- No extended demo or save formats (§2, §13).
- Display is 320×200-class presentation; higher resolutions and widescreen
  are SOVEREIGN_EXTENDED presentation choices and must not feed back into
  playsim decisions such as autoaim or sight checks ([05](05-id24-boom-mbf21.md)).

## Sources

- Doom Wiki, "Linedef type" — vanilla specials 1–137, trigger classes,
  Boom generalised ranges: https://doomwiki.org/wiki/Linedef_type
- Doom Wiki, "Straferunning" — SR40/SR50, wallrunning context:
  https://doomwiki.org/w/index.php?title=Straferunning&oldid=489661
- Matt Fell, *The Unofficial Doom Specs* (v1.666, 1994) — WAD/level format,
  linedefs, sectors, blockmap: https://ruinworld.sourceforge.net/notes/dmsp1666.html
- MBF21 specification (for the LCG/extended-compat contrast in §4):
  https://github.com/doom-cross-port-collab/mbf21/blob/master/docs/spec.md
- Doom Wiki, "ID24" (baseline feature set this chapter is the vanilla floor
  of): https://doomwiki.org/wiki/ID24

*Next: [05 ID24, Boom and MBF21](05-id24-boom-mbf21.md) — everything built
on top of this baseline, and the gates that keep it from leaking into it.*
