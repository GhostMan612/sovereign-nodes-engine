#!/usr/bin/env python3
"""MegaDooM baked-catalog assembler/verifier (Round 4, laptop bake).

Baked-in only: this tool runs at bake time on Glenn's laptop and
assembles `megadoom-catalog.json` from per-pack baked directories
(`packs/<id>/pack-manifest.json` + payload). It never runs on
device and adds no runtime import/picker/SAF surface. Every check
fails closed, mirroring the core contract
(engine-core MegaDooM.kt / DemoApk.kt PackManifest):

  * pack ids are slugs ([a-z0-9][a-z0-9-]{0,63}), unique, <= 64
  * titles are menu-safe printable ASCII, <= 48 chars
  * each manifest's "pack" equals its catalog id
  * manifest files are basenames, <= 96, exactly one IWAD and it
    is the first WAD in load order, roles known, music files are
    music-<lump>.ogg with unique lumps
  * on-disk payload set is EXACTLY the manifest set (an unlisted
    .wad/.sntc/.ogg or any stray file aborts), sha256 exact
  * duplicate JSON keys reject strict at every object level
    (catalog envelope, pack entry, embedded/on-disk manifest,
    file entry), in any spelling incl. \\uXXXX-escaped -- the
    Kotlin catalog parser rejects duplicate envelope keys the
    same way (R15), so a catalog can never verify as one pack
    set here and boot as another on device

Usage:
  megadoom_catalog.py check-spec <spec>
  megadoom_catalog.py plan <spec>   (NUL-delimited bake argv, below)
  megadoom_catalog.py assemble <spec> <packs-root> <catalog-out>
  megadoom_catalog.py verify <personal-assets-dir>

Spec text is DATA, never shell code (lane09 fix): this module is
the only spec parser. `plan` emits, per pack, NUL-delimited
fields: id, wad-count, wad..., option-count, option... -- so
bake-megadoom.sh builds argv arrays from it with no eval and no
re-parsing. Option VALUES are validated per flag (map/skill/
seed/pads shapes; script/music-dir/wad paths reject shell
metacharacters and control chars), duplicate flags fail, and a
leading ~/ in a path is expanded here (expanduser), which is the
only expansion a spec ever gets.

Spec format (one pack per line, '#' comments, blank lines ok):
  <id> | <TITLE> | <iwad> [pwad...] [| bake-pack options...]
e.g.
  ultradoom-campaign | ULTRADOOM CAMPAIGN | ~/wads/doom.wad | --map E1M1
  baked-megawad | BAKED MEGAWAD | ~/wads/doom2.wad ~/wads/mega.wad | --map MAP01
First spec line is the catalog default (campaign bakes first).
Options are passed to scripts/bake-pack.sh by bake-megadoom.sh;
only its known flags are accepted here.
"""
import hashlib
import json
import os
import re
import shlex
import sys

ID_SHAPE = re.compile(r"[a-z0-9][a-z0-9-]{0,63}\Z")
TITLE_SHAPE = re.compile(r"[A-Za-z0-9][A-Za-z0-9 .:'!&+-]{0,47}\Z")
NAME_SHAPE = re.compile(r"[A-Za-z0-9][A-Za-z0-9._-]*\Z")
SHA_SHAPE = re.compile(r"[0-9a-fA-F]{64}\Z")
MAX_PACKS = 64
MAX_FILES = 96
ROLES = {"iwad", "pwad", "attract", "data", "music"}
BAKE_FLAGS = {"--map", "--script", "--skill", "--seed",
              "--music-dir", "--pads"}
MAP_SHAPE = re.compile(r"[A-Za-z0-9_]{1,8}\Z")   # E1M1 / MAP01 lump
SKILL_SHAPE = re.compile(r"[1-5]\Z")
SEED_SHAPE = re.compile(r"-?[0-9]{1,10}\Z")
PADS_SHAPE = re.compile(
    r"[a-z0-9][a-z0-9-]{0,63}(,[a-z0-9][a-z0-9-]{0,63})*\Z")
# A spec path is inert argv once eval is gone; rejecting shell
# metacharacters anyway is defense in depth (a future consumer
# that re-joins argv into a string must not resurrect injection).
SHELL_META = set("`$;|&<>\\\n\r\0")


class Fail(Exception):
    pass


