# SNE-VRF-PH01-RECON-001 · Round 6 reconciliation

19 December 2026 · Repository edition · [Start here](../START-HERE.md) · [Test order](../blueprints/phases/SNE-PH01-ANDROID-ADVERSARIAL-MASTERPLAN-R6.md)

## Scope and provenance

The [Q6 integration](https://github.com/GhostMan612/sovereign-nodes-engine/commit/d1e9868414ef6995ceb547dda5ce67b0ad3dfc7b) uses the exact tested tree `56ef8caca842bf1abc8b812962d585d56b2af1b5` on R6 QA base `a5d630e5ad9ac7c04cdbed7d5ef91c6deb001d1c`. The eight-file change adds the proprietary license, workflow, README and decision updates, aligns JVM targets, and fixes Android compilation and packaging checks. Engine gameplay modules are unchanged. The builder performed these checks. Independent acceptance remains open.

The reconciliation covered 14 worktrees, 36 evidence manifests and 198 verified digest rows. Original files and older proposals were preserved separately. An initial nested-Git test inherited live Git overrides and changed a local review ref and worktree setting. Both were restored from the recorded baseline, all worktree roots and index contents checked, and the tests rerun in a disposable clone without inherited overrides. Never pass a live `GIT_DIR` or `GIT_WORK_TREE` into test fixtures that initialize repositories.

Both R5/R6 review packet digests, QA blobs, parent chains and 46-file integration diffs per round agreed. Ten proposed patches and seven logs matched their recorded lengths and SHA-256 values. Full archive verification remains **UNVERIFIED**. The R6 packet covers seven MegaDooM paths; the separate Swarm B work requires its own review.

[PR #13](https://github.com/GhostMan612/sovereign-nodes-engine/pull/13) at `004e868b03785d112b01369c29d324776e314139` conflicts with R6 in `docs/ultradoom-first-level/` at `README.md`, `build_level.py` and `validate_level.py`. A temporary-index rehearsal retained those R6 files and the identical walk. Holding `level-meta.json`, `merge_test.py`, `validation.json` and `walk-run.log` separately left 274 proposed additions. The 13 master-plan chapters matched their local copies. No rehearsal was merged.

## Local checks

Windows 11 Pro x64, i5-8365U, 16 GB, JBR 21.0.11, Gradle 8.14.3, Android SDK 35; Ubuntu 24.04 under WSL, Python 3.12.3. [Build record](../docs/qa/runs/2026-12-19_wo-r3-q6.json) · [Save diagnostic](../docs/qa/runs/2026-12-19_wo-r3-q5-diagnostic.json).

| Method | Result |
|---|---|
| `git diff --cached --check` and temporary-index apply/reverse against R6 | Base and postimage trees matched exactly. |
| `gradlew.bat --offline --no-daemon --max-workers=2 -Pkotlin.compiler.execution.strategy=in-process` with `--rerun` for each of the four JVM test tasks | 537/537 across 61 XML reports. No skips, errors or failures. |
| `:tools-wad:run` with `walk` on Freedoom1 E1M1 using `docs/phase01/scripts/e1m1-complete.txt` | Tic 1244, HP 100, kills 5/17, complete, replay matched. All seven frame/state pairs matched R6. R4-to-R6 frame differences at `zigzag`, `shotgun-drop`, `west-room` and `north` predate Q6. |
| Workflow Python discovery, `qa_validate.py` and `bash -n` in an isolated clone | 44 oracle, 30 QA and 10 catalog tests passed. Prior history: 75 QA files, zero errors, nine legacy warnings. |
| Android template swap, `:app-android:compilePersonalDebugKotlin`, separate debug and release assembly dry runs, real `:app-android:verifyPersonalPack` | Compiled the shell without assets. Verification preceded packaging in both graphs. The real verifier rejected the missing pack. Placeholder restored. Target DSL, SDK XML and coroutine opt-in warnings remain. |
| Separate JUnit 5.11.4 synthetic save checks, repeated twice | Three controls passed and seven proposed assertions failed in both runs. A strict restore changed the hash at the same tic. Direct application accepted Director state, incompatible level and changed settings. These checks used in-memory fixtures only. |
| `adb devices -l` | Empty. No signed release or current device verdict. A retrospective check of older BLU counters found 4.427 and 5.366 simulation tics/s in two short windows. Those measurements do not establish current performance or presented FPS. |

## Risks and recovery

Keep the draft open until all four required jobs pass on the final PR head and the separate acceptance requirements are met. The Q5 failures remain open. Preserve save copies before any migration. If Q6 must be backed out, use a reviewed revert of `d1e9868414ef6995ceb547dda5ce67b0ad3dfc7b`, restore the original Android placeholder and repeat the baseline checks. Reverting the workflow removes the required checks and blocks merge. Keep the QA history as evidence.
