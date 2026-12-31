# Sovereign Nodes Engine — v1.0 Release Notes (DRAFT)

Draft only. Not a release: Lane B decisions (license, CI, D5
demo-sync bar) and Lane C laptop/device acceptance are still open.
See `M12-VERIFICATION.md` for the gate assessment.

## What it is

A clean-room, pure-Kotlin Doom engine for Android (no NDK/JNI),
built from format/behavior documentation and CC0 ID24 spec docs —
no GPL Doom/Boom/MBF/OPL-emulator source consulted. One engine, two
front doors: a unified Campaign and an Engine/WAD-loader mode for
Sovereign Nodes content.

- **Classic line:** Doom I, Ultimate Doom E1–E4, SIGIL, SIGIL II,
  Doom II, No Rest for the Living, Plutonia → TNT (story order),
  Legacy of Rust; Master Levels as 21 hidden secret branches.
- **Compat ladder:** vanilla → Boom → MBF21/DEHEXTRA → ID24
  (UMAPINFO, GAMECONF, SBARDEF, SKYDEFS, DEMOLOOP, ID24HACKED),
  each level profile-gated with strict-inert hash proofs.
  VANILLA_STRICT is the compatibility guarantee.
- **Modes:** Classic (pistol-start chapters), Continuous (carryover
  + transition toll + spawn Director, Hell Escalates on), Power
  Fantasy (carry everything). Named elites in finales and branches;
  NG+ flamethrower/Calamity Blade carry back.
- **Director:** built into engine-core, deterministic and recorded;
  same machinery balances campaign carryover and spends genealogy
  state on Sovereign roster spawns (Graver, Obituary Wailer,
  Contract Breacher, Twin Shade, Chainbreaker, Hollow Archivist,
  Warden, Trustbound).
- **Audio:** positional SFX, MUS + MIDI sequencer, designed FM
  voices or clean-room OPL/GENMIDI bank, −1.5 dBTP limiter.
- **Display:** RETRO 320×200 integer-scaled (Classic/strict),
  HD/native internal resolution, widescreen Hor+, tic interpolation
  (Continuous/Power Fantasy default modern).
- **Determinism:** 35 tics/sec fixed-point playsim, recorded
  ticcmd/event inputs, replay- and save/load-exact hashes, versioned
  saves with extension blobs.

## What it is not

- No commercial WAD data included, ever. Public flavor ships
  Freedoom + import wizard; personal flavor bakes the owner's own
  WADs on their machine only.
- Not GZDoom: no PK3/ZScript/UDMF. Not Doom 64, not Doom 3.
- Not demo-sync exact against vanilla recordings: movement/combat
  constants are documented approximations (D5 decision open).
- Android shell is code-complete but device acceptance (APK, frame
  budget, gesture feel, audio latency) is pending the laptop leg.

## Known limits

See the partials inventory in `M12-VERIFICATION.md` §3 — carried
items include named-elite in-map entity, menu native-resolution art,
OPL/ID24 approximation constants, and unplaytested Sovereign tuning.
