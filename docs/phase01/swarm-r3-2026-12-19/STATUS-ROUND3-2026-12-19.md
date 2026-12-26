# UltraDooM / Sovereign Nodes Engine — Status (Round 3 consolidation)

Date: 2026-12-19 (CST). Supersedes Round-2 lane12 status
(`STATUS-ROUND2-2026-12-18.md`, base `31b1fb9`, suite 263 — now stale).
Suggested repo home: `docs/phase01/swarm-r3-2026-12-19/`. No repo edit
made by this lane; integrator places it. Clean-room: no Doom source
consulted, no WAD/music/pack payload in any deliverable, no BYO/import.

Labels: **VERIFIED** = read/run directly this lane · **ASSUMED** =
parent/memory/lane-report supplied, not re-run here · **UNTESTED** =
not claimed.

## 1. Headline state

| Item | State | Label / evidence |
|---|---|---|
| PR | **#11 draft, unmerged**, head **`db570da`** (all-swarms R2 integration, 65 files) | ASSUMED — parent-supplied + memory (18 Dec eve); no clone on VM to re-verify, verify live |
| CI | **None** — merge blocked under standing green-CI rule; no-CI exception not granted for #11 | ASSUMED — memory |
| JVM suite | **342/342** at `db570da` (263 at `31b1fb9` + R2 lanes) | ASSUMED — parent-supplied; this docs lane re-ran nothing |
| E1M1 anchor | tic 1244, HP 100, kills 5/17, hash `5eefbb22…`, replay match | ASSUMED — unchanged through R1/R2 per integration records |
| D5 FULL | **10823 parked** (824/253/2730/626/989/4409/482/510); R41–46 lever family exhausted, 0 strict survivors | ASSUMED — memory; resumes only on Glenn's word or new corpus |
| Corpus | **0/8 — demo-sync NOT claimed.** MAP22 overturned in R2: not malformed, footer-bearing, blocked on `map22fix.wad` dependency; 7 demos unblocked pending oracle port | VERIFIED (lane05 R2 report read) for MAP22 rule; oracle execution UNTESTED |
| Music | Deck A/DeckRouter wired R2: OGG via Android MediaPlayer first, sovereign Vorbis later (Glenn default); bake `--music-dir`, role `music`, no-catalog = legacy byte-identical | VERIFIED (lane01 report); Android/device UNTESTED; boss/seam/vista signals not host-fed |
| Director | Zones+elites wired in Simulator R2, brutal-but-fair, profile-gated, SNSV **v14**, strict/Classic/Power Fantasy inert hash-identical | VERIFIED (lane02 report, 87/87 isolated); feel tuning + 32-elite curation owed |
| ArenaPad | Gate/registry 3110–3112/waves/exit/save codec landed R2; **host wiring still owed** (step-on, transit, checkpoint, bake `bakeGate` hook); Dwango5 fail-closed until txt captured+hashed bake-side | VERIFIED (lane03 report); automap/host UNTESTED |
| Master levels | Glenn default "documented placement" applied R2: branches canonical, Trials subordinate listing, branch-restart, NR return Level 5, nested alternates rejected, undiscovered sealed; `--strict` PASS, `--strict-bake` FAIL on Mephisto bake proof by design | VERIFIED (lane04 report, 17/17) |
| StitchMask | E1M4+E1M5 masking implemented R2 (25/25 isolated); **not wired into `Automap.draw`/Simulator**, no real stitched lump baked | VERIFIED (lane06 report); device readability UNTESTED |
| Save/seam | Seam codec v2 + SNSV seam blob + atomic two-phase load + atomic slot writes wired R2 (273/273 in-lane) | VERIFIED (lane10 report); real-WAD ride/device UNTESTED |
| Eyes | Stuck false-positive fixed R2; MISSING_UPPER: E1M2:134 unreachable false positive, E1M4:693 real authored-data omission (black strip, faithful — do not invent texture) | VERIFIED (lane08 report) |
| Assets | SVUL in-engine JDK leg proven R2 (static decoration, frame A, rot 0) | VERIFIED (lane09 report); Gradle/Android/frame-B/rotations UNTESTED |
| Android pkg | Device package refreshed R2: Phase A BLU smooth → Phase B Op1, sign script, guards | VERIFIED (lane07 report, `bash -n` only); compile/APK/device UNTESTED |
| Harness | v0.3 live-emission writer built R2 (18/18), candidate — **not yet run in a real swarm**; R3 is its trial if coordinator adopts | VERIFIED (lane11 R2 report); real-run UNTESTED |
| Android compile/APK/device | **UNTESTED — no SDK on VM, not claimed.** Laptop Freedoom bake → `assemblePersonalDebug` → BLU B160V + Moto G acceptance, then official-WAD bake | UNTESTED |
| Payload hygiene | Personal baked pack only, straight to menu, **no BYO/import/SAF** (Glenn, 15 Dec); no WAD/music/pack in git | ASSUMED — integrator greps diff per checklist |

