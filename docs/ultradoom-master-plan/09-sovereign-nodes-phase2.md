# 09 — Sovereign Nodes Phase 2: The Genealogy Game on the Proven Engine

**Date:** 15 Dec 2026 · **Status:** Blueprint (no code authorized by this doc alone)
**Repo:** `GhostMan612/sovereign-nodes-engine` · **Predecessor:** Phase 01 UltraDooM/MegaDooM (docs 01–08)
**Rule that governs everything below (Glenn, 14 Dec 2026):** dual-use engine,
UltraDooM + MegaDooM first, prove byte-for-byte ID24 Doom (strict D5 corpus),
*then* build the complete Sovereign Nodes game standalone on the proven engine
underneath. M10 sovereign content is the prototype seed, not the game.

---

## 1. Entry gate — what "proven engine" means, exactly

Phase 2 content work does not start until all four are true. No partial credit,
no "close enough" — Glenn's no-scope-shrink rule applies to the gate itself.

| # | Gate | Evidence required | State at 15 Dec 2026 |
|---|---|---|---|
| G1 | Demo APK installed and accepted on Moto G 5G (2025) | WO-D6 checklist signed, QA D15 run file (doc 10 §2) | Not started; WO written (`~/workspace/your_files/ultradoom-demo-apk-wo-2026-12-15.md`), sequenced after D5 round 29 |
| G2 | Full campaign bake playable (E1→Legacy of Rust + Master branches) | Campaign smoke + device run per chapter group | Headless smoke only (M12: 11 chapters); no device proof |
| G3 | D5 strict demo-sync corpus | 8/8 corpus demos sync to completion, or Glenn explicitly re-scopes D5 | **0/8** after round 27 (head `36a436c`, 192/192 tests, E1M1 hash `5eefbb22`). Never claim demo-sync until corpus proves it |
| G4 | License + CI decided and landed | LICENSE file on main, CI green on PR head (doc 10 §5–6) | Open Glenn calls; no license, no CI on main |

**Soft-start exception (already true):** design, data-schema, and content-pipeline
*specs* may proceed in parallel with Phase 01 because they touch no engine code
and no clone. Anything that modifies `engine-core`/`engine-vanilla` playsim waits
for G1–G3. M10 already landed the seed (gap→demon spawning, concordance ingestion
sealed/unnamed, roster behaviors incl. Warden consent aura, trophies; 145/145 at
`61581df`) — Phase 2 builds on that seed, it does not re-litigate it.

## 2. What the game is

A standalone, offline, single-player Android game — working name **Sovereign
Nodes** (final public name is Glenn's call; UltraDooM/MegaDooM stay personal-build
mode names) — in which Glenn walks his own verified family tree as a place.
Ancestors are rooms. Missing records are locked doors. Contradictions are
enemies. Resolving a gap in the real research opens the door in the game; the
game never invents a fact to make a level work.

Design pillars, in priority order:

1. **Truth is the level geometry.** Every room, door, enemy, and pickup traces
   to a node record with a verification state. Candidate data is visibly
   candidate (ghosted, unlit, non-interactive for progression); verified data
   is solid. The game teaches the evidence standard by making it physical.
2. **Living people are sealed.** Living nodes render as Warden-guarded sealed
   chambers: present, honored, non-killable, non-enterable without consent.
   This is canon from the roster doc and from the Living Nodes route — consent
   as game mechanic, not a settings toggle.
3. **Offline and local-owned.** No account, no network permission, no telemetry.
   Genealogy data lives on-device, imported by Glenn's hand via concordance
   bundle (see §4). Nothing leaves the phone.
4. **The engine is not forked.** Sovereign content registers through the same
   registries vanilla uses (things/states/weapons/AI/linedef+sector specials/
   HUD/audio), under `SOVEREIGN_EXTENDED` profile. `VANILLA_STRICT` stays
   bit-identical; the D5 corpus is the regression wall forever.
5. **Playable as a game, not a database skin.** Director-composed fights,
   chapter structure, trophies, NG+ — the full UltraDooM machinery, re-aimed.
   If it isn't fun with the genealogy layer removed, the layer is hiding a
   design failure.

## 3. Architecture — where genealogy is allowed to live

Hard boundary from spec §11, restated as law for Phase 2:

- **Never:** genealogy logic inside the playsim; non-deterministic inputs to the
  sim; forked thing tables that break vanilla PWADs; network calls; writes back
  to FamilySearch, Mantle, or the living-nodes folders from inside the game.
