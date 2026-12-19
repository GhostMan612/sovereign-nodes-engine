package dev.sovereign.nodesengine.core

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

/** Lane07 Round4 tests: Brit11 MAP01 pad (third, TNT band, next beyond
 *  Dwango5/GothicDM) as data only. No WAD/payload/txt, no BYO, no
 *  Simulator, no wall clock. Deliberately asserts nothing about the
 *  GothicDM arena choice (parallel lane02) beyond catalogue order, so
 *  the two lanes compose. UNTESTED in lane (no JVM on the lane VM) —
 *  parent runs in the full suite at 463fecd and confirms anchor/FULL
 *  unchanged; gate/catalogue logic mirrored in Python in-lane. */
class ArenaPadBrit11Test {

    private val ext = EngineProfile.SOVEREIGN_EXTENDED
    private val strict = EngineProfile.VANILLA_STRICT
    private val cont = CampaignMode.CONTINUOUS
    private val hash = "c".repeat(64)

    private fun hashed(pad: PadDef = BRIT11_PAD) =
        pad.copy(plaque = pad.plaque.copy(txtSha256 = hash))

    @Test fun catalogueOrderIdsAndLookupFailClosed() {
        assertEquals("dwango5-map01", ALL_ARENA_PADS.first().padId)
        assertEquals("brit11-map01", ALL_ARENA_PADS[2].padId) // R5: greenwar2-map09 appended
        assertEquals(ALL_ARENA_PADS.size,
                     ALL_ARENA_PADS.distinctBy { it.padId }.size)
        assertSame(BRIT11_PAD, arenaPadById("brit11-map01"))
        assertNull(arenaPadById("brit11-map06")) // author room, never arena
        assertNull(arenaPadById("greenwar-map01")) // not chosen, not invented
        assertNull(arenaPadById(""))
        // One pad per era band: distinct host maps across the catalogue.
        assertEquals(ALL_ARENA_PADS.size,
                     ALL_ARENA_PADS.distinctBy { it.hostMap }.size)
    }

    @Test fun plaquePreservedAndCompleteExceptTxtHash() {
        val p = BRIT11_PAD.plaque
        assertEquals("Brit11 MAP01: Erazer: Seek & Destroy", p.mapName)
        assertTrue(p.author.contains("Danny Lancashire"))
        assertTrue(p.author.contains("British Doom League"))
        assertEquals(1997, p.year)
        assertEquals("BRIT11.WAD", p.sourceWad)
        assertTrue(p.honourLine.contains("community secret"))
        assertTrue(p.honourLine.contains("not id Software"))
        assertNull(p.txtSha256) // deliberate: verbatim txt hashed bake-side only
        assertEquals("TNT_MAP11", BRIT11_PAD.hostMap)
        assertEquals("BRIT11_MAP01", BRIT11_PAD.arenaMap)
        assertEquals(PadPermission.PERSONAL_ONLY, BRIT11_PAD.permission)
        assertFalse(BRIT11_PAD.namedEliteAllowed)
    }

    @Test fun failsClosedUntilTxtHashed() {
        // Shipped def: every build denied, reason is the unhashed txt
        // (arena map is chosen, unlike GothicDM at base).
        for (build in BuildKind.values()) {
            val (ok, why) = permissionGate(BRIT11_PAD, build)
            assertFalse(ok); assertTrue(why.contains("txt"), why)
        }
        // Malformed hash / stripped plaque deny even personal.
        assertFalse(permissionGate(
            BRIT11_PAD.copy(plaque = BRIT11_PAD.plaque.copy(txtSha256 = "xyz")),
            BuildKind.PERSONAL).first)
        assertFalse(permissionGate(
            hashed().copy(plaque = hashed().plaque.copy(author = "  ")),
            BuildKind.PERSONAL).first)
        // Hashed: personal passes, distributable still denied
        // (PERSONAL_ONLY — no reuse permission on record).
        assertTrue(permissionGate(hashed(), BuildKind.PERSONAL).first)
        assertFalse(permissionGate(hashed(), BuildKind.DISTRIBUTABLE).first)
        assertFalse(permissionGate(hashed(), BuildKind.DISTRIBUTABLE,
                                   extractsMap = false).first)
    }

