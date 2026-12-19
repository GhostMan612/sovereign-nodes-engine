# Vault Census Final — 196/196

16 Dec 2026. SIGIL + Legacy of Rust pulled from private Drive wad-vault
(all `shared=false`) to `~/workspace/wad-vault-local/` (dir 700, files 600).
No payload in docs/git, no push this run.

## Verification [verified]

| File | Size | MD5 | SHA-256 |
|---|---:|---|---|
| SIGIL_v1_21.wad | 4,640,210 | `743d6323cb2b9be24c258ff0fc350883` (exact v1.21) | `8aabb1fb729f8a9a4ed9316d8f42dd57ebe2dfdc70fc1416e66a6cd43eb61de9` |
| id1.wad | 34,793,603 | `681bcea18c1286e8b9986c335034bdd1` | `369e0ef508b359a0b72dc9dfc33627f914b8684d474b1f405169a7baa522fb64` |
| id1-res.wad | 18,263,585 | `b6b2370ae8733aaf1377b0ef12351572` | `04f55904a595359ed888d1adf38962a4dc2e6ba95b2eebf240516218a04be78b` |
| id1-weap.wad | 123,775 | `b50da800b17db51fa06b5191becad82d` | `27ff50234101e4de3c2b2384858e8db5d652d93e695698d61c115e1e4691bca6` |

Local MD5 = Drive md5Checksum for all four. (First bulk pull was
SIGTERM-killed mid-id1-res; re-pulled individually, sizes/hashes exact.)

## Census [verified]

- **SIGIL E5**: 9 maps, vanilla-format (udmf_textmap=0 all), 27,759 linedefs,
  37 secrets, hard 820 monsters / 149,200 HP. Music D_E5M1–9 + D_INTER/D_INTRO,
  no SFX lumps (DOOM.WAD audio dependency). UMAPINFO+MAPINFO present.
- **Legacy of Rust**: id1.wad 17 maps = MAP01–16 campaign + MAP99 test
  (bonus, not in 196). Vanilla-format binary maps, **no TEXTMAP/UDMF**
  (udmf_textmap=0 all 17) — census.py parsed fully. 16 campaign maps:
  113,626 linedefs (MAP13 alone 32,785 — stitch-budget outlier), 73 secrets,
  hard **3,388 monsters / 820,760 HP** — densest chapter, passes Plutonia.
- **Census correction caught**: census.py knew ID24 monsters only at
  36864+; this build places them at editor numbers **3007–3014**
  (DEHACKED Thing 151–158: Ghoul/Banshee/Mindweaver/Shocktrooper/Vassago/
  Tyrant/Tyrant Boss1/2), weapons at 73/77, fuel at 68/69. Raw census
  undercounted Legacy hard by **981 monsters / 375,900 HP**.
  `census-id1-corrected.csv` is the corrected table; raw kept beside it.
  Engine implication: ID24 thing-number mapping must accept 3007–3014
  editor numbers for this content, not only 36864–36917.

## Legacy dependency verdict [verified]

**id1.wad is self-contained for campaign bake.** It carries maps, 19 music
lumps, 38 SFX, sprites (479, incl. GHUL/VASS/CYBR2/CSPI prefixes),
flats (273), patches (1,389), TEXTURE1/2+PNAMES, GAMECONF
(iwad=doom2.wad, executable=id24), UMAPINFO, SBARDEF, SKYDEFS, DEHACKED.

- id1-res.wad: 2,204 unique lump names, **zero not in id1.wad**;
  2,199 byte-identical in id1.wad; 5 differ (CREDITS/DECOHACK/DEHACKED/
  WADINFO/__VER__ — resource-only subsets).
- id1-weap.wad: 6 lumps, zero not in id1.wad; DEHACKED/DECOHACK/STBAR
  byte-identical to id1.wad's.
- Therefore **id24res / id1-mus / id1-tex are NOT needed** — their content
  classes (ID24 resources, music, textures) are already inside id1.wad.
  **iddm1** is deathmatch-only, not campaign; not needed for 196.
  Bake load order: DOOM2.WAD (IWAD) + id1.wad only for Legacy.

## Skeleton / seams / audio / manifest

- `OFFICIAL-196-FINAL.csv`: **196/196 rows filled, 0 pending cells.**
- `SEAM-ATLAS-FINAL.csv`: all **195 boundaries partially-verified**
  (limits/mechanics/audio measured; geometry/vertical/visual assumed),
  verdicts physical 145 / virtual 50 (hard-fail secret/chapter rows stay
  virtual/intermission regardless of score).
- `audio-catalog-final.csv`: 710 lumps names/sizes only across vault WADs
  (SIGIL +11 music, id1 +19 music/+38 SFX, id1-res duplicate 38 SFX).
- `bake-manifest-final.json`: 15 vault files size/MD5/SHA-256,
  coverage 196/196, missing [], dependency verdict + overlap proof embedded.
- `lump-inventory-final.csv`: lump names/counts for the 4 new files.

Regenerator: `make_final.py` (needs census-sigil/id1 outputs + vault-census
inputs). Forbidden scan of this dir: 0 .wad/.mus/.mp3/.ogg/.pdf/.png/.wav/.pk3.
