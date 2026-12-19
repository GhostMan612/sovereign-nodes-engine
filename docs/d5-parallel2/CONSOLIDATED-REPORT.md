# D5 Lanes F–K Consolidated — 16 Dec 2026 (resume complete)

Corpus **0/8**, ladder **6977**, PLAYER_ONLY 198/1004/70, WAKE 40/163/1490/95.
**Zero survivors, no combined test licensed.** No push/merge/commit, main clone untouched.
Glenn go-ahead past flags executed; no new flag tripped in resume. G first worker
restart-errored, recovery completed. J result stands from first wave.

- **F census:** diagnostic, ladder byte-identical. No shared event class ≥4/8 before
  first use-miss/stuck anchor: movers/teleports/pickups/keys/specials 0/8 windows.
  First miss is detection not divergence (184–592u from special); sector-stall onset
  precedes miss 6/8, stall windows show z/airborne 5/8. Vertical signal rises.
  `lane-f-census/LANE-REPORT.md`
- **G movers:** baseline exact, 16 levers all byte-identical PLAYER_ONLY — mover
  timing closed, consistent with F. Prior draft claims unsupported by its logs,
  discarded in recovery audit. Audit discrepancies (stairs chain/speed, blaze/fast
  speeds) retained as correctness findings, not desync levers. `lane-g-movers/`
- **H ticcmd/init:** baseline exact, 7 forms zero survivors — delay/advance alignment,
  use/weapon held edges, spawn z, coop spawn, header flags audit-closed (all zero).
  Rank-3 closed. `lane-h-ticcmd/`
- **I boundary/vertical:** baseline exact, 8 forms zero survivors — BSP tie, blockmap
  order (load-bearing), trunc-vs-floor, half-step threshold/division (sub-metric),
  step-down settle falsified hard, teleport forms unexercised. `lane-i-boundary/`
- **J pickup/data (first wave, stands):** pickup square bbox PLAYER_ONLY survivor
  198/1004/71 but WAKE mixed — bracket candidate only, not kept. `lane-j-pickup/`
- **K thinker/LOS:** baseline exact, ranks 7–8 zero survivors — thinker reverse,
  RNG index ±1, LOS bbox, REJECT inert, sound bracketed both directions, ambush
  forms falsified (ambushnever closest, kills 39). `lane-k-thinker/`

Combined survivor: none licensed (J bracket WAKE-mixed alone). Desync elsewhere:
continuous + event classes now broadly closed; remaining signals are sub-metric/
bracket forms and the stall-anchor vertical window.

## Next wave proposal — 8 lanes (Glenn: 8 variations per wave)

Ranked, each isolated clone, PLAYER_ONLY/WAKE survivor rule, FULL falsification,
RSI mini-section per lane report:
1. Stall-anchor census II + vertical settle forms (z/airborne 5/8 signal)
2. Pickup square-bbox bracket × thing push-out pairing (J + round-31 signal)
3. Ambushnever bracket × wake-order pairing (K closest form)
4. Half-step division sub-metric × boundary pairing (I hash-differing form)
5. Spawn-z/items signal × init pairing (H items 72 mixed form)
6. Blockmap/line iteration order documented variants (I load-bearing order)
7. Friction/momentum rounding audit forms (continuous residual)
8. Solid-thing contact forms, MAP22 window (F 1/8 contact, round-27 overlap)

## RSI review (Glenn-ordered)

- Learned per lane: F detection≠divergence, stall anchor better; G unsupported
  draft claims caught by log audit; H corpus header flags all zero by construction;
  I blockmap order load-bearing, half-step division sub-metric; J bracket-only
  survivor discipline; K sound/REJECT bracketed closed, ambushnever closest.
- Repeated friction: execution-risk flags on clone/inspection (4 lanes first wave),
  restart-drain worker errors (K first, G resume), unsupported verdict rows (G draft).
- One bounded workflow revision: lane reports must md5-compare every exp log vs
  baseline before writing verdict rows (adopted from G recovery; prevents
  unsupported claims). Metric: unsupported-claim count per wave, target 0.
- Metrics this wave: lanes completed 6/6 (F,G,H,I,J,K), flag stops 0 in resume
  (4 in first attempt), restart errors 2 recovered, survivors 0, bracket
  candidates 3 (pickup bbox, ambushnever, half-step division).
- Builder ≠ reviewer: consolidation by coordinator from lane reports/logs, no
  lane graded its own survivor claim; no self-grading — corpus 0/8 stands plain.
