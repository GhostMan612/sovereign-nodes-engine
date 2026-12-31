package dev.sovereign.nodesengine.game

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Round-4 lane03: Glenn locked 15 Dec 2026 — personal baked build,
 * no BYO/import/SAF ever. The former public flavor (SAF picker,
 * import wizard, filesDir/wads install) is removed; these tests
 * prove no picker/SAF API remains in production sources and that
 * the personal baked fail-closed path is still the only loader.
 * Source scan is over production trees only (comments may still
 * say "no SAF/BYO"; APIs may not exist).
 */
class NoByoSafTest {

    private fun repoRoot(): File {
        // Gradle test runs with the module dir as cwd; the custom
        // harness must run from the repo root or pass
        // -Dsne.repoRoot=<repo>. Class-location ancestors cover a
        // build dir inside the checkout.
        val starts = mutableListOf<File>()
        System.getProperty("sne.repoRoot")?.let { starts += File(it) }
        starts += File(System.getProperty("user.dir"))
        runCatching {
            starts += File(javaClass.protectionDomain.codeSource
                .location.toURI())
        }
        for (start in starts) {
            var dir: File? = start.absoluteFile
            while (dir != null) {
                if (File(dir, "settings.gradle.kts").isFile &&
                    File(dir, "app-android/android").isDirectory) return dir
                dir = dir.parentFile
            }
        }
        error("repo root not found from $starts; run from repo root " +
            "or pass -Dsne.repoRoot=<repo>")
    }

    private fun productionSources(): List<File> {
        val root = repoRoot()
        val trees = listOf(
            "app-android/android/src/main",
            "app-android/src/main",
            "engine-core/src/main",
            "engine-vanilla/src/main",
            "engine-ext/src/main",
            "tools-wad/src/main",
        )
        val files = trees.flatMap { tree ->
            File(root, tree).walkTopDown()
                .filter { it.isFile && it.extension in setOf("kt", "xml") }
                .toList()
        } + File(root, "app-android/android/build.gradle.kts.template")
        assertTrue(files.size > 50, "scan found only ${files.size} files")
        return files
    }

    @Test fun noPickerOrSafApiRemainsInProductionSources() {
        val forbidden = listOf(
            "OpenDocument", "ACTION_OPEN_DOCUMENT", "ACTION_GET_CONTENT",
            "GetContent", "rememberLauncherForActivityResult",
            "ActivityResultContracts", "contentResolver",
            "takePersistableUriPermission", "DocumentFile",
            "ImportWizard", "importWadWizard", "Import WAD",
            "BuildFlavor.PUBLIC", "create(\"public\")",
            "assemblePublic", "\"wads\"",
        )
        val hits = mutableListOf<String>()
        for (file in productionSources()) {
            val text = file.readText()
            for (token in forbidden) {
                if (token in text) hits += "${file.name}: $token"
            }
        }
        assertTrue(hits.isEmpty(), "BYO/SAF remnants: $hits")
    }

    @Test fun personalIsTheOnlyFlavor() {
        assertEquals(listOf(BuildFlavor.PERSONAL), BuildFlavor.entries)
        assertEquals(BuildFlavor.PERSONAL, FrontDoorConfig().flavor)
        val template = File(repoRoot(),
            "app-android/android/build.gradle.kts.template").readText()
        assertTrue("create(\"personal\")" in template)
        assertTrue("verifyPersonalPack" in template)
    }

    @Test fun bakedFailClosedPathIsTheOnlyLoader() {
        val root = repoRoot()
        val main = File(root, "app-android/android/src/main/kotlin/" +
            "dev/sovereign/nodesengine/app/MainActivity.kt").readText()
        val host = File(root, "app-android/android/src/main/kotlin/" +
            "dev/sovereign/nodesengine/app/EngineHost.kt").readText()
        // Baked pack load + fatal screen on failure: intact.
        assertTrue("loadBakedPack(manifestJson, packAssets)" in main)
        assertTrue("Baked pack missing" in main)
        assertTrue("fun loadBakedPack(" in host)
        assertTrue("PackLoader.load(manifestJson, assets)" in host)
        // No single-WAD / arbitrary-bytes loader left on the host:
        // bytes enter only via the hash-verified baked pack.
        assertTrue("fun loadWad(" !in host)
        assertTrue("fun loadWads(" !in host)
    }

    @Test fun coldStartPackAndSettingsLoadOffMainThread() {
        val main = File(repoRoot(), "app-android/android/src/main/kotlin/" +
            "dev/sovereign/nodesengine/app/MainActivity.kt").readText()
        assertTrue("runBlocking" !in main)
        assertTrue("withContext(Dispatchers.IO)" in main)
        assertTrue("bootBakedPack(host)" in main)
        assertTrue("Loading baked pack" in main)
        assertTrue("private suspend fun MainActivity.loadDemoSettings" in main)
    }
}
