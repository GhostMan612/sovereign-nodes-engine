#!/usr/bin/env python3
"""Team H bake/reassembly: build personal Op1 pack from vault DOOM.WAD.

Personal pack ONLY under ~/workspace/wad-vault-local/op1-pack/ (700/600).
Evidence output (aggregate/manifest/hashes + original data) goes to this
script's directory. No official payload is written to the evidence dir.
Fail-closed: source size/MD5/SHA-256 pinned to Ultimate v1.9ud; any
mismatch aborts before writing the pack.
"""
import csv, hashlib, json, os, shutil, struct, sys
from pathlib import Path

HOME = Path.home()
VAULT = HOME / "workspace/wad-vault-local"
SRC = VAULT / "DOOM.WAD"
PACK = VAULT / "op1-pack"
EVID = Path(__file__).resolve().parent
CENSUS = HOME / "workspace/ultradoom-wad-teardown/census/census-doom.csv"
PIN = {"bytes": 12408292, "md5": "c4fe9fd920207691a9f493668e0a2083",
       "sha256": "6fdf361847b46228cfebd9f3af09cd844282ac75f3edbb61ca4cb27103ce2e7f",
       "edition": "Ultimate Doom v1.9ud", "lumps": 2306}
ORDER = ["E1M1", "E1M2", "E1M3", "E1M9", "E1M4", "E1M5"]
MAP_LUMPS = ["THINGS","LINEDEFS","SIDEDEFS","VERTEXES","SEGS","SSECTORS",
             "NODES","SECTORS","REJECT","BLOCKMAP"]

def sha(b): return hashlib.sha256(b).hexdigest()
def die(m): print("FAIL", m); sys.exit(1)

# --- fail-closed source pin ---
src = SRC.read_bytes()
if len(src) != PIN["bytes"]: die(f"source size {len(src)} != {PIN['bytes']}")
if hashlib.md5(src).hexdigest() != PIN["md5"]: die("source MD5 mismatch")
if sha(src) != PIN["sha256"]: die("source SHA-256 mismatch")
kind = src[:4].decode()
n, diroff = struct.unpack_from("<II", src, 4)
if kind != "IWAD" or n != PIN["lumps"]: die(f"source kind/lumps {kind}/{n}")
directory = []
for i in range(n):
    off, size = struct.unpack_from("<II", src, diroff + 16*i)
    name = src[diroff+16*i+8:diroff+16*i+16].split(b"\0")[0].decode()
    directory.append((name, off, size))
maps36 = [nm for nm, _, _ in directory
          if len(nm) == 4 and nm[0] == "E" and nm[2] == "M"]
if len(maps36) != 36: die(f"source maps {len(maps36)} != 36")

# census aggregate (verified teardown numbers)
census = {}
with open(CENSUS) as f:
    for r in csv.DictReader(f):
        if r["map"] in ORDER:
            census[r["map"]] = {k: int(r[k]) for k in
                ("sectors","linedefs","sidedefs","vertexes","things","secrets",
                 "monsters_hard","monster_hp_hard","health_points_placed",
                 "exit_normal_lines","exit_secret_lines","player_starts")}
if set(census) != set(ORDER): die("census missing Op1 maps")

# --- original data files (wired seam/checkpoint/corpse/director) ---
NAMES = {"E1M1":"Hangar","E1M2":"Nuclear Plant","E1M3":"Toxin Refinery",
         "E1M9":"Military Base","E1M4":"Command Control","E1M5":"Phobos Lab"}
