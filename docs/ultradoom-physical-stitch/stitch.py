#!/usr/bin/env python3
"""UltraDooM physical-stitch prototype cluster A: E1M1+E1M2+E1M3 in ONE map.

Glenn locked 16 Dec 2026: as much physical stitching as possible, contiguous
world, vistas between missions (look out a window in E1M2, see E1M3).

Method (own builder, documented WAD format only):
 1. Parse the three maps from Glenn's private DOOM.WAD (vault, never git).
 2. Translate each map to a non-overlapping bbox slot in a row, 512u gaps.
 3. Tag renumber: per-map +1000 block, seam machinery 60000+.
 4. Add original connective sectors only: perimeter corridors, blast-door
    sectors, vista window strip. id room geometry is not redesigned; the
    arrangement pass below only splits linedefs where connective sectors
    overlap seam walls, and drops wall pieces interior to a connective
    sector (the opening).
 5. Arrangement: split every linedef at every intersection, classify each
    atomic segment by the sector on each side (point-in-sector), rebuild
    linedefs/sidedefs. Original textures/specials/flags preserved per side.
 6. Rebuild BSP (own partition builder), BLOCKMAP, REJECT (conservative:
    sector pairs whose bboxes are >2048u apart are rejected; nearer pairs
    stay visible so ambush/sound behaviour is never over-pruned).
 7. Exit switches E1M1/E1M2 removed (blast door replaces exit); E1M3
    normal exit kept as cluster exit; secret exit converted to normal
    exit for the prototype (full Op1: virtual secret seam to E1M9).
    Player starts E1M2/E1M3 become deathmatch starts.

Outputs (vault only, chmod 600): cluster-a.wad (PWAD, map E1M1) and
cluster-a-merged.wad (DOOM.WAD with E1M1 replaced, for engine proof).
Aggregate stats JSON in the work dir (no payload).
"""
import json, math, os, struct, hashlib
from fractions import Fraction

VAULT = "/home/hatch/workspace/wad-vault-local"
OUTDIR = os.path.join(VAULT, "cluster-a")
WORK = os.path.dirname(os.path.abspath(__file__))
os.makedirs(OUTDIR, exist_ok=True)
os.chmod(OUTDIR, 0o700)

# ---------------------------------------------------------------- WAD parse
def load_wad(path):
    data = open(path, "rb").read()
    kind = data[:4].decode()
    n, off = struct.unpack_from("<ii", data, 4)
    lumps = []
    for i in range(n):
        o, s, name = struct.unpack_from("<ii8s", data, off + i * 16)
        lumps.append((name.split(b"\0")[0].decode(), data[o:o + s]))
    return kind, lumps

def map_lumps(lumps, marker):
    i = [j for j, l in enumerate(lumps) if l[0] == marker][0]
    return {name: blob for name, blob in lumps[i + 1:i + 11]}

def name8(n):
    return n.encode()[:8].ljust(8, b"\0")

def unname(b):
    return b.split(b"\0")[0].decode()

# ---------------------------------------------------------------- map model
# sector: dict(floor,ceil,fflat,cflat,light,special,tag,src)
# side:   dict(xoff,yoff,upper,lower,mid,sector)
# line:   dict(a,b,flags,special,tag,front,back)  front/back = side dicts/None
# thing:  [x,y,angle,type,flags]
MAPS = ["E1M1", "E1M2", "E1M3"]
# translations: bbox slots in a row, 512u gaps, bottoms aligned y=0
# E1M1 bbox x[-768,3808] y[-4864,-2048]; E1M2 x[-2752,2560] y[-1152,2752];
# E1M3 x[-3296,928] y[-3408,-352]
OFFSET = {"E1M1": (768, 4864), "E1M2": (7840, 1152), "E1M3": (14208, 3408)}

