# UltraDooM — Glenn decision queue (updated 2026-12-19, Round 5)

Base `0d7dac1` (R4 QA follow-up naming integration head `c33d42b`),
suite 453/453, D5 FULL 10823 parked, corpus 0/8 (R4 QA record).
Updates the Round-4 queue: defaults R4 shipped are marked shipped,
nothing silently dropped, nothing re-asked. **Blocking** = a lane
cannot wire/ship until ruled. Round-5 lanes integrated 2026-12-19 (9 integrated, lane09
MegaDooM hard-stopped/skipped — see Resolved in Round 5). **No new Glenn defaults were
supplied to lane 10 for R5** — none invented; integrator appends
any R5 rulings/defaults with their ground.

Defaults carried into R5 (recorded, reversible by Glenn's word):

1. **GothicDM host = MAP24** (Glenn R4 default, shipped R4; pad
   still double fail-closed: arena TBD + author txt unhashed).
2. **BYO branch removed** (Glenn R4 default, shipped R4,
   grep-verified, `NoByoSafTest` guards; no flavor-split keep).
3. **Choose-best** — inside an authorized front, pick the best
   default, state the call, keep moving. Tier-2 defaults below are
   adopted on that ground; they do **not** settle license/CI/
   signing, merges, sends, or device acceptance (Tier 1).

## Tier 1 — Glenn's explicit call (choose-best does not cover)

| # | Call | Options (default first) | Blocks | Source |
|---|---|---|---|---|
| Q6 | License + CI + signing | MPL-2.0 recommended (not applied); CI none ⇒ PR #11 unmergeable absent Glenn's named no-CI exception; release unsigned | merge, any release | R3/R4 queue Q6, memory |
| Q21 | Device acceptance run | Phase A BLU smooth → Phase B Op1 sequence adopted *(choose-best)*; **who runs the laptop bake + when** is Glenn's | all Android proof at `0d7dac1` | lane07 R2, R4 Q21 |
| Q28 | UD01 playtest verdict | Glenn hands-on: pistol-start skill 4, secret/hub/ambush/finale/director heavy arrival; also gates regenerated-WAD bake (with walk proof) | campaign feel sign-off, UD01 bake | R4 Q28, R4 QA `decisions_new` |

## Tier 2 — adopted defaults, shipping unless Glenn reverses

| # | Call | Adopted default | State | Source |
|---|---|---|---|---|
| Q7 | Corpus oracle route | Install reference oracle on VM first, laptop fallback; run the 7 unblocked demos; MAP22: acquire `map22fix.wad` bake-side, else exclude explicitly and claim scope reads 7/7 — never silently 8/8; build T0 synthetic micro-demos *(choose-best; demo-sync still unclaimed at 0/8 until oracle-gated > 0)* | Harness shipped R4; oracle install/execution still owed | lane05 R2 §5, R4 Q7 |
| Q22 | SNSV compat scope | compatLevel+settings recorded in SNSV; VANILLA_STRICT strips director + seam state *(choose-best)* | Adopted; device-unproven, v1..v11 fixture decode untested | R4 Q22 |
| Q23 | ArenaPad host wiring | Transit/checkpoint/bakeGate wired fail-closed, `declaredPads` empty; Dwango5 + GothicDM (MAP24) + Brit11 txt capture bake-side gates any declaration *(choose-best)* | Caller shipped R3, pads catalogued R4, all gate-denied | lane03 R2, R4 Q23 |
| Q24 | StitchMask wiring | Automap wiring E1M4–E1M9 shipped (R3+R4); SNSV MaskState + deliberate ML_DONTDRAW Classic gate follow the same pattern *(choose-best)* | Partially shipped; remainder adopted | lane06 R2, R4 Q24 |
| Q11 | Trial-door flavour ×3, health floor, retry presentation | Catwalk specified; discovery via campaign door only (Q8 ruling stands); flavour/health floor tuned at playtest, placeholders ship *(choose-best)* | Adopted | lane04 R2 §0.8 |
| Q12 | Stitch D1 computer-map secret divergence | Secrets stay hidden with computer map (implemented) *(choose-best)* | Shipped | lane06 R2 |
| Q13 | Stitch D2 boss-arena graft | Virtual chamber; maximal E1M7→E1M8 graft only after audits *(choose-best)* | Adopted | R4 Q13 |
| Q14 | Stitch D3 death-restart automap memory | Reset to Op entry *(choose-best; untested either way)* | Adopted | lane06 R2 |
| Q15 | Stitch D5 IDDT | Dev-only + taint, absent in release (implemented) *(choose-best)* | Shipped | lane06 R2 |
| Q16 | Stitch D6 vista form | Dummy sky/silhouette *(choose-best)* | Adopted | R4 Q16 |
| Q17 | Music deck defaults | Crossfade; boss host feed shipped R3 (read-only), OGG IMDCT stage shipped R4, seam/vista signals follow; Hodges rotation + Power Fantasy default deck tuned at listen test; MediaPlayer-first until sovereign decode proven on device *(choose-best)* | Partially shipped | lane01 R2, R4 Q17 |
| Q18 | ArenaPad tuning | Dwango5 wave count at Op9 arrival = placeholder until playtest; pad on in Power Fantasy; retreat/OP_ENDED semantics as implemented *(choose-best)* | Adopted | lane03 R2 |
| Q19 | Director tuning | Auto elite finale/branch only until 32 named elites curated; brutal coefficients untested for feel; NG+ tier counter ≥2 *(choose-best)* | Adopted | lane02 R2 |
| Q20 | Splash/icon © holder | ©2026 Toxic Creationz placeholder until Glenn confirms; Astra Android plan filename owed | Adopted placeholder; confirmation is Glenn's | R4 Q20 |
| Q25 | SVUL production-bake palette | Own PLAYPAL; frame B/rotations authored before any production bake *(choose-best)* | Adopted | lane09 R2 |
| Q26 | Harness adoption | v0.4 canonical; R4 was its real-swarm trial (11 lanes integrated, none skipped) *(choose-best)* | Shipped/trialled R4 | lane11 R2, R4 Q26 |
| Q27 | Eyes MISSING_UPPER refinement | Reachability-split audit scoped separately (E1M2:134 info vs E1M4:693 flagged, faithful — do not invent texture) *(choose-best)* | Adopted | lane08 R2 |

## Tier 3 — playtest / acceptance (Glenn hands-on)

- UD01 "Cold Open" pistol-start skill 4 (Q28).
- BLU B160V + Moto G acceptance at the R5 head after laptop bake
  (Phase A smooth, then Phase B Op1; MediaPlayer listen test, SNSV
  save/kill/load, seam ride, ArenaPad transit, automap readability,
  MegaDooM catalog on device). Android compile/APK/device are
  **untested** until that evidence exists — JVM green is not
  device proof.

## Resolved in Round 4 (shipped, do not re-ask)

| Was | Ruling | Ground / evidence |
|---|---|---|
| GothicDM host MAP22 vs MAP24 | **Host = MAP24**, shipped R4; pad double fail-closed (arena TBD + txt unhashed — hashing txt alone does not open gate) | Glenn R4 default; R4 QA `gothicdm_host`/`gothicdm_gate` |
| Public-flavor BYO/SAF dead branch | **Removed**, shipped R4, grep-verified, `NoByoSafTest` guards; no flavor-split keep | Glenn R4 default; R4 QA `byo_branch` |
| Corpus oracle route + map22fix | VM first, laptop fallback; acquire `map22fix.wad` or exclude explicitly as 7/7; oracle harness shipped R4, execution owed (Q7) | Glenn choose-best |
| MegaDooM surface | Catalog host screen + multi-pack bake shipped R4; device proof owed (Tier 3) | R4 status §5 |
| UD01 source placement | Generator/validator/audit/walk source in-repo `docs/ultradoom-first-level/`, no WAD payload; bake gated on walk proof + playtest (Q28) | R4 QA `decisions_new` |
| QA head discipline | QA JSON filed in follow-up commit naming full integration head; validator enforces (`docs/qa/README.md`) | R4 lane10 |
| Q21 (part) | Device order Phase A smooth → Phase B Op1 | Glenn choose-best; runner/timing remains Q21 |
| Q11–Q20, Q22–Q27 | Adopted defaults as tabled Tier 2; reversible by Glenn's word, not re-asked per round | Glenn choose-best |

## Resolved earlier (carried, do not re-ask)

Master documented-placement, branches canonical, Trials subordinate,
branch-restart, NR return Level 5, nested alternates rejected (Bad
Dream sole nested), undiscovered sealed, trial completion does not
discover (Q1–Q3, Q8–Q10) · OGG MediaPlayer-first, sovereign decoder
later (Q4) · SNSV v14 + seam blob, strict strips seam (Q5 part) ·
ArenaPad thing IDs 3110/3111/3112 registered fail-closed (Q18 part).

## Explicitly NOT open (locked — do not re-ask)

BYO/import/SAF (out 15 Dec; dead branch removed R4) · GothicDM host
MAP24 · UltraDooM/MegaDooM naming · Route B clean-room · campaign
order incl. Plutonia→TNT · Master placement · Director kept,
brutal-but-fair profile-gated · OGG MediaPlayer-first · D5 parked
at 10823 until corpus/device move it · demo-sync unclaimed at 0/8 ·
Android untested until laptop/device evidence.

## Resolved in Round 5 (shipped, do not re-ask)

| Was | Ruling | Ground / evidence |
|---|---|---|
| GothicDM arena map | **MAP05 "Father, For I Have Sinned"** (Adelusion), host MAP24; Glenn override window MAP01/MAP15 remains a one-line change | Choose-best (11 DM starts, sampled 9/32); lane02 |
| Pad txt hashing | Bake-side capture+hash only; MAP05 + captured txt = personal pass by design, distributable denied, as-shipped all 4 pads deny | Lane03 + integrator conflict resolution |
| 4th community pad | **Greenwar II MAP09 "Ascensio"**, Legacy MAP05 host, PERSONAL_ONLY; asking Hellbent for reuse permission is Glenn's call | Choose-best; lane06 |
| Deck A player | Sovereign OGG pull deck on-bus, MediaPlayerDeck deleted, fail-closed to classic; supersedes MediaPlayer-first (Q4/Q17) as shipped code, device proof still owed | Lane01; choose-best |
| Corpus map22fix | Route-a closed unobtainable; route-b equivalence proven 11/11, `accepted:false` — acceptance (named acceptor) or alternate-demo/7-of-7 call is Glenn's (Q7) | Lane04 |
| Oracle install | Preflight-gated sequence recorded; apt update/install not run — explicit integrator step when Glenn says go | Lane04 |
| Lane09 MegaDooM | **Hard-stopped by execution-risk flag `call_01a28fffcd7370c2a40d08956004315e`; skipped, not route-around implemented.** Resume only on Glenn's go-ahead naming that step | Integrator record |
| Review packet | `tools/qa/review_packet.py` generate/validate is the reviewer first gate | Lane07 |
