# 05 — ID24, Boom and MBF21: The Extended Compat Stack

*UltraDooM Doom Encyclopedia. Siblings: [Index](INDEX.md) ·
[01 Timeline and Maps](01-timeline-and-maps.md) ·
[02 Monsters](02-monsters.md) ·
[03 Weapons and Items](03-weapons-and-items.md) ·
[04 Mechanics and Specials](04-mechanics-and-specials.md) ·
[06 Level Design, Seams and Operations](06-level-design-seams-operations.md) ·
[08 Engine and D5 Glossary](08-engine-and-d5-glossary.md) ·
[09 Sources and Clean Room](09-sources-and-clean-room.md).*

[04](04-mechanics-and-specials.md) described the vanilla playsim: 35 tics
per second, 16.16 fixed point, specials 1–137, a 256-byte RNG table. This
chapter describes everything the community — and finally id Software
itself — built on top of it, and how UltraDooM's two profiles map onto it:

- **VANILLA_STRICT** implements compat level `VANILLA` and nothing else.
  Every feature in this chapter is **inert** there (§10).
- **SOVEREIGN_EXTENDED** implements the ladder `VANILLA` ⊂ `BOOM` ⊂
  `MBF21` ⊂ `ID24`, selected per WAD/session, plus Sovereign's own reserved
  ranges (§9). A higher level includes the lower ones; it never redefines
  them silently.

**Evidence labels** as in [04](04-mechanics-and-specials.md):
**[Verified]** documented in a cited public spec; **[Assumed]** UltraDooM's
working interpretation, unproven; **[Undocumented]** not settled by public
specs. The D5 strict demo-sync corpus is **0/8**, so nothing here is
demo-proven yet ([08](08-engine-and-d5-glossary.md)). Documentation and
specification prose only — no source listings, no GPL code
([09](09-sources-and-clean-room.md)).

## 1. The ladder at a glance

| Level | Origin | Adds, in one line |
|---|---|---|
| `VANILLA` | Doom / Doom II v1.9 behaviour | The [04](04-mechanics-and-specials.md) baseline |
| `BOOM` | Boom source port (1998) | Generalised linedefs/sectors, extended specials, conveyors, friction/wind, silent teleports, DEHACKED/BEX maturity |
| `MBF21` | Community spec, v1.0 finalised 30 May 2021 | Parameterised codepointers, new actor/weapon flags, infighting groups, DEHEXTRA content ranges, OPTIONS |
| `ID24` | id Software / Nightdive-era spec (2024), first in Doom + Doom II / Legacy of Rust | Superset of all the above plus UMAPINFO, MUSINFO, JSON control lumps, new monsters/things, reserved special range |

[Verified] ID24 explicitly defines itself as a superset: vanilla features,
Boom, MUSINFO, MBF, DEHEXTRA, MBF21, DSDHacked, and UMAPINFO, with an
ID24-capable port expected to implement all of them. That superset claim is
the reason UltraDooM treats the ladder as cumulative rather than as four
separate engines.

## 2. Boom: generalised linedefs

[Verified] Boom's central idea: instead of enumerating every combination of
trigger × speed × target height × key as its own special number, encode the
combination as **bit fields inside the special number itself**. Boom has
three kinds of linedef types:

- **Regular** — the vanilla types already in Doom II v1.9 (1–137, [04](04-mechanics-and-specials.md) §9).
- **Extended** — new fixed types below 8192 (§3).
- **Generalised** — types from 8192 upward whose bits independently select
  the action's parameters. There are 20,608 of them, allocated as:

| Family | Range (hex) | Count | Parameterised by |
|---|---|---|---|
| Crushers | 0x2F80–0x2FFF | 128 | speed, silent or not, trigger |
| Stairs | 0x3000–0x33FF | 1024 | step size, speed, direction, trigger, monster activation |
| Lifts | 0x3400–0x37FF | 1024 | target, delay, speed, trigger |
| Locked doors | 0x3800–0x3BFF | 1024 | key type (card/skull, any/all), speed, trigger |
| Doors | 0x3C00–0x3FFF | 1024 | open/close behaviour, speed, delay, trigger |
| Ceilings | 0x4000–0x5FFF | 8192 | target height, direction, speed, crush, texture/type change, trigger |
| Floors | 0x6000–0x7FFF | 8192 | target height, direction, speed, texture/type change, trigger |

