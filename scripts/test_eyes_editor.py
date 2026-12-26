import copy, json, os, sys, tempfile, unittest
from unittest import mock
sys.path.insert(0, os.path.dirname(__file__))
import eyes_editor as ee

PLAN = {"output_map": "E9M1", "joins": [
    {"name": "A-B", "route": [[0, 0], [100, 0]],
     "things": [{"type": 2011, "at": [248, -200]},
                {"type": 3004, "at": [448, -400], "angle": 0, "flags": 15}]},
    {"name": "B-C", "route": [[100, 0], [200, 0]], "things": []}]}

class SnapTest(unittest.TestCase):
    def test_default_grid_8_and_configurable(self):
        self.assertEqual(ee.snap_point(250, -203), [248, -200])
        self.assertEqual(ee.snap_point(250, -203, grid=16), [256, -208])
        self.assertEqual(ee.snap_point(250, -203, grid=1), [250, -203])
        self.assertEqual(ee.snap_point(0, 0), [0, 0])

    def test_halves_away_from_zero_not_bankers(self):
        self.assertEqual(ee.snap_value(12), 16)    # 1.5 cells -> 2
        self.assertEqual(ee.snap_value(-12), -16)
        self.assertEqual(ee.snap_value(4), 8)
        self.assertEqual(ee.snap_value(-4), -8)
        self.assertEqual(ee.snap_value(3.9), 0)

    def test_bad_grid_and_coords_refused(self):
        for grid in (0, -8, 1025, 8.0, True, "8"):
            with self.assertRaises(ValueError, msg=repr(grid)):
                ee.snap_point(0, 0, grid=grid)
        for v in (float("nan"), float("inf"), "1", True, None):
            with self.assertRaises(ValueError, msg=repr(v)):
                ee.snap_value(v)

class PlaceTest(unittest.TestCase):
    def test_place_by_name_snaps_and_never_edits_in_place(self):
        orig = copy.deepcopy(PLAN)
        new, op = ee.place_thing(PLAN, "B-C",
                                 {"type": 3001, "at": [151, 49],
                                  "angle": -90, "flags": 14})
        self.assertEqual(PLAN, orig)
        placed = {"type": 3001, "at": [152, 48], "angle": 270, "flags": 14}
        self.assertEqual(new["joins"][1]["things"], [placed])
        self.assertEqual(op["thing"], placed)
        self.assertEqual(op["inverse"]["op"], "remove-thing")
        self.assertEqual(ee.invert_op(op), op["inverse"])

    def test_place_by_index_omits_angle_flags_for_builder_defaults(self):
        new, _ = ee.place_thing(PLAN, 1, {"type": 2015, "at": [160, 64]})
        self.assertEqual(new["joins"][1]["things"],
                         [{"type": 2015, "at": [160, 64]}])

    def test_place_creates_missing_things_list(self):
        plan = {"joins": [{"name": "x"}]}
        new, _ = ee.place_thing(plan, "x", {"type": 1, "at": [0, 0]})
        self.assertEqual(new["joins"][0]["things"],
                         [{"type": 1, "at": [0, 0]}])
        self.assertNotIn("things", plan["joins"][0])

    def test_thing_validation(self):
        bad = [{"type": 0, "at": [0, 0]}, {"type": 65536, "at": [0, 0]},
               {"type": True, "at": [0, 0]}, {"type": 1.5, "at": [0, 0]},
               {"at": [0, 0]}, {"type": 1}, {"type": 1, "at": [0]},
               {"type": 1, "at": [0, 0, 0]},
               {"type": 1, "at": [40000, 0]},
               {"type": 1, "at": [0, float("nan")]},
               {"type": 1, "at": [0, 0], "angle": 30},
               {"type": 1, "at": [0, 0], "angle": 45.0},
               {"type": 1, "at": [0, 0], "flags": 32},
               {"type": 1, "at": [0, 0], "flags": -1},
               {"type": 1, "at": [0, 0], "flags": True},
               {"type": 1, "at": [0, 0], "z": 5}, "nope", None]
        for thing in bad:
            with self.assertRaises(ValueError, msg=repr(thing)):
                ee.place_thing(PLAN, "B-C", thing)
        ok, _ = ee.place_thing(PLAN, "B-C",
                               {"type": 65535, "at": [160, 64],
                                "angle": 405, "flags": 31})
        self.assertEqual(ok["joins"][1]["things"][0]["angle"], 45)

    def test_join_lookup_errors(self):
        for join in ("nope", 2, -1, True, None):
            with self.assertRaises(ValueError, msg=repr(join)):
                ee.place_thing(PLAN, join, {"type": 1, "at": [0, 64]})
        dup = {"joins": [{"name": "x", "things": []},
                          {"name": "x", "things": []}]}
        with self.assertRaises(ValueError):
            ee.place_thing(dup, "x", {"type": 1, "at": [0, 0]})
        with self.assertRaises(ValueError):
            ee.place_thing({}, "x", {"type": 1, "at": [0, 0]})

    def test_duplicate_and_overlap_guards(self):
        # exact duplicate, even with distance guard disabled
        with self.assertRaises(ValueError):
            ee.place_thing(PLAN, "B-C", {"type": 2011, "at": [249, -201]},
                           min_separation=0)
        # overlap across joins: 8 from the A-B stimpack
        with self.assertRaises(ValueError):
            ee.place_thing(PLAN, "B-C", {"type": 2015, "at": [256, -200]})
        # exactly at min-separation is allowed; 0 disables distance
        ee.place_thing(PLAN, "B-C", {"type": 2015, "at": [264, -200]})
        ee.place_thing(PLAN, "B-C", {"type": 2015, "at": [256, -200]},
                       min_separation=0)
        # wider separation refuses what the default allows
        with self.assertRaises(ValueError):
            ee.place_thing(PLAN, "B-C", {"type": 2015, "at": [264, -200]},
                           min_separation=32)
        for sep in (-1, float("nan"), True):
            with self.assertRaises(ValueError, msg=repr(sep)):
                ee.place_thing(PLAN, "B-C", {"type": 1, "at": [0, 64]},
                               min_separation=sep)

    def test_malformed_existing_thing_refuses(self):
        plan = {"joins": [{"name": "x", "things": [{"type": 1}]}]}
        with self.assertRaises(ValueError):
            ee.place_thing(plan, "x", {"type": 2, "at": [64, 64]})

