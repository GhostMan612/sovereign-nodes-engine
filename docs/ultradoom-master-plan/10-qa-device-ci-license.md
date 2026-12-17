# 10 — QA (D15), Device Matrix, CI, and License

**Date:** 15 Dec 2026 · **Status:** Blueprint
**Repo:** `GhostMan612/sovereign-nodes-engine` — main has **no license, no CI**;
all Phase 01 work sits on draft PR #11 (head `36a436c` at round 27, 192/192
tests via JUnit Console on VM; Android shell code-complete, **never compiled**).
Handbook pack is draft PR #12. Standing merge rule: merge only after CI green
on the PR head **and** MERGEABLE/CLEAN; drafts marked ready first; squash;
prune branch only after merge confirmed, never chained; red stays open; no-CI
repos merge nothing except on Glenn's explicit named exception.

---

## 1. QA principles

1. **Label every claim** verified / assumed / untested, with exact path, ref,
   and command to repeat the check. Unsupported confidence is a defect.
2. **The corpus is the contract.** D5 strict demo-sync (Glenn's call, 14 Dec,
   against the documented-approx recommendation) is 0/8 today. Until 8/8,
   every report says so. E1M1 completion hash `5eefbb22` (tic 1244, HP100,
   replay match) is the current regression anchor; superseded hashes are named
   as superseded, never silently replaced.
3. **Falsification discipline** (proven rounds 19–27): a candidate change that
   regresses the ladder (eight-death total 6977) or mixes WAKE is reverted,
   however good it looks on one demo. Oracle-only variants are rejected.
4. **Headless ≠ device.** VM-green tests prove logic; only Moto/BLU runs prove
   the APK. Reports never blur the two.

## 2. QA D15 — one JSON per run

Locked rule (Glenn, 6 Dec 2026): **one JSON file per run** at
`docs/qa/runs/<date>_<sha>.json`; status ∈ `pass | fail | flaky | quarantined`.
No accumulating `device_results.json` (the v1.2 handbook shape D15 overruled).
A run file naming a branch SHA instead of the attested head is unattested.

Required fields (v1.2 M15 fields adopted verbatim; extensions below are
additive and must not invent new status values):

```json
{
  "date": "2026-12-15",
  "sha": "<full head sha attested>",
  "branch": "feat/phase01-m0-kotlin-doom-scaffold",
  "status": "pass",
  "suite": { "total": 192, "passed": 192, "failed": 0, "skipped": 0 },
  "corpus": { "d5Synced": 0, "d5Total": 8, "eightDeathTotal": 6977,
              "e1m1Hash": "5eefbb22", "e1m1Tic": 1244 },
  "devices": [
    { "model": "moto g - 2025", "android": "16/API 36",
      "result": "untested", "apkSha256": null, "notes": "" }
  ],
  "claims": [
    { "claim": "attract replay hash equals manifest",
      "label": "verified|assumed|untested", "evidence": "<path/command>" }
  ],
  "runner": "vm-junit-console | laptop-gradle | device-adb | ci",
  "artifacts": ["<paths to logs, golden frames, apk>"]
}
```

Rules: every merge candidate ships a D15 file; every device acceptance ships
one; `flaky` requires a linked issue/round note, `quarantined` requires a
named owner and expiry. CI (when it exists) fails if a PR touches playsim
without a new D15 file or if any status value is outside the enum.

## 3. Test layers (what exists, what Phase 2 adds)

| Layer | Exists today (verified) | Gaps / additions |
|---|---|---|
| Unit/integration (JUnit) | 192 tests M0–M12 + D5 rounds; run via JUnit Console (VM `./gradlew test` broken in sandbox) | Restore `./gradlew test` on laptop + CI; test-count floor gate (never merge a drop) |
| Determinism/replay | Ticcmd record/replay bit-exact (M2); SNSV save/load/continue bit-exact; director replay-identical; audio cosmetic proof (hash identical audio on/off) | Attract-stream replay vs manifest; Sovereign bundle-compile golden hash; save-migration tests per SNSV version |
| D5 corpus | Harness + isolation ladder (PLAYER_ONLY/WAKE/FULL), first-divergence trace (round 26) | 0/8 → 8/8 is the v1.0 gate; round 28 weapon-aim plan prepared; single-builder rounds (Glenn, 15 Dec) |
| Golden frames | M1 start views (Freedoom E1M1/E1M2/MAP01/MAP07/MAP15), RETRO 320 unchanged through M11 display modes | Per-display-mode goldens (HD640/HD960/NATIVE); Sovereign hub/roster goldens (original art only) |
| Fuzz/property | BLOCKMAP collision 10k-input fuzz never escapes (M2); WAD parser typed errors on truncation/overlap | Bundle-validator fuzz (sealed-leak mutations); DEHACKED/UMAPINFO parser fuzz; save-file corruption fuzz |
| Campaign smoke | 11 chapters headless (M12), regression wall, clean-room audit pass | Full 180-map smoke incl. Master branches; per-chapter device smoke (sampled) |
| Clean-room lint | Handbook pack lint 0 banned symbols; per-module source log | CI lint: no banned-source identifiers, no WAD bytes in git, no commercial asset hashes |
| Performance | 0.16 ms/tic at 120 things (M3, VM) | Device frame budgets per display mode (§4); thermal soak on Moto (M1b-style: sustained run, abort thresholds) |

