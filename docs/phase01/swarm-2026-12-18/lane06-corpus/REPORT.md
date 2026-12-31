# Lane 6 — Lawful D5 demo-corpus acquisition + harness manifest spec

Date: 2026-12-18. Isolated lane; no main/repo edits. No copyrighted payload
downloaded or copied. Hashes/headers below are from the Freedoom 0.13.0 copy
already on this VM (`~/workspace/m12-work/freedoom/freedoom-0.13.0/`).

## Verdict up front

- **Corpus is still 0/8. FULL 10823 is parked. Demo-sync is NOT claimed.**
  10823 is a survival/death-tic proxy, not a sync criterion: there is no
  recorded *expected* (oracle) outcome for any of the 8 demos to compare
  against, so "sync" is currently unmeasurable, not merely unachieved.
- The existing 8 are already lawful (Freedoom, BSD-3-Clause) — acquisition
  legality is not the binding constraint. The binding gaps are:
  1. **No oracle expected-state** (exit/death tic, kills/items/secrets,
     health/ammo/position checkpoints) from a reference playback.
  2. **Corpus shape**: 8 long attract demos, mixed 1–3 players, all dying
     far before their terminator in our engine — poor fault isolation.
  3. **One malformed lump**: freedoom2 DEMO3 (MAP22) has no `0x80`
     terminator and a non-tic-aligned length (see audit). Intake validation
     must flag, not silently absorb, this.
  4. **No reference port on the VM** (chocolate/crispy/dsda/prboom/woof all
     absent) to generate oracle outcomes black-box.

## Audit of the current 8 (verified locally, header + hash only)

IWAD pins: `freedoom1.wad` 28,795,076 B sha256
`7323bcc168c5a45ff10749b339960e98314740a734c30d4b9f3337001f9e703d`;
`freedoom2.wad` 28,787,748 B sha256
`a8772e088847032510d97ba2312406a6998f21cbab44d4ff10696faa9c0ecd4b`.
(Freedoom1 hash matches the published 0.13.0 checksum found in web search.)

| IWAD | Lump | Map | Ver | Skill byte | Players | Tics* | Lump bytes | Terminator |
|---|---|---|---|---|---|---|---|---|
| freedoom1 | DEMO1 | E1M6 | 109 | 2 | 1 | 7117 | 28482 | 0x80 |
| freedoom1 | DEMO2 | E2M4 | 109 | 3 | 3 | 7089 | 85082 | 0x80 |
| freedoom1 | DEMO3 | E3M9 | 109 | 3 | 3 | 6042 | 72518 | 0x80 |
| freedoom1 | DEMO4 | E4M6 | 109 | 3 | 3 | 3136 | 37646 | 0x80 |
| freedoom2 | DEMO1 | MAP03 | 109 | 2 | 1 | 2664 | 10670 | 0x80 |
| freedoom2 | DEMO2 | MAP10 | 109 | 3 | 2 | 5444 | 43566 | 0x80 |
| freedoom2 | DEMO3 | MAP22 | 109 | 3 | 1 | 2792† | 11183 | **none†** |
| freedoom2 | DEMO4 | MAP23 | 109 | 3 | 2 | 4662 | 37310 | 0x80 |

\* tics = (bytes − 13 header − 1 terminator) / (4 × active players), exact
for 7/8. † MAP22: (11183−14) mod 4 = 1, last byte `0x00` — truncated or
footer-bearing; harness must record `terminator: "missing"` and treat its
expected end-state as unknown until oracle playback shows how a reference
port ends it. All 8: deathmatch/respawn/fast/nomonsters flags = 0.
Note skill byte is 0-based in the header (2 = Hurt Me Plenty); the harness
log prints skill=3 for E1M6, i.e. it displays byte+1 — manifest stores the
raw byte to avoid off-by-one ambiguity. Lump sha256s are in
`corpus-manifest.example.json`.

## Lawful acquisition tiers (in priority order)

### T0 — Synthetic micro-demos on authored maps (best isolation, zero rights risk)
Author tiny original PWAD maps (one mechanism each) + script-generated
ticcmd streams, recorded/played back in a reference port to fix the oracle
outcome. We own map + demo outright; repo-safe. Target 40–60 demos,
35–3500 tics each. This is the tier that actually localizes desyncs;
attract demos only prove the aggregate.

### T1 — Freedoom (BSD-3-Clause; repo-safe with COPYING/CREDITS retained)
- Existing 8 attract demos (above). Acquire only from the official release
  (freedoom.github.io / GitHub `freedoom/freedoom` v0.13.0) and verify
  against the published checksums (`downloads.json`); pin version+sha256 in
  manifest. Freedoom ≥0.13 is vanilla-compatible (savegame-overflow
  exception), which is what makes it a valid vanilla-strict substrate.