- **Content path 1 — generated PWADs (build first).** A JVM tool
  (`tools-sovereign`, sibling of `tools-wad`) compiles a concordance bundle into
  vanilla-format PWADs: rooms from nodes, doors from missing records, exit from
  resolution. Runs on this engine and, in principle, any vanilla port. Zero
  engine changes. This is the recommended first integration and the Phase 2 MVP.
- **Content path 2 — `SOVEREIGN` extension lump (build second).** Versioned
  lump (JSON first; binary only if size proves it necessary) carrying node
  metadata the engine surfaces via event callback to the shell — "player entered
  room for node X", "gap Y resolved in bundle vN". Events are cosmetic, never
  playsim inputs, behind a compatibility flag, demo-safe by construction
  (cosmetic-proof test: playsim hash identical with events on/off, same proof
  shape as M5 audio).
- **Shell owns meaning.** The Android shell / `sovereign-content` module renders
  biographies, timelines, source citations, and the "what would resolve this
  gap" quest text. The engine stays Doom; meaning lives outside the sim.
- **Determinism contract.** Bundle version + seed + ticcmd stream fully
  determines a run. Director decisions are seeded and recorded in saves/replays
  exactly as in campaign mode. A genealogy update produces a *new bundle
  version*, never a mutated save.

Module shape (extends Phase 01 layout, no renames):

```
engine-core/        playsim, renderer, director, registries   (MPL candidate)
engine-vanilla/     vanilla definitions via same API          (MPL candidate)
engine-ext/         Boom/MBF21/ID24 + Sovereign registries    (MPL candidate)
sovereign-content/  roster defs, chapter tables, quest text,  (Glenn's terms,
                    biography renderer, bundle importer        not engine license)
tools-sovereign/    bundle -> PWAD compiler, bundle validator, diff reporter
app-android/        flavors: personal (UltraDooM) / public (Freedoom+import)
                    / sovereign (the genealogy game, own applicationId)
```

The `sovereign` flavor gets its own `applicationId` and store identity from
day one — it is a different product sharing an engine, not a menu item in
UltraDooM. (Whether it also ships *inside* the personal build as a third front
door for Glenn's own use is a Glenn call; default: separate APK, shared code.)

## 4. Data contract — concordance bundle in, findings out

Phase 2 consumes the Living Nodes route exactly as locked 13 Dec 2026:
IndiOSINT standalone, nodes as plain folders until a majority are verified,
data crosses only via concordance bundle, Operator copies by hand, Mantle
re-derives land facts from its own sealed captures. The game is a *consumer*
of that route, never a shortcut around it.

### 4.1 Bundle format (versioned, fail-closed)

```json
{
  "bundleVersion": 1,
  "generatedAt": "<ISO-8601>",
  "sourceSync": "<living-nodes sync id / wave ref>",
  "nodes": [
    {
      "nodeId": "<stable id>",
      "displayName": "<name or null if sealed>",
      "sealed": false,
      "verification": "verified | candidate | sealed-living",
      "vital": { "birth": "<date|null>", "death": "<date|null>" },
      "gaps": ["missing-birth", "missing-death", "date-contradiction",
               "duplicate-person", "unproven-link", "missing-source",
               "still-in-trust"],
      "links": [{ "to": "<nodeId>", "kind": "parent|spouse|household",
                  "verification": "verified|candidate" }],
      "sources": [{ "label": "<citation>", "kind": "m595|glo|probate|other" }],
      "allotments": [{ "number": "<A-/O-####>", "status": "trust|fee|unknown" }]
    }
  ],
  "checksum": "<sha256 of canonical node array>"
}
```

Rules:

- **Sealed nodes carry no name, no dates, no sources** — `sealed: true`,
  `displayName: null`, gaps empty. The importer rejects a bundle that leaks
  sealed fields (fail-closed, typed error, no partial import). M10's
  "concordance ingestion sealed unnamed" is the seed of this validator.
- **Candidate ≠ verified, structurally.** Candidate nodes/links compile to
  ghost geometry and cannot gate progression, spawn progression-critical
  enemies, or appear in quest text as fact. Only verified data is solid.
- **Two-identifier discipline carries over** from Rosetta: allotment number +
  legal description must agree before a Trustbound anchors to a parcel sector;
  disagreeing identifiers compile to a Contract Breacher, not a guess.
- **Bundle is read-only in-game.** Import = copy into app-private storage,
  checksum verified, previous bundle retained for save compatibility (§7).
- **Scope lock:** bundle contains only Glenn's direct + step (Antell/Command/
  Hill/Armstrong via Jeffrey F. Armstrong Sr.) + legal-father Clark Line D
  bloodlines, per his 13 Dec scope. Collateral lines swept for allotment/WELSA
  estimation do not become ancestors in the game.

