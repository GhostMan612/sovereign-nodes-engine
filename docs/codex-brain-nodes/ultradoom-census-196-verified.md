---
id: game-engine/ultradoom-census-196-verified
title: Census 196/196 verified, version traps and ID24 editor mapping
type: rule
status: active
severity: hard_invariant
domains: [game-engine, ultradoom, census]
tags: [census, version-traps, id24, editor-numbers, music]
review_after: 2027-06-01
supersedes: []
edges:
  requires: [game-engine/wad-id24-formats-fuzz, game-engine/ultradoom-campaign-master-levels]
  related: [game-engine/ultradoom-bake-pipeline-zones, game-engine/ultradoom-dynamic-music]
repos:
  - repo: GhostMan612/sovereign-nodes-engine
    verified_sha: 36a436c
    verified_at: 2026-12-15
    paths: [docs/phase01]
meta:
  source_set: UltraDooM map census (16 Dec 2026)
  source: parent task brief, 16 Dec 2026; no payloads in vault
  verified_by: Phoenix, distillation 16 Dec 2026; census 196/196 as briefed
---

# Census 196/196 verified, version traps and ID24 editor mapping

The full campaign census is closed: 196/196 maps verified. Per-chapter totals are recorded from the census, hard difficulty hit points included; the densest chapters by hard HP are Plutonia at 804260 and Legacy at 820760 — Legacy, not Plutonia, is the HP ceiling the director budgets against.

## Rule

- Version identity is part of the census, not a detail: the PSN Plutonia "pill" is a distinct-version trap — verify the exact build before counting or baking, never assume a same-named release is the PC original. DOOM2 and TNT sources are the patched versions, explicitly not the BFG editions.
- Legacy is ID24 content: its monsters carry editor numbers 3007-3014, weapons 73/77, fuel 68/69. Editor numbers are not engine type ids — the engine must map them explicitly; an unmapped editor number spawning as nothing (or as the wrong thing) is an engine bug, not a data bug.
- id1 is self-contained: id24res is not needed alongside it. Do not add a resource dependency the census proved unnecessary.
- E4 music is shuffled, not sequential — the mapping is exact: E4M1=D_E3M4, E4M2=D_E3M2, E4M3=D_E3M3, E4M4=D_E1M5, E4M5=D_E2M7, E4M6=D_E2M4, E4M7=D_E2M6, E4M8=D_E2M5, E4M9=D_E1M9. "Fixing" it to E4 order would be introducing the bug.
- SIGIL is pinned at v1.21 exactly; another SIGIL version is a different census entry and needs re-verification, not a silent swap.

## Verify

Census recount returns 196/196 with Plutonia 804260 / Legacy 820760 hard HP; source builds checked against the version traps (PSN Plutonia pill, patched DOOM2/TNT not BFG, SIGIL v1.21); Legacy editor numbers 3007-3014, 73/77, 68/69 all resolve through the engine mapping table; E4 music table matches the nine assignments above; id1 loads with no id24res present.
