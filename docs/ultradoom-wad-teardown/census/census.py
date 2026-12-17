#!/usr/bin/env python3
"""
UltraDooM WAD census — aggregate statistics ONLY.

Route B clean-room tool: reads a WAD directory + map lumps and emits
per-map counts/totals. It NEVER emits coordinates, geometry, textures,
lump contents, or any asset data. Output is numbers a designer can use
for economy/difficulty curves, nothing that reconstructs a level.

Python 3 standard library only. No pip installs.

Usage:
  python3 census.py freedoom1.wad --out census-freedoom1
  python3 census.py DOOM.WAD DOOM2.WAD --out census-official
  python3 census.py --hash DOOM.WAD          # inventory: size + SHA-256

Writes <out>.csv (flat, one row per map) and <out>.json (full detail,
incl. per-monster-type counts by skill).

Sources for tables below:
  - Monster HP / thing numbers: ~/workspace/doom-encyclopedia/02-monsters.md
    sections 2.1, 2.2, 3 (labelled [verified] there, ID24 boss variants
    [assumed = Tyrant]).
  - Keys / health / armor / backpack / barrel thing numbers:
    03-weapons-and-items.md sections 2, 3, 5 (labelled [assumed] there).
  - Ammo amounts / caps: 03 section 2 [verified]; fuel 36914/36915 from
    02 section 3 [verified]. Weapon/ammo thing numbers not listed in
    ch03 are the standard documented vanilla editor numbers, labelled
    [assumed] here pending registry audit (ch03 section 8 sources).
  - Exits: 04-mechanics-and-specials.md section 9 lists 11, 51 (secret),
    52. Special 124 (W1 secret exit) is documented vanilla but is NOT
    listed in ch04; it is counted here and flagged in the summary.
  - Secret sector: sector special 9 (04 section 11 [verified]).
  - Thing flags: 1=easy skills, 2=medium, 4=hard, 8=ambush/deaf,
    16=multiplayer-only (standard documented vanilla flags).
"""
import argparse, csv, hashlib, json, os, re, struct, sys
from collections import Counter, OrderedDict

# thing# -> (name, HP)  [02-monsters.md 2.1/2.2/3]
MONSTERS = {
    3004: ("zombieman", 20), 9: ("shotgun_guy", 30), 3001: ("imp", 60),
    3002: ("demon", 150), 58: ("spectre", 150), 3006: ("lost_soul", 100),
    3005: ("cacodemon", 400), 3003: ("baron_of_hell", 1000),
    16: ("cyberdemon", 4000), 7: ("spider_mastermind", 3000),
    65: ("chaingunner", 70), 69: ("hell_knight", 500),
    66: ("revenant", 300), 67: ("mancubus", 600), 68: ("arachnotron", 500),
    71: ("pain_elemental", 400), 64: ("arch_vile", 700),
    84: ("wolfenstein_ss", 50), 72: ("commander_keen", 100),
    88: ("icon_of_sin_brain", 250),
    # ID24 / Legacy of Rust [02 section 3]; stored signed in lumps,
    # normalised to unsigned by norm_type() below.
    36864: ("ghoul", 50), 36865: ("banshee", 100),
    36866: ("mindweaver", 500), 36867: ("shocktrooper", 100),
    36868: ("vassago", 1000), 36869: ("tyrant", 1000),
    36870: ("tyrant_boss1", 1000), 36871: ("tyrant_boss2", 1000),
}
NONCOMBAT_MONSTERS = {72, 88}          # Keen effigy, Icon brain [02 2.2]
KEYS = {5: "blue_card", 6: "yellow_card", 13: "red_card",
        38: "red_skull", 39: "yellow_skull", 40: "blue_skull"}  # [03 s5]
WEAPONS = {2001: "shotgun", 2002: "chaingun", 2003: "rocket_launcher",
           2004: "plasma_gun", 2005: "chainsaw", 2006: "bfg9000",
           82: "super_shotgun", 36916: "calamity_blade",
           36917: "incinerator"}       # ID24 numbers [03 s1.1 verified]
