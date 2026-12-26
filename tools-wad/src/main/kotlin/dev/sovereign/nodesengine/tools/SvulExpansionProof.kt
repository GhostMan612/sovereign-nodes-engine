package dev.sovereign.nodesengine.tools

import dev.sovereign.nodesengine.game.PackLoader
import dev.sovereign.nodesengine.game.PackManifest
import dev.sovereign.nodesengine.render.Camera
import dev.sovereign.nodesengine.render.FrameBuffer
import dev.sovereign.nodesengine.render.Renderer
import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.MapData
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.Sidedef
import dev.sovereign.nodesengine.wad.Surface
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.system.exitProcess

/**
 * In-engine proof for the SVUL expansion surfaces not covered by
 * [SvulProof] (lane05 set) or [SvulBoomProof] (ANIMATED/SWITCHES):
 * SVULDOOR, SVULSKY1 (as the F_SKY1 sky), SVULHUD1, SVULFL02/03,
 * obelisk frames C/D via the renderer's A-D tic cycling, and
 * frame-A rotations 1-8 via thing angle. Round 11 lane03.
 *
 * Both generated PWADs are hash-gated to the known original sets
 * (synthetic-shaped sets in tests bypass via [requireKnownHash]),
 * merged stub+lane05+expansion through the real baked-pack path
 * ([PackLoader], README merge order; no BYO/import/SAF), and
 * rendered in a synthetic proof room with the real [Renderer].
 * Presence is proven differentially (frame with vs without the
 * surface), never by palette-index guessing; the missing-texture
 * checker index must not appear in any frame. The sky leg is the
 * regression test for the SVULSKY1 fallback in Renderer.drawSky:
 * with no SKY1-SKY4 lump present (original-assets-only pack), an
 * F_SKY1 ceiling must resolve to SVULSKY1, not the checker.
 */
object SvulExpansionProof {
    const val LANE05_SHA256 =
        "f551b03daa84bfcb0e049329e9ca5adf535c99197bcec7d5215f767659b1cfdc"
    const val EXPANSION_SHA256 =
        "4d3619cbb04c9e9eca669123540fe5142ef780a82cbfd1301b01e95902b2178a"
    const val THING_TYPE = SvulProof.THING_TYPE

    data class Report(
        val surfaceSummary: List<String>,
        val eastHash: String,
        val doorDiffPixels: Int,
        val skyDiffPixels: Int,
        val hudDiffPixels: Int,
        val floorDiffPixels: Int,
        /** Pairwise diffs of tic 0/8/16/24 frames (frames A/B/C/D). */
        val frameCycleDiffs: List<Int>,
        /** Distinct rendered hashes over thing angles 0..315 step 45. */
        val rotationDistinctHashes: Int,
        val checkerPixels: Int,
    )

    sealed interface Result {
        data class Ok(val report: Report, val eastPng: ByteArray) : Result
        data class Err(val message: String) : Result
    }

