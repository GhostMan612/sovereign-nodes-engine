# UltraDooM Master Plan 06 — Director, Elites, Roster, and NG+

**Date:** 15 Dec 2026
**Status:** Blueprint for Glenn's review. No clone edits, no WAD/music files
touched or included.
**Companions:** `01-vision-two-flavors.md`,
`02-bake-pipeline-repo-drive.md`, `07-dynamic-music-hodges.md`,
`08-level-generation-swarm.md`, `09-sovereign-nodes-phase2.md`
**Sources read:** `01-vision-two-flavors.md`,
`02-bake-pipeline-repo-drive.md` (boundaries),
`enemy-redesign-id24-roster-2026-12-14.md`,
`sovereign-doom-work-orders-dynamic-music-2026-12-15.md` (WO-05),
Doom-engine topic memory through D5 round 27 / PR #11 head `36a436c`.

Claim labels: **verified** = checked in a source above, **assumed** = design
proposal in this blueprint, **untested** = needs a laptop/device playtest.
Nothing here claims the director is tuned or that named elites spawn in-map
today — verified state is a director prototype (M3: VANILLA_STRICT inert,
Continuous wave + elite graft, replay-identical) with the named-elite entity
and feel pass still open (WO-05).

---

## 1. What the director is for

The director is an engine-core, profile-gated system (verified: spec
Amendment 5) with one job in UltraDooM: make a *continuous* run through
1993–2024 maps feel like one escalating war instead of eleven pistol-start
episodes stapled together. The maps were balanced for a fresh start with a
pistol; a Continuous player arrives with a BFG, 600 cells, and knowledge.
The director spends a **budget** at pre-authored **anchors** to restore
pressure — extra waves, promoted elites, era-appropriate reinforcements —
without ever editing an id map lump, blocking an exit, or touching the
vanilla playsim.

Same machinery, second job: in Sovereign Nodes (doc 09) genealogy state
spends the budget instead of chapter position. One budget/anchor/determinism
core, two spenders. That reuse is why the director lives in `engine-core`,
not in campaign code.

### 1.1 Where it runs, where it must not

| Mode / profile | Director | Why |
|---|---|---|
| `VANILLA_STRICT` (any mode) | **Provably inert** | D5 demo-sync proof (doc 04). Inertness is a test, not a setting: strict runs must hash-identical with director code present vs. absent. |
| Classic | Off | Pistol-start chapters, original balance, no director (verified, locked 14 Dec). |
| Continuous | **On, default** | Carryover + transition toll + director (verified). Hell Escalates ON by default in Continuous (verified, Glenn 14 Dec). |
| Power Fantasy | Off | Carry everything, no toll, no director (verified). The parade stays a parade. |
| NG+ (Continuous base) | On, harder curve | §7. NG+ is a Continuous variant, never a Classic variant — pistol-start and carry-back weapons contradict each other. |

Director state is part of the save/demo header (seed, director version,
budget ledger, elite/trophy flags). A replay with a different director
version must refuse or warn, never silently diverge.

## 2. Budget model

### 2.1 Points, not bodies

Every monster definition carries a **director cost** (assumed scale, tuned
in the WO-05 feel pass; relative order is the design, absolute numbers are
starting points):

| Tier | Examples (era permitting) | Cost |
|---|---|---|
| Fodder | Zombieman, Shotgun Guy, Imp | 1–2 |
| Rusher / skirmisher | Demon, Spectre, Lost Soul, Ghoul | 3–4 |
| Gunner | Chaingunner, Shocktrooper, Hell Knight | 5–7 |
| Artillery / area-denial | Cacodemon, Arachnotron, Revenant, Banshee | 6–9 |
| Tank / summoner | Baron, Mancubus, Pain Elemental, Mindweaver | 10–14 |
| Boss-lite | Arch-vile, Vassago, Tyrant | 18–25 |
| Elite promotion | any of the above + graft (§5) | ×2.5 base, min +6 |
| Named elite | §6 | reserved, off-budget (see §6.2) |

