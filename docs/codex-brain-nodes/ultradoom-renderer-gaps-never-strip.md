---
id: game-engine/ultradoom-renderer-gaps-never-strip
title: Renderer gaps on record, never strip sky switch anim art at bake
type: rule
status: active
severity: hard_invariant
domains: [game-engine, ultradoom, rendering]
tags: [renderer-gaps, sky, sprite-anim, bake, retro, blu]
review_after: 2027-06-01
supersedes: []
edges:
  requires: [game-engine/bsp-visplane-rendering, game-engine/indexed-rasterizer-zero-gc]
  related: [game-engine/ultradoom-bake-pipeline-zones, game-engine/ultradoom-demo-apk-tier1]
repos:
  - repo: GhostMan612/sovereign-nodes-engine
    verified_sha: 36a436c
    verified_at: 2026-12-15
    paths: [docs/phase01]
meta:
  source_set: UltraDooM renderer audit (16 Dec 2026)
  source: parent task brief, 16 Dec 2026; no payloads in vault
  verified_by: Phoenix, distillation 16 Dec 2026; gap counts as briefed
---

# Renderer gaps on record, never strip sky switch anim art at bake

Known renderer gaps, measured not guessed: sky is wrong across E2-E4 (454/579), sprites have no animation, roughly 500 decor things render invisible, switches do not flip to their pressed state, and palette shifts (damage/pickup flashes) are missing. These are engine work items — they are not content problems, and content must not be trimmed to match today's renderer.

## Rule

- Never strip "unused" sky, switch, or animation art at bake time. Art the current renderer cannot show is exactly the art the fixed renderer will need; stripping it converts a renderer gap into permanent content loss and forces a re-bake from sources that may not be at hand.
- The bake keeps the full art set; the renderer backlog (sky E2-E4, sprite anim, invisible decor, switch flip, palette shifts) burns down against content that is already complete.
- Low-end hardware gets a RETRO mode rather than a reduced content set: the BLU is the low-end target, and RETRO scaling/settings are how it stays playable — same maps, same art, cheaper presentation.

## Verify

Bake output contains sky/switch/anim art for content the renderer cannot yet display (spot-check E2-E4 skies); gap list tracked with counts 454/579 sky and ~500 invisible decor until each closes in-engine; BLU runs the same pack in RETRO mode without a separate stripped build.
