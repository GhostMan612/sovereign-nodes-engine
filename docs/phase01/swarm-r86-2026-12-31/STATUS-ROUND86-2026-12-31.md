# Round 86 — Op23/Op24 measured, R85 review fixes, eyes E9M8 finished (31 Dec 2026)

- Integration base `bf7deed` (draft PR #11). Merge + device
  retest are Glenn's calls; push authorized by Glenn's
  Persist. Aggregate facts only; no WAD/built-map/music/
  frame binary in diff; no Freedoom, Route B clean-room.
  Board GHO-5: Op23/Op24 tables + integrated comment
  (comments never approval, no WAD/vault material).
- **Independent R85 review: PASS fix-forward.** M1–M3 + L1
  fixed here; M4 recorded honestly below.
  - M1 symlink guard: shell now uppercases the map before
    guarding (Main.kt uppercases; `play e9m7` previously
    guarded the wrong path), and every existing child of
    `OUT/<MAP>/`, `frames/`, `shots/` is guarded, so a
    planted `frames/start.png` symlink is refused.
  - M2 boss engage: boss priority (`dist − 10000`) now
    applies inside `engage()`'s target scan, not only at
    the gate; the boss cooldown-bypass clause now requires
    dist < 800, origin match, alive, and respects
    `noDamageBypassBlockUntil` (no indefinite re-entry /
    engagements inflation / wedge).
  - M3 press-verify: after 4 failed attempts the `tried`
    increment is rolled back, `fired` is cleared, and
    progress goals are no longer cleared as if the way
    opened — a press that never landed carries no +3000
    penalty.
  - L1 naming doc: "then TNT" corrected (Op22 is TNT's
    start); Op23 MAP37 + TN12 and Op24 MAP38 + TN31/TN32
    rows added.
  - M4 (docs honesty): the R85 E9M7 FINISHED log predates
    the dz filter and ran with `Rules.fight` live; finish
    with boss-by-FIRE + dz filter + press-verify together
    at `bf7deed` remains UNVERIFIED (integrator replay
    stopped playTic 85350, kills 379, no END line). QA R85
    `ci: pending` was stale — CI at bf7deed was 8/8.
- **Eyes (lane-reported R86)**: E9M8 FINISHED; E9M9 not
  finished (loop); a blood-splat hang was observed. No
  finish claim for E9M9; loop + hang are owed diagnosis,
  frames local only.
- **Op23 measured** (TNT MAP07-12 Redemption, balanced
  shift +2): [TN07-TN11] **MAP37/OPSEAM32** (7,616 lines/
  1,594 sectors/4,873 sidedefs/2,137 things) + TN12
  sky-act singleton (1,720/315/861/262), graft into MAP37
  only if sky measures clean at bake (no SKY lump in
  TNT.WAD; F_SKY1 in every map, TN12 52). All-six
  9,336/1,909 matches design census; secret denominator
  28, no secret leg (spec51/124 zero). Physical joins
  TN07>TN08 (exit headroom 40, tightest), TN08>TN09,
  TN09>TN10 (flattest), TN10>TN11 (−80, 4 rects);
  TN11>TN12 sky-act virtual as run (TN11 spec11 stays
  live), TN12>TN13 boundary virtual (crater floor −1096,
  never a 46-rect climb). TN10 tag999 + authored spec107
  x1 preserved (builder decision); monsters 1,140,
  cyberdemon/spider 0, teleporters 158 (TN08 113).
- **Op24 measured** (TNT MAP13-15 + MAP31/32 Dead Zone):
  [TN13-TN15] **MAP38/OPSEAM33** (4,523/911/3,492/1,186)
  + TN31 singleton (2,712/376) + TN32 singleton
  (1,600/256); secret route TN15>TN31>TN32 IS a leg
  (virtual drop-shafts), secret denominator 21. All-five
  8,835/1,543 matches census. Physical joins TN13>TN14
  (−248, 11 rects, steepest drop; TN14 entry neighbour =
  exit sector, no shortcut) and TN14>TN15 (TN15 start
  headroom 56, ext50, deepest entry cut). TN31 normal-exit
  pad (spec52 x16) destination unstated in design —
  assumed TN16 rejoin by slot logic, host/Glenn confirm
  owed, not baked silently. TN31 tag999, TN14 authored
  spec106 x2 preserved; TN32 zero key doors measured
  despite design skull keys — verify gating at bake.
  Monsters 969, cyberdemons 5 + spiders 2 (secret path
  carries boss weight).
- Definitions for MAP37/MAP38 + TN12/TN31/TN32 singletons
  are bake-time host work (Claude Thursday queue Op9–Op24
  ahead); no lump registered here. Corpus 0/8, D5 FULL
  10524, census unchanged; demo-sync not claimed.
- Owed: PR #11 merge + device retest + NR/PL spelling
  (Glenn); E9M9 loop + blood-splat hang diagnosis; E9M7
  finish-at-head replay END line (M4); TN11>TN12 sky
  graft proof, TN31 pad destination, tag999 calls
  (TN10/TN31) at bake.
