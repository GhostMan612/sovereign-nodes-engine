#!/usr/bin/env python3
"""Lane 08 — Master Levels dual-door prototype (stdlib only, no payload).

Two distinct things were both called "dual-door" in the 16 Dec docs; this
module keeps them apart by name (audit recommendation):
  * trial_door entrance  — 4 campaign branches (Catwalk/Garrison/Geryon/
    Black Tower): way-onward door always open, Master door is a fail-soft
    trial; fail = back at the doors, health-floored.
  * second door (Trials) — Ops 28-30 anthology re-listing all 21 as
    post-campaign trials. PROPOSAL, Glenn call owed; defaults below are the
    docs' recommended options, explicitly NOT locked.

Locked (Glenn 14 Dec 2026): 21 hidden secret branches, hosts/placement,
return to next campaign map, skip-never-punishes, chapter-select
undiscovered tracking, id map lumps never edited.
"""
from __future__ import annotations
import argparse, json, sys
from collections import Counter
from dataclasses import dataclass, field
from pathlib import Path

HERE = Path(__file__).parent
LOCKED_HOSTS = {  # id -> (chapter, host_map prefix); placement locked 14 Dec
    "attack": ("doom2", "MAP02"), "the-combine": ("doom2", "MAP04"),
    "the-catwalk": ("doom2", "MAP06"), "the-fistula": ("doom2", "MAP08"),
    "subterra": ("doom2", "MAP09"), "subspace": ("doom2", "MAP11"),
    "canyon": ("doom2", "MAP13"), "the-garrison": ("doom2", "MAP14"),
    "paradox": ("doom2", "MAP17"), "virgils-lead": ("doom2", "MAP21"),
    "minos-judgement": ("doom2", "MAP22"), "nessus": ("doom2", "MAP25"),
    "geryon": ("doom2", "MAP26"), "vesperas": ("doom2", "MAP27"),
    "mephistos-maosoleum": ("doom2", "MAP28"), "bloodsea-keep": ("doom2", "MAP29"),
    "express-elevator": ("nrftl", "Level 4"), "bad-dream": ("nrftl", "inside"),
    "black-tower": ("plutonia", "MAP29"), "titan-manor": ("tnt", "MAP20"),
    "trapped-on-titan": ("tnt", "MAP27"),
}
EXPECTED_TALLY = {"built_on_wing": 9, "secret_exit": 7, "trial_door": 4, "nested": 1}
TRIAL_DOOR_IDS = {"the-catwalk", "the-garrison", "geryon", "black-tower"}
TRIAL_SECRET_DENOM = {28: 19, 29: 20, 30: 23}
DANTE = ["virgils-lead", "minos-judgement", "nessus", "geryon", "vesperas"]

# Every default = recommended proposal, awaiting Glenn. None is locked.
DEFAULT_CONFIG = {
    "trials_mode": "dual",            # dual | branches_only | trials_only
    "ledger": "trial_no_discovery",   # trial_no_discovery | either_door_credits_both
    "trial_unlock": "campaign_or_all7",  # campaign_or_all7 | campaign_only | always
    "trial_death": "map",             # map | operation
    "branch_death": "branch",         # branch | host_operation  (docs conflict, see SPEC)
    "nested_alternates": "reject",    # reject | second_chance | adopt
    "nr_return": None,                # None=unruled | "nrftl Level 9" | "nrftl Level 5"
    "chapter_order": "host",          # host (Mephisto before Bloodsea) | placement_number
    "undiscovered_playable": False,   # chapter-select: visible-but-sealed vs playable
}

def load(path=HERE / "placement.json"):
    return json.loads(Path(path).read_text())

