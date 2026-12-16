# 09 — Sources and Clean Room

> **Project:** UltraDooM / Sovereign Nodes Engine  
> **Route:** Route B clean-room reimplementation in pure Kotlin for native Android  
> **Distribution posture:** Personal, private, baked-in build for Glenn and his brother. No bring-your-own-WAD flow, no WAD import, no Storage Access Framework picker for game data.  
> **Status of this chapter:** Normative project policy. Where this chapter says *never*, it means never without a new, explicit decision from Glenn recorded in the project record — not a contributor's judgement call in the moment.

This chapter is the provenance rulebook for the whole encyclopedia and for the engine it describes. Every other chapter makes claims about formats, behaviour, timing, rendering, sound, and compatibility. This chapter defines where those claims are allowed to come from, how they must be logged, how honestly their limits must be stated, and where commercial game content may and may not live.

The short version:

1. **We implement from specifications, documentation, data inspection, and black-box observation — never from other people's engine source code.**
2. **Every module carries a source log.** A behaviour with no logged source is an assumption, and must be labelled as one.
3. **Commercial WADs and commercial music never enter git and never enter a public APK.** They live in a private Drive vault, are baked in on Glenn's laptop, and reach only the personal phone pack.
4. **Freedoom is a workspace-only verification tool**, not a shipped asset and not a substitute licence for anything.
5. **The engine's own licence is undecided.** MPL-2.0 is the Lane B research recommendation; no licence file exists yet, and none is added without Glenn's decision.

---

## 1. What "Route B clean room" means here

Route B is a clean-room reimplementation: the engine is written from public format specifications, reference documentation, inspection of data files Glenn lawfully owns, and observation of the game's externally visible behaviour (including recorded demos as behavioural evidence). It is *not* a port, *not* a translation, and *not* a re-typing of any existing Doom engine in Kotlin.

That distinction matters in practice, not just in principle:

- A port starts from existing code and changes its language or platform. Route B starts from a specification and writes original code.
- Renaming variables, restructuring functions, or paraphrasing another engine's logic line-by-line is still copying. It is prohibited even if no literal text survives.
- If the only way to answer a question is "look at how engine X does it in code," the question stays open until it can be answered from an allowed source, from data inspection, or from black-box testing — or it is recorded as **undocumented** (see §13) and decided as an original design choice.
- Compatibility is a *behavioural* target, proven by tests and demos, not a *textual* target proven by resemblance to someone else's implementation.

The personal, private nature of the build does not relax these rules. The clean-room discipline is what keeps the Sovereign Nodes Engine reusable as Glenn's own engine underneath future Sovereign Nodes work, and what keeps a future public release — under the public-clean name, see §10 — legally and ethically straightforward.

---

## 2. Forbidden sources: never read, never copy

The following are **never** to be read, copied, paraphrased, translated, or consulted for implementation detail while working on this engine. This list is illustrative of a class, not exhaustive: any Doom-engine source code, from any author, in any language, is forbidden unless Glenn explicitly reclassifies it in writing.

| Forbidden source | Why it is on the list |
|---|---|
| **linuxdoom** (the original id Software Doom source release) | The canonical GPL source. Reading it is the exact contamination Route B exists to avoid. |
| **Chocolate Doom** | A faithful source port; its code embodies the original behaviour in readable form. |
| **doomgeneric** | A minimal porting layer derived from the original source. Small does not mean clean. |
| **Mocha Doom** | A Java port. Especially dangerous here because Java-to-Kotlin resemblance makes accidental copying easy to miss. |
| **Managed Doom** | A C# reimplementation. Same reasoning: a managed-language port is still a port. |
| **GZDoom / UZDoom** | Large modern source ports with extensive original and derived code under mixed licences. |
| **KEX engine** (the Nightdive remaster engine) | Proprietary. No source is legitimately available; any leaked or decompiled material is doubly forbidden. |
| **Boom / PrBoom+ / MBF / DSDA-Doom** | The classic enhanced-engine lineage. Their *specification documents* may be allowed (see §3); their *code* is not. |
| **OPL emulator code** (any YM3812/OPL2/OPL3 emulator implementation) | Music synthesis must be written from chip documentation, not from an existing emulator. This is called out separately because audio code is often copied casually. |
| **GPL (or any copyleft) code snippets** from forums, gists, Stack Overflow answers, blog posts, or chat transcripts | A snippet's size does not change its licence or its provenance. "Just this one function" is how clean rooms die. |
| **Decompiled, disassembled, or leaked material** of any Doom executable or remaster | Not a specification, not documentation, and not ours to use. |
| **Code listings embedded in otherwise-allowed documents** | A wiki page or spec that prints an implementation listing is, for that listing, forbidden. Prose and data tables around it remain allowed (see §3). |

