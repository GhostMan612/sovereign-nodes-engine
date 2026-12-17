# Master Levels Placement Audit — UltraDooM Campaign

Date: 2026-12-16. Aggregate/design audit only. No push, no map geometry,
no official assets. Sources: locked placement
`master-levels-hidden-placement-2026-12-14.md` (LOCKED Glenn 14 Dec 2026
00:12 CST), `SEAM-ATLAS-FINAL.csv` rows M01–M21, final census
`OFFICIAL-196-FINAL.csv`, Operations Master Plan / ops v2 (30 Operations),
level-design grammar CT-07…CT-09/CT-13. No separate "community teleporter"
doc was found in the teardown/goal files searched — that item is audited
below as a non-collision criterion and flagged unverified-source.

## Verdict

**PASS with Glenn calls open.** All 21 Master Levels placed exactly once
in the locked campaign scatter, **zero host deviations** across placement,
seam atlas (M01–M21, every row "host locked 14 Dec, reconciled no
deviation"), and census (21 Master branch rows, each name once; host
annotations on the 20 campaign hosts + Bad Dream nested). Entrance types
tally exactly: **built-on-wing 9 · secret-exit 7 · dual-door 4 · nested 1**
(Bad Dream). All 21 seam rows are verdict `virtual`, hard-fail rule
"hidden Master branch must stay secret/optional/returnable."

Two ordering notes, not deviations: (1) placement numbering lists
Bloodsea Keep #15 / Mephisto's Maosoleum #16, but discovery order is
Mephisto (host MAP28) before Bloodsea (host MAP29) — seam atlas M15/M16
already orders them by discovery; chapter-select should list by host
order. (2) Ops 28–30 Trials re-list the same 21 as an anthology second
door (7+7+7, union = 21, no duplicates, none missing) — that is a second
*listing*, not a second campaign placement; see dual-door section.

## Table — 21 rows (host / entrance / return / reward)

Return = next campaign map after host (locked rule 1); branch exit never
re-enters the host mid-map. Reward class is bounded for every row:
ammo/health cache + early-weapon access on return + lore/sigil credit,
Director budget accounts for detour gains, nothing essential branch-locked
(CT-09). Annex rows additionally re-arm to expected loadout so the branch
is pistol-start viable (CT-07).

| # | Master Level | Author | Host | Entrance | Return | Reward |
|---|---|---|---|---|---|---|
| 1 | Attack | Tim Willits | D2 MAP02 Underhalls | secret-exit | MAP03 | cache/early weapon; teaches branches exist |
| 2 | The Combine | Christen Klie | D2 MAP04 The Focus | built-on-wing | MAP05 | cache/early weapon; annex re-arm |
| 3 | The Catwalk | Christen Klie | D2 MAP06 The Crusher | dual-door | MAP07 | cache/early weapon; trial fails soft |
| 4 | The Fistula | Christen Klie | D2 MAP08 Tricks and Traps | secret-exit | MAP09 | cache/early weapon |
| 5 | Subterra | Tom Mustaine | D2 MAP09 The Pit | built-on-wing | MAP10 | cache/early weapon; annex re-arm |
| 6 | Subspace | Tom Mustaine | D2 MAP11 Circle of Death | built-on-wing | MAP12 | cache/early weapon; annex re-arm |
| 7 | Canyon | Tim Willits | D2 MAP13 Downtown | built-on-wing | MAP14 | cache/early weapon; annex re-arm |
| 8 | The Garrison | Christen Klie | D2 MAP14 The Inmost Dens | dual-door | MAP15 | cache/early weapon; trial fails soft |
| 9 | Paradox | Tom Mustaine | D2 MAP17 Tenements | secret-exit | MAP18 | cache/early weapon |
| 10 | Virgil's Lead (Canto 3) | Dr. Sleep | D2 MAP21 Nirvana | built-on-wing | MAP22 | cache/early weapon; Dante stair annex |
| 11 | Minos' Judgement (Canto 4) | Dr. Sleep | D2 MAP22 The Catacombs | secret-exit | MAP23 | cache/early weapon |
| 12 | Nessus (Canto 5) | Dr. Sleep | D2 MAP25 Bloodfalls | built-on-wing | MAP26 | cache/early weapon; annex re-arm |
| 13 | Geryon (Canto 6) | Dr. Sleep | D2 MAP26 The Abandoned Mines | dual-door | MAP27 | cache/early weapon; trial fails soft |
| 14 | Vesperas (Canto 7) | Dr. Sleep | D2 MAP27 Monster Condo | secret-exit | MAP28 | cache/early weapon |
| 15 | Mephisto's Maosoleum | Sverre Kvernmo | D2 MAP28 The Spirit World | secret-exit | MAP29 | cache/early weapon; Icon foreshadow pre-MAP30 |
| 16 | Bloodsea Keep | Sverre Kvernmo | D2 MAP29 The Living End | built-on-wing | MAP30 | cache/early weapon; annex re-arm |
| 17 | The Express Elevator to Hell | Sverre Kvernmo | NR Level 4 Hell Mountain | built-on-wing | next NR campaign map* | cache/early weapon; elevator-fiction annex |
| 18 | Bad Dream | Sverre Kvernmo | inside Express Elevator | nested-secret-in-Master | Express Elevator exit → next NR map* | cache/lore; secret-inside-secret trophy credit |
| 19 | Black Tower | Sverre Kvernmo | PL MAP29 The Odyssey of Noises | dual-door | PL MAP30 | cache/early weapon; hardest branch, trial fails soft |
| 20 | Titan Manor | Jim Flynn | TN MAP20 Central Processing | built-on-wing | TN MAP21 | cache/early weapon; annex re-arm |
| 21 | Trapped on Titan | Jim Flynn | TN MAP27 Mount Pain | secret-exit | TN MAP28 | cache/early weapon; last hidden level |

