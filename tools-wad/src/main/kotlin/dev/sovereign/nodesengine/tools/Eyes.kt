package dev.sovereign.nodesengine.tools

import dev.sovereign.nodesengine.game.Hud
import dev.sovereign.nodesengine.game.ViewWeapon
import dev.sovereign.nodesengine.render.Camera
import dev.sovereign.nodesengine.render.FrameBuffer
import dev.sovereign.nodesengine.render.Renderer
import dev.sovereign.nodesengine.render.Viewport
import dev.sovereign.nodesengine.sim.Simulator
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.wad.Graphics
import dev.sovereign.nodesengine.wad.MapData
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import java.awt.Color
import java.awt.Font
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Agent eyes, production wiring (Glenn, 16 Dec 2026): agents see the
 * level three ways at once — pixels (engine frame), map (automap with
 * LIVE thing positions), semantics (JSONL state). Prototype:
 * ~/workspace/ultradoom-agent-eyes/SPEC.md. This is the in-engine
 * version: captures read the live Simulator, so monsters are where
 * they actually are, not at spawn.
 *
 * Cosmetic/diagnostic only: capture never mutates the sim, never
 * feeds playsim, and is excluded from state hashes and saves.
 */
object Eyes {
    data class Capture(
        val tic: Int,
        val label: String,
        val framePng: ByteArray,
        val automapPng: ByteArray,
        val json: String,
        val caption: String,
    )

    private val KEY_TYPES = setOf(5, 6, 13, 38, 39, 40)
    private val EXIT_SPECIALS = setOf(11, 51, 52, 124)
    private val DOOR_SPECIALS = setOf(
        1, 26, 27, 28, 31, 32, 33, 34, 46, 99, 105, 106, 107, 108,
        109, 110, 111, 112, 113, 114, 115, 116, 117, 118, 133, 134,
        135, 136, 137,
    )

    /**
     * Headless frame composition (R75), shared by Eyes captures,
     * Walk frame marks, and the desktop Viewer so proof frames
     * match the device host:
     *  - UMAPINFO skytexture: the walk/viewer sims run
     *    VANILLA_STRICT, where ID24 statics are inert by design
     *    (applyId24Statics is id24Active-gated), so the declared
     *    sky never reached sector state headless. Apply it here,
     *    on the render copy only — playsim, state hashes, and
     *    saves never see it. Sectors that already carry a
     *    skyTexture (Boom transfer / host-applied UMAPINFO) keep
     *    theirs; only bare F_SKY1 ceilings take the declared sky.
     *    No UMAPINFO entry -> Renderer.skyTextureForMap fallback
     *    (merged-lump table) inside Renderer.
     *  - View weapon + status bar (R76): Renderer.render draws
     *    the 3D view only; EngineHost composites the weapon
     *    under the anchored status bar
     *    (ViewWeapon.drawUnderHud + Hud.drawStatusBarAnchored).
     *    Headless frames first skipped the weapon (R75), then
     *    still omitted the HUD, so proof frames showed no
     *    status bar at all — Glenn caught it on the R75 frame.
     *    Compose exactly like the host here; callers must NOT
     *    draw the HUD again over the returned frame.
     * Render at the sim tic (lane08): tic=0 froze animated
     * decor/pickup frames and sky scroll/fire in every capture,
     * while the host passes sim.tic — proof frames lied.
     * [camera]/[viewport] (R80): test-player shots stand a camera
     * elsewhere at 960×540; weapon/HUD scale to any viewport, so
     * shots route here instead of bare Renderer.render (which
     * dropped weapon, status bar, and the declared sky).
     */
    fun renderFrame(
        sim: Simulator, graphics: Graphics,
        camera: Camera = sim.camera(),
        viewport: Viewport = Viewport.RETRO,
    ): FrameBuffer {
        val declaredSky = sim.umapInfo?.skyTexture
        val renderMap = sim.toMapData()
        val framed = if (declaredSky == null) renderMap else MapData(
            renderMap.name, renderMap.things, renderMap.linedefs,
            renderMap.sidedefs, renderMap.vertexes, renderMap.segs,
            renderMap.subsectors, renderMap.nodes,
            renderMap.sectors.map { sector ->
                if (sector.skyTexture == null && sector.isSkyCeiling)
                    sector.copy(skyTexture = declaredSky) else sector
            },
            renderMap.rejectSize, renderMap.blockmap, renderMap.reject,
        )
        val frame = Renderer.render(framed, graphics, camera, tic = sim.tic, viewport = viewport)
        ViewWeapon.drawUnderHud(frame, sim, graphics) { hudFrame ->
            Hud.drawStatusBarAnchored(hudFrame, sim, graphics)
        }
        return frame
    }

