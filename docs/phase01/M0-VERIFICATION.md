# M0 Verification Report

Authorization: Glenn — Phase 01 authorized 13 Dec 2026; M0 build go-ahead
14 Dec 2026 00:48 CST ("run git/build commands in the
sovereign-nodes-engine clone and build M0"), covering the execution-risk
flag that stopped the first attempt.

## What M0 is
Gradle multi-module scaffold (engine-core, engine-vanilla, engine-ext,
app-android placeholder, tools-wad), ID24-shaped registries/profiles,
locked campaign definition as data, director skeleton interfaces,
clean-room WAD parser with typed errors + fuzz tests, tools-wad CLI.

## Honest limits
- app-android is a JVM placeholder: no Android SDK on the build VM, no
  Activity/Compose/APK. UNVERIFIED on device.
- No renderer, playsim, audio, or gameplay yet (M1+).
- Game-mode detection is a lump-presence heuristic (assumed).
- Freedoom load check not run (no WAD on VM; synthetic fixtures only).
- No CI in this repo; nothing merges until CI exists or Glenn excepts.

## Commands / results
Recorded in docs/qa/runs/ (QA D15) with exact test counts.

## Rollback
Draft PR branch only; main untouched. Delete branch to roll back.
