package dev.sovereign.nodesengine.audio

/**
 * Round-5 OGG route (19 Dec 2026): Deck A (Aubrey Hodges PSX
 * ambience, psxtcmus OGG) plays through the sovereign pure-Kotlin
 * Vorbis decoder ([SovereignOggDeckPlayer], a [PullDeckPlayer])
 * summed into the engine render bus, replacing the round-2
 * Android MediaPlayer route (spec:
 * docs/phase01/MUSIC-DECK-OGG-ROUTE.md). Deck B (classic
 * MUS/MIDI) stays on the same bus. Fail-closed: a track the
 * sovereign decoder refuses (unsupported feature, sample-rate
 * mismatch, decode error) marks Deck A failed and the router
 * slews to classic-full — there is no off-bus fallback player.
 *
 * Bus honesty: pull-deck PCM joins the engine sum before the
 * true-peak limiter, so the single-bus -1.5 dBTP ceiling covers
 * Deck A exactly as it covers Deck B and SFX. A legacy push
 * [StreamDeckPlayer] (off-bus, e.g. a platform player in a test
 * or future shell) is still gain-capped by
 * [DeckRouter.STREAM_HEADROOM] as an approximation, and
 * [DeckRouter.streamOnBus] reports which truth applies.
 * Cosmetic-only throughout: nothing here reads/writes playsim
 * state, saves, or demos; gains derive from
 * [MusicDeckController] integer state.
 *
 * Payload rule: OGG bytes arrive only from the personal baked pack
 * (manifest role "music", hash-verified, git-ignored assets).
 * No BYO/import path exists or may be added here.
 */

/**
 * Self-rendering ("push") deck player seam: the player renders
 * itself outside the engine bus (legacy platform-player shape).
 * The sovereign decoder implements [PullDeckPlayer] instead and
 * is summed into the bus by [AudioEngine.render].
 *
 * All calls are host-thread, cosmetic, and must fail soft:
 * [start] returns false when the lump cannot play (missing bytes,
 * decoder refusal) and the router falls back to the classic deck.
 * Asynchronous failures after a successful [start] are reported
 * through the implementation's own error callback, which the host
 * forwards to [DeckRouter.markStreamFailed].
 */
interface StreamDeckPlayer {
    /** Start [lump] from the beginning. False = cannot play it. */
    fun start(lump: String, loop: Boolean): Boolean
    fun stop()
    /** Linear amplitude scalar 0..1, applied live (crossfade). */
    fun setGain(gain: Double)
    /** Pause freezes position; resume continues where it froze. */
    fun setPaused(paused: Boolean)
    val playing: Boolean
    val lumpName: String?
}

/**
 * Pull deck player seam: decoded PCM is summed into the engine
 * render bus by [AudioEngine.render] before the true-peak
 * limiter, restoring the one-bus -1.5 dBTP guarantee for Deck A.
 *
 * Contract: [renderInto] sums up to [frames] interleaved stereo
 * frames into `out` at [gain] (the router's stream render gain —
 * the stored [StreamDeckPlayer.setGain] scalar is NOT applied a
 * second time) and returns frames written; a short return means
 * end of track or failure, distinguished by [failed]. PCM is at
 * [sampleRate]; the engine only sums a deck whose rate matches
 * its own (the sovereign deck also refuses a mismatched track at
 * [StreamDeckPlayer.start], so a wrong-rate bake fails closed to
 * classic instead of playing at the wrong pitch/speed — no
 * resampler exists in this stage, labeled UNTESTED need).
 * [failed] is true only after a decode error, never on natural
 * end-of-track, so the engine can forward real failures to
 * [DeckRouter.markStreamFailed] without killing a finished
 * play-once track's router state.
 */
interface PullDeckPlayer : StreamDeckPlayer {
    /** PCM sample rate of the current track; 0 before start. */
    val sampleRate: Int
    /** True after a mid-track decode error (not natural end). */
    val failed: Boolean
    fun renderInto(out: FloatArray, frames: Int, gain: Double): Int
}

/** Classic deck sink: engine-rendered MUS/MIDI (Deck B). */
interface ClassicDeckSink {
    fun start(lump: String, loop: Boolean): Boolean
    fun stop()
}

