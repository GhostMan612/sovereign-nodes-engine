# UltraDooM Master Plan 01 — Vision and the Two Flavors

**Date:** 15 Dec 2026
**Status:** Blueprint for Glenn's review. No clone edits, no WAD/music files
touched or included.
**Companions:** `02-bake-pipeline-repo-drive.md`,
`03-demo-apk-android-ux.md`
**Sources read:** `pure-kotlin-doom-engine-spec-2026-12-13.md` (incl.
Amendments 4–5), `byo-import-audit-2026-12-15.md`,
`ultradoom-demo-apk-wo-2026-12-15.md`,
`sovereign-doom-work-orders-dynamic-music-2026-12-15.md`,
`modern-display-modes-spec-2026-12-14.md`,
`lane-b-licensing-options-2026-12-15.md`,
`master-levels-hidden-placement-2026-12-14.md`, and the Doom-engine topic
memory through D5 round 27 / PR #11 head `36a436c`.

Claim labels follow Glenn's rule: **verified** = checked in a source above,
**assumed** = design proposal in this blueprint, **untested** = needs a
laptop/device run. Nothing here claims demo-sync, an installed APK, or a
finished bake pipeline — none of those exist yet (verified: BYO audit,
15 Dec).

---

## 1. The vision in one paragraph

One pure-Kotlin, clean-room engine (Sovereign Nodes Engine, Route B — no
linuxdoom/Chocolate/Mocha/Managed Doom/GZDoom source read or copied) proves
itself first as **UltraDooM**: a personal, private Android game where Glenn's
own classic-Doom campaign is already baked into the APK. Tap the icon,
splash, title, menu, play. No bring-your-own-files step, no SAF picker, no
import wizard, no chapter setup, no accounts, no network. The same signed
APK can be handed directly to Glenn's brother; he installs and plays, with
nothing to hunt for. Only after UltraDooM has proven the engine on real
hardware and real content does the second flavor, **Sovereign Nodes**, get
built as its own standalone game on that proven engine, with original
content we own. UltraDooM is the proof; Sovereign Nodes is the purpose.
Reversing that order is how the Sovereign game would inherit an unproven
playsim, an uncompiled Android shell, and an unbuilt content pipeline all at
once.

## 2. What "two flavors" means — and what it no longer means

Older documents use "flavor" for the Gradle distribution split
(`personal` / `public`) and describe a public Freedoom build with a one-time
import wizard. Glenn's 15 Dec correction supersedes that for the current
plan: **knock out the BYO requirement entirely** (verified: BYO audit
"Correction / target"). So this blueprint defines the two flavors as the two
*products*, and treats distribution as a separate, currently single-class
axis:

| Axis | Flavor 1 — now | Flavor 2 — second |
|---|---|---|
| Product | **UltraDooM** (unified classic campaign) | **Sovereign Nodes** (standalone original game) |
| Content | Glenn's own WADs + personal music deck, baked in | Original levels/roster/music we own, baked in |
| Audience | Glenn + his brother, private handoff only | Glenn's call later; not decided here |
| Engine profile | `VANILLA_STRICT` for proof, `SOVEREIGN_EXTENDED` for campaign modes (Continuous/Power Fantasy, director, elites) | `SOVEREIGN_EXTENDED` native; strict profile stays available as regression reference |
| Identity | Own label/icon/applicationId/saves namespace | Different label/icon/applicationId/saves namespace — installing one must never overwrite the other |
| Front door | Splash → title → New/Load/Save/Settings/Quit → attract demo (doc 03) | Its own front door, designed when its turn comes; reuses menu/save/settings machinery |
| Proof role | Proves renderer, playsim, Android shell, bake pipeline, saves, audio on device | Consumes the proof; adds genealogy-driven content on top |

Distribution rules that apply to Flavor 1 today:

- **Personal/private only.** Never repo, never Play, never public link,
  never shared Drive (verified: BYO audit; lane-B licensing doc). Direct
  private handoff to Glenn's brother is the only distribution.
