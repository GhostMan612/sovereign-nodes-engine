# Lane 08 — Master Levels dual-door: spec + prototype

18 Dec 2026. Isolated lane; no main/repo edit, no map payload. Sources:
locked placement 14 Dec 2026, Master placement audit + Ops 28–30 design
16 Dec 2026 (paths in `placement.json`). Labels: **[LOCKED]** = Glenn
14 Dec; **[proposal]** = 16 Dec docs, Glenn call owed; defaults in code are
the docs' recommendations, never silently promoted to locked.

## 0. Terminology fix (do this first)

"Dual-door" names two different mechanisms. This lane renames them so specs
and tests cannot conflate them (audit recommendation, itself a Glenn call):

| New name | Old name | Scope |
|---|---|---|
| **trial-door entrance** | dual-door (entrance type D) | 4 campaign branches: Catwalk (D2 MAP06), Garrison (MAP14), Geryon (MAP26), Black Tower (PL MAP29) |
| **second door / Trials** | dual-door Trials, Ops 28–30 | All 21 re-listed as post-campaign anthology, 7+7+7 |

## 1. Locked substrate [LOCKED 14 Dec]

21 Master Levels = hidden secret branches, not a chapter; hosts Doom II →
NRFTL → Plutonia → TNT (none E1–SIGIL II, none Legacy of Rust); secret-exit
overlay as campaign data in existing secret areas, id map lumps never
edited; branch exit returns to next campaign map; skipping never punishes,
nothing essential branch-locked; undiscovered branches unlock in chapter
select after host chapter marked "Undiscovered"; 21/21 tracked separately
from campaign denominators. Dante cantos 3–7 in sequence; Bad Dream nested
inside Express Elevator (sole secret-in-secret); author series together.
Entrance tally [proposal, audit-verified]: built-on-wing 9 · secret-exit 7 ·
trial-door 4 · nested 1 = 21. Data: `placement.json`, discovery order
(Mephisto MAP28 before Bloodsea MAP29 — placement numbering had them
swapped; chapter select should list host order [proposal]).

## 2. Trial-door entrance (×4) [proposal]

