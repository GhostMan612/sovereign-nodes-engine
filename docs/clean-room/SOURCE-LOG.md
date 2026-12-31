# Source Log

| Module / behavior | Source (documentation only) |
|---|---|
| WAD header/directory layout, lump naming, namespace markers | Unofficial Doom Specs; DoomWiki "WAD" format article (prose/tables) |
| PWAD override (later lump wins) | DoomWiki WAD article, load-order description |
| Map marker names E1M1/MAP01, map lump names (THINGS, LINEDEFS, ...) | Unofficial Doom Specs map format section |
| Game-mode lump heuristics | Documented IWAD lump sets; heuristic, labeled assumed in code |
| Monster editor numbers / hit points (seed subset) | DoomWiki monster articles (gameplay tables) |
| ID24 roster editor numbers 3007-3012, HP, roles | DoomWiki ID24 + Legacy of Rust articles; ID24 spec docs are CC0 |
| Campaign order, Master Levels placement, modes, director | Glenn's locked design decisions, 13-14 Dec 2026 (spec Amendments 4-5) |
| Sovereign roster | Sovereign Nodes canon + Glenn decisions, 14 Dec 2026 |

| Map lump record layouts (THINGS/LINEDEFS/SIDEDEFS/VERTEXES/SEGS/SSECTORS/NODES/SECTORS/REJECT/BLOCKMAP), 0xFFFF no-sidedef, subsector flag 0x8000 | Unofficial Doom Specs map format; DoomWiki map lump articles |
| PLAYPAL/COLORMAP layout, PNAMES/TEXTURE1/2 composite textures, 64x64 flats, picture column-post format, sprite naming/rotation/mirroring | Unofficial Doom Specs graphics sections; DoomWiki texture/flat/sprite articles |
| Texture/flat interchange on any surface; sky ceiling semantics | ID24 spec documents (CC0); F_SKY1 documented flat semantics |
| Linedef pegging flags (upper/lower unpegged 0x0008/0x0010), sidedef offsets | Unofficial Doom Specs linedef section |
| Where each wall texture hangs: one-sided from the ceiling, or standing on the floor when lower-unpegged; upper standing on the lower ceiling, or from the higher ceiling when upper-unpegged; lower from the higher floor, or as if begun at the ceiling when lower-unpegged; offsets applied afterwards | DoomWiki "Texture alignment" article, wall textures section. Prose only, no code listings used |
| Eye height 41 units, thing editor numbers -> sprite prefixes (subset) | DoomWiki gameplay/sprite tables |
| BSP front-to-back rendering, visplanes, drawsegs, solid-segment clipping | Documented renderer architecture (DoomWiki BSP/visplane articles, prose); implementation original |
| Light diminishing | COLORMAP ramp documented; exact index formula is our approximation, labeled in code |
| Fixed-point/trig tables | Generated from kotlin.math formulas at init; no copied tables |

| Ticcmd fields/ranges (walk 25/run 50, strafe 24/40), 35 tics/sec | DoomWiki demo format + gameplay articles |
| Player radius 16, height 56, view height 41, step height 24 | DoomWiki player/gameplay tables |
| Terminal speeds ~8.3 walk / ~16.7 run units/tic | DoomWiki movement article; thrust/friction tuned to match, labeled approximation in code |
| Linedef flags (impassable 0x0001, block-monsters 0x0002, two-sided 0x0004) | Unofficial Doom Specs linedef section |
| Linedef special numbers 1-137, triggers W/S/D/G, once/repeatable, described effects | DoomWiki linedef type tables (prose) |
| Door wait ~150 tics, lift wait ~105 tics, mover speeds | Documented approximations in code; exact constants are D5 territory |
| Sector special types (blink/flicker/oscillate/damage percents) | DoomWiki sector type tables |
| Animated flat/texture sequences, ~8 tics/frame | DoomWiki animation tables (subset) |
| BLOCKMAP cell format (128-unit cells, offset table, 0xFFFF terminator, dummy 0) | Unofficial Doom Specs BLOCKMAP section |
| Teleport destination thing type 14, player start type 1, skill flag bits | Unofficial Doom Specs THINGS section |
| Closed-door face on upper texture | Observed from Freedoom sidedef data + documented door construction |
| RNG, tic-stream format, goto controller | Original to this engine |