sequence = {
  "schema": 1, "operationId": "op1.phobos-incursion",
  "title": "Operation 1: Phobos Incursion", "entryMap": "E1M1",
  "finaleMap": "E1M5", "nextOperationEntry": "E1M6",
  "bakedIn": True, "pickerSurface": False,
  "sequence": [
    {"position": i, "map": m, "name": NAMES[m], "musicLump": f"D_{m}",
     "secret": m == "E1M9",
     "role": ("opener" if i == 0 else "secret-branch" if m == "E1M9"
              else "finale" if m == "E1M5" else "mission"),
     "exits": ({"normal": "E1M4", "secret": "E1M9"} if m == "E1M3"
               else {"normal": ORDER[i+1]} if i < len(ORDER)-1
               else {"normal": "E1M6", "operationBoundary": True}),
     "aggregate": census[m]} for i, m in enumerate(ORDER)],
  "branchRule": "E1M3 secret exit enters E1M9, whose normal exit rejoins at "
                "E1M4; E1M3 normal exit skips E1M9 straight to E1M4. "
                "Undiscovered secret never blocks the Operation.",
}
def transit(tid, frm, to, scope, verdict, chamber, score):
    return {"id": tid, "from": frm, "to": to, "scope": scope,
            "verdict": verdict, "chamber": chamber, "seamScore": score,
            "toll": scope == "operation-boundary",
            "carry": ["health","armor","weapons","ammo","backpack"],
            "keysResetOnEntry": True,
            "streamPreloadAtProgress": 0.5,
            "checkpointOn": ["seam-entered", "destination-entered"],
            "director": {"budgetReset": True, "spawnInChamber": False},
            "music": {"crossfade": True, "toLump": f"D_{to}" if to.startswith("E") else None}}
