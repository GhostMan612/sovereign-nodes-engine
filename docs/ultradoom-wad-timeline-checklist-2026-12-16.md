# UltraDooM WAD Timeline + Laptop Inventory Checklist

**Date:** 16 Dec 2026  
**Purpose:** Glenn verifies the Doom folder on his laptop: do I have every WAD, in the correct UltraDooM timeline order, and which exact version of each?  
**Source spine:** `~/workspace/doom-encyclopedia/01-timeline-and-maps.md` (196 maps named).  
**Rule:** WADs stay on Glenn's laptop / private Drive vault. Never git, never public APK. Record hashes here or in the bake manifest — hashes are safe to share, WADs are not.

---

## 1. The actual timeline (UltraDooM play order)

Story order, locked. This is the order maps get stitched into Operations — **not** release order, **not** difficulty order.

```
 1  E1  Knee-Deep in the Dead        (Doom, 1993)
 2  E2  The Shores of Hell           (Doom, 1993)
 3  E3  Inferno                      (Doom, 1993)
 4  E4  Thy Flesh Consumed           (Ultimate Doom, 1995)
 5  E5  SIGIL                        (Romero, 2019 — adopted official)
 6  E6  SIGIL II                     (Romero, 2023 — adopted official)
 7     Doom II: Hell on Earth       (1994)
 8     No Rest for the Living       (Nerve, 2010)
 9     The Plutonia Experiment      (Final Doom, 1996)  ← story order
10     TNT: Evilution                (Final Doom, 1996)  ← Plutonia BEFORE TNT
11     Legacy of Rust               (id/Nightdive/MachineGames, 2024, ID24)
 +     Master Levels ×21            (1995 — NO story slot; hidden secret branches)
```

Why it looks "wrong" vs release dates:

- **SIGIL I/II sit between E4 and Doom II** even though they shipped 2019/2023. Romero wrote them as Episodes 5 and 6: Baphomet sabotages the teleporter home after E4. Bethesda adopted SIGIL as an official add-on (2020) and both ship in *Doom + Doom II* (2024).
- **Plutonia before TNT** even though TNT is usually played first (easier). The manuals: Plutonia's UAC is newly refounded after the Earth invasion; TNT's Io base runs under government supervision at least a year after that reformation. Story order wins; difficulty dip in TNT is authored truth.
- **Legacy of Rust is last** — newest canonical chapter (8 Aug 2024), chronology ca. 2050s, after Final Doom, before Doom 64. It is also the ID24 chapter: campaign ends on the newest standard.
- **Master Levels have no timeline slot at all.** Official product, zero story. UltraDooM hides all 21 as secret branches off host maps (placement locked 14 Dec 2026, §4 below).
- **Not in the campaign:** Doom 64 + Lost Levels (wishlist sibling, different engine), Doom 3 / 2016 / Eternal / Dark Ages (out).

**Totals:** 175 campaign maps + 21 Master branches = **196 playable**. Main-line only (skip every secret): 160. Authored secret levels inside the 175: 15.

---

## 2. Expected files per chapter — the checklist

Tick each box against the laptop folder. "Maps" includes secret levels. Record **size + SHA-256** for every file found (§5) — filename alone does not prove version.

### Chapters 1–4: Ultimate Doom (one IWAD covers E1–E4)

- [ ] **`DOOM.WAD`** — The Ultimate Doom IWAD
  - Maps: **36** = E1M1–E1M9, E2M1–E2M9, E3M1–E3M9, E4M1–E4M9 (each episode 8 + 1 secret)
  - Secret levels: E1M9 Military Base (from E1M3), E2M9 Fortress of Mystery (E2M5), E3M9 Warrens (E3M6), E4M9 Fear (E4M2)
  - ⚠️ **Trap:** `DOOM1.WAD` = shareware, E1 only (9 maps). Registered `DOOM.WAD` (pre-Ultimate) = E1–E3 only, no E4. If E4M1 isn't in there, it's not Ultimate. Version target: **v1.9 Ultimate**.
  - Size: ______ bytes · SHA-256: ______________________________________

### Chapter 5: SIGIL (E5)

- [ ] **`SIGIL.WAD`** — Romero Episode 5 (PWAD, loads on DOOM.WAD)
  - Maps: **9** = E5M1–E5M9 (secret E5M9 Realm of Iblis, from E5M6)
  - ⚠️ **Traps:** billed as "18 maps" — that's 9 campaign + 9 deathmatch arenas; campaign count is 9. Optional music add-on `SIGIL_SHREDS.WAD` (Buckethead) is a separate file — nice to have, not a chapter. Free vs paid versions differ in music; record which.
  - Size: ______ · SHA-256: ______________________________________

