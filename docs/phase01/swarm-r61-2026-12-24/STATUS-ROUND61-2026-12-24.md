# Round 61 — E3 secret leg corrected (24 Dec 2026, Glenn yes)

- Measured (aggregate only, payload stayed in vault): E3M6
  line662 is special 51 secret exit; E3M8 has no exit line.
  Glenn confirmed: E3M6->E3M9 secret, E3M9->E3M7 return,
  E3M6->E3M7 normal skip. Old E3M8->E3M9 unverified leg gone.
- CampaignProgress secretLegs adds E3 (host5, secret8,
  return6); E4-E6/NRFTL/RUST still fail closed.
- auto_stitch SECRET_LEGS adds E3 (5,8,6): route E3M9 inline
  after E3M6, Op4 = E3M3,E3M4,E3M5,E3M6,E3M9,E3M7,E3M8,
  clusters [[E3M3..E3M7],[E3M8],[E3M9]], six skip seams.
  Built-in census unchanged: 228 seams GREEN0 YELLOW120
  YELLOW-AIRLOCK0 RED108 (kind swap only). Real-pack census
  file needs E3 seam refresh before next census compile.
- E3ContinuationPlan: secretHost E3M6, secret/return seams
  virtual no-vista, skip virtual vista, enterSingleton
  double-rejoin (secret entry -> E3M9; skip + return -> E3M7,
  key-reset, checkpoint idempotent).
- Reviewer PASS (2 non-blocking: stale comment fixed in
  commit; route_maps intra-op order pre-existing generic).
- Feat head 86709495446b373df41d413983323c9e4a41a573 on
  base d1c51d2. Python scripts 233/233. CI success exact
  feat head both runs (8/8 jobs). JVM 868/868 via CI.
- Census GREEN0/YA111/RED117 real-pack unchanged in class,
  corpus 0/8. No WAD/pictures in repo. Merge Glenn's call;
  device untested this head.
