# Lane 11 Report — Dashboard Harness v0.3 Live Emission

Verdict: **candidate** (spec + working prototype + tests; not yet run in a
real swarm — that trial is the survivor test).
Workdir: `~/workspace/swarm-r2/lane11-harness/` · UltraDooM clone untouched ·
no Drive/git performed (gates recorded as EXAMPLE payloads in simulation only).

## What was built

Inspected `~/workspace/swarm-harness/` (SPEC.md v0.1, schema v1,
`prototype/reduce.py`, examples; reducer example re-run clean). Core finding:
v0.1 has schema+reducer but **no writer** — seq hand-managed, all rules
(builder≠reviewer, gate order, flag freeze, RSI) detected only post-hoc.

- `SPEC-v0.3.md` — live-emission spec: who-emits-what matrix, 9-step
  coordinator flow, writer contract, write-time validation, brief hooks,
  failure modes, proposed reducer fixes, open decisions for Glenn.
- `prototype/emit.py` (710 lines, stdlib only) — event writer library+CLI:
  validate-before-append (rejection appends nothing, exit 2), writer-assigned
  per-lane seq with log recovery, flock+rescan+single-write+fsync,
  `idem_key` idempotent retries, role permissions, own-lane enforcement,
  flag-stop freeze until `glenn.decision` resume with verbatim quote,
  builder≠reviewer + bounce-reopen, gate order drive→git→prune per round
  (`gate.drive` requires `shared=false`, `md5_verified==files`), RSI-due
  warning every 3 substantive turns + ≤1 revision, glenn call/decision
  pairing, `round.completed` requires completed+reviewed lanes and gates
  or Glenn-quoted waiver, corrupt/torn log fails closed (exit 3), hooks
  after durable append, `SnapshotHook` atomic state publish via canonical
  reducer, `check` status command.
- `prototype/brief.py` (147 lines) — strict brief templating from mission
  config JSON: identical rules/fences block, prefilled `EMIT=` commands per
  lane; unknown placeholder/lane or missing verbatim authorization = error.
- `tests/test_emit.py` — 18 tests. `examples/simulate_live_run.py` +
  `examples/live-run/` (18-event simulated round, briefs, state) +
  `examples/mission.example.json`.

## Verified

- **18/18 tests pass** (`python3 -m unittest discover -s tests`, ~3–13 s;
  variance is fsync under concurrency tests). Coverage: seq assign/recover,
  rejection appends nothing (log-hash checked), idempotent retry + key-reuse
  rejection, flag freeze + Glenn resume, builder≠reviewer + bounce, gate
  order + Drive verification, RSI due + single revision, round-close
  preconditions/waiver, call/decision pairing, artifact hashing, torn-log
  fail-closed, hook-failure isolation, null-baseline warning, brief strictness,
  CLI round-trip incl. common-args-before-subcommand (the brief `EMIT=`
  contract; first CLI version failed this, test caught it, fixed).
- **Concurrency:** 6 parallel lane processes × 16 events and 4-way same-lane
  contention → contiguous per-lane seq, zero torn lines.
- **Simulated live run:** 18 events authorize→spawn→progress/metric/artifact→
  complete→review→RSI→gates→round.completed; canonical
  `swarm-harness/prototype/reduce.py` folds it with `errors=[]`, score 55;
  every event matches schema v1 envelope (fields/enums/mission pattern
  checked programmatically; no jsonschema lib on VM, so format checks like
  date-time were not machine-validated).
- Snapshot publish is atomic (tmp+replace, no litter) and refuses reducer
  errors by default.

## Assumed

- Lane-emits hybrid (§3 of spec) is the right default; coordinator-transcribes
  also supported. Glenn/coordinator call.
- Identity is asserted, not authenticated — acceptable inside Glenn's VM;
  review remains the real check. Stated as explicit trust boundary in spec.
- Mission config JSON now, YAML compiles to it in v0.4 (stdlib has no YAML;
  dependency decision owed).
- Turn counting mirrors reducer (`lane.progress`+`lane.completed`); if Glenn
  counts substantive turns differently, RSI-due timing shifts.

## Untested

- **No real swarm has emitted through this yet** — the v0.3 trial on the next
  round is the actual test (latency, lane compliance with brief EMIT lines,
  dashboard polling the published state).
- Dashboard Space consuming `state.json` (v0.2 surface) not touched/verified
  from this lane; snapshot format is exactly reducer output, nothing new.
- Crash-during-append power-loss behavior: fsync+single-write is the design,
  torn-tail detection is tested by synthetic truncation, not real crash.
- Large-log performance: writer rescans on size change; fine at expected
  scale, unmeasured beyond test logs.
- Reducer fixes proposed in SPEC-v0.3 §8 (per-round gate order, coordinator
  pseudo-lane, artifact/round fold branches, metric-score farming, review
  seq convention) are **not applied** — `swarm-harness/` left untouched for
  the integrator/coordinator. Per-round gate order matters before a second
  round's gates fold in one log.

## Hashes (sha256)

- SPEC-v0.3.md `63bf78282be592e285a41b5997b87ddea64b898f3c8a7012750a12308d3667a1`
- prototype/emit.py `38b8c534416e886ade7c6fc74b5502f76d0d977f54276840221afb3780df75a6`
- prototype/brief.py `08747c82b58f57136036eabc61d71aee4de7590d8688a73e84394e133d354df0`
- tests/test_emit.py `501fda0ac36b1a055904edd48323d2100c92ec841faf0a1d15601509b1d00b98`
- examples/live-run/events.jsonl `a92e0a17f92a9037b8df4aeb2ee754d8288f2a0f57b92ca4253dda4d3882732b`
