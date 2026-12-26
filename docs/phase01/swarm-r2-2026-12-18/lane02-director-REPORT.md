# Lane02 — DirectorZones wiring (UltraDooM Round2)

Base: PR #11 head `31b1fb9` (suite 263, FULL 10823, corpus 0/8,
anchor `5eefbb22`). Repo read-only; all work in
`~/workspace/swarm-r2/lane02-director/` (`work/` = isolated copy,
`lane02-director.patch` vs base, `run-tests.sh`). No Drive/git/payload.
Clean-room: no Doom source consulted; no BYO/import added.
Glenn default applied: **Director brutal but fair, profile-gated.**

## What is wired (production paths)

- **Simulator** (`sim/Simulator.kt`): dormant zones + named elites now
  own the campaign director budget whenever `directorActive`
  (SOVEREIGN_EXTENDED + director-enabled mode). VANILLA_STRICT,
  Classic and Power Fantasy never arm, record, or spawn (hash-identical
  to no-overlay strict in tests). Legacy one-shot `PrototypeDirector`
  runs only on explicit empty-overlay opt-out; an invalid authored
  overlay fails closed with `zoneDirectorValidationErrors`, no legacy
  fallback.
- **Default overlay** (`core/DirectorZones.kt: autoZoneOverlay`):
  derived from map facts only — one AREA zone per tagged sector
  holding a placed-monster anchor, plus KEY (300), KILL_FRACTION 500‰
  (250) and TIMED 90 s anti-camping (150) zones. Authored
  `ZoneDirectorOverlay` overrides via Simulator constructor.
- **Named elites**: finale-champion/branch-warden name flows
  `CampaignPosition.namedElite()` → EngineHost →
  `Simulator(directorNamedEliteName, directorNgPlusTier)` → auto
  overlay (era-legal highest-cost killable base, deterministic
  graft/anchor from seed, KEY zone, off-budget guaranteed). No name =
  no invented elite. Slain names join the trophy case in
  `GameShell.onLevelComplete`.
- **Recorded inputs**: AREA (sector-tag entry incl. starting sector),
  KEY (pickup), KILL_FRACTION (authored kills only, permille),
  WAVE_CLEARED (all wave bodies dead + nothing telegraphing),
  NAMED_ELITE_SLAIN (killThing queue), TICK (bounded 1/s retry),
  MAP_EXIT (any level-complete path). Each carries tic, player HP,
  deaths-on-map, actual live director count. Budget/seed/dominant
  ammo freeze at arm (after carryover) and are recorded — replay is a
  pure function of (overlay, recorded inputs), never `rngPlaysim`
  state (legacy seed source removed from the zone path).
- **Save/load**: SNSV **v14** appends the recorded zone state
  (budget/seed/ammo/overlay fingerprint/counters/encoded inputs/
  pending telegraphs/zone+elite thing ids/graft2/trophies/exit
  carry). Restore replays inputs into a fresh reducer; overlay
  fingerprint mismatch or strict-profile zone state fails closed
  before mutation. Pre-v14 saves re-arm dormant (labeled
  approximation). Vanilla version assertions updated 13→14.
- **Genealogy (M11)** partition still fires on first trigger type,
  now telegraphed like every director spawn and counted in the live
  concurrency cap.

## Brutal but fair defaults (`DirectorFairness`)

Brutal: budget = deficit×1.25 with floor placed/8 (pistol-start maps
still get pressure), 65% tranches, 3 s cooldown, timed zone, named
elites guaranteed off-budget regardless of budget/mercy/cap.
Fair: global concurrency cap 12, zone cap 8, budget cap
2×placed+100, **every production spawn telegraphed 35 tics (1 s)
ahead** (`Event.DirectorTelegraph` + positional
`director.telegraph` audio), mercy discount/promotion-suspension
retained, anchors never on key/exit/secret, ≤1 named elite per zone.
Caps are validation-enforced (fail closed), not advisory.
Named-elite HP scale replaces `spawnMonster`'s elite ×1.5 (no
double-apply); NG+2 second graft stored on the thing and honored by
all graft checks (`hasGraft`).

## Verified / assumed / untested

VERIFIED (isolated compile + JUnit, `build/compile.log`/`test.log`;
kotlin-embeddable 2.2.10, engine-core main+test, 59 sources):
- **87/87 tests pass**: DirectorWiringTest (8 new) +
  DirectorZonesTest (18) + CombatTest (incl. M3-7 director) +
  GameTest + SaveSeamHardeningTest (incl. v12 fixture restoring to
  its recorded hash, re-encode upgrades to v14).
- New tests prove: strict hash-identical inert with authored
  overlay; Classic/Power Fantasy inert; Continuous auto zones record
  KEY input, telegraph before landing, spend, ledger invariant,
  two-sim replay identical (hash/decisions/inputs); named elite
  telegraphed→landed, NG+2 HP 1500 (no double-apply), second graft,
  cap-1 escort deferral then wave after kill, trophy name;
  save/restore mid-telegraph SNSV v14 hash+continue identical,
  wrong-overlay restore rejected; fairness-cap overlay fails closed
  with no legacy fallback; budget formula floor/deficit/cap;
  MAP_EXIT carry fed.
- Patch `git apply --check` against base tree: **OK** (read-only
  check; repo `git status` clean before/after).
- First run 85/87: two test-side assertions (budget arithmetic,
  SNSV version) — fixed assertions, reran green; no production code
  changed between runs.

ASSUMED:
- Arm-time freeze assumes host applies carryover before tic 1
  (EngineHost does); applying carryover after ticks does not re-budget.
- Auto anchors are placed-monster positions; telegraph covers live
  sight, but no LOS/reachability validation at load.
- NG+ tier from EngineHost is boolean-derived (1 if newGamePlus);
  tier ≥2 needs a counter in CampaignPosition.
- Genealogy + zone budgets stack (separate sources, shared cap).

UNTESTED:
- Full suite 263 / D5 corpus rerun (integration gate; strict path is
  inert by construction + hash test, anchor `5eefbb22` not re-run).
- Android compile/APK/device (EngineHost edit is 7 lines, no SDK here).
- Feel tuning of brutal coefficients; authored 32-elite roster data
  still Glenn curation (auto elite is finale/branch only).
- Demo recording of zone inputs (save replay verified; demo header
  does not yet carry the encoded stream).

## Files in patch

`core/DirectorZones.kt` (fairness/overlay/auto/fingerprint),
`sim/Simulator.kt` (wiring), `audio/Audio.kt` (telegraph sound),
`game/SaveGame.kt` (SNSV v14), `game/GameShell.kt` (trophies),
`app/EngineHost.kt` (named-elite name/NG+), new
`sim/DirectorWiringTest.kt` (8 tests), SNSV version assertions in
`Id24SimTest`/`Mbf21Test`.
