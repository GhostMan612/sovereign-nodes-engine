# Round 70 — Operation 8 live (27 Dec 2026, Glenn yes)

- Glenn approved in chat: integrate Operation 8 + the three
  engine fixes, push. Claude's builder, test-player and
  engine-fixes patches applied as supplied (reverse-apply
  exact all three), plus Muse host wiring.
- **Merged map E8M1/OPSEAM10** [E5M6+E5M7+E5M8]: sectors
  0..537 / 538..1374 / 1375..1677, starts -64,-240,270 /
  -32,-2208,270 / -2488,-3168,0, chapter 4 map 5.
  Normal exit all 27 sides of E5M8's pad -> E6M1; secret
  exit all 12 sides of E5M6's pad 4794..4805 -> E5M9,
  return landing at E5M7's start. `secretExitLines` added
  to Definition (default: the single registered line, so
  older lumps unchanged; exact-exit set stays fail-closed).
  E9M9's exit lands on E5M6 and now enters E8M1. Automap
  pieces 12758..12767 with E5M8. SIGIL UMAPINFO E5M9 block
  carried at build time; pack order DOOM, SIGIL, merged.
- **Three engine fixes:** flying monster in a room lower
  than itself rests on the floor (no empty-range error);
  monster walk triggers narrowed to door/lift lines
  4/10/88 (teleporters + Boom generalized unchanged);
  leaning shot passes level floor+ceiling lines. 3 tests.
- Verified: bake exact 12768 lines / 1701 sectors /
  25112 segs / 9409 nodes / blockmap 25625,
  verify_operation ok=true shared={}, op1+op7 rebuilt
  byte-identical vs base (op2..op6 counts exact),
  bake-pack match=true wads=12, eyes audit clean all ten
  plans, Python scripts **272/272**, reviewer PASS
  independent (patch fidelity, host numbers, engine scope;
  no findings).
- Walks: Claude verified on his copy E8M1 FINISHED 83734
  plain/Classic, 85121 with 345 monsters, back both ways
  86650, E5M6..E5M9 single all finish with monsters,
  E9M1..E9M9 finish with monsters. Integrator walk E8M1
  FINISHED 83734 exact (route E5M6>E5M7 36664>E5M8 74749).
- No WAD/built map/pictures in repo; built map private
  Drive only. Census/corpus unchanged (not re-measured):
  real-pack GREEN0/YELLOW-AIRLOCK111/RED117, corpus 0/8,
  D5 FULL 10823 parked, demo-sync not claimed.
- Merge Glenn's call; device untested this head. Next:
  Claude ten-map re-walk on the new head.
- JVM **905/905** expected (902 + 3 engine; CI jvm-suite
  green exact head), CI **8/8 exact head** both runs on
  feat `03e0ffc` (push jvm-suite first hit a Maven network
  failure, rerun green; android-compile green; device
  untested).
