package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.core.AmmoType
import dev.sovereign.nodesengine.core.CampaignMode
import dev.sovereign.nodesengine.core.CampaignSettings
import dev.sovereign.nodesengine.core.CompatLevel
import dev.sovereign.nodesengine.core.DirectorDecision
import dev.sovereign.nodesengine.core.DirectorTrigger
import dev.sovereign.nodesengine.core.EngineProfile
import dev.sovereign.nodesengine.core.KeyColor
import dev.sovereign.nodesengine.core.SpawnAnchor
import dev.sovereign.nodesengine.core.ThingId
import dev.sovereign.nodesengine.sim.Simulator
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.CodingErrorAction
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.CRC32

/**
 * M4-5 save/load. Own versioned format "SNSV" v15 (v15 simulator
 * compatibility level + beta-Lost-Soul flag (Q5) and pending
 * Boom switch-texture reverts (lane06, folded in at integration); v14 DirectorZones
 * recorded-input state; v13 trigger-edge/
 * spawn/projectile/mover/scroller fields; v1-v14 saves still decode,
 * with unrecorded compatibility fields) (original to this
 * engine): header (profile, mode, campaign position, map, skill, seed),
 * full playsim snapshot, director decisions, extension blobs keyed by
 * registry namespace, CRC32 trailer. Corruption is a typed error,
 * never a crash or a silently half-loaded game. Writes are atomic
 * (tmp + rename). Director-inert saves (VANILLA_STRICT, or a
 * director-disabled mode such as Classic) carry no extension blobs
 * in strict, and no director decisions, fired triggers, or
 * DirectorZones state in any inert configuration — encode strips
 * them, decode rejects crafted bytes that carry them, and apply
 * rejects them before mutating the target (Q5 save isolation).
 */

sealed interface SaveError {
    data object TooSmall : SaveError
    data object BadMagic : SaveError
    data class UnsupportedVersion(val version: Int) : SaveError
    data object CrcMismatch : SaveError
    data class Truncated(val field: String) : SaveError
    data class BadValue(val field: String, val value: String) : SaveError
    data class MapMismatch(val saved: String, val expected: String) : SaveError
    data object ShapeMismatch : SaveError
    data class Io(val message: String) : SaveError
}

sealed interface SaveResult {
    data class Ok(val save: SaveGame) : SaveResult
    data class Err(val error: SaveError) : SaveResult
}

data class SaveGame(
    val profile: EngineProfile,
    val config: FrontDoorConfig,
    val position: CampaignPosition,
    val mapName: String,
    val skill: Int,
    val seed: Int,
    val snapshot: Simulator.Snapshot,
    /** Extension blobs per registry namespace (Sovereign content etc.). */
    val extensionBlobs: Map<String, ByteArray> = emptyMap(),
    /** Simulator compatibility level at capture (SNSV v15).
     *  Null = unrecorded (pre-v15 save): apply cannot check it and
     *  must not invent one, so legacy saves keep loading. */
    val compatLevel: CompatLevel? = null,
    /** Simulator beta-Lost-Soul flag at capture (SNSV v15);
     *  null = unrecorded, as [compatLevel]. */
    val betaLostSoul: Boolean? = null,
) {
    override fun equals(other: Any?): Boolean =
        other is SaveGame && profile == other.profile && config == other.config &&
            mapName == other.mapName &&
            skill == other.skill && seed == other.seed && position == other.position &&
            snapshot == other.snapshot &&
            compatLevel == other.compatLevel && betaLostSoul == other.betaLostSoul &&
            extensionBlobs.keys == other.extensionBlobs.keys &&
            extensionBlobs.all { (k, v) -> v.contentEquals(other.extensionBlobs[k]) }

    override fun hashCode(): Int = mapName.hashCode() * 31 + seed
}

object SaveCodec {
    const val VERSION = 15
    /** Extension-blob namespace carrying the seam transit state. */
    const val SEAM_BLOB_KEY = "seam"
    private val MAGIC = byteArrayOf('S'.code.toByte(), 'N'.code.toByte(), 'S'.code.toByte(), 'V'.code.toByte())
    private const val MAX_COUNT = 1_000_000
    private const val MAX_BLOB = 16 * 1024 * 1024

    fun encode(save: SaveGame): ByteArray {
        val out = ByteArrayOutputStream()
        val w = Writer(out)
        out.write(MAGIC)
        w.u8(VERSION)
        w.str(save.profile.name)
        w.str(save.config.door.name); w.str(save.config.flavor.name)
        w.str(save.config.settings.mode.name)
        w.bool(save.config.settings.hellEscalates)
        w.bool(save.config.settings.newGamePlusWeaponsCarryBack)
        w.i32(save.config.skill)
        w.i32(save.position.chapterIndex); w.i32(save.position.mapIndex)
        w.str(save.position.branch?.masterLevel ?: "")
        w.strSet(save.position.discoveredBranches)
        w.strSet(save.position.completedBranches)
        w.bool(save.position.newGamePlus)
        w.strSet(save.position.trophies) // v5 (M10)
        w.str(save.mapName); w.i32(save.skill); w.i32(save.seed)
        // Q5: director-inert saves write no Director state, even
        // if the in-memory snapshot was handed some.
        encodeSnapshot(w, save.snapshot,
            stripDirector = directorInert(save.profile, save.config.settings.mode))
        // v15 compatibility fields; "" / -1 = unrecorded (legacy).
        w.str(save.compatLevel?.name ?: "")
        w.i32(when (save.betaLostSoul) { null -> -1; false -> 0; true -> 1 })
        val blobs = if (save.profile == EngineProfile.VANILLA_STRICT) emptyMap() else save.extensionBlobs
        w.i32(blobs.size)
        for ((key, blob) in blobs.toSortedMap()) {
            w.str(key); w.i32(blob.size); out.write(blob)
        }
        val body = out.toByteArray()
        val crc = CRC32().apply { update(body) }.value
        val full = ByteArrayOutputStream()
        full.write(body)
        val cw = Writer(full)
        cw.i32(crc.toInt())
        return full.toByteArray()
    }

