# Round 88 — Operation 9 integrated, engine fix pending (31 Dec 2026)

- Integration base `e281a57` (draft PR #11). Glenn said yes
  31 Dec 11:03 CST: integrate Op9 + Claude's engine fix.
  The engine-fix file was not on the board at the near-end
  attachment check (only the Op9 work order, builder patch
  and test-player v1/v2), so **no engine change was invented
  from its description**; it lands as its own file when it
  arrives. Merge + device retest are Glenn's calls.
  Aggregate facts only; no WAD/built-map/music/frame binary
  in diff; no Freedoom, Route B clean-room.
- **Op9 builder** (Claude patch, applied clean): E8M2 =
  E6M1+E6M2+E6M3+E6M4, OPSEAM11, three two-way joins
  (961/583/1,097 units), E6M9 secret singleton. Built
  outside the repo from the owner's WADs: **13,374 lines /
  1,348 sectors / 27,874 segs / 11,432 nodes / blockmap
  31,951 of 65,536 words**; verifier `ok: true`. Specials
  in the lump: 52 x5 (E6M4 pad), 124 x1 (E6M3 secret),
  51/107/11 x0. `own_pictures` keeps SIGIL II's taller
  BIGDOOR1/BIGDOOR6/GRAYPOIS from shifting older maps
  (S2DOOR1/S2DOOR6/S2POIS in E8M2 only). UMAPINFO
  cumulative: E8M1 `next = E8M2` (no longer endgame),
  E8M2 SKY6/D_E6M1 `next = E6M5` `nextsecret = E6M9`,
  E5M9 and E6M5–E6M9 blocks carried verbatim.
- **Older maps unchanged:** op1–op8 (ten maps) rebuilt
  with the changed builder vs the `e281a57` baseline:
  **10/10 byte-identical**. Python suite **287 pass**
  (280 + 7 new). Bake-pack with all fourteen WADs, op9
  last: **`match=true`, `map=E9M1 wads=14`**.
- **Host:** `MergedOperationHost.op9` registered exactly
  per the work order (entry chapter 5 map 0; normal exit
  E6M4 pad lines 12141–12145; secret E6M3 line 8478 to
  E6M9 landing 96,-216,90; return from E6M9 line 1719 to
  E6M4 start 5208,-3168,0; total 13,374). E8M1's exit
  crosses to E6M1 and the first-origin reroute enters
  E8M2; normal exit advances E6M4 -> E6M5; return origin
  E6M4 is also the normal-exit origin. Automap opened
  pieces 13301/13302 (E6M2) and 13372/13373 (E6M3) ride
  the facts `pieceOrigins`, asserted in tests mirroring
  the real OPSEAM11. Renderer no-UMAPINFO sky fallback:
  E8M2 -> SKY6. JVM routing/facts tests added
  (E8M1 -> E8M2, secret/return, normal -> E6M5,
  wrong-position fail-closed, OPSEAM11 register/fail-closed,
  SIGIL II absent typed failure). Local JVM run of the
  touched classes: 19/19 pass.
- **Test player v2** (for `139cbdf`, applied 3-way onto
  R86/R87, three conflicts resolved minimally): crack-eye
  fine aim (720 directions + sight check), teleporter
  tried-count by tag, wary second pass leaving drops for
  last. R86 walk-exit bonus and R87 leap priority kept;
  press rollback bound is v2's **3 per line**, in the
  existing pressFails field with far-lift ordering,
  hit-clear and afresh-clear preserved. Compile PASS
  (77 files, Kotlin 2.2.10).
- **Eyes: NOT FINISHED, honestly.** Walk E8M2 hit the
  10-minute cap (exit 124) at about tic 8,293, still in
  E6M1 on a loaded VM — it did not reach the last eye
  inside the cap, so this run neither confirms nor
  refutes the known blocker: without Claude's engine fix
  the walk stops at E6M1's last eye (about 27,800 tics,
  Claude's evidence; a torch behind the rock draws the
  shot). Back walk also hit the 10-minute cap with no
  flushed progress. Play frames viewed (start + sky):
  real in-game, SIGIL II red/black sky, pistol/shotgun
  and status bar present; play END done=false, kills
  22/362, entered E6M1 only. Frames local only.
- Owed: Claude engine-fix file, then E8M2 walk + back
  finish proof; PR #11 merge + device retest + NR/PL
  spelling (Glenn); E9M7 replay END + E9M9 walk (R87
  press-bound proof) still owed; pack without SIGIL II
  must also leave op9 out. Corpus 0/8, D5 FULL 10524,
  census unchanged; demo-sync not claimed.
