#!/usr/bin/env python3
"""Generate REPORT.md from CSVs+summary.json in this dir. Aggregate only."""
import csv, json, os
D = os.path.dirname(os.path.abspath(__file__))
pm = list(csv.DictReader(open(f"{D}/per-map-specials.csv")))
glob = list(csv.DictReader(open(f"{D}/global-linedef-specials.csv")))
sec = list(csv.DictReader(open(f"{D}/sector-special-census.csv")))
S = json.load(open(f"{D}/summary.json"))
I = lambda r,k: int(r[k])
out = []
w = out.append

w("# Team C — Specials / Triggers Census (DOOM.WAD Ultimate v1.9ud, 36 maps)\n")
w("UltraDooM squad, 16 Dec 2026. Source `~/workspace/wad-vault-local/DOOM.WAD` "
  f"(dir 700 / file 600, never git): {S['wad_bytes']:,} B, MD5 `{S['wad_md5']}`, "
  f"SHA-256 `{S['wad_sha256']}` [verified, matches op1/OP1-CENSUS.md]. "
  "Route B clean-room, aggregate statistics only: counts of linedef/sector "
  "specials, triggers, keys, tags. No coordinates, geometry, textures, heights, "
  "or lump payloads in any output; tag values appear only as distinct/collision "
  "counts (exception: aggregate counts of documented hardcoded boss tags 666/667). "
  "No Doom source read. D5/main untouched.\n")
w("Evidence labels: counts **[verified]** by `specials_census.py` (stdlib only, "
  "rerunnable) and cross-checked against `../../census/census-doom.csv` — sectors, "
  "linedefs, secrets, keys, exit lines match on all 36 maps, 0 mismatches. "
  "Per-number trigger/category/key classification is the standard documented "
  "vanilla table grouped per encyclopedia ch04 §9 **[assumed pending "
  "number-by-number audit]** against Doom Wiki \"Linedef type\" (ch04 §9 audit "
  "obligation); exact height/speed semantics are not encoded in the script. "
  "Interpretations (decoy doors, softlock risk) are **[assumed]** unless noted.\n")
w("Files: `specials_census.py` (census), `make_report.py` (this report), "
  "`per-map-specials.csv` (36 rows, full breakdown), "
  "`linedef-special-census.csv` (map × special counts), "
  "`sector-special-census.csv` (map × sector-special counts), "
  "`global-linedef-specials.csv` (special × total/maps), `summary.json`.\n")

w("## 1. Headline numbers [verified]\n")
tt, ct = S["trigger_totals"], S["category_totals"]
w(f"- {S['total_special_lines']:,} special linedefs of {S['total_linedefs']:,} "
  f"linedefs ({100*S['total_special_lines']/S['total_linedefs']:.1f}%), "
  f"{S['total_sectors']:,} sectors, 36 maps.")
w(f"- {S['distinct_specials_used']} distinct vanilla specials used of 1–137; "
  f"{len(S['unused_vanilla_specials_1_137'])} never used in Ultimate Doom: "
  + ", ".join(map(str,S["unused_vanilla_specials_1_137"])) + ".")
w(f"- Exactly {S['unknown_special_lines']} unknown-special line in the whole WAD: "
  "E2M7, special −1 (0xFFFF) — inert in vanilla [assumed]; engine must not "
  "crash/wrap it into a generalised/ID24 decode.")
w(f"- Triggers: W1 {tt['W1']}, WR {tt['WR']}, S1 {tt['S1']}, SR {tt['SR']}, "
  f"G1 {tt['G1']}, GR {tt['GR']}, DR (manual repeatable door) {tt['DR']}, "
  f"D1 (manual once door) {tt['D1']}. One-time (W1+S1+G1+D1) "
  f"{tt['W1']+tt['S1']+tt['G1']+tt['D1']} vs repeatable (WR+SR+GR+DR) "
  f"{tt['WR']+tt['SR']+tt['GR']+tt['DR']} — repeatable machinery dominates; "
  "a stitch that resets one-time state on re-entry changes progression, "
  "repeatable state mostly self-heals.")
