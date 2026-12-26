# UltraDooM / Sovereign Nodes Engine — Round 54 integration

Date: 2026-12-23 (CST). Base `cd20773` (R53 head, draft
PR #11, JVM 868 via CI, Python 233/233, census
GREEN 0 / YELLOW-AIRLOCK 111 / RED 117, corpus 0/8
demo-sync PARKED, D5 FULL 10823 parked). Feat `c7ed7b7`
(on top of parallel R55 `8437e63`). Glenn approved adding
the test player to the repo. No WAD/built map/pictures in
git, no BYO, no workflow edits. Census NOT re-measured.
PR #11 merge remains Glenn's call — not merged.

## Test player (tools/test-player/)

- Walk/switches/saves/shots/view tools + README, original
  work, no WAD data in folder; user brings own DOOM.WAD,
  results folder must lie outside every git repository.
- Verified integrator-run from vault IWAD, exact README
  numbers: E2M3 FINISHED 1834 tics; E9M1 FINISHED 34763
  tics, switches 218 same / 0 not, 10/10 teleporters.
  Re-verified after reviewer fixes: E2M3 1834 exact.
- Independent reviewer FAIL findings gated before commit:
  output guard now fails closed (inside .git, bare repo,
  git missing, inherited GIT_DIR all refused, nothing
  created); map-name and WAD-derived join-name traversal
  refused/sanitized; viewer shot/save confined to the
  output copy; viewer check/unknown/refused exit 1 per
  README contract; pre-planted child symlinks refused;
  fixed-path compiler fallback removed; git listed as a
  requirement.
- Python scripts 130/130 integrator-run; JVM suite
  unchanged (no engine source touched), CI on head.
- Rollback: revert `c7ed7b7` plus R54 docs/QA commits.
