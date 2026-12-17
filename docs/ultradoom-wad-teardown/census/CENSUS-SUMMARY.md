# WAD Census Summary — Freedoom 0.13.0 [verified]

Generated 16 Dec 2026 by `census.py` + `make_summary.py` in this folder. Aggregate numbers only: no coordinates, geometry, textures, or lump contents anywhere in these outputs (Route B clean-room). Freedoom is the free-asset test IWAD set, **not** campaign content — these curves calibrate the tool and give economy baselines; official-map numbers stay `pending-inventory` in `OFFICIAL-196-SKELETON.csv` until Glenn runs the same script on his laptop WADs (README.md).

Inputs [verified]: `freedoom1.wad` 28,795,076 bytes SHA-256 `7323bcc168c5a45ff10749b339960e98314740a734c30d4b9f3337001f9e703d`; `freedoom2.wad` 28,787,748 bytes SHA-256 `a8772e088847032510d97ba2312406a6998f21cbab44d4ff10696faa9c0ecd4b` (both IWAD, from `~/workspace/m12-work/freedoom/freedoom-0.13.0/`).

**Official WAD presence [verified]: none readable on this VM.** Bounded `find ~/workspace -maxdepth 4 -iname '*.wad'` (16 Dec 2026) found only Freedoom copies, Sovereign Nodes test maps, a synthetic test WAD, and UD01 — no DOOM.WAD, DOOM2.WAD, PLUTONIA.WAD, TNT.WAD, SIGIL*.WAD, NERVE.WAD, ID1*.WAD, or Master Level WADs. No official per-map stats are invented anywhere in this lane.

## Freedoom Phase 1 (freedoom1.wad) — 36 maps

| Metric | Total | Per-map avg |
|---|---:|---:|
| sectors | 14,556 | 404.3 |
| linedefs | 88,016 | 2444.9 |
| sidedefs | 128,180 | 3560.6 |
| vertexes | 84,440 | 2345.6 |
| things | 16,083 | 446.8 |
| secrets | 183 | 5.1 |
| keys_total | 74 | 2.1 |
| weapons_total | 181 | 5.0 |
| barrels | 394 | 10.9 |
| exit_normal_lines | 67 | 1.9 |
| exit_secret_lines | 7 | 0.2 |

| Skill (single-player) | Monsters | Monster HP | HP/map |
|---|---:|---:|---:|
| easy | 3,171 | 303,430 | 8429 |
| medium | 4,881 | 444,600 | 12350 |
| hard | 6,355 | 588,150 | 16338 |

Placed economy (all skills, single-player): 13,470 bullets, 5,148 shells, 1,042 rockets, 3,160 cells, 17,418 health points. Hard-skill monster HP per placed health point: 33.8.

- sectors: biggest E4M7 (983), smallest E3M8 (33)
- linedefs: biggest E2M9 (6,274), smallest E2M8 (364)
- things: biggest E4M7 (1,187), smallest E2M8 (70)
- monster_hp_hard: biggest E4M7 (49,260), smallest E2M2 (3,060)
- secrets: biggest E4M3 (11), smallest E3M8 (0)

Hard-skill monster mix: imp 2,211, zombieman 1,379, shotgun_guy 1,292, demon 464, spectre 365, lost_soul 312, cacodemon 224, baron_of_hell 95, cyberdemon 10, spider_mastermind 3.

## Freedoom Phase 2 (freedoom2.wad) — 32 maps

| Metric | Total | Per-map avg |
|---|---:|---:|
| sectors | 10,323 | 322.6 |
| linedefs | 76,040 | 2376.2 |
| sidedefs | 114,185 | 3568.3 |
| vertexes | 75,303 | 2353.2 |
| things | 13,014 | 406.7 |
| secrets | 142 | 4.4 |
| keys_total | 92 | 2.9 |
| weapons_total | 171 | 5.3 |
| barrels | 203 | 6.3 |
| exit_normal_lines | 94 | 2.9 |
| exit_secret_lines | 5 | 0.2 |

| Skill (single-player) | Monsters | Monster HP | HP/map |
|---|---:|---:|---:|
| easy | 2,612 | 357,290 | 11165 |
| medium | 3,549 | 527,860 | 16496 |
| hard | 4,347 | 698,610 | 21832 |

Placed economy (all skills, single-player): 12,350 bullets, 6,192 shells, 1,182 rockets, 7,760 cells, 18,225 health points. Hard-skill monster HP per placed health point: 38.3.

- sectors: biggest MAP12 (863), smallest MAP30 (27)
- linedefs: biggest MAP12 (7,245), smallest MAP30 (307)
- things: biggest MAP11 (933), smallest MAP31 (65)
- monster_hp_hard: biggest MAP11 (51,460), smallest MAP01 (810)
- secrets: biggest MAP11 (12), smallest MAP02 (1)