## 4. Device matrix — Moto / BLU

Glenn's test devices: **Moto G 5G (2025, Android 16/API 36, Dimensity 6300
MT6835, ~3.8 GB RAM)** — primary; **BLU View 5 / B140DL** — secondary;
**BLU B160V** — tertiary (Vision-Engine device truth 17/17 there, 11 Dec).
Laptop: Dell Latitude 5400 (i5 8th Gen, 16 GB), Windows 11 + WSL2 Ubuntu 24.04.

| Tier | Device | Role | Cadence |
|---|---|---|---|
| P0 | Moto G 5G 2025 | Every APK acceptance; demo APK WO-D6; Phase 2 chapter acceptance | Every build Glenn installs |
| P1 | BLU View 5 (B140DL) | Low-end floor: RETRO mode, touch-only menus, memory pressure | Every milestone / release candidate |
| P2 | BLU B160V | Regression spot-check, oldest-Android behavior | Release candidates only |

Acceptance checklist (extends WO-D6; all items labeled verified/untested in
the D15 file, per device):

- [ ] Cold start to title < 3 s (Moto), no picker, no dead buttons, touch-only
      menu traversal; gamepad + keyboard also drive menus.
- [ ] 35 tics/sec sustained 10 min; frame time per display mode recorded;
      no catch-up spiral (accumulator max 4); thermal state noted.
- [ ] Save → kill → relaunch → load restores exact state; settings persist.
- [ ] Pause/resume, rotation, audio-focus loss/gain: no sim jump, no crash.
- [ ] Airplane-mode full run (offline proof); no INTERNET permission in
      manifest for sovereign/personal flavors (verify with `aapt2 dump`).
- [ ] APK size + sha256 recorded; install-over-previous-version preserves saves.
- [ ] BLU floor: RETRO playable, no OOM on largest campaign map, touch targets
      usable at BLU resolution/density.

Device legs are **laptop/Glenn legs** — the VM has no Android SDK and no
devices. VM work prepares the checklist, the D15 template, and the exact
commands; it never claims device results.

## 5. CI — design (lands only via Glenn)

**Blocker, stated plainly:** the GitHub token available to Phoenix lacks
`workflow` scope; `.github/workflows/*` edits need Glenn's browser/laptop or a
workflow-scoped token. CI is therefore a Glenn-lands-it item with a
Phoenix-prepared file. Until CI exists, the merge rule means PR #11/#12 stay
draft/open except on Glenn's explicit no-CI exception naming the PRs.

Prepared workflow (single file, `ci.yml`, to be placed by Glenn):

```yaml
name: ci
on: [pull_request, push]
jobs:
  jvm:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with: { distribution: temurin, java-version: 21 }
      - run: ./gradlew test            # engine-core/vanilla/ext/tools
      - run: ./gradlew :tools-wad:corpusCheck   # D5 ladder, non-regression
      - run: python3 tools/qa/check_d15.py      # schema + status enum + sha
      - run: python3 tools/qa/cleanroom_lint.py # banned symbols, WAD bytes
  android:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with: { distribution: temurin, java-version: 21 }
      - run: ./gradlew :app-android:assemblePublicDebug
      - run: ./gradlew :app-android:assembleSovereignDebug   # Phase 2
      # personal flavor NEVER builds in CI: baked WADs are laptop-only.
      # CI asserts personal assets dir is empty/absent in the repo.
```

Gates: both jobs green on PR head + MERGEABLE/CLEAN → auto-merge authorized
(standing rule, squash, prune after confirm). Corpus job fails on ladder
regression or E1M1 hash change without a D15 file explaining the supersession.
Test-count floor: suite total may not decrease. No secrets in CI; no signing
keys in repo (release signing is a laptop/Glenn step, §7).

Rollout order: (1) Glenn places `ci.yml` via browser; (2) first run on PR #11
head — expect failures (`./gradlew test` path unproven outside VM JUnit
Console route; Android shell never compiled); (3) fix loop is a named WO
(doc 11 WO-04), single-builder; (4) only then mark PR #11 ready and merge
under the standing rule.

