#!/usr/bin/env python3
"""Synthetic tests for build_operation.py and verify_operation.py.

Every map here is two square rooms made up in this file. No real pack and no
WAD or map payload of any game is read or needed.
"""
import contextlib
import io
import json
import os
import struct
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_operation as bo
import verify_operation as vo

STYLE = {
    "light": 160, "wall": "TWALL", "floor_flat": "TFLOOR", "ceiling_flat": "TCEIL", "riser": "TSTEP",
    "track": "TTRACK", "door_face": "TDOOR", "door_floor": "TFLOOR", "door_ceiling": "TCEIL",
}
TEXTURES = ["TWALL", "TSTEP", "TDOOR", "TTRACK", "TSWITCH", "SW1TEST"]
FLATS = ["TFLOOR", "TCEIL", "TLAMP"]
p8 = lambda s: s.encode().ljust(8, b"\0")


def room_map(floor, exit_special=11, start=True, inner_special=0, inner_tag=0, room_tag=0, extra_exit=0, island=False, more=(), corner=(512, 256), step="-", under=None):
    """Two rooms, 0..256 and 256..512, with a 64-wide switch wall in the east
    wall (line 3) and a 64-wide plain wall in the west wall (line 7). With
    `island` a third room stands apart to the south, 0..128 and -384..-256,
    with a landing pad in it. `more` things come last. `corner` moves the
    north-east corner, which slants line 5. `step` is a picture for the lower
    part of the line between the rooms (line 10). `under` adds a wall of the
    west room along line 5, right on it (0) or that far in front of it."""
    v = [(0, 0), (0, 96), (0, 160), (0, 256), (256, 256), corner, (512, 160), (512, 96), (512, 0), (256, 0)]
    lines, sides, segs = [], [], [[], []]
    for i in range(10):
        a, b = i, (i + 1) % 10
        room = 0 if v[a][0] + v[b][0] < 512 else 1
        special = {6: exit_special, 4: extra_exit}.get(i, 0)
        sides.append(struct.pack("<hh8s8s8sH", 0, 0, p8("-"), p8("-"), p8("TSWITCH" if special else "TWALL"), room))
        lines.append(struct.pack("<7H", a, b, 1, special, 0, len(sides) - 1, 0xFFFF))
        segs[room].append((a, b, bo.bam(v[b][0] - v[a][0], v[b][1] - v[a][1]), i, 0, 0))
    sides += [struct.pack("<hh8s8s8sH", 0, 0, p8("-"), p8(step), p8("-"), r) for r in (1, 0)]
    lines.append(struct.pack("<7H", 9, 4, 4, inner_special, inner_tag, 10, 11))
    segs[1].append((9, 4, bo.bam(0, 1), 10, 0, 0))
    segs[0].append((4, 9, bo.bam(0, -1), 10, 1, 0))
    if under is not None:   # a second wall of the other room along the east wall, `under` it or that far in front of it
        n = len(v); v += [(512 - under, 256), (512 - under, 160)] if under else []; e = (n, n + 1) if under else (5, 6)
        sides.append(struct.pack("<hh8s8s8sH", 0, 0, p8("-"), p8("-"), p8("TWALL"), 0)); lines.append(struct.pack("<7H", *e, 1, 0, 0, len(sides) - 1, 0xFFFF))
        segs[1].append((*e, bo.bam(0, -1), len(lines) - 1, 0, 0))
    things = [(64, 64, 0, 1, 7), (96, 64, 0, 11, 7)] if start else []
    things.append((400, 128, 0, 2015, 7)); things += more
    flat = segs[0] + segs[1]; leaves = [(len(segs[0]), 0), (len(segs[1]), len(segs[0]))]
    nodes = struct.pack("<12hHH", 256, 0, 0, 256, 256, 0, 256, 512, 256, 0, 0, 256, 0x8001, 0x8000); tags = [0, room_tag]
    if island:
        n = len(v); v += [(0, -384), (0, -256), (128, -256), (128, -384)]; leaves.append((4, len(flat))); tags.append(0)
        for i in range(4):
            a, b = n + i, n + (i + 1) % 4
            sides.append(struct.pack("<hh8s8s8sH", 0, 0, p8("-"), p8("-"), p8("TWALL"), 2)); lines.append(struct.pack("<7H", a, b, 1, 0, 0, len(sides) - 1, 0xFFFF))
            flat.append((a, b, bo.bam(v[b][0] - v[a][0], v[b][1] - v[a][1]), len(lines) - 1, 0, 0))
        nodes += struct.pack("<12hHH", 0, -128, 256, 0, -256, -384, 0, 128, 256, 0, 0, 512, 0x8002, 0)      # south of -128 lies the third room
        things.append((64, -320, 0, 14, 7))
    pk = lambda f, rows: b"".join(struct.pack(f, *r) for r in rows)
    return [
        ("THINGS", pk("<hhHHH", things)), ("LINEDEFS", b"".join(lines)), ("SIDEDEFS", b"".join(sides)),
        ("VERTEXES", pk("<hh", v)), ("SEGS", pk("<6H", flat)),
        ("SSECTORS", pk("<HH", leaves)), ("NODES", nodes),
        ("SECTORS", b"".join(struct.pack("<hh8s8shHH", floor, floor + 128, p8("TFLOOR"), p8("TCEIL"), 160, 0, t) for t in tags)),
        ("REJECT", bytes(2 if island else 1)), ("BLOCKMAP", b""),
    ]


def wad_bytes(maps, lists=None):
    texture = lambda n: p8(n) + struct.pack("<ihhih", 0, 64, 128, 0, 0)
    head = 4 + 4 * len(TEXTURES)
    tex = struct.pack("<i", len(TEXTURES)) + b"".join(struct.pack("<i", head + 22 * i) for i in range(len(TEXTURES))) + b"".join(map(texture, TEXTURES))
    lumps = (lists or [("TEXTURE1", tex)]) + [("F_START", b"")] + [(f, bytes(4096)) for f in FLATS] + [("F_END", b"")]
    for name, m in maps:
        lumps += [(name, b"")] + m
    body, entries = b"", b""
    for n, d in lumps:
        entries += struct.pack("<ii8s", 12 + len(body), len(d), p8(n)); body += d
    return struct.pack("<4sii", b"PWAD", len(lumps), 12 + len(body)) + body + entries


GAP = 512   # units between one map's switch wall and the next map's west side


