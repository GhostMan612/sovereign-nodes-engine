# Legacy of Rust (ID24) — asset teardown (aggregate only)

Team E. Sources are the private local copies `id1.wad`, `id1-res.wad`,
`id1-weap.wad` plus `DOOM2.WAD` in `~/workspace/wad-vault-local/`.
Everything below is counts, sizes, dimensions, lump/texture/sprite names
and structural fields — **no payload** (no graphics, audio, map geometry
or lump text) was extracted, copied to docs/git/Drive, or reproduced.
Reproduce with `inspect_legacy_id24.py` (same directory); CSVs sit beside
this file. DOOM2 figures describe this local IWAD copy only.

## 1. The four WADs and how they relate

| WAD | Magic | Bytes | Lumps | Maps | Sprites | Flats | Patches | Music | SFX (DS) |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|
| id1.wad | PWAD | 34,793,603 | 2,450 | 17 | 479 | 273 | 1,389 | 19 | 38 |
| id1-res.wad | PWAD | 18,263,585 | 2,206 | 0 | 479 | 273 | 1,389 | 0 | 38 |
| id1-weap.wad | PWAD | 123,775 | 6 | 0 | 0 | 0 | 0 | 0 | 0 |
| DOOM2.WAD | IWAD | 14,599,800 | 2,919 | 32 | 1,381 | 147 | 470 | 35 | 107 |

- `id1.wad` is the complete episode: MAP01–MAP16 + MAP99 (17 maps), all
  resources, music, fullscreen art and the ID24 definition lumps.
- `id1-res.wad` is a strict subset by name: `id1.wad` has 244 lumps it lacks
  (17 maps × 10 map lumps, 19 music, GAMECONF/GAMEINFO/SBARDEF/SKYDEFS/
  UMAPINFO, TITLEPIC/INTERPIC/CREDIT/HELP/BOSSBACK/STBAR/M_DOOM/M_EPI*,
  XWILV*/XWIMAP*/XWINTER*, 4 DEMOs) and it has **zero** names `id1.wad`
  lacks. Sprite/flat/patch namespaces are byte-identical in count and
  size. Only 5 shared lumps differ in content: CREDITS, DECOHACK, DEHACKED, WADINFO, __VER__ — i.e. its DEHACKED/
  DECOHACK are the monster/decor-only cut (see §4). No maps, no music,
  no SBARDEF/SKYDEFS/UMAPINFO/GAMECONF, no fullscreen art.
- `id1-weap.wad` is only 6 lumps: `__VER__`, `WADINFO`, `CREDITS`,
  `STBAR`, `DEHACKED`, `DECOHACK`. Its DEHACKED/DECOHACK/STBAR are
  content-identical to `id1.wad`'s (CREDITS=diff, DECOHACK=same, DEHACKED=same, STBAR=same, WADINFO=diff, __VER__=diff); the other three are the
  res-sized metadata variants. It carries **no graphics, sounds, maps or
  textures at all** — weapon logic with nothing to draw or play.
- So the split is: res = art/sound/textures + monster logic, weap = full
  logic (monsters *and* weapons — its DEHACKED is the complete one) +
  STBAR. Neither split alone is playable; even res+weap still lacks maps,
  music, SBARDEF, SKYDEFS, UMAPINFO, GAMECONF and fullscreen art.
- All three are PWADs layered on DOOM2: no PLAYPAL/COLORMAP/GENMIDI/
  DMXGUSC/ENDOOM in any of them, so palette, colormap and MIDI instruments
  are inherited from the IWAD. Every graphic is palette-indexed to DOOM2.

## 2. Definition lumps: presence and size (bytes)

