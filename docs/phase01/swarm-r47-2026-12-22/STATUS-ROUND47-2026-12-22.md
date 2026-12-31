# UltraDooM / Sovereign Nodes Engine — Round 47 integration

Date: 2026-12-22 (CST). Base `9172fb0` (R46 head, draft
PR #11, JVM 834/834, Python 187/187, CI 8/8, census
GREEN 0 / YELLOW-AIRLOCK 111 / RED 117, denials 767,
clusters 85, k=0, corpus 0/8 demo-sync PARKED not closed,
D5 FULL 10823 parked, anchor `5eefbb22…`). Feat
`e1656b5`. Glenn go-ahead flags
`call_01a29e18a4da7232a5da62a5ce26bdeb` and
`call_01a29e18a28a767b8c129a923eafdbf4` covered the full
pipeline. One lane integrated: E5/E6 SIGIL guards only.
The E4 lane was flag-stopped during probe execution and
is flag-excluded: no patch, probe script untouched, not
run or read by the integrator, exact flag ID not exposed
to the lane/integrator (parent may supply), no retry.
No WAD/music/pack payload in git, no BYO, no workflow
edits, no DNA headers, no Kotlin touched. Schema stays
`/8`. GREEN true-graft-only; airlock NOT GRAFTED,
labelled. Census NOT re-measured — R38 GREEN0/YA111/
RED117 denials767 stands. PR #11 merge remains Glenn's
call — not merged.

## Lane E5/E6 — SIGIL structure is not manifest-editable

In-repo plan data only, nothing invented: `Campaign.kt`
E5 "SIGIL" 9 maps and E6 "SIGIL II" 9 maps, between E4
and DOOM2, no Master `secretBranches` hosted in E5/E6.
Derived skeleton: E5 OP07 (E5M1–E5M5) + OP08
(E5M6–E5M9); E6 OP09 (E6M1–E6M5) + OP10 (E6M6–E6M9).
E?M8 finale, E?M9 secret role, no secret-host role
anywhere in E5/E6. `secretLegs` omits E5/E6 — fail
closed; E5M8>E5M9 and E6M8>E6M9 stay
`secret-host-unverified` (R41), no host/return/leg or
boss invented. Hard seams (12): chapter in E4M8>E5M1,
E4M9>E5M1; boundary E5M5>E5M6, E6M5>E6M6; boss-exit
E5M7>E5M8, E6M7>E6M8; secret-host-unverified
E5M8>E5M9, E6M8>E6M9; chapter out E5M8>E6M1,
E5M9>E6M1, E6M8>DOOM2:MAP01, E6M9>DOOM2:MAP01.

Gap fixed: manifest `check` re-derived E1/E2/E3/NRFTL/
DOOM2/PLUTONIA/TNT/RUST structure (R43–R46) but not
E5/E6; R41 generic hard-break/cluster/totals checks
trusted written kind/kinds/role/placement/numerics for
E5/E6. Honest gap: no separate base-side
consistent-tamper probe count is claimed for this lane;
the hole is established by code reading (E5/E6 absent
from `cmd_check` re-derivation at `9172fb0`) and 15
post-patch tamper mutations, all failing closed.

Fix: `cmd_check` now also calls
`_check_chapter_structure(out, index, "E5")` and
`_check_chapter_structure(out, index, "E6")`, same
exact-match re-derivation (roster, lump/chapter/index/
role, op + route/branch placement, exact seam set,
id/operation/dst_operation/kind/kinds/boundary,
positive-int-or-null map numerics, int-or-null seam
counts with bool rejected, no negative trigger/segment
counts). `SigilGuardsTest` +5.

After R47, every chapter except E4 is
structure-re-derived in `check` (E1, E2, E3, E5, E6,
DOOM2, NRFTL, PLUTONIA, TNT, RUST). E4 alone remains
uncovered, solely because its lane is flag-excluded.

## Integration

Shared clone verified clean, local = remote =
`9172fb0` before edits. E5/E6 patch (13,010 B, 287
lines, sha256 8cd4a756…) `git apply --check` clean and
applied verbatim. Feat `e1656b5`: 2 files
(`scripts/auto_stitch.py`, `scripts/test_auto_stitch.py`),
+257/−2, check-side only, no compile-side change, so
compiled manifests/census are structurally unchanged.

## Verification

- Python full suite integrator-run: **192/192**
  (scripts 91 + tools/qa 43 + tools/corpus-oracle 58;
  187 base + 5 new `SigilGuardsTest`).
- QA D15: `docs/qa/runs/2026-12-22_swarm-r47.json`,
  one JSON per run, qa_validate run on it.
- JVM: no Kotlin touched and no Java toolchain on
  this VM (integrator did not re-run JVM locally);
  834/834 stands from base, verified via CI 8/8 on
  the pushed head.
- Census NOT re-measured: GREEN0/YA111/RED117
  denials767 clusters85 k=0 stands; default-fixture
  compile totals unchanged (GREEN0/YELLOW115/RED113,
  196 maps / 30 ops / 228 seams, 696 denials — not the
  official census).
- Corpus 0/8, demo-sync parked not closed, NOT
  claimed; anchor `5eefbb22` unchanged; D5 FULL
  10823 parked.
- Device: R47 head device UNTESTED; an earlier APK
  was installed/tested by Glenn and his 21 Dec
  screenshots (VOID AIRLOCK NOT GRAFTED) stand —
  neither is flattened into a claim about this head.

## Honest limits / Glenn calls

- Check-side structural guards only: bucket/geometry/
  headroom truth for mainline E5/E6 seams still rests
  on census evidence + generic check rules; no
  real-pack census read or re-measured, no graft
  claimed. E5/E6 secret hosts stay unverified/
  fail-closed by design.
- E4 still lacks chapter-structure re-derivation —
  its R47 lane is flag-excluded (probe untouched, no
  patch, no retry; exact flag ID not exposed to the
  lane/integrator). Every other chapter is covered.
- PR #11 merge is Glenn's call — not merged.
- Device airlock walk/HUD check at R47 head owed.
- R45 reviewer flag
  `call_01a29cbdb7fa70fbb61f028bf75d22d1` still owed —
  no R45 reviewer PASS is claimed here.
- Device-package flag
  `call_01a299bf1a2c7737998fe18feac2888b` untouched.
- Rollback: revert feat `e1656b5` plus this docs/QA
  commit.
