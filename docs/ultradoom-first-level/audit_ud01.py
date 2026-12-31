#!/usr/bin/env python3
"""UD01 polish audit: static fairness/readability data from the PWAD itself.
Original-content only; reads MAP01 lumps, no IWAD assets."""
import json, math, struct, sys
path = sys.argv[1] if len(sys.argv) > 1 else 'ud01-cold-open.wad'
d = open(path, 'rb').read()
n, off = struct.unpack_from('<ii', d, 4); lumps = {}
for i in range(n):
    o, s, name = struct.unpack_from('<ii8s', d, off + i * 16)
    lumps[name.split(b'\0')[0].decode()] = d[o:o + s]
def recs(name, size):
    b = lumps[name]; return [b[i:i + size] for i in range(0, len(b), size)]
def nm(r, o): return r[o:o + 8].split(b'\0')[0].decode()
verts = [struct.unpack_from('<hh', r, 0) for r in recs('VERTEXES', 4)]
sectors = [dict(floor=struct.unpack_from('<h', r, 0)[0], ceil=struct.unpack_from('<h', r, 2)[0],
                ff=nm(r, 4), cf=nm(r, 12), light=struct.unpack_from('<h', r, 20)[0],
                special=struct.unpack_from('<h', r, 22)[0]) for r in recs('SECTORS', 26)]
sides = [dict(xoff=struct.unpack_from('<h', r, 0)[0], up=nm(r, 4), lo=nm(r, 12),
              mid=nm(r, 20), sec=struct.unpack_from('<h', r, 28)[0]) for r in recs('SIDEDEFS', 30)]
lines = [dict(v1=v[0], v2=v[1], flags=v[2], special=v[3], s0=v[5], s1=v[6])
         for v in (struct.unpack_from('<HHHHHHH', r, 0) for r in recs('LINEDEFS', 14))]
things = [struct.unpack_from('<hhhhh', r, 0) for r in recs('THINGS', 10)]
NAMES = ["start-dock","corridor","hub","north-link","key-chamber","south-link",
 "south-armory","blue-door","exit-hall","secret","secret-door","crate-a","crate-b","crate-c"]
def sname(i): return NAMES[i] if i < len(NAMES) else f"sec{i}"
out = {"wad": path, "bytes": len(d), "openings": [], "one_sided_specials": [],
       "sealed_openings": [], "secret": {}, "ambush": {}, "hub": {}}
for li, l in enumerate(lines):
    a, b = verts[l['v1']], verts[l['v2']]
    length = round(math.hypot(b[0] - a[0], b[1] - a[1]))
    if l['s1'] == 0xFFFF:
        if l['special']:
            out["one_sided_specials"].append(dict(line=li, a=a, b=b, length=length,
                special=l['special'], tex=sides[l['s0']]['mid'], sector=sname(sides[l['s0']]['sec'])))
        continue
    s0, s1 = sides[l['s0']], sides[l['s1']]
    A, B = sectors[s0['sec']], sectors[s1['sec']]
    rec = dict(line=li, between=[sname(s0['sec']), sname(s1['sec'])], a=a, b=b, length=length,
               flags=l['flags'], special=l['special'],
               ceil=[A['ceil'], B['ceil']], floor=[A['floor'], B['floor']],
               light=[A['light'], B['light']],
               up=[s0['up'], s1['up']], lo=[s0['lo'], s1['lo']], mid=[s0['mid'], s1['mid']])
    out["openings"].append(rec)
    # sealed-opening bug class: passable (no impassable flag 1) + opaque mid
    if not (l['flags'] & 1) and l['special'] not in (1, 32) and (s0['mid'] != '-' or s1['mid'] != '-'):
        out["sealed_openings"].append(rec)
# secret telegraph: door face vs host wall texture
for o in out["openings"]:
    if set(o['between']) == {"start-dock", "secret-door"}:
        out["secret"]["door_line"] = o
out["secret"]["sector_special_9"] = [sname(i) for i, s in enumerate(sectors) if s['special'] == 9]
# ambush fairness: monster distance/angle from room entry point
HP = {3004: 20, 9: 30, 3001: 60, 3002: 150, 69: 500}
HITSCAN = {3004, 9}
ENTRIES = {  # entry point a player crosses, per room (authored layout)
 "start-dock": (128, 192), "corridor": (512, 192), "hub": (896, 192),
 "key-chamber": (1152, 896), "south-armory": (1152, -512), "exit-hall": (1664, 256)}
RECTS = [(0,0,512,384),(512,128,896,256),(896,-128,1536,640),(1024,640,1280,896),
 (896,896,1408,1280),(1024,-512,1280,-128),(768,-896,1536,-512),(1536,192,1664,320),
 (1664,0,2176,512),(128,416,384,640),(192,384,320,416),(1088,96,1216,224),(1280,384,1408,512),
 (1920,64,2048,192)]
def sector_of(x, y):
    rects = RECTS[:len(sectors)]
    c = [i for i, (x1, y1, x2, y2) in enumerate(rects) if x1 <= x <= x2 and y1 <= y <= y2]
    return min(c, key=lambda i: (rects[i][2]-rects[i][0])*(rects[i][3]-rects[i][1])) if c else None
for room, (ex, ey) in ENTRIES.items():
    ms = []
    for x, y, ang, typ, fl in things:
        if typ in HP and sector_of(x, y) == NAMES.index(room):
            ms.append(dict(type=typ, pos=[x, y], angle=ang, ambush_flag=bool(fl & 8),
                           hitscan=typ in HITSCAN, hp=HP[typ],
                           dist_from_entry=round(math.hypot(x - ex, y - ey))))
    out["ambush"][room] = dict(entry=[ex, ey], monsters=ms,
        hitscan_count=sum(m['hitscan'] for m in ms),
        min_dist=min((m['dist_from_entry'] for m in ms), default=None),
        total_hp=sum(m['hp'] for m in ms))
# hub readability: the two link doorways as seen from hub
out["hub"]["link_openings"] = [o for o in out["openings"]
    if set(o['between']) in ({"hub", "north-link"}, {"hub", "south-link"})]
out["hub"]["blue_door_openings"] = [o for o in out["openings"] if o['special'] == 32]
print(json.dumps(out, indent=1))
