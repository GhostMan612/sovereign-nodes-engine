# QA records (D15)

One JSON per run at `docs/qa/runs/<date>_<sha-or-name>.json`;
`status` is exactly `pass | fail | flaky | quarantined`.

## Head rule (R4 lane10, after the R2/R3 placeholder heads)

A QA file filed **inside** the integration commit it describes cannot know
that commit's SHA — R2/R3 both shipped prose heads
(`"swarm-r3 integration commit on PR #11"`). Therefore:

1. Land the integration commit first.
2. File the QA JSON in the **follow-up commit** with `head` = the full
   40-hex integration SHA, `base` = full 40-hex parent-lineage SHA, and
   `rollback` naming that head.
3. Validate before pushing (lineage proof included):

   ```
   python3 tools/qa/qa_validate.py --git-dir . docs/qa/runs/<file>.json
   python3 tools/qa/qa_validate.py --runs-dir docs/qa/runs   # legacy = warnings
   ```

   The validator rejects placeholder/short heads, `head == base`, rollback
   not naming the head, leftover `_template`/`<...>` fields, non-D15 status,
   pass-with-red-suite, and demo-sync claims with `corpus_gated=0`. With
   `--git-dir` it also proves head/base are real commits and base is an
   ancestor of head.

## Manifest / Drive verification

"Manifest sha256 OK" one-liners are not a verify log. Use the structured
tool and keep its JSON log with the QA record:

```
python3 tools/qa/manifest_verify.py create <dir> --out manifest.json --label <name>
# push files + manifest to Drive, download to a scratch dir, then:
python3 tools/qa/manifest_verify.py verify <downloaded-dir> manifest.json --log verify-log.json
```

The log carries per-file expected/actual bytes+sha256, missing/mismatched/
extra lists, totals, the manifest's own sha256, root hash, and a pass/fail
verdict (exit code matches). Extras, symlinks, duplicate/traversing paths,
and tampered manifests fail closed.

Tests: `python3 -m unittest discover -s tools/qa -v`

## REVIEW-PACKET (R5 lane07; v2 R7 lane09, R8 QA cross-check lane09)

The R4 independent reviewer hand-derived ~10 checks (diff shape, per-lane
patch coverage, @Test delta, BYO/payload grep, suite split, QA-validator
result, Drive verify). The integrator now emits those derivations as a
machine-readable packet at integration time, and the reviewer verifies
against the packet instead of re-deriving. Before integrating, run the
prep grep (R6 finding 5: all 4 first-run failures were existing tests
asserting changed constants/semantics, 0 code defects):

```
python3 tools/qa/review_packet.py prep --repo . --base <base-sha> \
  --lanes-dir ~/workspace/swarm-r<N> [--lanes-dir <every other lane dir>] \
  [--loose-file laneXX=<dest/path>] --out prep.json
# FLAG lines = untouched base tests asserting a changed constant/literal;
# disposition each before the suite gate (--fail-on-flag to gate on it)
python3 tools/qa/review_packet.py generate --repo . \
  --base <base-sha> --head <integration-sha> [--qa-head <qa-sha>] \
  --lanes-dir ~/workspace/swarm-r<N> [--lanes-dir <...>] \
  --expect-lane <every lane of the round, repeat> \
  [--separate-lane <name=patch>] [--loose-file <lane=dest/path>] \
  --qa-json docs/qa/runs/<file>.json \
  --suite-log core=<test.log> --suite-log tools-wad=<tools-test.log> \
  --drive-log <drive-verify-log.json> --round swarm-r<N> \
  --out REVIEW-PACKET.json
python3 tools/qa/review_packet.py validate REVIEW-PACKET.json \
  --repo . --lanes-dir ~/workspace/swarm-r<N> [--lanes-dir <...>] \
  [--separate-lane <...>] [--loose-file <...>] --strict  # reviewer gate
```

All-lane coverage (R6 finding 3: the R6 packet covered lane09 only, so
Swarm B overlaps were invisible and the conflict claims vacuous):
`--lanes-dir` is repeatable — point it at **every** lane dir of the
round — and `--expect-lane`/`--expect-lanes` states the full lane
list; a short discovery is a validation error, and no expectation at
all fails `--strict`. Separate-track lanes (own repo, e.g. harness)
use `--separate-lane name=patch`: hashed and listed, exempt from
integration presence. Loose files placed outside a patch (R6 B04/B06
tests) use `--loose-file lane=dest/path` and are presence-checked.

Diff counts (R6 finding 2): `diff` is base..head, integration only;
with `--qa-head`, `pr_diff` is base..qa_head including the QA
follow-up — **quote `pr_diff.files_changed` as the PR delta**, never
the integration count. Paths are `-z`-parsed (rename/space-safe) and
plain unified diffs are read from ---/+++ pairs, deletions included.

Schema: `tools/qa/review-packet.schema.json` (v2). The validator
re-derives every git-backed field from the repo, so a stale/hand-edited
packet fails even with a recomputed `packet_sha256`; missing evidence
sources are recorded `unverified` (never invented) and shrink the
packet's `review_plan.reduction_pct` honestly. Remaining manual work
is semantic judgment on the supplied lane-overlap matrix plus an
optional suite re-run spot check. Metric: manual derivations vs the
11-item baseline (R4's 10 + prep grep), target >=50% fewer with zero
missed claims. Counting rules are stated in-packet
(`test_annotations.counting_rule`,
`production_sources.*.counting_rule`, `expectation_drift.rule`).

QA numeric claims are cross-checked, not copied on trust (R7 review
MINOR: QA `production_sources: 59` vs computed 60 passed strict
validate). `validate` now errors when `qa.claims.production_sources`,
`suite`, `suite_base`, `corpus`/`corpus_gated`, or a stated
`review_packet` diff/lane count disagrees with the packet's computed
sections; a missing/null core numeric claim is unverified (warning,
error under `--strict`). Derive the QA fields before filing instead
of hand-counting:

```bash
python3 tools/qa/review_packet.py counts --repo . \
  --base <base-sha> --head <integration-sha>   # [--json]
# production_sources base -> head (QA field = head total),
# @Test base -> head (QA suite_base / suite totals)
```

The anchor hash has no computed counterpart in the packet: only its
64-hex form and `anchor_note` discipline are checked; the value
remains manual/log evidence.

Round templates: `docs/qa/qa-template-round<N>.json` (latest
template: round11, base `fe1ee2c` = R10 head, suite_base 614/614,
production_sources base 60 — historical template values, NOT
current; filed records run through R22, suite 678/678
(R22 lane01 Python-verifier flag-excluded
`call_01a294332a6373e4a51f9f3c1fb2df62`, Python 111/111)
— derive head values with `counts`) — integrator fills
real head/counts; placeholders are never filed.
Note: the filed R10 record (`2026-12-19_swarm-r10.json`) is a thin
same-commit record (short anchor, no head/base/rollback); it
validates with 1 warning. R11 must follow the head rule above in
full — do not copy the R10 shape.

Python counts (CI `python-tools` derivation, R9–R22):
corpus-oracle 58 + QA 43 + scripts 10 = 111 total.