w("- Categories: " + ", ".join(f"{k} {v}" for k,v in sorted(ct.items(), key=lambda kv:-kv[1])) + ".")
w(f"- Tag-0 special lines (act on back sector, mostly manual doors/scrollers): "
  f"{sum(I(r,'tag0_special_lines') for r in pm)} "
  f"({100*sum(I(r,'tag0_special_lines') for r in pm)/S['total_special_lines']:.0f}% of special lines) "
  "— these are stitch-safe re tags but stitch-fragile re sidedef/back-sector identity.")
top = sorted(glob, key=lambda r:-int(r["total_lines"]))[:10]
w("- Most-used specials: " + "; ".join(
    f"{r['special']} {r['trigger']} {r['category']} ×{r['total_lines']} in {r['maps_present']} maps"
    for r in top) + ".")
w("- Per episode (special lines / locked lines / keys / teleports / secrets): " +
  "; ".join(f"{e} {v['special_lines']}/{v['locked_lines']}/{v['keys']}/{v['teleports']}/{v['secrets']}"
            for e,v in S["per_episode"].items()) +
  ". E4 is the machinery episode (702 special lines, 124 teleports); "
  "E1 teaches with doors/lifts, almost no teleports (20, of which E1M5+E1M8 = 18).")

w("\n## 2. Per-map census [verified counts]\n")
w("Lock = locked-door lines B/Y/R; Keys = key things placed (single-player); "
  "TP = teleport lines (player+monster) / destination things; "
  "Exit N/S = normal/secret exit lines; Tags = distinct line tags / matched to a sector tag.\n")
w("| Map | Spec lines | Distinct | W1/WR | S1/SR | G | DR/D1 | Lock B/Y/R | Keys | Lifts | TP/dest | Exit N/S | Secrets | Tags match/distinct |")
w("|---|---:|---:|---|---|---:|---|---|---:|---:|---|---|---:|---|")
for r in pm:
    w(f"| {r['map']} | {r['special_lines']} | {r['distinct_specials']} | "
      f"{r['trig_W1']}/{r['trig_WR']} | {r['trig_S1']}/{r['trig_SR']} | "
      f"{I(r,'trig_G1')+I(r,'trig_GR')} | {r['trig_DR']}/{r['trig_D1']} | "
      f"{r['locked_lines_blue']}/{r['locked_lines_yellow']}/{r['locked_lines_red']} | "
      f"{r['keys_total']} | {r['cat_lift']} | "
      f"{I(r,'cat_teleport')+I(r,'cat_teleport_monster')}/{r['teleport_dest_things']} | "
      f"{r['cat_exit']}/{r['cat_exit_secret']} | {r['secret_sectors']} | "
      f"{r['matched_tags']}/{r['distinct_line_tags']} |")
w("\nFull per-category/per-key/per-boss breakdown: `per-map-specials.csv`. "
  "Densest machinery: E4M8 (173 special lines, 135 of them lifts — a lift "
  "conveyor map), E3M5 (128), E4M7 (117, widest vocabulary: 27 distinct "
  "specials), E4M9 (110, only 7 distinct — repetition, not variety). "
  "Sparsest: E2M9 (8), E3M8 (10), E2M8 (12) — boss arenas.")

w("\n## 3. Keys, doors, lifts, teleports, exits, secrets\n")
lk = S["locked_lines_by_key"]
w(f"- **Keys/doors [verified]:** {S['keys_placed_total']} key things placed "
  f"(single-player) vs {sum(lk.values())} locked-door lines "
  f"(blue {lk['blue']}, yellow {lk['yellow']}, red {lk['red']}) — ~2.5 locked "
  "lines per key: locked doors come in facing pairs/frames, so gated-area "
  "count ≈ locked lines ÷ 2, not locked lines [assumed pairing]. "
  "Card keys E1–E2, skull keys E2M6/E2M9 + E3–E4 (per-map detail in CSV). "
  "Manual doors overall: DR+D1 = "
  f"{tt['DR']+tt['D1']} lines, the single biggest trigger family.")
w("- **Locked-without-key anomalies [verified counts, assumed meaning]:** "
  "E4M2 has 1 red locked line (special 137) and a yellow key with no yellow "
  "locked line; E4M3 has 8 yellow locked lines (special 135) and no yellow "
  "key placed. Every other map's locked colours exactly match its placed key "
  "colours. Read as decoy/unopenable doors or carry-over-key design "
  "[assumed] — in a stitched Operation with key carry-over these change "
  "meaning: a decoy becomes openable if the player arrives holding that "
  "colour. **Glenn call:** preserve decoy (strip/strip-on-entry) vs embrace "
  "carry-over opening.")
