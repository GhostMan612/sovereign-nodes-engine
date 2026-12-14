package dev.sovereign.nodesengine.core

/** Compatibility profile. VANILLA_STRICT: extensions inert, deterministic
 *  demo-oracle behavior. SOVEREIGN_EXTENDED: registries/director active. */
enum class EngineProfile { VANILLA_STRICT, SOVEREIGN_EXTENDED }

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
