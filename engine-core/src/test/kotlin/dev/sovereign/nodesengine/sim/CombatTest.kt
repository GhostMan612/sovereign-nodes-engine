package dev.sovereign.nodesengine.sim

import dev.sovereign.nodesengine.core.*
import dev.sovereign.nodesengine.render.SyntheticMapWad
import dev.sovereign.nodesengine.wad.MapLoader
import dev.sovereign.nodesengine.wad.MapResult
import dev.sovereign.nodesengine.wad.WadParser
import dev.sovereign.nodesengine.wad.WadResult
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

/**
 * M3 acceptance tests. Definitions are registered here through the same
 * registry API engine-vanilla/engine-ext use (full tables verified in
 * those modules' tests).
 */
class CombatTest {
    private fun registries(): EngineRegistries {
        val r = EngineRegistries()
        fun monster(
            id: Int, name: String, hp: Int, speed: Int, radius: Int, cost: Int,
            attack: AttackKind, melee: Int = 0, missile: Int = 0, missileSpeed: Int = 0,
            pain: Int = 200, flying: Boolean = false, painTime: Int = 6, chase: Int = 0, idle: Int = 10,
        ) = r.things.register(
            ThingDefinition(
                ThingId(id), name, hp, speed, radius, setOf(CombatRole.FODDER),
                directorCost = cost, monster = true, flying = flying, painChance = pain,
                attackKind = attack, meleeDamage = melee, missileDamage = missile,
                missileSpeed = missileSpeed, solid = true, painTimeTics = painTime,
                chaseFrameTics = chase, idleFrameTics = idle,
            )
        )
        monster(3004, "Zombieman", 20, 8, 20, 10, AttackKind.HITSCAN, missile = 15)
        monster(3001, "Imp", 60, 8, 20, 25, AttackKind.PROJECTILE, melee = 24, missile = 24, missileSpeed = 10, painTime = 4)
        monster(3002, "Demon", 150, 10, 30, 40, AttackKind.MELEE, melee = 40, pain = 180, chase = 2)
        monster(3006, "Lost Soul", 100, 8, 16, 30, AttackKind.CHARGE, melee = 24, flying = true)
        monster(64, "Arch-vile", 700, 15, 20, 220, AttackKind.ARCHVILE, missile = 90, pain = 10)
        monster(3005, "Cacodemon", 400, 8, 31, 90, AttackKind.PROJECTILE, melee = 40, missile = 40, missileSpeed = 10, pain = 128, flying = true, idle = 15)
        monster(71, "Pain Elemental", 400, 8, 31, 120, AttackKind.PAIN_SPAWN, flying = true)
        monster(67, "Mancubus", 600, 8, 48, 160, AttackKind.PROJECTILE, missile = 64, missileSpeed = 20, chase = 4)
        monster(88, "Boss Brain", 250, 0, 16, 0, AttackKind.ICON_SPAWN, pain = 0)
        // Warden shape (engine-ext registers the real one).
        r.things.register(
            ThingDefinition(
                ThingId(3107), "Warden", 10_000, 0, 32, setOf(CombatRole.GUARDIAN),
                killable = false, monster = false, solid = true,
            )
        )
        r.things.register(
            ThingDefinition(
                ThingId(2035), "Explosive Barrel", 20, 0, 10, setOf(CombatRole.AREA_DENIAL),
                solid = true, explodesOnDeath = true, explosionDamage = 128, explosionRadius = 128,
            )
        )
        fun pickup(
            id: Int, name: String, kind: PickupKind, amount: Int = 0,
            ammo: AmmoType = AmmoType.NONE, weapon: String? = null,
            key: KeyColor? = null, powerup: String? = null,
        ) = r.things.register(
            ThingDefinition(
                ThingId(id), name, 1, 0, 20, emptySet(), pickupKind = kind,
                pickupAmount = amount, pickupAmmo = ammo, pickupWeapon = weapon,
                pickupKey = key, pickupPowerup = powerup,
            )
        )
        pickup(2001, "Shotgun", PickupKind.WEAPON, 8, AmmoType.SHELLS, weapon = "shotgun")
        pickup(2006, "BFG9000", PickupKind.WEAPON, 40, AmmoType.CELLS, weapon = "bfg9000")
        pickup(2011, "Stimpack", PickupKind.HEALTH, 10)
        pickup(2018, "Green Armor", PickupKind.ARMOR, 100)
        pickup(5, "Blue Keycard", PickupKind.KEY, key = KeyColor.BLUE)
        pickup(2022, "Invulnerability", PickupKind.POWERUP, powerup = "invulnerability")
        pickup(2048, "Box of Bullets", PickupKind.AMMO, 50, AmmoType.BULLETS)
        // D5 round 28: shootable (G-trigger) special for aim tests.
        r.linedefSpecials.register(
            LinedefSpecial(46, "test46", false, SpecialTrigger.SHOOT,
                SpecialKind.DOOR, true, tagged = false)
        )
        r.weapons.register(WeaponDefinition(WeaponId("fist"), "Fist", 1, damageMax = 20, refireTics = 16, meleeRange = 64))
        r.weapons.register(WeaponDefinition(WeaponId("pistol"), "Pistol", 2, AmmoType.BULLETS, 1, 1, 15, 0, 14))
        r.weapons.register(WeaponDefinition(WeaponId("shotgun"), "Shotgun", 3, AmmoType.SHELLS, 1, 7, 15, 560, 32))
        r.weapons.register(
            WeaponDefinition(
                WeaponId("bfg9000"), "BFG9000", 7, AmmoType.CELLS, 40, 1, 800, 0, 50,
                projectileSpeed = 25, tracers = 40,
            )
        )
        return r
    }