    fun capture(sim: Simulator, map: MapData, graphics: Graphics, label: String): Capture {
        val frame = renderFrame(sim, graphics)
        val json = semanticJson(sim, map, label)
        val visible = visibleMonsters(sim)
        val caption = "tic=${sim.tic} $label hp=${sim.health} armor=${sim.armor} " +
            "kills=${sim.killCount}/${sim.totalMonsters} items=${sim.itemCount} " +
            "pos=${sim.xUnits.toInt()},${sim.yUnits.toInt()} ang=${sim.angleDegrees.toInt()} " +
            "visible=${visible.size}" +
            (visible.firstOrNull()?.let { " nearest=${it.first}@${it.second.toInt()}u" } ?: "") +
            if (sim.playerDead) " DEAD" else if (sim.levelComplete) " COMPLETE" else ""
        return Capture(
            tic = sim.tic, label = label,
            framePng = FrameExport.toPng(frame, graphics),
            automapPng = automapPng(sim, map),
            json = json, caption = caption,
        )
    }

    /** (name, distanceUnits, relativeBearingDeg) for live monsters in
     *  the ±60° view cone with engine line of sight, nearest first. */
    fun visibleMonsters(sim: Simulator): List<Triple<String, Double, Double>> {
        val eyeZ = ((sim.zUnits + 41) * 65536).toInt()
        return sim.things.asSequence()
            .filter { it.alive && it.isMonster }
            .map { t ->
                val dx = t.xRaw / 65536.0 - sim.xUnits
                val dy = t.yRaw / 65536.0 - sim.yUnits
                Triple(t, hypot(dx, dy), relBearing(sim.angleDegrees, dx, dy))
            }
            .filter { abs(it.third) <= 60.0 }
            .filter { (t, _, _) ->
                sim.lineOfSight(
                    (sim.xUnits * 65536).toInt(), (sim.yUnits * 65536).toInt(), eyeZ,
                    t.xRaw, t.yRaw, t.zRaw + (32 shl 16),
                )
            }
            .sortedBy { it.second }
            .map { (t, d, b) -> Triple(t.definition?.name ?: "type${t.type}", d, b) }
            .toList()
    }

    private fun relBearing(facingDeg: Double, dx: Double, dy: Double): Double {
        var rel = Math.toDegrees(atan2(dy, dx)) - facingDeg
        while (rel > 180) rel -= 360
        while (rel < -180) rel += 360
        return rel
    }

    private fun esc(s: String): String = s.replace("\\", "\\\\").replace("\"", "\\\"")
    private fun num(d: Double): String = "%.1f".format(d)

