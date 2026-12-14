# D5 Verification — demo corpus harness + constant audit

Date: 14 Dec 2026. Glenn D5 decision: **strict demo-sync corpus
before v1.0** (against the documented-approximation recommendation).
Branch `feat/phase01-m0-kotlin-doom-scaffold`, PR #11, base head
`9500c0d` (M12 Lane A, 155/155).

## Built

- `sim/Demo.kt` — vanilla demo codec: 13-byte post-1.2 header
  (version/skill/episode/map/deathmatch/respawn/fast/nomonsters/
  console player/players present) and 7-byte pre-1.4 header;
  4 bytes/player/tic (forward, side, angleturn byte, buttons);
  weapon index 0–7 (slot 8 = SSG); special pause/save events
  preserved; 0x80 quit byte; trailing-byte count; typed errors
  (unknown header — Boom/MBF extended demos rejected as out of
  vanilla scope — truncated tic, no players). Encode for
  single-player version-109 demos.
- `DemoCorpus` harness — VANILLA_STRICT run, state-hash checkpoints
  every 35 tics, completion/death verdict, first-divergent-
  checkpoint localization against expected checkpoints.
- `tools-wad demo <wad> [DEMO1...]` CLI.
- `sim/ConstantAudit.kt` + `docs/phase01/D5-CONSTANT-AUDIT.md` —
  29 entries: current/documented/source/confidence/status.

## Exact-constant fixes (documented values)

Thrust 2294→**2048** raw/unit; order friction-before-move →
**thrust→move→friction**; air thrust 1/8 → **none**; stop speed
**1/16 u/tic** added; side clamp 40→**50** (SR50); turn
×119305 approx → **demo byte <<24 / exact 2³²/36000**; RNG
Numerical-Recipes LCG → **documented 256-byte table generated
from the documented LCG** (134775813/+1 mod 2²⁴, seed 1, high
byte; first entries 0, 8, 109, 220, 222, 241, 149, 107, 75, 248
match documented values), advance-then-read, reset index 0,
byte-modulo dice. Friction 0xE800 was already exact. Terminal
speeds now derived: run ≈16.7, walk ≈8.3 u/tic (tested by
displacement/tic).

## ⚠️ Regression hashes changed deliberately

The exact-constant fixes move every playsim hash. Loudly, as
instructed:

| Record | Before (M3–M12) | After D5 |
|---|---|---|
| Freedoom E1M1 completion | `c74e56cd…` tic 1255 HP 79 kills 5/17 | **`8e14ac79…` tic 1309 HP 73 kills 5/17, levelComplete** |
| Save/load/continue | `ea36b2c3…` | **`c97dbb69…` match=true** |
| Intermission | 29%/12%/0% 35s | 29%/12%/0% 37s |

Replay match and CAMPAIGN_OK hold. Frame hashes (rendering) are
unaffected in principle; state/save/audio-run hashes recorded
before D5 are superseded and must be re-baselined wherever cited.

## Verified

- **162/162 tests** (core 116, vanilla 33, ext 8, tools 5; was
  155; +7 DemoTest), manual kotlinc + JUnit Console. Note: test
  runs without `-Djava.io.tmpdir` pointed at the workspace fail
  spuriously on this VM (/tmp full); with it, clean twice.
- Synthetic round-trip: SNTC → demo → replay **hash equal**
  (350 tics, corridor fixture, turn values on the demo grid);
  divergence localization exact (corrupted checkpoint 3 reported).
- Demo codec: 13/7-byte headers, SR50 side, weapon slot 8,
  pause/save events, typed errors, 500-case fuzz no throws.
- RNG sequence/wrap/dice-shape tests; terminal-speed tests;
  constant-audit completeness test.
- Banned-symbol scan 0. No WAD/demo data committed; Freedoom
  workspace-only.

## Freedoom attract demos — corpus does NOT pass yet

`tools-wad demo` on Freedoom 0.13.0 (workspace-only), all 8 DEMO
lumps decode (version 109) and run to their final tic; **none
completes; the console player dies in every one**:

| Lump | Map | Skill | Players | Tics | Kills | Verdict |
|---|---|---|---|---|---|---|
| freedoom1 DEMO1 | E1M6 | 3 | 1 | 7117 | 8/194 | DIED |
| freedoom1 DEMO2 | E2M4 | 4 | 3 | 7089 | 9/150 | DIED (console only) |
| freedoom1 DEMO3 | E3M9 | 4 | 3 | 6042 | 5/170 | DIED (console only) |
| freedoom1 DEMO4 | E4M6 | 4 | 3 | 3136 | 7/316 | DIED (console only) |
| freedoom2 DEMO1 | MAP03 | 3 | 1 | 2664 | 3/73 | DIED |
| freedoom2 DEMO2 | MAP10 | 4 | 2 | 5444 | 8/137 | DIED (console only) |
| freedoom2 DEMO3 | MAP22 | 4 | 1 | 2743 | 9/102 | DIED |
| freedoom2 DEMO4 | MAP23 | 4 | 2 | 4662 | 2/262 | DIED (console only) |

Multiplayer demos are handicapped by console-player-only
simulation (other players' actions/monster attention missing) —
labeled, not excused. The three single-player demos dying proves
real desync remains: per the audit, RNG call order/count, monster
cadence/chase, hitscan accuracy, and collision corners are the
remaining approximation stack. **Corpus pass is not claimed.**
Next D5 work is divergence localization against these demos
(checkpoint traces + first-death tic analysis) and closing the
approximation stack in impact order.

## Honest partials

Boom/MBF/ID24 extended demo formats rejected typed (vanilla scope
only); multiplayer simulation not implemented (console player
only); special pause/save events counted, not executed; gravity
order inconsistency flagged in audit, unchanged; `./gradlew test`
and Android/device legs remain laptop/CI (Lane C).
