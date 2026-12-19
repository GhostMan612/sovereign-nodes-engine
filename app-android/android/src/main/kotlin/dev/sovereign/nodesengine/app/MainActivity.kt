package dev.sovereign.nodesengine.app

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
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
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import dev.sovereign.nodesengine.render.DeviceProfile
import dev.sovereign.nodesengine.render.DisplayMode
import dev.sovereign.nodesengine.render.FrameGovernor
import dev.sovereign.nodesengine.render.DisplaySettings
import dev.sovereign.nodesengine.render.FrameBuffer
import dev.sovereign.nodesengine.sim.TicCmd
import dev.sovereign.nodesengine.wad.Palette
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.concurrent.thread
import kotlin.math.abs

/**
 * M4-8 Android shell: Compose menus over a SurfaceView blit of the
 * 320x200 indexed framebuffer (PLAYPAL palette -> ARGB, palette-shift
 * index from HUD), SAF WAD import into filesDir/wads/, touch overlay
 * (left move pad, right look/fire/use/weapon), gamepad + keyboard/
 * mouse normalized to the same TicCmd stream. Lifecycle pause zeroes
 * the accumulator (no sim drift). No NDK, no native code.
 *
 * NOTE: code-complete but NOT compiled on the build VM (no Android
 * SDK there). Laptop/device leg: docs/phase01/ANDROID-LAPTOP-LEG.md.
 */

private val android.content.Context.dataStore by preferencesDataStore(name = "settings")