Composition is by **role tags** (`fodder, rusher, skirmisher, gunner,
artillery, tank, summoner, area-denial, boss` — verified taxonomy), so the
director builds fights, not piles: a wave is a role recipe (e.g.
`2×rusher + 1×gunner + fodder screen`) filled from the chapter pool (§4),
never a random species dump.

### 2.2 Where budget comes from

Per-map allowance, computed at map load (assumed formula; coefficients are
tuning knobs with defaults, stored in campaign data, not code):

```
allowance = base(chapter, mapIndex)          # escalation curve, §2.3
          × skillFactor                        # 0.6 / 0.85 / 1.0 / 1.25 / 1.5
          × carryoverFactor(playerArsenal)     # rich arsenal → more pressure
          + detourCredit                       # Master-branch accounting, §2.4
          − mercyDiscount                      # §3.3, capped, never negative
```

- **carryoverFactor** reads weapons owned + ammo fractions at map entry.
  Pistol-only entry ≈ 0.7 (director mostly watches); full arsenal with
  deep cells/rockets ≈ 1.3. This is the core Continuous fix: the better
  equipped you arrive, the harder Hell pushes back — within caps (§3.2) so
  it never reads as punishment for playing well.
- **Counter-composition** (verified design): cell hoarders meet
  Cacodemon/Ghoul swarms, rocket stockpiles meet close rushers, BFG
  campers meet spread formations and Bulwarks. Counter-picks are capped at
  ~1/3 of any wave (assumed) — flavor, not a hard counter to the player's
  build.
- Unspent budget does **not** bank across maps at full value: 25% carries
  as "Hell remembers," the rest decays (assumed). Full banking turns one
  quiet map into an unfair ambush two maps later; zero banking makes
  speedrunning the director free.

### 2.3 Escalation curve

Chapter base rises across the locked order E1→E2→E3→E4→SIGIL→SIGIL II→
Doom II→NRFTL→Plutonia→TNT→Legacy of Rust, with intra-chapter shape:
opener maps light (re-orient), mid maps standard, finale map heavy plus
the named elite (§6). Plutonia/TNT bases assume their authored brutality —
director allowance there is *lower* per map than Doom II despite later
position, because the maps already spend the player's resources; Hell
Escalates (§4) adds *variety* there, not raw volume. Legacy of Rust gets
the full ID24 pool canonically and the highest base.

### 2.4 Master-branch detours

Director budget accounts for detours (verified): entering a hidden Master
branch pauses the host map's ledger; the branch has its own allowance and
its named elite; exiting back to the next campaign map grants a small
detour credit to the *player* (the branch rewards ammo/health/early
weapons, skipping never punishes — verified placement rule), expressed as
a one-map mercy discount so the reward isn't immediately taxed away by
reinforcements. Branch completion also feeds trophy tracking (§6.3).

## 3. Anchors — where budget may be spent

### 3.1 Anchor overlay data, maps unedited

Anchors are campaign overlay data keyed by map lump + coordinates, the
same pattern as secret-exit branch overlays (verified: id maps unedited).
Each anchor record (assumed schema):

```
{ map: "E1M5", x, y, z?, facing, roles: [rusher, gunner],
  trigger: onEnterSector | onKeyPickup | onWaveCleared | timed,
  telegraph: teleportFog | doorOpen | none, maxConcurrent, cooldownTics }
```

Authoring rule: anchors are placed by hand (or, for generated levels,
emitted by the generator and validated — doc 08) in spaces the map already
uses for fights: arena edges, side doors, teleport closets the map itself
implies. Never in the start room before the player has a weapon beyond
what the map gives, never on a key, switch, exit pad, or secret trigger.

### 3.2 Hard fairness caps (never tunable away)

1. **No spawn in direct sight** unless telegraphed (teleport fog + sound,
   ≥1 s before the monster can act). Untelegraphed spawns must be out of
   LOS and ≥256 units away (assumed distances, feel-pass tuned).