    private fun sim(
        wadBytes: ByteArray, seed: Int = 42,
        profile: EngineProfile = EngineProfile.VANILLA_STRICT,
        settings: CampaignSettings = CampaignSettings(),
        chapter: Int = 0,
    ): Simulator {
        val wad = (WadParser.parse(wadBytes) as WadResult.Ok).wad
        val map = (MapLoader.load(wad, "E1M1") as MapResult.Ok).map
        return Simulator(map, registries(), seed, profile = profile, settings = settings, chapterIndex = chapter)
    }

    private fun roomWith(vararg things: IntArray): ByteArray =
        SyntheticMapWad.threeRoom(midCeil = 128, dividerSpecial = 0, extraThings = things.toList())

    @Test
    fun `M3-2 monster wakes on sight, chases, and pistol kills it`() {
        val s = sim(roomWith(intArrayOf(96, 0, 180, 3004, 7)))
        repeat(10) { s.tick(TicCmd.EMPTY) }
        val zombie = s.things.single { it.type == 3004 }
        assertEquals(Simulator.ThingPhase.CHASE, zombie.phase)
        assertTrue(s.events.any { it is Simulator.Event.MonsterWoke })
        // Fire east until dead (autoaim-free: zombie is dead ahead).
        var guard = 0
        while (zombie.alive && guard++ < 40) {
            s.tick(TicCmd(buttons = TicCmd.BUTTON_FIRE))
            repeat(14) { s.tick(TicCmd.EMPTY) }
        }
        assertFalse(zombie.alive, "zombie hp=${zombie.health}")
        assertEquals(1, s.killCount)
        assertTrue((s.ammo[AmmoType.BULLETS] ?: 0) < 50)
    }

    @Test
    fun `M3-2 gunshot wakes through doorway, ambush monster ignores sound`() {
        // Zombie in east room facing away (east), divider open (midCeil 128).
        val heard = sim(roomWith(intArrayOf(256, 0, 0, 3004, 7)))
        repeat(5) { heard.tick(TicCmd(turn = 1800)) } // face north, shot misses zombie
        heard.tick(TicCmd(buttons = TicCmd.BUTTON_FIRE))
        repeat(4) { heard.tick(TicCmd.EMPTY) }
        assertEquals(
            Simulator.ThingPhase.CHASE,
            heard.things.single { it.type == 3004 }.phase,
        )
        // Ambush flag 0x08: sound does not wake.
        val ambush = sim(roomWith(intArrayOf(256, 0, 0, 3004, 7 or 0x08)))
        repeat(5) { ambush.tick(TicCmd(turn = 1800)) }
        ambush.tick(TicCmd(buttons = TicCmd.BUTTON_FIRE))
        repeat(4) { ambush.tick(TicCmd.EMPTY) }
        assertEquals(
            Simulator.ThingPhase.IDLE,
            ambush.things.single { it.type == 3004 }.phase,
        )
    }

    @Test
    fun `M3-2 infighting retargets attacker`() {
        val s = sim(roomWith(intArrayOf(96, 32, 180, 3001, 7), intArrayOf(96, -32, 180, 3002, 7)))
        repeat(10) { s.tick(TicCmd.EMPTY) }
        val imp = s.things.single { it.type == 3001 }
        val demon = s.things.single { it.type == 3002 }
        s.damageThing(demon, 10, imp.id)
        assertEquals(imp.id, demon.targetId)
    }

    @Test
    fun `M3-3 imp projectile hits player, demon melee damages player`() {
        val s = sim(roomWith(intArrayOf(160, 0, 180, 3001, 7)))
        var guard = 0
        while (s.health == 100 && guard++ < 35 * 10) s.tick(TicCmd.EMPTY)
        assertTrue(s.health < 100, "imp never damaged player, hp=${s.health}")

        val melee = sim(roomWith(intArrayOf(64, 0, 180, 3002, 7)))
        guard = 0
        while (melee.health == 100 && guard++ < 35 * 10) melee.tick(TicCmd.EMPTY)
        assertTrue(melee.health < 100, "demon never bit player")
    }