// ---------------------------------------------------------------- OGG probe

sealed interface OggError {
    data class TooSmall(val size: Int) : OggError
    data class BadCapture(val at: Int) : OggError
    data class BadVersion(val at: Int, val version: Int) : OggError
    data class Truncated(val at: Int) : OggError
    data class BadCrc(val page: Int) : OggError
    data class UnsupportedCodec(val magic: String) : OggError
    data class BadVorbisHeader(val why: String) : OggError
}

sealed interface OggResult {
    data class Ok(val info: OggInfo) : OggResult
    data class Err(val error: OggError) : OggResult
}

data class OggInfo(
    val channels: Int,
    val sampleRate: Int,
    /** From the last page granule position; -1 when unknown. */
    val durationFrames: Long,
    val pages: Int,
) {
    val durationSeconds: Double
        get() = if (durationFrames < 0 || sampleRate <= 0) -1.0
            else durationFrames.toDouble() / sampleRate
}

/**
 * Ogg/Vorbis container probe (documented format): page framing,
 * per-page CRC (Ogg polynomial 0x04c11db7, non-reflected), first
 * packet reassembly, Vorbis identification header, granule
 * duration. This is NOT a decoder — it validates baked tracks at
 * pack load so a corrupt/mislabeled file makes Deck A unavailable
 * (classic fallback) instead of failing mid-map in the decoder.
 * Typed errors, bounds-checked, never throws on bad data.
 */
object OggProbe {
    private const val MAX_BYTES = 64 * 1024 * 1024

    private val CRC_TABLE = IntArray(256) { i ->
        var r = i shl 24
        repeat(8) { r = if (r and Int.MIN_VALUE != 0) (r shl 1) xor 0x04c11db7 else r shl 1 }
        r
    }

    /** Ogg page CRC over [data] with the CRC field zeroed by caller. */
    internal fun crc(data: ByteArray, from: Int, until: Int): Int {
        var r = 0
        for (i in from until until) {
            r = (r shl 8) xor CRC_TABLE[((r ushr 24) xor data[i].toInt()) and 0xFF]
        }
        return r
    }