### Chapter 6: SIGIL II (E6)

- [ ] **`SIGIL2.WAD`** (also seen as `SIGILII.WAD` in KEX/Bethesda.net downloads — same chapter, record actual name)
  - Maps: **9** = E6M1–E6M9 (secret E6M9 Shattered Homecoming, from E6M3)
  - ⚠️ **Traps:** MIDI-soundtrack and MP3-soundtrack builds both exist — different hashes, same maps. Note: SIGIL II triples Spider Mastermind HP (3000→9000) in its own data; that's expected, not corruption.
  - Size: ______ · SHA-256: ______________________________________

### Chapter 7: Doom II

- [ ] **`DOOM2.WAD`** — Doom II: Hell on Earth IWAD
  - Maps: **32** = MAP01–MAP32 (secret MAP31 Wolfenstein from MAP15, super-secret MAP32 Grosse from MAP31)
  - ⚠️ **Traps:** version matters — target **v1.9**. BFG Edition `DOOM2.WAD` is censored (Wolfenstein levels reskinned, red-cross medikits changed) — playable but not the canonical bytes; record which one Glenn has. Some re-releases bundle `EXTRAS.WAD` alongside — that's port extras, not a chapter.
  - Size: ______ · SHA-256: ______________________________________

### Chapter 8: No Rest for the Living

- [ ] **`NERVE.WAD`** — Nerve Software episode (PWAD on DOOM2.WAD)
  - Maps: **9** = MAP01–MAP09 in-file (Level 1–9 in-game; secret Level 9 March of the Demons, from Level 4 Hell Mountain)
  - ⚠️ **Traps:** extracted copies from Xbox 360 / BFG Edition / PSN sometimes carry odd names — if the file isn't `NERVE.WAD`, record its real name and verify 9 maps inside. Slot naming varies by port (MAP01–09 vs LEVEL01–09); content is what counts.
  - Size: ______ · SHA-256: ______________________________________

### Chapter 9: The Plutonia Experiment

- [ ] **`PLUTONIA.WAD`** — Final Doom IWAD #1 in story order
  - Maps: **32** = MAP01–MAP32 (secret MAP31 Cyberden from MAP15, super-secret MAP32 Go 2 It from MAP31)
  - ⚠️ **Trap:** Plutonia and TNT are both 32-map Final Doom IWADs with identical slot names. Filename is the only label — hash both and never trust a folder called "final doom" to say which is which.
  - Size: ______ · SHA-256: ______________________________________

### Chapter 10: TNT: Evilution

- [ ] **`TNT.WAD`** — Final Doom IWAD #2 in story order
  - Maps: **32** = MAP01–MAP32 (secret MAP31 Pharaoh from MAP15, super-secret MAP32 Caribbean from MAP31)
  - ⚠️ **Traps:** same as Plutonia. Known TNT quirks are authored, not corruption: MAP05 is spelled "Hanger" [sic]; MAP31 Pharaoh shipped with a missing yellow key in some versions (fixed in later releases) — version/hash tells us which.
  - Size: ______ · SHA-256: ______________________________________

### Chapter 11: Legacy of Rust (ID24 — a file *set*, not one WAD)

From the *Doom + Doom II* (KEX) release. All of these together are the chapter:

- [ ] **`ID1.WAD`** — the maps: **16** = MAP01–MAP16 (Vulcan Abyss MAP01–07 + secret MAP15 Ash Mill; Counterfeit Eden MAP08–14 + secret MAP16 Panopticon). In-game labels E1M1–E1M8 / E2M1–E2M8. MAP99 test map may exist in data — not campaign, excluded from counts.
- [ ] **`ID1-RES.WAD`** — resources (new monsters/weapons data)
- [ ] **`ID1-WEAP.WAD`** — weapon resources
- [ ] **`ID24RES.WAD`** — ID24 standard resources
- [ ] **`ID1-MUS.WAD`** — music (present in newer KEX builds)
- [ ] **`ID1-TEX.WAD`** — textures (present in newer KEX builds)
- [ ] **`IDDM1.WAD`** — deathmatch pack (not campaign; record anyway, proves set completeness)
  - ⚠️ **Traps:** this is the chapter most likely to be *partially* present — `ID1.WAD` alone is not the whole chapter. KEX/Bethesda.net downloads may hide files under random-ID filenames in `bnetwads/` subfolders with `index.json` — the index names the real WAD. Record actual filenames found.
  - Sizes + SHA-256 per file: ______________________________________

### Campaign subtotal check

