# UltraDooM Original Level Design — Complete Plan + First Level

**Date:** 16 Dec 2026 · **Status:** plan + first playable prototype built
(`~/workspace/ultradoom-first-level/`). Director KEPT (Glenn, 16 Dec 01:29):
built-in engine-core, authored anchors/presets are its inputs.
Sources: encyclopedia ch.06, Operations v2 (director correction banner),
research library design shelf (Romero principles, WAD Designers' Handbook,
E1M1 analysis, Freedoom manual). No official geometry anywhere below.

## 1. The two level families (don't confuse them)

| Family | What | Geometry source | Rule |
|---|---|---|---|
| **Campaign MegaWar** | 196 official maps, ~30 Operations, seams | Glenn's WADs, laptop bake | Faithful layer untouched; overlays removable; numbers-only seam atlas crosses to repo |
| **Original levels** | UltraDooM-original + Sovereign Nodes chapters | Ours, authored/generated | Metrics-only wall: aggregate ratios from Freedoom/official study, layouts never copied |

This plan is the original-level family. It reuses Operations pacing,
director anchors, death-restart-Operation, corpse-drop, and the validation
harness — same grammar, our maps.

## 2. Design grammar (the formula)

Every original level is built from seven sentences (ch.06 §3), in this
order of design — topology before geometry, always:

1. **Topology graph first.** Start → hub → key branch → locked gate →
   arena → optional secret branch → exit. Loops beat dead ends; the
   player is shown the locked door (or its colour) before the key.
2. **Key hunt as pacing.** 0-key = sprint/arena, 1-key = standard
   mission (6–9 min), 2–3 keys = expedition/finale. Alternate inside an
   Operation; never stack three expeditions.
3. **Return trip recontextualised.** After the key: shortcut opens,
   lights change, or director wave re-casts a known room. Backtracking
   through unchanged empty space is a defect.
4. **Traps are fair.** Take-the-thing-the-room-answers, always with a
   movement escape that isn't a corner; no hitscan crossfire phone booths.
5. **Arenas are strafing geometry.** Cover breaks line-of-sight, loop
   path exists, entries controlled, exit fought toward. Size scales with
   projectile density.
6. **Economy is a budget.** Pistol-start viable, always. Ammo types pace
   weapon rotation; health before = preparation, inside = risk route,
   after = relief. Secrets pay, skipping never punishes, required items
   never in secrets.
7. **Space reading.** Each area: distinct height/light/texture/sky;
   landmarks; sightline previews of later space (window to exit room,
   ledge over start).

Romero checks (research shelf): change height/light/texture often enough
that no two consecutive rooms read the same; every area earns its place
with a fight, a secret, a view, or a decision; if a room is only a
corridor, shorten it or arm it.

## 3. Room archetypes (parameterised templates)

| Archetype | Size band | Height | Light | Anchors | Teaches/tests |
|---|---|---|---|---|---|
| Dock/start | 384–640² | 112–144 | 176–208 | 0–1 | first contact ≤512u, weapon visible |
| Corridor fight | 128 wide | 96–128 | 128–176 | 1 | hitscan vs projectile read |
| Hub atrium | 512–768² | 160–256/sky | 192–224 | 2 | route choice, landmark |
| Key chamber | 384–512² | 128–192 | 144–192 | 1 (key-grab) | ambush fairness |
| Arena bowl | 640–1024² | 192–320/sky | 176–224 | 2–3 | strafing loop, cover |
| Sniper gallery | long sightline | tiers | contrast | 1 | cover-to-cover |
| Trap room | 256–384² | varies | drops | 1 | movement escape |
| Resource cache/secret | 128–256² | 96–128 | dimmer | 0 | telegraph reading |
| Boss/elite pit | 768²+ | 256+/sky | dramatic | 2 + elite slot | finale tenant |
| Seam chamber | 128×256 | matches fiction | matches | 0 | no pickups/monsters/secrets |

Theme kits skin archetypes (techbase / hell-marble / city / Io-industrial /
forge / Sovereign variants: burrow pit, consent gate, parcel anchor,
household hub). Era discipline: roster pools by chapter band; Hell
Escalates only where locked; HP/TTK never inflate — density and
composition answer the arsenal, not sponge.

## 4. Encounter + director design (director kept)

- **Authored placement = lean-PPS truth.** The level must play well with
  director budget 0. Director only adds pressure for heavy arrivals.
- **Anchors authored per level** at trap closets, teleport destinations,
  arena entries, key-grab points, return-trip rooms. Each anchor:
  trigger, cap_alive, cap_hitscan, budget by PPS bucket
  (lean 0 / standard / heavy / arsenal-complete), role pool by era.
- **Hard rules (tested, ch.06 §11.5):** never block exits/keys/switches;
  nothing spawns in sightline, seam chamber, or key/exit/secret tile;
  awake + projectile caps for Moto-class hardware; summoner/arch-vile/
  hitscan role caps; economy floor caches so lean arrivals never
  soft-lock; deterministic seed+bucket+mission in save/demo header;
  no geometry edits ever — unspendable budget logs, map doesn't bend.
