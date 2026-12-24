#!/usr/bin/env python3
"""Eyes checkpoints: join entry/mid/exit + reverse captures, contact
sheets, pixel confirmation of audit suspects, and the fix loop
(patch -> rebuild -> re-walk/re-shot -> close). Captures themselves
come from test-player `shots` (real renderer); this module plans
them from a builder plan, sheets them, and checks pixels. Nothing
here edits a plan in place or writes into a git repo."""
import copy, json, math, os, re, sys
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
        mid, mid_ang = _midpoint(route)
        # stand inside the join, not on the door line / in the
        # origin map: inset entry/exit along the route
        def inset(a, b):
            d = math.dist(a, b); t = min(48, d / 4) / d if d else 0
            return [round(a[0] + (b[0] - a[0]) * t, 1),
                    round(a[1] + (b[1] - a[1]) * t, 1)]
        pts = [("entry", inset(route[0], route[1]),
                _angle(route[0], route[1])),
               ("mid", mid, mid_ang),
               ("exit", inset(route[-1], route[-2]),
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

def contact_sheet(shots_dir, out_png, cols=6, thumb=(320, 180)):
    """Grid every PNG in shots_dir (sorted) into one sheet. Returns
    the file names sheeted. Needs Pillow (viewer already does)."""
    from PIL import Image, ImageDraw
    _guard_out(out_png, [os.path.join(shots_dir, f)
                         for f in os.listdir(shots_dir)])
    names = sorted(f for f in os.listdir(shots_dir)
                   if f.lower().endswith(".png")
                   and os.path.realpath(os.path.join(shots_dir, f))
                   != os.path.realpath(out_png))
    if not names:
        raise ValueError(f"no PNGs in {shots_dir}")
    rows = math.ceil(len(names) / cols)
    sheet = Image.new("RGB", (cols * thumb[0], rows * (thumb[1] + 16)),
                      (24, 24, 24))
    draw = ImageDraw.Draw(sheet)
    for i, name in enumerate(names):
        im = Image.open(os.path.join(shots_dir, name)).convert("RGB")
        im.thumbnail(thumb)
        x, y = (i % cols) * thumb[0], (i // cols) * (thumb[1] + 16)
        sheet.paste(im, (x, y))
        draw.text((x + 4, y + thumb[1] + 2), name, fill=(255, 255, 0))
    sheet.save(out_png)
    return names

def pixel_stats(png):
    from PIL import Image
    im = Image.open(png).convert("L")
    px = list(im.getdata())
    mean = sum(px) / len(px)
    var = sum((p - mean) ** 2 for p in px) / len(px)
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