    /** One JSON object: player state, visible monsters (live), awake
     *  count, nearest key/door/exit with distance/bearing/LOS. */
    fun semanticJson(sim: Simulator, map: MapData, label: String): String {
        val visible = visibleMonsters(sim)
        val awake = sim.things.count { it.isMonster && it.alive && it.phase.name != "IDLE" }
        fun nearestThing(types: Set<Int>): String {
            val t = sim.things.filter { it.alive && it.type in types }
                .minByOrNull {
                    val dx = it.xRaw / 65536.0 - sim.xUnits
                    val dy = it.yRaw / 65536.0 - sim.yUnits
                    dx * dx + dy * dy
                } ?: return "null"
            val dx = t.xRaw / 65536.0 - sim.xUnits
            val dy = t.yRaw / 65536.0 - sim.yUnits
            val los = sim.lineOfSight(
                (sim.xUnits * 65536).toInt(), (sim.yUnits * 65536).toInt(),
                ((sim.zUnits + 41) * 65536).toInt(),
                t.xRaw, t.yRaw, t.zRaw + (16 shl 16),
            )
            return "{\"type\":${t.type},\"name\":\"${esc(t.definition?.name ?: "")}\"," +
                "\"dist\":${num(hypot(dx, dy))},\"relBearing\":${num(relBearing(sim.angleDegrees, dx, dy))},\"los\":$los}"
        }
        fun nearestLine(specials: Set<Int>): String {
            var best: Triple<Int, Double, Double>? = null // special, dist, relBearing
            for (line in map.linedefs) {
                if (line.special !in specials) continue
                val a = map.vertexes[line.v1]; val b = map.vertexes[line.v2]
                val mx = (a.x + b.x) / 2.0; val my = (a.y + b.y) / 2.0
                val dx = mx - sim.xUnits; val dy = my - sim.yUnits
                val d = hypot(dx, dy)
                if (best == null || d < best.second) {
                    best = Triple(line.special, d, relBearing(sim.angleDegrees, dx, dy))
                }
            }
            val v = best ?: return "null"
            return "{\"special\":${v.first},\"dist\":${num(v.second)},\"relBearing\":${num(v.third)}}"
        }
        val visJson = visible.joinToString(",") {
            "{\"name\":\"${esc(it.first)}\",\"dist\":${num(it.second)},\"relBearing\":${num(it.third)}}"
        }
        return "{\"tic\":${sim.tic},\"label\":\"${esc(label)}\",\"map\":\"${esc(map.name)}\"," +
            "\"x\":${num(sim.xUnits)},\"y\":${num(sim.yUnits)},\"z\":${num(sim.zUnits)}," +
            "\"angle\":${num(sim.angleDegrees)},\"health\":${sim.health},\"armor\":${sim.armor}," +
            "\"kills\":${sim.killCount},\"totalMonsters\":${sim.totalMonsters}," +
            "\"items\":${sim.itemCount},\"secrets\":${sim.secretCount}," +
            "\"keys\":[${sim.keysHeld.joinToString(",") { "\"$it\"" }}]," +
            "\"weapon\":\"${esc(sim.currentWeapon)}\",\"awake\":$awake," +
            "\"dead\":${sim.playerDead},\"complete\":${sim.levelComplete}," +
            "\"visibleMonsters\":[$visJson]," +
            "\"nearestKey\":${nearestThing(KEY_TYPES)}," +
            "\"nearestDoor\":${nearestLine(DOOR_SPECIALS)}," +
            "\"nearestExit\":${nearestLine(EXIT_SPECIALS)}," +
            "\"stateHash\":\"${sim.stateHash()}\"}"
    }

    /** Top-down automap: walls white, passable grey, doors orange,
     *  exits green, live monsters red (awake bright, idle dark),
     *  keys blue, player yellow arrow + ±45° FOV wedge. */
    fun automapPng(sim: Simulator, map: MapData, size: Int = 320): ByteArray {
        val img = BufferedImage(size, size, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.color = Color(12, 12, 16); g.fillRect(0, 0, size, size)
        if (map.vertexes.isEmpty()) return png(img)
        val minX = map.vertexes.minOf { it.x }; val maxX = map.vertexes.maxOf { it.x }
        val minY = map.vertexes.minOf { it.y }; val maxY = map.vertexes.maxOf { it.y }
        val scale = (size - 16).toDouble() / maxOf(maxX - minX, maxY - minY, 1)
        fun px(x: Double) = (8 + (x - minX) * scale).toInt()
        fun py(y: Double) = (size - 8 - (y - minY) * scale).toInt()
        for (line in map.linedefs) {
            val a = map.vertexes[line.v1]; val b = map.vertexes[line.v2]
            g.color = when {
                line.special in EXIT_SPECIALS -> Color(40, 220, 80)
                line.special in DOOR_SPECIALS -> Color(240, 140, 30)
                line.twoSided && !line.impassable -> Color(90, 90, 100)
                else -> Color(225, 225, 225)
            }
            g.drawLine(px(a.x.toDouble()), py(a.y.toDouble()), px(b.x.toDouble()), py(b.y.toDouble()))
        }
        for (t in sim.things) {
            if (!t.alive) continue
            val x = px(t.xRaw / 65536.0); val y = py(t.yRaw / 65536.0)
            when {
                t.type in KEY_TYPES -> { g.color = Color(60, 120, 255); g.fillRect(x - 2, y - 2, 5, 5) }
                t.isMonster -> {
                    g.color = if (t.phase.name == "IDLE") Color(130, 40, 40) else Color(255, 60, 60)
                    g.fillOval(x - 2, y - 2, 5, 5)
                }
            }
        }
        // Player arrow + FOV wedge.
        val cx = px(sim.xUnits); val cy = py(sim.yUnits)
        val rad = Math.toRadians(sim.angleDegrees)
        g.color = Color(255, 220, 40)
        for (off in listOf(-45.0, 45.0)) {
            val r = Math.toRadians(sim.angleDegrees + off)
            g.drawLine(cx, cy, cx + (kotlin.math.cos(r) * 42).toInt(), cy - (kotlin.math.sin(r) * 42).toInt())
        }
        val tipX = cx + (kotlin.math.cos(rad) * 9).toInt()
        val tipY = cy - (kotlin.math.sin(rad) * 9).toInt()
        g.fillPolygon(
            intArrayOf(tipX, cx + (kotlin.math.cos(rad + 2.5) * 6).toInt(), cx + (kotlin.math.cos(rad - 2.5) * 6).toInt()),
            intArrayOf(tipY, cy - (kotlin.math.sin(rad + 2.5) * 6).toInt(), cy - (kotlin.math.sin(rad - 2.5) * 6).toInt()),
            3,
        )
        g.dispose()
        return png(img)
    }

    private fun png(img: BufferedImage): ByteArray {
        val out = ByteArrayOutputStream()
        ImageIO.write(img, "png", out)
        return out.toByteArray()
    }

    /** Rows of [frame 320×200 | automap 200×200] + caption bar.
     *  One image an agent reads per interval. */
    fun contactSheet(captures: List<Capture>): ByteArray {
        if (captures.isEmpty()) return png(BufferedImage(520, 40, BufferedImage.TYPE_INT_RGB))
        val rowH = 200 + 22
        val sheet = BufferedImage(520, rowH * captures.size, BufferedImage.TYPE_INT_RGB)
        val g = sheet.createGraphics()
        g.font = Font(Font.MONOSPACED, Font.PLAIN, 11)
        captures.forEachIndexed { i, cap ->
            val y = i * rowH
            val frame = ImageIO.read(cap.framePng.inputStream())
            val auto = ImageIO.read(cap.automapPng.inputStream())
            g.drawImage(frame, 0, y, 320, 200, null)
            g.drawImage(auto, 320, y, 200, 200, null)
            g.color = Color(20, 20, 24); g.fillRect(0, y + 200, 520, 22)
            g.color = Color(235, 235, 235)
            g.drawString(cap.caption.take(76), 4, y + 215)
        }
        g.dispose()
        return png(sheet)
    }

    /** Write frame/automap PNGs + state.jsonl + contact-sheet.png. */
    fun writeSession(dir: File, captures: List<Capture>) {
        dir.mkdirs()
        captures.forEachIndexed { i, cap ->
            val stem = "eyes-%03d-tic%05d-%s".format(i, cap.tic, cap.label.replace(Regex("[^A-Za-z0-9_-]"), "_"))
            File(dir, "$stem-frame.png").writeBytes(cap.framePng)
            File(dir, "$stem-automap.png").writeBytes(cap.automapPng)
        }
        File(dir, "state.jsonl").writeText(captures.joinToString("\n") { it.json } + "\n")
        File(dir, "contact-sheet.png").writeBytes(contactSheet(captures))
    }
}

