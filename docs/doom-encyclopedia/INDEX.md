# Mini Doom Encyclopedia — UltraDooM Reference

Built 16 Dec 2026 for Glenn's UltraDooM MegaProject: pure-Kotlin clean-room
Sovereign Nodes Engine, ID24-native, personal baked-in campaign (no BYO/SAF),
UltraDooM first to prove the engine, Sovereign Nodes game second on the proven
engine underneath.

This is a working reference, not a wiki mirror. Every chapter labels claims
**verified / assumed / undocumented / untested / design**, cites documentation
sources, and follows the clean-room rules in
[09-sources-and-clean-room.md](09-sources-and-clean-room.md): no source code
listings, no GPL code, no WAD/music data in git.

## Chapters

| # | Chapter | What it answers |
|---|---------|-----------------|
| 01 | [Timeline and maps](01-timeline-and-maps.md) | Canonical order E1→E4→SIGIL→SIGIL II→Doom II→No Rest→Plutonia→TNT→Legacy of Rust; all 196 maps named (175 campaign + 21 Master branches), secret levels, themes, operations grouping |
| 02 | [Monsters](02-monsters.md) | Full Doom I/II roster tables, ID24/Legacy six, boss specials, elite grafts, Sovereign roster, director counter-composition |
| 03 | [Weapons and items](03-weapons-and-items.md) | Fist→BFG + flamethrower/Calamity Blade, ammo, pickups/powerups, keys, carryover toll, modes |
| 04 | [Mechanics and specials](04-mechanics-and-specials.md) | Tics, movement, RNG, collision, monster AI, hitscan, linedef/sector specials, doors/lifts/teleports |
| 05 | [ID24 / Boom / MBF21](05-id24-boom-mbf21.md) | Compat ladder, generalised specials, DEHACKED/DEHEXTRA, MUSINFO, UMAPINFO/JSON lumps, reserved ranges, display modes |
| 06 | [Level design, seams, operations](06-level-design-seams-operations.md) | Map anatomy, design grammar, seam atlas, hybrid physical-stitch/virtual-seam rule, ~30 Operations, director waves, generation swarm |
| 07 | [Audio and music](07-audio-and-music.md) | DMX, MUS/MIDI, GENMIDI/OPL, dynamic Hodges-vs-classic intensity, Demucs stems, −1.5 dBTP limiter |
| 08 | [Engine and D5 glossary](08-engine-and-d5-glossary.md) | Architecture, renderer, determinism, D5 corpus 0/8 explained, A–Z glossary, project state 16 Dec 2026 |
| 09 | [Sources and clean room](09-sources-and-clean-room.md) | Route B rules, allowed/forbidden sources, bibliography, licensing status, content zones, citation rules |

## Fast answers

- **Latest canonical chapter:** Legacy of Rust (2024, ID24), not No Rest for
  the Living — see [01](01-timeline-and-maps.md).
- **Corpus 0/8:** zero of eight recorded Freedoom demos replay in sync yet;
  engine plays Doom, byte-for-byte identity unproven — see
  [08](08-engine-and-d5-glossary.md).
- **How maps join:** hybrid — physical stitch where the seam atlas proves it
  feasible, virtual seam (door/elevator/airlock) for impossible/hidden joins,
  ~30 Operations at natural story/theme breaks — see
  [06](06-level-design-seams-operations.md).
- **Default display:** ID24-native, HD/FHD widescreen in SOVEREIGN_EXTENDED;
  VANILLA_STRICT stays 320×200 — see [05](05-id24-boom-mbf21.md).
- **Modes:** Classic (basic Doom), Continuous (carry + toll + director, Hell
  Escalates ON), Power Fantasy/Arcade (full arsenal, permadeath lives per
  Operation) — see [03](03-weapons-and-items.md) and
  [06](06-level-design-seams-operations.md).

## Flags carried from the swarm (Glenn's calls)

1. **Calamity Blade** is verified ranged hold-to-charge heatwave, not melee —
   14 Dec brainstorm superseded, flagged in [03](03-weapons-and-items.md).
2. **ID24 reserved specials** are 2048–4095, not 2048–2098 — corrected in
   [05](05-id24-boom-mbf21.md); Sovereign allocation barred there.
3. **Operations count:** strict 4–7 cap at natural hinges yields 32, not 30;
   lever to ~30 is an 8-mission intact-episode Operation — see
   [06](06-level-design-seams-operations.md).

## Maintenance

- New verified knowledge becomes a chapter edit + source citation, same labels.
- Codex Brain routing: `~/brain.md` → `~/workspace/codex-brain/INDEX.md` →
  UltraDooM nodes; this encyclopedia is the long-form companion.
- Master plan: draft PR #13 `docs/ultradoom-master-plan`; engine code PR #11.

## Research library

- Local: `~/workspace/doom-research-library/INDEX.md` — specs/manuals/design/catalog, manifests with source URL/license/size/SHA256. Legal free docs only; copyrighted booklet scans link-only.
