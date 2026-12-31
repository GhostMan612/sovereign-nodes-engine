#!/usr/bin/env python3
"""Eyes checkpoints: join entry/mid/exit + reverse captures, contact
sheets, pixel confirmation of audit suspects, and the fix loop
(patch -> rebuild -> re-walk/re-shot -> close). Captures themselves
come from test-player `shots` (real renderer); this module plans
them from a builder plan, sheets them, and checks pixels. Nothing
here edits a plan in place or writes into a git repo."""
import copy, json, math, os, re, struct, sys, zlib
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import eyes_audit

def _guard_out(path, inputs=()):
    """Refuse writes into a git repo, onto an input (incl. hardlink),
    or over an existing file."""
    rp = os.path.realpath(path)
    d = os.path.dirname(rp)
    while True:
        if os.path.exists(os.path.join(d, ".git")):
            raise ValueError(f"refusing: {path} is inside a git repo")
        if os.path.dirname(d) == d: break
        d = os.path.dirname(d)
    for inp in inputs:
        if os.path.exists(inp) and os.path.exists(rp) and os.path.samefile(inp, rp):
            raise ValueError(f"refusing: {path} is the same file as {inp}")
        if os.path.realpath(inp) == rp:
            raise ValueError(f"refusing: {path} would overwrite {inp}")
    if os.path.exists(rp):
        raise ValueError(f"refusing: {path} already exists")
    return rp

def _angle(a, b):
    return round(math.degrees(math.atan2(b[1] - a[1], b[0] - a[0])) % 360, 1)

def _midpoint(route):
    segs = [(route[i], route[i + 1],
             math.dist(route[i], route[i + 1])) for i in range(len(route) - 1)]
    half = sum(s[2] for s in segs) / 2
    for a, b, d in segs:
        if d and half <= d:
            t = half / d
            return [round(a[0] + (b[0] - a[0]) * t, 1),
                    round(a[1] + (b[1] - a[1]) * t, 1)], _angle(a, b)
        half -= d
    return list(route[-1]), _angle(route[-2], route[-1])

def checkpoints(plan):
    """Per join: entry/mid/exit facing forward, plus the same three
    points facing back (reverse walk). Camera spec is test-player
    shots syntax TIC:X,Y,ANGLE=NAME with tic 1 (camera stands
    elsewhere; tic only picks the sim state)."""
    out = []
    for j in plan.get("joins", []):
        route = j.get("route") or []
        route = [pt for i, pt in enumerate(route)
                 if i == 0 or pt != route[i - 1]]
        if len(route) < 2:
            continue
        name = j.get("name", "join")
        safe = "".join(c if c.isalnum() or c in "_-" else "_" for c in name)
        # R77 eyes minor, R78 inset fix: short door-to-door
        # joins (8-40u routes, 16u slabs) put the old d/4
        # inset camera inside the closed door sector at
        # tic 1 -- every checkpoint frame was
        # black-over-void while the join itself was fine in
        # player context. Entry/exit cameras stand a true
        # minimum 48u from the route ends: inset 48u along
        # the route only when it is at least 144u (so
        # entry/mid/exit stay distinct), otherwise pulled
        # back a full 48u into the origin / destination
        # room along the end segment direction, facing the
        # join like the player approaching it. (R77's
        # inset-48 pull-back shrank toward 0 as total
        # approached 144 -- real 112u plans got ~10u.)
        # Mid stays at the route midpoint only when that is
        # >= 48u from both ends (total >= 96); on shorter
        # joins the midpoint is inside the door slab, so
        # mid moves to the entry-side safe point 24u before
        # the route start, between entry camera and door.
        total = sum(math.dist(route[i], route[i + 1])
                    for i in range(len(route) - 1))
        inset_dist = min(48.0, total / 3)
        def arc_point(dist):
            """Point at arc distance dist from route start;
            negative dist extends before the start, dist
            past total extends past the end."""
            if dist < 0:
                a, b = route[0], route[1]
                d = math.dist(a, b) or 1
                return [round(a[0] + (b[0] - a[0]) * dist / d, 1),
                        round(a[1] + (b[1] - a[1]) * dist / d, 1)]
            if dist > total:
                a, b = route[-2], route[-1]
                d = math.dist(a, b) or 1
                over = dist - total
                return [round(b[0] + (b[0] - a[0]) * over / d, 1),
                        round(b[1] + (b[1] - a[1]) * over / d, 1)]
            left = dist
            for i in range(len(route) - 1):
                d = math.dist(route[i], route[i + 1])
                if d and left <= d:
                    t = left / d
                    return [round(route[i][0] +
                                  (route[i + 1][0] - route[i][0]) * t, 1),
                            round(route[i][1] +
                                  (route[i + 1][1] - route[i][1]) * t, 1)]
                left -= d
            return list(route[-1])
        entry_dist = inset_dist if total >= 144 else -48.0
        exit_dist = (total - inset_dist if total >= 144
                     else total + 48.0)
        if total >= 96:
            mid, mid_ang = _midpoint(route)
        else:
            mid, mid_ang = arc_point(-24.0), _angle(route[0], route[1])
        pts = [("entry", arc_point(entry_dist),
                _angle(route[0], route[1])),
               ("mid", mid, mid_ang),
               ("exit", arc_point(exit_dist),
                _angle(route[-2], route[-1]))]
        for label, (x, y), ang in pts:
            out.append({"join": name, "at": label, "x": x, "y": y,
                        "angle": ang, "name": f"{safe}-{label}",
                        "shot": f"1:{x},{y},{ang}={safe}-{label}"})
            rev = {"entry": "reverse-exit", "mid": "reverse-mid",
                   "exit": "reverse-entry"}[label]
            rang = round((ang + 180) % 360, 1)
            out.append({"join": name, "at": rev, "x": x, "y": y,
                        "angle": rang, "name": f"{safe}-{rev}",
                        "shot": f"1:{x},{y},{rang}={safe}-{rev}"})
    names = [c["name"] for c in out]
    if len(set(names)) != len(names):
        raise ValueError("checkpoint name collision after sanitizing join names")
    return out

