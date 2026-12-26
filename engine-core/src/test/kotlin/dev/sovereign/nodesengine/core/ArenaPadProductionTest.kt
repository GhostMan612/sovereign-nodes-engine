package dev.sovereign.nodesengine.core

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

/** Lane01 Round3 tests: ArenaPad production caller. Deterministic, no
 *  Simulator/WAD/payload/wall clock. Mirrors the lane's isolated Python
 *  suite (run green in-lane); uncompiled until integration (no JVM on
 *  the lane VM) — parent runs it in the full suite (342 + these). */
class ArenaPadProductionTest {

    private val ext = EngineProfile.SOVEREIGN_EXTENDED
    private val strict = EngineProfile.VANILLA_STRICT
    private val cont = CampaignMode.CONTINUOUS
    private val hash = "a".repeat(64)
    private val padNumbers = listOf(PadThings.ENTRY, PadThings.EXIT, PadThings.PLAQUE)

    private fun hashed(pad: PadDef = DWANGO5_PAD) =
        pad.copy(plaque = pad.plaque.copy(txtSha256 = hash))

    private fun assertNothingRegistered(r: EngineRegistries) {
        for (n in padNumbers) assertNull(r.things[ThingId(n)], "thing $n")
    }

    @Test fun noPadsDeclaredIsNoOp() {
        // Production default today: empty declaration, nothing registers
        // in any profile/mode — current packs and anchor unchanged.
        assertTrue(ArenaPadProduction.declaredPads.isEmpty())
        for ((profile, mode) in listOf(
            ext to cont, ext to CampaignMode.POWER_FANTASY,
            ext to CampaignMode.CLASSIC, strict to cont)) {
            val r = EngineRegistries()
            val install = installArenaPads(r, profile, mode)
            assertTrue(
                install == ArenaPadInstall.NoPads || install == ArenaPadInstall.Inert,
                "$profile/$mode -> $install")
            assertNothingRegistered(r)
        }
    }

    @Test fun inertProfileModeRegistersNothingEvenWithPads() {
        for ((profile, mode) in listOf(strict to cont, ext to CampaignMode.CLASSIC)) {
            val r = EngineRegistries()
            assertEquals(
                ArenaPadInstall.Inert,
                installArenaPads(r, profile, mode, listOf(hashed())))
            assertNothingRegistered(r)
        }
    }

    @Test fun dwango5AsShippedDeniesAndRegistersNothing() {
        // txtSha256 = null: even the personal build denies, atomically.
        for (build in BuildKind.values()) {
            val r = EngineRegistries()
            val install = installArenaPads(r, ext, cont, listOf(DWANGO5_PAD), build)
            assertTrue(install is ArenaPadInstall.Denied, "$build -> $install")
            assertTrue((install as ArenaPadInstall.Denied).reasons.single()
                .contains("txt"))
            assertNothingRegistered(r)
        }
    }

    @Test fun distributableExtractionDeniedAtInstall() {
        // Hashed but PERSONAL_ONLY: personal installs, distributable denies.
        val r1 = EngineRegistries()
        assertTrue(installArenaPads(r1, ext, cont, listOf(hashed()),
            BuildKind.PERSONAL) is ArenaPadInstall.Installed)
        val r2 = EngineRegistries()
        val denied = installArenaPads(r2, ext, cont, listOf(hashed()),
            BuildKind.DISTRIBUTABLE)
        assertTrue(denied is ArenaPadInstall.Denied)
        assertNothingRegistered(r2)
        // REUSE_WITH_CREDIT is the only distributable extraction pass.
        val reuse = hashed().copy(permission = PadPermission.REUSE_WITH_CREDIT)
        val r3 = EngineRegistries()
        assertTrue(installArenaPads(r3, ext, cont, listOf(reuse),
            BuildKind.DISTRIBUTABLE) is ArenaPadInstall.Installed)
    }

    @Test fun installedRegistersInertThingsAndFreshTrials() {
        val r = EngineRegistries()
        val install = installArenaPads(r, ext, cont, listOf(hashed()))
        assertTrue(install is ArenaPadInstall.Installed)
        val trials = (install as ArenaPadInstall.Installed).trials
        assertEquals(setOf(DWANGO5_PAD.padId), trials.keys)
        assertEquals(PadState.UNDISCOVERED, trials.getValue(DWANGO5_PAD.padId).state)
        for (n in padNumbers) {
            val def = r.things[ThingId(n)]!!
            assertEquals(0, def.directorCost); assertFalse(def.monster)
            assertFalse(def.solid); assertEquals(PickupKind.NONE, def.pickupKind)
        }
        // Second install into the SAME registries: preflight denial,
        // not a duplicate-registration crash, originals untouched.
        val again = installArenaPads(r, ext, cont, listOf(hashed()))
        assertTrue(again is ArenaPadInstall.Denied)
        assertTrue((again as ArenaPadInstall.Denied).reasons.single()
            .contains("already registered"))
    }

    @Test fun claimedPadNumberDeniesAtomically() {
        // DEHACKED/ID24/other content claimed 3111 first: deny, and do
        // not register the remaining pad numbers around it.
        val r = EngineRegistries()
        r.things.register(ThingDefinition(
            ThingId(PadThings.EXIT), "squatter", hitPoints = 1, speed = 0,
            radius = 32, roles = emptySet(), directorCost = 0,
            monster = false, solid = false, pickupKind = PickupKind.NONE))
        val install = installArenaPads(r, ext, cont, listOf(hashed()))
        assertTrue(install is ArenaPadInstall.Denied)
        assertNull(r.things[ThingId(PadThings.ENTRY)])
        assertNull(r.things[ThingId(PadThings.PLAQUE)])
        assertEquals("squatter", r.things[ThingId(PadThings.EXIT)]!!.name)
    }

    @Test fun structuralDenialsEvenWhenInert() {
        val dupe = listOf(hashed(), hashed())
        for ((profile, mode) in listOf(ext to cont, strict to cont)) {
            val r = EngineRegistries()
            val install = installArenaPads(r, profile, mode, dupe)
            assertTrue(install is ArenaPadInstall.Denied, "$profile -> $install")
            assertNothingRegistered(r)
        }
        val blank = listOf(hashed().copy(padId = "  "))
        val r = EngineRegistries()
        assertTrue(installArenaPads(r, ext, cont, blank)
            is ArenaPadInstall.Denied)
        assertNothingRegistered(r)
    }

    @Test fun oneBadPadDeniesWholeInstall() {
        val good = hashed().copy(padId = "good-pad")
        val r = EngineRegistries()
        val install = installArenaPads(r, ext, cont, listOf(good, DWANGO5_PAD))
        assertTrue(install is ArenaPadInstall.Denied)
        assertNothingRegistered(r) // good pad does not slip in alone
    }

    @Test fun bakeDenialsByIdFailClosed() {
        assertTrue(arenaPadBakeDenials(emptyList(), BuildKind.PERSONAL).isEmpty())
        assertTrue(arenaPadBakeDenials(emptyList(), BuildKind.DISTRIBUTABLE).isEmpty())
        // Known but unhashed: denies both build kinds.
        for (build in BuildKind.values()) {
            val denials = arenaPadBakeDenials(listOf(DWANGO5_PAD.padId), build)
            assertEquals(1, denials.size, "$build")
            assertTrue(denials.single().startsWith(DWANGO5_PAD.padId))
        }
        // Unknown id: denial, never silently dropped.
        val unknown = arenaPadBakeDenials(listOf("no-such-pad"), BuildKind.PERSONAL)
        assertEquals(1, unknown.size)
        assertTrue(unknown.single().contains("unknown pad id"))
    }
}
