# Sovereign Nodes Engine · Phase 01

**Current state (R51, base `de7288f`, feat `ff432e1`, draft PR #11):** R51 (base `de7288f`, feat `ff432e1`, Glenn push approval 22 Dec 22:51 CST): Op1 merged host routing (sector ranges, key-clear first entry, secret advance-from-E1M3, E1M9 return snapshot 2256,4512 facing 0, E1M5->E1M6, landingAngle; inert until merged cluster registered + build patch/bake proof; re-reviewer PASS-with-findings 25/25) + startStairs vanilla 7/8/100/127 whole-flight chain + closedTexName lower-texture fix (reviewer PASS 16/16); census NOT re-measured GREEN0/YA111/RED117 denials767 stands, Python 206/206, corpus 0/8 parked, device UNTESTED. Prior R50: E4 chapter-structure guard — `_check_chapter_structure` now covers **all 11/11 chapters** (E1/E2/E3/E4/NRFTL/DOOM2/PLUTONIA/TNT/RUST/E5/E6), E4 was the last hole; E4M8 finale/E4M9 secret role from existing data, `SECRET_LEGS` omits E4 so E4M8>E4M9 stays secret-host-unverified, no invented secret leg/host/return/boss/Master branch, secret leg virtual; probes 15/17 accepted at base -> 17/17 rejected (reviewer own 31: 18 -> 30/31 rejected), valid manifest byte-identical; one non-blocking generic finding `route_maps` intra-op reorder accepted identically E1/E5; scripts only, schema /8 unchanged, no Kotlin; census NOT re-measured, **GREEN 0/YELLOW-AIRLOCK 111/RED 117**, denials **767**, k=0 stands; suite **837/837** (CI, unchanged), Python **206/206** (scripts 103+qa 45+corpus 58; R49 201 was subcase counting), corpus 0/8 parked. Device UNTESTED R50 head; R45-reviewer/device-package flags untouched. 

**R49 ( base `e8dd56c`, feat `d0e8930`, draft PR #11):** skip seams (normal exit of a verified secret host: E1M3->E1M4, E2M5->E2M6, MAP15->MAP16 DOOM2/PLUTONIA/TNT — exactly 5) are mainline now, bucketing under the same geometry/score/cap/boundary gates and cluster-joining host to return around the secret singleton; secret leg + return stay verbatim hard breaks, secret map never co-resident. Op1 is one 5-map mainline cluster E1M1–E1M5 + E1M9 singleton (Python manifest OP01-C1 YELLOW/OP01-C2 SINGLETON; Kotlin `E1M1E1M5Cluster`/`Op1StitchPlan`, `ClusterPlan` HARD_VIRTUAL drops skip, secret advance once-only, return arrival idempotent/no double checkpoint). Hallway geometry measured E1M3->E1M4 only (64u horizontal exit, headroom 72, floor 144->0, 6 stairs @24); other four skips unverified YELLOW, no GREEN claimed. Merged lump NOT baked — runtime still opening+rejoin sub-units pending hallway corridor + mid-cluster secret-exit proof. `SkipLiftTest` +4 (incl. tamper fail-closed), Kotlin +3; schema /8 unchanged; census NOT re-measured, R38 **GREEN 0/YELLOW-AIRLOCK 111/RED 117**, denials **767**, clusters **85**, k=0 stands (built-in compile YELLOW120/RED108 clusters76 is not the official census); suite **837/837** (CI, no local JVM), Python **201/201**, corpus 0/8 parked. Device UNTESTED R49 head; E4/R45-reviewer/device-package flags untouched.

**R47 ( base `9172fb0`, feat `e1656b5`, draft PR #11):** lane E5/E6 SIGIL guards only (E4 lane flag-stopped during probe execution and flag-excluded — no patch, probe untouched, exact flag ID not exposed to lane/integrator, no retry; Glenn go-ahead flags `call_01a29e18a4da7232a5da62a5ce26bdeb`/`call_01a29e18a28a767b8c129a923eafdbf4` covered) — E5/E6 roster/seam skeletons re-derived in manifest `check` via `_check_chapter_structure` (E1+E2+E3+E5+E6+NRFTL+DOOM2+PLUTONIA+TNT+RUST — every chapter except E4), relabelled boss-exit/unverified-secret/boundary/chapter GREEN, invented/deleted seams, role/host/placement flips, negative/bool numerics fail closed (15 post-patch tamper mutations; no base probe count claimed), E5/E6 secretLegs fail-closed and secret hosts stay unverified — no invented secret leg/host/boss/cluster, schema /8 unchanged, no Kotlin touched; census NOT re-measured, R38 schema/8 **GREEN 0/YELLOW-AIRLOCK 111/RED 117**, denials **767**, clusters **85**, k=0 stands; suite **834/834** (CI, no local JVM), Python **192/192**, corpus 0/8 parked. Device UNTESTED R47 head; R45 reviewer flag `call_01a29cbdb7fa70fbb61f028bf75d22d1` still owed; device-package flag untouched.

**R46 (base `600fc8a`, feat `afacb1a`, draft PR #11):** lanes E1–E3 + RUST guards (Glenn go-ahead flag `call_01a29cf0251671e79bbde0173b8546b2` covered) — E1/E2/E3 + RUST roster/seam skeletons re-derived in manifest `check` via `_check_chapter_structure` (E1+E2+E3+NRFTL+DOOM2+PLUTONIA+TNT+RUST), relabelled secret/boss-exit/bridge/boundary/unverified-host GREEN, invented/deleted seams, role/placement flips, negative/bool numerics fail closed (10/10 E1–E3 tamper probes rejected post-patch; RUST 13/14 accepted at base, 0/14 post-patch), E3 secret host stays unverified and RUST secretLegs fail-closed — no invented secret leg/host/boss/cluster, schema /8 unchanged, no Kotlin touched; census NOT re-measured, R38 schema/8 **GREEN 0/YELLOW-AIRLOCK 111/RED 117**, denials **767**, clusters **85**, k=0 stands; suite **834/834** (CI, no local JVM), Python **187/187**, corpus 0/8 parked. Device UNTESTED R46 head; R45 reviewer flag `call_01a29cbdb7fa70fbb61f028bf75d22d1` still owed; device-package flag untouched.

**R45 ( base `23388c8`, feat `1a6220d`, draft PR #11):** lanes Plutonia + TNT guards (Glenn go-ahead flags `call_01a29cb4f3247562b71ce7dca0369bcf`/`call_01a29cb4f4fe70358c3314e7b4611e2e` covered) — PLUTONIA + TNT roster/seam skeletons re-derived in manifest `check` via `_check_chapter_structure` (NRFTL+DOOM2+PLUTONIA+TNT), relabelled secret/boss/master GREEN, role/host flips, invented/deleted seams, negative/bool numerics fail closed, final-4 TNT seams stay RED/host, no invented secret leg/boss/cluster, schema /8 unchanged, no Kotlin touched; census NOT re-measured, R38 schema/8 **GREEN 0/YELLOW-AIRLOCK 111/RED 117**, denials **767**, clusters **85**, k=0 stands; suite **834/834**, Python **177/177**, corpus 0/8 parked. Device UNTESTED R45 head.

**R44 (base `d61631b`, feat `a5d56bb`, draft PR #11):** lane Doom II guards only (plutonia lane flag-excluded `call_01a29ca8279f703bbe6c863ab7b8ee04` untouched no clone/patch/report) — DOOM2 roster/seam skeleton re-derived in manifest `check` via generalized `_check_chapter_structure` (NRFTL+DOOM2), relabelled secret GREEN/invented seam/role/numerics fail closed, no invented secret leg/boss, schema /8 unchanged, no Kotlin touched; census NOT re-measured, R38 schema/8 **GREEN 0/YELLOW-AIRLOCK 111/RED 117**, denials **767**, clusters **85**, k=0 stands; device-package lane flag untouched; suite **834/834**, Python **167/167**, corpus 0/8 parked. Device UNTESTED R44 head.

**R43 (base `58fdfdc`, feat `357e2d8`, draft PR #11):** lane NERVE guards only (doom2 lane flag-stopped `call_01a29bcada91736cbb7664cdd75b8460` excluded untouched) — NRFTL roster/seam skeleton re-derived in manifest `check`, relabelled MAP08→MAP09 boss-exit GREEN fails closed, no invented secret leg, finale MAP09 generic rule, Master overlay LEVEL4, schema /8 unchanged; census NOT re-measured, R38 schema/8 **GREEN 0/YELLOW-AIRLOCK 111/RED 117**, denials **767**, clusters **85**, k=0 stands; device-package lane flag untouched; suite **834/834**, Python **162/162**, corpus 0/8 parked. Device UNTESTED R43 head.

**R42 (base `a27a844`, feat `4708634`, draft PR #11):** lane audio only (doom2 flag-stopped `call_01a29bb275f675458bad239237ccba15` excluded untouched) — audio fail-closed NaN stack (coerceIn fail-open fixed, limiter/mixer/positional hang/MUS-MIDI malformed/catalog cache/vorbis/deck/backwards-tic), 14 new tests; census NOT re-measured, R38 schema/8 **GREEN 0/YELLOW-AIRLOCK 111/RED 117**, denials **767**, clusters **85**, k=0 stands; device lane flag untouched; suite **833/833**, Python **157/157**, corpus 0/8 parked. Device UNTESTED R42 head.

**R41 ( base `fedf4dc`, feat `6de18b8`, draft PR #11):** lanes SIGIL+renderer — SIGIL hard seams (boss-exit, unverified secret host, chapter, Operation-boundary) enforced RED/host/unjoined in manifest `check`, never grafted/airlocked/co-resident, schema /8 unchanged; renderer spectre fuzz, fake contrast, fire-sky cache hardening; census NOT re-measured, R38 schema/8 **GREEN 0/YELLOW-AIRLOCK 111/RED 117**, denials **767**, clusters **85**, k=0 stands; device lane flag untouched; suite **819/819**, Python **157/157**, corpus 0/8 parked. Device UNTESTED R41 head.

**R40, base `5694357`, feat `643d364`, draft PR #11):** lane E4 guards only (Glenn go-ahead despite flag `call_01a29ac9769671bf931b9ee131106c85`) — census mirror never weaker than engine: floor-step magnitude gate, census load fail-closed on out-of-engine-range portal_width/min_stub, negative counts, headroom below -1/half-sentinel, impossible assembly count `G-TRIGGER-ASSEMBLY` RED/host however `airlock_proven` claims, manifest check rejects non-sentinel negative headroom; schema stays /8, no in-range bucket rule changed; census NOT re-measured, R38 schema/8 **GREEN 0/YELLOW-AIRLOCK 111/RED 117**, denials **767**, clusters **85**, k=0 stands, final-4 RED/host; device lane flag untouched; suite **814/814**, Python **155/155**, corpus 0/8 parked. Device UNTESTED R40 head.

**R39 (base `00863af`, feat `6d40204`, draft PR #11):** lane01-dynamic only — dynamic-sector final-4 reachability bound as spec (5 obligations: mover inventory, no competing mover + acyclic neighbour proof, activation reachability, standable window/timing, entry path; any gap denies RED/host, conversion at best YELLOW-AIRLOCK NOT GRAFTED), no conversion implemented; denying tests for manual-door/locked-door/tagged-lift mover shapes + any dynamic census claim fails closed schema/8; census NOT re-measured, R38 schema/8 **GREEN 0/YELLOW-AIRLOCK 111/RED 117**, denials **767**, clusters **85**, k=0 stands, final-4 RED/host; E4 flag-excluded `call_01a29a6be3e37358aab2a42952a1e0be` untouched (no clone), device lane flag untouched; suite **814/814**, Python **154/154**, corpus 0/8 parked. Device UNTESTED R39 head.

**R38 (base `332becb`, feat `a868911`, draft PR #11):** producer emits pool-min + per-unit headroom, official census re-measured schema/8 **GREEN 0/YELLOW-AIRLOCK 111/RED 117**, denials **767**, clusters **85**, k=0 final-4 conversions (all trigger units all-low; synthesized void ceiling floor+56 converts none, RED/host stands, airlock NOT GRAFTED); schema/7 step confirmed R37 forecast denials 763 exact; auto-stitch/8 `G-FRONT-HEADROOM` graft vs `A-AIRLOCK-HEADROOM` airlock, dynamic reachability spec-only; flagged device lane `call_01a299bf1a2c7737998fe18feac2888b` untouched; suite **813/813**, Python **154/154**, producer synthetic 18/18, corpus 0/8 parked. Device UNTESTED R38 head.

**R37 (base `9f18651`, feat `7f25dd8`, draft PR #11):** RED117 decomposition (113 structural + 4 mainline headroom 48–55 < 56, no safe conversion) + auto-stitch/7 `A-AIRLOCK-HEADROOM` denial (census NOT re-measured, producer owed; forecast **GREEN 0/YELLOW-AIRLOCK 111/RED 117**, denials **763**, clusters **85**) + scrollable seam readout verbatim (Glenn: fine as-is, just scrollable); lane03 device flag-excluded `call_01a299bf1a2c7737998fe18feac2888b`; device screenshots 21 Dec **VOID AIRLOCK NOT GRAFTED** live (build head unknown); suite **806/806**, Python **152/152**, corpus 0/8 parked.

**R36 (base `486c077`, draft PR #11):** measured cluster linedef cap 10,000 assumed → **65,535** (u16 ceiling, synthetic bake 42,718/65,535) + auto-stitch/6 sector-exit triggers; official census re-measured with cap mirror **GREEN 0/YELLOW-AIRLOCK 111/RED 117**, denials **759**, clusters **85** (13 RED→YA incl. RUST:MAP13>MAP14, airlock NOT GRAFTED); suite **796/796**, Python **150/150**, corpus 0/8 parked. Device UNTESTED R36 head.

**R35 (base `9f99c51`, draft PR #11):** headroom gate 64→56 = `PLAYER_HEIGHT` + sector-special-11 trigger (airlock-at-best, GREEN true-graft-only); lane03 cap flag-excluded `call_01a2974202097563ab7e7191f0a28852`; suite **792/792**, Python **146/146**, census not re-measured (R34 GREEN 0/YELLOW-AIRLOCK 97/RED 131, denials 773, clusters 99 stands), corpus 0/8 parked. Device UNTESTED R35 head.

**R34 (base `b0f1a24`, draft PR #11):** unified-all trigger assemblies (choice -1 = ALL distinct assemblies one trigger set, airlock-at-best, GREEN true-graft-only) + auto-stitch/5; census producer secret-field defect fixed (tag vs special, TNT:MAP05>06 false negative); measured official census **GREEN 0/YELLOW-AIRLOCK 97/RED 131**, denials **773**, clusters 99; suite **778/778**, Python **145/145**, corpus 0/8 parked; Freedoom smoke **68/0/128** fresh no flag, official R32 175/0/21 stands. RUST:MAP07 sector-11 exit + headroom/cap policy Glenn calls. Device UNTESTED R34 head.

**R33 ( base `58c90bc`, draft PR #11):** docs/QA-truth only; official-pack re-census 228 seams **GREEN 0/YELLOW 0/YELLOW-AIRLOCK 95/RED 133**, denials **777** (forecast YA 96/RED 132, conversion +48 vs producer R29 baseline, G-TRIGGER-COUNT 57->5 exact); Python **144/144**, auto-stitch check PASS, suite unchanged **775/775**, corpus 0/8 parked; smoke lane flag-stopped `call_01a29667184d772c85862fb04e8a9271` excluded untouched, smoke NOT run R33 (last R32 175/0/21). Device UNTESTED R33 head.

**R32 (base `a2ba3d1`, feat `17d21e1`):** lane01 XNOD/ZNOD + 32-bit child encoding and lane02 variable tag blocks integrated under Glenn go-ahead despite flags `call_01a29612a67e7170819a070a5137891f`/`call_01a296127d3a746599866049cbc56cf2`; suite **775/775** integrator-run, Python **144/144**, corpus 0/8 parked; official smoke **175/0/21**, clusters **6/6 VOID_AIRLOCK grafted 0 fallback 0 bake-denied 0**. Device UNTESTED R32 head.

**R31 partial (base `451460e`, feat `d523405`):** lane03 RED classifier only (lane01/02 then flag-excluded); CONTIGUOUS_CHAIN + common-front assemblies, auto-stitch/4 `red_groups`; suite **762/762** CI, Python **144/144**; RED 180 = 113 structural + 67 mainline, official conversion UNVERIFIED.

**R30 (base `c0002ab`, feat `d954d4b`):** Glenn A unified contiguous/perimeter assemblies; Freedoom grafted 0/9 airlock **9/9** fallback 0/9; suite **761/761**, Python **142/142**; official census GREEN 0/YELLOW-AIRLOCK 48/RED 180, smoke 174/1/21.

**R29 (base `9f27276`):**
Lane01 geometry integrated under Glenn go-ahead despite
flag `call_01a295955df876bb856f3983cafe9afc`; feat
`d23d63b`. Trigger assemblies (proof same special/kind +
front/back sector + collinear + contiguous, fail-closed,
explicit spec choice only) + per-seam GRAFTED →
VOID_AIRLOCK → HOST_DRIVEN_FALLBACK; airlock append-only,
REJECT-isolated, labelled **NOT GRAFTED**, GREEN
true-graft-only (YELLOW-AIRLOCK bucket). Freedoom 0.13.0
smoke integrator-run: **pass 68, fail 0, notPresent 128**
of 196; **grafted 0/9, void-airlock 7/9, fallback 2/9**
(E2M3>E2M4 + E3M1>E3M2 need explicit spec choices).
Auto-stitch: GREEN 0 / YELLOW 115 / YELLOW-AIRLOCK 0 /
RED 113, 696 denials. JVM suite **756/756**
integrator-run (746 + 10, 0 failed/skipped), Python
**138/138** (58 + 43 + 37), anchor `5eefbb22…` tic 1244
(not re-run; no playsim diff), D5 FULL **10823 parked**,
corpus **0/8 — demo-sync parked, not closed, NOT
claimed**, no DNA headers, production_sources 66; SNSV
untouched. R29 head device-UNTESTED (earlier APK tested
by Glenn, screenshot graft-denied fallback; airlock walk
owed).

**R28 (base `8a8acd3`):**
Lane A deterministic auto-stitcher, Lane B 196-map headless
smoke gate, and Lane C R28 prep (E3 continuation guards,
`OverlayScaler` clipping, MegaDooM nested duplicate keys)
integrated; feat `151f56c`. Auto-stitch default census:
196 maps, 30 Operations, 81 clusters, 228 seams —
**GREEN 0 / YELLOW 115 / RED 113, 696 denial records**
(no geometry supplied, no graft claim; Op4–Op30 are a
generated balanced partition, **not** Glenn's Ops 4–30
tables). Smoke Freedoom 0.13.0 lane-run: **pass 68,
fail 0, notPresent 128** of 196 (35 idle tics;
NO_EXIT_LINE ×3 boss finales advisory). **Graft still
denied** — all 6 clusters fallback 2/1/1/3/1/1, all 9
seam denials at the trigger gate (`CORRIDOR-TRIGGER-LINE`
×7 + `CORRIDOR-TRIGGER-COUNT` ×2); R29 trigger placement
is Glenn's plan call, fallback crossable. Stale E3 secret
comments fixed doc-only to the R27 per-chapter
`secretLegs` table (E3 fail-closed). JVM suite
**746/746** integrator-run (723 + 8 smoke + 15 prep,
0 failed/skipped; gated census/smoke pass-no-pack in CI),
Python **135/135** integrator-run (58 + 43 + 34), anchor
`5eefbb22…` tic 1244 (not re-run; no playsim diff), D5
FULL **10823 parked**, corpus **0/8 — demo-sync parked,
not closed, NOT claimed**, no DNA headers,
production_sources 66; SNSV untouched. R28 head
device-UNTESTED (R27 retest still owed).

**R27 (base `5ec979e`):**
Lane A secret-exit leg table + HUD alignment and Lane B
graft-denial census/fixes/detail integrated under Glenn
go-ahead despite flags
`call_01a2950f5daa779ca5b229a255778493` +
`call_01a2952b1e2f7212a696af0c75291be0`. Secret legs explicit
E1/E2/DOOM2/PLUTONIA/TNT, E3–E6/NRFTL/RUST fail closed;
HUD right-aligned, armor anchor 205→221, face offsets
honored. Freedoom census reproduced Glenn's 20 Dec device
screenshot exactly (6 clusters fallback, reasons
2/1/1/3/1/1); bake exit set normal {11, 52, 197}
inert+trigger / secret {51, 124, 198} inert-not-trigger
(E2/E3 fallback crossing armed), special 102 floor-lower
not exit, verbatim denial `detailLines()` on pause strip
(9 lines) + debug readout. **Graft still denied** —
plan-level geometry (interior exits, zero west-edge entry
walls), corridor synthesis is Glenn's plan call; fallback
crossable. JVM suite **723/723** (722 + gated census integrator-run,
census 1/1 Lane B Freedoom, early-return pass-no-pack in
CI, 0 failed; @Test 711 → 723), Python **117/117**
integrator-run, anchor `5eefbb22…` tic 1244 (not re-run;
no playsim diff), D5 FULL **10823 parked**, corpus **0/8 —
demo-sync NOT claimed**, production_sources 65; SNSV
untouched. R26: sixth cluster E3M1+E3M2, lane02 secret
patch flag-excluded then, landed R27. R25: fifth cluster
E2M6+E2M7 + device-truth docs. R24: Python verifier strict
duplicate JSON keys. Device acceptance package:
`docs/phase01/DEVICE-ACCEPTANCE-708B6D2.md` (extend to six
clusters + denial-detail/HUD retest at bake time). Real-pack
graft/menu acceptance + R27-head device remain **UNTESTED**
(laptop bake → BLU B160V → Moto G 2025 owed; Glenn retest
screenshot is HUD/denial-detail proof).
Device truth: Glenn screenshot 20 Dec 2026 14:05 CST shows a
current build running on device (tier=STANDARD, mode=RETRO,
DEMO, HUD 50/100) with all four shown clusters HOST-DRIVEN
FALLBACK — GRAFT DENIED (OP1-E1M1-E1M3 reasons=2,
OP1-E1M4-E1M5 reasons=1, OP2-E1M6-E1M7 reasons=1,
OP2-E2M1-E2M4 reasons=3): fail-closed fallback proven on
device, physical graft NOT yet accepted on a real pack.
Earlier APK WAS installed and tested by Glenn — the
joystick/button layout and the Doomguy-photo start/escape
menu were configured from that device testing, and the BLU
load was slow/choppy on 16 Dec 2026
(`docs/phase01/BLU-LOWEND-LAYOUT-PERF.md`). Changes since
the screenshot build, including the R27 head, are
device-UNTESTED.
Other Python JSON (`tools/qa`, `tools/corpus-oracle`) and
Kotlin nested-manifest duplicates remain last-wins
(fail-closed direction; follow-up lanes if wanted).
**Q5 is fixed (R7):** strict save isolation, SNSV v15, Director
state stripped/rejected inert — the Q5 diagnostic record below is
historical evidence, not an open failure. No BYO/import/SAF:
personal baked build straight to menu is the only path.

| Start with | Where to look |
|---|---|
| Latest status | [R29 status](docs/phase01/swarm-r29-2026-12-20/STATUS-ROUND29-2026-12-20.md) · [R28 status](docs/phase01/swarm-r28-2026-12-20/STATUS-ROUND28-2026-12-20.md) · [R27 status](docs/phase01/swarm-r27-2026-12-20/STATUS-ROUND27-2026-12-20.md) · [R26 status](docs/phase01/swarm-r26-2026-12-20/STATUS-ROUND26-2026-12-20.md) · [R25 status](docs/phase01/swarm-r25-2026-12-20/STATUS-ROUND25-2026-12-20.md) · [R24 status](docs/phase01/swarm-r24-2026-12-20/STATUS-ROUND24-2026-12-20.md) · [R23 status](docs/phase01/swarm-r23-2026-12-20/STATUS-ROUND23-2026-12-20.md) · [R22 status](docs/phase01/swarm-r22-2026-12-20/STATUS-ROUND22-2026-12-20.md) · [R21 status](docs/phase01/swarm-r21-2026-12-20/STATUS-ROUND21-2026-12-20.md) · [R20 status](docs/phase01/swarm-r20-2026-12-20/STATUS-ROUND20-2026-12-20.md) · [R19 status](docs/phase01/swarm-r19-2026-12-20/STATUS-ROUND19-2026-12-20.md) · [R18 status](docs/phase01/swarm-r18-2026-12-20/STATUS-ROUND18-2026-12-20.md) · [R17 status](docs/phase01/swarm-r17-2026-12-20/STATUS-ROUND17-2026-12-20.md) · [R16 status](docs/phase01/swarm-r16-2026-12-20/STATUS-ROUND16-2026-12-20.md) · [R15 status](docs/phase01/swarm-r15-2026-12-20/STATUS-ROUND15-2026-12-20.md) · [R14 status](docs/phase01/swarm-r14-2026-12-20/STATUS-ROUND14-2026-12-20.md) · [R13 status](docs/phase01/swarm-r13-2026-12-20/STATUS-ROUND13-2026-12-20.md) · [R12 status](docs/phase01/swarm-r12-2026-12-20/STATUS-ROUND12-2026-12-20.md) · [R11 status](docs/phase01/swarm-r11-2026-12-19/STATUS-ROUND11-2026-12-19.md) · [R11 prep](docs/phase01/swarm-r11-2026-12-19/STATUS-ROUND11-PREP-2026-12-19.md) · [R10 status](docs/phase01/swarm-r10-2026-12-19/STATUS-ROUND10-2026-12-19.md) · [R9 status](docs/phase01/swarm-r9-2026-12-19/STATUS-ROUND9-2026-12-19.md) |
| QA records (D15) | [QA rules + head rule](docs/qa/README.md) · [R29 run](docs/qa/runs/2026-12-20_swarm-r29.json) · [R28 run](docs/qa/runs/2026-12-20_swarm-r28.json) · [R27 run](docs/qa/runs/2026-12-20_swarm-r27.json) · [R26 run](docs/qa/runs/2026-12-20_swarm-r26.json) · [R25 run](docs/qa/runs/2026-12-20_swarm-r25.json) · [R24 run](docs/qa/runs/2026-12-20_swarm-r24.json) · [R23 run](docs/qa/runs/2026-12-20_swarm-r23.json) · [R22 run](docs/qa/runs/2026-12-20_swarm-r22.json) · [R21 run](docs/qa/runs/2026-12-20_swarm-r21.json) · [R20 run](docs/qa/runs/2026-12-20_swarm-r20.json) · [R19 run](docs/qa/runs/2026-12-20_swarm-r19.json) · [R18 run](docs/qa/runs/2026-12-20_swarm-r18.json) · [R17 run](docs/qa/runs/2026-12-20_swarm-r17.json) · [R16 run](docs/qa/runs/2026-12-20_swarm-r16.json) · [R15 run](docs/qa/runs/2026-12-20_swarm-r15.json) · [R14 run](docs/qa/runs/2026-12-20_swarm-r14.json) · [R13 run](docs/qa/runs/2026-12-20_swarm-r13.json) · [R12 run](docs/qa/runs/2026-12-20_swarm-r12.json) · [R11 run](docs/qa/runs/2026-12-19_swarm-r11.json) · [R10 run](docs/qa/runs/2026-12-19_swarm-r10.json) · [R9 run](docs/qa/runs/2026-12-19_swarm-r9.json) · [R11 template](docs/qa/qa-template-round11.json) |
| Q5 history (fixed R7) | [Q5 diagnostic (historical)](docs/qa/runs/2026-12-19_wo-r3-q5-diagnostic.json) · [R7 status](docs/phase01/swarm-r7-2026-12-19/STATUS-ROUND7-2026-12-19.md) |
| Trace the state | [SaveCodec](engine-core/src/main/kotlin/dev/sovereign/nodesengine/game/SaveGame.kt) · [Simulator](engine-core/src/main/kotlin/dev/sovereign/nodesengine/sim/Simulator.kt) |

## Build and review

Use JDK 21 and the checked-in Gradle wrapper. Run `./gradlew test` (Windows: `gradlew.bat test`) with the JVM placeholder in place. The [workflow](.github/workflows/ci.yml) compiles the Android shell separately, checks packaging order for both personal variants and confirms that missing assets block packaging.

Before merging [PR #11](https://github.com/GhostMan612/sovereign-nodes-engine/pull/11): all four jobs (`hygiene-and-cleanroom`, `jvm-suite`, `python-tools`, `android-compile`) green on the final head, independent review (builder ≠ reviewer), and Glenn's merge call. Derive QA numbers with `python3 tools/qa/review_packet.py counts` — never hand-count — and file the D15 QA JSON in the follow-up commit naming the integration head (see `docs/qa/README.md`).

Current-head hardware acceptance requires a signed personal release: BLU B160V with Freedoom1, then BLU with OP1 after Phase A passes, then Moto G 2025. Run [the device acceptance package at `708b6d2`](docs/phase01/DEVICE-ACCEPTANCE-708B6D2.md) (seam-cluster modes, latch spot-check, Q5/Q32). Record the tested integration in a [D15 follow-up](docs/qa/README.md).

Follow the [clean-room protocol](docs/clean-room/PROTOCOL.md). Keep game data, personal packs, device captures, saves and signing material outside version control. The [license](LICENSE) covers the original project work.