Two corollaries:

- **Do not "just check" a forbidden source to confirm a guess.** Confirmation from forbidden code contaminates the guess exactly as much as copying does. Confirm from a demo, a data file, or a specification instead.
- **Do not ask an AI assistant to recall forbidden code.** Prompting a model for "how does Chocolate Doom handle X in code" is reading the forbidden source by proxy. Ask what the specification says, or design a black-box test.

### 2.1 If exposure happens anyway

Accidents happen: a search result shows a code block, a link lands on a source file. The procedure is:

1. **Stop reading immediately.** Close the page. Do not scroll "to see how bad it is."
2. **Log the exposure** in the module's source log (§5): what was seen, when, how much, and which implementation area it touches.
3. **Quarantine the affected work.** Code written after exposure in the touched area is rewritten from allowed sources by someone (or some session) that did not see the material, or is re-derived and documented step-by-step from specification and tests.
4. **Tell Glenn.** Exposure is reported, never silently absorbed. The report is factual, not confessional: source, extent, affected module, remediation taken.

An honest exposure log protects the project. A hidden one endangers it.

---

## 3. Allowed sources

The following source classes are allowed. "Allowed" means they may be read, cited, and implemented from — subject to the citation and logging rules in §5 and §12.

| Allowed source | What it may be used for | Limits |
|---|---|---|
| **The Unofficial Doom Specs** | WAD structure, lump formats, level data, thing/line/sector definitions, texture and sprite formats. The historical foundation document for Doom data formats. | It is old and occasionally wrong or incomplete. Where it conflicts with data inspection or demo behaviour, the data and the demo win, and the conflict is logged. |
| **DoomWiki** — format and gameplay prose and tables | Format documentation, gameplay mechanics, monster/weapon/item behaviour, compatibility notes, historical context. | **Prose and tables only, never code listings.** If a page contains pseudocode or an implementation excerpt, that portion is skipped and treated as forbidden (§2). Data values in tables (damage ranges, speeds, frame durations) are facts about the game and may be used and cited. |
| **ID24 specification documents** | The modern id Software / Nightdive-era extended specification material, published as CC0 spec documents: extended map formats, new linedef/thing features, intermission and related definitions. | The *spec documents* are CC0 and allowed. The KEX engine that implements them is proprietary and forbidden (§2). Spec yes, implementation no. |
| **The MBF21 specification document** | The MBF21 feature specification as a *document*: what the features are defined to do. | Document only. MBF, PrBoom+, and DSDA-Doom code implementing MBF21 is forbidden. If the spec is ambiguous, resolve by black-box test or record as undocumented — do not resolve by reading an implementation. |
| **Chip documentation** | Hardware datasheets and programming references — for example YM3812 (OPL2) register documentation for FM music synthesis, and general MIDI/MUS format references. | Documentation and register maps yes; existing emulator code no (§2). Synthesis code is written from the register-level description of the chip. |
| **WAD data inspection** | Examining lump directories, level geometry, texture definitions, palettes, sound and music lumps in data files Glenn owns, to understand format and content behaviour. | Inspection of *data* is allowed; it is how formats are verified. Commercial data itself never enters git (§11). Inspection notes and derived *format* facts may be committed; extracted commercial assets may not. |
| **Black-box observation** | Playing the game, watching behaviour, timing events, measuring outcomes: how monsters react, how weapons feel, how doors, lifts, crushers, and teleporters behave. | Observation must be recorded as observation, with conditions, so it can be re-checked. Memory of "how it felt" is an assumption until measured. |
| **Demos as behavioural evidence** | Recorded demo files (.lmp) replayed or analysed as a record of inputs and expected outcomes; the strict demo-sync corpus is the project's hardest compatibility evidence. | A demo is evidence of behaviour, not a source of code. Demo-sync is never claimed until the corpus actually passes (see §13). |
| **Original game manuals and in-game text** | Intended behaviour, controls, story and level context. | Descriptive, not authoritative for mechanics; verify against observation. |
| **General computing references** | Kotlin/Android platform documentation, graphics and audio fundamentals, mathematics, file-format references unrelated to Doom engine code. | Ordinary engineering references are unrestricted. The restriction is on Doom-engine implementations, not on programming knowledge. |

