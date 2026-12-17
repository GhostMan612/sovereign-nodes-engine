#!/usr/bin/env python3
"""Op1 verified census pack from census-doom.csv + DOOM.WAD directory names/sizes only.
Aggregate stats/names only; no geometry, no payload extraction."""
import csv, json, struct, hashlib, os
TD=os.path.expanduser('~/workspace/ultradoom-wad-teardown')
WAD=os.path.expanduser('~/workspace/wad-vault-local/DOOM.WAD')
rows=list(csv.DictReader(open(f'{TD}/census/census-doom.csv')))
by={r['map']:r for r in rows}
def I(r,k): return int(r[k])
# --- fill skeleton ---
sk=list(csv.DictReader(open(f'{TD}/census/OFFICIAL-196-SKELETON.csv')))
fields=sk[0].keys()
filled=0
for s in sk:
    if s['expected_source_wad']=='DOOM.WAD' and s['slot'] in by:
        r=by[s['slot']]
        for f in fields:
            if f in r and s[f]=='pending-inventory':
                s[f]=r[f] if r[f]!='' else '(none)'; filled+=1
with open(f'{TD}/census/OFFICIAL-196-SKELETON.csv','w',newline='') as fh:
    w=csv.DictWriter(fh,fieldnames=list(fields)); w.writeheader(); w.writerows(sk)
pending=sum(1 for s in sk for v in s.values() if v=='pending-inventory')
# --- audio catalog: directory names/sizes only ---
data=open(WAD,'rb').read(12)
kind,nlumps,dirofs=struct.unpack('<4sii',data)
audio=[]
with open(WAD,'rb') as fh:
    fh.seek(dirofs)
    for _ in range(nlumps):
        off,size,name=struct.unpack('<ii8s',fh.read(16))
        name=name.split(b'\0')[0].decode('ascii','replace')
        cat='music' if name.startswith('D_') else 'sfx' if name.startswith('DS') else 'other' if name.startswith('DP') or name in('GENMIDI','DMXGUS','DMXGUSC') else None
        if cat: audio.append({'lump_name':name,'size_bytes':size,'category':cat,'source_wad':'DOOM.WAD'})
with open(f'{TD}/audio/audio-lumps-doom.csv','w',newline='') as fh:
    w=csv.DictWriter(fh,fieldnames=['lump_name','size_bytes','category','source_wad']);w.writeheader();w.writerows(audio)
mus=[a for a in audio if a['category']=='music']; sfx=[a for a in audio if a['category']=='sfx']; oth=[a for a in audio if a['category']=='other']
ep_mus={ep:sum(a['size_bytes'] for a in mus if a['lump_name'].startswith(f'D_{ep}')) for ep in ('E1','E2','E3','E4')}
# --- seam rescore B001-B009 ---
seams=list(csv.DictReader(open(f'{TD}/seams/SEAM-ATLAS.csv')))
out=[]
for s in seams[:9]:
    frm=s['from_map'].split()[0]; to=s['to_map'].split()[0]
    a,b=by[frm],by[to]
    ratio=min(I(a,'linedefs'),I(b,'linedefs'))/max(I(a,'linedefs'),I(b,'linedefs'))
    geo=round(15+10*ratio)                      # size-class only [verified counts]
    vert=int(s['score_vertical']); vis=int(s['score_visual'])  # still assumed
    keys=I(b,'keys_total')
    mech=13 if keys<=1 else 12 if keys==2 else 11
    if 'secret' in s['hard_fail']: mech=int(s['score_mechanics'])
    aud=5 if s['boundary_kind']=='chapter' else 7   # music lump changes every map [verified names]
    comb=I(a,'linedefs')+I(b,'linedefs'); comb_sd=I(a,'sidedefs')+I(b,'sidedefs')
    lim=14 if comb<65535 and comb_sd<65535 else 4   # ceilings verified, rebuild cost remains
    total=geo+vert+vis+mech+aud+lim
    verdict='virtual' if s['hard_fail']!='n' else ('physical' if total>=70 else 'virtual')
    out.append({**{k:s[k] for k in ('boundary_id','from_map','to_map','boundary_kind','hard_fail','seam_type')},
      'assumed_total':s['score_total'],'assumed_verdict':s['verdict'],
      'geo':geo,'vert_assumed':vert,'vis_assumed':vis,'mech':mech,'audio':aud,'limits':lim,
      'verified_total':total,'delta':total-int(s['score_total']),'verdict':verdict,
      'combined_linedefs':comb,'combined_sidedefs':comb_sd,'evidence':'partially-verified (counts/music/limits verified; vertical/visual assumed)'})
with open(f'{TD}/op1/SEAM-RESCORE-E1.csv','w',newline='') as fh:
    w=csv.DictWriter(fh,fieldnames=list(out[0].keys()));w.writeheader();w.writerows(out)
# --- aggregates ---
op1=['E1M1','E1M2','E1M3','E1M9','E1M4','E1M5']
def agg(ms):
    return {k:sum(I(by[m],k) for m in ms) for k in ('sectors','linedefs','sidedefs','vertexes','things','secrets','monsters_easy','monsters_medium','monsters_hard','monster_hp_easy','monster_hp_medium','monster_hp_hard','health_points_placed','armor_pickups_total','ammo_bullets_units','ammo_shells_units','ammo_rockets_units','ammo_cells_units','barrels','keys_total','weapons_total')}
summary={'skeleton_cells_filled':filled,'skeleton_pending_remaining':pending,
 'audio':{'lumps_total':nlumps,'music_n':len(mus),'music_bytes':sum(a['size_bytes'] for a in mus),
          'sfx_n':len(sfx),'sfx_bytes':sum(a['size_bytes'] for a in sfx),
          'other_n':len(oth),'other_bytes':sum(a['size_bytes'] for a in oth),'ep_music_bytes':ep_mus,
          'music_names':[a['lump_name'] for a in mus]},
 'op1':agg(op1),'all36':agg(list(by)),'seams':out}
json.dump(summary,open(f'{TD}/op1/op1-summary.json','w'),indent=1)
print(json.dumps(summary,indent=1))
