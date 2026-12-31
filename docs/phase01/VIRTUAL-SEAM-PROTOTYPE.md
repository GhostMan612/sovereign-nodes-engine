# Virtual seam prototype — E1M1 -> E1M2 (16 Dec 2026)

Operations hybrid design OP-02: exit door/elevator seam chamber, next
mission streams during the ride, checkpoint/director/toll boundary
made physical. Headless proof on Freedoom geometry; no official map
geometry in git (chamber is original generated rectangles, texture
names only).

## What was built
- `engine-core/.../game/VirtualSeam.kt` — `VirtualSeamTransit` state
  machine IDLE -> CHAMBER -> STREAMING -> READY -> ENTERED/FAILED.
  `begin()` captures `SeamCheckpoint` exactly once: carryover through
  `CarryoverRules.entering` (toll only at chapter boundary in
  Continuous; within-chapter seams carry fully), director budget priced
  from post-toll Player Power vs next mission authored baseline
  (Classic = 0). `tickRide()` advances streaming; `enterNext()` is
  gated on READY, so the far door cannot open before the next mission
  is loaded. Director kept built-in (Glenn 16 Dec).
- `scripts/virtual-seam/build_seam_chamber.py` — original chamber
  PWAD (MAP99 marker): entry vestibule -> blast door -> elevator
  chamber -> far door -> exit room. 5 sectors, 24 linedefs, generated
  BSP/BLOCKMAP/REJECT. Generated `.wad` is a local build artifact,
  never committed.
- `tools-wad seam <iwad> <seam-chamber.wad> <e1m1-script> <outdir>` —
  bot completes E1M1, checkpoint captured, bot walks chamber while
  E1M2 preloads during ride tics, enters E1M2 with carryover.
- `VirtualSeamTest` — within-chapter no-toll + director priced,
  chapter toll exactly once + ride gate, Classic no-director.

## Proof (Freedoom 0.13.0, workspace-only)
```
e1m1 levelComplete=true tic=1255 health=100 kills=5/17 hash=5eefbb22...
seam checkpoint from=E1M1 to=E1M2 toll=false directorBudget=0 baseline=777
  carryHealth=100 weapons=[fist, pistol, shotgun]
chamber levelComplete=true tic=309 hash=97f6c107...
stream preload E1M2 at progress=0.5047...
seam entered to=E1M2 phase=ENTERED streamedTics=105
e1m2 entered health=100 hash=83d2132f...
SEAM_OK
```
Director budget 0 here is correct, not a miss: E1M2 authored baseline
(777) dwarfs E1M1-exit power, so the map plays as authored; the armed
carryover case pricing >0 is unit-tested. E1M1 anchor hash unchanged
`5eefbb22` (playsim untouched).

## Honest limits
- Streaming is preload-during-ride in the harness, not yet wired into
  Android EngineHost/GameShell phase flow (next integration step;
  Astra Android plan reconciliation pending).
- Chamber is rectangular archetype v0, one style (blast-door elevator);
  airlock/hell-gate/tram variants + Hodges seam ambience are data/theme
  work on this same boundary.
- Backtrack through seam = checkpoint reload (by design); portal
  preview remains stretch.
- Android render/feel of chamber UNTESTED (BLU/Moto leg).