def join(i, f0, f1, x0=None, name=None, wide=(96, 160)):
    """A straight join: outer door, airlock with a lamp, inner door, steps, hall, entry door."""
    x = 1024 * i + 512 if x0 is None else x0
    n = max(0, -(-abs(f1 - f0) // 16) - 1)
    rooms = [
        {"id": "outer", "door": "outer", "rect": [x, 96, x + 16, 160], "floor": f0},
        {"id": "airlock", "rect": [x + 16, 64, x + 144, 192], "floor": f0, "ceiling": f0 + 72},
        {"id": "lamp", "inside": "airlock", "rect": [x + 48, 96, x + 112, 160], "floor": f0, "ceiling": f0 + 80, "ceiling_flat": "TLAMP"},
        {"id": "inner", "door": "inner", "rect": [x + 144, 96, x + 160, 160], "floor": f0},
        {"id": "landing", "rect": [x + 160, 64, x + 192, 192], "floor": f0, "ceiling": max(f0, f1) + 96}]
    if n:
        rooms.append({"id": "steps", "steps": n, "climbs": "e", "rect": [x + 192, 64, x + 192 + 16 * n, 192], "floor": [f0, f1], "ceiling": max(f0, f1) + 96})
    rooms += [
        {"id": "hall", "rect": [x + 192 + 16 * n, wide[0] - 32, x + GAP - 16, wide[1] + 32], "floor": f1, "ceiling": max(f0, f1) + 96},
        {"id": "entry", "door": "entry", "rect": [x + GAP - 16, wide[0], x + GAP, wide[1]], "floor": f1}]
    return {"name": name or "J%d" % i, "from": {"map": "E1M%d" % (i + 1), "line": 6}, "to": {"map": "E1M%d" % (i + 2), "line": 1}, "rooms": rooms,
            "trips": [{"from": [x + 64, 64], "to": [x + 64, 192], "special": 106, "tag": "outer"},
                      {"from": [x + 80, 64], "to": [x + 80, 192], "special": 106, "tag": "inner"},
                      {"from": [x + GAP - 64, wide[0] - 32], "to": [x + GAP - 64, wide[1] + 32], "special": 106, "tag": "entry"}],
            "route": [[x, 128], [x + GAP, 128]]}


def plan(floors=(0, 40), **over):
    n = len(floors)
    maps = [{"name": "E1M%d" % (i + 1), "at": [1024 * i, 0], "tag_base": 1000 * i} for i in range(n)]
    p = {"output_map": "E9M1", "seam_tag_base": 30000, "maps": maps, "styles": {"default": dict(STYLE)},
         "joins": [join(i, *floors[i:i + 2]) for i in range(n - 1)], "exits_kept": [{"map": "E1M%d" % n, "line": 6}]}
    p.update(over)
    return p


def lines_of(l):
    return list(struct.iter_unpack("<7H", l["LINEDEFS"]))


def rooms_of(l):
    return list(struct.iter_unpack("<hh8s8shHH", l["SECTORS"]))


class BuildTest(unittest.TestCase):
    def source(self, floors=(0, 40), **kw):
        return wad_bytes([("E1M%d" % (i + 1), room_map(f, **kw)) for i, f in enumerate(floors)])

    def run_build(self, p, src):
        lumps, op, _, tree = bo.build(p, bo.Wad(src))
        d = tempfile.TemporaryDirectory(); self.addCleanup(d.cleanup)
        a, b = os.path.join(d.name, "src.wad"), os.path.join(d.name, "out.wad")
        with open(a, "wb") as f:
            f.write(src)
        bo.write_wad(b, lumps)
        self.assertEqual(tree.mixed, 0)
        r = vo.check(b, a, 4000)
        self.assertTrue(r["ok"], json.dumps(r))
        return op, r, dict(lumps)

    def refused(self, p, src, words):
        with self.assertRaises(bo.PlanError) as c:
            bo.build(p, bo.Wad(src))
        self.assertIn(words, str(c.exception))

    # ---- joins
    def test_up_down_and_level(self):
        for floors in ((0, 40), (40, 0), (0, 0), (-64, -200)):
            self.run_build(plan(floors), self.source(floors))

    def test_five_maps_in_a_row(self):
        floors = (0, 40, -24, 100, 100)
        _, _, l = self.run_build(plan(floors), self.source(floors))
        info = json.loads(l["OPSEAMS"])
        self.assertEqual([m["map"] for m in info["maps"]], ["E1M1", "E1M2", "E1M3", "E1M4", "E1M5"])
        self.assertEqual(len({t for j in info["joins"] for t in j["tags"].values()}), 12)

    def test_exit_becomes_door_and_last_exit_stays(self):
        _, _, l = self.run_build(plan(), self.source())
        info = json.loads(l["OPSEAMS"]); lines = lines_of(l); j = info["joins"][0]
        self.assertEqual(lines[j["switch_line"]][3:5], (115, 30000))
        self.assertEqual(j["switch_line"], j["exit_line"])
        self.assertEqual(lines[j["entry_line"]][3:5], (106, 30002))  # entry threshold re-opens: two-way join, no seal-behind soft-lock
        self.assertEqual([lines[e["merged_line"]][3] for e in info["exits"]], [11])
        self.assertEqual([lines[t["line"]][3:5] for t in j["trips"] if t["tag"] == 30001], [(106, 30001)] * 3)  # cut in three by the lamp

    def test_switch_can_open_another_wall(self):
        """the switch stays a wall and the wall beside it lifts"""
        p = plan((0, 0)); j = p["joins"][0]; j["from"]["door"] = 7
        for r in j["rooms"]:
            if r["id"] == "outer": r["rect"] = [512, 0, 528, 96]
            if r["id"] == "airlock": r["rect"] = [528, 0, 656, 192]
        for t in j["trips"][:2]: t["from"][1] = 0
        _, _, l = self.run_build(p, self.source((0, 0)))
        info = json.loads(l["OPSEAMS"])["joins"][0]; lines = lines_of(l)
        self.assertEqual((info["switch_line"], info["exit_line"]), (6, 7))
        self.assertEqual(lines[6][3:7], (115, 30000, 6, 0xFFFF))
        self.assertEqual(lines[7][3:5], (0, 0)); self.assertNotEqual(lines[7][6], 0xFFFF)

    def test_the_wall_that_opens_can_be_named_by_where_it_is(self):
        def build(**opens):
            p = plan((0, 0)); j = p["joins"][0]; j["from"].update(opens)
            for r in j["rooms"]:
                if r["id"] == "outer": r["rect"] = [512, 0, 528, 96]
                if r["id"] == "airlock": r["rect"] = [528, 0, 656, 192]
            for t in j["trips"][:2]: t["from"][1] = 0
            return bo.build(p, bo.Wad(self.source((0, 0))))[0]
        self.assertEqual(build(at=[[512, 0], [512, 96]]), build(door=7))

    def test_door_to_door(self):
        """two maps with nothing but one door between them"""
        p = plan((0, 0)); p["maps"][1]["at"] = [576, 0]
        p["joins"][0].update(rooms=[{"id": "door", "door": "outer", "rect": [512, 96, 576, 160], "floor": 0}], trips=[], route=[[512, 128], [576, 128]])
        p["joins"][0]["to"]["opens"] = "outer"
        op, _, l = self.run_build(p, self.source((0, 0)))
        self.assertEqual(op.log["joins"][0]["length"], 64)
        self.assertEqual(lines_of(l)[json.loads(l["OPSEAMS"])["joins"][0]["entry_line"]][3:5], (106, 30000))

    def test_join_never_shuts_behind_player(self):
        """soft-lock regression: no close-stay (107) action on any join tag, and a plan asking for one is refused"""
        _, _, l = self.run_build(plan(), self.source())
        info = json.loads(l["OPSEAMS"]); lines = lines_of(l)
        tags = {t for j in info["joins"] for t in j["tags"].values()}
        self.assertEqual([li for li in lines if li[4] in tags and li[3] == 107], [])
        p = plan(); p["joins"][0]["trips"][0]["special"] = 107
        with self.assertRaises(bo.PlanError):
            bo.build(p, bo.Wad(self.source()))

    def round_the_top(self):
        """a plan whose join leaves by the switch, passes the top wall of the same map and goes on to the next map"""
        p = plan((0, 0)); j = p["joins"][0]
        j["rooms"] = [r for r in j["rooms"] if r["id"] in ("outer", "airlock")] + [
            {"id": "side", "rect": [592, 192, 656, 320], "floor": 0, "ceiling": 72},
            {"id": "alcove", "rect": [320, 256, 384, 320], "floor": 0, "ceiling": 72},
            {"id": "top", "rect": [320, 320, 1000, 384], "floor": 0, "ceiling": 72},
            {"id": "down", "rect": [936, 64, 1000, 320], "floor": 0, "ceiling": 72},
            {"id": "entry", "door": "entry", "rect": [1000, 96, 1024, 160], "floor": 0}]
        j["opens"] = [{"map": "E1M1", "line": 4}]; j["trips"] = j["trips"][:1]; j["trips"].append({"from": [936, 192], "to": [1000, 192], "special": 106, "tag": "entry"})
        return p

    def test_way_through_part_of_a_wall(self):
        """a doorway narrower than the map wall it opens"""
        _, _, l = self.run_build(self.round_the_top(), self.source((0, 0)))
        o = next(o for o in json.loads(l["OPSEAMS"])["joins"][0]["opened"] if o["line"] == 4)
        self.assertEqual(len(o["pieces"]), 2)

    def test_an_opened_wall_can_call_a_lift(self):
        """a drawbridge: a player at its foot, in the map's own room, presses it and it comes down"""
        def bridge(**call):
            p = self.round_the_top(); j = p["joins"][0]
            next(r for r in j["rooms"] if r["id"] == "alcove").update(floor=64, travels=[0, 64], tag="bridge", ceiling=136)
            j["opens"][0].update({"special": 123, "tag": "bridge", "face": "TDOOR", **call}); return p
        _, r, l = self.run_build(bridge(), self.source((0, 0)))
        o = next(o for o in json.loads(l["OPSEAMS"])["joins"][0]["opened"] if o["line"] == 4); L = lines_of(l)
        room = next(s for s in rooms_of(l) if s[0] == 64)
        self.assertEqual(L[4][3:5], (123, room[6])); self.assertGreater(room[6], 30000)
        self.assertEqual([L[i][3:5] for i in o["pieces"]], [(0, 0)] * 2)         # only the foot of the bridge answers, not the wall beside it
        self.assertEqual(bo.nm(list(struct.iter_unpack("<hh8s8s8sH", l["SIDEDEFS"]))[L[4][5]][3]), "TDOOR")
        self.assertEqual(r["numbers"]["shared"], {})
        busy = bridge(); busy["maps"][0]["fixes"] = [{"line": 4, "special": 31, "why": "a test"}]
        self.refused(busy, self.source((0, 0)), "does something of its own")
        self.refused(bridge(face="NOSUCH"), self.source((0, 0)), "texture NOSUCH")

    def test_way_in_through_part_of_a_wall(self):
        """the same at the other end: the door into the next map is narrower than its wall, if the plan says so"""
        p = plan((0, 0)); j = p["joins"][0]; j["rooms"][-1]["rect"] = [1008, 104, 1024, 152]
        self.refused(p, self.source((0, 0)), "edge for edge")
        j["to"]["part"] = True
        _, _, l = self.run_build(p, self.source((0, 0)))
        j = json.loads(l["OPSEAMS"])["joins"][0]
        o = next(o for o in j["opened"] if o["line"] == j["entry_line"])
        self.assertEqual(len(o["pieces"]), 2)

    def test_door_in_a_slanted_wall(self):
        """the length of a slanted wall is no whole number: rounding must not make its door look too narrow"""
        p = plan((0, 0)); p["maps"][1].update(turn=180, at=[1536, 320]); j = p["joins"][0]; j["to"]["line"] = 5
        # line 5 of the second map now runs from (1072, 64) to (1024, 160)
        j["rooms"] = j["rooms"][:4] + [{"id": "hall", "poly": [[672, 64], [672, 192], [1000, 192], [1008, 152], [1056, 56], [1056, 0], [736, 0]], "floor": 0, "ceiling": 96},
                                       {"id": "entry", "door": "entry", "poly": [[1008, 152], [1024, 160], [1072, 64], [1056, 56]], "floor": 0}]
        j["trips"][2].update({"from": [960, 0], "to": [960, 192]}); j["route"] = [[512, 128], [900, 128], [1048, 112]]
        self.run_build(p, wad_bytes([("E1M1", room_map(0)), ("E1M2", room_map(0, corner=(464, 256)))]))

    def test_a_gate_shows_its_own_picture(self):
        """`face`: a door the player can see before it opens, on either end"""
        p = plan((0, 0)); p["joins"][0]["from"]["face"] = "TDOOR"; p["joins"][0]["to"]["face"] = "TSTEP"
        _, _, l = self.run_build(p, self.source((0, 0)))
        lines, s, j = lines_of(l), list(struct.iter_unpack("<hh8s8s8sH", l["SIDEDEFS"])), json.loads(l["OPSEAMS"])["joins"][0]
        for li, name in ((j["exit_line"], "TDOOR"), (j["entry_line"], "TSTEP")):
            self.assertEqual((s[lines[li][5]][0:3], lines[li][2] & 8), ((0, 0, p8(name)), 0))     # not pegged to the ceiling: it goes up with the door

    def test_a_switch_on_a_step(self):
        """a two-sided line can be the switch if a switch picture is on it; one without is refused"""
        def source(step): return wad_bytes([("E1M1", room_map(0, exit_special=0, inner_special=11, step=step)), ("E1M2", room_map(0))])
        p = plan((0, 0)); p["joins"][0]["from"].update(line=10, door=6)
        self.refused(p, source("TSTEP"), "the switch must be a wall")
        _, _, l = self.run_build(p, source("SW1TEST"))
        self.assertEqual(lines_of(l)[10][3:5], (115, 30000))

    def close_plan(self, **join_over):
        """door to door, with the whole east wall lifting: the walls beside the switch go up with it"""
        p = plan((0, 0)); p["maps"][1]["at"] = [576, 0]; j = p["joins"][0]
        j["from"]["with"] = [5, 7]; j["to"]["opens"] = "outer"
        j.update(rooms=[{"id": "door", "door": "outer", "poly": [[512, 0], [512, 256], [576, 160], [576, 96]], "floor": 0}], trips=[], route=[[512, 128], [576, 128]])
        j.update(join_over)
        return p

    def test_walls_beside_the_switch_lift_with_it(self):
        _, _, l = self.run_build(self.close_plan(), self.source((0, 0)))
        lines, s = lines_of(l), list(struct.iter_unpack("<hh8s8s8sH", l["SIDEDEFS"]))
        self.assertEqual([lines[i][3:5] for i in (5, 6, 7)], [(0, 0), (115, 30000), (0, 0)])
        self.assertEqual({rooms_of(l)[s[lines[i][6]][5]][6] for i in (5, 6, 7)}, {30000})   # one door behind all three

    def test_a_gate_over_parts_of_two_walls(self):
        """a gate may take a stretch of each wall it lifts, if the plan says `part`; what is left stays wall"""
        p = self.close_plan(); p["joins"][0]["rooms"][0]["poly"] = [[512, 64], [512, 192], [576, 160], [576, 96]]
        self.refused(p, self.source((0, 0)), "edge for edge")
        p["joins"][0]["from"]["part"] = True
        _, _, l = self.run_build(p, self.source((0, 0)))
        lines, v = lines_of(l), list(struct.iter_unpack("<hh", l["VERTEXES"])); o = {o["line"]: o["pieces"] for o in json.loads(l["OPSEAMS"])["joins"][0]["opened"]}
        ends = lambda i: sorted(v[q][1] for q in lines[i][:2])
        self.assertEqual({i: (ends(i), [ends(q) for q in o[i]]) for i in (5, 6, 7)},
                         {7: ([64, 96], [[0, 64]]), 6: ([96, 160], []), 5: ([160, 192], [[192, 256]])})
        self.assertTrue(all(lines[q][6] == 0xFFFF for i in (5, 7) for q in o[i]))
        self.assertEqual(bo.build(p, bo.Wad(self.source((0, 0))))[2][0].gap(), 128)     # only the opening counts as the way through

    def test_walls_that_cannot_lift_together_are_refused(self):
        p = self.close_plan(); p["joins"][0]["from"]["with"] = [5, 3]
        self.refused(p, self.source((0, 0)), "must join up with it")
        p = self.close_plan(); p["joins"][0]["from"]["with"] = [5, 4]; p["exits_kept"] += [{"map": "E1M1", "line": 4}, {"map": "E1M2", "line": 4}]
        self.refused(p, self.source((0, 0), extra_exit=51), "does something of its own")

    def test_picture_rides_up_with_the_door(self):
        """the wall looks the same while the door is shut, and its picture goes up with the door"""
        seen = []
        for ride in (False, True):
            _, _, l = self.run_build(self.close_plan(pictures_ride=ride), self.source((0, 0)))
            q = lines_of(l)[6]; s = list(struct.iter_unpack("<hh8s8s8sH", l["SIDEDEFS"])); rooms = rooms_of(l)
            front, behind = rooms[s[q[5]][5]], rooms[s[q[6]][5]]
            hangs = bool(q[2] & 8); self.assertEqual(hangs, not ride)
            # top edge of the picture: hung from the room's ceiling, or standing on the bottom of the door
            seen.append(((front[1] if hangs else behind[1] + 128) + s[q[5]][1]) % 128)
        self.assertEqual(seen[0], seen[1])

    def test_a_point_inside_a_bent_room(self):
        for pts in ([(0, 0), (64, 0), (64, 64), (0, 64)], [(0, 0), (512, 0), (512, 16), (16, 16), (16, 512), (0, 512)],
                    [(800, -6800), (752, -6832), (720, -6832), (672, -6800), (704, -6848), (768, -6848)]):
            for q in (pts, pts[::-1]):
                if sum(a[0] * b[1] - b[0] * a[1] for a, b in zip(q, q[1:] + q[:1])) < 0:       # rooms run clockwise, as the builder keeps them
                    self.assertTrue(bo.in_poly(bo.spot(q), q), q)

    # ---- maps turned, raised, reshaped
    def test_every_turn(self):
        for turn, at, wall, y in ((0, [1024, 0], 1, (96, 160)), (90, [1280, 0], 3, (0, 256)), (180, [1536, 320], 5, (64, 160)), (270, [1024, 256], 9, (0, 256))):
            p = plan((0, 0)); p["maps"][1].update(turn=turn, at=at); p["joins"][0] = join(0, 0, 0, wide=y); p["joins"][0]["to"]["line"] = wall
            _, r, l = self.run_build(p, self.source((0, 0)))
            t = [t for t in struct.iter_unpack("<hhHHH", l["THINGS"]) if t[3] == 2015][1]
            x, y_ = {0: (400, 128), 90: (-128, 400), 180: (-400, -128), 270: (128, -400)}[turn]
            self.assertEqual(t[:3], (x + at[0], y_ + at[1], turn))
            self.assertEqual(json.loads(l["OPSEAMS"])["maps"][1]["turn"], turn)

    def test_whole_map_raised(self):
        p = plan((0, 0)); p["maps"][1]["raise"] = -40
        _, _, l = self.run_build(p, self.source((0, 40)))
        self.assertEqual([s[:2] for s in rooms_of(l)[:4]], [(0, 128), (0, 128), (0, 128), (0, 128)])

    def test_scenery_corner_moves_and_nothing_else(self):
        p = plan(); p["maps"][0]["scenery"] = {"sectors": [0], "move": [[[0, 256], [-32, 288]]]}
        self.run_build(p, self.source())
        p["maps"][0]["scenery"] = {"sectors": [0], "move": [[[256, 256], [256, 300]]]}
        self.refused(p, self.source(), "would change room [1]")

    def test_line_fix_changes_only_that_line(self):
        p = plan(); p["maps"][1]["fixes"] = [{"line": 10, "special": 12608}]
        _, _, l = self.run_build(p, self.source((0, 40), inner_special=8, inner_tag=7, room_tag=7))
        self.assertEqual([lines_of(l)[i][3] for i in (10, 21)], [8, 12608])

    def test_line_fix_with_another_number_of_its_own_map(self):
        p = plan(); p["maps"][1]["fixes"] = [{"line": 10, "special": 106, "tag": 5}]
        _, _, l = self.run_build(p, self.source((0, 40), inner_special=8, inner_tag=7, room_tag=5))
        self.assertEqual([lines_of(l)[i][3:5] for i in (10, 21)], [(8, 7), (106, 1005)])
        self.assertEqual([m.get("fixed_tags") for m in json.loads(l["OPSEAMS"])["maps"]], [None, {"10": 1005}])

    # ---- ways into a map whose start lies deep inside it, and rooms that go somewhere else
    def tunnel_plan(self, tag=7):
        """from E1M1 underneath E1M2, up through its first room from wall to wall, and in by its north wall"""
        p = plan((0, 0)); through = {"map": "E1M2", "sector": 0}; gate = {"tag": tag, "face": "TWALL"}
        p["joins"][0].update(to={"map": "E1M2", "line": 4}, rooms=[
            {"id": "outer", "door": "outer", "rect": [512, 96, 528, 160], "floor": 0},
            {"id": "bend", "poly": [[528, -192], [528, 192], [656, 192], [656, -64], [1152, -64], [1152, -192]], "floor": 0, "ceiling": 96},
            {"id": "mouth", "rect": [1088, -64, 1152, 0], "floor": 0, "ceiling": 72},
            {"id": "tunnel", "through": through, "rect": [1088, 0, 1152, 256]},
            {"id": "gate-w", "through": through, "gate": gate, "rect": [1072, 0, 1088, 256]},
            {"id": "gate-e", "through": through, "gate": gate, "rect": [1152, 0, 1168, 256]},
            {"id": "out", "rect": [1088, 256, 1152, 272], "floor": 0, "ceiling": 72},
            {"id": "hall", "rect": [1088, 272, 1536, 400], "floor": 0, "ceiling": 96},
            {"id": "entry", "door": "entry", "rect": [1280, 256, 1536, 272], "floor": 0}],
            trips=[{"from": [528, 0], "to": [656, 0], "special": 106, "tag": "outer"}, {"from": [1200, 272], "to": [1200, 400], "special": 106, "tag": "entry"}],
            route=[[512, 128], [592, 128], [592, -128], [1120, -128], [1120, 330], [1400, 330], [1400, 256]])
        return p

    def test_tunnel_through_a_maps_own_room(self):
        src = self.source((0, 0), inner_special=88, inner_tag=7, room_tag=7)
        _, r, l = self.run_build(self.tunnel_plan(), src)
        info = json.loads(l["OPSEAMS"])["joins"][0]; rooms = rooms_of(l)
        self.assertEqual([(g["map"], g["tag"]) for g in info["gates"]], [("E1M2", 1007)] * 2)
        for g in info["gates"]:
            self.assertEqual(rooms[g["sector"]][:2] + rooms[g["sector"]][6:], (0, 0, 1007))    # shut, and it answers to E1M2's own number
        self.assertEqual(rooms[info["rooms"]["tunnel"]][:2], (0, 128))                         # as high as the room it goes through
        self.assertEqual(sorted(c["line"] for c in info["cuts"]), [11 + 3, 11 + 9])
        self.assertEqual([len(c["pieces"]) for c in info["cuts"]], [1, 1])                     # what is left of each wall, on both sides of it

    def test_a_gate_with_another_maps_number_is_caught(self):
        src_bytes = self.source((0, 0), inner_special=88, inner_tag=7, room_tag=7)
        lumps = dict(bo.build(self.tunnel_plan(), bo.Wad(src_bytes))[0]); g = json.loads(lumps["OPSEAMS"])["joins"][0]["gates"][0]["sector"]
        d = tempfile.TemporaryDirectory(); self.addCleanup(d.cleanup); src, out = os.path.join(d.name, "src.wad"), os.path.join(d.name, "out.wad")
        with open(src, "wb") as f: f.write(src_bytes)
        for number, good in ((1007, True), (7, False)):
            b = lumps["SECTORS"]; lumps["SECTORS"] = b[:26 * g + 24] + struct.pack("<H", number) + b[26 * g + 26:]
            bo.write_wad(out, list(lumps.items())); self.assertEqual(vo.check(out, src, 4000)["ok"], good, number)

    def halved_piece_verdict(self, p, src_bytes, pick):
        """Build, then shorten one parent/piece line to half its length
        (new midpoint vertex, so no shared corner moves) and re-check:
        the stretch it no longer covers must fail the union check."""
        lumps = dict(bo.build(p, bo.Wad(src_bytes))[0])
        info = json.loads(lumps["OPSEAMS"])["joins"][0]
        piece = pick(info)
        lines, verts = lines_of(lumps), list(struct.iter_unpack("<hh", lumps["VERTEXES"]))
        a, b = verts[lines[piece][0]], verts[lines[piece][1]]
        mid = ((a[0] + b[0]) // 2, (a[1] + b[1]) // 2)
        self.assertNotIn(mid, (a, b))
        lumps["VERTEXES"] += struct.pack("<hh", *mid)
        row = list(lines[piece]); row[1] = len(verts)
        lumps["LINEDEFS"] = lumps["LINEDEFS"][:14 * piece] + struct.pack("<7H", *row) + lumps["LINEDEFS"][14 * piece + 14:]
        d = tempfile.TemporaryDirectory(); self.addCleanup(d.cleanup)
        src, out = os.path.join(d.name, "src.wad"), os.path.join(d.name, "out.wad")
        with open(src, "wb") as f: f.write(src_bytes)
        bo.write_wad(out, list(lumps.items()))
        return vo.check(out, src, 4000)

    def test_halved_cut_piece_is_caught(self):
        """R62 review: parent+pieces on the segment is not enough --
        their union (with the tunnel stretch) must cover it."""
        src = self.source((0, 0), inner_special=88, inner_tag=7, room_tag=7)
        r = self.halved_piece_verdict(self.tunnel_plan(), src,
                                      lambda info: info["cuts"][0]["pieces"][0])
        self.assertFalse(r["ok"], json.dumps(r))
        self.assertIn("cut-union", json.dumps(r["authored_unchanged"]))

    def test_halved_opened_piece_is_caught(self):
        p = plan((0, 0)); j = p["joins"][0]
        j["rooms"] = [r for r in j["rooms"] if r["id"] in ("outer", "airlock")] + [
            {"id": "side", "rect": [592, 192, 656, 320], "floor": 0, "ceiling": 72},
            {"id": "alcove", "rect": [320, 256, 384, 320], "floor": 0, "ceiling": 72},
            {"id": "top", "rect": [320, 320, 1000, 384], "floor": 0, "ceiling": 72},
            {"id": "down", "rect": [936, 64, 1000, 320], "floor": 0, "ceiling": 72},
            {"id": "entry", "door": "entry", "rect": [1000, 96, 1024, 160], "floor": 0}]
        j["opens"] = [{"map": "E1M1", "line": 4}]; j["trips"] = j["trips"][:1]
        j["trips"].append({"from": [936, 192], "to": [1000, 192], "special": 106, "tag": "entry"})
        r = self.halved_piece_verdict(p, self.source((0, 0)),
                                      lambda info: next(o["pieces"][0] for o in info["opened"] if o["line"] == 4))
        self.assertFalse(r["ok"], json.dumps(r))
        self.assertIn("opened-union", json.dumps(r["authored_unchanged"]))

    def test_zero_length_line_fails_not_crashes(self):
        src_bytes = self.source()
        lumps = dict(bo.build(plan(), bo.Wad(src_bytes))[0])
        row = list(lines_of(lumps)[0]); row[1] = row[0]
        lumps["LINEDEFS"] = struct.pack("<7H", *row) + lumps["LINEDEFS"][14:]
        d = tempfile.TemporaryDirectory(); self.addCleanup(d.cleanup)
        src, out = os.path.join(d.name, "src.wad"), os.path.join(d.name, "out.wad")
        with open(src, "wb") as f: f.write(src_bytes)
        bo.write_wad(out, list(lumps.items()))
        r = vo.check(out, src, 4000)
        self.assertFalse(r["ok"])
        self.assertEqual(r["zero_length_lines"], [0])

    def test_bad_tunnels_are_refused(self):
        src = self.source((0, 0), inner_special=88, inner_tag=7, room_tag=7)
        self.refused(self.tunnel_plan(tag=9), src, "has the number 9")
        for r, change, words in (("tunnel", {"rect": [1088, 0, 1152, 200]}, "cannot get from the exit"), ("gate-w", {"through": None}, "a gate needs `through`")):
            p = self.tunnel_plan(); room = next(q for q in p["joins"][0]["rooms"] if q["id"] == r); room.update(change)
            self.refused(p, src, words)

    def shut_room(self, tag=7):
        """E1M2's first room is a wall now: floor and ceiling meet. Its own line 10 moves it later on."""
        maps = [("E1M1", room_map(0)), ("E1M2", [(n, struct.pack("<hh", 128, 128) + d[4:] if n == "SECTORS" else d) for n, d in room_map(0, start=False, inner_special=62, inner_tag=7, room_tag=tag and 8)])]
        n, d = maps[1][1][7]; maps[1][1][7] = (n, d[:24] + struct.pack("<H", tag) + d[26:])
        p = self.tunnel_plan(); j = p["joins"][0]; j["rooms"] = [r for r in j["rooms"] if not r["id"].startswith("gate")]
        next(r for r in j["rooms"] if r["id"] == "tunnel").update(through={"map": "E1M2", "sector": 0, "shut": True}, floor=0, ceiling=72, light=120)
        return p, wad_bytes(maps)

    def test_tunnel_through_a_wall_that_moves_later_on(self):
        p, src = self.shut_room(); _, _, l = self.run_build(p, src)
        info = json.loads(l["OPSEAMS"])["joins"][0]; rooms = rooms_of(l); tunnel = info["rooms"]["tunnel"]; wall = 2
        self.assertEqual((rooms[wall][:2], rooms[wall][6]), ((128, 128), 1007))      # as shut as it was, and it answers to its own number
        self.assertEqual((rooms[tunnel][:2], rooms[tunnel][4], rooms[tunnel][6]), ((0, 72), 120, 0))
        sides = list(struct.iter_unpack("<hh8s8s8sH", l["SIDEDEFS"]))
        between = [li for li in lines_of(l) if li[6] != 0xFFFF and {sides[li[5]][5], sides[li[6]][5]} == {wall, tunnel}]
        self.assertEqual(len(between), 2); self.assertFalse(any(li[2] & 0x80 for li in between))      # both its walls show on the automap
        for li in between:
            faces = {sides[i][5]: sides[i][2:4] for i in li[5:7]}
            self.assertEqual((faces[tunnel][1], faces[wall][0]), (p8("TSTEP"), p8("TSTEP")))          # a picture for what stands up and for what hangs down once the wall moves

    def test_bad_tunnels_through_a_moving_wall_are_refused(self):
        self.refused(*self.shut_room(tag=0), "`shut` is for a room that is a wall now")
        p, _ = self.shut_room(); self.refused(p, self.source((0, 0), inner_special=88, inner_tag=7, room_tag=7), "`shut` is for a room that is a wall now")

    def test_a_tunnel_without_gates_is_open_to_the_corridor(self):
        p = self.tunnel_plan(); p["joins"][0]["rooms"] = [r for r in p["joins"][0]["rooms"] if not r["id"].startswith("gate")]
        _, _, l = self.run_build(p, self.source((0, 0), inner_special=88, inner_tag=7, room_tag=7))
        self.assertEqual(json.loads(l["OPSEAMS"])["joins"][0]["gates"], [])

    def test_a_room_on_its_own_moves_with_its_things(self):
        """a room that only a teleporter reaches can stand somewhere else than its map"""
        p = plan((0, 40)); p["maps"][0]["islands"] = [{"sectors": [2], "by": [-128, -256]}]
        src = wad_bytes([("E1M1", room_map(0, island=True)), ("E1M2", room_map(40))])
        _, _, l = self.run_build(p, src)
        v = list(struct.iter_unpack("<hh", l["VERTEXES"]))
        self.assertEqual(sorted(v[lines_of(l)[i][0]] for i in range(11, 15)), [(-128, -640), (-128, -512), (0, -640), (0, -512)])
        self.assertIn((-64, -576, 0, 14, 7), list(struct.iter_unpack("<hhHHH", l["THINGS"])))
        self.assertEqual(json.loads(l["OPSEAMS"])["maps"][0]["islands"][0]["sectors"], [2])
        p["maps"][0]["islands"] = [{"sectors": [1], "by": [-128, -256]}]
        self.refused(p, src, "joins the rooms to move to another room")
        p["maps"][0]["islands"] = [{"sectors": [2], "by": [-100, 0]}]
        self.refused(p, src, "multiples of 64")

    def test_a_railing_between_the_way_in_and_the_start_is_caught(self):
        """the door opens, and the player stands behind a line that nobody can cross"""
        m = dict(room_map(40)); t = bytearray(m["THINGS"]); l = bytearray(m["LINEDEFS"])
        struct.pack_into("<h", t, 0, 400); struct.pack_into("<H", l, 14 * 10 + 4, 5); m["THINGS"], m["LINEDEFS"] = bytes(t), bytes(l)
        src = wad_bytes([("E1M1", room_map(0)), ("E1M2", list(m.items()))]); p = plan()
        self.refused(p, src, "line 10 keeps the player from E1M2's start")
        p["maps"][1]["scenery"] = {"sectors": [0], "unblock": [10]}
        self.run_build(p, src)

    def test_every_line_of_an_exit_pad_opens_the_way(self):
        p = plan((0, 0)); p["joins"][0]["from"].update(also=[4], special=106)
        src = wad_bytes([("E1M1", room_map(0, extra_exit=52)), ("E1M2", room_map(0))])
        _, _, l = self.run_build(p, src)
        self.assertEqual([lines_of(l)[i][3:5] for i in (4, 6)], [(106, 30000)] * 2)
        self.assertEqual(json.loads(l["OPSEAMS"])["joins"][0]["also_switch_lines"], [4])
        p["joins"][0]["from"]["also"] = [5]; p["exits_kept"].append({"map": "E1M1", "line": 4})
        self.refused(p, src, "line 5 is no exit")

    def test_things_for_no_skill_level_can_stay_behind(self):
        src = wad_bytes([("E1M1", room_map(0, more=[(32, 200, 0, 62, 0), (32, 230, 0, 62, 4)])), ("E1M2", room_map(40))])
        for leave, left in ((False, 2), (True, 1)):
            _, _, l = self.run_build(plan(leave_out_unplaced=leave), src)
            self.assertEqual(sum(t[3] == 62 for t in struct.iter_unpack("<hhHHH", l["THINGS"])), left)
            self.assertEqual(json.loads(l["OPSEAMS"])["maps"][0].get("unplaced_things"), [3] if leave else None)

    def test_a_ledge_becomes_a_step(self):
        p = plan(); p["maps"][0]["scenery"] = {"sectors": [0], "floors": {"0": -16}, "unblock": [10], "run_on": [[0, 1, 2]]}
        _, _, l = self.run_build(p, self.source())
        s = list(struct.iter_unpack("<hh8s8s8sH", l["SIDEDEFS"]))
        self.assertEqual(rooms_of(l)[0][0], -16); self.assertEqual([s[lines_of(l)[i][5]][0] for i in (0, 1, 2)], [0, 96, 160])
        p["maps"][0]["scenery"]["floors"] = {"1": 8}
        self.refused(p, self.source(), "room 1 is not in the list of scenery")

    # ---- far ground cut closer, and things that move with their room
    def rocks(self, *polys, clear=(), wall="TWALL", **more):
        p = plan(); p["maps"][0]["rocks"] = [{"poly": q, "wall": wall, "clear": list(clear), **more} for q in polys]
        return p

    def test_a_rock_takes_a_corner(self):
        for poly in ([[-32, 300], [-32, 224], [0, 224], [64, 256], [64, 300]], [[64, 300], [64, 256], [0, 224], [-32, 224], [-32, 300]]):
            op, r, l = self.run_build(self.rocks(poly), self.source())
            m = op.maps[0]; at = lambda i: [m.verts[v] for v in m.lines[i][:2]]
            self.assertEqual([at(2), at(3), at(11)], [[(0, 160), (0, 224)], [(64, 256), (256, 256)], [(0, 224), (64, 256)]])
            self.assertEqual([m.sides[m.lines[i][5]][0] for i in (2, 3)], [0, 64])          # the picture stays where it was
            self.assertEqual(r["rocks"], {"E1M1": {"rocks": 1, "new_walls": 1, "lines_cut": 2, "things_cleared": 0}})
            self.assertEqual(lines_of(l)[12][:2], tuple(v + len(m.verts) for v in op.maps[1].lines[0][:2]))     # the next map comes after the new wall

    def test_a_rock_in_the_middle_of_a_wall(self):
        src = self.source(more=[(96, 240, 0, 2014, 7)]); poly = [[64, 300], [64, 224], [128, 224], [128, 300]]
        self.refused(self.rocks(poly), src, "is inside the rock: list it in `clear`")
        op, r, l = self.run_build(self.rocks(poly, clear=[3]), src)
        m = op.maps[0]; self.assertEqual([[m.verts[v] for v in m.lines[i][:2]] for i in (3, 11)], [[(0, 256), (64, 256)], [(128, 256), (256, 256)]])
        self.assertEqual(r["rocks"]["E1M1"], {"rocks": 1, "new_walls": 3, "lines_cut": 1, "things_cleared": 1})
        self.assertEqual(sum(t[3] == 2014 for t in struct.iter_unpack("<hhHHH", l["THINGS"])), 1)       # E1M2 keeps its own

    def test_bad_rocks_are_refused(self):
        src = self.source()
        self.refused(self.rocks([[-32, 300], [-32, 224], [64, 290], [64, 300]]), src, "Give it a corner on a whole number there")
        self.refused(self.rocks([[500, 128], [600, 100], [600, 200], [500, 200]]), src, "whole number")
        self.refused(self.rocks([[500, 128], [512, 128], [600, 128], [600, 200], [512, 200], [500, 200]]), src, "line 6 does something, so the rock can't cut it")
        self.refused(self.rocks([[-32, 300], [-32, 150], [32, 150], [32, 300]]), src, "line 2 lies wholly in the rock")
        self.refused(self.rocks([[-32, 300], [-32, 224], [0, 224], [64, 256], [64, 300]], wall="NOSUCH"), src, "texture NOSUCH is not in the source WAD")

    def test_a_rock_may_bend_a_slanted_wall_by_less_than_a_unit(self):
        """line 5 leans, so no upright edge meets it on a whole number"""
        poly = [[470, 300], [470, 230], [540, 230], [540, 300]]; src = self.source(corner=(530, 256))
        self.refused(self.rocks(poly), src, "or let it `snap`")
        op, r, _ = self.run_build(self.rocks(poly, snap=True), src)
        m = op.maps[0]; self.assertEqual([m.verts[v] for v in m.lines[5][:2]], [(525, 230), (512, 160)])
        self.assertEqual(r["rocks"]["E1M1"]["lines_cut"], 2)

    def test_lines_wholly_in_a_rock_go_where_the_plan_says(self):
        poly = [[-32, 300], [-32, 150], [32, 150], [32, 300]]; src = self.source()
        op, r, l = self.run_build(self.rocks(poly, bury=[100, 100]), src)
        m = op.maps[0]; i = m.lines[2]
        self.assertEqual([m.verts[v] for v in i[:2]], [(100, 100), (108, 100)]); self.assertEqual((i[2] & 5, i[3], i[4]), (4, 0, 0))
        self.assertEqual([m.sides[z][2:5] for z in i[5:7]], [["-"] * 3] * 2)
        self.assertEqual(r["rocks"]["E1M1"]["lines_taken_out"], 1)
        self.assertEqual(lines_of(l)[len(m.lines)][:2], tuple(v + len(m.verts) for v in op.maps[1].lines[0][:2]))      # nobody's number changes
        for spot in ([0, 200], [252, 100], [-100, 100]):    # in the rock, across a line, outside the map
            self.refused(self.rocks(poly, bury=spot), src, "need open ground")

    def test_checker_catches_a_line_left_in_a_rock(self):
        src = self.source(); lumps, op, _, _ = bo.build(self.rocks([[-32, 300], [-32, 150], [32, 150], [32, 300]], bury=[100, 100]), bo.Wad(src))
        d = tempfile.TemporaryDirectory(); self.addCleanup(d.cleanup); a, b = os.path.join(d.name, "src.wad"), os.path.join(d.name, "out.wad")
        with open(a, "wb") as f: f.write(src)
        def told(change):
            l = {n: bytearray(x) for n, x in lumps}; change(l); bo.write_wad(b, [(n, bytes(l[n])) for n, _ in lumps])
            r = vo.check(b, a, 500); self.assertFalse(r["ok"]); return json.dumps(r["authored_unchanged"])
        self.assertIn("still shows", told(lambda l: struct.pack_into("<H", l["LINEDEFS"], 14 * 2 + 4, 1)))
        self.assertIn("still shows", told(lambda l: struct.pack_into("8s", l["SIDEDEFS"], 30 * lines_of(l)[2][5] + 20, b"TWALL")))

    def test_the_way_in_can_be_a_wall_that_a_rock_put_up(self):
        """E1M2's west side becomes rock 32 units thick; the join goes through it"""
        p = plan(); m = p["maps"][1]; m["rocks"] = [{"poly": [[-8, -8], [32, -8], [32, 264], [-8, 264]], "wall": "TWALL", "bury": [100, 200], "clear": []}]
        j = p["joins"][0]; hall, entry = j["rooms"][-2:]; hall["rect"][2] += 32; entry["rect"][0] += 32; entry["rect"][2] += 32
        for t in j["trips"][2:]: t["from"][0] += 32; t["to"][0] += 32
        j["route"][-1][0] += 32; j["to"] = {"map": "E1M2", "at": [[1056, 96], [1056, 160]], "part": True}
        op, r, l = self.run_build(p, self.source())
        i = json.loads(l["OPSEAMS"])["joins"][0]["entry_line"]
        self.assertGreaterEqual(i, op.line_base[1] + 11)    # none of the map's own
        j["to"]["at"] = [[1060, 96], [1060, 160]]
        self.refused(p, self.source(), "0 walls of E1M2 run from")

    def test_checker_catches_a_damaged_rock(self):
        src = self.source(); lumps, op, _, _ = bo.build(self.rocks([[64, 300], [64, 224], [128, 224], [128, 300]]), bo.Wad(src))
        d = tempfile.TemporaryDirectory(); self.addCleanup(d.cleanup); a, b = os.path.join(d.name, "src.wad"), os.path.join(d.name, "out.wad")
        with open(a, "wb") as f: f.write(src)
        def told(change):
            l = {n: bytearray(x) for n, x in lumps}; change(l); bo.write_wad(b, [(n, bytes(l[n])) for n, _ in lumps])
            r = vo.check(b, a, 500); self.assertFalse(r["ok"]); return json.dumps(r["authored_unchanged"])
        def info(l, f):
            k = next(n for n in l if n.startswith("OPSEAM")); x = json.loads(bytes(l[k])); f(x["maps"][0]); l[k][:] = json.dumps(x).encode()
        side = lines_of(dict(lumps))[12][5]
        self.assertIn("rock wall", told(lambda l: struct.pack_into("8s", l["SIDEDEFS"], 30 * side + 20, b"TSTEP")))
        self.assertIn("rock cut stretch", told(lambda l: struct.pack_into("<H", l["LINEDEFS"], 14 * 11 + 2, op.maps[0].lines[11][0])))
        self.assertIn("nobody accounts for", told(lambda l: info(l, lambda m: m["rocks"][0].update(lines=[13, 15]))))
        self.assertIn("rock", told(lambda l: info(l, lambda m: m["rocks"][0].update(poly=[[64, 300], [64, 216], [128, 216], [128, 300]]))))

    def test_things_move_with_their_scenery(self):
        p = plan(); p["maps"][0]["scenery"] = {"sectors": [1], "things": {"2": [300, 200]}}
        _, _, l = self.run_build(p, self.source())
        self.assertIn((300, 200, 0, 2015, 7), list(struct.iter_unpack("<hhHHH", l["THINGS"])))
        p["maps"][0]["scenery"]["things"] = {"2": [900, 200]}
        self.refused(p, self.source(), "thing 2")

    # ---- numbers
    def test_same_number_in_two_maps_stays_apart(self):
        _, r, l = self.run_build(plan(), self.source((0, 40), inner_special=88, inner_tag=7, room_tag=7))
        self.assertEqual(r["tagged_specials"], {"same_target": 2, "changed": []})
        self.assertEqual([s[6] for s in rooms_of(l)][:4], [0, 7, 0, 1007])
        self.assertEqual(r["numbers"]["shared"], {})
        self.assertEqual({k: v["numbered_lines"] for k, v in r["numbers"]["owners"].items()}["E1M2"], 1)

    def test_a_join_can_open_a_door_of_the_map_it_leads_to(self):
        x = 512 + GAP - 80; extra = {"from": [x, 64], "to": [x, 192], "special": 106, "tag": 7, "in": "E1M2"}
        src = self.source((0, 40), inner_special=88, inner_tag=7, room_tag=7); p = plan(); p["joins"][0]["trips"].append(extra)
        _, r, l = self.run_build(p, src)
        t = json.loads(l["OPSEAMS"])["joins"][0]["trips"][-1]
        self.assertEqual((t["in"], t["tag"], lines_of(l)[t["line"]][3:5]), ("E1M2", 1007, (106, 1007)))
        self.assertEqual((r["numbers"]["shared"], r["numbers"].get("stray", [])), ({}, []))
        # without the word in the facts lump the same line is a number of E1M2 in somebody else's hands
        info = json.loads(l["OPSEAMS"]); del info["joins"][0]["trips"][-1]["in"]; l["OPSEAMS"] = json.dumps(info).encode()
        d = tempfile.TemporaryDirectory(); self.addCleanup(d.cleanup); a, b = os.path.join(d.name, "src.wad"), os.path.join(d.name, "out.wad")
        with open(a, "wb") as f: f.write(src)
        bo.write_wad(b, list(l.items())); self.assertFalse(vo.check(b, a, 4000)["ok"])
        for change, words in (({"tag": 9}, "has the number 9"), ({"in": "E1M3"}, "only work rooms of the two maps it joins")):
            p = plan((0, 40, 40)); p["joins"][0]["trips"].append({**extra, **change})
            self.refused(p, self.source((0, 40, 40), inner_special=88, inner_tag=7, room_tag=7), words)

    def test_a_wall_under_a_pillars_edge_is_no_stray(self):
        for off, good in ((0, True), (8, False)):           # the same wall out in the room does belong to the wrong one
            src = self.source((0, 0), under=off); d = tempfile.TemporaryDirectory(); self.addCleanup(d.cleanup); a, b = os.path.join(d.name, "src.wad"), os.path.join(d.name, "out.wad")
            with open(a, "wb") as f: f.write(src)
            bo.write_wad(b, bo.build(plan((0, 0)), bo.Wad(src))[0]); self.assertEqual(vo.check(b, a, 4000)["ok"], good, off)

    def test_only_first_map_keeps_starts(self):
        _, r, _ = self.run_build(plan((0, 0, 0)), self.source((0, 0, 0)))
        self.assertEqual(r["starts"]["count_by_type"][1], 1)

    def test_wide_number_blocks(self):
        """a map that uses numbers above 999 gets a wider block; blocks may not run into each other"""
        src = self.source((0, 40), inner_special=88, inner_tag=1044, room_tag=1044); p = plan()
        self.refused(p, src, "set tag_width")
        for m in p["maps"]: m["tag_width"] = 2000
        self.refused(p, src, "overlaps the one of E1M1")
        p["maps"][1]["tag_base"] = 2000
        _, r, l = self.run_build(p, src)
        self.assertEqual([s[6] for s in rooms_of(l)][:4], [0, 1044, 0, 3044])
        self.assertEqual(r["numbers"]["shared"], {})
        p["maps"][1]["tag_base"] = 28500
        self.refused(p, src, "runs into the tags of the joins")

    def test_facts_lump_can_have_its_own_name(self):
        _, _, l = self.run_build(plan(info_lump="OPSEAM2"), self.source())
        self.assertNotIn("OPSEAMS", l); self.assertEqual(json.loads(l["OPSEAM2"])["map"], "E9M1")

    # ---- wall pictures
    def faces_of(self, l, texture, lo):
        """one-sided walls that show `texture`, past the maps' own lines: {(from, to): (x, y)}"""
        v = list(struct.iter_unpack("<hh", l["VERTEXES"])); s = list(struct.iter_unpack("<hh8s8s8sH", l["SIDEDEFS"]))
        return {(v[a], v[b]): s[f][:2] for a, b, _, _, _, f, k in lines_of(l)[lo:] if k == 0xFFFF and bo.nm(s[f][4]) == texture}

    def test_pictures_run_on_round_corners(self):
        """each wall takes up the picture where the wall before it left off, from room to room"""
        _, _, l = self.run_build(plan((0, 40)), self.source((0, 40)))
        F = self.faces_of(l, "TWALL", 2 * 11); after = {a: (b, x) for (a, b), (x, _) in F.items()}; n = 0
        for (a, b), (x, _) in F.items():
            if b in after:
                n += 1; self.assertEqual(after[b][1], (x + abs(b[0] - a[0]) + abs(b[1] - a[1])) % 64, (a, b))
        self.assertGreater(n, 12)

    def test_pictures_stand_on_one_height(self):
        """rooms with different ceilings show the picture at one height when the style names a base"""
        p = plan((0, 40)); p["styles"]["default"]["base"] = 40
        _, _, l = self.run_build(p, self.source((0, 40)))
        rooms = rooms_of(l); s = list(struct.iter_unpack("<hh8s8s8sH", l["SIDEDEFS"]))
        got = {(rooms[s[f][5]][1] + s[f][1]) % 128 for _, _, _, _, _, f, k in lines_of(l)[2 * 11:] if k == 0xFFFF and bo.nm(s[f][4]) == "TWALL"}
        self.assertEqual(got, {40})                         # ceiling + offset is the same everywhere, counted in whole pictures

    def test_lined_up_joins_have_no_breaks(self):
        """with line_up the picture runs on over doorways, under them and across steps too"""
        def breaks(l):
            v = list(struct.iter_unpack("<hh", l["VERTEXES"])); s = list(struct.iter_unpack("<hh8s8s8sH", l["SIDEDEFS"])); R = rooms_of(l); F = []
            for a, b, fl, _, _, f, k in lines_of(l)[2 * 11:]:
                for p, q, me, ot in ((a, b, f, k), (b, a, k, f)):
                    if me == 0xFFFF: continue
                    x, y, up, low, mid, r = s[me]; lo, hi = R[r][:2]
                    if ot == 0xFFFF:
                        parts = [(mid, lo, hi, hi)]
                    else:
                        flo, fhi = R[s[ot][5]][:2]
                        parts = [(up, fhi, hi, hi if fl & 8 else fhi + 128)] * (fhi < hi) + [(low, lo, flo, hi if fl & 16 else flo)] * (flo > lo)
                    F += [(v[p], v[q], x, (top + y) % 128, z0, z1) for t, z0, z1, top in parts if bo.nm(t) == "TWALL"]
            n = lambda f: abs(f[0][0] - f[1][0]) + abs(f[0][1] - f[1][1])
            pairs = [(f, g) for f in F for g in F if f[1] == g[0] and f[0] != g[1] and min(f[5], g[5]) > max(f[4], g[4])]
            return len(pairs), sum((f[2] + n(f) - g[2]) % 64 != 0 or f[3] != g[3] for f, g in pairs)
        found = []
        for line_up in (False, True):
            p = plan((0, 40)); p["styles"]["default"].update(base=0, door_face="TWALL"); p["joins"][0].update(line_up=line_up)
            rooms = {r["id"]: r for r in p["joins"][0]["rooms"]}; rooms["lamp"]["wall"] = "TSWITCH"
            rooms["inner"]["rect"][2] = rooms["landing"]["rect"][0] = 688       # once round landing, steps and hall is now a whole number of pictures
            _, _, l = self.run_build(p, self.source((0, 40))); found.append(breaks(l))
        self.assertGreater(found[0][1], 0); self.assertEqual(found[1][1], 0); self.assertGreater(found[1][0], 20)

    def test_a_face_sets_its_own_start(self):
        p = plan((0, 0)); j = p["joins"][0]
        j["faces"] = [{"room": "airlock", "from": [528, 192], "to": [656, 192], "texture": "TDOOR", "x": 5, "y": 7},
                      {"room": "airlock", "from": [656, 160], "to": [656, 96], "x": 3}, {"room": "inner", "from": [656, 96], "to": [656, 160], "y": 9}]
        op, _, l = self.run_build(p, self.source((0, 0)))
        # two trip lines cut the wall at 576 and 592; the picture, 64 wide, runs on over the cuts
        self.assertEqual(self.faces_of(l, "TDOOR", 2 * 11), {((528, 192), (576, 192)): (5, 7), ((576, 192), (592, 192)): (53, 7), ((592, 192), (656, 192)): (5, 7)})
        v = list(struct.iter_unpack("<hh", l["VERTEXES"])); s = list(struct.iter_unpack("<hh8s8s8sH", l["SIDEDEFS"]))
        a, b, _, _, _, front, back = next(q for q in lines_of(l) if {v[q[0]], v[q[1]]} == {(656, 96), (656, 160)})
        self.assertEqual((s[front][:2], s[back][:2]), ((3, 0), (0, 9)))

    def test_checker_catches_damage(self):
        """The checker must fail on a map that is really broken."""
        src_bytes = self.source((0, 40), inner_special=88, inner_tag=7, room_tag=7)
        lumps = bo.build(plan(), bo.Wad(src_bytes))[0]
        d = tempfile.TemporaryDirectory(); self.addCleanup(d.cleanup)
        src, out = os.path.join(d.name, "src.wad"), os.path.join(d.name, "out.wad")
        with open(src, "wb") as f:
            f.write(src_bytes)

        def verdict(name, change):
            bo.write_wad(out, [(n, change(b) if n == name else b) for n, b in lumps])
            return vo.check(out, src, 4000)["ok"]
        tag = lambda size, at, n: lambda b: b[:size * n + at] + struct.pack("<H", 7) + b[size * n + at + 2:]
        self.assertTrue(verdict("NODES", lambda b: b))
        self.assertFalse(verdict("NODES", lambda b: b[:-4] + b[-2:] + b[-4:-2]))      # root children swapped
        self.assertFalse(verdict("REJECT", lambda b: bytes(len(b))))                  # everything sees everything
        self.assertFalse(verdict("THINGS", lambda b: b[10:]))                         # no player start
        self.assertFalse(verdict("SECTORS", tag(26, 24, 3)))                          # E1M2's room answers to E1M1's number
        self.assertFalse(verdict("LINEDEFS", tag(14, 8, 21)))                         # E1M2's line works E1M1's room

    # ---- two WADs, and what an original map may leave undone
    def test_a_later_wad_lies_over_the_first(self):
        base = self.source(); more = wad_bytes([("E1M2", room_map(72))]); p = plan((0, 72))
        lumps, op, _, _ = bo.build(p, bo.Wad(base, more))
        self.assertEqual([s[0] for s in rooms_of(dict(lumps))[:4]], [0, 0, 72, 72])
        d = tempfile.TemporaryDirectory(); self.addCleanup(d.cleanup); a, b, c = (os.path.join(d.name, n) for n in ("base.wad", "more.wad", "out.wad"))
        for n, x in ((a, base), (b, more)):
            with open(n, "wb") as f: f.write(x)
        bo.write_wad(c, lumps)
        self.assertTrue(vo.check(c, [a, b], 500)["ok"]); self.assertFalse(vo.check(c, a, 500)["ok"])
        q = os.path.join(d.name, "plan.json"); z = os.path.join(d.name, "again.wad")
        with open(q, "w") as f: json.dump(p, f)
        with contextlib.redirect_stdout(io.StringIO()): self.assertEqual(bo.main([q, a, z, "--over", b]), 0)
        with open(c, "rb") as f, open(z, "rb") as g: self.assertEqual(f.read(), g.read())

    def test_maps_that_stay_single_keep_their_entry_in_the_map_info(self):
        """only the last UMAPINFO in a pack counts, so ours has to carry on what the source says about its other maps"""
        def with_info(text):
            d = self.source(); n, o = struct.unpack_from("<ii", d, 4); t = text.encode("latin1")
            return d[:4] + struct.pack("<ii", n + 1, o + len(t)) + d[12:o] + t + d[o:] + struct.pack("<ii8s", o, len(t), p8("UMAPINFO"))
        own = 'map E1M3\n{\n\tLevelName = "A } in a name" // map E1M4\n\tInterText = "one",\n\t\t"two"\n}'
        src = with_info("// ours\nmap E1M1\n{\n Next = \"E1M2\"\n}\n\n" + own + "\nMAP E1M9 { Next = \"E1M4\" }\n")
        p = plan(umapinfo=["MAP E9M1", "{", "}"], umapinfo_keep=["E1M3", "e1m9"])
        lumps, _, _, _ = bo.build(p, bo.Wad(src))
        self.assertEqual(dict(lumps)["UMAPINFO"].decode(), "MAP E9M1\n{\n}\n" + own + '\nMAP E1M9 { Next = "E1M4" }\n')
        p["umapinfo_keep"] = ["E1M4"]; self.refused(p, src, "UMAPINFO of the source says nothing about E1M4")
        p["umapinfo_keep"] = ["E1M3"]; self.refused(p, self.source(), "UMAPINFO of the source says nothing about E1M3")

    def test_every_source_has_its_say_in_the_map_info(self):
        """with two packs each has a UMAPINFO of its own; the later one counts for a map that both name"""
        def with_infos(*texts):
            d = self.source(); n, o = struct.unpack_from("<ii", d, 4); body, entries = b"", b""
            for t in texts: entries += struct.pack("<ii8s", o + len(body), len(t), p8("UMAPINFO")); body += t.encode("latin1")
            return d[:4] + struct.pack("<ii", n + len(texts), o + len(body)) + d[12:o] + body + d[o:] + entries
        src = with_infos('MAP E1M3 { Next = "E1M4" }\nMAP E1M5 { Next = "E1M6" }', 'MAP E1M9 { Next = "E1M4" }\nMAP E1M5 { Next = "E1M7" }')
        lumps, _, _, _ = bo.build(plan(umapinfo=["MAP E9M1", "{", "}"], umapinfo_keep=["E1M3", "E1M5", "E1M9"]), bo.Wad(src))
        self.assertEqual(dict(lumps)["UMAPINFO"].decode(), 'MAP E9M1\n{\n}\nMAP E1M3 { Next = "E1M4" }\nMAP E1M5 { Next = "E1M7" }\nMAP E1M9 { Next = "E1M4" }\n')

    def test_a_later_texture_list_replaces_the_first(self):
        base = self.source(); more = bytearray(self.source()); more = bytes(more.replace(b"TSTEP\0\0\0", b"TOTHER\0\0"))
        self.assertIn("TSTEP", bo.Wad(base).textures())
        both = bo.Wad(base, more).textures(); self.assertIn("TOTHER", both); self.assertNotIn("TSTEP", both)

    def two_looks(self):
        """two sources: the later one has E1M2, and makes the door picture half as high again, out of another patch as well"""
        def with_lists(maps, looks, patches):
            entry = lambda n, h, parts: p8(n) + struct.pack("<ihhih", 0, 64, h, 0, len(parts)) + b"".join(struct.pack("<5h", 0, y, k, 1, 0) for y, k in parts)
            rows = [entry(*q) for q in looks]; at = [4 + 4 * len(rows) + sum(map(len, rows[:i])) for i in range(len(rows))]
            return wad_bytes(maps, [("TEXTURE1", struct.pack("<%di" % (len(at) + 1), len(at), *at) + b"".join(rows)), ("PNAMES", struct.pack("<i", len(patches)) + b"".join(map(p8, patches)))])
        plain = [(n, 128, [(0, 0)]) for n in TEXTURES if n != "TDOOR"]
        return (with_lists([("E1M1", room_map(0))], plain + [("TDOOR", 64, [(0, 1)])], ["WALL", "OLDDOOR"]),
                with_lists([("E1M2", room_map(40))], plain + [("TDOOR", 96, [(0, 1), (64, 2)]), ("TNEW", 128, [(0, 0)])], ["WALL", "DOOR", "SILL"]))

    def test_a_picture_that_a_later_source_changes_keeps_both_looks(self):
        first, later = self.two_looks(); p = plan(own_pictures={"tdoor": "TDOOR2"})
        lumps, op, _, _ = bo.build(p, bo.Wad(first, later)); self.assertEqual(op.tex["TDOOR"], (64, 96))      # the map is lined up for the look it shows
        d = tempfile.TemporaryDirectory(); self.addCleanup(d.cleanup); a, b, c = (os.path.join(d.name, n) for n in ("first.wad", "later.wad", "out.wad"))
        for n, x in ((a, first), (b, later)):
            with open(n, "wb") as f: f.write(x)
        bo.write_wad(c, lumps); r = vo.check(c, [a, b], 2000); self.assertTrue(r["ok"], json.dumps(r))
        looks = vo.pictures(a, b, c)
        self.assertEqual(looks["TDOOR"], (64, 64, (0, 0, "OLDDOOR"))); self.assertEqual(looks["TDOOR2"], (64, 96, (0, 0, "DOOR"), (0, 64, "SILL"))); self.assertIn("TNEW", looks)
        shown = {x for s in struct.iter_unpack("<hh8s8s8sH", dict(lumps)["SIDEDEFS"]) for x in s[2:5]}
        self.assertIn(p8("TDOOR2"), shown); self.assertNotIn(p8("TDOOR"), shown)
        for change, words in ((("TEXTURE1", b"TDOOR2\0\0", b"TDOOR3\0\0"), "TDOOR2 is not the later TDOOR"), (("PNAMES", p8("OLDDOOR"), p8("WALL")), "TDOOR is not what it was"),
                              (("PNAMES", p8("SILL"), p8("WALL")), "TDOOR2 is not the later TDOOR"), (("SIDEDEFS", p8("TDOOR2"), p8("TDOOR")), "a wall of this map still shows TDOOR")):
            bo.write_wad(c, [(n, x.replace(*change[1:]) if n == change[0] else x) for n, x in lumps]); r = vo.check(c, [a, b], 500)
            self.assertFalse(r["ok"]); self.assertIn(words, r["own_pictures"]["faults"])

    def test_bad_names_for_a_changed_picture_are_refused(self):
        src = self.two_looks()
        for own, words in (({"TWALL": "TWALL2"}, "no two sources differ on TWALL"), ({"TNONE": "T2"}, "no two sources differ on TNONE"), ({"TDOOR": "TSTEP"}, "TSTEP is no free name"), ({"TDOOR": "TDOORTALL"}, "TDOORTALL is no free name")):
            with self.assertRaises(bo.PlanError) as c: bo.build(plan(own_pictures=own), bo.Wad(*src))
            self.assertIn(words, str(c.exception))

    def test_a_line_that_names_the_wrong_room_leaves_its_floor_alone(self):
        """a line of the second room, on both sides, drawn in the middle of the first"""
        m = dict(room_map(0)); n = len(m["SIDEDEFS"]) // 30; v = len(m["VERTEXES"]) // 4
        m["SIDEDEFS"] += 2 * struct.pack("<hh8s8s8sH", 0, 0, p8("-"), p8("-"), p8("-"), 1)
        m["VERTEXES"] += struct.pack("<4h", 100, 100, 100, 110)
        m["LINEDEFS"] += struct.pack("<7H", v, v + 1, 4, 0, 0, n, n + 1)
        src = wad_bytes([("E1M1", list(m.items())), ("E1M2", room_map(40))]); lumps, _, _, tree = bo.build(plan(), bo.Wad(src))
        self.assertGreater(tree.mixed, 0)
        d = tempfile.TemporaryDirectory(); self.addCleanup(d.cleanup); a, b = os.path.join(d.name, "src.wad"), os.path.join(d.name, "out.wad")
        with open(a, "wb") as f: f.write(src)
        bo.write_wad(b, lumps); r = vo.check(b, a, 4000)
        self.assertTrue(r["ok"], json.dumps(r)); self.assertGreater(r["subsectors_in_one_room"]["round_a_stray_line"], 0)

    def test_a_teleporter_that_never_had_a_pad_is_told_apart(self):
        _, r, _ = self.run_build(plan(), self.source(inner_special=97, inner_tag=5))
        self.assertEqual(r["numbers"]["teleporters_without_a_pad_in_their_map"], [])
        self.assertEqual([t for _, t in r["numbers"]["without_a_pad_in_the_source_map_too"]], [5, 1005])

    def test_a_pad_on_a_line_counts_for_both_rooms(self):
        for room in (0, 1):
            maps = []
            for i, f in enumerate((0, 40)):
                m = dict(room_map(f, inner_special=97, inner_tag=5, more=[(256, 128, 0, 14, 7)])); z = bytearray(m["SECTORS"])
                struct.pack_into("<H", z, 26 * room + 24, 5); m["SECTORS"] = bytes(z); maps.append(("E1M%d" % (i + 1), list(m.items())))
            _, r, _ = self.run_build(plan(), wad_bytes(maps))
            self.assertNotIn("without_a_pad_in_the_source_map_too", r["numbers"], room)

    def test_hits_box(self):
        box = (0, 0, 10, 10)
        for a, b, hit in (((-5, 5), (15, 5), True), ((2, 2), (3, 3), True), ((-5, 12), (15, 12), False), ((10, -5), (10, 20), True), ((-4, 8), (5, 19), False), ((11, 0), (30, 0), False)):
            self.assertEqual((bo.hits_box(a, b, box), bo.hits_box(b, a, box)), (hit, hit), (a, b))

    def test_same_input_same_bytes(self):
        self.assertEqual(bo.build(plan(), bo.Wad(self.source()))[0], bo.build(plan(), bo.Wad(self.source()))[0])

    # ---- plans that must be refused
    def test_bad_plans_are_refused(self):
        def off(k, v): return lambda p: p["maps"][1].update({k: v})
        def room(name, **kw): return lambda p: next(r for r in p["joins"][0]["rooms"] if r["id"] == name).update(kw)
        cases = [
            (off("at", [960, 0]), "room edges lie on opened wall"), (off("at", [1026, 0]), "multiples of 64"), (off("turn", 45), "90"),
            (room("hall", floor=80), "cannot get from the exit"),                     # a step of 40
            (room("hall", ceiling=80), "cannot get from the exit"),                   # 40 high: no headroom
            (room("steps", steps=1), "needs more than 1 steps"),
            (room("landing", rect=[660, 64, 704, 192]), "overlap"),
            (room("landing", rect=[672, 64, 704, 256], wall="NOTHERE"), "NOTHERE"),
            (room("outer", rect=[512, 96, 528, 140]), "edge for edge"),
            (lambda p: p["joins"][0]["trips"][0].update({"to": [576, 150]}), "wall to wall"),
            (lambda p: p["joins"][0].update(faces=[{"room": "hall", "from": [0, 0], "to": [64, 0], "texture": "TWALL"}]), "on no edge"),
            (lambda p: p.update(seam_tag_base=32767), "32768"),
        ]
        for i, (change, words) in enumerate(cases):
            with self.subTest(i):
                p = json.loads(json.dumps(plan())); change(p); self.refused(p, self.source(), words)

    def test_maps_on_top_of_each_other_are_refused(self):
        p = plan(); p["maps"].append({"name": "E1M3", "at": [128, 64], "tag_base": 2000}); p["exits_kept"].append({"map": "E1M3", "line": 6})
        self.refused(p, self.source((0, 40, 0)), "E1M3 and E1M1 come within")

    def test_unlisted_exit_is_refused(self):
        self.refused(plan(), self.source((0, 0), extra_exit=51), "would still end the level")

    def test_missing_map_is_refused(self):
        self.refused(plan((0, 0, 0)), self.source((0, 0)), "E1M3")


if __name__ == "__main__":
    unittest.main()
