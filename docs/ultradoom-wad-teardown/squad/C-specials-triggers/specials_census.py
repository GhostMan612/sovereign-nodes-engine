#!/usr/bin/env python3
"""
Team C — Specials/Triggers census, UltraDooM squad. Aggregate ONLY.

Route B clean-room: reads DOOM.WAD map lumps (LINEDEFS special+tag fields,
SECTORS special+tag fields, THINGS type+flags fields) and emits COUNTS.
It never emits coordinates, vertices, sidedef/texture names, heights,
light levels, lump payloads, or anything that reconstructs a level.
Tag VALUES are emitted only as aggregate statistics (distinct counts,
collision counts, min/max) — never a per-line/per-sector tag list.
Exception: counts of the two hardcoded boss tags 666/667 (documented
public behaviour, encyclopedia ch04 s9) as aggregate counts per map.

Classification table below: trigger class + category + key colour per
vanilla special 1-137, grouped per encyclopedia ch04 s9 categories
[verified there as teaching grouping]; per-number trigger/key assignment
is the standard documented vanilla table [assumed pending number-by-number
audit against Doom Wiki "Linedef type", ch04 s9 audit obligation].
Exact height/speed semantics are deliberately NOT encoded here.

Usage: python3 specials_census.py [path/to/DOOM.WAD] [outdir]
Defaults: ~/workspace/wad-vault-local/DOOM.WAD , script dir.
"""
import csv, hashlib, json, os, re, struct, sys
from collections import Counter, defaultdict

# special -> (trigger, category, key)  trigger: W1/WR/S1/SR/G1/GR/DR/D1/P*
# DR/D1 = manual (push/use) door, repeatable / once. key: ''/blue/yellow/red
SPECIALS = {
 1:("DR","door",""),2:("W1","door",""),3:("W1","door",""),4:("W1","door",""),
 5:("W1","floor",""),6:("W1","crusher",""),7:("S1","stairs",""),
 8:("W1","stairs",""),9:("S1","donut",""),10:("W1","lift",""),
 11:("S1","exit",""),12:("W1","light",""),13:("W1","light",""),
 14:("S1","floor",""),15:("S1","floor",""),16:("W1","door",""),
 17:("W1","light",""),18:("S1","floor",""),19:("W1","floor",""),
 20:("S1","floor",""),21:("S1","lift",""),22:("W1","floor",""),
 23:("S1","floor",""),24:("G1","floor",""),25:("W1","crusher",""),
 26:("DR","locked_door","blue"),27:("DR","locked_door","yellow"),
 28:("DR","locked_door","red"),29:("S1","door",""),30:("W1","floor",""),
 31:("D1","door",""),32:("D1","locked_door","blue"),
 33:("D1","locked_door","red"),34:("D1","locked_door","yellow"),
 35:("W1","light",""),36:("W1","floor",""),37:("W1","floor",""),
 38:("W1","floor",""),39:("W1","teleport",""),40:("W1","ceiling",""),
 41:("S1","ceiling",""),42:("SR","door",""),43:("SR","ceiling",""),
 44:("W1","ceiling",""),45:("SR","floor",""),46:("GR","door",""),
 47:("G1","floor",""),48:("W1","scroll",""),49:("S1","ceiling",""),
 50:("S1","door",""),51:("S1","exit_secret",""),52:("W1","exit",""),
 53:("W1","floor",""),54:("W1","floor",""),55:("W1","floor",""),
 56:("W1","floor",""),57:("W1","crusher",""),58:("W1","floor",""),
 59:("W1","floor",""),60:("SR","floor",""),61:("SR","door",""),
 62:("SR","lift",""),63:("SR","door",""),64:("SR","floor",""),
 65:("SR","floor",""),66:("SR","floor",""),67:("SR","floor",""),
 68:("SR","floor",""),69:("SR","floor",""),70:("SR","floor",""),
 71:("S1","floor",""),72:("WR","crusher",""),73:("WR","crusher",""),
 74:("SR","crusher_stop",""),75:("WR","door",""),76:("WR","door",""),
 77:("WR","crusher_stop",""),78:("SR","floor",""),79:("WR","light",""),
 80:("WR","light",""),81:("WR","light",""),82:("WR","floor",""),
 83:("WR","floor",""),84:("WR","floor",""),85:("WR","floor",""),
 86:("WR","door",""),87:("WR","floor",""),88:("WR","lift",""),
 89:("WR","floor",""),90:("WR","door",""),91:("WR","floor",""),
 92:("WR","floor",""),93:("WR","floor",""),94:("WR","floor",""),
 95:("WR","floor",""),96:("WR","floor",""),97:("WR","teleport",""),
 98:("WR","floor",""),99:("SR","locked_door","blue"),
 100:("W1","stairs",""),101:("S1","floor",""),102:("S1","floor",""),
 103:("S1","door",""),104:("W1","light",""),105:("WR","door",""),
 106:("WR","door",""),107:("WR","door",""),108:("W1","door",""),
 109:("W1","door",""),110:("W1","door",""),111:("S1","door",""),
 112:("S1","door",""),113:("S1","door",""),114:("SR","door",""),
 115:("SR","door",""),116:("SR","door",""),117:("DR","door",""),
 118:("D1","door",""),119:("W1","floor",""),120:("WR","lift",""),
 121:("W1","lift",""),122:("S1","lift",""),123:("SR","lift",""),
 124:("W1","exit_secret",""),125:("W1","teleport_monster",""),
 126:("WR","teleport_monster",""),127:("S1","stairs",""),
 128:("WR","floor",""),129:("WR","floor",""),130:("W1","floor",""),
 131:("S1","floor",""),132:("SR","floor",""),
 133:("S1","locked_door","blue"),134:("S1","locked_door","red"),
 135:("S1","locked_door","yellow"),136:("SR","locked_door","yellow"),
 137:("SR","locked_door","red"),
}
# sector special -> class [ch04 s11 verified outline; per-number assumed]
SECTOR_SPECIALS = {
 0:"normal",1:"light_blink_random",2:"light_blink_0.5s",3:"light_blink_1s",
 4:"damage20+light_blink",5:"damage10",7:"damage5",8:"light_oscillate",
 9:"secret",10:"door_close_30s",11:"damage20+exit",12:"light_blink_sync_0.5s",
 13:"light_blink_sync_1s",14:"door_open_300s",16:"damage20",17:"light_flicker",
}
KEYS = {5:"blue_card",6:"yellow_card",13:"red_card",
        38:"red_skull",39:"yellow_skull",40:"blue_skull"}
