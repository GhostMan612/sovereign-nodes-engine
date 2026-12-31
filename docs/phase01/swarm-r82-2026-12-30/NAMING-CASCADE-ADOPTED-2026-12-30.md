# Naming cascade adopted — E7M1 onward (30 Dec 2026)

Decision: Glenn you-decide-best; Phoenix adopted option A
of `~/workspace/naming-cascade-2026-12-30/SPEC.md` — the
Op15 NR lump is **E7M1/OPSEAM19, not E8M10**. E8M10 breaks
the `E[1-9]M[1-9]` ExMy shape the engine's marker/music/sky
name tables assume; E7M1 fits with zero engine widening and
follows the recorded scheme E8M1–E8M9, then E7M1–E7M9.
Route B clean-room; no Freedoom; no WAD/vault material.

Rules: OPSEAM numbers never renumber once assigned/baked —
the lump-name and OPSEAM series are decoupled forever.
E8M2–E8M9/OPSEAM11–18 stand as assumed in the host preps.
Every assumed name from the NR lump onward moves to the E7
run, sequentially, OPSEAM unchanged:

| Op | Lump | Facts | Origins |
|---|---|---|---|
| Op9 | E8M2 | OPSEAM11 | E6M1,E6M2,E6M3,E6M4 |
| Op10 | E8M3 | OPSEAM12 | E6M5,E6M6,E6M7,E6M8 |
| Op11 | E8M4 | OPSEAM13 | MAP01..MAP07 |
| Op12a | E8M5 | OPSEAM14 | MAP08..MAP11 |
| Op12b | E8M6 | OPSEAM15 | MAP12..MAP14 |
| Op13 | E8M7 | OPSEAM16 | MAP15..MAP20 (+MAP31/MAP32 nested) |
| Op14 | E8M8 | OPSEAM17 | MAP21..MAP26 |
| Op15a | E8M9 | OPSEAM18 | MAP27..MAP30 |
| Op15b | **E7M1** | OPSEAM19 | NR1,NR2 |
| Op16 | **E7M2** | OPSEAM20 | NR3,NR4 (NR9 secret singleton) |
| Op16 | **E7M3** | OPSEAM21 | NR5,NR6 |
| Op16 | **E7M4** | OPSEAM22 | NR7,NR8 |
| Op17 | **E7M5** | OPSEAM23 | PL01..PL07 |
| Op18a | **E7M6** | OPSEAM24 | PL08..PL11 |
| Op18b | **E7M7** | OPSEAM25 | PL12,PL13 |
| Op19 | **E7M8** | OPSEAM26 | PL14,PL15 (+PL31/PL32 nested singletons) |
| Op20a | **E7M9** | OPSEAM27 | PL16..PL20 |
| Op20b | **MAP33** | OPSEAM28 | PL21,PL22 |
| Op21 | **MAP34** | OPSEAM29 | PL23..PL28 (+PL29/PL30 singletons) |
| Op22a | **MAP35** | OPSEAM30 | TN01..TN03 (TN04 Wormhole singleton) |
| Op22b | **MAP36** | OPSEAM31 | TN05,TN06 |

Superseded assumed names, never to use: E8M10 (=E7M1),
E8M11 (=E7M2), E8M12 (=E7M3), E8M13 (=E7M4), E8M14
(=E7M5); also the pre-Op12-split stale pair Op12 single
E8M5/OPSEAM14 [MAP08..MAP14] and Op13 E8M6/OPSEAM15.
Historical round/QA records keep the names as written at
the time; this table is the current accounting and wins
over hallway reports alone (off by one from Op13 on if
the Op12 split is missed).

## After E7M9: MAP33 onward (R84, Glenn: you decide)

E7M9 (Op20a, OPSEAM27) is the last E7 name. **Every merged
lump after it is MAP33, MAP34, MAP35, … sequentially in
bake order, OPSEAM continuing decoupled** (MAP33=OPSEAM28,
MAP34=OPSEAM29, … Op21 measured R85 as MAP34 +
PL29/PL30 singletons, Op22 as MAP35 + TN04 singleton +
MAP36, Op23 MAP37 + TN12 singleton, Op24 MAP38 +
TN31/TN32 singletons (R86), Op25 MAP39/MAP40/MAP41 +
Op26 MAP42/MAP43 (R87; TN26 altitude-virtual inside
MAP42, Trapped on Titan branch singleton off TN27),
then rest of TNT,
Legacy, Master Trials ending ~MAP53–MAP63). Splits consume
one extra MAPnn+OPSEAM pair; secret/branch singletons keep
origin spelling (PL31, TN31, LR15, …) and consume neither.
**MAP99 is reserved, never assigned** (virtual-seam
prototype marker; permanent unknown-map example for the
music/sky fail-closed tests). E0M1–E0M9 was rejected:
`E0M1` matches neither marker regex (`E[1-9]M[1-9]` /
`MAP[0-9]{2}` in `Wad.kt`), so it would cost engine
widening and buy only nine names before the same cliff —
the R82 zero-widening logic that killed E8M10. MAP33 needs
zero widening: marker-visible today, music fails closed to
the per-lump override merged lumps already use, sky falls
to UMAPINFO `skytexture` plus a Renderer fallback line per
lump. Plutonia/TNT/Legacy origins must never be spelled
MAPnn (PL/TN/LR spellings), or they collide with Doom II
origins and then with MAP33+ merged lumps. No second
prefix decision exists in this campaign (capacity
MAP33–MAP98). UMAPINFO chain writes once as
…E7M8 → E7M9 → MAP33 → MAP34 → …

Still open, independent of this decision: NR origin
spelling NR1/NR2 vs MAP01/MAP02 vs LEVEL1/LEVEL2 (Op15
host prep). Nothing here is baked/registered yet
(definitions stop at E8M1/OPSEAM10), so this rename is
docs/prep/plan text only — no rebake, no pack change.
Builder/host handoffs use the table above verbatim.