/**
 * Stuck detector: displacement < [minDisplacement] units over a
 * [windowTics] window of CONTINUOUSLY commanded movement → one
 * event, then [cooldownTics] of silence. This is the
 * bot-stuck-on-door / demo-drift failure mode made visible; an
 * event forces a capture.
 *
 * The window must not span idle tics. The old form recorded every
 * tic and only checked [moving] on the firing tic, so a wait/turn
 * panorama followed by one forward tic compared against the
 * pre-wait position and fired STUCK immediately (7/7 false
 * positives in the lane10 eyes audit: tic 156 after wait+pano,
 * tic 263 after use+wait). Any non-moving tic, and any break in
 * the per-tic feed sequence (pause, restart, sparse caller),
 * resets the window: stuck evidence is [windowTics] consecutive
 * tics of commanded movement with no progress, nothing less.
 * Feed contract: call once per tic (EyesRecorder does).
 */
class StuckDetector(
    private val windowTics: Int = 70,
    private val minDisplacement: Double = 8.0,
    private val cooldownTics: Int = 70,
) {
    private val history = ArrayDeque<Triple<Int, Double, Double>>()
    private var lastEventTic = Int.MIN_VALUE / 2
    var events: Int = 0; private set

    /** Returns true on the tic a stuck event fires. */
    fun feed(tic: Int, x: Double, y: Double, moving: Boolean): Boolean {
        if (!moving) {
            history.clear()
            return false
        }
        val last = history.lastOrNull()
        if (last != null && tic != last.first + 1) history.clear()
        history.addLast(Triple(tic, x, y))
        while (history.isNotEmpty() && tic - history.first().first > windowTics) {
            history.removeFirst()
        }
        val oldest = history.firstOrNull() ?: return false
        if (tic - oldest.first < windowTics) return false
        if (tic - lastEventTic < cooldownTics) return false
        val disp = hypot(x - oldest.second, y - oldest.third)
        if (disp >= minDisplacement) return false
        lastEventTic = tic
        events++
        return true
    }
}

