package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.core.AmmoType
import dev.sovereign.nodesengine.core.Campaign
import dev.sovereign.nodesengine.core.CampaignMode
import dev.sovereign.nodesengine.core.CampaignSettings
import dev.sovereign.nodesengine.core.SecretBranch
import dev.sovereign.nodesengine.sim.Simulator

/**
 * M4-6 campaign advance + carryover. Locked order/modes/branches are
 * Campaign data (Glenn 13-14 Dec 2026); this file is the state machine
 * that walks it. Map lump names follow documented naming (E#M# for
 * episodes, MAP## for Doom II-style chapters); SIGIL/NRFTL/Legacy map
 * naming is our convention, labeled assumed until WADs are in hand.
 */

data class PlayerCarryover(
    val health: Int = 100,
    val armor: Int = 0,
    val armorType: Int = 0,
    val backpack: Boolean = false,
    val ammo: Map<AmmoType, Int> = mapOf(AmmoType.BULLETS to 50),
    val weapons: Set<String> = setOf("fist", "pistol"),
    val currentWeapon: String = "pistol",
) {
    companion object {
        val PISTOL_START = PlayerCarryover()
        fun from(sim: Simulator): PlayerCarryover = PlayerCarryover(
            health = sim.health, armor = sim.armor, armorType = sim.armorType,
            backpack = sim.backpack, ammo = sim.ammo.toMap(),
            weapons = sim.ownedWeapons.toSet(), currentWeapon = sim.currentWeapon,
        )
    }
}

object CarryoverRules {
    /** Heavy ammo kept across a chapter boundary in Continuous: 1/3,
     *  inside Glenn's locked 25-40% band. Bullets/shells keep 1/2. */
    fun chapterToll(carry: PlayerCarryover): PlayerCarryover {
        fun keep(type: AmmoType, num: Int, den: Int): Int =
            ((carry.ammo[type] ?: 0) * num + den - 1) / den
        return carry.copy(
            // Health/armor reset toward 100/0: surplus halves, deficit heals to 100.
            health = if (carry.health > 100) 100 + (carry.health - 100) / 2 else 100,
            armor = carry.armor / 2,
            armorType = if (carry.armor / 2 == 0) 0 else carry.armorType,
            ammo = mapOf(
                AmmoType.BULLETS to keep(AmmoType.BULLETS, 1, 2),
                AmmoType.SHELLS to keep(AmmoType.SHELLS, 1, 2),
                AmmoType.ROCKETS to keep(AmmoType.ROCKETS, 1, 3),
                AmmoType.CELLS to keep(AmmoType.CELLS, 1, 3),
                AmmoType.FUEL to keep(AmmoType.FUEL, 1, 3),
            ),
            // Weapons + backpack always carry in Continuous.
        )
    }

    /** Carryover entering [chapterBoundary] under [mode]. Within a
     *  chapter every mode carries fully except Classic chapter starts. */
    fun entering(
        carry: PlayerCarryover,
        mode: CampaignMode,
        chapterBoundary: Boolean,
        newGamePlus: Boolean = false,
        settings: CampaignSettings = CampaignSettings(),
    ): PlayerCarryover {
        var result = when {
            !chapterBoundary -> carry
            mode == CampaignMode.CLASSIC -> PlayerCarryover.PISTOL_START
            mode == CampaignMode.CONTINUOUS -> chapterToll(carry)
            else -> carry // POWER_FANTASY: no toll, deliberate BFG parade
        }
        if (newGamePlus && settings.newGamePlusWeaponsCarryBack) {
            // Glenn 14 Dec: flamethrower/Calamity Blade carry back to E1 on NG+.
            result = result.copy(
                weapons = result.weapons + setOf("flamethrower", "calamity-blade"),
                ammo = result.ammo + (AmmoType.FUEL to maxOf(result.ammo[AmmoType.FUEL] ?: 0, 100)),
            )
        }
        return result
    }
}

/** Where the campaign currently stands. Branch play remembers its host
 *  so exit returns to the next campaign map, never replays the host. */
