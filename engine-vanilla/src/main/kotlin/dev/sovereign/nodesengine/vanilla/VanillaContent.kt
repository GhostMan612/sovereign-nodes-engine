package dev.sovereign.nodesengine.vanilla

import dev.sovereign.nodesengine.core.*

/**
 * Vanilla + ID24 thing/weapon definitions as data, registered through the
 * same API Sovereign content uses. Stats are documented gameplay values
 * (DoomWiki monster/weapon tables: editor numbers, hit points, speed,
 * radius, pain chance, damage bands); see docs/clean-room/SOURCE-LOG.md.
 * M3 completes the Doom I+II roster, pickups, and weapons. Damage is
 * stored as a documented maximum and rolled in dice bands by the sim;
 * reaction/attack cadence values are labeled approximations.
 */
object VanillaContent {
    fun registerInto(r: EngineRegistries) {
        fun monster(
            id: Int, name: String, hp: Int, speed: Int, radius: Int,
            roles: Set<CombatRole>, cost: Int, chapter: Int = 0,
            height: Int = 56, pain: Int = 128, attack: AttackKind = AttackKind.MELEE,
            melee: Int = 0, missile: Int = 0, missileSpeed: Int = 0,
            flying: Boolean = false, reaction: Int = 8,
            // M8: documented MBF21 bits + DeHackEd number (data only;
            // behavior gated on MBF21 compat in the simulator).
            bits: Int = 0, deh: Int = -1,
            // M9: volley/pellets/splash/homing/burn/sprite as data.
            burst: Int = 1, pellets: Int = 1,
            splashR: Int = 0, splashD: Int = 0,
            homing: Boolean = false, burn: Int = 0, sprite: String = "",
            explodes: Boolean = false, explosionD: Int = 0, explosionR: Int = 0,
            chase: Int = 4,
            // D5 round 3: documented pain time + attack-state timing
            // (frame counts documented; per-frame tics labeled approx).
            painTime: Int = 6, mWind: Int = 6, mTotal: Int = 16, idle: Int = 10,
            rWind: Int = 10, rTotal: Int = 24, cont: Boolean = false,
            // D5 round 19: every vanilla chasing monster documents
            // an active sound (DoomWiki data tables); Keen/Boss
            // Brain do not chase and define none. ID24 roster
            // assumed to define one (labeled).
            active: Boolean = true,
        ) = r.things.register(
            ThingDefinition(
                ThingId(id), name, hp, speed, radius, roles,
                directorCost = cost, directorFromChapter = chapter,
                height = height, monster = true, flying = flying,
                painChance = pain, attackKind = attack, meleeDamage = melee,
                missileDamage = missile, missileSpeed = missileSpeed,
                reactionTics = reaction, solid = true, chaseFrameTics = chase,
                painTimeTics = painTime, idleFrameTics = idle, meleeWindupTics = mWind,
                meleeTotalTics = mTotal, missileWindupTics = rWind,
                missileTotalTics = rTotal, continuousFire = cont,
                activeSound = active,
                mbf21Bits = bits, dehNumber = deh,
                spritePrefix = sprite, burstCount = burst,
                hitscanPellets = pellets,
                projectileSplashRadius = splashR,
                projectileSplashDamage = splashD,
                homingProjectile = homing, projectileBurnTics = burn,
                explodesOnDeath = explodes,
                explosionDamage = explosionD, explosionRadius = explosionR,
            )
        )
        val fodder = setOf(CombatRole.FODDER, CombatRole.GUNNER)
        // Doom I roster (documented editor numbers / hit points / pain)
        monster(3004, "Zombieman", 20, 8, 20, fodder, 10, pain = 200, attack = AttackKind.HITSCAN, missile = 15, deh = 2, rWind = 10, rTotal = 18)
        monster(9, "Shotgun Guy", 30, 8, 20, fodder, 15, pain = 170, attack = AttackKind.HITSCAN, missile = 15, chase = 3, deh = 3, pellets = 3, rWind = 10, rTotal = 20)
        monster(3001, "Imp", 60, 8, 20, setOf(CombatRole.SKIRMISHER), 25, pain = 200,
            attack = AttackKind.PROJECTILE, melee = 24, missile = 24, missileSpeed = 10, chase = 3, deh = 12, painTime = 4, rTotal = 22)
        monster(3002, "Demon", 150, 10, 30, setOf(CombatRole.RUSHER), 40, pain = 180, melee = 40, chase = 2, deh = 13, painTime = 4)
        monster(58, "Spectre", 150, 10, 30, setOf(CombatRole.RUSHER), 45, pain = 180, melee = 40, chase = 2, deh = 14, painTime = 4)
        monster(3006, "Lost Soul", 100, 8, 16, setOf(CombatRole.RUSHER), 30, pain = 256,
            attack = AttackKind.CHARGE, melee = 24, flying = true, chase = 2, deh = 19)
        monster(3005, "Cacodemon", 400, 8, 31, setOf(CombatRole.SKIRMISHER, CombatRole.TANK), 90,
            pain = 128, attack = AttackKind.PROJECTILE, melee = 40, missile = 40, missileSpeed = 10, flying = true, chase = 3, deh = 15, rWind = 8, rTotal = 18, idle = 15)
        monster(69, "Hell Knight", 500, 8, 24, setOf(CombatRole.TANK), 130, pain = 50,
            attack = AttackKind.PROJECTILE, melee = 64, missile = 64, missileSpeed = 15, deh = 18, painTime = 4, mTotal = 18)
        monster(3003, "Baron of Hell", 1000, 8, 24, setOf(CombatRole.TANK, CombatRole.BOSS), 200,
            pain = 50, attack = AttackKind.PROJECTILE, melee = 64, missile = 64, missileSpeed = 15,
            bits = Mbf21ThingBits.E1M8BOSS, deh = 16, painTime = 4, mTotal = 18)
        monster(16, "Cyberdemon", 4000, 16, 40, setOf(CombatRole.BOSS, CombatRole.ARTILLERY), 600,
            height = 110, pain = 20, attack = AttackKind.PROJECTILE, missile = 160, missileSpeed = 20,
            bits = Mbf21ThingBits.NORADIUSDMG or Mbf21ThingBits.HIGHERMPROB or
                Mbf21ThingBits.RANGEHALF or Mbf21ThingBits.BOSS or
                Mbf21ThingBits.E2M8BOSS or Mbf21ThingBits.E4M6BOSS, chase = 3, deh = 22,
            burst = 3, splashR = 128, splashD = 128, painTime = 10, rTotal = 30)
        monster(7, "Spider Mastermind", 3000, 12, 128, setOf(CombatRole.BOSS, CombatRole.GUNNER), 550,
            height = 100, pain = 40, attack = AttackKind.HITSCAN, missile = 15,
            bits = Mbf21ThingBits.NORADIUSDMG or Mbf21ThingBits.HIGHERMPROB or
                Mbf21ThingBits.RANGEHALF or Mbf21ThingBits.BOSS or
                Mbf21ThingBits.E3M8BOSS or Mbf21ThingBits.E4M8BOSS, chase = 3, deh = 20,
            pellets = 3, rWind = 4, rTotal = 8, cont = true)
        // Doom II additions (director from Doom II chapter, index 6)
        monster(65, "Chaingunner", 70, 8, 20, setOf(CombatRole.GUNNER), 45, chapter = 6,
            pain = 170, attack = AttackKind.HITSCAN, missile = 15, deh = 11, pellets = 3, cont = true) // documented continuous fire (D5r4)
        monster(64, "Arch-vile", 700, 15, 20, setOf(CombatRole.SUMMONER, CombatRole.TANK), 220, chapter = 6,
            pain = 10, attack = AttackKind.ARCHVILE, missile = 90, painTime = 10, rWind = 30, rTotal = 40,
            bits = Mbf21ThingBits.SHORTMRANGE or Mbf21ThingBits.DMGIGNORED or
                Mbf21ThingBits.NOTHRESHOLD, chase = 2, deh = 4)
        monster(66, "Revenant", 300, 10, 20, setOf(CombatRole.SKIRMISHER), 80, chapter = 6,
            pain = 100, attack = AttackKind.PROJECTILE, melee = 60, missile = 80, missileSpeed = 10,
            bits = Mbf21ThingBits.LONGMELEE or Mbf21ThingBits.RANGEHALF, chase = 2, deh = 6,
            homing = true, painTime = 10, mWind = 8, mTotal = 18, rTotal = 20)
        monster(67, "Mancubus", 600, 8, 48, setOf(CombatRole.ARTILLERY, CombatRole.TANK), 160, chapter = 6,
            pain = 80, attack = AttackKind.PROJECTILE, missile = 64, missileSpeed = 20, rWind = 14, rTotal = 44,
            bits = Mbf21ThingBits.MAP07BOSS1, deh = 9, burst = 3)
        monster(68, "Arachnotron", 500, 12, 64, setOf(CombatRole.ARTILLERY), 140, chapter = 6,
            height = 64, pain = 128, attack = AttackKind.PROJECTILE, missile = 40, missileSpeed = 25,
            bits = Mbf21ThingBits.MAP07BOSS2, chase = 3, deh = 21, rWind = 4, rTotal = 9, cont = true)
        monster(71, "Pain Elemental", 400, 8, 31, setOf(CombatRole.SUMMONER), 120, chapter = 6,
            pain = 128, attack = AttackKind.PAIN_SPAWN, flying = true, chase = 3, deh = 23, painTime = 12, rTotal = 20)
        monster(84, "Wolfenstein SS", 50, 8, 20, fodder, 25, chapter = 6,
            pain = 170, attack = AttackKind.HITSCAN, missile = 15, deh = 24, rWind = 6, rTotal = 18)
        monster(72, "Commander Keen", 100, 0, 16, setOf(CombatRole.FODDER), 0, chapter = 6,
            pain = 256, attack = AttackKind.NONE, deh = 25, active = false)
        monster(88, "Boss Brain", 250, 0, 16, setOf(CombatRole.BOSS, CombatRole.SUMMONER), 0, chapter = 6,
            pain = 0, attack = AttackKind.ICON_SPAWN, reaction = 35, deh = 26, active = false)
        // ID24 / Legacy of Rust roster. Editor numbers verified M9
        // against the CC0 ID24 spec table: 36864-36871 (an earlier
        // draft used 3007-3012; corrected). Canonical in Rust chapter
        // index 10, Hell Escalates pools earlier (Glenn, 14 Dec).
        // Stats documented (DoomWiki Legacy monster tables); cadence
        // values labeled approximations in the source log.
        monster(36864, "Ghoul", 50, 10, 16, setOf(CombatRole.SKIRMISHER), 35, chapter = 10,
            pain = 160, attack = AttackKind.PROJECTILE, missile = 24, missileSpeed = 20,
            flying = true, sprite = "GHUL")
        monster(36865, "Banshee", 100, 10, 20, setOf(CombatRole.AREA_DENIAL, CombatRole.RUSHER), 40,
            chapter = 10, pain = 160, attack = AttackKind.EXPLODE, melee = 64,
            sprite = "BSHE", explodes = true, explosionD = 64, explosionR = 96)
        monster(36866, "Mindweaver", 500, 8, 40, setOf(CombatRole.ARTILLERY, CombatRole.TANK), 150,
            chapter = 10, pain = 100, attack = AttackKind.HITSCAN, missile = 15,
            sprite = "CSPI", pellets = 4)
        monster(36867, "Shocktrooper", 100, 8, 20, setOf(CombatRole.GUNNER), 55, chapter = 10,
            pain = 170, attack = AttackKind.PROJECTILE, missile = 40, missileSpeed = 25,
            sprite = "PPOS", burst = 3)
        monster(36868, "Vassago", 1000, 8, 32, setOf(CombatRole.AREA_DENIAL, CombatRole.BOSS), 240,
            chapter = 10, pain = 50, attack = AttackKind.PROJECTILE, melee = 64, missile = 64,
            missileSpeed = 15, flying = true, sprite = "VASS",
            splashR = 64, splashD = 48, burn = 70)
        monster(36869, "Tyrant", 1000, 8, 32, setOf(CombatRole.TANK, CombatRole.BOSS), 240,
            chapter = 10, pain = 40, attack = AttackKind.PROJECTILE, missile = 160, missileSpeed = 20,
            sprite = "CYB2", burst = 3, splashR = 128, splashD = 128,
            bits = Mbf21ThingBits.NORADIUSDMG or Mbf21ThingBits.BOSS)
        monster(36870, "Tyrant Boss1", 1000, 8, 32, setOf(CombatRole.TANK, CombatRole.BOSS), 0,
            chapter = 10, pain = 40, attack = AttackKind.PROJECTILE, missile = 160, missileSpeed = 20,
            sprite = "CYB2", burst = 3, splashR = 128, splashD = 128,
            bits = Mbf21ThingBits.NORADIUSDMG or Mbf21ThingBits.BOSS)
        monster(36871, "Tyrant Boss2", 1000, 8, 32, setOf(CombatRole.TANK, CombatRole.BOSS), 0,
            chapter = 10, pain = 40, attack = AttackKind.PROJECTILE, missile = 160, missileSpeed = 20,
            sprite = "CYB2", burst = 3, splashR = 128, splashD = 128,
            bits = Mbf21ThingBits.NORADIUSDMG or Mbf21ThingBits.BOSS)

        registerId24Things(r)
        registerPickups(r)
        registerWeapons(r)
        registerLineSpecials(r)
        Id24Specials.registerInto(r)
    }

