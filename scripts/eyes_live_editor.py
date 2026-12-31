#!/usr/bin/env python3
"""Live mapcam editor session: drive the R59 eyes_editor ops from a
camera, instead of one CLI invocation per op. Plan JSON stays the
document; the session holds the working plan copy, camera, ops log
and redo stack in memory. Nothing is written until `save`, which
uses the eyes_editor guarded pair write (new files outside git,
O_EXCL, rollback) -- never in place, WAD never edited.

Used two ways:
  * mapcam (tools/test-player/viewer/mapcam.py) imports LiveSession
    and exposes snap/place/things/joins/walkhere/ops beside its
    camera commands, rebuilding the scene after each placement.
  * standalone REPL / scripted session, stdlib only:
      python3 scripts/eyes_live_editor.py PLAN [--grid N]
          [--min-separation D] [--script FILE]
    Commands come from --script or stdin, one per line; each prints
    one JSON result line. Exit 0 ok, 1 a command was refused,
    2 usage/unreadable plan.

Commands:
  at X Y ANGLE | go N | side N | turn DEG   move the camera
  snap [X Y]                                snapped camera/point
  joins                                     joins + thing counts
  things [JOIN]                             things in a join
  place TYPE [join=NAME] [at=X,Y] [angle=A] [flags=F]
        place at the snapped camera point in the nearest join
        (route distance) unless join=/at= say otherwise
  undo | redo                               ops-log undo/redo,
        divergence-checked by eyes_editor
  ops                                       the ops log
  walkhere [NAME]                           walk-from-here commands
  audit                                     eyes_audit findings
  save PLAN_OUT OPS_OUT                     guarded pair write
  help | quit
"""
import copy, json, math, os, re, shlex, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import eyes_editor as ee

HELP = __doc__.split("Commands:\n", 1)[1].strip()


def _finite_coord(c):
    if isinstance(c, bool) or not isinstance(c, (int, float)):
        return False
    if isinstance(c, int):
        return c.bit_length() < 63
    return math.isfinite(c)

def _route_distance(route, x, y):
    """Distance from (x, y) to a join route polyline. No route =
    infinitely far; a malformed route refuses (never silently
    dropped points fabricating segments, never OverflowError on
    huge ints). One point = distance to that point."""
    if route is None:
        return math.inf
    if not isinstance(route, list):
        raise ValueError(f"join route must be a list, got {route!r}")
    pts = []
    for p in route:
        if not isinstance(p, (list, tuple)) or len(p) != 2 or not all(
                _finite_coord(c) for c in p):
            raise ValueError(f"join route point malformed: {p!r}")
        pts.append((float(p[0]), float(p[1])))
    if not pts:
        return math.inf
    if len(pts) == 1:
        return math.hypot(pts[0][0] - x, pts[0][1] - y) if all(abs(v) < 1e150 for v in (*pts[0], x, y)) else math.dist((pts[0][0]/2, pts[0][1]/2), (x/2, y/2)) * 2
    # Scale down first: finite-but-huge coords (1e308) overflow
    # segment squares to inf and pick the wrong join.
    scale = max([1.0, abs(x), abs(y)]
                + [abs(c) for pt in pts for c in pt])
    qx, qy = x / scale, y / scale
    best = math.inf
    for (ax, ay), (bx, by) in zip(pts, pts[1:]):
        ax, ay, bx, by = ax / scale, ay / scale, bx / scale, by / scale
        dx, dy = bx - ax, by - ay
        seg = dx * dx + dy * dy
        t = 0.0 if seg == 0 else max(0.0, min(1.0,
            ((qx - ax) * dx + (qy - ay) * dy) / seg))
        best = min(best, math.dist((ax + t * dx, ay + t * dy),
                                   (qx, qy)))
    return best * scale


