package dev.sovereign.nodesengine.render

import dev.sovereign.nodesengine.core.FireSky
import dev.sovereign.nodesengine.core.SkyDefs
import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.Linedef
import dev.sovereign.nodesengine.wad.MapData
import dev.sovereign.nodesengine.wad.Node
import dev.sovereign.nodesengine.wad.Sector
import dev.sovereign.nodesengine.wad.Seg
import dev.sovereign.nodesengine.wad.Surface
import java.security.MessageDigest
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Clean-room static software renderer (M1-4/5/6): BSP front-to-back
 * traversal, solid-segment column clipping, drawsegs, visplane
 * floors/ceilings/sky, masked mid-textures, thing sprites (state frame/z from the
 * simulator render copy; authored maps static frame A).
 * Output is an indexed framebuffer at a parameterized [Viewport]
 * (M11): 320x200 retro reference by default — golden hashes hold —
 * up to widescreen/native-capped modern modes. Focal scales with
 * viewport height (vertical FOV constant); extra width is Hor+.
 *
 * Source log: docs/clean-room/SOURCE-LOG.md. Geometry, pegging flags,
 * F_SKY1 sky semantics, sprite naming/rotation, and light diminishing
 * follow format/gameplay documentation; projection is standard
 * perspective math (focal = half-width, 90-degree horizontal FOV).
 * Documented simplifications for M1 (not silent): light diminishing is
 * an approximation of the documented COLORMAP ramp; things stand on
 * their sector floor. R41 renderer audit: spectre fuzz (type 58 draws
 * displaced, darkened background, never its sprite texels), fake
 * contrast (axis-aligned walls one light step darker/brighter), and a
 * bounded, collision-free, reset-safe fire-sky cache.
 *
 * Float paths: camera/seg projection and per-column interpolation use
 * Double for M1 correctness-first; fixed-point conversion is an M2+
 * determinism task (playsim, not renderer, owns demo sync).
 */

class FrameBuffer(val width: Int = 320, val height: Int = 200) {
    val pixels = ByteArray(width * height)
    operator fun get(x: Int, y: Int): Int = pixels[y * width + x].toInt() and 0xFF
    operator fun set(x: Int, y: Int, index: Int) {
        if (x in 0 until width && y in 0 until height) pixels[y * width + x] = index.toByte()
    }
    fun sha256(): String =
        MessageDigest.getInstance("SHA-256").digest(pixels)
            .joinToString("") { "%02x".format(it) }
}

data class Camera(val x: Double, val y: Double, val angleDegrees: Double, val eyeZ: Double? = null)

private class DrawSeg(
    val x1: Int, val x2: Int,
    val scales: DoubleArray,
    val topClip: IntArray, val bottomClip: IntArray,
)

private class Visplane(
    val height: Int, val flat: String, val light: Int, val ceiling: Boolean, val sky: Boolean,
    val skyTexture: String? = null, val skyFlipped: Boolean = false,
    /** Floor/ceiling scroll offset, map units (M8-7). */
    val scrollX: Double = 0.0, val scrollY: Double = 0.0,
    /** ID24 transform (M9): offset map units + rotation degrees. */
    val offsetX: Double = 0.0, val offsetY: Double = 0.0,
    val rotationDeg: Double = 0.0,
    /** ID24 sector tint colormap lump name (M9). */
    val colormapName: String? = null,
    val viewWidth: Int = 320,
    val viewHeight: Int = 200,
) {
    val top = IntArray(viewWidth) { viewHeight }
    val bottom = IntArray(viewWidth) { -1 }
    var minX = viewWidth; var maxX = -1
}

private class MaskedColumn(
    val x: Int, val depth: Double, val scale: Double, val u: Double,
    val top: Int, val bottom: Int, val spanTop: Int, val vTop: Double,
    val texture: Surface, val shade: Int, val xOffset: Int, val yOffset: Int,
    val translucent: Boolean = false,
    val colormapName: String? = null,
)

object Renderer {
    const val WIDTH = 320
    const val HEIGHT = 200
    private const val VIEW_HEIGHT = 41.0 // documented eye height above floor

    // Documented sprite prefixes for common thing types (subset; full
    // table lands with playsim). Unknown types render nothing in M1.
    private val SPRITE_PREFIX = mapOf(
        3004 to "POSS", 9 to "SPOS", 65 to "CPOS", 3001 to "TROO", 3002 to "SARG",
        58 to "SARG", 3006 to "SKUL", 3005 to "HEAD", 3003 to "BOSS", 69 to "BOS2",
        64 to "VILE", 66 to "SKEL", 67 to "FATT", 68 to "BSPI", 71 to "PAIN",
        84 to "SSWV", 16 to "CYBR", 7 to "SPID", 72 to "KEEN",
        2001 to "SHOT", 2002 to "MGUN", 2003 to "LAUN", 2004 to "PLAS",
        2005 to "CSAW", 82 to "SGN2", 2006 to "BFUG", 2007 to "CLIP",
        2008 to "SHEL", 8 to "BPAK", 83 to "MEGA", 88 to "BBRN",
        2009 to "ROCK", 2010 to "CELL", 2011 to "STIM", 2012 to "MEDI",
        2013 to "SOUL", 2014 to "BON1", 2015 to "BON2", 2018 to "ARM1",
        2019 to "ARM2", 2022 to "PINV", 2023 to "PSTR", 2024 to "PINS",
        2025 to "SUIT", 2026 to "PMAP", 2045 to "PVIS", 2046 to "BROK",
        2047 to "CELP", 2048 to "AMMO", 2049 to "SBOX", 17 to "CELP",
        2035 to "BAR1", 48 to "ELEC", 30 to "COL1", 31 to "COL2", 32 to "COL3",
        33 to "COL4", 34 to "CAND", 35 to "CBRA", 36 to "COL5", 37 to "COL6",
        38 to "RSKU", 39 to "YSKU", 40 to "BSKU", 41 to "CEYE", 42 to "FSKU",
        43 to "TRE1", 44 to "TBLU", 45 to "TGRN", 46 to "TRED", 47 to "SMIT",
        54 to "TRE2", 55 to "SMBT", 56 to "SMGT", 57 to "SMRT",
        5 to "BKEY", 6 to "YKEY", 13 to "RKEY", 38 to "RSKU",
        // Vanilla corpses / gore / lamps / hanging decor (lane B5
        // Freedoom eyes audit: these 38 editor numbers had no prefix,
        // so 2,000 placed things across freedoom1+2's 68 maps drew
        // nothing). Prefixes per documented thing-type table.
        // Types 23/87/89 stay absent on purpose (invisible/no sprite).
        10 to "PLAY", 12 to "PLAY", 15 to "PLAY",
        18 to "POSS", 19 to "SPOS", 20 to "TROO", 21 to "SARG",
        22 to "HEAD", 24 to "POL5", 25 to "POL1", 26 to "POL6",
        27 to "POL4", 28 to "POL2", 29 to "POL3",
        49 to "GOR1", 50 to "GOR2", 51 to "GOR3", 52 to "GOR4",
        53 to "GOR5", 59 to "GOR2", 60 to "GOR4", 61 to "GOR3",
        62 to "GOR5", 63 to "GOR1", 70 to "FCAN",
        73 to "HDB1", 74 to "HDB2", 75 to "HDB3", 76 to "HDB4",
        77 to "HDB5", 78 to "HDB6", 79 to "POB1", 80 to "POB2",
        81 to "BRS1", 85 to "TLMP", 86 to "TLP2", 2028 to "COLU",
        // ID24 / Legacy of Rust (documented sprite prefixes, M9).
        36864 to "GHUL", 36865 to "BSHE", 36866 to "CSPI",
        36867 to "PPOS", 36868 to "VASS",
        36869 to "CYB2", 36870 to "CYB2", 36871 to "CYB2",
        // Sovereign original decoration (Round2 lane09): SVUL
        // node-obelisk, generated in-repo (lane05 assets), no
        // payload in git. 3113 = next free after 3101-3109 taken
        // and 3110-3112 proposed ArenaPad. Static frame A/B,
        // rotation 0 only until a rotation set is authored.
        3113 to "SVUL",
    )

