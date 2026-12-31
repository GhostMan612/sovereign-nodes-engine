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
import dev.sovereign.nodesengine.wad.Surface
import dev.sovereign.nodesengine.wad.WadKind
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.system.exitProcess

/**
 * In-engine proof for the original SVUL asset set (Round2 lane09).
 *
 * The generator stays the source of truth
 * (docs/phase01/swarm-2026-12-18/lane05-assets/generate_assets.py);
 * its .wad/PNG output is git-ignored (`*.wad`, `out/`) and never
 * committed. This harness closes lane05's open gap ("not rendered
 * in-engine"): it takes the generated PWAD, fail-closed on its
 * known sha256 so only the original set is accepted, merges it
 * over a synthetic stub IWAD through the real baked-pack path
 * ([PackLoader] manifest + later-wins merge — the same loader the
 * personal pack uses, no BYO/import/SAF anywhere), then renders a
 * synthetic proof room with the real [Renderer]:
 * SVULWALL east wall, SVULGRT1 masked divider, SVULFL01
 * floor/ceiling, SVULSW01 west wall, and the SVUL obelisk sprite
 * (thing [THING_TYPE]) standing east of the grate.
 *
 * Sprite/grate presence is proven differentially (frame with vs
 * without the thing / masked texture), not by palette-index
 * guessing, and the missing-texture checker index must not appear.
 * The stub IWAD carries its own PNAMES/TEXTURE1 (WALLTEX) so the
 * merged-namespace law is exercised: SVUL's TEXTURE1 must not
 * orphan the stub texture, and SVUL PLAYPAL (later lump) must win.
 */
object SvulProof {
    /** Node-obelisk decoration. Sovereign range 3100-3199:
     *  3101-3109 taken, 3110-3112 proposed ArenaPad; 3113 is the
     *  next free slot. Renderer-only registration; the simulator
     *  treats unknown types as non-solid (radius 0). */
    const val THING_TYPE = 3113

    /** sha256 of the deterministic generator output
     *  (svul-sample.wad, 41,802 B). Regenerate + update this
     *  constant in the same change if the art ever changes. */
    const val EXPECTED_SHA256 =
        "f551b03daa84bfcb0e049329e9ca5adf535c99197bcec7d5215f767659b1cfdc"

    val EXPECTED_LUMPS = listOf(
        "PLAYPAL", "COLORMAP", "PNAMES", "TEXTURE1",
        "P_START", "SVULP001", "SVULP002", "SVULP003", "P_END",
        "F_START", "SVULFL01", "F_END",
        "S_START", "SVULA0", "SVULB0", "S_END",
    )

    data class Report(
        val wadSha256: String,
        val eastHash: String,
        val westHash: String,
        val eastDistinctIndices: Int,
        val westDistinctIndices: Int,
        val checkerPixels: Int,
        /** East-frame pixels that change when the sprite thing is removed. */
        val spriteDiffPixels: Int,
        /** East-frame pixels that change when the grate is removed. */
        val grateDiffPixels: Int,
        val surfaceSummary: List<String>,
    )

    sealed interface Result {
        data class Ok(val report: Report, val eastPng: ByteArray) : Result
        data class Err(val message: String) : Result
    }

