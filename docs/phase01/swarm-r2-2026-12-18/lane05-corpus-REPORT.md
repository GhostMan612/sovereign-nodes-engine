# Lane 05 (Round 2) — Corpus oracle spec/port prototype, MAP22, validator v2

Base: PR #11 `31b1fb9`, suite 263, FULL 10823, corpus 0/8 (parent-supplied;
repo read-only this lane, not re-verified). Clean-room strict: no Doom
source port was read or copied; evidence is demo/WAD bytes already on the
VM (Freedoom 0.13.0, BSD-3-Clause), our own engine code, Round-1 lane06
report, and local apt metadata. **Demo-sync is NOT claimed. Corpus is
still 0/8 gated. FULL 10823 remains a death/survival proxy, not sync.**

Deliverables in this lane (patch-ready, repo paths mirrored):
`tools/corpus-oracle/{corpus_oracle.py, test_corpus_oracle.py,
corpus-manifest.schema.json, corpus-manifest.example.json, README.md}`,
`lane05-corpus.patch`, this `REPORT.md`.

## 1. MAP22 overturn: not malformed — footer-bearing, with a hidden dependency

**Verified** (in-memory parse of `freedoom2.wad` DEMO3, sha256
`4a085d0e…de6357`, 11183 B; no payload copied out):

- Round 1 called MAP22 "no terminator, non-tic-aligned, tics null" from
  *file-length* congruence: (11183−14) mod 4 = 1. That was wrong.
- Scanning tic boundaries (what `DemoCodec.decode` already does) finds
  the `0x80` quit byte at offset **10985** = 13 + 4×**2743 tics**, then
  **197 trailing bytes**: a `PWAD` footer. Grammar inferred from the
  bytes alone: `PWAD`, u32le count=3, u32le index_offset=149, value
  region, then 3×16-byte index entries {u32le offset, u32le len,
  8-byte key}. Decoded exactly, no slack:
  - `FEATURES` = `Menu\n0x0000000000000001-599d778165c1831adfc06a3ead76edd5` (+4 NUL pad)
  - `PORTNAME` = `dsda-doom 0.25.6`
  - `CMDLINE` = `-iwad "freedoom2.wad" -file "map22fix.wad" -complevel 2 `
- So MAP22 is the **best-documented** demo in the corpus, and it carries
  a binding unknown Round 1 missed: it was recorded against
  **`map22fix.wad`**, a PWAD that is not in `freedoom2.wad` and whose
  hash/content we do not have. Oracle playback on release MAP22 may or
  may not reproduce the recording environment.
- Engine impact: `DemoCodec` already returns Ok for MAP22
  (`quitBytePresent=true, trailingBytes=197, tics=2743`) and silently
  ignores the footer — correct playback, lost provenance. FULL 10823
  therefore already includes MAP22 at 2743 tics, not 2792.
- The other 7 demos: **verified** `0x80`, zero trailing bytes, tics and
  sha256 match the corrected manifest (7117/7089/6042/3136/2664/5444/
  2743/4662). Their recording environment is unknown beyond the header.

### MAP22 handling rule (implemented in prototype + manifest)

1. Classify by quit-offset, never file length. Terminator classes:
   `0x80` | `footer` | `missing` (aligned, no quit) | `truncated-tic`
   (remainder bytes) | `trailing-junk` (non-PWAD trailing). Junk and
   corrupt footer indexes are errors, never absorbed.
2. Footer CMDLINE is evidence, not authority: every `-file` must be a
   declared dependency or an `unresolved_dependencies` entry;
   `-iwad`/`-complevel` must agree with the manifest.
3. `map22fix.wad` is declared unresolved ⇒ MAP22 is **blocked**:
   cannot be verified/gated, oracle plan refuses to execute.
4. Unblocking paths, in order: (a) acquire `map22fix.wad` lawfully from
   the Freedoom project (BSD; record source+sha256) and add it as a
   PWAD dependency; or (b) prove release MAP22 incorporates the fix
   (compare MAP22 map lumps in `freedoom2.wad` against the fix PWAD —
   still needs the file); or (c) two-port oracle playback on release
   IWAD reaching a coherent exit/survival — **assumed** weaker: it
   shows plausibility, not identity of environment, so (c) alone
   should not gate MAP22 without Glenn's explicit call.
5. Kotlin follow-up (spec only, not in patch — unverified code does not
   ship): surface `footer`/`terminatorClass` on `VanillaDemo` beside
   `trailingBytes`, and have the corpus runner refuse gated runs with
   unresolved footer deps. Playback semantics unchanged.

## 2. Oracle port acquisition design (spec; nothing installed this lane)

**Verified** local apt candidates (Ubuntu 24.04, x86_64, none installed):
crispy-doom `6.0-2build2` (pkg sha256 `8f39eaaa…`), chocolate-doom
`3.0.1+really3.0.0+git1548-1build2` (`d87d3e18…`), dsda-doom
`0.27.5+dfsg-1build2` (`2440b6a9…`). Note MAP22 was recorded on
dsda-doom 0.25.6; the apt candidate is newer — version skew is recorded
in `oracle.port`, and two-port agreement is the mitigation.

Acquisition procedure (Glenn/integrator step, black-box only):
1. Install from the signed Ubuntu archive only (`apt-get install
   crispy-doom dsda-doom`); never build from or read source. Prefer
   Crispy/Chocolate for vanilla `-strictdemos` + DSDA for complevel
   cross-check (flag names from public docs cited in Round 1:
   `-playdemo`, `-statdump`, `-strictdemos`, `-complevel`, `-iwad`,
   `-file`; **assumed** until first real run — templates are
   configurable and dry-run by default).
