package dev.sovereign.nodesengine.core

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

/** Round5 lane03: bake-side pad txt capture+hash gate. Synthetic
 *  hashes only — no author txt content, no WAD payload. A pad passes
 *  ONLY with hashed txt evidence present at bake; everything else
 *  fails closed, and permission/TBD rules still decide after that. */
class ArenaPadTxtTest {

    private val hashA = "a".repeat(64)
    private val hashB = "b".repeat(64)

    private fun ev(padId: String, sha: String = hashA, name: String = "author.txt",
                   size: Long = 1234) = PadTxtEvidence(padId, name, sha, size)

    @Test fun noPadsNoEvidencePasses() {
        for (build in BuildKind.values())
            assertTrue(arenaPadBakeDenials(emptyList(), build, emptyList()).isEmpty())
    }

    @Test fun declaredPadWithoutCapturedTxtDenies() {
        // The pre-R5 state: catalogue txtSha256 = null, nothing
        // captured -> every declared pad denies, both builds.
        for (pad in ALL_ARENA_PADS) for (build in BuildKind.values()) {
            val denials = arenaPadBakeDenials(listOf(pad.padId), build, emptyList())
            assertEquals(1, denials.size, "${pad.padId}/$build: $denials")
            assertTrue(denials.single().contains("not captured"), denials.single())
        }
    }

    @Test fun capturedTxtPassesPersonalForChosenPads() {
        // Dwango5 + Brit11: arena chosen, PERSONAL_ONLY -> personal
        // bake passes only now that the hashed txt is present.
        for (pad in listOf(DWANGO5_PAD, BRIT11_PAD)) {
            assertTrue(arenaPadBakeDenials(
                listOf(pad.padId), BuildKind.PERSONAL, listOf(ev(pad.padId))).isEmpty(),
                pad.padId)
            // Hashed txt does not buy distributable extraction.
            val dist = arenaPadBakeDenials(
                listOf(pad.padId), BuildKind.DISTRIBUTABLE, listOf(ev(pad.padId)))
            assertEquals(1, dist.size, pad.padId)
            assertTrue(dist.single().contains("personal only"), dist.single())
        }
        // Both together, evidence order independent of declaration.
        assertTrue(arenaPadBakeDenials(
            listOf(DWANGO5_PAD.padId, BRIT11_PAD.padId), BuildKind.PERSONAL,
            listOf(ev(BRIT11_PAD.padId, hashB), ev(DWANGO5_PAD.padId))).isEmpty())
    }

    @Test fun gothicDmMap05PlusCapturedTxtPassesPersonalByDesign() {
        // R5 integration: lane02 chose GothicDM MAP05, lane03 captures
        // txt bake-side. Together personal passes by design; without
        // captured txt it still denies, distributable always denies
        // (PERSONAL_ONLY). TBD guard remains for future unchosen pads
        // (covered in ArenaPadGothicDmTest).
        assertEquals("GOTHICDM_MAP05", GOTHICDM_PAD.arenaMap)
        assertTrue(arenaPadBakeDenials(
            listOf(GOTHICDM_PAD.padId), BuildKind.PERSONAL,
            listOf(ev(GOTHICDM_PAD.padId))).isEmpty())
        val dist = arenaPadBakeDenials(
            listOf(GOTHICDM_PAD.padId), BuildKind.DISTRIBUTABLE,
            listOf(ev(GOTHICDM_PAD.padId)))
        assertEquals(1, dist.size, "$dist")
        assertTrue(dist.single().contains("personal only"), dist.single())
        assertTrue(arenaPadBakeDenials(
            listOf(GOTHICDM_PAD.padId), BuildKind.PERSONAL,
            emptyList()).isNotEmpty())
    }

    @Test fun onePadMissingTxtDeniesWholeBake() {
        val denials = arenaPadBakeDenials(
            listOf(DWANGO5_PAD.padId, BRIT11_PAD.padId), BuildKind.PERSONAL,
            listOf(ev(DWANGO5_PAD.padId)))
        assertEquals(1, denials.size, "$denials")
        assertTrue(denials.single().startsWith(BRIT11_PAD.padId))
    }