### 3.1 The grey-zone test

When a source is not clearly on either list, apply three questions:

1. **Is it code, or does it contain code?** If yes, it is forbidden unless it is Glenn's own code in this project.
2. **Is it a specification, documentation, data, or observation?** If yes, it is probably allowed; log it.
3. **Would using it require trusting someone else's implementation decisions rather than a stated definition or a measured fact?** If yes, treat it as forbidden until Glenn rules otherwise.

When in doubt, do not read it. Record the question, proceed with an assumption labelled as such, and ask.

---

## 4. The honest training-knowledge limit

This section exists because pretending otherwise would be dishonest, and Glenn's standing rule is evidence-first with unsupported confidence labelled as such.

AI assistants working on this project — including the author of this chapter — were trained on large corpora that almost certainly included Doom source code, source-port code, and extensive discussion of Doom internals. A model cannot un-see its training data, and cannot reliably introspect whether a "remembered" constant, algorithm shape, or edge-case behaviour came from a specification, from general knowledge, or from memorised source code.

Therefore:

- **This project does not claim a legally pristine, provably uncontaminated clean room of the kind used in formal reverse-engineering litigation.** It claims a disciplined spec-first process with logged sources and behavioural verification. That is the honest claim, and it is strong enough for a personal engine intended to become Glenn's own reusable work.
- **Memory-only claims are labelled.** If a behaviour is implemented because "that's how Doom does it" and no allowed source has been checked, the source log entry says so, and the verification label is **assumed** or **undocumented**, never **verified**.
- **Spec-first derivation is the mitigation.** Wherever practical, the implementation is derived in the open: specification section cited, data inspected, test written, behaviour measured. A derivation that can be shown is worth more than an assertion of purity that cannot.
- **Suspiciously specific recall is a flag, not a shortcut.** If an assistant produces an exact obscure constant, table, or algorithm with no cited source, that is treated as potential memorised material: it must be confirmed from an allowed source or a black-box test before it is relied on, and the confirmation is what gets logged.
- **Human knowledge is treated the same way.** Glenn's and any contributor's long familiarity with Doom is valuable design input, but a remembered mechanic is still labelled by how it was verified, not by how confident the memory feels.

The goal is not to perform purity. The goal is that every load-bearing behaviour in the engine can be traced to a specification, a data file, a demo, or a measurement — and that anything which cannot be so traced is openly marked.

---

## 5. Source log requirement, per module

Every engine module (package, subsystem, or comparably sized unit) maintains a source log. No module is considered done — and no behaviour in it may be labelled **verified** — without one.

### 5.1 What the log contains

One row per implemented behaviour, format, constant set, or non-obvious decision:

| Field | Meaning |
|---|---|
| **Behaviour / claim** | What the code does, stated as a checkable claim. ("A door with this special type opens, waits, then closes" — not "door code.") |
| **Source** | The allowed source relied on, by name (§3), or "black-box observation," "WAD data inspection," "demo evidence," or "memory / assumption." |
| **Locator** | Section, page, table, lump name, demo file, or test name precise enough for another person to find the same evidence. |
| **Date checked** | When the source was actually consulted for this claim. |
| **Licence / status** | The source's licence or status where relevant (e.g. CC0 spec, wiki prose, own observation). |
| **Verification label** | One of the five labels in §13. |
| **Implementation** | File(s) and symbol(s) where the claim lives in code. |
| **Evidence** | The test, demo, or measurement that backs the label, or "none yet." |