2. Immediately pin: binary path, `--version`/package version, binary
   sha256, config file sha256. Any binary change re-opens oracle
   verification for entries it produced.
3. Run isolated: dedicated sandbox `HOME`, `SDL_VIDEODRIVER=dummy`,
   `SDL_AUDIODRIVER=dummy`, cwd=sandbox, 120 s timeout, no network
   need, argv array (never shell). Prototype `plan_oracle` implements
   exactly this and fails closed on: missing binary, demo/dep sha256
   mismatch, unresolved dependency, malformed terminator.
4. Per entry: ≥2 runs byte-identical statdump (`run_count>=2`,
   validator-enforced); ideally Crispy + DSDA agree before `verified`.
   Capture statdump raw text+hash, returncode, stdout/stderr hashes,
   full argv, port+version, binary+config hashes.
5. Statdump gives per-map kills/items/secrets/time; it does **not**
   give final health/ammo/position/checkpoint state hashes. Those need
   either a port feature we have not verified exists, or our own
   harness checkpoints compared only at outcome level (exit/death tic,
   intermission stats). Honest scope: first oracle pass gates on
   outcome+statdump exactness; checkpoint-hash gating stays
   **untested** until a state-dump route is proven black-box.
6. VM ephemerality: binaries installed on this VM vanish on
   replacement; manifest pins hashes so a laptop/VM reinstall is
   verifiable, and oracle outputs (statdumps, hashes) are the durable
   artifact — commit those, not the binary.

## 3. Manifest validator v2 (extension of Round-1 v1)

Implemented in `corpus_oracle.py validate` + schema v2. Fixes/additions,
each covered by a test:
- `tics` always int (exact or floor); v1 "missing ⇒ null" abolished —
  it hid MAP22's footer. Length congruence is terminator-aware
  (`0x80`: +1; `footer`: +1+footer.bytes; `missing`: aligned;
  `truncated-tic`: +remainder_bytes).
- Footer cross-check vs dependencies/complevel/IWAD (above);
  `unresolved_dependencies` blocks verified/gated and oracle execution.
- Checkpoints live inside `oracle` only (v1 example put them at entry
  level, which its own schema forbade — verified inconsistency).
- Gated requires: oracle verified, `run_count>=2`, non-empty strictly
  increasing checkpoints with valid hashes, expected outcome+maps,
  statdump hash or final players, not blocked. Status alone never
  fakes sync (kept from v1, strengthened).
- Header ranges, POV-present, complevel↔episode/map consistency,
  duplicate dependency names, positive dep bytes.
- `claim_scope` must contain `NO SYNC CLAIM` while gated < entries.
- Kept from v1: tier/redistribution gating (T3/T4 never repo-ok,
  shareware lump rule), provenance requirements, raw header bytes.

Corrected example manifest: 8 entries, MAP22 `footer`/2743 tics/
`map22fix.wad` unresolved, all `probe`, oracle null. Validator result:
`entries=8 gated=0 blocked=['freedoom2-demo3-map22'] errors=0`.

## 4. Prototype verification

- **Verified**: 16/16 stdlib unittests pass
  (`python3 -m unittest tools/corpus-oracle/test_corpus_oracle.py`),
  incl. MAP22-shaped synthetic footer, missing/truncated/junk/corrupt
  footer, undeclared footer dep, blocked-cannot-gate, two-run rule,
  plan hash fail-closed, dry-run/blocked-execute run nothing.
  One test initially caught a real validator hole (missing+tics:null
  accepted); validator fixed, not the test.
- **Verified**: classifier run in-memory over all 8 real Freedoom lumps;
  every entry matches corrected manifest (sha256/tics/terminator/bytes).
- **Verified**: `plan` CLI for MAP22/DSDA dry-runs and blocks on
  missing binary + `map22fix.wad` + missing demo file, argv shown.
- **Assumed**: footer grammar generalizes beyond this one lump
  (inferred from a single example; parser validates offsets/index
  strictly and errors otherwise); port flag templates; SDL dummy
  drivers suffice headless; statdump text grammar (parser is tolerant,
  raw text+hash retained).
- **Untested**: any real reference-port execution (none installed);
  statdump content; checkpoint/state-hash oracle route; Kotlin
  `DemoCodec` footer surfacing (spec only); map22fix acquisition;
  T0 synthetic corpus (Round-1 design stands, not built here).

## 5. Next steps (ordered, integrator/Glenn)

1. Apply patch (tools only; no engine change). Suite impact: none —
   Python stdlib, outside Gradle. (Assumed; integrator confirms.)
2. Glenn call: install crispy+dsda from apt on VM vs laptop; then run
   oracle plans for the 7 unblocked demos, fill manifest oracle blocks.
3. Acquire `map22fix.wad` from Freedoom project or decide MAP22 stays
   blocked/excluded from the gate denominator (claim scope must then
   say 7/7, not 8/8 — never silently shrink).
4. Kotlin footer surfacing + manifest-driven corpus runner (replace
   hardcoded ladder) once oracle outcomes exist.
5. T0 synthetic micro-demos for fault isolation (Round-1 matrix).

No Drive, no git, no payload copied this lane. Patch is new-files-only
under `tools/corpus-oracle/`.
