<!-- Genesis: new file, 8 Dec 2026 — sovereign-nodes-engine repo-root cognitive file, 4-file protocol (Vision PR #47 pattern). -->
# memory.md — sovereign-nodes-engine

**What this file is.** sovereign-nodes-engine's repo-root cognitive
file under the 4-file Cognitive Root Protocol. A compact snapshot of
verified state: main SHA, counts, open items, hardware facts,
post-mortems. Updated post-merge or on a milestone — not on every PR.
Distinct from the Codex Brain skill and from the Drive "coding cheat
sheets" folder. If this file disagrees with `AGENTS.md`, `AGENTS.md`
wins.

**Snapshot date:** 8 Dec 2026. Main verified live ~02:50 CST.

**For changing state, read the live PR list and `docs/state/`
when it lands.** Open-PR states, CI results, and the decision list
go stale within hours; they live there, not here. This file carries
only the slow-moving facts.

## Verified main

- Main: `fef4d04` — "docs: record AUTH-H capture results (redacted
  summary + readiness)", 23 Nov 2026. 15 commits, all docs, all
  direct to main except PRs #1–#3 (merged 21–22 Nov).
- 483 files on main: 425 Markdown + 57 JSON + `.gitignore`
  (536 tree entries including directories). Zero source, zero test,
  zero workflow files. No `LICENSE`, no `REPO_STATE`, no
  `docs/state/`, no `docs/qa/`, no `.github/`.
- Root `README.md` is a 3-line "Verification workspace" note, not
  an engine README. That is the file as it stands, not a stub to
  fill silently — replacing it is a decided change, not a fix.
- Merged PRs: #1 SNE-VER-F03 audit addendum, #2 AUTH-H inventory
  request draft (unsigned), #3 AUTH-H capture results. Open PRs:
  #4–#8 handbook drafts, all MERGEABLE, all drafts, no CI.
- Issues: zero, ever. Actions runs: zero, ever.

## Test counts (verified: there are none)

- **Zero tests.** No test files, no test runner, no host gate,
  no CI workflow. A "green" claim about this repo means nothing
  until CI exists — there is no run to be green.
- **Verification that does exist:** document review against the
  artifact chain (intake → work order → evidence → verification →
  acceptance → decision → reconciliation), SHA-256 manifests in
  `scaffold/`, and the AUTH-H read-only host inventory.
- **Handbook PDFs in PRs #4–#8:** all 5 hash-verified against
  Drive md5 at placement (8 Dec ~00:19–00:27 CST).

## Open items

- **Handbook PRs #4–#8** — drafts, mergeable, awaiting CI that
  does not exist. Merge order is sequential with rebases: each
  adds a fresh `docs/handbooks/README.md`, so they add/add-conflict
  after the first merges.
- **Foundation PR (this file's PR)** — draft, same rule. Four
  files at the root; it points at live state, it does not duplicate
  it. No `docs/state/` snapshot is bundled with it.
- **Brain re-check, 8 Dec 2026: NEEDS-UPDATE.** OSS v1.2 C1/C3
  (JUCE AGPL-3.0-only, book still says GPLv3; drop severity from
  license findings) and Testing & QA v1.2 D15 (one JSON per run,
  not the book's accumulating `device_results.json`) are stale,
  with errata already carried in PR #6 / #7 READMEs. No Drive
  rebuild exists; nothing to re-place.
- **ZDoom book:** deliberately not placed here (no modding
  surface). Placed in Sovereign-Nodes PR #7 instead. Revisit only
  at Phase 01 engine selection, if the chosen fork needs it.
- **Phase 01–08 blueprints:** all NOT STARTED / NOT GRANTED, TBD
  sections (`blueprints/phases/`). Ten architecture blueprints
  (`blueprints/architecture/ASSETS.md` etc.) are TBD shells, 5 TBDs
  each. That is the plan's honest state, not drift.

## Hardware facts (AUTH-H, 23 Nov 2026)

- **Reference host:** i5-8365U, UHD 620, ~15.8 GiB. cmake 4.4.4,
  git 2.53.0, python 3.14.9 present; **ninja absent**;
  VS/MSVC/SDK lane not captured pending an approved read method.
- **No benchmark, no build, no gate promoted** by AUTH-H. The
  inventory proves host readiness only.
- **Glenn's laptop is the build machine** (Dell Latitude 5400,
  Windows 11 + WSL2). This VM has no Windows toolchain, no
  MSVC, no device. Windows builds and device gates are laptop
  work, specced in the laptop handoff, not runnable here.
- **Sovereign-Nodes game reference:** main `44034e9`, Godot 4
  hybrid + GZDoom `.pk3`. That repo is the game; this repo is the
  future engine. Do not mix their state.

## Post-mortems (durable lessons, earned the hard way)

1. **Never chain a branch delete after a merge.** 4 Dec 2026
   (fleet): a failed draft-PR merge was followed by the chained
   delete, which removed the PR's head branch and auto-closed
   the PR. Prune only after confirming the merge succeeded, as
   a separate step.
2. **Never merge on a fabricated SHA.** Merges were attempted
   with invented `--match-head-commit` SHAs; GitHub rejected
   them. Copy SHAs verbatim from tool output only.
3. **Handbook merges collide on the README.** Each handbook PR
   adds its own fresh `docs/handbooks/README.md`; only the first
   merges cleanly. Sequential merges with rebases, preserving
   every section — the known pattern, not a new problem.
4. **Draft PRs cannot merge via the API.** Mark ready first
   (`gh pr ready N`), then squash-merge (`gh pr merge --squash`).
   The raw REST merge/ready endpoints 404 on this token.
5. **The token lacks workflow scope.** It cannot create or edit
   `.github/workflows/*` (verified: tree creation 404s on those
   entries). CI creation is Glenn's browser / laptop step; do
   not route around it.
6. **Execution-risk flag is a hard stop.** Stop that action
   cleanly — no retry, no route-around, no doing the same work
   through another tool — and report exactly what tripped and
   the resume point.
7. **`/tmp` is wiped mid-task and nearly full.** Keep working
   files under `~/workspace/`, never `/tmp`.

## Decisions still Glenn's (do not settle in a PR body)

- **Engine selection (ADR-SNE-002):** GZDoom vs UZDoom vs
  BiasedDoom, or none. HOLD until F-00 review + G1–G7 pass.
- **Phase 01 authorization + timing:** when the baseline phase
  starts, and on what hardware evidence.
- **License:** no LICENSE file on file. Gates any REA copy and
  any distribution.
- **CI route:** which workflow, who creates it (browser/laptop),
  what it gates first.
- **ZDoom book revisit** at Phase 01, if the chosen fork needs it.
- Full list with options and a recommendation: the laptop handoff
  spec, workspace, 8 Dec 2026 (not in this repo).

## Standing rules (pointers, not copies)

- Shared GGUF store: `/storage/emulated/0/Documents/.Sovereign_GGUFs`,
  never storage root. Zero GGUF surface here.
- Merge rule: green CI on the head + MERGEABLE/CLEAN, drafts ready
  first, squash-merge, prune after confirming, red stays open.
  No CI here, so the rule currently merges nothing.
- QA D15: one JSON per run, `docs/qa/runs/<date>_<sha>.json`.
- Unknowns are UNVERIFIED, never PASS. Full code only, no TODO
  stubs — when code eventually lands.