/**
 * Records captures during a run: at tic 0, every [everyTics], on
 * stuck events, and on demand via [force] (death, completion,
 * first-divergence anchors). Diagnostic only.
 */
class EyesRecorder(private val everyTics: Int) {
    val captures = mutableListOf<Eyes.Capture>()
    val stuck = StuckDetector()
    private var lastCaptureTic = -1

    fun onTic(sim: Simulator, map: MapData, graphics: Graphics, cmd: TicCmd) {
        val moving = cmd.forward != 0 || cmd.side != 0
        val stuckNow = !sim.playerDead && !sim.levelComplete &&
            stuck.feed(sim.tic, sim.xUnits, sim.yUnits, moving)
        when {
            stuckNow -> force(sim, map, graphics, "STUCK")
            everyTics > 0 && sim.tic % everyTics == 0 && sim.tic != lastCaptureTic ->
                force(sim, map, graphics, "interval")
        }
    }

    fun force(sim: Simulator, map: MapData, graphics: Graphics, label: String) {
        if (captures.lastOrNull()?.let { it.tic == sim.tic && it.label == label } == true) return
        captures += Eyes.capture(sim, map, graphics, label)
        lastCaptureTic = sim.tic
    }
}

/**
 * Linedef texture-visibility audit (Glenn's doorway bug class):
 * textures that render where geometry says there should be an
 * opening, and openings with no texture where a strip must draw.
 * Static map analysis; findings are suspects for eyes to confirm,
 * not verdicts — masked fences/grates legitimately carry middle
 * textures, so SEALED_OPENING requires a fully opaque texture.
 */
object LinedefAudit {
    private val DOOR_SPECIALS = setOf(
        1, 26, 27, 28, 31, 32, 33, 34, 46, 99, 105, 106, 107, 108,
        109, 110, 111, 112, 113, 114, 115, 116, 117, 118, 133, 134,
        135, 136, 137,
    )

    // Documented animated waterfall/fire/drip curtain families.
    // B5 Freedoom audit (68 maps): 229 of 287 SEALED_OPENING were
    // these intentional opaque curtains (WFALL1 63, BFALL1 38,
    // SFALL1 38, FIREBLU1 27, FIRELAVA 24, FIREWALA 23, SLADRIP1
    // 16) — 80% noise hiding the real doorway class. Downgraded to
    // CURTAIN_OPENING (info, still reported), never silently
    // dropped; every other opaque middle stays SEALED_OPENING.
    private val CURTAIN_TEXTURES = setOf(
        "WFALL1", "WFALL2", "WFALL3", "WFALL4",
        "BFALL1", "BFALL2", "BFALL3", "BFALL4",
        "SFALL1", "SFALL2", "SFALL3", "SFALL4",
        "FIREBLU1", "FIREBLU2",
        "FIRELAV3", "FIRELAVA",
        "FIREWALA", "FIREWALB", "FIREWALL",
        "SLADRIP1", "SLADRIP2", "SLADRIP3",
    )

    data class Finding(val line: Int, val kind: String, val detail: String)

