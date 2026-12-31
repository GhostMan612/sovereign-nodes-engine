# UltraDooM / Sovereign Nodes Engine — Round 26 integration

Date: 2026-12-20 (CST). Base `f95f41f` (R25 QA head, draft
PR #11, JVM suite 698/698, Python 117/117). Clean-room Route B:
no Doom source consulted, no WAD/music/pack payload in git, no
BYO/import/SAF, no workflow edits.

Glenn's go-ahead despite flags
`call_01a294f56e21755eb5505710c971d8e6` +
`call_01a2950c1689712181e841dadc50b90c` covered this integrator.
**Lane02 (secret-exit table) is flag-excluded**: NEW flag
`call_01a2950f5daa779ca5b229a255778493`; not read, not applied,
not pruned — pending Glenn's fresh go-ahead naming that flag.
Only lane01 integrated this round.

## Lane integrated (1/2, feat commit `42d38dd`)

- **Lane01 E3 cluster, plan shape** (patch 51,227 B, sha256
  `6fa63c0e938539e454fa499c247f0163b744c60d6950a6188da39a7ee8955e7c`,
  6 files +874/−41): the in-repo stitch plan ends at
  `CLUSTER E3M1+E3M2 702 linedefs` — there is no E3M3 census,
  seam score, or cluster assignment in-repo, so E3M3 is NOT
  grafted (inventing it would be a Glenn plan change, not this
  patch; E3M3 starts single-map after the cluster exit).
  Sixth physical cluster E3M1+E3M2: `StitchMask`
  `E3M1E3M2Cluster` (census 702/107, secret/computer-map census
  null = UNVERIFIED; entry seam = shared
  `E2M5E2M8E2M9Plan.E2M8Boss.exitSeam` bridge virtual+vista;
  internal E3M1→E3M2 physical+vista; exit E3M2→E3M3 chapter
  virtual+vista, pattern-inferred, never physical into
  unplanned E3M3); `StitchBake` `op3E3M1E3M2Spec()`
  (`OP3-E3M1-E3M2`, no Op4 invented); `SeamCaller`
  `campaignClusterSpecs()` = 6 clusters in route order
  (opening, rejoin, E1M6+E1M7, E2M1–E2M4, E2M6+E2M7,
  E3M1+E3M2) through the generic prepare/route/save-load/
  status paths; `EngineHost` comment-only. Guards now name
  secret {E1M9,E2M9,E3M9} / boss {E1M8,E2M8,E3M8}; E3M8 boss
  and E3M9 secret singletons in no spec. No E3 secret host/leg
  asserted (none verified in-repo; secret-flagged cluster exit
  advances to E3M3, never invents E3M9). +13 tests, suite
  698 → 711.

## Device truth (Glenn screenshot, 20 Dec 2026 14:05 CST)

A current build WAS running on device (tier=STANDARD,
mode=RETRO, DEMO, HUD 50/100) and **all four shown clusters
reported HOST-DRIVEN FALLBACK — GRAFT DENIED**
(OP1-E1M1-E1M3 reasons=2, OP1-E1M4-E1M5 reasons=1,
OP2-E1M6-E1M7 reasons=1, OP2-E2M1-E2M4 reasons=3).
Fail-closed fallback is therefore proven on device; the
physical graft is NOT yet accepted on a real pack.
Denial-reason detail/fix is the next device lane — this round
adds a 6th spec through the same fail-closed path, it does
not fix graft denial. Earlier APK truth stands: installed/
tested by Glenn, joystick/button layout and Doomguy-photo
start/escape menu configured from that testing, BLU load
slow/choppy 16 Dec 2026. The R26 head itself is device-
UNTESTED.

## Verified at integration

- Patch `git apply --check` clean on pristine `f95f41f`,
  applied unchanged; `git diff --check` clean.
- JVM suite **711/711** integrator-run (manual kotlinc 2.2.10
  + JUnit Platform Console, JDK 21, TMPDIR under
  `~/workspace/`; 118 engine sources 681/681, 71 containers +
  22 tools-wad sources 30/30, 11 containers, 0 failed).
- Python **117/117** integrator-run (corpus-oracle 58 + QA 43
  + scripts 16, `unittest discover` per CI).
- Counts derived `review_packet.py counts` base `f95f41f` ->
  feat `42d38dd`: @Test 698 -> 711, production_sources 65 -> 65.
- Anchor unchanged by construction: `5eefbb22…` tic 1244, no
  playsim/sim/save files in diff; anchor replay not re-run.
  Corpus **0/8 — demo-sync NOT claimed**. D5 FULL **10823
  parked**.

## Honest UNTESTED / limits

- Real-pack OP3-E3M1-E3M2 graft vs host-driven fallback
  (graft denied on device for the four shown clusters, above),
  6-cluster boot cost, seam-transit arrival, mid-cluster
  save/load: UNTESTED (synthetic fixtures only).
- E3M3+ shape, E3 secret host/leg, per-episode
  `CampaignMaps.secretExitTarget` table: unverified/unchanged;
  lane02 secret-exit patch flag-excluded (above), Glenn call.
- Menu status strip cap 3 lines: 4th/5th/6th cluster lines
  logcat + debug HUD only.
- Android compile is CI evidence only. Laptop Freedoom bake →
  BLU B160V → Moto G acceptance still owed; bake must report
  GRAFTED vs fallback + reasons per cluster (now six).

## Rollback

Revert feat commit `42d38dd` plus this docs/QA commit:
campaign returns to five clusters (E3M1/E3M2 single-map),
README/START-HERE return to R25 form; no save-format,
playsim, or bake-format change to unwind.

PR #11 merge remains Glenn's call after CI green on the final
head + independent review.
