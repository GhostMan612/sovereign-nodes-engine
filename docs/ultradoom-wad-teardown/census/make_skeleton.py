#!/usr/bin/env python3
"""Build OFFICIAL-196-SKELETON.csv from encyclopedia ch01 map tables.

Map names/slots parsed from ~/workspace/doom-encyclopedia/01-timeline-and-maps.md
sections 4.1-4.12; expected source WAD filenames from
~/workspace/your_files/ultradoom-wad-timeline-checklist-2026-12-16.md.
Every stat field = pending-inventory: no official WAD was readable on
the VM (verified 16 Dec 2026), so no official per-map stats are invented.
Fill stats later by running census.py on Glenn's laptop copies (README.md).
"""
import csv, os, re, sys

CH01 = os.path.expanduser("~/workspace/doom-encyclopedia/01-timeline-and-maps.md")
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)),
                   "OFFICIAL-196-SKELETON.csv")

# (section heading prefix, chapter, source wad) in locked campaign order
CHAPTERS = [
    ("4.1", "E1 Knee-Deep in the Dead", "DOOM.WAD"),
    ("4.2", "E2 The Shores of Hell", "DOOM.WAD"),
    ("4.3", "E3 Inferno", "DOOM.WAD"),
    ("4.4", "E4 Thy Flesh Consumed", "DOOM.WAD"),
    ("4.5", "SIGIL (E5)", "SIGIL.WAD"),
    ("4.6", "SIGIL II (E6)", "SIGIL2.WAD (a.k.a. SIGILII.WAD)"),
    ("4.7", "Doom II: Hell on Earth", "DOOM2.WAD"),
    ("4.8", "No Rest for the Living", "NERVE.WAD"),
    ("4.9", "The Plutonia Experiment", "PLUTONIA.WAD"),
    ("4.10", "TNT: Evilution", "TNT.WAD"),
    ("4.11", "Legacy of Rust", "ID1.WAD (+ID1-RES/ID1-WEAP/ID24RES set)"),
]
# Master Levels: checklist section 3 file list (20 files, TEETH x2 = 21),
# in ch01 4.12 branch order. (level name as in ch01, file)
MASTER_FILES = {
    "Attack": "ATTACK.WAD", "The Combine": "COMBINE.WAD",
    "The Catwalk": "CATWALK.WAD", "The Fistula": "FISTULA.WAD",
    "Subterra": "SUBTERRA.WAD", "Subspace": "SUBSPACE.WAD",
    "Canyon": "CANYON.WAD", "The Garrison": "GARRISON.WAD",
    "Paradox": "PARADOX.WAD", "Virgil's Lead (Canto 3)": "VIRGIL.WAD",
    "Minos' Judgement (Canto 4)": "MINOS.WAD", "Nessus (Canto 5)": "NESSUS.WAD",
    "Geryon (Canto 6)": "GERYON.WAD", "Vesperas (Canto 7)": "VESPERAS.WAD",
    "Bloodsea Keep": "BLOODSEA.WAD", "Mephisto's Maosoleum": "MEPHISTO.WAD",
    "The Express Elevator to Hell": "TEETH.WAD (MAP31)",
    "Bad Dream": "TEETH.WAD (MAP32)",
    "Black Tower": "BLACKTWR.WAD", "Titan Manor": "MANOR.WAD",
    "Trapped on Titan": "TTRAP.WAD",
}
STAT_FIELDS = ["sectors", "linedefs", "sidedefs", "vertexes", "things",
               "secrets", "keys_present", "exit_normal_lines",
               "exit_secret_lines", "monsters_easy", "monsters_medium",
               "monsters_hard", "monster_hp_easy", "monster_hp_medium",
               "monster_hp_hard", "weapons_present", "ammo_bullets_units",
               "ammo_shells_units", "ammo_rockets_units", "ammo_cells_units",
               "ammo_fuel_units", "health_points_placed", "reject_bytes",
               "blockmap_bytes"]


def parse_ch01(text):
    """Return {section: [(slot, name, notes), ...]} from markdown tables."""
    sections, current = {}, None
    for line in text.splitlines():
        m = re.match(r"^### (4\.\d+) ", line)
        if m:
            current = m.group(1)
            sections[current] = []
            continue
        if line.startswith("## ") or line.startswith("### "):
            if not m:
                current = None
            continue
        if current and line.startswith("|"):
            cells = [c.strip() for c in line.strip().strip("|").split("|")]
            if not cells or cells[0] in ("Slot", "Lump", "#", "---") \
                    or set(cells[0]) <= {"-", " "}:
                continue
            sections[current].append(cells)
    return sections


def main():
    with open(CH01) as f:
        sections = parse_ch01(f.read())
    rows = []
    for sec, chapter, wad in CHAPTERS:
        for cells in sections.get(sec, []):
            if sec == "4.11":   # | Lump | In-game | Map | Author | Notes |
                slot, name, notes = f"{cells[0]} ({cells[1]})", cells[2], cells[4] if len(cells) > 4 else ""
            else:               # | Slot | Map | Notes |
                slot, name = cells[0], cells[1]
                notes = cells[2] if len(cells) > 2 else ""
            rows.append((chapter, slot, name, wad, notes))
    for cells in sections.get("4.12", []):  # | # | Level | Author | Host | Why |
        name = cells[1]
        rows.append(("Master Levels (secret branches)", f"branch {cells[0]}",
                     name, MASTER_FILES.get(name, "MASTERLEVELS.WAD / see checklist")
                     + " (or MASTERLEVELS.WAD combined)",
                     f"host: {cells[3]}"))
    assert len(rows) == 196, f"expected 196 maps, parsed {len(rows)}"
    with open(OUT, "w", newline="") as f:
        w = csv.writer(f)
        w.writerow(["campaign_order", "chapter", "slot", "map_name",
                    "expected_source_wad", "notes"] + STAT_FIELDS)
        for i, (chapter, slot, name, wad, notes) in enumerate(rows, 1):
            w.writerow([i, chapter, slot, name, wad, notes]
                       + ["pending-inventory"] * len(STAT_FIELDS))
    print(f"wrote {OUT}: {len(rows)} rows "
          f"({len(rows)-21} campaign + 21 Master)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
