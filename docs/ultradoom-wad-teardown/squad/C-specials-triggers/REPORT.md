# Team C — Specials / Triggers Census (DOOM.WAD Ultimate v1.9ud, 36 maps)

UltraDooM squad, 16 Dec 2026. Source `~/workspace/wad-vault-local/DOOM.WAD` (dir 700 / file 600, never git): 12,408,292 B, MD5 `c4fe9fd920207691a9f493668e0a2083`, SHA-256 `6fdf361847b46228cfebd9f3af09cd844282ac75f3edbb61ca4cb27103ce2e7f` [verified, matches op1/OP1-CENSUS.md]. Route B clean-room, aggregate statistics only: counts of linedef/sector specials, triggers, keys, tags. No coordinates, geometry, textures, heights, or lump payloads in any output; tag values appear only as distinct/collision counts (exception: aggregate counts of documented hardcoded boss tags 666/667). No Doom source read. D5/main untouched.

Evidence labels: counts **[verified]** by `specials_census.py` (stdlib only, rerunnable) and cross-checked against `../../census/census-doom.csv` — sectors, linedefs, secrets, keys, exit lines match on all 36 maps, 0 mismatches. Per-number trigger/category/key classification is the standard documented vanilla table grouped per encyclopedia ch04 §9 **[assumed pending number-by-number audit]** against Doom Wiki "Linedef type" (ch04 §9 audit obligation); exact height/speed semantics are not encoded in the script. Interpretations (decoy doors, softlock risk) are **[assumed]** unless noted.

Files: `specials_census.py` (census), `make_report.py` (this report), `per-map-specials.csv` (36 rows, full breakdown), `linedef-special-census.csv` (map × special counts), `sector-special-census.csv` (map × sector-special counts), `global-linedef-specials.csv` (special × total/maps), `summary.json`.

## 1. Headline numbers [verified]

- 2,088 special linedefs of 32,114 linedefs (6.5%), 5,616 sectors, 36 maps.
- 89 distinct vanilla specials used of 1–137; 48 never used in Ultimate Doom: 4, 6, 12, 15, 17, 41, 43, 49, 50, 53, 54, 55, 57, 64, 66, 67, 68, 69, 72, 78, 79, 80, 81, 84, 85, 92, 93, 94, 95, 96, 99, 100, 106, 107, 108, 110, 111, 113, 116, 119, 121, 122, 124, 128, 129, 130, 131, 132.
- Exactly 1 unknown-special line in the whole WAD: E2M7, special −1 (0xFFFF) — inert in vanilla [assumed]; engine must not crash/wrap it into a generalised/ID24 decode.
- Triggers: W1 456, WR 450, S1 180, SR 393, G1 2, GR 13, DR (manual repeatable door) 443, D1 (manual once door) 150. One-time (W1+S1+G1+D1) 788 vs repeatable (WR+SR+GR+DR) 1299 — repeatable machinery dominates; a stitch that resets one-time state on re-entry changes progression, repeatable state mostly self-heals.
- Categories: door 754, lift 377, floor 251, teleport 242, locked_door 165, scroll 147, exit 55, crusher_stop 32, crusher 20, stairs 14, teleport_monster 10, light 9, ceiling 5, exit_secret 4, donut 2.
- Tag-0 special lines (act on back sector, mostly manual doors/scrollers): 798 (38% of special lines) — these are stitch-safe re tags but stitch-fragile re sidedef/back-sector identity.
- Most-used specials: 1 DR door ×331 in 27 maps; 97 WR teleport ×239 in 20 maps; 123 SR lift ×159 in 6 maps; 48 W1 scroll ×147 in 9 maps; 62 SR lift ×123 in 20 maps; 2 W1 door ×117 in 19 maps; 88 WR lift ×90 in 15 maps; 31 D1 door ×89 in 25 maps; 27 DR locked_door ×44 in 11 maps; 103 S1 door ×43 in 18 maps.
- Per episode (special lines / locked lines / keys / teleports / secrets): E1 430/51/16/20/39; E2 450/31/17/47/52; E3 506/24/14/61/33; E4 702/59/19/124/41. E4 is the machinery episode (702 special lines, 124 teleports); E1 teaches with doors/lifts, almost no teleports (20, of which E1M5+E1M8 = 18).

