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

    @Test fun registersVanillaLineSpecials() {
        val r = EngineRegistries(); VanillaContent.registerInto(r)
        // Documented specials across the 1-137 range.
        assertEquals(SpecialKind.DOOR, r.linedefSpecials[1]!!.kind)
        assertEquals(KeyColor.BLUE, r.linedefSpecials[26]!!.key)
        assertEquals(SpecialKind.LIFT, r.linedefSpecials[62]!!.kind)
        assertEquals(SpecialKind.TELEPORT, r.linedefSpecials[97]!!.kind)
        assertTrue(r.linedefSpecials[97]!!.repeatable)
        assertFalse(r.linedefSpecials[39]!!.repeatable)
        assertTrue(r.linedefSpecials[125]!!.monstersOnly)
        assertEquals(SpecialKind.EXIT_SECRET, r.linedefSpecials[51]!!.kind)
        assertEquals(SpecialKind.EXIT_NORMAL, r.linedefSpecials[52]!!.kind)
        assertEquals(SpecialTrigger.WALK, r.linedefSpecials[52]!!.trigger)
        assertNotNull(r.linedefSpecials[137])
        // Reserved Sovereign/ID24 ranges untouched by vanilla table.
        assertTrue(r.linedefSpecials.all().all { it.number in 1..137 })
        assertTrue(r.linedefSpecials.size >= 120, "specials=${r.linedefSpecials.size}")
    }
}
