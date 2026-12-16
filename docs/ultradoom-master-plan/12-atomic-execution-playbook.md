# 12 — Atomic Execution Playbook (GPT-v1.4 Executable)

**Date:** 15 Dec 2026 · **Status:** Execution script for blueprints 01–11.
**Audience:** one executor agent (GPT-v1.4 class) + Glenn + laptop team.
**Rule of this document:** if a step is not written here or in docs 01–11, it
does not happen. If reality disagrees with this document, STOP (§2) — do not
improvise a fix, do not "use judgment," do not skip ahead.

**Sources:** `01-vision-two-flavors.md`, `02-bake-pipeline-repo-drive.md`,
`03-demo-apk-android-ux.md`, `04-engine-d5-proof.md`,
`05-campaign-chapters-master-levels.md`, `06-director-elites-roster.md`,
`09-sovereign-nodes-phase2.md`, `10-qa-device-ci-license.md`,
`11-work-orders-dependencies.md`. **Docs 07 and 08 do not exist yet**
(verified by directory listing, 15 Dec 2026). Nothing in this playbook
depends on them. If 07/08 appear later, they are read-only input until Glenn
says otherwise; they never override a STOP in this file.

**Baseline facts (verify live in Phase 0 — never trust this paragraph):**
repo `GhostMan612/sovereign-nodes-engine`, draft PR #11, head `36a436c` at
D5 round 27, suite 192/192 (JUnit Console on VM), D5 corpus **0/8**,
eight-death FULL aggregate **6977** (per-demo 739/253/1659/604/922/1817/
473/510), Freedoom E1M1 anchor hash `5eefbb22`, tic 1244, HP 100. Android
shell code-complete, **never compiled**. No CI, no license. Bake pipeline
does not exist. Demo APK does not exist.

---

## 1. Executor contract (read first, obey always)

1. **One atomic step at a time.** Each numbered step (`A-03`, `D-07`, …) is
   exactly one action with one acceptance check. Do not batch steps. Do not
   start step N+1 until step N's acceptance output is recorded in the ledger
   (§1.1).
2. **One clone writer.** Only the designated single builder (VM-1) edits the
   repo clone / PR #11 branch. Parallel agents do docs/research/read-only
   audits only, deliver files under `~/workspace/`, and never push to the
   branch (doc 11 §5).
3. **Exact files only.** Edit only files named in the step, or files returned
   by that step's discovery command and recorded in the ledger before
   editing. If a needed file is not found by the discovery command, STOP.
4. **No invented identifiers.** SHAs, paths, hashes, counts, device names,
   and file names are copied character-for-character from tool output.
   Never type one from memory.
5. **Label every claim** `verified` (tool output in this session),
   `assumed` (blueprint proposal), or `untested` (needs laptop/device).
   A step is done when its acceptance evidence exists, not when code exists.
6. **Forbidden, always, no exceptions in this playbook:**
   - Reading/copying linuxdoom, Chocolate, Mocha, Managed Doom, or GZDoom
     source (clean-room Route B, doc 04 §2). ZDoom handbook set: never.
   - Committing/uploading any WAD, PK3, music file, baked APK, keystore,
     local vault path, or screenshot of commercial content — to git, Drive,
     Play, or any public/shared link (doc 02 §1 five zones).
   - Merging any PR without CI green on the PR head **and** MERGEABLE/CLEAN,
     unless Glenn grants a named no-CI exception for that exact PR number.
   - Editing `.github/workflows/*` (token lacks `workflow` scope; Glenn
     places workflow files himself).
   - Claiming demo-sync, "byte-for-byte," "installed," or "device-verified"
     before the gate that proves it (§9 claim table).
   - Touching Sovereign Mantle repo, FamilySearch, or genealogy data.
     Phase 2 (doc 09) code starts only at gate G1–G4 (§8).
   - Working files under `/tmp` (wiped mid-task, nearly full). All scratch,
     payloads, and logs live under `~/workspace/`.
7. **Sequence is law:** Phase 0 preflight → Phase A demo APK (Tier 1) →
   Phase B campaign bake (Tier 2) → Phase C D5 rounds interleaved (Tier 3)
   → Phase D CI/license/merge → Phase E brother handoff → §8 Phase-2 gate
   check (then STOP; Phase 2 has its own future playbook). D5 rounds may
   interleave between demo WOs only under the same single builder, and a
   falsified round is reverted before the next WO starts (doc 11 §5).

### 1.1 State ledger (create in step 0-02, update after every step)

File: `~/workspace/ultradoom-master-plan/EXECUTION-LEDGER.md` (workspace
only; never committed to the engine repo). Append one line per step:

```
| step | date-time CST | owner | result PASS/STOP | evidence (command + key output) | head SHA after |
```

Resume rule after any interruption: read the ledger, re-run the acceptance
command of the last PASS step, and continue at the next step only if it
still passes. If the ledger and reality disagree, STOP and report both.

### 1.2 Owners

`VM-1` single builder on VM · `VM-S` parallel swarm (no clone edits) ·
`LAP` laptop team (Latitude 5400, Android SDK, official WADs) · `DEV`
Glenn on device · `GLENN` decision only. VM has no Android SDK and no
devices: VM steps never claim compile/device results.

---

## 2. STOP and flag protocol (exact)

STOP immediately, do nothing further on that front, and report using the
template in §2.1 when any of these occur:

- **Execution-risk flag** on any command. Hard stop: no retry, no
  route-around, no same work through another tool. Resume only on Glenn's
  fresh go-ahead naming that exact step.
- Acceptance output differs from the step's expected output (any number,
  hash, count, or file list).
