package dev.sovereign.nodesengine.tools

import dev.sovereign.nodesengine.sim.TicStream
import dev.sovereign.nodesengine.wad.SyntheticWad
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WalkTest {
    @Test
    fun `walk script errors are typed and replay of empty stream matches`() {
        val wadBytes = SyntheticWad.build(lumps = listOf("PLAYPAL" to ByteArray(768)))
        val bad = Walk.walk(wadBytes, "E1M1", "frobnicate 3")
        assertTrue(bad is Walk.Outcome.Err)
        val stream = TicStream.encode(42, emptyList())
        // No map in fixture: replay reports error string, never throws.
        assertTrue(Walk.replay(wadBytes, "E1M1", stream).startsWith("ERROR"))
        assertEquals(14, stream.size) // SNTC v2 header carries skill
        val decoded = TicStream.decode(stream) as TicStream.Result.Ok
        assertEquals(4, decoded.skill)
    }
}
