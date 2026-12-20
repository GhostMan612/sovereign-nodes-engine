#!/usr/bin/env python3
"""R4 tests: oracle harness install/probe/extract/run/resolve-dep.
Synthetic only: fake reference binary is our own script that writes a
statdump; no Doom port, demo, or WAD payload is involved."""
import copy, json, os, pathlib, stat, tempfile, unittest
import corpus_oracle as co
import oracle_harness as oh
from test_corpus_oracle_r3 import demo, wad, manifest_for

HERE = os.path.dirname(os.path.abspath(__file__))

FAKE_PORT = """#!/usr/bin/env python3
import sys
args = sys.argv[1:]
out = args[args.index("-statdump") + 1]
with open(out, "w") as fh:
    fh.write("kills 3\\nitems 1\\n")
"""


class HarnessBase(unittest.TestCase):
    def setUp(self):
        self.td = tempfile.TemporaryDirectory()
        self.addCleanup(self.td.cleanup)
        d = demo()
        self.wad_bytes = wad([("DEMO1", d), ("PLAYPAL", b"\0" * 10)])
        self.wad_path = os.path.join(self.td.name, "synth.wad")
        pathlib.Path(self.wad_path).write_bytes(self.wad_bytes)
        self.manifest = manifest_for(d, self.wad_bytes)
        self.binary = os.path.join(self.td.name, "fake-doom")
        pathlib.Path(self.binary).write_text(FAKE_PORT)
        os.chmod(self.binary, os.stat(self.binary).st_mode | stat.S_IEXEC)
        self.sandbox = os.path.join(self.td.name, "sandbox")


class ProbeInstall(HarnessBase):
    def test_probe_absent_and_present(self):
        rec = oh.probe_port("crispy", binary="/nonexistent/crispy-doom")
        self.assertFalse(rec["present"])
        self.assertIsNone(rec["binary_sha256"])
        rec = oh.probe_port("crispy", binary=self.binary,
                            runner=lambda *a, **k: _R(1, ""))
        self.assertTrue(rec["present"])
        self.assertEqual(rec["binary_sha256"], co.sha256_file(self.binary))
        self.assertFalse(rec["version_matches_pin"])

    def test_apt_candidate_parse(self):
        text = ("crispy-doom:\n  Installed: (none)\n"
                "  Candidate: 6.0-2build2\n  Version table:\n"
                "dsda-doom:\n  Candidate: (none)\n")
        self.assertEqual(oh.parse_apt_candidate(text, "crispy-doom"),
                         "6.0-2build2")
        self.assertIsNone(oh.parse_apt_candidate(text, "dsda-doom"))
        self.assertIsNone(oh.parse_apt_candidate("", "crispy-doom"))

    def test_install_dry_run_and_refusals(self):
        ok, rep = oh.install_ports(["crispy", "dsda"])
        self.assertTrue(ok)
        self.assertFalse(rep["executed"])
        self.assertIn("crispy-doom=6.0-2build2", rep["commands"][0])
        # execute without confirm refuses before touching apt
        ok, rep = oh.install_ports(["crispy"], execute=True)
        self.assertFalse(ok)
        self.assertTrue(any("confirm" in r for r in rep["refusals"]))
        # candidate != pin refuses (empty apt lists on this VM included)
        if os.geteuid() == 0:
            ok, rep = oh.install_ports(
                ["crispy"], execute=True, confirm=True,
                runner=lambda *a, **k: _R(0, "crispy-doom:\n"
                                          "  Candidate: (none)\n"))
            self.assertFalse(ok)
            self.assertTrue(any("candidate" in r for r in rep["refusals"]))


class _R:
    def __init__(self, rc, out):
        self.returncode, self.stdout, self.stderr = rc, out, ""


class ExtractRun(HarnessBase):
    def test_extract_hash_checked_and_git_refused(self):
        entry = self.manifest["entries"][0]
        out = oh.extract_demo(entry, self.wad_path, self.sandbox)
        self.assertEqual(co.sha256_file(out), entry["demo"]["sha256"])
        bad = os.path.join(self.td.name, "bad.wad")
        pathlib.Path(bad).write_bytes(wad([("DEMO1", demo(tics=9))]))
        with self.assertRaises(ValueError):
            oh.extract_demo(entry, bad, self.sandbox)
        gitdir = os.path.join(self.td.name, "repo")
        os.makedirs(os.path.join(gitdir, ".git"))
        with self.assertRaisesRegex(ValueError, "git tree"):
            oh.extract_demo(entry, self.wad_path,
                            os.path.join(gitdir, "sandbox"))

    def test_run_dry_then_execute_identical_then_ingest(self):
        recs = oh.run_entry(self.manifest, "synthetic-demo1", "crispy",
                            self.binary, "6.0-2build2",
                            {"synth.wad": self.wad_path}, {}, self.sandbox)
        self.assertTrue(all(not r["executed"] for r in recs))
        recs = oh.run_entry(self.manifest, "synthetic-demo1", "crispy",
                            self.binary, "6.0-2build2",
                            {"synth.wad": self.wad_path}, {}, self.sandbox,
                            runs=2, execute=True)
        self.assertEqual(len({r["statdump_sha256"] for r in recs}), 1)
        oracle = co.ingest_oracle_runs(self.manifest["entries"][0], recs)
        self.assertEqual(oracle["status"], "pending-checkpoints")

    def test_run_refusals(self):
        m = copy.deepcopy(self.manifest)
        m["entries"][0]["unresolved_dependencies"] = [
            {"filename": "map22fix.wad", "reason": "footer"}]
        with self.assertRaisesRegex(ValueError, "blocked"):
            oh.run_entry(m, "synthetic-demo1", "crispy", self.binary,
                         "6.0-2build2", {"synth.wad": self.wad_path}, {},
                         self.sandbox, execute=True)
        for kw in ({"runs": 1}, {"version": "unknown"}):
            args = dict(runs=2, version="6.0-2build2"); args.update(kw)
            with self.assertRaises(ValueError):
                oh.run_entry(self.manifest, "synthetic-demo1", "crispy",
                             self.binary, args["version"],
                             {"synth.wad": self.wad_path}, {},
                             self.sandbox, runs=args["runs"], execute=True)


