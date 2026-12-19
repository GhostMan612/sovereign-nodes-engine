#!/usr/bin/env python3
"""R5 tests: install preflight diagnosis + route-b lump-equivalence.
Synthetic only: WADs built in-test from byte strings; no Doom port,
demo, or WAD payload. Real map22fix evidence lives as hashes in the
manifest declaration, verified by audit-equivalence against local
files outside git."""
import copy, json, os, pathlib, tempfile, unittest
import corpus_oracle as co
import oracle_harness as oh
from test_corpus_oracle_r3 import demo, wad, manifest_for

HERE = os.path.dirname(os.path.abspath(__file__))


def map_lumps(tag=b"A"):
    return [("MAP22", b"")] + [(n, tag * (i + 3))
                               for i, n in enumerate(oh.MAP_LUMPS)]


class Preflight(unittest.TestCase):
    def setUp(self):
        self.td = tempfile.TemporaryDirectory()
        self.addCleanup(self.td.cleanup)
        self.lists = os.path.join(self.td.name, "lists")
        self.sources = os.path.join(self.td.name, "sources")
        os.makedirs(self.lists); os.makedirs(self.sources)
        pathlib.Path(self.sources, "ubuntu.sources").write_text(
            "Types: deb\nURIs: http://archive.ubuntu.com/ubuntu\n"
            "Suites: noble noble-updates\n"
            "Components: main restricted universe multiverse\n")

    def test_empty_lists_is_precise_blocker(self):
        rep = oh.preflight(runner=lambda *a, **k: _R(0, ""),
                           lists_dir=self.lists,
                           sources_dir=self.sources, euid=0)
        self.assertFalse(rep["install_ready"])
        self.assertTrue(any("apt lists empty" in b
                            for b in rep["blockers"]))
        self.assertTrue(rep["apt_sources"]["universe_configured"])
        self.assertIsNone(rep["candidates"]["crispy"]["candidate"])
        self.assertTrue(any("apt-get update" in s
                            for s in rep["integrator_sequence"]))

    def test_populated_matching_candidates_ready(self):
        pathlib.Path(self.lists, "archive_Packages").write_text("x")
        def runner(cmd, **k):
            pkg = cmd[-1]
            ver = {"crispy-doom": "6.0-2build2",
                   "dsda-doom": "0.27.5+dfsg-1build2"}[pkg]
            return _R(0, f"{pkg}:\n  Candidate: {ver}\n")
        rep = oh.preflight(runner=runner, lists_dir=self.lists,
                           sources_dir=self.sources, euid=0)
        self.assertTrue(rep["install_ready"], rep["blockers"])

    def test_moved_candidate_and_nonroot_block(self):
        pathlib.Path(self.lists, "archive_Packages").write_text("x")
        rep = oh.preflight(
            runner=lambda *a, **k: _R(0, "crispy-doom:\n"
                                         "  Candidate: 9.9\n"),
            lists_dir=self.lists, sources_dir=self.sources, euid=1000)
        self.assertFalse(rep["install_ready"])
        self.assertTrue(any("not root" in b for b in rep["blockers"]))
        self.assertTrue(any("refresh pin" in b for b in rep["blockers"]))


class _R:
    def __init__(self, rc, out):
        self.returncode, self.stdout, self.stderr = rc, out, ""


