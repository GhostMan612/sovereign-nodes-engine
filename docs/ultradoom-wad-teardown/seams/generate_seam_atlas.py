#!/usr/bin/env python3
"""Generate SEAM-ATLAS.csv. Scores are ASSUMED theme/size-class estimates,
not measured geometry. Census was empty at generation; official boundary
geometry/vertical/limits remain pending-inventory confirmation."""
import csv, collections, pathlib
OUT = pathlib.Path(__file__).parent / "SEAM-ATLAS.csv"

# (id, name, chapter, theme) in 100% play order: secret slotted at discovery.
def ep(prefix, names, secret_after, secret, chapter, theme):
    out=[]
    for i,n in enumerate(names,1):
        out.append((f"{prefix}M{i}",n,chapter,theme))
        if i==secret_after: out.append((f"{prefix}M9",secret,chapter,theme+"-secret"))
    return out
def iwad(prefix,names,chapter,themes):
    # themes: list of (upto,theme); secret 31,32 after 15
    out=[]
    for i,n in enumerate(names[:30],1):
        th=next(t for u,t in themes if i<=u)
        out.append((f"{prefix}-{i:02d}",n,chapter,th))
        if i==15:
            out.append((f"{prefix}-31",names[30],chapter,"secret"))
            out.append((f"{prefix}-32",names[31],chapter,"secret"))
    return out

maps=[]
maps+=ep("E1",["Hangar","Nuclear Plant","Toxin Refinery","Command Control","Phobos Lab","Central Processing","Computer Station","Phobos Anomaly"],3,"Military Base","E1","techbase")
maps+=ep("E2",["Deimos Anomaly","Containment Area","Refinery","Deimos Lab","Command Center","Halls of the Damned","Spawning Vats","Tower of Babel"],5,"Fortress of Mystery","E2","corrupt-techbase")
maps+=ep("E3",["Hell Keep","Slough of Despair","Pandemonium","House of Pain","Unholy Cathedral","Mt. Erebus","Limbo","Dis"],6,"Warrens","E3","hell")
maps+=ep("E4",["Hell Beneath","Perfect Hatred","Sever the Wicked","Unruly Evil","They Will Repent","Against Thee Wickedly","And Hell Followed","Unto the Cruel"],2,"Fear","E4","hell-hard")
maps+=ep("E5",["Baphomet's Demesne","Sheol","Cages of the Damned","Paths of Wretchedness","Abaddon's Void","Unspeakable Persecution","Nightmare Underworld","Halls of Perdition"],6,"Realm of Iblis","SIGIL","sigil-hell")
maps+=ep("E6",["Cursed Darkness","Violent Hatred","Twilight Desolation","Fragments of Sanity","Wrathful Reckoning","Vengeance Unleashed","Descent Into Terror","Abyss of Despair"],3,"Shattered Homecoming","SIGIL-II","sigil2-hell")
maps+=iwad("D2",["Entryway","Underhalls","The Gantlet","The Focus","The Waste Tunnels","The Crusher","Dead Simple","Tricks and Traps","The Pit","Refueling Base","Circle of Death","The Factory","Downtown","The Inmost Dens","Industrial Zone","Suburbs","Tenements","The Courtyard","The Citadel","Gotcha!","Nirvana","The Catacombs","Barrels o' Fun","The Chasm","Bloodfalls","The Abandoned Mines","Monster Condo","The Spirit World","The Living End","Icon of Sin","Wolfenstein","Grosse"],"DoomII",[(11,"city-starport"),(20,"burning-city"),(32,"hell-city")])
# NRFTL
nr=[("NR-01","The Earth Base"),("NR-02","The Pain Labs"),("NR-03","Canyon of the Dead"),("NR-04","Hell Mountain"),("NR-09","March of the Demons"),("NR-05","Vivisection"),("NR-06","Inferno of Blood"),("NR-07","Baron's Banquet"),("NR-08","Tomb of Malevolence")]
maps+=[(i,n,"NRFTL","earth-hell" if i not in("NR-09",) else "secret") for i,n in nr]
maps+=iwad("PL",["Congo","Well of Souls","Aztec","Caged","Ghost Town","Baron's Lair","Caughtyard","Realm","Abattoire","Onslaught","Hunted","Speed","The Crypt","Genesis","The Twilight","The Omen","Compound","Neurosphere","NME","The Death Domain","Slayer","Impossible Mission","Tombstone","The Final Frontier","The Temple of Darkness","Bunker","Anti-Christ","The Sewers","The Odyssey of Noises","The Gateway of Hell","Cyberden","Go 2 It"],"Plutonia",[(11,"jungle-ruin"),(20,"hellish-ruin"),(32,"devil-hive")])
maps+=iwad("TN",["System Control","Human BBQ","Power Control","Wormhole","Hanger","Open Season","Prison","Metal","Stronghold","Redemption","Storage Facility","Crater","Nukage Processing","Steel Works","Dead Zone","Deepest Reaches","Processing Area","The Mill","Shipping/Respawning","Central Processing","Administration Center","Habitat","Lunar Mining Project","Quarry","Baron's Den","Ballistyx","Mount Pain","Heck","River Styx","Last Call","Pharaoh","Caribbean"],"TNT",[(11,"io-labs"),(20,"io-industrial"),(32,"io-hell")])
lr=[("LR-01","Scar Gate","forge-hell"),("LR-02","Sanguine Wastes","forge-hell"),("LR-15","Ash Mill","secret"),("LR-03","Spirit Drains","forge-hell"),("LR-04","Descending Inferno","forge-hell"),("LR-05","Creeping Hate","forge-hell"),("LR-06","The Coiled City","forge-hell"),("LR-07","Forfeited Salvation","forge-hell"),("LR-08","Second Coming","counterfeit-eden"),("LR-09","Falsehood","counterfeit-eden"),("LR-10","Dis Union","counterfeit-eden"),("LR-16","Panopticon","secret"),("LR-11","Echoes of Pain","counterfeit-eden"),("LR-12","The Rack","counterfeit-eden"),("LR-13","Soul Silo","counterfeit-eden"),("LR-14","Brink","counterfeit-eden")]
maps+=[(i,n,"Legacy",t) for i,n,t in lr]
assert len(maps)==175, len(maps)
assert len({m[0] for m in maps})==175

