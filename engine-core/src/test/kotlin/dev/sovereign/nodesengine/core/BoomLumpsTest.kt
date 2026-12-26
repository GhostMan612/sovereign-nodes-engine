package dev.sovereign.nodesengine.core

import dev.sovereign.nodesengine.wad.Lump
import dev.sovereign.nodesengine.wad.WadFile
import dev.sovereign.nodesengine.wad.WadKind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream

/**
 * Round7 lane06: Boom ANIMATED/SWITCHES parsers + merge/resolution.
 * Fixtures are synthetic/original bytes authored here, plus the
 * exact SVUL expansion lump bytes (original content, generator in
 * docs/phase01/swarm-b-2026-12-19/lane02-assets-music/).
 */
class BoomLumpsTest {
    private fun name9(name: String): ByteArray {
        val b = ByteArray(9)
        name.toByteArray(Charsets.US_ASCII).copyInto(b)
        return b
    }

    private fun animatedEntry(type: Int, last: String, first: String, speed: Int): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(type); out.write(name9(last)); out.write(name9(first))
        repeat(4) { out.write((speed shr (it * 8)) and 0xFF) }
        return out.toByteArray()
    }

    private fun switchesEntry(off: String, on: String, episode: Int): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(name9(off)); out.write(name9(on))
        out.write(episode and 0xFF); out.write((episode shr 8) and 0xFF)
        return out.toByteArray()
    }

    private fun <T> ok(r: BoomLumpResult<T>): T = (r as BoomLumpResult.Ok).value
    private fun err(r: BoomLumpResult<*>): BoomLumpError =
        (r as BoomLumpResult.Err).error

    @Test
    fun `SVUL expansion lumps parse exactly as authored`() {
        // Byte-for-byte the generator output: ANIMATED 24 B,
        // SWITCHES 40 B (original content, no commercial data).
        val animated = animatedEntry(1, "SVULANM3", "SVULANM1", 8) +
            byteArrayOf(0xFF.toByte())
        assertEquals(24, animated.size)
        assertEquals(
            listOf(AnimatedEntry(AnimatedKind.TEXTURE, "SVULANM1", "SVULANM3", 8)),
            ok(BoomLumps.parseAnimated(animated)),
        )
        val switches = switchesEntry("SVULSW1A", "SVULSW1B", 1) + ByteArray(20)
        assertEquals(40, switches.size)
        assertEquals(
            listOf(SwitchEntry("SVULSW1A", "SVULSW1B", 1)),
            ok(BoomLumps.parseSwitches(switches)),
        )
    }

    @Test
    fun `animated flat and texture entries keep kind first last speed`() {
        val data = animatedEntry(0, "FLAT3", "FLAT1", 4) +
            animatedEntry(1, "TEXB", "TEXA", 35) + byteArrayOf(0xFF.toByte())
        assertEquals(
            listOf(
                AnimatedEntry(AnimatedKind.FLAT, "FLAT1", "FLAT3", 4),
                AnimatedEntry(AnimatedKind.TEXTURE, "TEXA", "TEXB", 35),
            ),
            ok(BoomLumps.parseAnimated(data)),
        )
    }

    @Test
    fun `terminators end parsing and trailing bytes are ignored`() {
        val animated = animatedEntry(1, "B", "A", 8) +
            byteArrayOf(0xFF.toByte()) + animatedEntry(9, "X", "Y", 0)
        assertEquals(1, ok(BoomLumps.parseAnimated(animated)).size)
        val switches = switchesEntry("OFF", "ON", 2) + ByteArray(20) +
            switchesEntry("BAD", "BAD", 99)
        assertEquals(1, ok(BoomLumps.parseSwitches(switches)).size)
        // Empty and terminator-only lumps are valid and empty.
        assertEquals(emptyList<AnimatedEntry>(), ok(BoomLumps.parseAnimated(ByteArray(0))))
        assertEquals(
            emptyList<AnimatedEntry>(),
            ok(BoomLumps.parseAnimated(byteArrayOf(0xFF.toByte()))),
        )
        assertEquals(emptyList<SwitchEntry>(), ok(BoomLumps.parseSwitches(ByteArray(20))))
        // Exact entry-boundary end without terminator is accepted.
        assertEquals(1, ok(BoomLumps.parseAnimated(animatedEntry(1, "B", "A", 8))).size)
        assertEquals(1, ok(BoomLumps.parseSwitches(switchesEntry("OFF", "ON", 3))).size)
    }

    @Test
    fun `malformed animated lumps fail closed with typed errors`() {
        assertTrue(err(BoomLumps.parseAnimated(animatedEntry(2, "B", "A", 8)))
            is BoomLumpError.BadType)
        assertTrue(err(BoomLumps.parseAnimated(animatedEntry(1, "B", "A", 0)))
            is BoomLumpError.BadSpeed)
        assertTrue(err(BoomLumps.parseAnimated(animatedEntry(1, "B", "A", -8)))
            is BoomLumpError.BadSpeed)
        assertTrue(err(BoomLumps.parseAnimated(
            animatedEntry(1, "B", "A", BoomLumps.MAX_TICS_PER_FRAME + 1)))
            is BoomLumpError.BadSpeed)
        // Partial entry.
        assertTrue(err(BoomLumps.parseAnimated(
            animatedEntry(1, "B", "A", 8).copyOf(22)))
            is BoomLumpError.Truncated)
        // Empty name, 9-char name (no NUL), non-printable name.
        assertTrue(err(BoomLumps.parseAnimated(animatedEntry(1, "", "A", 8)))
            is BoomLumpError.BadName)
        val nine = animatedEntry(1, "12345678", "A", 8)
        nine[9] = '9'.code.toByte() // last-name field now 9 visible chars
        assertTrue(err(BoomLumps.parseAnimated(nine)) is BoomLumpError.BadName)
        val ctrl = animatedEntry(1, "B", "A", 8)
        ctrl[1] = 0x01
        assertTrue(err(BoomLumps.parseAnimated(ctrl)) is BoomLumpError.BadName)
    }

    @Test
    fun `malformed switches lumps fail closed with typed errors`() {
        assertTrue(err(BoomLumps.parseSwitches(switchesEntry("OFF", "ON", 4)))
            is BoomLumpError.BadEpisode)
        assertTrue(err(BoomLumps.parseSwitches(switchesEntry("OFF", "ON", -1)))
            is BoomLumpError.BadEpisode)
        assertTrue(err(BoomLumps.parseSwitches(
            switchesEntry("OFF", "ON", 1).copyOf(19)))
            is BoomLumpError.Truncated)
        assertTrue(err(BoomLumps.parseSwitches(switchesEntry("", "ON", 1)))
            is BoomLumpError.BadName)
        assertTrue(err(BoomLumps.parseSwitches(switchesEntry("OFF", "", 1)))
            is BoomLumpError.BadName)
    }

    @Test
    fun `names normalize to upper case`() {
        val e = ok(BoomLumps.parseAnimated(animatedEntry(1, "texb", "texa", 8))).single()
        assertEquals("TEXA", e.first); assertEquals("TEXB", e.last)
        val s = ok(BoomLumps.parseSwitches(switchesEntry("off", "on", 1))).single()
        assertEquals("OFF", s.off); assertEquals("ON", s.on)
    }

    @Test
    fun `parsers are total under fuzz`() {
        val rng = kotlin.random.Random(0xB00)
        repeat(2_000) {
            val data = ByteArray(rng.nextInt(0, 96)) { rng.nextInt(256).toByte() }
            BoomLumps.parseAnimated(data) // must not throw
            BoomLumps.parseSwitches(data)
        }
    }

    // ---- loadInto: merge + range resolution ----

    private fun textureLump(vararg names: String): ByteArray {
        val out = ByteArrayOutputStream()
        fun le32(v: Int) = repeat(4) { out.write((v shr (it * 8)) and 0xFF) }
        le32(names.size)
        var offset = 4 + names.size * 4
        for (n in names) { le32(offset); offset += 22 }
        for (n in names) {
            val name = ByteArray(8)
            n.toByteArray(Charsets.US_ASCII).copyInto(name)
            out.write(name); out.write(ByteArray(14))
        }
        return out.toByteArray()
    }

    private fun wadOf(vararg lumps: Pair<String, ByteArray>): WadFile {
        var namespace: String? = null
        val list = lumps.mapIndexed { i, (name, data) ->
            when (name) {
                "F_START" -> namespace = "flats"
                "F_END" -> namespace = null
            }
            Lump(name, data, i, namespace)
        }
        return WadFile(WadKind.PWAD, list)
    }

    @Test
    fun `loadInto resolves texture and flat ranges in directory order`() {
        val wad = wadOf(
            "TEXTURE1" to textureLump("WALL", "ANM1", "ANM2", "ANM3", "SWOFF", "SWON"),
            "F_START" to ByteArray(0),
            "FL1" to ByteArray(4096), "FL2" to ByteArray(4096),
            "FL3" to ByteArray(4096),
            "F_END" to ByteArray(0),
            "ANIMATED" to animatedEntry(1, "ANM3", "ANM1", 8) +
                animatedEntry(0, "FL3", "FL1", 4) + byteArrayOf(0xFF.toByte()),
            "SWITCHES" to switchesEntry("SWOFF", "SWON", 1) + ByteArray(20),
        )
        val registries = EngineRegistries()
        assertEquals(listOf("ANIMATED", "SWITCHES"), BoomLumps.loadInto(wad, registries))
        val data = registries.boomLumps
        assertTrue(data.errors.isEmpty())
        assertTrue(data.unresolved.isEmpty())
        val seq = data.textureSequences.getValue("ANM2")
        assertEquals(listOf("ANM1", "ANM2", "ANM3"), seq.frames)
        assertEquals(8, seq.ticsPerFrame)
        // Every member resolves to the same sequence.
        assertEquals(seq, data.textureSequences["ANM1"])
        assertEquals(seq, data.textureSequences["ANM3"])
        assertEquals(listOf("FL1", "FL2", "FL3"),
            data.flatSequences.getValue("FL1").frames)
        assertEquals("SWON", data.switchOnByOff["SWOFF"])
        assertEquals("SWOFF", data.switchOffByOn["SWON"])
        // Frame cadence: frame 0 until tic 8, wraps after 24.
        assertEquals("ANM1", seq.frameAt(0))
        assertEquals("ANM1", seq.frameAt(7))
        assertEquals("ANM2", seq.frameAt(8))
        assertEquals("ANM3", seq.frameAt(16))
        assertEquals("ANM1", seq.frameAt(24))
    }

    @Test
    fun `later lumps layer and later entries win`() {
        val wad = wadOf(
            "TEXTURE1" to textureLump("ANM1", "ANM2", "ANM3", "ANM4", "SWOFF", "SWON", "SWON2"),
            "ANIMATED" to animatedEntry(1, "ANM2", "ANM1", 8) +
                byteArrayOf(0xFF.toByte()),
            "SWITCHES" to switchesEntry("SWOFF", "SWON", 1) + ByteArray(20),
            // PWAD layer: redefines the ANM1 sequence and the switch,
            // adds nothing else. First lump's data must not be lost
            // wholesale (merge, not last-lump-wins).
            "ANIMATED" to animatedEntry(1, "ANM4", "ANM1", 2) +
                byteArrayOf(0xFF.toByte()),
            "SWITCHES" to switchesEntry("SWOFF", "SWON2", 1) + ByteArray(20),
        )
        val registries = EngineRegistries()
        BoomLumps.loadInto(wad, registries)
        val seq = registries.boomLumps.textureSequences.getValue("ANM1")
        assertEquals(listOf("ANM1", "ANM2", "ANM3", "ANM4"), seq.frames)
        assertEquals(2, seq.ticsPerFrame)
        assertEquals("SWON2", registries.boomLumps.switchOnByOff["SWOFF"])
    }

    @Test
    fun `unresolved ranges are recorded and never animate`() {
        val wad = wadOf(
            "TEXTURE1" to textureLump("ANM1", "ANM2"),
            "ANIMATED" to animatedEntry(1, "MISSING", "ANM1", 8) +
                animatedEntry(1, "ANM1", "ANM2", 8) + // last before first
                animatedEntry(0, "ANM2", "ANM1", 8) + // texture names as flat
                byteArrayOf(0xFF.toByte()),
        )
        val registries = EngineRegistries()
        BoomLumps.loadInto(wad, registries)
        assertEquals(3, registries.boomLumps.unresolved.size)
        assertTrue(registries.boomLumps.textureSequences.isEmpty())
        assertTrue(registries.boomLumps.flatSequences.isEmpty())
    }

    @Test
    fun `malformed lump is dropped whole, good lumps still apply`() {
        val wad = wadOf(
            "TEXTURE1" to textureLump("SWOFF", "SWON"),
            "ANIMATED" to animatedEntry(7, "B", "A", 8),
            "SWITCHES" to switchesEntry("SWOFF", "SWON", 1) + ByteArray(20),
        )
        val registries = EngineRegistries()
        assertEquals(listOf("SWITCHES"), BoomLumps.loadInto(wad, registries))
        assertTrue(registries.boomLumps.errors["ANIMATED"] is BoomLumpError.BadType)
        assertEquals("SWON", registries.boomLumps.switchOnByOff["SWOFF"])
    }

    @Test
    fun `no lumps leaves registries empty and untouched`() {
        val registries = EngineRegistries()
        assertEquals(emptyList<String>(),
            BoomLumps.loadInto(wadOf("PLAYPAL" to ByteArray(768)), registries))
        assertTrue(registries.boomLumps.isEmpty)
        assertTrue(registries.boomLumps.errors.isEmpty())
    }
}
