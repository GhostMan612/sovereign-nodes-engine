#!/usr/bin/env python3
"""
Team B — Things / Economy / Director census for UltraDooM.

Route B clean-room, aggregate statistics ONLY.
Reads DOOM.WAD (Ultimate v1.9ud, wad-vault-local, chmod 600) and emits
per-map / per-type counts, economy curves, director budgets, anchor
criteria, elite plan and corpse-drop tuning tables.

What is read from each map lump:
  THINGS   : editor type + flags only (bytes 6..9 of each 10-byte record).
             Position/angle bytes are never unpacked, stored or emitted.
  SECTORS  : special field only (secret count, special 9).
  LINEDEFS : special field only (exit-line counts).
  Lump sizes for sector/linedef/sidedef/vertex/thing record counts.
No geometry, textures, lump payloads or assets are emitted. Ever.

Usage:
  python3 thing_census.py [--wad PATH] [--out DIR]
Defaults: wad ~/workspace/wad-vault-local/DOOM.WAD
          out <script dir>/../data
Cross-checks totals against ../../census/census-doom.csv if present.
Stdlib only.
"""
import argparse, csv, hashlib, json, math, os, re, struct, sys
from collections import Counter, OrderedDict

EXPECTED_SIZE = 12408292
EXPECTED_SHA256 = "6fdf361847b46228cfebd9f3af09cd844282ac75f3edbb61ca4cb27103ce2e7f"
EXPECTED_MD5 = "c4fe9fd920207691a9f493668e0a2083"

# ---------------------------------------------------------------- tables
# Monster: type -> (name, hp, role, director_points, drop_ammo, drop_units)
# HP/roles: encyclopedia 02-monsters.md 2.1 [verified there].
# Director points: Team B proposal [assumed], boss = separate (None).
MONSTERS = {
    3004: ("zombieman",        20,   "hitscan",    1,  "bullets", 5),
    9:    ("shotgun_guy",      30,   "hitscan",    2,  "shells",  4),
    3001: ("imp",              60,   "projectile", 2,  None, 0),
    3002: ("demon",            150,  "melee",      4,  None, 0),
    58:   ("spectre",          150,  "melee",      5,  None, 0),
    3006: ("lost_soul",        100,  "flyer_melee",3,  None, 0),
    3005: ("cacodemon",        400,  "flyer_projectile", 8, None, 0),
    3003: ("baron_of_hell",    1000, "heavy_projectile", 16, None, 0),
    16:   ("cyberdemon",       4000, "boss",       None, None, 0),
    7:    ("spider_mastermind",3000, "boss_hitscan", None, None, 0),
}
WEAPONS = {2001: "shotgun", 2002: "chaingun", 2003: "rocket_launcher",
           2004: "plasma_gun", 2005: "chainsaw", 2006: "bfg9000"}
# ammo inside a placed weapon pickup [encyclopedia 03 s1, verified in part]
WEAPON_CONTENTS = {"shotgun": ("shells", 8), "chaingun": ("bullets", 20),
                   "rocket_launcher": ("rockets", 2), "plasma_gun": ("cells", 40),
                   "bfg9000": ("cells", 40), "chainsaw": (None, 0)}
AMMO = {2007: ("bullets", 10), 2048: ("bullets", 50),
        2008: ("shells", 4), 2049: ("shells", 20),
        2010: ("rockets", 1), 2046: ("rockets", 5),
        2047: ("cells", 20), 17: ("cells", 100)}
HEALTH = {2014: ("health_bonus", 1), 2011: ("stimpack", 10),
          2012: ("medikit", 25), 2013: ("soulsphere", 100)}
ARMOR = {2015: ("armor_bonus", 1), 2018: ("green_armor", 100),
         2019: ("blue_armor", 200)}  # green/blue SET to value, not additive
POWERUPS = {83: "megasphere", 2022: "invulnerability", 2023: "berserk",
            2024: "blur_artifact", 2025: "radsuit", 2026: "computer_map",
            2045: "light_visor", 8: "backpack"}
KEYS = {5: "blue_card", 6: "yellow_card", 13: "red_card",
        38: "red_skull", 39: "yellow_skull", 40: "blue_skull"}
BARREL = 2035
STARTS = {1: "player1_start", 2: "player2_start", 3: "player3_start",
          4: "player4_start", 11: "dm_start", 14: "teleport_dest"}
# Expected-damage model [assumed, sensitivity in report]:
# avg damage per ammo unit x connect efficiency.
DMG = {"bullets": (10.0, 0.85), "shells": (70.0, 0.55),
       "rockets": (110.0, 0.70), "cells": (22.5, 0.80)}
# bullets 5-15 avg10; shell 7 pellets x avg10; rocket direct avg90+splash
# allowance 20; cell plasma 5-40 avg22.5 (BFG use is far more efficient
# per cell in crowds, far less vs single targets -- flagged in report).