class UndoTest(unittest.TestCase):
    def test_place_undo_roundtrip_and_log_shortens(self):
        p1, op1 = ee.place_thing(PLAN, "B-C", {"type": 2015, "at": [160, 64]})
        p2, op2 = ee.place_thing(p1, "B-C", {"type": 2011, "at": [224, 64]})
        log = ee.new_ops_log([op1, op2])
        back, shorter, undone = ee.undo(p2, log)
        self.assertEqual(back, p1)
        self.assertEqual(undone, op2)
        self.assertEqual(shorter["ops"], [op1])
        back, empty, _ = ee.undo(back, shorter)
        self.assertEqual(back, PLAN)
        self.assertEqual(empty["ops"], [])
        with self.assertRaises(ValueError):
            ee.undo(back, empty)

    def test_undo_refuses_diverged_plan(self):
        p1, op = ee.place_thing(PLAN, "B-C", {"type": 2015, "at": [160, 64]})
        diverged = copy.deepcopy(p1)
        diverged["joins"][1]["things"][0]["at"] = [168, 64]
        with self.assertRaises(ValueError):
            ee.undo(diverged, ee.new_ops_log([op]))
        renamed = copy.deepcopy(p1); renamed["joins"][1]["name"] = "B-D"
        with self.assertRaises(ValueError):
            ee.undo(renamed, ee.new_ops_log([op]))
        self.assertEqual(p1["joins"][1]["things"],
                         [{"type": 2015, "at": [160, 64]}])  # untouched

    def test_remove_then_undo_reinserts_at_index(self):
        op = {"op": "remove-thing", "join": "A-B", "join_index": 0,
              "index": 0, "thing": {"type": 2011, "at": [248, -200]},
              "things_before": 2, "things_after": 1}
        gone = ee.apply_op(PLAN, op)
        self.assertEqual(len(gone["joins"][0]["things"]), 1)
        back, _, _ = ee.undo(gone, ee.new_ops_log([op]))
        self.assertEqual(back, PLAN)

    def test_bad_ops_log_refused(self):
        _, op = ee.place_thing(PLAN, "B-C", {"type": 2015, "at": [160, 64]})
        bad_logs = [None, [], {"version": 2, "ops": []},
                    {"version": 1}, {"version": 1, "ops": [{}]},
                    {"version": 1, "ops": [dict(op, op="nuke")]},
                    {"version": 1, "ops": [dict(op, index=-1)]},
                    {"version": 1, "ops": [dict(
                        op, thing={"type": 2015, "at": [160, 64],
                                   "angle": 360})]},
                    {"version": 1, "ops": [dict(
                        op, inverse=dict(op["inverse"], index=9))]}]
        for log in bad_logs:
            with self.assertRaises(ValueError, msg=repr(log)):
                ee.undo(PLAN, log)