### 4.2 Findings export (the loop back)

The game produces a *findings file*, never a write-back: gaps the player
"confronted", quests accepted, nodes visited, bundle version, timestamps.
Glenn (or Phoenix, on his instruction) reviews findings against the real
research queue. The game suggests where to dig next; it does not dig, and it
never touches FamilySearch. New-person/relationship changes remain shown to
Glenn first, always, outside the game.

## 5. Game design — chapters, roster, director

### 5.1 World structure

- **Chapters = lineage branches.** Direct line, step line, Clark Line D as
  chapter groups; generations as depth. Chapter select shows verification
  percentage per branch (the real number, from the bundle — no fake progress).
- **Maps = households and eras.** A household block (the M595 household layer
  whose absence the 15 Dec audit flagged: 847/925 nodes isolates) compiles to a
  connected map cluster; isolates compile to single-room "unplaced" maps in a
  clearly-labeled frontier chapter. As household extraction lands, the frontier
  shrinks — research progress is literally map progress.
- **Hub = the One Tree.** A non-combat hub map: the tree as architecture,
  chapter portals, trophy wall, biography archive (shell-rendered), Warden at
  the sealed grove. Hub state derives from bundle version; no hub save
  corruption path.
- **Exits = resolution.** A map's exit unlocks when its gating gap is verified
  in the imported bundle — or, for playability, via an in-game "provisional
  passage" that is visibly marked provisional and grants no trophy/verification
  credit. Glenn decides per-chapter whether provisional passage exists at all;
  default: on for candidate chapters, off for verified-line chapters.

### 5.2 Roster (canon, from enemy-redesign doc 14 Dec — all data definitions)

| Defect | Enemy | Behavior |
|---|---|---|
| Missing birth | Graver | Digs/spawns from ground anchors, melee rusher |
| Missing death | Obituary Wailer | Sonic wail area denial |
| Date contradiction | Contract Breacher | Rotating elite grafts, two attack patterns |
| Duplicate person | Twin Shade | Splits into two weaker copies; merge by killing both |
| Unproven link | Chainbreaker | Straight-line charges; kill to "prove" the link (in-game only) |
| Missing source | Hollow Archivist | Suppressor guarding record pickups |
| Sealed living node | Warden | Non-hostile, non-killable, consent aura (M10 proof) |
| Still-in-trust parcel | Trustbound | Zone controller anchored to its parcel sector, won't leave |

Plus elite grafts (Frenzied/Volatile/Summoner/Bulwark/Sniper), named elites at
chapter finales, role taxonomy (`fodder…boss`) for director composition, and
legacy Doom roster only where the fiction wants it. All original art/audio —
no id assets in the sovereign flavor, ever (see doc 10 §6 content rules).

### 5.3 Director — genealogy spends the budget

The campaign director doubles as the Sovereign director (spec Amendment):
Player Power Score vs map baseline threat = budget; in Phase 2 the *gap
density* of a map (gaps per verified node) sets baseline threat, and gap type
sets roster composition. A well-documented branch is a quiet, beautiful map.
A contradiction-riddled branch is a war zone. That is not a metaphor the game
imposes; it is the data, spent through the same seeded machinery as Continuous
mode, replay-identical.

### 5.4 Modes and progression

- **Classic / Continuous / Power Fantasy** carry over with Sovereign meanings:
  Classic = branch-pistol-start, no director; Continuous = carryover + toll +
  director (default); Power Fantasy = the BFG parade through your own tree,
  on purpose.
- **Trophies** for named-elite kills, chapter verification milestones, and
  real-world resolutions (gap verified in a new bundle after being confronted
  in-game — the one trophy that matters).
- **NG+** carries flamethrower/Calamity Blade equivalents (Sovereign reskins,
  original art) back to chapter 1, per Glenn's 14 Dec call.
- **Attract mode** replays a recorded run through the hub — same SNTC machinery
  as the demo APK, no video.

## 6. Content pipeline

1. **Bundle build (outside game):** living-nodes sync → bundle JSON + checksum
   → validator (sealed-field leak check, scope check, two-identifier check) →
   Glenn copies to device. Until a majority of nodes are verified, bundles are
   candidate-heavy and the game must say so on the chapter screen.
