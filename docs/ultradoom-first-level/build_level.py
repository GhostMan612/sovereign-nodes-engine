#!/usr/bin/env python3
"""UltraDooM first original level prototype: UD01 'Cold Open' (MAP01 PWAD).
Original geometry authored here as rectangles; no official map data.
Textures/flats referenced by name only (Freedoom IWAD supplies them at
test time; any Doom II-compatible IWAD works). Builds linedefs from
sector edges, a BSP (axis partitions, seg splitting), BLOCKMAP, REJECT.
"""
import json, math, struct, hashlib, os
from fractions import Fraction

OUT = os.path.dirname(os.path.abspath(__file__))

# sector: name,x1,y1,x2,y2,floor,ceil,light,floorflat,ceilflat,special,tag,walltex
SECTORS = [
 ("start-dock",   0,0,    512,384,  0,128,192,"FLAT5_5","CEIL3_5",0,0,"STARTAN3"),
 ("corridor",     512,128,896,256,  0,112,160,"FLAT5_5","CEIL3_5",0,0,"STARTAN2"),
 ("hub",          896,-128,1536,640,0,192,208,"FLAT5_5","F_SKY1",0,0,"STARTAN3"),
 ("north-link",   1024,640,1280,896,0,112,176,"FLAT1_1","CEIL3_5",0,0,"STONE2"),
 ("key-chamber",  896,896,1408,1280,16,160,176,"FLAT1_1","CEIL3_5",0,0,"STONE2"),
 ("south-link",   1024,-512,1280,-128,0,112,128,"FLAT5_5","CEIL3_5",0,0,"STARTAN2"),
 ("south-armory", 768,-896,1536,-512,0,160,192,"FLAT1_1","CEIL3_5",0,0,"STONE2"),
 ("blue-door",    1536,192,1664,320,0,0,160,"FLAT5_5","CEIL3_5",0,0,"DOORBLU"),
 ("exit-hall",    1664,0,2176,512,16,192,208,"FLAT1_1","F_SKY1",0,0,"STONE3"),
 ("secret",       128,416,384,640,0,128,128,"FLAT1_1","CEIL3_5",9,0,"STARTAN2"),
 ("secret-door",  192,384,320,416,0,0,128,"FLAT5_5","CEIL3_5",0,0,"STARTAN2"),
 ("crate-a",      1088,96,1216,224,64,64,208,"FLAT5_5","FLAT1_1",0,0,"CRATE1"),
 ("crate-b",      1280,384,1408,512,64,64,208,"FLAT5_5","FLAT1_1",0,0,"CRATE1"),
 ("crate-c",      1920,64,2048,192,64,64,208,"FLAT5_5","FLAT1_1",0,0,"CRATE1"),
]
S = {s[0]: i for i, s in enumerate(SECTORS)}

# things: x,y,angle,type,flags(7=all skills, +8 ambush)
THINGS = [
 (128,192,0,1,7),                      # player start, facing east
 # start dock
 (384,96,180,3004,7),(384,288,180,3004,7),(256,192,0,2007,7),
 # corridor
 (704,192,180,9,7),(640,160,0,2008,7),
 # hub
 (1408,64,180,3001,7),(1408,544,180,3001,7),(1152,544,270,3004,7),
 (1152,32,90,3004,7),(960,256,0,2011,7),(1472,256,0,2008,7),
 # north link + key chamber (blue key, ambush)
 (1152,768,270,3001,7),
 (1152,1152,0,5,7),                   # blue keycard
 (960,1056,0,3001,15),(1344,1056,180,3001,15),(1280,1152,180,9,15),
 (960,1216,0,2012,7),(1344,1216,0,2048,7),
 # south link + armory (shotgun, demons)
 (1152,-320,90,3001,7),
 (1152,-704,0,2001,7),                # shotgun
 (896,-640,0,3002,7),(1408,-640,180,3002,7),(1152,-832,90,3001,7),
 (832,-832,0,2049,7),(1472,-832,0,2012,7),(1152,-576,0,2018,7),
 # exit hall finale
 (2048,256,180,69,7),                 # hell knight
 (1856,96,180,3001,7),(1856,416,180,3001,7),
 (1728,256,0,2012,7),(1728,128,0,2049,7),(1728,384,0,2007,7),
 # secret
 (256,544,0,2019,7),(192,480,0,2049,7),(320,480,0,2014,7),
]
MONSTER_HP = {3004:20,9:30,3001:60,3002:150,69:500}