2. **Concurrency cap** per anchor and per map (assumed: ≤12 director
   monsters alive at once on skill 3, scaled by skill). Budget waits;
   it does not flood.
3. **Exits and keys are never director-gated.** Budget caps never block
   exits (verified WO-05 acceptance). If the player beelines the exit,
   unspent budget decays per §2.2 — the director loses that map, fairly.
4. **No director spawns during** intermission, death, or the first
   3 seconds after a save load (assumed) — no cheap deaths from state
   transitions.
5. **Era pools are absolute** (§4). No Arch-vile in E1 because the budget
   was flush.

### 3.3 Mercy and pressure valves

- **Mercy:** player HP < 30 or deaths ≥2 on the same map → allowance
  discount up to 40%, elite promotions suspended for that map (named
  elite still spawns; it is a trophy, not a tax). Mercy is silent — no UI
  announcing the game went easy.
- **Pressure:** no damage taken across two consecutive waves, or kill
  rate far above chapter baseline → next wave draws a promotion (§5)
  before it draws more bodies. Elites before volume: one memorable fight
  beats six more Imps.
- Both valves read only sim events and are replay-deterministic (§8).

## 4. Era pools and Hell Escalates

Verified pools (roster doc), restated as director law:

| Chapters | Pool |
|---|---|
| E1–E4, SIGIL, SIGIL II | Doom I roster only |
| Doom II, NRFTL | Full Doom II roster |
| Plutonia, TNT | Doom II roster; **+ Ghoul/Banshee/Shocktrooper if Hell Escalates** |
| Legacy of Rust | Full ID24 roster canonical (Ghoul, Banshee, Shocktrooper, Mindweaver, Vassago, Tyrant) |
| Master branches | Host chapter's pool; branch named elite may break era by one tier (assumed — the branch is a trophy room, a Tyrant in a TNT branch is a feature) |
| Sovereign chapters | Sovereign roster + elites; Doom roster as "legacy demons" where fiction wants (doc 09) |

Hell Escalates: ON by default in Continuous, off in Classic by design
(verified). It is a player-visible setting with three states (assumed):
Off / On (Plutonia+TNT) / Everywhere-after-Doom-II for players who want
Ghouls in NRFTL too. Default stays Glenn's locked On.

## 5. Elites — promotion, not new species

Elite = definition variant generated from a base monster (verified):
+50–100% HP, faster move/attack, ID24 palette-translation tint readable
at a glance, larger director cost, **one behavior graft**:

| Graft | Behavior | Read |
|---|---|---|
| Frenzied | Pain chance ≈ 0, charges | Red tint, faster gait |
| Volatile | Banshee-style death explosion | Pulsing tint; back away on kill |
| Summoner | Periodic Lost Soul/Ghoul spawn, capped alive | Orbiting tint; kill it first |
| Bulwark | Frontal damage reduction, flank it | Pale/armored tint |
| Sniper | Projectile speed/accuracy up, slower fire | Dark tint, deliberate cadence |

Rules (assumed, feel-pass tuned):

- One graft per elite in a first run; **NG+2 and beyond may stack two**
  (§7), never the same graft twice, never Volatile+Summoner (death
  explosion plus adds reads as noise).
- Tint + nameplate-on-aim (assumed UI: brief elite name/graft label when
  crosshair rests on it) so the player learns the language. No health
  bars in Classic-shaped HUDs; the tint is the signal.
- Elites drop a small guaranteed reward (health/armor/ammo matched to
  what the fight cost) — promotion is a contract: harder fight, paid.
- Elite frequency is budget-driven (§2.1 cost), with a per-map cap
  (assumed ≤3 promoted elites on skill 3 outside finales) so elites stay
  events, not wallpaper.

## 6. Named elites — every finale, every branch

Glenn's locked call (verified 14 Dec): named elites in **every chapter
finale and every Master branch**, trophy-tracked. That is 11 chapter
finales + 21 Master branches = **32 named elites** in a full campaign.

