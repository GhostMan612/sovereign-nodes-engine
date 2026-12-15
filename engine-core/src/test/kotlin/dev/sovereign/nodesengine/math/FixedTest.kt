package dev.sovereign.nodesengine.math

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs

class FixedTest {
    @Test
    fun `fixed point arithmetic and round trip`() {
        assertEquals(Fixed.fromInt(3), Fixed.fromInt(1) + Fixed.fromInt(2))
        assertEquals(Fixed.fromDouble(1.5), Fixed.fromInt(3) / Fixed.fromInt(2))
        assertEquals(Fixed.fromDouble(6.0), Fixed.fromDouble(1.5) * Fixed.fromInt(4))
        assertEquals(2, Fixed.fromDouble(2.75).toIntFloor())
        assertEquals(-3, Fixed.fromDouble(-2.25).toIntFloor())
        // Division by zero is defined, not a crash.
        assertEquals(Int.MAX_VALUE, (Fixed.ONE / Fixed.ZERO).raw)
    }

    @Test
    fun `generated trig tables satisfy identities`() {
        for (deg in 0 until 360 step 7) {
            val angle = Angles.fromDegrees(deg.toDouble())
            val s = Angles.sin(angle).toDouble()
            val c = Angles.cos(angle).toDouble()
            assertTrue(abs(s * s + c * c - 1.0) < 0.01, "sin^2+cos^2 at $deg")
        }
        assertTrue(abs(Angles.sin(Angles.fromDegrees(90.0)).toDouble() - 1.0) < 0.01)
        assertTrue(abs(Angles.cos(Angles.fromDegrees(0.0)).toDouble() - 1.0) < 0.01)
        assertTrue(abs(Angles.tan(Angles.fromDegrees(45.0)).toDouble() - 1.0) < 0.05)
    }

    @Test
    fun `D5r11 trig entries generated at interval midpoint`() {
        // Documented inaccurate table: entry 0 is sin of half a
        // fine step (25 raw), not sin(0); facing east, cosine is
        // 65535, not 65536 — orthogonal movement is never exact.
        assertEquals(25, Angles.sin(0).raw)
        assertEquals(65535, Angles.cos(0).raw)
    }

    @Test
    fun `D5r12 tangent entries generated at interval midpoint`() {
        // Same documented midpoint generation for the 2048-entry
        // tangent table: tan(0) entry is tan of half a fine step.
        assertEquals(25, Angles.tan(0).raw)
        assertEquals(65586, Angles.tan(Angles.fromDegrees(45.0)).raw)
    }

    @Test
    fun `point on side and box tests`() {
        // Partition heading north at x=128: east point is right (negative).
        assertTrue(Angles.pointOnSide(256, 0, 128, -128, 0, 256) < 0)
        assertTrue(Angles.pointOnSide(0, 0, 128, -128, 0, 256) > 0)
        assertTrue(Angles.pointInBox(0, 0, 128, -128, -128, 128))
        assertTrue(!Angles.pointInBox(256, 0, 128, -128, -128, 128))
    }
}
