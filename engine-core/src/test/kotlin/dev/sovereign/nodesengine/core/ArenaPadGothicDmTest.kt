package dev.sovereign.nodesengine.core

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

/** Lane05 Round3 tests, updated Lane02 Round4: GothicDM pad (next beyond
 *  Dwango5) as data only; R4 host decision defaults to Plutonia MAP24
 *  (superseding the R3 MAP22 proposal). Arena map stays TBD and the
 *  author txt stays unhashed, so the gate remains double fail-closed.
 *  No WAD/payload/txt, no BYO, no Simulator, no wall clock. */
class ArenaPadGothicDmTest {

    private val ext = EngineProfile.SOVEREIGN_EXTENDED
    private val strict = EngineProfile.VANILLA_STRICT
    private val cont = CampaignMode.CONTINUOUS
    private val hash = "b".repeat(64)

    private fun hashed(pad: PadDef = GOTHICDM_PAD) =
        pad.copy(plaque = pad.plaque.copy(txtSha256 = hash))

    /** Simulates Glenn picking a map + bake-side txt capture. Test data
     *  only; the shipped def stays TBD/null and fail-closed. */
    private fun chosen() = hashed().copy(
        arenaMap = "GOTHICDM_MAPXX",
        plaque = hashed().plaque.copy(mapName = "GothicDM MAPXX"))

    @Test fun catalogueOrderIdsAndLookupFailClosed() {
        assertEquals(listOf("dwango5-map01", "gothicdm-arena", "brit11-map01"),
                     ALL_ARENA_PADS.map { it.padId })
        assertEquals(ALL_ARENA_PADS.size,
                     ALL_ARENA_PADS.distinctBy { it.padId }.size)
        assertSame(GOTHICDM_PAD, arenaPadById("gothicdm-arena"))
        assertSame(DWANGO5_PAD, arenaPadById("dwango5-map01"))
        assertNull(arenaPadById("gothicdm-map01")) // unchosen != invented
        assertNull(arenaPadById(""))
    }

    @Test fun plaquePreservedAndCompleteExceptTxtHash() {
        val p = GOTHICDM_PAD.plaque
        assertTrue(p.author.isNotBlank()); assertEquals(1997, p.year)
        assertTrue(p.sourceWad.isNotBlank())
        assertTrue(p.honourLine.contains("community secret"))
        assertTrue(p.honourLine.contains("not id Software"))
        assertNull(p.txtSha256) // deliberate: verbatim txt hashed bake-side only
        // Author plaque preserved verbatim as data; txt itself never in git.
        assertEquals("Various / GothicDM team", p.author)
        assertEquals("GOTHICDM.WAD", p.sourceWad)
        assertEquals("PLUTONIA_MAP24", GOTHICDM_PAD.hostMap)
        assertEquals(PadPermission.PERSONAL_ONLY, GOTHICDM_PAD.permission)
        assertFalse(GOTHICDM_PAD.namedEliteAllowed)
    }

    @Test fun hostDecisionDefaultsToPlutoniaMap24GateStaysClosed() {
        // R4 decision: host defaults to MAP24, not the R3 MAP22 proposal.
        assertEquals("PLUTONIA_MAP24", GOTHICDM_PAD.hostMap)
        assertNotEquals("PLUTONIA_MAP22", GOTHICDM_PAD.hostMap)
        // Host decision chooses neither the arena map nor the txt hash:
        // both R3 fail-closed legs remain, in gate order TBD then txt.
        assertEquals("GOTHICDM_MAP_TBD", GOTHICDM_PAD.arenaMap)
        assertNull(GOTHICDM_PAD.plaque.txtSha256)
        for (build in BuildKind.values()) {
            val (ok, why) = permissionGate(GOTHICDM_PAD, build)
            assertFalse(ok); assertTrue(why.contains("TBD"), why)
        }
        assertEquals(listOf("gothicdm-arena: arena map unchosen (TBD)"),
                     bakeGate(listOf(GOTHICDM_PAD), BuildKind.PERSONAL))
        // Hashing the verbatim txt alone still does not open the gate
        // while the arena map is TBD; choosing it alone does not either
        // (see failsClosedUntilMapChosenAndTxtHashed for both legs).
        assertFalse(permissionGate(hashed(), BuildKind.PERSONAL).first)
    }

