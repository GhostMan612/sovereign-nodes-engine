# Byte-exact transfer vs re-authored connective tissue — E1–E4

Law: byte-exact material moves **only on Glenn's laptop/private bake path**,
never into git, never into a public APK, never through this folder.
This table names categories and lump names/statistics only.

## A. Byte-exact at bake (payload from DOOM.WAD v1.9ud, hash-verified)

| Category | Scope | Notes |
|---|---|---|
| Map lumps | 36 maps × THINGS/LINEDEFS/SIDEDEFS/VERTEXES/SEGS/SSECTORS/NODES/SECTORS/REJECT/BLOCKMAP | Census-verified present all 36; totals 5,616 sectors / 32,114 linedefs. Any seam stitch voids byte-exact for that map → category C rebuild |
| Textures/flats/patches/sprites | Full IWAD set incl. SKY1–SKY4, F_SKY1, STBAR, STARMS, STTNUM*, STF* face set | Names verified in directory; TEXTURE1/2 membership checked at bake (V-04) |
| Palette/colormap | PLAYPAL/COLORMAP class lumps | No wadtranslation in GAMECONF draft — palette untouched |
| Music | D_E1M1–D_E3M9 + D_INTER/INTRO/INTROA/VICTOR/BUNNY; E4 maps reference D_E1M1–D_E1M9 | No D_E4M* exists [verified]; format sniffed per lump at bake, never assumed |
| SFX | 122 DS* entries [census] | DP*/GENMIDI/DMXGUS catalogued, engine may ignore PC-speaker set |
| Art screens | TITLEPIC, CREDIT, HELP1, INTERPIC, WIMAP0–2, VICTORY2, ENDPIC, END0–END6 | DEMOLOOP references TITLEPIC/CREDIT by name only |
| Demos | DEMO1–DEMO4 | Playback forces VANILLA_STRICT playsim; map each demo records = bake check, not asserted here |
| ENDOOM | 4,000 B lump by name/size | Cosmetic; bake may keep or drop, Glenn call |

## B. Re-authored connective tissue (original, this folder / engine)

| Item | Where | Notes |
|---|---|---|
| UMAPINFO (both profiles) | `UMAPINFO.*.txt` | Names/music/sky references + original intermission text; no copied story text |
| GAMECONF / SBARDEF / SKYDEFS / DEMOLOOP | `*.json` drafts | JSON-lump root shape per spec; SBARDEF coordinates are re-authored approximations, verify vs reference bar at bake |
| Seam chambers / annexes | Original geometry, laptop/engine | Only place ID24 things/specials may appear; E1 physical candidates 81–87, secret/chapter virtual |
| Director anchors/pools/budgets | Engine data | E1–E4 Doom-I roster; HP curve anchor E1 54,250 → E4 136,040 hard HP [census] |
| Operation registry | Engine data from master plan | Op1–Op5 + Op6 half from this WAD; toll/corpse-drop rules engine-side |
| Chapter/secret cards | UMAPINFO intertext | Original Team F text |
| HUD overlay layout | SBARDEF bar 2 | Original layout; classic bar 1 approximates vanilla positions |

## C. Rebuilt, not byte-exact (only where stitching is adopted)

NODES/SEGS/SSECTORS/BLOCKMAP/REJECT for any physically stitched pair,
plus tag-collision remapping. Rebuild happens on the bake path with
pre/post hashes recorded; a stitched map is a new artifact and its replay
hash baseline is re-cut, never compared against vanilla. Default E1–E4
transfer stitches nothing — virtual seams keep all 36 maps in category A.

## D. Explicitly not transferred

- No official geometry/layout/asset/music into git or this folder — ever.
- No ID24 thing/special inserted into a transferred map.
- No reset-exit inventory wipes in Operation flow.
- No external PWAD list in GAMECONF (pwads null) — baked-in means baked-in.
- id24res.wad assumed present at runtime: **no**. Bake it or replace it.
