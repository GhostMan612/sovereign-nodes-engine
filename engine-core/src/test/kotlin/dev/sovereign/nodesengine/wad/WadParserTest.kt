package dev.sovereign.nodesengine.wad

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import kotlin.random.Random

class WadParserTest {
    private fun ok(bytes: ByteArray): WadFile =
        (WadParser.parse(bytes) as WadResult.Ok).wad
    private fun err(bytes: ByteArray): WadError =
        (WadParser.parse(bytes) as WadResult.Err).error

    @Test fun parsesHeaderAndDirectory() {
        val wad = ok(SyntheticWad.build("IWAD", listOf(
            "PLAYPAL" to ByteArray(768), "E1M1" to ByteArray(0),
            "THINGS" to ByteArray(100), "LINEDEFS" to ByteArray(140))))
        assertEquals(WadKind.IWAD, wad.kind)
        assertEquals(4, wad.lumps.size)
        assertEquals(768, wad.lump("playpal")!!.size)
        assertEquals(listOf("E1M1"), wad.mapMarkers())
        assertEquals(GameMode.DOOM1_SHAREWARE, wad.detectGameMode())
    }

    @Test fun detectsUltimateAndDoom2() {
        val ult = ok(SyntheticWad.build("IWAD", listOf("E4M1" to ByteArray(0))))
        assertEquals(GameMode.ULTIMATE_DOOM, ult.detectGameMode())
        val d2 = ok(SyntheticWad.build("IWAD", listOf("MAP01" to ByteArray(0), "MAP30" to ByteArray(0))))
        assertEquals(GameMode.DOOM2, d2.detectGameMode())
        assertEquals(listOf("MAP01", "MAP30"), d2.mapMarkers())
    }

    @Test fun namespacesTracked() {
        val wad = ok(SyntheticWad.build("PWAD", listOf(
            "S_START" to ByteArray(0), "TROOA1" to ByteArray(10),
            "S_END" to ByteArray(0), "F_START" to ByteArray(0),
            "FLOOR4_8" to ByteArray(4096), "F_END" to ByteArray(0))))
        assertEquals("sprites", wad.lump("TROOA1")!!.namespace)
        assertEquals("flats", wad.lump("FLOOR4_8")!!.namespace)
    }

    @Test fun pwadOverridesIwad() {
        val iwad = ok(SyntheticWad.build("IWAD", listOf("TITLEPIC" to ByteArray(10))))
        val pwad = ok(SyntheticWad.build("PWAD", listOf("TITLEPIC" to ByteArray(99))))
        val merged = WadParser.merge(listOf(iwad, pwad))
        assertEquals(99, merged.lump("TITLEPIC")!!.size)
        assertEquals(WadKind.IWAD, merged.kind)
    }

    @Test fun typedErrors() {
        assertTrue(err(ByteArray(5)) is WadError.TooSmall)
        assertTrue(err(SyntheticWad.build("XXXX", emptyList())) is WadError.BadMagic)
        val good = SyntheticWad.build("IWAD", listOf("A" to ByteArray(10)))
        assertTrue(err(good.copyOf(14)) is WadError.DirectoryOutOfBounds)
    }

    @Test fun truncationFuzzNeverCrashes() {
        val good = SyntheticWad.build("IWAD", listOf(
            "E1M1" to ByteArray(0), "THINGS" to ByteArray(500), "NODES" to ByteArray(2000)))
        for (len in 0..good.size step 7) {
            WadParser.parse(good.copyOf(len)) // typed result or ok, never throw
        }
    }

    @Test fun mutationFuzzNeverCrashes() {
        val good = SyntheticWad.build("PWAD", listOf("MAP01" to ByteArray(0), "SECTORS" to ByteArray(300)))
        val rnd = Random(20261214)
        repeat(2000) {
            val mutated = good.copyOf()
            repeat(rnd.nextInt(1, 8)) { mutated[rnd.nextInt(mutated.size)] = rnd.nextInt(256).toByte() }
            WadParser.parse(mutated) // must return typed result, never throw/OOM
        }
    }
}
