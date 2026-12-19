#!/usr/bin/env python3
"""Team D census: textures/flats/palette/sprites in DOOM.WAD (Ultimate v1.9ud).

Route B clean-room evidence tool. Emits ONLY lump names, sizes, counts,
header dimensions (texture/picture w/h), and SHA-256 hashes. It never
writes image payloads, palette RGB values, colormap bytes, coordinates,
or any extracted lump. Input WAD is read in place (chmod 600 vault copy);
nothing is extracted.

Usage: census_textures_sprites.py [wad_path] [out_dir]
Defaults: ~/workspace/wad-vault-local/DOOM.WAD, script directory.
"""
import csv, hashlib, json, re, struct, sys
from collections import Counter, defaultdict
from pathlib import Path

WAD = Path(sys.argv[1]).expanduser() if len(sys.argv) > 1 else \
    Path.home() / "workspace/wad-vault-local/DOOM.WAD"
OUT = Path(sys.argv[2]).expanduser() if len(sys.argv) > 2 else Path(__file__).parent
OUT.mkdir(parents=True, exist_ok=True)

# --- Engine registry transcribed read-only from PR #11 head 4f35ef7 ---
# Renderer.kt SPRITE_PREFIX (thing editor number -> sprite prefix), lines 95-117.
RENDERER_SPRITE_PREFIX = {
    3004:"POSS",9:"SPOS",65:"CPOS",3001:"TROO",3002:"SARG",58:"SARG",
    3006:"SKUL",3005:"HEAD",3003:"BOSS",69:"BOS2",64:"VILE",66:"SKEL",
    67:"FATT",68:"BSPI",71:"PAIN",84:"SSWV",16:"CYBR",7:"SPID",72:"KEEN",
    2001:"SHOT",2002:"MGUN",2003:"LAUN",2004:"PLAS",2005:"CSAW",2006:"SGN2",
    2007:"BFUG",2008:"SHEL",2009:"ROCK",2010:"CELL",2011:"STIM",2012:"MEDI",
    2013:"SOUL",2014:"BON1",2015:"BON2",2018:"ARM1",2019:"ARM2",2022:"PINV",
    2023:"PSTR",2024:"PINS",2025:"SUIT",2026:"PMAP",2045:"PVIS",2046:"BROK",
    2047:"CELP",2048:"AMMO",2049:"SBOX",17:"CELP",2035:"BAR1",48:"ELEC",
    30:"COL1",31:"COL2",32:"COL3",33:"COL4",34:"CAND",35:"CBRA",36:"COL5",
    37:"COL6",38:"RSKU",39:"YSKU",40:"BSKU",41:"CEYE",42:"FSKU",43:"TRE1",
    44:"TBLU",45:"TGRN",46:"TRED",47:"SMIT",54:"TRE2",55:"SMBT",56:"SMGT",
    57:"SMRT",5:"BKEY",6:"YKEY",13:"RKEY",
    36864:"GHUL",36865:"BSHE",36866:"CSPI",36867:"PPOS",36868:"VASS",
    36869:"CYB2",36870:"CYB2",36871:"CYB2",
}
# VanillaContent.kt ID24 sprite= fields (editor numbers 36864+): same set as
# the ID24 tail of RENDERER_SPRITE_PREFIX above [verified by grep 16 Dec 2026].
# Simulator.kt Markers.ANIMATIONS (lines 6184-6208), tic/8 frame stepping.
ENGINE_ANIMATIONS = [
    ["NUKAGE1","NUKAGE2","NUKAGE3"],
    ["FWATER1","FWATER2","FWATER3","FWATER4"],
    ["SWATER1","SWATER2","SWATER3","SWATER4"],
    ["LAVA1","LAVA2","LAVA3","LAVA4"],
    ["BLOOD1","BLOOD2","BLOOD3"],
    ["RROCK05","RROCK06","RROCK07","RROCK08"],
    ["SLIME01","SLIME02","SLIME03","SLIME04"],
    ["SLIME05","SLIME06","SLIME07","SLIME08"],
    ["BFALL1","BFALL2","BFALL3","BFALL4"],
    ["SFALL1","SFALL2","SFALL3","SFALL4"],
    ["WFALL1","WFALL2","WFALL3","WFALL4"],
    ["DBRAIN1","DBRAIN2","DBRAIN3","DBRAIN4"],
    ["FIREBLU1","FIREBLU2"],
    ["FIRELAV3","FIRELAVA"],
    ["FIREMAG1","FIREMAG2","FIREMAG3"],
    ["FIREWALA","FIREWALB","FIREWALL"],
    ["GSTFONT1","GSTFONT2","GSTFONT3"],
    ["ROCKRED1","ROCKRED2","ROCKRED3"],
    ["SLADRIP1","SLADRIP2","SLADRIP3"],
    ["BLODGR1","BLODGR2","BLODGR3","BLODGR4"],
    ["BLODRIP1","BLODRIP2","BLODRIP3","BLODRIP4"],
]
ENGINE_HEAD = "4f35ef778bfe9649045a805ce97370c4ec375163"

