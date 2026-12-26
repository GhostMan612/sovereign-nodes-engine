# UltraDooM — Glenn decision queue (updated 2026-12-19, Round 3)

Base `db570da`, suite 342/342 (ASSUMED, parent/memory). Updates the
Round-2 queue (Q1–Q20): resolved items moved to §Resolved with their
ruling, nothing silently dropped. **Blocking** = a lane cannot
wire/ship until ruled. Nothing here was decided by this lane.

## Tier 1 — blocks wiring/shipping

| # | Call | Options (default first) | Blocks | Source |
|---|---|---|---|---|
| Q6 | License + CI + signing | MPL-2.0 recommended (not applied); CI none ⇒ PR #11 unmergeable absent named no-CI exception; release unsigned | merge, any release | R2 queue Q6, memory |
| Q7 | Corpus oracle route | install crispy+dsda on VM vs laptop, run 7 unblocked demos; MAP22: acquire `map22fix.wad` vs exclude (claim then 7/7, never 8/8 silently); T0 synthetic micro-demos build | D5 demo-sync gate (0/8) | lane05 R2 §5 |
| Q21 | Device acceptance order | Phase A BLU smooth → Phase B Op1 (lane07 R2 sequence) vs Op1-first; who runs laptop bake | all Android proof at `db570da` | lane07 R2 |
| Q22 | SNSV compat scope | compatLevel+settings in SNSV? VANILLA_STRICT strip director/seam state (seam blob already stripped in strict; director decisions?) | save compat beyond draft | R2 Q5, lane10 R2 |
| Q23 | ArenaPad host wiring go | wire transit/checkpoint/bakeGate now vs after device proof; Dwango5 txt capture bake-side | pad shipping (fail-closed today) | lane03 R2 |
| Q24 | StitchMask wiring go | wire `Automap.draw`/Simulator + SNSV MaskState now vs after device proof; ML_DONTDRAW Classic gate deliberate | automap masking in production | lane06 R2 |

## Tier 2 — blocks tuning/content, not code structure

| # | Call | Default today | Source |
|---|---|---|---|
| Q11 | Trial-door flavour ×3 (Garrison/Geryon/Black Tower), health floor, retry presentation; doors-reached = discovery? | Catwalk specified only; discovery via campaign door only (Q8 ruling) | lane04 R2 §0.8 |
| Q12 | Stitch D1 computer-map secret divergence | secrets stay hidden with computer map (implemented, recommended) | lane06 R2 |
| Q13 | Stitch D2 boss-arena graft | demoted to virtual chamber vs maximal E1M7→E1M8 graft after audits | R2 Q13 |
| Q14 | Stitch D3 death-restart automap memory | reset to Op entry vs keep revealed (untested either way) | lane06 R2 |
| Q15 | Stitch D5 IDDT | dev-only + taint, absent in release (implemented) vs sanctioned cheat | lane06 R2 |
| Q16 | Stitch D6 vista form | dummy sky/silhouette (recommended) vs real sightline | R2 Q16 |
| Q17 | Music: Hodges set/rotation, default deck per mode (Power Fantasy), mashup vs crossfade; boss/seam/vista host signals | crossfade assumed; signals unwired | lane01 R2 gaps |
| Q18 | ArenaPad: Dwango5 wave count at Op9 arrival; POWER_FANTASY pad on/off; retreat/OP_ENDED semantics | placeholders; pad on in Power Fantasy (assumed) | lane03 R2 |
| Q19 | Director: 32 named elites curation, brutal coefficients feel, NG+ tier counter (≥2), genealogy+zone budget stacking | auto elite finale/branch only; coefficients untested for feel | lane02 R2 |
| Q20 | Splash/icon ©2026 Toxic Creationz holder confirm; Astra Android plan filename | placeholder / owed | R2 Q20 |
| Q25 | SVUL production-bake palette | own PLAYPAL vs quantize-to-target; frame B/rotations authoring | lane09 R2 |
| Q26 | Harness v0.3 adoption for R3 | emit live this round (trial) vs post-hoc; apply reducer gate-order fix first? | lane11 R2 |
| Q27 | Eyes MISSING_UPPER refinement | reachability-split audit (E1M2:134 info vs E1M4:693 flagged) — scope separately | lane08 R2 |

## Tier 3 — playtest / acceptance (Glenn hands-on)

- UD01 "Cold Open" pistol-start skill 4: secret, hub, ambush, finale,
  director heavy arrival.
- BLU B160V + Moto G acceptance at `db570da` after laptop bake
  (Phase A smooth, then Phase B Op1; MediaPlayer listen test,
  SNSV v14 save/kill/load, seam ride).

## Resolved since Round-2 queue (rulings applied, do not re-ask)

| Was | Ruling | Ground |
|---|---|---|
| Q1 Master dual-door | Branches canonical; Trials subordinate second listing of same 21 | Glenn default "Master pick documented placement", 18 Dec (lane04 R2 §0) |
| Q2 Branch-death scope | Branch-restart from pre-branch snapshot; false "[LOCKED] host-Op restart" label removed | lane04 R2 §0.2 |
| Q3 NR return map | Level 5 (Level 9 = Hell Mountain secret exit, collision) | lane04 R2 §0.3 |
| Q4 OGG decode | Android MediaPlayer first, sovereign Vorbis decoder later behind `StreamDeckPlayer` seam | Glenn default (lane01 R2) |
| Q5 (part) SNSV v14 | v14 landed via Director wiring; seam blob in SNSV, strict strips it. compatLevel/settings remainder → Q22 | lane02/lane10 R2 |
| Q8 Trial ledger/unlock | Trial completion does not discover; unlock campaign-complete OR all-7 discovered | lane04 R2 §0.4 |
| Q9 Nested alternates ×3 | Rejected; Bad Dream sole nested | lane04 R2 §0.5 |
| Q10 Chapter-select undiscovered | Visible "Undiscovered", sealed; standalone replay only after found | lane04 R2 §0.6 |
| Q18 (part) ArenaPad IDs | 3110/3111/3112 verified free + registered (fail-closed duplicates) | lane03 R2 |

Interpretation flag (reversible, lane04 R2): if "documented placement"
meant branches-only, flip is one config line; everything else stands.

## Explicitly NOT open (locked — do not re-ask)

BYO/import/SAF (out, 15 Dec) · UltraDooM/MegaDooM naming · Route B
clean-room · campaign order incl. Plutonia→TNT · Master placement
(14 Dec) · Director kept, brutal-but-fair profile-gated · OGG
MediaPlayer-first · D5 parked at 10823 until corpus/device move it ·
demo-sync unclaimed at 0/8 · Android untested until laptop/device
evidence (JVM green is not device proof).
