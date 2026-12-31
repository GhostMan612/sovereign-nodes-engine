# UltraDooM / Sovereign Nodes Engine — Status (Round 4, integrated)

Date: 2026-12-19 (CST). Lane 11 (docs), Round 4; brought to
integrated truth post-R4 (swarm-b lane08): head `0d7dac1`, the QA
record commit naming R4 integration `c33d42b`, suite 453/453.
Supersedes the Round-3 status
(`../swarm-r3-2026-12-19/STATUS-ROUND3-2026-12-19.md`, base
`db570da` — its §5 integrator outcome is the record for R3).
Clean-room Route B: no Doom source consulted, no WAD/music/pack
payload in any deliverable, no BYO/import/SAF.

Labels: **VERIFIED** = read/run directly this lane · **ASSUMED** =
parent/R4-record supplied, not re-run here · **UNTESTED** = not
claimed. R4 lane results below are the integrator/QA record (§5,
`docs/qa/runs/2026-12-19_swarm-r4.json`), not re-run by this docs
lane.

## 1. Headline state at Round-4 head (`0d7dac1`)

| Item | State | Label / evidence |
|---|---|---|
| PR | **#11 draft, unmerged**, head **`0d7dac1`** (QA record naming R4 integration `c33d42b`, 61 files; base `463fecd`) | VERIFIED — `git log`/`show --stat` on read-only clone this lane |
| CI | **None** — merge blocked under standing green-CI rule; no-CI exception not granted for #11 | ASSUMED — memory/R3 record; verify live before any merge claim |
| JVM suite | **453/453** at `c33d42b` (438 core/vanilla/ext + 15 tools-wad, 0 skipped; base 422 + 31). Python: qa tools 20/20, corpus-oracle 36/36, megadoom catalog 7/7 | ASSUMED — R4 QA JSON + §5 read this lane; this docs lane re-ran nothing |
| E1M1 anchor | tic 1244, HP 100, kills 5/17, hash `5eefbb22e32b6a45faf138e8ea0a5f2311e8ac2e7e1290fd719e350d15ea57a8`, replay match, unchanged through R4 | ASSUMED — R4 QA JSON read this lane |
| D5 FULL | **10823 parked**; lever family exhausted, 0 strict survivors | ASSUMED — parent-supplied + R3 record; resumes only on Glenn's word or new corpus |
| Corpus | **0/8 — demo-sync NOT claimed.** MAP22 footer-bearing, blocked on `map22fix.wad`; R4 oracle harness landed, no oracle binary installed/executed; corpus-oracle Python 36/36, manifest entries=8 gated=0 | ASSUMED — R4 QA JSON read this lane; oracle execution UNTESTED |
| ArenaPad | Production caller wired R3, fail-closed, `declaredPads` empty; catalogue 3 pads (Dwango5, GothicDM, Brit11), all gate-denied — author txts unhashed | ASSUMED — R4 QA JSON + §5; host transit/checkpoint UNTESTED |
| GothicDM host | **Host = MAP24 landed R4** (Glenn default; not MAP22), **double fail-closed**: arena still TBD + txt unhashed — hashing the txt alone does not open the gate | ASSUMED — R4 QA `gothicdm_gate` read this lane |
| StitchMask | Automap wiring E1M4–E1M7 landed R3; E1M8/E1M9 singletons landed R4 | ASSUMED — R4 §5; device readability UNTESTED |
| Music | Boss host feed + OGG seam R3; sovereign OGG floor/residue/IMDCT stage landed R4; Deck A/MediaPlayer-first stands | ASSUMED — R4 §5; Android/device UNTESTED, full decode not claimed |
| MegaDooM | Catalog core R3; EngineHost catalog screen + multi-pack bake landed R4 (catalog authoritative when present, no picker surface) | ASSUMED — R4 §5; device UNTESTED |
| BYO branch | **Removed R4** (Glenn default, not flavor-split-and-keep), grep-verified: no SAF/picker/import surface in production sources; `NoByoSafTest` guards it; unconditional personal boot | ASSUMED — R4 QA `byo_branch` read this lane |
| Harness | v0.4 canonical since R3 (manifest sha256 OK, 32/32); R4 ran 11 lanes to integration — live-emit trial result not separately claimed in R4 QA | ASSUMED — R3 §5 + R4 QA; harness metrics UNTESTED here |
| Android compile/APK/device | **UNTESTED — no SDK on VM, not claimed.** Laptop Freedoom bake → `assemblePersonalDebug` → BLU B160V + Moto G acceptance, then official-WAD bake | UNTESTED |
| Payload hygiene | Personal baked pack only, straight to menu, **no BYO/import/SAF** (Glenn, 15 Dec); no WAD/music/pack in git | ASSUMED — integrator greps diff per checklist |
| Round-4 lanes | **All 11 integrated, none skipped** (roster + conflicts in §5); QA filed `docs/qa/runs/2026-12-19_swarm-r4.json`, status pass, no flag tripped | ASSUMED — R4 QA JSON read this lane |
| UD01 | Generator/validator/audit/walk source landed R4 at `docs/ultradoom-first-level/`, no WAD in git; regenerated-BSP divergence + Glenn playtest owed before any bake | ASSUMED — R4 QA `decisions_new` |

