# UltraDooM / Sovereign Nodes Engine — Status (Round 5, integrated)

Date: 2026-12-19 (CST). Lane 10 (docs/QA), Round 5. Supersedes the
Round-4 status (`../swarm-r4-2026-12-19/STATUS-ROUND4-2026-12-19.md`
— its §5 integrator outcome is the record for R4). Suggested repo
home: `docs/phase01/swarm-r5-2026-12-19/`; integrator places it.
Clean-room Route B: no Doom source consulted, no WAD/music/pack
payload in any deliverable, no BYO/import/SAF.

Labels: **VERIFIED** = read/run directly this lane · **ASSUMED** =
parent/R4-record supplied, not re-run here · **UNTESTED** = not
claimed · **IN-FLIGHT** = Round-5 lane work not yet integrated or
known to this lane; no result is claimed for it.

## 1. Headline state at Round-5 base

| Item | State | Label / evidence |
|---|---|---|
| Base | **`0d7dac1`** (`0d7dac1ce3bacaf6f929ccd3a03db95e2869e79c`), the R4 QA follow-up commit naming integration head `c33d42b` on PR #11 | VERIFIED — `git log`/`rev-parse`/`show --stat` on read-only shared clone this lane; tree clean |
| PR | **#11 draft, unmerged** (head lineage `463fecd` R3 → `c33d42b` R4 integration → `0d7dac1` QA record) | VERIFIED lineage; draft/merge state ASSUMED — verify live before any merge claim |
| CI | **None known** — merge blocked under standing green-CI rule; no-CI exception not granted for #11 | ASSUMED — R4 record/memory; verify live |
| JVM suite | **453/453** at `c33d42b` (438 core+vanilla+ext + 15 tools-wad; base 422 + 31). Python: qa tools 20/20, corpus-oracle 36/36, megadoom catalog 7/7; qa_validate 0 errors, 9 legacy warnings | ASSUMED — R4 QA JSON (`docs/qa/runs/2026-12-19_swarm-r4.json`) + R4 status §5 read this lane; this docs lane re-ran no suite |
| E1M1 anchor | tic 1244, HP 100, kills 5/17, hash `5eefbb22e32b6a45faf138e8ea0a5f2311e8ac2e7e1290fd719e350d15ea57a8`, replay match; eyes 10 captures, 2 stuck events (tic673/747) | ASSUMED — R4 QA JSON read this lane |
| D5 FULL | **10823 parked**; lever family exhausted, 0 strict survivors | ASSUMED — parent-supplied + R4 record; resumes only on Glenn's word or new corpus |
| Corpus | **0/8 — demo-sync NOT claimed.** Oracle harness landed R4, but no oracle binary installed/executed; MAP22 blocked on `map22fix.wad`; manifest entries=8, gated=0 | ASSUMED — R4 QA JSON; oracle execution UNTESTED |
| ArenaPad | Production caller fail-closed, `declaredPads` empty; catalogue 3 pads (Dwango5, GothicDM, Brit11), **all gate-denied** — author txts unhashed; GothicDM arena still TBD (double fail-closed) | ASSUMED — R4 status §5/QA; host transit/checkpoint UNTESTED |
| GothicDM host | **MAP24** (Glenn R4 default, landed R4). Still gate-denied; hashing the txt alone does not open the gate while arena is TBD | ASSUMED — R4 QA `gothicdm_gate` |
| BYO branch | **Removed R4, grep-verified**; `NoByoSafTest` guards it; personal baked build boots unconditionally to menu/catalog, no picker surface | ASSUMED — R4 QA/status §5; integrator re-greps R5 diff |
| StitchMask | Automap wiring through E1M9 (E1M8/E1M9 singletons landed R4) | ASSUMED — R4 status §5; device readability UNTESTED |
| Music / OGG | Boss host feed + sovereign OGG seam (R3); OGG IMDCT stage landed R4; Deck A/MediaPlayer-first stands | ASSUMED — R4 record; full-decode completeness and Android/device UNTESTED — do not claim decoder done |
| MegaDooM | Catalog host screen + multi-pack bake landed R4 (`scripts/megadoom_catalog.py`, `bake-megadoom.sh`) | ASSUMED — R4 status §5; on-device catalog/bake UNTESTED |
| UD01 | Generator/validator/audit/walk source landed in-repo `docs/ultradoom-first-level/` R4, no WAD payload; regenerated-WAD bake gated on walk proof (regenerated-BSP divergence open) + Glenn playtest | ASSUMED — R4 QA `decisions_new` |
| Harness | v0.4 canonical since R3; R4 ran on it (11 lanes integrated, none skipped) | ASSUMED — R4 status §5 |
| Android compile/APK/device | **UNTESTED — no SDK on VM, not claimed.** Laptop Freedoom bake → `assemblePersonalDebug` → BLU B160V + Moto G acceptance, then official-WAD bake; Phase A smooth before Phase B Op1 | UNTESTED |
| Payload hygiene | Personal baked pack only, straight to menu, **no BYO/import/SAF** (Glenn, 15 Dec); no WAD/music/pack/binary in git | ASSUMED — integrator greps R5 diff per checklist |
| Round-5 lanes | **IN-FLIGHT.** Roster, results, and suite delta are not known to this lane and are not claimed here; integrator fills §5 | IN-FLIGHT |

