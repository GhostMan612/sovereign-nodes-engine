package dev.sovereign.nodesengine.ext

import dev.sovereign.nodesengine.core.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class SovereignContentTest {
    @Test fun sovereignRosterAndWardenRule() {
        val r = EngineRegistries(); SovereignContent.registerInto(r)
        assertEquals(8, r.things.size)
        val warden = r.things.all().single { it.name == "Warden" }
        assertFalse(warden.killable)
        assertFalse(warden.monster) // non-hostile proof shape
        assertEquals(AttackKind.NONE, warden.attackKind)
        assertTrue(r.things.all().filter { it.name != "Warden" }.all { it.monster })
        assertEquals(0, warden.directorCost)
        assertEquals(5, SovereignContent.eliteGrafts.size)
    }
}
