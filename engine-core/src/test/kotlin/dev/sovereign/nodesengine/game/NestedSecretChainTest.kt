package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.core.Campaign
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Op13 nested secret chain: MAP15 secret -> MAP31, MAP31
 * secret -> MAP32, both normal exits return to MAP16. The
 * campaign leg table already routes the chain; these tests
 * pin the snapshot chain that guards the merged lump's root
 * snapshot across both crossings, plus the depth-1 return
 * and the single-secret precedent unchanged.
 */
class NestedSecretChainTest {

    private fun advance(
        position: CampaignPosition,
        secret: Boolean,
    ): CampaignPosition {
        val result = CampaignAdvance.advance(position, secretExit = secret)
        assertTrue(result is AdvanceResult.NextMap, "$result")
        assertFalse((result as AdvanceResult.NextMap).chapterBoundary)
        return result.position
    }

    // Doom II is chapter 6; MAP15/MAP16/MAP31/MAP32 are
    // mapIndex 14/15/30/31.
    private fun doom2(mapIndex: Int) =
        CampaignPosition(chapterIndex = 6, mapIndex = mapIndex)

    @Test
    fun `depth-2 push pop is LIFO and marker holds no snapshot`() {
        val chain = NestedSecretSnapshotChain<String>(maxDepth = 2)
        assertEquals(0, chain.depth)
        assertTrue(chain.pushRoot("lump-at-map15-secret", "MAP16",
            listOf("MAP15")))
        assertEquals(1, chain.depth)
        assertTrue(chain.hasSnapshot)
        assertTrue(chain.descend("MAP16"))
        assertEquals(2, chain.depth)
        // Nested frame is a marker: popping it leaves the root
        // snapshot untouched at depth 1.
        val marker = chain.pop()!!
        assertNull(marker.snapshot)
        assertEquals("MAP16", marker.returnMap)
        assertEquals(1, chain.depth)
        assertTrue(chain.hasSnapshotForReturn("MAP16"))
        val root = chain.pop()!!
        assertEquals("lump-at-map15-secret", root.snapshot)
        assertEquals(listOf("MAP15"), root.enteredOrigins)
        assertEquals(0, chain.depth)
        assertFalse(chain.hasSnapshot)
    }

    @Test
    fun `nested route MAP15 MAP31 MAP32 returns MAP16 snapshot once`() {
        val chain = NestedSecretSnapshotChain<String>(maxDepth = 2)
        // MAP15 secret exit inside the merged lump: root push,
        // campaign advances to the MAP31 singleton.
        assertTrue(chain.pushRoot("lump-at-map15-secret", "MAP16",
            listOf("MAP15")))
        val inMap31 = advance(doom2(14), secret = true)
        assertEquals("MAP31", inMap31.mapLumpName())
        assertEquals(1, chain.depth)
        // MAP31 secret exit: routing names the shared return
        // landing, descend guards the root across the leg,
        // campaign advances to MAP32. Snapshot not taken,
        // cleared, or overwritten with MAP31 state.
        val nestedReturn = NestedSecretRouting.nestedReturnMap(
            inMap31, chain.depth, chain.maxDepth)
        assertEquals("MAP16", nestedReturn)
        assertTrue(chain.descend(nestedReturn!!))
        val inMap32 = advance(inMap31, secret = true)
        assertEquals("MAP32", inMap32.mapLumpName())
        assertEquals(2, chain.depth)
        assertTrue(chain.hasSnapshotForReturn("MAP16"))
        assertEquals(listOf("MAP15"),
            chain.enteredOriginsForReturn("MAP16"))
        // MAP32 normal exit returns MAP16 (never MAP31); the
        // whole chain unwinds to the root frame exactly once.
        val back = advance(inMap32, secret = false)
        assertEquals("MAP16", back.mapLumpName())
        val frame = chain.unwindForReturn(back.mapLumpName())!!
        assertEquals("lump-at-map15-secret", frame.snapshot)
        assertEquals(listOf("MAP15"), frame.enteredOrigins)
        assertEquals(0, chain.depth)
        assertNull(chain.unwindForReturn("MAP16"))
    }