data class CampaignPosition(
    val chapterIndex: Int = 0,
    val mapIndex: Int = 0, // 0-based within chapter
    val branch: SecretBranch? = null,
    val discoveredBranches: Set<String> = emptySet(),
    val completedBranches: Set<String> = emptySet(),
    val newGamePlus: Boolean = false,
    /** Named-elite trophy kills (M10): finale champions + branch
     *  wardens, Glenn 14 Dec named elites everywhere. */
    val trophies: Set<String> = emptySet(),
) {
    val chapter get() = Campaign.chapters[chapterIndex]
    /** Normal finale: E#M8 / MAP30 (secret maps sit after it in lump order). */
    val normalFinaleIndex: Int
        get() = when {
            chapter.id.startsWith("E") -> 7
            chapter.mapCount == 32 -> 29
            else -> chapter.mapCount - 1
        }
    val isFinaleMap: Boolean get() = branch == null && mapIndex == normalFinaleIndex
    val isCampaignEnd: Boolean
        get() = branch == null && chapterIndex == Campaign.chapters.lastIndex && isFinaleMap

    fun mapLumpName(): String = branch?.let { "BRANCH:${it.wadFile}" }
        ?: CampaignMaps.mapName(chapter.id, mapIndex)

    /** Branches hosted on the current map (secret-exit overlay data). */
    fun branchesHere(): List<SecretBranch> = Campaign.secretBranches.filter {
        it.hostChapter == chapter.id && it.hostMap == hostMapKey() && it.nestedIn == null
    }

    fun hostMapKey(): String = when (chapter.id) {
        "DOOM2", "PLUTONIA", "TNT" -> "MAP%02d".format(mapIndex + 1)
        "NRFTL" -> "LEVEL${mapIndex + 1}"
        else -> "E${chapterIndex + 1}M${mapIndex + 1}"
    }

    /** Chapter-select view: undiscovered branches marked, never hidden. */
    fun branchSelect(): List<Pair<SecretBranch, String>> =
        Campaign.secretBranches.map { branch ->
            branch to when (branch.masterLevel) {
                in completedBranches -> "COMPLETED"
                in discoveredBranches -> "DISCOVERED"
                else -> "UNDISCOVERED"
            }
        }

    /** Named elite for chapter finales + Master branches (Glenn 14 Dec:
     *  named elites everywhere, trophy tracking). Deterministic names. */
    fun namedElite(): String? = when {
        branch != null -> "Warden of ${branch.masterLevel}"
        isFinaleMap -> "Champion of ${chapter.title}"
        else -> null
    }

    /** Record the current map's named-elite kill, if any (M10 hook:
     *  host calls on elite death; finale/branch only). */
    fun recordNamedEliteKill(): CampaignPosition {
        val name = namedElite() ?: return this
        return copy(trophies = trophies + name)
    }

    /** Trophy case for chapter select: every finale champion and
     *  branch warden, claimed or not, never hidden. */
    fun trophyCase(): List<Pair<String, Boolean>> {
        val names = Campaign.chapters.map { "Champion of ${it.title}" } +
            Campaign.secretBranches.map { "Warden of ${it.masterLevel}" }
        return names.map { it to (it in trophies) }
    }
}

object CampaignMaps {
    fun mapName(chapterId: String, mapIndex: Int): String = when (chapterId) {
        "E1", "E2", "E3", "E4" -> "${chapterId}M${mapIndex + 1}"
        "E5" -> "E5M${mapIndex + 1}" // SIGIL, assumed naming
        "E6" -> "E6M${mapIndex + 1}" // SIGIL II, assumed naming
        "DOOM2", "PLUTONIA", "TNT" -> "MAP%02d".format(mapIndex + 1)
        "NRFTL" -> "MAP%02d".format(mapIndex + 1) // assumed
        "RUST" -> if (mapIndex < 8) "MAP%02d".format(mapIndex + 1)
            else "MAP%02d".format(mapIndex + 1) // Legacy two episodes, assumed
        else -> "MAP%02d".format(mapIndex + 1)
    }

    /** Secret-exit destinations inside a chapter (documented Doom
     *  structure: E1M3->E1M9, MAP15->MAP31->MAP32 shape). Simplified
     *  table; branch overlay is separate and takes precedence in campaign. */
    fun secretExitTarget(chapterId: String, mapIndex: Int): Int? = when {
        chapterId.startsWith("E") && mapIndex == 2 -> 8
        chapterId in setOf("DOOM2", "PLUTONIA", "TNT") && mapIndex == 14 -> 30
        chapterId in setOf("DOOM2", "PLUTONIA", "TNT") && mapIndex == 30 -> 31
        else -> null
    }
}

sealed interface AdvanceResult {
    data class NextMap(val position: CampaignPosition, val chapterBoundary: Boolean) : AdvanceResult
    data class EnterBranch(val position: CampaignPosition) : AdvanceResult
    data class ReturnFromBranch(val position: CampaignPosition) : AdvanceResult
    data object CampaignComplete : AdvanceResult