Milestones M0–M12 built on PR #11. Master plan draft PR #13
(ASSUMED, memory — verify live). Any earlier on-device load predates
`0d7dac1` and is **not** device proof for this head.

## 2. Locked decisions / defaults recorded (do not re-litigate)

Route B clean-room (never read/copy linuxdoom/Chocolate/Mocha/
Managed Doom/GZDoom source) · full classic line Doom I→Final Doom,
Freedoom P1+P2 test IWADs, Doom 64 separate wishlist, Doom 3 out ·
UltraDooM = campaign, MegaDooM = WAD-loader, engine = Sovereign
Nodes Engine · BYO knocked OUT, personal baked build straight to
menu, dead public-flavor BYO/SAF branch **removed R4** (not kept
behind a flavor split) · GothicDM ArenaPad host = **MAP24** (Glenn
R4 default; MAP22 is the corpus demo map, a different thing — do
not conflate), gate double fail-closed until arena declared +
author txt hashed bake-side · Director kept in engine-core,
brutal-but-fair profile-gated · OGG MediaPlayer first, sovereign
decoder later (IMDCT stage landed R4 is progress, not a swap) ·
Master documented-placement (branches canonical) · D5 strict
corpus before v1.0, parked at 10823 · campaign order E1→E2→E3→E4→
SIGIL→SIGIL II→Doom II→NRFTL→Plutonia→TNT→Legacy of Rust · QA D15
one JSON per run, status pass|fail|flaky|quarantined, filed in the
follow-up commit naming the integration head (R4 lane10 rule,
`docs/qa/README.md`) · merge only CI-green+clean (no CI ⇒ no merge
without Glenn's named no-CI exception) · **choose-best** (Glenn,
R4): inside an authorized front, pick the best default, state the
call, keep moving — defaults adopted this way are listed in
`DECISION-QUEUE.md`, marked shipped where R4 shipped them, and stay
reversible by Glenn's word; they do not cover license/CI/signing,
merges, sends, or device acceptance, which remain Glenn's calls.
**No new Glenn defaults were supplied to this lane for R5** — none
are invented here; integrator appends any R5 rulings to the queue.

## 3. Gaps / honest limits (round-5 view)

1. **Device leg is still the binding constraint.** Nothing Android
   is proven at `0d7dac1`: compile, APK, BLU smooth/RETRO governor,
   Op1 pack load, MegaDooM catalog on device, MediaPlayer
   loop/focus, SNSV save/kill/load, seam ride, ArenaPad transit,
   automap readability. JVM green is not device proof. First laptop
   compile errors are data; record verbatim.
2. **Corpus 0/8 / oracle unexecuted.** Harness landed R4; no
   reference oracle installed or run; MAP22 demo blocked on
   `map22fix.wad`. Demo-sync unclaimed until oracle-gated > 0;
   denominator never silently shrinks (an excluded MAP22 means the
   claim reads 7/7, never 8/8).
3. **ArenaPad pads still ship nothing:** `declaredPads` empty;
   Dwango5 + GothicDM (MAP24-hosted, arena TBD) + Brit11 all
   gate-denied until verbatim author txts are captured + hashed
   bake-side (and GothicDM arena declared). Fail-closed is correct
   behaviour, not a bug to route around; a green gate without the
   hash is a defect, not progress.
