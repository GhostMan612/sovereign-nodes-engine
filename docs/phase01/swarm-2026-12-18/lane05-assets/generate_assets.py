#!/usr/bin/env python3
"""
Lane 05 — original Sovereign / UltraDooM sample assets.

All art is drawn procedurally from scratch in palette-index space.
No commercial payload, no traced/copied art, no external palette:
PLAYPAL + COLORMAP below are also generated from original ramps.

Outputs (out/):
  svul-sample.wad      PWAD: PLAYPAL COLORMAP PNAMES TEXTURE1
                       P_START..P_END F_START..F_END S_START..S_END
  *-source.png         RGB previews via the generated palette
  contact-sheet.png    all assets, flats/textures tiled 2x2 to prove wrap
  proof-room.png       faux-perspective room rendered ONLY from decoded lumps
  manifest.json        sizes, hashes, coverage, wrap metrics, offsets
"""
import hashlib, json, math, struct
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parent
OUT = ROOT / "out"
OUT.mkdir(exist_ok=True)

# ---------------------------------------------------------------- palette
# Original ramps: (name, count, dark_rgb, light_rgb). Index 0 black, 1 white.
RAMPS = [
    ("slate",  36, (18, 20, 24),    (196, 204, 214)),
    ("bone",   32, (42, 34, 24),    (232, 216, 182)),
    ("brown",  32, (30, 18, 10),    (168, 112, 66)),
    ("rust",   28, (46, 16, 6),     (240, 140, 44)),
    ("blood",  24, (40, 4, 6),      (232, 52, 44)),
    ("node",   28, (4, 34, 22),     (120, 255, 176)),
    ("deepblue",24,(6, 12, 38),     (92, 140, 224)),
    ("olive",  24, (26, 30, 10),    (168, 176, 92)),
    ("amber",  20, (52, 32, 4),     (255, 214, 96)),
]
PALETTE = [(0, 0, 0), (255, 255, 255)]
FAMILY = {}
for name, count, lo, hi in RAMPS:
    start = len(PALETTE)
    for i in range(count):
        t = i / (count - 1)
        # slight gamma so mid-tones stay chunky/dark like 90s indexed art
        tg = t ** 1.15
        PALETTE.append(tuple(round(lo[c] + (hi[c] - lo[c]) * tg) for c in range(3)))
    FAMILY[name] = (start, count)
# pad to 256; 248 = reserved checker magenta (never used in art), 255 unused
while len(PALETTE) < 256:
    PALETTE.append((24, 24, 24))
PALETTE[248] = (255, 0, 255)
assert len(PALETTE) == 256

def idx(family, t):
    """Palette index in `family` at tone t in [0,1]."""
    start, count = FAMILY[family]
    return start + max(0, min(count - 1, round(t * (count - 1))))

BLACK, WHITE = 0, 1

def hash2(x, y, seed=0):
    h = (x * 374761393 + y * 668265263 + seed * 974634211) & 0xFFFFFFFF
    h = (h ^ (h >> 13)) * 1274126177 & 0xFFFFFFFF
    return ((h ^ (h >> 16)) & 0xFFFF) / 65535.0

# ---------------------------------------------------------------- surfaces
# A surface is (w, h, rows) where rows[y][x] is a palette index or None
# (None = transparent: absent post, the only transparency that exists).
def surface(w, h, fn):
    return w, h, [[fn(x, y) for x in range(w)] for y in range(h)]