### 5.2 Rules for the log

- **Written as you go, not reconstructed afterwards.** A log written from memory at the end of a module is fiction with good formatting.
- **Append-only corrections.** If a source turns out to be wrong, the row is not deleted; a correction row supersedes it, saying what changed and why. The history of being wrong is part of the evidence.
- **Exposure entries live here too** (§2.1): accidental contact with forbidden material is logged in the affected module, with remediation.
- **Constants need sources too.** Damage values, speeds, durations, probabilities, and tables are claims. "Everyone knows" is not a source; a DoomWiki table, a spec section, or a measurement is.
- **Original design is logged as original design.** Where the engine deliberately diverges (touch controls, menus, splash, settings, Android lifecycle handling), the log says **design** (§13) rather than dressing the choice up as compatibility.

---

## 6. Source bibliography

Real URLs only. Where an exact URL is not certain, the source is named without a URL and marked **verify** — a missing URL is a small gap; an invented URL is a false citation, and false citations are worse than gaps.

| Source | URL | Used for | Licence / status |
|---|---|---|---|
| DoomWiki | https://doomwiki.org/ | Format and gameplay prose and tables; mechanics, thing/weapon/monster data, compatibility notes. Never code listings. | Community wiki; prose/tables used as factual reference with citation. Verify per-page licence terms before quoting text at length. |
| id Software DOOM repository | https://github.com/id-Software/DOOM | **Reference only — do not read the code.** Listed so that everyone recognises it as the forbidden canonical source (§2) and so its existence and licence can be cited without opening it. | GPL source release. Forbidden to read or copy under Route B. |
| Freedoom project | https://freedoom.github.io/ | Workspace-only verification data: a free IWAD-compatible dataset for testing the engine without commercial data (§7). | Free-content project; verify exact licence text of the version in use before any redistribution. Workspace-only by project policy regardless. |
| The Unofficial Doom Specs | *verify — named without URL* | Primary historical format specification: WAD, levels, textures, sprites, sounds. | Long-circulated community specification; treat as factual reference, cite by section. |
| ID24 specification documents | *verify — named without URL* | Modern extended-feature specifications (map format extensions, new specials, related definitions). | CC0 spec documents, per project research. Spec allowed; KEX implementation forbidden. |
| MBF21 specification document | *verify — named without URL* | Definition of the MBF21 feature set as a document. | Specification document; implementations (MBF, PrBoom+, DSDA-Doom) forbidden to read. |
| YM3812 (OPL2) chip documentation | *verify — named without URL* | Register-level FM synthesis reference for original music playback code. | Hardware documentation. Emulator code forbidden. |
| MUS / MIDI format references | *verify — named without URL* | Music lump format and conversion behaviour. | Format documentation; implement from the format description. |
| WAD data files (Glenn's own copies) | — (private; never linked) | Data inspection: lump layout, level data, palettes, texture definitions. | Commercial data. Inspection allowed; redistribution and git storage prohibited (§11). |
| Demo files (.lmp) | — (project corpus) | Behavioural evidence; strict demo-sync verification corpus. | Recordings used as evidence. Sync claimed only when the corpus passes. |
| Black-box observation notes | — (project record) | Measured behaviour: timing, reactions, edge cases. | Own work product; conditions recorded for re-checking. |

Future chapters cite from this table and extend it as new allowed sources are actually consulted. A source enters the bibliography when it is used, not when it is merely known to exist.

---

## 7. Freedoom: workspace-only verification

Freedoom is a free, community-made game dataset designed to be compatible with Doom engines. In this project its role is narrow and explicit:

- **Purpose:** verification. Freedoom data lets the engine be built, run, and tested — including in automated and VM-side checks — without touching commercial WAD data. If the engine loads, renders, and plays Freedoom content correctly, that is real evidence about format handling.
- **Location:** workspace only. Freedoom data lives in the working environment for testing; it is **not** baked into the personal build, **not** shipped in the phone pack as a substitute for Glenn's data, and **not** committed to git as game content.
- **Not a licence shortcut:** using Freedoom for tests grants no rights over commercial data, and commercial data grants no rights over Freedoom. The two are kept separate in both directions.
- **Not the product:** the personal build's identity is Glenn's baked-in campaign and music (§11). Freedoom compatibility is an engineering check, not a fallback mode, and there is no BYO/import flow for it or anything else.
- **Licence hygiene:** before Freedoom material is copied anywhere beyond local verification, the exact licence text of the version in hand is checked and logged. "It's free" is a summary, not a licence.

---

## 8. Licensing status of the engine

**Current status: undecided, and no licence file exists in the repository.** Until Glenn decides, the default legal position applies: the code is Glenn's, all rights reserved, and nobody else has permission to copy, modify, or redistribute it. That is a safe holding position, not an oversight to be "fixed" by a contributor adding a licence file.

Lane B licensing research (15 Dec 2026) recommended **MPL-2.0** (Mozilla Public License 2.0). The options considered, in brief:

| Option | Character | Fit for this project |
|---|---|---|
| **MPL-2.0** *(Lane B recommendation)* | File-level copyleft: modified MPL files stay MPL, but the engine can be combined with differently-licensed code in separate files. Includes a patent grant. | Protects the engine's own files from being taken closed, while leaving Glenn free to build proprietary or personal layers (menus, campaign packaging, Sovereign Nodes integration) alongside it. The recommended balance. |
| **Apache-2.0** | Permissive, with patent grant and trademark clause. Anyone may use, modify, and redistribute, including commercially and closed-source. | Maximum adoption, minimum control. Once released, the engine could be absorbed into closed products with no obligation to share improvements. |
| **GPL + CLA** | Strong copyleft for the engine, with a Contributor Licence Agreement letting Glenn relicense contributions (e.g. offer a commercial or personal exception). | Strong protection plus retained flexibility, at the cost of contributor friction and CLA administration. A serious option if community contributions ever matter. |
| **PolyForm Noncommercial** | Source-available, not open source: use and modification allowed for noncommercial purposes only. | Matches a personal/hobby posture and blocks commercial exploitation, but is not an OSI open-source licence, which limits ecosystem compatibility and some distribution channels. |

Rules until the decision lands:

- **No licence file is added, and no licence is claimed in documentation, without Glenn's explicit choice.** This chapter records the recommendation; it does not enact it.
- **Third-party dependencies are audited before adoption**, whatever the engine licence becomes. A dependency whose licence conflicts with all four options above is a problem under every future.
- **Code licence and content rights are separate questions.** No engine licence, present or future, grants any right to commercial WAD data, commercial music, or id Software trademarks (§9, §11).
- **Contributions are not solicited** while the licence is undecided, because the terms under which a contribution would be held are exactly what is undecided.

---

## 9. Trademark and naming

"Doom" and related marks, logos, and trade dress belong to id Software (now within ZeniMax / Microsoft). This project is not affiliated with, sponsored by, or endorsed by them, and nothing in the engine, its documentation, or its packaging may imply otherwise.

Naming policy, as locked by Glenn:

| Name | Use |
|---|---|
| **Sovereign Nodes Engine** | The public-clean name. This is the name for the engine in any public-facing context: repository, documentation, future releases. It describes what the thing is — Glenn's engine, built for Sovereign Nodes — without trading on anyone's mark. |
| **UltraDooM** | Personal name for the campaign build: the full classic line baked into one cohesive personal campaign for Glenn and his brother. Internal/personal use. |
| **MegaDooM** | Personal name for the WAD-loader flavour concept. Internal/personal use. Note that the shipped personal build has no BYO/import flow; the name is retained as project vocabulary, not as a promise of a loader feature. |

Practical rules:

- **Descriptive reference is fine; branding is not.** Saying the engine "plays Doom-format data" or "is compatible with Doom WADs" in documentation is ordinary descriptive use. Naming a public product, package, or store listing in a way that suggests it *is* Doom, or an official Doom product, is not.
- **No logos, no trade dress.** No id Software logos, no Doom logo lettering, no box-art imitation in icons, splash screens, or store material.
- **Personal names stay personal.** UltraDooM and MegaDooM appear in Glenn's private build and private records. If anything ever ships publicly, it ships as Sovereign Nodes Engine (or a successor clean name Glenn chooses), with personal-build content removed.
- **Package identifiers and file names** for anything public follow the clean name, so a future rename is not forced by an early careless identifier.

---

## 10. Content zones: where things may live

The project has four content zones, plus the verification workspace. Most content mistakes are zone mistakes: the right file in the wrong place. This table is the map.

| Zone | What belongs there | What never belongs there |
|---|---|---|
| **Git (repository)** | Original engine code, original documentation (including this encyclopedia), tests, build files, source logs, format notes derived from inspection, demo-sync corpus metadata and results. | Commercial WADs or extracted commercial assets (sprites, textures, sounds, music, levels). Commercial music. Freedoom game data. Secrets, keys, personal data. Anything whose licence is unknown. |
| **Drive private vault** | Glenn's commercial WADs and music masters, campaign bake inputs, private backups, the personal-build asset package. Private, access-controlled, never publicly linked. | Public sharing links. Anything intended for distribution. The vault is a safe, not a shelf. |
| **Laptop bake** | The step where vault content is baked into the personal build on Glenn's laptop: campaign data and music compiled/packed into the app, producing the personal APK. Bake inputs come from the vault; bake outputs go to the phone pack. | Baking on shared or cloud machines. Committing bake outputs or intermediates to git. A public APK containing baked commercial content — the baked build is personal, full stop. |
| **Phone pack** | The finished personal build on Glenn's (and his brother's) phone: straight to menu, campaign and music already inside, no import step. | Redistribution. Public download links. Store submission. The phone pack is the end of the line, not a channel. |
| **Workspace (verification)** | Freedoom data for testing (§7), build artefacts, test outputs, inspection scratch work. | Anything treated as shipped content. Workspace material is evidence and tooling, not product. |

