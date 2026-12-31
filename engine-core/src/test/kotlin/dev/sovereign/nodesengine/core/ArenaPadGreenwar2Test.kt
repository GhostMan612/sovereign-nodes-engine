package dev.sovereign.nodesengine.core

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

/** Lane06 Round5 tests: Greenwar II MAP09 pad (fourth, Legacy of Rust
 *  band, next beyond Dwango5/GothicDM/Brit11) as data only. No
 *  WAD/payload/txt, no BYO, no Simulator, no wall clock. UNTESTED in
 *  lane (no JVM on the lane VM) — integrator runs in the full suite
 *  at 0d7dac1 (453) and confirms anchor/FULL/corpus unchanged; gate/
 *  catalogue logic mirrored in Python in-lane. */
class ArenaPadGreenwar2Test {

    private val ext = EngineProfile.SOVEREIGN_EXTENDED
    private val strict = EngineProfile.VANILLA_STRICT
    private val cont = CampaignMode.CONTINUOUS
    private val hash = "d".repeat(64)

    private fun hashed(pad: PadDef = GREENWAR2_PAD) =
        pad.copy(plaque = pad.plaque.copy(txtSha256 = hash))

    @Test fun catalogueOrderIdsAndLookupFailClosed() {
        assertEquals(
            listOf("dwango5-map01", "gothicdm-arena", "brit11-map01",
                   "greenwar2-map09"),
            ALL_ARENA_PADS.map { it.padId })
        assertEquals(ALL_ARENA_PADS.size,
                     ALL_ARENA_PADS.distinctBy { it.padId }.size)
        assertSame(GREENWAR2_PAD, arenaPadById("greenwar2-map09"))
        assertNull(arenaPadById("greenwar2-map01")) // not chosen, not invented
        assertNull(arenaPadById("udmx-map01")) // runner-up, not declared
        assertNull(arenaPadById(""))
        // One pad per era band: distinct host maps across the catalogue.
        assertEquals(ALL_ARENA_PADS.size,
                     ALL_ARENA_PADS.distinctBy { it.hostMap }.size)
    }

    @Test fun plaquePreservedAndCompleteExceptTxtHash() {
        val p = GREENWAR2_PAD.plaque
        assertEquals("Greenwar II MAP09: Ascensio", p.mapName)
        assertTrue(p.author.contains("Jason Root (Hellbent)"))
        assertTrue(p.author.contains("Team Hellbent"))
        assertEquals(2009, p.year)
        // Filename unverified in-lane: WAD named, no invented .WAD file.
        assertEquals("Greenwar II", p.sourceWad)
        assertTrue(p.honourLine.contains("community secret"))
        assertTrue(p.honourLine.contains("not id Software"))
        assertNull(p.txtSha256) // deliberate: verbatim txt hashed bake-side only
        assertEquals("LEGACY_MAP05", GREENWAR2_PAD.hostMap)
        assertEquals("GREENWAR2_MAP09", GREENWAR2_PAD.arenaMap)
        assertEquals(PadPermission.PERSONAL_ONLY, GREENWAR2_PAD.permission)
        assertFalse(GREENWAR2_PAD.namedEliteAllowed)
    }

    @Test fun failsClosedUntilTxtHashed() {
        // Shipped def: every build denied, reason is the unhashed txt
        // (arena map is chosen, unlike GothicDM).
        for (build in BuildKind.values()) {
            val (ok, why) = permissionGate(GREENWAR2_PAD, build)
            assertFalse(ok); assertTrue(why.contains("txt"), why)
        }
        // Malformed hash / stripped plaque deny even personal.
        assertFalse(permissionGate(
            GREENWAR2_PAD.copy(
                plaque = GREENWAR2_PAD.plaque.copy(txtSha256 = "xyz")),
            BuildKind.PERSONAL).first)
        assertFalse(permissionGate(
            hashed().copy(plaque = hashed().plaque.copy(author = "  ")),
            BuildKind.PERSONAL).first)
        // Hashed: personal passes, distributable still denied
        // (PERSONAL_ONLY — no reuse permission on record; a future
        // author ask is Glenn's call, never assumed granted).
        assertTrue(permissionGate(hashed(), BuildKind.PERSONAL).first)
        assertFalse(permissionGate(hashed(), BuildKind.DISTRIBUTABLE).first)
        assertFalse(permissionGate(hashed(), BuildKind.DISTRIBUTABLE,
                                   extractsMap = false).first)
    }

