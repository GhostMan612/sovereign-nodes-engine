# 11 — Work Orders, Dependencies, Acceptance, Assignments

**Date:** 15 Dec 2026 · **Status:** Blueprint sequencing (execution follows
Glenn's go-aheads; execution-risk flag = hard stop, fresh named go-ahead to
proceed, per standing rule)
**Companions:** 09 (Phase 2 genealogy game), 10 (QA/device/CI/license),
demo-APK WO (`~/workspace/your_files/ultradoom-demo-apk-wo-2026-12-15.md`)

---

## 1. Sequencing law

1. **Demo APK first.** Nothing in Phase 2 content, campaign bake, or public
   release jumps ahead of an installed, accepted demo APK on the Moto G.
   It is the fastest proof the engine is real on Android, and every later WO
   reuses its bake pipeline, menu shell, and acceptance harness.
2. **Single-builder clone rule** (Glenn, 15 Dec): one builder owns the repo
   clone / PR #11 branch at a time — D5 rounds especially. Parallel agents
   take *independent fronts only* (docs, research, specs, audits read-only),
   never concurrent playsim edits.
3. **Merge rule:** CI green on head + MERGEABLE/CLEAN → squash-merge →
   confirm → prune (separate step). No CI yet ⇒ no merges except Glenn's
   explicit no-CI exception naming the PRs. Drafts marked ready first.
4. **Living-repo rule:** every push carries audit reports, docs, artifact/
   council/quad-found freshness so the laptop team can pull and pick up.
   Baked WAD assets never enter git (guardrail 6).
5. **Label everything** verified / assumed / untested in WO reports and QA
   D15 files (doc 10 §2). A WO is done when its acceptance evidence exists,
   not when its code exists.

## 2. Agent assignment legend

| Code | Who | Can do | Cannot do |
|---|---|---|---|
| **VM-1** | Phoenix single builder (VM) | Engine/core Kotlin, headless tests (JUnit Console route), docs, audits, PR pushes | Android compile (no SDK), device runs, workflow-file edits (no scope) |
| **VM-S** | VM swarm (parallel subagents) | Independent fronts: research, specs, read-only audits, doc lanes, test-data prep | Clone/playsim edits concurrent with VM-1; anything needing the clone |
| **LAP** | Laptop team (Latitude 5400, Glenn + laptop agents incl. SubQ Savant leg) | Gradle/Android compile, APK build/sign, adb install, official-WAD bake/record, workflow paste | — |
| **DEV** | Glenn on device (Moto/BLU) | Acceptance checklists, feel/touch/art calls, attract watch | — |
| **GLENN** | Glenn decision | License, CI placement, naming, content picks, merge exceptions, exact-text approvals | — (decisions are never delegated) |

## 3. Work-order table

Deps = must complete first. "Gate" = Glenn decision or external leg that can
block start. Acceptance is summary; the WO doc/checklist is authoritative.

### Phase A — Demo APK (first, critical path)

| WO | Title | Deps | Owner | Acceptance |
|---|---|---|---|---|
| WO-01 | D5 round 29 lands (in flight; `Simulator.kt` dirty at audit) | Round 28 | VM-1 | Ladder non-regressed vs 6977 or falsified/reverted; D15 file; PR #11 pushed |
| WO-02 | Demo content pick + copyright line + icon direction | — | GLENN | One-word pick (default FREEDOOM first, OFFICIAL second build); holder line exact text |
| WO-D1 | Bake pipeline, personal flavor fail-closed, manifest+hashes, no SAF | WO-01 | VM-1 (code) / LAP (assets) | `verifyPersonalPack` fails on missing/hash-mismatch; public flavor still compiles (LAP check) |
| WO-D2 | Identity: UltraDooM icon/splash/title, `dev.sovereign.ultradoom`, `0.1.0-demo` | WO-02 | VM-1 + VM-S (icon art options) | Splash © line from one constant; no id art; label/icon in manifest |
| WO-D3 | Menu completion: LOAD/SAVE/SETTINGS phases, touch menus, QUIT exits, no dead buttons | WO-01 | VM-1 | Headless menu-transition tests; touch hit-test rects shared core constants |
| WO-D4 | Attract mode: baked SNTC playthrough in-engine + DEMO menu item | WO-D1, WO-D3 | VM-1 (FREEDOOM) / LAP (OFFICIAL record) | Headless replay hash = manifest; input exits to title |
| WO-D5 | Settings persistence (DataStore wired, live apply) | WO-D3 | VM-1 | Settings survive restart (device-verified in WO-D6) |
| WO-D6 | Laptop compile fix loop + Moto acceptance | WO-D1..D5 | LAP + DEV | Full WO-D6 checklist on Moto G; BLU View 5 second; D15 file with APK sha256 |
| WO-D7 | Records: laptop-leg doc, source log, D15, push PR #11 | WO-D6 | VM-1 | Docs match reality; baked assets absent from git (verified) |

