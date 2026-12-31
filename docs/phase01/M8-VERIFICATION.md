# M8 Verification — MBF21 + DEHEXTRA (Phase 01)

**Date:** 14 Dec 2026 · **Code commit:** `53694b8` on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no CI, unmerged;
main `fef4d04` untouched)
**Authorization:** Glenn 14 Dec 2026 08:11 CST "Build M8: MBF21 +
DEHEXTRA on this plan"; fresh go-ahead 08:17 CST after the first
builder stopped cleanly on an execution-risk flag at the clone step
(nothing built/changed by that run; spec verification reused).
**Routing:** Codex Brain INDEX + `vault/game-engine/` nodes first
(clean-room-protocol, wad-id24-formats-fuzz, deterministic-playsim-35hz).
**Clean-room:** MBF21 specification document + DoomWiki
MBF21/DEHEXTRA/codepointer/sector articles + Eternity wiki DeHackEd/BEX
reference only (prose/tables). No MBF, DSDA-Doom, PrBoom, GZDoom, or
GPL Doom source consulted. Source log updated.

## Built

- **Compat plumbing** (`core/Profiles.kt`): `CompatLevel { VANILLA,
  BOOM, MBF21 }` (ID24 lands M9). MBF21 active only when profile is
  SOVEREIGN_EXTENDED **and** compat >= MBF21. The MBF21 section of
  `stateHash()` (marker `0xB021`) is appended only when MBF21 is
  active **and** MBF21 state is actually present, so strict/Boom
  hashes are structurally untouched.
- **DEH frame machine** (`core/Mbf21.kt`, `core/Dehacked.kt`,
  `sim/Simulator.kt`): M7-parsed Frame blocks execute — state chains,
  durations (SKILL5FAST halves on skill 5), next-state, pain/sight
  entry frames (initial/first-moving/injury/close/far/death/
  exploding/respawn), chain-end falls back to table AI (labeled).
  Codepointers dispatch through the `actions` registry (Sovereign
  content registers its own; no hardcoded switch). Weapon frame
  chains execute with RefireTo fire-held rule; ConsumeAmmo in-chain.
- **MBF21 codepointers as registry data**: SpawnObject,
  MonsterProjectile/BulletAttack/MeleeAttack, RadiusDamage,
  NoiseAlert, HealChase, Seek/Find/ClearTracer, JumpIfHealthBelow/
  TargetInSight/TargetCloser/TracerCloser/FlagsSet/NoAmmo,
  Add/RemoveFlags, LineEffect, WeaponProjectile/BulletAttack/
  MeleeAttack/Sound/Alert/Jump, ConsumeAmmo, CheckAmmo, RefireTo,
  GunFlashTo — documented arg layouts; excess non-zero args counted
  as spec errors in the apply report, not fatal.
- **MBF21 thing bits** wired: LOGRAV (1/8 gravity), SHORTMRANGE
  (896-unit missile gate), DMGIGNORED, NORADIUSDMG/FORCERADIUSDMG,
  HIGHERMPROB (37.5% floor), RANGEHALF, NOTHRESHOLD (100-tic
  infight threshold), LONGMELEE, BOSS (splash immunity + full-volume
  cosmetic), MAP07BOSS1/2 + E1M8/E2M8/E3M8/E4M6/E4M8 boss triggers,
  RIP (damage once per thing, pass through), FULLVOLSOUND
  (cosmetic-only). Groups: infighting/projectile (negative = harms
  species)/splash. Vanilla roster carries documented bits +
  DeHackEd numbers as data. Weapon bits: NOTHRUST, SILENT,
  NOAUTOFIRE, AUTOSWITCHFROM, NOAUTOSWITCHTO wired; FLEEMELEE
  stored-inert (labeled).
- **DEHEXTRA ranges**: states 1089-3999, things DeHackEd 151-250
  created as new registry definitions at MBF21 only (ID # or
  fallback editor allocation 20000+; never replaces an already
  registered editor number — reserved Sovereign 3100-3199 and ID24
  3007-3014 are collision-safe), sprites 145-244 / sounds 500-699
  range-checked and counted out-of-range.
- **Friendly monsters + options**: MBF friend flag (map flag 0x80,
  DEH Bits FRIEND, [HELPER]) — deterministic nearest-hostile
  acquisition, never targets player/friendly, excluded from kill
  total and director anchors; beta Lost Soul option (default off,
  profile-gated) charges at spawn. Replay-exact (playsim RNG only).
