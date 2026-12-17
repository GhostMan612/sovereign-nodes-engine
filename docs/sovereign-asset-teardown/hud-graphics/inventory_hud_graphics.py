#!/usr/bin/env python3
"""
Team C — HUD / graphics / fonts inventory (aggregate metadata only).

Reads WAD *directories* (lump name / offset / size) and, for candidate
graphics lumps, the 8-byte picture-format header + column-offset table
solely to classify format and dimensions. It never writes lump payload,
decoded pixels, hashes, or lump text into the output tree.

Inputs (default):
  ~/workspace/wad-vault-local/*.WAD   (uppercase glob, as tasked)
  ~/workspace/wad-vault-local/id1.wad (explicitly tasked for SBARDEF)

Outputs (default, next to this script):
  hud_graphics_inventory.csv  one row per matching lump occurrence
  hud_graphics_summary.csv    per-WAD / per-category aggregates
  sbardef_aggregate.csv       SBARDEF size/line/directive counts (no text)

Optional --samples DIR extracts a few raw sample lumps for local
verification. DIR must be inside the vault; files are written 0600.
Samples are payload and must never be copied into docs/git/Drive.
"""
import argparse
import csv
import os
import re
import struct
import sys
from collections import Counter, defaultdict
from pathlib import Path

VAULT = Path.home() / "workspace" / "wad-vault-local"
OUT_DEFAULT = Path(__file__).resolve().parent

# ---------------------------------------------------------------- categories
# Order matters: first match wins (most specific first).
CATEGORY_RULES = [
    ("sbardef",          re.compile(r"^SBARDEF$")),
    ("endoom_raw_text",  re.compile(r"^ENDOOM$")),
    ("fullscreen_title", re.compile(r"^TITLEPIC$")),
    ("credits_text",     re.compile(r"^CREDITS$")),  # id1: text, not a picture
    ("fullscreen_credit", re.compile(r"^CREDIT$")),
    ("fullscreen_help",  re.compile(r"^HELP\d?$")),
    ("fullscreen_bossback", re.compile(r"^BOSSBACK$")),
    ("fullscreen_other", re.compile(r"^(INTERPIC|VICTORY2|PFUB\d|ENDPIC|CONBACK)$")),
    ("map_name_cwilv",   re.compile(r"^CWILV\d+$")),
    ("map_name_xwilv",   re.compile(r"^XWILV\d+$")),  # id1.wad map names
    ("map_name_wilv",    re.compile(r"^WILV\d+$")),
    ("intermission_map", re.compile(r"^WIMAP\d+$")),
    ("intermission_wi",  re.compile(r"^WI[A-Z0-9]+$")),
    ("face_stf",         re.compile(r"^STF[A-Z0-9]+$")),
    ("font_stcfn_small", re.compile(r"^STCFN\d+$")),
    ("font_sttnum_big",  re.compile(r"^STTNUM\d+$")),
    ("font_stt_other",   re.compile(r"^STT[A-Z0-9]+$")),
    # True status-bar set. Bare ^ST also catches STEP/STONE/STWALL wall
    # patches+flats, STIMA0 (stimpack sprite) and id1 STO*/STEP* patches,
    # so those land in st_prefix_collision instead of inflating HUD totals.
    ("status_st",        re.compile(
        r"^(STBAR|STARMS|STGNUM\d|STYSNUM\d|STKEYS\d|STDISK|STCDROM|STPB\d)$")),
    ("st_prefix_collision", re.compile(r"^ST[A-Z0-9]+$")),
    ("menu_m",           re.compile(r"^M_[A-Z0-9]+$")),
    ("automap_ammnum",   re.compile(r"^AMMNUM\d+$")),
]

# Representative samples (raw lump bytes, vault-only). One per family.
SAMPLE_LUMPS = [
    "TITLEPIC", "STBAR", "STFST01", "STCFN065", "STTNUM0",
    "M_DOOM", "AMMNUM0", "ENDOOM", "BOSSBACK", "WILV00", "CWILV00",
]

# SBARDEF directive keywords counted in aggregate (never quoted).
SBARDEF_KEYWORDS = [
    "statusbar", "fullscreenoffsets", "height", "drawimage", "drawnumber",
    "drawbar", "drawmugshot", "drawkeybar", "drawstring", "drawinventorybar",
    "drawselectedinventory", "drawshader", "fill", "gamemode", "uses",
    "border", "alpha", "translucent", "reverse", "horizontal", "vertical",
    "whennotzero", "notranslate", "interpolation",
]


def category(name: str):
    for cat, rx in CATEGORY_RULES:
        if rx.match(name):
            return cat
    return None


def read_directory(path: Path):
    """Return (wad_type, [(name, offset, size), ...]) from the directory."""
    with path.open("rb") as f:
        header = f.read(12)
        if len(header) < 12 or header[:4] not in (b"IWAD", b"PWAD"):
            raise ValueError(f"{path.name}: not an IWAD/PWAD")
        wad_type = header[:4].decode("ascii")
        num_lumps, dir_offset = struct.unpack("<ii", header[4:12])
        f.seek(dir_offset)
        raw = f.read(16 * num_lumps)
    entries = []
    for i in range(num_lumps):
        off, size = struct.unpack_from("<ii", raw, i * 16)
        name = raw[i * 16 + 8: i * 16 + 16].split(b"\x00")[0].decode("ascii", "replace")
        entries.append((name, off, size))
    return wad_type, entries


