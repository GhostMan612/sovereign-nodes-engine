#!/usr/bin/env python3
"""Generate deck-assignment-op1-5.csv + bake-manifest-fields.csv (design data,
no audio payloads). Classic lump per map comes from map-music-mapping.csv."""
import csv
from pathlib import Path
OUT = Path(__file__).resolve().parent

MOOD = {
 "Op1": ("techbase cold-start", "low machinery drone, sparse", "bleed->full fast, tutorial-readable", "CALM floor E1M1 opening; standard curve"),
 "Op2": ("corruption creep", "drone gains dissonance at E2M1", "standard", "TENSE floor from E2M1"),
 "Op3": ("boss->hell threshold", "hell bed enters at E3M1", "standard; boss swell E2M8", "BOSS override E2M8 finale"),
 "Op4": ("full hell", "dominant dread bed", "riff as defiance, late entry", "high TENSE floor; BOSS E3M8"),
 "Op5": ("vengeance (E4 reuses shuffled E1/E2/E3 classic tracks, no new E4 tracks)", "thin hostile bed, Hodges-forward to mask track reuse", "aggressive response; bleed lower than Op1 so reuse reads as callback, not repeat", "HECTIC-leaning, fast rise; BOSS-leaning E4M6 finale"),
 "Op6(part)": ("vengeance tail -> SIGIL threshold", "as Op5, ritual drone at seam", "aggressive", "HECTIC-leaning"),
}
SECRET = {"E1M9", "E2M9", "E3M9", "E4M9"}
FINALE = {"E1M5": "Op1 finale (Phobos Lab)", "E2M4": "Op2 finale (Deimos Lab)",
          "E3M2": "Op3 finale (Slough of Despair)", "E3M8": "Op4 finale (Dis)",
          "E4M6": "Op5 finale (Against Thee Wickedly)"}

rows = list(csv.DictReader(open(OUT / "map-music-mapping.csv")))
with open(OUT / "deck-assignment-op1-5.csv", "w", newline="") as f:
    w = csv.writer(f)
    w.writerow(["operation", "map", "classic_lump_deckB", "classic_duration_s", "reuse_note",
                "mood", "deckA_hodges_role", "deckB_classic_posture", "intensity_bias", "seam_transition"])
    for r in rows:
        if r["operation"] == "-": continue
        mood, a, b, bias = MOOD[r["operation"]]
        notes = []
        if r["slot"] in SECRET: notes.append("secret: CALM-leaning bed, spike on return")
        if r["slot"] in FINALE: notes.append(FINALE[r["slot"]] + ": BOSS floor")
        w.writerow([r["operation"], r["slot"], r["music_lump"], r["duration_s"], r["reuse_of"],
                    mood, a, b, bias + ("; " + "; ".join(notes) if notes else ""),
                    "seam chamber: DeckB ducks to bleed, DeckA breathes; classic punches in at far threshold (ID24 direction-aware line); no restart if same lump continues"])

