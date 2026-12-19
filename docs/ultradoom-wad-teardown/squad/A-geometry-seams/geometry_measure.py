#!/usr/bin/env python3
"""UltraDooM Team A geometry/seams measurement — aggregate statistics ONLY.

Route B clean-room. Reads a vanilla-format WAD map set and emits per-map
extents (width/depth, never absolute coordinates), height ranges, count
statistics, exit/start sector height aggregates, tag/index/BSP budgets,
pairwise seam measurements, and Op1 packing budgets. It never emits
coordinates, vertex lists, sector ids, texture/flat names, or lump payloads.

Usage:
  python3 geometry_measure.py ~/workspace/wad-vault-local/DOOM.WAD \
      --out-dir ~/workspace/ultradoom-wad-teardown/squad/A-geometry-seams
"""
import argparse, csv, hashlib, json, math, os, re, struct, sys
from collections import Counter, OrderedDict

MAP_RE = re.compile(r"^E(\d)M(\d)$")
MAP_LUMPS = {"THINGS","LINEDEFS","SIDEDEFS","VERTEXES","SEGS","SSECTORS",
             "NODES","SECTORS","REJECT","BLOCKMAP"}
EXIT_NORMAL = {11, 52}
EXIT_SECRET = {51, 124}
# campaign order: secret map slotted at discovery (E*M3 -> E*M9 -> E*M4,
# except E2/E3/E4 secret exits are on M5/M6/M2 respectively in Ultimate Doom;
# atlas order B001..B035 is authoritative and encoded in ORDER below).
ORDER = []
for ep, secret_after in ((1,3),(2,5),(3,6),(4,2)):
    for m in range(1,9):
        ORDER.append(f"E{ep}M{m}")
        if m == secret_after:
            ORDER.append(f"E{ep}M9")
OP1 = ["E1M1","E1M2","E1M3","E1M9","E1M4","E1M5"]

def pct(vals, q):
    if not vals: return ""
    s = sorted(vals); i = (len(s)-1)*q
    lo, hi = math.floor(i), math.ceil(i)
    return round(s[lo] + (s[hi]-s[lo])*(i-lo), 1)

def stats(vals):
    vals = list(vals)
    if not vals: return dict(n=0,min="",p25="",median="",p75="",max="",mean="")
    return dict(n=len(vals), min=min(vals), p25=pct(vals,.25),
                median=pct(vals,.5), p75=pct(vals,.75), max=max(vals),
                mean=round(sum(vals)/len(vals),1))

def read_wad(path):
    data = open(path,"rb").read()
    if data[:4] not in (b"IWAD",b"PWAD"): raise ValueError("not a WAD")
    num, diroff = struct.unpack_from("<ii", data, 4)
    lumps = []
    for i in range(num):
        off, size = struct.unpack_from("<ii", data, diroff+i*16)
        name = data[diroff+i*16+8:diroff+i*16+16].split(b"\x00")[0].decode("ascii","replace").upper()
        lumps.append((name,off,size))
    maps, cur = OrderedDict(), None
    for name,off,size in lumps:
        if MAP_RE.match(name):
            cur = name; maps[cur] = {}
        elif cur and name in MAP_LUMPS:
            maps[cur].setdefault(name,(off,size))
        else:
            cur = None
    return data, maps

def lump(data, entry): return data[entry[0]:entry[0]+entry[1]]

