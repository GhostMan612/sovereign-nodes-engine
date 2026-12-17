# Agent Eyes for UltraDooM — spec + working proof

## Answer in one line
Agents get eyes three ways at once: **pixels** (engine frame PNG), **map**
(top-down automap with player/monsters/keys/exit), and **semantics**
(JSON state: visible monsters with distance/bearing, nearest key/door/exit
bearings, health/kills/pos). A multimodal agent reads one contact-sheet
image per interval; a text-only agent reads the JSONL. Neither needs to
guess from logs alone.

## Proof (built + run, UD01 "Cold Open" bot walk, 1925 tics, 18/18 kills)
- `eyes.py` — standalone, no clone/main edits. Inputs: map WAD + walk log
  + frame PNG dir. Reproduce:
  `python3 eyes.py ../ultradoom-first-level/ud01-cold-open.wad ../ultradoom-first-level/walk-run.log ../ultradoom-first-level/walk-out out`
- `out/contact-sheet.png` (960×1392) — 6 rows × [render | automap |
  depth/segmentation strip] + caption (tic/hp/kills/pos/visible/nearest).
  **Verified agent-readable: read back as image in-session** — start room
  zombiemen, hub blue door, armory/key wall-facing frames, finale/end EXIT
  wall all legible; automap player arrow + FOV wedge track correctly.
- `out/state.jsonl` — one JSON object/frame. Example (start):
  visible zombieman@273u/-20.6°, zombieman@273u/+20.6°, shotgunner@576u/0°;
  nearest blue key 1404u rel+43.2° los=false, door 231u, exit 2049u.
- `out/automap-*.png`, `out/depth-*.png` per frame.
- `out/stuck-detector.json` — rule + synthetic test fires.

## How each layer works
1. **Frame capture**: existing engine headless walk already emits 320×200
   PNG at scripted `frame` points (walk-out/). Production: capture every
   N tics (35 = 1/sec) + on events (pain, pickup, door, stuck).
2. **Automap**: parsed from WAD LINEDEFS/THINGS directly — walls white,
   passable grey, doors orange, exit green, monsters red, keys blue,
   player yellow arrow + ±45° FOV wedge.
3. **Semantic state**: LOS raycast vs blocking lines (one-sided,
   impassable, closed doors) + FOV ±60° → visible monsters sorted by
   distance with relative bearing; nearest key/door/exit with distance,
   relative bearing, LOS flag. Health/kills/pos/angle from walk log.
4. **Depth/segmentation**: 64-column geometry raycast strip — brightness
   = nearness, color = class (grey wall / orange door / green exit).
   Approximation of renderer depth; true per-pixel depth needs renderer
   z-buffer export (engine already computes visplane/drawseg depth —
   small tools-wad addition, future).
5. **Stuck detection**: displacement <8u over 70 tics while commanding
   movement → trigger capture (frame+automap+state) + flag in log.
   Synthetic test fires correctly. This is the D5/physical-stitch bot
   failure mode (bot stuck on doors/things) made visible.

## Honest limits
- LOS is 2D geometry: no height/sector-floor occlusion, doors assumed
  closed, monsters at authored spawn (not live sim positions — walk log
  doesn't emit thing positions; engine-side state dump would fix).
- Divergence example found: finale frame pixels show EXIT wall while
  semantics report hellknight@61u dead ahead (spawn-position artifact /
  already-dead). Exactly why pixels + semantics together beat either alone.
- Depth strip is raycast approximation, not renderer z-buffer.
- Frame cadence here = 6 scripted points; interval capture needs walk
  harness `--frames-every` flag (small, isolated-copy change).

## Production path
1. tools-wad: `--eyes-every <tics>` + live thing-position state dump JSON
   (isolated copy → PR #11 lane, Glenn go-ahead for clone work).
2. Renderer depth/segmentation export from drawseg/visplane buffers.
3. Agent loop: contact sheet every K seconds of sim → vision read →
   decision (goto/use/shoot/turn) → ticcmds. Stuck trigger forces a look.
4. D5 use: capture at first-divergence tic, compare expected vs actual
   view; physical-stitch use: vista/seam visual QA without human eyes.