def validate(data, config=None):
    """Return (errors, warnings). Errors = locked-rule/data violations.
    Warnings = unresolved Glenn calls / known ambiguities (gate with --strict)."""
    cfg = {**DEFAULT_CONFIG, **(config or {})}
    errs, warns = [], []
    rows = data.get("branches", [])
    ids = [r["id"] for r in rows]
    if len(rows) != 21: errs.append(f"branch count {len(rows)} != 21")
    if len(set(ids)) != len(ids): errs.append("duplicate branch id")
    if set(ids) != set(LOCKED_HOSTS):
        errs.append(f"id set != locked 21: extra={set(ids)-set(LOCKED_HOSTS)} missing={set(LOCKED_HOSTS)-set(ids)}")
    for r in rows:
        want = LOCKED_HOSTS.get(r["id"])
        if want and (r["host_chapter"] != want[0] or not r["host_map"].startswith(want[1])):
            errs.append(f"{r['id']}: host {r['host_chapter']}/{r['host_map']} != locked {want}")
        if r["host_chapter"] in ("doom1", "sigil", "sigil2", "legacy_of_rust"):
            errs.append(f"{r['id']}: forbidden host chapter {r['host_chapter']} (Doom II roster / clean finale)")
        if r["entrance"] == "trial_door":
            if r["id"] not in TRIAL_DOOR_IDS: errs.append(f"{r['id']}: trial_door not in locked-proposal four")
            if not r.get("way_onward_always_open"): errs.append(f"{r['id']}: way-onward must always be open (skip-never-punishes)")
            if r.get("trial_fail") != "back_at_doors_health_floored":
                errs.append(f"{r['id']}: trial fail must be soft (back at doors, health-floored)")
    tally = Counter(r["entrance"] for r in rows)
    if dict(tally) != EXPECTED_TALLY: errs.append(f"entrance tally {dict(tally)} != {EXPECTED_TALLY}")
    # Dante cantos in sequence, campaign order and trial order
    camp = [i for i in ids if i in DANTE]
    if camp != DANTE: errs.append(f"Dante campaign order {camp} != {DANTE}")
    by_id = {r["id"]: r for r in rows}
    trial_dante = sorted(DANTE, key=lambda i: (by_id[i]["trial_op"], by_id[i]["trial_index"])) if all(i in by_id for i in DANTE) else []
    if trial_dante != DANTE: errs.append(f"Dante trial order {trial_dante} != {DANTE} (Op29 canto reorder)")
    # Bad Dream: sole nested, inside Express
    nested = [r for r in rows if r["entrance"] == "nested"]
    if [r["id"] for r in nested] != ["bad-dream"] or nested[0].get("nested_in") != "express-elevator":
        errs.append("nested must be exactly Bad Dream inside Express Elevator")
    # Trials second door: 7+7+7, union = 21 once, secret denominators
    if cfg["trials_mode"] != "branches_only":
        for op in (28, 29, 30):
            members = [r for r in rows if r["trial_op"] == op]
            if len(members) != 7: errs.append(f"Op{op}: {len(members)} maps != 7")
            if sorted(r["trial_index"] for r in members) != list(range(1, 8)):
                errs.append(f"Op{op}: trial_index not 1..7")
            if sum(r["secrets"] for r in members) != TRIAL_SECRET_DENOM[op]:
                errs.append(f"Op{op}: secret denominator {sum(r['secrets'] for r in members)} != {TRIAL_SECRET_DENOM[op]}")
        if sorted(r["id"] for r in rows) != sorted(set(ids)):
            errs.append("trials union double-counts a map")
    # Return maps: next campaign map; NR pair is the known unruled case
    for r in rows:
        if r["return_map"] is None and cfg["nr_return"] is None:
            warns.append(f"{r['id']}: return unruled (NR Level 9 ops-sequence vs Level 5 chapter order; "
                         "must not collide with Hell Mountain native secret exit to Level 9)")
        elif r["return_map"] is None and r["host_chapter"] != "nrftl":
            errs.append(f"{r['id']}: missing return_map outside NR ambiguity")
    # Nested alternates proposal must stay unadopted unless Glenn rules + direction fixed
    for alt in data.get("nested_alternates_proposal", []):
        if alt.get("adopted") and cfg["nested_alternates"] == "reject":
            errs.append(f"nested alternate {alt['from']}->{alt['to']} adopted in data but config=reject")
        if cfg["nested_alternates"] == "adopt" and alt.get("direction_status") == "CONFLICTING_SOURCES":
            errs.append(f"nested alternate {alt['from']}->{alt['to']}: direction conflicting in sources, cannot adopt as-is")
    if cfg["nested_alternates"] != "reject":
        warns.append(f"nested_alternates={cfg['nested_alternates']}: ends Bad Dream sole-nested status; "
                     "discovery must still count branch once")
    # Config sanity / unresolved-call warnings
    valid = {"trials_mode": {"dual", "branches_only", "trials_only"},
             "ledger": {"trial_no_discovery", "either_door_credits_both"},
             "trial_unlock": {"campaign_or_all7", "campaign_only", "always"},
             "trial_death": {"map", "operation"}, "branch_death": {"branch", "host_operation"},
             "nested_alternates": {"reject", "second_chance", "adopt"},
             "chapter_order": {"host", "placement_number"}}
    for k, ok in valid.items():
        if cfg[k] not in ok: errs.append(f"config {k}={cfg[k]!r} not in {sorted(ok)}")
    if cfg["trials_mode"] == "trials_only":
        errs.append("trials_only contradicts LOCKED hidden campaign branches")
    warns.append("GLENN CALL owed: dual-door Trials keep/fold/finale-only + rename "
                 "(trial_door entrance vs second-door Trials)")
    warns.append(f"GLENN CALL owed: branch_death={cfg['branch_death']} (Ops09-24 propose branch-restart; "
                 "Ops28-30 s8 states host-Operation restart as locked — docs conflict)")
    warns.append("GLENN CALL owed: Mephisto completion = authored boss trigger, 0 exit lines in census; "
                 "bake must prove path, never invent an exit")
    if cfg["undiscovered_playable"]:
        warns.append("undiscovered_playable=True reveals/plays branches before discovery — hunter trophy semantics change")
    return errs, warns