class WalkFromHereTest(unittest.TestCase):
    def test_exact_commands_from_snapped_point(self):
        out = ee.walk_from_here(PLAN, 151, 49, 90, plan_path="p.json")
        self.assertEqual(out["at"], [152, 48])
        self.assertEqual(out["shot"], "1:152,48,90=here")
        self.assertEqual(out["reverse_shot"], "1:152,48,270=here-reverse")
        self.assertEqual(out["commands"], [
            "bash tools/test-player/test-player.sh shots E9M1 "
            "$TEST_PLAYER_OUT/fixed.wad 1:152,48,90=here "
            "1:152,48,270=here-reverse",
            "bash tools/test-player/test-player.sh walk E9M1 "
            "$TEST_PLAYER_OUT/fixed.wad",
            'bash tools/test-player/test-player.sh view p.json '
            '"at 152 48 90"'])

    def test_angle_normalized_grid_and_quoting(self):
        out = ee.walk_from_here(PLAN, 250, -203, -45.5, grid=16,
                                wad="/tmp/my wad.wad", name="join A!",
                                plan_path="/tmp/my plan.json")
        self.assertEqual((out["at"], out["angle"]), ([256, -208], 314.5))
        self.assertEqual(out["shot"], "1:256,-208,314.5=join_A_")
        self.assertIn("'/tmp/my wad.wad'", out["commands"][0])
        self.assertIn("'/tmp/my plan.json'", out["commands"][2])

    def test_bad_inputs_refused(self):
        for kw in ({"angle": float("nan")}, {"angle": "90"},
                   {"name": "!!!"}, {"name": ""}):
            args = dict(x=0, y=0, angle=0); args.update(kw)
            with self.assertRaises(ValueError, msg=repr(kw)):
                ee.walk_from_here(PLAN, **args)
        with self.assertRaises(ValueError):
            ee.walk_from_here({"output_map": "E9M1;rm"}, 0, 0, 0)
        with self.assertRaises(ValueError):
            ee.walk_from_here(PLAN, 40000, 0, 0)

