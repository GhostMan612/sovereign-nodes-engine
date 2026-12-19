# Team A — Per-map geometry evidence, all 36 maps (DOOM.WAD Ultimate v1.9ud)

16 Dec 2026. Source `~/workspace/wad-vault-local/DOOM.WAD` (600, never git):
12,408,292 B, MD5 `c4fe9fd920207691a9f493668e0a2083`. Aggregate statistics
only — extents are width×depth (no absolute coordinates), heights are
ranges/medians, no geometry payloads, texture/flat names, or sector ids.
Regenerate: `geometry_measure.py` then `make_docs.py` (this file).

Cross-check [verified]: totals 5,616 sectors / 32,114 linedefs match the
earlier census exactly; player-1 start sector located via BSP point
location on 36/36 maps. E1M8/E2M8/E3M8 have no exit linedef (boss-death
exits) — exit columns blank by measurement, not missing data. E4M8 does
have exit lines.

## Episode medians (per map)

| Ep | Width u | Depth u | Sectors | Linedefs | Floor span | Ceil span | Sky sectors % | BBox fill % | Segs/linedef | Two-sided % | Median line len | Axis % | Diag45 % | Other-angle % | Clearance med | Light med |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| E1 | 4224 | 3232 | 147 | 830 | 344 | 376 | 6.3 | 45.2 | 1.416 | 28.1 | 64 | 78.4 | 6.4 | 14.6 | 112 | 144 |
| E2 | 3552 | 3712 | 181 | 1094 | 208 | 320 | 2.9 | 63.6 | 1.382 | 27.5 | 64 | 79.8 | 9.9 | 9.8 | 96 | 160 |
| E3 | 3712 | 4352 | 125 | 687 | 264 | 312 | 23.5 | 44.6 | 1.369 | 27.0 | 89 | 73.8 | 9.3 | 17.5 | 96 | 160 |
| E4 | 3072 | 3440 | 170 | 1068 | 416 | 440 | 19.4 | 46.7 | 1.596 | 47.0 | 64 | 77.7 | 8.2 | 14.0 | 128 | 144 |

Reading: maps are compact (width 2,176–6,784u, depth 1,088–7,136u across
all 36) and axis-dominant (~74–80% axis-aligned linedefs, ~6–10% at 45°),
so 90°-rotation/translation packing preserves grid and texture phase.
E3 is the sky episode (median 23.5% sky-ceiling sectors, E3M9 49.3%,
E3M1 48.7%); E2 is the enclosed episode (2.9%). E4 is densest per linedef:
median segs/linedef 1.596 and two-sided lines 47.0% vs ~27–28% elsewhere —
E4 BSP rebuilds will split most. BBox fill (sector area ÷ bounding box)
medians 45–64%: maps are not rectangles; shelf packing wastes roughly
half the bounding area, which the Op1 budget's 25% waste allowance may
understate for row packing (see OP1-STITCH-FEASIBILITY.md).

Global height envelope [verified]: floors −448…+592, ceilings −384…+624.
805 sectors have clearance <56u (crushers/doors/steps — chamber doors must
not copy that; player needs 56u). 6,856 of 32,114 linedefs (21.3%) are
<32u — micro-geometry is common, so seam grafts must snap to existing
vertices, never subdivide blindly. Only 29 duplicate vertices in 29,831.
Exit linedef length is 64u on 25 of 33 maps with exits (32u on five:
E2M1, E2M2, E2M3, E2M6, E2M7) — a 64u-wide, 72–128u-clear chamber door matches the
native exit grammar; start-sector clearance ranges 56–344u, median 112u.

## Per-map table (campaign order, secret slotted at discovery)