- **Self-recorded Freedoom demos**: Glenn/Phoenix record short completions
  in a reference port at complevel 3 (Phase 1) / 2 (Phase 2), single
  player first. We hold the demo rights; IWAD is BSD. Target ~20: spread
  across episodes, skills 2–4 (bytes 1–3), secret exits, boss maps.
  Short completions beat long deaths: expected outcome is an exit tic +
  intermission stats, unambiguous to verify.

### T2 — Shareware `doom1.wad` v1.9 (freely distributable, unmodified only)
id's shareware licence + Carmack's 1999 clarification: copies may be given
away, no charge, **no modification/derivative works**. So: reference the
whole unmodified WAD by hash (Debian `doom-wad-shareware` is a clean
source), never extract/redistribute its DEMO lumps separately, never ship
it in a paid bundle. Value: genuine id-recorded E1 attract demos + a
substrate for self-recorded E1 demos on real id geometry. Optional tier —
T1 covers most of it with cleaner rights.

### T3 — Community demos: DSDA / Compet-n / idgames `/lmps` (local-only)
Publicly posted ≠ freely licensed: the DSDA archive snapshot states
copyright in each performance remains with its author, all rights
reserved, absent per-file documentation. Therefore:
- Download for **private local testing only**; never commit to git, never
  push to shared Drive, never redistribute. Manifest records URL, author,
  per-file txt permission verbatim-class, and `redistribution: "local-only"`.
- Most require a commercial IWAD Glenn already owns (wad vault) — demo
  playback needs the exact IWAD/PWAD/DEH set + complevel; a demo without
  pinned dependencies is not a corpus entry.
- Prefer demos on Freedoom or on PWADs whose txt grants redistribution,
  and vanilla complevels (2/3/4) for the D5 gate; Boom/MBF21 demos belong
  to a separate later corpus, never mixed into the vanilla claim.
- idgames `/lmps` is closed/legacy; DSDA (dsdarchive.com) is the live
  archive. Its rules confirm the legitimacy test we should mirror: a demo
  must play back in the original environment (complevel 2 = Doom II,
  3 = Ultimate Doom, 4 = Final Doom).

### T4 — Glenn's commercial IWAD internal demos (hash-only, local-only)
Ultimate Doom / Doom II / Final Doom DEMO lumps from Glenn's own copies:
lawful to *run* locally, never to copy into repo/Drive/reports. Manifest
carries hashes + headers only; harness resolves the WAD from the local
vault by hash and fails closed if absent. This tier is the eventual
"real id geometry + id demos" proof, but it can never be CI-portable.

**Never**: downloading commercial IWADs/PWADs from abandonware sites,
extracting shareware lumps, or treating a DSDA/idgames posting as a
licence. When in doubt, the entry stays `redistribution: "local-only"` or
is dropped.

## What demos are needed (coverage matrix)

Per tier, cover mechanisms, not just maps. Minimum matrix before any
sync claim:

- **Movement/collision**: run/strafe/turn (shorttics), wall slide, 24-unit
  step-up, dropoff/ledge, thing blocking (incl. z-overlap), teleport
  (incl. telefrag in coop), lifts, doors (incl. monster-opened), crushers,
  donut/floor specials, switches, key doors, secret sectors/exits.
- **Weapons/RNG**: every weapon incl. SSG/BFG, hitscan spread + damage
  dice, projectile speed/collision, splash, autoaim vertical, berserk.
- **Monsters**: every Doom I + II species at least once (incl. Arch-vile
  resurrection, Pain Elemental soul cap, Revenant homing, Cyberdemon/
  Spiderdemon, Icon of Sin MAP30, MAP07 boss specials), wake by sight and
  by sound, infighting, pain/death states, monster doors/teleports.
- **Game flow**: multi-map demo (exit → next map in one demo), secret
  exit, death + demo-end, intermission stats, skills 1–5, nightmare
  respawn/fast, `-respawn`/`-fast`/`-nomonsters` flag demos, coop 2–4
  players, deathmatch (separate sub-corpus; frags in expected state).
- **Formats**: vanilla v109 shorttics is the D5 gate. Longtics (v111),
  Boom (200–202), MBF (203), MBF21 (221), UMAPINFO/ID24 formats are
  *separate* corpora with their own gates — a pass there never substitutes
  for vanilla, and vice versa. PrBoom+/DSDA demo footers (IWAD/PWAD/DEH
  params appended after terminator) must be parsed and cross-checked
  against the manifest, not trusted blindly.

## Oracle + verification criteria (the strict part)

A demo without an oracle outcome is a *probe*, not a test. For each entry:

