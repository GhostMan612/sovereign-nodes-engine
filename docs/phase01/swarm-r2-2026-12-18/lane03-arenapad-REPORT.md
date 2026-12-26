# Lane03 ArenaPad wiring — UltraDooM Round2 REPORT

Base: PR #11 `31b1fb9`, suite 263, FULL 10823, corpus 0/8, anchor `5eefbb22`
(parent-supplied; head commit verified locally in the read-only clone —
`31b1fb9 swarm-all: integrate 12 lanes … suite 263/263 anchor 5eefbb22`).
Repo untouched (read-only); all work in `~/workspace/swarm-r2/lane03-arenapad/`.
No Drive, no git push, no BYO, no payload/community-WAD extraction. No flag tripped.

## What Round2 wires (Round1 left it integrated but unwired)

Round1 (`docs/phase01/swarm-2026-12-18/lane03-pads-SPEC.md` + 96-line
`ArenaPad.kt`) had: state machine, permission table, Dwango5 proposal in prose,
Director/exit seams as comments, duplicate `PadProfile`/`PadMode` enums, no
tests in suite, registry unverified. This lane delivers `arenapad-r2.patch`
(568 lines, applies clean to `31b1fb9`'s `ArenaPad.kt`, verified by
`git apply` on a pristine copy + byte-diff) that:

1. **Real gate types** — duplicate enums deleted; `arenaPadActive(EngineProfile,
   CampaignMode)` mirrors `Simulator.sovereignActive` (SOVEREIGN_EXTENDED only)
   + Classic inert. VANILLA_STRICT/Classic: pad absent, hash unchanged.
2. **Registry allocation verified + registration** — Sovereign range 3100..3199
   (`Mbf21.kt` SOVEREIGN_RANGE); 3101–3108 genealogy demons, 3109 record pickup
   (`Sovereign.kt`); 3110/3111/3112 free in engine-core main sources at base
   (grep). `registerArenaPadThings()` adds inert defs (directorCost 0, not
   monster/pickup/solid); duplicate registration throws (fail-closed).
   Explicit non-change: do **not** widen Simulator's `thing.type in 3101..3109`
   sovereignStatePresent check — a pad-only map must not wake sovereignTick.
3. **Dwango5 first pad as data** — `DWANGO5_PAD`: host Doom II MAP01 Entryway
   secret (Op9's only pad), arena Dwango5 MAP01 (1995, Various/DWANGO team,
   Top-100), era pool zombieman/shotgunner/imp/demon/spectre (no
   chaingunner/revenant), alive 12 / hitscan 4, no named elite,
   `PERSONAL_ONLY`, plaque complete except `txtSha256 = null` — **deliberate
   fail-closed**: even the personal bake denies until the verbatim author txt
   is captured + hashed bake-side. Nothing extracted in this lane.
4. **Permission gate hardened + bake gate** — plaque-completeness and
   sha256-format checks added; `bakeGate(pads, build)` returns denial reasons
   for the pack bake to abort on. Distributable extraction still passes only
   `REUSE_WITH_CREDIT`; UNKNOWN/PERSONAL_ONLY/DISTRIBUTE_UNMODIFIED/CC-BY-NC-ND
   all deny extraction (whole/unmodified distribution remains a distinct act).
5. **Director seam concretized** — `planArenaWaves(pad, arrivalPower, runSeed,
   coop)`: pure/deterministic (seed = run + pad), pistol arrival (~55 per
   `DirectorMath.powerScore`) = honour-guard 2 waves, scales to cap 5, co-op
   budget ×1.6, alive/hitscan caps and era pool enforced, named-elite/unknown
   pool rejected. Counts only; anchor placement (DM spawns + item alcoves, no
   in-sight, drops = nothing) stays host-side. Relief-before-final is
   structural in the state machine.
6. **Exit seam concretized** — `chooseExitSector()` over an abstract sector
   graph: authored exit wins if reachable+legal (switch inerted by overlay,
   lump unedited), else BFS-farthest with centrality/LOS/|floorΔ| tiebreaks;
   damaging/key-dependent excluded; null = validator failure, pad must not ship.
7. **Co-op hold** — `CoopPadHold`: transit when all players arrive or 350 tics.
8. **Save codec** — versioned `APAD1` + CRC32 (SeamCheckpointCodec shape),
   fail-closed decode (corruption/pad-mismatch → null, host falls back fresh),
   inert profile/mode never resurrects a saved pad. Fog/hum stay cosmetic RNG.
