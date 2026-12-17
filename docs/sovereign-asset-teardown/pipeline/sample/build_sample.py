#!/usr/bin/env python3
"""Sovereign Nodes original sample asset proof (Team F).
All art drawn from scratch in code below; no copied bitmaps.
Quantization target: Freedoom PLAYPAL palette 0 (free-licensed IWAD in
workspace) -- indices only are stored in the PWAD; no palette lump is
embedded, so the sample inherits whatever IWAD palette loads it.
Encoders mirror engine Graphics.kt / WadParser.kt semantics exactly.
"""
import hashlib, json, math, random, struct
from pathlib import Path
from PIL import Image, ImageDraw

OUT = Path(__file__).parent
FREEDOOM = Path.home() / "workspace/m12-work/freedoom/freedoom-0.13.0/freedoom2.wad"
RESERVED = {248}          # engine missing-texture checker magenta (Graphics.kt)
random.seed(612)          # deterministic grain

# ---------- palette ----------
def read_lump(wad: Path, name: str) -> bytes:
    d = wad.read_bytes(); n, off = struct.unpack_from("<ii", d, 4)
    found = None
    for i in range(n):
        o, s = struct.unpack_from("<ii", d, off + i * 16)
        nm = d[off + i*16 + 8: off + i*16 + 16].split(b"\0")[0].decode()
        if nm == name: found = d[o:o+s]          # last wins, like WadFile.lump
    assert found, name
    return found

PAL = [tuple(read_lump(FREEDOOM, "PLAYPAL")[i*3:i*3+3]) for i in range(256)]

def quantize(img: Image.Image, dither="none"):
    """RGBA -> (indices list-of-rows, alpha mask, mean RGB error)."""
    w, h = img.size; px = img.load()
    work = [[list(px[x, y][:3]) for x in range(w)] for y in range(h)]
    bayer = [[0,8,2,10],[12,4,14,6],[3,11,1,9],[15,7,13,5]]
    idx = [[0]*w for _ in range(h)]; alpha = [[px[x,y][3] > 127 for x in range(w)] for y in range(h)]
    err = 0.0; cnt = 0
    for y in range(h):
        for x in range(w):
            if not alpha[y][x]: continue
            r, g, b = work[y][x]
            if dither == "bayer4":
                t = (bayer[y % 4][x % 4] / 16.0 - 0.5) * 14
                r, g, b = r + t, g + t, b + t
            best, bd = 0, 1e18
            for i, (pr, pg, pb) in enumerate(PAL):
                if i in RESERVED: continue
                d = 0.30*(r-pr)**2 + 0.59*(g-pg)**2 + 0.11*(b-pb)**2
                if d < bd: bd, best = d, i
            idx[y][x] = best; err += math.sqrt(bd); cnt += 1
            if dither == "floyd":
                pr, pg, pb = PAL[best]
                er, eg, eb = (work[y][x][0]-pr, work[y][x][1]-pg, work[y][x][2]-pb)
                for dx, dy, f in ((1,0,7/16),(-1,1,3/16),(0,1,5/16),(1,1,1/16)):
                    nx, ny = x+dx, y+dy
                    if 0 <= nx < w and 0 <= ny < h and alpha[ny][nx]:
                        work[ny][nx][0] += er*f; work[ny][nx][1] += eg*f; work[ny][nx][2] += eb*f
    return idx, alpha, (err/cnt if cnt else 0.0)

def idx_image(idx, alpha):
    h, w = len(idx), len(idx[0]); im = Image.new("RGBA", (w, h))
    im.putdata([PAL[idx[y][x]] + (255 if alpha[y][x] else 0,) for y in range(h) for x in range(w)])
    return im

# ---------- original art (drawn here, nothing traced/copied) ----------
def grain(d, w, h, n, cols):
    for _ in range(n):
        x, y = random.randrange(w), random.randrange(h)
        d.point((x, y), fill=random.choice(cols) + (255,))