data = WAD.read_bytes()
assert data[:4] in (b"IWAD", b"PWAD"), data[:4]
numlumps, dirofs = struct.unpack_from("<ii", data, 4)
lumps = []  # dict: index,name,offset,size,namespace,category
for i in range(numlumps):
    pos, size, raw = struct.unpack_from("<ii8s", data, dirofs + i * 16)
    name = raw.split(b"\0")[0].decode("ascii", "replace").upper()
    lumps.append(dict(index=i, name=name, offset=pos, size=size))

def lump_bytes(l): return data[l["offset"]:l["offset"] + l["size"]]
def sha(b): return hashlib.sha256(b).hexdigest()
by_name = {}
for l in lumps: by_name.setdefault(l["name"], []).append(l)
def last(name):
    v = by_name.get(name); return v[-1] if v else None

# --- namespace assignment (marker-delimited) + category ---
NS_START = {"S_START":"sprites","SS_START":"sprites",
            "F_START":"flats","FF_START":"flats",
            "P_START":"patches","PP_START":"patches"}
NS_END = {"S_END","SS_END","F_END","FF_END","P_END","PP_END"}
MAP_LUMPS = {"THINGS","LINEDEFS","SIDEDEFS","VERTEXES","SEGS","SSECTORS",
             "NODES","SECTORS","REJECT","BLOCKMAP","BEHAVIOR","TEXTMAP"}
MAP_RE = re.compile(r"^E[1-9]M[1-9]$|^MAP[0-9]{2}$")
ns, cur_map = None, None
for l in lumps:
    n = l["name"]
    if n in NS_START or re.fullmatch(r"[SFP][12]_START", n):
        base = {"S":"sprites","F":"flats","P":"patches"}[n[0]]
        l["namespace"], l["category"] = "marker", "namespace_marker"; ns = base; continue
    if n in NS_END or re.fullmatch(r"[SFP][12]_END", n):
        l["namespace"], l["category"] = "marker", "namespace_marker"; ns = None; continue
    if MAP_RE.match(n):
        cur_map = n; l["namespace"], l["category"] = "maps", "map_marker"; continue
    if cur_map and n in MAP_LUMPS:
        l["namespace"], l["category"] = "maps", "map_data"; l["map"] = cur_map; continue
    cur_map = None
    l["namespace"] = ns or "global"
    if ns: l["category"] = {"sprites":"sprite","flats":"flat","patches":"patch"}[ns]
    elif n.startswith("D_"): l["category"] = "music"
    elif n.startswith("DS") or n.startswith("DP"): l["category"] = "sound"
    elif n in ("PLAYPAL","COLORMAP","PNAMES","TEXTURE1","TEXTURE2",
               "GENMIDI","DMXGUS","ENDOOM"): l["category"] = "engine_table"
    elif n.startswith(("ST","WI","M_","AMMNUM","BRDR")) or n in (
            "TITLEPIC","CREDIT","HELP1","HELP2","VICTORY2","PFUB1","PFUB2",
            "END0","END1","END2","END3","END4","END5","END6","INTERPIC",
            "BOSSBACK","PFUB0"): l["category"] = "ui_graphic"
    elif n.startswith("DEMO"): l["category"] = "demo"
    else: l["category"] = "global_other"

def write_csv(fname, fields, rows):
    with open(OUT / fname, "w", newline="") as f:
        w = csv.DictWriter(f, fieldnames=fields); w.writeheader(); w.writerows(rows)
    return len(rows)

# --- 1. lump census ---
rows = [dict(index=l["index"], name=l["name"], namespace=l["namespace"],
             category=l["category"], size=l["size"],
             sha256=sha(lump_bytes(l)) if l["size"] else "")
        for l in lumps]