- **No BYO/SAF surface at all** in the personal build: no picker, no import
  button, no "no WAD loaded" state, no first-run setup. A missing/corrupt
  baked pack is a fatal error screen, never a fallback to file picking.
- **Public/Freedoom flavor is parked, not built.** If Glenn revives it, it
  is a separate decision with its own content (Freedoom/original only, zero
  personal-pack bytes, asserted by APK listing) and its own UX ruling. It
  must not be used as a reason to keep import code alive in the personal
  build. During transition the existing name-only `personal`/`public`
  Gradle flavors (verified: they differ in name only today) may stay as
  scaffolding, but `public` ships nothing until Glenn says so.
- **MegaDooM** (WAD-loader/megawad mode, name locked 14 Dec) is likewise
  not part of the demo or first campaign proof. A loader mode is by
  definition a BYO surface; it returns, if at all, as its own later
  decision and never inside the seamless personal front door.

## 3. Sequence: three proof tiers, then Sovereign Nodes

"Prove the engine" is not one gate. Conflating the tiers is how a playable
demo gets oversold as byte-for-byte vanilla. The tiers, in order:

### Tier 1 — Demo proof (doc 03)
One baked demo level in an installed APK on the Moto G 5G (2025): splash
with © 2026 line, title, full working menu (New/Load/Save/Settings/Quit),
attract-mode recorded playthrough running in-engine, save/load surviving
restart, settings persisting, quit actually exiting, airplane-mode play.
This proves the Android shell compiles, installs, renders, takes touch/
gamepad/keyboard input, and runs the deterministic sim on hardware.
**It does not prove demo-sync** and must never be described that way.

### Tier 2 — Campaign proof (doc 02)
The full baked campaign resolves from the pack with zero setup: locked
chapter order E1→E2→E3→E4→SIGIL→SIGIL II→Doom II→No Rest for the Living→
Plutonia→TNT→Legacy of Rust, all 21 Master Levels as hidden secret
branches off their locked hosts (incl. nested Bad Dream inside Express
Elevator), chapter-boundary WAD-set swaps with carryover/director state
intact, dynamic ambience↔classic music deck, and a signed update APK that
installs over the brother's copy without losing saves. This proves the
content pipeline and the game Glenn actually wants to play.

### Tier 3 — Strict proof (D5)
The strict demo-sync corpus goes 8/8. Verified state: corpus is 0/8 through
round 27 (head `36a436c`, 192/192 tests, eight-death aggregate 6977, E1M1
anchor hash `5eefbb22`); rounds 19–25 exhausted the draw-consumer
candidates, round 26 relocated the hunt to player path drift, round 27
falsified the movement forms, round 28 (weapon aim form) is planned.
D5 gates the v1.0 / "byte-for-byte ID24 Doom" claim — **not** the Tier 1
demo APK, which uses our own recorded attract stream (sync guaranteed by
construction). The bar does not move without Glenn; if the plateau
persists, the decision point is expanding the corpus for more signal
before relaxing anything (verified: dynamic-music WO-01).

### Then — Sovereign Nodes (Flavor 2)
Starts only when Tier 1 + Tier 2 are green on device and Tier 3 is either
green or explicitly re-scoped by Glenn. It builds on `engine-ext`
registries (things/states/weapons/AI/specials/HUD/audio), the director,
and the M10 Sovereign prototype seed (gap→demon spawning, sealed unnamed
concordance ingestion, Warden consent aura, trophies — verified built,
145/145 at M10) — but M10 is a seed, not the game. Its levels come from
the original-level lane (clean-room aggregate metrics → generation formula
→ generator/editor → playability validation → curated swarm production,
WO-07…WO-11 in the dynamic-music doc); no official map geometry, music,
or assets ever cross into it. Genealogy data stays sealed/consent-gated
per the standing Living Nodes rules; living people are never killable
content (the Warden rule is the template).

## 4. Non-negotiables (all flavors, all tiers)

1. **Clean-room Route B.** Behavior from documentation/black-box only;
   per-module source log. ID24 spec docs are CC0 and are the architecture
   reference; GPL Doom code is never read.