SECRET_IDS={m[0] for m in maps if "secret" in m[3]}
# boss/arena finale exits: hard-fail physical (boss-death / arena special / episode finale)
BOSS={"E1M8","E2M8","E3M8","E4M8","E5M8","E6M8","D2-07","D2-30","NR-08","PL-30","TN-30","LR-07","LR-14","D2-20"}
# sky-act breaks within IWADs
SKY={("D2-11","D2-12"),("D2-20","D2-21"),("PL-11","PL-12"),("PL-20","PL-21"),("TN-11","TN-12"),("TN-20","TN-21"),("LR-07","LR-08")}
# chapters where exit/start geometry knowledge too thin to justify geom/vert/limits
PENDING_CH={"SIGIL-II","Legacy"}

# base assumed subscores by theme continuity class: geom25 vert15 visual20 mech15 audio10 limits15
BASE={
 "techbase":(20,12,17,12,7,12),          # small same-sky techbase: physical candidate
 "corrupt-techbase":(17,10,14,11,6,11),
 "hell":(15,9,13,10,6,10),
 "hell-hard":(14,8,12,10,6,9),
 "sigil-hell":(15,9,13,10,6,9),
 "city-starport":(19,11,15,12,7,11),
 "burning-city":(16,10,13,11,6,10),
 "hell-city":(15,9,12,10,6,9),
 "earth-hell":(16,10,13,11,6,10),
 "jungle-ruin":(16,10,14,10,6,8),        # Plutonia density hurts limits/mechanics
 "hellish-ruin":(14,9,12,9,6,7),
 "devil-hive":(13,8,11,9,5,6),
 "io-labs":(19,11,16,12,7,11),
 "io-industrial":(17,10,14,11,6,10),
 "io-hell":(14,8,11,9,6,8),
}
SEAM_BY_THEME={"techbase":"blast-door","corrupt-techbase":"blast-door","hell":"hell-gate","hell-hard":"hell-gate",
 "sigil-hell":"hell-gate","sigil2-hell":"hell-gate","city-starport":"blast-door","burning-city":"blast-door",
 "hell-city":"hell-gate","earth-hell":"elevator","jungle-ruin":"blast-door","hellish-ruin":"hell-gate",
 "devil-hive":"hell-gate","io-labs":"airlock","io-industrial":"airlock","io-hell":"hell-gate",
 "forge-hell":"airlock","counterfeit-eden":"hell-gate"}

rows=[]
for idx in range(len(maps)-1):
    a,b=maps[idx],maps[idx+1]
    aid,an,ach,ath=a; bid,bn,bch,bth=b
    chapter_break = ach!=bch or (aid,bid)==("LR-07","LR-08")
    kind="chapter" if chapter_break else "intra-episode"
    secret_touch = aid in SECRET_IDS or bid in SECRET_IDS
    boss = aid in BOSS
    sky = (aid,bid) in SKY
    theme_change = ath!=bth and not secret_touch
    # scores
    if ach in PENDING_CH or bch in PENDING_CH:
        scores=["pending","pending",12 if not chapter_break else 6,10,6,"pending"]
        total="pending"; evidence="pending-inventory"
    else:
        base=list(BASE.get(ath,BASE["hell"]))
        if theme_change: base[2]-=4; base[0]-=2
        if sky: base[2]-=5
        if secret_touch: base[0]-=4; base[2]-=3; base[3]-=3
        if boss: base[0]-=3; base[3]-=4
        scores=base; total=sum(base); evidence="assumed"
    # hard fail + verdict
    if chapter_break:
        hard="y: chapter/world break - sky/music/theme rupture, intermission accounting"
        verdict="virtual"; seam="intermission"
    elif secret_touch:
        hard="y: secret entrance/rejoin must stay hidden, optional, returnable"
        verdict="virtual"; seam="drop-shaft" if bid in SECRET_IDS else "elevator"
    elif boss:
        hard="y: boss/arena finale exit special (boss-death/MAP07-class gate)"
        verdict="virtual"; seam=SEAM_BY_THEME.get(ath,"hell-gate")
    elif total=="pending":
        hard="n"; verdict="pending"; seam=SEAM_BY_THEME.get(ath,"hell-gate")
    elif total>=70:
        hard="n"; verdict="physical"; seam="blast-door" if ath not in("io-labs","io-industrial") else "airlock"
    else:
        hard="n"; verdict="virtual"; seam=SEAM_BY_THEME.get(ath,"hell-gate")
    notes=[]
    notes.append(f"{an} ({ath}) -> {bn} ({bth}); assumed theme/size-class estimate, not measured")
    if sky: notes.append("sky-act break; MBF sky transfer possible but visual score penalised")
    if theme_change and not chapter_break: notes.append("intra-chapter theme shift")
    if total!="pending" and 65<=total<75 and verdict!="virtual" or (total!="pending" and 65<=total<70):
        notes.append("near threshold 70 - census could flip verdict")
    if evidence=="pending-inventory":
        notes.append("geometry/vertical/limits pending Glenn census; visual/mechanics/audio assumed only")
    rows.append([f"B{idx+1:03d}",f"{aid} {an}",f"{bid} {bn}",kind,*scores,total,hard,verdict,seam,evidence,"; ".join(notes)])

