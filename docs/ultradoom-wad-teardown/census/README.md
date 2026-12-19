# WAD Census — Lane 1

Aggregate-statistics census for UltraDooM (personal private build for
Glenn + brother, baked-in, no BYO). Route B clean-room: **numbers only**.

## Files

| File | What |
|---|---|
| `census.py` | The census tool. Python 3 stdlib only, no pip installs. |
| `make_skeleton.py` | Regenerates the official 196-map skeleton from encyclopedia ch01. |
| `make_summary.py` | Regenerates `CENSUS-SUMMARY.md` from the Freedoom JSON. |
| `census-freedoom1.csv` / `.json` | Freedoom Phase 1, 36 maps [verified run 16 Dec 2026]. |
| `census-freedoom2.csv` / `.json` | Freedoom Phase 2, 32 maps [verified]. |
| `CENSUS-SUMMARY.md` | Totals, per-episode aggregates, economy curves, extremes, method/limits. |
| `OFFICIAL-196-SKELETON.csv` | All 196 official maps in locked campaign order (175 + 21 Master), every stat `pending-inventory`. No official WAD was readable on the VM, so no official stats are invented. |

## Aggregate-output-only guarantee

`census.py` reads the WAD header, lump directory, and — per map — only
the type/flags fields of THINGS, the special field of LINEDEFS, and the
special field of SECTORS, plus lump sizes. Thing coordinates/angles,
linedef vertices/tags, sector heights/textures, and all other lump
contents are never stored or emitted. Output per map: sector/linedef/
sidedef/vertex/thing counts, REJECT/BLOCKMAP presence+size, secret-sector
count, key/weapon/ammo/health/armor/powerup counts, exit-line counts,
monster counts + total HP by skill (easy/medium/hard, multiplayer-only
excluded and reported separately). Nothing in the output can reconstruct
a level's geometry or layout.

## Glenn: run it on the official WADs (laptop, Windows/WSL2)

Copy `census.py` to the laptop (it is the only file needed). In WSL2
Ubuntu, from the folder holding your Doom WADs:

```bash
# 1. Inventory first: filename, byte size, SHA-256 (hashes are safe to send)
python3 census.py --hash DOOM.WAD SIGIL.WAD SIGIL2.WAD DOOM2.WAD NERVE.WAD \
  PLUTONIA.WAD TNT.WAD ID1.WAD > wad-inventory.txt
#    (adjust names to what you actually have — SIGILII.WAD, MASTERLEVELS.WAD,
#     the 20 Master Level PWADs, ID1-RES.WAD etc.; missing file = note it,
#     see the timeline checklist traps)

# 2. Census each chapter WAD (one run can take several WADs at once)
python3 census.py DOOM.WAD    --out census-doom
python3 census.py SIGIL.WAD   --out census-sigil
python3 census.py SIGIL2.WAD  --out census-sigil2
python3 census.py DOOM2.WAD   --out census-doom2
python3 census.py NERVE.WAD   --out census-nerve
python3 census.py PLUTONIA.WAD --out census-plutonia
python3 census.py TNT.WAD     --out census-tnt
python3 census.py ID1.WAD     --out census-legacy-of-rust

# 3. Master Levels: combined file, or all 20 individual PWADs in one run
python3 census.py MASTERLEVELS.WAD --out census-master
#    or: python3 census.py ATTACK.WAD COMBINE.WAD ... TTRAP.WAD --out census-master
```

Windows PowerShell (if Python 3 is on PATH): same commands with `py -3`
instead of `python3`, e.g. `py -3 census.py DOOM.WAD --out census-doom`.

Expected map counts to sanity-check each run's console line: DOOM.WAD 36,
SIGIL 9, SIGIL II 9, DOOM2 32, NERVE 9, PLUTONIA 32, TNT 32, ID1 16
(+MAP99 test map if present — it will appear as an extra row; that is
expected, it is not campaign), Master Levels 21 total. A different count
means a different version/shareware/censored file — record it, don't
rename by guess (checklist §6).

## What to send back

- `wad-inventory.txt` (names/sizes/SHA-256 only), and
- every `census-*.csv` + `census-*.json` produced above.

That fills `OFFICIAL-196-SKELETON.csv`'s `pending-inventory` fields and
seeds the bake manifest. **No WADs in git, ever** — WADs stay on the
laptop / private Drive vault; only hashes and aggregate census numbers
travel.

## Notes / limits

- Monster HP from encyclopedia ch02; keys/health/armor from ch03
  [assumed there]; exits 11/52 normal, 51/124 secret (124 is documented
  vanilla, not listed in ch04 — flagged in CENSUS-SUMMARY.md).
- Placed economy only: excludes monster drops, weapon-pickup contents,
  and skill 1/5 ammo doubling.
- UDMF/Hexen-format maps are flagged, not parsed (official WADs are
  vanilla-format; ID1.WAD is ID24 — if its maps flag `udmf_textmap=1`,
  send the output anyway and the parser gets a UDMF leg).
