# Round 80 — nested secret chain, Op15 measured, re-census verified, shots through Eyes (29 Dec 2026)

- Integration base `f5d6dde` (draft PR #11; R79 `76fd07b`
  plus corpse floor/frame fixes `5032f13`/`a486efb`/
  `f5d6dde` already on the branch). Merge is Glenn's call.
- Lane A (Op13 nested secret chain): cherry-picked
  `7272680` as `366d8ab` — generic
  `NestedSecretSnapshotChain` in host routing. Root frame
  holds the merged-lump snapshot at its secret exit; a
  nested secret leg (MAP15 -> MAP31 -> MAP32, both returns
  to MAP16) pushes a marker frame so the root survives the
  crossing untouched; either return landing unwinds the
  chain exactly once. Push-root/descend/pop/unwind fail
  closed without mutation on overflow, underflow, or
  return-origin mismatch. Single-secret lumps keep
  root-only behaviour. Lane-local kotlinc 38/38; Gradle/CI
  is the authority after push.
- Lane B (Op15 measured, docs only): MAP27-30 + NR1-2,
  two lumps never one — [MAP27-30] 2,936 lines / 530
  sectors, [NR1-NR2] 5,654 / 1,245; no secret in band;
  MAP30 has no exit line (boss-brain death gate into the
  virtual bridge to NR1); hardest joins MAP28>MAP29 +648
  rise and NR1>NR2 tunnel-out. Naming E8M9/OPSEAM18 +
  E7M1/OPSEAM19 — adopted 30 Dec 2026 (Glenn
  you-decide-best; Phoenix option A, not E8M10; see
  `docs/phase01/swarm-r82-2026-12-30/`). Full table
  outside git:
  `~/workspace/hallway-op15-2026-12-29/REPORT.md`, board
  `2617e3c4`; Op14 host prep
  `~/workspace/op14-host-prep/SPEC.md` (E8M8/OPSEAM17
  assumed, single lump, no secret). Claude builds the
  merged-map hallways; host integration later on Glenn yes.
- Lane C (re-census VERIFIED): producer regenerated from
  the vault packs and persisted outside git
  (`~/workspace/r79-final4-2026-12-29/`, aggregate only).
  Final-4 conversion confirmed on the full real pack:
  **GREEN 0 / YELLOW-AIRLOCK 120 / RED 108** (all
  structural), clusters **76**, denials **786**
  correct-field / **787** legacy counting. Baseline
  buckets/clusters exact vs R71 (YA116/RED112, clusters
  80); baseline denials **790** correct / 791 legacy —
  the extra legacy denial is one spurious
  `G-PORTAL-SECRET` from the carried tag-9-vs-special-9
  field defect on TNT MAP05>MAP06, unrelated to the
  final-4. Controls: stripped evidence and literal
  units-only overlay both fail closed YA116/RED112.
  `AUTO-STITCH.md` census text updated to verified.
- Lane D (eyes re-walk + shots fix): eyes re-walk 6/6
  FINISHED with sky + view weapon + status bar visible
  (proof outside git:
  `~/workspace/eyes-rewalk-2026-12-29/contact-proof.png`,
  no frames in repo/Drive). Bug found: test-player
  `Shots.kt` rendered via bare `Renderer.render`, dropping
  weapon, status bar, and declared UMAPINFO sky. Fixed:
  shots compose through `Eyes.renderFrame` (new
  camera/viewport parameters, 960x540 + custom cameras
  preserved) with Walk-style UMAPINFO wiring — sky-only
  entry, because the test-player sim is ID24-active and a
  full entry's boss actions/music would diverge the replay
  from the recorded route (Walk can pass the full entry:
  its sim is VANILLA_STRICT, inert). Pinned by
  `HeadlessSkyWeaponTest` custom-camera/viewport test:
  pixel-equal to manual host composition, differs from
  bare render, sim hash untouched.
- D5 FULL **10524**, corpus **0/8** — demo-sync not
  claimed. No WAD/built-map/music/frame binary in diff;
  aggregate geometry only; no workflow edits.