    fun decode(bytes: ByteArray): SaveResult {
        if (bytes.size < MAGIC.size + 1 + 4) return SaveResult.Err(SaveError.TooSmall)
        if (!bytes.copyOfRange(0, 4).contentEquals(MAGIC)) return SaveResult.Err(SaveError.BadMagic)
        val body = bytes.copyOfRange(0, bytes.size - 4)
        val storedCrc = leInt(bytes, bytes.size - 4)
        val actualCrc = CRC32().apply { update(body) }.value.toInt()
        if (storedCrc != actualCrc) return SaveResult.Err(SaveError.CrcMismatch)
        val r = Reader(body, 4)
        return try {
            val version = r.u8("version")
            if (version !in 1..VERSION) return SaveResult.Err(SaveError.UnsupportedVersion(version))
            val profile = enum<EngineProfile>(r.str("profile"), "profile")
            val door = enum<FrontDoor>(r.str("door"), "door")
            // Legacy saves/fixtures written before the public flavor
            // was removed name PUBLIC; migrate to the sole PERSONAL
            // flavor. Any other unknown flavor still fails closed.
            val flavor = when (val raw = r.str("flavor")) {
                "PUBLIC" -> BuildFlavor.PERSONAL
                else -> enum<BuildFlavor>(raw, "flavor")
            }
            val mode = enum<CampaignMode>(r.str("mode"), "mode")
            val settings = CampaignSettings(mode, r.bool("hellEscalates"), r.bool("ngPlus"))
            val configSkill = r.i32("configSkill")
            val chapterIndex = r.i32("chapterIndex"); val mapIndex = r.i32("mapIndex")
            if (chapterIndex !in dev.sovereign.nodesengine.core.Campaign.chapters.indices) {
                return SaveResult.Err(SaveError.BadValue("chapterIndex", chapterIndex.toString()))
            }
            val chapter = dev.sovereign.nodesengine.core.Campaign.chapters[chapterIndex]
            if (mapIndex !in 0 until chapter.mapCount) {
                return SaveResult.Err(SaveError.BadValue("mapIndex", mapIndex.toString()))
            }
            if (configSkill !in 1..5) {
                return SaveResult.Err(SaveError.BadValue("configSkill", configSkill.toString()))
            }
            val branchName = r.str("branch")
            val branch = dev.sovereign.nodesengine.core.Campaign.secretBranches
                .firstOrNull { it.masterLevel == branchName }
            if (branchName.isNotEmpty() && branch == null) {
                return SaveResult.Err(SaveError.BadValue("branch", branchName))
            }
            val discovered = r.strSet("discovered")
            val completed = r.strSet("completed")
            val ngPlus = r.bool("newGamePlus")
            val trophies = if (version >= 5) r.strSet("trophies") else emptySet()
            val position = CampaignPosition(
                chapterIndex, mapIndex, branch, discovered, completed,
                ngPlus, trophies,
            )
            val mapName = r.str("mapName"); val skill = r.i32("skill"); val seed = r.i32("seed")
            if (skill !in 1..5) {
                return SaveResult.Err(SaveError.BadValue("skill", skill.toString()))
            }
            val snapshot = decodeSnapshot(r, version)
            // Q5 fail-closed: bytes carrying Director state in a
            // director-inert save are non-canonical (encode strips
            // it), whether crafted or written by a leaking writer.
            if (directorInert(profile, mode) && hasDirectorState(snapshot)) {
                return SaveResult.Err(SaveError.BadValue(
                    "directorState", "director state in director-inert save"))
            }
            var compatLevel: CompatLevel? = null
            var betaLostSoul: Boolean? = null
            if (version >= 15) {
                val compatName = r.str("compatLevel")
                compatLevel = if (compatName.isEmpty()) null
                    else enum<CompatLevel>(compatName, "compatLevel")
                betaLostSoul = when (val v = r.i32("betaLostSoul")) {
                    -1 -> null; 0 -> false; 1 -> true
                    else -> throw DecodeFail(
                        SaveError.BadValue("betaLostSoul", v.toString()))
                }
            }
            // Non-canonical: pending switch reverts exist only in
            // a boom-active save (extended + compat >= BOOM, both
            // recorded in v15); anything else is crafted/leaking.
            if (snapshot.switchReverts.isNotEmpty() &&
                !dev.sovereign.nodesengine.core.boomFeaturesActive(
                    profile, compatLevel ?: CompatLevel.VANILLA)
            ) {
                return SaveResult.Err(SaveError.BadValue(
                    "switchReverts", "switch reverts in boom-inert save"))
            }
            val blobCount = r.count("extensionBlobs")
            val blobs = LinkedHashMap<String, ByteArray>()
            var prevBlobKey: String? = null
            repeat(blobCount) {
                val key = r.str("blobKey")
                // Canonical form only: encoder sorts blob keys, so
                // an unsorted/duplicate blob section would not
                // re-encode byte-identically.
                if (prevBlobKey != null && key <= prevBlobKey!!) {
                    throw DecodeFail(SaveError.BadValue("blobKey", key))
                }
                prevBlobKey = key
                val size = r.i32("blobSize")
                if (size < 0 || size > MAX_BLOB) throw DecodeFail(SaveError.BadValue("blobSize", size.toString()))
                blobs[key] = r.bytes(size, "blob:$key")
            }
            if (!r.exhausted()) {
                return SaveResult.Err(SaveError.BadValue("trailing", r.remaining().toString()))
            }
            // A corrupt/inconsistent seam blob must fail the whole
            // decode, never load the sim and drop the boundary.
            seamError(profile, configMode = mode, mapName = mapName, blobs = blobs)
                ?.let { return SaveResult.Err(it) }
            SaveResult.Ok(
                SaveGame(
                    profile,
                    // Legacy saves recorded shell skill, which could
                    // drift from sim skill; capture() now normalizes
                    // to sim truth, so decode does the same instead
                    // of committing a shell/sim skill split on load.
                    FrontDoorConfig(door, flavor, profile, settings, skill),
                    position, mapName, skill, seed, snapshot, blobs,
                    compatLevel, betaLostSoul,
                ),
            )
        } catch (e: DecodeFail) {
            SaveResult.Err(e.error)
        }
    }