    @Test
    fun `M3-3 arch-vile resurrects, pain elemental and icon spawn`() {
        val s = sim(
            roomWith(
                intArrayOf(160, 64, 180, 64, 7),
                intArrayOf(96, -64, 180, 3004, 7),
            )
        )
        val zombie = s.things.single { it.type == 3004 }
        s.damageThing(zombie, 999, -2)
        assertFalse(zombie.alive)
        var guard = 0
        while (!zombie.alive && guard++ < 35 * 5) s.tick(TicCmd.EMPTY)
        assertTrue(zombie.alive, "arch-vile did not resurrect zombie")

        val pain = sim(roomWith(intArrayOf(160, 0, 180, 71, 7)))
        guard = 0
        while (pain.things.none { it.type == 3006 } && guard++ < 35 * 10) pain.tick(TicCmd.EMPTY)
        assertTrue(pain.things.any { it.type == 3006 }, "pain elemental spawned no lost soul")

        val icon = sim(roomWith(intArrayOf(256, 0, 180, 88, 7)))
        val before = icon.things.size
        repeat(80) { icon.tick(TicCmd.EMPTY) }
        assertTrue(icon.things.size > before, "icon spawned nothing")
    }

    @Test
    fun `M3-4 shotgun pickup switch blast and BFG tracers`() {
        val s = sim(
            roomWith(
                intArrayOf(0, 0, 0, 2001, 7),
                intArrayOf(96, 0, 180, 3002, 7),
            )
        )
        repeat(3) { s.tick(TicCmd.EMPTY) }
        assertTrue("shotgun" in s.ownedWeapons)
        assertEquals("shotgun", s.currentWeapon)
        val demon = s.things.single { it.type == 3002 }
        val hpBefore = demon.health
        repeat(10) { s.tick(TicCmd.EMPTY) } // raise
        s.tick(TicCmd(buttons = TicCmd.BUTTON_FIRE))
        assertTrue(demon.health < hpBefore, "shotgun did no damage")
        assertEquals(7, s.ammo[AmmoType.SHELLS])

        val bfg = sim(
            roomWith(
                intArrayOf(0, 0, 0, 2006, 7),
                intArrayOf(160, 32, 180, 3002, 7),
                intArrayOf(160, -32, 180, 3002, 7),
            )
        )
        repeat(12) { bfg.tick(TicCmd.EMPTY) }
        assertEquals("bfg9000", bfg.currentWeapon)
        bfg.tick(TicCmd(buttons = TicCmd.BUTTON_FIRE))
        repeat(70) { bfg.tick(TicCmd.EMPTY) }
        assertTrue(bfg.killCount >= 1, "BFG killed nothing, kills=${bfg.killCount}")
    }

    @Test
    fun `M3-5 pickups, armor absorption, invulnerability, barrel chain`() {
        val s = sim(
            roomWith(
                intArrayOf(0, 0, 0, 2018, 7), // green armor at feet
                intArrayOf(96, 0, 0, 2035, 7),
                intArrayOf(128, 0, 0, 2035, 7),
            )
        )
        repeat(3) { s.tick(TicCmd.EMPTY) }
        assertEquals(100, s.armor)
        s.damagePlayer(30, -1)
        assertEquals(80, s.health) // 1/3 absorbed
        assertEquals(90, s.armor)
        // Shoot barrels: chain explosion kills both.
        var guard = 0
        while (s.things.any { it.type == 2035 && it.alive } && guard++ < 30) {
            s.tick(TicCmd(buttons = TicCmd.BUTTON_FIRE))
            repeat(14) { s.tick(TicCmd.EMPTY) }
        }
        assertTrue(s.things.none { it.type == 2035 && it.alive }, "barrels survived")

        val invuln = sim(roomWith(intArrayOf(0, 0, 0, 2022, 7)))
        repeat(3) { invuln.tick(TicCmd.EMPTY) }
        invuln.damagePlayer(90, -1)
        assertEquals(100, invuln.health)
    }

    @Test
    fun `M3-5 player death and respawn replay-exact`() {
        fun runOnce(): Simulator {
            val s = sim(roomWith(intArrayOf(256, 0, 180, 3002, 7)))
            s.damagePlayer(200, -1)
            assertTrue(s.playerDead)
            repeat(80) { s.tick(TicCmd.EMPTY) }
            return s
        }
        val a = runOnce(); val b = runOnce()
        assertFalse(a.playerDead)
        assertEquals(100, a.health)
        assertEquals(a.stateHash(), b.stateHash())
    }

    @Test
    fun `M3-6 projectile does not tunnel at max speed`() {
        // Rocket-speed projectile vs zombie: spawn via imp-speed x2.5
        // through repeated trials with different seeds/distances.
        for (seed in 1..8) {
            val s = sim(roomWith(intArrayOf(200, 0, 180, 3001, 7)), seed = seed)
            var guard = 0
            while (s.health == 100 && guard++ < 35 * 8) s.tick(TicCmd.EMPTY)
            assertTrue(s.health < 100, "seed $seed: fireball never hit")
        }
    }