    @Test fun undeclaredDuplicateAndUnknownDeny() {
        // Evidence for a pad not declared: never silently ignored.
        assertTrue(arenaPadBakeDenials(emptyList(), BuildKind.PERSONAL,
            listOf(ev(DWANGO5_PAD.padId))).isNotEmpty())
        assertTrue(arenaPadBakeDenials(listOf(BRIT11_PAD.padId), BuildKind.PERSONAL,
            listOf(ev(BRIT11_PAD.padId), ev(DWANGO5_PAD.padId))).isNotEmpty())
        // Duplicate evidence / duplicate declaration / unknown id.
        assertTrue(arenaPadBakeDenials(listOf(DWANGO5_PAD.padId), BuildKind.PERSONAL,
            listOf(ev(DWANGO5_PAD.padId), ev(DWANGO5_PAD.padId, hashB))).isNotEmpty())
        assertTrue(arenaPadBakeDenials(
            listOf(DWANGO5_PAD.padId, DWANGO5_PAD.padId), BuildKind.PERSONAL,
            listOf(ev(DWANGO5_PAD.padId))).isNotEmpty())
        val unknown = arenaPadBakeDenials(listOf("no-such-pad"), BuildKind.PERSONAL,
            listOf(ev("no-such-pad")))
        assertTrue(unknown.any { it.contains("unknown pad id") }, "$unknown")
    }

    @Test fun malformedEvidenceDenies() {
        val bad = listOf(
            ev(DWANGO5_PAD.padId, sha = "xyz"),
            ev(DWANGO5_PAD.padId, sha = "A".repeat(64)), // uppercase: not our hash form
            ev(DWANGO5_PAD.padId, name = "author.wad"),
            ev(DWANGO5_PAD.padId, name = "sub/author.txt"),
            ev(DWANGO5_PAD.padId, name = "  "),
            ev(DWANGO5_PAD.padId, size = 0),
            ev(DWANGO5_PAD.padId, size = PadTxt.MAX_TXT_BYTES + 1),
        )
        for (evidence in bad) {
            val denials = arenaPadBakeDenials(
                listOf(DWANGO5_PAD.padId), BuildKind.PERSONAL, listOf(evidence))
            assertTrue(denials.isNotEmpty(), "$evidence")
            assertNull(padWithCapturedTxt(DWANGO5_PAD, evidence), "$evidence")
        }
    }

    @Test fun pinnedHashMustMatchCapturedTxt() {
        // If the catalogue ever pins a hash, a swapped txt denies;
        // the matching txt binds and passes permissionGate.
        val pinned = DWANGO5_PAD.copy(
            plaque = DWANGO5_PAD.plaque.copy(txtSha256 = hashA))
        assertNull(padWithCapturedTxt(pinned, ev(DWANGO5_PAD.padId, hashB)))
        val bound = padWithCapturedTxt(pinned, ev(DWANGO5_PAD.padId, hashA))
        assertNotNull(bound)
        assertEquals(hashA, bound!!.plaque.txtSha256)
        // Wrong-pad evidence never binds.
        assertNull(padWithCapturedTxt(DWANGO5_PAD, ev(BRIT11_PAD.padId)))
        // Unpinned catalogue pad binds the captured hash (today's path).
        assertEquals(hashB, padWithCapturedTxt(
            DWANGO5_PAD, ev(DWANGO5_PAD.padId, hashB))!!.plaque.txtSha256)
    }

