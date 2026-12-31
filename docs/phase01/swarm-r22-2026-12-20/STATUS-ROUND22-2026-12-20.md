# UltraDooM / Sovereign Nodes Engine — Round 22 integration

Date: 2026-12-20 (CST). Base `303f6d9` (R21 QA head, draft
PR #11, suite 672/672). Clean-room Route B: no Doom source
consulted, no WAD/music/pack payload in git, no BYO/import/SAF,
no workflow edits. Glenn's go-ahead despite flags
`call_01a2943213e670ef885d9726461e563d`,
`call_01a294320ad770cbae18cc7f42c4663f` authorized this round.

## Lane integrated

- **Lane02 status** (patch 23,235 B vs `303f6d9`, 5 files,
  +418/−0; integration feat commit `f249d2b`): GRAFTED status
  surface — the R21 recorded follow-up. `EngineHost.status`
  per-cluster GRAFTED / host-driven-fallback text previously
  rendered only on the fatal-pack screen; device mode was
  behavioural only.
  - `SeamHost.kt` (+75): honest formatter.
    `SeamHostSession.statusLine()` short HUD-safe line
    (uppercase TinyFont charset, ≤76 chars):
    `SEAM OP1-E1M1-E1M3: GRAFTED CORRIDORS=2`,
    `SEAM …: HOST-DRIVEN FALLBACK - GRAFT DENIED REASONS=n`;
    fallback-with-no-reason says so explicitly. Fail-closed:
    fields contradicting mode (GRAFTED with denial reasons /
    no graft / no corridors; fallback with graft attached)
    report `INCONSISTENT STATE - TREAT AS FALLBACK`, never
    GRAFTED. `logLine()` = status + evidence one line
    (corridor seam ids when grafted; denial reasons verbatim,
    whitespace flattened, when fallback).
    `SeamHost.statusLines/logLines(sessions)` preserve caller
    (campaign) order; empty ⇒
    `SEAM: NO CLUSTER PREPARED - SINGLE-MAP` (never
    blank-as-grafted).
  - `Hud.kt` (+14): `Screens.drawSeamStatus(fb, lines)` — up
    to 3 lines in the bottom margin (y=178/185/192) of a
    320×200 menu frame, below the last 7-row menu entry;
    extras dropped, never wrapped over menu rows. Cosmetic.
  - `EngineHost.kt` (+36): `seamStatusLines` exposed;
    `Log.i("SovereignNodes", "seam-status [<where>] …")` at
    prepare (per cluster, incl. bake-DENIED with reasons),
    pack-install, cluster-start, seam-enter-next; logging
    wrapped in `runCatching` (can never crash/block host).
    Main-menu and pause-overlay frames draw the strip.
  - `MainActivity.kt` (+16): debug-HUD readout (same
    translucent treatment + 250 ms poll as tier/mode) showing
    `host.seamStatusLines`, top-start, always visible in
    `DemoScreen`.
  - `SeamStatusSurfaceTest.kt` (+277, new, 6 tests): grafted
    line/log exact, fallback line + denial reasons verbatim
    in log + HUD charset/length, empty⇒single-map + caller
    order, inconsistent never claims GRAFTED (3 shapes),
    strip draws only y≥178 + caps at 3 + empty draws
    nothing, Android wiring source-scan (log points,
    menu/pause strip, debug HUD; NoByoSafTest pattern).
  - Purely additive; no playsim/sim/renderer/save/SNSV file
    touched; `status` string contract unchanged.

## Lane flag-excluded (not integrated)

- **Lane01 Python verifier**: NEW flag
  `call_01a294332a6373e4a51f9f3c1fb2df62` — untouched: not
  read, not applied, not pruned (incl. `swarm-r21/lane02` and
  `swarm-r22/lane01` dirs), pending Glenn's go-ahead naming
  that call. Python suite therefore stays **111/111**; the
  duplicate-key last-wins follow-up remains open
  (fail-closed direction).

## Verified at integration

- JVM suite **678/678** (606 engine-core + 34 engine-vanilla
  + 8 engine-ext + 30 tools-wad; 0 skipped/failed),
  integrator manual kotlinc 2.2.10 + JUnit Platform Console
  run in the shared clone, JDK
  `~/workspace/toolchains/jdk-21.0.13.1+2`, TMPDIR under
  `~/workspace/` (never `/tmp`). Counts derived
  `review_packet.py counts` base `303f6d9` -> feat head
  `f249d2b`: @Test 672 -> 678, production_sources 65 -> 65.
- Python **111/111** (corpus-oracle 58 + QA 43 + scripts 10;
  lane01 excluded). `qa_validate` on `docs/qa/runs` after
  this filing: see QA record / CI `python-tools`.
- Anchor unchanged: `5eefbb22…` tic 1244 replay match stands
  by construction (no playsim/sim/save files in the diff);
  anchor replay itself **not re-run** this round (needs the
  real pack; not in JVM suite). Corpus **0/8 — demo-sync
  NOT claimed**. D5 FULL **10823 parked**.
- Patch applied cleanly (`git apply --check` + apply) to
  pristine `303f6d9` in the shared clone.

## Honest UNTESTED / limits

- **Android compile is CI evidence only** (no Android SDK on
  VM): `android.util.Log`, Compose `Text` readout, and
  EngineHost render calls are source-reviewed + grep-pinned
  by test, not compiled here.
- **Device UNTESTED**: strip/readout legibility on BLU B160V /
  Moto G, logcat capture during device acceptance, and
  real-pack GRAFTED-vs-fallback values remain for the device
  package. This lane makes them readable; it does not prove
  what they will say. Real-pack graft/menu acceptance
  (three clusters, boot cost ×3, mid-cluster save/load,
  E1M8 boss-death exit) unchanged UNTESTED.
- Strip caps at 3 clusters (current campaign count); a 4th
  cluster would still appear in log + debug HUD but not the
  menu strip — revisit if a fourth cluster lands.

## Rollback

Revert the R22 feat commit `f249d2b` plus this docs/QA
commit: status returns to fatal-screen-only; no save-format,
playsim, bake-format, or campaign-order change to unwind.
Lane01 is untouched by rollback (flag-excluded, above).

PR #11 merge remains Glenn's call after CI green on the final
head + independent review.