    /**
     * Capture from a live simulator + shell state, plus the seam
     * transit when saving inside the chamber. Config is normalized
     * to the simulator's construction truth (profile/skill/settings):
     * the shell may have been reconfigured since map start, and a
     * save recording shell skill against sim skill would reject
     * itself on load. VANILLA_STRICT never carries a seam blob
     * (host gate: strict never constructs a seam; encode also
     * strips all blobs). A terminal seam (entered/failed/idle)
     * captures no blob — there is no boundary left to resume.
     */
    fun capture(
        sim: Simulator,
        shell: GameStateMachine,
        extensionBlobs: Map<String, ByteArray> = emptyMap(),
        seam: VirtualSeamTransit? = null,
    ): SaveGame {
        val blobs = LinkedHashMap(extensionBlobs)
        if (sim.profile != EngineProfile.VANILLA_STRICT) {
            val encoded = seam?.snapshotState()
                ?.let { SeamCheckpointCodec.encodeState(it) }
            if (encoded != null) {
                blobs[SEAM_BLOB_KEY] = encoded
            } else if (seam != null) {
                // Terminal seam: no boundary left to resume; a
                // caller-supplied seam blob must not resurrect one.
                blobs.remove(SEAM_BLOB_KEY)
            } else if (blobs.containsKey(SEAM_BLOB_KEY) &&
                seamError(sim.profile, sim.settings.mode,
                    sim.map.name, blobs) != null
            ) {
                // A caller-supplied seam blob that decode would
                // reject must not make the just-captured save
                // unloadable; drop it like a terminal seam.
                blobs.remove(SEAM_BLOB_KEY)
            }
        } else {
            // Strict saves carry no extension blobs (encode strips
            // them); strip at capture too so the in-memory save
            // matches the bytes that will be written.
            blobs.clear()
        }
        return SaveGame(
            profile = sim.profile,
            config = shell.config.copy(
                profile = sim.profile, skill = sim.skill,
                settings = sim.settings),
            position = shell.position,
            mapName = sim.map.name,
            skill = sim.skill,
            seed = sim.seed,
            snapshot = sim.snapshot(),
            extensionBlobs = blobs,
            compatLevel = sim.compatLevel,
            betaLostSoul = sim.betaLostSoul,
        )
    }

    /** Seam state recorded in [save], or null when the save was not
     *  taken inside a seam. Corrupt blobs also yield null here;
     *  use [seamError] / decode to distinguish corruption. */
    fun seamState(save: SaveGame): SeamTransitState? =
        save.extensionBlobs[SEAM_BLOB_KEY]
            ?.let { SeamCheckpointCodec.decodeState(it) }

    /** Typed seam-blob validation against the save header. The seam
     *  checkpoint's fromMap is the saved sim's map (the next map has
     *  not loaded yet) and its mode is the save's effective mode. */
    fun seamError(save: SaveGame): SaveError? = seamError(
        save.profile, save.config.effectiveMode, save.mapName, save.extensionBlobs)

    private fun seamError(
        profile: EngineProfile,
        configMode: CampaignMode,
        mapName: String,
        blobs: Map<String, ByteArray>,
    ): SaveError? {
        val blob = blobs[SEAM_BLOB_KEY] ?: return null
        if (profile == EngineProfile.VANILLA_STRICT) {
            return SaveError.BadValue(SEAM_BLOB_KEY, "seam blob in VANILLA_STRICT save")
        }
        val state = SeamCheckpointCodec.decodeState(blob)
            ?: return SaveError.BadValue(SEAM_BLOB_KEY, "corrupt seam checkpoint")
        val cp = state.checkpoint
        val effective = if (profile == EngineProfile.VANILLA_STRICT)
            CampaignMode.CLASSIC else configMode
        if (!cp.fromMap.equals(mapName, ignoreCase = true)) {
            return SaveError.BadValue(SEAM_BLOB_KEY,
                "fromMap ${cp.fromMap} != saved map $mapName")
        }
        if (cp.mode != effective) {
            return SaveError.BadValue(SEAM_BLOB_KEY,
                "mode ${cp.mode} != save mode $effective")
        }
        return null
    }

    /** Director runs only in SOVEREIGN_EXTENDED with a
     *  director-enabled mode (Simulator.directorActive); every
     *  other configuration is director-inert. */
    fun directorInert(profile: EngineProfile, mode: CampaignMode): Boolean =
        profile != EngineProfile.SOVEREIGN_EXTENDED || !mode.directorEnabled

    fun hasDirectorState(snapshot: Simulator.Snapshot): Boolean =
        snapshot.directorDecisions.isNotEmpty() ||
            snapshot.directorTriggersFired.isNotEmpty() ||
            snapshot.zoneDirectorState.isNotEmpty()