    /**
     * ID24 non-monster things as data (M9): obstacles 36872 +
     * 36896-36906 (solid), decorations 36873-36895 (non-solid),
     * light sources 36907-36909, ambient sounds 36910-36913,
     * fuel 36914/36915, weapon pickups 36916/36917. Sprite prefixes
     * for these are not in the verified table extract; renderer
     * draws nothing for unknown prefixes (labeled).
     */
    private fun registerId24Things(r: EngineRegistries) {
        fun thing(
            id: Int, name: String, solid: Boolean = false,
            pickup: PickupKind = PickupKind.NONE, amount: Int = 0,
            ammo: AmmoType = AmmoType.NONE, weapon: String? = null,
            ambient: String = "",
        ) = r.things.register(
            ThingDefinition(
                ThingId(id), name, 1, 0, 16, emptySet(),
                pickupKind = pickup, pickupAmount = amount,
                pickupAmmo = ammo, pickupWeapon = weapon,
                solid = solid, ambientSound = ambient,
            )
        )
        thing(36872, "ID24 Obstacle", solid = true)
        for (id in 36873..36895) thing(id, "ID24 Decoration $id")
        for (id in 36896..36906) thing(id, "ID24 Obstacle $id", solid = true)
        for (id in 36907..36909) thing(id, "ID24 Light Source $id")
        // Ambient lump names are our convention (labeled): hosts map
        // them to WAD sound lumps when present.
        thing(36910, "Ambient Sound", ambient = "DSAMBIENT1")
        thing(36911, "Ambient Sound 2", ambient = "DSAMBIENT2")
        thing(36912, "Ambient Sound 3", ambient = "DSAMBIENT3")
        thing(36913, "Ambient Portal Close", ambient = "DSPRTCLS")
        thing(36914, "Fuel Can", pickup = PickupKind.AMMO, amount = 25,
            ammo = AmmoType.FUEL)
        thing(36915, "Fuel Tank", pickup = PickupKind.AMMO, amount = 100,
            ammo = AmmoType.FUEL)
        thing(36916, "Heatwave Generator", pickup = PickupKind.WEAPON,
            weapon = "calamity-blade")
        thing(36917, "Incinerator", pickup = PickupKind.WEAPON,
            amount = 50, ammo = AmmoType.FUEL, weapon = "flamethrower")
    }

