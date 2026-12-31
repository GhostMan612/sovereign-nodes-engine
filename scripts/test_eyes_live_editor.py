import copy, json, os, subprocess, sys, tempfile, unittest
sys.path.insert(0, os.path.dirname(__file__))
import eyes_live_editor as live

PLAN = {"output_map": "E9M1", "joins": [
    {"name": "A-B", "route": [[0, 0], [1000, 0]],
     "things": [{"type": 2011, "at": [248, -200]}]},
    {"name": "B-C", "route": [[1000, 0], [1000, 1000]], "things": []}]}

def session():
    return live.LiveSession(copy.deepcopy(PLAN), plan_path="PLAN.json")

class CameraTest(unittest.TestCase):
    def test_at_go_side_turn(self):
        s = session()
        self.assertEqual(s.run_command("at 100 200 90")["cam"],
                         [100.0, 200.0, 90.0])
        s.run_command("go 50")
        self.assertAlmostEqual(s.cam[1], 250.0)
        s.run_command("side 10")
        self.assertAlmostEqual(s.cam[0], 110.0)
        s.run_command("turn 270")
        self.assertEqual(s.cam[2], 0.0)

    def test_camera_refusals(self):
        s = session()
        for cmd in ("at 1 2", "at x 2 3", "go nan", "turn inf",
                    "at 1 2 3 grid=8", "snap 1", "bogus"):
            with self.assertRaises(ValueError, msg=cmd):
                s.run_command(cmd)

    def test_snap_camera_and_point(self):
        s = session(); s.run_command("at 250 -203 45")
        self.assertEqual(s.run_command("snap")["snapped"], [248, -200])
        self.assertEqual(s.run_command("snap 12 4")["snapped"], [16, 8])

class PlaceTest(unittest.TestCase):
    def test_place_at_camera_nearest_join_snapped(self):
        s = session(); s.run_command("at 503 97 0")
        out = s.run_command("place 3004 angle=90 flags=7")
        self.assertEqual(out["placed"],
                         {"type": 3004, "at": [504, 96],
                          "angle": 90, "flags": 7})
        self.assertEqual(out["join"], "A-B")
        self.assertEqual(s.plan["joins"][0]["things"][-1],
                         out["placed"])
        self.assertEqual(len(s.log["ops"]), 1)

    def test_place_named_join_and_explicit_at(self):
        s = session()
        out = s.run_command("place 2015 join=B-C at=1003,497")
        self.assertEqual((out["join"], out["placed"]["at"]),
                         ("B-C", [1000, 496]))

    def test_nearest_join_route_distance(self):
        s = session()
        self.assertEqual(s.nearest_join(990, 900), 1)
        self.assertEqual(s.nearest_join(100, 40), 0)
        self.assertEqual(live._route_distance([[0, 0], [10, 0]], 5, 3), 3)
        self.assertEqual(live._route_distance([], 0, 0), float("inf"))
        self.assertEqual(live._route_distance(None, 0, 0), float("inf"))
        with self.assertRaises(ValueError):
            live._route_distance([["x"]], 0, 0)

    def test_place_refusals_leave_session_untouched(self):
        s = session(); s.run_command("at 248 -200 0")
        before = json.dumps(s.plan)
        for cmd in ("place 2011",                # exact duplicate
                    "place 3004 at=256,-200",    # overlap <16
                    "place 0", "place 3004 angle=30",
                    "place 3004 join=NOPE", "place 3004 at=1",
                    "place 3004 bogus=1", "place 3004.5",
                    "place 3004 join=A-B join=B-C"):
            with self.assertRaises(ValueError, msg=cmd):
                s.run_command(cmd)
        self.assertEqual(json.dumps(s.plan), before)
        self.assertEqual(s.log["ops"], [])

    def test_original_plan_not_mutated(self):
        plan = copy.deepcopy(PLAN)
        s = live.LiveSession(plan)
        s.run_command("at 500 96 0"); s.run_command("place 3004")
        self.assertEqual(plan, PLAN)

    def test_diverged_plan_refuses_next_place(self):
        s = session(); s.run_command("at 500 96 0")
        s.run_command("place 3004")
        s.plan["joins"][0]["things"].pop()   # mapcam-style undo
        with self.assertRaises(ValueError):
            s.run_command("place 2015 at=600,96")