# thing# -> (category, units granted)  amounts [03 s2 verified]
AMMO = {2007: ("bullets", 10), 2048: ("bullets", 50),
        2008: ("shells", 4), 2049: ("shells", 20),
        2010: ("rockets", 1), 2046: ("rockets", 5),
        2047: ("cells", 20), 17: ("cells", 100),
        36914: ("fuel", 10), 36915: ("fuel", 50)}
HEALTH = {2014: ("health_bonus", 1), 2011: ("stimpack", 10),
          2012: ("medikit", 25), 2013: ("soulsphere", 100)}  # [03 s3]
ARMOR = {2015: "armor_bonus", 2018: "green_armor", 2019: "blue_armor"}
POWERUPS = {83: "megasphere", 2022: "invulnerability",
            2023: "berserk", 2024: "blur_artifact", 2025: "radsuit",
            2026: "computer_map", 2045: "light_visor", 8: "backpack"}
BARREL = 2035                            # [03 s5]
EXIT_NORMAL = {11: "S1_exit", 52: "W1_exit"}
EXIT_SECRET = {51: "S1_secret_exit", 124: "W1_secret_exit"}  # 124: see docstring

MAP_RE = re.compile(r"^(E\dM\d|MAP\d\d|LEVEL\d\d)$")
MAP_LUMPS = {"THINGS", "LINEDEFS", "SIDEDEFS", "VERTEXES", "SEGS",
             "SSECTORS", "NODES", "SECTORS", "REJECT", "BLOCKMAP",
             "BEHAVIOR", "SCRIPTS", "TEXTMAP", "ZNODES", "GL_VERT",
             "GL_SEGS", "GL_SSECT", "GL_NODES", "DIALOGUE", "ENDMAP"}
# vanilla record sizes (bytes)
REC = {"THINGS": 10, "LINEDEFS": 14, "SIDEDEFS": 30,
       "VERTEXES": 4, "SECTORS": 26}


def norm_type(t):
    """Thing type is signed int16 in the lump; ID24 types 36864+ wrap
    negative. Normalise to unsigned editor number."""
    return t + 65536 if t < 0 else t


def read_wad(path):
    with open(path, "rb") as f:
        data = f.read()
    if len(data) < 12 or data[:4] not in (b"IWAD", b"PWAD"):
        raise ValueError(f"{path}: not an IWAD/PWAD (magic {data[:4]!r})")
    kind = data[:4].decode("ascii")
    numlumps, diroff = struct.unpack_from("<ii", data, 4)
    lumps = []
    for i in range(numlumps):
        off, size = struct.unpack_from("<ii", data, diroff + i * 16)
        name = data[diroff + i * 16 + 8: diroff + i * 16 + 16]
        name = name.split(b"\x00")[0].decode("ascii", "replace").upper()
        lumps.append((name, off, size))
    return kind, data, lumps


def lump_bytes(data, entry):
    _, off, size = entry
    return data[off:off + size]


