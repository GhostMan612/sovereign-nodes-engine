#!/usr/bin/env python3
"""mapcam: stand inside a merged map, look at it, point at a surface, change it, see it at once.

    python3 -I mapcam.py PLAN.json SOURCE.wad [--over MORE.wad ...] "command" "command" ...

The plan is the map: every change goes into the plan and the map is rebuilt from it (about a second),
so what the camera shows is always what build_operation.py will make. Original work, written from the
documented lump formats and texture rules; no other Doom engine, editor or node builder was read.

  at X Y ANGLE [Z]      stand there (eye 41 above the floor unless Z is given)
  go N | side N | turn DEG | up N | tilt N
  shot FILE [ids] [bright] [old] [size=WxH]   take a picture; ids numbers every surface; old hangs wall
                        pictures the way the app did before round 52 of the repo
  what PX PY            what is under that pixel of the last picture
  list                  every surface in the last picture, with its number, texture and offsets
  set N key=value ...   change surface N: texture x y (walls), flat light floor ceiling (floors, ceilings)
  room ID key=value     change a room of the join in front of the camera
  json PATH VALUE       change any value in the plan, for example joins.0.style '"x"'
  check [JOIN] [old]    list walls of the joins whose pictures break at a corner or between rooms, or are
                        missing; old adds the ones that hang differently in the app before round 52
  snap [X Y]            grid-snap the camera point (or X Y), eyes_editor grid 8
  place TYPE [join=NAME] [at=X,Y] [angle=A] [flags=F]
                        place a thing live at the snapped camera point in the nearest join;
                        duplicate/overlap refused, ops-logged, scene rebuilt at once
  joins | things [JOIN] | ops     join thing counts / a join's things / the live ops log
  walkhere [NAME]       exact test-player shots/walk/view commands from the camera point
  undo | redo | save [FILE]   undo restores plan and ops log together; redo reapplies a live op
"""
import copy, importlib.util, json, math, os, struct, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
if not os.path.isfile(os.environ.get("MAPCAM_BUILDER", "")):
    sys.exit("mapcam: MAPCAM_BUILDER has to name scripts/build_operation.py of the engine's repo. test-player.sh view sets it")
_s = importlib.util.spec_from_file_location("build_operation", os.environ["MAPCAM_BUILDER"])
B = importlib.util.module_from_spec(_s); _s.loader.exec_module(B)
MID, UP, LOW = 0, 1, 2
PLAIN = {"DOORTRAK", "DOORSTOP", "SHAWN2", "BROWNHUG"}       # no pattern an eye can follow up and down
REPEAT = {"STARTAN1": 32, "STARTAN2": 32, "STARTAN3": 32}   # panels this wide
GREEN, AMBER, BG = (70, 235, 120), (255, 176, 32), (4, 10, 6)


def font(z):
    for name in ("DejaVuSansMono-Bold.ttf", "Menlo.ttc", "consolab.ttf"):
        try: return ImageFont.truetype(name, z)
        except OSError: pass
    return ImageFont.load_default(z)


