#!/usr/bin/env python3
"""Validation harness for UD02 'Second Bell': reachability (red-key
state BFS), economy audit, secrets, director anchors, telegraph data.
Reads the PWAD built by build_level.py; no IWAD assets needed."""
import json, math, struct, sys, os
from collections import deque

OUT = os.path.dirname(os.path.abspath(__file__))
d = open(os.path.join(OUT, 'ud02-second-bell.wad'), 'rb').read()
n, off = struct.unpack_from('<ii', d, 4)
lumps = {}
for i in range(n):
    o, s, name = struct.unpack_from('<ii8s', d, off + i * 16)
    lumps[name.split(b'\0')[0].decode()] = d[o:o + s]

def recs(name, size):
    b = lumps[name]
    return [b[i:i + size] for i in range(0, len(b), size)]

sectors = [struct.unpack_from('<hh', r, 0) + struct.unpack_from('<hhh', r, 20)
           for r in recs('SECTORS', 26)]  # floor,ceil,light,special,tag
side_recs = [dict(up=r[4:12].split(b'\0')[0].decode(),
                  lo=r[12:20].split(b'\0')[0].decode(),
                  mid=r[20:28].split(b'\0')[0].decode(),
                  sec=struct.unpack_from('<h', r, 28)[0])
             for r in recs('SIDEDEFS', 30)]
lines = [struct.unpack_from('<HHHHHHH', r, 0) for r in recs('LINEDEFS', 14)]
things = [struct.unpack_from('<hhhhh', r, 0) for r in recs('THINGS', 10)]
verts = [struct.unpack_from('<hh', r, 0) for r in recs('VERTEXES', 4)]

NAMES = ["entry", "causeway-1", "causeway-2", "bell-court", "north-link",
         "gallery", "south-link", "crypt", "red-door", "exit-hall",
         "secret-a", "secret-a-door", "secret-b", "secret-b-door",
         "crate-a", "crate-b", "crate-c", "crate-d"]
RECTS = [(0,0,512,384), (512,128,640,256), (640,128,768,256),
         (768,-128,1408,512), (960,512,1216,640), (832,640,1472,1024),
         (960,-384,1216,-128), (832,-768,1472,-384), (1408,128,1536,256),
         (1536,-64,2048,448), (128,416,384,640), (192,384,320,416),
         (960,-1056,1344,-800), (1088,-800,1216,-768), (896,0,1024,128),
         (1152,256,1280,384), (960,768,1088,896), (1792,64,1920,192)]
PLAY = [i for i, nm in enumerate(NAMES) if not nm.startswith('crate')]

def sector_of(x, y):
    cands = [i for i, (x1, y1, x2, y2) in enumerate(RECTS)
             if x1 <= x <= x2 and y1 <= y <= y2]
    return min(cands, key=lambda i: (RECTS[i][2]-RECTS[i][0]) *
               (RECTS[i][3]-RECTS[i][1])) if cands else None

adj = {i: [] for i in range(len(sectors))}
for v1, v2, flags, special, tag, s0, s1 in lines:
    if s1 == 0xFFFF:
        continue
    a, b = side_recs[s0]['sec'], side_recs[s1]['sec']
    adj[a].append((b, special)); adj[b].append((a, special))

start = [t for t in things if t[3] == 1][0]
start_sec = sector_of(start[0], start[1])
key_secs = {sector_of(t[0], t[1]) for t in things if t[3] == 13}  # red card
exit_lines = [l for l in lines if l[3] == 11]

def bfs(with_key):
    seen = {(start_sec, False)}; q = deque([(start_sec, False)])
    while q:
        sec, key = q.popleft()
        key = key or (with_key and sec in key_secs)
        for nb, special in adj[sec]:
            if special == 33 and not key:
                continue
            if NAMES[nb].startswith('crate'):
                continue
            if (nb, key) not in seen:
                seen.add((nb, key)); q.append((nb, key))
    return {s for s, _ in seen}

reached, reached_no_key = bfs(True), bfs(False)
checks = {}
checks['start_sector'] = NAMES[start_sec]
checks['exit_switch_lines'] = len(exit_lines)
checks['exit_hall_reachable'] = NAMES.index('exit-hall') in reached
checks['red_key_reachable'] = any(s in reached for s in key_secs)
checks['secrets_reachable'] = [NAMES[i] for i in
    (NAMES.index('secret-a'), NAMES.index('secret-b')) if i in reached]
checks['all_play_sectors_reachable'] = all(i in reached for i in PLAY)
checks['unreached'] = [NAMES[i] for i in PLAY if i not in reached]
checks['exit_blocked_without_red_key'] = NAMES.index('exit-hall') not in reached_no_key
checks['branches_open_without_key'] = all(
    NAMES.index(nm) in reached_no_key for nm in ('gallery', 'crypt', 'bell-court'))
checks['secret_sectors_special_9'] = [NAMES[i] for i, s in enumerate(sectors)
                                      if s[3] == 9]

# economy (placed + pistol start; berserk counted as +100 health cap)
HP = {3004: 20, 9: 30, 3001: 60, 3002: 150, 65: 70, 66: 300}
checks['monsters'] = sum(1 for t in things if t[3] in HP)
checks['monster_hp'] = sum(HP.get(t[3], 0) for t in things)
ammo = {'bullets': 50, 'shells': 0}
health, armor = 100, 0
AMMO = {2007: ('bullets', 10), 2048: ('bullets', 50), 2008: ('shells', 4),
        2049: ('shells', 20), 2001: ('shells', 8), 2002: ('bullets', 20)}
