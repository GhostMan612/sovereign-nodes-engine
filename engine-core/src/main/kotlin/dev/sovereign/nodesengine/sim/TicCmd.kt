package dev.sovereign.nodesengine.sim

/**
 * Per-tic player input (M2-1). The playsim consumes exactly one TicCmd
 * per tic at 35 tics/sec; rendering is decoupled and never feeds back.
 *
 * Ranges follow the documented demo ticcmd fields (DoomWiki demo
 * format article): forward/side are signed bytes, walk 25 / run 50
 * forward, 24 / 40 strafe. Turn is our extension: hundredths of a
 * degree per tic (vanilla demo angleturn is a coarser byte; byte-level
 * demo compatibility is assessed in docs/phase01/M2-VERIFICATION.md,
 * not claimed here).
 *
 * Source log: docs/clean-room/SOURCE-LOG.md.
 */
data class TicCmd(
    val forward: Int = 0,   // -50..50 (negative = backward)
    val side: Int = 0,      // -40..40 (positive = strafe right)
    val turn: Int = 0,      // hundredths of a degree; positive = left (CCW)
    val buttons: Int = 0,
) {
    val use: Boolean get() = buttons and BUTTON_USE != 0
    val fire: Boolean get() = buttons and BUTTON_FIRE != 0
    /** Weapon slot selected this tic (1..7), 0 = no switch. M3. */
    val weaponSlot: Int get() = (buttons shr BUTTON_WEAPON_SHIFT) and 0x0F

    fun clamped(): TicCmd = TicCmd(
        forward.coerceIn(-50, 50), side.coerceIn(-40, 40),
        turn.coerceIn(-1800, 1800), buttons and 0xFF,
    )

    companion object {
        const val BUTTON_USE = 0x01
        const val BUTTON_FIRE = 0x02
        const val BUTTON_WEAPON_SHIFT = 2
        fun weaponButton(slot: Int): Int = (slot and 0x0F) shl BUTTON_WEAPON_SHIFT
        val EMPTY = TicCmd()
    }
}

/**
 * Deterministic RNG for the playsim. A 32-bit LCG with published
 * Numerical Recipes constants — our own choice, not a copied table.
 * Playsim and cosmetic streams are separate instances; cosmetic draws
 * can never desync the simulation.
 */
class DeterministicRng(seed: Int) {
    var state: Int = if (seed == 0) 0x2545F491 else seed
        private set

    /** Save/load restore (M4-5). */
    fun restoreState(value: Int) { state = if (value == 0) 0x2545F491 else value }

    fun next(): Int {
        state = state * 1664525 + 1013904223
        return state
    }

    /** 0..255, like the documented byte-sized random draws. */
    fun nextByte(): Int = (next() ushr 24) and 0xFF

    fun nextInt(bound: Int): Int =
        if (bound <= 0) 0 else ((next().toLong() and 0xFFFFFFFFL) % bound).toInt()
}

/**
 * Recorded input stream: seed + skill + ticcmds. Own format ("SNTC"
 * v2; v1 streams decode with skill 4), documented here; replaying it
 * through the simulator must reproduce the identical state hash
 * (M2-1 acceptance).
 *
 * Layout: magic 4B, version u8, skill u8, seed i32 LE, count i32 LE,
 * then per tic: forward i8, side i8, turn i16 LE, buttons u8.
 */
object TicStream {
    private val MAGIC = byteArrayOf('S'.code.toByte(), 'N'.code.toByte(), 'T'.code.toByte(), 'C'.code.toByte())
    const val VERSION = 2

    fun encode(seed: Int, cmds: List<TicCmd>, skill: Int = 4): ByteArray {
        val out = ByteArray(14 + cmds.size * 5)
        MAGIC.copyInto(out)
        out[4] = VERSION.toByte()
        out[5] = skill.coerceIn(1, 5).toByte()
        putLe32(out, 6, seed)
        putLe32(out, 10, cmds.size)
        cmds.forEachIndexed { i, cmd ->
            val c = cmd.clamped()
            val o = 14 + i * 5
            out[o] = c.forward.toByte()
            out[o + 1] = c.side.toByte()
            out[o + 2] = (c.turn and 0xFF).toByte()
            out[o + 3] = ((c.turn shr 8) and 0xFF).toByte()
            out[o + 4] = c.buttons.toByte()
        }
        return out
    }

    sealed interface Result {
        data class Ok(val seed: Int, val cmds: List<TicCmd>, val skill: Int = 4) : Result
        data class Err(val message: String) : Result
    }

    fun decode(bytes: ByteArray): Result {
        if (bytes.size < 13) return Result.Err("stream too small: ${bytes.size}")
        if (!bytes.copyOfRange(0, 4).contentEquals(MAGIC)) return Result.Err("bad magic")
        val version = bytes[4].toInt()
        if (version != 1 && version != VERSION) {
            return Result.Err("unsupported version $version")
        }
        val header = if (version == 1) 13 else 14
        val skill = if (version == 1) 4 else bytes[5].toInt().coerceIn(1, 5)
        val seed = le32(bytes, header - 8)
        val count = le32(bytes, header - 4)
        if (count < 0 || count > 10_000_000) return Result.Err("bad count $count")
        if (bytes.size < header + count * 5) {
            return Result.Err("truncated: ${bytes.size} for $count tics")
        }
        val cmds = (0 until count).map { i ->
            val o = header + i * 5
            val turnRaw = (bytes[o + 2].toInt() and 0xFF) or ((bytes[o + 3].toInt() and 0xFF) shl 8)
            TicCmd(
                forward = bytes[o].toInt(),
                side = bytes[o + 1].toInt(),
                turn = if (turnRaw >= 0x8000) turnRaw - 0x10000 else turnRaw,
                buttons = bytes[o + 4].toInt() and 0xFF,
            ).clamped()
        }
        return Result.Ok(seed, cmds, skill)
    }

    private fun putLe32(out: ByteArray, offset: Int, value: Int) {
        out[offset] = (value and 0xFF).toByte()
        out[offset + 1] = ((value shr 8) and 0xFF).toByte()
        out[offset + 2] = ((value shr 16) and 0xFF).toByte()
        out[offset + 3] = ((value shr 24) and 0xFF).toByte()
    }

    private fun le32(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
}
