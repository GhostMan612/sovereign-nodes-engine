# UltraDooM — Glenn decision queue (updated 2026-12-19, Round 4)

Head `0d7dac1` (R4 integration `c33d42b`, base `463fecd`), suite
453/453, D5 FULL 10823 parked, corpus 0/8 (R4 QA record,
`docs/qa/runs/2026-12-19_swarm-r4.json`). Updates the Round-3 queue
(Q6–Q27): items Glenn ruled on, or that his R4 **choose-best**
default settles, moved to §Resolved with the ruling and its ground;
nothing silently dropped. **Blocking** = a lane cannot wire/ship
until ruled. Round-4 lanes are **integrated (11/11, none skipped)**;
shipped defaults are marked shipped, not re-asked.

Glenn's R4 defaults applied in this update:

1. **GothicDM host = MAP24** (was: MAP22 vs MAP24 open).
2. **Remove the BYO branch** — the pre-existing public-flavor
   BYO/SAF import path comes out; it is not kept behind a flavor
   split (was: remove/flavor-split vs keep open).
3. **Choose-best** — inside an authorized front, pick the best
   default, state the call, keep moving. Adopted defaults below are
   marked *(choose-best)* and are reversible by Glenn's word. They
   do **not** settle license/CI/signing, merges, sends, or device
   acceptance — those stay Glenn's explicit calls (Tier 1).

## Tier 1 — Glenn's explicit call (choose-best does not cover)

| # | Call | Options (default first) | Blocks | Source |
|---|---|---|---|---|
| Q6 | License + CI + signing | MPL-2.0 recommended (not applied); CI none ⇒ PR #11 unmergeable absent Glenn's named no-CI exception; release unsigned | merge, any release | R3 queue Q6, memory |
| Q21 | Device acceptance run | Phase A BLU smooth → Phase B Op1 sequence adopted *(choose-best)*; **who runs the laptop bake + when** is Glenn's | all Android proof at `0d7dac1` | lane07 R2, R3 Q21 |
| Q28 | UD01 playtest verdict | Glenn hands-on: pistol-start skill 4, secret/hub/ambush/finale/director heavy arrival | campaign feel sign-off | R3 Tier 3 |
| Q29 | UD01 regenerated-WAD bake | Generator source landed R4 (`docs/ultradoom-first-level/`, no WAD in git); bake gated on walk proof + Q28 playtest + regenerated-BSP divergence resolved — **when/whether to bake** follows Q28 | UD01 bake | R4 QA `decisions_new` |

## Tier 2 — adopted defaults, shipping unless Glenn reverses

| # | Call | Adopted default | Source |
|---|---|---|---|
| Q7 | Corpus oracle route | Oracle harness landed R4 (no binary installed/executed, corpus still 0/8); install reference oracle on VM first, laptop fallback; run the 7 unblocked demos; MAP22: acquire `map22fix.wad` bake-side, else exclude explicitly and claim scope reads 7/7 — never silently 8/8; build T0 synthetic micro-demos *(choose-best sequence; demo-sync still unclaimed at 0/8 until oracle-gated > 0)* | lane05 R2 §5, R3 Q7 |
| Q22 | SNSV compat scope | compatLevel+settings recorded in SNSV; VANILLA_STRICT strips director + seam state (seam already stripped) *(choose-best)* | R3 Q22 |
| Q23 | ArenaPad host wiring | Shipped R4: GothicDM host MAP24 + Brit11 pad declared in catalogue, all 3 pads gate-denied, `declaredPads` empty; Dwango5/GothicDM/Brit11 txt capture+hash bake-side (plus GothicDM arena pick) gates any pad shipping *(choose-best)* | lane03 R2, R4 §5 |
| Q24 | StitchMask wiring | Automap wiring E1M4–E1M7 R3, E1M8/E1M9 singletons shipped R4; SNSV MaskState + deliberate ML_DONTDRAW Classic gate follow the same pattern *(choose-best)* | lane06 R2, R4 §5 |
| Q11 | Trial-door flavour ×3, health floor, retry presentation | Catwalk specified; discovery via campaign door only (Q8 ruling stands); flavour/health floor tuned at playtest, placeholders ship *(choose-best)* | lane04 R2 §0.8 |
| Q12 | Stitch D1 computer-map secret divergence | Secrets stay hidden with computer map (implemented) *(choose-best)* | lane06 R2 |
| Q13 | Stitch D2 boss-arena graft | Virtual chamber; maximal E1M7→E1M8 graft only after audits *(choose-best)* | R3 Q13 |
| Q14 | Stitch D3 death-restart automap memory | Reset to Op entry *(choose-best; untested either way)* | lane06 R2 |
| Q15 | Stitch D5 IDDT | Dev-only + taint, absent in release (implemented) *(choose-best)* | lane06 R2 |
| Q16 | Stitch D6 vista form | Dummy sky/silhouette *(choose-best)* | R3 Q16 |
| Q17 | Music deck defaults | Crossfade; boss host feed landed R3 (read-only), seam/vista signals follow; Hodges rotation + Power Fantasy default deck tuned at listen test *(choose-best)* | lane01 R2, R3 §5 |
| Q18 | ArenaPad tuning | Dwango5 wave count at Op9 arrival = placeholder until playtest; pad on in Power Fantasy; retreat/OP_ENDED semantics as implemented *(choose-best)* | lane03 R2 |
| Q19 | Director tuning | Auto elite finale/branch only until 32 named elites curated; brutal coefficients untested for feel; NG+ tier counter ≥2 *(choose-best)* | lane02 R2 |
| Q20 | Splash/icon © holder | ©2026 Toxic Creationz placeholder until Glenn confirms; Astra Android plan filename owed | R3 Q20 |
| Q25 | SVUL production-bake palette | Own PLAYPAL; frame B/rotations authored before any production bake *(choose-best)* | lane09 R2 |
| Q26 | Harness adoption | v0.4 canonical since R3; R4 integrated 11/11 — live-emit trial metric not recorded in R4 QA, verdict unclaimed *(choose-best)* | lane11 R2, R4 QA |
| Q27 | Eyes MISSING_UPPER refinement | Reachability-split audit scoped separately (E1M2:134 info vs E1M4:693 flagged, faithful — do not invent texture) *(choose-best)* | lane08 R2 |