    /** Save-internal consistency, checked before any host state
     *  or simulator is touched: header vs config must agree, and
     *  a director-inert save must carry no Director state. */
    fun headerError(save: SaveGame): SaveError? {
        if (save.config.profile != save.profile) {
            return SaveError.BadValue("profile",
                "config ${save.config.profile} != header ${save.profile}")
        }
        if (save.config.skill != save.skill) {
            return SaveError.BadValue("skill",
                "config ${save.config.skill} != header ${save.skill}")
        }
        if (directorInert(save.profile, save.config.settings.mode) &&
            hasDirectorState(save.snapshot)
        ) {
            return SaveError.BadValue("directorState",
                "director state in director-inert save")
        }
        return seamError(save)
    }

    /** Apply to a fresh simulator of the same map. Typed errors only.
     *  Every check runs before restore, so a rejected apply leaves
     *  the target simulator untouched (atomic). */
    fun apply(save: SaveGame, sim: Simulator): SaveError? {
        if (!save.mapName.equals(sim.map.name, ignoreCase = true)) {
            return SaveError.MapMismatch(save.mapName, sim.map.name)
        }
        headerError(save)?.let { return it }
        // Exactness needs the same construction parameters: profile
        // gates feature sections, skill>=5 changes reaction/fast/
        // respawn, seed feeds director/genealogy planning, settings
        // gate the director/carryover/hell escalation, and the
        // compatibility level gates Boom/MBF21/ID24 sections.
        // Unrecorded (pre-v15) compatibility fields cannot be
        // checked and are not invented.
        if (save.profile != sim.profile) {
            return SaveError.BadValue("profile", "${save.profile} != ${sim.profile}")
        }
        if (save.skill != sim.skill) {
            return SaveError.BadValue("skill", "${save.skill} != ${sim.skill}")
        }
        if (save.seed != sim.seed) {
            return SaveError.BadValue("seed", "${save.seed} != ${sim.seed}")
        }
        if (save.config.settings != sim.settings) {
            return SaveError.BadValue("settings",
                "${save.config.settings} != ${sim.settings}")
        }
        if (save.compatLevel != null && save.compatLevel != sim.compatLevel) {
            return SaveError.BadValue("compatLevel",
                "${save.compatLevel} != ${sim.compatLevel}")
        }
        if (save.betaLostSoul != null && save.betaLostSoul != sim.betaLostSoul) {
            return SaveError.BadValue("betaLostSoul",
                "${save.betaLostSoul} != ${sim.betaLostSoul}")
        }
        if (!sim.directorActive && hasDirectorState(save.snapshot)) {
            return SaveError.BadValue("directorState",
                "director state into director-inert simulator")
        }
        if (!sim.restore(save.snapshot)) return SaveError.ShapeMismatch
        return null
    }

    private fun encodeSnapshot(
        w: Writer, s: Simulator.Snapshot, stripDirector: Boolean = false,
    ) {
        w.i32(s.tic); w.i32(s.rngState)
        w.i32(s.xRaw); w.i32(s.yRaw); w.i32(s.zRaw)
        w.i32(s.momXRaw); w.i32(s.momYRaw); w.i32(s.momZRaw); w.i32(s.angle)
        w.i32(s.health); w.i32(s.armor); w.i32(s.armorType); w.bool(s.backpack)
        for (type in AmmoType.entries) w.i32(s.ammo[type] ?: 0)
        w.strSet(s.ownedWeapons); w.str(s.currentWeapon)
        w.i32(s.weaponCooldown); w.i32(s.weaponRaiseTics)
        w.strSet(s.keysHeld.map { it.name }.toSet())
        w.i32(s.powerupTics.size)
        for ((k, v) in s.powerupTics.toSortedMap()) { w.str(k); w.i32(v) }
        w.i32(s.killCount); w.i32(s.itemCount); w.i32(s.secretCount)
        w.bool(s.playerDead); w.bool(s.levelComplete); w.bool(s.secretExit)
        w.intList(s.sectorFloorRaw); w.intList(s.sectorCeilRaw); w.intList(s.sectorLight)
        w.strList(s.sectorFloorFlat); w.strList(s.sectorCeilFlat)
        w.intList(s.sideXOffset); w.intList(s.sideYOffset)
        w.strList(s.sideUpper); w.strList(s.sideLower); w.strList(s.sideMiddle)
        w.intList(s.lineSpecials)
        w.i32(s.things.size)
        for (t in s.things) {
            w.i32(t.id); w.i32(t.type); w.i32(t.flags); w.i32(t.radius); w.bool(t.solid)
            w.i32(t.xRaw); w.i32(t.yRaw); w.i32(t.zRaw); w.i32(t.angleDegrees)
            w.i32(t.momXRaw); w.i32(t.momYRaw); w.i32(t.momZRaw); w.i32(t.health)
            w.i32(t.phase); w.i32(t.targetId); w.i32(t.lastKnownXRaw); w.i32(t.lastKnownYRaw)
            w.i32(t.reactionTics); w.i32(t.attackCooldown); w.i32(t.painTics); w.i32(t.stateTics)
            w.str(t.eliteGraft ?: ""); w.bool(t.splitDone)
            w.i32(t.projDamageMax); w.i32(t.projSplashRadius); w.i32(t.projSplashDamage)
            w.i32(t.projOwnerId); w.bool(t.projHoming); w.i32(t.projBfgTracers); w.i32(t.projLifeTics)
        }
        w.i32(s.movers.size)
        for (m in s.movers) {
            w.i32(m.sector); w.bool(m.ceiling); w.i32(m.targetRaw); w.i32(m.speedRaw)
            w.i32(m.waitTics); w.bool(m.returnRaw != null); w.i32(m.returnRaw ?: 0)
            w.bool(m.repeat); w.i32(m.waiting); w.bool(m.isDoor)
        }
        val decisions = if (stripDirector) emptyList() else s.directorDecisions
        w.i32(decisions.size)
        for (d in decisions) {
            w.str(d.trigger.name); w.i32(d.thing.editorNumber)
            w.str(d.anchor.mapName); w.i32(d.anchor.x); w.i32(d.anchor.y); w.i32(d.anchor.sectorTag)
            w.str(d.eliteGraft ?: "")
        }
        w.strSet(if (stripDirector) emptySet() else s.directorTriggersFired)
        w.intList(s.secretsFound.sorted()); w.intList(s.exploredSectors.sorted())
        w.i32(s.nextThingId)
        w.i32(s.deadTics); w.bool(s.prevUse); w.i32(s.noiseSector); w.i32(s.noiseTic)
        w.i32(s.muzzleFlashTics); w.bool(s.onGround)
        // v2 Boom fields (M7).
        w.intList(s.sectorSpecial); w.intList(s.boomScroll); w.intList(s.voodoo)
        w.i32(s.stairsDirection.size)
        for ((k, v) in s.stairsDirection.toSortedMap()) { w.i32(k); w.i32(v) }
        // v3 MBF21 fields (M8).
        w.strList(s.keyKinds); w.intList(s.mbf21Things)
        w.i32(s.weaponFrame); w.i32(s.weaponFrameTics)
        // v4 ID24 fields (M9).
        w.intList(s.id24Sectors)
        w.strList(s.sectorColormaps.map { it ?: "" })
        w.intList(s.id24Things)
        w.str(s.currentMusicLump ?: ""); w.bool(s.currentMusicLoop)
        w.bool(s.resetInventoryOnExit)
        w.intList(s.bossActionsFired); w.intList(s.wallScrollerOffsets)
        // v5 Sovereign fields (M10).
        w.intList(s.sovereignThings)
        // v6 D5 cadence fields.
        w.intList(s.d5Things)
        w.intList(s.d5r3Things)
        // v8 D5 round 4 fields (alerted/volley).
        w.intList(s.d5r4Things)
        // v9 D5 round 8 fields (moveCount).
        w.intList(s.d5r8Things)
        // v10 D5 round 10 fields (flying ceiling).
        w.intList(s.d5r10Things)
        // v11 D5 round 11 fields (lost-soul charging).
        w.intList(s.d5r11Things)
        // v12 D5 round 13 fields (sound-target sectors).
        w.intList(s.d5r13SoundSectors)
        // v13 save/seam hardening fields.
        w.bool(s.prevFire); w.bool(s.heldFire); w.i32(s.prevWeaponSlot)
        w.intList(s.thingSpawnRaw); w.intList(s.thingProjExtra)
        w.i32(s.projHitIds.size)
        for (ids in s.projHitIds) w.intList(ids.sorted())
        w.intList(s.moverExtra); w.intList(s.wallScrollerExtra)
        // v14 DirectorZones recorded state (empty when inert).
        w.str(if (stripDirector) "" else s.zoneDirectorState)
        // v15 pending Boom switch reverts (flat triples; empty
        // when boom-inert — snapshot strips, decode rejects
        // non-canonical bytes carrying them, restore rejects
        // them into a boom-inert simulator).
        w.intList(s.switchReverts)
    }