| Lump | id1.wad | id1-res.wad | id1-weap.wad | DOOM2.WAD |
|---|---:|---:|---:|---:|
| GAMECONF | 530 | — | — | — |
| SBARDEF | 59,292 | — | — | — |
| SKYDEFS | 1,140 | — | — | — |
| UMAPINFO | 6,828 | — | — | — |
| DEHACKED | 63,088 | 42,611 | 63,088 | — |
| DECOHACK | 39,110 | 29,590 | 39,110 | — |
| GAMEINFO | 88 | — | — | — |
| OPTIONS | 136 | 136 | — | — |
| COMPLVL | 5 | 5 | — | — |
| TEXTURE1 | 24,810 | 24,810 | — | 21,252 |
| TEXTURE2 | 79,400 | 79,400 | — | — |
| PNAMES | 14,340 | 14,340 | — | 3,756 |
| ANIMATED | 1,150 | 1,150 | — | — |
| SWITCHES | 1,720 | 1,720 | — | — |
| PLAYPAL | — | — | — | 10,752 |
| COLORMAP | — | — | — | 8,704 |
| GENMIDI | — | — | — | 11,908 |
| DMXGUSC | — | — | — | 4,876 |
| ENDOOM | — | — | — | 4,000 |
| STBAR | 17,474 | — | 17,474 | 13,128 |
| TITLEPIC | 89,042 | — | — | 68,168 |
| WADINFO | 3,841 | 2,662 | 2,662 | — |
| CREDITS | 4,055 | 1,305 | 1,305 | — |
| __VER__ | 28 | 28 | 28 | — |

- **GAMECONF** (530 B, JSON): `iwad=doom2.wad`, `executable=id24`, `mode=commercial`, title/
  author/description/version fields; `pwadfiles`/`dehfiles`/`options` null.
  An ID24-aware loader reads this to demand DOOM2 + the id24 executable
  profile; a vanilla/MBF21 loader ignores it entirely.
- **SBARDEF** (59,292 B, JSON): 3 status bars (heights 32/200/200; two fullscreen
  renders), 3 number fonts (stems STT/STG/STYS). It references 29 distinct patch
  graphics: only STBAR is in id1; 24 come from DOOM2 (STKEYS0–5, STARMS,
  font digits, ammo/armor icons) and **FTNKA0, STKEYS6, STKEYS7, STKEYS8 are in neither WAD** — the
  engine (KEX/ID24) must synthesize or supply the fuel icon and the three
  extra key icons itself. A Sovereign HUD must do the same or degrade.
- **SKYDEFS** (1,140 B, JSON): see §7. **UMAPINFO** (6,828 B): 17 `map` blocks;
  field counts {'label': 17, 'levelname': 17, 'author': 17, 'skytexture': 17, 'music': 17, 'levelpic': 16, 'exitanim': 16, 'enteranim': 16, 'kex_finishedtaskid': 14, 'bossaction': 6, 'intertext': 4, 'episode': 3, 'next': 3, 'nextsecret': 2, 'kex_intertextlocid': 2, 'kex_episodefinishedactivityid': 2, 'intermusic': 2, 'interbackdrop': 2, 'endpic': 1, 'kex_achievementid': 1, 'endcast': 1, 'kex_nolevelselect': 1}. Note the engine-specific `kex_*` fields and
  `bossaction` (6 blocks, incl. Tyrant boss actors) — a UMAPINFO parser
  must at minimum skip unknown fields, and boss-death actions need the
  DEHACKED actor indices to resolve.
- **DEHACKED/DECOHACK**: full = 63,088/39,110 B (id1 + weap), res cut = 42,611/29,590 B.
  COMPLVL is `mbf21`; GAMEINFO/OPTIONS are small loader hints. There is
  no MAPINFO/ZMAPINFO/DECORATE/SNDINFO/ANIMDEFS — all logic is DEHACKED
  (MBF21 + DEHEXTRA-style extended frames/sprites/sounds), all animation
  is binary ANIMATED/SWITCHES.

## 3. Namespaces vs vanilla DOOM2

| Namespace | id1 count | id1 bytes | DOOM2 count | DOOM2 bytes | Common names | Identical | Only id1 | Only DOOM2 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| sprite | 479 | 1,367,592 | 1,381 | 3,750,270 | 0 | 0 | 479 | 1,381 |
| flat | 273 | 1,118,208 | 147 | 602,112 | 6 | 6 | 267 | 141 |
| patch | 1,389 | 14,890,819 | 470 | 4,202,576 | 2 | 0 | 1,387 | 467 |