class LiveSession:
    """One live editing session over a working copy of a plan."""

    def __init__(self, plan, grid=ee.DEFAULT_GRID,
                 min_separation=ee.DEFAULT_MIN_SEPARATION,
                 plan_path="PLAN.json"):
        ee._check_grid(grid)
        if isinstance(min_separation, bool) or not isinstance(
                min_separation, (int, float)) \
                or not math.isfinite(min_separation) \
                or min_separation < 0:
            raise ValueError("min-separation must be a number >= 0, "
                             f"got {min_separation!r}")
        ee._check_plan(plan)
        self.plan = copy.deepcopy(plan)
        self.grid = grid
        self.min_separation = min_separation
        self.plan_path = plan_path
        self.cam = [0.0, 0.0, 0.0]      # x, y, angle degrees
        self.log = ee.new_ops_log()
        self.redo_stack = []

    # -- camera ----------------------------------------------------
    def _num(self, v, what):
        if isinstance(v, str) and not re.fullmatch(
                r"[+-]?(\d+(\.\d*)?|\.\d+)([eE][+-]?\d+)?", v):
            raise ValueError(f"{what} must be a number, got {v!r}")
        try:
            n = float(v)
        except (TypeError, ValueError):
            raise ValueError(f"{what} must be a number, got {v!r}")
        if not math.isfinite(n):
            raise ValueError(f"{what} must be finite, got {v!r}")
        return n

    def _int(self, v, what):
        if isinstance(v, str) and not re.fullmatch(r"[+-]?\d+", v):
            raise ValueError(f"{what} must be an integer, got {v!r}")
        n = self._num(v, what)
        if n != int(n):
            raise ValueError(f"{what} must be an integer, got {v!r}")
        return int(n)

    def nearest_join(self, x=None, y=None):
        """Index of the join whose route passes nearest the point
        (default: camera). Ties go to the earlier join."""
        if x is None:
            x, y = self.cam[0], self.cam[1]
        # Compare in a common scale: true distances can overflow
        # float (routes near -1e308, point near 1e308) while the
        # nearer join is still well-defined.
        scale = max([1.0, abs(x), abs(y)] + [
            abs(c) for j in self.plan["joins"]
            for pt in (j.get("route") or []) if isinstance(pt, (list, tuple))
            for c in pt if _finite_coord(c)])
        best, best_d = None, math.inf
        for i, j in enumerate(self.plan["joins"]):
            route = j.get("route")
            scaled = None if route is None else [
                [c / scale for c in pt] if isinstance(pt, (list, tuple))
                and len(pt) == 2 and all(_finite_coord(c) for c in pt)
                else pt for pt in route] if isinstance(route, list) else route
            d = _route_distance(scaled, x / scale, y / scale)
            if d < best_d:
                best, best_d = i, d
        if best is None or best_d == math.inf:
            raise ValueError("no join has a usable route; "
                             "name one with join=NAME")
        return best

    # -- ops -------------------------------------------------------
    def place(self, thing_type, join=None, at=None, angle=None,
              flags=None):
        """Place a thing live: snapped, duplicate/overlap-guarded,
        appended to the ops log; clears the redo stack."""
        if at is None:
            at = [self.cam[0], self.cam[1]]
        if join is None:
            join = self.nearest_join(at[0], at[1])
        thing = {"type": thing_type, "at": list(at)}
        if angle is not None:
            thing["angle"] = angle
        if flags is not None:
            thing["flags"] = flags
        # The log must still describe the working plan (mapcam's own
        # undo / set / json edits can diverge it); refuse, never
        # append an op onto a plan the log no longer unwinds from.
        if self.log["ops"]:
            ee.check_log_matches_plan(self.plan, self.log)
        new, op = ee.place_thing(self.plan, join, thing, self.grid,
                                 self.min_separation)
        log = ee.check_ops_log(ee.new_ops_log(self.log["ops"] + [op]))
        self.plan, self.log = new, log
        self.redo_stack = []
        return {"placed": copy.deepcopy(op["thing"]), "join": op["join"],
                "join_index": op["join_index"], "index": op["index"],
                "ops": len(log["ops"])}

    def undo(self):
        new, shorter, op = ee.undo(self.plan, self.log)
        self.plan, self.log = new, shorter
        self.redo_stack.append(op)
        return {"undone": copy.deepcopy(op), "ops": len(shorter["ops"]),
                "redo": len(self.redo_stack)}

    def redo(self):
        if not self.redo_stack:
            raise ValueError("nothing to redo")
        op = self.redo_stack[-1]
        if self.log["ops"]:
            ee.check_log_matches_plan(self.plan, self.log)
        new = ee.apply_op(self.plan, op)
        log = ee.check_ops_log(ee.new_ops_log(self.log["ops"] + [op]))
        self.plan, self.log = new, log
        self.redo_stack.pop()
        return {"redone": copy.deepcopy(op), "ops": len(log["ops"]),
                "redo": len(self.redo_stack)}

    def walk_here(self, name="here"):
        return ee.walk_from_here(self.plan, self.cam[0], self.cam[1],
                                 self.cam[2], self.grid,
                                 plan_path=self.plan_path, name=name)

    def audit(self):
        import eyes_audit
        ee._check_plan(self.plan)
        try:
            findings, patch = eyes_audit.audit(self.plan)
        except (AttributeError, TypeError, KeyError,
                OverflowError) as e:
            raise ValueError(f"plan malformed for audit: {e}")
        return {"findings": findings, "patch": patch,
                "clean": not findings}

    def sync_plan(self, plan, cam=None):
        """Adopt an externally edited plan (mapcam set/room/json/
        undo) as the working document, validated first. The ops
        log is kept; divergence is refused at the next place/save,
        never silently normalized."""
        ee._check_plan(plan)
        if cam is not None and (len(cam) != 3
                                or not all(_finite_coord(c)
                                           for c in cam)):
            raise ValueError(f"camera malformed: {cam!r}")
        self.plan = copy.deepcopy(plan)
        if cam is not None:
            self.cam = [float(cam[0]), float(cam[1]),
                        float(cam[2]) % 360]

    def snapshot_log(self):
        return (copy.deepcopy(self.log),
                copy.deepcopy(self.redo_stack))

    def restore_log(self, snap, keep_redo=False):
        log, redo = snap
        self.log = ee.check_ops_log(copy.deepcopy(log))
        if not keep_redo:
            self.redo_stack = copy.deepcopy(redo)

    def save(self, plan_out, ops_out):
        ee._check_plan(self.plan)
        ee.check_ops_log(self.log)
        if self.log["ops"]:
            ee.check_log_matches_plan(self.plan, self.log)
        ee._write_guarded([(plan_out, self.plan), (ops_out, self.log)],
                          [self.plan_path])
        return {"saved_plan": plan_out, "saved_ops": ops_out,
                "ops": len(self.log["ops"])}

    # -- command line ----------------------------------------------
    def run_command(self, line):
        """Run one command; returns a JSON-able result dict.
        Refusals raise ValueError; the caller decides exit codes."""
        try:
            w = shlex.split(line)
        except ValueError as e:
            raise ValueError(f"unparseable command: {e}")
        if not w:
            return {"ok": True, "empty": True}
        c, r = w[0], w[1:]
        kv = {}
        for z in r:
            if "=" in z:
                k, v = z.split("=", 1)
                if k in kv:
                    raise ValueError(f"duplicate {k}= in {line!r}")
                kv[k] = v
        plain = [z for z in r if "=" not in z]

        def no_kv(allowed=()):
            extra = set(kv) - set(allowed)
            if extra:
                raise ValueError(f"{c}: unknown {sorted(extra)}= "
                                 f"(allowed: {sorted(allowed)})")

        def arity(n, usage):
            if len(plain) != n:
                raise ValueError(f"usage: {usage}")

        if c == "at":
            no_kv(); arity(3, "at X Y ANGLE")
            self.cam = [self._num(plain[0], "x"),
                        self._num(plain[1], "y"),
                        self._num(plain[2], "angle") % 360]
            return {"cam": self.cam}
        if c in ("go", "side"):
            no_kv(); arity(1, f"{c} N")
            n = self._num(plain[0], "distance")
            t = math.radians(self.cam[2])
            dx, dy = (math.cos(t), math.sin(t)) if c == "go" \
                else (math.sin(t), -math.cos(t))
            nx, ny = self.cam[0] + n * dx, self.cam[1] + n * dy
            if not (math.isfinite(nx) and math.isfinite(ny)):
                raise ValueError("camera overflowed; move refused")
            self.cam[0], self.cam[1] = nx, ny
            return {"cam": self.cam}
        if c == "turn":
            no_kv(); arity(1, "turn DEG")
            self.cam[2] = (self.cam[2]
                           + self._num(plain[0], "degrees")) % 360
            return {"cam": self.cam}
        if c == "snap":
            no_kv()
            if plain:
                arity(2, "snap [X Y]")
                x, y = self._num(plain[0], "x"), self._num(plain[1], "y")
            else:
                x, y = self.cam[0], self.cam[1]
            snapped = ee.snap_point(x, y, self.grid)
            if not all(-32768 <= v <= 32767 for v in snapped):
                raise ValueError(f"snapped {snapped} outside "
                                 f"int16 map range")
            return {"input": [x, y], "grid": self.grid,
                    "snapped": snapped}
        if c == "joins":
            no_kv(); arity(0, "joins"); ee._check_plan(self.plan)
            return {"joins": [
                {"index": i, "name": j.get("name"),
                 "things": len(j.get("things") or [])}
                for i, j in enumerate(self.plan["joins"])]}
        if c == "things":
            no_kv()
            if len(plain) > 1:
                raise ValueError("usage: things [JOIN]")
            ee._check_plan(self.plan)
            ji = ee._join_index(self.plan, plain[0]) if plain \
                else self.nearest_join()
            j = self.plan["joins"][ji]
            return {"join": j.get("name"), "join_index": ji,
                    "things": copy.deepcopy(j.get("things") or [])}
        if c == "place":
            no_kv(("join", "at", "angle", "flags"))
            arity(1, "place TYPE [join=NAME] [at=X,Y] "
                     "[angle=A] [flags=F]")
            at = None
            if "at" in kv:
                parts = kv["at"].split(",")
                if len(parts) != 2:
                    raise ValueError(f"at must be X,Y, got {kv['at']!r}")
                at = [self._num(parts[0], "at x"),
                      self._num(parts[1], "at y")]
            return self.place(
                self._int(plain[0], "thing type"),
                join=kv.get("join"), at=at,
                angle=self._int(kv["angle"], "angle")
                if "angle" in kv else None,
                flags=self._int(kv["flags"], "flags")
                if "flags" in kv else None)
        if c == "undo":
            no_kv(); arity(0, "undo")
            return self.undo()
        if c == "redo":
            no_kv(); arity(0, "redo")
            return self.redo()
        if c == "ops":
            no_kv(); arity(0, "ops")
            return {"ops": copy.deepcopy(self.log["ops"]),
                    "redo": len(self.redo_stack)}
        if c == "walkhere":
            no_kv()
            if len(plain) > 1:
                raise ValueError("usage: walkhere [NAME]")
            return self.walk_here(plain[0] if plain else "here")
        if c == "audit":
            no_kv(); arity(0, "audit")
            return self.audit()
        if c == "save":
            no_kv(); arity(2, "save PLAN_OUT OPS_OUT")
            return self.save(plain[0], plain[1])
        if c == "help":
            no_kv(); arity(0, "help")
            return {"help": HELP}
        if c in ("quit", "exit"):
            no_kv(); arity(0, "quit")
            return {"quit": True}
        raise ValueError(f"unknown command {c!r}; try help")

    def run_script(self, lines, emit=print):
        """Run commands until quit/end; emit one JSON line each.
        Returns 0 when every command succeeded, 1 if any refused
        (later commands still run, like a live session)."""
        bad = 0
        for line in lines:
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            try:
                out = self.run_command(line)
            except (ValueError, OSError, TypeError, AttributeError,
                    KeyError, OverflowError, RecursionError) as e:
                emit(json.dumps({"ok": False, "error": str(e)}))
                bad = 1
                continue
            emit(json.dumps({"ok": True, **out}))
            if out.get("quit"):
                break
        return bad


