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
