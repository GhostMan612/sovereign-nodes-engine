# UltraDooM / Sovereign Nodes Engine — Round 28 integration

Date: 2026-12-20 (CST). Base `8a8acd3` (R27 head, draft
PR #11, JVM suite 723/723, Python 117/117, corpus 0/8,
D5 FULL 10823 parked, anchor `5eefbb22…`). Clean-room
Route B: no Doom source consulted, no WAD/music/pack
payload in git, no BYO/import/SAF, no workflow edits, no
DNA headers. Demo-sync parked, not closed — not claimed.

All three lane patches applied clean in sequence on
`8a8acd3` (Lane A, then B, then C), `git diff --check`
clean. Feat commit `151f56c` (13 files +2991/−69),
including the integrator doc-only fix below.

## Lane A — deterministic auto-stitcher

Patch `laneA-autostitch-r28.patch` (53,644 B, sha256
`9a224b182d3ca134f41b6b5cc9f89925891ee15ec45d51dfafd8e1d62d7089b8`,
3 new files +1244/−0): `scripts/auto_stitch.py` batch
compiler + 18 synthetic tests + `docs/phase01/AUTO-STITCH.md`.
`compile [--census FILE] --out DIR` emits 33 deterministic
files (op-01…op-30, index, denial report json/md);
`check` re-verifies hashes, 196 unique maps, 30 Operations,
and a rule+reason on every YELLOW/RED seam. Op1–Op3 are the
existing rosters/clusters exactly; **Op4–Op30 are a generated
balanced partition (≤7 route maps, secret legs inline, branch
maps on their host Operation), NOT a transcription of Glenn's
Ops 4–30 tables** — if those tables land they replace the
generator segment rule, buckets/audit unchanged.

Default census (no geometry supplied), integrator-reproduced
compile+check: 196 maps (175 chapter + 21 branch), 30
Operations, 81 candidate clusters (60 route + 21 branch
singletons), 228 seams: **GREEN 0, YELLOW 115, RED 113**,
**696 denial records** (A-CENSUS-UNVERIFIED 230,
A-EXTENT-UNVERIFIED 230, A-GEOMETRY-UNVERIFIED 115,
A-SECRET-HOST-UNVERIFIED 4, H-BOSS-EXIT 11, H-BRIDGE 6,
H-CHAPTER 8, H-MASTER 21, H-MASTER-RETURN 21, H-SECRET 8,
H-SECRET-RETURN 8, H-SKIP 5, O-BOUNDARY 29). Zero GREEN is
by design: no geometry, no graft claim. GREEN requires
supplied census geometry passing every `planSeam` gate plus
proven cluster caps (synthetic full-proof fixture is GREEN,
test-proven). Manifests go to a caller-chosen directory, not
committed. Census input is an audit summary, not raw map
parsing; producing it from a real pack is the next leg.

## Lane B — 196-map headless smoke gate + graft-denial audit

Patch `laneB-smoke.patch` (36,755 B, sha256
`9f0ab0f7ac82cee8d2e0045676c09ebcab867dbfda869a034db31a41e8668e30`,
3 new files +854/−0, +8 tests): `MapSmoke` headless runner
over the locked roster (175 chapter + 21 branch = 196);
every supplied map loads, boots in the real `Simulator`
(seed 1, skill 4), runs 35 idle tics; checks load error,
player start, exit presence (normal {11,52,197} / secret
{51,124,198}), boot/tick crash, tic stall, spawn-sector
validity; advisories NO_EXIT_LINE / MULTI_PLAYER_START /
PLAYER_DIED_IDLE. Absent slots are NOT_PRESENT by chapter —
never a pass, never a pack failure. Unbound MAP packs are
claimed exclusively by the first MAP chapter (no MAP01
double-count); explicit `CHAPTER:label` binding and
branch-WAD-name labelling supported, no branch lump invented.
Graft status uses the production path verbatim
(`campaignClusterSpecs()` + `SeamHost.prepareBaked`); every
denial carries an audit rule + verbatim reason, grouped —
the one-pass R29 work list. Real-pack leg is opt-in
(`-Dsmoke.wads=`/`SMOKE_WADS`, R27 Freedoom vars honoured);
no pack → early-return pass (CI no-skip baseline).