write_csv("lump-census.csv", list(rows[0]), rows)

ns_rows = []
for (namespace, category), grp in sorted(
        ((k, [l for l in lumps if (l["namespace"], l["category"]) == k])
         for k in sorted({(l["namespace"], l["category"]) for l in lumps}))):
    sizes = [l["size"] for l in grp]
    ns_rows.append(dict(namespace=namespace, category=category,
                        lumps=len(grp), total_bytes=sum(sizes),
                        min_size=min(sizes), max_size=max(sizes),
                        zero_size=sum(1 for s in sizes if s == 0),
                        distinct_names=len({l["name"] for l in grp})))
write_csv("namespace-summary.csv", list(ns_rows[0]), ns_rows)
dup_names = {n: len(v) for n, v in by_name.items() if len(v) > 1}

# --- 2. PNAMES + TEXTURE1/2 definitions (names/dims/patch counts only) ---
pnames = []
pl = last("PNAMES")
if pl:
    b = lump_bytes(pl); cnt = struct.unpack_from("<i", b, 0)[0]
    pnames = [b[4+i*8:12+i*8].split(b"\0")[0].decode("ascii","replace").upper()
              for i in range(cnt)]
textures = {}   # name -> dict(source,width,height,patch_count,masked,patches[])
for src in ("TEXTURE1", "TEXTURE2"):
    tl = last(src)
    if not tl: continue
    b = lump_bytes(tl); cnt = struct.unpack_from("<i", b, 0)[0]
    for i in range(cnt):
        off = struct.unpack_from("<i", b, 4 + i * 4)[0]
        name = b[off:off+8].split(b"\0")[0].decode("ascii","replace").upper()
        masked, w, h = struct.unpack_from("<ihh", b, off + 8)
        pcount = struct.unpack_from("<h", b, off + 20)[0]
        patches = []
        for j in range(pcount):
            pidx = struct.unpack_from("<h", b, off + 22 + j * 10 + 4)[0]
            patches.append(pnames[pidx] if 0 <= pidx < len(pnames) else f"?{pidx}")
        textures[name] = dict(name=name, source=src, width=w, height=h,
                              masked=masked, patch_count=pcount, patches=patches)
patch_refs = Counter(p for t in textures.values() for p in t["patches"])
patch_lumps = {l["name"]: l for l in lumps if l["namespace"] == "patches"}
write_csv("patches.csv",
          ["patch","in_pnames","pnames_index","lump_present","lump_size",
           "picture_width","picture_height","texture_refs"],
          [dict(patch=p, in_pnames=1, pnames_index=i,
                lump_present=1 if p in patch_lumps else 0,
                lump_size=patch_lumps[p]["size"] if p in patch_lumps else "",
                picture_width=(struct.unpack_from("<h", lump_bytes(patch_lumps[p]), 0)[0]
                               if p in patch_lumps and patch_lumps[p]["size"] >= 8 else ""),
                picture_height=(struct.unpack_from("<h", lump_bytes(patch_lumps[p]), 2)[0]
                                if p in patch_lumps and patch_lumps[p]["size"] >= 8 else ""),
                texture_refs=patch_refs.get(p, 0))
           for i, p in enumerate(pnames)] +
          [dict(patch=n, in_pnames=0, pnames_index="", lump_present=1,
                lump_size=l["size"],
                picture_width=struct.unpack_from("<h", lump_bytes(l), 0)[0] if l["size"] >= 8 else "",
                picture_height=struct.unpack_from("<h", lump_bytes(l), 2)[0] if l["size"] >= 8 else "",
                texture_refs=0)
           for n, l in sorted(patch_lumps.items()) if n not in pnames])

# --- 3. per-map usage: sidedef textures, sector flats, thing types ---
maps = [l["name"] for l in lumps if l["category"] == "map_marker"]
def map_lump(mapname, lumpname):
    seen = False
    for l in lumps:
        if l["name"] == mapname and l["category"] == "map_marker": seen = True; continue
        if seen and l["category"] == "map_marker": break
        if seen and l["name"] == lumpname: return l
    return None
def name8(b, o): return b[o:o+8].split(b"\0")[0].decode("ascii","replace").upper()

