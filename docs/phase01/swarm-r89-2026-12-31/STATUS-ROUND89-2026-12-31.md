# Round 89 — Operation 9 engine fix live (31 Dec 2026)

- Base `2ae58a8` (draft PR #11, Op9 integrated R88).
  Glenn said yes 31 Dec 11:03 CST to Op9 + Claude's
  engine fix; Claude's file arrived in Resources against
  `2ae58a8` and was applied **exactly as supplied**
  (reviewer verified the diff byte-identical to the
  patch, 7,040 bytes): `Simulator.kt`,
  `Operation2SpecialsTest.kt`, `SOURCE-LOG.md`.
  Merge + device retest remain Glenn's calls.
  Aggregate facts only; no WAD/built-map/music/frame
  binary in diff; no Freedoom, Route B clean-room.
- **Fix:** `Simulator.takesShots` — scenery (torches,
  lamps, pillars, hanging bodies, evil eyes) no longer
  draws or stops a player's bullets in
  `autoaimSlopeRaw` / `autoaimTarget` /
  `hitscanFromPlayer`. Only monsters, barrels,
  Commander Keen (72) and the boss head (88) draw or
  stop a shot; players, monsters and missiles are
  still stopped by scenery. This unblocks E6M1's last
  eye, which a torch behind the rock was drawing every
  shot away from. Source: Doom Wiki "Thing types"
  tables only, no code (SOURCE-LOG entry in patch).
  One new test; Claude reports it fails without the
  fix and 965 Kotlin tests pass with it on `2ae58a8`.
- **Eyes proof at this head (integrator-run):** op9
  built outside the repo from the owner's WADs
  (13,374 lines / 1,348 sectors, verifier `ok: true`),
  walk with a 30-minute cap (R88's 10 was too short):
  **FINISHED E8M2, 31,617 tics**, keys [YELLOW, RED],
  route E6M1 at 1 > E6M2 at 9,180 > E6M3 at 13,475 >
  E6M4 at 22,978 — matching Claude's 31,617 plain
  figure exactly. Frames viewed (start / E6M3 /
  E6M4-late): SIGIL II red rock and sky, view weapon
  and status bar present, yellow+red keys showing late;
  frames local only.
- **Independent reviewer PASS** (builder != reviewer):
  exact application, logic correct for vanilla/SIGIL
  scope, missiles/movement blocking unchanged.
  Low findings, follow-up not blockers: defined
  non-monster scenery (ID24 obstacles, ArenaPad pads)
  still draws/stops shots via the `killable` proxy
  (pre-existing, outside Op9 scope); hitscan guard
  asymmetry for defined non-killable non-pickups
  (Sovereign Warden absorbs a bullet, arguably a
  shield, uncommented); test gaps for Keen/boss and
  barrel autoaim draw.
- Owed: PR #11 merge + device retest + NR/PL spelling
  (Glenn); Claude check at the new head, then
  Operations 1-9 phone steps; E9M7 replay END +
  E9M9 walk still owed. Corpus 0/8, D5 FULL 10524,
  census unchanged; demo-sync not claimed.
