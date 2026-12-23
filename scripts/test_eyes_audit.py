import json, os, sys, tempfile, unittest
sys.path.insert(0, os.path.dirname(__file__))
import eyes_audit

BAD = {"joins": [{"name": "j1", "trips": [{"special": 107}], "things": [],
                  "rooms": [{"id": "hall", "light": 224}, {"id": "lamp1", "light": 255},
                            {"id": "outer", "light": 255}],
                  "faces": [{"x": 12}, {"x": 16}]}]}
GOOD = {"joins": [{"name": "j1", "trips": [{"special": 106}], "things": [{"type": 3001}],
                   "rooms": [{"id": "hall", "light": 160}], "faces": [{"x": 16}]}]}

class EyesAuditTest(unittest.TestCase):
    def test_bad_plan_fires_all_detectors(self):
        findings, patch = eyes_audit.audit(BAD)
        self.assertEqual([f["kind"] for f in findings],
                         ["SOFTLOCK-REVERSE", "JOIN-EMPTY", "JOIN-BRIGHT", "FACE-OFFGRID"])
        self.assertEqual(patch, [
            {"op": "set", "path": "joins.0.trips.0.special", "value": 106},
            {"op": "set", "path": "joins.0.rooms.0.light", "value": 160}])

    def test_good_plan_clean(self):
        self.assertEqual(eyes_audit.audit(GOOD), ([], []))

    def test_real_plans_clean(self):
        plans = os.path.join(os.path.dirname(__file__), "plans")
        for name in ("op1.json", "op2a.json", "op2b.json"):
            with open(os.path.join(plans, name)) as fh:
                self.assertEqual(eyes_audit.audit(json.load(fh)), ([], []), name)

    def test_cli_patch_and_work_order_never_edit_in_place(self):
        with tempfile.TemporaryDirectory() as d:
            plan = os.path.join(d, "plan.json"); json.dump(BAD, open(plan, "w"))
            patch = os.path.join(d, "patch.json"); wo = os.path.join(d, "wo.md")
            self.assertEqual(eyes_audit.main(["x", plan, "--patch", patch,
                                              "--work-order", wo]), 1)
            self.assertEqual(json.load(open(plan)), BAD)
            self.assertEqual(len(json.load(open(patch))), 2)
            self.assertIn("SOFTLOCK-REVERSE", open(wo).read())

    def test_inherited_style_light_flagged(self):
        plan = {"styles": {"default": {"light": 224}},
                "joins": [{"name": "j", "things": [1], "rooms": [{"id": "hall"}]}]}
        findings, patch = eyes_audit.audit(plan)
        self.assertEqual([f["kind"] for f in findings], ["JOIN-BRIGHT"])
        self.assertEqual(patch[0]["value"], 160)

    def test_boundary_176_clean_177_flagged(self):
        for light, n in ((176, 0), (177, 1)):
            plan = {"joins": [{"name": "j", "things": [1],
                               "rooms": [{"id": "hall", "light": light}]}]}
            self.assertEqual(len(eyes_audit.audit(plan)[0]), n)

    def test_same_path_output_refused(self):
        with tempfile.TemporaryDirectory() as d:
            plan = os.path.join(d, "plan.json"); json.dump(BAD, open(plan, "w"))
            self.assertEqual(eyes_audit.main(["x", plan, "--patch", plan]), 2)
            self.assertEqual(json.load(open(plan)), BAD)
            self.assertEqual(eyes_audit.main(["x", plan, "--patch"]), 2)

    def test_usage_exit_2(self):
        self.assertEqual(eyes_audit.main(["x"]), 2)

if __name__ == "__main__":
    unittest.main()
