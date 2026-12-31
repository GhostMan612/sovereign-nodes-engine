#!/usr/bin/env python3
"""Synthetic tests for auto_stitch.py (Round 28 lane A).

No real pack, no WAD/music payload: geometry/census fixtures are
invented numbers exercising the audit gates only.
"""
import json
import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import auto_stitch as az


def good_geometry(**over):
    geom = {
        "trigger_count": 1,
        "trigger_east_edge_vertical_one_sided": True,
        "dst_west_entry_wall": True,
        "y_overlap": 256,
        "floor_step": 8,
        "clearance": 128,
        "portal_secret": False,
        "seg_unsplit": True,
        "void_gap": 512,
        "entry_sector_resolved": True,
        "sector_exit_triggers": 0,
        "airlock_front_min_headroom": 128,
        "airlock_trigger_min_unit_max_headroom": 128,
    }
    geom.update(over)
    return geom


def census_file(test, data):
    fd, path = tempfile.mkstemp(suffix=".json")
    with os.fdopen(fd, "w", encoding="utf-8") as fh:
        json.dump(data, fh)
    test.addCleanup(os.unlink, path)
    return path


def seam_between(seams, src, dst):
    return seams[(src, dst)]


class DefaultCensusTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.maps, cls.ops, cls.op_of, cls.seams, cls.clusters = \
            az.compile_all()

    def test_196_maps_30_operations_each_map_once(self):
        self.assertEqual(len(self.maps), 196)
        self.assertEqual(len(self.ops), 30)
        route = [m for op in self.ops for m in op]
        self.assertEqual(len(route), 175)
        self.assertEqual(len(set(route)), 175)
        branches = [m for m in self.maps.values() if m["index"] is None]
        self.assertEqual(len(branches), 21)
        self.assertTrue(all(m["id"] in self.op_of for m in branches))

    def test_op1_op3_rosters_match_existing_plans(self):
        self.assertEqual(self.ops[0], ["E1:E1M1", "E1:E1M2", "E1:E1M3",
                                       "E1:E1M9", "E1:E1M4", "E1:E1M5"])
        self.assertEqual(self.ops[1], ["E1:E1M6", "E1:E1M7", "E1:E1M8",
                                       "E2:E2M1", "E2:E2M2", "E2:E2M3",
                                       "E2:E2M4"])
        self.assertEqual(self.ops[2], ["E2:E2M5", "E2:E2M9", "E2:E2M6",
                                       "E2:E2M7", "E2:E2M8", "E3:E3M1",
                                       "E3:E3M2"])

    def test_op1_op3_clusters_match_existing_units(self):
        # R49 H-SKIP lifted: one 5-map mainline cluster +
        # E1M9 secret singleton (never co-resident).
        self.assertEqual(self.clusters[0],
                         [["E1:E1M1", "E1:E1M2", "E1:E1M3",
                           "E1:E1M4", "E1:E1M5"],
                          ["E1:E1M9"]])
        self.assertEqual(self.clusters[1],
                         [["E1:E1M6", "E1:E1M7"], ["E1:E1M8"],
                          ["E2:E2M1", "E2:E2M2", "E2:E2M3", "E2:E2M4"]])
        # R49: E2 skip joins host E2M5 to E2M6+E2M7 around
        # the E2M9 singleton (secret singletons list after
        # the mainline clusters).
        self.assertEqual(self.clusters[2],
                         [["E2:E2M5", "E2:E2M6", "E2:E2M7"],
                          ["E2:E2M8"],
                          ["E3:E3M1", "E3:E3M2"], ["E2:E2M9"]])

    def test_default_buckets_zero_green_exact_counts(self):
        buckets = {b: sum(1 for s in self.seams.values()
                          if s.bucket == b)
                   for b in ("GREEN", "YELLOW", "YELLOW-AIRLOCK",
                             "RED")}
        self.assertEqual(len(self.seams), 228)
        # R49: 5 skip seams RED/H-SKIP -> YELLOW mainline
        # (built-in no-geometry compile; official census
        # not re-measured, stands until real-pack audit).
        # R61 E3 leg: seam/bucket totals unchanged -- the
        # unverified E3M8>E3M9 + E3M9>E4M1 chapter pair is
        # replaced by H-SECRET + H-SECRET-RETURN, and the
        # E3M6>E3M7 mainline seam becomes the skip seam.
        # R64 E5/E6 legs: totals likewise unchanged --
        # each unverified E?M8>E?M9 + E?M9>next-chapter
        # pair is replaced by H-SECRET + H-SECRET-RETURN,
        # E5M6>E5M7 / E6M3>E6M4 mainline become skips, and
        # the E6 O-BOUNDARY moves E6M5>E6M6 -> E6M4>E6M5
        # (E6M5>E6M6 mainline YELLOW inside OP10; E5
        # boundary E5M5>E5M6 unmoved).
        # R63 E4 leg + design Op5 roster: totals likewise
        # unchanged -- unverified E4M8>E4M9 + E4M9>E5M1
        # chapter pair replaced by H-SECRET +
        # H-SECRET-RETURN, E4M2>E4M3 mainline becomes the
        # skip, and the O-BOUNDARY seam moves E4M5>E4M6 ->
        # E4M6>E4M7 (E4M5>E4M6 mainline YELLOW inside Op5).
        self.assertEqual(buckets, {"GREEN": 0, "YELLOW": 120,
                                   "YELLOW-AIRLOCK": 0,
                                   "RED": 108})

    def test_every_denied_seam_has_rule_and_reason(self):
        for seam in self.seams.values():
            if seam.bucket in ("YELLOW", "YELLOW-AIRLOCK", "RED"):
                self.assertTrue(seam.denials, seam.id)
            for denial in seam.denials:
                self.assertTrue(denial["rule"])
                self.assertTrue(denial["reason"])

    def test_hard_break_rules(self):
        cases = [
            ("E1:E1M3", "E1:E1M9", "H-SECRET"),
            ("E1:E1M9", "E1:E1M4", "H-SECRET-RETURN"),
            ("E1:E1M7", "E1:E1M8", "H-BOSS-EXIT"),
            ("E1:E1M8", "E2:E2M1", "H-BRIDGE"),
            ("DOOM2:MAP15", "DOOM2:MAP31", "H-SECRET"),
            ("DOOM2:MAP31", "DOOM2:MAP32", "H-SECRET"),
            ("DOOM2:MAP32", "DOOM2:MAP16", "H-SECRET-RETURN"),
            ("DOOM2:MAP31", "DOOM2:MAP16", "H-SECRET-RETURN"),
            ("DOOM2:MAP02", "BRANCH:Attack", "H-MASTER"),
            ("BRANCH:Attack", "DOOM2:MAP03", "H-MASTER-RETURN"),
            ("E3:E3M6", "E3:E3M9", "H-SECRET"),
            ("E3:E3M9", "E3:E3M7", "H-SECRET-RETURN"),
            ("E4:E4M2", "E4:E4M9", "H-SECRET"),
            ("E4:E4M9", "E4:E4M3", "H-SECRET-RETURN"),
        ]
        for src, dst, rule in cases:
            seam = seam_between(self.seams, src, dst)
            self.assertEqual(seam.bucket, "RED", seam.id)
            self.assertIn(rule, [d["rule"] for d in seam.denials],
                          seam.id)

    def test_nested_branch_attached_to_host_operation(self):
        host_op = self.op_of["NRFTL:MAP04"]
        self.assertEqual(
            self.op_of["BRANCH:The Express Elevator to Hell"], host_op)
        self.assertEqual(self.op_of["BRANCH:Bad Dream"], host_op)
        seam = seam_between(
            self.seams, "BRANCH:The Express Elevator to Hell",
            "BRANCH:Bad Dream")
        self.assertEqual(seam.bucket, "RED")

    def test_operation_boundary_denied_with_rule(self):
        seam = seam_between(self.seams, self.ops[0][-1], self.ops[1][0])
        self.assertTrue(seam.boundary)
        self.assertEqual(seam.bucket, "RED")
        self.assertIn("O-BOUNDARY",
                      [d["rule"] for d in seam.denials])

    def test_yellow_mainline_lists_missing_geometry(self):
        seam = seam_between(self.seams, "E1:E1M1", "E1:E1M2")
        self.assertEqual(seam.bucket, "YELLOW")
        rules = [d["rule"] for d in seam.denials]
        self.assertIn("A-GEOMETRY-UNVERIFIED", rules)
        self.assertEqual(rules.count("A-CENSUS-UNVERIFIED"), 2)
        self.assertEqual(rules.count("A-EXTENT-UNVERIFIED"), 2)
        geom = next(d for d in seam.denials
                    if d["rule"] == "A-GEOMETRY-UNVERIFIED")
        self.assertEqual(geom["evidence"]["missing_fields"],
                         az.GEOMETRY_REQUIRED)


