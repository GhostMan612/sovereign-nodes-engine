#!/usr/bin/env python3
"""Eyes editor mode: the plan JSON is the document. Grid snap, thing
placement into a join, walk-from-here camera commands, and undo via
an ops log of inverse ops. Nothing here edits a plan in place: every
write goes to a new file outside any git repo (eyes_checkpoints
guard, extended here for dangling symlinks and bare repos), created
O_EXCL as a pair with rollback on failure, and the WAD stays a build
product, never edited. Malformed plans/logs refuse (exit 2), never
traceback or silently normalize: bool/float lookalikes for integer
fields (version, type, at, angle, flags, indexes, counts) refuse.

  snap X Y [--grid N] [--angle A]
  place PLAN --join NAME|--join-index N --type T --at X Y
        [--angle A] [--flags F] [--grid N] [--min-separation D]
        [--ops-in LOG] --out-plan OUT --ops-log LOG
  walk-from-here PLAN X Y ANGLE [--grid N] [--wad PATH] [--name NAME]
  undo PLAN --ops-log LOG --out-plan OUT --out-ops-log LOG

Exit 0 ok, 2 usage/refusal."""
import argparse, copy, json, math, os, re, shlex, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from eyes_checkpoints import _guard_out

DEFAULT_GRID = 8            # matches the FACE-OFFGRID audit grid
DEFAULT_MIN_SEPARATION = 16  # one player radius; existing plans pair at 24
OPS_VERSION = 1
KNOWN_FLAG_BITS = 0b11111   # skill 1/2/4, ambush 8, not-deathmatch 16
_MAP_NAME = re.compile(r"[A-Za-z0-9_]+")
# The only $-form ever emitted unquoted into a shell command. Any
# other $-starting wad refuses instead of riding through raw (shell
# injection); plain paths are shlex-quoted.
_WAD_ALLOWLIST = re.compile(
    r"\$(?:TEST_PLAYER_OUT|\{TEST_PLAYER_OUT\})/"
    r"[A-Za-z0-9][A-Za-z0-9._-]*\.wad")

def _is_int(v):
    return isinstance(v, int) and not isinstance(v, bool)

def _check_grid(grid):
    if not _is_int(grid) or not 1 <= grid <= 1024:
        raise ValueError(f"grid must be an integer 1..1024, got {grid!r}")
    return grid

def snap_value(v, grid=DEFAULT_GRID):
    """Nearest grid multiple, halves away from zero (not banker's)."""
    _check_grid(grid)
    if isinstance(v, bool) or not isinstance(v, (int, float)) \
            or not math.isfinite(v):
        raise ValueError(f"coordinate must be a finite number, got {v!r}")
    return int(math.copysign(math.floor(abs(v) / grid + 0.5) * grid, v))

def snap_point(x, y, grid=DEFAULT_GRID):
    return [snap_value(x, grid), snap_value(y, grid)]

def _check_angle(angle):
    """Thing angle: integer multiple of 45, normalized to 0..315."""
    if not _is_int(angle) or angle % 45:
        raise ValueError(f"thing angle must be an integer multiple of 45, "
                         f"got {angle!r}")
    return angle % 360

def validate_thing(thing, grid=DEFAULT_GRID):
    """Validate + snap a thing dict; returns a clean copy holding only
    type/at and angle/flags when given (builder defaults 0/7 apply).
    Input at may be float (CLI --at); it snaps to integers."""
    if not isinstance(thing, dict):
        raise ValueError(f"thing must be an object, got {thing!r}")
    extra = set(thing) - {"type", "at", "angle", "flags"}
    if extra:
        raise ValueError(f"thing has unknown keys {sorted(extra)}")
    t = thing.get("type")
    if not _is_int(t) or not 1 <= t <= 0xFFFF:
        raise ValueError(f"thing type must be an integer 1..65535, got {t!r}")
    at = thing.get("at")
    if not isinstance(at, (list, tuple)) or len(at) != 2:
        raise ValueError(f"thing at must be [x, y], got {at!r}")
    snapped = snap_point(at[0], at[1], grid)
    if not all(-32768 <= c <= 32767 for c in snapped):
        raise ValueError(f"thing at {snapped} outside int16 map range")
    out = {"type": t, "at": snapped}
    if "angle" in thing:
        out["angle"] = _check_angle(thing["angle"])
    if "flags" in thing:
        f = thing["flags"]
        if not _is_int(f) or f & ~KNOWN_FLAG_BITS:
            raise ValueError(f"thing flags must use only known bits "
                             f"0..{KNOWN_FLAG_BITS}, got {f!r}")
        out["flags"] = f
    return out

