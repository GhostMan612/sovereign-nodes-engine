#!/usr/bin/env python3
"""Join several Doom-format maps into one walkable map.

    python3 -I build_operation.py PLAN.json SOURCE.wad OUT.wad [--over MORE.wad ...] [--report R.json]

Reads the maps named in the plan from any WAD that holds them, turns each one
by quarter turns and puts it where the plan says, opens every exit into the
rooms the plan draws for that join, and writes one PWAD with one merged map.
`--over` lays a further WAD over the source, as the game does when it loads
both: its maps, wall pictures and texture lists win. SIGIL needs that.
Standard library only. Nothing is read from an engine or a node builder; the
lump layouts are the documented ones (UDMF/Doom wiki "WAD", "Linedef" and
"Node" pages) and the node builder below is original work.

How the pieces fit:
  * a map is only turned, moved and raised or lowered as a whole. Its rooms, walls, tags and things keep
    their order; the plan lists every wall that is opened and every corner of
    out-of-reach scenery that is moved.
  * a join is a list of rooms in merged-map units. Rooms that share an edge
    are open to each other, a room edge on an opened map wall is a doorway,
    and every other edge is a wall.
  * a map whose start lies deep inside it is reached by a tunnel: a join room
    with `through` takes a stretch of one of the map's own corridors, and a
    `gate` room beside it is a wall until the map's own switch opens it. With
    `shut` it runs right through a wall that sinks or rises later on (a room
    whose floor and ceiling meet): what is left of the wall stands on both
    sides of the tunnel until the map's own switch moves it.
  * a part of a map that is only reached by teleporter (`islands`) can be moved
    on its own, things and all.
  * open ground that stretches far beyond a map, like a sea of lava, can be cut
    closer (`rocks`): what lies inside the shape becomes solid, with cliffs
    round it, so the next map and its join fit there.
    `snap` lets a cut bend a wall by less than a unit where no whole number
    lies on it. `bury` names an open spot for the lines that lie wholly in a
    rock: they stay in the list, so no line number changes, but show nothing.
  * a trip line of a join may work a room of the map it leads to (`in`): the
    front door of the house the next map starts in, which only opens from inside.
  * an opened wall can call a lift of the join (`special`, `tag`, and `face` for
    its picture) for a player who stands on the map's side of it: a drawbridge
    over a chasm that the player has to pass along the bottom of later on.
  * a wall is named by its number, or, when a rock put it up, by where it is
    (`at`, for the wall an exit opens too).
  * `umapinfo_keep` carries over what the UMAPINFO of each source says about maps
    that stay single, because only the last UMAPINFO in a pack counts.
  * a later source can change a wall picture that maps of an earlier one use
    too: SIGIL II makes three of Doom's pictures taller, and the doors of all
    earlier maps then show them too high. `own_pictures` gives this map the
    later look under a name of its own ({"BIGDOOR6": "S2DOOR6"}) and the old
    name its earlier look back, in a texture list of the map's own WAD.
  * wall pictures run on from wall to wall and round corners. A `base` in a
    style or room is the height they all stand on; `faces` set one wall. With
    `line_up` in a join they also run on over doorways and steps, and start
    from the map's own walls.
  * NODES, SEGS, SSECTORS and BLOCKMAP are built new for the whole map, so
    maps and joins may interlock. REJECT keeps the authored bits and marks
    sectors of different maps as unable to see each other.
"""
import json, math, re, struct, sys

NONE = 0xFFFF
IMPASS, NOMON, TWOSIDED, UPPER_UNPEG, LOWER_UNPEG, SECRET, SOUNDBLOCK, HIDDEN = 1, 2, 4, 8, 16, 32, 64, 128
STARTS = (1, 2, 3, 4, 11)
EXIT_NORMAL, EXIT_SECRET = {11, 52, 197}, {51, 124, 198}
# Specials that act on the line itself or its back sector, so tag 0 is right.
TAGLESS = {0, 1, 26, 27, 28, 31, 32, 33, 34, 117, 118, 48, 85, 255, 11, 51, 52, 124, 197, 198, 9999, 138}
BURIED = 8          # how long a line is once it was moved out of a rock: too short to matter, long enough for the node builder
S_OPEN, W_OPEN = 115, 106  # switch opens outer; entry threshold re-opens its door: joins are two-way, nothing shuts behind the player (soft-lock fix)
MAP_LUMPS = ["THINGS", "LINEDEFS", "SIDEDEFS", "VERTEXES", "SEGS", "SSECTORS", "NODES", "SECTORS", "REJECT", "BLOCKMAP"]
RUN = 583.0         # map units a running player covers in a second
STEP, HEAD = 24, 56  # what a player can step up, and stand under


class PlanError(Exception):
    pass


def nm(b):
    return b.split(b"\0", 1)[0].decode("latin1").upper()


def pad8(s):
    return s.encode("latin1").ljust(8, b"\0")


def turned(p, k):
    """p after k quarter turns to the left about 0,0"""
    x, y = p
    return ((x, y), (-y, x), (-x, -y), (y, -x))[k]


# ---------------------------------------------------------------- WAD input
class Wad:
    """one WAD, or several laid over each other: the last lump of a name counts"""
    def __init__(self, *files):
        self.dir, self.of = [], []
        for data in files:
            magic, n, off = struct.unpack_from("<4sii", data, 0)
            if magic not in (b"IWAD", b"PWAD"):
                raise PlanError("not a WAD file")
            for i in range(n):
                p, s, name = struct.unpack_from("<ii8s", data, off + 16 * i)
                self.dir.append((nm(name), p, s)); self.of.append(data)

    def raw(self, i):
        _, p, s = self.dir[i]
        return self.of[i][p:p + s]

    def textures(self):
        out, last = {}, {name: i for i, (name, _, _) in enumerate(self.dir)}
        for i, (name, _, s) in enumerate(self.dir):
            if name in ("TEXTURE1", "TEXTURE2") and s and i == last[name]:
                d = self.raw(i)
                for k in range(struct.unpack_from("<i", d, 0)[0]):
                    q, = struct.unpack_from("<i", d, 4 + 4 * k)
                    w, h = struct.unpack_from("<hh", d, q + 12)
                    out.setdefault(nm(d[q:q + 8]), (w, h))
        return out

    def flats(self):
        out, on = set(), False
        for name, _, s in self.dir:
            if name in ("F_START", "FF_START"):
                on = True
            elif name in ("F_END", "FF_END"):
                on = False
            elif on and s:
                out.add(name)
        return out | {"F_SKY1"}

    def map(self, name):
        hit = None
        for i, (n, _, _) in enumerate(self.dir):
            if n == name and [x[0] for x in self.dir[i + 1:i + 9]] == MAP_LUMPS[:8]:
                hit = i  # the last one wins, as when a PWAD is layered on top
        if hit is None:
            raise PlanError("map %s is not in the source WAD" % name)
        return Map(name, {self.dir[j][0]: self.raw(j) for j in range(hit + 1, min(hit + 11, len(self.dir)))})


class Map:
    def __init__(self, name, g):
        u = lambda f, k: [list(x) for x in struct.iter_unpack(f, g[k])]
        self.name = name
        self.things = u("<hhHHH", "THINGS")
        self.lines = u("<HHHHHHH", "LINEDEFS")
        self.sides = [[a, b, nm(c), nm(d), nm(e), f] for a, b, c, d, e, f in struct.iter_unpack("<hh8s8s8sH", g["SIDEDEFS"])]
        self.verts = [tuple(v) for v in struct.iter_unpack("<hh", g["VERTEXES"])]
        self.sectors = [[a, b, nm(c), nm(d), e, f, t] for a, b, c, d, e, f, t in struct.iter_unpack("<hh8s8shHH", g["SECTORS"])]
        self.reject = g.get("REJECT", b"")

    def sector_of(self, line, side=0):
        s = self.lines[line][5 + side]
        return None if s == NONE else self.sides[s][5]


# ------------------------------------------------------------ audit of a map
def audit(m):
    """Lines whose special can never reach a sector, and other faults."""
    tags = {s[6] for s in m.sectors if s[6]}
    out = []
    for i, l in enumerate(m.lines):
        sp, tag = l[3], l[4]
        if sp and sp not in TAGLESS:
            if tag == 0:
                out.append({"line": i, "special": sp, "tag": 0, "fault": "needs a tag and has none: it would act on every untagged sector"})
            elif tag not in tags:
                out.append({"line": i, "special": sp, "tag": tag, "fault": "no sector carries this tag"})
        if sp == 0 and tag and tag not in tags:
            out.append({"line": i, "special": 0, "tag": tag, "fault": "tag with no special and no sector: does nothing", "harmless": True})
        if l[5] == NONE:
            out.append({"line": i, "fault": "no front side"})
        if sp in (1, 26, 27, 28, 31, 32, 33, 34, 117, 118) and l[6] == NONE:
            out.append({"line": i, "special": sp, "fault": "door line with no sector behind it"})
        if bool(l[2] & TWOSIDED) != (l[6] != NONE):
            out.append({"line": i, "fault": "two-sided flag does not match its sides"})
        if m.verts[l[0]] == m.verts[l[1]]:
            out.append({"line": i, "fault": "zero length"})
    return out


# ----------------------------------------------------------------- geometry
def cross(ax, ay, bx, by):
    return ax * by - ay * bx


def along(p, a, b):
    """distance from a along a-b if p lies on it, else None (exact integers)"""
    d = (b[0] - a[0], b[1] - a[1])
    if cross(d[0], d[1], p[0] - a[0], p[1] - a[1]):
        return None
    t = d[0] * (p[0] - a[0]) + d[1] * (p[1] - a[1])
    return t / math.hypot(*d) if 0 <= t <= d[0] ** 2 + d[1] ** 2 else None


def seg_gap(a, b, c, d):
    """shortest distance between two segments, 0 when they cross"""
    def pt(p, a, b):
        q = (b[0] - a[0], b[1] - a[1]); L = q[0] ** 2 + q[1] ** 2
        t = max(0, min(1, ((p[0] - a[0]) * q[0] + (p[1] - a[1]) * q[1]) / L)) if L else 0
        return math.hypot(p[0] - a[0] - t * q[0], p[1] - a[1] - t * q[1])
    s = lambda p, a, b: cross(b[0] - a[0], b[1] - a[1], p[0] - a[0], p[1] - a[1])
    if s(a, c, d) * s(b, c, d) < 0 and s(c, a, b) * s(d, a, b) < 0:
        return 0.0
    return min(pt(a, c, d), pt(b, c, d), pt(c, a, b), pt(d, a, b))


def hits_box(a, b, box):
    """does segment a-b meet the closed box x0, y0, x1, y1?"""
    t0, t1 = 0.0, 1.0
    for k in (0, 1):
        d, lo, hi = b[k] - a[k], box[k], box[k + 2]
        if d == 0:
            if not lo <= a[k] <= hi: return False
            continue
        u, v = sorted(((lo - a[k]) / d, (hi - a[k]) / d))
        t0, t1 = max(t0, u), min(t1, v)
    return t1 >= t0


def bam(dx, dy):
    return int(round(math.atan2(dy, dx) / (2 * math.pi) * 65536)) & 0xFFFF


