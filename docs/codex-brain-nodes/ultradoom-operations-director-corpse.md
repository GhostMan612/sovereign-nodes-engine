---
id: game-engine/ultradoom-operations-director-corpse
title: Thirty Operations, director caps, segment corpse timer
type: decision
status: active
severity: recommended
domains: [game-engine, ultradoom, campaign]
tags: [operations, director, corpse-timer, elites, budgets]
review_after: 2027-06-01
supersedes: []
edges:
  requires: [game-engine/ultradoom-campaign-master-levels, game-engine/fps-input-director-determinism]
  related: [game-engine/game-ai-state-machines, game-engine/ultradoom-dynamic-music]
repos:
  - repo: GhostMan612/sovereign-nodes-engine
    verified_sha: 36a436c
    verified_at: 2026-12-15
    paths: [docs/phase01]
meta:
  source_set: UltraDooM Operations design (16 Dec 2026)
  source: parent task brief, 16 Dec 2026; no payloads in vault
  verified_by: Phoenix, distillation 16 Dec 2026; director kept by Glenn, tuning as briefed
---

# Thirty Operations, director caps, segment corpse timer

The campaign is 30 Operations covering all 196 census maps exactly once — no map repeats, none is skipped. Operations run 4-8 maps, average 6.53. Death restarts the Operation, not the map and not the campaign: the Operation is the unit of failure.

## Rule

- The director is kept — Glenn's call, not up for re-litigation. It spends from encounter budgets under hard caps: 6-12 monsters alive at once, hitscan at most 1/3 of the alive mix, spawns drawn from era-appropriate pools (a map's own era roster, not the whole bestiary).
- Corpse-drop timing is segment-scoped. The segment variant scored 34/34; the full-Operation variant only 6-9/34. Do not widen the timer scope to the whole Operation — that variant is measured worse, not merely untested.
- Keys never drop: no corpse, timer, or director event may produce or relocate a key. Key placement stays authored, so progression can never soft-lock on a drop roll.
- Elites anchor Operation finales: each Operation ends on an elite encounter, giving the 4-8 map arc a climax the death-restart stakes attach to.

## Verify

Operation manifest lists 30 Operations, 196 maps, each exactly once, sizes 4-8 averaging 6.53; director soak never exceeds 12 alive or 1/3 hitscan and only draws era pools; corpse timer fires segment-scoped with zero key drops across the soak; death returns the player to Operation start; every Operation finale fields its elite.