def _check_clean_thing(thing):
    """An op's thing must already be in validated editor form: at is
    a list of strict ints (248.0 == 248 in Python, so equality with
    validate_thing alone would wave float/bool lookalikes through),
    angle normalized, no unknown keys, no re-snap surprise."""
    if not isinstance(thing, dict):
        raise ValueError(f"thing must be an object, got {thing!r}")
    at = thing.get("at")
    if not isinstance(at, list) or len(at) != 2 \
            or not all(_is_int(c) for c in at):
        raise ValueError(f"thing at must be [int, int], got {at!r}")
    if validate_thing(thing, grid=1) != thing:
        raise ValueError(f"thing is not in validated form: {thing!r}")
    return thing

def _check_existing_thing(thing, where):
    """A thing already in a plan: builder-packable strict ints (the
    builder packs x/y as int16, angle/type/flags as uint16), so
    float/bool/string fields are malformed, not data to place over.
    Editor placement semantics (45-degree angle, known flag bits)
    are not imposed retroactively; extra keys are preserved."""
    if not isinstance(thing, dict):
        raise ValueError(f"{where} is not an object")
    t = thing.get("type")
    if not _is_int(t) or not 1 <= t <= 0xFFFF:
        raise ValueError(f"{where}.type must be an integer 1..65535, "
                         f"got {t!r}")
    at = thing.get("at")
    if not isinstance(at, list) or len(at) != 2 \
            or not all(_is_int(c) and -32768 <= c <= 32767 for c in at):
        raise ValueError(f"{where}.at must be [int16, int16], got {at!r}")
    for key in ("angle", "flags"):
        if key in thing and (not _is_int(thing[key])
                             or not 0 <= thing[key] <= 0xFFFF):
            raise ValueError(f"{where}.{key} must be an integer "
                             f"0..65535, got {thing[key]!r}")
    return thing

def _check_plan(plan, require_joins=True):
    """Structural plan validation: malformed shapes refuse here as
    ValueError (CLI exit 2) instead of AttributeError/TypeError deep
    in an operation or silent normalization (things: null/0, float
    coordinates, duplicate join names)."""
    if not isinstance(plan, dict):
        raise ValueError(f"plan must be an object, got {plan!r}")
    if "output_map" in plan:
        m = plan["output_map"]
        if not isinstance(m, str) or not _MAP_NAME.fullmatch(m):
            raise ValueError(f"plan output_map {m!r} is not a plain "
                             f"map name")
    if "joins" not in plan:
        if require_joins:
            raise ValueError("plan has no joins list")
        return plan
    joins = plan["joins"]
    if not isinstance(joins, list):
        raise ValueError("plan joins is not a list")
    names = set()
    for oi, j in enumerate(joins):
        if not isinstance(j, dict):
            raise ValueError(f"joins.{oi} is not an object")
        if "name" in j:
            if not isinstance(j["name"], str) or not j["name"]:
                raise ValueError(f"joins.{oi}.name must be a non-empty "
                                 f"string, got {j['name']!r}")
            if j["name"] in names:
                raise ValueError(f"duplicate join name {j['name']!r}")
            names.add(j["name"])
        if "things" in j:
            things = j["things"]
            if not isinstance(things, list):
                raise ValueError(f"joins.{oi}.things is not a list")
            for ti, old in enumerate(things):
                _check_existing_thing(old, f"joins.{oi}.things.{ti}")
    return plan