def make_patch():
    """SVPTCH01 64x128 riveted slate panel, recessed bay, node-diamond emblem."""
    im = Image.new("RGBA", (64, 128)); d = ImageDraw.Draw(im)
    for y in range(128):                                   # vertical steel gradient
        t = y / 127; c = tuple(int(a + (b-a)*t) for a, b in zip((86,92,104), (38,42,52)))
        d.line([(0, y), (63, y)], fill=c + (255,))
    d.rectangle([0, 0, 63, 127], outline=(18,20,26,255))
    d.line([(1,0),(1,127)], fill=(150,158,172,255)); d.line([(0,1),(63,1)], fill=(150,158,172,255))
    d.rectangle([8, 10, 55, 78], fill=(30,34,44,255), outline=(12,14,20,255))   # recessed bay
    d.rectangle([9, 11, 54, 77], outline=(96,104,120,255))
    for y in range(14, 76, 6): d.line([(11, y), (52, y)], fill=(42,48,60,255))  # vent slats
    cx, cy = 32, 44                                        # sovereign node diamond
    for r, c in ((17,(10,60,58)),(14,(14,110,104)),(10,(24,190,178)),(6,(140,255,240))):
        d.polygon([(cx,cy-r),(cx+r*0.62,cy),(cx,cy+r),(cx-r*0.62,cy)], fill=c+(255,))
    d.polygon([(cx,cy-6),(cx+4,cy),(cx,cy+6),(cx-4,cy)], fill=(235,255,250,255))
    d.line([(cx,cy-17),(cx,cy+17)], fill=(8,40,40,255))
    for i in range(4):                                     # amber status pips
        d.rectangle([14+i*11, 86, 20+i*11, 91], fill=(255,176,32,255) if i < 3 else (90,64,20,255))
    d.rectangle([8, 98, 55, 108], fill=(52,58,70,255), outline=(16,18,24,255))  # name plate
    for i, ww in enumerate((34, 22, 28)):                  # fake stencil bars (no text copy)
        d.rectangle([12, 100+i*3, 12+ww, 101+i*3], fill=(196,204,216,255))
    for x, y in ((4,4),(59,4),(4,123),(59,123),(4,64),(59,64)):                # rivets
        d.ellipse([x-2,y-2,x+2,y+2], fill=(168,176,190,255), outline=(20,22,28,255))
        d.point((x-1,y-1), fill=(240,244,250,255))
    grain(d, 64, 128, 500, [(70,76,88),(46,50,62),(104,112,126)])
    return im

def make_trim():
    """SVTRIM01 64x16 hazard trim (wraps horizontally: stripe period 16)."""
    im = Image.new("RGBA", (64, 16)); d = ImageDraw.Draw(im)
    for x in range(64):
        for y in range(16):
            on = ((x + y) % 16) < 8
            d.point((x, y), fill=((232,160,24) if on else (26,26,30)) + (255,))
    d.line([(0,0),(63,0)], fill=(255,220,120,255)); d.line([(0,15),(63,15)], fill=(10,10,12,255))
    return im

def make_flat():
    """SVFLOR01 64x64 tileable diamond-plate (period 16 both axes)."""
    im = Image.new("RGBA", (64, 64)); d = ImageDraw.Draw(im)
    d.rectangle([0,0,63,63], fill=(44,48,58,255))
    for ty in range(4):
        for tx in range(4):
            ox, oy = tx*16, ty*16
            d.rectangle([ox,oy,ox+15,oy+15], outline=(22,25,32,255))
            d.line([(ox+1,oy+1),(ox+14,oy+1)], fill=(92,100,114,255))
            for dx, dy in ((4,5),(11,5),(4,11),(11,11),(7,8)):   # raised studs
                d.line([(ox+dx-2,oy+dy),(ox+dx+2,oy+dy)], fill=(128,138,154,255))
                d.line([(ox+dx,oy+dy-2),(ox+dx,oy+dy+2)], fill=(104,112,128,255))
                d.point((ox+dx-1,oy+dy-1), fill=(205,214,228,255))
    grain(d, 64, 64, 350, [(56,61,72),(36,39,48),(70,76,90)])
    # enforce exact wrap: copy left/top edge logic is inherent (period-16 tiles)
    return im