class CliTest(unittest.TestCase):
    def setUp(self):
        self.d = tempfile.TemporaryDirectory()
        self.plan = os.path.join(self.d.name, "plan.json")
        json.dump(PLAN, open(self.plan, "w"))

    def tearDown(self):
        self.d.cleanup()

    def path(self, name):
        return os.path.join(self.d.name, name)

    def test_snap_and_walk_cli(self):
        self.assertEqual(ee.main(["x", "snap", "250", "-203"]), 0)
        self.assertEqual(ee.main(["x", "snap", "250", "-203",
                                  "--grid", "16", "--angle", "-90"]), 0)
        self.assertEqual(ee.main(["x", "snap", "250", "-203",
                                  "--angle", "30"]), 2)
        self.assertEqual(ee.main(["x", "walk-from-here", self.plan,
                                  "151", "49", "90"]), 0)
        self.assertEqual(ee.main(["x", "bogus"]), 2)
        self.assertEqual(ee.main(["x"]), 2)

    def test_place_then_undo_cli_end_to_end(self):
        out, log = self.path("edited.json"), self.path("ops.json")
        self.assertEqual(ee.main(
            ["x", "place", self.plan, "--join", "B-C", "--type", "3001",
             "--at", "151", "49", "--angle", "270", "--flags", "14",
             "--out-plan", out, "--ops-log", log]), 0)
        self.assertEqual(json.load(open(self.plan)), PLAN)  # in place? no
        self.assertEqual(json.load(open(out))["joins"][1]["things"],
                         [{"type": 3001, "at": [152, 48],
                           "angle": 270, "flags": 14}])
        self.assertEqual(len(json.load(open(log))["ops"]), 1)
        # second placement appends via --ops-in
        out2, log2 = self.path("edited2.json"), self.path("ops2.json")
        self.assertEqual(ee.main(
            ["x", "place", out, "--join-index", "1", "--type", "2011",
             "--at", "224", "48", "--ops-in", log,
             "--out-plan", out2, "--ops-log", log2]), 0)
        self.assertEqual(len(json.load(open(log2))["ops"]), 2)
        # undo twice returns to the original plan
        back, log3 = self.path("back.json"), self.path("ops3.json")
        self.assertEqual(ee.main(
            ["x", "undo", out2, "--ops-log", log2,
             "--out-plan", back, "--out-ops-log", log3]), 0)
        back2, log4 = self.path("back2.json"), self.path("ops4.json")
        self.assertEqual(ee.main(
            ["x", "undo", back, "--ops-log", log3,
             "--out-plan", back2, "--out-ops-log", log4]), 0)
        self.assertEqual(json.load(open(back2)), PLAN)
        self.assertEqual(json.load(open(log4))["ops"], [])

    def test_cli_guards_refuse_repo_existing_and_overwrite(self):
        repo = self.path("repo"); os.mkdir(repo)
        os.mkdir(os.path.join(repo, ".git"))
        log = self.path("ops.json")
        # output inside a git repo
        self.assertEqual(ee.main(
            ["x", "place", self.plan, "--join", "B-C", "--type", "1",
             "--at", "160", "64", "--out-plan",
             os.path.join(repo, "edited.json"), "--ops-log", log]), 2)
        self.assertFalse(os.path.exists(log))  # no half-written pair
        # output overwriting the input plan
        self.assertEqual(ee.main(
            ["x", "place", self.plan, "--join", "B-C", "--type", "1",
             "--at", "160", "64", "--out-plan", self.plan,
             "--ops-log", log]), 2)
        # out-plan and ops-log the same file
        self.assertEqual(ee.main(
            ["x", "place", self.plan, "--join", "B-C", "--type", "1",
             "--at", "160", "64", "--out-plan", log, "--ops-log", log]), 2)
        self.assertFalse(os.path.exists(log))
        # existing output refused
        existing = self.path("existing.json"); open(existing, "w").write("{}")
        self.assertEqual(ee.main(
            ["x", "place", self.plan, "--join", "B-C", "--type", "1",
             "--at", "160", "64", "--out-plan", existing,
             "--ops-log", log]), 2)
        # symlink into the repo refused via realpath
        link = self.path("link.json")
        os.symlink(os.path.join(repo, "edited.json"), link)
        self.assertEqual(ee.main(
            ["x", "place", self.plan, "--join", "B-C", "--type", "1",
             "--at", "160", "64", "--out-plan", link,
             "--ops-log", log]), 2)
        # undo guards: ops log as output, missing log
        self.assertEqual(ee.main(
            ["x", "undo", self.plan, "--ops-log", self.path("nope.json"),
             "--out-plan", self.path("b.json"),
             "--out-ops-log", self.path("l.json")]), 2)
        self.assertEqual(json.load(open(self.plan)), PLAN)

    def test_cli_place_validation_refusal_writes_nothing(self):
        out, log = self.path("edited.json"), self.path("ops.json")
        self.assertEqual(ee.main(
            ["x", "place", self.plan, "--join", "B-C", "--type", "2011",
             "--at", "248", "-200", "--out-plan", out,
             "--ops-log", log]), 2)  # duplicate of A-B thing
        self.assertFalse(os.path.exists(out) or os.path.exists(log))

