# UltraDooM / Sovereign Nodes Engine — Round 32 integration

Date: 2026-12-20 (CST). Base `a2ba3d1` (R31 head, draft
PR #11, JVM 762/762, Python 144/144, CI 8/8, corpus 0/8
demo-sync PARKED not closed, D5 FULL 10823 parked, anchor
`5eefbb22…`). Glenn fresh go-ahead despite execution-risk
flags `call_01a29612a67e7170819a070a5137891f` (XNOD) and
`call_01a296127d3a746599866049cbc56cf2` (tag), naming
inventory/read/implement/test/integrate/reviewer/Drive/
git/CI/prune. Clean-room Route B (XNOD layout from
DoomWiki "ZDBSP nodes" format article only; no Doom/Boom/
GZDoom/ZDBSP source), no WAD/music/pack payload in git, no
BYO, no workflow edits, no DNA headers. Demo-sync parked,
not closed — not claimed. PR #11 merge remains Glenn's
call. Feat commit `17d21e1`.

Lane patches, both `git apply --check` clean against
`a2ba3d1`, applied lane01 then lane02 (lane02 also check-
clean after lane01; StitchBake.kt overlap resolved with
both preserved: XNOD `SUBSECTOR_MASK` rebase/validate and
variable tag blocks; grep-verified, no stale 0x7FFF child
mask in production sources):

- Lane01 XNOD `lane01-xnod-r32.patch` (42,086 B, sha256
  `c7033792e89601ebfed657b90b6aa2829460c68e10b4b5784b173d55099fc0d6`,
  8 files +713/-36).
- Lane02 tag1044 `lane02-tag1044-r32.patch` (19,889 B,
  sha256
  `093ed8d3647a01f3e475be28ff4fd0dca9f5f61b774b9af040a0802405c794c6`,
  3 files +346/-21).

## What landed

- XNOD/ZNOD extended nodes: plain XNOD and zlib ZNOD
  (hard output cap) parsed fail-closed (counts capped,
  orgVerts bounds, seg-count sum, index bounds, truncation/
  trailing bytes rejected); SEGS/SSECTORS may be empty/
  stale/absent, extended lump authoritative. New vertices
  appended after authored VERTEXES (linedef indices keep
  indexing authored lump); 16.16 fixed-point rounded
  half-up to integer map units; seg angle/offset recomputed
  from geometry. GL variants (XGLN/XGL2/XGL3, ZGL*) and
  DeePBSPV4 (`xNd4`) fail typed `BadExtendedNodes`.
- 32-bit node-child encoding widened in memory:
  `SUBSECTOR_FLAG = Int.MIN_VALUE`,
  `SUBSECTOR_MASK = 0x7FFFFFFF`; vanilla u16 children
  widened on load. Required: RUST MAP13 carries 32,993
  subsectors, past the vanilla 32,768 ceiling, so u15
  normalization could not fix it. SeamCorridor rootChild
  sentinel `== -1`; hand-built vanilla Node fixtures
  updated. `SUBSECTOR_FLAG` is a const val (inlined): all
  modules must recompile together.
- Variable per-origin tag blocks: block size
  `max(1000, maxAuthoredTag+1)`, cumulative bases in shelf
  order; clusters fitting 1000 keep historical bases
  byte-identical. Isolation by construction (disjoint
  intervals, tag 0 stays 0, line/sector pairing preserved);
  enlarged blocks noted on bake. Fail-closed: negative
  line/sector tag denies (audit BAKE-LINE/SECTOR-TAG-
  ESCAPE retained), cumulative width past SEAM_TAG_FLOOR
  60000 denies whole (CLUSTER-TAG-RANGE), Long arithmetic
  (Int.MAX_VALUE tag denies, never overflows), exact-fit
  60000 allowed. `OriginPlacement.tagBase/tagBlockSize`
  (defaults -1/0 fail-closed).

## Verified (integrator-run)

- JVM suite **775/775** (engine-core 702 = 689+9 XNOD+4
  tag, engine-vanilla 35, engine-ext 8, tools-wad 30;
  0 skipped/failed; manual kotlinc 2.2.10 + JUnit console,
  JDK 21, fresh class dirs).
- Python **144/144** (scripts 43 + tools/qa 43 +
  tools/corpus-oracle 58). Auto-stitch default census
  unchanged: GREEN 0 / YELLOW 115 / YELLOW-AIRLOCK 0 /
  RED 113, 696 denials, `check` PASS. No Python touched.
- Official-pack smoke (out-of-repo harness, packs read-only,
  aggregate only): **pass 175 / fail 0 / notPresent 21**
  of 196, 35 idle tics (was 174/1/21; 21 = absent Master
  Levels branch packs). RUST MAP13 loads/boots/ticks clean
  (advisory MULTI_PLAYER_START:15 only).
- Official clusters **6/6 VOID_AIRLOCK, grafted 0,
  fallback 0, bake-denied 0**: OP1-E1M1-E1M3, OP1-E1M4-E1M5,
  OP2-E1M6-E1M7, OP2-E2M1-E2M4 (BAKE_DENIED cleared; all
  3 seams VOID_AIRLOCK), OP3-E2M6-E2M7, OP3-E3M1-E3M2.
  Denials retained: CORRIDOR-TRIGGER-LINE x8,
  CORRIDOR-TRIGGER-ASSEMBLY x1 (E3M1>E3M2 closed
  perimeter). No GREEN invented: airlock labelled NOT
  GRAFTED, GREEN true-graft-only.
- Anchor `5eefbb22…` tic 1244 unchanged (not re-run; no
  playsim diff), corpus 0/8 parked, FULL 10823 parked.
- CI on final head verified after push (see PR #11 checks).

## Limits / Glenn calls

- Device UNTESTED at R32 head; airlock walk + HUD
  screenshot owed (earlier APK tested by Glenn).
- XNOD new-vertex precision rounds to integer map units:
  slime-trail cosmetic risk on XNOD maps; seg offset may
  differ <1 unit from builder-stored. Vertex widening is a
  separate lane if wanted. XGL*/DeePBSPV4 still fail closed
  (typed); no roster map needs them.
- Renumbered tags shift for origins after an enlarged
  block (E2M3/E2M4 +45); equality-only consumers
  unaffected, no save/host state keyed on raw renumbered
  values found in tree.
- Official re-census with schema /4 + `red_groups` still
  owed (R31 RED conversion measurement); smoke above is
  the 6-cluster official aggregate, not the 228-seam census.
- True graft still denied real packs; GREEN unproven.
- PR #11 merge Glenn's call.