def _no_duplicate_keys(pairs):
    """object_pairs_hook: reject duplicate keys strict.

    The hook receives keys already decoded, so a key spelled
    with a \\uXXXX escape (e.g. "vers\\u0069on") collides with
    its plain twin ("version") exactly as it does in the
    Kotlin catalog parser, which decodes escapes in keys and
    rejects a second occurrence in any spelling (R15). A
    single escaped key is ordinary JSON and still parses.
    json.load applies the hook to every object at every
    nesting level, so envelope, pack-entry, manifest and
    file-entry duplicates all reject -- never last-wins.
    """
    obj = {}
    for key, value in pairs:
        if key in obj:
            raise Fail(f"duplicate JSON key {key!r}")
        obj[key] = value
    return obj


def _load_json(fh, what):
    """Parse JSON from fh fail-closed: duplicate keys (any
    spelling, any level) and malformed JSON both raise Fail
    naming `what` (e.g. "<pack>: manifest", "catalog")."""
    try:
        return json.load(fh, object_pairs_hook=_no_duplicate_keys)
    except Fail as e:
        raise Fail(f"{what}: {e}")
    except json.JSONDecodeError as e:
        raise Fail(f"{what} JSON invalid: {e}")


def _split(field, lineno):
    try:
        return shlex.split(field)
    except ValueError as e:      # unbalanced quote etc.
        raise Fail(f"spec line {lineno}: unparseable field: {e}")


def _check_path(value, lineno, what):
    if (not value or value.startswith("-")
            or any(c in SHELL_META or ord(c) < 0x20 for c in value)):
        raise Fail(f"spec line {lineno}: bad {what} path {value!r}")
    return os.path.expanduser(value)


def _check_option(flag, value, lineno):
    """Validate one bake-pack option value; return the value to
    pass on (paths get ~/ expansion, everything else verbatim)."""
    shape = {"--map": MAP_SHAPE, "--skill": SKILL_SHAPE,
             "--seed": SEED_SHAPE, "--pads": PADS_SHAPE}.get(flag)
    if shape is not None:
        if not shape.match(value):
            raise Fail(f"spec line {lineno}: bad {flag} value {value!r}")
        return value
    return _check_path(value, lineno, flag)  # --script/--music-dir


def parse_spec(text):
    packs = []
    seen = set()
    for lineno, raw in enumerate(text.splitlines(), 1):
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        fields = [f.strip() for f in line.split("|")]
        if len(fields) not in (3, 4):
            raise Fail(f"spec line {lineno}: want "
                       "'id | TITLE | iwad [pwad...] [| options]'")
        pack_id, title, wads_field = fields[0], fields[1], fields[2]
        raw_options = _split(fields[3], lineno) if len(fields) == 4 else []
        if not ID_SHAPE.match(pack_id):
            raise Fail(f"spec line {lineno}: bad pack id {pack_id!r} "
                       "(slug only, never a path)")
        if pack_id in seen:
            raise Fail(f"spec line {lineno}: duplicate pack id {pack_id!r}")
        seen.add(pack_id)
        if not TITLE_SHAPE.match(title):
            raise Fail(f"spec line {lineno}: bad title {title!r}")
        wads = [_check_path(w, lineno, "WAD")
                for w in _split(wads_field, lineno)]
        if not wads:
            raise Fail(f"spec line {lineno}: no IWAD for {pack_id!r}")
        for wad in wads:
            if "+" in wad:   # bake-pack joins WADs with '+' for walk
                raise Fail(f"spec line {lineno}: bad WAD path {wad!r}")
        options = []
        seen_flags = set()
        i = 0
        while i < len(raw_options):
            flag = raw_options[i]
            if flag not in BAKE_FLAGS:
                raise Fail(f"spec line {lineno}: unknown bake option "
                           f"{flag!r} (allowed: {sorted(BAKE_FLAGS)})")
            if flag in seen_flags:
                raise Fail(f"spec line {lineno}: duplicate {flag}")
            seen_flags.add(flag)
            if i + 1 >= len(raw_options):
                raise Fail(f"spec line {lineno}: {flag} needs a value")
            options += [flag,
                        _check_option(flag, raw_options[i + 1], lineno)]
            i += 2
        packs.append({"id": pack_id, "title": title,
                      "wads": wads, "options": options})
    if not packs:
        raise Fail("spec: no packs")
    if len(packs) > MAX_PACKS:
        raise Fail(f"spec: {len(packs)} packs > cap {MAX_PACKS}")
    return packs


