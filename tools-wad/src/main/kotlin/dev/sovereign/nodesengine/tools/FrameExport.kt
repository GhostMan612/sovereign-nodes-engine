package dev.sovereign.nodesengine.tools

import dev.sovereign.nodesengine.render.Camera
import dev.sovereign.nodesengine.render.FrameBuffer
import dev.sovereign.nodesengine.render.Renderer
import dev.sovereign.nodesengine.render.Viewport
import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO

/**
 * Headless frame export (M1-7): tools-wad render <wad> <map> <x> <y>
 * <angleDegrees> <out.png|out.ppm>. PNG via JVM ImageIO in tools only;
 * engine-core stays dependency-free. Output is deterministic.
 */
object FrameExport {
    sealed interface Result {
        data class Ok(val frame: FrameBuffer, val bytes: ByteArray) : Result
        data class Err(val message: String) : Result
    }

    fun render(wadBytes: ByteArray, mapName: String, camera: Camera, format: String, viewport: Viewport = Viewport.RETRO): Result {
        val wad = when (val r = WadParser.parse(wadBytes)) {
            is WadResult.Err -> return Result.Err("WAD parse error: ${r.error}")
            is WadResult.Ok -> r.wad
        }
        val map = when (val r = MapLoader.load(wad, mapName)) {
            is MapResult.Err -> return Result.Err("map load error: ${r.error}")
            is MapResult.Ok -> r.map
        }
        val graphics = Graphics(wad)
        val frame = Renderer.render(map, graphics, camera, viewport = viewport)
        val bytes = when (format.lowercase()) {
            "ppm" -> toPpm(frame, graphics)
            else -> toPng(frame, graphics)
        }
        return Result.Ok(frame, bytes)
    }

    fun toPpm(frame: FrameBuffer, graphics: Graphics): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("P6\n${frame.width} ${frame.height}\n255\n".toByteArray(Charsets.US_ASCII))
        val palette = graphics.palette
        for (index in frame.pixels) {
            val i = index.toInt() and 0xFF
            out.write(palette.red(i)); out.write(palette.green(i)); out.write(palette.blue(i))
        }
        return out.toByteArray()
    }

    fun toPng(frame: FrameBuffer, graphics: Graphics): ByteArray {
        val image = BufferedImage(frame.width, frame.height, BufferedImage.TYPE_INT_RGB)
        val palette = graphics.palette
        for (y in 0 until frame.height) for (x in 0 until frame.width) {
            val i = frame[x, y]
            image.setRGB(x, y, (palette.red(i) shl 16) or (palette.green(i) shl 8) or palette.blue(i))
        }
        val out = ByteArrayOutputStream()
        ImageIO.write(image, "png", out)
        return out.toByteArray()
    }
}

fun renderMain(args: Array<String>) {
    if (args.size < 7) {
        println("usage: tools-wad render <file.wad> <map> <x> <y> <angleDegrees> <out.png|out.ppm> [WxH]")
        return
    }
    val wadPath = args[1]; val mapName = args[2]
    val camera = Camera(args[3].toDouble(), args[4].toDouble(), args[5].toDouble())
    val outPath = args[6]
    val format = if (outPath.lowercase().endsWith(".ppm")) "ppm" else "png"
    // M11 optional viewport, e.g. 960x600 or 1333x600 (widescreen).
    val viewport = args.getOrNull(7)?.let { spec ->
        val parts = spec.lowercase().split("x")
        if (parts.size == 2) Viewport(parts[0].toInt(), parts[1].toInt()) else Viewport.RETRO
    } ?: Viewport.RETRO
    when (val result = FrameExport.render(File(wadPath).readBytes(), mapName, camera, format, viewport)) {
        is FrameExport.Result.Err -> println("ERROR: ${result.message}")
        is FrameExport.Result.Ok -> {
            File(outPath).writeBytes(result.bytes)
            println("wrote $outPath (${result.bytes.size} bytes) frame sha256=${result.frame.sha256()}")
        }
    }
}