    @Test
    fun `M3-7 director inert in VANILLA_STRICT, spawns wave in Continuous on key`() {
        val wad = roomWith(
            intArrayOf(0, 0, 0, 5, 7), // blue key at feet
            intArrayOf(0, 0, 0, 2001, 7), // shotgun (power)
            intArrayOf(0, 0, 0, 2048, 7), // bullets
            intArrayOf(256, 0, 180, 3004, 7), // placed zombie = anchor
            // Lane B6 budget cap (placed*2/3) makes a 1-zombie map's
            // budget 6 < cheapest monster: director dust by design.
            // Ambush imps give the fixture real-map placed scale
            // (310) without waking; budget then fields a key wave.
            *Array(12) { i -> intArrayOf(320, -110 + i * 20, 180, 3001, 7 or 0x08) },
        )
        val strict = sim(wad, profile = EngineProfile.VANILLA_STRICT)
        repeat(10) { strict.tick(TicCmd.EMPTY) }
        assertTrue(KeyColor.BLUE in strict.keysHeld)
        assertTrue(strict.directorDecisions.isEmpty(), "strict director spawned!")
        assertFalse(strict.directorActive)

        val continuous = sim(
            wad,
            profile = EngineProfile.SOVEREIGN_EXTENDED,
            settings = CampaignSettings(mode = CampaignMode.CONTINUOUS),
        )
        repeat(10) { continuous.tick(TicCmd.EMPTY) }
        assertTrue(continuous.directorActive)
        assertTrue(
            continuous.directorDecisions.isNotEmpty(),
            "continuous director spawned nothing (power/budget?)",
        )
        assertTrue(continuous.events.any { it is Simulator.Event.DirectorWave })
        // Replay exactness with director decisions.
        val again = sim(
            wad,
            profile = EngineProfile.SOVEREIGN_EXTENDED,
            settings = CampaignSettings(mode = CampaignMode.CONTINUOUS),
        )
        repeat(10) { again.tick(TicCmd.EMPTY) }
        assertEquals(continuous.stateHash(), again.stateHash())
        assertEquals(continuous.directorDecisions, again.directorDecisions)
    }

    @Test
    fun `M3 Warden is non-hostile and non-killable`() {
        val s = sim(roomWith(intArrayOf(64, 0, 180, 3107, 7)))
        val warden = s.things.single { it.type == 3107 }
        s.damageThing(warden, 9999, -2)
        assertEquals(10_000, warden.health)
        repeat(70) { s.tick(TicCmd.EMPTY) }
        assertEquals(Simulator.ThingPhase.IDLE, warden.phase)
        assertEquals(100, s.health)
    }

    @Test
    fun `M3-1 replay bit-exact with 100+ active things`() {
        val things = mutableListOf<IntArray>()
        for (i in 0 until 120) {
            val x = -96 + (i % 12) * 32
            val y = -96 + (i / 12) * 20
            things += intArrayOf(x + 160, y, 180, if (i % 3 == 0) 3001 else 3004, 7)
        }
        val wad = SyntheticMapWad.threeRoom(
            midCeil = 128, dividerSpecial = 0, extraThings = things,
        )
        val rng = DeterministicRng(7)
        val cmds = List(10_000) {
            TicCmd(
                forward = rng.nextInt(101) - 50,
                side = rng.nextInt(81) - 40,
                turn = rng.nextInt(601) - 300,
                buttons = if (rng.nextInt(20) == 0) TicCmd.BUTTON_FIRE else 0,
            )
        }
        val a = sim(wad); val b = sim(wad)
        val start = System.nanoTime()
        cmds.forEach { a.tick(it); b.tick(it) }
        val elapsedMs = (System.nanoTime() - start) / 1_000_000
        assertEquals(a.stateHash(), b.stateHash())
        assertTrue(a.things.size >= 120)
        println("M3 tic-cost: 10000 tics x2 sims, 120 things: ${elapsedMs}ms")
    }

    @Test
    fun `D5r3 damage wake zeroes reaction, pain sets justHit and pain time`() {
        // Imp facing away (east) so sight does not wake it first.
        val s = sim(roomWith(intArrayOf(160, 0, 0, 3001, 7)))
        val imp = s.things.single { it.type == 3001 }
        s.damageThing(imp, 1, -2)
        assertEquals(0, imp.reactionTics, "damage wake must zero reaction")
        var guard = 0
        while (imp.phase != Simulator.ThingPhase.PAIN && guard++ < 40) {
            s.damageThing(imp, 1, -2)
        }
        assertEquals(Simulator.ThingPhase.PAIN, imp.phase)
        assertTrue(imp.justHit, "pain must set justHit retaliation")
        assertEquals(4, imp.painTics, "imp documented pain time is 4 tics")
    }