class CensusAuditTest(unittest.TestCase):
    def compile_with(self, data):
        return az.compile_all(census_file(self, data))

    def green_census(self, geom=None, score=89):
        return {
            "maps": [
                {"id": "E1:E1M1", "linedefs": 486,
                 "width": 2048, "height": 1536},
                {"id": "E1:E1M2", "linedefs": 1033,
                 "width": 3072, "height": 2048},
            ],
            "seams": [{"src": "E1:E1M1", "dst": "E1:E1M2",
                       "seam_score": score,
                       "geometry": geom or good_geometry()}],
        }

    def test_clearance_gate_is_player_height_56(self):
        # R35: MIN_CLEARANCE == PLAYER_HEIGHT (56). The 56..63
        # band the old >=64 gate held RED is GREEN-eligible;
        # 55 fails G-CLEARANCE (covered in the table below).
        self.assertEqual(az.MIN_CLEARANCE, 56)
        for clearance in (56, 63):
            _m, _o, _oo, seams, _c = self.compile_with(
                self.green_census(
                    good_geometry(clearance=clearance)))
            seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
            self.assertEqual(seam.bucket, "GREEN", clearance)

    def test_full_geometry_proof_is_green(self):
        _m, _o, _oo, seams, _c = self.compile_with(self.green_census())
        seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
        self.assertEqual(seam.bucket, "GREEN")
        self.assertEqual(seam.denials, [])
        self.assertTrue(seam.cluster_join)

    def test_each_geometry_failure_is_red_with_exact_rule(self):
        cases = [
            ({"trigger_count": 0}, "G-TRIGGER-COUNT"),
            ({"trigger_count": 2}, "G-TRIGGER-COUNT"),
            ({"trigger_east_edge_vertical_one_sided": False},
             "G-TRIGGER-EDGE"),
            ({"dst_west_entry_wall": False}, "G-ENTRY-WALL"),
            ({"y_overlap": 191}, "G-Y-OVERLAP"),
            ({"floor_step": 25}, "G-FLOOR-STEP"),
            ({"clearance": 55}, "G-CLEARANCE"),
            ({"portal_secret": True}, "G-PORTAL-SECRET"),
            ({"seg_unsplit": False}, "G-SEG-SPLIT"),
            ({"void_gap": 255}, "G-VOID-GAP"),
            ({"entry_sector_resolved": False}, "G-ENTRY-SECTOR"),
        ]
        for over, rule in cases:
            _m, _o, _oo, seams, _c = self.compile_with(
                self.green_census(good_geometry(**over)))
            seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
            self.assertEqual(seam.bucket, "RED", rule)
            self.assertIn(rule, [d["rule"] for d in seam.denials])
            self.assertFalse(seam.cluster_join)

    def test_airlock_proven_is_yellow_airlock_never_green(self):
        # Interior exit: graft geometry fails, airlock proven.
        geom = good_geometry(
            trigger_east_edge_vertical_one_sided=False,
            dst_west_entry_wall=False, y_overlap=0,
            airlock_proven=True)
        _m, _o, _oo, seams, _c = self.compile_with(
            self.green_census(geom))
        seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
        self.assertEqual(seam.bucket, "YELLOW-AIRLOCK")
        self.assertEqual(seam.fallback_mode, "airlock")
        self.assertTrue(seam.cluster_join)
        rules = [d["rule"] for d in seam.denials]
        self.assertIn("G-TRIGGER-EDGE", rules)

    def test_assembly_proof_clears_trigger_count(self):
        # Five segments, one proven assembly: no COUNT denial.
        geom = good_geometry(
            trigger_count=5, trigger_assemblies=1,
            trigger_east_edge_vertical_one_sided=False,
            airlock_proven=True)
        _m, _o, _oo, seams, _c = self.compile_with(
            self.green_census(geom))
        seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
        self.assertNotIn("G-TRIGGER-COUNT",
                         [d["rule"] for d in seam.denials])
        self.assertEqual(seam.bucket, "YELLOW-AIRLOCK")

    def test_distinct_assemblies_need_explicit_choice(self):
        geom = good_geometry(trigger_count=5, trigger_assemblies=2)
        _m, _o, _oo, seams, _c = self.compile_with(
            self.green_census(geom))
        seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
        self.assertEqual(seam.bucket, "RED")
        self.assertEqual(seam.fallback_mode, "host")
        self.assertIn("G-TRIGGER-COUNT",
                      [d["rule"] for d in seam.denials])
        geom = good_geometry(
            trigger_count=5, trigger_assemblies=2,
            trigger_assembly_choice=True,
            trigger_east_edge_vertical_one_sided=False,
            airlock_proven=True)
        _m, _o, _oo, seams, _c = self.compile_with(
            self.green_census(geom))
        seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
        self.assertNotIn("G-TRIGGER-COUNT",
                         [d["rule"] for d in seam.denials])
        self.assertEqual(seam.bucket, "YELLOW-AIRLOCK")

    def test_unified_assemblies_airlock_never_green(self):
        # R30 Glenn choice A shapes, census form: E2M3>E2M4
        # (5 collinear segments, differing fronts, shared back)
        # and E3M1>E3M2 (4 closed-perimeter sides). Even with
        # every other graft gate green, a multi-segment chosen
        # assembly is YELLOW-AIRLOCK, never GREEN.
        for grouping, count in (("collinear-contiguous", 5),
                                ("closed-perimeter", 4)):
            geom = good_geometry(
                trigger_count=count, trigger_assemblies=1,
                trigger_assembly_grouping=grouping,
                trigger_assembly_segments=count,
                airlock_proven=True)
            _m, _o, _oo, seams, _c = self.compile_with(
                self.green_census(geom))
            seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
            self.assertEqual(seam.bucket, "YELLOW-AIRLOCK", grouping)
            self.assertEqual(seam.fallback_mode, "airlock")
            self.assertEqual(seam.assembly_grouping, grouping)
            self.assertEqual(seam.assembly_segments, count)
            rules = [d["rule"] for d in seam.denials]
            self.assertIn("G-TRIGGER-ASSEMBLY", rules)
            self.assertNotIn("G-TRIGGER-COUNT", rules)
            # Without airlock proof the same census is host/RED,
            # still never GREEN.
            geom["airlock_proven"] = False
            _m, _o, _oo, seams, _c = self.compile_with(
                self.green_census(geom))
            seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
            self.assertEqual(seam.bucket, "RED", grouping)
            self.assertEqual(seam.fallback_mode, "host")

    def test_unified_all_assemblies_airlock_never_green(self):
        # R34: explicit choice of ALL distinct assemblies as
        # one trigger set. Airlock at best, never GREEN;
        # inconsistent unified claims fail closed to host.
        geom = good_geometry(
            trigger_count=8, trigger_assemblies=4,
            trigger_assembly_choice=True,
            trigger_assembly_grouping="unified-all",
            trigger_assembly_segments=8,
            airlock_proven=True)
        _m, _o, _oo, seams, _c = self.compile_with(
            self.green_census(geom))
        seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
        self.assertEqual(seam.bucket, "YELLOW-AIRLOCK")
        self.assertEqual(seam.fallback_mode, "airlock")
        rules = [d["rule"] for d in seam.denials]
        self.assertIn("G-TRIGGER-ASSEMBLY", rules)
        self.assertNotIn("G-TRIGGER-COUNT", rules)
        for over in ({"trigger_assembly_choice": False},
                     {"trigger_assemblies": 1},
                     {"trigger_assembly_segments": 7}):
            bad = dict(geom, **over)
            _m, _o, _oo, seams, _c = self.compile_with(
                self.green_census(bad))
            seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
            self.assertEqual(seam.bucket, "RED", over)
            self.assertEqual(seam.fallback_mode, "host", over)

    def test_unproven_segment_count_cannot_go_green(self):
        # Assembly proof without a segment count: the chosen
        # assembly might be multi-segment, so GREEN fails
        # closed even when every geometry gate passes.
        geom = good_geometry(trigger_count=5, trigger_assemblies=1,
                             airlock_proven=True)
        _m, _o, _oo, seams, _c = self.compile_with(
            self.green_census(geom))
        seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
        self.assertEqual(seam.bucket, "YELLOW-AIRLOCK")
        self.assertIn("G-TRIGGER-ASSEMBLY",
                      [d["rule"] for d in seam.denials])
        # A chosen single segment among distinct assemblies can
        # still prove GREEN (true graft cuts that one line).
        geom = good_geometry(
            trigger_count=5, trigger_assemblies=5,
            trigger_assembly_choice=True,
            trigger_assembly_grouping="single",
            trigger_assembly_segments=1)
        _m, _o, _oo, seams, _c = self.compile_with(
            self.green_census(geom))
        seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
        self.assertEqual(seam.bucket, "GREEN")
        self.assertEqual(seam.denials, [])

    def test_airlock_claim_without_chosen_assembly_falls_back(self):
        # airlock_proven cannot override distinct assemblies with
        # no choice, a missing trigger, or an inconsistent
        # grouping claim (perimeter of 2, segments over count).
        for over in (
                {"trigger_count": 5, "trigger_assemblies": 2},
                {"trigger_count": 0},
                {"trigger_count": 2, "trigger_assemblies": 1,
                 "trigger_assembly_grouping": "closed-perimeter",
                 "trigger_assembly_segments": 2},
                {"trigger_count": 4, "trigger_assemblies": 1,
                 "trigger_assembly_grouping": "closed-perimeter",
                 "trigger_assembly_segments": 5},
                {"trigger_count": 4,
                 "trigger_assembly_grouping": "closed-perimeter",
                 "trigger_assembly_segments": 4}):
            geom = good_geometry(airlock_proven=True, **over)
            _m, _o, _oo, seams, _c = self.compile_with(
                self.green_census(geom))
            seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
            self.assertEqual(seam.bucket, "RED", over)
            self.assertEqual(seam.fallback_mode, "host", over)

    def test_contiguous_chain_airlock_never_green(self):
        # R31 chain shape, census form: 3 segments turning a
        # corner of one front sector. Airlock at best.
        geom = good_geometry(
            trigger_count=3, trigger_assemblies=1,
            trigger_assembly_grouping="contiguous-chain",
            trigger_assembly_segments=3,
            airlock_proven=True)
        _m, _o, _oo, seams, _c = self.compile_with(
            self.green_census(geom))
        seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
        self.assertEqual(seam.bucket, "YELLOW-AIRLOCK")
        self.assertEqual(seam.fallback_mode, "airlock")
        self.assertEqual(seam.assembly_grouping, "contiguous-chain")
        rules = [d["rule"] for d in seam.denials]
        self.assertIn("G-TRIGGER-ASSEMBLY", rules)
        self.assertNotIn("G-TRIGGER-COUNT", rules)
        # Inconsistent chain claim (1 segment) fails closed to
        # host/RED even with airlock_proven.
        geom["trigger_assembly_segments"] = 1
        _m, _o, _oo, seams, _c = self.compile_with(
            self.green_census(geom))
        seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
        self.assertEqual(seam.bucket, "RED")
        self.assertEqual(seam.fallback_mode, "host")

    def test_low_score_airlock_proven_converts_red(self):
        # R31: S-SCORE gates the graft, not a census-proven
        # host-assisted airlock.
        geom = good_geometry(
            trigger_east_edge_vertical_one_sided=False,
            airlock_proven=True)
        _m, _o, _oo, seams, _c = self.compile_with(
            self.green_census(geom, score=69))
        seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
        self.assertEqual(seam.bucket, "YELLOW-AIRLOCK")
        self.assertEqual(seam.fallback_mode, "airlock")
        rules = [d["rule"] for d in seam.denials]
        self.assertIn("S-SCORE", rules)
        # Low score with perfect graft geometry and no airlock
        # proof is still RED, never GREEN.
        _m, _o, _oo, seams, _c = self.compile_with(
            self.green_census(score=69))
        seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
        self.assertEqual(seam.bucket, "RED")
        self.assertEqual(seam.fallback_mode, "host")

    def test_sector_exit_trigger_airlock_never_green(self):
        # R36 schema /6 mirroring R35: any sector-special-11
        # trigger denies the true graft (G-SECTOR-TRIGGER),
        # airlock at best -- sector-only, single assembly
        # beside one, and unified-all covering both.
        cases = [
            # Sector-only: 0 lines / 0 assemblies.
            {"trigger_count": 0, "trigger_assemblies": 0,
             "trigger_assembly_grouping": "sector-exit",
             "trigger_assembly_segments": 0,
             "sector_exit_triggers": 1},
            # Single chosen segment beside a sector trigger:
            # every line gate green, still never GREEN.
            {"sector_exit_triggers": 2},
            # Unified-all covers line assemblies + sector.
            {"trigger_count": 8, "trigger_assemblies": 4,
             "trigger_assembly_choice": True,
             "trigger_assembly_grouping": "unified-all",
             "trigger_assembly_segments": 8,
             "sector_exit_triggers": 1},
        ]
        for over in cases:
            geom = good_geometry(airlock_proven=True, **over)
            _m, _o, _oo, seams, _c = self.compile_with(
                self.green_census(geom))
            seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
            self.assertEqual(seam.bucket, "YELLOW-AIRLOCK", over)
            self.assertEqual(seam.fallback_mode, "airlock", over)
            self.assertEqual(seam.sector_exit_triggers,
                             over["sector_exit_triggers"])
            rules = [d["rule"] for d in seam.denials]
            self.assertIn("G-SECTOR-TRIGGER", rules, over)
            self.assertNotIn("G-TRIGGER-COUNT", rules, over)
            # Without airlock proof: host/RED, never GREEN.
            geom["airlock_proven"] = False
            _m, _o, _oo, seams, _c = self.compile_with(
                self.green_census(geom))
            seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
            self.assertEqual(seam.bucket, "RED", over)
            self.assertEqual(seam.fallback_mode, "host", over)

    def test_sector_trigger_choice_and_claims_fail_closed(self):
        # A single-assembly choice does not cover sector
        # triggers; distinct assemblies beside one need the
        # unified choice; inconsistent sector-exit claims and
        # negative counts fail closed however airlock claims.
        for over in (
                {"trigger_count": 5, "trigger_assemblies": 1,
                 "trigger_assembly_choice": True,
                 "sector_exit_triggers": 1},
                {"trigger_count": 5, "trigger_assemblies": 2,
                 "sector_exit_triggers": 1},
                {"trigger_count": 1, "trigger_assemblies": 1,
                 "trigger_assembly_grouping": "sector-exit",
                 "trigger_assembly_segments": 0,
                 "sector_exit_triggers": 1},
                {"trigger_count": 0, "trigger_assemblies": 0,
                 "trigger_assembly_grouping": "sector-exit",
                 "trigger_assembly_segments": 0,
                 "sector_exit_triggers": 0}):
            geom = good_geometry(airlock_proven=True, **over)
            _m, _o, _oo, seams, _c = self.compile_with(
                self.green_census(geom))
            seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
            self.assertEqual(seam.bucket, "RED", over)
            self.assertEqual(seam.fallback_mode, "host", over)
        with self.assertRaises(az.Fail):
            self.compile_with(self.green_census(
                good_geometry(sector_exit_triggers=-1)))
        # Absent sector facts are missing geometry, never
        # assumed zero: YELLOW/host even if airlock claimed.
        geom = good_geometry(airlock_proven=True)
        del geom["sector_exit_triggers"]
        _m, _o, _oo, seams, _c = self.compile_with(
            self.green_census(geom))
        seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
        self.assertEqual(seam.bucket, "YELLOW")
        self.assertEqual(seam.fallback_mode, "host")
        denial = next(d for d in seam.denials
                      if d["rule"] == "A-GEOMETRY-UNVERIFIED")
        self.assertEqual(denial["evidence"]["missing_fields"],
                         ["sector_exit_triggers"])

    def test_airlock_front_headroom_evidence_fails_closed(self):
        # R38 schema /8: pool min + per-trigger-unit min-of-max over chosen front /
        # sector-11 trigger sectors. Airlock proof is
        # per-unit existence (unit min-of-max >= 56,
        # synthesized void ceiling covers a low inheritance
        # sector); graft stays strict (pool min >= 56,
        # G-FRONT-HEADROOM). A unit with every sector
        # below 56 (final-4 shape; minima below 56, not a
        # 48..55 band) is RED/host however airlock_proven
        # claims; absent evidence is missing
        # geometry, never assumed.
        cases = [
            # (min, max, bucket)
            (48, 55, "RED"), (55, 55, "RED"), (-1, -1, "RED"),
            (48, 56, "YELLOW-AIRLOCK"),
            (48, 128, "YELLOW-AIRLOCK"),
            (56, 56, "YELLOW-AIRLOCK"),
        ]
        for hmin, hmax, bucket in cases:
            geom = good_geometry(
                trigger_east_edge_vertical_one_sided=False,
                airlock_proven=True,
                airlock_front_min_headroom=hmin,
                airlock_trigger_min_unit_max_headroom=hmax)
            _m, _o, _oo, seams, _c = self.compile_with(
                self.green_census(geom))
            seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
            self.assertEqual(seam.bucket, bucket, (hmin, hmax))
            self.assertEqual(seam.airlock_front_min_headroom, hmin)
            self.assertEqual(seam.airlock_trigger_min_unit_max_headroom, hmax)
            rules = [d["rule"] for d in seam.denials]
            if hmax < 56:
                self.assertEqual(seam.fallback_mode, "host")
                self.assertIn("A-AIRLOCK-HEADROOM", rules)
                self.assertIn("G-FRONT-HEADROOM", rules)
                denial = next(
                    d for d in seam.denials
                    if d["rule"] == "A-AIRLOCK-HEADROOM")
                self.assertEqual(
                    denial["evidence"]
                    ["airlock_trigger_min_unit_max_headroom"], hmax)
                self.assertEqual(
                    denial["evidence"]
                    ["airlock_front_min_headroom"], hmin)
            else:
                self.assertEqual(seam.fallback_mode, "airlock")
                self.assertNotIn("A-AIRLOCK-HEADROOM", rules)
                # Low pool minimum is retained as the graft
                # denial; it never upgrades YA to GREEN.
                if hmin < 56:
                    self.assertIn("G-FRONT-HEADROOM", rules)
        # Sub-56 minimum denies an otherwise GREEN graft
        # claim even with standable trigger units: without
        # airlock proof RED/host, with it YA, never GREEN.
        for proven, bucket in ((False, "RED"),
                               (True, "YELLOW-AIRLOCK")):
            geom = good_geometry(
                airlock_proven=proven,
                airlock_front_min_headroom=48,
                airlock_trigger_min_unit_max_headroom=128)
            _m, _o, _oo, seams, _c = self.compile_with(
                self.green_census(geom))
            seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
            self.assertEqual(seam.bucket, bucket, proven)
            self.assertIn("G-FRONT-HEADROOM",
                          [d["rule"] for d in seam.denials])
        # Absent min or max evidence: YELLOW/host even if
        # airlock claimed (schema-/7 producer fails closed).
        for field in ("airlock_front_min_headroom",
                      "airlock_trigger_min_unit_max_headroom"):
            geom = good_geometry(airlock_proven=True)
            del geom[field]
            _m, _o, _oo, seams, _c = self.compile_with(
                self.green_census(geom))
            seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
            self.assertEqual(seam.bucket, "YELLOW", field)
            self.assertEqual(seam.fallback_mode, "host")
            denial = next(d for d in seam.denials
                          if d["rule"] == "A-GEOMETRY-UNVERIFIED")
            self.assertEqual(denial["evidence"]["missing_fields"],
                             [field])

    def test_headroom_min_max_inconsistent_or_dynamic_claim_fails(self):
        # Inconsistent pool pair fails the census whole.
        for hmin, hmax in ((128, 48), (-1, 128), (56, 55)):
            with self.assertRaises(az.Fail):
                self.compile_with(self.green_census(good_geometry(
                    airlock_front_min_headroom=hmin,
                    airlock_trigger_min_unit_max_headroom=hmax)))
        # No dynamic-sector reachability boolean exists in
        # schema /8: an unproven mover claim is an unknown
        # field and fails closed, never a conversion.
        geom = good_geometry(
            airlock_front_min_headroom=48,
            airlock_trigger_min_unit_max_headroom=55,
            airlock_proven=True)
        # Any spelling/value of a dynamic claim is an
        # unknown field: boolean, height, or string never
        # converts a sub-56 unit (R39 spec-only bound).
        for field, value in (
                ("dynamic_sector_reachability_proven", True),
                ("dynamic_sector_reachability_proven", 56),
                ("dynamic_headroom_at_trigger", 128),
                ("mover_proven", "door")):
            claimed = dict(geom)
            claimed[field] = value
            with self.assertRaises(az.Fail, msg=(field, value)):
                self.compile_with(self.green_census(claimed))

    def test_adjacent_reach_schema9_converts_final4_shape(self):
        # R77 schema /9: recessed alcove unit (front 32,
        # neighbour 120, depth 16) converts RED -> YA with
        # G-FRONT-HEADROOM retained, never GREEN. Every
        # obligation fails closed independently.
        def unit(**over):
            u = {"trigger_kind": "switch", "front_headroom": 32,
                 "alcove_static": True, "neighbour_headroom": 120,
                 "neighbour_secret": False,
                 "opening_impassable": False, "opening_width": 64,
                 "alcove_depth": 16, "entry_path": "sector-graph"}
            u.update(over)
            return u

        def compile_units(units, **geom_over):
            geom = good_geometry(
                trigger_east_edge_vertical_one_sided=False,
                airlock_proven=True, trigger_assemblies=1,
                airlock_front_min_headroom=32,
                airlock_trigger_min_unit_max_headroom=32,
                airlock_adjacent_reach_units=units)
            geom.update(geom_over)
            _m, _o, _oo, seams, _c = self.compile_with(
                self.green_census(geom))
            return seam_between(seams, "E1:E1M1", "E1:E1M2")

        seam = compile_units([unit()])
        self.assertEqual(seam.bucket, "YELLOW-AIRLOCK")
        self.assertEqual(seam.fallback_mode, "airlock")
        self.assertTrue(seam.airlock_adjacent_reach_proven)
        rules = [d["rule"] for d in seam.denials]
        self.assertIn("G-FRONT-HEADROOM", rules)
        self.assertNotIn("A-AIRLOCK-HEADROOM", rules)
        # Reviewed choice is the explicit substitute, but
        # R78: only with an entry_path_evidence Glenn
        # decision reference -- bare is unauditable.
        seam = compile_units([unit(
            entry_path="reviewed-choice",
            entry_path_evidence="Glenn board GHO-5 test ref")])
        self.assertEqual(seam.bucket, "YELLOW-AIRLOCK")
        for over in ({"entry_path": "reviewed-choice"},
                     {"entry_path": "reviewed-choice",
                      "entry_path_evidence": ""},
                     {"entry_path": "reviewed-choice",
                      "entry_path_evidence": ["ref"]},
                     {"entry_path_evidence": 7},
                     # R78 LOW: unhashable entry_path must
                     # fail closed, not TypeError-crash.
                     {"entry_path": ["sector-graph"]},
                     {"entry_path": {"path": "sector-graph"}}):
            seam = compile_units([unit(**over)])
            self.assertEqual(seam.bucket, "RED", over)
            self.assertEqual(seam.fallback_mode, "host", over)
        # Each obligation denied independently -> RED/host.
        for over in ({"trigger_kind": "walk-over"},
                     {"alcove_static": False},
                     {"neighbour_headroom": 55},
                     {"neighbour_secret": True},
                     {"opening_impassable": True},
                     {"opening_width": 31},
                     {"alcove_depth": 33},
                     {"entry_path": "unproven"},
                     {"front_headroom": 31}):
            seam = compile_units([unit(**over)])
            self.assertEqual(seam.bucket, "RED", over)
            self.assertEqual(seam.fallback_mode, "host", over)
            self.assertIn("A-AIRLOCK-HEADROOM",
                          [d["rule"] for d in seam.denials], over)
        # Depth boundary: 32 + radius 16 == host proximity 48.
        seam = compile_units([unit(alcove_depth=32)])
        self.assertEqual(seam.bucket, "YELLOW-AIRLOCK")
        # Unit count must equal assembly count; sector
        # triggers are never covered.
        seam = compile_units([unit(), unit()])
        self.assertEqual(seam.bucket, "RED")
        seam = compile_units([unit()], sector_exit_triggers=1)
        self.assertEqual(seam.bucket, "RED")
        # Unified-all shape: standable second unit passes by
        # standability, alcove unit by adjacent proof.
        seam = compile_units(
            [unit(front_headroom=128, trigger_kind="walk-over",
                  neighbour_headroom=-1, opening_width=0,
                  alcove_depth=0, entry_path="unproven"),
             unit()],
            trigger_assemblies=2, trigger_count=2,
            trigger_assembly_choice=True,
            trigger_assembly_grouping="unified-all",
            trigger_assembly_segments=2)
        self.assertEqual(seam.bucket, "YELLOW-AIRLOCK")

    def test_final4_reviewed_choice_conversion_r79(self):
        # R79: Glenn "You decide" 29 Dec 2026; Phoenix
        # reviewed-choice converts the final-4 RED ->
        # YELLOW-AIRLOCK (never GREEN) only with the exact
        # recorded evidence string on each low alcove unit.
        # Aggregate unit facts are the red112 measurements
        # (front/neighbour/depth/opening); the remaining
        # geometry fields are synthetic good_geometry
        # defaults, so this pins the conversion gate, not
        # a real-pack re-census. Expected against the R71
        # baseline GREEN0/YA116/RED112 denials791:
        # GREEN0/YA120/RED108 (all structural), denials
        # 787 (only A-AIRLOCK-HEADROOM drops per seam;
        # G-FRONT-HEADROOM is retained in denials[]).
        self.assertEqual(
            az.FINAL4_REVIEWED_CHOICE_EVIDENCE,
            "Glenn 'You decide' 29 Dec 2026 (chat); Phoenix "
            "reviewed-choice: final-4 entry path accepted, "
            "RED->YELLOW-AIRLOCK (host shortcut dropped); "
            "adjacent-reach proof "
            "red112-2026-12-28/REPORT.md")
        self.assertEqual(
            az.FINAL4_REVIEWED_CHOICE_SEAMS,
            (("DOOM2:MAP22", "DOOM2:MAP23"),
             ("TNT:MAP04", "TNT:MAP05"),
             ("TNT:MAP20", "TNT:MAP21"),
             ("TNT:MAP26", "TNT:MAP27")))
        evidence = az.FINAL4_REVIEWED_CHOICE_EVIDENCE

        def alcove(front, neighbour, depth, opening):
            return {"trigger_kind": "switch",
                    "front_headroom": front,
                    "alcove_static": True,
                    "neighbour_headroom": neighbour,
                    "neighbour_secret": False,
                    "opening_impassable": False,
                    "opening_width": opening,
                    "alcove_depth": depth,
                    "entry_path": "reviewed-choice",
                    "entry_path_evidence": evidence}

        shapes = {
            ("DOOM2:MAP22", "DOOM2:MAP23"):
                [alcove(32, 120, 16, 32)],
            ("TNT:MAP04", "TNT:MAP05"):
                [alcove(32, 72, 8, 32)],
            ("TNT:MAP20", "TNT:MAP21"):
                [alcove(16, 64, 12, 32)],
            # Unified-all: standable W1 unit (front 128,
            # passes by standability alone) + low S1 alcove.
            ("TNT:MAP26", "TNT:MAP27"): [
                {"trigger_kind": "walk-over",
                 "front_headroom": 128, "alcove_static": True,
                 "neighbour_headroom": 112,
                 "neighbour_secret": False,
                 "opening_impassable": False,
                 "opening_width": 160, "alcove_depth": 0,
                 "entry_path": "unproven"},
                alcove(54, 70, 8, 56)],
        }

        def compile_shape(src, dst, units):
            front = min(u["front_headroom"] for u in units)
            geom = good_geometry(
                trigger_east_edge_vertical_one_sided=False,
                airlock_proven=True,
                trigger_count=len(units),
                trigger_assemblies=len(units),
                airlock_front_min_headroom=front,
                airlock_trigger_min_unit_max_headroom=front,
                airlock_adjacent_reach_units=units)
            if len(units) > 1:
                geom.update(
                    trigger_assembly_choice=True,
                    trigger_assembly_grouping="unified-all",
                    trigger_assembly_segments=len(units))
            _m, _o, _oo, seams, _c = self.compile_with(
                {"seams": [{"src": src, "dst": dst,
                            "seam_score": 89,
                            "geometry": geom}]})
            return seam_between(seams, src, dst)

        import copy
        for (src, dst), units in shapes.items():
            seam = compile_shape(src, dst, copy.deepcopy(units))
            self.assertEqual(seam.bucket, "YELLOW-AIRLOCK",
                             (src, dst))
            self.assertEqual(seam.fallback_mode, "airlock")
            self.assertTrue(seam.airlock_adjacent_reach_proven)
            rules = [d["rule"] for d in seam.denials]
            # YA at best: graft denial retained, airlock
            # headroom denial gone, never GREEN.
            self.assertIn("G-FRONT-HEADROOM", rules, (src, dst))
            self.assertNotIn("A-AIRLOCK-HEADROOM", rules,
                             (src, dst))
            # Missing / blank / whitespace-only evidence on
            # the low unit fails closed RED/host.
            for bad in (None, "", "   "):
                tampered = copy.deepcopy(units)
                for u in tampered:
                    if u["entry_path"] == "reviewed-choice":
                        if bad is None:
                            del u["entry_path_evidence"]
                        else:
                            u["entry_path_evidence"] = bad
                seam = compile_shape(src, dst, tampered)
                self.assertEqual(seam.bucket, "RED",
                                 (src, dst, bad))
                self.assertEqual(seam.fallback_mode, "host")
                self.assertFalse(
                    seam.airlock_adjacent_reach_proven)
                self.assertIn(
                    "A-AIRLOCK-HEADROOM",
                    [d["rule"] for d in seam.denials],
                    (src, dst, bad))

    def test_red_decomposition_partitions_structural_mainline(self):
        # R37/R49: default census RED is exactly the 108
        # structural seams (113 pre-R49; 5 skip seams are
        # mainline now); a synthetic sub-56 mainline seam
        # lands in mainline under its exact rule, and the
        # classes partition RED (108 + 1, disjoint).
        docs, denial_doc = az.manifests()
        decomp = denial_doc["red_decomposition"]
        self.assertEqual(decomp["structural"]["seams"], 108)
        self.assertEqual(decomp["mainline"]["seams"], 0)
        self.assertEqual(decomp["mainline"]["rules"], [])
        path = census_file(self, self.green_census(
            good_geometry(
                trigger_east_edge_vertical_one_sided=False,
                airlock_proven=True,
                airlock_front_min_headroom=52,
                airlock_trigger_min_unit_max_headroom=52)))
        docs, denial_doc = az.manifests(path)
        decomp = denial_doc["red_decomposition"]
        self.assertEqual(decomp["structural"]["seams"], 108)
        self.assertEqual(decomp["mainline"]["seams"], 1)
        self.assertEqual(
            decomp["structural"]["seams"]
            + decomp["mainline"]["seams"],
            denial_doc["totals"]["seam_buckets"]["RED"])
        mainline_rules = {g["rule"]: g
                          for g in decomp["mainline"]["rules"]}
        self.assertEqual(
            mainline_rules["A-AIRLOCK-HEADROOM"]["seams"],
            ["SEAM:E1:E1M1>E1:E1M2"])
        self.assertEqual(
            mainline_rules["G-FRONT-HEADROOM"]["seams"],
            ["SEAM:E1:E1M1>E1:E1M2"])
        structural_ids = set()
        for g in decomp["structural"]["rules"]:
            structural_ids.update(g["seams"])
        self.assertNotIn("SEAM:E1:E1M1>E1:E1M2", structural_ids)
        self.assertEqual(len(structural_ids), 108)  # R49

    def test_unknown_grouping_value_fails_closed(self):
        geom = good_geometry(trigger_assembly_grouping="nearest")
        with self.assertRaises(az.Fail):
            self.compile_with(self.green_census(geom))

    def test_partial_geometry_is_yellow_not_red(self):
        geom = good_geometry()
        del geom["y_overlap"]
        _m, _o, _oo, seams, _c = self.compile_with(
            self.green_census(geom))
        seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
        self.assertEqual(seam.bucket, "YELLOW")
        denial = next(d for d in seam.denials
                      if d["rule"] == "A-GEOMETRY-UNVERIFIED")
        self.assertEqual(denial["evidence"]["missing_fields"],
                         ["y_overlap"])

    def test_low_seam_score_demotes_red(self):
        _m, _o, _oo, seams, _c = self.compile_with(
            self.green_census(score=69))
        seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
        self.assertEqual(seam.bucket, "RED")
        self.assertIn("S-SCORE", [d["rule"] for d in seam.denials])

    def test_linedef_cap_is_measured_u16_ceiling(self):
        # R36: assumed 10000 replaced by measured 65535
        # (ClusterPlan.MAX_CLUSTER_LINEDEFS mirror).
        self.assertEqual(az.MAX_CLUSTER_LINEDEFS, 65535)

    def test_rust_join_size_does_not_split(self):
        # 21359 + 21359 = 42718, the RUST MAP13>MAP14 join the
        # old assumed cap held RED: now joins, no C-LINEDEF-CAP.
        data = self.green_census()
        data["maps"][0]["linedefs"] = 21359
        data["maps"][1]["linedefs"] = 21359
        _m, _o, _oo, seams, clusters = self.compile_with(data)
        seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
        self.assertNotEqual(seam.bucket, "RED")
        self.assertNotIn("C-LINEDEF-CAP",
                         [d["rule"] for d in seam.denials])
        # R49: the joined cluster is the 5-map mainline.
        self.assertIn(["E1:E1M1", "E1:E1M2", "E1:E1M3",
                       "E1:E1M4", "E1:E1M5"], clusters[0])

    def test_linedef_cap_splits_cluster_red(self):
        data = self.green_census()
        data["maps"][0]["linedefs"] = 40000
        data["maps"][1]["linedefs"] = 30000
        _m, _o, _oo, seams, clusters = self.compile_with(data)
        seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
        self.assertEqual(seam.bucket, "RED")
        denial = next(d for d in seam.denials
                      if d["rule"] == "C-LINEDEF-CAP")
        self.assertEqual(denial["evidence"]["cluster_linedefs"], 70000)
        self.assertIn(["E1:E1M1"], clusters[0])
        # R49: remainder still joins over the lifted skip.
        self.assertIn(["E1:E1M2", "E1:E1M3", "E1:E1M4",
                       "E1:E1M5"], clusters[0])

    def test_shelf_span_splits_cluster_red(self):
        data = self.green_census()
        data["maps"][0]["width"] = 40000
        data["maps"][1]["width"] = 40000
        _m, _o, _oo, seams, _c = self.compile_with(data)
        seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
        self.assertEqual(seam.bucket, "RED")
        self.assertIn("C-SHELF-SPAN",
                      [d["rule"] for d in seam.denials])

    def test_census_mirror_never_weaker_than_engine(self):
        # R40 lane E4: shapes that smuggled GREEN/YELLOW-
        # AIRLOCK past the census mirror while SeamCorridor
        # denies them. Signed floor step gates by magnitude
        # (engine abs); option/count/headroom claims outside
        # their physical ranges fail closed at load.
        _m, _o, _oo, seams, _c = self.compile_with(
            self.green_census(good_geometry(floor_step=-1000)))
        seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
        self.assertEqual(seam.bucket, "RED")
        self.assertIn("G-FLOOR-STEP",
                      [d["rule"] for d in seam.denials])
        _m, _o, _oo, seams, _c = self.compile_with(
            self.green_census(good_geometry(floor_step=-24)))
        self.assertEqual(
            seam_between(seams, "E1:E1M1", "E1:E1M2").bucket,
            "GREEN")
        for over in ({"portal_width": -10000, "y_overlap": 8},
                     {"portal_width": 63},
                     {"portal_width": 65},
                     {"portal_width": 258},
                     {"min_stub": -10000, "y_overlap": 8},
                     {"min_stub": 7},
                     {"min_stub": 257},
                     {"trigger_count": -1},
                     {"trigger_assemblies": -5},
                     {"trigger_assembly_segments": -1},
                     {"airlock_front_min_headroom": -5,
                      "airlock_proven": True, "clearance": 40},
                     {"airlock_front_min_headroom": -1},
                     {"airlock_trigger_min_unit_max_headroom":
                      -1}):
            with self.assertRaises(az.Fail, msg=over):
                self.compile_with(
                    self.green_census(good_geometry(**over)))
        # Zero assemblies beside a recorded trigger line, or
        # more assemblies than lines: inconsistent, RED/host,
        # never GREEN and never airlock however claimed.
        for over in ({"trigger_assemblies": 0},
                     {"trigger_assemblies": 2},
                     {"trigger_assemblies": 0,
                      "airlock_proven": True,
                      "trigger_east_edge_vertical_one_sided":
                      False}):
            _m, _o, _oo, seams, _c = self.compile_with(
                self.green_census(good_geometry(**over)))
            seam = seam_between(seams, "E1:E1M1", "E1:E1M2")
            self.assertEqual(seam.bucket, "RED", over)
            self.assertEqual(seam.fallback_mode, "host", over)
            self.assertIn("G-TRIGGER-ASSEMBLY",
                          [d["rule"] for d in seam.denials])

    def test_sigil_hard_seams_never_graft_or_airlock(self):
        # R41 lane SIGIL, R64 verified legs: E5/E6 naming
        # is assumed; even a perfect census (full geometry
        # + proven airlock) cannot graft/airlock/join the
        # secret, secret-return, boss-exit, bridge, or
        # boundary seams. Mainline SIGIL seams stay
        # census-eligible only (GREEN = eligible to
        # attempt, not grafted).
        hard = [
            ("E5:E5M6", "E5:E5M9", "H-SECRET"),
            ("E5:E5M9", "E5:E5M7", "H-SECRET-RETURN"),
            ("E5:E5M7", "E5:E5M8", "H-BOSS-EXIT"),
            ("E5:E5M8", "E6:E6M1", "H-BRIDGE"),
            ("E5:E5M5", "E5:E5M6", "O-BOUNDARY"),
            ("E6:E6M3", "E6:E6M9", "H-SECRET"),
            ("E6:E6M9", "E6:E6M4", "H-SECRET-RETURN"),
            ("E6:E6M4", "E6:E6M5", "O-BOUNDARY"),
            ("E6:E6M7", "E6:E6M8", "H-BOSS-EXIT"),
            ("E6:E6M8", "DOOM2:MAP01", "H-BRIDGE"),
        ]
        maps = [{"id": m, "linedefs": 100, "width": 1024,
                 "height": 1024}
                for pair in hard + [("E5:E5M1", "E5:E5M2", "")]
                for m in pair[:2]]
        census = {
            "maps": list({m["id"]: m for m in maps}.values()),
            "seams": [{"src": s, "dst": d, "seam_score": 100,
                       "geometry": good_geometry(
                           airlock_proven=True)}
                      for s, d, _r in hard]
                     + [{"src": "E5:E5M1", "dst": "E5:E5M2",
                         "seam_score": 100,
                         "geometry": good_geometry()}],
        }
        _m, _o, _oo, seams, clusters = self.compile_with(census)
        for src, dst, rule in hard:
            seam = seam_between(seams, src, dst)
            self.assertEqual(seam.bucket, "RED", seam.id)
            self.assertEqual(seam.fallback_mode, "host", seam.id)
            self.assertFalse(seam.cluster_join, seam.id)
            self.assertIn(rule, [d["rule"] for d in seam.denials],
                          seam.id)
        self.assertEqual(
            seam_between(seams, "E5:E5M1", "E5:E5M2").bucket,
            "GREEN")
        # No cluster joins across a SIGIL hard seam.
        for op_clusters in clusters:
            for origins in op_clusters:
                for src, dst in zip(origins, origins[1:]):
                    self.assertNotIn(
                        (src, dst),
                        [(s, d) for s, d, _r in hard])

    def test_unknown_map_or_seam_fails_closed(self):
        with self.assertRaises(az.Fail):
            self.compile_with({"maps": [{"id": "E9:E9M1",
                                         "linedefs": 1}]})
        with self.assertRaises(az.Fail):
            self.compile_with({"seams": [{"src": "E1:E1M1",
                                          "dst": "E1:E1M5"}]})
        with self.assertRaises(az.Fail):
            self.compile_with({"maps": [{"id": "E1:E1M1",
                                         "linedefs": True}]})
        with self.assertRaises(az.Fail):
            self.compile_with({"maps": [{"id": "E1:E1M1",
                                         "linedefs": 1, "bogus": 2}]})


