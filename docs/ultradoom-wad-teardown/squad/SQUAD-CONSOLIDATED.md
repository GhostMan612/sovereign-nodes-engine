# UltraDooM Squad — Consolidated Report (Team I)

16 Dec 2026. Teams A–F + H landed and consolidated; **Team G flag-stopped,
no engine proof, pending Glenn's go-ahead** — labelled pending throughout,
never backfilled from other teams. Source: `DOOM.WAD` Ultimate v1.9ud,
12,408,292 B, MD5 `c4fe9fd920207691a9f493668e0a2083`, SHA-256
`6fdf361847b46228cfebd9f3af09cd844282ac75f3edbb61ca4cb27103ce2e7f`,
2,306 lumps, 36 maps E1–E4, private vault only (600, never git/shared).
Route B clean-room: aggregate stats/names/sizes/hashes + original
docs/source only. A–H evidence: 98 files, 1,143,349 B; forbidden scan
zero `.wad/.mus/.mp3/.ogg/.pdf/.png` (also `.wav/.jpg/.zip`). D5/main
untouched. Personal private baked-in build, no BYO/import; director kept;
death restarts Operation + corpse-drop, keys never drop; −1.5 dBTP ceiling.

## ⚠️ Must-patch before bake — E4 music (Team E correction, Glenn call)

E4 reuse is shuffled, **not** sequential `D_E1Mx`:
E4M1=`D_E3M4`, E4M2=`D_E3M2`, E4M3=`D_E3M3`, E4M4=`D_E1M5`, E4M5=`D_E2M7`,
E4M6=`D_E2M4`, E4M7=`D_E2M6`, E4M8=`D_E2M5`, E4M9=`D_E1M9`.
Wrong on 7/9 E4 maps if baked as-is. Patch Team F UMAPINFO (both profiles)
+ F wording docs + prior `op1/OP1-CENSUS.md`/`CONSOLIDATED-REPORT.md`
before any bake; bake manifest carries Team E `map-music-mapping.csv`
verbatim. This consolidation flags it, it does not silently rewrite
Team F's drafts.

## Cross-team numbers [verified unless labelled]

| Scope | Number |
|---|---|
| Maps / sectors / linedefs / sidedefs / vertexes / segs | 36 / 5,616 / 32,114 / 42,994 / 29,831 / 46,922 |
| Things / secrets / keys placed | 8,659 / 165 / 66 |
| Monsters hard / HP hard / health placed (hard) | 3,245 / 397,200 / 15,055 (B; census all-skill health 16,105) |
| Op1 (E1M1,2,3,9,4,5) | 894 sectors, 4,853 linedefs, 1,569 things, 30 secrets, 558 monsters / 29,570 HP, health 2,464 |
| Special linedefs / distinct vanilla specials | 2,088 (6.5%) / 89 used, 48 unused, 1 unknown (E2M7 −1) |
| Locked lines B/Y/R | 165 = 47/72/46 |
| Teleport lines / destinations | 242 player + 10 monster-only / 99 |
| Textures defined/used/used-undefined | 287 / 245 / 0 |
| Flats defined/used | 107 / 102 |
| Sprite lumps / prefixes in WAD | 764 / 111 |
| Music entries/unique/unique bytes | 45 / 32 / 608,128 |
| SFX DS entries/unique | 122 / 67 (DP mirrors 67/67) |
| Audio duplicates hash-identical | 123/123 |
| Seam boundaries B001–B035 measured feasible / recommended physical | 24 / 6 |
| Op1 pack (vault only) | 11 files, `OP1.WAD` 547,421 B / 71 lumps, packHash `2507ac2c…fc1` |

Cross-checks that agree across independent teams [verified]: sector/
linedef totals (A/B/C/D vs census, B 396 cells 0 failures, D 36/36 maps);
secrets 165 (B/C/census); Op1 totals (A/B/H); audio entry multiset
(E vs prior `audio/audio-lumps-doom.csv`); lump count 2,306 (D/E/F/H).

## Per-team verdicts

### A Geometry/Seams — COMPLETE [verified]
Maps compact (width 2,176–6,784u, depth 1,088–7,136u), axis-dominant
74–80%, exit line 64u on 25/33 maps with exits, starts located 36/36,
E1M8/E2M8/E3M8 boss-death exits (no exit line). Seam atlas measured:
24/35 physical-feasible ≥70, only 6 recommended physical (E1 non-secret,
verdicts unchanged); E2–E4 virtual-by-choice not by budget; secret/chapter
hard-fail held incl. B015 score 97. Op1 stitch budgets pass with headroom
(linedefs 14.8% signed ceiling, segs ≤12.2%, row span 26,472×3,904 fits
±20,000, REJECT merged 99,905 B, ~45 tag renumbers); tightest = BLOCKMAP
16-bit offset field, prototype must measure. All-36 stitch arithmetically
dead (linedefs 98.0% of 32,767, REJECT 3.94 MB) — Operation is stitch unit.
Chamber archetypes specced (blast/elevator/airlock/hellgate/drop/tram/
intermission/secret), ≤24 sectors/≤120 linedefs each. Unmeasured:
visplanes, BLOCKMAP bytes, graft artifacts, sound wake, demo hash.