class UndoRedoTest(unittest.TestCase):
    def test_undo_redo_round_trip(self):
        s = session(); s.run_command("at 500 96 0")
        s.run_command("place 3004")
        s.run_command("place 2015 at=600,96")
        self.assertEqual(len(s.plan["joins"][0]["things"]), 3)
        s.run_command("undo")
        self.assertEqual(len(s.plan["joins"][0]["things"]), 2)
        s.run_command("redo")
        self.assertEqual(s.plan["joins"][0]["things"][-1]["type"], 2015)
        self.assertEqual(s.run_command("ops")["redo"], 0)

    def test_new_place_clears_redo(self):
        s = session(); s.run_command("at 500 96 0")
        s.run_command("place 3004"); s.run_command("undo")
        s.run_command("place 2015 at=600,96")
        with self.assertRaises(ValueError):
            s.run_command("redo")

    def test_empty_undo_redo_refuse(self):
        s = session()
        with self.assertRaises(ValueError):
            s.run_command("undo")
        with self.assertRaises(ValueError):
            s.run_command("redo")

class QueryTest(unittest.TestCase):
    def test_joins_things_ops(self):
        s = session()
        self.assertEqual(s.run_command("joins")["joins"][0],
                         {"index": 0, "name": "A-B", "things": 1})
        s.run_command("at 990 900 0")
        self.assertEqual(s.run_command("things")["join"], "B-C")
        self.assertEqual(s.run_command("things A-B")["things"],
                         [{"type": 2011, "at": [248, -200]}])
        self.assertEqual(s.run_command("ops"),
                         {"ops": [], "redo": 0})

    def test_walkhere_commands(self):
        s = session(); s.run_command("at 503 97 359.96")
        out = s.run_command("walkhere join1")
        self.assertEqual(out["at"], [504, 96])
        self.assertEqual(out["angle"], 0)
        self.assertIn("shots E9M1", out["commands"][0])
        self.assertIn("view PLAN.json \"at 504 96 0\"",
                      out["commands"][2])

    def test_audit_reports_findings(self):
        s = session()
        out = s.run_command("audit")
        self.assertIn("findings", out)
        self.assertEqual(out["clean"], not out["findings"])

    def test_help_and_quit(self):
        s = session()
        self.assertIn("place TYPE", s.run_command("help")["help"])
        self.assertTrue(s.run_command("quit")["quit"])

class SaveScriptTest(unittest.TestCase):
    def test_save_pair_outside_git_and_refuses_existing(self):
        s = session(); s.run_command("at 500 96 0")
        s.run_command("place 3004")
        with tempfile.TemporaryDirectory() as d:
            p, o = os.path.join(d, "p.json"), os.path.join(d, "o.json")
            out = s.run_command(f"save {p} {o}")
            self.assertEqual(out["ops"], 1)
            self.assertEqual(json.loads(open(p).read()), s.plan)
            self.assertEqual(json.loads(open(o).read()), s.log)
            with self.assertRaises(ValueError):
                s.run_command(f"save {p} {o}2.json")

    def test_run_script_exit_codes_and_quit(self):
        s = session(); lines = []
        rc = s.run_script(["at 500 96 0", "place 3004", "bogus",
                           "quit", "place 2015 at=600,96"],
                          emit=lines.append)
        self.assertEqual(rc, 1)
        self.assertEqual(len(lines), 4)       # quit stops the script
        self.assertFalse(json.loads(lines[2])["ok"])
        s2 = session()
        self.assertEqual(s2.run_script(["joins"], emit=lambda _: None), 0)

    def test_cli_scripted_session(self):
        with tempfile.TemporaryDirectory() as d:
            plan = os.path.join(d, "plan.json")
            open(plan, "w").write(json.dumps(PLAN))
            r = subprocess.run(
                [sys.executable,
                 os.path.join(os.path.dirname(__file__),
                              "eyes_live_editor.py"), plan],
                input="at 500 96 0\nplace 3004\nops\n",
                capture_output=True, text=True)
            self.assertEqual(r.returncode, 0, r.stderr)
            rows = [json.loads(x) for x in r.stdout.splitlines()]
            self.assertEqual(rows[1]["placed"]["at"], [504, 96])
            self.assertEqual(len(rows[2]["ops"]), 1)

    def test_cli_bad_plan_exit_2(self):
        with tempfile.TemporaryDirectory() as d:
            plan = os.path.join(d, "plan.json")
            open(plan, "w").write("{nope")
            r = subprocess.run(
                [sys.executable,
                 os.path.join(os.path.dirname(__file__),
                              "eyes_live_editor.py"), plan],
                input="", capture_output=True, text=True)
            self.assertEqual(r.returncode, 2)