Milestones M0–M12 built on PR #11. Master plan draft PR #13 head
`004e868b` (ASSUMED, memory — verify live). UD01 "Cold Open" built,
Glenn playtest owed. App loaded on BLU B160V pre-`18e2f4e` — that is
**not** device proof for `db570da`.

**Prep gap (VERIFIED):** `~/workspace/swarm-r3/prep/ROUND3-IMPLEMENTATION-BLUEPRINT.md`
is 0 bytes at lane start. This status is built from R2 lane reports +
memory, not from a blueprint. Integrator: do not cite a blueprint that
does not exist; if one lands later, diff it against §3.

## 2. Locked decisions (do not re-litigate)

Route B clean-room (never read/copy linuxdoom/Chocolate/Mocha/Managed
Doom/GZDoom source) · full classic line Doom I→Final Doom, Freedoom
P1+P2 test IWADs, Doom 64 separate wishlist, Doom 3 out · UltraDooM =
campaign, MegaDooM = WAD-loader, engine = Sovereign Nodes Engine ·
BYO knocked OUT, personal baked build straight to menu · Director kept
in engine-core, brutal-but-fair profile-gated · OGG MediaPlayer first,
sovereign decoder later · Master documented-placement (branches
canonical) · D5 strict corpus before v1.0, parked at 10823 · campaign
order E1→E2→E3→E4→SIGIL→SIGIL II→Doom II→NRFTL→Plutonia→TNT→Legacy
of Rust · QA D15 one JSON per run, status pass|fail|flaky|quarantined ·
merge only CI-green+clean (no CI ⇒ no merge without Glenn's named
no-CI exception).

## 3. Gaps / honest limits (round-3 view)

1. **Device leg is the binding constraint.** Nothing Android is proven
   at `db570da`: compile, APK, BLU smooth/RETRO governor, Op1 pack
   load, MediaPlayer loop/focus, SNSV v14 save/kill/load, seam ride.
   Laptop sequence exists (lane07 R2); first compile errors are data,
   record verbatim.
2. **Corpus 0/8 / no oracle.** No reference port installed/executed;
   MAP22 blocked on `map22fix.wad` (acquire, or Glenn rules it excluded
   and claim scope says 7/7 — never silently shrink denominator).
   T0 synthetic micro-demos designed, not built. Demo-sync unclaimed
   until oracle-gated > 0.
3. **Host-wiring owed:** ArenaPad (host transit + bake gate + overlay
   data + txt hash), StitchMask (`Automap.draw`/Simulator hooks + SNSV
   MaskState + ML_DONTDRAW Classic gate deliberate, not inherited),
   Music boss/seam/vista host signals + ID24 direction-aware lumps.
4. **Save compat:** SNSV v14 landed via Director; v1..v11 fixture
   decode still untested (v12 fixture exists). compatLevel+settings /
   VANILLA_STRICT strip scope not separately ruled — see queue.
5. **Content/design owed:** 32 named elites curation, Director feel
   tuning, trial-door flavour ×3 + health floor, Dwango5 wave count at
   Op9 arrival, SVUL frame B/rotations/palette bake decision, Mephisto
   bake proof (0 exit lines — never invent exit).