    private fun decodeSnapshot(r: Reader, version: Int): Simulator.Snapshot {
        val tic = r.i32("tic"); val rngState = r.i32("rngState")
        val xRaw = r.i32("x"); val yRaw = r.i32("y"); val zRaw = r.i32("z")
        val momX = r.i32("momX"); val momY = r.i32("momY"); val momZ = r.i32("momZ")
        val angle = r.i32("angle")
        val health = r.i32("health"); val armor = r.i32("armor"); val armorType = r.i32("armorType")
        val backpack = r.bool("backpack")
        val ammoAll = AmmoType.entries.associateWith { r.i32("ammo") }
        // NONE is not a real ammo pool; a nonzero value would be
        // silently dropped here and re-encode as 0.
        if ((ammoAll[AmmoType.NONE] ?: 0) != 0) {
            throw DecodeFail(SaveError.BadValue(
                "ammoNONE", ammoAll[AmmoType.NONE].toString()))
        }
        val ammo = ammoAll.filterKeys { it != AmmoType.NONE }
        val weapons = r.strSet("weapons"); val currentWeapon = r.str("currentWeapon")
        val weaponCooldown = r.i32("weaponCooldown"); val weaponRaise = r.i32("weaponRaise")
        val keys = r.strSet("keys").map { enum<KeyColor>(it, "keys") }.toSet()
        val powerups = LinkedHashMap<String, Int>()
        var prevPowerup: String? = null
        repeat(r.count("powerups")) {
            val key = r.str("powerup")
            if (prevPowerup != null && key <= prevPowerup!!) {
                throw DecodeFail(SaveError.BadValue("powerup", key))
            }
            prevPowerup = key
            powerups[key] = r.i32("powerupTics")
        }
        val kills = r.i32("kills"); val items = r.i32("items"); val secrets = r.i32("secrets")
        val dead = r.bool("dead"); val complete = r.bool("complete"); val secretExit = r.bool("secretExit")
        val floorRaw = r.intList("sectorFloor"); val ceilRaw = r.intList("sectorCeil")
        val light = r.intList("sectorLight")
        val floorFlat = r.strList("floorFlat"); val ceilFlat = r.strList("ceilFlat")
        val sideX = r.intList("sideX"); val sideY = r.intList("sideY")
        val upper = r.strList("upper"); val lower = r.strList("lower"); val middle = r.strList("middle")
        val lineSpecials = r.intList("lineSpecials")
        val things = List(r.count("things")) {
            Simulator.ThingSnap(
                r.i32("id"), r.i32("type"), r.i32("flags"), r.i32("radius"), r.bool("solid"),
                r.i32("x"), r.i32("y"), r.i32("z"), r.i32("angleDeg"),
                r.i32("momX"), r.i32("momY"), r.i32("momZ"), r.i32("health"),
                r.i32("phase"), r.i32("target"), r.i32("lkX"), r.i32("lkY"),
                r.i32("reaction"), r.i32("cooldown"), r.i32("pain"), r.i32("stateTics"),
                r.str("elite").ifEmpty { null }, r.bool("split"),
                r.i32("projDmg"), r.i32("projSplashR"), r.i32("projSplashD"),
                r.i32("projOwner"), r.bool("homing"), r.i32("tracers"), r.i32("projLife"),
            )
        }
        val movers = List(r.count("movers")) {
            val sector = r.i32("mSector"); val ceiling = r.bool("mCeiling")
            val target = r.i32("mTarget"); val speed = r.i32("mSpeed"); val wait = r.i32("mWait")
            val hasReturn = r.bool("mHasReturn"); val ret = r.i32("mReturn")
            Simulator.MoverSnap(sector, ceiling, target, speed, wait,
                if (hasReturn) ret else null, r.bool("mRepeat"), r.i32("mWaiting"), r.bool("mDoor"))
        }
        val decisions = List(r.count("decisions")) {
            DirectorDecision(
                enum<DirectorTrigger>(r.str("trigger"), "trigger"),
                ThingId(r.i32("thing")),
                SpawnAnchor(r.str("anchorMap"), r.i32("anchorX"), r.i32("anchorY"), r.i32("anchorTag")),
                r.str("elite").ifEmpty { null },
            )
        }
        val triggersFired = r.strSet("triggersFired")
        val secretsFound = r.sortedIntList("secretsFound").toSet()
        val explored = r.sortedIntList("explored").toSet()
        val nextThingId = r.i32("nextThingId")
        val deadTics = r.i32("deadTics"); val prevUse = r.bool("prevUse")
        val noiseSector = r.i32("noiseSector"); val noiseTic = r.i32("noiseTic")
        val muzzleFlash = r.i32("muzzleFlash"); val onGround = r.bool("onGround")
        var sectorSpecial = emptyList<Int>()
        var boomScroll = emptyList<Int>()
        var voodoo = emptyList<Int>()
        var stairsDirection = emptyMap<Int, Int>()
        if (version >= 2) {
            sectorSpecial = r.intList("sectorSpecial")
            boomScroll = r.intList("boomScroll")
            voodoo = r.intList("voodoo")
            val stairs = LinkedHashMap<Int, Int>()
            var prevStairsLine: Int? = null
            repeat(r.count("stairsDirection")) {
                val line = r.i32("stairsLine")
                if (prevStairsLine != null && line <= prevStairsLine!!) {
                    throw DecodeFail(SaveError.BadValue(
                        "stairsLine", line.toString()))
                }
                prevStairsLine = line
                stairs[line] = r.i32("stairsDir")
            }
            stairsDirection = stairs
        }
        var keyKinds = emptyList<String>()
        var mbf21Things = emptyList<Int>()
        var weaponFrame = -1
        var weaponFrameTics = 0
        if (version >= 3) {
            keyKinds = r.strList("keyKinds")
            mbf21Things = r.intList("mbf21Things")
            weaponFrame = r.i32("weaponFrame")
            weaponFrameTics = r.i32("weaponFrameTics")
        }
        var id24Sectors = emptyList<Int>()
        var sectorColormaps = emptyList<String?>()
        var id24Things = emptyList<Int>()
        var currentMusicLump: String? = null
        var currentMusicLoop = true
        var resetInventoryOnExit = false
        var bossActionsFired = emptyList<Int>()
        var wallScrollerOffsets = emptyList<Int>()
        var sovereignThings = emptyList<Int>()
        if (version >= 4) {
            id24Sectors = r.intList("id24Sectors")
            sectorColormaps = r.strList("sectorColormaps")
                .map { it.ifEmpty { null } }
            id24Things = r.intList("id24Things")
            currentMusicLump = r.str("currentMusic").ifEmpty { null }
            currentMusicLoop = r.bool("currentMusicLoop")
            resetInventoryOnExit = r.bool("resetInventoryOnExit")
            bossActionsFired = r.sortedIntList("bossActionsFired")
            wallScrollerOffsets = r.intList("wallScrollerOffsets")
        }
        if (version >= 5) {
            sovereignThings = r.intList("sovereignThings")
        }
        var d5Things = emptyList<Int>()
        var d5r3Things = emptyList<Int>()
        if (version >= 6) {
            d5Things = r.intList("d5Things")
        }
        if (version >= 7) {
            d5r3Things = r.intList("d5r3Things")
        }
        var d5r4Things = emptyList<Int>()
        if (version >= 8) {
            d5r4Things = r.intList("d5r4Things")
        }
        var d5r8Things = emptyList<Int>()
        if (version >= 9) {
            d5r8Things = r.intList("d5r8Things")
        }
        var d5r10Things = emptyList<Int>()
        if (version >= 10) {
            d5r10Things = r.intList("d5r10Things")
        }
        var d5r11Things = emptyList<Int>()
        if (version >= 11) {
            d5r11Things = r.intList("d5r11Things")
        }
        var d5r13SoundSectors = emptyList<Int>()
        if (version >= 12) {
            d5r13SoundSectors = r.sortedIntList("d5r13SoundSectors")
        }
        var prevFire = false; var heldFire = false; var prevWeaponSlot = 0
        var thingSpawnRaw = emptyList<Int>()
        var thingProjExtra = emptyList<Int>()
        var projHitIds = emptyList<List<Int>>()
        var moverExtra = emptyList<Int>()
        var wallScrollerExtra = emptyList<Int>()
        if (version >= 13) {
            prevFire = r.bool("prevFire"); heldFire = r.bool("heldFire")
            prevWeaponSlot = r.i32("prevWeaponSlot")
            thingSpawnRaw = r.intList("thingSpawnRaw")
            thingProjExtra = r.intList("thingProjExtra")
            projHitIds = List(r.count("projHitIds")) { r.sortedIntList("projHitIds") }
            moverExtra = r.intList("moverExtra")
            wallScrollerExtra = r.intList("wallScrollerExtra")
        }
        var zoneDirectorState = ""
        if (version >= 14) {
            zoneDirectorState = r.str("zoneDirectorState")
        }
        var switchReverts = emptyList<Int>()
        if (version >= 15) {
            switchReverts = r.intList("switchReverts")
            if (switchReverts.size % 3 != 0) {
                throw DecodeFail(SaveError.BadValue(
                    "switchReverts", switchReverts.size.toString()))
            }
        }
        return Simulator.Snapshot(
            tic, rngState, xRaw, yRaw, zRaw, momX, momY, momZ, angle,
            health, armor, armorType, backpack, ammo, weapons, currentWeapon,
            weaponCooldown, weaponRaise, keys, powerups, kills, items, secrets,
            dead, complete, secretExit, floorRaw, ceilRaw, light, floorFlat, ceilFlat,
            sideX, sideY, upper, lower, middle, lineSpecials, things, movers,
            decisions, triggersFired, secretsFound, explored, nextThingId,
            deadTics, prevUse, noiseSector, noiseTic, muzzleFlash, onGround,
            sectorSpecial, boomScroll, voodoo, stairsDirection,
            keyKinds, mbf21Things, weaponFrame, weaponFrameTics,
            id24Sectors, sectorColormaps, id24Things,
            currentMusicLump, currentMusicLoop, resetInventoryOnExit,
            bossActionsFired, wallScrollerOffsets, sovereignThings, d5Things,
            d5r3Things, d5r4Things, d5r8Things, d5r10Things, d5r11Things,
            d5r13SoundSectors, prevFire, heldFire, prevWeaponSlot,
            thingSpawnRaw, thingProjExtra, projHitIds, moverExtra,
            wallScrollerExtra, zoneDirectorState, switchReverts,
        )
    }

