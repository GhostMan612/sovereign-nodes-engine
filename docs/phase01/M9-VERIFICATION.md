# M9 Verification — ID24 Completion (Phase 01)

**Date:** 14 Dec 2026 · **Code commit:** `faa2654` on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no CI, unmerged;
main `fef4d04` untouched)
**Authorization:** Glenn 14 Dec 2026 08:57 CST "Build M9: ID24
completion next".
**Routing:** Codex Brain INDEX + `vault/game-engine/` nodes first
(clean-room-protocol, wad-id24-formats-fuzz, deterministic-playsim-35hz).
**Clean-room:** ID24 specification documentation (CC0) via DoomWiki
ID24/UMAPINFO/GAMECONF/SBARDEF/SKYDEFS/DEMOLOOP/ID24HACKED articles
(prose/tables only). No KEX, GZDoom/UZDoom, DSDA-Doom, or GPL Doom
source consulted. Source log updated.

**Correction recorded:** the roadmap's assumed ID24 thing range
3007-3014 was wrong. Verified editor numbers are **36864-36917**
(Ghoul 36864 … Incinerator pickup 36917); map THINGS stores them as
signed 16-bit and the loader already normalized via u16 read. All
registrations, sprite prefixes, DEHEXTRA collision range, and tests
use the verified numbers.

## Built

- **Compat plumbing** (`core/Profiles.kt`): `CompatLevel { VANILLA,
  BOOM, MBF21, ID24 }`; ID24 active only SOVEREIGN_EXTENDED + compat
  >= ID24 (implies Boom+MBF21). ID24 hash section (marker `0x1D24`)
  appended only when ID24 active **and** ID24 state present.
- **`core/Id24.kt` (new):** own JSON parser (depth cap 64, node cap
  200k, typed errors, fuzz-safe); JSON envelope
  `{type,version,metadata,data}`; **GAMECONF** parse+merge (additive
  pwads/options, max executable/mode, compat mapping, schema errors:
  iwad path, unknown executable/mode, <4 player translations);
  **DEMOLOOP** attract entries; **SKYDEFS** + deterministic cosmetic
  fire sky (xorshift32, >=64 priming iterations); **SBARDEF** element
  tree with validation (empty conditions = error, condition types
  0-18, number types 0-7, font types 0-2); **UMAPINFO** text parser
  (clear semantics, bossaction/bossactionednum, episode max 8,
  enteranim/exitanim, unknown keys kept as extras); **Id24Things**
  table 36864-36917 (54 entries) + editor-range creation rules;
  **Id24Specials** — 51 reserved specials 2048-2098 as registry data;
  `Id24Lumps.loadInto` (per-lump errors recorded, never crashes).
- **UMAPINFO into campaign** (`game/CampaignProgress.kt`,
  `game/GameShell.kt`): episode definitions walk the next-chain
  (max 8, endgame stops); partime override; DEMOLOOP attract cycling
  (art hold = duration x 35 tics, demo waits for finish signal).
  Locked campaign order untouched.
- **SBARDEF real HUD** (`game/Hud.kt`): element-tree renderer
  (canvas/graphic/animation/face/facebg/number/percentage), font
  glyphs, number sources 0-7, conditions 0-18; weapon slots updated
  (8 flamethrower, 9 calamity-blade — order labeled assumed).
- **SKYDEFS rendering** (`render/Renderer.kt`): flatmapping ->
  per-sector sky -> default chain; normal mid/scroll/scale, fire sky
  stepped by tic, foreground layer. Renderer defaults keep the exact
  M1 path (golden frames unchanged, core tests pass).
- **Texture/flat interchange completion** (`wad/Graphics.kt`,
  `render/Renderer.kt`): flat falls back flat -> texture -> picture
  -> checker; non-4096 square flat lumps accepted; wall textures on
  floors tile whole dimensions; transparent texel on solid surface
  renders palette 0 (masked keeps transparency).
- **Floor/ceiling transforms + sector tinting + both-sides scroll**
  (specials 2048-2056 / 2075-2081 / 2082-2086): sector render fields
  (offset/rotation/colormap) keyed into visplanes; sampling applies
  offset+rotation; tint colormap lump applied after shade (labeled
  approximation); wall scrollers per tic.
- **Music-change + reset-exit specials** (2057-2074, 2087-2098):
  loop/once/loop-or-reset/once-or-reset classes, upper/lower texture
  lump names, immediate (no MUSINFO delay), missing lump = no change;
  reset exits force pistol-start carryover regardless of mode.
  AudioEngine routes MusicChange immediately; ambient emitters play
  positional DMX lumps.
- **Legacy roster polish** (`engine-vanilla/VanillaContent.kt`):
  Ghoul 50 flying missile, Banshee 100 explodes on death/contact,
  Shocktrooper 100 plasma burst, Mindweaver 500 hitscan pellets,
  Vassago 1000 flying burning fireballs (burn DoT), Tyrant/Boss1/
  Boss2 1000 burst+splash; decorations/obstacles/lights/ambient/
  fuel/Heatwave/Incinerator things registered. Combat values are
  data-driven (burst/pellets/splash/homing/burn from definition);
  ID24-range polish gated on ID24 active so lower levels keep M8
  behavior on the same map. Boss actions (UMAPINFO bossaction/
  bossactionednum) fire on last-of-type death; Tyrant Boss1/2 use
  MAP07-shape 666/667.
