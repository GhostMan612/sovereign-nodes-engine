# M7 Verification — Boom (Phase 01)

**Date:** 14 Dec 2026 · **Code commit:** `22dec98` on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no CI, unmerged;
main `fef4d04` untouched)
**Authorization:** Glenn 14 Dec 2026 07:22 CST — "Build M7: Boom next"
(roadmap M7).
**Routing:** Codex Brain INDEX + `vault/game-engine/` nodes first
(clean-room-protocol, wad-id24-formats-fuzz, deterministic-playsim-35hz).
**Clean-room:** Boom documentation only (DoomWiki linedef/sector/
MUSINFO articles, Eternity wiki DeHackEd/BEX reference). No Boom,
PrBoom, MBF, or GZDoom source consulted. Source log updated.

## Built

- **Compat plumbing** (`core/Profiles.kt`): `CompatLevel { VANILLA,
  BOOM }` stub for M8 MBF21/ID24. Boom features active only when
  profile is SOVEREIGN_EXTENDED **and** compat >= BOOM.
  VANILLA_STRICT is inert regardless of map content; the Boom
  section of `stateHash()` is appended only when the map actually
  uses Boom features, so vanilla/strict hashes never move.
- **Generalized linedef specials** (`core/Boom.kt`): all 20,608
  documented types decode as registry data — crushers 0x2F80,
  stairs 0x3000, lifts 0x3400, locked doors 0x3800, doors 0x3C00,
  ceilings 0x4000, floors 0x6000; trigger W1/WR/S1/SR/G1/GR/P1/PR,
  speed/delay tables, target/change/crush/model/monster bits,
  instant-opposite-direction rule, door kinds
  (odc/o/cdo/c), lock kinds incl. all-keys, lift targets incl.
  perpetual, stairs step/ignore-texture/alternating repeatable.
- **Generalized sector specials**: lighting bits 0-4, damage
  5/10/20%, secret 128, friction 256, pusher 512 — secret counting,
  floor damage, lighting, friction/wind gating all decode.
- **Extended types 142-269** (`engine-vanilla/BoomContent.kt`) +
  Doom II 138-141 (stay vanilla-gated) + missing vanilla 49:
  scroll variants + conveyors (carry player/things/voodoo),
  friction/wind/current/point pusher-pullers (things 5001/5002),
  transfer heights (fake floor/ceiling render copy, deep-water
  visual) + transfer floor/ceiling light, elevators (floor+ceiling
  together), donuts, silent preserve teleports, line teleports
  (incl. reversed; monsters-only player-inert), translucent lines
  (renderer dither), texture/type change (trigger + numeric model),
  toggle floor, lift perpetual/stop, light blink start, G1 exits,
  stairs 8/16+crush. **Sky transfer 271/272** (MBF-origin, labeled)
  renders per-sector sky texture + flip.
- **DEHACKED/BEX** (`core/Dehacked.kt`): Thing/Frame/Pointer/Sound/
  Ammo/Weapon/Cheat/Misc/Text/Sprite + [STRINGS]/[PARS]/[CODEPTR]/
  [SPRITES]/[SOUNDS]/[MUSIC]/[HELPER], typed errors, size caps,
  500-case fuzz. Application gated (strict inert): thing HP/speed/
  radius/height/pain/reaction/missile-damage/bits/ID#, weapon ammo
  type + ammo-per-shot, Misc BFG cells + initial health/bullets,
  ammo caps; frame/codepointer/sound/sprite/string/par data stored
  in registries; [PARS] feeds intermission. DEHACKED lump
  auto-applies in Android host (extended profile).
- **MUSINFO full** (`audio/Music.kt`): map sections, numbers 0-64,
  typed errors + fuzz; music-changer things 14100-14164 collected
  per sector, 30-tic delay state machine, 14100 returns to default;
  wired in Android host per tic.
- **Voodoo doll basics**: extra player-start things become dolls;
  conveyors carry them and crossing walk triggers activates them
  (scripting shape). Monster walk-trigger activation for
  monster-activate / monsters-only lines.
- **Saves**: SNSV v2 (Boom snapshot fields: sector specials, scroll
  offsets, voodoo positions, stairs direction); v1 saves decode
  with defaults.

## Verified

- **Tests 101/101** (engine-core 83, engine-vanilla 12, engine-ext 1,
  tools-wad 5), JUnit Platform Console, manual kotlinc (Gradle
  daemon/test-worker IPC broken in VM sandbox; laptop/CI
  `./gradlew test` UNVERIFIED). New: core BoomTest 7 (decode table
  incl. all 20,608, sector bits, generalized-floor gate proof,
  sector secret/damage gate, DEH fixture HP/weapon + strict inert,
  Text block + fuzz, MUSINFO + changer delay), vanilla BoomSimTest
  10 (table completeness, elevator, silent teleport, statics
  transfer/sky/friction/translucent + strict inert, conveyor +
  voodoo trigger, wind/pusher, music changers, locked door, donut/
  toggle).
- **Strict-inert proof**: generalized-floor fixture — Boom floor
  rises 24, VANILLA_STRICT and VANILLA-compat floors stay 0,
  strict hash == vanilla-compat hash, Boom hash differs.
- **Freedoom E1M1 regression** (workspace-only data, not committed):
  campaign run levelComplete, health 79, kills 5/17, hash
  `c74e56cd…` **unchanged**; intermission/status/automap frame
  hashes identical to M4; save/load/continue `ea36b2c3…` match.
  Audio OPL run: 103 events 0 missing, B `00bc18ec…` / OPL
  `16aae7f3…` identical to M6, peak -1.62 dBFS, playsim hash
  identical audio on/off.

## Assumed / partial (labeled in code)

- Scroller/conveyor rate = control linedef vector/32 per tic
  (documented proportionality; exact constant approximated);
  accelerative/wrt scrollers treated as static-rate.
- Friction factor mapped from linedef length (50-99%); wind/current/
  pusher force scaling approximated.
- Donut and numeric-model texture change approximated (first
  neighbor / surrounding sectors to target height); texture/type
  change applied at activation, not completion.
- Locked doors check key color only (card/skull distinction not
  modeled in M3 pickups); "all" = all three colors.
- Transfer floor/ceiling light stored; renderer still single sector
  light. Floor/ceiling scroll offsets tracked in state; flat
  rendering does not offset yet (wall scroll renders).
- Deep water: fake heights render; physics keeps real floor (no
  swim model yet).
- Voodoo dolls: carry + walk triggers only (no damage/pickup
  mirroring). Monsters-only teleports: player-inert; monster
  teleport-line crossing not yet routed.
- DEH frame/codepointer/sound/sprite overrides stored as data; full
  frame-state machine is M8. Thing numbering map covers registered
  subset; unmapped numbers skipped + counted.
- Crusher damage basic (10 per 4 tics under crushing ceiling);
  generalized crusher speed mapping labeled.
- Android EngineHost wiring (BoomContent, DEHACKED lump, MUSINFO
  changer) code-complete, NOT compiled — no Android SDK on VM, no
  APK. Laptop/device leg unchanged.

## Next

M8 MBF21 + DEHEXTRA per roadmap, Glenn's go-ahead. Decisions still
owed: D5 demo-sync bar, engine license, CI route, Android laptop
timing, director defaults/toll exact %.