- **MBF21 map features**: sector bits 4096 alternate damage (kill /
  kill-regardless / kill+exit / kill+secret-exit) and 8192 kill
  grounded monsters; linedef flags 4096 block land monsters (flyers
  pass) / 8192 block players; scrollers 1024-1026 registered
  MBF21-gated (exact assignment labeled approximation).
- **M7 partials triage (M8-7) — all five closed**: voodoo doll
  damage mirroring (damaging floor, crusher, hitscan, splash);
  monsters-only/silent/line teleport routing for monster actors
  (incl. portal emergence-side fix, M7 same-side emergence was
  untested); key card/skull split (pickups track color+kind,
  generalized locks 1-3 card / 4-6 skull unless sk=ck, vanilla
  doors accept either); transfer floor/ceiling light rendered;
  floor/ceiling scroll offsets rendered.
- **Saves**: SNSV v3 (key kinds, per-thing frame/tracer/friendly/
  flags/threshold, weapon frame); v1/v2 decode with defaults.
- **Android host**: DEHACKED lump applies at MBF21 compat, simulator
  constructed at MBF21 (code-complete, NOT compiled — no SDK).

## Verified

- **Tests 116/116** (engine-core 84, engine-vanilla 26, engine-ext 1,
  tools-wad 5), JUnit Platform Console, manual kotlinc (Gradle
  daemon/test-worker IPC broken in VM sandbox; laptop/CI
  `./gradlew test` UNVERIFIED). New: vanilla Mbf21Test 14
  (three-level strict-inert hash proof, DEHEXTRA creation/ranges/
  reserved collision/excess args, frame machine spawn/attack/pain/
  death/conditional jump, codepointer set flags/tracer/heal/noise/
  line-effect/melee, weapon frame chain consume/refire/check-ammo/
  sound, bits+groups incl. MAP07 boss trigger, friendly + beta
  soul, sector bits, linedef flags + scrollers gated, key split,
  voodoo mirroring + monster teleport routing, weapon bits, save
  v3 roundtrip + replay determinism, 500-case DEH fuzz extended),
  core Mbf21RenderTest 1 (transfer light + scroll change frame,
  defaults unchanged).
- **Three-level strict-inert proof**: no-DEH fixture hash identical
  across VANILLA_STRICT == extended/VANILLA == extended/BOOM ==
  extended/MBF21; DEH fixture hash differs Boom vs MBF21; strict
  DEH application inert.
- **Freedoom E1M1 regression** (workspace-only data, not committed):
  campaign levelComplete, health 79, kills 5/17, hash `c74e56cd…`
  **unchanged**; replay match; intermission `a9828c0d…`, E1M2 status
  `56c85ea4…`, automap `cedfcb69…` identical to M4; save/load/
  continue `ea36b2c3…` match. Audio OPL: 103 events 0 missing,
  B `00bc18ec…` / OPL `16aae7f3…` identical to M6, peak -1.62 dBFS,
  playsim hash identical audio on/off.
- **Banned-symbol scan** (`P_Check|R_Render|G_Ticker|mobj_t|fixed_t|
  #include`) over all module sources: 0 hits.

## Assumed / partial (labeled in code)

- Scroller 1024-1026 assignment (floor/ceiling/floor+carry) is an
  approximation; exact assignment not re-verified this run.
- RANGEHALF/LONGMELEE/thrust/SeekTracer scaling, frame-driven chase
  movement reuse, LineEffect tag matching, pitch offsets, beta-soul
  charge shape: documented shapes, exact constants approximated.
- FLEEMELEE stored-inert; Rip sound stored, not played;
  FULLVOLSOUND cosmetic-only (no audio routing yet).
- betaLostSoul option is constructor-level; not persisted in save
  header (snapshot state round-trips; option re-supplied by host).
- Android EngineHost wiring code-complete, NOT compiled — no Android
  SDK on VM, no APK. Laptop/device leg unchanged (M11).

## Next

M9 ID24 completion per roadmap (UMAPINFO, GAMECONF, SBARDEF real,
SKYDEFS, DEMOLOOP, ID24HACKED, texture/flat interchange completion,
floor/ceiling transforms, music-change specials, Legacy polish),
Glenn's go-ahead. Decisions still owed: D5 demo-sync bar, engine
license, CI route, Android laptop timing, director defaults/toll
exact %.