class WadAllowlistTest(unittest.TestCase):
    """R59 finding 1: only $TEST_PLAYER_OUT/<name>.wad rides unquoted
    into emitted shell commands; other $-forms refuse, plain paths
    are quoted. Previously any $-starting wad passed through raw."""

    def test_allowlisted_forms_ride_unquoted(self):
        for wad in ("$TEST_PLAYER_OUT/fixed.wad",
                    "${TEST_PLAYER_OUT}/op1.wad"):
            out = ee.walk_from_here(PLAN, 0, 0, 0, wad=wad)
            self.assertIn(f" {wad} ", out["commands"][0])

    def test_dollar_injection_refused(self):
        for wad in ("$TEST_PLAYER_OUT/fixed.wad; rm -rf /",
                    "$TEST_PLAYER_OUT/fixed.wad && id",
                    "$(id).wad", "$HOME/fixed.wad",
                    "${HOME}/fixed.wad", "$TEST_PLAYER_OUT/../x.wad",
                    "$TEST_PLAYER_OUT/sub/fixed.wad",
                    "$TEST_PLAYER_OUT/fixed.WAD",
                    "$TEST_PLAYER_OUT/.wad", "$", "$TEST_PLAYER_OUT"):
            with self.assertRaises(ValueError, msg=wad):
                ee.walk_from_here(PLAN, 0, 0, 0, wad=wad)

    def test_plain_paths_quoted_and_bad_paths_refused(self):
        out = ee.walk_from_here(PLAN, 0, 0, 0, wad="a;rm.wad")
        self.assertIn("'a;rm.wad'", out["commands"][0])
        out = ee.walk_from_here(PLAN, 0, 0, 0, wad="/tmp/a$b.wad")
        self.assertIn("'/tmp/a$b.wad'", out["commands"][0])
        out = ee.walk_from_here(PLAN, 0, 0, 0, wad="`id`.wad")
        self.assertIn("'`id`.wad'", out["commands"][0])
        for kw in ({"wad": 123}, {"wad": ""}, {"wad": "-x.wad"},
                   {"wad": "a\nb.wad"}, {"name": 123}, {"name": None},
                   {"plan_path": 123}, {"plan_path": "-p.json"},
                   {"plan_path": "a\nb.json"}):
            args = dict(x=0, y=0, angle=0); args.update(kw)
            with self.assertRaises(ValueError, msg=repr(kw)):
                ee.walk_from_here(PLAN, **args)

class AngleSeamTest(unittest.TestCase):
    """R59 finding 6: rounding at the 360 seam must normalize to 0,
    for the forward angle and the reverse alike."""

    def test_seam_normalizes_after_rounding(self):
        for angle, want, rev in ((359.96, 0, 180), (359.99, 0, 180),
                                 (-0.04, 0, 180), (179.96, 180, 0),
                                 (180.04, 180, 0), (360, 0, 180),
                                 (-360, 0, 180), (359.94, 359.9, 179.9)):
            out = ee.walk_from_here(PLAN, 0, 0, angle)
            self.assertEqual(out["angle"], want, angle)
            self.assertEqual(out["shot"], f"1:0,0,{want:g}=here")
            self.assertEqual(out["reverse_shot"],
                             f"1:0,0,{rev:g}=here-reverse")