| Full Doom I+II monster roster: editor numbers, HP, speed, radius, pain chance, attack kind/damage bands | DoomWiki monster articles (gameplay tables, prose); damage bands are documented ranges, exact dice are our approximation |
| ID24/Legacy roster (Ghoul/Banshee/Shocktrooper/Mindweaver/Vassago/Tyrant) HP/roles | DoomWiki Legacy of Rust + ID24 articles; ID24 spec docs CC0 |
| Weapon roster, damage/pellets/ammo per shot, refire cadence | DoomWiki weapon articles (tables); cadence/spread approximated, labeled in code |
| Pickup editor numbers/amounts (health/armor/ammo/keys/powerups/backpack), armor absorption 1/3 green, 1/2 blue | DoomWiki item/armor articles |
| Thing flags: skill bits, ambush 0x0008, not-in-single-player 0x0010, sound-block linedef flag 0x0040, REJECT table layout | Unofficial Doom Specs THINGS/LINEDEFS/REJECT sections; DoomWiki thing-flag article |
| Monster behavior: sight/sound waking, ambush ignores sound, infighting, pain/death/gib, Arch-vile resurrection, Pain Elemental Lost Soul spawn, Icon of Sin spawner, Revenant homing, Mancubus/Cyberdemon spread, former-human drops | DoomWiki monster behavior prose; probabilities/cooldowns/accuracy are our approximations, labeled in code |
| Barrel explosion radius/damage, splash falloff, BFG tracer fan | DoomWiki weapon/barrel articles (prose); falloff curve approximated |
| Director, elite grafts, Sovereign roster combat fields, Warden non-hostile | Glenn's locked design (spec Amendment 5, roster doc 14 Dec 2026); original to this engine |
| SNTC v2 tic-stream (skill byte), walk shoot/aim controllers | Original to this engine |

| Status bar geometry, STBAR/STF face lump naming, PLAYPAL palette-shift structure (damage/pickup/radsuit) | DoomWiki status bar / palette articles; layout as our data table |
| Automap line colors/explored behavior, computer map reveal | DoomWiki automap article (prose) |
| Intermission percents, par times (subset), episode text lump names | DoomWiki intermission/par tables; fallback text ours |
| Secret-exit structure (E1M3->E1M9, MAP15->31->32 shape) | DoomWiki secret level articles |
| Campaign order, branch overlay, toll band, NG+, dual-mode flavors | Glenn's locked design decisions, 13-14 Dec 2026 |
| SNSV save format, 3x5 HUD font, menu/state machine, Android shell | Original to this engine |

| DMX sound lump layout (u16 format=3, u16 rate, u32 count, unsigned 8-bit samples), DS* lump naming | Unofficial Doom Specs sound section; DoomWiki sound lump articles |
| MUS format (header, event types, base-128 delays, controller numbers, percussion channel 15) | DoomWiki MUS article (format prose); 140 ticks/sec delay rate labeled approximation |
| Standard MIDI File (MThd/MTrk, VLQ, running status, meta tempo, GM percussion notes) | SMF specification (general format documentation) |
| D_E#M# / Doom II D_ music lump naming table | DoomWiki music lump articles (names only) |
| Positional attenuation/pan curve, channel stealing, singular sounds | Original to this engine; documented approximation, labeled in code |
| Simple FM voice parameters + synthesized drums (B voices, D3) | Original design; no GENMIDI data read. OPL+GENMIDI bank is a later milestone behind the same interface |
| True-peak ceiling -1.5 dBTP | Fleet Audio D2 pin (Glenn, 9 Dec 2026); soft limiter original |