- **Counter-composition:** rocket-heavy → fast closers; cell-heavy →
  dispersed/teleporting; hitscan-heavy → projectile curtains. Composition,
  never immunity.
- **Elites:** named-elite slot closes every Operation and Master branch;
  one per finale + honour guard from budget. Trophy accounting.
- **MegaWar quotas:** every roster monster spread across the war, share
  caps/floors, harder monsters later per Operation and per band,
  pairing rotation so fights don't repeat one recipe.

## 5. Operation-level pacing for original chapters

Operation = level (death restarts it, corpse-drop timer, keys never drop).
Original chapter = 5–7 missions: opener (0–1 key, teaches theme) → rising
middles (alternate key counts) → set-piece/branch opportunity → finale
(named elite, hardest last, repeat cost = time × difficulty budgeted).
Bridge Operations sanctioned at story turns. Secret branches use the four
Master peppering seam types (secret-in-secret, built-on annex, nested,
dual-door) — whisper→sigil→scar discovery, skip-never-punishes,
anti-softlock, Classic Seam toggle.

Modes: Classic = authored placement, pistol-start chapters, director off.
Continuous/Arcade = carryover + toll + director. Power Fantasy = carry
everything, no toll, no director. Permadeath orthogonal. Display:
HD/FHD widescreen default outside Classic/strict; strict 320×200 golden.

## 6. Production pipeline (swarm, Glenn curates)

1. **Metrics study** (script, Freedoom on VM): room area/height, corridor
   width, door/key/secret spacing, monster HP per 10k u² by skill,
   economy ratios, light histograms, loop ratio. Ratios cross the wall.
2. **Topology graph** generated/authored per chapter slot; validated
   before geometry.
3. **Geometry** from archetypes + theme kit, seeded deterministic;
   engine-native ID24-shaped data, WAD export for compat testing;
   top-down editor for hand-finishing.
4. **Validation harness (no exceptions, green report attached):**
   reachability incl. key/door state search + secret reachability +
   no-softlock; bot playthrough skill 2 + 4 with death heat-map;
   economy audit (secret rewards excluded from required budget);
   performance (visplane/drawseg, tic cost, awake caps); determinism
   (replay hash, director-off clean, same-seed byte-identical).
5. **Swarm production:** parallel agents, one chapter slot each,
   candidates → validate → hand-finish best seed → PR + report.
   **Glenn curates keep/remix/reject; swarm never merges its own levels.**
6. **Playtest gate:** Glenn + brother on Moto; feel calls (toll, timer,
   budget buckets, elite tuning) are playtest constants, labelled assumed
   until then.

## 7. First level — UD01 "Cold Open" (built)

Original 1-key techbase mission proving the whole loop end-to-end:
start dock (first contact, secret telegraph north wall) → corridor →
sky hub atrium (crate cover, route choice) → north key chamber
(blue key, ambush) / south armory loop (shotgun, demons, green armour) →
blue door (shown from hub before key) → exit hall finale (Hell Knight +
imps, exit switch). One secret (blue armour + shells, misaligned-texture
telegraph + secret-flag door). Four director anchors authored
(hub-entry, key-ambush, armory, exit-finale) with PPS budgets and caps.

Prototype: `~/workspace/ultradoom-first-level/ud01-cold-open.wad`
(MAP01 PWAD, original geometry, texture/flat names only — Freedoom
supplies assets for test; builder `build_level.py` regenerates it
deterministically, validator `validate_level.py` is harness v0:
key/door reachability BFS, exit-blocked-without-key proof, secret
reachability, economy audit, anchor caps).

Honest limits: rectangular-sector prototype (no stairs/lifts/teleports
yet — archetype v0), economy deliberately generous (director heavy
budgets are the sink), bot playthrough + Glenn playtest still owed,
Android render of this map untested (BLU B160V slow/choppy + debug
overlay covering lower screen is a shell/display issue, separate leg).

## 8. Acceptance — Glenn playtest

- [ ] Load UD01 (PWAD over Freedoom2 or bake path), pistol start, skill 4:
      completable, blue key gates exit, secret findable, exit switch ends.
- [ ] Feel: first contact timing, hub route choice readable, key ambush
      fair, armory loop worth it, finale pressure right for opener.
- [ ] Director heavy-arrival run: waves add pressure, exits never blocked.
- [ ] Calls queued: theme for first original chapter, mission length
      target, secret density band, elite naming, BFG cores, Arcade naming.

## 9. Next build order

1. Bot playthrough in harness (walk script → levelComplete proof).
2. Archetype library as data (stairs/lift/teleport/door variants).
3. Metrics study script on Freedoom → formula constants replace assumed.
4. Generator v0: topology graph → archetype geometry, seeded.
5. Original chapter 1 slot plan (5–7 missions) for Glenn curation.