class MalformedPlanTest(unittest.TestCase):
    """R59 findings 3+5: malformed plans refuse as ValueError (CLI
    exit 2) in every command, and bool/float lookalikes for integer
    fields refuse instead of comparing equal."""

    BAD_PLANS = [
        [], "plan", 123, None, True,
        {"output_map": 123, "joins": []},
        {"output_map": "E9M1;rm", "joins": []},
        {"output_map": None, "joins": []},
        {"joins": {}}, {"joins": "x"}, {"joins": None},
        {"joins": ["x"]}, {"joins": [None]}, {"joins": [[]]},
        {"joins": [{"name": 123, "things": []}]},
        {"joins": [{"name": "", "things": []}]},
        {"joins": [{"name": None, "things": []}]},
        {"joins": [{"name": "x", "things": []},
                    {"name": "x", "things": []}]},  # duplicate names
        {"joins": [{"name": "x", "things": None}]},
        {"joins": [{"name": "x", "things": 0}]},
        {"joins": [{"name": "x", "things": {}}]},
        {"joins": [{"name": "x", "things": "abc"}]},
        {"joins": [{"name": "x", "things": [{"type": 1}]}]},
        {"joins": [{"name": "x", "things": [{"at": [0, 0]}]}]},
        {"joins": [{"name": "x", "things": ["nope"]}]},
        {"joins": [{"name": "x", "things": [
            {"type": 2011.0, "at": [248, -200]}]}]},
        {"joins": [{"name": "x", "things": [
            {"type": True, "at": [0, 0]}]}]},
        {"joins": [{"name": "x", "things": [
            {"type": 2011, "at": [248.0, -200]}]}]},
        {"joins": [{"name": "x", "things": [
            {"type": 2011, "at": [True, 0]}]}]},
        {"joins": [{"name": "x", "things": [
            {"type": 2011, "at": ["248", -200]}]}]},
        {"joins": [{"name": "x", "things": [
            {"type": 2011, "at": [40000, 0]}]}]},
        {"joins": [{"name": "x", "things": [
            {"type": 1, "at": [0, 0], "angle": 90.0}]}]},
        {"joins": [{"name": "x", "things": [
            {"type": 1, "at": [0, 0], "angle": True}]}]},
        {"joins": [{"name": "x", "things": [
            {"type": 1, "at": [0, 0], "flags": 7.0}]}]},
        {"joins": [{"name": "x", "things": [
            {"type": 1, "at": [0, 0], "flags": -1}]}]},
    ]

    def test_place_and_walk_refuse_malformed(self):
        for plan in self.BAD_PLANS:
            with self.assertRaises(ValueError, msg=repr(plan)):
                ee.place_thing(plan, 0, {"type": 2, "at": [64, 64]})
            with self.assertRaises(ValueError, msg=repr(plan)):
                ee.walk_from_here(plan, 0, 0, 0)

    def test_missing_joins_place_refuses_walk_defaults(self):
        with self.assertRaises(ValueError):
            ee.place_thing({"output_map": "E9M1"}, 0,
                           {"type": 2, "at": [64, 64]})
        self.assertEqual(
            ee.walk_from_here({"output_map": "E9M2"}, 0, 0, 0)["map"],
            "E9M2")

    def test_cli_malformed_plan_exit2_no_outputs(self):
        with tempfile.TemporaryDirectory() as d:
            plan = os.path.join(d, "plan.json")
            out, log = os.path.join(d, "o.json"), os.path.join(d, "l.json")
            for bad in self.BAD_PLANS:
                json.dump(bad, open(plan, "w"))
                self.assertEqual(ee.main(
                    ["x", "place", plan, "--join-index", "0",
                     "--type", "2", "--at", "64", "64",
                     "--out-plan", out, "--ops-log", log]), 2,
                    repr(bad))
                self.assertEqual(ee.main(
                    ["x", "walk-from-here", plan, "0", "0", "0"]), 2,
                    repr(bad))
                self.assertFalse(os.path.exists(out), repr(bad))
                self.assertFalse(os.path.exists(log), repr(bad))

    def test_cli_wad_injection_and_seam_exit_codes(self):
        with tempfile.TemporaryDirectory() as d:
            plan = os.path.join(d, "plan.json")
            json.dump(PLAN, open(plan, "w"))
            self.assertEqual(ee.main(
                ["x", "walk-from-here", plan, "0", "0", "0",
                 "--wad", "$TEST_PLAYER_OUT/fixed.wad;id"]), 2)
            self.assertEqual(ee.main(
                ["x", "walk-from-here", plan, "0", "0", "359.96"]), 0)

class StrictOpsLogTest(unittest.TestCase):
    """R59 finding 5 (log side): version/index/count/thing bool and
    float lookalikes, unknown/missing keys, discontinuous or
    duplicate ops all refuse."""

    def setUp(self):
        _, self.op = ee.place_thing(PLAN, "B-C",
                                    {"type": 2015, "at": [160, 64]})

    def test_bool_float_lookalikes_refused(self):
        op = self.op
        bad_logs = [
            {"version": True, "ops": []}, {"version": 1.0, "ops": []},
            {"version": "1", "ops": []},
            {"version": 1, "ops": [], "extra": 1},
            {"version": 1, "ops": [dict(op, index=0.0)]},
            {"version": 1, "ops": [dict(op, index=True)]},
            {"version": 1, "ops": [dict(op, join_index=1.0)]},
            {"version": 1, "ops": [dict(op, things_before=0.0)]},
            {"version": 1, "ops": [dict(op, things_after=True)]},
            {"version": 1, "ops": [dict(
                op, thing={"type": 2015, "at": [160.0, 64]})]},
            {"version": 1, "ops": [dict(
                op, thing={"type": 2015.0, "at": [160, 64]})]},
            {"version": 1, "ops": [dict(op, join=123)]},
            {"version": 1, "ops": [dict(op, extra=1)]},
            {"version": 1, "ops": [{k: v for k, v in op.items()
                                    if k != "things_after"}]},
            # inverse lookalikes: equality alone would pass these
            {"version": 1, "ops": [dict(
                op, inverse=dict(op["inverse"], index=0.0))]},
            {"version": 1, "ops": [dict(
                op, inverse=dict(op["inverse"], things_before=True))]},
            {"version": 1, "ops": [dict(
                op, inverse=dict(op["inverse"], inverse={}))]},
            # counts inconsistent with the op kind
            {"version": 1, "ops": [dict(op, things_after=5)]},
            {"version": 1, "ops": [dict(op, index=5)]},
        ]
        for log in bad_logs:
            with self.assertRaises(ValueError, msg=repr(log)):
                ee.check_ops_log(log)

    def test_duplicate_and_discontinuous_ops_refused(self):
        op = self.op
        with self.assertRaises(ValueError):  # exact duplicate op
            ee.check_ops_log(ee.new_ops_log([op, copy.deepcopy(op)]))
        p1, _ = ee.place_thing(PLAN, "B-C", {"type": 2015, "at": [160, 64]})
        _, op_other = ee.place_thing(p1, "A-B",
                                     {"type": 2011, "at": [160, 128]})
        # same join name wandering to another index
        with self.assertRaises(ValueError):
            ee.check_ops_log(ee.new_ops_log(
                [op, dict(op_other, join="B-C")]))
        # gap: second op on B-C starts from a count never reached
        _, op2 = ee.place_thing(p1, "B-C", {"type": 2011, "at": [224, 64]})
        gap = dict(op2, things_before=7, things_after=8, index=7)
        gap["inverse"] = ee.invert_op(gap)
        with self.assertRaises(ValueError):
            ee.check_ops_log(ee.new_ops_log([op, gap]))