4. **OGG decoder completeness unproven:** IMDCT stage landed R4;
   end-to-end sovereign decode vs MediaPlayer on device is
   UNTESTED. MediaPlayer-first stands until proven otherwise.
5. **UD01 bake gated:** source in repo, but regenerated-BSP
   divergence + Glenn playtest (pistol-start skill 4) owed before
   any regenerated WAD bake.
6. **Save compat:** SNSV v14; v1..v11 fixture decode still untested
   (v12 fixture exists). compatLevel+settings scope is a
   choose-best default (queue Q22), not yet proven on device.
7. **Content/design owed:** 32 named elites curation, Director feel
   tuning, trial-door flavour ×3 + health floor, Dwango5 wave count
   at Op9 arrival, SVUL frame B/rotations/palette, Mephisto bake
   proof (0 exit lines — never invent exit).
8. License undecided (MPL-2.0 recommended, not applied), CI none,
   release signing undecided, splash © holder unconfirmed. PR #11
   therefore stays draft/unmerged.

## 4. Round-5 integration checklist (for the integrator)

- [ ] Record base SHA actually integrated onto (expect `0d7dac1`,
      full `0d7dac1ce3bacaf6f929ccd3a03db95e2869e79c`).
- [ ] Full JVM suite green; report count delta vs 453, name any
      test edits; report Python suites (qa/corpus/megadoom) run.
- [ ] Anchor `5eefbb22…` tic1244/HP100/kills5/17 replay match, or
      flag the move with `moved-because:` in the QA JSON.
- [ ] D5 FULL still 10823 / corpus still 0/8 unless a lane proves
      otherwise with oracle outcomes; `demo_sync_claimed:false`
      unless oracle-gated > 0.
- [ ] GothicDM: host MAP24 wherever declared; gate still denies
      until arena declared + txt hashed bake-side.
- [ ] BYO: grep diff + tree for SAF/import/picker UX; removal still
      holds (`NoByoSafTest` green), no new import surface.
- [ ] Android/device fields stay `"untested"` until laptop/BLU/Moto
      evidence exists — never pass by inference from JVM green.
- [ ] Eyes captures read (count + what was seen), stuck events named.
- [ ] No payload: grep diff for `.wad/.ogg/.mp3/.pk3` and binaries.
- [ ] QA JSON: finalize `docs/qa/qa-template-round5.json` (this
      lane) into `docs/qa/runs/<date>_swarm-r5.json` **in the
      follow-up commit** with `head` = full 40-hex integration SHA,
      `base` = full 40-hex `0d7dac1…`, `rollback` naming the head;
      delete `_template`/`_notes`, set a real D15 `status`, real
      suite counts, real lane roster. Validate before pushing:
      `python3 tools/qa/qa_validate.py --git-dir . docs/qa/runs/<file>.json`
- [ ] Decision queue updated: R5 rulings/defaults appended, shipped
      defaults marked shipped, none silently dropped or re-asked.
- [ ] §5 below filled with actual lane results — replace every
      IN-FLIGHT marker, claim nothing a lane did not prove.
- [ ] Rollback = revert the round-5 integration commit (one commit).
- [ ] **Hard-stop rule:** if any exec trips an execution-risk flag,
      stop that action cleanly — no retry, no route-around, no same
      work through another tool — and report exactly what tripped;
      resume only on Glenn's fresh go-ahead naming that step. Set
      `flag_tripped`/`flag_note` in the QA JSON accordingly.

## 5. Integrator outcome (Round 5 — integrated 2026-12-19)

