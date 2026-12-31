package dev.sovereign.nodesengine.sim

/**
 * Per-tic player input (M2-1). The playsim consumes exactly one TicCmd
 * per tic at 35 tics/sec; rendering is decoupled and never feeds back.
 *
 * Ranges follow the documented demo ticcmd fields (DoomWiki demo
 * format article): forward/side are signed bytes, walk 25 / run 50
 * forward, 24 / 40 strafe (50 side is SR50, documented). Turn is
 * hundredths of a degree per tic for live input; [turnByte] carries
 * the exact vanilla demo angleturn byte (1/256 turn per unit) when
 * the command came from a demo, and the simulator prefers it (D5).
 *
 * Source log: docs/clean-room/SOURCE-LOG.md.
 */
data class TicCmd(
    val forward: Int = 0,   // -50..50 (negative = backward)
    val side: Int = 0,      // -50..50 (positive = strafe right; 40 run, 50 SR50)
    val turn: Int = 0,      // hundredths of a degree; positive = left (CCW)
    val buttons: Int = 0,
    /** Exact demo angleturn byte (-128..127), null for live input. */
    val turnByte: Int? = null,
) {
    val use: Boolean get() = buttons and BUTTON_USE != 0
    val fire: Boolean get() = buttons and BUTTON_FIRE != 0
    /** Weapon slot selected this tic (1..8), 0 = no switch. M3/D5. */
    val weaponSlot: Int get() = (buttons shr BUTTON_WEAPON_SHIFT) and 0x0F

    fun clamped(): TicCmd = TicCmd(
        forward.coerceIn(-50, 50), side.coerceIn(-50, 50),
        turn.coerceIn(-1800, 1800), buttons and 0xFF,
        turnByte?.coerceIn(-128, 127),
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
 * Deterministic RNG for the playsim (D5 exact-constant fix).
 *
 * Documented behavior (DoomWiki "Pseudorandom number generator"
 * prose): a fixed 256-byte table walked by an index that advances
 * by one (wrapping) before each read; separate playsim/cosmetic
 * indexes; indexes reset to zero at level start so demos replay.
 * The article also documents that the table values are the output
 * of an LCG, multiplier 134775813, increment 1, modulo 2^24.
 *
 * The table here is GENERATED from that documented LCG (state
 * starts at 1, each entry is the state's high byte, then the state
 * steps) — no table was copied from any source. The generated
 * sequence's first entries (0, 8, 109, 220, ...) match the values
 * documented in secondary behavioral references, which is how the
 * seed/output-byte choice was verified (D5-VERIFICATION.md).
 *
 * [seed] is the starting index; seed 0 is the documented level
 * reset. Playsim and cosmetic streams are separate instances.
 */
class DeterministicRng(seed: Int) {
    var state: Int = seed and 0xFF
        private set

    /** Save/load restore (M4-5). Pre-D5 saves stored an LCG state;
     *  masking to an index keeps them loadable (sequence differs). */
    fun restoreState(value: Int) { state = value and 0xFF }

    fun nextByte(): Int {
        state = (state + 1) and 0xFF
        return TABLE[state]
    }

    fun next(): Int = nextByte()

    /** Documented dice shape: byte draw modulo the bound. Bounds
     *  over 256 (engine extensions only) combine two draws. */
    fun nextInt(bound: Int): Int = when {
        bound <= 0 -> 0
        bound <= 256 -> nextByte() % bound
        else -> ((nextByte() shl 8) or nextByte()) % bound
    }

    companion object {
        /** Generated from the documented LCG; see class doc. */
        val TABLE: IntArray = IntArray(256).also { table ->
            var s = 1
            for (i in 0 until 256) {
                table[i] = (s shr 16) and 0xFF
                s = ((134775813L * s + 1) and 0xFFFFFF).toInt()
            }
        }
    }
}

/**
 * Recorded input stream: seed + skill + ticcmds. Own format ("SNTC"
 * v3; v1 streams decode with skill 4, v1/v2 per-tic records decode
 * as written), documented here; replaying it through the simulator
 * must reproduce the identical state hash (M2-1 acceptance).
 *
 * Layout: magic 4B, version u8, skill u8, seed i32 LE, count i32 LE,
 * then per tic: forward i8, side i8, turn i16 LE, buttons u8, and
 * (v3) turnBytePlus i16 LE: 0 = no exact demo angleturn byte, else
 * turnByte + 129 (1..256). v1/v2 dropped [TicCmd.turnByte] and
 * clamped move/turn to the live-input range, so a recorded demo
 * playback replayed with a different turn (hash divergence); v3
 * preserves every field the simulator reads, exactly.
 */
object TicStream {
    private val MAGIC = byteArrayOf('S'.code.toByte(), 'N'.code.toByte(), 'T'.code.toByte(), 'C'.code.toByte())
    const val VERSION = 3

    fun encode(seed: Int, cmds: List<TicCmd>, skill: Int = 4): ByteArray {
        require(skill in 1..5) { "SNTC skill $skill" }
        val out = ByteArray(14 + cmds.size * 7)
        MAGIC.copyInto(out)
        out[4] = VERSION.toByte()
        out[5] = skill.toByte()
        putLe32(out, 6, seed)
        putLe32(out, 10, cmds.size)
        cmds.forEachIndexed { i, cmd ->
            // Preserve the full recorded range (demo move bytes,
            // demo turn hundredths, exact angleturn byte); the
            // simulator applies its own clamping on tick, so
            // replay sees exactly what the live run saw.
            val o = 14 + i * 7
            out[o] = cmd.forward.coerceIn(-128, 127).toByte()
            out[o + 1] = cmd.side.coerceIn(-128, 127).toByte()
            val turn = cmd.turn.coerceIn(-32768, 32767)
            out[o + 2] = (turn and 0xFF).toByte()
            out[o + 3] = ((turn shr 8) and 0xFF).toByte()
            out[o + 4] = (cmd.buttons and 0xFF).toByte()
            val turnBytePlus = cmd.turnByte
                ?.let { it.coerceIn(-128, 127) + 129 } ?: 0
            out[o + 5] = (turnBytePlus and 0xFF).toByte()
            out[o + 6] = ((turnBytePlus shr 8) and 0xFF).toByte()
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
        if (version !in 1..VERSION) {
            return Result.Err("unsupported version $version")
        }
        val header = if (version == 1) 13 else 14
        val skill = if (version == 1) 4 else bytes[5].toInt()
        if (skill !in 1..5) return Result.Err("bad skill $skill")
        val seed = le32(bytes, header - 8)
        val count = le32(bytes, header - 4)
        if (count < 0 || count > 10_000_000) return Result.Err("bad count $count")
        val recordSize = if (version == 3) 7 else 5
        if (bytes.size != header + count * recordSize) {
            return Result.Err(
                "size ${bytes.size} != $header + $count*$recordSize " +
                    "(truncated or trailing bytes)")
        }
        val cmds = ArrayList<TicCmd>(count)
        for (i in 0 until count) {
            val o = header + i * recordSize
            val turnRaw = (bytes[o + 2].toInt() and 0xFF) or ((bytes[o + 3].toInt() and 0xFF) shl 8)
            val turn = if (turnRaw >= 0x8000) turnRaw - 0x10000 else turnRaw
            val forward = bytes[o].toInt()
            val side = bytes[o + 1].toInt()
            if (version < 3) {
                // v1/v2 encoder clamped to the live range; an
                // out-of-range record is corruption, not input
                // to silently clamp into a different replay.
                if (forward !in -50..50 || side !in -50..50 ||
                    turn !in -1800..1800
                ) return Result.Err("tic $i out of v$version range")
                cmds += TicCmd(forward, side, turn,
                    bytes[o + 4].toInt() and 0xFF)
            } else {
                val turnBytePlus = (bytes[o + 5].toInt() and 0xFF) or
                    ((bytes[o + 6].toInt() and 0xFF) shl 8)
                if (turnBytePlus !in 0..256) {
                    return Result.Err("tic $i bad turnBytePlus $turnBytePlus")
                }
                cmds += TicCmd(forward, side, turn,
                    bytes[o + 4].toInt() and 0xFF,
                    turnByte = if (turnBytePlus == 0) null
                        else turnBytePlus - 129)
            }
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