# ---- geometry: sector rectangle edges, subdivided at overlaps ----
def rect(s): return s[1],s[2],s[3],s[4]
edges = []  # (p1,p2,sector) directed so sector is on right of travel
for i,s in enumerate(SECTORS):
    x1,y1,x2,y2 = rect(s)
    # clockwise when viewed with y north: interior on right
    edges += [((x1,y2),(x2,y2),i),((x2,y2),(x2,y1),i),((x2,y1),(x1,y1),i),((x1,y1),(x1,y2),i)]

# collect split points per edge from other sector corners lying on it
def on_segment(p,a,b):
    return (min(a[0],b[0])<=p[0]<=max(a[0],b[0]) and min(a[1],b[1])<=p[1]<=max(a[1],b[1])
            and (b[0]-a[0])*(p[1]-a[1])==(b[1]-a[1])*(p[0]-a[0]))
# extra split points: exit-switch panel boundaries on exit-hall east wall
EXTRA_SPLITS = {(2176,192),(2176,320)}
corners = set(EXTRA_SPLITS)
for s in SECTORS:
    x1,y1,x2,y2=rect(s); corners |= {(x1,y1),(x1,y2),(x2,y1),(x2,y2)}
segments = []  # (a,b,sector)
for a,b,sec in edges:
    pts = [a]+[p for p in corners if p not in (a,b) and on_segment(p,a,b)]+[b]
    pts.sort(key=lambda p:(abs(p[0]-a[0])+abs(p[1]-a[1]),p[0],p[1]))
    for p,q in zip(pts,pts[1:]):
        if p!=q: segments.append((p,q,sec))

# pair opposite segments -> linedefs
verts=[]; vindex={}
def vid(p):
    if p not in vindex: vindex[p]=len(verts); verts.append(p)
    return vindex[p]
lines=[]; sides=[]  # line dict; side dict
used=[False]*len(segments)
# specials keyed by (sectorA,sectorB) adjacency or wall sector+edge midpoint
def line_special(a,b,sec0,sec1):
    mx,my=(a[0]+b[0])//2,(a[1]+b[1])//2
    pair={SECTORS[sec0][0], SECTORS[sec1][0]} if sec1 is not None else set()
    if pair=={"hub","blue-door"} or pair=={"blue-door","exit-hall"}:
        return 32,0,4  # D1 blue door, two-sided (opening blocks, not flag)
    if pair=={"start-dock","secret-door"}:
        return 1,0,4|32  # manual door, secret flag
    if pair=={"secret-door","secret"}:
        return 1,0,4
    if pair in ({"corridor","hub"},{"hub","north-link"},{"hub","south-link"},
                {"north-link","key-chamber"},{"south-link","south-armory"}):
        return 0,0,4|64  # two-sided + sound-block: zones wake locally
    if sec1 is None and SECTORS[sec0][0]=="exit-hall" and a[0]==b[0]==2176 and {a[1],b[1]}=={192,320}:
        return 11,0,1  # exit switch on east wall segment
    return 0,0,(4 if sec1 is not None else 1)