    @Test fun bakeAndInstallGatesDenyAsShipped() {
        val personal = bakeGate(listOf(GREENWAR2_PAD), BuildKind.PERSONAL)
        assertEquals(1, personal.size)
        assertTrue(personal.single().startsWith("greenwar2-map09:"))
        assertTrue(bakeGate(listOf(hashed()), BuildKind.PERSONAL).isEmpty())
        // Whole catalogue still denies today: 4 pads, 4 denials.
        assertEquals(4, bakeGate(ALL_ARENA_PADS, BuildKind.PERSONAL).size)
        assertEquals(4,
            bakeGate(ALL_ARENA_PADS, BuildKind.DISTRIBUTABLE).size)
        // Production caller: known id, denied by id, nothing registered.
        val denials =
            arenaPadBakeDenials(listOf("greenwar2-map09"), BuildKind.PERSONAL)
        assertEquals(1, denials.size)
        assertTrue(denials.single().startsWith("greenwar2-map09:"))
        val r = EngineRegistries()
        val install = installArenaPads(r, ext, cont, listOf(GREENWAR2_PAD))
        assertTrue(install is ArenaPadInstall.Denied)
        for (n in listOf(PadThings.ENTRY, PadThings.EXIT, PadThings.PLAQUE))
            assertNull(r.things[ThingId(n)], "thing $n")
        // Hashed personal installs with a fresh trial.
        val r2 = EngineRegistries()
        val ok = installArenaPads(r2, ext, cont, listOf(hashed()))
        assertTrue(ok is ArenaPadInstall.Installed)
        assertEquals(setOf("greenwar2-map09"),
                     (ok as ArenaPadInstall.Installed).trials.keys)
    }

    @Test fun legacyEraPoolAndCaps() {
        // Chaingunner/revenant era-legal in Legacy band (banned Dwango5).
        assertTrue("chaingunner" in GREENWAR2_PAD.eraPool)
        assertTrue("revenant" in GREENWAR2_PAD.eraPool)
        assertEquals(14, GREENWAR2_PAD.aliveCap) // late-band, as GothicDM
        assertEquals(4, GREENWAR2_PAD.hitscanCap)
        assertEquals(2, planArenaWaves(GREENWAR2_PAD, 55, 1).waveCount)
        for (seed in 0L..19L) {
            for (wave in planArenaWaves(GREENWAR2_PAD, 400, seed,
                                        coop = true).waves) {
                assertTrue(wave.size <= GREENWAR2_PAD.aliveCap)
                assertTrue(wave.count {
                    it in setOf("zombieman", "shotgunner", "chaingunner")
                } <= GREENWAR2_PAD.hitscanCap)
                assertTrue(wave.all { it in GREENWAR2_PAD.eraPool })
            }
        }
        assertEquals(planArenaWaves(GREENWAR2_PAD, 200, 99),
                     planArenaWaves(GREENWAR2_PAD, 200, 99))
    }

    @Test fun inertInStrictAndClassic() {
        for ((profile, mode) in listOf(strict to cont,
                                       ext to CampaignMode.CLASSIC)) {
            val t = ArenaTrial(GREENWAR2_PAD, profile, mode)
            for (ev in PadEvent.values())
                assertEquals(PadState.INERT, t.fire(ev))
            assertFalse(t.discovered)
            assertEquals(0, t.secretDenominatorDelta)
        }
        assertTrue(arenaPadActive(ext, cont))
        // Declared pads still empty in production: catalogue != declaration.
        assertTrue(ArenaPadProduction.declaredPads.isEmpty())
        assertSame(GREENWAR2_PAD,
                   ArenaPadProduction.knownPads["greenwar2-map09"])
    }

    @Test fun saveCodecRoundTripsGreenwarPadAndRejectsOtherPads() {
        val t = ArenaTrial(GREENWAR2_PAD, ext, cont)
        t.fire(PadEvent.SECRET_ENTERED); t.fire(PadEvent.PAD_SEEN)
        t.fire(PadEvent.STEP_ENTRY, planWaves = { 3 }, seed = 11)
        t.fire(PadEvent.ARRIVED_ARENA)
        val restored =
            ArenaTrial.decodeSave(t.encodeSave(), GREENWAR2_PAD, ext, cont)!!
        assertEquals(PadState.ARENA, restored.state)
        assertEquals(11L, restored.waveSeed)
        // A Greenwar2 save must not restore onto another pad, or vice versa.
        assertNull(ArenaTrial.decodeSave(t.encodeSave(), DWANGO5_PAD, ext, cont))
        assertNull(ArenaTrial.decodeSave(t.encodeSave(), BRIT11_PAD, ext, cont))
        val inert =
            ArenaTrial.decodeSave(t.encodeSave(), GREENWAR2_PAD, strict, cont)!!
        assertEquals(PadState.INERT, inert.state); assertFalse(inert.discovered)
    }
}
