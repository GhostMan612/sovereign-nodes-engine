# UltraDooM Seam Atlas — Lane 3

**Date:** 16 Dec 2026 · **Status:** assumed-score atlas, pending Glenn's official census.
**Scope:** personal private UltraDooM, baked-in, no BYO. Route B clean-room:
numbers/scores only, no official geometry copied or reproduced.
**Companion file:** `SEAM-ATLAS.csv` (195 boundary rows) ·
`generate_seam_atlas.py` (reproducible generator; rerun after census).

**Sources read:** `ultradoom-operations-hybrid-design-2026-12-16.md`,
`ultradoom-megamap-stitching-2026-12-16.md`,
`ultradoom-operations-timeline-deathdrop-2026-12-16.md`,
`master-levels-hidden-placement-2026-12-14.md` (LOCKED),
encyclopedia `06-level-design-seams-operations.md`, `01-timeline-and-maps.md`.

**Census check:** `~/workspace/ultradoom-wad-teardown/census/` existed but was
**empty** when checked (16 Dec 2026). No Freedoom exit/start-adjacent stats
were available to cite as verified proxy method proof, and none are claimed.
Every official-boundary score below is therefore **assumed** (theme/size-class
rationale from the encyclopedia) or **pending-inventory** — never measured.
When Glenn's census returns, the generator's class scores are replaced by
measured exit/start data and verdicts recomputed; nothing here should be
quoted as a measurement until then.

## 1. Arithmetic, honestly

- Campaign: **175 maps** in locked order
  E1→E2→E3→E4→SIGIL→SIGIL II→Doom II→No Rest→Plutonia→TNT→Legacy of Rust,
  secret maps slotted at their discovery point in a 100% play order
  (e.g. E1M3→E1M9→E1M4; D2-15→D2-31→D2-32→D2-16).
- Sequential boundaries between 175 maps = **174** (B001–B174).
  Of those, **11 are chapter boundaries** (flagged `boundary_kind=chapter`):
  the 10 chapter-to-chapter joins plus Legacy episode 1→2
  (LR-07→LR-08), which carries episode-finale/intermission accounting.
  The other 163 are `intra-episode` (including secret entrance/rejoin joins).
- Master branch entrances = **21** (M01–M21), hosts reconciled against the
  locked 14 Dec placement — **zero deviations found**; see §6.
- **Total CSV rows: 174 + 21 = 195.** Master *return* joins (branch exit →
  next campaign map) are not separate rows: they reuse the host's onward
  sequential boundary machinery in reverse (elevator back), per the locked
  placement rule "exiting a branch returns to the next campaign map."
  If Glenn wants returns scored as their own 21 rows, that is a Glenn call
  (§8), not a silent addition.

## 2. Method — scoring rubric (restated from hybrid design §3.3)

Each boundary is scored /100 for **physical-stitch feasibility** (merging the
two maps into one lump in the personal bake), unless a hard-fail gate (§3)
forces a virtual seam regardless of score.

| Sub-score | Max | What it judges |
|---|---:|---|
| Geometry / traversal | 25 | Exit/start opening width vs 32u player width, coincident vertices, no duplicate walls/micro-sectors, translation/90° rotation only (arbitrary rotation breaks texture phase, sidedef orientation, scrollers) |
| Vertical | 15 | Floor Δ = 0, ≤24u step, or clean lift/stair; ceiling ≥56u + door room; backtrack/monster crossing intentional. **ID24 does not fix floors** — no 3D floors, slopes, stacked sectors, or portals; Boom 242 fake floors are visual only, so a true room-over-room join cannot be rescued by the standard |
| Visual | 20 | Flat phase (translate by multiples of 64 or ID24 floor transforms), texture pegging, light/colormap transition, sky identity/horizon from both sides, seam masked by architecture |
| Mechanics | 15 | Disjoint tag ranges (+ reserved seam range; tag 0 dangerous; generalized Boom specials 12160–32767 and ID24 2048–4095 never renumbered), triggers cannot fire from the wrong region, secret/kill/item counts correct, sound wake across seam deliberate, record order preserved (teleport destination choice, stair building) |
| Audio | 10 | One default music per merged map; each region's track restarted by repeatable direction-aware ID24 music lines (2057–2068/2087–2098) at its threshold, backtrack/respawn safe |
| BSP / limits / perf | 15 | Post-rebuild headroom: segs after BSP splitting (usually the binding limit, not linedef count), BLOCKMAP growth with bounding-box area (compact packing matters), REJECT growth with sector², visplane/sight-line cost |

