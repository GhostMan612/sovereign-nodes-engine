# Team A — Geometry/Seams (UltraDooM DOOM.WAD teardown squad)

16 Dec 2026. Source: `~/workspace/wad-vault-local/DOOM.WAD` (600, never
git/shared), Ultimate v1.9ud, 12,408,292 B, MD5
`c4fe9fd920207691a9f493668e0a2083`, 36 maps E1–E4. Route B clean-room:
aggregate stats/names/hashes/counts only — no geometry payloads, no
absolute coordinates, no WAD/assets in this folder or git. Personal
extracts: none made; WAD stays in `wad-vault-local/` chmod 600.
D5 clones / main clone untouched. Id maps not redesigned; connective
tissue only.

## Deliverables

| File | What |
|---|---|
| `GEOMETRY-EVIDENCE.md` | Per-map geometry evidence, all 36: extents, floor/ceil ranges, sector/line/sidedef/vertex stats, exit/start seam numbers |
| `geometry-per-map.csv` | Same, 36 rows × 60 aggregate columns |
| `OP1-STITCH-FEASIBILITY.md` | Op1 physical-stitch budgets: coordinate/tag/index/BSP, combined vs ceilings, cluster options |
| `op1-stitch-budgets.csv` | Packing budgets Op1 / E1 / E1+E2 / E1–E4 |
| `CHAMBER-ARCHETYPES.md` | Virtual chamber archetypes: blast/elevator/airlock/hellgate/drop/tram/intermission/secret |
| `SEAM-ATLAS-VERIFIED-E1E4.md` | Seam atlas verified update B001–B035 vs assumed |
| `seam-measured-e1e4.csv` | Measured seam rows with sub-scores |
| `geometry-summary.json` | Source hash, totals, Op1 tag union, packing |
| `geometry_measure.py` | Rerunnable measurement (stdlib only, aggregate-only output) |
| `make_docs.py` | Regenerates the two evidence/atlas docs from CSVs |

Rerun: `python3 geometry_measure.py ~/workspace/wad-vault-local/DOOM.WAD
--out-dir . && python3 make_docs.py`

## Headline numbers

- Totals cross-check census exactly: 5,616 sectors, 32,114 linedefs,
  42,994 sidedefs, 29,831 vertexes, 46,922 segs; starts located 36/36.
- Maps compact: width 2,176–6,784u, depth 1,088–7,136u; exit line 64u
  on 25/33 maps with exits; E1M8/E2M8/E3M8 boss-death exits (no line).
- Seam atlas E1–E4: **24/35 measured physical-feasible, 6 recommended
  physical** (E1 non-secret joins, verdicts unchanged from assumed;
  E2–E4 now virtual-by-choice, not by budget). Secret/chapter hard-fail
  held incl. top score B015 (97).
- Op1 merged: 4,853 linedefs (14.8% of signed ceiling), segs ≤7,988
  est. (12.2%), row span 26,472×3,904 fits ±20,000, REJECT 99,905 B,
  tags 66 slots → 21 distinct (~45 renumbers). Tightest budget:
  BLOCKMAP 16-bit offset field — prototype must measure.
- Scaling wall: all-36 linedefs = 98.0% of 32,767, REJECT 3.94 MB.
  Operation-scale clusters are the stitch unit; coordinates never bind.

## Glenn calls

1. Expand physical set into E2's 6 blast-door joins (measured 80–84,
   enclosed, same-fiction) or hold E1-only physical?
2. Op1 prototype order: Option A cluster (E1M1+M2+M3) first — approve
   TD-04 build on personal bake path?
3. Option C (secret map physically present, gated) — secret-leakage /
   automap / wake semantics acceptable, or keep secret fully virtual?
4. Tram vs intermission at chapter joins (archetype specced, 0 rows).
5. Chamber ride skip policy + scare allowance in hell-gates.