class Rows:
    """which sector a point is in, by looking east for the nearest wall"""
    def __init__(self, op, lines):
        self.op, self.b = op, {}
        for li in lines:
            a, b = (op.verts[v] for v in op.lines[li][:2])
            if a[1] != b[1]:
                for r in range(min(a[1], b[1]) // 64, max(a[1], b[1]) // 64 + 1):
                    self.b.setdefault(r, []).append((a, b, op.lines[li]))

    def sector(self, x, y):
        best = None
        for a, b, l in self.b.get(math.floor(y) // 64, ()):
            if (a[1] < y) != (b[1] < y):
                X = a[0] + (b[0] - a[0]) * (y - a[1]) / (b[1] - a[1])
                if X > x and (best is None or X < best[0]):
                    best = (X, l[6] if b[1] > a[1] else l[5])
        return None if best is None or best[1] == NONE else self.op.sides[best[1]][5]


def flat_rows(m):
    """Rows over a map in its own coordinates, as it is now"""
    flat = type("Flat", (), {})(); flat.verts, flat.lines, flat.sides = list(m.verts), [list(l) for l in m.lines], [list(s) for s in m.sides]
    return Rows(flat, range(len(m.lines)))


# ------------------------------------------------------------- the operation
class Operation:
    def __init__(self, plan, wad):
        self.plan, self.wad = plan, wad
        self.maps, self.turn, self.off, self.box = [], [], [], []
        self.log = {"maps": [], "joins": [], "faults": {}, "removed_things": {}, "moved_scenery": {}}
        self.tex, self.flat = wad.textures(), wad.flats()
        self.verts, self.vkey = [], {}
        self.lines, self.sides, self.sectors, self.things = [], [], [], []
        self.line_base, self.sector_base = [], []

    def index(self, name):
        for i, m in enumerate(self.maps):
            if m.name == name.upper():
                return i
        raise PlanError("no map %s in the plan" % name)

    def merge(self):
        for k, spec in enumerate(self.plan["maps"]):
            m = self.wad.map(spec["name"].upper())
            ox, oy = spec["at"]; q = spec.get("turn", 0)
            if q % 90:
                raise PlanError("%s: a map turns by 0, 90, 180 or 270" % m.name)
            q = q // 90 % 4
            if ox % 64 or oy % 64:
                raise PlanError("%s: offsets must be multiples of 64 so floor patterns stay put" % m.name)
            self.log["faults"][m.name] = audit(m)
            for fix in spec.get("fixes", []):
                l = m.lines[fix["line"]]
                l[3], l[4] = fix.get("special", l[3]), fix.get("tag", l[4])
            shift = self.move_islands(m, spec.get("islands"))
            self.move_scenery(m, spec.get("scenery"), shift)
            self.cut_rocks(m, spec.get("rocks"), shift)
            put = lambda p, q=q, o=(ox, oy): tuple(a + b for a, b in zip(turned(p, q), o))
            m.put = put
            used = [put(m.verts[v]) for l in m.lines for v in l[:2]]
            self.maps.append(m); self.off.append((ox, oy)); self.turn.append(q)
            self.box.append((min(p[0] for p in used), min(p[1] for p in used), max(p[0] for p in used), max(p[1] for p in used)))
            vb, sb, cb = len(self.verts), len(self.sides), len(self.sectors)
            self.line_base.append(len(self.lines)); self.sector_base.append(cb)
            self.verts += [put(v) for v in m.verts]
            base, width = spec["tag_base"], spec.get("tag_width", 1000)
            mt = lambda t: 0 if t == 0 else t + base
            if max([s[6] for s in m.sectors] + [l[4] for l in m.lines] + [0]) >= width:
                raise PlanError("%s: its tag block is %d wide and this map needs more: set tag_width" % (m.name, width))
            for other in self.plan["maps"][:k]:
                if base < other["tag_base"] + other.get("tag_width", 1000) and other["tag_base"] < base + width:
                    raise PlanError("%s: its tag block overlaps the one of %s" % (m.name, other["name"]))
            if base + width > self.plan["seam_tag_base"]:
                raise PlanError("%s: its tag block runs into the tags of the joins" % m.name)
            for l in m.lines:
                self.lines.append([l[0] + vb, l[1] + vb, l[2], l[3], mt(l[4]), l[5] + sb, NONE if l[6] == NONE else l[6] + sb])
            self.sides += [s[:5] + [s[5] + cb] for s in m.sides]
            up = spec.get("raise", 0)                       # heights are only ever compared, so a whole map can go up or down
            self.sectors += [[s[0] + up, s[1] + up] + s[2:6] + [mt(s[6])] for s in m.sectors]
            T = [list(put((t[0] + d[0], t[1] + d[1]))) + [(t[2] + 90 * q) % 360] + t[3:] for t, d in zip(m.things, shift)]
            keep = [t for t in T if not (k and t[3] in STARTS)]
            if self.plan.get("leave_out_unplaced"):         # no skill flag: the original game never puts it in the level
                m.unplaced = [i for i, t in enumerate(m.things) if not t[4] & 7 and t[3] not in STARTS]
                keep = [t for t in keep if t[4] & 7 or t[3] in STARTS]
            gone = {id(T[i]) for i in m.cleared}
            keep = [t for t in keep if id(t) not in gone]
            self.log["removed_things"][m.name] = len(T) - len(keep)
            m.start = next((t[:3] for t in T if t[3] == 1), None)
            m.start_room = next((flat_rows(m).sector(t[0] + .01, t[1] + .01) for t in m.things if t[3] == 1), None)
            self.things += keep
        for v in self.verts:
            if not all(-32768 <= c <= 32767 for c in v):
                raise PlanError("vertex %s is outside the 16-bit range" % (v,))
        for i, v in enumerate(self.verts):
            self.vkey.setdefault(v, i)
        self.map_line_count = len(self.lines)

    def move_scenery(self, m, spec, shift):
        """move corners of rooms nobody can enter, and things in them, or change their floors; refuse to touch any other room"""
        m.changed_rooms, m.unblocked, m.moved_things = {}, [], {}
        if not spec:
            return
        before = flat_rows(m)
        ok = set(spec["sectors"]); to = {tuple(a): tuple(b) for a, b in spec.get("move", [])}
        rooms = lambda i: {m.sector_of(i, s) for s in (0, 1)} - {None}
        for i, l in enumerate(m.lines):
            if any(m.verts[v] in to for v in l[:2]):
                bad = rooms(i) - ok
                if bad:
                    raise PlanError("%s: moving line %d would change room %s" % (m.name, i, sorted(bad)))
        lost = set(to) - set(m.verts)
        if lost:
            raise PlanError("%s: no corner at %s" % (m.name, sorted(lost)))
        for k, f in spec.get("floors", {}).items():         # a ledge becomes a step
            if int(k) not in ok:
                raise PlanError("%s: room %s is not in the list of scenery" % (m.name, k))
            m.sectors[int(k)][0] = f; m.changed_rooms[int(k)] = f
        for i in spec.get("unblock", []):                   # lines that kept the player off it, or off the automap
            if not rooms(i) & ok:
                raise PlanError("%s: line %d is not part of the scenery" % (m.name, i))
            m.lines[i][2] &= ~(IMPASS | HIDDEN) if m.lines[i][6] != NONE else ~HIDDEN
            m.unblocked.append(i)
        self.log["moved_scenery"][m.name] = spec.get("move", [])
        m.verts = [to.get(v, v) for v in m.verts]
        after = flat_rows(m)
        for i, t in enumerate(m.things):                    # a room that changes its shape keeps everything that was in it
            home, new = before.sector(t[0] + .01, t[1] + .01), spec.get("things", {}).get(str(i))
            if new is not None:
                if home not in ok or after.sector(new[0] + .01, new[1] + .01) != home:
                    raise PlanError("%s: thing %d does not stay in its own room of the scenery" % (m.name, i))
                shift[i] = (new[0] - t[0], new[1] - t[1]); m.moved_things[i] = [new[0], new[1]]
            elif home in ok and after.sector(t[0] + .01, t[1] + .01) != home:
                raise PlanError("%s: thing %d at %s is outside its room now: say in `things` where it goes" % (m.name, i, t[:2]))
        for chain in spec.get("run_on", []):                # carry the wall picture on along these walls
            x = 0
            for i in chain:
                if not rooms(i) <= ok:
                    raise PlanError("%s: line %d is not part of the scenery" % (m.name, i))
                m.sides[m.lines[i][5]][0] = x; x += round(math.dist(*(m.verts[v] for v in m.lines[i][:2])))

    def cut_rocks(self, m, specs, shift):
        """turn everything of the map that lies inside a shape into solid rock, with a wall round it on the map's side"""
        m.rocks, m.rock_pieces, m.cleared, m.buried = [], {}, [], []
        for spec in specs or []:
            P = [tuple(p) for p in spec["poly"]]
            if sum(cross(*a, *b) for a, b in zip(P, P[1:] + P[:1])) < 0:
                P = P[::-1]                                 # counterclockwise: the map is on the right of every edge
            E, first = list(zip(P, P[1:] + P[:1])), len(m.lines); at = flat_rows(m); on_edge = {e: set(e) for e in E}
            tex = spec["wall"]; snap = .75 if spec.get("snap") else .01; gone = []
            if tex not in self.tex:
                raise PlanError("%s: texture %s is not in the source WAD" % (m.name, tex))
            vkey = {}
            for i, v in enumerate(m.verts): vkey.setdefault(v, i)
            def vert(p):
                if p not in vkey: vkey[p] = len(m.verts); m.verts.append(p)
                return vkey[p]
            def side_of(p, q):
                """is the stretch p-q inside the rock (1), outside (0), or along its edge (the edge)"""
                e = next((e for e in E if along(p, *e) is not None and along(q, *e) is not None), None)
                return e if e else int(in_poly(((p[0] + q[0]) / 2, (p[1] + q[1]) / 2), P))
            for i in range(first):
                l = m.lines[i]; a, b = m.verts[l[0]], m.verts[l[1]]; cuts = {a, b}
                for e in E:
                    c, d = e; s = lambda p, u, v: cross(v[0] - u[0], v[1] - u[1], p[0] - u[0], p[1] - u[1])
                    cuts |= {p for p in e if along(p, a, b) is not None}
                    on_edge[e] |= {p for p in (a, b) if along(p, c, d) is not None}
                    if s(a, c, d) * s(b, c, d) < 0 and s(c, a, b) * s(d, a, b) < 0:
                        t = s(a, c, d) / (s(a, c, d) - s(b, c, d)); x, y = a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t; q = (round(x), round(y))
                        if math.dist(q, (x, y)) > snap:
                            raise PlanError("%s: the rock crosses line %d at %.2f, %.2f. Give it a corner on a whole number there, or let it `snap`" % (m.name, i, x, y))
                        cuts.add(q); on_edge[e].add(q)
                row = sorted(cuts, key=lambda p: math.dist(p, a)); left = []
                for p, q in zip(row, row[1:]):
                    where = side_of(p, q)
                    if where != 0: continue                 # along its edge the rock puts up its own wall
                    if left and left[-1][1] == p: left[-1][1] = q
                    else: left.append([p, q])
                if left == [[a, b]]: continue
                if l[3] or l[4]:
                    raise PlanError("%s: line %d does something, so the rock can't cut it" % (m.name, i))
                if not left:
                    if "bury" not in spec:
                        raise PlanError("%s: line %d lies wholly in the rock: say where such lines go with `bury`" % (m.name, i))
                    gone.append(i); continue
                pieces = []; old = list(l)
                for n, (p, q) in enumerate(left):
                    sides = []
                    for z, off in ((old[5], math.dist(p, a)), (old[6], math.dist(q, b))):
                        if z == NONE: sides.append(NONE); continue
                        S = list(m.sides[z]); S[0] = int(S[0] + off); m.sides.append(S); sides.append(len(m.sides) - 1)
                    if n == 0: m.lines[i][0], m.lines[i][1], m.lines[i][5], m.lines[i][6] = vert(p), vert(q), sides[0], sides[1]
                    else: pieces.append(len(m.lines)); m.lines.append([vert(p), vert(q), old[2], 0, 0] + sides)
                m.rock_pieces.setdefault(i, []).extend(pieces)
            if gone:                                        # out of the way, end to end, inside one room: seen and felt by nobody
                bx, by = spec["bury"]; end = bx + BURIED * len(gone); home = at.sector(bx + .01, by + .01)
                if home is None or in_poly((bx + .01, by + .01), P) or any(hits_box(m.verts[l[0]], m.verts[l[1]], (bx - 1, by - 1, end + 1, by + 1)) for l in m.lines):
                    raise PlanError("%s: %d lines wholly in the rock need open ground from %d, %d to %d, %d" % (m.name, len(gone), bx, by, end, by))
                for n, i in enumerate(gone):
                    m.sides += [[0, 0, "-", "-", "-", home], [0, 0, "-", "-", "-", home]]
                    m.lines[i] = [vert((bx + BURIED * n, by)), vert((bx + BURIED * (n + 1), by)), TWOSIDED | HIDDEN, 0, 0, len(m.sides) - 2, len(m.sides) - 1]
                m.buried += gone
            x = 0
            for e in E:
                L = math.dist(*e); n = ((e[1][1] - e[0][1]) / L, -(e[1][0] - e[0][0]) / L); row = sorted(on_edge[e], key=lambda p: math.dist(p, e[0]))
                for p, q in zip(row, row[1:]):
                    s = at.sector((p[0] + q[0]) / 2 + n[0] * .05 + .001, (p[1] + q[1]) / 2 + n[1] * .05 + .0013)
                    if s is not None:                       # solid on both sides otherwise
                        m.sides.append([round(x) % self.tex[tex][0], 0, "-", "-", tex, s])
                        m.lines.append([vert(p), vert(q), IMPASS, 0, 0, len(m.sides) - 1, NONE])
                    x += math.dist(p, q)
            clear = set(spec.get("clear", []))
            for i, t in enumerate(m.things):
                p = (t[0] + shift[i][0], t[1] + shift[i][1])
                if in_poly((p[0] + .01, p[1] + .01), P):
                    if i not in clear:
                        raise PlanError("%s: thing %d (type %d) at %s is inside the rock: list it in `clear` to leave it out" % (m.name, i, t[3], p))
                    m.cleared.append(i)
            m.rocks.append({"poly": [list(p) for p in P], "wall": tex, **({"snap": True} if spec.get("snap") else {}), "lines": [len(m.lines) - sum(1 for k in range(first, len(m.lines)) if not any(k in v for v in m.rock_pieces.values())), len(m.lines)]})

    def move_islands(self, m, specs):
        """move rooms that no other room touches, with everything in them; how far each thing goes"""
        m.islands = []; m.corner_moves = {}
        if not specs:
            return [(0, 0)] * len(m.things)
        at = flat_rows(m); home = [at.sector(t[0] + .01, t[1] + .01) for t in m.things]
        out, verts, users = [(0, 0)] * len(m.things), list(m.verts), {}
        for i, l in enumerate(m.lines):
            for v in l[:2]: users.setdefault(v, []).append(i)
        for isle in specs:
            S, (dx, dy) = set(isle["sectors"]), isle["by"]
            if dx % 64 or dy % 64:
                raise PlanError("%s: rooms move by multiples of 64 so floor patterns stay put" % m.name)
            mine = [i for i in range(len(m.lines)) if {m.sector_of(i, 0), m.sector_of(i, 1)} & S]
            for i in mine:
                if {m.sector_of(i, 0), m.sector_of(i, 1)} - S - {None}:
                    raise PlanError("%s: line %d joins the rooms to move to another room" % (m.name, i))
            V = {v for i in mine for v in m.lines[i][:2]}
            if any(i not in set(mine) for v in V for i in users[v]):
                raise PlanError("%s: the rooms to move share a corner with another room" % m.name)
            xs, ys = [m.verts[v][0] for v in V], [m.verts[v][1] for v in V]; box = [min(xs), min(ys), max(xs), max(ys)]
            if any(box[0] <= m.verts[v][0] <= box[2] and box[1] <= m.verts[v][1] <= box[3] for v in users if v not in V):
                raise PlanError("%s: other rooms reach into the box of the rooms to move" % m.name)
            for v in V:
                verts[v] = (m.verts[v][0] + dx, m.verts[v][1] + dy); m.corner_moves[v] = verts[v]
            for k, h in enumerate(home):
                if h in S: out[k] = (dx, dy)
            m.islands.append({"sectors": sorted(S), "box": box, "by": [dx, dy]})
        m.verts = verts
        return out

    # ---- new records
    def vert(self, p):
        p = (int(round(p[0])), int(round(p[1])))
        if p not in self.vkey:
            if not all(-32768 <= c <= 32767 for c in p):
                raise PlanError("vertex %s is outside the 16-bit range" % (p,))
            self.vkey[p] = len(self.verts); self.verts.append(p)
        return self.vkey[p]

    def side(self, sector, up="-", low="-", mid="-", x=0, y=0):
        for t in (up, low, mid):
            if t != "-" and t not in self.tex:
                raise PlanError("texture %s is not in the source WAD" % t)
        self.sides.append([int(x), int(y), up, low, mid, sector]); return len(self.sides) - 1

    def line(self, p, q, flags, sp, tag, s0, s1):
        self.lines.append([self.vert(p), self.vert(q), flags, sp, tag, s0, s1]); return len(self.lines) - 1


# --------------------------------------------------------------------- joins
class Room:
    """One room of a join. lo..hi is how far its floor travels, shut..top its ceiling."""

    def __init__(self, op, join, spec, st):
        g = lambda k, d=None: spec.get(k, st.get(k, d))
        self.id, self.spec, self.door = spec["id"], spec, spec.get("door")
        self.through, self.gate = spec.get("through"), spec.get("gate")
        if self.through:                                    # a stretch of the map's own corridor, or a wall across it
            k = op.index(self.through["map"]); own = op.sectors[op.sector_base[k] + self.through["sector"]]
            self.within = MapRoom(op, op.sector_base[k] + self.through["sector"])
            if self.through.get("shut"):                    # the wall keeps its number, and moves with it on both sides of the tunnel
                if own[0] != own[1] or not own[6] or self.gate:
                    raise PlanError("%s: `shut` is for a room that is a wall now and that the map moves later on" % spec["id"])
                self.within.riser = self.within.wall = g("riser"); self.within.moves = True
            elif own[6] or own[5]:
                raise PlanError("%s: the corridor it goes through moves or does something, so it can't be cut" % spec["id"])
            else:
                spec = dict(spec, floor=own[0], ceiling=own[1], floor_flat=own[2], ceiling_flat=own[3], light=own[4])
        elif self.gate:
            raise PlanError("%s: a gate needs `through`" % spec["id"])
        if "rect" in spec:
            x0, y0, x1, y1 = spec["rect"]; pts = [(x0, y0), (x0, y1), (x1, y1), (x1, y0)]
        else:
            pts = [tuple(p) for p in spec["poly"]]
        if sum(cross(*a, *b) for a, b in zip(pts, pts[1:] + pts[:1])) > 0:
            pts = pts[::-1]                                 # clockwise, so the room is on the right
        self.pts, self.inside = pts, spec.get("inside")
        self.floor = spec["floor"]
        if self.gate:                                       # shut until the map's own switch opens it, as any room with that number
            self.ceil = self.floor
            self.wall, self.face = g("track"), self.gate["face"]
            ff, cf, light = spec["floor_flat"], self.gate.get("ceiling_flat", spec["ceiling_flat"]), spec["light"]
        elif self.door:
            self.ceil = self.floor
            self.wall, self.face = g("track"), g("door_face")
            ff, cf, light = g("door_floor"), g("door_ceiling"), g("light")
        else:
            self.ceil = spec["ceiling"]
            self.wall, self.face = g("wall"), None
            ff, cf, light = g("floor_flat"), g("ceiling_flat"), g("light")
        self.shuts = bool(self.door or self.gate)           # floor and ceiling meet
        self.lo, self.hi = spec.get("travels", [self.floor, self.floor])
        self.riser, self.head, self.sky = g("riser"), spec.get("head"), cf == "F_SKY1"
        self.base = g("base")                               # the height every wall picture stands on, None: it hangs from the ceiling
        for t in (ff, cf):
            if t not in op.flat:
                raise PlanError("flat %s is not in the source WAD" % t)
        tag = join.tag(spec.get("tag", self.door)) if (self.door or "tag" in spec) else 0
        if self.gate:
            tag = self.gate["tag"] + op.plan["maps"][k]["tag_base"]
            if not any(s[6] == tag for s in op.sectors[op.sector_base[k]:op.sector_base[k] + len(op.maps[k].sectors)]):
                raise PlanError("%s: no room of %s has the number %d" % (spec["id"], self.through["map"], self.gate["tag"]))
        op.sectors.append([self.floor, self.ceil, ff, cf, light, spec.get("special", 0), tag])
        self.sector, self.top = len(op.sectors) - 1, None


class MapRoom:
    """a room of a map, as the rooms of a join see it"""
    door = gate = through = head = riser = None
    shuts = moves = False

    def __init__(self, op, sector):
        s = op.sectors[sector]
        self.id, self.sector, self.floor, self.ceil, self.sky = "sector %d" % sector, sector, s[0], s[1], s[3] == "F_SKY1"
        self.lo = self.hi = s[0]; self.wall = "-"; self.pts = []


class Join:
    def __init__(self, op, idx, spec):
        self.op, self.idx, self.spec, self.name = op, idx, spec, spec["name"]
        self.style = dict(op.plan["styles"]["default"], **op.plan["styles"].get(spec.get("style", "default"), {}))
        self.tags, self.next_tag = {}, op.plan["seam_tag_base"] + 10 * idx
        for t in ("outer", "inner", "entry"):
            self.tag(t)
        self.opened, self.trip_lines, self.my_lines, self.walls, self.cuts = [], [], [], [], []
        self.by_hand = set()                                # sides whose picture the plan places itself

    def tag(self, name):
        if name not in self.tags:
            if len(self.tags) == 10:
                raise PlanError("%s: more than ten tags" % self.name)
            self.tags[name] = self.next_tag; self.next_tag += 1
            if self.tags[name] > 32767:
                raise PlanError("seam tags must stay below 32768: sector tags are read back as signed numbers")
        return self.tags[name]

    def trip_tag(self, t):
        """the number a trip line works on: one of the join's own, or, with `in`, one of the rooms of a map it joins"""
        if "in" not in t:
            return self.tag(t["tag"])
        op = self.op; k = op.index(t["in"]); m = op.maps[k]
        if k not in (self.ka, self.kb):
            raise PlanError("%s: a trip line may only work rooms of the two maps it joins, not of %s" % (self.name, m.name))
        if not t["tag"] or not any(s[6] == t["tag"] for s in m.sectors):
            raise PlanError("%s: no room of %s has the number %s" % (self.name, m.name, t["tag"]))
        return t["tag"] + op.plan["maps"][k]["tag_base"]

    def stairs(self, s):
        """a flight as rooms: `steps` treads from floor[0] to floor[1], both ends not included"""
        x0, y0, x1, y1 = s["rect"]; n = s["steps"]; f0, f1 = s["floor"]; out = []
        d = {"n": (0, 1), "s": (0, -1), "e": (1, 0), "w": (-1, 0)}[s["climbs"]]
        L = (y1 - y0) if d[0] == 0 else (x1 - x0)
        if L % n:
            raise PlanError("%s: %d units do not divide into %d steps" % (self.name, L, n))
        if abs(f1 - f0) / (n + 1) > s.get("rise", 16) + 1e-9:
            raise PlanError("%s: %s needs more than %d steps" % (self.name, s["id"], n))
        for k in range(n):
            a, b = k * L // n, (k + 1) * L // n
            r = {(0, 1): (x0, y0 + a, x1, y0 + b), (0, -1): (x0, y1 - b, x1, y1 - a), (1, 0): (x0 + a, y0, x0 + b, y1), (-1, 0): (x1 - b, y0, x1 - a, y1)}[d]
            f = f0 + round((f1 - f0) * (k + 1) / (n + 1))
            q = {k_: v for k_, v in s.items() if k_ not in ("steps", "climbs", "rise", "headroom")}
            q.update(id="%s.%d" % (s["id"], k + 1), rect=list(r), floor=f)
            if "headroom" in s:
                q["ceiling"] = f + s["headroom"]
            out.append(q)
        return out

    def build(self):
        op, sp, st = self.op, self.spec, self.style
        specs = []
        for r in sp["rooms"]:
            specs += self.stairs(r) if "steps" in r else [r]
        self.rooms = [Room(op, self, r, st) for r in specs]
        self.by = {r.id: r for r in self.rooms}
        if len(self.by) != len(self.rooms):
            raise PlanError("%s: two rooms share a name" % self.name)
        self.ka, self.kb = op.index(sp["from"]["map"]), op.index(sp["to"]["map"])
        for o in [sp["to"]] + sp.get("opens", []):           # a wall that a rock put up has no number to write down beforehand: `at` says where it is
            if "at" in o:
                o["line"] = self.wall_at(op.index(o["map"]), *map(tuple, o["at"]))
        if "at" in sp["from"]:                               # an exit out in the open: the wall it opens stands somewhere else
            sp["from"]["door"] = self.wall_at(self.ka, *map(tuple, sp["from"]["at"]))
        # the switch, the walls that open, and what each becomes
        sw = op.line_base[self.ka] + sp["from"]["line"]
        door = op.line_base[self.ka] + sp["from"].get("door", sp["from"]["line"])
        ent = op.line_base[self.kb] + sp["to"]["line"]
        self.switch, self.exit_wall, self.entry_wall = sw, door, ent
        self.also = [op.line_base[self.ka] + i for i in sp["from"].get("also", [])]
        for li in [sw] + self.also:                         # an exit pad has a line on each side: all of them work the join now
            if op.maps[self.ka].lines[li - op.line_base[self.ka]][3] not in EXIT_NORMAL | EXIT_SECRET:
                raise PlanError("%s: line %d is no exit" % (self.name, li - op.line_base[self.ka]))
            op.lines[li][3], op.lines[li][4] = sp["from"].get("special", S_OPEN), self.tag("outer")
        if sw != door and op.lines[sw][3] == S_OPEN and op.lines[sw][6] != NONE and not any(t.startswith("SW") for t in op.sides[op.lines[sw][5]][2:4]):
            raise PlanError("%s: the switch must be a wall, or a step or a lintel with a switch on it" % self.name)
        self.beside = [op.line_base[self.ka] + i for i in sp["from"].get("with", [])]
        self.check_beside(door)
        opens = {door: "door", ent: "door", **{li: "door" for li in self.beside}}
        op.lines[ent][3], op.lines[ent][4] = W_OPEN, self.tag(sp["to"].get("opens", "entry"))
        for o in sp.get("opens", []):
            opens[op.line_base[op.index(o["map"])] + o["line"]] = "mouth"
        self.opens = opens
        for t in sp.get("trips", []):
            if t["special"] == 107:
                raise PlanError("%s: a join trip must not shut a door behind the player (107 close-stay soft-locks backtracking); use 106 open-stay" % self.name)
        self.edges(opens)
        self.check_rooms()
        self.check_route()
        for t in sp.get("things", []):
            op.things.append([t["at"][0], t["at"][1], t.get("angle", 0), t["type"], t.get("flags", 7)])
        P = sp["route"]
        n = sum(math.dist(a, b) for a, b in zip(P, P[1:]))
        op.log["joins"].append({"name": self.name, "about": sp.get("about", ""), "length": round(n), "run_seconds": round(n / RUN, 1),
                                "floor_from": op.sectors[op.sides[op.lines[door][5]][5]][0], "floor_to": op.sectors[op.sides[op.lines[ent][5]][5]][0], "tags": self.tags})

    def wall_at(self, k, p, q):
        """the one wall of map k that p and q lie on"""
        op = self.op; found = []
        for i in range(len(op.maps[k].lines)):
            l = op.lines[op.line_base[k] + i]
            if l[6] == NONE and all(along(e, op.verts[l[0]], op.verts[l[1]]) is not None for e in (p, q)):
                found.append(i)
        if len(found) != 1:
            raise PlanError("%s: %d walls of %s run from %s to %s, it takes one" % (self.name, len(found), op.maps[k].name, p, q))
        return found[0]

    def check_beside(self, door):
        """the walls named in `with` lift as one door with the exit wall: they have to be plain walls in one row with it"""
        op = self.op; row = [door] + self.beside
        for li in self.beside:
            l = op.lines[li]
            if l[3] or l[4]:
                raise PlanError("%s: line %d lifts with the exit wall but does something of its own" % (self.name, li - op.line_base[self.ka]))
        seen, todo = {door}, [door]
        while todo:
            ends = set(op.lines[todo.pop()][:2])
            for li in row:
                if li not in seen and ends & set(op.lines[li][:2]):
                    seen.add(li); todo.append(li)
        if len(seen) != len(row) or len({op.sides[op.lines[li][5]][5] for li in row}) != 1:
            raise PlanError("%s: the walls that lift with the exit wall must join up with it, in one room" % self.name)

    def gap(self):
        """how wide a gap the exit wall and the walls in `with` leave when they are up; of a wall that opens in part, that part"""
        op, n = self.op, {}
        for li in [self.exit_wall] + self.beside:
            for v in op.lines[li][:2]: n[v] = n.get(v, 0) + 1
        ends = [op.verts[v] for v, c in n.items() if c == 1]
        return math.dist(*ends) if len(ends) == 2 else 0

    # ---- rooms to lines
    def edges(self, opens):
        op = self.op
        faces, trips = self.spec.get("faces", []), self.spec.get("trips", [])
        trips = [dict(t, **{"from": a, "to": b}) for t in trips for a, b in self.pieces(tuple(t["from"]), tuple(t["to"]))]
        pts = {p for r in self.rooms for p in r.pts} | {tuple(p) for f in faces + trips for p in (f["from"], f["to"])}
        if self.beside:                                     # several walls lift as one, so the edge behind them is cut where they meet
            pts |= {op.verts[v] for li in [self.exit_wall] + self.beside for v in op.lines[li][:2]}
        E = {}
        for r in self.rooms:
            for a, b in zip(r.pts, r.pts[1:] + r.pts[:1]):
                on = sorted((along(p, a, b), p) for p in pts if along(p, a, b) is not None)
                for (_, p), (_, q) in zip(on, on[1:]):
                    if (p, q) in E:
                        raise PlanError("%s: rooms %s and %s overlap at %s" % (self.name, r.id, E[p, q].id, p))
                    E[p, q] = r
        hit, used, done = {li: [] for li in opens}, set(), set()
        cut = {}
        for (p, q), r in E.items():
            if (p, q) in done:
                continue
            li = next((li for li in opens if self.on_wall(li, p, q)), None)
            o = E.get((q, p)) or (self.by[r.inside] if r.inside else None)
            for z, a, b in ((r, p, q), (o, q, p)):          # a stretch of the map's own wall now belongs to the tunnel
                if z is not None and z.through:
                    w = self.own_wall(z, a, b)
                    if w is not None: cut.setdefault(w, {})[a, b] = z
            if li is None and o is None and r.through and self.own_wall(r, p, q) is None:
                o = r.within                                # open to the rest of the corridor
            if li is not None:
                hit[li].append((p, q, r)); continue
            mine = lambda room: next((f for f in faces if room and self.by[f["room"]] is room and along(p, f["from"], f["to"]) is not None and along(q, f["from"], f["to"]) is not None), None)
            fr, fo = mine(r), mine(o); f = fr or fo
            t = next((t for t in trips if along(p, t["from"], t["to"]) is not None and along(q, t["from"], t["to"]) is not None), None)
            used |= {id(z) for z in (fr, fo, t) if z}
            L = math.dist(p, q); d = ((q[0] - p[0]) / L, (q[1] - p[1]) / L)
            if o is None:                                   # a wall
                if t:
                    raise PlanError("%s: a trip line lies on a wall at %s" % (self.name, p))
                w = f.get("texture", r.wall) if f else r.wall
                x = None
                if r.through and not r.gate and not f:      # the corridor's own wall stays as it was
                    M = op.sides[op.lines[self.own_wall(r, p, q)][5]]; l = op.lines[self.own_wall(r, p, q)]
                    s = op.side(r.sector, mid=M[4], x=int(M[0] + along(p, op.verts[l[0]], op.verts[l[1]])), y=M[1])
                    self.my_lines.append(op.line(p, q, l[2], 0, 0, s, NONE)); continue
                if f and "x" in f:                          # a face that says where its picture starts
                    x = f["x"] + min(math.dist(p, e) for e in (tuple(f["from"]), tuple(f["to"])) if (p[0] - e[0]) * d[0] + (p[1] - e[1]) * d[1] >= 0)
                H = op.tex.get(w, (64, 128))[1]; base = (f or {}).get("base", r.base)
                y = (f or {}).get("y", 0 if base is None or r.shuts else (base - r.ceil) % H)
                s = op.side(r.sector, mid=w, x=x or 0, y=y)
                self.my_lines.append(op.line(p, q, IMPASS | (LOWER_UNPEG if r.shuts else 0), (f or {}).get("special", 0), self.tag(f["tag"]) if f and "tag" in f else 0, s, NONE))
                if f and ("x" in f or "y" in f): self.by_hand.add(s)
                if not r.shuts: self.walls.append([p, q, w, s, x])
                continue
            done.add((q, p))
            if (fo and not fr) or (f is None and r.shuts and not o.shuts):
                p, q, r, o, fr, fo = q, p, o, r, fo, fr     # the front of a door or a call line faces the room that uses it
            sp_, tag = (t["special"], self.trip_tag(t)) if t else ((f or {}).get("special", 0), self.tag(f["tag"]) if f and "tag" in f else 0)
            fl = TWOSIDED | (SOUNDBLOCK | NOMON if r.door or o.door else 0) | (IMPASS if (f or {}).get("rail") else 0)
            fl |= HIDDEN if r.through and o.through or isinstance(o, MapRoom) and not o.moves else 0    # the automap shows the corridor as it was
            fl |= (UPPER_UNPEG if (f or {}).get("upper_from_ceiling") else 0) | (LOWER_UNPEG if (f or {}).get("lower_from_ceiling") else 0)
            a = op.side(r.sector, x=self.offset(p, q, r, o) + (fr or {}).get("x", 0), y=(fr or {}).get("y", 0), **self.steps(r, o, fr))
            b = op.side(o.sector, x=self.offset(q, p, o, r) + (fo or {}).get("x", 0), y=(fo or {}).get("y", 0), **self.steps(o, r, fo))
            li = op.line(p, q, fl, sp_, tag, a, b); self.my_lines.append(li)
            self.by_hand |= {i for i, z in ((a, fr), (b, fo)) if z and ("x" in z or "y" in z)}
            if t: self.trip_lines.append((li, t))
        for t in trips:                                     # trip lines in the open floor of one room
            if id(t) in used:
                continue
            p, q = tuple(t["from"]), tuple(t["to"]); c = ((p[0] + q[0]) / 2 + .01, (p[1] + q[1]) / 2 + .01)
            r = min((r for r in self.rooms if in_poly(c, r.pts)), key=lambda r: abs(sum(cross(*a, *b) for a, b in zip(r.pts, r.pts[1:] + r.pts[:1]))), default=None)
            if r is None or not all(any(along(e, a, b) is not None for w in self.rooms if w in (r, self.by.get(r.inside)) or w.inside == r.id for a, b in zip(w.pts, w.pts[1:] + w.pts[:1])) for e in (p, q)):
                raise PlanError("%s: trip line %s to %s must reach from wall to wall of one room" % (self.name, p, q))
            li = op.line(p, q, TWOSIDED, t["special"], self.trip_tag(t), op.side(r.sector), op.side(r.sector))
            self.my_lines.append(li); self.trip_lines.append((li, t)); used.add(id(t))
        for f in faces:
            if id(f) not in used:
                raise PlanError("%s: the face from %s to %s is on no edge of %s" % (self.name, f["from"], f["to"], f["room"]))
        for li, how in opens.items():
            self.open_wall(li, how, hit[li])
        for li, parts in cut.items():
            self.cut_wall(li, list(parts))
        self.wrap()
        if self.spec.get("line_up"):
            self.line_up()

    def own_wall(self, r, p, q):
        """the wall of the corridor that edge p-q of a tunnel room lies on"""
        op, k = self.op, self.op.index(r.through["map"]); m, b = op.maps[k], op.line_base[k]
        for i, l in enumerate(m.lines):
            if l[6] == NONE and m.sector_of(i) == r.through["sector"]:
                a, z = (m.put(m.verts[v]) for v in l[:2]); s, t = along(p, a, z), along(q, a, z)
                if s is not None and t is not None and s < t:
                    return b + i
        return None

    def cut_wall(self, li, parts):
        """take the stretches the tunnel uses out of a wall of the map; what is left stays the map's"""
        op = self.op; old = list(op.lines[li]); a, b = (op.verts[v] for v in old[:2]); M = op.sides[old[5]]
        if old[3] or old[4]:
            raise PlanError("%s: wall %d does something of its own, so it can't be cut" % (self.name, li))
        if any(along(e, a, b) is None for p in parts for e in p):
            raise PlanError("%s: wall %d was already cut there" % (self.name, li))
        at = a; left = []
        for p, q in sorted(parts, key=lambda e: along(e[0], a, b)):
            if at != p: left.append((at, p))
            at = q
        if at != b: left.append((at, b))
        if not left:
            raise PlanError("%s: the tunnel takes the whole of wall %d" % (self.name, li))
        pieces = []
        for n, (p, q) in enumerate(left):
            side = list(M); side[0] = int(M[0] + along(p, a, b)); op.sides.append(side)
            if n == 0:
                op.lines[li][0], op.lines[li][1], op.lines[li][5] = op.vert(p), op.vert(q), len(op.sides) - 1
            else:
                pieces.append(op.line(p, q, old[2], 0, 0, len(op.sides) - 1, NONE))
        self.cuts.append({"line": li, "pieces": pieces})

    def wrap(self):
        """carry each wall picture on from one wall to the next, round corners and from room to room"""
        op, at = self.op, {}
        for w in self.walls:
            at.setdefault((w[0], w[2]), []).append(w)
        ends = {(w[1], w[2]) for w in self.walls}
        first = [w for w in self.walls if w[4] is not None or (w[0], w[2]) not in ends]
        seen = set()
        for w in first + self.walls:                        # what is left after the first pass is a ring: start anywhere
            x = w[4] or 0
            while w and id(w) not in seen:
                seen.add(id(w)); W = op.tex.get(w[2], (64, 0))[0]
                op.sides[w[3]][0] = int(round(x)) % W
                x += math.dist(w[0], w[1])
                nxt = at.get((w[1], w[2]), [])
                w = nxt[0] if len(nxt) == 1 and nxt[0][4] is None else None

    def line_up(self):
        """`line_up` in a join: the picture also runs on over doorways, under them and
        across steps, all of it standing on the room's `base`, and starts from the
        map's own walls where the join meets them"""
        op, rooms = self.op, {r.sector: r for r in self.rooms}
        mine, sides = {v for li in self.my_lines for v in op.lines[li][:2]}, {}
        def add(li, k, tex, z0, z1, fixed):
            l = op.lines[li]; a, b = l[k], l[1 - k]
            sides.setdefault(l[5 + k], [fixed, []])[1].append((a, b, tex, z0, z1, math.dist(op.verts[a], op.verts[b])))
        for li in self.my_lines + [o["line"] for o in self.opened]:
            l = op.lines[li]; todo = []
            for k in (0, 1):
                if l[5 + k] == NONE: continue
                s = op.sides[l[5 + k]]; me = rooms.get(s[5]); S = op.sectors[s[5]]
                if l[6] == NONE:
                    if me and not me.shuts: todo.append((k, me, s[4], "mid", S[0], S[1]))
                    continue
                ot = rooms.get(op.sides[l[6 - k]][5]); O = op.sectors[op.sides[l[6 - k]][5]]
                lead = me if me and not me.through else ot if ot and ot.gate else None
                if lead is None or me and me.shuts: continue
                same = lead.gate["face"] if lead.gate else lead.wall
                if s[2] == same and O[1] < S[1]: todo.append((k, lead, s[2], "up", O[1], S[1]))
                if s[3] == same and O[0] > S[0]: todo.append((k, lead, s[3], "low", S[0], O[0]))
            shut = l[6] != NONE and any(z and z.shuts for z in (rooms.get(op.sides[i][5]) for i in l[5:7]))
            for k, lead, tex, part, z0, z1 in todo:
                if part != "mid" and not shut: l[2] |= UPPER_UNPEG if part == "up" else LOWER_UNPEG
            for k, lead, tex, part, z0, z1 in todo:
                s, H = op.sides[l[5 + k]], op.tex[tex][1]; S = op.sectors[s[5]]
                kept = l[5 + k] in self.by_hand or part == "mid" and lead.through is not None
                add(li, k, tex, z0, z1, kept)
                if not kept:                                # the height the picture hangs from, then the shift that stands it on the base
                    top = S[1] if part == "mid" or l[2] & (UPPER_UNPEG if part == "up" else LOWER_UNPEG) else z0 + H if part == "up" else z1
                    s[1] = ((S[1] if lead.base is None else lead.base) - top) % H
        ours = set(self.my_lines)
        for li, l in enumerate(op.lines):                   # the map's own walls that end where the join begins
            if li not in ours and l[6] == NONE and l[5] not in sides and mine & set(l[:2]):
                S = op.sectors[op.sides[l[5]][5]]; add(li, 0, op.sides[l[5]][4], S[0], S[1], True)
        begin, end = {}, {}
        for i, (_, parts) in sides.items():
            for f in parts: begin.setdefault((f[0], f[2]), []).append((i, f)); end.setdefault((f[1], f[2]), []).append((i, f))
        x = {i: float(op.sides[i][0]) for i, (fixed, _) in sides.items() if fixed}; todo = list(x)
        rest = sorted((i for i in sides if i not in x), key=lambda i: any((f[0], f[2]) in end for f in sides[i][1]))
        while todo or rest:
            if not todo:
                i = rest.pop(0)
                if i in x: continue
                x[i] = 0.0; todo.append(i)
            i = todo.pop(0)
            for f in sides[i][1]:
                meet = lambda g: min(f[4], g[4]) > max(f[3], g[3]) and (g[0], g[1]) != (f[1], f[0])
                for j, to in [(j, x[i] + f[5]) for j, g in begin.get((f[1], f[2]), []) if meet(g)] + [(j, x[i] - g[5]) for j, g in end.get((f[0], f[2]), []) if meet(g)]:
                    if j not in x: x[j] = to; todo.append(j)
        for i, (fixed, parts) in sides.items():
            if not fixed: op.sides[i][0] = int(round(x[i])) % op.tex[parts[0][2]][0]

    def pieces(self, p, q):
        """a trip line, cut at every room edge it passes over"""
        k = 0 if p[1] == q[1] else 1
        if p[1 - k] != q[1 - k]:
            raise PlanError("%s: trip line %s to %s is not straight along one axis" % (self.name, p, q))
        at = {p[k], q[k]}
        for r in self.rooms:
            for a, b in zip(r.pts, r.pts[1:] + r.pts[:1]):
                if a[k] == b[k] and min(p[k], q[k]) < a[k] < max(p[k], q[k]) and min(a[1 - k], b[1 - k]) < p[1 - k] < max(a[1 - k], b[1 - k]):
                    at.add(a[k])
        at = sorted(at); mk = lambda v: (v, p[1]) if k == 0 else (p[0], v)
        return [(mk(u), mk(v)) for u, v in zip(at, at[1:])]

    def on_wall(self, li, p, q):
        a, b = (self.op.verts[v] for v in self.op.lines[li][:2])
        s, t = along(p, a, b), along(q, a, b)
        return s is not None and t is not None and s > t    # a room outside runs the other way

    @staticmethod
    def offset(p, q, me, ot):
        """how far along the door or step the stretch p-q starts, so a cut edge keeps one picture"""
        for r in ((ot, me) if ot.shuts else (me, ot)):
            for a, b in zip(r.pts, r.pts[1:] + r.pts[:1]):
                if along(p, a, b) is not None and along(q, a, b) is not None:
                    return round(min(math.dist(p, e) for e in (a, b) if math.dist(p, e) <= math.dist(q, e)))
        return 0

    def steps(self, me, ot, f):
        """upper and lower textures a viewer in `me` sees against `ot`"""
        up = low = "-"
        shut = ot.floor if ot.shuts else ot.ceil
        if me.ceil > shut and not (me.sky and ot.sky) and not me.shuts:
            up = ot.face if ot.shuts else (ot.head or me.wall)
        if me.lo < ot.hi:
            low = ot.riser
        if f:
            up = f.get("upper", f.get("texture", up)) if up != "-" else "-"
            low = f.get("lower", f.get("texture", low)) if low != "-" else "-"
        return dict(up=up, low=low)

    def open_wall(self, li, how, edges):
        """turn a map's wall, or a stretch of it, into a doorway"""
        op = self.op; old = list(op.lines[li]); a, b = (op.verts[v] for v in old[:2])
        if old[6] != NONE:
            raise PlanError("%s: line %d is not a one-sided wall" % (self.name, li))
        if len(edges) != 1:
            raise PlanError("%s: %d room edges lie on opened wall %d, it needs one" % (self.name, len(edges), li))
        q, p, r = edges[0]                                  # p nearer a
        s, t, L = along(p, a, b), along(q, a, b), math.dist(a, b)
        if p == a: s = 0
        if q == b: t = L                                    # exact on slanted walls too
        part = self.spec["from"].get("part") and not old[3] if li in [self.exit_wall] + self.beside else li == self.entry_wall and self.spec["to"].get("part")
        if how == "door" and (s > 0 or t < L) and not part:
            raise PlanError("%s: a door does not meet its map wall edge for edge" % self.name)
        M = op.sides[old[5]]; ms = op.sectors[M[5]]; tex = M[4]
        def piece(u, v, off):
            side = list(M); side[0] = int(M[0] + off); op.sides.append(side)
            return op.line(u, v, old[2], old[3] if how != "door" else 0, old[4] if how != "door" else 0, len(op.sides) - 1, NONE)
        extra = []
        if t < L: extra.append(piece(q, b, t))
        if s > 0: extra.append(piece(a, p, s * 0))
        side = list(M); side[0] = int(M[0] + s)
        peg = LOWER_UNPEG if old[2] & LOWER_UNPEG and how == "door" else UPPER_UNPEG | (0 if how == "door" else LOWER_UNPEG)
        if how == "door" and self.spec.get("pictures_ride") and peg == UPPER_UNPEG and r.door and ms[0] == r.floor and tex in op.tex:
            peg, H = 0, op.tex[tex][1]                      # looks the same while shut, then goes up with the door
            side[1] = (side[1] + ms[1] - ms[0] - H) % H
        side[2] = tex if (r.door or ms[1] > r.ceil) and not (ms[3] == "F_SKY1" and r.sky) else "-"
        face = self.spec["from" if li == self.exit_wall else "to"].get("face") if li in (self.exit_wall, self.entry_wall) and r.door else None
        if face:                                            # a gate the player can see before it opens; its picture goes up with it
            peg, side[0], side[1], side[2] = 0, 0, 0, face
        side[3] = tex if ms[0] < r.floor else "-"
        side[4] = "-"; op.sides.append(side)
        back = op.side(r.sector, up=r.wall if not r.door and r.ceil > ms[1] and not (ms[3] == "F_SKY1" and r.sky) else "-", low=r.riser if r.floor < ms[0] else "-")
        l = op.lines[li]
        l[0], l[1] = op.vert(p), op.vert(q)
        l[2] = (old[2] & ~(IMPASS | LOWER_UNPEG | UPPER_UNPEG)) | TWOSIDED | peg | (NOMON | SOUNDBLOCK if r.door else 0)
        l[5], l[6] = len(op.sides) - 2, back
        call = next((o for o in self.spec.get("opens", []) if op.line_base[op.index(o["map"])] + o["line"] == li and "special" in o), None) if how == "mouth" else None
        if call:                                            # the foot of a lift: a player in the map's own room calls it from there
            if old[3] or old[4]:
                raise PlanError("%s: line %d does something of its own, so it can't call a lift" % (self.name, li))
            l[3], l[4] = call["special"], self.tag(call["tag"])
            if side[3] != "-" and "face" in call:
                if call["face"] not in op.tex: raise PlanError("texture %s is not in the source WAD" % call["face"])
                side[0], side[1], side[3] = 0, 0, call["face"]
        self.opened.append({"line": li, "pieces": extra})

    def check_rooms(self):
        """lines of one join only ever meet at a shared corner; anything else is two rooms on one spot"""
        V = [(self.op.verts[a], self.op.verts[b]) for a, b in (self.op.lines[li][:2] for li in self.my_lines)]
        for i, (a, b) in enumerate(V):
            for c, d in V[:i]:
                if not {a, b} & {c, d} and seg_gap(a, b, c, d) < 0.01:
                    raise PlanError("%s: two rooms overlap near %s" % (self.name, a))

    # ---- can a player get through?
    def check_route(self):
        """walk the rooms from the exit wall to the entry wall with doors open and lifts moving"""
        op = self.op; node = {}
        for r in self.rooms:
            if not r.gate: node[r.sector] = ({r.lo, r.hi, r.floor}, None if r.door else r.ceil)
        ends = {li: op.sides[op.lines[li][5]][5] for li in self.opens}
        for s in ends.values():
            node[s] = ({op.sectors[s][0]}, op.sectors[s][1])
        own = []
        for o in self.spec.get("opens", []):                # the way leads through a part of the map itself
            k = op.index(o["map"]); own += range(op.line_base[k], op.line_base[k] + len(op.maps[k].lines))
            for i, s in enumerate(op.maps[k].sectors):
                node[op.sector_base[k] + i] = ({op.sectors[op.sector_base[k] + i][0]}, op.sectors[op.sector_base[k] + i][1])
        adj, gap = {}, self.gap()
        for li in self.my_lines + list(self.opens) + own:
            l = op.lines[li]
            if l[6] == NONE or l[2] & IMPASS:
                continue
            a, b = op.sides[l[5]][5], op.sides[l[6]][5]
            wide = gap if li == self.exit_wall or li in self.beside else math.dist(op.verts[l[0]], op.verts[l[1]])
            if a == b or a not in node or b not in node or wide < 33:
                continue
            for u, v in ((a, b), (b, a)):
                for fu in node[u][0]:
                    for fv in node[v][0]:
                        tops = [t for t in (node[u][1], node[v][1]) if t is not None]
                        if fv - fu <= STEP and (not tops or min(tops) - max(fu, fv) >= HEAD):
                            adj.setdefault(u, set()).add(v)
        seen = {ends[self.exit_wall]}; todo = list(seen)
        while todo:
            for v in adj.get(todo.pop(), ()):
                if v not in seen:
                    seen.add(v); todo.append(v)
        if ends[self.entry_wall] not in seen:
            stuck = [r.id for r in self.rooms if r.sector not in seen]
            raise PlanError("%s: a player cannot get from the exit to the entrance; not reached: %s" % (self.name, ", ".join(stuck)))
        # and on to the next map's own start: its walls may leave a strip behind a line that nobody can cross
        k = self.kb; m = op.maps[k]; home = m.start_room; seen, todo, fence = set(), [ends[self.entry_wall] - op.sector_base[k]], []
        while todo:
            r = todo.pop()
            if r in seen: continue
            seen.add(r)
            for i, l in enumerate(m.lines):
                a, b = m.sector_of(i, 0), m.sector_of(i, 1)
                if None in (a, b) or r not in (a, b): continue
                if l[2] & IMPASS: fence.append(i)
                else: todo.append(b if r == a else a)
        if home is not None and home not in seen:
            raise PlanError("%s: line %s keeps the player from %s's start: `unblock` it in the map's `scenery`" % (self.name, ", ".join(map(str, sorted(set(fence)))), m.name))


def in_poly(p, pts):
    c = False
    for a, b in zip(pts, pts[1:] + pts[:1]):
        if (a[1] < p[1]) != (b[1] < p[1]) and a[0] + (b[0] - a[0]) * (p[1] - a[1]) / (b[1] - a[1]) > p[0]:
            c = not c
    return c


def spot(pts):
    """a point inside a room: its middle, or just behind its longest wall when the middle falls outside"""
    x, y = sum(p[0] for p in pts) / len(pts) + .137, sum(p[1] for p in pts) / len(pts) + .211
    if not in_poly((x, y), pts):
        a, b = max(zip(pts, pts[1:] + pts[:1]), key=lambda e: math.dist(*e)); L = math.dist(a, b)
        x, y = (a[0] + b[0]) / 2 + 3 * (b[1] - a[1]) / L, (a[1] + b[1]) / 2 - 3 * (b[0] - a[0]) / L
    return x, y


# ---------------------------------------------------------- checks on geometry
def check_apart(op, joins, margin=4.0):
    """Maps may not touch each other; rooms may not touch a map except at the walls they open."""
    owner = {}
    for k, m in enumerate(op.maps):
        for li in range(op.line_base[k], op.line_base[k] + len(m.lines)):
            owner[li] = m.name
    door = {}
    for j in joins:
        for li in j.my_lines:
            owner[li] = j.name
        for o in j.opened + j.cuts:
            for li in [o["line"]] + o["pieces"]:
                owner[li] = owner.get(o["line"], j.name)
                door.setdefault(li, set()).add(j.name)
    grid = {}
    for li, w in owner.items():
        a, b = (op.verts[v] for v in op.lines[li][:2])
        for x in range((min(a[0], b[0]) - 8) // 128, (max(a[0], b[0]) + 8) // 128 + 1):
            for y in range((min(a[1], b[1]) - 8) // 128, (max(a[1], b[1]) + 8) // 128 + 1):
                grid.setdefault((x, y), []).append(li)
    for cell in grid.values():
        for i, u in enumerate(cell):
            for v in cell[:i]:
                if owner[u] == owner[v] or owner[v] in door.get(u, ()) or owner[u] in door.get(v, ()):
                    continue
                a, b, c, d = (op.verts[x] for li in (u, v) for x in op.lines[li][:2])
                g = seg_gap(a, b, c, d)
                if g < margin and not (g == 0 and {a, b} & {c, d}):
                    raise PlanError("%s and %s come within %.1f units of each other near %s" % (owner[u], owner[v], g, a))
    rows, n = {}, op.sector_base[-1] + len(op.maps[-1].sectors)
    hit = lambda r, x, y: (r.sector(x, y) if r.sector(x, y) is not None else n) < n
    for k, m in enumerate(op.maps):
        dug = {j.name for j in joins if any(r.through and r.through["map"].upper() == m.name for r in j.rooms)}    # where a tunnel runs through its walls, the walls of the tunnel close it
        rows[m.name] = Rows(op, [li for li, w in owner.items() if w == m.name or w in dug])
    for name, r in rows.items():
        for j in joins:
            for q in j.rooms:
                x, y = spot(q.pts)
                if q.through and q.through["map"].upper() == name:
                    continue                                # that is the idea; check_tunnels looks at these
                if hit(r, x, y):
                    raise PlanError("%s: room %s sits inside %s" % (j.name, q.id, name))
        for k, m in enumerate(op.maps):
            if m.name != name:
                for v in {v for l in m.lines for v in l[:2]}:
                    x, y = m.put(m.verts[v])
                    if hit(r, x + .137, y + .211):
                        raise PlanError("%s overlaps %s at %s" % (m.name, name, (x, y)))


def check_tunnels(op, joins):
    """A tunnel room takes a clear stretch of one corridor: nothing of the map stands in it."""
    for j in joins:
        for r in j.rooms:
            if not r.through:
                continue
            k = op.index(r.through["map"]); m = op.maps[k]; b = op.line_base[k]
            x0, y0, x1, y1 = (min(p[0] for p in r.pts), min(p[1] for p in r.pts), max(p[0] for p in r.pts), max(p[1] for p in r.pts))
            for i in range(b, b + len(m.lines)):
                for v in op.lines[i][:2]:
                    if in_poly(op.verts[v], r.pts) and x0 < op.verts[v][0] < x1 and y0 < op.verts[v][1] < y1:
                        raise PlanError("%s: line %d of %s stands in tunnel room %s" % (j.name, i - b, m.name, r.id))
            if r.gate:
                for t in op.things:
                    if x0 - 20 < t[0] < x1 + 20 and y0 - 20 < t[1] < y1 + 20:
                        raise PlanError("%s: the thing %d at %s stands in the gate %s" % (j.name, t[3], t[:2], r.id))
            if len({p for p in zip(r.pts, r.pts[1:] + r.pts[:1]) if j.own_wall(r, *p) is None}) > 2:
                raise PlanError("%s: tunnel room %s does not reach from wall to wall" % (j.name, r.id))


# ------------------------------------------------------------------ the tree
class Tree:
    """Binary space partition over every wall face.

    A face is kept as floats until the end so that cutting it twice does not
    add up rounding. A leaf is a set of faces that all look at each other: every
    face lies on the front side of every other one.
    """
    EPS = 0.02

    def __init__(self, op):
        self.op, self.segs, self.ss, self.nodes = op, [], [], []
        self.geo = []
        for a, b, *_ in op.lines:
            (x, y), (u, v) = op.verts[a], op.verts[b]
            L = math.hypot(u - x, v - y); self.geo.append((x, y, (u - x) / L, (v - y) / L, u - x, v - y))
        self.cuts = self.mixed = 0

    def run(self):
        op, faces = self.op, []
        for i, l in enumerate(op.lines):
            a, b = op.verts[l[0]], op.verts[l[1]]
            if l[5] != NONE: faces.append((*a, *b, i, 0, op.sides[l[5]][5]))
            if l[6] != NONE: faces.append((*b, *a, i, 1, op.sides[l[6]][5]))
        sys.setrecursionlimit(20000)
        root, _ = self.grow([tuple(map(float, f[:4])) + f[4:] for f in faces])
        if root & 0x8000:                                   # one convex room: still needs a node
            raise PlanError("the whole map is one convex room")
        return self

    def sort(self, faces, g, count=False):
        """front, back and how many faces are cut by line g"""
        x, y, dx, dy = g[:4]; E = self.EPS
        R, L, cut = [], [], 0
        for f in faces:
            a = dx * (f[1] - y) - dy * (f[0] - x); b = dx * (f[3] - y) - dy * (f[2] - x)
            if a <= E and b <= E:
                if a >= -E and b >= -E and (f[2] - f[0]) * dx + (f[3] - f[1]) * dy < 0:
                    L.append(f)
                else:
                    R.append(f)
            elif a >= -E and b >= -E:
                L.append(f)
            else:
                cut += 1
                if count:
                    continue
                t = a / (a - b); m = (f[0] + (f[2] - f[0]) * t, f[1] + (f[3] - f[1]) * t)
                p, q = (f[0], f[1], *m, *f[4:]), (*m, f[2], f[3], *f[4:])
                (R if a < 0 else L).append(p); (R if b < 0 else L).append(q)
        return R, L, cut

    def grow(self, faces):
        lines, seen = [], set()
        for f in faces:
            g = self.geo[f[4]]
            s = 1 if (g[2], g[3]) > (0, 0) else -1
            key = (round(g[2] * s, 5), round(g[3] * s, 5), round((g[0] * g[3] - g[1] * g[2]) * s, 2))
            if key not in seen:
                seen.add(key); lines.append(f[4])
        n = len(faces)
        # look at every line of a small set, and an even sample of a large one
        k = max(1, len(lines) * n // 60000)
        best = None
        for start in range(0, k):
            for li in lines[start::k]:
                g = self.geo[li]
                R, L, cut = self.sort(faces, g, True)
                r, l = len(R) + cut, len(L) + cut
                if not l or not r:
                    continue
                cost = cut * 12 + abs(r - l) * (1 if n < 400 else 0.35) + (0 if 0 in g[4:] else 3 + 2 * cut)
                if best is None or cost < best[0]:
                    best = (cost, li)
            if best:
                break
        if best is None:
            return self.leaf(faces)
        li = best[1]
        R, L, cut = self.sort(faces, self.geo[li]); self.cuts += cut
        r, l = self.grow(R), self.grow(L)
        if r is None or l is None:                          # a sliver that rounds away to nothing
            return l or r
        g = self.geo[li]; dx, dy = g[4], g[5]
        self.nodes.append([g[0], g[1], dx, dy] + list(r[1]) + list(l[1]) + [r[0], l[0]])
        a, b = r[1], l[1]
        return len(self.nodes) - 1, (max(a[0], b[0]), min(a[1], b[1]), min(a[2], b[2]), max(a[3], b[3]))

    def leaf(self, faces):
        op, out = self.op, []
        if len({f[6] for f in faces}) > 1:                  # a stray line of another room: the leaf belongs to the room with the most wall in it
            self.mixed += 1; wall = {}
            for f in faces: wall[f[6]] = wall.get(f[6], 0) + math.dist(f[:2], f[2:4])
            faces = sorted(faces, key=lambda f: f[6] != max(wall, key=wall.get))
        for f in faces:
            va, vb = op.vert(f[:2]), op.vert(f[2:4])
            if va == vb:
                continue
            a, b = op.verts[va], op.verts[vb]; s = op.verts[op.lines[f[4]][f[5]]]
            out.append([va, vb, bam(b[0] - a[0], b[1] - a[1]), f[4], f[5], int(round(math.dist(s, a)))])
        if not out:
            return None
        self.ss.append((len(out), len(self.segs))); self.segs += out
        P = [op.verts[v] for s in out for v in s[:2]]; xs, ys = [p[0] for p in P], [p[1] for p in P]
        return 0x8000 | (len(self.ss) - 1), (max(ys), min(ys), min(xs), max(xs))


# ----------------------------------------------------------- BLOCKMAP, REJECT
def blockmap(op):
    used = [op.verts[v] for l in op.lines for v in l[:2]]
    x0, y0 = min(p[0] for p in used) - 8, min(p[1] for p in used) - 8
    W = (max(p[0] for p in used) - x0) // 128 + 1; H = (max(p[1] for p in used) - y0) // 128 + 1
    cells = [[] for _ in range(W * H)]
    for i, l in enumerate(op.lines):
        a, b = op.verts[l[0]], op.verts[l[1]]
        c0, c1 = sorted(((a[0] - x0) // 128, (b[0] - x0) // 128)); r0, r1 = sorted(((a[1] - y0) // 128, (b[1] - y0) // 128))
        for r in range(r0, r1 + 1):
            for c in range(c0, c1 + 1):
                if c0 == c1 or r0 == r1 or touches(a, b, x0 + 128 * c, y0 + 128 * r):
                    cells[r * W + c].append(i)
    words, at, offs = [], {}, []
    plain = 4 + W * H
    for c in cells:
        plain += len(c) + 2
        k = tuple(c)
        if k not in at:
            at[k] = 4 + W * H + len(words); words += [0] + c + [NONE]
        offs.append(at[k])
    total = 4 + W * H + len(words)
    if max(offs) > 65535:
        raise PlanError("BLOCKMAP needs %d words; offsets reach 65535" % total)
    op.log["blockmap"] = {"columns": W, "rows": H, "words": total, "words_without_sharing": plain, "limit": 65536}
    return struct.pack("<hhHH", x0, y0, W, H) + struct.pack("<%dH" % (len(offs) + len(words)), *offs, *words)


def touches(a, b, x, y):
    """does segment a-b meet the closed 128 box at x, y?"""
    t0, t1 = 0.0, 1.0
    for k, lo in ((0, x), (1, y)):
        d = b[k] - a[k]
        if d == 0:
            continue
        u, v = sorted(((lo - a[k]) / d, (lo + 128 - a[k]) / d))
        t0, t1 = max(t0, u), min(t1, v)
    return t1 >= t0


def reject(op, joins):
    n = len(op.sectors); bits = bytearray(b"\xff" * ((n * n + 7) // 8))

    def clear(i, j):
        for a, b in ((i, j), (j, i)):
            k = a * n + b; bits[k >> 3] &= ~(1 << (k & 7)) & 0xFF
    for k, m in enumerate(op.maps):
        s = len(m.sectors); base = op.sector_base[k]; R = m.reject
        for i in range(s):
            for j in range(s):
                q = i * s + j
                if q >> 3 >= len(R) or not (R[q >> 3] >> (q & 7)) & 1:
                    a = (base + i) * n + base + j; bits[a >> 3] &= ~(1 << (a & 7)) & 0xFF
    for c in joins:
        for i in c.rooms:
            for j in c.rooms:
                clear(i.sector, j.sector)
            if i.through:                                   # it sees, and is seen, as the corridor it was cut from
                k = op.index(i.through["map"]); m, h = op.maps[k], i.through["sector"]; s = len(m.sectors)
                for q in range(s):
                    z = h * s + q
                    if z >> 3 >= len(m.reject) or not (m.reject[z >> 3] >> (z & 7)) & 1:
                        clear(i.sector, op.sector_base[k] + q)
        # A monster chasing the player may see into the part it can reach, up to
        # the inner door. Nobody in the next map sees out: it sleeps until entered.
        for r in c.rooms:
            if r.door == "inner":
                break
            for j in range(len(op.maps[c.ka].sectors)):
                clear(r.sector, op.sector_base[c.ka] + j)
    if n * n % 8:
        bits[-1] &= (1 << n * n % 8) - 1
    return bytes(bits)


# --------------------------------------------------------------------- output
def build(plan, wad):
    op = Operation(plan, wad)
    op.merge()
    exits = list_exits(op)
    joins = [Join(op, i, j) for i, j in enumerate(plan["joins"])]
    for j in joins:
        j.build()
    check_tunnels(op, joins)
    check_apart(op, joins)
    t = Tree(op).run()
    lim = {"vertexes": (len(op.verts), 65535), "linedefs": (len(op.lines), 65534), "sidedefs": (len(op.sides), 65534),
           "sectors": (len(op.sectors), 65535), "segs": (len(t.segs), 65535), "subsectors": (len(t.ss), 32767), "nodes": (len(t.nodes), 32767)}
    for k, (n, m) in lim.items():
        if n > m:
            raise PlanError("%s: %d is over the limit of %d" % (k, n, m))
    op.log["counts"] = {k: n for k, (n, _) in lim.items()}
    op.log["counts"]["things"] = len(op.things)
    op.log["tree"] = {"walls_cut": t.cuts, "leaves_with_two_rooms": t.mixed}
    xs, ys = [v[0] for v in op.verts], [v[1] for v in op.verts]
    op.log["extent"] = [min(xs), min(ys), max(xs), max(ys)]
    pk = lambda f, rows: b"".join(struct.pack(f, *r) for r in rows); own = {k.upper(): v.upper() for k, v in plan.get("own_pictures", {}).items()}; pic = lambda t: pad8(own.get(t, t))
    L = [("THINGS", pk("<hhHHH", op.things)), ("LINEDEFS", pk("<HHHHHHH", op.lines)),
         ("SIDEDEFS", b"".join(struct.pack("<hh8s8s8sH", s[0], s[1], pic(s[2]), pic(s[3]), pic(s[4]), s[5]) for s in op.sides)),
         ("VERTEXES", pk("<hh", op.verts)), ("SEGS", pk("<HHHHHH", t.segs)), ("SSECTORS", pk("<HH", t.ss)),
         ("NODES", pk("<hhhhhhhhhhhhHH", t.nodes)),
         ("SECTORS", b"".join(struct.pack("<hh8s8shHH", s[0], s[1], pad8(s[2]), pad8(s[3]), s[4], s[5], s[6]) for s in op.sectors)),
         ("REJECT", reject(op, joins)), ("BLOCKMAP", blockmap(op))]
    info = describe(op, joins, exits)
    lumps = [(plan["output_map"], b"")] + L
    if own:
        lumps += own_pictures(wad, own); info["own_pictures"] = own
    if plan.get("umapinfo"):                                # only the last UMAPINFO in a pack counts: carry on what the source says about maps that stay single
        lumps.append(("UMAPINFO", "\n".join(plan["umapinfo"] + map_info(wad, plan.get("umapinfo_keep", []))).encode("latin1") + b"\n"))
    lumps.append((plan.get("info_lump", "OPSEAMS"), json.dumps(info, indent=1).encode("ascii")))
    op.log["info"] = info
    return lumps, op, joins, t


def texture_lists(wad):
    """what each source file says a wall picture is: size and patches by name; and its TEXTURE1 and PNAMES as they are"""
    out = []
    for i, (name, _, size) in enumerate(wad.dir):
        if name not in ("TEXTURE1", "TEXTURE2", "PNAMES") or not size: continue
        if not out or out[-1]["file"] is not wad.of[i]: out.append({"file": wad.of[i]})
        out[-1][name] = wad.raw(i)
    patches = []
    for f in out:                                           # a file without PNAMES means the ones before it
        if "PNAMES" in f: patches = [nm(f["PNAMES"][4 + 8 * k:12 + 8 * k]) for k in range(struct.unpack_from("<i", f["PNAMES"])[0])]
        f["patches"], f["is"] = patches, {}
        for d in (f[t] for t in ("TEXTURE1", "TEXTURE2") if t in f):
            for k in range(struct.unpack_from("<i", d)[0]):
                q, = struct.unpack_from("<i", d, 4 + 4 * k); n, = struct.unpack_from("<h", d, q + 20)
                f["is"].setdefault(nm(d[q:q + 8]), (*struct.unpack_from("<hh", d, q + 12), tuple((x, y, patches[z]) for x, y, z in (struct.unpack_from("<hhh", d, q + 22 + 10 * j) for j in range(n)))))
    return out


def own_pictures(wad, own):
    """TEXTURE1 and PNAMES of the map's own WAD: the last source's, with the later look of these pictures under a new
    name and their earlier look back under the old one"""
    lists = [f for f in texture_lists(wad) if f["is"]]; last = next((f for f in reversed(lists) if "TEXTURE1" in f), None); looks = {}
    for old, new in own.items():
        now = last and last["is"].get(old); was = next((f["is"][old] for f in reversed(lists) if now and f["is"].get(old, now) != now), None)
        if not was: raise PlanError("own_pictures: no two sources differ on %s" % old)
        if any(new in f["is"] for f in lists) or len(new) > 8 or new in looks: raise PlanError("own_pictures: %s is no free name for a picture" % new)
        looks[old], looks[new] = was, now
    patches = list(last["patches"]); entries = []
    for name, (w, h, parts) in {**{n: v for n, v in last["is"].items()}, **looks}.items():
        for _, _, z in parts:
            if z not in patches: patches.append(z)
        entries.append(pad8(name) + struct.pack("<ihhih", 0, w, h, 0, len(parts)) + b"".join(struct.pack("<hhhhh", x, y, patches.index(z), 1, 0) for x, y, z in parts))
    at = 4 + 4 * len(entries); where = []
    for e in entries: where.append(at); at += len(e)
    return [("PNAMES", struct.pack("<i", len(patches)) + b"".join(map(pad8, patches))), ("TEXTURE1", struct.pack("<%di" % (len(where) + 1), len(where), *where) + b"".join(entries))]


def map_info(wad, names):
    """the blocks of the sources' own UMAPINFO that describe these maps, word for word; the last source that names a map counts"""
    found = {}
    for i, (name, _, _) in enumerate(wad.dir):
        if name == "UMAPINFO": found.update(info_blocks(wad.raw(i).decode("latin1")))
    for n in names:
        if n.upper() not in found:
            raise PlanError("the UMAPINFO of the source says nothing about %s" % n)
    return [found[n.upper()] for n in names]


def info_blocks(text):
    """the `map` blocks of one UMAPINFO by name"""
    found = {}
    token = re.compile(r'"(?:\\.|[^"\\])*"|//[^\n]*|/\*.*?\*/|[{}]|[^\s{}"/]+|/', re.S); start = name = None; depth = 0
    for t in token.finditer(text):
        w = t.group()
        if w.startswith(("//", "/*")): continue
        if depth == 0 and w.lower() == "map": start, name = t.start(), None
        elif depth == 0 and start is not None and name is None: name = w.upper()
        elif w == "{": depth += 1
        elif w == "}":
            depth -= 1
            if depth == 0 and name: found[name] = text[start:t.end()].replace("\r", ""); start = name = None
    return found


def list_exits(op):
    """Exits of joined maps become doors; every other exit has to be in the plan."""
    joined = {(j["from"]["map"].upper(), i) for j in op.plan["joins"] for i in [j["from"]["line"]] + j["from"].get("also", [])}
    out = []
    for k, m in enumerate(op.maps):
        for i, l in enumerate(m.lines):
            if l[3] in EXIT_NORMAL | EXIT_SECRET and (m.name, i) not in joined:
                out.append({"map": m.name, "line": i, "merged_line": i + op.line_base[k], "kind": "secret" if l[3] in EXIT_SECRET else "normal"})
    keep = {(e["map"].upper(), e["line"]) for e in op.plan.get("exits_kept", [])}
    odd = [e for e in out if (e["map"], e["line"]) not in keep]
    if odd:
        raise PlanError("these exits would still end the level and the plan does not list them: %s" % odd)
    return out


def describe(op, joins, exits):
    """What an engine host needs: which lines and sectors belong to which map."""
    maps = []
    for k, m in enumerate(op.maps):
        maps.append({"map": m.name, "turn": 90 * op.turn[k], "raise": op.plan["maps"][k].get("raise", 0), "offset": list(op.off[k]), "box": list(op.box[k]), "tag_base": op.plan["maps"][k]["tag_base"], **({"tag_width": op.plan["maps"][k]["tag_width"]} if "tag_width" in op.plan["maps"][k] else {}),
                     "lines": [op.line_base[k], op.line_base[k] + len(m.lines)], "sectors": [op.sector_base[k], op.sector_base[k] + len(m.sectors)], "start": m.start,
                     "fixed_lines": [f["line"] for f in op.plan["maps"][k].get("fixes", [])], "moved_corners": (op.plan["maps"][k].get("scenery") or {}).get("move", [])})
        given = {str(f["line"]): f["tag"] + op.plan["maps"][k]["tag_base"] for f in op.plan["maps"][k].get("fixes", []) if "tag" in f}
        if given:                                           # lines the plan gives another number of their own map
            maps[-1]["fixed_tags"] = given
        if getattr(m, "unplaced", None):
            maps[-1]["unplaced_things"] = m.unplaced
        if m.islands:                                       # rooms that went somewhere else than their map
            maps[-1]["islands"] = m.islands
        sc = op.plan["maps"][k].get("scenery") or {}
        if m.moved_things:
            maps[-1]["moved_things"] = {str(i): p for i, p in m.moved_things.items()}
        if m.rocks:                                         # its far ground was cut closer: which walls are new, and which lines were cut
            b = op.line_base[k]
            maps[-1]["rocks"] = [dict(r, lines=[b + r["lines"][0], b + r["lines"][1]]) for r in m.rocks]
            maps[-1]["rock_pieces"] = {str(b + i): [b + z for z in v] for i, v in m.rock_pieces.items()}; maps[-1]["cleared_things"] = m.cleared
            if m.buried: maps[-1]["buried_lines"] = [b + i for i in m.buried]
        if m.changed_rooms or m.unblocked or sc.get("run_on"):
            maps[-1]["scenery"] = {"floors": {str(i): f for i, f in m.changed_rooms.items()}, "unblocked": m.unblocked, "run_on": sc.get("run_on", [])}
    J = []
    for j in joins:
        J.append({"name": j.name, "about": j.spec.get("about", ""), "from": op.maps[j.ka].name, "to": op.maps[j.kb].name,
                  "switch_line": j.switch, "exit_line": j.exit_wall, "entry_line": j.entry_wall, "opened": j.opened,
                  "sectors": [j.rooms[0].sector, j.rooms[-1].sector + 1], "rooms": {r.id: r.sector for r in j.rooms}, "tags": j.tags,
                  "trips": [{"line": li, "special": t["special"], "tag": j.trip_tag(t), "does": t.get("does", ""), **({"in": t["in"].upper()} if "in" in t else {})} for li, t in j.trip_lines], "route": j.spec["route"]})
        if j.also:
            J[-1]["also_switch_lines"] = j.also
        if j.cuts:                                          # walls a tunnel runs through, and the walls that open with the map's own numbers
            J[-1]["cuts"] = j.cuts
            J[-1]["gates"] = [{"sector": r.sector, "map": op.maps[op.index(r.through["map"])].name, "tag": op.sectors[r.sector][6]} for r in j.rooms if r.gate]
    X, at = [], {m["map"]: m for m in maps}
    for x in op.plan.get("crossings", []):
        x = json.loads(json.dumps(x)); f, t = x["from"], x["to"]
        if f["map"] in at:
            f["merged_line"] = at[f["map"]]["lines"][0] + f["line"]
        if t["map"] in at:
            t["land"] = at[t["map"]]["start"]
        X.append(x)
    return {"format": 2, "map": op.plan["output_map"], "maps": maps, "joins": J, "exits": exits, "crossings": X}


def write_wad(path, lumps):
    body, d, pos = [], [], 12
    for name, data in lumps:
        d.append(struct.pack("<ii8s", pos if data else 0, len(data), pad8(name))); body.append(data); pos += len(data)
    with open(path, "wb") as f:
        f.write(struct.pack("<4sii", b"PWAD", len(lumps), pos)); f.write(b"".join(body)); f.write(b"".join(d))


def main(a):
    if len(a) < 3:
        print(__doc__); return 2
    with open(a[0], encoding="utf-8") as f:
        plan = json.load(f)
    source = []
    for path in [a[1]] + [a[i + 1] for i, x in enumerate(a[:-1]) if x == "--over"]:
        with open(path, "rb") as f:
            source.append(f.read())
    try:
        lumps, op, joins, t = build(plan, Wad(*source))
    except PlanError as e:
        print("plan refused:", e); return 1
    write_wad(a[2], lumps)
    if "--report" in a:
        with open(a[a.index("--report") + 1], "w", encoding="utf-8") as f:
            json.dump(op.log, f, indent=1)
    c = op.log["counts"]
    print("wrote %s: %d lines, %d sectors, %d segs, %d nodes, blockmap %d of 65536 words" % (
        a[2], c["linedefs"], c["sectors"], c["segs"], c["nodes"], op.log["blockmap"]["words"]))
    print("  tree: %d walls cut, %d leaves with two rooms" % (t.cuts, t.mixed))
    for j in op.log["joins"]:
        print("  %-10s %5d units, %.1f s at a run, floor %d to %d: %s" % (j["name"], j["length"], j["run_seconds"], j["floor_from"], j["floor_to"], j["about"]))
    for n, f in op.log["faults"].items():
        bad = [x for x in f if not x.get("harmless")]
        print("  %s: %d faulty lines, %d harmless leftovers" % (n, len(bad), len(f) - len(bad)))
        for x in bad: print("     ", x)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
