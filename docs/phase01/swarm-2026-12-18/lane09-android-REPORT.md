# Lane 09 — Android perf audit (PR #11 @ 18e2f4e, BLU B160V slow/choppy)

Scope: isolated copy in `lane09-android/repo/` (git archive of 18e2f4e). Main repo
untouched. Android compile/device UNTESTED (no SDK on VM) — host-side changes are
code-reviewed only; core changes are JVM-tested (see Verification).

## Why BLU loads slow / choppy — ranked findings

### A. RETRO governor path defects (the intended fix wasn't fully wired)
1. **Public flavor never applied the low-end profile.** `EngineScreen` set
   `displaySettings` straight from DataStore (default HD960+interpolation);
   only personal-flavor `applyDemoSettings` called `DeviceProfile.settingsFor`.
   A BLU on the public build started at HD960 Hor+-widened (~1066x600 ≈ 640k px,
   10x RETRO) until the governor walked it down.
2. **"RETRO" wasn't 320x200.** `settingsFor(LOW_END)` left `widescreen=true`, so
   `viewportFor` Hor+-widened RETRO to 444x200 on a 2.22-aspect panel (+39%
   pixels) and defeated every `vp == Viewport.RETRO` fast path in EngineHost
   (menus/HUD took the overlay-scale path every frame).
3. **Governor judged vsync wait, not work.** `frameMs` was measured after
   `lockCanvas()`/`unlockCanvasAndPost()`, so buffer-queue blocking inflated it
   and downgraded modes for waiting.
4. **Governor stale-EMA cascade.** After a downgrade the EMA kept its old value,
   so the next downgrade fired 12 frames later regardless of the cheaper mode's
   actual cost. Also no widescreen shed step (cheaper than a resolution drop).
5. **STANDARD cap was 8 ms** — ~125 full software renders/s for a 35 Hz sim.
6. **Classify gap:** memoryClass 193+ or 192+8-cores ⇒ STANDARD even on weak
   SoCs; `ActivityManager.isLowRamDevice` was never consulted. (BLU B160V's
   actual memoryClass/cores are UNVERIFIED — DEBUG chip shows tier/mode; check
   on device.)

### B. Per-frame allocation / GC (small low-end heap)
7. `Simulator.toMapData()` rebuilt things+linedefs+sidedefs+sectors lists
   (thousands of objects on big maps) **every presentation frame**, though
   world state only changes per tic.
8. New `FrameBuffer` every frame (64–576 KB), plus a second overlay buffer +
   `OverlayScaler` pass for menus/HUD whenever vp ≠ RETRO.
9. `gfx.texture(name)` per **column** per seg (uppercase alloc + HashMap hit),
   for closed/upper/lower/middle textures.
10. Audio render on the render thread per tic: `AudioEngine.render` allocates
    out+sfx FloatArrays per tic; catch-up bursts run up to 4 tics (sim+audio)
    before one frame. Sink write itself is correctly queued off-thread.

### C. Renderer inner loops
11. Visplanes: column-major writes into a row-major framebuffer (strided,
    cache-hostile), per-pixel division/floorMod/function calls.
12. Wall columns: per-pixel `fb[x,y]` bounds check, `tex.pixel/isTransparent`
    calls, `gfx.shade` colormap re-lookup.
13. `OverlayScaler.scaleInto/anchorStatusBar`: integer division per pixel.
14. Not fixed (noted): `addVisplane` linear scan per column×seg;
    `drawSprite` scans all drawSegs per sprite column; `clipAgainstSolid`/
    `addSolid` list churn per seg; masked/sprite `Drawable`+lambda per column/
    thing per frame; `map.things` full scan + `sectorAt` BSP descent per thing
    per frame. Next round if BLU still choppy after this patch.

### D. Host presentation (likely the single priciest step)
15. Software `lockCanvas` + full-screen `drawColor` clear + scaled
    `drawBitmap` (320x200 → panel res) every frame on CPU. Patch skips the
    clear when the frame covers the canvas and reuses the dst Rect, but the
    real fix is laptop-leg: `holder.setFixedSize(fbW, fbH)` so SurfaceFlinger/
    HWC does the upscale — needs on-device aspect/letterbox verification, not
    implemented blind.

### E. Slow load (main thread, before first frame)
16. `onCreate` synchronously: `assets.open(...).readBytes()` whole demo.wad +
    attract, SHA-256 verify of both, `WadParser` copies every lump (second
    full copy in heap), Graphics/AudioEngine init, `runBlocking` DataStore
    read, then Compose. No `aaptOptions.noCompress` for .wad/.sntc in the
    build template (asset decompression on top). Proposals (not implemented):
    move pack load+verify off main thread behind splash (keep fail-closed),
    `noCompress += listOf("wad","sntc")`, consider lump views over one buffer
    instead of per-lump copies. Also confirm Glenn's BLU build type: a debug
    (debuggable, no R8) APK is far slower than release — test a release/
    profile build before deeper surgery.

## Patch implemented in lane (golden-output-preserving)
- `Display.kt`: LOW_END ⇒ `widescreen=false` (true 320x200); governor sheds
  interpolation → widescreen → resolution → integerScale, EMA resets after
  each downgrade; STANDARD frame cap 8→16 ms; OverlayScaler LUT + direct rows.
- `Renderer.kt`: optional `reuse` FrameBuffer (cleared); textures resolved
  once per seg; wall column direct-array + hoisted colormap (v formula
  unchanged); visplanes row-major with per-row depth/shade (expressions
  unchanged).
- `EngineHost.kt`: `toMapData()` cached per (sim, tic); frame/overlay/automap
  buffers reused.
- `MainActivity.kt`: public flavor applies `DeviceProfile.settingsFor`;
  `isLowRamDevice` ⇒ LOW_END; governor fed work-ms (sim+render+blit) excluding
  lockCanvas wait; reused dst Rect; skip full clear when covered.
- Tests: DisplayTest (true-RETRO viewport, widescreen shed, EMA-reset burst,
  16 ms cap), RendererTest (reuse cleared + hash-identical, wrong-size fallback).

## Verification
- JVM suite via lane `run-tests.py` (JDK21 + kotlin-compiler embeddable, same
  route as device-proof): base compile clean, test compile clean,
  **201/201 passed** (core+vanilla+ext; tools-wad tests not in this run —
  full-suite baseline 209 includes them). Golden frame hashes unchanged,
  proving renderer/scaler edits byte-exact. Logs: compile-base.log,
  compile-test.log, suite-run.log.
- Android host files: NOT compiled (no SDK) — laptop leg must compile
  `assemblePersonalDebug` (and ideally a release build) + BLU/Moto G check:
  DEBUG tier=LOW_END, mode=RETRO, first-frame time, sustained fps in UD01.

## Rollback
Lane-only; discard `lane09-android/repo` or apply `core.diff` selectively.
No main-repo files were edited.
