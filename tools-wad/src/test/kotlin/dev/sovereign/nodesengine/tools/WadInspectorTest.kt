package dev.sovereign.nodesengine.tools

import dev.sovereign.nodesengine.wad.SyntheticWad
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class WadInspectorTest {
    @Test fun inspectorReportsHeaderLumpsAndMaps() {
        val bytes = SyntheticWad.build("IWAD", listOf(
            "MAP01" to ByteArray(0), "THINGS" to ByteArray(100), "SECTORS" to ByteArray(260)))
        val report = WadInspector.inspect(bytes)
        assertTrue(report.contains("kind: IWAD"))
        assertTrue(report.contains("DOOM2"))
        assertTrue(report.contains("map MAP01:"))
        assertTrue(report.contains("THINGS"))
    }
    @Test fun inspectorReportsTypedError() {
        assertTrue(WadInspector.inspect(ByteArray(3)).startsWith("ERROR:"))
    }
}
