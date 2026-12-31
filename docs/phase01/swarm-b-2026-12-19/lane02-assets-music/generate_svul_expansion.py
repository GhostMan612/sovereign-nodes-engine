#!/usr/bin/env python3
"""
Lane B2 (swarm-b, 19 Dec 2026) — SVUL expansion + original music.

Everything is original and procedural: art drawn from scratch in
palette-index space against the lane05 SVUL palette ramps (in-repo
original work, swarm-2026-12-18/lane05-assets), music composed from
authored scale/progression/pattern tables below. No commercial
payload, no traced art, no sampled or transcribed music.

Closes lane05/R2 gaps that are closable as data:
  - switch pair (SVULSW1A off / SVULSW1B on) + SWITCHES lump
  - animated conduit sequence SVULANM1..3 + ANIMATED lump
    (Boom-format lumps; this engine has no ANIMATED/SWITCHES parser
    yet and OP1 keeps them last-lump-wins — see README, untested
    in-engine)
  - sprite pulse frames C/D (SVULC0/SVULD0, completing A-D cycle)
  - sprite rotations 1-8 for frame A (SVULA1..SVULA8)
  - door, sky, second flat, HUD-bar patch
  - three original loopable MIDI music lumps for the MusicDeck
    tiers: D_SVUL01 calm / D_SVUL02 hard / D_SVUL03 boss
    (SMF format 1; engine MidiParser subset: tempo meta, program,
    control, note on/off; percussion on channel 9 -> internal 15)

Merge order contract: load AFTER lane05 svul-sample.wad. This PWAD
ships its own PLAYPAL/COLORMAP regenerated from the same ramps
(byte-identical to lane05's, asserted by the validator against the
manifest hash recorded here) and its own PNAMES/TEXTURE1 (engine
Graphics merge keeps each file's PNAMES with its TEXTURE1).
SVULA0/SVULB0 are NOT duplicated here.

Outputs (out/, git-ignored payload):
  svul-expansion.wad, manifest.json, contact-sheet.png,
  d_svul0{1,2,3}.mid (same bytes as the music lumps, for listening)
Deterministic: identical bytes across reruns (no RNG, no clock).
"""
import hashlib, json, struct
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parent
OUT = ROOT / "out"
OUT.mkdir(exist_ok=True)

# ------------------------------------------------------------- palette
# Same original ramps as lane05 (authored there); duplicated so this
# generator is self-contained. Validator pins the PLAYPAL hash.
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
for _name, _count, _lo, _hi in RAMPS:
    _start = len(PALETTE)
    for _i in range(_count):
        _tg = (_i / (_count - 1)) ** 1.15
        PALETTE.append(tuple(round(_lo[c] + (_hi[c] - _lo[c]) * _tg) for c in range(3)))
    FAMILY[_name] = (_start, _count)
while len(PALETTE) < 256:
    PALETTE.append((24, 24, 24))
PALETTE[248] = (255, 0, 255)  # reserved checker magenta, never in art
assert len(PALETTE) == 256

def idx(family, t):
    start, count = FAMILY[family]
    return start + max(0, min(count - 1, round(t * (count - 1))))

def hash2(x, y, seed=0):
    h = (x * 374761393 + y * 668265263 + seed * 974634211) & 0xFFFFFFFF
    h = (h ^ (h >> 13)) * 1274126177 & 0xFFFFFFFF
    return ((h ^ (h >> 16)) & 0xFFFF) / 65535.0

def surface(w, h, fn):
    return w, h, [[fn(x, y) for x in range(w)] for y in range(h)]

