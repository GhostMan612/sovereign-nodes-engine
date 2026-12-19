# Clean-Room Protocol — Sovereign Nodes Engine Phase 01

Decision: Glenn, 13 Dec 2026 — Route B clean-room reimplementation,
Phase 01 authorized in this repository. This supersedes ADR-SNE-002 HOLD
and the earlier UZDoom-base recommendation.

## Rules

1. **Never read or copy** linuxdoom, Chocolate Doom, doomgeneric, Mocha
   Doom, Managed Doom, GZDoom/UZDoom, KEX, or any GPL Doom source or code
   snippets during the build.
2. **Allowed sources only:** format/behavior documentation (Unofficial
   Doom Specs, DoomWiki format and gameplay prose/tables — never code
   listings), the CC0 ID24 specification documents, inspection of WAD data
   Glenn lawfully owns, black-box observation of existing ports running,
   demo files as behavioral evidence.
3. **Per-module source log:** every module records which document or
   observation each behavior came from (docs/clean-room/SOURCE-LOG.md).
4. **Original structure and naming.** General Doom knowledge in a
   builder's training cannot be un-known; clean-room here means no source
   consultation or copying during the build and documented provenance —
   the same posture as the fleet REA program. Not a blank-mind claim.
5. **No commercial WAD data in the repo or public builds, ever.**
   Synthetic fixtures only in tests. Glenn's own WADs belong to the
   `personal` build flavor on his machine, never pushed or shared.
6. Engine license is Glenn's to choose; not yet chosen. No license file
   is added by M0.
