# Lane 02 — Physical stitch clusters beyond E1M3 + automap/secret masking

**Date:** 18 Dec 2026 · **Context:** UltraDooM PR #11 `18e2f4e`, suite 209/209,
anchor `5eefbb22`; physical stitch E1M1+E1M2+E1M3 merged/vista proven;
maximal physical stitch + vista locked (Ops design, 16 Dec). Isolated lane:
no main-clone edit, no payload, no git. Clean-room: census counts and seam
scores only, from `~/workspace/ultradoom-operations-full/ops01-08/`.

**Deliverables in this folder**

| File | What |
|---|---|
| `stitch_mask.py` | Reference prototype: masking decision logic + cluster planner + plan validator (stdlib Python, port-ready) |
| `plan_op1_op3.json` | Op1–Op3 census/seam input (counts only, no geometry) |
| `test_stitch_mask.py` | 18 synthetic tests, all passing (see §6) |
| `PLAN.md` | This spec: cluster extension, masking rules, engine patch sketch, gaps |

---

## 1. The problem masking solves

In a physically stitched lump, several former maps share one linedef array.
Vanilla automap reveal scope is *the whole lump*: a computer area map picked
up in E1M1 would grey-reveal E1M3 including its secret interiors; an authored
always-draw (`ML_MAPPED`, 0x0100) line in the next map draws from spawn;
looking through a vista window marks far-side lines as mapped; automap
zoom-to-fit bounds leak the unentered map's extent and direction as empty
space. Any one of these spoils secrets and the "seamless, unpreviewed" feel
the maximal-stitch lock depends on. Masking is therefore not polish — it is
a bake gate: **a cluster without origin-tagged masking does not ship.**

## 2. Cluster plan beyond E1M3 (planner output, validated)

Rules applied (maximal, hard breaks win): graft while seam score ≥ 70 and
cluster ≤ ~10,000 linedefs (assumed SIGIL subcluster cap, pending BLOCKMAP
measurement); never graft secret maps/secret seams/skip seams/bridge or
chapter breaks/Master/community branches; boss-death-exit maps are
singletons with virtual-out, and inbound graft to a boss arena is demoted
by default (D2, §7) so the arena is never vista/automap/sound-revealed.

```
CLUSTER      E1M1+E1M2+E1M3     2545 linedefs   (proven prototype)
VIRTUAL-ONLY E1M9                653             secret, never in a lump
CLUSTER      E1M4+E1M5          1655             <- first new cluster
CLUSTER      E1M6+E1M7          2310
SINGLETON    E1M8                333             boss-death exit
CLUSTER      E2M1+E2M2+E2M3+E2M4 4095
SINGLETON    E2M5               1353             secret host, both outs virtual
VIRTUAL-ONLY E2M9                166             secret
CLUSTER      E2M6+E2M7          2858
SINGLETON    E2M8                218             boss-death exit
CLUSTER      E3M1+E3M2           702
VALIDATION PASS
```

Notes that matter for the bake:

- **E1M4 is a double rejoin** (secret return E1M9→E1M4 and skip E1M3→E1M4,
  both virtual). Cluster B's entry checkpoint must be idempotent and the
  E1M9 snapshot must not clobber it; key reset fires on *both* entries.
  The skip seam keeps its sky-glimpse slit; the secret return gets no vista.
- **E2M5 alone is structural, not a demotion**: both its exits (secret,
  skip) are virtual, so there is nothing legal to graft it to. Same shape
  recurs at every secret host whose mainline continuation is the skip seam.
- **Boss singletons (E1M8, E2M8)** resolve an ambiguity in the Ops doc,
  which scores E1M7→E1M8 at 82/physical yet clusters E1M6+E1M7 only. This
  plan makes the demotion explicit and gated (D2) instead of accidental.
- Beyond Op3 the same planner consumes the existing Ops 4–30 seam tables
  (SIGIL pairs under the 10k cap, whole-Op Doom II clusters where budget
  allows). Converting those tables to planner JSON is mechanical; not done
  here (gap G4).

### Cluster geometry rules (bake-time)

1. Former maps keep authored orientation — never rotated or mirrored.
   Shelf-pack with ≥512 units of void between former maps; no shared
   vertices, no accidental adjacency; the seam corridor is the *only*
   connection. Packed span must fit the int16 coordinate range (validator
   checks this once atlas extents are filled in — currently inert, G1).
