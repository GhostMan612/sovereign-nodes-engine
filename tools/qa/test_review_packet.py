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
             "head": self.head, "suite": "2/2", "corpus_gated": 0,
             "demo_sync_claimed": False,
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
        self.assertEqual(plan["baseline_hand_derivations"], 10)
        self.assertEqual(plan["manual_count"], 2)  # 2 conflict judgments
        self.assertEqual(plan["reduction_pct"], 80.0)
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
        p = self.gen(lanes_dir=None, qa_json=None, suite_log=None,
                     drive_log=None)
        plan = p["review_plan"]
        self.assertEqual(plan["manual_count"], 7)  # 2 conflicts + 5 unverified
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

    def test_unittest_style_suite_log_parsed(self):
        write(self.tmp.name, "py.log", "Ran 20 tests in 0.1s\n\nOK\n")
        e = rp.parse_suite_log("qa", os.path.join(self.tmp.name, "py.log"))
        self.assertEqual((e["passed"], e["failed"]), (20, 0))


if __name__ == "__main__":
    unittest.main()
