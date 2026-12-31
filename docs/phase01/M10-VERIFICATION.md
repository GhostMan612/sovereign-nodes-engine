# M10 Verification — Sovereign Content (Phase 01)

**Date:** 14 Dec 2026 · **Code commit:** `6a99943` on
`feat/phase01-m0-kotlin-doom-scaffold` (draft PR #11, no CI, unmerged;
main `fef4d04` untouched)
**Authorization:** Glenn 14 Dec 2026 09:34 CST "Build M10: Sovereign
content next"; execution-risk flags at 09:35/09:36 covered by his
fresh go-aheads naming the step.
**Routing:** Codex Brain INDEX + `vault/game-engine/` nodes.
**Clean-room:** Sovereign roster is Glenn's original design
(13–14 Dec roster doc); ingestion shape is the concordance-bundle
contract shape. No Doom/Boom/MBF/ID24 source consulted. Synthetic
node data only; sealed living counted, never named; Mantle untouched.

## Built

- **`core/Sovereign.kt` (new):** `GenealogyGap` → demon table
  (3101–3108), provenance tiers, `NodeIngestion` concordance-shaped
  JSON parser (identifier kinds never merged, sealed counted and
  dropped before id/name read, URL-bearing bundles refused, 4 MiB /
  10k-node caps, unknown gap/tier/kind refuses the node counted,
  typed errors, fuzz-safe), `GenealogyState.directorBudget()`
  (tier-weighted per gap, sealed spends zero), `GenealogyDirector`
  (same budget/anchor/elite-surcharge machinery as campaign,
  deterministic seeded shuffle, Wardens placed unbudgeted),
  `SovereignChapterFixture` (deterministic synthetic arena from
  genealogy state, gap demons ring-placed, record under Archivist,
  Warden guarding east approach) + synthetic state fixture.
- **Roster behaviors** (`engine-ext/SovereignContent.kt` data +
  simulator execution, gated SOVEREIGN_EXTENDED): Graver burrowed
  non-solid until approached/damaged then emerges; Obituary Wailer
  periodic sonic wail (falloff damage + knockback, LOS-gated);
  Contract Breacher rotates projectile/charge timelines every
  175 tics; Twin Shade splits into two half-HP copies (data-driven,
  now strict-gated); Chainbreaker periodic straight charge +
  formation-break shove; Hollow Archivist enrages near guarded
  record, drops record pickup (3109) on death; Warden non-hostile
  non-killable with consent push aura (no damage); Trustbound
  leashed to parcel radius around spawn. Sniper elite graft
  completed (projectile speed ×3/2, hitscan accuracy up); other
  grafts were M3. Sovereign hash section `0x5010` only when
  Sovereign content in play.
- **Trophies** (`game/CampaignProgress.kt`): `CampaignPosition.trophies`,
  `recordNamedEliteKill()` finale/branch hook, `trophyCase()`
  chapter-select list (11 champions + 21 branch wardens, never hidden).
- **SNSV v5** (`game/SaveGame.kt`): trophies + per-thing Sovereign
  state; v1–v4 decode with defaults. Version assertions in
  Mbf21Test/Id24SimTest updated 4→5.
- **Audio:** Sovereign emergence/wail positional events.

## Verified

- Manual kotlinc (seeded embeddable; Gradle daemon IPC broken in VM
  sandbox) all modules main+test, classes on tmpfs (workspace EDQUOT
  churn from parallel work; regenerable gradle-home/dist, old
  m*-work, Freedoom extract deleted to relieve quota); JUnit
  Platform Console: **core 100, vanilla 33, ext 7, tools 5 =
  145/145 pass, 0 failed** (M9 was 132; +7 core SovereignTest,
  +6 ext behavior tests).
- **Gap spawns:** fixture places all 8 gap demons + record; planner
  deterministic, budget-capped, Warden unbudgeted.
- **Warden proof:** damage refused, aura pushes player, zero health
  change; sealed ingestion counted with name absent from state.
- **Strict inert:** VANILLA_STRICT fixture — no split, no emergence,
  no wail. Sovereign hash section absent without Sovereign content.
- **Freedoom 0.13.0 regression** (workspace-only, never committed):
  E1M1 campaign levelComplete health 79 kills 5/17 hash
  `c74e56cd…` **unchanged**, replay match, intermission 29%/12%/0%,
  save/load/continue `ea36b2c3…` match, CAMPAIGN_OK.
- **Fuzz:** 500 mutated + 200 random ingestion inputs — typed, no throws.
- Banned-symbol scan = 0 hits.

## Honest partials / approximations (labeled in code)

- Behavior numbers (wail radius/damage/cadence, emerge radius,
  breacher period, leash, aura push) are original tuning, not
  playtested; record pickup is health-shaped sustain for now.
- Trophy UI is data (`trophyCase()`), no chapter-select rendering yet;
  host must call `recordNamedEliteKill()` on elite death (no named
  elite entity spawned in-map yet — director graft + name hook only).
- Genealogy director not yet wired into Simulator triggers (planner
  + fixture proven; host integration is M11 shell work).
- Android uncompiled (no SDK); `./gradlew test` laptop/CI owed.
  No CI, PR #11 stays draft unmerged per standing rule.

## Risks / rollback

- Risk: ingestion schema is our concordance-shaped convention;
  real node exports may need field mapping (parser refuses unknown
  shapes counted, never crashes). Mitigation: schema in one file.
- Rollback: revert `6a99943`; M9 head `835ec53` prior verified.
  Saves: v5 files will not load on M9 code; v1–v4 load on M10.