if __name__ == "__main__":
    unittest.main()

class ReviewerFixTest(unittest.TestCase):
    def test_audit_clean_plan_is_clean(self):
        plan = {"output_map": "E9M1", "joins": [
            {"name": "A-B", "route": [[0, 0], [9, 0]],
             "things": [{"type": 2011, "at": [0, 0]}]}]}
        out = live.LiveSession(plan).run_command("audit")
        self.assertEqual(out, {"findings": [], "patch": [],
                               "clean": True})

    def test_audit_malformed_rooms_refuses_not_crashes(self):
        plan = copy.deepcopy(PLAN)
        plan["joins"][0]["rooms"] = ["x"]
        with self.assertRaises(ValueError):
            live.LiveSession(plan).run_command("audit")

    def test_huge_int_route_refuses(self):
        plan = copy.deepcopy(PLAN)
        plan["joins"][0]["route"] = [[10 ** 400, 0], [1000, 0]]
        s = live.LiveSession(plan)
        with self.assertRaises(ValueError):
            s.run_command("place 3004 at=500,96")
        with self.assertRaises(ValueError):
            live._route_distance([[0, 0], ["x"], [9, 9]], 5, 5)

    def test_save_diverged_or_malformed_refuses(self):
        s = session(); s.run_command("at 500 96 0")
        s.run_command("place 3004")
        s.plan["joins"][0]["things"].pop()
        with tempfile.TemporaryDirectory() as d:
            with self.assertRaises(ValueError):
                s.save(os.path.join(d, "p.json"),
                       os.path.join(d, "o.json"))
            self.assertEqual(os.listdir(d), [])
        s.plan = {"joins": "nope"}
        with tempfile.TemporaryDirectory() as d:
            with self.assertRaises(ValueError):
                s.save(os.path.join(d, "p.json"),
                       os.path.join(d, "o.json"))

    def test_sync_plan_validates_and_snapshot_restores(self):
        s = session(); s.run_command("at 500 96 0")
        snap = s.snapshot_log()
        s.run_command("place 3004")
        with self.assertRaises(ValueError):
            s.sync_plan({"joins": [{"name": "A-B", "things": 5}]})
        s.sync_plan(PLAN, [1, 2, 370])
        self.assertEqual(s.cam, [1.0, 2.0, 10.0])
        s.restore_log(snap)
        self.assertEqual(s.log["ops"], [])
        out = s.run_command("place 3004 at=500,96")
        self.assertEqual(out["ops"], 1)

    def test_camera_overflow_refused_unchanged(self):
        s = session(); s.run_command("at 1e308 0 0")
        with self.assertRaises(ValueError):
            s.run_command("go 1e308")
        self.assertEqual(s.cam[0], 1e308)

    def test_int_underscore_and_help_args_refuse(self):
        s = session()
        for cmd in ("place 3_004", "help x", "quit now", "ops x=1"):
            with self.assertRaises(ValueError, msg=cmd):
                s.run_command(cmd)

