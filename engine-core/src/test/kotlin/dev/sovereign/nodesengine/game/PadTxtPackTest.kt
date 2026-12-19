package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.render.SyntheticMapWad
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.sim.TicStream
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

/** Round5 lane03: pad-txt pack role — the verbatim author txt the
 *  ArenaPad gate hashed at bake rides in the pack manifest
 *  (pad-<padId>.txt), hash-verified at load, surfaced by padId.
 *  Synthetic txt bytes only; no author txt / WAD payload. */
class PadTxtPackTest {

    private fun manifestJson(
        files: List<Triple<String, String, ByteArray>>,
    ): String {
        val entries = files.joinToString(",") { (name, role, bytes) ->
            "{\"name\":\"$name\",\"role\":\"$role\"," +
                "\"sha256\":\"${PackManifest.sha256Hex(bytes)}\"}"
        }
        return "{\"pack\":\"test-pad-txt\",\"map\":\"E1M1\",\"skill\":2," +
            "\"seed\":42,\"attractTics\":1,\"attractFinalHash\":\"x\"," +
            "\"files\":[$entries]}"
    }

    private val iwad = SyntheticMapWad.room()
    private val attract = TicStream.encode(42, listOf(TicCmd.EMPTY), skill = 2)
    private val txt = "synthetic author txt\n".toByteArray(Charsets.UTF_8)

    private fun loadWithPadTxt(name: String, bytes: ByteArray = txt) =
        PackLoader.load(
            manifestJson(listOf(
                Triple("00-iwad.wad", "iwad", iwad),
                Triple(name, "pad-txt", bytes),
                Triple("attract.sntc", "attract", attract),
            )),
            mapOf("00-iwad.wad" to iwad, name to bytes, "attract.sntc" to attract),
        )

    @Test fun padTxtLoadsIntoPadTxtAssets() {
        val result = loadWithPadTxt("pad-dwango5-map01.txt")
        assertTrue(result is PackLoader.Result.Ok, "$result")
        val loaded = (result as PackLoader.Result.Ok).loaded
        assertEquals(setOf("dwango5-map01"), loaded.padTxtAssets.keys)
        assertArrayEquals(txt, loaded.padTxtAssets.getValue("dwango5-map01"))
        assertEquals(1, loaded.manifest.padTxtFiles.size)
        assertEquals(PackRole.PAD_TXT, loaded.manifest.padTxtFiles.single().role)
    }

    @Test fun padTxtNamingFailsClosed() {
        assertTrue(loadWithPadTxt("dwango5-map01.txt") is PackLoader.Result.Err)
        assertTrue(loadWithPadTxt("pad-.txt") is PackLoader.Result.Err)
        assertTrue(loadWithPadTxt("pad-DWANGO5.txt") is PackLoader.Result.Err)
        assertTrue(loadWithPadTxt("pad-dwango5-map01.md") is PackLoader.Result.Err)
    }

    @Test fun padTxtHashMismatchFailsClosed() {
        // Manifest hash is over `txt`; pack bytes differ -> verify
        // rejects before the txt can be shown as the author's.
        val json = manifestJson(listOf(
            Triple("00-iwad.wad", "iwad", iwad),
            Triple("pad-dwango5-map01.txt", "pad-txt", txt),
            Triple("attract.sntc", "attract", attract),
        ))
        val result = PackLoader.load(json, mapOf(
            "00-iwad.wad" to iwad,
            "pad-dwango5-map01.txt" to "swapped txt\n".toByteArray(Charsets.UTF_8),
            "attract.sntc" to attract,
        ))
        assertTrue(result is PackLoader.Result.Err, "$result")
    }

    @Test fun packWithoutPadTxtUnaffected() {
        val json = manifestJson(listOf(
            Triple("00-iwad.wad", "iwad", iwad),
            Triple("attract.sntc", "attract", attract),
        ))
        val result = PackLoader.load(json, mapOf(
            "00-iwad.wad" to iwad, "attract.sntc" to attract))
        assertTrue(result is PackLoader.Result.Ok, "$result")
        assertTrue((result as PackLoader.Result.Ok).loaded.padTxtAssets.isEmpty())
    }
}