def census_map(name, lumps, data):
    """lumps: OrderedDict lump-name -> (name,off,size) for this map."""
    row = OrderedDict()
    row["map"] = name
    sizes = {k: v[2] for k, v in lumps.items()}
    row["lumps_present"] = ";".join(sorted(sizes))
    row["udmf_textmap"] = int("TEXTMAP" in sizes)
    for lump in ("SECTORS", "LINEDEFS", "SIDEDEFS", "VERTEXES", "THINGS"):
        n = sizes.get(lump, 0) // REC[lump] if lump in sizes else 0
        row[lump.lower()] = n
        if lump in sizes and sizes[lump] % REC[lump]:
            row[lump.lower() + "_remainder_bytes"] = sizes[lump] % REC[lump]
    row["reject_bytes"] = sizes.get("REJECT", 0)
    row["reject_present"] = int("REJECT" in sizes)
    row["blockmap_bytes"] = sizes.get("BLOCKMAP", 0)
    row["blockmap_present"] = int("BLOCKMAP" in sizes)
    row["behavior_present"] = int("BEHAVIOR" in sizes)  # Hexen-format marker

    # --- sectors: secret count (special 9). No heights/textures emitted.
    secrets = 0
    if "SECTORS" in lumps:
        raw = lump_bytes(data, lumps["SECTORS"])
        for i in range(0, len(raw) - 25, 26):
            special = struct.unpack_from("<h", raw, i + 22)[0]
            if special == 9:
                secrets += 1
    row["secrets"] = secrets

    # --- linedefs: exit specials only. No vertices/tags emitted.
    exits = Counter()
    if "LINEDEFS" in lumps:
        raw = lump_bytes(data, lumps["LINEDEFS"])
        for i in range(0, len(raw) - 13, 14):
            special = struct.unpack_from("<h", raw, i + 6)[0]
            if special in EXIT_NORMAL:
                exits[EXIT_NORMAL[special]] += 1
            elif special in EXIT_SECRET:
                exits[EXIT_SECRET[special]] += 1
    row["exit_normal_lines"] = sum(exits[k] for k in EXIT_NORMAL.values())
    row["exit_secret_lines"] = sum(exits[k] for k in EXIT_SECRET.values())
    row["exit_detail"] = ";".join(f"{k}={v}" for k, v in sorted(exits.items()))

    # --- things: type+flags only. Coordinates/angles are read past,
    # never stored or emitted.
    things = []
    if "THINGS" in lumps:
        raw = lump_bytes(data, lumps["THINGS"])
        for i in range(0, len(raw) - 9, 10):
            # bytes 0-5 = x,y,angle (skipped by design); 6-7 type, 8-9 flags
            t, flags = struct.unpack_from("<hH", raw, i + 6)
            things.append((norm_type(t), flags))

    # skill buckets: single-player = not multiplayer-only (flag 16)
    def in_skill(flags, bit):
        return bool(flags & bit) and not (flags & 16)

    detail = {"monsters_by_type": {}, "weapons": {}, "ammo_pickups": {},
              "health_pickups": {}, "armor_pickups": {}, "powerups": {},
              "keys": {}}
    for skill, bit in (("easy", 1), ("medium", 2), ("hard", 4)):
        mons = [(t, f) for t, f in things
                if t in MONSTERS and in_skill(f, bit)]
        row[f"monsters_{skill}"] = len(mons)
        row[f"monsters_combat_{skill}"] = sum(
            1 for t, _ in mons if t not in NONCOMBAT_MONSTERS)
        row[f"monster_hp_{skill}"] = sum(MONSTERS[t][1] for t, _ in mons)
        row[f"monster_hp_combat_{skill}"] = sum(
            MONSTERS[t][1] for t, _ in mons if t not in NONCOMBAT_MONSTERS)
        by_type = Counter(MONSTERS[t][0] for t, _ in mons)
        detail["monsters_by_type"][skill] = dict(sorted(by_type.items()))
    row["monsters_mp_only"] = sum(
        1 for t, f in things if t in MONSTERS and (f & 16))
    row["monsters_ambush_hard"] = sum(
        1 for t, f in things
        if t in MONSTERS and in_skill(f, 4) and (f & 8))
    row["things_mp_only"] = sum(1 for _, f in things if f & 16)
    row["player_starts"] = sum(1 for t, _ in things if t in (1, 2, 3, 4))
    row["dm_starts"] = sum(1 for t, _ in things if t == 11)
    row["barrels"] = sum(1 for t, f in things
                         if t == BARREL and not (f & 16))

    # pickups: counted single-player, all skills combined + hard-skill
    # view (pickup skill flags matter for economy on UV).
    def pickup_counts(table, names=None):
        allc, hardc = Counter(), Counter()
        for t, f in things:
            if t in table and not (f & 16):
                key = names(t) if names else table[t]
                allc[key] += 1
                if f & 4:
                    hardc[key] += 1
        return allc, hardc

    keys_all, keys_hard = pickup_counts(KEYS)
    row["keys_total"] = sum(keys_all.values())
    row["keys_present"] = ";".join(
        f"{k}={v}" for k, v in sorted(keys_all.items()))
    detail["keys"] = dict(sorted(keys_all.items()))
    detail["keys_hard"] = dict(sorted(keys_hard.items()))

    weap_all, weap_hard = pickup_counts(WEAPONS)
    row["weapons_total"] = sum(weap_all.values())
    row["weapons_present"] = ";".join(
        f"{k}={v}" for k, v in sorted(weap_all.items()))
    detail["weapons"] = dict(sorted(weap_all.items()))
    detail["weapons_hard"] = dict(sorted(weap_hard.items()))

    ammo_units, ammo_units_hard = Counter(), Counter()
    ammo_pickups = Counter()
    for t, f in things:
        if t in AMMO and not (f & 16):
            cat, units = AMMO[t]
            ammo_pickups[cat] += 1
            ammo_units[cat] += units
            if f & 4:
                ammo_units_hard[cat] += units
    for cat in ("bullets", "shells", "rockets", "cells", "fuel"):
        row[f"ammo_{cat}_units"] = ammo_units.get(cat, 0)
        row[f"ammo_{cat}_units_hard"] = ammo_units_hard.get(cat, 0)
    detail["ammo_pickups"] = dict(sorted(ammo_pickups.items()))

    health_pts = health_pts_hard = 0
    health_pickups = Counter()
    for t, f in things:
        if t in HEALTH and not (f & 16):
            nm, pts = HEALTH[t]
            health_pickups[nm] += 1
            health_pts += pts
            if f & 4:
                health_pts_hard += pts
    row["health_points_placed"] = health_pts
    row["health_points_hard"] = health_pts_hard
    detail["health_pickups"] = dict(sorted(health_pickups.items()))

    armor_all, _ = pickup_counts(ARMOR)
    row["armor_pickups_total"] = sum(armor_all.values())
    detail["armor_pickups"] = dict(sorted(armor_all.items()))
    pow_all, _ = pickup_counts(POWERUPS)
    row["powerups_total"] = sum(pow_all.values())
    row["powerups_present"] = ";".join(
        f"{k}={v}" for k, v in sorted(pow_all.items()))
    detail["powerups"] = dict(sorted(pow_all.items()))

    # economy ratios (hard skill): HP per placed shell/cell etc. are in
    # the summary; raw ratio kept here for sorting.
    hp_hard = row["monster_hp_combat_hard"]
    row["hp_per_health_point_hard"] = (
        round(hp_hard / health_pts_hard, 3) if health_pts_hard else "")
    return row, detail