FIELDS = [
 # scope, field, type, required, source, validation
 ("wad", "filename_exact_case", "string", "yes", "vault inventory", "exact case; fail-closed on mismatch"),
 ("wad", "byte_size", "int", "yes", "measured", "== file length"),
 ("wad", "sha256", "hex64", "yes", "measured", "recompute at bake; mismatch = refuse bake"),
 ("wad", "md5_legacy_id", "hex32", "no", "measured", "edition identification only (v1.9ud etc.)"),
 ("wad", "edition_version", "string", "yes", "hash match / Glenn", "e.g. Ultimate v1.9ud; unknown = Glenn call"),
 ("wad", "kind_iwad_pwad", "enum", "yes", "header sniff", "IWAD|PWAD"),
 ("wad", "lump_count", "int", "yes", "directory", "== directory entries"),
 ("wad", "chapter_assignment", "string", "yes", "plan", "E1-E4 / Op coverage"),
 ("wad", "storage_class", "enum", "yes", "policy", "personal-vault-only; never git/public"),
 ("lump", "lump_name", "string<=8", "yes", "directory", "uppercase; duplicates listed per occurrence"),
 ("lump", "occurrence_index", "int", "yes", "directory", "duplicate names keep every occurrence"),
 ("lump", "size_bytes", "int", "yes", "directory", ">0 for audio"),
 ("lump", "sha256", "hex64", "yes", "measured at bake", "hash crosses; payload never does"),
 ("lump", "category", "enum", "yes", "taxonomy", "music|sfx_ds|sfx_dp|bank"),
 ("music", "format_sniff", "enum", "yes", "magic bytes", "MUS|MIDI|other; never infer from name/size"),
 ("music", "duration_ticks_140hz", "int", "MUS only", "event walk aggregate", "score_end reached exactly at lump end"),
 ("music", "duration_s", "float", "yes", "ticks/140 or measured", ">0"),
 ("music", "channels_used", "int", "MUS only", "event aggregate", "incl. percussion ch15 flag separate"),
 ("music", "percussion_channel", "bool", "MUS only", "event aggregate", ""),
 ("music", "instrument_count", "int", "MUS only", "header", "GENMIDI bank must cover referenced set"),
 ("music", "events_aggregate", "object", "no", "event walk", "note_on/off/pitch/controller counts only, no sequence"),
 ("music", "assigned_slots", "string[]", "yes", "assignment table", "every map/title/intermission slot exactly once; E4 shuffled-reuse table explicit (not sequential E1)"),
 ("music", "loop_behaviour", "enum", "yes", "format", "MUS restart-at-end; baked audio needs loop_start_s/loop_end_s"),
 ("music", "deck_role", "enum", "yes", "design", "classic|intermission|title|finale"),
 ("music", "bank_rendered_with", "enum", "if pre-rendered", "bake", "bankB|GENMIDI-OPL (+which GENMIDI set)"),
 ("sfx", "dmx_format", "int", "yes", "header", "==3 or flag"),
 ("sfx", "sample_rate_hz", "int", "yes", "header", "11025 expected; 22050 flagged (DSITMBK)"),
 ("sfx", "audible_samples", "int", "yes", "header", "declared-32 pads; size==8+declared"),
 ("sfx", "duration_s", "float", "yes", "derived", "audible/rate"),
 ("sfx", "category_subcategory", "enum", "yes", "taxonomy", "weapon|monster|door|pickup|world|player_ui + subcategory"),
 ("sfx", "priority_same_origin_group", "object", "if tuned", "design", "channel-steal priority; one voice per origin"),
 ("bank", "genmidi_size_sha256", "object", "yes", "measured", "11908 B expected; Doom I set != Doom II set"),
 ("bank", "dmxgus_present", "bool", "yes", "directory", "catalogued; engine may ignore"),
 ("hodges_deckA", "track_id_title", "string", "yes", "Glenn inventory", "no Hodges audio crosses to repo/VM docs"),
 ("hodges_deckA", "source_release", "string", "yes", "Glenn", "PSX Doom|PSX Final|Doom64|other - Glenn call, blocks bake"),
 ("hodges_deckA", "sha256_byte_size_codec_rate_channels", "object", "yes", "measured laptop-side", "hash/size only cross"),
 ("hodges_deckA", "duration_s_loop_points", "object", "yes", "measured", "seamless loop verified by ear/measurement"),
 ("hodges_deckA", "assigned_operations_mood_tags", "string[]", "yes", "design", "Op1-5 roles in deck-assignment CSV"),
 ("loudness", "integrated_lufs", "float", "baked audio", "measured post-norm", "per deck/track; reference LUFS recorded"),
 ("loudness", "true_peak_dbtp", "float", "yes", "measured 4x oversampled", "<= -1.5 at final bus; per-track headroom recorded"),
 ("loudness", "sample_peak_dbfs_rms_dbfs", "object", "no", "measured", "SFX pile-up budgeting"),
 ("mix", "limiter_ceiling_dbtp", "float", "yes", "locked rule", "== -1.5 exactly; changing it is a Glenn call"),
 ("mix", "crossfade_curve_times", "object", "yes", "design", "equal-power; hectic punch ~0.5s, calm return ~6s (assumed)"),
 ("mix", "ducking_rules", "object", "yes", "design", "seam duck + loud-SFX duck depths/times"),
 ("provenance", "bake_machine_date_tool_versions", "object", "yes", "bake log", "personal bake only; reproducible manifest"),
 ("provenance", "exclusions_verified", "bool", "yes", "scan", "no mus/mp3/ogg/wav/wad payloads in git/docs; scan output recorded"),
]
with open(OUT / "bake-manifest-fields.csv", "w", newline="") as f:
    w = csv.writer(f); w.writerow(["scope", "field", "type", "required", "source", "validation"]); w.writerows(FIELDS)
print("deck rows + manifest fields written:", len(FIELDS))