    @Test
    fun `D5r3 targeting threshold blocks monster retarget`() {
        val s = sim(
            roomWith(
                intArrayOf(96, 32, 180, 3001, 7),
                intArrayOf(96, -32, 180, 3002, 7),
                intArrayOf(160, 0, 180, 3004, 7),
            )
        )
        repeat(10) { s.tick(TicCmd.EMPTY) }
        val imp = s.things.single { it.type == 3001 }
        val demon = s.things.single { it.type == 3002 }
        val zombie = s.things.single { it.type == 3004 }
        s.damageThing(demon, 5, imp.id)
        assertEquals(imp.id, demon.targetId)
        assertEquals(100, demon.thresholdTics)
        // Threshold active: a second monster attacker does not steal.
        s.damageThing(demon, 5, zombie.id)
        assertEquals(imp.id, demon.targetId, "threshold must block retarget")
        // Player always retargets.
        s.damageThing(demon, 5, -2)
        assertEquals(-2, demon.targetId)
    }

    @Test
    fun `D5r4 ambush hearing alerts, LOS wakes regardless of facing`() {
        // Zombie east facing away (east); gunshot alerts but does
        // not wake; alerted sight check ignores facing (documented).
        val s = sim(roomWith(intArrayOf(256, 0, 0, 3004, 7 or 0x08)))
        repeat(5) { s.tick(TicCmd(turn = 1800)) }
        s.tick(TicCmd(buttons = TicCmd.BUTTON_FIRE))
        val zombie = s.things.single { it.type == 3004 }
        assertTrue(zombie.alerted, "ambush monster must enter full alertness")
        var guard = 0
        while (zombie.phase == Simulator.ThingPhase.IDLE && guard++ < 35) {
            s.tick(TicCmd.EMPTY)
        }
        assertEquals(Simulator.ThingPhase.CHASE, zombie.phase,
            "alerted monster must wake on LOS despite facing away")
    }

    @Test
    fun `D5r4 arch-vile and pain elemental never monster targets, vile retargets`() {
        val s = sim(
            roomWith(
                intArrayOf(96, 32, 180, 3001, 7),
                intArrayOf(160, 0, 180, 64, 7),
                intArrayOf(160, -64, 180, 71, 7),
            )
        )
        repeat(10) { s.tick(TicCmd.EMPTY) }
        val imp = s.things.single { it.type == 3001 }
        val vile = s.things.single { it.type == 64 }
        val pain = s.things.single { it.type == 71 }
        // Pain elemental damaged by imp: never retargets to monster.
        val painTarget = pain.targetId
        s.damageThing(pain, 5, imp.id)
        assertEquals(painTarget, pain.targetId)
        // Arch-vile retargets immediately to its attacker.
        s.damageThing(vile, 5, imp.id)
        assertEquals(imp.id, vile.targetId)
    }

    @Test
    fun `D5r4 mancubus fires three staggered bursts of two`() {
        val s = sim(roomWith(intArrayOf(256, 0, 180, 67, 7)))
        val projectileIds = mutableSetOf<Int>()
        var guard = 0
        while (projectileIds.size < 6 && guard++ < 35 * 10) {
            s.tick(TicCmd.EMPTY)
            s.things.filter { it.phase == Simulator.ThingPhase.PROJECTILE }
                .forEach { projectileIds += it.id }
        }
        assertTrue(projectileIds.size >= 6,
            "mancubus spawned ${projectileIds.size} fireballs, want 6 (3x2)")
    }

    @Test
    fun `D5r3 chase uses persistent 8-way direction`() {
        val s = sim(roomWith(intArrayOf(256, 64, 180, 3002, 7)))
        val demon = s.things.single { it.type == 3002 }
        repeat(35) { s.tick(TicCmd.EMPTY) }
        assertTrue(demon.moveDir in 0..7, "moveDir=${demon.moveDir}")
        assertEquals(demon.moveDir * 45, demon.angleDegrees)
    }

    @Test
    fun `D5r8 move count holds detour direction away from target`() {
        val s = sim(roomWith(intArrayOf(96, 0, 180, 3002, 7)))
        val demon = s.things.single { it.type == 3002 }
        repeat(5) { s.tick(TicCmd.EMPTY) }
        assertEquals(Simulator.ThingPhase.CHASE, demon.phase)
        // Force a detour east (away from the player at origin) with
        // hold remaining: the next chase step must keep heading
        // east instead of reverting straight toward the target.
        demon.moveDir = 0 // east
        demon.moveCount = 5
        demon.stepTics = 0
        val xBefore = demon.xRaw
        repeat(3) { s.tick(TicCmd.EMPTY) }
        assertTrue(demon.xRaw > xBefore,
            "detour not held: x ${xBefore shr 16} -> ${demon.xRaw shr 16}")
        assertTrue(demon.moveCount < 5, "moveCount=${demon.moveCount}")
    }

