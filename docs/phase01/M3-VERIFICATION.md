# M3 Verification — Combat + Monster AI

Authorization: Glenn, 14 Dec 2026 02:13 CST, "Build M3 on the same
branch" (feat/phase01-m0-kotlin-doom-scaffold, draft PR #11).
Plan: `m3-combat-monster-ai-plan-2026-12-14.md` (workspace),
work orders M3-1..M3-8. Clean-room: documentation only
(`docs/clean-room/SOURCE-LOG.md` M3 rows); no Doom source consulted.

## What was built

- M3-1 Thing simulation core: skill-filtered spawning (incl.
  not-in-single-player flag), state machine
  (idle/chase/pain/dead/removed/projectile), momentum/friction,
  thing collision, corpses, stable IDs, former-human drops.
- M3-2 Sight/sound waking: REJECT quick-reject + geometric LOS with
  opening heights, sound-sector BFS honoring sound-block lines
  (6-sector falloff approximation), ambush ignores sound,
  wake-on-damage, last-known chase, infighting retarget.
- M3-3 Full vanilla roster as registry data (Doom I + II incl.
  Arch-vile resurrection/flame, Revenant homing, Mancubus/Cyberdemon
  3-way spread, Pain Elemental Lost Soul spawn, Icon of Sin
  spawner, Spider/Cyber, Wolfenstein SS, Commander Keen) plus
  ID24/Legacy roster (Ghoul/Banshee/Shocktrooper/Mindweaver/
  Vassago/Tyrant). Pain/death/gib, flying monsters.
- M3-4 Weapons as data: fist, chainsaw, pistol, shotgun, super
  shotgun, chaingun, rocket, plasma, BFG (40-tracer fan), ID24
  flamethrower + Calamity Blade (basic). Ammo/backpack caps,
  raise/switch, muzzle flash, autoaim basics (vertical snap).
- M3-5 Damage/health/pickups: green armor 1/3, blue 1/2 absorption;
  health/armor/ammo/weapon/key/powerup pickups; damaging floors;
  barrels with chain explosions; player death + respawn (pistol
  reset); kill/item/secret counters.
- M3-6 Projectiles/hitscan/splash: 4-substep projectile movement
  (no tunneling at max speed, seeded fixture), splash falloff,
  hitscan pellet spread.
- M3-7 Director prototype: `PrototypeDirector` in engine-core,
  active only in SOVEREIGN_EXTENDED with director-enabled mode
  (Continuous). Power score vs authored baseline, deficit budget,
  triggers (key pickup, 25/50/75% kills, tagged-sector entry),
  anchor spawns, elite grafts (Frenzied/Volatile/Summoner/Bulwark/
  Sniper), counter-composition by dominant ammo, Hell Escalates
  pool widening, decisions recorded in state hash. VANILLA_STRICT
  inertness proven by test (same fixture, zero decisions/spawns).
  Sovereign roster combat fields registered; Warden non-hostile +
  non-killable proven by test. Sovereign linedef range untouched.
- M3-8 Freedoom E1M1 completion + viewer: walk script directives
  `skill/fire/weapon/aim/shoot` (controllers; recorded ticcmds are
  replay truth), SNTC v2 stream carries skill; desktop viewer
  fire (Space/Ctrl) + weapon keys 1-7 + HUD title. Viewer compiles;
  visually unverified headless (Glenn laptop leg).

## Freedoom E1M1 completion (verified)

Script `docs/phase01/scripts/e1m1-complete.txt`, Freedoom 0.13.0
`freedoom1.wad` (workspace-only, not committed), skill 2
(Hey, Not Too Rough). Route: spawn -> zigzag pistol kills ->
north manual door -> shotgun from shotgun-guy drop (the placed
shotgun is multiplayer-only, flag 0x0010) -> west corridor ->
manual door -> west room -> north walk-over door -> exit room ->
exit switch.

- End: tic 1255, levelComplete=true, health 79, kills 5/17,
  items 11, secrets 0, end (-369.4, 1290.1).
- Final state SHA-256:
  `c74e56cdd2ff69b86691e884ed2cfe02a366e7d40ce320ceb47f11aee1b2883a`
- Run twice: identical end state; recorded SNTC replay hash match
  both runs.
- Frames eyeballed: zigzag (zombie in corridor), shotgun-drop,
  corridor, west-room, north, exit-room, complete (exit switch).
- Skill 4 (Ultra-Violence) same script: player dies at the north
  door fight (kills 6/46). Reported honestly; skill-2 completion
  is the M3-8 acceptance evidence, UV scripted completion is not
  claimed.

## Tests (verified, JUnit Platform Console, seeded offline deps)

60/60 pass: engine-core 52, engine-vanilla 2, engine-ext 1,
tools-wad 5 (QA D15 record for the M3 code commit).
CombatTest (12 new) covers: sight wake/chase/pistol kill; gunshot
wake through doorway + ambush ignores sound; infighting; imp
projectile + demon melee damage; Arch-vile resurrection, Pain
Elemental + Icon spawning; shotgun pickup/switch/blast + BFG;
pickups/armor/invulnerability/barrel chain; death/respawn
replay-exact; projectile no-tunnel (seeds 1..8); director strict
inert vs Continuous key wave + decision replay; Warden
non-hostile/non-killable; 10k-tic replay bit-exact with 120 active things.

Tic-cost profile: CombatTest 10k-tic replay fixture measured
3095 ms for 20000 sim-tics (2 sims x 10000) at 120 active things
on this VM, ~0.16 ms/tic, well inside the 28.6 ms tic budget;
render cost unchanged from M1/M2.

## Verified / assumed / untested

- Verified: full module test suite green (counts in QA record);
  E1M1 skill-2 completion + replay twice; director strict-inert;
  Warden proof; no-tunnel fixture.
- Assumed (documented approximations): monster accuracy/cooldown/
  pain probabilities, damage dice within documented bands, sound
  falloff depth, splash falloff, damaging-floor cadence, weapon
  refire/spread, director budget constants. Not demo-sync exact;
  D5 remains Glenn's call.
- Partial vs plan acceptance: per-monster arena fixtures and
  per-weapon damage-band tests are representative, not exhaustive
  (roster-wide behavior is data-driven through the same code paths
  the fixtures exercise); UV scripted E1M1 completion not achieved.
- Untested: `./gradlew test` (VM sandbox; laptop/CI leg owed),
  Android APK/device, desktop viewer visuals, commercial IWADs
  (by rule), UV scripted completion, full ID24 behavior polish,
  status bar/automap/menus/sound/saves (non-goals).

## Rollback

Revert the M3 commits on feat/phase01-m0-kotlin-doom-scaffold;
main (fef4d04) is untouched. PR #11 stays draft/unmerged (no CI).
