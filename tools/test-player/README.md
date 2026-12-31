# Test player for UltraDooM maps

It plays a map from start to exit on its own, through the engine's real simulator, and it checks joined maps (several maps built into one by `scripts/build_operation.py`). It runs on any computer with Java. No screen, phone or Android build is needed.

Nothing from any WAD is in this folder. You bring your own DOOM.WAD.

## What each tool proves, and what it doesn't

| Tool | It proves | It doesn't prove |
|---|---|---|
| `walk` | There is a way from the start to the exit that the engine lets a player walk, using the ordinary controls: keys, switches, doors, lifts, teleporters. In a joined map, that the way leads through every map | How hard the map is. **The test player can't be hurt**, and with `monsters` it clears whatever comes within 110 units of it. It also doesn't prove that a map is broken when it says NOT FINISHED: it may only have failed to find the way |
| `back` | In a joined map, the player can go back through every join, wait until every door that shuts has shut, and come forward again, twice, and still reach the exit | That the whole of the old map is open again. A map may shut a door of its own behind the player, or ask for a key that was cleared on entering the next map. It says so and how far back it got |
| `switches` | In a joined map, every switch, door, lift and teleporter line does exactly what it did in its original map, and moves nothing in another map. A wall that a join put across a map's own corridor counts as that map's, and has to open with it | Anything about a single map. It has nothing to compare one with, so it stops and says so |
| `saves` | A save made in each room of each join, or every so many tics, loads and then runs exactly like the game it was saved from, for 30 seconds of the same input | The app's own save files and menus. It uses the engine's save code only |
| `play` | The map can be played, monsters in, with real FIRE ticcmds aimed at awake monsters in sight (no `damageThing` clears), and the frames show what a player sees: sky, view weapon, status bar | How hard the map is for a human. The player still can't be hurt, ammo is topped up (disclosed in `Play.kt`), and NOT FINISHED may only mean the bot wedged, not that the map is broken |
| `shots` | Nothing by itself. It takes pictures from the running game for you to look at | |
| `view` | Which walls of a join have pictures that break at a corner (`check`). It also lets you stand in a plan, look around and change a join | Anything about play. It has its own small renderer |

None of them tests the Android app: its touch controls, its sound, or what it does between maps.

## What it needs

- Linux, WSL or macOS with `bash` and `git` (git is how the output guard recognises a repository; without it the guard scans by hand and still refuses). Tested on Linux only.
- Java 21 or newer.
- A checkout of the engine's repo. Nothing in it is changed.
- The Kotlin compiler jars. If you have run `./gradlew` once, you have them already.
- For `view` only: Python 3 with `numpy` and `Pillow`.
- About 3 GB of free memory for the first build.

## Settings

All of them are environment variables. A missing one stops the tool with a line that names it.

| Name | What it is |
|---|---|
| `SNE_ROOT` | your checkout of sovereign-nodes-engine |
| `DOOM_WAD` | your own DOOM.WAD |
| `TEST_PLAYER_OUT` | folder for results. It has to lie outside every git repository, because pictures and walks come from your WAD |
| `SNE_JAVA` | optional: which `java` to use |
| `SNE_KOTLIN_LIB` | optional: folder with `kotlin-compiler-embeddable-*.jar` and the jars it needs |

```bash
export SNE_ROOT="$HOME/sovereign-nodes-engine"
export DOOM_WAD="$HOME/wads/DOOM.WAD"
export TEST_PLAYER_OUT="$HOME/test-player-out"
```

## Worked example: a single map

```bash
bash test-player.sh walk E2M3
```

Expected with DOOM.WAD at round 53 (`910aa16`), after about a minute of compiling the first time:

```
FINISHED E2M3: 1834 tics, 52 s of game time, at 1310,1632, keys [BLUE]
```

Then, if you like:

```bash
bash test-player.sh saves E2M3 every=350
bash test-player.sh shots E2M3 1=start 900=halfway
```

## Worked example: an Operation map

Build the map first, outside the repo, then walk it and check it:

