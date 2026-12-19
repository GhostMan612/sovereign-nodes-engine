# Team F — ID24 Transfer (E1–E4)

2026-12-16. UltraDooM squad, Team F lead. **Drafts only — nothing baked,
nothing pushed, D5/main untouched.** Route B clean-room: original text and
names/statistics only. No WAD, asset, or music payload in this folder.
Personal private build, baked-in, no BYO/import. Director kept.
ID24-native: feature level `id24` for lump parsing in both profiles;
playsim strictness is an orthogonal engine profile (see COMPAT-PROFILES.md).

## Evidence base [verified]

- `~/workspace/ultradoom-wad-teardown/` census/op1/seams/grammar/audio +
  OPERATIONS-MASTER-PLAN (Ops 1–5 complete from DOOM.WAD, Op6 first half).
- DOOM.WAD Ultimate v1.9ud, `~/workspace/wad-vault-local/` (dir 700/file 600):
  12,408,292 B, 2,306 lumps, 36 maps E1–E4; directory names/sizes only were
  read for this lane (SKY1–SKY4, F_SKY1, DEMO1–DEMO4, TITLEPIC, CREDIT,
  STBAR, STARMS, STTNUM0–9/STTMINUS/STTPRCNT, FLOOR7_2 all present by name).
  Census: 5,616 sectors, 32,114 linedefs, 165 secrets, hard 3,245 monsters /
  397,200 HP. No D_E4M* music lumps — E4 reuses D_E1M1–D_E1M9.
- ID24 specs 0.99.2, `~/workspace/doom-research-library/specs/id24-0.99.2/md/`
  + UMAPINFO Rev 3.0. Spec versions inside the pack differ (Mapping Additions
  and DEMOLOOP/Finale headers say 0.99.1) — noted, not smoothed over.

## Deliverables

| File | What |
|---|---|
| `UMAPINFO.extended.txt` | SOVEREIGN_EXTENDED continuous E1→E4 campaign, 36 maps, original chapter/secret intermission text |
| `UMAPINFO.strict.txt` | VANILLA_STRICT episode structure, same names/music/sky, defaults untouched |
| `GAMECONF.json` | JSON lump draft: type `gameconf` 1.0.0, executable `id24`, mode `retail`, iwad name only, pwads/options null |
| `SBARDEF.json` | type `statusbar` 1.0.0: classic bar + fullscreen overlay + blank final bar (demo rule) |
| `SKYDEFS.json` | type `skydefs` 1.0.0: SKY1–SKY4 normal skies, flatmapping null (F_SKY1 stays default) |
| `DEMOLOOP.json` | type `demoloop` 1.0.0: TITLEPIC/CREDIT art + DEMO1–DEMO4, melt wipes |
| `thing-mapping.csv` | All 54 ID24 things, editor 36864–36917, E1–E4 disposition per thing |
| `special-mapping.csv` | All 51 defined ID24 specials 2048–2098, disposition per special |
| `THING-SPECIAL-MAPPING.md` | Range verification + authoring bans |
| `COMPAT-PROFILES.md` | VANILLA_STRICT vs SOVEREIGN_EXTENDED decisions |
| `TRANSFER-TABLE.md` | Byte-exact (laptop bake) vs re-authored connective tissue |
| `VALIDATION-CHECKLIST.md` | Laptop bake gates, fail-closed |
| `generate_drafts.py` / `validate.py` | Regenerator + local checker (stdlib only) |

## Verdicts

1. **E1–E4 transfers clean as data.** All 36 maps, secret exits
   (E1M3/E2M5/E3M6/E4M2) and rejoins (→E1M4/E2M6/E3M7/E4M3) are census-verified;
   the extended graph walks E1M1→E4M8 visiting every map exactly once
   (secrets in-sequence), checked by `validate.py`.
2. **No ID24 thing or special is placed in any transferred E1–E4 map.**
   They are connective-tissue/director vocabulary only. Transferred maps stay
   byte-exact; anything ID24 lives in original seam/annex geometry.
3. **Reset exits (2069–2074) rejected** for Operation flow — they wipe the
   carryover the toll economy is built on.
4. **GAMECONF declares `id24` even for strict play.** Downgrading executable
   to `doom1.9` would put UMAPINFO/SBARDEF/SKYDEFS/DEMOLOOP outside their
   stated minimum featureset (limit-removing+). Strictness lives in the
   engine profile, not the feature level.
5. **id24res.wad is a bake dependency, not a runtime assumption.** No BYO:
   whatever ID24 resources the build uses (SBARDEF slots 8/9, new-thing
   sprites/sounds) must be baked or engine-original equivalents supplied.
   E1–E4 as drafted needs none of them.

## Glenn calls

1. Default profile at first boot: SOVEREIGN_EXTENDED campaign (recommended)
   vs VANILLA_STRICT/Classic.
2. ExM8 continuous flow mechanism if boss-death exit ignores `next` at bake
   test: finale lump `donextmap` vs explicit `bossaction` (VALIDATION V-07).
3. Reset-exit pistol-start bridges: adopt anywhere, or ban outright.
4. Director in Power Fantasy (carried open question) — profile flag either way.
5. Fire/foreground skies for later chapters: original-sky work, not E1–E4.