- `git status` is dirty when the step expects clean, or clean when the step
  expects a specific change. Unknown dirty files = STOP (someone else's
  work; never stash/reset/checkout over it).
- A discovery command returns zero files, or more files than the step
  allows, or a path outside the clone.
- Any WAD/music/keystore/APK file appears in `git status`, a diff, or an
  upload list. (Also: delete nothing; report first.)
- Test count decreases, E1M1 anchor hash changes without a written
  supersession in the round report, FULL aggregate regresses, or WAKE
  mixes (doc 04 §5–§6 judging rules).
- Bot check / CAPTCHA / rate warning on any Glenn account. Never push
  through.
- EDQUOT or disk error: wait, retry the *identical* write once after a
  short pause; second failure = STOP. Never move work to `/tmp`.
- A Glenn decision gate is reached and the decision is not in §3 defaults
  and Glenn has not answered. Flag once with the default stated, then work
  only on fronts that do not depend on it.
- You are about to do something this playbook does not describe. That is
  the definition of STOP.

### 2.1 STOP report template (copy exactly, fill every field)

```
STOP <step-id> — <one-line what tripped>
Command run: <exact command>
Output (verbatim, trimmed to the failing lines): <...>
Expected: <from playbook step>
Ledger last PASS: <step-id + head SHA>
Clone state: <git status --porcelain output, or "clean">
Nothing further done on this front. Awaiting Glenn go-ahead naming <step-id>.
```

### 2.2 Commit/push protocol (used wherever a step says COMMIT)

```bash
cd "$CLONE"
git status --porcelain            # must list ONLY files the step names
git add <exact files named in step>   # never `git add -A`
git diff --cached --stat
git commit -m "<step-id>: <imperative summary>"
git push origin HEAD
git rev-parse HEAD                # record full SHA in ledger
```

Then verify the push landed on PR #11's branch (head SHA matches
`gh pr view 11 --json headRefOid`). Mismatch = STOP. Draft PR #11 only;
main is never pushed directly. Every push also carries fresh docs/audit/
quad-found files if the step produced them (living-repo rule, doc 11 §1.4);
baked assets never ride along.

### 2.3 QA D15 protocol (used wherever a step says D15)

One JSON file per run, never appended to: `docs/qa/runs/<YYYY-MM-DD>_<full-head-sha>.json`
in the clone, schema exactly as doc 10 §2 (fields `date`, `sha` = full
attested head, `branch`, `status` ∈ `pass|fail|flaky|quarantined`,
`suite`, `corpus`, `devices`, `claims[]` each with label + evidence path/
command, `runner`, `artifacts`). Validate before COMMIT:

```bash
python3 -m json.tool docs/qa/runs/<file>.json > /dev/null && echo D15-JSON-OK
```

`flaky` requires a linked issue/round note in `claims`; `quarantined`
requires named owner + expiry. Any other status string = STOP, fix the
file, re-validate. Device results not actually run are `"result":
"untested"`, `apkSha256: null` — never omitted, never guessed.

---

## 3. Decision defaults (Glenn silent ⇒ use default, log it, keep moving)

Ask each gate once, state the default, proceed on the default where marked
SAFE. Where marked HOLD, silence is not consent: route around and re-flag
once at the gate (doc 11 §5).

| # | Decision | Default if silent | SAFE/HOLD | Source |
|---|---|---|---|---|
| 1 | Demo content | FREEDOOM first build; OFFICIAL second build, same pipeline | SAFE | doc 03 §2 |
| 2 | © 2026 holder line | Placeholder constant `COPYRIGHT_LINE = "© 2026 <holder>. All rights reserved."` in one place; swap text only when Glenn confirms exact wording | SAFE (code) / HOLD (release build ships only with confirmed line) | doc 03 §1.2 |
| 3 | Icon art | Generated/vector original mark, no id art; text-only ULTRADOOM fallback if generation unavailable | SAFE | doc 03 §5, §8 |
| 4 | applicationId / version | `dev.sovereign.ultradoom`, `0.1.0-demo`, versionCode 1; bump versionCode every brother-bound build | SAFE | doc 03 §5 |
| 5 | Dynamic-music defaults | Dynamic in Continuous/Power Fantasy; Classic-only in Classic; settings Dynamic/Classic/Ambience/Off | SAFE | doc 02 §6 |
| 6 | WAD packaging in APK | Stored uncompressed; confirm by measuring first real APK, record size in D15 | SAFE | doc 02 §2.4 |
| 7 | Full hash check at startup | First run + debug only; presence check every launch | SAFE | doc 02 §3 |
| 8 | Engine license | No-license holding state; MPL-2.0 package prepared, nothing applied | HOLD (public release + external merges blocked) | doc 10 §6, §8 |
| 9 | CI `ci.yml` placement | Phoenix prepares file + paste instructions; Glenn places via browser/laptop | HOLD (no merges until CI green or named no-CI exception) | doc 10 §5 |
| 10 | DCO vs CLA | DCO sign-off | SAFE once license picked | doc 10 §8 |
| 11 | Signing/keystore custody | Glenn laptop vault only; debug APK fine for demo; signed release for brother handoff; never repo/Drive/CI secrets | HOLD (handoff blocked without signed build) | doc 02 §2.4, doc 10 §7 |
| 12 | Public/Freedoom flavor + MegaDooM | Parked, not deleted; zero BYO/SAF surface in personal build | SAFE | doc 01 §2 |
| 13 | D5 bar | 8/8 or Glenn re-scopes in writing; plateau ⇒ expand corpus for signal before relaxing anything | HOLD (v1.0 claim blocked) | doc 01 §3 |
| 14 | Director calls (doc 06 §11): named-elite names, Hell Escalates 3rd state, elite aim-label UI, NG+ gate, mercy visibility | Keep doc 06 proposed tables as-is; binary On/Off; aim-label ON; NG+ = Legacy completion; mercy silent | SAFE for campaign build; Glenn may rename/re-base anytime | doc 06 §11 |
| 15 | Sovereign flavor identity (Phase 2 only) | Name Sovereign Nodes, `dev.sovereign.nodes`, separate APK, findings export reviewed by Glenn (no auto-file), generated art Glenn-approved per enemy | SAFE at §8 gate only | doc 09 §10 |
| 16 | Drive archive refresh | Only on Glenn go-ahead; download-back hash-verify; archive holds code/docs, never personal pack/APK/keystore | HOLD | doc 02 §1 |

