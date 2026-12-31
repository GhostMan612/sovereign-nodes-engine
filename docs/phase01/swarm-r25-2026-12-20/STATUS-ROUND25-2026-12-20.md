# UltraDooM / Sovereign Nodes Engine — Round 25 integration

Date: 2026-12-20 (CST). Base `da30d8a` (R24 QA head, draft
PR #11, JVM suite 684/684, Python 117/117). Clean-room Route B:
no Doom source consulted, no WAD/music/pack payload in git, no
BYO/import/SAF, no workflow edits.

Glenn's fresh go-ahead despite flag
`call_01a294c343e772679398e90a5115c7fe` covered this integrator's
inventory/read/apply/test/reviewer/Drive/git/CI/prune. Lane
go-aheads `call_01a294ae9879736bb962cf5b66091fa7` +
`call_01a294ae9783766396f32a96af0aab06` covered the lanes.

## Lanes integrated (2/2, feat commit `95be049`)

- **Lane01 E2M5–E2M7 span, plan shape** (patch 58,876 B, sha256
  `37c8736a57c0fe3e0ac9f2860462d626a37617187300e3a1c0f5d7c4d1068484`,
  6 files): stitch plan is explicit — SINGLETON E2M5 secret host,
  VIRTUAL-ONLY E2M9, CLUSTER E2M6+E2M7, SINGLETON E2M8 boss.
  A literal E2M5+E2M6+E2M7 lump would inert E2M5's secret exit
  and destroy the E2M9 route; that remains a Glenn plan change,
  not this patch. `StitchMask` gains `E2M6E2M7Cluster`
  (double-rejoin entry: E2M5 skip virtual+vista, E2M9 secret
  return virtual no-vista; internal E2M6→E2M7 physical+vista;
  exit E2M7→E2M8 virtual) + `E2M5E2M8E2M9Plan` hard-break
  singletons with shared seam objects; `StitchBake`
  `op3E2M6E2M7Spec()` (`OP3-E2M6-E2M7`); `SeamCaller`
  `campaignClusterSpecs()` = 5 clusters in route order through
  the generic prepare/route/save-load/status paths;
  `EngineHost` comment-only. +14 tests, suite 684 → 698.
- **Lane02 device-truth docs** (patch 4,500 B, sha256
  `f99acfd07e2a9582f25c624fde476272036acda81b4dfdde173412a557fdcc77`,
  README + START-HERE): blanket "device UNTESTED" scoped to
  current head. Truth (Glenn, corrected 20 Dec 2026): an earlier
  APK WAS installed and tested by Glenn; joystick/button layout
  and Doomguy-photo start/escape menu were configured from that
  testing; BLU load slow/choppy 16 Dec 2026. Changes since that
  build, including current head, are device-UNTESTED. Dated
  STATUS/QA records deliberately not rewritten.

## Verified at integration

- Both patches `git apply --check` clean on pristine `da30d8a`,
  applied unchanged; `git diff --check` clean; 8 files
  +1083/−47 in feat commit.
- JVM suite **698/698** integrator-run (manual kotlinc 2.2.10 +
  JUnit Platform Console, JDK 21, TMPDIR under `~/workspace/`;
  117 engine sources + 22 tools-wad, 78 containers, 0 failed).
- Python **117/117** integrator-run (scripts 16 + QA 43 +
  corpus-oracle 58).
- Counts derived `review_packet.py counts` base `da30d8a` ->
  feat `95be049`: @Test 684 -> 698, production_sources 65 -> 65.
- Anchor unchanged by construction: `5eefbb22…` tic 1244, no
  playsim/sim/save files in diff; anchor replay not re-run.
  Corpus **0/8 — demo-sync NOT claimed**. D5 FULL **10823
  parked**.

## Honest UNTESTED / limits

- Real-pack OP3 E2M6+E2M7 graft vs host-driven fallback, 5-cluster
  boot cost, seam-transit arrival building the lump, mid-cluster
  save/load: UNTESTED (synthetic fixtures only).
- Secret leg: plan declares E2M5→E2M9 + E2M9→E2M6 return and the
  graft accepts the return seam, but live
  `CampaignMaps.secretExitTarget` simplified table still gives
  E2M5 secret exit no target and E2M9 return to E2M4. All-episode
  campaign-data fix remains Glenn's call, not changed.
- Menu status strip cap 3 lines: 4th/5th cluster lines logcat +
  debug HUD only.
- Current-head device UNTESTED (see device truth above); Android
  compile is CI evidence only. Laptop Freedoom bake → BLU B160V
  → Moto G acceptance still owed; bake must report GRAFTED vs
  fallback + reasons per cluster (now five).

## Rollback

Revert feat commit `95be049` plus this docs/QA commit: campaign
returns to four clusters (E2M6/E2M7 single-map), README/START-HERE
device wording returns to R24 form; no save-format, playsim, or
bake-format change to unwind.

PR #11 merge remains Glenn's call after CI green on the final
head + independent review.