Freedoom 0.13.0 leg (lane-run, phase 1+2): **roster 196,
pass 68, fail 0, notPresent 128**, ticks 35; NO_EXIT_LINE ×3
(E2M8/E3M8/MAP30 boss finales, advisory by design). All 6
clusters HOST-DRIVEN FALLBACK, denials 2/1/1/3/1/1 — **graft
still denied**, all 9 seam denials at the trigger-line gate:
`CORRIDOR-TRIGGER-LINE` ×7 (5 clusters; interior authored
exit segment, not a one-sided vertical wall on the shelf
east edge) + `CORRIDOR-TRIGGER-COUNT` ×2 (E2M3>E2M4 have 5,
E3M1>E3M2 have 4; host must choose). No other rule fires —
bake/BSP/gap/entry/west-wall/floor/headroom/seg gates are
unreached behind the trigger gate, so R29 should expect the
next rule layer once trigger placement is solved. Fallback
remains correct and crossable; no graft acceptance claimed.
NOT_PRESENT 128: E5 9, E6 9, NRFTL 11, PLUTONIA 33, TNT 34,
RUST 16, DOOM2 branches 16 — Freedoom covers exactly its 68.

## Lane C — R28 prep (E3 continuation, renderer, MegaDooM)

Patch `laneC-r28-prep-combined.patch` (51,298 B, sha256
`9b8c19daf6f14ff6c2f2cdd2ced87252a875a830aff6950031b7ff593d80ece1`,
7 files +885/−60, +15 tests): the exact union of lane01
E3 continuation guards (+8), lane03 `OverlayScaler` clipping
(+5; narrow/portrait frames center-crop instead of
wrap/crash, in-bounds sampling byte-identical), and lane05
MegaDooM nested duplicate-key rejection (+2, fail-closed).
No file touched by more than one prep patch; no HUD/graft
conflict with R27.

Integrator doc-only fix (in feat commit): lane01's
`E3ContinuationPlan` doc and the pre-existing
`E3M1E3M2Cluster` doc (~StitchMask.kt:1395) still described
the pre-R27 simplified secret table. Both now cite the R27
per-chapter `secretLegs` table: E1/E2 (and 32-map chapter)
legs listed, **E3 has no leg and fails closed** (secret-
flagged exit advances as normal, never invents E3M9). Code
behaviour was already consistent; comment text only.

## Verified at integration

- JVM suite integrator-run (manual kotlinc 2.2.10 + JUnit
  Platform Console, JDK 21, TMPDIR under `~/workspace/`,
  run from repo root; 125 engine sources + 22 tools-wad):
  **746 tests found, 746 successful, 0 failed, 0 skipped/
  aborted**, 85 containers (723 base + 8 Lane B + 15 Lane C;
  gated census/smoke early-return pass-no-pack). @Test
  723 → 746 and production_sources 65 → 66 (new `MapSmoke.kt`)
  via `review_packet.py counts` base `8a8acd3` → feat
  `151f56c`.
- Python **135/135** integrator-run (corpus-oracle 58 + QA
  43 + scripts 34; scripts 16 → 34 with Lane A's 18).
- Auto-stitch compile+check integrator-reproduced: GREEN 0 /
  YELLOW 115 / RED 113, 696 denials, 33 files (above).
- Anchor unchanged by construction: `5eefbb22…` tic 1244,
  no playsim/sim/save files in diff; anchor replay not
  re-run. Corpus **0/8 — demo-sync parked, not closed, NOT
  claimed**. D5 FULL **10823 parked**.

## Honest UNTESTED / limits

- R28 head device-UNTESTED; R27-head device retest (HUD,
  denial detail, E2/E3 fallback crossing) still owed.
  Physical graft remains denied on real packs (trigger rules
  above); corridor synthesis / trigger-choice is the R29
  plan decision, Glenn's call.
- Smoke is 35 idle tics only: no movement/doors/combat/exit
  traversal. Real-pack evidence is Freedoom 68/196 only;
  remaining 128 slots need their packs supplied opt-in.
- Auto-stitch GREEN on a real pack is unproven (no census
  geometry supplied/run); Op4–Op30 generated, not Glenn
  tables; cluster cap 10,000 / score floor 70 remain assumed
  planner constants pending BLOCKMAP measurement.
- E3–E6 secret hosts unverified in-repo (fail-closed, no
  host invented). Android compile is CI evidence only;
  laptop bake → BLU B160V → Moto G acceptance still owed.

## Rollback

Revert feat commit `151f56c` plus this docs/QA commit:
auto-stitcher, smoke gate, and prep patches return to R27
form; no save-format, playsim, or bake-format change.

PR #11 merge remains Glenn's call after CI green on the
final head + independent review.