class ManifestEmitTest(unittest.TestCase):
    def _tampered_check(self, mutate):
        import hashlib
        with tempfile.TemporaryDirectory() as td:
            out = os.path.join(td, "a")
            self.assertEqual(az.main(
                ["auto_stitch", "compile", "--out", out]), 0)
            name, doc = mutate(out)
            data = json.dumps(doc, sort_keys=True,
                              separators=(",", ":")).encode()
            with open(os.path.join(out, name), "wb") as fh:
                fh.write(data)
            index_path = os.path.join(out, "index.json")
            with open(index_path) as fh:
                index = json.load(fh)
            index["files"][name] = hashlib.sha256(data).hexdigest()
            with open(index_path, "w") as fh:
                json.dump(index, fh)
            return az.main(["auto_stitch", "check", "--out", out])

    def _load(self, out, name):
        with open(os.path.join(out, name)) as fh:
            return json.load(fh)

    def test_check_rejects_dropped_adjacent_reach_unit(self):
        # R78 LOW: cmd_check re-derived the assembly count
        # as len(units), so dropping a unit from a
        # re-hashed manifest tautologically passed. Seam
        # records now echo trigger_assemblies; dropping a
        # unit (echo untouched) must fail check.
        import hashlib
        unit = {"trigger_kind": "switch", "front_headroom": 32,
                "alcove_static": True, "neighbour_headroom": 120,
                "neighbour_secret": False,
                "opening_impassable": False, "opening_width": 64,
                "alcove_depth": 16, "entry_path": "sector-graph"}
        geom = good_geometry(
            trigger_count=2, trigger_assemblies=2,
            trigger_assembly_choice=True,
            trigger_assembly_grouping="unified-all",
            trigger_assembly_segments=2,
            trigger_east_edge_vertical_one_sided=False,
            airlock_proven=True,
            airlock_front_min_headroom=32,
            airlock_trigger_min_unit_max_headroom=32,
            airlock_adjacent_reach_units=[dict(unit), dict(unit)])
        census = {
            "maps": [{"id": "E1:E1M1", "linedefs": 486,
                      "width": 2048, "height": 1536},
                     {"id": "E1:E1M2", "linedefs": 1033,
                      "width": 3072, "height": 2048}],
            "seams": [{"src": "E1:E1M1", "dst": "E1:E1M2",
                       "seam_score": 89, "geometry": geom}],
        }
        with tempfile.TemporaryDirectory() as td:
            out = os.path.join(td, "a")
            self.assertEqual(az.main(
                ["auto_stitch", "compile", "--census",
                 census_file(self, census), "--out", out]), 0)
            self.assertEqual(az.main(
                ["auto_stitch", "check", "--out", out]), 0)
            doc = self._load(out, "op-01.json")
            seam = next(x for x in doc["seams"]
                        if x["id"] == "SEAM:E1:E1M1>E1:E1M2")
            self.assertEqual(seam["bucket"], "YELLOW-AIRLOCK")
            self.assertEqual(seam["trigger_assemblies"], 2)
            seam["airlock_adjacent_reach_units"].pop()
            data = json.dumps(doc, sort_keys=True,
                              separators=(",", ":")).encode()
            with open(os.path.join(out, "op-01.json"), "wb") as fh:
                fh.write(data)
            index_path = os.path.join(out, "index.json")
            with open(index_path) as fh:
                index = json.load(fh)
            index["files"]["op-01.json"] = \
                hashlib.sha256(data).hexdigest()
            with open(index_path, "w") as fh:
                json.dump(index, fh)
            self.assertEqual(az.main(
                ["auto_stitch", "check", "--out", out]), 1)

    def test_check_rejects_coordinated_assembly_tamper(self):
        # R78 re-review LOW residual: dropping one adjacent-
        # reach unit AND setting trigger_assemblies=1 passed
        # check (rc0) although the echoed grouping stayed
        # unified-all with segments=2 -- a combo compile's
        # audit_geometry denies (unified-all requires
        # assemblies > 1). cmd_check must cross-validate the
        # echoed assemblies/grouping/segments (and the
        # trigger_count/choice echoes) on proof-bearing
        # GREEN/YELLOW-AIRLOCK seams, mirroring audit_geometry.
        import hashlib
        unit = {"trigger_kind": "switch", "front_headroom": 32,
                "alcove_static": True, "neighbour_headroom": 120,
                "neighbour_secret": False,
                "opening_impassable": False, "opening_width": 64,
                "alcove_depth": 16, "entry_path": "sector-graph"}

        def census_with(**over):
            geom = good_geometry(
                trigger_count=2, trigger_assemblies=2,
                trigger_assembly_choice=True,
                trigger_assembly_grouping="unified-all",
                trigger_assembly_segments=2,
                trigger_east_edge_vertical_one_sided=False,
                airlock_proven=True,
                airlock_front_min_headroom=32,
                airlock_trigger_min_unit_max_headroom=32,
                airlock_adjacent_reach_units=[dict(unit),
                                              dict(unit)])
            geom.update(over)
            return {
                "maps": [{"id": "E1:E1M1", "linedefs": 486,
                          "width": 2048, "height": 1536},
                         {"id": "E1:E1M2", "linedefs": 1033,
                          "width": 3072, "height": 2048}],
                "seams": [{"src": "E1:E1M1", "dst": "E1:E1M2",
                           "seam_score": 89, "geometry": geom}],
            }

        def compile_and_check(census, mutate=None):
            with tempfile.TemporaryDirectory() as td:
                out = os.path.join(td, "a")
                self.assertEqual(az.main(
                    ["auto_stitch", "compile", "--census",
                     census_file(self, census), "--out", out]), 0)
                doc = self._load(out, "op-01.json")
                seam = next(x for x in doc["seams"]
                            if x["id"] == "SEAM:E1:E1M1>E1:E1M2")
                if mutate is not None:
                    mutate(seam)
                    data = json.dumps(
                        doc, sort_keys=True,
                        separators=(",", ":")).encode()
                    with open(os.path.join(out, "op-01.json"),
                              "wb") as fh:
                        fh.write(data)
                    index_path = os.path.join(out, "index.json")
                    with open(index_path) as fh:
                        index = json.load(fh)
                    index["files"]["op-01.json"] = \
                        hashlib.sha256(data).hexdigest()
                    with open(index_path, "w") as fh:
                        json.dump(index, fh)
                rc = az.main(["auto_stitch", "check",
                              "--out", out])
                return seam["bucket"], rc

        # Untampered unified-all airlock passes.
        self.assertEqual(compile_and_check(census_with()),
                         ("YELLOW-AIRLOCK", 0))

        def coordinated_drop(seam):
            seam["airlock_adjacent_reach_units"].pop()
            seam["trigger_assemblies"] = 1
        self.assertEqual(
            compile_and_check(census_with(), coordinated_drop),
            ("YELLOW-AIRLOCK", 1))
        # Other audit_geometry-denied combos on the same
        # proof-bearing seam fail closed however re-hashed:
        # segments over trigger_count, perimeter under 3,
        # unified-all without the explicit choice, single
        # grouping with 2 segments, assemblies over count.
        for over in ({"trigger_assembly_segments": 3},
                     {"trigger_assembly_grouping":
                      "closed-perimeter"},
                     {"trigger_assembly_choice": False},
                     {"trigger_assembly_grouping": "single"},
                     {"trigger_assemblies": 3}):
            def mutate(seam, over=over):
                seam.update(over)
            self.assertEqual(
                compile_and_check(census_with(), mutate)[1], 1,
                over)
        # A legitimately inconsistent census compiles RED/host
        # (that inconsistency is why it is RED); check must
        # not reject compile's own RED output.
        self.assertEqual(
            compile_and_check(census_with(
                trigger_assemblies=1,
                airlock_adjacent_reach_units=[dict(unit)])),
            ("RED", 0))

    def test_check_rejects_final4_reviewed_choice_tamper(self):
        # R79: the converted TNT MAP26>MAP27 shape
        # (unified-all, standable W1 + reviewed-choice S1
        # alcove with recorded evidence) compiles
        # YELLOW-AIRLOCK and checks rc0; coordinated
        # tamper of the re-hashed manifest -- drop the
        # alcove unit AND set trigger_assemblies=1, or
        # strip/blank the entry_path_evidence -- fails
        # check rc1. Conversion only with evidence.
        import hashlib
        evidence = az.FINAL4_REVIEWED_CHOICE_EVIDENCE
        units = [
            {"trigger_kind": "walk-over", "front_headroom": 128,
             "alcove_static": True, "neighbour_headroom": 112,
             "neighbour_secret": False,
             "opening_impassable": False, "opening_width": 160,
             "alcove_depth": 0, "entry_path": "unproven"},
            {"trigger_kind": "switch", "front_headroom": 54,
             "alcove_static": True, "neighbour_headroom": 70,
             "neighbour_secret": False,
             "opening_impassable": False, "opening_width": 56,
             "alcove_depth": 8, "entry_path": "reviewed-choice",
             "entry_path_evidence": evidence}]
        geom = good_geometry(
            trigger_count=2, trigger_assemblies=2,
            trigger_assembly_choice=True,
            trigger_assembly_grouping="unified-all",
            trigger_assembly_segments=2,
            trigger_east_edge_vertical_one_sided=False,
            airlock_proven=True,
            airlock_front_min_headroom=54,
            airlock_trigger_min_unit_max_headroom=54,
            airlock_adjacent_reach_units=units)
        census = {"seams": [{"src": "TNT:MAP26",
                             "dst": "TNT:MAP27",
                             "seam_score": 89, "geometry": geom}]}

        def compile_and_check(mutate=None):
            with tempfile.TemporaryDirectory() as td:
                out = os.path.join(td, "a")
                self.assertEqual(az.main(
                    ["auto_stitch", "compile", "--census",
                     census_file(self, census), "--out", out]), 0)
                name = doc = seam = None
                for fname in sorted(os.listdir(out)):
                    if not fname.startswith("op-"):
                        continue
                    cand = self._load(out, fname)
                    hit = [x for x in cand["seams"]
                           if x["id"] ==
                           "SEAM:TNT:MAP26>TNT:MAP27"]
                    if hit:
                        name, doc, seam = fname, cand, hit[0]
                        break
                self.assertIsNotNone(seam)
                self.assertEqual(seam["bucket"],
                                 "YELLOW-AIRLOCK")
                if mutate is not None:
                    mutate(seam)
                    data = json.dumps(
                        doc, sort_keys=True,
                        separators=(",", ":")).encode()
                    with open(os.path.join(out, name),
                              "wb") as fh:
                        fh.write(data)
                    index_path = os.path.join(out, "index.json")
                    with open(index_path) as fh:
                        index = json.load(fh)
                    index["files"][name] = \
                        hashlib.sha256(data).hexdigest()
                    with open(index_path, "w") as fh:
                        json.dump(index, fh)
                return az.main(["auto_stitch", "check",
                                "--out", out])

        self.assertEqual(compile_and_check(), 0)

        def coordinated_drop(seam):
            seam["airlock_adjacent_reach_units"].pop()
            seam["trigger_assemblies"] = 1
        self.assertEqual(compile_and_check(coordinated_drop), 1)

        def strip_evidence(seam):
            del seam["airlock_adjacent_reach_units"][1][
                "entry_path_evidence"]
        self.assertEqual(compile_and_check(strip_evidence), 1)

        def blank_evidence(seam):
            seam["airlock_adjacent_reach_units"][1][
                "entry_path_evidence"] = "   "
        self.assertEqual(compile_and_check(blank_evidence), 1)

    def test_check_rejects_intra_operation_map_reorder(self):
        # R50 leftover / R74: placement was recorded as a dict, so
        # swapping two route_maps inside one operation (re-hashed)
        # passed check -- probed identical for E1 (op-01) and E5
        # (op-07) at d9c90cc. Route order is campaign order; the
        # generic operation-order check must reject reorder of
        # route_maps, branch_maps and maps[] in any operation.
        for op_file in ("op-01.json", "op-07.json"):
            def swap_route(out, op_file=op_file):
                doc = self._load(out, op_file)
                doc["route_maps"][0], doc["route_maps"][1] = \
                    doc["route_maps"][1], doc["route_maps"][0]
                return op_file, doc
            self.assertEqual(self._tampered_check(swap_route), 1,
                             op_file)

            def reverse_route(out, op_file=op_file):
                doc = self._load(out, op_file)
                doc["route_maps"] = doc["route_maps"][::-1]
                return op_file, doc
            self.assertEqual(self._tampered_check(reverse_route), 1,
                             op_file)

            def swap_maps(out, op_file=op_file):
                doc = self._load(out, op_file)
                doc["maps"][0], doc["maps"][1] = \
                    doc["maps"][1], doc["maps"][0]
                return op_file, doc
            self.assertEqual(self._tampered_check(swap_maps), 1,
                             op_file)

        # An operation with branch maps: swapping them also fails.
        def swap_branches(out):
            for name in sorted(os.listdir(out)):
                if name.startswith("op-"):
                    doc = self._load(out, name)
                    if len(doc["branch_maps"]) >= 2:
                        doc["branch_maps"][0], doc["branch_maps"][1] = \
                            doc["branch_maps"][1], doc["branch_maps"][0]
                        return name, doc
            raise AssertionError("no op with 2+ branch maps")
        self.assertEqual(self._tampered_check(swap_branches), 1)

        # Cross-chapter swap inside one operation (op-02 spans
        # E1/E2): relative per-chapter order is unchanged, so only
        # the exact generic sequence catches it.
        def cross_chapter(out):
            doc = self._load(out, "op-02.json")
            i = doc["route_maps"].index("E1:E1M8")
            j = doc["route_maps"].index("E2:E2M1")
            doc["route_maps"][i], doc["route_maps"][j] = \
                doc["route_maps"][j], doc["route_maps"][i]
            return "op-02.json", doc
        self.assertEqual(self._tampered_check(cross_chapter), 1)

    def test_compile_check_roundtrip_deterministic(self):
        with tempfile.TemporaryDirectory() as td:
            out1, out2 = os.path.join(td, "a"), os.path.join(td, "b")
            self.assertEqual(az.main(["auto_stitch", "compile",
                                      "--out", out1]), 0)
            self.assertEqual(az.main(["auto_stitch", "compile",
                                      "--out", out2]), 0)
            self.assertEqual(az.main(["auto_stitch", "check",
                                      "--out", out1]), 0)
            names = sorted(os.listdir(out1))
            self.assertEqual(len(names), 33)  # 30 ops + index + 2 reports
            for name in names:
                with open(os.path.join(out1, name), "rb") as fh:
                    a = fh.read()
                with open(os.path.join(out2, name), "rb") as fh:
                    self.assertEqual(a, fh.read(), name)
            with open(os.path.join(out1, "index.json")) as fh:
                index = json.load(fh)
            self.assertEqual(index["totals"]["maps"], 196)
            self.assertEqual(index["totals"]["operations"], 30)
            with open(os.path.join(out1, "denial-report.json")) as fh:
                report = json.load(fh)
            grouped = sum(g["count"] for g in report["groups"])
            self.assertEqual(grouped, index["totals"]["denials"])
            # R31 RED-by-rule grouping, default census: 108 (R49)
            # structural RED, overlap explicit (29 boundary
            # seams, 21 sole-rule; 8 also carry a hard break).
            red = {g["rule"]: g for g in report["red_groups"]}
            self.assertEqual(len(red["H-MASTER"]["seams"]), 21)
            self.assertEqual(red["H-MASTER"]["sole_rule_seams"], 21)
            self.assertEqual(len(red["O-BOUNDARY"]["seams"]), 29)
            self.assertEqual(
                red["O-BOUNDARY"]["sole_rule_seams"], 21)
            red_ids = set()
            for g in report["red_groups"]:
                red_ids.update(g["seams"])
            self.assertEqual(len(red_ids), 108)
            decomp = report["red_decomposition"]
            self.assertEqual(decomp["structural"]["seams"], 108)
            self.assertEqual(decomp["mainline"]["seams"], 0)

    def test_check_rejects_airlock_without_unit_max_proof(self):
        # R38: a YELLOW-AIRLOCK manifest seam whose trigger-
        # unit min-of-max is edited below 56 (hash re-bound, so only
        # the semantic gate can catch it) fails check.
        import hashlib
        census = {
            "maps": [
                {"id": "E1:E1M1", "linedefs": 486,
                 "width": 2048, "height": 1536},
                {"id": "E1:E1M2", "linedefs": 1033,
                 "width": 3072, "height": 2048},
            ],
            "seams": [{"src": "E1:E1M1", "dst": "E1:E1M2",
                       "seam_score": 89,
                       "geometry": good_geometry(
                           trigger_east_edge_vertical_one_sided=False,
                           airlock_proven=True,
                           airlock_front_min_headroom=48,
                           airlock_trigger_min_unit_max_headroom=128)}],
        }
        with tempfile.TemporaryDirectory() as td:
            out = os.path.join(td, "a")
            path = census_file(self, census)
            self.assertEqual(az.main(
                ["auto_stitch", "compile", "--census", path,
                 "--out", out]), 0)
            self.assertEqual(az.main(
                ["auto_stitch", "check", "--out", out]), 0)
            op_path = os.path.join(out, "op-01.json")
            with open(op_path) as fh:
                doc = json.load(fh)
            seam = next(x for x in doc["seams"]
                        if x["id"] == "SEAM:E1:E1M1>E1:E1M2")
            self.assertEqual(seam["bucket"], "YELLOW-AIRLOCK")
            seam["airlock_trigger_min_unit_max_headroom"] = 55
            data = json.dumps(doc, sort_keys=True,
                              separators=(",", ":")).encode()
            with open(op_path, "wb") as fh:
                fh.write(data)
            index_path = os.path.join(out, "index.json")
            with open(index_path) as fh:
                index = json.load(fh)
            index["files"]["op-01.json"] = \
                hashlib.sha256(data).hexdigest()
            with open(index_path, "w") as fh:
                json.dump(index, fh)
            self.assertEqual(az.main(
                ["auto_stitch", "check", "--out", out]), 1)
            # R40 lane E4: nonsense negative pool minimum
            # (only -1/-1 is the no-sector sentinel) also
            # fails check however the bucket reads.
            seam["airlock_trigger_min_unit_max_headroom"] = 128
            seam["airlock_front_min_headroom"] = -5
            data = json.dumps(doc, sort_keys=True,
                              separators=(",", ":")).encode()
            with open(op_path, "wb") as fh:
                fh.write(data)
            index["files"]["op-01.json"] = \
                hashlib.sha256(data).hexdigest()
            with open(index_path, "w") as fh:
                json.dump(index, fh)
            self.assertEqual(az.main(
                ["auto_stitch", "check", "--out", out]), 1)

    def test_check_rejects_sigil_hard_seam_and_cluster_claims(self):
        # R41 lane SIGIL: check validated seams but never
        # clusters, and hard breaks were caught only when
        # the denial report disagreed. A re-hashed manifest
        # claiming one GREEN cluster across the SIGIL
        # boss-exit + secret seams passed; flipping the
        # R64 verified E5M6>E5M9 secret seam itself to
        # GREEN (report and totals edited to agree) must
        # also fail: secret never co-resident, GREEN
        # true-graft-only, airlock NOT GRAFTED.
        import hashlib

        def rewrite(out, name, doc):
            data = json.dumps(doc, sort_keys=True,
                              separators=(",", ":")).encode()
            with open(os.path.join(out, name), "wb") as fh:
                fh.write(data)
            index_path = os.path.join(out, "index.json")
            with open(index_path) as fh:
                index = json.load(fh)
            index["files"][name] = hashlib.sha256(data).hexdigest()
            with open(index_path, "w") as fh:
                json.dump(index, fh)
            return index

        with tempfile.TemporaryDirectory() as td:
            out = os.path.join(td, "a")
            self.assertEqual(az.main(
                ["auto_stitch", "compile", "--out", out]), 0)
            self.assertEqual(az.main(
                ["auto_stitch", "check", "--out", out]), 0)
            op_path = os.path.join(out, "op-08.json")
            with open(op_path) as fh:
                doc = json.load(fh)
            doc["clusters"] = [{
                "id": "OP08-C1",
                "origins": ["E5:E5M6", "E5:E5M7", "E5:E5M8",
                            "E5:E5M9"],
                "bucket": "GREEN", "linedefs": 100,
                "shelf_span_x": 100}]
            rewrite(out, "op-08.json", doc)
            self.assertEqual(az.main(
                ["auto_stitch", "check", "--out", out]), 1)

        with tempfile.TemporaryDirectory() as td:
            out = os.path.join(td, "a")
            self.assertEqual(az.main(
                ["auto_stitch", "compile", "--out", out]), 0)
            op_path = os.path.join(out, "op-08.json")
            with open(op_path) as fh:
                doc = json.load(fh)
            seam = next(x for x in doc["seams"]
                        if x["id"] == "SEAM:E5:E5M6>E5:E5M9")
            seam.update(
                bucket="GREEN", fallback_mode="graft",
                denials=[], cluster_join=True,
                sector_exit_triggers=0,
                trigger_assembly_segments=1,
                trigger_assembly_grouping="single",
                airlock_front_min_headroom=128,
                airlock_trigger_min_unit_max_headroom=128)
            doc["seam_buckets"]["RED"] -= 1
            doc["seam_buckets"]["GREEN"] += 1
            rewrite(out, "op-08.json", doc)
            # Make report + totals agree, so only the
            # semantic hard-break gate can catch it.
            report_path = os.path.join(out, "denial-report.json")
            with open(report_path) as fh:
                report = json.load(fh)
            for group in report["red_groups"]:
                if seam["id"] in group["seams"]:
                    group["seams"].remove(seam["id"])
                    if len(group["seams"]) == 0:
                        group["sole_rule_seams"] = 0
            report["red_groups"] = [
                g for g in report["red_groups"] if g["seams"]]
            structural = report["red_decomposition"]["structural"]
            structural["seams"] -= 1
            for group in structural["rules"]:
                if seam["id"] in group["seams"]:
                    group["seams"].remove(seam["id"])
            structural["rules"] = [
                g for g in structural["rules"] if g["seams"]]
            rewrite(out, "denial-report.json", report)
            index_path = os.path.join(out, "index.json")
            with open(index_path) as fh:
                index = json.load(fh)
            index["totals"]["seam_buckets"]["RED"] -= 1
            index["totals"]["seam_buckets"]["GREEN"] += 1
            index["totals"]["denials"] -= 1
            with open(index_path, "w") as fh:
                json.dump(index, fh)
            self.assertEqual(az.main(
                ["auto_stitch", "check", "--out", out]), 1)

    def test_check_rejects_tampered_manifest(self):
        with tempfile.TemporaryDirectory() as td:
            out = os.path.join(td, "a")
            self.assertEqual(az.main(["auto_stitch", "compile",
                                      "--out", out]), 0)
            with open(os.path.join(out, "op-01.json"), "a") as fh:
                fh.write(" ")
            self.assertEqual(az.main(["auto_stitch", "check",
                                      "--out", out]), 1)



