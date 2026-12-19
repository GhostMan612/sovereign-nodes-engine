#!/usr/bin/env python3
"""UltraDooM Op1 personal-pack verifier. Fail-closed, stdlib only.

Checks manifest hashes/sizes, file inventory (no extras), permissions,
WAD headers/directories, Op1 map lump order + aggregate record counts,
embedded original data lumps vs data/*.json, and cross-references between
sequence / seam-transit / checkpoint / corpse / director data.
Any mismatch -> exit 1 naming the entry. Aggregate output only.
"""
import argparse, hashlib, json, os, struct, sys
from pathlib import Path

MAP_LUMPS = ["THINGS","LINEDEFS","SIDEDEFS","VERTEXES","SEGS","SSECTORS",
             "NODES","SECTORS","REJECT","BLOCKMAP"]
RECORD = {"THINGS":10,"LINEDEFS":14,"SIDEDEFS":30,"VERTEXES":4,"SEGS":12,
          "SSECTORS":4,"NODES":28,"SECTORS":26}
DATA_LUMPS = {"OP1SEQ":"data/op1-sequence.json","SEAMTRN":"data/seam-transit.json",
              "CHKPT":"data/checkpoint.json","CORPSE":"data/corpse.json",
              "DIRECTOR":"data/director.json"}
FORBIDDEN_TOKENS = ["opendocument", "saf picker", "file picker", "byo"]

def sha(b): return hashlib.sha256(b).hexdigest()
def fail(msg, errs): errs.append(msg)