    fun proof(
        lane05Bytes: ByteArray,
        expansionBytes: ByteArray,
        requireKnownHash: Boolean = true,
    ): Result {
        val lane05Sha = PackManifest.sha256Hex(lane05Bytes)
        val expansionSha = PackManifest.sha256Hex(expansionBytes)
        if (requireKnownHash && lane05Sha != LANE05_SHA256) {
            return Result.Err(
                "lane05 wad sha256 $lane05Sha != known original set $LANE05_SHA256")
        }
        if (requireKnownHash && expansionSha != EXPANSION_SHA256) {
            return Result.Err(
                "expansion wad sha256 $expansionSha != known original set $EXPANSION_SHA256")
        }
        val stub = stubIwad()
        val manifestJson = """
            {"pack":"svul-expansion-proof","map":"E1M1","skill":2,"seed":42,
             "attractTics":0,"attractFinalHash":"${"0".repeat(64)}",
             "files":[
               {"name":"00-stub.wad","role":"iwad",
                "sha256":"${PackManifest.sha256Hex(stub)}"},
               {"name":"01-svul.wad","role":"pwad","sha256":"$lane05Sha"},
               {"name":"02-svul-expansion.wad","role":"pwad",
                "sha256":"$expansionSha"}]}
        """.trimIndent()
        val loaded = when (val r = PackLoader.load(
            manifestJson,
            mapOf(
                "00-stub.wad" to stub,
                "01-svul.wad" to lane05Bytes,
                "02-svul-expansion.wad" to expansionBytes,
            ),
        )) {
            is PackLoader.Result.Err -> return Result.Err("pack load: ${r.message}")
            is PackLoader.Result.Ok -> r.loaded
        }
        val wad = loaded.wad
        val gfx = Graphics(wad)

        // Lump presence first: Graphics.sprite falls back to
        // rotation 0, so a dropped rotation lump would otherwise
        // render (as A0) and pass distinctness checks silently.
        val lumpNames = wad.lumps.map { it.name }.toSet()
        val requiredLumps = listOf(
            "SVULFL02", "SVULFL03", "SVULC0", "SVULD0",
        ) + (1..8).map { "SVULA$it" }
        for (required in requiredLumps) {
            if (required !in lumpNames) {
                return Result.Err("merged wad missing lump $required")
            }
        }
        // DOOR/SKY1/HUD1 are TEXTURE1 composites, not lumps.
        for (required in listOf("SVULDOOR", "SVULSKY1", "SVULHUD1")) {
            if (!gfx.hasTexture(required)) {
                return Result.Err("merged wad missing texture $required")
            }
        }

        // ---- decode leg: every expansion surface resolves ----
        val surfaces = LinkedHashMap<String, Surface>()
        surfaces["SVULDOOR"] = gfx.texture("SVULDOOR")
        surfaces["SVULSKY1"] = gfx.texture("SVULSKY1")
        surfaces["SVULHUD1"] = gfx.texture("SVULHUD1")
        surfaces["SVULFL02"] = gfx.flat("SVULFL02")
        surfaces["SVULFL03"] = gfx.flat("SVULFL03")
        for (frame in listOf('C', 'D')) {
            surfaces["SVUL${frame}0"] = gfx.sprite("SVUL", frame, 0)?.first
                ?: return Result.Err("sprite SVUL frame $frame rotation 0 did not resolve")
        }
        val rotations = (1..8).map { rot ->
            gfx.sprite("SVUL", 'A', rot)?.first
                ?: return Result.Err("sprite SVUL frame A rotation $rot did not resolve")
        }
        rotations.forEachIndexed { i, s -> surfaces["SVULA${i + 1}"] = s }

        val expectedDims = mapOf(
            "SVULDOOR" to (64 to 128), "SVULSKY1" to (256 to 128),
            "SVULHUD1" to (64 to 32), "SVULFL02" to (64 to 64),
            "SVULFL03" to (64 to 64), "SVULC0" to (48 to 72),
            "SVULD0" to (48 to 72),
        ) + (1..8).associate { "SVULA$it" to (48 to 72) }
        for ((name, surf) in surfaces) {
            val (w, h) = expectedDims.getValue(name)
            if (surf.width != w || surf.height != h) {
                return Result.Err("$name decoded ${surf.width}x${surf.height}, expected ${w}x$h")
            }
            if (usesReserved(surf)) {
                return Result.Err("$name uses reserved index 248/255")
            }
        }
        for (name in listOf("SVULDOOR", "SVULSKY1", "SVULHUD1", "SVULFL02", "SVULFL03")) {
            if (coverage(surfaces.getValue(name)) != 1.0) {
                return Result.Err("$name is not fully opaque")
            }
        }
        // Rotations must be genuinely distinct art, not aliases of A0.
        val rotationSurfaceHashes = rotations.map { surfaceHash(it) }.toSet()
        if (rotationSurfaceHashes.size != 8) {
            return Result.Err(
                "SVULA1-A8 surfaces not pairwise distinct: ${rotationSurfaceHashes.size}/8")
        }
        if (surfaceHash(surfaces.getValue("SVULC0")) ==
            surfaceHash(surfaces.getValue("SVULD0"))
        ) return Result.Err("SVULC0 and SVULD0 surfaces are identical")

        // ---- render leg: synthetic proof room ----
        val map = when (val r = MapLoader.load(wad, "E1M1")) {
            is MapResult.Err -> return Result.Err("proof map load: ${r.error}")
            is MapResult.Ok -> r.map
        }
        val frames = mutableListOf<FrameBuffer>()
        fun render(m: MapData, angle: Double, tic: Int = 0): FrameBuffer =
            Renderer.render(m, gfx, Camera(0.0, 0.0, angle), tic = tic)
                .also { frames += it }
        fun diff(a: FrameBuffer, b: FrameBuffer): Int =
            a.pixels.indices.count { a.pixels[it] != b.pixels[it] }

        // Side order in stub: 0 east door, 1 south wall, 2 west HUD,
        // 3 north wall. Floor SVULFL03, ceiling F_SKY1.
        val east = render(map, 0.0)
        if (east.sha256() != render(map, 0.0).sha256()) {
            return Result.Err("east render is not deterministic")
        }
        val noDoor = copyMap(map, sidedefs = map.sidedefs.mapIndexed { i, s ->
            if (i == 0) s.copy(middleTexture = "SVULWALL") else s
        })
        val doorDiff = diff(east, render(noDoor, 0.0))
        if (doorDiff == 0) return Result.Err("SVULDOOR drew no pixels in-engine")

        val noSky = copyMap(map, sectors = map.sectors.map {
            it.copy(ceilingFlat = "SVULFL02")
        })
        val skyDiff = diff(east, render(noSky, 0.0))
        if (skyDiff == 0) {
            return Result.Err("F_SKY1 ceiling drew no sky pixels in-engine")
        }

        val west = render(map, 180.0)
        val noHud = copyMap(map, sidedefs = map.sidedefs.mapIndexed { i, s ->
            if (i == 2) s.copy(middleTexture = "SVULWALL") else s
        })
        val hudDiff = diff(west, render(noHud, 180.0))
        if (hudDiff == 0) return Result.Err("SVULHUD1 drew no pixels in-engine")

        val noFloor = copyMap(map, sectors = map.sectors.map {
            it.copy(floorFlat = "SVULFL01")
        })
        val floorDiff = diff(east, render(noFloor, 0.0))
        if (floorDiff == 0) return Result.Err("SVULFL03 floor drew no pixels in-engine")

        // Frame cycling: ANIMATED_FRAMES SVUL=4, frame A+(tic/8)%4.
        val cycleFrames = listOf(0, 8, 16, 24).map { render(map, 0.0, tic = it) }
        val cycleDiffs = listOf(
            diff(cycleFrames[0], cycleFrames[1]),
            diff(cycleFrames[1], cycleFrames[2]),
            diff(cycleFrames[2], cycleFrames[3]),
            diff(cycleFrames[0], cycleFrames[3]),
        )
        if (cycleDiffs.any { it == 0 }) {
            return Result.Err("SVUL A-D frame cycling not pairwise distinct: $cycleDiffs")
        }
        if (render(map, 0.0, tic = 32).sha256() != cycleFrames[0].sha256()) {
            return Result.Err("SVUL frame cycle does not wrap to frame A at tic 32")
        }

        // Rotations: thing angle drives sprite rotation 1-8.
        val rotationHashes = (0 until 8).map { k ->
            val rotated = copyMap(map, things = map.things.map { t ->
                if (t.type == THING_TYPE) t.copy(angle = k * 45) else t
            })
            render(rotated, 0.0).sha256()
        }
        val rotationDistinct = rotationHashes.toSet().size
        if (rotationDistinct != 8) {
            return Result.Err(
                "SVUL rotations rendered $rotationDistinct/8 distinct frames")
        }

        val checker = frames.sumOf { fb ->
            fb.pixels.count { (it.toInt() and 0xFF) == 0xF8 }
        }
        if (checker != 0) {
            return Result.Err("missing-texture checker pixels in proof frames: $checker")
        }

        return Result.Ok(
            Report(
                surfaceSummary = surfaces.map { (name, surf) ->
                    "$name ${surf.width}x${surf.height} cov=${"%.3f".format(coverage(surf))}"
                },
                eastHash = east.sha256(),
                doorDiffPixels = doorDiff,
                skyDiffPixels = skyDiff,
                hudDiffPixels = hudDiff,
                floorDiffPixels = floorDiff,
                frameCycleDiffs = cycleDiffs,
                rotationDistinctHashes = rotationDistinct,
                checkerPixels = checker,
            ),
            FrameExport.toPng(east, gfx),
        )
    }

