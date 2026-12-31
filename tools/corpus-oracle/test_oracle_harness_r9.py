#!/usr/bin/env python3
"""R9 strict tests: equivalence acceptance binding, oracle preflight,
run-record binding. Synthetic only; corpus stays 0/8, MAP22
accepted:false in the shipped manifest (asserted, never flipped)."""
import copy, json, os, pathlib, struct, tempfile, unittest
import corpus_oracle as co
import oracle_harness as oh
from test_corpus_oracle_r3 import demo, wad, manifest_for, run
from test_oracle_harness_r5 import map_lumps
import test_oracle_harness_r5 as _r5

HERE = os.path.dirname(os.path.abspath(__file__))


class EquivalenceBinding(unittest.TestCase):
    """Reuse the R5 synthetic MAP22 fixture (setUp only)."""
    setUp = _r5.Equivalence.setUp

    def resolve(self, manifest=None, cand=None, source="src",
                licence="BSD-3-Clause", who="integrator"):
        return oh.resolve_dep_equivalence(
            manifest or self.manifest, "synth-map22", "map22fix.wad",
            self.iwad, cand or self.cand, source, licence, who)

    def test_candidate_must_match_declared_pin(self):
        # Same lump content, different container bytes (trailing pad
        # via a longer directory is impossible; rebuild with lump
        # order preserved but extra zero-size lump is refused by
        # audit, so instead tamper the declared pin): acceptance
        # binds to the declaration, not to any equivalent file.
        m = copy.deepcopy(self.manifest)
        eq = m["entries"][0]["unresolved_dependencies"][0][
            "acquisition"]["equivalence"]
        eq["candidate_sha256"] = "b" * 64
        with self.assertRaisesRegex(ValueError, "declared candidate"):
            self.resolve(manifest=m)
        m2 = copy.deepcopy(self.manifest)
        m2["entries"][0]["unresolved_dependencies"][0][
            "acquisition"]["equivalence"]["candidate_bytes"] += 1
        with self.assertRaisesRegex(ValueError, "declared candidate"):
            self.resolve(manifest=m2)

    def test_declaration_required_and_placeholder_acceptor_refused(self):
        m = copy.deepcopy(self.manifest)
        del m["entries"][0]["unresolved_dependencies"][0][
            "acquisition"]["equivalence"]
        with self.assertRaisesRegex(ValueError, "no equivalence"):
            self.resolve(manifest=m)
        for who in ("WHO", " tbd ", "unknown", "  "):
            with self.assertRaises(ValueError):
                self.resolve(who=who)
        with self.assertRaises(ValueError):
            self.resolve(source="   ")

    def test_accepted_dep_embeds_declared_source(self):
        _, dep, _ = self.resolve()
        self.assertIn("declared candidate_source: synthetic",
                      dep["source"])
        self.assertIn("accepted by integrator", dep["source"])

    def test_partial_declaration_invalid(self):
        m = copy.deepcopy(self.manifest)
        m["entries"][0]["unresolved_dependencies"][0][
            "acquisition"]["equivalence"]["lumps_matched"] = 10
        errs, _, blocked = co.validate_manifest(m)
        self.assertTrue(any("11/11" in e for e in errs))
        self.assertIn("synth-map22", blocked)
        with self.assertRaises(ValueError):
            self.resolve(manifest=m)

    def test_overlapping_candidate_ranges_refused(self):
        # Craft a candidate whose THINGS lump aliases LINEDEFS bytes:
        # hashes would still "match" a similarly crafted section, so
        # structure itself must refuse.
        lumps = map_lumps()
        data = bytearray(wad(lumps, magic=b"PWAD"))
        dir_off = struct.unpack_from("<I", data, 8)[0]
        # Point THINGS (entry 1) at LINEDEFS (entry 2) offset.
        off2 = struct.unpack_from("<I", data, dir_off + 2 * 16)[0]
        struct.pack_into("<I", data, dir_off + 1 * 16, off2)
        bad = os.path.join(self.td.name, "alias.wad")
        pathlib.Path(bad).write_bytes(bytes(data))
        with self.assertRaisesRegex(ValueError, "overlap"):
            oh.audit_equivalence(self.manifest, "synth-map22",
                                 self.iwad, bad)


class ValidatorStrict(unittest.TestCase):
    def test_shipped_manifest_still_blocked_not_accepted(self):
        with open(os.path.join(HERE, "corpus-manifest.example.json")) as fh:
            m = json.load(fh)
        errs, _, blocked = co.validate_manifest(m)
        self.assertEqual(errs, [])
        self.assertEqual(blocked, {"freedoom2-demo3-map22"})
        self.assertEqual(
            sum(e["status"] == "gated" for e in m["entries"]), 0)
        eq = [e for e in m["entries"]
              if e["id"] == "freedoom2-demo3-map22"][0][
                  "unresolved_dependencies"][0]["acquisition"]["equivalence"]
        self.assertIs(eq["accepted"], False)
        self.assertEqual(eq["lumps_matched"], 11)

    def test_unmodelled_footer_tokens_rejected(self):
        with open(os.path.join(HERE, "corpus-manifest.example.json")) as fh:
            m = json.load(fh)
        e = [x for x in m["entries"]
             if x["id"] == "freedoom2-demo3-map22"][0]
        e["demo"]["footer"]["cmdline"] += "-warp 22 -skill 4 "
        errs, _, _ = co.validate_manifest(m)
        self.assertTrue(any("unmodelled" in x for x in errs))

    def test_traversal_id_rejected(self):
        d = demo(); w = wad([("DEMO1", d)])
        m = manifest_for(d, w)
        m["entries"][0]["id"] = "../escape"
        self.assertTrue(any("id must match" in x
                            for x in co.validate_manifest(m)[0]))