\* NR return ambiguity flagged: Hell Mountain also carries the native
secret exit to Level 9 (census), and ops v2 sequences NR 03–04, 09*, 05–08.
The Master overlay must not overwrite/collide with that native secret
exit, and "next campaign map" (Level 9 in ops sequence vs Level 5 in
chapter order) needs one explicit ruling before implementation. Same
ruling covers Bad Dream's return.

Entrance tally check: built-on-wing = Combine, Subterra, Subspace,
Canyon, Virgil, Nessus, Bloodsea, Express Elevator, Titan Manor (9);
secret-exit = Attack, Fistula, Paradox, Minos, Vesperas, Mephisto,
Trapped (7); dual-door = Catwalk, Garrison, Geryon, Black Tower (4);
nested = Bad Dream (1). 9+7+4+1 = 21. ✔

## Hosts, author series, difficulty/theme rationale

- **Scatter:** Doom II Earth 9 (MAP02–17) → Doom II Hell 7 (MAP21–29) →
  No Rest 2 (incl. nested) → Plutonia 1 → TNT 2. None in E1–SIGIL II
  (Doom II roster/economy: super shotgun, Arch-viles, Revenants — AP-08
  era leakage), none in Legacy of Rust (finale stays clean). Roughly one
  branch every 3–5 maps in Doom II, thinning later as chapters harden.
- **Author series kept together:** Dr. Sleep's Dante cantos 3–7 in
  sequence MAP21→22→25→26→27 (Virgil→Minos→Nessus→Geryon→Vesperas);
  Klie ×4 (Combine/Catwalk/Fistula/Garrison, early-mid Doom II);
  Mustaine ×3 (Subterra/Subspace/Paradox, dimensional-weird thread);
  Willits ×2 (Attack opener, Canyon); Kvernmo ×5 (Mephisto/Bloodsea,
  Express/Bad Dream TEETH pair kept nested as shipped, Black Tower);
  Flynn Titan pair ×2 closing in TNT (Io/Jupiter vs Titan/Saturn noted
  for intermission). 4+3+2+5+5+2 = 21, six authors, 20 WADs/21 levels
  (TEETH holds Bad Dream). ✔
- **Theme first, difficulty second:** host rhymes hold throughout
  (Catwalk/Crusher platforms, Subterra under The Pit, Nessus river of
  blood/Bloodfalls, Express Elevator/Hell Mountain, Black Tower over
  Odyssey of Noises). Difficulty: Attack/Combine/Catwalk survivable on
  early Doom II arsenal; Fistula tiny-nasty puzzle-box early but short;
  Black Tower (biggest/hardest) late in hardest chapter; Bad Dream
  endgame-grade nested where only hunters reach it. Director intensity
  applies inside branches in Continuous mode; annex re-arm keeps every
  branch pistol-start completable (CT-07 test).

## Nested alternate entrances ×3 — PROPOSAL, Glenn call (not adopted)

Proposed second entrances inside sibling Masters: Paradox↔Subspace,
Mephisto←Bloodsea Keep, Trapped on Titan←Titan Manor. Audit findings:

1. **Direction inconsistency:** ops plan writes Paradox←Subspace; seam
   notes say both "Subspace: alternate nested from Paradox" and
   "Paradox: alternate nested from Subspace." Direction must be fixed
   before any adoption — Subspace (host MAP11) → Paradox pulls a
   MAP17-grade branch six maps early; Paradox → Subspace delays an
   earlier branch. Neither is neutral.
2. **Timing asymmetry:** Bloodsea (MAP29) → Mephisto is *after*
   Mephisto's primary host (MAP28) — useless as shortcut, only a
   second-chance door; Titan Manor (TN MAP20) → Trapped (TN MAP27)
   pulls the last hidden level seven maps early.
