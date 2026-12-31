# Round 85 — eyes E9M7 finished, Op21/Op22 measured, boss by FIRE (30 Dec 2026)

- Integration base `665cd34` (draft PR #11). Merge + device
  retest are Glenn's calls. Aggregate facts only; no WAD/
  built-map/music/frame binary in diff; no Freedoom, Route B
  clean-room. Board GHO-5: Op21 comment `3b60abb9`, Op22
  comment `209f1286` (tables; comments never approval, no
  WAD/vault material).
- **Eyes route loop root-caused + fixed** (R84: E9M7 looped
  E4M1↔E4M2, kills 93/569): not routing — a silent failed
  press. E4M2 line 637 (special 20, tag 1001) was pressed
  from 75 units (use range 64) after a monster shove, so
  sector 84 never rose, the Yellow-key leap never existed,
  and the +3000 tried penalty ranked a teleporter above the
  switch for the rest of the run. Bot.kt `doGoal` now
  verifies `SpecialActivated(line == g.id)` after a use
  press and retries up to 4× (step past, drive back to the
  goal cell, re-face) before the goal counts as tried.
- **Eyes play E9M7: FINISHED** (viewed frames, local only):
  `END done=true levelComplete=true playTics=153904
  kills=444/569 engagements=288 fireTics=13891 hp=200
  weapon=plasma-gun keys=[BLUE, YELLOW, RED]`, entered
  E4M1=1 E4M2=8745 E4M3=35793 E4M4=56270 E4M5=111886
  E4M6=129707. Sky + weapon + status bar together viewed
  (SKY4 + plasma + yellow key E4M2; SKY4 + plasma +
  corpses E4M3; end frame E4M6 all three keys); corpse
  frame N on floor line measured. Frames/log stay local
  `~/workspace/eyes-route-r85-2026-12-30/`. Efficiency is
  not proven: 3 afresh resets, repeated backtracking,
  presses failing all 4 attempts still occur (logged now).
- **Review fixes integrated**: HIGH — play claimed "no
  damageThing clears" but Bot.tick ran `Rules.fight`,
  which `damageThing(100000)`s a boss the level waits for
  (E4M6 cyberdemon) on sight within 384. Bot now takes
  `realCombat`; play sets it, so bosses fall to real FIRE
  only (walk/replay unchanged), and a boss in sight
  bypasses the engage cooldown and outranks adds.
  Mediums — engage dz: `|dz|>56` targets are filtered out
  of threat/target selection instead of breaking the whole
  engage (R84 dz-break pairs, reachable target blocked
  behind a ledge monster); frames guard: test-player.sh
  `guard_child` now covers `frames/` and `play.txt` (only
  `shots/` was guarded) and resolves a file symlink itself,
  not only its parent directory.
- **Op21 measured** (Plutonia MAP23-30 Gateway of Hell,
  balanced shift +2): [PL23-PL28] **MAP34/OPSEAM29**
  (9,957 lines/1,207 sectors/14,850 sidedefs/2,418
  things) + PL29 singleton (2,957/287, Black Tower host)
  + PL30 singleton (1,535/129, boss-death exit, no exit
  lines); all-eight 14,449/1,623 matches design census,
  secret denominator 26, no secret leg. Five physical
  joins YES-hard (PL23/PL25 exit tunnels with no exterior
  within 2 hops, PL26>PL27 +282 climb into PL27's
  no-exterior entry); B125/B126 virtual, B127 chapter
  break to TN01. PL25 tag999 sectors 29/34 — builder
  decision. Devil-hive SKY3 assumed, verify SKY3A/B at
  bake. Host prep owed at bake (Glenn yes): three lump
  definitions (PL23/PL29/PL30 entries), PL28 pad → PL29,
  PL29 spec52 → PL30, PL30 boss-death → TN01 chapter
  advance, Op20 MAP33 exit reroute, automap/UMAPINFO/sky,
  Black Tower annex pad, tag999 call. Claude builds
  hallways (Thursday queue Op9–Op21).
- **Op22 measured** (TNT MAP01-06 Io Station, balanced
  shift +2): [TN01-TN03] **MAP35/OPSEAM30** (2,803/633)
  + TN04 Wormhole singleton (1,604/382) + [TN05-TN06]
  **MAP36/OPSEAM31** (2,646/484); all-six 7,053/1,499
  matches design census, secret denominator 20, no secret
  leg. Exterior band: cuts cheap, rises are the work —
  TN05>TN06 −264 drop shaft, reverse-climb proof
  load-bearing; TN04 exit headroom 32, virtual chamber
  must not clip it. TN01 tag999 sectors 82/84; no SKY
  lump in TNT.WAD — sky slot verify at bake. Host prep
  owed at bake (Glenn yes): three lump definitions
  (TN01/TN04/TN05 entries), TN03 spec11 → TN04, TN04
  spec11 → TN05, TN06 spec52 → TN07, Op21 PL30
  boss-death reroute to chapter entry, automap/UMAPINFO/
  sky, tag999 call. Naming table updated (Op21/Op22
  rows); no MAP34/35/36 definition registered yet.
- D5 FULL **10524**, corpus **0/8** — demo-sync not
  claimed. Census unchanged (VERIFIED R80 GREEN0/
  YELLOW-AIRLOCK120/RED108).
- Owed: PR #11 merge (Glenn), device retest (Glenn),
  NR/PL origin spelling (Glenn), Op15a + Op20–Op22
  definition registration at bake, Bot route efficiency
  (afresh/backtracking), Op16/Op17 host integration
  (Glenn yes).