    private inline fun <reified T : Enum<T>> enum(name: String, field: String): T =
        enumValues<T>().firstOrNull { it.name == name }
            ?: throw DecodeFail(SaveError.BadValue(field, name))

    private fun leInt(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8) or
            ((b[o + 2].toInt() and 0xFF) shl 16) or ((b[o + 3].toInt() and 0xFF) shl 24)

    private class DecodeFail(val error: SaveError) : Exception()

    private class Writer(private val out: ByteArrayOutputStream) {
        fun u8(v: Int) = out.write(v and 0xFF)
        fun bool(v: Boolean) = u8(if (v) 1 else 0)
        fun i32(v: Int) {
            out.write(v and 0xFF); out.write((v shr 8) and 0xFF)
            out.write((v shr 16) and 0xFF); out.write((v shr 24) and 0xFF)
        }
        fun str(v: String) {
            val bytes = v.toByteArray(Charsets.UTF_8)
            i32(bytes.size); out.write(bytes)
        }
        fun strSet(v: Set<String>) { i32(v.size); v.sorted().forEach { str(it) } }
        fun strList(v: List<String>) { i32(v.size); v.forEach { str(it) } }
        fun intList(v: List<Int>) { i32(v.size); v.forEach { i32(it) } }
    }

    private class Reader(private val bytes: ByteArray, private var pos: Int) {
        fun exhausted(): Boolean = pos == bytes.size
        fun remaining(): Int = bytes.size - pos
        fun bytes(count: Int, field: String): ByteArray {
            if (count < 0 || pos + count > bytes.size) throw DecodeFail(SaveError.Truncated(field))
            val out = bytes.copyOfRange(pos, pos + count); pos += count; return out
        }
        fun u8(field: String): Int = bytes(1, field)[0].toInt() and 0xFF
        fun bool(field: String): Boolean = when (val v = u8(field)) {
            0 -> false
            1 -> true
            // Canonical form only (seam codec already rejects
            // non-canonical booleans): any other byte would
            // re-encode differently from the bytes that were read.
            else -> throw DecodeFail(SaveError.BadValue(field, v.toString()))
        }
        fun i32(field: String): Int {
            val b = bytes(4, field)
            return (b[0].toInt() and 0xFF) or ((b[1].toInt() and 0xFF) shl 8) or
                ((b[2].toInt() and 0xFF) shl 16) or ((b[3].toInt() and 0xFF) shl 24)
        }
        fun count(field: String): Int {
            val v = i32(field)
            if (v < 0 || v > MAX_COUNT) throw DecodeFail(SaveError.BadValue(field, v.toString()))
            return v
        }
        fun str(field: String): String {
            val size = i32(field)
            if (size < 0 || size > MAX_BLOB) throw DecodeFail(SaveError.BadValue(field, size.toString()))
            // Strict UTF-8: malformed bytes must fail closed, not
            // silently become U+FFFD and re-encode differently.
            return try {
                Charsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(java.nio.ByteBuffer.wrap(bytes(size, field)))
                    .toString()
            } catch (e: java.nio.charset.CharacterCodingException) {
                throw DecodeFail(SaveError.BadValue(field, "invalid UTF-8"))
            }
        }
        fun strSet(field: String): Set<String> {
            // Canonical form only: encoder sorts sets, so an
            // unsorted or duplicate entry is corruption, not a
            // set to silently deduplicate.
            val out = LinkedHashSet<String>()
            var prev: String? = null
            repeat(count(field)) {
                val v = str(field)
                if (prev != null && v <= prev!!) {
                    throw DecodeFail(SaveError.BadValue(field, v))
                }
                prev = v
                out += v
            }
            return out
        }
        /** Strictly increasing int list (encoder sorts sets). */
        fun sortedIntList(field: String): List<Int> {
            val out = intList(field)
            for (i in 1 until out.size) {
                if (out[i] <= out[i - 1]) {
                    throw DecodeFail(SaveError.BadValue(
                        field, out[i].toString()))
                }
            }
            return out
        }
        fun strList(field: String): List<String> = List(count(field)) { str(field) }
        fun intList(field: String): List<Int> = List(count(field)) { i32(field) }
    }
}