2. Tag renumber before graft: +1000 block per former map, seam machinery
   60000+, tag 0 stays 0, fan-out preserved (per Ops design; validator
   checks blocks cannot reach the seam range).
3. Seam corridor carries a sound-block line pair and honest REJECT across
   origins, or the first shot wakes the next map and breaks ambush grammar.
   Vista apertures are sound-blocked too.
4. Vista shows sky + landmark silhouette from connective geometry — never
   real far-side geometry in frame, never secret/Master/community content.
   If a real sightline is ever used, §3 R9 suppression is mandatory.
5. Per-origin sky and music crossfade at the threshold line; authored exit
   line goes inert in overlay, exit switch becomes the seam-door trigger.
6. Thinkers in unentered origins are dormant (perf + ambush integrity);
   they wake on threshold crossing, not on sound through the seam.

## 3. Automap/secret masking rules (the spec; `visible()` implements it)

Every linedef/sector/thing in a stitched lump carries an **origin tag**
(former-map id, or `SEAM:<a>><b>` for connective geometry) plus, where
applicable, secret tags derived at bake time: a sector with secret special
gets secret id `<origin>:<sector>`; a line with exactly one side in a secret
sector is its *boundary*; a line with both sides (or its only side) in the
secret sector is *interior*.

Reveal state (persisted in save): per-origin `UNENTERED|ACTIVE|VISITED`,
current origin, computer-map origins (a set), secrets entered/credited,
seams approached, per-line seen bits.

Decision precedence for drawing a line — first match wins:

| # | Rule | Effect |
|---|---|---|
| R1 | Origin `UNENTERED` | Hide. Beats always-draw flags, computer map from another origin, vista sightings. **The load-bearing rule.** |
| R2 | Seam geometry, threshold not yet approached | Hide (would announce the join early). Once approached: draw as connector. |
| R3 | Authored never-draw (`ML_DONTDRAW`) | Hide. |
| R4 | Secret interior, secret not entered | Hide — including against computer map (deliberate divergence from vanilla grey-reveal; Classic mode keeps vanilla per-map behaviour). |
| R5 | Secret boundary, secret not entered | Draw disguised as a plain one-sided wall *iff* seen or computer-mapped for that origin; never two-sided style. |
| R6 | Legitimately seen | Draw normally; authored secret-flag lines stay disguised until their secret is entered. |
| R7 | Computer area map | Grey-reveal **scoped to the origin it was picked up in**; no spill across a seam; R4/R5 already kept secrets out. |
| R8 | Authored always-draw, origin entered | Draw. (In an unentered origin R1 already hid it — that is the naive-merge leak.) |
| R9 | Seen only through a vista | Hide. `mark_seen(via=vista)` never sets the mapped bit for far-side or secret-interior lines. |

Plus three system rules:

- **Bounds from revealed lines only.** Automap zoom/pan extent is computed
  from lines that pass `visible()`, never from lump bounds — otherwise the
  unentered map's size/direction leaks as empty space.
- **Secret credit once.** Entering a secret sector unmasks its interior and
  normalises its boundary; credit fires exactly once toward the Operation
  denominator (Op1 /30 etc.).
- **Monotone snapshot merge.** Backtrack/death snapshot restore unions
  reveal state: never un-reveals visited geometry, never reveals an origin
  the snapshot had not entered. Reveal knowledge only grows within a run.
- Things on the automap exist only under IDDT-2 and stay origin/secret
  masked; IDDT itself is a dev cheat that taints the run and is rejected
  by the validator in a release profile.

## 4. Validator gates (`validate_plan()`)

A plan fails bake if any of: masking profile incomplete (origin tags,
computer-map scoping, vista suppression, secret-interior masking,
revealed-only bounds, dormant unentered thinkers); IDDT in release; secret
map physically in a cluster; boss-exit map grafted; cluster over the 10k
assumed cap; packed span over int16 range; tag blocks reaching seam range;
a map dropped/duplicated vs the Operation roster; a grafted seam whose
verdict is virtual; vista on a secret/Master/community seam or targeting
secret content; physical seam without sound-block pair or honest REJECT;
any seam without key reset, destination checkpoint, or with a director
spawn inside it.

## 5. Engine patch sketch (for the integrator; no clone touched here)

Port `stitch_mask.py` semantics, not its syntax. Three touch points:

