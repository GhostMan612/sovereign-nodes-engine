# Round 81 — Op16/Op17 measured, Op15 host prep, naming cascade (30 Dec 2026)

- Integration base `5fdc109` (draft PR #11). Docs only this
  round; no engine code changed. Merge + device retest are
  Glenn's calls. Aggregate geometry only; no WAD/built-map/
  music/frame binary in diff; no Freedoom, Route B clean-room.
- Lane Op16 (measured): NR3, NR4, NR9*, NR5, NR6, NR7, NR8
  (No Rest for the Living, shifted +2). Shape: **three pair
  lumps + secret singleton, never one** — [NR3-NR4] 8,059
  lines / 1,517 sectors / 13,540 sidedefs / 1,083 things
  (largest sector count in any lump yet; REJECT honesty is
  the named risk), NR9 singleton 4,112 / 970 / 6,787 / 598,
  [NR5-NR6] 5,766 / 1,385 / 9,074 / 1,966, [NR7-NR8] 3,446 /
  848 / 5,575 / 976. All-seven 21,383 / 4,720 / 34,976 /
  4,623 matches design census exactly. Secret chain lives
  here: NR4 secret pad spec124 x8 -> NR9 (singleton, virtual
  crossings + snapshot), NR9 normal exit spec11 x1 returns
  to NR5, NR4 normal pad spec52 x8 is the skip path to NR5;
  both pad sets duplicated x8 over three front sectors —
  host routing must carry all 16 lines or prove a subset
  unreachable, normal-vs-secret unambiguous. Hardest join
  NR3>NR4 -520 drop (22 rects @24). Between-pair joins are
  virtual elevator vista chambers; physical stitch inside
  pairs only. Tags clean (no 666/667/999, max <=35).
  Naming E7M2/OPSEAM20, E7M3/OPSEAM21,
  E7M4/OPSEAM22 — adopted cascade below (30 Dec 2026).
  Full table outside git:
  `~/workspace/hallway-op16-2026-12-30/REPORT.md`.
- Lane Op17 (measured): Plutonia MAP01-07 (PL01-PL07,
  shifted +2). Shape: **single lump, clean** — 7,302 lines /
  986 sectors / 6,469 sidedefs / 1,506 things, matches
  design census exactly; no secret in band (spec51/spec124
  zero; secret chain is MAP15>31>32, shifted Op19);
  denominator secret sectors 14. Six of seven starts have
  no exterior wall — entry cuts are the hallway work;
  hardest join PL01>PL02 +282 rise (12 rects). PL07
  tag666 gate (mancubus-death floor lowering) must survive
  in lump context and gate the live exit pad; PL04 tag999
  sectors 108/110/112 (+1000 blocks would break 999 unless
  preserved or bossRegions carries it). Authored spec107
  exactly 1 (PL04, preserved; connective adds zero).
  Naming E7M5/OPSEAM23 — adopted cascade below.
  Full table: `~/workspace/hallway-op17-2026-12-30/REPORT.md`.
- Lane Op15 host prep (spec, no code): two headline host
  findings at `5fdc109`. (1) **MAP30 boss gate not
  expressible today** — MAP30 has no exit line at all;
  lump validation requires an exact exits match, and
  `Simulator.checkBossTriggers` has no MAP30/Icon case
  (type88 brain death in MAP30 region -> levelComplete,
  advance (6,29)->(7,0) into NR1 bridge airlock). Needs an
  explicit boss-death marker on the Definition plus the
  simulator case, keyed independent of facts/tag_base so
  the gate cannot silently never-fire; not UMAPINFO
  bossaction (ID24-gated, wrong tool), not a builder-added
  exit pad. Singleton MAP30 must also complete on brain
  death. (2) **NR namespace collision** — `NR1/NR2`
  shorthand is not a marker; campaign naming returns
  `MAP01/MAP02`, which collides head-on with Op11 Doom II
  MAP01 (first-origin routing is chapter-blind);
  `hostMapKey` adds a third name `LEVEL1/LEVEL2`.
  Recommended: origins `NR1/NR2` + chapter-aware naming
  (`CampaignMaps.mapName("NRFTL", i)` returns `NR${i+1}`),
  widening the marker regex only if singleton NR fallback
  is wanted. Op16 inherits the decided namespace; Plutonia/
  TNT MAP01 collisions are the same shape, flagged not
  solved here. Spec: `~/workspace/op15-host-prep/SPEC.md`.
- Lane naming cascade (spec): **E8M10 breaks the ExMy
  shape** — `WadFile.EPISODE_MAP = Regex("E[1-9]M[1-9]")`
  does not match E8M10 (marker/music/sky tables assume
  single-digit), so the assumed Op15 NR lump E8M10/
  OPSEAM19 needed a real decision. **Adopted 30 Dec
  2026 (Glenn you-decide-best; Phoenix option A):
  E8M2-E8M9/OPSEAM11-18 confirmed as assumed; NR lump =
  E7M1/OPSEAM19** (not E8M10), following the recorded
  scheme
  E8M1-E8M9 then E7M1-E7M9 with zero engine widening;
  decouple lump-name and OPSEAM series forever (OPSEAM
  numbers never move once baked). Option B (literal
  E8M10) rejected: it would require widening every
  E[1-9]M[1-9]-shaped regex/table and make every future
  lump two-digit. Origin spelling NR1/NR2 vs MAP01/MAP02
  remains an independent call. Cascade onward: Op16
  E7M2/OPSEAM20 + E7M3/OPSEAM21 + E7M4/OPSEAM22, Op17
  E7M5/OPSEAM23; OPSEAM numbers unchanged throughout.
  Canonical table:
  `docs/phase01/swarm-r82-2026-12-30/NAMING-CASCADE-ADOPTED-2026-12-30.md`.
  Spec: `~/workspace/naming-cascade-2026-12-30/SPEC.md`.
- Eyes lane: **flag-stopped, no proof this round** — no
  frames produced or claimed. Resume needs Glenn's fresh
  go-ahead naming the stopped step.
- D5 FULL **10524**, corpus **0/8** — demo-sync not
  claimed. Census unchanged (VERIFIED R80 GREEN0/
  YELLOW-AIRLOCK120/RED108). Claude builds merged-map
  hallways (Thursday queue Op9-Op16 ahead); host
  integration later on Glenn yes.
- Owed: PR #11 merge (Glenn), device retest (Glenn),
  NR origin spelling (Glenn; naming cascade adopted
  option A 30 Dec 2026), eyes lane resume go-ahead
  (Glenn).
