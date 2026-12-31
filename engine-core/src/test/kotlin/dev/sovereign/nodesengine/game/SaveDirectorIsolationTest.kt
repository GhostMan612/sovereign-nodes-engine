package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.core.*
import dev.sovereign.nodesengine.render.SyntheticMapWad
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

/**
 * Q5 regression (docs/qa/runs/2026-12-19_wo-r3-q5-diagnostic.json):
 * a strict/classic save must not leak Director decisions, fired
 * triggers, or DirectorZones state into strict replay/hash, and a
 * direct apply carrying Director state into a director-inert
 * simulator — or with mismatched settings/compatibility — must
 * reject before mutating the target. Extended (director-active)
 * saves keep and restore that state exactly.
 */
class SaveDirectorIsolationTest {
    private fun registries(): EngineRegistries {
        val r = EngineRegistries()
        r.things.register(ThingDefinition(ThingId(3004), "Zombieman", 20, 8, 20,
            setOf(CombatRole.FODDER), directorCost = 10, monster = true, painChance = 200,
            attackKind = AttackKind.HITSCAN, missileDamage = 15, solid = true))
        r.things.register(ThingDefinition(ThingId(2001), "Shotgun", 1, 0, 20, emptySet(),
            pickupKind = PickupKind.WEAPON, pickupAmount = 8,
            pickupAmmo = AmmoType.SHELLS, pickupWeapon = "shotgun"))
        r.weapons.register(WeaponDefinition(WeaponId("fist"), "Fist", 1, damageMax = 20, meleeRange = 64))
        r.weapons.register(WeaponDefinition(WeaponId("pistol"), "Pistol", 2, AmmoType.BULLETS, 1, 1, 15, 0, 14))
        r.weapons.register(WeaponDefinition(WeaponId("shotgun"), "Shotgun", 3, AmmoType.SHELLS, 1, 7, 15, 560, 32))
        return r
    }

    private fun sim(
        profile: EngineProfile = EngineProfile.VANILLA_STRICT,
        settings: CampaignSettings = CampaignSettings(),
        compat: CompatLevel = CompatLevel.BOOM,
        betaLostSoul: Boolean = false,
        seed: Int = 42, skill: Int = 3,
    ): Simulator {
        val wad = (WadParser.parse(SyntheticMapWad.threeRoom(midCeil = 128, dividerSpecial = 0,
            extraThings = listOf(intArrayOf(96, 0, 180, 3004, 7), intArrayOf(32, 0, 0, 2001, 7))))
            as WadResult.Ok).wad
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        return Simulator(map, registries(), seed, skill = skill, profile = profile,
            settings = settings, compatLevel = compat, betaLostSoul = betaLostSoul)
    }

    private val injectedDecision = DirectorDecision(
        DirectorTrigger.AREA_ENTERED, ThingId(3004), SpawnAnchor("E1M1", 96, 0, 0))

    /** Diagnostic fixture: seed 42, skill 3, five forward commands,
     *  then one injected Director decision + one fired trigger. */
    private fun injectedSave(s: Simulator): SaveGame {
        repeat(5) { s.tick(TicCmd(forward = 25)) }
        val clean = SaveCodec.capture(s, GameStateMachine())
        return clean.copy(snapshot = clean.snapshot.copy(
            directorDecisions = listOf(injectedDecision),
            directorTriggersFired = setOf("area-1"),
        ))
    }

    private fun decoded(save: SaveGame): SaveGame =
        (SaveCodec.decode(SaveCodec.encode(save)) as SaveResult.Ok).save

    // ---- controls (passed in the diagnostic; must stay green) ----

    @Test fun strictCleanContinuation() {
        val s = sim()
        repeat(5) { s.tick(TicCmd(forward = 25)) }
        val restored = sim()
        assertNull(SaveCodec.apply(decoded(SaveCodec.capture(s, GameStateMachine())), restored))
        assertEquals(s.stateHash(), restored.stateHash())
        repeat(350) {
            val cmd = TicCmd(forward = 25)
            s.tick(cmd); restored.tick(cmd)
        }
        assertEquals(s.stateHash(), restored.stateHash())
        assertEquals(s.snapshot(), restored.snapshot())
    }

    @Test fun matchingExtendedConfigurationsLoad() {
        // Director-active configuration: decisions/triggers/zone
        // state are legitimate and restore exactly.
        val settings = CampaignSettings(CampaignMode.CONTINUOUS)
        val s = sim(EngineProfile.SOVEREIGN_EXTENDED, settings, CompatLevel.ID24)
        val save = injectedSave(s)
        val roundTripped = decoded(save)
        assertEquals(listOf(injectedDecision), roundTripped.snapshot.directorDecisions)
        assertEquals(setOf("area-1"), roundTripped.snapshot.directorTriggersFired)
        val restored = sim(EngineProfile.SOVEREIGN_EXTENDED, settings, CompatLevel.ID24)
        assertNull(SaveCodec.apply(roundTripped, restored))
        assertEquals(listOf(injectedDecision), restored.directorDecisions)
        assertEquals(roundTripped.snapshot, restored.snapshot())
    }

