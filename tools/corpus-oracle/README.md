# Corpus oracle tools (D5)

Clean-room, stdlib-only prototype for the strict demo-sync corpus:
demo intake classification (incl. PWAD demo footers), manifest v2
validation, and black-box reference-port oracle planning/execution.
No Doom source port code; reference binaries are only ever executed
as subprocesses, dry-run by default.

```sh
python3 corpus_oracle.py classify DEMO.lmp
python3 corpus_oracle.py validate corpus-manifest.example.json
python3 corpus_oracle.py plan corpus-manifest.example.json ENTRY_ID \
  --port dsda --binary /usr/bin/dsda-doom --demo DEMO.lmp \
  --dep freedoom2.wad=/path/freedoom2.wad          # dry-run
python3 -m unittest test_corpus_oracle.py
```

Rules that cannot be faked by editing JSON: a `gated` entry needs a
verified oracle with `run_count>=2`, checkpoint hashes, expected
outcome+maps, and no unresolved (e.g. footer-declared) dependencies;
`claim_scope` must say `NO SYNC CLAIM` until every entry is gated.
See lane REPORT.md for the MAP22 footer finding and acquisition spec.

## R3 additions (lane08, base db570da, corpus 0/8, FULL 10823)

```sh
python3 corpus_oracle.py audit-wad corpus-manifest.example.json \
  --wad freedoom1.wad=/path/freedoom1.wad \
  --wad freedoom2.wad=/path/freedoom2.wad   # in-memory, no payload out
python3 corpus_oracle.py validate-plan acquisition-plan.json
python3 corpus_oracle.py ingest MANIFEST ENTRY_ID RUNS.json --out M2.json
python3 -m unittest test_corpus_oracle.py test_corpus_oracle_r3.py
```

`audit-wad` proves manifest == IWAD bytes (hash/header/tics/terminator/
footer cmdline + aggregate input census); it proves nothing about sync.
`ingest` folds >=2 identical statdump runs into `oracle-pending`
(`pending-checkpoints`) and refuses blocked entries — MAP22 stays
blocked on unresolved `map22fix.wad` until the acquisition plan's
routes resolve it. Statdump agreement alone never verifies/gates.
`acquisition-plan.json` is the ordered lawful queue (oracle ports,
map22fix, 7 unblocked oracles, T0 synthetic, T1 self-recorded,
T2/T3/T4 deferred); `payload_in_git` must be false on every item.

## R4 additions (lane05, base 463fecd, corpus 0/8, FULL 10823)

```sh
python3 oracle_harness.py probe                 # presence+sha256+dpkg pins
python3 oracle_harness.py install-plan          # pinned apt, dry-run
python3 oracle_harness.py install --execute --confirm
python3 oracle_harness.py run MANIFEST ENTRY --port crispy \
  --binary /usr/bin/crispy-doom --version 6.0-2build2 \
  --wad freedoom1.wad=/path/freedoom1.wad --sandbox ~/oracle-sandbox \
  [--execute] [--runs-out RUNS.json]            # then corpus_oracle ingest
python3 oracle_harness.py resolve-dep MANIFEST freedoom2-demo3-map22 \
  --file /path/map22fix.wad --source URL --licence BSD-3-Clause \
  --out MANIFEST2.json
python3 -m unittest test_corpus_oracle.py test_corpus_oracle_r3.py \
  test_oracle_harness_r4.py
```

Install is pinned to the R3-verified apt candidates and fail-closed:
candidate != pin (including empty apt lists) refuses, `apt-get update`
is never run implicitly, and post-install probe must match the pin.
`run` extracts the DEMO lump hash-checked into a sandbox outside any
git tree, refuses blocked entries (MAP22), unknown versions, empty or
divergent statdumps; its ceiling is `oracle-pending` via `ingest`.
`resolve-dep` pins an acquired `map22fix.wad` (PWAD magic, MAP22 lump,
source+licence required) into a manifest copy — unblocking oracle work
only, never gating. The MAP22 unresolved dependency now carries its
acquisition declaration inline in the manifest; the validator enforces
routes/owner/fallback/`payload_in_git: false` on it.

