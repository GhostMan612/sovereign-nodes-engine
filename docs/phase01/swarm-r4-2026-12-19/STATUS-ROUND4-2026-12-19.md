# UltraDooM / Sovereign Nodes Engine — Status (Round 4, lanes in-flight)

Date: 2026-12-19 (CST). Lane 11 (docs), Round 4. Supersedes the
Round-3 status (`../swarm-r3-2026-12-19/STATUS-ROUND3-2026-12-19.md`,
base `db570da` — its §5 integrator outcome is the record for R3).
Suggested repo home: `docs/phase01/swarm-r4-2026-12-19/`; integrator
places it. Clean-room Route B: no Doom source consulted, no
WAD/music/pack payload in any deliverable, no BYO/import/SAF.

Labels: **VERIFIED** = read/run directly this lane · **ASSUMED** =
parent/R3-record supplied, not re-run here · **UNTESTED** = not
claimed · **IN-FLIGHT** = Round-4 lane work not yet integrated or
known to this lane; no result is claimed for it.

## 1. Headline state at Round-4 base

| Item | State | Label / evidence |
|---|---|---|
| PR | **#11 draft, unmerged**, head **`463fecd`** (swarm-r3 integration, 41 files) | VERIFIED — `git log`/`show --stat` on read-only clone this lane |
| CI | **None** — merge blocked under standing green-CI rule; no-CI exception not granted for #11 | ASSUMED — memory/R3 record; verify live before any merge claim |
| JVM suite | **422/422** at `463fecd` (408 core+vanilla+ext + 14 tools-wad, 0 skipped; base 342 + 80) | ASSUMED — R3 QA JSON + status §5 read this lane; this docs lane re-ran nothing |
| E1M1 anchor | tic 1244, HP 100, kills 5/17, hash `5eefbb22e32b6a45faf138e8ea0a5f2311e8ac2e7e1290fd719e350d15ea57a8`, replay match | ASSUMED — R3 QA JSON read this lane |
| D5 FULL | **10823 parked**; lever family exhausted, 0 strict survivors | ASSUMED — parent-supplied + R3 record; resumes only on Glenn's word or new corpus |
| Corpus | **0/8 — demo-sync NOT claimed.** MAP22 footer-bearing, blocked on `map22fix.wad`; oracle port not executed; corpus-oracle Python 26/26, manifest gated 0/8 | ASSUMED — R3 QA JSON read this lane; oracle execution UNTESTED |
| ArenaPad | Production caller wired R3, fail-closed, `declaredPads` empty; Dwango5 txt unhashed (gate rc1), GothicDM arena map was TBD (gate rc1) | VERIFIED — `ArenaPadProduction.kt` header + R3 status §5 read; host transit/checkpoint UNTESTED |
| GothicDM host | **Glenn default applied R4: host = MAP24** (not MAP22). Still gate-denied until author txt captured + hashed bake-side and pad declared | Decision recorded here; wiring IN-FLIGHT / not claimed |
| StitchMask | Automap wiring E1M4+E1M5 and E1M6+E1M7 (shared `forCluster` factory) landed R3 | ASSUMED — R3 status §5; device readability UNTESTED |
| Music | Boss host feed read-only + sovereign OGG seam landed R3; Deck A/MediaPlayer-first stands | ASSUMED — R3 record; Android/device UNTESTED |
| MegaDooM | Baked-pack catalog core contract landed R3, "LOAD WAD" renamed MEGADOOM; EngineHost catalog screen + multi-pack bake still owed | ASSUMED — R3 status §5 |
| BYO branch | Pre-existing public-flavor BYO/SAF import path still present at `463fecd`, untouched by R3. **Glenn default applied R4: remove the branch** (not flavor-split-and-keep) | ASSUMED — R3 QA `decisions_new`; removal IN-FLIGHT / not claimed done |
| Harness | v0.4 candidate copied to canonical `~/workspace/swarm-harness` R3 (manifest sha256 OK, 32/32) | ASSUMED — R3 status §5; real-swarm run is R4's trial, IN-FLIGHT |
| Android compile/APK/device | **UNTESTED — no SDK on VM, not claimed.** Laptop Freedoom bake → `assemblePersonalDebug` → BLU B160V + Moto G acceptance, then official-WAD bake | UNTESTED |
| Payload hygiene | Personal baked pack only, straight to menu, **no BYO/import/SAF** (Glenn, 15 Dec); no WAD/music/pack in git | ASSUMED — integrator greps diff per checklist |
| Round-4 lanes | **IN-FLIGHT.** Results, suite delta, and lane roster are not known to this lane and are not claimed here; integrator fills §5 | IN-FLIGHT |

