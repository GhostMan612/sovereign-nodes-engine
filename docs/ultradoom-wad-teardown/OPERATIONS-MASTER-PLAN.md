# UltraDooM Operations Master Plan — WAD teardown consolidation

Date: 2026-12-16. Status: design consolidation, **local only, not pushed to git**
(PR #13 race avoidance). Builds on hybrid design + timeline/death-drop v2 +
locked Master placement (14 Dec) + this teardown's census/grammar/seam/audio
lanes. Labels: **[verified]** measured/read on VM · **[assumed]** design
estimate · **[pending-inventory]** waits Glenn's laptop census/hashes.

Locked frame (not re-decided here): personal private build for Glenn+brother,
baked-in campaign/music, no BYO/import/SAF; official WAD/music never in
git/public APK; Route B clean-room, aggregate numbers only; campaign order
E1→E2→E3→E4→SIGIL→SIGIL II→Doom II→No Rest→Plutonia→TNT→Legacy of Rust,
175 + 21 Master = 196; Director **kept** in engine-core; death restarts the
Operation + corpse-drop, keys never drop; HD/FHD widescreen default outside
Classic/strict. Phoenix pushback stands: **don't redesign id maps — redesign
the connective tissue** (seams, operations, director waves, arsenal economy).

## 1. Arithmetic, honestly

196 maps / 30 Operations = **6.53 maps per Operation average**. A strict
5–7 band covers 150–210, so 30×(5–7) can hold 196 — but story/theme breaks,
secret-map slotting at discovery, boss finales, and the Legacy episode break
push the v2 split to **4–8** (Op 11/19/23 = 8; Op 17/26 = 4). Forcing every
Operation into 5–7 would break finales (Go 2 It, Gotcha!, Second Coming) or
split episodes mid-act. **[assumed]** Recommendation: keep 30 Operations at
4–8, hardest map last; the 8s are long Operations, the 4s are short/brutal.
Alternative on record: 32 natural Operations, or 35–37 with a finale closing
every Operation. Glenn call (§8).

## 2. The 30 Operations (v2 splits, carried forward)

Stitch codes: P physical-first candidate (atlas ≥70 else V) · V virtual by
design · S secret entry/return (always virtual) · B bridge crossing.
⚓ bridge Operation (finale + aftermath, two-act). * secret in-sequence.
Seam verdicts now scored in `seams/SEAM-ATLAS.csv` (25 physical candidates,
154 virtual, 16 pending — all official scores assumed/pending until census).

| Op | Operation | Missions | Finale |
|---|---|---|---|
| 1 | Phobos Incursion | E1M1–3, E1M9*, E1M4–5 (6) | Phobos Lab |
| 2 | Anomaly Crossing ⚓ | E1M6–8, E2M1–4 (7) | Deimos Lab |
| 3 | Tower and the Fall ⚓ | E2M5, E2M9*, E2M6–8, E3M1–2 (7) | Slough of Despair |
| 4 | Inferno | E3M3–6, E3M9*, E3M7–8 (7) | Dis |
| 5 | Thy Flesh: Vengeance | E4M1–2, E4M9*, E4M3–6 (7) | Against Thee Wickedly |
| 6 | Baphomet's Interception ⚓ | E4M7–8, E5M1–4 (6) | Paths of Wretchedness |
| 7 | Perdition to Cursed Earth ⚓ | E5M5–6, E5M9*, E5M7–8, E6M1–2 (7) | Violent Hatred |
| 8 | Abyss of Despair | E6M3, E6M9*, E6M4–8 (7) | Abyss of Despair |
| 9 | Earthfall: The Starport | D2 01–07 (7) | Dead Simple |
| 10 | The Occupied City | D2 08–14 (7) | Inmost Dens |
| 11 | Strongholds and Secrets | D2 15, 31*, 32*, 16–20 (8) | Gotcha! |
| 12 | The Descent | D2 21–26 (6) | Abandoned Mines |
| 13 | Icon of Sin / Aftermath ⚓ | D2 27–30, NR 01–02 (6) | Pain Labs |
| 14 | No Rest for the Living | NR 03–04, 09*, 05–08 (7) | Tomb of Malevolence |
| 15 | Plutonia: Gate Outpost | PL 01–07 (7) | Caughtyard |
| 16 | The Hunted | PL 08–13 (6) | The Crypt |
| 17 | Cyberden | PL 14–15, 31*, 32* (4) | Go 2 It |
| 18 | The Final Frontier | PL 16–22 (7) | Impossible Mission |
| 19 | Gateway of Hell | PL 23–30 (8) | Gateway of Hell |
| 20 | TNT: Io Station | TN 01–06 (6) | Open Season |
| 21 | Redemption | TN 07–12 (6) | Crater |
| 22 | Dead Zone | TN 13–15, 31*, 32* (5) | Caribbean |
| 23 | Lunar Mining Project | TN 16–23 (8) | Lunar Mining Project |
| 24 | Last Call | TN 24–30 (7) | Last Call |
| 25 | The Vulcan Abyss | LR 01–02, 15*, 03–04 (5) | Descending Inferno |
| 26 | Second Coming | LR 05–08 (4) | Second Coming |
| 27 | The Brink | LR 09–10, 16*, 11–14 (7) | Brink |
| 28 | Master Trials I: Titan | Attack·Combine·Catwalk·Fistula·Garrison·Trapped on Titan·Titan Manor (7) | Titan Manor |
| 29 | Master Trials II: Circles | Geryon·Minos·Nessus·Vesperas·Virgil·Mephisto·Black Tower (7) | Black Tower |
| 30 | Master Trials III: Bad Dream | Canyon·Paradox·Subspace·Subterra·Bloodsea·Express Elevator·Bad Dream (7) | Bad Dream |

Totals 54+41+32+32+16=175, +21=196, every map once **[verified arithmetic]**.
Story/theme breaks: bridges at Ops 2/3/6/7/13 (finale + aftermath walked
into, story card in airlock, no menu); Legacy episode break respected
(Op 26/27); Plutonia→TNT story order per Glenn lock.

## 3. Arsenal economy

- **Inside an Operation:** full carryover mission to mission. **[locked
  direction]**
- **Between Operations:** transition toll — weapons carry, heavy ammo scales
  to ~⅓ (implemented M4 band 25–40%), health/armor reset toward 100/0,
  backpack stays. **[verified implemented; exact % assumed]**
- Bridge Operations are pistol-start points at the act seam. **[assumed]**
- BFG cores (cap BFG shots per Operation, refill at finales) remain a
  proposal defending against BFG-parade economy failure — Glenn call.
- Economy calibration waits official census: Freedoom proxy **[verified]**
  hard HP per placed health point 33.8 (Phase 1) vs 38.3 (Phase 2);
  official ratios **[pending-inventory]** — toll % and director budget
  retune from `census/OFFICIAL-196-SKELETON.csv` once filled.

## 4. Death, corpse-drop, lives

- Death restarts the Operation from its entry snapshot. **[Glenn direction]**
- Corpse-drop: dropped arsenal recoverable inside the reset Operation on a
  timer (proposal 180/300/420s by mode + traversal factor, HUD-visible, kill
  extension capped); **keys never drop** (hard anti-softlock); one corpse
  ever, second death overwrites; respawn-issue never drops; permadeath no
  corpse. Timer/lives counts **[assumed proposals]**, Glenn calls.
- Master-branch death scope (restart branch vs host Operation) — Glenn call.
- Modes: Classic (pistol-start, Retro, director off) / Arcade-vs-Continuous
  naming unresolved / Power Fantasy (full carry, no toll); permadeath
  Ironman orthogonal. Director-in-Power-Fantasy sources conflict — flagged,
  not resolved (grammar §4).

## 5. Director waves (kept, engine-core)

Natural waves at authored anchors where monsters would spawn — never LOS,
never <192u, never in seam chambers or on key tiles (grammar DW-01…12).
Harder monsters later per Operation and per band; era pools (E1–SIGIL Doom I
roster, Doom II+ full roster, **Hell Escalates ON in Plutonia/TNT** —
Ghoul/Banshee/Shocktrooper leak in, off in Classic); budget sub-linear in
Player Power Score; alive/hitscan/role caps (unification proposed `min()`
of v1/v2 numbers); counter-composition never immunity; named-elite Operation
finales; MegaWar quotas (every monster spread, share caps/floors). All tuning
numbers **[assumed]** until census + playtest telemetry.

## 6. Master Levels peppering vs locked scatter

Locked scatter (14 Dec) is the base; seam atlas reconciled it with **zero
deviations** **[verified]**. Four seam types overlaid:
secret-exit 7 · built-on wing 9 · dual-door 4 · nested secret-in-Master 1
(Bad Dream inside Express Elevator, original TEETH structure).
Ops 28–30 Trials are the anthology/chapter-select second door for the same
21 maps; Campaign keeps hidden branches at locked hosts (Doom II → NRFTL →
Plutonia → TNT hosts, none in Legacy). Proposed nested alternate entrances
(Paradox←Subspace, Mephisto←Bloodsea, Trapped←Titan Manor) and dual-door
keep/fold are **deviations/additions = Glenn calls**, not silently adopted.
Discovery: whisper→sigil→scar, skip-never-punishes, undiscovered tracking
in chapter select, 21/21 trophy.

## 7. Work orders (sequenced, acceptance criteria)

1. **TD-01 Glenn laptop census.** Run `census/census.py` per
   `census/README.md` against official WADs + hash inventory; send back
   CSV/JSON + `wad-inventory.txt` only. Accept: map counts
   36/9/9/32/9/32/32/16/21, skeleton 4,704 pending cells filled, UDMF flag
   checked on ID1.WAD (parser leg if flagged).
2. **TD-02 Seam atlas rescore.** Regenerate `seams/SEAM-ATLAS.csv` from real
   exit/start stats; hard-fail gates evaluated (coords ±20000, seg/index,
   tags, heights, BSP/REJECT). Accept: 0 rows evidence=assumed without
   named reason; threshold 70 confirmed or moved with sensitivity table.
3. **TD-03 Virtual seam prototype** (parallel lane owns it): E1M1→E1M2 seam
   chamber, stream during ride, checkpoint/save/director speak mission
   boundary. Accept: replay hash stable, no playsim change in VANILLA_STRICT.
4. **TD-04 Physical stitch measured lesson:** one atlas-physical boundary
   merged on laptop bake path only; measure seg/BLOCKMAP/REJECT cost.
   Accept: numbers in atlas, no official geometry in git.
5. **TD-05 Operations data:** 30-Operation table as registry data, bridges,
   Master dual-door, chapter select/trophy/named-elite hooks. Accept:
   campaign walk 30 ops deterministic, branch enter/return intact.
6. **TD-06 Director wave anchors:** per-Operation anchor sets + era pools +
   caps from grammar DW rules; telemetry (recovery rate target 60–80%,
   BFG-share signature). Accept: pistol-start ≈ zero budget proof, replay
   identical.
7. **TD-07 Death/corpse-drop:** Operation restart snapshot, corpse timer HUD,
   keys-never-drop validator. Accept: softlock test suite green, impossible
   retrieval = blocker bug class.
8. **TD-08 Audio bake manifest:** fill `audio/AUDIO-INVENTORY.md` manifest
   fields from Glenn inventory (Hodges set, lump hashes, LUFS/true-peak,
   −1.5 dBTP at final bus). Accept: manifest validates fail-closed, no
   audio payloads in git.
9. **TD-09 Economy retune:** toll %, BFG cores if adopted, supply ratios from
   TD-01 census. Accept: per-Operation economy table vs census HP curve.
10. **TD-10 Docs push:** this teardown folder to PR #13 (or successor) once
    Glenn says go — docs/scripts/CSVs only, exclusions verified.

Dependencies: TD-01 → TD-02/08/09; TD-03 independent; TD-05 after TD-02
verdicts; TD-06/07 after TD-05 data shape.

## 8. Glenn calls queued (explicit)

1. 30 Operations at 4–8 vs strict 5–7 (32 ops) vs 35–37 finales-everywhere.
2. Master dual-door (hidden branches + Trials) keep/fold/finale-variant-only;
   nested alternate entrances ×3 vs Bad Dream unique.
3. Seam threshold hold 70/100 until census+prototype vs change now; tram vs
   intermission at chapter joins; Master returns as own 21 atlas rows.
4. Corpse timer values, lives/Continue tokens, Master-branch death scope.
5. BFG cores adopt/reject; toll exact %.
6. Arcade vs Continuous naming; director in Power Fantasy on/off.
7. Hodges source set + default deck per mode; mashup vs crossfade default.
8. First original chapter theme; mission-length/secret-density feel targets.
9. SIGIL II/Legacy seam scores: fill as assumed now or wait for census.
10. License (still open, MPL-2.0 recommended) + CI route — unchanged blockers
    for merge, not for this plan.

## 9. Evidence state

Verified on VM: Freedoom census (68 maps) + audio lump census (432 lumps),
196-map skeleton structure, seam arithmetic, locked-placement reconciliation.
Assumed: every official seam score, all tuning numbers, economy ratios.
Pending-inventory: every official per-map stat (4,704 cells), official audio
catalog beyond 6 documented names, Hodges set. Nothing official was invented;
official WADs are not on the VM **[verified bounded search]**.