def parse_map(data, ml):
    m = {}
    raw = lump(data, ml["VERTEXES"])
    m["verts"] = [struct.unpack_from("<hh", raw, i) for i in range(0,len(raw)-3,4)]
    raw = lump(data, ml["SECTORS"]); secs=[]
    for i in range(0,len(raw)-25,26):
        floor,ceil = struct.unpack_from("<hh", raw, i)
        ceilflat = raw[i+12:i+20].split(b"\x00")[0].decode("ascii","replace")
        light,special,tag = struct.unpack_from("<h hh".replace(" ",""), raw, i+20)
        secs.append(dict(floor=floor,ceil=ceil,sky=(ceilflat=="F_SKY1"),
                         light=light,special=special,tag=tag))
    m["sectors"]=secs
    raw = lump(data, ml["SIDEDEFS"]); sides=[]
    for i in range(0,len(raw)-29,30):
        sector = struct.unpack_from("<h", raw, i+28)[0]
        sides.append(sector)
    m["sidedef_sector"]=sides
    raw = lump(data, ml["LINEDEFS"]); lines=[]
    for i in range(0,len(raw)-13,14):
        v1,v2,flags,special,tag,front,back = struct.unpack_from("<hh h h h h h".replace(" ",""), raw, i)
        lines.append(dict(v1=v1,v2=v2,flags=flags,special=special,tag=tag,
                          front=front,back=back))
    m["lines"]=lines
    raw = lump(data, ml["THINGS"]); things=[]
    for i in range(0,len(raw)-9,10):
        x,y,ang,typ,flags = struct.unpack_from("<hhh hH".replace(" ",""), raw, i)
        things.append(dict(x=x,y=y,type=typ,flags=flags))
    m["things"]=things
    for name,rec in (("SEGS",12),("SSECTORS",4),("NODES",28)):
        m[name.lower()+"_n"] = ml[name][1]//rec if name in ml else 0
    # BSP structures for point location (start sector), never emitted
    m["segs"]=[]; m["ssectors"]=[]; m["nodes"]=[]
    if "SEGS" in ml:
        raw=lump(data,ml["SEGS"])
        for i in range(0,len(raw)-11,12):
            v1,v2,ang,ld,direction,off = struct.unpack_from("<hhhhhh",raw,i)
            m["segs"].append((ld,direction))
    if "SSECTORS" in ml:
        raw=lump(data,ml["SSECTORS"])
        for i in range(0,len(raw)-3,4):
            m["ssectors"].append(struct.unpack_from("<hh",raw,i))
    if "NODES" in ml:
        raw=lump(data,ml["NODES"])
        for i in range(0,len(raw)-27,28):
            x,y,dx,dy = struct.unpack_from("<hhhh",raw,i)
            rchild,lchild = struct.unpack_from("<HH",raw,i+24)
            m["nodes"].append((x,y,dx,dy,rchild,lchild))
    m["reject_bytes"] = ml.get("REJECT",(0,0))[1]
    m["blockmap_bytes"] = ml.get("BLOCKMAP",(0,0))[1]
    if "BLOCKMAP" in ml and ml["BLOCKMAP"][1]>=8:
        raw=lump(data,ml["BLOCKMAP"])
        _ox,_oy,cols,rows = struct.unpack_from("<hhhh",raw,0)
        m["blockmap_cols"],m["blockmap_rows"]=cols,rows
    else:
        m["blockmap_cols"]=m["blockmap_rows"]=0
    return m

def sector_of_point(m,x,y):
    """BSP point location -> sector index or None. Index never emitted."""
    if not m["nodes"] or not m["ssectors"]: return None
    node = len(m["nodes"])-1
    for _ in range(64):
        nx,ny,dx,dy,rchild,lchild = m["nodes"][node]
        side = (x-nx)*dy - (y-ny)*dx  # cross(partition, point-origin)
        child = rchild if side<=0 else lchild
        if child & 0x8000:
            ss = child & 0x7fff
            if ss>=len(m["ssectors"]): return None
            count,first = m["ssectors"][ss]
            for si in range(first,first+count):
                if si>=len(m["segs"]): continue
                ld,direction = m["segs"][si]
                if ld<0 or ld>=len(m["lines"]): continue
                line=m["lines"][ld]
                sd = line["front"] if direction==0 else line["back"]
                if 0<=sd<len(m["sidedef_sector"]):
                    return m["sidedef_sector"][sd]
            return None
        node = child
        if node>=len(m["nodes"]): return None
    return None

def line_sector(m,line):
    sd=line["front"]
    if 0<=sd<len(m["sidedef_sector"]): return m["sidedef_sector"][sd]
    return None

