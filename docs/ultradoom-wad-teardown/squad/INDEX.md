# UltraDooM Squad Teardown — Index (Team I, Evidence/Docs)

16 Dec 2026. Teams A–H polled as they landed; **A, B, C, D, E, F, H landed,
G flag-stopped** (no engine proof — pending Glenn's go-ahead, see below).
Source for every measurement: `DOOM.WAD` Ultimate v1.9ud, 12,408,292 B,
MD5 `c4fe9fd920207691a9f493668e0a2083`, SHA-256
`6fdf361847b46228cfebd9f3af09cd844282ac75f3edbb61ca4cb27103ce2e7f`,
IWAD, 2,306 lumps, 36 maps E1–E4, held private at
`~/workspace/wad-vault-local/` (dir 700 / file 600, never git/shared).
Route B clean-room: aggregate statistics, names, sizes, hashes and original
docs/source only — no official geometry, layouts, coordinates, assets or
music payloads anywhere in this folder. Personal private build, baked-in,
no BYO/import/SAF. Director kept. D5/main untouched by this consolidation.

## ⚠️ Must-patch before bake — E4 music reuse is shuffled (Team E correction)

E4 has no `D_E4M*` lumps and reuse is **not** sequential `E4Mx → D_E1Mx`
as Team F's UMAPINFO drafts and prior teardown docs claim. Verified
assignment (Team E, `E-audio/map-music-mapping.csv`):

E4M1=`D_E3M4`, E4M2=`D_E3M2`, E4M3=`D_E3M3`, E4M4=`D_E1M5`, E4M5=`D_E2M7`,
E4M6=`D_E2M4`, E4M7=`D_E2M6`, E4M8=`D_E2M5`, E4M9=`D_E1M9`.

A sequential-E1 assumption plays the wrong track on 7 of 9 E4 maps.
Patch list before any bake: `F-id24-transfer/UMAPINFO.extended.txt` +
`UMAPINFO.strict.txt` (E4 music lines), F README/COMPAT-PROFILES/
TRANSFER-TABLE/VALIDATION-CHECKLIST wording, and prior
`../op1/OP1-CENSUS.md` / `../CONSOLIDATED-REPORT.md` sequential-E4 wording.
Glenn call: confirm patch + whether bake manifest carries Team E table
verbatim (recommended).

## Read order

1. [SQUAD-CONSOLIDATED.md](SQUAD-CONSOLIDATED.md) — numbers, per-team
   verdicts, verified/assumed/pending, consolidated Glenn calls.
2. [PROVENANCE-SOURCE-LOG.md](PROVENANCE-SOURCE-LOG.md) — source identity,
   Route B provenance, per-file bytes/SHA-256, forbidden-extension scan.
3. Team folders below.

## Teams

| Team | Folder | Files | Bytes | Verdict |
|---|---|---:|---:|---|
| A Geometry/Seams | `A-geometry-seams/` | 11 | 97,648 | COMPLETE [verified] |
| B Things/Economy/Director | `B-things-economy-director/` | 16 | 269,186 | COMPLETE [verified counts; tuning assumed] |
| C Specials/Triggers | `C-specials-triggers/` | 8 | 86,152 | COMPLETE [verified counts] |
| D Textures/Sprites | `D-textures-sprites/` | 21 | 474,946 | COMPLETE [verified; engine gaps listed] |
| E Audio | `E-audio/` | 12 | 81,565 | COMPLETE [verified; E4 correction above] |
| F ID24 Transfer | `F-id24-transfer/` | 16 | 70,001 | COMPLETE drafts [E4 music must-patch] |
| G Engine proof | — (no folder) | 0 | 0 | **FLAG-STOPPED — pending Glenn go-ahead; no engine proof claimed** |
| H Bake/Reassembly | `H-bake-reassembly/` | 14 | 63,851 | COMPLETE [pack verified on VM; laptop/device untested] |
| I Evidence/Docs | this folder root | 3 | — | This index + consolidated + provenance |

A–H subtotal before Team I files: **98 files, 1,143,349 B**.
Forbidden scan (Team I, 16 Dec): zero `.wad/.mus/.mp3/.ogg/.pdf/.png`
(also zero `.wav/.jpg/.zip`) in the squad tree.

### A — Geometry/Seams
`README.md`, `GEOMETRY-EVIDENCE.md`, `SEAM-ATLAS-VERIFIED-E1E4.md`,
`OP1-STITCH-FEASIBILITY.md`, `CHAMBER-ARCHETYPES.md`,
`geometry-per-map.csv` (36×60), `seam-measured-e1e4.csv`,
`op1-stitch-budgets.csv`, `geometry-summary.json`,
`geometry_measure.py`, `make_docs.py`.
Headline: 24/35 E1–E4 boundaries measured physical-feasible, 6 recommended
physical (E1 non-secret); Op1 merged 4,853 linedefs = 14.8% of signed
ceiling; BLOCKMAP is tightest budget.

### B — Things/Economy/Director
`REPORT.md`, `README.md`, `scripts/thing_census.py`, `scripts/verify.py`,
`data/01…10*.csv`, `data/summary.json`.
Headline: census cross-check 396 cells / 0 failures; escalation is
composition not count (Op1 558 monsters/29,570 HP → Op5 654/98,990 HP);
full-Operation corpse timer cannot work at proposed caps — segment timer
recommended.

### C — Specials/Triggers
`REPORT.md`, `specials_census.py`, `make_report.py`,
`per-map-specials.csv`, `linedef-special-census.csv`,
`sector-special-census.csv`, `global-linedef-specials.csv`, `summary.json`.
Headline: 2,088 special linedefs, 89 vanilla specials used, 1 unknown
(E2M7 special −1); tag renumber mandatory for any physical stitch
(Op1: 63 slots → 20 values, 13 colliding).

### D — Textures/Sprites
`D-TEXTURES-SPRITES.md`, `census_textures_sprites.py`, `verify.py`,
`summary.json`, lump/texture/flat/patch/sprite/usage CSVs.
Headline: 287 textures defined / 245 used / 0 used-undefined; 107 flats /
102 used; 764 sprite lumps; renderer gaps M1 sky wrong E2–E4, M2 no sprite
state animation, M3 500 invisible decorations. Engine cross-check at PR #11
head `4f35ef778bfe9649045a805ce97370c4ec375163` [Team D live check].

### E — Audio
`E-AUDIO-REPORT.md`, `audio_census.py`, `make_deck_and_manifest.py`,
`verify.py`, `summary.json`, audio/music/sfx/deck/manifest CSVs.
Headline: 291 audio entries / 168 unique names, 123 duplicates all
hash-identical; music 45 entries / 32 unique / 608,128 unique bytes;
SFX DS 122 entries / 67 unique; −1.5 dBTP chain specced; E4 shuffled
reuse correction above.

### F — ID24 Transfer
`README.md`, `UMAPINFO.extended.txt`, `UMAPINFO.strict.txt`,
`GAMECONF.json`, `SBARDEF.json`, `SKYDEFS.json`, `DEMOLOOP.json`,
`thing-mapping.csv` (54 ID24 things), `special-mapping.csv` (51 specials
2048–2098), `THING-SPECIAL-MAPPING.md`, `COMPAT-PROFILES.md`,
`TRANSFER-TABLE.md`, `VALIDATION-CHECKLIST.md`, `generate_drafts.py`,
`validate.py`, `MANIFEST.sha256`.
Headline: E1–E4 transfers clean as data, no ID24 thing/special placed in
transferred maps, reset exits rejected. **E4 music lines must-patch.**

### G — Engine proof
No folder, no deliverable. Flag-stopped; label **pending Glenn's
go-ahead**. Nothing in A–F/H claims engine/device proof in G's place:
H pack verification is VM file-level only, D renderer gaps are code-read
evidence, F drafts are un-baked.

### H — Bake/Reassembly
`README.md`, `HANDOFF-laptop-android.md`, `build_op1_pack.py`,
`verify_pack.py`, `pack-manifest.json`, `putback-proof.json`,
`verify-run.log`, `negative-tests.log`, `forbidden-scan.txt`,
`data/*.json` (5 original data files).
Headline: Op1 personal pack built in vault only (11 files, `OP1.WAD`
547,421 B / 71 lumps, packHash
`2507ac2c85a06f449775f658198456ddd93e4fca0da5d78d739335aa5ee36fc1`),
put-back byte-identical per lump, verifier exit 0, negative tests
fail-closed. Laptop bake + Android run untested.

## Prior teardown (parent folder)
`../INDEX.md`, `../CONSOLIDATED-REPORT.md`, `../OPERATIONS-MASTER-PLAN.md`,
`../census/`, `../grammar/`, `../seams/`, `../audio/`, `../op1/` — Freedoom
census, 196-map skeleton, grammar, assumed seam atlas (now measured for
E1–E4 by Team A), Op1 census. Sequential-E4 wording there is superseded
by Team E correction above.
