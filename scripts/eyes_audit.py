#!/usr/bin/env python3
"""Eyes audit: defect detectors over a build_operation plan.
Findings are suspects for eyes/walk to confirm. --patch emits
fix-on-spot ops (never edits in place); --work-order emits a WO."""
import json, os, sys

def audit(plan):
    findings, patch = [], []
    for ji, j in enumerate(plan.get("joins", [])):
        name = j.get("name", f"join{ji}")
        for ti, t in enumerate(j.get("trips") or []):
            if t.get("special") == 107:
                findings.append({"kind": "SOFTLOCK-REVERSE", "join": name,
                    "detail": f"trip {ti} special 107 close-stay seals behind reverse player"})
                patch.append({"op": "set", "path": f"joins.{ji}.trips.{ti}.special", "value": 106})
        if not j.get("things"):
            findings.append({"kind": "JOIN-EMPTY", "join": name,
                "detail": "no monsters/items in join room/corridor"})
        styles = plan.get("styles") or {}
        style = dict(styles.get("default") or {}, **(styles.get(j.get("style", "default")) or {}))
        for ri, r in enumerate(j.get("rooms") or []):
            light = r.get("light", style.get("light"))
            if light and light > 176 and "lamp" not in r.get("id", "") and r.get("id") != "outer":
                findings.append({"kind": "JOIN-BRIGHT", "join": name,
                    "detail": f"room {r.get('id')} light {light} > 176"})
                patch.append({"op": "set", "path": f"joins.{ji}.rooms.{ri}.light", "value": 160})
        for fi, f in enumerate(j.get("faces") or []):
            x = f.get("x", 0)
            if x % 8:
                findings.append({"kind": "FACE-OFFGRID", "join": name,
                    "detail": f"face {fi} x={x} not multiple of 8 (misalignment suspect)"})
    return findings, patch

def main(argv):
    if len(argv) < 2:
        print(__doc__); return 2
    outs = []
    for flag in ("--patch", "--work-order"):
        if flag in argv:
            i = argv.index(flag)
            if i + 1 >= len(argv):
                print(f"{flag} needs a path"); return 2
            outs.append(os.path.realpath(argv[i + 1]))
    if os.path.realpath(argv[1]) in outs or len(set(outs)) != len(outs):
        print("refusing: output path would overwrite the plan or another output"); return 2
    try:
        with open(argv[1]) as fh:
            plan = json.load(fh)
    except (OSError, ValueError) as e:
        print(f"cannot read plan: {e}"); return 2
    findings, patch = audit(plan)
    print(json.dumps({"findings": findings, "patch_ops": patch}, indent=1))
    if "--patch" in argv:
        json.dump(patch, open(argv[argv.index("--patch") + 1], "w"), indent=1)
    if "--work-order" in argv:
        wo = ["# Work order: eyes audit findings", ""]
        wo += [f"- [{f['kind']}] {f['join']}: {f['detail']}" for f in findings] or ["- none"]
        wo += ["", "Fix-on-spot ops are in the patch file; the rest needs placement/alignment judgement, then re-walk + checkpoint shots to close."]
        open(argv[argv.index("--work-order") + 1], "w").write("\n".join(wo) + "\n")
    return 1 if findings else 0

if __name__ == "__main__":
    sys.exit(main(sys.argv))