**How the assumed scores in this atlas were derived (not measured):**
boundaries were classed by theme continuity and map size/density class from
encyclopedia ch.01/06 (small same-sky techbase; corrupt techbase; Hell;
city starport; burning city; Plutonia jungle/devil-hive density; TNT Io
labs/industrial/Hell; etc.), given a class base score, then penalised for
intra-chapter theme shift, sky-act break (MAP11→12, MAP20→21 in each IWAD),
secret touch, and boss/arena finale exit. Uniform scores inside a class
(e.g. six E1 joins at 80) are an artefact of class-based estimation and are
labelled `assumed` in the CSV — the census exists precisely to differentiate
them. Where even a class estimate could not be justified — SIGIL II and
Legacy of Rust geometry/vertical/limits, and all 21 Master branches — those
sub-scores are `pending`, the total is `pending`, and evidence is
`pending-inventory`. Visual/mechanics/audio sub-scores for SIGIL II/Legacy
non-chapter joins are still given as assumed (theme rupture is judgeable
without geometry); Master rows are pending across the board because the
hard-fail rule (§3) already decides their verdict.

## 3. Hard-fail gates — any one forces a virtual seam

1. **Coordinate budget:** merged bounds must stay ≈ ±20000 (signed 16-bit
   format; practical safe band narrower — fixed-point precision at extremes).
   Translation safest; 90° rotation preserves grid; arbitrary
   rotation/reflection is a fail.
2. **Seg/index ceilings:** linedefs/sidedefs/sectors/segs toward the 65535
   unsigned ceiling (vanilla signed fields cap at 32767–32768; sentinels
   lower it). Segs after BSP splitting bind first. A merged lump that only
   fits limit-removed is no longer vanilla-shaped — D5/demo evidence stops
   applying to it.
3. **Tag collisions:** cross-map tag activation, ambiguous starts/exits,
   boss-death or MAP07-class specials firing from the wrong region,
   secret exits firing early, unclosed sectors, XY overlap needing
   independent volumes (true 3D floor/portal required — ID24 does not
   provide one).
4. **Sky/music transfer failure:** one UMAPINFO sky default per merged map;
   per-region skies only via MBF 271/272 transfer or SKYDEFS flat mapping,
   incompatible skies separated by non-sky geometry, never an open shared
   boundary. Same for music: no direction-aware restart point = fail.
   Resource-name collisions (8-char textures/flats/patches/animations/
   switches/colormaps/skies/music; some sidedef "textures" are really
   music/colormap/sky names — classify by special before renaming) that
   cannot be resolved = fail.
5. **BSP/BLOCKMAP/REJECT rebuild:** derived lumps are rebuilt, never
   concatenated. Node-build HOM/slime-trail/collision errors at the seam,
   BLOCKMAP area blow-up from non-compact packing, or a lazy all-visible
   REJECT that wakes monsters through walls = fail.
6. **Exit/start height mismatch:** floor Δ that is neither 0, ≤24u step, nor
   a clean lift/stair; ceiling <56u + door room; one-way drop with no
   backtrack/monster-crossing intent.
7. **Theme rupture / hidden transition:** chapter/world break
   (Phobos→Deimos, Earth→Hell, Earth→Io, episode turns), secret
   entrance/rejoin, and Master branch entrances must stay hidden, optional,
   and returnable — physical geometry cannot hide. Soft-lock risk of any
   kind = fail.

In this atlas, 61 of 195 rows carry `hard_fail=y…` with the reason in the
CSV: 11 chapter breaks, 27 secret entrance/rejoin joins, 2 boss/arena finale
exits not already counted under chapter/secret, and 21 Master branches
(overlaps counted once per row, chapter > secret > boss priority). The remaining hard-fail gates (coordinate,
seg, tag, height, rebuild) **cannot be evaluated at all** until the census
supplies extents/counts/heights — `hard_fail=n` in this atlas means "no
*known* hard fail from theme/structure," not "gates verified passed."
That distinction is the single most important caveat in this document.

## 4. Seam type taxonomy (virtual seams)

The virtual seam is generated original geometry — a chamber the exit switch
opens into; the next mission streams during the ride; the far door opens on
its start room. Checkpoint/save/director/toll speak mission boundaries
already. Honest costs: no see-through preview before crossing (portal
preview = stretch goal), backtrack = snapshot reload.

