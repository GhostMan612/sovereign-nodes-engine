# Source Log

| Module / behavior | Source (documentation only) |
|---|---|
| WAD header/directory layout, lump naming, namespace markers | Unofficial Doom Specs; DoomWiki "WAD" format article (prose/tables) |
| PWAD override (later lump wins) | DoomWiki WAD article, load-order description |
| Map marker names E1M1/MAP01, map lump names (THINGS, LINEDEFS, ...) | Unofficial Doom Specs map format section |
| Game-mode lump heuristics | Documented IWAD lump sets; heuristic, labeled assumed in code |
| Monster editor numbers / hit points (seed subset) | DoomWiki monster articles (gameplay tables) |
| ID24 roster editor numbers 3007-3012, HP, roles | DoomWiki ID24 + Legacy of Rust articles; ID24 spec docs are CC0 |
| Campaign order, Master Levels placement, modes, director | Glenn's locked design decisions, 13-14 Dec 2026 (spec Amendments 4-5) |
| Sovereign roster | Sovereign Nodes canon + Glenn decisions, 14 Dec 2026 |

| Map lump record layouts (THINGS/LINEDEFS/SIDEDEFS/VERTEXES/SEGS/SSECTORS/NODES/SECTORS/REJECT/BLOCKMAP), 0xFFFF no-sidedef, subsector flag 0x8000 | Unofficial Doom Specs map format; DoomWiki map lump articles |
| PLAYPAL/COLORMAP layout, PNAMES/TEXTURE1/2 composite textures, 64x64 flats, picture column-post format, sprite naming/rotation/mirroring | Unofficial Doom Specs graphics sections; DoomWiki texture/flat/sprite articles |
| Texture/flat interchange on any surface; sky ceiling semantics | ID24 spec documents (CC0); F_SKY1 documented flat semantics |
| Linedef pegging flags (upper/lower unpegged 0x0008/0x0010), sidedef offsets | Unofficial Doom Specs linedef section |
| Eye height 41 units, thing editor numbers -> sprite prefixes (subset) | DoomWiki gameplay/sprite tables |
| BSP front-to-back rendering, visplanes, drawsegs, solid-segment clipping | Documented renderer architecture (DoomWiki BSP/visplane articles, prose); implementation original |
| Light diminishing | COLORMAP ramp documented; exact index formula is our approximation, labeled in code |
| Fixed-point/trig tables | Generated from kotlin.math formulas at init; no copied tables |

| Ticcmd fields/ranges (walk 25/run 50, strafe 24/40), 35 tics/sec | DoomWiki demo format + gameplay articles |
| Player radius 16, height 56, view height 41, step height 24 | DoomWiki player/gameplay tables |
| Terminal speeds ~8.3 walk / ~16.7 run units/tic | DoomWiki movement article; thrust/friction tuned to match, labeled approximation in code |
| Linedef flags (impassable 0x0001, block-monsters 0x0002, two-sided 0x0004) | Unofficial Doom Specs linedef section |
| Linedef special numbers 1-137, triggers W/S/D/G, once/repeatable, described effects | DoomWiki linedef type tables (prose) |
| Door wait ~150 tics, lift wait ~105 tics, mover speeds | Documented approximations in code; exact constants are D5 territory |
| Sector special types (blink/flicker/oscillate/damage percents) | DoomWiki sector type tables |
| Animated flat/texture sequences, ~8 tics/frame | DoomWiki animation tables (subset) |
| BLOCKMAP cell format (128-unit cells, offset table, 0xFFFF terminator, dummy 0) | Unofficial Doom Specs BLOCKMAP section |
| Teleport destination thing type 14, player start type 1, skill flag bits | Unofficial Doom Specs THINGS section |
| Closed-door face on upper texture | Observed from Freedoom sidedef data + documented door construction |
| RNG, tic-stream format, goto controller | Original to this engine |

No GPL Doom source was consulted for any M0, M1, or M2 code.