    /** Pickups/barrel as definitions (documented editor numbers/amounts). */
    private fun registerPickups(r: EngineRegistries) {
        fun pickup(
            id: Int, name: String, kind: PickupKind, amount: Int = 0,
            ammo: AmmoType = AmmoType.NONE, weapon: String? = null,
            key: KeyColor? = null, powerup: String? = null,
            keyKind: KeyKind = KeyKind.CARD,
        ) = r.things.register(
            ThingDefinition(
                ThingId(id), name, 1, 0, 20, emptySet(),
                pickupKind = kind, pickupAmount = amount, pickupAmmo = ammo,
                pickupWeapon = weapon, pickupKey = key, pickupPowerup = powerup,
                pickupKeyKind = keyKind,
            )
        )
        // Weapons on the floor (documented ammo grants approximated).
        pickup(2001, "Shotgun", PickupKind.WEAPON, 8, AmmoType.SHELLS, weapon = "shotgun")
        pickup(2002, "Chaingun", PickupKind.WEAPON, 20, AmmoType.BULLETS, weapon = "chaingun")
        pickup(2003, "Rocket Launcher", PickupKind.WEAPON, 2, AmmoType.ROCKETS, weapon = "rocket-launcher")
        pickup(2004, "Plasma Gun", PickupKind.WEAPON, 40, AmmoType.CELLS, weapon = "plasma-gun")
        pickup(2005, "Chainsaw", PickupKind.WEAPON, weapon = "chainsaw")
        pickup(82, "Super Shotgun", PickupKind.WEAPON, 8, AmmoType.SHELLS, weapon = "super-shotgun")
        pickup(2006, "BFG9000", PickupKind.WEAPON, 40, AmmoType.CELLS, weapon = "bfg9000")
        // Ammo.
        pickup(2007, "Clip", PickupKind.AMMO, 10, AmmoType.BULLETS)
        pickup(2048, "Box of Bullets", PickupKind.AMMO, 50, AmmoType.BULLETS)
        pickup(2008, "Shotgun Shells", PickupKind.AMMO, 4, AmmoType.SHELLS)
        pickup(2049, "Box of Shells", PickupKind.AMMO, 20, AmmoType.SHELLS)
        pickup(2010, "Rocket", PickupKind.AMMO, 1, AmmoType.ROCKETS)
        pickup(2046, "Box of Rockets", PickupKind.AMMO, 5, AmmoType.ROCKETS)
        pickup(2047, "Cell", PickupKind.AMMO, 20, AmmoType.CELLS)
        pickup(17, "Cell Pack", PickupKind.AMMO, 100, AmmoType.CELLS)
        pickup(8, "Backpack", PickupKind.BACKPACK)
        // Health / armor.
        pickup(2011, "Stimpack", PickupKind.HEALTH, 10)
        pickup(2012, "Medikit", PickupKind.HEALTH, 25)
        pickup(2014, "Health Bonus", PickupKind.HEALTH, 1)
        pickup(2013, "Soulsphere", PickupKind.HEALTH, 100)
        pickup(83, "Megasphere", PickupKind.POWERUP, powerup = "megasphere")
        pickup(2015, "Armor Bonus", PickupKind.ARMOR, 1)
        pickup(2018, "Green Armor", PickupKind.ARMOR, 100)
        pickup(2019, "Blue Armor", PickupKind.ARMOR, 200)
        // Keys.
        pickup(5, "Blue Keycard", PickupKind.KEY, key = KeyColor.BLUE)
        pickup(6, "Yellow Keycard", PickupKind.KEY, key = KeyColor.YELLOW)
        pickup(13, "Red Keycard", PickupKind.KEY, key = KeyColor.RED)
        pickup(40, "Blue Skull Key", PickupKind.KEY, key = KeyColor.BLUE, keyKind = KeyKind.SKULL)
        pickup(39, "Yellow Skull Key", PickupKind.KEY, key = KeyColor.YELLOW, keyKind = KeyKind.SKULL)
        pickup(38, "Red Skull Key", PickupKind.KEY, key = KeyColor.RED, keyKind = KeyKind.SKULL)
        // Powerups (durations documented; sim applies timers).
        pickup(2022, "Invulnerability", PickupKind.POWERUP, powerup = "invulnerability")
        pickup(2023, "Berserk", PickupKind.POWERUP, powerup = "berserk")
        pickup(2024, "Partial Invisibility", PickupKind.POWERUP, powerup = "invisibility")
        pickup(2025, "Radiation Suit", PickupKind.POWERUP, powerup = "radsuit")
        pickup(2026, "Computer Map", PickupKind.POWERUP, powerup = "automap")
        pickup(2045, "Light Amplification Visor", PickupKind.POWERUP, powerup = "lightamp")
        // Explosive barrel: documented 20 hp, explosion up to 128.
        r.things.register(
            ThingDefinition(
                ThingId(2035), "Explosive Barrel", 20, 0, 10, setOf(CombatRole.AREA_DENIAL),
                painChance = 256, solid = true, explodesOnDeath = true,
                explosionDamage = 128, explosionRadius = 128,
            )
        )
    }