    @Test fun packNameAndHashShape() {
        assertEquals("pad-dwango5-map01.txt", PadTxt.packName(DWANGO5_PAD.padId))
        assertEquals("pad-gothicdm-arena.txt", PadTxt.packName(GOTHICDM_PAD.padId))
        assertEquals("pad-brit11-map01.txt", PadTxt.packName(BRIT11_PAD.padId))
        // Known SHA-256 of "abc" (FIPS 180-4 example), lowercase hex.
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            PadTxt.sha256Hex("abc".toByteArray(Charsets.UTF_8)))
    }

    // ---- Round7 lane08: shared-txt, name shape, byte shape, matrix ----

    @Test fun sameTxtHashForTwoPadsDeniesBoth() {
        // One verbatim txt cannot be two WADs' author txt: a swapped
        // or copy-pasted --pad-txt must not arm both pads, even though
        // each evidence record is individually well-formed.
        val denials = arenaPadBakeDenials(
            listOf(DWANGO5_PAD.padId, GOTHICDM_PAD.padId),
            BuildKind.PERSONAL,
            listOf(ev(DWANGO5_PAD.padId, hashA), ev(GOTHICDM_PAD.padId, hashA)))
        assertTrue(denials.any { it.contains("multiple pads") }, "$denials")
        // Distinct hashes for distinct pads still pass personal.
        assertTrue(arenaPadBakeDenials(
            listOf(DWANGO5_PAD.padId, GOTHICDM_PAD.padId),
            BuildKind.PERSONAL,
            listOf(ev(DWANGO5_PAD.padId, hashA),
                   ev(GOTHICDM_PAD.padId, hashB))).isEmpty())
    }

    @Test fun evidenceNameShapeFailsClosed() {
        for (name in listOf(".txt", ".author.txt", "auth\nor.txt",
                            "author\u0007.txt", "author\u007F.txt")) {
            val denials = arenaPadBakeDenials(
                listOf(DWANGO5_PAD.padId), BuildKind.PERSONAL,
                listOf(ev(DWANGO5_PAD.padId, name = name)))
            assertTrue(denials.isNotEmpty(), name)
        }
        // Ordinary release names (spaces, caps, mixed) still pass.
        assertTrue(arenaPadBakeDenials(
            listOf(DWANGO5_PAD.padId), BuildKind.PERSONAL,
            listOf(ev(DWANGO5_PAD.padId, name = "DWANGO5.TXT"))).isEmpty())
    }

    @Test fun txtBytesShapeFailsClosed() {
        assertNotNull(PadTxt.txtBytesError(ByteArray(0)))
        assertNotNull(PadTxt.txtBytesError("  \r\n\t \u000C".toByteArray()))
        assertNotNull(PadTxt.txtBytesError(
            byteArrayOf(0x49, 0x57, 0x41, 0x44, 0, 1)))
        assertNotNull(PadTxt.txtBytesError(
            ByteArray((PadTxt.MAX_TXT_BYTES + 1).toInt()) { 'x'.code.toByte() }))
        // Synthetic text and DOS-era high bytes (CP437 art) pass.
        assertNull(PadTxt.txtBytesError("synthetic\n".toByteArray()))
        assertNull(PadTxt.txtBytesError(
            byteArrayOf(0xB0.toByte(), 0xB1.toByte(), 0x0A, 'x'.code.toByte())))
    }

    @Test fun allFourPadsPermissionMatrix() {
        // Catalogue as shipped: PERSONAL_ONLY, txtSha256 = null, arena
        // chosen for all four (GothicDM MAP05 host Plutonia MAP24).
        val expected = listOf(
            Triple("dwango5-map01", "MAP01", "DWANGO5_MAP01"),
            Triple("gothicdm-arena", "PLUTONIA_MAP24", "GOTHICDM_MAP05"),
            Triple("brit11-map01", "TNT_MAP11", "BRIT11_MAP01"),
            Triple("greenwar2-map09", "LEGACY_MAP05", "GREENWAR2_MAP09"))
        assertEquals(expected.map { it.first }, ALL_ARENA_PADS.map { it.padId })
        for ((pad, exp) in ALL_ARENA_PADS.zip(expected)) {
            assertEquals(exp.second, pad.hostMap, pad.padId)
            assertEquals(exp.third, pad.arenaMap, pad.padId)
            assertEquals(PadPermission.PERSONAL_ONLY, pad.permission, pad.padId)
            assertNull(pad.plaque.txtSha256, pad.padId)
            // No captured txt: both builds deny.
            for (build in BuildKind.values())
                assertTrue(arenaPadBakeDenials(
                    listOf(pad.padId), build, emptyList()).isNotEmpty(),
                    "${pad.padId}/$build")
            // Captured+hashed txt: personal passes, distributable
            // extraction still denies (hash != reuse permission).
            assertTrue(arenaPadBakeDenials(
                listOf(pad.padId), BuildKind.PERSONAL,
                listOf(ev(pad.padId))).isEmpty(), pad.padId)
            assertTrue(arenaPadBakeDenials(
                listOf(pad.padId), BuildKind.DISTRIBUTABLE,
                listOf(ev(pad.padId))).isNotEmpty(), pad.padId)
        }
        // All four together, distinct synthetic hashes: personal only.
        val hashes = listOf("a", "b", "c", "d").map { it.repeat(64) }
        val allEv = ALL_ARENA_PADS.zip(hashes).map { (pad, h) -> ev(pad.padId, h) }
        assertTrue(arenaPadBakeDenials(
            ALL_ARENA_PADS.map { it.padId }, BuildKind.PERSONAL, allEv).isEmpty())
        assertEquals(4, arenaPadBakeDenials(
            ALL_ARENA_PADS.map { it.padId }, BuildKind.DISTRIBUTABLE, allEv).size)
    }
}