for i,(a,b,sec) in enumerate(segments):
    if used[i]: continue
    opp=None
    for j,(c,d,sec2) in enumerate(segments):
        if j!=i and not used[j] and c==b and d==a:
            opp=j; break
    used[i]=True
    if opp is not None:
        used[opp]=True; sec1=segments[opp][2]
        special,tag,flags=line_special(a,b,sec,sec1)
        # door texture on door-sector-facing sides handled by walltex choice
        # Two-sided sidedef texture rules (UD01 doorway bug, 16 Dec):
        # ordinary opening: upper/lower carry the wall tex for the
        # ceiling/floor strips, middle MUST be "-" or the renderer
        # correctly draws it as a masked wall sealing the doorway.
        # Door lines: face is the upper texture, middle "-".
        if special in (1,32):
            door_tex="DOORBLU" if special==32 else "STONE2"  # secret panel telegraph vs STARTAN3 dock
            s0=len(sides); sides.append((sec,door_tex,"-","-"))
            s1=len(sides); sides.append((sec1,door_tex,"-","-"))
        else:
            # Opening trim (polish): frame strip in destination material so
            # hub north (stone/key) vs south (tan/armory) read differently
            # from the hub; start->corridor framed tan against STARTAN3.
            trim={frozenset(("hub","north-link")):"STONE2",
                  frozenset(("hub","south-link")):"STARTAN2",
                  frozenset(("start-dock","corridor")):"STARTAN2"}.get(
                      frozenset((SECTORS[sec][0],SECTORS[sec1][0])))
            s0=len(sides); sides.append((sec,trim or SECTORS[sec][12],trim or SECTORS[sec][12],"-"))
            s1=len(sides); sides.append((sec1,trim or SECTORS[sec1][12],trim or SECTORS[sec1][12],"-"))
        lines.append(dict(v1=vid(a),v2=vid(b),flags=flags,special=special,tag=tag,side0=s0,side1=s1))
    elif SECTORS[sec][0].startswith('crate'):
        # island block inside hub: two-sided, hub is back sector
        # Crate block: hub side lower=CRATE1 (0..64 riser), upper/middle
        # "-" so air above the crate stays open; crate sector ceiling
        # is hub ceiling (192), floor 64 is the crate top.
        cx=(SECTORS[sec][1]+SECTORS[sec][3])//2; cy=(SECTORS[sec][2]+SECTORS[sec][4])//2
        back=next(i for i,t in enumerate(SECTORS) if not t[0].startswith('crate')
                  and t[1]<=cx<=t[3] and t[2]<=cy<=t[4])
        s0=len(sides); sides.append((sec,'-','CRATE1','-'))
        s1=len(sides); sides.append((back,'-','CRATE1','-'))
        lines.append(dict(v1=vid(a),v2=vid(b),flags=4,special=0,tag=0,side0=s0,side1=s1))
    else:
        special,tag,flags=line_special(a,b,sec,None)
        tex="EXITSIGN" if special==11 else SECTORS[sec][12]
        s0=len(sides); sides.append((sec,tex,tex,tex))
        lines.append(dict(v1=vid(a),v2=vid(b),flags=flags,special=special,tag=tag,side0=s0,side1=-1))

# ---- BSP: axis partitions splitting segs; leaf = one front sector ----
# seg: (ax,ay,bx,by,line,side) with Fractions for split points
init=[]
for li,l in enumerate(lines):
    a=verts[l['v1']]; b=verts[l['v2']]
    init.append((Fraction(a[0]),Fraction(a[1]),Fraction(b[0]),Fraction(b[1]),li,0))
    if l['side1']>=0:
        init.append((Fraction(b[0]),Fraction(b[1]),Fraction(a[0]),Fraction(a[1]),li,1))
def front_sector(seg):
    l=lines[seg[4]]; sd=sides[l['side0'] if seg[5]==0 else l['side1']]; return sd[0]
segs_out=[]; subsectors=[]; nodes=[]
def bbox(seglist):
    xs=[s[0] for s in seglist]+[s[2] for s in seglist]
    ys=[s[1] for s in seglist]+[s[3] for s in seglist]
    return (int(max(ys)),int(min(ys)),int(min(xs)),int(max(xs)))  # top,bottom,left,right
