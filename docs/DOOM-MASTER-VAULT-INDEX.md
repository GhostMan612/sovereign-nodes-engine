# DOOM MASTER VAULT — Index

Glenn's Doom bible, mapped. Updated 16 Dec 2026. Five layers: distilled law (Codex Brain),
reference (encyclopedia), sources (research library), evidence (teardown), plan (master plan).
Payloads (official WADs/music) live only in the private wad-vault — never git, never shared.

## Layer 1 — Codex Brain (distilled law, read first)

`~/brain.md` map → `~/workspace/codex-brain/INDEX.md` routing → `vault/game-engine/`.
Verified corrections in nodes outrank handbook PDFs and memory.

Game-engine base (14 Dec): clean-room-protocol, fixed-point-16-16, bsp-visplane-rendering,
collision-blockmap-fuzz, deterministic-playsim-35hz, fps-input-director-determinism,
game-ai-state-machines, game-audio-no-ndk, indexed-rasterizer-zero-gc, wad-id24-formats-fuzz.

UltraDooM plan nodes (15 Dec): ultradoom-vision-two-flavors, ultradoom-bake-pipeline-zones,
ultradoom-demo-apk-tier1, ultradoom-d5-strict-proof, ultradoom-campaign-master-levels,
ultradoom-dynamic-music, ultradoom-level-generation-swarm, ultradoom-sovereign-phase2.

Verified-knowledge nodes (16 Dec, from census/squad/bake proof):
ultradoom-wad-format-building-from-scratch, ultradoom-physical-stitch-vistas,
ultradoom-census-196-verified, ultradoom-operations-director-corpse,
ultradoom-renderer-gaps-never-strip, ultradoom-bake-op1-pack-proof.

Rebuild verified 16 Dec 2026: 93 nodes / 92 active / 276 edges / 0 dangling / drift clean.
(counts/dangling/drift must be clean; supersede nodes, never overwrite).

## Layer 2 — Encyclopedia (reference bible)

`~/workspace/doom-encyclopedia/INDEX.md` — 9 chapters, ~286 KB:
01 timeline+all 196 maps · 02 monsters · 03 weapons/items · 04 mechanics/specials ·
05 ID24/Boom/MBF21 · 06 level design/seams/operations · 07 audio/music ·
08 engine+D5 glossary · 09 sources/clean-room. Pushed PR #13 `docs/doom-encyclopedia/`,
Drive zip private verified. Corrections 16 Dec: E4 music shuffled, ID24 reserved
specials 2048–4095, Calamity Blade ranged, exit special 124, Legacy editor numbers 3007–3014.

## Layer 3 — Research library (sources)

`~/workspace/doom-research-library/INDEX.md` — 84 hash-verified files: ID24 0.99.2 CC0 spec
set, Boom/MBF21/UMAPINFO/MUSINFO docs, Unofficial Doom Specs, Romero SIGIL docs, Freedoom
manual, WAD Designers' Handbook, Doom Builder Illustrated. Reference consultation only;
GPL/copyrighted material never copied into repo. Drive zip private verified.

## Layer 4 — Teardown evidence (measured truth)

`~/workspace/ultradoom-wad-teardown/` — census (196/196 maps verified, skeleton filled),
grammar (39 rules), seam atlas (195 boundaries), audio catalog (710 lumps names/sizes),
squad 9-team DOOM.WAD teardown, vault-census + vault-census-final, Op1 census.
Aggregate stats/names/hashes only — 0 payload files. Squad evidence PR #13 + Drive zip.

Design docs `~/workspace/your_files/`: operations hybrid + timeline/death-drop,
megamap stitching, level-design complete plan, Operation 1 complete design,
WAD timeline checklist, demo APK WO, work orders/dynamic music, engine spec.

## Layer 5 — Master plan (execution)

`~/workspace/ultradoom-master-plan/MASTER_PLAN.md` + blueprints 01–12, PR #13
`docs/ultradoom-master-plan/`, Drive package verified. Laptop/local agents pull PR #13.

## Private payload vault (never git)

Drive `sovereign-nodes-engine/wad-vault` (unshared) + local `~/workspace/wad-vault-local/`
(dir 700, files 600): full campaign WAD set 196/196, PSX Hodges pk3, Op1 pack.
Bake = personal build only, fail-closed manifest, no BYO/SAF.

## How an agent builds a level from scratch (recipe)

1. Read nodes: clean-room-protocol → wad-format-building-from-scratch →
   level-generation-swarm → physical-stitch-vistas (campaign) .
2. Grammar first: topology graph, critical path, keys visible before locks,
   secrets branch never gate, loops over dead ends (encyclopedia ch06, grammar rules).
3. Author sectors (rectangles/polygons) in Python; generate vertexes/linedefs/sidedefs,
   things with skill flags, specials/tags from ch04 table.
4. Build BSP (seg splitting, subsectors, nodes), BLOCKMAP (128-unit grid), REJECT.
5. Pack lumps: header + directory; texture names only, no official assets in original levels.
6. Validate: reachability, key/exit gating, secret reachable, economy ratio, soft-lock search.
7. Engine proof headless: render start/hub, bot walk complete, replay hash match.
8. Glenn playtest = taste gate. Bot proves possible; Glenn decides good.
Proof this works: UD01 "Cold Open" (13 sectors, 18 monsters, bot 18/18, HP 57) and
seam chamber MAP99, both authored + played by our engine 16 Dec 2026.

## Standing law (one line each)

Route B clean-room, no GPL source. Director kept. Physical stitch maximal, vistas real,
virtual only hard-fail. No BYO — baked personal build. D5 strict gates v1.0, corpus 0/8.
Never strip "unused" art. E1M1 anchor hash `5eefbb22…` unchanged absent documented exactness.