class NerveGuardsTest(unittest.TestCase):
    """R43 lane NERVE (separate class for integrator merge).

    Plan data only: NRFTL 9 maps MAP01..MAP09 (naming
    assumed), MAP09 finale by generic rule, no in-chapter
    secret leg listed (fail closed); the sole secret overlay
    is the Master pair at LEVEL4 (Express Elevator + nested
    Bad Dream, return MAP05). No secret/boss is invented.
    """

    HARD = [
        ("DOOM2:MAP30", "NRFTL:MAP01", "H-BRIDGE"),
        ("NRFTL:MAP04", "BRANCH:The Express Elevator to Hell",
         "H-MASTER"),
        ("BRANCH:The Express Elevator to Hell",
         "BRANCH:Bad Dream", "H-MASTER"),
        ("BRANCH:The Express Elevator to Hell", "NRFTL:MAP05",
         "H-MASTER-RETURN"),
        ("BRANCH:Bad Dream", "NRFTL:MAP05", "H-MASTER-RETURN"),
        ("NRFTL:MAP05", "NRFTL:MAP06", "O-BOUNDARY"),
        ("NRFTL:MAP08", "NRFTL:MAP09", "H-BOSS-EXIT"),
        ("NRFTL:MAP09", "PLUTONIA:MAP01", "H-BRIDGE"),
    ]

    def compile_with(self, data):
        return az.compile_all(census_file(self, data))

    def test_nerve_hard_seams_never_graft_or_airlock(self):
        pairs = self.HARD + [("NRFTL:MAP01", "NRFTL:MAP02", "")]
        maps = [{"id": m, "linedefs": 100, "width": 1024,
                 "height": 1024}
                for pair in pairs for m in pair[:2]]
        census = {
            "maps": list({m["id"]: m for m in maps}.values()),
            "seams": [{"src": s, "dst": d, "seam_score": 100,
                       "geometry": good_geometry(
                           airlock_proven=True)}
                      for s, d, _r in pairs],
        }
        _m, _o, _oo, seams, clusters = self.compile_with(census)
        for src, dst, rule in self.HARD:
            seam = seam_between(seams, src, dst)
            self.assertEqual(seam.bucket, "RED", seam.id)
            self.assertEqual(seam.fallback_mode, "host", seam.id)
            self.assertFalse(seam.cluster_join, seam.id)
            self.assertIn(rule, [d["rule"] for d in seam.denials],
                          seam.id)
        # Mainline stays census-eligible only (not grafted).
        self.assertEqual(
            seam_between(seams, "NRFTL:MAP01",
                         "NRFTL:MAP02").bucket, "GREEN")
        for op_clusters in clusters:
            for origins in op_clusters:
                for src, dst in zip(origins, origins[1:]):
                    self.assertNotIn(
                        (src, dst),
                        [(s, d) for s, d, _r in self.HARD])

    def test_nerve_no_invented_secret_leg_or_map(self):
        # No NRFTL secret leg is plan data: a census seam
        # inventing one (host, return, or finale-as-secret),
        # or an invented tenth/LEVEL map, fails closed.
        for src, dst in (("NRFTL:MAP04", "NRFTL:MAP09"),
                         ("NRFTL:MAP09", "NRFTL:MAP05"),
                         ("NRFTL:MAP08", "NRFTL:MAP05")):
            with self.assertRaises(az.Fail, msg=(src, dst)):
                self.compile_with({"seams": [
                    {"src": src, "dst": dst, "seam_score": 100,
                     "geometry": good_geometry(
                         airlock_proven=True)}]})
        for mid in ("NRFTL:MAP10", "NRFTL:LEVEL9"):
            with self.assertRaises(az.Fail, msg=mid):
                self.compile_with({"maps": [
                    {"id": mid, "linedefs": 1}]})

    def _tampered_check(self, mutate):
        """Compile default, mutate one op doc, re-hash, check."""
        import hashlib
        with tempfile.TemporaryDirectory() as td:
            out = os.path.join(td, "a")
            self.assertEqual(az.main(
                ["auto_stitch", "compile", "--out", out]), 0)
            self.assertEqual(az.main(
                ["auto_stitch", "check", "--out", out]), 0)
            name, doc = mutate(out)
            data = json.dumps(doc, sort_keys=True,
                              separators=(",", ":")).encode()
            with open(os.path.join(out, name), "wb") as fh:
                fh.write(data)
            index_path = os.path.join(out, "index.json")
            with open(index_path) as fh:
                index = json.load(fh)
            index["files"][name] = hashlib.sha256(data).hexdigest()
            with open(index_path, "w") as fh:
                json.dump(index, fh)
            return az.main(["auto_stitch", "check", "--out", out])

    @staticmethod
    def _load(out, name):
        with open(os.path.join(out, name)) as fh:
            return json.load(fh)

    def test_check_rejects_nerve_relabelled_boss_exit(self):
        # R43: check trusted written kind/kinds, so the
        # boss-exit relabelled mainline passed before this
        # guard even with bucket flipped GREEN. Structure is
        # re-derived; relabel alone now fails closed.
        def mutate(out):
            doc = self._load(out, "op-17.json")
            seam = next(x for x in doc["seams"] if x["id"] ==
                        "SEAM:NRFTL:MAP08>NRFTL:MAP09")
            seam.update(kind="mainline", kinds=["mainline"],
                        bucket="GREEN", fallback_mode="graft",
                        denials=[], cluster_join=True,
                        sector_exit_triggers=0,
                        trigger_assembly_segments=1,
                        trigger_assembly_grouping="single",
                        airlock_front_min_headroom=128,
                        airlock_trigger_min_unit_max_headroom=128)
            return "op-17.json", doc
        self.assertEqual(self._tampered_check(mutate), 1)

    def test_check_rejects_nerve_invented_or_deleted_seam(self):
        def invent(out):
            doc = self._load(out, "op-16.json")
            doc["seams"].append({
                "id": "SEAM:NRFTL:MAP04>NRFTL:MAP09",
                "src": "NRFTL:MAP04", "dst": "NRFTL:MAP09",
                "kind": "secret", "kinds": ["secret"],
                "bucket": "RED", "fallback_mode": "host",
                "operation": "OP16", "dst_operation": "OP17",
                "operation_boundary": False,
                "cluster_join": False,
                "denials": [{"rule": "H-SECRET",
                             "reason": "invented",
                             "evidence": {}}]})
            return "op-16.json", doc
        self.assertEqual(self._tampered_check(invent), 1)

        def delete(out):
            doc = self._load(out, "op-16.json")
            doc["seams"] = [s for s in doc["seams"] if s["id"] !=
                            "SEAM:NRFTL:MAP04>"
                            "BRANCH:The Express Elevator to Hell"]
            return "op-16.json", doc
        self.assertEqual(self._tampered_check(delete), 1)

    def test_check_rejects_nerve_role_host_and_numerics(self):
        def role(out):
            doc = self._load(out, "op-17.json")
            m = next(x for x in doc["maps"]
                     if x["id"] == "NRFTL:MAP09")
            m["role"] = "secret"  # finale is not a secret map
            return "op-17.json", doc
        self.assertEqual(self._tampered_check(role), 1)

        def host(out):
            doc = self._load(out, "op-16.json")
            m = next(x for x in doc["maps"] if x["id"] ==
                     "BRANCH:The Express Elevator to Hell")
            m["host_map"] = "LEVEL9"  # plan host is LEVEL4
            return "op-16.json", doc
        self.assertEqual(self._tampered_check(host), 1)

        def negative(out):
            doc = self._load(out, "op-17.json")
            m = next(x for x in doc["maps"]
                     if x["id"] == "NRFTL:MAP09")
            m["linedefs"] = -1  # sentinel is not a census count
            return "op-17.json", doc
        self.assertEqual(self._tampered_check(negative), 1)

        def bool_count(out):
            doc = self._load(out, "op-16.json")
            seam = next(x for x in doc["seams"] if x["id"] ==
                        "SEAM:NRFTL:MAP01>NRFTL:MAP02")
            seam["sector_exit_triggers"] = True
            return "op-16.json", doc
        self.assertEqual(self._tampered_check(bool_count), 1)


class Doom2GuardsTest(unittest.TestCase):
    """R44 lane DOOM2 (separate class for integrator merge).

    Plan data only (Campaign.kt / CampaignMaps): DOOM2 is
    32 maps MAP01..MAP32 between E6 and NRFTL, MAP30 is
    the finale, the verified secret legs are
    MAP15->MAP31->MAP16 with nested MAP31->MAP32->MAP16
    (plus the MAP15->MAP16 skip), and 16 Master branches
    host at MAP02..MAP29. No other secret leg/boss is
    invented. R43 re-derived NRFTL structure in check;
    DOOM2 kind/kinds/role were still trusted, so a
    re-hashed manifest relabelling MAP15>MAP31 mainline
    GREEN (totals/report edited to agree), inventing a
    seam, or writing negative/bool numerics passed.
    """

    HARD = [
        ("E6:E6M8", "DOOM2:MAP01", "H-BRIDGE"),
        ("DOOM2:MAP07", "DOOM2:MAP08", "O-BOUNDARY"),
        ("DOOM2:MAP15", "DOOM2:MAP31", "H-SECRET"),
        ("DOOM2:MAP31", "DOOM2:MAP32", "H-SECRET"),
        ("DOOM2:MAP32", "DOOM2:MAP16", "H-SECRET-RETURN"),
        ("DOOM2:MAP31", "DOOM2:MAP16", "H-SECRET-RETURN"),
        ("DOOM2:MAP02", "BRANCH:Attack", "H-MASTER"),
        ("BRANCH:Attack", "DOOM2:MAP03", "H-MASTER-RETURN"),
        ("DOOM2:MAP29", "DOOM2:MAP30", "H-BOSS-EXIT"),
        ("DOOM2:MAP30", "NRFTL:MAP01", "H-BRIDGE"),
    ]

    def compile_with(self, data):
        return az.compile_all(census_file(self, data))

    def test_doom2_hard_seams_never_graft_or_airlock(self):
        pairs = self.HARD + [("DOOM2:MAP22", "DOOM2:MAP23", "")]
        maps = [{"id": m, "linedefs": 100, "width": 1024,
                 "height": 1024}
                for pair in pairs for m in pair[:2]]
        census = {
            "maps": list({m["id"]: m for m in maps}.values()),
            "seams": [{"src": s, "dst": d, "seam_score": 100,
                       "geometry": good_geometry(
                           airlock_proven=True)}
                      for s, d, _r in pairs],
        }
        _m, _o, _oo, seams, clusters = self.compile_with(census)
        for src, dst, rule in self.HARD:
            seam = seam_between(seams, src, dst)
            self.assertEqual(seam.bucket, "RED", seam.id)
            self.assertEqual(seam.fallback_mode, "host", seam.id)
            self.assertFalse(seam.cluster_join, seam.id)
            self.assertIn(rule, [d["rule"] for d in seam.denials],
                          seam.id)
        # Mainline MAP22>MAP23 is census-eligible only with
        # proven geometry (not grafted); the final-4
        # all-low-headroom shape stays RED/host however
        # airlock_proven claims.
        self.assertEqual(
            seam_between(seams, "DOOM2:MAP22",
                         "DOOM2:MAP23").bucket, "GREEN")
        low = self.compile_with({
            "maps": [{"id": m, "linedefs": 100, "width": 1024,
                      "height": 1024}
                     for m in ("DOOM2:MAP22", "DOOM2:MAP23")],
            "seams": [{"src": "DOOM2:MAP22", "dst": "DOOM2:MAP23",
                       "seam_score": 100,
                       "geometry": good_geometry(
                           airlock_proven=True,
                           airlock_front_min_headroom=48,
                           airlock_trigger_min_unit_max_headroom=48)}],
        })[3]
        seam = seam_between(low, "DOOM2:MAP22", "DOOM2:MAP23")
        self.assertEqual(seam.bucket, "RED")
        self.assertEqual(seam.fallback_mode, "host")
        self.assertIn("A-AIRLOCK-HEADROOM",
                      [d["rule"] for d in seam.denials])
        for op_clusters in clusters:
            for origins in op_clusters:
                for src, dst in zip(origins, origins[1:]):
                    self.assertNotIn(
                        (src, dst),
                        [(s, d) for s, d, _r in self.HARD])

    def test_doom2_no_invented_secret_leg_or_map(self):
        # Only MAP15/MAP31 host secret legs: a census seam
        # inventing another (finale-as-host, return to a
        # non-plan map), or an invented MAP33, fails closed.
        for src, dst in (("DOOM2:MAP30", "DOOM2:MAP31"),
                         ("DOOM2:MAP32", "DOOM2:MAP17"),
                         ("DOOM2:MAP01", "DOOM2:MAP32")):
            with self.assertRaises(az.Fail, msg=(src, dst)):
                self.compile_with({"seams": [
                    {"src": src, "dst": dst, "seam_score": 100,
                     "geometry": good_geometry(
                         airlock_proven=True)}]})
        with self.assertRaises(az.Fail):
            self.compile_with({"maps": [
                {"id": "DOOM2:MAP33", "linedefs": 1}]})

    def _tampered_check(self, mutate):
        """Compile default, mutate one op doc, re-hash, check."""
        import hashlib
        with tempfile.TemporaryDirectory() as td:
            out = os.path.join(td, "a")
            self.assertEqual(az.main(
                ["auto_stitch", "compile", "--out", out]), 0)
            self.assertEqual(az.main(
                ["auto_stitch", "check", "--out", out]), 0)
            name, doc = mutate(out)
            data = json.dumps(doc, sort_keys=True,
                              separators=(",", ":")).encode()
            with open(os.path.join(out, name), "wb") as fh:
                fh.write(data)
            index_path = os.path.join(out, "index.json")
            with open(index_path) as fh:
                index = json.load(fh)
            index["files"][name] = hashlib.sha256(data).hexdigest()
            with open(index_path, "w") as fh:
                json.dump(index, fh)
            return az.main(["auto_stitch", "check", "--out", out])

    @staticmethod
    def _load(out, name):
        with open(os.path.join(out, name)) as fh:
            return json.load(fh)

    def test_check_rejects_doom2_relabelled_secret_and_boss(self):
        # R44: check trusted written kind/kinds, so the
        # secret leg / boss-exit relabelled mainline passed
        # before this guard even with bucket flipped GREEN.
        # Structure is re-derived; relabel alone fails.
        for op, seam_id in (
                ("op-13.json", "SEAM:DOOM2:MAP15>DOOM2:MAP31"),
                ("op-13.json", "SEAM:DOOM2:MAP31>DOOM2:MAP32"),
                ("op-15.json", "SEAM:DOOM2:MAP29>DOOM2:MAP30")):
            def mutate(out, op=op, seam_id=seam_id):
                doc = self._load(out, op)
                seam = next(x for x in doc["seams"]
                            if x["id"] == seam_id)
                seam.update(kind="mainline", kinds=["mainline"],
                            bucket="GREEN", fallback_mode="graft",
                            denials=[], cluster_join=True,
                            sector_exit_triggers=0,
                            trigger_assembly_segments=1,
                            trigger_assembly_grouping="single",
                            airlock_front_min_headroom=128,
                            airlock_trigger_min_unit_max_headroom=128)
                return op, doc
            self.assertEqual(self._tampered_check(mutate), 1,
                             seam_id)

    def test_check_rejects_doom2_invented_or_deleted_seam(self):
        def invent(out):
            doc = self._load(out, "op-15.json")
            doc["seams"].append({
                "id": "SEAM:DOOM2:MAP30>DOOM2:MAP31",
                "src": "DOOM2:MAP30", "dst": "DOOM2:MAP31",
                "kind": "secret", "kinds": ["secret"],
                "bucket": "RED", "fallback_mode": "host",
                "operation": "OP15", "dst_operation": "OP13",
                "operation_boundary": False,
                "cluster_join": False,
                "denials": [{"rule": "H-SECRET",
                             "reason": "invented",
                             "evidence": {}}]})
            return "op-15.json", doc
        self.assertEqual(self._tampered_check(invent), 1)

        def delete(out):
            doc = self._load(out, "op-13.json")
            doc["seams"] = [s for s in doc["seams"] if s["id"] !=
                            "SEAM:DOOM2:MAP15>DOOM2:MAP16"]
            return "op-13.json", doc
        self.assertEqual(self._tampered_check(delete), 1)

    def test_check_rejects_doom2_role_host_and_numerics(self):
        def role(out):
            doc = self._load(out, "op-13.json")
            m = next(x for x in doc["maps"]
                     if x["id"] == "DOOM2:MAP31")
            m["role"] = "normal"  # MAP31 is a secret map
            return "op-13.json", doc
        self.assertEqual(self._tampered_check(role), 1)

        def host(out):
            doc = self._load(out, "op-11.json")
            m = next(x for x in doc["maps"] if x["id"] ==
                     "BRANCH:Attack")
            m["host_map"] = "MAP31"  # plan host is MAP02
            return "op-11.json", doc
        self.assertEqual(self._tampered_check(host), 1)

        def negative(out):
            doc = self._load(out, "op-14.json")
            m = next(x for x in doc["maps"]
                     if x["id"] == "DOOM2:MAP22")
            m["linedefs"] = -1  # sentinel is not a census count
            return "op-14.json", doc
        self.assertEqual(self._tampered_check(negative), 1)

        def bool_count(out):
            doc = self._load(out, "op-14.json")
            seam = next(x for x in doc["seams"] if x["id"] ==
                        "SEAM:DOOM2:MAP22>DOOM2:MAP23")
            seam["sector_exit_triggers"] = True
            return "op-14.json", doc
        self.assertEqual(self._tampered_check(bool_count), 1)