Supporting rules:

- **No BYO, by decision.** The personal build does not import WADs, does not offer a file picker for game data, and does not use the Storage Access Framework for content. This was knocked out explicitly (Glenn, 15 Dec 2026) and is not to be reintroduced as a "helpful" feature. Content enters exactly once, at bake time, on the laptop, from the vault.
- **Hashes, not assets, in git.** Where the build needs to verify baked content, git may hold hashes, manifests, and version identifiers — enough to prove *which* data was baked, without holding the data.
- **Fail closed.** If bake inputs are missing or do not match the manifest, the bake fails rather than producing a partial or substituted build. A personal build with wrong content is worse than no build.
- **Public artefacts are content-free.** Any APK, screenshot set, or demo that leaves the personal circle contains no commercial assets and no baked campaign data. If it cannot be shown to be clean, it does not leave.

---

## 11. How to cite in future chapters

Every chapter of this encyclopedia, and every module source log, cites the same way so that claims can be audited without re-deriving them.

1. **Cite the source, not the vibe.** A factual claim about format or behaviour carries a citation to a §6 bibliography entry, with a locator (section, table, lump, demo, test). "DoomWiki, monster behaviour table" is a citation; "well known" is not.
2. **Numbered references within a chapter.** Use bracketed numbers — `[1]`, `[2]` — resolved in a references list at the chapter's end, drawn from the §6 bibliography. New sources are added to §6 when first used.
3. **State the verification label where it matters.** Load-bearing claims carry their §13 label inline or in an adjacent table. A chapter that mixes verified format facts with assumed behaviour must make the seam visible.
4. **Quote minimally, paraphrase honestly.** Short factual excerpts for precision are fine with attribution; bulk copying of wiki prose is not, both for licence hygiene and because the encyclopedia should be Glenn's own synthesis. Never quote code from any source (§2).
5. **Date the check.** Sources change; wikis especially. A citation records when the source was consulted, so a later reader knows whether a discrepancy is an error or an edit.
6. **Record conflicts, don't average them.** If the Unofficial Specs and data inspection disagree, the chapter says so, says which won, and says why. Silent reconciliation destroys evidence.
7. **No invented URLs, ever.** If the exact URL is not known, name the source and mark it **verify** (§6). A citation that cannot be followed is marked as such, not decorated with a plausible link.

