#!/usr/bin/env python3
"""R3 tests: WAD audit, oracle ingest, acquisition plan. Synthetic only."""
import copy, hashlib, json, os, pathlib, struct, tempfile, unittest
import corpus_oracle as co

HERE = os.path.dirname(os.path.abspath(__file__))


def demo(tics=3, players=(1, 0, 0, 0), footer=None, ep=1, mp=1):
    hdr = bytes([109, 2, ep, mp, 0, 0, 0, 0, 0, *players])
    body = b"".join(bytes([10, 0, 1, 3]) for _ in range(tics * sum(players)))
    return hdr + body + b"\x80" + (footer or b"")


def wad(lumps, magic=b"IWAD"):
    """lumps: [(name, bytes)] -> synthetic WAD bytes."""
    off, blobs, directory = 12, [], []
    for name, blob in lumps:
        blobs.append(blob)
        directory.append(struct.pack("<II", off, len(blob)) +
                         name.encode().ljust(8, b"\0"))
        off += len(blob)
    return magic + struct.pack("<II", len(lumps), off) + \
        b"".join(blobs) + b"".join(directory)


def manifest_for(demo_bytes, wad_bytes, unresolved=None):
    cls = co.classify_demo(demo_bytes)
    e = {"id": "synthetic-demo1", "tier": "T1-freedoom", "status": "probe",
         "demo": {"container": "iwad-lump", "lump_name": "DEMO1",
                  "bytes": len(demo_bytes),
                  "sha256": hashlib.sha256(demo_bytes).hexdigest(),
                  "header": cls["header"], "complevel": 3,
                  "terminator": cls["terminator"], "tics": cls["tics"]},
         "dependencies": [{"role": "iwad", "filename": "synth.wad",
                           "bytes": len(wad_bytes),
                           "sha256": hashlib.sha256(wad_bytes).hexdigest(),
                           "redistribution": "repo-ok"}],
         "provenance": {"source": "synthetic", "licence": "own work",
                        "redistribution": "repo-ok", "acquired": "2026-12-19"},
         "oracle": None}
    if unresolved:
        e["unresolved_dependencies"] = unresolved
    return {"manifest_version": 3,
            "claim_scope": "NO SYNC CLAIM: synthetic",
            "entries": [e]}


def run(statdump="kills 3\n", port="crispy", **kw):
    r = {"executed": True, "port": port, "version": "6.0",
         "binary_sha256": "a" * 64, "argv": [port, "-playdemo", "x"],
         "returncode": 0, "statdump": statdump}
    r.update(kw)
    return r


class WadAudit(unittest.TestCase):
    def audit(self, m, wad_bytes):
        with tempfile.TemporaryDirectory() as td:
            p = os.path.join(td, "synth.wad")
            pathlib.Path(p).write_bytes(wad_bytes)
            return co.audit_manifest_against_wads(m, {"synth.wad": p})

    def test_audit_ok_and_census(self):
        d, w = demo(), None
        w = wad([("DEMO1", d), ("PLAYPAL", b"\0" * 10)])
        r = self.audit(manifest_for(d, w), w)
        self.assertEqual((r["ok"], r["errors"]), (1, []))
        self.assertEqual(r["entries"][0]["census"],
                         {"player_tics": 3, "move": 3, "turn": 3,
                          "fire": 3, "use": 3})

    def test_audit_fails_closed_on_wrong_iwad_and_tampered_manifest(self):
        d = demo(); w = wad([("DEMO1", d)])
        m = manifest_for(d, w)
        bad_wad = wad([("DEMO1", demo(tics=4))])
        self.assertTrue(self.audit(m, bad_wad)["errors"])
        m2 = copy.deepcopy(m); m2["entries"][0]["demo"]["tics"] = 99
        self.assertTrue(any("tics" in e for e in self.audit(m2, w)["errors"]))
        m3 = copy.deepcopy(m); m3["entries"][0]["demo"]["lump_name"] = "DEMO9"
        self.assertTrue(any("DEMO9" in e for e in self.audit(m3, w)["errors"]))

    def test_audit_missing_wad_and_blocked_reported(self):
        d = demo(); w = wad([("DEMO1", d)])
        m = manifest_for(d, w, unresolved=[{"filename": "map22fix.wad",
                                            "reason": "footer dep"}])
        r = co.audit_manifest_against_wads(m, {})
        self.assertEqual(r["blocked"], ["synthetic-demo1"])
        self.assertTrue(r["errors"])

    def test_wad_directory_bounds(self):
        self.assertTrue(co.parse_wad_directory(b"NOPE" + b"\0" * 20)[1])
        self.assertTrue(co.parse_wad_directory(
            b"IWAD" + struct.pack("<II", 5, 12))[1])