    fun proof(pwadBytes: ByteArray, requireKnownHash: Boolean = true): Result {
        val sha = PackManifest.sha256Hex(pwadBytes)
        if (requireKnownHash && sha != EXPECTED_SHA256) {
            return Result.Err(
                "SVUL wad sha256 $sha != known original set $EXPECTED_SHA256 " +
                    "(regenerate with lane05 generate_assets.py; if the art " +
                    "changed on purpose, update EXPECTED_SHA256 with it)"
            )
        }
        val pwad = when (val r = WadParser.parse(pwadBytes)) {
            is WadResult.Err -> return Result.Err("SVUL wad parse error: ${r.error}")
            is WadResult.Ok -> r.wad
        }
        if (pwad.kind != WadKind.PWAD) {
            return Result.Err("SVUL wad magic is ${pwad.kind}, expected PWAD")
        }
        val names = pwad.lumps.map { it.name }
        if (requireKnownHash && names != EXPECTED_LUMPS) {
            return Result.Err("SVUL lump sequence $names != $EXPECTED_LUMPS")
        }
        for (required in EXPECTED_LUMPS) {
            if (required !in names) return Result.Err("SVUL wad missing lump $required")
        }

        // Real baked-pack path: stub IWAD first, SVUL PWAD later-wins.
        val stub = stubIwad()
        val manifestJson = """
            {"pack":"svul-proof","map":"E1M1","skill":2,"seed":42,
             "attractTics":0,"attractFinalHash":"${"0".repeat(64)}",
             "files":[
               {"name":"00-stub.wad","role":"iwad",
                "sha256":"${PackManifest.sha256Hex(stub)}"},
               {"name":"01-svul.wad","role":"pwad","sha256":"$sha"}]}
        """.trimIndent()
        val loaded = when (val r = PackLoader.load(
            manifestJson,
            mapOf("00-stub.wad" to stub, "01-svul.wad" to pwadBytes),
        )) {
            is PackLoader.Result.Err -> return Result.Err("pack load: ${r.message}")
            is PackLoader.Result.Ok -> r.loaded
        }
        val wad = loaded.wad
        val gfx = Graphics(wad)
        if (gfx.palettes.size != 14) {
            return Result.Err("merged PLAYPAL palettes=${gfx.palettes.size}, expected 14")
        }
        if (gfx.colormaps.size != 34) {
            return Result.Err("merged COLORMAP maps=${gfx.colormaps.size}, expected 34")
        }
        // Later lump wins: SVUL palette index 248 is reserved magenta;
        // the stub palette is grayscale, so magenta proves SVUL won.
        val pal = gfx.palette
        if (pal.red(248) != 255 || pal.green(248) != 0 || pal.blue(248) != 255) {
            return Result.Err("SVUL PLAYPAL did not win the merge at index 248")
        }
        // Merged namespace: stub WALLTEX survives SVUL's TEXTURE1.
        val stubTex = gfx.texture("WALLTEX")
        if (stubTex.width != 64 || stubTex.height != 64 ||
            coverage(stubTex) != 1.0 || stubTex.pixel(0, 0) != 77
        ) {
            return Result.Err("stub WALLTEX orphaned by SVUL TEXTURE1 merge")
        }

        val surfaces = LinkedHashMap<String, Surface>()
        surfaces["SVULWALL"] = gfx.texture("SVULWALL")
        surfaces["SVULGRT1"] = gfx.texture("SVULGRT1")
        surfaces["SVULSW01"] = gfx.texture("SVULSW01")
        surfaces["SVULFL01"] = gfx.flat("SVULFL01")
        val spriteA = gfx.sprite("SVUL", 'A', 0)?.first
            ?: return Result.Err("sprite SVUL frame A rotation 0 did not resolve")
        val spriteB = gfx.sprite("SVUL", 'B', 0)?.first
            ?: return Result.Err("sprite SVUL frame B rotation 0 did not resolve")
        surfaces["SVULA0"] = spriteA
        surfaces["SVULB0"] = spriteB

        val expectedDims = mapOf(
            "SVULWALL" to (128 to 128), "SVULGRT1" to (64 to 128),
            "SVULSW01" to (64 to 128), "SVULFL01" to (64 to 64),
            "SVULA0" to (48 to 72), "SVULB0" to (48 to 72),
        )
        for ((name, surf) in surfaces) {
            val (w, h) = expectedDims.getValue(name)
            if (surf.width != w || surf.height != h) {
                return Result.Err("$name decoded ${surf.width}x${surf.height}, expected ${w}x$h")
            }
            if (usesReserved(surf)) {
                return Result.Err("$name uses reserved index 248/255")
            }
        }
        if (coverage(surfaces.getValue("SVULWALL")) != 1.0 ||
            coverage(surfaces.getValue("SVULSW01")) != 1.0 ||
            coverage(surfaces.getValue("SVULFL01")) != 1.0
        ) return Result.Err("opaque SVUL surface has transparent texels")
        val grateCov = coverage(surfaces.getValue("SVULGRT1"))
        if (grateCov !in 0.10..0.40) {
            return Result.Err("SVULGRT1 coverage $grateCov outside masked-grate band")
        }
        if (spriteA.leftOffset != 24 || spriteA.topOffset != 72) {
            return Result.Err(
                "SVULA0 offsets ${spriteA.leftOffset}/${spriteA.topOffset}, expected 24/72"
            )
        }

        val map = when (val r = MapLoader.load(wad, "E1M1")) {
            is MapResult.Err -> return Result.Err("proof map load: ${r.error}")
            is MapResult.Ok -> r.map
        }
        val east = Renderer.render(map, gfx, Camera(0.0, 0.0, 0.0))
        val eastAgain = Renderer.render(map, gfx, Camera(0.0, 0.0, 0.0))
        if (east.sha256() != eastAgain.sha256()) {
            return Result.Err("east render is not deterministic")
        }
        val west = Renderer.render(map, gfx, Camera(0.0, 0.0, 180.0))

        // Differential presence proofs.
        val noSprite = copyMap(map, things = map.things.filter { it.type != THING_TYPE })
        val spriteDiff = diffPixels(
            east, Renderer.render(noSprite, gfx, Camera(0.0, 0.0, 0.0)))
        if (spriteDiff == 0) {
            return Result.Err("SVUL sprite thing $THING_TYPE drew no pixels in-engine")
        }
        val noGrate = copyMap(map, sidedefs = map.sidedefs.map { side ->
            if (side.middleTexture == "SVULGRT1") {
                side.copy(middleTexture = "-")
            } else side
        })
        val grateDiff = diffPixels(
            east, Renderer.render(noGrate, gfx, Camera(0.0, 0.0, 0.0)))
        if (grateDiff == 0) {
            return Result.Err("SVULGRT1 masked divider drew no pixels in-engine")
        }

        val checker = countIndex(east, 0xF8) + countIndex(west, 0xF8)
        if (checker != 0) {
            return Result.Err("missing-texture checker pixels in proof frames: $checker")
        }
        val eastDistinct = distinctIndices(east)
        val westDistinct = distinctIndices(west)
        if (eastDistinct < 12 || westDistinct < 8) {
            return Result.Err(
                "proof frames too flat: east $eastDistinct / west $westDistinct indices"
            )
        }

        val report = Report(
            wadSha256 = sha,
            eastHash = east.sha256(),
            westHash = west.sha256(),
            eastDistinctIndices = eastDistinct,
            westDistinctIndices = westDistinct,
            checkerPixels = checker,
            spriteDiffPixels = spriteDiff,
            grateDiffPixels = grateDiff,
            surfaceSummary = surfaces.map { (name, surf) ->
                "$name ${surf.width}x${surf.height} cov=${"%.3f".format(coverage(surf))}"
            },
        )
        return Result.Ok(report, FrameExport.toPng(east, gfx))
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

    private fun countIndex(fb: FrameBuffer, index: Int): Int =
        fb.pixels.count { (it.toInt() and 0xFF) == index }

    private fun distinctIndices(fb: FrameBuffer): Int =
        fb.pixels.map { it.toInt() and 0xFF }.toSet().size

    private fun diffPixels(a: FrameBuffer, b: FrameBuffer): Int {
        var diff = 0
        for (i in a.pixels.indices) if (a.pixels[i] != b.pixels[i]) diff++
        return diff
    }

    private fun copyMap(
        map: MapData,
        things: List<dev.sovereign.nodesengine.wad.Thing> = map.things,
        sidedefs: List<dev.sovereign.nodesengine.wad.Sidedef> = map.sidedefs,
    ): MapData = MapData(
        map.name, things, map.linedefs, sidedefs, map.vertexes, map.segs,
        map.subsectors, map.nodes, map.sectors, map.rejectSize,
        map.blockmap, map.reject,
    )

    // ---- synthetic stub IWAD: proof room + WALLTEX, no SVUL data ----

    private fun le16(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF); out.write((v shr 8) and 0xFF)
    }
    private fun le32(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF); out.write((v shr 8) and 0xFF)
        out.write((v shr 16) and 0xFF); out.write((v shr 24) and 0xFF)
    }
    private fun name8(out: ByteArrayOutputStream, name: String) {
        val b = ByteArray(8)
        name.toByteArray(Charsets.US_ASCII).copyInto(b)
        out.write(b)
    }
    private fun lump(build: ByteArrayOutputStream.() -> Unit): ByteArray {
        val out = ByteArrayOutputStream(); out.build(); return out.toByteArray()
    }

    private fun picture(
        width: Int, height: Int, left: Int, top: Int, pixel: (Int, Int) -> Int?,
    ): ByteArray {
        val columns = (0 until width).map { x ->
            val out = ByteArrayOutputStream()
            var y = 0
            while (y < height) {
                if (pixel(x, y) == null) { y++; continue }
                val start = y
                val run = mutableListOf<Int>()
                while (y < height && pixel(x, y) != null && run.size < 254) {
                    run += pixel(x, y)!!; y++
                }
                out.write(start); out.write(run.size); out.write(0)
                run.forEach { out.write(it) }
                out.write(0)
            }
            out.write(0xFF)
            out.toByteArray()
        }
        return lump {
            le16(this, width); le16(this, height); le16(this, left); le16(this, top)
            var offset = 8 + width * 4
            for (col in columns) { le32(this, offset); offset += col.size }
            columns.forEach { write(it) }
        }
    }

    private fun buildWad(kind: String, lumps: List<Pair<String, ByteArray>>): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(kind.toByteArray(Charsets.US_ASCII))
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

    /**
     * West room x[-128,128], east room x[128,384], both floor 0 /
     * ceiling 128, SVULFL01 floor+ceiling. Divider x=128 is a
     * two-sided masked SVULGRT1; east wall SVULWALL, west wall
     * SVULSW01. Player start at origin facing east; obelisk thing
     * at (256,0). Geometry mirrors the SyntheticMapWad step fixture
     * (hand-designed, no commercial data).
     */
    fun stubIwad(): ByteArray {
        val playpal = ByteArray(14 * 768) { (it % 768 / 3).toByte() }
        val colormap = ByteArray(34 * 256) { (it % 256).toByte() }
        val pnames = lump { le32(this, 1); name8(this, "STUBP") }
        val texture1 = lump {
            le32(this, 1); le32(this, 8)
            name8(this, "WALLTEX"); le32(this, 0); le16(this, 64); le16(this, 64)
            le32(this, 0); le16(this, 1)
            le16(this, 0); le16(this, 0); le16(this, 0); le16(this, 0); le16(this, 0)
        }

        val vertexes = listOf(
            -128 to 128, 128 to 128, 384 to 128, 384 to -128, 128 to -128, -128 to -128,
        )
        // v1, v2, side0, side1 (-1 = one-sided)
        val lines = listOf(
            intArrayOf(1, 4, 0, 1),   // divider, dir south, side0=west
            intArrayOf(4, 5, 2, -1),  // west south
            intArrayOf(5, 0, 3, -1),  // west wall (SVULSW01)
            intArrayOf(0, 1, 4, -1),  // west north
            intArrayOf(2, 3, 5, -1),  // east wall (SVULWALL)
            intArrayOf(3, 4, 6, -1),  // east south
            intArrayOf(1, 2, 7, -1),  // east north
        )
        // middle texture, sector
        val sides = listOf(
            "SVULGRT1" to 0, "SVULGRT1" to 1,
            "SVULWALL" to 0, "SVULSW01" to 0, "SVULWALL" to 0,
            "SVULWALL" to 1, "SVULWALL" to 1, "SVULWALL" to 1,
        )
        val segs = listOf(
            intArrayOf(1, 4, 0, 0, 0, 0), intArrayOf(4, 5, 0, 1, 0, 0),
            intArrayOf(5, 0, 0, 2, 0, 0), intArrayOf(0, 1, 0, 3, 0, 0),
            intArrayOf(4, 1, 0, 0, 1, 0), intArrayOf(2, 3, 0, 4, 0, 0),
            intArrayOf(3, 4, 0, 5, 0, 0), intArrayOf(1, 2, 0, 6, 0, 0),
        )
        val nodes = listOf(
            intArrayOf(
                128, -128, 0, 256,
                128, -128, 128, 384,
                128, -128, -128, 128,
                0x8001, 0x8000,
            )
        )
        val things = listOf(
            intArrayOf(0, 0, 0, 1, 7),
            intArrayOf(256, 0, 180, THING_TYPE, 7),
        )

        return buildWad("IWAD", listOf(
            "PLAYPAL" to playpal,
            "COLORMAP" to colormap,
            "PNAMES" to pnames,
            "TEXTURE1" to texture1,
            "STUBP" to picture(64, 64, 0, 0) { _, _ -> 77 },
            "E1M1" to ByteArray(0),
            "THINGS" to lump { things.forEach { t -> t.forEach { le16(this, it) } } },
            "LINEDEFS" to lump {
                lines.forEachIndexed { _, l ->
                    le16(this, l[0]); le16(this, l[1]); le16(this, 0)
                    le16(this, 0); le16(this, 0); le16(this, l[2])
                    le16(this, if (l[3] < 0) 0xFFFF else l[3])
                }
            },
            "SIDEDEFS" to lump {
                sides.forEach { (middle, sector) ->
                    le16(this, 0); le16(this, 0)
                    name8(this, "-"); name8(this, "-"); name8(this, middle)
                    le16(this, sector)
                }
            },
            "VERTEXES" to lump {
                vertexes.forEach { le16(this, it.first); le16(this, it.second) }
            },
            "SEGS" to lump { segs.forEach { s -> s.forEach { le16(this, it) } } },
            "SSECTORS" to lump {
                le16(this, 4); le16(this, 0); le16(this, 4); le16(this, 4)
            },
            "NODES" to lump { nodes.forEach { n -> n.forEach { le16(this, it) } } },
            "SECTORS" to lump {
                repeat(2) {
                    le16(this, 0); le16(this, 128)
                    name8(this, "SVULFL01"); name8(this, "SVULFL01")
                    le16(this, 255); le16(this, 0); le16(this, 0)
                }
            },
            "REJECT" to ByteArray(1),
            "BLOCKMAP" to lump {
                le16(this, -128); le16(this, -128); le16(this, 2); le16(this, 2)
            },
        ))
    }
}

fun svulProofMain(args: Array<String>) {
    if (args.size < 3) {
        println("usage: tools-wad svul-proof <generated-svul.wad> <out.png>")
        exitProcess(1)
    }
    when (val result = SvulProof.proof(File(args[1]).readBytes())) {
        is SvulProof.Result.Err -> {
            println("ERROR: ${result.message}")
            exitProcess(1)
        }
        is SvulProof.Result.Ok -> {
            File(args[2]).writeBytes(result.eastPng)
            val r = result.report
            println("svul-proof PASS wadSha256=${r.wadSha256}")
            r.surfaceSummary.forEach { println("  $it") }
            println("  east frame sha256=${r.eastHash} distinct=${r.eastDistinctIndices}")
            println("  west frame sha256=${r.westHash} distinct=${r.westDistinctIndices}")
            println(
                "  checkerPixels=${r.checkerPixels} spriteDiff=${r.spriteDiffPixels} " +
                    "grateDiff=${r.grateDiffPixels}"
            )
            println("wrote ${args[2]} (${result.eastPng.size} bytes, git-ignored proof PNG)")
        }
    }
}
