#!/usr/bin/env python3
"""Tests for qa_validate + manifest_verify. Run: python3 -m unittest discover -s tools/qa"""
import copy, json, os, sys, tempfile, unittest
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import manifest_verify as mv
import qa_validate as qv

HEAD = "463fecd61ed79f42bfd199987b7e034d62760e5a"
BASE = "db570dac91c0024c1d8127d67ff9aa603c149d50"
GOOD = {"date": "2026-12-19", "run": "swarm-r3-integration", "status": "pass",
        "head": HEAD, "base": BASE, "rollback": f"revert {HEAD}",
        "suite": "422/422", "demo_sync_claimed": False, "corpus_gated": 0,
        "anchor": "5eefbb22e32b6a45faf138e8ea0a5f2311e8ac2e7e1290fd719e350d15ea57a8",
        "anchor_note": "unchanged"}
NAME = "2026-12-19_swarm-r3.json"


class QaValidate(unittest.TestCase):
    def errs(self, d, name=NAME):
        return qv.validate(d, name)[0]

    def test_good_run_passes(self):
        self.assertEqual(self.errs(copy.deepcopy(GOOD)), [])

    def test_placeholder_head_rejected_r3_regression(self):
        d = copy.deepcopy(GOOD); d["head"] = "swarm-r3 integration commit on PR #11"
        self.assertTrue(any("placeholder" in e for e in self.errs(d)))

    def test_short_head_rejected(self):
        d = copy.deepcopy(GOOD); d["head"] = "463fecd"
        self.assertTrue(self.errs(d))

    def test_head_equals_base_rejected(self):
        d = copy.deepcopy(GOOD); d["base"] = HEAD
        self.assertTrue(any("head == base" in e for e in self.errs(d)))

    def test_rollback_must_name_head(self):
        d = copy.deepcopy(GOOD); d["rollback"] = "revert swarm-r3 integration commit"
        self.assertTrue(any("rollback" in e for e in self.errs(d)))

    def test_template_leftovers_rejected_in_filed_run(self):
        d = copy.deepcopy(GOOD); d["_template"] = "x"; d["eyes"] = "<N captures>"
        e = self.errs(d)
        self.assertTrue(any("_template" in x for x in e))
        self.assertTrue(any("placeholder" in x for x in e))

    def test_prose_angle_bracket_not_placeholder(self):
        d = copy.deepcopy(GOOD); d["note"] = "byte<3 per chase step, worsened"
        self.assertEqual(self.errs(d), [])

    def test_status_enum_d15(self):
        d = copy.deepcopy(GOOD); d["status"] = "pass-vm-leg"
        self.assertTrue(any("D15" in e for e in self.errs(d)))

    def test_legacy_status_is_warning_not_error(self):
        errs, warns = qv.validate({"status": "pass-vm-leg"}, "2026-12-18_swarm-all.json")
        self.assertEqual(errs, []); self.assertTrue(warns)

    def test_pass_with_red_suite_rejected(self):
        d = copy.deepcopy(GOOD); d["suite"] = "421/422"
        self.assertTrue(self.errs(d))

    def test_bool_int_demo_sync_fields_rejected(self):
        # R48: demo_sync_claimed=1 slipped past `is True`;
        # corpus_gated=true is not a count.
        d = copy.deepcopy(GOOD); d["demo_sync_claimed"] = 1
        self.assertTrue(any("must be bool" in e for e in self.errs(d)))
        d = copy.deepcopy(GOOD); d["corpus_gated"] = True
        self.assertTrue(any("corpus_gated" in e for e in self.errs(d)))

    def test_demo_sync_without_corpus_rejected(self):
        d = copy.deepcopy(GOOD); d["demo_sync_claimed"] = True
        self.assertTrue(any("demo-sync" in e for e in self.errs(d)))

    def test_template_placeholders_allowed_status_checked(self):
        d = {"_template": "t", "status": "pass", "base": BASE,
             "head": "<full 40-hex sha>", "rollback": "revert <head>"}
        self.assertEqual(qv.validate(d, "qa-template-round3.json")[0], [])
        d["status"] = "pass-vm-leg"
        self.assertTrue(qv.validate(d, "qa-template-round3.json")[0])

    def test_shipped_r2_r3_qa_valid(self):
        here = os.path.dirname(os.path.abspath(__file__))
        for rel in ("docs/qa/runs/2026-12-19_swarm-r3.json",
                    "docs/qa/runs/2026-12-18_swarm-r2.json",
                    "docs/qa/qa-template-round3.json"):
            p = os.path.join(here, "..", "..", rel)
            if os.path.exists(p):
                with open(p) as fh:
                    self.assertEqual(qv.validate(json.load(fh), p)[0], [], rel)