class Pictures:
    """wall textures and flats of a WAD as palette indices"""
    def __init__(self, wad):
        self.w = wad; L = {}
        for i, (n, _, s) in enumerate(wad.dir):
            if s: L[n] = i
        self.L = L
        self.pal = np.frombuffer(wad.raw(L["PLAYPAL"])[:768], np.uint8).reshape(256, 3)
        self.cmap = np.frombuffer(wad.raw(L["COLORMAP"]), np.uint8)[:32 * 256].reshape(32, 256)
        pn = wad.raw(L["PNAMES"]); n, = struct.unpack_from("<i", pn, 0)
        self.pn = [B.nm(pn[4 + 8 * k:12 + 8 * k]) for k in range(n)]
        self.defs, self.cache = {}, {}
        for t in ("TEXTURE1", "TEXTURE2"):
            if t not in L: continue
            d = wad.raw(L[t])
            for k in range(struct.unpack_from("<i", d, 0)[0]):
                q, = struct.unpack_from("<i", d, 4 + 4 * k); W, H = struct.unpack_from("<hh", d, q + 12); c, = struct.unpack_from("<h", d, q + 20)
                self.defs.setdefault(B.nm(d[q:q + 8]), (W, H, [struct.unpack_from("<hhh", d, q + 22 + 10 * j) for j in range(c)]))
        self.flat_at, on = {}, False
        for i, (n, _, s) in enumerate(wad.dir):
            if n in ("F_START", "FF_START"): on = True
            elif n in ("F_END", "FF_END"): on = False
            elif on and s >= 4096: self.flat_at[n] = i

    def patch(self, name):
        d = self.w.raw(self.L[name]); W, H, ox, oy = struct.unpack_from("<hhhh", d, 0); out = np.full((H, W), -1, np.int16)
        for x in range(W):
            p, = struct.unpack_from("<i", d, 8 + 4 * x)
            while d[p] != 255:
                t, n = d[p], d[p + 1]; out[t:t + n, x] = np.frombuffer(d, np.uint8, n, p + 3)[:H - t]; p += n + 4
        return out

    def wall(self, name):
        if name not in self.cache:
            W, H, P = self.defs[name]; a = np.full((H, W), -1, np.int16)
            for ox, oy, k in P:
                g = self.patch(self.pn[k]); h, w = g.shape
                y0, x0, y1, x1 = max(oy, 0), max(ox, 0), min(oy + h, H), min(ox + w, W)
                if y1 > y0 and x1 > x0:
                    s = g[y0 - oy:y1 - oy, x0 - ox:x1 - ox]; d = a[y0:y1, x0:x1]; d[s >= 0] = s[s >= 0]
            self.cache[name] = a
        return self.cache[name]

    def flat(self, name):
        k = "flat:" + name
        if k not in self.cache:
            self.cache[k] = np.frombuffer(self.w.raw(self.flat_at[name])[:4096], np.uint8).reshape(64, 64).astype(np.int16)
        return self.cache[k]


def v_top(rule, part, line, fs, bs, H):
    """texture row at height z is v_top - z (plus the side's own y offset)"""
    fl = line[2]
    if rule == "documented":                                   # the documented rule
        if part == MID: return fs[0] + H if fl & B.LOWER_UNPEG else fs[1]
        if part == UP:  return fs[1] if fl & B.UPPER_UNPEG else bs[1] + H
        return fs[1] if fl & B.LOWER_UNPEG else bs[0]
    if part == MID: return fs[1] + (fs[1] - fs[0] - H if fl & B.LOWER_UNPEG else 0)     # as drawn by the engine at de7288f
    if part == UP:  return fs[1] + (fs[1] - bs[1] - H if fl & B.UPPER_UNPEG else 0)
    return bs[0] + (0 if fl & B.LOWER_UNPEG else bs[0] - fs[0] - H)


