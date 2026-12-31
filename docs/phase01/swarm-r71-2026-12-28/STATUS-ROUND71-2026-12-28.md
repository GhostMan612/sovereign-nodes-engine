# Round 71 — real-pack census refresh + skill-flag census
# (28 Dec 2026, Glenn approved queue swarm)

- Base `9dda87a` (R70 head, draft PR #11). Docs only;
  no engine/Kotlin/schema change. Producer and census
  input stay outside git (aggregate counts only, no
  WAD/built-map payload).
- **Real-pack census re-measured** (producer rebuilt
  from the R34 producer + R36 sector-special-11 fact +
  R38 pool/unit headroom facts + R49 skip-seam
  inclusion, roster/seams from current `auto_stitch`,
  so R61 E3M6->E3M9, R63 E4M2->E4M9, R64
  E5M6->E5M9 and E6M3->E6M9 legs, their skip seams
  and the moved Operation boundaries are measured,
  not stale): 175 maps, 120 census seams (111
  mainline + 9 skip, non-boundary), producer run
  twice byte-identical, compile + check PASS.
  **GREEN 0 / YELLOW 0 / YELLOW-AIRLOCK 116 /
  RED 112**, clusters **80**, denials **791**.
  Stale R38 figure was GREEN 0 / YELLOW-AIRLOCK 111 /
  RED 117, clusters 85, denials 767.
- Delta reconciles exactly: 9 skip seams bucket
  YELLOW-AIRLOCK under R49 (were 5 structural RED at
  R38; E3/E4/E5/E6 skips are new), offset by 4
  mainline seams that became Operation boundaries
  under the R61-R64 partitions (E3M2>E3M3,
  E4M6>E4M7, E5M5>E5M6, E6M4>E6M5) moving
  YELLOW-AIRLOCK -> RED/O-BOUNDARY: net +5
  YELLOW-AIRLOCK, -5 RED, clusters 85 -> 80.
  RED decomposition: 108 structural + 4 mainline;
  the final-4 (DOOM2 MAP22>MAP23, TNT MAP04>MAP05,
  MAP20>MAP21, MAP26>MAP27) are unchanged RED/host,
  pool-min and unit-max sub-56 on exactly those 4,
  sector-trigger seams 2 (7 sectors) as at R38.
  GREEN stays 0 measured; airlock is NOT GRAFTED.
- E3-E6 seam entries now measured: secret legs
  E3M6>E3M9, E4M2>E4M9, E5M6>E5M9, E6M3>E6M9 and
  returns E3M9>E3M7, E4M9>E4M3, E5M9>E5M7,
  E6M9>E6M4 are RED/H-SECRET(-RETURN); skip seams
  E3M6>E3M7, E4M2>E4M3, E5M6>E5M7, E6M3>E6M4 are
  YELLOW-AIRLOCK; boss-exits and bridges RED as
  before. Built-in census unchanged: GREEN 0 /
  YELLOW 120 / RED 108, clusters 76, denials 716.
- Adversarial probes (reviewer pass, separate from
  producer): invented E5M8>E5M9 census seam fails
  closed (not a campaign seam); deleting the
  E3M6>E3M7 skip geometry demotes it to YELLOW/host
  (YA 116 -> 115), never airlock on absence;
  flipping `airlock_proven` true on DOOM2
  MAP22>MAP23 stays RED with G-/A-HEADROOM denials.
- Python scripts **272/272** local. JVM unchanged
  (docs only; CI is authority). Corpus 0/8, D5 FULL
  10823 parked, demo-sync not claimed.

## Skill-flag finding (Claude, board 24 Dec) — census

Finding: things with no skill flag (flags & 7 == 0)
are placed by `Simulator` (the `flags and 0x07 == 0`
exception), and one pins the player at the single-map
E3M2 start; a strict reading changes DEMO2/DEMO3.

Census (aggregate only, vault packs + Freedoom
0.13.0): E3M2 has 3 no-skill-flag things — type 62
at dx -32 from the player start (the pinning thing;
type 62 is non-solid since the R65 decoration fix,
so the pin itself no longer reproduces), a second
type 62, and type 24. DOOM.WAD DEMO2 (E2M2, skill
byte 3) contains 5 such things (1 barrel type 2035,
4 type 62) and DEMO3 (E3M5, skill byte 3) 6
(type 62): a strict reading removes them and so
changes both demos, as Claude said. Freedoom 1/2
have **zero** no-skill-flag things in any map, so
the D5 corpus demos and FULL 10823 are untouched by
either reading. Wider DOOM.WAD census: 75 such
things in 19 maps, incl. 19 rockets (type 2010) in
E3M8, a plasma gun in E4M3 and a cacodemon (3005)
in E4M8; DOOM2.WAD 70 (55 type 54 trees), SIGIL 13
and NERVE 4 (all type 32000 markers), SIGIL II /
Plutonia / TNT / Legacy of Rust zero.

Verdict: finding **verified** as stated; the pin is
already fixed by R65, the placement question is not.
No engine change this round — decision specced for
Glenn: (a) strict documented reading (no skill bit
= on no skill level = not placed; starts/deathmatch
starts already exempt in code, teleport-destination
and type-32000 marker handling to confirm first),
which removes the E3M8 rockets/E4M3 plasma/E4M8
cacodemon as authored-map quirks and matches
vanilla demo behaviour; or (b) keep the current
all-skills placement as a deliberate authored-intent
deviation, documented as such. Either way Freedoom
D5 evidence is unaffected; commercial-demo evidence
(DEMO2/DEMO3) only matches under (a).

- Merge Glenn's call; device untested this head.