| Map | W×D u | Sec | Lines | Sides | Vtx | Segs | Floor min/med/max | Ceil min/med/max | Sky% | Exit floor med | Exit len | Start floor | Start clear | Fill% | Tags L/S distinct | Max tag |
|---|---|---:|---:|---:|---:|---:|---|---|---:|---:|---:|---:|---:|---:|---|---:|
| E1M1 | 4576×2816 | 88 | 486 | 666 | 470 | 747 | -136/-8/136 | -40/96/264 | 8.0 | -24.0 | 64.0 | -24 | 112 | 34.9 | 5/5 | 5 |
| E1M2 | 5312×3904 | 200 | 1033 | 1323 | 942 | 1463 | -232/56/272 | -144/168/512 | 4.0 | -232.0 | 64.0 | 0 | 128 | 45.4 | 10/11 | 999 |
| E1M3 | 4224×3056 | 177 | 1026 | 1326 | 946 | 1445 | -32/88/368 | 64/224/528 | 5.6 | 144.0 | 64.0 | 104 | 144 | 44.0 | 19/20 | 999 |
| E1M9 | 3392×3200 | 147 | 653 | 902 | 581 | 978 | -168/56/208 | -72/264/304 | 25.2 | 88.0 | 135.8 | -24 | 240 | 45.2 | 12/12 | 12 |
| E1M4 | 3720×2784 | 139 | 830 | 1054 | 780 | 1172 | -64/128/328 | 0/200/400 | 0.7 | 192.0 | 64.0 | 128 | 56 | 62.0 | 9/8 | 9 |
| E1M5 | 3968×3232 | 143 | 825 | 1053 | 746 | 1141 | -216/0/112 | -184/72/248 | 6.3 | -8.0 | 64.0 | -8 | 80 | 40.9 | 9/9 | 10 |
| E1M6 | 5776×4768 | 250 | 1352 | 1727 | 1207 | 1862 | -80/48/192 | -24/176/304 | 6.8 | -24.0 | 64.0 | -24 | 88 | 34.4 | 14/14 | 15 |
| E1M7 | 4032×3432 | 170 | 958 | 1223 | 896 | 1371 | -32/32/264 | -16/136/320 | 3.5 | 56.0 | 64.0 | 0 | 72 | 52.3 | 14/14 | 14 |
| E1M8 | 6616×7136 | 74 | 333 | 511 | 328 | 586 | -136/-44/208 | -104/152/240 | 39.2 | — | — | -136 | 80 | 57.6 | 6/10 | 666 |
| E2M1 | 2576×1984 | 92 | 415 | 550 | 371 | 597 | -88/-56/128 | -88/128/384 | 3.3 | -64.0 | 32.0 | -64 | 72 | 68.9 | 20/21 | 999 |
| E2M2 | 3200×5184 | 245 | 1610 | 2076 | 1537 | 2268 | -48/32/160 | 0/136/320 | 0.0 | 64.0 | 32.0 | 64 | 128 | 64.6 | 23/25 | 1323 |
| E2M3 | 3552×2520 | 128 | 953 | 1145 | 874 | 1209 | -48/0/88 | 0/96/256 | 3.1 | 0.0 | 32.0 | -8 | 72 | 56.0 | 1/1 | 1 |
| E2M4 | 3904×3776 | 205 | 1117 | 1439 | 1054 | 1589 | -112/160/592 | -48/296/624 | 0.0 | -48.0 | 64.0 | 64 | 88 | 63.6 | 27/28 | 999 |
| E2M5 | 4288×3712 | 241 | 1353 | 1710 | 1235 | 1847 | -152/8/128 | -64/112/320 | 2.9 | 80.0 | 64.0 | -16 | 144 | 56.9 | 33/34 | 999 |
| E2M9 | 3584×1920 | 19 | 166 | 198 | 160 | 209 | -48/0/16 | 0/128/168 | 0.0 | 0.0 | 64.0 | 16 | 152 | 41.7 | 1/1 | 26 |
| E2M6 | 3296×5000 | 181 | 1094 | 1324 | 967 | 1409 | -24/8/80 | -24/72/288 | 3.3 | 0.0 | 32.0 | 0 | 72 | 38.0 | 22/21 | 22 |
| E2M7 | 3968×2880 | 323 | 1764 | 2252 | 1626 | 2438 | -72/72/264 | -48/160/384 | 1.2 | 72.0 | 32.0 | 0 | 96 | 67.6 | 12/12 | 12 |
| E2M8 | 3136×5056 | 27 | 218 | 278 | 216 | 310 | 0/24/72 | 32/160/280 | 3.7 | — | — | 24 | 256 | 70.9 | 8/9 | 99 |
| E3M1 | 2304×4352 | 39 | 208 | 274 | 194 | 298 | -128/0/104 | -8/88/192 | 48.7 | 0.0 | 64.0 | 0 | 88 | 44.6 | 10/10 | 10 |
| E3M2 | 2872×4352 | 68 | 494 | 625 | 531 | 734 | 0/88/256 | 56/240/272 | 32.4 | 160.0 | 64.0 | 160 | 80 | 32.8 | 13/13 | 13 |
| E3M3 | 3520×3008 | 192 | 1102 | 1394 | 986 | 1478 | -120/40/272 | -8/152/360 | 16.1 | 80.0 | 64.0 | -24 | 112 | 45.9 | 8/9 | 999 |
| E3M4 | 4160×3800 | 186 | 1099 | 1369 | 1027 | 1498 | -16/64/160 | 0/136/472 | 1.6 | 24.0 | 64.0 | 64 | 112 | 38.2 | 18/18 | 18 |
| E3M5 | 4800×4624 | 268 | 1416 | 1846 | 1222 | 1937 | -48/8/248 | -48/88/384 | 3.7 | 0.0 | 64.0 | 0 | 128 | 37.1 | 20/19 | 21 |
| E3M6 | 6784×6792 | 125 | 687 | 949 | 691 | 1108 | -128/32/200 | -56/152/256 | 25.6 | 0.0 | 64.0 | -128 | 224 | 68.5 | 20/20 | 20 |
| E3M9 | 5640×5824 | 71 | 474 | 589 | 456 | 649 | -136/0/128 | -32/80/184 | 49.3 | 0.0 | 64.0 | 0 | 128 | 28.3 | 16/16 | 16 |
| E3M7 | 3712×3840 | 166 | 982 | 1247 | 884 | 1329 | -96/0/256 | -88/128/256 | 0.0 | 0.0 | 64.0 | -72 | 200 | 72.8 | 24/24 | 24 |
| E3M8 | 3712×3992 | 17 | 122 | 173 | 135 | 204 | 0/0/64 | 0/128/256 | 23.5 | — | — | 64 | 128 | 61.9 | 1/2 | 6 |
| E4M1 | 2176×1088 | 81 | 471 | 642 | 439 | 695 | -64/0/104 | -64/88/152 | 21.0 | 0.0 | 64.0 | 0 | 128 | 61.8 | 13/13 | 13 |
| E4M2 | 2200×2648 | 122 | 685 | 1014 | 611 | 1080 | -128/16/232 | -128/168/440 | 2.5 | 184.0 | 64.0 | -32 | 88 | 49.6 | 14/14 | 14 |
| E4M9 | 2296×4576 | 248 | 1644 | 2417 | 1565 | 2671 | -64/48/240 | 0/192/384 | 19.4 | 40.0 | 64.0 | 128 | 128 | 68.7 | 17/17 | 17 |
| E4M3 | 4800×4416 | 156 | 822 | 1216 | 784 | 1359 | -216/-4/288 | -208/268/304 | 26.9 | 168.0 | 64.0 | -200 | 88 | 45.3 | 16/16 | 16 |
| E4M4 | 2832×2496 | 123 | 648 | 925 | 580 | 969 | -24/56/192 | -16/176/224 | 9.8 | 96.0 | 71.6 | 112 | 112 | 38.7 | 15/15 | 16 |
| E4M5 | 4000×3440 | 170 | 1068 | 1705 | 1044 | 1902 | -448/-96/208 | -384/0/256 | 1.8 | -384.0 | 64.0 | -200 | 136 | 53.7 | 12/11 | 12 |
| E4M6 | 4392×2888 | 224 | 1355 | 1963 | 1315 | 2172 | -304/-80/112 | -184/40/256 | 23.7 | -56.0 | 64.0 | -200 | 200 | 43.0 | 21/21 | 666 |
| E4M7 | 3072×3872 | 288 | 1371 | 1981 | 1273 | 2155 | -256/0/256 | -128/168/264 | 8.7 | 16.0 | 64.0 | 128 | 72 | 46.7 | 32/32 | 32 |
| E4M8 | 3680×4552 | 223 | 1280 | 1908 | 1158 | 2043 | -336/-8/184 | -176/112/304 | 31.8 | -80.0 | 54.6 | -40 | 344 | 38.4 | 29/31 | 999 |

Full 60-column data: `geometry-per-map.csv` (line-length percentiles,
angle classes, flag counts, light ranges, sector-area stats, BLOCKMAP
dims, REJECT bytes vs sectors²/8, secret-exit stats).

## Caveats

- Exit floor = median floor of the sector(s) fronting exit linedef(s);
  an exit switch in a closet sector can skew it (E1M2 exit floor −232 is
  the map minimum). Treat floor-delta as chamber-lift sizing input, not
  proof of the exit room's floor. For physical stitching the whole map
  translates in Z, so delta is an offset to apply, not a barrier.
- Sector area via sidedef-oriented shoelace; overlapping/void sectors
  make fill% approximate (±few %).
- Sky% counts F_SKY1-ceiling sectors, not sky visibility or identity.
  Sky identity/texture continuity across a seam is NOT measured here and
  remains a visual-gate input (see seam atlas doc).
- Tag max includes sentinel-style tags (666/999/1323 on 10 maps); a
  renumbering pass must preserve or deliberately remap those, never
  collide a seam tag into them.

