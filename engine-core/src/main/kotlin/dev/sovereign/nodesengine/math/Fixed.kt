package dev.sovereign.nodesengine.math

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * 16.16 fixed-point arithmetic and fine-angle trigonometry.
 * Source log: docs/clean-room/SOURCE-LOG.md. Tables are GENERATED from
 * kotlin.math at init (documented formulas), never copied table data.
 * Float use is confined to table generation and camera setup; the
 * renderer's per-column paths are integer/fixed where practical, and
 * every remaining float path is documented in Renderer.kt.
 */
@JvmInline
value class Fixed(val raw: Int) : Comparable<Fixed> {
    operator fun plus(o: Fixed) = Fixed(raw + o.raw)
    operator fun minus(o: Fixed) = Fixed(raw - o.raw)
    operator fun unaryMinus() = Fixed(-raw)
    /** 16.16 * 16.16 via 64-bit intermediate; overflow wraps (defined). */
    operator fun times(o: Fixed) = Fixed(((raw.toLong() * o.raw.toLong()) shr 16).toInt())
    operator fun div(o: Fixed): Fixed =
        if (o.raw == 0) Fixed(if (raw >= 0) Int.MAX_VALUE else Int.MIN_VALUE)
        else Fixed(((raw.toLong() shl 16) / o.raw.toLong()).toInt())
    override fun compareTo(other: Fixed) = raw.compareTo(other.raw)
    fun toIntFloor() = raw shr 16
    fun toDouble() = raw / 65536.0
    companion object {
        val ZERO = Fixed(0)
        val ONE = Fixed(65536)
        fun fromInt(v: Int) = Fixed(v shl 16)
        fun fromDouble(v: Double) = Fixed((v * 65536.0).toInt())
    }
}

/** Binary angle: full circle = 2^32 units, 0 = east, increasing CCW. */
object Angles {
    const val FINE_COUNT = 8192
    // D5 round 11: documented inaccurate trig table — each of the
    // 8192 fine-angle entries is generated at the MIDDLE of its
    // angle interval (half a fine step offset), truncated to
    // 16.16, so orthogonal movement is never exact (DoomWiki
    // "Inaccurate trigonometry table" prose). Generated from the
    // documented formula, never copied table data.
    private val fineSin = IntArray(FINE_COUNT) { i ->
        (sin((i + 0.5) * 2.0 * PI / FINE_COUNT) * 65536.0).toInt()
    }
    private val fineTan = IntArray(FINE_COUNT / 4) { i ->
        // D5 round 12: tangent table (2048 entries over [0, 90deg))
        // uses the same documented interval-midpoint generation as
        // the sine table (DoomWiki "Inaccurate trigonometry table":
        // for all ranges the middle value generates the entry).
        // Last entries clamp to avoid infinities.
        val t = tan((i + 0.5) * 2.0 * PI / FINE_COUNT)
        (t.coerceIn(-32767.0, 32767.0) * 65536.0).toInt()
    }

    fun fromDegrees(deg: Double): Int = (deg / 360.0 * 4294967296.0).toLong().toInt()
    fun toDegrees(angle: Int): Double = (angle.toLong() and 0xFFFFFFFFL) * 360.0 / 4294967296.0

    fun sin(angle: Int): Fixed = Fixed(fineSin[(angle ushr 19) and (FINE_COUNT - 1)])
    fun cos(angle: Int): Fixed = sin(angle + (1 shl 30))
    fun tan(angle: Int): Fixed {
        val idx = (angle ushr 19) and (FINE_COUNT - 1)
        val quad = idx / (FINE_COUNT / 4)
        val within = idx % (FINE_COUNT / 4)
        val v = when (quad) {
            0 -> fineTan[within]
            1 -> -fineTan[(FINE_COUNT / 4 - 1 - within).coerceAtLeast(0)]
            2 -> fineTan[within]
            else -> -fineTan[(FINE_COUNT / 4 - 1 - within).coerceAtLeast(0)]
        }
        return Fixed(v)
    }

    /** Point-on-side for a partition line: >0 left, <0 right, 0 on line. */
    fun pointOnSide(px: Int, py: Int, x: Int, y: Int, dx: Int, dy: Int): Long =
        dx.toLong() * (py - y) - dy.toLong() * (px - x)

    fun pointInBox(px: Int, py: Int, top: Int, bottom: Int, left: Int, right: Int): Boolean =
        px in left..right && py in bottom..top
}