```bash
mkdir -p "$TEST_PLAYER_OUT"
python3 -I "$SNE_ROOT/scripts/build_operation.py" "$SNE_ROOT/scripts/plans/op1.json" "$DOOM_WAD" "$TEST_PLAYER_OUT/op1.wad"
bash test-player.sh walk     E9M1 "$TEST_PLAYER_OUT/op1.wad"
bash test-player.sh back     E9M1 "$TEST_PLAYER_OUT/op1.wad"
bash test-player.sh switches E9M1 "$TEST_PLAYER_OUT/op1.wad"
bash test-player.sh saves    E9M1 "$TEST_PLAYER_OUT/op1.wad"
bash test-player.sh shots    E9M1 "$TEST_PLAYER_OUT/op1.wad"
bash test-player.sh view     op1.json "at 640 -420 135" "shot view.png ids" "check"
```

Run `walk` before `saves` and `shots`, because those two play the recorded walk again. Operation 2 works the same way with `op2a.json` and E9M2, and `op2b.json` and E9M3. It needs round 53 (`910aa16`) or newer: that round brought the plans, and the four engine fixes without which neither map can be finished.

What they print at `910aa16`:

| Map | Walk | Switches |
|---|---|---|
| E9M1 (Operation 1) | FINISHED, 34,763 tics | 218 the same, 0 not; 10 of 10 teleporter lines land right |
| E9M2 (Operation 2, first map) | FINISHED, 16,679 tics | 115 the same, 0 not |
| E9M3 (Operation 2, second map) | FINISHED, 35,636 tics | 204 the same, 0 not; 30 of 30 teleporter lines land right |

Operation 3 is `op3a.json` with E9M4 and `op3b.json` with E9M5. E9M4 can't be finished until pickups ride on moving floors (E2M7's red key), and neither can E2M7 on its own.

Operation 4 is `op4.json` with E9M6. It can't be finished until stairs climb only away from the step before (E3M3), candles are no obstacles (E3M4, E3M6), and doors look at the whole player (E3M5). It is the longest walk so far, about 90,000 tics, and takes two or three minutes.

Operation 5 is `op5.json` with E9M7. It can't be finished until the last boss's death opens the bars in E4M6, and neither can E4M6 on its own. A plain walk leaves that boss in, because the way out waits for it.

Operation 6 is `op6.json` with E9M8. It can't be finished until stairs are measured from the step before them, and neither can E4M8 on its own: the room at the top of its flight goes up too far and shuts the way to the last yard.

Operation 7 is `op7.json` with E9M9, the first five maps of SIGIL. SIGIL is a second WAD, so name it wherever a map is built, checked, walked or looked at, after DOOM.WAD and before the joined map:

```bash
export SIGIL_WAD="$HOME/wads/SIGIL_v1_21.wad"
python3 -I "$SNE_ROOT/scripts/build_operation.py" "$SNE_ROOT/scripts/plans/op7.json" "$DOOM_WAD" "$TEST_PLAYER_OUT/op7.wad" --over "$SIGIL_WAD"
python3 -I "$SNE_ROOT/scripts/verify_operation.py" "$TEST_PLAYER_OUT/op7.wad" "$DOOM_WAD" --over "$SIGIL_WAD"
bash test-player.sh walk E9M9 "$SIGIL_WAD" "$TEST_PLAYER_OUT/op7.wad"
bash test-player.sh view op7.json "$SIGIL_WAD" "check"
```

It can't be finished until moving floors go up and down, a shot sets off every gun line it passes and flies past railings, and a landing pad on the line between two rooms counts for both. The single maps E5M1 to E5M5 need the same. It is the biggest joined map: the walk takes several minutes.

Operation 8 is `op8.json` with E8M1: E5M6, E5M7 and E5M8 as one map. It needs SIGIL in the same places, and nothing from the engine that round 69 did not already have. E5M9 stays a map of its own. The walk is the longest of all, because E5M6 and E5M7 are the two hardest maps to find a way through.

Tics change when the engine's movement changes. FINISHED and the zeros should not.

## Options

