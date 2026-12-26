#!/usr/bin/env python3
"""Synthetic tests for stitch_mask. All geometry is invented for the test;
no authored map data. Run: python3 -m unittest test_stitch_mask -v"""
import copy
import unittest

from stitch_mask import (
    ML_DONTDRAW, ML_MAPPED, ML_SECRET, ML_TWOSIDED, Line, MapNode, MaskState,
    OriginState, Seam, automap_bounds, enter_origin, enter_secret, load_plan,
    mark_seen, merge_mask_states, plan_clusters, seam_verdict, thing_visible,
    validate_plan, visible,
)

PROFILE = {"origin_tags_complete": True,
           "computer_map_scoped_to_origin": True,
           "vista_mapped_suppression": True,
           "secret_interior_masked": True,
           "automap_bounds_from_revealed_only": True,
           "unentered_thinkers_dormant": True,
           "iddt_in_release": False}


def state_in_e1m2():
    """Player inside E1M2 of cluster E1M1+E1M2+E1M3, E1M3 unentered."""
    st = MaskState(current_origin="E1M2")
    st.origin_state = {"E1M1": OriginState.VISITED,
                       "E1M2": OriginState.ACTIVE,
                       "E1M3": OriginState.UNENTERED}
    return st


class MaskingTests(unittest.TestCase):
    def test_unentered_origin_hidden_even_if_seen_and_mapped(self):
        st = state_in_e1m2()
        ln = Line(1, "E1M3", flags=ML_MAPPED | ML_TWOSIDED, seen=True)
        d = visible(ln, st)
        self.assertFalse(d.draw)
        self.assertEqual(d.reason, "origin-unentered")

    def test_computer_map_does_not_spill_across_seam(self):
        st = state_in_e1m2()
        st.computer_map_origins = {"E1M2"}
        self.assertEqual(visible(Line(1, "E1M2"), st).style, "grey")
        self.assertFalse(visible(Line(2, "E1M3"), st).draw)
        self.assertFalse(visible(Line(3, "E1M1"), st).draw)  # visited, unseen

    def test_vista_sighting_never_maps_far_side(self):
        st = state_in_e1m2()
        ln = mark_seen(Line(1, "E1M3"), via="vista", state=st)
        self.assertFalse(ln.seen)
        self.assertTrue(ln.seen_via_vista)
        # Even after entering E1M3, the vista glimpse alone maps nothing.
        enter_origin(st, "E1M3")
        d = visible(ln, st)
        self.assertFalse(d.draw)
        self.assertEqual(d.reason, "vista-only")

    def test_secret_interior_hidden_from_computer_map_until_entered(self):
        st = state_in_e1m2()
        st.computer_map_origins = {"E1M2"}
        interior = Line(1, "E1M2", secret_interior="E1M2:S7", seen=True)
        self.assertFalse(visible(interior, st).draw)
        self.assertTrue(enter_secret(st, "E1M2:S7"))   # credit once
        self.assertFalse(enter_secret(st, "E1M2:S7"))  # never twice
        self.assertTrue(visible(interior, st).draw)

    def test_secret_boundary_disguised_as_wall(self):
        st = state_in_e1m2()
        b = Line(1, "E1M2", flags=ML_TWOSIDED | ML_SECRET, seen=True,
                 bounds_secret="E1M2:S7")
        d = visible(b, st)
        self.assertTrue(d.draw)
        self.assertEqual(d.style, "secret-disguised")  # not two-sided
        unseen = Line(2, "E1M2", flags=ML_TWOSIDED, bounds_secret="E1M2:S7")
        self.assertFalse(visible(unseen, st).draw)
        enter_secret(st, "E1M2:S7")
        self.assertEqual(visible(b, st).style, "two-sided")

    def test_dontdraw_and_ml_mapped_inside_entered_origin(self):
        st = state_in_e1m2()
        self.assertFalse(visible(
            Line(1, "E1M2", flags=ML_DONTDRAW, seen=True), st).draw)
        self.assertTrue(visible(Line(2, "E1M2", flags=ML_MAPPED), st).draw)
        self.assertFalse(visible(Line(3, "E1M2"), st).draw)  # plain unseen

    def test_seam_connector_hidden_until_approached(self):
        st = state_in_e1m2()
        seam = Line(1, "SEAM:E1M2>E1M3", seam_role="corridor")
        self.assertFalse(visible(seam, st).draw)
        st.seams_approached.add("SEAM:E1M2>E1M3")
        self.assertEqual(visible(seam, st).style, "connector")

    def test_bounds_from_revealed_only_no_extent_leak(self):
        st = state_in_e1m2()
        lines = [Line(1, "E1M2", seen=True),
                 Line(2, "E1M3", flags=ML_MAPPED, seen=True)]
        coords = {1: (0, 0, 128, 0), 2: (20000, 20000, 21000, 21000)}
        b = automap_bounds(lines, st, coords, margin=0)
        self.assertEqual(b, (0, 0, 128, 0))  # E1M3 extent nowhere in bounds

    def test_things_only_iddt2_and_still_masked(self):
        st = state_in_e1m2()
        self.assertFalse(thing_visible("E1M2", None, st))
        st.iddt = 2
        self.assertTrue(thing_visible("E1M2", None, st))
        self.assertFalse(thing_visible("E1M3", None, st))
        self.assertFalse(thing_visible("E1M2", "E1M2:S7", st))

    def test_snapshot_merge_is_monotone(self):
        early = state_in_e1m2()
        early.computer_map_origins = {"E1M2"}
        late = copy.deepcopy(early)
        enter_origin(late, "E1M3")
        enter_secret(late, "E1M3:S1")
        merged = merge_mask_states(late, early)  # restore early snapshot
        self.assertTrue(merged.entered("E1M3"))       # never un-reveals
        self.assertIn("E1M3:S1", merged.secrets_credited)
        self.assertEqual(merged.current_origin, "E1M2")


class PlannerTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.maps, cls.seams, cls.profile = load_plan("plan_op1_op3.json")
        cls.clusters = plan_clusters(cls.maps, cls.seams)

    def test_op1_beyond_e1m3(self):
        got = [tuple(c["maps"]) for c in self.clusters[:4]]
        self.assertEqual(got, [("E1M1", "E1M2", "E1M3"), ("E1M9",),
                               ("E1M4", "E1M5"), ("E1M6", "E1M7")])
        by_maps = {tuple(c["maps"]): c["linedefs"] for c in self.clusters}
        self.assertEqual(by_maps[("E1M1", "E1M2", "E1M3")], 2545)  # proven
        self.assertEqual(by_maps[("E1M4", "E1M5")], 1655)

    def test_op2_op3_clusters(self):
        got = [tuple(c["maps"]) for c in self.clusters]
        self.assertIn(("E1M8",), got)                    # boss singleton
        self.assertIn(("E2M1", "E2M2", "E2M3", "E2M4"), got)
        self.assertIn(("E2M5",), got)                    # secret host alone
        self.assertIn(("E2M9",), got)
        self.assertIn(("E2M6", "E2M7"), got)
        self.assertIn(("E2M8",), got)
        self.assertIn(("E3M1", "E3M2"), got)
        by_maps = {tuple(c["maps"]): c["linedefs"] for c in self.clusters}
        self.assertEqual(by_maps[("E2M1", "E2M2", "E2M3", "E2M4")], 4095)
        self.assertEqual(by_maps[("E2M6", "E2M7")], 2858)
        self.assertEqual(by_maps[("E3M1", "E3M2")], 702)

    def test_reference_plan_validates(self):
        self.assertEqual(
            validate_plan(self.maps, self.seams, self.clusters,
                          self.profile), [])

    def test_secret_map_in_cluster_rejected(self):
        bad = [{"maps": ["E1M3", "E1M9"], "linedefs": 1026 + 653}]
        rest = [c for c in self.clusters
                if not set(c["maps"]) & {"E1M3", "E1M9"}]
        errs = validate_plan(self.maps, self.seams, bad + rest, PROFILE)
        self.assertTrue(any("secret map E1M9" in e for e in errs))

    def test_vista_on_secret_seam_rejected(self):
        seams = copy.deepcopy(self.seams)
        for s in seams:
            if (s.src, s.dst) == ("E1M3", "E1M9"):
                s.vista = True
        errs = validate_plan(self.maps, seams, self.clusters, PROFILE)
        self.assertTrue(any("vista on secret" in e for e in errs))

    def test_missing_mask_profile_rejected(self):
        errs = validate_plan(self.maps, self.seams, self.clusters, {})
        self.assertEqual(len([e for e in errs if e.startswith("MASK")]), 6)

    def test_budget_and_score_demotion(self):
        maps = [MapNode("A", 6000), MapNode("B", 6000), MapNode("C", 100)]
        seams = [Seam("A", "B", score=89), Seam("B", "C", score=65)]
        got = [tuple(c["maps"]) for c in plan_clusters(maps, seams)]
        self.assertEqual(got, [("A",), ("B",), ("C",)])  # budget, then score
        self.assertEqual(seam_verdict(Seam("B", "C", score=65),
                                      maps[2])[0], "virtual")

    def test_dropped_map_rejected(self):
        errs = validate_plan(self.maps, self.seams, self.clusters[:-1],
                             PROFILE)
        self.assertTrue(any(e.startswith("COVERAGE") for e in errs))


if __name__ == "__main__":
    unittest.main()
