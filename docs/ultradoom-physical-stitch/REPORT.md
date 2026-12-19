# Physical-Stitch Prototype Cluster A — E1M1+E1M2+E1M3 in ONE map

16 Dec 2026. Glenn locked: **as much physical stitching as possible**,
contiguous world, vistas between missions ("look out a window in e1m2 and
see e1m3 or 4"). Virtual seams only for hard-fail secret/chapter joins.

Payload stays vault-only (`~/workspace/wad-vault-local/cluster-a/`, dir 700,
files 600, never git). This report is aggregate only. Builder:
`stitch.py` (own builder, documented WAD format; no source consultation).
Route proof: `pathfind.py` A* + engine `tools-wad walk`.

## What was built [verified]

Three maps translated to non-overlapping bbox slots in a row (512u gaps),
merged into a single map (marker E1M1) with original connective sectors
only. id room geometry is not redesigned: the arrangement pass splits
linedefs where connective sectors overlap seam walls and drops wall pieces
interior to a connective sector (the opening). Original textures, specials
and flags are preserved per sidedef.

- **Layout:** E1M1 x[0,4576], E1M2 x[5088,10400], E1M3 x[10912,15136];
  total bbox 15520×4672u (incl. perimeter corridors) — inside ±32768 with
  room for a full Operation row; a whole 196-map campaign does **not** fit
  one map, Operations remain the stitch unit.
- **Corridor 1 (B001):** E1M1 exit room (floor −24) → south perimeter
  channel (floor 0, steps of 24) → **blast door** (manual door sector,
  BIGDOOR2) in the inter-map gap → E1M2 start room (floor 24). Exit switch
  removed; blast door replaces exit.
- **Corridor 2 (B002):** E1M2 exit room (floor −232) → north channel with
  stair rects (+24 per 512u, rise −208→40) → blast door → east channel →
  south channel → E1M3 start (floor 64). Long perimeter route is the
  honest cost of bbox-slot layout; a folded layout (maps nested L/U shape)
  shortens it in production.
- **Vista window (the Glenn ask):** E1M2 east outdoor ledge (sky sector,
  floor 96/176) → original window strip x[10240,11072] y[1152,1664],
  sill 128 / lintel 320, SUPPORT3 frame, impassable + block-monsters +
  sound-block flags → E1M3 west stairwell/facade. From the E1M2 outdoor
  area you see E1M3's facade and skyline across the 512u gap before you
  ever enter it. Screenshot vault-only: `render-vista.png` (personal).
  First attempt (sill 176/lintel 232 slit) was too slit-like; tall aperture
  is the measured fix. Frame texture/render artifacts remain to polish.
- **Tags:** per-map +1000 block renumber (E1M1 +1000, E1M2 +2000,
  E1M3 +3000), tag 0 stays 0, fan-out preserved. Seam machinery needs no
  tags (manual doors). No tag collisions possible by construction.
- **Exits/starts:** E1M1/E1M2 exit switches removed, E1M3 normal exit kept
  as cluster exit, secret exit converted to normal exit for the prototype
  (full Op1: virtual secret seam to E1M9). E1M2/E1M3 player starts became
  deathmatch starts.
- **Sky/music:** all three maps are E1/SKY1, one sky, no conflict. One map
  = one music lump (D_E1M1 in merged proof); per-mission music in a
  physical cluster needs ID24 music-change lines at seam thresholds
  (designed, not in prototype) or director-driven deck logic.
- **BSP/BLOCKMAP/REJECT rebuilt** by own builder: partition BSP splitting
  segs at partition lines, leaves single-front-sector; BLOCKMAP sampled
  line lists; REJECT conservative (sector pairs with bboxes >2048u apart
  rejected = 178,052/241,081 pairs, 74%; nearer pairs stay visible so
  ambush/sound behaviour is never over-pruned).

## Measured limits [verified, cluster-a-stats.json]

| Lump | Count | % of 32768 ceiling |
|---|---:|---:|
| Sectors | 491 (465 id + 26 connective) | 1.5% |
| Linedefs | 2,626 | 8.0% |
| Sidedefs | 3,435 | 10.5% |
| Vertexes | 2,498 | 7.6% |
| Segs | 3,922 | 12.0% |
| Subsectors / Nodes | 1,062 / 1,061 | — |
| Things | 785 | — |
| BLOCKMAP | 122×37 cells, 18,806 words, max offset 18,802 | 57% of 32768-word offset ceiling |
| REJECT | 30,136 B | — |

BLOCKMAP offset words are the tightest budget (57% for 3 maps) — perimeter
corridors inflate bbox area; folded layout + tighter channels reclaim it.
Extrapolation: a 6-map Operation at this density ≈ 5,300 linedefs (16%),
BLOCKMAP is the constraint to engineer, not linedefs.

## Engine proof

- `tools-wad` inspect: PWAD parses, map E1M1, all 10 map lumps present.
- Render start (E1M1 start, facing north): renders, frame sha256 recorded
  in vault log. Render vista: aperture + E1M3 facade + sky visible.
- Walk E1M1 start → seam → E1M2 start: A* route exists (300 cells,
  9,600u, 7 door crossings) over the merged geometry — route proof
  [verified]. Full bot walk from E1M1 start sticks in E1M1 interior
  (goto controller vs solid things/W1 door face — human walks around;
  replay hash matched every run). **Seam transit itself engine-proven**
  with a labelled proof variant (player start moved to E1M1 exit room,
  vault-only): exit room → corridor → blast door opens
  (`DoorMoving sector=468`) → south channel → E1M2 start area
  (7807,982), tic 626, health 92, replay hash match [verified,
  walk-seam.log]. Bug found+fixed en route: blast-door faces must orient
  front sector = corridor or engine front-side use rule rejects the door;
  original linedef direction now preserved for all use/push specials.
- Engine gap found: W1 door-face triggers (special 38/109, E1M1 east door)
  never fire because player centre is blocked 16u before crossing the
  trigger line — pre-existing engine behaviour, not stitch-caused; route
  goes north around it. Needs engine bump-trigger fix before campaign.

## All-awake mitigation

Physical cluster = every monster in 3 maps in one playsim. Mitigations in
prototype: sound-block flags on every seam opening + vista, conservative
REJECT (74% pairs rejected), ambush flags preserved. Production design:
director dormant zones (monsters beyond seam + REJECT distance sleep until
checkpoint crossing), alive caps per Operation segment, checkpoint
snapshots at blast doors (corpse-drop segment timer already designed
around segments). Thing count 785 total, hard monsters E1M1 29 + E1M2 79 +
E1M3 131 = 239 — trivial for playsim; wake discipline is a design problem,
not a perf problem, at Operation scale.

## Failure modes / honest limits

1. **Connector overlap:** connective rects overlap seam rooms by a strip;
   overlap floor becomes corridor floor (steps ≤24 verified). Production:
   shrink overlaps to wall strip + match room floor/ceiling in overlap.
2. **Unintended openings:** perimeter channels offset 128u from bboxes so
   they touch maps only at connectors; connector rects crossing map
   interior (E1M2 exit connector through exit yard) open into that yard —
   acceptable there, must be audited per seam in production.
3. **Keys carry** across physical seams (no reset): E1M2 red key could
   open later red doors early in other clusters. Director/checkpoint layer
   must own key policy; geometry cannot.
4. **Automap/secret leakage:** whole cluster on automap once explored;
   secret sectors of later missions visible if computer map picked up
   early. Needs automap masking per segment (engine work).
5. **Music:** one lump per map; ID24 music lines at thresholds required.
6. **Save/demo:** one map = one save; Operation checkpoint snapshots are
   engine state, not map exits. D5 strict corpus unaffected (VANILLA_STRICT
   never loads stitched clusters).
7. **Vista shortcut risk:** window impassable-flagged; monsters can see/
   shoot through aperture (block-monsters flag stops crossing, not fire).
   Acceptable — it's a window, that's the point — but director must not
   spawn snipers behind it unfairly.
8. **Bot walk proof** is controller-limited (above); human playtest on
   BLU/Moto with baked cluster is the real acceptance.

## Next

Folded layout for Op1 full 6 maps (cluster A + B E1M4+E1M5, secret virtual),
ID24 music lines at blast doors, automap segment masking, dormant-zone
director wiring, W1 bump-trigger engine fix, human playtest.
