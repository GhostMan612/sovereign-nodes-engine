# Seam atlas — verified update, E1–E4 boundaries B001–B035

16 Dec 2026. Measured replacement for the assumed scores in
`../../seams/SEAM-ATLAS.csv` for the 35 boundaries inside DOOM.WAD
(B036 E4M8→SIGIL stays pending SIGIL.WAD). Aggregate numbers only;
regenerate via `geometry_measure.py` + `make_docs.py`.
Data: `seam-measured-e1e4.csv`.

## Headline: feasibility is not the binding constraint

**24 of 35 boundaries measure physical-feasible (≥70/100); only 6 are
recommended physical.** The assumed atlas had 6 physical / 29 virtual for
this range. Every E2/E3/E4 intra-episode join flips from assumed-virtual
(59–69) to measured-feasible (73–89): combined linedefs never exceed
2,858 (8.7% of the 32,767 signed ceiling), combined segs never exceed
4,327 (6.6% of 65,535), tag overlap is 0–29 tags, and Z-translation
absorbs every floor delta. The atlas's density penalty was simply too
harsh for Doom I scale.

Recommendation nevertheless holds the atlas line — **physical only for
the 6 E1 non-secret joins; E2–E4 virtual-by-design** — because the score
does not measure what actually argues against stitching Hell episodes:
sky identity change (E3 sky-sector share swings 0–49% map to map),
texture/theme rupture, music restart, monster sound-wake across a merged
BSP, director/save mission-boundary semantics, and streaming. Those are
design costs, not budget failures. Expanding the physical set into
E2 (most defensible: enclosed, sky 0–3.7%, blast-door fiction intact)
is a Glenn call, queued in the handoff.

Hard-fail gates held exactly as designed: 8 secret entrance/rejoin joins
and 3 chapter breaks are virtual regardless of score — including
B015 E2M9→E2M6, the highest score in the set (97), and B024 E3M6→E3M9
(92). Score never outranks hidden/optional/returnable.

## Rubric (measured inputs, same /100 shape as atlas)

Geometry /25: exit-line width (64u native; −4 if <64), combined linedefs
(−1 >2,000, −3 >2,600). Vertical /15: |exit-floor − start-floor| bands
(0 / ≤24 / ≤64 / ≤128 / >128), start clearance <72u −3; boss-exit maps
(no exit line) score 8. Visual /20: exit/start light delta bands,
sky-share delta bands, chapter −6. Mechanics /15: tag-overlap bands
(>40/25/10/0), multiple normal exits −2. Audio /10: 7 (music changes
every map; E4 reuses E1 set), chapter 5. Limits /15: worst of
segs/65535, sidedefs/65535, linedefs/32767 (>25% −8, >10% −4, >5% −1 —
no E1–E4 pair triggers worse than −1).

Unmeasured, explicitly: texture/flat identity and pegging, sky identity,
sound propagation, visplane count after rebuild, BSP node-build quality
at the graft, demo-sync impact. A physical verdict here means "budgets
and heights permit; prototype must still prove the graft."

## Boundary table