class ResolveDep(HarnessBase):
    def manifest_blocked(self):
        m = copy.deepcopy(self.manifest)
        e = m["entries"][0]
        # footer-shaped: MAP22 entry is synthetic here; complevel rules
        # only need the unresolved declaration to resolve against
        e["unresolved_dependencies"] = [{
            "filename": "map22fix.wad", "role": "pwad",
            "reason": "footer CMDLINE",
            "acquisition": {"payload_in_git": False, "owner": "x",
                            "resolution_routes": ["a", "b"],
                            "fallback_decision": "Glenn"}}]
        return m

    def test_resolve_pins_and_unblocks_without_gating(self):
        fix = os.path.join(self.td.name, "map22fix.wad")
        pathlib.Path(fix).write_bytes(
            wad([("MAP22", b"")] +
                [(n, b"\0" * 10) for n in oh.MAP_LUMPS],
                magic=b"PWAD"))
        m = self.manifest_blocked()
        new, dep = oh.resolve_dependency(
            m, "synthetic-demo1", "map22fix.wad", fix,
            "https://example.invalid/freedoom", "BSD-3-Clause")
        e = new["entries"][0]
        self.assertNotIn("unresolved_dependencies", e)
        self.assertEqual(e["status"], "probe")  # unblocked, NOT gated
        self.assertEqual(dep["sha256"], co.sha256_file(fix))
        self.assertEqual(co.validate_manifest(new)[0], [])
        # input untouched
        self.assertIn("unresolved_dependencies", m["entries"][0])

    def test_resolve_refusals(self):
        m = self.manifest_blocked()
        no_map = os.path.join(self.td.name, "map22fix.wad")
        pathlib.Path(no_map).write_bytes(wad([("MAP01", b"\0" * 4)],
                                             magic=b"PWAD"))
        with self.assertRaisesRegex(ValueError, "MAP22"):
            oh.resolve_dependency(m, "synthetic-demo1", "map22fix.wad",
                                  no_map, "src", "BSD-3-Clause")
        iwad = os.path.join(self.td.name, "x.wad")
        pathlib.Path(iwad).write_bytes(wad([("MAP22", b"\0" * 4)]))
        with self.assertRaisesRegex(ValueError, "PWAD"):
            oh.resolve_dependency(m, "synthetic-demo1", "map22fix.wad",
                                  iwad, "src", "BSD-3-Clause")
        with self.assertRaises(ValueError):
            oh.resolve_dependency(m, "synthetic-demo1", "map22fix.wad",
                                  no_map, "", "")


class ValidatorR4(unittest.TestCase):
    def test_acquisition_declaration_rules(self):
        with open(os.path.join(HERE, "corpus-manifest.example.json")) as fh:
            m = json.load(fh)
        errs, _, blocked = co.validate_manifest(m)
        self.assertEqual((errs, blocked), ([], {"freedoom2-demo3-map22"}))
        acq = m["entries"][6]["unresolved_dependencies"][0]["acquisition"]
        self.assertIs(acq["payload_in_git"], False)
        for mutate in (
                lambda a: a.update(payload_in_git=True),
                lambda a: a.update(resolution_routes=["only-one"]),
                lambda a: a.pop("fallback_decision"),
                lambda a: a.pop("owner")):
            m2 = copy.deepcopy(m)
            mutate(m2["entries"][6]["unresolved_dependencies"][0]
                   ["acquisition"])
            self.assertTrue(co.validate_manifest(m2)[0])

    def test_placeholder_binary_hash_rejected(self):
        d = demo(); w = wad([("DEMO1", d)])
        m = manifest_for(d, w)
        m["entries"][0]["status"] = "oracle-pending"
        m["entries"][0]["oracle"] = {
            "status": "pending-checkpoints", "run_count": 2,
            "statdump_sha256": "a" * 64, "binary_sha256": ["TBD"],
            "argv": ["x"], "checkpoints": []}
        self.assertTrue(any("binary_sha256" in e
                            for e in co.validate_manifest(m)[0]))


if __name__ == "__main__":
    unittest.main()
