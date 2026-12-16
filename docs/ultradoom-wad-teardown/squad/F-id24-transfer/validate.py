#!/usr/bin/env python3
"""Local checker for Team F ID24 drafts. Stdlib only, no WAD access."""
import csv, json, pathlib, re, sys
D=pathlib.Path(__file__).parent
fails=[]
def check(cond,msg):
    print(("PASS " if cond else "FAIL ")+msg)
    if not cond: fails.append(msg)

# JSON lumps: root shape per JSON Lump spec
expect={"GAMECONF.json":"gameconf","SBARDEF.json":"statusbar","SKYDEFS.json":"skydefs","DEMOLOOP.json":"demoloop"}
for fn,typ in expect.items():
    doc=json.loads((D/fn).read_text())
    check(set(doc)=={"type","version","metadata","data"},f"{fn} root keys exact")
    check(doc["type"]==typ and doc["version"]=="1.0.0",f"{fn} type/version {typ} 1.0.0")
    check(set(doc["metadata"])>={"author","timestamp","application"},f"{fn} metadata fields")
    check(isinstance(doc["data"],dict) and doc["data"],f"{fn} data non-null object")
gc=json.loads((D/"GAMECONF.json").read_text())["data"]
check(gc["executable"]=="id24" and gc["mode"]=="retail","GAMECONF id24/retail")
check(gc["pwads"] is None and "/" not in gc["iwad"] and "\\" not in gc["iwad"],"GAMECONF no pwads, iwad bare filename")
sky=json.loads((D/"SKYDEFS.json").read_text())["data"]
check([s["name"] for s in sky["skies"]]==["SKY1","SKY2","SKY3","SKY4"] and sky["flatmapping"] is None,"SKYDEFS SKY1-4, flatmapping null")
check(all(s["fire"] is None and s["foregroundtex"] is None for s in sky["skies"]),"SKYDEFS normal skies only")
demo=json.loads((D/"DEMOLOOP.json").read_text())["data"]["entries"]
check(len(demo)>=1 and all(e["type"] in (0,1) and e["outrowipe"] in (0,1) for e in demo),"DEMOLOOP entries typed")
sbar=json.loads((D/"SBARDEF.json").read_text())["data"]
check(len(sbar["numberfonts"])>=1 and len(sbar["statusbars"])>=1,"SBARDEF fonts/bars non-empty")
def walk_elems(elems):
    for e in elems or []:
        (kind,body),=e.items()
        assert 0<=body["x"]<320 and 0<=body["y"]<200,(kind,body)
        assert body["conditions"] is None or len(body["conditions"])>0
        assert body["children"] is None or len(body["children"])>0
        walk_elems(body["children"])
try:
    for b in sbar["statusbars"]: walk_elems(b["children"])
    check(True,"SBARDEF elements inside 320x200, no empty conditions/children")
except AssertionError as e:
    check(False,f"SBARDEF element rule {e}")

# UMAPINFO graph
def parse(fn):
    txt=(D/fn).read_text(); out={}
    for m in re.finditer(r'MAP (\w+)\s*\{(.*?)\n\}',txt,re.S):
        body=m.group(2); d={}
        for k in ("next","nextsecret","music","skytexture","levelname"):
            mm=re.search(rf'{k} = "([^"]+)"',body)
            if mm: d[k]=mm.group(1)
        d["endgame"]=re.search(r'endgame = (\w+)',body)
        d["endgame"]=d["endgame"].group(1) if d["endgame"] else None
        out[m.group(1)]=d
    return out
for fn in ("UMAPINFO.extended.txt","UMAPINFO.strict.txt"):
    u=parse(fn)
    check(len(u)==36,f"{fn} 36 maps")
    check(all(not d["music"].startswith("D_E4") for d in u.values()),f"{fn} no D_E4M* music refs")
    check(all(d["skytexture"]==f"SKY{m[1]}" for m,d in u.items()),f"{fn} sky per episode")
    for src,dst in (("E1M3","E1M9"),("E2M5","E2M9"),("E3M6","E3M9"),("E4M2","E4M9")):
        check(u[src].get("nextsecret")==dst,f"{fn} secret {src}->{dst}")
ext=parse("UMAPINFO.extended.txt")
seen=[]; cur="E1M1"
# walk with secret detours taken when offered
while cur and cur not in seen:
    seen.append(cur)
    cur=ext[cur].get("nextsecret") if ext[cur].get("nextsecret") and ext[cur]["nextsecret"] not in seen else ext[cur].get("next")
check(len(seen)==36 and seen[-1]=="E4M8",f"extended walk 36/36 ends E4M8 ({len(seen)})")
check(ext["E4M8"]["endgame"]=="true" and all(ext[m]["endgame"]=="false" for m in ("E1M8","E2M8","E3M8")),"extended endgame flags")
strict=parse("UMAPINFO.strict.txt")
check(all(strict[m].get("next") is None and strict[m]["endgame"] is None for m in ("E1M8","E2M8","E3M8","E4M8")),"strict ExM8 defaults untouched")

# thing/special tables
things=list(csv.DictReader(open(D/"thing-mapping.csv")))
check(len(things)==54 and [int(r["editor_number"]) for r in things]==list(range(36864,36918)),"things 36864-36917 contiguous 54")
check(all(int(r["editor_number"])==65536+int(r["signed_form_in_spec"]) for r in things),"thing signed->editor arithmetic")
specs=list(csv.DictReader(open(D/"special-mapping.csv")))
check(len(specs)==51 and [int(r["special"]) for r in specs]==list(range(2048,2099)),"specials 2048-2098 contiguous 51")
check(all(2048<=int(r["special"])<=4095 and int(r["special"])&0x800 for r in specs),"specials inside reserved 2048-4095 (0x0800)")

# forbidden payloads
bad=[p.name for p in D.rglob("*") if p.suffix.lower() in (".wad",".mus",".mp3",".ogg",".wav",".pdf",".mid",".midi")]
check(not bad,f"no forbidden payload files {bad}")
print(f"\n{'ALL PASS' if not fails else str(len(fails))+' FAILURES'}")
sys.exit(1 if fails else 0)
