---
id: game-engine/ultradoom-bake-op1-pack-proof
title: OP1 pack proof, byte-identical put-back, fail-closed verify
type: runbook
status: active
severity: hard_invariant
domains: [game-engine, ultradoom, packaging]
tags: [bake, op1, pack-hash, fail-closed, vault-only, no-byo]
review_after: 2027-06-01
supersedes: []
edges:
  requires: [game-engine/ultradoom-bake-pipeline-zones, game-engine/clean-room-protocol]
  related: [game-engine/wad-id24-formats-fuzz, game-engine/ultradoom-vision-two-flavors]
repos:
  - repo: GhostMan612/sovereign-nodes-engine
    verified_sha: 36a436c
    verified_at: 2026-12-15
    paths: [docs/phase01]
meta:
  source_set: UltraDooM Operation 1 bake proof (16 Dec 2026)
  source: parent task brief, 16 Dec 2026; no payloads in vault
  verified_by: Phoenix, distillation 16 Dec 2026; pack figures as briefed
---

# OP1 pack proof, byte-identical put-back, fail-closed verify

Operation 1 is baked and proven: OP1.WAD is 547421 bytes, 71 lumps, 6 maps. The put-back test is byte-identical — maps extracted and reinserted reproduce the original bytes, hash for hash — and the pack identity is packHash 2507ac2c. That is the standard every later Operation pack is held to.

## Rule

- Verification is fail-closed, proven by negative tests: a tampered byte, a missing lump, or a wrong packHash must reject the pack outright. A verifier that has only ever seen good packs is untested, not trustworthy.
- Baked packs are vault-only: stored chmod 600, never committed to git, never in the repo tree. The repo carries code, specs, and hashes — the pack itself stays in the vault. This node records figures and hashes only, no payloads.
- No BYO: content is baked in at build time for Glenn's personal build; there is no bring-your-own-WAD import path, and none is to be reintroduced as a fallback when a pack is missing — missing pack is a fail-closed error, not an import prompt.

## Verify

OP1.WAD re-hashes to packHash 2507ac2c at 547421 bytes / 71 lumps / 6 maps; put-back round-trip byte-identical; each negative test (tamper, missing lump, wrong hash) rejected; pack file permissions 600 and absent from git; build with pack removed fails closed with no import path offered.