class UndoDivergenceTest(unittest.TestCase):
    """R59 finding 4: undo proves the whole log unwinds from the
    plan -- appended, duplicated, or re-added things refuse."""

    def setUp(self):
        self.p1, self.op = ee.place_thing(
            PLAN, "B-C", {"type": 2015, "at": [160, 64]})
        self.log = ee.new_ops_log([self.op])

    def test_appended_thing_after_placement_refuses(self):
        diverged = copy.deepcopy(self.p1)
        diverged["joins"][1]["things"].append(
            {"type": 2011, "at": [224, 64]})
        with self.assertRaises(ValueError):
            ee.undo(diverged, self.log)

    def test_duplicate_elsewhere_refuses(self):
        for where in (0, 1):  # other join, and same join appended
            diverged = copy.deepcopy(self.p1)
            diverged["joins"][where]["things"].append(
                {"type": 2015, "at": [160, 64]})
            with self.assertRaises(ValueError, msg=str(where)):
                ee.undo(diverged, self.log)
        # same type+at, different angle: still a duplicate spot
        diverged = copy.deepcopy(self.p1)
        diverged["joins"][0]["things"].append(
            {"type": 2015, "at": [160, 64], "angle": 90})
        with self.assertRaises(ValueError):
            ee.undo(diverged, self.log)

    def test_earlier_op_diverged_refuses_even_if_last_undoable(self):
        p2, op2 = ee.place_thing(self.p1, "B-C",
                                 {"type": 2011, "at": [224, 64]})
        log = ee.new_ops_log([self.op, op2])
        diverged = copy.deepcopy(p2)
        diverged["joins"][0]["things"].append(
            {"type": 2015, "at": [160, 64]})  # duplicates op1's thing
        with self.assertRaises(ValueError):
            ee.undo(diverged, log)
        # and the undiverged two-op undo still works
        back, shorter, _ = ee.undo(p2, log)
        self.assertEqual(back, self.p1)

    def test_reinsert_over_readded_thing_refuses(self):
        remove = {"op": "remove-thing", "join": "A-B", "join_index": 0,
                  "index": 0, "thing": {"type": 2011, "at": [248, -200]},
                  "things_before": 2, "things_after": 1}
        gone = ee.apply_op(PLAN, remove)
        # thing re-added in the other join meanwhile: undoing the
        # removal must not create a duplicate
        readded = copy.deepcopy(gone)
        readded["joins"][1]["things"].append(
            {"type": 2011, "at": [248, -200]})
        with self.assertRaises(ValueError):
            ee.undo(readded, ee.new_ops_log([remove]))
        # direct apply of a place over an existing spot refuses too
        with self.assertRaises(ValueError):
            ee.apply_op(self.p1, self.op)

    def test_ops_in_must_match_plan_cli(self):
        with tempfile.TemporaryDirectory() as d:
            plan = os.path.join(d, "plan.json")
            json.dump(PLAN, open(plan, "w"))
            out, log = os.path.join(d, "o.json"), os.path.join(d, "l.json")
            self.assertEqual(ee.main(
                ["x", "place", plan, "--join", "B-C", "--type", "2015",
                 "--at", "160", "64", "--out-plan", out,
                 "--ops-log", log]), 0)
            # extending that log against the pre-placement plan (which
            # the log does not describe) refuses, writes nothing
            out2, log2 = os.path.join(d, "o2.json"), os.path.join(d, "l2.json")
            self.assertEqual(ee.main(
                ["x", "place", plan, "--join", "B-C", "--type", "2011",
                 "--at", "224", "64", "--ops-in", log,
                 "--out-plan", out2, "--ops-log", log2]), 2)
            self.assertFalse(os.path.exists(out2))
            self.assertFalse(os.path.exists(log2))