# Master branches: locked 14 Dec hosts; v2 peppering type S/A/D/N
master=[
 ("D2-02 Underhalls","Attack","secret-exit","S secret-in-secret"),
 ("D2-04 The Focus","The Combine","built-on-wing","A annex"),
 ("D2-06 The Crusher","The Catwalk","dual-door","D dual-door trial (Glenn call)"),
 ("D2-08 Tricks and Traps","The Fistula","secret-exit","S secret-in-secret"),
 ("D2-09 The Pit","Subterra","built-on-wing","A annex"),
 ("D2-11 Circle of Death","Subspace","built-on-wing","A annex; alternate nested from Paradox proposed"),
 ("D2-13 Downtown","Canyon","built-on-wing","A annex"),
 ("D2-14 The Inmost Dens","The Garrison","dual-door","D dual-door trial (Glenn call)"),
 ("D2-17 Tenements","Paradox","secret-exit","S; alternate nested from Subspace proposed"),
 ("D2-21 Nirvana","Virgil's Lead","built-on-wing","A Dante stair annex"),
 ("D2-22 The Catacombs","Minos' Judgement","secret-exit","S secret-in-secret"),
 ("D2-25 Bloodfalls","Nessus","built-on-wing","A annex"),
 ("D2-26 The Abandoned Mines","Geryon","dual-door","D dual-door trial (Glenn call)"),
 ("D2-27 Monster Condo","Vesperas","secret-exit","S secret-in-secret"),
 ("D2-28 The Spirit World","Mephisto's Maosoleum","secret-exit","S; alternate nested from Bloodsea Keep proposed; discovery before D2-30 per locked note"),
 ("D2-29 The Living End","Bloodsea Keep","built-on-wing","A annex; alternate nested to Mephisto proposed"),
 ("NR-04 Hell Mountain","The Express Elevator to Hell","built-on-wing","A annex; elevator fiction"),
 ("Express Elevator (inside)","Bad Dream","nested-secret-in-master","N nested secret-in-Master, as shipped TEETH"),
 ("PL-29 The Odyssey of Noises","Black Tower","dual-door","D dual-door trial (Glenn call); operation-finale variant candidate"),
 ("TN-20 Central Processing","Titan Manor","built-on-wing","A annex; alternate nested to Trapped on Titan proposed"),
 ("TN-27 Mount Pain","Trapped on Titan","secret-exit","S; alternate nested from Titan Manor proposed"),
]
for j,(host,name,seam,note) in enumerate(master,1):
    rows.append([f"M{j:02d}",host,f"MASTER {name}","master-branch",
      "pending","pending","pending","pending","pending","pending","pending",
      "y: hidden Master branch must stay secret/optional/returnable (locked 14 Dec)",
      "virtual",seam,"pending-inventory",
      f"host locked 14 Dec, reconciled no deviation; {note}; scores pending census - hard-fail rule decides verdict regardless"])

assert len(rows)==195, len(rows)
cols=["boundary_id","from_map","to_map","boundary_kind","score_geometry","score_vertical","score_visual","score_mechanics","score_audio","score_limits","score_total","hard_fail","verdict","seam_type","evidence","notes"]
with OUT.open("w",newline="") as f:
    w=csv.writer(f); w.writerow(cols); w.writerows(rows)
print(collections.Counter(r[12] for r in rows))
print(collections.Counter(r[3] for r in rows))
print(collections.Counter(r[13] for r in rows))
print(collections.Counter(r[14] for r in rows))
tot=[r[10] for r in rows if isinstance(r[10],int)]
for t in (60,65,70,75,80):
    print("threshold",t,"physical-if-no-hardfail",sum(1 for r in rows if isinstance(r[10],int) and r[10]>=t and r[11]=="n"))
print("chapter rows:",[(r[0],r[1],r[2],r[12]) for r in rows if r[3]=="chapter"])