def main(argv):
    import argparse
    p = argparse.ArgumentParser(prog="eyes_live_editor.py",
                                description=__doc__)
    p.add_argument("plan")
    def strict_int(v):
        if not re.fullmatch(r"[+-]?\d+", v):
            raise argparse.ArgumentTypeError(f"not an integer: {v!r}")
        return int(v)
    def strict_float(v):
        if not re.fullmatch(r"[+-]?(\d+(\.\d*)?|\.\d+)"
                            r"([eE][+-]?\d+)?", v):
            raise argparse.ArgumentTypeError(f"not a number: {v!r}")
        return float(v)
    p.add_argument("--grid", type=strict_int, default=ee.DEFAULT_GRID)
    p.add_argument("--min-separation", type=strict_float,
                   default=ee.DEFAULT_MIN_SEPARATION)
    p.add_argument("--script")
    try:
        a = p.parse_args(argv[1:])
        with open(a.plan) as fh:
            plan = json.load(fh)
        session = LiveSession(plan, a.grid, a.min_separation, a.plan)
        if a.script:
            with open(a.script) as fh:
                lines = fh.read().splitlines()
        else:
            lines = sys.stdin
        return session.run_script(lines)
    except (ValueError, OSError, TypeError, AttributeError,
            KeyError, OverflowError, RecursionError) as e:
        print(json.dumps({"ok": False, "error": str(e)}))
        return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv))