### B Things/Economy/Director — COMPLETE [verified counts; tuning assumed]
97 thing types, 1,492 map×type rows, no coordinates emitted. Escalation
is composition not count: Op1→Op5 monsters 558→654, HP 29,570→98,990,
avg HP 53→151, HP/health 12.0→44.3. Hitscan 55% Op1 → 15–19% Op3–4 →
32–43% E4. Barrels E1 weapon (206/321 hard in E1). Weapon arc shotgun
E1M1 → chaingun/chainsaw E1M2 → rocket E1M3 → plasma E2M1 → BFG E3M3.
Director budgets/caps/era pool (Op1 pool imp/zombieman/shotgun guy/demon/
spectre, 23 anchors), elite plan (E1M5 demon finale, E1M9 spectre
mini-elite, boss finales guard-only). Corpse: full-Op timer fits caps on
only 6–9/34 maps — **segment timer** (dormant until death mission) fits
34/34; keys never drop. Supply model [model]: Op1 ratio upper 2.60,
E2/E3 placed-only <0.85, drops/carryover load-bearing.

### C Specials/Triggers — COMPLETE [verified counts; classification assumed pending audit]
2,088 special lines; triggers W1 456/WR 450/S1 180/SR 393/G1 2/GR 13/
DR 443/D1 150; categories door 754, lift 377, floor 251, teleport 242,
locked 165, scroll 147, exit 55+4 secret. Tag graph: Op1 63 slots→20
values (13 collide, 56 foreign matches naive merge), all-36 543→40 —
renumber pass mandatory, preserve fan-out (max 37 sectors/one tag E4M8).
Boss ends: three mechanisms coexist (tag-666 E1M8/E4M6/E4M8, death-exit
sector E1M8, bare boss-death E2M8/E3M8) — hardest stitch problem,
UMAPINFO bossaction is generalisation. Decoys: E4M2 red locked/no red key,
E4M3 8 yellow locked/no yellow key [counts verified, meaning assumed].
10 softlock traps listed. No Sovereign specials in ID24 reserved
2048–4095. Key order/reachability NOT claimed (aggregate boundary).

### D Textures/Sprites — COMPLETE [verified; speeds/sky convention assumed]
2,306 lumps by namespace (sprites 764/2,220,668 B, patches 353, flats 107,
map data 360, UI 370, sound 244, music 45). Textures 287/245/0, 43,687
refs; 42 unused fully explained (sky/SW2/animation — never strip). Flats
107/102, 11,232 refs. Animation 13/21 sequences present, 8 Doom II dead
entries; switches 29 pairs all present, no flip handling found in searched
engine files. Sky: F_SKY1 579 ceiling sectors/32 maps + 2 floor;
E1→SKY1…E4→SKY4 convention must live in campaign data. PLAYPAL 14/14
distinct, COLORMAP 34/34 (hashes only). Renderer gaps: M1 sky wrong
E2–E4 (454/579 sectors), M2 no sprite state animation (frame A only),
M3 500 invisible decorations + SGN2, M4 switch flip, M5 palette shifts/
colormap 33 unused, M6 phase/speed assumed, M7 fuzz deferred, M9 UI not
reconciled. Engine read at PR #11 head `4f35ef7…` [Team D live check].

### E Audio — COMPLETE [verified; deck/mood assumed]
291 entries/168 unique, duplicated E1-era block 123 entries all
hash-identical — bake dedupes by name+hash. Music 32 unique, durations
84–272 s map tracks, 3,905.5 s total, all MUS sniff + event-walk exact;
hash-identical pairs `D_E1M7`=`D_E2M5`, `D_E1M8`=`D_E3M4`,
`D_E2M9`=`D_E3M1`; near-identical variants kept per-slot. SFX 67 unique,
11,025/22,050 Hz, categories monster 31/weapon 14/world 8/player-ui 6/
door 4/pickup 4. Deck assignment Op1–5 (+E4M7/8 Op6-part), Op5
Hodges-forward to mask reuse. −1.5 dBTP single-bus chain specced,
Android/Bluetooth path untested. Bake manifest 46 fields, fail-closed.
**E4 shuffled correction above is this team's headline.**

