# Round 84 — prefix decided MAP33, Op20 measured, eyes wedge fixed not finished (30 Dec 2026)

- Integration base `1647213` (draft PR #11). Merge + device
  retest are Glenn's calls. Aggregate facts only; no WAD/
  built-map/music/frame binary in diff; no Freedoom, Route B
  clean-room. Board GHO-5: Op20 comment `c1196bd5` (table +
  prefix decision; comments never approval, no WAD).
- **Prefix decided** (Glenn: you decide): Op20a is
  **E7M9/OPSEAM27**, the last E7 name; every merged lump
  after it is **MAP33, MAP34, …** sequentially in bake
  order, OPSEAM decoupled (MAP33=OPSEAM28). **MAP99
  reserved, never assigned.** E0 rejected: `E0M1` matches
  neither marker regex (`E[1-9]M[1-9]`/`MAP[0-9]{2}`), so
  it costs engine widening for nine names — R82
  zero-widening logic. MAP33 is marker-visible today,
  music fails closed to per-lump override, sky to UMAPINFO
  + Renderer fallback line. Adopted table updated
  (`swarm-r82-2026-12-30/NAMING-CASCADE-ADOPTED-2026-12-30.md`,
  Op18–Op20 rows + MAP33 rule); AudioTest/
  RendererSpriteSkyTest unknown-map example MAP33→MAP99,
  assertion strength unchanged. No MAP33 definition
  registered yet (Op20 host prep at bake).
- **Op20 measured** (Plutonia MAP16-22 Final Frontier,
  balanced shift +2): two lumps split at B117 virtual
  sky-act break — [PL16-PL20] **E7M9/OPSEAM27** (5,966
  lines/738 sectors, hellish SKY2 assumed), [PL21-PL22]
  **MAP33/OPSEAM28** (2,176/233, devil-hive SKY3
  assumed); all-seven 8,142/971 matches design census,
  secret denominator 10, no secret leg/singleton/snapshot.
  Five physical joins YES-hard (interior starts/exits, no
  exterior wall anywhere); boundary-in is two routes one
  spawn (PL15 skip + PL32 secret return → PL16 sector10,
  snapshots unwind, checkpoint unclobbered). Claude builds
  hallways (Thursday queue Op9–Op20).
- **Eyes wedge fixed** (R83: E9M7 kills 64/569 wedged
  E4M1): Bot.kt — inert scroll/static/light walk goals
  excluded (E4M1's 24 special-48 lines were goal-chased),
  live-monster soft-cost +45 in flood (bosses exempt,
  z-overlap checked), deterministic sidestep on stuck
  2–3 before backtrack. New repo test-player **`play`**
  command (Play.kt, monsters in, real FIRE, frames) with
  engage guard: break on |dz|>56 or 140 tics no damage;
  a no-damage engage cannot be re-entered via the <320
  cooldown bypass. Lane A/B: E4M1 monsters-in finished
  2,789 cmds patched vs 5,856 orig, scroll goals 0 vs 48.
- **Eyes play E9M7: NOT finished** (viewed frames, local
  only): reached E4M2 at playTic 8,745 — past the R83
  wedge — kills **93/569** when lane-stopped at 55,873
  looping E4M1↔E4M2, never E4M3, no STUCK fired.
  ENGAGE-BREAK 61× (all |dz|>56), special-48 goals 0.
  Sky + weapon + status bar together viewed (SKY4 +
  shotgun 49/102%, SKY4 + chaingun 200/105%/100%);
  corpse frame N on floor line measured. Frames/log stay
  local `~/workspace/eyes-play-r84-2026-12-30/`. Routing/
  goal loop with monsters in is the next eyes lane; plain
  walk finished E9M7 in R29, no soft-lock proven.
- D5 FULL **10524**, corpus **0/8** — demo-sync not
  claimed. Census unchanged (VERIFIED R80 GREEN0/
  YELLOW-AIRLOCK120/RED108).
- Owed: PR #11 merge (Glenn), device retest (Glenn),
  NR/PL origin spelling (Glenn), Op15a + Op20 definition
  registration at bake, Bot E4M1↔E4M2 route loop, Op16/
  Op17 host integration (Glenn yes).