def build(seglist, depth=0):
    secs={front_sector(s) for s in seglist}
    if len(secs)==1 or depth>40:
        first=len(segs_out); segs_out.extend(seglist)
        subsectors.append((len(seglist),first))
        return 0x8000|(len(subsectors)-1), bbox(seglist)
    # candidate partitions: x=c / y=c from seg endpoints, score splits+balance
    cand=set()
    for s in seglist:
        cand.add(('x',s[0])); cand.add(('x',s[2])); cand.add(('y',s[1])); cand.add(('y',s[3]))
    best=None
    for axis,c in sorted(cand):  # deterministic BSP
        lo=hi=splits=0
        for s in seglist:
            u,v=(s[0],s[2]) if axis=='x' else (s[1],s[3])
            if u<c and v<c: lo+=1
            elif u>c and v>c: hi+=1
            elif u==c and v==c:
                # on partition: side by front sector position (right of travel)
                # travel dir determines which side front sector lies
                if axis=='x': east = s[3]<s[1]  # heading south -> right=west... check below
                lo+=0  # counted via direction rule in split step; approximate balance
                hi+=1
            else: splits+=1
        if lo==0 or hi==0: continue
        score=splits*4+abs(lo-hi)
        if best is None or score<best[0]: best=(score,axis,c)
    if best is None:
        first=len(segs_out); segs_out.extend(seglist)
        subsectors.append((len(seglist),first))
        return 0x8000|(len(subsectors)-1), bbox(seglist)
    _,axis,c=best
    right=[]; left=[]  # vertical: right=east; horizontal: right=south,left=north
    for s in seglist:
        ax,ay,bx,by,li,side=s
        u,v=(ax,bx) if axis=='x' else (ay,by)
        def put(seg,mid):
            # mid = midpoint coordinate on partition axis
            if axis=='x': (right if mid>c else left).append(seg)
            else: (left if mid>c else right).append(seg)
        if u==c and v==c:
            # seg lies on partition; front sector is right of travel dir
            if axis=='x':
                # heading south (by<ay): right hand = west -> left child
                (left if by<ay else right).append(s)
            else:
                # heading east (bx>ax): right hand = south -> right child
                (right if bx>ax else left).append(s)
        elif (u<c and v<c) or (u>c and v>c) or u==c or v==c:
            put(s,(u+v)/2 if (u==c or v==c) else u)
        else:
            t=(c-u)/(v-u)
            mx=ax+(bx-ax)*t; my=ay+(by-ay)*t
            put((ax,ay,mx,my,li,side),u); put((mx,my,bx,by,li,side),v)
    if not right or not left:
        first=len(segs_out); segs_out.extend(seglist)
        subsectors.append((len(seglist),first))
        return 0x8000|(len(subsectors)-1), bbox(seglist)
    rchild,rbox=build(right,depth+1); lchild,lbox=build(left,depth+1)
    if axis=='x': node=(int(c),-1024,0,2048,rbox,lbox,rchild,lchild)
    else: node=(-1024,int(c),2048,0,rbox,lbox,rchild,lchild)
    nodes.append(node)
    return len(nodes)-1, bbox(seglist)
root,_=build(init)
assert root==len(nodes)-1, f"root {root} nodes {len(nodes)}"

# seg vertices: add split points to vertex list
def seg_rec(s):
    ax,ay,bx,by,li,side=s
    a=(int(ax),int(ay)); b=(int(bx),int(by))
    ang=int(round(math.atan2(float(by-ay),float(bx-ax))/(2*math.pi)*65536))%65536
    if ang>=32768: ang-=65536
    l=lines[li]; la=verts[l['v1']]
    off=int(round(math.hypot(float(ax-la[0]),float(ay-la[1])))) if side==0 else \
        int(round(math.hypot(float(ax-verts[l['v2']][0]),float(ay-verts[l['v2']][1]))))
    return (vid(a),vid(b),ang,li,side,off)
seg_recs=[seg_rec(s) for s in segs_out]