## 6. License — options and recommendation

Full research: `~/workspace/your_files/lane-b-licensing-options-2026-12-15.md`
(15 Dec, not legal advice). Glenn has not chosen; he said he does not know the
differences, so this section is the decision brief. **Nothing is applied until
Glenn picks.**

| Option | Fork can close engine changes? | Commercial Sovereign game? | Play practicality | Verdict |
|---|---|---|---|---|
| No license (current) | No legal reuse | Glenn only | Glenn's own code OK | Temporary holding state only; do not ship v1.0 public |
| MIT | Yes | Yes | Easy | Gift-to-ecosystem; weakest patent/trademark structure |
| Apache-2.0 | Yes | Yes | Easy | Best permissive; adoption-first |
| **MPL-2.0 (recommended)** | No, for MPL files | Yes — new files/modules can be proprietary | Good; no LGPL relinking pain | **Best balance:** engine improvements return, Sovereign game layer stays Glenn's |
| LGPL-3.0 | No, for library | Yes with relink duties | Awkward on Android/AAB | Inferior to MPL here |
| GPLv3 (+CLA) | No, whole program | Only GPL or dual-licensed | Source duties on distribution | Reciprocity-first; matches Tagger precedent; CLA required from first external contribution |
| AGPLv3 | No + network trigger | Same GPL problem | Deterrent | Not for local Android engine; revisit only for a hosted service |
| PolyForm Noncommercial | Noncommercial only | Glenn as owner; others blocked | Source-available, not open source | Control-first; matches Light Crusader instinct; adoption cost |
| Dual (public + commercial) | Depends | Yes, sells exceptions | Good if rights clean | Powerful; needs CLA/ownership discipline from day one |

**Recommended package (one tap):**

1. **Engine code** (`engine-core`, `engine-vanilla`, `engine-ext`): MPL-2.0,
   SPDX headers per file.
2. **Names:** `TRADEMARKS.md` reserving Sovereign Nodes Engine / Sovereign
   Nodes / UltraDooM / MegaDooM; forks must not imply endorsement; public
   Play/GitHub name is Sovereign Nodes Engine; UltraDooM/MegaDooM remain
   personal-build names absent legal review.
3. **Content/data:** `CONTENT-LICENSE.md` — code license grants no rights in
   any IWAD/PWAD/map/art/music; no commercial game data included or
   distributed; Freedoom notices preserved (modified BSD); Sovereign content,
   art, writing, and genealogy data licensed/reserved separately by Glenn.
4. **Contributions:** DCO sign-off now; broad CLA only if Glenn wants future
   dual-license power (decide before first external PR merges — retrofitting
   is the expensive path).
5. **Personal flavor:** Glenn's WADs baked on his laptop only, never repo,
   never Play, never shared; enforced by `.gitignore` + CI asset check (§5).

Tap-ready alternatives: **adoption-first** = Apache-2.0 + same package;
**reciprocity-first** = GPLv3 + CLA + Play source-release process;
**control-first** = PolyForm Noncommercial 1.0.0 + CLA, called source-available,
never open source. Before public Play launch or commercial Sovereign release,
the chosen package gets attorney review — flagged, not improvised.

## 7. Release gates

| Release | Gates (all must pass) |
|---|---|
| Demo APK (personal) | WO-D6 Moto checklist; D15 file; baked assets absent from git (verified); version `0.1.0-demo` |
| Campaign APK (personal) | Demo gates + full bake manifest hashes; BLU P1 run; attract per chapter group |
| Public flavor (Freedoom/import) | License landed; CI green; Freedoom notices in APK; no Doom branding in listing/icon; import wizard tested; attorney review if Play |
| Sovereign standalone | Doc 09 P2-M6; original art/audio audit; sealed-data audit (no living names in bundle/APK); device matrix P0+P1; D15 complete |
| Engine v1.0 (repo) | D5 corpus 8/8 (or Glenn re-scopes D5 in writing); CI green on main; license + trademarks + content files; handbooks placed; source log complete |

Signing: debug APK fine for demo; brother handoff / any shared build needs
signed release + version-bump discipline, keystore held by Glenn on laptop,
never in repo/CI secrets without his explicit call.

## 8. Decisions owed by Glenn

1. License package (§6) — blocks public release and external contributions,
   not personal demo. *Default if silent: keep no-license holding state;
   Phoenix re-flags once at campaign-APK gate.*
2. Place `ci.yml` (browser/laptop) or grant workflow-scoped route.
   *Default: Phoenix prepares file + exact paste instructions; Glenn places.*
3. DCO vs CLA (§6.4) — decide with license. *Default: DCO.*
4. Release signing/keystore custody. *Default: Glenn laptop only.*
