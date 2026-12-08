# Handbooks — sovereign-nodes-engine

Masterbook cheat-sheet library for this repo (Codex Brain). Each set is placed
by its own draft PR; this index is cumulative — merged entries accumulate here.

| Set | File | Drive version | Status |
|---|---|---|---|
| Open-Source Licensing, Commercial Compliance & SBOM Governance | `oss-licensing-sbom-v1.2.pdf` | v1.2 | placed (this PR) |

## Errata (read before trusting the PDF)

- C1 NOT fixed in v1.2: the book still labels JUCE GPLv3 ("Dual-licensed frameworks (JUCE/Tracktion GPLv3 vs. Commercial)"; "Frameworks like JUCE or Tracktion Engine offer GPLv3 (not AGPLv3 — no SaaS network-use trigger)"). JUCE 9.0.5+ is AGPL-3.0-only. Read every JUCE/GPLv3 line in this book as AGPL-3.0-only.
- C3 NOT fixed in v1.2: the book still prints `scanners: "license"` with `severity: "HIGH,CRITICAL"`. Do not attach severity to license findings.

## Source

PDF verified against the Drive "coding cheat sheets" folder (live 8 Dec 2026): md5 `490cc606ee65fd35da28d4e8a7791272`. Placed 8 Dec 2026 under Glenn's order "Place everything in every repo everywhere". Draft PR — this repo has no CI, so nothing here is verifiably green and nothing merges.
