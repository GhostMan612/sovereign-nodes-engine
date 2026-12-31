#!/usr/bin/env python3
"""Validation harness v0 for UD01: reachability (key/door state BFS),
economy audit, secret check, director anchor caps. Reads the PWAD."""
import json, struct, sys, os
from collections import deque
OUT=os.path.dirname(os.path.abspath(__file__))
d=open(os.path.join(OUT,'ud01-cold-open.wad'),'rb').read()
n,off=struct.unpack_from('<ii',d,4); lumps={}
for i in range(n):
    o,s,name=struct.unpack_from('<ii8s',d,off+i*16)
    lumps[name.split(b'\0')[0].decode()]=d[o:o+s]
def recs(name,size):
    b=lumps[name]; return [b[i:i+size] for i in range(0,len(b),size)]
sectors=[struct.unpack_from('<hh',r,0)+struct.unpack_from('<hhh',r,20) for r in recs('SECTORS',26)]
sides=[struct.unpack_from('<h',r,28)[0] for r in recs('SIDEDEFS',30)]
lines=[struct.unpack_from('<HHHHHHH',r,0) for r in recs('LINEDEFS',14)]
things=[struct.unpack_from('<hhhhh',r,0) for r in recs('THINGS',10)]
verts=[struct.unpack_from('<hh',r,0) for r in recs('VERTEXES',4)]
# sector rects from builder meta order (names only; geometry from sidedef lines)
names=["start-dock","corridor","hub","north-link","key-chamber","south-link",
 "south-armory","blue-door","exit-hall","secret","secret-door","crate-a","crate-b","crate-c"]
adj={i:[] for i in range(len(sectors))}
for v1,v2,flags,special,tag,s0,s1 in lines:
    if s1==0xFFFF: continue
    a,b=sides[s0],sides[s1]
    adj[a].append((b,special)); adj[b].append((a,special))
# thing -> sector by builder layout rectangles
RECTS=[(0,0,512,384),(512,128,896,256),(896,-128,1536,640),(1024,640,1280,896),
 (896,896,1408,1280),(1024,-512,1280,-128),(768,-896,1536,-512),(1536,192,1664,320),
 (1664,0,2176,512),(128,416,384,640),(192,384,320,416),(1088,96,1216,224),(1280,384,1408,512),(1920,64,2048,192)]
def sector_of(x,y):
    # smallest containing rect wins (crates inside hub)
    cands=[i for i,(x1,y1,x2,y2) in enumerate(RECTS) if x1<=x<=x2 and y1<=y<=y2]
    return min(cands,key=lambda i:(RECTS[i][2]-RECTS[i][0])*(RECTS[i][3]-RECTS[i][1])) if cands else None
start=[t for t in things if t[3]==1][0]; start_sec=sector_of(start[0],start[1])
key_secs={sector_of(t[0],t[1]) for t in things if t[3]==5}
exit_lines=[l for l in lines if l[3]==11]
# BFS over (sector, has_blue_key); blue door special 32 needs key; door sectors passable
seen=set(); q=deque([(start_sec,False)]); seen.add((start_sec,False))
while q:
    sec,key=q.popleft()
    key=key or sec in key_secs
    for nb,special in adj[sec]:
        if special==32 and not key: continue
        if names[nb].startswith('crate'): continue
        st=(nb,key)
        if st not in seen: seen.add(st); q.append(st)
reached={s for s,_ in seen}
checks={}
checks['start_sector']=names[start_sec]
checks['exit_switch_lines']=len(exit_lines)
checks['exit_hall_reachable']=names.index('exit-hall') in reached
checks['key_reachable']=any(s in reached for s in key_secs)
checks['secret_reachable']=names.index('secret') in reached
checks['all_play_sectors_reachable']=all(i in reached for i in range(11))
checks['unreached']=[names[i] for i in range(11) if i not in reached]
# no-key state must NOT reach exit hall (key actually gates)
seen2=set(); q=deque([start_sec]); seen2.add(start_sec)
while q:
    sec=q.popleft()
    for nb,special in adj[sec]:
        if special==32: continue
        if nb not in seen2: seen2.add(nb); q.append(nb)
checks['exit_blocked_without_key']=names.index('exit-hall') not in seen2
# economy
HP={3004:20,9:30,3001:60,3002:150,69:500}
checks['monsters']=sum(1 for t in things if t[3] in HP)
checks['monster_hp']=sum(HP.get(t[3],0) for t in things)
ammo={'bullets':50,'shells':0}  # pistol start
health=100; armor=0
AMMO={2007:('bullets',10),2048:('bullets',50),2008:('shells',4),2049:('shells',20),
      2001:('shells',8)}
