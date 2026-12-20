#!/usr/bin/env python3
"""Tests for review_packet generate/validate.
Run: python3 -m unittest discover -s tools/qa -p 'test_review_packet.py'
Synthetic git repo only; no Doom source, no payloads (clean-room).
"""
import argparse, copy, json, os, subprocess, sys, tempfile, unittest
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import review_packet as rp


def sh(cwd, *args):
    subprocess.run(args, cwd=cwd, check=True, capture_output=True,
                   env={**os.environ, "GIT_AUTHOR_NAME": "t",
                        "GIT_AUTHOR_EMAIL": "t@t", "GIT_COMMITTER_NAME": "t",
                        "GIT_COMMITTER_EMAIL": "t@t"})


def write(root, rel, text):
    p = os.path.join(root, rel)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, "w") as fh:
        fh.write(text)


class Packet(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.repo = os.path.join(self.tmp.name, "repo")
        os.makedirs(self.repo)
        sh(self.repo, "git", "init", "-q")
        write(self.repo, "engine/src/main/A.kt", "// no BYO/import/SAF here\nclass A\n")
        write(self.repo, "engine/src/test/ATest.kt", "class ATest {\n @Test fun a() {}\n}\n")
        sh(self.repo, "git", "add", "-A"); sh(self.repo, "git", "commit", "-qm", "base")
        self.base = rp.resolve(self.repo, "HEAD")
        # lane01 + lane02 both touch A.kt (overlap); lane02 adds a test.
        write(self.repo, "engine/src/main/A.kt", "// no BYO/import/SAF here\nclass A { val x = 1 }\n")
        write(self.repo, "engine/src/test/ATest.kt",
              "class ATest {\n @Test fun a() {}\n @Test fun b() {}\n}\n")
        write(self.repo, "docs/note.md", "note\n")
        sh(self.repo, "git", "add", "-A"); sh(self.repo, "git", "commit", "-qm", "head")
        self.head = rp.resolve(self.repo, "HEAD")
        self.lanes = os.path.join(self.tmp.name, "swarm")
        write(self.lanes, "lane01-x/lane01.patch",
              "diff --git a/engine/src/main/A.kt b/engine/src/main/A.kt\n")
        write(self.lanes, "lane02-y/lane02.patch",
              "diff --git a/engine/src/main/A.kt b/engine/src/main/A.kt\n"
              "diff --git a/engine/src/test/ATest.kt b/engine/src/test/ATest.kt\n"
              "diff --git a/docs/note.md b/docs/note.md\n")
        self.qa = os.path.join(self.tmp.name, "qa.json")
        write(self.tmp.name, "qa.json", json.dumps(
            {"run": "synthetic", "status": "pass", "base": self.base,
             "head": self.head, "suite": "2/2", "suite_base": "1/1",
             "corpus": "0/8", "corpus_gated": 0,
             "demo_sync_claimed": False, "production_sources": 1,
             "review_packet": {"diff_files_integration": 3,
                               "schema_version": 2,
                               "lanes_expected": ["lane01-x", "lane02-y"],
                               "lanes_discovered": ["lane01-x", "lane02-y"],
                               "missing_lanes": []},
             "anchor": "a" * 64, "anchor_note": "unchanged"}))
        self.suite_log = os.path.join(self.tmp.name, "test.log")
        write(self.tmp.name, "test.log",
              "[ 0 tests skipped ]\n[ 2 tests successful ]\n[ 0 tests failed ]\n")
        self.drive = os.path.join(self.tmp.name, "drive.json")
        write(self.tmp.name, "drive.json", json.dumps(
            {"top_id": "x", "top_shared": False, "files": [
                {"path": "a", "bytes": 3, "md5_local": "m",
                 "md5_drive": "m", "shared": False, "ok": True}]}))
        # Sibling qa_validate.py exists in-repo; in this isolated test dir
        # point at a stub that prints the validator summary line.
        self.qv = os.path.join(self.tmp.name, "qa_validate.py")
        write(self.tmp.name, "qa_validate.py",
              "print('qa_validate: 1 file(s), 0 error(s), 0 warning(s) -> OK')\n")

    def tearDown(self):
        self.tmp.cleanup()

    def gen(self, **over):
        kw = dict(repo=self.repo, base=self.base, head=self.head, qa_head=None,
                  round="synthetic", lanes_dir=self.lanes, lane_patch=None,
                  separate_lane=None, loose_file=None, dropped_file=None,
                  expect_lane=["lane01-x", "lane02-y"], expect_lanes=None,
                  qa_json=self.qa, qa_validator=self.qv,
                  suite_log=[f"core={self.suite_log}"], drive_log=self.drive,
                  out=os.path.join(self.tmp.name, "REVIEW-PACKET.json"))
        kw.update(over)
        return rp.generate(argparse.Namespace(**kw))

    def test_full_packet_validates_and_meets_metric(self):
        p = self.gen()
        errs, warns = rp.validate(p, self.repo, self.lanes, None, self.qa,
                                  self.drive, [f"core={self.suite_log}"],
                                  strict=True)
        self.assertEqual((errs, warns), ([], []))
        plan = p["review_plan"]
        self.assertEqual(plan["baseline_hand_derivations"], 11)
        self.assertEqual(plan["manual_count"], 2)  # 2 conflict judgments
        self.assertEqual(plan["reduction_pct"], 81.8)
        self.assertTrue(p["lane_coverage"]["complete"])
        self.assertIsNone(p["pr_diff"])  # no qa_head supplied
        self.assertTrue(plan["target_met"])
        self.assertEqual(p["test_annotations"]["base_total"], 1)
        self.assertEqual(p["test_annotations"]["head_total"], 2)
        self.assertEqual(p["overlaps"],
                         [{"path": "engine/src/main/A.kt",
                           "lanes": ["lane01-x", "lane02-y"]}])
        self.assertTrue(p["lane_coverage"]["all_present"])
        # comment mentioning BYO is classified, not forbidden
        self.assertEqual(p["hygiene"]["byo_forbidden_hits"], [])
        self.assertEqual(p["production_sources"]["head"]["total"], 1)

    def test_tampered_packet_fails_even_with_recomputed_hash(self):
        p = self.gen()
        p["diff"]["files"][0]["insertions"] += 1
        p["diff"]["insertions"] += 1  # internally consistent again
        p["packet_sha256"] = rp.canonical_sha(p)
        errs, _ = rp.validate(p, self.repo)
        self.assertTrue(any("diff.files does not match" in e for e in errs))

    def test_edited_packet_fails_hash(self):
        p = self.gen(); p["round"] = "forged"
        errs, _ = rp.validate(p)
        self.assertTrue(any("packet_sha256" in e for e in errs))

    def test_dropped_lane_file_is_error(self):
        write(self.lanes, "lane03-z/lane03.patch",
              "diff --git a/engine/src/main/Gone.kt b/engine/src/main/Gone.kt\n")
        p = self.gen()
        self.assertEqual(p["lane_coverage"]["missing_total"], 1)
        errs, _ = rp.validate(p, self.repo, self.lanes)
        self.assertTrue(any("silently dropped" in e for e in errs))

    def test_missing_inputs_shrink_reduction_honestly(self):
        p = self.gen(lanes_dir=None, expect_lane=None, qa_json=None,
                     suite_log=None, drive_log=None)
        plan = p["review_plan"]
        # 2 conflicts + lane-coverage/suite/anchor/qa-validator/drive/drift
        self.assertEqual(plan["manual_count"], 8)
        self.assertFalse(plan["target_met"])
        errs, warns = rp.validate(p)
        self.assertEqual(errs, [])
        self.assertTrue(any("unverified" in w for w in warns))
        errs, _ = rp.validate(p, strict=True)
        self.assertTrue(errs)

    def test_demo_sync_overclaim_rejected(self):
        p = self.gen()
        p["qa"]["claims"]["demo_sync_claimed"] = True
        p["packet_sha256"] = rp.canonical_sha(p)
        errs, _ = rp.validate(p)
        self.assertTrue(any("demo-sync" in e for e in errs))

    def test_payload_and_byo_code_flagged(self):
        write(self.repo, "engine/src/main/B.kt",
              "class B { fun f() = OpenDocument() }\n")
        write(self.repo, "assets/x.wad", "not a real wad\n")
        sh(self.repo, "git", "add", "-A"); sh(self.repo, "git", "commit", "-qm", "bad")
        p = self.gen(head=rp.resolve(self.repo, "HEAD"), qa_json=None)
        errs, _ = rp.validate(p)
        self.assertTrue(any("payload" in e for e in errs))
        self.assertTrue(any("BYO" in e for e in errs))

    def test_base_not_ancestor_refused(self):
        with self.assertRaises(ValueError):
            self.gen(base=self.head, head=self.base)

    def test_schema_file_is_valid_json_with_required_sections(self):
        here = os.path.dirname(os.path.abspath(__file__))
        with open(os.path.join(here, "review-packet.schema.json")) as fh:
            schema = json.load(fh)
        p = self.gen()
        for key in schema["required"]:
            self.assertIn(key, p)

    def test_all_lanes_across_dirs_separate_and_loose(self):
        # R6 failure shape: second round dir + separate-track lane +
        # loose test file must all be modeled, none invisible.
        other = os.path.join(self.tmp.name, "swarm-b")
        write(other, "lane03-z/lane03.patch",
              "diff --git a/docs/note.md b/docs/note.md\n")
        write(self.tmp.name, "harness.patch",
              "diff --git a/prototype/emit.py b/prototype/emit.py\n")
        qa2 = os.path.join(self.tmp.name, "qa2.json")
        with open(self.qa) as fh:
            qa_data = json.load(fh)
        qa_data["review_packet"]["lanes_expected"] = \
            qa_data["review_packet"]["lanes_discovered"] = \
            ["lane01-x", "lane02-y", "lane03-z", "lane09-harness"]
        write(self.tmp.name, "qa2.json", json.dumps(qa_data))
        p = self.gen(
            lanes_dir=[self.lanes, other], qa_json=qa2,
            separate_lane=[f"lane09-harness={self.tmp.name}/harness.patch"],
            loose_file=["lane01-x=docs/note.md"],
            expect_lane=["lane01-x", "lane02-y", "lane03-z", "lane09-harness"])
        cov = p["lane_coverage"]
        self.assertTrue(cov["complete"])
        self.assertEqual(cov["separate_track_lanes"], ["lane09-harness"])
        self.assertEqual(cov["missing_total"], 0)  # separate exempt
        self.assertEqual(cov["loose_files_total"], 1)
        # docs/note.md now overlaps lane01 (loose) + lane02 + lane03
        self.assertIn({"path": "docs/note.md",
                       "lanes": ["lane01-x", "lane02-y", "lane03-z"]},
                      p["overlaps"])
        errs, warns = rp.validate(
            p, self.repo, [self.lanes, other], None, qa2, self.drive,
            [f"core={self.suite_log}"], strict=True,
            separate_lane=[f"lane09-harness={self.tmp.name}/harness.patch"],
            loose_file=["lane01-x=docs/note.md"])
        self.assertEqual((errs, warns), ([], []))

    def test_missing_expected_lane_is_error_not_silent(self):
        # Pointing at one dir only (R6 lane09-only) must fail validate.
        p = self.gen(expect_lane=["lane01-x", "lane02-y", "lane03-z"])
        self.assertEqual(p["lane_coverage"]["missing_lanes"], ["lane03-z"])
        self.assertFalse(p["lane_coverage"]["complete"])
        errs, _ = rp.validate(p)
        self.assertTrue(any("not discovered" in e for e in errs))
        p2 = self.gen(expect_lane=None, expect_lanes=9)
        errs, _ = rp.validate(p2)
        self.assertTrue(any("expected 9 lanes" in e for e in errs))
        p3 = self.gen(expect_lane=None)
        errs, warns = rp.validate(p3)
        self.assertEqual(errs, [])
        self.assertTrue(any("expectation unspecified" in w for w in warns))
        errs, _ = rp.validate(p3, strict=True)
        self.assertTrue(any("expectation unspecified" in e for e in errs))
        # and lane-coverage drops out of automated without expectation
        self.assertNotIn("lane-coverage", p3["review_plan"]["automated"])

    def test_dropped_file_named_not_missing(self):
        # R6 B07 MediaPlayerDeck: intentionally dropped section must
        # be named, so missing_total remains a real alarm.
        write(self.lanes, "lane04-drop/lane04.patch",
              "diff --git a/docs/note.md b/docs/note.md\n"
              "diff --git a/engine/src/main/Dead.kt b/engine/src/main/Dead.kt\n")
        p = self.gen(expect_lane=["lane01-x", "lane02-y", "lane04-drop"],
                     dropped_file=["lane04-drop=engine/src/main/Dead.kt"])
        self.assertEqual(p["lane_coverage"]["missing_total"], 0)
        self.assertEqual(p["lane_coverage"]["dropped_files_total"], 1)
        errs, _ = rp.validate(p, self.repo, self.lanes,
                              dropped_file=["lane04-drop=engine/src/main/Dead.kt"])
        self.assertFalse(any("dropped" in e or "missing" in e
                             for e in errs), errs)

    def test_loose_file_unknown_lane_refused(self):
        with self.assertRaises(ValueError):
            self.gen(loose_file=["lane99-nope=docs/note.md"])

    def test_pr_diff_counts_qa_followup(self):
        # R6 finding 2: integration 3 files, QA follow-up +1 => PR 4.
        write(self.repo, "docs/qa/runs/x.json", "{}\n")
        sh(self.repo, "git", "add", "-A")
        sh(self.repo, "git", "commit", "-qm", "qa follow-up")
        qh = rp.resolve(self.repo, "HEAD")
        p = self.gen(qa_head=qh)
        self.assertEqual(p["diff"]["files_changed"], 3)
        self.assertIn("base..head", p["diff"]["scope"])
        self.assertEqual(p["qa_head"]["files_changed"], 1)
        self.assertEqual(p["pr_diff"]["files_changed"], 4)
        errs, _ = rp.validate(p, self.repo, self.lanes)
        self.assertFalse(any("pr_diff" in e or "qa_head" in e
                             for e in errs), errs)
        # QA-stated PR total must match computed pr_diff (R8 cross-check)
        p["qa"]["claims"]["review_packet"]["diff_files_pr_total"] = 99
        p["packet_sha256"] = rp.canonical_sha(p)
        errs, _ = rp.validate(p)
        self.assertTrue(any("diff_files_pr_total 99 != computed 4" in e
                            for e in errs), errs)

    def test_rename_in_subdir_path_accurate(self):
        sh(self.repo, "git", "mv", "docs/note.md", "docs/renamed note.md")
        sh(self.repo, "git", "commit", "-qm", "rename")
        files = rp.diff_files(self.repo, self.head,
                              rp.resolve(self.repo, "HEAD"))
        self.assertEqual([f["path"] for f in files], ["docs/renamed note.md"])
        self.assertEqual(files[0]["renamed_from"], "docs/note.md")
        self.assertTrue(files[0]["status"].startswith("R"))

    def test_plain_diff_deletion_parsed(self):
        text = ("--- a/engine/src/main/Gone.kt\n+++ /dev/null\n"
                 "@@ -1 +0,0 @@\n-class Gone\n"
                 "--- a/docs/old.md\t2026-12-19\n"
                 "+++ b/docs/new.md\t2026-12-19\n")
        self.assertEqual(rp.parse_patch_files(text),
                         ["docs/new.md", "engine/src/main/Gone.kt"])

    def test_prep_grep_flags_untouched_test_asserting_changed_constant(self):
        # Base test asserts BUDGET_CAP/600; lane changes both and does
        # not touch the test => flagged. A touched test is excluded.
        write(self.repo, "engine/src/main/B.kt",
              "class B { companion object { const val BUDGET_CAP = 600 } }\n")
        write(self.repo, "engine/src/test/BTest.kt",
              "class BTest { @Test fun cap() { check(B.BUDGET_CAP == 600) } }\n")
        sh(self.repo, "git", "add", "-A")
        sh(self.repo, "git", "commit", "-qm", "cap")
        base2 = rp.resolve(self.repo, "HEAD")
        write(self.lanes, "lane05-cap/lane05.patch",
              "diff --git a/engine/src/main/B.kt b/engine/src/main/B.kt\n"
              "--- a/engine/src/main/B.kt\n+++ b/engine/src/main/B.kt\n"
              "@@ -1 +1 @@\n"
              "-class B { companion object { const val BUDGET_CAP = 600 } }\n"
              "+class B { companion object { const val BUDGET_CAP = 400 } }\n"
              "diff --git a/engine/src/test/ATest.kt b/engine/src/test/ATest.kt\n")
        specs = rp.discover_lanes([self.lanes], None)
        specs = [s for s in specs if s["lane"] == "lane05-cap"]
        drift = rp.expectation_drift(
            self.repo, base2, specs, {"engine/src/main/B.kt",
                                      "engine/src/test/ATest.kt"})
        self.assertEqual([c["name"] for c in drift["changed_constants"]],
                         ["BUDGET_CAP"])
        self.assertEqual(drift["changed_constants"][0]["old"], "600 } }")
        self.assertEqual(drift["flagged_files"], ["engine/src/test/BTest.kt"])
        self.assertTrue(any(h["token"] == "BUDGET_CAP"
                            for h in drift["flagged_tests"]))
        # CLI prep: exit 0 advisory, 1 with --fail-on-flag
        argv = ["prep", "--repo", self.repo, "--base", base2,
                "--lanes-dir", os.path.join(self.lanes, "lane05-cap")]
        self.assertEqual(rp.main(argv), 0)
        self.assertEqual(rp.main(argv + ["--fail-on-flag"]), 1)

    def test_duplicate_lane_names_qualified_by_source(self):
        other = os.path.join(self.tmp.name, "swarm-b")
        write(other, "lane01-x/lane01.patch",
              "diff --git a/docs/note.md b/docs/note.md\n")
        specs = rp.discover_lanes([self.lanes, other], None)
        names = sorted(s["lane"] for s in specs)
        self.assertIn("swarm/lane01-x", names)
        self.assertIn("swarm-b/lane01-x", names)

    def test_qa_production_sources_mismatch_rejected_r7_shape(self):
        # R7 MINOR: QA claimed 59, packet computed 60, strict passed.
        # Synthetic shape: claim one less than computed head total (1).
        p = self.gen()
        self.assertEqual(p["production_sources"]["head"]["total"], 1)
        p["qa"]["claims"]["production_sources"] = 0
        p["packet_sha256"] = rp.canonical_sha(p)
        errs, _ = rp.validate(p, strict=True)
        self.assertTrue(any("production_sources 0 != computed head "
                            "total 1" in e for e in errs), errs)
        # Non-integer / bool claims are not counts.
        for bad in ("1", True, 1.0):
            p["qa"]["claims"]["production_sources"] = bad
            p["packet_sha256"] = rp.canonical_sha(p)
            errs, _ = rp.validate(p)
            self.assertTrue(any("not an integer" in e for e in errs), bad)

    def test_qa_numeric_claims_crosschecked(self):
        cases = [
            ("suite", "3/3", "suite total 3"),
            ("suite", "1/2", "not all-green"),
            ("suite_base", "2/2", "suite_base total 2"),
            ("corpus", "1/8", "corpus 1/8 inconsistent"),
            ("anchor", "xyz", "not a 64-hex"),
            ("anchor_note", "moved", "anchor_note"),
        ]
        for field, value, needle in cases:
            p = self.gen()
            p["qa"]["claims"][field] = value
            p["packet_sha256"] = rp.canonical_sha(p)
            errs, _ = rp.validate(p)
            self.assertTrue(any(needle in e for e in errs),
                            (field, value, errs))
        p = self.gen()
        p["qa"]["claims"]["review_packet"]["diff_files_integration"] = 99
        p["qa"]["claims"]["review_packet"]["lanes_expected"] = ["lane01-x"]
        p["packet_sha256"] = rp.canonical_sha(p)
        errs, _ = rp.validate(p)
        self.assertTrue(any("diff_files_integration 99" in e
                            for e in errs), errs)
        self.assertTrue(any("lanes_expected" in e for e in errs), errs)

    def test_qa_missing_numeric_claim_unverified_strict_fails(self):
        for field in ("production_sources", "suite", "suite_base",
                      "corpus"):
            p = self.gen()
            del p["qa"]["claims"][field]
            if field == "corpus":
                del p["qa"]["claims"]["corpus_gated"]
            p["packet_sha256"] = rp.canonical_sha(p)
            errs, warns = rp.validate(p)
            self.assertFalse(any(field in e for e in errs), (field, errs))
            self.assertTrue(any(field in w and "unverified" in w
                                for w in warns), (field, warns))
            errs, _ = rp.validate(p, strict=True)
            self.assertTrue(any(field in e and "unverified" in e
                                for e in errs), (field, errs))
        # null production_sources (template placeholder) likewise
        p = self.gen()
        p["qa"]["claims"]["production_sources"] = None
        p["packet_sha256"] = rp.canonical_sha(p)
        errs, _ = rp.validate(p, strict=True)
        self.assertTrue(any("production_sources" in e for e in errs))

    def test_counts_subcommand_derives_qa_fields(self):
        import contextlib, io
        buf = io.StringIO()
        with contextlib.redirect_stdout(buf):
            rc = rp.main(["counts", "--repo", self.repo, "--base",
                          self.base, "--head", self.head, "--json"])
        self.assertEqual(rc, 0)
        out = json.loads(buf.getvalue())
        self.assertEqual(out["production_sources"], 1)
        self.assertEqual(out["production_sources_base"], 1)
        self.assertEqual(out["suite_base_total"], 1)
        self.assertEqual(out["suite_total_expected"], 2)
        buf = io.StringIO()
        with contextlib.redirect_stdout(buf):
            self.assertEqual(rp.main(
                ["counts", "--repo", self.repo, "--base", self.base,
                 "--head", self.head]), 0)
        self.assertIn("production_sources 1 -> 1", buf.getvalue())

    def test_unittest_style_suite_log_parsed(self):
        write(self.tmp.name, "py.log", "Ran 20 tests in 0.1s\n\nOK\n")
        e = rp.parse_suite_log("qa", os.path.join(self.tmp.name, "py.log"))
        self.assertEqual((e["passed"], e["failed"]), (20, 0))


if __name__ == "__main__":
    unittest.main()