for t in things:
    if t[3] in AMMO:
        ammo[AMMO[t[3]][0]] += AMMO[t[3]][1]
    if t[3] == 2011: health += 10
    if t[3] == 2012: health += 25
    if t[3] == 2023: health += 100
    if t[3] == 2018: armor += 100
checks['ammo_placed_plus_start'] = ammo
checks['health_placed_plus_start'] = health
checks['armor_placed'] = armor
checks['damage_potential_est'] = ammo['bullets'] * 10 + ammo['shells'] * 70
checks['damage_vs_monster_hp_ratio'] = round(
    checks['damage_potential_est'] / checks['monster_hp'], 2)
checks['things_outside_sectors'] = [t for t in things
                                    if sector_of(t[0], t[1]) is None]
checks['things_inside_crates'] = [t for t in things
    if NAMES[sector_of(t[0], t[1])].startswith('crate')]
checks['weapons'] = sorted({t[3] for t in things if t[3] in (2001, 2002)})

# director anchors (authored data; director kept, UD01 pattern)
checks['director_anchors'] = [
    dict(id='bell-court', sector='bell-court', trigger='enter-court',
         cap_alive=7, cap_hitscan=3,
         budget=dict(lean=0, standard=50, heavy=110, arsenal=170)),
    dict(id='gallery', sector='gallery', trigger='chaingun-grab',
         cap_alive=6, cap_hitscan=2,
         budget=dict(lean=0, standard=50, heavy=100, arsenal=150)),
    dict(id='crypt-ambush', sector='crypt', trigger='red-key-grab',
         cap_alive=6, cap_hitscan=1,
         budget=dict(lean=0, standard=60, heavy=120, arsenal=180)),
    dict(id='exit-finale', sector='exit-hall', trigger='red-door-open',
         cap_alive=6, cap_hitscan=1,
         budget=dict(lean=0, standard=70, heavy=140, arsenal=200),
         elite_slot='named-elite-optional'),
]
checks['director_rules'] = ['never spawn in sightline/seam/key-exit tile',
    'exits never blocked', 'lean PPS budget 0 = authored placement only',
    'deterministic seed+bucket+mission recorded']

# telegraph / fairness data
def line_len(l):
    a, b = verts[l[0]], verts[l[1]]
    return round(math.hypot(b[0] - a[0], b[1] - a[1]))

checks['exit_switch_length'] = [line_len(l) for l in exit_lines]
checks['sealed_openings'] = [i for i, l in enumerate(lines) if l[6] != 0xFFFF
    and not l[2] & 1 and l[3] not in (1, 33)
    and (side_recs[l[5]]['mid'] != '-' or side_recs[l[6]]['mid'] != '-')]
checks['red_door_lines'] = sum(1 for l in lines if l[3] == 33)

def opening_tex(n1, n2):
    for l in lines:
        if l[6] == 0xFFFF:
            continue
        pair = {NAMES[side_recs[l[5]]['sec']], NAMES[side_recs[l[6]]['sec']]}
        if pair == {n1, n2}:
            return side_recs[l[5]]['up']
    return None

checks['court_north_trim'] = opening_tex('bell-court', 'north-link')
checks['court_south_trim'] = opening_tex('bell-court', 'south-link')
checks['secret_a_door_tex'] = opening_tex('entry', 'secret-a-door')
checks['secret_b_door_tex'] = opening_tex('crypt', 'secret-b-door')
checks['causeway_floors'] = [sectors[NAMES.index(nm)][0] for nm in
                             ('entry', 'causeway-1', 'causeway-2', 'bell-court')]
crypt_ms = [t for t in things if t[3] in HP
            and NAMES[sector_of(t[0], t[1])] == 'crypt']
checks['crypt_ambush_min_dist'] = min(
    round(math.hypot(t[0] - 1088, t[1] + 384)) for t in crypt_ms)
checks['crypt_hitscan_dist'] = [round(math.hypot(t[0] - 1088, t[1] + 384))
                                for t in crypt_ms if t[3] in (3004, 9, 65)]

ok = (checks['exit_hall_reachable'] and checks['red_key_reachable']
      and len(checks['secrets_reachable']) == 2
      and checks['all_play_sectors_reachable']
      and checks['exit_blocked_without_red_key']
      and checks['branches_open_without_key']
      and checks['secret_sectors_special_9'] == ['secret-a', 'secret-b']
      and not checks['things_outside_sectors']
      and not checks['things_inside_crates']
      and checks['damage_vs_monster_hp_ratio'] >= 1.5
      and checks['exit_switch_length'] == [128]
      and not checks['sealed_openings']
      and checks['red_door_lines'] == 2
      and checks['court_north_trim'] != checks['court_south_trim']
      and checks['secret_a_door_tex'] not in ('BROWN1', None)
      and checks['secret_b_door_tex'] not in ('GSTONE1', None)
      and checks['causeway_floors'] == [0, 16, 32, 32]
      and checks['crypt_ambush_min_dist'] >= 224
      and all(x >= 256 for x in checks['crypt_hitscan_dist']))
checks['VERDICT'] = 'PASS' if ok else 'FAIL'
json.dump(checks, open(os.path.join(OUT, 'validation.json'), 'w'),
          indent=1, default=str)
print(json.dumps(checks, indent=1, default=str))
sys.exit(0 if ok else 1)
