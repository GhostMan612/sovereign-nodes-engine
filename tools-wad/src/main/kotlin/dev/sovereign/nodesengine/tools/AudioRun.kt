package dev.sovereign.nodesengine.tools

import dev.sovereign.nodesengine.audio.AudioEngine
import dev.sovereign.nodesengine.audio.Limiter
import dev.sovereign.nodesengine.audio.MusicCatalog
import dev.sovereign.nodesengine.audio.ScoreParser
import dev.sovereign.nodesengine.audio.ScoreResult
import dev.sovereign.nodesengine.audio.WavEncoder
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import java.io.File
import java.security.MessageDigest

/**
 * M5 verification CLI: tools-wad audio <wad> <map> <script.txt> <outdir>
 *
 * Runs the script twice — audio off and audio on (SFX positional +
 * map music) — and fails loudly if playsim hashes differ (cosmetic
 * proof). Writes run.wav (combined render), music.wav (10s music
 * render), sound.log (event log). Prints DS census, music lump
 * format/duration, render hashes and peak vs -1.5 dBTP ceiling.
 */
fun audioMain(args: Array<String>) {
    if (args.size < 5) {
        println("usage: tools-wad audio <file.wad> <map> <script.txt> <outdir>")
        return
    }
    val wadBytes = File(args[1]).readBytes()
    val mapName = args[2]
    val script = File(args[3]).readText()
    val outDir = File(args[4]).apply { mkdirs() }
    val wad = when (val r = WadParser.parse(wadBytes)) {
        is WadResult.Err -> { println("ERROR: ${r.error}"); return }
        is WadResult.Ok -> r.wad
    }

    val off = Walk.walk(wadBytes, mapName, script)
    val engine = AudioEngine(wad)
    val musicLump = MusicCatalog.lumpForMap(mapName)
    val musicStarted = musicLump != null && engine.startMusic(wad, musicLump)
    val on = Walk.walk(wadBytes, mapName, script, audio = engine)
    if (off is Walk.Outcome.Err) { println("ERROR: ${off.message}"); return }
    if (on is Walk.Outcome.Err) { println("ERROR: ${on.message}"); return }
    val offResult = (off as Walk.Outcome.Ok).result
    val onResult = (on as Walk.Outcome.Ok).result

    fun sha(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    File(outDir, "run.wav").writeBytes(onResult.audioWav)
    File(outDir, "sound.log").writeText(onResult.soundLog.joinToString("\n") + "\n")

    // Standalone 10-second music render (loop behavior included).
    var musicInfo = "music: none"
    if (musicLump != null) {
        val data = wad.lump(musicLump)?.data
        val score = data?.let { (ScoreParser.parse(it) as? ScoreResult.Ok)?.score }
        if (score != null) {
            val musicEngine = AudioEngine(wad)
            musicEngine.startMusic(wad, musicLump)
            val frames = musicEngine.sampleRate * 10
            val rendered = FloatArray(frames * 2)
            var done = 0
            while (done < frames) {
                val n = minOf(1260, frames - done)
                musicEngine.render(n).copyInto(rendered, done * 2)
                done += n
            }
            val wav = WavEncoder.encode(rendered, musicEngine.sampleRate)
            File(outDir, "music.wav").writeBytes(wav)
            val peak = rendered.maxOf { kotlin.math.abs(it) }
            musicInfo = "music: $musicLump format=${score.format} " +
                "duration=${"%.1f".format(score.durationSeconds)}s " +
                "events=${score.events.size} channels=${score.channelsUsed} " +
                "render10sSha256=${sha(wav)} peak=${"%.4f".format(peak)} " +
                "(${ "%.2f".format(Limiter.peakDbfs(peak)) } dBFS) loops=${musicEngine.music.loops}"
        } else {
            musicInfo = "music: $musicLump present but unparseable/missing"
        }
    }

    val (dsTotal, dsOk) = engine.bank.census()
    println("dsLumps: $dsOk/$dsTotal parseable")
    println(musicInfo)
    println("musicStarted=$musicStarted")
    println("soundEvents: ${onResult.soundLog.size} " +
        "(missing=${onResult.soundLog.count { it.endsWith("MISSING") }})")
    onResult.soundLog.take(20).forEach { println("  $it") }
    println("runWavSha256=${sha(onResult.audioWav)} bytes=${onResult.audioWav.size}")
    println("runPeak=${"%.4f".format(onResult.audioPeak)} " +
        "(${"%.2f".format(Limiter.peakDbfs(onResult.audioPeak))} dBFS, ceiling -1.5 dBTP)")
    println("stateSha256 audioOff=${offResult.finalStateHash}")
    println("stateSha256 audioOn =${onResult.finalStateHash}")
    println("cosmeticProof match=${offResult.finalStateHash == onResult.finalStateHash}")
    if (offResult.finalStateHash != onResult.finalStateHash) {
        println("ERROR: audio changed playsim state")
        kotlin.system.exitProcess(1)
    }
    if (onResult.audioPeak > Limiter.CEILING) {
        println("ERROR: peak exceeds -1.5 dBTP ceiling")
        kotlin.system.exitProcess(1)
    }
}