tex_use = defaultdict(Counter)    # (map,tex) -> upper/lower/middle
flat_use = defaultdict(Counter)   # (map,flat) -> floor/ceiling
thing_types = defaultdict(Counter)  # map -> type -> count (types only)
map_rows, sky_rows = [], []
for m in maps:
    ep = m[:2] if m.startswith("E") else "MAP"
    sd = map_lump(m, "SIDEDEFS"); b = lump_bytes(sd)
    for o in range(0, len(b) - 29, 30):
        for slot, off in (("upper", 4), ("lower", 12), ("middle", 20)):
            t = name8(b, o + off)
            if t and t != "-": tex_use[(m, t)][slot] += 1
    sec = map_lump(m, "SECTORS"); b = lump_bytes(sec)
    nsec = len(b) // 26
    for o in range(0, len(b) - 25, 26):
        for slot, off in (("floor", 4), ("ceiling", 12)):
            f = name8(b, o + off)
            if f and f != "-": flat_use[(m, f)][slot] += 1
    th = map_lump(m, "THINGS"); b = lump_bytes(th)
    for o in range(0, len(b) - 9, 10):
        thing_types[m][struct.unpack_from("<h", b, o + 6)[0]] += 1
    sky_ceil = flat_use.get((m, "F_SKY1"), Counter())["ceiling"]
    sky_floor = flat_use.get((m, "F_SKY1"), Counter())["floor"]
    map_rows.append(dict(
        map=m, episode=ep, sidedefs=sd["size"] // 30, sectors=nsec,
        things=sum(thing_types[m].values()),
        distinct_textures=len({t for (mm, t) in tex_use if mm == m}),
        texture_refs=sum(sum(c.values()) for (mm, t), c in tex_use.items() if mm == m),
        distinct_flats=len({f for (mm, f) in flat_use if mm == m}),
        flat_refs=sum(sum(c.values()) for (mm, f), c in flat_use.items() if mm == m),
        sky_ceiling_sectors=sky_ceil, sky_floor_sectors=sky_floor))
    sky_rows.append(dict(map=m, episode=ep, sectors=nsec,
                         f_sky1_ceiling_sectors=sky_ceil,
                         f_sky1_floor_sectors=sky_floor,
                         sky_texture_convention=f"SKY{ep[1]}" if ep.startswith("E") else ""))
write_csv("map-usage-summary.csv", list(map_rows[0]), map_rows)
write_csv("sky-by-map.csv", list(sky_rows[0]), sky_rows)
write_csv("texture-usage-by-map.csv",
          ["map","episode","texture","upper_refs","lower_refs","middle_refs","total_refs"],
          [dict(map=m, episode=m[:2], texture=t, upper_refs=c["upper"],
                lower_refs=c["lower"], middle_refs=c["middle"],
                total_refs=sum(c.values()))
           for (m, t), c in sorted(tex_use.items())])
write_csv("flat-usage-by-map.csv",
          ["map","episode","flat","floor_refs","ceiling_refs","total_refs"],
          [dict(map=m, episode=m[:2], flat=f, floor_refs=c["floor"],
                ceiling_refs=c["ceiling"], total_refs=sum(c.values()))
           for (m, f), c in sorted(flat_use.items())])

def agg(use):
    per_name = defaultdict(lambda: dict(refs=0, maps=set(), episodes=set(),
                                        slots=Counter()))
    for (m, n), c in use.items():
        a = per_name[n]; a["refs"] += sum(c.values()); a["maps"].add(m)
        a["episodes"].add(m[:2]); a["slots"].update(c)
    return per_name
tex_agg, flat_agg = agg(tex_use), agg(flat_use)
ep_rows = []
for kind, use in (("texture", tex_use), ("flat", flat_use)):
    per = defaultdict(lambda: dict(refs=0, maps=set()))
    for (m, n), c in use.items():
        a = per[(m[:2], n)]; a["refs"] += sum(c.values()); a["maps"].add(m)
    ep_rows += [dict(episode=e, kind=kind, name=n, refs=a["refs"],
                     maps_used=len(a["maps"]))
                for (e, n), a in sorted(per.items())]
write_csv("usage-by-episode.csv", list(ep_rows[0]), ep_rows)

