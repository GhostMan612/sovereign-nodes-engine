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

## REVIEW-PACKET (R5 lane07, from the R4 review RSI)

The R4 independent reviewer hand-derived ~10 checks (diff shape, per-lane
patch coverage, @Test delta, BYO/payload grep, suite split, QA-validator
result, Drive verify). The integrator now emits those derivations as a
machine-readable packet at integration time, and the reviewer verifies
against the packet instead of re-deriving:

```
python3 tools/qa/review_packet.py generate --repo . \
  --base <base-sha> --head <integration-sha> [--qa-head <qa-sha>] \
  --lanes-dir ~/workspace/swarm-r<N> \
  --qa-json docs/qa/runs/<file>.json \
  --suite-log core=<test.log> --suite-log tools-wad=<tools-test.log> \
  --drive-log <drive-verify-log.json> --round swarm-r<N> \
  --out REVIEW-PACKET.json
python3 tools/qa/review_packet.py validate REVIEW-PACKET.json \
  --repo . --lanes-dir ~/workspace/swarm-r<N> --strict   # reviewer gate
```

Schema: `tools/qa/review-packet.schema.json`. The validator re-derives
every git-backed field from the repo, so a stale/hand-edited packet
fails even with a recomputed `packet_sha256`; missing evidence sources
are recorded `unverified` (never invented) and shrink the packet's
`review_plan.reduction_pct` honestly. Remaining manual work is semantic
judgment on the supplied lane-overlap matrix plus an optional suite
re-run spot check. Metric: manual derivations vs the 10-item R4
baseline, target >=50% fewer with zero missed claims (every baseline
item is automated-and-reverified or explicitly listed manual).
Counting rules are stated in-packet (`test_annotations.counting_rule`,
`production_sources.*.counting_rule`).