| Seam type | Feel | Use where | Rows |
|---|---|---|---:|
| `blast-door` | Exit switch → door grinds open → short corridor → next start | Techbase/city joins; also the physical-stitch door form | 42 |
| `elevator` | Cage/lift ride, flicker, floor counter | Vertical theme changes, secret rejoins, NRFTL, Master returns | 18 |
| `airlock` | Cycle, hiss, pressure lights | Io/TNT, Legacy forge-Hell, operation boundaries | 24 |
| `hell-gate` | Portal surface, whisper audio, melt-lite | Entering/deepening Hell stretches | 64 |
| `drop-shaft` | Floor opens, fall into next start | Secret entrances, one-way descents | 15 |
| `tram` | Moving room, sky scrolling past windows | Long theme jumps (city→Hell, Earth→Io) — **0 rows assigned**: every such jump in this atlas is a chapter boundary and takes `intermission` instead; tram remains available if Glenn wants a chapter join walked rather than tallied (Glenn call, §8) | 0 |
| `intermission` | Full stats + story text + toll accounting | Chapter boundaries only — the one seam allowed to feel like a chapter break | 11 |

Master entrance types are a separate sub-taxonomy (§6):
`secret-exit` (7), `built-on-wing` (9), `dual-door` (4),
`nested-secret-in-master` (1).

## 5. Decision rule — physical vs virtual, threshold proposal

Applied in order, per boundary:

1. **Hard-fail gate (§3) triggered → virtual**, seam type matched to the
   fiction. Score is irrelevant; Master/secret/chapter rows are decided here.
2. **Total pending → verdict `pending`** (16 rows: SIGIL II and Legacy
   intra-episode joins with no known hard fail). These are not assumed
   physical or virtual; they wait for census geometry.
