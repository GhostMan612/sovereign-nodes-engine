# Operation 1 “Phobos Incursion” — Verified Census (DOOM.WAD Ultimate v1.9ud)

16 Dec 2026. Glenn uploaded `DOOM.WAD` to private Drive `wad-vault`; pulled to
`~/workspace/wad-vault-local/DOOM.WAD` (dir 700, file 600 — never git/shared).
**Verified:** 12,408,292 B · MD5 `c4fe9fd920207691a9f493668e0a2083` (matches
Ultimate Doom v1.9ud) · SHA-256
`6fdf361847b46228cfebd9f3af09cd844282ac75f3edbb61ca4cb27103ce2e7f` ·
IWAD, 2,306 lumps, **36 maps E1–E4**. Census: `census/census.py`
(aggregate counts only — no coordinates/geometry/payloads emitted).
Full data: `census/census-doom.csv/.json`; official skeleton rows for
DOOM.WAD filled (864 cells; 3840
pending remain for SIGIL→Legacy+Master).

## All 36 maps (verified totals)

| Scope | Sectors | Linedefs | Secrets | Monsters hard | Monster HP hard | Health placed |
|---|---:|---:|---:|---:|---:|---:|
| E1 (9) | 1,388 | 7,496 | 39 | 926 | 54,250 | 4,285 |
| E2 (9) | 1,461 | 8,690 | 52 | 744 | 98,570 | 3,660 |
| E3 (9) | 1,132 | 6,584 | 33 | 697 | 108,340 | 4,527 |
| E4 (9) | 1,635 | 9,344 | 41 | 878 | 136,040 | 3,633 |
| **Total (36)** | **5,616** | **32,114** | **165** | **3,245** | **397,200** | **16,105** |

HP escalation E1→E4 is 2.5× at near-constant monster count — director
budget curve anchor [verified]. Placed economy only (excludes drops,
weapon-pickup contents, skill 1/5 doubling).

## Op1 Phobos Incursion — E1M1→E1M2→E1M3→(E1M9 secret)→E1M4→E1M5

| Map | Sectors | Linedefs | Things | Secrets | Keys | Exits N/S | Monsters E/M/H | Monster HP E/M/H | Weapons placed | Health placed | Armor pickups |
|---|---:|---:|---:|---:|---|---:|---|---|---|---:|---:|
| E1M1 Hangar | 88 | 486 | 143 | 3 | — | 1/0 | 4/6/29 | 160/200/900 | shotgun=1 | 98 | 27 |
| E1M2 Nuclear Plant | 200 | 1033 | 262 | 6 | red_card=1 | 1/0 | 20/41/79 | 520/1140/2380 | chaingun=1;chainsaw=1;shotgun=1 | 456 | 24 |
| E1M3 Toxin Refinery | 177 | 1026 | 380 | 7 | blue_card=1;yellow_card=1 | 1/1 | 34/74/131 | 1450/3090/6140 | chaingun=1;chainsaw=1;rocket_launcher=1;shotgun=2 | 763 | 48 |
| E1M9 Military Base (secret) | 147 | 653 | 237 | 2 | blue_card=1;red_card=1;yellow_card=1 | 1/0 | 33/72/103 | 2050/4930/7720 | chaingun=1;chainsaw=1;rocket_launcher=1;shotgun=1 | 226 | 28 |
| E1M4 Command Control | 139 | 830 | 254 | 3 | blue_card=1;yellow_card=1 | 1/0 | 21/54/85 | 940/2360/4730 | chaingun=1;rocket_launcher=1;shotgun=1 | 345 | 16 |
| E1M5 Phobos Lab | 143 | 825 | 293 | 9 | blue_card=1;yellow_card=1 | 1/0 | 24/91/131 | 1020/4790/7700 | chaingun=1;chainsaw=1;rocket_launcher=1;shotgun=3 | 576 | 18 |

| Map | Bullets | Shells | Rockets | Cells | Barrels | Powerups |
|---|---:|---:|---:|---:|---:|---|
| E1M1 | 70 | 68 | 0 | 0 | 6 | — |
| E1M2 | 720 | 112 | 0 | 0 | 24 | backpack=2 |
| E1M3 | 350 | 168 | 15 | 0 | 28 | backpack=1;blur_artifact=1 |
| E1M9 | 340 | 44 | 10 | 0 | 20 | backpack=1 |
| E1M4 | 310 | 48 | 11 | 0 | 32 | backpack=1;radsuit=2 |
| E1M5 | 120 | 108 | 8 | 0 | 28 | backpack=1;blur_artifact=1;computer_map=1;light_visor=1;radsuit=1 |