/** Slot storage: atomic tmp+rename, quicksave = slot -1. Host supplies dir. */
class SaveSlots(private val dir: File) {
    fun fileFor(slot: Int): File {
        require(slot >= -1) { "invalid save slot $slot (only -1 is quicksave)" }
        return File(dir, if (slot < 0) "quicksave.snsv" else "save$slot.snsv")
    }

    fun write(slot: Int, save: SaveGame): SaveError? {
        var tmp: File? = null
        return try {
            dir.mkdirs()
            val target = fileFor(slot)
            // Unique tmp in the same directory: concurrent slot
            // writes cannot clobber each other, and the rename
            // stays on one filesystem so ATOMIC_MOVE can hold.
            tmp = Files.createTempFile(dir.toPath(), target.name + ".", ".tmp").toFile()
            FileOutputStream(tmp).use { out ->
                out.write(SaveCodec.encode(save))
                out.fd.sync()
            }
            try {
                Files.move(tmp.toPath(), target.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING)
            } catch (e: Exception) {
                // Filesystem without atomic move: plain replace of
                // the fully-synced tmp, never an in-place rewrite
                // of the live save.
                Files.move(tmp.toPath(), target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING)
            }
            tmp = null
            // Best-effort directory sync so the rename itself is
            // durable; unsupported on some filesystems.
            runCatching {
                java.nio.channels.FileChannel.open(
                    dir.toPath(), java.nio.file.StandardOpenOption.READ)
                    .use { it.force(true) }
            }
            null
        } catch (e: Exception) {
            tmp?.delete()
            SaveError.Io(e.message ?: e.javaClass.simpleName)
        }
    }

