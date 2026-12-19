# Lane10 Save/seam Round2 — REPORT

Base: PR11 head `31b1fb9` (suite 263, anchor `5eefbb22`), shared clone read-only.
Salvage: prior lane's `edit1.py`–`edit4.py` were already fully applied in `repo/`
(4 files differ from base + 1 new test file; verified by `diff -qr`). This restart
audited that work, fixed 5 defects (`edit5.py` + 1 added test), compiled, and ran
the full suite. No Drive/git writes. No payload/BYO/import surface added
(added-lines grep for byo/import-wizard/saf/payload/.wad: no hits).

## What is wired (production, deterministic)

- **Seam state codec v2** (`VirtualSeam.kt`): `SeamTransitState` (checkpoint +
  phase + streamedTics/rideTics), `snapshotState()`, `restored(state)`,
  `SeamCheckpointCodec.encodeState/decodeState`. v1 checkpoint blobs still decode
  (CHAMBER, 0 streamed, default 105 ride). Decode rejects: CRC, toll
  inconsistency, phase/streamed/ride shape, duplicate/unsorted/empty weapons,
  negative ammo/budget/health/armor, armorType outside 0..2, currentWeapon not
  owned, non-canonical booleans, trailing bytes. Terminal states never encode.
- **SNSV v13 seam blob** (`SaveGame.kt`): `SaveCodec.SEAM_BLOB_KEY="seam"`.
  `capture(sim, shell, seam)` records the resumable transit (terminal/idle seam
  captures nothing; VANILLA_STRICT strips it) and normalizes config to simulator
  construction truth (profile/skill/settings) so a save cannot reject itself.
  `decode` and `apply` validate the blob against the save header (strict /
  corrupt / fromMap / mode) — corruption fails the whole decode, never loads
  the sim and drops the boundary.
- **ProductionSaveLoad**: two-phase atomic load — `prepare` validates without
  touching shell/sim; host builds a candidate simulator and `apply`s into it;
  `commit` only on success (INTERMISSION + restored seam inside a chamber,
  PLAYING otherwise; host demo flag preserved).
- **SaveSlots.write**: unique tmp in same dir + `fd.sync()` + ATOMIC_MOVE
  (plain-replace fallback of the synced tmp, never in-place rewrite) +
  best-effort directory sync; invalid slot is a typed `SaveError.Io`.
- **EngineHost** (Android host): seam begun at level exit for `NextMap` under
  non-strict (toll + director budget exactly once, checkpoint carryover adopted
  by shell), ridden one tic per sim tic during INTERMISSION/FINALE (never
  wall-clock), confirm gated until READY, entered exactly once (next map built
  from checkpoint seed/carryover; load failure restores a READY seam for retry,
  never re-tolls). Save/quick-save/load/quick-load all route through
  ProductionSaveLoad; load is candidate-then-commit, so a failed load leaves
  the running game untouched. Touch tap in INTERMISSION/FINALE = confirm.
- **GameShell**: `restoreSave(position, config, carryover, phase)` +
  `adoptCarryover`.

## Audit fixes this restart (edit5.py)

1. Seam built from simulator profile/settings/mode, not possibly-reconfigured
   shell config (drifted shell mode would make its own save reject on decode).
2. `newGamePlus = shell.position.newGamePlus` passed to `seam.begin`
   (NG+ weapon carry-back was dropped on the seam path).
3. Strict map commit no longer clears shell demoLoop/umapInfo with null ID24
   registries (regression vs base startMap).
4. Director baseline uses fresh candidate registries, not stale
   `lastRegistries`/shell-mutating `registries()`.
5. Seam codec canonical-form validation (sorted weapons, non-negative
   health/armor, armorType range, currentWeapon owned) + regression test with
   hand-crafted valid-CRC blobs.

## Verified

- Focused: SaveSeamProductionTest + SaveSeamHardeningTest + VirtualSeamTest +
  GameTest = **42/42** (pre-audit-fix run).
- Full suite post-fix: engine-core + engine-vanilla tests **256/256**,
  engine-ext + tools-wad tests **17/17** → **273/273** (base 263 + 10 new
  production tests). Main compile rc=0 including EngineHost.kt (JVM compile
  with a compile-check-only `AudioTrackSink` stub in the lane dir, not in the
  patch; real impl needs android.jar).
- Deterministic replay exact (test): uninterrupted ride vs save-mid-ride →
  SNSV bytes → load → enter-next agree on checkpoint, budget, toll-once
  (bullets 200→100, never 50), simulator `stateHash()` and snapshot after 210
  identical ticcmds; encode/decode→encode byte-identical with seam blob.
- Patch applies cleanly (`git apply --check`) to pristine base files and
  reproduces the lane tree byte-for-byte (5/5 MATCH).

## Assumed

- Anchor `5eefbb22` unchanged: no simulator/playsim code touched (diff is
  save/seam/shell/host only); anchor walk needs the real E1M1 payload, which
  is out of scope here.
- Branch entry/return and campaign-complete keep the plain shell carryover
  path (no seam) — matches salvage design; seam is NextMap-only.
- Save taken during FINALE reloads to INTERMISSION (position re-derives
  FINALE on confirm); one extra confirm, boundary state exact.

## Untested

- Android compile/APK/device (no SDK on VM): EngineHost verified by JVM
  compile + code audit only; MainActivity/AndroidAudio untouched.
- Real-WAD seam ride, music changer behavior across seam entry, and
  concurrent slot writes on device filesystems.
- Director budget consumption in the next map (budget is priced, persisted,
  and restored exactly; spending it is the Director lane's surface).

## Deliverables

- `lane10-saveseam.patch` (58,953 B, sha256
  `a9ec260045d86cb11ee4be013de9b8c44c5b75fb69c7aff359d91aac94f21a24`):
  EngineHost.kt, GameShell.kt, SaveGame.kt, VirtualSeam.kt,
  + new SaveSeamProductionTest.kt (10 tests).
- Logs: `run-all.out`, `compile-base.log`, `compile-test.log`, `suite-run.log`.
- Rollback: discard patch; base `31b1fb9` untouched (shared clone read-only).
