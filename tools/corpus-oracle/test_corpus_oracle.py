#!/usr/bin/env python3
"""Stdlib unittest for corpus_oracle. Synthetic fixtures only: no demo
payload is copied; the footer fixture is built from the inferred grammar
with invented values (MAP22-shaped, not MAP22 bytes)."""
import copy, json, os, struct, sys, tempfile, unittest
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import corpus_oracle as co

HERE = os.path.dirname(os.path.abspath(__file__))


def demo_bytes(tics=10, players=(1, 0, 0, 0), quit_byte=True, tail=b"",
               version=109, skill=3, episode=1, map_=22):
    hdr = bytes([version, skill, episode, map_, 0, 0, 0, 0, 0, *players])
    body = b"".join(bytes([25, 0, 0, 0]) * sum(players) for _ in range(tics))
    return hdr + body + (b"\x80" if quit_byte else b"") + tail


def footer_bytes(entries):
    """Build a PWAD footer from the inferred grammar (test fixture)."""
    values, index, off = b"\n\n", b"", 12 + 2
    for key, value in entries:
        v = value.encode()
        index += struct.pack("<II", off, len(v)) + key.encode().ljust(8, b"\0")
        values += v + b"\n"
        off += len(v) + 1
    return b"PWAD" + struct.pack("<II", len(entries), 12 + len(values)) \
        + values + index


MAP22_FOOTER = footer_bytes([
    ("FEATURES", "Menu\n0x0000000000000001-" + "0" * 32),
    ("PORTNAME", "example-port 1.0"),
    ("CMDLINE", '-iwad "freedoom2.wad" -file "map22fix.wad" -complevel 2 '),
])


class Classify(unittest.TestCase):
    def test_well_formed(self):
        r = co.classify_demo(demo_bytes(tics=10))
        self.assertEqual((r["terminator"], r["tics"], r["errors"]),
                         ("0x80", 10, []))

    def test_footer_map22_shaped(self):
        # The Round-1 bug: file-length congruence called this malformed.
        data = demo_bytes(tics=2743, tail=MAP22_FOOTER)
        r = co.classify_demo(data)
        self.assertEqual(r["terminator"], "footer")
        self.assertEqual(r["tics"], 2743)
        self.assertEqual(r["footer"]["portname"], "example-port 1.0")
        fd = co.footer_cmdline_deps(r["footer"]["cmdline"])
        self.assertEqual(fd, {"iwad": "freedoom2.wad",
                              "files": ["map22fix.wad"],
                              "complevel": 2, "other": []})
        self.assertEqual(r["errors"], [])

    def test_missing_terminator_aligned(self):
        r = co.classify_demo(demo_bytes(tics=5, quit_byte=False))
        self.assertEqual((r["terminator"], r["tics"], r["remainder_bytes"]),
                         ("missing", 5, 0))
        self.assertTrue(r["warnings"])

    def test_truncated_tic(self):
        r = co.classify_demo(demo_bytes(tics=5, quit_byte=False) + b"\x01\x02")
        self.assertEqual((r["terminator"], r["tics"], r["remainder_bytes"]),
                         ("truncated-tic", 5, 2))
        self.assertTrue(r["errors"])

    def test_trailing_junk_not_absorbed(self):
        r = co.classify_demo(demo_bytes(tail=b"JUNKJUNK"))
        self.assertEqual(r["terminator"], "trailing-junk")
        self.assertTrue(r["errors"])

    def test_corrupt_footer_index(self):
        bad = bytearray(MAP22_FOOTER); bad[8] ^= 0xFF
        r = co.classify_demo(demo_bytes(tail=bytes(bad)))
        self.assertEqual(r["terminator"], "trailing-junk")
        self.assertTrue(r["errors"])

    def test_multiplayer_and_bad_pov(self):
        r = co.classify_demo(demo_bytes(tics=7, players=(1, 1, 1, 0)))
        self.assertEqual(r["tics"], 7)
        hdr = bytearray(demo_bytes()); hdr[8] = 3
        self.assertTrue(co.classify_demo(bytes(hdr))["errors"])


