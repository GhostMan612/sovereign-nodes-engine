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
}
