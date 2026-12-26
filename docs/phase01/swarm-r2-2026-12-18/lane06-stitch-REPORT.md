# Lane 06 — Stitch E1M4+E1M5 automap/secret masking (UltraDooM Round 2)

**Base:** PR #11 `31b1fb9`, suite 263/263, anchor `5eefbb22` (all as given;
repo verified clean at `31b1fb9` before and after, read-only throughout).
**Lane dir:** `~/workspace/swarm-r2/lane06-stitch/` · No Drive, no git writes,
no BYO. WAD data only from `~/workspace/wad-vault-local/DOOM.WAD`, aggregate
counts/extents only — no payload, coordinates, or geometry dumps anywhere in
this lane. No execution-risk flag tripped.

## Deliverables

| File | What |
|---|---|
| `lane06-stitch-e1m4e1m5.patch` | 2 new files, applies clean to pristine tree, byte-identical after apply (verified) |
| `src/StitchMask.kt` | Patch source: `engine-core/.../game/StitchMask.kt` (509 lines) |
| `test/StitchMaskTest.kt` | Patch source: `engine-core/.../game/StitchMaskTest.kt`, 25 JUnit tests, synthetic geometry only |
| `tools/census_e1m4_e1m5.py` + `census-e1m4-e1m5.json` | Aggregate-only census of E1M4/E1M5 from the private vault |
| `run-tests.py` + `test-run.log` | Isolated compile/test vs verbatim `MapData.kt`+`Wad.kt` from base (sha256 in log) |

## What was implemented

Round-1 lane-02 masking prototype (rules R1–R9) ported to engine-ready
Kotlin and extended for the first new cluster, **E1M4+E1M5**:

- `MaskState` — per-origin UNENTERED/ACTIVE/VISITED, computer-map origins
  (scoped set), secrets entered/credited, seams approached, seen/vista-seen
  line sets, IDDT dev level; monotone `merge` for snapshot restore.
- `StitchMask.visible` — R1–R9 precedence: unentered origin hides everything
  (beats ML_MAPPED, foreign computer map, vista); seam connector gated on
  approach; ML_DONTDRAW; secret interior hidden incl. vs computer map;
  secret boundary disguised as plain wall; seen lines normal except
  ML_SECRET keeps disguise; computer map grey-reveals pickup origin only;
  ML_MAPPED entered-only; vista-only sighting is not knowledge.
  **Extension over Round 1:** secret tags are sets — a line bounding two
  secret sectors stays disguised until both are entered.
- `StitchMask.tagOrigin(map, origin, indexOffset, secretSectors)` — bake-time
  tagging derived from sector specials (default vanilla special 9; caller
  passes Boom-generalized set to match `Simulator.totalSecrets`), never from
  ML_SECRET. One-sided secret-sector lines tag as interior per spec.
- `automapBounds` from revealed lines only (no extent leak), `thingVisible`
  IDDT-2 origin/secret masking.
- `E1M4E1M5Cluster` — census constants, seam table, and **double-rejoin
  entry**: skip E1M3→E1M4 (vista, sky-landmark) and secret-return E1M9→E1M4
  (no vista) are both virtual, both reset keys, both arm the entry
  checkpoint idempotently; repeat entry preserves reveal state and never
  clobbers the checkpoint but still resets keys. Internal seam E1M4→E1M5
  physical; E1M5→E1M6 chapter virtual-out.
- `ClusterPlan.validate` — bake gates: budget, int16 shelf span, secret/boss
  map grafted, hard-break graft, vista on secret seam/target, sound-block +
  honest REJECT on grafts, key reset, checkpoint, no spawn in seam, tag-block
  ceiling, IDDT in release.

Not wired into `Automap.draw` — integrator leg (below). Current engine
automap (`Hud.kt:492`) reveals by explored sector + whole-lump
`powerupTics["automap"]`, hides ML_SECRET lines outright, and ignores
ML_DONTDRAW/ML_MAPPED: correct-ish for single maps, leaks by design in a
stitched lump, which is what this patch replaces at wiring time.

## Census findings (verified, aggregate only)

| | E1M4 | E1M5 | Cluster |
|---|---:|---:|---:|
| Linedefs / sectors | 830 / 139 | 825 / 143 | **1,655 / 282** |
| Secret sectors (special 9) | 3 | 9 | **12** (credit denominator) |
| Secret-boundary / secret-interior lines | 6 / 15 | 19 / 26 | 25 / **41** |
| ML_SECRET lines | 33 | 27 | 60 — only 10 on a secret boundary, **50 bound no secret sector**, 0 on interior |
| ML_DONTDRAW / ML_MAPPED | 0 / 0 | 17 / 0 | 17 / 0 |
| Computer area map things | 0 | **1** | 1 (E1M5 only) |
| Extent (w×h) | 3720×2784 | 3968×3232 | shelf span **8200×3232** with 512 void |
| Keys | blue+yellow | blue+yellow | key reset on internal seam is load-bearing |
| Exit specials (11 / secret 51) | 1 / 0 | 1 / 0 | E1M4 exit → seam trigger; E1M5 exit → chapter seam |

Consequences baked into the code/tests:

1. **Tags must come from sector specials.** Flag-based tagging would miss
   15/25 boundary lines and all 41 interior lines, and falsely tag 50
   disguised-door lines. (Round-1 gap G3 partially closed: two-secret
   boundaries = 0 in this cluster; set-valued tags keep other clusters safe.)
