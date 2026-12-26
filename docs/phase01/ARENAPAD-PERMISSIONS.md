# ArenaPad permissions matrix — community pads, txt gate

Round7 lane08. Personal private build only. This document records
names, ids, and permission *states* only — no community WAD payload,
no author-txt content, and no txt hash is recorded here or anywhere
in git. A hash exists only as bake output on the bake machine and in
the personal pack manifest.

## The four catalogue pads (as shipped, `ALL_ARENA_PADS`)

| padId | Host | Arena | Plaque author / year | Source name | Permission | txtSha256 in catalogue |
|---|---|---|---|---|---|---|
| `dwango5-map01` | MAP01 | DWANGO5_MAP01 | Various / DWANGO team, 1995 | DWANGO5.WAD | PERSONAL_ONLY | null (not captured) |
| `gothicdm-arena` | PLUTONIA_MAP24 | GOTHICDM_MAP05 | Anthony Czerwonka (Adelusion) / GothicDM team, 1997 | GOTHICDM.WAD | PERSONAL_ONLY | null (not captured) |
| `brit11-map01` | TNT_MAP11 | BRIT11_MAP01 | Danny Lancashire (DemonSlayer) / British Doom League, 1997 | BRIT11.WAD | PERSONAL_ONLY | null (not captured) |
| `greenwar2-map09` | LEGACY_MAP05 | GREENWAR2_MAP09 | Jason Root (Hellbent) / Team Hellbent, 2009 | Greenwar II (exact filename unverified in-lane) | PERSONAL_ONLY | null (not captured) |

Every pad is **gate-denied today**, for every build kind, until its
verbatim author txt is captured and hashed bake-side (below). Host
and arena choices (incl. GothicDM MAP05 on Plutonia MAP24) do not
open the gate; neither does a hash remembered in the catalogue.

## Permission × build matrix (`permissionGate`, extractsMap = true)

Extraction/reuse is what a pad does, so the distributable column is
the extraction verdict. "Whole, unmodified" distribution is not a
build path this engine ships; those cells are recorded so a future
permission upgrade is never misread as extraction permission.

| Permission | PERSONAL bake (txt captured+hashed) | DISTRIBUTABLE, extracts map | DISTRIBUTABLE, whole/unmodified (not shipped) |
|---|---|---|---|
| UNKNOWN | pass* | **deny** | **deny** |
| PERSONAL_ONLY (all 4 pads) | pass* | **deny** | **deny** |
| DISTRIBUTE_UNMODIFIED_WITH_TXT | pass* | **deny** | pass |
| CC_BY_NC_ND | pass* | **deny** | pass (non-commercial, credit) |
| REUSE_WITH_CREDIT | pass* | pass | pass |

\* Personal pass additionally requires, all fail-closed: complete
plaque, chosen arena (no `_TBD`), and the verbatim author txt
physically present at bake, captured + hashed, and copied verbatim
into the pack as `pad-<padId>.txt` (role `pad-txt`). Without captured
txt evidence the personal bake denies too. A captured hash is
evidence the txt ships with credit — it is **not** reuse permission,
and it never upgrades a pad's permission row.

No pad's permission may be upgraded from inference, reputation, or
txt presence. An upgrade requires the permission text itself (in the
verbatim txt captured at bake, or an explicit author grant) read by
Glenn and recorded as a decision; the txt bulk still never enters
git — only the resulting permission state and, at bake, its hash.

## Capture procedure (bake machine only, Glenn's release zips)

```sh
scripts/bake-pack.sh <iwad> [pwads...] \
  --pads dwango5-map01,gothicdm-arena \
  --pad-txt dwango5-map01=<path to verbatim author txt> \
  --pad-txt gothicdm-arena=<path to verbatim author txt>
```

The gate (`tools-wad arenapad-gate personal`) reads and hashes the
exact bytes, prints hash/name/size evidence lines only, and
`bake-pack.sh` copies the file verbatim into the personal pack and
re-verifies the copy against the gate hash (pre-copy and post-copy).
Txt content is never printed, logged, or committed. This is a
bake-time operator input, not a runtime BYO/import path: the shipped
app boots straight from the baked pack, no picker.

## Fail-closed denials (bake gate and pack load agree)

Bake (`arenaPadBakeDenials` + `capturePadTxt`):

- declared pad with no captured txt, unknown pad id, duplicate
  declaration, duplicate evidence, evidence for an undeclared pad;
- the same txt hash claimed for two different pads (swapped/shared
  `--pad-txt` arms neither);
- malformed evidence: bad pad id, non-basename / hidden / control-
  character txt filename, non-`.txt`, non-lowercase-hex hash,
  empty or > 1 MiB size, mismatch with a catalogue-pinned hash;
- captured bytes empty, whitespace-only, oversize, or NUL-bearing
  (binary, UTF-16, or a renamed WAD — supply the original verbatim
  txt, never a converted one);
- permission verdict per the matrix above; unchosen (`_TBD`) arena.
- `bake-pack.sh`: duplicate `--pads`, empty pad-id list elements,
  `--pad-txt` without/with undeclared pad, duplicate `--pad-txt`,
  gate-to-copy hash drift — all abort before/without copying.

Pack load (`PackManifest.validate` + `PackLoader.load`) mirrors the
gate so a hand-assembled pack cannot bypass it: `pad-txt` files must
be `pad-<catalogue padId>.txt`, one per pad, no two pads sharing a
txt hash, manifest hash exact, and the same byte-shape check
(empty/whitespace-only/oversize/NUL denies) before the txt is
surfaced in `padTxtAssets` for the plaque.

## Hard stops

- No community WAD or author-txt bulk in git, in a patch, or in a
  report — hashes/names/sizes only, and hashes only at bake/pack.
- Personal private only: never share the baked pack/APK, never sell,
  never strip plaque or txt credit.
- No permission upgrade without Glenn reading the permission text /
  author grant and recording the decision.
- No runtime BYO/import/SAF path is created by any of this.
