# UltraDooM / Sovereign Nodes Engine — Round 11 prep (lane06 docs/QA)

Date: 2026-12-19 (CST). This is a **prep** doc, not an integration
record: final R11 numbers are integrator-filled (placeholders
marked `<integrator: …>`). Clean-room Route B: no Doom source
consulted, no WAD/music/pack payload in git, no BYO/import/SAF
(personal baked build straight to menu only).

## Verified base (R10 head)

| Fact | Value | Evidence label |
|---|---|---|
| Base head | `fe1ee2c39c4a3b07545d04f9004d02ca71e1f360` (PR #11 draft) | verified (git log, lane06 clone) |
| JVM suite | 614/614 (R10: @Test 613 → 614) | verified counts derivation; suite run parent-reported |
| Python | 111/111 = corpus-oracle 58 + QA 43 + scripts 10 | verified discovery counts; QA 43 ran green lane06 |
| CI | 4/4 on R10 head | parent-reported, not re-checked by lane06 |
| Anchor | Freedoom E1M1 tic 1244, HP 100, kills 5/17, stateSha256 `5eefbb22e32b6a45faf138e8ea0a5f2311e8ac2e7e1290fd719e350d15ea57a8`, replay match | carried from R9 QA record; unchanged R10 (no engine change) |
| Corpus | 0/8 gated, demo-sync **NOT claimed**, equivalence `accepted: false` | verified (R9 record; R10 untouched) |
| D5 FULL | 10823 parked | carried, unchanged |
| production_sources | 60 | verified (`review_packet.py counts` 40345a5→fe1ee2c) |
| Q5 | **Fixed R7** (SNSV v15 strict save isolation, Director inert) | verified (R7 QA record) |
| Device | **UNTESTED** — laptop bake → BLU B160V → Moto G 2025 owed | untested; CI android-compile ≠ device proof |

## Stale-claims audit (lane06, R11 prep)

Current-state surfaces only; dated round/milestone records are
historical evidence and were **not** rewritten.

Fixed in this patch:
- `README.md` "current state" still read R1–R6 / suite 537/537 /
  R6 decision queue → rewritten R1–R10, 614/614, Python 111/111,
  Q5-fixed R7, R8/R9/R10 lines, current pointers.
- `START-HERE.md` still led with Q5 as open failure ("keep their
  failures open"), 537 JVM / 84 Python, R6 baseline → rewritten:
  Q5 fixed R7 (diagnostic = historical), 614/111, R10/R11 pointers.
- `docs/qa/README.md` template pointer round9/base `952b38d`/
  613 → round11/base `fe1ee2c`/614; Python derivation relabelled
  R9–R11 base; thin-R10-record warning added (see below).

Found, deliberately not rewritten:
- Filed R10 QA record is thin: short anchor `5eefbb22`, no
  head/base/rollback/corpus_gated. `qa_validate --git-dir .`
  passes it with 1 warning (anchor not 64-hex). Left as filed
  (history); R11 template forbids copying that shape.
- R10 STATUS doc is 3 lines (no gate table). Left as filed;
  this prep doc carries the missing base table.
- Milestone/D5-round/round STATUS docs contain old suite counts
  (506/537/602/613) — correct for their dates, not stale.

No "no-CI" claim found on current-state surfaces (CI exists, 4
jobs in `.github/workflows/ci.yml`: hygiene-and-cleanroom,
jvm-suite, python-tools, android-compile). No demo-sync claim
found anywhere in audited docs. No BYO path claimed.

## R11 integration checklist (integrator)

1. `review_packet.py prep --repo . --base fe1ee2c… --lanes-dir
   ~/workspace/swarm-r11 [--lanes-dir <every lane dir>]` —
   disposition every FLAG before the suite gate.
2. Integrate; run full JVM suite + Python (58+43+10 at base;
   `<integrator: R11 totals>`) + anchor walk; record first-run
   expectation-drift vs code-defect failures separately.
3. `review_packet.py counts --repo . --base fe1ee2c… --head
   <integration-sha>` — derive production_sources/@Test; never
   hand-count.
4. File QA JSON from `docs/qa/qa-template-round11.json` in the
   **follow-up commit** (head = full 40-hex integration SHA,
   rollback naming it; delete `_template`/`_notes`; status
   exactly pass|fail|flaky|quarantined).
5. `qa_validate.py --git-dir . docs/qa/runs/<file>.json` and
   `--runs-dir docs/qa/runs --git-dir .` — 0 errors required.
6. `review_packet.py generate … --expect-lane <every R11 lane>
   [--separate-lane <flagged/own-track>] --qa-json … --round
   swarm-r11`, then `validate --strict` — must print
   `qa-numeric-crosscheck 0 mismatch(es)`.
7. BYO/payload grep on the diff; corpus stays 0/8 and demo-sync
   unclaimed unless gated oracle evidence lands.
8. Replace this prep doc's placeholders with a STATUS-ROUND11
   integration doc; update README/START-HERE head+counts.
   PR #11 merge remains Glenn's call (CI green on final head +
   independent review, builder ≠ reviewer).

## Rollback

Docs/template only in the lane06 patch: revert restores prior
README/START-HERE/qa-README text; no code, save-format, or data
consequence.