- [ ] Chapters 1–11 all ticked → **175 campaign maps** accounted for
- [ ] File count sanity: 1 (DOOM) + 1 (SIGIL) + 1 (SIGIL II) + 1 (DOOM2) + 1 (NERVE) + 1 (PLUTONIA) + 1 (TNT) + Legacy set (5–7 files)

---

## 3. Master Levels — 21 levels, 20 files (secret branches)

Original DOS release = **20 separate PWADs** (load on DOOM2.WAD). `TEETH.WAD` holds 2 levels, hence 21 levels / 20 files. Modern re-releases instead ship one combined **`MASTERLEVELS.WAD`** — either form is complete; record which form Glenn has. **Do not count both forms as 42 levels.**

- [ ] Form found: ☐ 20 individual WADs   ☐ combined `MASTERLEVELS.WAD`   ☐ both (dedupe!)

Individual files, in UltraDooM branch order (host map = where the secret entrance hides):

| # | File | Level | Author | Host (branch entrance) |
|---|---|---|---|---|
| 1 | [ ] `ATTACK.WAD` | Attack | Tim Willits | Doom II MAP02 Underhalls |
| 2 | [ ] `COMBINE.WAD` | The Combine | Christen Klie | Doom II MAP04 The Focus |
| 3 | [ ] `CATWALK.WAD` | The Catwalk | Christen Klie | Doom II MAP06 The Crusher |
| 4 | [ ] `FISTULA.WAD` | The Fistula | Christen Klie | Doom II MAP08 Tricks and Traps |
| 5 | [ ] `SUBTERRA.WAD` | Subterra | Christen Klie | Doom II MAP09 The Pit |
| 6 | [ ] `SUBSPACE.WAD` | Subspace | Christen Klie | Doom II MAP11 Circle of Death |
| 7 | [ ] `CANYON.WAD` | Canyon | Tim Willits | Doom II MAP13 Downtown |
| 8 | [ ] `GARRISON.WAD` | The Garrison | Christen Klie | Doom II MAP14 The Inmost Dens |
| 9 | [ ] `PARADOX.WAD` | Paradox | Tom Mustaine | Doom II MAP17 Tenements |
| 10 | [ ] `VIRGIL.WAD` | Virgil's Lead (Canto 3) | John Anderson (Dr. Sleep) | Doom II MAP21 Nirvana |
| 11 | [ ] `MINOS.WAD` | Minos' Judgement (Canto 4) | Dr. Sleep | Doom II MAP22 The Catacombs |
| 12 | [ ] `NESSUS.WAD` | Nessus (Canto 5) | Dr. Sleep | Doom II MAP25 Bloodfalls |
| 13 | [ ] `GERYON.WAD` | Geryon (Canto 6) | Dr. Sleep | Doom II MAP26 The Abandoned Mines |
| 14 | [ ] `VESPERAS.WAD` | Vesperas (Canto 7) | Dr. Sleep | Doom II MAP27 Monster Condo |
| 15 | [ ] `BLOODSEA.WAD` | Bloodsea Keep | Sverre Kvernmo (Cranium) | Doom II MAP29 The Living End |
| 16 | [ ] `MEPHISTO.WAD` | Mephisto's Maosoleum | Sverre Kvernmo | Doom II MAP28 The Spirit World |
| 17 | [ ] `TEETH.WAD` | The Express Elevator to Hell (MAP31) **+ Bad Dream (MAP32, nested secret)** | Sverre Kvernmo | NRFTL Level 4 Hell Mountain; Bad Dream hides inside Express Elevator |
| 18 | [ ] `BLACKTWR.WAD` | Black Tower | Sverre Kvernmo | Plutonia MAP29 The Odyssey of Noises |
| 19 | [ ] `MANOR.WAD` | Titan Manor | Jim Flynn | TNT MAP20 Central Processing |
| 20 | [ ] `TTRAP.WAD` | Trapped on Titan | Jim Flynn | TNT MAP27 Mount Pain |

Count check: 20 files, TEETH counts twice → **21 levels**. Note slots inside individual files are mostly MAP01 (a few MAP03–09, TEETH MAP31/32, BLACKTWR MAP25) — slot ≠ identity; filename is identity.

⚠️ **Traps:** Maximum Doom (1830 amateur PWADs on the original CD) is **not** Master Levels — if the folder has ~1800 WADs, that's Maximum Doom, ignore for campaign. PSX Final Doom includes only 13 Master Levels — a console-extracted set is incomplete. Rejected levels (Cabal series, Klie's Device One etc.) are not canon.

Sizes + SHA-256 (or combined file): ______________________________________

---

