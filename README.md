# Verification workspace

**[Start here: Phase 01 priorities, test results and build checks](START-HERE.md)**

Store test plans and curated reports here; raw logs and binaries remain local/ignored. Each result must specify hardware, OS, source commit, command, settings, actual output and reproducibility limits.

**License:** Proprietary. Copyright (c) 2026 Toxic Creationz. All rights reserved.
See [LICENSE](LICENSE) for scope and third-party exclusions.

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

## Phase 01 — M8 (MBF21 + DEHEXTRA)
M8 adds MBF21/DEHEXTRA behind profile+compat gating (strict/Boom
hashes structurally untouched): DEH frame machine and codepointers,
extended thing/state ranges. Verification:
`docs/phase01/M8-VERIFICATION.md`.

## Phase 01 — M9 (ID24 completion)
M9 completes ID24 (UMAPINFO/GAMECONF/SBARDEF/SKYDEFS/DEMOLOOP/
ID24HACKED shapes) with verified editor numbers 36864-36917.
Verification: `docs/phase01/M9-VERIFICATION.md`.

## Phase 01 — M10 (Sovereign content)
M10 adds Glenn's original Sovereign roster/director content and the
concordance-shaped node-ingestion contract (synthetic data only;
sealed living counted, never named). Verification:
`docs/phase01/M10-VERIFICATION.md`.

## Phase 01 — M11 (Android hardening + modern display)
M11 parameterizes the renderer (Hor+ widescreen; RETRO 320x200 /
HD640 / HD960 / NATIVE display modes, VANILLA_STRICT always retro)
and hardens the Android shell. Code-complete, NOT compiled on the
VM (no Android SDK). Verification:
`docs/phase01/M11-VERIFICATION.md`.

## Phase 01 — M12 (v1.0 gate, Lane A)
M12 Lane A (VM) verdict: PASS WITH CARRIED PARTIALS. Lane B
(Glenn's calls: license/CI/signing) and Lane C (laptop/device
acceptance) are not decided or claimed; no v1.0 tag. Verification:
`docs/phase01/M12-VERIFICATION.md`.