3. **Uniqueness cost:** adopting any of the three ends Bad Dream's
   status as the sole nested secret-in-Master, and breaks
   exactly-one-entrance-per-branch (tracking must still count the branch
   once; discovery credit via either door).
4. **Recommendation:** reject, or adopt only as second-chance doors that
   arm after the primary host chapter is passed, preserving discovery
   order, difficulty curve, and 21/21 semantics. **Glenn call** (already
   queued as ops-plan Glenn call #2).

## Dual-door: entrance type vs Trials relation

Terminology collision flagged: "dual-door" names two different things.
(a) **Entrance type (4):** Catwalk, Garrison, Geryon, Black Tower —
way onward always open, trial door beside it, trial fails soft
(health-floored, back at the doors, CT-07/AP-13). (b) **Trials second
door:** Ops 28–30 (Titan/Circles/Bad Dream, 7 each) re-list all 21 as
post-campaign anthology/chapter-select trials while Campaign keeps the
hidden branches at locked hosts. Audit: Trials union = 21 exactly once
(verified against table above); they do not move any host and do not
count as campaign placements. Keep/fold/finale-variant-only is a
**Glenn call**; if kept, rename one usage (e.g. entrance = "trial-door",
Trials = "second door") so specs/tests can't conflate them. Black Tower
is both a dual-door entrance and Op 29 finale — consistent, noted.

## Community teleporter non-collision

No community-teleporter doc found in searched sources (flagged above);
audit criterion stands regardless: Master entrances are secret-area
overlays / annex wings / trial-doors / one nested secret — **none is a
teleporter pad**, so a community/megawad teleporter language must not
reuse the Master discovery marks (below) and Master secrets must not be
signalled with teleporter/evil-eye language (SIGIL's motif). The only
teleporter permitted in branch grammar is a keyless way-back
lift/teleporter so no branch is one-way (CT-07/AP-13) — return plumbing,
never the discovery signal. Any future community content hangs off the
same branch machinery only by Glenn ruling; campaign denominators stay
196/196 with branches 21/21 tracked separately (CT-13).

## Discovery: Whisper → Sigil → Scar

Per CT-08, no HUD markers, no tutorial popups (AP-09): **Whisper**
(texture a shade off, sound through grate, automap won't close) →
**Sigil** (consistent Master mark in the host secret area, learned by
~MAP08) → **Scar** (visible mark for backtrackers). Attack at MAP02 is
the teaching branch — gentle, early, findable with zero popups
(playtest criterion, assumed until tested). Classic Seam toggle strips
annexes/trials to pure secret exits. Secret-exit overlays sit in
existing secret areas; id map lumps never edited.

## Skip-never-punishes, rewards, chapter-select tracking

- **Skip-never-punishes (CT-09):** 0-of-21 finishes the same campaign;
  nothing essential (key/weapon/ammo required to finish) is
  branch-locked (AP-11/AP-15); economy audit must pass with all
  branches skipped (pistol-start viable per mission) and with all taken
  (power bucket rises at most one band — assumed bound, telemetry to
  confirm). Branch death scope (restart branch vs host Operation) is
  still a Glenn call; grammar warns host-Operation restart means
  "nobody enters" (AP-13).
- **Rewards:** cache + early weapon + lore on return, bounded above;
  Director budget accounts for detour gains so branches are a reward,
  not a difficulty bypass.
- **Chapter select / 21/21:** branches listed under host chapter as
  "Undiscovered" until found in campaign (unlock after host chapter),
  then replayable standalone; completion tracks branches separately —
  21/21 is the hunter's trophy, kill/secret/item denominators remain
  the authored missions' (CT-13). Trials Ops 28–30, if kept, are the
  anthology surface for the same tracking, not a second counter.

## Open Glenn calls (consolidated)

1. Nested alternate entrances ×3: reject / second-chance-only / adopt
   (fix Paradox↔Subspace direction first).
2. Dual-door Trials (Ops 28–30): keep / fold / finale-variant-only;
   rename to end the dual-door terminology collision.
3. NR return ruling: next-map after Hell Mountain (Level 9 ops sequence
   vs Level 5) + native secret-exit non-collision; covers Bad Dream.
4. Master-branch death scope: restart branch vs host Operation.
5. Chapter-select listing order: host/discovery order (Mephisto before
   Bloodsea) recommended over placement numbering.

## Evidence labels

Verified: 21/21 exactly-once across placement/seam-atlas/census, zero
host deviations, entrance tally 9/7/4/1, Trials union 21, author counts.
Assumed: reward bound (one power band), Attack findability criterion,
return-map rule applied per host. Unverified-source: community
teleporter doc (not found); NR return target pending ruling #3.
