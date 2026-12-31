# UltraDooM / Sovereign Nodes Engine — Round 37 integration

Date: 2026-12-21 (CST). Base `9f18651` (R36 head, draft
PR #11, JVM 796/796, Python 150/150, census GREEN 0 /
YELLOW-AIRLOCK 111 / RED 117, denials 759, clusters 85,
corpus 0/8 demo-sync PARKED not closed, D5 FULL 10823
parked, anchor `5eefbb22…`). Feat `7f25dd8`. No
WAD/music/pack payload in git, no BYO, no workflow
edits, no DNA headers. GREEN true-graft-only; airlock
NOT GRAFTED, labelled. PR #11 merge remains Glenn's
call — not merged.

## Device evidence (Glenn screenshots, 21 Dec 2026)

Glenn's device screenshots show **VOID AIRLOCK, NOT
GRAFTED** live across OP1/OP2/OP3 clusters with denial
reasons — fail-closed airlock proven on real hardware,
physical graft still not accepted. Build head unknown
(labelled as such; not attributed to R36/R37 head).
Seam readout verbose/overflowing title/pause; Glenn
decision: keep readout as-is, make it **scrollable**
(not shorten) — lane02 below.

## Lane01 — RED117 decomposition + schema /7 headroom denial

No safe RED→YELLOW-AIRLOCK conversion exists:
**RED 117 = 113 structural + 4 mainline.** Structural
113 (hard break and/or Operation boundary) reproduced
exactly by the default census (GREEN 0/YELLOW 115/
YELLOW-AIRLOCK 0/RED 113, denials 696) with sole-rule
table (O-BOUNDARY 29, H-MASTER 21, H-MASTER-RETURN 21,
H-BOSS-EXIT 11, H-CHAPTER 8, H-SECRET 8,
H-SECRET-RETURN 8, H-BRIDGE 6, H-SKIP 5,
A-SECRET-HOST-UNVERIFIED 4; sole-rule 105 + 8
double-rule = 113). The 4 mainline RED
(DOOM2:MAP22>MAP23, TNT:MAP04>MAP05, TNT:MAP20>MAP21,
TNT:MAP26>MAP27) all fail trigger front-sector
headroom 48–55 < `PLAYER_HEIGHT` 56; converting needs
a Glenn design decision (synthesized airlock ceiling
≥ floor+56) or a dynamic-sector reachability proof
schema — neither assumed.

Patch: auto-stitch schema /6 → /7. New required fact
`airlock_front_min_headroom` (absent = missing
geometry, never assumed); minimum < 56 denies with
exact rule **`A-AIRLOCK-HEADROOM`**, rejects any
`airlock_proven` claim, RED/host, never GREEN; `check`
rejects GREEN/YELLOW-AIRLOCK carrying sub-56/missing
minimum. New `red_decomposition` output partitions RED
structural vs mainline by rule, re-derived in `check`.
+2 Python tests. No Kotlin change (engine `planAirlock`
already gates 56 fail-closed).

Census NOT re-measured R37: outside-git producer must
emit `airlock_front_min_headroom` first (producer
owed). Forecast (conditional, aggregate only):
**GREEN 0 / YELLOW-AIRLOCK 111 / RED 117 unchanged**,
clusters 85, denials 759 → **763** (+4
`A-AIRLOCK-HEADROOM`). A schema-/6 census fails closed
to YELLOW/host on the missing field — do not re-census
with the old producer.

## Lane02 — scrollable seam readout, verbatim

Glenn verbatim: "Readout should be scrollable. But
it's fine as it is, just needs to be scrollable."
Content not shortened/removed/reordered:
`SeamHost.detailLines` untouched. One shared scroll
offset (`SeamReadoutScroll`, viewport 5 lines, clamped
both ends) over the full verbatim list; Android overlay
now bounded (≤5 lines + indicator `▲▼ 6-10/23`, drag
to scroll, menu phases only), framebuffer menu/pause
strips render the offset window with scrollbar;
PgUp/PgDn + L1/R1 page. +10 JVM tests incl. content-
preservation (union of windows = input verbatim).
Android compile CI-evidence only; device drag feel /
clearance UNTESTED, Glenn device pass owed.

## Lane03 — device package, flag-excluded

Lane03 device package flag-stopped
`call_01a299bf1a2c7737998fe18feac2888b`, excluded
untouched, recorded only. (R37 resume go-ahead covered
`call_01a299bdb69d7730a8302a0a9f5e6db3` /
`call_01a299bdb47974b9ac112c4af7d1559d`.)

## Verified (integrator-run)

- JVM suite **806/806** (796 + 10 SeamReadoutScroll;
  engine-core 733 + engine-vanilla 35 + engine-ext 8 +
  tools-wad 30), manual kotlinc 2.2.10 + JUnit console,
  `-Dsne.repoRoot` set. app-android compile
  CI-evidence only (no Android SDK).
- Python **152/152** (scripts 51 = 49+2 + qa 43 +
  corpus-oracle 58; was 150/150).
- Default census compile + check PASS: GREEN 0/YELLOW
  115/YELLOW-AIRLOCK 0/RED 113, denials 696,
  decomposition structural 113 / mainline 0.
- Anchor `5eefbb22…` unchanged; corpus 0/8 parked,
  FULL 10823 parked, demo-sync NOT claimed.
- Smoke not re-run R37; Freedoom 68/0/128 (R34) and
  official 175/0/21 (R32) stand labelled.
- CI verified after push on exact head (PR #11).

## Limits / Glenn calls

- Producer must emit `airlock_front_min_headroom`,
  then re-census to confirm forecast YA111/RED117/
  denials763 + decomposition 113/4.
- Converting final 4 mainline RED: synthesized-ceiling
  design decision or reachability-proof schema —
  Glenn's call.
- Device: readout scroll/drag + airlock walk at R37
  head owed; lane03 device package needs Glenn named
  go-ahead past `call_01a299bf1a2c7737998fe18feac2888b`.
- PR #11 merge Glenn's call.