def measure(name,m):
    verts=m["verts"]; secs=m["sectors"]; lines=m["lines"]
    xs=[v[0] for v in verts]; ys=[v[1] for v in verts]
    width=max(xs)-min(xs); depth=max(ys)-min(ys)
    floors=[s["floor"] for s in secs]; ceils=[s["ceil"] for s in secs]
    clear=[s["ceil"]-s["floor"] for s in secs]
    lights=[s["light"] for s in secs]
    lengths=[]; axis=diag=other=0; one=two=0
    flag_counts=Counter(); specials=Counter(); line_tags=[]
    # sector area via sidedef-oriented shoelace contributions (aggregate)
    area=[0.0]*len(secs)
    for L in lines:
        x1,y1=verts[L["v1"]]; x2,y2=verts[L["v2"]]
        dx,dy=x2-x1,y2-y1; lengths.append(math.hypot(dx,dy))
        if dx==0 or dy==0: axis+=1
        elif abs(dx)==abs(dy): diag+=1
        else: other+=1
        if L["back"]<0: one+=1
        else: two+=1
        for bit in range(9):
            if L["flags"]>>bit & 1: flag_counts[bit]+=1
        if L["special"]: specials[L["special"]]+=1
        if L["tag"]: line_tags.append(L["tag"])
        cross=(x1*y2-x2*y1)/2.0
        fs=line_sector(m,L)
        if fs is not None and 0<=fs<len(secs): area[fs]+=cross
        if L["back"]>=0:
            bs=m["sidedef_sector"][L["back"]] if L["back"]<len(m["sidedef_sector"]) else None
            if bs is not None and 0<=bs<len(secs): area[bs]-=cross
    areas=[abs(a) for a in area]
    sec_tags=[s["tag"] for s in secs if s["tag"]]
    # exits
    def exit_stats(special_set):
        ls=[L for L in lines if L["special"] in special_set]
        fl=[];ce=[];ln=[];li=[]
        for L in ls:
            x1,y1=verts[L["v1"]];x2,y2=verts[L["v2"]]
            ln.append(round(math.hypot(x2-x1,y2-y1),1))
            si=line_sector(m,L)
            if si is not None and 0<=si<len(secs):
                fl.append(secs[si]["floor"]);ce.append(secs[si]["ceil"]);li.append(secs[si]["light"])
        return dict(lines=len(ls),floor=stats(fl),ceil=stats(ce),
                    length=stats(ln),light=stats(li))
    ex_n=exit_stats(EXIT_NORMAL); ex_s=exit_stats(EXIT_SECRET)
    # player 1 start
    starts=[t for t in m["things"] if t["type"]==1]
    st_floor=st_ceil=st_light=None; st_found=0
    if starts:
        si=sector_of_point(m,starts[0]["x"],starts[0]["y"])
        if si is not None and 0<=si<len(secs):
            st_found=1; st_floor=secs[si]["floor"]; st_ceil=secs[si]["ceil"]; st_light=secs[si]["light"]
    row=OrderedDict(
        map=name, episode=int(name[1]),
        width_u=width, depth_u=depth, diag_u=round(math.hypot(width,depth)),
        bbox_area_ku2=round(width*depth/1000),
        aspect=round(max(width,depth)/max(1,min(width,depth)),2),
        vertexes=len(verts), vertexes_distinct=len(set(verts)),
        vertex_dupes=len(verts)-len(set(verts)),
        linedefs=len(lines), sidedefs=len(m["sidedef_sector"]),
        sectors=len(secs), things=len(m["things"]),
        sidedefs_per_linedef=round(len(m["sidedef_sector"])/len(lines),3),
        one_sided_lines=one, two_sided_lines=two,
        two_sided_pct=round(100*two/len(lines),1),
        line_len_min=round(min(lengths),1), line_len_median=pct(lengths,.5),
        line_len_p90=pct(lengths,.9), line_len_max=round(max(lengths),1),
        line_len_mean=round(sum(lengths)/len(lengths),1),
        lines_axis_pct=round(100*axis/len(lines),1),
        lines_diag45_pct=round(100*diag/len(lines),1),
        lines_other_angle_pct=round(100*other/len(lines),1),
        lines_lt32=sum(1 for v in lengths if v<32),
        lines_lt16=sum(1 for v in lengths if v<16),
        floor_min=min(floors), floor_median=pct(floors,.5), floor_max=max(floors),
        floor_span=max(floors)-min(floors), floor_distinct=len(set(floors)),
        ceil_min=min(ceils), ceil_median=pct(ceils,.5), ceil_max=max(ceils),
        ceil_span=max(ceils)-min(ceils), ceil_distinct=len(set(ceils)),
        clearance_min=min(clear), clearance_median=pct(clear,.5),
        clearance_max=max(clear),
        sectors_clear_lt56=sum(1 for v in clear if v<56),
        sectors_sky=sum(1 for s in secs if s["sky"]),
        sectors_sky_pct=round(100*sum(1 for s in secs if s["sky"])/len(secs),1),
        light_min=min(lights), light_median=pct(lights,.5), light_max=max(lights),
        sectors_secret=sum(1 for s in secs if s["special"]==9),
        sectors_special_nonzero=sum(1 for s in secs if s["special"]),
        sector_area_total_ku2=round(sum(areas)/1000),
        sector_area_median_u2=pct(areas,.5),
        sector_area_max_ku2=round(max(areas)/1000,1),
        bbox_fill_pct=round(100*sum(areas)/max(1,width*depth),1),
        special_lines=sum(specials.values()), special_distinct=len(specials),
        tag_lines_nonzero=len(line_tags), tag_line_distinct=len(set(line_tags)),
        tag_sector_nonzero=len(sec_tags), tag_sector_distinct=len(set(sec_tags)),
        tag_max=max(line_tags+sec_tags) if (line_tags+sec_tags) else 0,
        tag_overlap_line_sector=len(set(line_tags)&set(sec_tags)),
        flag_impassable=flag_counts[0], flag_block_monsters=flag_counts[1],
        flag_two_sided=flag_counts[2], flag_secret=flag_counts[5],
        segs=m["segs_n"], ssectors=m["ssectors_n"], nodes=m["nodes_n"],
        segs_per_linedef=round(m["segs_n"]/len(lines),3),
        ssectors_per_sector=round(m["ssectors_n"]/len(secs),2),
        reject_bytes=m["reject_bytes"],
        reject_expected_bytes=math.ceil(len(secs)*len(secs)/8),
        blockmap_bytes=m["blockmap_bytes"],
        blockmap_cols=m["blockmap_cols"], blockmap_rows=m["blockmap_rows"],
        blockmap_cells=m["blockmap_cols"]*m["blockmap_rows"],
        exit_normal_lines=ex_n["lines"], exit_secret_lines=ex_s["lines"],
        exit_floor_median=ex_n["floor"]["median"], exit_floor_min=ex_n["floor"]["min"],
        exit_floor_max=ex_n["floor"]["max"], exit_ceil_median=ex_n["ceil"]["median"],
        exit_len_median=ex_n["length"]["median"], exit_len_min=ex_n["length"]["min"],
        exit_len_max=ex_n["length"]["max"], exit_light_median=ex_n["light"]["median"],
        secret_exit_floor_median=ex_s["floor"]["median"],
        secret_exit_len_median=ex_s["length"]["median"],
        start_found=st_found, start_floor=st_floor if st_floor is not None else "",
        start_ceil=st_ceil if st_ceil is not None else "",
        start_clearance=(st_ceil-st_floor) if st_floor is not None else "",
        start_light=st_light if st_light is not None else "",
        player_starts=len([t for t in m["things"] if t["type"] in (1,2,3,4)]),
    )
    aux=dict(tag_set=set(line_tags)|set(sec_tags),
             line_tag_set=set(line_tags), sector_tag_set=set(sec_tags),
             exit_floor=ex_n["floor"]["median"], exit_ceil=ex_n["ceil"]["median"],
             exit_light=ex_n["light"]["median"], start_floor=st_floor,
             start_ceil=st_ceil, start_light=st_light)
    return row, aux

