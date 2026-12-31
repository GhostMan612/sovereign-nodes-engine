# UltraDooM / Sovereign Nodes Engine — Status (Round 2 consolidation)

> **Integrator update (Round 2 integration, supersedes §1 rows below
> where they conflict):** 12/12 lanes integrated onto `31b1fb9`.
> MusicDeck+OGG MediaPlayer wired (lane01), DirectorZones+elites
> wired brutal-but-fair (lane02, SNSV **v14**), ArenaPad gate/registry
> 3110-3112 allocated but **no production caller yet** (lane03),
> Master conflict resolved documented placement (lane04), corpus
> MAP22 **not malformed** — DSDA footer + missing map22fix.wad,
> corpus still 0/8 (lane05), StitchMask E1M4+E1M5 integrated,
> automap wiring still owed (lane06), Android BLU-first package
> (lane07, device untested), eyes stuck fix (lane08), SVUL in-engine
> proof thing 3113 (lane09), save/seam production + seam codec v2
> (lane10), harness v0.3 candidate in ~/workspace/swarm-harness
> (lane11), docs (lane12). Suite/anchor/QA: see
> docs/qa/runs/ Round-2 JSON filed by integrator.

Date: 2026-12-18 (evening, CST). Supersedes
`docs/phase01/swarm-2026-12-18/lane12-docs/ULTRADOOM-STATUS-2026-12-18.md`
(state at base `18e2f4e`, suite 209 — now stale). Suggested repo home:
`docs/phase01/STATUS-2026-12-18-R2.md`. No repo edit made by this lane;
integrator places it.

## 1. Headline state

| Item | State | Evidence |
|---|---|---|
| PR | **#11 draft, unmerged**, head **`31b1fb9`** (swarm-all integration of 12 lanes onto `18e2f4e`) | local clone `git log` head `31b1fb9`, clean tree; 55 files, +7161/−215 |
| CI | **None** — merge blocked under standing green-CI rule; no-CI exception not granted for #11 | INTEGRATION.md; memory |
| JVM suite | **263/263** (209 base + 54 new; first run 260/263 — SNSV-literal ×2 + MusicDeck mirror, fixed, re-run green) | `docs/qa/runs/2026-12-18_swarm-all.json`, INTEGRATION.md |
| Production compile | 47 sources, JDK 21 / Kotlin 2.2.10 (VM) | INTEGRATION.md |
| E1M1 anchor | tic 1244, HP 100, kills 5/17, levelComplete, hash `5eefbb22e32b6a45faf138e8ea0a5f2311e8ac2e7e1290fd719e350d15ea57a8`, replay match — **unchanged by integration** | QA JSON + INTEGRATION.md |
| Eyes | 16 captures + contact sheet read; textured, automap legible, exit switch reached; 3 stuck events (script pauses, pre-existing) | INTEGRATION.md |
| D5 FULL | **10823 parked** (824/253/2730/626/989/4409/482/510). R41–46: 130 forms, 5 lever families falsified, 0 strict survivors | lane12 R1 status §3; QA JSON `d5_full:10823` |
| Corpus | **0/8 — demo-sync NOT claimed.** Binding gaps: no oracle expected-state, poor fault isolation of 8 attract demos, freedoom2 DEMO3 malformed (no `0x80` terminator), no reference port on VM | lane06 REPORT; validator entries=8 gated=0 errors=0 warnings=1 |
| Op1 pack | **Runtime wired** (lane01): manifest v2 roles, PackLoader hash-exact/later-wins, `scripts/bake-pack.sh`. Closes the R1 "single demo.wad" gap — by design; Android/device proof still owed | INTEGRATION.md, `docs/phase01/OP1-MULTI-WAD-PACK.md` |
| Save/seam | SNSV **v13** appended block, old saves decode with defaults; seam trigger/spawn/mover/projectile/scroller state saved | lane11 REPORT, INTEGRATION.md |
| Android perf | RETRO governor/profile fixes integrated (lane09); host-side code-reviewed only | lane09 REPORT |
| Prototypes integrated unwired | DirectorZones (lane04), MusicDeck (lane07, no OGG player), ArenaPad (lane03, thing IDs 3110–3112 proposed/unallocated) | INTEGRATION.md |
| Docs-only lanes | lane02 stitch plan+proto 18/18, lane05 asset generator (outputs excluded), lane06 corpus manifest, lane08 Master dual-door 16/16 (validator PASS 0 err/5 warn), lane10 eyes aggregate, lane12 R1 status | INTEGRATION.md |
| Android compile/APK/device | **UNTESTED — no SDK on VM, not claimed** | QA JSON `android_compile:"untested-no-sdk-vm"`, `device:"untested"` |
| Payload hygiene | No WAD/music/pack/generated `.wad`/PNG/contact sheets in git; personal baked pack only, **no BYO/import/SAF** (Glenn, 15 Dec) | INTEGRATION.md |