    /** Weapons as data (documented damage bands / ammo use, approximated
     *  refire cadence; ID24 weapons basic in M3). */
    private fun registerWeapons(r: EngineRegistries) {
        fun weapon(def: WeaponDefinition) = r.weapons.register(def)
        weapon(WeaponDefinition(WeaponId("fist"), "Fist", 1, damageMax = 20, refireTics = 16, meleeRange = 64,
            mbf21Bits = Mbf21WeaponBits.AUTOSWITCHFROM, dehIndex = 0))
        weapon(WeaponDefinition(WeaponId("chainsaw"), "Chainsaw", 1, damageMax = 20, refireTics = 4, meleeRange = 64, dehIndex = 7))
        weapon(WeaponDefinition(WeaponId("pistol"), "Pistol", 2, AmmoType.BULLETS, 1, 1, 15, 0, 14, dehIndex = 1))
        weapon(WeaponDefinition(WeaponId("shotgun"), "Shotgun", 3, AmmoType.SHELLS, 1, 7, 15, 2048, 37, dehIndex = 2))
        weapon(WeaponDefinition(WeaponId("super-shotgun"), "Super Shotgun", 3, AmmoType.SHELLS, 2, 20, 15, 2048, 52, dehIndex = 8))
        weapon(WeaponDefinition(WeaponId("chaingun"), "Chaingun", 4, AmmoType.BULLETS, 2, 2, 15, 2048, 4, dehIndex = 3))
        weapon(WeaponDefinition(WeaponId("rocket-launcher"), "Rocket Launcher", 5, AmmoType.ROCKETS, 1, 1, 160, 0, 20,
            projectileSpeed = 20, splashRadius = 128, splashDamage = 128, dehIndex = 4))
        weapon(WeaponDefinition(WeaponId("plasma-gun"), "Plasma Gun", 6, AmmoType.CELLS, 1, 1, 40, 0, 3,
            projectileSpeed = 25, dehIndex = 5))
        weapon(WeaponDefinition(WeaponId("bfg9000"), "BFG9000", 7, AmmoType.CELLS, 40, 1, 800, 0, 50,
            projectileSpeed = 25, splashRadius = 0, splashDamage = 0, tracers = 40, dehIndex = 6))
        // Legacy of Rust weapons; NG+ carry-back decided 14 Dec 2026.
        // ID24 slots 8/9 (Incinerator 8, Heatwave/Calamity 9; order
        // labeled assumed). Flamethrower: short-life burn stream.
        // Calamity Blade: front-arc sweep + energy wave (M9 shapes,
        // damage bands labeled approximations).
        weapon(WeaponDefinition(WeaponId("flamethrower"), "Flamethrower", 8, AmmoType.FUEL, 1, 1, 24, 300, 2,
            projectileSpeed = 12, splashRadius = 48, splashDamage = 24,
            burnTics = 70, projectileLifeTics = 18))
        weapon(WeaponDefinition(WeaponId("calamity-blade"), "Calamity Blade", 9,
            damageMax = 80, refireTics = 12, meleeRange = 96,
            meleeArc = true, waveProjectileSpeed = 20, waveDamageMax = 60))
    }