w(f"- **Lifts [verified]:** {ct['lift']} lift lines (W1 10 / S1 21 / SR 62 / "
  "WR 88 / fast variants 120/123 in the table; SR 123 alone ×159 in 6 maps, "
  "SR 62 ×123 in 20 maps). Lift-heavy maps: E4M8 135, E4M9 43, E4M5 30, "
  "E4M3 20. Lifts are the vertical stitch mechanism par excellence — and "
  "the classic softlock surface if a one-time lift strands the player below "
  "a one-way drop (see §6).")
w(f"- **Teleports [verified]:** {ct['teleport']} player + {ct['teleport_monster']} "
  f"monster-only lines in 21 maps, {S['teleport_dest_things_total']} destination "
  "things. WR 97 alone ×239 — teleport lines are overwhelmingly repeatable "
  "and many-to-one (e.g. E1M5: 10 lines → 1 destination; E4M9: 30 → 4). "
  "Monster-only teleports exist in only E4M1 (9) and E4M7 (1) — monster "
  "closet plumbing is an E4 habit in Ultimate Doom. Teleport destination "
  "matching is by sector tag, so destinations are tag-graph nodes (§4), "
  "not line-to-thing links.")
w(f"- **Exits [verified]:** {ct['exit']} normal + {ct['exit_secret']} secret exit "
  "lines. Secret exits exactly one each in E1M3, E2M5, E3M6, E4M2 (the M9 "
  "feeders). E3+ exits are mostly W1 walkover (special 52 ×35 in 13 maps) "
  "vs E1/E2 S1 switch exits — exit *feel* changes by episode; a stitched "
  "Op crossing E2→E3 inherits that shift. **No exit line at all:** E1M8, "
  "E2M8, E3M8 — boss-death / damage-sector endings (below), the three "
  "hardest maps to stitch because progression is hardcoded, not a special.")
w(f"- **Secrets [verified]:** {S['secret_sectors_total']} secret sectors "
  "(sector special 9; matches census). Secret *triggers* are ordinary "
  "doors/lifts/floors — there is no secret-specific linedef special in "
  "vanilla; secrecy is a sector flag credited on entry (ch04 §11). "
  "Stitch implication: secret % denominator must be recomputed per "
  "Operation, and a secret sector merged into a through-route stops being "
  "secret in spirit while still counting.")
w(f"- **Other machinery [verified]:** floors {ct['floor']}, scroll {ct['scroll']} "
  "(special 48, only 9 maps — texture waterfalls, tag-0, stitch-safe), "
  f"crushers {ct['crusher']} + crusher-stops {ct['crusher_stop']} (stops "
  "outnumber crushers: paired switch-off design), "
  f"stairs {ct['stairs']} in 9 maps, donut {ct['donut']} (E1M2, E2M2 only), "
  f"light lines {ct['light']}, ceilings {ct['ceiling']}, gun triggers "
  f"{tt['G1']+tt['GR']} in only 4 maps (E1M2, E2M4, E3M2, E4M3) — shootable "
  "switches are rare seasoning, never load-bearing vocabulary in E1.")

w("\n## 4. Sector specials [verified counts]\n")
from collections import Counter
c = Counter()
for r in sec: c[(r["sector_special"], r["class"])] += int(r["count"])
w("| Sector special | Class | Sectors (36 maps) |")
w("|---:|---|---:|")
for (sp,cl),n in sorted(c.items(), key=lambda kv:int(kv[0][0])):
    w(f"| {sp} | {cl} | {n} |")
w("\nNo timed-door sectors (10/14) anywhere in Ultimate Doom [verified] — "
  "the 30 s-close / 300 s-open types are unused vocabulary here. "
  "Damage sectors total "
  f"{sum(I(r,'damage_sectors') for r in pm)} (5/10/20-per-second classes; "
  "E3M7 32, E1M6 30, E3M6 25 worst). Exactly one damage20+exit sector "
  "(special 11) in the WAD: E1M8 — the episode-ending death exit. "
  "Light-effect sectors "
  f"{sum(I(r,'light_effect_sectors') for r in pm)} — atmosphere is sector-"
  "driven, not line-driven (only 9 light lines), so stitching preserves "
  "mood for free if sector specials survive the merge.")