def classify_picture(f, offset: int, size: int):
    """
    Doom picture format: u16 width, u16 height, i16 left, i16 top,
    then width x u32 column offsets (from lump start). Each column is a
    chain of posts (u8 topdelta, u8 length, pad, pixels, pad) ended by 0xFF.
    Validate header + every column offset + walk posts; return metadata.
    """
    result = dict(format="unknown", width="", height="",
                  left_offset="", top_offset="", columns_ok="", posts="")
    if size < 8:
        result["format"] = "too_small_for_picture_header"
        return result
    f.seek(offset)
    head = f.read(8)
    width, height, left, top = struct.unpack("<HHhh", head)
    result.update(width=width, height=height, left_offset=left, top_offset=top)
    if not (1 <= width <= 1024 and 1 <= height <= 1024):
        # Raw lump (flat/text/sprite-collision): header bytes are payload,
        # not dimensions — do not report them.
        result.update(format="not_picture_header", width="", height="",
                      left_offset="", top_offset="")
        return result
    if size < 8 + 4 * width:
        result["format"] = "truncated_column_table"
        return result
    f.seek(offset + 8)
    col_offsets = struct.unpack(f"<{width}I", f.read(4 * width))
    if any(not (8 + 4 * width <= c < size) for c in col_offsets):
        result["format"] = "not_picture_bad_column_offset"
        return result
    # Walk posts in each column to confirm structure (bounded, no pixels kept).
    posts = 0
    for c in col_offsets:
        pos = offset + c
        end = offset + size
        guard = 0
        while pos < end and guard < 512:
            f.seek(pos)
            topdelta = f.read(1)[0]
            if topdelta == 0xFF:
                break
            if pos + 2 > end:
                result["format"] = "picture_bad_post"
                return result
            length = f.read(1)[0]
            posts += 1
            pos += 4 + length  # topdelta, length, pad, pixels..., pad
            guard += 1
        else:
            result["format"] = "picture_unterminated_column"
            return result
    result.update(format="doom_picture", columns_ok=width, posts=posts)
    return result


def sbardef_aggregate(f, offset: int, size: int):
    """Aggregate counts only — the lump text itself is never emitted.

    Handles both dialects: ZDoom-style text SBARDEF (directive keyword
    counts) and the JSON SBARDEF found in id1.wad (structural counts:
    statusbars, child nodes by type, number-font names/stems, and the
    lump-like names it references — names only, no values/layout)."""
    f.seek(offset)
    text = f.read(size).decode("latin-1", "replace")
    base = dict(
        size_bytes=size,
        lines=text.count("\n") + (1 if text and not text.endswith("\n") else 0),
        nonblank_lines=sum(1 for ln in text.splitlines() if ln.strip()),
        comment_lines=sum(1 for ln in text.splitlines() if ln.strip().startswith("//")),
    )
    if text.lstrip().startswith("{"):
        import json
        try:
            doc = json.loads(text)
        except ValueError:
            doc = None
        if isinstance(doc, dict):
            key_counts = Counter()
            type_counts = Counter()
            lump_refs = Counter()

            def walk(node):
                if isinstance(node, dict):
                    for k, v in node.items():
                        key_counts[k] += 1
                        if k == "type" and isinstance(v, str):
                            type_counts[v] += 1
                        if k in ("patch", "graphic") and isinstance(v, str) \
                                and re.fullmatch(r"[A-Z0-9_]{1,8}", v):
                            lump_refs[v] += 1
                        walk(v)
                elif isinstance(node, list):
                    for item in node:
                        walk(item)

            walk(doc)
            fonts = []
            for nf in doc.get("data", {}).get("numberfonts", []) \
                    if isinstance(doc.get("data"), dict) else []:
                if isinstance(nf, dict):
                    fonts.append(f"{nf.get('name', '?')}:{nf.get('stem', '?')}")
            bars = doc.get("data", {}).get("statusbars", []) \
                if isinstance(doc.get("data"), dict) else []
            base.update(
                format="json",
                directive_counts=";".join(
                    [f"statusbars={len(bars)}"]
                    + [f"key:{k}={v}" for k, v in sorted(key_counts.items())]
                    + [f"type:{k}={v}" for k, v in sorted(type_counts.items())]
                    + [f"numberfont:{x}" for x in fonts]
                    + [f"ref:{k}={v}" for k, v in sorted(lump_refs.items())]),
            )
            return base
    low = text.lower()
    counts = {kw: len(re.findall(rf"\b{kw}\b", low)) for kw in SBARDEF_KEYWORDS}
    base.update(
        format="text",
        directive_counts=";".join(f"{k}={v}" for k, v in counts.items() if v),
    )
    return base


