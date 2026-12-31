package testplayer

import java.io.File
import kotlin.system.exitProcess

/** What was asked for: the map, the WADs in load order, the folder for results, and the options after them. */
class Ask(val map: String, val wads: List<String>, val out: File, private val options: List<String>, allowed: Set<String>) {
    init {
        val odd = options.filter { it.substringBefore("=") !in allowed && !(("SHOT" in allowed) && it.first().isDigit()) }
        if (odd.isNotEmpty()) throw Stop("unknown option ${odd.joinToString(" ")}. Known here: ${(allowed - "SHOT").sorted().joinToString(" ")}")
    }
    fun has(name: String) = name in options
    fun number(name: String): Int? = options.firstOrNull { it.startsWith("$name=") }?.substringAfter("=")
        ?.let { it.toIntOrNull() ?: throw Stop("$name needs a number, not \"$it\"") }
    val shots get() = options.filter { it.first().isDigit() }
}

/** walk|play|back|switches|saves|shots MAP --out DIR --wad FILE [--wad FILE ...] [options]. Called by test-player.sh. */
fun main(args: Array<String>) {
    val wads = ArrayList<String>(); val rest = ArrayList<String>(); var out: String? = null; var i = 0
    while (i < args.size) when (args[i]) {
        "--wad" -> { wads += args.getOrNull(i + 1) ?: ""; i += 2 }
        "--out" -> { out = args.getOrNull(i + 1); i += 2 }
        else -> rest += args[i++]
    }
    val good = try {
        if (rest.size < 2 || out == null || wads.isEmpty()) throw Stop("usage: walk|play|back|switches|saves|shots MAP --out DIR --wad FILE [options]")
        val map = rest[1].uppercase()
        if (!Regex("[A-Z0-9_]{1,8}").matches(map)) throw Stop("map name \"$map\" is not a plain map name")
        val dir = File(out, map).also { it.mkdirs() }
        fun ask(vararg allowed: String) = Ask(map, wads, dir, rest.drop(2), allowed.toSet())
        when (rest[0]) {
            "walk" -> walk(ask("monsters", "classic", "keepkeys", "verbose", "maxtics"))
            "play" -> play(ask("maxtics"))
            "back" -> back(ask("classic", "keepkeys", "verbose", "maxtics"))
            "switches" -> switches(ask("classic"))
            "saves" -> saves(ask("every"))
            "shots" -> shots(ask("SHOT"))
            else -> throw Stop("unknown command ${rest[0]}")
        }
    } catch (e: Stop) { System.err.println("test-player: ${e.message}"); exitProcess(2) }
    exitProcess(if (good) 0 else 1)
}
