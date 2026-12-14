package dev.sovereign.nodesengine.vanilla

import dev.sovereign.nodesengine.core.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class VanillaContentTest {
    @Test fun registersVanillaAndId24Roster() {
        val r = EngineRegistries(); VanillaContent.registerInto(r)
        assertEquals(1000, r.things[ThingId(3003)]!!.hitPoints) // Baron
        assertEquals("Ghoul", r.things[ThingId(3007)]!!.name)
        assertEquals(1000, r.things[ThingId(3011)]!!.hitPoints) // Vassago
        assertNotNull(r.weapons[WeaponId("flamethrower")])
        assertNotNull(r.weapons[WeaponId("calamity-blade")])
        assertTrue(r.things.all().all { it.directorCost > 0 })
    }
}
