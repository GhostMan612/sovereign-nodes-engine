package dev.sovereign.nodesengine.tools

import dev.sovereign.nodesengine.core.BoomLumps
import dev.sovereign.nodesengine.core.CampaignMode
import dev.sovereign.nodesengine.core.CampaignSettings
import dev.sovereign.nodesengine.core.EngineProfile
import dev.sovereign.nodesengine.core.EngineRegistries
import dev.sovereign.nodesengine.core.LinedefSpecial
import dev.sovereign.nodesengine.core.SpecialKind
import dev.sovereign.nodesengine.core.SpecialTrigger
import dev.sovereign.nodesengine.game.PackLoader
import dev.sovereign.nodesengine.game.PackManifest
import dev.sovereign.nodesengine.render.Camera
import dev.sovereign.nodesengine.render.FrameBuffer
import dev.sovereign.nodesengine.render.Renderer
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.system.exitProcess

/**
 * In-engine ANIMATED/SWITCHES proof for the original SVUL sets
 * (Round7 lane06; closes Q33's "no engine parser" gap for the
 * expansion's Boom lumps).
 *
 * Takes the two generated original PWADs — lane05 svul-sample.wad
 * and swarm-b lane02 svul-expansion.wad — fail-closed on their
 * known sha256s so only the original sets are accepted, merges
 * stub IWAD + lane05 + expansion through the real baked-pack path
 * ([PackLoader], README merge order), loads ANIMATED/SWITCHES via
 * [BoomLumps.loadInto], and drives a real [Simulator]
 * (SOVEREIGN_EXTENDED/BOOM, Classic) in a synthetic proof room:
 * SVULANM1 north wall must cycle SVULANM1->2->3 at the lump's
 * 8-tic cadence with pairwise-distinct rendered frames, and the
 * SVULSW1A east switch wall must flip to SVULSW1B on use (rendered
 * pixels change) and revert after 35 tics. Missing-texture checker
 * pixels must not appear. No commercial assets anywhere.
 */
object SvulBoomProof {
    const val LANE05_SHA256 =
        "f551b03daa84bfcb0e049329e9ca5adf535c99197bcec7d5215f767659b1cfdc"
    const val EXPANSION_SHA256 =
        "4d3619cbb04c9e9eca669123540fe5142ef780a82cbfd1301b01e95902b2178a"

    /** Repeatable USE special registered by the proof (no-op sector
     *  effect, isolating switch-texture behavior). */
    const val SWITCH_SPECIAL = 902

    data class Report(
        val animatedFrames: List<String>,
        val animatedTicsPerFrame: Int,
        val switchPair: Pair<String, String>,
        val northHashes: List<String>,
        val northDiffs: List<Int>,
        val eastOffHash: String,
        val eastOnHash: String,
        val eastSwitchDiff: Int,
        val checkerPixels: Int,
    )

    sealed interface Result {
        data class Ok(val report: Report, val eastOnPng: ByteArray) : Result
        data class Err(val message: String) : Result
    }