    fun audit(map: MapData, graphics: Graphics? = null): List<Finding> {
        val findings = mutableListOf<Finding>()
        fun present(name: String) = name.isNotBlank() && name != "-"
        fun opaque(name: String): Boolean? {
            val g = graphics ?: return null
            val surface = g.texture(name)
            return surface.transparent.none { it }
        }
        // A midtexture shorter than the opening is a hanging curtain/
        // sign: the rest of the opening stays see-through, not sealed.
        // Height alone is not coverage (R14): the renderer draws the
        // masked middle once (tileY=false), pegged top-anchored to the
        // opening ceiling or lower-unpegged bottom-anchored to the
        // opening floor, with v shifted by the sidedef yOffset. The
        // opening samples v in [vTop, vTop+opening); rows outside
        // [0, height) are see-through, so a tall texture offset past
        // either end leaves a gap and cannot seal. Without graphics
        // the height is unknown, so coverage stays unverified (true).
        fun coversOpening(
            name: String, opening: Int, yOffset: Int, lowerUnpegged: Boolean,
        ): Boolean {
            val g = graphics ?: return true
            val height = g.texture(name).height
            val vTop = if (lowerUnpegged) height - opening + yOffset else yOffset
            return vTop >= 0 && vTop + opening <= height
        }
        for ((i, line) in map.linedefs.withIndex()) {
            val side0 = map.sidedefs.getOrNull(line.side0)
            if (!line.twoSided) {
                if (side0 != null && !present(side0.middleTexture)) {
                    findings += Finding(i, "MISSING_MIDDLE",
                        "one-sided line, middle='${side0.middleTexture}' renders as hole/checker")
                }
                continue
            }
            val side1 = map.sidedefs.getOrNull(line.side1) ?: continue
            val sec0 = side0?.let { map.sectors.getOrNull(it.sector) } ?: continue
            val sec1 = map.sectors.getOrNull(side1.sector) ?: continue
            val openingFloor = maxOf(sec0.floorHeight, sec1.floorHeight)
            val openingCeil = minOf(sec0.ceilingHeight, sec1.ceilingHeight)
            val opening = openingCeil - openingFloor
            if (opening <= 0) {
                // Closed two-sided line (shut door, lift face, step
                // past the ceiling): the renderer draws it as a
                // solid wall, face = middle texture, falling back
                // to upper (Renderer closedTexName; door faces
                // legitimately live on upper with middle="-").
                // Both absent renders the missing-texture checker,
                // but every check below is guarded by opening > 0
                // and MISSING_MIDDLE only covers one-sided lines,
                // so a textureless closed door audited clean.
                // Only flag a side a viewer can stand in: the door
                // sector itself (ceiling == floor) sees no face.
                for ((sideName, side, own) in listOf(
                    Triple("front", side0, sec0), Triple("back", side1, sec1),
                )) {
                    if (own.ceilingHeight > own.floorHeight &&
                        !present(side.middleTexture) && !present(side.upperTexture)
                    ) {
                        findings += Finding(i, "MISSING_CLOSED_FACE",
                            "$sideName closed opening (floor $openingFloor ceil $openingCeil), " +
                                "middle='${side.middleTexture}' upper='${side.upperTexture}' " +
                                "renders as hole/checker")
                    }
                }
                continue
            }
            // Intentional barriers: impassable two-sided lines and door
            // lines legitimately carry an opaque middle over an opening
            // (decorative walls, door faces). The bug class is a
            // PASSABLE opening sealed by an opaque midtexture.
            val intentionalBarrier = line.impassable || line.special in DOOR_SPECIALS
            // Boom translucent line (special 260; the simulator render
            // copy carries it as line.translucent): the middle renders
            // dithered see-through, not as a solid wall, so it is not
            // a sealed opening. Static audit cannot know the compat
            // profile — under vanilla/strict 260 is inert and the
            // middle does seal — so downgrade to info, never drop.
            val translucent = line.special == 260 || line.translucent
            val sealedSides = mutableSetOf<String>()
            for ((sideName, side) in listOf("front" to side0, "back" to side1)) {
                if (!intentionalBarrier && opening > 0 && present(side.middleTexture) &&
                    coversOpening(side.middleTexture, opening,
                        side.yOffset, line.lowerUnpegged) &&
                    sealedSides.add(side.middleTexture)
                ) {
                    val curtain =
                        side.middleTexture.uppercase() in CURTAIN_TEXTURES
                    when (opaque(side.middleTexture)) {
                        true -> findings += when {
                            translucent -> Finding(i, "TRANSLUCENT_OPENING",
                                "$sideName middle='${side.middleTexture}' Boom translucent " +
                                    "(260) over ${opening}u opening (floor $openingFloor " +
                                    "ceil $openingCeil) — dithered see-through under Boom " +
                                    "compat, opaque under vanilla/strict; info only")
                            curtain -> Finding(i, "CURTAIN_OPENING",
                                "$sideName middle='${side.middleTexture}' animated curtain over " +
                                    "${opening}u opening (floor $openingFloor ceil $openingCeil) — " +
                                    "intentional, info only")
                            else -> Finding(i, "SEALED_OPENING",
                                "$sideName middle='${side.middleTexture}' fully opaque over " +
                                    "${opening}u opening (floor $openingFloor ceil $openingCeil) — " +
                                    "doorway renders as solid wall")
                        }
                        null -> findings += when {
                            translucent -> Finding(i, "TRANSLUCENT_OPENING",
                                "$sideName middle='${side.middleTexture}' Boom translucent " +
                                    "(260) over ${opening}u opening; opacity unverified " +
                                    "(no graphics), opaque under vanilla/strict; info only")
                            curtain -> Finding(i, "CURTAIN_OPENING",
                                "$sideName middle='${side.middleTexture}' animated curtain over " +
                                    "${opening}u opening; opacity unverified (no graphics)")
                            else -> Finding(i, "SEALED_OPENING_UNVERIFIED",
                                "$sideName middle='${side.middleTexture}' over ${opening}u opening; " +
                                    "opacity unverified (no graphics)")
                        }
                        false -> Unit // masked fence/grate: legitimate
                    }
                }
                val other = if (sideName == "front") sec1 else sec0
                val own = if (sideName == "front") sec0 else sec1
                // Sky strip suppression is sky-to-sky only (renderer
                // skyUpper/skyLower): BOTH ceilings/floors F_SKY1 hides
                // the strip. Exactly one sky side still draws the
                // upper/lower texture, so exempting on either sky
                // (the old upper check) or on the own floor alone
                // (the old lower check) hid real missing strips.
                if (opening > 0 && other.ceilingHeight < own.ceilingHeight &&
                    !present(side.upperTexture) &&
                    !(own.isSkyCeiling && other.isSkyCeiling)
                ) {
                    findings += Finding(i, "MISSING_UPPER",
                        "$sideName ceiling step ${own.ceilingHeight - other.ceilingHeight}u, upper='-'")
                }
                if (opening > 0 && other.floorHeight > own.floorHeight &&
                    !present(side.lowerTexture) &&
                    !(own.floorFlat.equals("F_SKY1", ignoreCase = true) &&
                        other.floorFlat.equals("F_SKY1", ignoreCase = true))
                ) {
                    findings += Finding(i, "MISSING_LOWER",
                        "$sideName floor step ${other.floorHeight - own.floorHeight}u, lower='-'")
                }
            }
        }
        return findings
    }
}

