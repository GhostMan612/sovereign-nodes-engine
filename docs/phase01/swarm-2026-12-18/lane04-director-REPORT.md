# Lane04 — Director dormant zones / named elites (prototype)

Date: 2026-12-18. Base: UltraDooM PR #11 head `18e2f4e` (suite 209/209,
director kept, profile-gated). Isolated lane; **no repo/main edits** —
`git status` in `sovereign-nodes-engine` clean before and after, patch
verified with `git apply --check` only.

Design source: `~/workspace/ultradoom-master-plan/06-director-elites-roster.md`
§2 budget, §3 anchors/fairness, §5 elite grafts, §6 named elites,
§7 NG+, §8 determinism. Existing code read: `core/Director.kt`
(`PrototypeDirector`, LCG seed, elite surcharge cost/2), `core/Profiles.kt`
(`EngineProfile`/`CampaignMode.directorEnabled`), `core/Registry.kt`
(`ThingDefinition.directorCost/directorFromChapter/killable`),
`sim/Simulator.kt` director wiring (~line 5460-5560), `VanillaContent`
cost scale (Imp 25 / Demon 40 / Baron 200).

## Deliverables (this directory)

- `src/DirectorZones.kt` — patch-ready new file, package
  `dev.sovereign.nodesengine.core`, target
  `engine-core/src/main/kotlin/dev/sovereign/nodesengine/core/DirectorZones.kt`.
  Uses only existing types + `PrototypeDirector`; no Simulator changes.
- `test/DirectorZonesTest.kt` — 18 JUnit tests, target
  `engine-core/src/test/kotlin/dev/sovereign/nodesengine/core/`.
- `lane04-director.patch` — new-files-only patch (924 lines);
  `git apply --check` against `18e2f4e` tree: **OK**.
- `run-tests.py` — compiles prototype + tests against verbatim
  `Director.kt`/`Profiles.kt` + verbatim `Registry.kt` excerpt
  (lines 1-190, 297-302; sha256 printed by script) with Kotlin 2.2.10
  embeddable + JUnit console, all under `build/`.

## What was prototyped

**Dormant zones.** `DormantZone` holds a slice of the map budget and
spends nothing until its recorded activation input: `AREA_ENTERED`
(sector tag), `KEY_ACQUIRED`, `KILL_FRACTION` (permille threshold),
`TIMED` (tic). Allocation is a deterministic largest-remainder split by
zone weight — allocations sum to the total budget exactly, ties broken
by sorted zone id. Activation is idempotent (re-entry never re-spends).
Each wave spends a tranche = `waveFractionPermille` of the zone's
*remaining* budget (rolled up to at least the cheapest eligible monster),
planned by the existing `PrototypeDirector` with per-zone/per-wave seed
derived from the recorded seed. `WAVE_CLEARED` spends the next tranche;
when remaining < cheapest eligible cost the zone is `CLEARED` and the
dust feeds exit carry. Concurrency caps (per-zone + global, default 12)
and cooldowns **defer** waves (pending retained, retried on
`TICK`/`WAVE_CLEARED`/elite-slain) — budget is never burned by a deferral
and never double-spent. Mercy (HP<30 or ≥2 deaths, doc §3.3): tranche
×0.6, elite promotions stripped, discounted points retained in remaining.

**Named elites budget logic.** `NamedElite` is a fixed definition
(name/base/graft/zone/anchor/epitaph), **reserved off-budget** per doc
§6.2: shadow cost = max(base+6, base×2.5) is ledgered in
`reservedNamedShadow`, explicitly outside the spendable invariant
`spent + remaining + unallocated == total` (asserted after every input
in tests). Spawn is guaranteed on zone activation regardless of budget
(tested at budget 0), mercy, or concurrency cap — but the elite consumes
a concurrency slot, so escort waves defer around it (tested at cap 1:
wave fires only after `NAMED_ELITE_SLAIN`). Trophy lifecycle
UNSEEN→SPAWNED→SLAIN/ESCAPED; duplicate slain reports are rejected
idempotently; `MAP_EXIT` marks spawned elites ESCAPED, dormant zones
EXPIRED, and returns 25% of unspent as next-map carry (doc §2.2) —
exits are never budget-gated. Era legality validated at construction
(chapter gate, Hell Escalates ID24-from-Plutonia exception mirroring
`PrototypeDirector`, Master-branch one-tier break). NG+: HP scale 1500‰
at tier ≥1; second graft at tier ≥2 chosen deterministically from
seed+elite id, never a repeat, never Volatile+Summoner. Non-killable
bases (Warden) are rejected — a named elite can never be the Warden.