6. **Harness v0.3** unproven in a real swarm; reducer fixes (per-round
   gate order etc.) proposed, not applied — gate order matters before
   a second round folds into one log.
7. **Glenn playtest owed:** UD01 pistol-start skill 4 (secret, hub,
   ambush, finale, director heavy arrival).
8. License undecided (MPL-2.0 recommended, not applied), CI none,
   release signing undecided, splash © holder unconfirmed.

## 4. Round-3 integration checklist (for the integrator)

- [ ] Record base SHA actually integrated onto (expect `db570da` or later).
- [ ] Full JVM suite green; report count delta vs 342, name any test edits.
- [ ] Anchor `5eefbb22…` tic1244/HP100/kills5/17 replay match, or flag move.
- [ ] D5 FULL still 10823 / corpus still 0/8 unless a lane proves
      otherwise; `demo_sync_claimed:false` unless oracle-gated.
- [ ] Android/device fields stay `"untested"` until laptop/BLU/Moto
      evidence exists — never pass by inference from JVM green.
- [ ] Eyes captures read (count + what was seen), stuck events named.
- [ ] No payload/BYO: grep diff for `.wad/.ogg/.mp3/.pk3`, SAF/import UX.
- [ ] QA JSON filed from `qa-template-round3.json` (this lane) to
      `docs/qa/runs/<date>_<sha>.json`; delete `_template`/`_notes`.
- [ ] Decision queue updated: rulings applied, new calls appended,
      none silently dropped.
- [ ] Rollback = revert the round-3 integration commit (one commit).
- [ ] **Hard-stop rule:** if any exec trips an execution-risk flag,
      stop that action cleanly — no retry, no route-around — and
      report exactly what tripped; resume only on Glenn's fresh
      go-ahead naming that step.


## 5. Integrator outcome (2026-12-19, verified this integration)

- Base `db570da` verified clean; lanes 01-09 + 11 applied to PR #11
  branch, lane10 harness v0.4 copied to canonical
  `~/workspace/swarm-harness` (manifest sha256 OK, 32/32).
- Lane08: `tools/corpus-oracle/` already present at base, so the
  **delta-vs-r2** patch was applied (not the full patch). Python
  26/26; manifest gated=0/8, plan errors=0. Demo-sync NOT claimed.
- Lane05: patch hunk counts corrupt (`git apply` corrupt at line 73)
  and lane tests were flag-stopped/unrun in-lane; integrator
  hand-applied the exact additions, copied its 7 tests, and they pass
  in the full suite. GothicDM stays TBD/gate-denied.
- Conflicts resolved: ArenaPad lane01+05 (`knownPads` now derives
  from lane05 `ALL_ARENA_PADS` catalogue; `declaredPads` still empty);
  StitchMask lane02+04 (shared `forCluster` factory, wrappers
  `forE1M4E1M5`/`forE1M6E1M7`, +1 integrator test); EngineHost
  lane01+03 merged clean (ArenaPad install last + `deckOnTic(sim)`);
  lane09 MegaDooM core contract only, EngineHost catalog screen and
  multi-pack bake still owed.
- Suite **422/422** (408 core+vanilla+ext + 14 tools-wad, 0 skipped;
  base 342 + 80 new). Main compile 53 sources rc0 (Android
  EngineHost excluded, no SDK — UNTESTED).
- Anchor verified: Freedoom E1M1 walk tic1244 HP100 kills5/17 hash
  `5eefbb22e32b6a45faf138e8ea0a5f2311e8ac2e7e1290fd719e350d15ea57a8`,
  replay match=true. Eyes 10 captures read, sky checker fixed,
  2 stuck events are script shoot pauses.
- `arenapad-gate`: no pads rc0; dwango5-map01 rc1 txt unhashed;
  gothicdm-arena rc1 arena map TBD. Fail-closed as designed.
- Payload scan: no binary/WAD/OGG/MP3/PK3/PNG/SNTC in diff, no
  BYO/SAF/import surface added. Pre-existing public-flavor import
  path (lane09 finding 3) untouched — Glenn call.
- QA filed: `docs/qa/runs/2026-12-19_swarm-r3.json`.
  Rollback = revert the swarm-r3 integration commit.