## 2. Per-map census [verified counts]

Lock = locked-door lines B/Y/R; Keys = key things placed (single-player); TP = teleport lines (player+monster) / destination things; Exit N/S = normal/secret exit lines; Tags = distinct line tags / matched to a sector tag.

| Map | Spec lines | Distinct | W1/WR | S1/SR | G | DR/D1 | Lock B/Y/R | Keys | Lifts | TP/dest | Exit N/S | Secrets | Tags match/distinct |
|---|---:|---:|---|---|---:|---|---|---:|---:|---|---|---:|---|
| E1M1 | 22 | 8 | 11/1 | 1/1 | 0 | 8/0 | 0/0/0 | 0 | 1 | 0/0 | 1/0 | 3 | 5/5 |
| E1M2 | 42 | 9 | 0/11 | 5/6 | 1 | 17/2 | 0/0/2 | 1 | 17 | 0/0 | 1/0 | 6 | 10/10 |
| E1M3 | 52 | 15 | 13/9 | 5/5 | 0 | 16/4 | 2/2/0 | 2 | 11 | 0/0 | 1/1 | 7 | 19/19 |
| E1M4 | 41 | 13 | 4/19 | 3/3 | 0 | 10/2 | 2/2/0 | 2 | 6 | 0/0 | 1/0 | 3 | 8/8 |
| E1M5 | 73 | 15 | 3/29 | 3/5 | 0 | 27/6 | 3/2/0 | 2 | 8 | 10/1 | 1/0 | 9 | 9/9 |
| E1M6 | 53 | 12 | 10/10 | 4/4 | 0 | 25/0 | 3/6/4 | 3 | 12 | 0/0 | 1/0 | 4 | 14/14 |
| E1M7 | 67 | 19 | 8/23 | 3/10 | 0 | 17/6 | 2/9/2 | 3 | 19 | 0/0 | 1/0 | 4 | 14/14 |
| E1M8 | 23 | 9 | 3/10 | 2/2 | 0 | 2/4 | 0/0/0 | 0 | 2 | 8/1 | 0/0 | 1 | 6/6 |
| E1M9 | 57 | 14 | 18/15 | 3/6 | 0 | 3/12 | 2/4/4 | 3 | 17 | 2/1 | 1/0 | 2 | 12/12 |
| E2M1 | 42 | 13 | 7/20 | 8/1 | 0 | 6/0 | 2/0/2 | 2 | 0 | 20/13 | 1/0 | 4 | 20/20 |
| E2M2 | 74 | 27 | 23/15 | 14/3 | 0 | 14/5 | 3/2/2 | 3 | 2 | 0/0 | 1/0 | 12 | 23/23 |
| E2M3 | 33 | 6 | 12/8 | 1/0 | 0 | 12/0 | 2/0/0 | 1 | 0 | 0/0 | 1/0 | 6 | 1/1 |
| E2M4 | 81 | 24 | 18/20 | 7/10 | 7 | 10/9 | 1/1/0 | 2 | 7 | 10/5 | 1/0 | 10 | 27/27 |
| E2M5 | 90 | 13 | 12/14 | 5/34 | 0 | 24/1 | 0/0/0 | 0 | 2 | 14/4 | 1/1 | 10 | 33/33 |
| E2M6 | 70 | 15 | 27/1 | 7/2 | 0 | 29/4 | 1/5/1 | 3 | 0 | 0/0 | 1/0 | 3 | 21/22 |
| E2M7 | 40 | 11 | 1/3 | 11/0 | 0 | 18/6 | 2/2/2 | 3 | 0 | 3/2 | 1/0 | 6 | 12/12 |
| E2M8 | 12 | 3 | 0/8 | 4/0 | 0 | 0/0 | 0/0/0 | 0 | 0 | 0/0 | 0/0 | 0 | 8/8 |
| E2M9 | 8 | 6 | 1/0 | 1/0 | 0 | 0/6 | 1/1/1 | 3 | 0 | 0/0 | 1/0 | 1 | 1/1 |
| E3M1 | 23 | 8 | 10/0 | 1/6 | 0 | 4/2 | 0/0/0 | 0 | 4 | 0/0 | 4/0 | 1 | 10/10 |
| E3M2 | 32 | 11 | 19/0 | 5/0 | 6 | 0/2 | 1/0/0 | 1 | 0 | 0/0 | 4/0 | 3 | 13/13 |
| E3M3 | 83 | 10 | 68/2 | 5/2 | 0 | 6/0 | 2/0/0 | 1 | 4 | 0/0 | 3/0 | 6 | 8/8 |
| E3M4 | 84 | 17 | 5/16 | 7/12 | 0 | 27/17 | 2/1/1 | 3 | 0 | 6/2 | 1/0 | 4 | 18/18 |
| E3M5 | 128 | 18 | 23/30 | 10/10 | 0 | 49/6 | 2/1/0 | 2 | 0 | 26/4 | 3/0 | 10 | 19/20 |
| E3M6 | 50 | 18 | 23/12 | 4/3 | 0 | 4/4 | 1/0/0 | 2 | 0 | 10/6 | 1/1 | 4 | 20/20 |
| E3M7 | 64 | 13 | 15/19 | 7/1 | 0 | 6/16 | 2/2/7 | 3 | 2 | 18/13 | 1/0 | 4 | 24/24 |
| E3M8 | 10 | 2 | 4/0 | 0/0 | 0 | 0/6 | 0/0/0 | 0 | 0 | 0/0 | 0/0 | 0 | 1/1 |
| E3M9 | 32 | 14 | 15/0 | 2/6 | 0 | 5/4 | 1/0/1 | 2 | 4 | 1/1 | 1/0 | 1 | 16/16 |
| E4M1 | 56 | 14 | 27/13 | 3/8 | 0 | 2/3 | 1/0/1 | 2 | 6 | 13/7 | 1/0 | 2 | 13/13 |
| E4M2 | 31 | 15 | 5/9 | 8/4 | 0 | 3/2 | 2/0/1 | 2 | 3 | 8/4 | 1/1 | 3 | 14/14 |
| E4M3 | 61 | 18 | 5/16 | 10/21 | 1 | 2/6 | 2/8/2 | 2 | 20 | 10/3 | 4/0 | 22 | 16/16 |
| E4M4 | 31 | 10 | 8/7 | 2/6 | 0 | 0/8 | 0/0/2 | 1 | 5 | 7/5 | 3/0 | 2 | 15/15 |
| E4M5 | 70 | 8 | 0/23 | 1/20 | 0 | 26/0 | 2/2/6 | 3 | 30 | 13/4 | 1/0 | 2 | 11/12 |
| E4M6 | 53 | 15 | 14/14 | 8/7 | 0 | 7/3 | 1/2/2 | 3 | 5 | 14/7 | 1/0 | 3 | 21/21 |
| E4M7 | 117 | 27 | 36/24 | 15/24 | 0 | 18/0 | 2/15/2 | 3 | 12 | 18/6 | 1/0 | 4 | 32/32 |
| E4M8 | 173 | 11 | 8/11 | 2/136 | 0 | 12/4 | 0/1/1 | 2 | 135 | 11/6 | 8/0 | 1 | 29/29 |
| E4M9 | 110 | 7 | 0/38 | 3/35 | 0 | 34/0 | 0/4/0 | 1 | 43 | 30/4 | 1/0 | 2 | 17/17 |