### Phase B — Engine proof completion (parallel-safe after demo)

| WO | Title | Deps | Owner | Acceptance |
|---|---|---|---|---|
| WO-03 | D5 rounds 30+ (single-builder, falsification discipline) | WO-01; demo APK may interleave between rounds | VM-1 | Corpus 8/8, or Glenn re-scopes D5; each round D15 + ladder report; never claim sync early |
| WO-04 | CI placement + first-green fix loop | GLENN places `ci.yml` (doc 10 §5) | GLENN + LAP place; VM-1 fixes | Both jobs green on PR #11 head; `./gradlew test` proven in CI |
| WO-05 | License package landing (doc 10 §6) | GLENN pick | GLENN + VM-1 | LICENSE/TRADEMARKS/CONTENT files + SPDX headers; DCO/CLA policy in CONTRIBUTING |
| WO-06 | Merge PR #11 (+ #12 handbooks) under standing rule | WO-04 green + CLEAN, or GLENN no-CI exception | VM-1 | Squash-merge confirmed, then branch pruned as separate step; main verified |
| WO-07 | Full campaign bake (all chapters, Master branches, Hodges/dynamic music) | WO-D6 (pipeline proof) | VM-1 + LAP (official WADs) + VM-S (music specs) | Bake = files + manifest rows only; chapter smoke device-sampled; D15 per chapter group |
| WO-08 | Public flavor: Freedoom bake + one-time import wizard, store-safe identity | WO-05, WO-06 | VM-1 + LAP | No Doom branding; Freedoom notices in APK; import tested on Moto+BLU |
| WO-09 | Handbook/masterbook completion (Kotlin/Compose/Gradle/Graphics/SAF/Perf sets; never ZDoom set — clean-room) | WO-06 | VM-S prep, VM-1 place | Cumulative index, SHA-verified vs Drive, draft PR → merge rule |

### Phase C — Sovereign Nodes Phase 2 (doc 09; starts at entry gate G1–G4)

| WO | Title | Deps | Owner | Acceptance |
|---|---|---|---|---|
| WO-10 | P2-M0 bundle contract: schema, validator, sealed-leak/scope/checksum tests | G1 (demo) for code; spec may start now (VM-S) | VM-S spec → VM-1 code | Validator fail-closed on sealed leak; sample bundle imports headless |
| WO-11 | P2-M1 `tools-sovereign` bundle→PWAD compiler, deterministic | WO-10 | VM-1 | Golden hash stable across runs; compiled map walkable headless; VANILLA_STRICT hash unchanged |
| WO-12 | P2-M2 One Tree hub + direct-line chapter on device | WO-11, WO-07 pipeline | VM-1 + LAP + DEV | Moto checklist; Warden sealed chamber proof; candidate geometry visibly ghosted |
| WO-13 | P2-M3 full Sovereign roster + elites + gap-density director | WO-12 | VM-1 (+VM-S art options, GLENN approves per enemy) | Replay-identical director; role-composition tests; trophies tracked |
| WO-14 | P2-M4 findings export + bundle-update diff summary | WO-12 | VM-1 | Glenn reviews export vs real queue; code audit: no write-back path |
| WO-15 | P2-M5 step line + Clark Line D + frontier chapter + NG+ | WO-13, household extraction progress (research front) | VM-1 + DEV | Chapter verification % = bundle truth; provisional-passage rules enforced |
| WO-16 | P2-M6 sovereign standalone release candidate | WO-15, WO-05, WO-04 | LAP sign + DEV matrix | Doc 10 §7 sovereign gates; P0+P1 device pass; sealed-data audit clean |

### Cross-cutting (any phase, swarm-safe)

| WO | Title | Deps | Owner | Acceptance |
|---|---|---|---|---|
| WO-X1 | Research lanes (spawn/chase docs, blood/active-draw form, aim form) | — | VM-S | Cited doc in `your_files/`; candidates ranked; no clone edits |
| WO-X2 | Clean-room audit + source-log sweep | — | VM-S read-only | 0 banned symbols; per-module log complete; report pushed with next VM-1 push |
| WO-X3 | Drive archive refresh (repo bundle + zip, hash-verified) | GLENN go-ahead (flags tripped twice on first upload) | VM-1 | Download-back hashes verified; README-HANDOFF current; stale-head note updated |
| WO-X4 | Dynamic-music implementation (Hodges-style, original) | WO-D6 | VM-1, specs VM-S | Cosmetic proof holds (hash audio on/off); -1.5 dBTP limiter verified |

## 4. Dependency graph (critical path bold)

