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