def make_sprite(frame):
    """SVLM<frame>0 36x60 node-totem lamp; B = brighter crystal."""
    im = Image.new("RGBA", (36, 60), (0,0,0,0)); d = ImageDraw.Draw(im)
    glow = 10 if frame == "A" else 14
    for yy in range(36):                                   # halo as sparse checker: Doom has no alpha,
        for xx in range(36):                               # a solid disc would read as a green ball
            dist = math.hypot(xx-18, yy-16)
            if 6 < dist <= glow and (xx + yy) % 2 == 0 and random.random() < 1.15 - dist/glow:
                d.point((xx, yy), fill=(20,150,140,255))
    cx, cy = 18, 16
    for r, c in ((11,(10,70,66)),(8,(20,170,158)),(5,(120,250,235))):
        d.polygon([(cx,cy-r),(cx+r*0.6,cy),(cx,cy+r),(cx-r*0.6,cy)], fill=c+(255,))
    if frame == "B":
        d.polygon([(cx,cy-4),(cx+3,cy),(cx,cy+4),(cx-3,cy)], fill=(255,255,255,255))
    d.rectangle([16, 27, 19, 50], fill=(58,64,76,255), outline=(16,18,24,255))  # pole
    d.line([(17,28),(17,49)], fill=(150,158,172,255))
    d.polygon([(6,59),(30,59),(24,50),(12,50)], fill=(40,44,54,255), outline=(14,16,22,255))  # base
    d.rectangle([10, 54, 25, 56], fill=(232,160,24,255))
    for x in (9, 26): d.ellipse([x-2,55,x+2,59], fill=(168,176,190,255), outline=(20,22,28,255))
    return im

# ---------- encoders ----------
def encode_picture(idx, alpha, left, top):
    """Doom picture: i16 w,h,leftoffset,topoffset; u32 column offsets;
    posts topdelta,length,pad,pixels,pad; 0xFF terminator. Posts split
    at 254 px (validator flags taller art needing relative-offset trick)."""
    h, w = len(idx), len(idx[0]); cols = []
    for x in range(w):
        posts = b""; y = 0
        while y < h:
            if not alpha[y][x]: y += 1; continue
            y0 = y
            while y < h and alpha[y][x] and y - y0 < 254: y += 1
            run = bytes(idx[yy][x] for yy in range(y0, y))
            posts += bytes([y0 & 0xFF, len(run), 0]) + run + b"\0"
        cols.append(posts + b"\xFF")
    header = struct.pack("<hhhh", w, h, left, top)
    offs, pos = [], 8 + 4*w
    for c in cols: offs.append(pos); pos += len(c)
    return header + b"".join(struct.pack("<I", o) for o in offs) + b"".join(cols)

def name8(s): return s.encode().ljust(8, b"\0")[:8]

def build_pwad(lumps):
    body, directory, pos = b"", b"", 12
    for nm, data in lumps:
        directory += struct.pack("<ii", pos, len(data)) + name8(nm)
        body += data; pos += len(data)
    return b"PWAD" + struct.pack("<ii", len(lumps), pos) + body + directory

# ---------- decoder mirroring Graphics.kt (proof) ----------
def decode_picture(data):
    w, h, left, top = struct.unpack_from("<hhhh", data, 0)
    idx = [[0]*w for _ in range(h)]; alpha = [[False]*w for _ in range(h)]
    for x in range(w):
        pos = struct.unpack_from("<I", data, 8 + 4*x)[0]; guard = 0
        while pos < len(data):
            guard += 1; assert guard <= h + 2
            td = data[pos]
            if td == 0xFF: break
            ln = data[pos+1]
            for i in range(ln):
                if td+i < h: idx[td+i][x] = data[pos+3+i]; alpha[td+i][x] = True
            pos += ln + 4
    return idx, alpha, left, top