    @Test
    fun `D5r9 flying elevation change capped at base speed`() {
        val s = sim(roomWith(intArrayOf(256, 0, 180, 3006, 7)))
        val soul = s.things.single { it.type == 3006 }
        repeat(10) { s.tick(TicCmd.EMPTY) }
        assertEquals(Simulator.ThingPhase.CHASE, soul.phase)
        // Park it far above the target height: one chase step may
        // change elevation by at most its base speed (8 units,
        // documented flying restriction), and must actually use
        // more than the old invented 4-unit cap.
        soul.zRaw = 100 shl 16
        soul.stepTics = 0
        val zBefore = soul.zRaw
        s.tick(TicCmd.EMPTY)
        val drop = (zBefore - soul.zRaw) shr 16
        assertTrue(drop in 5..8, "elevation drop=$drop, want 5..8")
    }

    @Test
    fun `D5r8 move count survives snapshot restore`() {
        val s = sim(roomWith(intArrayOf(96, 0, 180, 3002, 7)))
        val demon = s.things.single { it.type == 3002 }
        demon.moveDir = 3
        demon.moveCount = 7
        val snap = s.snapshot()
        val restored = sim(roomWith(intArrayOf(96, 0, 180, 3002, 7)))
        assertTrue(restored.restore(snap))
        val restoredDemon = restored.things.single { it.type == 3002 }
        assertEquals(3, restoredDemon.moveDir)
        assertEquals(7, restoredDemon.moveCount)
    }

    @Test
    fun `D5r10 lost soul amnesia and flying ceiling snapshot`() {
        val s = sim(roomWith(
            intArrayOf(96, 0, 180, 3006, 7),
            intArrayOf(144, 0, 180, 3002, 7),
        ))
        val soul = s.things.single { it.type == 3006 }
        val demon = s.things.single { it.type == 3002 }
        repeat(10) { s.tick(TicCmd.EMPTY) }
        // Infighting: soul counterattacks the demon once, then
        // forgets it and pursues the player (documented amnesia).
        soul.phase = Simulator.ThingPhase.CHASE
        soul.targetId = demon.id
        soul.reactionTics = 0
        soul.attackCooldown = 0
        soul.justAttacked = false
        soul.stepCounter = 0
        var guard = 0
        while (soul.targetId != -2 && guard++ < 40) s.tick(TicCmd.EMPTY)
        assertEquals(-2, soul.targetId, "lost soul kept monster target")
        // Flying ceiling survives snapshot/restore (SNSV v10 field).
        soul.maxAltitudeRaw = 77 shl 16
        val snap = s.snapshot()
        val restored = sim(roomWith(
            intArrayOf(96, 0, 180, 3006, 7),
            intArrayOf(144, 0, 180, 3002, 7),
        ))
        assertTrue(restored.restore(snap))
        assertEquals(77 shl 16,
            restored.things.single { it.type == 3006 }.maxAltitudeRaw)
    }

    @Test
    fun `D5r11 lost soul skull fly charge ends on collision`() {
        val s = sim(roomWith(intArrayOf(256, 0, 180, 3006, 7)))
        val soul = s.things.single { it.type == 3006 }
        repeat(10) { s.tick(TicCmd.EMPTY) }
        // Launch a charge east, away from the player: it must
        // careen without friction or decisions until the wall,
        // then return to spawn (idle) with zero momentum.
        soul.phase = Simulator.ThingPhase.CHASE
        soul.targetId = -2
        soul.charging = true
        soul.momXRaw = 20 shl 16; soul.momYRaw = 0; soul.momZRaw = 0
        // Charging flag survives snapshot/restore (SNSV v11 field).
        val snap = s.snapshot()
        val restored = sim(roomWith(intArrayOf(256, 0, 180, 3006, 7)))
        assertTrue(restored.restore(snap))
        assertTrue(restored.things.single { it.type == 3006 }.charging)
        // Pain immunity while charging (documented).
        s.damageThing(soul, 10, -2)
        assertTrue(soul.phase != Simulator.ThingPhase.PAIN,
            "charging soul entered pain state")
        var guard = 0
        while (soul.charging && guard++ < 200) s.tick(TicCmd.EMPTY)
        assertTrue(!soul.charging, "charge never ended")
        assertEquals(0, soul.momXRaw)
        assertEquals(Simulator.ThingPhase.IDLE, soul.phase)
    }

    @Test
    fun `D5r12 pain elemental souls charge on spawn and three on death`() {
        // Documented: spawned lost souls begin with a charge at
        // the elemental's target; death spawns three souls.
        val s = sim(roomWith(intArrayOf(160, 0, 180, 71, 7)))
        var guard = 0
        while (s.things.none { it.type == 3006 } && guard++ < 35 * 10) {
            s.tick(TicCmd.EMPTY)
        }
        val soul = s.things.first { it.type == 3006 }
        assertTrue(soul.charging, "pain-spawned soul not charging")
        assertEquals(-2, soul.targetId)
        val pain = s.things.single { it.type == 71 }
        val before = s.things.count { it.type == 3006 && it.alive }
        s.damageThing(pain, 9999, -2)
        assertFalse(pain.alive)
        assertEquals(before + 3,
            s.things.count { it.type == 3006 && it.alive },
            "pain death did not spawn three souls")
    }