Any decision not in this table and not answered by Glenn = STOP (§2).

---

## 4. Phase 0 — Preflight (VM-1; every session, before any edit)

Variables: set once per session from tool output, record in ledger.
`$CLONE` = local clone path of `sovereign-nodes-engine` (discover, step
0-03; never guess). `$BRANCH` = PR #11 head branch name from `gh` output.

- **0-01 Read the law.** Read docs 01, 02, 03, 04, 10, 11 in
  `~/workspace/ultradoom-master-plan/` (05/06 before Phase B, 09 before §8).
  Acceptance: ledger line lists each file + byte count from
  `wc -c ~/workspace/ultradoom-master-plan/*.md`. Missing file = STOP.
- **0-02 Create/open ledger** (§1.1). Acceptance: last PASS step identified,
  or ledger created with header row. If a STOP is the last line and Glenn
  has not named that step in a go-ahead since, STOP again — do not resume.
- **0-03 Locate clone + verify remote.**
  ```bash
  ls -d ~/workspace/*sovereign-nodes-engine* 2>/dev/null
  cd <candidate> && git remote -v && git branch --show-current
  ```
  Acceptance: exactly one candidate whose remote contains
  `GhostMan612/sovereign-nodes-engine`. Zero or multiple = STOP (report
  candidates; Glenn/VM-1 picks). Record `$CLONE`, `$BRANCH`.
- **0-04 Verify live PR state (never trust blueprint heads).**
  ```bash
  gh pr view 11 --repo GhostMan612/sovereign-nodes-engine \
    --json number,state,isDraft,headRefName,headRefOid,mergeable,mergeStateStatus
  cd "$CLONE" && git fetch origin && git rev-parse HEAD && git status --porcelain
  ```
  Acceptance: PR #11 open + draft; local HEAD = `headRefOid` after fetch
  (if local is behind, `git pull --ff-only` once, re-check; non-fast-forward
  = STOP); working tree clean **or** dirty only with files the ledger's
  in-flight step names. Record live head SHA — it supersedes `36a436c`
  everywhere below.
- **0-05 Reproduce baseline suite (VM route).** `./gradlew test` is broken
  in the VM sandbox (doc 10 §3); use the repo's documented JUnit Console
  route. Discover it, do not invent it:
  ```bash
  cd "$CLONE" && grep -rn "junit" docs/phase01/ --include='*.md' -i | head -20
  ls docs/qa/runs/ | tail -5
  ```
  Run the documented command exactly; record total/passed/failed.
  Acceptance: failed = 0 and total ≥ 192 (floor; a drop = STOP). No
  documented route found = STOP (report grep output).
- **0-06 Reproduce D5 baseline (only if Phase C work is next, or baseline
  unknown).** Run the corpus/ladder harness via its documented route
  (same discovery rule as 0-05). Acceptance: corpus, FULL aggregate,
  per-demo list, PLAYER_ONLY/WAKE numbers, and E1M1 anchor recorded and
  equal to the last D15 file in `docs/qa/runs/`. Any difference = STOP:
  the branch moved without a record; report both number sets. Never
  "update the baseline" silently.
- **0-07 Confirm single-builder.** Ledger shows no other builder mid-step
  on the clone; Glenn has not assigned the clone elsewhere. Doubt = STOP
  and ask once. Acceptance: ledger line `single-builder: VM-1 confirmed`.

Phase 0 exit gate: 0-01…0-07 PASS in ledger with live head SHA. Nothing
else in this playbook starts without it.

---

## 5. Phase A — Demo APK, Tier 1 (doc 03; WO-D1…D7)

Order is fixed: A-1 (D5 round in flight lands / clone free) → D1 → D2 →
D3 → D4 → D5 → D6 (laptop+device) → D7 records. D2 may run parallel to D1
only if a second pair of hands exists *without* clone writes (icon options
by VM-S); all clone edits stay serial under VM-1.

### A-1. Clone-free gate (WO-01)

- **A-1.1** Check for in-flight D5 work: `git status --porcelain` +
  ledger. If a round is mid-flight (dirty playsim files, e.g.
  `Simulator.kt`), finish or revert that round first via §7 round
  protocol — demo work never stacks on a dirty round. Acceptance: clean
  tree, last round has D15 + round report, ladder recorded.
- **A-1.2** Record next D5 round number = last completed round + 1 from
  `docs/phase01/` round reports (doc 04 says round 28 = weapon aim form
  planned; doc 11 says round 29 in flight — the repo record wins, not
  either doc). Acceptance: ledger line with round number + source file.

### A-2. WO-D1 — Bake pipeline, demo pack (VM-1 code; LAP assets if OFFICIAL)

Discovery first (record every path in ledger before editing):
```bash
cd "$CLONE"
ls app-android/ app-android/android/ 2>/dev/null
grep -rn "freedoom1.wad\|OpenDocument\|Import" app-android/ --include='*.kt' -l
grep -rn "personal\|public" app-android/android/build.gradle.kts.template
cat .gitignore
```