    /** Repeated exit event for a boundary already advanced past
     *  (cluster-exit idempotency, Round 18): no position, carryover,
     *  or phase change; the host must not re-toll or re-enter. */
    data object AlreadyAdvanced : AdvanceResult
}

object CampaignAdvance {
    /**
     * Advance after a level exit. [secretExit] + a branch hosted here
     * enters the branch (discovery recorded); branch exit returns to
     * the map after the host. Nested branch (Bad Dream) is entered
     * from inside its parent branch via [enterNested].
     */
    fun advance(position: CampaignPosition, secretExit: Boolean): AdvanceResult {
        position.branch?.let { branch ->
            val done = position.copy(
                branch = null,
                completedBranches = position.completedBranches + branch.masterLevel,
            )
            // Return to next campaign map after the host.
            return nextCampaignMap(done)
        }
        if (secretExit) {
            val branch = position.branchesHere()
                .firstOrNull { it.masterLevel !in position.completedBranches }
            if (branch != null) {
                return AdvanceResult.EnterBranch(
                    position.copy(
                        branch = branch,
                        discoveredBranches = position.discoveredBranches + branch.masterLevel,
                    ),
                )
            }
            CampaignMaps.secretExitTarget(position.chapter.id, position.mapIndex)?.let { target ->
                return AdvanceResult.NextMap(position.copy(mapIndex = target), chapterBoundary = false)
            }
        }
        return nextCampaignMap(position)
    }

    fun enterNested(position: CampaignPosition): AdvanceResult? {
        val parent = position.branch ?: return null
        val nested = Campaign.secretBranches.firstOrNull { it.nestedIn == parent.masterLevel }
            ?: return null
        return AdvanceResult.EnterBranch(
            position.copy(
                branch = nested,
                discoveredBranches = position.discoveredBranches + nested.masterLevel,
                completedBranches = position.completedBranches + parent.masterLevel,
            ),
        )
    }

    private fun nextCampaignMap(position: CampaignPosition): AdvanceResult {
        // Secret maps (index 8 episodes / 30-31 MAP chapters) return to
        // the map after their entry point, documented structure.
        val chapter = position.chapter
        val nextIndex = when {
            chapter.id.startsWith("E") && position.mapIndex == 8 -> 3
            chapter.id in setOf("DOOM2", "PLUTONIA", "TNT") && position.mapIndex == 31 -> 15
            else -> position.mapIndex + 1
        }
        if (position.mapIndex == position.normalFinaleIndex) {
            // fall through to chapter boundary below
        } else if (nextIndex < chapter.mapCount) {
            return AdvanceResult.NextMap(position.copy(mapIndex = nextIndex), chapterBoundary = false)
        }
        if (position.chapterIndex >= Campaign.chapters.lastIndex) {
            return AdvanceResult.CampaignComplete
        }
        return AdvanceResult.NextMap(
            position.copy(chapterIndex = position.chapterIndex + 1, mapIndex = 0),
            chapterBoundary = true,
        )
    }
}


/**
 * UMAPINFO episode/map definitions merged into the campaign layer
 * (M9): episodes become chapter-select entries (max 8 per spec),
 * map chain follows next/nextsecret. The locked Glenn campaign
 * order is untouched; this serves Engine-mode WAD sets.
 */
object UmapInfoCampaign {
    data class EpisodeEntry(
        val patch: String, val name: String, val firstMap: String,
        val maps: List<String>,
    )

    fun episodes(info: dev.sovereign.nodesengine.core.UmapInfo): List<EpisodeEntry> {
        val declared = info.episodes.take(8)
        return declared.map { episode ->
            // Walk the next-chain from the episode's first map.
            val maps = mutableListOf<String>()
            var current: String? = episode.firstMap
            val seen = mutableSetOf<String>()
            while (current != null && current.uppercase() !in seen) {
                seen += current.uppercase()
                maps += current.uppercase()
                val entry = info.mapNamed(current)
                if (entry?.endGame == true) break
                current = entry?.next
            }
            EpisodeEntry(episode.patch, episode.name, episode.firstMap, maps)
        }
    }

    /** Map after [current] per UMAPINFO (secret prefers nextsecret). */
    fun nextMap(
        info: dev.sovereign.nodesengine.core.UmapInfo,
        current: String, secret: Boolean,
    ): String? = info.nextMap(current, secret)
}
