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

    private fun manifestJson(pack: String, files: List<Triple<String, String, ByteArray>>): String {
        val entries = files.joinToString(",") { (name, role, bytes) ->
            "{\"name\":\"$name\",\"role\":\"$role\"," +
                "\"sha256\":\"${PackManifest.sha256Hex(bytes)}\"}"
        }
        return "{\"pack\":\"$pack\",\"map\":\"E1M1\",\"skill\":2,\"seed\":42," +
            "\"attractTics\":0,\"attractFinalHash\":\"x\",\"files\":[$entries]}"
    }

    private fun manifest(pack: String, files: List<Triple<String, String, ByteArray>>): PackManifest {
        val json = manifestJson(pack, files)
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

    // ---- Round 4: baked catalog manifest + host screen ----

    private fun catalogJson(): String {
        val campaignJson = manifestJson("ultradoom-campaign",
            listOf(Triple("00-iwad.wad", "iwad", SyntheticMapWad.room())))
        val megaJson = manifestJson("baked-megawad", listOf(
            Triple("00-iwad.wad", "iwad", SyntheticMapWad.room()),
            Triple("01-pwad.wad", "pwad",
                SyntheticWad.build("PWAD", listOf("MEGAMARK" to byteArrayOf(9)))),
        ))
        return "{\"catalog\":\"megadoom\",\"version\":1,\"packs\":[" +
            "{\"id\":\"ultradoom-campaign\",\"title\":\"ULTRADOOM CAMPAIGN\"," +
            "\"manifest\":$campaignJson}," +
            "{\"id\":\"baked-megawad\",\"title\":\"BAKED MEGAWAD\"," +
            "\"manifest\":$megaJson}]}"
    }

    @Test fun `catalog manifest parses embedded pack manifests`() {
        val r = MegaDooMCatalogManifest.parse(catalogJson())
        assertTrue(r is MegaDooMCatalog.Result.Ok, "catalog: $r")
        val c = (r as MegaDooMCatalog.Result.Ok).catalog
        assertEquals(listOf("ultradoom-campaign", "baked-megawad"),
            c.packs.map { it.id })
        assertEquals("ultradoom-campaign", c.default.id)
        assertEquals(2, c.packs[1].wadCount)
        // Parsed catalog loads through the same hash gate.
        val (_, assets) = megawad()
        assertTrue(c.load("baked-megawad", assets) is PackLoader.Result.Err,
            "hashes in catalogJson differ from megawad() fixture: must fail")
    }

    @Test fun `catalog manifest fails closed on hostile shapes`() {
        val good = catalogJson()
        val bad = listOf(
            "{}",
            good.replace("\"megadoom\"", "\"other\""),
            good.replace("\"version\":1", "\"version\":2"),
            good.replace("\"version\":1,", ""),
            good.replace("\"packs\":", "\"entries\":"),
            // Hostile id: path, filename, URI.
            good.replace("\"id\":\"baked-megawad\"",
                "\"id\":\"../baked-megawad\""),
            good.replace("\"id\":\"baked-megawad\"",
                "\"id\":\"baked-megawad.wad\""),
            // Menu cannot lie: id != embedded manifest pack.
            good.replace("\"id\":\"baked-megawad\"",
                "\"id\":\"other-pack\""),
            // Duplicate entry id.
            good.replace("\"id\":\"baked-megawad\"",
                "\"id\":\"ultradoom-campaign\""),
            // Bad title (quote breaks shape; control char too).
            good.replace("BAKED MEGAWAD", "BAKED\\u0007MEGAWAD"),
            good.dropLast(3), // truncated
            "{\"catalog\":\"megadoom\",\"version\":1,\"packs\":[]}",
            "x".repeat(MegaDooM.MAX_CATALOG_BYTES + 1),
        )
        for (json in bad) {
            assertTrue(MegaDooMCatalogManifest.parse(json)
                is MegaDooMCatalog.Result.Err, "must reject: ${json.take(60)}")
        }
    }

    @Test fun `catalog manifest rejects ambiguous envelope shapes`() {
        val good = catalogJson()
        val bad = listOf(
            // Trailing/prefix data: the old regex scan ignored
            // both; the bake verifier's json.load rejects both.
            "$good garbage",
            "$good{}",
            "garbage $good",
            // Duplicate envelope keys: first-wins on device vs
            // last-wins at bake verify could boot a pack set
            // other than the one that was verified.
            good.replace("\"version\":1", "\"version\":1,\"version\":2"),
            good.replace("\"version\":1", "\"version\":2,\"version\":1"),
            good.replace("\"catalog\":\"megadoom\"",
                "\"catalog\":\"other\",\"catalog\":\"megadoom\""),
            good.dropLast(1) + ",\"packs\":[]}",
            good.replace("\"packs\":[", "\"packs\":[],\"packs\":["),
            good.replace("\"id\":\"baked-megawad\"",
                "\"id\":\"baked-megawad\",\"id\":\"other-pack\""),
            good.replace("\"title\":\"BAKED MEGAWAD\"",
                "\"title\":\"BAKED MEGAWAD\",\"title\":\"OTHER\""),
            good.replaceFirst("\"manifest\":",
                "\"manifest\":{},\"manifest\":"),
            // Duplicate envelope keys spelled with \u escapes:
            // JsonParser decodes "vers\u0069on" to "version"
            // (last-wins, as json.load), so an escaped twin is
            // the same duplicate — a plain-text counter that
            // only sees the unescaped spelling lets it through
            // (R13 reviewer minor, R15 fix). Either order, any
            // envelope key, hex digits either case.
            good.replace("\"version\":1",
                "\"vers\\u0069on\":2,\"version\":1"),
            good.replace("\"version\":1",
                "\"version\":1,\"vers\\u0069on\":1"),
            good.replace("\"catalog\":\"megadoom\"",
                "\"catalog\":\"other\",\"catalo\\u0067\":\"megadoom\""),
            good.replace("\"packs\":[",
                "\"packs\":[],\"pac\\u006Bs\":["),
            good.replace("\"id\":\"baked-megawad\"",
                "\"id\":\"baked-megawad\",\"\\u0069d\":\"other-pack\""),
            good.replace("\"title\":\"BAKED MEGAWAD\"",
                "\"title\":\"BAKED MEGAWAD\",\"tit\\u006Ce\":\"OTHER\""),
            good.replaceFirst("\"manifest\":",
                "\"manifes\\u0074\":{},\"manifest\":"),
            // Unknown keys, incl. BYO-flavoured path fields, are
            // never silently carried at either level.
            good.dropLast(1) + ",\"path\":\"/sdcard/x.wad\"}",
            good.replace("\"id\":\"baked-megawad\"",
                "\"id\":\"baked-megawad\",\"path\":\"/sdcard/x.wad\""),
            // Invalid JSON the regex scan tolerated.
            good.replace("\"version\":1,", "\"version\":1"),
            good.replaceFirst("{", "{,"),
        )
        for (json in bad) {
            assertTrue(MegaDooMCatalogManifest.parse(json)
                is MegaDooMCatalog.Result.Err, "must reject: ${json.take(60)}")
        }
    }

    @Test fun `catalog manifest accepts single unicode escaped envelope key`() {
        // One escaped spelling is ordinary JSON, identical to
        // the plain key for JsonParser and json.load alike;
        // only a second occurrence (any spelling) is the
        // ambiguous duplicate rejected above.
        val good = catalogJson()
        val escaped = good.replace("\"version\":1", "\"vers\\u0069on\":1")
            .replace("\"id\":\"baked-megawad\"", "\"\\u0069d\":\"baked-megawad\"")
        val r = MegaDooMCatalogManifest.parse(escaped)
        assertTrue(r is MegaDooMCatalog.Result.Ok, "escaped: $r")
        assertEquals(listOf("ultradoom-campaign", "baked-megawad"),
            (r as MegaDooMCatalog.Result.Ok).catalog.packs.map { it.id })
    }

    @Test fun `catalog manifest rejects nested duplicate and unknown keys`() {
        // Bake verifier rejects duplicate keys at EVERY level
        // (megadoom_catalog.py object_pairs_hook); the device
        // counter closed only envelope keys, so nested manifest/
        // file duplicates resolved last-wins on device. Now the
        // whole document is rescanned by decoded key set.
        val good = catalogJson()
        val bad = listOf(
            // Manifest-level duplicates, either order: last-wins
            // would boot a different pack/map/skill than verified.
            good.replaceFirst("\"pack\":\"ultradoom-campaign\"",
                "\"pack\":\"other-pack\",\"pack\":\"ultradoom-campaign\""),
            good.replaceFirst("\"pack\":\"ultradoom-campaign\"",
                "\"pack\":\"ultradoom-campaign\",\"pack\":\"other-pack\""),
            good.replaceFirst("\"map\":\"E1M1\"",
                "\"map\":\"E1M1\",\"map\":\"MAP01\""),
            good.replaceFirst("\"skill\":2", "\"skill\":2,\"skill\":5"),
            good.replaceFirst("\"files\":[", "\"files\":[],\"files\":["),
            // Escaped twins at nested levels collide decoded.
            good.replaceFirst("\"pack\":\"ultradoom-campaign\"",
                "\"pac\\u006B\":\"other-pack\",\"pack\":\"ultradoom-campaign\""),
            good.replaceFirst("\"attractTics\":0",
                "\"attractTics\":0,\"attract\\u0054ics\":9"),
            // File-entry duplicates: name/role/sha256, plain and
            // escaped -- a second sha256 is exactly the hash the
            // load gate would check, so ambiguity is fatal.
            good.replaceFirst("\"name\":\"00-iwad.wad\"",
                "\"name\":\"00-iwad.wad\",\"name\":\"01-pwad.wad\""),
            good.replaceFirst("\"role\":\"iwad\"",
                "\"role\":\"iwad\",\"role\":\"pwad\""),
            good.replaceFirst("\"sha256\":\"",
                "\"sha256\":\"${"0".repeat(64)}\",\"sha256\":\""),
            good.replaceFirst("\"sha256\":\"",
                "\"sha\\u003256\":\"${"0".repeat(64)}\",\"sha256\":\""),
            // Unknown keys nested: never silently carried, incl.
            // BYO-flavoured path fields at manifest/file level.
            good.replaceFirst("\"pack\":\"ultradoom-campaign\"",
                "\"pack\":\"ultradoom-campaign\",\"path\":\"/sdcard/x.wad\""),
            good.replaceFirst("\"name\":\"00-iwad.wad\"",
                "\"name\":\"00-iwad.wad\",\"path\":\"/sdcard/x.wad\""),
            // Missing nested keys reject too (exact key sets).
            good.replaceFirst("\"seed\":42,", ""),
            good.replaceFirst("\"sha256\":\"", "\"x\":\""),
        )
        for (json in bad) {
            assertTrue(MegaDooMCatalogManifest.parse(json)
                is MegaDooMCatalog.Result.Err, "must reject: ${json.take(80)}")
        }
    }

    @Test fun `catalog manifest key shaped string value is not a key`() {
        // A string VALUE containing key-shaped text is data, not
        // a duplicate: the old raw-text counter counted it and
        // rejected; the rescan skips values as values.
        val good = catalogJson()
        val tricky = good.replaceFirst("\"attractFinalHash\":\"x\"",
            "\"attractFinalHash\":\"\\\"version\\\":2,\\\"pack\\\":\\\"y\\\"\"")
        val r = MegaDooMCatalogManifest.parse(tricky)
        assertTrue(r is MegaDooMCatalog.Result.Ok, "tricky value: $r")
        // Single escaped nested key is ordinary JSON, still parses.
        val escaped = good.replaceFirst("\"pack\":\"baked-megawad\"",
            "\"pac\\u006B\":\"baked-megawad\"")
            .replaceFirst("\"name\":\"01-pwad.wad\"",
                "\"nam\\u0065\":\"01-pwad.wad\"")
        val r2 = MegaDooMCatalogManifest.parse(escaped)
        assertTrue(r2 is MegaDooMCatalog.Result.Ok, "escaped nested: $r2")
        // v1 file entry without role still parses (inference).
        val v1 = good.replaceFirst("\"role\":\"iwad\",", "")
        val r3 = MegaDooMCatalogManifest.parse(v1)
        assertTrue(r3 is MegaDooMCatalog.Result.Ok, "v1 no-role: $r3")
    }

    @Test fun `catalog manifest accepts pretty printed and reordered keys`() {
        val good = catalogJson()
        // Bake writes json.dump(indent=2): whitespace is not shape.
        val pretty = good.replace(",", ",\n  ")
        val r = MegaDooMCatalogManifest.parse(pretty)
        assertTrue(r is MegaDooMCatalog.Result.Ok, "pretty: $r")
        assertEquals(listOf("ultradoom-campaign", "baked-megawad"),
            (r as MegaDooMCatalog.Result.Ok).catalog.packs.map { it.id })
        // Key order is JSON, not bake order, at both levels.
        val campaignJson = manifestJson("ultradoom-campaign",
            listOf(Triple("00-iwad.wad", "iwad", SyntheticMapWad.room())))
        val reordered = "{\"version\":1,\"packs\":[{\"manifest\":" +
            "$campaignJson,\"title\":\"ULTRADOOM CAMPAIGN\"," +
            "\"id\":\"ultradoom-campaign\"}],\"catalog\":\"megadoom\"}"
        val r2 = MegaDooMCatalogManifest.parse(reordered)
        assertTrue(r2 is MegaDooMCatalog.Result.Ok, "reordered: $r2")
        assertEquals("ultradoom-campaign",
            (r2 as MegaDooMCatalog.Result.Ok).catalog.default.id)
    }

    @Test fun `screen model nav wrap active marker and events`() {
        val screen = MegaDooMScreen(catalog(), "ultradoom-campaign")
        assertEquals(listOf("* ULTRADOOM CAMPAIGN  E1M1  1 WAD",
            "  BAKED MEGAWAD  E1M1  2 WADS"), screen.rows())
        assertEquals(MegaDooMScreen.Event.AlreadyActive("ultradoom-campaign"),
            screen.onAction(MenuAction.CONFIRM))
        assertEquals(MegaDooMScreen.Event.None,
            screen.onAction(MenuAction.DOWN))
        assertEquals("baked-megawad", screen.focused.id)
        assertEquals(MegaDooMScreen.Event.Select("baked-megawad"),
            screen.onAction(MenuAction.CONFIRM))
        // Wrap both ways; BACK closes; other actions are inert.
        screen.onAction(MenuAction.DOWN)
        assertEquals("ultradoom-campaign", screen.focused.id)
        screen.onAction(MenuAction.UP)
        assertEquals("baked-megawad", screen.focused.id)
        assertEquals(MegaDooMScreen.Event.Close,
            screen.onAction(MenuAction.BACK))
        assertEquals(MegaDooMScreen.Event.None,
            screen.onAction(MenuAction.LEFT))
        screen.markActive("baked-megawad")
        assertEquals("* BAKED MEGAWAD  E1M1  2 WADS", screen.rows()[1])
        // Unknown active id is ignored, never adopted.
        screen.markActive("../escape")
        assertEquals("baked-megawad", screen.activeId)
    }

    @Test fun `screen window pages past seven rows and touch maps`() {
        val packs = (0 until 10).map { i ->
            val m = manifest("pack-$i",
                listOf(Triple("00-iwad.wad", "iwad", SyntheticMapWad.room())))
            BakedPack("pack-$i", "PACK $i", m)
        }
        val c = (MegaDooMCatalog.create(packs)
            as MegaDooMCatalog.Result.Ok).catalog
        val screen = MegaDooMScreen(c, "pack-0")
        assertEquals(MegaDooMScreen.PAGE_SIZE, screen.visibleRows().size)
        repeat(9) { screen.onAction(MenuAction.DOWN) }
        assertEquals("pack-9", screen.focused.id)
        assertEquals(3, screen.windowStart)
        assertEquals(6, screen.cursorInWindow)
        assertEquals("  PACK 9  E1M1  1 WAD", screen.visibleRows().last())
        // Touch on first visible row selects pack-3 (window-relative).
        assertEquals(MegaDooMScreen.Event.Select("pack-3"),
            screen.onTouchRow(0))
        assertEquals(MegaDooMScreen.Event.None, screen.onTouchRow(99))
        assertEquals(MegaDooMScreen.Event.None, screen.onTouchRow(-1))
    }

    @Test fun `shell megadoom flow select loaded failed and no catalog`() {
        val shell = GameStateMachine(FrontDoorConfig(
            flavor = BuildFlavor.PERSONAL, demo = true))
        shell.onAction(MenuAction.ANY_KEY) // splash -> title
        shell.onAction(MenuAction.ANY_KEY) // title -> menu
        assertEquals("MEGADOOM", shell.mainMenuItems[1])
        // No catalog baked: toast, stay on menu, no picker phase.
        shell.onAction(MenuAction.DOWN)
        shell.onAction(MenuAction.CONFIRM)
        assertEquals(GamePhase.MAIN_MENU, shell.phase)
        assertEquals("NO BAKED CATALOG", shell.toast)
        // Catalog installed: MEGADOOM opens the baked-pack screen.
        shell.megaDooMScreen = MegaDooMScreen(catalog(), "ultradoom-campaign")
        shell.onAction(MenuAction.CONFIRM)
        assertEquals(GamePhase.MEGADOOM_SELECT, shell.phase)
        shell.onAction(MenuAction.DOWN)
        shell.onAction(MenuAction.CONFIRM)
        assertEquals(listOf(ShellEvent.SelectBakedPack("baked-megawad")),
            shell.pollEvents())
        assertEquals(GamePhase.MEGADOOM_SELECT, shell.phase)
        // Host load failure: stay, toast, active pack unchanged.
        shell.onBakedPackFailed("hash mismatch: 01-pwad.wad")
        assertEquals(GamePhase.MEGADOOM_SELECT, shell.phase)
        assertEquals("HASH MISMATCH: 01-PWAD.WAD", shell.toast)
        assertEquals("ultradoom-campaign",
            shell.megaDooMScreen!!.activeId)
        // Host load success: skill select for the new pack.
        shell.onAction(MenuAction.CONFIRM)
        shell.pollEvents()
        shell.onBakedPackLoaded("baked-megawad")
        assertEquals(GamePhase.SKILL_SELECT, shell.phase)
        assertEquals("baked-megawad", shell.megaDooMScreen!!.activeId)
        // BACK from catalog screen returns to main menu (touch path).
        shell.onAction(MenuAction.BACK) // skill -> main menu (menuNav)
        shell.onTouchTap(160, MenuGeometry.rowY(1) + 4) // MEGADOOM row
        assertEquals(GamePhase.MEGADOOM_SELECT, shell.phase)
        // Touch first visible row = active pack -> skill select.
        assertTrue(shell.onTouchTap(160, MenuGeometry.rowY(1) + 4))
        assertEquals(GamePhase.SKILL_SELECT, shell.phase)
    }
}