## R5 additions (lane04, base 0d7dac1, corpus 0/8, FULL 10823)

```sh
python3 oracle_harness.py preflight   # read-only; rc=1 until install-ready
python3 oracle_harness.py audit-equivalence corpus-manifest.example.json \
  freedoom2-demo3-map22 --iwad /path/freedoom2.wad \
  --candidate /path/map22-level-v0.13.0.wad   # declaration, unblocks nothing
python3 oracle_harness.py resolve-dep-equivalence \
  corpus-manifest.example.json freedoom2-demo3-map22 \
  --iwad /path/freedoom2.wad --candidate /path/map22-level-v0.13.0.wad \
  --source "freedoom/freedoom levels/map22.wad @ v0.13.0" \
  --licence BSD-3-Clause --accept-equivalence WHO --out MANIFEST2.json
python3 -m unittest test_corpus_oracle.py test_corpus_oracle_r3.py \
  test_oracle_harness_r4.py test_oracle_harness_r5.py
```

Install blocker proven precisely: `/var/lib/apt/lists` empty (no archive
lists) so no apt candidate exists and pinned install refuses; noble +
universe are configured. `preflight` diagnoses read-only and prints the
integrator sequence (`apt-get update` explicit -> preflight ready ->
install -> probe); it mutates nothing.

map22fix route a is closed: the file was never published (Freedoom code
search 0 hits). Route b is proven: `levels/map22.wad` at demo commit
`c1ec27c9d0` (PR #1243) is blob-identical at v0.13.0 and its 11 MAP22
lumps are byte-identical to release `freedoom2.wad`'s MAP22 section.
The declaration (hashes + provenance + residual unknown) is inline in
the manifest with `accepted: false` — MAP22 stays blocked, denominator
8, until a named acceptor runs `resolve-dep-equivalence` into a copy
(status stays `probe`, oracle still owed) or the alternate demo route
(T1 re-record on release IWAD / Glenn 7-of-7 call) is chosen. Container
identity with the footer file is never claimed.

## R9 strict additions (lane03-corpus, base 952b38d, corpus 0/8)

Fail-closed tightening only; `accepted` stays `false`, MAP22 stays
blocked, denominator stays 8, NO SYNC CLAIM.

- Equivalence acceptance binds to the manifest declaration: a
  declaration must exist, be unaccepted and exactly 11/11, and the
  candidate file's bytes/sha256 must equal the declared pin; the
  declared `candidate_source` is embedded in the resolved dependency.
  Placeholder acceptors (`WHO`/`tbd`/`unknown`/blank) refuse. Where
  footer/header evidence exists, the file must be the footer-declared
  one and the map must match the demo header (complevel 2 = MAPxx).
  Partial lump audits are no longer valid declarations (validator +
  schema `lumps_matched: const 11`).
- `audit-equivalence` refuses overlapping WAD ranges (header /
  directory / lump data aliasing).
- Oracle preflight is stanza-aware: `Enabled: no` or deb-src-only
  stanzas no longer count universe as configured; empty/unknown port
  sets are never install-ready (and never installable).
- `run` requires the exact pinned version for the port, an existing
  binary, and only manifest dependency WAD keys; run records carry
  entry/demo/dependency-hash binding, and CLI `ingest` requires it
  (wrong-demo/wrong-WAD/mixed bound-unbound evidence refuses; empty
  statdumps and unknown ports refuse).
- Validator enforces the schema id pattern (ids are path components)
  and rejects unmodelled footer cmdline tokens / duplicate `-file`.
- Route-a `resolve-dep` requires the full 10-lump map set after the
  marker and refuses duplicate map markers.

```sh
python3 -m unittest test_corpus_oracle.py test_corpus_oracle_r3.py \
  test_oracle_harness_r4.py test_oracle_harness_r5.py \
  test_oracle_harness_r9.py
```