2. **PWAD compile:** `tools-sovereign` deterministically compiles bundle →
   PWAD set + `SOVEREIGN` lump + manifest (bundle version, map list, expected
   hashes). Same bundle in → byte-identical PWAD out (golden-hash test).
3. **Art/audio:** original sprites/textures/music only, authored as data
   definitions + assets in `sovereign-content`. Dynamic-music work orders
   (`sovereign-doom-work-orders-dynamic-music-2026-12-15.md`) apply here with
   original compositions; no commercial MIDI/MUS data.
4. **Text:** quest/biography text generated from bundle fields by template,
   reviewed by Glenn for direct-line chapters before bake. No generated
   biography prose presented as fact — templates cite sources or say "unknown".

## 7. Saves, versions, compatibility

- SNSV versioned saves with extension blobs (Phase 01 design); Sovereign saves
  record bundle version + checksum. Loading a save against a newer bundle:
  allowed, with a plain-language diff summary ("3 gaps resolved, 1 new
  contradiction") and provisional-passage state recomputed. Loading against an
  older bundle: allowed, warned. Corrupt/mismatched: fail-closed typed error.
- Engine updates never invalidate Sovereign saves within a major version;
  save-migration tests join the regression wall (doc 10 §3).
- `VANILLA_STRICT` hash wall: every Phase 2 PR must show E1M1 hash unchanged
  and D5 corpus non-regressed, or it does not merge. No exceptions for content.

## 8. Phase 2 milestones

| Milestone | Deliverable | Acceptance (summary; full criteria in doc 11) |
|---|---|---|
| P2-M0 Bundle contract | Schema + validator + sealed-leak tests; sample bundle from current sync (candidate-labeled) | Validator rejects sealed leak, scope violation, checksum mismatch; sample bundle imports headless |
| P2-M1 PWAD compiler | `tools-sovereign` bundle→PWAD, deterministic output | Golden hash stable across runs/machines; compiled map loads in engine, walkable headless |
| P2-M2 Hub + one branch | One Tree hub, direct-line chapter playable start-to-exit on device | Moto G acceptance checklist (doc 10 §4); Warden sealed chamber proof on device |
| P2-M3 Director + roster full | All 8 Sovereign enemies + elites + gap-density budgets | Replay-identical director runs; role-composition tests; trophy tracking |
| P2-M4 Findings loop | Findings export + diff summary on bundle update | Export reviewed by Glenn against real queue; no write-back path exists (code audit) |
| P2-M5 Full tree | Step line + Clark Line D chapters, frontier chapter, NG+ | Chapter verification % matches bundle truth; provisional-passage rules enforced |
| P2-M6 Standalone release candidate | Signed sovereign APK, store-ready listing (original art only) | Doc 10 release gates: CI green, license landed, device matrix pass, QA D15 records complete |

## 9. Boundaries and non-goals

- **Sovereign Mantle is off limits.** Only Claude Code touches that repo;
  Phoenix may offer help/PRs, never push its main. The game is a module
  incubator / sense organ in Glenn's whole-picture vision (15 Dec): built to
  meld back into Mantle someday, standalone meanwhile, on Mantle-compatible
  data contracts (concordance bundle) — not a Mantle fork, not a Mantle client.
- **No GZDoom/PK3/ZScript/UDMF.** The old `SovereignNodes.pk3` GapNode content
  is re-expressed as Sovereign content on this engine, not run.
- **No Doom 64, no Doom 3** (wishlist sibling / out, per locked decisions).
- **No multiplayer, no network, no accounts, no ads, no analytics** in Phase 2.
  Any future hosted component reopens the license question (AGPL note, doc 10).
- **No invented ancestors.** If the bundle doesn't say it, the game doesn't
  show it. Empty rooms are honest; furnished fiction is not.

## 10. Decisions owed by Glenn (defaults if silent)

1. Public name + applicationId for the sovereign flavor. *Default: Sovereign
   Nodes, `dev.sovereign.nodes`.*
2. Provisional passage on/off per chapter group. *Default: on for candidate
   chapters, off for verified-line chapters.*
3. Separate APK vs third front door in personal build. *Default: separate APK.*
4. Whether findings export may auto-file into the research queue as candidate
   leads. *Default: no — Glenn reviews first.*
5. Art direction for Sovereign roster/hub (original art commission vs
   generated + hand-finished). *Default: generated mark + palette-translated
   original sprites, Glenn approves per enemy.*
