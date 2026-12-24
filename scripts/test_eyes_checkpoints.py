import copy, json, os, sys, tempfile, unittest
sys.path.insert(0, os.path.dirname(__file__))
import eyes_checkpoints as ec

PLAN = {"joins": [{"name": "A-B", "route": [[0, 0], [100, 0], [100, 100]],
                   "trips": [{"special": 107}], "things": [{"type": 1}],
                   "rooms": [{"id": "hall", "light": 224}], "faces": []}]}

class CheckpointsTest(unittest.TestCase):
    def test_entry_mid_exit_and_reverse(self):
        cps = ec.checkpoints(PLAN)
        self.assertEqual([c["at"] for c in cps],
                         ["entry", "reverse-exit", "mid", "reverse-mid",
                          "exit", "reverse-entry"])
        entry, mid, exit_ = cps[0], cps[2], cps[4]
        self.assertEqual((entry["x"], entry["y"], entry["angle"]), (25.0, 0.0, 0))
        self.assertEqual((mid["x"], mid["y"]), (100.0, 0.0))
        self.assertEqual((exit_["x"], exit_["y"], exit_["angle"]), (100.0, 75.0, 90))
        self.assertEqual(cps[1]["angle"], 180)  # reverse faces back
        self.assertTrue(all(c["shot"].startswith("1:") for c in cps))

    def test_real_plans_eight_joins(self):
        plans = os.path.join(os.path.dirname(__file__), "plans")
        total = 0
        for name in ("op1.json", "op2a.json", "op2b.json"):
            cps = ec.checkpoints(json.load(open(os.path.join(plans, name))))
            self.assertEqual(len(cps) % 6, 0, name)
            total += len(cps)
        self.assertEqual(total, 48)  # 8 joins x entry/mid/exit x fwd/rev

    def test_sheet_and_pixel_confirm(self):
        from PIL import Image
        with tempfile.TemporaryDirectory() as d:
            for name, base in [(f"A-B-{a}.png", 180) for a in
                               ("entry", "mid", "exit", "reverse-entry",
                                "reverse-mid", "reverse-exit")]:
                im = Image.new("RGB", (64, 36))
                im.putdata([(base + (i % 40),) * 3 for i in range(64 * 36)])
                im.save(os.path.join(d, name))
            sheet = os.path.join(d, "sheet.png")
            self.assertEqual(len(ec.contact_sheet(d, sheet)), 6)
            self.assertTrue(os.path.getsize(sheet) > 0)
            findings = [{"kind": "JOIN-BRIGHT", "join": "A-B", "detail": "x"},
                        {"kind": "FACE-OFFGRID", "join": "C-D", "detail": "y"}]
            ev = ec.pixel_confirm(findings, d, PLAN)
            self.assertEqual(ev[0]["status"], "pixels-bright")
            self.assertEqual(ev[1]["status"], "no-pixels")

    def test_fix_loop_closes_only_after_rewalk(self):
        orig = copy.deepcopy(PLAN)
        report = ec.fix_loop(PLAN)
        self.assertEqual(PLAN, orig)  # never edits in place
        self.assertEqual(report["status"], "awaiting-rebuild-rewalk")
        self.assertEqual(report["remaining_after_patch"], [])
        self.assertEqual(ec.fix_loop(PLAN, runner=lambda p: (True, "walk ok"))["status"],
                         "closed")
        self.assertEqual(ec.fix_loop(PLAN, runner=lambda p: (False, "stuck"))["status"],
                         "still-open")

    def test_cli_fix_loop_refuses_overwrite(self):
        with tempfile.TemporaryDirectory() as d:
            plan = os.path.join(d, "plan.json"); json.dump(PLAN, open(plan, "w"))
            self.assertEqual(ec.main(["x", "fix-loop", plan,
                                      "--out-plan", plan]), 2)
            out = os.path.join(d, "fixed.json")
            self.assertEqual(ec.main(["x", "fix-loop", plan,
                                      "--out-plan", out]), 1)
            fixed = json.load(open(out))
            self.assertEqual(fixed["joins"][0]["trips"][0]["special"], 106)
            self.assertEqual(fixed["joins"][0]["rooms"][0]["light"], 160)
            self.assertEqual(json.load(open(plan)), PLAN)


class ReviewerGateTest(unittest.TestCase):
    def test_unpatchable_findings_not_clean(self):
        plan = {"joins": [{"name": "j", "route": [[0,0],[10,0]],
                           "things": [], "faces": [{"x": 3}]}]}
        r = ec.fix_loop(plan)
        self.assertEqual(r["status"], "work-order-needed")
        self.assertTrue(r["remaining_after_patch"])

    def test_guard_refuses_repo_and_existing(self):
        with tempfile.TemporaryDirectory() as d:
            os.mkdir(os.path.join(d, ".git"))
            with self.assertRaises(ValueError):
                ec._guard_out(os.path.join(d, "x.json"))
            f = os.path.join(d, "y.json"); open(f, "w").write("{}")
            os.rmdir(os.path.join(d, ".git"))
            with self.assertRaises(ValueError):
                ec._guard_out(f)

    def test_apply_patch_whitelist(self):
        with self.assertRaises(ValueError):
            ec.apply_patch(PLAN, [{"op": "set", "path": "joins.0.name",
                                   "value": "x"}])

if __name__ == "__main__":
    unittest.main()
