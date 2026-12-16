# UltraDooM Master Plan 03 — Demo APK and Android UX

**Date:** 15 Dec 2026
**Status:** Blueprint for Glenn's review. No clone edits, no WAD/music files
touched or included.
**Companions:** `01-vision-two-flavors.md` (Tier 1 = demo proof),
`02-bake-pipeline-repo-drive.md` (bake mechanism this demo consumes)
**Sources read:** `ultradoom-demo-apk-wo-2026-12-15.md` (primary),
`byo-import-audit-2026-12-15.md`, `modern-display-modes-spec-2026-12-14.md`,
`pure-kotlin-doom-engine-spec-2026-12-13.md`.

Goal, in Glenn's shape: tap the UltraDooM icon → splash with © 2026 line →
title screen → working menu (**New Game / Load Game / Save Game /
Settings / Quit**) → playable baked demo level, with an attract-mode
recorded playthrough running in-engine when the title sits idle. Everything
baked in; no BYO, no SAF, no picker, no setup. This is the fastest
installed APK that proves the engine on Android — Tier 1 of doc 01. It
does not claim demo-sync (D5 is a separate, stricter gate) and it is not
the full campaign bake, which reuses this pipeline with more recipe rows.

Verified starting point (demo WO audit, head `3b7c8da`): Android shell is
code-complete but **has never compiled** (no SDK on VM; `app-android` is
still a JVM placeholder, real build file is a `.template`). Current UX is
the opposite of the goal: SAF import button + status column under the game
view, manifest label "Sovereign Nodes Engine", no icon/splash, menu items
Load/Options are dead stubs, no Save item, Quit returns to title instead
of exiting, touch cannot drive menus at all, attract phase renders the
title and never plays, `saveSettings()` exists but is never called. Every
item below maps to one of those gaps.

---

## 1. Deliverable definition

One installable personal-flavor APK, laptop-built, that:

1. Shows **UltraDooM** launcher icon + label; opens fullscreen landscape.
2. Splash: `ULTRADOOM`, `© 2026 <holder>. All rights reserved.` — holder
   text is one code constant (`COPYRIGHT_LINE`), exact wording confirmed
   by Glenn at build; ~1.2 s, tap/key to skip. Android 12+ splash API
   theme underneath so cold start never flashes a blank/wrong-brand frame.
3. Baked content loads with zero file picking. No import button, no status
   column, no reachable "no WAD loaded" state. Pack failure = fatal error
   screen naming the problem (doc 02 §3), never a picker fallback.
4. Title screen (baked TITLEPIC if official content; original UltraDooM
   title art otherwise — never the current "SOVEREIGN NODES ENGINE"
   fallback text). `PRESS ANY KEY`; a touch tap counts.
5. Main menu, exactly: **NEW GAME / LOAD GAME / SAVE GAME / SETTINGS /
   QUIT**. No dead buttons: Save from title (no game in progress) is
   greyed with reason or opens to "NO GAME IN PROGRESS"; Load with no
   saves shows an explicit empty state. Chapter Select/Trophies return
   with the campaign build, not the demo.
6. NEW GAME → skill select → baked demo level playable start-to-exit:
   move/look/fire/use/weapon/map, kills register, exit → intermission →
   clean return to title/menu.
7. **Attract demo:** title idle 15 s → recorded ticcmd playthrough of the
   demo level runs in-engine (SNTC stream, not video), `DEMO` overlay
   shown, stream end/level complete → back to title (re-arms idle loop).
   Any touch/key/gamepad input → title immediately, sim discarded.
8. LOAD/SAVE: quicksave + 3 named slots with metadata (map, skill,
   timestamp, empty state); exact restore of position/health/ammo/map/
   skill; survives app restart and update-over-install.
9. SETTINGS: music volume, SFX volume, display mode
   (RETRO/HD640/HD960/NATIVE per modern-display spec), skill default,
   touch opacity; applied live, persisted in DataStore, survive restart.
   Version + pack hash shown here (or About row) so Glenn and his brother
   can confirm identical builds.
10. QUIT → confirm → `finish()` actually exits to launcher. Pause menu
    (in-game): RESUME / SAVE GAME / SETTINGS / QUIT TO TITLE; Back from
    pause resumes.
11. Lifecycle: Home/resume with no sim jump, rotation without crash or
    state loss, audio-focus loss/gain handled, 35 tics/sec sustained with
    no catch-up spiral (existing accumulator caps at 4 catch-up tics —
    verified in host glue).