def _join_index(plan, join):
    joins = plan["joins"]  # _check_plan already ran
    if _is_int(join):
        if not 0 <= join < len(joins):
            raise ValueError(f"join index {join} out of range "
                             f"(0..{len(joins) - 1})")
        return join
    if not isinstance(join, str):
        raise ValueError(f"join must be a name or index, got {join!r}")
    hits = [i for i, j in enumerate(joins) if j.get("name") == join]
    if not hits:
        raise ValueError(f"no join named {join!r}")
    if len(hits) > 1:  # _check_plan refuses duplicates; belt only
        raise ValueError(f"join name {join!r} is ambiguous "
                         f"(indexes {hits}); use --join-index")
    return hits[0]

def _thing_spots(plan, thing):
    """Every (join_index, index) holding thing's type at its at."""
    return [(oi, ti) for oi, j in enumerate(plan["joins"])
            for ti, old in enumerate(j.get("things") or [])
            if old["type"] == thing["type"] and old["at"] == thing["at"]]

def place_thing(plan, join, thing, grid=DEFAULT_GRID,
                min_separation=DEFAULT_MIN_SEPARATION):
    """Append a validated, snapped thing to a join of a copy of plan.
    Refuses exact duplicates anywhere in the plan and any existing
    thing closer than min_separation (0 disables the distance guard,
    never the duplicate guard). Returns (new_plan, op) where op
    carries its inverse and the join's thing counts before/after,
    so undo can prove the plan has not diverged. Original untouched."""
    if isinstance(min_separation, bool) \
            or not isinstance(min_separation, (int, float)) \
            or not math.isfinite(min_separation) or min_separation < 0:
        raise ValueError(f"min-separation must be a number >= 0, "
                         f"got {min_separation!r}")
    clean = validate_thing(thing, grid)
    _check_plan(plan)
    ji = _join_index(plan, join)
    for oi, j in enumerate(plan["joins"]):
        for ti, old in enumerate(j.get("things") or []):
            if old["type"] == clean["type"] and old["at"] == clean["at"]:
                raise ValueError(
                    f"duplicate: type {clean['type']} already at "
                    f"{clean['at']} in join {j.get('name', oi)!r}")
            d = math.dist(old["at"], clean["at"])
            if d < min_separation:
                raise ValueError(
                    f"overlap: {clean['at']} is {d:.1f} from type "
                    f"{old['type']} at {old['at']} in join "
                    f"{j.get('name', oi)!r} (min-separation "
                    f"{min_separation})")
    new = copy.deepcopy(plan)
    target = new["joins"][ji]
    if "things" not in target:
        target["things"] = []
    index = len(target["things"])
    target["things"].append(clean)
    # Deepcopy: plan and op must not share the thing dict, or an
    # in-place plan edit silently rewrites the log op (not its
    # inverse) and poisons undo/redo.
    op = {"op": "place-thing", "join": target.get("name"),
          "join_index": ji, "index": index,
          "thing": copy.deepcopy(clean),
          "things_before": index, "things_after": index + 1}
    op["inverse"] = invert_op(op)
    return new, op

_OP_KEYS = {"op", "join", "join_index", "index", "thing",
            "things_before", "things_after"}

def _check_op_basic(op):
    if not isinstance(op, dict):
        raise ValueError(f"op must be an object, got {op!r}")
    extra = set(op) - _OP_KEYS - {"inverse"}
    missing = _OP_KEYS - set(op)
    if extra or missing:
        raise ValueError(f"op has unknown keys {sorted(extra)} / "
                         f"missing keys {sorted(missing)}: {op!r}")
    if op["op"] not in ("place-thing", "remove-thing"):
        raise ValueError(f"unknown op {op!r}")
    if op["join"] is not None and (not isinstance(op["join"], str)
                                   or not op["join"]):
        raise ValueError(f"op join must be a name or null: {op!r}")
    for key in ("join_index", "index", "things_before", "things_after"):
        if not _is_int(op[key]) or op[key] < 0:
            raise ValueError(f"op {key} must be an integer >= 0: {op!r}")
    before, after, index = (op["things_before"], op["things_after"],
                            op["index"])
    if op["op"] == "place-thing":
        if after != before + 1 or index > before:
            raise ValueError(f"place-thing counts/index inconsistent: "
                             f"{op!r}")
    elif before < 1 or after != before - 1 or index >= before:
        raise ValueError(f"remove-thing counts/index inconsistent: "
                         f"{op!r}")
    _check_clean_thing(op["thing"])
    return op