for t in things:
    if t[3] in AMMO: ammo[AMMO[t[3]][0]]+=AMMO[t[3]][1]
    if t[3]==2011: health+=10
    if t[3]==2012: health+=25
    if t[3]==2018: armor+=100
checks['ammo_placed_plus_start']=ammo
checks['health_placed_plus_start']=health
checks['armor_placed_excl_secret']=armor
# rough damage potential: bullet avg 10, shell avg 70 (7 pellets x ~10)
checks['damage_potential_est']=ammo['bullets']*10+ammo['shells']*70
checks['damage_vs_monster_hp_ratio']=round(checks['damage_potential_est']/checks['monster_hp'],2)
checks['things_outside_sectors']=[t for t in things if sector_of(t[0],t[1]) is None]
checks['things_inside_crates']=[t for t in things if names[sector_of(t[0],t[1])].startswith('crate')]
# director anchors (authored; director kept per Glenn 16 Dec)
anchors=[
 dict(id='hub-entry',sector='hub',trigger='enter-hub',cap_alive=6,cap_hitscan=2,
      budget=dict(lean=0,standard=40,heavy=90,arsenal=140)),
 dict(id='key-ambush',sector='key-chamber',trigger='key-grab',cap_alive=5,cap_hitscan=1,
      budget=dict(lean=0,standard=50,heavy=100,arsenal=150)),
 dict(id='armory',sector='south-armory',trigger='shotgun-grab',cap_alive=5,cap_hitscan=0,
      budget=dict(lean=0,standard=40,heavy=90,arsenal=130)),
 dict(id='exit-finale',sector='exit-hall',trigger='blue-door-open',cap_alive=6,cap_hitscan=1,
      budget=dict(lean=0,standard=60,heavy=120,arsenal=180),elite_slot='named-elite-optional'),
]
checks['director_anchors']=anchors
checks['director_rules']=['never spawn in sightline/seam/key-exit tile',
 'exits never blocked','lean PPS budget 0 = authored placement only',
 'deterministic seed+bucket+mission recorded']
# --- polish checks (Round4 lane09): doorway/secret/hub/ambush data ---
import math
side_recs=[dict(up=r[4:12].split(b'\0')[0].decode(),lo=r[12:20].split(b'\0')[0].decode(),
    mid=r[20:28].split(b'\0')[0].decode(),sec=struct.unpack_from('<h',r,28)[0]) for r in recs('SIDEDEFS',30)]
def line_len(l):
    a,b=verts[l[0]],verts[l[1]]; return round(math.hypot(b[0]-a[0],b[1]-a[1]))
checks['exit_switch_length']=[line_len(l) for l in exit_lines]
checks['sealed_openings']=[i for i,l in enumerate(lines) if l[6]!=0xFFFF
    and not l[2]&1 and l[3] not in (1,32)
    and (side_recs[l[5]]['mid']!='-' or side_recs[l[6]]['mid']!='-')]
def opening_tex(n1,n2):
    for l in lines:
        if l[6]==0xFFFF: continue
        pair={names[side_recs[l[5]]['sec']],names[side_recs[l[6]]['sec']]}
        if pair=={n1,n2}: return side_recs[l[5]]['up']
checks['hub_north_trim']=opening_tex('hub','north-link')
checks['hub_south_trim']=opening_tex('hub','south-link')
checks['secret_door_tex']=opening_tex('start-dock','secret-door')
key_ms=[t for t in things if t[3] in HP and names[sector_of(t[0],t[1])]=='key-chamber']
checks['key_ambush_min_dist']=min(round(math.hypot(t[0]-1152,t[1]-896)) for t in key_ms)
checks['key_ambush_hitscan_dist']=[round(math.hypot(t[0]-1152,t[1]-896)) for t in key_ms if t[3] in (3004,9)]
ok=(checks['exit_hall_reachable'] and checks['key_reachable'] and checks['secret_reachable']
    and checks['all_play_sectors_reachable'] and checks['exit_blocked_without_key']
    and not checks['things_outside_sectors'] and not checks['things_inside_crates']
    and checks['damage_vs_monster_hp_ratio']>=1.5
    and checks['exit_switch_length']==[128] and not checks['sealed_openings']
    and checks['hub_north_trim']!=checks['hub_south_trim']
    and checks['secret_door_tex'] not in ('STARTAN3','STARTAN2')
    and checks['key_ambush_min_dist']>=224
    and all(d>=256 for d in checks['key_ambush_hitscan_dist']))
checks['VERDICT']='PASS' if ok else 'FAIL'
json.dump(checks,open(os.path.join(OUT,'validation.json'),'w'),indent=1,default=str)
print(json.dumps(checks,indent=1,default=str))
sys.exit(0 if ok else 1)
