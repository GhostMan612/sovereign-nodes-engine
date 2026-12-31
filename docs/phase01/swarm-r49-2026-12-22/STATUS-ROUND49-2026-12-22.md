# UltraDooM / Sovereign Nodes Engine — Round 49 integration

Date: 2026-12-22 (CST). Base `e8dd56c` (R48 head, draft
PR #11, JVM 834/834, Python 197/197, CI 8/8, census
GREEN 0 / YELLOW-AIRLOCK 111 / RED 117, denials 767,
clusters 85, k=0, corpus 0/8 demo-sync PARKED not closed,
D5 FULL 10823 parked, anchor `5eefbb22…`). Feat
`d0e8930`. Glenn decision 22 Dec 2026 18:01 CST: lift
H-SKIP, merge E1M1–E1M3 + E1M4+E1M5 into one 5-map
mainline cluster, secret leg virtual. Hallway geometry
measured same day (aggregate only, payload in vault):
E1M3>E1M4 normal exit 64u horizontal one-sided wall,
headroom 72, floor 144->0, 6 stair rects @24, exit wall
is the sector's only exterior wall; cut switch wall +
blast door + descending stairs. Merged cluster estimate
4,200 linedefs / 747 sectors (census sums), row width
23,848u incl. 4x512 gaps. Correction 22 Dec 18:09 CST
(Glenn, Claude-verified on its own WAD copy, not
measured by Phoenix): BLOCKMAP ~25,400 words for the
five maps in one row before hallways — NO folded layout
needed; this supersedes the hallway report's assumed
folded-layout/BLOCKMAP-tight estimate. No
WAD/music/pack payload in git, no BYO, no workflow
edits, no DNA headers. Schema stays `/8`. GREEN
true-graft-only; airlock NOT GRAFTED, labelled. Census
NOT re-measured — R38 GREEN0/YA111/RED117 denials767
clusters85 stands until a real-pack census audit
re-buckets the lifted seams; no census movement is
claimed. PR #11 merge remains Glenn's call — not merged.

## Rule scope: general, not E1-only

"Skip" seams are exactly the normal exits of verified
secret hosts past their secret map, derived from
`SECRET_LEGS` plan data: E1M3->E1M4, E2M5->E2M6, and
MAP15->MAP16 in DOOM2/PLUTONIA/TNT — five seams. The
nested secret host MAP31 has no skip (its normal exit
is the secret-return). The design rationale is not
E1-specific: the host's normal exit is ordinary
mainline progression, and secrecy is protected by the
secret leg + return hard breaks and the secret map's
singleton status, not by splitting the mainline.
Hallway geometry was measured for E1M3->E1M4 only; the
other four skips are unverified and bucket YELLOW
exactly like every unverified mainline seam — no GREEN
or graft is claimed for any of them. An E1-only
special case would have been a hack disguised as a
rule; the general rule with identical gates is the
honest form.

## Python: auto_stitch kind rule + clusters

- `skip` removed from `HARD_KIND_RULES` (H-SKIP lifted).
  Skip seams bucket like mainline: same geometry gates,
  score floor, cluster caps, and Operation-boundary
  denial (a skip crossing an Operation boundary now
  records `boundary` and denies O-BOUNDARY). Kind stays
  `skip` for audit.
- Candidate clusters group over each Operation's
  mainline sequence (route minus secret-role maps);
  secret maps are always singleton clusters, never
  co-resident. Adjacency with no seam splits
  fail-closed. Op1 is now one 5-map mainline cluster
  E1M1–E1M5 (YELLOW) + E1M9 SINGLETON; E2M5 joins
  E2M6+E2M7 around the E2M9 singleton; each MAP15 joins
  its MAP16 cluster around MAP31/MAP32 singletons.
- Built-in no-geometry compile (NOT the official
  census): 228 seams GREEN0/YELLOW120/RED108 (was
  YELLOW115/RED113), clusters 76 (was 81), denials 716
  (was 696). Official census stands as above.
- `SkipLiftTest` +4: all five skips YELLOW/cluster_join
  with host+return co-clustered and secret singleton;
  secret/return still RED/host/unjoined under good
  geometry + airlock claim, verbatim "never grafted,
  never co-resident"; skip buckets like mainline
  (GREEN-eligible on proven geometry, RED split on
  failed gate, RED C-LINEDEF-CAP split on cap overflow);
  tamper fail-closed (secret relabelled skip, skip
  relabelled secret, secret co-resident cluster claim,
  invented skip seam — all re-hashed, all rc=1).
  Chapter-structure re-derivation already covers every
  chapter that has a skip seam (E1/E2/DOOM2/PLUTONIA/
  TNT), so kind/kinds cannot drift.