BOSS_THINGS = {3003:"baron_of_hell",16:"cyberdemon",7:"spider_mastermind"}
MAP_RE = re.compile(r"^E\dM\d$")

def read_wad(path):
    data = open(path,"rb").read()
    assert data[:4] in (b"IWAD",b"PWAD"), data[:4]
    numlumps, diroff = struct.unpack_from("<ii", data, 4)
    lumps = []
    for i in range(numlumps):
        off, size = struct.unpack_from("<ii", data, diroff+i*16)
        name = data[diroff+i*16+8:diroff+i*16+16].split(b"\x00")[0].decode("ascii","replace").upper()
        lumps.append((name,off,size))
    return data, lumps

def main():
    wad = sys.argv[1] if len(sys.argv)>1 else os.path.expanduser("~/workspace/wad-vault-local/DOOM.WAD")
    outdir = sys.argv[2] if len(sys.argv)>2 else os.path.dirname(os.path.abspath(__file__))
    os.makedirs(outdir, exist_ok=True)
    data, lumps = read_wad(wad)
    maps, cur = [], None
    for name,off,size in lumps:
        if MAP_RE.match(name):
            cur = (name, {}); maps.append(cur)
        elif cur is not None and name in ("LINEDEFS","SECTORS","THINGS"):
            cur[1][name] = data[off:off+size]
    assert len(maps)==36, len(maps)

    per_map, special_rows, sector_rows = [], [], []
    tagsets = {}   # map -> set of nonzero line tags (internal only)
    sectagsets = {}
    for mapname, l in maps:
        lines = l["LINEDEFS"]; secs = l["SECTORS"]; things = l["THINGS"]
        nlines, nsecs, nthings = len(lines)//14, len(secs)//26, len(things)//10
        spec = Counter(); trig = Counter(); cat = Counter(); keylines = Counter()
        line_tags = Counter(); tag0_special = 0; unknown = Counter()
        for i in range(nlines):
            _v1,_v2,_flags,sp,tag,_r,_l = struct.unpack_from("<7h", lines, i*14)
            if sp == 0: continue
            spec[sp] += 1
            if sp in SPECIALS:
                t,c,k = SPECIALS[sp]; trig[t]+=1; cat[c]+=1
                if k: keylines[k]+=1
            else:
                unknown[sp]+=1; trig["UNKNOWN"]+=1; cat["unknown"]+=1
            if tag == 0: tag0_special += 1
            else: line_tags[tag]+=1
        sec_spec = Counter(); sec_tags = Counter()
        for i in range(nsecs):
            sp, tag = struct.unpack_from("<hh", secs, i*26+22)
            sec_spec[sp]+=1
            if tag != 0: sec_tags[tag]+=1
        key_things = Counter(); tp_dest = 0; bosses = Counter(); starts = 0
        for i in range(nthings):
            _x,_y,_ang,typ,flags = struct.unpack_from("<5h", things, i*10)
            if typ in KEYS and not (flags & 16): key_things[KEYS[typ]]+=1
            if typ == 14: tp_dest+=1
            if typ in BOSS_THINGS and not (flags & 16): bosses[BOSS_THINGS[typ]]+=1
            if typ == 1: starts+=1
        lt, st = set(line_tags), set(sec_tags)
        tagsets[mapname]=lt; sectagsets[mapname]=st
        matched = lt & st
        row = {
          "map":mapname,"linedefs":nlines,"sectors":nsecs,"things":nthings,
          "special_lines":sum(spec.values()),"distinct_specials":len(spec),
          "unknown_special_lines":sum(unknown.values()),
          "tag0_special_lines":tag0_special,
          "distinct_line_tags":len(lt),"distinct_sector_tags":len(st),
          "matched_tags":len(matched),
          "line_tags_no_sector":len(lt-st),"sector_tags_no_line":len(st-lt),
          "max_lines_per_tag":max(line_tags.values(),default=0),
          "max_sectors_per_tag":max(sec_tags.values(),default=0),
          "sectors_tagged":sum(sec_tags.values()),
          "tag666_sectors":sec_tags.get(666,0),"tag667_sectors":sec_tags.get(667,0),
          "teleport_dest_things":tp_dest,"player1_starts":starts,
          "secret_sectors":sec_spec.get(9,0),
          "damage_sectors":sum(v for k,v in sec_spec.items() if k in (4,5,7,11,16)),
          "light_effect_sectors":sum(v for k,v in sec_spec.items() if k in (1,2,3,4,8,12,13,17)),
          "timed_door_sectors":sec_spec.get(10,0)+sec_spec.get(14,0),
          "exit_damage_sectors":sec_spec.get(11,0),
        }
        for t in ("W1","WR","S1","SR","G1","GR","DR","D1"):
            row[f"trig_{t}"]=trig.get(t,0)
        for c in sorted({c for _,c,_ in SPECIALS.values()}):
            row[f"cat_{c}"]=cat.get(c,0)
        for k in ("blue","yellow","red"):
            row[f"locked_lines_{k}"]=keylines.get(k,0)
        for k in sorted(KEYS.values()):
            row[f"key_{k}"]=key_things.get(k,0)
        row["keys_total"]=sum(key_things.values())
        row["key_colours_present"]=";".join(sorted({k.split('_')[0] for k in key_things}))
        for b in sorted(BOSS_THINGS.values()):
            row[f"boss_{b}"]=bosses.get(b,0)
        per_map.append(row)
        for sp,c in sorted(spec.items()):
            t,catg,k = SPECIALS.get(sp,("UNKNOWN","unknown",""))
            special_rows.append({"map":mapname,"special":sp,"trigger":t,
                                 "category":catg,"key":k,"count":c})
        for sp,c in sorted(sec_spec.items()):
            if sp==0: continue
            sector_rows.append({"map":mapname,"sector_special":sp,
                                "class":SECTOR_SPECIALS.get(sp,"UNKNOWN"),"count":c})

    def write_csv(fn, rows):
        with open(os.path.join(outdir,fn),"w",newline="") as f:
            w=csv.DictWriter(f,fieldnames=list(rows[0].keys())); w.writeheader(); w.writerows(rows)
    write_csv("per-map-specials.csv", per_map)
    write_csv("linedef-special-census.csv", special_rows)
    write_csv("sector-special-census.csv", sector_rows)

    # global special census
    glob = Counter()
    for r in special_rows: glob[r["special"]]+=r["count"]
    grows=[]
    for sp in sorted(glob):
        t,c,k = SPECIALS.get(sp,("UNKNOWN","unknown",""))
        grows.append({"special":sp,"trigger":t,"category":c,"key":k,
                      "total_lines":glob[sp],
                      "maps_present":sum(1 for r in special_rows if r["special"]==sp)})
    write_csv("global-linedef-specials.csv", grows)
    unused = [s for s in range(1,138) if s not in glob]

    # stitch collision analysis: tag value reused across maps in a set.
    # A collision = same nonzero tag value used by lines in >=2 maps of the
    # set (would cross-trigger if merged without renumbering). Also count
    # line-tag vs sector-tag cross-map collisions.
    def collisions(names):
        from collections import defaultdict
        owners=defaultdict(set); secowners=defaultdict(set)
        for n in names:
            for t in tagsets[n]: owners[t].add(n)
            for t in sectagsets[n]: secowners[t].add(n)
        coll={t:sorted(o) for t,o in owners.items() if len(o)>1}
        # line tag in map A matching sector tag in map B (A!=B): cross-fire
        cross=0
        for n in names:
            for t in tagsets[n]:
                if any(m!=n for m in secowners.get(t,())): cross+=1
        return {"maps":names,"distinct_line_tag_values":len(owners),
                "sum_distinct_per_map":sum(len(tagsets[n]) for n in names),
                "colliding_tag_values":len(coll),
                "max_maps_sharing_one_tag":max((len(o) for o in coll.values()),default=0),
                "line_tag_instances_with_foreign_sector_match":cross,
                "renumber_slots_needed_if_merged":sum(len(tagsets[n]) for n in names)}
    op1 = ["E1M1","E1M2","E1M3","E1M9","E1M4","E1M5"]
    summary = {
      "wad_bytes":len(data),"wad_md5":hashlib.md5(data).hexdigest(),
      "wad_sha256":hashlib.sha256(data).hexdigest(),"maps":len(per_map),
      "total_linedefs":sum(r["linedefs"] for r in per_map),
      "total_sectors":sum(r["sectors"] for r in per_map),
      "total_special_lines":sum(r["special_lines"] for r in per_map),
      "distinct_specials_used":len([g for g in glob if g in SPECIALS]),"unused_vanilla_specials_1_137":unused,
      "unknown_special_lines":sum(r["unknown_special_lines"] for r in per_map),
      "trigger_totals":{t:sum(r[f"trig_{t}"] for r in per_map) for t in ("W1","WR","S1","SR","G1","GR","DR","D1")},
      "category_totals":{c:sum(r[f"cat_{c}"] for r in per_map) for c in sorted({c for _,c,_ in SPECIALS.values()})},
      "locked_lines_by_key":{k:sum(r[f"locked_lines_{k}"] for r in per_map) for k in ("blue","yellow","red")},
      "keys_placed_total":sum(r["keys_total"] for r in per_map),
      "secret_sectors_total":sum(r["secret_sectors"] for r in per_map),
      "teleport_dest_things_total":sum(r["teleport_dest_things"] for r in per_map),
      "stitch_op1_E1M1_M2_M3_M9_M4_M5":collisions(op1),
      "stitch_all_E1":collisions([f"E1M{i}" for i in range(1,10)]),
      "stitch_all_36":collisions([r["map"] for r in per_map]),
      "per_episode":{f"E{e}":{
          "special_lines":sum(r["special_lines"] for r in per_map if r["map"].startswith(f"E{e}")),
          "locked_lines":sum(r[f"locked_lines_{k}"] for r in per_map if r["map"].startswith(f"E{e}") for k in ("blue","yellow","red")),
          "keys":sum(r["keys_total"] for r in per_map if r["map"].startswith(f"E{e}")),
          "teleports":sum(r["cat_teleport"]+r["cat_teleport_monster"] for r in per_map if r["map"].startswith(f"E{e}")),
          "secrets":sum(r["secret_sectors"] for r in per_map if r["map"].startswith(f"E{e}")),
        } for e in range(1,5)},
    }
    with open(os.path.join(outdir,"summary.json"),"w") as f:
        json.dump(summary,f,indent=1)
    print(json.dumps(summary,indent=1))

if __name__=="__main__":
    main()