    fun probe(data: ByteArray): OggResult {
        if (data.size < 27) return OggResult.Err(OggError.TooSmall(data.size))
        if (data.size > MAX_BYTES) {
            return OggResult.Err(OggError.BadVorbisHeader("oversize ${data.size}"))
        }
        fun u8(at: Int) = data[at].toInt() and 0xFF
        fun u32le(at: Int): Long {
            var v = 0L; for (i in 0..3) v = v or (u8(at + i).toLong() shl (8 * i)); return v
        }
        fun i64le(at: Int): Long {
            var v = 0L; for (i in 0..7) v = v or (u8(at + i).toLong() shl (8 * i)); return v
        }
        var at = 0
        var page = 0
        var lastGranule = -1L
        val firstPacket = ArrayList<Byte>()
        var firstPacketDone = false
        while (at < data.size) {
            if (data.size - at < 27) return OggResult.Err(OggError.Truncated(at))
            if (!(u8(at) == 'O'.code && u8(at + 1) == 'g'.code &&
                    u8(at + 2) == 'g'.code && u8(at + 3) == 'S'.code)) {
                return OggResult.Err(OggError.BadCapture(at))
            }
            if (u8(at + 4) != 0) return OggResult.Err(OggError.BadVersion(at, u8(at + 4)))
            val granule = i64le(at + 6)
            val storedCrc = u32le(at + 22).toInt()
            val nSeg = u8(at + 26)
            if (data.size - at < 27 + nSeg) return OggResult.Err(OggError.Truncated(at))
            var payload = 0
            for (i in 0 until nSeg) payload += u8(at + 27 + i)
            val pageEnd = at + 27 + nSeg + payload
            if (pageEnd > data.size) return OggResult.Err(OggError.Truncated(at))
            // CRC with the CRC field treated as zero, without copying
            // the page: checksum header, four zero bytes, then rest.
            var r = 0
            fun feed(from: Int, until: Int) {
                for (i in from until until) {
                    r = (r shl 8) xor CRC_TABLE[((r ushr 24) xor data[i].toInt()) and 0xFF]
                }
            }
            feed(at, at + 22)
            repeat(4) { r = (r shl 8) xor CRC_TABLE[(r ushr 24) and 0xFF] }
            feed(at + 26, pageEnd)
            if (r != storedCrc) return OggResult.Err(OggError.BadCrc(page))
            if (granule >= 0) lastGranule = granule
            if (!firstPacketDone) {
                var p = at + 27 + nSeg
                for (i in 0 until nSeg) {
                    val seg = u8(at + 27 + i)
                    // Same packet cap as the demuxer: a first packet
                    // spanning pages must not accumulate unbounded.
                    if (firstPacket.size + seg > 16 * 1024 * 1024) {
                        return OggResult.Err(OggError.BadVorbisHeader(
                            "first packet oversize"))
                    }
                    for (j in 0 until seg) firstPacket += data[p + j]
                    p += seg
                    if (seg < 255) { firstPacketDone = true; break }
                }
            }
            at = pageEnd
            page++
        }
        if (page == 0 || !firstPacketDone) {
            return OggResult.Err(OggError.BadVorbisHeader("no complete first packet"))
        }
        val pkt = ByteArray(firstPacket.size) { firstPacket[it] }
        val magic = String(pkt, 1, minOf(6, maxOf(0, pkt.size - 1)), Charsets.US_ASCII)
        if (pkt.size < 30 || pkt[0].toInt() != 1 || magic != "vorbis") {
            val head = String(pkt, 0, minOf(8, pkt.size), Charsets.US_ASCII)
                .filter { it.code in 32..126 }
            return OggResult.Err(OggError.UnsupportedCodec(head))
        }
        fun pu32(at: Int): Long {
            var v = 0L
            for (i in 0..3) v = v or ((pkt[at + i].toInt() and 0xFF).toLong() shl (8 * i))
            return v
        }
        if (pu32(7) != 0L) return OggResult.Err(OggError.BadVorbisHeader("version ${pu32(7)}"))
        val channels = pkt[11].toInt() and 0xFF
        val rate = pu32(12)
        if (channels !in 1..8) return OggResult.Err(OggError.BadVorbisHeader("channels $channels"))
        if (rate !in 4000..192000) return OggResult.Err(OggError.BadVorbisHeader("rate $rate"))
        if (pkt[29].toInt() and 1 == 0) {
            return OggResult.Err(OggError.BadVorbisHeader("framing bit clear"))
        }
        return OggResult.Ok(OggInfo(channels, rate.toInt(), lastGranule, page))
    }
}

// ---------------------------------------------------------------- catalog

/**
 * Baked Hodges catalog: lump name -> OGG bytes from the personal
 * pack (role "music"), probed once at load. Invalid tracks are
 * unavailable, never fatal. Assignment rotation is a deterministic
 * prototype (stable FNV-1a of map name over the sorted catalog)
 * until the Ops per-map table / Glenn rotation-by-ear lands; the
 * classic side always comes from [MusicCatalog]/UMAPINFO truth.
 */
class BakedMusicCatalog(tracks: Map<String, ByteArray>) {
    // Defensive copies: caller mutation of a source array must
    // not poison the probed cache (probe says Ok, bytes changed).
    private val bytesByLump: Map<String, ByteArray> =
        tracks.mapKeys { it.key.uppercase() }
            .mapValues { it.value.copyOf() }
    /** lump -> probe result, probed eagerly (bake sizes are small). */
    val probed: Map<String, OggResult> =
        bytesByLump.mapValues { OggProbe.probe(it.value) }

    val availableLumps: List<String> =
        probed.filterValues { it is OggResult.Ok }.keys.sorted()
    val unavailableLumps: List<String> =
        probed.filterValues { it is OggResult.Err }.keys.sorted()

    fun bytes(lump: String): ByteArray? =
        bytesByLump[lump.uppercase()]?.copyOf()
    fun isAvailable(lump: String): Boolean = lump.uppercase() in availableLumps