def main():
    assets = {}
    specs = [("SVPTCH01", make_patch(), "bayer4", 0, 0),
             ("SVTRIM01", make_trim(), "none", 0, 0),
             ("SVLMA0", make_sprite("A"), "none", 18, 60),
             ("SVLMB0", make_sprite("B"), "none", 18, 60)]
    manifest = {"palette_target": "Freedoom PLAYPAL[0] (indices only; no palette lump embedded)",
                "reserved_indices_excluded": sorted(RESERVED), "assets": {}}
    lumps = []
    patch_names = ["SVPTCH01", "SVTRIM01"]
    # PNAMES + TEXTURE1 (SVPANEL1 64x128, SVPANEL2 128x128 composite)
    textures = [("SVPANEL1", 64, 128, [(0,0,0),(0,112,1)]),
                ("SVPANEL2", 128, 128, [(0,0,0),(64,0,0),(0,112,1),(64,112,1)])]
    tex_lump = struct.pack("<i", len(textures)); entries = b""; off = 4 + 4*len(textures)
    for nm, w, h, patches in textures:
        tex_lump += struct.pack("<i", off)
        e = name8(nm) + struct.pack("<ihhi h", 0, w, h, 0, len(patches)).replace(b" ", b"")
        for ox, oy, pi in patches: e += struct.pack("<hhhhh", ox, oy, pi, 0, 0)
        entries += e; off += len(e)
    lumps += [("PNAMES", struct.pack("<i", len(patch_names)) + b"".join(name8(p) for p in patch_names)),
              ("TEXTURE1", tex_lump + entries), ("P_START", b"")]
    decoded = {}
    for nm, img, dither, left, top in specs:
        img.save(OUT / f"{nm.lower()}-source.png")
        idx, alpha, err = quantize(img, dither)
        idx_image(idx, alpha).save(OUT / f"{nm.lower()}-quantized.png")
        data = encode_picture(idx, alpha, left, top)
        didx, dalpha, dl, dt = decode_picture(data)
        assert didx == idx and dalpha == alpha and (dl, dt) == (left, top), nm
        decoded[nm] = (idx, alpha)
        manifest["assets"][nm] = {"size": list(img.size), "dither": dither, "offsets": [left, top],
            "lump_bytes": len(data), "mean_quant_error": round(err, 2),
            "indices_used": len({v for row in idx for v in row}),
            "roundtrip": "exact"}
        if nm.startswith("SVLM"): continue
        lumps.append((nm, data))
    lumps.append(("P_END", b""))
    flat_img = make_flat(); flat_img.save(OUT / "svflor01-source.png")
    fidx, falpha, ferr = quantize(flat_img, "none")
    idx_image(fidx, falpha).save(OUT / "svflor01-quantized.png")
    flat_data = bytes(v for row in fidx for v in row); assert len(flat_data) == 4096
    decoded["SVFLOR01"] = (fidx, falpha)
    manifest["assets"]["SVFLOR01"] = {"size": [64, 64], "dither": "none", "lump_bytes": 4096,
        "mean_quant_error": round(ferr, 2), "indices_used": len({v for row in fidx for v in row}),
        "roundtrip": "exact (raw row-major)"}
    lumps += [("F_START", b""), ("SVFLOR01", flat_data), ("F_END", b""), ("S_START", b"")]
    for nm, img, dither, left, top in specs:
        if nm.startswith("SVLM"):
            idx, alpha = decoded[nm]; lumps.append((nm, encode_picture(idx, alpha, left, top)))
    lumps.append(("S_END", b""))
    wad = build_pwad(lumps)
    (OUT / "sv-sample.wad").write_bytes(wad)
    manifest["pwad"] = {"file": "sv-sample.wad", "bytes": len(wad),
        "sha256": hashlib.sha256(wad).hexdigest(),
        "lumps": [n for n, _ in lumps],
        "textures": {nm: {"size": [w, h], "patches": [[patch_names[pi], ox, oy] for ox, oy, pi in p]}
                     for nm, w, h, p in textures}}
    render_proof(decoded, textures, patch_names)
    contact_sheet()
    (OUT / "manifest.json").write_text(json.dumps(manifest, indent=1))
    print(json.dumps(manifest, indent=1))

def composite(decoded, textures, patch_names, want):
    nm, w, h, patches = next(t for t in textures if t[0] == want)
    idx = [[0]*w for _ in range(h)]; alpha = [[False]*w for _ in range(h)]
    for ox, oy, pi in patches:
        sidx, salpha = decoded[patch_names[pi]]
        for y in range(len(sidx)):
            for x in range(len(sidx[0])):
                if salpha[y][x] and 0 <= ox+x < w and 0 <= oy+y < h:
                    idx[oy+y][ox+x] = sidx[y][x]; alpha[oy+y][ox+x] = True
    return idx, alpha