class MainActivity : ComponentActivity() {
    private lateinit var host: EngineHost
    private val input = InputState()
    private var audioFocus: AudioFocusHandler? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // UltraDooM demo (WO-D1): personal flavor = baked pack, no
        // SAF/BYO ever. Public flavor keeps the import path.
        val personal = BuildConfig.FLAVOR == "personal"
        host = EngineHost(filesDir, FrontDoorConfig(
            flavor = if (personal) BuildFlavor.PERSONAL else BuildFlavor.PUBLIC,
            demo = personal))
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
            CoroutineScope(Dispatchers.IO).launch {
                saveDemoSettings(this@MainActivity, settings)
            }
        }
        // M5: audio focus loss pauses audio (not sim); gain resumes.
        audioFocus = AudioFocusHandler(this) { gained ->
            host.audioSettings = host.audioSettings.copy(paused = !gained)
        }
        audioFocus?.request()
        host.audioSink.start()
        var fatal: String? = null
        if (personal) {
            // Fail-closed baked pack from assets (laptop-baked,
            // git-ignored). Failure = fatal screen, never a picker.
            try {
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
                if (!host.loadBakedPack(manifestJson, packAssets)) fatal = host.status
            } catch (e: Exception) {
                fatal = "Baked pack missing: ${e.message}. " +
                    "Run scripts/bake-pack.sh on the laptop."
            }
            loadDemoSettings()
        } else {
            val bundled = File(filesDir, "wads/freedoom1.wad")
            if (bundled.exists()) host.loadWad(bundled.readBytes())
        }
        setContent {
            if (fatal != null) {
                Box(Modifier.fillMaxSize().background(Color.Black)
                    .padding(24.dp)) {
                    Text("ULTRADOOM\n\n$fatal", color = Color.Red)
                }
            } else if (personal) {
                DemoScreen(host, input)
            } else {
                EngineScreen(host, input) { uri -> importWad(uri) }
            }
        }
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
            audioFocus?.request()
            host.audioSettings = host.audioSettings.copy(paused = false)
        }
    }

    override fun onDestroy() {
        if (::host.isInitialized) { host.shutdownMusic(); host.audioSink.stop() }
        audioFocus?.abandon()
        super.onDestroy()
    }

    /** SAF import wizard (M11): pick -> core validate/classify/plan
     *  -> install into app-private filesDir/wads/. */
    private fun importWad(uri: Uri): String {
        return try {
            val bytes = contentResolver.openInputStream(uri)?.readBytes()
                ?: return "Could not open picked file"
            val name = uri.lastPathSegment?.substringAfterLast('/')
            host.importWadWizard(bytes, name)
        } catch (e: Exception) {
            "Import failed: ${e.message}"
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (input.onKey(keyCode, true, host)) return true
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (input.onKey(keyCode, false, host)) return true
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

    fun ticCmd(): TicCmd {
        // Gesture pads feed the same normalized stream.
        if (stick.active) {
            forward = stick.forwardUnits()
            side = stick.sideUnits()
        }
        turn += lookPad.consumeTurn()
        var buttons = 0
        if (use || useButton.held) buttons = buttons or TicCmd.BUTTON_USE
        if (fire || fireButton.held) buttons = buttons or TicCmd.BUTTON_FIRE
        if (weaponSlot in 1..7) buttons = buttons or TicCmd.weaponButton(weaponSlot)
        val cmd = TicCmd(forward, side, turn, buttons)
        turn = 0 // look delta consumed per tic
        weaponSlot = 0
        return cmd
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
                in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_7 ->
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

private fun MainActivity.loadDemoSettings() {
    runBlocking {
        val prefs = dataStore.data.first()
        host.applyDemoSettings(DemoSettings(
            musicVolume = (prefs[floatPreferencesKey("musicVolume")] ?: 0.8f).toDouble(),
            sfxVolume = (prefs[floatPreferencesKey("sfxVolume")] ?: 0.9f).toDouble(),
            displayMode = prefs[stringPreferencesKey("displayMode")] ?: "HD960",
            skill = prefs[intPreferencesKey("skill")] ?: host.shell.config.skill,
            touchOpacity = (prefs[floatPreferencesKey("touchOpacity")] ?: 0.85f).toDouble(),
        ))
    }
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
    LaunchedEffect(host) {
        while (true) { phase = host.shell.phase; delay(100) }
    }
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
        // R2 BLU proof: personal flavor had no tier/mode readout
        // (DEBUG panel is public-flavor only), so RETRO auto-profile
        // could not be verified on device. Small, translucent,
        // overlay-only; governor mode changes show on recompose.
        Text(
            "tier=${host.deviceTier} mode=${host.displaySettings.mode}",
            color = Color.White.copy(alpha = 0.55f),
            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                .background(Color.Black.copy(alpha = 0.35f))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
fun EngineScreen(host: EngineHost, input: InputState, onImport: (Uri) -> String) {
    val context = LocalContext.current
    var status by remember { mutableStateOf(host.status) }
    var showDebug by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) status = onImport(uri) }

    // Fullscreen game; debug controls are a hidden overlay panel
    // behind a small DEBUG chip (Glenn BLU report: button column
    // ate over half the screen).
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx -> EngineSurfaceView(ctx, host, input) },
            modifier = Modifier.fillMaxSize(),
        )
        TouchOverlay(input, host)
        Box(
            Modifier.align(Alignment.TopEnd).padding(6.dp)
                .background(Color.Black.copy(alpha = 0.35f))
                .pointerInput(Unit) {
                    detectTapGestures { showDebug = !showDebug }
                }.padding(horizontal = 8.dp, vertical = 4.dp),
        ) { Text("DEBUG", color = Color.White.copy(alpha = 0.7f)) }
        if (showDebug) {
            Column(
                Modifier.align(Alignment.TopEnd).padding(top = 40.dp, end = 6.dp)
                    .background(Color.Black.copy(alpha = 0.75f)).padding(8.dp),
            ) {
                Text(status, color = Color.White)
                Text("tier=${host.deviceTier} mode=${host.displaySettings.mode}",
                    color = Color.White)
                Button(onClick = { picker.launch(arrayOf("*/*")) }) { Text("Import WAD (SAF)") }
                Button(onClick = { status = host.quickSave() }) { Text("Quicksave") }
                Button(onClick = { status = host.quickLoad() }) { Text("Quickload") }
                Button(onClick = {
                    val modes = DisplayMode.entries
                    val next = modes[(host.displaySettings.mode.ordinal + 1) % modes.size]
                    host.displaySettings = host.displaySettings.copy(
                        mode = next, userOverride = true)
                    status = "Display: $next"
                }) { Text("Display: ${host.displaySettings.mode}") }
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose { /* surface thread stops in surfaceDestroyed */ }
    }
    // Settings persistence (DataStore): skill + door, read once at start.
    remember {
        runBlocking {
            val prefs = context.dataStore.data.first()
            val skill = prefs[intPreferencesKey("skill")] ?: 3
            val door = prefs[stringPreferencesKey("door")] ?: "CAMPAIGN"
            // M5 volumes persisted alongside skill/door.
            host.audioSettings = host.audioSettings.copy(
                musicVolume = (prefs[floatPreferencesKey("musicVolume")] ?: 0.8f).toDouble(),
                sfxVolume = (prefs[floatPreferencesKey("sfxVolume")] ?: 0.9f).toDouble(),
                // M6 B/OPL bank; OPL falls back to B without GENMIDI.
                musicBank = runCatching {
                    dev.sovereign.nodesengine.audio.MusicBankKind.valueOf(
                        prefs[stringPreferencesKey("musicBank")] ?: "SIMPLE_FM")
                }.getOrDefault(dev.sovereign.nodesengine.audio.MusicBankKind.SIMPLE_FM),
            )
            // M11 display settings persisted alongside skill/door.
            // Lane09: public flavor never applied the low-end profile
            // (only personal applyDemoSettings did), so BLU-class
            // devices started at HD960+interpolation here.
            host.displaySettings = DeviceProfile.settingsFor(
                host.deviceTier, DisplaySettings(
                mode = runCatching {
                    DisplayMode.valueOf(prefs[stringPreferencesKey("displayMode")] ?: "HD960")
                }.getOrDefault(DisplayMode.HD960),
                userOverride = prefs[booleanPreferencesKey("displayOverride")] ?: false,
                integerScale = prefs[booleanPreferencesKey("integerScale")] ?: true,
                aspectCorrection = prefs[booleanPreferencesKey("aspectCorrection")] ?: true,
                smoothing = prefs[booleanPreferencesKey("smoothing")] ?: false,
                widescreen = prefs[booleanPreferencesKey("widescreen")] ?: true,
                interpolation = prefs[booleanPreferencesKey("interpolation")] ?: true,
            ))
            host.shell.config = host.shell.config.copy(
                skill = skill,
                door = runCatching {
                    dev.sovereign.nodesengine.game.FrontDoor.valueOf(door)
                }.getOrDefault(dev.sovereign.nodesengine.game.FrontDoor.CAMPAIGN),
            )
        }
        true
    }
}

suspend fun saveSettings(
    context: android.content.Context, skill: Int, door: String,
    musicVolume: Float = 0.8f, sfxVolume: Float = 0.9f,
    display: DisplaySettings = DisplaySettings(),
) {
    context.dataStore.edit { prefs ->
        prefs[intPreferencesKey("skill")] = skill
        prefs[stringPreferencesKey("door")] = door
        prefs[floatPreferencesKey("musicVolume")] = musicVolume
        prefs[floatPreferencesKey("sfxVolume")] = sfxVolume
        prefs[stringPreferencesKey("displayMode")] = display.mode.name
        prefs[booleanPreferencesKey("displayOverride")] = display.userOverride
        prefs[booleanPreferencesKey("integerScale")] = display.integerScale
        prefs[booleanPreferencesKey("aspectCorrection")] = display.aspectCorrection
        prefs[booleanPreferencesKey("smoothing")] = display.smoothing
        prefs[booleanPreferencesKey("widescreen")] = display.widescreen
        prefs[booleanPreferencesKey("interpolation")] = display.interpolation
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
    private val paint = Paint()
    private val dstRect = Rect()

    init { holder.addCallback(this) }

    override fun surfaceCreated(holder: SurfaceHolder) {
        running = true
        thread = thread(name = "engine-render") {
            val governor = FrameGovernor()
            while (running) {
                val frameStart = System.nanoTime()
                host.advance(frameStart) { input.ticCmd() }
                val (fb, paletteIndex) = host.renderFrame()
                blit(fb, paletteIndex)
                // Lane09: governor judges sim+render+blit work only.
                // lockCanvas() blocks on the buffer queue/vsync; folding
                // that wait into frameMs downgraded modes for waiting,
                // not for work.
                val workMs = (System.nanoTime() - frameStart) / 1_000_000.0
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
                        bitmap?.let { canvas.drawBitmap(it, null, dstRect, paint) }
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
        if (paletteLut == null || paletteLutIndex != paletteIndex) {
            paletteLutIndex = paletteIndex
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

    override fun onTouchEvent(event: MotionEvent): Boolean {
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
            PressButton("FIRE", input.fireButton)
            PressButton("USE", input.useButton)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OverlayChip("WEAPON") { input.weaponSlot = (input.weaponSlot % 9) + 1 }
                OverlayChip("MAP") { host.onMenuAction(MenuAction.AUTOMAP_TOGGLE) }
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
        Modifier.size(width = 72.dp, height = 40.dp)
            .background(Color.Black.copy(alpha = 0.35f))
            .pointerInput(label) { detectTapGestures { onTap() } },
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Color.White.copy(alpha = 0.85f)) }
}

@Composable
fun PressButton(label: String, button: PadButton) {
    Box(
        Modifier.size(width = 84.dp, height = 52.dp)
            .background(Color.Black.copy(alpha = 0.35f))
            .pointerInput(button) {
                detectTapGestures(onPress = {
                    button.onDown()
                    tryAwaitRelease()
                    button.onUp()
                })
            },
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Color.White.copy(alpha = 0.9f)) }
}

// Keep Intent import referenced for SAF result plumbing on older APIs.
@Suppress("unused")
private val safIntentHint = Intent.ACTION_OPEN_DOCUMENT
