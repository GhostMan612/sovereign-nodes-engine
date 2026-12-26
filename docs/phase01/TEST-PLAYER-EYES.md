# Test-player eyes + editor seed (Glenn, 23 Dec 2026)

Goal: tester sees the map (pixels+automap+semantics), fixes defects
on the spot as a plan patch, or emits a work order; same camera
becomes the custom map-editor camera.

## Reuse (already in repo at dfb86be)
- Agent eyes: `--eyes-every N`, contact sheets, `state.jsonl`
  semantic state, stuck detector, texture-visibility audit
  (`docs/phase01/AGENT-EYES.md`).
- Test player: `walk/switches/saves/shots/view`; `shots` = 3 pics
  per join; `view` (mapcam.py) = free camera, `what PX PY` picks a
  surface, `set/room/json` edits the plan and rebuilds in ~1s,
  `check` lists corner-breaking/missing wall pictures.

## New slice (integrated R56, scripts/eyes_audit.py)
`python3 scripts/eyes_audit.py PLAN.json [--patch out.json] [--work-order out.md]`
Static defect detectors over a builder plan:
1. SOFTLOCK-REVERSE: any trip special 107 (close-stay) in a join;
   joins must be two-way (106 open-stay) — Glenn's E1M1 soft-lock.
2. JOIN-EMPTY: join with no things (monsters/items) — Glenn:
   full rooms/corridors get populated.
3. JOIN-BRIGHT: non-lamp/non-outer room light >176 (darker joins;
   lamps/outer door frames exempt).
4. FACE-OFFGRID: face x offset not multiple of 8 (misalignment
   suspect; eyes confirm, not verdict).
Output: findings JSON; `--patch` writes fix-on-spot plan patch
(107->106, light->160) as JSON ops, never edits in place;
`--work-order` writes human WO for the rest (populate, align).
Exit 0 clean, 1 findings, 2 usage.

## Checkpoint slice (integrated R58, scripts/eyes_checkpoints.py)
- `checkpoints PLAN` : entry/mid/exit + reverse-facing camera
  specs per join (inset inside the join, route arc-length mid),
  test-player `shots` syntax; 48 specs over op1/op2a/op2b.
- `sheet SHOTS_DIR OUT.png` : contact sheet, stdlib PNG;
  refuses repo/existing/input paths.
- `confirm PLAN SHOTS_DIR` : pixel evidence bound to the exact
  expected 6 captures per join; incomplete/blank sets reported,
  JOIN-BRIGHT judged on forward median brightness. Evidence,
  not verdict; exit 1 while findings exist.
- `fix-loop PLAN --out-plan FIXED` : audit -> patch ops applied
  to a copy (whitelisted paths, never in place, repo writes
  refused) -> re-audit -> exact rebuild/walk/shots/confirm
  commands. Unpatchable findings = work-order-needed, never
  clean. Proven R58 on a synthetic 107+bright op1: fixed WAD
  byte-identical to op1.wad, walk FINISHED 28880 exact,
  confirm clean.

## Editor slice (R59, scripts/eyes_editor.py)
Plan JSON is the document; every write is a new file outside git
(eyes_checkpoints guard extended in the editor: repo/bare-repo/
existing/input/dangling-symlink refused, all outputs guarded before
any is written, the pair created O_EXCL with rollback so a failure
never leaves a half-written pair), never in place. Malformed plans
and ops logs refuse with exit 2 — bool/float lookalikes for integer
fields (version, type, at, angle, flags, indexes, counts) included,
never a traceback or silent normalization.
- `snap X Y [--grid N] [--angle A]` : nearest grid multiple, halves
  away from zero. Default grid 8 (the FACE-OFFGRID audit grid),
  configurable 1..1024; thing angles must be multiples of 45.
- `place PLAN --join NAME|--join-index N --type T --at X Y
  [--angle A] [--flags F] [--grid N] [--min-separation D]
  [--ops-in LOG] --out-plan OUT --ops-log LOG` : appends a
  validated thing (type 1..65535, snapped int16 coords, angle
  multiple of 45 normalized, flags known bits 0..31 only;
  angle/flags omitted = builder defaults 0/7) to the join's
  things. Exact duplicates anywhere in the plan and anything
  closer than min-separation (default 16, 0 disables distance
  only) are refused. Emits the edited plan copy + ops log
  (`{version:1, ops:[...]}`, each op carrying its inverse and the
  join's thing counts before/after); `--ops-in` appends to a prior
  log only after proving that log still unwinds from this plan.
- `walk-from-here PLAN X Y ANGLE [--grid N] [--wad PATH]
  [--name NAME]` : exact test-player commands from the snapped
  point — forward + reverse `shots` specs, full `walk`, mapcam
  `view "at X Y ANGLE"`. Camera angle is free, normalized to
  [0, 360) after rounding (359.96 -> 0, never 360). Only
  `$TEST_PLAYER_OUT/<name>.wad` rides unquoted into the emitted
  shell commands; any other `$`-starting wad refuses, plain paths
  are shlex-quoted.
- `undo PLAN --ops-log LOG --out-plan OUT --out-ops-log LOG` :
  pops the last op, applies its inverse to a copy, writes the
  shortened log. The whole log must first unwind from the plan,
  so divergence anywhere (join renamed, thing moved, appended,
  duplicated, or re-added) refuses instead of deleting blindly
  or duplicating on reinsert.
Exit 0 ok, 2 usage/refusal. Typical loop: place -> fix-loop
rebuild/walk/shots/confirm -> undo if the eyes say no.

## Live editor UI slice (R60, scripts/eyes_live_editor.py)
`LiveSession` drives the R59 ops from a camera in one session:
working plan copy + camera + ops log + redo stack in memory,
nothing written until `save` (eyes_editor guarded pair write,
outside git, O_EXCL, never in place).
- Commands: `at/go/side/turn` camera, `snap [X Y]`, `joins`,
  `things [JOIN]`, `place TYPE [join=NAME] [at=X,Y] [angle=A]
  [flags=F]` (default: snapped camera point, nearest join by
  route distance; duplicate/overlap refused, ops-logged, redo
  cleared), `undo`/`redo` (divergence-checked), `ops`,
  `walkhere [NAME]`, `audit`, `save PLAN_OUT OPS_OUT`, `help`.
  A diverged ops log refuses the next place instead of appending.
- mapcam wiring: `snap/place/joins/things/ops/walkhere` beside
  the camera commands; session re-syncs from the editor plan
  before each op (`set/room/json/undo` stay the document),
  placement rebuilds the scene at once, and a rebuild refusal
  rolls the ops log back with the plan.
- Standalone stdlib REPL/scripted session:
  `python3 scripts/eyes_live_editor.py PLAN [--script FILE]`,
  one JSON result line per command; exit 0 ok, 1 a command
  refused, 2 usage/unreadable plan.
- Guardrails unchanged: output outside git, no WAD material in
  repo, plan JSON is the document, WAD always a build product,
  Glenn approves pushes/engine changes.
