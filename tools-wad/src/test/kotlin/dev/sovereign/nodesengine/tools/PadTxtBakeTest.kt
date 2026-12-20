package dev.sovereign.nodesengine.tools

import dev.sovereign.nodesengine.core.BuildKind
import dev.sovereign.nodesengine.core.PadTxt
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/** Round5 lane03: bake-side txt capture + arenapad-gate CLI parsing.
 *  Synthetic txt bytes in a temp dir only — no author txt, no WAD. */
class PadTxtBakeTest {

    @TempDir lateinit var dir: File

    private fun txt(name: String, content: String): File =
        File(dir, name).apply { writeText(content) }

    @Test fun captureHashesExactBytes() {
        val file = txt("author.txt", "synthetic author txt\nsecond line\n")
        val capture = capturePadTxt("dwango5-map01", file)
        assertTrue(capture is PadTxtCapture.Ok, "$capture")
        val ev = (capture as PadTxtCapture.Ok).evidence
        assertEquals("dwango5-map01", ev.padId)
        assertEquals("author.txt", ev.txtFileName) // basename only
        assertEquals(file.length(), ev.sizeBytes)
        assertEquals(PadTxt.sha256Hex(file.readBytes()), ev.sha256)
        assertEquals(
            "pad-txt padId=dwango5-map01 file=pad-dwango5-map01.txt " +
                "sha256=${ev.sha256} bytes=${ev.sizeBytes}",
            padTxtEvidenceLine(ev))
    }

    @Test fun captureFailsClosed() {
        val cases = listOf(
            File(dir, "missing.txt"),                       // absent
            txt("empty.txt", ""),                           // empty
            txt("renamed.wad", "not a txt"),                // wrong extension
            File(dir, "binary.txt").apply {                 // NUL = wrong file
                writeBytes(byteArrayOf(0x49, 0x57, 0x41, 0x44, 0, 1, 2)) },
            File(dir, "huge.txt").apply {                   // over cap
                writeBytes(ByteArray((PadTxt.MAX_TXT_BYTES + 1).toInt()) { 'x'.code.toByte() }) },
            dir,                                            // not a file
        )
        for (file in cases) {
            val capture = capturePadTxt("dwango5-map01", file)
            assertTrue(capture is PadTxtCapture.Err, "${file.name} -> $capture")
        }
    }

    @Test fun gatePassesOnlyWithTxtPresent() {
        val file = txt("author.txt", "synthetic\n")
        // Declared, no txt supplied: denied.
        val noTxt = parseArenaPadGateArgs(
            arrayOf("arenapad-gate", "personal", "dwango5-map01"))!!
        assertTrue(runArenaPadGate(noTxt).first.isNotEmpty())
        // Declared + txt present: personal passes, evidence returned.
        val withTxt = parseArenaPadGateArgs(arrayOf(
            "arenapad-gate", "personal",
            "--pad-txt", "dwango5-map01=${file.absolutePath}",
            "dwango5-map01"))!!
        val (denials, evidence) = runArenaPadGate(withTxt)
        assertTrue(denials.isEmpty(), "$denials")
        assertEquals(1, evidence.size)
        // Same txt, distributable: PERSONAL_ONLY still denies.
        val dist = parseArenaPadGateArgs(arrayOf(
            "arenapad-gate", "distributable",
            "--pad-txt", "dwango5-map01=${file.absolutePath}",
            "dwango5-map01"))!!
        assertTrue(runArenaPadGate(dist).first.isNotEmpty())
        // GothicDM MAP05 (lane02) + captured txt (lane03): personal
        // passes by design; distributable still denied.
        val gothic = parseArenaPadGateArgs(arrayOf(
            "arenapad-gate", "personal",
            "--pad-txt", "gothicdm-arena=${file.absolutePath}",
            "gothicdm-arena"))!!
        assertTrue(runArenaPadGate(gothic).first.isEmpty())
        val gothicDist = parseArenaPadGateArgs(arrayOf(
            "arenapad-gate", "distributable",
            "--pad-txt", "gothicdm-arena=${file.absolutePath}",
            "gothicdm-arena"))!!
        assertTrue(runArenaPadGate(gothicDist).first.isNotEmpty())
        // Txt for undeclared pad / missing file: denied, not skipped.
        val undeclared = parseArenaPadGateArgs(arrayOf(
            "arenapad-gate", "personal",
            "--pad-txt", "brit11-map01=${file.absolutePath}",
            "dwango5-map01"))!!
        assertTrue(runArenaPadGate(undeclared).first.isNotEmpty())
        val missing = parseArenaPadGateArgs(arrayOf(
            "arenapad-gate", "personal",
            "--pad-txt", "dwango5-map01=${File(dir, "nope.txt").absolutePath}",
            "dwango5-map01"))!!
        val missingDenials = runArenaPadGate(missing).first
        assertEquals(1, missingDenials.size, "$missingDenials") // capture error only
        // No pads, no txt: pass.
        val none = parseArenaPadGateArgs(arrayOf("arenapad-gate", "personal"))!!
        assertTrue(runArenaPadGate(none).first.isEmpty())
    }

