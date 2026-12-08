<!-- Genesis: new file, 8 Dec 2026 — sovereign-nodes-engine repo-root cognitive file, 4-file protocol (Vision PR #47 pattern). -->
# brain.md — sovereign-nodes-engine

**What this file is.** sovereign-nodes-engine's repo-root cognitive
file under the 4-file Cognitive Root Protocol. A map, not an
encyclopedia: directory / module topology, entry points, commands,
and typed links to external knowledge. Pointers only — never inline
full docs. Every path in the on-main sections below was verified
against main's tree (`fef4d04`, 8 Dec 2026; 536 tree entries).
Paths in open PRs are marked as such and are NOT on main yet.
Distinct from the Codex Brain skill and from the Drive "coding
cheat sheets" folder. If this file disagrees with `AGENTS.md`,
`AGENTS.md` wins.

## Read order

`soul.md` → `intent.md` → `memory.md` → `brain.md`, before touching
anything. (`AGENTS.md` carries the same instruction for its own
governance.)

## Topology (on main)

```
.                               # repo root — docs-only Phase 00 scaffold
├── soul.md / intent.md / memory.md / brain.md
│                               # THIS PR (draft, not on main yet)
├── AGENTS.md                   # canonical law (wins every conflict)
├── README.md                   # 3-line "Verification workspace" note
├── PHASE-00-INSTALL.md         # Phase 00 overlay install + operator checkpoint
├── SNE-F00..F03-INSTALL.md     # F00–F03 install packets
├── WO-000A..F-INSTALL.md       # work-order install packets
├── artifact-chain/             # the chain: intake, work-orders, blueprints,
│                               # evidence, verification, acceptance, decisions,
│                               # reconciliation, archive (+ TEMPLATE.md each)
├── blueprints/                 # architecture/ (10 TBD shells + 9 decided
│                               # boundary docs), phases/ (PHASE-00..08),
│                               # decisions/ (ADR-SNE-002 HOLD)
├── docs/                       # BOOTSTRAP.md, OVERLAY-PROTOCOL.md,
│                               # PHASE-00-START-HERE.md, ROADMAP.md,
│                               # SNE-F00..F03-START-HERE.md, WO-000A..F-START-HERE.md
├── engine/                     # RESERVED — README-only placeholders
│                               # (assets, compatibility, gameplay, platform,
│                               # rendering, scripting, voxels, world,
│                               # integrations/mantle). No implementation.
├── evidence/                   # Phase 00 evidence records
├── governance/                 # governance records
├── registry/                   # registry records
├── scaffold/                   # Phase 00 manifests + SHA-256 lists
├── templates/                  # structured record templates (JSON/Markdown)
├── verification/               # verification plans by area
│                               # (compatibility, licenses, performance,
│                               # persistence, rendering, security)
├── agents/                     # agent prompts (BUILD / RESEARCH / REVIEW)
├── benchmarks/ archive/ releases/
│                               # reserved / record directories
├── tools/ third_party/         # RESERVED — "No implementation or
│                               # third-party source has been imported."
└── .gitignore                  # (no .github/, no LICENSE, no REPO_STATE)
```

## Modules (all documentation; no code modules exist)

- `artifact-chain/` — the working system. Intake → work order →
  blueprint → evidence → verification → acceptance → decision →
  reconciliation. Each stage has `README.md` + `TEMPLATE.md` +
  `SNE-*-000[A–F,F00–F03].md` records. The chain is the repo's
  memory; the four root files point at it, they do not replace it.
- `blueprints/architecture/` — SNE-000C architecture, SNE-000D
  execution boundary, SNE-000E boundary review + decision flow,
  SNE-000F closure architecture, F00–F03 boundary docs,
  SNE-HYBRID-001, SNE-RESEARCH-ARCH-000A — plus 10 TBD shells
  (ASSETS, COMPATIBILITY, MANTLE-BRIDGE, PERFORMANCE, PLATFORM,
  RENDERING, SCRIPTING, SECURITY, VOXELS, WORLD).
- `blueprints/phases/` — PHASE-00-FOUNDATION (the only substantive
  phase doc) + PHASE-01..08, all NOT STARTED / NOT GRANTED.
- `engine/` — the future engine's reserved rooms. Every
  subdirectory is a README that says no implementation has been
  imported. Do not mistake the directory names for code.
- `scaffold/` + `templates/` — manifests, SHA-256 lists, and the
  structured JSON record templates the chain runs on.
- `verification/` — plans only. No runs exist yet; the first run
  lands per QA D15 when a phase authorizes one.

## Entry points

- `AGENTS.md` (repo root) — authority and guardrails. Read first.
- `PHASE-00-INSTALL.md` — install + operator checkpoint for the
  Phase 00 overlay; states the research scope and the next
  operator decision.
- `docs/PHASE-00-START-HERE.md` — Phase 00 start point.
- `docs/ROADMAP.md` — phases 00–08, with the explicit note that
  none is authorized or completed.
- `artifact-chain/work-orders/SNE-WO-000A.md` — first work order
  (source reconnaissance); F00–F03 in the same directory.
- `blueprints/phases/PHASE-00-FOUNDATION.md` — the evidence-gated
  foundation doc: ADR-SNE-002 HOLD, candidate revisions, and the
  "nothing performed" statement.
- `verification/SNE-F03-HOST-INVENTORY-REDACTED.md` (main,
  PR #3) — the only executed evidence in the repo.

## Commands (exact; there is no build to run)

- **No build, test, or gate command exists on main.** No
  `gradlew`, no `pytest`, no `npm`, no CI workflow. Do not invent
  one and do not claim a gate ran.
- **Document review (this VM):** read the artifact-chain record
  for the work order in question; check its evidence links,
  verification record, and acceptance state. Unknowns stay
  UNVERIFIED.
- **Live repo reads (this VM, API route only):** `gh api
  repos/GhostMan612/sovereign-nodes-engine/...` — main SHA,
  PR list, PR files, tree (`?recursive=1`). No `git fetch`,
  no `git checkout` for this work; those trip execution-risk
  flags on this machine.
- **Windows build readiness (laptop, when authorized):** the
  AUTH-H host inventory is the baseline; the F03 plan in
  `artifact-chain/work-orders/SNE-WO-F03.md` is the procedure.
  Ninja is absent and the VS/MSVC/SDK lane is uncaptured —
  both are open items, not blockers to reading.

## Knowledge links (typed)

- **Handbooks in open draft PRs** (`docs/handbooks/`, 0 on main):
  #4 C++ & JUCE Pack 3, #5 Windows Desktop Packaging 10-pack,
  #6 OSS Licensing / SBOM v1.2 (C1/C3 errata in README),
  #7 Testing & QA v1.2 (QA D15 pointer in README),
  #8 Git & GitHub Actions CI-CD v1.1.
- **Blueprints** (`blueprints/`): PHASE-00-FOUNDATION,
  PHASE-01..08 (TBD), architecture boundary docs, ADR-SNE-002.
- **Evidence** (`evidence/` + `artifact-chain/evidence/`):
  SNE-EVD-000[A–F, F00–F03]; SNE-EVD-000D records the no-
  placeholder-PASS rule.
- **Drive — "coding cheat sheets" folder** (Google Drive, link
  only — do not move; the Codex Brain skill inventories it by
  path, 64 sets + 1 zip as of 8 Dec 2026). PDFs are human
  reading; the canonical agent memory is Markdown.
- **Closeout decisions** (workspace, not in this repo):
  `~/workspace/your_files/masterbook-closeout-decisions-2026-12-06.md`
  — QA D15, Geo D14, TS MCP D12, Godot D11, Federal D11,
  Flutter D1/C9.
- **Sovereign-Nodes game repo** (separate repo, the game):
  GhostMan612/Sovereign-Nodes, main `44034e9` — Godot 4 hybrid
  + GZDoom `.pk3`. Its ZDoom handbook (PR #7) and Godot books
  do not belong here.

## Pending — in open PRs, NOT on main (do not cite as on-main paths)

- `docs/handbooks/` — 5 books in PRs #4–#8 (drafts, MERGEABLE,
  no CI). Each PR carries its own fresh `docs/handbooks/README.md`;
  sequential merges + rebases at merge time.
- `soul.md` / `intent.md` / `memory.md` / `brain.md` — this PR
  (draft). Four files at the root; no `docs/state/` snapshot is
  bundled with it.
- `docs/state/` — does not exist yet, in any PR. The state
  handoff is separate future work; this foundation points at
  live state instead of duplicating it.
