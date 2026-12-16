# Team H — Bake / Reassembly (UltraDooM Op1)

2026-12-16. Personal pack only in `~/workspace/wad-vault-local/op1-pack/`
(dirs 700, files 600, never git/shared). This evidence folder holds
aggregate numbers, manifest, hashes, original data, and scripts only —
no WAD/audio/image payload (scan: `forbidden-scan.txt`).
No BYO/import/picker surface; content baked in, seamless transit.
D5/main clone untouched; no code clone was needed.
No APK claim: laptop bake task + device run are untested (see handoff).

## Source [verified]

`DOOM.WAD` Ultimate v1.9ud: 12,408,292 B, MD5
`c4fe9fd920207691a9f493668e0a2083`, SHA-256
`6fdf361847b46228cfebd9f3af09cd844282ac75f3edbb61ca4cb27103ce2e7f`,
IWAD, 2,306 lumps, 36 maps. Builder pins size+MD5+SHA-256 and aborts
before writing on any mismatch.

## Pack built [verified]

11 files, load order `DOOM.WAD` → `OP1.WAD` overlay:

| File | Bytes | Role |
|---|---:|---|
| DOOM.WAD | 12,408,292 | chapter.ultimate IWAD (hash-pinned copy) |
| OP1.WAD | 547,421 | reassembled Op1 overlay, 71 lumps |
| manifest.json | see pack-manifest.json | entries, per-lump hashes, packHash |
| manifest.sha256 | 80 | manifest sidecar |
| verify_pack.py | — | fail-closed verifier |
| HANDOFF.md | — | laptop/Android exact commands |
| data/*.json (5) | — | original sequence/seam/checkpoint/corpse/director |

`packHash` (SHA-256 of canonical manifest body): see `verify-run.log` /
`putback-proof.json` — the value there is authoritative for this build.

OP1.WAD = 6 maps in sequence order E1M1→E1M2→E1M3→E1M9→E1M4→E1M5,
each marker + canonical 10 lumps (THINGS…BLOCKMAP) put back verbatim
from source, plus 5 original data lumps `OP1SEQ/SEAMTRN/CHKPT/CORPSE/
DIRECTOR` byte-identical to `data/*.json`.

Op1 totals [verified vs teardown census]: 894 sectors, 4,853 linedefs,
1,569 things, 30 secrets, hard 558 monsters / 29,570 HP, placed health
2,464. Per-map aggregates in `data/op1-sequence.json` and manifest.

## Put-back proof [verified, aggregate only]

`verify_pack.py` against the pack on disk (`verify-run.log`, exit 0):
manifest sidecar + packHash, every entry size/SHA-256, no extra/missing
files, 600/700 perms, IWAD 2,306 lumps/36 maps, OP1.WAD 71 lumps with
canonical lump order, record-size divisibility, per-lump SHA-256 equal
to source-lump hashes in manifest (byte-identical put-back), record
counts equal census aggregates, data lumps equal data files, merged
load (IWAD + overlay, later wins) resolves 36 maps with Op1 overlay
winning its 6, music lumps `D_E1M1…D_E1M9` present, branch walks:
normal E1M1→E1M2→E1M3→E1M4→E1M5 (secret skipped), secret
E1M1→E1M2→E1M3→E1M9→E1M4→E1M5 (rejoin).

Negative tests (`negative-tests.log`, all exit 1, run on a vault-local
copy then deleted): corrupted data byte, extra file, 644 permission,
missing data file. Fail-closed confirmed.

Not proven: engine/APK load on device (no bake task in PR #11 yet;
seam prototype `4f35ef7` per brief, prototype run log shows E1M1→E1M2
chamber transit with preload at progress 0.5047 — data adopts 0.5).

## Wired transit data [original]

- `data/op1-sequence.json` — 6 nodes, roles, music lump names, exits
  (E1M3 normal→E1M4 / secret→E1M9, E1M9→E1M4 rejoin, E1M5→E1M6
  operation boundary), census aggregates.
- `data/seam-transit.json` — 8 transits: OP1-ENTRY airlock, B001 83 /
  B002 87 / B005 87 / B006 82 physical-candidate blast-door, B003 77
  drop-shaft + B004 70 elevator virtual hard-fail (secret), B003N normal
  skip. Runtime ships virtual chamber until TD-04 physical stitch is
  measured; seamless either way. Carry health/armor/weapons/ammo/
  backpack, keys reset per map, toll only at operation boundary (B006),
  stream preload 0.5, checkpoint on destination entry, no director
  spawn in chamber, music crossfade.
- `data/checkpoint.json` — operation-entry snapshot (death restart) +
  per-seam snapshot, field list, packHash binding (mismatch warns,
  never silently loads), E1M9 snapshot must not clobber E1M4 rejoin.
- `data/corpse.json` — keys never drop, one corpse, second death
  overwrites, respawn-issue/permadeath no corpse, timers 180/300/420s
  **[assumed proposal, Glenn call]**, E1M9 re-entry reachability noted
  (7,720 hard HP vs 226 placed health).
- `data/director.json` — kept, Classic off, natural anchors only
  (never LOS/<192u/chamber/key tile), Doom I era pool, per-map placed
  hard HP/health + ratio, wave HP cap 25% of placed hard HP and alive
  caps 10→16 (hitscan ≤⅓) **[assumed, grammar DW-06; retune on
  telemetry]**. E1M1 ratio 9.18, E1M9 34.16, E1M5 13.37 HP/health.

## Handoff

`HANDOFF-laptop-android.md` — private transfer, laptop verify commands,
bake wiring work order (`SOVEREIGN_PERSONAL_PACK_DIR`, fail-closed
`verifyPersonalPack`, clean `git status`), Android `adb install`/launch
+ acceptance walk, brother handoff. All laptop/device steps untested.

## Glenn calls

1. Corpse timers 180/300/420 and director caps (25% wave HP, alive
   10→16) — assumed tuning, confirm or retune.
2. Physical stitch (B001/B002/B005) vs ship virtual chambers — TD-04
   measurement decides; data already carries both verdict + chamber.
3. Bake task implementation lane in PR #11 (isolated clone) — pack is
   ready to consume; nothing here touches D5/main.