Full per-category/per-key/per-boss breakdown: `per-map-specials.csv`. Densest machinery: E4M8 (173 special lines, 135 of them lifts — a lift conveyor map), E3M5 (128), E4M7 (117, widest vocabulary: 27 distinct specials), E4M9 (110, only 7 distinct — repetition, not variety). Sparsest: E2M9 (8), E3M8 (10), E2M8 (12) — boss arenas.

## 3. Keys, doors, lifts, teleports, exits, secrets

- **Keys/doors [verified]:** 66 key things placed (single-player) vs 165 locked-door lines (blue 47, yellow 72, red 46) — ~2.5 locked lines per key: locked doors come in facing pairs/frames, so gated-area count ≈ locked lines ÷ 2, not locked lines [assumed pairing]. Card keys E1–E2, skull keys E2M6/E2M9 + E3–E4 (per-map detail in CSV). Manual doors overall: DR+D1 = 593 lines, the single biggest trigger family.
- **Locked-without-key anomalies [verified counts, assumed meaning]:** E4M2 has 1 red locked line (special 137) and a yellow key with no yellow locked line; E4M3 has 8 yellow locked lines (special 135) and no yellow key placed. Every other map's locked colours exactly match its placed key colours. Read as decoy/unopenable doors or carry-over-key design [assumed] — in a stitched Operation with key carry-over these change meaning: a decoy becomes openable if the player arrives holding that colour. **Glenn call:** preserve decoy (strip/strip-on-entry) vs embrace carry-over opening.
- **Lifts [verified]:** 377 lift lines (W1 10 / S1 21 / SR 62 / WR 88 / fast variants 120/123 in the table; SR 123 alone ×159 in 6 maps, SR 62 ×123 in 20 maps). Lift-heavy maps: E4M8 135, E4M9 43, E4M5 30, E4M3 20. Lifts are the vertical stitch mechanism par excellence — and the classic softlock surface if a one-time lift strands the player below a one-way drop (see §6).
- **Teleports [verified]:** 242 player + 10 monster-only lines in 21 maps, 99 destination things. WR 97 alone ×239 — teleport lines are overwhelmingly repeatable and many-to-one (e.g. E1M5: 10 lines → 1 destination; E4M9: 30 → 4). Monster-only teleports exist in only E4M1 (9) and E4M7 (1) — monster closet plumbing is an E4 habit in Ultimate Doom. Teleport destination matching is by sector tag, so destinations are tag-graph nodes (§4), not line-to-thing links.
- **Exits [verified]:** 55 normal + 4 secret exit lines. Secret exits exactly one each in E1M3, E2M5, E3M6, E4M2 (the M9 feeders). E3+ exits are mostly W1 walkover (special 52 ×35 in 13 maps) vs E1/E2 S1 switch exits — exit *feel* changes by episode; a stitched Op crossing E2→E3 inherits that shift. **No exit line at all:** E1M8, E2M8, E3M8 — boss-death / damage-sector endings (below), the three hardest maps to stitch because progression is hardcoded, not a special.
- **Secrets [verified]:** 165 secret sectors (sector special 9; matches census). Secret *triggers* are ordinary doors/lifts/floors — there is no secret-specific linedef special in vanilla; secrecy is a sector flag credited on entry (ch04 §11). Stitch implication: secret % denominator must be recomputed per Operation, and a secret sector merged into a through-route stops being secret in spirit while still counting.
- **Other machinery [verified]:** floors 251, scroll 147 (special 48, only 9 maps — texture waterfalls, tag-0, stitch-safe), crushers 20 + crusher-stops 32 (stops outnumber crushers: paired switch-off design), stairs 14 in 9 maps, donut 2 (E1M2, E2M2 only), light lines 9, ceilings 5, gun triggers 15 in only 4 maps (E1M2, E2M4, E3M2, E4M3) — shootable switches are rare seasoning, never load-bearing vocabulary in E1.