## Swarm rounds R1–R53 (18–23 Dec 2026) — current state
Fifty-three swarm rounds on draft PR #11. R53 (base `2a7fa55`, feat `185d62f`, Glenn approved Op2 builder+host): Operation 2 merged maps E9M2 [E1M6+E1M7] + E9M3 [E2M1-E2M4], E1M8 singleton, builder scripts-only exact counts/verify ok/Op1 byte-identical/bake match both, OPSEAM2/OPSEAM3 host routing fail-closed (E1M6 boundary enters E9M2, E2M1 enters E9M3, entry duties, exits 2162->E1M8 3886->E2M5, UMAPINFO all three lumps); four engine faults (16/76 doors, teleporter sides, crusher restart, multi-step stairs) pending separate approved patch attach, maps unfinishable until it lands; census NOT re-measured GREEN0/YA111/RED117 stands, Python 233/233, reviewer PASS, device UNTESTED. R52 (base `a36d37b`, feat `5a6fc16`, Glenn approved builder+texture+host activation): Op1 merged map builder scripts-only (E1M1-E1M5 one walkable E9M1 map; build outside repo 4397 lines/790 sectors/6312 segs/1997 nodes/blockmap 19446 exact, verify ok=true differences/shared empty, bake-pack match=true map=E9M1 wads=2; built map never in git) + texture lineup documented rule (RendererPeggingTest +5, closed-texture 46->110 verified row+32) + OPSEAMS format-2 host activation EngineHost-only (E9M1 entry binds merged cluster, first-entry key-clear/checkpoint/automap reveal, secret 2304 from E1M3 snapshot return 2256,4512 facing 0, normal 3784 E1M5->E1M6, E1M1 music through lump); census NOT re-measured GREEN0/YA111/RED117 denials767 stands, Python 227/227, engine-core JVM 783/783 local headless, device UNTESTED. R51 (base `de7288f`, feat `ff432e1`, Glenn push approval 22 Dec 22:51 CST): Op1 merged host routing (sector ranges, key-clear first entry, secret advance-from-E1M3, E1M9 return snapshot 2256,4512 facing 0, E1M5->E1M6, landingAngle; inert until merged cluster registered + build patch/bake proof; re-reviewer PASS-with-findings 25/25) + startStairs vanilla 7/8/100/127 whole-flight chain + closedTexName lower-texture fix (reviewer PASS 16/16); census NOT re-measured GREEN0/YA111/RED117 denials767 stands, Python 206/206, corpus 0/8 parked, device UNTESTED. R50 (base `c0b69b5`, feat `2872f9e`, E4 guards lane reviewer PASS-with-findings): E4 chapter-structure guard — `_check_chapter_structure` now covers **all 11/11 chapters** (E1/E2/E3/E4/NRFTL/DOOM2/PLUTONIA/TNT/RUST/E5/E6), E4 was the last hole; E4M8 finale/E4M9 secret role from existing data, `SECRET_LEGS` omits E4 so E4M8>E4M9 stays secret-host-unverified, no invented secret leg/host/return/boss/Master branch, secret leg virtual; probes 15/17 accepted at base -> 17/17 rejected (reviewer own 31: 18 -> 30/31 rejected), valid manifest byte-identical; one non-blocking generic finding `route_maps` intra-op reorder accepted identically E1/E5; scripts only, schema /8 unchanged, no Kotlin; census NOT re-measured, **GREEN 0/YELLOW-AIRLOCK 111/RED 117**, denials **767**, k=0 stands; suite **837/837** (CI, unchanged), Python **206/206** (scripts 103+qa 45+corpus 58; R49 201 was subcase counting), corpus 0/8 parked. Device UNTESTED R50 head; R45-reviewer/device-package flags untouched. R49 (base `e8dd56c`, feat `d0e8930`, Glenn decision 22 Dec 18:01 CST lift H-SKIP): skip seams (normal exit of a verified secret host: E1M3->E1M4, E2M5->E2M6, MAP15->MAP16 DOOM2/PLUTONIA/TNT — exactly 5) are mainline now, bucketing under the same geometry/score/cap/boundary gates and cluster-joining host to return around the secret singleton; secret leg + return stay verbatim hard breaks, secret map never co-resident. Op1 is one 5-map mainline cluster E1M1–E1M5 + E1M9 singleton (Python manifest OP01-C1 YELLOW/OP01-C2 SINGLETON; Kotlin `E1M1E1M5Cluster`/`Op1StitchPlan`, `ClusterPlan` HARD_VIRTUAL drops skip, secret advance once-only, return arrival idempotent/no double checkpoint). Hallway geometry measured E1M3->E1M4 only (64u horizontal exit, headroom 72, floor 144->0, 6 stairs @24); other four skips unverified YELLOW, no GREEN claimed. Merged lump NOT baked — runtime still opening+rejoin sub-units pending hallway corridor + mid-cluster secret-exit proof. `SkipLiftTest` +4 (incl. tamper fail-closed), Kotlin +3; schema /8 unchanged; census NOT re-measured, R38 **GREEN 0/YELLOW-AIRLOCK 111/RED 117**, denials **767**, clusters **85**, k=0 stands (built-in compile YELLOW120/RED108 clusters76 is not the official census); suite **837/837** (CI, no local JVM), Python **201/201**, corpus 0/8 parked. Device UNTESTED R49 head; E4/R45-reviewer/device-package flags untouched. R48 (base `bfbea75`, feat `198d9cd`, lane hardening only; E4 guards lane flag-excluded flag `call_01a2a005ceeb756ebf53ae58a181f39b` on clone/checkout exec — no patch/probes/implementation, no retry, E4 remains only chapter not structure-re-derived; Glenn go-ahead 22 Dec 17:10 CST despite flags `call_01a29e2ff8ba723e89b820c157577aaf`/`call_01a29e2b949c732692b16feb478abfb5` covered): bool/int hardening — 9/9 re-hashed bool/int probes passed `check` at base, all rejected post-patch, valid manifest PASS (`_strict_eq` + seam/totals type checks, `BoolIntHardeningTest` +3), README/START-HERE RUST wording fixed (13/14 accepted at base, 0/14 after), QA bool minors fixed +2 tests, schema /8 unchanged, no Kotlin touched; census NOT re-measured, R38 **GREEN 0/YELLOW-AIRLOCK 111/RED 117**, denials **767**, clusters **85**, k=0 stands; suite **834/834** (CI), Python **197/197**, corpus 0/8 parked; R45 reviewer flag still owed, device-package flag untouched. R47 (base `9172fb0`, feat `e1656b5`, lane E5/E6 SIGIL guards only; E4 lane flag-stopped during probe execution and flag-excluded — no patch, probe untouched, exact flag ID not exposed to lane/integrator, no retry; Glenn go-ahead flags `call_01a29e18a4da7232a5da62a5ce26bdeb`/`call_01a29e18a28a767b8c129a923eafdbf4` covered): E5/E6 roster/seam skeletons re-derived in manifest `check` (`_check_chapter_structure` now E1+E2+E3+E5+E6+NRFTL+DOOM2+PLUTONIA+TNT+RUST — every chapter except E4) — relabelled boss-exit/unverified-secret/boundary/chapter GREEN smuggles, invented/deleted seams, role/host/placement flips, negative/bool numerics fail closed (15 post-patch tamper mutations; no base probe count claimed), E5/E6 secretLegs fail-closed, E5M8>E5M9/E6M8>E6M9 stay secret-host-unverified, no invented secret leg/host/boss/cluster, schema /8 unchanged, no Kotlin touched; census NOT re-measured, R38 **GREEN 0/YELLOW-AIRLOCK 111/RED 117**, denials **767**, clusters **85**, k=0 stands; suite **834/834** (CI), Python **192/192**, corpus 0/8 parked; R45 reviewer flag still owed, device-package flag untouched. R46 (base `600fc8a`, feat `afacb1a`, lanes E1–E3 + RUST guards, Glenn go-ahead flag `call_01a29cf0251671e79bbde0173b8546b2` covered): E1/E2/E3 + RUST roster/seam skeletons re-derived in manifest `check` (`_check_chapter_structure` now E1+E2+E3+NRFTL+DOOM2+PLUTONIA+TNT+RUST) — relabelled secret/boss-exit/bridge/boundary/unverified-host GREEN smuggles, invented/deleted seams, role/placement flips, negative/bool numerics fail closed (10/10 E1–E3 tamper probes rejected post-patch; RUST 13/14 accepted at base, 0/14 post-patch), E3 secret host unverified / RUST secretLegs fail-closed, no invented secret leg/host/boss/cluster, schema /8 unchanged, no Kotlin touched; census NOT re-measured, R38 **GREEN 0/YELLOW-AIRLOCK 111/RED 117**, denials **767**, clusters **85**, k=0 stands; suite **834/834** (CI), Python **187/187**, corpus 0/8 parked; R45 reviewer flag still owed, device-package flag untouched. R45 (base `23388c8`, feat `1a6220d`, lanes Plutonia + TNT guards, Glenn go-ahead flags `call_01a29cb4f3247562b71ce7dca0369bcf`/`call_01a29cb4f4fe70358c3314e7b4611e2e` covered): PLUTONIA + TNT roster/seam skeletons re-derived in manifest `check` (`_check_chapter_structure` now NRFTL+DOOM2+PLUTONIA+TNT) — relabelled secret/boss-exit/master GREEN smuggles, role/host flips, negative/bool numerics, invented/deleted seams fail closed (11/11 Plutonia + 17/17 TNT tamper probes rejected), final-4 TNT seams stay RED/host, no invented secret leg/boss/cluster, schema /8 unchanged, no Kotlin touched; census NOT re-measured, R38 **GREEN 0/YELLOW-AIRLOCK 111/RED 117**, denials **767**, clusters **85**, k=0 stands; suite **834/834**, Python **177/177**, corpus 0/8 parked. R44 (base `d61631b`, feat `a5d56bb`, lane Doom II guards only; plutonia lane flag-excluded `call_01a29ca8279f703bbe6c863ab7b8ee04` untouched no clone/patch/report): DOOM2 roster/seam skeleton re-derived in manifest `check` (generalized `_check_chapter_structure` for NRFTL+DOOM2) — relabelled MAP15→MAP31 secret GREEN smuggle, role flip, negative/bool numerics, invented secret seam fail closed, no invented secret leg/boss, schema /8 unchanged, no Kotlin touched; census NOT re-measured, R38 **GREEN 0/YELLOW-AIRLOCK 111/RED 117**, denials **767**, clusters **85**, k=0 stands; device-package lane flag untouched; suite **834/834**, Python **167/167**, corpus 0/8 parked. R43 (base `58fdfdc`, feat `357e2d8`, lane NERVE guards only; doom2 lane flag-stopped `call_01a29bcada91736cbb7664cdd75b8460` excluded untouched): NRFTL roster/seam skeleton re-derived in manifest `check` (`_check_nerve_structure`) — relabelled MAP08→MAP09 boss-exit GREEN smuggle fails closed, no invented secret leg (NRFTL secretLegs omitted/fail-closed), finale MAP09 by generic rule, no boss named, Master overlay NRFTL LEVEL4, schema /8 unchanged; census NOT re-measured, R38 **GREEN 0/YELLOW-AIRLOCK 111/RED 117**, denials **767**, clusters **85**, k=0 stands; device-package lane flag untouched; suite **834/834**, Python **162/162**, corpus 0/8 parked. R42 (base `a27a844`, feat `4708634`, lane audio only; doom2 lane flag-stopped `call_01a29bb275f675458bad239237ccba15` excluded untouched): audio fail-closed NaN stack — Kotlin `coerceIn` NaN fail-open fixed isFinite-first (limiter/TruePeak Inf-NaN, mixer immortal voice, positional infinite-angle hang, MUS/MIDI malformed typed Err, catalog cache copies, vorbis BadSetup, deck/tier/score-overflow, intensity/musicchanger backwards tic), 14 new AudioFailClosedTest; census NOT re-measured, R38 **GREEN 0/YELLOW-AIRLOCK 111/RED 117**, denials **767**, clusters **85**, k=0 stands; device lane flag untouched; suite **833/833**, Python **157/157**, corpus 0/8 parked. R41 (base `fedf4dc`, feat `6de18b8`, lanes SIGIL+renderer): SIGIL hard seams (boss-exit, unverified secret host E5M8→E5M9/E6M8→E6M9, chapter, Operation-boundary) enforced RED/host/unjoined in manifest `check` — never grafted/airlocked/co-resident, cluster partition/bucket/index totals fail closed, schema /8 unchanged; renderer spectre type-58 fuzz, fake contrast ±1 light step axis-aligned walls, fire-sky cache bounded LRU-8/(name,palette) key/backwards-tic re-prime; census NOT re-measured, R38 **GREEN 0/YELLOW-AIRLOCK 111/RED 117**, denials **767**, clusters **85**, k=0 stands; device lane flag untouched; suite **819/819**, Python **157/157**, corpus 0/8 parked. R40 (base `5694357`, feat `643d364`, lane E4 guards only, Glenn go-ahead despite flag `call_01a29ac9769671bf931b9ee131106c85`): census mirror never weaker than engine (floor-step magnitude, range/count/headroom fail-closed, impossible assembly `G-TRIGGER-ASSEMBLY` RED/host, check rejects non-sentinel negative headroom; schema /8 unchanged, no in-range bucket rule changed); census NOT re-measured, R38 **GREEN 0/YELLOW-AIRLOCK 111/RED 117**, denials **767**, clusters **85**, k=0 stands; device lane flag untouched; suite **814/814**, Python **155/155**, corpus 0/8 parked. R39 (base `00863af`, feat `6d40204`, lane01-dynamic only): dynamic-sector final-4 proof bound spec-only (5 obligations, any gap RED/host, conversion at best YELLOW-AIRLOCK NOT GRAFTED), no conversion implemented, mover-shape denying tests (manual/locked door, tagged lift) + dynamic census claims fail closed schema/8; census NOT re-measured, R38 **GREEN 0/YELLOW-AIRLOCK 111/RED 117**, denials **767**, clusters **85**, k=0 stands; E4 flag-excluded `call_01a29a6be3e37358aab2a42952a1e0be` untouched no clone; suite **814/814**, Python **154/154**, corpus 0/8 parked. R38 (base `332becb`, feat `a868911`): producer pool-min + per-unit headroom emit, census re-measured schema/8 **GREEN 0/YELLOW-AIRLOCK 111/RED 117**, denials **767**, clusters **85**, k=0 final-4 conversions (synthesized void ceiling converts none, all units all-low, RED/host, NOT GRAFTED; schema/7 step denials 763 forecast exact); auto-stitch/8 G-FRONT/A-AIRLOCK split, dynamic reachability spec-only; flagged device lane `call_01a299bf1a2c7737998fe18feac2888b` untouched; suite **813/813**, Python **154/154**, producer 18/18, corpus 0/8 parked. R37 (base `9f18651`, feat `7f25dd8`): RED117 decomposition 113 structural + 4 mainline (headroom 48–55 < 56, no safe conversion), auto-stitch/7 `A-AIRLOCK-HEADROOM` + `red_decomposition`, census NOT re-measured (producer owed; forecast **GREEN 0/YELLOW-AIRLOCK 111/RED 117**, denials **763**, clusters **85**); scrollable seam readout verbatim (shared offset, bounded overlay drag, strip windows/scrollbar, PgUp/PgDn/L1/R1); lane03 device flag-excluded `call_01a299bf1a2c7737998fe18feac2888b` untouched; Glenn device screenshots 21 Dec **VOID AIRLOCK NOT GRAFTED** live (build head unknown); suite **806/806**, Python **152/152**, corpus 0/8 parked. R36 (base `486c077`): measured linedef cap 65,535 (was 10,000 assumed) + auto-stitch/6 sector-exit triggers, census re-measured with cap mirror **GREEN 0/YELLOW-AIRLOCK 111/RED 117**, denials **759**, clusters **85** (13 RED→YA, C-LINEDEF-CAP 13→0); suite **796/796**, Python **150/150**, corpus 0/8 parked. R35 (base `9f99c51`): headroom gate 64→56 exactly `PLAYER_HEIGHT` (sub-56 options deny, stricter caller honoured) + sector-special-11 trigger (playsim drain/floor-1/exit health<11, bake recording, airlock-at-best never graft, host health-gated); lane03 cap flag-stopped `call_01a2974202097563ab7e7191f0a28852` excluded untouched; suite **792/792**, Python **146/146**, census NOT re-measured (R34 YA97/RED131 stands; producer mirror + schema owed), corpus 0/8 parked. R34 (base `b0f1a24`, Glenn defaults): unified-all assemblies choice -1 + auto-stitch/5, producer secret-field fix, measured census YA97/RED131 denials773 clusters99, suite **778/778**, Python **145/145**, Freedoom smoke 68/0/128 no flag, corpus 0/8 parked. R33 (base `58c90bc`, docs/QA-truth only): official-pack re-census 228 seams **GREEN 0/YELLOW 0/YELLOW-AIRLOCK 95/RED 133**, denials **777** (forecast YA 96/RED 132; conversion +48 vs producer R29 baseline, G-TRIGGER-COUNT 57->5 exact); mainline RED 20 = 5 unchosen + 5 airlock-unproven + 10 C-LINEDEF-CAP, structural RED 113; Python **144/144**, auto-stitch check PASS, suite unchanged **775/775**; smoke lane flag-stopped `call_01a29667184d772c85862fb04e8a9271` excluded untouched, smoke not run (last R32 175/0/21, clusters 6/6 VOID_AIRLOCK); corpus 0/8 parked, FULL 10823, anchor `5eefbb22`. R32 (base `a2ba3d1`, feat `17d21e1`, Glenn go-ahead despite flags `call_01a29612a67e7170819a070a5137891f`/`call_01a296127d3a746599866049cbc56cf2`): lane01 XNOD/ZNOD extended nodes + 32-bit child encoding (RUST MAP13 32,993 subsectors) and lane02 variable per-origin tag blocks (E2M2 tag 1044) integrated, StitchBake overlap both preserved; suite **775/775** integrator-run, Python **144/144**; official smoke **175/0/21** (was 174/1/21), clusters **6/6 VOID_AIRLOCK, grafted 0, fallback 0, bake-denied 0** (OP2-E2M1-E2M4 cleared); corpus 0/8 parked, FULL 10823, anchor `5eefbb22`. R31 partial (base `451460e`, feat `d523405`, lane03 only; lane01/02 flag-excluded untouched, flags `call_01a29612a67e7170819a070a5137891f`/`call_01a296127d3a746599866049cbc56cf2`): RED classifier CONTIGUOUS_CHAIN + common-front perimeter/collinear airlock assemblies, auto-stitch/4 `red_groups`, S-SCORE no longer pre-empts census-proven airlock; suite **762/762** CI, Python **144/144**; RED 180 = 113 structural + 67 mainline, official conversion UNVERIFIED until re-census. R30 (base `c0002ab`, feat `d954d4b`, Glenn A grouping): unified contiguous/perimeter VOID_AIRLOCK assemblies, Freedoom grafted 0/9 airlock **9/9** fallback 0/9, suite **761/761**, Python **142/142**; official re-census 228 seams GREEN 0/YELLOW-AIRLOCK 48/RED 180 (Glenn-A forecast 96/132), official smoke 174/1/21 (RUST MAP13 XNOD fail, E2M2 tag-block bake-denied). R29 base `9f27276`
(R28 head, feat `d23d63b`, Glenn go-ahead despite flag
`call_01a295955df876bb856f3983cafe9afc`) integrates lane01
geometry: trigger assemblies (proof same special/kind +
front/back sector + collinear + contiguous, fail-closed,
explicit spec choice only, never nearest/longest) and
per-seam GRAFTED → VOID_AIRLOCK → HOST_DRIVEN_FALLBACK
degradation; void airlock is append-only, REJECT-isolated,
labelled **NOT GRAFTED** everywhere, GREEN stays
true-graft-only (new YELLOW-AIRLOCK auto-stitch bucket).
Freedoom 0.13.0 smoke integrator-run **pass 68, fail 0,
notPresent 128**: **grafted 0/9, void-airlock 7/9,
fallback 2/9** (E2M3>E2M4 5 assemblies + E3M1>E3M2 4
non-contiguous lines need explicit spec choices, not
guessed); auto-stitch GREEN 0 / YELLOW 115 /
YELLOW-AIRLOCK 0 / RED 113, 696 denials. +10 tests suite
746 → **756/756** integrator-run, Python 135 →
**138/138**; R29 head device-UNTESTED. R28 base `8a8acd3`
(R27 head, feat `151f56c`) integrates Lane A deterministic
auto-stitcher (`scripts/auto_stitch.py` compile/check, 33
deterministic files; default census 196 maps / 30 Operations /
81 clusters / 228 seams — **GREEN 0, YELLOW 115, RED 113, 696
denial records**, zero GREEN by design without supplied
geometry; Op4–Op30 generated balanced partition, **not**
Glenn's Ops 4–30 tables), Lane B 196-map headless smoke gate
(`MapSmoke`, 35 idle tics; Freedoom 0.13.0 lane-run **pass 68,
fail 0, notPresent 128**, NO_EXIT_LINE ×3 boss finales
advisory; **graft still denied** — 6 clusters fallback
2/1/1/3/1/1, `CORRIDOR-TRIGGER-LINE` ×7 +
`CORRIDOR-TRIGGER-COUNT` ×2, next rule layer unreached behind
the trigger gate, fallback crossable), and Lane C R28 prep
(E3 continuation guards, `OverlayScaler` clipping, MegaDooM
nested duplicate-key rejection; stale E3 secret comments
fixed doc-only to R27 per-chapter `secretLegs`, E3
fail-closed). +23 tests suite 723 → **746/746**
integrator-run (0 failed/skipped), Python 117 → **135/135**
integrator-run; R28 head device-UNTESTED. R27 base `5ec979e`
(R26 QA head) integrates Lane A (secret-exit leg table +
HUD alignment) and Lane B (graft-denial census/fixes/detail)
under Glenn go-ahead despite flags
`call_01a2950f5daa779ca5b229a255778493` +
`call_01a2952b1e2f7212a696af0c75291be0`. Secret legs explicit
E1/E2/DOOM2/PLUTONIA/TNT, E3–E6/NRFTL/RUST fail closed;
HUD right-aligned numbers, armor anchor 205→221, face
offsets honored. Freedoom census reproduced Glenn's 20 Dec
device screenshot exactly (all 6 clusters HOST-DRIVEN
FALLBACK, reasons 2/1/1/3/1/1); two bugs fixed — bake exit
set normal {11, 52, 197} inert+seam-trigger, secret
{51, 124, 198} inert-not-trigger (E2/E3 fallback crossing
now armed), special 102 is floor-lower not exit — and
verbatim denial reasons now surface via
`SeamHost.detailLines()` on the pause strip (9 lines) and
debug readout. **Physical graft still denied**: remaining
denials are correct fail-closed geometry gates (interior
exit switches, zero west-edge entry walls in 9 seams);
corridor synthesis is a Glenn plan decision, fallback is
crossable meanwhile. +12 tests suite 711 → 723/723
(integrator-run 722 successful + gated census aborted
without pack, census 1/1 in Lane B with Freedoom, 0
failed; census early-returns pass-no-pack for CI baseline), Python 117/117 integrator-run; R27 head
device-UNTESTED, retest screenshot owed. R26 base `f95f41f`
(R25 QA head) integrates lane01 E3 cluster only: sixth
physical cluster E3M1+E3M2 (`OP3-E3M1-E3M2`; stitch plan ends
there — no E3M3 census/seam in-repo, E3M3 not grafted, Glenn
plan change if wanted; E3M8 boss / E3M9 secret guarded
singletons, no E3 secret leg asserted), 6 clusters route
order, +13 tests suite 698 → 711 integrator-run, Python
117/117 integrator-run; integrated under Glenn go-ahead
despite flags `call_01a294f56e21755eb5505710c971d8e6` +
`call_01a2950c1689712181e841dadc50b90c`. R26 lane02
(secret-exit table) was flag-excluded that round
(`call_01a2950f5daa779ca5b229a255778493`) and landed in R27
Lane A above. Device (Glenn screenshot 20 Dec 2026): current
build on device, all four shown clusters HOST-DRIVEN
FALLBACK — GRAFT DENIED; fail-closed fallback proven on
device, physical graft NOT yet accepted on a real pack.
R25 base `da30d8a`
(R24 QA head) integrates lane01 E2 span plan-shape + lane02
device-truth docs: fifth physical cluster E2M6+E2M7
(`OP3-E2M6-E2M7`, double-rejoin entry, E2M5 secret-host
singleton / E2M9 virtual-only / E2M8 boss singleton — literal
E2M5 lump would inert the secret exit, Glenn plan change not
taken), 5 clusters route order, +14 tests suite 684 → 698
integrator-run, Python 117/117 integrator-run; device-truth
scoping in README/START-HERE (earlier APK tested by Glenn,
current head device-UNTESTED); integrated under Glenn go-ahead
despite flag `call_01a294c343e772679398e90a5115c7fe`. R24 base `3c6a87e`
(R23 QA head) integrates lane01 Python verifier only: strict
duplicate JSON keys incl. `\uXXXX`-escaped twins at every
nesting level in `scripts/megadoom_catalog.py`
(`object_pairs_hook`, +6 tests, Python 111 → 117; the R21
lane02 patch flag-excluded R21–R23, landed under Glenn's
go-ahead despite flags
`call_01a2948e562b70bd8ebb0659d8a96816` +
`call_01a2949d3896779dbd2fc1bff0618c21`; no Kotlin touched,
JVM 684/684 stands, CI `jvm-suite` evidence). R23 base `d0df26f`
(R22 QA head) integrates lane02 E2 cluster only: fourth physical
cluster E2M1–E2M4 (`OP2-E2M1-E2M4` spec verbatim from
`E2M1E2M4Cluster`, bridge E1M8→E2M1 virtual+vista, 3 internal
grafts, exit E2M4→E2M5 virtual+vista, guards
`secretMaps={E1M9,E2M9}`/`bossExitMaps={E1M8,E2M8}`;
`campaignClusterSpecs` = opening + rejoin + E1M6+E1M7 +
E2M1–E2M4 in route order through the generic prepare/route/
seam-transit/cluster-save/status paths; E2M5 secret host, E2M9
secret, E2M8 boss in no spec — single-map; internal exit lines
inert, secret-flagged cluster exit advances to E2M5, never
invents E2M9; finale-reaching/smuggled specs deny; +6 tests,
suite 678 → 684; EngineHost comment-only). Menu status strip
caps at 3 lines, so the 4th cluster line is log/debug-HUD only
(strip redesign follow-up). Pre-existing
`CampaignMaps.secretExitTarget` simplified-table vs stitch-plan
E2M5-secret-host inconsistency flagged, not changed (Glenn
call). **R23 lane01 (Python verifier) is flag-excluded**: NEW
flag `call_01a2948e562b70bd8ebb0659d8a96816` on inventory `ls`;
not read/applied/pruned — pending Glenn's fresh go-ahead naming
that flag; Python stays **111/111**. R22 base `303f6d9`
(R21 QA head) integrates lane02 status only: GRAFTED status
surface (the R21 recorded follow-up) — `SeamHost`
statusLine/logLine/statusLines fail-closed formatter
(inconsistent state never claims GRAFTED; empty ⇒
single-map said out loud), `Hud.drawSeamStatus` menu strip
(y≥178, cap 3), `EngineHost.seamStatusLines` + `Log.i`
seam-status at prepare/pack-install/cluster-start/
seam-enter-next (runCatching-wrapped) + menu/pause strip,
`MainActivity` debug-HUD readout; +6 tests, suite
672 → 678; purely additive, no playsim/sim/save touched.
**R22 lane01 (Python verifier) is flag-excluded**: NEW flag
`call_01a294332a6373e4a51f9f3c1fb2df62`; not read/applied/
pruned — pending Glenn's go-ahead naming that call; Python
stays **111/111**. R21 base `708b6d2`
(R20 QA head) integrates lane01 cluster + lane03 device-docs:
third physical cluster E1M6+E1M7 (`OP2-E1M6-E1M7` spec,
hard-break guards `secretMaps={E1M9}`/`bossExitMaps={E1M8}`;
`campaignClusterSpecs` = opening + rejoin + E1M6+E1M7 in
route order, wired through the generic R19 prepare/route/
seam-transit/cluster-save paths; E1M8 boss singleton and
E1M9 secret singleton deliberately in no spec — arrival/entry
enters the single map; `isConsecutiveCluster` refuses any
E#-chapter candidate reaching the finale, so E1M7+E1M8 /
E1M6+E1M7+E1M8 / lone E1M8 can never stitch-route; +5 tests,
suite 667 → 672; EngineHost comment-only). Lane03 adds the
device acceptance package at `708b6d2`
(`docs/phase01/DEVICE-ACCEPTANCE-708B6D2.md`, two-cluster
checks — extend to the third cluster at bake time) and
stale-doc fixes; its finding that `EngineHost.status`
per-cluster GRAFTED/fallback text has no UI/log surface is a
recorded follow-up, implemented in R22 (above). **R21 lane02
(Python verifier) is flag-excluded**: its final
cleanup/re-verify exec flag-stopped
(`call_01a2941ae04b779592f2a4714a66e5b7`); not integrated,
not re-verified, not pruned — pending Glenn's go-ahead
naming that call; Python stays **111/111**. R20 base `04ab2cb`
(R19 QA head) integrates lane01 latch (the R19 lane02 latch
fix, landed under Glenn's go-ahead despite flag
`call_01a293793a7e72bfb8495490f1701847`): `beginCluster`
refusal is fail-closed — `GameShell` drops any stale binding/
exit latch and `EngineHost.startStitchCluster` now checks the
Boolean and `endCluster()`s on refusal like the other two
call sites, so an explicit re-start during intermission
cannot have its exit swallowed as `AlreadyAdvanced`; +1 test,
suite 666 → 667. R19 base `2b5fbf0`
(R18 QA head) integrates lane01 cluster: E1M4+E1M5 cluster
preparation/routing — `SeamCaller.campaignClusterSpecs`
(opening E1M1+E1M2+E1M3 + rejoin E1M4+E1M5; E1M9 secret
singleton excluded, returns to E1M4 where the rejoin
routes), `routeStartPrepared` exact-consecutive fail-closed,
continuation position authoritative (E1M4 fallback never
E1M1); `EngineHost.seamHosts` per-spec sessions,
`prepareCampaignClusters` both clusters independently
fail-closed at pack install, `startCampaignEntry` routes
E1M1 or E1M4, `enterSeamNext` builds the rejoin lump on
cluster-first-origin arrival (denial → single E1M4, both
failing restores READY seam, `enterNext()` exactly once),
cluster-save load resolves either lump, SNSV untouched,
+ 10 tests, suite 656 → 666. R18: seam menu/campaign caller
WIRED (opening cluster). Real-pack graft/menu acceptance
(incl. six clusters OP1-E1M4-E1M5 + OP2-E1M6-E1M7 +
OP2-E2M1-E2M4 + OP3-E2M6-E2M7 + OP3-E3M1-E3M2 graft/fallback, boot cost ×6,
mid-cluster save/load, E1M8 boss-death exit, E2M5 host exit) and
current-head device remain **UNTESTED** (laptop
bake must report GRAFTED vs fallback + reasons per cluster;
no BLU B160V / Moto G run of the current head). R19 lane02 latch fix was
flag-excluded that round and landed in R20 (above). R17: seam-host wiring (`SeamHost` graft
fail-closed / host-driven fallback). R16 was docs/QA truth
only (full rollback = both R16 commits). Python bake
verifier duplicate-key last-wins follow-up closed R24
(above); other Python JSON (`tools/qa`,
`tools/corpus-oracle`) + Kotlin nested-manifest duplicates
remain last-wins (fail-closed direction). R15: catalog unicode-escaped duplicate
envelope keys reject in any spelling. R14: renderer audit +
seam corridor graft (642/642); R13: renderer audit +
MegaDooM catalog strict parse (632/632); R12: stitch
physical lump bake. JVM suite **756/756** (integrator-run R29; gated census/smoke
early-return pass-no-pack in CI, Freedoom smoke 68 pass
integrator-run, 0 failed), Python **138/138** (corpus-oracle 58 +
QA 43 + scripts 37, CI `python-tools` derivation), E1M1 anchor
`5eefbb22…` tic 1244 replay match (not re-run R29; no playsim
diff), D5 FULL **10823 parked**, corpus **0/8 — demo-sync
parked, not closed, NOT claimed**, no DNA headers,
production_sources 66 derived via `review_packet.py counts`
(@Test 746 → 756).
Device truth (corrected 20 Dec 2026): an earlier APK
WAS installed and tested by Glenn — the joystick/button layout
and the Doomguy-photo start/escape menu were configured
from that device testing, and the BLU load was slow/choppy
on 16 Dec 2026 (`docs/phase01/BLU-LOWEND-LAYOUT-PERF.md`).
Glenn screenshot 20 Dec 2026 14:05 CST shows a current build
running on device (tier=STANDARD, mode=RETRO, DEMO, HUD
50/100) with all four shown clusters HOST-DRIVEN FALLBACK —
GRAFT DENIED (OP1-E1M1-E1M3 reasons=2, OP1-E1M4-E1M5
reasons=1, OP2-E1M6-E1M7 reasons=1, OP2-E2M1-E2M4
reasons=3): fail-closed fallback proven on device, physical
graft NOT yet accepted on a real pack. Changes since that
screenshot build, including the R29 head, are device-UNTESTED;
R27 denial reasons surface on pause/readout, E2/E3 fallback
crossing is armed, and R29 void-airlock seams (7/9, labelled
NOT GRAFTED) await a device walk; graft geometry remains
plan-level (above).
Laptop Freedoom bake → signed personal release
→ BLU B160V, then Moto G 2025 acceptance of the current head
still owed (package:
`docs/phase01/DEVICE-ACCEPTANCE-708B6D2.md`); CI
`android-compile` is compile evidence only.

Round history (dated STATUS/QA records are the evidence; do not
rewrite them): R6 suite 537/537 (MegaDooM lane + Swarm B); **R7
fixed Q5** — strict save isolation, SNSV v15, Director state
stripped/rejected inert (suite 602/602); R8 Director carry/species
+ QA numeric cross-check (production_sources 59 → 60 correction,
suite 613/613); R9 corpus-oracle strictness (Python 97 → 111,
corpus stays 0/8, equivalence `accepted: false`); R10 Android
cold-start (suite 613 → 614); R11 SVUL/device/docs above
(suite 614 → 618, three lanes flag-excluded). BYO/SAF dead branch removed R4
(grep-verified; personal baked build straight to menu is the only
path; no WAD/music/pack payload in git). GothicDM arena MAP05/host
MAP24 gate-denied as shipped (txt unhashed). Latest status:
`docs/phase01/swarm-r29-2026-12-20/STATUS-ROUND29-2026-12-20.md`;
QA records: `docs/qa/runs/2026-12-19_swarm-r{7,8,9,10,11}.json` + `2026-12-20_swarm-r{12,13,14,15,16,17,18,19,20,21,22,23,24,25,26,27,28,29}.json`
(D15 rules + head rule: `docs/qa/README.md`). PR #11 merge is
Glenn's call after CI green on the final head + independent review.
