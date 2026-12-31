# BLU B160V layout/perf fix — 16 Dec 2026

Glenn device report: app loads on BLU B160V, slow/choppy; game on
top half, buttons bottom over half the screen.

## Root causes (verified in code)
1. Public/debug `EngineScreen` was a `Column`: game `weight(1f)` +
   reserved bottom button column (Import/Quicksave/Quickload/
   Display) — literally half the screen gone.
2. Touch buttons were full Material `Button`s in a top-left column.
3. Default display HD960 + interpolation + integer scale: heavy
   software raster for BLU-class CPU; integer scale also letterboxes
   320x200 into part of a 720p landscape panel.
4. Blit called `Color.rgb()` per pixel per frame.
5. Frame-budget downgrade needed 60 slow frames per step.

## Fix
- Fullscreen immersive (status/nav hidden, transient by swipe);
  game `SurfaceView` owns the whole screen in both flavors.
- Debug controls behind a small translucent DEBUG chip (top-end);
  panel overlays, never reserves layout. Debug toggle, off default.
- Touch controls compact translucent overlay: FIRE/USE 84x52dp
  bottom-end, WEAPON/MAP chips, MOVE hint bottom-start, opacity
  from existing touch-opacity setting.
- Low-end profile (core `DeviceProfile`, unit-tested): shell feeds
  `ActivityManager.memoryClass` + core count; BLU-class
  (<=128 MB heap, or <=192 MB with <=4 cores) auto-starts RETRO
  320x200, interpolation off, non-integer fill scale (full height),
  35 Hz presentation cap. Explicit user display choice overrides.
- `FrameGovernor` (core, unit-tested): EMA frame time, sheds
  interpolation -> resolution -> integer scale after 12 sustained
  over-budget frames (~0.5 s settle vs 60-frame steps before).
- Palette blit via precomputed 256-entry ARGB LUT per palette shift.

## Verification
- JVM suite: see QA record (manual kotlinc + JUnit Console).
- Android compile/device: UNTESTED on VM (no Android SDK) —
  laptop leg rebuild + BLU retest owed. Expected on BLU: fullscreen
  game, DEBUG chip only, RETRO auto if memoryClass <=192/4-core,
  governor settles choppiness; if still slow at RETRO floor, next
  lever is audio buffer / sim tic cost profiling on device.
- Playsim untouched: display/profile/governor are cosmetic-only;
  E1M1 regression hash unchanged by construction (no sim edits).
