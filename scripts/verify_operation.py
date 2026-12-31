#!/usr/bin/env python3
"""Independent check of a merged map: reads the finished WAD, not the builder.

    python3 -I verify_operation.py MERGED.wad SOURCE.wad [--over MORE.wad ...] [--samples N]

1 sector lookup through the tree agrees with the walls drawn on the map
2 every wall face is covered by segs, end to end, on both sides
3 every authored line, sector and thing is where the plan put it, unchanged
  (turned, moved and raised as a whole), except for what the plan lists
4 every special reaches the same sector of its own map as before
5 every line a box step can cross is in the BLOCKMAP cell it lies in
6 no two maps can see each other in REJECT
7 every number (tag) is used by one map only, or by one join only, and no
  working line is left without the number it needs. A join's trip line may
  work a room of a map it joins when the facts lump says so (`in`)
8 a tunnel through a map's own corridor: the walls it cut still cover what
  they covered, and its gates carry a number of that map and no other
9 a wall a join opened or cut: parent and pieces lie on the original
  segment, do not overlap, and with any join wall lying on that segment
  (the tunnel/gate stretch) their union covers it end to end; a
  zero-length line anywhere fails the check instead of crashing it
10 far ground cut closer (`rocks`): each cut line keeps exactly the
  stretches outside the rock, every new wall stands on the rock's edge and
  faces the room that was there, together they close it off, and nothing of
  the map is left inside. A rock that may `snap` bends a cut by less than a
  unit; a line that lay wholly in a rock (`bury`) is now a short one without
  a picture or a job, inside one room, with nothing on either side
"""
import json, math, random, struct, sys

NAMES = ["THINGS", "LINEDEFS", "SIDEDEFS", "VERTEXES", "SEGS", "SSECTORS", "NODES", "SECTORS", "REJECT", "BLOCKMAP"]


# work on their own line or the room behind it, so they carry no number
TAGLESS = {0, 1, 26, 27, 28, 31, 32, 33, 34, 117, 118, 48, 85, 255, 11, 51, 52, 124, 138, 197, 198, 9999}
TELEPORT = {39, 97, 125, 126, 174, 195, 207, 208, 209, 210, 243, 244}


def load(path, name=None):
    with open(path, "rb") as f: d = f.read()
    n, o = struct.unpack_from("<ii", d, 4); L = []
    for i in range(n):
        p, s, nm = struct.unpack_from("<ii8s", d, o + 16 * i); L.append((nm.rstrip(b"\0").decode("latin1"), d[p:p + s]))
    out = {}
    for i, (nm, _) in enumerate(L):
        if [x[0] for x in L[i + 1:i + 9]] == NAMES[:8]:
            g = dict(L[i + 1:i + 11]); u = lambda f, k: list(struct.iter_unpack(f, g[k]))
            out[nm] = dict(things=u("<hhHHH", "THINGS"), lines=u("<HHHHHHH", "LINEDEFS"), sides=u("<hh8s8s8sH", "SIDEDEFS"),
                           verts=u("<hh", "VERTEXES"), segs=u("<HHHHHH", "SEGS"), ss=u("<HH", "SSECTORS"),
                           nodes=u("<hhhhhhhhhhhhHH", "NODES"), sectors=u("<hh8s8shHH", "SECTORS"), reject=g["REJECT"], blockmap=g["BLOCKMAP"])
    return out, dict(L)


def tx(s):
    return [s[0], s[1]] + [t.split(b"\0")[0].upper() for t in s[2:5]]


def lookup(m, x, y):
    c = len(m["nodes"]) - 1
    while not c & 0x8000:
        n = m["nodes"][c]
        c = n[12] if n[2] * (y - n[1]) - n[3] * (x - n[0]) < 0 else n[13]
    cnt, f = m["ss"][c & 0x7FFF]; s = m["segs"][f]; l = m["lines"][s[3]]
    return m["sides"][l[5 + s[4]]][5], c & 0x7FFF


def rooms_at(m, x, y):
    """every room a point is in: more than one when it lies exactly on a line of the tree"""
    out, todo = set(), [len(m["nodes"]) - 1]
    while todo:
        c = todo.pop()
        if c & 0x8000:
            cnt, f = m["ss"][c & 0x7FFF]; s = m["segs"][f]; out.add(m["sides"][m["lines"][s[3]][5 + s[4]]][5]); continue
        n = m["nodes"][c]; z = n[2] * (y - n[1]) - n[3] * (x - n[0])
        todo += [n[12]] * (z <= 0) + [n[13]] * (z >= 0)
    return out