def validate_manifest(pack_id, manifest):
    if not isinstance(manifest, dict):
        raise Fail(f"{pack_id}: manifest is not an object")
    if manifest.get("pack") != pack_id:
        raise Fail(f"{pack_id}: manifest pack "
                   f"{manifest.get('pack')!r} != catalog id")
    files = manifest.get("files")
    if not isinstance(files, list) or not files:
        raise Fail(f"{pack_id}: manifest lists no files")
    if len(files) > MAX_FILES:
        raise Fail(f"{pack_id}: {len(files)} files > cap {MAX_FILES}")
    names = set()
    iwads = 0
    first_wad_role = None
    music_lumps = set()
    for entry in files:
        if not isinstance(entry, dict):
            raise Fail(f"{pack_id}: file entry is not an object")
        name = entry.get("name", "")
        sha = entry.get("sha256", "")
        role = str(entry.get("role", "")).lower()
        if not NAME_SHAPE.match(name) or ".." in name:
            raise Fail(f"{pack_id}: bad file name {name!r}")
        if name.lower() in names:
            raise Fail(f"{pack_id}: duplicate file {name!r}")
        names.add(name.lower())
        if not SHA_SHAPE.match(sha):
            raise Fail(f"{pack_id}: bad sha256 for {name}")
        if role not in ROLES:
            raise Fail(f"{pack_id}: unknown role {role!r} for {name}")
        if role in ("iwad", "pwad"):
            if not name.lower().endswith(".wad"):
                raise Fail(f"{pack_id}: wad role on non-.wad {name}")
            if first_wad_role is None:
                first_wad_role = role
            if role == "iwad":
                iwads += 1
        if role == "music":
            lump = name.lower()[len("music-"):-len(".ogg")] \
                if name.lower().startswith("music-") \
                and name.lower().endswith(".ogg") else ""
            if not re.fullmatch(r"[a-z0-9_]+", lump or ""):
                raise Fail(f"{pack_id}: music file must be "
                           f"music-<lump>.ogg: {name}")
            if lump in music_lumps:
                raise Fail(f"{pack_id}: duplicate music lump {lump}")
            music_lumps.add(lump)
    if iwads != 1 or first_wad_role != "iwad":
        raise Fail(f"{pack_id}: need exactly 1 iwad, first in load order")
    return files


def verify_pack_dir(pack_id, pack_dir):
    """Return the parsed manifest after exact-set + hash proof."""
    manifest_path = os.path.join(pack_dir, "pack-manifest.json")
    if not os.path.isfile(manifest_path):
        raise Fail(f"{pack_id}: missing {manifest_path}")
    with open(manifest_path, encoding="utf-8") as fh:
        manifest = _load_json(fh, f"{pack_id}: manifest")
    files = validate_manifest(pack_id, manifest)
    listed = {f["name"] for f in files}
    on_disk = set()
    for entry in list(os.scandir(pack_dir)):
        if entry.is_dir():
            raise Fail(f"{pack_id}: unexpected subdirectory "
                       f"{entry.name!r} in baked pack")
        if entry.name != "pack-manifest.json":
            on_disk.add(entry.name)
    if on_disk != listed:
        raise Fail(f"{pack_id}: baked file set mismatch: "
                   f"unlisted={sorted(on_disk - listed)} "
                   f"missing={sorted(listed - on_disk)}")
    for entry in files:
        path = os.path.join(pack_dir, entry["name"])
        digest = hashlib.sha256()
        with open(path, "rb") as fh:
            for chunk in iter(lambda: fh.read(1024 * 1024), b""):
                digest.update(chunk)
        if digest.hexdigest().lower() != entry["sha256"].lower():
            raise Fail(f"{pack_id}: hash mismatch: {entry['name']}")
    return manifest


def assemble(spec_packs, packs_root, catalog_out):
    entries = []
    for pack in spec_packs:
        manifest = verify_pack_dir(
            pack["id"], os.path.join(packs_root, pack["id"]))
        entries.append({"id": pack["id"], "title": pack["title"],
                        "manifest": manifest})
    catalog = {"catalog": "megadoom", "version": 1, "packs": entries}
    tmp = catalog_out + ".tmp"
    with open(tmp, "w", encoding="utf-8") as fh:
        json.dump(catalog, fh, indent=2)
        fh.write("\n")
    os.replace(tmp, catalog_out)
    return entries


