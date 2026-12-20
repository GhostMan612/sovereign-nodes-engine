package dev.sovereign.nodesengine.vanilla

import dev.sovereign.nodesengine.core.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class VanillaContentTest {
    @Test fun registersVanillaAndId24Roster() {
        val r = EngineRegistries(); VanillaContent.registerInto(r)
        assertEquals(1000, r.things[ThingId(3003)]!!.hitPoints) // Baron
        assertEquals("Ghoul", r.things[ThingId(36864)]!!.name)
        assertEquals(1000, r.things[ThingId(36868)]!!.hitPoints) // Vassago
        assertNotNull(r.weapons[WeaponId("flamethrower")])
        assertNotNull(r.weapons[WeaponId("calamity-blade")])
        // Full Doom I+II monster roster present as monsters.
        val monsters = r.things.all().filter { it.monster }
        assertTrue(monsters.size >= 24, "monsters=${monsters.size}")
        assertEquals(4000, r.things[ThingId(16)]!!.hitPoints) // Cyberdemon
        assertEquals(3000, r.things[ThingId(7)]!!.hitPoints) // Spider Mastermind
        assertEquals(AttackKind.ARCHVILE, r.things[ThingId(64)]!!.attackKind)
        assertEquals(AttackKind.PAIN_SPAWN, r.things[ThingId(71)]!!.attackKind)
        assertEquals(AttackKind.EXPLODE, r.things[ThingId(36865)]!!.attackKind) // Banshee
        // Pickups + barrel.
        assertEquals(PickupKind.WEAPON, r.things[ThingId(82)]!!.pickupKind) // SSG
        assertEquals(PickupKind.KEY, r.things[ThingId(5)]!!.pickupKind)
        assertTrue(r.things[ThingId(2035)]!!.explodesOnDeath)
        // Weapons carry combat data.
        val bfg = r.weapons[WeaponId("bfg9000")]!!
        assertEquals(40, bfg.tracers); assertEquals(AmmoType.CELLS, bfg.ammoType)
        assertEquals(20, r.weapons[WeaponId("super-shotgun")]!!.pellets)
        assertTrue(r.weapons.all().all { it.damageMax > 0 })
    }

    @Test fun activeSoundPresenceIsDocumentedData() {
        // D5 round 19: every vanilla chasing monster documents an
        // active sound (DoomWiki monster data tables); Commander
        // Keen and Boss Brain do not chase and define none. The
        // 3/256-per-Chase draw itself was falsified isolated and
        // reverted (D5-ROUND19.md); the data is kept inert.
        val r = EngineRegistries(); VanillaContent.registerInto(r)
        for (id in listOf(3004, 9, 3001, 3002, 58, 3006, 3005, 69,
            3003, 16, 7, 65, 64, 66, 67, 68, 71, 84)) {
            assertTrue(r.things[ThingId(id)]!!.activeSound,
                "thing $id should define an active sound")
        }
        assertFalse(r.things[ThingId(72)]!!.activeSound) // Keen
        assertFalse(r.things[ThingId(88)]!!.activeSound) // Boss Brain
        assertFalse(r.things[ThingId(2035)]!!.activeSound) // barrel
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
        // 102 is S1 floor lower to highest neighbor, not an exit
        // (R27 lane B: misregistration exited Freedoom E1M2).
        assertEquals(SpecialKind.FLOOR_MOVE, r.linedefSpecials[102]!!.kind)
        assertEquals(SpecialTrigger.USE, r.linedefSpecials[102]!!.trigger)
        assertFalse(r.linedefSpecials[102]!!.repeatable)
        assertNotNull(r.linedefSpecials[137])
        // Vanilla table 1-137; ID24 reserved specials 2048-2098 (M9).
        assertTrue(r.linedefSpecials.all().all {
            it.number in 1..137 || it.number in 2048..2098
        })
        assertTrue(r.linedefSpecials[2048]!!.id24)
        assertEquals(SpecialKind.MUSIC_CHANGE, r.linedefSpecials[2057]!!.kind)
        assertTrue(r.linedefSpecials.size >= 120, "specials=${r.linedefSpecials.size}")
    }
}