    // Documented animated decoration/pickup prefixes -> idle frame
    // count (rotation 0): bonuses, spheres, powerups, torches, eye/
    // skull columns cycle A-D; the barrel idles A-B only (C/D are
    // its explosion sequence — a uniform A-D cycle flashed explosion
    // frames on idle barrels, lane08 r5). ELEC (techno column) is
    // static frame A only. Cycled from the render tic in
    // drawMaskedAndSprites; tic 0 = frame A, so static/golden
    // renders are unchanged. A missing frame lump falls back to
    // frame A (never invisible).
    private val ANIMATED_FRAMES = mapOf(
        "BON1" to 4, "BON2" to 4, "SOUL" to 4, "MEGA" to 4,
        "PINV" to 4, "PSTR" to 4, "PINS" to 4, "SUIT" to 4,
        "PMAP" to 4, "PVIS" to 4, "BAR1" to 2,
        "TBLU" to 4, "TGRN" to 4, "TRED" to 4, "CEYE" to 4,
        "FSKU" to 4, "CBRA" to 4,
        // Lane B5 decor + lane02 SVUL, ported R6 from the retired
        // ANIMATED_PREFIX set: per-prefix counts derived from
        // Freedoom lump presence (POL6/POL3/COL5/keys/armor AB,
        // GOR1/FCAN ABC, TLMP/TLP2 ABCD; SVUL authored A-D).
        // Blanket 4 would give A B A A cadence on AB sequences.
        "POL6" to 2, "POL3" to 2, "GOR1" to 3, "FCAN" to 3,
        "TLMP" to 4, "TLP2" to 4, "COL5" to 2,
        "BKEY" to 2, "YKEY" to 2, "RKEY" to 2,
        "RSKU" to 2, "YSKU" to 2, "BSKU" to 2,
        "ARM1" to 2, "ARM2" to 2, "SVUL" to 4,
    )

    // Corpse/gib editor numbers draw a fixed death frame, not frame
    // A (lane B5). Only for default frame-A prefix-less things.
    private val STATIC_FRAME = mapOf(
        10 to 'W', 12 to 'W', 15 to 'N', 18 to 'L', 19 to 'L',
        20 to 'M', 21 to 'N', 22 to 'L',
    )

    // Documented ceiling-hung decor (lane B5): sprite top anchors
    // to the sector ceiling; sim places everything at floor z.
    private val CEILING_HUNG = setOf(
        49, 50, 51, 52, 53, 59, 60, 61, 62, 63,
        73, 74, 75, 76, 77, 78,
    )

    /**
     * Default sky texture for a map name (documented episode skies):
     * Doom E1-E4 -> SKY1-SKY4; Doom II MAP01-11 -> SKY1, MAP12-20 ->
     * SKY2, MAP21-32 -> SKY3. Null for other names (custom/Sovereign
     * chapters keep the first-present chain). Caller falls back to the
     * SKY1..SKY4 chain when the preferred lump is absent (shareware /
     * PWAD without that sky), so no map loses its sky.
     *
     * Merged campaign lumps (R75): the stitched operations carry
     * their sky in UMAPINFO skytexture (plans op1-op9, cumulative),
     * but a headless/strict render has no ID24 statics applied, so
     * the merged lumps fell through to the SKY1 chain and every
     * operation showed the episode-1 sky. This table mirrors the plans'
     * declared skytexture per lump as the no-UMAPINFO fallback:
     * E9M1/E9M2 SKY1, E9M3/E9M4 SKY2, E9M5/E9M6 SKY3,
     * E9M7/E9M8 SKY4, E9M9/E8M1 SKY5, E8M2 SKY6. A per-sector skyTexture
     * (UMAPINFO/transfer, applied by the host) still wins above.
     */
    fun skyTextureForMap(mapName: String): String? {
        val name = mapName.uppercase()
        when (name) {
            "E9M1", "E9M2" -> return "SKY1"
            "E9M3", "E9M4" -> return "SKY2"
            "E9M5", "E9M6" -> return "SKY3"
            "E9M7", "E9M8" -> return "SKY4"
            "E9M9", "E8M1" -> return "SKY5"
            "E8M2" -> return "SKY6"
        }
        Regex("E([1-4])M[1-9]").matchEntire(name)?.let {
            return "SKY" + it.groupValues[1]
        }
        Regex("MAP([0-9]{2})").matchEntire(name)?.let {
            val n = it.groupValues[1].toInt()
            return when (n) {
                in 1..11 -> "SKY1"
                in 12..20 -> "SKY2"
                in 21..32 -> "SKY3"
                else -> null
            }
        }
        return null
    }

