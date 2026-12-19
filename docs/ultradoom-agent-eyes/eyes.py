#!/usr/bin/env python3
"""Agent Eyes prototype: semantic vision for UltraDooM headless walks.
Inputs: map WAD (geometry/things), walk log (frame lines), frame PNGs dir.
Outputs: state.jsonl, automap-*.png, depth-*.png, contact-sheet.png
No engine code modified; geometry raycast approximates renderer depth/segmentation.
"""
import struct, math, json, re, sys, os
from PIL import Image, ImageDraw

WAD=sys.argv[1]; LOG=sys.argv[2]; FRAMES=sys.argv[3]; OUT=sys.argv[4]
os.makedirs(OUT,exist_ok=True)
data=open(WAD,'rb').read()
n,off=struct.unpack_from('<ii',data,4)
lumps={}
for i in range(n):
    o,s,name=struct.unpack_from('<ii8s',data,off+i*16)
    lumps[name.split(b'\0')[0].decode()]=data[o:o+s]
def recs(name,fmt):
    b=lumps[name]; sz=struct.calcsize(fmt)
    return [struct.unpack_from(fmt,b,i*sz) for i in range(len(b)//sz)]
verts=recs('VERTEXES','<hh')
lines=recs('LINEDEFS','<HHHHHHH')  # v1 v2 flags special tag right left
sides=recs('SIDEDEFS','<hh8s8s8sH')
things=recs('THINGS','<hhHHH')     # x y angle type flags
MON={3004:'zombieman',9:'shotgunner',3001:'imp',3002:'demon',58:'spectre',69:'hellknight',3003:'baron',3005:'cacodemon',3006:'lostsoul'}
KEYS={5:'blue keycard',6:'yellow keycard',13:'red keycard',40:'blue skull',38:'red skull',39:'yellow skull'}
def seg_int(p,d,a,b):
    # ray p+t d vs segment a-b; return t or None
    ex,ey=b[0]-a[0],b[1]-a[1]; den=d[0]*ey-d[1]*ex
    if abs(den)<1e-9: return None
    t=((a[0]-p[0])*ey-(a[1]-p[1])*ex)/den
    u=((a[0]-p[0])*d[1]-(a[1]-p[1])*d[0])/den
    return t if t>1 and 0<=u<=1 else None
def blocking(l):
    return l[6]==0xFFFF or (l[2]&1) or l[3] in (1,26,27,28,31,32,33,34)  # one-sided, impassable, or closed door
def los(p,q):
    d=(q[0]-p[0],q[1]-p[1]); dist=math.hypot(*d)
    if dist<1: return True,dist
    dn=(d[0]/dist,d[1]/dist)
    for l in lines:
        if not blocking(l): continue
        t=seg_int(p,dn,verts[l[0]],verts[l[1]])
        if t and t<dist-4: return False,dist
    return True,dist
def bearing(p,ang,q):
    world=math.degrees(math.atan2(q[1]-p[1],q[0]-p[0]))
    rel=(world-ang+180)%360-180
    return round(world,1),round(rel,1)
# targets
targets=[]
for t in things:
    if t[3] in KEYS: targets.append(('key',KEYS[t[3]],(t[0],t[1])))
for i,l in enumerate(lines):
    mid=((verts[l[0]][0]+verts[l[1]][0])/2,(verts[l[0]][1]+verts[l[1]][1])/2)
    if l[3] in (11,124,51,52): targets.append(('exit',f'exit line{i} special{l[3]}',mid))
    elif l[3] in (1,26,27,28,31,32,33,34): targets.append(('door',f'door line{i} special{l[3]}',mid))
# parse walk log frames
frames=[]
for line in open(LOG):
    m=re.match(r'frame (\w+) tic=(\d+) health=(\d+) kills=(\d+) x=([\d.-]+) y=([\d.-]+) z=([\d.-]+) angle=([\d.-]+)',line)
    if m: frames.append(dict(name=m.group(1),tic=int(m.group(2)),health=int(m.group(3)),kills=int(m.group(4)),
                             x=float(m.group(5)),y=float(m.group(6)),angle=float(m.group(8))%360))
xs=[v[0] for v in verts]; ys=[v[1] for v in verts]
B=(min(xs),min(ys),max(xs),max(ys))
def automap(fr,path):
    W,H=320,200; im=Image.new('RGB',(W,H),(10,10,16)); dr=ImageDraw.Draw(im)
    sx=(W-16)/(B[2]-B[0]); sy=(H-16)/(B[3]-B[1]); s=min(sx,sy)
    def P(x,y): return (8+(x-B[0])*s, H-8-(y-B[1])*s)
    for l in lines:
        c=(200,200,200) if blocking(l) else (70,70,90)
        if l[3] in (11,124): c=(0,255,0)
        elif l[3] in (1,26,27,28,31,32,33,34): c=(255,170,0)
        dr.line([P(*verts[l[0]]),P(*verts[l[1]])],fill=c,width=1)
    for t in things:
        x,y=P(t[0],t[1])
        if t[3] in MON: dr.ellipse([x-2,y-2,x+2,y+2],fill=(255,60,60))
        elif t[3] in KEYS: dr.rectangle([x-3,y-3,x+3,y+3],fill=(80,160,255))
    px,py=P(fr['x'],fr['y']); a=math.radians(fr['angle'])
    dr.ellipse([px-4,py-4,px+4,py+4],fill=(255,255,0))
    dr.line([(px,py),(px+18*math.cos(a),py-18*math.sin(a))],fill=(255,255,0),width=2)
    # FOV wedge
    for da in (-45,45):
        aa=math.radians(fr['angle']+da)
        dr.line([(px,py),(px+40*math.cos(aa),py-40*math.sin(aa))],fill=(120,120,0))
    im.save(path)
def depth_strip(fr,path):
    # 64-column raycast: brightness=nearness, hue=segmentation class
    W,H=320,60; im=Image.new('RGB',(W,H),(0,0,0)); dr=ImageDraw.Draw(im); p=(fr['x'],fr['y'])
    for col in range(64):
        ang=math.radians(fr['angle']-45+90*col/63); d=(math.cos(ang),math.sin(ang))
        best=None; cls='wall'
        for l in lines:
            if not blocking(l): continue
            t=seg_int(p,d,verts[l[0]],verts[l[1]])
            if t and (best is None or t<best):
                best=t; cls='exit' if l[3] in (11,124) else 'door' if l[3] in (1,26,27,28,31,32,33,34) else 'wall'
        if best:
            v=max(20,min(255,int(255*128/max(best,1))))
            c={'wall':(v,v,v),'door':(v,int(v*.65),0),'exit':(0,v,0)}[cls]
            h=int(H*min(1,160/max(best,1)))
            dr.rectangle([col*5,(H-h)//2,col*5+4,(H+h)//2],fill=c)
    im.save(path)
states=[]
for fr in frames:
    p=(fr['x'],fr['y']); vis=[]
    for i,t in enumerate(things):
        if t[3] not in MON: continue
        ok,dist=los(p,(t[0],t[1])); w,rel=bearing(p,fr['angle'],(t[0],t[1]))
        if ok and abs(rel)<=60:
            vis.append(dict(id=i,kind=MON[t[3]],dist=round(dist),bearing_rel=rel))
    vis.sort(key=lambda v:v['dist'])
    near={}
    for kind in ('key','door','exit'):
        cand=[]
        for k,name,q in targets:
            if k!=kind: continue
            ok,dist=los(p,q); w,rel=bearing(p,fr['angle'],q)
            cand.append(dict(name=name,dist=round(dist),bearing_rel=rel,los=ok))
        if cand: near[kind]=min(cand,key=lambda c:c['dist'])
    st=dict(frame=fr['name'],tic=fr['tic'],health=fr['health'],kills=fr['kills'],
            pos=[fr['x'],fr['y']],angle=fr['angle'],visible_monsters=vis,nearest=near)
    states.append(st)
    automap(fr,f"{OUT}/automap-{fr['name']}.png")
    depth_strip(fr,f"{OUT}/depth-{fr['name']}.png")
with open(f"{OUT}/state.jsonl",'w') as f:
    for s in states: f.write(json.dumps(s)+"\n")
# stuck detector: displacement <8u over 70 tics while commanding movement
def stuck(samples):
    # samples: (tic,x,y,moving) -> trigger tics
    out=[]
    for i in range(len(samples)):
        for j in range(i+1,len(samples)):
            if samples[j][0]-samples[i][0]>=70:
                if samples[j][3] and math.hypot(samples[j][1]-samples[i][1],samples[j][2]-samples[i][2])<8:
                    out.append(samples[j][0])
                break
    return out
demo=[(t,100+ (2 if t>35 else 0),200,True) for t in range(0,200,7)]
trig=stuck(demo)
json.dump(dict(rule="displacement<8u over 70tics while moving -> capture frame+automap+state",
               synthetic_test_trigger_tics=trig[:3],fires=bool(trig)),
          open(f"{OUT}/stuck-detector.json",'w'),indent=1)
# contact sheet: per frame [render | automap | depth] + caption
rows=[]
for fr,st in zip(frames,states):
    fp=f"{FRAMES}/{fr['name']}.png"
    render=Image.open(fp).resize((320,200)) if os.path.exists(fp) else Image.new('RGB',(320,200),(40,0,0))
    am=Image.open(f"{OUT}/automap-{fr['name']}.png"); dp=Image.open(f"{OUT}/depth-{fr['name']}.png")
    row=Image.new('RGB',(960,232),(18,18,24)); row.paste(render,(0,0)); row.paste(am,(320,0)); row.paste(dp,(640,70))
    dr=ImageDraw.Draw(row)
    vis=", ".join(f"{v['kind']}@{v['dist']}u/{v['bearing_rel']}deg" for v in st['visible_monsters'][:4]) or "none"
    nr=st['nearest']
    cap=(f"{fr['name']} tic{fr['tic']} hp{fr['health']} kills{fr['kills']} pos({fr['x']:.0f},{fr['y']:.0f}) ang{fr['angle']:.0f}  visible: {vis}")
    cap2="  ".join(f"{k}:{v['name']} {v['dist']}u rel{v['bearing_rel']}deg los={v['los']}" for k,v in nr.items())
    dr.text((6,204),cap,fill=(255,255,160)); dr.text((6,218),cap2,fill=(160,220,255))
    dr.text((646,54),"depth/seg raycast",fill=(200,200,200))
    rows.append(row)
sheet=Image.new('RGB',(960,232*len(rows)),(0,0,0))
for i,r in enumerate(rows): sheet.paste(r,(0,i*232))
sheet.save(f"{OUT}/contact-sheet.png")
print(f"frames={len(frames)} states={len(states)} sheet={sheet.size} stuck_fires={bool(trig)}")
for s in states: print(s['frame'],s['tic'],'vis',len(s['visible_monsters']),s['nearest'].keys())
