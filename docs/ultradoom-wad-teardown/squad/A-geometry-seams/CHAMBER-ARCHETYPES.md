# Virtual chamber archetypes — per boundary type

16 Dec 2026, Team A. Original connective-tissue geometry (Route B: no id
geometry copied; dimensions below are authored specs grounded in measured
native grammar — exit lines 64u wide on 25/33 maps, start clearance
median 112u, axis-dominant construction). One archetype per boundary
type; theme skins (techbase / corrupt / Hell / forge / Io) swap
textures, light, and audio, never footprint, so streaming, save, and
director semantics stay identical across the campaign.

## Shared chamber contract (all types)

- **Footprint:** entry vestibule 128×128u → chamber ≤384×256u → exit
  vestibule 128×128u. Door openings 64u wide (native exit width),
  clearance 96–128u (start-sector median 112u; never <72u).
- **Budget:** ≤24 sectors, ≤120 linedefs, ≤160 sidedefs per chamber —
  noise against Operation budgets (~4,853 linedefs Op1), so chambers
  can also serve as physical-stitch corridors unchanged.
- **Grid:** all vertices on 8u grid, translations multiples of 64u
  (flat phase), axis-aligned or 45° only (74–80% / 6–10% native split).
- **Semantics:** crossing the chamber midpoint = mission boundary:
  checkpoint snapshot, director budget reset, toll accounting (Operation
  boundaries), music restart line (direction-aware), corpse-drop timer
  pause. No director spawns inside, no pickups except authored
  re-arm on Master/secret returns, no monsters ever.
- **Streaming:** next mission loads during the ride/cycle; far door
  opens only when load completes AND minimum ride time elapsed
  (masking), never before. Backtrack = snapshot reload, stated honestly
  in UI; chamber itself is always re-enterable from the entry side
  until midpoint crossing.
- **Accessibility/feel:** ride/cycle 3–6 s default, skippable after
  first traversal per boundary (hold-to-skip, never auto-skip first
  time — the chamber is where story cards live); no fall damage, no
  crushers, light ≥112 in vestibules (readability floor), subtitles
  for cycle audio cues.
- **Acceptance (each archetype):** replay hash stable across crossing;
  save mid-chamber loads to entry vestibule; director budget unchanged
  by chamber time; 100 crossings, zero soft-locks; load of largest
  next-mission (E4M9-class, 1,644 linedefs) completes inside ride time
  on Moto G 2025 or ride extends gracefully with diegetic hold.

## Archetypes

### 1. blast-door — intra-episode techbase/city (atlas 42 rows; E1–E4: 12)
Exit switch → 64u blast door grinds open (1.2 s, light strip amber→green)
→ 256u corridor with window slits (sky glimpse, no preview geometry) →
far door opens on next start room. Floor delta absorbed by two 24u
steps max; larger deltas route to elevator variant. Also the
physical-stitch corridor form: same footprint grafted between merged
maps, doors become ordinary door specials, midpoint line becomes the
music-restart/director-boundary trigger. Variants: clean (E1), corrupt
(E2: flicker, one dead light strip, distant whisper layer), starport.

### 2. elevator — vertical / secret rejoin (atlas 18; E1–E4: 4, all secret rejoins)
Cage lift 128×128u, travel authored 128–384u (measured rejoin Δfloor:
+40, 0, −72, −240 — chamber travel is fiction, not the delta; pick
travel for ride time, 64u/s). Floor counter, cable sway audio, light
flicker at midpoint where the snapshot fires. Secret rejoins arrive
*below/above* the host map's expected route — far door opens into a
vestibule that merges with the normal path, never behind a key door
(anti-softlock: rejoin must not require the key the secret skipped).

### 3. airlock — Io/TNT, forge, Operation boundaries (atlas 24; E1–E4: 0)
Two-door cycle: entry door seals, pressure hiss 2.5 s, lights cycle
red→amber→green, suit/radsuit check fiction, far door opens. The
Operation-boundary form adds toll accounting UI in-world (manifest
screen: weapons carried, heavy ammo scaled, health/armor reset) —
numbers diegetic, confirm to proceed, no menu. Never used inside an
Operation (would dilute the boundary signal).

### 4. hell-gate — Hell stretches (atlas 64; E1–E4: 12, all E3/E4 intra)
Portal surface in a 192u-wide gate frame, whisper audio bed, melt-lite
transition (palette melt ≤0.8 s) at midpoint. No door machinery:
crossing is walking through. Gate frame geometry telegraphs depth —
E3 gates stone/iron, E4 gates flesh/bone growth on same footprint,
SIGIL gates sigil-carved. Director note: gate chambers are the one
type where a *scripted* scare (sound, light dip, no spawn) is allowed;
budget-free, once per boundary, never on backtrack reload.

### 5. drop-shaft — secret entrances (atlas 15; E1–E4: 4)
Floor panel opens (or fake wall + drop), 192–320u fall into cushion
sector (no fall damage by design; landing light pool + secret-found
sting). One-way by fiction; return is the elevator rejoin, which is
why secret pairs are drop+elevator in every E1–E4 case. Entrance must
be discoverable-but-hidden: sigil/scar language per Master placement,
never automap-visible before discovery, secret count increments at
shaft midpoint (not landing — death mid-fall cannot eat the secret).

### 6. tram — long theme jumps (atlas 0 assigned; available)
Moving room 384×192u, sky scrolling past windows, 6–10 s ride, story
card + toll manifest on interior screen. Currently unassigned because
every long jump is a chapter boundary taking intermission. Kept specced
for Glenn's tram-vs-intermission call (e.g. Plutonia→TNT Earth→Io
walked instead of tallied). Streaming budget is the generous one —
use for the largest mission loads if adopted.

### 7. intermission — chapter boundaries (atlas 11; E1–E4: 3)
Full stats + story text + toll accounting, entered through a short
airlock/hell-gate vestibule so the world-break has a door, not a cut.
Boss-death exits (E1M8/E2M8/E3M8 have no exit linedef — measured) fade
from arena to vestibule; never graft geometry onto a boss arena.
Chapter select unlock fires here; corpse-drop clears here (new
Operation, new corpse rules).

### 8. secret (Master/branch entrances — sub-taxonomy)
Not a chamber but an entrance language layered on drop-shaft/elevator/
blast-door: `secret-exit` (second-layer trigger in host secret area),
`built-on-wing` (2–4 authored rooms grafted via secret area, re-arm to
expected loadout, teaches branch gimmick), `dual-door` (way-onward door
always open; Master door starts trial; fail returns poorer, never
dead-ended), `nested-secret-in-master` (Bad Dream pattern). All return
via elevator to next campaign map. Death scope (branch vs host
Operation restart) remains Glenn's call; chamber contract supports
either (snapshot point moves, geometry doesn't).

## Boundary-type assignment, E1–E4 (measured set)

| Seam type | B001–B035 count | Where |
|---|---:|---|
| blast-door | 12 | E1 intra (6, physical form) + E2 intra (6, virtual) |
| hell-gate | 12 | E3 intra (6) + E4 intra (6) |
| drop-shaft | 4 | secret entrances B003/B014/B024/B029 |
| elevator | 4 | secret rejoins B004/B015/B025/B030 |
| intermission | 3 | chapter B009/B018/B027 |
| airlock / tram / secret-Master | 0 | later chapters / Master hosts |

If Glenn expands the physical set into E2, its 6 blast-doors convert to
physical-corridor form with no archetype change — that convertibility
is the point of the shared contract.
