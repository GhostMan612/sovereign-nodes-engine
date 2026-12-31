# D5 Round 6 — First-Stuck Trace (14 Dec 2026)

Glenn authorized 14 Dec 2026 14:39 CST: "Continue D5 round 6:
first-stuck trace." Clean-room documentation/black-box only; no
Doom/Boom/MBF/OPL source consulted. Freedoom 0.13.0 re-downloaded
workspace-only, SHA-256 verified against the M1 record
(freedoom1 `7323bcc1…`, freedoom2 `a8772e08…`); no WAD/demo data
committed. Baseline reproduced before edits: E1M6 FULL death tic
317 (round 4/5 table).

## First-stuck trace (PLAYER_ONLY, single-player demos)

Trace harness (workspace-only) dumped position/sector/use-presses/
stuck segments per demo. Findings before fixes:

- **E1M6**: never left 7 start sectors in 7117 tics; no special
  ever activated; first long stuck segment tic 1424 (sector 6).
  The west exit (sector 6 -> 12, same floor) was never found.
- **MAP03**: use #1 at tic 299 activated special 31 at a plausible
  in-sync position/angle; later uses missed. First stuck tic 130.
- **MAP22**: use #1 at tic 40 fired at angle exactly 0.0 facing
  the switch line (strong in-sync signal); use #2 at 667 also
  activated; use #3 at 1706 missed. First stuck tic 917.

Early movement is close; divergence accumulates through collision
handling. Four documented-behavior divergences found by inspection
against the trace:

1. **Blockmap sampling bug**: `linesNear` stepped 128 units from
   an arbitrary min corner, skipping blockmap cells — blocking/
   trigger/use lines near cell seams were missed entirely.
2. **No wall sliding**: blocked movement axis-zeroed momentum
   instead of projecting it onto the blocking linedef
   (documented wall sliding), sticking the player on diagonals.
3. **Use model wrong**: nearest special within 64 units in the
   front hemisphere activated doors through walls/from behind
   and missed off-axis switches. Documented behavior is a ray
   along facing: first special crossed absorbs the attempt
   (invisible trigger lines cutting use range), front side only,
   one-sided walls block, open two-sided lines pass.
4. **Thing collision ignored z**: solid things on ledges above/
   below blocked the player; documented collision is a 3D
   bounding-box test.

## Fixes landed

- `linesNear` iterates the actual blockmap cells covering the
  padded box.
- Wall slide: momentum projected onto nearest blocking linedef,
  retry; axis fallback retained for corners.
- `tryUse` rewritten as the documented facing ray (range 64,
  front-side only, first-special absorb).
- Player/thing collision requires vertical overlap.
- Behavior-identical speed: sector adjacency precomputed once
  (sound flood + neighbor-light queries were full linedef scans
  per sector per tic/shot; corpus wall time dropped ~10x).
- Walk tool logs use position/angle; E1M1 script gained a
  duplicate waypoint before the exit door (the old hemisphere
  use model had masked a script approach 25 units east of the
  door segment; the ray correctly misses from there).
- 3 new tests (slide, use front-side/facing, thing z-overlap).

## Player-only after fixes

| Demo | Sectors | Stuck segments >=3 | First stuck | Items |
|---|---|---|---|---|
| E1M6 | 7 -> 11 | 25 -> 10 | 1424 -> 2269 | 4 -> 12 |
| MAP03 | 26 -> 28 | 7 -> 5 | 130 (unchanged) | 20 -> 19 |
| MAP22 | 13 -> 14 | 4 -> 1 | 917 -> 1804 | 7 |

E1M6 now finds the west exit (reaches sector 13, x=-743).

## Sound-flood verification

Awake peaks unchanged in shape (E3M9 64@268, MAP22 44@309).
Map-data check: MAP10 and E3M9 contain **zero** sound-blocking
linedefs; MAP22 has 42 but its start area is openly connected
(19 sectors reachable from start sector under documented
propagation: openings pass, closed doors block, two sound-block
crossings stop). The flood matches documented propagation on
these maps — over-wake hypothesis weakened; no reference trace
exists, so this stays labeled inference, not proof.

## Honest corpus verdict: still NOT passing (0/8 complete)

| Demo | Death tic before -> after | Kills before -> after |
|---|---|---|
| E1M6 3/1P | 317 -> 317 | 9 -> 9 |
| E2M4 4/3P | 190 -> 190 | 5 -> 6 |
| E3M9 4/3P | 497 -> 443 | 8 -> 6 |
| E4M6 4/3P | 712 -> 761 | 9 -> 7 |
| MAP03 3/1P | 566 -> 566 | 6 -> 6 |
| MAP10 4/2P | 318 -> 334 | 3 -> 6 |
| MAP22 4/1P | 417 -> 601 | 6 -> 7 |
| MAP23 4/2P | survived -> survived (0 kills, desync) | 0 -> 0 |

Seven death tics total 3017 -> 3116. MAP22 survival +44%.
Strict D5 still gates v1.0.

## Verification

- Suite **173/173** (170 + 3 new D5r6 tests), manual kotlinc +
  JUnit Console. Gradle test remains laptop/CI leg.
- ⚠️ **E1M1 hash changed loudly**: `e50d3691…` tic 1376 ->
  **`34c36648…` tic 1423, HP 100, kills 5/17, levelComplete,
  replay match** (movement/use fixes + script waypoint).
- No WAD/demo/commercial data tracked; Freedoom workspace-only.

## Next impact order

1. Walk-trigger crossing model (center-segment vs documented
   bbox side-change/spechit shape).
2. Monster movement collision uses the same axis fallback —
   slide for monsters.
3. Blood/active-sound draw evidence, flying altitude,
   lost-soul amnesia, missile curve, spawn-draw form.

Rollback: revert this commit on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no merge,
no CI, main untouched).
