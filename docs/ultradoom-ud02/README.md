# UD02 "Second Bell" — original UltraDooM level (MAP02)

Original MAP02 PWAD, second authored Sovereign level after UD01
"Cold Open". Geometry authored in `build_level.py` (rectangular
sectors → linedefs/sidedefs, BSP with seg splitting, BLOCKMAP,
REJECT; builder archetype derived from `docs/ultradoom-first-level/`).
No official/commercial map geometry, no BYO content; texture/flat
names only, supplied by the IWAD at load (validated over Freedoom2).
No WAD payload in git — build locally, UD01 pattern.

## Layout
Entry vestry → stepped causeway (floors 0→16→32, shotgun debut) →
sky bell court (crate cover, red door visible east; branch doors
brick north / gstone south, zones stay local until opened) → north
chaingun gallery (chaingun debut, shotgunner pair + imps, green
armour) / south crypt (red key, demon ambush pulled back from
entry) → red door → bell-tower exit hall (revenant finale, crate
cover off centreline, 128-wide EXITSIGN exit switch). 2 secrets:
berserk (entry north wall, stone panel telegraph) and backpack +
ammo boxes (crypt south wall, brick panel). 19 monsters, 1300 HP. Branch order is free: gallery and
crypt both open without the key; only the exit hall is red-gated.
4 director anchors authored in `validation.json` (director kept).

## Rebuild + validate
```
python3 build_level.py      # writes ud02-second-bell.wad + level-meta.json
python3 validate_level.py   # reachability/economy/anchors, PASS/FAIL
# engine walk (headless tools-wad, Freedoom2 assets):
tools-wad walk <freedoom2.wad>+<ud02-second-bell.wad> MAP02 walk-ud02.txt <outdir>
```

## Validation (19 Dec 2026, lane B1)
- Validator PASS: red key reachable, exit blocked without key,
  both branches open without key, both secrets reachable, all play
  sectors reachable, no sealed openings, exit switch 128 wide,
  court north/south trims differ, secret door panels differ from
  host walls, causeway floors [0,16,32,32], crypt ambush min
  distance 272u from entry (hitscan 326u), economy ratio 4.12.
- Engine walk (tools-wad, Freedoom2 + UD02, `walk-ud02.txt`):
  **levelComplete=true, kills 19/19, items 14, secrets 1/2,
  health 76, replay hash match** (tic 4150). Honest caveat: the
  bot died once in the crypt (health 4 at key grab) and respawned;
  the route then recovered via the court choke. Secret A is
  validator-proven, not bot-walked. Do not bake without Glenn
  playtest (UD01 rule).

## Honest limits
Rectangular-sector archetype (no lifts/teleports/stairs-as-sectors
beyond stepped floors); Android render untested; Glenn playtest
owed (feel, secret telegraphs, revenant pressure at MAP02, crypt
ambush lethality — bot died there once). Builder BSP scoring now
simulates split assignment exactly (UD01 approximation produced
multi-sector leaves and broke secret credit; this map: 38
subsectors, 0 multi-sector leaves) and door linedefs face outward
so branches/secrets can be reopened from inside — both fixes are
candidates to backport to the UD01 generator.