---

## 12. Verification labels

Five labels, used identically in encyclopedia chapters, source logs, commit messages, and status reports. The label is part of the claim; a claim repeated without its label has been upgraded without evidence, which is prohibited.

| Label | Meaning | Promotion criteria |
|---|---|---|
| **verified** | Checked against an allowed source, data inspection, demo evidence, or a passing test, with the evidence logged. | Evidence exists and is cited (§5, §11). Someone else could re-check it. |
| **assumed** | Believed true — from memory, familiarity, or reasoning — but not yet checked against an allowed source or measurement. | Promoted only by actually checking. Confidence, seniority, and repetition do not promote. |
| **undocumented** | No allowed source found that answers the question. The behaviour, if implemented, is an original decision or a black-box result awaiting measurement. | Promoted by finding documentation, or by measurement that converts it to verified behaviour (with the measurement logged). |
| **untested** | Implemented or specified, but not yet exercised: code not run, build not assembled, device leg not performed. | Promoted by running the thing: test output, build log, device result. "Should work" stays untested. |
| **design** | An original project decision, not a compatibility claim: menus, controls, packaging, naming, divergence chosen on purpose. | Not promoted; design is a terminal label. It changes only by a new decision from Glenn. |

Two standing applications:

- **Demo-sync is never claimed until the strict corpus passes.** Partial progress is reported as partial, with counts. "Mostly syncs" is a status, not a claim of sync.
- **Android/device claims are untested until run on a device.** A clean compile, a green JVM test suite, and a plausible manifest do not verify on-device behaviour. The laptop/device leg is named as owed until it is done.