def _read_png(path):
    """Minimal PNG reader: 8-bit gray/RGB/RGBA, no interlace.
    Returns (w, h, rows of (r,g,b) tuples). Stdlib only, so CI
    without Pillow still proves sheet/confirm."""
    data = open(path, "rb").read()
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError(f"{path} is not a PNG")
    pos, idat, w, h, depth, ctype = 8, b"", 0, 0, 0, 0
    while pos < len(data):
        ln, typ = struct.unpack(">I4s", data[pos:pos + 8])
        chunk = data[pos + 8:pos + 8 + ln]
        if typ == b"IHDR":
            w, h, depth, ctype = struct.unpack(">IIBB", chunk[:10])
            if depth != 8 or ctype not in (0, 2, 6) or chunk[12]:
                raise ValueError(f"unsupported PNG depth={depth} type={ctype}")
        elif typ == b"IDAT":
            idat += chunk
        pos += 12 + ln
    ch = {0: 1, 2: 3, 6: 4}[ctype]
    raw, stride, rows, prev = zlib.decompress(idat), w * ch, [], bytearray(w * ch)
    for y in range(h):
        f = raw[y * (stride + 1)]
        line = bytearray(raw[y * (stride + 1) + 1:(y + 1) * (stride + 1)])
        for i in range(stride):
            a = line[i - ch] if i >= ch else 0
            b, c = prev[i], (prev[i - ch] if i >= ch else 0)
            if f == 1: line[i] = (line[i] + a) & 255
            elif f == 2: line[i] = (line[i] + b) & 255
            elif f == 3: line[i] = (line[i] + (a + b) // 2) & 255
            elif f == 4:
                pa, pb, pc = abs(b - c), abs(a - c), abs(a + b - 2 * c)
                line[i] = (line[i] + (a if pa <= pb and pa <= pc
                                      else b if pb <= pc else c)) & 255
        rows.append([(line[x * ch],) * 3 if ch == 1 else
                     tuple(line[x * ch:x * ch + 3]) for x in range(w)])
        prev = line
    return w, h, rows

def _write_png(path, w, h, rows):
    raw = b"".join(b"\x00" + b"".join(bytes(px) for px in row)
                   for row in rows)
    def chunk(typ, body):
        return (struct.pack(">I", len(body)) + typ + body +
                struct.pack(">I", zlib.crc32(typ + body) & 0xffffffff))
    open(path, "wb").write(
        b"\x89PNG\r\n\x1a\n" +
        chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 2, 0, 0, 0)) +
        chunk(b"IDAT", zlib.compress(raw)) + chunk(b"IEND", b""))