flat_lumps = {l["name"]: l for l in lumps if l["namespace"] == "flats"}
write_csv("textures.csv",
          ["texture","source","width","height","masked","patch_count",
           "distinct_patches","used_refs","upper_refs","lower_refs",
           "middle_refs","maps_used","episodes_used"],
          [dict(texture=t["name"], source=t["source"], width=t["width"],
                height=t["height"], masked=t["masked"],
                patch_count=t["patch_count"],
                distinct_patches=len(set(t["patches"])),
                used_refs=tex_agg[t["name"]]["refs"] if t["name"] in tex_agg else 0,
                upper_refs=tex_agg[t["name"]]["slots"]["upper"] if t["name"] in tex_agg else 0,
                lower_refs=tex_agg[t["name"]]["slots"]["lower"] if t["name"] in tex_agg else 0,
                middle_refs=tex_agg[t["name"]]["slots"]["middle"] if t["name"] in tex_agg else 0,
                maps_used=len(tex_agg[t["name"]]["maps"]) if t["name"] in tex_agg else 0,
                episodes_used=";".join(sorted(tex_agg[t["name"]]["episodes"]))
                if t["name"] in tex_agg else "")
           for t in sorted(textures.values(), key=lambda x: x["name"])])
write_csv("flats.csv",
          ["flat","lump_size","used_refs","floor_refs","ceiling_refs",
           "maps_used","episodes_used"],
          [dict(flat=n, lump_size=l["size"],
                used_refs=flat_agg[n]["refs"] if n in flat_agg else 0,
                floor_refs=flat_agg[n]["slots"]["floor"] if n in flat_agg else 0,
                ceiling_refs=flat_agg[n]["slots"]["ceiling"] if n in flat_agg else 0,
                maps_used=len(flat_agg[n]["maps"]) if n in flat_agg else 0,
                episodes_used=";".join(sorted(flat_agg[n]["episodes"]))
                if n in flat_agg else "")
           for n, l in sorted(flat_lumps.items())])

# --- 4. animation + switch evidence ---
defined = set(textures) | set(flat_lumps)
anim_rows = []
for seq in ENGINE_ANIMATIONS:
    present = [n for n in seq if n in defined]
    kind = ("flat" if present and present[0] in flat_lumps else
            "texture" if present else "absent")
    used = {n: (tex_agg.get(n) or flat_agg.get(n)) for n in seq}
    anim_rows.append(dict(
        sequence=">".join(seq), kind=kind, engine_table=1,
        members=len(seq), present=len(present),
        missing=";".join(n for n in seq if n not in defined),
        used_refs=sum(a["refs"] for a in used.values() if a),
        maps_used=len(set().union(*[a["maps"] for a in used.values() if a]))
        if any(used.values()) else 0,
        episodes_used=";".join(sorted(set().union(
            *[a["episodes"] for a in used.values() if a]))) if any(used.values()) else ""))
# candidate numeric families present in WAD but not in engine table
engine_members = {n for s in ENGINE_ANIMATIONS for n in s}
fam = defaultdict(list)
for n in sorted(defined):
    m = re.fullmatch(r"(.+?)(\d+)", n)
    if m and n not in engine_members: fam[m.group(1)].append(n)
for stem, members in sorted(fam.items()):
    if len(members) >= 2:
        kind = "flat" if members[0] in flat_lumps else "texture"
        anim_rows.append(dict(
            sequence=">".join(members), kind=kind, engine_table=0,
            members=len(members), present=len(members), missing="",
            used_refs=sum((tex_agg.get(n) or flat_agg.get(n) or {"refs":0})["refs"]
                          for n in members),
            maps_used="", episodes_used=""))
write_csv("animation-sequences.csv", list(anim_rows[0]), anim_rows)

sw_rows = []
for n in sorted(textures):
    if n.startswith("SW1"):
        pair = "SW2" + n[3:]
        sw_rows.append(dict(off_texture=n, on_texture=pair,
                            on_present=1 if pair in textures else 0,
                            off_used_refs=tex_agg[n]["refs"] if n in tex_agg else 0,
                            on_used_refs=tex_agg[pair]["refs"] if pair in tex_agg else 0,
                            off_maps=len(tex_agg[n]["maps"]) if n in tex_agg else 0))
write_csv("switch-pairs.csv", list(sw_rows[0]), sw_rows)

