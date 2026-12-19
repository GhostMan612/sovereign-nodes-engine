# Doorway midtexture fix — agent-eyes catch (16 Dec 2026)

Glenn spotted it in the agent-eyes contact sheet, UD01 frame 1: engine
render showed a solid wall directly ahead; automap + depth strip
showed a doorway. Eyes working as intended.

## Diagnosis (verified)

- UD01 linedef 4, (512,256)->(512,128), two-sided, flags 4,
  start-dock (floor 0 / ceil 128) -> corridor (0 / 112).
- `build_level.py` wrote every sidedef as upper=lower=middle=walltex.
  On a two-sided opening the middle texture is a masked midtexture:
  opaque STARTAN3 correctly sealed the doorway in the renderer.
  **Map data was wrong, renderer was right** on the main bug.
- Same authoring error sealed every UD01 opening (hub links, key,
  armory) and painted crates as pillars (upper=CRATE1 above the
  64-high crate block).
- Secondary engine bug: upper/lower strip authored "-" was drawn as
  the magenta missing-texture checker instead of nothing.

## Fix

- UD01 (source `build_level.py` + shipped WAD sidedefs patched in
  place, geometry/BSP untouched): ordinary openings upper/lower =
  walltex, middle = "-"; door lines face on upper, middle = "-";
  crates lower = CRATE1, upper/middle = "-". Builder BSP partition
  choice made deterministic (sorted candidates) — note a from-scratch
  rebuild produces a different BSP than the shipped WAD and the bot
  walk then sticks (builder sectorAt/BSP quality is a separate known
  issue, not this fix; shipped WAD geometry preserved).
- Engine `Renderer.kt`: skip "-" / empty upper and lower strips.

## Verification

- Regression test: `doorway opening with no middle texture is
  see-through` (sprite visible through opening, no checker for "-"
  upper strip). RendererTest 8/8.
- Suite: core 158 + vanilla 34 + ext 8 + tools 5 = **205/205**
  (manual kotlinc + JUnit console, isolated clone).
- Freedoom E1M1 start golden unchanged: `b20e6db6…`.
- UD01 walk: levelComplete, kills 18/18, health 57, replay match;
  **every playsim state hash identical to pre-fix** (end
  `e838716b…`), only start/hub frame hashes changed — doorway and
  crates now visible. Contact sheet regenerated.
- Playsim untouched (renderer-only engine change); E1M1 anchor
  `5eefbb22…` unaffected by construction + sim tests green.
