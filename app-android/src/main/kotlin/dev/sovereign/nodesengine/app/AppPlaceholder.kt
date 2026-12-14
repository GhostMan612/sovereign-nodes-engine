package dev.sovereign.nodesengine.app

/**
 * Android shell placeholder (M0).
 *
 * Honest state: this module is a plain Kotlin/JVM placeholder because the
 * build VM has no Android SDK. It does NOT compile against Android, has no
 * Activity/Compose/SurfaceView, and produces no APK. The real shell
 * (Compose UI, SurfaceView blit, SAF WAD import, touch/gamepad input)
 * lands when an Android SDK is available on the build machine or Glenn's
 * Latitude. Engine modules it will host are pure Kotlin/JVM by design.
 */
object AppPlaceholder {
    const val STATUS: String = "M0 placeholder — Android shell not yet built (no Android SDK on VM)"
}
