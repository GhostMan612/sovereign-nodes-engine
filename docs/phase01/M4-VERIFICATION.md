# M4 Verification — Full Game

Authorization: Glenn, 14 Dec 2026 02:54 CST, "Build M4 on the same
branch" (feat/phase01-m0-kotlin-doom-scaffold, draft PR #11).
Plan: `m4-full-game-plan-2026-12-14.md` (workspace), work orders
M4-1..M4-9. Clean-room: documentation only
(`docs/clean-room/SOURCE-LOG.md` M4 rows); no Doom source consulted.
Codex Brain vault/game-engine nodes routed first (deterministic
playsim accumulator clamp, FPS input to ticcmd, director at tic
boundaries).

## What was built

- M4-1 Game state machine (`game/GameShell.kt`): TITLE -> MAIN_MENU
  -> CHAPTER_SELECT -> SKILL_SELECT -> PLAYING <-> PAUSED/AUTOMAP ->
  INTERMISSION -> FINALE -> CAST, QUIT_CONFIRM, title-idle ATTRACT
  placeholder. Deterministic transitions, headless-tested.
- M4-2 Status bar/HUD (`game/Hud.kt`): STBAR + STF face patches from
  WAD when present, own 3x5 font otherwise; ammo/health/arms/face
  (health bands, pain grin, god face, dead face)/armor/keys/ammo
  counts, message line, palette shifts (damage 1-8, pickup 9-12,
  radsuit 13). Layout is SBARDEF-shaped data.
- M4-3 Automap: explored-sector lines (secret lines hidden until
  reveal), computer-map/cheat reveal, follow/zoom/pan/grid/markers,
  player arrow. Explored sectors tracked in simulator.
- M4-4 Intermission + finale: kills/items/secrets %, time vs par
  (documented par subset + labeled default), episode text lump names
  with our fallback lines, cast roster as data.
- M4-5 Save/load (`game/SaveGame.kt`): own "SNSV" v1 format, header
  (profile/door/flavor/mode/position/map/skill/seed), full playsim
  snapshot (things/movers/sectors/sides/line specials/RNG/director
  decisions/triggers/secrets/explored/dead-tics/noise state),
  extension blobs per namespace (stripped under VANILLA_STRICT),
  CRC32 trailer, typed errors (TooSmall/BadMagic/UnsupportedVersion/
  CrcMismatch/Truncated/BadValue/MapMismatch/ShapeMismatch/Io),
  atomic tmp+rename slots + quicksave.
- M4-6 Campaign advance + carryover (`game/CampaignProgress.kt`):
  locked order E1-E4/SIGIL/SIGIL II/Doom II/NRFTL/Plutonia/TNT/
  Legacy of Rust, secret-exit targets, 21 Master Levels branch
  overlay (discovery/completion tracking, return-to-next-map,
  nested Bad Dream, chapter-select UNDISCOVERED marking, named
  elites for finales + branches), Classic pistol-start chapters /
  Continuous toll (heavy ammo 1/3 inside locked 25-40%, bullets/
  shells 1/2, health/armor toward 100/0, weapons+backpack carry) /
  Power Fantasy no toll, NG+ flamethrower/Calamity Blade carry-back.
- M4-7 Dual-mode front doors: Campaign vs Engine menus, personal/
  public flavors, VANILLA_STRICT forces Classic/no-director.
- M4-8 Android shell (`app-android/android/`): Compose menus,
  SurfaceView indexed blit with palette shifts, SAF import to
  filesDir/wads/, touch overlay, gamepad/keyboard/mouse to TicCmd,
  DataStore settings, lifecycle pause accumulator reset, 35 Hz
  accumulator clamped to 4 catch-up tics. **Code-complete, NOT
  compiled** — no Android SDK on VM, no APK. Laptop/device leg:
  `docs/phase01/ANDROID-LAPTOP-LEG.md`.
- M4-9 Verification: `tools-wad campaign` headless run (below),
  desktop viewer status bar/automap/pause/palette (compiles,
  visually unverified headless).

## Freedoom campaign run (verified)

`tools-wad campaign freedoom1.wad docs/phase01/scripts/e1m1-complete.txt`
Freedoom 0.13.0 workspace-only, skill 2, Continuous/SOVEREIGN_EXTENDED:

- E1M1 complete, replay hash = M3 hash
  `c74e56cdd2ff69b86691e884ed2cfe02a366e7d40ce320ceb47f11aee1b2883a`
- Intermission: kills 29%, items 12%, secrets 0%, time 35s, par 30s;
  frame sha256 `a9828c0da2c68243bb65082878ed8db073db7a0bdd21010eb864ba9ef0009297`
- Advance E1M1 -> E1M2, carryover health 79, weapons
  fist/pistol/shotgun, bullets 86 (shotgun carried, asserted)
- E1M2 status frame sha256
  `56c85ea40102e01117626aca7b067cc0febf4d5079507b20561907876a7f8408`
  (eyeballed: STBAR, face, health 73 after 70 forward tics)
- E1M2 automap frame sha256
  `cedfcb69767e9169923394d5961d2ec06702abc6d2f6f969cf63ff7d43c983e3`
  (eyeballed: explored lines + status bar)
- Save/load/continue on E1M2 bit-exact, hash
  `ea36b2c3150f1222eaa76a58305c37755419144ad5cf4d49c23d28ae0c98b23a`

## Tests (verified, JUnit Platform Console, seeded offline deps)

68/68 pass: engine-core 60 (8 new GameTest), engine-vanilla 2,
engine-ext 1, tools-wad 5. GameTest covers full menu loop + attract,
status/automap/intermission golden determinism + palette shifts +
face selection, save/load/continue bit-exact (incl. dead-player
respawn state) + typed corruption + strict blob stripping + atomic
slots, toll math per mode + NG+, campaign order/branch/nested/
select/campaign-end, dual-mode doors, finale/cast/par.

## Verified / assumed / untested

- Verified: suite green; Freedoom E1M1->E1M2 advance + carryover;
  save/load/continue hash equality in test and campaign run;
  branch overlay fixture; golden frames deterministic + eyeballed.
- Assumed (labeled): SIGIL/NRFTL/Legacy map lump naming, par times
  beyond documented subset (default 180s), secret-exit table shape,
  toll exact fractions inside Glenn's locked band, HUD colors from
  documented palette structure, finale fallback text (ours).
- Partial: touch overlay is button-zone based, not full gesture
  pads; cast screen static index; attract is placeholder phase
  (SNTC playback host-side); import wizard = SAF import, pack
  building not yet automated.
- Untested/blockers: Android compile/APK/device (no SDK on VM —
  laptop leg specced), `./gradlew test` (VM sandbox), desktop
  viewer visuals, commercial IWADs (by rule), sound/music (M5),
  demo byte-compat (D5 Glenn's), engine license (Glenn's), no CI
  so PR #11 stays draft/unmerged.

## Rollback

Revert the M4 commits on feat/phase01-m0-kotlin-doom-scaffold;
main (fef4d04) is untouched. PR #11 stays draft/unmerged (no CI).