def contact_sheet(shots_dir, out_png, cols=6, thumb=(320, 180)):
    """Grid every PNG in shots_dir (sorted, nearest-neighbour
    thumbs, name order left-to-right) into one sheet. Returns
    the file names sheeted."""
    _guard_out(out_png, [os.path.join(shots_dir, f)
                         for f in os.listdir(shots_dir)])
    names = sorted(f for f in os.listdir(shots_dir)
                   if f.lower().endswith(".png")
                   and os.path.realpath(os.path.join(shots_dir, f))
                   != os.path.realpath(out_png))
    if not names:
        raise ValueError(f"no PNGs in {shots_dir}")
    tw, th = thumb
    rows_out = []
    for r in range(math.ceil(len(names) / cols)):
        band = [[(24, 24, 24)] * (cols * tw) for _ in range(th)]
        for c, name in enumerate(names[r * cols:(r + 1) * cols]):
            w, h, px = _read_png(os.path.join(shots_dir, name))
            for y in range(th):
                src = px[min(h - 1, y * h // th)]
                for x in range(tw):
                    band[y][c * tw + x] = src[min(w - 1, x * w // tw)]
        rows_out += band
    _write_png(out_png, cols * tw, len(rows_out), rows_out)
    return names

def pixel_stats(png):
    w, h, rows = _read_png(png)
    vals = [sum(px) / 3 for row in rows for px in row]
    mean = sum(vals) / len(vals)
    var = sum((v - mean) ** 2 for v in vals) / len(vals)
    return {"mean": round(mean, 1), "stdev": round(var ** 0.5, 1),
            "blank": var < 1.0}

def pixel_confirm(findings, shots_dir, plan=None):
    """Pixel evidence per suspect, bound to the exact expected
    checkpoint captures for that join (entry/mid/exit + reverse,
    from the plan when given). Incomplete sets, blank captures and
    prefix collisions are reported, never masked. Evidence, not
    verdict: confirm CLI still exits 1 while findings exist."""
    expected = {}
    if plan:
        for c in checkpoints(plan):
            expected.setdefault(c["join"], []).append(c["name"] + ".png")
    out = []
    for f in findings:
        safe = "".join(c if c.isalnum() or c in "_-" else "_"
                       for c in f["join"])
        want = expected.get(f["join"]) or [
            f"{safe}-{a}.png" for a in
            ("entry", "mid", "exit", "reverse-entry", "reverse-mid",
             "reverse-exit")]
        have = [n for n in want
                if os.path.isfile(os.path.join(shots_dir, n))]
        ev = {"finding": f, "shots": have,
              "missing": [n for n in want if n not in have]}
        if not have:
            ev["status"] = "no-pixels"
        elif ev["missing"]:
            ev["status"] = "incomplete-captures"
            ev["stats"] = [pixel_stats(os.path.join(shots_dir, n))
                           for n in have]
        else:
            stats = {n: pixel_stats(os.path.join(shots_dir, n))
                     for n in have}
            ev["stats"] = stats
            blank = [n for n, st in stats.items() if st["blank"]]
            if blank:
                ev["status"] = "blank-captures"
                ev["blank"] = blank
            elif f["kind"] == "JOIN-BRIGHT":
                fwd = [stats[n]["mean"] for n in have
                       if "reverse" not in n]
                ev["status"] = ("pixels-bright" if sorted(fwd)[len(fwd)//2] > 110
                                else "pixels-dark-suspect-downgraded")
            else:
                ev["status"] = "pixels-captured-eyes-confirm"
        out.append(ev)
    return out

def apply_patch(plan, ops):
    """Apply eyes_audit patch ops to a copy. Path joins.N.rooms.M.light
    style; refuses anything else. Original untouched."""
    fixed = copy.deepcopy(plan)
    for op in ops:
        if op.get("op") != "set" or not re.fullmatch(
                r"joins\.\d+\.(trips\.\d+\.special|rooms\.\d+\.light)",
                op.get("path", "")):
            raise ValueError(f"refusing non-eyes-audit op {op}")
        parts = op["path"].split(".")
        node = fixed
        for p in parts[:-1]:
            node = node[int(p)] if isinstance(node, list) else node[p]
        last = parts[-1]
        if isinstance(node, list):
            node[int(last)] = op["value"]
        else:
            node[last] = op["value"]
    return fixed

def fix_loop(plan, runner=None):
    """audit -> patch -> apply to copy -> re-audit. Returns report;
    runner(fixed_plan) optionally rebuilds + re-walks and returns
    (ok, detail); findings close only when re-audit is clean for
    their kind AND runner passes (or no runner: 'awaiting-rewalk')."""
    findings, ops = eyes_audit.audit(plan)
    fixed = apply_patch(plan, ops)
    remaining, _ = eyes_audit.audit(fixed)
    report = {"findings": findings, "patch_ops": ops,
              "remaining_after_patch": remaining, "fixed_plan": fixed}
    if runner is None:
        report["status"] = ("clean" if not findings else
                            "awaiting-rebuild-rewalk" if ops
                            else "work-order-needed")
    else:
        ok, detail = runner(fixed)
        report["rebuild_rewalk"] = {"ok": ok, "detail": detail}
        report["status"] = ("closed" if ok and not remaining
                            else "still-open")
    return report

def main(argv):
    if len(argv) < 3:
        print(__doc__); return 2
    cmd, plan_path = argv[1], argv[2]
    if cmd == "sheet" and len(argv) == 4:
        try:
            print(json.dumps(contact_sheet(argv[2], argv[3])))
        except (ValueError, OSError) as e:
            print(e); return 2
        return 0
    try:
        plan = json.load(open(plan_path))
    except (OSError, ValueError) as e:
        print(f"cannot read plan: {e}"); return 2
    if cmd == "checkpoints":
        cps = checkpoints(plan)
        print(json.dumps(cps, indent=1))
        print(" ".join(c["shot"] for c in cps), file=sys.stderr)
        return 0 if cps else 1
    if cmd == "sheet" and len(argv) in (4, 5):
        shots_dir, out_png = argv[-2], argv[-1]
        try:
            print(json.dumps(contact_sheet(shots_dir, out_png)))
        except ValueError as e:
            print(e); return 2
        return 0
    if cmd == "confirm" and len(argv) == 4:
        findings, _ = eyes_audit.audit(plan)
        print(json.dumps(pixel_confirm(findings, argv[3], plan), indent=1))
        return 1 if findings else 0
    if cmd == "fix-loop":
        out_plan = None
        if "--out-plan" in argv:
            i = argv.index("--out-plan")
            if i + 1 >= len(argv):
                print("--out-plan needs a path"); return 2
            out_plan = argv[i + 1]
            try:
                _guard_out(out_plan, [plan_path])
            except ValueError as e:
                print(e); return 2
        report = fix_loop(plan)
        fixed = report.pop("fixed_plan")
        if out_plan:
            json.dump(fixed, open(out_plan, "w"), indent=1)
            report["fixed_plan_path"] = out_plan
            m = fixed.get("output_map", "E9M1")
            specs = " ".join(c["shot"] for c in checkpoints(fixed))
            report["next"] = [
                f"python3 scripts/build_operation.py {out_plan} $DOOM_WAD $TEST_PLAYER_OUT/fixed.wad",
                f"bash tools/test-player/test-player.sh walk {m} $TEST_PLAYER_OUT/fixed.wad",
                f"bash tools/test-player/test-player.sh shots {m} $TEST_PLAYER_OUT/fixed.wad {specs}",
                f"python3 scripts/eyes_checkpoints.py confirm {out_plan} $TEST_PLAYER_OUT/{m}/shots"]
        print(json.dumps(report, indent=1))
        return 0 if report["status"] in ("clean", "closed") else 1
    print(__doc__); return 2

if __name__ == "__main__":
    sys.exit(main(sys.argv))