Trigger encoding (walk/switch/gun/push × once/repeatable, monster
activation) is common across families. Target heights are expressed
relative to neighbours — highest/lowest/next floor or ceiling, floor,
ceiling, shortest lower texture, and so on — the same vocabulary vanilla
specials hardcode one at a time.

[Assumed] For UltraDooM the generalised decoder is a pure function from
special number to an action record, shared by `BOOM`/`MBF21`/`ID24` and
unreachable in `VANILLA`. The audit obligation is exhaustive: all 20,608
numbers must decode, and spot-checking a few is not verification.

## 3. Boom: extended specials and generalised sectors

[Verified] Boom's extended fixed specials (below 8192, above the vanilla
range) add, among others: light-level setting by absolute value, silent
crushers and silent teleports (no fog, no sound, facing preserved or set),
teleports that preserve momentum, **conveyor belts** (scrolling floor that
carries things, with direction/speed from a control line), **friction**
control (ice/mud sectors), **wind/current** pushers, property-transfer
lines (copy light, colormap, or sector properties from a control sector),
and scrolling textures/walls/floors/ceilings in several flavours. Exact
number assignments are in the linedef-type reference cited below; this
chapter deliberately does not re-tabulate them from memory.

[Verified] **Generalised sector types** turn the vanilla sector type
([04](04-mechanics-and-specials.md) §11) into bit fields: bits 0–4 keep the
vanilla lighting codes; bits 5–6 select damage (5/10/20 per second); bit 7
marks secret; bit 8 enables friction effects; bit 9 enables pusher/puller
(wind/current) effects. Lighting, damage, secrecy, and physics become
independently combinable — a secret, flickering, damaging, icy sector is
one number, where vanilla would have needed a new hardcoded type. Texture/
type-change lines can rewrite these bits at runtime (outside lighting).

[Verified] MBF21 later adds two more generalised sector flags on top:
bit 12 (4096), an alternate damage mode reinterpreting the damage bits, and
bit 13 (8192), instant death for grounded monsters. Both are `MBF21`-gated
in UltraDooM; a `BOOM` session must not honour them.

## 4. DEHACKED and BEX

[Verified] **DEHACKED** is a patch format that rewrites the engine's data
tables from a text lump: thing properties (health, speed, radius, flags,
sounds, states), frame/state definitions (sprite, duration, next state,
action), weapon properties, ammo, sounds, and miscellany (initial health,
max armour, and similar constants). It is how total conversions of the
1990s made new monsters out of old slots: no new code, just new data
pointing at existing actions.