## 4. Optional: Freedoom (test IWADs — engine proof, not campaign)

- [ ] **`freedoom1.wad`** — Freedoom Phase 1 (E1–E4-shaped, free assets; D5 demo corpus source)
- [ ] **`freedoom2.wad`** — Freedoom Phase 2 (MAP01–32-shaped)
  - Record version (project verification used **0.13.0**): ______ · SHA-256: ____________
  - These prove the engine without commercial data. They never substitute for chapters above.

Also commonly in the folder, **not** campaign content — note and move on: `EXTRAS.WAD` (port extras), `SIGIL_SHREDS.WAD` (music), `IDDM1.WAD` (DM), Maximum Doom pile, community PWADs/megawads, `DOOM64` anything (wishlist sibling).

---

## 5. Hashes to record (the bake manifest seed)

For **every** file ticked above: filename (exact case as found), byte size, SHA-256, source (Steam/GOG/CD/Bethesda.net/Romero site), version if known. This becomes the fail-closed bake manifest: personal build refuses to bake if a hash doesn't match the recorded set.

PowerShell (laptop, from the Doom folder):

```powershell
Get-ChildItem -Recurse -Filter *.wad | ForEach-Object {
  $h = Get-FileHash $_.FullName -Algorithm SHA256
  "{0}`t{1}`t{2}" -f $_.Name, $_.Length, $h.Hash.ToLower()
} | Sort-Object | Out-File -Encoding utf8 wad-inventory.txt
```

WSL / Linux equivalent:

```bash
find . -iname '*.wad' -exec sha256sum {} + | sort -k2 > wad-inventory.txt
find . -iname '*.wad' -printf '%f\t%s\n' | sort >> wad-inventory.txt
```

Send `wad-inventory.txt` (hashes only — safe) back to Phoenix; WADs themselves go to the private Drive vault when Glenn says so, never git.

---

## 6. Missing / duplicate / version traps — quick diagnosis

| Symptom in folder | Likely truth |
|---|---|
| Only `DOOM1.WAD` | Shareware. E2–E4 missing. Need Ultimate `DOOM.WAD`. |
| `DOOM.WAD` but no E4 | Registered (1993) version, pre-Ultimate. E4 missing. |
| Two `DOOM2.WAD` different sizes | One is probably BFG censored edition. Hash both, label both, bake from uncensored v1.9. |
| `PLUTONIA.WAD` / `TNT.WAD` unsure which | Hash + size decide; slots identical. Never rename by guess. |
| SIGIL present, SIGIL II absent | Common — SIGIL II (2023) postdates most bundles; added to *Doom + Doom II* menu Apr 2025. |
| `SIGILII.WAD` vs `SIGIL2.WAD` | Same chapter, KEX vs Romero naming. One copy is enough; record name+hash. |
| `ID1.WAD` only, no `ID1-RES` etc. | Legacy of Rust incomplete — resource set missing. Re-pull from KEX install folder. |
| Random-hex `.wad` filenames | Bethesda.net downloads (`bnetwads/`). Read each `index.json` for the real name before judging missing. |
| `MASTERLEVELS.WAD` + 20 small WADs | Both forms present. Complete either way — dedupe, don't double-count to 42. |
| ~1800 extra WADs | Maximum Doom shovelware bonus. Not campaign. Archive separately. |
| `NERVE.WAD` missing but BFG folder exists | NRFTL is inside the BFG/Unity/KEX install, may need extraction; check subfolders before declaring missing. |
| Any `.wad` with size 0 or tiny | Stub/corrupt download. Re-pull; hash will never match manifest. |

**Duplicate rule:** same filename + same hash = one file, keep one in vault. Same filename + different hash = different versions — keep both, label by source/version, Glenn picks bake source. Different filename + same hash = renamed copy — keep canonical name.

---

## 7. Sign-off

- [ ] Timeline order understood: E1→E2→E3→E4→SIGIL→SIGIL II→Doom II→NRFTL→**Plutonia→TNT**→Legacy of Rust; Master ×21 hidden branches
- [ ] 175 campaign maps accounted for (36+9+9+32+9+32+32+16)
- [ ] 21 Master levels accounted for (20 files or combined)
- [ ] **196 total** — nothing missing, nothing double-counted
- [ ] `wad-inventory.txt` (names/sizes/SHA-256) generated and sent to Phoenix
- [ ] Missing items list (if any): ______________________________________

*Sources: encyclopedia ch.01 (timeline/maps, DoomWiki-cited); Master Levels file list and Doom + Doom II included-files list verified via DoomWiki 16 Dec 2026. Filenames are documentation facts; no WAD data in this file.*