Milestones M0–M12 built on PR #11. Master plan draft PR #13 (head
`004e868b` per memory — verify live before citing). App previously loaded
on BLU B160V pre-`18e2f4e`; that is **not** device proof for `31b1fb9`.

## 2. Locked decisions (do not re-litigate)

Route B clean-room (never read/copy linuxdoom/Chocolate/Mocha/Managed
Doom/GZDoom source) · full classic line Doom I→Final Doom, Freedoom
P1+P2 test IWADs, Doom 64 separate wishlist, Doom 3 out · UltraDooM =
campaign, MegaDooM = WAD-loader, engine = Sovereign Nodes Engine ·
BYO knocked OUT, personal baked build straight to menu · Director kept
in engine-core · D5 strict corpus before v1.0 · campaign order
E1→E2→E3→E4→SIGIL→SIGIL II→Doom II→NRFTL→Plutonia→TNT→Legacy of Rust ·
Master Levels secret/nested (placement locked 14 Dec) · QA D15 one JSON
per run, status pass|fail|flaky|quarantined · merge only CI-green+clean
(no CI ⇒ no merge without Glenn's named no-CI exception).

## 3. Gaps / honest limits (round-2 view)

1. **Device leg is now the binding constraint.** Laptop: Freedoom bake
   via `scripts/bake-pack.sh` → `assemblePersonalDebug` → BLU B160V +
   Moto G 5G acceptance (incl. lane09 RETRO governor proof, Op1 pack
   load, SNSV v13 save/kill/load). Nothing Android is proven at `31b1fb9`.
2. **Corpus 0/8 / no oracle.** Lane06 path: T0 synthetic micro-demos on
   authored maps (40–60, best isolation) + T1 Freedoom pinned by
   version+sha256; oracle outcomes need a reference port (absent on VM)
   or self-recorded demos. Demo-sync stays unclaimed until gated >0.
3. **Unwired prototypes:** DirectorZones (needs Simulator wiring +
   elite HP replace-not-stack + authored zone data), MusicDeck (OGG
   decode decision blocks Deck A render), ArenaPad (registry 3110–3112
   + Director API + save state).
4. **SNSV fixtures v1..v12 owed** before v13 ships beyond draft
   (v12 fixture exists in lane11 tests; v1..v11 decode defaults untested).
   Host wiring owed: seam in EngineHost, checkpoint blob in save slots,
   load atomicity, compatLevel+settings (v14 decision), VANILLA_STRICT
   director-strip decision.
5. **Stitch/masking is prototype-only** (lane02 G1–G6: no atlas extents,
   assumed caps, Ops 4–30 not planner JSON, no Kotlin port).
6. **Master dual-door not wireable** until Glenn rules (validator
   `--strict` fails by design on 5 warnings).
7. **Glenn playtest owed:** UD01 pistol-start skill 4, secret, hub,
   ambush, finale, director heavy arrival.
8. License undecided (MPL-2.0 recommended, not applied), signing
   undecided (release unsigned), splash © holder unconfirmed, GPT Astra
   Android plan filename owed. Asset teardown in-engine JDK leg owed.

## 4. Round-2 integration checklist (for the integrator)

- [ ] Record base SHA actually integrated onto (expect `31b1fb9` or later).
- [ ] Full JVM suite green; report count delta vs 263, name any test edits.
- [ ] Anchor `5eefbb22…` tic1244/HP100/kills5/17 replay match, or flag move.
- [ ] D5 FULL still 10823 / corpus still 0/8 unless a lane proves otherwise;
      `demo_sync_claimed:false` unless oracle-gated.
- [ ] Python prototypes re-run in-repo (lane02 18/18, lane08 16/16,
      lane06 validator) + any new round-2 lane tests.
- [ ] Eyes captures read (count + what was seen), stuck events named.
- [ ] No payload/BYO: grep diff for `.wad/.ogg/.mp3/.pk3`, SAF/import UX.
- [ ] QA JSON written from `qa-template-round2.json` (this lane) to
      `docs/qa/runs/<date>_<sha>.json`; unknowns = `"untested"`, never pass.
- [ ] Decision queue updated: rulings applied, new calls appended, none
      silently dropped.
- [ ] Rollback = revert the round-2 integration commit (one commit).
