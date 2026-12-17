#!/usr/bin/env python3
"""Clean-room WAD texture/flat inspector. Aggregate stats/names/sizes only.
Format (public WAD spec, from data inspection):
 WAD: magic4, numlumps i32, dirofs i32; dir: ofs i32,size i32,name8
 PNAMES: count i32, name8[count]
 TEXTURE1/2: count i32, ofs i32[count]; entry: name8,masked i32,w i16,h i16,
   columndir i32,patchcount i16, patches[originx,originy,patchidx,stepdir,colormap i16x5]
 Patch picture: w,h,leftofs,topofs i16x4, columnofs i32[w];
   column posts: topdelta u8 (255=end),len u8,pad,data[len],pad
 Flat: raw 64x64 indexed pixels (4096B) between F_START/F_END (or FF_)
 ANIMATED (Boom): records 23B: isflat u8? actually: type i8,last9,first9,speed i32
 SWITCHES (Boom): nameon9,nameoff9,episode i16 (20B), terminated by zero episode/name
Never writes lump payload. Output CSV/MD aggregates only.
"""
import struct, os, glob, csv, json, collections, statistics, re
VAULT=os.path.expanduser("~/workspace/wad-vault-local")
OUT=os.path.dirname(os.path.abspath(__file__))

def name(b): return b.split(b"\0")[0].decode("ascii","replace").strip().upper()

class Wad:
    def __init__(self,path):
        self.path=path; self.file=os.path.basename(path)
        self.data=open(path,"rb").read()  # stays in memory; never dumped
        self.magic=self.data[:4].decode("ascii","replace")
        n,dirofs=struct.unpack_from("<ii",self.data,4)
        self.lumps=[]  # (name,ofs,size,index)
        for i in range(n):
            ofs,size,nm=struct.unpack_from("<ii8s",self.data,dirofs+i*16)
            self.lumps.append((name(nm),ofs,size,i))
        self.by={}
        for nm,ofs,size,i in self.lumps: self.by.setdefault(nm,[]).append((ofs,size,i))
    def lump(self,nm):
        if nm not in self.by: return None
        ofs,size,i=self.by[nm][-1]; return self.data[ofs:ofs+size]
    def lump_by_index(self,idx): 
        nm,ofs,size,i=self.lumps[idx]; return nm,self.data[ofs:ofs+size]