- **Flamethrower / Calamity Blade full behavior:** burn + projectile
  life (flamethrower), front-arc melee + wave projectile (blade),
  gated ID24; below ID24 they keep M3 basic behavior.
- **ID24HACKED** (`core/Dehacked.kt`): negative + USER_ mnemonic
  block indices (synthetic allocation recorded), thing fields
  (respawn behavior, dropped item, pickup item type, ID24 bits,
  pickup ammo category, self-damage factor), block index inside
  36864-36917 addresses that thing (labeled interpretation),
  creation refused in modify-only/impl-defined editor ranges
  (counted), weapon indices 9/10 = flamethrower/calamity-blade
  (assumed order, labeled), inert below ID24.
- **Nightmare respawn** (~12 s at spawn, documented behavior
  previously missing; all compat levels at skill 5, ID24HACKED
  behavior 1=never / 2=always overrides at ID24).
- **SNSV v4** (`game/SaveGame.kt`): ID24 snapshot fields appended;
  v1-v3 decode with defaults.
- **Android host** (`app-android/.../EngineHost.kt`): ID24 lump
  loading, DEMOLOOP/UMAPINFO wiring, DEHACKED+ID24HACKED at ID24
  compat, SKYDEFS/SBARDEF render path — code-complete, **not
  compiled** (no Android SDK on VM), no APK.

## Verified

- Manual kotlinc (seeded compiler embeddable; Gradle daemon IPC
  broken in VM sandbox) all modules main+test; JUnit Platform
  Console per module: **core 93, vanilla 33, ext 1, tools 5 =
  132/132 pass, 0 failed** (M8 was 116; +9 core Id24Test, +7 vanilla
  Id24SimTest). Note: workspace disk quota (EDQUOT, transient,
  parallel work) blocked class output mid-build; classes were built
  on tmpfs for this run only, sources unchanged. Old milestone
  class/audio-render outputs and toolchain archives were deleted to
  relieve quota (regenerable; hashes in prior reports).
- **Four-level inert proof** (Id24SimTest): on an ID24-content map,
  VANILLA_STRICT == ext/VANILLA == BOOM == MBF21 hashes, ID24
  differs. Strict/Boom/MBF21 structurally untouched.
- **Synthetic ID24 fixture WAD end-to-end:** own WAD builder —
  GAMECONF/UMAPINFO/SBARDEF/SKYDEFS/DEMOLOOP + MAP01 arena, THINGS
  with signed editor numbers normalized (36864/36869), ambient
  emitter sounds, UMAPINFO music applied.
- **Fuzz:** 500-case JSON mutation x 5 parsers + 500 UMAPINFO +
  200 random-bytes inputs — typed results, no throws.
- **Freedoom 0.13.0 regressions** (workspace-only, never committed):
  E1M1 campaign levelComplete health 79 kills 5/17 hash
  `c74e56cd…` unchanged, replay match, intermission 29%/12%/0%,
  save/load/continue `ea36b2c3…` match; audio cosmetic proof
  (playsim hash identical audio on/off), peak -1.67 dBFS under
  -1.5 dBTP ceiling.
- Banned-symbol scan `P_Check|R_Render|G_Ticker|mobj_t|fixed_t|#include`
  = 0 hits.

## Honest partials / approximations (labeled in code)

- Transform offset vector = control-line direction, rotation = line
  angle (interpretation of spec prose); plane rotation convention
  labeled. Tint applied after shade. Fire-sky scroll units, ambient
  stagger period (140 tics) and ambient lump names (DSAMBIENT1/2/3,
  DSPRTCLS) are our conventions.
- SBARDEF key-spelling aliases accepted tolerantly; item-ownership
  conditions mapped to a subset (keys/backpack/berserk/invuln/
  radsuit); session/mode/version values labeled.
- Weapon slot order 8=flamethrower, 9=calamity-blade and DEH weapon
  indices 9/10 assumed. ID24HACKED field-name aliases tolerant;
  block-index-in-ID24-range addressing is an interpretation.
- Legacy damage/cadence/burn numbers are documented-shape
  approximations, not silicon/spec-exact. Boss action with no
  matching tagged line is a no-op (labeled).
- Ambient things consume a thing id at ID24 (hash differs from lower
  levels by design; lower levels mutually identical).
- Android uncompiled; `./gradlew test` laptop/CI verification still
  owed. No CI, so PR #11 stays draft unmerged per standing rule.

## Risks / rollback

- Risk: ID24 spec interpretations above could diverge from real
  Legacy of Rust data (no commercial WAD available/allowed here);
  synthetic fixture is the only end-to-end proof. Mitigation: all
  values are registry data, correctable without code forks.
- Rollback: revert `faa2654` (single feat commit on the Phase 01
  branch); M8 head `a811e51` is the prior verified state. Saves:
  v4 files will not load on M8 code (version byte 4); v1-v3 still
  load on M9.
