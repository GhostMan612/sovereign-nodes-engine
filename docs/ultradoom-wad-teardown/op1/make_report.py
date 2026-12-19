import csv, json, os
TD=os.path.expanduser('~/workspace/ultradoom-wad-teardown')
rows={r['map']:r for r in csv.DictReader(open(f'{TD}/census/census-doom.csv'))}
S=json.load(open(f'{TD}/op1/op1-summary.json'))
names={'E1M1':'Hangar','E1M2':'Nuclear Plant','E1M3':'Toxin Refinery','E1M9':'Military Base (secret)','E1M4':'Command Control','E1M5':'Phobos Lab'}
op1=list(names)
def tbl(ms):
    out=['| Map | Sectors | Linedefs | Things | Secrets | Keys | Exits N/S | Monsters E/M/H | Monster HP E/M/H | Weapons placed | Health placed | Armor pickups |',
         '|---|---:|---:|---:|---:|---|---:|---|---|---|---:|---:|']
    for m in ms:
        r=rows[m]
        out.append(f"| {m} {names.get(m,'')} | {r['sectors']} | {r['linedefs']} | {r['things']} | {r['secrets']} | {r['keys_present'] or '—'} | {r['exit_normal_lines']}/{r['exit_secret_lines']} | {r['monsters_easy']}/{r['monsters_medium']}/{r['monsters_hard']} | {r['monster_hp_easy']}/{r['monster_hp_medium']}/{r['monster_hp_hard']} | {r['weapons_present'] or '—'} | {r['health_points_placed']} | {r['armor_pickups_total']} |")
    return '\n'.join(out)
def ammo(ms):
    out=['| Map | Bullets | Shells | Rockets | Cells | Barrels | Powerups |','|---|---:|---:|---:|---:|---:|---|']
    for m in ms:
        r=rows[m]
        out.append(f"| {m} | {r['ammo_bullets_units']} | {r['ammo_shells_units']} | {r['ammo_rockets_units']} | {r['ammo_cells_units']} | {r['barrels']} | {r['powerups_present'] or '—'} |")
    return '\n'.join(out)
seam=['| Boundary | Assumed | Verified re-score | Δ | Verdict | Seam | Combined linedefs/sidedefs |','|---|---:|---:|---:|---|---|---:|']
for s in S['seams']:
    seam.append(f"| {s['boundary_id']} {s['from_map']} → {s['to_map']} | {s['assumed_total']} | {s['verified_total']} | +{s['delta']} | **{s['verdict']}** | {s['seam_type']} | {s['combined_linedefs']}/{s['combined_sidedefs']} |")
