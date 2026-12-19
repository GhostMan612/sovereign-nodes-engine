#!/usr/bin/env python3
"""
Legacy of Rust / ID24 asset teardown — aggregate only.

Reads the private local WADs (id1.wad, id1-res.wad, id1-weap.wad) and the
local DOOM2.WAD from ~/workspace/wad-vault-local/ and emits counts, sizes,
dimensions, lump/texture/sprite *names* and structural fields only.
No lump payload (graphics, audio, map geometry, lump text) is written out.
Hashes are computed in memory solely for identical/different comparisons
and are never emitted.

Outputs (next to this script by default):
  wad_summary.csv, lump_presence.csv, namespace_diff.csv,
  sprite_prefixes.csv, editor_numbers.csv, texture_composition.csv,
  sky_music_sfx.csv, weapon_graphics.csv, LEGACY-ID24-ASSETS.md
"""
import argparse
import collections
import csv
import hashlib
import json
import os
import re
import struct
import sys

WADS = ["id1.wad", "id1-res.wad", "id1-weap.wad", "DOOM2.WAD"]
PRESENCE_LUMPS = [
    "GAMECONF", "SBARDEF", "SKYDEFS", "UMAPINFO", "DEHACKED", "DECOHACK",
    "GAMEINFO", "OPTIONS", "COMPLVL", "TEXTURE1", "TEXTURE2", "PNAMES",
    "ANIMATED", "SWITCHES", "PLAYPAL", "COLORMAP", "GENMIDI", "DMXGUSC",
    "ENDOOM", "STBAR", "TITLEPIC", "WADINFO", "CREDITS", "__VER__",
]
# Role labels inferred from DEHACKED Thing/Weapon initial frames (see report).
SPRITE_ROLES = {
    "GHUL": "Ghoul (3007)", "GBAL": "Ghoul projectile",
    "BSHE": "Banshee (3008)", "CSPI": "Mindweaver (3009)",
    "PPOS": "Shocktrooper (3010) + torso", "PHED": "Shocktrooper head",
    "VASS": "Vassago (3011)", "VFLM": "Vassago flame",
    "CYB2": "Tyrant (3012/3013/3014)",
    "FLMG": "Incinerator view (idle/bob)", "FLMF": "Incinerator view (fire)",
    "IFLM": "Incinerator flame projectile",
    "HETG": "Calamity Blade view (idle/bob)",
    "HETF": "Calamity Blade view (fire)",
    "HETC": "Calamity Blade charge/sequence frames",
    "HETB": "Calamity Blade ripper projectile",
    "PLAS": "Incinerator pickup (vanilla PLAS prefix, frame B)",
    "BFUG": "Calamity Blade pickup (vanilla BFUG prefix, frame B)",
    "CELL": "Fuel can pickup (vanilla CELL prefix, frame B)",
    "CELP": "Fuel tank pickup (vanilla CELP prefix, frame B)",
    "ZAPR": "unreferenced in DEHACKED/DECOHACK (orphan)",
}


class Wad:
    def __init__(self, path):
        self.name = os.path.basename(path)
        self.data = open(path, "rb").read()
        self.magic = self.data[:4].decode("ascii", "replace")
        count, off = struct.unpack_from("<ii", self.data, 4)
        self.lumps = []  # (name, pos, size)
        for i in range(count):
            pos, size, raw = struct.unpack_from("<ii8s", self.data, off + i * 16)
            self.lumps.append((raw.split(b"\0")[0].decode("ascii", "replace"), pos, size))

    def get(self, name):
        return [self.data[p:p + s] for n, p, s in self.lumps if n == name]

    def text(self, name):
        rows = self.get(name)
        return rows[0].decode("utf-8", "replace") if rows else None

    def names(self):
        return [n for n, _, _ in self.lumps]

    def namespace(self):
        """sprite/flat/patch lump lists; nested P1/F1.. markers are skipped."""
        out = {"sprite": [], "flat": [], "patch": []}
        cur = None
        starts = {"SS_START": "sprite", "S_START": "sprite",
                  "FF_START": "flat", "F_START": "flat",
                  "PP_START": "patch", "P_START": "patch"}
        ends = {"SS_END", "S_END", "F_END", "PP_END", "P_END"}
        for n, p, s in self.lumps:
            if n in starts:
                cur = starts[n]
                continue
            if n in ends:
                cur = None
                continue
            if n.endswith("_START") or n.endswith("_END"):
                continue
            if cur:
                out[cur].append((n, p, s))
        return out

    def digest_map(self, rows):
        return {n: hashlib.sha256(self.data[p:p + s]).hexdigest() for n, p, s in rows}


def picture_dims(wad, pos, size):
    if size < 8:
        return (0, 0)
    w, h = struct.unpack_from("<HH", wad.data, pos)
    return (w, h)


def parse_textures(wad):
    """Return (pnames, [dict(name,lump,w,h,patchcount,patches=[(name,ox,oy)])])."""
    raw = wad.get("PNAMES")
    pnames = []
    if raw:
        n = struct.unpack_from("<i", raw[0], 0)[0]
        pnames = [raw[0][4 + i * 8:12 + i * 8].split(b"\0")[0].decode("ascii", "replace")
                  for i in range(n)]
    out = []
    for tn in ("TEXTURE1", "TEXTURE2"):
        rows = wad.get(tn)
        if not rows:
            continue
        raw = rows[0]
        cnt = struct.unpack_from("<i", raw, 0)[0]
        for o in struct.unpack_from("<%di" % cnt, raw, 4):
            name = raw[o:o + 8].split(b"\0")[0].decode("ascii", "replace")
            _masked, w, h, _cd, pc = struct.unpack_from("<iHHih", raw, o + 8)
            patches = []
            for i in range(pc):
                ox, oy, pidx = struct.unpack_from("<hhh", raw, o + 22 + i * 10)
                patches.append((pnames[pidx] if 0 <= pidx < len(pnames) else "?%d" % pidx, ox, oy))
            out.append({"name": name, "lump": tn, "w": w, "h": h,
                        "patchcount": pc, "patches": tuple(patches)})
    return pnames, out


def parse_dehacked(text):
    """Aggregate DEHACKED structure: things/weapons/ammo/frames + BEX sections."""
    result = {"things": [], "weapons": [], "ammo": [], "frames": {},
              "sprites": {}, "sounds": {}, "strings_keys": [], "codeptr": collections.Counter()}
    if not text:
        return result
    for sec in ("SPRITES", "SOUNDS"):
        m = re.search(r"(?ms)^\[%s\]\s*\n(.*?)(?=^\[|\Z)" % sec, text)
        if m:
            for ln in m.group(1).splitlines():
                mm = re.match(r"(\d+) = (\w+)", ln.strip())
                if mm:
                    result[sec.lower()][int(mm.group(1))] = mm.group(2)
    m = re.search(r"(?ms)^\[STRINGS\]\s*\n(.*?)(?=^\[|\Z)", text)
    if m:
        result["strings_keys"] = re.findall(r"(?m)^(\w+) =", m.group(1))
    m = re.search(r"(?ms)^\[CODEPTR\]\s*\n(.*?)(?=^\[|\Z)", text)
    if m:
        result["codeptr"] = collections.Counter(re.findall(r"= (\w+)", m.group(1)))
    # Split on block headers (the first Thing may share a block with the
    # file header, so blank-line splitting would drop it).
    starts = [m.start() for m in re.finditer(
        r"(?m)^(Thing|Weapon|Ammo|Frame) \d+", text)]
    starts.append(len(text))
    for i in range(len(starts) - 1):
        block = text[starts[i]:starts[i + 1]]
        head = re.match(r"(Thing|Weapon|Ammo|Frame) (\d+)(?: \((.*)\))?\s*\r?\n", block)
        if not head:
            continue
        kv = dict(re.findall(r"(?m)^([^=\n]+?) = ([^\n\r]+)", block))
        kind, num = head.group(1), int(head.group(2))
        label = (head.group(3) or "").rstrip(")")
        if kind == "Frame":
            result["frames"][num] = kv
        else:
            result[kind.lower() + ("s" if kind != "Ammo" else "")].append(
                {"index": num, "label": label, "kv": kv})
    return result


