#!/usr/bin/env python3
"""Synthetic tests for megadoom_catalog.py (no WAD/music payload:
pack files are tiny synthetic byte strings with real hashes).
Run: python3 -m unittest scripts.test_megadoom_catalog
or:  python3 scripts/test_megadoom_catalog.py"""
import hashlib
import json
import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import megadoom_catalog as mc


def write_pack(root, pack_id, files):
    """files: list of (name, role, bytes). Writes dir + manifest."""
    pack_dir = os.path.join(root, pack_id)
    os.makedirs(pack_dir)
    entries = []
    for name, role, data in files:
        with open(os.path.join(pack_dir, name), "wb") as fh:
            fh.write(data)
        entries.append({"name": name, "role": role,
                        "sha256": hashlib.sha256(data).hexdigest()})
    manifest = {"pack": pack_id, "map": "E1M1", "skill": 2,
                "seed": 42, "attractTics": 0,
                "attractFinalHash": "x", "files": entries}
    with open(os.path.join(pack_dir, "pack-manifest.json"), "w") as fh:
        json.dump(manifest, fh)
    return manifest


SPEC = ("# comment\n"
        "ultradoom-campaign | ULTRADOOM CAMPAIGN | /w/doom.wad | --map E1M1\n"
        "baked-megawad | BAKED MEGAWAD | /w/doom2.wad /w/mega.wad"
        " | --map MAP01 --skill 3\n")


class SpecTest(unittest.TestCase):
    def test_parse_ok(self):
        packs = mc.parse_spec(SPEC)
        self.assertEqual([p["id"] for p in packs],
                         ["ultradoom-campaign", "baked-megawad"])
        self.assertEqual(packs[1]["wads"], ["/w/doom2.wad", "/w/mega.wad"])
        self.assertEqual(packs[1]["options"],
                         ["--map", "MAP01", "--skill", "3"])

    def test_hostile_specs_fail_closed(self):
        bad = [
            "../escape | TITLE | /w/a.wad",          # path id
            "a.wad | TITLE | /w/a.wad",              # filename id
            "content://x | TITLE | /w/a.wad",        # uri id
            "UPPER | TITLE | /w/a.wad",              # non-slug id
            "ok-id | BAD \"TITLE | /w/a.wad",        # quote in title
            "ok-id | TITLE | ",                      # no iwad
            "ok-id | TITLE | -evil.wad",             # flag-shaped wad
            "ok-id | TITLE | /w/a+b.wad",            # join separator
            "ok-id | TITLE | /w/a.wad | --out /etc",  # unknown option
            "ok-id | TITLE | /w/a.wad | --map",      # missing value
            "dup | ONE | /w/a.wad\ndup | TWO | /w/b.wad",
            "",
            "only-two | fields",
        ]
        for text in bad:
            with self.assertRaises(mc.Fail, msg=text):
                mc.parse_spec(text)


class AssembleVerifyTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.assets = self.tmp.name
        self.packs_root = os.path.join(self.assets, "packs")
        os.makedirs(self.packs_root)
        write_pack(self.packs_root, "ultradoom-campaign",
                   [("00-iwad.wad", "iwad", b"IWAD-synthetic")])
        write_pack(self.packs_root, "baked-megawad",
                   [("00-iwad.wad", "iwad", b"IWAD-synthetic2"),
                    ("01-pwad.wad", "pwad", b"PWAD-synthetic"),
                    ("music-d_test.ogg", "music", b"OggS-synthetic")])

    def tearDown(self):
        self.tmp.cleanup()

    def assemble(self):
        return mc.assemble(mc.parse_spec(SPEC), self.packs_root,
                           os.path.join(self.assets,
                                        "megadoom-catalog.json"))

    def test_assemble_and_verify_ok(self):
        entries = self.assemble()
        self.assertEqual([e["id"] for e in entries],
                         ["ultradoom-campaign", "baked-megawad"])
        with open(os.path.join(self.assets,
                               "megadoom-catalog.json")) as fh:
            catalog = json.load(fh)
        self.assertEqual(catalog["catalog"], "megadoom")
        self.assertEqual(catalog["version"], 1)
        self.assertEqual(
            catalog["packs"][1]["manifest"]["pack"], "baked-megawad")
        packs = mc.verify_assets(self.assets)
        self.assertEqual(len(packs), 2)

    def test_hash_mismatch_fails(self):
        path = os.path.join(self.packs_root, "baked-megawad",
                            "01-pwad.wad")
        with open(path, "ab") as fh:
            fh.write(b"tamper")
        with self.assertRaises(mc.Fail):
            self.assemble()

    def test_unlisted_and_missing_files_fail(self):
        with open(os.path.join(self.packs_root, "ultradoom-campaign",
                               "02-smuggled.wad"), "wb") as fh:
            fh.write(b"PWAD-smuggled")
        with self.assertRaises(mc.Fail):
            self.assemble()
        os.remove(os.path.join(self.packs_root, "ultradoom-campaign",
                               "02-smuggled.wad"))
        os.remove(os.path.join(self.packs_root, "baked-megawad",
                               "music-d_test.ogg"))
        with self.assertRaises(mc.Fail):
            self.assemble()

    def test_manifest_pack_mismatch_fails(self):
        path = os.path.join(self.packs_root, "baked-megawad",
                            "pack-manifest.json")
        with open(path) as fh:
            manifest = json.load(fh)
        manifest["pack"] = "someone-else"
        with open(path, "w") as fh:
            json.dump(manifest, fh)
        with self.assertRaises(mc.Fail):
            self.assemble()

    def test_verify_rejects_stale_root_and_extra_pack(self):
        self.assemble()
        with open(os.path.join(self.assets, "pack-manifest.json"),
                  "w") as fh:
            fh.write("{}")
        with self.assertRaises(mc.Fail):
            mc.verify_assets(self.assets)
        os.remove(os.path.join(self.assets, "pack-manifest.json"))
        write_pack(self.packs_root, "unlisted-pack",
                   [("00-iwad.wad", "iwad", b"IWAD-x")])
        with self.assertRaises(mc.Fail):
            mc.verify_assets(self.assets)


if __name__ == "__main__":
    unittest.main()