def seam_rows(rows, aux):
    by={r["map"]:r for r in rows}
    out=[]
    for i in range(len(ORDER)-1):
        a,b=ORDER[i],ORDER[i+1]; ra,rb=by[a],by[b]; aa,ab=aux[a],aux[b]
        secret = a.endswith("M9") or b.endswith("M9")
        chapter = a[1]!=b[1]
        floor_delta = (ab["start_floor"]-aa["exit_floor"]) if (aa["exit_floor"]!="" and ab["start_floor"] is not None) else ""
        ceil_clear = (ab["start_ceil"]-ab["start_floor"]) if ab["start_floor"] is not None else ""
        light_delta = abs(ab["start_light"]-aa["exit_light"]) if (aa["exit_light"]!="" and ab["start_light"] is not None) else ""
        tag_overlap=len(aa["tag_set"]&ab["tag_set"])
        comb={k:ra[k]+rb[k] for k in ("linedefs","sidedefs","sectors","vertexes","segs","things")}
        # measured sub-scores (rubric documented in SEAM-ATLAS-VERIFIED-E1E4.md)
        geo=25
        if ra["exit_len_median"]!="" and ra["exit_len_median"]<64: geo-=4
        if comb["linedefs"]>2600: geo-=3
        elif comb["linedefs"]>2000: geo-=1
        vert=15
        if floor_delta=="": vert=8
        elif abs(floor_delta)==0: pass
        elif abs(floor_delta)<=24: vert-=2
        elif abs(floor_delta)<=64: vert-=5
        elif abs(floor_delta)<=128: vert-=8
        else: vert-=11
        if ceil_clear!="" and ceil_clear<72: vert-=3
        vis=20
        if light_delta!="":
            if light_delta>96: vis-=6
            elif light_delta>64: vis-=4
            elif light_delta>32: vis-=2
        sky_delta=abs(ra["sectors_sky_pct"]-rb["sectors_sky_pct"])
        if sky_delta>30: vis-=5
        elif sky_delta>15: vis-=3
        elif sky_delta>5: vis-=1
        if chapter: vis-=6
        mech=15
        if tag_overlap>40: mech-=6
        elif tag_overlap>25: mech-=4
        elif tag_overlap>10: mech-=2
        elif tag_overlap>0: mech-=1
        if ra["exit_normal_lines"]>1: mech-=2
        audio=7  # music changes every map in E1-E3; E4 reuses E1 set (verified earlier)
        if chapter: audio=5
        limits=15
        worst=max(comb["segs"]/65535, comb["sidedefs"]/65535, comb["linedefs"]/32767)
        if worst>0.25: limits-=8
        elif worst>0.10: limits-=4
        elif worst>0.05: limits-=1
        total=geo+vert+vis+mech+audio+limits
        hard=""
        if chapter: hard="y: chapter/world break"
        elif secret: hard="y: secret entrance/rejoin hidden/optional/returnable"
        # Feasibility (measured budgets) vs recommendation (design policy):
        # only E1 intra-episode joins are recommended physical, matching the
        # atlas candidate class; E2-E4 joins measure feasible but stay
        # virtual-by-design (theme/sky/music/director/streaming) pending
        # Glenn's call. Secret/chapter hard-fail regardless of score.
        feasibility="virtual" if hard else ("physical-feasible" if total>=70 else "virtual")
        if hard:
            verdict, reason = "virtual", hard
        elif a[1]=="1" and total>=70:
            verdict, reason = "physical", "E1 candidate class; measured feasible"
        elif total>=70:
            verdict, reason = "virtual", "measured feasible; virtual-by-design (theme/director/streaming), Glenn call to expand physical set"
        else:
            verdict, reason = "virtual", "below 70 threshold"
        seam="intermission" if chapter else ("drop-shaft" if b.endswith("M9") else
             ("elevator" if a.endswith("M9") else
              ("blast-door" if a[1]=="1" else "hell-gate" if a[1] in "34" else "blast-door")))
        out.append(OrderedDict(
            boundary_id=f"B{i+1:03d}", from_map=a, to_map=b,
            kind="chapter" if chapter else ("secret" if secret else "intra-episode"),
            exit_floor_median=aa["exit_floor"], start_floor=ab["start_floor"] if ab["start_floor"] is not None else "",
            floor_delta=floor_delta, start_clearance=ceil_clear,
            exit_len_median=ra["exit_len_median"], light_delta=light_delta,
            sky_pct_from=ra["sectors_sky_pct"], sky_pct_to=rb["sectors_sky_pct"],
            tag_overlap=tag_overlap,
            combined_linedefs=comb["linedefs"], combined_sidedefs=comb["sidedefs"],
            combined_sectors=comb["sectors"], combined_vertexes=comb["vertexes"],
            combined_segs=comb["segs"], combined_things=comb["things"],
            segs_pct_65535=round(100*comb["segs"]/65535,2),
            score_geometry=geo, score_vertical=vert, score_visual=vis,
            score_mechanics=mech, score_audio=audio, score_limits=limits,
            score_total=total, hard_fail=hard, feasibility=feasibility,
            verdict=verdict, verdict_reason=reason, seam_type=seam,
            evidence="measured-aggregate"))
    return out