2. **R4 is load-bearing here, not vacuous** — 41 interior lines. First census
   pass misclassified one-sided secret walls as boundary (interior 0); the
   tagging test caught the inconsistency against the Round-1 spec definition,
   both were fixed and recounted. Recorded because the wrong number was
   briefly in code comments.
3. **R7 scoping is felt in one direction**: the only computer map is in E1M5,
   so the test that matters is "reveals E1M5, not the unseen E1M4 remainder"
   (Round-1 gap G6 closed for this cluster).
4. **Extent gate now real** (Round-1 gap G1 closed for this cluster):
   8200×3232 ≪ 65536 int16 span; shelf-pack is unconstrained here.
5. ML_MAPPED = 0, so R8 is synthetic-only for this cluster; R1 still matters
   via explored-sector/computer-map reveal paths.

## Test evidence (isolated)

`python3 run-tests.py` — compiles `StitchMask.kt` + `StitchMaskTest.kt`
against verbatim base `MapData.kt`/`Wad.kt` copies (sha256 logged), runs
JUnit console. Repo untouched; full suite 263 and anchor not re-run (lane is
additive new files, nothing wired).

Result: **COMPILE_OK, 25 tests found, 25 successful, 0 failed** (exit 0;
first run was 24/25 — the one-sided-interior tagging inconsistency in
finding 2 above — fixed in code + census, rerun green).

Coverage: R1 at spawn (zero E1M5 lines under any flag/sighting), computer-map
non-spill both directions + pickup scoping refusal, secret boundary
disguise→normalise, interior vs computer map, two-secret boundary,
ML_SECRET-no-sector permanent disguise, 12-secret credit-once across merge,
seam connector gating, vista non-mapping incl. after entry, ML_DONTDRAW vs
seen+computer, ML_MAPPED entered-only, bounds extent-leak, double-rejoin
identical start state + idempotent repeat entry + illegal entry seams,
monotone merge both directions, IDDT/things, tagging derivation (boundary /
same-secret interior / two-secret / one-sided interior / flag-only), plan
validator pass + negatives (secret graft, vista on secret-return, missing
key reset, missing sound-block, over-budget, over-span, IDDT release).

## Verified / assumed / untested

**Verified**
- Census counts/extents above, from vault DOOM.WAD via lane tool (aggregate
  only); linedef/sector totals match Round-1 planner census (830/825, 139/143).
- Patch applies to pristine tree, byte-identical; repo clean at `31b1fb9`.
- Isolated tests: 25/25 green per test-run.log.
- Current `Automap.draw` behaviour as described (read at base).

**Assumed**
- Seam verdicts/scores from Round-1 plan (E1M4→E1M5 physical, score 89;
  entry seams virtual; E1M5→E1M6 chapter) — atlas data not re-measured.
- 10,000-linedef cluster cap and 512 void (Round-1 assumptions, still
  pending BLOCKMAP/REJECT measurement on a real graft).
- R4 divergence (secret interior hidden from computer map) and IDDT taint —
  Round-1 Glenn calls D1/D5, still open; code implements the recommended side.
- Secret sector = special 9 for census; Boom-generalized secrets would add
  tags via the `secretSectors` parameter, untested against a Boom map.

**Untested**
- Wiring into `Automap.draw` / `Simulator` (explored-sector → seen-lines
  feed, computer-map pickup hook, secret-entry hook, seam approach/threshold
  events, save SNSV bump for MaskState) — integrator leg, sketched below.
- Real stitched E1M4+E1M5 lump: no bake exists yet; masking proven on
  synthetic tagged lines + census constants only. Device automap readability.
- Classic-mode equivalence: masking is campaign-layer only by design, but
  note ML_DONTDRAW handling differs from today's `Automap` (17 E1M5 lines
  would stop drawing) — gate that deliberately at wiring, don't inherit it
  silently into Classic.
- Co-op reveal, death-restart automap memory (Round-1 D3/D4, still open).

## Integrator wiring sketch

1. Bake/load: `tagOrigin` per former map with merged-lump index offsets +
   seam-corridor lines tagged `seam=true`; store alongside lump.
2. `Automap.draw`: replace explored/revealAll test with
   `StitchMask.visible(tagged[i], maskState)`; style → colour
   (GREY/SECRET_DISGUISED as wall colour, CONNECTOR as two-sided).
   Bounds/zoom-fit from `automapBounds`, never lump bounds.
3. Sim hooks (cosmetic, excluded from state hash like `exploredSectors`):
   sector entry → `markSeen(WALK)` for its lines + `enterSecret` on secret
   sector; sightline marking → `Sighting.SIGHT`, vista aperture → `VISTA`;
   computer-map pickup → `pickupComputerMap()` instead of whole-lump
   `powerupTics["automap"]` reveal in campaign mode; seam threshold →
   `approachSeam` / `enterOrigin` / `enterCluster`.
4. Save: persist MaskState (SNSV bump); restore via `merge` for backtrack
   snapshots. Acceptance: spawn draws zero E1M5 lines; E1M5 computer map
   reveals no E1M4; vista maps nothing far-side; secret credit 12 max;
   anchor `5eefbb22` and playsim hashes unchanged.
