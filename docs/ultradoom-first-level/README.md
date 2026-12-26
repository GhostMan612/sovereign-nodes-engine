# UD01 "Cold Open" — first UltraDooM original level prototype

Original MAP01 PWAD. Geometry authored in `build_level.py` (rectangular
sectors → linedefs/sidedefs, BSP with seg splitting, BLOCKMAP, REJECT).
No official map geometry; texture/flat names only, supplied by the IWAD
at load (tested over Freedoom2).

## Layout
Start dock → corridor → sky hub (crate cover, blue door visible) →
north key chamber (blue key, ambush) / south armory loop (shotgun,
demons, green armour) → blue door → exit hall (Hell Knight finale,
exit switch). 1 secret (blue armour + shells). 18 monsters, 1480 HP.
4 director anchors authored in `validation.json` (director kept).

## Rebuild + validate
```
python3 build_level.py      # writes ud01-cold-open.wad + level-meta.json
python3 validate_level.py   # reachability/economy/anchors, PASS/FAIL
python3 merge_test.py       # Freedoom2+UD01 merged test WAD (local only)
```

## Engine proof (16 Dec 2026, headless tools-wad, Freedoom2 assets)
- Render start/hub frames OK (`render-start.png`, `render-hub.png`).
- Bot walk `walk-ud01.txt`: **levelComplete=true, kills 18/18,
  health 57, items 10, replay hash match** (`walk-run.log`,
  frames in `walk-out/`).
- Validator PASS: key reachable, exit blocked without key, secret
  reachable, all play sectors reachable, economy ratio 4.41 (generous
  prototype; director heavy budgets are the sink).

## Polish pass (Round 4 lane09, 19 Dec 2026)
Hub north doorway stone-framed/lit (key) vs south tan/dim (armory);
secret door stone panel telegraph in STARTAN dock; key ambush pulled
back (min 250u from entry, hitscan 286u off centreline, was 128u);
exit switch one 128-wide EXITSIGN panel (was whole 512 east wall);
finale crate cover off centreline. Validator now gates these data.
Glenn playtest still owed — feel/telegraph not settled by bot data.

## Honest limits
Rectangular-sector archetype v0 (no stairs/lifts/teleports yet);
Android render of this map untested; Glenn playtest owed (feel, secret
telegraph, finale pressure). Plan: `~/workspace/your_files/ultradoom-level-design-complete-plan-2026-12-16.md`.

## Doorway fix (16 Dec 2026, agent-eyes catch)
Sidedefs originally upper=lower=middle on two-sided lines sealed every
opening with a masked midtexture (start doorway rendered as wall).
Fixed: openings middle="-", doors face on upper, crates lower only.
Shipped WAD sidedefs patched in place (geometry/BSP preserved, walk
state hashes identical, start/hub frames now show doorway/crates).
Builder BSP choice deterministic; from-scratch rebuild BSP differs
from shipped and bot walk sticks — builder BSP quality separate issue.

## Source landing (Round 4 integrator, 19 Dec 2026)
Generator/validator/audit/walk source landed in-repo at
`docs/ultradoom-first-level/` (was workspace-only). No WAD payload in
git — build locally with `python3 build_level.py`. Regenerated BSP
differs from the shipped WAD (see Doorway fix note); do not bake a
regenerated WAD without walk proof + Glenn playtest.
