# UltraDooM — Glenn decision queue (consolidated 2026-12-18, Round 2)

> **Integrator update (Round 2 integration):** Glenn delegated defaults
> ("Wire everything, you choose defaults", 18 Dec 2026). Resolved:
> Q1–Q3 Master = documented placement (branches canonical, Trials
> subordinate, branch-restart, NR return Level 5 — lane04 decision
> record); Q4 OGG = Android MediaPlayer first, sovereign decoder
> seam later (lane01); Q7 corpus = clean oracle prototype + validator
> v2, MAP22 blocked on map22fix.wad (lane05); Director brutal-but-fair
> profile-gated (lane02); BLU smooth first, then Op1 (lane07).
> Q5/Q6/Q8–Q20 remain open as listed.

One queue for every open call found in the swarm-all lane reports +
R1 status. **Blocking** = a lane cannot wire/ship until ruled.
Defaults are what the code/prototype does today; ruling otherwise is a
config flip or doc fix in most cases. Nothing here was decided by this
lane. Sources cited per item.

## Tier 1 — blocks wiring/shipping

| # | Call | Options (default first) | Blocks | Source |
|---|---|---|---|---|
| Q1 RESOLVED (Glenn defaults) | Master Trials second door | keep dual-door / branches-only / finale-variant-only; rename trial-door vs second-door | lane08 wiring (`--strict` gate) | lane08 SPEC §6.1 |
| Q2 RESOLVED (Glenn defaults) | Branch-death scope (docs conflict) | branch-restart (prototype; Ops 09–24) vs host-Operation restart ([LOCKED] Ops 28–30 §8) — one doc is wrong | lane08 wiring; losing doc must be fixed | lane08 SPEC §6.2 |
| Q3 RESOLVED (Glenn defaults) | NR return map | Level 9 (ops sequence) vs Level 5 (chapter order); must not collide with Hell Mountain secret exit | lane08; prototype returns `null` | lane08 SPEC §6.3 |
| Q4 RESOLVED (Glenn defaults) | OGG decode for MusicDeck Deck A | pure-Kotlin Vorbis / bake-time transcode (payload bake-only) / Android MediaCodec (breaks JVM parity) | lane07 Deck A render wiring | lane07 SPEC gaps |
| Q5 | SNSV compat/settings scope (v14 shipped for director state; this question remains) | compatLevel+settings in SNSV? VANILLA_STRICT strip directorDecisions/triggers? | lane11 host wiring | lane11 REPORT gaps |
| Q6 | License + CI + signing | MPL-2.0 recommended (not applied); CI none ⇒ PR #11 unmergeable absent named no-CI exception; release unsigned | merge, any release | R1 status §4.6, INTEGRATION |
| Q7 RESOLVED (Glenn defaults) | Corpus oracle route | T0 synthetic micro-demos + reference port (laptop?) vs self-recorded Freedoom demos; who records | D5 demo-sync gate (0/8) | lane06 REPORT |

## Tier 2 — blocks tuning/content, not code structure

| # | Call | Default today | Source |
|---|---|---|---|
| Q8 | Trial ledger + unlock | trial-no-discovery vs either-door; unlock campaign-or-all7 / campaign-only / always | lane08 §6.4 |
| Q9 | Nested alternates ×3 (Paradox↔Subspace direction conflicts; Bloodsea→Mephisto; Titan Manor→Trapped) | reject (recommended) / second-chance / adopt (ends Bad Dream sole-nested) | lane08 §6.5 |
| Q10 | Chapter-select undiscovered Master levels | visible-but-sealed (prototype) vs playable standalone | lane08 §6.6 |
| Q11 | Trial-door flavour: Garrison/Geryon/Black Tower trial content, health floor, retry presentation; doors-reached = discovery? | discovery=yes; rest unspecified | lane08 §6.7 |
| Q12 | Stitch D1 computer-map secret divergence | secrets stay hidden with computer map (recommended) | lane02 PLAN §7 |
| Q13 | Stitch D2 boss-arena graft | demoted to virtual chamber vs maximal E1M7→E1M8 graft after audits | lane02 PLAN §7 |
| Q14 | Stitch D3 death-restart automap memory | reset to Op entry vs keep revealed | lane02 PLAN §7 |
| Q15 | Stitch D5 IDDT | dev-only + taint, absent in release vs sanctioned cheat | lane02 PLAN §7 |
| Q16 | Stitch D6 vista form | dummy sky/silhouette (recommended) vs real sightline | lane02 PLAN §7 |
| Q17 | Music: Hodges set/rotation, default deck per mode (Power Fantasy), mashup vs crossfade | crossfade assumed | lane07 SPEC gaps |
| Q18 | ArenaPad: Dwango5 wave count at expected arrival; thing IDs 3110–3112 allocation | RESOLVED allocated ArenaPad, 3113 SVUL; wave count still placeholder | lane03 SPEC gaps |
| Q19 | Director: 32 named elites (§6.1 proposals), restraint constants, elite graft stacking | proposals awaiting Glenn | lane04 REPORT gaps |
| Q20 | Splash/icon ©2026 Toxic Creationz holder confirm; Astra Android plan filename | placeholder / owed | R1 status §4 |

## Tier 3 — playtest / acceptance (Glenn hands-on)

- UD01 "Cold Open" pistol-start skill 4: secret, hub, ambush, finale,
  director heavy arrival. (R1 status §4.5)
- BLU B160V + Moto G acceptance at `31b1fb9` after laptop bake
  (checklist in R1 status §5, updated: bake via `scripts/bake-pack.sh`).

## Explicitly NOT open (locked — do not re-ask)

BYO/import/SAF (out, 15 Dec) · UltraDooM/MegaDooM naming · Route B
clean-room · campaign order incl. Plutonia→TNT · Master placement
(14 Dec; entrance types/Trials are the open part, Q1) · D5 parked at
10823 until corpus/device move it · demo-sync unclaimed at 0/8.