## 4. Sector specials [verified counts]

| Sector special | Class | Sectors (36 maps) |
|---:|---|---:|
| 1 | light_blink_random | 90 |
| 2 | light_blink_0.5s | 24 |
| 3 | light_blink_1s | 25 |
| 4 | damage20+light_blink | 5 |
| 5 | damage10 | 118 |
| 7 | damage5 | 178 |
| 8 | light_oscillate | 96 |
| 9 | secret | 165 |
| 11 | damage20+exit | 1 |
| 12 | light_blink_sync_0.5s | 19 |
| 13 | light_blink_sync_1s | 11 |
| 16 | damage20 | 58 |
| 17 | light_flicker | 44 |

No timed-door sectors (10/14) anywhere in Ultimate Doom [verified] — the 30 s-close / 300 s-open types are unused vocabulary here. Damage sectors total 360 (5/10/20-per-second classes; E3M7 32, E1M6 30, E3M6 25 worst). Exactly one damage20+exit sector (special 11) in the WAD: E1M8 — the episode-ending death exit. Light-effect sectors 314 — atmosphere is sector-driven, not line-driven (only 9 light lines), so stitching preserves mood for free if sector specials survive the merge.

## 5. Tag graph + stitch collisions [verified]

- **Op1 (E1M1,M2,M3,M9,M4,M5):** 63 distinct-per-map line tags collapse to 20 distinct tag values; 13 values collide across maps (worst value shared by 6 maps); 56 per-map line tags would match a sector in a *different* map if merged naively. Renumbering budget: 63 fresh tag slots (one per per-map distinct tag) — trivially inside int16 tag space, but mandatory: **no physical stitch is tag-safe without a renumber pass.**
- **All E1 (9 maps):** 97 distinct-per-map line tags collapse to 21 distinct tag values; 14 values collide across maps (worst value shared by 8 maps); 90 per-map line tags would match a sector in a *different* map if merged naively. Renumbering budget: 97 fresh tag slots (one per per-map distinct tag) — trivially inside int16 tag space, but mandatory: **no physical stitch is tag-safe without a renumber pass.**
- **All 36 maps:** 543 distinct-per-map line tags collapse to 40 distinct tag values; 32 values collide across maps (worst value shared by 33 maps); 536 per-map line tags would match a sector in a *different* map if merged naively. Renumbering budget: 543 fresh tag slots (one per per-map distinct tag) — trivially inside int16 tag space, but mandatory: **no physical stitch is tag-safe without a renumber pass.**
- Per map, distinct line tags range 1 (E2M3, E2M9, E3M8) to 33 (E2M5); typical map 10–20. Fan-out: max lines sharing one tag up to 16 (E1M4, E4M9), max sectors sharing one tag up to 37 (E4M8 — the lift field). One switch moving 37 sectors is a feature; renumbering must preserve fan-out groups exactly, not just uniqueness.
- Orphans [verified]: line tags with no matching sector: 1 each in E2M6, E3M5, E4M5 (dead triggers / editor leftovers — inert, but a renumber pass must not 'helpfully' reconnect them). Sector tags with no line: 16 total across 11 maps, incl. E1M8 ×4 — these include hardcoded boss-tag sectors (below) and teleport-destination-only tags are *not* orphans by this measure only if a teleport line carries the tag.
- **Hardcoded boss tags [verified counts]:** tag-666 sectors: E1M8 ×1, E4M6 ×4, E4M8 ×1; tag-667: none anywhere. Boss things placed: barons/cyberdemon/spider per map in CSV (E1M8: 2 barons; E2M8: 1 cyberdemon, no 666 sector; E3M8: 1 spider + 1 baron, no 666; E4M6: cyberdemon + 666×4; E4M8: spider + 666×1). So three different boss-end mechanisms coexist: 666-floor (E1M8/E4M6/E4M8), death-exit sector (E1M8 also), and bare boss-death episode end with no tagged sector (E2M8/E3M8). In a stitched map the hardcoded per-map boss action has no map identity to key on — **this is the single hardest specials problem in stitching**; UMAPINFO bossaction (§7) is the documented generalisation.

