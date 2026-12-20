# UltraDooM / Sovereign Nodes Engine — Round 21 integration

Date: 2026-12-20 (CST). Base `708b6d2` (R20 QA head, draft
PR #11, suite 667/667). Clean-room Route B: no Doom source
consulted, no WAD/music/pack payload in git, no BYO/import/SAF,
no workflow edits. Glenn's go-ahead despite flags
`call_01a2941614c471278c74d2f1f3c8f546`,
`call_01a294161236769881167f61d34edebf`,
`call_01a294161a19756791d9c764c5669d92` authorized this round
(inventory/read/implement/test/integrate/reviewer/Drive/git/
CI/prune at PR #11 head `708b6d2`).

## Lanes integrated

- **Lane01 cluster** (patch 29,141 B vs `708b6d2`, 4 files,
  +353/−52; integration feat commit `946df5b`): third physical
  cluster E1M6+E1M7 + E1M8 boss singleton guard.
  - `StitchBake.op2E1M6E1M7Spec()`: name `OP2-E1M6-E1M7`,
    origins/seams verbatim from `E1M6E1M7Cluster`, hard-break
    guards `secretMaps={E1M9}`, `bossExitMaps={E1M8}` — a spec
    smuggling either singleton into the lump denies at bake.
  - `SeamCaller.campaignClusterSpecs()` = opening + rejoin +
    E1M6+E1M7 in route order; E1M8/E1M9 deliberately absent.
    The generic R19 paths (pack-install prepare, on-demand
    `preparedClusterFor`/`specForPosition`, `startCampaignEntry`,
    `enterSeamNext` seam-transit arrival, cluster-save load by
    lump name) wire the new cluster with no host logic change;
    arrival/entry at E1M8 or E1M9 matches no spec and enters
    the single map. Campaign order unchanged:
    …E1M4+E1M5 -> E1M6+E1M7 -> E1M8 -> E2M1.
  - `isConsecutiveCluster` boss-singleton guard (new): in an
    episode (E#) chapter a candidate reaching the finale itself
    is refused — `E1M6+E1M7+E1M8`, `E1M7+E1M8`, lone `E1M8` can
    never stitch-route/bind/rebase, mirroring the bake gate.
    MAP-style chapters keep the plain finale bound.
  - `EngineHost.kt` comments only (third cluster + singleton
    arrivals); Android compile is CI evidence.
  - +5 tests (ClusterPreparationTest 10 -> 15): spec list/
    order/seams/guards, no E1M8/E1M9 in any spec, exact-position
    routing, independent fail-closed prepare, boss-reaching
    refusals, E1M6 single fallback, exit -> E1M8 exactly once,
    secret exit invents no E1M9, full chain opening -> rejoin
    -> E1M6+E1M7 -> E1M8 single -> E2M1, cluster-save routing
    key. SNSV/playsim/sim/renderer/save-format untouched.
- **Lane03 device-docs** (patch 27,335 B, 7 files docs-only):
  device acceptance package at `708b6d2`
  (`docs/phase01/DEVICE-ACCEPTANCE-708B6D2.md`: laptop Freedoom
  bake -> BLU B160V -> official-WAD/Op1 bake -> Moto G 2025,
  cold-start/ANR, seam checks, GRAFTED vs fallback reporting,
  Q5/Q32, latch spot-check, pass/fail per phase, D15 close-out)
  + stale fixes (FE1EE2C superseded banner, ANDROID-LAPTOP-LEG
  pointer, docs/qa/README through R20, device template head/
  suite, README/START-HERE package pointer). Integrator then
  updated README/START-HERE/docs-qa-README truth to R21
  (672/672, third cluster, lane02 flag-excluded below).
  - Package checks are two-cluster (`708b6d2` state): extend to
    E1M6+E1M7 (graft/fallback, boot cost ×3, mid-cluster
    save/load, E1M8 boss-death exit) at bake time.
  - **Follow-up (recorded, not implemented R21):**
    `EngineHost.status` carries per-cluster GRAFTED/fallback
    text but no UI/log surface renders it outside the
    fatal-pack screen (lane03 grep-verified). A status-surface
    lane is owed before device mode determination can be
    read directly instead of behaviourally.

## Lane flag-excluded (not integrated)

- **Lane02 Python verifier**: DONE as a lane (patch observed
  apply-clean, Python 117/117 lane-run) but its final cleanup/
  re-verify exec flag-stopped
  `call_01a2941ae04b779592f2a4714a66e5b7`. Per instruction it was
  **not integrated, not re-verified, not read for integration,
  and not pruned** (incl. verify-apply/tmp) — flag-excluded
  pending Glenn's go-ahead naming that call. Python suite
  therefore stays **111/111**; the duplicate-key last-wins
  follow-up remains open (fail-closed direction).

## Verified at integration

- JVM suite **672/672** (642 engine-core+vanilla+ext + 30
  tools-wad; 0 skipped/failed), integrator manual kotlinc
  2.2.10 + JUnit Platform Console run in the shared clone,
  JDK `~/workspace/toolchains/jdk-21.0.13.1+2`, TMPDIR under
  `~/workspace/` (never `/tmp`). Counts derived
  `review_packet.py counts` base `708b6d2` -> feat head
  `946df5b`: @Test 667 -> 672, production_sources 65 -> 65.
- Python **111/111** (corpus-oracle 58 + QA 43 + scripts 10;
  lane02 excluded). `qa_validate` on `docs/qa/runs` after this
  filing: see QA record / CI `python-tools`.
- Anchor unchanged: `5eefbb22…` tic 1244 replay match stands
  by construction (no playsim/sim/renderer/save files in the
  diff); anchor replay itself **not re-run** this round (needs
  the real pack; not in JVM suite). Corpus **0/8 — demo-sync
  NOT claimed**. D5 FULL **10823 parked**.
- Both patches applied cleanly to pristine `708b6d2` in the
  shared clone, no overlap (lane01 code, lane03 docs).

## Honest UNTESTED / limits

- **Real-pack acceptance UNTESTED**: OP2-E1M6-E1M7 bake/graft
  on authored E1M6/E1M7 (synthetic rooms only; GRAFTED vs
  host-driven fallback unknown), three-cluster boot cost,
  seam-transit arrival building the lump, mid-cluster
  save/load, E1M8 boss-death exit in the real campaign flow,
  plus R19/R20 carry-overs.
- **Device UNTESTED**: no BLU B160V / Moto G run; EngineHost
  comment-only this round, Android compile is CI evidence.
- Assumed (guarded): spec name `OP2-E1M6-E1M7` (Op2 naming from
  StitchMask) is now the lump/save routing key; boss-singleton
  guard covers all E# chapters (E5/E6 SIGIL naming already
  labelled assumed) — revisit there if a SIGIL cluster must
  end at M8.
- MaskState SNSV persistence, thinker dormancy, sky/music
  crossfade remain host/save duties, unchanged.

## Rollback

Revert the R21 feat commit `946df5b` plus this docs/QA commit:
E1M6 returns to single-map play, E1M8 behaviour unchanged,
opening/rejoin routing unchanged except the finale-reaching
candidate guard (refuses only shapes no spec produces), device
package/docs revert with it. No save-format, playsim,
bake-format, or campaign-order change to unwind. Lane02 is
untouched by rollback (flag-excluded, above).

PR #11 merge remains Glenn's call after CI green on the final
head + independent review.