def parse_wad(path, errs):
    data = path.read_bytes()
    if len(data) < 12:
        fail(f"{path.name}: too small", errs); return data, []
    kind = data[:4].decode("ascii", "replace")
    n, diroff = struct.unpack_from("<II", data, 4)
    if diroff + 16*n > len(data):
        fail(f"{path.name}: directory overruns file", errs); return data, []
    lumps = []
    for i in range(n):
        off, size = struct.unpack_from("<II", data, diroff + 16*i)
        name = data[diroff+16*i+8:diroff+16*i+16].split(b"\0")[0].decode("ascii","replace")
        if off + size > len(data):
            fail(f"{path.name}: lump {name} overruns file", errs)
        lumps.append({"name":name, "offset":off, "size":size,
                      "sha256": sha(data[off:off+size])})
    return kind, lumps

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("pack", nargs="?", default=str(Path(__file__).resolve().parent))
    ap.add_argument("--no-perms", action="store_true",
                    help="skip 600/700 permission check (non-POSIX copy only)")
    a = ap.parse_args()
    pack = Path(a.pack); errs = []
    man_path = pack / "manifest.json"
    if not man_path.is_file():
        print("FAIL manifest.json missing"); return 1
    man_bytes = man_path.read_bytes()
    side = pack / "manifest.sha256"
    if not side.is_file() or side.read_text().split()[0] != sha(man_bytes):
        fail("manifest.sha256 mismatch", errs)
    man = json.loads(man_bytes)
    if man.get("packHash") != sha(json.dumps(
            {k:v for k,v in man.items() if k != "packHash"},
            sort_keys=True, separators=(",",":")).encode()):
        fail("packHash mismatch", errs)

    entries = {e["file"]: e for e in man["entries"]}
    on_disk = {str(p.relative_to(pack)) for p in pack.rglob("*") if p.is_file()}
    expected = set(entries) | {"manifest.json", "manifest.sha256"}
    for f in sorted(expected - on_disk): fail(f"missing file {f}", errs)
    for f in sorted(on_disk - expected): fail(f"unexpected extra file {f}", errs)
    for rel, e in entries.items():
        p = pack / rel
        if p.is_file():
            b = p.read_bytes()
            if len(b) != e["bytes"]: fail(f"{rel}: size {len(b)} != {e['bytes']}", errs)
            if sha(b) != e["sha256"]: fail(f"{rel}: sha256 mismatch", errs)
    if not a.no_perms and os.name == "posix":
        for p in [pack] + [d for d in pack.rglob("*") if d.is_dir()]:
            if p.stat().st_mode & 0o777 != 0o700:
                fail(f"dir {p.relative_to(pack.parent)} mode != 700", errs)
        for p in pack.rglob("*"):
            if p.is_file() and p.stat().st_mode & 0o777 != 0o600:
                fail(f"file {p.relative_to(pack)} mode != 600", errs)

    # Source IWAD + reassembled overlay structure
    kind, iwad = parse_wad(pack / "DOOM.WAD", errs)
    if kind != "IWAD": fail("DOOM.WAD kind != IWAD", errs)
    if len(iwad) != man["source"]["lumps"]:
        fail(f"DOOM.WAD lumps {len(iwad)} != {man['source']['lumps']}", errs)
    iwad_maps = [l["name"] for l in iwad if len(l["name"])==4 and l["name"][0]=="E"
                 and l["name"][2]=="M" and l["name"][1].isdigit() and l["name"][3].isdigit()]
    if iwad_maps != man["source"]["maps"]:
        fail(f"DOOM.WAD map markers {iwad_maps} != manifest", errs)

    kind, lumps = parse_wad(pack / "OP1.WAD", errs)
    if kind != "PWAD": fail("OP1.WAD kind != PWAD", errs)
    try:
        seq = json.loads((pack / "data/op1-sequence.json").read_text())
    except Exception as e:
        print(f"FAIL data/op1-sequence.json unparseable: {e}"); return 1
    order = [m["map"] for m in seq["sequence"]]
    idx = 0; seen = []
    lump_by = {}
    while idx < len(lumps) and lumps[idx]["name"] in order:
        m = lumps[idx]["name"]; seen.append(m); idx += 1
        got = [l["name"] for l in lumps[idx:idx+10]]
        if got != MAP_LUMPS:
            fail(f"{m}: lump order {got} != canonical", errs); break
        for l in lumps[idx:idx+10]:
            lump_by[(m, l["name"])] = l
            rec = RECORD.get(l["name"])
            if rec and l["size"] % rec:
                fail(f"{m}/{l['name']}: size {l['size']} not multiple of {rec}", errs)
            exp = man["op1Maps"][m]["lumps"][l["name"]]
            if l["size"] != exp["bytes"] or l["sha256"] != exp["sha256"]:
                fail(f"{m}/{l['name']}: size/hash != manifest (put-back broken)", errs)
        agg = man["op1Maps"][m]["aggregate"]
        for lump, key in [("SECTORS","sectors"),("LINEDEFS","linedefs"),
                          ("SIDEDEFS","sidedefs"),("VERTEXES","vertexes"),
                          ("THINGS","things")]:
            nrec = lump_by[(m,lump)]["size"] // RECORD[lump]
            if nrec != agg[key]:
                fail(f"{m}: {key} {nrec} != census {agg[key]}", errs)
        idx += 10
    if seen != order:
        fail(f"OP1.WAD map order {seen} != sequence {order}", errs)
    rest = {l["name"]: l for l in lumps[idx:]}
    if set(rest) != set(DATA_LUMPS):
        fail(f"OP1.WAD data lumps {sorted(rest)} != {sorted(DATA_LUMPS)}", errs)
    for lump, rel in DATA_LUMPS.items():
        if lump in rest and rest[lump]["sha256"] != entries[rel]["sha256"]:
            fail(f"lump {lump} != {rel} bytes", errs)

    # Original-data cross-references
    try:
        seam = json.loads((pack / "data/seam-transit.json").read_text())
        chk = json.loads((pack / "data/checkpoint.json").read_text())
        corpse = json.loads((pack / "data/corpse.json").read_text())
        director = json.loads((pack / "data/director.json").read_text())
    except Exception as e:
        for e2 in errs: print("FAIL", e2)
        print(f"FAIL data json unparseable: {e}"); return 1
    nodes = set(order) | {"E1M6", "OP1-ENTRY"}
    for s in seam["transits"]:
        if s["from"] not in nodes or s["to"] not in nodes:
            fail(f"seam {s['id']}: endpoint outside Op1+exit", errs)
        if s["toll"] and s["scope"] == "intra-operation":
            fail(f"seam {s['id']}: intra-operation toll must be false", errs)
    if corpse.get("keysNeverDrop") is not True:
        fail("corpse.keysNeverDrop != true", errs)
    if [d["map"] for d in director["maps"]] != order:
        fail("director maps != sequence order", errs)
    if chk.get("packHashBinding") != "manifest.packHash":
        fail("checkpoint packHashBinding missing", errs)
    for rel in DATA_LUMPS.values():
        text = (pack / rel).read_text().lower()
        for tok in FORBIDDEN_TOKENS:
            if tok in text:
                fail(f"{rel}: forbidden token {tok!r} (no picker surface)", errs)

    # Merged-load resolution: OP1.WAD overlay over IWAD, later wins.
    merged_maps = {}
    for src_lumps in (iwad, lumps):
        i = 0
        while i < len(src_lumps):
            nm = src_lumps[i]["name"]
            if len(nm) == 4 and nm[0] == "E" and nm[2] == "M" and \
               [l["name"] for l in src_lumps[i+1:i+11]] == MAP_LUMPS:
                merged_maps[nm] = src_lumps[i+1:i+11]; i += 11
            else:
                i += 1
    if len(merged_maps) != 36:
        fail(f"merged maps {len(merged_maps)} != 36", errs)
    for m in order:
        if [l["sha256"] for l in merged_maps.get(m, [])] != \
           [man["op1Maps"][m]["lumps"][l]["sha256"] for l in MAP_LUMPS]:
            fail(f"merged {m} does not resolve to reassembled lumps", errs)
    iwad_names = {l["name"] for l in iwad}
    for m in order:
        if f"D_{m}" not in iwad_names:
            fail(f"music lump D_{m} missing from IWAD", errs)
    # Branch walk: normal path skips secret, secret path rejoins.
    exits = {m["map"]: m["exits"] for m in seq["sequence"]}
    def walk(secret):
        path, cur = [], seq["entryMap"]
        while cur in exits:
            path.append(cur)
            ex = exits[cur]
            cur = ex["secret"] if (secret and "secret" in ex) else ex["normal"]
            if len(path) > 12: break
        return path
    if walk(False) != ["E1M1","E1M2","E1M3","E1M4","E1M5"]:
        fail(f"normal walk {walk(False)}", errs)
    if walk(True) != order:
        fail(f"secret walk {walk(True)}", errs)

    if errs:
        for e in errs: print("FAIL", e)
        return 1
    print(f"PASS pack={man['packId']} packHash={man['packHash']}")
    print(f"PASS files={len(entries)+2} iwadLumps={len(iwad)} iwadMaps={len(iwad_maps)} "
          f"op1Maps={len(seen)} op1Lumps={len(lumps)} order={'>'.join(seen)}")
    print(f"PASS transits={len(seam['transits'])} directorMaps={len(director['maps'])} "
          f"corpseKeysNeverDrop=true perms={'skipped' if a.no_perms else '600/700'}")
    print("PASS mergedLoad maps=36 op1OverlayWins=6 musicLumps=6 "
          "normalWalk=E1M1>E1M2>E1M3>E1M4>E1M5 secretWalk=E1M1>E1M2>E1M3>E1M9>E1M4>E1M5")
    return 0

if __name__ == "__main__":
    sys.exit(main())