1. **Intake validation** (fail closed): header parse (version, skill byte,
   episode/map, flags, POV, player mask); length congruence
   `(bytes − header − terminator) mod (4 × players) == 0` for v109;
   terminator present or explicitly flagged; every dependency (IWAD,
   PWADs in load order, DEH/BEX) pinned by sha256 + byte count;
   complevel declared and consistent with version byte.
2. **Oracle generation** (black-box only — run a reference binary, never
   read its source; clean-room rule): Chocolate/Crispy with `-strictdemos`
   for vanilla, or DSDA-Doom at the declared complevel. Record port name,
   version, full argv, config hash. Capture `-statdump` output (per-map
   kills/items/secrets/time — the established vanilla regression method,
   cf. Chocolate's statcheck over Compet-n) **plus** final-state fields
   statdump lacks: health/armor/ammo/weapons/keys, raw fixed-point
   position/angle, death tic or survival-to-terminator, exit tic per map.
   Two oracle runs must be byte-identical; ideally two different ports
   agree before an entry is marked `oracle.status: "verified"`.
3. **Checkpoint hashes**: canonical playsim state hash every 350 tics
   (fields enumerated in schema: players, things, sectors, RNG index;
   renderer/audio excluded). This turns "desynced somewhere in 7117 tics"
   into a first-divergence tic.
4. **Pass criterion**: FULL rung only; every checkpoint + final state
   exact, zero tolerance. PLAYER_ONLY/WAKE/WEAPON rungs remain
   diagnostics and never count toward the gate. Death-tic sums (10823)
   remain a progress proxy only.
5. **Claim discipline**: gate = T0 100% + T1 8/8 attract + T1 self-recorded
   set 100%, then the claim is scoped: "vanilla demo-sync on corpus
   <manifest-hash>", never universal. Hold out a sealed subset (hashes
   published, demos unexamined) against oracle-overfitting; any engine
   change that moves a checkpoint hash is a failure until re-verified
   against the oracle, not a new baseline by fiat.
6. **Provenance**: every entry carries source, author, licence/permission
   class, redistribution class (`repo-ok` / `local-only` / `hash-only`),
   acquisition date. Entries missing any of these do not enter the corpus.

## Manifest format

`corpus-manifest.schema.json` (JSON Schema draft 2020-12) +
`corpus-manifest.example.json` (the real 8, oracle fields honestly null) +
`validate_manifest.py` (stdlib-only checker: schema-lite structural checks,
length congruence, terminator, hash format, redistribution gating).
Key design points: raw header bytes stored (no derived skill), dependencies
pinned by hash with load order, oracle block separate from demo block,
expected state per map, checkpoint list, `status` lifecycle
(`probe → oracle-pending → verified → gated`), and a top-level
`claim_scope` string that must be quoted verbatim in any sync claim.

## Gaps / next steps (ordered)

1. Install a reference port (Crispy or DSDA-Doom binary) — Glenn/laptop
   decision; black-box use only, no source reading. Without it, no oracle,
   no measurable sync. **This is the binding constraint.**
2. Generate oracle outcomes for the existing 8 (incl. resolving MAP22's
   missing terminator behaviour) and fill the manifest; re-baseline 10823
   as distance-to-oracle per demo instead of raw death sum.
3. Build T0 synthetic micro-demo set (authored maps + scripted ticcmds) —
   can start now, no downloads needed.
4. Self-record T1 Freedoom short completions (~20) once a reference port
   exists.
5. Only then consider T3/T4 entries, local-only, per-file permission check.
6. Harness changes implied (spec only, not done here): manifest-driven
   corpus runner (replace hardcoded freedoom1/2 `--ladder`), checkpoint
   hashing, first-divergence report, fail-closed dependency resolution
   by hash.

## Sources (web, public)

- Freedoom licence/status: doomwiki.org/wiki/Freedoom (BSD-3-Clause,
  0.13.0 vanilla-compatible); official checksums via freedoom.github.io
  `downloads.json` (as cited in search results).
- Demo format: Doom Wiki "Demo" (13-byte v1.4+ header, 0x80 terminator,
  ticcmd stream); unofficial LMP format description (demospecs.half-empty.de).
- DSDA rules/complevels + rights: dsdarchive.com/rules; DSDA archive
  snapshot rights summary (archive.org/details/dsda-2-final).
- Statdump regression method: Doom Wiki "Statistics driver" (statcopy/
  statdump, Chocolate statcheck over Compet-n); chocolate-doom manpage
  (`-statdump`, `-strictdemos`, `-timedemo`).
- Shareware terms: id Limited Use licence + Carmack 1999 clarification,
  as reproduced in Debian doom-wad-shareware copyright file.
- Demo footers: PrBoom+ changelog (DemoEx footer: VERSION/PORTNAME/PARAMS).
- idgames `/lmps` closed, DSDA/Compet-n successors: Doom Wiki
  "Idgames archive".