```
WO-01 ─► WO-D1 ─► WO-D4 ─┐
  │      WO-D3 ─► WO-D5 ─┼─► WO-D6 (LAP+DEV) ─► WO-D7 ─► WO-07 campaign bake
  └────► WO-D2 (WO-02) ──┘        │
                                  ├─► WO-03 D5 rounds ─► corpus 8/8 ─┐
GLENN ─► WO-04 CI ─► WO-06 merge ─┤                                   ├─► G1–G4
GLENN ─► WO-05 license ───────────┴─► WO-08 public flavor              │
WO-10 spec (VM-S, now) ─► WO-10 code ─► WO-11 ─► WO-12 ─► WO-13 ─► WO-15 ─► WO-16
                                              └─► WO-14 findings
```

Critical path to playable proof: **WO-01 → WO-D1/D3 → WO-D4/D5 → WO-D6**.
Critical path to Phase 2: demo (G1) + campaign (G2) + corpus (G3) + license/CI
(G4) → WO-11 → WO-12. Longest pole is G3 (D5, 0/8, rounds falsifying
candidates since round 19) — which is exactly why demo APK goes first: Glenn
holds a playable engine while the corpus hunt continues between rounds.

## 5. Swarm sequencing rules

- **One clone writer.** VM-1 owns PR #11 branch. VM-S lanes get read-only
  audits, research, specs, art options, doc drafts — deliverables are files
  in `~/workspace/` handed to VM-1, never direct pushes to the branch.
- **Interleave, don't collide.** D5 rounds and demo-APK core work alternate
  under the same builder; a round that falsifies reverts before the next WO
  starts, so the branch is always at a known ladder state.
- **Laptop legs batch.** LAP work (compile, bake official WADs, record
  attract, place `ci.yml`, sign) is packaged as one checklist per session
  with exact commands (WO-D6 shape), because laptop/Glenn time is the scarce
  resource. VM prepares; LAP executes; DEV accepts; VM records D15.
- **Decision gates front-loaded.** WO-02, WO-04, WO-05 picks are asked once,
  with defaults stated (docs 09 §10, 10 §8), and work proceeds on defaults
  where silence is safe. License/CI silence is *not* safe to default past
  their gates — work routes around (personal flavor, draft PRs) and re-flags
  once at the gate.
- **Flag protocol.** Execution-risk flag ⇒ stop that action cleanly, no
  retry/route-around, report exactly what tripped; resume only on Glenn's
  fresh go-ahead naming the step. EDQUOT/`/tmp` traps per AGENTS.md: working
  files under `~/workspace/`, payloads never in `/tmp`.
- **Status cadence.** Each WO completion reports: head SHA, test count,
  corpus state, D15 path, verified/assumed/untested split, next WO. No
  partial stopping inside an authorized front; no silent scope changes.

## 6. Risk register (top items)

| Risk | Mitigation | Owner |
|---|---|---|
| First Android compile surfaces shell errors (never compiled) | Budgeted fix loop in WO-D6; headless-test everything testable first | LAP/VM-1 |
| D5 corpus stalls at 0/8 indefinitely | Demo/campaign proof decoupled from corpus; Glenn re-scope option kept explicit; research lanes feed candidates | VM-1/VM-S |
| CI never lands (workflow scope) | Prepared file + paste instructions; no-CI exception path named per PR; merge rule never bent silently | GLENN |
| License drift / external contribution before pick | No external merges before WO-05; DCO/CLA decided with license | GLENN |
| Sealed living data leaks into bundle/APK | Fail-closed validator + fuzz + release audit (WO-10/16); sealed = unnamed by construction | VM-1 |
| Baked commercial WAD reaches git/Play | `.gitignore` + CI asset check + personal flavor never in CI; hash-only manifests in repo | VM-1/LAP |
| Touch-menu geometry drift vs overlay scaling | Shared core row-rect constants; Moto+BLU device check | VM-1/DEV |
| Handbook PR index collisions | Cumulative index; merge sequentially, rebase between | VM-1 |

## 7. Immediate next actions (in order)

1. WO-01: land D5 round 29, D15, push. *(VM-1)*
2. WO-02: Glenn picks demo content / copyright line / icon direction —
   defaults proceed if silent. *(GLENN)*
3. WO-D1→D5: bake, identity, menus, attract, settings. *(VM-1; VM-S icon options in parallel)*
4. WO-D6: laptop compile + Moto acceptance; WO-D7 records. *(LAP+DEV→VM-1)*
5. In parallel throughout: WO-X1/X2 research/audit lanes; WO-10 spec lane.
   *(VM-S, no clone edits)*
6. At demo acceptance: flag WO-04/WO-05 gates once, with prepared `ci.yml`
   and license brief ready to land. *(GLENN)*