def _check_op(op):
    _check_op_basic(op)
    if "inverse" in op:
        inv = op["inverse"]
        # Strict-check the inverse itself first: dict equality alone
        # waves bool/float lookalikes (True == 1, 1.0 == 1) through.
        if not isinstance(inv, dict) or "inverse" in inv:
            raise ValueError(f"op inverse is malformed: {op!r}")
        _check_op_basic(inv)
        if inv != invert_op(op):
            raise ValueError(f"op inverse does not match op: {op!r}")
    return op

def invert_op(op):
    _check_op_basic(op)
    return {"op": "remove-thing" if op["op"] == "place-thing"
            else "place-thing",
            "join": op["join"], "join_index": op["join_index"],
            "index": op["index"], "thing": copy.deepcopy(op["thing"]),
            "things_before": op["things_after"],
            "things_after": op["things_before"]}

def apply_op(plan, op):
    """Apply one editor op to a copy of plan, proving no divergence:
    join name, the join's exact thing count, and (for remove) the
    exact thing at the recorded index must all match the op, and the
    thing's type+at must occur exactly as often as the op implies
    (place: nowhere yet, so reinserting over a re-added copy refuses
    instead of duplicating; remove: exactly once, at the index)."""
    _check_op(op)
    _check_plan(plan)
    ji = _join_index(plan, op["join_index"])
    join = plan["joins"][ji]
    if op["join"] is not None and join.get("name") != op["join"]:
        raise ValueError(f"plan diverged: joins.{ji} is "
                         f"{join.get('name')!r}, op recorded "
                         f"{op['join']!r}")
    things = join.get("things")
    if things is None:  # key absent; explicit null refused upstream
        if op["op"] != "place-thing" or op["things_before"] != 0:
            raise ValueError(f"plan diverged: joins.{ji} has no "
                             f"things, op expects "
                             f"{op['things_before']}")
        things = []
    if len(things) != op["things_before"]:
        raise ValueError(f"plan diverged: joins.{ji} has "
                         f"{len(things)} things, op recorded "
                         f"{op['things_before']} before it")
    spots = _thing_spots(plan, op["thing"])
    new = copy.deepcopy(plan)
    target = new["joins"][ji]
    if "things" not in target:
        target["things"] = []
    if op["op"] == "place-thing":
        if spots:
            raise ValueError(f"plan diverged: type "
                             f"{op['thing']['type']} already at "
                             f"{op['thing']['at']} in join "
                             f"{spots[0][0]}; refusing to duplicate")
        target["things"].insert(op["index"],
                                 copy.deepcopy(op["thing"]))
    else:
        if spots != [(ji, op["index"])] \
                or things[op["index"]] != op["thing"]:
            raise ValueError(f"plan diverged: joins.{ji}.things."
                             f"{op['index']} is not the sole recorded "
                             f"thing; refusing to undo")
        del target["things"][op["index"]]
    return new

def new_ops_log(ops=()):
    return {"version": OPS_VERSION, "ops": list(ops)}

def check_ops_log(log):
    if not isinstance(log, dict) or set(log) != {"version", "ops"} \
            or not _is_int(log["version"]) \
            or log["version"] != OPS_VERSION \
            or not isinstance(log["ops"], list):
        raise ValueError(f"ops log must be {{version: {OPS_VERSION}, "
                         f"ops: [...]}} with an integer version")
    # Per-join continuity: a later op on a join must start from the
    # count the previous op on that join left, under the same name,
    # and one name may not wander between join indexes. Duplicate
    # ops break continuity and refuse here, before any plan is seen.
    last = {}   # join_index -> (join name, things_after)
    named = {}  # join name -> join_index
    for op in log["ops"]:
        _check_op(op)
        ji = op["join_index"]
        if ji in last and (last[ji][0] != op["join"]
                           or last[ji][1] != op["things_before"]):
            raise ValueError(f"ops log is discontinuous at {op!r}")
        if op["join"] is not None:
            if named.setdefault(op["join"], ji) != ji:
                raise ValueError(f"ops log join {op['join']!r} moves "
                                 f"between indexes")
        last[ji] = (op["join"], op["things_after"])
    return log

