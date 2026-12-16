# UltraDooM Master Plan 08 — Original Level Generation: Formula, Metrics, Swarm

**Date:** 15 Dec 2026
**Status:** Blueprint for Glenn's review. No clone edits, no WAD/music files
touched or included.
**Companions:** `01-vision-two-flavors.md`, `06-director-elites-roster.md`,
`07-dynamic-music-hodges.md`, `09-sovereign-nodes-phase2.md`
**Sources read:** `01-vision-two-flavors.md`,
`sovereign-doom-work-orders-dynamic-music-2026-12-15.md` (WO-07…WO-11),
Doom-engine topic memory (clean-room Route B, M10 Sovereign seed).

Claim labels: **verified** = checked in a source above, **assumed** = design
proposal in this blueprint, **untested** = needs implementation/device runs.
Verified today: **no level generator exists**; the renders Glenn liked were
Freedoom start views through our renderer, not generated levels. This doc is
the path from that honesty to levels we own.

---

## 1. Why original levels, and why a formula first

UltraDooM's campaign is Glenn's baked content (doc 01/02). Sovereign Nodes
and any public flavor need levels **we own outright** — geometry, textures,
music, names, all original. Glenn's direction (verified 15 Dec): map out
solid work orders first, figure out a generation formula for levels "to
their specific liking," then use swarms to build levels to that formula —
including a clean-room mini-swarm studying official WAD map *structure*.

Order matters and is not negotiable in this plan:

```
metrics (WO-07) → formula (WO-08) → generator+editor (WO-09)
                → validation harness (WO-10) → swarm production (WO-11)
```

A swarm generating before the formula exists produces volume without
taste; a generator before validation produces unplayable volume faster.
Each stage gates the next.

## 2. Clean-room metrics study (WO-07) — numbers cross, layouts never

### 2.1 What the mini-swarm measures

Parallel agents run measurement scripts locally against Glenn's lawfully
owned WADs and Freedoom, outputting **aggregate statistics only**:

| Metric family | Examples |
|---|---|
| Space | Room area/height distributions, corridor width/length, door width, ceiling-height variance per map |
| Topology | Loop-vs-linear ratio, hub degree, key-to-lock distance (graph hops and units), secret count/placement depth |
| Combat density | Monsters per 10k sq units by skill, composition by role (doc 06 taxonomy), encounter spacing along the critical path |
| Economy | Ammo/health/armor per monster-HP by skill, pistol-start viability margins, weapon introduction order/timing |
| Light & mood | Sector light-level histograms, dark-sector fraction, flicker/pulse special frequency |
| Verticality | Floor-height delta frequency, lift/stair counts, sniper-gallery elevation bands |
| Pacing | Critical-path length, time-to-first-key / first-arena / exit in bot runs, fight-vs-traverse alternation |

Deliverable: `docs/design/map-metrics.md` — histograms, medians, bands,
per-era splits (Doom I techbase vs. Doom II vs. Plutonia brutality vs.
Freedoom). Reproducible by script; method in a source log like every
engine module.

### 2.2 What never crosses the wall

- No map geometry, vertex/linedef/sector data, or layout sketches in the
  repo, in prompts to generator agents, or in generated levels.
