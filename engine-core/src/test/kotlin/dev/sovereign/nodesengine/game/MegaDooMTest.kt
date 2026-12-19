package dev.sovereign.nodesengine.game

import dev.sovereign.nodesengine.render.SyntheticMapWad
import dev.sovereign.nodesengine.wad.SyntheticWad
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * MegaDooM loader = baked-pack selection only (Glenn 15 Dec 2026,
 * BYO knocked out). Synthetic packs only, no payload: selection
 * resolves catalog ids, everything else fails closed, and load
 * goes through PackLoader's exact-set/hash verification.
 */
class MegaDooMTest {

    private fun manifest(pack: String, files: List<Triple<String, String, ByteArray>>): PackManifest {
        val entries = files.joinToString(",") { (name, role, bytes) ->
            "{\"name\":\"$name\",\"role\":\"$role\"," +
                "\"sha256\":\"${PackManifest.sha256Hex(bytes)}\"}"
        }
        val json = "{\"pack\":\"$pack\",\"map\":\"E1M1\",\"skill\":2,\"seed\":42," +
            "\"attractTics\":0,\"attractFinalHash\":\"x\",\"files\":[$entries]}"
        val r = PackManifest.parse(json)
        assertTrue(r is PackManifest.Result.Ok, "manifest parse: $r")
        return (r as PackManifest.Result.Ok).manifest
    }

    /** Campaign-shaped entry: single baked IWAD. */
    private fun campaign(): Pair<BakedPack, Map<String, ByteArray>> {
        val iwad = SyntheticMapWad.room()
        val m = manifest("ultradoom-campaign", listOf(Triple("00-iwad.wad", "iwad", iwad)))
        return BakedPack("ultradoom-campaign", "ULTRADOOM CAMPAIGN", m) to
            mapOf("00-iwad.wad" to iwad)
    }

    /** Megawad-shaped entry: IWAD + PWAD layering a marker lump. */
    private fun megawad(): Pair<BakedPack, Map<String, ByteArray>> {
        val iwad = SyntheticMapWad.room()
        val pwad = SyntheticWad.build("PWAD", listOf("MEGAMARK" to byteArrayOf(9, 9, 9)))
        val m = manifest("baked-megawad", listOf(
            Triple("00-iwad.wad", "iwad", iwad),
            Triple("01-pwad.wad", "pwad", pwad),
        ))
        return BakedPack("baked-megawad", "BAKED MEGAWAD", m) to
            mapOf("00-iwad.wad" to iwad, "01-pwad.wad" to pwad)
    }

    private fun catalog(): MegaDooMCatalog {
        val r = MegaDooMCatalog.create(listOf(campaign().first, megawad().first))
        assertTrue(r is MegaDooMCatalog.Result.Ok, "catalog: $r")
        return (r as MegaDooMCatalog.Result.Ok).catalog
    }

    @Test fun `catalog lists baked packs and defaults to first`() {
        val c = catalog()
        assertEquals("ultradoom-campaign", c.default.id)
        assertEquals(
            listOf("ULTRADOOM CAMPAIGN  E1M1  1 WAD", "BAKED MEGAWAD  E1M1  2 WADS"),
            c.menuRows())
    }

    @Test fun `select resolves only baked catalog ids`() {
        val c = catalog()
        val ok = c.select("baked-megawad")
        assertTrue(ok is MegaDooMCatalog.SelectResult.Ok)
        assertEquals(2, (ok as MegaDooMCatalog.SelectResult.Ok).pack.wadCount)
        // Unknown id: fail closed, no fallback of any kind.
        assertTrue(c.select("not-baked") is MegaDooMCatalog.SelectResult.Err)
    }

    @Test fun `selection id can never name a file path or uri`() {
        val c = catalog()
        for (bad in listOf(
            "../baked-megawad", "baked-megawad.wad", "/sdcard/x.wad",
            "content://com.android.externalstorage/x", "", "Baked-Megawad",
            "baked megawad", "baked_megawad", "-baked", "a".repeat(65),
        )) {
            assertTrue(c.select(bad) is MegaDooMCatalog.SelectResult.Err, "id '$bad'")
            assertTrue(c.load(bad, emptyMap()) is PackLoader.Result.Err, "load '$bad'")
        }
    }

    @Test fun `load runs baked pack through packloader verification`() {
        val c = catalog()
        val (_, assets) = megawad()
        val r = c.load("baked-megawad", assets)
        assertTrue(r is PackLoader.Result.Ok, "load: $r")
        val loaded = (r as PackLoader.Result.Ok).loaded
        assertEquals("baked-megawad", loaded.manifest.pack)
        assertEquals(2, loaded.lumpCounts.size)
        // PWAD layer is in the merge (later-wins path).
        assertTrue(loaded.wad.lump("MEGAMARK") != null)
    }

    @Test fun `load fails closed on unlisted or altered baked assets`() {
        val c = catalog()
        val (_, assets) = megawad()
        // Extra unlisted file (stale bake / smuggled WAD): rejected.
        val extra = assets + ("02-smuggled.wad" to SyntheticMapWad.room())
        assertTrue(c.load("baked-megawad", extra) is PackLoader.Result.Err)
        // Missing baked file: rejected, never a picker.
        assertTrue(c.load("baked-megawad", assets - "01-pwad.wad")
            is PackLoader.Result.Err)
        // Hash-altered baked file: rejected.
        val altered = assets.toMutableMap()
        altered["01-pwad.wad"] = altered.getValue("01-pwad.wad").copyOf()
            .also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() }
        assertTrue(c.load("baked-megawad", altered) is PackLoader.Result.Err)
    }

    @Test fun `catalog construction rejects empty duplicate and mismatched`() {
        assertTrue(MegaDooMCatalog.create(emptyList())
            is MegaDooMCatalog.Result.Err)
        val (a, _) = campaign()
        assertTrue(MegaDooMCatalog.create(listOf(a, a))
            is MegaDooMCatalog.Result.Err)
        // Catalog id must equal manifest pack: menu cannot lie.
        val lying = a.copy(id = "other-pack")
        assertTrue(MegaDooMCatalog.create(listOf(lying))
            is MegaDooMCatalog.Result.Err)
        // Non-slug id at bake/catalog time: rejected.
        val badId = megawad().first.copy(id = "../escape")
        assertTrue(MegaDooMCatalog.create(listOf(badId))
            is MegaDooMCatalog.Result.Err)
        // Blank title: rejected.
        assertTrue(MegaDooMCatalog.create(listOf(a.copy(title = " ")))
            is MegaDooMCatalog.Result.Err)
    }
}