def check_log_matches_plan(plan, log):
    """Prove the whole log unwinds from this plan: applying every
    inverse in reverse to a copy must succeed. A log whose earlier
    ops no longer match the plan is diverged even if the last op
    alone would undo cleanly."""
    _check_plan(plan)
    check_ops_log(log)
    cur = plan
    for op in reversed(log["ops"]):
        try:
            cur = apply_op(cur, invert_op(op))
        except ValueError as e:
            raise ValueError(f"plan diverged from ops log: {e}")
    return True

def undo(plan, log):
    """Pop the last op and apply its inverse to a copy of plan.
    Returns (new_plan, shortened_log, undone_op). The whole log is
    first proven to unwind from the plan, so undo on a diverged
    plan (extra/duplicated/moved things, renamed join) refuses
    instead of deleting blindly."""
    check_ops_log(log)
    if not log["ops"]:
        raise ValueError("nothing to undo: ops log is empty")
    check_log_matches_plan(plan, log)
    op = log["ops"][-1]
    new = apply_op(plan, invert_op(op))
    return new, new_ops_log(copy.deepcopy(log["ops"][:-1])), op

def _check_command_path(path, what):
    if not isinstance(path, str) or not path \
            or any(ord(c) < 32 or ord(c) == 127 for c in path):
        raise ValueError(f"{what} must be a plain path string, "
                         f"got {path!r}")
    if path.startswith("-"):
        raise ValueError(f"{what} {path!r} looks like an option; "
                         f"use ./ or an absolute path")
    return path

def _quote_wad(wad):
    """Shell form of the wad path for emitted commands. Only the
    allowlisted $TEST_PLAYER_OUT/<name>.wad form rides unquoted (so
    the variable expands); any other $-starting value refuses
    rather than injecting shell, plain paths are shlex-quoted."""
    _check_command_path(wad, "wad")
    if _WAD_ALLOWLIST.fullmatch(wad):
        return wad
    if wad.startswith("$"):
        raise ValueError(f"wad {wad!r} is not allowlisted; use "
                         f"$TEST_PLAYER_OUT/<name>.wad or a plain path")
    return shlex.quote(wad)

def walk_from_here(plan, x, y, angle, grid=DEFAULT_GRID,
                   wad="$TEST_PLAYER_OUT/fixed.wad", name="here",
                   plan_path="PLAN.json"):
    """Exact test-player commands standing at the snapped point:
    forward + reverse shots, the full walk, and the mapcam view.
    Camera angle is free (not 45-snapped), normalized to [0, 360)
    after rounding, so the 359.96 seam lands on 0, never 360."""
    if isinstance(angle, bool) or not isinstance(angle, (int, float)) \
            or not math.isfinite(angle):
        raise ValueError(f"angle must be a finite number, got {angle!r}")
    _check_plan(plan, require_joins=False)
    sx, sy = snap_point(x, y, grid)
    if not all(-32768 <= c <= 32767 for c in (sx, sy)):
        raise ValueError(f"point {[sx, sy]} outside int16 map range")
    ang = round(angle % 360, 1) % 360
    rev = round((ang + 180) % 360, 1) % 360
    m = plan.get("output_map", "E9M1")
    if not isinstance(name, str):
        raise ValueError(f"shot name must be a string, got {name!r}")
    safe = "".join(c if c.isalnum() or c in "_-" else "_" for c in name)
    if not safe.strip("_-"):
        raise ValueError(f"shot name {name!r} has no usable characters")
    wad_q = _quote_wad(wad)
    _check_command_path(plan_path, "plan path")
    shot = f"1:{sx},{sy},{ang:g}={safe}"
    rev_shot = f"1:{sx},{sy},{rev:g}={safe}-reverse"
    return {"at": [sx, sy], "angle": ang, "grid": grid, "map": m,
            "shot": shot, "reverse_shot": rev_shot,
            "commands": [
                f"bash tools/test-player/test-player.sh shots {m} "
                f"{wad_q} {shot} {rev_shot}",
                f"bash tools/test-player/test-player.sh walk {m} {wad_q}",
                f"bash tools/test-player/test-player.sh view "
                f"{shlex.quote(plan_path)} \"at {sx} {sy} {ang:g}\""]}

