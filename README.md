# Verification workspace

Store test plans and curated reports here; raw logs and binaries remain local/ignored. Each result must specify hardware, OS, source commit, command, settings, actual output and reproducibility limits.

## Phase 01 — M0 (pure-Kotlin Doom engine, clean-room)

Glenn authorized Phase 01 on 13 Dec 2026: a pure-Kotlin, ID24-native
Doom engine built clean-room from format documentation (see
`docs/clean-room/PROTOCOL.md`). M0 is the scaffold: Gradle modules
`engine-core` (WAD parser, registries, campaign data, director
interfaces), `engine-vanilla`, `engine-ext`, `tools-wad`, and an
`app-android` placeholder (no Android SDK on the build VM yet — no APK).
No renderer or gameplay yet; that is M1+. Build: `./gradlew test`
(JDK 21). Verification: `docs/phase01/M0-VERIFICATION.md`.

## Phase 01 — M1 (static renderer)
M1 adds the clean-room static renderer on the M0 branch: map lump
loader, graphics decoders (PLAYPAL/COLORMAP/textures/flats/pictures,
ID24 texture/flat interchange), fixed-point/angle math, BSP
front-to-back wall rendering with solid-segment clipping, visplane
floors/ceilings/sky, masked mid-textures, static thing sprites, and
`tools-wad render <wad> <map> <x> <y> <angle> <out.png>` headless frame
export (320x200 indexed framebuffer). Verified against synthetic
golden-frame fixtures and Freedoom 0.13.0 start views (E1M1/MAP01;
Freedoom data not committed). No movement/playsim yet (M2/M3);
app-android remains a placeholder. Verification:
`docs/phase01/M1-VERIFICATION.md`.

## Phase 01 — M2 (walkable engine)
M2 adds the deterministic playsim on the M0/M1 branch: 35-tic fixed-step
simulation with ticcmd record/replay (bit-exact state hash), fixed-point
player physics, BLOCKMAP-accelerated collision, registry-driven vanilla
linedef specials (doors/lifts/floors/ceilings/teleports/exits, table
1-137 as data in `engine-vanilla`), sector light specials, animated
flats/textures, scrolling walls, `tools-wad walk <wad> <map> <script>
<outdir>` headless walkthroughs, and a desktop dev viewer
(`tools-wad view <wad> <map>`, WASD/QE/F/Shift; laptop leg unverified on
the build VM). Verified on synthetic fixtures (48/48 tests) and a
scripted Freedoom 0.13.0 E1M1 walkthrough through a manual door
(Freedoom data not committed). No combat/monster AI yet (M3);
app-android remains a placeholder. Verification:
`docs/phase01/M2-VERIFICATION.md`.

## Phase 01 — M3 (combat + monster AI)
M3 adds combat on the M0/M1/M2 branch: registry/data-driven full
Doom I+II monster roster plus ID24/Legacy and Sovereign rosters,
sight/sound waking (REJECT + sound-block lines), infighting, pain/
death/gib, Arch-vile resurrection, Pain Elemental/Icon spawners,
all vanilla weapons (fist..BFG tracers) plus ID24 flamethrower/
Calamity Blade data, pickups/armor/powerups, barrels/splash,
projectiles with sub-stepping, and the director prototype
(SOVEREIGN_EXTENDED only; VANILLA_STRICT provably inert by test).
Scripted Freedoom 0.13.0 E1M1 completion at skill 2
(`docs/phase01/scripts/e1m1-complete.txt`), replay bit-exact.
Combat constants are documented approximations, not demo-sync
exact (D5 is Glenn's call). No status bar/automap/sound/saves/
Android shell yet. Verification: `docs/phase01/M3-VERIFICATION.md`.

## Phase 01 — M4 (full game)
M4 adds the game shell on the same branch: title/menu/chapter/skill
state machine, status bar + face + palette shifts, automap,
intermission/par/finale/cast, versioned SNSV saves (atomic slots,
typed corruption errors, save/load/continue bit-exact), campaign
advance in the locked order with Classic/Continuous-toll/Power
Fantasy carryover, Master Levels secret-branch overlay, NG+ weapons,
dual-mode Campaign/Engine front doors, personal baked flavor only
(public flavor + SAF import removed, Glenn locked 15 Dec 2026),
and a code-complete Android shell (Compose/SurfaceView/baked-pack/touch/
gamepad/DataStore) that is NOT compiled on the VM (no Android SDK;
laptop/device leg in `docs/phase01/ANDROID-LAPTOP-LEG.md`).
Headless Freedoom E1M1->E1M2 campaign run verified with carryover.
Verification: `docs/phase01/M4-VERIFICATION.md`.

## Phase 01 — M5 (sound + music)
M5 makes it audible (D3 decided B, Glenn 14 Dec 2026: pluggable
voices, clean-room OPL+GENMIDI later): positional SFX from DS*
lumps (DMX parser, priority channel stealing, singular sounds,
distance/pan model), MUS + Standard MIDI sequencer (Freedoom ships
MIDI, commercial IWADs MUS — both play) with designed FM voices and
synthesized drums behind a voice-bank interface, map->music catalog,
music/SFX volume + mute/pause settings, Android AudioTrack sink
(ring-buffer writer thread, audio focus; code-complete, NOT
compiled — no SDK on VM) and optional desktop viewer sound.
Audio is cosmetic: playsim hashes identical with audio on/off,
proven in tests and the Freedoom E1M1 audio run. Every render
passes a soft limiter at the fleet -1.5 dBTP ceiling. Verification:
`docs/phase01/M5-VERIFICATION.md`.

## Phase 01 — M6 (OPL voices)
M6 adds the clean-room OPL voice bank behind the M5 interface:
GENMIDI parser, FM operator synth (waveforms/envelopes from math,
double-voice + fixed-pitch percussion, 4-op/rhythm basics), B/OPL
setting with fallback, door/platform/pain/active cosmetic events.
B renders bit-identical to M5; playsim hashes unchanged.
Verification: `docs/phase01/M6-VERIFICATION.md`.

## Phase 01 — M7 (Boom)
M7 adds Boom compatibility, gated by profile + compat level
(VANILLA_STRICT inert, strict hashes unchanged): generalized
linedef specials (20,608 decodes: floors/ceilings/doors/locked
doors/lifts/stairs/crushers), generalized sector specials,
extended types 142-269 (scrollers/conveyors, friction/wind/
current/point pushers, transfer heights/lights, elevators,
donuts, silent + line teleports, translucent, texture change)
plus MBF sky transfer 271/272, DEHACKED/BEX parser applied into
registries, MUSINFO with music-changer things, voodoo doll
basics, SNSV save v2. Approximations labeled in code and
`docs/phase01/M7-VERIFICATION.md`.