Hard-skill monster mix: imp 1,144, shotgun_guy 651, zombieman 618, chaingunner 374, demon 308, cacodemon 221, revenant 211, lost_soul 189, spectre 182, hell_knight 154, mancubus 75, baron_of_hell 63, arachnotron 49, arch_vile 46, pain_elemental 35, cyberdemon 14, commander_keen 6, spider_mastermind 5, icon_of_sin_brain 2.

## Freedoom Phase 1 per-episode aggregates

| Episode | Maps | Sectors | Things | Secrets | Monsters (hard) | HP (hard) | Health placed |
|---|---:|---:|---:|---:|---:|---:|---:|
| E1 | 9 | 2,868 | 3,467 | 41 | 1,314 | 82,440 | 3,561 |
| E2 | 9 | 3,934 | 3,112 | 37 | 1,173 | 125,740 | 4,158 |
| E3 | 9 | 2,887 | 3,463 | 30 | 1,028 | 169,320 | 3,862 |
| E4 | 9 | 4,867 | 6,041 | 75 | 2,840 | 210,650 | 5,837 |

## Freedoom Phase 2 act bands (MAP01-11 / 12-20 / 21-30 / 31-32)

| Band | Maps | Sectors | Things | Secrets | Monsters (hard) | HP (hard) | Health placed |
|---|---:|---:|---:|---:|---:|---:|---:|
| MAP01-11 | 11 | 3,075 | 4,111 | 54 | 1,372 | 150,860 | 4,392 |
| MAP12-20 | 9 | 3,467 | 3,716 | 31 | 1,265 | 185,950 | 5,796 |
| MAP21-30 | 10 | 3,549 | 4,837 | 49 | 1,566 | 288,630 | 7,297 |
| MAP31-32 secret | 2 | 232 | 350 | 8 | 144 | 73,170 | 740 |

## Economy curve — monster HP (hard) vs placed health/ammo, per map

Full per-map numbers are in the CSVs; the shape to read: HP/map climbs across episodes/acts while health placed stays flatter, so HP-per-health-point is the difficulty pressure gauge. Extremes of that ratio:

- Phase 1: tightest E3M6 (134.672 HP/health-pt, 18,450 HP vs 137 health), loosest E1M3 (9.683 HP/health-pt).
- Phase 2: tightest MAP31 (498.0 HP/health-pt, 24,900 HP vs 50 health), loosest MAP01 (4.355 HP/health-pt).

## Method and limits

- Parser: WAD header + lump directory; map marker lumps (E\dM\d / MAP\d\d / LEVEL\d\d) followed by THINGS / LINEDEFS / SIDEDEFS / VERTEXES / SECTORS / REJECT / BLOCKMAP. Counts = lump size / vanilla record size (10/14/30/4/26 bytes). Thing coordinates/angles and linedef vertices/tags are never read into output.
- Skills: thing flags 1 easy / 2 medium / 4 hard; multiplayer-only (16) excluded from single-player counts and reported separately; ambush (8) counted on hard.
- Monster HP table: encyclopedia ch02 sections 2.1/2.2/3 [verified there; ID24 Tyrant boss variants assumed = Tyrant]. Keen (72) and Icon brain (88) are in monster totals and also split out via `monsters_combat_*` / `monster_hp_combat_*`. No monster type encountered lacked an HP entry in Freedoom; unknown types would be excluded from HP, never guessed.
- Secrets = sectors with special 9 (ch04 section 11). Boom-generalised sector specials are not decoded.
- Exits: linedef specials 11/52 normal, 51/124 secret. Ch04 section 9 lists 11, 51, 52 only — 124 (W1 secret exit, documented vanilla) is counted and flagged here as the one place this tool goes beyond ch04.
- Keys/health/armor/backpack/barrel thing numbers from ch03 [assumed there]; weapon/ammo thing numbers are standard documented vanilla editor numbers [assumed, ch03 does not list them]; ammo/health amounts from ch03 sections 2-3. Placed economy excludes monster drops (former humans drop clip/shotgun/chaingun, ch02) and weapon-pickup contents, and excludes skill 1/5 ammo doubling — it is placed-pickup economy only.
- UDMF (TEXTMAP) and Hexen-format (BEHAVIOR) maps are detected and flagged (`udmf_textmap`, `behavior_present`) but their things/linedefs are not parsed in this version; Freedoom 0.13.0 maps are vanilla-format (all flags 0 [verified in CSV]).
- REJECT/BLOCKMAP: presence + byte size only.
- Freedoom maps are original free maps shaped like Doom/Doom II slots; their numbers do NOT describe the official maps in the same slots.