w("\n## 5. Tag graph + stitch collisions [verified]\n")
for label,key in [("Op1 (E1M1,M2,M3,M9,M4,M5)","stitch_op1_E1M1_M2_M3_M9_M4_M5"),
                  ("All E1 (9 maps)","stitch_all_E1"),
                  ("All 36 maps","stitch_all_36")]:
    v = S[key]
    w(f"- **{label}:** {v['sum_distinct_per_map']} distinct-per-map line tags "
      f"collapse to {v['distinct_line_tag_values']} distinct tag values; "
      f"{v['colliding_tag_values']} values collide across maps "
      f"(worst value shared by {v['max_maps_sharing_one_tag']} maps); "
      f"{v['line_tag_instances_with_foreign_sector_match']} per-map line tags "
      "would match a sector in a *different* map if merged naively. "
      f"Renumbering budget: {v['renumber_slots_needed_if_merged']} fresh tag "
      "slots (one per per-map distinct tag) — trivially inside int16 tag "
      "space, but mandatory: **no physical stitch is tag-safe without a "
      "renumber pass.**")
w("- Per map, distinct line tags range 1 (E2M3, E2M9, E3M8) to 33 (E2M5); "
  "typical map 10–20. Fan-out: max lines sharing one tag up to 16 (E1M4, "
  "E4M9), max sectors sharing one tag up to 37 (E4M8 — the lift field). "
  "One switch moving 37 sectors is a feature; renumbering must preserve "
  "fan-out groups exactly, not just uniqueness.")
w("- Orphans [verified]: line tags with no matching sector: 1 each in "
  "E2M6, E3M5, E4M5 (dead triggers / editor leftovers — inert, but a "
  "renumber pass must not 'helpfully' reconnect them). Sector tags with no "
  "line: 16 total across 11 maps, incl. E1M8 ×4 — these include hardcoded "
  "boss-tag sectors (below) and teleport-destination-only tags are *not* "
  "orphans by this measure only if a teleport line carries the tag.")
w("- **Hardcoded boss tags [verified counts]:** tag-666 sectors: E1M8 ×1, "
  "E4M6 ×4, E4M8 ×1; tag-667: none anywhere. Boss things placed: barons/"
  "cyberdemon/spider per map in CSV (E1M8: 2 barons; E2M8: 1 cyberdemon, "
  "no 666 sector; E3M8: 1 spider + 1 baron, no 666; E4M6: cyberdemon + "
  "666×4; E4M8: spider + 666×1). So three different boss-end mechanisms "
  "coexist: 666-floor (E1M8/E4M6/E4M8), death-exit sector (E1M8 also), "
  "and bare boss-death episode end with no tagged sector (E2M8/E3M8). "
  "In a stitched map the hardcoded per-map boss action has no map "
  "identity to key on — **this is the single hardest specials problem in "
  "stitching**; UMAPINFO bossaction (§7) is the documented generalisation.")

w("\n## 6. Progression dependency inventory (aggregate) + softlock risks\n")
w("Honest limit: true key *order* and gated-area reachability require "
  "sector-adjacency/geometry analysis, which this lane's aggregate-only "
  "boundary excludes from outputs. What follows is the dependency "
  "*inventory* per map [verified counts]; order is **not** claimed. "
  "If Glenn wants proven order, that is a separate internal-graph pass "
  "emitting only order/counts — **Glenn call**.\n")
w("| Map | Key colours placed | Locked colours | Gated est. (locked÷2) | One-time lines | Repeatable lines | Exit mechanism |")
w("|---|---|---|---:|---:|---:|---|")
for r in pm:
    locked_cols = ";".join(c for c in ("blue","yellow","red") if I(r,f"locked_lines_{c}")>0) or "—"
    mech = ("secret+normal" if I(r,"cat_exit_secret") else
            "normal" if I(r,"cat_exit") else
            "boss/death (no exit line)")
    w(f"| {r['map']} | {r['key_colours_present'] or '—'} | {locked_cols} | "
      f"{sum(I(r,f'locked_lines_{c}') for c in ('blue','yellow','red'))/2:.1f} | "
      f"{sum(I(r,'trig_'+t) for t in ('W1','S1','G1','D1'))} | "
      f"{sum(I(r,'trig_'+t) for t in ('WR','SR','GR','DR'))} | {mech} |")
