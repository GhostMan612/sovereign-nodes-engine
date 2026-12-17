#!/usr/bin/env python3
"""Generate CENSUS-SUMMARY.md from census-freedoom{1,2}.json (aggregate only)."""
import json, os
from collections import Counter

HERE = os.path.dirname(os.path.abspath(__file__))


def load(name):
    with open(os.path.join(HERE, name)) as f:
        return json.load(f)


def totals(rows):
    keys = ["sectors", "linedefs", "sidedefs", "vertexes", "things",
            "secrets", "monsters_easy", "monsters_medium", "monsters_hard",
            "monster_hp_easy", "monster_hp_medium", "monster_hp_hard",
            "keys_total", "weapons_total", "barrels",
            "ammo_bullets_units", "ammo_shells_units", "ammo_rockets_units",
            "ammo_cells_units", "health_points_placed",
            "exit_normal_lines", "exit_secret_lines"]
    return {k: sum(r[k] for r in rows) for k in keys}


def fmt(n):
    return f"{n:,}"


def main():
    f1, f2 = load("census-freedoom1.json"), load("census-freedoom2.json")
    out = []
    out.append("# WAD Census Summary — Freedoom 0.13.0 [verified]\n")
    out.append("Generated 16 Dec 2026 by `census.py` + `make_summary.py` in this "
               "folder. Aggregate numbers only: no coordinates, geometry, "
               "textures, or lump contents anywhere in these outputs "
               "(Route B clean-room). Freedoom is the free-asset test IWAD "
               "set, **not** campaign content — these curves calibrate the "
               "tool and give economy baselines; official-map numbers stay "
               "`pending-inventory` in `OFFICIAL-196-SKELETON.csv` until "
               "Glenn runs the same script on his laptop WADs (README.md).\n")
    out.append("Inputs [verified]: `freedoom1.wad` 28,795,076 bytes "
               "SHA-256 `7323bcc168c5a45ff10749b339960e98314740a734c30d4b9f3337001f9e703d`; "
               "`freedoom2.wad` 28,787,748 bytes SHA-256 "
               "`a8772e088847032510d97ba2312406a6998f21cbab44d4ff10696faa9c0ecd4b` "
               "(both IWAD, from `~/workspace/m12-work/freedoom/freedoom-0.13.0/`).\n")
    out.append("**Official WAD presence [verified]: none readable on this VM.** "
               "Bounded `find ~/workspace -maxdepth 4 -iname '*.wad'` "
               "(16 Dec 2026) found only Freedoom copies, Sovereign Nodes "
               "test maps, a synthetic test WAD, and UD01 — no DOOM.WAD, "
               "DOOM2.WAD, PLUTONIA.WAD, TNT.WAD, SIGIL*.WAD, NERVE.WAD, "
               "ID1*.WAD, or Master Level WADs. No official per-map stats "
               "are invented anywhere in this lane.\n")

    for label, rows in (("Freedoom Phase 1 (freedoom1.wad)", f1),
                        ("Freedoom Phase 2 (freedoom2.wad)", f2)):
        t = totals(rows)
        out.append(f"## {label} — {len(rows)} maps\n")
        out.append("| Metric | Total | Per-map avg |")
        out.append("|---|---:|---:|")
        for k in ("sectors", "linedefs", "sidedefs", "vertexes", "things",
                  "secrets", "keys_total", "weapons_total", "barrels",
                  "exit_normal_lines", "exit_secret_lines"):
            out.append(f"| {k} | {fmt(t[k])} | {t[k]/len(rows):.1f} |")
        out.append("")
        out.append("| Skill (single-player) | Monsters | Monster HP | HP/map |")
        out.append("|---|---:|---:|---:|")
        for s in ("easy", "medium", "hard"):
            out.append(f"| {s} | {fmt(t['monsters_'+s])} | "
                       f"{fmt(t['monster_hp_'+s])} | "
                       f"{t['monster_hp_'+s]/len(rows):.0f} |")
        out.append("")
        out.append(f"Placed economy (all skills, single-player): "
                   f"{fmt(t['ammo_bullets_units'])} bullets, "
                   f"{fmt(t['ammo_shells_units'])} shells, "
                   f"{fmt(t['ammo_rockets_units'])} rockets, "
                   f"{fmt(t['ammo_cells_units'])} cells, "
                   f"{fmt(t['health_points_placed'])} health points. "
                   f"Hard-skill monster HP per placed health point: "
                   f"{t['monster_hp_hard']/t['health_points_placed']:.1f}.\n")
        # extremes
        for metric in ("sectors", "linedefs", "things", "monster_hp_hard",
                       "secrets"):
            hi = max(rows, key=lambda r: r[metric])
            lo = min(rows, key=lambda r: r[metric])
            out.append(f"- {metric}: biggest {hi['map']} ({fmt(hi[metric])}), "
                       f"smallest {lo['map']} ({fmt(lo[metric])})")
        out.append("")
        # monster mix hard
        mix = Counter()
        for r in rows:
            mix.update(r["_detail"]["monsters_by_type"]["hard"])
        out.append("Hard-skill monster mix: " + ", ".join(
            f"{k} {fmt(v)}" for k, v in mix.most_common()) + ".\n")

    # per-episode aggregates for phase 1
    out.append("## Freedoom Phase 1 per-episode aggregates\n")
    out.append("| Episode | Maps | Sectors | Things | Secrets | "
               "Monsters (hard) | HP (hard) | Health placed |")
    out.append("|---|---:|---:|---:|---:|---:|---:|---:|")
    for ep in ("E1", "E2", "E3", "E4"):
        rows = [r for r in f1 if r["map"].startswith(ep)]
        t = totals(rows)
        out.append(f"| {ep} | {len(rows)} | {fmt(t['sectors'])} | "
                   f"{fmt(t['things'])} | {t['secrets']} | "
                   f"{fmt(t['monsters_hard'])} | {fmt(t['monster_hp_hard'])} | "
                   f"{fmt(t['health_points_placed'])} |")
    out.append("")
    out.append("## Freedoom Phase 2 act bands (MAP01-11 / 12-20 / 21-30 / 31-32)\n")
    out.append("| Band | Maps | Sectors | Things | Secrets | "
               "Monsters (hard) | HP (hard) | Health placed |")
    out.append("|---|---:|---:|---:|---:|---:|---:|---:|")
    for label, lo, hi in (("MAP01-11", 1, 11), ("MAP12-20", 12, 20),
                          ("MAP21-30", 21, 30), ("MAP31-32 secret", 31, 32)):
        rows = [r for r in f2 if lo <= int(r["map"][3:]) <= hi]
        t = totals(rows)
        out.append(f"| {label} | {len(rows)} | {fmt(t['sectors'])} | "
                   f"{fmt(t['things'])} | {t['secrets']} | "
                   f"{fmt(t['monsters_hard'])} | {fmt(t['monster_hp_hard'])} | "
                   f"{fmt(t['health_points_placed'])} |")
    out.append("")

    out.append("## Economy curve — monster HP (hard) vs placed health/ammo, per map\n")
    out.append("Full per-map numbers are in the CSVs; the shape to read: "
               "HP/map climbs across episodes/acts while health placed "
               "stays flatter, so HP-per-health-point is the difficulty "
               "pressure gauge. Extremes of that ratio:\n")
    for label, rows in (("Phase 1", f1), ("Phase 2", f2)):
        rated = [r for r in rows if r["hp_per_health_point_hard"] != ""]
        hi = max(rated, key=lambda r: r["hp_per_health_point_hard"])
        lo = min(rated, key=lambda r: r["hp_per_health_point_hard"])
        out.append(f"- {label}: tightest {hi['map']} "
                   f"({hi['hp_per_health_point_hard']} HP/health-pt, "
                   f"{fmt(hi['monster_hp_combat_hard'])} HP vs "
                   f"{hi['health_points_hard']} health), loosest {lo['map']} "
                   f"({lo['hp_per_health_point_hard']} HP/health-pt).")
    out.append("")
    out.append("## Method and limits\n")
    out.append("- Parser: WAD header + lump directory; map marker lumps "
               "(E\\dM\\d / MAP\\d\\d / LEVEL\\d\\d) followed by THINGS / "
               "LINEDEFS / SIDEDEFS / VERTEXES / SECTORS / REJECT / "
               "BLOCKMAP. Counts = lump size / vanilla record size "
               "(10/14/30/4/26 bytes). Thing coordinates/angles and "
               "linedef vertices/tags are never read into output.\n"
               "- Skills: thing flags 1 easy / 2 medium / 4 hard; "
               "multiplayer-only (16) excluded from single-player counts "
               "and reported separately; ambush (8) counted on hard.\n"
               "- Monster HP table: encyclopedia ch02 sections 2.1/2.2/3 "
               "[verified there; ID24 Tyrant boss variants assumed = "
               "Tyrant]. Keen (72) and Icon brain (88) are in monster "
               "totals and also split out via `monsters_combat_*` / "
               "`monster_hp_combat_*`. No monster type encountered lacked "
               "an HP entry in Freedoom; unknown types would be excluded "
               "from HP, never guessed.\n"
               "- Secrets = sectors with special 9 (ch04 section 11). "
               "Boom-generalised sector specials are not decoded.\n"
               "- Exits: linedef specials 11/52 normal, 51/124 secret. "
               "Ch04 section 9 lists 11, 51, 52 only — 124 (W1 secret "
               "exit, documented vanilla) is counted and flagged here as "
               "the one place this tool goes beyond ch04.\n"
               "- Keys/health/armor/backpack/barrel thing numbers from "
               "ch03 [assumed there]; weapon/ammo thing numbers are "
               "standard documented vanilla editor numbers [assumed, "
               "ch03 does not list them]; ammo/health amounts from ch03 "
               "sections 2-3. Placed economy excludes monster drops "
               "(former humans drop clip/shotgun/chaingun, ch02) and "
               "weapon-pickup contents, and excludes skill 1/5 ammo "
               "doubling — it is placed-pickup economy only.\n"
               "- UDMF (TEXTMAP) and Hexen-format (BEHAVIOR) maps are "
               "detected and flagged (`udmf_textmap`, `behavior_present`) "
               "but their things/linedefs are not parsed in this version; "
               "Freedoom 0.13.0 maps are vanilla-format (all flags 0 "
               "[verified in CSV]).\n"
               "- REJECT/BLOCKMAP: presence + byte size only.\n"
               "- Freedoom maps are original free maps shaped like "
               "Doom/Doom II slots; their numbers do NOT describe the "
               "official maps in the same slots.\n")
    with open(os.path.join(HERE, "CENSUS-SUMMARY.md"), "w") as f:
        f.write("\n".join(out) + "\n")
    print("wrote CENSUS-SUMMARY.md")


if __name__ == "__main__":
    main()