### 6.1 Definition shape

A named elite is a fixed registry definition, not a random promotion:
base species + graft(s) + stat block + tint + name + one-line epitaph
shown at intermission ("The Warden of Nessus — slain"). Names are
**original to this project** (see §9 legal) — evocative titles, never id
character names. Proposed finale roster for Glenn's approval (assumed;
names/bases are proposals, the slot structure is the design):

| Finale | Proposed name | Base + graft (era-legal) |
|---|---|---|
| E1 | The Hangar Confessor | Baron + Bulwark |
| E2 | The Deimos Bellringer | Baron + Frenzied |
| E3 | The Spider's Chaplain | Spiderdemon escort: Cacodemon + Summoner (boss itself unpromoted) |
| E4 | The Thy Flesh Accountant | Cyberdemon escort: Baron + Sniper |
| SIGIL | The Baphomet Auditor | Baron + Volatile |
| SIGIL II | The Second Signature | Baron + Summoner |
| Doom II | The Icon's Doorman | Arch-vile + Bulwark (Icon fight itself untouched) |
| NRFTL | The Tenant Below | Arch-vile + Frenzied |
| Plutonia | The Gatekeeper's Widow | Arch-vile + Sniper |
| TNT | The Evilution Foreman | Arch-vile + Summoner |
| Legacy of Rust | The Vassago King | Vassago + Frenzied (Tyrant escort) |

Master-branch named elites follow a naming formula rather than 21 fixed
inventions here: `The <BranchTheme> <Title>` authored per branch during
the WO-05 pass with Glenn curating names (assumed process), base species
one tier above host-chapter norm, graft chosen to teach or test the
branch's own gimmick (a crusher branch gets a Bulwark you must lure; a
dark branch gets a Sniper you hear first).

### 6.2 Spawn guarantee

Named elites are **reserved, off-budget**: they spawn at their authored
finale/branch anchor regardless of allowance, mercy, or speedrun pace.
The director may not spend them, skip them, or substitute a promotion.
If the player exits without killing one (where the map allows), the
trophy records "escaped," not "slain" — and chapter select shows it,
inviting the rematch. Boss-fight finales (E3/E4/Doom II) place the named
elite as escort/herald so the authored boss encounter is never altered.

### 6.3 Trophy tracking

Per-profile trophy ledger (assumed schema): 32 slots, state
unseen / escaped / slain, NG+ tier of first kill, chapter-select display,
intermission name drop on kill. Trophies persist across NG+ cycles and
survive APK updates (same saves namespace rule as doc 01). Trophy data is
original project data — it may live in repo-side schema and in any flavor.

## 7. NG+ — the weapons come home

Verified lock: NG+ flamethrower and Calamity Blade carry back to E1
(Glenn, 14 Dec). Design around that fact:

- **Unlock:** finishing Legacy of Rust in Continuous unlocks NG+ for the
  profile. NG+ starts at E1 with flamethrower + Calamity Blade owned,
  fuel at a capped starting reserve (assumed: 50% tank), all other
  weapons re-earned normally. Trophy ledger and chapter select persist.
- **Fuel economy is the balance lever.** Flamethrower fuel drops are
  director-controlled in early chapters (elite drops, §5, are the main
  source) so the weapon is a spice in E1–E2 and a staple by Doom II.
  Calamity Blade needs no ammo; its cost is melee range, and the
  director answers with rushers/Volatiles that punish standing close.
- **Director curve NG+:** allowance ×1.35, elite cap +1 per map, named
  elites gain +50% HP and (NG+2+) a second graft. Era pools unchanged —
  NG+ E1 is still Doom I monsters, just promoted and angry. Hell
  Escalates setting carries over.
- **NG+ tiers:** NG+1, NG+2, … each completion increments; allowance
  scaling asymptotes (assumed cap ×1.8) so the game stays beatable;
  trophy slots record highest tier slain. No stat inflation on the
  player — power fantasy comes from the arsenal, pressure from the
  director.