    private fun coverage(s: Surface): Double {
        var opaque = 0
        for (t in s.transparent) if (!t) opaque++
        return opaque.toDouble() / (s.width * s.height)
    }

    private fun usesReserved(s: Surface): Boolean {
        for (i in s.pixels.indices) {
            if (!s.transparent[i]) {
                val v = s.pixels[i].toInt() and 0xFF
                if (v == 248 || v == 255) return true
            }
        }
        return false
    }

    private fun surfaceHash(s: Surface): String =
        PackManifest.sha256Hex(s.pixels + s.transparent.map {
            if (it) 1.toByte() else 0.toByte()
        }.toByteArray())

    private fun copyMap(
        map: MapData,
        things: List<dev.sovereign.nodesengine.wad.Thing> = map.things,
        sidedefs: List<Sidedef> = map.sidedefs,
        sectors: List<dev.sovereign.nodesengine.wad.Sector> = map.sectors,
    ): MapData = MapData(
        map.name, things, map.linedefs, sidedefs, map.vertexes, map.segs,
        map.subsectors, map.nodes, sectors, map.rejectSize,
        map.blockmap, map.reject,
    )

    // ---- synthetic stub IWAD: proof room only, no SVUL data ----

    private fun le16(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF); out.write((v shr 8) and 0xFF)
    }
    private fun le32(out: ByteArrayOutputStream, v: Int) {
        repeat(4) { out.write((v shr (it * 8)) and 0xFF) }
    }
    private fun name8(out: ByteArrayOutputStream, name: String) {
        val b = ByteArray(8)
        name.toByteArray(Charsets.US_ASCII).copyInto(b)
        out.write(b)
    }
    private fun lump(build: ByteArrayOutputStream.() -> Unit): ByteArray {
        val out = ByteArrayOutputStream(); out.build(); return out.toByteArray()
    }

    /**
     * Room 256x256 ceiling 96 (low enough that the F_SKY1 ceiling
     * plane is actually in frame at eye height 41), floor SVULFL03
     * / ceiling F_SKY1; east wall
     * SVULDOOR, west wall SVULHUD1, north/south SVULWALL. Player at
     * origin facing east; obelisk thing 3113 at (96,0) angle 180.
     * No SKY1-SKY4 lump anywhere: the sky must come from SVULSKY1.
     */
    fun stubIwad(): ByteArray {
        val playpal = ByteArray(14 * 768) { (it % 768 / 3).toByte() }
        val colormap = ByteArray(34 * 256) { (it % 256).toByte() }
        val vertexes = listOf(-128 to 128, 128 to 128, 128 to -128, -128 to -128)
        val lines = listOf(
            intArrayOf(1, 2, 0), intArrayOf(2, 3, 1),
            intArrayOf(3, 0, 2), intArrayOf(0, 1, 3),
        )
        val sideTextures = listOf("SVULDOOR", "SVULWALL", "SVULHUD1", "SVULWALL")
        val things = listOf(
            intArrayOf(0, 0, 0, 1, 7),
            intArrayOf(96, 0, 180, THING_TYPE, 7),
        )
        val lumps = listOf(
            "PLAYPAL" to playpal,
            "COLORMAP" to colormap,
            "E1M1" to ByteArray(0),
            "THINGS" to lump { things.forEach { t -> t.forEach { le16(this, it) } } },
            "LINEDEFS" to lump {
                lines.forEach { l ->
                    le16(this, l[0]); le16(this, l[1]); le16(this, 0)
                    le16(this, 0); le16(this, 0); le16(this, l[2])
                    le16(this, 0xFFFF)
                }
            },
            "SIDEDEFS" to lump {
                sideTextures.forEach { tex ->
                    le16(this, 0); le16(this, 0)
                    name8(this, "-"); name8(this, "-"); name8(this, tex)
                    le16(this, 0)
                }
            },
            "VERTEXES" to lump {
                vertexes.forEach { le16(this, it.first); le16(this, it.second) }
            },
            "SEGS" to lump {
                lines.forEachIndexed { i, l ->
                    listOf(l[0], l[1], 0, i, 0, 0).forEach { le16(this, it) }
                }
            },
            "SSECTORS" to lump { le16(this, 4); le16(this, 0) },
            "NODES" to ByteArray(0),
            "SECTORS" to lump {
                le16(this, 0); le16(this, 96)
                name8(this, "SVULFL03"); name8(this, "F_SKY1")
                le16(this, 255); le16(this, 0); le16(this, 0)
            },
            "REJECT" to ByteArray(1),
            "BLOCKMAP" to lump {
                le16(this, -128); le16(this, -128); le16(this, 2); le16(this, 2)
            },
        )
        val out = ByteArrayOutputStream()
        out.write("IWAD".toByteArray(Charsets.US_ASCII))
        le32(out, lumps.size)
        le32(out, 12 + lumps.sumOf { it.second.size })
        val offsets = mutableListOf<Int>()
        var pos = 12
        for ((_, data) in lumps) { offsets += pos; out.write(data); pos += data.size }
        for ((i, pair) in lumps.withIndex()) {
            le32(out, offsets[i]); le32(out, pair.second.size)
            name8(out, pair.first)
        }
        return out.toByteArray()
    }
}