    fun proof(lane05Bytes: ByteArray, expansionBytes: ByteArray): Result {
        val lane05Sha = PackManifest.sha256Hex(lane05Bytes)
        if (lane05Sha != LANE05_SHA256) {
            return Result.Err(
                "lane05 wad sha256 $lane05Sha != known original set $LANE05_SHA256")
        }
        val expansionSha = PackManifest.sha256Hex(expansionBytes)
        if (expansionSha != EXPANSION_SHA256) {
            return Result.Err(
                "expansion wad sha256 $expansionSha != known original set $EXPANSION_SHA256")
        }
        val stub = stubIwad()
        val manifestJson = """
            {"pack":"svul-boom-proof","map":"E1M1","skill":2,"seed":42,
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

        val registries = EngineRegistries()
        registries.linedefSpecials.register(LinedefSpecial(
            SWITCH_SPECIAL, "svul-proof-switch", trigger = SpecialTrigger.USE,
            kind = SpecialKind.TEXTURE_CHANGE, repeatable = true, tagged = false))
        val loadedLumps = BoomLumps.loadInto(wad, registries)
        if (loadedLumps != listOf("ANIMATED", "SWITCHES")) {
            return Result.Err("BoomLumps loaded $loadedLumps, expected ANIMATED+SWITCHES")
        }
        val data = registries.boomLumps
        if (data.errors.isNotEmpty()) {
            return Result.Err("Boom lump parse errors: ${data.errors}")
        }
        if (data.unresolved.isNotEmpty()) {
            return Result.Err("unresolved ANIMATED ranges: ${data.unresolved}")
        }
        val seq = data.textureSequences["SVULANM1"]
            ?: return Result.Err("SVULANM1 sequence did not resolve")
        if (seq.frames != listOf("SVULANM1", "SVULANM2", "SVULANM3") ||
            seq.ticsPerFrame != 8
        ) {
            return Result.Err("SVULANM sequence ${seq.frames} @ ${seq.ticsPerFrame}, expected 1..3 @ 8")
        }
        if (data.switchOnByOff["SVULSW1A"] != "SVULSW1B") {
            return Result.Err("switch pair SVULSW1A->${data.switchOnByOff["SVULSW1A"]}, expected SVULSW1B")
        }

        val map = when (val r = MapLoader.load(wad, "E1M1")) {
            is MapResult.Err -> return Result.Err("proof map load: ${r.error}")
            is MapResult.Ok -> r.map
        }
        val sim = Simulator(
            map, registries, seed = 42, skill = 4,
            profile = EngineProfile.SOVEREIGN_EXTENDED,
            settings = CampaignSettings(mode = CampaignMode.CLASSIC),
        )
        // Side order in stub: 0 east switch, 1 south, 2 west, 3 north animated.
        fun render(angle: Double): FrameBuffer =
            Renderer.render(sim.toMapData(), gfx, Camera(0.0, 0.0, angle), tic = sim.tic)
        fun diff(a: FrameBuffer, b: FrameBuffer): Int =
            a.pixels.indices.count { a.pixels[it] != b.pixels[it] }

        val northFrames = mutableListOf<FrameBuffer>()
        val expectedNorth = listOf("SVULANM1", "SVULANM2", "SVULANM3")
        for ((i, expected) in expectedNorth.withIndex()) {
            if (i > 0) repeat(8) { sim.tick(TicCmd()) }
            if (sim.sides[3].middle != expected) {
                return Result.Err(
                    "north wall ${sim.sides[3].middle} at tic ${sim.tic}, expected $expected")
            }
            northFrames += render(90.0)
        }
        val northDiffs = listOf(
            diff(northFrames[0], northFrames[1]),
            diff(northFrames[1], northFrames[2]),
            diff(northFrames[0], northFrames[2]),
        )
        if (northDiffs.any { it == 0 }) {
            return Result.Err("animated north frames not pairwise distinct: $northDiffs")
        }

        // East switch: off -> use -> on (pixels change) -> revert.
        if (sim.sides[0].middle != "SVULSW1A") {
            return Result.Err("east wall ${sim.sides[0].middle}, expected SVULSW1A")
        }
        val eastOff = render(0.0)
        sim.tick(TicCmd(buttons = TicCmd.BUTTON_USE))
        sim.tick(TicCmd())
        if (sim.sides[0].middle != "SVULSW1B") {
            return Result.Err("east wall ${sim.sides[0].middle} after use, expected SVULSW1B")
        }
        val eastOn = render(0.0)
        val switchDiff = diff(eastOff, eastOn)
        if (switchDiff == 0) {
            return Result.Err("switch flip drew no pixel change in-engine")
        }
        repeat(35) { sim.tick(TicCmd()) }
        if (sim.sides[0].middle != "SVULSW1A") {
            return Result.Err(
                "east wall ${sim.sides[0].middle} after revert window, expected SVULSW1A")
        }

        val checker = (northFrames + eastOff + eastOn)
            .sumOf { fb -> fb.pixels.count { (it.toInt() and 0xFF) == 0xF8 } }
        if (checker != 0) {
            return Result.Err("missing-texture checker pixels in proof frames: $checker")
        }

        return Result.Ok(
            Report(
                animatedFrames = seq.frames,
                animatedTicsPerFrame = seq.ticsPerFrame,
                switchPair = "SVULSW1A" to "SVULSW1B",
                northHashes = northFrames.map { it.sha256() },
                northDiffs = northDiffs,
                eastOffHash = eastOff.sha256(),
                eastOnHash = eastOn.sha256(),
                eastSwitchDiff = switchDiff,
                checkerPixels = checker,
            ),
            FrameExport.toPng(eastOn, gfx),
        )
    }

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
     * Room 256x256 floor SVULFL01 / ceiling SVULFL02; east wall
     * SVULSW1A with the proof switch special, north wall SVULANM1,
     * south/west SVULWALL. Player at (80,0) facing east (48 units
     * from the switch, inside use range).
     */
    fun stubIwad(): ByteArray {
        val playpal = ByteArray(14 * 768) { (it % 768 / 3).toByte() }
        val colormap = ByteArray(34 * 256) { (it % 256).toByte() }
        val vertexes = listOf(-128 to 128, 128 to 128, 128 to -128, -128 to -128)
        // v1, v2, special, side index
        val lines = listOf(
            intArrayOf(1, 2, SWITCH_SPECIAL, 0),
            intArrayOf(2, 3, 0, 1),
            intArrayOf(3, 0, 0, 2),
            intArrayOf(0, 1, 0, 3),
        )
        val sideTextures = listOf("SVULSW1A", "SVULWALL", "SVULWALL", "SVULANM1")
        val lumps = listOf(
            "PLAYPAL" to playpal,
            "COLORMAP" to colormap,
            "E1M1" to ByteArray(0),
            "THINGS" to lump { listOf(80, 0, 0, 1, 7).forEach { le16(this, it) } },
            "LINEDEFS" to lump {
                lines.forEach { l ->
                    le16(this, l[0]); le16(this, l[1]); le16(this, 0)
                    le16(this, l[2]); le16(this, 0); le16(this, l[3])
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
                le16(this, 0); le16(this, 128)
                name8(this, "SVULFL01"); name8(this, "SVULFL02")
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

fun svulBoomProofMain(args: Array<String>) {
    if (args.size < 4) {
        println(
            "usage: tools-wad svul-boom-proof <svul-sample.wad> " +
                "<svul-expansion.wad> <out.png>")
        exitProcess(1)
    }
    when (val result = SvulBoomProof.proof(
        File(args[1]).readBytes(), File(args[2]).readBytes())) {
        is SvulBoomProof.Result.Err -> {
            println("ERROR: ${result.message}")
            exitProcess(1)
        }
        is SvulBoomProof.Result.Ok -> {
            File(args[3]).writeBytes(result.eastOnPng)
            val r = result.report
            println("svul-boom-proof PASS")
            println("  ANIMATED ${r.animatedFrames} @ ${r.animatedTicsPerFrame} tics/frame")
            println("  SWITCHES ${r.switchPair.first} -> ${r.switchPair.second}")
            r.northHashes.forEachIndexed { i, h ->
                println("  north frame ${i + 1} sha256=$h")
            }
            println("  north pairwise diffs=${r.northDiffs}")
            println("  east off sha256=${r.eastOffHash}")
            println("  east on  sha256=${r.eastOnHash} switchDiff=${r.eastSwitchDiff}")
            println("  checkerPixels=${r.checkerPixels}")
            println("wrote ${args[3]} (${result.eastOnPng.size} bytes, git-ignored proof PNG)")
        }
    }
}
