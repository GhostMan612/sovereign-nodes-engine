import csv,json,os,struct,zipfile,hashlib,collections
TD='/home/hatch/workspace/ultradoom-wad-teardown'; VC=TD+'/vault-census'; VAULT='/home/hatch/workspace/wad-vault-local'
def rows(p): return list(csv.DictReader(open(p)))
cens={}
for name,file in [('DOOM','../census/census-doom.csv'),('SIGIL2','census-sigil-ii-v1-0.csv'),('DOOM2','census-doom2.csv'),('NERVE','census-nerve.csv'),('PLUTONIA','census-plutonia.csv'),('TNT','census-tnt.csv'),('MASTER','census-masterlevels.csv')]:
 cens[name]={r['map']:r for r in rows(os.path.join(VC,file))}
master_order=['Attack','Canyon','The Catwalk','The Combine','The Fistula','The Garrison','Titan Manor','Paradox','Subspace','Subterra','Trapped on Titan','Virgil\'s Lead (Canto 3)','Minos\' Judgement (Canto 4)','Bloodsea Keep','Mephisto\'s Maosoleum','Nessus (Canto 5)','Geryon (Canto 6)','Vesperas (Canto 7)','Black Tower','The Express Elevator to Hell','Bad Dream']
master_by_name={name:cens['MASTER'][f'MAP{i+1:02d}'] for i,name in enumerate(master_order)}
skel=rows(TD+'/census/OFFICIAL-196-SKELETON.csv'); fields=list(skel[0].keys())
filled=0
for r in skel:
 src=None
 ch=r['chapter']
 if ch.startswith(('E1','E2','E3','E4')): src=cens['DOOM'].get(r['slot'])
 elif ch.startswith('SIGIL II'): src=cens['SIGIL2'].get(r['slot'])
 elif ch.startswith('Doom II'): src=cens['DOOM2'].get(r['slot'])
 elif ch.startswith('No Rest'): src=cens['NERVE'].get('MAP'+r['slot'].split()[-1].zfill(2))
 elif ch.startswith('The Plutonia'): src=cens['PLUTONIA'].get(r['slot'])
 elif ch.startswith('TNT'): src=cens['TNT'].get(r['slot'])
 elif ch.startswith('Master'): src=master_by_name.get(r['map_name'])
 if src:
  filled+=1
  for f in fields[6:]:
   if f in src: r[f]=src[f] if src[f]!='' else '(none)'
with open(VC+'/OFFICIAL-196-FILLED.csv','w',newline='') as fh:
 w=csv.DictWriter(fh,fieldnames=fields); w.writeheader(); w.writerows(skel)
print('filled',filled,'pending',196-filled)
# seam rescore: verified limits/mechanics/audio adjustments
seams=rows(TD+'/seams/SEAM-ATLAS.csv'); sfields=list(seams[0].keys())
byname={r['slot']+' '+r['map_name']:r for r in skel}
# index by map_name and slot separately for lookup from seam labels "E1M1 Hangar"/"MAP01 Entryway" ambiguous across chapters: use campaign order sequential assumption for B001.. sequential + master rows at end
seq=[r for r in skel if int(r['campaign_order'])<=175]
def verified(r): return r['sectors']!='pending-inventory'
rescored=0
for i,s in enumerate(seams):
 # sequential boundaries map to seq[i]->seq[i+1] for first 174
 if i<174:
  a,b=seq[i],seq[i+1]
  if verified(a) and verified(b) and all(s[k].isdigit() for k in sfields[4:10]):
   rescored+=1
   total_lines=int(a['linedefs'])+int(b['linedefs'])
   s['score_limits']=str(15 if total_lines<4000 else 13 if total_lines<8000 else 11 if total_lines<16000 else 8)
   s['score_mechanics']=str(15 if int(a['exit_normal_lines'])>0 else 8)
   s['score_audio']=str(10 if a['expected_source_wad'].split(' ')[0]==b['expected_source_wad'].split(' ')[0] else 6)
   s['score_total']=str(sum(int(s[k]) for k in sfields[4:10]))
   if s['hard_fail'].lower() not in ('y','yes','true'):
    s['verdict']='physical' if int(s['score_total'])>=70 else 'virtual'
   s['evidence']='partially-verified'
   s['notes']+=f" | vault-census verified: combined linedefs {total_lines}, exits {a['exit_normal_lines']}n/{a['exit_secret_lines']}s; geometry/vertical/visual still assumed"
with open(VC+'/SEAM-ATLAS-RESCORED.csv','w',newline='') as fh:
 w=csv.DictWriter(fh,fieldnames=sfields); w.writeheader(); w.writerows(seams)
print('seams rescored',rescored,'of',len(seams),collections.Counter(s['verdict'] for s in seams),collections.Counter(s['evidence'] for s in seams))
# audio catalog names only
out=[]
for fn in sorted(os.listdir(VAULT)):
 if fn.endswith('.WAD'):
  d=open(os.path.join(VAULT,fn),'rb').read(); n,off=struct.unpack('<ii',d[4:12])
  for i in range(n):
   o,s,nm=struct.unpack('<ii8s',d[off+i*16:off+i*16+16]); nm=nm.split(b'\0')[0].decode('ascii','replace')
   if nm.startswith('D_') or nm.startswith('DS'): out.append({'wad':fn,'lump':nm,'size':s,'kind':'music' if nm.startswith('D_') else 'sfx'})
with open(VC+'/audio-catalog-vault.csv','w',newline='') as fh:
 w=csv.DictWriter(fh,fieldnames=['wad','lump','size','kind']); w.writeheader(); w.writerows(out)
print('audio lumps',len(out),collections.Counter((r['wad'],r['kind']) for r in out))
# psx catalog names only
psx=[]
for fn in ['psxtcmus.pk3','psxload.pk3']:
 z=zipfile.ZipFile(os.path.join(VAULT,fn))
 for i in z.infolist(): psx.append({'pk3':fn,'entry':i.filename,'size':i.file_size,'compressed':i.compress_size})
with open(VC+'/psx-pk3-catalog.csv','w',newline='') as fh:
 w=csv.DictWriter(fh,fieldnames=['pk3','entry','size','compressed']); w.writeheader(); w.writerows(psx)
print('psx entries',len(psx))
# bake manifest
files=[]
for fn in sorted(os.listdir(VAULT)):
 p=os.path.join(VAULT,fn)
 if os.path.isfile(p):
  d=open(p,'rb').read(); files.append({'name':fn,'size':len(d),'md5':hashlib.md5(d).hexdigest(),'sha256':hashlib.sha256(d).hexdigest()})
manifest={'generated':'2026-12-16','coverage_maps_verified':filled,'coverage_total':196,'missing':['SIGIL v1.21 (E5M1-E5M9)','Legacy of Rust ID1 set (16)'],'bonus_not_in_196':['BETRAY.WAD MAP01','TNT31.WAD MAP31 fix duplicate'],'files':files}
json.dump(manifest,open(VC+'/bake-manifest-vault.json','w'),indent=1)
print(json.dumps(manifest['coverage_maps_verified']))