- **Save compatibility:** NG+ tier, fuel, and director version in the
  SNSV extension blob (verified: versioned saves with extension blobs);
  a pre-NG+ save loads as tier 0, never corrupted by the new fields.

## 8. Determinism contract

- Director decisions consume a **separate seeded RNG stream**; the
  vanilla RNG sequence is never perturbed (this is what keeps
  VANILLA_STRICT inertness provable and D5 uncontaminated).
- Every spawn/promotion is a sim event at a tic boundary; replaying the
  ticcmd stream + header seed reproduces the run bit-identically
  (verified for the M3 prototype; must hold for the full system).
- Music intensity (doc 07) *reads* director/sim events; it never feeds
  back. Audio on/off hash-identical, per M5/M6 cosmetic proof pattern.
- Local-only tuning telemetry (assumed): per-map budget spent, waves,
  deaths, mercy triggers, elite kills — stored app-private for Glenn's
  feel pass, no network, exportable as a file Glenn chooses to share.

## 9. Legal shape — personal bake vs. original public

- **Director/elite/trophy definitions are original project data** (names,
  costs, grafts, anchors-as-coordinates) and may live in the repo and in
  any flavor. Anchor coordinates reference map geometry but contain none
  of it; they are useless without Glenn's baked WADs and ship only with
  the campaign data that needs them.
- **Personal bake:** elite tints are palette translations applied at
  runtime to sprites from Glenn's own baked WADs; named-elite fights
  happen inside id/SIGIL/etc. maps from the bake vault. That APK is
  private (Glenn + brother direct handoff, doc 01/02) — never repo,
  Drive-shared, Play, or public link.
- **Original public flavor (parked):** same director, same elite system,
  but base monsters are Freedoom/original-roster definitions with
  original sprites; named elites keep their original names; era pools
  become original-chapter pools. Zero commercial sprites, maps, or names
  cross over. Asserted by APK listing + manifest scan (doc 02 pattern),
  not by intention.
- Sovereign roster (Graver, Obituary Wailer, Contract Breacher, Twin
  Shade, Chainbreaker, Hollow Archivist, Warden, Trustbound — verified
  kept) is original and public-safe by construction; the Warden remains
  non-killable in every flavor (consent as mechanic, doc 09).

## 10. Acceptance

- [ ] VANILLA_STRICT hash-identical director-present vs. director-absent;
      D5 corpus unaffected (doc 04 gate).
- [ ] Continuous full-campaign run: budget ledger sane per chapter,
      Plutonia/TNT variety-not-volume confirmed in playtest notes.
- [ ] All 32 named elites spawn at authored anchors, trophy states
      record unseen/escaped/slain correctly, intermission name drops fire.
- [ ] Fairness caps hold under fuzz: no in-sight untelegraphed spawns,
      concurrency cap never exceeded, exits never gated (automated
      anchor validation at load: floor height, reachability, not on
      key/exit/secret trigger).
- [ ] Mercy/pressure valves trigger in scripted scenarios; replay of a
      director run hash-identical; save/load mid-wave restores ledger.
- [ ] NG+ E1 start with flamethrower/Calamity Blade, fuel economy
      playtested, NG+2 double-graft named elite beatable on skill 3.
- [ ] Feel pass (WO-05) notes per mode signed off by Glenn; coefficients
      in §2 frozen into campaign data with a director version bump.

## 11. Open Glenn calls

1. Named-elite finale names/bases (§6.1 table) — approve, rename, or
   re-base. Master-branch naming curation during WO-05.
2. Hell Escalates third state ("Everywhere after Doom II") — keep as
   setting or stay binary On/Off?
3. Elite aim-label UI (§5) — helpful language-teacher or HUD clutter?
4. NG+ unlock gate: Legacy completion only, or any full-campaign
   completion at skill ≥3?
5. Mercy visibility: fully silent (proposed) vs. subtle intermission
   acknowledgment.