class PlutoniaGuardsTest(unittest.TestCase):
    """R45 lane PLUTONIA (separate class for integrator merge).

    Plan data only (Campaign.kt / CampaignMaps): PLUTONIA
    is 32 maps MAP01..MAP32 between NRFTL and TNT, MAP30
    is the finale, the verified secret legs are
    MAP15->MAP31->MAP16 with nested MAP31->MAP32->MAP16
    (plus the MAP15->MAP16 skip; CampaignProgress
    secretLegs lists PLUTONIA explicitly), and the Black
    Tower Master branch hosts at MAP29 (return MAP30).
    No other secret leg/boss/cluster is invented. R43/R44
    re-derived NRFTL/DOOM2 structure in check; PLUTONIA
    kind/kinds/role/host were still trusted, so a
    re-hashed manifest relabelling MAP15>MAP31 mainline
    GREEN (totals/report edited to agree), inventing a
    seam, flipping a role/host, or writing negative/bool
    numerics passed (probed at base 23388c8: 11/11
    consistent tamper probes passed check).
    """

    HARD = [
        ("NRFTL:MAP09", "PLUTONIA:MAP01", "H-BRIDGE"),
        ("PLUTONIA:MAP07", "PLUTONIA:MAP08", "O-BOUNDARY"),
        ("PLUTONIA:MAP15", "PLUTONIA:MAP31", "H-SECRET"),
        ("PLUTONIA:MAP31", "PLUTONIA:MAP32", "H-SECRET"),
        ("PLUTONIA:MAP32", "PLUTONIA:MAP16", "H-SECRET-RETURN"),
        ("PLUTONIA:MAP31", "PLUTONIA:MAP16", "H-SECRET-RETURN"),
        ("PLUTONIA:MAP29", "BRANCH:Black Tower", "H-MASTER"),
        ("BRANCH:Black Tower", "PLUTONIA:MAP30",
         "H-MASTER-RETURN"),
        ("PLUTONIA:MAP29", "PLUTONIA:MAP30", "H-BOSS-EXIT"),
        ("PLUTONIA:MAP30", "TNT:MAP01", "H-BRIDGE"),
    ]

    def compile_with(self, data):
        return az.compile_all(census_file(self, data))

    def test_plutonia_hard_seams_never_graft_or_airlock(self):
        pairs = self.HARD + [("PLUTONIA:MAP22",
                              "PLUTONIA:MAP23", "")]
        maps = [{"id": m, "linedefs": 100, "width": 1024,
                 "height": 1024}
                for pair in pairs for m in pair[:2]]
        census = {
            "maps": list({m["id"]: m for m in maps}.values()),
            "seams": [{"src": s, "dst": d, "seam_score": 100,
                       "geometry": good_geometry(
                           airlock_proven=True)}
                      for s, d, _r in pairs],
        }
        _m, _o, _oo, seams, clusters = self.compile_with(census)
        for src, dst, rule in self.HARD:
            seam = seam_between(seams, src, dst)
            self.assertEqual(seam.bucket, "RED", seam.id)
            self.assertEqual(seam.fallback_mode, "host", seam.id)
            self.assertFalse(seam.cluster_join, seam.id)
            self.assertIn(rule, [d["rule"] for d in seam.denials],
                          seam.id)
        # Mainline MAP22>MAP23 is census-eligible only with
        # proven geometry (not grafted); the final-4
        # all-low-headroom shape stays RED/host however
        # airlock_proven claims.
        self.assertEqual(
            seam_between(seams, "PLUTONIA:MAP22",
                         "PLUTONIA:MAP23").bucket, "GREEN")
        low = self.compile_with({
            "maps": [{"id": m, "linedefs": 100, "width": 1024,
                      "height": 1024}
                     for m in ("PLUTONIA:MAP22",
                               "PLUTONIA:MAP23")],
            "seams": [{"src": "PLUTONIA:MAP22",
                       "dst": "PLUTONIA:MAP23",
                       "seam_score": 100,
                       "geometry": good_geometry(
                           airlock_proven=True,
                           airlock_front_min_headroom=48,
                           airlock_trigger_min_unit_max_headroom=48)}],
        })[3]
        seam = seam_between(low, "PLUTONIA:MAP22",
                            "PLUTONIA:MAP23")
        self.assertEqual(seam.bucket, "RED")
        self.assertEqual(seam.fallback_mode, "host")
        self.assertIn("A-AIRLOCK-HEADROOM",
                      [d["rule"] for d in seam.denials])
        for op_clusters in clusters:
            for origins in op_clusters:
                for src, dst in zip(origins, origins[1:]):
                    self.assertNotIn(
                        (src, dst),
                        [(s, d) for s, d, _r in self.HARD])

    def test_plutonia_no_invented_secret_leg_or_map(self):
        # Only MAP15/MAP31 host secret legs: a census seam
        # inventing another (finale-as-host, return to a
        # non-plan map), or an invented MAP33, fails closed.
        for src, dst in (("PLUTONIA:MAP30", "PLUTONIA:MAP31"),
                         ("PLUTONIA:MAP32", "PLUTONIA:MAP17"),
                         ("PLUTONIA:MAP01", "PLUTONIA:MAP32")):
            with self.assertRaises(az.Fail, msg=(src, dst)):
                self.compile_with({"seams": [
                    {"src": src, "dst": dst, "seam_score": 100,
                     "geometry": good_geometry(
                         airlock_proven=True)}]})
        with self.assertRaises(az.Fail):
            self.compile_with({"maps": [
                {"id": "PLUTONIA:MAP33", "linedefs": 1}]})

    def _tampered_check(self, mutate):
        """Compile default, mutate one op doc, re-hash, check."""
        import hashlib
        with tempfile.TemporaryDirectory() as td:
            out = os.path.join(td, "a")
            self.assertEqual(az.main(
                ["auto_stitch", "compile", "--out", out]), 0)
            self.assertEqual(az.main(
                ["auto_stitch", "check", "--out", out]), 0)
            name, doc = mutate(out)
            data = json.dumps(doc, sort_keys=True,
                              separators=(",", ":")).encode()
            with open(os.path.join(out, name), "wb") as fh:
                fh.write(data)
            index_path = os.path.join(out, "index.json")
            with open(index_path) as fh:
                index = json.load(fh)
            index["files"][name] = hashlib.sha256(data).hexdigest()
            with open(index_path, "w") as fh:
                json.dump(index, fh)
            return az.main(["auto_stitch", "check", "--out", out])

    @staticmethod
    def _load(out, name):
        with open(os.path.join(out, name)) as fh:
            return json.load(fh)

    def test_check_rejects_plutonia_relabelled_secret_and_boss(self):
        # R45: check trusted written kind/kinds, so the
        # secret leg / boss-exit / master seam relabelled
        # mainline passed before this guard even with
        # bucket flipped GREEN. Structure is re-derived;
        # relabel alone fails.
        for op, seam_id in (
                ("op-20.json",
                 "SEAM:PLUTONIA:MAP15>PLUTONIA:MAP31"),
                ("op-20.json",
                 "SEAM:PLUTONIA:MAP31>PLUTONIA:MAP32"),
                ("op-22.json",
                 "SEAM:PLUTONIA:MAP29>PLUTONIA:MAP30"),
                ("op-22.json",
                 "SEAM:PLUTONIA:MAP29>BRANCH:Black Tower")):
            def mutate(out, op=op, seam_id=seam_id):
                doc = self._load(out, op)
                seam = next(x for x in doc["seams"]
                            if x["id"] == seam_id)
                seam.update(kind="mainline", kinds=["mainline"],
                            bucket="GREEN", fallback_mode="graft",
                            denials=[], cluster_join=True,
                            sector_exit_triggers=0,
                            trigger_assembly_segments=1,
                            trigger_assembly_grouping="single",
                            airlock_front_min_headroom=128,
                            airlock_trigger_min_unit_max_headroom=128)
                return op, doc
            self.assertEqual(self._tampered_check(mutate), 1,
                             seam_id)

    def test_check_rejects_plutonia_invented_or_deleted_seam(self):
        def invent(out):
            doc = self._load(out, "op-22.json")
            doc["seams"].append({
                "id": "SEAM:PLUTONIA:MAP30>PLUTONIA:MAP31",
                "src": "PLUTONIA:MAP30", "dst": "PLUTONIA:MAP31",
                "kind": "secret", "kinds": ["secret"],
                "bucket": "RED", "fallback_mode": "host",
                "operation": "OP22", "dst_operation": "OP20",
                "operation_boundary": False,
                "cluster_join": False,
                "denials": [{"rule": "H-SECRET",
                             "reason": "invented",
                             "evidence": {}}]})
            return "op-22.json", doc
        self.assertEqual(self._tampered_check(invent), 1)

        def delete(out):
            doc = self._load(out, "op-20.json")
            doc["seams"] = [s for s in doc["seams"] if s["id"] !=
                            "SEAM:PLUTONIA:MAP15>PLUTONIA:MAP16"]
            return "op-20.json", doc
        self.assertEqual(self._tampered_check(delete), 1)

    def test_check_rejects_plutonia_role_host_and_numerics(self):
        def role(out):
            doc = self._load(out, "op-20.json")
            m = next(x for x in doc["maps"]
                     if x["id"] == "PLUTONIA:MAP31")
            m["role"] = "normal"  # MAP31 is a secret map
            return "op-20.json", doc
        self.assertEqual(self._tampered_check(role), 1)

        def finale_role(out):
            doc = self._load(out, "op-22.json")
            m = next(x for x in doc["maps"]
                     if x["id"] == "PLUTONIA:MAP30")
            m["role"] = "normal"  # MAP30 is the finale
            return "op-22.json", doc
        self.assertEqual(self._tampered_check(finale_role), 1)

        def host(out):
            doc = self._load(out, "op-22.json")
            m = next(x for x in doc["maps"] if x["id"] ==
                     "BRANCH:Black Tower")
            m["host_map"] = "MAP31"  # plan host is MAP29
            return "op-22.json", doc
        self.assertEqual(self._tampered_check(host), 1)

        def negative(out):
            doc = self._load(out, "op-21.json")
            m = next(x for x in doc["maps"]
                     if x["id"] == "PLUTONIA:MAP22")
            m["linedefs"] = -1  # sentinel is not a census count
            return "op-21.json", doc
        self.assertEqual(self._tampered_check(negative), 1)

        def bool_count(out):
            doc = self._load(out, "op-21.json")
            seam = next(x for x in doc["seams"] if x["id"] ==
                        "SEAM:PLUTONIA:MAP22>PLUTONIA:MAP23")
            seam["sector_exit_triggers"] = True
            return "op-21.json", doc
        self.assertEqual(self._tampered_check(bool_count), 1)

        def negative_segments(out):
            doc = self._load(out, "op-21.json")
            seam = next(x for x in doc["seams"] if x["id"] ==
                        "SEAM:PLUTONIA:MAP22>PLUTONIA:MAP23")
            seam["trigger_assembly_segments"] = -3
            return "op-21.json", doc
        self.assertEqual(
            self._tampered_check(negative_segments), 1)


class TntGuardsTest(unittest.TestCase):
    """R45 lane TNT (separate class for integrator merge).

    Plan data only (Campaign.kt / CampaignMaps): TNT is
    32 maps MAP01..MAP32 between PLUTONIA and RUST,
    MAP30 is the finale, the verified secret legs are
    MAP15->MAP31->MAP16 with nested MAP31->MAP32->MAP16
    (plus the MAP15->MAP16 skip), and 2 Master branches
    host at MAP20 (Titan Manor) / MAP27 (Trapped on
    Titan). No other secret leg/boss is invented. R43/
    R44 re-derived NRFTL/DOOM2 structure in check; TNT
    kind/kinds/role/host were still trusted, so a
    re-hashed manifest relabelling MAP15>MAP31 mainline
    GREEN (totals/report edited to agree), inventing a
    seam, or writing negative/bool numerics passed.
    The final-4 headroom seams TNT MAP04>MAP05,
    MAP20>MAP21, MAP26>MAP27 stay RED/host.
    """

    HARD = [
        ("PLUTONIA:MAP30", "TNT:MAP01", "H-BRIDGE"),
        ("TNT:MAP07", "TNT:MAP08", "O-BOUNDARY"),
        ("TNT:MAP15", "TNT:MAP31", "H-SECRET"),
        ("TNT:MAP31", "TNT:MAP32", "H-SECRET"),
        ("TNT:MAP32", "TNT:MAP16", "H-SECRET-RETURN"),
        ("TNT:MAP31", "TNT:MAP16", "H-SECRET-RETURN"),
        ("TNT:MAP20", "BRANCH:Titan Manor", "H-MASTER"),
        ("BRANCH:Titan Manor", "TNT:MAP21",
         "H-MASTER-RETURN"),
        ("TNT:MAP27", "BRANCH:Trapped on Titan", "H-MASTER"),
        ("BRANCH:Trapped on Titan", "TNT:MAP28",
         "H-MASTER-RETURN"),
        ("TNT:MAP29", "TNT:MAP30", "H-BOSS-EXIT"),
        ("TNT:MAP30", "RUST:MAP01", "H-BRIDGE"),
    ]

    def compile_with(self, data):
        return az.compile_all(census_file(self, data))

    def test_tnt_hard_seams_never_graft_or_airlock(self):
        pairs = self.HARD + [("TNT:MAP22", "TNT:MAP23", "")]
        maps = [{"id": m, "linedefs": 100, "width": 1024,
                 "height": 1024}
                for pair in pairs for m in pair[:2]]
        census = {
            "maps": list({m["id"]: m for m in maps}.values()),
            "seams": [{"src": s, "dst": d, "seam_score": 100,
                       "geometry": good_geometry(
                           airlock_proven=True)}
                      for s, d, _r in pairs],
        }
        _m, _o, _oo, seams, clusters = self.compile_with(census)
        for src, dst, rule in self.HARD:
            seam = seam_between(seams, src, dst)
            self.assertEqual(seam.bucket, "RED", seam.id)
            self.assertEqual(seam.fallback_mode, "host", seam.id)
            self.assertFalse(seam.cluster_join, seam.id)
            self.assertIn(rule, [d["rule"] for d in seam.denials],
                          seam.id)
        # Mainline MAP22>MAP23 is census-eligible only with
        # proven geometry (not grafted); the final-4
        # all-low-headroom TNT seams stay RED/host however
        # airlock_proven claims -- never converted.
        self.assertEqual(
            seam_between(seams, "TNT:MAP22",
                         "TNT:MAP23").bucket, "GREEN")
        for src, dst in (("TNT:MAP04", "TNT:MAP05"),
                         ("TNT:MAP20", "TNT:MAP21"),
                         ("TNT:MAP26", "TNT:MAP27")):
            low = self.compile_with({
                "maps": [{"id": m, "linedefs": 100,
                          "width": 1024, "height": 1024}
                         for m in (src, dst)],
                "seams": [{"src": src, "dst": dst,
                           "seam_score": 100,
                           "geometry": good_geometry(
                               airlock_proven=True,
                               airlock_front_min_headroom=48,
                               airlock_trigger_min_unit_max_headroom=48)}],
            })[3]
            seam = seam_between(low, src, dst)
            self.assertEqual(seam.bucket, "RED", seam.id)
            self.assertEqual(seam.fallback_mode, "host", seam.id)
            self.assertFalse(seam.cluster_join, seam.id)
            self.assertIn("A-AIRLOCK-HEADROOM",
                          [d["rule"] for d in seam.denials],
                          seam.id)
        for op_clusters in clusters:
            for origins in op_clusters:
                for src, dst in zip(origins, origins[1:]):
                    self.assertNotIn(
                        (src, dst),
                        [(s, d) for s, d, _r in self.HARD])

    def test_tnt_no_invented_secret_leg_or_map(self):
        # Only MAP15/MAP31 host secret legs: a census seam
        # inventing another (finale-as-host, return to a
        # non-plan map), or an invented MAP33, fails closed.
        for src, dst in (("TNT:MAP30", "TNT:MAP31"),
                         ("TNT:MAP32", "TNT:MAP17"),
                         ("TNT:MAP01", "TNT:MAP32")):
            with self.assertRaises(az.Fail, msg=(src, dst)):
                self.compile_with({"seams": [
                    {"src": src, "dst": dst, "seam_score": 100,
                     "geometry": good_geometry(
                         airlock_proven=True)}]})
        with self.assertRaises(az.Fail):
            self.compile_with({"maps": [
                {"id": "TNT:MAP33", "linedefs": 1}]})

    def _tampered_check(self, mutate):
        """Compile default, mutate one op doc, re-hash, check."""
        import hashlib
        with tempfile.TemporaryDirectory() as td:
            out = os.path.join(td, "a")
            self.assertEqual(az.main(
                ["auto_stitch", "compile", "--out", out]), 0)
            self.assertEqual(az.main(
                ["auto_stitch", "check", "--out", out]), 0)
            name, doc = mutate(out)
            data = json.dumps(doc, sort_keys=True,
                              separators=(",", ":")).encode()
            with open(os.path.join(out, name), "wb") as fh:
                fh.write(data)
            index_path = os.path.join(out, "index.json")
            with open(index_path) as fh:
                index = json.load(fh)
            index["files"][name] = hashlib.sha256(data).hexdigest()
            with open(index_path, "w") as fh:
                json.dump(index, fh)
            return az.main(["auto_stitch", "check", "--out", out])

    @staticmethod
    def _load(out, name):
        with open(os.path.join(out, name)) as fh:
            return json.load(fh)

    def test_check_rejects_tnt_relabelled_secret_and_boss(self):
        # R45: check trusted written kind/kinds, so the
        # secret leg / boss-exit relabelled mainline passed
        # before this guard even with bucket flipped GREEN
        # (totals/report edited to agree). Structure is
        # re-derived; relabel alone now fails closed.
        for op, seam_id in (
                ("op-25.json", "SEAM:TNT:MAP15>TNT:MAP31"),
                ("op-25.json", "SEAM:TNT:MAP31>TNT:MAP32"),
                ("op-27.json", "SEAM:TNT:MAP29>TNT:MAP30")):
            def mutate(out, op=op, seam_id=seam_id):
                doc = self._load(out, op)
                seam = next(x for x in doc["seams"]
                            if x["id"] == seam_id)
                seam.update(kind="mainline", kinds=["mainline"],
                            bucket="GREEN", fallback_mode="graft",
                            denials=[], cluster_join=True,
                            sector_exit_triggers=0,
                            trigger_assembly_segments=1,
                            trigger_assembly_grouping="single",
                            airlock_front_min_headroom=128,
                            airlock_trigger_min_unit_max_headroom=128)
                return op, doc
            self.assertEqual(self._tampered_check(mutate), 1,
                             seam_id)

    def test_check_rejects_tnt_invented_or_deleted_seam(self):
        def invent(out):
            doc = self._load(out, "op-27.json")
            doc["seams"].append({
                "id": "SEAM:TNT:MAP30>TNT:MAP31",
                "src": "TNT:MAP30", "dst": "TNT:MAP31",
                "kind": "secret", "kinds": ["secret"],
                "bucket": "RED", "fallback_mode": "host",
                "operation": "OP27", "dst_operation": "OP25",
                "operation_boundary": False,
                "cluster_join": False,
                "denials": [{"rule": "H-SECRET",
                             "reason": "invented",
                             "evidence": {}}]})
            return "op-27.json", doc
        self.assertEqual(self._tampered_check(invent), 1)

        def delete(out):
            doc = self._load(out, "op-25.json")
            doc["seams"] = [s for s in doc["seams"] if s["id"] !=
                            "SEAM:TNT:MAP15>TNT:MAP16"]
            return "op-25.json", doc
        self.assertEqual(self._tampered_check(delete), 1)

    def test_check_rejects_tnt_role_host_and_numerics(self):
        def role(out):
            doc = self._load(out, "op-25.json")
            m = next(x for x in doc["maps"]
                     if x["id"] == "TNT:MAP31")
            m["role"] = "normal"  # MAP31 is a secret map
            return "op-25.json", doc
        self.assertEqual(self._tampered_check(role), 1)

        def host(out):
            doc = self._load(out, "op-26.json")
            m = next(x for x in doc["maps"] if x["id"] ==
                     "BRANCH:Titan Manor")
            m["host_map"] = "MAP31"  # plan host is MAP20
            return "op-26.json", doc
        self.assertEqual(self._tampered_check(host), 1)

        def negative(out):
            doc = self._load(out, "op-26.json")
            m = next(x for x in doc["maps"]
                     if x["id"] == "TNT:MAP22")
            m["linedefs"] = -1  # sentinel is not a census count
            return "op-26.json", doc
        self.assertEqual(self._tampered_check(negative), 1)

        def bool_count(out):
            doc = self._load(out, "op-26.json")
            seam = next(x for x in doc["seams"] if x["id"] ==
                        "SEAM:TNT:MAP22>TNT:MAP23")
            seam["sector_exit_triggers"] = True
            return "op-26.json", doc
        self.assertEqual(self._tampered_check(bool_count), 1)