## 6. Progression dependency inventory (aggregate) + softlock risks

Honest limit: true key *order* and gated-area reachability require sector-adjacency/geometry analysis, which this lane's aggregate-only boundary excludes from outputs. What follows is the dependency *inventory* per map [verified counts]; order is **not** claimed. If Glenn wants proven order, that is a separate internal-graph pass emitting only order/counts — **Glenn call**.

| Map | Key colours placed | Locked colours | Gated est. (locked÷2) | One-time lines | Repeatable lines | Exit mechanism |
|---|---|---|---:|---:|---:|---|
| E1M1 | — | — | 0.0 | 12 | 10 | normal |
| E1M2 | red | red | 1.0 | 7 | 35 | normal |
| E1M3 | blue;yellow | blue;yellow | 2.0 | 22 | 30 | secret+normal |
| E1M4 | blue;yellow | blue;yellow | 2.0 | 9 | 32 | normal |
| E1M5 | blue;yellow | blue;yellow | 2.5 | 12 | 61 | normal |
| E1M6 | blue;red;yellow | blue;yellow;red | 6.5 | 14 | 39 | normal |
| E1M7 | blue;red;yellow | blue;yellow;red | 6.5 | 17 | 50 | normal |
| E1M8 | — | — | 0.0 | 9 | 14 | boss/death (no exit line) |
| E1M9 | blue;red;yellow | blue;yellow;red | 5.0 | 33 | 24 | normal |
| E2M1 | blue;red | blue;red | 2.0 | 15 | 27 | normal |
| E2M2 | blue;red;yellow | blue;yellow;red | 3.5 | 42 | 32 | normal |
| E2M3 | blue | blue | 1.0 | 13 | 20 | normal |
| E2M4 | blue;yellow | blue;yellow | 1.0 | 35 | 46 | normal |
| E2M5 | — | — | 0.0 | 18 | 72 | secret+normal |
| E2M6 | blue;red;yellow | blue;yellow;red | 3.5 | 38 | 32 | normal |
| E2M7 | blue;red;yellow | blue;yellow;red | 3.0 | 18 | 21 | normal |
| E2M8 | — | — | 0.0 | 4 | 8 | boss/death (no exit line) |
| E2M9 | blue;red;yellow | blue;yellow;red | 1.5 | 8 | 0 | normal |
| E3M1 | — | — | 0.0 | 13 | 10 | normal |
| E3M2 | blue | blue | 0.5 | 26 | 6 | normal |
| E3M3 | blue | blue | 1.0 | 73 | 10 | normal |
| E3M4 | blue;red;yellow | blue;yellow;red | 2.0 | 29 | 55 | normal |
| E3M5 | blue;yellow | blue;yellow | 1.5 | 39 | 89 | normal |
| E3M6 | blue | blue | 0.5 | 31 | 19 | secret+normal |
| E3M7 | blue;red;yellow | blue;yellow;red | 5.5 | 38 | 26 | normal |
| E3M8 | — | — | 0.0 | 10 | 0 | boss/death (no exit line) |
| E3M9 | blue;red | blue;red | 1.0 | 21 | 11 | normal |
| E4M1 | blue;red | blue;red | 1.0 | 33 | 23 | normal |
| E4M2 | blue;yellow | blue;red | 1.5 | 15 | 16 | secret+normal |
| E4M3 | blue;red | blue;yellow;red | 6.0 | 22 | 39 | normal |
| E4M4 | red | red | 1.0 | 18 | 13 | normal |
| E4M5 | blue;red;yellow | blue;yellow;red | 5.0 | 1 | 69 | normal |
| E4M6 | blue;red;yellow | blue;yellow;red | 2.5 | 25 | 28 | normal |
| E4M7 | blue;red;yellow | blue;yellow;red | 9.5 | 51 | 66 | normal |
| E4M8 | red;yellow | yellow;red | 1.0 | 14 | 159 | normal |
| E4M9 | yellow | yellow | 2.0 | 3 | 107 | normal |