- `walk`: `monsters` leaves them in. `classic` uses Classic mode. `keepkeys` keeps keys from map to map; without it they are cleared on entering each map of a joined map, as the app does. `verbose` writes more into the log. `maxtics=N` gives up after N tics.
- `play`: `maxtics=N` gives up after N bot tics (default 160000). Monsters are always in.
- `back`: `classic`, `keepkeys`, `verbose` and `maxtics=N`, as for `walk`.
- `switches`: `classic`.
- `saves`: `every=N` also saves every N tics along the way. A single map gets `every=350` by itself.
- `shots`: with nothing named, three pictures for each join. `TIC=NAME` is what the player sees at that tic. `TIC:X,Y,ANGLE=NAME` puts the camera somewhere else.
- `view`: every command is listed at the top of `viewer/mapcam.py`. It works on a copy of the plan in `$TEST_PLAYER_OUT/view`, so your repo stays as it is.

Only a plain `walk`, without `monsters`, `classic` or `keepkeys`, records the route that `saves` and `shots` need.

## Results

Everything lands in `$TEST_PLAYER_OUT/MAP/`: `walk.txt` (every step it took, and why it stopped), `route.txt`, `play.txt` and `frames/`, `back.txt`, `switches.txt`, `saves.txt` and `shots/`. The compiled engine is in `$TEST_PLAYER_OUT/classes/`, one folder for each version of the sources. Delete it whenever you like.

A tool ends with 0 when its check passed, 1 when it did not, and 2 when something was missing.

## When a walk says NOT FINISHED

1. Read the end of `walk.txt`. It names the last lines it tried, the doors nearby and the rooms that moved.
2. Walk the original single map. If that stops at the same place, the join isn't the cause.
3. Try it by hand before you call the map broken.

The player also runs off ledges when nothing else is left to try (`leap` in `walk.txt`). It jumps only from places it can surely walk to, and whatever hangs on a lift that it can't call yet comes last. E3M6 needs that twice, and SIGIL's maps many times. In a joined map it tries the newest map first and goes back to an older one only when nothing is left there, and it jumps back into an older one only after it has tried everything in the newest map three times.

When it is out of ideas it says `starts afresh`: it forgets what did not work, swaps the order of teleporters and jumps, and tries everything again, three times at most.

If that doesn't help either, `walk` plays the map a second time from the start (`once more from the start` in `walk.txt`) and leaves every line that lies on the edge of a drop for last. E6M9 needs that: its pit can only be left once a switch above it has been pressed.

An eye at the back of a crack can be hit from a few spots only. Before anything is tried a second time, the player looks for those with 720 directions from every place it can reach. E6M3 and E6M4 need that.

Known ones in DOOM.WAD: E1M9, where it doesn't find the last switch, and E1M8, which has no exit line because it ends when its bosses die and the player gets hurt in the room behind them. It finishes E4M8 once the stairs there are measured from the step before them.

## Do not

- Do not commit a WAD, a built map, a route or a picture. They come from a WAD you own.
- Do not point `TEST_PLAYER_OUT` into a repo. The script refuses that.
- Do not read a FINISHED as "plays well". Someone still has to play it.
- Do not add fixed paths. New settings go in as environment variables and stop with a clear line when they're missing.

## If the engine changes

The tools are compiled together with the engine's sources, so a renamed class shows up as a compile error. Two private things in `Simulator` are reached by name: `lineSpecials` and `activate`. If either is renamed, the tool stops and points to `src/Common.kt`.

## What is in here

| File | Does |
|---|---|
| `test-player.sh` | the one command, its settings and its checks |
| `src/Bot.kt` | the player: plans on an 8-unit grid with the player's own size and step height, then steers with ordinary controls |
| `src/Walk.kt`, `Back.kt`, `Switches.kt`, `Saves.kt`, `Shots.kt` | the five tools |
| `src/Common.kt`, `Main.kt` | loading, the facts lump of joined maps, routes, options |
| `viewer/mapcam.py` | the map viewer and join editor |

All of it is original work. No other Doom engine, editor or node builder was read for it.
