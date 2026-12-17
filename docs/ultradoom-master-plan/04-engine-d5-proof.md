# 04 — Engine, ID24 Clean-Room, and the D5 Proof

**UltraDooM Master Plan · Sovereign Nodes Engine**
**Date:** 15 Dec 2026 · **Status:** blueprint consolidating locked decisions
and verified build state through D5 round 27. This document authorizes no
code change by itself; it is the proof contract the engine is built against.

**Sources read for this blueprint**

- `~/workspace/your_files/pure-kotlin-doom-engine-spec-2026-12-13.md`
  (Amendments 1–5; Glenn's decisions 13–14 Dec 2026)
- `~/workspace/your_files/enemy-redesign-id24-roster-2026-12-14.md`
- `~/memory/topics/doom-engine.md` (build/D5 record through round 27)
- `~/workspace/proactivity/doom-d5-round28-2026-12-15/d5-round28-plan-2026-12-15.md`
  (prepared plan, not yet a result)

Claim labels follow fleet convention: **verified** = observed in a test,
hash, or read file; **locked** = Glenn decided it; **assumed/proposed** =
design intent not yet proven on device or in the corpus.

---

## 1. The one-sentence engine

A pure-Kotlin/JVM core plus Compose Android shell — no NDK/JNI — that plays
the full classic Doom line natively, is **ID24-shaped from day one**, keeps
a `VANILLA_STRICT` profile that is provably inert to every extension, and
earns the right to be called byte-for-byte Doom only when the strict D5
demo corpus passes. Until then, nobody claims demo-sync. **(locked)**

Two modes ride one engine, one APK **(locked, names 14 Dec 2026)**:

| Mode | What it is |
|---|---|
| **UltraDooM** | The unified campaign (doc 05): E1→…→Legacy of Rust, hidden Master Levels, carryover modes, director |
| **MegaDooM** | WAD-loader / megawad mode for Sovereign Nodes content and vanilla PWADs; no WAD-loading UX in the campaign path |

The engine's public name stays trademark-clean (**Sovereign Nodes Engine**);
UltraDooM/MegaDooM are personal-build mode names. Long path, confirmed by
Glenn 14 Dec: prove ID24 Doom strict first, then build the complete
Sovereign Nodes game standalone on the proven engine underneath. M10
Sovereign content is a prototype seed, not that game.

Licensing shape **(locked)**: `personal` flavor bakes Glenn's own WADs
(never repo, never Play); `public` flavor bakes the Freedoom campaign plus
a one-time import wizard. Engine license itself is still Glenn's open call
— Lane B research recommends MPL-2.0 + trademark/WAD policy; nothing is
applied. Do not let a blueprint quietly decide it.

## 2. Clean-room law (Route B)

D1 is **Route B clean-room reimplementation** (Glenn, 13 Dec 2026 22:59
CST, superseding the GPL-translation recommendation). The rules are not
decorative; they are what makes the license Glenn's to choose:

1. **Never read or copy** linuxdoom, Chocolate Doom, Mocha Doom, Managed
   Doom, or GZDoom source. Behavior comes from documentation and black-box
   observation only: Unofficial Doom Specs, DoomWiki, the ID24 spec
   documents, and our own traces.
2. **Per-module source log.** Every module records what documentation its
   behavior was derived from. A behavior with no log entry does not ship.
3. **Banned-symbol scan = 0** in every round report. Handbook material that
   would contaminate the clean room (the ZDoom set) is never placed in this
   repo.
4. **No commercial data in the repo.** No WADs, no demo lumps from
   commercial IWADs committed; corpus demos are exercised under the rules
   in §5 and never redistributed.
5. **Falsification discipline.** A candidate behavior that produces a mixed
   result across the isolation ladder is reverted, however good it looks on
   one demo. Documented forms may be kept when non-mixed; guessed forms
   that falsify stay out. This rule is why 27 rounds of D5 work are an
   asset instead of a pile of maybes (§6).

Honest cost, stated up front in Amendment 1 and still true: Route B is
2–3× slower on playsim milestones than translation, and strict demo-sync
(D5) is the hardest casualty. Glenn re-decided D5 knowing that — strict
corpus before v1.0 **(locked, 14 Dec)**. The corpus is the oracle; there is
no "close enough" fallback hiding in this plan.

## 3. ID24-native architecture

ID24 is a superset standard: vanilla + Boom + MUSINFO + MBF + DEHEXTRA +
MBF21 + DSDHacked + UMAPINFO, plus new things/monsters, JSON control lumps
(GAMECONF, SBARDEF, SKYDEFS, DEMOLOOP), texture/flat interchange,
floor/ceiling texture transforms, and music-change specials.

**Why ID24 is clean-room legal by design:** the ID24 *specification
documents* are CC0. The code implementing them elsewhere is GPL, and we do
not touch it. Implementing from the spec documents is the intended path —
even the KEX reference implementation is itself a clean-room
reimplementation. This is the single most important legal fact in the
project: the modern standard can be built from its own paperwork.

**"ID24 from day one" means architecture, not all features in M0:**

- Data model, registries (things / states / weapons / AI / linedef+sector
  specials / HUD / audio), thing/state definitions in ID24HACKED style,
  UMAPINFO campaign definitions, and JSON control lumps are ID24-shaped
  from the first commit.
- Feature implementation phases in: vanilla → Boom generalized specials →
  MBF21 actions → ID24 additions (Legacy roster, flamethrower / Calamity
  Blade, texture transforms).
- Enemy redesign is **data, not code**: vanilla monsters, ID24 monsters,
  elite variants, and Sovereign monsters all register through the same
  definition API (HP, speed, radius, state machine, attacks, pain/death,
  palette translation, director cost, role tags). Redesign = authoring
  definitions and role tables, never forking the playsim.
- ID24 thing numbers are **36864–36917** (corrected in M9; the early
  3007–3014 guess was wrong and is superseded — do not resurrect it).
  DEHEXTRA ranges are allocated collision-safe against Sovereign/ID24
  ranges.

### Compatibility profiles — the inertness guarantee

`VANILLA_STRICT` is the compatibility guarantee; extensions activate
per-profile / per-WAD GAMECONF. Each layer must prove the layer below it
is untouched:

| Profile | Activates | Proof owed |
|---|---|---|
| `VANILLA_STRICT` | Original definitions only; director off; extensions inert | Demo corpus oracle (§5); E1M1 anchor hash unchanged |
| `BOOM` | Generalized linedefs (all 20,608), sector bits, extended specials 142–269, DEHACKED/BEX, MUSINFO, voodoo dolls | Strict-inert: E1M1 hash identical with Boom code present |
| `MBF21` | DEH frame machine + full codepointers, thing/weapon bits, DEHEXTRA, friendly monsters | Three-level inert proof (VANILLA/BOOM/MBF21) |
| `ID24` | UMAPINFO/GAMECONF/SBARDEF/SKYDEFS/DEMOLOOP/ID24HACKED, transforms/tinting, Legacy roster + weapons, nightmare respawn | Four-level inert proof |
| `SOVEREIGN_EXTENDED` | Campaign director, carryover/toll, Sovereign roster, genealogy spawning | Determinism contract: seed + decisions recorded; replay exact |

**Verified state:** M7/M8/M9 each landed with their inert proof green and
the E1M1 hash unchanged at the time. That is the pattern every future
extension follows: new power, zero strict-profile movement, or it does not
merge into the branch.

### Determinism contract

- Fixed-point playsim, 35 tics/sec, ticcmd record/replay bit-exact
  (verified M2: 359-tic Freedoom E1M1 walkthrough, replay hash match).
- RNG is a single ordered stream; *who draws, in what order, on which tic*
  is playsim behavior, not an implementation detail. Most of D5 is this
  sentence.
- Director decisions, campaign state, and extension blobs live in versioned
  saves (SNSV v1→v3 across M4/M7/M8) with save/load/continue bit-exact.
- Audio is cosmetic: playsim hash identical audio on/off (verified M5/M6).
  Music D3 = pluggable voices (B architecture), OPL clean-room FM from
  synthesis documentation (M6); envelope/KSL approximations labeled, no
  silicon A/B claimed.

## 4. Build state — M0–M12 (verified record)

All milestones were built 14 Dec 2026 on draft PR #11
(`feat/phase01-m0-kotlin-doom-scaffold`), unmerged under the no-CI rule.
Tests run via JUnit Console in the VM (Gradle broken in sandbox);
laptop/CI verification and Android compile/device proof are owed legs,
named as such — Android shell/audio are code-complete, **not compiled**
(no SDK on VM). Verify head/tests live before acting on any number here.

| Milestone | Landed | Headline proof |
|---|---|---|
| M0 Scaffold | ID24-shaped registries/profiles/campaign+21-branch data/director interfaces, clean-room WAD parser + source log, roster incl. non-killable Warden | 16/16 |
| M1 Static renderer | BSP walls, visplanes/sky, masked+sprites, golden frames; Freedoom E1M1/E1M2/MAP01/MAP07/MAP15 start views recognizably correct | 35/35 |
| M2 Walkable | 35-tic sim, BLOCKMAP collision (10k-input fuzz never escapes), vanilla specials 1–137 as registry data | 48/48 |
| M3 Combat+AI | Full Doom I+II+ID24 roster as data, sight/sound/infighting, director prototype (`VANILLA_STRICT` provably inert), Warden proof; Freedoom E1M1 skill-2 completion ×2 + replay (tic 1255, HP 79, kills 5/17; UV not claimed) | 60/60; 0.16 ms/tic @ 120 things |
| M4 Full game | State machine, status bar/automap/intermission, SNSV saves bit-exact, campaign advance+carryover/toll/branch overlay/NG+, dual-mode flavors | 68/68 |
| M5 Sound+music | Positional SFX, MUS+MIDI sequencer, −1.5 dBTP limiter, cosmetic proof | 77/77 |
| M6 OPL | Clean-room FM + GENMIDI parser, B/OPL setting regression-free | 84/84 |
| M7 Boom | Compat levels, generalized linedefs, DEHACKED/BEX, MUSINFO, SNSV v2 | 101/101 |
| M8 MBF21+DEHEXTRA | Three-level inert proof, DEH frame machine, friendly monsters, SNSV v3 | 116/116 |
| M9 ID24 | Four-level inert proof, JSON lumps, Legacy roster + weapons full | 132/132 |
| M10 Sovereign | Gap→demon spawning, concordance ingestion sealed/unnamed, roster behaviors incl. Warden consent aura, trophies | 145/145 |
| M11 Display | Parameterized renderer RETRO/HD640/HD960/NATIVE, widescreen interpolation, gesture pads, director wired, trophy screen; golden 320 unchanged | 155/155 |
| M12 Lane A | Campaign smoke 11 chapters, regression wall, clean-room audit pass — **PASS WITH CARRIED PARTIALS** | 155/155 |

Lane B is D5 (§5–§6) plus license/CI/handbooks (Glenn's calls). Lane C is
laptop/device. Neither lane is silently folded into Lane A's pass.

## 5. The D5 proof — what "byte-for-byte" actually means

D5 (Glenn, 14 Dec, against the documented-approximation recommendation):
**strict demo-sync corpus before v1.0.** A vanilla demo (`.lmp`) is a
recorded ticcmd stream; if our playsim is truly vanilla, replaying those
inputs reproduces the recorded run tic for tic — same positions, same
kills, same deaths, same RNG stream. Any divergence compounds: one wrong
draw or one wrong collision answer and the demo walks into a wall it never
hit in 1994.

**Corpus:** 8 demos. **Current state: 0/8.** That number is the headline
of this document and it does not get softened. Commercial demos are
exercised under clean-room rules and never committed to the repo.

**Isolation ladder** — the diagnostic that makes rounds falsifiable instead
of vibes. Each demo is replayed under progressively fuller simulation:

| Rung | What runs | What it isolates |
|---|---|---|
| `PLAYER_ONLY` | Player movement/collision/use, no monsters | Path drift: movement, collision, thing-blocking, use-ray |
| `WEAPON` | + player weapons | Aim form, hitscan ordering, damage draws |
| `WAKE` | + monster wake/sight/sound | Alertness, sound flood, first-Chase phase |
| `FULL` | Everything | The real verdict; aggregate = sum of death/survival tics across demos |

**Anchor:** Freedoom E1M1 completion hash `5eefbb22…`, tic 1244, HP 100,
replay match — unchanged since round 15. Any change that moves the anchor
must name and justify itself in the round report, or it reverts.

**Current ladder (round 27 final, verified):**

- FULL aggregate **6977** (eight-death total; per-demo
  739/253/1659/604/922/1817/473/510), corpus **0/8**
- `PLAYER_ONLY`: 198 sectors, stuck 1004, items 70
- `WAKE`: kills 40, sectors 163, stuck 1490, items 95
- Suite 192/192, head `36a436c`, PR #11 draft, MERGEABLE/CLEAN at last
  record; no CI, so no merge — Glenn's no-CI exception is the only door.

6977 is not a score to celebrate; it is a *falsification baseline*. Every
candidate form is judged against it, rung by rung, one variable at a time.

## 6. Twenty-seven rounds — what the evidence actually says

Condensed from the round record. The pattern matters more than any single
round: geometry and path fixes move the ladder; RNG-draw guesses ahead of
geometry falsify.

**Rounds 2–4 — foundations.** Exact dice/weapons, monster
cadence/step-counter/attack states, RNG thinker-order cleanup,
direction/blocked model, autoaim, ambush alertness, staggered volleys,
monster doors, bbox collision, sector-light corrections. MAP23 survives as
desync with 0 kills — survival is not sync.

**Round 5 — isolation ladder built.** Player-only fails every demo (stuck
65–514 tics); weapons kill on schedule where the path is clean; wake timing
matches but sound flood is huge. First proof the divergence is upstream of
combat.

**Round 6 — first-stuck trace.** Blockmap sampling, wall sliding, use-ray
(range 64), thing z-collision bugs fixed. Player-only improves all three
single-player demos (E1M6 sectors 7→11, first stuck 1424→2269).

**Rounds 7–8 — direction persistence.** Monster direction-persistence
(variant B kept, A rejected) is the first monster-model change to move FULL
materially: seven-death 3212→3603 (+12%), 6/7 demos longer, E4M6 regressed
and was reported as such. A blood/active-draw experiment in the same round
was reverted per falsification rule — and, importantly, it *bundled* two
draws, which rounds 19–20 later had to unpick.

**Rounds 9–14 — cadence and draws, mostly falsification.** Threshold/
diagonal forms falsified; flying ceiling+climb kept; trig midpoint +
all-missile spawn draw kept (3638→4152); tangent midpoint, revenant
spawn/steering/smoke, pain-soul charge kept; sound-target persistence kept
(4718→5261, all E1M6 463→1006); spawn-draw-for-everything and full
fixed-point bbox falsified; sector-lights-before-things falsified
(5261→3635) and reverted. Aggregate plateaus at 5261.

**Round 15 — the big one.** Player bbox footprint floor/ceiling: the
center-sector-only floor was the upstream bug. Eight-death **5261→6977**,
the largest gain of any round; `PLAYER_ONLY` sectors 166→198, stuck
3913→1004. A corner-sampled variant scored higher on FULL and was
**rejected as oracle-only** — fitting the corpus instead of the documented
behavior is exactly what clean-room forbids. E1M1 anchor becomes
`5eefbb22…` here and has not moved since.

**Rounds 16–18 — the asymmetry.** Entity/flying footprint bounds kept
FULL-identical at 6977; but monster chase-settle on footprint floor
collapses FULL to 4334 and reverts on mixed WAKE. Every monster
gravity-fall form reverts (FULL 5510–5886). Round 18 names the amplifier:
elevated-z step gate first (neutralizing recovers 4334→6216), LOS eye
second, wake sight flips 0. The player win / monster loss asymmetry points
at a gravity-fall vs instant step-up distinction not yet correctly formed.

**Rounds 19–25 — draw consumers exhausted.** Documented active-sound draw
(3/256 per Chase call) isolated, blood excluded: falsified in every
placement (early 4167, no-attack-only 4934, late 3810). Blood sweep
N=1/2/3 + puff parity falsified; compensating pairs falsified (closest
N=1 + late active = 6531, WAKE bad). Spawn 0–3 shortening falsified both
mappings (3843/3895) — the documented missile form itself not falsified,
its monster application is. Reaction-per-Chase-call 5020 (per-tic stands);
delayed first Chase mixed WAKE (immediate stands). Runtime spawn scope all
forms falsified. **Research candidates 1–6 exhausted.** Conclusion the
evidence forces: either a compensating draw consumer is still missing, or
the divergence was never in the draws.

**Round 26 — hunt relocates upstream.** Per-demo first-divergence trace,
diagnostic only: **6/8 first use misses occur in `PLAYER_ONLY`** — player
path drift in movement/collision/thing-blocking, upstream of every RNG
consumer tested in rounds 19–25. In-sync windows exist and are named
(MAP03 tics 299–1083, MAP22 415–667); E3M9 is the exception (path right,
monster interference knocks it off). This round changed no behavior and
changed the whole search.

**Round 27 — movement forms falsified in the windows.** Every movement
form tested inside the in-sync windows falsified or neutralized. Symmetric
thing overlap is `PLAYER_ONLY`-positive (sectors 198→204, stuck 1004→892)
but WAKE-mixed with FULL collapse 6977→5228: reverted, parked, retest only
with a compensating candidate. Corpus 0/8, ladder 6977, anchor unchanged.

**Standing orders for D5 work (locked):** single-builder rounds for now
(Glenn, 15 Dec); parallel agents only for independent fronts. Execution-
risk flag = hard stop, report the exact trip, wait for Glenn's named
go-ahead. Draft PR #11 only; main untouched; no merge without CI or Glenn's
explicit no-CI exception.

## 7. Round 28 — the next named front (plan, not result)

Prepared 15 Dec evening; Glenn's tap starts it. **Weapon aim form, E2M4
first** — because round 26 shows E2M4 WEAPON rung at 157 shots, **0 kills**
(MAP10 1/199, E4M6 1/60, MAP23 2/81), while early shots kill on schedule
where the path is clean (E1M6 54/164, MAP22 301/415). Honest limit stated
in the plan: aim error alone cannot explain `PLAYER_ONLY` use misses;
round 28 tests whether aim is a second independent divergence or the same
root showing up downrange.

Verified code findings (our own code read; demo effect untested):

1. Shootable (G-trigger) specials are unreachable on a clean miss — the
   hitscan returns before the shootable-linedef loop; conversely a thing
   hit activates every crossed G-special at any distance. Wrong-shape both
   ways vs documented behavior; a bug regardless of corpus effect.
2. Autoaim slope ignores wall occlusion — it can aim at a thing behind a
   wall, tilting shots that should fly level.
3. Thing-vs-wall comparison uses thing center, not entry distance
   (`along − sqrt(radius² − lateral²)` is the candidate form).
4. No max-range test on things (wall ray ends at 2048; thing selection
   never checks `along ≤ 2048`).
5. Damage draw consumed on every pellet, hit or miss, interleaved
   spread→damage — a draw-order candidate, **parked behind 1–4** because
   draw consumers falsified all through rounds 19–25 when tested ahead of
   geometry.

Sequence: baseline reproduced identical first; shot-trace diagnostic
(kept only if ladder-identical modulo the new field); then G-trigger
reachability → slope occlusion → entry-distance ordering → range cap, one
variable at a time. Judging: WEAPON rung first (E2M4 headline),
`PLAYER_ONLY` must stay identical (any movement means instrumentation
leaked into playsim), WAKE/FULL as falsification. Keep only non-mixed or
documented forms. Symmetric thing-overlap retests only if a round-28 form
survives as its compensating candidate — never bundled speculatively.

## 8. Proof gates — what "done" is allowed to mean

| Claim | Gate | State |
|---|---|---|
| "It renders / walks / fights" | M1–M3 golden frames, fuzz, completion+replay | **Verified** (Freedoom; device leg owed) |
| "Extensions don't break vanilla" | Per-layer inert proofs, anchor hash | **Verified** through ID24 (M9) |
| "Campaign plays end to end" | M12 smoke, 11 chapters | **Verified** headless; Glenn playtest owed |
| "Byte-for-byte ID24 Doom" | D5 corpus 8/8, per-tic hash, CI replay | **0/8 — not claimed** |
| "Runs on the Moto G" | Release build, 35 tics sustained, SAF import, save/kill/restore on device | **Owed** (Lane C) |
| "Shippable" | License chosen + applied, CI exists, Glenn sign-off | **Owed** (Glenn's calls) |

Verification machinery that stays on for every round: demo corpus as
oracle with exact divergence tic; golden frames; WAD fuzzing (typed errors
only, lump caps, no OOM); fixed-point/table/MUS/save unit tests; QA D15 —
one JSON per run at `docs/qa/runs/<date>_<sha>.json`, status
pass/fail/flaky/quarantined; round report in `docs/phase01/`; source log
updated; banned-symbol scan 0.

## 9. Open calls this blueprint does not decide

1. **Engine license** — MPL-2.0 recommended (Lane B), unchosen.
2. **CI route** — repo has none; nothing merges until CI exists or Glenn
   names a no-CI exception per PR.
3. **Handbook queue** — Game Engine Architecture pack placed as draft
   PR #12; Kotlin/Compose/Gradle/Graphics/SAF/Perf sets unplaced; ZDoom set
   never placed (clean-room).
4. **Android/device proof** — laptop compile + Moto G install leg.
5. **D5 continuation shape** — single-builder rounds stand until Glenn
   changes it; round 28 starts on his tap.

*Next: doc 05 — the campaign those proofs exist to serve.*