seam = {"schema": 1, "operationId": "op1.phobos-incursion",
  "evidence": "scores B001-B006 partially-verified (teardown op1 re-score); "
              "preload point from seam prototype PR11 run (progress 0.5047)",
  "transits": [
    transit("OP1-ENTRY","OP1-ENTRY","E1M1","operation-entry","virtual","airlock",None),
    transit("B001","E1M1","E1M2","intra-operation","physical-candidate","blast-door",83),
    transit("B002","E1M2","E1M3","intra-operation","physical-candidate","blast-door",87),
    transit("B003","E1M3","E1M9","secret-branch","virtual-hard-fail","drop-shaft",77),
    transit("B003N","E1M3","E1M4","intra-operation","virtual","blast-door",None),
    transit("B004","E1M9","E1M4","secret-branch","virtual-hard-fail","elevator",70),
    transit("B005","E1M4","E1M5","intra-operation","physical-candidate","blast-door",87),
    transit("B006","E1M5","E1M6","operation-boundary","physical-candidate","blast-door",82),
  ],
  "physicalNote": "physical-candidate = atlas verdict; runtime ships virtual "
                  "chamber transit until physical stitch is measured (TD-04). "
                  "Seamless either way: no menu, no intermission inside Op1.",
}
checkpoint = {"schema": 1, "operationId": "op1.phobos-incursion",
  "packHashBinding": "manifest.packHash",
  "snapshots": [
    {"id": "operation-entry", "when": "E1M1 entered first time",
     "purpose": "death restarts the Operation from here"},
    {"id": "seam", "when": "each transit destination entered",
     "purpose": "resume / branch rejoin without replaying cleared maps"}],
  "fields": ["packHash","operationId","map","position","health","armor",
             "weapons","ammo","backpack","secretsFound","kills","directorState",
             "corpse","mode","skill","tic"],
  "rules": ["save with mismatched packHash warns, never silently loads",
            "secret-branch snapshot (E1M9) does not overwrite E1M4 rejoin state",
            "keys are per-map and are not restored across a transit"],
}
corpse = {"schema": 1, "operationId": "op1.phobos-incursion",
  "keysNeverDrop": True, "maxCorpses": 1,
  "secondDeath": "overwrites previous corpse",
  "respawnIssueDrops": False, "permadeathCorpse": False,
  "drops": ["weapons","ammo","armor-at-death"],
  "timerSecondsByMode": {"arcade": 420, "continuous": 300, "ironman": 180},
  "timerStatus": "assumed proposal (master plan s4), Glenn call; HUD-visible, "
                 "kill extension capped",
  "placement": "death map + death position, inside the reset Operation; "
               "E1M9 death corpse must remain reachable on secret re-entry "
               "(E1M9 hard HP 7720 vs placed health 226 is the tightest leg)",
  "onDeath": "restart Operation from operation-entry snapshot, corpse placed "
             "for recovery run",
}
ALIVE = {"E1M1":10,"E1M2":11,"E1M3":13,"E1M9":14,"E1M4":14,"E1M5":16}
director = {"schema": 1, "operationId": "op1.phobos-incursion",
  "kept": True, "classicMode": "off",
  "rules": ["natural anchors only, never line-of-sight, never <192u",
            "never in seam chambers or on key tiles",
            "era pool: Doom I roster only (no plasma/BFG/cells in Op1)",
            "budget sub-linear in player power; unspent budget logs, map does not bend",
            "counter-composition, never immunity"],
  "capsStatus": "alive caps assumed (grammar DW-06 v2 band 10->16 finale); "
                "hitscan sub-cap <= 1/3 alive; wave HP cap assumed 25% of "
                "placed hard HP per map, retune on playtest telemetry",
  "maps": [{"map": m, "position": i,
            "placedHardMonsters": census[m]["monsters_hard"],
            "placedHardHp": census[m]["monster_hp_hard"],
            "placedHealth": census[m]["health_points_placed"],
            "hpPerPlacedHealth": round(census[m]["monster_hp_hard"] /
                                       census[m]["health_points_placed"], 2),
            "waveHpCap": round(0.25 * census[m]["monster_hp_hard"]),
            "aliveCap": ALIVE[m], "hitscanCap": ALIVE[m] // 3}
           for i, m in enumerate(ORDER)],
}
data_files = {"data/op1-sequence.json": sequence, "data/seam-transit.json": seam,
              "data/checkpoint.json": checkpoint, "data/corpse.json": corpse,
              "data/director.json": director}
data_bytes = {rel: (json.dumps(obj, indent=1, sort_keys=False) + "\n").encode()
              for rel, obj in data_files.items()}
LUMP_FOR = {"data/op1-sequence.json":"OP1SEQ","data/seam-transit.json":"SEAMTRN",
            "data/checkpoint.json":"CHKPT","data/corpse.json":"CORPSE",
            "data/director.json":"DIRECTOR"}

# --- reassemble OP1.WAD: Op1 map lumps verbatim in sequence order + data lumps ---
pos = {nm: i for i, (nm, _, _) in enumerate(directory)}
out_lumps = []  # (name, bytes)
op1_maps = {}
for m in ORDER:
    i = pos[m]
    got = [directory[i+1+j][0] for j in range(10)]
    if got != MAP_LUMPS: die(f"{m} lump order {got}")
    out_lumps.append((m, b""))
    op1_maps[m] = {"aggregate": census[m], "lumps": {}}
    for j, lump in enumerate(MAP_LUMPS):
        nm, off, size = directory[i+1+j]
        payload = src[off:off+size]
        out_lumps.append((lump, payload))
        op1_maps[m]["lumps"][lump] = {"bytes": size, "sha256": sha(payload)}
for rel in data_files:
    out_lumps.append((LUMP_FOR[rel], data_bytes[rel]))

body = bytearray(b"PWAD" + struct.pack("<II", len(out_lumps), 0))
offsets = []
for nm, payload in out_lumps:
    offsets.append(len(body)); body += payload
diroff_out = len(body)
for (nm, payload), off in zip(out_lumps, offsets):
    body += struct.pack("<II", off, len(payload)) + nm.encode().ljust(8, b"\0")[:8]
struct.pack_into("<I", body, 8, diroff_out)
op1_wad = bytes(body)

# --- write pack (700/600) ---
if PACK.exists():
    for p in sorted(PACK.rglob("*"), reverse=True):
        p.unlink() if p.is_file() else p.rmdir()
(PACK / "data").mkdir(parents=True, exist_ok=True)
os.chmod(PACK, 0o700); os.chmod(PACK / "data", 0o700)
files = {"DOOM.WAD": src, "OP1.WAD": op1_wad, **data_bytes,
         "verify_pack.py": (EVID / "verify_pack.py").read_bytes(),
         "HANDOFF.md": (EVID / "HANDOFF-laptop-android.md").read_bytes()}
for rel, b in files.items():
    p = PACK / rel; p.write_bytes(b); os.chmod(p, 0o600)

entries = [{"id": {"DOOM.WAD":"chapter.ultimate","OP1.WAD":"operation.op1-overlay"}
            .get(rel, "data." + Path(rel).stem),
            "kind": "iwad" if rel == "DOOM.WAD" else
                    "pwad-overlay" if rel == "OP1.WAD" else
                    "data" if rel.startswith("data/") else "tool",
            "file": rel, "bytes": len(b), "sha256": sha(b)}
           for rel, b in sorted(files.items())]
manifest = {"schema": 1, "packId": "ultradoom.op1.phobos-incursion",
  "packVersion": 1, "personalOnly": True, "bakedIn": True,
  "source": {"file": "DOOM.WAD", "edition": PIN["edition"],
             "bytes": PIN["bytes"], "md5": PIN["md5"], "sha256": PIN["sha256"],
             "kind": "IWAD", "lumps": PIN["lumps"], "maps": maps36},
  "loadOrder": ["DOOM.WAD", "OP1.WAD"],
  "sequence": ORDER, "op1Maps": op1_maps, "entries": entries,
  "totals": {"sectors": sum(census[m]["sectors"] for m in ORDER),
             "linedefs": sum(census[m]["linedefs"] for m in ORDER),
             "things": sum(census[m]["things"] for m in ORDER),
             "secrets": sum(census[m]["secrets"] for m in ORDER),
             "monstersHard": sum(census[m]["monsters_hard"] for m in ORDER),
             "monsterHpHard": sum(census[m]["monster_hp_hard"] for m in ORDER),
             "healthPlaced": sum(census[m]["health_points_placed"] for m in ORDER)},
}
manifest["packHash"] = sha(json.dumps(manifest, sort_keys=True,
                                      separators=(",", ":")).encode())
man_bytes = (json.dumps(manifest, indent=1) + "\n").encode()
for rel, b in [("manifest.json", man_bytes),
               ("manifest.sha256", f"{sha(man_bytes)}  manifest.json\n".encode())]:
    p = PACK / rel; p.write_bytes(b); os.chmod(p, 0o600)

# --- evidence copies: manifest/hashes + original data only, no payload ---
(EVID / "pack-manifest.json").write_bytes(man_bytes)
for rel, b in data_bytes.items():
    (EVID / rel).write_bytes(b)
proof = {"packId": manifest["packId"], "packHash": manifest["packHash"],
  "source": {k: PIN[k] for k in ("bytes","md5","sha256","edition","lumps")},
  "op1Wad": {"bytes": len(op1_wad), "sha256": sha(op1_wad),
             "lumps": len(out_lumps), "mapOrder": ORDER,
             "dataLumps": sorted(LUMP_FOR.values())},
  "putBack": "every OP1.WAD map lump sha256 == source lump sha256 (manifest "
             "op1Maps) and record counts == census aggregate; verified by "
             "verify_pack.py against the pack on disk",
  "totals": manifest["totals"],
  "entries": entries}
(EVID / "putback-proof.json").write_text(json.dumps(proof, indent=1) + "\n")
print(f"built pack files={len(files)+2} op1WadBytes={len(op1_wad)} "
      f"op1Lumps={len(out_lumps)} packHash={manifest['packHash']}")
print("totals", manifest["totals"])