- No screenshots of official maps as generator reference. (Screenshots of
  *our* levels are the swarm's review currency, §6.)
- No texture/sprite/music assets; theme kits (§3.4) are original or
  Freedoom-licensed.
- Similarity guard: a candidate level that happens to echo an official
  layout is rejected at curation (§6) even if generated innocently —
  the check is Glenn's eyes plus, assumed, a local aggregate-fingerprint
  distance test run in the vault whose reference data never leaves it.

This is the standard clean-room metrics route (verified WO-07 framing):
ratios and bands are design language; layouts are expression. We learn
the language, we write our own sentences.

## 3. The generation formula (WO-08)

A grammar, not random soup. Glenn approves feel targets before generator
code (verified WO-08); parameter bands below are **assumed placeholders**
to be replaced by WO-07 numbers.

### 3.1 Chapter template

Each level slot declares: theme (techbase / hell / Sovereign-genealogy
variants, §3.5), target length 6–12 min first play, difficulty-curve
position (opener / standard / breather / finale), weapon-introduction
responsibilities, named-elite slot if finale (doc 06 §6), music
assignment (doc 07 decks/stem set), director allowance class (doc 06 §2).

### 3.2 Topology graph

Generated first as a graph, geometry second:

```
start → hub ─→ key branch A (key) ─→ locked gate → arena → exit
         │            │
         ├─→ secret branch (optional, reward, rejoins hub)
         └─→ resource cache / sniper gallery (loop back)
```

Rules (assumed, metrics-tuned): loops preferred over dead ends
(loop:dead-end ratio from WO-07); exactly one critical path with 1–3
keys; every lock visible before its key is found (telegraphed goal);
secrets branch off, never gate progress; hub revisits change state
(director wave, opened shortcut) so backtracking is gameplay, not
commute.

### 3.3 Room archetypes

Each graph node is instantiated from a parameterized archetype:

| Archetype | Size band | Height | Cover | Light | Fight shape |
|---|---|---|---|---|---|
| Arena | large | high | pillars/blocks | mid–bright | waves, director anchors |
| Corridor fight | narrow | low | alcoves | dim | rushers, shotgun work |
| Sniper gallery | long | split-level | rails/ledges | contrast | gunners above, fodder below |
| Trap room | medium | variable | sparse | dark→bright trigger | ambush, crusher/barrel set-piece |
| Resource cache | small | low | none | warm | reward, maybe one guardian |
| Boss pit | large | very high | minimal | dramatic | named elite / boss + escort |
| Hub | medium | mid | landmarks | bright | orientation, state changes |

Archetype parameters (size/height/cover/light bands) come from WO-07
distributions, not from copying any specific room. Connectors (doors,
lifts, stairs, teleporters) are chosen by graph edge type with width/
height rules from metrics.

### 3.4 Encounter, economy, secrets

- **Encounter budget:** director-style points (doc 06 §2.1 costs) by
  chapter slot and skill; composition by role recipe; placement anchors
  out of start sightlines, never key/trigger-critical. Authored
  encounters and director anchors are both emitted, so a generated level
  works in Classic (authored only) and Continuous (authored + director).
- **Economy:** ammo/health/armor ratios from WO-07 bands, pistol-start
  viable by construction and by validation (§5); Continuous surplus is
  the director's problem, not the level's.
- **Secrets:** 2–5 per map, telegraphed by texture/light/sound cues,
  rewards never required, each secret reachable and exitable without
  soft-lock (validated, §5).
- **Theme kits:** original texture/flat sets per theme (or Freedoom
  where licensed), consistent door/switch/key visual language across a
  chapter so players learn to read our levels the way they read id's.

### 3.5 Sovereign skin

Same grammar, genealogy-selected variants (doc 09): Graver burrow pits,
Warden consent gates (route around, never kill), Trustbound parcel
anchors, Hollow Archivist record vaults. Chapter structure derives from
concordance-bundle state; the generator consumes *counts and defect
classes*, never sealed personal data. A chapter about a missing birth
record and a chapter about a date contradiction should *play* differently
— archetype weights shift by defect class (assumed mapping, Glenn-tuned).

## 4. Generator and editor (WO-09)

- **Seeded, deterministic:** seed + formula version in save/demo header;
  same seed + version = same level, replay-safe. Formula changes bump
  the version; old seeds keep generating old levels or are explicitly
  retired, never silently different.
- **Output:** native map format through engine registries (ID24-shaped,
  verified architecture), plus WAD export for MegaDooM compatibility
  testing of *our* levels. Generated levels carry provenance metadata:
  seed, formula version, metrics-doc revision, author/curator.
- **Editor:** lightweight top-down sector/thing editor, desktop first,
  for hand-finishing generated maps and fully hand-built ones. Glenn and
  swarm use the same editor; round-trip of a generated map is lossless
  (acceptance). The editor is also the curation tool (§6): remix means
  open, adjust, re-validate, not regenerate-and-pray.
- **Anchor emission:** generator places director anchors (doc 06 §3) and
  music intensity zones (doc 07) as first-class output, validated with
  the level — a level is not done when geometry is done.

## 5. Playability validation harness (WO-10) — the swarm's gate

Automated, every generated or hand-built level, no exceptions. A level
ships only with a green validation report (QA D15 JSON) attached.

| Check | Method |
|---|---|
| Reachability | Graph + physics sim: start→keys→exit path exists; secrets reachable and exitable |
| Soft-locks | Door/lift/teleporter state search; no one-way trap without exit or death-reset |
| Combat sim | Bot playthrough completes on skill 2 and 4; death-spot heatmap; ammo economy never negative on pistol start |
| Fairness | No unavoidable damage on critical path entry; anchor sightline rules (doc 06 §3.2) machine-checked |
| Performance | Visplane/drawseg counts within vanilla-ish budgets; tic cost measured; device frame budget spot-check |
| Determinism | Replay hash stable; director-off run clean; seed regeneration byte-identical |
| Content law | Provenance complete; theme-kit assets original/Freedoom-licensed; no commercial lump names/assets |

Bot completion is a floor, not a ceiling: it proves *possible*, Glenn's
curation (§6) decides *good*. Death heatmaps that cluster at one doorway
mean the formula's encounter spacing is wrong for that archetype — feed
back into WO-08 parameters, not just that level.

## 6. Swarm production and curation (WO-11)

### 6.1 Roles and funnel

Once WO-08/09/10 land, parallel agents each own one chapter slot:

```
generate 20 seeds ─→ validate (WO-10) ─→ shortlist ~5 by rubric
   ─→ hand-finish best 1–2 in editor ─→ PR with validation report
   + screenshots of our level ─→ Glenn curates: keep / remix / reject
```

- Swarm agents never merge their own levels (verified WO-11). One PR per
  level, validation report attached, seed/formula provenance in the PR
  body. Single-builder rule still applies to the engine clone; level
  swarm runs on separate branches/workdirs.
- **Curation rubric** (assumed scoring, Glenn-weighted): readability
  (can a first-time player read the goal?), fight variety (role recipes
  actually varied?), pacing (fight/traverse alternation), secret quality
  (telegraphed, rewarding), identity (does this level have a memorable
  room?), director behavior (anchors produce pressure, not ambushes).
  Reject reasons are recorded and fed back as formula parameter changes —
  curation is how the formula learns Glenn's taste, which is the entire
  point of "levels to their specific liking."
- Remix is a first-class verdict: Glenn marks the room/fight to keep,
  swarm re-generates around it or hand-edits in the editor, re-validates,
  resubmits. Rejected seeds are archived with reasons, not deleted —
  the archive is training data for the next formula revision.

### 6.2 First targets

1. **Sovereign Nodes prototype chapter** (6–9 levels) proving the
   Phase 2 seed on the proven engine (doc 09 entry gate).
2. **Original MegaDooM episode** — a public-safe original campaign
   proving the pipeline end-to-end without genealogy data.
3. Thereafter: chapter slots as Glenn directs. Generated levels never
   replace baked campaign maps in UltraDooM; they are Sovereign/public
   content, or optional original branches Glenn explicitly commissions.

## 7. Legal shape — personal bake vs. original public

- **Generated levels are original works**: geometry from our grammar,
  assets original/Freedoom-licensed, names ours. They may live in the
  repo, ship in a public flavor, and be shared — the only content class
  in this plan with that freedom, which is precisely why the pipeline
  exists.
- **Personal bake** remains Glenn's WADs + music in the vault (doc 02);
  the generator never reads baked content as input. Metrics scripts read
  Glenn's WADs *locally* and emit aggregates (§2); scripts and aggregate
  outputs may be repo-side, WADs never are.
- **Public flavor** = Freedoom + generated/original levels + original
  music (doc 07 §6), asserted clean by provenance scan. If the public
  flavor revives, this pipeline is its content engine.
- Formula parameters derived from aggregate metrics are design knowledge,
  documented with method in the source log — the clean-room paper trail
  is part of the deliverable, not an afterthought.

## 8. Acceptance

- [ ] WO-07 metrics doc: reproducible scripts, aggregate-only outputs,
      source log, zero layout/asset data in repo (scan-verified).
- [ ] WO-08 formula doc + parameter tables approved by Glenn (feel
      targets) before generator code starts.
- [ ] WO-09: 20 seeds across 3 themes generate deterministically;
      editor round-trips a generated map losslessly; WAD export loads
      in MegaDooM mode.
- [ ] WO-10: validation harness catches seeded defects (unreachable key,
      soft-lock, negative economy, in-sight anchor) in test fixtures;
      green QA D15 report required per level PR.
- [ ] WO-11: first chapter slot through the full funnel to a Glenn
      keep/remix/reject verdict; reject reasons recorded as formula
      feedback.
- [ ] No generated level resembles an official layout at curation;
      provenance metadata complete on every shipped level.

## 9. Open Glenn calls

1. First original chapter theme: Sovereign genealogy vs. techbase/hell
   originals (carried from WO doc; §6.2 proposes Sovereign first).
2. Feel targets at WO-08: target length, brutality band (Doom II vs.
   Plutonia as the reference feel), secret density.
3. Editor platform priority: desktop-first (proposed) vs. in-APK
   touch editor later.
4. Curation cadence: per-level verdicts as PRs land (proposed) vs.
   chapter-batch review sessions.
5. Whether generated original branches may ever appear inside the
   personal UltraDooM campaign as bonus content, or stay Sovereign/
   public only (proposed: stay out unless Glenn commissions).