kind, lumps = load_wad(os.path.join(VAULT, "DOOM.WAD"))
sectors, lines, things = [], [], []
src_stats = {}
for mi, mname in enumerate(MAPS):
    d = map_lumps(lumps, mname)
    ox, oy = OFFSET[mname]
    verts = [(x + ox, y + oy) for x, y in
             (struct.unpack_from("<hh", d["VERTEXES"], i * 4)
              for i in range(len(d["VERTEXES"]) // 4))]
    sec_base = len(sectors)
    for i in range(len(d["SECTORS"]) // 26):
        fl, ce, ff, cf, li, sp, tag = struct.unpack_from("<hh8s8shhh", d["SECTORS"], i * 26)
        sectors.append(dict(floor=fl, ceil=ce, fflat=unname(ff), cflat=unname(cf),
                            light=li, special=sp,
                            tag=(tag + 1000 * (mi + 1)) if tag else 0, src=mname))
    sides = []
    for i in range(len(d["SIDEDEFS"]) // 30):
        xo, yo, up, lo, mid, sec = struct.unpack_from("<hh8s8s8sh", d["SIDEDEFS"], i * 30)
        sides.append(dict(xoff=xo, yoff=yo, upper=unname(up), lower=unname(lo),
                          mid=unname(mid), sector=sec_base + sec))
    nlines = 0
    for i in range(len(d["LINEDEFS"]) // 14):
        v1, v2, flags, special, tag, s0, s1 = struct.unpack_from(
            "<HHHHHHH", d["LINEDEFS"], i * 14)
        if special in (11, 51) and mname != "E1M3":
            special = 0  # blast door replaces exit
        elif special == 51:
            special = 11  # prototype: secret exit -> cluster exit
        lines.append(dict(a=verts[v1], b=verts[v2], flags=flags, special=special,
                          tag=(tag + 1000 * (mi + 1)) if tag else 0,
                          front=sides[s0], back=(sides[s1] if s1 != 0xFFFF else None),
                          src=mname))
        nlines += 1
    nthings = 0
    for i in range(len(d["THINGS"]) // 10):
        x, y, ang, typ, fl = struct.unpack_from("<hhhhh", d["THINGS"], i * 10)
        if typ == 1 and mname != "E1M1":
            typ = 11  # deathmatch start
        things.append([x + ox, y + oy, ang, typ, fl])
        nthings += 1
    src_stats[mname] = dict(sectors=len(d["SECTORS"]) // 26, linedefs=nlines,
                            things=nthings, offset=[ox, oy])

# ------------------------------------------------------- connective sectors
# rect sector: x1,y1,x2,y2,floor,ceil,light,fflat,cflat,tex,kind
# kind: corridor | door | vista. Priority door > vista > corridor > original.
CONNECTIVE = []
def conn(x1, y1, x2, y2, floor, ceil, tex="STARTAN2", kind="corridor",
         light=160, fflat="FLOOR5_1", cflat="CEIL3_5"):
    CONNECTIVE.append(dict(rect=(x1, y1, x2, y2), floor=floor, ceil=ceil,
                           light=light, fflat=fflat, cflat=cflat, tex=tex,
                           kind=kind, src="seam"))
    return len(CONNECTIVE) - 1

# Corridor 1: E1M1 exit room (3680,64..128, floor-24) -> south channel ->
# E1M2 start room (7808,912, floor24). Channel floor 0 (steps of 24 both ends).
conn(3520, -384, 3840, 192, 0, 128)                    # exit connector
conn(3520, -384, 7968, -128, 0, 128)                   # south channel
conn(7648, -384, 7968, 1024, 0, 128)                   # start connector
conn(4608, -384, 4736, -128, 0, 0, tex="BIGDOOR2", kind="door", light=192)
# Corridor 2: E1M2 exit room (7584,3520, floor-232) -> north channel with
# stair rects (+24 each) -> east channel -> south channel -> E1M3 start
# (12736,64, floor64). Rise -208..64 over the north run.
conn(7424, 3392, 7744, 4288, -208, -80)                # exit connector
x = 7424
floor = -208
while x < 15264:
    conn(x, 4032, min(x + 512, 15520), 4288, floor, floor + 128)
    x += 512
    floor = min(floor + 24, 40)
conn(15264, -384, 15520, 4288, 40, 168)                # east channel
conn(12576, -384, 15520, -128, 40, 168)                # south channel
conn(12576, -384, 12896, 192, 40, 168)                 # start connector (step 24 to 64)
conn(10240, 4032, 10368, 4288, -64, -64, tex="BIGDOOR2", kind="door", light=192)
# Vista window: E1M2 outdoor ledge (sector3 floor176, east edge x10400)
# -> window strip (sill176/lintel232) -> E1M3 west stairwell (x10912).
conn(10240, 1152, 11072, 1664, 128, 320, tex="SUPPORT3", kind="vista",
     light=208, fflat="FLOOR7_1", cflat="F_SKY1")

conn_base = len(sectors)
for c in CONNECTIVE:
    sectors.append(dict(floor=c["floor"], ceil=c["ceil"], fflat=c["fflat"],
                        cflat=c["cflat"], light=c["light"], special=0, tag=0,
                        src="seam-" + c["kind"]))
# connective boundary segments (directed, sector on right)
for ci, c in enumerate(CONNECTIVE):
    x1, y1, x2, y2 = c["rect"]
    sec = conn_base + ci
    side = dict(xoff=0, yoff=0, upper=c["tex"], lower=c["tex"], mid=c["tex"],
                sector=sec)
    for a, b in [((x1, y2), (x2, y2)), ((x2, y2), (x2, y1)),
                 ((x2, y1), (x1, y1)), ((x1, y1), (x1, y2))]:
        lines.append(dict(a=a, b=b, flags=1, special=0, tag=0,
                          front=side, back=None, src="seam-" + c["kind"]))

# ---------------------------------------------------------- sector polygons
# directed boundary edges per sector (sector on right of travel)
sec_edges = [[] for _ in sectors]
for l in lines:
    if l["front"]:
        sec_edges[l["front"]["sector"]].append((l["a"], l["b"]))
    if l["back"]:
        sec_edges[l["back"]["sector"]].append((l["b"], l["a"]))
sec_bbox = []
for edges in sec_edges:
    xs = [p[0] for e in edges for p in e]
    ys = [p[1] for e in edges for p in e]
    sec_bbox.append((min(xs), min(ys), max(xs), max(ys)) if xs else (0, 0, 0, 0))

PRIORITY = {"seam-door": 3, "seam-vista": 2, "seam-corridor": 1}
_sec_grid = {}
for _i, (_x1, _y1, _x2, _y2) in enumerate(sec_bbox):
    for _cx in range(_x1 // 512, _x2 // 512 + 1):
        for _cy in range(_y1 // 512, _y2 // 512 + 1):
            _sec_grid.setdefault((_cx, _cy), []).append(_i)
def sector_at(px, py):
    """Containing sector at float point; connective wins over original."""
    best, bestp = None, -1
    for i in _sec_grid.get((int(px) // 512, int(py) // 512), []):
        x1, y1, x2, y2 = sec_bbox[i]
        if not (x1 <= px <= x2 and y1 <= py <= y2):
            continue
        # even-odd ray cast +x
        inside = False
        for (ax, ay), (bx, by) in sec_edges[i]:
            if (ay > py) != (by > py):
                xin = ax + (py - ay) * (bx - ax) / (by - ay)
                if xin > px:
                    inside = not inside
        if inside:
            p = PRIORITY.get(sectors[i]["src"], 0)
            if p > bestp:
                best, bestp = i, p
    return best

# ------------------------------------------------------------- arrangement
# split points per segment from intersections with every other segment
segs = [(Fraction(l["a"][0]), Fraction(l["a"][1]),
         Fraction(l["b"][0]), Fraction(l["b"][1]), li)
        for li, l in enumerate(lines)]
splits = [set() for _ in segs]  # parameter t along segment
for i, (ax, ay, bx, by, _) in enumerate(segs):
    splits[i].add(Fraction(0)); splits[i].add(Fraction(1))
# spatial grid on segment bboxes
CELL = 512
grid = {}
for i, (ax, ay, bx, by, _) in enumerate(segs):
    for cx in range(int(min(ax, bx)) // CELL, int(max(ax, bx)) // CELL + 1):
        for cy in range(int(min(ay, by)) // CELL, int(max(ay, by)) // CELL + 1):
            grid.setdefault((cx, cy), []).append(i)
pairs = set()
for cell in grid.values():
    for ii in range(len(cell)):
        for jj in range(ii + 1, len(cell)):
            pairs.add((min(cell[ii], cell[jj]), max(cell[ii], cell[jj])))
for i, j in pairs:
    ax, ay, bx, by, _ = segs[i]
    cx, cy, dx, dy, _ = segs[j]
    rx, ry, sx, sy = bx - ax, by - ay, dx - cx, dy - cy
    den = rx * sy - ry * sx
    if den == 0:
        # parallel: collinear overlap -> split at projected endpoints
        if (cx - ax) * ry == (cy - ay) * rx:
            for (px, py, seg, tset) in [(cx, cy, i, splits[i]), (dx, dy, i, splits[i]),
                                        (ax, ay, j, splits[j]), (bx, by, j, splits[j])]:
                ox, oy, ex, ey, _ = segs[seg]
                vx, vy = ex - ox, ey - oy
                t = ((px - ox) * vx + (py - oy) * vy) / (vx * vx + vy * vy)
                if 0 < t < 1:
                    tset.add(t)
        continue
    t = ((cx - ax) * sy - (cy - ay) * sx) / den
    u = ((cx - ax) * ry - (cy - ay) * rx) / den
    if 0 <= t <= 1 and 0 <= u <= 1:
        if 0 < t < 1: splits[i].add(t)
        if 0 < u < 1: splits[j].add(u)

# atomic segments, deduped by unordered rounded endpoints
atomics = {}
for i, (ax, ay, bx, by, li) in enumerate(segs):
    ts = sorted(splits[i])
    for t0, t1 in zip(ts, ts[1:]):
        p = (ax + (bx - ax) * t0, ay + (by - ay) * t0)
        q = (ax + (bx - ax) * t1, ay + (by - ay) * t1)
        rp = (round(float(p[0])), round(float(p[1])))
        rq = (round(float(q[0])), round(float(q[1])))
        if rp == rq:
            continue
        key = (min(rp, rq), max(rp, rq))
        cur = atomics.get(key)
        # prefer original-map metadata over connective
        if cur is None or (lines[cur]["src"].startswith("seam")
                           and not lines[li]["src"].startswith("seam")):
            atomics[key] = li

# classify each atomic by sector on right/left of travel (key order a->b)
out_lines, out_sides = [], []
dropped_internal = 0
for (a, b), li in atomics.items():
    src = lines[li]
    mx, my = (a[0] + b[0]) / 2, (a[1] + b[1]) / 2
    dx, dy = b[0] - a[0], b[1] - a[1]
    ln = math.hypot(dx, dy)
    nx, ny = dy / ln, -dx / ln  # right-hand normal
    right = sector_at(mx + nx * 0.75, my + ny * 0.75)
    left = sector_at(mx - nx * 0.75, my - ny * 0.75)
    if right == left:
        dropped_internal += 1
        continue
    # orient so front sector is on the right
    if right is None:
        a, b = b, a
        right, left = left, right
    # preserve original linedef direction (use/push front-side rule)
    if not src["src"].startswith("seam"):
        sdx, sdy = src["b"][0] - src["a"][0], src["b"][1] - src["a"][1]
        if (b[0] - a[0]) * sdx + (b[1] - a[1]) * sdy < 0 and left is not None:
            a, b = b, a
            right, left = left, right
    # blast-door faces: front sector must be the corridor (use side),
    # not the door sector, or the engine front-side use rule rejects it
    if sectors[right]["src"] == "seam-door" and left is not None \
            and sectors[left]["src"] != "seam-door":
        a, b = b, a
        right, left = left, right
    def make_side(sec):
        # preserve original sidedef if it faced this sector
        for sd in (src["front"], src["back"]):
            if sd and sd["sector"] == sec:
                return dict(sd)
        tex = "STARTAN2"
        if sectors[sec]["src"].startswith("seam"):
            tex = CONNECTIVE[sec - conn_base]["tex"]
        elif src["front"]:
            tex = src["front"]["mid"]
        return dict(xoff=0, yoff=0, upper=tex, lower=tex, mid=tex, sector=sec)
    flags = src["flags"]
    special, tag = src["special"], src["tag"]
    both_seam = (sectors[right]["src"].startswith("seam")
                 and left is not None and sectors[left]["src"].startswith("seam"))
    vista = "seam-vista" in (sectors[right]["src"],
                             sectors[left]["src"] if left is not None else "")
    door = "seam-door" in (sectors[right]["src"],
                           sectors[left]["src"] if left is not None else "")
    if left is None:
        flags = (flags & ~4) | 1
        if src["src"].startswith("seam"):
            flags = 1
    else:
        flags |= 4
        if src["src"].startswith("seam") and not vista and not door:
            flags = 4 | 64  # two-sided + sound-block at seam openings
        if vista:
            flags |= 1 | 2 | 64  # window: impassable, block monsters, sound
            special, tag = 0, 0
        if door:
            special, tag = 1, 0  # manual blast door (door<->corridor seam)
            flags = (flags & ~1) | 4 | 64
    if special and left is None and src["src"].startswith("seam"):
        special = 0
    s0 = len(out_sides); out_sides.append(make_side(right))
    s1 = -1
    if left is not None:
        s1 = len(out_sides); out_sides.append(make_side(left))
    out_lines.append(dict(a=a, b=b, flags=flags, special=special, tag=tag,
                          side0=s0, side1=s1))

# --------------------------------------------------------------------- BSP
verts, vindex = [], {}
def vid(p):
    if p not in vindex:
        vindex[p] = len(verts); verts.append(p)
    return vindex[p]
for l in out_lines:
    l["v1"], l["v2"] = vid(l["a"]), vid(l["b"])

def front_sector_of(line_idx, side):
    l = out_lines[line_idx]
    return out_sides[l["side0"] if side == 0 else l["side1"]]["sector"]

init = []
for li, l in enumerate(out_lines):
    init.append((Fraction(l["a"][0]), Fraction(l["a"][1]),
                 Fraction(l["b"][0]), Fraction(l["b"][1]), li, 0))
    if l["side1"] >= 0:
        init.append((Fraction(l["b"][0]), Fraction(l["b"][1]),
                     Fraction(l["a"][0]), Fraction(l["a"][1]), li, 1))

segs_out, subsectors, nodes = [], [], []
def seg_bbox(seglist):
    xs = [s[0] for s in seglist] + [s[2] for s in seglist]
    ys = [s[1] for s in seglist] + [s[3] for s in seglist]
    return (int(max(ys)), int(min(ys)), int(min(xs)), int(max(xs)))

import sys
sys.setrecursionlimit(10000)
def build_bsp(seglist, depth=0):
    secs = {front_sector_of(s[4], s[5]) for s in seglist}
    if len(secs) == 1 or depth > 60 or len(seglist) <= 1:
        first = len(segs_out); segs_out.extend(seglist)
        subsectors.append((len(seglist), first))
        return 0x8000 | (len(subsectors) - 1), seg_bbox(seglist)
    # candidate partitions from seg lines (sampled), score splits+balance
    step = max(1, len(seglist) // 48)
    best = None
    for s in seglist[::step]:
        ax, ay, bx, by = s[0], s[1], s[2], s[3]
        dx, dy = bx - ax, by - ay
        if dx == 0 and dy == 0:
            continue
        lo = hi = splits_n = 0
        for t in seglist:
            c1 = dx * (t[1] - ay) - dy * (t[0] - ax)  # cross(dir, p-a); >0 left
            c2 = dx * (t[3] - ay) - dy * (t[2] - ax)
            if c1 == 0 and c2 == 0:
                hi += 1  # collinear, assigned by front sector later
            elif (c1 > 0) == (c2 > 0) and c1 != 0 and c2 != 0:
                if c1 > 0: hi += 1
                else: lo += 1
            elif c1 == 0 or c2 == 0:
                if (c1 or c2) > 0: hi += 1
                else: lo += 1
            else:
                splits_n += 1
        if lo == 0 or hi == 0:
            continue
        score = splits_n * 4 + abs(lo - hi)
        if best is None or score < best[0]:
            best = (score, ax, ay, dx, dy)
    if best is None:
        first = len(segs_out); segs_out.extend(seglist)
        subsectors.append((len(seglist), first))
        return 0x8000 | (len(subsectors) - 1), seg_bbox(seglist)
    _, ax, ay, dx, dy = best
    right, left = [], []  # right = cross<0, left = cross>0
    for s in seglist:
        sx, sy, ex, ey, li, side = s
        c1 = dx * (sy - ay) - dy * (sx - ax)
        c2 = dx * (ey - ay) - dy * (ex - ax)
        if c1 == 0 and c2 == 0:
            # front sector right of seg travel; seg dir vs partition dir
            sdx, sdy = ex - sx, ey - sy
            (right if sdx * dx + sdy * dy > 0 else left).append(s)
        elif (c1 >= 0 and c2 >= 0) or (c1 <= 0 and c2 <= 0):
            (left if (c1 + c2) > 0 else right).append(s)
        else:
            t = c1 / (c1 - c2)
            mx, my = sx + (ex - sx) * t, sy + (ey - sy) * t
            (left if c1 > 0 else right).append((sx, sy, mx, my, li, side))
            (left if c2 > 0 else right).append((mx, my, ex, ey, li, side))
    if not right or not left:
        first = len(segs_out); segs_out.extend(seglist)
        subsectors.append((len(seglist), first))
        return 0x8000 | (len(subsectors) - 1), seg_bbox(seglist)
    rchild, rbox = build_bsp(right, depth + 1)
    lchild, lbox = build_bsp(left, depth + 1)
    # node direction scaled to fit int16
    scale = max(abs(dx), abs(dy))
    ndx = int(round(float(dx) / float(scale) * 1024)) if scale else 1024
    ndy = int(round(float(dy) / float(scale) * 1024)) if scale else 0
    nodes.append((int(ax), int(ay), ndx, ndy, rbox, lbox, rchild, lchild))
    return len(nodes) - 1, seg_bbox(seglist)

root, _ = build_bsp(init)
assert root == len(nodes) - 1

seg_recs = []
for ax, ay, bx, by, li, side in segs_out:
    a = (round(float(ax)), round(float(ay)))
    b = (round(float(bx)), round(float(by)))
    ang = int(round(math.atan2(float(by - ay), float(bx - ax)) / (2 * math.pi) * 65536)) % 65536
    if ang >= 32768:
        ang -= 65536
    l = out_lines[li]
    origin = l["a"] if side == 0 else l["b"]
    off = int(round(math.hypot(float(ax) - origin[0], float(ay) - origin[1])))
    seg_recs.append((vid(a), vid(b), ang, li, side, off))

# ---------------------------------------------------------------- BLOCKMAP
minx = min(v[0] for v in verts); miny = min(v[1] for v in verts)
maxx = max(v[0] for v in verts); maxy = max(v[1] for v in verts)
ox, oy = (minx // 128) * 128, (miny // 128) * 128
cols, rows = (maxx - ox) // 128 + 1, (maxy - oy) // 128 + 1
cells = [[] for _ in range(cols * rows)]
for li, l in enumerate(out_lines):
    a, b = l["a"], l["b"]
    steps = max(1, int(max(abs(b[0] - a[0]), abs(b[1] - a[1])) // 16) + 1)
    seen = set()
    for k in range(steps + 1):
        x = a[0] + (b[0] - a[0]) * k / steps
        y = a[1] + (b[1] - a[1]) * k / steps
        cx = min(cols - 1, max(0, int((x - ox) // 128)))
        cy = min(rows - 1, max(0, int((y - oy) // 128)))
        if (cx, cy) not in seen:
            seen.add((cx, cy)); cells[cy * cols + cx].append(li)

# ------------------------------------------------------------------ REJECT
nsec = len(sectors)
reject = bytearray((nsec * nsec + 7) // 8)
rejected = 0
for i in range(nsec):
    for j in range(nsec):
        if i == j:
            continue
        a, b = sec_bbox[i], sec_bbox[j]
        dx = max(0, max(a[0] - b[2], b[0] - a[2]))
        dy = max(0, max(a[1] - b[3], b[1] - a[3]))
        if dx * dx + dy * dy > 2048 * 2048:
            bit = i * nsec + j
            reject[bit // 8] |= 1 << (bit % 8)
            rejected += 1

# -------------------------------------------------------------------- lumps
def lump_things():
    return b"".join(struct.pack("<hhhhh", *t) for t in things)
def lump_lines():
    return b"".join(struct.pack("<HHHHHHH", l["v1"], l["v2"], l["flags"],
                                l["special"], l["tag"], l["side0"],
                                0xFFFF if l["side1"] < 0 else l["side1"])
                    for l in out_lines)
def lump_sides():
    return b"".join(struct.pack("<hh", s["xoff"], s["yoff"]) + name8(s["upper"])
                    + name8(s["lower"]) + name8(s["mid"])
                    + struct.pack("<h", s["sector"]) for s in out_sides)
def lump_verts():
    return b"".join(struct.pack("<hh", *v) for v in verts)
def lump_segs():
    return b"".join(struct.pack("<HHhHHh", *s) for s in seg_recs)
def lump_subs():
    return b"".join(struct.pack("<HH", c, f) for c, f in subsectors)
def lump_nodes():
    out = b""
    for x, y, dx, dy, rb, lb, rc, lc in nodes:
        out += struct.pack("<hhhh", x, y, dx, dy)
        out += struct.pack("<hhhh", *rb) + struct.pack("<hhhh", *lb)
        out += struct.pack("<HH", rc, lc)
    return out
def lump_sectors():
    out = b""
    for s in sectors:
        out += struct.pack("<hh", s["floor"], s["ceil"]) + name8(s["fflat"]) \
            + name8(s["cflat"]) + struct.pack("<hhh", s["light"], s["special"], s["tag"])
    return out
def lump_blockmap():
    lists, offsets = [], []
    pos = 4 + cols * rows
    for cell in cells:
        offsets.append(pos)
        lst = [0] + cell + [0xFFFF]
        lists.append(lst); pos += len(lst)
    out = struct.pack("<hhhh", ox, oy, cols, rows)
    out += b"".join(struct.pack("<H", o) for o in offsets)
    for lst in lists:
        out += b"".join(struct.pack("<H", v) for v in lst)
    return out

map_lumps_out = [("E1M1", b""), ("THINGS", lump_things()),
                 ("LINEDEFS", lump_lines()), ("SIDEDEFS", lump_sides()),
                 ("VERTEXES", lump_verts()), ("SEGS", lump_segs()),
                 ("SSECTORS", lump_subs()), ("NODES", lump_nodes()),
                 ("SECTORS", lump_sectors()), ("REJECT", bytes(reject)),
                 ("BLOCKMAP", lump_blockmap())]

def write_wad(path, kind_str, lump_list):
    data = bytearray(kind_str.encode() + struct.pack("<ii", len(lump_list), 0))
    directory = []
    for name, blob in lump_list:
        directory.append((len(data), len(blob), name)); data += blob
    diroff = len(data)
    for off, size, name in directory:
        data += struct.pack("<ii", off, size) + name8(name)
    struct.pack_into("<i", data, 8, diroff)
    open(path, "wb").write(data)
    os.chmod(path, 0o600)
    return len(data), hashlib.sha256(data).hexdigest()

pwad_path = os.path.join(OUTDIR, "cluster-a.wad")
pwad_size, pwad_sha = write_wad(pwad_path, "PWAD", map_lumps_out)

# merged IWAD for engine proof: DOOM.WAD with E1M1 map replaced by cluster
merged, skip = [], False
MAPL = {"THINGS", "LINEDEFS", "SIDEDEFS", "VERTEXES", "SEGS", "SSECTORS",
        "NODES", "SECTORS", "REJECT", "BLOCKMAP", "BEHAVIOR"}
for name, blob in lumps:
    if name == "E1M1":
        skip = True; continue
    if skip and name in MAPL:
        continue
    skip = False
    merged.append((name, blob))
merged += map_lumps_out
merged_path = os.path.join(OUTDIR, "cluster-a-merged.wad")
merged_size, merged_sha = write_wad(merged_path, "IWAD", merged)

stats = dict(
    cluster="A E1M1+E1M2+E1M3 physical stitch prototype",
    src=src_stats,
    connective_sectors=len(CONNECTIVE),
    sectors=nsec, linedefs=len(out_lines), sidedefs=len(out_sides),
    vertexes=len(verts), segs=len(seg_recs), subsectors=len(subsectors),
    nodes=len(nodes), things=len(things),
    dropped_internal_segments=dropped_internal,
    bbox=dict(minx=minx, miny=miny, maxx=maxx, maxy=maxy,
              width=maxx - minx, height=maxy - miny),
    blockmap=dict(cols=cols, rows=rows, cells=cols * rows,
                  words=4 + cols * rows + sum(len(c) + 2 for c in cells),
                  max_offset_words=max(4 + cols * rows +
                      sum(len(c) + 2 for c in cells[:k])
                      for k in range(len(cells))) if cells else 0),
    reject=dict(bytes=len(reject), rejected_pairs=rejected,
                total_pairs=nsec * nsec),
    ceilings=dict(linedefs_pct=round(100 * len(out_lines) / 32768, 1),
                  segs_pct=round(100 * len(seg_recs) / 32768, 1),
                  sidedefs_pct=round(100 * len(out_sides) / 32768, 1),
                  vertexes_pct=round(100 * len(verts) / 32768, 1),
                  sectors_pct=round(100 * nsec / 32768, 1)),
    pwad=dict(bytes=pwad_size, sha256=pwad_sha),
    merged=dict(bytes=merged_size, sha256=merged_sha),
    key_points=dict(
        e1m1_start=[1824, 1248], e1m1_exit=[3680, 96],
        e1m2_start=[7808, 912], e1m2_exit=[7584, 3520],
        e1m3_start=[12736, 64],
        vista_window=dict(x=[10240, 11072], y=[1152, 1664],
                          sill=128, lintel=320)),
)
json.dump(stats, open(os.path.join(WORK, "cluster-a-stats.json"), "w"), indent=1)
print(json.dumps(stats, indent=1))