class Scene:
    def __init__(self, op, joins, pics):
        self.op, self.joins, self.p = op, joins, pics
        V = np.array(op.verts, float); L = np.array([l[:2] for l in op.lines])
        self.a, self.b = V[L[:, 0]], V[L[:, 1]]
        self.rows = B.Rows(op, range(len(op.lines)))

    def render(self, cam, W=960, H=540, rule="documented", bright=False, open_doors=True):
        op = self.op; x, y, ang, z, tilt = cam; f = 160.0 * H / 200; hor = H / 2.0 + tilt
        S = [list(s) for s in op.sectors]
        if open_doors:
            for j in self.joins:
                for r in j.rooms:
                    if r.door:
                        near = [S[op.sides[k][5]][1] for li in range(len(op.lines)) if op.lines[li][6] != B.NONE for k, o in ((op.lines[li][5], op.lines[li][6]), (op.lines[li][6], op.lines[li][5])) if op.sides[o][5] == r.sector]
                        S[r.sector][1] = min(near) - 4 if near else S[r.sector][1]
        t = math.radians(ang); fw = np.array([math.cos(t), math.sin(t)]); rt = np.array([math.sin(t), -math.cos(t)])
        k = (np.arange(W) + .5 - W / 2) / f; D = fw[None] + rt[None] * k[:, None]          # W x 2
        P = np.array([x, y]); a = self.a - P; d = self.b - self.a
        den = D[:, 0:1] * d[None, :, 1] - D[:, 1:2] * d[None, :, 0]
        with np.errstate(divide="ignore", invalid="ignore"):
            T = (a[None, :, 0] * d[None, :, 1] - a[None, :, 1] * d[None, :, 0]) / den
            s = (a[None, :, 0] * D[:, 1:2] - a[None, :, 1] * D[:, 0:1]) / den
        ok = (np.abs(den) > 1e-9) & (T > 0.3) & (s >= 0) & (s <= 1)
        front = (d[:, 0] * -a[:, 1] - d[:, 1] * -a[:, 0]) < 0                             # camera on the right of the line
        ID = np.full((H, W), -1, np.int64); U = np.zeros((H, W)); VV = np.zeros((H, W)); Z = np.full((H, W), np.nan); DEP = np.full((H, W), 1e9); LT = np.zeros((H, W), np.int16)
        names = {}
        yy = np.arange(H) + .5; length = np.hypot(d[:, 0], d[:, 1])
        for c in range(W):
            top, bot = 0, H
            hits = np.nonzero(ok[c])[0]; hits = hits[np.argsort(T[c, hits])]
            for li in hits:
                l = op.lines[li]; k0 = 0 if front[li] else 1
                me = l[5 + k0]
                if me == B.NONE: continue
                side = op.sides[me]; fs = S[side[5]]; o = l[6 - k0]
                bs = None if o == B.NONE else S[op.sides[o][5]]
                dep = T[c, li]; sc = f / dep; Y = lambda h: hor - (h - z) * sc
                rnd = lambda v: int(min(max(math.ceil(v - .5), -1), H + 1))
                cy, fy = rnd(Y(fs[1])), rnd(Y(fs[0]))
                e = min(cy, bot)
                if e > top: ID[top:e, c] = (1 << 30) + side[5] * 2 + 1; Z[top:e, c] = fs[1]; LT[top:e, c] = fs[4]; top = e
                e = max(fy, top)
                if e < bot: ID[e:bot, c] = (1 << 30) + side[5] * 2; Z[e:bot, c] = fs[0]; LT[e:bot, c] = fs[4]; bot = e
                u = (s[c, li] if k0 == 0 else 1 - s[c, li]) * length[li] + side[0]
                def span(y0, y1, part, tex):
                    nonlocal names
                    y0, y1 = max(y0, top), min(y1, bot)
                    if y1 <= y0: return
                    i = me * 4 + part; names[i] = tex
                    ID[y0:y1, c] = i; U[y0:y1, c] = u; DEP[y0:y1, c] = dep; LT[y0:y1, c] = min(max(fs[4] + (-16 if d[li, 0] == 0 else 16 if d[li, 1] == 0 else 0), 0), 255)
                    HH = self.p.defs[tex][1] if tex in self.p.defs else 128
                    zz = z + (hor - yy[y0:y1]) / sc
                    VV[y0:y1, c] = v_top(rule, part, l, fs, bs, HH) - zz + side[1]
                if bs is None:
                    span(top, bot, MID, side[4]); top = bot; break
                if bs[1] < fs[1] and not (bs[3] == fs[3] == "F_SKY1"):
                    e = rnd(Y(bs[1])); span(top, e, UP, side[2]); top = max(top, min(e, bot))
                elif bs[1] < fs[1]:
                    e = min(rnd(Y(bs[1])), bot)
                    if e > top: ID[top:e, c] = (1 << 30) + side[5] * 2 + 1; Z[top:e, c] = fs[1]; top = e
                if bs[0] > fs[0]:
                    e = rnd(Y(bs[0])); span(e, bot, LOW, side[3]); bot = min(bot, max(e, top))
                if top >= bot: break
        img = np.zeros((H, W), np.int16)
        fl = ID >= 1 << 30
        with np.errstate(divide="ignore", invalid="ignore"):
            dd = (Z - z) / ((hor - yy)[:, None] / f)
        DEP = np.where(fl, dd, DEP)
        wx = x + D[:, 0][None] * DEP; wy = y + D[:, 1][None] * DEP
        for i in np.unique(ID):
            if i < 0: continue
            m = ID == i
            if i >= 1 << 30:
                q = i - (1 << 30); n = S[q >> 1][3 if q & 1 else 2]
                if n == "F_SKY1":
                    sk = self.p.wall("SKY1"); r, cc = np.nonzero(m)
                    aa = np.floor((ang + np.degrees(np.arctan(k[cc]))) / 360 * sk.shape[1] * 4).astype(int) % sk.shape[1]
                    img[m] = sk[r * sk.shape[0] // H, aa]; LT[m] = 999; continue
                g = self.p.flat(n); img[m] = g[(-np.floor(wy[m]).astype(int)) & 63, np.floor(wx[m]).astype(int) & 63]
            else:
                n = names[i]
                if n not in self.p.defs: img[m] = 251 - (((U[m].astype(int) >> 3) + (VV[m].astype(int) >> 3)) & 1) * 80; continue
                g = self.p.wall(n); img[m] = g[np.floor(VV[m]).astype(int) % g.shape[0], np.floor(U[m]).astype(int) % g.shape[1]]
        img = np.clip(img, 0, 255)
        lev = np.clip((255 - np.clip(LT, 0, 255)) // 16 + np.clip(DEP / 384, 0, 12).astype(int), 0, 31).astype(int)   # light steps as the engine draws them
        if bright: lev[:] = 0
        lev[LT == 999] = 0
        rgb = self.p.pal[self.p.cmap[lev, img]]; rgb[ID < 0] = 0
        self.last = dict(ID=ID, U=U, V=VV, names=names, cam=cam, wx=wx, wy=wy, S=S)
        return Image.fromarray(rgb.astype(np.uint8), "RGB")

    # ---- what a number stands for
    def owner(self, sector):
        for j in self.joins:
            for r in j.rooms:
                if r.sector == sector: return j.name, r.id
        for k in range(len(self.op.maps) - 1, -1, -1):
            if sector >= self.op.sector_base[k]: return self.op.maps[k].name, "sector %d" % (sector - self.op.sector_base[k])

    def tell(self, i):
        op = self.op
        if i >= 1 << 30:
            q = i - (1 << 30); s = op.sectors[q >> 1]; j, r = self.owner(q >> 1)
            return dict(kind="ceiling" if q & 1 else "floor", join=j, room=r, flat=s[3 if q & 1 else 2], height=s[1 if q & 1 else 0], light=s[4], sector=q >> 1)
        side, part = i >> 2, i & 3; s = op.sides[side]
        li = next(n for n, l in enumerate(op.lines) if side in l[5:7]); l = op.lines[li]; a, b = op.verts[l[0]], op.verts[l[1]]
        if l[6] == side: a, b = b, a
        j, r = self.owner(s[5]); T = op.tex.get(s[(4, 2, 3)[part]], (0, 0))
        return dict(kind=("wall", "upper", "lower")[part], join=j, room=r, texture=s[(4, 2, 3)[part]], x=s[0], y=s[1], frm=a, to=b, length=round(math.dist(a, b)), size=T, line=li, flags=l[2])

    def check(self, only=None, old=False):
        """faults in the walls of the joins: pictures that break at a corner or that are missing, and with old the ones the rule before round 52 hangs differently"""
        op, F, bad = self.op, [], []
        for j in self.joins:
            if only and j.name != only: continue
            for li in j.my_lines + [o["line"] for o in j.opened]:
                l = op.lines[li]
                for k in (0, 1):
                    if l[5 + k] == B.NONE: continue
                    s = op.sides[l[5 + k]]; fs = op.sectors[s[5]]; o = l[6 - k]; bs = None if o == B.NONE else op.sectors[op.sides[o][5]]
                    a, b = op.verts[l[k]], op.verts[l[1 - k]]
                    parts = [(MID, s[4], fs[0], fs[1])] if bs is None else [(UP, s[2], bs[1], fs[1])] * (bs[1] < fs[1] and not bs[3] == fs[3] == "F_SKY1") + [(LOW, s[3], fs[0], bs[0])] * (bs[0] > fs[0])
                    for part, tex, z0, z1 in parts:
                        w = "%s line %d %s %s from %s to %s" % (j.name, li, self.owner(s[5])[1], ("wall", "upper", "lower")[part], a, b)
                        if tex not in op.tex:
                            bad.append("no picture: " + w); continue
                        W, H = op.tex[tex]; v = [v_top(r, part, l, fs, bs, H) + s[1] for r in ("documented", "old")]
                        if old and (v[0] - v[1]) % H and tex not in PLAIN: bad.append("moves with the pegging rule: %s %s by %d of %d" % (w, tex, (v[1] - v[0]) % H, H))
                        F.append((a, b, tex, s[0], v[0] % H, z0, z1, math.dist(a, b), w))
        for a, b, tex, x, v, z0, z1, L, w in F:
            W, H = op.tex[tex]
            if tex in PLAIN: continue
            for a2, b2, t2, x2, v2, y0, y1, L2, w2 in F:
                if a2 == b and t2 == tex and (a2, b2) != (b, a) and min(z1, y1) > max(z0, y0):
                    if (x + L - x2) % W % REPEAT.get(tex, W): bad.append("breaks sideways by %d: %s %s | %s" % ((x + L - x2) % W, tex, w, w2))
                    if (v - v2) % H: bad.append("breaks up and down by %d: %s %s | %s" % ((v - v2) % H, tex, w, w2))
        return bad

    def number(self, im, least=250):
        """draw a number on every surface that is big enough to matter"""
        ID = self.last["ID"]; d = ImageDraw.Draw(im); F = font(max(11, im.width // 80)); self.marks = {}
        edge = np.zeros(ID.shape, bool); edge[:, 1:] |= ID[:, 1:] != ID[:, :-1]; edge[1:] |= ID[1:] != ID[:-1]
        px = np.array(im); px[edge] = GREEN; im.paste(Image.fromarray(px)); n = 0
        for i in np.unique(ID):
            m = ID == i
            if i < 0 or m.sum() < least: continue
            n += 1; self.marks[n] = int(i); r, c = np.nonzero(m); k = np.argmin((r - r.mean()) ** 2 + (c - c.mean()) ** 2)
            t = str(n); w = d.textlength(t, font=F); q = (c[k] - w / 2, r[k] - F.size / 2)
            d.rectangle([q[0] - 2, q[1] - 1, q[0] + w + 2, q[1] + F.size + 2], fill=BG); d.text(q, t, font=F, fill=AMBER)
        return im


def _kv_val(v):
    if v and (v.lstrip("-").replace(".", "", 1).isdigit() or v[0] in '["{'):
        try: return json.loads(v)
        except ValueError: return v
    return v

class Editor:
    def __init__(self, plan, *wads):
        self.file = plan; self.plan = json.load(open(plan, encoding="utf-8")); self.wad = B.Wad(*(open(w, "rb").read() for w in wads)); self.pics = Pictures(self.wad)
        self.marks = {}; self.old, self.cam = [], [832.0, -896.0, 90.0, None, 0.0]; self.live = None; self.future = []; self.rebuild()

    def session(self):
        """The live eyes_editor session over the current plan, loaded
        from the repo scripts beside the builder. The session plan is
        re-synced from the editor before every op, so set/room/json
        and undo stay the document; a diverged ops log then refuses
        in place() instead of appending blindly."""
        if self.live is None:
            scripts = os.path.dirname(os.path.abspath(os.environ["MAPCAM_BUILDER"]))
            if scripts not in sys.path: sys.path.insert(0, scripts)
            import eyes_live_editor
            self.live = eyes_live_editor.LiveSession(self.plan, plan_path=self.file)
        self.live.sync_plan(self.plan, self.cam[:3])
        return self.live

    def rebuild(self):
        _, op, joins, _ = B.build(self.plan, self.wad); self.sc = Scene(op, joins, self.pics)

    # One linear history for every edit (set/room/json/place):
    # entries are (plan JSON, live ops-log snapshot). Undo/redo
    # restore plan and log together, transactionally -- a rebuild
    # failure restores both stacks and the document, so a refused
    # undo/redo never consumes or resurrects an op.
    def _entry(self):
        return (json.dumps(self.plan),
                self.live.snapshot_log() if self.live is not None else None)

    def _restore(self, entry):
        plan, snap = entry
        self.plan = json.loads(plan)
        if self.live is not None:
            # snap None = entry predates the live session, when
            # the ops log was empty by construction.
            self.live.restore_log(snap if snap is not None
                                  else ({"version": 1, "ops": []}, []))

    def _commit(self, keep):
        self.rebuild(); self.old.append(keep); self.future = []

    def change(self, fn):
        keep = self._entry()
        try:
            fn()
            if json.dumps(self.plan) == keep[0]: return  # no-op edit: history/future untouched
            self._commit(keep)
        except (B.PlanError, ValueError, TypeError, AttributeError, KeyError, OverflowError, IndexError) as e:
            self._restore(keep); print("  refused:", e); self.refused = True

    def _step(self, src, dst, label):
        if not src: print("  refused: nothing to", label); self.refused = True; return
        entry, cur = src.pop(), self._entry()
        try: self._restore(entry); self.rebuild(); dst.append(cur)
        except (B.PlanError, ValueError, TypeError, AttributeError, KeyError, OverflowError, IndexError) as e:
            self._restore(cur); src.append(entry); print("  refused:", e); self.refused = True

    def eye(self):
        x, y, a, z, t = self.cam
        if z is None:
            s = self.sc.rows.sector(x + .13, y + .21); z = (self.sc.op.sectors[s][0] if s is not None else 0) + 41
        return x, y, a, z, t

    def join(self, name):
        return next(j for j in self.plan["joins"] if j["name"] == name)

    def set(self, t, kv):
        if "-" not in t["join"]: print("  that belongs to %s, an authored map: left alone" % t["join"]); return
        J = self.join(t["join"]); rid = t["room"].split(".")[0]; R = next(r for r in J["rooms"] if r["id"] == rid)
        if t["kind"] in ("floor", "ceiling"):
            for k, v in kv.items(): R[{"flat": t["kind"] + "_flat", "height": t["kind"]}.get(k, k)] = v
            return
        F = J.setdefault("faces", []); a, b = list(t["frm"]), list(t["to"])
        f = next((f for f in F if f["room"] == t["room"] and {tuple(f["from"]), tuple(f["to"])} == {tuple(a), tuple(b)}), None)
        if f is None: f = {"room": t["room"], "from": a, "to": b}; F.append(f)
        for k, v in kv.items(): f[{"texture": {"wall": "texture"}.get(t["kind"], t["kind"])}.get(k, k)] = v

    def inside(self, path):  # writes stay in the working folder (the copy under TEST_PLAYER_OUT)
        import os
        root = os.path.realpath(os.getcwd()); full = os.path.realpath(os.path.join(root, path))
        if full != root and not full.startswith(root + os.sep): raise ValueError("refusing to write outside %s: %s" % (root, path))
        return full

    def run(self, cmds):
        bad = 0; self.refused = False
        for q in cmds:
            w = q.split()
            if not w: continue
            c, r = w[0], w[1:]; val = lambda v: _kv_val(v)
            kv = dict((k, val(v)) for k, v in (z.split("=", 1) for z in r if "=" in z)); t = math.radians(self.cam[2])
            if c == "at": self.cam = [float(r[0]), float(r[1]), float(r[2]), float(r[3]) if len(r) > 3 else None, 0.0]
            elif c in ("go", "side"):
                n = float(r[0]); dx, dy = (math.cos(t), math.sin(t)) if c == "go" else (math.sin(t), -math.cos(t)); self.cam[0] += n * dx; self.cam[1] += n * dy
            elif c == "turn": self.cam[2] += float(r[0])
            elif c == "up": self.cam[3] = self.eye()[3] + float(r[0])
            elif c == "tilt": self.cam[4] = float(r[0])
            elif c == "shot":
                W, H = map(int, kv.get("size", "960x540").split("x"))
                im = self.sc.render(self.eye(), W, H, "old" if "old" in r else "documented", "bright" in r)
                if "ids" in r:                              # a number keeps its meaning through later changes
                    self.sc.number(im); self.marks = {n: self.sc.tell(i) for n, i in self.sc.marks.items()}
                im.save(self.inside(r[0]))
            elif c == "what": print(" ", self.sc.tell(int(self.sc.last["ID"][int(r[1]), int(r[0])])))
            elif c == "list":
                for n, t in self.marks.items(): print("  %2d" % n, " ".join("%s=%s" % (k, str(v).replace(" ", "")) for k, v in t.items()))
            elif c == "set": self.change(lambda: self.set(self.marks[int(r[0])], kv))
            elif c == "room":
                def go(J=min(self.plan["joins"], key=lambda j: min(math.dist(p, self.cam[:2]) for p in j["route"]))): next(z for z in J["rooms"] if z["id"] == r[0]).update(kv)
                self.change(go)
            elif c == "json":
                def go():
                    P = r[0].split("."); o = self.plan
                    for p in P[:-1]: o = o[int(p) if isinstance(o, list) else p]
                    o[int(P[-1]) if isinstance(o, list) else P[-1]] = json.loads(" ".join(r[1:]))
                self.change(go)
            elif c == "check":
                faults = self.sc.check(next((x for x in r if x != "old"), None), "old" in r); print("  %d faults" % len(faults)); print("\n".join("   " + b for b in faults)) if faults else None; bad = bad or (1 if faults else 0)
            elif c in ("snap", "joins", "things", "ops", "walkhere"):
                try: print(" ", json.dumps(self.session().run_command(q)))
                except (ValueError, TypeError, AttributeError, KeyError, OverflowError) as e: print("  refused:", e); self.refused = True
            elif c == "place":
                try:
                    s = self.session(); keep = self._entry()
                    out = s.run_command(q); self.plan = copy.deepcopy(s.plan)
                    try: self._commit(keep); print(" ", json.dumps(out))
                    except (B.PlanError, ValueError, TypeError, AttributeError, KeyError, OverflowError, IndexError) as e:
                        self._restore(keep); print("  refused:", e); self.refused = True
                except (ValueError, TypeError, AttributeError, KeyError, OverflowError) as e: print("  refused:", e); self.refused = True
            elif c == "undo":
                if r: print("  refused: usage: undo"); self.refused = True; continue
                self._step(self.old, self.future, "undo")
            elif c == "redo":
                if r: print("  refused: usage: redo"); self.refused = True; continue
                self._step(self.future, self.old, "redo")
            elif c == "save":
                with open(self.inside(r[0]) if r else self.file, "w") as f: json.dump(self.plan, f, indent=1)
            else: print("unknown:", q); bad = 1

        return 1 if (bad or getattr(self, "refused", False)) else 0

if __name__ == "__main__":
    a, wads = sys.argv[1:], []
    if len(a) >= 3:
        wads = [a.pop(1)]
        while len(a) > 2 and a[1] == "--over": wads.append(a[2]); del a[1:3]
    if len(a) < 2 or not wads: print(__doc__); sys.exit(2)
    sys.exit(Editor(a[0], *wads).run(a[1:]))
