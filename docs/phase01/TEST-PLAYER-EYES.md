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
- `sheet SHOTS_DIR OUT.png` : labelled contact sheet (Pillow);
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

## Next slice (design)
- Editor mode: mapcam free camera + pick (`what`) + `set/room`
  is the seed; add grid snap, thing placement, undo stack UI,
  live walk-from-here. Plan JSON stays the document; WAD is
  always a build product, never edited, never committed.
- Guardrails: output outside git (existing guard), no WAD
  material in repo, patches reviewed like Claude patches,
  Glenn approves pushes/engine changes.
