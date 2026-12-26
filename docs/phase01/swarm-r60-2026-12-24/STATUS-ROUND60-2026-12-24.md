# Round 60 — live mapcam editor UI (24 Dec 2026, Glenn yes)

- scripts/eyes_live_editor.py: LiveSession driving R59 ops from a
  camera (at/go/side/turn, snap, joins, things, place at snapped
  camera point in nearest join by route distance, undo/redo,
  ops, walkhere, audit, save guarded pair outside git); standalone
  stdlib REPL/scripted session, one JSON line per command.
- mapcam wiring: snap/place/joins/things/ops/walkhere beside the
  camera commands; one linear transactional history over
  plan+ops-log for set/room/json/place (undo/redo restore both,
  rebuild failure rolls both stacks back, no-op edits keep redo).
- eyes_editor place_thing: op thing deepcopied (plan/op/inverse
  unaliased; in-place plan edits cannot poison the log).
- Reviewer FAIL x4 gated before commit: audit tuple, mapcam undo
  brick, malformed tracebacks, multi-undo/redo stale/lost,
  interleaved-edit redo, aliasing poison. Final PASS.
- Live proof (vault IWAD, outside repo): place 2015 at camera
  snapped [832,-704] into E1M1-E1M2, undo/redo, ops, shot.
- Feat head 3ce69a2e034b2c5d618bd2abccf2c6d25471c81c on base
  a91bb9d. Python scripts 232/232 (188 + 44 live-editor).
  CI success exact feat head (hygiene/jvm/python/android).
- Census GREEN0/YA111/RED117, corpus 0/8 unchanged. No
  WAD/pictures in repo. Merge Glenn's call; device untested
  this head.
