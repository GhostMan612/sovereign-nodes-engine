# Round 79 — final-4 reviewed-choice conversion (29 Dec 2026)

- Base `4656472` (R78 head, draft PR #11). Lane A builder;
  commit local only, integrator pushes after reviewer.
- Decision: Glenn said "You decide" 29 Dec 2026; Phoenix
  call converts the final-4 (DOOM2 MAP22>MAP23, TNT
  MAP04>MAP05, MAP20>MAP21, MAP26>MAP27) RED ->
  YELLOW-AIRLOCK via schema/9 adjacent-standable
  switch-reach with `entry_path: "reviewed-choice"`,
  dropping the host-driven shortcut for those seams.
  GREEN stays true-graft-only; YA at best,
  `G-FRONT-HEADROOM` retained.
- Exact evidence string (pinned in
  `scripts/auto_stitch.py`
  `FINAL4_REVIEWED_CHOICE_EVIDENCE` and in tests):
  `Glenn 'You decide' 29 Dec 2026 (chat); Phoenix reviewed-choice: final-4 entry path accepted, RED->YELLOW-AIRLOCK (host shortcut dropped); adjacent-reach proof red112-2026-12-28/REPORT.md`
- Producer facts live outside git: overlay
  `~/workspace/r79-final4-2026-12-29/final4-reviewed-choice-overlay.json`
  (aggregate unit facts only, no WAD payload) merges
  `airlock_adjacent_reach_units` into the matching seam
  geometry of the real-pack census. Unit facts
  (front/neighbour/depth/opening): 32/120/16/32,
  32/72/8/32, 16/64/12/32, MAP26 unified-all standable
  W1 front 128 + S1 alcove 54/70/8/56. Overlay verdicts
  verified outside git: 4/4 proven with evidence, 0/4
  with evidence stripped.
- Expected census against the R71 baseline
  (GREEN 0 / YELLOW-AIRLOCK 116 / RED 112, clusters 80,
  denials 791): **GREEN 0 / YELLOW-AIRLOCK 120 /
  RED 108** (all structural), denials **787** (-4: only
  `A-AIRLOCK-HEADROOM` drops per seam;
  `G-FRONT-HEADROOM` retained — the red112 report's -8
  double-counted the retained G- denial, verified on
  synthetic final-4 shapes).
- UNVERIFIED: full real-pack re-census. The R71
  producer/census JSON was not persisted in the
  workspace (searched), so R79 records the conversion,
  the overlay, and the expected census, and pins the
  gate by tests. Remaining verification: merge overlay
  into a regenerated producer census, compile + check,
  confirm GREEN0/YA120/RED108 denials787.
- Tests (`scripts/test_auto_stitch.py`, +2):
  `test_final4_reviewed_choice_conversion_r79` — all
  four exact shapes convert YA/airlock with evidence,
  G- retained, A- absent; missing/blank/whitespace
  evidence on the low unit fails closed RED/host.
  `test_check_rejects_final4_reviewed_choice_tamper` —
  converted MAP26 manifest checks rc0 untampered;
  coordinated drop (alcove unit +
  `trigger_assemblies: 1`) and stripped/blanked
  `entry_path_evidence` in a re-hashed manifest fail
  check rc1.
- Docs: `AUTO-STITCH.md` adjacent-reach bullet + R71
  baseline pointer updated. No engine/Kotlin/schema
  change (schema stays /9); built-in no-geometry census
  unchanged (GREEN0/YELLOW120/RED108).
- Payload hygiene: no WAD/built-map/music/binary in
  diff; aggregate geometry only; no workflow edits.
