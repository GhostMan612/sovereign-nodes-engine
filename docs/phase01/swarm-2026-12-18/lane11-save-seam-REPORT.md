# Lane11 save/seam hardening — audit + prototype

Base: PR #11 head `18e2f4e` (suite 209/209 anchor, D5 10823 parked).
Isolated copy: `repo/` = `git archive 18e2f4e`. No main/repo edits.
Prototype: `SaveSeamHardeningTest.kt` (desired behaviour) + patch in `repo/`,
exported as `lane11.patch`. Runner: `run.py` (engine-core main + selected tests,
JDK21/Kotlin 2.2.10 from `~/workspace/toolchains`, TMPDIR in lane).

## Verified anchors (already exact, keep)
- Encode canonical: sorted strSets/powerups/blobs/stairs/secrets; blob insertion
  order does not change bytes; decode->encode byte-identical.
- Save/continue: hash + full Snapshot equal after 350 mixed tics (fire/use/turn/strafe).
- Seam: deterministic checkpoint, toll exactly once, enterNext exactly once
  (second begin/enter throws), within-chapter full carry, classic pistol-start.
- CRC32 + magic + version range + count/blob caps; typed SaveError surface.
- RNG playsim state, tic, movers (basic), director decisions/triggers,
  D5 per-thing fields through v12 sound sectors are in snapshot.

## Findings (severity order)
### S1 exactness breaks (hash-equal at load, diverge later / wrong state)
1. Trigger-edge state not saved: `prevFire`, `heldFire`, `prevWeaponSlot`
   (Simulator.kt:579-582) absent from Snapshot/SNSV/hash, while `prevUse` is saved.
   heldFire drives pistol/chaingun dispersal RNG draws (Simulator.kt:5067)
   but is re-derived from prevFire at each shot, and prevFire is
   re-established on cooldown/raise tics — so the reachable breaks are:
   prevWeaponSlot (demo slot held across load re-triggers weapon switch
   on the first tic) and prevFire in the MBF21 NOAUTOFIRE-blocked state
   (cooldown 0, trigger held, shot suppressed; after load it fires).
   Snapshot equality/hash are blind to all three (proven in tests).
2. Thing spawn point not saved; restore sets spawn=current pos (only when
   id24Things present, else 0,0). Nightmare/ID24 respawn (Simulator.kt:5872)
   teleports to save-time position, not spawn.
3. Mover `crush`/`silent`/`pairedSector` not saved (MoverSnap): crusher
   becomes harmless after load; silent door gains sound events.
4. Projectile `projRip`/`projHitIds`/`projBurnTics`/`projOwnerDef` and thing
   `burnSourceId` not saved: ripping projectile re-hits same targets, burn
   DoT source/duration lost. (projOwnerId alone cannot rebuild owner def
   once owner is removed.)
5. WallScroller `velocityRaw`/`lastSectorScrollRaw`/`lastSectorFloorRaw`
   not saved (only offset) though velocity is hashed (ID24 section):
   hash can differ immediately after load on accelerating scrollers.
6. Hash-section presence flags re-derived incompletely on restore:
   mbf21 (weaponFrame-only), id24 (music/reset/boss-only), sovereign
   (non-zero state w/o behaviour def) can drop their hash section after
   load -> hash mismatch with identical playsim state.
7. `SaveCodec.apply` checks only map name. Profile/skill/seed/settings/
   chapterIndex/compatLevel mismatch restores silently. Skill>=5 changes
   reaction/fast/respawn; profile+compat gate Boom/MBF21/ID24/Sovereign;
   seed feeds director/genealogy. compatLevel/betaLostSoul/umapInfo/
   defaultMusicLump/genealogyState are not recorded in SNSV at all
   (host hardcodes ID24, so latent until a second compat target exists).
8. Seam checkpoint has no persistence and is not wired into host/save at
   all (only tools-wad SeamRun + 3 tests). Save/death during CHAMBER/
   STREAMING loses toll/budget/carryover boundary; checkpoint also lacks
   `mode`, so a restored seam cannot re-derive toll/budget rules.
   exitStateHash is an unverified free string; seed unused after storage.

### S2 corruption handling breaks its own contract ("typed, never crash/half-load")
9. `restore()` shape-checks only 3 list sizes, then indexes parallel lists
   (sectorCeil/light/flats, sideY/upper/lower/middle): CRC-valid crafted
   save -> IndexOutOfBounds crash, after partial mutation of the sim.
10. Wrong-size non-empty optional lists (d5*, mbf21Things, id24*, sovereign,
    boomScroll, voodoo, wallScrollerOffsets, sectorSpecial/colormaps)
    silently skipped -> apply() reports success with default state.
11. Decode ignores trailing bytes after last field (valid CRC), unknown
    branch name silently becomes null (branch lost), mapIndex unvalidated
    (chapterIndex is), duplicate extension-blob keys overwrite, skill/
    configSkill unvalidated, duplicate set entries collapse, any nonzero
    bool accepted.
