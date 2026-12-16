#!/usr/bin/env python3
"""Generate GEOMETRY-EVIDENCE.md + SEAM-ATLAS-VERIFIED-E1E4.md from the
aggregate CSVs produced by geometry_measure.py. Numbers only."""
import csv, os, statistics as st
HERE = os.path.dirname(os.path.abspath(__file__))
rows = list(csv.DictReader(open(os.path.join(HERE,"geometry-per-map.csv"))))
seams = list(csv.DictReader(open(os.path.join(HERE,"seam-measured-e1e4.csv"))))
atlas = {r["boundary_id"]: r for r in csv.DictReader(
    open(os.path.join(HERE,"..","..","seams","SEAM-ATLAS.csv")))}

def f(r,k): return float(r[k]) if r[k] not in ("",None) else None
def med(rs,k): return st.median(f(r,k) for r in rs)

out = []
out.append("""# Team A — Per-map geometry evidence, all 36 maps (DOOM.WAD Ultimate v1.9ud)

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
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|""")
for ep in "1234":
    s=[r for r in rows if r["episode"]==ep]
    out.append(f"| E{ep} | {med(s,'width_u'):.0f} | {med(s,'depth_u'):.0f} | {med(s,'sectors'):.0f} | {med(s,'linedefs'):.0f} | {med(s,'floor_span'):.0f} | {med(s,'ceil_span'):.0f} | {med(s,'sectors_sky_pct'):.1f} | {med(s,'bbox_fill_pct'):.1f} | {med(s,'segs_per_linedef'):.3f} | {med(s,'two_sided_pct'):.1f} | {med(s,'line_len_median'):.0f} | {med(s,'lines_axis_pct'):.1f} | {med(s,'lines_diag45_pct'):.1f} | {med(s,'lines_other_angle_pct'):.1f} | {med(s,'clearance_median'):.0f} | {med(s,'light_median'):.0f} |")
out.append("""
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
|---|---|---:|---:|---:|---:|---:|---|---|---:|---:|---:|---:|---:|---:|---|---:|""")
for r in rows:
    out.append(f"| {r['map']} | {r['width_u']}×{r['depth_u']} | {r['sectors']} | {r['linedefs']} | {r['sidedefs']} | {r['vertexes']} | {r['segs']} | {r['floor_min']}/{float(r['floor_median']):.0f}/{r['floor_max']} | {r['ceil_min']}/{float(r['ceil_median']):.0f}/{r['ceil_max']} | {r['sectors_sky_pct']} | {r['exit_floor_median'] or '—'} | {r['exit_len_median'] or '—'} | {r['start_floor']} | {r['start_clearance']} | {r['bbox_fill_pct']} | {r['tag_line_distinct']}/{r['tag_sector_distinct']} | {r['tag_max']} |")
out.append("""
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
""")
open(os.path.join(HERE,"GEOMETRY-EVIDENCE.md"),"w").write("\n".join(out)+"\n")