class Validate(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        with open(os.path.join(HERE, "corpus-manifest.example.json")) as fh:
            cls.manifest = json.load(fh)

    def test_example_valid_map22_blocked_only(self):
        errs, warns, blocked = co.validate_manifest(self.manifest)
        self.assertEqual(errs, [])
        self.assertEqual(blocked, {"freedoom2-demo3-map22"})

    def test_round1_map22_claim_now_rejected(self):
        m = copy.deepcopy(self.manifest)
        e = next(x for x in m["entries"] if x["id"] == "freedoom2-demo3-map22")
        e["demo"]["terminator"] = "missing"; e["demo"]["tics"] = None
        del e["demo"]["footer"]
        errs, _, _ = co.validate_manifest(m)
        self.assertTrue(any("tics must be int" in x for x in errs), errs)

    def test_undeclared_footer_dep_rejected(self):
        m = copy.deepcopy(self.manifest)
        e = next(x for x in m["entries"] if x["id"] == "freedoom2-demo3-map22")
        del e["unresolved_dependencies"]
        errs, _, _ = co.validate_manifest(m)
        self.assertTrue(any("map22fix.wad not declared" in x for x in errs))

    def test_blocked_cannot_be_gated(self):
        m = copy.deepcopy(self.manifest)
        e = next(x for x in m["entries"] if x["id"] == "freedoom2-demo3-map22")
        e["status"] = "gated"
        errs, _, _ = co.validate_manifest(m)
        self.assertTrue(any("blocked" in x for x in errs))

    def test_gated_requires_two_runs_and_checkpoints(self):
        m = copy.deepcopy(self.manifest)
        e = m["entries"][0]; e["status"] = "gated"
        e["oracle"] = {"status": "verified", "port": "x 1", "argv": ["x"],
                       "run_count": 1, "checkpoints": [],
                       "expected": {"outcome": "exit", "maps": [{"map": "E1M6"}]},
                       "statdump_sha256": "0" * 64}
        errs, _, _ = co.validate_manifest(m)
        self.assertTrue(any("run_count" in x for x in errs))
        self.assertTrue(any("checkpoints" in x for x in errs))

    def test_claim_scope_and_entry_checkpoints(self):
        m = copy.deepcopy(self.manifest)
        m["claim_scope"] = "demo-sync achieved"
        m["entries"][0]["checkpoints"] = []
        errs, _, _ = co.validate_manifest(m)
        self.assertTrue(any("NO SYNC CLAIM" in x for x in errs))
        self.assertTrue(any("inside oracle" in x for x in errs))


class OraclePort(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        with open(os.path.join(HERE, "corpus-manifest.example.json")) as fh:
            cls.manifest = json.load(fh)

    def test_plan_blocked_without_binary_and_unresolved(self):
        e = next(x for x in self.manifest["entries"]
                 if x["id"] == "freedoom2-demo3-map22")
        plan = co.plan_oracle(e, "dsda", "/nonexistent/dsda-doom",
                              "/nonexistent/demo.lmp", {}, "sandbox")
        joined = " ".join(plan["blocked"])
        self.assertIn("reference binary not found", joined)
        self.assertIn("map22fix.wad", joined)
        self.assertIn("-complevel", plan["argv"])
        # Dry-run and blocked-execute both run nothing.
        self.assertFalse(co.run_oracle(plan)["executed"])
        self.assertFalse(co.run_oracle(plan, execute=True)["executed"])

    def test_plan_hash_fail_closed_and_argv(self):
        e = copy.deepcopy(self.manifest["entries"][0])
        with tempfile.TemporaryDirectory() as td:
            demo = os.path.join(td, "demo.lmp")
            with open(demo, "wb") as fh: fh.write(demo_bytes())
            e["demo"]["sha256"] = co.sha256_file(demo)
            iwad = os.path.join(td, "freedoom1.wad")
            with open(iwad, "wb") as fh: fh.write(b"IWADx")
            # Wrong IWAD hash in manifest -> blocked, never executed.
            plan = co.plan_oracle(e, "crispy", sys.executable, demo,
                                  {"freedoom1.wad": iwad}, td)
            self.assertTrue(any("sha256 mismatch" in b for b in plan["blocked"]))
            e["dependencies"][0]["sha256"] = co.sha256_file(iwad)
            plan = co.plan_oracle(e, "crispy", sys.executable, demo,
                                  {"freedoom1.wad": iwad}, td)
            self.assertEqual(plan["blocked"], [])
            self.assertIn("-strictdemos", plan["argv"])
            self.assertEqual(plan["env"]["SDL_VIDEODRIVER"], "dummy")

    def test_statdump_and_run_identity(self):
        self.assertEqual(co.parse_statdump("Kills: 10\ntime 1234\njunk\n"),
                         {"kills": 10, "time": 1234})
        ok = {"executed": True, "returncode": 0, "statdump_sha256": "a" * 64}
        self.assertTrue(co.runs_identical([ok, dict(ok)]))
        self.assertFalse(co.runs_identical([ok]))
        self.assertFalse(co.runs_identical(
            [ok, {**ok, "statdump_sha256": "b" * 64}]))


if __name__ == "__main__":
    unittest.main(verbosity=2)
