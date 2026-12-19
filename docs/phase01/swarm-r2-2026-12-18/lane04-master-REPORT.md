# Lane 04 (R2) — Master dual-door conflict: DECISION RECORD + resolution patch

18 Dec 2026. Base PR #11 `31b1fb9` (per assignment; repo read-only, not
touched). Round-1 source: `~/workspace/swarm-all-2026-12-18/lane08-master/`
(REPORT/SPEC/`dual_door.py`/`placement.json`). No BYO/payload, no Drive/git.

## 0. Decision (Glenn default, relayed 18 Dec 2026)

> **"Master pick documented placement."**

Applied as: where docs conflict, the **locked placement doc wins**
(`~/workspace/goals/sovereign-nodes-engine-reconciliation/files/master-levels-hidden-placement-2026-12-14.md`,
LOCKED Glenn 14 Dec 2026 00:12 CST), then the majority documented proposal.
Resolved, not merely optioned:

| # | Conflict | DECISION | Ground |
|---|---|---|---|
| 1 | Dual-door Trials vs branches | **Branches canonical; Trials Ops28–30 kept only as subordinate second listing** of the same 21 (7+7+7), never a chapter/second placement; rename trial-door (×4 entrances) vs second-door/Trials stands | Placement rule 1: "secret branches, not a chapter"; audit: Trials = second *listing*, not placement (`MASTER-PLACEMENT-AUDIT.md:27-30`) |
| 2 | Branch death scope | **Branch-restart** from pre-branch snapshot. Ops28–30 §8 "[LOCKED] host-Operation restart" label was false and loses; locked Op-restart governs ordinary campaign maps, branches are the exception | OPS09-14 §0.4:180-183 ("else nobody sane enters"); OPS15-19 §5.1:423-425; OPS20-24 §6:335-336; audit open call :174-175,195; placement rule 4 skip-never-punishes |
| 3 | NR return (Express/Bad Dream) | **Level 5** (next campaign map). Level 9 rejected: it is Hell Mountain's native secret exit, collision | Placement rule 1; OPS09-14:988 "Return → NR5 approach"; audit :64-69 |
| 4 | Ledger / unlock | Trial completion **does not discover** (hunter 21/21 = campaign door only); unlock campaign-complete OR all-7 discovered | OPS28-30 §2 ledger table + §12.3-12.4 recommended; placement chapter-select note |
| 5 | Nested alternates ×3 | **Rejected.** Bad Dream sole nested secret, as shipped | Placement #18 "exactly as shipped"; audit :103-125 (direction conflicts, timing asymmetry) |
| 6 | Chapter-select undiscovered | **Visible "Undiscovered", sealed**; replayable standalone only after found in campaign | Placement design notes: "listed … as Undiscovered until found; then replayable standalone" |
| 7 | Chapter order | **Host/discovery order** (Mephisto MAP28 before Bloodsea MAP29), not placement table numbering (#15/#16) | Placement #16 note: hosted MAP28 "so it is found before MAP30; table order vs discovery order noted"; audit :22-27 |
| 8 | Trial-door flavour ×3, health floor | **Not decided by this default** (no documented placement to pick); remains design work, Catwalk specified only. Does not block wiring gate | Lane08 SPEC §6.7 |
| 9 | Mephisto completion | **Bake proof still owed** (0 exit lines, authored boss trigger; never invent exit). Factual gate, not a Glenn call | OPS28-30:95, §10, §12.12 |

Interpretation note (flagged, reversible): "documented placement" was read
as placement-doc-wins, **not** branches-only/finale-only — Trials survive
because the audit documents them as a listing that moves no host and
double-counts nothing. If Glenn meant branches-only, flip is one line:
`DECISION["trials_mode"]="branches_only"` + revert OPS28-30 header status;
validator/tests already support the mode. Everything else above stands
either way.

## 1. Validator defect found + fixed (verified by running, round-1 code)

Round-1 `dual_door.py` appended three warnings **unconditionally**
(Trials keep/fold, branch-death, Mephisto; old lines 130-136): no config
could clear them, so `--strict` could **never** pass — verified:
full config incl. `nr_return` set → `FAIL: 0 errors, 3 warnings (strict)`.
Conversely ledger/unlock/chapter-select emitted no warning (false-green
risk). SPEC §5's "strict passes once Glenn rules" was therefore untrue.

Fix in patch: `DECISION` manifest in `dual_door.py`; deviation from any
decided value = **error**; `--strict` = decision gate (now passable);
new `--strict-bake` additionally fails on Mephisto bake proof (kept
honest, not papered over). `nr_return` default `None` → `"nrftl Level 5"`.

Verified on patched fresh copy (this lane, 18 Dec):
`dual_door.py` PASS 0/0 · `--strict` PASS 0/0 · `--strict-bake` FAIL
1 warning (Mephisto, by design) · `unittest` **17/17** (16 round-1 +
deviation-from-decision test; NR/Bad-Dream tests updated to Level 5).

## 2. Options considered (superseded by §0; consequences if Glenn flips)

- **Branch death B host-Operation restart:** one uniform death rule, but
  entering an optional branch risks replaying up to an 8-map Operation
  (Black Tower/Op19, Titan/Op23) — audit grammar: "nobody enters";
  guts skip-never-punishes in practice. **C hybrid by mode** (branch in
  Arcade, Op in Classic/Ironman): defensible, more state/test surface;
  not documented anywhere, so default rejected it.
- **Trials branches-only:** purest placement-doc reading, deletes
  Ops28–30 anthology + trial ledger/unlock machinery; **finale-only:**
  was not even encodable in round-1 config. **Trials-only:** contradicts
  locked placement, validator already errors.
- **NR Level 9:** matches ops-v2 sequence but collides with native
  secret exit and skips NR 05–08 approach; rejected.
- **Either-door ledger / always-unlock / playable-undiscovered /
  adopt nested alternates:** each guts the hunt or Bad Dream's sole-nested
  status; rejected per documented recommendations.

## 3. Patch: `master-resolution.patch` (220 lines, applies `-p1` from `~/workspace/`)

Verified: `patch -p1` clean on fresh copies of all five files, then
strict PASS + 17/17 (above). Exact changes:

1. `ultradoom-operations-full/ops28-30/OPS28-30.md` §8 — false
   "[LOCKED — Glenn] host-Operation restart" replaced with decision
   blockquote + branch-restart rule; Trials subordinate-listing note.
2. `ultradoom-operations-full/master-audit/MASTER-PLACEMENT-AUDIT.md`
   open-call #4 — marked DECIDED branch-restart, cross-ref this report.
3. `swarm-all-2026-12-18/lane08-master/SPEC.md` §5 — decision summary,
   strict/strict-bake semantics, round-1 defect noted.
4. `swarm-all-2026-12-18/lane08-master/dual_door.py` — DECISION manifest
   + enforcement, NR Level 5 default, `--strict-bake`.
5. `swarm-all-2026-12-18/lane08-master/test_dual_door.py` — decision-gate,
   deviation, NR Level 5 tests (17 total).

Not in patch (integrator/Glenn, exact follow-ups): OPS28-30 §12 calls
1/3/4/5 header status → decided (text already recommends the chosen
options, so no contradiction remains); trial-door flavour ×3 design;
Mephisto bake proof on laptop; port validator as bake gate with
`--strict-bake` once proof exists. Repo/PR #11 untouched by this lane.