# --- patch 1: basalt block wall, 64x128, wraps horizontally -------------
def basalt(x, y):
    row_h, block_w = 16, 32
    row = y // row_h
    off = (row % 2) * (block_w // 2)
    bx = (x + off) % block_w
    by = y % row_h
    block_id = ((x + off) // block_w) + row * 7
    if by == 0 or bx == 0:                      # mortar
        return idx("slate", 0.08)
    if by == 1 or bx == 1:                      # top/left bevel light
        return idx("slate", 0.52)
    if by == row_h - 1 or bx == block_w - 1:    # bottom/right shadow
        return idx("slate", 0.16)
    base = 0.30 + 0.14 * hash2(block_id, row, 11)
    grain = (hash2(x, y, 3) - 0.5) * 0.10 if hash2(x, y, 5) > 0.92 else 0.0
    # sparse rust weep under some joints (wrap-safe: depends on bx/by only)
    if bx in (6, 7) and by > 9 and hash2(block_id, 99) > 0.55:
        return idx("rust", 0.28 + 0.02 * by)
    return idx("slate", base + grain)

# --- patch 2: amber conduit trim, 64x16, period-16 hazard + pipe --------
def trim(x, y):
    p = x % 16
    if y in (0, 15):
        return idx("slate", 0.10)
    if y in (1, 14):
        return idx("amber", 0.55)
    if 5 <= y <= 10:                            # pipe body
        if y == 5: return idx("slate", 0.62)
        if y == 10: return idx("slate", 0.18)
        if p == 0: return idx("slate", 0.22)    # coupling seam, period 16
        if p == 1: return idx("slate", 0.55)
        return idx("slate", 0.40)
    # hazard chevrons above/below pipe, period 16
    return idx("amber", 0.72) if ((x + y) % 16) < 8 else idx("slate", 0.12)

# --- patch 3: masked grate, 64x128, real transparent gaps ---------------
def grate(x, y):
    if x in (0, 1, 62, 63) or y in (0, 1, 126, 127):
        return idx("rust", 0.45) if (x + y) % 2 else idx("rust", 0.34)
    if x % 16 in (0, 1) or y % 32 in (0, 1):    # bars
        return idx("slate", 0.48) if x % 16 == 0 or y % 32 == 0 else idx("slate", 0.24)
    if (x % 16 == 8) and (y % 32 == 16):        # rivet dot in each cell
        return idx("amber", 0.6)
    return None                                 # see-through

# --- flat: node-diamond floor tile, 64x64, period 32 both axes ----------
def floor_flat(x, y):
    cx, cy = (x % 32) - 15.5, (y % 32) - 15.5
    d = abs(cx) + abs(cy)                       # diamond metric
    if x % 32 == 0 or y % 32 == 0:
        return idx("slate", 0.10)               # grout
    if d < 3.5:
        return idx("node", 0.92)                # glowing core
    if d < 6.5:
        return idx("node", 0.45)
    if d < 8.5:
        return idx("slate", 0.55)               # inlay ring
    base = 0.22 + 0.08 * hash2(x // 4, y // 4, 7)
    if hash2(x, y, 9) > 0.985:
        base += 0.18                            # sparse speckle, low-freq
    return idx("slate", base)

# --- sprite: node obelisk sentry, 48x72, frames A (dim) / B (pulse) -----
def obelisk(frame):
    def px(x, y):
        cx = 23.5
        # tapered shaft: half-width shrinks from 13 at base to 6 at top
        if 10 <= y <= 62:
            t = (y - 10) / 52.0
            half = 6 + 7 * t
            dx = abs(x - cx)
            # diamond core window centred (cx, 34)
            dd = abs(x - cx) + abs(y - 34) * 0.62
            core_r = 7.5 if frame == "A" else 10.5
            if dd < core_r * 0.45:
                return idx("node", 0.98) if frame == "B" else idx("node", 0.85)
            if dd < core_r:
                return idx("node", 0.55 if frame == "B" else 0.38)
            if dd < core_r + 2.0 and dx <= half:
                return idx("amber", 0.62)       # bezel ring
            if dx <= half:
                if dx > half - 1.6:
                    return idx("slate", 0.10)   # dark outline
                shade = 0.30 + 0.34 * (1 - (x - (cx - half)) / (2 * half))
                if y % 13 == 0:
                    shade -= 0.14               # segment seams
                return idx("bone" if y % 26 < 13 else "slate", shade)
            # sparse speckle halo (no alpha: checker of real pixels)
            halo = core_r + 7
            if dd < halo and (x + y) % 2 == 0 and hash2(x, y, 21) > 0.45:
                return idx("node", 0.30 if frame == "B" else 0.18)
            return None
        if 63 <= y <= 67:                       # plinth
            if 8 <= x <= 39:
                return idx("slate", 0.5 if y == 63 else 0.26)
            return None
        if 68 <= y <= 71:                       # wide foot, feet at y=71
            if 4 <= x <= 43:
                return idx("rust", 0.42 if y == 68 else 0.24)
            return None
        if y < 10:                              # floating diamond tip
            dd = abs(x - cx) + abs(y - 5) * 1.4
            if dd < 3.2:
                return idx("node", 0.95 if frame == "B" else 0.7)
            if dd < 5.0 and (x + y) % 2 == 0:
                return idx("node", 0.35)
            return None
        return None
    return px

PATCHES = {
    "SVULP001": surface(64, 128, basalt),
    "SVULP002": surface(64, 16, trim),
    "SVULP003": surface(64, 128, grate),
}
FLATS = {"SVULFL01": surface(64, 64, floor_flat)}
SPRITES = {  # name -> (surface, leftOffset, topOffset); feet-anchor contract
    "SVULA0": (surface(48, 72, obelisk("A")), 24, 72),
    "SVULB0": (surface(48, 72, obelisk("B")), 24, 72),
}
# textures: name -> (w, h, [(patch, originX, originY), ...]) signed origins, clipped
TEXTURES = {
    "SVULWALL": (128, 128, [("SVULP001", 0, 0), ("SVULP001", 64, 0),
                            ("SVULP002", 0, 112), ("SVULP002", 64, 112)]),
    "SVULGRT1": (64, 128, [("SVULP003", 0, 0)]),
    "SVULSW01": (64, 128, [("SVULP001", 0, 0), ("SVULP002", 0, 48)]),
}

def composite(tex):
    w, h, refs = tex
    rows = [[None] * w for _ in range(h)]
    for name, ox, oy in refs:
        pw, ph, prows = PATCHES[name]
        for y in range(ph):
            for x in range(pw):
                v = prows[y][x]
                tx, ty = ox + x, oy + y
                if v is not None and 0 <= tx < w and 0 <= ty < h:
                    rows[ty][tx] = v
    return w, h, rows

# ---------------------------------------------------------------- encoders
def encode_picture(surf, left=0, top=0):
    w, h, rows = surf
    assert h <= 254, "tall-post limit"
    cols = []
    for x in range(w):
        posts, y = [], 0
        while y < h:
            if rows[y][x] is None:
                y += 1
                continue
            y0 = y
            while y < h and rows[y][x] is not None:
                y += 1
            posts.append((y0, [rows[yy][x] for yy in range(y0, y)]))
        buf = bytearray()
        for top_delta, pixels in posts:
            assert top_delta < 255 and len(pixels) < 255
            buf += bytes([top_delta, len(pixels), 0]) + bytes(pixels) + b"\x00"
        buf.append(0xFF)
        cols.append(bytes(buf))
    header = struct.pack("<hhhh", w, h, left, top)
    offsets, pos = [], 8 + 4 * w
    for c in cols:
        offsets.append(pos)
        pos += len(c)
    return header + b"".join(struct.pack("<I", o) for o in offsets) + b"".join(cols)

def name8(name):
    b = name.encode("ascii")
    assert 1 <= len(b) <= 8 and name == name.upper()
    return b.ljust(8, b"\x00")

def build_playpal():
    """14 palettes: 0 normal, 1-8 damage-red ramp, 9-12 pickup gold, 13 radsuit."""
    out = bytearray()
    for p in range(14):
        for r, g, b in PALETTE:
            if p == 0:
                out += bytes([r, g, b])
            elif p <= 8:
                t = p / 8 * 0.75
                out += bytes([round(r + (200 - r) * t), round(g * (1 - t)), round(b * (1 - t))])
            elif p <= 12:
                t = (p - 8) / 4 * 0.55
                out += bytes([round(r + (215 - r) * t), round(g + (186 - g) * t), round(b * (1 - t))])
            else:
                out += bytes([round(r * 0.35), round(g + (200 - g) * 0.45), round(b * 0.35)])
    return bytes(out)

def nearest_index(rgb):
    best, bd = 0, 1e18
    for i, (r, g, b) in enumerate(PALETTE):
        if i == 248:
            continue
        d = 0.30 * (r - rgb[0]) ** 2 + 0.59 * (g - rgb[1]) ** 2 + 0.11 * (b - rgb[2]) ** 2
        if d < bd:
            best, bd = i, d
    return best

def build_colormap():
    """34 maps x 256: 32 light levels (index remapping), invuln, unused."""
    out = bytearray()
    for level in range(32):
        f = 1.0 - level / 31 * 0.92
        for r, g, b in PALETTE:
            out.append(nearest_index((r * f, g * f, b * f)))
    for r, g, b in PALETTE:  # invulnerability: inverted luminance -> bone ramp
        lum = (0.30 * r + 0.59 * g + 0.11 * b) / 255
        out.append(idx("bone", 1 - lum))
    out += bytes(range(256))  # map 33 identity
    assert len(out) == 34 * 256
    return bytes(out)

def build_wad():
    pnames = list(PATCHES)
    pnames_lump = struct.pack("<i", len(pnames)) + b"".join(name8(n) for n in pnames)
    entries = []
    for tname, (w, h, refs) in TEXTURES.items():
        e = name8(tname) + struct.pack("<i h h i h", 0, w, h, 0, len(refs))
        for pname, ox, oy in refs:
            e += struct.pack("<hhhhh", ox, oy, pnames.index(pname), 1, 0)
        entries.append(e)
    texture1 = struct.pack("<i", len(entries))
    pos = 4 + 4 * len(entries)
    for e in entries:
        texture1 += struct.pack("<i", pos)
        pos += len(e)
    texture1 += b"".join(entries)

    lumps = [("PLAYPAL", build_playpal()), ("COLORMAP", build_colormap()),
             ("PNAMES", pnames_lump), ("TEXTURE1", texture1),
             ("P_START", b"")]
    lumps += [(n, encode_picture(s)) for n, s in PATCHES.items()]
    lumps += [("P_END", b""), ("F_START", b"")]
    lumps += [(n, bytes(v for row in s[2] for v in row)) for n, s in FLATS.items()]
    lumps += [("F_END", b""), ("S_START", b"")]
    lumps += [(n, encode_picture(s, lo, to)) for n, (s, lo, to) in SPRITES.items()]
    lumps += [("S_END", b"")]

    body, directory, offset = bytearray(), bytearray(), 12
    for name, data in lumps:
        directory += struct.pack("<ii", offset, len(data)) + name8(name)
        body += data
        offset += len(data)
    wad = b"PWAD" + struct.pack("<ii", len(lumps), offset) + bytes(body) + bytes(directory)
    return wad, lumps

# ---------------------------------------------------------------- previews
def to_image(surf, scale=1, bg=(16, 16, 20)):
    w, h, rows = surf
    img = Image.new("RGB", (w, h), bg)
    px = img.load()
    for y in range(h):
        for x in range(w):
            v = rows[y][x]
            if v is not None:
                px[x, y] = PALETTE[v]
    return img.resize((w * scale, h * scale), Image.NEAREST) if scale > 1 else img

def tiled(surf, nx, ny):
    w, h, rows = surf
    return w * nx, h * ny, [[rows[y % h][x % w] for x in range(w * nx)] for y in range(h * ny)]

# --- decoder (exact picture/texture semantics) for proof render ---------
def decode_picture(data):
    w, h, left, top = struct.unpack_from("<hhhh", data, 0)
    rows = [[None] * w for _ in range(h)]
    for x in range(w):
        (off,) = struct.unpack_from("<I", data, 8 + 4 * x)
        p = off
        while data[p] != 0xFF:
            top_delta, length = data[p], data[p + 1]
            for i in range(length):
                if 0 <= top_delta + i < h:
                    rows[top_delta + i][x] = data[p + 3 + i]
            p += 4 + length
    return (w, h, rows), left, top

def parse_wad(wad):
    assert wad[:4] == b"PWAD"
    count, dir_off = struct.unpack_from("<ii", wad, 4)
    lumps = {}
    order = []
    for i in range(count):
        off, size = struct.unpack_from("<ii", wad, dir_off + 16 * i)
        name = wad[dir_off + 16 * i + 8: dir_off + 16 * i + 16].split(b"\x00")[0].decode()
        lumps[name] = wad[off:off + size]
        order.append(name)
    return lumps, order

def decode_texture(name, lumps):
    (pcount,) = struct.unpack_from("<i", lumps["PNAMES"], 0)
    pnames = [lumps["PNAMES"][4 + 8 * i:12 + 8 * i].split(b"\x00")[0].decode()
              for i in range(pcount)]
    data = lumps["TEXTURE1"]
    (tcount,) = struct.unpack_from("<i", data, 0)
    for i in range(tcount):
        (off,) = struct.unpack_from("<i", data, 4 + 4 * i)
        tname = data[off:off + 8].split(b"\x00")[0].decode()
        if tname != name:
            continue
        _masked, w, h, _cd, npatch = struct.unpack_from("<i h h i h", data, off + 8)
        rows = [[None] * w for _ in range(h)]
        for j in range(npatch):
            ox, oy, pi, _sd, _cm = struct.unpack_from("<hhhhh", data, off + 22 + 10 * j)
            (pw, ph, prows), _, _ = decode_picture(lumps[pnames[pi]])
            for y in range(ph):
                for x in range(pw):
                    v, tx, ty = prows[y][x], ox + x, oy + y
                    if v is not None and 0 <= tx < w and 0 <= ty < h:
                        rows[ty][tx] = v
        return w, h, rows
    raise KeyError(name)

def proof_room(lumps):
    """Faux-perspective room from DECODED lumps only (no source surfaces)."""
    wall = decode_texture("SVULWALL", lumps)
    grate_tex = decode_texture("SVULGRT1", lumps)
    flat_raw = lumps["SVULFL01"]
    flat = (64, 64, [[flat_raw[y * 64 + x] for x in range(64)] for y in range(64)])
    sprite, slo, sto = decode_picture(lumps["SVULB0"])
    pal = [tuple(lumps["PLAYPAL"][3 * i:3 * i + 3]) for i in range(256)]
    cmap = lumps["COLORMAP"]

    W, H = 640, 400
    img = Image.new("RGB", (W, H), (8, 8, 10))
    px = img.load()

    def put(x, y, v, light=0):
        if v is not None and 0 <= x < W and 0 <= y < H:
            px[x, y] = pal[cmap[light * 256 + v]]

    def sample(surf, u, v):
        w, h, rows = surf
        return rows[int(v) % h][int(u) % w]

    horizon, back = 168, (190, 60, 450, 292)  # back wall rect x0,y0,x1,y1
    # ceiling + floor planes (flat, world-grid style sampling)
    for y in range(H):
        for x in range(W):
            if y < horizon:
                depth = 900.0 / max(1, horizon - y)
                put(x, y, sample(flat, (x - W / 2) * depth / 9 + 32, depth * 6), light=18)
            else:
                depth = 900.0 / max(1, y - horizon + 1)
                put(x, y, sample(flat, (x - W / 2) * depth / 9 + 32, depth * 6), light=6)
    # side walls (quad interpolation, darker with distance via colormap)
    for side in (0, 1):
        for x in range(W):
            if side == 0 and x >= back[0]:
                continue
            if side == 1 and x < back[2]:
                continue
            t = x / back[0] if side == 0 else (W - x) / (W - back[2])
            top = round(8 + (back[1] - 8) * t)
            bot = round(392 + (back[3] - 392) * t)
            u = t * 192
            light = round(14 * (1 - t))
            for y in range(top, bot):
                v = (y - top) / max(1, bot - top) * 128
                put(x, y, sample(wall, u, v), light=light)
    # back wall
    for y in range(back[1], back[3]):
        for x in range(back[0], back[2]):
            u = (x - back[0]) / (back[2] - back[0]) * 256
            v = (y - back[1]) / (back[3] - back[1]) * 128
            put(x, y, sample(wall, u, v), light=3)
    # grate doorway on back wall, transparent gaps show wall behind
    for y in range(92, 292):
        for x in range(214, 278):
            u = (x - 214) / 64 * 64
            v = (y - 92) / 200 * 128
            put(x, y, sample(grate_tex, u, v), light=2)
    # sprite billboard: feet anchored via topOffset, centre via leftOffset
    scale = 2.6
    sw, sh = sprite[0], sprite[1]
    foot_x, foot_y = 372, 330
    for y in range(sh):
        for x in range(sw):
            v = sprite[2][y][x]
            if v is None:
                continue
            dx = round(foot_x + (x - slo) * scale)
            dy = round(foot_y + (y - sto) * scale)
            for yy in range(dy, dy + 3):
                for xx in range(dx, dx + 3):
                    put(xx, yy, v, light=1)
    return img

# ---------------------------------------------------------------- main
def surf_stats(surf):
    w, h, rows = surf
    vals = [v for row in rows for v in row if v is not None]
    return {"w": w, "h": h, "opaque": len(vals), "coverage": round(len(vals) / (w * h), 4),
            "indices_used": len(set(vals)), "uses_248": 248 in vals, "uses_255": 255 in vals,
            "sha256_indexed": hashlib.sha256(
                bytes(255 if v is None else v for row in rows for v in row)).hexdigest()}

def wrap_metric(surf):
    """Mean palette-index step across the wrap seam (0 = perfectly continuous)."""
    w, h, rows = surf
    def rgb(v):
        return PALETTE[v] if v is not None else (0, 0, 0)
    def dist(a, b):
        return sum(abs(a[i] - b[i]) for i in range(3)) / 3
    horiz = sum(dist(rgb(rows[y][w - 1]), rgb(rows[y][0])) for y in range(h)) / h
    vert = sum(dist(rgb(rows[h - 1][x]), rgb(rows[0][x])) for x in range(w)) / w
    return {"seam_x_mean_rgb_step": round(horiz, 2), "seam_y_mean_rgb_step": round(vert, 2)}

def main():
    wad, lumps = build_wad()
    (OUT / "svul-sample.wad").write_bytes(wad)
    lump_map, order = parse_wad(wad)

    manifest = {"wad": "svul-sample.wad", "wad_bytes": len(wad),
                "wad_sha256": hashlib.sha256(wad).hexdigest(),
                "lump_order": order, "assets": {}}

    for name, surf in PATCHES.items():
        to_image(surf, 3).save(OUT / f"{name.lower()}-source.png")
        manifest["assets"][name] = {"kind": "patch", **surf_stats(surf), **wrap_metric(surf)}
    for name, surf in FLATS.items():
        to_image(tiled(surf, 2, 2), 3).save(OUT / f"{name.lower()}-tiled2x2.png")
        manifest["assets"][name] = {"kind": "flat", "lump_bytes": len(lump_map[name]),
                                    **surf_stats(surf), **wrap_metric(surf)}
    for name, (surf, lo, to) in SPRITES.items():
        to_image(surf, 4).save(OUT / f"{name.lower()}-source.png")
        manifest["assets"][name] = {"kind": "sprite", "left_offset": lo, "top_offset": to,
                                    **surf_stats(surf)}
    for name, tex in TEXTURES.items():
        surf = composite(tex)
        to_image(surf, 3).save(OUT / f"{name.lower()}-composite.png")
        decoded = decode_texture(name, lump_map)
        manifest["assets"][name] = {
            "kind": "texture", "patches": [list(r) for r in tex[2]],
            **surf_stats(surf),
            "decoded_matches_composite": surf_stats(decoded)["sha256_indexed"]
                                         == surf_stats(surf)["sha256_indexed"]}

    # round-trip: every picture/flat lump decodes to the authored indices
    rt = {}
    for name, surf in PATCHES.items():
        dec, _, _ = decode_picture(lump_map[name])
        rt[name] = surf_stats(dec)["sha256_indexed"] == surf_stats(surf)["sha256_indexed"]
    for name, (surf, lo, to) in SPRITES.items():
        dec, dlo, dto = decode_picture(lump_map[name])
        rt[name] = (surf_stats(dec)["sha256_indexed"] == surf_stats(surf)["sha256_indexed"]
                    and (dlo, dto) == (lo, to))
    for name, surf in FLATS.items():
        rt[name] = lump_map[name] == bytes(v for row in surf[2] for v in row)
    manifest["roundtrip_exact"] = rt

    # contact sheet
    sheet = Image.new("RGB", (768, 512), (14, 14, 18))
    sheet.paste(to_image(tiled(composite(TEXTURES["SVULWALL"]), 1, 1), 2), (16, 16))
    sheet.paste(to_image(composite(TEXTURES["SVULGRT1"]), 2, bg=(52, 40, 30)), (288, 16))
    sheet.paste(to_image(tiled(FLATS["SVULFL01"], 2, 2), 2), (432, 16))
    sheet.paste(to_image(SPRITES["SVULA0"][0], 3), (432, 288))
    sheet.paste(to_image(SPRITES["SVULB0"][0], 3), (592, 288))
    sheet.paste(to_image(tiled(PATCHES["SVULP002"], 2, 2), 2), (16, 300))
    sheet.save(OUT / "contact-sheet.png")

    proof_room(lump_map).save(OUT / "proof-room.png")
    (OUT / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n")
    print(json.dumps({"wad_bytes": len(wad), "roundtrip": rt,
                      "assets": list(manifest["assets"])}, indent=2))

if __name__ == "__main__":
    main()