**Determinism / recorded inputs.** All outputs are a pure function of
(config, `ZoneInput` stream): no wall clock, no playsim RNG, zones/elites
sorted by id. `encodeInputs`/`decodeInputs` give a canonical
demo/save-header string (`dz<version>;<seed>;<rows>`) that refuses a
director-version mismatch instead of silently diverging (doc §1.1).
Out-of-order tics are rejected deterministically, never reordered.
`stateHash()` (FNV-1a over canonical state) proves replay == incremental
== decoded-recording in tests.

**Profile gate.** `VANILLA_STRICT`, Classic, and Power Fantasy are
provably inert: no events, no state mutation, `stateHash()` unchanged
across the full input stream (tested all three). Invalid config
(duplicate ids, no usable anchor, era-illegal elite, bad graft, …)
fails closed the same way, with a sorted `validationErrors` list.

**Fairness anchors.** `ZoneAnchor` carries authored overlay facts
(telegraphed / in-player-sight / on-key-exit-secret); unusable anchors
are excluded from planning and a zone/elite with none fails validation
(doc §3.2 caps 1+3 as data; live LOS is a wiring gap below).

## Test result

**18/18 tests pass** (`build/test.log`, compile rc=0 in
`build/compile.log`). First run was 17/18 — one test-side arithmetic
error (sole zone normalizes to full 1000 allocation, test expected
600); fixed the assertion, reran green. No prototype code changed
between runs.

Note on compile scope: a full engine-core closure compile was attempted
first and timed out under swarm load (load avg ~21, 4+ lane compilers);
its only errors were missing Dehacked/Id24/Mbf21 closure types, none in
lane files. The shipped harness compiles the minimal verbatim closure
above. Full-tree compile + suite 209 regression is a wiring-time gate,
not claimed here.

## Gaps / wiring sketch (not done, by lane scope)

1. **Simulator wiring**: replace/augment `checkDirectorTrigger`'s
   one-shot whole-budget `PrototypeDirector.plan` (seed currently derived
   from `rngPlaysim.state`+tic) with `DormantZoneDirector.onInput`
   fed by recorded inputs (sector-tag entry, key pickup, kill fraction,
   wave-cleared detection, elite death, map exit); spawn via existing
   `spawnDecision`. Wave-cleared detection needs per-zone alive tracking
   in the sim (prototype tracks estimates from its own events).
2. **Elite HP double-apply**: `spawnMonster(elite=…)` already applies
   HP×1.5; named-elite `hpScalePermille` must replace, not stack with,
   that. Second graft (NG+2) needs sim support — `ThingState.eliteGraft`
   is a single `String?` today.
3. **Authored zone/elite overlay data**: no campaign data exists yet
   (32 named elites doc §6.1 names are proposals awaiting Glenn);
   current `directorAnchors` auto-derive from placed monster positions
   with no sight/telegraph/key-exit facts. Anchor validation at load
   (floor height, reachability) is unbuilt.
4. **Save/demo persistence**: snapshot saves `directorDecisions` +
   triggers fired, not zone ledger/trophy/pending state; SNSV extension
   blob needs seed + director version + encoded inputs (or ledger
   snapshot) before mid-wave save/load can claim replay exactness.
5. **Cost-scale reconciliation (WO-05 feel pass)**: doc §2.1 costs
   (fodder 1-2 … boss-lite 18-25, elite ×2.5) vs shipped
   `VanillaContent` costs (Imp 25, Baron 200) and `PrototypeDirector`
   surcharge cost/2 (×1.5 total). Prototype keeps both as-is and labels
   the seam: shadow cost uses doc ×2.5, in-wave spent mirrors shipped
   cost/2 so the ledger never drifts from actual spawns. One scale must
   win before tuning; coefficients here (wave fraction 500‰, mercy ×0.6,
   carry 25%, cap 12) are doc defaults, untested for feel.
6. **Counter-composition / pressure valve** (doc §2.2/§3.3): inherited
   only via `PrototypeDirector`'s ammo weighting; pressure-triggered
   promotion and role-recipe waves not prototyped.
7. **Genealogy spender**: same machinery intended for Sovereign Nodes
   spawning (doc §1); prototype is campaign-shaped, genealogy partition
   in Simulator untouched.

## Acceptance mapping (doc §10)

- VANILLA_STRICT inert: **proven at reducer level** (hash-identical);
  D5 corpus unaffected by construction (no sim code touched) — corpus
  rerun is a wiring gate.
- 32 named elites spawn/trophy: logic proven for authored defs; the 32
  definitions themselves don't exist yet (Glenn name curation, §11.1).
- Fairness caps under fuzz: caps/deferral/idempotence unit-tested;
  no fuzz harness, no live LOS.
- Mercy/pressure scripted scenarios: mercy tested; pressure not built.
- Replay hash-identical: tested. Save/load mid-wave: not built (gap 4).
- NG+ graft/HP rules: tested as data; in-sim behavior untested.
