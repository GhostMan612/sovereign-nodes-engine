# Team B — Things / Economy / Director

UltraDooM squad deliverable, 16 Dec 2026. Read `REPORT.md` first.

Source: `~/workspace/wad-vault-local/DOOM.WAD` (Ultimate v1.9ud,
12,408,292 B, SHA-256
`6fdf361847b46228cfebd9f3af09cd844282ac75f3edbb61ca4cb27103ce2e7f`,
mode 600, 36 maps). Aggregate statistics only — no thing coordinates,
no geometry/assets, nothing extracted, nothing for git. Director kept
in UltraDooM. Anchor design is relative criteria only.

## Regenerate / verify

```
python3 scripts/thing_census.py   # asserts WAD hash/size, cross-checks
                                  # ../../census/census-doom.csv (396 cells)
python3 scripts/verify.py         # boundaries + reconciliation + scan
```

## Contents

| File | What |
|---|---|
| `REPORT.md` | Findings, curves, budgets, elite plan, corpse evidence, Glenn calls |
| `scripts/thing_census.py` | Aggregate-only parser + economy/director model (stdlib) |
| `scripts/verify.py` | Forbidden scan + sum reconciliation |
| `data/01-thing-census-by-type-skill.csv` | 1,492 map×type rows, easy/medium/hard/MP/ambush |
| `data/02-map-economy.csv` | 36 maps: monsters/roles/HP, supply, health/armor/powerups |
| `data/03-episode-op-curves.csv` | E1–E4, Op1–Op5 (+Op6 partial), ALL36 |
| `data/04-monster-composition.csv` | 585 map×skill×monster rows with HP shares |
| `data/05-weapon-ammo-health-arc.csv` | Campaign-order arc, cumulative, hard skill |
| `data/06-director-budgets-op1.csv` | Op1 budget pts by PPS, alive/hitscan caps, era pool |
| `data/06b-director-budget-scaling-op1-op5.csv` | Same formula, 34 maps, supply gate |
| `data/07-anchor-criteria-op1.csv` | 23 anchor slots, relative criteria only |
| `data/08-elite-plan-op1.csv` | Finale/secret elites, no-elite maps, boss guard |
| `data/09-corpse-drop-tuning.csv` | Retrieval proxy, full-Op vs segment timer evidence |
| `data/10-thing-type-totals.csv` | 97 thing types, all-36 totals by skill |
| `data/summary.json` | WAD identity, first appearances, file inventory |

## Verification (16 Dec 2026)

`verify.py` exit 0: no forbidden file types (`.wad/.mus/.mp3/.ogg/.wav/
.pdf/.png/.jpg/.lmp/.bin/.zip`), no binary/NUL payloads, no
coordinate-like CSV columns, row counts exact (36 maps, 23 anchors,
34 scaling/corpse rows), census↔totals and composition↔map HP sums
reconcile, source WAD hash + mode 600 intact. Census cross-check vs
prior `census-doom.csv`: 396 cells, 0 failures.