Out of scope for the demo: full campaign bake, Master branches, Hodges
dynamic music, MegaDooM loader, CI, license, Play release. In scope by
design: the bake manifest shape, menu/save/settings machinery, and attract
lifecycle are the same ones the campaign build will use.

## 2. Demo content decision (Glenn, one word)

- **FREEDOOM** (default if silent): Freedoom E1M1 baked, already verified
  completing headless (anchor hash `5eefbb22…`, HP100, replay match).
  Fastest provable APK; repo-safe content; attract stream recorded from
  our own scripted run.
- **OFFICIAL**: Glenn's own WAD baked on the laptop, E1M1, attract recorded
  in a laptop session; hashes into the manifest only, bytes never in git.
  Second build, same pipeline, once FREEDOOM has proven the shell — or
  first if Glenn says so.

Either way: no WAD bytes in git (repo guardrail), no SAF, identical UX.
The choice changes content, not code paths.

## 3. State machine (front door)

```
LAUNCH ─► SPLASH (© 2026, ≤1.2 s, skippable)
            │  pack verify fail ─► FATAL (named entry, Quit only)
            ▼
          TITLE ──idle 15 s──► ATTRACT (SNTC replay, DEMO overlay)
            ▲                     │ any input / stream end
            └─────────────────────┘
            │ any input
            ▼
        MAIN_MENU ─┬─ NEW GAME ─► SKILL_SELECT ─► PLAYING
                   ├─ LOAD GAME ─► LOAD_MENU ────► PLAYING (restored)
                   ├─ SAVE GAME ─► SAVE_MENU (or NO GAME IN PROGRESS)
                   ├─ SETTINGS ──► SETTINGS (live-apply, persisted)
                   └─ QUIT ──────► QUIT_CONFIRM ─► exit to launcher
        PLAYING ─► PAUSED (RESUME/SAVE/SETTINGS/QUIT TO TITLE)
                ─► AUTOMAP, INTERMISSION ─► TITLE/MAIN_MENU
```

Existing `GameShell` phases (TITLE/MAIN_MENU/CHAPTER_SELECT/SKILL_SELECT/
PLAYING/PAUSED/AUTOMAP/INTERMISSION/QUIT_CONFIRM/ATTRACT/TROPHIES —
verified) gain LOAD_MENU, SAVE_MENU, SETTINGS; demo flavor hides
CHAPTER_SELECT/TROPHIES. Menu cursor movement, LEFT/RIGHT value adjust in
Settings, and CONFIRM/BACK semantics are core logic (headless-testable),
not Compose-only behavior.

## 4. Input contract

- **Touch first** (Moto G, no gamepad, is the primary device): tap title/
  attract to advance; tap a menu row to select+confirm. Hit-testing uses
  row geometry constants shared between `Screens.drawMenu` and the touch
  handler so renderer and touch can never drift apart; rows are ≥48 dp
  effective targets after viewport scaling; swipe or on-screen ▲▼ as
  fallback if row taps prove fiddly on device. Gameplay keeps existing
  gesture pads (stick/look/fire/use/weapon/map) with opacity from
  Settings; overlay never covers menu screens.
- **Gamepad:** d-pad/stick navigate, confirm/back buttons, gameplay axes —
  existing wiring retained, extended to new phases.
- **Keyboard:** arrows/Enter/Esc navigate; WASD/QE/Space/Ctrl/1–7/Tab/F5/
  F9 gameplay — existing wiring retained.
- Any-input rules are uniform: splash skip, title advance, attract exit
  all accept touch, key, or gamepad. No screen is reachable that only one
  input class can leave. Back button: menu → previous screen; title →
  quit confirm; playing → pause; never an accidental app exit mid-game.

## 5. Identity

- Label `UltraDooM`, original adaptive icon (generated/vector mark, no id
  art) in `res/mipmap-anydpi-v26/` + legacy densities, `android:icon` set.
- `applicationId` `dev.sovereign.ultradoom` (personal; nothing is
  installed yet, so the identity change from the placeholder costs
  nothing). Sovereign Nodes flavor later gets a different applicationId —
  the two installs must coexist (doc 01 §2).
- Version `0.1.0-demo`, versionCode 1; every brother-bound build bumps
  versionCode, same signing key, so update-over-install preserves saves.
- Menu/title branding reads ULTRADOOM everywhere; "Sovereign Nodes" text
  appears nowhere in the demo front door.

## 6. Work items (dependency-ordered)

