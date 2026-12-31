# UltraDooM / Sovereign Nodes Engine — Status (Round 7, integrated)

Date: 2026-12-19 (CST). Base `a6381a4` (R6 reconciliation + CI +
proprietary LICENSE + Q5 diagnostic on PR #11, suite 537/537,
anchor `5eefbb22`, corpus 0/8, D5 FULL 10823 parked). Clean-room
Route B: no Doom source consulted, no WAD/music/pack payload in
git, no BYO/import/SAF. Integration head is named in the QA
record `docs/qa/runs/2026-12-19_swarm-r7.json` (follow-up commit);
PR #11 remains draft, merge is Glenn's call. Builder ≠ reviewer:
independent review follows this integration.

Round 7 integrated ONLY the six non-flagged lanes (01, 04, 05, 06,
08, 09). Three flagged lanes were excluded whole — no retry, no
route-around of their flagged steps — and stay queued for Glenn's
fresh go-ahead naming each step (below).

## Integrated

| Lane | Change | Evidence |
|---|---|---|
| lane01-q5 | Q5 save isolation: director-inert snapshot/encode strips decisions/triggers/zone state, decode + restore + apply reject Director state into inert sims before mutation, settings/compat/beta validation atomic; SNSV **v15** records compatLevel + betaLostSoul (v1–v14 still decode, unrecorded fields unchecked, never invented) | +14 `SaveDirectorIsolationTest`; lane suite 551/551; anchor unchanged |
| lane04-stitch | Op1 stitch: `E1M1E1M3Cluster` (census 486/1,033/1,026 linedefs, shared virtual skip/secret seams, fail-closed foreign reveal-state entry refusal, exit gating) + `E1M4E1M5Cluster.validate()` + whole-Op1 `Op1StitchPlan` gate (secret denominator honestly `null` until vault census) + automap factory | +20 tests; lane suite 557/557; Freedoom geometry proof PASS (lane-only); real lump bake NOT done |
| lane05-renderer | Masked midtexture single-draw (no vertical tiling; lower-unpegged floor-anchored; GOLDEN_STEP re-recorded `699e18ee…`) + SEALED_OPENING audit curtain families report as `CURTAIN_OPENING` info, never dropped | +4 tests; lane suite 541/541; eyes before/after PNGs on Drive; catalog remainder (projectiles invisible first) in lane report |
| lane06-svul | Boom ANIMATED/SWITCHES parsers (total, fail-closed, merged-directory later-wins, unresolved recorded) + sim consumption gated `boomActive` (strict/vanilla-compat bit-identical), switch swap + 35-tic repeatable revert, EngineHost wiring, `svul-boom-proof` CLI | +18 tests; lane suite 555/555; original-asset proof PASS; episode parsed not enforced (integrator/Glenn call) |
| lane08-pads | ArenaPad txt gates fail-closed: shared-hash-for-two-pads denied at bake + pack load, unknown-pad/byte-shape checks at load, whitespace/NUL/oversize capture denied, `bake-pack.sh` duplicate/empty pad lists abort; `docs/phase01/ARENAPAD-PERMISSIONS.md` matrix. All four pads still `PERSONAL_ONLY`, `txtSha256 = null`, bake denied as shipped | +8 tests; lane suite 545/545; bake-pack syntax + denial exits verified |
| lane09-docs | REVIEW-PACKET v2: all-lane coverage (`--lanes-dir` repeatable, `--expect-lane/--expect-lanes`, `--separate-lane`, `--loose-file`, `--dropped-file`), accurate `diff` vs `pr_diff` counts, rename-safe paths, plain-diff deletions, `prep` expectation-drift grep; R7 QA template; this status | packet tests 19/19 (python QA total 39/39 at integration); R6 replay smoke exact |

Integrator fold (the one cross-lane conflict, Simulator/Save):
lane06 `Snapshot.switchReverts` is persisted in lane01's SNSV
**v15** instead of left as a benign drop — encode writes the flat
triples, decode rejects non-multiple-of-3 and boom-inert bytes
carrying them, boom-inert simulators snapshot empty and reject
non-empty on restore, pre-v15 saves decode empty (self-healing).
+1 integrator test (v15 round-trip revert fires; crafted strict
bytes rejected). All six patches applied textually clean in lane
order; Simulator.kt overlap (lane01+lane06) needed no hand merge.

## Excluded — flagged, queued for Glenn go-ahead (NOT integrated)

