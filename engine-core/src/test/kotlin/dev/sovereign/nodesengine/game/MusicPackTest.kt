package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.render.SyntheticMapWad
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.sim.TicStream
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Baked music role (round-2 dual deck): manifest validation +
 *  musicAssets surfacing. Synthetic bytes only, no OGG payload. */
class MusicPackTest {
    private fun manifestJson(
        files: List<Triple<String, String, ByteArray>>,
    ): String {
        val entries = files.joinToString(",") { (name, role, bytes) ->
            "{\"name\":\"$name\",\"role\":\"$role\"," +
                "\"sha256\":\"${PackManifest.sha256Hex(bytes)}\"}"
        }
        return "{\"pack\":\"test-music\",\"map\":\"E1M1\",\"skill\":2," +
            "\"seed\":42,\"attractTics\":1,\"attractFinalHash\":\"x\"," +
            "\"files\":[$entries]}"
    }

    private val iwad = SyntheticMapWad.room()
    private val attract = TicStream.encode(42, listOf(TicCmd.EMPTY), skill = 2)
    private val ogg = ByteArray(64) { it.toByte() }

    @Test fun musicRoleLoadsIntoMusicAssets() {
        val json = manifestJson(listOf(
            Triple("00-iwad.wad", "iwad", iwad),
            Triple("music-d_psx01.ogg", "music", ogg),
            Triple("music-d_psx02.ogg", "music", ogg),
            Triple("attract.sntc", "attract", attract),
        ))
        val result = PackLoader.load(json, mapOf(
            "00-iwad.wad" to iwad,
            "music-d_psx01.ogg" to ogg,
            "music-d_psx02.ogg" to ogg,
            "attract.sntc" to attract,
        ))
        assertTrue(result is PackLoader.Result.Ok, "$result")
        val loaded = (result as PackLoader.Result.Ok).loaded
        assertEquals(setOf("D_PSX01", "D_PSX02"), loaded.musicAssets.keys)
        assertEquals(2, loaded.manifest.musicFiles.size)
    }

    @Test fun musicNamingFailsClosed() {
        fun load(name: String) = PackLoader.load(
            manifestJson(listOf(
                Triple("00-iwad.wad", "iwad", iwad),
                Triple(name, "music", ogg),
                Triple("attract.sntc", "attract", attract),
            )),
            mapOf("00-iwad.wad" to iwad, name to ogg, "attract.sntc" to attract),
        )
        assertTrue(load("d_psx01.ogg") is PackLoader.Result.Err)
        assertTrue(load("music-d_psx01.mp3") is PackLoader.Result.Err)
        assertTrue(load("music-.ogg") is PackLoader.Result.Err)
    }

    @Test fun duplicateMusicLumpFailsClosed() {
        val json = manifestJson(listOf(
            Triple("00-iwad.wad", "iwad", iwad),
            Triple("music-d_psx01.ogg", "music", ogg),
            Triple("music-D_PSX01.ogg", "music", ogg),
            Triple("attract.sntc", "attract", attract),
        ))
        val result = PackLoader.load(json, mapOf(
            "00-iwad.wad" to iwad,
            "music-d_psx01.ogg" to ogg,
            "music-D_PSX01.ogg" to ogg,
            "attract.sntc" to attract,
        ))
        assertTrue(result is PackLoader.Result.Err, "$result")
    }

    @Test fun fullCatalogFitsPackCap() {
        // 37 Hodges tracks + iwad + attract must fit MAX_PACK_FILES.
        val files = mutableListOf(Triple("00-iwad.wad", "iwad", iwad))
        val assets = mutableMapOf("00-iwad.wad" to iwad)
        for (i in 1..37) {
            val name = "music-d_psx%02d.ogg".format(i)
            files += Triple(name, "music", ogg)
            assets[name] = ogg
        }
        files += Triple("attract.sntc", "attract", attract)
        assets["attract.sntc"] = attract
        val result = PackLoader.load(manifestJson(files), assets)
        assertTrue(result is PackLoader.Result.Ok, "$result")
        assertEquals(37,
            (result as PackLoader.Result.Ok).loaded.musicAssets.size)
    }
}