9. **State-machine fixes** — retreat also from RELIEF (Round1 ARENA-only);
   `OP_ENDED` forfeits DEAD_CORPSE (corpse cleared, no reward). Ladder
   UNDISCOVERED→WHISPER→SIGIL, dormant exit, reward/scar/trophy once,
   corpse/timer-dormant/keys-never-drop, secret denominator delta always 0 —
   all preserved and now tested.

## Tests

- Isolated Python mirror (`arenapad.py`, 1:1 with the Kotlin):
  `python3 -m unittest discover -s tests` → **26/26 OK** (gate matrix/inert
  swallow, thing-number collision, Dwango5 fail-closed, hash/plaque denial,
  distributable table, ladder/illegal entry, full trial/relief/flare/
  reward-once/revisit, retreat arena+relief, death/corpse/re-enter/forfeit,
  pool exclusion, pistol minimum/scaling, caps over 20 seeds/determinism,
  co-op budget, planner rejection, exit BFS/authored/tiebreaks/no-legal,
  co-op hold 350, save roundtrip/fail-closed/inert-resurrection).
- `kotlin/ArenaPadTest.kt` (9 JUnit tests, DirectorZonesTest style) mirrors
  the suite for integration — **uncompiled** (no JVM on this VM).

## Verified / assumed / untested

**Verified** (read at base `31b1fb9`): head commit + suite/anchor claim in its
message; `EngineProfile`/`CampaignMode` shapes and director/carryover flags
(`Profiles.kt`); `sovereignActive` gate and 3101..3109 check (`Simulator.kt`);
Sovereign range + 3101–3109 occupancy (`Mbf21.kt`, `Sovereign.kt`); 3110–3112
unregistered in main sources (grep); `Registry.register` duplicate-throws;
`ThingDefinition` inert-field defaults; `DirectorMath.powerScore` pistol ~55;
`VirtualSeamTransit` checkpoint shape; `scripts/bake-pack.sh` has **no** pad/
permission hook today; no `ArenaPadTest` in suite at base. Patch applies clean.

**Assumed** (design calls, Glenn/parent to confirm): POWER_FANTASY keeps the
pad with fixed-plan waves (director off there); wave tuning numbers (costs echo
DirectorZonesTest scale; points/wave and +1 wave/60 power are placeholders);
Dwango5 wave count at expected Op9 arrival power; retreat-from-RELIEF and
OP_ENDED forfeit semantics; save string stored alongside SNSV (exact field
placement is parent's); PLAYPAL green→blue indices, hum/fog/chime assets,
automap diamond, plaque rendering — language locked Round1, assets unbuilt.

**Untested**: Kotlin compile + suite run (no JVM — parent runs 263+9 and
confirms anchor/FULL unchanged; ArenaPad is not referenced by Simulator, so no
playsim-hash impact is expected but must be proven, not assumed); Simulator/
host wiring (step-on 3110/3111 detection, transit map swap, checkpoint at pad
entry, reward grant, secret-entered/plaque-seen events) — design-level only,
deliberately not patched into the playsim this lane; bake-pack hook calling
`bakeGate` (until it lands, no pad may be baked — fail-closed by absence);
real Dwango5 sector graph / exit validator / corpse-reachability (needs
payload, bake-side only); verbatim txt capture+hash; co-op/DM runtime,
chapter-select revisit UI, trophy screen; device readability (retro+HD).

## Integration steps for parent

1. Apply `arenapad-r2.patch`; run full suite; confirm 263+9 green, anchor
   `5eefbb22` / FULL 10823 unchanged (corpus still 0/8 — never claim demo-sync).
2. Host wiring as VirtualSeamTransit sibling: register things only when
   `arenaPadActive`; checkpoint at pad entry; price waves from post-toll
   `DirectorMath.powerScore`; transit = connective state, no linedef special.
3. Bake: manifest declares pads; `bake-pack.sh` calls `bakeGate` and aborts on
   any denial; capture Dwango5 txt verbatim, hash into the def bake-side only
   (never commit txt/payload), plaque readable in-game.
4. Overlay data: Entryway-secret pad placement + annex adjacency (our geometry,
   never inside the community map); exit validator on the real sector graph.
5. Save: persist `encodeSave()` per pad; demo records wave seed.

## Files

- `arenapad-r2.patch` — ArenaPad.kt rewrite + new ArenaPadTest.kt
- `kotlin/ArenaPad.kt`, `kotlin/ArenaPadTest.kt` — patch contents standalone
- `arenapad.py`, `tests/test_arenapad.py` — isolated mirror + 26 tests
- `REPORT.md` — this file