out = []
out.append("""# Seam atlas — verified update, E1–E4 boundaries B001–B035

16 Dec 2026. Measured replacement for the assumed scores in
`../../seams/SEAM-ATLAS.csv` for the 35 boundaries inside DOOM.WAD
(B036 E4M8→SIGIL stays pending SIGIL.WAD). Aggregate numbers only;
regenerate via `geometry_measure.py` + `make_docs.py`.
Data: `seam-measured-e1e4.csv`.

## Headline: feasibility is not the binding constraint

**24 of 35 boundaries measure physical-feasible (≥70/100); only 6 are
recommended physical.** The assumed atlas had 6 physical / 29 virtual for
this range. Every E2/E3/E4 intra-episode join flips from assumed-virtual
(59–69) to measured-feasible (73–89): combined linedefs never exceed
2,858 (8.7% of the 32,767 signed ceiling), combined segs never exceed
4,327 (6.6% of 65,535), tag overlap is 0–29 tags, and Z-translation
absorbs every floor delta. The atlas's density penalty was simply too
harsh for Doom I scale.

Recommendation nevertheless holds the atlas line — **physical only for
the 6 E1 non-secret joins; E2–E4 virtual-by-design** — because the score
does not measure what actually argues against stitching Hell episodes:
sky identity change (E3 sky-sector share swings 0–49% map to map),
texture/theme rupture, music restart, monster sound-wake across a merged
BSP, director/save mission-boundary semantics, and streaming. Those are
design costs, not budget failures. Expanding the physical set into
E2 (most defensible: enclosed, sky 0–3.7%, blast-door fiction intact)
is a Glenn call, queued in the handoff.

Hard-fail gates held exactly as designed: 8 secret entrance/rejoin joins
and 3 chapter breaks are virtual regardless of score — including
B015 E2M9→E2M6, the highest score in the set (97), and B024 E3M6→E3M9
(92). Score never outranks hidden/optional/returnable.

## Rubric (measured inputs, same /100 shape as atlas)

Geometry /25: exit-line width (64u native; −4 if <64), combined linedefs
(−1 >2,000, −3 >2,600). Vertical /15: |exit-floor − start-floor| bands
(0 / ≤24 / ≤64 / ≤128 / >128), start clearance <72u −3; boss-exit maps
(no exit line) score 8. Visual /20: exit/start light delta bands,
sky-share delta bands, chapter −6. Mechanics /15: tag-overlap bands
(>40/25/10/0), multiple normal exits −2. Audio /10: 7 (music changes
every map; E4 reuses E1 set), chapter 5. Limits /15: worst of
segs/65535, sidedefs/65535, linedefs/32767 (>25% −8, >10% −4, >5% −1 —
no E1–E4 pair triggers worse than −1).

Unmeasured, explicitly: texture/flat identity and pegging, sky identity,
sound propagation, visplane count after rebuild, BSP node-build quality
at the graft, demo-sync impact. A physical verdict here means "budgets
and heights permit; prototype must still prove the graft."

## Boundary table

| ID | From→To | Kind | Δfloor | Tag overlap | Combined lines/sides/segs | Assumed | Measured | Feasibility | Verdict | Seam |
|---|---|---|---:|---:|---|---:|---:|---|---|---|""")
for s in seams:
    a = atlas[s["boundary_id"]]
    out.append(f"| {s['boundary_id']} | {s['from_map']}→{s['to_map']} | {s['kind']} | {s['floor_delta'] or '—'} | {s['tag_overlap']} | {s['combined_linedefs']}/{s['combined_sidedefs']}/{s['combined_segs']} | {a['score_total']} {a['verdict']} | {s['score_total']} | {s['feasibility']} | **{s['verdict']}** | {s['seam_type']} |")
out.append("""
## What changed vs assumed, and what did not

- Verdicts unchanged for all 35 under the recommended policy (6 physical,
  29 virtual) — but the reason changed for 18 of them: E2–E4 joins are
  now *chosen* virtual, not *forced* virtual. That distinction matters
  for the prototype: if virtual chambers feel bad on device, E2 joins
  are the measured-safe fallback, in score order B017 (84), B016 (83),
  B011 (82), B010/B012 (81), B013 (80).
- Weakest measured joins: B033 E4M5→E4M6 (73; Δfloor +184, light Δ111,
  sky 1.8→23.7%) and B008 E1M7→E1M8 (74; light Δ255 — exit sector dark,
  start bright — sky 3.5→39.2%). B008 stays physical per E1 policy but
  is the E1 graft most likely to look wrong; prototype it second, after
  B001 (94, cleanest: Δfloor 24, tag overlap 3, light Δ0).
- Secret-map size prior corrected again: E2M9 is tiny (19 sectors,
  166 linedefs — the atlas's closet prior was right for E2), E1M9/E4M9
  are full-size (147/248 sectors), E3M9 mid (71). No uniform secret
  prior survives; measure per WAD.
- Chapter breaks B009/B018/B027 score 76–81 on budgets alone. They stay
  intermission: world break, boss-death exit with no exit line to graft
  onto, sky/music/roster era change. Budget feasibility is irrelevant
  where there is no door.
""")
open(os.path.join(HERE,"SEAM-ATLAS-VERIFIED-E1E4.md"),"w").write("\n".join(out)+"\n")
print("wrote GEOMETRY-EVIDENCE.md SEAM-ATLAS-VERIFIED-E1E4.md")