# --- 5. PLAYPAL / COLORMAP (counts, sizes, hashes only) ---
pal_rows = []
for lumpname, unit, label in (("PLAYPAL", 768, "palette"), ("COLORMAP", 256, "colormap")):
    l = last(lumpname); b = lump_bytes(l) if l else b""
    pal_rows.append(dict(lump=lumpname, part="whole", index="",
                         size=len(b), sha256=sha(b) if b else ""))
    for i in range(len(b) // unit):
        pal_rows.append(dict(lump=lumpname, part=label, index=i, size=unit,
                             sha256=sha(b[i*unit:(i+1)*unit])))
write_csv("palette-colormap.csv", list(pal_rows[0]), pal_rows)

# --- 6. sprites: parse names, prefix/frame/rotation completeness ---
sprite_lumps = [l for l in lumps if l["namespace"] == "sprites"]
spr_rows, prefixes = [], defaultdict(lambda: dict(lumps=0, bytes=0, frames=defaultdict(set)))
for l in sprite_lumps:
    n = l["name"]; prefix, frame, rot = n[:4], n[4:5], n[5:6]
    frame2, rot2 = (n[6:7], n[7:8]) if len(n) >= 8 else ("", "")
    w = h = ""
    if l["size"] >= 8:
        w, h = struct.unpack_from("<hh", lump_bytes(l), 0)
    spr_rows.append(dict(name=n, prefix=prefix, frame=frame, rotation=rot,
                         mirror_frame=frame2, mirror_rotation=rot2,
                         size=l["size"], picture_width=w, picture_height=h,
                         sha256=sha(lump_bytes(l))))
    p = prefixes[prefix]; p["lumps"] += 1; p["bytes"] += l["size"]
    if frame and rot.isdigit(): p["frames"][frame].add(int(rot))
    if frame2 and rot2.isdigit(): p["frames"][frame2].add(int(rot2))
write_csv("sprites.csv", list(spr_rows[0]), spr_rows)

placed_types = Counter()
for m in maps: placed_types.update(thing_types[m])
prefix_thing_types = defaultdict(list)
for t, p in RENDERER_SPRITE_PREFIX.items(): prefix_thing_types[p].append(t)
pref_rows = []
for prefix in sorted(set(prefixes) | set(prefix_thing_types)):
    p = prefixes.get(prefix)
    frames = p["frames"] if p else {}
    def covered(frame):
        rots = frames.get(frame, set())
        return 8 if 0 in rots else len(rots & set(range(1, 9)))
    incomplete = [f"{f}:{covered(f)}/8" for f in sorted(frames) if covered(f) < 8]
    pref_rows.append(dict(
        prefix=prefix, in_wad=1 if p else 0,
        lumps=p["lumps"] if p else 0, total_bytes=p["bytes"] if p else 0,
        frame_letters="".join(sorted(frames)),
        frame_count=len(frames),
        frame_a_rotations_covered=covered("A") if p else 0,
        incomplete_frames=";".join(incomplete),
        engine_thing_types=";".join(str(t) for t in sorted(prefix_thing_types.get(prefix, []))),
        placed_things=sum(placed_types.get(t, 0)
                          for t in prefix_thing_types.get(prefix, []))))
write_csv("sprite-prefixes.csv", list(pref_rows[0]), pref_rows)
write_csv("sprite-registry-crosscheck.csv",
          ["thing_type","prefix","in_wad","frame_a_rotations_covered",
           "placed_in_36_maps","maps_with_type"],
          [dict(thing_type=t, prefix=p, in_wad=1 if p in prefixes else 0,
                frame_a_rotations_covered=next(
                    r["frame_a_rotations_covered"] for r in pref_rows if r["prefix"] == p),
                placed_in_36_maps=placed_types.get(t, 0),
                maps_with_type=sum(1 for m in maps if thing_types[m].get(t)))
           for t, p in sorted(RENDERER_SPRITE_PREFIX.items())])
write_csv("thing-types-placed.csv",
          ["thing_type","placed_in_36_maps","maps_with_type",
           "renderer_prefix","renderer_renders"],
          [dict(thing_type=t, placed_in_36_maps=c,
                maps_with_type=sum(1 for m in maps if thing_types[m].get(t)),
                renderer_prefix=RENDERER_SPRITE_PREFIX.get(t, ""),
                renderer_renders=1 if t in RENDERER_SPRITE_PREFIX else 0)
           for t, c in sorted(placed_types.items())])

summary = dict(
    wad=str(WAD), wad_bytes=len(data), wad_kind=data[:4].decode(),
    wad_sha256=sha(data), wad_md5=hashlib.md5(data).hexdigest(),
    numlumps=numlumps, maps=maps, duplicate_lump_names=dup_names,
    namespaces=ns_rows,
    pnames=len(pnames), textures_defined=len(textures),
    textures_textures1=sum(1 for t in textures.values() if t["source"] == "TEXTURE1"),
    textures_textures2=sum(1 for t in textures.values() if t["source"] == "TEXTURE2"),
    flats_defined=len(flat_lumps), patches_in_namespace=len(patch_lumps),
    pnames_missing_lump=[p for p in pnames if p not in patch_lumps],
    patch_lumps_not_in_pnames=sorted(set(patch_lumps) - set(pnames)),
    pnames_never_referenced=[p for p in pnames if patch_refs.get(p, 0) == 0],
    textures_used=len(tex_agg), textures_defined_unused=sorted(set(textures) - set(tex_agg)),
    textures_used_undefined=sorted(set(tex_agg) - set(textures)),
    flats_used=len(flat_agg), flats_defined_unused=sorted(set(flat_lumps) - set(flat_agg)),
    flats_used_undefined=sorted(set(flat_agg) - set(flat_lumps)),
    texture_refs_total=sum(a["refs"] for a in tex_agg.values()),
    flat_refs_total=sum(a["refs"] for a in flat_agg.values()),
    sky_textures={n: dict(defined=n in textures,
                          width=textures[n]["width"] if n in textures else None,
                          height=textures[n]["height"] if n in textures else None,
                          used_refs=tex_agg[n]["refs"] if n in tex_agg else 0)
                  for n in ("SKY1", "SKY2", "SKY3", "SKY4")},
    f_sky1_in_flats="F_SKY1" in flat_lumps,
    switch_pairs=len(sw_rows),
    switch_on_missing=[r["off_texture"] for r in sw_rows if not r["on_present"]],
    engine_animation_sequences=len(ENGINE_ANIMATIONS),
    sprite_lumps=len(sprite_lumps), sprite_prefixes_in_wad=len(prefixes),
    sprite_prefixes_engine=len(prefix_thing_types),
    engine_prefixes_absent_from_wad=sorted(set(prefix_thing_types) - set(prefixes)),
    wad_prefixes_not_in_engine=sorted(set(prefixes) - set(prefix_thing_types)),
    thing_types_placed=len(placed_types),
    placed_types_not_rendered=sorted(t for t in placed_types
                                     if t not in RENDERER_SPRITE_PREFIX),
    placed_things_not_rendered=sum(c for t, c in placed_types.items()
                                   if t not in RENDERER_SPRITE_PREFIX),
    playpal_distinct_palettes=len({r["sha256"] for r in pal_rows
                                   if r["part"] == "palette"}),
    colormap_distinct_maps=len({r["sha256"] for r in pal_rows
                                if r["part"] == "colormap"}),
    sprite_mirrored_lumps=sum(1 for r in spr_rows if r["mirror_frame"]),
    sprite_rotation0_lumps=sum(1 for r in spr_rows if r["rotation"] == "0"),
    sprite_frames_total=sum(r["frame_count"] for r in pref_rows),
    sprite_frames_incomplete=sum(1 for r in pref_rows
                                 if r["incomplete_frames"]),
    sky_ceiling_sectors_total=sum(r["sky_ceiling_sectors"] for r in map_rows),
    sky_floor_sectors_total=sum(r["sky_floor_sectors"] for r in map_rows),
    maps_with_sky_ceiling=sum(1 for r in map_rows if r["sky_ceiling_sectors"]),
    playpal_bytes=last("PLAYPAL")["size"] if last("PLAYPAL") else 0,
    colormap_bytes=last("COLORMAP")["size"] if last("COLORMAP") else 0,
    engine_pr11_head=ENGINE_HEAD,
)
(OUT / "summary.json").write_text(json.dumps(summary, indent=1) + "\n")
print(json.dumps({k: summary[k] for k in (
    "wad_bytes","numlumps","pnames","textures_defined","flats_defined",
    "sprite_lumps","sprite_prefixes_in_wad","textures_used","flats_used",
    "playpal_bytes","colormap_bytes")}, indent=1))
print("maps", len(maps), maps[0], maps[-1])