w("\nStitching traps / softlock risks [assumed analysis on verified counts]:\n")
w("1. **Tag collision cross-fire** (§5): unrenumbered merge makes a switch "
  "in one former map move sectors in another — progression corruption, "
  "not just cosmetics. Renumber per former-map namespace; preserve fan-out.")
w("2. **Key carry-over vs decoy doors** (E4M2/E4M3 anomalies): keys never "
  "drop / death restarts Operation (standing rules) means a key earned in "
  "segment A opens segment B's locked doors early, potentially skipping "
  "gated fights or opening decoys. Decide per Operation: strip keys at "
  "seam, or design gates assuming carry-over.")
w("3. **One-time triggers + re-entry:** 788 one-time lines. If a stitched "
  "Op allows backtracking across a seam after a W1 floor/stair/door has "
  "fired, the return path may be gone (one-way drop + spent lift). "
  "Repeatable-heavy maps (E4M8 lifts) are safe; W1-heavy E1/E2 maps are "
  "the risk. Audit rule: every seam crossing needs a repeatable return "
  "or a deliberate one-way commitment with corpse-drop cover.")
w("4. **Boss-end hardcoding** (§5): E1M8/E2M8/E3M8 have no exit special; "
  "merging them mid-Operation strands progression unless bossaction-style "
  "triggers replace the hardcoded ends. Keep boss maps as Op termini or "
  "virtual seams until that exists.")
w("5. **Teleport many-to-one + destination blocking:** 242 teleport lines "
  "→ 99 destinations; merged maps multiply arrivals at shared destinations "
  "and a blocked destination fails the teleport (ch04 §10). Monster-only "
  "teleports (E4M1/E4M7) must keep ignoring the player after renumbering.")
w("6. **Crusher-stop pairing:** 32 stops vs 20 crushers — a renumber/merge "
  "that separates a stop switch from its crusher creates an unstoppable "
  "crusher on a through-route. Keep crusher+stop in same tag namespace.")
w("7. **Secret denominator + secret-exit optionality:** secret exits "
  "(E1M3/E2M5/E3M6/E4M2) must stay optional/returnable (virtual seam "
  "hard-fail already in seam atlas); physically stitching a secret branch "
  "into the main line breaks both secrecy and the return path.")
w("8. **Damage-sector through-routes:** 360 damage sectors; a seam that "
  "routes backtracking through nukage without radsuit economy turns a "
  "one-way hazard into a softlock-by-attrition, especially with "
  "death-restarts-Operation. Check suit placement per merged Op (census "
  "powerups), not per original map.")
w("9. **Unknown/inert specials:** E2M7 special −1 and the 48 unused "
  "vanilla numbers must stay inert in VANILLA (ch04 §9/§14) — a decoder "
  "that masks −1 into Boom generalised or ID24 reserved space invents "
  "behaviour. Inertness tests per ch05 §10.")
w("10. **Tag-0 back-sector lines:** 798 lines act on the sector behind "
  "the line; any seam geometry edit that flips/removes the back sector "
  "silently retargets doors/scrollers. Seam edits must re-verify tag-0 "
  "lines at the boundary.")

w("\n## 7. Vanilla → Boom / MBF21 / ID24 mapping\n")
w("Sources: encyclopedia ch04 §9–§11, ch05 §2–§3, §5, §7.4–§7.5, §9 "
  "[verified there]. Exact Boom extended-special numbers are deliberately "
  "not re-tabulated from memory (ch05 §3 same rule) — audit against Doom "
  "Wiki \"Linedef type\" before encoding.\n")
