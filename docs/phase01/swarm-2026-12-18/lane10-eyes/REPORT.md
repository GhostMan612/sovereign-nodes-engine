# Lane10 eyes audit — Op1 E1M1-E1M5+E1M9 (18 Dec 2026)
Isolated lane, no main edit. WADs local vault only; aggregate stats only, no payload out.
Tools: tools-wad audit/walk, current main 18e2f4e compiled in-lane (43 sources, COMPILE_OK);
audit outputs identical to prebuilt eyes-build classes; E1M1 walk end-hash identical both builds.
Probe script scripts/probe.txt: skill2, spawn pano 360, fwd70, use, fwd70 (332 tics), --eyes-every 35.

## Headline
OP1.WAD is map-lumps-only PWAD: 71 lumps, 0 defined textures, 0 flats, no palette/sprites.
All 6 maps: 10/10 map lumps hash-identical to official IWAD maps (aggregate hash compare).
Standalone eyes therefore render B/W checker geometry only; true texture audit = official
geometry (identical lumps) and Freedoom1 control (different, larger maps).

## tools-wad audit (6 maps each)
- OP1 standalone: 4853 linedefs, 2 findings: E1M2:134 MISSING_UPPER 24u, E1M4:693 MISSING_UPPER 16u.
  E1M1/E1M3/E1M5/E1M9 clean. FALSE NEGATIVE vs official (below): checker is 64x64 opaque,
  coversOpening() fails for 72u opening.
- Official (aggregate): 4853 linedefs, 3 findings: above 2 MISSING_UPPER + E1M1:458 SEALED_OPENING
  72u opening. Geometry: 148u line, flags30 (block-monsters+2S+unpegged), floor step 152u
  (-48 vs 104) — intentional raised-wall face, audit suspect not bug.
- Freedoom1: 11067 linedefs, 3 findings, all E1M2 SEALED_OPENING lines 1978/1986/2005,
  8-11u long, identical sector heights (-40/60) both sides — trim/post false-positive class.
- No MISSING_MIDDLE / MISSING_LOWER in any of 18 map audits.

## Supplemental aggregate (undefined refs; audit has no such finding kind)
OP1 standalone undef texture refs 6332 total (E1M1 633, E1M2 1341, E1M3 1360, E1M4 1112,
E1M5 1044, E1M9 842; 20-58 distinct/map), undef flat refs 1716. Official + Freedoom: 0/0 all maps.
Per map OP1/official: 1 player start, exit lines 1 (E1M3: 2), keys E1M1 0, E1M2 1, E1M3/E1M4/E1M5 2, E1M9 3;
door lines 9/20/20/12/33/15; passable openings 152/222/234/172/151/202.
MISSING_UPPER suspects are vanilla-inherited (identical lumps), view-dependent HOM risk,
not observed in spawn-area probe frames; not proven visible.

## Walks + contact sheets (all read)
Op1 6/6 walks complete 332 tics, replay match=true all; 74 eyes captures total
(12/map, 13 E1M3/E1M4), end hp 100 except E1M3 80, kills 0 (no fire in probe),
items E1M3/E1M5 2. Sheets: checker silhouettes + automap (player/FOV/monsters/keys/doors)
legible, geometry progression tracks automap; no sprites/palette/textures (PWAD-only).
Freedoom E1M1 control: 12 captures, replay match, fully textured legible frames, sky,
visible monster/item at end, no checker/HOM in sampled frames.
Probe is spawn-area only — NOT full traversal/key/door/exit completion proof per map.

## Gaps / fixes queued (no code changed)
1. CLI single-WAD only: WadParser.merge exists, audit/walk CLI take one file. Op1 pack as
   shipped cannot be eyes-audited merged (IWAD+PWAD) — root cause of checker frames +
   E1M1 sealed false negative. Add multi-file audit/walk args.
2. Audit lacks UNDEFINED_TEXTURE/FLAT kind; 6332+1716 undef refs surface as ~nothing.
   Checker (opaque, 64h) also distorts opacity/height checks.
3. SEALED_OPENING lacks floor-step + line-length context: intentional 152u-step wall and
   8-11u Freedoom trim both flagged. Add step/length to finding or suppress.
4. StuckDetector false positive: STUCK tic156 in every walk (7/7 incl Freedoom) — 70-tic
   window spans wait/turn, fires ~1 tic after movement starts; second false STUCK tic263
   after use-wait (E1M3/E1M4). Require moving throughout window / reset on idle.
5. Contact-sheet caption truncated (take(76), 520px): visible=/nearest cut off in image;
   full data only in state.jsonl. Widen sheet or wrap caption.
6. Production sheet has no depth/segmentation strip (prototype had one).

Files: op1|freedoom|official/audit-current-main.txt, supplemental*.txt,
op1-vs-official-maplumps.txt, op1/walk-E1M*/{walk.log,eyes/contact-sheet.png,eyes/state.jsonl},
freedoom/walk-E1M1/..., scripts/probe.txt, supplemental_audit.py, compare_map_lumps.py
