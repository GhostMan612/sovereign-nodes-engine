# UltraDooM / Sovereign Nodes Engine — Round 48 integration

Date: 2026-12-22 (CST). Base `bfbea75` (R47 head, draft
PR #11, JVM 834/834, Python 192/192, CI 8/8, census
GREEN 0 / YELLOW-AIRLOCK 111 / RED 117, denials 767,
clusters 85, k=0, corpus 0/8 demo-sync PARKED not closed,
D5 FULL 10823 parked, anchor `5eefbb22…`). Feat
`198d9cd`. Glenn go-ahead 22 Dec 2026 17:10 CST despite
flags `call_01a29e2ff8ba723e89b820c157577aaf` and
`call_01a29e2b949c732692b16feb478abfb5` covered the
integrator pipeline. One lane integrated: hardening only.
The E4 guards lane is flag-excluded this resume: flag
`call_01a2a005ceeb756ebf53ae58a181f39b` tripped on the
lane clone/checkout exec; no E4 patch, no probes, no
implementation, probe/clone untouched and not read by
the integrator, no retry. E4 remains the only chapter
not structure-re-derived in `check`; its resume needs
Glenn's fresh go-ahead naming
`call_01a2a005ceeb756ebf53ae58a181f39b`. No WAD/music/
pack payload in git, no BYO, no workflow edits, no DNA
headers, no Kotlin touched. Schema stays `/8`. GREEN
true-graft-only; airlock NOT GRAFTED, labelled. Census
NOT re-measured — R38 GREEN0/YA111/RED117 denials767
stands. PR #11 merge remains Glenn's call — not merged.

## Lane hardening — bool is not int

Proven hole at base: Python `True == 1` / `False == 0`
let re-hashed manifests pass `check` — lane probes 9/9
rc=0 at `bfbea75`, all rc=1 after the patch, untampered
manifest still PASS (asserted in each new test):
map `index=false`/`true` for index 0/1 and seam
`operation_boundary=0/1` passed exact-match chapter
re-derivation; `cluster_join=0` passed generic
truthiness; on E4 seams (no chapter guard, structure
NOT claimed fixed) `sector_exit_triggers=true`,
`trigger_assembly_segments=true`, headroom `false/false`
passed generic check; index totals
`seam_buckets.GREEN=false` passed dict-equality totals.

Fix (check-side only, compile output unchanged, schema
`/8`): `_strict_eq` (type + value) for chapter-structure
map fields and seam id/operation/dst_operation/kind/
kinds/boundary; generic `cmd_check` requires
`operation_boundary`/`cluster_join` bool and
`sector_exit_triggers`/`trigger_assembly_segments`/both
headrooms int-or-null (bool rejected) on every seam;
totals/decomposition counts int-not-bool before equality
(`seams`, `seam_buckets` values, `denials`, `clusters`,
red_decomposition `seams`). `BoolIntHardeningTest` +3
covering all 9 probes.

Docs/QA minors fixed in the same patch: README.md +
START-HERE.md R46 segment said "13/14 RUST tamper probes
rejected post-patch" — inverted; STATUS-ROUND46 and the
R46 QA JSON agree 13/14 accepted at base (bridge already
caught by the R45 TNT guard), 0/14 after. Both files now
read "(10/10 E1–E3 tamper probes rejected post-patch;
RUST 13/14 accepted at base, 0/14 post-patch)".
`tools/qa/manifest_verify.py`: entry `bytes`,
`file_count`, `total_bytes` now int-not-bool.
`tools/qa/qa_validate.py`: `demo_sync_claimed=1` no
longer slips past the `is True` demo-sync guard and
`corpus_gated=true` is not a count; both type-checked.
+2 tests in `tools/qa/test_qa_tools.py`.

## Integration

Shared clone verified clean, local = remote =
`bfbea75` before edits, PR #11 draft OPEN MERGEABLE/
CLEAN. Hardening patch (42,927 B, sha256 b4123d54…)
`git apply --check` clean and applied verbatim. Feat
`198d9cd`: 7 files (`README.md`, `START-HERE.md`,
`scripts/auto_stitch.py`, `scripts/test_auto_stitch.py`,
`tools/qa/manifest_verify.py`, `tools/qa/qa_validate.py`,
`tools/qa/test_qa_tools.py`), +224/−19, check-side/QA
only, no compile-side change, so compiled manifests/
census are structurally unchanged. No Kotlin, no
`.github/workflows/*`, no WAD/music/demo data, no
BYO/import/SAF, no DNA headers in the diff
(integrator-inspected).

## Verification

- Python full suite integrator-run: **197/197**
  (scripts 94 + tools/qa 45 + tools/corpus-oracle 58;
  192 base + 3 `BoolIntHardeningTest` + 2 QA bool tests).
- QA D15: `docs/qa/runs/2026-12-22_swarm-r48.json`,
  one JSON per run, qa_validate run on it.
- JVM: no Kotlin touched; 834/834 via CI on the pushed
  head (integrator did not re-run JVM locally).
- Census NOT re-measured: GREEN0/YA111/RED117
  denials767 clusters85 k=0 stands.
- Corpus 0/8, demo-sync parked not closed, NOT
  claimed; anchor `5eefbb22` unchanged; D5 FULL
  10823 parked.
- Device: R48 head device UNTESTED; an earlier APK
  was installed/tested by Glenn and his 21 Dec
  screenshots (VOID AIRLOCK NOT GRAFTED) stand —
  neither is flattened into a claim about this head.

## Honest limits / Glenn calls

- Check-side/QA hardening only: no graft/airlock/
  bucket semantics changed, GREEN stays true-graft-
  only, airlock NOT GRAFTED. Generic bool/int type
  holes on E4 seams are closed; E4 structure is not.
- E4 still lacks chapter-structure re-derivation —
  flag-excluded this resume, flag
  `call_01a2a005ceeb756ebf53ae58a181f39b` (lane clone/
  checkout exec), no patch/probes/implementation, no
  retry. Every other chapter is covered. Resume needs
  Glenn's fresh go-ahead naming that flag.
- PR #11 merge is Glenn's call — not merged.
- Device airlock walk/HUD check at R48 head owed.
- R45 reviewer flag
  `call_01a29cbdb7fa70fbb61f028bf75d22d1` still owed —
  no R45 reviewer PASS is claimed here.
- Device-package flag
  `call_01a299bf1a2c7737998fe18feac2888b` untouched.
- Independent reviewer runs after this integrator;
  this STATUS is not a reviewer PASS.
- Rollback: revert feat `198d9cd` plus this docs/QA
  commit.
