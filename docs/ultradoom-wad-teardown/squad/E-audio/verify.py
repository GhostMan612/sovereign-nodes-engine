#!/usr/bin/env python3
"""Verify E-audio deliverables: forbidden files, row counts, cross-sums."""
import csv, json, collections
from pathlib import Path
OUT = Path(__file__).resolve().parent
fails = []
def check(name, ok, detail=""):
    print(("PASS" if ok else "FAIL"), name, detail)
    if not ok: fails.append(name)

forbidden = [p.name for p in OUT.rglob("*") if p.suffix.lower() in
             {".mus", ".mp3", ".ogg", ".wav", ".wad", ".mid", ".midi", ".flac"}]
check("no forbidden audio/wad files", not forbidden, str(forbidden))

def rows(f): return list(csv.DictReader(open(OUT / f)))
entries, music, sfx = rows("audio-entries.csv"), rows("music-census.csv"), rows("sfx-census.csv")
mapping, deck, fields = rows("map-music-mapping.csv"), rows("deck-assignment-op1-5.csv"), rows("bake-manifest-fields.csv")
summary = json.loads((OUT / "summary.json").read_text())

check("entries 291", len(entries) == 291 == summary["audio_entries"])
check("music unique 32", len(music) == 32 == summary["music"]["unique"])
check("sfx unique 67", len(sfx) == 67 == summary["sfx_ds"]["unique"])
check("mapping 36 maps + 5 slots", len(mapping) == 41)
check("mapping covers E1M1..E4M9", {r["slot"] for r in mapping if r["operation"] != "-"} ==
      {f"E{e}M{m}" for e in range(1, 5) for m in range(1, 10)})
check("zero D_E4* lumps anywhere", not any(r["music_lump"].startswith("D_E4") for r in mapping)
      and summary["music"]["e4_lumps"] == [])
check("E4 table shuffled (not sequential E1)",
      [r["music_lump"] for r in mapping if r["slot"].startswith("E4")] ==
      ["D_E3M4", "D_E3M2", "D_E3M3", "D_E1M5", "D_E2M7", "D_E2M4", "D_E2M6", "D_E2M5", "D_E1M9"])
check("deck 36 rows Op1-5+Op6part", len(deck) == 36)
check("manifest fields 46", len(fields) == 46)
check("music unique bytes", sum(int(r["size_bytes"]) for r in music) == summary["music"]["unique_bytes"] == 608128)
check("sfx unique bytes", sum(int(r["size_bytes"]) for r in sfx) == summary["sfx_ds"]["unique_bytes"] == 687489)
check("sfx categories sum 67", sum(summary["sfx_by_category"].values()) == 67)
check("all MUS parse exact (score end == lump end)",
      all(int(r["score_start"]) + int(r["score_len"]) == int(r["size_bytes"]) for r in music))
check("all SFX size checks", all(r["size_check_ok"] == "True" for r in sfx))
check("duplicates hash-identical", summary["all_duplicates_hash_identical"] is True
      and summary["duplicate_entries"] == 123)

prior = list(csv.DictReader(open(OUT / "../../audio/audio-lumps-doom.csv")))
mine = collections.Counter((r["lump_name"], int(r["size_bytes"])) for r in entries)
theirs = collections.Counter((r["lump_name"], int(r["size_bytes"])) for r in prior)
check("entry multiset matches prior audio-lumps-doom.csv", mine == theirs,
      f"mine={sum(mine.values())} prior={sum(theirs.values())}")

print("RESULT:", "ALL PASS" if not fails else f"FAILURES {fails}")
raise SystemExit(1 if fails else 0)