3. **Total ≥ threshold → physical candidate**; below → virtual.
   **Proposed threshold: 70/100** (the hybrid design's starting point),
   to be tuned on the Freedoom physical-stitch prototype (OP-04) and the
   first census-scored joins. Physical candidates are *candidates*: each
   still must pass every §3 gate on measured data before it is stitched,
   and each exists only inside Glenn's personal bake, never in git/public.
4. **Operation boundary → intermission airlock (virtual)** even if a stitch
   scored feasible, because the boundary carries toll/tallies/story/lives
   accounting. (Operation splits are still being settled between the v1
   30-Operation table and v2 splits; this atlas flags chapter boundaries,
   which are operation boundaries under either table. Intra-chapter
   operation boundaries would convert their row's seam to `intermission`
   without changing the physical/virtual verdict logic — Glenn may exempt
   same-world boundaries once feel is proven on device.)

**Threshold sensitivity (assumed scores, no-hard-fail rows only):**

| Threshold | Physical candidates |
|---:|---:|
| 60 | 84 |
| 65 | 52 |
| **70 (proposed)** | **25** |
| 75 | 25 |
| 80 | 6 |

The 70–75 plateau is an artefact of class-based scoring (physical classes
sit at 75/76/80, the next class at 69) — measured census scores will spread
this out and the sensitivity curve must be redrawn then. What the table does
show honestly: the physical set is *threshold-fragile below 70* — dropping
to 65 more than doubles it by admitting corrupt-techbase/city/Hell classes
whose geometry is unverified. Recommendation: hold 70 until census +
prototype evidence exists; do not lower it to hit a physical-count target.

## 6. Master branch entrances — locked placement reconciled

All 21 hosts match `master-levels-hidden-placement-2026-12-14.md` exactly —
**no deviations, nothing silently overwritten.** Entrance seam types follow
the v2 peppering assignment (S/A/D/N) mapped onto the task taxonomy:

- **`secret-exit`** — secret-in-secret: exit inside an existing secret area
  (overlay data, id lumps unedited) plus a second layer (shootable sigil,
  fake wall, pickup-armed switch). Attack, The Fistula, Paradox,
  Minos' Judgement, Vesperas, Mephisto's Maosoleum, Trapped on Titan.
- **`built-on-wing`** — 2–4 new authored rooms grafted via the secret area,
  campaign-layer geometry only; teaches the branch gimmick, re-arms to
  expected loadout, carries the sigil language. The Combine, Subterra,
  Subspace, Canyon, Virgil's Lead, Nessus, Bloodsea Keep,
  Express Elevator to Hell, Titan Manor.
- **`dual-door`** — way-onward door always open; Master door starts a trial
  (crusher run/holdout/switch-under-fire); fail returns to the doors,
  poorer, never dead-ended. The Catwalk, The Garrison, Geryon, Black Tower.
  Black Tower (PL-29 host, late Plutonia) is also the natural
  **operation-finale variant** candidate: dual-door where the trial is
  finale-grade. Whether dual-door survives as a type at all is a Glenn
  call (§8) — it comes from the v2 brainstorm, not the locked placement.
- **`nested-secret-in-master`** — Bad Dream inside Express Elevator to
  Hell, exactly as shipped (TEETH). The v2 proposal to generalise nested
  *alternate* entrances (Paradox↔Subspace, Mephisto↔Bloodsea,
  Trapped on Titan↔Titan Manor) is recorded in the CSV notes as proposed
  alternates only; primary hosts are unmoved. Glenn call (§8).

Discovery order note preserved from the locked doc: Mephisto's Maosoleum is
hosted from D2-28 so it is found before D2-30 Icon of Sin, even though the
locked table lists Bloodsea Keep (D2-29) first; CSV rows M15/M16 follow
discovery order. Legacy of Rust hosts no Master branches — Rust stays clean.
Branch death rule (branch restart vs host Operation restart) is already
queued as a Glenn call in the v2 doc and is not re-decided here.

## 7. Summary counts

| Verdict | Rows | Share |
|---|---:|---:|
| physical (candidate, ≥70, no known hard fail) | 25 | 13% |
| virtual | 154 | 79% |
| pending (census geometry needed) | 16 | 8% |
| **Total** | **195** | |

- By kind: intra-episode 163, chapter 11, master-branch 21.
- By evidence: assumed 148, pending-inventory 47, **verified 0** — no row
  in this atlas is measured. Verified facts are structural only: map
  order/counts, secret hosts/rejoins, locked Master hosts, ID24 limits.
- Physical candidates are exactly the small same-sky techbase classes:
  E1 joins (6, score 80), Doom II city-starport joins (9, score 75),
  TNT Io-labs joins (10, score 76). Every Hell, Plutonia, burning-city,
  and Io-Hell join scores below threshold on assumed density/theme grounds
  and goes virtual — consistent with the v2 stitch codes (P only where
  fiction is continuous techbase/starport/TNT-plant).
- **Chapter boundaries recommended virtual: all 11** (B009 E1→E2,
  B018 E2→E3, B027 E3→E4, B036 E4→SIGIL, B045 SIGIL→SIGIL II,
  B054 SIGIL II→Doom II, B086 Doom II→NRFTL, B095 NRFTL→Plutonia,
  B127 Plutonia→TNT, B159 TNT→Legacy, B167 Legacy ep1→ep2), each as
  `intermission`. None is a plausible physical stitch: every one crosses
  sky, music, theme, and roster era simultaneously.
- Sky-act breaks inside IWADs (D2/PL/TN MAP11→12 and MAP20→21) all score
  virtual on visual penalty; MBF sky transfer could rescue the sky itself,
  but assumed geometry/density still keeps them under threshold. Census
  could flip individual ones — they are the most likely verdict changes.

## 8. Glenn calls queued

1. **Threshold:** hold 70 until census + OP-04 prototype, or set another
   value now? (Sensitivity table §5; below 70 the physical set more than
   doubles on unverified geometry.)
2. **Dual-door:** keep as a Master entrance type (4 branches), fold into
   secret-exit/built-on-wing, or keep only as the Black Tower
   operation-finale variant?
3. **Nested alternates:** generalise Bad Dream-style alternate entrances
   (3 proposed pairs) or keep nesting unique to Bad Dream?
4. **Master returns as rows:** score the 21 branch-return joins as their
   own atlas rows (195→216) or keep them as reverse machinery?
5. **Tram vs intermission** at chapter joins: any chapter boundary walked
   as a tram ride (e.g. Plutonia→TNT, Earth→Io) instead of tallied?
6. **Operation-boundary exemption:** may a same-world operation boundary
   stay a plain blast door/airlock instead of intermission airlock once
   device feel is proven?
7. **SIGIL II / Legacy pending rows:** accept pending until census, or
   want class-assumed scores filled in now with the same caveats as the
   rest? (Filled-in would likely land virtual: Hell/forge density classes
   score 52–64 elsewhere.)

## 9. Verification

- CSV data rows: 195 (174 sequential + 21 Master), header excluded.
- No `.wad`/`.mus`/`.mp3`/`.ogg`/`.pdf` in deliverables; scores and names
  only, no geometry.
- Byte counts recorded in the lane report after final write.
