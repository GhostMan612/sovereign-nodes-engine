# D5 integration — el-top44 (round 39 strict survivor, integrated round 40)

Phoenix call under Glenn's rounds 39-40 go-ahead (integrate only
if census-justified): el-top44 met the strict-survivor bar, so it
is integrated. Corpus remains **0/8 — demo-sync NOT claimed.**
FULL ladder **10091 -> 10158 (+67)**.

## What changed
Production `Simulator.kt` attack execution: exec-LOS target point
of the integrated el-gt256-player gate raised z+41 -> z+44 (one
constant + comment). Near/monster-target attacks unchanged.

## Verification (integrated build, explicit demo run)
FULL 798/253/2091/626/989/4409/482/510 = 10158, k64/s155/st390/i90,
md5 b521150e byte-identical to round 39 lane candidate. Zero death
regression, zero regression cells. PLAYER_ONLY 33ece826 and WAKE
c4f7db50 byte-identical to 10091 baseline; selector el-top41
reproduces old base dfb80475 (rollback proof). Suite 209/209.
E1M1 anchor 5eefbb22 tic1244 HP100 kills5/17 unchanged.

## Census / caveat
Round 39: MAP03 stream identical to t478; one zombie exec dist466
LOS true@z41 -> false@z44, blocked by the gt256 gate; E1M6 census
byte-identical. Single-exec needle fragility stated; sign stable
z44-48, cell cleanliness z44-45.

## Rollback
Revert this integration commit; z returns to 41, FULL 10091.