Base `0d7dac1` → integration commit on PR #11 (full SHA named in the
QA follow-up commit, `docs/qa/runs/2026-12-19_swarm-r5.json`).
**9 lanes integrated, 1 skipped (lane09, hard-stopped — below).**
Suite **506/506** (486 core+vanilla+ext + 20 tools-wad; base
453/453, +53). Python: corpus-oracle **44/44**, qa tools +
review-packet **30/30**. Anchor **unchanged, re-run**: Walk E1M1
tic1244 HP100 kills5/17 state `5eefbb22…`, replay `match=true`,
eyes 10 captures, 2 stuck events (tic673/747, same as R4), frame
sha identical to R4. D5 FULL **10823 parked**. Corpus **0/8,
demo-sync NOT claimed**. Android compile/APK/device **UNTESTED**
(no SDK on VM; laptop bake → BLU B160V + Moto G owed). No payload
in diff (grep-verified, no `.wad/.ogg/.mp3/.pk3`/binary), no
BYO/import/SAF added (`NoByoSafTest` green in suite). Rollback =
revert the integration commit.

| Lane | Outcome |
|---|---|
| 01 OGG | Sovereign Deck A on-bus (MediaPlayerDeck deleted, no off-bus fallback), FFT IMDCT, true-peak limiter last on one bus; refused/corrupt/mid-track-failed track slews to classic-full. Real baked tracks + device CPU UNTESTED. |
| 02 GothicDM | Arena = **MAP05 "Father, For I Have Sinned"** (Adelusion; choose-best, Glenn may override to MAP01/MAP15), host MAP24 unchanged, plaque precise, `declaredPads` empty. |
| 03 pad txt | Bake-side verbatim txt capture+hash gate (`--pad-txt`), pack `pad-txt` role hash-verified at load; catalogue hashes stay null, nothing arms a bake by itself. |
| 04 corpus | Oracle `preflight` (sole blocker: empty apt lists; apt update/install NOT run by integrator — explicit sequence in acquisition plan), map22fix route-a closed unobtainable, route-b equivalence proven 11/11 lumps but `accepted:false`, MAP22 stays blocked, denominator 8. |
| 05 stitch | E2M1+E2M2+E2M3+E2M4 four-origin cluster (virtual bridge in, 3 physical internal grafts sequential/no-skip, virtual chapter out), census 4095 linedefs/670 sectors/32 secrets. |
| 06 pad | 4th pad **Greenwar II MAP09 "Ascensio"** (Jason Root/Hellbent, Legacy MAP05 host, PERSONAL_ONLY, txt null, gate-denied as shipped). Catalogue now 4 pads. |
| 07 review packet | `tools/qa/review_packet.py` generate/validate + schema; R4 replay zero-missed; R5 packet generated at integration (see QA record). |
| 08 polish | Sky-to-sky strip suppression, barrel idle frames A-B, muted-advance audio, tic=0 animation freeze fixes; eyes contact sheet in lane dir. |
| 09 MegaDooM | **SKIPPED — execution-risk flag hard stop.** Flag `call_01a28fffcd7370c2a40d08956004315e` stopped the lane; its spec-eval fix / bake proof were NOT implemented by the integrator (route-around forbidden). Blocker recorded here + QA `flag_tripped`/`flag_note`; resume only on Glenn's go-ahead naming that step. MegaDooM state remains R4 (catalog host + multi-pack bake, device UNTESTED). |
| 10 docs/QA | This status + decision queue + QA template; §5/QA finalized by integrator. |

Conflicts resolved by integrator:
- **ArenaPad counts 3→4** (lane02 GothicDM test + lane06 Greenwar2):
  catalogue list and whole-catalogue bakeGate denials updated to 4
  in `ArenaPadGothicDmTest`; Brit11 `last()`→`[2]`.
- **GothicDM MAP05 + lane03 txt = personal pass by design**:
  lane03 tests that assumed TBD denial updated — captured txt now
  passes personal, distributable still denied (PERSONAL_ONLY),
  no-txt still denied; TBD guard retained for future unchosen pads.
  As shipped (txt null, `declaredPads` empty) all 4 pads deny.
- **Lane08 audio vs lane01**: merged semantically in
  `AudioEngine.render` — paused freezes + limiter reset; muted
  advances music (gain 0), pull Deck A (gain 0) and SFX voices,
  returns exact silence, limiter reset (no tail leak). Both lanes'
  tests green in the 506 suite.

Gate state as shipped: `declaredPads` empty; Dwango5 / GothicDM
(MAP24 host, MAP05 arena) / Brit11 / Greenwar2 all deny every build
on the unhashed-txt leg. Personal bake passes per pad only with
verbatim txt captured bake-side; distributable denied for all
(PERSONAL_ONLY).