MAP_NAMES = {
 "E1M1":"Hangar","E1M2":"Nuclear Plant","E1M3":"Toxin Refinery",
 "E1M4":"Command Control","E1M5":"Phobos Lab","E1M6":"Central Processing",
 "E1M7":"Computer Station","E1M8":"Phobos Anomaly","E1M9":"Military Base",
 "E2M1":"Deimos Anomaly","E2M2":"Containment Area","E2M3":"Refinery",
 "E2M4":"Deimos Lab","E2M5":"Command Center","E2M6":"Halls of the Damned",
 "E2M7":"Spawning Vats","E2M8":"Tower of Babel","E2M9":"Fortress of Mystery",
 "E3M1":"Hell Keep","E3M2":"Slough of Despair","E3M3":"Pandemonium",
 "E3M4":"House of Pain","E3M5":"Unholy Cathedral","E3M6":"Mt. Erebus",
 "E3M7":"Limbo","E3M8":"Dis","E3M9":"Warrens",
 "E4M1":"Hell Beneath","E4M2":"Perfect Hatred","E4M3":"Sever the Wicked",
 "E4M4":"Unruly Evil","E4M5":"They Will Repent","E4M6":"Against Thee Wickedly",
 "E4M7":"And Hell Followed","E4M8":"Unto the Cruel","E4M9":"Fear",
}
# Operations v2 splits (OPERATIONS-MASTER-PLAN.md s2). Op6 is partial here:
# E4M7-E4M8 from DOOM.WAD, remainder is SIGIL (not in this census).
OPS = OrderedDict([
 (1, ["E1M1","E1M2","E1M3","E1M9","E1M4","E1M5"]),
 (2, ["E1M6","E1M7","E1M8","E2M1","E2M2","E2M3","E2M4"]),
 (3, ["E2M5","E2M9","E2M6","E2M7","E2M8","E3M1","E3M2"]),
 (4, ["E3M3","E3M4","E3M5","E3M6","E3M9","E3M7","E3M8"]),
 (5, ["E4M1","E4M2","E4M9","E4M3","E4M4","E4M5","E4M6"]),
 (6, ["E4M7","E4M8"]),  # partial: + SIGIL E5M1-E5M4 when that WAD lands
])
OP_NAMES = {1:"Phobos Incursion",2:"Anomaly Crossing",3:"Tower and the Fall",
            4:"Inferno",5:"Thy Flesh: Vengeance",6:"Baphomet's Interception (partial)"}
CAMPAIGN = [m for op in OPS.values() for m in op]          # 36, secret in-sequence
OP_OF = {m: op for op, ms in OPS.items() for m in ms}
POS_OF = {m: i + 1 for ms in OPS.values() for i, m in enumerate(ms)}
SECRET_MAPS = {"E1M9","E2M9","E3M9","E4M9"}

def category(t):
    if t in MONSTERS: return "monster"
    if t in WEAPONS: return "weapon"
    if t in AMMO: return "ammo"
    if t in HEALTH: return "health"
    if t in ARMOR: return "armor"
    if t in POWERUPS: return "powerup"
    if t in KEYS: return "key"
    if t == BARREL: return "barrel"
    if t in STARTS: return "start_or_dest"
    return "decor_obstacle"   # generic by design: registry names unverified

def thing_name(t):
    if t in MONSTERS: return MONSTERS[t][0]
    if t in WEAPONS: return WEAPONS[t]
    if t in AMMO: return f"ammo_{AMMO[t][0]}_{AMMO[t][1]}"
    if t in HEALTH: return HEALTH[t][0]
    if t in ARMOR: return ARMOR[t][0]
    if t in POWERUPS: return POWERUPS[t]
    if t in KEYS: return KEYS[t]
    if t == BARREL: return "exploding_barrel"
    if t in STARTS: return STARTS[t]
    return f"decor_type_{t}"

# ---------------------------------------------------------------- wad read
MAP_RE = re.compile(r"^E\dM\d$")
MAP_LUMPS = {"THINGS","LINEDEFS","SIDEDEFS","VERTEXES","SECTORS","REJECT",
             "BLOCKMAP","SEGS","SSECTORS","NODES"}  # last three: sizes only, never parsed
REC = {"THINGS":10,"LINEDEFS":14,"SIDEDEFS":30,"VERTEXES":4,"SECTORS":26}

def read_wad(path):
    with open(path, "rb") as f:
        data = f.read()
    if data[:4] not in (b"IWAD", b"PWAD"):
        raise ValueError("not a WAD")
    numlumps, diroff = struct.unpack_from("<ii", data, 4)
    lumps = []
    for i in range(numlumps):
        off, size = struct.unpack_from("<ii", data, diroff + i * 16)
        name = data[diroff+i*16+8:diroff+i*16+16].split(b"\x00")[0]
        lumps.append((name.decode("ascii","replace").upper(), off, size))
    maps, current = [], None
    for entry in lumps:
        if MAP_RE.match(entry[0]):
            current = (entry[0], OrderedDict()); maps.append(current)
        elif current is not None and entry[0] in MAP_LUMPS:
            current[1].setdefault(entry[0], entry)
        else:
            current = None
    return data, lumps, maps