    @Test fun gateArgParsingFailsClosed() {
        assertNull(parseArenaPadGateArgs(arrayOf("arenapad-gate")))
        assertNull(parseArenaPadGateArgs(arrayOf("arenapad-gate", "public")))
        assertNull(parseArenaPadGateArgs(
            arrayOf("arenapad-gate", "personal", "--pad-txt")))
        assertNull(parseArenaPadGateArgs(
            arrayOf("arenapad-gate", "personal", "--pad-txt", "no-equals")))
        assertNull(parseArenaPadGateArgs(
            arrayOf("arenapad-gate", "personal", "--pad-txt", "=path.txt")))
        assertNull(parseArenaPadGateArgs(
            arrayOf("arenapad-gate", "personal", "--pad-txt", "dwango5-map01=")))
        assertNull(parseArenaPadGateArgs(
            arrayOf("arenapad-gate", "personal", "--bogus", "dwango5-map01")))
        // Path may contain '=' and spaces (single argv token).
        val parsed = parseArenaPadGateArgs(arrayOf(
            "arenapad-gate", "personal",
            "--pad-txt", "dwango5-map01=/bake dir/a=b.txt",
            "dwango5-map01"))!!
        assertEquals(BuildKind.PERSONAL, parsed.build)
        assertEquals(listOf("dwango5-map01"), parsed.padIds)
        assertEquals(
            listOf("dwango5-map01" to "/bake dir/a=b.txt"), parsed.padTxtPaths)
    }

    // ---- Round7 lane08 ----

    @Test fun captureRejectsWhitespaceOnlyAndSharedTxt() {
        val blank = txt("blank.txt", "  \r\n\t \n")
        assertTrue(capturePadTxt("dwango5-map01", blank)
            is PadTxtCapture.Err)
        // Same file offered for two pads: capture succeeds per pad,
        // the gate denies the shared hash for both.
        val file = txt("author.txt", "synthetic\n")
        val shared = parseArenaPadGateArgs(arrayOf(
            "arenapad-gate", "personal",
            "--pad-txt", "dwango5-map01=${file.absolutePath}",
            "--pad-txt", "gothicdm-arena=${file.absolutePath}",
            "dwango5-map01", "gothicdm-arena"))!!
        val denials = runArenaPadGate(shared).first
        assertTrue(denials.any { it.contains("multiple pads") }, "$denials")
        // Greenwar II MAP09: captured txt passes personal, never
        // distributable (PERSONAL_ONLY), like the other three pads.
        val green = parseArenaPadGateArgs(arrayOf(
            "arenapad-gate", "personal",
            "--pad-txt", "greenwar2-map09=${file.absolutePath}",
            "greenwar2-map09"))!!
        assertTrue(runArenaPadGate(green).first.isEmpty())
        val greenDist = parseArenaPadGateArgs(arrayOf(
            "arenapad-gate", "distributable",
            "--pad-txt", "greenwar2-map09=${file.absolutePath}",
            "greenwar2-map09"))!!
        assertTrue(runArenaPadGate(greenDist).first.isNotEmpty())
    }
}
