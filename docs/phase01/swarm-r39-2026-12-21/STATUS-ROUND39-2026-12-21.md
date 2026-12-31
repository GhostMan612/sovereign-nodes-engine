# UltraDooM / Sovereign Nodes Engine — Round 39 integration

Date: 2026-12-21 (CST). Base `00863af` (R38 head, draft
PR #11, JVM 813/813, Python 154/154, census GREEN 0 /
YELLOW-AIRLOCK 111 / RED 117, denials 767, clusters 85,
k=0, corpus 0/8 demo-sync PARKED not closed, D5 FULL
10823 parked, anchor `5eefbb22…`). Feat `6d40204`.
Lane01-dynamic only. E4 flag-excluded
`call_01a29a6be3e37358aab2a42952a1e0be` NOT covered by
this round, untouched, no clone made for it. Flagged
device lane `call_01a299bf1a2c7737998fe18feac2888b`
also untouched. No WAD/music/pack payload in git, no
BYO, no workflow edits, no DNA headers. GREEN
true-graft-only; airlock NOT GRAFTED, labelled. PR #11
merge remains Glenn's call — not merged.

## Lane01 — dynamic-sector final-4: spec + denying tests

Decision: a fail-closed dynamic proof is not safe to
implement in this lane; no conversion implemented.
The final-4 seams (DOOM2 MAP22>23, TNT MAP04>05,
MAP20>21, MAP26>27; all trigger units all-low,
headroom < 56, k=0) are aggregate-only in git — no
per-sector mover inventory exists to prove against.
Static lump facts currently carried discharge none of:
mover inventory (manual/tagged door, lift, crusher,
floor/ceiling, generalized Boom, close-stay kinds),
competing movers, neighbour-sector dynamics feeding
target heights, activation reachability/key gating,
latch-vs-timeout standable window at the trigger
point, or entry path. A Kotlin-only conversion would
also diverge from the census mirror (producer outside
git, schema /8 has no dynamic field). Synthesized
ceiling still never manufactures reachability; final-4
stay RED/host, airlock NOT GRAFTED, GREEN
true-graft-only. Dropping the host shortcut is Glenn's
design call.

Patch (4 files, +162/−32, applied verbatim from lane):

- `docs/phase01/AUTO-STITCH.md`: dynamic-sector section
  rewritten as a bounded proof contract — 5 obligations
  (mover inventory; no competing mover + acyclic
  neighbour proof; activation reachability; standable
  window/timing; entry path), any gap denies RED/host,
  conversion at best YELLOW-AIRLOCK/NOT GRAFTED, future
  implementation must land engine + producer + schema
  bump together and re-census before any k>0 claim.
- `SeamCorridor.kt`: headroom doc points at the bound;
  behaviour unchanged (comment only).
- `SeamAirlockCeilingTest.kt`: stale `48..55` comment
  fixed (minima below 56, not a band); `segmentedRoom`
  gains optional mover line; new test
  `dynamic mover shapes deny host fallback unproven` —
  manual door (special 1, back sector low48), locked
  door (special 26), tagged SR lift (special 62, tag 77
  on low sectors) all deny HOST_DRIVEN_FALLBACK, no
  corridor synthesized, denial cites
  never-reachability / never-GREEN-GRAFTED.
- `scripts/test_auto_stitch.py`: stale `48..55` comment
  fixed; dynamic-claim test extended — any
  spelling/value (`dynamic_sector_reachability_proven`
  True/56, `dynamic_headroom_at_trigger` 128,
  `mover_proven` "door") is an unknown schema-/8 field
  and fails closed.

## Census

Not re-measured (no producer/schema change). R38
schema/8 census stands: **GREEN 0 / YELLOW 0 /
YELLOW-AIRLOCK 111 / RED 117**, denials **767**,
clusters **85**, k=0. Final-4 stay RED/host.

## Tests (integrator-run)

- JVM full suite **814/814** (813 base + 1 new
  SeamAirlockCeilingTest; manual kotlinc 2.2.10
  embeddable + JDK 21 + JUnit console per module,
  `-Dsne.repoRoot` set: engine-core 741, engine-vanilla
  35, engine-ext 8, tools-wad 30, app-android no tests).
- Python **154/154** (scripts 53 + qa 43 +
  corpus-oracle 58; count unchanged, extended cases
  inside existing test).
- Census not re-measured; producer untouched.

## Open / Glenn calls

- PR #11 merge: Glenn's call, not merged.
- Final-4 conversion: funded dynamic proof
  (engine+producer+schema+re-census),
  authored-triggerability assumption, or permanent
  RED/host — Glenn design call, unchanged.
- E4 flag-excluded
  `call_01a29a6be3e37358aab2a42952a1e0be` untouched,
  needs Glenn's named go-ahead; device lane flag
  `call_01a299bf1a2c7737998fe18feac2888b` untouched;
  device airlock walk/HUD at R39 head owed, device
  UNTESTED R39 head.
- Corpus 0/8 demo-sync PARKED not closed, no DNA
  headers; D5 FULL 10823 parked; anchor `5eefbb22…`
  unchanged.
