package dev.sovereign.nodesengine.core

import kotlin.math.abs
import kotlin.math.hypot

/**
 * M11 touch gesture pads (replaces M4 button zones): virtual move
 * stick + look drag + press/release buttons, normalized to the same
 * ticcmd ranges as keyboard/gamepad (forward -50..50, side -40..40,
 * turn delta per tic). Pure logic, JVM-testable; Android feeds raw
 * MotionEvent coordinates, sim only ever sees TicCmd at tic
 * boundaries (Codex Brain fps-input/director determinism).
 */
class VirtualStick(
    private val radiusPx: Float = 120f,
    private val deadzone: Float = 0.15f,
) {
    private var originX = 0f
    private var originY = 0f
    var active: Boolean = false
        private set
    /** Normalized -1..1, deadzoned and clamped to the unit circle. */
    var x: Float = 0f
        private set
    var y: Float = 0f
        private set

    fun onDown(px: Float, py: Float) {
        originX = px; originY = py; active = true; x = 0f; y = 0f
    }

    fun onMove(px: Float, py: Float) {
        if (!active) return
        var dx = (px - originX) / radiusPx
        var dy = (py - originY) / radiusPx
        val mag = hypot(dx, dy)
        if (mag > 1f) { dx /= mag; dy /= mag }
        x = if (abs(dx) < deadzone) 0f else dx
        y = if (abs(dy) < deadzone) 0f else dy
    }

    fun onUp() {
        active = false; x = 0f; y = 0f
    }

    /** TicCmd forward units (stick up = forward). */
    fun forwardUnits(): Int = (-y * 50f).toInt().coerceIn(-50, 50)
    fun sideUnits(): Int = (x * 40f).toInt().coerceIn(-40, 40)
}

/** Look drag: horizontal drag accumulates turn delta, consumed per tic. */
class LookPad(private val turnPerPixel: Float = 4f) {
    private var lastX = 0f
    var active: Boolean = false
        private set
    private var pendingTurn = 0

    fun onDown(px: Float) { lastX = px; active = true }

    fun onMove(px: Float) {
        if (!active) return
        // Drag right turns right (negative in engine turn convention,
        // matching Q/E keys: Q left = +300, E right = -300).
        pendingTurn += (-(px - lastX) * turnPerPixel).toInt()
        lastX = px
    }

    fun onUp() { active = false }

    /** Consume accumulated turn for one tic. */
    fun consumeTurn(): Int {
        val turn = pendingTurn.coerceIn(-1200, 1200)
        pendingTurn = 0
        return turn
    }
}

/** Press/release button (fire/use): held state, never toggle-latched. */
class PadButton {
    var held: Boolean = false
        private set
    fun onDown() { held = true }
    fun onUp() { held = false }
    fun releaseAll() { held = false }
}
