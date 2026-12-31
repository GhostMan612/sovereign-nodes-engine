# UltraDooM / Sovereign Nodes Engine — Round 33 integration

Date: 2026-12-20 (CST). Base `58c90bc` (R32 head, draft
PR #11, JVM 775/775, Python 144/144, corpus 0/8 demo-sync
PARKED not closed, D5 FULL 10823 parked, anchor
`5eefbb22…`). Docs/QA-truth round: official-pack re-census
measured outside git (aggregate only, no WAD/music/pack
payload in git, no BYO, no workflow edits, no DNA headers).
Smoke lane flag-stopped
`call_01a29667184d772c85862fb04e8a9271` — excluded
untouched, smoke NOT run R33. Demo-sync parked, not
closed — not claimed. PR #11 merge remains Glenn's call.

## Census (official packs, aggregate only)

Producer `produce_census.py` (clean-room Python WAD
parsing, exact port of engine `TriggerAssemblies.group`
R31 grouping incl. contiguous-chain; geometry semantics
in producer docstring). 175 chapter maps supplied; 21
Master branch maps absent from vault, left unsupplied.
No seam_score emitted (no atlas score outside Op1–Op3;
none invented). Commands:

```
python3 produce_census.py --mode r31 --out official-census.json
python3 scripts/auto_stitch.py compile --census official-census.json --out manifests --force
python3 scripts/auto_stitch.py check --out manifests   # PASS
```

Result — 228 seams, 196 maps, 30 operations, 101 clusters:

- **GREEN 0 / YELLOW 0 / YELLOW-AIRLOCK 95 / RED 133**
- Denial records **777**; fallback airlock 95 / host 133 /
  graft 0. No graft claimed; YELLOW-AIRLOCK is
  host-assisted, labelled NOT GRAFTED, GREEN true-graft-only.
- Mainline 115: YELLOW-AIRLOCK 95, RED 20 (5 unchosen
  distinct assemblies G-TRIGGER-COUNT, 5 chosen-but-
  airlock-unproven, 10 cluster linedef-cap splits
  C-LINEDEF-CAP). Structural RED 113 unchanged (hard
  breaks + boundaries).
- Trigger grouping (115 mainline): single 58,
  closed-perimeter 37, contiguous-chain 14,
  collinear-contiguous 1, unchosen 5.
- airlock_proven 105/115 (10 cap-split back to RED).
- Graft gates still fail real packs: east-edge trigger
  2/115, west entry wall 1/115, y-overlap >=192 0/115;
  GREEN 0 real.

Denials by rule: G-Y-OVERLAP 115, G-ENTRY-WALL 114,
G-TRIGGER-EDGE 113, G-FLOOR-STEP 92, G-SEG-SPLIT 78,
G-CLEARANCE 71, G-TRIGGER-ASSEMBLY 57, O-BOUNDARY 29,
H-MASTER 21, H-MASTER-RETURN 21, H-BOSS-EXIT 11,
C-LINEDEF-CAP 10, H-CHAPTER 8, H-SECRET 8,
H-SECRET-RETURN 8, H-BRIDGE 6, H-SKIP 5,
G-TRIGGER-COUNT 5, A-SECRET-HOST-UNVERIFIED 4,
G-PORTAL-SECRET 1. Total 777.

red_groups (RED seams carrying rule / sole-rule):
O-BOUNDARY 29/21, H-MASTER 21/21, H-MASTER-RETURN
21/21, G-ENTRY-WALL 20/0, G-TRIGGER-EDGE 20/0,
G-Y-OVERLAP 20/0, G-CLEARANCE 17/0, G-FLOOR-STEP 17/0,
G-SEG-SPLIT 12/0, H-BOSS-EXIT 11/11, C-LINEDEF-CAP
10/0, G-TRIGGER-ASSEMBLY 9/0, H-CHAPTER 8/4,
H-SECRET 8/8, H-SECRET-RETURN 8/8, G-TRIGGER-COUNT
5/5, H-SKIP 5/5, H-BRIDGE 6/2,
A-SECRET-HOST-UNVERIFIED 4/4, G-PORTAL-SECRET 1/0.

## Forecast comparison

Forecast (R30/R31 docs): YELLOW-AIRLOCK 96, RED 132,
G-TRIGGER-COUNT 57->5, GREEN 0. Measured:
YELLOW-AIRLOCK **95**, RED **133**, G-TRIGGER-COUNT
**5**, GREEN **0**. Conversion **+48 airlock exact**
(48 -> 95 is +47 net vs prior official aggregate; +48
vs this producer's R29-grouping baseline YA 47 — see
baseline note), G-TRIGGER-COUNT exact. Baseline replay
with R29 grouping in this producer: YA 47 / RED 181 /
denials 825 vs prior official aggregate YA 48 / RED 180
/ 807 — one-seam baseline delta in the prior
(unavailable) producer's semantics, carried through
unchanged; east-edge 2, west-wall 1, y-overlap 0,
G-TRIGGER-COUNT 57 all reproduce exact. R30-grouping
replay: YA 82 / RED 146 / denials 790
(closed-perimeter only, no chain/common-front).

## Verified (integrator-run)

- Python **144/144** (scripts 43 + tools/qa 43 +
  tools/corpus-oracle 58).
- `auto_stitch.py check` on census manifests: **PASS**
  (196 maps, 30 operations, 228 seams).
- JVM suite unchanged **775/775** (docs/QA only, no
  production/test diff; not re-run R33).
- Anchor `5eefbb22…` tic 1244 unchanged (not re-run;
  no playsim diff), corpus 0/8 parked, FULL 10823 parked.
- CI on final head verified after push (see PR #11 checks).

## Limits / Glenn calls

- Smoke NOT run R33 (lane flag-stopped, excluded
  untouched); last official smoke R32 **175/0/21**,
  clusters 6/6 VOID_AIRLOCK.
- Device UNTESTED at R33 head; airlock walk + HUD
  screenshot owed (earlier APK tested by Glenn).
- 5 unchosen distinct assemblies + 5 chosen-but-
  airlock-unproven + 10 C-LINEDEF-CAP splits are the
  remaining mainline RED 20; true graft still denied
  real packs, GREEN unproven.
- PR #11 merge Glenn's call.
