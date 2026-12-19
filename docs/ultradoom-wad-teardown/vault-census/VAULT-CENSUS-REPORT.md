# Vault Census — 16 Dec 2026

All files pulled from private Drive wad-vault (shared=false) into
`~/workspace/wad-vault-local/` (dir 700, files 600). Local MD5s match Drive
md5Checksum for every file. No payloads in this directory; aggregate census,
names, sizes, hashes only. No git push (race avoidance).

## Coverage: 171/196 maps verified

| Chapter | Maps | Source |
|---|---:|---|
| E1–E4 Ultimate | 36 | DOOM.WAD (v1.9ud exact, prior) |
| SIGIL (E5) | 0/9 | **missing — Glenn has v1.21, not yet uploaded** |
| SIGIL II (E6) | 9 | SIGIL_II_V1_0.WAD |
| Doom II | 32 | DOOM2.WAD |
| No Rest for the Living | 9 | NERVE.WAD |
| Plutonia | 32 | PLUTONIA.WAD |
| TNT | 32 | TNT.WAD |
| Legacy of Rust | 0/16 | **missing — ID1 set not uploaded** |
| Master Levels | 21 | MASTERLEVELS.WAD combined |
| **Total** | **171/196** | pending 25 = SIGIL 9 + Legacy 16 |

Bonus outside 196: BETRAY.WAD (1 map, Xbox bonus, E3M1 slot in PC form —
here MAP01), TNT31.WAD (1 map, TNT MAP31 fix duplicate — do not double-count;
TNT.WAD MAP31 already contains yellow key, see traps).

## Census totals (hard skill, placed only)

- SIGIL II: 9 maps, 62 secrets, 1,113 monsters / 215,720 HP
- Doom II: 32 maps, 141 secrets, 3,738 / 526,950 HP
- NERVE: 9 maps, 70 secrets, 1,271 / 240,810 HP
- Plutonia: 32 maps, 85 secrets, 3,059 / 804,260 HP (densest HP/map)
- TNT: 32 maps, 126 secrets, 4,881 / 636,680 HP
- Master Levels: 21 maps, 62 secrets, 2,525 / 539,650 HP
- BETRAY: 96 / 12,890 HP · TNT31: 165 / 33,150 HP

Per-map: census-*.csv/json. Filled skeleton: OFFICIAL-196-FILLED.csv
(171 filled, 25 pending-inventory). Master combined slot order assumed
PSN alphabetical (Attack MAP01 … Bad Dream MAP21) per DoomWiki progression
table — labeled assumed, dedupe: combined file counted once, 21 maps.

## Version traps found

- **PLUTONIA.WAD = American PSN variant** [verified]: 17,417,800 B, MD5
  b77ca6a8… matches DoomWiki PSN entry; stimpack/medikit/berserk sprites
  pill instead of red cross. Maps canonical; sprite swap only.
- **DOOM2.WAD not BFG** [verified markers]: TITLEPIC present, no DMENUPIC;
  14,599,800 B ≠ v1.9 14,604,584 B — consistent with PSN/Doom Classic
  Complete pill-sprite variant [assumed, MD5 not in searched sources].
  Wolfenstein secret maps present; check SS thing census before bake.
- **TNT.WAD** 18,222,568 B ≠ original 18,195,736 B; MAP31 yellow key
  present + DM starts present — fixed/anthology-or-PSN lineage [assumed];
  TNT31.WAD therefore redundant fix, keep as provenance only.
- **NERVE.WAD / MASTERLEVELS.WAD** PWADs, no music/SFX lumps (rely on
  DOOM2.WAD audio), CWILV name graphics present, Doom II level-name
  listing trap in PSN Master form. Master 252 lumps, 21 maps.
- **SIGIL_II_V1_0.WAD** PWAD E6M1–E6M9, MAPINFO+UMAPINFO+DEHACKED present,
  11 music lumps D_E6M*, no SFX. v1.0 per filename; later fixes exist —
  Glenn call whether bake v1.0 as-is.
- **BETRAY.WAD** PWAD MAP01 only, no audio; bonus, not campaign 196.

## Seam atlas rescore

SEAM-ATLAS-RESCORED.csv: 139/195 boundaries partially-verified (limits from
combined linedefs, mechanics from exit lines, audio same-source), geometry/
vertical/visual still assumed. Physical candidates rise under verified
limits (index ceilings were over-penalized, same finding as E1 rescore);
treat verdict flips as provisional until geometry leg measures exit/start.
16 pending (SIGIL/Legacy boundaries), 47 pending-inventory evidence rows
incl. Master entrances.

## Audio

audio-catalog-vault.csv: 604 lumps names/sizes only (DOOM 45M/122S,
DOOM2/TNT/PLUTONIA 35M/107S each, SIGIL II 11M, NERVE/MASTER/BETRAY/TNT31
none). PSX: psx-pk3-catalog.csv — psxtcmus.pk3 39 entries (37 OGG Hodges
tracks D_PSX01… + club/credits/intermission + 1 WAV), psxload.pk3 1 entry
GAMEINFO.TXT. Names/sizes only, no extraction. Hodges deck material
confirmed present for dynamic-music bake.

## Bake manifest

bake-manifest-vault.json: all 11 vault files size/MD5/SHA-256, coverage
171/196, missing SIGIL v1.21 + Legacy ID1 set.
