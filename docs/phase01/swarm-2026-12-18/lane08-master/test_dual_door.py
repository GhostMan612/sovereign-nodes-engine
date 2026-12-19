#!/usr/bin/env python3
"""Stdlib unittest: python3 -m unittest test_dual_door -v"""
import copy, unittest
from dual_door import DualDoorState, load, validate

class Validator(unittest.TestCase):
    def setUp(self): self.data = load()
    def test_locked_placement_passes_with_glenn_warnings(self):
        errs, warns = validate(self.data)
        self.assertEqual(errs, []); self.assertTrue(any("GLENN CALL" in w for w in warns))
        self.assertTrue(any("return unruled" in w for w in warns))  # NR pair
    def test_host_deviation_fails(self):
        d = copy.deepcopy(self.data); d["branches"][0]["host_map"] = "MAP03 The Gantlet"
        self.assertTrue(validate(d)[0])
    def test_duplicate_and_missing_fail(self):
        d = copy.deepcopy(self.data); d["branches"][1]["id"] = "attack"
        self.assertTrue(validate(d)[0])
    def test_trial_door_way_onward_must_stay_open(self):
        d = copy.deepcopy(self.data)
        next(r for r in d["branches"] if r["id"] == "the-catwalk")["way_onward_always_open"] = False
        self.assertTrue(any("way-onward" in e for e in validate(d)[0]))
    def test_legacy_host_forbidden(self):
        d = copy.deepcopy(self.data); d["branches"][0]["host_chapter"] = "legacy_of_rust"
        self.assertTrue(validate(d)[0])
    def test_trials_only_contradicts_lock(self):
        self.assertTrue(validate(self.data, {"trials_mode": "trials_only"})[0])
    def test_adopt_nested_with_conflicting_direction_fails(self):
        self.assertTrue(validate(self.data, {"nested_alternates": "adopt"})[0])
    def test_nr_return_ruling_clears_nr_warnings(self):
        _, warns = validate(self.data, {"nr_return": "nrftl Level 9"})
        self.assertFalse(any("return unruled" in w for w in warns))

class StateMachine(unittest.TestCase):
    def test_trial_door_fail_soft_keeps_discovery_and_way_onward(self):
        s = DualDoorState()
        out = s.attempt_trial_door("the-catwalk", success=False)
        self.assertEqual(out, {"result": "back_at_doors", "health_floored": True, "way_onward_open": True})
        self.assertEqual(s.records["the-catwalk"].campaign, "discovered")
        self.assertEqual(s.hunter_ledger(), 0)
    def test_campaign_completion_pays_reward_once(self):
        s = DualDoorState(); s.enter_campaign_branch("attack")
        self.assertTrue(s.complete_campaign_branch("attack")["reward_paid_now"])
        s.enter_campaign_branch("attack")
        self.assertFalse(s.complete_campaign_branch("attack")["reward_paid_now"])
        self.assertEqual(s.hunter_ledger(), 1)
    def test_bad_dream_only_nested_in_campaign(self):
        s = DualDoorState()
        with self.assertRaises(ValueError): s.enter_campaign_branch("bad-dream")
        s.enter_campaign_branch("bad-dream", via_parent="express-elevator")
        self.assertIsNone(s.complete_campaign_branch("bad-dream")["return_map"])  # NR unruled, not invented
    def test_trial_completion_never_discovers_or_pays(self):
        s = DualDoorState(config={"trial_unlock": "always"})
        s.enter_trial_op(28); out = s.complete_trial_map("attack")
        self.assertEqual(out["campaign"], "undiscovered")
        self.assertEqual((out["hunter_ledger"], out["reward_paid"]), (0, False))
    def test_trial_unlock_all7_discovered(self):
        s = DualDoorState()
        with self.assertRaises(ValueError): s.enter_trial_op(28)
        for r in s.data["branches"]:
            if r["trial_op"] == 28: s.reach_doors(r["id"])
        self.assertEqual(s.enter_trial_op(28)["op"], 28)
    def test_trial_death_is_sealed_sandbox(self):
        s = DualDoorState(config={"trial_unlock": "always"}); s.enter_trial_op(30)
        before = {k: (v.campaign, v.reward_paid) for k, v in s.records.items()}
        out = s.die_or_abandon_trial("bad-dream")
        self.assertFalse(out["campaign_touched"]); self.assertEqual(out["restart"], "map")
        self.assertEqual(before, {k: (v.campaign, v.reward_paid) for k, v in s.records.items()})
    def test_chapter_select_undiscovered_sealed_until_found(self):
        s = DualDoorState(); s.host_chapters_completed.add("doom2")
        e = s.chapter_select_entry("attack")
        self.assertEqual((e["label"], e["visible"], e["playable_standalone"]), ("Undiscovered", True, False))
        s.reach_doors("attack")
        self.assertTrue(s.chapter_select_entry("attack")["playable_standalone"])
    def test_branch_death_scope_is_config_not_hardcoded(self):
        self.assertEqual(DualDoorState().die_in_campaign_branch("attack")["restart"], "branch")
        s = DualDoorState(config={"branch_death": "host_operation"})
        self.assertEqual(s.die_in_campaign_branch("attack")["restart"], "host_operation")

if __name__ == "__main__":
    unittest.main()