o=S['op1']; a=S['all36']
doc=f"""# Operation 1 “Phobos Incursion” — Verified Census (DOOM.WAD Ultimate v1.9ud)

16 Dec 2026. Glenn uploaded `DOOM.WAD` to private Drive `wad-vault`; pulled to
`~/workspace/wad-vault-local/DOOM.WAD` (dir 700, file 600 — never git/shared).
**Verified:** 12,408,292 B · MD5 `c4fe9fd920207691a9f493668e0a2083` (matches
Ultimate Doom v1.9ud) · SHA-256
`6fdf361847b46228cfebd9f3af09cd844282ac75f3edbb61ca4cb27103ce2e7f` ·
IWAD, 2,306 lumps, **36 maps E1–E4**. Census: `census/census.py`
(aggregate counts only — no coordinates/geometry/payloads emitted).
Full data: `census/census-doom.csv/.json`; official skeleton rows for
DOOM.WAD filled ({S['skeleton_cells_filled']} cells; {S['skeleton_pending_remaining']}
pending remain for SIGIL→Legacy+Master).

## All 36 maps (verified totals)

| Scope | Sectors | Linedefs | Secrets | Monsters hard | Monster HP hard | Health placed |
|---|---:|---:|---:|---:|---:|---:|
| E1 (9) | 1,388 | 8,433 | 39 | 926 | 54,250 | 4,285 |
| E2 (9) | 1,461 | — | 52 | 744 | 98,570 | 3,660 |
| E3 (9) | 1,132 | — | 33 | 697 | 108,340 | 4,527 |
| E4 (9) | 1,635 | — | 41 | 878 | 136,040 | 3,633 |
| **Total (36)** | **{a['sectors']:,}** | **{a['linedefs']:,}** | **{a['secrets']}** | **{a['monsters_hard']:,}** | **{a['monster_hp_hard']:,}** | **{a['health_points_placed']:,}** |

HP escalation E1→E4 is 2.5× at near-constant monster count — director
budget curve anchor [verified]. Placed economy only (excludes drops,
weapon-pickup contents, skill 1/5 doubling).

## Op1 Phobos Incursion — E1M1→E1M2→E1M3→(E1M9 secret)→E1M4→E1M5

{tbl(op1)}

{ammo(op1)}

**Op1 totals [verified]:** {o['sectors']} sectors · {o['linedefs']:,} linedefs ·
{o['sidedefs']:,} sidedefs · {o['things']:,} things · **{o['secrets']} secrets** ·
monsters {o['monsters_easy']}/{o['monsters_medium']}/{o['monsters_hard']} (E/M/H),
HP {o['monster_hp_easy']:,}/{o['monster_hp_medium']:,}/{o['monster_hp_hard']:,} ·
health placed {o['health_points_placed']:,} · armor pickups {o['armor_pickups_total']}
(incl. bonuses) · ammo bullets {o['ammo_bullets_units']:,} / shells
{o['ammo_shells_units']} / rockets {o['ammo_rockets_units']} / cells 0 ·
barrels {o['barrels']} · keys {o['keys_total']} · weapons placed {o['weapons_total']}.
Hard HP per placed health point: {o['monster_hp_hard']/o['health_points_placed']:.1f}
(E1M1 alone 9.2 — opener is the tightest, secret/armor economy carries it).
Arsenal arc inside Op1 [verified placements]: shotgun E1M1 → chaingun+
chainsaw E1M2 → rocket launcher E1M3; no plasma/BFG/cells — carry+toll
between Ops has nothing heavy to toll yet, director waves stay
hitscan/demon-era. E1M9 is the HP spike ({rows['E1M9']['monster_hp_hard']} hard HP,
thinnest health {rows['E1M9']['health_points_placed']}) — secret branch as
risk/reward works as locked; corpse-drop timer must cover E1M9 re-entry.

## Seam re-score with verified data (B001–B009)

Method: geometry = linedef size-class ratio [verified counts]; mechanics =
destination key load / secret-exit lines [verified]; audio = music lump
changes every map [verified names]; limits = combined linedefs/sidedefs vs
65,535 ceilings [verified]. Vertical + visual subscores remain **assumed**
(census emits no heights/textures) — evidence is partially-verified, not full.
Full table: `op1/SEAM-RESCORE-E1.csv`.

{chr(10).join(seam)}

**Verdicts unchanged, confidence up.** Every non-secret E1 boundary stays
**physical** (81–87, all +1…+7 over assumed — limits were over-penalized:
even all 6 Op1 maps combined are {o['linedefs']:,} linedefs / {o['sidedefs']:,}
sidedefs, ~8–10% of ceilings; whole E1 is 8,433 linedefs). Real physical-
stitch constraints are tag collisions, BSP/BLOCKMAP rebuild, and
all-monsters-awake — not index ceilings. Secret boundaries B003/B004 and
chapter break B009 stay **virtual by hard-fail** despite scores 70–79:
hidden/optional/returnable and world-break rules outrank score, as designed.
B004's +17 is the atlas's worst estimate (secret map is full-size, not a
closet) — recalibrate secret-map geometry priors for later episodes.

## Audio catalog (names/sizes only, no payload extracted)

`audio/audio-lumps-doom.csv`: {S['audio']['music_n']} music entries
({S['audio']['music_bytes']:,} B), {S['audio']['sfx_n']} SFX `DS*`
({S['audio']['sfx_bytes']:,} B), {S['audio']['other_n']} other `DP*`+GENMIDI+
DMXGUS* ({S['audio']['other_bytes']:,} B), of {S['audio']['lumps_total']:,} lumps.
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
"""
open(f'{TD}/op1/OP1-CENSUS.md','w').write(doc)
manifest={"wad":"DOOM.WAD","edition":"Ultimate Doom v1.9ud","size_bytes":12408292,
 "md5":"c4fe9fd920207691a9f493668e0a2083",
 "sha256":"6fdf361847b46228cfebd9f3af09cd844282ac75f3edbb61ca4cb27103ce2e7f",
 "kind":"IWAD","lumps":2306,"maps":[f"E{e}M{m}" for e in range(1,5) for m in range(1,10)],
 "audio":{"music_entries":S['audio']['music_n'],"music_unique_names":32,"sfx_entries":S['audio']['sfx_n'],
          "e4_music":"reuses D_E1M1-D_E1M9 (duplicate entries, no D_E4M* lumps)"},
 "operations_covered":["Op1","Op2","Op3","Op4","Op5","Op6 (E4M7-E4M8 half)"],
 "next_wad_needed":"SIGIL.WAD","storage":"private Drive wad-vault + ~/workspace/wad-vault-local (600); never git"}
json.dump(manifest,open(f'{TD}/op1/bake-manifest-doom.json','w'),indent=1)
print('wrote OP1-CENSUS.md',len(doc),'bake-manifest-doom.json')