class E1E3GuardsTest(unittest.TestCase):
    """R46 lane E1-E3 (separate class for integrator merge).

    Plan data only (Campaign.kt / CampaignMaps): E1/E2/E3
    are 9 maps each spanning OP01-OP04 (proven Op1-Op3
    roster). Verified secret legs exist for E1
    (E1M3->E1M9->E1M4 + E1M3->E1M4 skip), E2
    (E2M5->E2M9->E2M6 + E2M5->E2M6 skip), and E3
    (E3M6->E3M9->E3M7 + E3M6->E3M7 skip, R61 measured
    E3M6 secret exit, Glenn approved; E3M8 hosts
    nothing). Boss-exit E?M7->E?M8, finale E?M8,
    bridges E1M8->E2M1 / E2M8->E3M1 / E3M8->E4M1, no
    Master branches hosted in E1-E3. R43-R45 re-derived
    NRFTL/DOOM2/PLUTONIA/TNT structure in check; E1-E3
    kind/kinds/role/placement were still trusted, so a
    re-hashed manifest relabelling E1M3>E1M9 mainline
    GREEN, inventing a secret leg, or writing
    negative/bool numerics passed.
    """

    HARD = [
        ("E1:E1M3", "E1:E1M9", "H-SECRET"),
        ("E1:E1M9", "E1:E1M4", "H-SECRET-RETURN"),
        ("E1:E1M5", "E1:E1M6", "O-BOUNDARY"),
        ("E1:E1M7", "E1:E1M8", "H-BOSS-EXIT"),
        ("E1:E1M8", "E2:E2M1", "H-BRIDGE"),
        ("E2:E2M4", "E2:E2M5", "O-BOUNDARY"),
        ("E2:E2M5", "E2:E2M9", "H-SECRET"),
        ("E2:E2M9", "E2:E2M6", "H-SECRET-RETURN"),
        ("E2:E2M7", "E2:E2M8", "H-BOSS-EXIT"),
        ("E2:E2M8", "E3:E3M1", "H-BRIDGE"),
        ("E3:E3M2", "E3:E3M3", "O-BOUNDARY"),
        ("E3:E3M6", "E3:E3M9", "H-SECRET"),
        ("E3:E3M9", "E3:E3M7", "H-SECRET-RETURN"),
        ("E3:E3M7", "E3:E3M8", "H-BOSS-EXIT"),
        ("E3:E3M8", "E4:E4M1", "H-BRIDGE"),
    ]

    def compile_with(self, data):
        return az.compile_all(census_file(self, data))

    def test_e1e3_hard_seams_never_graft_or_airlock(self):
        pairs = self.HARD + [("E1:E1M1", "E1:E1M2", "")]
        maps = [{"id": m, "linedefs": 100, "width": 1024,
                 "height": 1024}
                for pair in pairs for m in pair[:2]]
        census = {
            "maps": list({m["id"]: m for m in maps}.values()),
            "seams": [{"src": s, "dst": d, "seam_score": 100,
                       "geometry": good_geometry(
                           airlock_proven=True)}
                      for s, d, _r in pairs],
        }
        _m, _o, _oo, seams, clusters = self.compile_with(census)
        for src, dst, rule in self.HARD:
            seam = seam_between(seams, src, dst)
            self.assertEqual(seam.bucket, "RED", seam.id)
            self.assertEqual(seam.fallback_mode, "host", seam.id)
            self.assertFalse(seam.cluster_join, seam.id)
            self.assertIn(rule, [d["rule"] for d in seam.denials],
                          seam.id)
        # Mainline E1M1>E1M2 is census-eligible only with
        # proven geometry (not grafted); GREEN stays
        # true-graft-only.
        self.assertEqual(
            seam_between(seams, "E1:E1M1",
                         "E1:E1M2").bucket, "GREEN")
        for op_clusters in clusters:
            for origins in op_clusters:
                for src, dst in zip(origins, origins[1:]):
                    self.assertNotIn(
                        (src, dst),
                        [(s, d) for s, d, _r in self.HARD])

    def test_e3_verified_secret_leg_route_roles_seams_clusters(self):
        # R61: E3M9 inline after host E3M6 in Op4 route;
        # E3M6 is secret-host, E3M9 secret singleton, the
        # skip joins the mainline cluster around it.
        maps, ops, op_of, seams, clusters = az.compile_all()
        self.assertEqual(ops[3], ["E3:E3M3", "E3:E3M4",
                                  "E3:E3M5", "E3:E3M6",
                                  "E3:E3M9", "E3:E3M7",
                                  "E3:E3M8"])
        self.assertEqual(maps["E3:E3M6"]["role"], "secret-host")
        self.assertEqual(maps["E3:E3M9"]["role"], "secret")
        self.assertEqual(maps["E3:E3M7"]["role"], "normal")
        self.assertEqual(maps["E3:E3M8"]["role"], "finale")
        secret = seam_between(seams, "E3:E3M6", "E3:E3M9")
        self.assertEqual(secret.kinds, ["secret"])
        self.assertEqual(secret.bucket, "RED")
        self.assertFalse(secret.cluster_join)
        ret = seam_between(seams, "E3:E3M9", "E3:E3M7")
        self.assertEqual(ret.kinds, ["secret-return"])
        self.assertEqual(ret.bucket, "RED")
        self.assertFalse(ret.cluster_join)
        skip = seam_between(seams, "E3:E3M6", "E3:E3M7")
        self.assertEqual(skip.kinds, ["skip"])
        self.assertEqual(skip.bucket, "YELLOW")
        self.assertTrue(skip.cluster_join)
        # No wrong-host / stale unverified leg remains.
        for src, dst in (("E3:E3M8", "E3:E3M9"),
                         ("E3:E3M9", "E4:E4M1")):
            self.assertNotIn((src, dst), seams)
        self.assertEqual(
            clusters[op_of["E3:E3M6"]],
            [["E3:E3M3", "E3:E3M4", "E3:E3M5", "E3:E3M6",
              "E3:E3M7"], ["E3:E3M8"], ["E3:E3M9"]])

    def test_e1e3_no_invented_secret_leg_or_map(self):
        # Only E1M3/E2M5/E3M6 host verified secret legs, so
        # a census seam inventing a wrong host (E3M8 finale
        # as host, or any other E3 map) or a wrong return,
        # a finale-as-host leg, or an invented E1M10 fails
        # closed. The verified E3M6>E3M9 / E3M9>E3M7 seams
        # are campaign seams (HARD list above).
        for src, dst in (("E3:E3M8", "E3:E3M9"),
                         ("E3:E3M5", "E3:E3M9"),
                         ("E3:E3M9", "E3:E3M6"),
                         ("E3:E3M9", "E3:E3M8"),
                         ("E1:E1M8", "E1:E1M9"),
                         ("E2:E2M9", "E2:E2M7")):
            with self.assertRaises(az.Fail, msg=(src, dst)):
                self.compile_with({"seams": [
                    {"src": src, "dst": dst, "seam_score": 100,
                     "geometry": good_geometry(
                         airlock_proven=True)}]})
        with self.assertRaises(az.Fail):
            self.compile_with({"maps": [
                {"id": "E1:E1M10", "linedefs": 1}]})

    def _tampered_check(self, mutate):
        """Compile default, mutate one op doc, re-hash, check."""
        import hashlib
        with tempfile.TemporaryDirectory() as td:
            out = os.path.join(td, "a")
            self.assertEqual(az.main(
                ["auto_stitch", "compile", "--out", out]), 0)
            self.assertEqual(az.main(
                ["auto_stitch", "check", "--out", out]), 0)
            name, doc = mutate(out)
            data = json.dumps(doc, sort_keys=True,
                              separators=(",", ":")).encode()
            with open(os.path.join(out, name), "wb") as fh:
                fh.write(data)
            index_path = os.path.join(out, "index.json")
            with open(index_path) as fh:
                index = json.load(fh)
            index["files"][name] = hashlib.sha256(data).hexdigest()
            with open(index_path, "w") as fh:
                json.dump(index, fh)
            return az.main(["auto_stitch", "check", "--out", out])

    @staticmethod
    def _load(out, name):
        with open(os.path.join(out, name)) as fh:
            return json.load(fh)

    def test_check_rejects_e1e3_relabelled_secret_and_boss(self):
        # R46: check trusted written kind/kinds, so the
        # secret leg / secret-return / boss-exit / bridge
        # relabelled mainline passed before this guard even
        # with bucket flipped GREEN (totals/report edited
        # to agree). Structure is re-derived; relabel alone
        # now fails closed. R61 adds the verified E3 leg +
        # return to the probe set.
        for op, seam_id in (
                ("op-01.json", "SEAM:E1:E1M3>E1:E1M9"),
                ("op-03.json", "SEAM:E2:E2M7>E2:E2M8"),
                ("op-04.json", "SEAM:E3:E3M6>E3:E3M9"),
                ("op-04.json", "SEAM:E3:E3M9>E3:E3M7"),
                ("op-04.json", "SEAM:E3:E3M6>E3:E3M7"),
                ("op-02.json", "SEAM:E1:E1M8>E2:E2M1")):
            def mutate(out, op=op, seam_id=seam_id):
                doc = self._load(out, op)
                seam = next(x for x in doc["seams"]
                            if x["id"] == seam_id)
                seam.update(kind="mainline", kinds=["mainline"],
                            bucket="GREEN", fallback_mode="graft",
                            denials=[], cluster_join=True,
                            sector_exit_triggers=0,
                            trigger_assembly_segments=1,
                            trigger_assembly_grouping="single",
                            airlock_front_min_headroom=128,
                            airlock_trigger_min_unit_max_headroom=128)
                return op, doc
            self.assertEqual(self._tampered_check(mutate), 1,
                             seam_id)

    def test_check_rejects_e1e3_invented_or_deleted_seam(self):
        # Invented wrong-host leg: E3M8 finale as secret
        # host (the verified host is E3M6, R61).
        def invent(out):
            doc = self._load(out, "op-04.json")
            doc["seams"].append({
                "id": "SEAM:E3:E3M8>E3:E3M9",
                "src": "E3:E3M8", "dst": "E3:E3M9",
                "kind": "secret", "kinds": ["secret"],
                "bucket": "RED", "fallback_mode": "host",
                "operation": "OP04", "dst_operation": "OP04",
                "operation_boundary": False,
                "cluster_join": False,
                "denials": [{"rule": "H-SECRET",
                             "reason": "invented wrong host",
                             "evidence": {}}]})
            return "op-04.json", doc
        self.assertEqual(self._tampered_check(invent), 1)

        def delete(out):
            doc = self._load(out, "op-03.json")
            doc["seams"] = [s for s in doc["seams"] if s["id"] !=
                            "SEAM:E2:E2M5>E2:E2M6"]
            return "op-03.json", doc
        self.assertEqual(self._tampered_check(delete), 1)

        # Deleting any leg of the verified E3 secret route
        # (entry, return, or skip) fails closed.
        for seam_id in ("SEAM:E3:E3M6>E3:E3M9",
                        "SEAM:E3:E3M9>E3:E3M7",
                        "SEAM:E3:E3M6>E3:E3M7"):
            def delete_e3(out, seam_id=seam_id):
                doc = self._load(out, "op-04.json")
                doc["seams"] = [s for s in doc["seams"]
                                if s["id"] != seam_id]
                return "op-04.json", doc
            self.assertEqual(self._tampered_check(delete_e3), 1,
                             seam_id)

    def test_check_rejects_e1e3_role_placement_and_numerics(self):
        def role(out):
            doc = self._load(out, "op-03.json")
            m = next(x for x in doc["maps"]
                     if x["id"] == "E2:E2M9")
            m["role"] = "normal"  # E2M9 is a secret map
            return "op-03.json", doc
        self.assertEqual(self._tampered_check(role), 1)

        # R61 roles: E3M6 secret-host, E3M9 secret; flipping
        # either (or moving the host role to E3M8) fails.
        for map_id, bad_role in (("E3:E3M6", "normal"),
                                 ("E3:E3M9", "normal"),
                                 ("E3:E3M8", "secret-host")):
            def e3_role(out, map_id=map_id, bad_role=bad_role):
                doc = self._load(out, "op-04.json")
                m = next(x for x in doc["maps"]
                         if x["id"] == map_id)
                m["role"] = bad_role
                return "op-04.json", doc
            self.assertEqual(self._tampered_check(e3_role), 1,
                             map_id)

        def chapter(out):
            doc = self._load(out, "op-01.json")
            m = next(x for x in doc["maps"]
                     if x["id"] == "E1:E1M9")
            m["chapter"] = "E2"  # plan chapter is E1
            return "op-01.json", doc
        self.assertEqual(self._tampered_check(chapter), 1)

        def placement(out):
            doc = self._load(out, "op-03.json")
            doc["route_maps"] = [
                "E3:E3M9" if x == "E3:E3M2" else x
                for x in doc["route_maps"]]
            return "op-03.json", doc
        self.assertEqual(self._tampered_check(placement), 1)

        def negative(out):
            doc = self._load(out, "op-01.json")
            m = next(x for x in doc["maps"]
                     if x["id"] == "E1:E1M1")
            m["linedefs"] = -1  # sentinel is not a census count
            return "op-01.json", doc
        self.assertEqual(self._tampered_check(negative), 1)

        def bool_count(out):
            doc = self._load(out, "op-01.json")
            seam = next(x for x in doc["seams"] if x["id"] ==
                        "SEAM:E1:E1M1>E1:E1M2")
            seam["sector_exit_triggers"] = True
            return "op-01.json", doc
        self.assertEqual(self._tampered_check(bool_count), 1)



class RustGuardsTest(unittest.TestCase):
    """R46 lane RUST (separate class for integrator merge).

    Plan data only (Campaign.kt / CampaignMaps): RUST
    (Legacy of Rust) is 16 maps MAP01..MAP16, the last
    chapter after TNT (MAP## naming assumed there),
    OP28-OP30 (6/5/5), MAP16 finale by the generic
    mapCount-1 rule (no boss named). CampaignMaps
    secretLegs omits RUST -- fail closed, no secret
    leg/host invented -- and no Master branch hosts
    here. R43-R45 re-derived NRFTL/DOOM2/PLUTONIA/TNT
    structure in check; RUST kind/kinds/role/numerics
    were still trusted, so a re-hashed manifest
    relabelling MAP15>MAP16 boss-exit mainline GREEN
    (totals/report edited to agree), inventing a
    secret seam, flipping a role, or writing
    negative/bool numerics passed (probed at base
    600fc8a: 13/14 consistent tamper probes accepted;
    the TNT:MAP30>RUST:MAP01 bridge was already
    rejected by the R45 TNT guard).
    """

    HARD = [
        ("TNT:MAP30", "RUST:MAP01", "H-BRIDGE"),
        ("RUST:MAP06", "RUST:MAP07", "O-BOUNDARY"),
        ("RUST:MAP11", "RUST:MAP12", "O-BOUNDARY"),
        ("RUST:MAP15", "RUST:MAP16", "H-BOSS-EXIT"),
    ]

    def compile_with(self, data):
        return az.compile_all(census_file(self, data))

    def test_rust_hard_seams_never_graft_or_airlock(self):
        pairs = self.HARD + [("RUST:MAP12", "RUST:MAP13", "")]
        maps = [{"id": m, "linedefs": 100, "width": 1024,
                 "height": 1024}
                for pair in pairs for m in pair[:2]]
        census = {
            "maps": list({m["id"]: m for m in maps}.values()),
            "seams": [{"src": s, "dst": d, "seam_score": 100,
                       "geometry": good_geometry(
                           airlock_proven=True)}
                      for s, d, _r in pairs],
        }
        _m, _o, _oo, seams, clusters = self.compile_with(census)
        for src, dst, rule in self.HARD:
            seam = seam_between(seams, src, dst)
            self.assertEqual(seam.bucket, "RED", seam.id)
            self.assertEqual(seam.fallback_mode, "host", seam.id)
            self.assertFalse(seam.cluster_join, seam.id)
            self.assertIn(rule, [d["rule"] for d in seam.denials],
                          seam.id)
        # Mainline MAP12>MAP13 is census-eligible only with
        # proven geometry (not grafted); the all-low-
        # headroom shape stays RED/host however
        # airlock_proven claims -- never converted.
        self.assertEqual(
            seam_between(seams, "RUST:MAP12",
                         "RUST:MAP13").bucket, "GREEN")
        low = self.compile_with({
            "maps": [{"id": m, "linedefs": 100, "width": 1024,
                      "height": 1024}
                     for m in ("RUST:MAP12", "RUST:MAP13")],
            "seams": [{"src": "RUST:MAP12", "dst": "RUST:MAP13",
                       "seam_score": 100,
                       "geometry": good_geometry(
                           airlock_proven=True,
                           airlock_front_min_headroom=48,
                           airlock_trigger_min_unit_max_headroom=48)}],
        })[3]
        seam = seam_between(low, "RUST:MAP12", "RUST:MAP13")
        self.assertEqual(seam.bucket, "RED")
        self.assertEqual(seam.fallback_mode, "host")
        self.assertFalse(seam.cluster_join)
        self.assertIn("A-AIRLOCK-HEADROOM",
                      [d["rule"] for d in seam.denials])
        for op_clusters in clusters:
            for origins in op_clusters:
                for src, dst in zip(origins, origins[1:]):
                    self.assertNotIn(
                        (src, dst),
                        [(s, d) for s, d, _r in self.HARD])

    def test_rust_no_invented_secret_leg_or_map(self):
        # No RUST secret leg/host in plan data: a census
        # seam inventing one (secret-host claim, finale
        # return, skip to the finale), or an invented
        # MAP17, fails closed.
        for src, dst in (("RUST:MAP08", "RUST:MAP16"),
                         ("RUST:MAP16", "RUST:MAP01"),
                         ("RUST:MAP01", "RUST:MAP16")):
            with self.assertRaises(az.Fail, msg=(src, dst)):
                self.compile_with({"seams": [
                    {"src": src, "dst": dst, "seam_score": 100,
                     "geometry": good_geometry(
                         airlock_proven=True)}]})
        with self.assertRaises(az.Fail):
            self.compile_with({"maps": [
                {"id": "RUST:MAP17", "linedefs": 1}]})

    def _tampered_check(self, mutate):
        """Compile default, mutate one op doc, re-hash, check.

        The untampered manifest must pass first (valid
        manifest passes); structure is re-derived before
        generic totals, so relabel alone fails closed.
        """
        import hashlib
        with tempfile.TemporaryDirectory() as td:
            out = os.path.join(td, "a")
            self.assertEqual(az.main(
                ["auto_stitch", "compile", "--out", out]), 0)
            self.assertEqual(az.main(
                ["auto_stitch", "check", "--out", out]), 0)
            name, doc = mutate(out)
            data = json.dumps(doc, sort_keys=True,
                              separators=(",", ":")).encode()
            with open(os.path.join(out, name), "wb") as fh:
                fh.write(data)
            index_path = os.path.join(out, "index.json")
            with open(index_path) as fh:
                index = json.load(fh)
            index["files"][name] = hashlib.sha256(data).hexdigest()
            with open(index_path, "w") as fh:
                json.dump(index, fh)
            return az.main(["auto_stitch", "check", "--out", out])

    @staticmethod
    def _load(out, name):
        with open(os.path.join(out, name)) as fh:
            return json.load(fh)

    def test_check_rejects_rust_relabelled_boss_and_boundary(self):
        # R46: check trusted written kind/kinds/boundary,
        # so the boss-exit / Operation-boundary / bridge
        # seam relabelled mainline passed before this
        # guard even with bucket flipped GREEN (totals/
        # report edited to agree in the base probe).
        for op, seam_id in (
                ("op-30.json", "SEAM:RUST:MAP15>RUST:MAP16"),
                ("op-28.json", "SEAM:RUST:MAP06>RUST:MAP07"),
                ("op-29.json", "SEAM:RUST:MAP11>RUST:MAP12"),
                ("op-27.json", "SEAM:TNT:MAP30>RUST:MAP01")):
            def mutate(out, op=op, seam_id=seam_id):
                doc = self._load(out, op)
                seam = next(x for x in doc["seams"]
                            if x["id"] == seam_id)
                seam.update(kind="mainline", kinds=["mainline"],
                            bucket="GREEN", fallback_mode="graft",
                            denials=[], cluster_join=True,
                            operation_boundary=False,
                            sector_exit_triggers=0,
                            trigger_assembly_segments=1,
                            trigger_assembly_grouping="single",
                            airlock_front_min_headroom=128,
                            airlock_trigger_min_unit_max_headroom=128)
                return op, doc
            self.assertEqual(self._tampered_check(mutate), 1,
                             seam_id)

    def test_check_rejects_rust_invented_or_deleted_seam(self):
        def invent(out):
            doc = self._load(out, "op-29.json")
            doc["seams"].append({
                "id": "SEAM:RUST:MAP08>RUST:MAP16",
                "src": "RUST:MAP08", "dst": "RUST:MAP16",
                "kind": "secret", "kinds": ["secret"],
                "bucket": "RED", "fallback_mode": "host",
                "operation": "OP29", "dst_operation": "OP30",
                "operation_boundary": False,
                "cluster_join": False,
                "denials": [{"rule": "H-SECRET",
                             "reason": "invented",
                             "evidence": {}}]})
            return "op-29.json", doc
        self.assertEqual(self._tampered_check(invent), 1)

        def delete(out):
            doc = self._load(out, "op-30.json")
            doc["seams"] = [s for s in doc["seams"] if s["id"] !=
                            "SEAM:RUST:MAP15>RUST:MAP16"]
            return "op-30.json", doc
        self.assertEqual(self._tampered_check(delete), 1)

    def test_check_rejects_rust_role_host_and_numerics(self):
        def finale_role(out):
            doc = self._load(out, "op-30.json")
            m = next(x for x in doc["maps"]
                     if x["id"] == "RUST:MAP16")
            m["role"] = "normal"  # MAP16 is the finale
            return "op-30.json", doc
        self.assertEqual(self._tampered_check(finale_role), 1)

        def host_role(out):
            doc = self._load(out, "op-29.json")
            m = next(x for x in doc["maps"]
                     if x["id"] == "RUST:MAP08")
            # No secret leg/host is verified for RUST.
            m["role"] = "secret-host"
            return "op-29.json", doc
        self.assertEqual(self._tampered_check(host_role), 1)

        def secret_role(out):
            doc = self._load(out, "op-28.json")
            m = next(x for x in doc["maps"]
                     if x["id"] == "RUST:MAP01")
            m["role"] = "secret"  # no secret map in plan data
            return "op-28.json", doc
        self.assertEqual(self._tampered_check(secret_role), 1)

        def index_flip(out):
            doc = self._load(out, "op-28.json")
            m = next(x for x in doc["maps"]
                     if x["id"] == "RUST:MAP02")
            m["index"] = 5
            m["lump"] = "MAP06"
            return "op-28.json", doc
        self.assertEqual(self._tampered_check(index_flip), 1)

        def negative(out):
            doc = self._load(out, "op-30.json")
            m = next(x for x in doc["maps"]
                     if x["id"] == "RUST:MAP12")
            m["linedefs"] = -1  # sentinel is not a census count
            return "op-30.json", doc
        self.assertEqual(self._tampered_check(negative), 1)

        def bool_count(out):
            doc = self._load(out, "op-30.json")
            seam = next(x for x in doc["seams"] if x["id"] ==
                        "SEAM:RUST:MAP12>RUST:MAP13")
            seam["sector_exit_triggers"] = True
            return "op-30.json", doc
        self.assertEqual(self._tampered_check(bool_count), 1)

        def negative_segments(out):
            doc = self._load(out, "op-30.json")
            seam = next(x for x in doc["seams"] if x["id"] ==
                        "SEAM:RUST:MAP12>RUST:MAP13")
            seam["trigger_assembly_segments"] = -3
            return "op-30.json", doc
        self.assertEqual(
            self._tampered_check(negative_segments), 1)

