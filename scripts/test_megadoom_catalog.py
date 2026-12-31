#!/usr/bin/env python3
"""Synthetic tests for megadoom_catalog.py (no WAD/music payload:
pack files are tiny synthetic byte strings with real hashes).
Run: python3 -m unittest scripts.test_megadoom_catalog
or:  python3 scripts/test_megadoom_catalog.py"""
import hashlib
import io
import json
import os
import subprocess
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
            # lane09: option VALUES / wad paths are data, never
            # shell -- substitution, backticks, separators and
            # redirects fail closed in every field position.
            "ok-id | TITLE | /w/a.wad | --map $(touch${IFS}/tmp/x)",
            "ok-id | TITLE | /w/a.wad | --map `touch${IFS}/tmp/x`",
            "ok-id | TITLE | $(touch${IFS}/tmp/x)",
            "ok-id | TITLE | /w/a.wad;touch${IFS}/tmp/x",
            "ok-id | TITLE | /w/a.wad | --script $(touch${IFS}/tmp/x)",
            "ok-id | TITLE | /w/a.wad | --music-dir /m|touch${IFS}/tmp/x",
            "ok-id | TITLE | /w/a.wad | --seed 42;touch${IFS}/tmp/x",
            "ok-id | TITLE | /w/a.wad | --map E1M1 --map MAP01",
            "ok-id | TITLE | /w/a.wad | --skill 9",
            "ok-id | TITLE | /w/a.wad | --skill two",
            "ok-id | TITLE | /w/a.wad | --seed 4.2",
            "ok-id | TITLE | /w/a.wad | --pads Bad_Pad",
            "ok-id | TITLE | /w/a.wad | --map TOOLONGMAPNAME",
            'ok-id | TITLE | "/w/unbalanced.wad',
            "ok-id | TITLE | /w/a.wad | --script -evil.txt",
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

class DuplicateKeyTest(unittest.TestCase):
    """R21: duplicate JSON keys reject strict at every object
    level, any spelling -- mirroring the Kotlin catalog parser
    (R15 envelope). json.load's default last-wins would let a
    catalog verify as one pack set and boot as another. Raw
    text is written by hand: json.dump cannot emit duplicates
    or \\uXXXX-escaped key spellings."""

    PACK = "ultradoom-campaign"
    SPEC1 = "ultradoom-campaign | ULTRADOOM CAMPAIGN | /w/doom.wad\n"

    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.assets = self.tmp.name
        self.packs_root = os.path.join(self.assets, "packs")
        os.makedirs(self.packs_root)
        self.manifest = write_pack(
            self.packs_root, self.PACK,
            [("00-iwad.wad", "iwad", b"IWAD-synthetic")])
        self.pack_dir = os.path.join(self.packs_root, self.PACK)
        self.manifest_path = os.path.join(self.pack_dir,
                                          "pack-manifest.json")
        self.files_json = json.dumps(self.manifest["files"])
        self.catalog_path = os.path.join(self.assets,
                                         "megadoom-catalog.json")

    def tearDown(self):
        self.tmp.cleanup()

    def write_manifest_raw(self, text):
        with open(self.manifest_path, "w", encoding="utf-8") as fh:
            fh.write(text)

    def manifest_raw(self, pack_keys):
        # pack_keys: raw '"key": "value"' fragments, comma-joined
        # by the caller, so duplicates/escapes stay literal.
        return "{" + pack_keys + ', "files": ' + self.files_json + "}"

    def assemble(self):
        return mc.assemble(mc.parse_spec(self.SPEC1), self.packs_root,
                           self.catalog_path)

    def write_catalog_raw(self, text):
        with open(self.catalog_path, "w", encoding="utf-8") as fh:
            fh.write(text)

    def catalog_raw(self, version_keys, entry=None):
        if entry is None:
            entry = json.dumps(
                {"id": self.PACK, "title": "ULTRADOOM CAMPAIGN",
                 "manifest": self.manifest})
        return ('{"catalog": "megadoom", ' + version_keys +
                ', "packs": [' + entry + "]}")

    def assert_dup_rejected(self, fn):
        with self.assertRaises(mc.Fail) as ctx:
            fn()
        self.assertIn("duplicate JSON key", str(ctx.exception))

    def test_manifest_plain_duplicate_key_rejected(self):
        # Same value twice: ambiguous bake output rejects even
        # though last-wins would have verified fine.
        self.write_manifest_raw(self.manifest_raw(
            '"pack": "ultradoom-campaign", '
            '"pack": "ultradoom-campaign"'))
        self.assert_dup_rejected(
            lambda: mc.verify_pack_dir(self.PACK, self.pack_dir))

    def test_manifest_escaped_duplicate_key_rejected_both_orders(self):
        plain = '"pack": "ultradoom-campaign"'
        escaped = r'"p\u0061ck": "ultradoom-campaign"'
        for keys in (plain + ", " + escaped,
                     escaped + ", " + plain):
            with self.subTest(keys=keys):
                self.write_manifest_raw(self.manifest_raw(keys))
                self.assert_dup_rejected(
                    lambda: mc.verify_pack_dir(self.PACK,
                                               self.pack_dir))

    def test_manifest_nested_duplicate_key_rejected(self):
        # Duplicate inside a files[] entry, plain and escaped.
        entry = self.manifest["files"][0]
        for dup in ('"name": "00-iwad.wad", "name": "00-iwad.wad"',
                    r'"name": "00-iwad.wad", "n\u0061me": "00-iwad.wad"'):
            with self.subTest(dup=dup):
                files = ("[{" + dup + ', "role": "iwad", "sha256": "'
                         + entry["sha256"] + '"}]')
                self.write_manifest_raw(
                    '{"pack": "ultradoom-campaign", "files": '
                    + files + "}")
                self.assert_dup_rejected(
                    lambda: mc.verify_pack_dir(self.PACK,
                                               self.pack_dir))

    def test_single_escaped_key_still_parses(self):
        # One escaped spelling is ordinary JSON, manifest level...
        self.write_manifest_raw(self.manifest_raw(
            r'"p\u0061ck": "ultradoom-campaign"'))
        manifest = mc.verify_pack_dir(self.PACK, self.pack_dir)
        self.assertEqual(manifest["pack"], self.PACK)
        # ...and catalog envelope level (Kotlin R15 parity).
        with open(self.manifest_path, "w", encoding="utf-8") as fh:
            json.dump(self.manifest, fh)
        self.assemble()
        self.write_catalog_raw(self.catalog_raw(r'"vers\u0069on": 1'))
        packs = mc.verify_assets(self.assets)
        self.assertEqual([p["id"] for p in packs], [self.PACK])

    def test_catalog_envelope_duplicate_key_rejected(self):
        self.assemble()
        plain = '"version": 1'
        escaped = r'"vers\u0069on": 1'
        for keys in (plain + ", " + plain,
                     plain + ", " + escaped,
                     escaped + ", " + plain):
            with self.subTest(keys=keys):
                self.write_catalog_raw(self.catalog_raw(keys))
                self.assert_dup_rejected(
                    lambda: mc.verify_assets(self.assets))

    def test_catalog_nested_duplicate_key_rejected(self):
        self.assemble()
        manifest_json = json.dumps(self.manifest)
        # Duplicate "id" in the pack entry...
        entry_dup_id = (
            '{"id": "ultradoom-campaign", '
            '"id": "ultradoom-campaign", '
            '"title": "ULTRADOOM CAMPAIGN", "manifest": '
            + manifest_json + "}")
        # ...and duplicate "pack" in the embedded manifest,
        # while the on-disk manifest stays clean.
        entry_dup_manifest = (
            '{"id": "ultradoom-campaign", '
            '"title": "ULTRADOOM CAMPAIGN", "manifest": '
            + self.manifest_raw(
                '"pack": "ultradoom-campaign", '
                r'"p\u0061ck": "ultradoom-campaign"')
            + "}")
        for entry in (entry_dup_id, entry_dup_manifest):
            with self.subTest(entry=entry[:60]):
                self.write_catalog_raw(
                    self.catalog_raw('"version": 1', entry=entry))
                self.assert_dup_rejected(
                    lambda: mc.verify_assets(self.assets))


