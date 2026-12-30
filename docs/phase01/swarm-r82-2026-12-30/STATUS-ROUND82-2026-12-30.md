# Round 82 — naming cascade adopted, eyes play proof (30 Dec 2026)

- Integration base `3e55d09` (draft PR #11). Docs only this
  round; no engine code changed. Merge + device retest are
  Glenn's calls. Aggregate facts only; no WAD/built-map/
  music/frame binary in diff; no Freedoom, Route B clean-room.
- Naming cascade ADOPTED (Glenn you-decide-best; Phoenix
  option A): Op15 NR lump = **E7M1/OPSEAM19, not E8M10** —
  E8M10 breaks the `E[1-9]M[1-9]` marker/music/sky shape;
  E7M1 follows E8M1-E8M9 then E7M1-E7M9 with zero engine
  widening. E8M2-E8M9/OPSEAM11-18 stand as assumed; OPSEAM
  numbers never renumber. Cascade onward, OPSEAM unchanged:
  Op16 E7M2/OPSEAM20, E7M3/OPSEAM21, E7M4/OPSEAM22; Op17
  E7M5/OPSEAM23; next E7M6/OPSEAM24. Superseded, never use:
  E8M10-E8M14. Canonical table:
  `NAMING-CASCADE-ADOPTED-2026-12-30.md` (this folder);
  R80/R81 status text updated to the adopted names. Nothing
  baked yet — docs/prep text only, no rebake. NR origin
  spelling NR1/NR2 vs MAP01/MAP02 remains Glenn's separate
  call.
- Eyes play proof (viewed frames, local only): merged lump
  **E9M3** (E2M1-E2M4) played start to exit, monsters in,
  skill 4, real player FIRE ticcmds — **FINISHED,
  levelComplete=true, 74,346 play tics, kills 251/341**
  (cacodemon 12/20). Cacodemon corpse proof: shot dead by
  player fire, corpse sprite frame **L at floor z**
  (corpseZ=0.0, sectorFloor=0, phase=DEAD), squashed heap on
  the floor line in viewed frames — not floating. Sky +
  view weapon + status bar together in frame. Test-player
  conventions disclosed in the local report (invulnerable +
  radsuit, ammo topped, keys cleared per origin). Frames,
  contact sheet, log and harness stay local at
  `~/workspace/eyes-play-r82-2026-12-30/` — not in git, not
  Drive, not public. Untested: device build, sound,
  performance, saves.
- Independent R81 review: **PASS, 4 LOW** findings, no
  blockers.
- D5 FULL **10524**, corpus **0/8** — demo-sync not
  claimed. Census unchanged (VERIFIED R80 GREEN0/
  YELLOW-AIRLOCK120/RED108). Claude builds merged-map
  hallways (Thursday queue Op9-Op16 ahead); host
  integration later on Glenn yes.
- Owed: PR #11 merge (Glenn), device retest (Glenn),
  NR origin spelling (Glenn).