| ID | From→To | Kind | Δfloor | Tag overlap | Combined lines/sides/segs | Assumed | Measured | Feasibility | Verdict | Seam |
|---|---|---|---:|---:|---|---:|---:|---|---|---|
| B001 | E1M1→E1M2 | intra-episode | 24.0 | 3 | 1519/1989/2210 | 80 physical | 94 | physical-feasible | **physical** | blast-door |
| B002 | E1M2→E1M3 | intra-episode | 336.0 | 10 | 2059/2649/2908 | 80 physical | 79 | physical-feasible | **physical** | blast-door |
| B003 | E1M3→E1M9 | secret | -168.0 | 11 | 1679/2228/2423 | 70 virtual | 74 | virtual | **virtual** | drop-shaft |
| B004 | E1M9→E1M4 | secret | 40.0 | 9 | 1483/1956/2150 | 53 virtual | 79 | virtual | **virtual** | elevator |
| B005 | E1M4→E1M5 | intra-episode | -200.0 | 8 | 1655/2107/2313 | 80 physical | 83 | physical-feasible | **physical** | blast-door |
| B006 | E1M5→E1M6 | intra-episode | -16.0 | 9 | 2177/2780/3003 | 80 physical | 88 | physical-feasible | **physical** | blast-door |
| B007 | E1M6→E1M7 | intra-episode | 24.0 | 13 | 2310/2950/3233 | 80 physical | 91 | physical-feasible | **physical** | blast-door |
| B008 | E1M7→E1M8 | intra-episode | -192.0 | 8 | 1291/1734/1957 | 80 physical | 74 | physical-feasible | **physical** | blast-door |
| B009 | E1M8→E2M1 | chapter | — | 8 | 748/1061/1183 | 67 virtual | 76 | virtual | **virtual** | intermission |
| B010 | E2M1→E2M2 | intra-episode | 128.0 | 18 | 2025/2626/2865 | 69 virtual | 81 | physical-feasible | **virtual** | blast-door |
| B011 | E2M2→E2M3 | intra-episode | -72.0 | 1 | 2563/3221/3477 | 69 virtual | 82 | physical-feasible | **virtual** | blast-door |
| B012 | E2M3→E2M4 | intra-episode | 64.0 | 1 | 2070/2584/2798 | 69 virtual | 81 | physical-feasible | **virtual** | blast-door |
| B013 | E2M4→E2M5 | intra-episode | 32.0 | 28 | 2470/3149/3436 | 69 virtual | 80 | physical-feasible | **virtual** | blast-door |
| B014 | E2M5→E2M9 | secret | -64.0 | 1 | 1519/1908/2056 | 59 virtual | 91 | virtual | **virtual** | drop-shaft |
| B015 | E2M9→E2M6 | secret | 0.0 | 0 | 1260/1522/1618 | 53 virtual | 97 | virtual | **virtual** | elevator |
| B016 | E2M6→E2M7 | intra-episode | 0.0 | 12 | 2858/3576/3847 | 69 virtual | 83 | physical-feasible | **virtual** | blast-door |
| B017 | E2M7→E2M8 | intra-episode | -48.0 | 8 | 1982/2530/2748 | 69 virtual | 84 | physical-feasible | **virtual** | blast-door |
| B018 | E2M8→E3M1 | chapter | — | 8 | 426/552/608 | 56 virtual | 76 | virtual | **virtual** | intermission |
| B019 | E3M1→E3M2 | intra-episode | 160.0 | 10 | 702/899/1032 | 63 virtual | 78 | physical-feasible | **virtual** | hell-gate |
| B020 | E3M2→E3M3 | intra-episode | -184.0 | 8 | 1596/2019/2212 | 63 virtual | 78 | physical-feasible | **virtual** | hell-gate |
| B021 | E3M3→E3M4 | intra-episode | -16.0 | 8 | 2201/2763/2976 | 63 virtual | 87 | physical-feasible | **virtual** | hell-gate |
| B022 | E3M4→E3M5 | intra-episode | -24.0 | 18 | 2515/3215/3435 | 63 virtual | 89 | physical-feasible | **virtual** | hell-gate |
| B023 | E3M5→E3M6 | intra-episode | -128.0 | 19 | 2103/2795/3045 | 63 virtual | 80 | physical-feasible | **virtual** | hell-gate |
| B024 | E3M6→E3M9 | secret | 0.0 | 16 | 1161/1538/1757 | 53 virtual | 92 | virtual | **virtual** | drop-shaft |
| B025 | E3M9→E3M7 | secret | -72.0 | 16 | 1456/1836/1978 | 53 virtual | 80 | virtual | **virtual** | elevator |
| B026 | E3M7→E3M8 | intra-episode | 64.0 | 2 | 1104/1420/1533 | 63 virtual | 88 | physical-feasible | **virtual** | hell-gate |
| B027 | E3M8→E4M1 | chapter | — | 2 | 593/815/899 | 50 virtual | 81 | virtual | **virtual** | intermission |
| B028 | E4M1→E4M2 | intra-episode | -32.0 | 13 | 1156/1656/1775 | 59 virtual | 87 | physical-feasible | **virtual** | hell-gate |
| B029 | E4M2→E4M9 | secret | -56.0 | 14 | 2329/3431/3751 | 49 virtual | 85 | virtual | **virtual** | drop-shaft |
| B030 | E4M9→E4M3 | secret | -240.0 | 16 | 2466/3633/4030 | 53 virtual | 81 | virtual | **virtual** | elevator |
| B031 | E4M3→E4M4 | intra-episode | -56.0 | 15 | 1470/2141/2328 | 59 virtual | 85 | physical-feasible | **virtual** | hell-gate |
| B032 | E4M4→E4M5 | intra-episode | -296.0 | 12 | 1716/2630/2871 | 59 virtual | 80 | physical-feasible | **virtual** | hell-gate |
| B033 | E4M5→E4M6 | intra-episode | 184.0 | 12 | 2423/3668/4074 | 59 virtual | 73 | physical-feasible | **virtual** | hell-gate |
| B034 | E4M6→E4M7 | intra-episode | 184.0 | 20 | 2726/3944/4327 | 59 virtual | 79 | physical-feasible | **virtual** | hell-gate |
| B035 | E4M7→E4M8 | intra-episode | -56.0 | 29 | 2651/3889/4198 | 59 virtual | 75 | physical-feasible | **virtual** | hell-gate |

## What changed vs assumed, and what did not

- Verdicts unchanged for all 35 under the recommended policy (6 physical,
  29 virtual) — but the reason changed for 18 of them: E2–E4 joins are
  now *chosen* virtual, not *forced* virtual. That distinction matters
  for the prototype: if virtual chambers feel bad on device, E2 joins
  are the measured-safe fallback, in score order B017 (84), B016 (83),
  B011 (82), B010/B012 (81), B013 (80).
- Weakest measured joins: B033 E4M5→E4M6 (73; Δfloor +184, light Δ111,
  sky 1.8→23.7%) and B008 E1M7→E1M8 (74; light Δ255 — exit sector dark,
  start bright — sky 3.5→39.2%). B008 stays physical per E1 policy but
  is the E1 graft most likely to look wrong; prototype it second, after
  B001 (94, cleanest: Δfloor 24, tag overlap 3, light Δ0).
- Secret-map size prior corrected again: E2M9 is tiny (19 sectors,
  166 linedefs — the atlas's closet prior was right for E2), E1M9/E4M9
  are full-size (147/248 sectors), E3M9 mid (71). No uniform secret
  prior survives; measure per WAD.
- Chapter breaks B009/B018/B027 score 76–81 on budgets alone. They stay
  intermission: world break, boss-death exit with no exit line to graft
  onto, sky/music/roster era change. Budget feasibility is irrelevant
  where there is no door.