def census_map(data, mlumps):
    sizes = {k: v[2] for k, v in mlumps.items()}
    counts = {k.lower(): sizes.get(k, 0) // REC[k] for k in REC}
    secrets = 0
    if "SECTORS" in mlumps:
        _, off, size = mlumps["SECTORS"]; raw = data[off:off+size]
        for i in range(0, len(raw) - 25, 26):
            if struct.unpack_from("<h", raw, i + 22)[0] == 9:
                secrets += 1
    exits = Counter()
    if "LINEDEFS" in mlumps:
        _, off, size = mlumps["LINEDEFS"]; raw = data[off:off+size]
        for i in range(0, len(raw) - 13, 14):
            s = struct.unpack_from("<h", raw, i + 6)[0]
            if s in (11, 52): exits["normal"] += 1
            elif s in (51, 124): exits["secret"] += 1
    things = []  # (type, flags) ONLY
    if "THINGS" in mlumps:
        _, off, size = mlumps["THINGS"]; raw = data[off:off+size]
        for i in range(0, len(raw) - 9, 10):
            t, flags = struct.unpack_from("<hH", raw, i + 6)
            things.append((t + 65536 if t < 0 else t, flags))
    return counts, secrets, exits, things

def in_skill(flags, bit):
    return bool(flags & bit) and not (flags & 16)

SKILLS = (("easy", 1), ("medium", 2), ("hard", 4))  # skills 1-2 / 3 / 4-5

def r3(x): return round(x, 3) if isinstance(x, float) else x

# ---------------------------------------------------------------- main
def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--wad", default=os.path.expanduser(
        "~/workspace/wad-vault-local/DOOM.WAD"))
    ap.add_argument("--out", default=os.path.join(
        os.path.dirname(os.path.abspath(__file__)), "..", "data"))
    args = ap.parse_args()
    out = os.path.normpath(args.out); os.makedirs(out, exist_ok=True)

    raw = open(args.wad, "rb").read()
    sha = hashlib.sha256(raw).hexdigest(); md5 = hashlib.md5(raw).hexdigest()
    assert len(raw) == EXPECTED_SIZE, f"size {len(raw)} != {EXPECTED_SIZE}"
    assert sha == EXPECTED_SHA256, "sha256 mismatch"
    assert md5 == EXPECTED_MD5, "md5 mismatch"
    mode = oct(os.stat(args.wad).st_mode & 0o777)
    data, lumps, maps = read_wad(args.wad)
    assert len(maps) == 36, f"{len(maps)} maps"
    assert [m for m, _ in maps] == [f"E{e}M{m}" for e in range(1,5)
                                    for m in range(1,10)]

    per_map = {}   # map -> dict of aggregates
    type_rows = [] # long census by type/skill
    for name, mlumps in maps:
        counts, secrets, exits, things = census_map(data, mlumps)
        d = {"map": name, "map_name": MAP_NAMES[name], "episode": name[:2],
             "op": OP_OF[name], "op_name": OP_NAMES[OP_OF[name]],
             "op_position": POS_OF[name],
             "campaign_index": CAMPAIGN.index(name) + 1,
             "is_secret_map": int(name in SECRET_MAPS),
             "secrets": secrets, "exit_normal_lines": exits["normal"],
             "exit_secret_lines": exits["secret"], **counts}
        # ---- thing census by type x skill (long rows)
        by_type = {}
        for t, f in things:
            b = by_type.setdefault(t, Counter())
            b["total_records"] += 1
            if f & 16: b["mp_only"] += 1
            else:
                for sk, bit in SKILLS:
                    if f & bit: b[sk] += 1
                if not (f & 7): b["no_skill_flag_sp"] += 1
                if f & 8: b["ambush_sp"] += 1
                if in_skill(f, 4) and (f & 8): b["ambush_hard"] += 1
            b[f"flagcombo_{f & 31}"] += 1
        for t in sorted(by_type):
            b = by_type[t]
            type_rows.append(OrderedDict(
                map=name, episode=name[:2], op=OP_OF[name],
                op_position=POS_OF[name], campaign_index=CAMPAIGN.index(name)+1,
                thing_type=t, thing_name=thing_name(t), category=category(t),
                easy=b["easy"], medium=b["medium"], hard=b["hard"],
                mp_only=b["mp_only"], no_skill_flag_sp=b["no_skill_flag_sp"],
                ambush_hard=b["ambush_hard"], total_records=b["total_records"]))
        d["_by_type"] = by_type
        d["_things"] = things

        # ---- monsters / roles per skill
        for sk, bit in SKILLS:
            mons = [t for t, f in things if t in MONSTERS and in_skill(f, bit)]
            d[f"monsters_{sk}"] = len(mons)
            d[f"monster_hp_{sk}"] = sum(MONSTERS[t][1] for t in mons)
            for role in ("hitscan","projectile","melee","flyer_melee",
                         "flyer_projectile","heavy_projectile","boss",
                         "boss_hitscan"):
                sel = [t for t in mons if MONSTERS[t][2] == role]
                d[f"{role}_n_{sk}"] = len(sel)
                d[f"{role}_hp_{sk}"] = sum(MONSTERS[t][1] for t in sel)
            d[f"hitscan_all_n_{sk}"] = d[f"hitscan_n_{sk}"] + d[f"boss_hitscan_n_{sk}"]
            d[f"flyer_n_{sk}"] = d[f"flyer_melee_n_{sk}"] + d[f"flyer_projectile_n_{sk}"]
            d[f"boss_n_{sk}"] = d[f"boss_n_{sk}"] + d[f"boss_hitscan_n_{sk}"]
            d[f"boss_hp_{sk}"] = d[f"boss_hp_{sk}"] + d[f"boss_hitscan_hp_{sk}"]
            d[f"nonboss_hp_{sk}"] = d[f"monster_hp_{sk}"] - d[f"boss_hp_{sk}"]
            d[f"director_points_authored_{sk}"] = sum(
                MONSTERS[t][3] or 0 for t in mons)
        d["monsters_ambush_hard"] = sum(
            1 for t, f in things if t in MONSTERS and in_skill(f,4) and f & 8)
        d["monsters_mp_only"] = sum(1 for t, f in things
                                    if t in MONSTERS and f & 16)
        d["things_mp_only"] = sum(1 for _, f in things if f & 16)
        d["barrels_sp"] = sum(1 for t, f in things if t == BARREL and not f & 16)
        d["barrels_hard"] = sum(1 for t, f in things if t == BARREL and in_skill(f,4))
        d["teleport_dests_sp"] = sum(1 for t, f in things if t == 14 and not f & 16)

        # ---- pickups per skill (placed) + supply upper bound (hard)
        for sk, bit in SKILLS:
            sel = [(t, f) for t, f in things if in_skill(f, bit)]
            for cat in DMG:
                d[f"ammo_{cat}_placed_{sk}"] = sum(
                    AMMO[t][1] for t, f in sel if t in AMMO and AMMO[t][0] == cat)
            d[f"health_points_placed_{sk}"] = sum(
                HEALTH[t][1] for t, f in sel if t in HEALTH)
            d[f"health_pickups_{sk}"] = sum(1 for t, f in sel if t in HEALTH)
            d[f"soulspheres_{sk}"] = sum(1 for t, f in sel if t == 2013)
            d[f"armor_bonus_points_{sk}"] = sum(1 for t, f in sel if t == 2015)
            d[f"green_armor_{sk}"] = sum(1 for t, f in sel if t == 2018)
            d[f"blue_armor_{sk}"] = sum(1 for t, f in sel if t == 2019)
            d[f"keys_{sk}"] = sum(1 for t, f in sel if t in KEYS)
            d[f"weapons_placed_{sk}"] = sum(1 for t, f in sel if t in WEAPONS)
            for w in WEAPONS.values():
                d[f"weapon_{w}_{sk}"] = sum(
                    1 for t, f in sel if WEAPONS.get(t) == w)
            for p in POWERUPS.values():
                d[f"powerup_{p}_{sk}"] = sum(
                    1 for t, f in sel if POWERUPS.get(t) == p)
            # supply components
            for cat in DMG:
                d[f"ammo_{cat}_weapon_contents_{sk}"] = sum(
                    WEAPON_CONTENTS[WEAPONS[t]][1] for t, f in sel
                    if t in WEAPONS and WEAPON_CONTENTS[WEAPONS[t]][0] == cat)
                d[f"ammo_{cat}_drops_potential_{sk}"] = sum(
                    MONSTERS[t][5] for t, f in sel
                    if t in MONSTERS and MONSTERS[t][4] == cat)
            bp = d[f"powerup_backpack_{sk}"]
            for cat, grant in (("bullets",10),("shells",4),("rockets",1),("cells",20)):
                d[f"ammo_{cat}_backpack_grant_{sk}"] = bp * grant
            for cat in DMG:
                d[f"ammo_{cat}_supply_upper_{sk}"] = (
                    d[f"ammo_{cat}_placed_{sk}"]
                    + d[f"ammo_{cat}_weapon_contents_{sk}"]
                    + d[f"ammo_{cat}_drops_potential_{sk}"]
                    + d[f"ammo_{cat}_backpack_grant_{sk}"])
            # expected damage supply / ratio vs authored HP
            exp = sum(d[f"ammo_{cat}_supply_upper_{sk}"] * DMG[cat][0] * DMG[cat][1]
                      for cat in DMG)
            placed_exp = sum(d[f"ammo_{cat}_placed_{sk}"] * DMG[cat][0] * DMG[cat][1]
                             for cat in DMG)
            d[f"expected_damage_supply_upper_{sk}"] = round(exp)
            d[f"expected_damage_placed_only_{sk}"] = round(placed_exp)
            hp = d[f"monster_hp_{sk}"]
            d[f"supply_ratio_upper_{sk}"] = r3(exp / hp) if hp else ""
            d[f"supply_ratio_placed_only_{sk}"] = r3(placed_exp / hp) if hp else ""
            d[f"hp_per_health_point_{sk}"] = r3(
                hp / d[f"health_points_placed_{sk}"]) if d[f"health_points_placed_{sk}"] else ""
        # key detail (hard) + category totals (hard, sp)
        d["keys_hard_detail"] = ";".join(
            f"{KEYS[t]}={c}" for t, c in sorted(Counter(
                t for t, f in things if t in KEYS and in_skill(f,4)).items()))
        d["weapons_hard_detail"] = ";".join(
            f"{WEAPONS[t]}={c}" for t, c in sorted(Counter(
                t for t, f in things if t in WEAPONS and in_skill(f,4)).items()))
        for cat in ("monster","weapon","ammo","health","armor","powerup",
                    "key","barrel","decor_obstacle","start_or_dest"):
            d[f"things_{cat}_hard"] = sum(
                1 for t, f in things if category(t) == cat and in_skill(f,4))
        # traversal proxy [assumed model, see report]: minutes to clear
        # first-time-ish, from size/key/secret/combat aggregates only.
        d["clear_minutes_proxy"] = r3(
            1.0 + d["sectors"] / 60.0 + d["keys_hard"] * 0.6
            + d["secrets"] * 0.12 + d["monster_hp_hard"] / 9000.0)
        per_map[name] = d

    # ------------------------------------------------ cross-check vs census
    checks = []
    census_csv = os.path.normpath(os.path.join(out, "..", "..", "..",
                                               "census", "census-doom.csv"))
    if os.path.exists(census_csv):
        with open(census_csv) as f:
            for row in csv.DictReader(f):
                d = per_map[row["map"]]
                for ours, theirs in (("sectors","sectors"),("linedefs","linedefs"),
                        ("things","things"),("secrets","secrets"),
                        ("monsters_hard","monsters_hard"),
                        ("monster_hp_hard","monster_hp_hard"),
                        ("health_points_placed_hard","health_points_hard"),
                        ("ammo_bullets_placed_hard","ammo_bullets_units_hard"),
                        ("ammo_shells_placed_hard","ammo_shells_units_hard"),
                        ("ammo_rockets_placed_hard","ammo_rockets_units_hard"),
                        ("ammo_cells_placed_hard","ammo_cells_units_hard")):
                    ok = int(d[ours]) == int(row[theirs])
                    checks.append((row["map"], ours, d[ours], row[theirs], ok))
        bad = [c for c in checks if not c[4]]
        assert not bad, f"cross-check failures: {bad[:10]}"

    def write_csv(fname, rows):
        if not rows: raise ValueError(fname)
        fields = []
        for r in rows:
            for k in r:
                if k not in fields: fields.append(k)
        with open(os.path.join(out, fname), "w", newline="") as f:
            w = csv.DictWriter(f, fieldnames=fields); w.writeheader()
            for r in rows: w.writerow({k: r.get(k, "") for k in fields})
        return fname, len(rows), os.path.getsize(os.path.join(out, fname))

    written = []
    # 01 long thing census, campaign order
    type_rows.sort(key=lambda r: (r["campaign_index"], r["thing_type"]))
    written.append(write_csv("01-thing-census-by-type-skill.csv", type_rows))

    # 02 map economy (campaign order, no private keys)
    map_rows = []
    for name in CAMPAIGN:
        d = {k: v for k, v in per_map[name].items() if not k.startswith("_")}
        map_rows.append(OrderedDict(sorted(d.items(),
            key=lambda kv: (["map","map_name","episode","op","op_name",
                "op_position","campaign_index"].index(kv[0])
                if kv[0] in ["map","map_name","episode","op","op_name",
                             "op_position","campaign_index"] else 99, kv[0]))))
    written.append(write_csv("02-map-economy.csv", map_rows))

    # 03 episode + Op curves
    def aggregate(label, kind, names):
        a = OrderedDict(scope=label, scope_kind=kind, maps=len(names),
                        map_list=";".join(names))
        for k in ("sectors","linedefs","things","secrets","barrels_hard",
                  "keys_hard","weapons_placed_hard","teleport_dests_sp"):
            a[k] = sum(per_map[n][k] for n in names)
        for sk, _ in SKILLS:
            for k in (f"monsters_{sk}", f"monster_hp_{sk}", f"nonboss_hp_{sk}",
                      f"boss_hp_{sk}", f"hitscan_all_n_{sk}", f"flyer_n_{sk}",
                      f"health_points_placed_{sk}", f"soulspheres_{sk}",
                      f"armor_bonus_points_{sk}", f"green_armor_{sk}",
                      f"blue_armor_{sk}", f"expected_damage_supply_upper_{sk}",
                      f"expected_damage_placed_only_{sk}"):
                a[k] = sum(per_map[n][k] for n in names)
            for cat in DMG:
                a[f"ammo_{cat}_placed_{sk}"] = sum(
                    per_map[n][f"ammo_{cat}_placed_{sk}"] for n in names)
                a[f"ammo_{cat}_supply_upper_{sk}"] = sum(
                    per_map[n][f"ammo_{cat}_supply_upper_{sk}"] for n in names)
            a[f"supply_ratio_upper_{sk}"] = r3(
                a[f"expected_damage_supply_upper_{sk}"] / a[f"monster_hp_{sk}"])
            a[f"hp_per_health_point_{sk}"] = r3(
                a[f"monster_hp_{sk}"] / a[f"health_points_placed_{sk}"])
            a[f"avg_monster_hp_{sk}"] = r3(a[f"monster_hp_{sk}"] / a[f"monsters_{sk}"])
        a["clear_minutes_proxy"] = r3(sum(per_map[n]["clear_minutes_proxy"]
                                          for n in names))
        a["monster_hp_hard_per_sector"] = r3(a["monster_hp_hard"] / a["sectors"])
        a["hitscan_share_hard_pct"] = r3(100 * a["hitscan_all_n_hard"]
                                          / a["monsters_hard"])
        return a
    curve_rows = [aggregate(f"E{e}", "episode",
                    [f"E{e}M{m}" for m in range(1,10)]) for e in range(1,5)]
    curve_rows += [aggregate(f"Op{op} {OP_NAMES[op]}",
                    "operation" if op < 6 else "operation_partial", ms)
                   for op, ms in OPS.items()]
    curve_rows.append(aggregate("ALL36", "total", CAMPAIGN))
    written.append(write_csv("03-episode-op-curves.csv", curve_rows))

    # 04 monster composition per map/skill/type
    comp = []
    for name in CAMPAIGN:
        d = per_map[name]
        for sk, bit in SKILLS:
            c = Counter(t for t, f in d["_things"]
                        if t in MONSTERS and in_skill(f, bit))
            for t in sorted(c):
                nm, hp, role, pts, _, _ = MONSTERS[t]
                comp.append(OrderedDict(
                    map=name, op=d["op"], op_position=d["op_position"],
                    skill=sk, monster=nm, thing_type=t, role=role,
                    count=c[t], hp_each=hp, hp_total=c[t]*hp,
                    hp_share_pct=r3(100*c[t]*hp/d[f"monster_hp_{sk}"])
                    if d[f"monster_hp_{sk}"] else 0,
                    count_share_pct=r3(100*c[t]/d[f"monsters_{sk}"]),
                    director_points_each=pts if pts is not None else "boss_separate"))
    written.append(write_csv("04-monster-composition.csv", comp))

    # 05 weapon/ammo/health arc in campaign (Op) order, hard skill
    arc, cum = [], Counter(); seen_weapons = {}
    for name in CAMPAIGN:
        d = per_map[name]
        for w in WEAPONS.values():
            if d[f"weapon_{w}_hard"] and w not in seen_weapons:
                seen_weapons[w] = name
        row = OrderedDict(campaign_index=d["campaign_index"], map=name,
            map_name=d["map_name"], op=d["op"], op_position=d["op_position"],
            weapons_hard_detail=d["weapons_hard_detail"],
            weapons_first_seen_here=";".join(
                w for w, m in seen_weapons.items() if m == name))
        for cat in DMG:
            cum[f"{cat}_placed"] += d[f"ammo_{cat}_placed_hard"]
            cum[f"{cat}_supply"] += d[f"ammo_{cat}_supply_upper_hard"]
            row[f"ammo_{cat}_placed_hard"] = d[f"ammo_{cat}_placed_hard"]
            row[f"ammo_{cat}_supply_upper_hard"] = d[f"ammo_{cat}_supply_upper_hard"]
            row[f"cum_ammo_{cat}_placed"] = cum[f"{cat}_placed"]
            row[f"cum_ammo_{cat}_supply_upper"] = cum[f"{cat}_supply"]
        cum["hp"] += d["monster_hp_hard"]; cum["health"] += d["health_points_placed_hard"]
        cum["exp_dmg"] += d["expected_damage_supply_upper_hard"]
        row.update(monster_hp_hard=d["monster_hp_hard"], cum_monster_hp=cum["hp"],
            health_points_hard=d["health_points_placed_hard"],
            cum_health_points=cum["health"],
            green_armor_hard=d["green_armor_hard"], blue_armor_hard=d["blue_armor_hard"],
            armor_bonus_points_hard=d["armor_bonus_points_hard"],
            soulspheres_hard=d["soulspheres_hard"], backpacks_hard=d["powerup_backpack_hard"],
            berserk_hard=d["powerup_berserk_hard"],
            invulnerability_hard=d["powerup_invulnerability_hard"],
            supply_ratio_upper_hard=d["supply_ratio_upper_hard"],
            cum_supply_ratio_upper=r3(cum["exp_dmg"]/cum["hp"]),
            hp_per_health_point_hard=d["hp_per_health_point_hard"])
        arc.append(row)
    written.append(write_csv("05-weapon-ammo-health-arc.csv", arc))

    # ------------------------------------------------ director model Op1
    # Budget [assumed tuning, formula stated so playtest can retune]:
    #   heavy_pts = clamp(round(4 + nonboss_hard_hp/350
    #                              + 1.5*op_position + 3*(op-1)), 6, 64)
    #   PPS multipliers: lean 0, expected 0.35, heavy 1.0, arsenal 1.7
    #   (sub-linear in player power, grammar DW-05; authored placement
    #   is lean/expected truth, director pays mainly for heavy arrivals).
    #   Boss HP excluded
    #   from the /350 term via nonboss_hp so finales don't double-pay.
    PPS = OrderedDict(lean=0.0, expected=0.35, heavy=1.0, arsenal=1.7)
    def budget(d, pps):
        base = 4 + d["nonboss_hp_hard"]/350.0 + 1.5*d["op_position"] + 3*(d["op"]-1)
        std = max(6, min(64, round(base)))
        return std, min(80, round(std * PPS[pps]))  # arsenal soft cap
    # Era pools by introduction (verified first-appearance, hard skill,
    # campaign order) -- computed, not asserted.
    first_seen = {}
    for name in CAMPAIGN:
        for t, f in per_map[name]["_things"]:
            if t in MONSTERS and in_skill(f, 4) and t not in first_seen:
                first_seen[t] = name
    op1_pool = [MONSTERS[t][0] for t in sorted(first_seen,
                key=lambda t: CAMPAIGN.index(first_seen[t]))
                if CAMPAIGN.index(first_seen[t]) < 6
                and MONSTERS[t][3] is not None]
    # alive/hitscan caps per Op1 position [assumed, DW-06 min() rule]
    CAPS = {1:(6,2), 2:(8,3), 3:(10,3), 4:(10,3), 5:(10,3), 6:(12,4)}
    budget_rows, anchor_rows = [], []
    ANCHOR_PLAN = {
      # relative authored beats only -- no locations. (trigger, share, pool note)
      "E1M1": [("return_leg_after_first_weapon",.35),("exit_approach",.40),
               ("secret_return",.25)],
      "E1M2": [("key_grab_return",.30),("hub_reentry",.25),
               ("secret_return",.20),("exit_approach",.25)],
      "E1M3": [("first_key_grab",.25),("second_key_return",.25),
               ("secret_exit_approach_optional",.20),("exit_approach",.30)],
      "E1M9": [("entry_recontextualised",.20),("key_chain_midpoint",.30),
               ("secret_return",.20),("exit_approach",.30)],
      "E1M4": [("first_key_grab",.25),("hub_reentry",.25),
               ("second_key_return",.25),("exit_approach",.25)],
      "E1M5": [("first_key_grab",.20),("hub_reentry",.20),
               ("second_key_return",.25),("finale_approach_elite",.35)],
    }
    for name in OPS[1]:
        d = per_map[name]; std, _ = budget(d, "heavy")
        alive, hitscan = CAPS[d["op_position"]]
        row = OrderedDict(map=name, map_name=d["map_name"],
            op_position=d["op_position"], is_secret_map=d["is_secret_map"],
            authored_monsters_hard=d["monsters_hard"],
            authored_hp_hard=d["monster_hp_hard"],
            authored_hitscan_n_hard=d["hitscan_all_n_hard"],
            authored_hitscan_share_pct=r3(100*d["hitscan_all_n_hard"]/d["monsters_hard"]),
            authored_ambush_hard=d["monsters_ambush_hard"],
            authored_ambush_share_pct=r3(100*d["monsters_ambush_hard"]/d["monsters_hard"]),
            barrels_hard=d["barrels_hard"], teleport_dests_sp=d["teleport_dests_sp"],
            era_pool=";".join(op1_pool),
            budget_pts_lean=budget(d,"lean")[1],
            budget_pts_expected=budget(d,"expected")[1],
            budget_pts_heavy=std,
            budget_pts_arsenal=budget(d,"arsenal")[1],
            composition_guidance=("hitscan <=25% of director pts (authored Op1 is "
                "55% hitscan by count -- director must not amplify it); "
                "imp/demon/spectre >=60%; spectre only from E1M3 onward; "
                "no baron/cacodemon/lost_soul (era debuts are later); "
                "count barrel clusters as player splash in PPS"),
            director_alive_cap=alive, director_hitscan_cap=hitscan,
            director_projectile_cap=max(2, alive//2),
            director_melee_cap=max(2, alive//2),
            director_heavy_cap=0, director_flyer_cap=0,
            pulses=len(ANCHOR_PLAN[name]),
            relief_window_s=45,
            budget_formula="heavy=clamp(round(4+nonboss_hp_hard/350+1.5*pos+3*(op-1)),6,64); PPS lean x0, expected x0.35, heavy x1, arsenal x1.7")
        budget_rows.append(row)
        for i, (trigger, share) in enumerate(ANCHOR_PLAN[name], 1):
            anchor_rows.append(OrderedDict(
                map=name, op_position=d["op_position"], anchor_slot=f"A{i}",
                trigger_class=trigger, budget_share=share,
                pts_expected=round(budget(d,"expected")[1]*share),
                pts_heavy=round(std*share),
                pts_arsenal=round(budget(d,"arsenal")[1]*share),
                alive_cap=alive, hitscan_cap=hitscan,
                pool=";".join(op1_pool),
                spawn_criteria=("authored-beat anchor only (trap closet / teleport dest / "
                    "arena entry / return leg); never in player LOS at trigger; "
                    ">=192u from trigger point or behind a closed door/teleport tell; "
                    "never on key/exit/secret tile, never in seam chamber; "
                    "floor+headroom+radius+path-out validated for largest pool member; "
                    "escape loop and LOS-breaking cover within one strafe; "
                    "hitscan spawns need a sightline break between spawn and player start-of-pulse"),
                pulse_rule=("split into >=2 sub-pulses if pts>10; second sub-pulse on "
                    "kill-threshold or 12s, whichever first; relief 45s after pulse clears; "
                    "counter-composition <=40% of pts; spawned monsters drop nothing")))
    written.append(write_csv("06-director-budgets-op1.csv", budget_rows))
    written.append(write_csv("07-anchor-criteria-op1.csv", anchor_rows))

    # 06b budget scaling across Op1-Op5 (same formula; caps heuristic)
    scaling = []
    for op in range(1, 6):
        for name in OPS[op]:
            d = per_map[name]
            alive = (CAPS[POS_OF[name]][0] if op == 1 else
                     min(20, 8 + 2*(op-2)
                         + (2 if POS_OF[name] == len(OPS[op]) else 0)
                         + (1 if POS_OF[name] >= 4 else 0)))
            scaling.append(OrderedDict(
                op=op, map=name, op_position=POS_OF[name],
                is_finale=int(POS_OF[name] == len(OPS[op])),
                authored_hp_hard=d["monster_hp_hard"],
                nonboss_hp_hard=d["nonboss_hp_hard"],
                supply_ratio_upper_hard=d["supply_ratio_upper_hard"],
                budget_pts_expected=budget(d,"expected")[1],
                budget_pts_heavy=budget(d,"heavy")[1],
                budget_pts_arsenal=budget(d,"arsenal")[1],
                director_alive_cap=alive,
                director_hitscan_cap=max(2, alive//3),
                supply_gate=("relief_only_unless_arsenal_pps"
                             if isinstance(d["supply_ratio_upper_hard"], float)
                             and d["supply_ratio_upper_hard"] < 0.8
                             else "normal")))
    written.append(write_csv("06b-director-budget-scaling-op1-op5.csv", scaling))

    # 08 elite plan Op1 (+ lookahead guard for Op2 authored boss finale)
    elite_rows = [
      OrderedDict(map="E1M5", role="op1_finale_named_elite",
        elite="named elite demon (graft: +50% HP 150->225, +10% speed, cost x2.5 = 10 pts)",
        when="finale_approach pulse only, heavy/arsenal PPS; expected PPS gets honour guard without elite",
        honour_guard="from finale pulse budget: imps + <=2 shotgun guys (hitscan cap 4 incl. elite pulse)",
        why="melee-priority lesson before E1M8 Baron pair; Baron itself withheld -- era debut stays authored E1M8",
        guardrails="one elite; readable tint/scale cue at HD and strict; never blocks exit/key; kill not required to exit"),
      OrderedDict(map="E1M9", role="secret_branch_optional_mini_elite",
        elite="named elite spectre (graft: +50% HP 150->225, +10% speed, cost x2.5 = 13 pts)",
        when="exit_approach pulse, heavy/arsenal PPS only; lean/expected: no elite",
        honour_guard="imps/demons from pulse budget; hitscan cap 3",
        why="secret map is already the Op1 HP spike with thinnest health; elite is opt-in risk/reward, skip-never-punishes",
        guardrails="counts as the <=1 named hunt outside finale (DW-09); no essential loot behind it"),
      OrderedDict(map="E1M1-E1M4", role="no_elite",
        elite="none", when="never",
        honour_guard="n/a",
        why="teaching arc: shotgun->chaingun/chainsaw->rocket introductions carry the novelty; elite here teaches the wrong lesson and taxes pistol-start",
        guardrails="director pressure via composition/density only"),
      OrderedDict(map="E1M8", role="lookahead_op2_authored_boss_guard",
        elite="NO director elite stacked on authored Baron pair",
        when="never in Op2 finale pulse",
        honour_guard="director budget halved for this map; honour guard only, hitscan cap 2",
        why="authored boss-death special (tag-666 walls) is the finale; stacking an elite risks blocking the special's arena read",
        guardrails="boss HP excluded from budget formula (nonboss_hp term)"),
    ]
    written.append(write_csv("08-elite-plan-op1.csv", elite_rows))

    # 09 corpse-drop tuning: retrieval proxy per map in Op1-Op5
    # retrieval_est = 0.55 * sum(clear proxy of prior maps in Op)
    #               + 0.35 * clear proxy of death map (midpoint death,
    #                 known route, respawn loadout, monsters reset)
    # required_timer = 1.5 * retrieval_est (grace factor, CT-11)
    corpse_rows = []
    for op in range(1, 6):
        prior = 0.0
        for name in OPS[op]:
            d = per_map[name]
            retrieval_min = 0.55 * prior + 0.35 * d["clear_minutes_proxy"]
            retrieval_fast_min = 0.35 * prior + 0.25 * d["clear_minutes_proxy"]
            segment_min = 0.35 * d["clear_minutes_proxy"]  # in death map only
            corpse_rows.append(OrderedDict(
                op=op, op_name=OP_NAMES[op], map=name,
                op_position=d["op_position"], is_secret_map=d["is_secret_map"],
                sectors=d["sectors"], keys_hard=d["keys_hard"],
                secrets=d["secrets"], monster_hp_hard=d["monster_hp_hard"],
                health_points_hard=d["health_points_placed_hard"],
                clear_minutes_proxy=d["clear_minutes_proxy"],
                prior_maps_clear_proxy_min=r3(prior),
                retrieval_est_min_midpoint_death=r3(retrieval_min),
                retrieval_est_s=r3(retrieval_min*60),
                required_timer_s_x1_5=r3(retrieval_min*90),
                fits_cap_360=int(retrieval_min*90 <= 360),
                fits_cap_480=int(retrieval_min*90 <= 480),
                fits_cap_600=int(retrieval_min*90 <= 600),
                retrieval_fast_est_s=r3(retrieval_fast_min*60),
                required_timer_fast_s_x1_5=r3(retrieval_fast_min*90),
                segment_retrieval_est_s=r3(segment_min*60),
                segment_required_timer_s_x1_5=r3(segment_min*90),
                segment_fits_cap_360=int(segment_min*90 <= 360)))
            prior += d["clear_minutes_proxy"]
    written.append(write_csv("09-corpse-drop-tuning.csv", corpse_rows))

    # 10 thing-type totals all 36
    totals = {}
    for r in type_rows:
        t = totals.setdefault(r["thing_type"], Counter(
            thing_type=r["thing_type"]))
        for k in ("easy","medium","hard","mp_only","ambush_hard","total_records"):
            t[k] += r[k]
        t["maps_present_hard"] += int(r["hard"] > 0)
    total_rows = [OrderedDict(thing_type=t, thing_name=thing_name(t),
                    category=category(t), maps_present_hard=totals[t]["maps_present_hard"],
                    easy=totals[t]["easy"], medium=totals[t]["medium"],
                    hard=totals[t]["hard"], mp_only=totals[t]["mp_only"],
                    ambush_hard=totals[t]["ambush_hard"],
                    total_records=totals[t]["total_records"])
                  for t in sorted(totals)]
    written.append(write_csv("10-thing-type-totals.csv", total_rows))

    summary = {
      "wad": {"file": os.path.basename(args.wad), "size": len(raw),
              "sha256": sha, "md5": md5, "mode": mode, "lumps": len(lumps),
              "maps": len(maps)},
      "cross_check_vs_census_doom_csv": {
          "cells_compared": len(checks), "failures": 0},
      "first_seen_hard_campaign_order": {
          MONSTERS[t][0]: first_seen[t] for t in sorted(
              first_seen, key=lambda t: CAMPAIGN.index(first_seen[t]))},
      "weapons_first_seen_hard": seen_weapons,
      "op1_director_pool": op1_pool,
      "files": [{"file": f, "rows": n, "bytes": b} for f, n, b in written],
    }
    with open(os.path.join(out, "summary.json"), "w") as f:
        json.dump(summary, f, indent=1)
    print(json.dumps(summary, indent=1))
    return 0

if __name__ == "__main__":
    sys.exit(main())