    /**
     * Vanilla linedef specials 1-137 as registry data (M2-4). Numbers,
     * triggers (W/S/D/G + once/repeatable), and described effects follow
     * the documented linedef-type tables (DoomWiki / Unofficial Doom
     * Specs). Speeds: door 2 u/tic, blaze door 4, lift 4, floor 1
     * (fast 4) — documented approximations, see source log. Reserved
     * Sovereign/ID24 ranges are untouched.
     */
    private fun registerLineSpecials(r: EngineRegistries) {
        val door = 2 shl 16; val blaze = 4 shl 16
        val lift = 4 shl 16; val floor = 1 shl 16; val fastFloor = 4 shl 16
        fun reg(
            number: Int, name: String, trigger: SpecialTrigger, kind: SpecialKind,
            repeatable: Boolean, speedRaw: Int = door, waitTics: Int = -1,
            target: MoveTarget = MoveTarget.LOWEST_NEIGHBOR_FLOOR,
            amount: Int = 0, tagged: Boolean = true,
            key: KeyColor? = null, monstersOnly: Boolean = false,
            boom: BoomParams? = null,
        ) = r.linedefSpecials.register(
            LinedefSpecial(number, name, false, trigger, kind, repeatable, key,
                speedRaw, waitTics, target, amount, tagged, monstersOnly, boom)
        )
        val use = SpecialTrigger.USE; val walk = SpecialTrigger.WALK; val shoot = SpecialTrigger.SHOOT
        // Manual doors (sector behind the line).
        reg(1, "DR door open wait close", use, SpecialKind.DOOR, true, door, 150, tagged = false)
        reg(26, "DR blue door", use, SpecialKind.DOOR, true, door, 150, tagged = false, key = KeyColor.BLUE)
        reg(27, "DR yellow door", use, SpecialKind.DOOR, true, door, 150, tagged = false, key = KeyColor.YELLOW)
        reg(28, "DR red door", use, SpecialKind.DOOR, true, door, 150, tagged = false, key = KeyColor.RED)
        reg(31, "D1 door open stay", use, SpecialKind.DOOR, false, door, -1, tagged = false)
        reg(32, "D1 blue door open stay", use, SpecialKind.DOOR, false, door, -1, tagged = false, key = KeyColor.BLUE)
        reg(33, "D1 red door open stay", use, SpecialKind.DOOR, false, door, -1, tagged = false, key = KeyColor.RED)
        reg(34, "D1 yellow door open stay", use, SpecialKind.DOOR, false, door, -1, tagged = false, key = KeyColor.YELLOW)
        reg(46, "GR door open stay", shoot, SpecialKind.DOOR, true, door, -1)
        reg(117, "DR blaze door open wait close", use, SpecialKind.DOOR, true, blaze, 150, tagged = false)
        reg(118, "D1 blaze door open stay", use, SpecialKind.DOOR, false, blaze, -1, tagged = false)
        // Tagged doors.
        for ((n, trig, rep, wait) in listOf(
            DoorSpec(2, walk, false, -1), DoorSpec(3, walk, false, -2),
            DoorSpec(4, walk, false, 150), DoorSpec(16, walk, false, -3),
            DoorSpec(29, use, false, 150), DoorSpec(42, use, true, -2),
            DoorSpec(50, use, false, -2), DoorSpec(61, use, true, -1),
            DoorSpec(63, use, true, 150), DoorSpec(75, walk, true, -2),
            DoorSpec(76, walk, true, -3), DoorSpec(86, walk, true, -1),
            DoorSpec(90, walk, true, 150), DoorSpec(103, use, false, -1),
        )) {
            // wait -2 encodes close-stay: ceiling to floor, no return.
            // wait -3 encodes close, 30 s shut, open again (documented
            // for 16 and 76): a door mover that starts downward.
            if (wait == -3) reg(n, "door close wait open", trig, SpecialKind.DOOR, rep, door, 30 * 35,
                amount = LinedefSpecial.CLOSE_WAIT_OPEN)
            else if (wait == -2) reg(n, "door close stay", trig, SpecialKind.CEILING_MOVE, rep, door, -1,
                MoveTarget.LOWEST_NEIGHBOR_FLOOR)
            else reg(n, "door", trig, SpecialKind.DOOR, rep, door, wait)
        }
        for ((n, trig, rep, wait) in listOf(
            DoorSpec(105, walk, true, 150), DoorSpec(106, walk, true, -1),
            DoorSpec(108, walk, false, 150), DoorSpec(109, walk, false, -1),
            DoorSpec(111, use, false, 150), DoorSpec(112, use, false, -1),
            DoorSpec(114, use, true, 150), DoorSpec(115, use, true, -1),
        )) reg(n, "blaze door", trig, SpecialKind.DOOR, rep, blaze, wait)
        for ((n, trig, rep) in listOf(
            DoorSpec(107, walk, true, -2), DoorSpec(110, walk, false, -2),
            DoorSpec(113, use, false, -2), DoorSpec(116, use, true, -2),
        )) reg(n, "blaze door close stay", trig, SpecialKind.CEILING_MOVE, rep, blaze, -1,
            MoveTarget.LOWEST_NEIGHBOR_FLOOR)
        // Key doors, tagged, blaze variants.
        reg(99, "SR blue blaze door open stay", use, SpecialKind.DOOR, true, blaze, -1, key = KeyColor.BLUE)
        reg(133, "S1 blue blaze door open stay", use, SpecialKind.DOOR, false, blaze, -1, key = KeyColor.BLUE)
        reg(134, "SR red blaze door open stay", use, SpecialKind.DOOR, true, blaze, -1, key = KeyColor.RED)
        reg(135, "S1 red blaze door open stay", use, SpecialKind.DOOR, false, blaze, -1, key = KeyColor.RED)
        reg(136, "SR yellow blaze door open stay", use, SpecialKind.DOOR, true, blaze, -1, key = KeyColor.YELLOW)
        reg(137, "S1 yellow blaze door open stay", use, SpecialKind.DOOR, false, blaze, -1, key = KeyColor.YELLOW)
        // Lifts.
        reg(10, "W1 lift", walk, SpecialKind.LIFT, false, lift, 105)
        reg(21, "S1 lift", use, SpecialKind.LIFT, false, lift, 105)
        reg(62, "SR lift", use, SpecialKind.LIFT, true, lift, 105)
        reg(88, "WR lift", walk, SpecialKind.LIFT, true, lift, 105)
        reg(120, "WR fast lift", walk, SpecialKind.LIFT, true, lift, 105)
        reg(121, "W1 fast lift", walk, SpecialKind.LIFT, false, lift, 105)
        reg(122, "S1 fast lift", use, SpecialKind.LIFT, false, lift, 105)
        reg(123, "SR fast lift", use, SpecialKind.LIFT, true, lift, 105)
        // Exits / teleports / scroll.
        reg(11, "S exit", use, SpecialKind.EXIT_NORMAL, false)
        reg(51, "S secret exit", use, SpecialKind.EXIT_SECRET, false)
        reg(52, "W exit", walk, SpecialKind.EXIT_NORMAL, false)
        // 102 is S1 floor lower to highest neighbor floor in the
        // documented table (SR twin 45 below), NOT an exit: it
        // was misregistered EXIT_NORMAL, so using a 102 switch
        // (e.g. Freedoom E1M2) exited the level (R27 lane B).
        reg(124, "W1 secret exit", walk, SpecialKind.EXIT_SECRET, false)
        reg(39, "W1 teleport", walk, SpecialKind.TELEPORT, false)
        reg(97, "WR teleport", walk, SpecialKind.TELEPORT, true)
        reg(125, "W1 teleport monsters only", walk, SpecialKind.TELEPORT, false, monstersOnly = true)
        reg(126, "WR teleport monsters only", walk, SpecialKind.TELEPORT, true, monstersOnly = true)
        reg(48, "scroll wall left", walk, SpecialKind.SCROLL, true)
        // Lights.
        reg(12, "W1 light max neighbor", walk, SpecialKind.LIGHT_SET, false, amount = -1)
        reg(13, "W1 light 255", walk, SpecialKind.LIGHT_SET, false, amount = 255)
        reg(17, "W1 light blink start", walk, SpecialKind.LIGHT_SET, false, amount = 128)
        reg(35, "W1 light 35", walk, SpecialKind.LIGHT_SET, false, amount = 35)
        reg(78, "SR light 35", use, SpecialKind.LIGHT_SET, true, amount = 35)
        reg(79, "WR light 35", walk, SpecialKind.LIGHT_SET, true, amount = 35)
        reg(80, "WR light max neighbor", walk, SpecialKind.LIGHT_SET, true, amount = -1)
        reg(81, "WR light 255", walk, SpecialKind.LIGHT_SET, true, amount = 255)
        reg(104, "W1 light min neighbor", walk, SpecialKind.LIGHT_SET, false, amount = -2)
        // Stairs.
        reg(7, "S1 stairs raise 8", use, SpecialKind.STAIRS, false, floor, amount = 8)
        reg(8, "W1 stairs raise 8", walk, SpecialKind.STAIRS, false, floor, amount = 8)
        reg(100, "W1 stairs raise 16 fast", walk, SpecialKind.STAIRS, false, fastFloor, amount = 16)
        reg(127, "S1 stairs raise 16 fast", use, SpecialKind.STAIRS, false, fastFloor, amount = 16)
        // Crushers.
        reg(6, "W1 crusher start fast", walk, SpecialKind.CRUSHER, false, blaze)
        reg(25, "W1 crusher start slow", walk, SpecialKind.CRUSHER, false, floor)
        reg(57, "W1 crusher stop", walk, SpecialKind.CRUSHER, false, floor, amount = -9998)
        reg(73, "WR crusher start slow", walk, SpecialKind.CRUSHER, true, floor)
        reg(74, "WR crusher stop", walk, SpecialKind.CRUSHER, true, floor, amount = -9998)
        reg(77, "WR crusher start fast", walk, SpecialKind.CRUSHER, true, blaze)
        // Floor movers: (number, trigger, repeatable, target, amount, speed)
        // and what the floor takes from the room on the switch's front side
        // as it rises (documented): 1 its picture, and no type any more,
        // 2 its picture alone, 3 its picture and its type. With
        // fromNeighbor it takes them from the neighbour that lies at
        // the height it goes to instead.
        val floorMoves = listOf(
            FloorSpec(5, walk, false, MoveTarget.LOWEST_NEIGHBOR_CEILING, 0, floor),
            FloorSpec(14, use, false, MoveTarget.FLOOR_PLUS, 32, floor, change = 1),
            FloorSpec(15, use, false, MoveTarget.FLOOR_PLUS, 24, floor, change = 2),
            FloorSpec(18, use, false, MoveTarget.NEXT_HIGHER_FLOOR, 0, floor),
            FloorSpec(19, walk, false, MoveTarget.HIGHEST_NEIGHBOR_FLOOR, 0, floor),
            FloorSpec(20, use, false, MoveTarget.NEXT_HIGHER_FLOOR, 0, floor, change = 1),
            FloorSpec(22, walk, false, MoveTarget.NEXT_HIGHER_FLOOR, 0, floor, change = 1),
            FloorSpec(23, use, false, MoveTarget.LOWEST_NEIGHBOR_FLOOR, 0, floor),
            FloorSpec(24, shoot, false, MoveTarget.LOWEST_NEIGHBOR_CEILING, 0, floor),
            FloorSpec(30, walk, false, MoveTarget.SHORTEST_LOWER_TEXTURE, 0, floor),
            FloorSpec(36, walk, false, MoveTarget.ABOVE_HIGHEST_FLOOR, 8, fastFloor),
            FloorSpec(37, walk, false, MoveTarget.LOWEST_NEIGHBOR_FLOOR, 0, floor, change = 3, fromNeighbor = true),
            FloorSpec(38, walk, false, MoveTarget.LOWEST_NEIGHBOR_FLOOR, 0, floor),
            FloorSpec(45, use, true, MoveTarget.HIGHEST_NEIGHBOR_FLOOR, 0, floor),
            FloorSpec(47, shoot, false, MoveTarget.NEXT_HIGHER_FLOOR, 0, floor, change = 1),
            FloorSpec(53, walk, false, MoveTarget.HIGHEST_NEIGHBOR_FLOOR, 0, floor),
            FloorSpec(55, use, false, MoveTarget.BELOW_LOWEST_CEILING, 8, floor),
            FloorSpec(56, walk, false, MoveTarget.BELOW_LOWEST_CEILING, 8, floor),
            FloorSpec(58, walk, false, MoveTarget.FLOOR_PLUS, 24, floor),
            FloorSpec(59, walk, false, MoveTarget.FLOOR_PLUS, 24, floor, change = 3),
            FloorSpec(60, use, true, MoveTarget.LOWEST_NEIGHBOR_FLOOR, 0, floor),
            FloorSpec(64, use, true, MoveTarget.LOWEST_NEIGHBOR_CEILING, 0, floor),
            FloorSpec(65, use, true, MoveTarget.BELOW_LOWEST_CEILING, 8, floor),
            FloorSpec(66, use, true, MoveTarget.FLOOR_PLUS, 24, floor, change = 2),
            FloorSpec(67, use, true, MoveTarget.FLOOR_PLUS, 32, floor, change = 1),
            FloorSpec(68, use, true, MoveTarget.NEXT_HIGHER_FLOOR, 0, floor, change = 1),
            FloorSpec(69, use, true, MoveTarget.NEXT_HIGHER_FLOOR, 0, floor),
            FloorSpec(70, use, true, MoveTarget.ABOVE_HIGHEST_FLOOR, 8, fastFloor),
            FloorSpec(71, use, false, MoveTarget.ABOVE_HIGHEST_FLOOR, 8, fastFloor),
            FloorSpec(82, walk, true, MoveTarget.LOWEST_NEIGHBOR_FLOOR, 0, floor),
            FloorSpec(83, walk, true, MoveTarget.HIGHEST_NEIGHBOR_FLOOR, 0, floor),
            FloorSpec(84, walk, true, MoveTarget.LOWEST_NEIGHBOR_FLOOR, 0, floor, change = 3, fromNeighbor = true),
            FloorSpec(87, walk, true, MoveTarget.HIGHEST_NEIGHBOR_FLOOR, 0, floor),
            FloorSpec(91, walk, true, MoveTarget.LOWEST_NEIGHBOR_CEILING, 0, floor),
            FloorSpec(92, walk, true, MoveTarget.FLOOR_PLUS, 24, floor),
            FloorSpec(93, walk, true, MoveTarget.FLOOR_PLUS, 24, floor, change = 3),
            FloorSpec(94, walk, true, MoveTarget.BELOW_LOWEST_CEILING, 8, floor),
            FloorSpec(95, walk, true, MoveTarget.NEXT_HIGHER_FLOOR, 0, floor, change = 1),
            FloorSpec(96, walk, true, MoveTarget.SHORTEST_LOWER_TEXTURE, 0, floor),
            FloorSpec(98, walk, true, MoveTarget.ABOVE_HIGHEST_FLOOR, 8, fastFloor),
            FloorSpec(101, use, false, MoveTarget.LOWEST_NEIGHBOR_CEILING, 0, floor),
            FloorSpec(102, use, false, MoveTarget.HIGHEST_NEIGHBOR_FLOOR, 0, floor),
            FloorSpec(119, walk, false, MoveTarget.NEXT_HIGHER_FLOOR, 0, floor),
            FloorSpec(128, walk, true, MoveTarget.NEXT_HIGHER_FLOOR, 0, floor),
            FloorSpec(129, walk, true, MoveTarget.NEXT_HIGHER_FLOOR, 0, fastFloor),
            FloorSpec(130, walk, false, MoveTarget.NEXT_HIGHER_FLOOR, 0, fastFloor),
            FloorSpec(131, use, false, MoveTarget.NEXT_HIGHER_FLOOR, 0, fastFloor),
            FloorSpec(132, use, true, MoveTarget.NEXT_HIGHER_FLOOR, 0, fastFloor),
        )
        for (spec in floorMoves) {
            val perpetual = spec.number == 53 || spec.number == 87
            reg(spec.number, "floor move", spec.trigger, SpecialKind.FLOOR_MOVE,
                spec.repeatable, spec.speed, if (perpetual) 105 else -1, spec.target,
                if (perpetual) -9999 else spec.amount,
                boom = if (spec.change == 0) null
                    else BoomParams(boom = false, changeMode = spec.change,
                        numericModel = spec.fromNeighbor))
        }
        reg(54, "W1 floor stop", walk, SpecialKind.LIFT_STOP, false)
        reg(89, "WR floor stop", walk, SpecialKind.LIFT_STOP, true)
        reg(9, "S1 donut", use, SpecialKind.FLOOR_MOVE, false, floor, -1,
            MoveTarget.LOWEST_NEIGHBOR_FLOOR)
        // Ceiling movers.
        reg(40, "W1 ceiling raise to highest", walk, SpecialKind.CEILING_MOVE, false, floor, -1,
            MoveTarget.HIGHEST_NEIGHBOR_CEILING)
        reg(41, "S1 ceiling lower to floor", use, SpecialKind.CEILING_MOVE, false, floor, -1,
            MoveTarget.LOWEST_NEIGHBOR_FLOOR)
        reg(43, "SR ceiling lower to floor", use, SpecialKind.CEILING_MOVE, true, floor, -1,
            MoveTarget.LOWEST_NEIGHBOR_FLOOR)
        reg(44, "W1 ceiling lower to 8 above floor", walk, SpecialKind.CEILING_MOVE, false, floor, -1,
            MoveTarget.ABOVE_HIGHEST_FLOOR, 8)
        reg(49, "S1 ceiling lower to 8 above floor", use, SpecialKind.CEILING_MOVE, false, floor, -1,
            MoveTarget.ABOVE_HIGHEST_FLOOR, 8)
        reg(72, "WR ceiling lower to 8 above floor", walk, SpecialKind.CEILING_MOVE, true, floor, -1,
            MoveTarget.ABOVE_HIGHEST_FLOOR, 8)
    }

    private data class DoorSpec(
        val number: Int, val trigger: SpecialTrigger,
        val repeatable: Boolean, val wait: Int,
    )

    private data class FloorSpec(
        val number: Int, val trigger: SpecialTrigger, val repeatable: Boolean,
        val target: MoveTarget, val amount: Int, val speed: Int, val change: Int = 0,
        val fromNeighbor: Boolean = false,
    )
}