1. **WO-D1 Bake (demo pack):** personal flavor assets + `pack-manifest.json`
   + `verifyPersonalPack` fail-closed task (doc 02 §2); startup reads
   baked assets before `setContent`; Import button/status column removed
   from personal UI; `filesDir/wads` check deleted from personal path.
   *Depends on:* nothing but the clone being free (single-builder rule;
   D5 round in flight finishes first).
2. **WO-D2 Identity:** icon, splash theme + in-engine splash, title art,
   label/applicationId/version, `COPYRIGHT_LINE` constant.
   *Depends on:* Glenn's holder-line wording (placeholder constant until
   then; does not block code).
3. **WO-D3 Menu completion:** phases + slot metadata + save/load-to-slot
   (reusing `SaveSlots`/`SaveCodec`) + quit callback to `finish()` +
   touch menu hit-testing. Headless tests for transitions and slot
   metadata. *Depends on:* D1 (pack identity in save metadata).
4. **WO-D4 Attract:** record SNTC stream completing the demo level
   (watchable route: kills, door, exit); host starts sim on attract with
   stream seed/skill, one ticcmd/tic, `DEMO` overlay; determinism test
   replays baked stream headless to manifest final hash.
   *Depends on:* D1 (stream is a pack entry), content choice (§2).
5. **WO-D5 Settings persistence:** wire `saveSettings()` on every change;
   rows per §1.9; live-apply to audio/display; reload on start (read path
   already exists). *Depends on:* D3 settings phase.
6. **WO-D6 Laptop build + device acceptance:** template → real
   `app-android/build.gradle.kts`, `./gradlew test`,
   `:app-android:assemblePersonalDebug`, `adb install -r`, launch.
   Budget a first-compile fix loop (shell never compiled; Compose/
   DataStore API drift vs. pinned versions is the known risk).
   *Depends on:* D1–D5 green headless; laptop Android SDK leg.
7. **WO-D7 Records:** update `docs/phase01/ANDROID-LAPTOP-LEG.md` to the
   bake flow (superseding its SAF assumption), source-log row, QA D15
   JSON with device results labeled verified/untested, APK size + SHA-256
   + pack hash recorded. Push draft PR #11; no merge (no CI — standing
   rule). Baked assets never committed.

## 7. Acceptance checklist (Moto G 5G 2025; BLU View 5 second)

- [ ] Icon reads UltraDooM; tap → splash with © 2026 line → title, no
      picker, no status column, <3 s to title (cold start, measured).
- [ ] Tap → menu; all five items work by touch alone; gamepad and
      keyboard also drive every menu.
- [ ] NEW GAME → skill → demo level playable start-to-exit; intermission;
      clean return.
- [ ] Idle title 15 s → attract playthrough runs in-engine, completes/
      loops; tap exits to title; attract final hash matches manifest in
      headless test.
- [ ] SAVE in pause → kill app → relaunch → LOAD restores exact
      position/health/ammo/map/skill; empty-slot and no-game states are
      explicit, never dead buttons or crashes.
- [ ] SETTINGS changes audible/visible immediately and survive restart;
      each display mode renders, frame budget noted per mode.
- [ ] QUIT confirm exits to launcher; relaunch clean; Back-button
      behavior per §4 on every screen.
- [ ] Home/resume no sim jump; rotation no crash/state loss; audio-focus
      loss/gain clean; 35 tics/sec sustained, no catch-up spiral.
- [ ] Airplane-mode full run; no network permission requested.
- [ ] Pack-corruption test (debug build): named fatal screen, no picker.
- [ ] QA D15 JSON filed with APK size/SHA-256/pack hash and honest
      verified/untested labels; `git status` clean after build.

## 8. Dependencies and risks

```
D5 round in flight lands ─► clone free (single-builder)
content choice (§2) ──────► D1 demo pack ─► D3 menus ─► D5 settings
                              │            └► D4 attract stream
holder-line wording ───────► D2 identity (placeholder until Glenn confirms)
D1–D5 headless green ──────► D6 laptop compile ─► device acceptance ─► D7 records
Tier 1 green ──────────────► Tier 2 campaign bake (doc 02) ─► brother handoff
```

Risks, stated plainly: first Android compile unknowns (the shell has
never built — expect errors, budget the loop); touch hit-test drift vs.
overlay scaling (mitigated by shared geometry constants + device check);
official-content path needs a laptop recording session (FREEDOOM path
avoids it); AGP/plugin resolution on laptop network. None of these block
starting D1–D3 headless.

Decisions for Glenn (defaults if silent): demo content FREEDOOM vs.
OFFICIAL (default FREEDOOM first, OFFICIAL second build); exact © 2026
holder line; icon art direction (generated mark vs. text-only). None
block D1–D3.