    /** Deterministic prototype assignment for [mapName]. */
    fun assignmentFor(mapName: String, classicLump: String?): DeckAssignment {
        val hodges = if (availableLumps.isEmpty()) null else {
            var hash = 0x811c9dc5.toInt()
            for (c in mapName.uppercase()) {
                hash = (hash xor c.code) * 0x01000193
            }
            availableLumps[(hash and Int.MAX_VALUE) % availableLumps.size]
        }
        return DeckAssignment(mapName.uppercase(), hodges, classicLump)
    }

    companion object {
        /** "music-d_psx01.ogg" -> "D_PSX01"; null when not a music asset name. */
        fun lumpForAssetName(name: String): String? {
            val lower = name.lowercase()
            if (!lower.startsWith("music-") || !lower.endsWith(".ogg")) return null
            val lump = lower.removePrefix("music-").removeSuffix(".ogg")
            if (!lump.matches(Regex("[a-z0-9_]+"))) return null
            return lump.uppercase()
        }
    }
}

// ---------------------------------------------------------------- router

/**
 * Executes [MusicDeckController] commands on the two decks and
 * applies per-tic gains: Deck A gain goes to the stream player,
 * Deck B gain is exposed for [AudioEngine.render] (classic stays
 * on the limited engine bus). Intensity events feed the tracker;
 * the host feeds awake count per tic. Fail-soft: a stream deck
 * that cannot start (or dies async) marks Hodges unavailable and
 * the mix slews to classic-full — never bleed-into-silence.
 */