Stitching traps / softlock risks [assumed analysis on verified counts]:

1. **Tag collision cross-fire** (§5): unrenumbered merge makes a switch in one former map move sectors in another — progression corruption, not just cosmetics. Renumber per former-map namespace; preserve fan-out.
2. **Key carry-over vs decoy doors** (E4M2/E4M3 anomalies): keys never drop / death restarts Operation (standing rules) means a key earned in segment A opens segment B's locked doors early, potentially skipping gated fights or opening decoys. Decide per Operation: strip keys at seam, or design gates assuming carry-over.
3. **One-time triggers + re-entry:** 788 one-time lines. If a stitched Op allows backtracking across a seam after a W1 floor/stair/door has fired, the return path may be gone (one-way drop + spent lift). Repeatable-heavy maps (E4M8 lifts) are safe; W1-heavy E1/E2 maps are the risk. Audit rule: every seam crossing needs a repeatable return or a deliberate one-way commitment with corpse-drop cover.
4. **Boss-end hardcoding** (§5): E1M8/E2M8/E3M8 have no exit special; merging them mid-Operation strands progression unless bossaction-style triggers replace the hardcoded ends. Keep boss maps as Op termini or virtual seams until that exists.
5. **Teleport many-to-one + destination blocking:** 242 teleport lines → 99 destinations; merged maps multiply arrivals at shared destinations and a blocked destination fails the teleport (ch04 §10). Monster-only teleports (E4M1/E4M7) must keep ignoring the player after renumbering.
6. **Crusher-stop pairing:** 32 stops vs 20 crushers — a renumber/merge that separates a stop switch from its crusher creates an unstoppable crusher on a through-route. Keep crusher+stop in same tag namespace.
7. **Secret denominator + secret-exit optionality:** secret exits (E1M3/E2M5/E3M6/E4M2) must stay optional/returnable (virtual seam hard-fail already in seam atlas); physically stitching a secret branch into the main line breaks both secrecy and the return path.
8. **Damage-sector through-routes:** 360 damage sectors; a seam that routes backtracking through nukage without radsuit economy turns a one-way hazard into a softlock-by-attrition, especially with death-restarts-Operation. Check suit placement per merged Op (census powerups), not per original map.
9. **Unknown/inert specials:** E2M7 special −1 and the 48 unused vanilla numbers must stay inert in VANILLA (ch04 §9/§14) — a decoder that masks −1 into Boom generalised or ID24 reserved space invents behaviour. Inertness tests per ch05 §10.
10. **Tag-0 back-sector lines:** 798 lines act on the sector behind the line; any seam geometry edit that flips/removes the back sector silently retargets doors/scrollers. Seam edits must re-verify tag-0 lines at the boundary.