def verify_assets(assets_dir):
    catalog_path = os.path.join(assets_dir, "megadoom-catalog.json")
    if not os.path.isfile(catalog_path):
        raise Fail(f"missing {catalog_path}")
    # A stale single-pack bake must never ride along beside a
    # catalog: root payload/manifest next to megadoom-catalog.json
    # means the last bake was not a clean multi-pack bake.
    for entry in list(os.scandir(assets_dir)):
        if entry.is_file() and (
                entry.name == "pack-manifest.json"
                or entry.name.lower().endswith((".wad", ".sntc", ".ogg"))):
            raise Fail(f"stale single-pack file beside catalog: "
                       f"{entry.name} (re-run bake-megadoom.sh)")
    with open(catalog_path, encoding="utf-8") as fh:
        catalog = _load_json(fh, "catalog")
    if catalog.get("catalog") != "megadoom" \
            or catalog.get("version") != 1:
        raise Fail("catalog marker/version not megadoom/1")
    packs = catalog.get("packs")
    if not isinstance(packs, list) or not packs:
        raise Fail("catalog lists no packs")
    if len(packs) > MAX_PACKS:
        raise Fail(f"catalog: {len(packs)} packs > cap {MAX_PACKS}")
    seen = set()
    for entry in packs:
        pack_id = entry.get("id", "")
        title = entry.get("title", "")
        if not ID_SHAPE.match(pack_id):
            raise Fail(f"catalog: bad pack id {pack_id!r}")
        if pack_id in seen:
            raise Fail(f"catalog: duplicate pack id {pack_id!r}")
        seen.add(pack_id)
        if not TITLE_SHAPE.match(title):
            raise Fail(f"catalog: bad title for {pack_id!r}")
        embedded = entry.get("manifest")
        validate_manifest(pack_id, embedded)
        on_disk = verify_pack_dir(
            pack_id, os.path.join(assets_dir, "packs", pack_id))
        if on_disk != embedded:
            raise Fail(f"{pack_id}: embedded catalog manifest != "
                       "packs/<id>/pack-manifest.json")
    packs_root = os.path.join(assets_dir, "packs")
    if os.path.isdir(packs_root):
        extra = {e.name for e in list(os.scandir(packs_root))} - seen
        if extra:
            raise Fail(f"unlisted baked pack dir(s): {sorted(extra)}")
    return packs


def emit_plan(packs, out):
    """NUL-delimited bake plan for bake-megadoom.sh (no eval):
    per pack: id, wad-count, wad..., option-count, option...
    The whole spec is validated by parse_spec before any field
    is emitted, so a hostile line yields no plan at all."""
    fields = []
    for pack in packs:
        fields += [pack["id"], str(len(pack["wads"]))] + pack["wads"] \
            + [str(len(pack["options"]))] + pack["options"]
    out.write(("\0".join(fields) + "\0").encode("utf-8"))


def main(argv):
    try:
        if len(argv) == 3 and argv[1] in ("check-spec", "plan"):
            with open(argv[2], encoding="utf-8") as fh:
                packs = parse_spec(fh.read())
            if argv[1] == "plan":
                emit_plan(packs, sys.stdout.buffer)
            else:
                for pack in packs:
                    print(pack["id"])
        elif len(argv) == 5 and argv[1] == "assemble":
            with open(argv[2], encoding="utf-8") as fh:
                packs = parse_spec(fh.read())
            entries = assemble(packs, argv[3], argv[4])
            print(f"megadoom catalog: {len(entries)} baked packs "
                  f"-> {argv[4]}")
        elif len(argv) == 3 and argv[1] == "verify":
            packs = verify_assets(argv[2])
            total = sum(len(p["manifest"]["files"]) for p in packs)
            print(f"megadoom catalog verify: {len(packs)} packs, "
                  f"{total} files hash-exact")
        else:
            print(__doc__, file=sys.stderr)
            return 2
    except (Fail, OSError) as e:
        print(f"megadoom_catalog: FAIL: {e}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