    @Test
    fun `D5r13 persistent sound target wakes later idle monster`() {
        // Documented: a sector sound target is not unset; a
        // monster idle in that sector later wakes in its look
        // action as if the sound happened while it was there.
        val s = sim(roomWith(intArrayOf(256, 0, 0, 3004, 7)))
        repeat(5) { s.tick(TicCmd(turn = 1800)) }
        s.tick(TicCmd(buttons = TicCmd.BUTTON_FIRE))
        repeat(2) { s.tick(TicCmd.EMPTY) }
        val zombie = s.things.single { it.type == 3004 }
        assertEquals(Simulator.ThingPhase.CHASE, zombie.phase)
        // Simulate a later arrival / return to idle in the same
        // sector, facing away so sight cannot wake it.
        zombie.phase = Simulator.ThingPhase.IDLE
        zombie.targetId = -1
        zombie.lookTics = 0
        val snap = s.snapshot()
        assertTrue(snap.d5r13SoundSectors.isNotEmpty(),
            "sound-target sectors missing from snapshot (SNSV v12)")
        val restored = sim(roomWith(intArrayOf(256, 0, 0, 3004, 7)))
        assertTrue(restored.restore(snap))
        repeat(15) { restored.tick(TicCmd.EMPTY) }
        assertEquals(Simulator.ThingPhase.CHASE,
            restored.things.single { it.type == 3004 }.phase,
            "persistent sound target did not wake idle monster")
    }

    @Test
    fun `D5r14 per-monster idle frame duration drives look cadence`() {
        // Documented idle loop on walking frames; cacodemon
        // idles on a single slower frame (15 tics, labeled
        // approximation) vs the common 10. Look expiry resets
        // the countdown to duration-1.
        val s = sim(roomWith(
            intArrayOf(256, 64, 0, 3005, 7),
            intArrayOf(256, -64, 0, 3004, 7),
        ))
        val caco = s.things.single { it.type == 3005 }
        val zombie = s.things.single { it.type == 3004 }
        assertEquals(15, caco.definition!!.idleFrameTics)
        assertEquals(10, zombie.definition!!.idleFrameTics)
        // Facing away (+x, player behind): sight cannot wake.
        caco.lookTics = 0; zombie.lookTics = 0
        s.tick(TicCmd.EMPTY)
        assertEquals(14, caco.lookTics, "caco look cadence not 15")
        assertEquals(9, zombie.lookTics, "zombie look cadence not 10")
        assertEquals(Simulator.ThingPhase.IDLE, caco.phase)
    }

    @Test
    fun `D5r16 entity momentum support uses footprint floor`() {
        // Step map: west floor 0, east floor 32, divider x=128.
        // Imp center west of the divider but radius-20 bbox
        // overlaps the east ledge: momentum support is the
        // footprint floor 32, not the center-sector floor 0.
        val s = sim(SyntheticMapWad.step())
        val imp = s.things.single { it.type == 3001 }
        imp.xRaw = 120 shl 16; imp.yRaw = 0; imp.zRaw = 40 shl 16
        imp.momXRaw = 0; imp.momYRaw = 0; imp.momZRaw = -(16 shl 16)
        imp.phase = Simulator.ThingPhase.PAIN
        imp.painTics = 10
        s.tick(TicCmd.EMPTY)
        assertEquals(32 shl 16, imp.zRaw,
            "momentum support fell to center floor: z=${imp.zRaw shr 16}")
    }

    @Test
    fun `corpse falls to floor instead of floating`() {
        // Glenn 29 Dec 2026: dead enemies floated mid-air. A
        // flying monster spawns at floor+24; killed there, its
        // corpse must fall to the floor under gravity.
        val s = sim(roomWith(intArrayOf(256, 64, 0, 3005, 7)))
        val caco = s.things.single { it.type == 3005 }
        val floorRaw = caco.zRaw - (24 shl 16)
        assertTrue(caco.zRaw > floorRaw, "caco did not spawn elevated")
        s.damageThing(caco, 10_000, -2)
        assertEquals(Simulator.ThingPhase.DEAD, caco.phase)
        repeat(35) { s.tick(TicCmd.EMPTY) }
        assertEquals(floorRaw, caco.zRaw,
            "corpse floated: z=${caco.zRaw shr 16} floor=${floorRaw shr 16}")
        assertEquals(0, caco.momZRaw)
        // Glenn 29 Dec 2026: corpse still looked floating because
        // the render copy drew mid-death frame K (66u tall); the
        // final corpse frame is L, the squashed heap on the floor.
        assertEquals('L',
            s.toMapData().things.single { it.type == 3005 }.spriteFrame,
            "cacodemon corpse frame")
        // Non-flying corpse knocked upward also settles.
        val s2 = sim(roomWith(intArrayOf(256, 64, 0, 3001, 7)))
        val imp = s2.things.single { it.type == 3001 }
        val impFloor = imp.zRaw
        imp.zRaw += 40 shl 16
        s2.damageThing(imp, 10_000, -2)
        repeat(35) { s2.tick(TicCmd.EMPTY) }
        assertEquals(impFloor, imp.zRaw,
            "imp corpse floated: z=${imp.zRaw shr 16} floor=${impFloor shr 16}")
    }