---

## 13. Module checklist

Before a module is called done, its author confirms:

- [ ] Implemented from allowed sources only (§3); no forbidden source read or consulted (§2).
- [ ] Source log complete and current (§5), including constants and tables.
- [ ] Every load-bearing claim labelled (§12); no assumed claim dressed as verified.
- [ ] Exposure incidents, if any, logged with remediation (§2.1).
- [ ] No commercial assets, Freedoom data, or unknown-licence material in the commit (§10).
- [ ] Citations follow §11; no invented URLs; new sources added to §6.
- [ ] Naming follows §9; nothing implies affiliation or endorsement.
- [ ] Untested legs (build, device, demo corpus) named explicitly as owed.

---

## 14. Cross-references

- [Encyclopedia index](INDEX.md) — chapter list and reading order.
- [01 — Timeline and maps](01-timeline-and-maps.md) — release timeline and map/campaign structure; historical and format claims sourced per §3.
- [02 — Monsters](02-monsters.md) — monster behaviour and data; a heavy user of DoomWiki tables and black-box evidence (§3), with constants logged per §5.
- [03](03-weapons-and-items.md) — sibling chapter; claims cited per §11 and labelled per §12.
- [04 — Mechanics and specials](04-mechanics-and-specials.md) — gameplay mechanics and sector/line specials; behaviour verified against demos and observation, never engine code.
- [05](05-id24-boom-mbf21.md) — sibling chapter; each engine module carries the source log required by §5.
- [06](06-level-design-seams-operations.md) — sibling chapter; MUS playback and OPL synthesis from chip documentation, never emulator code (§2, §3).
- [07](07-audio-and-music.md) — sibling chapter; the laptop bake and phone pack zones (§10) in build terms.
- [08](08-engine-and-d5-glossary.md) — sibling chapter; demos as behavioural evidence and the strict corpus behind §12's sync rule.

*Sibling chapters were being written in parallel with this one; 01, 02, and 04 slugs above are as landed on disk, the rest follow the encyclopedia's numbering, and the index is authoritative if a slug differs.*