class SigilGuardsTest(unittest.TestCase):
    """R47 lanes E5/E6 SIGIL, R64 verified secret legs.

    Plan data only (Campaign.kt / CampaignMaps): E5
    (SIGIL) and E6 (SIGIL II) are 9 maps each, E5
    OP07-OP08 (5/4; E5M9 inline after host E5M6 in
    OP08), E6 OP09-OP10 (5/4; E6M9 inline after host
    E6M3 in OP09, boundary E6M4>E6M5), E?M8 finale,
    E?M9 secret role (E?M# naming assumed there). R64
    verified secret legs (measured secret exits, E5M6
    special 124, Glenn approved): E5M6->E5M9->E5M7 +
    E5M6->E5M7 skip and E6M3->E6M9->E6M4 + E6M3->E6M4
    skip; E5M8/E6M8 host nothing and the old
    E?M8>E?M9 secret-host-unverified placeholders are
    retired; no Master branch hosts in E5/E6. A
    re-hashed manifest relabelling a secret,
    secret-return, skip, boss-exit, boundary, or
    bridge seam mainline GREEN (totals/report edited
    to agree), inventing a wrong-host leg, deleting a
    seam, flipping a role, or writing negative/bool
    numerics fails closed.
    """

    HARD = [
        # R63: E4M8 finale bridges to E5M1 (E4M9 returns
        # to E4M3; no E4M9>E5M1 chapter seam remains).
        ("E4:E4M8", "E5:E5M1", "H-BRIDGE"),
        ("E5:E5M5", "E5:E5M6", "O-BOUNDARY"),
        ("E5:E5M6", "E5:E5M9", "H-SECRET"),
        ("E5:E5M9", "E5:E5M7", "H-SECRET-RETURN"),
        ("E5:E5M7", "E5:E5M8", "H-BOSS-EXIT"),
        ("E5:E5M8", "E6:E6M1", "H-BRIDGE"),
        ("E6:E6M3", "E6:E6M9", "H-SECRET"),
        ("E6:E6M9", "E6:E6M4", "H-SECRET-RETURN"),
        ("E6:E6M4", "E6:E6M5", "O-BOUNDARY"),
        ("E6:E6M7", "E6:E6M8", "H-BOSS-EXIT"),
        ("E6:E6M8", "DOOM2:MAP01", "H-BRIDGE"),
    ]

    def compile_with(self, data):
        return az.compile_all(census_file(self, data))

    def test_sigil_hard_seams_never_graft_or_airlock(self):
        pairs = self.HARD + [("E5:E5M1", "E5:E5M2", "")]
        maps = [{"id": m, "linedefs": 100, "width": 1024,
                 "height": 1024}
                for pair in pairs for m in pair[:2]]
        census = {
            "maps": list({m["id"]: m for m in maps}.values()),
            "seams": [{"src": s, "dst": d, "seam_score": 100,
                       "geometry": good_geometry(
                           airlock_proven=True)}
                      for s, d, _r in pairs],
        }
        _m, _o, _oo, seams, clusters = self.compile_with(census)
        for src, dst, rule in self.HARD:
            seam = seam_between(seams, src, dst)
            self.assertEqual(seam.bucket, "RED", seam.id)
            self.assertEqual(seam.fallback_mode, "host", seam.id)
            self.assertFalse(seam.cluster_join, seam.id)
            self.assertIn(rule, [d["rule"] for d in seam.denials],
                          seam.id)
        # Mainline E5M1>E5M2 is census-eligible only with
        # proven geometry (not grafted); GREEN stays
        # true-graft-only.
        self.assertEqual(
            seam_between(seams, "E5:E5M1",
                         "E5:E5M2").bucket, "GREEN")
        for op_clusters in clusters:
            for origins in op_clusters:
                for src, dst in zip(origins, origins[1:]):
                    self.assertNotIn(
                        (src, dst),
                        [(s, d) for s, d, _r in self.HARD])

    def test_sigil_verified_secret_legs_route_roles_clusters(self):
        # R64: secrets inline after their hosts; E5
        # boundary unmoved, E6 boundary moves to
        # E6M4>E6M5 (E6M5>E6M6 mainline inside OP10).
        # Hosts are secret-host, secrets singleton
        # clusters never co-resident, skips join the
        # mainline around them.
        maps, ops, op_of, seams, clusters = az.compile_all()
        self.assertEqual(ops[6], ["E5:E5M1", "E5:E5M2",
                                  "E5:E5M3", "E5:E5M4",
                                  "E5:E5M5"])
        self.assertEqual(ops[7], ["E5:E5M6", "E5:E5M9",
                                  "E5:E5M7", "E5:E5M8"])
        self.assertEqual(ops[8], ["E6:E6M1", "E6:E6M2",
                                  "E6:E6M3", "E6:E6M9",
                                  "E6:E6M4"])
        self.assertEqual(ops[9], ["E6:E6M5", "E6:E6M6",
                                  "E6:E6M7", "E6:E6M8"])
        self.assertEqual(maps["E5:E5M6"]["role"],
                         "secret-host")
        self.assertEqual(maps["E6:E6M3"]["role"],
                         "secret-host")
        self.assertEqual(maps["E5:E5M8"]["role"], "finale")
        self.assertEqual(maps["E6:E6M8"]["role"], "finale")
        for src, dst, kinds, bucket, join in (
                ("E5:E5M6", "E5:E5M9", ["secret"], "RED",
                 False),
                ("E5:E5M9", "E5:E5M7", ["secret-return"],
                 "RED", False),
                ("E5:E5M6", "E5:E5M7", ["skip"], "YELLOW",
                 True),
                ("E6:E6M3", "E6:E6M9", ["secret"], "RED",
                 False),
                ("E6:E6M9", "E6:E6M4", ["secret-return"],
                 "RED", False),
                ("E6:E6M3", "E6:E6M4", ["skip"], "YELLOW",
                 True)):
            seam = seam_between(seams, src, dst)
            self.assertEqual(seam.kinds, kinds, seam.id)
            self.assertEqual(seam.bucket, bucket, seam.id)
            self.assertEqual(seam.cluster_join, join,
                             seam.id)
        boundary = seam_between(seams, "E6:E6M4",
                                "E6:E6M5")
        self.assertTrue(boundary.boundary)
        self.assertEqual(boundary.bucket, "RED")
        mainline = seam_between(seams, "E6:E6M5",
                                "E6:E6M6")
        self.assertFalse(mainline.boundary)
        self.assertEqual(mainline.bucket, "YELLOW")
        self.assertTrue(mainline.cluster_join)
        # No wrong-host / stale unverified leg remains.
        for src, dst in (("E5:E5M8", "E5:E5M9"),
                         ("E5:E5M9", "E6:E6M1"),
                         ("E6:E6M8", "E6:E6M9"),
                         ("E6:E6M9", "DOOM2:MAP01")):
            self.assertNotIn((src, dst), seams)
        self.assertEqual(
            clusters[op_of["E5:E5M6"]],
            [["E5:E5M6", "E5:E5M7"], ["E5:E5M8"],
             ["E5:E5M9"]])
        self.assertEqual(
            clusters[op_of["E6:E6M3"]],
            [["E6:E6M1", "E6:E6M2", "E6:E6M3",
              "E6:E6M4"], ["E6:E6M9"]])
        self.assertEqual(
            clusters[op_of["E6:E6M5"]],
            [["E6:E6M5", "E6:E6M6", "E6:E6M7"],
             ["E6:E6M8"]])

    def test_sigil_no_invented_secret_leg_or_map(self):
        # Only E5M6 / E6M3 host the verified R64 legs, so
        # a census seam inventing a wrong host (the
        # retired E?M8 placeholder or any other map) or
        # a wrong return, or an invented E5M10/E6M10,
        # fails closed.
        for src, dst in (("E5:E5M8", "E5:E5M9"),
                         ("E5:E5M5", "E5:E5M9"),
                         ("E5:E5M9", "E5:E5M8"),
                         ("E5:E5M9", "E5:E5M6"),
                         ("E6:E6M8", "E6:E6M9"),
                         ("E6:E6M6", "E6:E6M9"),
                         ("E6:E6M9", "E6:E6M7"),
                         ("E6:E6M9", "E6:E6M3")):
            with self.assertRaises(az.Fail, msg=(src, dst)):
                self.compile_with({"seams": [
                    {"src": src, "dst": dst, "seam_score": 100,
                     "geometry": good_geometry(
                         airlock_proven=True)}]})
        for mid in ("E5:E5M10", "E6:E6M10"):
            with self.assertRaises(az.Fail, msg=mid):
                self.compile_with({"maps": [
                    {"id": mid, "linedefs": 1}]})

    def _tampered_check(self, mutate):
        """Compile default, mutate one op doc, re-hash, check.

        The untampered manifest must pass first (valid
        manifest passes); structure is re-derived before
        generic totals, so relabel alone fails closed.
        """
        import hashlib
        with tempfile.TemporaryDirectory() as td:
            out = os.path.join(td, "a")
            self.assertEqual(az.main(
                ["auto_stitch", "compile", "--out", out]), 0)
            self.assertEqual(az.main(
                ["auto_stitch", "check", "--out", out]), 0)
            name, doc = mutate(out)
            data = json.dumps(doc, sort_keys=True,
                              separators=(",", ":")).encode()
            with open(os.path.join(out, name), "wb") as fh:
                fh.write(data)
            index_path = os.path.join(out, "index.json")
            with open(index_path) as fh:
                index = json.load(fh)
            index["files"][name] = hashlib.sha256(data).hexdigest()
            with open(index_path, "w") as fh:
                json.dump(index, fh)
            return az.main(["auto_stitch", "check", "--out", out])

    @staticmethod
    def _load(out, name):
        with open(os.path.join(out, name)) as fh:
            return json.load(fh)

    def test_check_rejects_sigil_relabelled_boss_and_secret(self):
        # Secret / secret-return / skip / boss-exit /
        # boundary / bridge seam relabelled mainline
        # GREEN fails closed (structure re-derived).
        for op, seam_id in (
                ("op-08.json", "SEAM:E5:E5M6>E5:E5M9"),
                ("op-08.json", "SEAM:E5:E5M9>E5:E5M7"),
                ("op-08.json", "SEAM:E5:E5M6>E5:E5M7"),
                ("op-08.json", "SEAM:E5:E5M7>E5:E5M8"),
                ("op-09.json", "SEAM:E6:E6M3>E6:E6M9"),
                ("op-09.json", "SEAM:E6:E6M9>E6:E6M4"),
                ("op-09.json", "SEAM:E6:E6M3>E6:E6M4"),
                ("op-10.json", "SEAM:E6:E6M7>E6:E6M8"),
                ("op-07.json", "SEAM:E5:E5M5>E5:E5M6"),
                ("op-09.json", "SEAM:E6:E6M4>E6:E6M5"),
                ("op-08.json", "SEAM:E5:E5M8>E6:E6M1"),
                ("op-10.json", "SEAM:E6:E6M8>DOOM2:MAP01")):
            def mutate(out, op=op, seam_id=seam_id):
                doc = self._load(out, op)
                seam = next(x for x in doc["seams"]
                            if x["id"] == seam_id)
                seam.update(kind="mainline", kinds=["mainline"],
                            bucket="GREEN", fallback_mode="graft",
                            denials=[], cluster_join=True,
                            operation_boundary=False,
                            sector_exit_triggers=0,
                            trigger_assembly_segments=1,
                            trigger_assembly_grouping="single",
                            airlock_front_min_headroom=128,
                            airlock_trigger_min_unit_max_headroom=128)
                return op, doc
            self.assertEqual(self._tampered_check(mutate), 1,
                             seam_id)

    def test_check_rejects_sigil_invented_or_deleted_seam(self):
        # Invented wrong-host leg: E5M8 finale as secret
        # host (the retired placeholder; verified host
        # is E5M6, R64).
        def invent(out):
            doc = self._load(out, "op-08.json")
            doc["seams"].append({
                "id": "SEAM:E5:E5M8>E5:E5M9",
                "src": "E5:E5M8", "dst": "E5:E5M9",
                "kind": "secret", "kinds": ["secret"],
                "bucket": "RED", "fallback_mode": "host",
                "operation": "OP08", "dst_operation": "OP08",
                "operation_boundary": False,
                "cluster_join": False,
                "denials": [{"rule": "H-SECRET",
                             "reason": "invented wrong host",
                             "evidence": {}}]})
            return "op-08.json", doc
        self.assertEqual(self._tampered_check(invent), 1)

        def delete(out):
            doc = self._load(out, "op-09.json")
            doc["seams"] = [s for s in doc["seams"] if s["id"] !=
                            "SEAM:E6:E6M3>E6:E6M9"]
            return "op-09.json", doc
        self.assertEqual(self._tampered_check(delete), 1)

    def test_check_rejects_sigil_role_placement_and_numerics(self):
        def secret_role(out):
            doc = self._load(out, "op-08.json")
            m = next(x for x in doc["maps"]
                     if x["id"] == "E5:E5M9")
            m["role"] = "normal"  # E5M9 is the secret map
            return "op-08.json", doc
        self.assertEqual(self._tampered_check(secret_role), 1)

        def host_role(out):
            doc = self._load(out, "op-10.json")
            m = next(x for x in doc["maps"]
                     if x["id"] == "E6:E6M8")
            # E6M8 finale hosts nothing (R64 host E6M3).
            m["role"] = "secret-host"
            return "op-10.json", doc
        self.assertEqual(self._tampered_check(host_role), 1)

        def host_demote(out):
            doc = self._load(out, "op-08.json")
            m = next(x for x in doc["maps"]
                     if x["id"] == "E5:E5M6")
            m["role"] = "normal"  # R64 secret host
            return "op-08.json", doc
        self.assertEqual(self._tampered_check(host_demote), 1)

        def chapter(out):
            doc = self._load(out, "op-09.json")
            m = next(x for x in doc["maps"]
                     if x["id"] == "E6:E6M1")
            m["chapter"] = "E5"  # plan chapter is E6
            return "op-09.json", doc
        self.assertEqual(self._tampered_check(chapter), 1)

        def placement(out):
            doc = self._load(out, "op-07.json")
            doc["route_maps"] = [
                "E5:E5M9" if x == "E5:E5M5" else x
                for x in doc["route_maps"]]
            return "op-07.json", doc
        self.assertEqual(self._tampered_check(placement), 1)

        def negative(out):
            doc = self._load(out, "op-07.json")
            m = next(x for x in doc["maps"]
                     if x["id"] == "E5:E5M1")
            m["linedefs"] = -1  # sentinel is not a census count
            return "op-07.json", doc
        self.assertEqual(self._tampered_check(negative), 1)

        def bool_count(out):
            doc = self._load(out, "op-09.json")
            seam = next(x for x in doc["seams"] if x["id"] ==
                        "SEAM:E6:E6M1>E6:E6M2")
            seam["sector_exit_triggers"] = True
            return "op-09.json", doc
        self.assertEqual(self._tampered_check(bool_count), 1)

        def negative_segments(out):
            doc = self._load(out, "op-09.json")
            seam = next(x for x in doc["seams"] if x["id"] ==
                        "SEAM:E6:E6M1>E6:E6M2")
            seam["trigger_assembly_segments"] = -3
            return "op-09.json", doc
        self.assertEqual(
            self._tampered_check(negative_segments), 1)