    @Test
    fun `depth-1 route MAP31 normal return unwinds same root`() {
        val chain = NestedSecretSnapshotChain<String>(maxDepth = 2)
        assertTrue(chain.pushRoot("lump-at-map15-secret", "MAP16",
            listOf("MAP15", "MAP16")))
        val inMap31 = advance(doom2(14), secret = true)
        assertEquals("MAP31", inMap31.mapLumpName())
        // Skipping the nested secret: MAP31 normal exit
        // returns MAP16 at depth 1, entered origins ride
        // along (MAP16 already entered via the hallway means
        // no key-clear on the return landing).
        val back = advance(inMap31, secret = false)
        assertEquals("MAP16", back.mapLumpName())
        val frame = chain.unwindForReturn("MAP16")!!
        assertEquals("lump-at-map15-secret", frame.snapshot)
        assertEquals(listOf("MAP15", "MAP16"), frame.enteredOrigins)
        assertEquals(0, chain.depth)
    }

    @Test
    fun `overflow refuses without clobbering the held snapshot`() {
        val chain = NestedSecretSnapshotChain<String>(maxDepth = 2)
        assertTrue(chain.pushRoot("root", "MAP16", listOf("MAP15")))
        // Re-armed root push on a live chain refuses.
        assertFalse(chain.pushRoot("clobber", "MAP16"))
        assertEquals(1, chain.depth)
        assertTrue(chain.descend("MAP16"))
        // Third level would overflow maxDepth 2.
        assertFalse(chain.descend("MAP16"))
        assertEquals(2, chain.depth)
        assertNull(NestedSecretRouting.nestedReturnMap(
            doom2(30), chain.depth, chain.maxDepth))
        // The original root is still the one that unwinds.
        assertEquals("root", chain.unwindForReturn("MAP16")!!.snapshot)
        // A depth-1 chain (single-secret cap) refuses descend.
        val single = NestedSecretSnapshotChain<String>(maxDepth = 1)
        assertTrue(single.pushRoot("root", "E2M6"))
        assertFalse(single.descend("E2M6"))
        assertEquals(1, single.depth)
    }

    @Test
    fun `underflow refuses and direct MAP31 start routes fresh`() {
        val chain = NestedSecretSnapshotChain<String>(maxDepth = 2)
        assertNull(chain.pop())
        assertNull(chain.unwindForReturn("MAP16"))
        assertFalse(chain.descend("MAP16"))
        assertFalse(chain.hasSnapshotForReturn("MAP16"))
        assertEquals(emptyList<String>(),
            chain.enteredOriginsForReturn("MAP16"))
        assertEquals(0, chain.depth)
        // Direct MAP31 start (no root held): no descend, but
        // campaign routing is untouched -- secret still lands
        // MAP32 and its return still lands MAP16, where the
        // host enters the lump fresh with no snapshot.
        assertNull(NestedSecretRouting.nestedReturnMap(
            doom2(30), chain.depth, chain.maxDepth))
        val inMap32 = advance(doom2(30), secret = true)
        assertEquals("MAP32", inMap32.mapLumpName())
        assertEquals("MAP16",
            advance(inMap32, secret = false).mapLumpName())
        assertNull(chain.unwindForReturn("MAP16"))
    }

    @Test
    fun `mismatched return refuses without mutation`() {
        val chain = NestedSecretSnapshotChain<String>(maxDepth = 2)
        assertTrue(chain.pushRoot("root", "MAP16", listOf("MAP15")))
        assertFalse(chain.descend("MAP17"))
        assertEquals(1, chain.depth)
        assertFalse(chain.hasSnapshotForReturn("MAP17"))
        assertNull(chain.unwindForReturn("MAP17"))
        assertEquals(1, chain.depth)
        // Correct return still unwinds after the refusals.
        assertTrue(chain.descend("map16")) // case-insensitive
        assertEquals("root", chain.unwindForReturn("MAP16")!!.snapshot)
    }

