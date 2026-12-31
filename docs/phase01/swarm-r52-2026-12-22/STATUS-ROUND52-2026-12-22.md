# UltraDooM / Sovereign Nodes Engine — Round 52 integration

Date: 2026-12-22 (CST). Base `a36d37b` (R51 head, draft
PR #11, JVM 848 via CI, Python 206/206, census
GREEN 0 / YELLOW-AIRLOCK 111 / RED 117, denials 767,
k=0, corpus 0/8 demo-sync PARKED not closed, D5 FULL
10823 parked). Feat `5a6fc16`. Glenn approved builder +
texture patches + host activation. No WAD/built map/
pictures in git, no BYO, no workflow edits. Schema
stays `/8`. Census NOT re-measured — GREEN0/YA111/
RED117 denials767 stands. PR #11 merge remains Glenn's
call — not merged. Device walk UNTESTED.

## Operation 1 merged map builder (scripts only)

- `scripts/build_operation.py` + `scripts/plans/op1.json`
  + `scripts/verify_operation.py` +
  `scripts/test_build_operation.py` (21 new tests).
  E1M1-E1M5 become one walkable map E9M1; exit switches
  open join walls, nothing loads between maps. Built
  map never enters the repo; only script/plan/tests do.
- Build proof outside repo from the vault IWAD:
  4397 lines, 790 sectors, 6312 segs, 1997 nodes,
  blockmap 19446 of 65536 words — exact expected counts.
- `verify_operation.py`: `"ok": true`,
  `"differences": {}`, `"shared": {}` (63 tag numbers,
  no shared/outside-block, teleporters all land in-map).
- Pack bake: `bake-pack.sh DOOM.WAD op1.wad --map E9M1
  --pack ultradoom-op1` (headless runner, out outside
  repo): `match=true`, `map=E9M1 wads=2`.

## Texture lineup fix (Glenn yes)

- Documented rule (DoomWiki texture alignment, prose;
  SOURCE-LOG row added): one-sided hangs from ceiling
  or stands on floor when lower-unpegged; upper stands
  on lower ceiling unless upper-unpegged; lower hangs
  from higher floor unless lower-unpegged.
- `Renderer.kt` drawSeg + `upperRow`/`lowerRow` helpers;
  R51 closed-by-floor lower-texture choice preserved.
- Expected-value changes follow the documented rule,
  verified by integrator: RendererClosedTextureTest
  east floor 160 (32 above front ceiling 128) samples
  a row 32 further down — palette 46 -> 110
  (`EXPECTED + 2*(eastFloor-128)`, WALLTEX 2/row);
  floor 128 unchanged at 46. Sky-strip control 94 -> 30
  and step golden re-recorded likewise.
- `RendererPeggingTest` +5 tests pinning the rows.

## OPSEAMS host activation (host list 1-5)

- R51 merged routing was inert: an E9M1 pack started as
  a plain single map (no cluster bound). Now
  `Op1MergedHost.parseOpseams` validates the OPSEAMS
  lump (format 2, map E9M1, origins/ranges/starts/exits
  2304+3784/crossing landings agree with R51 placements;
  any disagreement fails closed, host stays inert).
- `EngineHost` only (plus Op1MergedHost + tests):
  fresh E9M1 entry binds merged cluster E1M1-E1M5;
  first entry per origin clears keys, sets checkpoint,
  reveals that origin on the automap (masking binding
  from OPSEAMS line/sector ranges, join connectors
  hidden until approached); secret exit line 2304
  advances from E1M3 to E1M9 (96,-272 facing 0) with
  snapshot held; E1M9 return rebuilds E9M1, restores
  snapshot, lands 2256,4512 facing 0; normal exit
  line 3784 advances from E1M5 to E1M6; mid-lump save
  rebinds with entered origins seeded (no key wipe).
- Music (item 5): D_E9M1 does not exist; E1M1's track
  plays through the whole merged lump, host does not
  change it at origin entry.
- Known edges: intermission save after secret exit
  with no snapshot in vault falls back to legacy
  E1M4+E1M5 rejoin routing; attract script is E1M1
  coordinates and does not walk the merged lump.

## Verification

- Python: scripts **124/124** (103 + 21 builder),
  tools/qa 45/45, tools/corpus-oracle 58/58 —
  total **227/227** integrator-run.
- JVM local headless (kotlinc embeddable + JUnit
  console, JDK 21): engine-core **783/783** incl.
  RendererPeggingTest +5 and Op1MergedHostTest +3
  OPSEAMS/automap. EngineHost+AndroidAudio compile
  clean locally (MainActivity datastore classpath
  stale locally; full Android compile is CI's).
  CI suite expected 848 + 8 = 856 on pushed head.
- QA D15: `docs/qa/runs/2026-12-22_swarm-r52.json`,
  head = feat `5a6fc16`.