class PreflightStrict(unittest.TestCase):
    def setUp(self):
        self.td = tempfile.TemporaryDirectory()
        self.addCleanup(self.td.cleanup)
        self.lists = os.path.join(self.td.name, "lists")
        self.sources = os.path.join(self.td.name, "sources")
        os.makedirs(self.lists); os.makedirs(self.sources)
        pathlib.Path(self.lists, "archive_Packages").write_text("x")

    def _runner(self, cmd, **k):
        pkg = cmd[-1]
        ver = {"crispy-doom": "6.0-2build2",
               "dsda-doom": "0.27.5+dfsg-1build2"}[pkg]
        return type("R", (), {"returncode": 0, "stderr": "",
                              "stdout": f"{pkg}:\n  Candidate: {ver}\n"})()

    def test_disabled_or_debsrc_universe_not_configured(self):
        for text in (
                "Types: deb\nEnabled: no\nSuites: noble\n"
                "Components: main universe\n",
                "Types: deb-src\nSuites: noble\n"
                "Components: main universe\n"):
            pathlib.Path(self.sources, "ubuntu.sources").write_text(text)
            rep = oh.preflight(runner=self._runner, lists_dir=self.lists,
                               sources_dir=self.sources, euid=0)
            self.assertFalse(rep["install_ready"], text)
            self.assertFalse(rep["apt_sources"]["universe_configured"])

    def test_empty_or_unknown_ports_never_ready(self):
        pathlib.Path(self.sources, "ubuntu.sources").write_text(
            "Types: deb\nSuites: noble\nComponents: main universe\n")
        for ports in ((), ("nope",)):
            rep = oh.preflight(ports, runner=self._runner,
                               lists_dir=self.lists,
                               sources_dir=self.sources, euid=0)
            self.assertFalse(rep["install_ready"])
        ok, _ = oh.install_ports([])
        self.assertFalse(ok)
        ok, _ = oh.install_ports(["nope"])
        self.assertFalse(ok)


class RunBinding(unittest.TestCase):
    def setUp(self):
        self.td = tempfile.TemporaryDirectory()
        self.addCleanup(self.td.cleanup)
        d = demo()
        self.wad_bytes = wad([("DEMO1", d)])
        self.wad_path = os.path.join(self.td.name, "synth.wad")
        pathlib.Path(self.wad_path).write_bytes(self.wad_bytes)
        self.manifest = manifest_for(d, self.wad_bytes)
        self.entry = self.manifest["entries"][0]
        self.binary = os.path.join(self.td.name, "fake-doom")
        pathlib.Path(self.binary).write_text("#!/bin/sh\n")
        self.sandbox = os.path.join(self.td.name, "sandbox")

    def bound_run(self, **kw):
        r = run(**{k: v for k, v in kw.items()
                   if k not in ("entry_id", "demo_sha256",
                                "dependency_sha256")})
        r.update(entry_id=self.entry["id"],
                 demo_sha256=self.entry["demo"]["sha256"],
                 dependency_sha256={
                     d["filename"]: d["sha256"]
                     for d in self.entry["dependencies"]})
        r.update({k: kw[k] for k in kw
                  if k in ("entry_id", "demo_sha256",
                           "dependency_sha256")})
        return r

    def test_ingest_binding_required_by_cli_mode(self):
        with self.assertRaisesRegex(ValueError, "binding"):
            co.ingest_oracle_runs(self.entry, [run(), run()],
                                  require_binding=True)
        oracle = co.ingest_oracle_runs(
            self.entry, [self.bound_run(), self.bound_run()],
            require_binding=True)
        self.assertEqual(oracle["status"], "pending-checkpoints")

    def test_ingest_wrong_demo_or_mixed_binding_refused(self):
        bad = self.bound_run(demo_sha256="c" * 64)
        with self.assertRaisesRegex(ValueError, "demo_sha256"):
            co.ingest_oracle_runs(self.entry, [bad, self.bound_run()])
        with self.assertRaisesRegex(ValueError, "mixed"):
            co.ingest_oracle_runs(self.entry,
                                  [self.bound_run(), run()])

    def test_ingest_empty_statdump_and_unknown_port_refused(self):
        with self.assertRaisesRegex(ValueError, "empty statdump"):
            co.ingest_oracle_runs(
                self.entry, [run(statdump=" \n"), run(statdump=" \n")])
        with self.assertRaisesRegex(ValueError, "unknown oracle port"):
            co.ingest_oracle_runs(
                self.entry, [run(port="gzdoom"), run(port="gzdoom")])

    def test_run_entry_requires_pinned_version_and_known_wads(self):
        for version, wads in (
                ("9.9-unpinned", {"synth.wad": self.wad_path}),
                ("6.0-2build2", {"other.wad": self.wad_path})):
            with self.assertRaises(ValueError):
                oh.run_entry(self.manifest, "synthetic-demo1", "crispy",
                             self.binary, version, wads, {},
                             self.sandbox)
        recs = oh.run_entry(self.manifest, "synthetic-demo1", "crispy",
                            self.binary, "6.0-2build2",
                            {"synth.wad": self.wad_path}, {},
                            self.sandbox)
        self.assertTrue(all(r["demo_sha256"] ==
                            self.entry["demo"]["sha256"] for r in recs))


if __name__ == "__main__":
    unittest.main()