class AtomicPairWriteTest(unittest.TestCase):
    """R59 findings 2+7: O_EXCL pair write with rollback, dangling
    symlink and bare-repo guards."""

    def setUp(self):
        self.d = tempfile.TemporaryDirectory()
        self.plan = os.path.join(self.d.name, "plan.json")
        json.dump(PLAN, open(self.plan, "w"))

    def tearDown(self):
        self.d.cleanup()

    def path(self, name):
        return os.path.join(self.d.name, name)

    def place(self, out, log):
        return ee.main(["x", "place", self.plan, "--join", "B-C",
                        "--type", "2015", "--at", "160", "64",
                        "--out-plan", out, "--ops-log", log])

    def test_second_write_failure_rolls_back_first(self):
        out = self.path("edited.json")
        log = os.path.join(self.d.name, "missing-dir", "ops.json")
        self.assertEqual(self.place(out, log), 2)
        self.assertFalse(os.path.exists(out))  # no half-written pair
        # and the reverse order
        self.assertEqual(self.place(log, out), 2)
        self.assertFalse(os.path.exists(out))

    def test_write_failure_mid_pair_rolls_back_both(self):
        out, log = self.path("edited.json"), self.path("ops.json")
        real_write = os.write
        calls = []

        def flaky(fd, data):
            calls.append(fd)
            if len(calls) > 1:
                raise OSError("simulated write failure")
            return real_write(fd, data)

        with mock.patch.object(os, "write", flaky):
            self.assertEqual(self.place(out, log), 2)
        self.assertFalse(os.path.exists(out))
        self.assertFalse(os.path.exists(log))

    def test_dangling_symlink_output_refused_target_not_created(self):
        target, link = self.path("target.json"), self.path("link.json")
        os.symlink(target, link)
        log = self.path("ops.json")
        self.assertEqual(self.place(link, log), 2)
        self.assertFalse(os.path.exists(target))
        self.assertFalse(os.path.exists(log))
        # dangling symlink as a parent component
        dangling_dir = self.path("dangling-dir")
        os.symlink(self.path("nowhere"), dangling_dir)
        self.assertEqual(
            self.place(os.path.join(dangling_dir, "o.json"), log), 2)
        self.assertFalse(os.path.exists(log))

    def test_bare_repo_and_dangling_git_refused(self):
        bare = self.path("bare.git")
        os.makedirs(os.path.join(bare, "objects"))
        os.makedirs(os.path.join(bare, "refs", "heads"))
        open(os.path.join(bare, "HEAD"), "w").write(
            "ref: refs/heads/main\n")
        log = self.path("ops.json")
        for out in (os.path.join(bare, "edited.json"),
                    os.path.join(bare, "refs", "heads", "edited.json")):
            self.assertEqual(self.place(out, log), 2, out)
            self.assertFalse(os.path.exists(out))
        self.assertFalse(os.path.exists(log))
        # a repo whose .git is a dangling symlink is still a repo
        repo = self.path("repo"); os.mkdir(repo)
        os.symlink(self.path("gone"), os.path.join(repo, ".git"))
        out = os.path.join(repo, "edited.json")
        self.assertEqual(self.place(out, log), 2)
        self.assertFalse(os.path.exists(out))
        self.assertFalse(os.path.exists(log))

    def test_existing_output_unchanged_by_refusal(self):
        out, log = self.path("edited.json"), self.path("ops.json")
        open(log, "w").write('{"keep": true}')
        self.assertEqual(self.place(out, log), 2)
        self.assertEqual(open(log).read(), '{"keep": true}')
        self.assertFalse(os.path.exists(out))

if __name__ == "__main__":
    unittest.main()