| GENMIDI lump layout (#OPL_II# header, 175x36-byte records, 175x32-byte names, DMX operator fields, fixed-pitch/double-voice flags) | Format documentation (DoomWiki GENMIDI article prose); verified against Freedoom GENMIDI data inspection |
| OPL operator register semantics (0x20 AM/VIB/EG/KSR/MULT, 0x40 KSL/TL, 0x60 AR/DR, 0x80 SL/RR, 0xC0 feedback/connection, 0xE0 waveform), multiplier table, waveform shapes 0-7, rhythm-mode instrument set | Yamaha OPL family (YM3812/YMF262) chip documentation; waveforms/envelopes generated from math in code |
| Envelope rate curves, KSL dB/octave fit, feedback gain, tremolo/vibrato depth, fine-tune mapping, double-voice detune | Documented nominal values + exponential fits; labeled approximations in Opl.kt, not cycle-exact silicon |
| Door/platform/pain/active sound lump naming (DSDOROPN/CLS, DSBDOPN/CLS, DSPSTART, DSSTNMOV, DSPOPAIN, DSPOSACT, DSBGACT, DSDMACT) | DoomWiki sound lump articles (names only) |
| Active-sound chance 3/256 per Chase call; per-monster active-sound presence (all vanilla chasers; Keen/Boss Brain none) | Eternity Wiki DeHackEd/BEX Thing Block (Action sound field); DoomWiki monster data tables + A_Chase prose (D5 round 19; draw falsified isolated and reverted, data kept) |
| Blood splats consume playsim RNG interleaved with damage/pain/dispersal incl. melee; splat frames scale with damage; puff for NoBlood/inanimate | DoomWiki kill-table footnotes + Blood article; Unofficial Doom Specs NoBlood flag (research 15 Dec; draw count/form/order/parity undocumented — D5 round 20 assumed N=1/2/3 sweep + puff parity + blood/late-active pair all falsified mixed WAKE, reverted) |
| Bbox footprint support form: opening-height gate unified player/entity; impassable/monster-blocking flags do not remove support | Own black-box demo evidence (D5 round 21 ladder: kept form ladder-identical 6977; center-only ceiling and support-shrink variants falsified mixed PLAYER_ONLY/WAKE, reverted); documented square thing shape from rounds 4/15 |
| Monster spawn-state shortening 0..3 floored at one (assumed same mechanism as documented missile shortening) | DoomWiki Revenant prose (missile shortening up to three floored to one; monster spawn state randomly reduced minimum one) via research 15 Dec; D5 round 22 both counter mappings falsified mixed WAKE (FULL 3843/3895), reverted |

No GPL Doom source was consulted for any M0-M6 code. No existing OPL
emulator source (Nuked, DBOPL, or any other) was consulted for M6.

| Boom generalized linedef ranges/bitfields (crushers 0x2F80, stairs 0x3000, lifts 0x3400, locked doors 0x3800, doors 0x3C00, ceilings 0x4000, floors 0x6000; trigger/speed/target/change/crush/model fields, delay tables) | DoomWiki "Linedef type" detailed generalized specification (based on the Boom reference document boomref.txt), format tables/prose only |
| Boom extended linedef types 142-269 (scroll/conveyor/friction/wind/current/point pusher/transfer heights+lights/elevator/donut/teleport line+silent/translucent/texture change/toggle) + Doom II 138-141 | DoomWiki "Linedef type" Boom extended table (prose descriptions) |
| Sky transfer 271/272 | MBF-origin types per DoomWiki linedef table; included in M7 per Glenn task, labeled MBF |
| Generalized sector types (lighting bits 0-4, damage bits 5-6, secret 128, friction 256, pusher 512) | DoomWiki sector type article, Boom section |
| DEHACKED/BEX blocks+fields (Thing/Frame/Pointer/Sound/Ammo/Weapon/Cheat/Misc/Text/Sprite, [STRINGS]/[PARS]/[CODEPTR]/[SPRITES]/[SOUNDS]/[MUSIC]/[HELPER]), thing/weapon/ammo numbering order | Eternity wiki DeHackEd/BEX reference + DoomWiki DeHackEd article (format prose/tables) |
| MUSINFO syntax, music changer things 14100-14164, 30-tic delay, 14100 = default | DoomWiki MUSINFO article (prose) |
| Voodoo doll = extra player-start things; point pusher/puller things 5001/5002 | DoomWiki voodoo doll / Boom thing articles (prose) |
| Scroller rate proportional to control linedef length; friction from linedef length; texture/type change model sector rules; donut/elevator/stairs-chain shapes | DoomWiki linedef type prose; exact rate/friction mapping and donut/numeric-model details are labeled approximations in code |
| Compat-level gating (VANILLA/BOOM), Boom hash section, snapshot Boom fields | Original to this engine |

No Boom, PrBoom, MBF, or GZDoom source was consulted for M7; only
the documentation above. No GPL Doom source was consulted for any
M0-M7 code.

| MBF21 thing bits (LOGRAV..FULLVOLSOUND), weapon bits, thing/weapon fields (groups, melee range, fast speed, ammo per shot, frame entries), SKILL5FAST, Args1-8 + excess-args error | MBF21 specification document (spec prose/tables only, verified 14 Dec 2026) |
| MBF21 codepointer set + documented arg layouts (SpawnObject, Monster/WeaponProjectile/Bullet/Melee, RadiusDamage, NoiseAlert, HealChase, Seek/Find/ClearTracer, JumpIf*, Add/RemoveFlags, LineEffect, WeaponSound/Alert/Jump, ConsumeAmmo, CheckAmmo, RefireTo, GunFlashTo) | MBF21 specification document codepointer section (prose/tables) |
| DEHEXTRA ranges (states 1089-3999, things 151-250, sprites 145-244, sounds 500-699 DSFRE000-199) | DoomWiki DEHEXTRA article (format prose/tables) |
| MBF21 sector bits 4096 alternate damage / 8192 kill grounded, linedef flags 4096 block land monsters / 8192 block players, scrollers 1024-1026, friendly monster flag 0x80, beta Lost Soul option shape | MBF21 specification + DoomWiki MBF21 article (prose); scroller 1024-1026 exact assignment labeled approximation in code |
| Boss triggers MAP07 tag 666/667, E1M8/E4M6 tag 666, E2M8/E3M8/E4M8 exit; documented MBF21 bits per vanilla monster (arch-vile SHORTMRANGE etc.), DeHackEd thing/weapon numbering | DoomWiki boss/MBF21/DeHackEd articles (prose/tables) |
| Frame-machine execution shape, action registry, compat gating (VANILLA/BOOM/MBF21), MBF21 hash section, SNSV v3, key card/skull split, voodoo damage mirroring, transfer-light/scroll rendering | Original to this engine; documented behaviors above, scaling approximations labeled in code |

No MBF, DSDA-Doom, PrBoom, or GZDoom source was consulted for M8;
only the specification/documentation above. No GPL Doom source was
consulted for any M0-M8 code.

| ID24 thing editor numbers 36864-36917 (Ghoul/Banshee/Mindweaver/Shocktrooper/Vassago/Tyrant+Boss1/2, decorations, obstacles, lights, ambient, fuel, Heatwave/Incinerator pickups), signed-16-bit map storage | DoomWiki ID24 article thing table (spec documentation; ID24 spec docs are CC0), verified 14 Dec 2026. Corrects the earlier assumed 3007-3014 range |
| ID24 reserved linedef specials 2048-2098: floor/ceiling transforms 2048-2056, music change 2057-2068 + 2087-2098, reset exits 2069-2074, sector tinting 2075-2081, both-sides scrolling 2082-2086; reserved ranges 2048-4095 id, ZokumBSP 998/999/1048/1078-1086 | DoomWiki ID24 article linedef table (spec prose/tables) |
| Texture/flat interchange (any texture/flat on any surface, whole-dimension tiling, transparent texel = palette 0) | DoomWiki ID24 article (spec prose) |
| UMAPINFO syntax + keys (levelname/author/label/levelpic/next/nextsecret/skytexture/music/partime/endgame/intertext/bossaction/episode, ID24 bossactionednum + enteranim/exitanim) | DoomWiki UMAPINFO article (format prose) |
| JSON lump envelope {type,version,metadata,data}; GAMECONF fields/merge rules/executable+mode ordering; SBARDEF element/number/condition tables; SKYDEFS sky/fire/foreground/flatmapping; DEMOLOOP entries | DoomWiki GAMECONF/SBARDEF/SKYDEFS/DEMOLOOP articles (spec prose/tables); JSON parser original |
| ID24HACKED/DSDHacked: full signed index range, USER_ mnemonics, editor-number creation ranges (0x0000-0x7FFF create, 0x8000-0x8FFF impl-defined, 0x9000-0xBFFF id-reserved modify-only, 0xC000-0xFFFE community modify-only), respawn behavior / dropped item / pickup item type / self-damage factor fields | DoomWiki ID24HACKED article (spec prose/tables) |
| Legacy of Rust roster behavior (Ghoul flying projectiles, Banshee death explosion, Shocktrooper plasma, Mindweaver super-chaingun, Vassago burning fireballs, Tyrant mini-Cyberdemon), flamethrower + Calamity Blade roles | DoomWiki Legacy of Rust + monster/weapon articles (gameplay prose/tables); damage/cadence/burn values are our approximations, labeled in code |
| Nightmare respawn ~12 s at spawn point | DoomWiki difficulty article (documented behavior; newly implemented M9, all compat levels at skill 5) |
| Compat gating (VANILLA/BOOM/MBF21/ID24), ID24 hash section, SNSV v4, fire-sky generator, ambient stagger, transform offset/rotation interpretation, SBARDEF key aliases, weapon slot 8/9 order, ambient lump names | Original to this engine; interpretations/approximations labeled in code |

No KEX, GZDoom/UZDoom, DSDA-Doom, or other GPL Doom source was
consulted for M9; only the CC0 ID24 specification documentation and
DoomWiki format/gameplay prose above. No GPL Doom source was
consulted for any M0-M9 code.

| Sovereign roster grammar (Graver/Wailer/Breacher/Twin Shade/Chainbreaker/Archivist/Warden/Trustbound), named elites, Hell Escalates, NG+ | Glenn design 13-14 Dec 2026 roster doc; numbers original, labeled |
| Node ingestion concordance shape, kinds never merged, tiers, sealed counted/unnamed, URL refused, 4 MiB | WO-RV contract shape in workspace specs; synthetic only, Mantle untouched |
| Genealogy director, chapter fixture, trophy case, SNSV v5 | Original to this engine |

No Doom source consulted for M10.

| Modern display modes (parameterized viewport, Hor+ widescreen, integer upscale + 4:3 aspect correction, tic interpolation), gesture pads, SAF import wizard, genealogy trigger wiring, trophy screen | Glenn display spec 14 Dec 2026; standard perspective/presentation math, original to this engine |

No Doom source consulted for M11.

| Vanilla demo format (13-byte post-1.2 header, 7-byte pre-1.4 header, 4 bytes/player/tic, angleturn byte, buttons incl. weapon index + special pause/save, 0x80 quit byte) | DoomWiki "Demo" article tables/prose; Unofficial LMP Format Description v2.1.3 (Girlich) |
| RNG shape (256-byte table, advance-then-read, wrap, reset 0, separate playsim/cosmetic indexes) + table generation LCG (multiplier 134775813, increment 1, mod 2^24) | DoomWiki "Pseudorandom number generator" prose; table generated in code from documented LCG (seed 1, high byte), first entries verified against documented values — no table copied |
| Friction 0xE800; strafe SR50 side 50 | DoomWiki "Friction" / "Straferunning" prose |
| Thrust 2048 raw/unit, thrust-move-friction order, no air thrust, stop speed 1/16, momentum cap 30 | Secondary behavioral movement documentation (mechanics prose); no source code or code listings consulted |
| D5 corpus harness, constant audit table | Original to this engine; Glenn D5 strict decision 14 Dec 2026 |

No GPL Doom source was consulted for D5. Search results that
surfaced code listings were not used as sources for any constant.

| D5 round 2: player bullet/fist dice bands, chaingun pair, shotgun refire, dispersal scales, chase-frame cadence + step counter, attack windup, sound-opening propagation | DoomWiki weapon/monster behavior prose + data tables (units/sec, damage bands, dispersal) |
| D5 round 3: pain times per monster (imp/demon/spectre/HK/baron 4; zombie/shotgun/chaingunner/SS/lost soul/caco/mancubus/arachnotron/spider 6; revenant/arch-vile/cyber 10; pain elemental 12), reaction 8 / zero on damage+Nightmare, justHit pain retaliation, targeting threshold 100 steps, must-move-before-attack, continuous fire (chaingunner/spider), 8-way persistent direction + random blocked re-pick, negative step counter, two sound-blocking lines, invisibility aim offsets (+45 hitscan / +22.5 missile), autoaim slope +-100/160 + 1024 trace + 5.625 side traces, fire-flicker 4-tic random steps, projectile damage rolled at impact | DoomWiki monster behavior / pain-stun / lighting effects / partial invisibility / autoaim prose + monster data tables. Search results that surfaced code listings were not used. Attack windup/total tics derived from documented frame counts, per-frame values labeled approximations in code |

No GPL Doom/Boom/MBF/OPL-emulator source was consulted for D5
rounds 2-3; documentation and black-box demo evidence only.

| D5 round 4: ambush full spatial alertness, arch-vile/pain-elemental never monster targets + vile immediate retarget + flame LOS-at-finish + 896 range, melee 64 / revenant 196-decide-64-punch, mancubus 3x2 volley pattern + cyberdemon 3-rocket volley, chaingunner continuous fire, monster door/lift/teleport activation, bbox collision, strobe 15/35 + darkest-neighbor dark + glow, SSG vertical spread | DoomWiki monster behavior / mancubus / cyberdemon / arch-vile / lighting effects / super shotgun prose + data tables. Search results that surfaced code listings were not used. Volley interval/spread, strobe phase, SSG slope magnitude labeled approximations in code |

No GPL Doom/Boom/MBF/OPL-emulator source was consulted for D5
round 4; documentation and black-box demo evidence only.

| D5 round 5: isolation ladder harness (player-only/weapon/wake/full rungs) + corpus metrics | Own harness design (plan 14 Dec 2026); no external behavior source — rungs deliberately diverge from vanilla and are harness-only, FULL unchanged hash-verified |

No GPL Doom/Boom/MBF/OPL-emulator source was consulted for D5
round 5; black-box demo evidence only.

| D5 round 6: wall sliding (momentum projected onto blocking linedef), use ray along facing range 64 front-side-only with first-special absorb (invisible trigger lines cutting use range), thing collision vertical overlap, blockmap cell iteration | DoomWiki movement/use behavior prose (use range 64, trigger-line absorb documented in map articles); first-stuck black-box trace of Freedoom demos. No code listings used |
| D5 round 6 sound-flood check: propagation shape vs map data (sound-blocking line counts, reachable sectors) | Own analysis of Freedoom map lumps (workspace-only) against documented propagation rules from rounds 2-3 |

No GPL Doom/Boom/MBF/OPL-emulator source was consulted for D5
round 6; documentation and black-box demo evidence only.

| D5 round 7: walk-trigger verdict instrumentation (center crossing vs new-bbox overlap vs bbox side change), monster slide check, movement half-step split >15 north/east, 180-turn experiment (reverted) | DoomWiki linedef type / noclip bug / monster behavior / monsters fleeing / wallrunning / coarse south-west collision prose; black-box Freedoom demo traces. Code listings surfaced in search were not used |

No GPL Doom/Boom/MBF/OPL-emulator source was consulted for D5
round 7; documentation and black-box demo evidence only.

| D5 round 23: reaction decrement cadence + first-Chase phase experiments (both reverted) | Spawn/chase research doc 15 Dec 2026: DoomWiki monster behavior (reaction at least 8 tics, zero on damage/Nightmare) + Eternity Wiki Chase/EDF (Chase per walking frame, counters per Chase call); decrement cadence and first-Chase phase undocumented in allowed sources, tested as labeled experiments on black-box demo evidence. No code listings used |

| D5 round 24: moveCount reset timing + level-load spawn scope experiments (all reverted) | Spawn/chase research doc 15 Dec 2026: DoomWiki monster behavior (step counter 0-15 on first successful step, decrement per Chase call, zero-crossing attack check) + Eternity Wiki Chase/EDF; direction re-choice draw, zero-crossing reset without attack check, shared vs separate counter, and non-monster spawn scope undocumented in allowed sources, tested as labeled experiments on black-box demo evidence. No code listings used |

| D5 round 25: runtime spawn scope experiments (all reverted) | Spawn/chase research doc 15 Dec 2026 candidate 6: documented missile spawn shortening (DoomWiki revenant prose) generalized as assumed one draw per runtime spawn (blood/puff/fog/drop/flame/soul/boss); scope and blood/puff placement undocumented in allowed sources, tested as labeled experiments on black-box demo evidence. No code listings used |

| D5 round 26: per-demo first-divergence trace instrumentation (diagnostic only, no behavior change) | Black-box Freedoom demo evidence only: use-press outcomes vs nearest special, shot/kill/item tics, sector-stall and stuck segments per isolation rung. No external sources consulted |
| D5 round 27: movement exactness in-sync windows, form experiments (all reverted; symmetric thing overlap PLAYER_ONLY-positive, WAKE/FULL falsified) | Black-box Freedoom demo evidence (per-tic PLAYER_ONLY trace MAP03/MAP22 windows) + documented movement forms from earlier rounds. No code listings used |
| D5 round 28: weapon aim form E2M4 — shot-outcome instrumentation, G-trigger reachability + 2048 range cap kept (documented form, corpus-identical), slope occlusion + entry-distance ordering falsified/reverted | DoomWiki linedef-type/weapon prose (G-trigger shootable specials, hitscan range 2048, autoaim slope band from round 3) + black-box Freedoom demo evidence. No code listings used |
| D5 round 29: symmetric thing-overlap compensating candidates (scope/pickup/entity-z/settle/active/blood/spawn-phase pairings, all reverted) | Black-box Freedoom demo evidence + documented forms from rounds 16/18/19/22 (footprint settle, entity z-overlap, active 3/256, spawn shortening) and assumed blood draws labeled. No code listings used |
| D5 round 30: monster chase step geometry/direction-choice experiments (single random pick, nearest-direction, diagonal 1/sqrt(2), reverse-last, hold-draw scope, blocked-persisting; all reverted, chase-outcome instrumentation kept) | DoomWiki monster behavior prose (randomly picks another direction for a short while, 180-degree turn discouragement) + black-box Freedoom demo evidence on the 6977 baseline. No code listings used |
| D5 round 31: player-path exactness experiments (slide order/momentum/line-selection, step-up timing, use-ray thing-absorb, thing push-out; all reverted, --rung CLI filter kept) | Documented movement constants from D5 audit (thrust/friction/stop/cap/turn exact) + black-box Freedoom demo evidence judged PLAYER_ONLY first. No code listings used |

| Operation 2 specials: 16 and 76 close, wait 30 s, open; teleporter lines work from the front side only; a crusher that is started again keeps its own top; stairs pass over a sector that is already moving | Boom Reference (prose): teleporters "must be crossed from the first sidedef side in order to work", a crusher moves "between its starting height and 8 above the floor" and "can be restarted, but not changed", a stair step that is "already active" is skipped. DoomWiki "Linedef type" table for 16 and 76 (30s, Close, Wait, Then Open). Black-box walks of E1M6, E2M1, E2M2 and E2M4. No code listings used |
| Operation 2 specials, own choice: a 16/76 door that comes down on the player opens and stays open | Assumed, not documented: what such a door does when something is in its way |

No GPL Doom/Boom/MBF source was consulted for Operation 2.

| Operation 3: keys, ammo and other pickups go up and down with the floor they lie on | DoomWiki / Doom Wiki walkthrough prose for E2M7 ("push it, and the pillar will lower to reveal the red key. Take it"). Black-box walk of E2M7: with the item left at its old height the key can't be reached and the map can't be finished. By the floor under the item's middle, own choice. No code listings used |

No GPL Doom/Boom/MBF source was consulted for Operation 3.

| Operation 4: a stair's next step is the room behind the first two-sided line whose first side faces the step before, and only that one | Boom Reference (prose): "examine each two-sided linedef with first sidedef facing into the previous step in numerical order", "The next step to rise is the sector on the other side of the first linedef not skipped". Black-box walk of E3M3: with every neighbour raised, the room the player stands in goes up and the map can't be finished. No code listings used |
| Operation 4: candles (34) and the hanging bodies 59 to 63 are no obstacles | DoomWiki "Thing types" (prose table): listed under Decorations without the obstacle mark, unlike 49 to 53. Black-box walks of E3M4 and E3M2 (type 62 on the start). No code listings used |
| Operation 4: any part of the player holds up a door, a ceiling or a floor, not only the middle | Boom Reference (prose): a door "encountering a monster or player's head will bounce harmlessly off that head"; without crush "the ceiling merely remains in the same position until the obstacle is removed" and "the floor merely remains in the same position until the obstacle is removed". Black-box walks of E3M5 (a door shuts on the shoulder) and E1M2 (a lift goes up with the player half under a lower ceiling): the player can't move again. No code listings used |
| Operation 4, own choice: a lift that meets the player's head waits there | The Boom Reference says that platforms reverse and go back. Waiting is enough to let the player step off and changes less |

No GPL Doom/Boom/MBF source was consulted for Operation 4.
| Operation 5: what the last boss's death does on the boss levels, in every mode: E4M6 opens the rooms numbered 666 like a fast door that stays open (Cyberdemons), E4M8 lowers them to the lowest floor beside them (Spider Masterminds), E1M8 lowers them as before, E2M8 and E3M8 end the level as before | DoomWiki "Tag 666" and "Boss" (prose and table): E4M6 "Executes a blazing door open action when all cyberdemons are dead", E4M8 "Executes a lower floor to lowest action when all spiderdemons are dead", E4M6 "a metal grate ... to blaze open". The "Tag 666" page also shows a short code listing. It was passed over and nothing was taken from it. Black-box walks of E4M6, alone and in E9M7: with the bars lowered as a floor nothing opens and the map can't be finished. No code listings used |
| Operation 5: a crusher that kills a monster with something to drop no longer stops the engine | No outside source: a fault in our own loop (it read the list of things while the drop was added to it). Found by a walk of E9M3 with monsters, in E2M4 |
| Operation 5, own choice: in a joined map a boss level counts only the bosses, rooms and numbers of its own original map | Follows from the rule that no map's switches work in another map |

No GPL Doom/Boom/MBF source was consulted for Operation 5.

| Operation 6: every step of a flight goes to the height of the step before it plus or minus one step, wherever its own floor lay; a step that has to move against the flight's direction gets there at once | Doom Wiki "Linedef type", stair builders, which carries the text of the Boom Reference (prose): "The next step moves to the height of the previous step plus or minus the stepsize depending on the direction the stairs build, up or down. If the motion is in the same direction as the stairs build, it occurs at stair build speed, otherwise it is instant." Black-box walks of E4M8, alone and in E9M8: measured from its own floor the room at the top of the flight ends 96 units too high, 40 units are left under its ceiling and the map can't be finished. No code listings used |
| Operation 6: a floor raised by 14, 15, 20, 22, 47, 59, 66, 67, 68, 93 or 95 takes the picture of the room on the switch's front side. 14, 20, 22, 47, 67, 68 and 95 clear its type as well, 59 and 93 copy the type too, 15 and 66 leave it | Doom Wiki "Linedef type", the tables of floor and platform types, columns Chg and Mdl (Tx0 Trg, TxTy Trg, Tx Trg), and its prose: "If a change occurs, floor texture is always affected" and "zero - means sector type is zeroed, texture copied from model". As before it happens when the floor starts, not when it arrives (labeled approximation). 37 and 84, which copy from a neighbour at the height they arrive at, still change nothing. Black-box walk of E4M7: the bridge to the way out went up as slime and kept hurting. No code listings used |

No GPL Doom/Boom/MBF source was consulted for Operation 6.

| Operation 7: 53 and 87 keep a floor going up and down between the lowest and the highest floor around it, its own included, with 3 seconds of rest at both ends; 54 and 89 stop it where it is and starting it again carries on | Doom Wiki "Linedef type", platform table: 53 and 87 "Lowest and Highest Floor (perpetual)", slow, 3s, 54 and 89 "Stop"; its prose: "When this target is used the floor moves perpetually between the two heights. Once triggered this type of linedef runs permanently, even if the motion is temporarily suspended with a Stop type", and the delay is "at both ends of the motion in the case of perpetual lifts". Down first is our own choice, the page doesn't say. Black-box walks of E5M1 to E5M5 with SIGIL: the floor moved once and stayed. No code listings used |
| Operation 7: 37 and 84 take picture and type from the neighbour at the height they arrive at; 84 goes to the lowest floor around it and 98 fast to 8 over the highest (the two were the wrong way round) | Doom Wiki "Linedef type", floor table: 37 and 84 "Dn, Slow, TxTy, Num, Lowest Neighbor Floor", 98 "Dn, Fast, None, Highest Neighbor Floor + 8"; its prose: "A numeric model change looks at the sectors adjoining the tagged sector at the target height, and chooses the one across the lowest numbered two sided line for its model. If no model exists, no change occurs." As before it happens when the floor starts, not when it arrives (labeled approximation). No code listings used |
| Operation 7: 5 raises a floor all the way to the lowest ceiling around it; 119 and 128 are slow, 129 and 130 fast | Doom Wiki "Linedef type", floor table: 5 "Up, Slow, Lowest Neighbor Ceiling" without the "- 8" that 56 and 94 have; 119 and 128 "Slow", 129 and 130 "Fast". No code listings used |
| Operation 7: 46 opens the door with the number that is on the line | Doom Wiki "Linedef type" (prose): "shooting a linedef tagged to it", called a gun door; only manual doors open the room behind their line. No code listings used |
| Operation 7: one shot sets off every gun line it passes before it ends at a wall or a body, nearest first | Not described on the wiki. Black-box evidence from SIGIL's own map data: every eye is two gun lines one unit apart, one shuts the eye and the other opens the way, and the maps can't be finished when a shot sets off only the first. No code listings used |
| Operation 7: the impassable flag stops players and monsters, not shots or missiles | Doom Wiki "Linedef", Doom flags: bit 0 "blocks players and monsters"; only a later port's bit 15 "blocks everything (includes gunshots & missiles)". Black-box: E5M3's cages have their switches behind bars, there to be shot. No code listings used |
| Operation 7: a landing pad that lies exactly on the line between two rooms counts for both | No outside source: an own rule from map data. Of all landing pads in the maps of DOOM.WAD and SIGIL one lies on such a line, in E5M2; only one of its two rooms has the number the teleporters ask for, and without it every way out of that map's lava does nothing. No code listings used |

No GPL Doom/Boom/MBF source was consulted for Operation 7.

| Operation 8: a flyer in a room, or over an edge, with less height than it needs rests on the floor until there is room again | No outside source: an own rule. Until now the engine stopped with an error there. Black-box: E5M8 has four flyers behind a ceiling that goes up slowly, and they wake while it is still too low for them. No code listings used |
| Operation 8: of the walk lines for doors and lifts monsters set off only 4, 10 and 88; teleporters as before; Boom's generalized lines keep their own flag | Doom Wiki "Some Doom II-specific projectiles triggering linedefs" (prose): "The following linedef types can be triggered by non-players", and then 4, 10, 39, 88, 97, 125 and 126; "Linedef type", tables: 10 and 88 "Also Monsters". Black-box: in E5M7 a monster that crosses an 86 ahead of the player shuts the player in. A sister page, "Projectiles triggering linedefs", has the same list and under it a short extract of the original game's source about projectiles; that extract came up with the page, says nothing about this rule and was not used |
| Operation 8: a line across which floor and ceiling go on level does not stop a shot that leans up or down | Doom Wiki "Linedef" for what two-sided lines are; the rest is an own rule from map data: the gun lines of SIGIL's eyes have the same room on both sides, so there is no edge to hit, and in E5M9 a leaning shot shut the eye without opening the way. No code listings used |

Apart from the extract named above, which was not used, no GPL Doom/Boom/MBF source was consulted for Operation 8.

| Operation 9: scenery (torches, lamps, pillars, hanging bodies, evil eyes) neither draws a player's shot up or down nor stops it. Of what is not a monster only the barrel, Commander Keen and the last boss's head do | Doom Wiki "Thing types", the tables for the first two games: the class `*` "Shootable. Player can attack and destroy monster or object" stands with 2035, 72 and 88, and only `O` "Obstacle. Players and monsters must walk around" with the rest. Black-box: in E6M1 a torch behind a rock drew every shot at the last eye up into the rock, and the level could not be finished. The page shows tables only, no code |

No GPL Doom/Boom/MBF source was consulted for Operation 9.