class PlanTest(unittest.TestCase):
    """lane09: plan is the only spec->argv path (NUL fields)."""

    def plan_fields(self, text):
        buf = io.BytesIO()
        mc.emit_plan(mc.parse_spec(text), buf)
        fields = buf.getvalue().decode().split("\0")
        self.assertEqual(fields[-1], "")   # trailing NUL
        return fields[:-1]

    def test_plan_shape_tilde_and_quoted_space_path(self):
        fields = self.plan_fields(
            "a-pack | A PACK | ~/wads/a.wad '/w/my wads/b.wad'"
            " | --map MAP01 --seed -7\n"
            "b-pack | B PACK | /w/c.wad\n")
        home = os.path.expanduser("~")
        self.assertEqual(fields, [
            "a-pack", "2", home + "/wads/a.wad", "/w/my wads/b.wad",
            "4", "--map", "MAP01", "--seed", "-7",
            "b-pack", "1", "/w/c.wad", "0"])

    def test_no_eval_in_bake_scripts(self):
        scripts = os.path.dirname(os.path.abspath(__file__))
        for name in ("bake-megadoom.sh", "bake-pack.sh",
                     "tools-wad-headless.sh"):
            with open(os.path.join(scripts, name)) as fh:
                body = fh.read()
            code = "\n".join(l for l in body.splitlines()
                              if not l.lstrip().startswith("#"))
            self.assertNotRegex(code, r"(?<![A-Za-z_])eval(?![A-Za-z_])",
                                name)

    def test_hostile_spec_bake_creates_no_marker(self):
        # End-to-end: bake-megadoom.sh must reject the spec in
        # validation, before any pack bake, marker never created.
        root = os.path.dirname(os.path.dirname(
            os.path.abspath(__file__)))
        with tempfile.TemporaryDirectory() as tmp:
            marker = os.path.join(tmp, "PWNED")
            spec = os.path.join(tmp, "hostile.txt")
            with open(spec, "w") as fh:
                fh.write("evil | EVIL | /w/a.wad | --map "
                         "$(touch${IFS}" + marker + ")\n")
            proc = subprocess.run(
                ["bash", "scripts/bake-megadoom.sh", spec],
                cwd=root, capture_output=True, text=True, timeout=60)
            self.assertNotEqual(proc.returncode, 0, proc.stdout)
            self.assertFalse(os.path.exists(marker))


if __name__ == "__main__":
    unittest.main()