| Lane | Flag (exact) | State |
|---|---|---|
| lane02-android | Execution-risk flag on clone/checkout of `a6381a4` into `swarm-r7/lane02-android/repo` (call `call_01a290ea71d0754fb7bd7b87a919d3c6`) | No patch, no Android compile attempted. Cold-start off-main-thread fix spec'd in lane report. Resume needs Glenn go-ahead naming clone/checkout + implement step |
| lane03-corpus | Execution-risk flag on first repo exec (`git rev-parse`/status/ls/find in source repo) | Standalone strict oracle patch (26/26 own synthetic tests) NOT applied, repo suites not run against it. Corpus stays 0/8, demo-sync NOT claimed, MAP22 equivalence `accepted: false` — Glenn's call. Resume needs go-ahead naming repo exec |
| lane07-director | Execution-risk flag on final patch-verify exec (clone + apply-check + apply on pristine `a6381a4`) | Patch (548/548 lane suite) NOT applied, apply-check not re-run by integrator (that was the flagged step). Director carry consumption + Sovereign species out of campaign wave pool await Glenn go-ahead naming patch-verify, plus species-pool judgment call is Glenn/playtest |

In the review packet the three excluded lanes are declared
`--separate-lane` (hashed and listed, coverage-exempt) and named
here and in the QA record as flagged-excluded — separate in the
packet means excluded-this-round, not own-track success.

## Prep / suite gate

```
python3 tools/qa/review_packet.py prep --repo . \
  --base a6381a4aab724ad78474e905db40e183e3954597 \
  --lanes-dir ~/workspace/swarm-r7 \
  --separate-lane lane02-android=.../lane02-android/REPORT.md \
  --separate-lane lane03-corpus=.../r7-lane03-corpus-oracle.patch \
  --separate-lane lane07-director=.../lane07-director/lane07.patch
```

Prep: 9 lanes, 2 changed constants (SaveCodec VERSION 14→15,
packet SCHEMA_VERSION 1→2), **0 flagged assertions** in untouched
tests, 32 untouched tests exercising changed classes (disposition:
all ran in the full suite below). Expectation-drift failures 0,
code-defect failures 0.

First full JVM run on the integrated tree (manual kotlinc 2.2.10 +
JUnit console, Gradle wrapper blocked on VM; from repo root):
**602/602**, 0 skipped (537 base + 14 + 20 + 4 + 18 + 8 lane tests
+ 1 integrator fold test). No integrator fix round needed.
Python QA: `tools.qa.test_review_packet` + `test_qa_tools`
**39/39 OK**. Anchor Freedoom1 E1M1 `e1m1-complete.txt` walk on
the integrated tree: tic **1244**, HP **100**, kills **5/17**,
level complete, stateSha256
`5eefbb22e32b6a45faf138e8ea0a5f2311e8ac2e7e1290fd719e350d15ea57a8`,
replay match=true — unchanged.

## Packet

REVIEW-PACKET v2 generated after the QA follow-up commit with
`--expect-lane` for all nine lanes and the three flagged lanes as
`--separate-lane`; counts and validate-strict result are recorded
in the QA record's `review_packet` block, packet JSON archived on
Drive under `integrator/`. Quote `pr_diff` (base..qa_head) as the
PR delta.

## State

Suite **602/602** (base 537/537). Anchor `5eefbb22` unchanged.
Corpus **0/8 — demo-sync NOT claimed**. D5 FULL **10823 parked**.
Android compile/device **UNTESTED** here (no SDK; lane06 EngineHost
one-call wiring + lane01 save changes ride CI `android-compile`,
then laptop Freedoom bake → BLU B160V + Moto G acceptance owed).
Drive archive (private, unzipped, MD5-verified, shared=false):
`sovereign-nodes-engine/swarm-r7-2026-12-19`
(`12kHhke4dM3jzj_EsE9CGv1I9bQL7pQ8q`), lane patches/reports for
all nine lanes incl. excluded, integrator prep/logs/packet.

Open Glenn calls: (1) go-aheads naming the three flagged steps
(lane02 clone/checkout+implement, lane03 repo exec, lane07
patch-verify) or leave queued; (2) lane07 Sovereign-species
wave-pool exclusion + carry stacking feel (playtest, Q32);
(3) lane06 SWITCHES episode gating (parsed, not enforced) and
SVULSW01 legacy deprecation at bake; (4) lane04 real E1M1–E1M3
lump bake + vault census for secret denominator, host wiring of
cluster entry/crossing; (5) lane05 catalog next: invisible
projectiles (sim plumbing lane); (6) SNSV v15: older builds reject
v15 saves typed — preserve save copies before device testing;
(7) MAP22 equivalence acceptance (lane03, unchanged);
(8) PR #11 merge (draft; CI on new head + reviewer first).
