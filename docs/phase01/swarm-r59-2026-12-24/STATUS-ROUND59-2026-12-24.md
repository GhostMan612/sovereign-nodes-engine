# Round 59 — eyes editor slice (24 Dec 2026, Glenn yes)

- scripts/eyes_editor.py: snap (grid 8 default, halves away
  from zero, angle multiples of 45), place (validated thing
  appended to a join's things in a plan copy; exact duplicates
  and min-separation violations refused; ops log with inverse
  + thing counts; --ops-in only after proving the log still
  unwinds), walk-from-here (exact forward/reverse shots, walk,
  mapcam view commands; only $TEST_PLAYER_OUT/<name>.wad rides
  unquoted), undo (whole log must unwind first; divergence
  refuses instead of deleting blindly).
- Plan JSON is the document; every write is a new file outside
  git (repo/bare-repo/existing/input/dangling-symlink refused,
  all outputs guarded before any is written, pair created
  O_EXCL with rollback). Malformed plans/ops logs refuse exit
  2, bool/float integer lookalikes included, never a traceback.
- Feat head 2a902e14c324a6267615606d3b5742a517a6b295 on base
  e16173f. Python scripts 188/188 (147 + 41 editor).
- Census GREEN0/YA111/RED117, corpus 0/8 unchanged. No
  WAD/pictures in repo. Merge Glenn's call; device untested
  this head. Next slice: editor UI driving the R59 ops live.
