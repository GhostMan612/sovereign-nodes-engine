package dev.sovereign.nodesengine.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.app.ActivityManager
import android.os.Build
import android.os.Bundle
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.sovereign.nodesengine.core.LookPad
import dev.sovereign.nodesengine.core.PadButton
import dev.sovereign.nodesengine.core.VirtualStick
import dev.sovereign.nodesengine.game.BuildFlavor
import dev.sovereign.nodesengine.game.DemoSettings
import dev.sovereign.nodesengine.game.FrontDoorConfig
import dev.sovereign.nodesengine.game.GamePhase
import dev.sovereign.nodesengine.game.MenuAction
import dev.sovereign.nodesengine.game.SeamReadoutDrag
import dev.sovereign.nodesengine.game.SeamReadoutScroll
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import dev.sovereign.nodesengine.render.DeviceProfile
import dev.sovereign.nodesengine.render.FrameGovernor
import dev.sovereign.nodesengine.render.FrameBuffer
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.wad.Palette
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlin.concurrent.thread
import kotlin.math.abs

/**
 * M4-8 Android shell: Compose menus over a SurfaceView blit of the
 * 320x200 indexed framebuffer (PLAYPAL palette -> ARGB, palette-shift
 * index from HUD), baked pack only (Glenn locked 15 Dec 2026: personal
 * baked build, no BYO/import/SAF ever), touch overlay
 * (left move pad, right look/fire/use/weapon), gamepad + keyboard/
 * mouse normalized to the same TicCmd stream. Lifecycle pause zeroes
 * the accumulator (no sim drift). No NDK, no native code.
 *
 * NOTE: code-complete but NOT compiled on the build VM (no Android
 * SDK there). Laptop/device leg: docs/phase01/ANDROID-LAPTOP-LEG.md.
 */

private val SYSTEM_KEYS = setOf(
    KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
    KeyEvent.KEYCODE_VOLUME_MUTE, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
    KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PREVIOUS,
    KeyEvent.KEYCODE_HEADSETHOOK,
)

private val android.content.Context.dataStore by preferencesDataStore(name = "settings")