- Sprites: **zero lump-name overlap** with DOOM2 — id1 adds a parallel set
  and relies on the IWAD for every vanilla monster/weapon sprite. Four
  prefixes reuse vanilla prefixes with a new frame letter (PLAS/BFUG/
  CELL/CELP frame B pickups, §5).
- Flats: only BLOOD1–3 + NUKAGE1–3 overlap, and those six are
  content-identical to DOOM2's. The other 267 id1 flats are new names;
  maps still use 101 distinct flats that id1 does not supply (inherited
  vanilla flats + F_SKY1), so a standalone set must cover those too.
- Patches: only AGB128_1/TTALL1_2 share names with DOOM2 and neither is
  content-identical. But texture composition still references 467 patches
  that exist only in DOOM2's P namespace (§6) — the patch library is a
  delta over the IWAD, not self-contained.
- Byte weight is inverted vs vanilla: id1 is patch-heavy (14,890,819 B of wall
  patches vs DOOM2's 4,202,576) and sprite-light (1,367,592 B vs 3,750,270), because the
  episode ships a whole new texture set but only the new actors' sprites.

## 4. New actors: editor numbers 3007–3014 (+ decor 3100–3142)

| Editor # | Thing | Label | Sprite | Placed in maps | In res DEHACKED |
|---:|---:|---|---|---:|---|
| 3007 | 151 | Ghoul | GHUL | 373 | yes |
| 3008 | 152 | Banshee | BSHE | 122 | yes |
| 3009 | 153 | Mindweaver | CSPI | 53 | yes |
| 3010 | 154 | Shocktrooper | PPOS | 190 | yes |
| 3011 | 155 | Vassago | VASS | 294 | yes |
| 3012 | 156 | Tyrant | CYB2 | 7 | yes |
| 3013 | 157 | Tyrant (Boss 1 | CYB2 | 1 | yes |
| 3014 | 158 | Tyrant (Boss 2 | CYB2 | 24 | yes |

- Six new monsters, eight editor numbers: Tyrant gets 3012 (regular) plus
  3013/3014 boss variants sharing the CYB2 sprite set and frames; the
  variants differ in DEHACKED thing stats/boss-death wiring, not art.
- Placement counts are all 17 maps combined (THINGS lumps, counts only):
  Ghoul is the workhorse (373), Tyrant is rare (7+1+24).
- Decor/ambient editor numbers run 3100–3142 (42 defined, 3136 skipped):
  corpse/hanging variants, bushes, cave rocks/stalagmites/stalactites,
  office chair/lamp, ceiling lamp, short candelabra, and four ambient
  sound emitters (klaxon, portal open/loop/close, sprite-less). Full list
  with placement counts in `editor_numbers.csv`.
- DEHACKED totals (full): 61 things, 2 weapons, 1 ammo, 465 redefined
  frames (indices 1100–1564), 40 sprite mappings (indices 245–284), 37 sound
  mappings (indices 700–736), 259 CODEPTR assignments (Chase×61, WeaponProjectile×46, PlaySound×23, RadiusDamage×18, Look×13, FaceTarget×12…), string keys GOTBFG9000, GOTCELL, GOTCELLBOX, GOTPLASMA.
  This needs DEHEXTRA-class extended frame/sprite/sound tables on top of
  MBF21 codepointers (WeaponProjectile, MonsterProjectile, SpawnObject,
  RadiusDamage, ConsumeAmmo, BossDeath, …).
- Res cut: 54 things / 302 frames (1100–1401) / 33 sprites / 32 sounds, **no**
  weapons, ammo, fuel or projectile things. Everything weapon-shaped
  (frames ≥1402) exists only in the full DEHACKED (id1/weap).

### Sprite prefixes (all 45)

| Prefix | Role | Lumps | Bytes | Frames | Rot. | W range | H range |
|---|---|---:|---:|---|---|---|---|
| VASS | Vassago (3011) | 80 | 346,147 | ABCDEFGHIJKLMNOPQ | 012345678 | 49–138 | 86–95 |
| PPOS | Shocktrooper (3010) + torso | 73 | 97,944 | ABCDEFGHIJKLMNOPQRSTUVWX | 012345678 | 24–55 | 13–56 |
| CYB2 | Tyrant (3012/3013/3014) | 65 | 347,786 | ABCDEFGHIJKLMNOP | 012345678 | 47–128 | 27–120 |
| GHUL | Ghoul (3007) | 63 | 62,398 | ABCDEFGHIJKLMNOPQRS | 012345 | 40–80 | 16–64 |
| CSPI | Mindweaver (3009) | 49 | 163,701 | ABCDEFGHIJKLMNOP | 012345678 | 88–129 | 19–58 |
| VFLM | Vassago flame | 23 | 34,760 | ABCDEFGHIJKLMNOPQ | 01234 | 18–69 | 19–57 |
| HETC | Calamity Blade charge/sequence frames | 20 | 40,870 | ABCDEFGHIJKLMNOPQRST | 0 | 188–188 | 44–44 |
| IFLM | Incinerator flame projectile | 16 | 22,017 | ABCDEFGHIJKLMNOP | 0 | 12–45 | 12–78 |
| PHED | Shocktrooper head | 10 | 2,880 | ABCDEFGHIJ | 0 | 13–21 | 11–16 |
| HETB | Calamity Blade ripper projectile | 9 | 15,329 | ABCDEFGHI | 0 | 18–69 | 24–104 |
| BSHE | Banshee (3008) | 8 | 28,577 | ABCDEFGH | 0 | 64–103 | 54–86 |
| CHR1 | decor/prop | 5 | 4,878 | A | 15678 | 29–33 | 31–34 |
| HETG | Calamity Blade view (idle/bob) | 5 | 77,515 | ABCDE | 0 | 187–298 | 76–107 |
| ZAPR | unreferenced in DEHACKED/DECOHACK (orphan) | 5 | 2,590 | ABCDE | 0 | 11–19 | 25–73 |
| LAMP | decor/prop | 4 | 2,853 | ABCD | 0 | 23–35 | 31–52 |
| BSH1 | decor/prop | 3 | 2,206 | ABC | 0 | 24–24 | 24–27 |
| BSH2 | decor/prop | 3 | 2,353 | ABC | 0 | 19–19 | 35–58 |
| FLMG | Incinerator view (idle/bob) | 3 | 15,217 | ABC | 0 | 93–97 | 70–72 |
| GBAL | Ghoul projectile | 3 | 712 | ABC | 0 | 9–25 | 9–25 |
| HBB2 | decor/prop | 3 | 5,735 | ABC | 0 | 35–35 | 88–88 |
| HBBQ | decor/prop | 3 | 6,079 | ABC | 0 | 33–33 | 88–88 |
| FLMF | Incinerator view (fire) | 2 | 11,549 | AB | 0 | 93–97 | 89–99 |
| HETF | Calamity Blade view (fire) | 2 | 38,021 | AB | 0 | 228–299 | 113–128 |
| BFUG | Calamity Blade pickup (vanilla BFUG prefix, frame B) | 1 | 1,323 | B | 0 | 64–64 | 17–17 |
| CBR2 | decor/prop | 1 | 461 | A | 0 | 17–17 | 40–40 |
| CELL | Fuel can pickup (vanilla CELL prefix, frame B) | 1 | 326 | B | 0 | 15–15 | 14–14 |
| CELP | Fuel tank pickup (vanilla CELP prefix, frame B) | 1 | 550 | B | 0 | 18–18 | 21–21 |
| GOR6 | decor/prop | 1 | 1,540 | A | 0 | 30–30 | 83–83 |
| GOR7 | decor/prop | 1 | 1,949 | A | 0 | 69–69 | 65–65 |
| GOR8 | decor/prop | 1 | 1,415 | A | 0 | 32–32 | 74–74 |
| GORA | decor/prop | 1 | 2,585 | A | 0 | 40–40 | 106–106 |
| HDB7 | decor/prop | 1 | 1,841 | A | 0 | 85–85 | 88–88 |
| HDB8 | decor/prop | 1 | 1,474 | A | 0 | 85–85 | 54–54 |
| PLAS | Incinerator pickup (vanilla PLAS prefix, frame B) | 1 | 966 | B | 0 | 49–49 | 19–19 |
| POB6 | decor/prop | 1 | 658 | A | 0 | 48–48 | 10–10 |
| POL7 | decor/prop | 1 | 4,278 | A | 0 | 96–96 | 72–72 |
| POLA | decor/prop | 1 | 1,220 | A | 0 | 41–41 | 44–44 |
| STC1 | decor/prop | 1 | 3,021 | A | 0 | 36–36 | 115–115 |
| STC2 | decor/prop | 1 | 1,385 | A | 0 | 24–24 | 70–70 |
| STC3 | decor/prop | 1 | 607 | A | 0 | 18–18 | 38–38 |
| STG1 | decor/prop | 1 | 3,021 | A | 0 | 36–36 | 115–115 |
| STG2 | decor/prop | 1 | 1,385 | A | 0 | 24–24 | 70–70 |
| STG3 | decor/prop | 1 | 607 | A | 0 | 18–18 | 38–38 |
| STMI | decor/prop | 1 | 4,165 | A | 0 | 48–48 | 99–99 |
| TLP6 | decor/prop | 1 | 698 | A | 0 | 23–23 | 33–33 |

- Rotation coverage is uneven: Vassago/Shocktrooper/Mindweaver/Tyrant have
  full 1–8 rotations; Ghoul only 0–5 (mirrored pairs); Banshee is a
  single-rotation billboard (8 frames, rotation 0 only) — an engine must
  not assume 8 rotations exist. Weapon/projectile/decor sprites are
  rotation 0, as usual. ZAPR (5 lumps) is referenced by neither DEHACKED
  nor DECOHACK — dead weight or engine-side use; a clean-room set can
  drop it. STG1–3/STC1–3 are byte-size twins (stalagmite/stalactite
  silhouettes reused).

## 5. Weapons: Incinerator (flamethrower) + Calamity Blade

- **Weapon slot 5 — Incinerator**, the flamethrower. It replaces the plasma
  rifle slot (pickup thing 77 reuses the plasma pickup editor identity,
  sprite PLASB0; DECOHACK aliases it to WP_PLASMA). View sprites FLMG
  (3 lumps, ~93–97×70–72) + FLMF fire (2, up to 97×99); flame projectile
  IFLM (16 frames A–P, 12–45×12–78); carousel icon SMFLAM0/1 (44×18).
- **Weapon slot 6 — Calamity Blade**, DEHACKED label “Heatwave Generator”
  (pickup message ID24_GOTCALAMITYBLADE; thing 73 reuses the BFG pickup
  identity, sprite BFUGB0; aliased WP_BFG). View sprites HETG (5 lumps,
  up to 298×107) + HETF fire (2, up to 299×128 — the largest sprites in
  the WAD) + HETC sequence (20 frames, fixed 188×44); ripper projectile
  HETB (9 frames, up to 69×104) spawned via a sprite-less spawner thing;
  carousel icon SMHEAT0/1 (56×18). Ammo per shot 10.
- **Ammo**: fuel replaces cells (Ammo 2, max 150, 10 per pickup; string
  keys GOTCELL/GOTCELLBOX/GOTPLASMA/GOTBFG9000 are re-pointed). Pickups
  CELLB0 (fuel can, thing 68) and CELPB0 (fuel tank, thing 69) override
  the vanilla cell/cell-pack prefixes at frame B, so vanilla CELLA0/
  CELPA0 art is *not* what these pickups draw.
- Weapon SFX: DSINC* (burn/fire/hit, 6 lumps) and DSHET* (charge/shot/
  explode, 3) — present in id1 *and* res, even though res has no weapon
  logic to trigger them. Conversely weap has the logic and zero SFX.
- HUD: SBARDEF expects a fuel icon FTNKA0 that no WAD supplies (§2), and
  STBAR is a new 426×32 bar (vs DOOM2 320×32) shared by id1 and weap.

## 6. Textures, flats, patches: composition vs vanilla

- Definitions: id1 TEXTURE1 481 + TEXTURE2 1351 = 1832 entries, 1831 distinct
  names (ALLBLACK is defined twice in TEXTURE2, 64×128 and 128×128 —
  last-definition-wins behaviour is load-bearing). DOOM2 has 428, all in
  TEXTURE1. **Every DOOM2 texture name is redefined** in id1 TEXTURE1
  (0 vanilla-only), plus 1403 new names, mostly in TEXTURE2.
- Of the 428 common names, 419 are composition-identical to vanilla (same
  dims, same patch list and offsets). The 9 that differ are the switch
  textures SW1BRN1, SW1STARG, SW1STON2, SW1STONE, SW2BRN1, SW2STARG, SW2STON2, SW2STONE (narrowed 128→64 wide, extra
  patches) and TEKWALL4 (same 128×128, different single patch). So the
  TEXTURE1 lump is essentially vanilla composition re-emitted so the
  PWAD is self-describing, with switch faces reworked.
- Patch-count profile: id1 single-patch 1022/1832 (56%), max 64 patches;
  DOOM2 single-patch 248/428 (58%), max 64. Total patch references 5,657
  across 1792 distinct patches (PNAMES has 1792 entries, all referenced).
- Patch supply: 1325 referenced patches are in id1's PP namespace, 467 exist
  only in DOOM2, 0 in neither. 64 PP patches are not in PNAMES at all
  (door/midtexture variants etc. — reachable only as direct patch
  graphics, e.g. SBARDEF/menu use, or dead). A texture composer must
  resolve patches across PWAD+IWAD namespaces, not PWAD alone.
- Sizes: 10 textures wider than vanilla's 256 cap and 48 taller than 128
  (max 1024×128 GRAYLONG/SKYA2, 512×512 ZZZGATE1–4, 8×512 gate strips,
  256×384 towers). A renderer with a 256×128 texture assumption breaks.
  Dominant sizes remain 64×128 (615), 128×128 (524), 256×128 (236).
- Flats: 273 supplied, every one exactly 4,096 B = raw 64×64 palette indices
  (no picture header). 267 are new names (conveyor, lava/blood variants,
  KC*/KG_* sets, STEP*, DEM*, …). Maps use 231 distinct flats; 130 of those
  come from id1, the rest are inherited vanilla/F_SKY1.
- Map texture use: 948 distinct sidedef textures, all defined in id1;
  714 are new names, 234 vanilla names. ~883 defined textures are never used
  by the 17 maps — a library for mappers, not just episode needs.
- **ANIMATED** (1,150 B): 49 sequences (18 flat, 31 texture), speeds {8: 45, 32: 3, 4: 1} tics,
  including SKYA4→SKYA4Z (the animated sky, §7) and conveyor flats.
  **SWITCHES** (1,720 B): 85 pairs, episode tags {1: 38, 2: 27, 3: 20}. Both are Boom binary
  formats; there is no ANIMDEFS text equivalent.

## 7. Skies

- UMAPINFO `skytexture` across 17 maps: SKYX2×6, SKYX3×4, SKYX4×4, SKYX1×1, SKYZ4×1, SKYX5×1.
- SKYDEFS defines exactly two skies, both **fire skies** (type 1): SKYX4
  and SKYX5, mid=100, no scroll, scale 1×1, 32-entry fire palettes,
  updatetime 0.05715, no foreground texture. `flatmapping` is null, so
  F_SKY1 (inherited flat) maps to the map's skytexture as usual. The
  other four used skies (SKYX1/2/3, SKYZ4) are plain textures with no
  SKYDEFS entry — fire-sky rendering is opt-in per sky name.
- Sky textures defined: 48 SKY* names (SKY1–3 redefined, SKYA1–4 + the
  26-frame SKYA4A–SKYA4Z animation set, SKYE1–4, SKYX1–5, SKYZ1–5,
  SKY4B), all 256×128 single-patch except SKYA2 at 1024×128 composed of
  4 patches — a true wide sky. Full list in `sky_music_sfx.csv`.

## 8. Music and SFX

- Music: 19 lumps, 848,284 B, **all standard MIDI (MThd)** — unlike DOOM2's
  35 MUS-format lumps. Names: D_BILGE, D_BLANK, D_BONK, D_CLOUDY, D_DEJAVU, D_DISGUS, D_DM2INT, D_DM2TTL, D_DRIVER, D_EVIL, D_HELFOR, D_LAUGH, D_REGARD, D_SHORES, D_SKELET, D_TACTIC, D_VESPER, D_WELCOM, D_WIZARD.
  Two pairs are content-identical duplicates (D_DM2INT=D_HELFOR,
  D_DEJAVU=D_EVIL); D_BLANK is a 74-byte silent stub. UMAPINFO assigns
  one track per map (17 assignments); D_OPENIN is referenced but not in
  id1 — inherited from DOOM2. An engine needs a MIDI player (GENMIDI is
  inherited) or a MUS-only player will play silence/wrong tracks.
- SFX: 38 DS lumps, 643,977 B, DMX format, 11025 Hz except one at 12025 Hz;
  no DP (PC-speaker) variants (DOOM2 has 107 DS + 107 DP). DEHACKED
  [SOUNDS] maps 37 of them to indices 700–736; DSGHLDT2 is present but
  unmapped (alternate Ghoul death sound, engine-side or dead). Coverage
  is new-actor/weapon/ambient only (BAN/CSP/GHL/PPO/VAS/TYR/INC/HET/
  GAT/KLAXON/BREAK) — every vanilla sound is inherited from DOOM2.
  Res carries all 38 SFX; weap carries none.

## 9. Hi-res? No — widescreen + oversize classic format

- Graphic magic across sprite/flat/patch namespaces: all 2141 lumps are
  classic/raw format. No PNG/JPEG, no
  TX/HIRES namespace, no scale-factor lumps. Everything is the classic
  Doom picture format (flats raw), palette-indexed to DOOM2's PLAYPAL.
- Fullscreen art is **426×200** (TITLEPIC/INTERPIC/CREDIT/HELP/BOSSBACK/
  XWIMAP0/1, 89,042 B each) vs DOOM2's 320×200 — 16:9-ish widescreen at the
  same vertical resolution, not 2× hi-res. STBAR 426×32 vs 320×32;
  M_DOOM 145×68 vs 125×60. XWILV*/XWIURH* intermission graphics and
  XWINTER0/1 (JSON intermission definitions) complete the wide set.
- Oversize is in world art, not UI: patches up to 512×512 (6 patches wider
  than 256, 66 taller than 128), textures to 1024×512 (§6), sprites to
  299×128 (HETF). A Sovereign renderer needs arbitrary-size picture/texture
  support and widescreen-aware fullscreen/HUD layout, but no hi-res
  asset pipeline.

## 10. What custom Sovereign ID24 content must supply

Two different obligations: (a) *engine* support to run ID24 content at
all, and (b) *original assets* if Sovereign ships its own ID24 episode
instead of loading id1.wad over a user's DOOM2. Nothing below copies
id1 payload; names/counts are the compatibility contract.

### Engine / loader

1. PWAD-over-DOOM2 layering with cross-WAD patch/flat/sprite/sound
   resolution (§3, §6): 467 texture patches, ~101 map flats, all vanilla
   sprites/sounds/music D_OPENIN, PLAYPAL/COLORMAP/GENMIDI inherited.
2. GAMECONF (JSON) gating: iwad/executable/mode checks, or at least
   graceful ignore. COMPLVL `mbf21` honoured.
3. DEHACKED with DEHEXTRA tables: frames to 1564, sprites to 284, sounds to
   736; MBF21 codepointers incl. WeaponProjectile/MonsterProjectile/
   SpawnObject/RadiusDamage/ConsumeAmmo/BossDeath; [SPRITES]/[SOUNDS]/
   [STRINGS]/[CODEPTR] sections; editor numbers 3007–3014 + 3100–3142
   (3136 gap) in map loading *and* any editor/export path.
4. Weapon slots 5/6 redefinition (plasma/BFG replacement), fuel ammo
   replacing cells (max 150), carousel icons SMFLAM/SMHEAT, and HUD
   fuel/key icons FTNKA0/STKEYS6–8 that **no WAD provides** — supply
   originals or a documented fallback.
5. UMAPINFO (17-map form: skytexture/music/levelpic/exitanim/enteranim/
   bossaction/intertext/episode/next/nextsecret; skip `kex_*`), SBARDEF
   JSON (3 bars, 3 font stems, conditionals), SKYDEFS JSON fire skies
   (32-entry palette, per-sky opt-in), ANIMATED + SWITCHES binary lumps.
6. Arbitrary-size textures/patches/sprites (to 1024×512 / 512×512 /
   299×128), duplicate TEXTURE name handling (ALLBLACK), 426×200
   widescreen fullscreen + 426×32 STBAR layout, single-rotation and
   mirrored-rotation sprite sets (Banshee/Ghoul).
7. Standard-MIDI music playback (not MUS-only) + DMX SFX at 11025 Hz
   (tolerate the one 12025 Hz lump); silent-track stub handling.

### Original assets for a Sovereign ID24 episode (clean-room)

1. Actors: 6 monsters (editor 3007–3012, +2 boss variants) with sprite
   sets on the §4 scale — roughly 330 monster/projectile sprite lumps
   (VASS 80, PPOS 73, CYB2 65, GHUL 63, CSPI 49, BSHE 8, plus GBAL/PHED/
   VFLM), full 8-rotation where the design needs it, plus ~25 decor
   sprites for 3100–3142. Original art; do not reuse id1 sprites.
2. Weapons: two slot-5/6 weapons with view/fire/sequence/projectile
   sprites (FLMG/FLMF/IFLM and HETG/HETF/HETC/HETB scale: ~47 lumps),
   pickup overrides at PLASB0/BFUGB0, fuel pickups CELLB0/CELPB0,
   carousel icons, STBAR, and the missing FTNKA0/STKEYS6–8 HUD icons.
3. World art: a TEXTURE1/TEXTURE2 + PNAMES set on the §6 scale if the
   episode wants the ID24 look (1403 new texture names, 267 new flats,
   1387 new patches in id1) — or a smaller original set that still covers
   every name its maps reference, plus ANIMATED/SWITCHES definitions
   for its animated/switch textures and flats.
4. Skies: 256×128 sky textures per episode area (one 1024-wide if
   wanted), SKYDEFS fire-sky entries where used, UMAPINFO skytexture
   per map.
5. Audio: ~19 MIDI tracks (or fewer, reused), ~38 DMX SFX for new
   actors/weapons/ambience, mapped in DEHACKED [SOUNDS] at 700+.
6. Presentation: GAMECONF, SBARDEF, UMAPINFO, 426×200 fullscreen art
   (title/intermission/credit/help/bossback), menu/episode graphics,
   intermission level-name graphics, DEMOs if attract mode is wanted.
7. Split packaging, if mirrored: a res WAD (art/sound/textures +
   monster-only DEHACKED) and a weap WAD (full DEHACKED/DECOHACK +
   STBAR, no art) — with the documented caveat that neither half is
   playable alone and maps/music/definition lumps live only in the
   combined WAD.

## 11. Caveats

- Aggregate only: names, counts, sizes, dimensions and structural fields.
  No payload was extracted or reproduced; identical/different verdicts
  were computed from in-memory hashes that are not emitted.
- Role labels for sprite prefixes are inferred from DEHACKED thing/weapon
  initial frames and DECOHACK aliases; ZAPR's purpose is unverified
  (unreferenced in both). Boss-variant stat differences were not
  enumerated — only their shared art/frames and editor numbers.
- DOOM2 comparison is against this local IWAD copy; other DOOM2 versions
  may differ in lump counts. Map placement/texture/flat usage counts
  cover id1's 17 maps only, all skill levels combined.

CSVs: `wad_summary.csv`, `lump_presence.csv`, `namespace_diff.csv`,
`sprite_prefixes.csv`, `editor_numbers.csv`, `texture_composition.csv`,
`sky_music_sfx.csv`, `weapon_graphics.csv`.
