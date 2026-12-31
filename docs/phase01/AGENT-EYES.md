# Agent eyes — production wiring (Glenn, 16 Dec 2026)

Agents see the level three ways at once: **pixels** (engine frame),
**map** (automap with live thing positions), **semantics** (JSONL
state). Prototype was `ultradoom-agent-eyes/SPEC.md` (standalone
Python, spawn-position monsters); this is the in-engine version
reading the live `Simulator`. Purpose per Glenn: catch linedefs
showing visible textures when they shouldn't — pixel-vs-semantics
divergence (the UD01 sealed doorway) — and give D5 lanes a look at
where a demo drifts instead of 10,000 lines of trace.

Diagnostic/cosmetic only: capture never mutates the sim, never
feeds playsim, excluded from state hashes and saves. The only
engine-core change is a default-null diagnostic observer on
`DemoCorpus.run`; observer-vs-plain hash equality is unit-tested.

## CLI

```
tools-wad walk <wad> <map> <script> <outdir> [--eyes-every N] [--eyes-out dir]
tools-wad demo <wad> [--ladder|--rung=X] [--eyes-every N] [--eyes-out dir] [DEMO1 ...]
tools-wad audit <wad> [MAP ...]
```

`--eyes-every N` captures at tic 0, every N tics, on stuck events,
and (demo) at first-divergence anchors: FIRST-USE-MISS (use press
with no special/locked-door answer), FIRST-DAMAGE, DEATH, COMPLETE.
Walk captures tic 0, interval, STUCK, end.

Output per session dir: `eyes-NNN-ticTTTTT-label-frame.png`,
`...-automap.png`, `state.jsonl` (one JSON object per capture:
player pos/angle/health/armor/kills/items/secrets/keys/weapon,
awake count, visible monsters with distance + relative bearing via
engine LOS, nearest key/door/exit, state hash), and
`contact-sheet.png` (rows of frame | automap + caption — the one
image an agent reads per interval).

Automap: walls white, passable grey, doors orange, exits green,
live monsters red (awake bright, idle dark), keys blue, player
yellow arrow + ±45° FOV wedge.

## Stuck detector

Displacement < 8 units over a 70-tic window while movement is
commanded → one STUCK capture, 70-tic cooldown. Standing still on
purpose never fires; real movement never fires (unit-tested).

## Linedef texture-visibility audit

`tools-wad audit` static-analyzes every map for Glenn's doorway
bug class:

- `SEALED_OPENING` — passable two-sided opening carrying a fully
  opaque middle texture: doorway renders as solid wall. Impassable
  barrier lines and door lines are exempt (intentional); masked
  fences/grates are exempt via texture transparency.
- `MISSING_MIDDLE` — one-sided line with middle `-`.
- `MISSING_UPPER` / `MISSING_LOWER` — ceiling/floor step strip
  with no texture (sky sectors exempt).

Findings are suspects for eyes to confirm, not verdicts.

## Verification

See `docs/qa/runs/2026-12-16_agent-eyes.json`. Suite 209/209
(205 + 4 eyes tests), E1M1 anchor `5eefbb22…` unchanged, corpus
demo capture sheet read back as image in-session.

Honest limits: LOS is engine 2D+height check (same as monster
sight), no renderer depth/segmentation export yet, automap is
whole-map (no explored-sector masking), captures are PNG files —
the look-decide-act agent loop reads them between runs, not
mid-tic.