class Equivalence(unittest.TestCase):
    def setUp(self):
        self.td = tempfile.TemporaryDirectory()
        self.addCleanup(self.td.cleanup)
        d = demo()
        # Synthetic IWAD: DEMO1 + MAP22 section; candidate PWAD = same
        # MAP22 section alone (route-b shape).
        self.iwad_bytes = wad([("DEMO1", d)] + map_lumps(),
                              magic=b"IWAD")
        self.iwad = os.path.join(self.td.name, "synth2.wad")
        pathlib.Path(self.iwad).write_bytes(self.iwad_bytes)
        self.cand = os.path.join(self.td.name, "map22fix.wad")
        pathlib.Path(self.cand).write_bytes(wad(map_lumps(), magic=b'PWAD'))
        m = manifest_for(d, self.iwad_bytes)
        e = m["entries"][0]
        e["id"] = "synth-map22"
        e["dependencies"][0]["filename"] = "synth2.wad"
        e["unresolved_dependencies"] = [{
            "filename": "map22fix.wad", "role": "pwad",
            "reason": "footer-declared, unpublished",
            "acquisition": {
                "payload_in_git": False, "owner": "integrator",
                "resolution_routes": ["b: equivalence", "c: re-record"],
                "fallback_decision": "Glenn denominator call",
                "equivalence": {
                    "candidate_source": "synthetic",
                    "candidate_bytes": os.path.getsize(self.cand),
                    "candidate_sha256": co.sha256_file(self.cand),
                    "lumps_matched": 11, "lumps_total": 11,
                    "provenance": "synthetic test",
                    "residual_unknown": "container identity unclaimed",
                    "accepted": False}}}]
        self.manifest = m

    def test_audit_all_match_unblocks_nothing(self):
        decl = oh.audit_equivalence(self.manifest, "synth-map22",
                                    self.iwad, self.cand)
        self.assertTrue(decl["all_match"])
        self.assertEqual((decl["lumps_matched"], decl["lumps_total"]),
                         (11, 11))
        self.assertFalse(decl["unblocks"]); self.assertFalse(decl["gates"])
        _, _, blocked = co.validate_manifest(self.manifest)
        self.assertIn("synth-map22", blocked)  # still blocked pre-accept

    def test_audit_refuses_divergent_and_extra_lumps(self):
        bad = os.path.join(self.td.name, "bad.wad")
        pathlib.Path(bad).write_bytes(wad(map_lumps(b'B'), magic=b'PWAD'))
        decl = oh.audit_equivalence(self.manifest, "synth-map22",
                                    self.iwad, bad)
        self.assertFalse(decl["all_match"])
        with self.assertRaises(ValueError):
            oh.resolve_dep_equivalence(
                self.manifest, "synth-map22", "map22fix.wad", self.iwad,
                bad, "src", "BSD-3-Clause", "integrator")
        extra = os.path.join(self.td.name, "extra.wad")
        pathlib.Path(extra).write_bytes(
            wad(map_lumps() + [('TEXTURE1', b'zz')], magic=b'PWAD'))
        with self.assertRaises(ValueError):
            oh.audit_equivalence(self.manifest, "synth-map22",
                                 self.iwad, extra)

    def test_acceptance_requires_named_acceptor_and_copy(self):
        with self.assertRaises(ValueError):
            oh.resolve_dep_equivalence(
                self.manifest, "synth-map22", "map22fix.wad", self.iwad,
                self.cand, "src", "BSD-3-Clause", "")
        new, dep, decl = oh.resolve_dep_equivalence(
            self.manifest, "synth-map22", "map22fix.wad", self.iwad,
            self.cand, "levels/map22.wad@v0.13.0", "BSD-3-Clause",
            "integrator")
        e = new["entries"][0]
        self.assertNotIn("unresolved_dependencies", e)
        self.assertEqual(e["status"], "probe")  # never promoted
        self.assertEqual(dep["redistribution"], "hash-only")
        self.assertIn("container identity", dep["source"])
        errs, _, blocked = co.validate_manifest(new)
        self.assertEqual(errs, []); self.assertNotIn("synth-map22", blocked)
        # Input manifest untouched.
        self.assertIn("unresolved_dependencies",
                      self.manifest["entries"][0])

    def test_validator_rejects_accepted_while_unresolved(self):
        m = copy.deepcopy(self.manifest)
        m["entries"][0]["unresolved_dependencies"][0]["acquisition"][
            "equivalence"]["accepted"] = True
        errs, _, _ = co.validate_manifest(m)
        self.assertTrue(any("accepted must be false" in e for e in errs))

    def test_shipped_manifest_declaration_complete_and_blocked(self):
        m = json.load(open(os.path.join(
            HERE, "corpus-manifest.example.json")))
        errs, _, blocked = co.validate_manifest(m)
        self.assertEqual(errs, [])
        self.assertEqual(blocked, {"freedoom2-demo3-map22"})
        eq = [e for e in m["entries"]
              if e["id"] == "freedoom2-demo3-map22"][0][
                  "unresolved_dependencies"][0]["acquisition"]["equivalence"]
        self.assertEqual((eq["lumps_matched"], eq["lumps_total"]), (11, 11))
        self.assertIs(eq["accepted"], False)
        self.assertIn("NO SYNC CLAIM", m["claim_scope"])


if __name__ == "__main__":
    unittest.main()
