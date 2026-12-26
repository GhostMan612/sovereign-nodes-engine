package dev.sovereign.nodesengine.core

/** Locked campaign definition as data (Glenn, 13-14 Dec 2026).
 *  Story order; Master Levels are hidden secret branches, not a chapter. */

data class Chapter(val id: String, val title: String, val mapCount: Int)

data class SecretBranch(
    val masterLevel: String,
    val wadFile: String,
    val author: String,
    val hostChapter: String,
    val hostMap: String,
    /** Nested secret-inside-a-secret (Bad Dream inside Express Elevator). */
    val nestedIn: String? = null,
)

object Campaign {
    val chapters: List<Chapter> = listOf(
        Chapter("E1", "Knee-Deep in the Dead", 9),
        Chapter("E2", "The Shores of Hell", 9),
        Chapter("E3", "Inferno", 9),
        Chapter("E4", "Thy Flesh Consumed", 9),
        Chapter("E5", "SIGIL", 9),
        Chapter("E6", "SIGIL II", 9),
        Chapter("DOOM2", "Doom II: Hell on Earth", 32),
        Chapter("NRFTL", "No Rest for the Living", 9),
        Chapter("PLUTONIA", "The Plutonia Experiment", 32),
        Chapter("TNT", "TNT: Evilution", 32),
        Chapter("RUST", "Legacy of Rust", 16),
    )

    /** All 21 hidden branches; placement locked 14 Dec 2026. */
    val secretBranches: List<SecretBranch> = listOf(
        SecretBranch("Attack", "ATTACK.WAD", "Tim Willits", "DOOM2", "MAP02"),
        SecretBranch("The Combine", "COMBINE.WAD", "Christen Klie", "DOOM2", "MAP04"),
        SecretBranch("The Catwalk", "CATWALK.WAD", "Christen Klie", "DOOM2", "MAP06"),
        SecretBranch("The Fistula", "FISTULA.WAD", "Christen Klie", "DOOM2", "MAP08"),
        SecretBranch("Subterra", "SUBTERRA.WAD", "Tom Mustaine", "DOOM2", "MAP09"),
        SecretBranch("Subspace", "SUBSPACE.WAD", "Tom Mustaine", "DOOM2", "MAP11"),
        SecretBranch("Canyon", "CANYON.WAD", "Tim Willits", "DOOM2", "MAP13"),
        SecretBranch("The Garrison", "GARRISON.WAD", "Christen Klie", "DOOM2", "MAP14"),
        SecretBranch("Paradox", "PARADOX.WAD", "Tom Mustaine", "DOOM2", "MAP17"),
        SecretBranch("Virgil's Lead", "VIRGIL.WAD", "John Anderson (Dr. Sleep)", "DOOM2", "MAP21"),
        SecretBranch("Minos' Judgement", "MINOS.WAD", "John Anderson (Dr. Sleep)", "DOOM2", "MAP22"),
        SecretBranch("Nessus", "NESSUS.WAD", "John Anderson (Dr. Sleep)", "DOOM2", "MAP25"),
        SecretBranch("Geryon", "GERYON.WAD", "John Anderson (Dr. Sleep)", "DOOM2", "MAP26"),
        SecretBranch("Vesperas", "VESPERAS.WAD", "John Anderson (Dr. Sleep)", "DOOM2", "MAP27"),
        SecretBranch("Mephisto's Maosoleum", "MEPHISTO.WAD", "Sverre Andre Kvernmo", "DOOM2", "MAP28"),
        SecretBranch("Bloodsea Keep", "BLOODSEA.WAD", "Sverre Andre Kvernmo", "DOOM2", "MAP29"),
        SecretBranch("The Express Elevator to Hell", "TEETH.WAD", "Sverre Andre Kvernmo", "NRFTL", "LEVEL4"),
        SecretBranch("Bad Dream", "TEETH.WAD", "Sverre Andre Kvernmo", "NRFTL", "LEVEL4",
            nestedIn = "The Express Elevator to Hell"),
        SecretBranch("Black Tower", "BLACKTWR.WAD", "Sverre Andre Kvernmo", "PLUTONIA", "MAP29"),
        SecretBranch("Titan Manor", "MANOR.WAD", "Jim Flynn", "TNT", "MAP20"),
        SecretBranch("Trapped on Titan", "TTRAP.WAD", "Jim Flynn", "TNT", "MAP27"),
    )
}