At the host secret: two doors. **Way-onward door always open** — the trial
can never gate campaign progress. Master door = authored trial
(platforming/height for Catwalk; per-host variant for the other three —
only Catwalk's trial flavour is specified in the docs, see Gaps).
Fail is soft: player returned to the doors, health-floored, discovery kept,
retry unlimited, no toll/lives cost. Success = normal branch entry
(pre-branch snapshot, keys reset in/out, return to next campaign map,
cache reward once). State: `reach_doors → discovered`;
`attempt_trial_door(success=False) → back_at_doors`; attempts counted for
telemetry only, never a lockout.

## 3. Second door: Trials Ops 28–30 [proposal — the Glenn call]

Same 21 baked maps, two entry paths, counted once in the 196. Op28 Titan /
Op29 Circles (Dante canto order restored vs v2 scramble) / Op30 Bad Dream,
7 each, secret denominators 19/20/23. Virtual sigil-gate seams only.
**Fail-soft sandbox:** trial death/abandon/quit touches no campaign save,
corpse, toll, or lives; death restarts current trial map [proposal] with
in-map corpse, keys never drop, Bad Dream corpse abandonable (no softlock
on zero-sustain map). Express→Bad Dream nested secret survives both doors;
credited once. Entry loadout standard-issue [proposal], BFG never issued.

### Ledgers (no double-count contract)
- Campaign completion (175/Ops 1–27): host exits only; Master maps never credit it.
- Hunter trophy 21/21: campaign-door discovery+completion only; **trial
  completion does not discover** [proposal; alternative either-door-credits].
- Trial record: per-Op completion/time/secrets/deaths, trial door only.
  Campaign completion pre-marks trial map "known", does not complete the Op.
- Rewards: cache/early-weapon pays once, campaign return only; trials pay
  honours only, nothing injects into a campaign save.
- Unlock [proposal]: campaign completion OR all-7 of that Op discovered.

## 4. State machine (prototype: `dual_door.py`)

Per branch: `campaign ∈ {undiscovered, discovered, completed}`,
`trial ∈ {locked, available, known, completed}`, `reward_paid` latch,
attempt/death counters. Guards enforced + tested: trial events never mutate
campaign fields (default ledger); reward pays exactly once; Bad Dream
campaign entry only via Express; trial-door branches cannot bypass the
trial; chapter-select undiscovered = visible after host chapter, sealed
(not playable) until found [proposal — docs ambiguous, see Gaps]; branch
death scope and all §5 calls are **config**, not hardcoded, so Glenn's
ruling is a config flip, not a rewrite.

## 5. Validator (`python3 dual_door.py [--strict]`)

Errors (locked/data violations): count≠21, duplicate/missing id, host
deviation from locked placement, forbidden host chapter, entrance tally
≠9/7/4/1, trial-door without always-open way-onward or soft fail, Dante
order broken (campaign or trial), nested ≠ Bad-Dream-in-Express, Trials
≠7+7+7 / index≠1..7 / secret denominators ≠19/20/23, trials-only mode,
adopting nested alternates with conflicting direction.
Warnings (unresolved Glenn calls): NR return unruled ×2, Trials keep/fold,
branch-death conflict, Mephisto completion proof. `--strict` turns warnings
into failure = the pre-wiring gate: **do not wire into engine until strict
passes**, i.e. until Glenn rules.

Verified 18 Dec: default PASS (0 errors, 5 warnings); `--strict` FAIL as
designed; 16/16 unit tests pass (`python3 -m unittest test_dual_door`).

## 6. Gaps / decisions owed (Glenn)

1. **Trials second door:** keep dual / branches-only / finale-variant-only;
   approve rename trial-door vs second-door.
2. **Branch death scope — docs conflict:** Ops 09–24 propose branch-restart
   ("else nobody enters"); Ops 28–30 §8 states host-Operation restart as
   [LOCKED]. One of these is wrong on paper; needs Glenn ruling, then fix
   the losing doc. Prototype defaults branch-restart.
3. **NR return:** Express/Bad Dream return to Level 9 (ops sequence) or
   Level 5 (chapter order)? Must not collide with Hell Mountain's native
   secret exit to Level 9. Prototype returns `null`, never invents.
4. **Ledger + unlock:** trial-no-discovery vs either-door; unlock
   campaign-or-all7 vs campaign-only vs always.
5. **Nested alternates ×3** (Paradox↔Subspace direction conflicts in
   sources; Bloodsea→Mephisto after primary host; Titan Manor→Trapped
   pulls 7 maps early): reject (recommended) / second-chance-only / adopt.
   Adopting ends Bad Dream's sole-nested status.
6. **Chapter-select undiscovered:** visible-but-sealed (prototype) vs
   playable standalone after host chapter (one audit sentence reads that
   way; it would gut the hunt). Confirm sealed.
7. **Trial-door flavour ×3:** only Catwalk's trial (height/platforming) is
   specified; Garrison/Geryon/Black Tower trial content, health floor
   value, and retry presentation are unspecified. Also: does reaching the
   doors alone count as discovery if player never attempts? (Prototype:
   yes.)
8. **Mephisto completion:** 0 exit lines in census, authored boss trigger;
   bake/laptop must prove completion path before Op29 wiring; never invent
   an exit. Untested here (no payload in lane, by design).
9. Shared campaign calls (not lane-owned): trial loadout, director
   restraint constants, elites, music/Hodges set, community pads in trials,
   mode naming/lives/toll, license/CI, device proof (BLU/Moto), DOOM2.WAD
   bake dependency fail-closed.

## 7. Wiring sketch (after Glenn rules, not done here)

Registry data (UMAPINFO branch records + TRIALSEQ) generated from
`placement.json` shape; engine state = §4 machine persisted per profile;
validator ported as bake-time gate (`--strict` semantics); acceptance =
Ops 28–30 §11 dual-door walks (campaign MAP02→Attack→MAP03 cache-once,
trial Op28 hunter-ledger-unchanged, Express→Bad Dream both doors,
fail-soft byte-identical campaign save).
