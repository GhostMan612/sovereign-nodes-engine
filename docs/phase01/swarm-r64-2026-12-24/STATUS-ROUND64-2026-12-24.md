# Round 64 — E5/E6 secret legs corrected (24 Dec 2026, Glenn yes)

- Glenn approved: E5 secret E5M6->E5M9, return E5M7,
  normal E5M6 exit skips to E5M7; E6 secret
  E6M3->E6M9, return E6M4, normal E6M3 exit skips to
  E6M4. Measured secret exits (E5M6 special 124);
  E5M8/E6M8 host nothing. Old unverified
  E5M8->E5M9 / E6M8->E6M9 placeholders retired.
- Special 124 verified wired, not assumed:
  VanillaContent registers 124 W1 secret exit
  (EXIT_SECRET), Simulator sets secretExit from it,
  StitchBake/MapSmoke secret sets {51,124,198} make
  it inert-not-trigger inside merged lumps (R27).
- CampaignProgress secretLegs adds E5 (host5,
  secret8, return6) and E6 (host2, secret8,
  return3); NRFTL/RUST still fail closed. No Kotlin
  E5/E6 continuation plan existed to correct;
  UMAPINFO next/nextsecret is generic data-driven,
  no E5/E6 table.
- auto_stitch SECRET_LEGS adds E5 (5,8,6) and E6
  (2,8,3); nine skip seams. E5 OP07-OP08 unchanged
  split (E5M9 inline after E5M6 in OP08, boundary
  E5M5>E5M6 unmoved), clusters OP08
  [[E5M6,E5M7],[E5M8],[E5M9]]. E6 OP09-OP10 (E6M9
  inline after E6M3 in OP09), boundary moves
  E6M5>E6M6 -> E6M4>E6M5 (E6M5>E6M6 mainline in
  OP10), clusters OP09 [[E6M1..E6M4],[E6M9]], OP10
  [[E6M5,E6M6,E6M7],[E6M8]]. Secret/secret-return
  hard breaks, secrets singleton never co-resident;
  E5M8>E6M1 and E6M8>DOOM2:MAP01 are H-BRIDGE; no
  E?M9 chapter-exit seam remains.
- Tamper probes fail closed: relabelled
  secret/secret-return/skip/boss-exit/boundary/
  bridge, invented wrong-host leg, deleted secret
  seam, secret/host role flips, placement, and
  negative/bool numerics, re-derived in check.
- Feat head 1759042daa60dc8855243a7164dea3c9ef375e19
  on base e483d5d. Python scripts 247/247 local.
  CI exact-head verification on the pushed docs
  head (8/8 jobs); JVM suite via CI (no local
  java/kotlinc on VM).
- Census: built-in compile unchanged in totals —
  228 seams, GREEN0/YELLOW120/RED108, clusters 76;
  seam kinds change only as above (unverified +
  chapter pair -> secret + secret-return per
  chapter, mainline -> skip, E6 boundary move).
  Real-pack census NOT re-measured R64:
  GREEN0/YELLOW-AIRLOCK111/RED117, denials 767
  stands, but its bucket classes for the E5/E6
  seams above are stale until a real-pack census
  refresh re-buckets them. Corpus 0/8, D5 FULL
  10823 parked, demo-sync not claimed.
- No payload files in repo. Merge Glenn's call;
  device untested this head.