    // Cosmetic fire-sky cache (SKYDEFS type 1). Never read by
    // playsim; stepping is tic-driven. R41 audit hardening:
    //  - key is (name, palette list) itself, not palette.hashCode():
    //    distinct palettes with colliding hashes must never share a
    //    fire (wrong colors, cross-map contamination).
    //  - bounded LRU (8): a long session cycling PWAD skies must not
    //    grow the cache (each entry is a 256x128 cell grid) forever.
    //  - tic going backwards (new map/session resets the render tic)
    //    re-primes a fresh fire instead of freezing the stale,
    //    over-advanced one until the tic catches up.
    //  - palette indices coerced to 0..255 at the boundary: the
    //    SKYDEFS parser already coerces, but SkyDef is a public data
    //    class and an out-of-range index must not reach the
    //    framebuffer (fail-closed, same rule as the parser).
    // Synchronized: Renderer is a singleton and hosts may render
    // from more than one thread; the map is not thread-safe alone.
    private const val FIRE_SKY_CACHE_MAX = 8
    private val fireSkies =
        object : LinkedHashMap<Pair<String, List<Int>>, Pair<FireSky, Int>>(
            16, 0.75f, true,
        ) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<Pair<String, List<Int>>, Pair<FireSky, Int>>,
            ): Boolean = size > FIRE_SKY_CACHE_MAX
        }

    /** Test-only cache occupancy (bounded-LRU proof). */
    internal fun fireSkyCacheSize(): Int = synchronized(this) { fireSkies.size }

    @Synchronized
    private fun fireSkyFor(name: String, palette: List<Int>, tic: Int): FireSky {
        val safePalette = palette.map { it.coerceIn(0, 255) }
        val key = name.uppercase() to safePalette
        val existing = fireSkies[key]
        if (existing == null || tic < existing.second) {
            val fire = FireSky(palette = safePalette)
            fireSkies[key] = fire to tic
            return fire
        }
        val (fire, lastTic) = existing
        if (tic > lastTic) {
            repeat(minOf(tic - lastTic, 35)) { fire.step() }
            fireSkies[key] = fire to tic
        }
        return fire
    }

    fun render(
        map: MapData, graphics: Graphics, camera: Camera,
        skyDefs: SkyDefs? = null, tic: Int = 0,
        viewport: Viewport = Viewport.RETRO,
        reuse: FrameBuffer? = null,
    ): FrameBuffer {
        // Lane09 perf: hosts render every presentation frame; a
        // same-size buffer is cleared and reused instead of allocating
        // 64-576 KB/frame into a small low-end heap. Output identical.
        val fb = if (reuse != null && reuse.width == viewport.width &&
            reuse.height == viewport.height
        ) reuse.also { it.pixels.fill(0) }
        else FrameBuffer(viewport.width, viewport.height)
        val state = State(map, graphics, camera, fb, skyDefs, tic, viewport)
        state.run()
        return fb
    }

    private class State(
        val map: MapData, val gfx: Graphics, val cam: Camera, val fb: FrameBuffer,
        val skyDefs: SkyDefs? = null, val tic: Int = 0,
        val viewport: Viewport = Viewport.RETRO,
    ) {
        // M11 parameterized geometry; at 320x200 these are exactly the
        // M1 constants (focal 160, horizon 100), so goldens hold.
        val width: Int get() = viewport.width
        val height: Int get() = viewport.height
        val focal: Double get() = viewport.focal
        val horizon: Double get() = viewport.horizon
        val angleRad = Math.toRadians(cam.angleDegrees)
        val fwdX = cos(angleRad); val fwdY = sin(angleRad)
        val rightX = sin(angleRad); val rightY = -cos(angleRad)
        val eyeZ: Double = cam.eyeZ
            ?: ((map.sectorAt(cam.x.roundToInt(), cam.y.roundToInt())?.floorHeight ?: 0) + VIEW_HEIGHT)
        val ceilingClip = IntArray(width) { -1 }
        val floorClip = IntArray(width) { height }
        val solidRanges = mutableListOf<IntRange>()
        val drawSegs = mutableListOf<DrawSeg>()
        val visplanes = mutableListOf<Visplane>()
        val masked = mutableListOf<MaskedColumn>()

        fun run() {
            if (map.nodes.isNotEmpty()) {
                visitNode(map.nodes.size - 1)
            } else if (map.subsectors.isNotEmpty()) {
                visitSubsector(0)
            } else {
                map.segs.forEach { drawSeg(it) }
            }
            drawVisplanes()
            drawMaskedAndSprites()
        }

        private fun fullySolid(): Boolean =
            solidRanges.any { it.first <= 0 && it.last >= width - 1 }

        private fun visitNode(index: Int) {
            if (fullySolid()) return
            val node = map.nodes.getOrNull(index) ?: return
            val side = node.dx.toLong() * (cam.y.roundToInt() - node.y) -
                node.dy.toLong() * (cam.x.roundToInt() - node.x)
            val front = if (side < 0) node.rightChild else node.leftChild
            val back = if (side < 0) node.leftChild else node.rightChild
            visitChild(front)
            if (!fullySolid()) visitChild(back)
        }

        private fun visitChild(child: Int) {
            if (child and Node.SUBSECTOR_FLAG != 0) visitSubsector(child and Node.SUBSECTOR_MASK)
            else visitNode(child)
        }

        private fun visitSubsector(index: Int) {
            val ss = map.subsectors.getOrNull(index) ?: return
            for (i in ss.firstSeg until ss.firstSeg + ss.segCount) {
                map.segs.getOrNull(i)?.let { drawSeg(it) }
                if (fullySolid()) return
            }
        }

        /** Screen y for a world height at a column scale. */
        private fun screenY(z: Double, scale: Double): Int =
            (horizon - (z - eyeZ) * scale).roundToInt()

        private fun shadeIndex(lightLevel: Int, depth: Double): Int {
            val base = (255 - lightLevel.coerceIn(0, 255)) / 16
            val dist = (depth / 384.0).toInt().coerceIn(0, 12)
            return (base + dist).coerceIn(0, 32)
        }

        /**
         * Fake contrast (documented vanilla wall lighting): a wall
         * whose linedef runs north-south (constant x) renders one
         * light step darker, east-west (constant y) one step
         * brighter, diagonals unchanged. One step = 16 light units =
         * one shadeIndex base step, so corners read as corners in
         * flat-lit rooms. Walls only — visplanes and sprites keep
         * the sector light. Orientation is read off the linedef's
         * own vertexes (a seg is a sub-span, same direction); a
         * degenerate/missing vertex fails closed to no adjustment.
         */
        private fun fakeContrastLight(line: Linedef, lightLevel: Int): Int {
            val a = map.vertexes.getOrNull(line.v1) ?: return lightLevel
            val b = map.vertexes.getOrNull(line.v2) ?: return lightLevel
            return when {
                a.x == b.x && a.y != b.y -> (lightLevel - 16).coerceIn(0, 255)
                a.y == b.y && a.x != b.x -> (lightLevel + 16).coerceIn(0, 255)
                else -> lightLevel
            }
        }

        private fun clipAgainstSolid(x1: Int, x2: Int): List<IntRange> {
            var ranges = listOf(x1..x2)
            for (solid in solidRanges) {
                ranges = ranges.flatMap { r ->
                    when {
                        solid.last < r.first || solid.first > r.last -> listOf(r)
                        solid.first <= r.first && solid.last >= r.last -> emptyList()
                        solid.first <= r.first -> listOf((solid.last + 1)..r.last)
                        solid.last >= r.last -> listOf(r.first..(solid.first - 1))
                        else -> listOf(r.first..(solid.first - 1), (solid.last + 1)..r.last)
                    }
                }
                if (ranges.isEmpty()) break
            }
            return ranges.filter { it.first <= it.last }
        }

        private fun addSolid(x1: Int, x2: Int) {
            solidRanges += x1..x2
            solidRanges.sortBy { it.first }
            val merged = mutableListOf<IntRange>()
            for (r in solidRanges) {
                val last = merged.lastOrNull()
                if (last != null && r.first <= last.last + 1) {
                    merged[merged.size - 1] = last.first..max(last.last, r.last)
                } else merged += r
            }
            solidRanges.clear(); solidRanges += merged
        }

        private fun drawSeg(seg: Seg) {
            val line = map.linedefs.getOrNull(seg.linedef) ?: return
            val front = map.frontSector(seg) ?: return
            val back = map.backSector(seg)
            val sidedef = map.frontSidedef(seg) ?: return
            val v1 = map.vertexes.getOrNull(seg.v1) ?: return
            val v2 = map.vertexes.getOrNull(seg.v2) ?: return

            // View-space transform: depth along forward, lateral along right.
            fun transform(vx: Int, vy: Int): DoubleArray {
                val rx = vx - cam.x; val ry = vy - cam.y
                return doubleArrayOf(rx * fwdX + ry * fwdY, rx * rightX + ry * rightY)
            }
            var a = transform(v1.x, v1.y)
            var b = transform(v2.x, v2.y)
            val segLength = sqrt(
                ((v2.x - v1.x) * (v2.x - v1.x) + (v2.y - v1.y) * (v2.y - v1.y)).toDouble()
            )
            var uA = seg.offset.toDouble()
            var uB = seg.offset + segLength
            // Near-plane clip at depth = 1.
            if (a[0] < 1.0 && b[0] < 1.0) return
            if (a[0] < 1.0 || b[0] < 1.0) {
                val t = (1.0 - a[0]) / (b[0] - a[0])
                val clipped = doubleArrayOf(1.0, a[1] + t * (b[1] - a[1]))
                val clippedU = uA + t * (uB - uA)
                if (a[0] < 1.0) { a = clipped; uA = clippedU } else { b = clipped; uB = clippedU }
            }
            val sx1 = (width / 2 + focal * a[1] / a[0]).roundToInt()
            val sx2 = (width / 2 + focal * b[1] / b[0]).roundToInt()
            if (sx1 >= sx2) return // back-facing or degenerate
            val x1 = max(sx1, 0); val x2 = min(sx2 - 1, width - 1)
            if (x1 > x2) return

            val closed = back == null ||
                back.ceilingHeight <= front.floorHeight ||
                back.floorHeight >= front.ceilingHeight
            val ranges = clipAgainstSolid(x1, x2)
            if (ranges.isEmpty()) return

            // Lane09 perf: resolve textures once per seg, not once per
            // column (each lookup uppercases + HashMap-hits).
            // Closed-face texture: floor behind at/above the front
            // ceiling (raised lift) shows the LOWER texture — middle/
            // upper are "-" there and drew the missing-texture
            // checkerboard. Other closed faces (one-sided, door shut
            // by ceiling) keep middle-then-upper. Missing authored
            // texture falls back through the rest, never straight
            // to the checker.
            fun authored(name: String) = name.isNotEmpty() && name != "-"
            val closedByFloor = back != null &&
                back.floorHeight >= front.ceilingHeight &&
                authored(sidedef.lowerTexture)
            val closedByMiddle = !closedByFloor && authored(sidedef.middleTexture)
            val closedTexName = when {
                closedByFloor -> sidedef.lowerTexture
                authored(sidedef.middleTexture) -> sidedef.middleTexture
                authored(sidedef.upperTexture) -> sidedef.upperTexture
                else -> sidedef.lowerTexture
            }
            val closedTex = if (back == null || closed) gfx.texture(closedTexName) else null
            // Sky-to-sky (documented): both ceilings F_SKY1 -> no
            // upper texture, sky shows through the height step;
            // both floors F_SKY1 -> no lower texture. Without this
            // every outdoor step hangs a wall strip in the sky.
            val skyUpper = back != null && front.isSkyCeiling && back.isSkyCeiling
            val skyLower = back != null &&
                front.floorFlat.equals("F_SKY1", ignoreCase = true) &&
                back.floorFlat.equals("F_SKY1", ignoreCase = true)
            val upperTex = if (back != null && !closed && !skyUpper &&
                back.ceilingHeight < front.ceilingHeight &&
                sidedef.upperTexture.isNotEmpty() && sidedef.upperTexture != "-"
            ) gfx.texture(sidedef.upperTexture) else null
            val lowerTex = if (back != null && !closed && !skyLower &&
                back.floorHeight > front.floorHeight &&
                sidedef.lowerTexture.isNotEmpty() && sidedef.lowerTexture != "-"
            ) gfx.texture(sidedef.lowerTexture) else null
            val middleTex = if (back != null && !closed &&
                sidedef.middleTexture.isNotEmpty() && sidedef.middleTexture != "-"
            ) gfx.texture(sidedef.middleTexture) else null
            val scales = DoubleArray(x2 - x1 + 1)
            val topClipArr = IntArray(x2 - x1 + 1)
            val bottomClipArr = IntArray(x2 - x1 + 1)

            for (range in ranges) {
                for (x in range) {
                    val t = (x - sx1).toDouble() / (sx2 - sx1).toDouble()
                    val invDepth = (1.0 / a[0]) + t * (1.0 / b[0] - 1.0 / a[0])
                    val depth = 1.0 / invDepth
                    val scale = focal / depth
                    val u = ((uA / a[0]) + t * (uB / b[0] - uA / a[0])) * depth
                    scales[x - x1] = scale
                    val clipTop = ceilingClip[x] + 1
                    val clipBottom = floorClip[x] - 1
                    if (clipTop > clipBottom) {
                        topClipArr[x - x1] = clipTop; bottomClipArr[x - x1] = clipBottom
                        continue
                    }
                    val shade = shadeIndex(fakeContrastLight(line, front.lightLevel), depth)
                    val frontCeilY = screenY(front.ceilingHeight.toDouble(), scale)
                    val frontFloorY = screenY(front.floorHeight.toDouble(), scale)

                    // Front ceiling/floor visplanes. A suppressed
                    // sky-to-sky strip is covered by extending the
                    // sky plane to the opening edge, so the strip
                    // shows sky (drawn after walls) not a hole.
                    val ceilPlaneBottom = if (skyUpper && !closed) {
                        max(frontCeilY, screenY(back!!.ceilingHeight.toDouble(), scale)) - 1
                    } else frontCeilY - 1
                    val floorPlaneTop = if (skyLower && !closed) {
                        min(frontFloorY, screenY(back!!.floorHeight.toDouble(), scale))
                    } else frontFloorY
                    addVisplane(front, ceiling = true, x, clipTop, min(ceilPlaneBottom, clipBottom))
                    addVisplane(front, ceiling = false, x, max(floorPlaneTop, clipTop), clipBottom)

                    if (back == null || closed) {
                        val top = max(frontCeilY, clipTop)
                        val bottom = min(frontFloorY - 1, clipBottom)
                        // Closed two-sided lines (doors) carry their face
                        // on the upper texture; middle is often "-".
                        val tex = closedTex!!
                        // Row of the texture at the front ceiling. The rules
                        // are the documented ones (SOURCE-LOG, texture
                        // alignment); see upperRow/lowerRow for the others.
                        val vTop = when {
                            back == null || closedByMiddle -> if (line.lowerUnpegged) {
                                (tex.height - (front.ceilingHeight - front.floorHeight)).toDouble()
                            } else 0.0
                            closedByFloor -> lowerRow(line, front, back) -
                                (front.ceilingHeight - back.floorHeight)
                            else -> upperRow(line, front, back, tex)
                        }
                        drawWallColumn(
                            x, top, bottom, frontCeilY, vTop, scale, u,
                            tex, shade, sidedef.xOffset, sidedef.yOffset,
                            colormapName = front.colormapName,
                        )
                        // Solid seg: sprite clip is EMPTY, not the
                        // wall span. Intersecting a sprite column with
                        // [frontCeilY, frontFloorY) drew sprites behind
                        // solid walls / closed doors over the wall face
                        // (lane08: 1090 sprite pixels through a wall).
                        // Empty range hides anything behind this column;
                        // sprites in front (larger scale) never clip.
                        topClipArr[x - x1] = height
                        bottomClipArr[x - x1] = -1
                        ceilingClip[x] = height - 1
                        floorClip[x] = 0
                    } else {
                        val backCeilY = screenY(back.ceilingHeight.toDouble(), scale)
                        val backFloorY = screenY(back.floorHeight.toDouble(), scale)
                        val openingTop = max(frontCeilY, backCeilY)
                        val openingBottom = min(frontFloorY, backFloorY)
                        topClipArr[x - x1] = openingTop
                        bottomClipArr[x - x1] = openingBottom - 1
                        // "-" upper/lower = no texture authored for that
                        // strip (open air above a crate, etc.): draw
                        // nothing, never the missing-texture checker.
                        if (upperTex != null) {
                            val tex = upperTex
                            val vTop = upperRow(line, front, back, tex)
                            drawWallColumn(
                                x, max(frontCeilY, clipTop), min(backCeilY - 1, clipBottom),
                                frontCeilY, vTop, scale, u, tex, shade,
                                sidedef.xOffset, sidedef.yOffset,
                                colormapName = front.colormapName,
                            )
                        }
                        if (lowerTex != null) {
                            val tex = lowerTex
                            val vTopAnchored = lowerRow(line, front, back)
                            drawWallColumn(
                                x, max(backFloorY, clipTop), min(frontFloorY - 1, clipBottom),
                                backFloorY, vTopAnchored, scale, u, tex, shade,
                                sidedef.xOffset, sidedef.yOffset,
                                colormapName = front.colormapName,
                            )
                        }
                        if (middleTex != null) {
                            val tex = middleTex
                            // Masked midtexture draws ONCE, never
                            // tiles vertically (lane05 r7; 572 short
                            // masked midtextures in Freedoom audit):
                            // pegged top-anchors to the opening
                            // ceiling, lower-unpegged bottom-anchors
                            // to the opening floor (fence sits on
                            // the floor). The remainder of a taller
                            // opening stays see-through — drawWallColumn
                            // tileY=false enforces the single span.
                            val spanTop = if (line.lowerUnpegged) {
                                val floorZ = max(front.floorHeight, back.floorHeight)
                                screenY((floorZ + tex.height).toDouble(), scale)
                            } else {
                                val topZ = min(front.ceilingHeight, back.ceilingHeight)
                                screenY(topZ.toDouble(), scale)
                            }
                            masked += MaskedColumn(
                                x, depth, scale, u,
                                max(openingTop, clipTop), min(openingBottom - 1, clipBottom),
                                spanTop, 0.0, tex, shade, sidedef.xOffset, sidedef.yOffset, line.translucent,
                                front.colormapName,
                            )
                        }
                        if (openingTop - 1 > ceilingClip[x]) ceilingClip[x] = openingTop - 1
                        if (openingBottom < floorClip[x]) floorClip[x] = openingBottom
                    }
                }
            }
            drawSegs += DrawSeg(x1, x2, scales, topClipArr, bottomClipArr)
            if (closed) addSolid(x1, x2)
        }

        /** Upper texture row at the front ceiling: the texture stands
         *  on the lower ceiling and is drawn upward, so a door carries
         *  its face with it; upper-unpegged hangs it from the higher
         *  ceiling instead. */
        private fun upperRow(line: Linedef, front: Sector, back: Sector, tex: Surface): Double =
            if (line.upperUnpegged) 0.0
            else (tex.height - (front.ceilingHeight - back.ceilingHeight)).toDouble()

        /** Lower texture row at the back floor: the texture hangs from
         *  the higher floor; lower-unpegged draws it as if it had begun
         *  at the ceiling, in line with a one-sided wall beside it. */
        private fun lowerRow(line: Linedef, front: Sector, back: Sector): Double =
            if (line.lowerUnpegged) (front.ceilingHeight - back.floorHeight).toDouble() else 0.0

        private fun drawWallColumn(
            x: Int, top: Int, bottom: Int, spanTop: Int, vTop: Double,
            scale: Double, u: Double, tex: Surface, shade: Int,
            xOffset: Int, yOffset: Int, translucent: Boolean = false,
            solid: Boolean = true, colormapName: String? = null,
            tileY: Boolean = true,
        ) {
            if (top > bottom) return
            val tint = colormapName?.let { gfx.colormapLump(it) }
            val texX = floorMod(floor(u).toInt() + xOffset, tex.width)
            // Lane09 perf: direct array access + hoisted colormap;
            // v formula unchanged (golden-exact).
            val shadeMap = gfx.colormaps[shade.coerceIn(0, gfx.colormaps.size - 1)]
            val texPx = tex.pixels; val texTr = tex.transparent
            val fbPx = fb.pixels; val fbW = fb.width
            for (y in top..bottom) {
                val v = vTop + (y - spanTop) / scale + yOffset
                // Masked midtexture (tileY=false): rows outside the
                // single texture span are see-through, not wrapped.
                if (!tileY && (v < 0.0 || v >= tex.height)) continue
                val texY = floorMod(floor(v).toInt(), tex.height)
                val ti = texY * tex.width + texX
                if (!texTr[ti]) {
                    if (!translucent || (x + y) % 2 == 0) {
                        val shaded = shadeMap[texPx[ti].toInt() and 0xFF]
                        fbPx[y * fbW + x] = if (tint != null) {
                            tint[shaded.toInt() and 0xFF]
                        } else shaded
                    }
                } else if (solid) {
                    fbPx[y * fbW + x] = 0
                }
            }
        }

        private fun addVisplane(sector: Sector, ceiling: Boolean, x: Int, top: Int, bottom: Int) {
            if (top > bottom) return
            val flat = if (ceiling) sector.ceilingFlat else sector.floorFlat
            val height = if (ceiling) sector.ceilingHeight else sector.floorHeight
            // F_SKY1 renders sky on floor planes too (documented;
            // lane08 closes the R3 gap): sky pits/floors show sky,
            // not the solid-0 flat lump.
            val sky = if (ceiling) sector.isSkyCeiling
                else sector.floorFlat.equals("F_SKY1", ignoreCase = true)
            // Transfer lights override sector light per plane (M8-7).
            val light = if (ceiling) {
                if (sector.ceilLight >= 0) sector.ceilLight else sector.lightLevel
            } else {
                if (sector.floorLight >= 0) sector.floorLight else sector.lightLevel
            }
            val scrollX = if (ceiling) sector.scrollCeilX else sector.scrollFloorX
            val scrollY = if (ceiling) sector.scrollCeilY else sector.scrollFloorY
            val offsetX = if (ceiling) sector.ceilOffsetX else sector.floorOffsetX
            val offsetY = if (ceiling) sector.ceilOffsetY else sector.floorOffsetY
            val rotation = if (ceiling) sector.ceilRotationDeg else sector.floorRotationDeg
            var plane = visplanes.firstOrNull { p ->
                p.height == height && p.flat == flat && p.light == light &&
                    p.ceiling == ceiling && p.sky == sky &&
                    p.skyTexture == sector.skyTexture && p.skyFlipped == sector.skyFlipped &&
                    p.scrollX == scrollX && p.scrollY == scrollY &&
                    p.offsetX == offsetX && p.offsetY == offsetY &&
                    p.rotationDeg == rotation &&
                    p.colormapName == sector.colormapName &&
                    (p.bottom[x] < 0 || (p.top[x] <= bottom + 1 && top <= p.bottom[x] + 1))
            }
            if (plane == null) {
                plane = Visplane(height, flat, light, ceiling, sky,
                    sector.skyTexture, sector.skyFlipped, scrollX, scrollY,
                    offsetX, offsetY, rotation, sector.colormapName,
                    viewWidth = width, viewHeight = this.height)
                visplanes += plane
            }
            if (top < plane.top[x]) plane.top[x] = top
            if (bottom > plane.bottom[x]) plane.bottom[x] = bottom
            if (x < plane.minX) plane.minX = x
            if (x > plane.maxX) plane.maxX = x
        }

        private fun drawVisplanes() {
            for (plane in visplanes) {
                if (plane.maxX < 0) continue
                if (plane.sky) {
                    drawSky(plane)
                    continue
                }
                val flat = gfx.flat(plane.flat)
                val tint = plane.colormapName?.let { gfx.colormapLump(it) }
                // ID24 transform rotation (2048-2056): rotate sampled
                // coordinates around the origin by -angle after the
                // offset translation (labeled convention).
                val rotRad = Math.toRadians(-plane.rotationDeg)
                val rotCos = cos(rotRad); val rotSin = sin(rotRad)
                // Lane09 perf: row-major (y outer) so framebuffer writes
                // are sequential; depth/shade depend only on y. Every
                // per-pixel expression is unchanged (golden-exact).
                val flatPx = flat.pixels; val flatTr = flat.transparent
                val fbPx = fb.pixels
                val rowTop = (plane.minX..plane.maxX).minOf { plane.top[it] }
                val rowBottom = (plane.minX..plane.maxX).maxOf { plane.bottom[it] }
                for (y in rowTop..rowBottom) {
                    val dy = y - horizon
                    if (dy == 0.0) continue
                    val depth = focal * (eyeZ - plane.height) / dy
                    if (depth <= 0) continue
                    val shade = shadeIndex(plane.light, depth)
                    val shadeMap = gfx.colormaps[shade.coerceIn(0, gfx.colormaps.size - 1)]
                    var fbIdx = y * width + plane.minX
                    for (x in plane.minX..plane.maxX) {
                        if (y in plane.top[x]..plane.bottom[x]) {
                            val lateral = (x - width / 2) / focal * depth
                            var wx = cam.x + fwdX * depth + rightX * lateral -
                                plane.scrollX - plane.offsetX
                            var wy = cam.y + fwdY * depth + rightY * lateral -
                                plane.scrollY - plane.offsetY
                            if (plane.rotationDeg != 0.0) {
                                val rx = wx * rotCos - wy * rotSin
                                val ry = wx * rotSin + wy * rotCos
                                wx = rx; wy = ry
                            }
                            val texX = floorMod(floor(wx).toInt(), flat.width)
                            val texY = floorMod(floor(wy).toInt(), flat.height)
                            val ti = texY * flat.width + texX
                            val shaded = if (flatTr[ti]) 0.toByte()
                                else shadeMap[flatPx[ti].toInt() and 0xFF]
                            fbPx[fbIdx] = if (tint != null) {
                                tint[shaded.toInt() and 0xFF]
                            } else shaded
                        }
                        fbIdx++
                    }
                }
            }
        }

        private fun drawSky(plane: Visplane) {
            // SKYDEFS (M9): flatmapping wins, then per-sector sky
            // texture name, then the reserved F_SKY1 default chain.
            // No SKYDEFS = exact M1 sky path (golden frames hold).
            val skyDef = skyDefs?.skyForFlat(plane.flat)
                ?: plane.skyTexture?.let { skyDefs?.skyNamed(it) }
            // SVULSKY1 (R11 lane03) is the last-resort sky for
            // original-assets-only packs with no SKY1-SKY4 lump; it
            // can never shadow a commercial/episode sky.
            // Episode sky (lane07): the map's own episode sky wins over
            // first-present, which always picked SKY1 in a full IWAD and
            // showed the E1 sky on every episode. Transfer/SKYDEFS
            // skies above still outrank the episode default.
            val episodeSky = skyTextureForMap(map.name)
            val skyTex = plane.skyTexture?.let { gfx.texture(it) }
                ?: skyDef?.let { gfx.texture(it.name) }
                ?: episodeSky?.takeIf { gfx.hasTexture(it) }?.let { gfx.texture(it) }
                ?: listOf("SKY1", "SKY2", "SKY3", "SKY4", "SVULSKY1")
                    .firstOrNull { gfx.hasTexture(it) }?.let { gfx.texture(it) }
                ?: Surface.checker("SKY")
            val fire = if (skyDef?.type == 1 && skyDef.firePalette.isNotEmpty()) {
                // fireUpdateTics coerced >= 1: the parser enforces
                // updatetime > 0, but a directly-constructed SkyDef
                // with 0/negative must not divide-by-zero the render.
                fireSkyFor(skyDef.name, skyDef.firePalette, tic / skyDef.fireUpdateTics.coerceAtLeast(1))
            } else null
            val fgTex = skyDef?.foreground?.let { gfx.texture(it.name) }
            for (x in plane.minX..plane.maxX) {
                val top = plane.top[x]; val bottom = plane.bottom[x]
                if (bottom < top) continue
                // R72 device-bug fix: screen-right is DECREASING
                // world angle here. The camera right vector is
                // (sin, -cos), so a world direction theta lands at
                // x = center - focal*tan(theta - facing); inverting
                // gives theta = facing - atan((x-center)/focal).
                // The old plus sign mirrored the sky and made it pan
                // WITH the turn instead of staying world-locked.
                // SKYDEFS and foreground u derive from viewAngle, so
                // they inherit the correction.
                val viewAngle = cam.angleDegrees -
                    Math.toDegrees(atan((x - width / 2) / focal))
                // Default sky wraps 360 degrees over 1024 texels
                // (documented); SKYDEFS scale/scroll adjust from there.
                val scaleX = skyDef?.scaleX ?: 1.0
                val scrollX = (skyDef?.scrollX ?: 0.0) * tic
                var u = floorMod(
                    floor(viewAngle / 360.0 * 1024.0 * scaleX + scrollX).toInt(),
                    skyTex.width
                )
                if (skyDef == null) {
                    u = floorMod(
                        floor(viewAngle / 360.0 * skyTex.width * 4).toInt(), skyTex.width
                    )
                }
                if (plane.skyFlipped) u = skyTex.width - 1 - u
                for (y in top..bottom) {
                    val v = if (skyDef == null) {
                        // R72: anchor the documented sky midpoint
                        // (v=100) at the horizon, same shape as the
                        // SKYDEFS branch below (mid 100, scaleY 1).
                        // The old y*128/200 stretch cut the sky at
                        // mid-height and slid it with viewport height.
                        floorMod(
                            floor(100.0 + (y - height / 2.0) * 200.0 / height).toInt(),
                            skyTex.height,
                        )
                    } else {
                        // Midpoint 100 default; scroll/scale per spec
                        // shape (units labeled approximation).
                        val vv = skyDef.mid + (y - height / 2) * skyDef.scaleY * 200.0 / height +
                            skyDef.scrollY * tic
                        floorMod(floor(vv).toInt(), skyTex.height)
                    }
                    fb[x, y] = if (fire != null) fire.pixel(u, v)
                        else skyTex.pixel(u, v)
                    // Foreground layer (type 2): transparent texels
                    // let the base sky show through.
                    if (fgTex != null && skyDef?.foreground != null) {
                        val fg = skyDef.foreground
                        val fu = floorMod(
                            floor(viewAngle / 360.0 * 1024.0 * fg.scaleX +
                                fg.scrollX * tic).toInt(), fgTex.width)
                        val fv = floorMod(
                            floor(fg.mid + (y - height / 2) * fg.scaleY * 200.0 / height +
                                fg.scrollY * tic).toInt(), fgTex.height)
                        if (!fgTex.isTransparent(fu, fv)) {
                            fb[x, y] = fgTex.pixel(fu, fv)
                        }
                    }
                }
            }
        }

        private fun drawMaskedAndSprites() {
            data class Drawable(val depth: Double, val draw: () -> Unit)
            val drawables = mutableListOf<Drawable>()
            // Group masked columns by (texture, spanTop approx) — draw per column,
            // sorted far-to-near with sprites.
            for (m in masked) {
                drawables += Drawable(m.depth) {
                    drawWallColumn(
                        m.x, m.top, m.bottom, m.spanTop, m.vTop, m.scale, m.u,
                        m.texture, m.shade, m.xOffset, m.yOffset, m.translucent,
                        solid = false, colormapName = m.colormapName,
                        tileY = false,
                    )
                }
            }
            for (thing in map.things) {
                if (thing.type in setOf(1, 2, 3, 4, 11, 14)) continue
                val prefix = thing.spritePrefix?.takeIf { it.isNotEmpty() }
                    ?: SPRITE_PREFIX[thing.type] ?: continue
                val rx = thing.x - cam.x; val ry = thing.y - cam.y
                val depth = rx * fwdX + ry * fwdY
                // Near cull at the wall near-plane (1u), not 8u:
                // point-blank monsters/pickups vanished at melee
                // range (lane08). drawSprite column/row clamps bound
                // the work at any scale.
                if (depth < 1.0) continue
                val lateral = rx * rightX + ry * rightY
                val rel = ((thing.angle - (cam.angleDegrees + 180.0)) % 360.0 + 360.0) % 360.0
                val rotation = (rel / 45.0).roundToInt() % 8 + 1
                // Sprite state (lane07): simulator render copy carries
                // the animation frame (idle/chase/pain/attack/dead or
                // exact DEH frame), base z (flyers, lifts, drops) and
                // full-bright. Authored/static things keep frame A.
                // Animated decor/pickups cycle A-D from the render tic.
                val cycle = ANIMATED_FRAMES[prefix]
                val frame = when {
                    thing.spriteFrame == 'A' && thing.spritePrefix == null &&
                        STATIC_FRAME.containsKey(thing.type) ->
                        STATIC_FRAME.getValue(thing.type)
                    thing.spriteFrame == 'A' && cycle != null && tic > 0 ->
                        'A' + (tic / 8) % cycle
                    else -> thing.spriteFrame
                }
                // Missing frame lump -> frame A, never invisible.
                val (surface, mirrored) = gfx.sprite(prefix, frame, rotation)
                    ?: gfx.sprite(prefix, 'A', rotation) ?: continue
                val sector = map.sectorAt(thing.x, thing.y)
                // Ceiling-hung decor (lane B5): top anchors to ceiling.
                val floorZ = if (thing.type in CEILING_HUNG && sector != null) {
                    (sector.ceilingHeight - surface.topOffset).toDouble()
                } else {
                    thing.spriteZ ?: (sector?.floorHeight ?: 0).toDouble()
                }
                val light = sector?.lightLevel ?: 255
                val bright = thing.fullBright
                // Spectre (editor 58) is partially invisible: fuzz,
                // never solid texels (R41 audit — it drew as a plain
                // demon). Keyed on type, not prefix: a DEH sprite
                // swap keeps the monster's fuzz. Demon (3002) and
                // dead-demon decor (21) stay solid.
                val fuzz = thing.type == 58
                drawables += Drawable(depth) {
                    drawSprite(surface, mirrored, depth, lateral, floorZ, light, bright, fuzz)
                }
            }
            drawables.sortByDescending { it.depth }
            drawables.forEach { it.draw() }
        }

        private fun drawSprite(
            surface: Surface, mirrored: Boolean, depth: Double,
            lateral: Double, floorZ: Double, light: Int,
            fullBright: Boolean = false, fuzz: Boolean = false,
        ) {
            val scale = focal / depth
            val centerX = width / 2 + focal * lateral / depth
            val leftX = centerX - surface.leftOffset * scale
            val topY = horizon - (floorZ + surface.topOffset - eyeZ) * scale
            val shade = if (fullBright) 0 else shadeIndex(light, depth)
            val xStart = max(floor(leftX).toInt(), 0)
            val xEnd = min((leftX + surface.width * scale).roundToInt() - 1, width - 1)
            for (x in xStart..xEnd) {
                var clipTop = 0; var clipBottom = height - 1
                for (ds in drawSegs) {
                    if (x !in ds.x1..ds.x2) continue
                    val dsScale = ds.scales[x - ds.x1]
                    if (dsScale > scale) { // wall closer than sprite
                        clipTop = max(clipTop, ds.topClip[x - ds.x1])
                        clipBottom = min(clipBottom, ds.bottomClip[x - ds.x1])
                    }
                }
                var texX = floor((x - leftX) / scale).toInt()
                if (mirrored) texX = surface.width - 1 - texX
                if (texX !in 0 until surface.width) continue
                val yStart = max(floor(topY).toInt(), clipTop)
                val yEnd = min((topY + surface.height * scale).roundToInt() - 1, clipBottom)
                // Fuzz reads the background it displaces; snapshot
                // the column first so a displaced write never feeds
                // the next pixel (no vertical smear cascade).
                val bgColumn = if (fuzz) IntArray(height) { fb[x, it] } else null
                for (y in yStart..yEnd) {
                    val texY = floor((y - topY) / scale).toInt()
                    if (texY !in 0 until surface.height) continue
                    if (!surface.isTransparent(texX, texY)) {
                        fb[x, y] = if (bgColumn != null) {
                            // Documented fuzz shape: background pixel
                            // displaced vertically by a small
                            // pseudo-random offset, darkened through
                            // a fixed dim colormap step (6). Offset is
                            // a deterministic hash of (x, y, tic) —
                            // cosmetic only, never playsim RNG — so
                            // the shimmer animates with tic and a
                            // given tic always renders identically.
                            var h = (x * 374761393) xor (y * 668265263) xor (tic * 2246822519.toInt())
                            h = (h xor (h ushr 13)) * 1274126177
                            val offset = ((h xor (h ushr 16)) and Int.MAX_VALUE) % 3 - 1
                            val srcY = (y + offset).coerceIn(0, height - 1)
                            gfx.shade(bgColumn[srcY], 6)
                        } else {
                            gfx.shade(surface.pixel(texX, texY), shade)
                        }
                    }
                }
            }
        }

        private fun floorMod(v: Int, m: Int): Int = ((v % m) + m) % m
    }
}
