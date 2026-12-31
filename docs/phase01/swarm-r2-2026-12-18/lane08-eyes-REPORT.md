# Lane08 Eyes — stuck false-positive fix + MISSING_UPPER assessment (Round 2 salvage)

Base: PR #11 head `31b1fb9` (suite 263/263, anchor `5eefbb22`), shared clone read-only, untouched
(`git status` clean, HEAD still `31b1fb9` at finish). No Drive, no git writes, no payload/BYO work.

Deliverable: `eyes-stuck.patch` (114 lines, sha256
`363048e914b142dee747c1cffcb9960982939d44ee069f635e4981decbad91f4`),
`git apply --check` clean against base. Touches only
`tools-wad/.../tools/Eyes.kt` (StuckDetector) + `EyesTest.kt` (one new test).
Salvage verdict: prior errored run's patch/probe/tests were intact and correct;
`before/` files byte-match base, `after/` = base + patch. Kept as-is, re-verified below.

## Root cause (verified by reading base code)

`StuckDetector.feed` recorded **every** tic into history and only checked
`moving` on the firing tic. `EyesRecorder` defines moving = forward/side != 0,
so wait/turn-panorama/use tics are non-moving but still filled the 70-tic
window. First forward tic after a >=70-tic idle stretch compared displacement
against the pre-idle position (~0) and fired STUCK immediately — the 7/7
lane10 audit false positives (tic 156 after wait+pano, tic 263 after use+wait).

## Fix

Stuck evidence is now 70 **consecutive** tics of commanded movement:

- Any non-moving tic clears history and returns false.
- Any break in the per-tic feed sequence (`tic != last+1`: pause, restart,
  sparse caller, EyesRecorder's dead/levelComplete short-circuit skipping
  `feed`) clears history.
- Window/cooldown/displacement logic otherwise unchanged; continuous
  stuck still fires at tic 70 and re-fires after cooldown (tic 140).

New regression test `stuck detector window does not span idle or turn tics`
covers: exact 7/7 script shape (idle 0..155, forward 156..225, use+wait
226..262, forward 263..332, zero events), idle-then-genuinely-stuck fires
only at start+70, one idle tic mid-run restarts window, feed gap restarts.

## Verification

- VERIFIED: extract harness (`tests/make_harness.py` pulls the actual
  `StuckDetector` class text from `before/`/`after/` Eyes.kt, same assertions
  as the new + existing stuck tests): **before FAILS** with
  `AssertionError: fwd 156` (exact reported false positive), **after
  HARNESS_PASS** (continuous fire 70/140, regression zero events,
  stuck-after-idle 226, interrupted 141, gapped 570).
- VERIFIED: patch applies clean to `31b1fb9`; before/after diff == patch.
- UNTESTED here: full `EyesTest` compile + suite 263+1. Isolated full-source
  compile (`tests/run-isolated.sh`) was started and killed after ~7 min with
  VM load ~22 (12 lanes compiling on 1.5 CPU); extract harness substituted.
  Integrator must run full suite on merge; expected 264/264, anchor unchanged
  (diagnostic-only code, no sim/render path touched).
- ASSUMED: lane10's 7/7 walks used the wait35+pano120 script shape encoded in
  the test (from prior lane's test comments); not re-walked on a real WAD here.

## MISSING_UPPER assessment (probe/ aggregates, no payload dumped)

Audit rule (Eyes.kt LinedefAudit): two-sided line, opening > 0, neighbour
ceiling lower than own, own upper texture `-`, neither ceiling sky.
Two findings probed; verdicts differ:

1. **E1M2 line 134 — benign / unreachable viewpoint.** Finding is on the back
   side (sector 28, floor 56 ceil 120, light 255, type 8; front sector 27
   ceil 96 carries a present upper). The missing strip is only visible from
   inside sector 28, whose sole two-sided entry is line 134 itself:
   opening 40u (< 56u player height), step-in 32u (> 24u max step); all other
   bounding lines one-sided. Player can never stand there, so the strip never
   renders. Audit false-positive class: no reachability check.
2. **E1M4 line 693 — real, visible map-data omission.** Back sector 82
   (floor 128 ceil 216) vs front sector 108 (floor 136 ceil 200): 16u ceiling
   step, upper `-` on both sides. Sector 82 is player-reachable (line 739
   opening 72 step-in 0; line 436/693 opening 64 step-in -8), so looking back
   across 693 the 16u strip has no texture. Renderer behaviour (verified in
   Renderer.kt): `-` upper => `upperTex=null`, strip drawn as nothing, never
   checker; framebuffer cleared to palette 0 each frame, so it shows as a
   flat black strip (vanilla would HOM). Faithful rendering of authored data,
   not an engine bug; do not invent a texture.

Recommendation: keep audit as-is (suspects, not verdicts, per its own doc).
Optional future refinement, NOT in this patch: split MISSING_UPPER by
viewpoint-sector reachability (player-height opening + step graph) so
E1M2:134-class findings downgrade to info while E1M4:693-class stay flagged.
That needs a sector-graph pass + synthetic-map tests; scope it separately.

## Files

- `eyes-stuck.patch` — deliverable
- `before/`, `after/` — base and patched Eyes.kt/EyesTest.kt
- `probe/missing-upper.txt`, `probe/sector-access.txt` (+ probe scripts) — aggregates only
- `tests/run-harness.sh`, `tests/make_harness.py`, `tests/harness-{before,after}.kt` — verification
- `tests/run-isolated.sh` — full EyesTest compile route for integrator/less-loaded VM
