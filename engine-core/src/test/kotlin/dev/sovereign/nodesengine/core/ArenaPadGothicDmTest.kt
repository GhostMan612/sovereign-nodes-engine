package dev.sovereign.nodesengine.core

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

/** Lane05 Round3 tests, updated Lane02 Round4/Round5: GothicDM pad
 *  (next beyond Dwango5) as data only; R4 host decision defaults to
 *  Plutonia MAP24 (superseding the R3 MAP22 proposal); R5 arena
 *  decision defaults to GothicDM MAP05 "Father, For I Have Sinned"
 *  (superseding the TBD placeholder). The author txt stays unhashed
 *  until lane03, so the gate remains fail-closed on the txt leg.
 *  No WAD/payload/txt, no BYO, no Simulator, no wall clock. */
class ArenaPadGothicDmTest {

    private val ext = EngineProfile.SOVEREIGN_EXTENDED
    private val strict = EngineProfile.VANILLA_STRICT
    private val cont = CampaignMode.CONTINUOUS
    private val hash = "b".repeat(64)

    private fun hashed(pad: PadDef = GOTHICDM_PAD) =
        pad.copy(plaque = pad.plaque.copy(txtSha256 = hash))

    /** Simulates bake-side txt capture on the shipped R5 arena choice.
     *  Test data only; the shipped def stays txt-null and fail-closed. */
    private fun chosen() = hashed()

    /** A future unchosen pad: the TBD guard must still deny it even
     *  with a hashed txt. */
    private fun tbd() = hashed().copy(
        arenaMap = "GOTHICDM_MAP_TBD",
        plaque = hashed().plaque.copy(mapName = "GothicDM arena (map TBD)"))

    @Test fun catalogueOrderIdsAndLookupFailClosed() {
        assertEquals(listOf("dwango5-map01", "gothicdm-arena", "brit11-map01",
                            "greenwar2-map09"),
                     ALL_ARENA_PADS.map { it.padId })
        assertEquals(ALL_ARENA_PADS.size,
                     ALL_ARENA_PADS.distinctBy { it.padId }.size)
        assertSame(GOTHICDM_PAD, arenaPadById("gothicdm-arena"))
        assertSame(DWANGO5_PAD, arenaPadById("dwango5-map01"))
        assertNull(arenaPadById("gothicdm-map05")) // padId unchanged by R5 arena pick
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
        assertEquals("Anthony Czerwonka (Adelusion) / GothicDM team", p.author)
        assertEquals("GothicDM MAP05: Father, For I Have Sinned", p.mapName)
        assertEquals("GOTHICDM.WAD", p.sourceWad)
        assertEquals("PLUTONIA_MAP24", GOTHICDM_PAD.hostMap)
        assertEquals(PadPermission.PERSONAL_ONLY, GOTHICDM_PAD.permission)
        assertFalse(GOTHICDM_PAD.namedEliteAllowed)
    }

    @Test fun hostAndArenaDefaultsGateStaysClosedOnTxt() {
        // R4 decision: host defaults to MAP24, not the R3 MAP22 proposal.
        assertEquals("PLUTONIA_MAP24", GOTHICDM_PAD.hostMap)
        assertNotEquals("PLUTONIA_MAP22", GOTHICDM_PAD.hostMap)
        // R5 decision: arena defaults to MAP05, not the TBD placeholder.
        assertEquals("GOTHICDM_MAP05", GOTHICDM_PAD.arenaMap)
        assertFalse(GOTHICDM_PAD.arenaMap.endsWith("_TBD"))
        assertFalse(GOTHICDM_PAD.plaque.mapName.contains("TBD"))
        // Neither decision hashes the txt: the txt leg alone now denies
        // every build (lane03 owns capture + hash, bake-side).
        assertNull(GOTHICDM_PAD.plaque.txtSha256)
        for (build in BuildKind.values()) {
            val (ok, why) = permissionGate(GOTHICDM_PAD, build)
            assertFalse(ok); assertTrue(why.contains("txt"), why)
        }
        assertEquals(
            listOf("gothicdm-arena: verbatim author txt missing/unhashed"),
            bakeGate(listOf(GOTHICDM_PAD), BuildKind.PERSONAL))
    }

    @Test fun failsClosedUntilTxtHashedTbdGuardRetained() {
        // Shipped def (arena chosen R5, txt unhashed): every build denied
        // on the txt leg.
        for (build in BuildKind.values()) {
            val (ok, why) = permissionGate(GOTHICDM_PAD, build)
            assertFalse(ok); assertTrue(why.contains("txt"), why)
        }
        // The TBD guard still denies a hypothetical unchosen pad even
        // with a hashed txt, in gate order TBD before txt.
        val (okTbd, whyTbd) = permissionGate(tbd(), BuildKind.PERSONAL)
        assertFalse(okTbd); assertTrue(whyTbd.contains("TBD"), whyTbd)
        // Both satisfied: personal passes, distributable still denied
        // (PERSONAL_ONLY — diffuse authorship, no reuse permission).
        assertTrue(permissionGate(chosen(), BuildKind.PERSONAL).first)
        assertFalse(permissionGate(chosen(), BuildKind.DISTRIBUTABLE).first)
        assertFalse(permissionGate(chosen(), BuildKind.DISTRIBUTABLE,
                                   extractsMap = false).first)
    }

    @Test fun bakeGateDeniesWholeCatalogueToday() {
        val personal = bakeGate(ALL_ARENA_PADS, BuildKind.PERSONAL)
        assertEquals(4, personal.size) // Dwango5/GothicDM/Brit11/Greenwar2 txt unhashed
        assertTrue(personal.any { it.startsWith("gothicdm-arena:") })
        assertEquals(4, bakeGate(ALL_ARENA_PADS, BuildKind.DISTRIBUTABLE).size)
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
