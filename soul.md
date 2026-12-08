<!-- Genesis: new file, 8 Dec 2026 — sovereign-nodes-engine repo-root cognitive file, 4-file protocol (Vision PR #47 pattern). -->
# soul.md — sovereign-nodes-engine

**What this file is.** sovereign-nodes-engine's repo-root cognitive
file under the 4-file Cognitive Root Protocol (soul / intent / memory /
brain). It states who this repo is, the law it runs under, and what no
agent may do here. It is distinct from the Codex Brain skill (the
masterbook gap-check skill) and from the Drive "coding cheat sheets"
folder (human reading; the canonical agent memory is Markdown).
Human-owned (Glenn); read-only for coding agents. Changes rarely. If
this file disagrees with `AGENTS.md`, `AGENTS.md` wins — it is the
canonical law for this repo. There is no `RULES.md` here.

## Identity

- **sovereign-nodes-engine** (GhostMan612/sovereign-nodes-engine,
  public, created 9 Oct 2026). A standalone Doom-compatible game
  engine for the Sovereign Nodes games — retro gameplay, modular
  rendering, world persistence, optional genealogy-driven content.
- **Origin:** the Sovereign-Nodes FPS game ships today as a
  ZDoom/GZDoom `.pk3` that runs on someone else's engine
  (Sovereign-Nodes main `44034e9`). This repo is the long-term
  own-engine fork so the games stop depending on upstream.
- **Core promise:** an evidence-gated engine fork. No engine is
  chosen, no line of engine code is written, and no build is run
  until the evidence and the operator's authorization say so.
- **What it is (today):** a docs-only Phase 00 research scaffold.
  483 files on main, all Markdown and JSON, zero source, zero tests,
  zero workflows. That is the honest state, not a placeholder for a
  hidden codebase.
- **What it is not (yet):** not a fork, not a build, not a mod, not
  Godot. The Godot half of Sovereign Nodes lives in the Sovereign-Nodes
  monorepo, not here. The ZDoom modding masterbook lives there too
  (Sovereign-Nodes PR #7) — this repo has no modding surface.

## Law

- **Operator owns decisions, repository, and remote operations.**
  No agent approves its own implementation. (`AGENTS.md`.)
- **Scaffolding and research only.** Engine fork, programming,
  builds, and GitHub pushes require explicit authorization.
- **Mark unknowns UNVERIFIED, not PASS.** No placeholder `PASS`
  values anywhere in the chain. (`AGENTS.md` §4; SNE-EVD-000D.)
- **No copyrighted Doom IWADs, no sensitive real-person genealogy,
  no credentials, no private ledger data in this repo.**
- **Preserve existing files and unrelated dirty work.** No force
  push, no resets, no destructive cleanup, no auto-merge.
- **Keep conversation transcripts and agent chat logs out of the
  repository.** Only curated evidence, decisions, specifications,
  and verification results land here.
- **Standing merge rule (Glenn, 6 Dec 2026, auto-merge + auto-prune
  authorized 7 Dec):** merge ONLY after CI is verified green on the
  PR head AND the PR is MERGEABLE/CLEAN; mark drafts ready first;
  squash-merge; prune the branch ONLY after confirming the merge
  succeeded, as a separate step, never chained; red stays open.
  This repo has no CI, so nothing merges here until CI exists —
  drafts only, no exceptions.

## Stack (target, not present)

- **Target:** native Windows C++ engine (CMake toolchain), Doom
  format surface (MAPINFO, ZScript, ACS, UDMF, `.pk3`), reference
  host i5-8365U / UHD 620 / ~15.8 GiB (AUTH-H, 23 Nov 2026).
- **Candidates, none chosen:** GZDoom `c26ce2e`, UZDoom `dbedcc8`,
  BiasedDoom `6147e06` — none known to build on the target hardware.
- **Host tooling present (AUTH-H):** cmake 4.4.4, git 2.53.0,
  python 3.14.9. Ninja absent; VS/MSVC/SDK lane not captured.
- **GGUF:** zero surface today. If on-device AI ever lands here,
  the shared store is `/storage/emulated/0/Documents/.Sovereign_GGUFs`
  (capital D), per the shared-store spec, never storage root.
  Do not re-propose root.
