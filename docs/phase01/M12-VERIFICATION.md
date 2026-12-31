# M12 Verification — v1.0 Gate Assessment, Lane A (VM)

**Date:** 14 Dec 2026 · **Base:** PR #11 head `36384aa` (M0–M11) ·
**Plan:** workspace `m12-v1-gate-plan-2026-12-14.md` ·
**Verdict: PASS WITH CARRIED PARTIALS (Lane A only).** Lane B
(Glenn's calls) and Lane C (laptop/device) are not decided or claimed
here. v1.0 tag requires A verdict + B decisions + C acceptance, or
Glenn explicitly waiving a lane.

Environment: VM, Temurin JDK 21.0.13.1+2, Kotlin 2.2.10, manual
kotlinc (seeded embeddable; Gradle daemon IPC broken in sandbox) +
JUnit Platform Console. Freedoom 0.13.0 re-downloaded workspace-only
(freedoom1.wad sha256 `7323bcc1…`, freedoom2.wad `a8772e08…`), never
committed. No commercial WAD data used or present.

## 1. Campaign smoke, per chapter — PASS (geometry caveat labeled)

Harness: per chapter slot, load map, spawn, 350 scripted tics
(forward/turn/fire/use/strafe cycle), Continuous + SOVEREIGN_EXTENDED
+ ID24 compat, run twice, state hashes must match. E1–E4 use Freedoom
Phase 1 episode starts; Doom II uses Freedoom Phase 2 MAP01.
SIGIL I/II, NRFTL, Plutonia, TNT, Legacy have **no lawful data on
this VM**: Freedoom maps stand in as geometry with the real
chapterIndex/settings/director gating. That verifies chapter logic,
**not** commercial content — content smoke for those chapters is
UNTESTED until Glenn's personal-flavor WADs run on his machine.

| Chapter | Geometry | Map | Hash (12) | Deterministic | Verdict |
|---|---|---|---|---|---|
| E1 | freedoom1 | E1M1 | 428e9a9e50e1 | yes | PASS |
| E2 | freedoom1 | E2M1 | fa417e4316c4 | yes | PASS |
| E3 | freedoom1 | E3M1 | 5bd98ff06e02 | yes | PASS |
| E4 | freedoom1 | E4M1 | 06a50c89a4d7 | yes | PASS |
| SIGIL | stand-in | E1M1 | 428e9a9e50e1 | yes | PASS (logic) |
| SIGIL II | stand-in | E2M1 | fa417e4316c4 | yes | PASS (logic) |
| Doom II | freedoom2 | MAP01 | 27a5a9700ae5 | yes | PASS |
| NRFTL | stand-in | MAP02 | 51dde030f179 | yes | PASS (logic) |
| Plutonia | stand-in | MAP03 | cda20e626338 | yes | PASS (logic) |
| TNT | stand-in | MAP04 | d01d25a94e4c | yes | PASS (logic) |
| Legacy | stand-in | MAP05 | b9018323a4f5 | yes | PASS (logic) |

Note (verified): SIGIL/SIGIL II hashes equal E1/E2 — chapterIndex
alone does not perturb the sim absent director triggers in 350 tics.

**Branch overlay — PASS.** 21 branches, chapter-select shows all 21
UNDISCOVERED initially, bands DOOM2=16 / NRFTL=2 / PLUTONIA=1 /
TNT=2, nested = Bad Dream. Enter→return round-trips verified one
host per band: Attack (DOOM2 MAP02→MAP03), Express Elevator + nested
Bad Dream (NRFTL LEVEL4→next map, both completed), Black Tower
(PLUTONIA MAP29→MAP30), Titan Manor (TNT MAP20→MAP21).
**Full campaign walk — PASS:** normal-exit advance E1M1→Legacy finale,
162 steps, 10 chapter boundaries, ends RUST/MAP16, CampaignComplete.

**Carryover — PASS** (campaign tool, below): shotgun + health 79 +
bullets 86 carry E1M1→E1M2 in Continuous.

## 2. Regression wall — PASS

- **Full suite: 155/155** (core 109, vanilla 33, ext 8, tools 5),
  0 failed, re-run at gate head.
- **E1M1 completion hash unchanged:** levelComplete, health 79,
  kills 5/17, hash
  `c74e56cdd2ff69b86691e884ed2cfe02a366e7d40ce320ceb47f11aee1b2883a`,
  replay match. Intermission `a9828c0d…`, E1M2 status `56c85ea4…`,
  automap `cedfcb69…` — all identical to M4/M11 records.
- **Save/load round-trip:** `ea36b2c3…` match, CAMPAIGN_OK.
- **Four-level strict-inert:** in-suite proofs green (Mbf21Test
  three-level proof; Id24SimTest strict==lower levels, ID24 differs
  only with ID24 content). VANILLA_STRICT inert at every compat.
- **Audio cosmetic proof:** playsim hash identical audio on/off
  (`c74e56cd…` both), run peak 0.8300 (−1.62 dBFS, ceiling
  −1.5 dBTP), OPL bank.
- **Golden 320×200 unchanged under modern modes:** E1M1 start
  (−416,256,0°) 320×200 `b20e6db6…` = M1; 640×400 `e1162402…`,
  1333×600 `a6b32423…` = M11 records.

## 3. Partials inventory M1–M11 — dispositions

No Lane A fixes attempted (assessment only); each partial is carried
with reason or accepted as documented approximation. None blocks the
Lane A verdict; several block an honest "full vanilla parity" claim
and feed Lane B1 (D5).

| Partial (milestone) | Disposition |
|---|---|
| Movement/combat constants documented approximations, not demo-sync exact (M2/M3) | CARRY to Lane B1/D5 decision |
| Light-diminishing formula approx; sprite prefix subset (M1) | ACCEPT documented approx; v1.1 polish |
| Stairs/donut/crusher/floor-stop simplified (M2); donut + numeric-model texture change approx (M7) | CARRY v1.1 |
| Sound falloff, splash, pain/accuracy probabilities approx (M3) | ACCEPT documented approx |
| Per-monster/per-weapon fixtures representative, not exhaustive; UV scripted E1M1 not achieved (M3) | CARRY v1.1 test depth |
| Cast screen static; attract placeholder (M4) | CARRY v1.1 polish |
| MUS tick rate, positional radii, muffle gain-only, loop=start (M5) | ACCEPT documented approx |
| OPL envelope/KSL/feedback/tremolo fits, not silicon-exact; no sustain pedal; 4-op building block (M6) | ACCEPT documented approx |
| Scroller/friction/wind/pusher scaling approx; accel/wrt static-rate; deep water visual only (M7) | CARRY v1.1 |
| Scroller 1024–1026 assignment approx; RANGEHALF/LONGMELEE/thrust/SeekTracer scaling; FLEEMELEE stored-inert; Rip sound stored; betaLostSoul not in save header (M8) | CARRY v1.1 |
| ID24 transform/tint interpretation; SBARDEF subset; weapon slot/DEH index assumed; ambient conventions; Legacy numbers approx; boss-action no-tag no-op (M9) | CARRY v1.1; correctable as registry data |
| Sovereign behavior tuning unplaytested; record pickup health-shaped (M10) | CARRY playtest (Lane C) |
| Named-elite in-map entity unspawned, name hook + graft only (M10/M11) | CARRY v1.1 feature |
| Menus/trophy overlay-scale from 320×200 (M11) | CARRY post-v1 polish |
| Android uncompiled, no APK; gradlew/R8/16 KB/device acceptance (M4–M11) | LANE C, not Lane A |
| Commercial IWAD/PWAD content smoke (all) | UNTESTED by rule; personal flavor on Glenn's machine |

Closed since labeled: M5 mover/pain/active sounds (M6), M7 five
partials (M8), M4 button-zone touch (M11 gesture pads), M10 genealogy
wiring + trophy surface (M11).

## 4. Clean-room audit — PASS

- Banned-symbol scan (`P_Check|R_Render|G_Ticker|mobj_t|fixed_t|#include`)
  over all module Kotlin: **0 hits**.
- `docs/clean-room/SOURCE-LOG.md` present (117 lines), entries
  through M11, no-GPL-source statements per milestone.
- No `.wad`/`.pk3`/GENMIDI/`.mus` files tracked in repo.
- No handbooks on this branch (Game Engine pack is PR #12);
  ZDoom masterbook absent, per clean-room rule.
- No license file (Lane B2), no `.github/workflows` (Lane B3).

## 5. QA D15

`docs/qa/runs/2026-12-14_36384aa.json`, status pass (Lane A scope).

## 6. Release notes draft

`docs/phase01/RELEASE-NOTES-DRAFT.md` — draft only, not a release.

## Lane B — Glenn's calls (not made here)

1. **D5 demo-sync bar:** strict corpus (likely a constants-tuning
   milestone first) vs documented-approximation for v1.0 with strict
   as v1.1 track. Plan recommendation: documented-approximation v1.0.
2. **Engine license:** none in repo; Glenn chooses.
3. **CI route:** workflow via Glenn browser/laptop, workflow-scope
   token, or explicit no-CI exception. PR #11/#12 stay draft until
   green+clean or exception (standing rule).
4. **Handbook queue #4–#8, #12:** close/update/place calls.

## Lane C — laptop/device (not claimed)

`./gradlew test`, APK flavors, R8, 16 KB zipalign, Moto G 5G 2025 +
BLU View 5 frame budget/gesture/audio acceptance. Checklist:
`docs/phase01/ANDROID-LAPTOP-LEG.md`.

## Risks / rollback

Docs/QA only; no code changed at gate. Rollback = revert this commit;
M11 head `36384aa` is the assessed state.
