# Op1 physical-stitch feasibility — measured budgets

16 Dec 2026, Team A. Op1 "Phobos Incursion" = E1M1, E1M2, E1M3, E1M9
(secret), E1M4, E1M5. Aggregate numbers only; data in
`op1-stitch-budgets.csv` + `geometry-summary.json`, regenerate with
`geometry_measure.py`. Question: can Op1's six maps merge into one lump
in Glenn's personal bake (secret joins B003/B004 stay virtual by
hard-fail, so the physical candidate is really two clusters —
E1M1+E1M2+E1M3 and E1M4+E1M5, or all six with secret branch gated)?

## Verdict: budgets pass with large headroom; tags and BSP are the work

| Budget | Op1 combined | Ceiling | % of ceiling |
|---|---:|---:|---:|
| Linedefs | 4,853 | 32,767 (signed) | 14.8% |
| Sidedefs | 6,324 | 65,535 | 9.6% |
| Sectors | 894 | 65,535 | 1.4% |
| Vertexes | 4,465 | 65,535 | 6.8% |
| Segs (pre-rebuild sum) | 6,946 | 65,535 | 10.6% |
| Segs (rebuild est. +0–15%) | 6,946–7,988 | 65,535 | ≤12.2% |
| Ssectors / Nodes | 2,175 / 2,169 | 32,767 (child index) | 6.6% |
| Things | 1,569 | — | — |
| REJECT merged (894²/8) | 99,905 B | — | 5.7× sum of parts (17,560 B) |
| BLOCKMAP offset table est. | ~12.8 KB + line lists | 65,535 B offset field risk | measure at prototype |

Coordinate budget [measured extents]: sum of widths 25,192u, max depth
3,904u. Row packing with 256u seam corridors spans 26,472×3,904u —
**fits the ±20,000 safe band** (span <40,000) with 13,528u to spare, no
2D packing cleverness needed. Grid packing would span ~10,036²u.
Translations should be multiples of 64u (flat phase); every Op1 map
extent is already a multiple of 8u, most of 64u, so phase-preserving
offsets exist. Z: exit→start floor deltas inside Op1 are +24, +336,
−168 (secret), +40 (secret), −200 — absorbed by per-map Z offset;
nothing in vanilla geometry forbids it, but sky/fake-ceiling heights
move with the map, which is exactly what the prototype must eyeball.

## The real costs, ranked

1. **Tags.** Six maps use 66 distinct-tag slots collapsing to a union of
   only 21 distinct values — i.e. ~45 collisions to renumber, max tag
   999 (sentinel-style, on E1M2/E1M3). Scheme: per-map tag block offset
   (+1000 per map index), sentinel tags remapped into the map's block,
   seam machinery reserved 60000+ (below generalized-special ranges,
   which are specials, not tags — no conflict). Tag 0 lines stay 0.
   Acceptance: automated audit that no special fires across clusters
   (fire every switch in cluster A, assert zero sector motion in B).
2. **BSP rebuild.** Segs/nodes/ssectors are rebuilt, never concatenated.
   E1 segs/linedef median 1.416; merged estimate ≤7,988 segs is 12% of
   ceiling — headroom is not the risk, node-build quality at grafts is
   (slime trails, HOM). Mitigation: graft only at 64u exit-width
   openings (native exit length on all Op1 maps), snap to existing
   vertices, corridor ≥128u long so partition lines don't slice both
   maps' detail. Visplane count after merge is unmeasured — the one
   number this teardown cannot give without building; prototype gate.
3. **Sound wake / REJECT.** Merged REJECT is 99,905 B if built honestly.
   A lazy all-visible REJECT wakes every monster in the Operation on
   first shot — director budget and ambush design both break. Honest
   REJECT + sound-blocking lines at seam corridors are mandatory, and
   ambush-flag counts (E1M1: 28 of 29 hard monsters ambush) mean wake
   behavior is load-bearing, not cosmetic.
4. **BLOCKMAP.** Row packing 26,472×3,904 → 207×31 = 6,417 cells,
   offset table ~12.8 KB before line lists. Vanilla BLOCKMAP offsets
   are 16-bit; total lump must stay <65,535 B or the engine must read
   extended blockmaps (limit-removed territory — D5 evidence stops
   applying). Sum of the six original BLOCKMAPs is 49,742 B, so a
   merged lump plausibly lands near the line. **This is the tightest
   budget in Op1** and the first thing the prototype measures. Grid
   packing (79×79 cells) barely helps the offset table; line-list bytes
   dominate. If it overflows: two-cluster stitch (below) halves it.
5. **Music/sky.** One default music + one sky per merged lump; per-region
   restart via ID24 music lines at seam thresholds (direction-aware,
   backtrack-safe). E1 sky-sector share is low (0.7–25.2%) and same-sky
   across E1, so sky is a non-issue inside Op1 specifically.

## Cluster options

| Option | Linedefs | % signed ceiling | Span (row) | Notes |
|---|---:|---:|---|---|
| A: E1M1+M2+M3 | 2,545 | 7.8% | ~13,600×3,904 | B001+B002 grafts; secret exit stays virtual drop-shaft out of E1M3 |
| B: E1M4+M5 | 1,655 | 5.1% | ~8,000×3,232 | B005 graft; entered via virtual elevator from E1M9 or blast-door from E1M3-skip path |
| C: all six, secret gated | 4,853 | 14.8% | 26,472×3,904 | E1M9 physically present but only reachable via secret seam; risks: automap/secret-count leakage, monster wake into secret branch, corpse-drop re-entry semantics |
| D: whole E1 (9 maps) | 7,496 | 22.9% | row 43,664 ✗ ±20k; grid ~14,542² ✓ | Needs 2D packing; B008 graft is the visual risk (light Δ255, sky 3.5→39.2%) |

Recommendation: **prototype Option A first** (B001 is the cleanest graft
in E1–E4: score 94, Δfloor 24, tag overlap 3, light Δ0), measure
BLOCKMAP/REJECT/visplanes on the real rebuild, then decide B/C/D with
numbers. Option C's secret-leakage questions are Glenn calls, not
budget questions.

## Scaling context (why Operations, not episodes, are the stitch unit)

| Scope | Linedefs | % 32,767 | Segs | % 65,535 | REJECT merged | Grid span |
|---|---:|---:|---:|---:|---:|---:|
| Op1 (6) | 4,853 | 14.8% | 6,946 | 10.6% | 99,905 B | 10,036² |
| E1 (9) | 7,496 | 22.9% | 10,765 | 16.4% | 240,818 B | 14,542² |
| E1+E2 (18) | 16,186 | 49.4% | 22,641 | 34.5% | 1,014,601 B | 18,746² |
| E1–E4 (36) | 32,114 | **98.0%** | 46,922 | 71.6% | 3,942,432 B | 26,512² |

All-36 in one lump is arithmetically dead: linedefs at 98% of the
signed ceiling leave 653 lines for every seam graft in the game, REJECT
alone is 3.9 MB, and that is before SIGIL. Coordinate span is never the
binding constraint at Operation scale (grid packing always fits
±20,000); **linedef signed ceiling and REJECT growth (sectors²) are.**
Operation-sized clusters (~5k linedefs) sit at ~15% — the 30-Operation
shape is also the right stitch granularity, independent of design taste.

## Unmeasured / prototype gates

Visplanes after rebuild · BLOCKMAP total bytes · node-build artifacts
at grafts · sound-wake radius across corridors · demo/replay hash
stability of merged lump · save/load size · director anchor behavior in
merged space. None can be settled from aggregate census; all are
TD-04 prototype acceptance criteria.