class E4GuardsTest(unittest.TestCase):
    """E4 lane (separate class for integrator merge).

    Plan data only (Campaign.kt / CampaignMaps): E4
    (Thy Flesh Consumed) is 9 maps E4M1..E4M9, OP05
    design roster (E4M1,E4M2,E4M9,E4M3..E4M6) + OP06
    (E4M7,E4M8), E4M8 finale, E4M9 secret role. R63
    verified secret leg (measured E4M2 secret exit,
    Glenn approved): E4M2->E4M9->E4M3 + E4M2->E4M3
    skip; E4M8 hosts nothing and the old E4M8>E4M9
    secret-host-unverified placeholder is retired; no
    Master branch hosts in E4. E4 was the only chapter
    whose roster/seam skeleton check did not re-derive,
    so a re-hashed manifest (totals/report edited to
    agree) relabelling the boss-exit or unverified-
    secret seam mainline GREEN, flipping E4M9's role,
    inventing/deleting a seam, or writing negative/bool
    numerics passed: 15/17 tamper probes accepted at
    c0b69b5 (bool boundary/numeric already rejected by
    the R48 generic check), all rejected with this
    guard; R63 probes cover the verified leg, skip,
    and moved Operation boundary the same way.
    """

    HARD = [
        ("E3:E3M8", "E4:E4M1", "H-BRIDGE"),
        ("E4:E4M2", "E4:E4M9", "H-SECRET"),
        ("E4:E4M9", "E4:E4M3", "H-SECRET-RETURN"),
        ("E4:E4M6", "E4:E4M7", "O-BOUNDARY"),
        ("E4:E4M7", "E4:E4M8", "H-BOSS-EXIT"),
        ("E4:E4M8", "E5:E5M1", "H-BRIDGE"),
    ]

    def compile_with(self, data):
        return az.compile_all(census_file(self, data))

    def test_e4_hard_seams_never_graft_or_airlock(self):
        pairs = self.HARD + [("E4:E4M1", "E4:E4M2", "")]
        maps = [{"id": m, "linedefs": 100, "width": 1024,
                 "height": 1024}
                for pair in pairs for m in pair[:2]]
        census = {
            "maps": list({m["id"]: m for m in maps}.values()),
            "seams": [{"src": s, "dst": d, "seam_score": 100,
                       "geometry": good_geometry(
                           airlock_proven=True)}
                      for s, d, _r in pairs],
        }
        _m, _o, _oo, seams, clusters = self.compile_with(census)
        for src, dst, rule in self.HARD:
            seam = seam_between(seams, src, dst)
            self.assertEqual(seam.bucket, "RED", seam.id)
            self.assertEqual(seam.fallback_mode, "host", seam.id)
            self.assertFalse(seam.cluster_join, seam.id)
            self.assertIn(rule, [d["rule"] for d in seam.denials],
                          seam.id)
        # Mainline E4M1>E4M2 is census-eligible only with
        # proven geometry (not grafted); GREEN stays
        # true-graft-only.
        self.assertEqual(
            seam_between(seams, "E4:E4M1",
                         "E4:E4M2").bucket, "GREEN")
        for op_clusters in clusters:
            for origins in op_clusters:
                for src, dst in zip(origins, origins[1:]):
                    self.assertNotIn(
                        (src, dst),
                        [(s, d) for s, d, _r in self.HARD])

    def test_e4_verified_secret_leg_route_roles_seams_clusters(self):
        # R63: design Op5 roster with E4M9 inline after
        # host E4M2; OP06 is the E4 remainder. E4M2 is
        # secret-host, E4M9 secret singleton, the skip
        # joins the mainline cluster around it, and the
        # Operation boundary sits at E4M6>E4M7 (E4M5>E4M6
        # is mainline inside Op5).
        maps, ops, op_of, seams, clusters = az.compile_all()
        self.assertEqual(ops[4], ["E4:E4M1", "E4:E4M2",
                                  "E4:E4M9", "E4:E4M3",
                                  "E4:E4M4", "E4:E4M5",
                                  "E4:E4M6"])
        self.assertEqual(ops[5], ["E4:E4M7", "E4:E4M8"])
        self.assertEqual(maps["E4:E4M2"]["role"], "secret-host")
        self.assertEqual(maps["E4:E4M9"]["role"], "secret")
        self.assertEqual(maps["E4:E4M3"]["role"], "normal")
        self.assertEqual(maps["E4:E4M8"]["role"], "finale")
        secret = seam_between(seams, "E4:E4M2", "E4:E4M9")
        self.assertEqual(secret.kinds, ["secret"])
        self.assertEqual(secret.bucket, "RED")
        self.assertFalse(secret.cluster_join)
        ret = seam_between(seams, "E4:E4M9", "E4:E4M3")
        self.assertEqual(ret.kinds, ["secret-return"])
        self.assertEqual(ret.bucket, "RED")
        self.assertFalse(ret.cluster_join)
        skip = seam_between(seams, "E4:E4M2", "E4:E4M3")
        self.assertEqual(skip.kinds, ["skip"])
        self.assertEqual(skip.bucket, "YELLOW")
        self.assertTrue(skip.cluster_join)
        boundary = seam_between(seams, "E4:E4M6", "E4:E4M7")
        self.assertTrue(boundary.boundary)
        self.assertEqual(boundary.bucket, "RED")
        self.assertIn("O-BOUNDARY",
                      [d["rule"] for d in boundary.denials])
        mainline = seam_between(seams, "E4:E4M5", "E4:E4M6")
        self.assertFalse(mainline.boundary)
        self.assertEqual(mainline.bucket, "YELLOW")
        self.assertTrue(mainline.cluster_join)
        # No wrong-host / stale unverified leg remains.
        for src, dst in (("E4:E4M8", "E4:E4M9"),
                         ("E4:E4M9", "E5:E5M1")):
            self.assertNotIn((src, dst), seams)
        self.assertEqual(
            clusters[op_of["E4:E4M2"]],
            [["E4:E4M1", "E4:E4M2", "E4:E4M3", "E4:E4M4",
              "E4:E4M5", "E4:E4M6"], ["E4:E4M9"]])
        self.assertEqual(clusters[op_of["E4:E4M7"]],
                         [["E4:E4M7"], ["E4:E4M8"]])

    def test_e4_no_invented_secret_leg_or_map(self):
        # Only E4M2 hosts the verified E4 secret leg, so a
        # census seam inventing a wrong host (E4M8 finale
        # as host -- the retired placeholder -- or any
        # other E4 map) or a wrong return, or an invented
        # E4M10, fails closed.
        for src, dst in (("E4:E4M8", "E4:E4M9"),
                         ("E4:E4M6", "E4:E4M9"),
                         ("E4:E4M9", "E4:E4M7"),
                         ("E4:E4M9", "E4:E4M2")):
            with self.assertRaises(az.Fail, msg=(src, dst)):
                self.compile_with({"seams": [
                    {"src": src, "dst": dst, "seam_score": 100,
                     "geometry": good_geometry(
                         airlock_proven=True)}]})
        with self.assertRaises(az.Fail, msg="E4:E4M10"):
            self.compile_with({"maps": [
                {"id": "E4:E4M10", "linedefs": 1}]})

    def _tampered_check(self, mutate):
        """Compile default, mutate one op doc, re-hash, check.

        The untampered manifest must pass first (valid
        manifest passes); structure is re-derived before
        generic totals, so relabel alone fails closed.
        """
        import hashlib
        with tempfile.TemporaryDirectory() as td:
            out = os.path.join(td, "a")
            self.assertEqual(az.main(
                ["auto_stitch", "compile", "--out", out]), 0)
            self.assertEqual(az.main(
                ["auto_stitch", "check", "--out", out]), 0)
            name, doc = mutate(out)
            data = json.dumps(doc, sort_keys=True,
                              separators=(",", ":")).encode()
            with open(os.path.join(out, name), "wb") as fh:
                fh.write(data)
            index_path = os.path.join(out, "index.json")
            with open(index_path) as fh:
                index = json.load(fh)
            index["files"][name] = hashlib.sha256(data).hexdigest()
            with open(index_path, "w") as fh:
                json.dump(index, fh)
            return az.main(["auto_stitch", "check", "--out", out])

    @staticmethod
    def _load(out, name):
        with open(os.path.join(out, name)) as fh:
            return json.load(fh)

    def test_check_rejects_e4_relabelled_boss_and_secret(self):
        # Secret / secret-return / skip / boss-exit /
        # boundary / bridge seam relabelled mainline GREEN
        # fails closed (totals/report edited to agree or
        # not: structure is re-derived first).
        for op, seam_id in (
                ("op-05.json", "SEAM:E4:E4M2>E4:E4M9"),
                ("op-05.json", "SEAM:E4:E4M9>E4:E4M3"),
                ("op-05.json", "SEAM:E4:E4M2>E4:E4M3"),
                ("op-06.json", "SEAM:E4:E4M7>E4:E4M8"),
                ("op-05.json", "SEAM:E4:E4M6>E4:E4M7"),
                ("op-04.json", "SEAM:E3:E3M8>E4:E4M1"),
                ("op-06.json", "SEAM:E4:E4M8>E5:E5M1")):
            def mutate(out, op=op, seam_id=seam_id):
                doc = self._load(out, op)
                seam = next(x for x in doc["seams"]
                            if x["id"] == seam_id)
                seam.update(kind="mainline", kinds=["mainline"],
                            bucket="GREEN", fallback_mode="graft",
                            denials=[], cluster_join=True,
                            operation_boundary=False,
                            sector_exit_triggers=0,
                            trigger_assembly_segments=1,
                            trigger_assembly_grouping="single",
                            airlock_front_min_headroom=128,
                            airlock_trigger_min_unit_max_headroom=128)
                return op, doc
            self.assertEqual(self._tampered_check(mutate), 1,
                             seam_id)

    def test_check_rejects_e4_invented_or_deleted_seam(self):
        # Invented wrong-host leg: E4M8 finale as secret
        # host (the retired placeholder; verified host is
        # E4M2, R63).
        def invent(out):
            doc = self._load(out, "op-06.json")
            doc["seams"].append({
                "id": "SEAM:E4:E4M8>E4:E4M9",
                "src": "E4:E4M8", "dst": "E4:E4M9",
                "kind": "secret", "kinds": ["secret"],
                "bucket": "RED", "fallback_mode": "host",
                "operation": "OP06", "dst_operation": "OP05",
                "operation_boundary": False,
                "cluster_join": False,
                "denials": [{"rule": "H-SECRET",
                             "reason": "invented wrong host",
                             "evidence": {}}]})
            return "op-06.json", doc
        self.assertEqual(self._tampered_check(invent), 1)

        # Deleting any leg of the verified E4 secret route
        # (entry, return, or skip) or the moved Operation
        # boundary fails closed.
        for seam_id in ("SEAM:E4:E4M2>E4:E4M9",
                        "SEAM:E4:E4M9>E4:E4M3",
                        "SEAM:E4:E4M2>E4:E4M3",
                        "SEAM:E4:E4M6>E4:E4M7"):
            def delete(out, seam_id=seam_id):
                doc = self._load(out, "op-05.json")
                doc["seams"] = [s for s in doc["seams"]
                                if s["id"] != seam_id]
                return "op-05.json", doc
            self.assertEqual(self._tampered_check(delete), 1,
                             seam_id)

    def test_check_rejects_e4_role_placement_and_numerics(self):
        # R63 roles: E4M2 secret-host, E4M9 secret (both
        # OP05); flipping either, or moving the host role
        # to E4M8, fails closed.
        for op, map_id, bad_role in (
                ("op-05.json", "E4:E4M9", "normal"),
                ("op-05.json", "E4:E4M2", "normal"),
                ("op-06.json", "E4:E4M8", "secret-host"),
                ("op-06.json", "E4:E4M8", "secret"),
                ("op-05.json", "E4:E4M9", "finale")):
            def role(out, op=op, map_id=map_id,
                     bad_role=bad_role):
                doc = self._load(out, op)
                m = next(x for x in doc["maps"]
                         if x["id"] == map_id)
                m["role"] = bad_role
                return op, doc
            self.assertEqual(self._tampered_check(role), 1,
                             map_id)

        def chapter_lump(out):
            doc = self._load(out, "op-05.json")
            m = next(x for x in doc["maps"]
                     if x["id"] == "E4:E4M1")
            m["chapter"] = "E9"  # plan chapter is E4
            m["lump"] = "E9M1"
            return "op-05.json", doc
        self.assertEqual(self._tampered_check(chapter_lump), 1)

        def placement(out):
            # E4M7 belongs to OP06, not the design Op5
            # roster; E4M9 belongs inline in OP05.
            doc = self._load(out, "op-05.json")
            doc["route_maps"] = [
                "E4:E4M7" if x == "E4:E4M6" else x
                for x in doc["route_maps"]]
            return "op-05.json", doc
        self.assertEqual(self._tampered_check(placement), 1)

        def placement_secret(out):
            doc = self._load(out, "op-06.json")
            doc["route_maps"] = doc["route_maps"] + ["E4:E4M9"]
            return "op-06.json", doc
        self.assertEqual(
            self._tampered_check(placement_secret), 1)

        def seam_operation(out):
            doc = self._load(out, "op-06.json")
            seam = next(x for x in doc["seams"] if x["id"] ==
                        "SEAM:E4:E4M7>E4:E4M8")
            seam["operation"] = "OP05"
            seam["dst_operation"] = "OP05"
            return "op-06.json", doc
        self.assertEqual(
            self._tampered_check(seam_operation), 1)

        def negative(out):
            doc = self._load(out, "op-05.json")
            m = next(x for x in doc["maps"]
                     if x["id"] == "E4:E4M1")
            m["linedefs"] = -1  # sentinel is not a census count
            return "op-05.json", doc
        self.assertEqual(self._tampered_check(negative), 1)

        def bool_linedefs(out):
            doc = self._load(out, "op-05.json")
            m = next(x for x in doc["maps"]
                     if x["id"] == "E4:E4M1")
            m["linedefs"] = True  # bool is not a count
            return "op-05.json", doc
        self.assertEqual(
            self._tampered_check(bool_linedefs), 1)

        def bool_index(out):
            # _strict_eq: False == 0 / True == 1 must not
            # pass exact-match re-derivation.
            doc = self._load(out, "op-05.json")
            next(x for x in doc["maps"]
                 if x["id"] == "E4:E4M1")["index"] = False
            next(x for x in doc["maps"]
                 if x["id"] == "E4:E4M2")["index"] = True
            return "op-05.json", doc
        self.assertEqual(self._tampered_check(bool_index), 1)

        def bool_count(out):
            doc = self._load(out, "op-05.json")
            seam = next(x for x in doc["seams"] if x["id"] ==
                        "SEAM:E4:E4M1>E4:E4M2")
            seam["sector_exit_triggers"] = True
            return "op-05.json", doc
        self.assertEqual(self._tampered_check(bool_count), 1)

        def negative_segments(out):
            doc = self._load(out, "op-05.json")
            seam = next(x for x in doc["seams"] if x["id"] ==
                        "SEAM:E4:E4M1>E4:E4M2")
            seam["trigger_assembly_segments"] = -3
            return "op-05.json", doc
        self.assertEqual(
            self._tampered_check(negative_segments), 1)


class BoolIntHardeningTest(unittest.TestCase):
    """R48 hardening: bool == int must not pass check.

    At bfbea75 a re-hashed manifest with index=false/true
    (== 0/1), operation_boundary=0/1, cluster_join=0,
    E4 seam numerics true/false, or totals GREEN=false
    (== 0) all passed `check` (9/9 probes rc=0). Exact
    re-derivation and generic totals now compare types.
    """

    def _tampered_check(self, mutate, target="op"):
        import hashlib
        with tempfile.TemporaryDirectory() as td:
            out = os.path.join(td, "a")
            self.assertEqual(az.main(
                ["auto_stitch", "compile", "--out", out]), 0)
            self.assertEqual(az.main(
                ["auto_stitch", "check", "--out", out]), 0)
            if target == "index":
                path = os.path.join(out, "index.json")
                with open(path) as fh:
                    doc = json.load(fh)
                mutate(doc)
                with open(path, "w") as fh:
                    json.dump(doc, fh)
            else:
                name, doc = mutate(out)
                data = json.dumps(
                    doc, sort_keys=True,
                    separators=(",", ":")).encode()
                with open(os.path.join(out, name), "wb") as fh:
                    fh.write(data)
                index_path = os.path.join(out, "index.json")
                with open(index_path) as fh:
                    index = json.load(fh)
                index["files"][name] = \
                    hashlib.sha256(data).hexdigest()
                with open(index_path, "w") as fh:
                    json.dump(index, fh)
            return az.main(
                ["auto_stitch", "check", "--out", out])

    @staticmethod
    def _find(out, pred):
        for i in range(1, 31):
            name = "op-%02d.json" % i
            with open(os.path.join(out, name)) as fh:
                doc = json.load(fh)
            if pred(doc):
                return name, doc
        raise KeyError("no op doc matches")

    def test_check_rejects_bool_index_and_int_boundary(self):
        def index_false(out):
            name, doc = self._find(out, lambda d: any(
                m["id"] == "E1:E1M1" for m in d["maps"]))
            next(m for m in doc["maps"]
                 if m["id"] == "E1:E1M1")["index"] = False
            return name, doc
        self.assertEqual(self._tampered_check(index_false), 1)

        def index_true(out):
            name, doc = self._find(out, lambda d: any(
                m["id"] == "E1:E1M2" for m in d["maps"]))
            next(m for m in doc["maps"]
                 if m["id"] == "E1:E1M2")["index"] = True
            return name, doc
        self.assertEqual(self._tampered_check(index_true), 1)

        for value in (0, 1):
            def boundary(out, value=value):
                name, doc = self._find(out, lambda d: any(
                    s["operation_boundary"] is bool(value)
                    for s in d["seams"]))
                seam = next(
                    s for s in doc["seams"]
                    if s["operation_boundary"] is bool(value))
                seam["operation_boundary"] = value
                return name, doc
            self.assertEqual(
                self._tampered_check(boundary), 1, value)

    def test_check_rejects_int_cluster_join_and_bool_numerics(self):
        def cluster_join(out):
            name, doc = self._find(out, lambda d: any(
                s["bucket"] == "RED"
                and s["cluster_join"] is False
                for s in d["seams"]))
            seam = next(s for s in doc["seams"]
                        if s["bucket"] == "RED"
                        and s["cluster_join"] is False)
            seam["cluster_join"] = 0
            return name, doc
        self.assertEqual(self._tampered_check(cluster_join), 1)

        # E4 seams: generic check must reject bool
        # numerics (the E4 chapter guard now does too).
        for field, value in (
                ("sector_exit_triggers", True),
                ("trigger_assembly_segments", True),
                ("airlock_front_min_headroom", False)):
            def numeric(out, field=field, value=value):
                name, doc = self._find(out, lambda d: any(
                    s["src"].startswith("E4:")
                    for s in d["seams"]))
                seam = next(s for s in doc["seams"]
                            if s["src"].startswith("E4:"))
                seam[field] = value
                if field == "airlock_front_min_headroom":
                    seam["airlock_trigger_min_unit_max_"
                         "headroom"] = False
                return name, doc
            self.assertEqual(
                self._tampered_check(numeric), 1, field)

    def test_check_rejects_bool_totals(self):
        def totals(index):
            index["totals"]["seam_buckets"]["GREEN"] = False
        self.assertEqual(
            self._tampered_check(totals, target="index"), 1)



class SkipLiftTest(unittest.TestCase):
    """R49: Glenn lifted H-SKIP (22 Dec 2026).

    The normal exit of a verified secret host past its
    secret map is mainline: E1M3->E1M4, E2M5->E2M6,
    E3M6->E3M7 (R61), E4M2->E4M3 (R63), E5M6->E5M7 and
    E6M3->E6M4 (R64) and MAP15->MAP16
    (DOOM2/PLUTONIA/TNT) -- exactly the nine skip seams
    SECRET_LEGS derives. They bucket like mainline seams
    (geometry/score/caps/boundary gates) and cluster-join
    host to return around the secret singleton. Secret
    leg + return stay hard breaks, secret map never
    co-resident. In the built-in no-geometry census every
    skip is unverified YELLOW until a real-pack census
    audit, same as every mainline seam -- no GREEN is
    claimed.
    """

    SKIPS = [("E1:E1M3", "E1:E1M4", "E1:E1M9"),
             ("E2:E2M5", "E2:E2M6", "E2:E2M9"),
             ("E3:E3M6", "E3:E3M7", "E3:E3M9"),
             ("E4:E4M2", "E4:E4M3", "E4:E4M9"),
             ("E5:E5M6", "E5:E5M7", "E5:E5M9"),
             ("E6:E6M3", "E6:E6M4", "E6:E6M9"),
             ("DOOM2:MAP15", "DOOM2:MAP16", "DOOM2:MAP31"),
             ("PLUTONIA:MAP15", "PLUTONIA:MAP16",
              "PLUTONIA:MAP31"),
             ("TNT:MAP15", "TNT:MAP16", "TNT:MAP31")]

    def compile_with(self, data):
        return az.compile_all(census_file(self, data))

    def test_all_nine_skips_mainline_yellow_cluster_join(self):
        _m, _o, op_of, seams, clusters = az.compile_all()
        skips = [s for s in seams.values() if s.kind == "skip"]
        self.assertEqual(
            sorted((s.src, s.dst) for s in skips),
            sorted((a, b) for a, b, _sec in self.SKIPS))
        for src, dst, secret in self.SKIPS:
            seam = seam_between(seams, src, dst)
            self.assertEqual(seam.kinds, ["skip"], seam.id)
            self.assertEqual(seam.bucket, "YELLOW", seam.id)
            self.assertTrue(seam.cluster_join, seam.id)
            self.assertNotIn(
                "H-SKIP", [d["rule"] for d in seam.denials],
                seam.id)
            self.assertIn(
                "A-GEOMETRY-UNVERIFIED",
                [d["rule"] for d in seam.denials], seam.id)
            op_clusters = clusters[op_of[src]]
            joined = [c for c in op_clusters if src in c]
            self.assertEqual(len(joined), 1, seam.id)
            self.assertIn(dst, joined[0], seam.id)
            self.assertNotIn(secret, joined[0], seam.id)
            self.assertIn([secret], clusters[op_of[secret]],
                          secret)
        # Nested secret host MAP31 gets no skip: its normal
        # exit is the secret-return, still hard.
        nested = seam_between(seams, "DOOM2:MAP31",
                              "DOOM2:MAP16")
        self.assertEqual(nested.kind, "secret-return")
        self.assertEqual(nested.bucket, "RED")

    def test_secret_and_return_still_hard_with_good_geometry(self):
        pairs = [("E1:E1M3", "E1:E1M9", "H-SECRET"),
                 ("E1:E1M9", "E1:E1M4", "H-SECRET-RETURN"),
                 ("DOOM2:MAP15", "DOOM2:MAP31", "H-SECRET"),
                 ("DOOM2:MAP32", "DOOM2:MAP16",
                  "H-SECRET-RETURN")]
        census = {
            "maps": [{"id": m, "linedefs": 100, "width": 1024,
                      "height": 1024}
                     for m in sorted({x for p in pairs
                                      for x in p[:2]})],
            "seams": [{"src": a, "dst": b, "seam_score": 100,
                       "geometry": good_geometry(
                           airlock_proven=True)}
                      for a, b, _r in pairs],
        }
        _m, _o, _oo, seams, _c = self.compile_with(census)
        for src, dst, rule in pairs:
            seam = seam_between(seams, src, dst)
            self.assertEqual(seam.bucket, "RED", seam.id)
            self.assertEqual(seam.fallback_mode, "host",
                             seam.id)
            self.assertFalse(seam.cluster_join, seam.id)
            denial = next(d for d in seam.denials
                          if d["rule"] == rule)
            self.assertIn("never grafted, never co-resident",
                          denial["reason"], seam.id)

    def test_skip_buckets_like_mainline_geometry_and_caps(self):
        def census(geom, lines=100):
            return {
                "maps": [{"id": m, "linedefs": lines,
                          "width": 1024, "height": 1024}
                         for m in ("E1:E1M3", "E1:E1M4")],
                "seams": [{"src": "E1:E1M3", "dst": "E1:E1M4",
                           "seam_score": 100,
                           "geometry": geom}],
            }
        # Proven geometry: GREEN-eligible, graft fallback.
        _m, _o, _oo, seams, clusters = self.compile_with(
            census(good_geometry()))
        seam = seam_between(seams, "E1:E1M3", "E1:E1M4")
        self.assertEqual(seam.bucket, "GREEN")
        self.assertEqual(seam.fallback_mode, "graft")
        self.assertTrue(seam.cluster_join)
        # Failed geometry gate, no airlock: RED, split.
        _m, _o, _oo, seams, clusters = self.compile_with(
            census(good_geometry(
                trigger_east_edge_vertical_one_sided=False)))
        seam = seam_between(seams, "E1:E1M3", "E1:E1M4")
        self.assertEqual(seam.bucket, "RED")
        self.assertFalse(seam.cluster_join)
        self.assertIn("G-TRIGGER-EDGE",
                      [d["rule"] for d in seam.denials])
        self.assertNotIn("E1:E1M4",
                         next(c for c in clusters[0]
                              if "E1:E1M3" in c))
        # Cluster cap overflow: RED C-LINEDEF-CAP, split.
        # All five mainline maps censused at 20000: joins
        # reach 60000 at E1M3, the skip join to E1M4 would
        # take the cluster to 80000 over the 65535 cap.
        cap_census = census(good_geometry(), lines=20000)
        cap_census["maps"] = [
            {"id": m, "linedefs": 20000, "width": 1024,
             "height": 1024}
            for m in ("E1:E1M1", "E1:E1M2", "E1:E1M3",
                      "E1:E1M4", "E1:E1M5")]
        _m, _o, _oo, seams, clusters = self.compile_with(
            cap_census)
        seam = seam_between(seams, "E1:E1M3", "E1:E1M4")
        self.assertEqual(seam.bucket, "RED")
        self.assertIn("C-LINEDEF-CAP",
                      [d["rule"] for d in seam.denials])
        self.assertFalse(seam.cluster_join)

    def test_tampered_skip_secret_labels_fail_closed(self):
        import hashlib

        def tampered(mutate):
            with tempfile.TemporaryDirectory() as td:
                out = os.path.join(td, "a")
                self.assertEqual(az.main(
                    ["auto_stitch", "compile", "--out", out]), 0)
                self.assertEqual(az.main(
                    ["auto_stitch", "check", "--out", out]), 0)
                path = os.path.join(out, "op-01.json")
                with open(path) as fh:
                    doc = json.load(fh)
                mutate(doc)
                data = json.dumps(
                    doc, sort_keys=True,
                    separators=(",", ":")).encode()
                with open(path, "wb") as fh:
                    fh.write(data)
                index_path = os.path.join(out, "index.json")
                with open(index_path) as fh:
                    index = json.load(fh)
                index["files"]["op-01.json"] = \
                    hashlib.sha256(data).hexdigest()
                with open(index_path, "w") as fh:
                    json.dump(index, fh)
                return az.main(
                    ["auto_stitch", "check", "--out", out])

        def relabel_secret_as_skip(doc):
            seam = next(x for x in doc["seams"] if x["id"] ==
                        "SEAM:E1:E1M3>E1:E1M9")
            seam.update(kind="skip", kinds=["skip"],
                        bucket="YELLOW", cluster_join=True)

        def relabel_skip_as_secret(doc):
            seam = next(x for x in doc["seams"] if x["id"] ==
                        "SEAM:E1:E1M3>E1:E1M4")
            seam.update(kind="secret", kinds=["secret"])

        def secret_co_resident(doc):
            doc["clusters"] = [{
                "id": "OP01-C1",
                "origins": ["E1:E1M1", "E1:E1M2", "E1:E1M3",
                            "E1:E1M9", "E1:E1M4", "E1:E1M5"],
                "bucket": "YELLOW", "linedefs": None,
                "shelf_span_x": None}]

        def invented_skip(doc):
            seam = dict(next(x for x in doc["seams"]
                             if x["id"] ==
                             "SEAM:E1:E1M3>E1:E1M4"))
            seam.update(id="SEAM:E1:E1M3>E1:E1M5",
                        dst="E1:E1M5")
            doc["seams"].append(seam)

        for mutate in (relabel_secret_as_skip,
                       relabel_skip_as_secret,
                       secret_co_resident, invented_skip):
            self.assertEqual(tampered(mutate), 1,
                             mutate.__name__)


if __name__ == "__main__":
    unittest.main()