    @Test
    fun `corpse beside a step does not pop up onto it`() {
        // Reviewer r80: footprint-floor carry snapped a grounded
        // corpse within radius of a higher sector up onto the step.
        val s = sim(SyntheticMapWad.step())
        val imp = s.things.single { it.type == 3001 }
        imp.xRaw = 120 shl 16; imp.yRaw = 0; imp.zRaw = 0
        s.damageThing(imp, 10_000, -2)
        repeat(10) { s.tick(TicCmd.EMPTY) }
        assertEquals(0, imp.zRaw,
            "corpse popped onto step: z=${imp.zRaw shr 16}")
    }

    @Test
    fun `D5r17 chase settle only on displacement`() {
        // Step map: imp east on floor 32. Placed below that
        // floor, its chase destination step check fails, so it
        // does not displace and must not snap up to the center
        // floor (round 17 moved-only settle, ladder identical).
        val s = sim(SyntheticMapWad.step())
        val imp = s.things.single { it.type == 3001 }
        imp.zRaw = 0
        imp.phase = Simulator.ThingPhase.CHASE
        imp.targetId = -2
        imp.reactionTics = 0
        imp.attackCooldown = 100
        repeat(10) { s.tick(TicCmd.EMPTY) }
        assertEquals(0, imp.zRaw,
            "blocked chase step snapped z to floor: z=${imp.zRaw shr 16}")
    }

    @Test
    fun `D5r18 elevated-z shadow counts footprint delta without altering z`() {
        // Step map: west floor 0, east floor 32. Imp center west
        // of the divider, bbox overlapping the east ledge, chasing:
        // shadow instrumentation must register footprint-delta
        // chase checks while playsim z stays center-settled.
        val s = sim(SyntheticMapWad.step())
        val imp = s.things.single { it.type == 3001 }
        imp.xRaw = 120 shl 16; imp.yRaw = 0; imp.zRaw = 0
        imp.phase = Simulator.ThingPhase.CHASE
        imp.targetId = -2
        imp.reactionTics = 0
        imp.attackCooldown = 100
        s.tick(TicCmd.EMPTY)
        assertTrue(s.zShadow.chaseChecks > 0,
            "no shadow chase checks: ${s.zShadow}")
        assertTrue(s.zShadow.chaseDelta > 0,
            "footprint delta not registered: ${s.zShadow}")
        assertEquals(32, s.zShadow.maxDeltaUnits,
            "shadow delta not the 32-unit ledge: ${s.zShadow}")
    }

    @Test
    fun `D5r28 shootable special activates on clean miss, shot stats count`() {
        // Divider line x=128 carries SHOOT special 46; no thing in
        // the line of fire. Previously unreachable on a miss.
        val s = sim(SyntheticMapWad.threeRoom(
            midCeil = 128, dividerSpecial = 46))
        s.tick(TicCmd(buttons = TicCmd.BUTTON_FIRE))
        assertTrue(s.events.any {
            it is Simulator.Event.SpecialActivated && it.special == 46
        }, "G-trigger did not activate on clean miss: ${s.events}")
        assertEquals(1, s.shotStats.pellets)
        assertEquals(1, s.shotStats.gCrossed)
        assertEquals(1, s.shotStats.gActivated)
        assertEquals(0, s.shotStats.hit)
    }

    @Test
    fun `D5r30 chase stats diagnostic counts outcomes, hash unchanged`() {
        // Diagnostic counters must not alter playsim: identical
        // sims give identical state hash, and chase outcome
        // counts sum to the chase-step total.
        fun run(): Simulator {
            val s = sim(roomWith(intArrayOf(256, 64, 180, 3002, 7)))
            repeat(105) { s.tick(TicCmd.EMPTY) }
            return s
        }
        val a = run(); val b = run()
        assertEquals(a.stateHash(), b.stateHash())
        val c = a.chaseStats
        assertTrue(c.steps > 0, "no chase steps: $c")
        assertEquals(c.steps, c.persist + c.desired + c.detour + c.noMove, "$c")
        assertEquals(c.sweep, c.pickHit + c.pickMissSaved + c.pickMissNoMove, "$c")
    }
}