class Ingest(unittest.TestCase):
    def entry(self, unresolved=None):
        d = demo(); w = wad([("DEMO1", d)])
        return manifest_for(d, w, unresolved)["entries"][0]

    def test_two_identical_runs_become_pending_not_gated(self):
        o = co.ingest_oracle_runs(self.entry(), [run(), run(port="dsda")])
        self.assertEqual(o["status"], "pending-checkpoints")
        self.assertTrue(o["two_port_agreement"])
        self.assertEqual(o["checkpoints"], [])
        m = {"manifest_version": 3, "claim_scope": "NO SYNC CLAIM x",
             "entries": [dict(self.entry(), status="oracle-pending",
                              oracle=o)]}
        errs, _, _ = co.validate_manifest(m)
        self.assertEqual(errs, [])
        # pending can never be relabelled gated without checkpoints
        m["entries"][0]["status"] = "gated"
        self.assertTrue(co.validate_manifest(m)[0])

    def test_ingest_refusals(self):
        e = self.entry()
        for runs in ([run()], [run(), run("kills 4\n")],
                     [run(), run(returncode=1)],
                     [run(), run(statdump_sha256="b" * 64)],
                     [run(), run(binary_sha256="zz")],
                     [run(executed=False), run()]):
            with self.assertRaises(ValueError):
                co.ingest_oracle_runs(e, runs)

    def test_map22_blocked_entry_refused(self):
        e = self.entry(unresolved=[{"filename": "map22fix.wad",
                                     "reason": "footer CMDLINE"}])
        with self.assertRaisesRegex(ValueError, "map22fix"):
            co.ingest_oracle_runs(e, [run(), run()])


class AcquisitionPlan(unittest.TestCase):
    def plan(self):
        with open(os.path.join(HERE, "acquisition-plan.json")) as fh:
            return json.load(fh)

    def test_shipped_plan_valid_and_map22fix_first_class(self):
        plan = self.plan()
        errs, _ = co.validate_acquisition_plan(plan)
        self.assertEqual(errs, [])
        item = next(i for i in plan["items"] if i["id"] == "map22fix-acquire")
        self.assertEqual(item["filename"], "map22fix.wad")
        self.assertGreaterEqual(len(item["resolution_routes"]), 3)
        self.assertTrue(all(i["payload_in_git"] is False
                            for i in plan["items"]))

    def test_plan_hard_rules(self):
        for mutate in (
                lambda p: p["items"][0].update(payload_in_git=True),
                lambda p: p["items"][0].update(priority=p["items"][1]["priority"]),
                lambda p: p["items"][-1].update(redistribution="repo-ok"),
                lambda p: [i.pop("fallback_decision") for i in p["items"]
                           if i["kind"] == "unresolved-dependency"],
                lambda p: p.update(claim_scope="sync!")):
            plan = self.plan(); mutate(plan)
            self.assertTrue(co.validate_acquisition_plan(plan)[0])


class ShippedManifest(unittest.TestCase):
    def test_example_manifest_v3_zero_gated_map22_blocked(self):
        with open(os.path.join(HERE, "corpus-manifest.example.json")) as fh:
            m = json.load(fh)
        errs, _, blocked = co.validate_manifest(m)
        self.assertEqual(errs, [])
        self.assertEqual(blocked, {"freedoom2-demo3-map22"})
        self.assertEqual(m["baseline"]["repo_head"], "0d7dac1")  # R5 bump
        self.assertEqual(m["baseline"]["full_deaths"], 10823)
        self.assertEqual(sum(1 for e in m["entries"]
                             if e["status"] == "gated"), 0)


if __name__ == "__main__":
    unittest.main()
