# D5 Round 31 — Player-Path Exactness (16 Dec 2026)

Glenn authorized 16 Dec 2026 "Continue D5 round 31: player-path
exactness" on the prepared plan
(`~/workspace/proactivity/doom-d5-round31-2026-12-16/`).
Single-builder. Clean-room documentation/black-box only; no
Doom/Boom/MBF/OPL source consulted. Freedoom 0.13.0
workspace-only; no WAD/demo data committed. No Drive refresh.
Starting head `d12975b` (round 30), draft PR #11.

Thesis (round 26): 6/8 demos first miss a use in PLAYER_ONLY —
player path drift upstream of every monster/RNG consumer tested
rounds 19–30. Round 31 hunts that drift, judged PLAYER_ONLY
first (sectors/stuck/items, no demo regressing), WAKE/FULL only
for a surviving form. Mixed = falsified, revert.

Baseline reproduced before edits: PLAYER_ONLY sectors 198,
stuck 1004, items 70 (per demo sectors 11/30/51/13/26/44/10/13);
FULL spot deaths E1M6 739, E2M4 253 matching round 30
(eight-death 6977, WAKE 40/163/1490/95 from round 30 baseline).
E1M1 anchor `5eefbb22…` unchanged.

## Movement-constant audit (plan step 1, no code change)

Verified exact against allowed documentation, already in code
(D5 audit): thrust 2048 raw/unit, friction 0xE800 after move,
no air thrust, stop speed 1/16, momentum cap 30/axis, demo
angleturn byte <<24, 8192 fine-angle trig at interval midpoint.
Diagonal thrust is NOT normalized (documented straferunning
speeds SR40/SR50 depend on it). No constant lever survived
audit; experiments below are form/order levers.

## Experiments (PLAYER_ONLY judged, all reverted)

1. **Axis fallback before slide**: stuck 1391 after 7 demos
   (baseline total 1004), sectors 184/7 demos, items 58.
   Falsified; slide-first stands.
2. **Slide keeps original momentum** (position tangential,
   momentum unchanged): stuck 1031 after 4 demos, sectors
   79/4. Falsified; tangential momentum stands.
3. **Step-up timing** (`updateVertical` right after
   friction/stop, before use/things, instead of end of tic):
   PLAYER_ONLY byte-identical to baseline 198/1004/70.
   Timing is not the drift; standing order kept.
4. **Use-ray thing-absorb** (solid thing on ray within 64
   absorbs before first special): PLAYER_ONLY identical
   198/1004/70. Use ordering vs things is not the drift.
5. **First-blocking slide line** (blockmap order instead of
   nearest blocking linedef): sectors 198→199, items 70→73,
   stuck 1004→1033. Mixed; falsified. Nearest-line stands.
   Signal: E2M4 sectors 30→42, MAP10 sectors 44→26.
6. **Thing push-out** (destination clamped outside overlapping
   solid-thing bbox, smaller-penetration axis, after slide):
   sectors 198→236, items 70→86, stuck 1004→1087. Mixed —
   sectors/items strongly up, stuck up — falsified per rule,
   strongest player-path signal since round 15. Per demo
   sectors E2M4 30→65, E4M6 13→25, MAP22 10→14, MAP10
   44→27 regressed. Recorded signal only; a documented-basis
   pairing (e.g. push-out only when thing is sole blocker, or
   with symmetric overlap) is a future candidate, not kept
   on mixed evidence.

No form survived PLAYER_ONLY clean, so WAKE/FULL and the
paired active-draw retest (plan step 6) were not run on
experiment variants. Kept: `--rung=<name>` CLI filter in
tools-wad demo (diagnostic, default ladder unchanged),
experiment record comments, constant-audit + source-log rows.
No behavior change kept.

## Verification

- Suite 199/199 (core 152, vanilla 34, ext 8, tools 5),
  manual kotlinc + JUnit Platform Console, TMPDIR in
  workspace. Gradle test remains laptop/CI leg.
- Final PLAYER_ONLY identical baseline; FULL/WAKE final-state
  verification in QA record. Corpus 0/8, ladder 6977,
  E1M1 anchor unchanged `5eefbb22…`.
- Report this file; QA
  `docs/qa/runs/2026-12-16_d5round31.json`. No
  WAD/demo/commercial data committed. Runtime/VM restart
  interrupted one experiment build; rerun clean.

## Honest corpus verdict: still NOT passing (0/8 complete)

Strict D5 still gates v1.0. Round 31 closes slide
order/momentum, step-up timing, and use-ray ordering as
single levers; thing push-out is a mixed signal worth a
documented pairing test. Next impact candidates: push-out
sole-blocker form, paired documented forms, or pause D5
for license/demo laptop leg — Glenn's call.

Rollback: revert this commit on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no
merge, no CI, main untouched).