**Op1 totals [verified]:** 894 sectors · 4,853 linedefs ·
6,324 sidedefs · 1,569 things · **30 secrets** ·
monsters 136/338/558 (E/M/H),
HP 6,140/16,510/29,570 ·
health placed 2,464 · armor pickups 161
(incl. bonuses) · ammo bullets 1,910 / shells
548 / rockets 44 / cells 0 ·
barrels 138 · keys 10 · weapons placed 22.
Hard HP per placed health point: 12.0
(E1M1 alone 9.2 — opener is the tightest, secret/armor economy carries it).
Arsenal arc inside Op1 [verified placements]: shotgun E1M1 → chaingun+
chainsaw E1M2 → rocket launcher E1M3; no plasma/BFG/cells — carry+toll
between Ops has nothing heavy to toll yet, director waves stay
hitscan/demon-era. E1M9 is the HP spike (7720 hard HP,
thinnest health 226) — secret branch as
risk/reward works as locked; corpse-drop timer must cover E1M9 re-entry.

## Seam re-score with verified data (B001–B009)

Method: geometry = linedef size-class ratio [verified counts]; mechanics =
destination key load / secret-exit lines [verified]; audio = music lump
changes every map [verified names]; limits = combined linedefs/sidedefs vs
65,535 ceilings [verified]. Vertical + visual subscores remain **assumed**
(census emits no heights/textures) — evidence is partially-verified, not full.
Full table: `op1/SEAM-RESCORE-E1.csv`.

| Boundary | Assumed | Verified re-score | Δ | Verdict | Seam | Combined linedefs/sidedefs |
|---|---:|---:|---:|---|---|---:|
| B001 E1M1 Hangar → E1M2 Nuclear Plant | 80 | 83 | +3 | **physical** | blast-door | 1519/1989 |
| B002 E1M2 Nuclear Plant → E1M3 Toxin Refinery | 80 | 87 | +7 | **physical** | blast-door | 2059/2649 |
| B003 E1M3 Toxin Refinery → E1M9 Military Base | 70 | 77 | +7 | **virtual** | drop-shaft | 1679/2228 |
| B004 E1M9 Military Base → E1M4 Command Control | 53 | 70 | +17 | **virtual** | elevator | 1483/1956 |
| B005 E1M4 Command Control → E1M5 Phobos Lab | 80 | 87 | +7 | **physical** | blast-door | 1655/2107 |
| B006 E1M5 Phobos Lab → E1M6 Central Processing | 80 | 82 | +2 | **physical** | blast-door | 2177/2780 |
| B007 E1M6 Central Processing → E1M7 Computer Station | 80 | 83 | +3 | **physical** | blast-door | 2310/2950 |
| B008 E1M7 Computer Station → E1M8 Phobos Anomaly | 80 | 81 | +1 | **physical** | blast-door | 1291/1734 |
| B009 E1M8 Phobos Anomaly → E2M1 Deimos Anomaly | 67 | 79 | +12 | **virtual** | intermission | 748/1061 |

**Verdicts unchanged, confidence up.** Every non-secret E1 boundary stays
**physical** (81–87, all +1…+7 over assumed — limits were over-penalized:
even all 6 Op1 maps combined are 4,853 linedefs / 6,324
sidedefs, ~8–10% of ceilings; whole E1 is 7,496 linedefs). Real physical-
stitch constraints are tag collisions, BSP/BLOCKMAP rebuild, and
all-monsters-awake — not index ceilings. Secret boundaries B003/B004 and
chapter break B009 stay **virtual by hard-fail** despite scores 70–79:
hidden/optional/returnable and world-break rules outrank score, as designed.
B004's +17 is the atlas's worst estimate (secret map is full-size, not a
closet) — recalibrate secret-map geometry priors for later episodes.

## Audio catalog (names/sizes only, no payload extracted)

`audio/audio-lumps-doom.csv`: 45 music entries
(853,307 B), 122 SFX `DS*`
(1,222,616 B), 124 other `DP*`+GENMIDI+
DMXGUS* (24,419 B), of 2,306 lumps.
Unique music names 32: `D_E1M1–E1M9`, `D_E2M1–E2M9`, `D_E3M1–E3M9`,
`D_INTER/INTRO/INTROA/VICTOR/BUNNY`. **No `D_E4M*` lumps exist** — E4 reuses
the E1 set via duplicate directory entries (identical sizes, verified);
bake manifest must map E4M1–E4M9 → `D_E1M1–E1M9` explicitly, and the
dynamic deck gets E1 tracks under E4 unless Hodges deck covers it.
Per-episode unique music bytes: E1 200,229 · E2 170,825 · E3 186,144.

## Bake manifest entry

`op1/bake-manifest-doom.json` — file, size, MD5/SHA-256, 36 maps, audio
counts, Operations covered: **Op1–Op5 complete, Op6 first half (E4M7–E4M8)**.
Next WAD needed: **SIGIL.WAD** (Op6 second half). Op2 (E1M6–E1M8+E2M1–E2M4)
needs **no new WAD** — same DOOM.WAD [verified].