    @Test
    fun `peek for seeding does not consume the snapshot`() {
        // A failed return-boundary build must leave the chain
        // intact for the retry: seeding peeks, only the bound
        // re-entry unwinds.
        val chain = NestedSecretSnapshotChain<String>(maxDepth = 2)
        assertTrue(chain.pushRoot("root", "MAP16", listOf("MAP15")))
        assertTrue(chain.descend("MAP16"))
        repeat(3) {
            assertTrue(chain.hasSnapshotForReturn("MAP16"))
            assertEquals(listOf("MAP15"),
                chain.enteredOriginsForReturn("MAP16"))
            assertEquals(2, chain.depth)
        }
        assertEquals("root", chain.unwindForReturn("MAP16")!!.snapshot)
    }

    @Test
    fun `single-secret route unchanged E2M5 E2M9 E2M6`() {
        // Op3 shape: one root frame, no nested leg exists
        // from the secret singleton, return unwinds once.
        val chain = NestedSecretSnapshotChain<String>(maxDepth = 2)
        assertTrue(chain.pushRoot("e9m4-at-secret-exit", "E2M6",
            listOf("E2M5")))
        val inSecret = advance(
            CampaignPosition(chapterIndex = 1, mapIndex = 4),
            secret = true)
        assertEquals("E2M9", inSecret.mapLumpName())
        assertNull(NestedSecretRouting.nestedReturnMap(
            inSecret, chain.depth, chain.maxDepth))
        assertEquals(1, chain.depth)
        val back = advance(inSecret, secret = false)
        assertEquals("E2M6", back.mapLumpName())
        assertEquals("e9m4-at-secret-exit",
            chain.unwindForReturn("E2M6")!!.snapshot)
        assertNull(chain.unwindForReturn("E2M6"))
        // Op1 vault precedent untouched: take-once.
        val vault = Op1MergedHost.SnapshotVault<String>()
        vault.store("merged-state")
        assertEquals("merged-state", vault.take())
        assertNull(vault.take())
    }

    @Test
    fun `nested routing generic across MAP chapters, branch wins`() {
        // Plutonia (8) and TNT (9) carry the same leg table.
        for (chapter in listOf(6, 8, 9)) {
            assertEquals("MAP16", NestedSecretRouting.nestedReturnMap(
                CampaignPosition(chapterIndex = chapter, mapIndex = 30),
                depth = 1, maxDepth = 2))
            // MAP32 hosts no further leg; MAP15 is the root
            // crossing, not a nested one at depth 0.
            assertNull(NestedSecretRouting.nestedReturnMap(
                CampaignPosition(chapterIndex = chapter, mapIndex = 31),
                depth = 1, maxDepth = 2))
            assertNull(NestedSecretRouting.nestedReturnMap(
                CampaignPosition(chapterIndex = chapter, mapIndex = 14),
                depth = 0, maxDepth = 2))
        }
        // Branch overlay takes precedence over the leg table:
        // a secret exit hosting a branch never descends, and
        // neither does one fired inside a branch.
        assertNull(NestedSecretRouting.nestedReturnMap(
            doom2(1), depth = 1, maxDepth = 2))
        val inBranch = doom2(30).copy(
            branch = Campaign.secretBranches.first())
        assertNull(NestedSecretRouting.nestedReturnMap(
            inBranch, depth = 1, maxDepth = 2))
    }

    @Test
    fun `clear drops the whole chain at any depth`() {
        // Pack install / direct start / save load / stale
        // chain on a lump normal exit: nothing survives to
        // hijack a later return boundary.
        val chain = NestedSecretSnapshotChain<String>(maxDepth = 2)
        assertTrue(chain.pushRoot("root", "MAP16", listOf("MAP15")))
        assertTrue(chain.descend("MAP16"))
        chain.clear()
        assertEquals(0, chain.depth)
        assertFalse(chain.hasSnapshot)
        assertNull(chain.unwindForReturn("MAP16"))
        // A fresh chain can start after the clear.
        assertTrue(chain.pushRoot("fresh", "MAP16"))
        assertEquals("fresh", chain.unwindForReturn("MAP16")!!.snapshot)
    }
}
