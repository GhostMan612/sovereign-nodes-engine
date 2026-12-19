# D5 integration — d3far256 + jhnonproj kept (Glenn, 17 Dec 2026)

Glenn decision: keep the candidate, accepting the 2 census-explained
stuck cells. Integrated into production `Simulator.kt` on PR #11
(engine baseline cc7c979 + round docs 43976e4). Corpus remains
**0/8 — demo-sync NOT claimed.** New FULL ladder **9845** (was 6977).

## What changed (2 scoped forms, clean-room original code)

1. **d3far256** (`spawnProjectile`): monster projectiles
   (`ownerId >= 0`) launched beyond 256 horizontal units use the
   3D distance `sqrt(distSq + dz²)` as momentum denominator (XY
   and Z). Player projectiles and near shots keep the horizontal
   denominator exactly.
2. **jhnonproj** (chase decision): at a decision step,
   non-PROJECTILE monsters consume `justHit` before the chase
   step. Projectile-kind monsters retain retaliation state.

## Verification (explicit demo run, integrated build)

FULL deaths baseline → integrated, zero death regression:
E1M6 739→739, E2M4 253→253, E3M9 1659→**2091**, E4M6 604→604,
MAP03 922→922, MAP10 1817→**4253**, MAP22 473→473, MAP23 510→510.
**FULL 6977 → 9845 (+2868)**, k57/s144/st257/i81.

PLAYER_ONLY 199/932/77 and WAKE 40/165/1475/96 — identical
aggregates to pairing baseline (round33: byte-identical md5
33ece826/c4f7db50). E1M1 walk output identical to pairing
baseline; anchor `5eefbb22…` unchanged. Suite **209/209**.
Eyes MAP10 DEMO2 --eyes-every 500: contact sheet read, visually
normal, DEATH@4253, FIRST-DAMAGE@782.

## Accepted regression cells (census, round34)

E3M9 stuck 125→131 (pre-death path divergence, gained-window 0);
MAP10 stuck 33→93 (58 in gained survival window — PLAYER_ONLY
pays 72 stuck in that window; demo-intrinsic, exposed by living
longer, not new blocking). Strict survivor rule as written was
not met; keep is Glenn's explicit call on census evidence.

## Rollback

Revert this integration commit; baseline returns to FULL 6977.