def shade(rgb, f): return tuple(min(255, int(c*f)) for c in rgb)

def render_proof(decoded, textures, patch_names):
    """Own-renderer proof: raycast room from DECODED surfaces only.
    Back/side walls SVPANEL1/2, floor SVFLOR01, sprite SVLMA0 billboard.
    (No JDK on VM -> engine FrameExport cannot run; see PIPELINE-SPEC.)"""
    W, H = 320, 200; im = Image.new("RGB", (W, H)); px = im.load()
    wall, _ = composite(decoded, textures, patch_names, "SVPANEL1")
    wall2, _ = composite(decoded, textures, patch_names, "SVPANEL2")
    flat, _ = decoded["SVFLOR01"]; spr, salpha = decoded["SVLMA0"]
    horizon = H // 2
    for x in range(W):
        # room: back wall at depth 256 spanning x -128..128; sides beyond
        u = (x - W/2) / (W/2)                       # -1..1
        if abs(u) < 0.62:
            depth, tex, tx = 256.0, wall, int((u/0.62*0.5+0.5) * 192) % 64
            f = 1.0
        else:
            s = (abs(u) - 0.62) / 0.38
            depth, tex = 256.0 * (1 - 0.72*s), wall2
            tx = int(s * 128) % 128; f = 0.62
        wall_h = int(128 * 160 / depth)              # 128-unit wall
        top = horizon - wall_h // 2
        for y in range(H):
            if y < top:                              # ceiling flat, dark
                px[x, y] = shade(PAL[flat[(y*2) % 64][x % 64]], 0.35)
            elif y < top + wall_h:
                ty = int((y - top) / wall_h * 128) % 128
                px[x, y] = shade(PAL[tex[ty][tx]], f)
            else:                                    # floor casting
                p = y - horizon; row_depth = 160.0 * 64 / max(p, 1)
                fx = int(W/2 + u * row_depth) % 64; fy = int(row_depth) % 64
                px[x, y] = shade(PAL[flat[fy][fx]], max(0.25, 1.0 - row_depth/420))
    # sprite billboard: 60 units tall standing on floor at depth ~150
    sh = int(60 * 160 / 150); sw = int(36 * 160 / 150)
    sx0, sy1 = W//2 - sw//2 + 52, horizon + int(64 * 160 / 150)
    for y in range(sh):
        for x in range(sw):
            tx, ty = x * 36 // sw, y * 60 // sh
            if salpha[ty][tx]:
                X, Y = sx0 + x, sy1 - sh + y
                if 0 <= X < W and 0 <= Y < H: px[X, Y] = PAL[spr[ty][tx]]
    im.resize((W*3, H*3), Image.NEAREST).save(OUT / "proof-room.png")

def contact_sheet():
    names = ["svptch01-quantized.png", "svtrim01-quantized.png", "svflor01-quantized.png",
             "svlma0-quantized.png", "svlmb0-quantized.png"]
    tiles = []
    for n in names:
        t = Image.open(OUT / n).convert("RGBA")
        bg = Image.new("RGBA", t.size, (24, 24, 28, 255)); bg.alpha_composite(t)
        tiles.append(bg.resize((t.width*3, t.height*3), Image.NEAREST))
    # flat shown 2x2 tiled to prove wrap
    fl = Image.open(OUT / "svflor01-quantized.png").convert("RGB")
    tiled = Image.new("RGB", (128, 128))
    for i in range(2):
        for j in range(2): tiled.paste(fl, (i*64, j*64))
    tiles.append(tiled.resize((384, 384), Image.NEAREST))
    W = sum(t.width for t in tiles) + 10 * (len(tiles)+1); H = max(t.height for t in tiles) + 20
    sheet = Image.new("RGB", (W, H), (16, 16, 20)); x = 10
    for t in tiles: sheet.paste(t.convert("RGB"), (x, 10)); x += t.width + 10
    sheet.save(OUT / "contact-sheet.png")

if __name__ == "__main__":
    main()
