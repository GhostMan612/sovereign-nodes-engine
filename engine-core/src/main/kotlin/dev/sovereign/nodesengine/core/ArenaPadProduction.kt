// Lane01 ArenaPad production caller, UltraDooM Round3.
// Base: PR #11 db570da, suite 342, FULL 10823, corpus 0/8, anchor 5eefbb22.
// Clean-room Route B: no Doom source/GPL, no BYO/import, no WAD/music
// payload. This file is the ONLY production entry point for the ArenaPad
// gate/registry (ArenaPad.kt): hosts and the pack bake call
// installArenaPads()/arenaPadBakeDenials() instead of touching
// registerArenaPadThings()/permissionGate() directly, so permission is
// checked before anything registers and a denial registers nothing.
package dev.sovereign.nodesengine.core

/**
 * Pads declared by the baked pack. Empty today: no pad payload is baked,
 * so every production path below is a no-op and current packs/anchor are
 * unchanged. Declaring a pad here (or via bake-pack.sh --pads) arms the
 * fail-closed gate; Every catalogue pad as shipped (txtSha256 = null,
 * PERSONAL_ONLY; GothicDM host defaults to PLUTONIA_MAP24 since R4 but
 * its arena map is also TBD) denies every build until the verbatim author txt is
 * captured + hashed bake-side. Never add a pad whose payload is not in
 * the pack, and never hash/commit the txt itself.
 */
object ArenaPadProduction {
    val declaredPads: List<PadDef> = emptyList()

    /** Known pad definitions by id, for the bake CLI. Lookup only;
     *  presence here does NOT declare a pad for runtime or bake. */
    val knownPads: Map<String, PadDef> = ALL_ARENA_PADS.associateBy { it.padId }
}

sealed interface ArenaPadInstall {
    /** Profile/mode inert (VANILLA_STRICT or Classic): nothing
     *  registered, playsim hash unchanged, declared pads absent by
     *  design. Permission is still enforced at bake time for every
     *  build kind (arenaPadBakeDenials), inert or not. */
    data object Inert : ArenaPadInstall

    /** Active profile/mode but no pads declared: nothing registered.
     *  A stray 3110-3112 thing in a map stays inert unknown content
     *  and never wakes sovereignTick (Simulator 3101..3109 unchanged). */
    data object NoPads : ArenaPadInstall

    /** Gate passed; 3110/3111/3112 registered inert; one fresh trial
     *  per declared pad. Host owns/merges trials across map builds —
     *  registries are rebuilt per map, trial progress must not be. */
    data class Installed(val trials: Map<String, ArenaTrial>) : ArenaPadInstall

    /** Fail-closed: NOTHING was registered. Host must fail the map
     *  build / bake with these reasons, never fall back to running
     *  the pad (or the pack) without the gate. */
    data class Denied(val reasons: List<String>) : ArenaPadInstall
}

/**
 * Production install: gate first, register last, atomic on denial.
 * Order is load-bearing:
 *  1. structural checks (blank/duplicate padId) — always, even inert,
 *     so a malformed declaration cannot hide behind a strict profile;
 *  2. inert profile/mode -> Inert (no registration, no permission
 *     verdict at runtime; bake enforces permission for all builds);
 *  3. no pads -> NoPads (no registration; current packs unchanged);
 *  4. permission bakeGate -> any denial is Denied, nothing registered;
 *  5. 3110-3112 preflight: if DEHACKED/ID24/other content already
 *     claimed a pad number, Denied (not a duplicate-registration
 *     crash, and never a silent replace);
 *  6. register inert defs + create trials.
 * Call AFTER Vanilla/Boom/Sovereign/ID24/DEHACKED registration so step
 * 5 sees every competing claim. [build] is PERSONAL for the personal
 * baked APK; distributable builds must pass DISTRIBUTABLE (extraction
 * then passes only REUSE_WITH_CREDIT).
 */
fun installArenaPads(
    registries: EngineRegistries,
    profile: EngineProfile,
    mode: CampaignMode,
    pads: List<PadDef> = ArenaPadProduction.declaredPads,
    build: BuildKind = BuildKind.PERSONAL,
): ArenaPadInstall {
    val structural = mutableListOf<String>()
    if (pads.any { it.padId.isBlank() }) structural += "blank padId declared"
    val dupes = pads.groupBy { it.padId }.filterValues { it.size > 1 }.keys
    if (dupes.isNotEmpty()) structural += "duplicate padId declared: ${dupes.sorted()}"
    if (structural.isNotEmpty()) return ArenaPadInstall.Denied(structural)

    if (!arenaPadActive(profile, mode)) return ArenaPadInstall.Inert
    if (pads.isEmpty()) return ArenaPadInstall.NoPads

    val denials = bakeGate(pads, build)
    if (denials.isNotEmpty()) return ArenaPadInstall.Denied(denials)

    val claimed = listOf(PadThings.ENTRY, PadThings.EXIT, PadThings.PLAQUE)
        .filter { registries.things[ThingId(it)] != null }
    if (claimed.isNotEmpty())
        return ArenaPadInstall.Denied(
            listOf("pad thing numbers already registered: $claimed"))

    registerArenaPadThings(registries)
    return ArenaPadInstall.Installed(
        pads.associate { it.padId to ArenaTrial(it, profile, mode) })
}

/**
 * Bake-side gate for scripts/bake-pack.sh (via tools-wad arenapad-gate):
 * permission verdict for every declared pad, regardless of runtime
 * profile/mode — an inert runtime must never smuggle unpermitted
 * payload into a distributable pack. Empty = bake may proceed.
 * Unknown pad ids are denials, never silently dropped.
 */
fun arenaPadBakeDenials(padIds: List<String>, build: BuildKind): List<String> {
    val unknown = padIds.filter { it !in ArenaPadProduction.knownPads }
    val known = padIds.mapNotNull { ArenaPadProduction.knownPads[it] }
    return unknown.map { "$it: unknown pad id (fail-closed)" } + bakeGate(known, build)
}