[Verified] **BEX** (Boom's extension) makes patches readable and portable:
named flag mnemonics instead of raw bit sums, a `[CODEPTR]` section
assigning actions to frames by name, `[STRINGS]` for text replacement, and
sprite/sound renaming sections. A BEX patch is still data, not code — every
action it can invoke already exists in the engine.

[Assumed] UltraDooM's rule: DEHACKED/BEX patches apply only in
SOVEREIGN_EXTENDED, are parsed into the same internal tables the vanilla
defaults populate, and are applied before level load, never mid-level.
A patch that references an unknown flag or action is rejected loudly, not
partially applied — silent partial application is how desyncs are born.

## 5. MBF21: codepointers, flags, DEHEXTRA

[Verified] **MBF21** (Modder's Best Friend; complevel 21; v1.0 finalised
30 May 2021) is a cross-port specification, developed collaboratively and
first implemented in DSDA-Doom. Its headline change is **parameterised
codepointers**: actions that take up to **eight arguments** stored on the
frame, so one generic action replaces a family of hardcoded ones. In
categories:

- **Monster attacks**: generic projectile, bullet, and melee attacks with
  angle/pitch/offset/spread/damage parameters.
- **Spawning and splash**: spawn an object with offset and velocity;
  radius (splash) damage with parameters.
- **Targeting/tracer**: find, seek, and clear a tracer (homing behaviour
  without hardcoding the revenant).
- **Jumps**: conditional state jumps — by chance, health below a value,
  target/tracer in sight, target/tracer closer than a distance, flags set.
- **Flag mutation**: add/remove actor flags at runtime.
- **Weapon actions**: generic weapon projectile/bullet/melee, weapon sound,
  weapon noise-alert, consume-ammo, check-ammo and refire/gun-flash jumps.

[Verified] **New actor flags** expose previously hardcoded behaviour:
low gravity, short missile range, damage-ignored (others will not target
it), no radius damage, forced radius damage, higher missile probability,
half-distance missile probability, no targeting threshold, long melee range
(the revenant's proximity shyness), boss behaviour (full-volume sounds,
splash immunity), the per-episode boss-death trigger flags, ripper
projectiles, and full-volume sound. **Infighting and projectile groups**
give granular control: which species may infight which, and which
projectiles/splash a thing is susceptible to — barons and hell knights can
be made to infight, imps made immune to cacodemon fireballs, and so on.
Weapon flags include no-auto-switch-to. An **OPTIONS** lump lets a WAD
declare required compatibility settings instead of relying on the player
to set them.

[Verified] **DEHEXTRA** (DeHackEd Extended) supplies the content headroom
MBF21 assumes: **100 additional things** (numbered 150–249 in the DEHEXTRA
layout; DeHackEd thing numbers 151–250), **100 additional sprites**
(145–244), **2,910 additional states/codepointer slots** (1089–3999), and
**200 additional sounds** (500–699) — new monsters and weapons without
evicting stock content. DSDHacked extends the same idea further (effectively
unbounded thing/state/sprite/sound counts) and is part of the ID24 baseline.

[Assumed] In UltraDooM, MBF21 codepointers are implemented as data-driven
actions over the same state machine as vanilla ([02](02-monsters.md),
[03](03-weapons-and-items.md)); argument units (fixed-point distances and
angles, chance out of 256) follow the MBF21 spec text, and any argument
whose unit the spec leaves ambiguous is [Undocumented] until cited, not
guessed.

## 6. MUSINFO

[Verified] **MUSINFO** is a control lump (originating in Risen3D, widely
supported, part of the ID24 baseline) that associates music lumps with
numbers per map. Music-changer things with editor numbers **14100–14164**
trigger changes: 14100 returns to the map's default music, 14101–14164
select the numbered track. The change fires when the player enters the
sector containing the changer, after a **30-tic delay** so that straddling
a boundary does not thrash the soundtrack. It is presentation-layer: music
state must never feed the playsim or consume playsim RNG
([04](04-mechanics-and-specials.md) §4). ID24's music line specials (§7)
are the immediate, line-driven alternative.

## 7. ID24

[Verified] **ID24** began as "RNR24" in Rum and Raisin Doom, was licensed
and renamed for Doom + Doom II (2024), and was first used by the Legacy of
Rust episode. The specification documents (0.99.1, then draft 0.99.2) are
**CC0** — public-domain documentation, freely implementable — while the
reference code is GPL. That split is exactly what a clean-room engine wants:
implement from the CC0 spec prose, never from the GPL code
([09](09-sources-and-clean-room.md)). [Undocumented] A finalised spec
revision was still forthcoming at the time of the cited Doom Wiki revision;
UltraDooM pins its ID24 behaviour to a named spec revision and records
which one, rather than chasing a moving target silently [Assumed as policy].

### 7.1 UMAPINFO

[Verified] **UMAPINFO** is the cross-port map-metadata lump (introduced in
PrBoom+, 2017): per-map level name, author, label, next/next-secret map,
sky texture, music, par time, intermission text, episode definitions, and
**bossaction** — activate a line special when all monsters of a type die,
generalising the hardcoded tag-666/667 boss triggers. ID24 extends it:
bossaction may name a thing by DeHackEd number, a new `bossactionednum`
resolves by editor number, and `enteranim`/`exitanim` properties define
intermission scripts via JSON lumps. [Assumed] In UltraDooM, UMAPINFO is
honoured in SOVEREIGN_EXTENDED at `MBF21` and `ID24` (it predates ID24);
in `VANILLA` it is ignored entirely, so a strict session follows hardcoded
progression exactly.

### 7.2 JSON control lumps: GAMECONF, SBARDEF, SKYDEFS, DEMOLOOP

[Verified] ID24 adds JSON-format control lumps replacing hardcoded data:

- **GAMECONF** — general WAD information (title, author, IWAD requirements,
  and similar), including, from 0.99.2, applying a palette translation to
  every graphic asset in the WAD.
- **SBARDEF** — status-bar definition: layout and elements as data instead
  of a fixed 320×200 bar.
- **SKYDEFS** — sky definitions (texture, scrolling, per-map assignment)
  as data.
- **DEMOLOOP** — the attract-mode demo loop as data, previously hardcoded.

[Assumed] All four are presentation/metadata layer in UltraDooM: they may
change what is drawn and which demo plays on the title screen, never
playsim state. A malformed JSON lump is an error at load, not a silent
fallback to defaults that differ per machine.

### 7.3 Texture/flat interchange and floor/ceiling transforms

[Verified] In ID24, **any texture or flat can be used on any surface**:
wall textures (from TEXTURE1/2) render on floors and ceilings at 1:1
texel-to-unit scale without power-of-two clamping, tiling by flat rules;
flats render on walls. Transparent texels on a solid surface render as
palette index 0, and composite textures clear to index 0 before
compositing. This deletes a whole class of "wrong lump type" map errors —
and a whole class of vanilla quirks, which is why it is `ID24`-gated.

[Verified] **Floor and ceiling texture transforms** are line specials
2048–2056: offset by the line's direction vector, rotate by the line's
angle, or offset-then-rotate, for floor, ceiling, or both, always computed
from the world origin. They are static ("always" usage), applied at level
load like Boom's static scrollers.

### 7.4 Music-change, reset-exit, tinting, and scrolling specials

[Verified] ID24's defined specials currently occupy **2048–2098**:

| Range | Function |
|---|---|
| 2048–2056 | Floor/ceiling offset/rotate (§7.3) |
| 2057–2068 | Change music (loop or once; W/S/G × once/repeat), track named by upper/lower texture for front/back activation; immediate, unlike MUSINFO's delay; missing lump or unset texture = no change |
| 2069–2074 | Reset exits: exit to next/secret map **and reset inventory**, replacing death-exit hacks |
| 2075–2081 | Sector tinting: set target sector's colormap directly (static or triggered), overriding Boom property-transfer defaults |
| 2082–2086 | Scroll both sidedefs of a line together (cardinal direction, or by sector scroll/movement values) |
| 2087–2098 | Music change with reset-to-default when no track is defined |

### 7.5 Reserved specials: 2048–4095

> **Correction (16 Dec 2026):** the ID24 **reserved** special range is
> **2048–4095**; **2048–2098** is only the portion **defined** so far
> (§7.4). Any shorthand that calls 2048–2098 itself "the reserved range"
> is wrong and must not be used to justify allocating Sovereign specials
> at 2099–4095.

[Verified, correcting a common shorthand] The **reserved** range is
**2048–4095 inclusive** — every special with bit 0x0800 set, outside the
Boom generalised range — reserved for id Software and affiliates. 2048–2098
is merely the portion **defined so far** (§7.4). Defining your own special
anywhere in 2048–4095 violates the ID24 specification. (ZokumBSP's specials
— 998, 999, 1048, 1078–1086 at the time of writing — are likewise respected
and reserved.) UltraDooM therefore allocates **no** Sovereign specials in
2048–4095; see §9 for where Sovereign numbers live instead.

### 7.6 New things: editor numbers 36864–36917

[Verified] ID24 defines new things at editor numbers **36864–36917**
(signed representation −28672 to −28619, because classic thing records are
signed 16-bit and these numbers overflow it — an implementation must read
thing types as unsigned or sign-extend deliberately, a classic clean-room
trap). The roster: new **monsters** 36864–36871 (Ghoul, Banshee,
Mindweaver, Shocktrooper, Vassago, Tyrant and two Tyrant boss variants),
decorations 36873–36895, obstacles 36872 and 36896–36906, light sources
36907–36909, ambient-sound things 36910–36913, ammunition 36914–36915
(fuel can/tank), and weapons 36916–36917 (heatwave generator, incinerator).

> **Correction (16 Dec 2026):** spec numbers are not the only numbers in
> the wild — the Legacy of Rust `id1.wad` build uses **legacy editor
> numbers 3007–3014** for the ID24 monsters, versus the spec range
> **36864–36917** above **[verified]**. Thing-type resolution must accept
> both (see [02](02-monsters.md) §3); neither range may be treated as a
> typo for the other.
Behaviour is defined via ID24HACKED (the ID24 extension of DEHACKED,
including a self-damage factor from 0.99.2); the sprites/sounds live in the
separate `id24res.wad` resource file, with Freedoom's FD24 as the free
replacement project. [Assumed] UltraDooM implements the behaviours from the
CC0 spec and treats the resource WAD as user-supplied content, never
bundled; per-monster detail belongs in [02](02-monsters.md) and
[03](03-weapons-and-items.md).

## 8. What ID24 does not fix

[Verified by absence from the spec's feature list; labelled accordingly]
ID24 is a superset of the classic feature set, not a new geometry model:

- **No true room-over-room.** A sector still has exactly one floor height
  and one ceiling height. There are no stacked playable floors in the
  classic sense, no 3D floors as a mapping primitive, no slopes as
  geometry. Verticality is still faked the classic way — lifts, stairs,
  teleports, and texture tricks ([06](06-level-design-seams-operations.md)).
  Anyone promising "ID24 floors" is describing a different port's feature.
- **No scripting language.** Behaviour is still data: specials, DEHACKED/
  MBF21 actions, UMAPINFO bossactions, JSON lumps. There is no ACS/ZScript
  equivalent, by design — that constraint is what keeps ID24 implementable
  by every port.
- **No change to the playsim core.** 35 tics, 16.16 fixed point, footprint
  collision, and the RNG discipline of [04](04-mechanics-and-specials.md)
  carry through unchanged; ID24 content is still demo-syncable in
  principle, given a demo format that records the compat level
  [Assumed].
- **No freelook/jump standardisation.** Presentation and input extensions
  remain port choices, not spec (§11).

## 9. Sovereign reserved ranges

[Assumed — Sovereign policy, not a community standard] UltraDooM reserves
**thing editor numbers 3100–3199** for Sovereign-native things (campaign
and module content; see [01](01-timeline-and-maps.md) and
[06](06-level-design-seams-operations.md)). The range is chosen to avoid:
vanilla editor numbers, DEHEXTRA's DeHackEd-number space (a different
numbering, but confusion is its own bug), MUSINFO changers (14100–14164),
ID24 things (36864–36917), and the ID24 reserved specials (2048–4095,
§7.5) — Sovereign allocates no line specials there, and any future Sovereign
specials must be allocated outside every range this chapter lists as
reserved, with the allocation recorded here before use. Sovereign things
exist only in SOVEREIGN_EXTENDED; in `VANILLA` a 3100-series thing is
unknown and must be skipped or rejected, never substituted with a vanilla
lookalike that would change gameplay silently.

## 10. Compat inertness: the proof idea

The load-bearing promise of the two-profile design: **extended features
cannot leak into VANILLA_STRICT.** "We were careful" is not a proof. The
proof idea UltraDooM builds against [Assumed as method; the obligation is
the point]:

1. **Single gate.** Every extended behaviour — generalised decoding,
   DEHACKED application, MBF21 codepointers/flags, UMAPINFO, JSON lumps,
   ID24 specials/things, Sovereign things — is reachable only through a
   compat-level check against the session's declared level. No feature
   checks a global "extended mode" flag scattered through the playsim.
2. **Inertness tests.** For each feature, a test WAD exercising it is run at
   every lower compat level and must produce state identical to the same
   WAD with the feature removed: a generalised linedef in `VANILLA` does
   nothing; an MBF21 flag in `BOOM` does nothing; an ID24 music special in
   `MBF21` does nothing; a 3100-series thing in `VANILLA` spawns nothing.
3. **Demo corpus as the top-level check.** The D5 corpus (eight Freedoom
   demos, currently **0/8**) runs in VANILLA_STRICT; any leak that changes
   RNG draws, iteration order, or collision shows up as desync. Inertness
   tests localise the leak; D5 proves there is none that matters.
4. **No silent upgrades.** A WAD declaring `ID24` content (GAMECONF,
   UMAPINFO bossactionednum, 36864-series things) loaded into a `VANILLA`
   session is refused or explicitly downgraded with a warning — never
   half-played.

Until D5 passes, inertness is [Assumed], however good the tests look. That
is the honest status and this encyclopedia will keep saying so.

## 11. Display: resolutions, widescreen, and the strict baseline

[Assumed — Sovereign presentation policy] SOVEREIGN_EXTENDED renders at HD
and FHD with **widescreen as the default** aspect: the extra horizontal
field of view is presentation only. VANILLA_STRICT presents the classic
**320×200** frame (scaled to the display, aspect-corrected as a display
choice, but simulated and composed as 320×200-class). The rule that makes
this safe: **nothing the renderer shows may feed back into the playsim** —
autoaim slope search, monster sight checks, sound propagation, and use-ray
range (64 units, [04](04-mechanics-and-specials.md) §9) are computed from
playsim state identically at every resolution. Widescreen lets the player
*see* more; it must never let the player *hit* more, or demos recorded at
one aspect desync at another. SBARDEF (§7.2) is the ID24-native way to make
the status bar resolution-aware as data; Sovereign's own HUD follows the
same data-driven rule.

## Sources

- Doom Wiki, "ID24" — superset baseline, reserved specials 2048–4095,
  defined specials 2048–2098, new things 36864–36917, CC0 spec / GPL code
  split, JSON lumps: https://doomwiki.org/wiki/ID24
- ID24 0.99.2 draft specifications (CC0 documents, Google Drive):
  https://drive.google.com/drive/folders/1okmh2M2pIjIKnkJNsdphSWrmtp0_MncU?usp=sharing
- MBF21 full specification: https://github.com/doom-cross-port-collab/mbf21/blob/master/docs/spec.md
- Doom Wiki, "MBF21" (complevel 21, finalised 30 May 2021):
  https://www.doomwiki.net/wiki/MBF21
- Doom Wiki, "Linedef type" — Boom regular/extended/generalised types and
  generalised ranges: https://doomwiki.org/wiki/Linedef_type
- Doom Wiki, "DEHEXTRA" — things 150–249, sprites 145–244, states
  1089–3999, sounds 500–699: https://doomwiki.org/wiki/DEHEXTRA
- Doom Wiki, "MUSINFO" — changers 14100–14164, 30-tic delay:
  https://doomwiki.org/wiki/MUSINFO
- Doom Wiki, "UMAPINFO" — map metadata keys, bossaction:
  https://doomwiki.org/wiki/UMAPINFO
- Matt Fell, *The Unofficial Doom Specs* (v1.666, 1994) — vanilla format
  baseline: https://ruinworld.sourceforge.net/notes/dmsp1666.html

*Previous: [04 Mechanics and Specials](04-mechanics-and-specials.md).
Next: [06 Level Design, Seams and Operations](06-level-design-seams-operations.md).*