## Kotlin: merged cluster definition, runtime unchanged

- `ClusterPlan.HARD_VIRTUAL` drops `skip` (general
  lift); secret/secret-return/bridge/boss-exit/master/
  community/chapter stay hard breaks.
- New `E1M1E1M5Cluster`: 5 origins, 4,200 linedefs /
  747 sectors census sums, physical skip hallway seam,
  virtual secret exit (no vista) + virtual secret
  return, chapter exit; sequential internal crossings,
  secret exit arms only in E1M3, chapter exit only in
  E1M5, `enterViaSecretReturn` idempotent — E1M4
  checkpoint arms at most once however the player
  arrived (hallway first or secret first), foreign/E1M9
  state refused whole. Secret advance once-only
  semantics preserved (campaign leg table unchanged:
  E1M3 secret -> E1M9 -> E1M4; normal E1M3 -> E1M4).
- `Op1StitchPlan` units are now [E1M1–E1M5 mainline,
  E1M9 singleton]; route seams 7, physical 4, secret/
  return/chapter virtual.
- Honest limit / division of labor (Glenn 22 Dec
  18:09 CST): Claude is building the actual merged
  E1M1–E1M5 map with hallways/stairs/airlocks on its
  own WAD copy and pushes nothing; Phoenix owns
  auto_stitch, cluster routing and tests only — no
  geometry bake, no merged-map payload here, hallway
  placements/coordinates/build script come later to
  copy in. The merged lump is NOT baked in this repo
  and runtime preparation/routing still bake the
  opening + rejoin sub-units until that proof lands
  (incl. mid-cluster secret-exit machinery: an
  internal origin's secret exit must stay live as a
  virtual seam trigger instead of going inert).
  Sub-cluster plans remain valid for the unmerged bake.
- Tests: +3 merged-cluster tests, validator negatives
  updated (skip graft plan-valid, secret-return graft
  still hard; E2 skip graft plan-valid). JVM counted
  via CI on the pushed head (no local JVM on this VM):
  834 base + 3 = 837 expected.

## Verification

- Python full suite integrator-run: **201/201**
  (scripts 98 + tools/qa 45 + tools/corpus-oracle 58;
  197 base + 4 `SkipLiftTest`).
- auto_stitch compile + check PASS (built-in totals
  above); Op1 manifest clusters OP01-C1 5-map YELLOW,
  OP01-C2 E1M9 SINGLETON.
- QA D15: `docs/qa/runs/2026-12-22_swarm-r49.json`,
  one JSON per run, qa_validate strict run on it.
  QA `head` is the feat commit `d0e8930…` (R48 minor
  noted, not fixed: a QA file cannot contain the hash
  of the docs commit that contains it).
- Census NOT re-measured: GREEN0/YA111/RED117
  denials767 clusters85 k=0 stands.
- Corpus 0/8, demo-sync parked not closed, NOT
  claimed; anchor `5eefbb22` unchanged; D5 FULL
  10823 parked.
- Device: R49 head device UNTESTED; earlier APK was
  installed/tested by Glenn and his 21 Dec screenshots
  (VOID AIRLOCK NOT GRAFTED) stand.

## Honest limits / Glenn calls

- Cluster/routing definition merged; merged lump bake
  + hallway corridor + mid-cluster secret-exit proof
  owed (next round candidate). Device airlock walk/HUD
  at R49 head owed.
- Real-pack census audit owed before any census
  bucket movement is claimed for the five skip seams.
- E4 guards flag `call_01a2a03054067257bf84a857ca38e7c7`
  not covered by this task — untouched. R45 reviewer
  flag `call_01a29cbdb7fa70fbb61f028bf75d22d1` still
  owed; device-package flag
  `call_01a299bf1a2c7737998fe18feac2888b` untouched.
- PR #11 merge is Glenn's call — not merged.
- Independent reviewer runs after this integrator;
  this STATUS is not a reviewer PASS.
- Rollback: revert feat `d0e8930` plus this docs/QA
  commit.
