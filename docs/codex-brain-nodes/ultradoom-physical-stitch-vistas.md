---
id: game-engine/ultradoom-physical-stitch-vistas
title: Physical stitch vistas, maximal real geometry between maps
type: decision
status: active
severity: hard_invariant
domains: [game-engine, ultradoom, campaign]
tags: [stitch, vistas, cluster-budget, tag-renumber, dormant-zones]
review_after: 2027-06-01
supersedes: []
edges:
  requires: [game-engine/ultradoom-campaign-master-levels, game-engine/wad-id24-formats-fuzz]
  related: [game-engine/bsp-visplane-rendering, game-engine/ultradoom-dynamic-music, game-engine/ultradoom-level-generation-swarm]
repos:
  - repo: GhostMan612/sovereign-nodes-engine
    verified_sha: 36a436c
    verified_at: 2026-12-15
    paths: [docs/phase01]
meta:
  source_set: UltraDooM stitch lock (Glenn, 16 Dec 2026)
  source: parent task brief, 16 Dec 2026; no payloads in vault
  verified_by: Phoenix, distillation 16 Dec 2026; Glenn lock 16 Dec, budgets as briefed
---

# Physical stitch vistas, maximal real geometry between maps

Glenn lock, 16 Dec 2026: stitching is maximally physical. Adjacent maps in an Operation are real geometry in one shared space — a window in E1M2 looks out on the actual E1M3, not a backdrop, skybox trick, or portal fake.

## Rule

- Virtual stitching (teleport/transition fakes) is permitted only where physical stitching hard-fails: secret-map and chapter boundaries. Everywhere else, if it can be real geometry, it is real geometry.
- Tag renumbering on merge is mandatory, never optional: merged maps share one tag space, and colliding sector/linedef tags cross-trigger. Operation 1 renumbered 63 tags down to 20 unique, 13 of them colliding — an unrenumbered merge is a broken merge even if it loads.
- Hard format ceilings bound every cluster: 65535 linedefs and 65535 segs (16-bit indices), coordinates within ±32768. Cluster budgets are checked against the ceilings before stitching, not after a failed build.
- Budget proof: Operation 1 cluster is 4853 linedefs, 14.8% of the 65535 ceiling — comfortable. All 36 maps of a full set in one cluster would reach 98% of ceiling — that is why clusters are Operation-sized, not chapter- or game-sized.
- One shared space means every monster in the cluster exists at once: dormant zones are the all-awake mitigation. Monsters outside the active zone stay dormant until the player enters or a trigger wakes them; never let a whole Operation wake on the first gunshot.
- Sky and music are per-cluster properties, chosen for the stitched space as a whole, not inherited per-map — a vista into the next map must not show a different sky than the room you stand in.

## Verify

E1M2 window shows real E1M3 geometry in-engine; merged cluster tag audit shows zero collisions after renumber; linedef/seg counts and coordinate extents checked against 65535 / ±32768 pre-build; firing in zone 1 leaves later zones dormant; one sky and one music identity per cluster.