    @Test fun seedMismatchIsAtomic() {
        val save = injectedSave(sim())
        val target = sim(seed = 7)
        val before = target.snapshot()
        assertNotNull(SaveCodec.apply(save, target))
        assertEquals(before, target.snapshot(), "failed apply must not mutate target")
    }

    // ---- Q5 failures ----

    @Test fun strictBytesDiscardDecisionsAndTriggers() {
        val save = injectedSave(sim())
        val roundTripped = decoded(save)
        assertTrue(roundTripped.snapshot.directorDecisions.isEmpty(),
            "strict save bytes must carry no Director decisions")
        assertTrue(roundTripped.snapshot.directorTriggersFired.isEmpty(),
            "strict save bytes must carry no fired Director triggers")
        // Capture strips too: in-memory save matches written bytes.
        val s = sim()
        repeat(5) { s.tick(TicCmd(forward = 25)) }
        s.directorDecisions += injectedDecision
        val captured = SaveCodec.capture(s, GameStateMachine())
        assertTrue(captured.snapshot.directorDecisions.isEmpty())
        assertTrue(captured.snapshot.directorTriggersFired.isEmpty())
    }

    @Test fun classicBytesDiscardDecisionsAndTriggers() {
        val classic = CampaignSettings(CampaignMode.CLASSIC)
        val save = injectedSave(sim(EngineProfile.SOVEREIGN_EXTENDED, classic))
        val roundTripped = decoded(save)
        assertTrue(roundTripped.snapshot.directorDecisions.isEmpty(),
            "classic (director-inert) save bytes must carry no Director decisions")
        assertTrue(roundTripped.snapshot.directorTriggersFired.isEmpty())
    }

    @Test fun strictBytesDiscardZoneState() {
        val s = sim()
        repeat(5) { s.tick(TicCmd(forward = 25)) }
        val clean = SaveCodec.capture(s, GameStateMachine())
        val marked = clean.copy(snapshot = clean.snapshot.copy(
            zoneDirectorState = "dzs1\nQ5-ZONE-MARKER"))
        val bytes = SaveCodec.encode(marked)
        assertFalse(String(bytes, Charsets.ISO_8859_1).contains("Q5-ZONE-MARKER"),
            "strict save bytes must not contain DirectorZones state")
        assertEquals("", decoded(marked).snapshot.zoneDirectorState)
    }

    @Test fun strictRoundTripHasUnchangedHashAtSameTic() {
        val clean = sim()
        repeat(5) { clean.tick(TicCmd(forward = 25)) }
        val cleanHash = clean.stateHash()
        val restored = sim()
        assertNull(SaveCodec.apply(decoded(injectedSave(sim())), restored))
        assertEquals(5, restored.tic)
        assertEquals(cleanHash, restored.stateHash(),
            "strict restore at tic 5 must hash as the clean run")
        repeat(350) {
            val cmd = TicCmd(forward = 25)
            clean.tick(cmd); restored.tick(cmd)
        }
        assertEquals(clean.stateHash(), restored.stateHash())
    }

    @Test fun strictDirectApplyRejectsDirectorBeforeMutation() {
        val save = injectedSave(sim())
        val target = sim()
        repeat(3) { target.tick(TicCmd(forward = 10)) }
        val before = target.snapshot()
        val beforeHash = target.stateHash()
        assertNotNull(SaveCodec.apply(save, target),
            "direct apply of Director state into strict sim must reject")
        assertEquals(before, target.snapshot(), "rejected apply must not mutate target")
        assertEquals(beforeHash, target.stateHash())
    }

    @Test fun classicDirectApplyRejectsDirectorBeforeMutation() {
        val classic = CampaignSettings(CampaignMode.CLASSIC)
        val save = injectedSave(sim(EngineProfile.SOVEREIGN_EXTENDED, classic))
        val target = sim(EngineProfile.SOVEREIGN_EXTENDED, classic)
        val before = target.snapshot()
        assertNotNull(SaveCodec.apply(save, target),
            "direct apply of Director state into classic sim must reject")
        assertEquals(before, target.snapshot(), "rejected apply must not mutate target")
        // Zone state alone is also Director state.
        val zoneOnly = save.copy(snapshot = save.snapshot.copy(
            directorDecisions = emptyList(), directorTriggersFired = emptySet(),
            zoneDirectorState = "dzs1\nQ5-ZONE-MARKER"))
        assertNotNull(SaveCodec.apply(zoneOnly, target))
        assertEquals(before, target.snapshot())
    }