## Tier 3 — playtest / acceptance (Glenn hands-on)

- UD01 "Cold Open" pistol-start skill 4 (Q28).
- BLU B160V + Moto G acceptance at the R4 head after laptop bake
  (Phase A smooth, then Phase B Op1; MediaPlayer listen test, SNSV
  save/kill/load, seam ride, ArenaPad transit, automap readability).
  Android compile/APK/device are **untested** until that evidence
  exists — JVM green is not device proof.

## Resolved in Round 4 (rulings applied, do not re-ask)

| Was | Ruling | Ground |
|---|---|---|
| R3 `decisions_new`: GothicDM map pick + host MAP22 vs MAP24 | **Host = MAP24, landed R4, double fail-closed** (arena TBD + txt unhashed; hashing txt alone does not open gate). Declaring/shipping before both clear is a defect | Glenn R4 default; R4 QA |
| R3 `decisions_new`: public-flavor BYO/SAF dead branch — remove/flavor-split or keep | **Remove the branch.** No flavor-split keep; personal baked build straight to menu is the only path. Removal **done R4**, grep-verified, `NoByoSafTest` guards it | Glenn R4 default; BYO out since 15 Dec; R4 QA |
| R3 `decisions_new`: corpus oracle port install VM vs laptop + map22fix route | VM first, laptop fallback; acquire `map22fix.wad` or exclude explicitly as 7/7 | Glenn choose-best (Q7) |
| Q21 (part) | Device order Phase A smooth → Phase B Op1 | Glenn choose-best; runner/timing remains Q21 |
| Q22–Q27, Q11–Q20 (Tier 2 above) | Adopted defaults as tabled; reversible by Glenn's word, not re-asked per round | Glenn choose-best |

## Resolved earlier (carried, do not re-ask)

Master documented-placement, branches canonical, Trials subordinate,
branch-restart, NR return Level 5, nested alternates rejected (Bad
Dream sole nested), undiscovered sealed, trial completion does not
discover (Q1–Q3, Q8–Q10) · OGG MediaPlayer-first, sovereign decoder
later (Q4) · SNSV v14 + seam blob, strict strips seam (Q5 part) ·
ArenaPad thing IDs 3110/3111/3112 registered fail-closed (Q18 part).

## Explicitly NOT open (locked — do not re-ask)

BYO/import/SAF (out 15 Dec; dead branch removed R4) ·
GothicDM host MAP24 · UltraDooM/MegaDooM naming · Route B clean-room ·
campaign order incl. Plutonia→TNT · Master placement · Director
kept, brutal-but-fair profile-gated · OGG MediaPlayer-first · D5
parked at 10823 until corpus/device move it · demo-sync unclaimed
at 0/8 · Android untested until laptop/device evidence.
