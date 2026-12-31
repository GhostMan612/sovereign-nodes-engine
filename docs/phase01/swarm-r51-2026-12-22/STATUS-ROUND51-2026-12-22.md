# UltraDooM / Sovereign Nodes Engine — Round 51 integration

Date: 2026-12-22 (CST). Base `de7288f` (R50 head, draft
PR #11, JVM 837 via CI, Python 206/206, CI 8/8, census
GREEN 0 / YELLOW-AIRLOCK 111 / RED 117, denials 767,
k=0, corpus 0/8 demo-sync PARKED not closed, D5 FULL
10823 parked, anchor `5eefbb22…`). Feat `ff432e1`.
Glenn approved push of all three patches 22 Dec 22:51 CST.
No WAD/music/pack payload in git, no BYO, no workflow
edits, no DNA headers. Schema stays `/8`. GREEN
true-graft-only; airlock NOT GRAFTED, labelled. Census
NOT re-measured — GREEN0/YA111/RED117 denials767
stands. PR #11 merge remains Glenn's call — not merged.

## Op1 merged host routing

- New `Op1MergedHost`: sector ranges E1M1 0-87 /
  E1M2 88-287 / E1M3 288-464 / E1M4 465-603 /
  E1M5 604-746, connective >=747 = no origin (tracker
  keeps previous), first-entry key-clear/checkpoint
  exactly once per origin, snapshot vault
  restore-exactly-once, secret exit merged line 2304,
  normal exit 3784, E1M9 landing 96,-272 facing 0,
  return landing 2256,4512 facing 0 (= E1M4 merged
  start, new layout; per-map starts recorded).
- `GameShell`: merged-lump secret exit advances from
  E1M3 -> E1M9, normal exit from E1M5 -> E1M6 (also
  after secret return at position E1M4); `beginCluster`
  binds merged return.
- `EngineHost`: `landingAngle` applied on virtual
  crossings; secret-exit snapshot capture, E1M9-return
  restore + landing/facing/z/momentum-zero, per-tic
  sector tracker key-clear; lifecycle resets on
  install/direct-start/load (mid-lump save seeds
  entered origins, no key wipe); E1M9-exit carryover
  reapplied over snapshot player state; restore/build
  failure fail-closed, vault cleared.
- Merged routing inert in production until merged
  E1M1-E1M5 cluster spec registered/prepared — needs
  merged-map build patch + bake proof (owed).
- Re-reviewer PASS-with-findings, tests 25/25 fresh
  (Op1MergedHostTest 6 + SimulatorTest 19).
  Non-blocking: EngineHost compile owed at CI;
  restore-failure status overwritten by later status;
  vault stale edge if beginCluster fails on return.

## startStairs chain

- `Simulator.startStairs`: vanilla 7/8/100/127 build
  whole same-floor-flat chain (each step +amount),
  not just tagged sector; Boom generalized/extended
  path preserved. Glenn approved engine fix.
- Known limit: BFS may over-raise branching same-flat
  adjacency; correct for linear flights.

## closedTexName lower texture

- `Renderer.kt` drawSeg: closed face picks authored
  lower texture when back.floorHeight >=
  front.ceilingHeight (raised lift, equality included)
  instead of middle/upper ("-" there, checkerboard).
  Door closed by ceiling and one-sided lines keep
  middle->upper; missing authored texture falls back
  through remaining slots. Sky/open-seg untouched.
- Reviewer PASS, tests 16/16 (4 new
  RendererClosedTextureTest + sky 3 + renderer 9);
  pre-fix new tests failed (checker).

## Verification

- Python full suite integrator-run: **206/206**
  (scripts 103 + tools/qa 45 + tools/corpus-oracle 58).
- JVM: no local Java on VM; suite/Android compile
  verified by CI on pushed head (see PR #11 checks).
  New tests: Op1MergedHostTest 6,
  RendererClosedTextureTest 4, SimulatorTest +1
  stair-chain. Base suite 837 via CI.
- QA D15: `docs/qa/runs/2026-12-22_swarm-r51.json`,
  one JSON per run, qa_validate strict run on it.
  QA `head` is feat commit `ff432e1…`.
- Census NOT re-measured: GREEN0/YA111/RED117
  denials767 k=0 stands. Corpus 0/8 parked, anchor
  `5eefbb22` unchanged, D5 FULL 10823 parked.
- Head device-UNTESTED. Rollback: revert feat +
  docs commits.

CI fix-forward: android-compile failed on private-set
levelComplete/secretExit writes in EngineHost restore;
added Simulator.clearLevelComplete() and used it.