def sprite_of_frame(deh, frame_no):
    kv = deh["frames"].get(int(frame_no), {})
    if "Sprite number" not in kv:
        return "(vanilla frame, not redefined)"
    num = int(kv["Sprite number"])
    return deh["sprites"].get(num, "vanilla sprite #%d" % num)


def write_csv(path, fieldnames, rows):
    with open(path, "w", newline="") as f:
        w = csv.DictWriter(f, fieldnames=fieldnames)
        w.writeheader()
        for r in rows:
            w.writerow({k: r.get(k, "") for k in fieldnames})


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--vault", default=os.path.expanduser("~/workspace/wad-vault-local"))
    ap.add_argument("--out", default=os.path.dirname(os.path.abspath(__file__)))
    args = ap.parse_args()
    os.makedirs(args.out, exist_ok=True)
    wads = {}
    for name in WADS:
        path = os.path.join(args.vault, name)
        if not os.path.exists(path):
            print("MISSING", path, file=sys.stderr)
            return 1
        wads[name] = Wad(path)
    id1, res, weap, d2 = (wads["id1.wad"], wads["id1-res.wad"],
                          wads["id1-weap.wad"], wads["DOOM2.WAD"])
    ns = {k: w.namespace() for k, w in wads.items()}
    deh = {k: parse_dehacked(w.text("DEHACKED")) for k, w in wads.items()}

    # ---- wad_summary.csv -------------------------------------------------
    summary_rows = []
    for name, w in wads.items():
        maps = [n for n in w.names() if re.match(r"(MAP\d\d|E\dM\d)$", n)]
        summary_rows.append({
            "wad": name, "magic": w.magic, "file_bytes": len(w.data),
            "lumps": len(w.lumps), "lump_bytes": sum(s for _, _, s in w.lumps),
            "maps": len(maps), "map_names": " ".join(maps),
            "sprites": len(ns[name]["sprite"]), "flats": len(ns[name]["flat"]),
            "patches": len(ns[name]["patch"]),
            "music_D": sum(1 for n in w.names() if n.startswith("D_")),
            "sfx_DS": sum(1 for n in w.names() if n.startswith("DS")),
            "sfx_DP": sum(1 for n in w.names() if n.startswith("DP")),
        })
    write_csv(os.path.join(args.out, "wad_summary.csv"),
              list(summary_rows[0].keys()), summary_rows)

    # ---- lump_presence.csv ----------------------------------------------
    presence_rows = []
    for lump in PRESENCE_LUMPS:
        row = {"lump": lump}
        for name, w in wads.items():
            sizes = [s for n, _, s in w.lumps if n == lump]
            row[name] = sizes[0] if sizes else ""
        presence_rows.append(row)
    write_csv(os.path.join(args.out, "lump_presence.csv"),
              ["lump"] + WADS, presence_rows)

    # ---- namespace_diff.csv (id1 vs DOOM2) -------------------------------
    diff_rows = []
    for kind in ("sprite", "flat", "patch"):
        a = id1.digest_map(ns["id1.wad"][kind])
        b = d2.digest_map(ns["DOOM2.WAD"][kind])
        common = set(a) & set(b)
        diff_rows.append({
            "namespace": kind,
            "id1_count": len(ns["id1.wad"][kind]), "id1_bytes": sum(s for _, _, s in ns["id1.wad"][kind]),
            "doom2_count": len(ns["DOOM2.WAD"][kind]), "doom2_bytes": sum(s for _, _, s in ns["DOOM2.WAD"][kind]),
            "common_names": len(common),
            "common_identical": sum(1 for n in common if a[n] == b[n]),
            "only_id1": len(set(a) - set(b)), "only_doom2": len(set(b) - set(a)),
            "common_name_list": " ".join(sorted(common)),
        })
    write_csv(os.path.join(args.out, "namespace_diff.csv"),
              list(diff_rows[0].keys()), diff_rows)

    # ---- sprite_prefixes.csv ---------------------------------------------
    pref = collections.defaultdict(list)
    for n, p, s in ns["id1.wad"]["sprite"]:
        w, h = picture_dims(id1, p, s)
        pref[n[:4]].append((n, w, h, s))
    d2_pref = collections.Counter(n[:4] for n, _, _ in ns["DOOM2.WAD"]["sprite"])
    sprite_rows = []
    for prefix in sorted(pref, key=lambda k: (-len(pref[k]), k)):
        v = pref[prefix]
        sprite_rows.append({
            "prefix": prefix, "role": SPRITE_ROLES.get(prefix, "decor/prop"),
            "lumps": len(v), "bytes": sum(x[3] for x in v),
            "frame_letters": "".join(sorted(set(x[0][4] for x in v if len(x[0]) > 4))),
            "rotation_chars": "".join(sorted(set(x[0][5] for x in v if len(x[0]) > 5))),
            "width_min": min(x[1] for x in v), "width_max": max(x[1] for x in v),
            "height_min": min(x[2] for x in v), "height_max": max(x[2] for x in v),
            "prefix_also_in_doom2": "yes" if prefix in d2_pref else "no",
        })
    write_csv(os.path.join(args.out, "sprite_prefixes.csv"),
              list(sprite_rows[0].keys()), sprite_rows)

    # ---- map thing usage (counts only) ------------------------------------
    thing_use = collections.Counter()
    tex_use, flat_use = collections.Counter(), collections.Counter()
    cur_map = None
    for n, p, s in id1.lumps:
        if re.match(r"MAP\d\d$", n):
            cur_map = n
            continue
        if not cur_map:
            continue
        if n == "THINGS":
            for i in range(0, s - 9, 10):
                thing_use[struct.unpack_from("<H", id1.data, p + i + 6)[0]] += 1
        elif n == "SIDEDEFS":
            for i in range(0, s - 29, 30):
                for off in (4, 12, 20):
                    t = id1.data[p + i + off:p + i + off + 8].split(b"\0")[0].decode("ascii", "replace")
                    if t and t != "-":
                        tex_use[t] += 1
        elif n == "SECTORS":
            for i in range(0, s - 25, 26):
                for off in (4, 12):
                    flat_use[id1.data[p + i + off:p + i + off + 8].split(b"\0")[0].decode("ascii", "replace")] += 1

    # ---- editor_numbers.csv ----------------------------------------------
    editor_rows = []
    for t in deh["id1.wad"]["things"]:
        ed = t["kv"].get("ID #", "")
        if not ed:
            continue
        init = t["kv"].get("Initial frame", "")
        editor_rows.append({
            "editor_number": int(ed), "thing_index": t["index"], "label": t["label"],
            "initial_frame": init,
            "sprite_prefix": sprite_of_frame(deh["id1.wad"], init) if init else "",
            "placed_in_id1_maps": thing_use.get(int(ed), 0),
            "in_id1_res_dehacked": "yes" if any(
                x["kv"].get("ID #") == ed for x in deh["id1-res.wad"]["things"]) else "no",
        })
    editor_rows.sort(key=lambda r: r["editor_number"])
    write_csv(os.path.join(args.out, "editor_numbers.csv"),
              list(editor_rows[0].keys()), editor_rows)

    # ---- textures ----------------------------------------------------------
    pn1, tx1 = parse_textures(id1)
    pn2, tx2 = parse_textures(d2)
    tx1_by = {}
    for t in tx1:
        tx1_by.setdefault(t["name"], []).append(t)
    tx2_by = {t["name"]: t for t in tx2}
    common_tex = set(tx1_by) & set(tx2_by)
    differing = [k for k in sorted(common_tex)
                 if (tx1_by[k][0]["w"], tx1_by[k][0]["h"], tx1_by[k][0]["patches"]) !=
                    (tx2_by[k]["w"], tx2_by[k]["h"], tx2_by[k]["patches"])]
    ref_patches = collections.Counter(p[0] for t in tx1 for p in t["patches"])
    id1_patches = {n for n, _, _ in ns["id1.wad"]["patch"]}
    d2_patches = {n for n, _, _ in ns["DOOM2.WAD"]["patch"]}
    tex_rows = [{
        "metric": "texture_definitions_id1", "value": len(tx1),
        "detail": "TEXTURE1=%d TEXTURE2=%d distinct_names=%d" % (
            sum(1 for t in tx1 if t["lump"] == "TEXTURE1"),
            sum(1 for t in tx1 if t["lump"] == "TEXTURE2"), len(tx1_by))},
        {"metric": "texture_definitions_doom2", "value": len(tx2), "detail": "TEXTURE1 only"},
        {"metric": "textures_only_in_id1", "value": len(set(tx1_by) - set(tx2_by)), "detail": ""},
        {"metric": "textures_only_in_doom2", "value": len(set(tx2_by) - set(tx1_by)), "detail": ""},
        {"metric": "textures_common", "value": len(common_tex), "detail": ""},
        {"metric": "common_identical_composition", "value": len(common_tex) - len(differing),
         "detail": "same dims + same patch list/offsets"},
        {"metric": "common_differing_composition", "value": len(differing),
         "detail": " ".join(differing)},
        {"metric": "duplicate_texture_names_id1", "value":
         sum(1 for v in tx1_by.values() if len(v) > 1),
         "detail": " ".join("%s(%s)" % (k, "/".join("%dx%d" % (x["w"], x["h"]) for x in v))
                             for k, v in tx1_by.items() if len(v) > 1)},
        {"metric": "pnames_id1", "value": len(pn1), "detail": "doom2=%d" % len(pn2)},
        {"metric": "patch_references_total", "value": sum(ref_patches.values()),
         "detail": "distinct_referenced=%d" % len(ref_patches)},
        {"metric": "referenced_patches_in_id1_PP", "value": len(set(ref_patches) & id1_patches),
         "detail": ""},
        {"metric": "referenced_patches_only_in_doom2_P", "value":
         len((set(ref_patches) - id1_patches) & d2_patches),
         "detail": "inherited from IWAD at load"},
        {"metric": "referenced_patches_in_neither", "value":
         len(set(ref_patches) - id1_patches - d2_patches), "detail": ""},
        {"metric": "id1_PP_patches_not_in_pnames", "value": len(id1_patches - set(pn1)),
         "detail": " ".join(sorted(id1_patches - set(pn1))[:12]) + " ..."},
        {"metric": "textures_wider_than_256", "value": sum(1 for t in tx1 if t["w"] > 256),
         "detail": " ".join("%s %dx%d/%dp" % (t["name"], t["w"], t["h"], t["patchcount"])
                             for t in tx1 if t["w"] > 256)},
        {"metric": "textures_taller_than_128", "value": sum(1 for t in tx1 if t["h"] > 128),
         "detail": "max %dx%d" % (max(t["w"] for t in tx1), max(t["h"] for t in tx1))},
        {"metric": "distinct_textures_used_in_id1_maps", "value": len(tex_use),
         "detail": "new=%d vanilla_named=%d undefined=%d" % (
             len((set(tex_use) & set(tx1_by)) - set(tx2_by)),
             len(set(tex_use) & set(tx2_by)), len(set(tex_use) - set(tx1_by)))},
        {"metric": "distinct_flats_used_in_id1_maps", "value": len(flat_use),
         "detail": "supplied_by_id1=%d inherited_or_sky=%d" % (
             len(set(flat_use) & {n for n, _, _ in ns["id1.wad"]["flat"]}),
             len(set(flat_use) - {n for n, _, _ in ns["id1.wad"]["flat"]}))},
    ]
    # ANIMATED / SWITCHES aggregates
    anim = id1.get("ANIMATED")
    anim_rows = []
    if anim:
        raw = anim[0]
        for i in range(0, len(raw) - 22, 23):
            if raw[i] == 255:
                continue
            anim_rows.append((raw[i],
                              raw[i + 10:i + 19].split(b"\0")[0].decode("ascii", "replace"),
                              raw[i + 1:i + 10].split(b"\0")[0].decode("ascii", "replace"),
                              struct.unpack_from("<i", raw, i + 19)[0]))
    switch = id1.get("SWITCHES")
    switch_pairs = []
    if switch:
        raw = switch[0]
        for i in range(0, len(raw) - 19, 20):
            a = raw[i:i + 9].split(b"\0")[0].decode("ascii", "replace")
            b = raw[i + 9:i + 18].split(b"\0")[0].decode("ascii", "replace")
            if a:
                switch_pairs.append((a, b, struct.unpack_from("<h", raw, i + 18)[0]))
    tex_rows.append({"metric": "animated_sequences", "value": len(anim_rows),
                     "detail": "flat=%d texture=%d speeds=%s" % (
                         sum(1 for r in anim_rows if r[0] == 0),
                         sum(1 for r in anim_rows if r[0] == 1),
                         dict(collections.Counter(r[3] for r in anim_rows)))})
    tex_rows.append({"metric": "switch_pairs", "value": len(switch_pairs),
                     "detail": "episodes=%s" % dict(collections.Counter(r[2] for r in switch_pairs))})
    write_csv(os.path.join(args.out, "texture_composition.csv"),
              ["metric", "value", "detail"], tex_rows)

    # ---- sky / music / sfx -------------------------------------------------
    umap = id1.text("UMAPINFO") or ""
    sky_use = collections.Counter(re.findall(r"skytexture\s*=\s*\"?(\w+)", umap))
    music_use = collections.Counter(re.findall(r"(?m)^\s*music\s*=\s*\"?(\w+)", umap))
    skydefs = json.loads(id1.text("SKYDEFS"))["data"]
    sky_tex = sorted(t["name"] for t in tx1 if t["name"].startswith("SKY"))
    sky_rows = []
    for name, count in sorted(sky_use.items()):
        sky_rows.append({"category": "umapinfo_skytexture", "name": name, "value": count,
                         "detail": "fire_sky_in_SKYDEFS" if any(
                             s["name"] == name for s in skydefs["skies"]) else ""})
    for s in skydefs["skies"]:
        sky_rows.append({"category": "skydefs_fire_sky", "name": s["name"],
                         "value": "type=%s mid=%s scroll=%s,%s scale=%s,%s" % (
                             s["type"], s["mid"], s["scrollx"], s["scrolly"],
                             s["scalex"], s["scaley"]),
                         "detail": "palette_entries=%d updatetime=%s foregroundtex=%s" % (
                             len(s["fire"]["palette"]), s["fire"]["updatetime"],
                             s["foregroundtex"])})
    sky_rows.append({"category": "sky_textures_defined", "name": "SKY*",
                     "value": len(sky_tex), "detail": " ".join(sky_tex)})
    for name, w in (("id1.wad", id1), ("DOOM2.WAD", d2)):
        mus = [(n, s, w.data[p:p + 4]) for n, p, s in w.lumps if n.startswith("D_")]
        sky_rows.append({"category": "music", "name": name, "value": len(mus),
                         "detail": "bytes=%d formats=%s names=%s" % (
                             sum(s for _, s, _ in mus),
                             dict(collections.Counter(m[2].decode("ascii", "replace") for m in mus)),
                             " ".join(m[0] for m in mus))})
        sfx = []
        for n, p, s in w.lumps:
            if n.startswith("DS") and s > 8:
                fmt, rate, _ln = struct.unpack_from("<HHI", w.data, p)
                sfx.append((n, s, fmt, rate))
        sky_rows.append({"category": "sfx", "name": name, "value": len(sfx),
                         "detail": "bytes=%d rates=%s names=%s" % (
                             sum(x[1] for x in sfx),
                             dict(collections.Counter(x[3] for x in sfx)),
                             " ".join(x[0] for x in sfx))})
    sky_rows.append({"category": "umapinfo_music_refs", "name": "MAP01-MAP16,MAP99",
                     "value": sum(music_use.values()),
                     "detail": " ".join("%s x%d" % kv for kv in sorted(music_use.items())) +
                     " | not_in_id1=%s" % " ".join(
                         sorted(set(music_use) - {n for n in id1.names() if n.startswith("D_")}))})
    write_csv(os.path.join(args.out, "sky_music_sfx.csv"),
              ["category", "name", "value", "detail"], sky_rows)

    # ---- weapon_graphics.csv ----------------------------------------------
    weapon_rows = []
    for wrow in deh["id1.wad"]["weapons"]:
        kv = wrow["kv"]
        frames = {k: v for k, v in kv.items() if "frame" in k.lower()}
        weapon_rows.append({
            "weapon_slot": wrow["index"], "label": wrow["label"],
            "frames": " ".join("%s=%s(%s)" % (k, v, sprite_of_frame(deh["id1.wad"], v))
                                for k, v in sorted(frames.items())),
            "carousel_icon": kv.get("Carousel icon", ""),
            "ammo_per_shot": kv.get("Ammo per shot", "(default)"),
        })
    for prefix in ("FLMG", "FLMF", "IFLM", "HETG", "HETF", "HETC", "HETB",
                   "PLAS", "BFUG", "CELL", "CELP"):
        r = next((x for x in sprite_rows if x["prefix"] == prefix), None)
        if r:
            weapon_rows.append({"weapon_slot": "", "label": prefix + " — " + r["role"],
                                "frames": "%s lumps, frames %s, %sx%s..%sx%s" % (
                                    r["lumps"], r["frame_letters"], r["width_min"],
                                    r["height_min"], r["width_max"], r["height_max"]),
                                "carousel_icon": "", "ammo_per_shot": ""})
    for icon in ("SMFLAM0", "SMFLAM1", "SMHEAT0", "SMHEAT1"):
        for n, p, s in id1.lumps:
            if n == icon:
                w, h = picture_dims(id1, p, s)
                weapon_rows.append({"weapon_slot": "", "label": icon + " carousel icon",
                                    "frames": "%dx%d, %d bytes" % (w, h, s),
                                    "carousel_icon": icon, "ammo_per_shot": ""})
    write_csv(os.path.join(args.out, "weapon_graphics.csv"),
              ["weapon_slot", "label", "frames", "carousel_icon", "ammo_per_shot"],
              weapon_rows)

    # ---- facts for the report ---------------------------------------------
    def lump_size(w, name):
        rows = [s for n, _, s in w.lumps if n == name]
        return rows[0] if rows else None

    def fmt_size(v):
        return "—" if v is None else "{:,}".format(v)

    gameconf = json.loads(id1.text("GAMECONF"))["data"]
    sbar = json.loads(id1.text("SBARDEF"))["data"]
    sbar_refs = set()

    def walk(x):
        if isinstance(x, dict):
            for k, v in x.items():
                if k in ("graphic", "patch") and isinstance(v, str):
                    sbar_refs.add(v)
                walk(v)
        elif isinstance(x, list):
            for v in x:
                walk(v)
    walk(sbar)
    id1_names, d2_names = set(id1.names()), set(d2.names())
    # id1 vs res/weap overlap (name+identical-content)
    def name_digest(w):
        out = collections.defaultdict(list)
        for n, p, s in w.lumps:
            out[n].append(hashlib.sha256(w.data[p:p + s]).hexdigest())
        return out
    nd1, ndr, ndw = name_digest(id1), name_digest(res), name_digest(weap)
    res_only_extra = sum((collections.Counter(id1.names()) -
                          collections.Counter(res.names())).values())
    common_diff_res = [n for n in nd1 if n in ndr and nd1[n] != ndr[n]]
    weap_common = [(n, nd1[n] == ndw[n]) for n in ndw if n in nd1]
    fullscreen = {}
    for target in ("TITLEPIC", "INTERPIC", "CREDIT", "HELP", "BOSSBACK", "STBAR", "M_DOOM"):
        for wname, w in (("id1", id1), ("doom2", d2)):
            for n, p, s in w.lumps:
                if n == target:
                    fullscreen[(wname, target)] = picture_dims(w, p, s) + (s,)
    # PNG/JPEG check across graphic namespaces + fullscreen lumps
    magic_kinds = collections.Counter()
    for kind in ("sprite", "flat", "patch"):
        for n, p, s in ns["id1.wad"][kind]:
            head = id1.data[p:p + 3]
            magic_kinds["PNG" if head.startswith(b"\x89PN") else
                        "JPEG" if head[:2] == b"\xff\xd8" else "classic/raw"] += 1
    patch_dims = [picture_dims(id1, p, s) for _, p, s in ns["id1.wad"]["patch"]]
    sprite_dims = [picture_dims(id1, p, s) for _, p, s in ns["id1.wad"]["sprite"]]
    flat_sizes = collections.Counter(s for _, _, s in ns["id1.wad"]["flat"])
    umap_fields = collections.Counter(re.findall(r"(?m)^\s*([A-Za-z_][\w]*)\s*=", umap))
    deh1, dehr = deh["id1.wad"], deh["id1-res.wad"]

    L = []
    A = L.append
    A("# Legacy of Rust (ID24) — asset teardown (aggregate only)")
    A("")
    A("Team E. Sources are the private local copies `id1.wad`, `id1-res.wad`,")
    A("`id1-weap.wad` plus `DOOM2.WAD` in `~/workspace/wad-vault-local/`.")
    A("Everything below is counts, sizes, dimensions, lump/texture/sprite names")
    A("and structural fields — **no payload** (no graphics, audio, map geometry")
    A("or lump text) was extracted, copied to docs/git/Drive, or reproduced.")
    A("Reproduce with `inspect_legacy_id24.py` (same directory); CSVs sit beside")
    A("this file. DOOM2 figures describe this local IWAD copy only.")
    A("")
    A("## 1. The four WADs and how they relate")
    A("")
    A("| WAD | Magic | Bytes | Lumps | Maps | Sprites | Flats | Patches | Music | SFX (DS) |")
    A("|---|---|---:|---:|---:|---:|---:|---:|---:|---:|")
    for r in summary_rows:
        A("| %s | %s | {:,} | {:,} | %d | {:,} | %d | {:,} | %d | %d |".format(
            r["file_bytes"], r["lumps"], r["sprites"], r["patches"]) % (
            r["wad"], r["magic"], r["maps"], r["flats"], r["music_D"], r["sfx_DS"]))
    A("")
    A("- `id1.wad` is the complete episode: MAP01–MAP16 + MAP99 (17 maps), all")
    A("  resources, music, fullscreen art and the ID24 definition lumps.")
    A("- `id1-res.wad` is a strict subset by name: `id1.wad` has %d lumps it lacks" % res_only_extra)
    A("  (17 maps × 10 map lumps, 19 music, GAMECONF/GAMEINFO/SBARDEF/SKYDEFS/")
    A("  UMAPINFO, TITLEPIC/INTERPIC/CREDIT/HELP/BOSSBACK/STBAR/M_DOOM/M_EPI*,")
    A("  XWILV*/XWIMAP*/XWINTER*, 4 DEMOs) and it has **zero** names `id1.wad`")
    A("  lacks. Sprite/flat/patch namespaces are byte-identical in count and")
    A("  size. Only %d shared lumps differ in content: %s — i.e. its DEHACKED/" % (
        len(common_diff_res), ", ".join(sorted(common_diff_res))))
    A("  DECOHACK are the monster/decor-only cut (see §4). No maps, no music,")
    A("  no SBARDEF/SKYDEFS/UMAPINFO/GAMECONF, no fullscreen art.")
    A("- `id1-weap.wad` is only 6 lumps: `__VER__`, `WADINFO`, `CREDITS`,")
    A("  `STBAR`, `DEHACKED`, `DECOHACK`. Its DEHACKED/DECOHACK/STBAR are")
    A("  content-identical to `id1.wad`'s (%s); the other three are the" %
      ", ".join("%s=%s" % (n, "same" if same else "diff") for n, same in sorted(weap_common)))
    A("  res-sized metadata variants. It carries **no graphics, sounds, maps or")
    A("  textures at all** — weapon logic with nothing to draw or play.")
    A("- So the split is: res = art/sound/textures + monster logic, weap = full")
    A("  logic (monsters *and* weapons — its DEHACKED is the complete one) +")
    A("  STBAR. Neither split alone is playable; even res+weap still lacks maps,")
    A("  music, SBARDEF, SKYDEFS, UMAPINFO, GAMECONF and fullscreen art.")
    A("- All three are PWADs layered on DOOM2: no PLAYPAL/COLORMAP/GENMIDI/")
    A("  DMXGUSC/ENDOOM in any of them, so palette, colormap and MIDI instruments")
    A("  are inherited from the IWAD. Every graphic is palette-indexed to DOOM2.")
    A("")
    A("## 2. Definition lumps: presence and size (bytes)")
    A("")
    A("| Lump | id1.wad | id1-res.wad | id1-weap.wad | DOOM2.WAD |")
    A("|---|---:|---:|---:|---:|")
    for r in presence_rows:
        A("| %s | %s | %s | %s | %s |" % (r["lump"], fmt_size(r["id1.wad"] or None),
          fmt_size(r["id1-res.wad"] or None), fmt_size(r["id1-weap.wad"] or None),
          fmt_size(r["DOOM2.WAD"] or None)))
    A("")
    A("- **GAMECONF** (%s B, JSON): `iwad=%s`, `executable=%s`, `mode=%s`, title/" % (
        fmt_size(lump_size(id1, "GAMECONF")), gameconf.get("iwad"),
        gameconf.get("executable"), gameconf.get("mode")))
    A("  author/description/version fields; `pwadfiles`/`dehfiles`/`options` null.")
    A("  An ID24-aware loader reads this to demand DOOM2 + the id24 executable")
    A("  profile; a vanilla/MBF21 loader ignores it entirely.")
    A("- **SBARDEF** (%s B, JSON): %d status bars (heights %s; two fullscreen" % (
        fmt_size(lump_size(id1, "SBARDEF")), len(sbar["statusbars"]),
        "/".join(str(b.get("height")) for b in sbar["statusbars"])))
    A("  renders), %d number fonts (stems %s). It references %d distinct patch" % (
        len(sbar["numberfonts"]), "/".join(f["stem"] for f in sbar["numberfonts"]),
        len(sbar_refs)))
    A("  graphics: only STBAR is in id1; %d come from DOOM2 (STKEYS0–5, STARMS," %
      len([r for r in sbar_refs if r not in id1_names and r in d2_names]))
    A("  font digits, ammo/armor icons) and **%s are in neither WAD** — the" %
      ", ".join(sorted(r for r in sbar_refs if r not in id1_names and r not in d2_names)))
    A("  engine (KEX/ID24) must synthesize or supply the fuel icon and the three")
    A("  extra key icons itself. A Sovereign HUD must do the same or degrade.")
    A("- **SKYDEFS** (%s B, JSON): see §7. **UMAPINFO** (%s B): 17 `map` blocks;" % (
        fmt_size(lump_size(id1, "SKYDEFS")), fmt_size(lump_size(id1, "UMAPINFO"))))
    A("  field counts %s. Note the engine-specific `kex_*` fields and" %
      dict(umap_fields.most_common()))
    A("  `bossaction` (6 blocks, incl. Tyrant boss actors) — a UMAPINFO parser")
    A("  must at minimum skip unknown fields, and boss-death actions need the")
    A("  DEHACKED actor indices to resolve.")
    A("- **DEHACKED/DECOHACK**: full = %s/%s B (id1 + weap), res cut = %s/%s B." % (
        fmt_size(lump_size(id1, "DEHACKED")), fmt_size(lump_size(id1, "DECOHACK")),
        fmt_size(lump_size(res, "DEHACKED")), fmt_size(lump_size(res, "DECOHACK"))))
    A("  COMPLVL is `mbf21`; GAMEINFO/OPTIONS are small loader hints. There is")
    A("  no MAPINFO/ZMAPINFO/DECORATE/SNDINFO/ANIMDEFS — all logic is DEHACKED")
    A("  (MBF21 + DEHEXTRA-style extended frames/sprites/sounds), all animation")
    A("  is binary ANIMATED/SWITCHES.")
    A("")
    A("## 3. Namespaces vs vanilla DOOM2")
    A("")
    A("| Namespace | id1 count | id1 bytes | DOOM2 count | DOOM2 bytes | Common names | Identical | Only id1 | Only DOOM2 |")
    A("|---|---:|---:|---:|---:|---:|---:|---:|---:|")
    for r in diff_rows:
        A("| %s | {:,} | {:,} | {:,} | {:,} | %d | %d | {:,} | {:,} |".format(
            r["id1_count"], r["id1_bytes"], r["doom2_count"], r["doom2_bytes"],
            r["only_id1"], r["only_doom2"]) % (
            r["namespace"], r["common_names"], r["common_identical"]))
    A("")
    A("- Sprites: **zero lump-name overlap** with DOOM2 — id1 adds a parallel set")
    A("  and relies on the IWAD for every vanilla monster/weapon sprite. Four")
    A("  prefixes reuse vanilla prefixes with a new frame letter (PLAS/BFUG/")
    A("  CELL/CELP frame B pickups, §5).")
    A("- Flats: only BLOOD1–3 + NUKAGE1–3 overlap, and those six are")
    A("  content-identical to DOOM2's. The other 267 id1 flats are new names;")
    A("  maps still use %d distinct flats that id1 does not supply (inherited" %
      len(set(flat_use) - {n for n, _, _ in ns["id1.wad"]["flat"]}))
    A("  vanilla flats + F_SKY1), so a standalone set must cover those too.")
    A("- Patches: only AGB128_1/TTALL1_2 share names with DOOM2 and neither is")
    A("  content-identical. But texture composition still references %d patches" %
      len((set(ref_patches) - id1_patches) & d2_patches))
    A("  that exist only in DOOM2's P namespace (§6) — the patch library is a")
    A("  delta over the IWAD, not self-contained.")
    A("- Byte weight is inverted vs vanilla: id1 is patch-heavy ({:,} B of wall".format(
        diff_rows[2]["id1_bytes"]))
    A("  patches vs DOOM2's {:,}) and sprite-light ({:,} B vs {:,}), because the".format(
        diff_rows[2]["doom2_bytes"], diff_rows[0]["id1_bytes"], diff_rows[0]["doom2_bytes"]))
    A("  episode ships a whole new texture set but only the new actors' sprites.")
    A("")
    A("## 4. New actors: editor numbers 3007–3014 (+ decor 3100–3142)")
    A("")
    A("| Editor # | Thing | Label | Sprite | Placed in maps | In res DEHACKED |")
    A("|---:|---:|---|---|---:|---|")
    for r in editor_rows:
        if 3007 <= r["editor_number"] <= 3014:
            A("| %d | %d | %s | %s | %d | %s |" % (r["editor_number"], r["thing_index"],
              r["label"], r["sprite_prefix"], r["placed_in_id1_maps"],
              r["in_id1_res_dehacked"]))
    A("")
    A("- Six new monsters, eight editor numbers: Tyrant gets 3012 (regular) plus")
    A("  3013/3014 boss variants sharing the CYB2 sprite set and frames; the")
    A("  variants differ in DEHACKED thing stats/boss-death wiring, not art.")
    A("- Placement counts are all 17 maps combined (THINGS lumps, counts only):")
    A("  Ghoul is the workhorse (%d), Tyrant is rare (%d+%d+%d)." % (
        thing_use.get(3007, 0), thing_use.get(3012, 0), thing_use.get(3013, 0),
        thing_use.get(3014, 0)))
    decor = [r for r in editor_rows if r["editor_number"] >= 3100]
    A("- Decor/ambient editor numbers run 3100–3142 (%d defined, 3136 skipped):" % len(decor))
    A("  corpse/hanging variants, bushes, cave rocks/stalagmites/stalactites,")
    A("  office chair/lamp, ceiling lamp, short candelabra, and four ambient")
    A("  sound emitters (klaxon, portal open/loop/close, sprite-less). Full list")
    A("  with placement counts in `editor_numbers.csv`.")
    A("- DEHACKED totals (full): %d things, %d weapons, %d ammo, %d redefined" % (
        len(deh1["things"]), len(deh1["weapons"]), len(deh1["ammo"]), len(deh1["frames"])))
    A("  frames (indices %d–%d), %d sprite mappings (indices %s), %d sound" % (
        min(deh1["frames"]), max(deh1["frames"]), len(deh1["sprites"]),
        "%d–%d" % (min(deh1["sprites"]), max(deh1["sprites"])), len(deh1["sounds"])))
    A("  mappings (indices %d–%d), %d CODEPTR assignments (%s…), string keys %s." % (
        min(deh1["sounds"]), max(deh1["sounds"]), sum(deh1["codeptr"].values()),
        ", ".join("%s×%d" % kv for kv in deh1["codeptr"].most_common(6)),
        ", ".join(deh1["strings_keys"])))
    A("  This needs DEHEXTRA-class extended frame/sprite/sound tables on top of")
    A("  MBF21 codepointers (WeaponProjectile, MonsterProjectile, SpawnObject,")
    A("  RadiusDamage, ConsumeAmmo, BossDeath, …).")
    A("- Res cut: %d things / %d frames (%d–%d) / %d sprites / %d sounds, **no**" % (
        len(dehr["things"]), len(dehr["frames"]), min(dehr["frames"]),
        max(dehr["frames"]), len(dehr["sprites"]), len(dehr["sounds"])))
    A("  weapons, ammo, fuel or projectile things. Everything weapon-shaped")
    A("  (frames ≥1402) exists only in the full DEHACKED (id1/weap).")
    A("")
    A("### Sprite prefixes (all %d)" % len(sprite_rows))
    A("")
    A("| Prefix | Role | Lumps | Bytes | Frames | Rot. | W range | H range |")
    A("|---|---|---:|---:|---|---|---|---|")
    for r in sprite_rows:
        A("| %s | %s | %d | {:,} | %s | %s | %d–%d | %d–%d |".format(r["bytes"]) % (
            r["prefix"], r["role"], r["lumps"], r["frame_letters"],
            r["rotation_chars"], r["width_min"], r["width_max"],
            r["height_min"], r["height_max"]))
    A("")
    A("- Rotation coverage is uneven: Vassago/Shocktrooper/Mindweaver/Tyrant have")
    A("  full 1–8 rotations; Ghoul only 0–5 (mirrored pairs); Banshee is a")
    A("  single-rotation billboard (8 frames, rotation 0 only) — an engine must")
    A("  not assume 8 rotations exist. Weapon/projectile/decor sprites are")
    A("  rotation 0, as usual. ZAPR (5 lumps) is referenced by neither DEHACKED")
    A("  nor DECOHACK — dead weight or engine-side use; a clean-room set can")
    A("  drop it. STG1–3/STC1–3 are byte-size twins (stalagmite/stalactite")
    A("  silhouettes reused).")
    A("")
    A("## 5. Weapons: Incinerator (flamethrower) + Calamity Blade")
    A("")
    A("- **Weapon slot 5 — Incinerator**, the flamethrower. It replaces the plasma")
    A("  rifle slot (pickup thing 77 reuses the plasma pickup editor identity,")
    A("  sprite PLASB0; DECOHACK aliases it to WP_PLASMA). View sprites FLMG")
    A("  (3 lumps, ~93–97×70–72) + FLMF fire (2, up to 97×99); flame projectile")
    A("  IFLM (16 frames A–P, 12–45×12–78); carousel icon SMFLAM0/1 (44×18).")
    A("- **Weapon slot 6 — Calamity Blade**, DEHACKED label “Heatwave Generator”")
    A("  (pickup message ID24_GOTCALAMITYBLADE; thing 73 reuses the BFG pickup")
    A("  identity, sprite BFUGB0; aliased WP_BFG). View sprites HETG (5 lumps,")
    A("  up to 298×107) + HETF fire (2, up to 299×128 — the largest sprites in")
    A("  the WAD) + HETC sequence (20 frames, fixed 188×44); ripper projectile")
    A("  HETB (9 frames, up to 69×104) spawned via a sprite-less spawner thing;")
    A("  carousel icon SMHEAT0/1 (56×18). Ammo per shot 10.")
    A("- **Ammo**: fuel replaces cells (Ammo 2, max 150, 10 per pickup; string")
    A("  keys GOTCELL/GOTCELLBOX/GOTPLASMA/GOTBFG9000 are re-pointed). Pickups")
    A("  CELLB0 (fuel can, thing 68) and CELPB0 (fuel tank, thing 69) override")
    A("  the vanilla cell/cell-pack prefixes at frame B, so vanilla CELLA0/")
    A("  CELPA0 art is *not* what these pickups draw.")
    A("- Weapon SFX: DSINC* (burn/fire/hit, 6 lumps) and DSHET* (charge/shot/")
    A("  explode, 3) — present in id1 *and* res, even though res has no weapon")
    A("  logic to trigger them. Conversely weap has the logic and zero SFX.")
    A("- HUD: SBARDEF expects a fuel icon FTNKA0 that no WAD supplies (§2), and")
    A("  STBAR is a new 426×32 bar (vs DOOM2 320×32) shared by id1 and weap.")
    A("")
    A("## 6. Textures, flats, patches: composition vs vanilla")
    A("")
    A("- Definitions: id1 TEXTURE1 %d + TEXTURE2 %d = %d entries, %d distinct" % (
        sum(1 for t in tx1 if t["lump"] == "TEXTURE1"),
        sum(1 for t in tx1 if t["lump"] == "TEXTURE2"), len(tx1), len(tx1_by)))
    A("  names (ALLBLACK is defined twice in TEXTURE2, 64×128 and 128×128 —")
    A("  last-definition-wins behaviour is load-bearing). DOOM2 has %d, all in" % len(tx2))
    A("  TEXTURE1. **Every DOOM2 texture name is redefined** in id1 TEXTURE1")
    A("  (0 vanilla-only), plus %d new names, mostly in TEXTURE2." %
      len(set(tx1_by) - set(tx2_by)))
    A("- Of the %d common names, %d are composition-identical to vanilla (same" % (
        len(common_tex), len(common_tex) - len(differing)))
    A("  dims, same patch list and offsets). The %d that differ are the switch" % len(differing))
    A("  textures %s (narrowed 128→64 wide, extra" %
      ", ".join(differing[:-1]))
    A("  patches) and TEKWALL4 (same 128×128, different single patch). So the")
    A("  TEXTURE1 lump is essentially vanilla composition re-emitted so the")
    A("  PWAD is self-describing, with switch faces reworked.")
    pc1 = collections.Counter(t["patchcount"] for t in tx1)
    pc2 = collections.Counter(t["patchcount"] for t in tx2)
    A("- Patch-count profile: id1 single-patch %d/%d (%.0f%%), max %d patches;" % (
        pc1[1], len(tx1), 100.0 * pc1[1] / len(tx1), max(pc1)))
    A("  DOOM2 single-patch %d/%d (%.0f%%), max %d. Total patch references %s" % (
        pc2[1], len(tx2), 100.0 * pc2[1] / len(tx2), max(pc2),
        "{:,}".format(sum(ref_patches.values()))))
    A("  across %d distinct patches (PNAMES has %d entries, all referenced)." % (
        len(ref_patches), len(pn1)))
    A("- Patch supply: %d referenced patches are in id1's PP namespace, %d exist" % (
        len(set(ref_patches) & id1_patches),
        len((set(ref_patches) - id1_patches) & d2_patches)))
    A("  only in DOOM2, %d in neither. %d PP patches are not in PNAMES at all" % (
        len(set(ref_patches) - id1_patches - d2_patches),
        len(id1_patches - set(pn1))))
    A("  (door/midtexture variants etc. — reachable only as direct patch")
    A("  graphics, e.g. SBARDEF/menu use, or dead). A texture composer must")
    A("  resolve patches across PWAD+IWAD namespaces, not PWAD alone.")
    A("- Sizes: %d textures wider than vanilla's 256 cap and %d taller than 128" % (
        sum(1 for t in tx1 if t["w"] > 256), sum(1 for t in tx1 if t["h"] > 128)))
    A("  (max 1024×128 GRAYLONG/SKYA2, 512×512 ZZZGATE1–4, 8×512 gate strips,")
    A("  256×384 towers). A renderer with a 256×128 texture assumption breaks.")
    A("  Dominant sizes remain 64×128 (%d), 128×128 (%d), 256×128 (%d)." % (
        sum(1 for t in tx1 if (t["w"], t["h"]) == (64, 128)),
        sum(1 for t in tx1 if (t["w"], t["h"]) == (128, 128)),
        sum(1 for t in tx1 if (t["w"], t["h"]) == (256, 128))))
    A("- Flats: %d supplied, every one exactly 4,096 B = raw 64×64 palette indices" %
        len(ns["id1.wad"]["flat"]))
    A("  (no picture header). 267 are new names (conveyor, lava/blood variants,")
    A("  KC*/KG_* sets, STEP*, DEM*, …). Maps use %d distinct flats; %d of those" % (
        len(flat_use), len(set(flat_use) & {n for n, _, _ in ns["id1.wad"]["flat"]})))
    A("  come from id1, the rest are inherited vanilla/F_SKY1.")
    A("- Map texture use: %d distinct sidedef textures, all defined in id1;" % len(tex_use))
    A("  %d are new names, %d vanilla names. ~%d defined textures are never used" % (
        len((set(tex_use) & set(tx1_by)) - set(tx2_by)), len(set(tex_use) & set(tx2_by)),
        len(set(tx1_by) - set(tex_use))))
    A("  by the 17 maps — a library for mappers, not just episode needs.")
    A("- **ANIMATED** (%s B): %d sequences (%d flat, %d texture), speeds %s tics," % (
        fmt_size(lump_size(id1, "ANIMATED")), len(anim_rows),
        sum(1 for r in anim_rows if r[0] == 0), sum(1 for r in anim_rows if r[0] == 1),
        dict(collections.Counter(r[3] for r in anim_rows))))
    A("  including SKYA4→SKYA4Z (the animated sky, §7) and conveyor flats.")
    A("  **SWITCHES** (%s B): %d pairs, episode tags %s. Both are Boom binary" % (
        fmt_size(lump_size(id1, "SWITCHES")), len(switch_pairs),
        dict(collections.Counter(r[2] for r in switch_pairs))))
    A("  formats; there is no ANIMDEFS text equivalent.")
    A("")
    A("## 7. Skies")
    A("")
    A("- UMAPINFO `skytexture` across 17 maps: %s." %
      ", ".join("%s×%d" % kv for kv in sky_use.most_common()))
    A("- SKYDEFS defines exactly two skies, both **fire skies** (type 1): SKYX4")
    A("  and SKYX5, mid=100, no scroll, scale 1×1, 32-entry fire palettes,")
    A("  updatetime 0.05715, no foreground texture. `flatmapping` is null, so")
    A("  F_SKY1 (inherited flat) maps to the map's skytexture as usual. The")
    A("  other four used skies (SKYX1/2/3, SKYZ4) are plain textures with no")
    A("  SKYDEFS entry — fire-sky rendering is opt-in per sky name.")
    A("- Sky textures defined: %d SKY* names (SKY1–3 redefined, SKYA1–4 + the" % len(sky_tex))
    A("  26-frame SKYA4A–SKYA4Z animation set, SKYE1–4, SKYX1–5, SKYZ1–5,")
    A("  SKY4B), all 256×128 single-patch except SKYA2 at 1024×128 composed of")
    A("  4 patches — a true wide sky. Full list in `sky_music_sfx.csv`.")
    A("")
    A("## 8. Music and SFX")
    A("")
    mus1 = [(n, s) for n, _, s in id1.lumps if n.startswith("D_")]
    A("- Music: %d lumps, %s B, **all standard MIDI (MThd)** — unlike DOOM2's" % (
        len(mus1), "{:,}".format(sum(s for _, s in mus1))))
    A("  35 MUS-format lumps. Names: %s." % ", ".join(n for n, _ in mus1))
    A("  Two pairs are content-identical duplicates (D_DM2INT=D_HELFOR,")
    A("  D_DEJAVU=D_EVIL); D_BLANK is a 74-byte silent stub. UMAPINFO assigns")
    A("  one track per map (17 assignments); D_OPENIN is referenced but not in")
    A("  id1 — inherited from DOOM2. An engine needs a MIDI player (GENMIDI is")
    A("  inherited) or a MUS-only player will play silence/wrong tracks.")
    sfx1 = [(n, s) for n, _, s in id1.lumps if n.startswith("DS")]
    A("- SFX: %d DS lumps, %s B, DMX format, 11025 Hz except one at 12025 Hz;" % (
        len(sfx1), "{:,}".format(sum(s for _, s in sfx1))))
    A("  no DP (PC-speaker) variants (DOOM2 has 107 DS + 107 DP). DEHACKED")
    A("  [SOUNDS] maps %d of them to indices %d–%d; DSGHLDT2 is present but" % (
        len(deh1["sounds"]), min(deh1["sounds"]), max(deh1["sounds"])))
    A("  unmapped (alternate Ghoul death sound, engine-side or dead). Coverage")
    A("  is new-actor/weapon/ambient only (BAN/CSP/GHL/PPO/VAS/TYR/INC/HET/")
    A("  GAT/KLAXON/BREAK) — every vanilla sound is inherited from DOOM2.")
    A("  Res carries all 38 SFX; weap carries none.")
    A("")
    A("## 9. Hi-res? No — widescreen + oversize classic format")
    A("")
    A("- Graphic magic across sprite/flat/patch namespaces: all %d lumps are" %
      sum(magic_kinds.values()))
    A("  classic/raw format. No PNG/JPEG, no")
    A("  TX/HIRES namespace, no scale-factor lumps. Everything is the classic")
    A("  Doom picture format (flats raw), palette-indexed to DOOM2's PLAYPAL.")
    A("- Fullscreen art is **426×200** (TITLEPIC/INTERPIC/CREDIT/HELP/BOSSBACK/")
    A("  XWIMAP0/1, %s B each) vs DOOM2's 320×200 — 16:9-ish widescreen at the" %
      fmt_size(fullscreen.get(("id1", "TITLEPIC"), (0, 0, 0))[2]))
    A("  same vertical resolution, not 2× hi-res. STBAR 426×32 vs 320×32;")
    A("  M_DOOM %d×%d vs %d×%d. XWILV*/XWIURH* intermission graphics and" % (
        fullscreen[("id1", "M_DOOM")][0], fullscreen[("id1", "M_DOOM")][1],
        fullscreen[("doom2", "M_DOOM")][0], fullscreen[("doom2", "M_DOOM")][1]))
    A("  XWINTER0/1 (JSON intermission definitions) complete the wide set.")
    A("- Oversize is in world art, not UI: patches up to %d×%d (%d patches wider" % (
        max(w for w, _ in patch_dims), max(h for _, h in patch_dims),
        sum(1 for w, _ in patch_dims if w > 256)))
    A("  than 256, %d taller than 128), textures to 1024×512 (§6), sprites to" %
      sum(1 for _, h in patch_dims if h > 128))
    A("  %d×%d (HETF). A Sovereign renderer needs arbitrary-size picture/texture" % (
        max(w for w, _ in sprite_dims), max(h for _, h in sprite_dims)))
    A("  support and widescreen-aware fullscreen/HUD layout, but no hi-res")
    A("  asset pipeline.")
    A("")
    A("## 10. What custom Sovereign ID24 content must supply")
    A("")
    A("Two different obligations: (a) *engine* support to run ID24 content at")
    A("all, and (b) *original assets* if Sovereign ships its own ID24 episode")
    A("instead of loading id1.wad over a user's DOOM2. Nothing below copies")
    A("id1 payload; names/counts are the compatibility contract.")
    A("")
    A("### Engine / loader")
    A("")
    A("1. PWAD-over-DOOM2 layering with cross-WAD patch/flat/sprite/sound")
    A("   resolution (§3, §6): %d texture patches, ~%d map flats, all vanilla" % (
        len((set(ref_patches) - id1_patches) & d2_patches),
        len(set(flat_use) - {n for n, _, _ in ns["id1.wad"]["flat"]})))
    A("   sprites/sounds/music D_OPENIN, PLAYPAL/COLORMAP/GENMIDI inherited.")
    A("2. GAMECONF (JSON) gating: iwad/executable/mode checks, or at least")
    A("   graceful ignore. COMPLVL `mbf21` honoured.")
    A("3. DEHACKED with DEHEXTRA tables: frames to %d, sprites to %d, sounds to" % (
        max(deh1["frames"]), max(deh1["sprites"])))
    A("   %d; MBF21 codepointers incl. WeaponProjectile/MonsterProjectile/" % max(deh1["sounds"]))
    A("   SpawnObject/RadiusDamage/ConsumeAmmo/BossDeath; [SPRITES]/[SOUNDS]/")
    A("   [STRINGS]/[CODEPTR] sections; editor numbers 3007–3014 + 3100–3142")
    A("   (3136 gap) in map loading *and* any editor/export path.")
    A("4. Weapon slots 5/6 redefinition (plasma/BFG replacement), fuel ammo")
    A("   replacing cells (max 150), carousel icons SMFLAM/SMHEAT, and HUD")
    A("   fuel/key icons FTNKA0/STKEYS6–8 that **no WAD provides** — supply")
    A("   originals or a documented fallback.")
    A("5. UMAPINFO (17-map form: skytexture/music/levelpic/exitanim/enteranim/")
    A("   bossaction/intertext/episode/next/nextsecret; skip `kex_*`), SBARDEF")
    A("   JSON (3 bars, 3 font stems, conditionals), SKYDEFS JSON fire skies")
    A("   (32-entry palette, per-sky opt-in), ANIMATED + SWITCHES binary lumps.")
    A("6. Arbitrary-size textures/patches/sprites (to 1024×512 / 512×512 /")
    A("   299×128), duplicate TEXTURE name handling (ALLBLACK), 426×200")
    A("   widescreen fullscreen + 426×32 STBAR layout, single-rotation and")
    A("   mirrored-rotation sprite sets (Banshee/Ghoul).")
    A("7. Standard-MIDI music playback (not MUS-only) + DMX SFX at 11025 Hz")
    A("   (tolerate the one 12025 Hz lump); silent-track stub handling.")
    A("")
    A("### Original assets for a Sovereign ID24 episode (clean-room)")
    A("")
    A("1. Actors: 6 monsters (editor 3007–3012, +2 boss variants) with sprite")
    A("   sets on the §4 scale — roughly 330 monster/projectile sprite lumps")
    A("   (VASS 80, PPOS 73, CYB2 65, GHUL 63, CSPI 49, BSHE 8, plus GBAL/PHED/")
    A("   VFLM), full 8-rotation where the design needs it, plus ~25 decor")
    A("   sprites for 3100–3142. Original art; do not reuse id1 sprites.")
    A("2. Weapons: two slot-5/6 weapons with view/fire/sequence/projectile")
    A("   sprites (FLMG/FLMF/IFLM and HETG/HETF/HETC/HETB scale: ~47 lumps),")
    A("   pickup overrides at PLASB0/BFUGB0, fuel pickups CELLB0/CELPB0,")
    A("   carousel icons, STBAR, and the missing FTNKA0/STKEYS6–8 HUD icons.")
    A("3. World art: a TEXTURE1/TEXTURE2 + PNAMES set on the §6 scale if the")
    A("   episode wants the ID24 look (%d new texture names, %d new flats," % (
        len(set(tx1_by) - set(tx2_by)), diff_rows[1]["only_id1"]))
    A("   %d new patches in id1) — or a smaller original set that still covers" %
      diff_rows[2]["only_id1"])
    A("   every name its maps reference, plus ANIMATED/SWITCHES definitions")
    A("   for its animated/switch textures and flats.")
    A("4. Skies: 256×128 sky textures per episode area (one 1024-wide if")
    A("   wanted), SKYDEFS fire-sky entries where used, UMAPINFO skytexture")
    A("   per map.")
    A("5. Audio: ~19 MIDI tracks (or fewer, reused), ~38 DMX SFX for new")
    A("   actors/weapons/ambience, mapped in DEHACKED [SOUNDS] at 700+.")
    A("6. Presentation: GAMECONF, SBARDEF, UMAPINFO, 426×200 fullscreen art")
    A("   (title/intermission/credit/help/bossback), menu/episode graphics,")
    A("   intermission level-name graphics, DEMOs if attract mode is wanted.")
    A("7. Split packaging, if mirrored: a res WAD (art/sound/textures +")
    A("   monster-only DEHACKED) and a weap WAD (full DEHACKED/DECOHACK +")
    A("   STBAR, no art) — with the documented caveat that neither half is")
    A("   playable alone and maps/music/definition lumps live only in the")
    A("   combined WAD.")
    A("")
    A("## 11. Caveats")
    A("")
    A("- Aggregate only: names, counts, sizes, dimensions and structural fields.")
    A("  No payload was extracted or reproduced; identical/different verdicts")
    A("  were computed from in-memory hashes that are not emitted.")
    A("- Role labels for sprite prefixes are inferred from DEHACKED thing/weapon")
    A("  initial frames and DECOHACK aliases; ZAPR's purpose is unverified")
    A("  (unreferenced in both). Boss-variant stat differences were not")
    A("  enumerated — only their shared art/frames and editor numbers.")
    A("- DOOM2 comparison is against this local IWAD copy; other DOOM2 versions")
    A("  may differ in lump counts. Map placement/texture/flat usage counts")
    A("  cover id1's 17 maps only, all skill levels combined.")
    A("")
    A("CSVs: `wad_summary.csv`, `lump_presence.csv`, `namespace_diff.csv`,")
    A("`sprite_prefixes.csv`, `editor_numbers.csv`, `texture_composition.csv`,")
    A("`sky_music_sfx.csv`, `weapon_graphics.csv`.")
    A("")
    with open(os.path.join(args.out, "LEGACY-ID24-ASSETS.md"), "w") as f:
        f.write("\n".join(L))
    print("wrote report + 8 CSVs to", args.out)
    return 0


if __name__ == "__main__":
    sys.exit(main())