class _Parser(argparse.ArgumentParser):
    def error(self, message):
        raise ValueError(message)

def _load_json(path, what):
    try:
        with open(path) as fh:
            return json.load(fh)
    except (OSError, ValueError, RecursionError) as e:
        raise ValueError(f"cannot read {what}: {e}")

def _guard_editor_out(path, inputs=()):
    """eyes_checkpoints guard plus: any existing path at all refuses
    (lexists, so a dangling symlink output cannot be written
    through to its target), a dangling symlink path component
    refuses, a dangling .git refuses, and a bare repo (HEAD +
    objects/ + refs/ ancestor, no .git) refuses."""
    if os.path.lexists(path):
        raise ValueError(f"refusing: {path} already exists")
    prefix = os.path.abspath(path)
    while True:
        if os.path.islink(prefix) and not os.path.exists(prefix):
            raise ValueError(f"refusing: {path} passes through "
                             f"dangling symlink {prefix}")
        if os.path.dirname(prefix) == prefix:
            break
        prefix = os.path.dirname(prefix)
    rp = _guard_out(path, inputs)
    d = os.path.dirname(rp)
    while True:
        if os.path.lexists(os.path.join(d, ".git")):
            raise ValueError(f"refusing: {path} is inside a git repo")
        if os.path.isfile(os.path.join(d, "HEAD")) \
                and os.path.isdir(os.path.join(d, "objects")) \
                and os.path.isdir(os.path.join(d, "refs")):
            raise ValueError(f"refusing: {path} is inside a bare "
                             f"git repo")
        if os.path.dirname(d) == d:
            break
        d = os.path.dirname(d)
    return rp

def _write_guarded(outputs, inputs):
    """Write the output pair or neither: guard every output
    (repo/bare/existing/dangling/input/other-output) before writing
    any, serialize before creating any, create each O_EXCL|O_NOFOLLOW
    (a race or symlink swap fails instead of overwriting/following),
    and roll back (unlink) whatever was created if any step fails,
    so a refusal never leaves a half-written pair."""
    paths = [p for p, _ in outputs]
    if len({os.path.realpath(p) for p in paths}) != len(paths):
        raise ValueError(f"refusing: output paths collide: {paths}")
    for i, p in enumerate(paths):
        _guard_editor_out(p, list(inputs) + paths[:i] + paths[i + 1:])
    try:
        payloads = [(json.dumps(data, indent=1) + "\n").encode()
                    for _, data in outputs]
    except (TypeError, ValueError, RecursionError) as e:
        raise ValueError(f"refusing: output is not serializable: {e}")
    created = []
    try:
        for p, payload in zip(paths, payloads):
            fd = os.open(p, os.O_WRONLY | os.O_CREAT | os.O_EXCL
                         | getattr(os, "O_NOFOLLOW", 0), 0o666)
            created.append(p)
            try:
                view = memoryview(payload)
                while view:
                    n = os.write(fd, view)
                    if n <= 0:
                        raise OSError(f"short write to {p}")
                    view = view[n:]
                os.fsync(fd)
            finally:
                os.close(fd)
    except BaseException:
        for p in reversed(created):
            try:
                os.unlink(p)
            except OSError:
                pass
        raise