### F ID24 Transfer — COMPLETE drafts [verified base; un-baked, E4 must-patch]
UMAPINFO extended (continuous 36-map, secrets in-sequence, graph walks
E1M1→E4M8 exactly once) + strict (episode structure); GAMECONF/SBARDEF/
SKYDEFS/DEMOLOOP JSON drafts; 54 ID24 things (36864–36917) + 51 specials
(2048–2098) mapped, none placed in transferred maps; reset exits rejected
(wipe toll carryover); GAMECONF `id24` even for strict; id24res.wad is
bake dependency not runtime assumption, E1–E4 needs none. Spec pack
0.99.2 with 0.99.1 headers noted. **E4 music lines wrong per Team E —
must-patch before bake (above).**

### G Engine proof — FLAG-STOPPED [pending Glenn go-ahead]
No folder, no proof, no numbers. Engine/device claims elsewhere are
explicitly bounded: D = code-read gaps, F = drafts, H = VM file-level
pack verification. D5 corpus still 0/8 per prior docs — no demo-sync
claim anywhere in squad output.

### H Bake/Reassembly — COMPLETE [verified VM; laptop/device untested]
Personal Op1 pack in vault only: 11 files, load `DOOM.WAD`→`OP1.WAD`
(547,421 B, 71 lumps, 6 maps sequence order + 5 original data lumps),
packHash `2507ac2c85a06f449775f658198456ddd93e4fca0da5d78d739335aa5ee36fc1`.
Put-back proof: every map lump SHA-256 = source lump, record counts =
census, merged load 36 maps Op1 overlay wins 6, normal+secret walks pass,
verifier exit 0, 4 negative tests fail-closed. Transit/checkpoint/corpse/
director data wired (8 transits, preload 0.5, keys reset per map, toll at
Op boundary only). No APK claim; laptop Gradle bake task does not exist
yet in PR #11; handoff commands exact but untested.

## Verified / assumed / pending

**Verified:** WAD identity + all aggregate censuses A–E; cross-team
reconciliations above; seam measured scores B001–B035; tag collision
counts; texture/flat/sprite usage; audio duplicates/durations/E4 table;
F graph walk; H pack put-back + verifier + negative tests; forbidden scan.
**Assumed/model:** director budgets/caps, elite grafts, corpse segment
timer + 180/300/420 s, toll %, supply ratios, chamber ride/skip, deck
mood/bias, animation speed/phase, sky episode convention, special
classification table (pending number-by-number audit), decoy-door meaning,
seam visual/sky-identity costs, BLOCKMAP/visplane estimates.
**Pending:** Team G engine proof (Glenn go-ahead); E4 music patch (F +
prior docs); SIGIL.WAD onward (Op6 second half, B036+ seams, 160 maps of
196 skeleton still pending-inventory); Hodges source set; laptop bake +
Moto G/BLU device legs; D5 demo-sync (0/8); license + CI merge blockers;
key-order/reachability pass if Glenn authorizes internal graph.

## Glenn calls (consolidated, deduplicated)

1. **E4 music patch** — confirm shuffled table, patch F UMAPINFO + prior
   docs before bake (must-patch, above).
2. **Team G** — fresh go-ahead naming the flag-stopped step, or leave
   engine proof pending.
3. Physical stitch scope: E1-only 6 (recommended) vs expand E2 blast-door
   joins (80–84); Op1 Option A cluster prototype first; Option C secret
   physically present/gated vs fully virtual; tram vs intermission.
4. Corpse timer form: segment timer (B recommended) vs full-Op; timers
   180/300/420; toll×corpse-expiry waiver.
5. Director constants/caps/elites as playtest starting values; director
   in Power Fantasy on/off; default profile Extended vs Strict/Classic.
6. Key carry-over vs decoy doors (E4M2/E4M3): strip keys at seam /
   reset-exit bridges adopt-or-ban; boss-end maps termini vs bossaction now.
7. Tag renumber scheme per-former-map namespace as standing seam rule;
   proven key-order pass authorize or not.
8. Renderer priority M1 sky fix shape (campaign data vs SKYDEFS), M2/M3
   sprite work parallel to D5, M9 UI reconciliation, never-strip-unused
   bake policy confirm.
9. Hodges source set; default deck/bank per mode; mashup vs crossfade;
   Op5 reuse masking.
10. Bake lane in PR #11 isolated clone (H pack ready); next WAD SIGIL.WAD;
    license + CI (unchanged).

## Files
See [INDEX.md](INDEX.md) tree + [PROVENANCE-SOURCE-LOG.md](PROVENANCE-SOURCE-LOG.md)
per-file hashes. Evidence zip + PR #13 push recorded in Team I handoff
(race-aware head check first; aggregate docs/source only).