class Rows:
    """horizontal ray casting against the walls: the ground truth"""
    def __init__(self, m):
        self.b = {}; self.m = m
        for i, l in enumerate(m["lines"]):
            a, b = m["verts"][l[0]], m["verts"][l[1]]
            if a[1] != b[1]:
                for r in range(min(a[1], b[1]) // 64, max(a[1], b[1]) // 64 + 1):
                    self.b.setdefault(r, []).append((a, b, l))

    def sector(self, x, y):
        best = None
        for a, b, l in self.b.get(math.floor(y) // 64, []):
            if (a[1] < y) != (b[1] < y):
                X = a[0] + (b[0] - a[0]) * (y - a[1]) / (b[1] - a[1])
                if X > x and (best is None or X < best[0]):
                    best = (X, l, b[1] > a[1])
        if not best:
            return None
        s = best[1][6] if best[2] else best[1][5]
        return None if s == 0xFFFF else self.m["sides"][s][5]


def turned(p, k):
    x, y = p
    return ((x, y), (-y, x), (-x, -y), (y, -x))[k // 90 % 4]


def back(M, x, y):
    """merged-map point to the source map's own"""
    return turned((x - M["offset"][0], y - M["offset"][1]), 360 - M["turn"])


def dist(p, a, b):
    d = (b[0] - a[0], b[1] - a[1]); L = d[0] ** 2 + d[1] ** 2
    t = max(0, min(1, ((p[0] - a[0]) * d[0] + (p[1] - a[1]) * d[1]) / L)) if L else 0
    return math.hypot(p[0] - a[0] - t * d[0], p[1] - a[1] - t * d[1])


def inside(p, P):
    """is the point in the shape (the edge itself counts for neither side)"""
    n = 0
    for a, b in zip(P, P[1:] + P[:1]):
        if (a[1] < p[1]) != (b[1] < p[1]) and a[0] + (b[0] - a[0]) * (p[1] - a[1]) / (b[1] - a[1]) > p[0]: n ^= 1
    return bool(n)


def rock_faults(M, m, o, opened=(), split={}):
    """check 10, in the map's own coordinates. o is the source map, m the merged one."""
    out, V, R = [], m["verts"], M.get("rocks", []); lb, sb = M["lines"][0], M["sectors"][0]; n0 = len(o["lines"])
    pieces = {int(k): v for k, v in M.get("rock_pieces", {}).items()}; shapes = [[tuple(p) for p in r["poly"]] for r in R]
    new = {i for r in R for i in range(*r["lines"])}; more = {i for v in pieces.values() for i in v}
    slack = max([.75 if r.get("snap") else .01 for r in R] or [.01]); near = .02 if slack < .1 else .8; gone = set(M.get("buried_lines", []))
    if new & more or new | more != set(range(lb + n0, M["lines"][1])): out.append((M["map"], "rock", "lines nobody accounts for"))
    ends = lambda li: [back(M, *V[v]) for v in m["lines"][li][:2]]
    rock = lambda p: any(inside(p, P) for P in shapes); edge = lambda p: any(dist(p, a, b) < near for P in shapes for a, b in zip(P, P[1:] + P[:1]))
    truth = Rows(o)
    for li in gone:
        l, k = o["lines"][li - lb], m["lines"][li]; a, b = (o["verts"][v] for v in l[:2]); p, q = ends(li); L = math.dist(p, q)
        if l[3] or l[4] or not all(rock(z) or edge(z) for z in ((a[0] + (b[0] - a[0]) * t / 40, a[1] + (b[1] - a[1]) * t / 40) for t in range(41))): out.append((M["map"], li - lb, "taken out though it is not in the rock")); continue
        rooms = {m["sides"][z][5] for z in k[5:7] if z != 0xFFFF}
        if k[2:5] != (132, 0, 0) or k[6] == 0xFFFF or len(rooms) != 1 or any(tx(m["sides"][z]) != [0, 0, b"-", b"-", b"-"] for z in k[5:7]) or not 0 < L <= 8: out.append((M["map"], li - lb, "a line out of the rock still shows or does something")); continue
        if any(rock(z) or truth.sector(z[0] + .01, z[1] + .01) != min(rooms) - sb for z in (p, q)): out.append((M["map"], li - lb, "a line out of the rock lies in the wrong room"))
    for li, extra in pieces.items():
        l = o["lines"][li - lb]; a, b = (o["verts"][v] for v in l[:2]); L = math.dist(a, b); own = []
        for q in [li] + extra:
            k = m["lines"][q]; p, r = ends(q); t0, t1 = math.dist(a, p), math.dist(a, r); own.append((t0, t1))
            if max(dist(p, a, b), dist(r, a, b)) > slack or t0 >= t1 or k[2:5] != l[2:5] or l[3] or l[4]: out.append((M["map"], li - lb, "rock cut"))
            for sd, off in ((5, t0), (6, L - t1)):
                if (l[sd] == 0xFFFF) != (k[sd] == 0xFFFF): out.append((M["map"], li - lb, "rock cut side")); continue
                if l[sd] == 0xFFFF: continue
                u, v = m["sides"][k[sd]], o["sides"][l[sd]]
                if u[5] - sb != v[5] or tx(u)[1:] != tx(v)[1:] or abs(u[0] - v[0] - off) > 1.01: out.append((M["map"], li - lb, "rock cut side"))
        for n in range(200):                                # every stretch is either kept or in the rock, never both
            t = L * (n + .5) / 200; p = (a[0] + (b[0] - a[0]) * t / L, a[1] + (b[1] - a[1]) * t / L)
            if not edge(p) and rock(p) == any(x < t < y for x, y in own): out.append((M["map"], li - lb, "rock cut stretch")); break
    for r, P in zip(R, shapes):
        for li in range(*r["lines"]):
            k = m["lines"][li]; p, q = ends(li); L = math.dist(p, q); e = [(a, b) for a, b in zip(P, P[1:] + P[:1]) if max(dist(p, a, b), dist(q, a, b)) <= slack]
            plain = k[2:5] == (1, 0, 0) and k[6] == 0xFFFF and tx(m["sides"][k[5]])[1:] == [0, b"-", b"-", r["wall"].encode()]
            if not e or not L or not plain and li not in opened: out.append((M["map"], li - lb, "rock wall")); continue   # a join may open one of them
            off = .05 if slack < .1 else 1.0                # clear of the bend
            x, y = (p[0] + q[0]) / 2 + (q[1] - p[1]) / L * off + .001, (p[1] + q[1]) / 2 - (q[0] - p[0]) / L * off + .0013
            if inside((x, y), P) or truth.sector(x, y) != m["sides"][k[5]][5] - sb: out.append((M["map"], li - lb, "rock wall faces the wrong room"))
        for a, b in zip(P, P[1:] + P[:1]):                  # no stretch of the edge is left open
            L = math.dist(a, b); s = -1 if sum(u[0] * v[1] - u[1] * v[0] for u, v in zip(P, P[1:] + P[:1])) < 0 else 1; nx, ny = s * (b[1] - a[1]) / L, -s * (b[0] - a[0]) / L
            walls = [sorted((math.dist(a, p), math.dist(a, q))) for p, q in map(ends, [z for li in range(*r["lines"]) for z in [li] + split.get(li, [])]) if max(dist(p, a, b), dist(q, a, b)) <= slack]
            for n in range(100):
                t = L * (n + .5) / 100; p = (a[0] + (b[0] - a[0]) * t / L + nx * .05 + .001, a[1] + (b[1] - a[1]) * t / L + ny * .05 + .0013)
                if slack > .1 and any(abs(t - x) < 1.5 for w in walls for x in w): continue
                if (truth.sector(*p) is not None) != any(x <= t <= y for x, y in walls): out.append((M["map"], "rock", "open edge", a, b)); break
    for li in range(*M["lines"]) if R else ():              # nothing of the map stays inside
        p, q = ends(li); c = ((p[0] + q[0]) / 2, (p[1] + q[1]) / 2)
        if rock(c) and not edge(c): out.append((M["map"], li - lb, "inside the rock"))
    return out


def pictures(*paths):
    """what every wall picture is once these files lie over each other, the last one on top: size and patches, by name"""
    out, patches = {}, []
    for path in paths:
        with open(path, "rb") as f: d = f.read()
        n, o = struct.unpack_from("<ii", d, 4); L = {}
        for i in range(n):
            p, z, nm = struct.unpack_from("<ii8s", d, o + 16 * i); L.setdefault(nm.rstrip(b"\0"), d[p:p + z])
        name = lambda b: b.split(b"\0")[0].decode("latin1").upper()
        if L.get(b"PNAMES"): patches = [name(q[0]) for q in struct.iter_unpack("8s", L[b"PNAMES"][4:4 + 8 * struct.unpack_from("<i", L[b"PNAMES"])[0]])]
        for t in (L.get(b"TEXTURE2"), L.get(b"TEXTURE1")):
            for at in struct.unpack_from("<%di" % struct.unpack_from("<i", t)[0], t, 4) if t else ():
                out[name(t[at:at + 8])] = struct.unpack_from("<hh", t, at + 12) + tuple((x, y, patches[k]) for x, y, k, _, _ in struct.iter_unpack("<5h", t[at + 22:at + 22 + 10 * struct.unpack_from("<h", t, at + 20)[0]]))
    return out


def picture_faults(own, path, src, m):
    """this map shows the later look under its own names, every map before it gets the earlier look back, nothing else changes"""
    last, now = pictures(*src), pictures(*src, path); bad = []
    before = {n: next((q[n] for q in (pictures(*src[:k]) for k in range(len(src) - 1, 0, -1)) if n in q and q[n] != last.get(n)), None) for n in own}
    for n, new in own.items():
        if new in last or now.get(new) != last.get(n): bad.append("%s is not the later %s" % (new, n))
        if before[n] is None or now.get(n) != before[n]: bad.append("%s is not what it was" % n)
        if any(n.encode() in tx(q)[2:] for q in m["sides"]): bad.append("a wall of this map still shows %s" % n)
    return bad + ["%s changed" % n for n in now if n not in own and n not in own.values() and now[n] != last.get(n)]


def check(path, src, samples=60000):
    out, lumps = load(path); info = json.loads(next(d for n, d in lumps.items() if n.startswith("OPSEAM"))); m = out[info["map"]]; S = {}
    for f in [src] if isinstance(src, str) else src: S.update(load(f)[0])      # a later WAD lies over the ones before it
    res = {}; rnd = random.Random(7); V = m["verts"]; own = info.get("own_pictures", {}); res["own_pictures"] = {"names": own, "faults": picture_faults(own, path, [src] if isinstance(src, str) else src, m) if own else []}
    if own:                                                 # from here on the walls go by the sources' names
        named = {v.encode().ljust(8, b"\0"): k.encode().ljust(8, b"\0") for k, v in own.items()}; m["sides"] = [(*q[:2], *(named.get(t, t) for t in q[2:5]), q[5]) for q in m["sides"]]
    rows = Rows(m)
    # 1 lookups: random points, plus points hugging both sides of every line
    pts = []
    x0, y0, x1, y1 = (min(v[0] for v in V), min(v[1] for v in V), max(v[0] for v in V), max(v[1] for v in V))
    while len(pts) < samples:
        pts.append((rnd.uniform(x0, x1), rnd.uniform(y0, y1)))
    zero_lines = [i for i, l in enumerate(m["lines"]) if V[l[0]] == V[l[1]]]
    for l in m["lines"]:
        a, b = V[l[0]], V[l[1]]; L = math.dist(a, b)
        if not L: continue
        n = ((b[1] - a[1]) / L, -(b[0] - a[0]) / L)
        for t in (.1, .37, .5, .81):
            for s in (3.0, -3.0):
                pts.append((a[0] + (b[0] - a[0]) * t + n[0] * s, a[1] + (b[1] - a[1]) * t + n[1] * s + .0013))   # off the whole numbers: a ray through a corner tells nothing
    bad = tried = authored = 0; worst = []
    for p in pts:
        want = rows.sector(*p)
        if want is None:
            continue
        tried += 1
        got, _ = lookup(m, *p)
        if got != want:
            A, B = m["sectors"][got], m["sectors"][want]
            # an authored tree can be wrong next to its own rounded corners: do not blame the merge for that
            M = next((M for M in info["maps"] if M["sectors"][0] <= want < M["sectors"][1]), None)
            if M:
                g0, _ = lookup(S[M["map"]], *back(M, *p))
                if g0 + M["sectors"][0] == got:
                    authored += 1; continue
            near = min((dist(p, V[l[0]], V[l[1]]) for l in m["lines"] if min(V[l[0]][0], V[l[1]][0]) - 9 < p[0] < max(V[l[0]][0], V[l[1]][0]) + 9 and min(V[l[0]][1], V[l[1]][1]) - 9 < p[1] < max(V[l[0]][1], V[l[1]][1]) + 9), default=99.0)
            bad += 1; worst.append((round(near, 2), [round(c, 1) for c in p], got, want, A[:2] == B[:2]))
    res["lookup"] = {"points_in_rooms": tried, "wrong_in_the_source_map_too": authored, "wrong": bad, "wrong_more_than_2_from_a_wall": sum(1 for w in worst if w[0] > 2), "examples": sorted(worst, reverse=True)[:5]}
    # the same test on the untouched source maps, so authored rounding is not blamed on the merge
    # 2 seg cover
    cover = {}
    for v1, v2, ang, li, side, off in m["segs"]:
        cover.setdefault((li, side), []).append((V[v1], V[v2]))
    gaps = []
    for i, l in enumerate(m["lines"]):
        for side in (0, 1):
            if l[5 + side] == 0xFFFF: continue
            a, b = V[l[0]], V[l[1]]; L = math.dist(a, b)
            if not L: continue                       # counted in zero_length_lines, ok=False
            d = ((b[0] - a[0]) / L, (b[1] - a[1]) / L)
            iv = sorted(sorted(((p[0] - a[0]) * d[0] + (p[1] - a[1]) * d[1]) for p in s) for s in cover.get((i, side), []))
            at = 0
            for lo, hi in iv:
                if lo > at + 1.5: break
                at = max(at, hi)
            if at < L - 1.5: gaps.append((i, side, round(L), round(at)))
    res["seg_cover"] = {"faces": sum((l[5] != 0xFFFF) + (l[6] != 0xFFFF) for l in m["lines"]), "gaps": gaps[:10], "gap_count": len(gaps)}
    def mixed(m):
        out = []
        for i, (c, f) in enumerate(m["ss"]):
            secs = {m["sides"][m["lines"][s[3]][5 + s[4]]][5] for s in m["segs"][f:f + c]}
            if len(secs) != 1: out.append((i, sorted(secs)))
        return out
    # a room that is only a line, with no floor of its own, can't have a leaf to itself in any tree
    known = {q + M["sectors"][0] for M in info["maps"] for q in range(M["sectors"][1] - M["sectors"][0]) if sum(S[M["map"]]["sides"][z][5] == q for l in S[M["map"]]["lines"] for z in l[5:] if z != 0xFFFF) < 3}
    odd = [(i, q) for i, q in mixed(m) if len(set(q) - known) > 1]
    # nor can a line that names one room on both sides while it stands in another: the leaf round it has to go by the room it stands in
    # nor a wall that runs on right under the edge of a pillar standing against it (E5M7 has one): the leaf goes by the pillar
    def stray_line(i):
        c, f = m["ss"][i]; segs = m["segs"][f:f + c]; room = lambda l, sd: m["sides"][l[5 + sd]][5]
        led = {(V[s[0]], V[s[1]]) for s in segs if room(m["lines"][s[3]], s[4]) == room(m["lines"][segs[0][3]], segs[0][4])}
        face = [(m["lines"][s[3]], s[4]) for k, s in enumerate(segs) if not k or (V[s[0]], V[s[1]]) not in led or room(m["lines"][s[3]], s[4]) == room(m["lines"][segs[0][3]], segs[0][4])]
        real = {room(l, sd) for l, sd in face if l[6] == 0xFFFF or room(l, 0) != room(l, 1)}
        return len(real) == 1 and room(*face[0]) in real
    strays = [q for q in odd if stray_line(q[0])]; odd = [q for q in odd if q not in strays]
    res["subsectors_in_one_room"] = {"count": len(m["ss"]), "mixed": odd[:5], "mixed_count": len(odd), **({"round_a_stray_line": len(strays)} if strays else {}), "rooms_that_are_only_a_line": sorted(known)}
    # 3, 4 authored content
    opened = {j[k] for j in info["joins"] for k in ("exit_line", "entry_line", "switch_line")} | {o["line"] for j in info["joins"] for o in j["opened"]} | {i for j in info["joins"] for i in j.get("also_switch_lines", [])}
    opened_pieces = {o["line"]: o["pieces"] for j in info["joins"] for o in j["opened"]}
    cuts = {c["line"]: c["pieces"] for j in info["joins"] for c in j.get("cuts", [])}; gates = {g["sector"]: g for j in info["joins"] for g in j.get("gates", [])}
    def union_covers(M, pos, own):
        """Parent+pieces of an opened/cut wall, in merged coordinates:
        each on the original segment, none zero-length, no two
        overlapping, and their union -- plus any other line lying on
        the segment (the tunnel/gate stretch a cut removed, the
        doorway an opened wall became is the parent itself) --
        covers the original segment end to end. A shortened
        (e.g. halved) piece leaves a stretch nothing covers."""
        a = tuple(c + o for c, o in zip(turned(pos[0], M["turn"]), M["offset"]))
        b = tuple(c + o for c, o in zip(turned(pos[1], M["turn"]), M["offset"]))
        L = math.dist(a, b)
        if not L: return False
        u = ((b[0] - a[0]) / L, (b[1] - a[1]) / L)
        def interval(li):
            p, q = V[m["lines"][li][0]], V[m["lines"][li][1]]
            if any(abs((r[0] - a[0]) * u[1] - (r[1] - a[1]) * u[0]) > .1 for r in (p, q)):
                return None                          # not on the segment's line
            t = sorted((r[0] - a[0]) * u[0] + (r[1] - a[1]) * u[1] for r in (p, q))
            return t[0], t[1]
        mine = []
        for li in own:
            iv = interval(li)
            if iv is None or iv[1] - iv[0] <= .1: return False
            if iv[0] < -.1 or iv[1] > L + .1: return False
            mine.append(iv)
        mine.sort()
        if any(mine[i + 1][0] < mine[i][1] - .1 for i in range(len(mine) - 1)):
            return False                             # parent/pieces overlap
        cover = list(mine)
        for li in range(len(m["lines"])):
            if li in own: continue
            iv = interval(li)
            if iv:
                iv = max(0.0, iv[0]), min(L, iv[1])
                if iv[1] - iv[0] > .1: cover.append(iv)
        at = 0.0
        for lo, hi in sorted(cover):
            if lo > at + .1: return False
            at = max(at, hi)
        return at >= L - .1
    diff, spec_ok, spec_bad, nowhere = [], 0, [], []
    for M in info["maps"]:
        o = S[M["map"]]; ox, oy = M["offset"]; lb, sb = M["lines"][0], M["sectors"][0]; base = M["tag_base"]; up = M["raise"]
        moved = {tuple(a): tuple(b) for a, b in M["moved_corners"]}; fixed = set(M["fixed_lines"]); isles = M.get("islands", [])
        for v in o["verts"]:
            for q in isles:
                if q["box"][0] <= v[0] <= q["box"][2] and q["box"][1] <= v[1] <= q["box"][3]: moved[tuple(v)] = (v[0] + q["by"][0], v[1] + q["by"][1])
        sc = M.get("scenery", {}); free = set(sc.get("unblocked", [])); ran = {i for c in sc.get("run_on", []) for i in c}; floors = sc.get("floors", {})
        for i, l in enumerate(o["lines"]):
            k = m["lines"][lb + i]
            pos = [moved.get(tuple(o["verts"][v]), tuple(o["verts"][v])) for v in l[:2]]; now = [back(M, *V[v]) for v in k[:2]]
            tag = M.get("fixed_tags", {}).get(str(i), l[4] + base if l[4] else 0)      # a line the plan gives another number, one of its own map's
            if lb + i in opened_pieces or lb + i in cuts:
                own = [lb + i] + opened_pieces.get(lb + i, []) + cuts.get(lb + i, [])
                if not union_covers(M, pos, own):
                    diff.append((M["map"], i, "cut-union" if lb + i in cuts else "opened-union"))
                if lb + i in cuts:                          # a tunnel took a stretch of it
                    left = [m["lines"][z] for z in [lb + i] + cuts[lb + i]]
                    if any(dist(back(M, *V[v]), *pos) > .01 for z in left for v in z[:2]) or any(z[2] != l[2] or z[3] or z[6] != 0xFFFF or m["sides"][z[5]][5] - sb != o["sides"][l[5]][5] or tx(m["sides"][z[5]])[1:] != tx(o["sides"][l[5]])[1:] for z in left):
                        diff.append((M["map"], i, "cut"))
                continue
            if lb + i in opened: continue
            if str(lb + i) in M.get("rock_pieces", {}) or lb + i in M.get("buried_lines", []): continue     # cut by a rock, or taken out of it: check 10 looks at it
            if pos != now or (k[2] != l[2] and not (i in free and k[2] == l[2] & ~(129 if l[6] != 0xFFFF else 128))) or (k[3] != l[3] and i not in fixed) or k[4] != tag: diff.append((M["map"], i))
            for sd in (5, 6):
                if (l[sd] == 0xFFFF) != (k[sd] == 0xFFFF) or (l[sd] != 0xFFFF and (m["sides"][k[sd]][5] - sb != o["sides"][l[sd]][5] or tx(m["sides"][k[sd]])[i in ran:] != tx(o["sides"][l[sd]])[i in ran:])):
                    diff.append((M["map"], i, "side"))
            if l[3] and l[4] or str(i) in M.get("fixed_tags", {}):
                was = sorted(q for q, s in enumerate(o["sectors"]) if s[6] == tag - base); is_ = sorted(q - sb for q, s in enumerate(m["sectors"]) if s[6] == k[4] and q not in gates)
                if was == is_ and was: spec_ok += 1
                elif was == is_: nowhere.append((M["map"], i, l[3], l[4]))      # it had no target in its own map either
                else: spec_bad.append((M["map"], i, l[3], l[4], was, is_))
        diff += rock_faults(M, m, o, opened, opened_pieces)
        for i, s in enumerate(o["sectors"]):
            k = m["sectors"][sb + i]
            nz = lambda q, z=0: [q[0] - z, q[1] - z, q[2].split(b"\0")[0].upper(), q[3].split(b"\0")[0].upper(), q[4], q[5]]
            if str(i) in floors: s = (floors[str(i)],) + tuple(s[1:])
            if nz(k, up) != nz(s) or k[6] != (s[6] + base if s[6] else 0): diff.append((M["map"], "sector", i))
    T = {}
    for t in m["things"]: T[t] = T.get(t, 0) + 1
    for n, M in enumerate(info["maps"]):                    # things: same spot, turned with their map
        for i, t in enumerate(S[M["map"]]["things"]):
            if n and t[3] in (1, 2, 3, 4, 11) or i in M.get("unplaced_things", []) or i in M.get("cleared_things", []): continue
            d = next((q["by"] for q in M.get("islands", []) if q["box"][0] <= t[0] <= q["box"][2] and q["box"][1] <= t[1] <= q["box"][3]), (0, 0))
            if str(i) in M.get("moved_things", {}): d = tuple(p - q for p, q in zip(M["moved_things"][str(i)], t))
            x, y = turned((t[0] + d[0], t[1] + d[1]), M["turn"]); u = (x + M["offset"][0], y + M["offset"][1], (t[2] + M["turn"]) % 360, t[3], t[4])
            if not T.get(u): diff.append((M["map"], "thing", t[:4]))
            else: T[u] -= 1
    res["things_added"] = sorted(t[3] for t, c in T.items() for _ in range(c))
    cutmaps = {}
    for x in diff: cutmaps.setdefault(x[0], []).append(x[1:])
    res["authored_unchanged"] = {"differences": cutmaps}
    res["tagged_specials"] = {"same_target": spec_ok, "changed": spec_bad, **({"without_target_in_the_source_map_too": nowhere} if nowhere else {})}
    res["left_out_things"] = {M["map"]: len(M["unplaced_things"]) for M in info["maps"] if M.get("unplaced_things")}
    starts = [t for t in m["things"] if t[3] in (1, 2, 3, 4, 11)]
    first = info["maps"][0]["box"]
    if any(M.get("rocks") for M in info["maps"]):
        res["rocks"] = {M["map"]: {"rocks": len(M["rocks"]), "new_walls": sum(b - a for a, b in (r["lines"] for r in M["rocks"])), "lines_cut": len(M["rock_pieces"]), **({"lines_taken_out": len(M["buried_lines"])} if M.get("buried_lines") else {}), "things_cleared": len(M["cleared_things"])} for M in info["maps"] if M.get("rocks")}
    res["starts"] = {"count_by_type": {k: sum(t[3] == k for t in starts) for k in (1, 2, 3, 4, 11)}, "all_in_first_map": all(first[0] <= t[0] <= first[2] and first[1] <= t[1] <= first[3] for t in starts)}
    # 5 blockmap
    bm = m["blockmap"]; bx, by, W, H = struct.unpack_from("<hhHH", bm); w = struct.unpack("<%dH" % (len(bm) // 2), bm); miss = 0
    lists = []
    for c in range(W * H):
        q = w[4 + c] + 1; s = set()
        while w[q] != 0xFFFF: s.add(w[q]); q += 1
        lists.append(s)
    for i, l in enumerate(m["lines"]):
        a, b = V[l[0]], V[l[1]]; n = max(2, int(math.dist(a, b) / 2))
        for k in range(n + 1):
            x, y = a[0] + (b[0] - a[0]) * k / n, a[1] + (b[1] - a[1]) * k / n
            if i not in lists[int((y - by) // 128) * W + int((x - bx) // 128)]: miss += 1
    res["blockmap"] = {"blocks": W * H, "words": len(w), "points_missing_their_line": miss}
    # 6 reject
    n = len(m["sectors"]); R = m["reject"]; own = {}
    for k, M in enumerate(info["maps"]):
        for s in range(*M["sectors"]): own[s] = k
    leak = sum(1 for i in own for j in own if own[i] != own[j] and not (R[(i * n + j) >> 3] >> ((i * n + j) & 7)) & 1)
    res["reject"] = {"bytes": len(R), "pairs_that_see_across_maps": leak}
    # 7 numbers: who owns each tag, going by the line and sector ranges
    who = lambda i, key: next((M["map"] for M in info["maps"] if M[key][0] <= i < M[key][1]), None)
    seam = {t: j["name"] for j in info["joins"] for t in j["tags"].values()}
    users, stray, table = {}, [], {}
    lent = {t["line"]: (t["in"], j) for j in info["joins"] for t in j["trips"] if "in" in t}     # a trip line of a join that works a room of the map it leads to, and says so
    for i, s in enumerate(m["sectors"]):
        if s[6]:
            w = who(i, "sectors") or (gates[i]["map"] if i in gates else None) or next(j["name"] for j in info["joins"] if j["sectors"][0] <= i < j["sectors"][1])
            users.setdefault(s[6], set()).add(w); table.setdefault(w, [set(), set(), 0, 0])[0].add(s[6])
    for i, l in enumerate(m["lines"]):
        w = who(i, "lines")
        if w is None or l[4] in seam and i in opened:        # a join's own line, or the wall it opened
            w = seam.get(l[4])
        if i in lent:
            to, j = lent[i]; room = next((q for M in info["maps"] if M["map"] == to for q in range(*M["sectors"]) if m["sectors"][q][6] == l[4]), None)
            if to not in (j["from"], j["to"]) or room is None: stray.append((i, l[3], l[4], "no room of %s has this number" % to))
            else: w = j["name"]; users.setdefault(l[4], set()).add(to); table.setdefault(w, [set(), set(), 0, 0])[2] += 1; continue
        if l[4]:
            users.setdefault(l[4], set()).add(w); table.setdefault(w, [set(), set(), 0, 0])[1].add(l[4]); table[w][2] += 1
            if l[3] and not any(s[6] == l[4] for s in m["sectors"]) and not any(w == q[0] and i - next(M["lines"][0] for M in info["maps"] if M["map"] == w) == q[1] for q in nowhere): stray.append((i, l[3], l[4], "no room has this number"))
        elif l[3] and l[3] not in TAGLESS and not (w and S[w]["lines"][i - next(M["lines"][0] for M in info["maps"] if M["map"] == w)][3:5] == l[3:5]): stray.append((i, l[3], 0, "needs a number and has none"))
        if l[3] in TELEPORT: table.setdefault(w, [set(), set(), 0, 0])[3] += 1
    shared = {t: sorted(map(str, w)) for t, w in users.items() if len(w) > 1}
    outside = [(M["map"], t) for M in info["maps"] for t in table.get(M["map"], [set(), set()])[0] | table.get(M["map"], [set(), set()])[1] if not M["tag_base"] < t < M["tag_base"] + M.get("tag_width", 1000)]
    pads = {}
    for t in m["things"]:
        if t[3] == 14:
            for q in rooms_at(m, t[0], t[1]): pads.setdefault(who(q, "sectors"), []).append(m["sectors"][q][6])
    aim = [(i, l[4]) for i, l in enumerate(m["lines"]) if l[3] in TELEPORT and l[4] not in pads.get(who(i, "lines"), [])]
    never = {(M["map"], tag + M["tag_base"]) for M in info["maps"] for tag in {l[4] for l in S[M["map"]]["lines"] if l[3] in TELEPORT} - {S[M["map"]]["sectors"][q][6] for t in S[M["map"]]["things"] if t[3] == 14 for q in rooms_at(S[M["map"]], t[0], t[1])}}
    dead = [a for a in aim if (who(a[0], "lines"), a[1]) in never]; aim = [a for a in aim if a not in dead]      # they led nowhere in their own map either
    res["numbers"] = {"owners": {k: {"room_numbers": len(v[0]), "line_numbers": len(v[1]), "numbered_lines": v[2], "teleporter_lines": v[3], "landing_pads": len(pads.get(k, []))} for k, v in table.items()},
                      "distinct": len(users), "shared": shared, "outside_their_block": outside, "boss_number_666": 666 in users or 667 in users, "stray": stray, "teleporters_without_a_pad_in_their_map": aim, **({"without_a_pad_in_the_source_map_too": dead} if dead else {})}
    wrong = [i for i, g in gates.items() if m["sectors"][i][6] != g["tag"] or not any(m["sectors"][q][6] == g["tag"] for M in info["maps"] if M["map"] == g["map"] for q in range(*M["sectors"])) or m["sectors"][i][0] != m["sectors"][i][1]]
    res["tunnels"] = {"walls_cut": len(cuts), "gates": len(gates), "gates_wrong": wrong}
    res["zero_length_lines"] = zero_lines
    res["ok"] = not zero_lines and not res["own_pictures"]["faults"] and not wrong and not shared and not outside and not stray and not aim and not res["numbers"]["boss_number_666"] and res["lookup"]["wrong_more_than_2_from_a_wall"] == 0 and not gaps and not odd and not spec_bad and miss == 0 and leak == 0 and not cutmaps and res["starts"]["all_in_first_map"] and res["starts"]["count_by_type"][1] == 1
    return res


if __name__ == "__main__":
    a = sys.argv[1:]; over = [a[i + 1] for i, v in enumerate(a) if v == "--over"]
    r = check(a[0], [a[1]] + over, int(a[a.index("--samples") + 1]) if "--samples" in a else 60000)
    print(json.dumps(r, indent=1)); sys.exit(0 if r["ok"] else 1)