Milestones M0–M12 built on PR #11. Master plan draft PR #13
(ASSUMED, memory — verify live). UD01 "Cold Open" built, Glenn
playtest owed. Any earlier on-device load predates `0d7dac1` and is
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
   is proven at `0d7dac1`: compile, APK, BLU smooth/RETRO governor,
   Op1 pack load, MediaPlayer loop/focus, SNSV save/kill/load, seam
   ride, ArenaPad transit, automap readability. JVM green is not
   device proof. First laptop compile errors are data; record
   verbatim.
2. **Corpus 0/8 / no oracle.** No reference port installed/executed;
   MAP22 demo blocked on `map22fix.wad`. Demo-sync unclaimed until
   oracle-gated > 0; denominator never silently shrinks (an excluded
   MAP22 means the claim reads 7/7, never 8/8).
3. **ArenaPad pads still ship nothing:** `declaredPads` empty;
   Dwango5, GothicDM (MAP24 host, arena TBD — double fail-closed)
   and Brit11 all gate-denied until verbatim author txts are
   captured + hashed bake-side (and GothicDM arena picked).
   Fail-closed is correct behaviour, not a bug to route around.
4. **BYO branch removal is done** (R4, grep-verified,
   `NoByoSafTest`); remaining risk is only regression — any new
   SAF/picker/import surface is a defect, not a feature.
5. **MegaDooM surface landed R4** (catalog screen + multi-pack
   bake) but is device-untested; catalog boot authority proven
   only on JVM.
6. **Save compat:** SNSV v14 landed R2; v1..v11 fixture decode still
   untested (v12 fixture exists). compatLevel+settings scope adopted
   as a choose-best default (see queue Q22), not yet proven on device.
7. **Content/design owed:** 32 named elites curation, Director feel
   tuning, trial-door flavour ×3 + health floor, Dwango5 wave count
   at Op9 arrival, SVUL frame B/rotations/palette, Mephisto bake
   proof (0 exit lines — never invent exit).
8. **Harness v0.4**: R4 integrated 11 lanes, but no live-emit
   harness metric is recorded in R4 QA — trial verdict unclaimed.
9. **Glenn playtest owed:** UD01 pistol-start skill 4.
10. License undecided (MPL-2.0 recommended, not applied), CI none,
    release signing undecided, splash © holder unconfirmed. PR #11
    therefore stays draft/unmerged.

## 4. Round-4 integration checklist (completed — record)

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
- [x] §5 below filled with actual lane results — every
      pre-integration marker replaced, nothing claimed unproven.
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