def packing(rows, names, label):
    by={r["map"]:r for r in rows}; sel=[by[n] for n in names]
    tot={k:sum(r[k] for r in sel) for k in
         ("linedefs","sidedefs","sectors","vertexes","segs","ssectors","nodes","things","blockmap_bytes","reject_bytes")}
    # linear row packing: widths side by side + 256u seam corridor per join;
    # depth = max depth. 2D grid packing: near-square shelf estimate.
    corridor=256*(len(sel)-1)
    row_w=sum(r["width_u"] for r in sel)+corridor
    row_d=max(r["depth_u"] for r in sel)
    area=sum(r["width_u"]*r["depth_u"] for r in sel)
    side=math.ceil(math.sqrt(area*1.25))  # 25% packing waste allowance
    def budget(span_w,span_d):
        cells=math.ceil(span_w/128)*math.ceil(span_d/128)
        return dict(span_w=span_w, span_d=span_d,
                    fits_pm20000=(span_w<=40000 and span_d<=40000),
                    fits_int16=(span_w<=65535 and span_d<=65535),
                    blockmap_cells_est=cells,
                    blockmap_bytes_est=8+2*cells)  # header+offsets floor, lists extra
    return OrderedDict(label=label, maps=len(sel), **tot,
        reject_bytes_merged_est=math.ceil(tot["sectors"]**2/8),
        linedefs_pct_32767=round(100*tot["linedefs"]/32767,1),
        sidedefs_pct_65535=round(100*tot["sidedefs"]/65535,1),
        sectors_pct_65535=round(100*tot["sectors"]/65535,1),
        vertexes_pct_65535=round(100*tot["vertexes"]/65535,1),
        segs_pct_65535=round(100*tot["segs"]/65535,1),
        segs_est_rebuild_low=round(tot["segs"]*1.0),
        segs_est_rebuild_high=round(tot["segs"]*1.15),
        row_packing=budget(row_w,row_d),
        grid_packing=budget(side,side),
        sum_widths=sum(r["width_u"] for r in sel),
        sum_depths=sum(r["depth_u"] for r in sel),
        max_width=max(r["width_u"] for r in sel), max_depth=max(r["depth_u"] for r in sel))

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("wad"); ap.add_argument("--out-dir",required=True)
    args=ap.parse_args()
    os.makedirs(args.out_dir,exist_ok=True)
    data,maps=read_wad(args.wad)
    rows=[];aux={}
    for name in ORDER:
        if name not in maps: print(f"MISSING {name}",file=sys.stderr); continue
        m=parse_map(data,maps[name])
        row,a=measure(name,m); rows.append(row); aux[name]=a
    seams=seam_rows(rows,aux)
    packs=[packing(rows,OP1,"Op1 (E1M1,2,3,9,4,5)"),
           packing(rows,[f"E1M{i}" for i in range(1,10)],"E1 all 9"),
           packing(rows,ORDER[:18],"E1+E2 (18)"),
           packing(rows,ORDER,"E1-E4 all 36")]
    # tag collision detail for Op1: pairwise + union
    op1_tags={n:aux[n]["tag_set"] for n in OP1}
    union=set().union(*op1_tags.values())
    summary=dict(
        source=os.path.basename(args.wad), source_bytes=len(data),
        source_md5=hashlib.md5(data).hexdigest(),
        maps=len(rows),
        totals={k:sum(r[k] for r in rows) for k in
                ("sectors","linedefs","sidedefs","vertexes","things","segs","ssectors","nodes")},
        starts_found=sum(r["start_found"] for r in rows),
        op1_tag_union_distinct=len(union),
        op1_tag_sum_distinct=sum(len(v) for v in op1_tags.values()),
        op1_tag_max=max(union) if union else 0,
        packing=packs)
    def write_csv(fn,rows_):
        with open(os.path.join(args.out_dir,fn),"w",newline="") as f:
            w=csv.DictWriter(f,fieldnames=list(rows_[0].keys()));w.writeheader();w.writerows(rows_)
        print(fn,len(rows_),"rows")
    write_csv("geometry-per-map.csv",rows)
    write_csv("seam-measured-e1e4.csv",seams)
    flat=[]
    for p in packs:
        q={k:v for k,v in p.items() if not isinstance(v,dict)}
        for pk in ("row_packing","grid_packing"):
            for k,v in p[pk].items(): q[f"{pk}_{k}"]=v
        flat.append(q)
    write_csv("op1-stitch-budgets.csv",flat)
    with open(os.path.join(args.out_dir,"geometry-summary.json"),"w") as f:
        json.dump(summary,f,indent=1)
    print(json.dumps(summary,indent=1))

if __name__=="__main__": main()