class DeckRouter(
    private val stream: StreamDeckPlayer?,
    private val classic: ClassicDeckSink,
    val controller: MusicDeckController = MusicDeckController(),
    /** Catalog truth for off-assignment Hodges lines: a line naming
     *  a track the bake does not carry is ignored (current Deck A
     *  keeps playing), never a deck-killing failure. */
    private val streamLumpAvailable: (String) -> Boolean = { true },
) {
    val tracker = IntensityTracker()

    /** Classic gain for the engine render bus; 1.0 until a map starts. */
    var gainB: Double = 1.0; private set
    var gainA: Double = 0.0; private set
    var frame: DeckFrame? = null; private set

    private var musicVolume = 0.8
    private var muted = false
    private var paused = false
    private var classicAvailable = false
    private var streamFailed = false

    val streamUsable: Boolean get() = stream != null && !streamFailed

    /** Pull (on-bus) deck when the stream player renders into the
     *  engine sum; null for a legacy off-bus push player. */
    val pullDeck: PullDeckPlayer? get() = stream as? PullDeckPlayer

    /** True when Deck A PCM passes the engine true-peak limiter. */
    val streamOnBus: Boolean get() = pullDeck != null

    /**
     * Gain [AudioEngine.render] sums pull-deck PCM at: music
     * volume x crossfade gainA, zero while muted/paused. No
     * [STREAM_HEADROOM] factor on-bus — the limiter enforces the
     * ceiling on the summed bus, so pre-attenuating Deck A by
     * -1.5 dB would double-count it.
     */
    val streamRenderGain: Double
        get() = if (muted || paused) 0.0 else musicVolume * gainA

    fun setMode(mode: DeckMode) {
        controller.setMode(mode)
        refreshGains()
    }

    fun onMapStart(
        assignment: DeckAssignment,
        hodgesAvailable: Boolean,
        classicAvailable: Boolean,
    ) {
        this.classicAvailable = classicAvailable
        tracker.reset() // no boss latch / wave / pain leak across maps
        // One retry per map: a single bad track / transient decoder
        // error must not silence Deck A for the whole pack. Failure
        // again this map re-marks and falls back to classic-full.
        streamFailed = false
        val cmds = controller.onMapStart(
            assignment, hodgesAvailable && streamUsable, classicAvailable)
        execute(cmds)
        refreshGains()
    }

    /** ID24 music line / MUSINFO lump, routed by catalog name. */
    fun onMusicLine(lump: String?, loop: Boolean, resetToDefault: Boolean) {
        if (!resetToDefault && lump != null && controller.isHodgesLump(lump) &&
            (!streamUsable || !streamLumpAvailable(lump))) {
            return // missing/failed catalog track: keep current deck
        }
        execute(controller.onId24MusicLine(lump, loop, resetToDefault))
    }

    fun onSeamEnter() = controller.onSeamEnter()
    fun onSeamExit(punchIn: Boolean) = controller.onSeamExit(punchIn)
    fun onVista() = controller.onVista()

    fun onPain(tic: Int) = tracker.onPain(tic)
    fun onKill(tic: Int) = tracker.onKill(tic)
    /** Director wave with spawn count: heavy waves punch in. */
    fun onDirectorWave(spawned: Int, tic: Int) =
        tracker.onDirectorWave(spawned, tic)
    /** Host-asserted heavy wave (no count available). */
    fun onDirectorWave() = tracker.onDirectorWave()
    /** Named elite = boss tier until slain (tracker latch). */
    fun onNamedEliteSpawned() = tracker.onNamedEliteSpawned()
    fun onNamedEliteSlain() = tracker.onNamedEliteSlain()

    /** Per tic after sim tick + event drain. Returns the frame. */
    fun onTic(tic: Int, awakeCount: Int, bossActive: Boolean = false): DeckFrame {
        val f = controller.onTic(tracker.sample(tic, awakeCount, bossActive))
        frame = f
        gainA = f.gainA; gainB = f.gainB
        applyStreamGain()
        return f
    }

    /** Host output state; muted/paused silence + freeze Deck A too. */
    fun setOutput(muted: Boolean, paused: Boolean, musicVolume: Double) {
        val pauseChanged = paused != this.paused
        this.muted = muted; this.paused = paused
        this.musicVolume = if (musicVolume.isFinite())
            musicVolume.coerceIn(0.0, 1.0) else 0.0
        if (pauseChanged) stream?.setPaused(paused)
        applyStreamGain()
    }

    /** Stream failure (decoder error): fall back to classic. */
    fun markStreamFailed() {
        if (streamFailed) return
        streamFailed = true
        stream?.stop()
        controller.forgetDeck(DeckId.HODGES_A)
        controller.setAvailability(hodges = false, classic = classicAvailable)
        refreshGains()
    }

    fun stopAll() {
        tracker.reset()
        stream?.stop()
        classic.stop()
        controller.forgetPlaying()
        frame = null; gainA = 0.0; gainB = 1.0
    }

    private fun execute(cmds: List<DeckCommand>) {
        for (cmd in cmds) when (cmd) {
            is DeckCommand.StartDeck -> when (cmd.deck) {
                DeckId.HODGES_A -> {
                    if (streamUsable) {
                        val ok = stream?.start(cmd.lump, cmd.loop) ?: false
                        if (ok) {
                            // A start under pause/mute must not blare:
                            // re-assert output state on the new player.
                            stream?.setPaused(paused)
                            applyStreamGain()
                        } else markStreamFailed()
                    }
                }
                DeckId.CLASSIC_B -> {
                    if (!classic.start(cmd.lump, cmd.loop)) {
                        // Lump present but unparseable/absent at the
                        // sink: slew to Hodges-full, never bleed
                        // into silence; retry next map (forgetDeck).
                        classicAvailable = false
                        controller.forgetDeck(DeckId.CLASSIC_B)
                        controller.setAvailability(
                            hodges = streamUsable, classic = false)
                        refreshGains()
                    }
                }
            }
            is DeckCommand.StopDeck -> when (cmd.deck) {
                DeckId.HODGES_A -> stream?.stop()
                DeckId.CLASSIC_B -> classic.stop()
            }
        }
    }

    private fun refreshGains() {
        val (a, b) = MusicDeckController.gains(controller.mixPermille)
        gainA = a; gainB = b
        applyStreamGain()
    }

    private fun applyStreamGain() {
        // On-bus pull deck: stored scalar mirrors streamRenderGain
        // (render sums at that gain; no headroom double-count).
        // Off-bus push player: -1.5 dB headroom approximation,
        // the only ceiling available outside the limiter bus.
        val g = if (muted || paused) 0.0
            else musicVolume * gainA *
                if (streamOnBus) 1.0 else STREAM_HEADROOM
        stream?.setGain(if (g.isFinite()) g.coerceIn(0.0, 1.0) else 0.0)
    }

    companion object {
        /** -1.5 dB factor: Deck A ceiling approximation off-bus
         *  only; on-bus Deck A is limited with the whole sum. */
        const val STREAM_HEADROOM = 0.8414
    }
}