class ManifestVerify(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.root = os.path.join(self.tmp.name, "tree")
        os.makedirs(os.path.join(self.root, "sub"))
        for rel, data in (("a.txt", b"alpha"), ("sub/b.bin", b"\x00\x01\x02")):
            with open(os.path.join(self.root, rel), "wb") as fh:
                fh.write(data)

    def tearDown(self):
        self.tmp.cleanup()

    def test_create_verify_roundtrip_log_shape(self):
        m = mv.create_manifest(self.root, "drive-copy")
        log = mv.verify(self.root, m, manifest_sha256="f" * 64)
        self.assertEqual(log["verdict"], "pass")
        self.assertEqual(log["summary"]["ok"], 2)
        self.assertEqual(log["summary"]["expected_total_bytes"], 8)
        self.assertEqual(log["manifest_sha256"], "f" * 64)
        self.assertTrue(all(r["status"] == "ok" and
                            r["expected_sha256"] == r["actual_sha256"]
                            for r in log["files"]))

    def test_tamper_missing_extra_all_fail_closed(self):
        m = mv.create_manifest(self.root)
        with open(os.path.join(self.root, "a.txt"), "wb") as fh:
            fh.write(b"ALPHA")  # same length, different hash
        os.remove(os.path.join(self.root, "sub/b.bin"))
        with open(os.path.join(self.root, "stray.txt"), "w") as fh:
            fh.write("stray")
        log = mv.verify(self.root, m)
        self.assertEqual(log["verdict"], "fail")
        self.assertEqual(log["mismatched"], ["a.txt"])
        self.assertEqual(log["missing"], ["sub/b.bin"])
        self.assertEqual(log["extra"], ["stray.txt"])

    def test_allow_extra_still_logged(self):
        m = mv.create_manifest(self.root)
        with open(os.path.join(self.root, "stray.txt"), "w") as fh:
            fh.write("stray")
        log = mv.verify(self.root, m, allow_extra=True)
        self.assertEqual(log["verdict"], "pass")
        self.assertEqual(log["extra"], ["stray.txt"])

    def test_tampered_manifest_rejected(self):
        m = mv.create_manifest(self.root)
        m["entries"][0]["bytes"] += 1  # root/total no longer match
        with self.assertRaises(ValueError):
            mv.verify(self.root, m)

    def test_traversal_and_duplicate_paths_rejected(self):
        m = mv.create_manifest(self.root)
        bad = copy.deepcopy(m); bad["entries"][0]["path"] = "../escape"
        with self.assertRaises(ValueError):
            mv.verify(self.root, bad)
        dup = copy.deepcopy(m); dup["entries"].append(dict(dup["entries"][0]))
        with self.assertRaises(ValueError):
            mv.verify(self.root, dup)

    def test_symlink_rejected(self):
        os.symlink(os.path.join(self.root, "a.txt"),
                   os.path.join(self.root, "link.txt"))
        with self.assertRaises(ValueError):
            mv.create_manifest(self.root)

    def test_bool_bytes_and_counts_rejected(self):
        # R48: True == 1 must not pass as bytes/file_count/
        # total_bytes in a tampered manifest.
        single = os.path.join(self.tmp.name, "single")
        os.makedirs(single)
        with open(os.path.join(single, "one.txt"), "wb") as fh:
            fh.write(b"x")
        m = mv.create_manifest(single)  # 1 file, 1 byte
        for mutate in (
                lambda b: b["entries"][0].update(bytes=True),
                lambda b: b.update(file_count=True),
                lambda b: b.update(total_bytes=True)):
            bad = copy.deepcopy(m); mutate(bad)
            with self.assertRaises(ValueError):
                mv.verify(single, bad)

    def test_cli_roundtrip(self):
        man = os.path.join(self.tmp.name, "m.json")
        logp = os.path.join(self.tmp.name, "log.json")
        self.assertEqual(mv.main(["create", self.root, "--out", man,
                                  "--label", "x"]), 0)
        self.assertEqual(mv.main(["verify", self.root, man, "--log", logp]), 0)
        with open(logp) as fh:
            self.assertEqual(json.load(fh)["verdict"], "pass")


if __name__ == "__main__":
    unittest.main()
