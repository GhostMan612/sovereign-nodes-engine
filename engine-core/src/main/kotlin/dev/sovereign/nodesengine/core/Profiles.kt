package dev.sovereign.nodesengine.core

/** Compatibility profile. VANILLA_STRICT: extensions inert, deterministic
 *  demo-oracle behavior. SOVEREIGN_EXTENDED: registries/director active. */
enum class EngineProfile { VANILLA_STRICT, SOVEREIGN_EXTENDED }

/**
 * Compatibility level plumbing (M7 Boom; M8 MBF21; M9 ID24).
 * Features are active only when BOTH gates pass: profile is
 * SOVEREIGN_EXTENDED and compat level reaches the feature's level.
 * VANILLA_STRICT therefore stays bit-identical no matter what a map
 * contains, and Boom-compat behavior is unchanged by MBF21 content,
 * MBF21-compat behavior unchanged by ID24 content (M9 four-level
 * inert proof).
 */
enum class CompatLevel { VANILLA, BOOM, MBF21, ID24 }

fun boomFeaturesActive(profile: EngineProfile, compat: CompatLevel): Boolean =
    profile == EngineProfile.SOVEREIGN_EXTENDED && compat.ordinal >= CompatLevel.BOOM.ordinal

fun mbf21FeaturesActive(profile: EngineProfile, compat: CompatLevel): Boolean =
    profile == EngineProfile.SOVEREIGN_EXTENDED && compat.ordinal >= CompatLevel.MBF21.ordinal

fun id24FeaturesActive(profile: EngineProfile, compat: CompatLevel): Boolean =
    profile == EngineProfile.SOVEREIGN_EXTENDED && compat.ordinal >= CompatLevel.ID24.ordinal

enum class CampaignMode(val directorEnabled: Boolean, val carryover: Boolean) {
    CLASSIC(directorEnabled = false, carryover = false),
    CONTINUOUS(directorEnabled = true, carryover = true),
    POWER_FANTASY(directorEnabled = false, carryover = true),
}

data class CampaignSettings(
    val mode: CampaignMode = CampaignMode.CONTINUOUS,
    /** Glenn, 14 Dec 2026: Hell Escalates ON by default in Continuous. */
    val hellEscalates: Boolean = mode == CampaignMode.CONTINUOUS,
    /** Glenn, 14 Dec 2026: flamethrower/Calamity Blade carry back on NG+. */
    val newGamePlusWeaponsCarryBack: Boolean = true,
)