- **A-2.1 Recipe template (repo-safe).** Create
  `pack/recipe-template.json` in clone: logical IDs only
  (`demo.level` for Tier 1; chapter/branch IDs per doc 02 §2.1 reserved),
  no real filenames, no local paths. Acceptance: file exists;
  `grep -iE '\.wad|\.pk3|/home/|C:\\' pack/recipe-template.json` returns
  nothing.
- **A-2.2 Manifest schema + parser (core, headless-testable).** Implement
  `pack-manifest.json` parsing per doc 02 §2.2 shape (`packVersion`,
  `packHash`, `entries[]` with `id/kind/file/bytes/sha256/maps`,
  `chapters[]` loadOrder, `music[]`) in the engine core module (module
  name from `settings.gradle*` discovery; record it). Fail-closed: unknown
  version, duplicate ID, missing field ⇒ typed error naming the entry.
  Acceptance: new unit tests cover valid manifest + each failure mode;
  suite total increases, 0 failed (0-05 command).
- **A-2.3 Validator `verifyPersonalPack` (Gradle task).** Wire into the
  personal flavor build: fails naming the entry if
  `SOVEREIGN_PERSONAL_PACK_DIR` unset, recipe absent, hash differs from
  recipe pin, expected map lump missing (checked via existing
  `WadParser.parse()`/`detectGameMode()` on build machine), or duplicate
  logical ID. Public flavor never reads the vault property. Acceptance
  (VM, headless parts): validator logic unit tests PASS for
  missing-file / hash-mismatch / duplicate-ID / missing-map cases with
  synthetic fixtures only. Gradle wiring itself is `untested` until A-7
  laptop compile — label it so in ledger/D15.
