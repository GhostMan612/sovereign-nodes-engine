---
id: game-engine/ultradoom-wad-format-building-from-scratch
title: Building a WAD map from scratch, lump records and BSP builder
type: pattern
status: active
severity: hard_invariant
domains: [game-engine, ultradoom, formats]
tags: [wad, lump-directory, bsp, blockmap, reject, map-building]
review_after: 2027-06-01
supersedes: []
edges:
  requires: [game-engine/wad-id24-formats-fuzz, game-engine/bsp-visplane-rendering]
  related: [game-engine/collision-blockmap-fuzz, game-engine/ultradoom-level-generation-swarm, game-engine/clean-room-protocol]
repos:
  - repo: GhostMan612/sovereign-nodes-engine
    verified_sha: 36a436c
    verified_at: 2026-12-15
    paths: [docs/phase01]
meta:
  source_set: UltraDooM map-building proof (16 Dec 2026)
  source: parent task brief, 16 Dec 2026; no payloads in vault
  verified_by: Phoenix, distillation 16 Dec 2026; UD01 and MAP99 proofs as briefed
---

# Building a WAD map from scratch, lump records and BSP builder

A map is a marker lump followed by its data lumps in the WAD lump directory; each directory entry carries offset, size, and name, and every map lump is an array of fixed-size little-endian records. Get a record size wrong and every following record in the lump misreads — sizes are law, not convention.

## Rule

- Map record sizes (bytes): THINGS 10, LINEDEFS 14, SIDEDEFS 30, VERTEXES 4, SEGS 12, SSECTORS 4, NODES 28, SECTORS 26. Lump size must divide exactly by its record size; a remainder is a corrupt build, fail closed.
- Authoring lumps (THINGS, LINEDEFS, SIDEDEFS, VERTEXES, SECTORS) are inputs; SEGS, SSECTORS, and NODES are derived by the BSP builder, never hand-authored. The builder recursively partitions space, splitting segs at partition-line intersections (seg-split), so each subsector is convex and node traversal gives front-to-back order.
- BLOCKMAP is a 128-unit grid over the map bounds: each cell lists the linedefs crossing it, and collision only tests the player's cell neighbourhood. REJECT is the sector-to-sector visibility matrix used to skip sight checks between sectors that can never see each other.
- Recipe: (1) author vertexes, linedefs, sidedefs, sectors, things; (2) run the BSP seg-split builder to emit SEGS/SSECTORS/NODES; (3) build BLOCKMAP on the 128 grid; (4) build REJECT; (5) assemble marker + lumps into the directory with correct offsets/sizes; (6) validate record-size divisibility, index bounds, and bot traversal before the map counts as built.
- Proof on record: UD01 "Cold Open" built from scratch at 8092 bytes, bot traversal 18/18; seam chamber MAP99 proves the stitch seam construction (see physical-stitch node). Original geometry only — building from scratch never imports official layouts.

## Verify

Rebuild UD01 from its authoring inputs and match 8092 bytes; every lump size divisible by its record size; bot run 18/18; MAP99 seam chamber loads and traverses; a deliberately truncated lump is rejected, not partially read.
