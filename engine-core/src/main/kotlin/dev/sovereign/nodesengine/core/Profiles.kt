package dev.sovereign.nodesengine.core

/** Compatibility profile. VANILLA_STRICT: extensions inert, deterministic
 *  demo-oracle behavior. SOVEREIGN_EXTENDED: registries/director active. */
enum class EngineProfile { VANILLA_STRICT, SOVEREIGN_EXTENDED }

/**
 * Compatibility level plumbing (M7 stub; M8 extends with MBF21/ID24).
 * Boom features are active only when BOTH gates pass: profile is
 * SOVEREIGN_EXTENDED and compat level is at least BOOM. VANILLA_STRICT
 * therefore stays bit-identical no matter what a map contains.
 */
enum class CompatLevel { VANILLA, BOOM }

fun boomFeaturesActive(profile: EngineProfile, compat: CompatLevel): Boolean =
    profile == EngineProfile.SOVEREIGN_EXTENDED && compat.ordinal >= CompatLevel.BOOM.ordinal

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