## 7. Vanilla → Boom / MBF21 / ID24 mapping

Sources: encyclopedia ch04 §9–§11, ch05 §2–§3, §5, §7.4–§7.5, §9 [verified there]. Exact Boom extended-special numbers are deliberately not re-tabulated from memory (ch05 §3 same rule) — audit against Doom Wiki "Linedef type" before encoding.

| Vanilla (this census) | Boom | MBF21 | ID24 | UltraDooM rule |
|---|---|---|---|---|
| Specials 1–137, trigger in number (W/S/G/P × 1/R) | Regular types, unchanged | Inherited | Inherited (superset) | VANILLA baseline; undefined numbers inert |
| Doors/lifts/floors/ceilings/crushers/stairs/locked doors, one number per parameter combo | Generalised 8192+ bit-fields: crushers 0x2F80–0x2FFF, stairs 0x3000–0x33FF, lifts 0x3400–0x37FF, locked doors 0x3800–0x3BFF, doors 0x3C00–0x3FFF, ceilings 0x4000–0x5FFF, floors 0x6000–0x7FFF (20,608 types) | Inherited | Inherited | Pure decoder function, BOOM+ only, exhaustive 20,608 decode audit |
| Teleports 39/97/125/126 (fog, momentum zeroed) | + silent teleports, momentum-preserving teleports (extended <8192) | Inherited | Inherited | Silent/momentum variants BOOM-gated |
| Scroll 48 (wall texture) | + scrolling floors/ceilings/walls, conveyors, friction, wind/current, property transfer (extended) | Inherited | + scroll-both-sidedefs 2082–2086 | Conveyor/friction are new physics — inertness test in VANILLA |
| Sector specials 0–17 (light/damage/secret/timed door, mutually exclusive-ish) | Generalised sector bit-fields: bits 0–4 light, 5–6 damage, 7 secret, 8 friction, 9 pusher | + bit 12 alternate damage, bit 13 instant-death (monsters) | Inherited | BOOM bits BOOM-gated; bits 12/13 MBF21-gated, must not leak into BOOM |
| Exits 11/51/52/124; boss ends hardcoded (666/667, death sector) | UMAPINFO bossaction (PrBoom+ origin) generalises boss triggers | UMAPINFO honoured MBF21+ [assumed policy ch05] | bossactionednum by editor number; reset-exits 2069–2074 (exit + inventory reset) | VANILLA: hardcoded exactly; reset-exit is the clean seam tool for key-strip decisions (§6.2) |
| Music hardcoded per map | MUSINFO changers 14100–14164 (30-tic delay) | Inherited | Music-change specials 2057–2068 + 2087–2098 (immediate) | Seam music change = ID24 special or MUSINFO, never a vanilla number |
| — (no equivalent) | — | DEHEXTRA ranges, parameterised codepointers | Floor/ceiling transforms 2048–2056; sector tinting 2075–2081; JSON lumps GAMECONF/SBARDEF/SKYDEFS/DEMOLOOP; things 36864–36917 | ID24-gated; presentation lumps never touch playsim |
| Undefined vanilla numbers (48 unused in Ultimate Doom, §1) | Extended space <8192 above vanilla range | — | **Reserved 2048–4095 for id/affiliates; defined so far 2048–2098. Defining Sovereign specials in 2048–4095 violates ID24 spec** | **Allocate no Sovereign specials in 2048–4095** (ch05 §7.5/§9); Sovereign things 3100–3199, SOVEREIGN_EXTENDED only; any future Sovereign special allocated outside all reserved ranges and recorded in ch05 §9 before use |

Census relevance: everything actually used in Ultimate Doom (89 vanilla specials + 1 inert unknown, §1) is plain vanilla 1–137 — a VANILLA_STRICT engine needs no Boom/MBF21/ID24 machinery to run the campaign; the extended stack is purely for connective tissue / Sovereign content, behind compat gates with inertness tests (ch05 §10). D5 corpus still 0/8 — no demo-sync claim made here.

## 8. Glenn calls

1. Decoy locked doors E4M2/E4M3 under key carry-over: preserve decoy (strip keys at seam / reset-exit) or embrace opening? (§3, §6.2)
2. Proven key-order/reachability pass (internal sector graph, aggregate-only output) — authorize or leave inventory-level? (§6)
3. Boss-end maps E1M8/E2M8/E3M8: Op termini / virtual seams until bossaction exists, or spec bossaction now? (§5, §6.4)
4. Tag renumbering scheme for physical stitches: per-former-map namespace offsets (budget §5) as standing seam rule?