/** tools-wad audit <file.wad> [MAP ...] — linedef texture audit. */
fun auditMain(args: Array<String>) {
    if (args.size < 2) {
        println("usage: tools-wad audit <file.wad> [MAP ...]")
        return
    }
    val wad = when (val r = WadParser.parse(File(args[1]).readBytes())) {
        is WadResult.Err -> { println("ERROR: ${r.error}"); return }
        is WadResult.Ok -> r.wad
    }
    val graphics = Graphics(wad)
    val maps = if (args.size > 2) args.drop(2) else wad.mapMarkers()
    var total = 0
    for (mapName in maps) {
        val map = when (val r = MapLoader.load(wad, mapName)) {
            is MapResult.Err -> { println("$mapName: load error ${r.error}"); continue }
            is MapResult.Ok -> r.map
        }
        val findings = LinedefAudit.audit(map, graphics)
        total += findings.size
        val byKind = findings.groupingBy { it.kind }.eachCount()
        println("$mapName: ${map.linedefs.size} linedefs, ${findings.size} findings $byKind")
        for (f in findings.take(20)) println("  line ${f.line} ${f.kind}: ${f.detail}")
        if (findings.size > 20) println("  ... ${findings.size - 20} more")
    }
    println("audit total: $total findings across ${maps.size} maps")
}
