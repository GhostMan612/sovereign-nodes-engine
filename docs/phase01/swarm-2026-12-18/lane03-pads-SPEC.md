# Lane3 — Green-blue pads / Arena Trials (isolated, 18 Dec 2026)

Base: UltraDooM PR #11 `18e2f4e`, suite 209/209 (parent-supplied; not re-verified here —
no repo clone/JVM in this lane). Design source: locked 16 Dec community-secret doc +
OPS09-14 §1.4. **No main edit, no WAD/payload, nothing extracted.**

## Language (locked)
Eerie greenish-blue, never red; reserved exclusively for community secrets.
64×64 flat pad + low rim (our connective geometry, never inside community map),
4-frame shimmer PLAYPAL green→blue ramp, no custom palette, full-bright core/dim rim.
Fog = cosmetic RNG only; hum positional, audible 1 room away; chime step-in; arrival
whoosh below vanilla. Automap diamond only after host secret entered. Discovery
Whisper→Sigil→Scar; community tick separate from authored secret denominator.
Things proposed 3110 entry / 3111 exit / 3112 plaque (**verify registry; 3109 taken**).
No ID24-reserved linedef special. SOVEREIGN_EXTENDED only; Classic/VANILLA_STRICT inert.

## State machine (prototype/pads.py, kotlin/ArenaPad.kt)
`INERT | UNDISCOVERED→WHISPER(secret)→SIGIL(pad+plaque seen)→TRANSIT_IN→ARENA
→(RELIEF before final)→EXIT_FLARED→TRANSIT_OUT→COMPLETED(scar+trophy+reward once)`
Branches: ARENA→STEP_RETREAT→RETREATED (always, no reward/punishment, waves reset
on re-entry); ARENA/RELIEF/EXIT_FLARED→PLAYER_DIED→DEAD_CORPSE (corpse in arena,
segment timer dormant until REENTER_PAD, keys never drop, forfeit at Op end +1 warning);
COMPLETED/RETREATED→STEP_ENTRY revisit. Illegal transitions throw (incl. stepping on
dormant exit, entering before plaque seen). Co-op: pad holds until both arrive or
350 tics, budget ×1.6, corpse per-player; DM unlock after discovery (spec only).

## Trial logic
Director waves, host-band era pool, anchors = DM spawns + item alcoves, no in-sight
spawns, spawned drop nothing, alive/hitscan caps, relief before final pulse, wave
count scales with arrival power, pistol = honour-guard minimum (2 waves), no named
elite on era-band pads, deterministic seed run+map. Co-op picks keep authored
monsters + top-up; DM picks full waves. Reward sustain + era heavy-ammo at exit,
post-toll; never key/weapon-debut/campaign-critical.
Exit: authored exit if present (switch inerted by overlay); else BFS path-farthest
reachable point, ties centrality-low → LOS-false → |floorΔ|-low; validator reachable/
corpse-reachable/no key dep; damaging farthest → overlay-safe pad sector.
Exit pad dormant-dim until final wave breaks, then flare + chime.

## Permissions gate (fail-closed, tested)
Personal baked build (Glenn+brother, never git/public): allowed **only with verbatim
txt hashed + plaque**. Distributable extraction: UNKNOWN/PERSONAL_ONLY,
DISTRIBUTE_UNMODIFIED_WITH_TXT, and CC BY-NC-ND all **deny** (extraction =
modification/reuse); only REUSE_WITH_CREDIT passes. Never strip credit, never sell.

## Dwango5 MAP01 — first real pad proposal
Host: Doom II MAP01 Entryway secret (Op9, band's only pad; Ops10–14 none, chapter-
select revisit). Arena: Dwango5 MAP01 (1995, Various/DWANGO team, Top-100).
Pool MAP01–02 era — zombieman/shotgunner/imp/demon/spectre; **no chaingunner/
revenant**; alive cap 12, hitscan cap 4, no elite, reward sustain+shells, music
D_PSX08 bed (no borrowed track claim). Plaque: name/author/year/WAD/Top-100 line/
"community secret — not id Software", txt verbatim in pack + readable in-game.
Permission: **no permission section → PERSONAL_ONLY**; distributable denied.
Gate currently fails even personal bake: `txt_sha256=None` until verbatim txt is
captured+hashed from the release zip at bake time (deliberate fail-closed).
Op1 remains tease/prototype annex off E1M9 (our geometry) — no E1 community map.

## Tests
`python3 -m unittest discover -s tests` → **10/10 OK** (inert/hash, ladder, full
trial/flare/reward-once, retreat-reset, death/corpse, caps/pool/determinism/co-op,
no-in-sight, exit BFS/tiebreak/key/damage, permissions, plaque/IDs).
Kotlin mirror is **uncompiled** (no JVM on VM) — port tests into suite 209+ on laptop.

## Patch / integration (for parent, not applied)
1. Add `ArenaPad.kt` as VirtualSeamTransit sibling; checkpoint at pad entry, director
   budget priced post-toll like seam transit. Adapt `planWaves` seam to real Director API.
2. Registry: confirm 3110–3112 free; register inert in VANILLA_STRICT + inertness test.
3. Overlay data: pad placement in Entryway secret, annex adjacency/vista, exit-point
   validator run on real Dwango5 MAP01 sector graph (needs payload — bake-side only).
4. Save/demo: pad state + scar/trophy/discovered + wave seed; fog/hum cosmetic streams.
5. Bake gate: call `permissionGate` in pack bake; fail build on txt-hash/plaque miss.

## Gaps / Glenn calls
- Director API, thing registry, save format unverified from this lane (no clone).
- Wave tuning numbers (cost/budget/power) are placeholders; Dwango5 wave count at
  expected arrival is an open Glenn call (OPS09-14 §1.8).
- PLAYPAL indices, hum/fog assets, retro+HD readability: unbuilt, device gate owed.
- Real exit-point output on Dwango5 MAP01 not run (no payload in lane, by design).
- Co-op/DM reuse, chapter-select UI, trophy screen wiring: spec only.
- One-per-band, Op1 tease vs forced E1 map: prior Glenn calls, assumed as locked doc.