@dataclass
class BranchRecord:
    campaign: str = "undiscovered"   # undiscovered|discovered|completed
    trial: str = "locked"            # locked|available|known|completed
    reward_paid: bool = False
    trial_door_attempts: int = 0
    deaths: int = 0

@dataclass
class DualDoorState:
    """Runtime state machine. Campaign save and trial sandbox are separate
    ledgers; trial events must never mutate campaign fields (fail-soft)."""
    data: dict = field(default_factory=load)
    config: dict = field(default_factory=lambda: dict(DEFAULT_CONFIG))
    records: dict = field(default_factory=dict)
    campaign_completed: bool = False
    host_chapters_completed: set = field(default_factory=set)
    in_branch: str | None = None
    in_trial_op: int | None = None

    def __post_init__(self):
        self.config = {**DEFAULT_CONFIG, **self.config}
        self.by_id = {r["id"]: r for r in self.data["branches"]}
        self.records = {i: BranchRecord() for i in self.by_id}
        self._refresh_trial_unlocks()

    # --- helpers ---------------------------------------------------------
    def _rec(self, bid):
        if bid not in self.by_id: raise ValueError(f"unknown branch {bid}")
        return self.records[bid]
    def hunter_ledger(self):  # 21/21 counts campaign discovery+completion only
        return sum(1 for r in self.records.values() if r.campaign == "completed")
    def discovered(self):
        return sum(1 for r in self.records.values() if r.campaign != "undiscovered")
    def _refresh_trial_unlocks(self):
        if self.config["trials_mode"] == "branches_only": return
        for op in (28, 29, 30):
            members = [r["id"] for r in self.data["branches"] if r["trial_op"] == op]
            unlocked = (self.config["trial_unlock"] == "always" or self.campaign_completed
                        or (self.config["trial_unlock"] == "campaign_or_all7"
                            and all(self.records[m].campaign != "undiscovered" for m in members)))
            if unlocked:
                for m in members:
                    if self.records[m].trial == "locked": self.records[m].trial = "available"

    # --- campaign door ---------------------------------------------------
    def reach_doors(self, bid):
        """Finding the host secret / trial doors = discovery, even if the
        trial_door attempt then fails soft."""
        r = self._rec(bid)
        if r.campaign == "undiscovered": r.campaign = "discovered"
        self._refresh_trial_unlocks(); return r.campaign

    def attempt_trial_door(self, bid, success: bool):
        row, r = self.by_id[bid], self._rec(bid)
        if row["entrance"] != "trial_door": raise ValueError(f"{bid} is not a trial_door entrance")
        self.reach_doors(bid); r.trial_door_attempts += 1
        if not success:  # fail-soft: back at doors, health-floored, way onward still open
            return {"result": "back_at_doors", "health_floored": True, "way_onward_open": True}
        self.in_branch = bid
        return {"result": "in_branch", "branch": bid}

    def enter_campaign_branch(self, bid, via_parent=None):
        row = self.by_id[bid]
        if row["entrance"] == "nested" and via_parent != row["nested_in"]:
            raise ValueError("Bad Dream campaign entry only nested inside Express Elevator")
        if row["entrance"] == "trial_door":
            raise ValueError("trial_door branches enter via attempt_trial_door")
        self.reach_doors(bid); self.in_branch = bid
        return {"result": "in_branch", "branch": bid, "pre_branch_snapshot": True}

    def complete_campaign_branch(self, bid):
        r = self._rec(bid)
        if self.in_branch != bid: raise ValueError(f"not in branch {bid}")
        self.in_branch = None; r.campaign = "completed"
        reward = not r.reward_paid; r.reward_paid = True  # cache pays once, never double
        if r.trial == "available": r.trial = "known"     # pre-marked known, trial not completed
        self._refresh_trial_unlocks()
        return {"return_map": self.by_id[bid]["return_map"] or self.config["nr_return"],
                "reward_paid_now": reward, "hunter_ledger": self.hunter_ledger()}

    def die_in_campaign_branch(self, bid):
        r = self._rec(bid); r.deaths += 1; self.in_branch = None
        return {"restart": self.config["branch_death"], "corpse": "in_branch",
                "keys_drop": False, "discovery_kept": r.campaign != "undiscovered"}

    # --- second door: Trials ---------------------------------------------
    def enter_trial_op(self, op):
        if self.config["trials_mode"] == "branches_only": raise ValueError("Trials disabled (branches_only)")
        members = [r["id"] for r in self.data["branches"] if r["trial_op"] == op]
        if any(self.records[m].trial == "locked" for m in members):
            raise ValueError(f"Op{op} locked (unlock={self.config['trial_unlock']})")
        self.in_trial_op = op
        return {"op": op, "maps": members, "sandbox": True, "campaign_snapshot_touched": False}

    def complete_trial_map(self, bid):
        r, row = self._rec(bid), self.by_id[bid]
        if self.in_trial_op != row["trial_op"]: raise ValueError(f"{bid} not in active trial Op")
        r.trial = "completed"
        if self.config["ledger"] == "either_door_credits_both" and r.campaign == "undiscovered":
            r.campaign = "discovered"  # alternative Glenn may pick; default never does this
        return {"trial": "completed", "campaign": r.campaign, "hunter_ledger": self.hunter_ledger(),
                "reward_paid": r.reward_paid}  # trials pay honours only, never campaign cache

    def die_or_abandon_trial(self, bid=None):
        """Fail-soft: sealed sandbox. Campaign fields are not touched."""
        if bid: self._rec(bid).deaths += 1
        return {"restart": self.config["trial_death"], "campaign_touched": False,
                "corpse": "in_trial_map", "keys_drop": False}

    # --- chapter select ----------------------------------------------------
    def chapter_select_entry(self, bid):
        row, r = self.by_id[bid], self._rec(bid)
        visible = (r.campaign != "undiscovered"
                   or row["host_chapter"] in self.host_chapters_completed)
        playable = r.campaign != "undiscovered" or self.config["undiscovered_playable"]
        return {"label": row["name"] if r.campaign != "undiscovered" else "Undiscovered",
                "visible": visible, "playable_standalone": bool(visible and playable)}

def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--data", default=str(HERE / "placement.json"))
    ap.add_argument("--strict", action="store_true", help="unresolved Glenn calls fail (pre-wiring gate)")
    ap.add_argument("--config", default="{}", help="JSON config overrides")
    a = ap.parse_args(argv)
    errs, warns = validate(load(a.data), json.loads(a.config))
    for w in warns: print(f"WARN  {w}")
    for e in errs: print(f"ERROR {e}")
    ok = not errs and not (a.strict and warns)
    print(f"{'PASS' if ok else 'FAIL'}: {len(errs)} errors, {len(warns)} warnings"
          f"{' (strict)' if a.strict else ''} — 21 branches, tally 9/7/4/1, Trials 7+7+7")
    return 0 if ok else 1

if __name__ == "__main__":
    sys.exit(main())