fun svulExpansionProofMain(args: Array<String>) {
    if (args.size < 4) {
        println(
            "usage: tools-wad svul-expansion-proof <svul-sample.wad> " +
                "<svul-expansion.wad> <out.png>")
        exitProcess(1)
    }
    when (val result = SvulExpansionProof.proof(
        File(args[1]).readBytes(), File(args[2]).readBytes())) {
        is SvulExpansionProof.Result.Err -> {
            println("ERROR: ${result.message}")
            exitProcess(1)
        }
        is SvulExpansionProof.Result.Ok -> {
            File(args[3]).writeBytes(result.eastPng)
            val r = result.report
            println("svul-expansion-proof PASS")
            r.surfaceSummary.forEach { println("  $it") }
            println("  east frame sha256=${r.eastHash}")
            println(
                "  doorDiff=${r.doorDiffPixels} skyDiff=${r.skyDiffPixels} " +
                    "hudDiff=${r.hudDiffPixels} floorDiff=${r.floorDiffPixels}")
            println("  frameCycleDiffs A-B/B-C/C-D/A-D=${r.frameCycleDiffs}")
            println("  rotationDistinct=${r.rotationDistinctHashes}/8")
            println("  checkerPixels=${r.checkerPixels}")
            println("wrote ${args[3]} (${result.eastPng.size} bytes, git-ignored proof PNG)")
        }
    }
}