def parse_pnames(w):
    d=w.lump("PNAMES")
    if not d or len(d)<4: return []
    (n,)=struct.unpack_from("<i",d,0)
    return [name(d[4+i*8:12+i*8]) for i in range(min(n,(len(d)-4)//8))]

def parse_textures(w,lumpname):
    d=w.lump(lumpname); out=[]
    if not d or len(d)<4: return out
    (n,)=struct.unpack_from("<i",d,0)
    if n<0 or 4+4*n>len(d): return out
    offs=struct.unpack_from(f"<{n}i",d,4)
    for o in offs:
        if o+22>len(d): continue
        nm=name(d[o:o+8]); masked,wid,hei,coldir,pc=struct.unpack_from("<ihhih",d,o+8)
        patches=[]
        for j in range(pc):
            po=o+22+j*10
            if po+10>len(d): break
            ox,oy,pidx,step,cmap=struct.unpack_from("<hhhhh",d,po)
            patches.append(dict(ox=ox,oy=oy,pidx=pidx,step=step,cmap=cmap))
        out.append(dict(name=nm,masked=masked,w=wid,h=hei,patches=patches,src=lumpname))
    return out

def parse_patch(d):
    """Return dict or None. Validate column/post walk stays in lump."""
    if not d or len(d)<8: return None
    wid,hei,left,top=struct.unpack_from("<hhhh",d,0)
    if wid<=0 or hei<=0 or wid>4096 or hei>4096 or 8+4*wid>len(d): return None
    colofs=struct.unpack_from(f"<{wid}i",d,8)
    posts=0; opaque=0; maxposts=0; tall=0; errors=0; cols_empty=0
    col_spans=[]  # per column list of (y0,y1) for composite coverage
    for co in colofs:
        p=co; spans=[]; cposts=0; prev_end=0
        while True:
            if p>=len(d): errors+=1; break
            td=d[p]
            if td==255: break
            if p+4>len(d): errors+=1; break
            ln=d[p+1]
            if p+4+ln>len(d): errors+=1; break
            # tall-patch encoding: topdelta <= prev_end means relative in some ports
            y=td
            spans.append((y,y+ln)); opaque+=ln; posts+=1; cposts+=1
            if td+ln>254: tall+=1
            prev_end=td+ln
            p+=4+ln
        maxposts=max(maxposts,cposts)
        if cposts==0: cols_empty+=1
        col_spans.append(spans)
    return dict(w=wid,h=hei,left=left,top=top,posts=posts,opaque=opaque,
                maxposts=maxposts,tall_posts=tall,errors=errors,cols_empty=cols_empty,
                spans=col_spans,size=len(d))

def between(w,starts,ends):
    out=[]; inside=0
    for nm,ofs,size,i in w.lumps:
        if nm in starts: inside+=1; continue
        if nm in ends: inside=max(0,inside-1); continue
        if inside and not nm.endswith(("_START","_END")): out.append((nm,ofs,size,i))
    return out

def dist(vals):
    return dict(collections.Counter(vals).most_common())

def pct(a,b): return round(100*a/b,1) if b else 0.0

rows=[]; detail={}
for path in sorted(glob.glob(os.path.join(VAULT,"*.WAD"))+glob.glob(os.path.join(VAULT,"*.wad"))):
    w=Wad(path); pnames=parse_pnames(w)
    tex=parse_textures(w,"TEXTURE1")+parse_textures(w,"TEXTURE2")
    # patches: PNAMES-referenced lumps present in this WAD
    patch_info={}; patch_missing=[]
    for pn in pnames:
        d=w.lump(pn)
        if d is None: patch_missing.append(pn); continue
        pi=parse_patch(d)
        if pi: patch_info[pn]=pi
    p_markers=between(w,{"P_START","PP_START"},{"P_END","PP_END"})
    flats=between(w,{"F_START","FF_START"},{"F_END","FF_END"})
    # composite coverage per texture
    cov=[]; empty_cols_tex=0; tex_cols=0; cov_unresolved=0; extends=0; refs_resolved=0
    for t in tex:
        if t["w"]<=0 or t["h"]<=0 or t["w"]>4096 or t["h"]>4096: continue
        if any(not (0<=p["pidx"]<len(pnames)) or pnames[p["pidx"]] not in patch_info for p in t["patches"]):
            cov_unresolved+=1; continue
        cols=[[] for _ in range(t["w"])]
        for p in t["patches"]:
            if not (0<=p["pidx"]<len(pnames)): continue
            pi=patch_info.get(pnames[p["pidx"]])
            if not pi: continue
            refs_resolved+=1
            if p["ox"]<0 or p["oy"]<0 or p["ox"]+pi["w"]>t["w"] or p["oy"]+pi["h"]>t["h"]: extends+=1
            for cx,spans in enumerate(pi["spans"]):
                tx=p["ox"]+cx
                if not (0<=tx<t["w"]): continue
                for y0,y1 in spans:
                    a,b=max(0,p["oy"]+y0),min(t["h"],p["oy"]+y1)
                    if b>a: cols[tx].append((a,b))
        filled=0
        for iv in cols:
            if not iv: empty_cols_tex+=1; continue
            iv.sort(); ca,cb=iv[0]
            for a,b in iv[1:]:
                if a>cb: filled+=cb-ca; ca,cb=a,b
                else: cb=max(cb,b)
            filled+=cb-ca
        cov.append(filled/(t["w"]*t["h"])); tex_cols+=t["w"]
    oxs=[p["ox"] for t in tex for p in t["patches"]]
    oys=[p["oy"] for t in tex for p in t["patches"]]
    pcounts=[len(t["patches"]) for t in tex]
    # animated / switches lumps if present
    anim=[]; d=w.lump("ANIMATED")
    if d:
        for o in range(0,len(d)-22,23):
            typ=d[o]; last=name(d[o+1:o+10]); first=name(d[o+10:o+19])
            (speed,)=struct.unpack_from("<i",d,o+19)
            if first or last: anim.append(dict(type=typ,first=first,last=last,speed=speed))
    switches=[]; d=w.lump("SWITCHES")
    if d:
        for o in range(0,len(d)-19,20):
            on=name(d[o:o+9]); off=name(d[o+9:o+18]); (ep,)=struct.unpack_from("<h",d,o+18)
            if on: switches.append(dict(first=on,second=off,episode=ep))
    texnames=[t["name"] for t in tex]; flatnames=[f[0] for f in flats]
    def fam(names):
        c=collections.Counter()
        for n in names:
            m=re.match(r"^([A-Z]+)",n); c[m.group(1)[:4] if m else n]+=1
        return dict(c.most_common(15))
    # numeric-suffix families (animation/switch candidates by naming alone)
    def seq_families(names):
        g=collections.defaultdict(list)
        for n in names:
            m=re.match(r"^(.*?)(\d+)$",n)
            if m: g[m.group(1)].append(n)
        return {k:sorted(v) for k,v in sorted(g.items()) if len(v)>=3}
    sky_tex=[n for n in texnames if "SKY" in n]
    sky_flat=[n for n in flatnames if "SKY" in n]
    sw_tex=[n for n in texnames if re.match(r"^SW[12]",n)]
    used_patches=set()
    for t in tex:
        for p in t["patches"]:
            if 0<=p["pidx"]<len(pnames): used_patches.add(pnames[p["pidx"]])
    r=dict(
        file=w.file,magic=w.magic,bytes=os.path.getsize(path),lumps=len(w.lumps),
        pnames=len(pnames),pnames_present=len(patch_info),pnames_missing=len(patch_missing),
        p_marker_lumps=len(p_markers),
        texture1=len(parse_textures(w,"TEXTURE1")),texture2=len(parse_textures(w,"TEXTURE2")),
        textures=len(tex),
        tex_w_dist=dist([t["w"] for t in tex]),tex_h_dist=dist([t["h"] for t in tex]),
        tex_wh_top=dist([f'{t["w"]}x{t["h"]}' for t in tex]),
        tex_w_pow2=sum(1 for t in tex if t["w"]>0 and t["w"]&(t["w"]-1)==0),
        tex_h_pow2=sum(1 for t in tex if t["h"]>0 and t["h"]&(t["h"]-1)==0),
        masked_flag=sum(1 for t in tex if t["masked"]),
        patches_per_tex_dist=dist(pcounts),
        patches_per_tex_max=max(pcounts,default=0),
        patch_refs_total=len(oxs),distinct_patches_used=len(used_patches),
        ox_min=min(oxs,default=None),ox_max=max(oxs,default=None),
        oy_min=min(oys,default=None),oy_max=max(oys,default=None),
        ox_negative=sum(1 for v in oxs if v<0),oy_negative=sum(1 for v in oys if v<0),
        ox_nonzero=sum(1 for v in oxs if v),oy_nonzero=sum(1 for v in oys if v),
        stepdir_nonzero=sum(1 for t in tex for p in t["patches"] if p["step"]),
        colormap_nonzero=sum(1 for t in tex for p in t["patches"] if p["cmap"]),
        coverage_full=sum(1 for c in cov if c>=0.999),
        coverage_partial=sum(1 for c in cov if 0.001<c<0.999),
        coverage_empty=sum(1 for c in cov if c<=0.001),coverage_unresolved=cov_unresolved,
        coverage_resolved=len(cov),patch_refs_extend_beyond=extends,patch_refs_resolved=refs_resolved,
        coverage_mean_pct=round(100*statistics.mean(cov),1) if cov else None,
        tex_empty_columns=empty_cols_tex,tex_columns_total=tex_cols,
        patch_w_dist=dist([p["w"] for p in patch_info.values()]),
        patch_h_dist=dist([p["h"] for p in patch_info.values()]),
        patch_posts_total=sum(p["posts"] for p in patch_info.values()),
        patch_opaque_px=sum(p["opaque"] for p in patch_info.values()),
        patch_bbox_px=sum(p["w"]*p["h"] for p in patch_info.values()),
        patch_max_posts_col=max([p["maxposts"] for p in patch_info.values()],default=0),
        patch_tall_posts=sum(p["tall_posts"] for p in patch_info.values()),
        patch_parse_errors=sum(p["errors"] for p in patch_info.values()),
        patch_left_range=[min([p["left"] for p in patch_info.values()],default=None),
                          max([p["left"] for p in patch_info.values()],default=None)],
        patch_top_range=[min([p["top"] for p in patch_info.values()],default=None),
                         max([p["top"] for p in patch_info.values()],default=None)],
        flats=len(flats),flat_size_dist=dist([f[2] for f in flats]),
        flat_bytes=sum(f[2] for f in flats),
        animated_lump=anim,switches_lump=switches,
        sky_textures=sky_tex,sky_flats=sky_flat,switch_textures=sw_tex,
        tex_prefix4=fam(texnames),flat_prefix4=fam(flatnames),
        tex_seq_families=seq_families(texnames),flat_seq_families=seq_families(flatnames),
        sw1=sum(1 for n in texnames if n.startswith("SW1")),sw2=sum(1 for n in texnames if n.startswith("SW2")),
        sw_paired=len({n[3:] for n in texnames if n.startswith("SW1")} & {n[3:] for n in texnames if n.startswith("SW2")}),
        tex_dup_names=len(texnames)-len(set(texnames)),flat_dup_names=len(flatnames)-len(set(flatnames)),
        stepdir_dist=dist([p["step"] for t in tex for p in t["patches"]]),
        texture_names=texnames,flat_names=flatnames,
    )
    r["patch_opaque_pct"]=pct(r["patch_opaque_px"],r["patch_bbox_px"])
    detail[w.file]=r
    rows.append({k:(json.dumps(v) if isinstance(v,(dict,list)) else v) for k,v in r.items()
                 if k not in ("texture_names","flat_names")})
    print(w.file,w.magic,"tex",len(tex),"pnames",len(pnames),"present",len(patch_info),
          "flats",len(flats),"covfull",r["coverage_full"],"partial",r["coverage_partial"])

with open(os.path.join(OUT,"textures_flats_aggregate.csv"),"w",newline="") as f:
    wr=csv.DictWriter(f,fieldnames=list(rows[0].keys())); wr.writeheader(); wr.writerows(rows)
with open(os.path.join(OUT,"textures_flats_detail.json"),"w") as f:
    json.dump(detail,f,indent=1)
print("wrote csv+json (names/stats only)")