# BLOCKMAP
minx=min(v[0] for v in verts); miny=min(v[1] for v in verts)
maxx=max(v[0] for v in verts); maxy=max(v[1] for v in verts)
ox=(minx//128)*128; oy=(miny//128)*128
cols=(maxx-ox)//128+1; rows=(maxy-oy)//128+1
cells=[[] for _ in range(cols*rows)]
for li,l in enumerate(lines):
    a=verts[l['v1']]; b=verts[l['v2']]
    steps=max(1,int(max(abs(b[0]-a[0]),abs(b[1]-a[1]))//16)+1)
    seen=set()
    for k in range(steps+1):
        x=a[0]+(b[0]-a[0])*k/steps; y=a[1]+(b[1]-a[1])*k/steps
        cx=min(cols-1,max(0,int((x-ox)//128))); cy=min(rows-1,max(0,int((y-oy)//128)))
        if (cx,cy) not in seen: seen.add((cx,cy)); cells[cy*cols+cx].append(li)
# REJECT all zero (everything visible to everything)
reject=bytes((len(SECTORS)*len(SECTORS)+7)//8)

def name8(n): return n.encode()[:8].ljust(8,b'\0')
def lump_things(): return b''.join(struct.pack('<hhhhh',*t) for t in THINGS)
def lump_lines(): return b''.join(struct.pack('<HHHHHHH',l['v1'],l['v2'],l['flags'],
    l['special'],l['tag'],l['side0'],0xFFFF if l['side1']<0 else l['side1']) for l in lines)
def lump_sides(): return b''.join(struct.pack('<hh',0,0)+name8(up)+name8(lo)+name8(mid)
    +struct.pack('<h',sec) for sec,up,lo,mid in sides)
def lump_verts(): return b''.join(struct.pack('<hh',*v) for v in verts)
def lump_segs(): return b''.join(struct.pack('<HHhHHh',*s) for s in seg_recs)
def lump_subs(): return b''.join(struct.pack('<HH',c,f) for c,f in subsectors)
def lump_nodes():
    out=b''
    for x,y,dx,dy,rb,lb,rc,lc in nodes:
        out+=struct.pack('<hhhh',x,y,dx,dy)+struct.pack('<hhhh',*rb)+struct.pack('<hhhh',*lb)
        out+=struct.pack('<HH',rc,lc)
    return out
def lump_sectors():
    out=b''
    for s in SECTORS:
        out+=struct.pack('<hh',s[5],s[6])+name8(s[8])+name8(s[9])+struct.pack('<hhh',s[7],s[10],s[11])
    return out
def lump_blockmap():
    lists=[]; offsets=[]; base=4+cols*rows  # words from lump start
    pos=base
    for cell in cells:
        offsets.append(pos); lst=[0]+cell+[0xFFFF]; lists.append(lst); pos+=len(lst)
    out=struct.pack('<hhhh',ox,oy,cols,rows)
    out+=b''.join(struct.pack('<H',o) for o in offsets)
    for lst in lists: out+=b''.join(struct.pack('<H',v) for v in lst)
    return out

lumps=[("MAP01",b''),("THINGS",lump_things()),("LINEDEFS",lump_lines()),
 ("SIDEDEFS",lump_sides()),("VERTEXES",lump_verts()),("SEGS",lump_segs()),
 ("SSECTORS",lump_subs()),("NODES",lump_nodes()),("SECTORS",lump_sectors()),
 ("REJECT",reject),("BLOCKMAP",lump_blockmap())]
data=bytearray(b'PWAD'+struct.pack('<ii',len(lumps),0))
directory=[]
for name,blob in lumps:
    directory.append((len(data),len(blob),name)); data+=blob
diroff=len(data)
for off,size,name in directory:
    data+=struct.pack('<ii',off,size)+name8(name)
struct.pack_into('<i',data,8,diroff)
path=os.path.join(OUT,'ud01-cold-open.wad')
open(path,'wb').write(data)

meta=dict(level="UD01 Cold Open",map="MAP01",sectors=len(SECTORS),linedefs=len(lines),
 sidedefs=len(sides),vertexes=len(verts),segs=len(seg_recs),subsectors=len(subsectors),
 nodes=len(nodes),things=len(THINGS),
 monster_hp=sum(MONSTER_HP.get(t[3],0) for t in THINGS),
 monsters=sum(1 for t in THINGS if t[3] in MONSTER_HP),
 secrets=sum(1 for s in SECTORS if s[10]==9),
 wad_bytes=len(data),sha256=hashlib.sha256(data).hexdigest())
json.dump(meta,open(os.path.join(OUT,'level-meta.json'),'w'),indent=1)
print(json.dumps(meta,indent=1))