def main(argv):
    p = _Parser(prog="eyes_editor.py", description=__doc__)
    sub = p.add_subparsers(dest="cmd", required=True)
    s = sub.add_parser("snap"); s.add_argument("x", type=float)
    s.add_argument("y", type=float); s.add_argument("--grid", type=int,
                                                    default=DEFAULT_GRID)
    s.add_argument("--angle", type=int)
    s = sub.add_parser("place"); s.add_argument("plan")
    g = s.add_mutually_exclusive_group(required=True)
    g.add_argument("--join"); g.add_argument("--join-index", type=int)
    s.add_argument("--type", type=int, required=True, dest="type")
    s.add_argument("--at", type=float, nargs=2, required=True,
                   metavar=("X", "Y"))
    s.add_argument("--angle", type=int); s.add_argument("--flags", type=int)
    s.add_argument("--grid", type=int, default=DEFAULT_GRID)
    s.add_argument("--min-separation", type=float,
                   default=DEFAULT_MIN_SEPARATION)
    s.add_argument("--ops-in"); s.add_argument("--out-plan", required=True)
    s.add_argument("--ops-log", required=True)
    s = sub.add_parser("walk-from-here"); s.add_argument("plan")
    s.add_argument("x", type=float); s.add_argument("y", type=float)
    s.add_argument("angle", type=float)
    s.add_argument("--grid", type=int, default=DEFAULT_GRID)
    s.add_argument("--wad", default="$TEST_PLAYER_OUT/fixed.wad")
    s.add_argument("--name", default="here")
    s = sub.add_parser("undo"); s.add_argument("plan")
    s.add_argument("--ops-log", required=True)
    s.add_argument("--out-plan", required=True)
    s.add_argument("--out-ops-log", required=True)
    try:
        a = p.parse_args(argv[1:])
        if a.cmd == "snap":
            out = {"input": [a.x, a.y], "grid": a.grid,
                   "snapped": snap_point(a.x, a.y, a.grid)}
            if a.angle is not None:
                out["angle"] = _check_angle(a.angle)
            print(json.dumps(out)); return 0
        plan = _load_json(a.plan, "plan")
        if a.cmd == "walk-from-here":
            print(json.dumps(walk_from_here(
                plan, a.x, a.y, a.angle, a.grid, a.wad, a.name, a.plan),
                indent=1)); return 0
        if a.cmd == "place":
            thing = {"type": a.type, "at": a.at}
            if a.angle is not None: thing["angle"] = a.angle
            if a.flags is not None: thing["flags"] = a.flags
            join = a.join if a.join is not None else a.join_index
            log = check_ops_log(_load_json(a.ops_in, "ops log")) \
                if a.ops_in else new_ops_log()
            if a.ops_in:
                # The log being extended must describe this plan.
                check_log_matches_plan(plan, log)
            new, op = place_thing(plan, join, thing, a.grid,
                                  a.min_separation)
            log = check_ops_log(new_ops_log(log["ops"] + [op]))
            inputs = [a.plan] + ([a.ops_in] if a.ops_in else [])
            _write_guarded([(a.out_plan, new), (a.ops_log, log)], inputs)
            print(json.dumps({"placed": op["thing"], "join": op["join"],
                              "join_index": op["join_index"],
                              "index": op["index"],
                              "out_plan": a.out_plan,
                              "ops_log": a.ops_log,
                              "ops": len(log["ops"])}))
            return 0
        if a.cmd == "undo":
            log = _load_json(a.ops_log, "ops log")
            new, shorter, op = undo(plan, log)
            _write_guarded([(a.out_plan, new),
                            (a.out_ops_log, shorter)],
                           [a.plan, a.ops_log])
            print(json.dumps({"undone": op, "out_plan": a.out_plan,
                              "out_ops_log": a.out_ops_log,
                              "ops": len(shorter["ops"])}))
            return 0
    except (ValueError, OSError, TypeError, RecursionError) as e:
        # TypeError/RecursionError are the malformed-input safety net:
        # a shape validation missed still exits 2, never tracebacks.
        print(e); return 2
    return 2

if __name__ == "__main__":
    sys.exit(main(sys.argv))