    @Test fun compatibilityMismatchIsAtomic() {
        val s = sim(EngineProfile.SOVEREIGN_EXTENDED, compat = CompatLevel.ID24)
        repeat(5) { s.tick(TicCmd(forward = 25)) }
        val save = decoded(SaveCodec.capture(s, GameStateMachine()))
        assertEquals(CompatLevel.ID24, save.compatLevel,
            "capture must record the simulator compatibility level")
        val target = sim(EngineProfile.SOVEREIGN_EXTENDED, compat = CompatLevel.BOOM)
        val before = target.snapshot()
        assertNotNull(SaveCodec.apply(save, target),
            "compat-level mismatch must reject, not silently reinterpret state")
        assertEquals(before, target.snapshot(), "failed apply must not mutate target")
        // Matching compat loads.
        val matching = sim(EngineProfile.SOVEREIGN_EXTENDED, compat = CompatLevel.ID24)
        assertNull(SaveCodec.apply(save, matching))
        assertEquals(s.stateHash(), matching.stateHash())
    }

    @Test fun settingsMismatchIsAtomic() {
        val continuous = CampaignSettings(CampaignMode.CONTINUOUS, hellEscalates = true)
        val s = sim(EngineProfile.SOVEREIGN_EXTENDED, continuous)
        repeat(5) { s.tick(TicCmd(forward = 25)) }
        val save = decoded(SaveCodec.capture(s, GameStateMachine()))
        for (other in listOf(
            CampaignSettings(CampaignMode.CLASSIC),
            CampaignSettings(CampaignMode.POWER_FANTASY),
            CampaignSettings(CampaignMode.CONTINUOUS, hellEscalates = false),
            CampaignSettings(CampaignMode.CONTINUOUS, hellEscalates = true,
                newGamePlusWeaponsCarryBack = false),
        )) {
            val target = sim(EngineProfile.SOVEREIGN_EXTENDED, other)
            val before = target.snapshot()
            assertNotNull(SaveCodec.apply(save, target),
                "settings mismatch $other must reject")
            assertEquals(before, target.snapshot(),
                "failed apply must not mutate target ($other)")
        }
        val matching = sim(EngineProfile.SOVEREIGN_EXTENDED, continuous)
        assertNull(SaveCodec.apply(save, matching))
    }

    @Test fun betaLostSoulMismatchIsAtomic() {
        val s = sim(EngineProfile.SOVEREIGN_EXTENDED, betaLostSoul = true)
        repeat(5) { s.tick(TicCmd(forward = 25)) }
        val save = decoded(SaveCodec.capture(s, GameStateMachine()))
        val target = sim(EngineProfile.SOVEREIGN_EXTENDED, betaLostSoul = false)
        val before = target.snapshot()
        assertNotNull(SaveCodec.apply(save, target))
        assertEquals(before, target.snapshot())
        assertNull(SaveCodec.apply(save,
            sim(EngineProfile.SOVEREIGN_EXTENDED, betaLostSoul = true)))
    }

    @Test fun craftedStrictBytesWithDirectorStateRejected() {
        // Bytes that bypass encode stripping (crafted, or written
        // by a leaking writer) must fail closed at decode, not
        // load Director state into a strict/Classic save. Craft by
        // splicing the header strings of an extended/Continuous
        // save that legitimately carries the injected decision.
        val extended = SaveCodec.encode(
            injectedSave(sim(EngineProfile.SOVEREIGN_EXTENDED)))
        assertTrue(SaveCodec.decode(extended) is SaveResult.Ok)
        val strictBytes = spliceHeaderString(
            extended, "SOVEREIGN_EXTENDED", "VANILLA_STRICT")
        assertTrue(SaveCodec.decode(strictBytes) is SaveResult.Err,
            "strict bytes carrying Director state must reject at decode")
        val classicBytes = spliceHeaderString(
            extended, "CONTINUOUS", "CLASSIC")
        assertTrue(SaveCodec.decode(classicBytes) is SaveResult.Err,
            "Classic bytes carrying Director state must reject at decode")
    }

    @Test fun prepareRejectsDirectorStateInStrictSave() {
        assertTrue(ProductionSaveLoad.prepare(injectedSave(sim()))
            is ProductionSaveLoad.Result.Err,
            "prepare must reject Director state in a strict save")
        assertTrue(ProductionSaveLoad.prepare(
            injectedSave(sim(EngineProfile.SOVEREIGN_EXTENDED)))
            is ProductionSaveLoad.Result.Ok,
            "director-active save prepares normally")
    }

    /** Replace a length-prefixed header string and repair the CRC. */
    private fun spliceHeaderString(
        bytes: ByteArray, from: String, to: String,
    ): ByteArray {
        val body = bytes.copyOfRange(0, bytes.size - 4)
        val needle = from.toByteArray(Charsets.UTF_8)
        var at = -1
        for (i in 0..body.size - needle.size) {
            if (needle.indices.all { body[i + it] == needle[it] }) { at = i; break }
        }
        assertTrue(at >= 4, "header string $from not found")
        val replacement = to.toByteArray(Charsets.UTF_8)
        val out = body.copyOfRange(0, at - 4) +
            byteArrayOf(replacement.size.toByte(), 0, 0, 0) +
            replacement + body.copyOfRange(at + needle.size, body.size)
        val crc = java.util.zip.CRC32().apply { update(out) }.value.toInt()
        return out + byteArrayOf(crc.toByte(), (crc shr 8).toByte(),
            (crc shr 16).toByte(), (crc shr 24).toByte())
    }
}