2. **Content law.** Commercial WAD/music data lives only in Glenn's local
   bake vault and inside the personal APK. Never in git, never in a public
   build, never in generated Sovereign levels, never on shared Drive.
   Aggregate metrics may cross the wall; layouts/assets never do.
3. **Determinism contract.** 35-tic fixed-point sim; display modes,
   interpolation, dynamic music, and director cosmetics are hash-proven
   cosmetic (playsim hash identical on/off). `VANILLA_STRICT` stays
   320×200 golden-reference; modern display is `SOVEREIGN_EXTENDED`.
4. **Offline, local ownership.** No account, server, telemetry, or network
   permission needed to play. Saves and settings are app-private and
   survive updates (same applicationId + signing key).
5. **Honest labels.** Every status claim is verified/assumed/untested.
   "Built" on the VM (M0–M12, headless tests) is not "compiled on Android"
   and neither is "played on device." The Android shell is code-complete
   and has never compiled (verified: demo WO audit) — Tier 1 exists to
   close exactly that gap.
6. **Standing repo rules.** Draft PR #11 stays unmerged until CI exists
   and is green + MERGEABLE/CLEAN, or Glenn grants a named no-CI
   exception; squash-merge, prune branch only after confirmed merge.
   Engine license is still Glenn's open call (MPL-2.0 recommended in
   lane-B research, nothing applied); UltraDooM/MegaDooM remain
   personal-build names, Sovereign Nodes Engine is the public-clean name.

## 5. What exists vs. what this plan must build

Verified present (headless/VM): M0–M12 engine milestones (renderer, sim,
combat/AI, Boom/MBF21/ID24 compat, director, Sovereign seed, modern
display modes), campaign/branch data for 11 chapters + 21 branches,
`WadParser.merge()` (later-wins, currently only exercised by tests),
SNTC ticcmd record/replay, SNSV saves, FM/OPL music from WAD lumps,
`-1.5 dBTP` limiter, Android shell code (Compose + SurfaceView, gesture
pads, gamepad/keyboard, DataStore read path).

Verified absent (the work): bake pipeline and pack manifest; multi-WAD
chapter/branch routing in the host (today: one in-memory WAD, synthetic
`BRANCH:<file>` names that cannot resolve); baked-asset startup (today:
SAF import + `filesDir/wads/freedoom1.wad` check); UltraDooM identity
(icon/splash/label/applicationId); working Load/Save/Settings menu phases
(today: dead stubs, `saveSettings()` never called); touch-driven menus;
attract mode that actually plays (today: title idle → renders title);
streamed ambience deck + intensity crossfade; signing/update story; CI;
license. Docs 02–03 turn each absence into an owned work item with
acceptance criteria.

## 6. Acceptance for this vision doc

- [ ] Glenn confirms the two-flavor definition (§2), incl. public/Freedoom
      and MegaDooM parked rather than deleted.
- [ ] Glenn confirms tier order and that Tier 1 demo does not wait for D5,
      while the v1.0/byte-for-byte claim does.
- [ ] Glenn confirms audience: personal APK for Glenn + brother only,
      direct handoff, no Drive/Play/public link.
- [ ] Open calls carried forward, one at a time: exact © 2026 holder line;
      demo content source (Freedoom first vs. official WAD first — doc 03
      §2); engine license; dynamic-music defaults per campaign mode;
      whether public flavor ever revives.

## 7. Dependencies

```
Tier 1 demo APK (doc 03) ──► Tier 2 campaign bake (doc 02) ──► brother handoff
        │                              │
        └── Android compile leg        └── laptop content inventory (Glenn's files)
D5 rounds (single-builder) ───────────► Tier 3 strict proof ──► v1.0 claim
Tier 1+2 green (+ Tier 3 green or Glenn re-scope) ──► Sovereign Nodes flavor
License + CI (Glenn calls) ───────────► PR #11 merge ──► any public release
```

Single-builder rule on the engine clone throughout: one builder owns the
clone at a time; parallel work happens on independent fronts (docs,
metrics, research), never two writers in the same tree.