# ------------------------------------------------------------- patches
def basalt2(x, y):
    """Darker basalt variant (switch wall base), wraps X, period 64."""
    row_h, block_w = 16, 32
    row, off = y // row_h, (y // row_h % 2) * 16
    bx, by = (x + off) % block_w, y % row_h
    if by == 0 or bx == 0: return idx("slate", 0.05)
    if by == 1 or bx == 1: return idx("slate", 0.40)
    if by == row_h - 1 or bx == block_w - 1: return idx("slate", 0.12)
    base = 0.22 + 0.10 * hash2(((x + off) // block_w) + row * 7, row, 31)
    if bx in (20, 21) and by > 8 and hash2(row, 7) > 0.5:
        return idx("olive", 0.25 + 0.02 * by)  # moss weep, wrap-safe
    return idx("slate", base)

def door(x, y):
    """64x128 door slab: vertical ribs, centre diamond, amber sill."""
    if y >= 120: return idx("amber", 0.6 if y == 120 else 0.3)
    if x in (0, 63) or y == 0: return idx("slate", 0.08)
    dd = abs(x - 31.5) + abs(y - 52) * 0.8
    if dd < 9: return idx("node", 0.75)
    if dd < 13: return idx("amber", 0.55)
    if dd < 16: return idx("slate", 0.55)
    rib = x % 8
    if rib == 0: return idx("slate", 0.10)
    if rib == 1: return idx("brown", 0.55)
    if rib == 7: return idx("brown", 0.18)
    base = 0.34 + 0.10 * hash2(x // 8, y // 16, 41)
    if y % 32 == 31: return idx("slate", 0.12)  # panel seam
    return idx("brown", base)

def switch_plate(on):
    """64x64 switch plate patch; off=amber dim/down, on=node lit/up."""
    def px(x, y):
        if x in (0, 1, 62, 63) or y in (0, 1, 62, 63):
            return idx("rust", 0.5 if (x + y) % 2 else 0.36)
        if 24 <= x <= 39 and 14 <= y <= 49:  # lever slot
            if x in (24, 39) or y in (14, 49): return idx("slate", 0.6)
            lever_y = 18 if on else 38
            if lever_y <= y <= lever_y + 7 and 27 <= x <= 36:
                return idx("node", 0.95) if on else idx("amber", 0.7)
            return idx("slate", 0.07)
        dd = abs(x - 31.5) + abs(y - 8) * 1.2  # indicator diamond
        if dd < 4: return idx("node", 0.98) if on else idx("blood", 0.35)
        base = 0.30 + 0.08 * hash2(x // 4, y // 4, 43)
        if (x % 16 == 0) or (y % 16 == 0): return idx("slate", 0.14)
        return idx("slate", base)
    return px

def conduit(frame):
    """64x16 animated conduit; node pulse travels +x per frame."""
    def px(x, y):
        p = x % 16
        if y in (0, 15): return idx("slate", 0.10)
        if y in (1, 14): return idx("deepblue", 0.5)
        if 5 <= y <= 10:
            if y == 5: return idx("slate", 0.62)
            if y == 10: return idx("slate", 0.18)
            pulse = ((x - frame * 16) % 64)
            if pulse < 10: return idx("node", 0.95 - pulse * 0.06)
            if p == 0: return idx("slate", 0.22)
            return idx("deepblue", 0.42)
        return idx("amber", 0.72) if ((x + y) % 16) < 8 else idx("slate", 0.12)
    return px

def sky(seed):
    """64x128 sky slice: deepblue gradient, stars, node aurora band.
    Two seeds alternate in the 256-wide texture (star/ridge fields
    differ per slice); aurora is period-64 wrap-continuous."""
    def px(x, y):
        t = y / 127.0
        if y > 104:  # silhouette ridge
            ridge = 104 + int(10 * hash2((x + seed * 64) // 8, 3, 53))
            if y >= ridge: return idx("slate", 0.04)
        aur = abs(y - (30 + 12 * abs((x % 64) - 32) / 32.0))  # period-64, wrap-continuous
        if aur < 3 and (x + y) % 2 == 0: return idx("node", 0.55 - aur * 0.12)
        if hash2(x, y, 59 + seed) > 0.997: return idx("bone", 0.95)
        if hash2(x, y, 61 + seed) > 0.994: return idx("deepblue", 0.9)
        return idx("deepblue", 0.62 - 0.5 * t)
    return px

def hud_bar(x, y):
    """64x32 HUD/status bar patch: slate plate, node pips, amber rule."""
    if y in (0, 31): return idx("amber", 0.65)
    if y in (1, 30): return idx("slate", 0.55)
    if 6 <= y <= 12 and x % 8 in (2, 3, 4, 5):
        return idx("node", 0.8) if (x // 8) < 5 else idx("slate", 0.2)
    if 18 <= y <= 25 and 4 <= x <= 59:
        return idx("blood", 0.55) if x < 40 else idx("slate", 0.15)
    return idx("slate", 0.26 + 0.06 * hash2(x // 4, y // 4, 67))

PATCHES = {
    "SVULP004": surface(64, 128, door),
    "SVULP005": surface(64, 64, switch_plate(False)),
    "SVULP006": surface(64, 64, switch_plate(True)),
    "SVULP007": surface(64, 16, conduit(0)),
    "SVULP008": surface(64, 16, conduit(1)),
    "SVULP009": surface(64, 16, conduit(2)),
    "SVULP010": surface(64, 128, sky(0)),
    "SVULP011": surface(64, 128, sky(1)),
    "SVULP012": surface(64, 128, basalt2),
    "SVULP013": surface(64, 32, hud_bar),
}

def ceiling_flat(x, y):
    """64x64 ceiling flat: recessed panel + node cross, period 32."""
    cx, cy = x % 32, y % 32
    if cx in (0, 31) or cy in (0, 31): return idx("slate", 0.08)
    if cx in (1, 30) or cy in (1, 30): return idx("slate", 0.45)
    if cx in (15, 16) or cy in (15, 16):
        return idx("node", 0.7 if abs(cx - 15.5) + abs(cy - 15.5) < 6 else 0.3)
    return idx("slate", 0.18 + 0.06 * hash2(x // 4, y // 4, 71))

def hazard_flat(x, y):
    """64x64 hazard floor: amber chevrons on dark slate, period 16."""
    if (x + y) % 16 < 4: return idx("amber", 0.68)
    if (x + y) % 16 == 4: return idx("slate", 0.5)
    return idx("slate", 0.16 + 0.05 * hash2(x // 4, y // 4, 73))

FLATS = {
    "SVULFL02": surface(64, 64, ceiling_flat),
    "SVULFL03": surface(64, 64, hazard_flat),
}

# ------------------------------------------------------------- sprites
def obelisk(frame, rotation=0):
    """Node-obelisk, 48x72. frame in ABCD = pulse radius cycle
    (A dim .. C peak .. D decay, matching lane05 A/B radii 7.5/10.5);
    rotation 1-8 shifts the lit bevel + rune column around the shaft
    so the 8 views differ; 0 = lane05 front. Feet-anchor offsets."""
    core_r = {"A": 7.5, "B": 10.5, "C": 13.0, "D": 9.0}[frame]
    lit = {0: -1, 1: -1, 2: -0.4, 3: 0.2, 4: 0.8, 5: 1, 6: 0.8, 7: 0.2, 8: -0.4}[rotation]
    rune_x = {0: 0, 1: 0, 2: -5, 3: -8, 4: -5, 5: 0, 6: 5, 7: 8, 8: 5}[rotation]
    def px(x, y):
        cx = 23.5
        if 10 <= y <= 62:
            t = (y - 10) / 52.0
            half = 6 + 7 * t
            dx = abs(x - cx)
            dd = abs(x - cx) + abs(y - 34) * 0.62
            if dd < core_r * 0.45:
                return idx("node", 0.98 if frame in "BC" else 0.85)
            if dd < core_r:
                return idx("node", 0.6 if frame == "C" else 0.45)
            if dd < core_r + 2.0 and dx <= half:
                return idx("amber", 0.62)
            if dx <= half:
                if dx > half - 1.6: return idx("slate", 0.10)
                if rune_x and abs(x - (cx + rune_x)) < 1 and y % 6 in (2, 3):
                    return idx("node", 0.8)  # rune column, side views
                side = (x - cx) / max(1.0, half)  # -1 left .. 1 right
                shade = 0.42 - 0.22 * side * lit
                if y % 13 == 0: shade -= 0.14
                return idx("bone" if y % 26 < 13 else "slate", shade)
            halo = core_r + 7
            if dd < halo and (x + y) % 2 == 0 and hash2(x, y, 21) > 0.45:
                return idx("node", 0.35 if frame == "C" else 0.22)
            return None
        if 63 <= y <= 67:
            return idx("slate", 0.5 if y == 63 else 0.26) if 8 <= x <= 39 else None
        if 68 <= y <= 71:
            return idx("rust", 0.42 if y == 68 else 0.24) if 4 <= x <= 43 else None
        if y < 10:
            dd = abs(x - cx) + abs(y - 5) * 1.4
            if dd < 3.2: return idx("node", 0.98 if frame in "BC" else 0.75)
            if dd < 5.0 and (x + y) % 2 == 0: return idx("node", 0.4)
            return None
        return None
    return px

SPRITES = {"SVULC0": (surface(48, 72, obelisk("C")), 24, 72),
           "SVULD0": (surface(48, 72, obelisk("D")), 24, 72)}
for _r in range(1, 9):
    SPRITES[f"SVULA{_r}"] = (surface(48, 72, obelisk("A", _r)), 24, 72)

TEXTURES = {
    "SVULDOOR": (64, 128, [("SVULP004", 0, 0)]),
    "SVULSW1A": (64, 128, [("SVULP012", 0, 0), ("SVULP005", 0, 32)]),
    "SVULSW1B": (64, 128, [("SVULP012", 0, 0), ("SVULP006", 0, 32)]),
    "SVULANM1": (64, 128, [("SVULP012", 0, 0), ("SVULP007", 0, 56)]),
    "SVULANM2": (64, 128, [("SVULP012", 0, 0), ("SVULP008", 0, 56)]),
    "SVULANM3": (64, 128, [("SVULP012", 0, 0), ("SVULP009", 0, 56)]),
    "SVULSKY1": (256, 128, [("SVULP010", 0, 0), ("SVULP011", 64, 0),
                            ("SVULP010", 128, 0), ("SVULP011", 192, 0)]),
    "SVULHUD1": (64, 32, [("SVULP013", 0, 0)]),
}

def composite(tex):
    w, h, refs = tex
    rows = [[None] * w for _ in range(h)]
    for name, ox, oy in refs:
        pw, ph, prows = PATCHES[name]
        for y in range(ph):
            for x in range(pw):
                v, tx, ty = prows[y][x], ox + x, oy + y
                if v is not None and 0 <= tx < w and 0 <= ty < h:
                    rows[ty][tx] = v
    return w, h, rows

# ------------------------------------------------------------- music
# Original compositions. Authored tables: D-dorian / D-phrygian
# colour, 16-bar loops, patterns per deck tier. All notes end inside
# the loop; final bar resolves to tonic so the loop point is clean.
PPQ = 96            # ticks per quarter (SMF division)
BAR = PPQ * 4
BARS = 16
LOOP_TICKS = BAR * BARS
# Chord roots (MIDI) per bar + chord quality (semitone offsets).
# Calm: Dm9 - Bbmaj7 - Fmaj7 - A7sus colour, slow. Hard: Dm - Dm -
# Bb - A (phrygian bite). Boss: Dm pedal with Eb/Db neighbours.
TRACKS = {
    "D_SVUL01": dict(tier="calm", bpm=72, program={0: 88, 1: 46, 2: 38},
        roots=[50, 50, 46, 46, 53, 53, 45, 45, 50, 50, 46, 46, 53, 57, 45, 50],
        chord=[0, 3, 7, 14], arp_step=PPQ, bass_step=BAR // 2,
        arp_vel=52, bass_vel=64, pad_vel=40, drums=False, lead=False),
    "D_SVUL02": dict(tier="hard", bpm=132, program={0: 30, 1: 34, 2: 29},
        roots=[50, 50, 50, 46, 50, 50, 51, 45, 50, 50, 50, 46, 48, 46, 45, 50],
        chord=[0, 3, 7], arp_step=PPQ // 2, bass_step=PPQ // 2,
        arp_vel=84, bass_vel=96, pad_vel=0, drums=True, lead=True),
    "D_SVUL03": dict(tier="boss", bpm=152, program={0: 30, 1: 38, 2: 48},
        roots=[50, 50, 51, 50, 50, 50, 49, 45, 50, 50, 51, 53, 51, 49, 45, 50],
        chord=[0, 3, 6], arp_step=PPQ // 2, bass_step=PPQ // 2,
        arp_vel=96, bass_vel=110, pad_vel=56, drums=True, lead=True),
}
# Authored lead motif (scale degrees over root, 2-bar phrase, hard/boss).
LEAD = [(0, 12), (1, 15), (2, 14), (3, 12), (4, 10), (6, 12), (7, 19),
        (8, 17), (10, 15), (11, 14), (12, 12), (14, 10)]  # (8th-note slot, semis)

def compose(spec):
    """Returns {channel: [(tick, dur, note, vel)], ...} + programs.
    Channels: 0 arp/lead synth, 1 bass, 2 pad, 9 percussion."""
    notes = {0: [], 1: [], 2: [], 9: []}
    for bar in range(BARS):
        root = spec["roots"][bar]
        t0 = bar * BAR
        # bass: root pulse, octave lift on last step of even bars
        step = spec["bass_step"]
        for i, t in enumerate(range(t0, t0 + BAR, step)):
            lift = 12 if (i == BAR // step - 1 and bar % 2 == 1) else 0
            notes[1].append((t, step - 6, root - 12 + lift, spec["bass_vel"]))
        # arp: chord tones cycling, direction flips every 4 bars
        tones = [root + 12 + s for s in spec["chord"]]
        if (bar // 4) % 2: tones = tones[::-1]
        for i, t in enumerate(range(t0, t0 + BAR, spec["arp_step"])):
            notes[0].append((t, spec["arp_step"] - 8, tones[i % len(tones)], spec["arp_vel"]))
        # pad: whole-bar chord (calm/boss)
        if spec["pad_vel"]:
            for s in spec["chord"]:
                notes[2].append((t0, BAR - 12, root + s, spec["pad_vel"]))
        # lead motif on bars 4-11 (hard/boss), 2-bar phrase x4
        if spec["lead"] and 4 <= bar < 12 and bar % 2 == 0:
            for slot, semis in LEAD:
                notes[0].append((t0 + slot * (PPQ // 2), PPQ - 10,
                                 root + 12 + semis, 100))
        # drums: kick 36 / snare 38 / hat 42 (GM percussion map)
        if spec["drums"]:
            for beat in range(4):
                notes[9].append((t0 + beat * PPQ, 24, 36, 112))
                notes[9].append((t0 + beat * PPQ + PPQ // 2, 18, 42, 70))
            notes[9].append((t0 + PPQ, 24, 38, 104))
            notes[9].append((t0 + 3 * PPQ, 24, 38, 104))
            if bar % 4 == 3:
                for k in range(4):
                    notes[9].append((t0 + 3 * PPQ + k * (PPQ // 4), 16, 45 + k, 88))
    for ch in notes:
        notes[ch].sort()
        assert all(t + d <= LOOP_TICKS for t, d, _n, _v in notes[ch]), "note crosses loop"
    return notes

def vlq(n):
    out = [n & 0x7F]
    n >>= 7
    while n:
        out.append(0x80 | (n & 0x7F)); n >>= 7
    return bytes(reversed(out))

def smf(spec, notes):
    """SMF format 1: track0 tempo/name, then one track per channel.
    Only the engine MidiParser subset: meta 0x51/0x03/0x2F, program,
    control (volume/pan), note on/off. No running status (explicit
    status every event — simplest correct form)."""
    def track(events):
        body, last = bytearray(), 0
        for tick, data in sorted(events, key=lambda e: (e[0], e[1])):
            body += vlq(tick - last) + data
            last = tick
        body += vlq(0) + b"\xff\x2f\x00"
        return b"MTrk" + struct.pack(">I", len(body)) + bytes(body)
    us = round(60_000_000 / spec["bpm"])
    name = f"SVUL {spec['tier']} (original)".encode()
    tracks = [track([(0, b"\xff\x03" + vlq(len(name)) + name),
                     (0, b"\xff\x51\x03" + us.to_bytes(3, "big"))])]
    for ch in sorted(notes):
        if not notes[ch]:
            continue
        ev = []
        if ch != 9:
            ev.append((0, bytes([0xC0 | ch, spec["program"][ch]])))
            ev.append((0, bytes([0xB0 | ch, 7, 100])))          # volume
            ev.append((0, bytes([0xB0 | ch, 10, 64])))          # pan centre
        for t, d, note, vel in notes[ch]:
            ev.append((t, bytes([0x90 | ch, note, vel])))
            ev.append((t + d, bytes([0x80 | ch, note, 0])))
        tracks.append(track(ev))
    header = b"MThd" + struct.pack(">IHHH", 6, 1, len(tracks), PPQ)
    return header + b"".join(tracks)

MUSIC = {}
for _name, _spec in TRACKS.items():
    _notes = compose(_spec)
    MUSIC[_name] = (_spec, _notes, smf(_spec, _notes))

# ------------------------------------------------------------- encoders
def encode_picture(surf, left=0, top=0):
    w, h, rows = surf
    assert h <= 254
    cols = []
    for x in range(w):
        posts, y = [], 0
        while y < h:
            if rows[y][x] is None:
                y += 1; continue
            y0 = y
            while y < h and rows[y][x] is not None:
                y += 1
            posts.append((y0, [rows[yy][x] for yy in range(y0, y)]))
        buf = bytearray()
        for td, pixels in posts:
            assert td < 255 and len(pixels) < 255
            buf += bytes([td, len(pixels), 0]) + bytes(pixels) + b"\x00"
        buf.append(0xFF)
        cols.append(bytes(buf))
    header = struct.pack("<hhhh", w, h, left, top)
    offsets, pos = [], 8 + 4 * w
    for c in cols:
        offsets.append(pos); pos += len(c)
    return header + b"".join(struct.pack("<I", o) for o in offsets) + b"".join(cols)

def name8(name):
    b = name.encode("ascii")
    assert 1 <= len(b) <= 8 and name == name.upper()
    return b.ljust(8, b"\x00")

def build_playpal():
    out = bytearray()
    for p in range(14):
        for r, g, b in PALETTE:
            if p == 0: out += bytes([r, g, b])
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
        if i == 248: continue
        d = 0.30 * (r - rgb[0]) ** 2 + 0.59 * (g - rgb[1]) ** 2 + 0.11 * (b - rgb[2]) ** 2
        if d < bd: best, bd = i, d
    return best

def build_colormap():
    out = bytearray()
    for level in range(32):
        f = 1.0 - level / 31 * 0.92
        for r, g, b in PALETTE:
            out.append(nearest_index((r * f, g * f, b * f)))
    for r, g, b in PALETTE:
        lum = (0.30 * r + 0.59 * g + 0.11 * b) / 255
        out.append(idx("bone", 1 - lum))
    out += bytes(range(256))
    assert len(out) == 34 * 256
    return bytes(out)

def build_animated():
    """Boom ANIMATED: [type byte 1=texture][9B last][9B first]
    [int32 tics/frame]... terminated 0xFF. Sequence SVULANM1..3."""
    e = bytes([1]) + b"SVULANM3\x00" + b"SVULANM1\x00" + struct.pack("<i", 8)
    return e + b"\xff"

def build_switches():
    """Boom SWITCHES: [9B off][9B on][int16 episode]... episode 0 ends.
    Episode 1 = any (Boom convention: 1/2/3 gate by game episode;
    integrator to confirm against target parser — none in-engine)."""
    return b"SVULSW1A\x00" + b"SVULSW1B\x00" + struct.pack("<h", 1) + b"\x00" * 20

def build_wad():
    pnames = list(PATCHES)
    pnames_lump = struct.pack("<i", len(pnames)) + b"".join(name8(n) for n in pnames)
    entries = []
    for tname, (w, h, refs) in TEXTURES.items():
        e = name8(tname) + struct.pack("<ihhih", 0, w, h, 0, len(refs))
        for pname, ox, oy in refs:
            e += struct.pack("<hhhhh", ox, oy, pnames.index(pname), 1, 0)
        entries.append(e)
    texture1 = struct.pack("<i", len(entries))
    pos = 4 + 4 * len(entries)
    for e in entries:
        texture1 += struct.pack("<i", pos); pos += len(e)
    texture1 += b"".join(entries)

    lumps = [("PLAYPAL", build_playpal()), ("COLORMAP", build_colormap()),
             ("PNAMES", pnames_lump), ("TEXTURE1", texture1),
             ("ANIMATED", build_animated()), ("SWITCHES", build_switches()),
             ("P_START", b"")]
    lumps += [(n, encode_picture(s)) for n, s in PATCHES.items()]
    lumps += [("P_END", b""), ("F_START", b"")]
    lumps += [(n, bytes(v for row in s[2] for v in row)) for n, s in FLATS.items()]
    lumps += [("F_END", b""), ("S_START", b"")]
    lumps += [(n, encode_picture(s, lo, to)) for n, (s, lo, to) in SPRITES.items()]
    lumps += [("S_END", b"")]
    lumps += [(n, data) for n, (_s, _n, data) in MUSIC.items()]

    body, directory, offset = bytearray(), bytearray(), 12
    for name, data in lumps:
        directory += struct.pack("<ii", offset, len(data)) + name8(name)
        body += data; offset += len(data)
    wad = b"PWAD" + struct.pack("<ii", len(lumps), offset) + bytes(body) + bytes(directory)
    return wad, lumps

# ------------------------------------------------------------- previews
def to_image(surf, scale=1, bg=(16, 16, 20)):
    w, h, rows = surf
    img = Image.new("RGB", (w, h), bg)
    px = img.load()
    for y in range(h):
        for x in range(w):
            if rows[y][x] is not None:
                px[x, y] = PALETTE[rows[y][x]]
    return img.resize((w * scale, h * scale), Image.NEAREST) if scale > 1 else img

def surf_stats(surf):
    w, h, rows = surf
    vals = [v for row in rows for v in row if v is not None]
    return {"w": w, "h": h, "coverage": round(len(vals) / (w * h), 4),
            "indices_used": len(set(vals)),
            "uses_248": 248 in vals, "uses_255": 255 in vals,
            "sha256_indexed": hashlib.sha256(
                bytes(255 if v is None else v for row in rows for v in row)).hexdigest()}

def main():
    wad, lumps = build_wad()
    (OUT / "svul-expansion.wad").write_bytes(wad)
    lump_map = dict(lumps)
    manifest = {
        "wad": "svul-expansion.wad", "wad_bytes": len(wad),
        "wad_sha256": hashlib.sha256(wad).hexdigest(),
        "lump_order": [n for n, _ in lumps],
        "playpal_sha256": hashlib.sha256(lump_map["PLAYPAL"]).hexdigest(),
        "colormap_sha256": hashlib.sha256(lump_map["COLORMAP"]).hexdigest(),
        "merge_order": "after lane05 svul-sample.wad",
        "assets": {}, "music": {},
    }
    for name, surf in PATCHES.items():
        manifest["assets"][name] = {"kind": "patch", **surf_stats(surf)}
    for name, surf in FLATS.items():
        manifest["assets"][name] = {"kind": "flat", "lump_bytes": len(lump_map[name]),
                                    **surf_stats(surf)}
    for name, (surf, lo, to) in SPRITES.items():
        manifest["assets"][name] = {"kind": "sprite", "left_offset": lo,
                                    "top_offset": to, **surf_stats(surf)}
    for name, tex in TEXTURES.items():
        manifest["assets"][name] = {"kind": "texture",
            "patches": [list(r) for r in tex[2]], **surf_stats(composite(tex))}
    for name, (spec, notes, data) in MUSIC.items():
        (OUT / f"{name.lower()}.mid").write_bytes(data)
        manifest["music"][name] = {
            "tier": spec["tier"], "bpm": spec["bpm"], "bars": BARS,
            "ppq": PPQ, "loop_ticks": LOOP_TICKS,
            "duration_seconds": round(LOOP_TICKS / PPQ * 60 / spec["bpm"], 3),
            "bytes": len(data), "sha256": hashlib.sha256(data).hexdigest(),
            "notes_per_channel": {str(c): len(v) for c, v in notes.items() if v},
            "programs": {str(c): p for c, p in spec["program"].items() if notes.get(c)},
        }
    sheet = Image.new("RGB", (1024, 640), (14, 14, 18))
    sheet.paste(to_image(composite(TEXTURES["SVULDOOR"]), 2), (16, 16))
    sheet.paste(to_image(composite(TEXTURES["SVULSW1A"]), 2), (160, 16))
    sheet.paste(to_image(composite(TEXTURES["SVULSW1B"]), 2), (304, 16))
    for i, t in enumerate(("SVULANM1", "SVULANM2", "SVULANM3")):
        sheet.paste(to_image(composite(TEXTURES[t]), 2), (448 + i * 144, 16))
    sheet.paste(to_image(composite(TEXTURES["SVULSKY1"]), 1), (16, 288))
    sheet.paste(to_image(FLATS["SVULFL02"], 2), (288, 288))
    sheet.paste(to_image(FLATS["SVULFL03"], 2), (432, 288))
    sheet.paste(to_image(composite(TEXTURES["SVULHUD1"]), 2), (576, 288))
    for i, n in enumerate(("SVULC0", "SVULD0", "SVULA1", "SVULA3", "SVULA5", "SVULA7")):
        sheet.paste(to_image(SPRITES[n][0], 2), (16 + i * 112, 440))
    sheet.save(OUT / "contact-sheet.png")
    (OUT / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n")
    print(json.dumps({"wad_bytes": len(wad), "wad_sha256": manifest["wad_sha256"],
                      "lumps": len(lumps),
                      "music": {k: v["bytes"] for k, v in manifest["music"].items()}},
                     indent=2))

if __name__ == "__main__":
    main()