w("| Vanilla (this census) | Boom | MBF21 | ID24 | UltraDooM rule |")
w("|---|---|---|---|---|")
w("| Specials 1–137, trigger in number (W/S/G/P × 1/R) | Regular types, unchanged | Inherited | Inherited (superset) | VANILLA baseline; undefined numbers inert |")
w("| Doors/lifts/floors/ceilings/crushers/stairs/locked doors, one number per parameter combo | Generalised 8192+ bit-fields: crushers 0x2F80–0x2FFF, stairs 0x3000–0x33FF, lifts 0x3400–0x37FF, locked doors 0x3800–0x3BFF, doors 0x3C00–0x3FFF, ceilings 0x4000–0x5FFF, floors 0x6000–0x7FFF (20,608 types) | Inherited | Inherited | Pure decoder function, BOOM+ only, exhaustive 20,608 decode audit |")
w("| Teleports 39/97/125/126 (fog, momentum zeroed) | + silent teleports, momentum-preserving teleports (extended <8192) | Inherited | Inherited | Silent/momentum variants BOOM-gated |")
w("| Scroll 48 (wall texture) | + scrolling floors/ceilings/walls, conveyors, friction, wind/current, property transfer (extended) | Inherited | + scroll-both-sidedefs 2082–2086 | Conveyor/friction are new physics — inertness test in VANILLA |")
w("| Sector specials 0–17 (light/damage/secret/timed door, mutually exclusive-ish) | Generalised sector bit-fields: bits 0–4 light, 5–6 damage, 7 secret, 8 friction, 9 pusher | + bit 12 alternate damage, bit 13 instant-death (monsters) | Inherited | BOOM bits BOOM-gated; bits 12/13 MBF21-gated, must not leak into BOOM |")
w("| Exits 11/51/52/124; boss ends hardcoded (666/667, death sector) | UMAPINFO bossaction (PrBoom+ origin) generalises boss triggers | UMAPINFO honoured MBF21+ [assumed policy ch05] | bossactionednum by editor number; reset-exits 2069–2074 (exit + inventory reset) | VANILLA: hardcoded exactly; reset-exit is the clean seam tool for key-strip decisions (§6.2) |")
w("| Music hardcoded per map | MUSINFO changers 14100–14164 (30-tic delay) | Inherited | Music-change specials 2057–2068 + 2087–2098 (immediate) | Seam music change = ID24 special or MUSINFO, never a vanilla number |")
w("| — (no equivalent) | — | DEHEXTRA ranges, parameterised codepointers | Floor/ceiling transforms 2048–2056; sector tinting 2075–2081; JSON lumps GAMECONF/SBARDEF/SKYDEFS/DEMOLOOP; things 36864–36917 | ID24-gated; presentation lumps never touch playsim |")
w("| Undefined vanilla numbers (48 unused in Ultimate Doom, §1) | Extended space <8192 above vanilla range | — | **Reserved 2048–4095 for id/affiliates; defined so far 2048–2098. Defining Sovereign specials in 2048–4095 violates ID24 spec** | **Allocate no Sovereign specials in 2048–4095** (ch05 §7.5/§9); Sovereign things 3100–3199, SOVEREIGN_EXTENDED only; any future Sovereign special allocated outside all reserved ranges and recorded in ch05 §9 before use |")
w("\nCensus relevance: everything actually used in Ultimate Doom "
  "(89 vanilla specials + 1 inert unknown, §1) is plain vanilla 1–137 — a VANILLA_STRICT engine "
  "needs no Boom/MBF21/ID24 machinery to run the campaign; the extended "
  "stack is purely for connective tissue / Sovereign content, behind "
  "compat gates with inertness tests (ch05 §10). D5 corpus still 0/8 — "
  "no demo-sync claim made here.")

w("\n## 8. Glenn calls\n")
w("1. Decoy locked doors E4M2/E4M3 under key carry-over: preserve decoy "
  "(strip keys at seam / reset-exit) or embrace opening? (§3, §6.2)")
w("2. Proven key-order/reachability pass (internal sector graph, "
  "aggregate-only output) — authorize or leave inventory-level? (§6)")
w("3. Boss-end maps E1M8/E2M8/E3M8: Op termini / virtual seams until "
  "bossaction exists, or spec bossaction now? (§5, §6.4)")
w("4. Tag renumbering scheme for physical stitches: per-former-map "
  "namespace offsets (budget §5) as standing seam rule?")

open(f"{D}/REPORT.md","w").write("\n".join(out)+"\n")
print("REPORT.md", os.path.getsize(f"{D}/REPORT.md"), "bytes")