    fun read(slot: Int): SaveResult = try {
        val file = fileFor(slot)
        if (!file.exists()) SaveResult.Err(SaveError.Io("no save in slot $slot"))
        else SaveCodec.decode(file.readBytes())
    } catch (e: Exception) {
        SaveResult.Err(SaveError.Io(e.message ?: e.javaClass.simpleName))
    }
}

/**
 * Production save/load coordination (Round2 lane10): the single
 * path hosts use so SNSV v13 + seam checkpoint behave identically
 * on every host and stay deterministic-replay exact.
 *
 * Load is two-phase and atomic at the host layer:
 *  1. [prepare] validates the save (incl. seam blob) without
 *     touching shell or simulator;
 *  2. the host builds a *candidate* simulator from the prepared
 *     config/position/carryover and [SaveCodec.apply]s into it;
 *  3. only on success does the host [commit] shell state and swap
 *     in the candidate + restored seam.
 * A failed load therefore leaves the running game untouched —
 * never PLAYING on a fresh map with a half-applied snapshot.
 */
object ProductionSaveLoad {
    data class Prepared(
        val save: SaveGame,
        /** Restored seam to resume, null for a plain in-map save. */
        val seam: VirtualSeamTransit?,
        /** Carryover the candidate/next map starts from: the seam
         *  checkpoint's post-toll carryover inside a seam, else the
         *  snapshot's own player state. */
        val carryover: PlayerCarryover,
        /** INTERMISSION inside a seam (ride resumes), else PLAYING. */
        val phase: GamePhase,
        /** Director carry for the next map start (lane07): the seam
         *  checkpoint's recorded carry inside a seam, else the
         *  snapshot's recorded carry-in (death-restart re-consumes
         *  the same value). Zero for inert profile/mode saves. */
        val directorCarryIn: Int = 0,
    )

    sealed interface Result {
        data class Ok(val prepared: Prepared) : Result
        data class Err(val error: SaveError) : Result
    }

    fun capture(
        sim: Simulator,
        shell: GameStateMachine,
        seam: VirtualSeamTransit?,
    ): SaveGame = SaveCodec.capture(sim, shell, seam = seam)

    fun prepare(save: SaveGame): Result {
        // Header consistency + Director isolation + seam, all
        // before the host builds a candidate or commits shell.
        SaveCodec.headerError(save)?.let { return Result.Err(it) }
        val state = SaveCodec.seamState(save)
        val snap = save.snapshot
        val carryover = state?.checkpoint?.carryover ?: PlayerCarryover(
            health = snap.health, armor = snap.armor,
            armorType = snap.armorType, backpack = snap.backpack,
            ammo = snap.ammo.toMap(), weapons = snap.ownedWeapons.toSet(),
            currentWeapon = snap.currentWeapon,
        )
        val directorActive =
            save.profile == EngineProfile.SOVEREIGN_EXTENDED &&
                save.config.settings.mode.directorEnabled
        return Result.Ok(Prepared(
            save = save,
            seam = state?.let { VirtualSeamTransit.restored(it) },
            carryover = carryover,
            phase = if (state != null) GamePhase.INTERMISSION
                else GamePhase.PLAYING,
            directorCarryIn = if (!directorActive) 0 else
                state?.checkpoint?.directorCarryIn
                    ?: Simulator.recordedDirectorCarryIn(
                        snap.zoneDirectorState),
        ))
    }

    /** Commit shell state after the candidate simulator applied
     *  cleanly. The demo/front-door flag is host state SNSV does
     *  not record, so it is preserved from the live shell. */
    fun commit(shell: GameStateMachine, prepared: Prepared) {
        shell.restoreSave(
            prepared.save.position,
            prepared.save.config.copy(demo = shell.config.demo),
            carryover = prepared.carryover,
            phase = prepared.phase,
            directorCarryIn = prepared.directorCarryIn,
        )
    }
}
