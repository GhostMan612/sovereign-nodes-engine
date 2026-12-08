<!-- Genesis: new file, 8 Dec 2026 — sovereign-nodes-engine repo-root cognitive file, 4-file protocol (Vision PR #47 pattern). -->
# intent.md — sovereign-nodes-engine

**What this file is.** sovereign-nodes-engine's repo-root cognitive
file under the 4-file Cognitive Root Protocol. The north star, the
locked decisions, the active milestone and its Work Orders, and the
explicit non-goals. Updated per milestone or ADR lock; finished phases
move to history, not to the bin. Distinct from the Codex Brain skill
and from the Drive "coding cheat sheets" folder. If this file
disagrees with `AGENTS.md`, `AGENTS.md` wins.

## North star

Own the engine the Sovereign Nodes games run on — a Doom-compatible
engine forked on evidence, built reproducibly on Glenn's laptop, and
proven against the real `.pk3` before any game migrates to it. Nothing
is claimed that the gates did not prove, and nothing is built before
its phase is authorized.

## Where the product stands (verified live 8 Dec 2026 ~02:50 CST)

- **Phase 00 only.** Foundation research scaffold, RESEARCH SCOPED /
  NOT ACCEPTED. Work orders WO-000A–F and F00–F03 are published;
  every acceptance is still open.
- **Main:** `fef4d04` ("docs: record AUTH-H capture results", 23 Nov
  2026). 15 commits, all docs. 483 files: 425 Markdown + 57 JSON +
  `.gitignore`. Zero code, zero tests, zero workflows.
- **Merged PRs:** #1–#3 only (Nov 21–22, all docs: SNE-VER-F03
  audit addendum, AUTH-H inventory request draft, AUTH-H capture
  results). First executed evidence in the chain: the AUTH-H
  read-only host inventory.
- **Open PRs:** #4–#8, all handbook drafts (C++ & JUCE Pack 3,
  Windows Desktop Packaging 10-pack, OSS/SBOM v1.2, Testing & QA
  v1.2, Git & GitHub Actions CI-CD v1.1). All MERGEABLE, all drafts,
  **zero CI runs exist for this repo** — nothing is verifiably green,
  so nothing merges. This foundation PR is the next draft in the
  queue.
- **Issues:** zero, ever. **License:** none on file. **CI:** none.
  **REPO_STATE / `docs/state/`:** none on main yet.
- **Handbooks:** 0 on main, 5 in open draft PRs. The ZDoom-GZDoom
  modding book is deliberately NOT placed here (no modding surface);
  it lives in Sovereign-Nodes PR #7.

## Locked decisions

- **ADR-SNE-002 — HOLD / NO ENGINE SELECTED.** Independent F-00
  review and G1–G7 acceptance missing; Phase 01 implementation NOT
  AUTHORIZED. (blueprints/phases/PHASE-00-FOUNDATION.md.)
- **GGUF store — `/storage/emulated/0/Documents/.Sovereign_GGUFs`,
  never storage root.** Canonical for ALL Sovereign AI apps (Glenn,
  6 Dec 2026, re-confirmed 7 Dec). Zero GGUF surface here today;
  the rule is recorded for any future on-device scope.
- **QA D15 — one JSON file per QA run** at
  `docs/qa/runs/<date>_<sha>.json`; status `pass | fail | flaky |
  quarantined`. Settled by Glenn, 6 Dec 2026. Carry-forward rule
  here: the first run lands per D15. No `docs/qa/` exists yet.
- **Auto-merge order (Glenn, 7 Dec 2026 ~17:17 CST):** merge only
  after CI is verified green on the PR head AND the PR is
  MERGEABLE/CLEAN; mark drafts ready first; squash-merge; prune the
  branch only after confirming the merge, as a separate step, never
  chained; red stays open. Applies to handbook and knowledge-base
  draft PRs too. No CI here means the rule currently merges nothing.
- **Laptop work merges only as PRs from rebased branches** — green
  CI + MERGEABLE/CLEAN, squash-merge, prune after confirming. No
  direct pushes to `main`, no merging diverged branches without
  rebase + green CI (Glenn, 7 Dec 2026 ~17:41 CST).
- **No engine build, host inventory beyond AUTH-H, original PK3
  hash, real compatibility test, or UHD 620 trace is reported as
  performed.** (PHASE-00-FOUNDATION.md.) The AUTH-H inventory is
  evidence of host readiness, not of a build.

## Active milestone — reconcile Phase 00, spec Phase 01

- **Handbook PRs #4–#8:** drafts only until CI exists. Merge-time
  note: each adds its own fresh `docs/handbooks/README.md` from a
  main that has none, so they add/add-conflict in sequence — merge
  one at a time with rebases, preserving every section.
- **Foundation PR (this file's PR):** draft only, same rule. It
  makes the repo self-aware; it does not run the loop. The loop
  comes from running (council chain / laptop gates), not from files.
- **Brain re-check (8 Dec 2026): NEEDS-UPDATE.** Drive re-listed
  live (65 items = 64 sets + 1 zip, unchanged). No new set belongs
  here beyond the five already in PRs #4–#8. OSS v1.2 (C1/C3) and
  Testing & QA v1.2 (D15) are stale-with-errata, already carried in
  the PR READMEs; no Drive rebuild exists to re-place.
- **Phase 01 timing spec:** the laptop handoff spec (workspace,
  8 Dec 2026) carries the Phase 01 authorization gate, the CI
  route, and the engine-selection decision — not this PR.

## Work Orders (build instructions, not authorization)

- **WO-000A** source reconnaissance, **WO-000B** upstream engine
  source audit, **WO-000C** compatibility feasibility blueprint,
  **WO-000D** hardware and build reproducibility plan, **WO-000E**
  foundation architecture review, **WO-000F** evidence closure
  readiness — all published in `artifact-chain/work-orders/`, all
  acceptance open.
- **F00** source evidence review packet, **F01** operator
  authorization and scope freeze, **F02** baseline inventory and
  fixture verification plan, **F03** native Windows build readiness
  plan — published, acceptance open; F03's AUTH-H inventory is the
  only executed evidence so far.
- **Phases 01–08** (`blueprints/phases/`): upstream baseline,
  compatibility harness, rendering profiles, voxel models, world
  continuity, Mantle bridge, integration hardening, deferred
  experiments. All NOT STARTED / NOT GRANTED, TBD sections.
  They are plans awaiting authorization, not work in flight.

## Explicit non-goals

- No engine fork until ADR-SNE-002 lifts and Glenn authorizes
  Phase 01. No code, no build, no vendored upstream source.
- No IWADs, no upstream engine source imports, no decompiled
  content. Clean rooms never enter this repo; only behavioral
  specs and REA reports cross into it.
- No modding surface. ZDoom modding guidance belongs to the game
  repo (Sovereign-Nodes), not the engine repo.
- No GGUF / on-device AI scope until a phase authorizes it.
- No license claim until Glenn names one. The repo ships with no
  LICENSE file and no permissive-license claim.
- No CI until the workflow route is settled (token lacks workflow
  scope; CI creation is Glenn's browser / laptop step).
- No `docs/state/` snapshot in this PR — the state handoff is
  separate work, and this foundation points at live state instead
  of duplicating it.