- **A-2.4 Flavor assets wiring.** Personal flavor source set maps assets
  from vault/generated `build/` dir only; no content file in a tracked
  path. Extend `.gitignore`: personal assets dir, local recipe, `*.wad`,
  `*.pk3`, keystore patterns (verify existing rules first; append only
  what's missing). Acceptance: `git check-ignore` confirms a dummy
  `test.wad` path is ignored; `git status --porcelain` lists only intended
  code/doc files. **Do not create a real .wad dummy with content — an
  empty file in an ignored path, deleted after the check.**
- **A-2.5 Runtime loader `CampaignPack` (demo scope).** Startup (personal):
  open baked manifest from assets → verify entry presence (full hash on
  first run/debug only, default §3.7) → splash → title. Missing/corrupt =
  fatal screen naming entry ID, Quit only. **No SAF fallback, no import
  button, no `filesDir/wads/freedoom1.wad` check in personal path**
  (remove/guard behind flavor check per discovery grep). Chapter routing
  resolves through manifest loadOrder with `WadParser.merge()` later-wins,
  cached per chapter, prior chapter evicted; never merge whole campaign
  into one `WadFile`; synthetic `BRANCH:<file>` names removed from host
  path. Saves record pack hash + chapter/branch logical IDs; pack-hash
  mismatch on load = explicit warning, never silent wrong map.
  Acceptance: headless tests — manifest→chapter router table, merge order,
  cache eviction, save pack-hash mismatch, personal-UI-has-no-Import
  assertion — all PASS; suite floor holds.
- **A-2.6 Demo pack content (FREEDOOM default).** Recipe row `demo.level`
  = Freedoom E1M1 (already verified completing headless, anchor
  `5eefbb22…`). Freedoom bytes are baked on the build machine only; they
  are never committed (guardrail §1.6 applies to all WAD bytes in git).
  If Glenn picked OFFICIAL: LAP supplies vault path + hashes only; VM
  never receives/copies the WAD. Acceptance: manifest generated from
  recipe+files on build machine carries size + SHA-256 + map list;
  hash recorded in ledger (hashes are safe; bytes/paths are not).
- **A-2.7 COMMIT + D15** (§2.2/§2.3). D15 claims: validator fail-closed
  `verified` (unit tests), Gradle wiring `untested` (laptop), device
  `untested`.

### A-3. WO-D2 — Identity (VM-1; VM-S icon options in parallel, no clone writes)

- **A-3.1** `COPYRIGHT_LINE` single constant, placeholder per §3.2;
  splash shows `ULTRADOOM` + that line, ≤1.2 s, tap/key/gamepad skips;
  Android 12+ splash theme underneath. Acceptance: `grep -rn "© 2026"
  app-android/ engine-*/ --include='*.kt'` hits exactly the constant
  definition + its use sites; no second hard-coded copy.
- **A-3.2** Label `UltraDooM`, `applicationId dev.sovereign.ultradoom`,
  version `0.1.0-demo` / versionCode 1, original adaptive icon in
  `res/mipmap-anydpi-v26/` + legacy densities, `android:icon` set.
  "Sovereign Nodes" text nowhere in demo front door; title art original
  (or baked TITLEPIC only in OFFICIAL build). Acceptance: grep for
  `Sovereign Nodes` in personal-flavor UI strings returns nothing;
  manifest values recorded in ledger (compile proof deferred to A-7,
  labeled `untested`).
- **A-3.3 COMMIT + D15.**

### A-4. WO-D3 — Menu completion (VM-1)

State machine exactly per doc 03 §3. Existing `GameShell` phases gain
`LOAD_MENU`, `SAVE_MENU`, `SETTINGS`; demo hides `CHAPTER_SELECT`/
`TROPHIES`. Menu = NEW GAME / LOAD GAME / SAVE GAME / SETTINGS / QUIT,
no dead buttons (Save with no game ⇒ greyed-with-reason or
`NO GAME IN PROGRESS`; Load with no saves ⇒ explicit empty state).

- **A-4.1** Core menu logic: cursor, LEFT/RIGHT adjust, CONFIRM/BACK
  semantics as headless-testable core code (not Compose-only). Back:
  menu→previous, title→quit confirm, playing→pause; never accidental exit
  mid-game. QUIT confirm → `finish()` callback exits to launcher. Pause:
  RESUME / SAVE GAME / SETTINGS / QUIT TO TITLE; Back resumes.
  Acceptance: transition tests for every arrow in doc 03 §3 diagram PASS.
- **A-4.2** Save/load slots: quicksave + 3 named slots, metadata (map,
  skill, timestamp, empty state, pack hash), reusing `SaveSlots`/
  `SaveCodec` (discovery grep first; if absent, STOP — do not invent a
  parallel save system). Acceptance: slot-metadata + save/load/continue
  bit-exact tests PASS.
- **A-4.3** Touch menus: tap row = select+confirm; hit-test row geometry
  constants shared between `Screens.drawMenu` and touch handler (one
  definition, two users — grep proves single source); rows ≥48 dp
  effective after scaling; gameplay overlay never covers menus; any-input
  (touch/key/gamepad) for splash skip / title advance / attract exit.
  Acceptance: hit-test unit tests at multiple viewport scales PASS;
  device feel `untested` until A-7.
- **A-4.4 COMMIT + D15.**

### A-5. WO-D4 — Attract mode (VM-1 FREEDOOM; LAP records OFFICIAL)

- **A-5.1** Record SNTC ticcmd stream completing demo level (watchable
  route: kills, door, exit) from scripted run; stream is a pack entry in
  manifest with seed/skill/final hash. Acceptance: headless replay of the
  exact stream reaches manifest final hash; hash recorded in ledger.
- **A-5.2** Host behavior: title idle 15 s → attract sim starts, `DEMO`
  overlay, one ticcmd/tic; stream end/level complete → title (re-arms);
  any input → title immediately, sim discarded. Acceptance: state-machine
  tests for idle→attract→exit (input and stream-end) PASS. Attract is
  our own recording — never described as D5 demo-sync.
- **A-5.3 COMMIT + D15.**

### A-6. WO-D5 — Settings persistence (VM-1)

- **A-6.1** Wire `saveSettings()` on every change (discovery: it exists,
  never called — verify by grep, record call sites before/after). Rows:
  music volume, SFX volume, display mode RETRO/HD640/HD960/NATIVE, skill
  default, touch opacity; live-apply; DataStore reload on start; version
  + pack hash visible in Settings/About. Acceptance: persistence
  round-trip test PASS; grep shows `saveSettings()` called from settings
  change path. Survive-restart proof is device leg A-7 (`untested` here).
- **A-6.2 COMMIT + D15.** Phase A headless exit gate: suite 0 failed,
  total ≥ 192 + new tests, anchor `5eefbb22` unchanged, corpus still
  honestly 0/8 (or live value from 0-06), tree clean after push.

### A-7. WO-D6 — Laptop compile + Moto acceptance (LAP + DEV; VM prepares)

VM prepares one batched checklist file for the laptop session (exact
commands below); LAP executes; DEV accepts; VM records. Laptop time is
the scarce resource — never send LAP a partial list.

- **A-7.1 (LAP)** Sync + build:
  ```bash
  git pull --ff-only && git rev-parse HEAD   # must equal ledger head
  ./gradlew test
  ./gradlew :app-android:assemblePersonalDebug
  ```
  Template → real `app-android/build.gradle.kts` conversion happens here
  if not already done (record the diff; it is a clone edit owned by
  whoever Glenn designates, pushed under §2.2). First-compile errors are
  expected (shell never compiled; Compose/DataStore drift is the known
  risk): fix loop = one error class at a time, re-run, log each fix in
  ledger. Same error after 3 distinct fix attempts = STOP with full log.
  Acceptance: both commands exit 0; APK path + size recorded.
- **A-7.2 (LAP)** Negative bake test: build personal flavor with vault
  property unset/incomplete ⇒ build fails naming the entry. Then complete
  vault ⇒ succeeds. Acceptance: both outputs logged verbatim. A personal
  build that succeeds without a vault = STOP (fail-closed broken).
- **A-7.3 (LAP)** APK hygiene:
  ```bash
  sha256sum <apk> ; ls -l <apk>
  unzip -l <apk> | grep -iE '\.wad|\.pk3|pack-manifest'   # expect manifest + baked entries only
  aapt2 dump permissions <apk>                            # expect NO INTERNET permission
  cd "$CLONE" && git status --porcelain                   # expect clean
  ```
  Dirty tree after build = build treated as failed (doc 02 §2.3) = STOP.
- **A-7.4 (LAP+DEV)** Install + acceptance on Moto G 5G (2025) primary:
  ```bash
  adb install -r <apk>
  adb shell am start -n dev.sovereign.ultradoom/<MainActivity class from manifest>
  ```
  Then doc 03 §7 checklist, every box, in order: icon/label → splash © →
  title <3 s cold, no picker/status column → touch-only five-item menu
  (+ gamepad/keyboard) → NEW GAME→skill→level start-to-exit→intermission
  → idle 15 s attract runs/completes, tap exits → SAVE in pause → kill →
  relaunch → LOAD exact restore; empty/no-game states explicit →
  SETTINGS live + survive restart, each display mode renders (frame
  budget noted) → QUIT exits to launcher, relaunch clean, Back per §4 →
  Home/resume no sim jump, rotation safe, audio-focus clean, 35 tics/s
  sustained 10 min, no catch-up spiral → airplane-mode full run →
  pack-corruption debug build: named fatal screen, no picker.
  Each box recorded PASS/FAIL with device model + Android version.
  Any FAIL = STOP for that box: log, fix under A-2…A-6 ownership, rebuild,
  re-run failed box + smoke (splash→title→menu→play). Never mark a box
  PASS from headless evidence.
- **A-7.5 (DEV)** BLU View 5 (B140DL) second: RETRO playable, touch menus
  usable, no OOM, save/load, quit. Acceptance: same checklist subset
  logged per doc 10 §4 P1. BLU B160V only at release candidates (P2).

### A-8. WO-D7 — Records (VM-1)

- **A-8.1** Update `docs/phase01/ANDROID-LAPTOP-LEG.md` to bake flow
  (supersedes SAF assumption), source-log row added, D15 with device
  results labeled verified/untested + APK size/SHA-256/pack hash,
  baked assets verified absent from git:
  ```bash
  cd "$CLONE" && git ls-files | grep -iE '\.(wad|pk3|apk|keystore|jks)$' ; echo "exit=$?"
  ```
  Acceptance: grep finds nothing (exit 1); docs match A-7 reality exactly.
- **A-8.2 COMMIT + push PR #11.** No merge (no CI — standing rule).
  **Tier 1 gate G1 PASS** only when A-7.4 all boxes PASS on Moto + D15
  filed. Claim allowed: "demo APK installed and accepted on Moto G."
  Claim still forbidden: demo-sync / byte-for-byte.

---

## 6. Phase B — Campaign bake, Tier 2 (doc 02 + 05 + 06; WO-07, WO-X4)

Starts only after G1 (Tier 1 accepted). Full campaign = more recipe rows
through the proven pipeline, never a rewrite. Chapter order locked:
E1→E2→E3→E4→SIGIL→SIGIL II→Doom II→No Rest for the Living→Plutonia→TNT→
Legacy of Rust; 21 Master Levels hidden branches off locked hosts (doc 05
placement table, incl. nested Bad Dream inside Express Elevator/TEETH);
modes Classic/Continuous/Power Fantasy; transition toll; director +
elites + NG+ per doc 06 with §3.14 defaults.

- **B-01 Laptop inventory (LAP, vault-only output).** Glenn's actual files:
  names, sizes, SHA-256, map markers per file (Master files usually MAP01;
  TEETH secret map verified per file), ambience tracks. Required coverage:
  Ultimate E1–E4, SIGIL, SIGIL II, Doom II, NRFTL, Plutonia, TNT, Legacy
  of Rust, 20 Master WAD files / 21 levels. Output stays in vault; only
  hashes + logical-ID coverage list reach VM/ledger. Missing coverage =
  STOP naming the logical ID; never substitute a different file silently.
- **B-02 Recipe completion (LAP writes vault recipe; VM-1 template).**
  Explicit assignment only — heuristic classification
  (`ImportWizard.chapterHint()`, known to misclassify NRFTL/Legacy/Master)
  is a hint at most, never the assignment. Branch entries carry base,
  host map, real in-file map marker. SIGIL/SIGIL II/NRFTL/Legacy map names
  from manifest (replace assumed `CampaignMaps.mapName()` names); Legacy
  two-episode table explicit (chapter select, finale, secret exits,
  music), not `mapCount=16` linear. Acceptance: validator (A-2.3) passes
  on full recipe; manifest covers 11 chapters + 21 branches + every
  expected map lump; manifest hash recorded.
- **B-03 Chapter/branch routing proof (VM-1, synthetic fixtures).**
  Load orders per doc 02 §3 (SIGIL/SIGIL II over Ultimate; NRFTL over
  Doom II; Plutonia/TNT own IWADs; Legacy over required base; Black Tower
  in Plutonia host context, Titan pair in TNT, TEETH in NRFTL context).
  Branch enter/exit returns to host-next with carryover; chapter-boundary
  swaps preserve carryover/director/mode/Hell Escalates. Acceptance:
  router + branch-resolver + boundary tests PASS; full 180-map headless
  smoke incl. Master branches PASS (doc 10 §3 gap closure).
- **B-04 Director/elites/NG+ wiring (VM-1).** Per docs 05 §5 + 06:
  points budget, anchor overlay data (maps unedited), hard fairness caps
  never tunable away, era pools + Hell Escalates, elite promotion (not
  new species), named elite per finale/branch with spawn guarantee +
  trophy tracking, NG+ weapons-carry. Profile-gated: `VANILLA_STRICT`
  inert (anchor + corpus unchanged), `SOVEREIGN_EXTENDED` active;
  deterministic: seed + decisions recorded, replay exact. Acceptance:
  replay-identical director test, inertness test (strict hash identical
  director on/off), fairness-cap tests PASS.
- **B-05 Dynamic music (VM-1; WO-X4).** Ambience deck = manifest entries;
  `MediaCodec`/`MediaExtractor` decode into same PCM mixer so −1.5 dBTP
  limiter in `AudioEngine.render()` governs crossfades; no `MediaPlayer`
  bypass. Intensity signal cosmetic-only, hysteresis + minimum dwell, no
  flapping; classic deck via `MusicCatalog` with per-chapter overrides.
  Acceptance: cosmetic proof — playsim hash identical audio on/off;
  limiter ceiling verified in test; device crossfade check in B-06.
- **B-06 Campaign device acceptance (LAP+DEV).** Signed personal build
  (§3.11; versionCode bumped, same applicationId + key). Checklist doc 02
  §4 runtime: fresh install → E1M1 zero prompts; every chapter enterable
  at first map; finale transitions cross every boundary with carryover
  per mode; every Master branch enter/exit round-trip incl. Bad Dream;
  undiscovered branches marked in chapter select after host chapter;
  SIGIL/NRFTL/Legacy map names + music verified; dynamic-music
  calm→combat→decay, pause/audio-focus clean; save/load across boundary
  and inside branch; old-pack save warns; update-over-install preserves
  saves; version + pack hash visible in Settings; airplane mode; no
  network permission. Sample per chapter group on Moto, P1 BLU run.
  Acceptance: every box PASS or STOP-logged; D15 per chapter group with
  APK size/SHA-256/pack hash.
- **B-07 COMMIT + D15** for code/docs only. **Tier 2 gate G2 PASS** when
  B-06 complete. Claim allowed: "full campaign bake playable on device."
  Still forbidden: demo-sync claim.

## 7. Phase C — D5 strict proof, Tier 3 (doc 04; WO-03)

Single-builder rounds, interleaved with A/B only between WOs. Corpus 8
demos, current 0/8, FULL 6977 baseline (or live 0-06 values). Commercial
demos exercised under clean-room rules, never committed.

### 7.1 Round protocol (repeat verbatim every round; one variable at a time)

- **C-01 Baseline first.** Re-run ladder (PLAYER_ONLY / WEAPON / WAKE /
  FULL) on unmodified head. Acceptance: numbers identical to last D15.
  Not identical = STOP (branch drifted; no candidate testing on a moved
  baseline).
- **C-02 Name the candidate in writing before code.** Round note in
  `docs/phase01/`: hypothesis, documented-behavior source (docs/black-box
  only — never banned source), exact form, predicted rung effect, kill
  criterion. No note = no code. Bundling two changes = STOP (rounds 7–8
  lesson).
- **C-03 Implement minimal form.** Playsim files named in round note only.
  Instrumentation must be ladder-identical modulo its new field, and
  `PLAYER_ONLY` must stay identical for non-movement candidates (any
  movement = instrumentation leaked = revert).
- **C-04 Judge by ladder, in order.** Headline rung first (per round
  note), then WAKE/FULL as falsification. Keep only if: non-mixed
  improvement, or documented form with neutral ladder. Mixed WAKE, FULL
  regression, anchor move without written supersession, or suite failure
  ⇒ **revert the candidate completely**, record falsification with numbers
  (a falsified round is a successful round; it is reported, not hidden).
  Oracle-fitting (tuning to corpus instead of documented behavior) is
  forbidden even if FULL improves (round 15 corner-sample precedent).
- **C-05 Suite + anchor + banned-symbol scan.** Full suite 0 failed,
  total never decreases; E1M1 anchor `5eefbb22` or written supersession;
  clean-room scan 0 banned symbols; source log updated.
- **C-06 D15 + round report + COMMIT + push PR #11.** Report states:
  candidate, verdict (kept/falsified/reverted/parked), ladder before/
  after per rung, corpus n/8, next named front. Parked candidates list
  their exact retest condition (e.g. symmetric thing-overlap: retest only
  with a compensating candidate, never bundled speculatively).
- **C-07 Stop conditions specific to D5:** candidate needs banned source
  to resolve ⇒ STOP, Glenn decision. Plateau with candidates exhausted ⇒
  STOP and flag corpus-expansion decision (§3.13); never relax the bar,
  never soften 0/8 in any report.

### 7.2 Next named front (from doc 04 §7, if A-1.2 confirms it is next)

Weapon aim form, E2M4 first (WEAPON rung: 157 shots, 0 kills). Sequence,
one variable at a time, C-01…C-06 around each: (1) G-trigger shootable
reachability on clean miss / distance cap on thing-hit activation;
(2) autoaim slope wall occlusion; (3) thing-vs-wall entry-distance
ordering `along − sqrt(radius² − lateral²)`; (4) thing max-range cap
`along ≤ 2048`. Damage-draw-order candidate stays parked behind 1–4.
Honest limit recorded in round note: aim alone cannot explain
PLAYER_ONLY use misses; round tests second-divergence vs same-root.
**Tier 3 gate G3 PASS** only at corpus 8/8 sync to completion with
per-tic hash proof, or Glenn re-scopes D5 in writing. Until then every
report says `corpus 0/8` (or live n/8) verbatim.

## 8. Phase D — CI, license, merge (doc 10 §5–§7; WO-04/05/06/08/09)

- **D-01 Prepare `ci.yml` (VM-1, workspace file, not committed to
  `.github/workflows/`).** Content per doc 10 §5: `jvm` job (`./gradlew
  test`, corpusCheck non-regression, D15 checker, clean-room lint) +
  `android` job (`assemblePublicDebug`; sovereign flavor Phase 2).
  Personal flavor NEVER builds in CI; CI asserts personal assets absent.
  No secrets, no signing keys. Acceptance: file + exact paste instructions
  handed to Glenn; ledger notes HOLD §3.9.
- **D-02 Glenn places `ci.yml`** via browser/laptop (GLENN/LAP). Executor
  never attempts workflow-path writes. Acceptance: file visible on repo
  via `gh api repos/GhostMan612/sovereign-nodes-engine/contents/.github/workflows/ci.yml`
  (read-only check).
- **D-03 First-green fix loop (VM-1).** Expect failures (`./gradlew test`
  unproven outside VM JUnit route; Android shell). One failure class at a
  time, C-04-style discipline, D15 per merge candidate. Acceptance: both
  jobs green **on PR #11 head SHA** (`gh pr checks 11`), test-count floor
  held, corpus non-regression job green.
- **D-04 License package (GLENN picks; VM-1 lands).** Default prepared
  package: MPL-2.0 engine (`engine-core/vanilla/ext`, SPDX headers) +
  `TRADEMARKS.md` + `CONTENT-LICENSE.md` + DCO in CONTRIBUTING (doc 10
  §6). Nothing applied before Glenn's pick; no external PR merges before
  this lands. Acceptance: files on branch, headers present
  (`grep -rL "SPDX-License-Identifier" engine-core/src --include='*.kt'`
  empty or exceptions listed), COMMIT + D15.
- **D-05 Merge PR #11 (+ #12 handbooks) — standing rule, exact sequence:**
  ```bash
  gh pr view 11 --json isDraft,mergeable,mergeStateStatus,headRefOid
  gh pr checks 11        # all green, on that headRefOid
  ```
  Only if green + MERGEABLE/CLEAN (or Glenn named no-CI exception for
  #11): mark ready if draft (`gh pr ready 11`), squash-merge
  (`gh pr merge 11 --squash` — raw REST merge endpoint is known-broken on
  this token; do not use it), **confirm merge succeeded as a separate
  step** (`gh pr view 11 --json state,mergedAt`), and only then prune
  branch as another separate step. Never chain delete after merge.
  Red/conflicted = stays open, STOP-report. Handbook PRs merge
  sequentially with cumulative index + rebase between (add/add collision
  rule); ZDoom set never placed.
- **D-06 Public flavor (only after D-04 + D-05; WO-08).** Freedoom bake +
  one-time import wizard, store-safe identity, no Doom branding, Freedoom
  notices in APK, import tested Moto + BLU, attorney review before Play.
  Until Glenn explicitly starts D-06, it does not exist; personal build
  keeps zero BYO surface.
- **Gate G4 PASS** = license on main + CI green on main.

## 9. Phase E — Brother handoff + claim table

- **E-01** Signed release APK (LAP, vault keystore, §3.11), versionCode
  bumped, © holder line confirmed by Glenn (§3.2 HOLD clears), pack hash
  + version communicated alongside. Direct private transfer only — never
  Drive/Play/public link/shared folder.
- **E-02** Update-over-install proof on both phones: install over prior
  build, saves preserved, Settings version + pack hash match on both.
  Acceptance logged in D15; keystore backup is Glenn's deliberate vault
  decision (loss = uninstall/reinstall + save loss — stated to Glenn
  once, in writing, before first handoff).
- **E-03** Drive archive refresh only if Glenn orders it (§3.16):
  all-refs bundle + head zip + docs zip + README-HANDOFF, download-back
  SHA-256 verified, stale-head note updated. Personal pack/APK/keystore
  never enter Drive.

### Claim table (use these sentences, no stronger ones)

| Gate | Allowed claim | Forbidden until |
|---|---|---|
| Headless green | "Built and unit-tested on VM (n/n)" | "compiled on Android" → A-7.1 |
| G1 | "Demo APK installed and accepted on Moto G" | "campaign playable" → G2 |
| G2 | "Full campaign bake playable on device" | "demo-sync / byte-for-byte" → G3 |
| G3 | "D5 corpus 8/8, byte-for-byte ID24 strict proof" | "shippable/public" → G4 + Glenn sign-off |
| G4 | "Licensed, CI green, mergeable under standing rule" | Play/public release → D-06 + attorney review |

## 10. Phase-2 entry gate check (doc 09 §1) — then STOP

Check G1 (A-8.2) + G2 (B-07) + G3 (§7) + G4 (§8) evidence in ledger/D15
files. All four PASS (or G3 re-scoped by Glenn in writing) ⇒ report
"Phase 2 entry gate met" with evidence links and STOP: Sovereign Nodes
content work (WO-10…16, bundle contract, `tools-sovereign`, roster,
findings export) requires its own Glenn go-ahead and playbook; specs/
schema drafts by VM-S are the only pre-gate Phase-2 activity allowed, and
they touch no clone code. Any gate not PASS ⇒ report which gate, its
evidence gap, and the next step ID in this playbook that closes it.
Sealed/living-person data rules (doc 09) are never tested "just to see."

---

## 11. Quick index: step → blueprint → WO

| Steps | Blueprint | WO (doc 11) | Owner | Gate |
|---|---|---|---|---|
| 0-01…0-07 | 11 §1, §5 | — | VM-1 | session start |
| A-1 | 04 §7, 11 Phase A | WO-01/02 | VM-1/GLENN | clone free |
| A-2 | 02 §2–§3, 03 §6.1 | WO-D1 | VM-1/LAP | bake fail-closed |
| A-3 | 03 §5 | WO-D2 | VM-1/VM-S | identity |
| A-4 | 03 §3–§4 | WO-D3 | VM-1 | menus |
| A-5 | 03 §1.7 | WO-D4 | VM-1/LAP | attract |
| A-6 | 03 §1.9 | WO-D5 | VM-1 | settings |
| A-7 | 03 §7, 10 §4 | WO-D6 | LAP/DEV | device |
| A-8 | 10 §2 | WO-D7 | VM-1 | **G1** |
| B-01…B-07 | 02, 05, 06 | WO-07/X4 | VM-1/LAP/DEV | **G2** |
| C-01…C-07 | 04 §5–§7 | WO-03 | VM-1 | **G3** at 8/8 |
| D-01…D-06 | 10 §5–§7 | WO-04/05/06/08/09 | GLENN/VM-1/LAP | **G4** |
| E-01…E-03 | 02 §1, §2.4 | — | LAP/DEV/GLENN | handoff |
| §10 check | 09 §1 | WO-10…16 gate | VM-1 report | Phase 2 |

**Final executor reminder:** PASS evidence in the ledger, or it did not
happen. STOP beats guessing, every time. Corpus is 0/8 until the corpus
says otherwise.
