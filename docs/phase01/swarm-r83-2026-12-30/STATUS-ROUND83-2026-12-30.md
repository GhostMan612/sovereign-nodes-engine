# Round 83 — Op18/Op19 measured, MAP30 boss-death gate, eyes E9M7 not finished (30 Dec 2026)

- Integration base `11294d0` (draft PR #11). Merge + device
  retest are Glenn's calls. Aggregate facts only; no WAD/
  built-map/music/frame binary in diff; no Freedoom, Route B
  clean-room. Board GHO-5: Op18 comment `340befca`, Op19
  comment `afd185b3`; EngineHost change announced on board
  before push (this round).
- **Op18 measured** (Plutonia MAP08-13 The Hunted, balanced
  shift +2): two lumps split at design B106 virtual sky-act
  break — [PL08-PL11] assumed **E7M6/OPSEAM24** (4,922 lines/
  553 sectors), [PL12-PL13] assumed **E7M7/OPSEAM25** (2,408/
  347); all-six 7,330/900 matches design census, secret
  denominator 10, no secret leg. Four physical joins all
  YES-hard (interior starts, entry tunnels); PL11 arch-vile
  maze director near-off. Single-lump reversal would renumber
  Op19+ (Glenn/builder call).
- **Op19 measured** (Plutonia MAP14,15,31*,32* Cyberden):
  main lump [PL14-PL15] assumed **E7M8/OPSEAM26** (2,268/265)
  + PL31 singleton (1,113/159) + PL32 singleton (979/157),
  nested secret snapshot depth 2; all-four 4,360/581 matches
  census, secret denominator 25. PL31 has NO normal exit —
  only PL15 skip or PL32 completion reach PL16. PL31/PL32
  keep PL names (MAP31/32 collide with Doom II Op13).
  **E7M9 is the last E7 name — next prefix is a Glenn call
  due soon.**
- **Op16/Op17 host prep SPECs** (local, not integrated):
  Op16 three pair lumps E7M2/E7M3/E7M4 + NR9 singleton;
  Op17 single lump E7M5 with PL07 tag666 gate. Origin
  spelling (NR/PL vs MAP) still Glenn's call, load-bearing
  for the PL07 gate. Host integration later on Glenn yes.
- **MAP30 boss-death advance gate integrated** (lane C,
  reviewer PASS — see QA run): generic
  `Definition.bossDeathOrigin` marker + `Simulator.
  BossDeathGate`; last type-88 death inside the boss origin's
  sector scope completes the level (normal exit, exactly
  once, every profile). Singleton MAP30 arms by name;
  registered lump facts carry `exits: []` and parseFacts
  synthesizes the boss region when tag_base is absent, so
  the gate cannot softlock on omitted facts; bare lump
  completes via EngineHost passing the gate from the
  definition alone. Fail-closed both ways (empty exits
  without marker, live exit with marker, malformed marker).
  **No boss-death definition registered yet** — Op15a
  builder numbers land with its bake. Tests: new
  `BossDeathGateTest` (8 tests); lane C harness claimed
  77/77, reviewer independent re-run of the harness classes
  24/24 (8 new + Op2/Op3 regression; 77 not reproducible
  from harness sources, not claimed); Gradle/CI authority
  after push. Reviewer LOWs: Demo/MapSmoke Simulator
  constructions pass no gate (singleton MAP30 covered by
  name; no merged boss lump registered yet).
- **Eyes play proof E9M7: NOT finished** (viewed frames,
  local only): merged lump E9M7 (E4M1-E4M6) played monsters
  in, skill 4, real player FIRE ticcmds — Bot wedged in
  origin E4M1, **kills 64/569**, levelComplete never reached
  (plain walk finished E9M7 in R29, so monsters-in Bot/
  combat interplay, not a proven soft-lock). Sky + view
  weapon + status bar together in frame; spectre corpse
  frame N at floor z viewed. Frames/log/harness stay local
  at `~/workspace/eyes-play-r83-2026-12-30/` — not in git,
  not Drive, not public. Untested: E4M2-E4M6 play, E8M1
  play, device, sound, saves.
- D5 FULL **10524**, corpus **0/8** — demo-sync not claimed.
  Census unchanged (VERIFIED R80 GREEN0/YELLOW-AIRLOCK120/
  RED108). Claude builds merged-map hallways (Thursday queue
  Op9-Op18 ahead).
- Owed: PR #11 merge (Glenn), device retest (Glenn), NR/PL
  origin spelling (Glenn), next naming prefix after E7M9
  (Glenn), Op15a definition registration at bake, eyes
  E9M7 finish / Bot wedge fix, Op16/Op17 host integration
  (Glenn yes).