def census_wad(path):
    kind, data, lumps = read_wad(path)
    maps = []          # (marker_name, OrderedDict of map lumps)
    current = None
    for entry in lumps:
        name = entry[0]
        if MAP_RE.match(name):
            current = (name, OrderedDict())
            maps.append(current)
        elif current is not None and name in MAP_LUMPS:
            # first occurrence wins (GL lumps etc. kept by name)
            current[1].setdefault(name, entry)
            if name == "ENDMAP":
                current = None
        else:
            current = None
    rows = []
    for marker, mlumps in maps:
        row, detail = census_map(marker, mlumps, data)
        row2 = OrderedDict()
        row2["wad"] = os.path.basename(path)
        row2["wad_kind"] = kind
        row2.update(row)
        row2["_detail"] = detail
        rows.append(row2)
    return kind, rows


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[1])
    ap.add_argument("wads", nargs="+", help="WAD file(s) to census")
    ap.add_argument("--out", default="census",
                    help="output prefix (writes <out>.csv and <out>.json)")
    ap.add_argument("--hash", action="store_true",
                    help="print size + SHA-256 inventory lines and exit")
    args = ap.parse_args(argv)

    if args.hash:
        for p in args.wads:
            h = hashlib.sha256()
            with open(p, "rb") as f:
                for chunk in iter(lambda: f.read(1 << 20), b""):
                    h.update(chunk)
            print(f"{os.path.basename(p)}\t{os.path.getsize(p)}\t{h.hexdigest()}")
        return 0

    all_rows = []
    for p in args.wads:
        kind, rows = census_wad(p)
        print(f"{p}: {kind}, {len(rows)} maps")
        all_rows.extend(rows)

    fieldnames = []
    for r in all_rows:
        for k in r:
            if k != "_detail" and k not in fieldnames:
                fieldnames.append(k)
    with open(args.out + ".csv", "w", newline="") as f:
        w = csv.DictWriter(f, fieldnames=fieldnames)
        w.writeheader()
        for r in all_rows:
            w.writerow({k: r.get(k, "") for k in fieldnames})
    with open(args.out + ".json", "w") as f:
        json.dump(all_rows, f, indent=1)
    print(f"wrote {args.out}.csv ({len(all_rows)} rows) and {args.out}.json")
    return 0


if __name__ == "__main__":
    sys.exit(main())