    @Test fun bakeAndInstallGatesDenyAsShipped() {
        val personal = bakeGate(listOf(BRIT11_PAD), BuildKind.PERSONAL)
        assertEquals(1, personal.size)
        assertTrue(personal.single().startsWith("brit11-map01:"))
        assertTrue(bakeGate(listOf(hashed()), BuildKind.PERSONAL).isEmpty())
        // Production caller: known id, denied by id, nothing registered.
        val denials = arenaPadBakeDenials(listOf("brit11-map01"), BuildKind.PERSONAL)
        assertEquals(1, denials.size)
        assertTrue(denials.single().startsWith("brit11-map01:"))
        val r = EngineRegistries()
        val install = installArenaPads(r, ext, cont, listOf(BRIT11_PAD))
        assertTrue(install is ArenaPadInstall.Denied)
        for (n in listOf(PadThings.ENTRY, PadThings.EXIT, PadThings.PLAQUE))
            assertNull(r.things[ThingId(n)], "thing $n")
        // Hashed personal installs with a fresh trial.
        val r2 = EngineRegistries()
        val ok = installArenaPads(r2, ext, cont, listOf(hashed()))
        assertTrue(ok is ArenaPadInstall.Installed)
        assertEquals(setOf("brit11-map01"),
                     (ok as ArenaPadInstall.Installed).trials.keys)
    }

    @Test fun tntEraPoolAndCaps() {
        // Chaingunner/revenant era-legal in TNT band (banned on Dwango5).
        assertTrue("chaingunner" in BRIT11_PAD.eraPool)
        assertTrue("revenant" in BRIT11_PAD.eraPool)
        assertEquals(12, BRIT11_PAD.aliveCap) // small duel arena
        assertEquals(4, BRIT11_PAD.hitscanCap)
        assertEquals(2, planArenaWaves(BRIT11_PAD, 55, 1).waveCount)
        for (seed in 0L..19L) {
            for (wave in planArenaWaves(BRIT11_PAD, 400, seed, coop = true).waves) {
                assertTrue(wave.size <= BRIT11_PAD.aliveCap)
                assertTrue(wave.count {
                    it in setOf("zombieman", "shotgunner", "chaingunner")
                } <= BRIT11_PAD.hitscanCap)
                assertTrue(wave.all { it in BRIT11_PAD.eraPool })
            }
        }
        assertEquals(planArenaWaves(BRIT11_PAD, 200, 99),
                     planArenaWaves(BRIT11_PAD, 200, 99))
    }

    @Test fun inertInStrictAndClassic() {
        for ((profile, mode) in listOf(strict to cont,
                                       ext to CampaignMode.CLASSIC)) {
            val t = ArenaTrial(BRIT11_PAD, profile, mode)
            for (ev in PadEvent.values()) assertEquals(PadState.INERT, t.fire(ev))
            assertFalse(t.discovered)
            assertEquals(0, t.secretDenominatorDelta)
        }
        assertTrue(arenaPadActive(ext, cont))
        // Declared pads still empty in production: catalogue != declaration.
        assertTrue(ArenaPadProduction.declaredPads.isEmpty())
        assertSame(BRIT11_PAD, ArenaPadProduction.knownPads["brit11-map01"])
    }

    @Test fun saveCodecRoundTripsBritPadAndRejectsOtherPads() {
        val t = ArenaTrial(BRIT11_PAD, ext, cont)
        t.fire(PadEvent.SECRET_ENTERED); t.fire(PadEvent.PAD_SEEN)
        t.fire(PadEvent.STEP_ENTRY, planWaves = { 3 }, seed = 11)
        t.fire(PadEvent.ARRIVED_ARENA)
        val restored = ArenaTrial.decodeSave(t.encodeSave(), BRIT11_PAD, ext, cont)!!
        assertEquals(PadState.ARENA, restored.state)
        assertEquals(11L, restored.waveSeed)
        // A Brit11 save must not restore onto another pad, or vice versa.
        assertNull(ArenaTrial.decodeSave(t.encodeSave(), DWANGO5_PAD, ext, cont))
        assertNull(ArenaTrial.decodeSave(t.encodeSave(), GOTHICDM_PAD, ext, cont))
        val inert = ArenaTrial.decodeSave(t.encodeSave(), BRIT11_PAD, strict, cont)!!
        assertEquals(PadState.INERT, inert.state); assertFalse(inert.discovered)
    }
}