class MapcamWiringTest(unittest.TestCase):
    """Editor.run sequences with rebuild stubbed (no WAD/numpy):
    the multi-undo/redo and malformed-kv paths live here, not in
    LiveSession alone."""
    def editor(self):
        import importlib.util, types
        for name in ("numpy", "PIL", "PIL.Image", "PIL.ImageDraw",
                     "PIL.ImageFont"):
            sys.modules.setdefault(name, types.ModuleType(name))
        with tempfile.TemporaryDirectory() as d:
            builder = os.path.join(d, "build_operation.py")
            open(builder, "w").write(
                "class PlanError(Exception): pass\n"
                "NONE=-1; LOWER_UNPEG=16; UPPER_UNPEG=8\n")
            os.environ["MAPCAM_BUILDER"] = builder
            spec = importlib.util.spec_from_file_location(
                "mapcam_under_test",
                os.path.join(os.path.dirname(__file__), "..",
                             "tools", "test-player", "viewer",
                             "mapcam.py"))
            mod = importlib.util.module_from_spec(spec)
            spec.loader.exec_module(mod)
        ed = mod.Editor.__new__(mod.Editor)
        ed.file = "PLAN.json"; ed.plan = copy.deepcopy(PLAN)
        ed.marks = {}; ed.old = []; ed.future = []; ed.live = None
        ed.cam = [500.0, 96.0, 0.0, None, 0.0]
        ed.rebuild = lambda: None; ed.sc = None
        return ed

    def things(self, ed):
        return [t["type"] for t in ed.plan["joins"][0]["things"]]

    def test_multi_place_undo_redo(self):
        ed = self.editor()
        rc = ed.run(["place 3004", "place 2015 at=600,96",
                     "undo", "undo", "redo", "redo"])
        self.assertEqual(rc, 0)
        self.assertEqual(self.things(ed), [2011, 3004, 2015])

    def test_place_undo_replace_undo_redo_no_stale(self):
        ed = self.editor()
        rc = ed.run(["place 3004", "undo", "place 2015 at=600,96",
                     "undo", "redo"])
        self.assertEqual(rc, 0)
        self.assertEqual(self.things(ed), [2011, 2015])

    def test_malformed_kv_and_empty_undo_refuse(self):
        ed = self.editor()
        rc = ed.run(["place 3004 x=[", 'place 3004 join="A B"',
                     "undo", "undo junk", "joins"])
        self.assertEqual(rc, 1)
        self.assertEqual(self.things(ed), [2011])

    def test_route_float_overflow_and_underscore(self):
        self.assertEqual(
            live._route_distance([[-1e308, 0], [1e308, 0]], 0, 0), 0.0)
        s = session()
        for cmd in ("at 1_0 0 0", "snap 1_6 0",
                    "place 3004 at=5_00,96"):
            with self.assertRaises(ValueError, msg=cmd):
                s.run_command(cmd)

class MapcamHistoryTest(MapcamWiringTest):
    def test_interleaved_json_place_undo_redo(self):
        ed = self.editor()
        rc = ed.run(['json joins.1.things [{"type":2015,"at":[1000,500]}]',
                     "place 3004", "undo", "undo", "redo", "redo"])
        self.assertEqual(rc, 0)
        self.assertEqual(self.things(ed), [2011, 3004])
        self.assertEqual(ed.plan["joins"][1]["things"][0]["type"], 2015)

    def test_redo_after_json_edit_not_stale_overlap(self):
        ed = self.editor()
        # place, undo, json edit, redo must redo the json edit
        # (linear history), never resurrect the place over it.
        rc = ed.run(["place 3004", "undo",
                     'json joins.1.things [{"type":2015,"at":[1000,500]}]',
                     "redo"])
        self.assertEqual(rc, 1)   # nothing to redo after new edit
        self.assertEqual(self.things(ed), [2011])

    def test_rebuild_failure_undo_redo_transactional(self):
        ed = self.editor()
        self.assertEqual(ed.run(["place 3004", "undo"]), 0)
        def boom(): raise ValueError("boom")
        ed.rebuild = boom
        self.assertEqual(ed.run(["redo"]), 1)
        self.assertEqual(self.things(ed), [2011])
        self.assertEqual(len(ed.future), 1)   # redo not consumed
        ed.rebuild = lambda: None
        self.assertEqual(ed.run(["redo"]), 0)
        self.assertEqual(self.things(ed), [2011, 3004])
        ed.rebuild = boom
        self.assertEqual(ed.run(["undo"]), 1)
        self.assertEqual(self.things(ed), [2011, 3004])
        self.assertEqual(len(ed.old), 1)      # undo not consumed

class MapcamAliasingTest(MapcamWiringTest):
    def test_json_mutate_placed_thing_undo_redo(self):
        ed = self.editor()
        rc = ed.run(["place 3004", "json joins.0.things.1.at [700,96]",
                     "undo", "undo", "redo", "redo"])
        self.assertEqual(rc, 0)
        self.assertEqual(ed.plan["joins"][0]["things"][1]["at"],
                         [700, 96])
        self.assertEqual(ed.live.log["ops"][0]["thing"]["at"],
                         [504, 96])

    def test_noop_change_keeps_redo(self):
        ed = self.editor()
        rc = ed.run(["place 3004", "undo",
                     'json joins.0.name "A-B"', "redo"])
        self.assertEqual(rc, 0)
        self.assertEqual(self.things(ed), [2011, 3004])