Milestones M0–M12 built on PR #11. Master plan draft PR #13
(ASSUMED, memory — verify live). UD01 "Cold Open" built, Glenn
playtest owed. Any earlier on-device load predates `463fecd` and is
**not** device proof for this head.

## 2. Locked decisions (do not re-litigate)

Route B clean-room (never read/copy linuxdoom/Chocolate/Mocha/
Managed Doom/GZDoom source) · full classic line Doom I→Final Doom,
Freedoom P1+P2 test IWADs, Doom 64 separate wishlist, Doom 3 out ·
UltraDooM = campaign, MegaDooM = WAD-loader, engine = Sovereign
Nodes Engine · BYO knocked OUT, personal baked build straight to
menu — and per Glenn's R4 default the dead public-flavor BYO/SAF
branch is **removed**, not kept behind a flavor split · GothicDM
ArenaPad host = **MAP24** (Glenn R4 default; MAP22 is the corpus
demo map, a different thing — do not conflate) · Director kept in
engine-core, brutal-but-fair profile-gated · OGG MediaPlayer first,
sovereign decoder later · Master documented-placement (branches
canonical) · D5 strict corpus before v1.0, parked at 10823 ·
campaign order E1→E2→E3→E4→SIGIL→SIGIL II→Doom II→NRFTL→
Plutonia→TNT→Legacy of Rust · QA D15 one JSON per run, status
pass|fail|flaky|quarantined · merge only CI-green+clean (no CI ⇒
no merge without Glenn's named no-CI exception) · **choose-best**
(Glenn, R4): inside an authorized front, pick the best default,
state the call, keep moving — defaults adopted this way are listed
in `DECISION-QUEUE.md` and stay reversible by Glenn's word; they do
not cover license/CI/signing, merges, sends, or device acceptance,
which remain Glenn's calls.

## 3. Gaps / honest limits (round-4 view)

1. **Device leg is still the binding constraint.** Nothing Android
   is proven at `463fecd`: compile, APK, BLU smooth/RETRO governor,
   Op1 pack load, MediaPlayer loop/focus, SNSV save/kill/load, seam
   ride, ArenaPad transit, automap readability. JVM green is not
   device proof. First laptop compile errors are data; record
   verbatim.
2. **Corpus 0/8 / no oracle.** No reference port installed/executed;
   MAP22 demo blocked on `map22fix.wad`. Demo-sync unclaimed until
   oracle-gated > 0; denominator never silently shrinks (an excluded
   MAP22 means the claim reads 7/7, never 8/8).
3. **ArenaPad pads still ship nothing:** `declaredPads` empty,
   Dwango5 + GothicDM (now MAP24-hosted) both gate-denied until
   verbatim author txts are captured + hashed bake-side. Fail-closed
   is correct behaviour, not a bug to route around.
4. **BYO branch removal is decided, not done** (as of this lane):
   until the removing lane integrates, the public-flavor import path
   exists at head. Integrator verifies removal by grep, and that no
   personal-build path depended on it.
5. **MegaDooM surface incomplete:** catalog core only; EngineHost
   catalog screen + multi-pack bake owed.
6. **Save compat:** SNSV v14 landed R2; v1..v11 fixture decode still
   untested (v12 fixture exists). compatLevel+settings scope adopted
   as a choose-best default (see queue Q22), not yet proven on device.
7. **Content/design owed:** 32 named elites curation, Director feel
   tuning, trial-door flavour ×3 + health floor, Dwango5 wave count
   at Op9 arrival, SVUL frame B/rotations/palette, Mephisto bake
   proof (0 exit lines — never invent exit).
8. **Harness v0.4** unproven in a real swarm until R4 runs on it.
9. **Glenn playtest owed:** UD01 pistol-start skill 4.
10. License undecided (MPL-2.0 recommended, not applied), CI none,
    release signing undecided, splash © holder unconfirmed. PR #11
    therefore stays draft/unmerged.

## 4. Round-4 integration checklist (for the integrator)

- [x] Record base SHA actually integrated onto (expect `463fecd`).
- [x] Full JVM suite green; report count delta vs 422, name any test edits.
- [x] Anchor `5eefbb22…` tic1244/HP100/kills5/17 replay match, or flag move.
- [x] D5 FULL still 10823 / corpus still 0/8 unless a lane proves
      otherwise; `demo_sync_claimed:false` unless oracle-gated > 0.
- [x] GothicDM: host MAP24 recorded wherever the pad is declared;
      gate still denies until txt hashed bake-side — a green gate
      without the hash is a defect, not progress.
- [x] BYO branch: grep diff + tree for SAF/import UX; removal
      verified, no new import surface, personal build unaffected.
- [x] Android/device fields stay `"untested"` until laptop/BLU/Moto
      evidence exists — never pass by inference from JVM green.
- [x] Eyes captures read (count + what was seen), stuck events named.
- [x] No payload: grep diff for `.wad/.ogg/.mp3/.pk3` and binaries.
- [x] QA JSON filed from `docs/qa/qa-template-round4.json` (this
      lane) to `docs/qa/runs/<date>_<sha>.json`; delete
      `_template`/`_notes`.
- [x] Decision queue updated: rulings applied, new calls appended,
      none silently dropped; choose-best defaults that shipped are
      marked shipped, not re-asked.
- [x] §5 below filled with actual lane results — replace every
      IN-FLIGHT marker, claim nothing a lane did not prove.
- [x] Rollback = revert the round-4 integration commit (one commit).
- [x] **Hard-stop rule:** if any exec trips an execution-risk flag,
      stop that action cleanly — no retry, no route-around, no same
      work through another tool — and report exactly what tripped;
      resume only on Glenn's fresh go-ahead naming that step.

## 5. Integrator outcome (Round 4 — integrated 19 Dec 2026)

- Lanes integrated: all 11 (01 OGG floor/residue/IMDCT stage, 02
  GothicDM host MAP24 double fail-closed, 03 BYO/SAF branch removed,
  04 MegaDooM catalog screen + multi-pack bake, 05 corpus oracle
  harness, 06 stitch E1M8/E1M9 singletons, 07 Brit11 pad, 08 renderer
  polish, 09 UD01 generator source landed + polish, 10 QA head fix +
  validators, 11 docs). Skipped: none.
- Conflicts resolved: lane02 MAP24 host + lane07 Brit11 merged
  (catalogue 3 pads, all gate-denied); lane03 BYO removal + lane04
  catalog boot merged in MainActivity (unconditional personal boot,
  catalog authoritative when present, no picker surface).
- Suite: **453/453** (438 core/vanilla/ext + 15 tools-wad, cwd=repo
  root), base 422/422. Python: qa tools 20/20, corpus-oracle 36/36,
  megadoom catalog 7/7. qa_validate 72 files 0 errors 9 legacy warnings.
- Anchor: `5eefbb22…` unchanged, tic1244/HP100/kills5/17, replay
  match; eyes 10 captures, 2 stuck events, contact sheet read.
  D5 FULL 10823 parked unchanged; corpus 0/8, MAP22 blocked on
  map22fix.wad, demo-sync NOT claimed.
- GothicDM host MAP24 landed, arena still TBD + txt unhashed (double
  fail-closed); Brit11 txt unhashed; declaredPads empty.
- BYO branch removed, grep-verified (no SAF/picker/import surface in
  production sources); NoByoSafTest guards it.
- UD01: generator/validator/audit/walk source landed at
  `docs/ultradoom-first-level/`, no WAD in git; regenerated-BSP
  divergence + Glenn playtest still owed before any bake.
- Android/device: UNTESTED (no SDK on VM) — laptop bake ->
  assemblePersonalDebug -> BLU B160V + Moto G owed.
- QA filed in follow-up commit naming this head (lane10 rule):
  `docs/qa/runs/2026-12-19_swarm-r4.json`.
- Rollback = revert the swarm-r4 integration commit.
