# Round 62 review fix — reviewer FAIL findings (24 Dec 2026)

Base `79054b8` (PR #11 draft, merge Glenn's call). Skill-flag
finding untouched, per Glenn. No WAD/built map in repo.

1. **verify_operation cut/opened union.** Parent+pieces of an
   opened or cut wall must lie on the original segment, be
   non-zero, not overlap, and their union — plus any join wall
   lying on that segment (the tunnel/gate stretch a cut
   removed; an opened wall's doorway is the parent itself) —
   must cover the original segment end to end. A halved piece
   now fails (`cut-union`/`opened-union`). Zero-length lines
   anywhere fail as `zero_length_lines` with `ok=false`
   instead of crashing the lookup/seg-cover divisions.
   Regression tests: halved cut piece, halved opened piece,
   zero-length line.
2. **parseFacts fail-closed.** `opened`/`cuts` present but
   non-array returns null (was silently skipped); same for
   malformed join switch/exit/entry/also-switch/trip fields.
   Piece lines must be past the origins' ranges, under the
   registered build's total line count (new `totalLines`:
   E9M2 2345, E9M3 4101, E9M4 4324, E9M5 706), must not
   collide with a named join line or a live exit line, and
   must not be claimed twice. Residual: format 2 does not
   list un-named join geometry lines, so a piece claim on
   one inside the bound is indistinguishable — automap
   masking only.
3. **exitAdvancePosition return guard.** A lump with no
   secret return no longer accepts `entryMapIndex - 1` as a
   return position via a -1 index; exit origin index also
   guarded.
4. **Snapshot store order.** EngineHost decides the merged
   secret hold before the shell unbinds the cluster but
   stores the vault snapshot only after the
   `AlreadyAdvanced` check, so a repeated exit event cannot
   clobber it. Safe: `shell.onLevelComplete` reads the
   simulator, mutates only shell state.

Verification (fix head `74d0ed0`):

- Python scripts 245/245 (242 + 3 regression tests).
- JVM 878/878 local (876 + 2 host tests; engine-core 797,
  vanilla 43, ext 8, tools-wad 30).
- verify_operation on all five baked lumps (op1/op2a/op2b/
  op3a/op3b, 20k samples): `ok=true`, `shared={}`,
  `zero_length_lines=[]`, no authored differences. Real
  facts pieces pass the new bound/collision rules.
- Walks spot: E9M5 FINISHED 7196 tics; back BOTH WAYS 1/1.
  (E9M4/E2M9 walks unchanged from R62; not re-run.)
- CI: PR #11 exact fix head `74d0ed0` success both runs,
  8/8 jobs (hygiene, jvm-suite, python-tools,
  android-compile ×2). Docs head CI verified after push.
- Device untested this head; merge Glenn's call.