class MainActivity : ComponentActivity() {
    private lateinit var host: EngineHost
    private val input = InputState()
    private var audioFocus: AudioFocusHandler? = null
    @Volatile private var focusGranted: Boolean = false
    // Serialized settings writer: a fresh IO scope per change let
    // rapid volume edits land out of order (older write wins).
    private val settingsScope = CoroutineScope(
        kotlinx.coroutines.SupervisorJob() +
            Dispatchers.IO.limitedParallelism(1))
    // Cold-start boot (pack asset reads + hash verify + DataStore)
    // runs on IO; main only shows loading/fatal/game. Cancelled in
    // onDestroy so a destroyed activity never installs content.
    private val bootScope = CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + Dispatchers.Main)
    @Volatile private var destroyed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // UltraDooM (WO-D1): the only build is the personal baked
        // pack. No BYO/import/SAF path exists in this shell.
        host = EngineHost(filesDir, FrontDoorConfig(
            flavor = BuildFlavor.PERSONAL, demo = true))
        // Fullscreen immersive: game owns every pixel; controls are
        // translucent overlays, never a reserved bottom column.
        if (Build.VERSION.SDK_INT >= 30) {
            window.insetsController?.let {
                it.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                it.systemBarsBehavior =
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                android.view.View.SYSTEM_UI_FLAG_FULLSCREEN or
                android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        }
        val am = getSystemService(ActivityManager::class.java)
        host.deviceTier = if (am?.isLowRamDevice == true) {
            dev.sovereign.nodesengine.render.DeviceTier.LOW_END
        } else DeviceProfile.classify(
            am?.memoryClass ?: 512, Runtime.getRuntime().availableProcessors())
        host.onQuit = { finish() }
        host.onSettingsChanged = { settings ->
            settingsScope.launch {
                saveDemoSettings(this@MainActivity, settings)
            }
        }
        // M5: audio focus loss pauses audio (not sim); gain resumes.
        audioFocus = AudioFocusHandler(this) { gained ->
            focusGranted = gained
            host.audioSettings = host.audioSettings.copy(paused = !gained)
        }
        // Audio sink + focus start only after the baked pack loads
        // (below): a fatal pack screen must not hold audio focus or
        // run the writer thread behind an error message.
        // Predictive back (targetSdk 35) bypasses KEYCODE_BACK;
        // route system back into the same shell BACK action.
        onBackPressedDispatcher.addCallback(this,
            object : androidx.activity.OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (::host.isInitialized) {
                        host.onMenuAction(MenuAction.BACK)
                    }
                }
            })
        setContent {
            Box(Modifier.fillMaxSize().background(Color.Black)
                .padding(24.dp)) {
                Text("ULTRADOOM\n\nLoading baked pack...", color = Color.White)
            }
        }
        bootScope.launch {
            val fatal = withContext(Dispatchers.IO) {
                val result = bootBakedPack(host)
                loadDemoSettings(host)
                result
            }
            if (destroyed) return@launch
            if (fatal == null) {
                focusGranted = audioFocus?.request() == true
                host.audioSink.start()
            }
            setContent {
                if (fatal != null) {
                    Box(Modifier.fillMaxSize().background(Color.Black)
                        .padding(24.dp)) {
                        Text("ULTRADOOM\n\n$fatal", color = Color.Red)
                    }
                } else {
                    DemoScreen(host, input)
                }
            }
        }
    }

    /** IO-thread cold start: asset reads, hash verification and
     *  pack install never block main (BLU ANR risk). Returns fatal
     *  message or null. Host is not touched by UI until boot
     *  completes and DemoScreen composes. */
    private fun bootBakedPack(host: EngineHost): String? {
        var fatal: String? = null
        try {
            val rootAssets = assets.list("")?.toSet() ?: emptySet()
            if (dev.sovereign.nodesengine.game.MegaDooM.CATALOG_ASSET
                in rootAssets) {
                val catalogJson = assets.open(
                    dev.sovereign.nodesengine.game.MegaDooM.CATALOG_ASSET)
                    .readBytes().decodeToString()
                val catalog = when (val r = dev.sovereign.nodesengine
                    .game.MegaDooMCatalogManifest.parse(catalogJson)) {
                    is dev.sovereign.nodesengine.game.MegaDooMCatalog
                        .Result.Err -> throw IllegalStateException(r.message)
                    is dev.sovereign.nodesengine.game.MegaDooMCatalog
                        .Result.Ok -> r.catalog
                }
                // Per-entry baked assets live under packs/<id>/,
                // derived from the validated catalog id alone.
                // Exactly the entry manifest's files are opened;
                // PackLoader hash-verifies the exact set.
                val assetsFor = { pack: dev.sovereign.nodesengine
                    .game.BakedPack ->
                    pack.manifest.files.associate { file ->
                        file.name to assets.open(
                            "packs/${pack.id}/${file.name}").readBytes()
                    }
                }
                // Boot the default entry through the same host
                // selection path the menu uses (exact asset set
                // + hash verification before install).
                host.installMegaDooMCatalog(
                    catalog, catalog.default.id, assetsFor)
                if (!host.selectBakedPack(catalog.default.id)) {
                    throw IllegalStateException(host.status)
                }
            } else {
                val manifestJson = assets.open("pack-manifest.json")
                    .readBytes().decodeToString()
                // Op1 multi-WAD: the manifest is the file list.
                // Open exactly the listed assets (IWAD + PWADs +
                // attract, in load order); no hardcoded demo.wad.
                val manifest = when (val r =
                    dev.sovereign.nodesengine.game.PackManifest.parse(manifestJson)) {
                    is dev.sovereign.nodesengine.game.PackManifest.Result.Err ->
                        throw IllegalStateException(r.message)
                    is dev.sovereign.nodesengine.game.PackManifest.Result.Ok ->
                        r.manifest
                }
                val packAssets = manifest.files.associate { file ->
                    file.name to assets.open(file.name).readBytes()
                }
                if (!host.loadBakedPack(manifestJson, packAssets)) {
                    fatal = host.status
                } else {
                    // One-entry MegaDooM catalog over the legacy
                    // pack (root assets). A non-slug legacy pack
                    // name simply gets no catalog screen; boot
                    // itself already succeeded hash-exact.
                    val title = manifest.pack.uppercase()
                        .replace('-', ' ').take(48)
                    val single = dev.sovereign.nodesengine.game
                        .MegaDooMCatalog.create(listOf(
                            dev.sovereign.nodesengine.game.BakedPack(
                                manifest.pack, title, manifest)))
                    if (single is dev.sovereign.nodesengine.game
                            .MegaDooMCatalog.Result.Ok) {
                        host.installMegaDooMCatalog(
                            single.catalog, manifest.pack) { pack ->
                            pack.manifest.files.associate { file ->
                                file.name to assets.open(file.name)
                                    .readBytes()
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            fatal = "Baked pack missing: ${e.message}. " +
                "Run scripts/bake-pack.sh (single pack) or " +
                "scripts/bake-megadoom.sh (catalog) on the laptop."
        }
        return fatal
    }

    override fun onPause() {
        super.onPause()
        if (::host.isInitialized) {
            host.paused = true
            host.audioSettings = host.audioSettings.copy(paused = true)
        }
    }

    override fun onResume() {
        super.onResume()
        if (::host.isInitialized) {
            host.paused = false
            // Only unpause audio if focus is actually (re)granted;
            // the old code unpaused even when another app held it.
            focusGranted = audioFocus?.request() == true
            host.audioSettings =
                host.audioSettings.copy(paused = !focusGranted)
        }
    }

    override fun onDestroy() {
        destroyed = true
        bootScope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        if (::host.isInitialized) { host.shutdownMusic(); host.audioSink.stop() }
        audioFocus?.abandon()
        settingsScope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        super.onDestroy()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        // Volume/media keys belong to the system: InputState
        // swallows every key, which muted the volume rocker and
        // fired ANY_KEY menu actions on volume presses.
        if (keyCode in SYSTEM_KEYS) return super.onKeyDown(keyCode, event)
        if (::host.isInitialized && input.onKey(keyCode, true, host)) return true
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode in SYSTEM_KEYS) return super.onKeyUp(keyCode, event)
        if (::host.isInitialized && input.onKey(keyCode, false, host)) return true
        return super.onKeyUp(keyCode, event)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.source and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK) {
            input.onJoystick(event)
            return true
        }
        return super.onGenericMotionEvent(event)
    }
}

/** Normalized input: every device lands in the same TicCmd. */
class InputState {
    /** M11 gesture pads (core logic): left stick, right look drag,
     *  press/release fire/use. Keyboard/gamepad write the same fields. */
    val stick = VirtualStick()
    val lookPad = LookPad()
    val fireButton = PadButton()
    val useButton = PadButton()

    @Volatile var forward: Int = 0
    @Volatile var side: Int = 0
    @Volatile var turn: Int = 0
    @Volatile var fire: Boolean = false
    @Volatile var use: Boolean = false
    @Volatile var weaponSlot: Int = 0
    private val keys = mutableSetOf<Int>()

    // Synchronized on `this`: touch/key write on main, ticCmd
    // consumes on the render thread (stick/lookPad/PadButton are
    // plain non-volatile core objects).
    fun ticCmd(): TicCmd = synchronized(this) {
        // Gesture pads feed the same normalized stream.
        if (stick.active) {
            forward = stick.forwardUnits()
            side = stick.sideUnits()
        }
        turn += lookPad.consumeTurn()
        var buttons = 0
        if (use || useButton.held) buttons = buttons or TicCmd.BUTTON_USE
        if (fire || fireButton.held) buttons = buttons or TicCmd.BUTTON_FIRE
        // Slots 8/9 are the ID24 weapons; the sim accepts 1..9.
        if (weaponSlot in 1..9) buttons = buttons or TicCmd.weaponButton(weaponSlot)
        val cmd = TicCmd(forward, side, turn, buttons)
        turn = 0 // look delta consumed per tic
        weaponSlot = 0
        cmd
    }

    fun onKey(keyCode: Int, down: Boolean, host: EngineHost): Boolean {
        if (down) keys += keyCode else keys -= keyCode
        forward = when {
            KeyEvent.KEYCODE_W in keys || KeyEvent.KEYCODE_DPAD_UP in keys -> 50
            KeyEvent.KEYCODE_S in keys || KeyEvent.KEYCODE_DPAD_DOWN in keys -> -50
            else -> 0
        }
        side = when {
            KeyEvent.KEYCODE_D in keys -> 40
            KeyEvent.KEYCODE_A in keys -> -40
            else -> 0
        }
        if (KeyEvent.KEYCODE_Q in keys) turn += 300
        if (KeyEvent.KEYCODE_E in keys) turn -= 300
        fire = KeyEvent.KEYCODE_CTRL_LEFT in keys || KeyEvent.KEYCODE_BUTTON_R2 in keys ||
            KeyEvent.KEYCODE_BUTTON_A in keys
        use = KeyEvent.KEYCODE_SPACE in keys || KeyEvent.KEYCODE_BUTTON_X in keys
        if (down) {
            when (keyCode) {
                in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9 ->
                    weaponSlot = keyCode - KeyEvent.KEYCODE_1 + 1
                KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_BUTTON_START ->
                    host.onMenuAction(MenuAction.PAUSE)
                KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_BUTTON_SELECT ->
                    host.onMenuAction(MenuAction.AUTOMAP_TOGGLE)
                KeyEvent.KEYCODE_DPAD_UP -> host.onMenuAction(MenuAction.UP)
                KeyEvent.KEYCODE_DPAD_DOWN -> host.onMenuAction(MenuAction.DOWN)
                KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_BUTTON_A ->
                    host.onMenuAction(MenuAction.CONFIRM)
                KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_BUTTON_B ->
                    host.onMenuAction(MenuAction.BACK)
                // R37 lane02: page the scrollable seam readout.
                // PgUp/PgDn (keyboard) and L1/R1 (gamepad) were
                // unmapped (fell through to ANY_KEY); DPAD stays
                // menu cursor, R2 stays fire.
                KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_BUTTON_L1 ->
                    host.pageSeamReadout(-1)
                KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_BUTTON_R1 ->
                    host.pageSeamReadout(1)
                KeyEvent.KEYCODE_F5 -> host.quickSave()
                KeyEvent.KEYCODE_F9 -> host.quickLoad()
                else -> host.onMenuAction(MenuAction.ANY_KEY)
            }
        }
        return true
    }

    fun onJoystick(event: MotionEvent) {
        fun axis(a: Int): Float {
            val v = event.getAxisValue(a)
            return if (abs(v) < 0.15f) 0f else v // deadzone
        }
        side = (axis(MotionEvent.AXIS_X) * 40).toInt()
        forward = (-axis(MotionEvent.AXIS_Y) * 50).toInt()
        turn = (-axis(MotionEvent.AXIS_Z) * 600).toInt()
        fire = axis(MotionEvent.AXIS_RTRIGGER) > 0.3f
    }
}

private suspend fun MainActivity.loadDemoSettings(host: EngineHost) {
    val prefs = dataStore.data.first()
    host.applyDemoSettings(DemoSettings(
        musicVolume = (prefs[floatPreferencesKey("musicVolume")] ?: 0.8f).toDouble(),
        sfxVolume = (prefs[floatPreferencesKey("sfxVolume")] ?: 0.9f).toDouble(),
        displayMode = prefs[stringPreferencesKey("displayMode")] ?: "HD960",
        skill = prefs[intPreferencesKey("skill")] ?: host.shell.config.skill,
        touchOpacity = (prefs[floatPreferencesKey("touchOpacity")] ?: 0.85f).toDouble(),
    ))
}

suspend fun saveDemoSettings(context: android.content.Context, s: DemoSettings) {
    context.dataStore.edit { prefs ->
        prefs[floatPreferencesKey("musicVolume")] = s.musicVolume.toFloat()
        prefs[floatPreferencesKey("sfxVolume")] = s.sfxVolume.toFloat()
        prefs[stringPreferencesKey("displayMode")] = s.displayMode
        prefs[intPreferencesKey("skill")] = s.skill
        prefs[floatPreferencesKey("touchOpacity")] = s.touchOpacity.toFloat()
    }
}

/** UltraDooM demo screen (WO-D3): fullscreen game view only. Touch
 *  taps drive menus; gameplay pads appear only while playing. */
@Composable
fun DemoScreen(host: EngineHost, input: InputState) {
    var phase by remember { mutableStateOf(host.shell.phase) }
    // displaySettings is a plain var written by the render-thread
    // governor, not snapshot state: poll it into state or the
    // tier/mode readout below never updates after first compose.
    var mode by remember { mutableStateOf(host.displaySettings.mode) }
    // R22 lane02: seam GRAFTED/fallback readout, polled like
    // tier/mode (plain host state, not snapshot state).
    // R37 lane02: scrollable bounded window over the full
    // detail lines (Glenn, 21 Dec 2026: the unbounded readout
    // covered title/pause -- "fine as it is, just needs to be
    // scrollable"; no line shortened or removed). seamOffset
    // mirrors the host's shared SeamReadoutScroll offset so
    // touch drag here, PgUp/PgDn / L1/R1 paging, and the
    // menu/pause framebuffer strips stay in step.
    var seamLines by remember { mutableStateOf(host.seamDetailLines) }
    var seamOffset by remember {
        mutableIntStateOf(host.seamReadout.offset)
    }
    LaunchedEffect(host) {
        while (true) {
            phase = host.shell.phase
            mode = host.displaySettings.mode
            seamLines = host.seamDetailLines
            seamOffset = host.seamReadout.clamp(seamLines.size)
            delay(250)
        }
    }
    val density = LocalDensity.current
    val seamDrag = remember(density) {
        SeamReadoutDrag(with(density) { 14.dp.toPx() })
    }
    val seamWindow = seamLines.drop(
        seamOffset.coerceIn(
            0,
            maxOf(0, seamLines.size - SeamReadoutScroll.VIEWPORT_LINES),
        ),
    ).take(SeamReadoutScroll.VIEWPORT_LINES)
    val seamIndicator = SeamReadoutScroll.indicatorText(
        seamOffset, seamLines.size,
    )
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx -> EngineSurfaceView(ctx, host, input) },
            modifier = Modifier.fillMaxSize(),
        )
        // Menu tap layer: normalized tap -> core menu geometry.
        Box(Modifier.fillMaxSize().pointerInput(host) {
            detectTapGestures { offset ->
                if (host.shell.phase != GamePhase.PLAYING &&
                    host.shell.phase != GamePhase.AUTOMAP) {
                    host.onTouchTap(
                        offset.x / size.width, offset.y / size.height)
                }
            }
        })
        if (phase == GamePhase.PLAYING || phase == GamePhase.AUTOMAP) {
            TouchOverlay(input, host)
        }
        // R2 BLU proof: tier/mode readout so the RETRO auto-profile
        // can be verified on device. Small, translucent,
        // overlay-only; governor mode changes show on recompose.
        // R22 lane02 debug HUD: per-cluster seam mode readable
        // on device (GRAFTED vs host-driven fallback), same
        // translucent overlay treatment as tier/mode.
        // R37 lane02: bounded viewport (at most VIEWPORT_LINES
        // lines + indicator row, width-capped) instead of the
        // full readout covering title/pause; vertical drag
        // scrolls it (menu phases only, so the gameplay pads
        // keep the whole screen while playing). Every detail
        // line stays reachable verbatim by scrolling.
        Column(
            Modifier.align(Alignment.TopStart).padding(6.dp)
                .widthIn(max = 680.dp)
                .background(Color.Black.copy(alpha = 0.35f))
                .pointerInput(host, phase) {
                    if (phase != GamePhase.PLAYING &&
                        phase != GamePhase.AUTOMAP) {
                        detectVerticalDragGestures(
                            onDragEnd = { seamDrag.reset() },
                            onDragCancel = { seamDrag.reset() },
                        ) { change, dragAmount ->
                            change.consume()
                            val delta = seamDrag.onDrag(dragAmount)
                            if (delta != 0) {
                                seamOffset =
                                    host.scrollSeamReadout(delta)
                            }
                        }
                    }
                }
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            for (line in seamWindow) {
                Text(
                    line,
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            if (seamIndicator != null) {
                Text(
                    "\u25B2\u25BC $seamIndicator" +
                        "  DRAG / PGUP PGDN / L1 R1",
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        Text(
            "tier=${host.deviceTier} mode=$mode",
            color = Color.White.copy(alpha = 0.55f),
            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                .background(Color.Black.copy(alpha = 0.35f))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

/** SurfaceView blit (M11): indexed framebuffer at the modern
 *  viewport + PLAYPAL shift -> ARGB bitmap, presented with integer
 *  scaling / aspect correction from core Presentation math. Render
 *  time measured; FrameBudget downgrades the mode if busting. */
class EngineSurfaceView(
    context: android.content.Context,
    private val host: EngineHost,
    private val input: InputState,
) : SurfaceView(context), SurfaceHolder.Callback {
    @Volatile private var running = false
    private var thread: Thread? = null
    private var bitmap: Bitmap? = null
    private var argb = IntArray(0)
    private var paletteLut: IntArray? = null
    private var paletteLutIndex = -1
    private var paletteLutSource: Palette? = null
    private val paint = Paint()
    private val dstRect = Rect()

    init { holder.addCallback(this) }

    override fun surfaceCreated(holder: SurfaceHolder) {
        // surfaceCreated can re-fire after a destroy whose join
        // timed out; never run two render threads against one host.
        if (thread?.isAlive == true) { running = true; return }
        running = true
        thread = thread(name = "engine-render") {
            val governor = FrameGovernor()
            while (running) {
                if (host.paused) {
                    // Paused/backgrounded with a live surface: do not
                    // keep rendering+blitting at full rate (battery/
                    // thermal). Resume redraws on the next loop.
                    Thread.sleep(50)
                    continue
                }
                val frameStart = System.nanoTime()
                host.advance(frameStart) { input.ticCmd() }
                val (fb, paletteIndex) = host.renderFrame()
                blit(fb, paletteIndex)
                // Lane09: governor judges sim+render+blit work only.
                // lockCanvas() blocks on the buffer queue/vsync; folding
                // that wait into frameMs downgraded modes for waiting,
                // not for work.
                var workMs = (System.nanoTime() - frameStart) / 1_000_000.0
                val canvas: Canvas? = holder.lockCanvas()
                if (canvas != null) {
                    try {
                        host.surfaceWidth = canvas.width
                        host.surfaceHeight = canvas.height
                        paint.isFilterBitmap = host.displaySettings.smoothing
                        val rect = host.presentationRect(canvas.width, canvas.height, fb)
                        // Full-screen software clear + scaled drawBitmap
                        // is the priciest host step on BLU-class GPUs;
                        // skip the clear when the frame covers the canvas.
                        if (rect.left > 0 || rect.top > 0 ||
                            rect.left + rect.width < canvas.width ||
                            rect.top + rect.height < canvas.height) {
                            canvas.drawColor(android.graphics.Color.BLACK)
                        }
                        dstRect.set(rect.left, rect.top,
                            rect.left + rect.width, rect.top + rect.height)
                        // The scaled drawBitmap is the priciest host
                        // step on BLU-class hardware and was excluded
                        // from the governor, so it could never shed
                        // load for presentation cost. Time it (but
                        // still exclude the lockCanvas vsync wait).
                        val drawStart = System.nanoTime()
                        bitmap?.let { canvas.drawBitmap(it, null, dstRect, paint) }
                        workMs += (System.nanoTime() - drawStart) / 1_000_000.0
                    } finally {
                        holder.unlockCanvasAndPost(canvas)
                    }
                }
                // Frame governor: shed interpolation, then resolution,
                // then integer scale; settle ~0.5 s on choppy devices.
                val frameMs = (System.nanoTime() - frameStart) / 1_000_000.0
                governor.onFrame(workMs, host.displaySettings)?.let {
                    host.displaySettings = it
                }
                val capMs = DeviceProfile.frameCapMs(host.deviceTier)
                val sleepMs = capMs - frameMs.toLong()
                if (sleepMs > 0) Thread.sleep(sleepMs)
            }
        }
    }

    private fun blit(fb: FrameBuffer, paletteIndex: Int) {
        val current = bitmap
        if (current == null || current.width != fb.width || current.height != fb.height) {
            bitmap = Bitmap.createBitmap(fb.width, fb.height, Bitmap.Config.ARGB_8888)
            argb = IntArray(fb.width * fb.height)
        }
        val palettes = host.graphics?.palettes
        val palette: Palette? = palettes?.getOrNull(paletteIndex) ?: palettes?.firstOrNull()
        // Precomputed 256-entry ARGB LUT per palette shift: no
        // per-pixel Color.rgb() calls on low-end CPUs.
        // Key by palette identity too: a MegaDooM pack switch can
        // land on the same shift index with different colors.
        if (paletteLut == null || paletteLutIndex != paletteIndex ||
            paletteLutSource !== palette) {
            paletteLutIndex = paletteIndex
            paletteLutSource = palette
            paletteLut = IntArray(256) { index ->
                if (palette == null) {
                    (0xFF shl 24) or (index shl 16) or (index shl 8) or index
                } else {
                    (0xFF shl 24) or (palette.red(index) shl 16) or
                        (palette.green(index) shl 8) or palette.blue(index)
                }
            }
        }
        val lut = paletteLut!!
        for (i in fb.pixels.indices) {
            argb[i] = lut[fb.pixels[i].toInt() and 0xFF]
        }
        bitmap?.setPixels(argb, 0, fb.width, 0, 0, fb.width, fb.height)
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        host.surfaceWidth = width
        host.surfaceHeight = height
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        running = false
        thread?.join(500)
        thread = null
    }
}

/** M11 gesture pads view: left half virtual stick, right half look
 *  drag, multi-pointer tracked by pointer id. Buttons are Compose
 *  press/release overlays in TouchOverlay. */
class GesturePadView(
    context: android.content.Context,
    private val input: InputState,
) : android.view.View(context) {
    private var stickPointer = -1
    private var lookPointer = -1

    override fun onTouchEvent(event: MotionEvent): Boolean =
        synchronized(input) { onTouchEventLocked(event) }

    private fun onTouchEventLocked(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = event.actionIndex
                val x = event.getX(i); val y = event.getY(i)
                if (x < width * 0.45f && stickPointer < 0) {
                    stickPointer = event.getPointerId(i)
                    input.stick.onDown(x, y)
                } else if (lookPointer < 0) {
                    lookPointer = event.getPointerId(i)
                    input.lookPad.onDown(x)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.pointerCount) {
                    when (event.getPointerId(i)) {
                        stickPointer -> input.stick.onMove(event.getX(i), event.getY(i))
                        lookPointer -> input.lookPad.onMove(event.getX(i))
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP,
            MotionEvent.ACTION_CANCEL -> {
                val id = event.getPointerId(event.actionIndex)
                if (id == stickPointer) { stickPointer = -1; input.stick.onUp() }
                if (id == lookPointer) { lookPointer = -1; input.lookPad.onUp() }
                if (event.actionMasked == MotionEvent.ACTION_CANCEL) {
                    stickPointer = -1; lookPointer = -1
                    input.stick.onUp(); input.lookPad.onUp()
                    input.fireButton.releaseAll(); input.useButton.releaseAll()
                }
            }
        }
        return true
    }
}

@Composable
fun TouchOverlay(input: InputState, host: EngineHost) {
    // Compact translucent overlay controls over fullscreen game:
    // stick/look gesture layer full-screen, small buttons anchored
    // bottom-end, opacity from settings. Never reserves layout.
    val opacity = host.shell.demoSettings.touchOpacity.toFloat().coerceIn(0.2f, 1f)
    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx -> GesturePadView(ctx, input) },
            modifier = Modifier.fillMaxSize(),
        )
        Column(
            Modifier.align(Alignment.BottomEnd).padding(10.dp).alpha(opacity),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.End,
        ) {
            PressButton("FIRE", input.fireButton, input)
            PressButton("USE", input.useButton, input)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // R72: ask the host for the next OWNED weapon's slot.
                // Deriving it from input.weaponSlot was dead: ticCmd()
                // resets that field every tic, so every tap asked for
                // slot 1 (fist).
                OverlayChip("WEAPON") {
                    synchronized(input) { input.weaponSlot = host.nextWeaponSlotRequest() }
                }
                OverlayChip("MAP") { host.onMenuAction(MenuAction.AUTOMAP_TOGGLE) }
                // Touch-only users had no way to pause/save/quit
                // mid-game: menu taps are disabled while PLAYING.
                OverlayChip("PAUSE") { host.onMenuAction(MenuAction.PAUSE) }
            }
        }
        Text(
            "◯ MOVE", color = Color.White.copy(alpha = 0.45f * opacity),
            modifier = Modifier.align(Alignment.BottomStart).padding(14.dp),
        )
    }
}

@Composable
fun OverlayChip(label: String, onTap: () -> Unit) {
    Box(
        Modifier.size(width = 72.dp, height = 48.dp)
            .background(Color.Black.copy(alpha = 0.35f))
            .pointerInput(label) { detectTapGestures { onTap() } },
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Color.White.copy(alpha = 0.85f)) }
}

@Composable
fun PressButton(label: String, button: PadButton, input: InputState) {
    Box(
        Modifier.size(width = 84.dp, height = 52.dp)
            .background(Color.Black.copy(alpha = 0.35f))
            .pointerInput(button) {
                detectTapGestures(onPress = {
                    synchronized(input) { button.onDown() }
                    tryAwaitRelease()
                    synchronized(input) { button.onUp() }
                })
            },
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Color.White.copy(alpha = 0.9f)) }
}

