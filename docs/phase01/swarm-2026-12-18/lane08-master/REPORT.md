# Lane 08 report — Master Levels dual-door

Done, isolated in this folder. No main/repo edit, no payload, no push.

- `placement.json` — 21 branches transcribed from locked placement (14 Dec)
  + audit/Ops28–30 (16 Dec): host, entrance type, return, trial Op/index,
  secrets. Discovery order (Mephisto before Bloodsea).
- `dual_door.py` — validator + runtime state machine (stdlib only).
  Validator: **PASS, 0 errors, 5 warnings**; `--strict` FAILs by design
  until Glenn rules (pre-wiring gate). Checks 21-once, locked hosts,
  tally 9 wing/7 secret-exit/4 trial-door/1 nested, Dante order both
  doors, Trials 7+7+7 + secret denominators 19/20/23, way-onward-always-
  open, forbidden hosts, nested-alternate direction conflict.
- `test_dual_door.py` — **16/16 pass**: trial-door fail-soft keeps
  discovery, reward pays once, Bad Dream nested-only, trial completion
  never discovers/pays, all-7 unlock, trial death sealed sandbox,
  chapter-select undiscovered sealed, branch-death as config.
- `SPEC.md` — full spec. Key move: rename the collision — **trial-door
  entrance** (×4: Catwalk/Garrison/Geryon/Black Tower) vs **second door /
  Trials** (Ops 28–30, all 21). All Glenn calls are config flips in the
  prototype, defaults = docs' recommendations, none treated as locked.

## Glenn calls owed (consolidated, detail SPEC §6)
1. Trials keep dual / branches-only / finale-only + rename approval.
2. **Branch death docs conflict:** Ops09–24 propose branch-restart;
   Ops28–30 §8 claims host-Op restart [LOCKED]. Rule + fix losing doc.
3. NR return Level 9 vs Level 5 (+ native secret-exit collision).
4. Ledger (trial-no-discovery?) + trial unlock rule.
5. Nested alternates ×3: reject / second-chance / adopt.
6. Chapter-select undiscovered sealed vs playable.
7. Trial content for Garrison/Geryon/Black Tower (only Catwalk specified),
   health-floor value, discovery-on-reaching-doors.
8. Mephisto boss-trigger completion proof (laptop/bake, 0 exit lines).

Untested: anything engine/device/bake — lane is spec+prototype only, by
assignment. Next step after Glenn rules: port validator as bake gate with
`--strict`, generate registry data from `placement.json` shape, run
Ops28–30 §11 dual-door acceptance walks.
