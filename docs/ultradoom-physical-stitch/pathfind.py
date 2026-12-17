#!/usr/bin/env python3
"""A* route over cluster-a.wad grid -> walk script E1M1 start -> E1M2 start.
Passable: sector exists, headroom>=56, floor step<=24, no impassable/locked
line crossing; manual doors (special 1/117) passable with use directive."""
import struct, heapq, json, math, os
data = open('/home/hatch/workspace/wad-vault-local/cluster-a/cluster-a.wad','rb').read()
n, off = struct.unpack_from('<ii', data, 4); lumps = {}
for i in range(n):
    o, s, name = struct.unpack_from('<ii8s', data, off + i*16)
    lumps[name.split(b'\0')[0].decode()] = data[o:o+s]
verts = [struct.unpack_from('<hh', lumps['VERTEXES'], i*4) for i in range(len(lumps['VERTEXES'])//4)]
secs = []
for i in range(len(lumps['SECTORS'])//26):
    fl, ce, ff, cf, li, sp, tag = struct.unpack_from('<hh8s8shhh', lumps['SECTORS'], i*26)
    secs.append((fl, ce, sp))
sides = [struct.unpack_from('<hh8s8s8sh', lumps['SIDEDEFS'], i*30)[5]
         for i in range(len(lumps['SIDEDEFS'])//30)]
edges = [[] for _ in secs]; lines = []
for i in range(len(lumps['LINEDEFS'])//14):
    l = struct.unpack_from('<HHHHHHH', lumps['LINEDEFS'], i*14); lines.append(l)
    edges[sides[l[5]]].append((verts[l[0]], verts[l[1]]))
    if l[6] != 65535: edges[sides[l[6]]].append((verts[l[1]], verts[l[0]]))
bbox = []
for es in edges:
    xs = [p[0] for e in es for p in e]; ys = [p[1] for e in es for p in e]
    bbox.append((min(xs), min(ys), max(xs), max(ys)) if xs else (0,0,0,0))
grid = {}
for i, (x1,y1,x2,y2) in enumerate(bbox):
    for cx in range(x1//512, x2//512+1):
        for cy in range(y1//512, y2//512+1):
            grid.setdefault((cx,cy), []).append(i)
def sector_at(px, py):
    # connective sectors are last 26; priority to them like builder
    best = None
    for i in grid.get((int(px)//512, int(py)//512), []):
        x1,y1,x2,y2 = bbox[i]
        if not (x1 <= px <= x2 and y1 <= py <= y2): continue
        inside = False
        for (ax,ay),(bx,by) in edges[i]:
            if (ay > py) != (by > py) and ax + (py-ay)*(bx-ax)/(by-ay) > px:
                inside = not inside
        if inside and (best is None or i >= len(secs)-26):
            best = i
    return best

CELL = 32
X0, Y0, X1, Y1 = 0, -384, 15520, 4288
W, H = (X1-X0)//CELL, (Y1-Y0)//CELL
sec_grid = [[None]*W for _ in range(H)]
for gy in range(H):
    for gx in range(W):
        sec_grid[gy][gx] = sector_at(X0+gx*CELL+16, Y0+gy*CELL+16)

# line index by cell for crossing checks
line_cells = {}
for i, l in enumerate(lines):
    a, b = verts[l[0]], verts[l[1]]
    for cx in range(min(a[0],b[0])//128, max(a[0],b[0])//128+1):
        for cy in range(min(a[1],b[1])//128, max(a[1],b[1])//128+1):
            line_cells.setdefault((cx,cy), []).append(i)
def seg_intersect(p, q, a, b):
    def cross(o, u, v): return (u[0]-o[0])*(v[1]-o[1]) - (u[1]-o[1])*(v[0]-o[0])
    d1, d2 = cross(a,b,p), cross(a,b,q)
    d3, d4 = cross(p,q,a), cross(p,q,b)
    return ((d1>0)!=(d2>0) or d1==0 or d2==0) and ((d3>0)!=(d4>0) or d3==0 or d4==0) \
        and min(p[0],q[0])<=max(a[0],b[0]) and min(a[0],b[0])<=max(p[0],q[0]) \
        and min(p[1],q[1])<=max(a[1],b[1]) and min(a[1],b[1])<=max(p[1],q[1])
LOCKED = {26,27,28,32,33,34}
def crossing(p, q):
    """None if free, 'door' if manual door, 'blocked' otherwise."""
    cand = set()
    for cx in range(min(p[0],q[0])//128, max(p[0],q[0])//128+1):
        for cy in range(min(p[1],q[1])//128, max(p[1],q[1])//128+1):
            cand.update(line_cells.get((cx,cy), []))
    door = False
    for i in cand:
        l = lines[i]; a, b = verts[l[0]], verts[l[1]]
        if a == b: continue
        # shrink segment slightly to avoid endpoint grazes
        if not seg_intersect(p, q, a, b): continue
        if l[6] == 65535 or (l[2] & 1):
            return 'blocked'
        if l[3] in LOCKED:
            return 'blocked'
        if l[3] in (1, 117):
            door = True
        elif l[3] in (38, 109):
            return 'blocked'  # W1 door face: engine bump-trigger gap, route around
        elif l[3] != 0:
            return 'special'
        # two-sided floor step checked by sector floors
    return 'door' if door else None

# solid things block cells (barrels, decorations, monsters)
PICKUP = set(range(2001, 2026)) | {5,6,13,38,39,40,83,2010,2011,2012,2013,2014,
    2015,2018,2019,2022,2023,2024,2025,2026,2045,2046,2047,2048,2049,14,1,2,3,4,11}
solids = []
for i in range(len(lumps['THINGS'])//10):
    tx, ty, ang, typ, fl = struct.unpack_from('<hhhhh', lumps['THINGS'], i*10)
    if typ not in PICKUP:
        solids.append((tx, ty))
def cell_pt(gx, gy): return (X0+gx*CELL+16, Y0+gy*CELL+16)
def solid_blocked(gx, gy):
    px, py = cell_pt(gx, gy)
    return any((px-tx)**2 + (py-ty)**2 < 48**2 for tx, ty in solids)
start = (1824, 1248); goal = (7808, 912)
sg = ((start[0]-X0)//CELL, (start[1]-Y0)//CELL)
gg = ((goal[0]-X0)//CELL, (goal[1]-Y0)//CELL)
open_h = [(0, sg)]; came = {sg: None}; cost = {sg: 0}; door_at = {}
while open_h:
    _, cur = heapq.heappop(open_h)
    if cur == gg: break
    cx, cy = cur; cs = sec_grid[cy][cx]
    if cs is None: continue
    for dx, dy in [(1,0),(-1,0),(0,1),(0,-1),(1,1),(1,-1),(-1,1),(-1,-1)]:
        nx, ny = cx+dx, cy+dy
        if not (0 <= nx < W and 0 <= ny < H): continue
        ns = sec_grid[ny][nx]
        if ns is None: continue
        if solid_blocked(nx, ny): continue
        low = secs[ns][1] - secs[ns][0] < 56  # closed door sector: passable via use
        if secs[ns][0] - secs[cs][0] > 24: continue
        cr = crossing(cell_pt(cx,cy), cell_pt(nx,ny))
        if cr == 'blocked': continue
        nc = cost[cur] + math.hypot(dx,dy) + (2 if cr == 'door' else 0) + (5 if low else 0) + (30 if cr == 'special' else 0)
        if (nx,ny) not in cost or nc < cost[(nx,ny)]:
            cost[(nx,ny)] = nc; came[(nx,ny)] = cur
            if cr == 'door': door_at[(nx,ny)] = True
            heapq.heappush(open_h, (nc + math.hypot(gg[0]-nx, gg[1]-ny), (nx,ny)))
if gg not in came:
    print(json.dumps(dict(error="no route", reached=len(came),
                          max_gx=max(p[0] for p in came), goal=list(gg),
                          start_sec=sec_grid[sg[1]][sg[0]],
                          goal_sec=sec_grid[gg[1]][gg[0]])))
    raise SystemExit(1)
path = []
cur = gg
while cur: path.append(cur); cur = came[cur]
path.reverse()
pts = [cell_pt(*p) for p in path]
# simplify: keep points where direction changes or door crossing or every 8 cells
keep = [pts[0]]
for i in range(1, len(pts)-1):
    d1 = (pts[i][0]-pts[i-1][0], pts[i][1]-pts[i-1][1])
    d2 = (pts[i+1][0]-pts[i][0], pts[i+1][1]-pts[i][1])
    if d1 != d2 or path[i] in door_at or i % 4 == 0:
        keep.append(pts[i])
keep.append(pts[-1])
script = ["skill 1", "frame start"]
for i, p in enumerate(keep[1:], 1):
    if i % 4 == 0:
        script.append("shoot 90")
    script.append(f"goto {p[0]} {p[1]}")
    # use after every goto near doors: harmless elsewhere
    script.append("use")
    script.append("wait 15")
script += ["frame e1m2-start", f"goto {goal[0]} {goal[1]}", "frame end"]
out = os.path.join(os.path.dirname(os.path.abspath(__file__)), "walk-cluster-a.txt")
open(out, "w").write("\n".join(script) + "\n")
print(json.dumps(dict(route_cells=len(path), waypoints=len(keep),
                      doors=sum(1 for p in path if p in door_at),
                      route_units=int(len(path)*CELL), script=out)))
