# Handbooks — sovereign-nodes-engine

Masterbook cheat-sheet library for this repo (Codex Brain). Each set is placed
by its own draft PR; this index is cumulative — merged entries accumulate here.

| Set | File | Drive version | Status |
|---|---|---|---|
| Game Engine Architecture (10-pack) | `game-engine-architecture-v1.0-10pack.pdf` | v1.0 | placed (this PR) |

## Game Engine Architecture v1.0 — fit and errata

Fit: this repo is Phase 01, a pure-Kotlin/JVM Doom engine (Compose shell
future, zero NDK, ID24-native, clean-room Route B). This set is the core
discipline book: clean-room protocol, fixed-point math, BSP/visplane
rendering, deterministic playsim/replay, collision, game AI, WAD/ID24
formats, no-NDK audio synthesis, FPS input + director systems.

Errata: none known at placement. Fleet pins verified in text at placement:
QA D15 one JSON per run at `docs/qa/runs/<date>_<sha>.json`
(status `pass | fail | flaky | quarantined`); Audio D2 true-peak ceiling
-1.5 dBTP. Forbidden sources named in Book 01 (linuxdoom, Chocolate Doom,
doomgeneric, Mocha Doom, Managed Doom, GZDoom/UZDoom, KEX, any GPL engine
source); allowed CC0 ID24 spec docs, Unofficial Doom Specs, DoomWiki,
mathematics. The ZDoom/GZDoom set must NOT be placed in this repo
(clean-room contamination).

Queue note: handbook PRs #4–#8 also add this README (add/add collision);
only the first merged applies cleanly, the rest rebase sequentially.
#4 (C++/JUCE) and #5 (Windows Packaging) are stack-irrelevant after the
Phase 01 pivot; close-or-keep is Glenn's call.

## Source

Complete 10-pack PDF verified against Drive "coding cheat sheets" /
Game Engine Architecture v1.0 folder (live 14 Dec 2026): Drive file id
`1LnOJE7p9IZFqyN19Z34wu045nC9jDRAT`, 1,832,850 bytes,
md5 `2b55e4b5fd45915cc2dd87f4ba58d3cd`,
sha256 `128e2fdc12a8d7ac2cc860e26c13094baa61b5cd9e4c5cae6b99f63860eee565`.
Books 01–10 individual PDFs remain Drive source (one set per PR; complete
pack placed). All 11 PDFs SHA-256 verified against relay manifest before
placement. Draft PR — this repo has no CI, so nothing merges under the
standing green+clean rule.