```kotlin
// 1. Bake/load: origin + secret tags ride alongside the merged lump.
//    Line/Sector/Thing gain originId; lines gain boundsSecret/secretInterior.
data class OriginTag(val origin: String, val boundsSecret: String?,
                     val secretInterior: String?)

// 2. Automap draw loop: replace the vanilla mapped/always-draw test with
//    the R1-R9 precedence; bounds computed from drawn lines only.
//    Sightline marking: if the sighting ray crossed a vista aperture,
//    record seenViaVista, never mapped.
//    Computer-map pickup: state.computerMapOrigins += currentOrigin.

// 3. Save (SNSV bump): origin states, computer-map origins, secrets
//    entered/credited, seams approached, per-line seen bitset
//    (vista marks excluded by construction).
```

Acceptance tests to add engine-side: automap at cluster spawn draws zero
lines from unentered origins; computer map in map A reveals nothing in
map B; staring through every vista maps nothing far-side; secret interior
invisible until entry, boundary disguised, credit once; backtrack restore
never un-reveals; Classic mode automap byte-identical to today (masking is
campaign-layer only, playsim hashes untouched — cosmetic proof as with
audio/eyes).

## 6. Test evidence

```
$ python3 stitch_mask.py plan_op1_op3.json   -> clusters above, VALIDATION PASS
$ python3 -m unittest test_stitch_mask -v    -> Ran 18 tests, OK
```

Coverage: R1–R9 each exercised; computer-map non-spill; vista non-mapping
(incl. after later entry); secret interior vs computer map; boundary
disguise → normalise; bounds extent-leak; seam connector gating; IDDT
thing masking; monotone merge; planner output for Op1–Op3 incl. proven
E1M1–E1M3 = 2,545; validator negatives (secret in cluster, vista on secret
seam, missing mask profile, dropped map, budget/score demotion).
All geometry in tests is synthetic; no authored data.

## 7. Glenn calls (decisions, not blockers for the prototype)

- **D1. Computer-map secret divergence (R4):** secret interiors stay hidden
  even with a computer map. Recommended yes — otherwise one pickup spoils
  every secret in the cluster. Classic mode unaffected either way.
- **D2. Boss-arena inbound graft:** default demoted to virtual chamber
  (arena unrevealed until entry). Maximal alternative grafts E1M7→E1M8 /
  E2M7→E2M8 once sound/automap/vista audits pass on the real bake.
- **D3. Death restarts Operation — automap memory:** default reset to Op
  entry state (map is the character's, knowledge is the player's).
  Alternative: keep revealed geometry across the restart.
- **D4. Co-op reveal:** default shared entered-origins, per-player
  computer-map scope. Untested either way; no co-op in current build.
- **D5. IDDT taint:** dev-only, taints run/achievements, absent in release
  profile. Alternative: keep as a sanctioned cheat with taint only.
- **D6. Vista form:** dummy sky/silhouette in connective geometry
  (recommended) vs real far-side sightline under R9 suppression.

## 8. Gaps / honest limits

- **G1. Atlas extents missing.** Planner JSON has linedef/sector census but
  no per-map width/height, so the int16 packed-span gate is inert and
  shelf-packing is unspecified per cluster. Needs seam-atlas measurement
  (laptop, official WADs) or Freedoom stand-ins on the VM.
- **G2. Caps are assumed.** 10k linedef cluster cap and score floor 70 come
  from the Ops design, pending BLOCKMAP/REJECT/visplane/sound-wake
  measurement on a real graft beyond E1M3 (E1M4+E1M5 is the cheapest next
  proof: 1,655 lines).
- **G3. Secret-tag edge cases.** A line bounding *two* secret sectors, a
  secret entered by teleport without crossing its boundary, nested secrets,
  and authored secret-flag lines bounding no secret sector are handled by
  rule R5/R6 as written but need a bake-time audit count before trusting
  the single-`bounds_secret` tag; two-secret boundaries may need a tag set.
- **G4. Ops 4–30 not yet planner JSON.** Seam tables exist in the Ops docs;
  transcription + validation is mechanical follow-up, incl. SIGIL pair
  clusters and Master/community hard breaks.
- **G5. Prototype ≠ engine.** Nothing here is wired into PR #11; suite
  209/209 and anchor `5eefbb22` are untouched by construction (isolated
  folder, no clone edit). Kotlin port + Freedoom cluster proof + device
  automap readability at HD are the integration legs.
- **G6. Computer-map placement census unknown.** Which former maps contain
  a computer area map (and thus where R7 scoping is felt) was not in the
  census pulled for this lane; masking is correct regardless, feel-tuning
  is not yet possible.
