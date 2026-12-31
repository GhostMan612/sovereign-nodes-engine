# Lane09 Assets Round2 — SVUL in-engine JDK leg

Base: PR #11 head `31b1fb9`, suite 263 (shared clone read-only; work in
isolated `~/workspace/swarm-r2/lane09-assets/{pristine,work}`).
Closes lane05's open gap: "Not rendered in-engine. No JDK leg run here."
Prior errored attempt's salvage was inspected and kept: `SvulProof.kt`,
`SvulProofTest.kt`, `scripts/svul-in-engine-proof.sh`, Renderer thing
3113, WadInspector `svul-proof` dispatch, lane05 README update. This
restart verified it end-to-end (below) and produced patch + this report.
No Drive/git actions taken.

## What is wired

- `tools-wad .../tools/SvulProof.kt` (new): hash-gated in-engine proof.
  Accepts only the original generated SVUL set
  (`svul-sample.wad`, 41,802 B, sha256
  `f551b03daa84bfcb0e049329e9ca5adf535c99197bcec7d5215f767659b1cfdc`,
  exact 16-lump sequence), merges it over a synthetic stub IWAD through
  the real baked-pack path (`PackLoader` manifest, later-wins — same
  loader as the personal pack; no BYO/import/SAF anywhere, no flag),
  then renders a synthetic proof room with the real `Renderer`:
  SVULWALL east wall, SVULGRT1 masked divider, SVULFL01 floor/ceiling,
  SVULSW01 west wall, SVUL obelisk sprite thing 3113 east of the grate.
  Asserts: merged PLAYPAL 14 / COLORMAP 34, SVUL palette wins merge
  (index 248 magenta vs stub grayscale), stub WALLTEX survives SVUL's
  TEXTURE1 (merged-namespace law — no whole-table replacement in this
  engine), all 6 surfaces decode to authored dims/coverage, no reserved
  index 248/255 in art, sprite offsets 24/72, deterministic east frame,
  zero missing-texture checker pixels, and differential presence proofs
  (frame changes when sprite thing / grate are removed).
- `WadInspector.kt`: `tools-wad svul-proof <generated-svul.wad> <out.png>`
  dispatch + usage line (existing `render`/`walk`/`view` untouched).
- `Renderer.kt`: sprite prefix `3113 to "SVUL"` registered (next free
  after 3101–3109 taken, 3110–3112 proposed ArenaPad). Renderer-only;
  simulator treats unknown type as non-solid.
- `SvulProofTest.kt` (new, 4 tests): synthetic SVUL-shaped PWAD authored
  in code (same names/dims, no payload committed) renders through pack
  merge; known-hash gate rejects anything but the generated original;
  missing lump fails closed; stub IWAD parses.
- `scripts/svul-in-engine-proof.sh` (new, executable): regenerate
  (lane05 `generate_assets.py`) → validate (`validate_assets.py`) →
  `./gradlew :tools-wad:run --args="svul-proof .../svul-sample.wad
  .../out/in-engine-proof.png"`. Output lands in lane05 `out/`,
  git-ignored (`*.wad`, `out/` in `.gitignore` — verified present).
- lane05 `README.md`: gaps section updated to rendered-in-engine state.

Payload law: original SVUL only; generator is source of truth in-repo;
generated `.wad`/PNGs are git-ignored and excluded from the patch
(verified: patch contains no `.wad`/`.png`). No BYO flag added; the
only input is the in-repo generator's own output, hash-gated.

## Verified (VM, JDK 21.0.13.1+2 / Kotlin 2.2.10, isolated compile)

- Generator rerun deterministic: identical sha256
  `f551b03d…cfdc`, 41,802 B. Validator: **697 pass, 0 fail**.
- Main compile: 47 sources (engine-core/vanilla/ext + tools-wad),
  rc 0, no warnings in log.
- In-engine proof PASS on the real generated set:
  SVULWALL 128x128 cov=1.000, SVULGRT1 64x128 cov=0.224,
  SVULSW01 64x128 cov=1.000, SVULFL01 64x64 cov=1.000,
  SVULA0 48x72 cov=0.399, SVULB0 48x72 cov=0.413;
  east frame sha256
  `f2fb125f6808f3e7b0f4a1e93befbd2b2695c0e5c7f82430043aa68585ee7650`
  distinct=44, west frame sha256
  `47b9388738026b4410d8b40536c34bc4b187592c8babc1b99f140c25521c15da`
  distinct=23; checkerPixels=0, spriteDiff=284 px, grateDiff=11,390 px.
  Proof PNG 320x200, 21,184 B, sha256
  `d634c6df45f00191447b5382dd39c13905e53f3ae60b4ec168471bd83cf1b5f0`,
  visually read: grate divider, basalt walls + amber trim, node-diamond
  floor/ceiling, obelisk visible centre behind grate.
- `SvulProofTest`: **4/4**.
- Full JVM suite: **267/267** (263 base + 4 new), 0 skipped. Isolated
  harness note: base has byte-identical `SyntheticWad.kt` in both
  engine-core and tools-wad test trees (fine under Gradle modules);
  single-module harness dedupes the tools-wad copy — harness only,
  not in patch.
- Script syntax `bash -n` OK; `:tools-wad:run` mainClass is
  `WadInspectorKt` (verified in `tools-wad/build.gradle.kts`).

## Assumed

- Thing 3113 allocation: next-free reasoning from in-tree evidence
  (3101–3109 taken, ArenaPad 3110–3112 proposed in `ArenaPad.kt` /
  lane03 SPEC). Final allocation is integrator/Glenn gate; renumbering
  is a 2-site change (`Renderer.SPRITE_PREFIX`, `SvulProof.THING_TYPE`).
- `EXPECTED_SHA256` pinning is the right fail-closed posture: art change
  requires updating the constant in the same change (documented in code).

## Untested

- Gradle leg of `scripts/svul-in-engine-proof.sh` not run on VM (no
  Gradle cache/deps fetched); the identical mainClass + args were run
  via isolated JDK compile. First laptop/CI run should execute the
  script as-is.
- Android/device render of SVUL (no SDK on VM) — laptop leg owed with
  the rest of PR #11 acceptance.
- Frame B animation (renderer always draws frame A; B decode-proven
  only), rotations 1–8 (only rot 0 authored), SVULSW02/ANIMATED/
  SWITCHES sequencing, HUD/font/audio assets — all still open per
  lane05 README. Static-decoration proof only.
- Production-bake palette decision (own PLAYPAL vs quantize-to-target)
  still open (lane05 spec §2); proof uses SVUL palette winning the
  merge, which is the later-lump behaviour, not a bake decision.
- Other engines' TEXTURE1 replacement behaviour — merged-namespace
  result is this engine's `Graphics` merge only.

## Patch

`lane09-assets.patch` (lane root, outside repo): 7 files —
Renderer.kt, WadInspector.kt, SvulProof.kt (new), SvulProofTest.kt
(new), scripts/svul-in-engine-proof.sh (new, mode 755), lane05
README.md, this report. No payload. Applies to `31b1fb9` pristine
(apply-check verified in lane, see integrator note in final handoff).

Rollback: revert the 7-file patch; no state/save/pack format touched,
thing 3113 becomes unregistered again, generated payload unchanged.