def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--vault", type=Path, default=VAULT)
    ap.add_argument("--out", type=Path, default=OUT_DEFAULT)
    ap.add_argument("--samples", type=Path, default=None,
                    help="vault-only dir for raw sample lumps (0600)")
    args = ap.parse_args()

    wads = sorted(args.vault.glob("*.WAD"))
    id1 = args.vault / "id1.wad"
    if id1.exists() and id1 not in wads:
        wads.append(id1)
    if not wads:
        sys.exit(f"no WADs found in {args.vault}")
    if args.samples is not None:
        vault_real = args.vault.resolve()
        if vault_real not in args.samples.resolve().parents and \
                args.samples.resolve() != vault_real:
            sys.exit("--samples must be inside the vault")
        args.samples.mkdir(parents=True, exist_ok=True)
        os.chmod(args.samples, 0o700)

    rows = []
    sbar_rows = []
    per_wad_total = {}

    for wad in wads:
        wad_type, entries = read_directory(wad)
        per_wad_total[wad.name] = (wad_type, len(entries))
        seen = Counter()
        with wad.open("rb") as f:
            for idx, (name, offset, size) in enumerate(entries):
                cat = category(name)
                if cat is None:
                    continue
                seen[name] += 1
                if cat == "sbardef":
                    agg = sbardef_aggregate(f, offset, size)
                    sbar_rows.append(dict(wad=wad.name, lump=name, **agg))
                    meta = dict(format=f"sbardef_{agg['format']}", width="", height="",
                                left_offset="", top_offset="",
                                columns_ok="", posts="")
                elif cat == "credits_text":
                    meta = dict(format="text", width="", height="",
                                left_offset="", top_offset="",
                                columns_ok="", posts="")
                elif cat == "endoom_raw_text":
                    # 80x25 CP437 cells, char+attribute pairs = 4000 bytes.
                    meta = dict(format="raw_text_80x25x2" if size == 4000
                                else "raw_text_other_size",
                                width=80 if size == 4000 else "",
                                height=25 if size == 4000 else "",
                                left_offset="", top_offset="",
                                columns_ok="", posts="")
                else:
                    meta = classify_picture(f, offset, size)
                rows.append(dict(
                    wad=wad.name, wad_type=wad_type, lump=name,
                    category=cat, occurrence=seen[name],
                    directory_index=idx, size_bytes=size, **meta))

                if args.samples is not None and name in SAMPLE_LUMPS:
                    dest = args.samples / f"{wad.stem}__{name}.lmp"
                    if not dest.exists():
                        f.seek(offset)
                        dest.write_bytes(f.read(size))
                        os.chmod(dest, 0o600)

    args.out.mkdir(parents=True, exist_ok=True)
    inv = args.out / "hud_graphics_inventory.csv"
    fields = ["wad", "wad_type", "lump", "category", "occurrence",
              "directory_index", "size_bytes", "format", "width", "height",
              "left_offset", "top_offset", "columns_ok", "posts"]
    with inv.open("w", newline="") as fh:
        w = csv.DictWriter(fh, fieldnames=fields)
        w.writeheader()
        w.writerows(rows)

    # Per-WAD / per-category summary.
    agg = defaultdict(lambda: [0, 0, set()])  # count, bytes, lump names
    for r in rows:
        a = agg[(r["wad"], r["category"])]
        a[0] += 1
        a[1] += r["size_bytes"]
        a[2].add(r["lump"])
    summ = args.out / "hud_graphics_summary.csv"
    with summ.open("w", newline="") as fh:
        w = csv.writer(fh)
        w.writerow(["wad", "wad_type", "total_lumps_in_wad", "category",
                    "lump_occurrences", "distinct_lump_names", "total_bytes"])
        for (wad, cat) in sorted(agg):
            count, total, names = agg[(wad, cat)]
            w.writerow([wad, per_wad_total[wad][0], per_wad_total[wad][1],
                        cat, count, len(names), total])

    sb = args.out / "sbardef_aggregate.csv"
    with sb.open("w", newline="") as fh:
        w = csv.writer(fh)
        w.writerow(["wad", "lump", "format", "size_bytes", "lines",
                    "nonblank_lines", "comment_lines", "directive_counts"])
        for r in sbar_rows:
            w.writerow([r["wad"], r["lump"], r["format"], r["size_bytes"],
                        r["lines"],
                        r["nonblank_lines"], r["comment_lines"],
                        r["directive_counts"]])

    print(f"WADs scanned: {len(wads)}")
    for wad in wads:
        t, n = per_wad_total[wad.name]
        matched = sum(1 for r in rows if r["wad"] == wad.name)
        print(f"  {wad.name}: {t}, {n} lumps total, {matched} HUD/graphics matches")
    print(f"inventory rows: {len(rows)} -> {inv}")
    print(f"summary -> {summ}")
    print(f"sbardef rows: {len(sbar_rows)} -> {sb}")
    if args.samples is not None:
        print(f"samples (vault-only, 0600) -> {args.samples}")


if __name__ == "__main__":
    main()