    @Test fun failsClosedUntilMapChosenAndTxtHashed() {
        // Shipped def: every build denied.
        for (build in BuildKind.values()) {
            val (ok, why) = permissionGate(GOTHICDM_PAD, build)
            assertFalse(ok); assertTrue(why.contains("TBD"), why)
        }
        // Hashing the txt alone does not open the gate while map is TBD.
        val (okHashed, whyHashed) = permissionGate(hashed(), BuildKind.PERSONAL)
        assertFalse(okHashed); assertTrue(whyHashed.contains("TBD"), whyHashed)
        // Choosing the map alone does not open it while txt is unhashed.
        val unhashed = chosen().copy(
            plaque = chosen().plaque.copy(txtSha256 = null))
        val (okUnhashed, whyUnhashed) =
            permissionGate(unhashed, BuildKind.PERSONAL)
        assertFalse(okUnhashed); assertTrue(whyUnhashed.contains("txt"), whyUnhashed)
        // Both satisfied: personal passes, distributable still denied
        // (PERSONAL_ONLY — diffuse authorship, no reuse permission).
        assertTrue(permissionGate(chosen(), BuildKind.PERSONAL).first)
        assertFalse(permissionGate(chosen(), BuildKind.DISTRIBUTABLE).first)
        assertFalse(permissionGate(chosen(), BuildKind.DISTRIBUTABLE,
                                   extractsMap = false).first)
    }

    @Test fun bakeGateDeniesWholeCatalogueToday() {
        val personal = bakeGate(ALL_ARENA_PADS, BuildKind.PERSONAL)
        assertEquals(3, personal.size) // Dwango5/GothicDM/Brit11 txt (+Gothic TBD)
        assertTrue(personal.any { it.startsWith("gothicdm-arena:") })
        assertEquals(3, bakeGate(ALL_ARENA_PADS, BuildKind.DISTRIBUTABLE).size)
        assertTrue(bakeGate(emptyList(), BuildKind.PERSONAL).isEmpty())
        // A chosen+hashed GothicDM clears personal bake; Dwango5 still denies.
        val mixed = bakeGate(listOf(DWANGO5_PAD, chosen()), BuildKind.PERSONAL)
        assertEquals(1, mixed.size)
        assertTrue(mixed.single().startsWith("dwango5-map01:"))
        // Brit11 (lane07 R4) likewise denies until its txt is hashed.
        val withBrit = bakeGate(listOf(chosen(), BRIT11_PAD), BuildKind.PERSONAL)
        assertEquals(1, withBrit.size)
        assertTrue(withBrit.single().startsWith("brit11-map01:"))
    }

    @Test fun plutoniaEraPoolAndOp18Caps() {
        // Chaingunner/revenant era-legal in Plutonia band (banned on Dwango5).
        assertTrue("chaingunner" in GOTHICDM_PAD.eraPool)
        assertTrue("revenant" in GOTHICDM_PAD.eraPool)
        assertEquals(14, GOTHICDM_PAD.aliveCap)
        assertEquals(4, GOTHICDM_PAD.hitscanCap)
        assertEquals(2, planArenaWaves(GOTHICDM_PAD, 55, 1).waveCount)
        for (seed in 0L..19L) {
            for (wave in planArenaWaves(GOTHICDM_PAD, 400, seed, coop = true).waves) {
                assertTrue(wave.size <= GOTHICDM_PAD.aliveCap)
                assertTrue(wave.count {
                    it in setOf("zombieman", "shotgunner", "chaingunner")
                } <= GOTHICDM_PAD.hitscanCap)
                assertTrue(wave.all { it in GOTHICDM_PAD.eraPool })
            }
        }
        assertEquals(planArenaWaves(GOTHICDM_PAD, 200, 99),
                     planArenaWaves(GOTHICDM_PAD, 200, 99))
    }

    @Test fun inertInStrictAndClassic() {
        for ((profile, mode) in listOf(strict to cont,
                                       ext to CampaignMode.CLASSIC)) {
            val t = ArenaTrial(GOTHICDM_PAD, profile, mode)
            for (ev in PadEvent.values()) assertEquals(PadState.INERT, t.fire(ev))
            assertFalse(t.discovered)
            assertEquals(0, t.secretDenominatorDelta)
        }
        assertTrue(arenaPadActive(ext, cont))
    }

    @Test fun saveCodecRoundTripsGothicPadAndRejectsDwangoSave() {
        val t = ArenaTrial(GOTHICDM_PAD, ext, cont)
        t.fire(PadEvent.SECRET_ENTERED); t.fire(PadEvent.PAD_SEEN)
        t.fire(PadEvent.STEP_ENTRY, planWaves = { 3 }, seed = 7)
        t.fire(PadEvent.ARRIVED_ARENA)
        val restored = ArenaTrial.decodeSave(t.encodeSave(), GOTHICDM_PAD, ext, cont)!!
        assertEquals(PadState.ARENA, restored.state)
        assertEquals(7L, restored.waveSeed)
        // A GothicDM save must not restore onto the Dwango5 pad, or vice versa.
        assertNull(ArenaTrial.decodeSave(t.encodeSave(), DWANGO5_PAD, ext, cont))
        val inert = ArenaTrial.decodeSave(t.encodeSave(), GOTHICDM_PAD, strict, cont)!!
        assertEquals(PadState.INERT, inert.state); assertFalse(inert.discovered)
    }
}