12. Host load mutates shell first (`restoreSave` -> PLAYING) and replaces
    sim via startMap before apply(); on startMap/apply failure the player
    is left in PLAYING on a fresh/carryover map — half-loaded at host layer
    even though codec is typed. (EngineHost.kt loadFromSlot/quickLoad;
    not patched here — app-android out of lane compile scope.)
13. SaveSlots: any negative slot aliases quicksave; rename-fallback write
    is non-atomic; no fsync; fixed `.tmp` name races concurrent writes.

### S3 replay/demo
14. DemoCodec.encode clamps forward/side to live range -50..50: demo bytes
    outside that (crafted/corrupt/other ports) replay differently.
    Weapon slot 9 (ID24) cannot be represented (1..8) — silent drop.
    Forward byte -128 is the quit sentinel at a tic boundary:
    unrepresentable in vanilla demos (encode writes it, decode ends stream).
15. Demo special events (pause/save) decode but encode(TicCmd) drops them;
    no encode(VanillaDemo) round-trip. Multiplayer demos: encode assumes
    single player; consoleCmds silently falls back to player 0 when
    consolePlayer absent (decode accepts it).
16. No seam/replay boundary event in demo format: a recorded run crossing
    a virtual seam cannot replay toll/budget/carryover from ticcmds alone.

### S4 hygiene
17. SaveGame.equals ignores `config`; hashCode only mapName+seed.
    config.profile is lost on encode/decode (rebuilt from save.profile);
    capture() can record sim.profile != shell.config.profile.
18. VANILLA_STRICT strips extension blobs but snapshot still carries
    directorDecisions/triggers (header comment claims otherwise).
19. No decode fixtures for SNSV v1..v11 (only snapshot-field comments in
    CombatTest); version-gated defaults untested. VERSION doc comment stale (v4).
20. Seam edges: rideTics<=0 reports progress 1.0 but phase CHAMBER and
    enterNext throws; fail() allowed from IDLE/ENTERED/FAILED (rewrites
    ENTERED); FAILED is terminal with no reset/resume (death in chamber =
    dead prototype); checkpoint aliases caller's mutable ammo/weapons;
    begin/enter throw IllegalStateException (crash-shaped, unlike SaveError).

## Baseline evidence
Prototype tests on unpatched 18e2f4e: 18 tests, 4 pass / 14 fail
(`baseline-suite.log`). Passes: canonical encode, 350-tic save/continue,
seam determinism/exactly-once, held-fire continue (cooldown re-establishes
prevFire — see finding 1 nuance). Failures include IndexOutOfBounds on
crafted shape, spawn 6291456 -> 10485760, demo [100,-128] -> [50,-50].

## Prototype patch (lane repo only)
- SNSV v13 appended block (old saves decode with defaults; hash untouched,
  so D5 anchor/checkpoint hashes cannot move): prevFire/heldFire/
  prevWeaponSlot, per-thing spawn xyz, burnSource/projBurn/projRip/
  projOwnerDefType, projHitIds, mover crush/silent/pairedSector,
  wall-scroller velocity/last-sector fields.
- restore(): full pre-validation before any mutation (parallel + optional
  list shapes, mover sector range); wrong shape -> false -> ShapeMismatch.
  Presence flags restored from any non-default section state.
- SaveCodec: trailing-byte/unknown-branch/mapIndex/skill/duplicate-blob
  rejection; equals includes config; apply() rejects profile/skill/seed
  mismatch as BadValue.
- VirtualSeam: rideTics<=0 -> READY at begin; fail() only mid-transit;
  defensive copy of carryover; checkpoint gains mode; SeamCheckpointCodec
  (deterministic, CRC32, toll-consistency check) for extension-blob storage;
  VirtualSeamTransit.restored() resume mid-ride without re-tolling.
- DemoCodec: encode preserves full i8 move bytes; decode rejects absent
  console player; encodeDemo() round-trips pause/save/special events.

## Prototype results
Patched lane: 43/43 pass (`patched-suite.log`) = 22 new hardening tests
(incl. frozen v12 fixture 1523 B restoring to hash fb0f8758..., seam
codec/resume, demo event round-trip) + GameTest + VirtualSeamTest +
DemoTest existing. Engine-core main compiles clean. stateHash untouched,
so D5 anchor/checkpoint hashes cannot move. `lane11.patch` (870 lines,
5 files) applies cleanly to 18e2f4e tree (dry-run verified). Main repo
untouched: HEAD still 18e2f4e, status clean.

## Not done / gaps for integration
- Host wiring: seam in EngineHost, checkpoint blob in save slots, load
  atomicity (validate before shell/sim swap), compatLevel+settings in SNSV
  (needs v14 decision), VANILLA_STRICT director strip decision.
- Old-version SNSV fixtures v1..v12 still owed (generate before v13 ships,
  or v12 fixture now and freeze it in tests).
- Full 209 suite + Android compile not run in lane (engine-core selected
  tests only; VM load). Patch must re-run full suite before PR11 update.
