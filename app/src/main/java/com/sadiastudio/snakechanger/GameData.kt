package com.sadiastudio.snakechanger

import android.util.Base64

data class LevelCfg(
    val name: String,
    val bgHex: String,
    val trailHex: String,
    val speedBonus: Int,
    val full: Int
)

data class FoodItem(
    val name: String,
    val shape: String,
    val colorHex: String,
    val price: Int
)

data class BodyItem(
    val name: String,
    val pattern: String,
    val colorHex: String,
    val price: Int
)

data class FullBodyItem(
    val name: String,
    val pattern: String,
    val dotHex: String,
    val centerHex: String,
    val size: Float,
    val price: Int
)

data class HeadItem(
    val name: String,
    val emoji: String,
    val colorHex: String,
    val price: Int
)

data class RealSnakeSpecies(
    val id: Int,
    val name: String,
    val desc: String,
    val unlockCost: Int,
    val goal: Int,
    val speed: Float,
    val thick: Float,
    val head: String,       // "oval", "viper", "cobra"
    val pattern: String,    // "blotch", "zigzag", "diamond", "band", "gradient", "coral", "stripe"
    val tail: String,       // "taper", "rattle"
    val c1: String,
    val c2: String,
    val spot: String,
    val eye: String,
    val bg1: String,
    val bg2: String,
    val controlBgHex: String,
    val controlBorderHex: String,
    val foodHex: String,
    val specialHex: String,
    val rattleSound: Boolean = false,
    val baseToneFreq: Int = 520,
    val specialToneFreq: Int = 1040
)

object GameData {
    const val GAME_NAME = "Snake Changer"
    const val BRAND = "SGS"
    const val STUDIO = "Sadia Studio"
    const val DEVELOPER = "HR"
    const val RATE_US_URL = "https://sadia-studio.itch.io/snake-changer/rate"
    const val START_IO_APP_ID = "209186654"

    const val START_COINS = 500
    const val FOOD_EARN = 50
    const val SPECIAL_COIN_EARN = 200
    const val RATE_BONUS_COINS = 300
    private const val COIN_SALT = "SGS_SECURE_SALT_2026_"

    val spinRewards = listOf(1500, 2000, 3000)

    val levelCosts = listOf(
        0, 1200, 1800, 2500, 3200,
        4000, 4800, 5600, 6500, 7500,
        8500, 9600, 10800, 12000, 13500
    )

    val levels = listOf(
        LevelCfg("Lv1: Neon Grid", "#000000", "#ff00ff", 0, 0),
        LevelCfg("Lv2: Cyber Alley", "#050a14", "#00ffff", 4, 1),
        LevelCfg("Lv3: Solar Arena", "#120703", "#ff9900", 8, 2),
        LevelCfg("Lv4: Toxic Lab", "#041208", "#00ff88", 12, 3),
        LevelCfg("Lv5: Crimson Core", "#160308", "#ff0066", 16, 4),
        LevelCfg("Lv6: Plasma Orbit", "#070518", "#7b2cbf", 20, 5),
        LevelCfg("Lv7: Glacial Drift", "#03121a", "#4cc9f0", 24, 6),
        LevelCfg("Lv8: Golden Vault", "#141002", "#ffd166", 28, 7),
        LevelCfg("Lv9: Emerald Nexus", "#03140e", "#06d6a0", 32, 8),
        LevelCfg("Lv10: Hyper Pulse", "#12041c", "#f72585", 36, 9),
        LevelCfg("Lv11: Volt Matrix", "#061114", "#00f5d4", 40, 10),
        LevelCfg("Lv12: Amber Blaze", "#170a02", "#fb5607", 44, 11),
        LevelCfg("Lv13: Cobalt Void", "#04091a", "#3a86ff", 48, 12),
        LevelCfg("Lv14: Lime Sector", "#0b1403", "#aacc00", 52, 13),
        LevelCfg("Lv15: SGS Omega", "#0a0414", "#ffbe0b", 56, 14)
    )

    val foodItems = listOf(
        FoodItem("Classic Apple", "apple", "#ff3b30", 0),
        FoodItem("Star Gem", "star", "#ffeb3b", 400),
        FoodItem("Cyan Diamond", "diamond", "#00ffff", 600),
        FoodItem("Ruby Heart", "heart", "#ff0066", 800),
        FoodItem("Neon Triangle", "triangle", "#00ff88", 1000),
        FoodItem("Cyber Square", "square", "#3a86ff", 1200),
        FoodItem("Hex Core", "hexagon", "#8338ec", 1400),
        FoodItem("Crescent Moon", "moon", "#ffd166", 1600),
        FoodItem("Aqua Drop", "drop", "#4cc9f0", 1800),
        FoodItem("Plus Cross", "cross", "#06d6a0", 2000),
        FoodItem("Royal Crown", "crown", "#ffbe0b", 2200),
        FoodItem("Spicy Chilli", "chilli", "#fb5607", 2400),
        FoodItem("Twin Berry", "berry", "#f72585", 2600),
        FoodItem("Solar Lemon", "lemon", "#aacc00", 2800),
        FoodItem("Prism Rainbow", "rainbow", "#ff00ff", 3200)
    )

    val bodyItems = listOf(
        BodyItem("Solid Coral", "solid", "#ff4d6d", 0),
        BodyItem("Shadow Stripe", "striped", "#00f5d4", 450),
        BodyItem("Pearl Dot", "dotted", "#ffbe0b", 650),
        BodyItem("Aura Gradient", "gradient", "#3a86ff", 850),
        BodyItem("Pulse Neon", "neon", "#00ff88", 1100),
        BodyItem("Grid Checker", "checker", "#fb5607", 1300),
        BodyItem("Orbit Ring", "ring", "#8338ec", 1500),
        BodyItem("Sine Wave", "wave", "#4cc9f0", 1700),
        BodyItem("Zigzag Spark", "zigzag", "#ff006e", 1900),
        BodyItem("Dragon Scale", "scales", "#06d6a0", 2100),
        BodyItem("Jungle Camo", "camo", "#aacc00", 2300),
        BodyItem("Magma Fire", "fire", "#ff3300", 2500),
        BodyItem("Frost Ice", "ice", "#00aaff", 2700),
        BodyItem("Starlight Galaxy", "galaxy", "#5500ff", 2900),
        BodyItem("Hyper Rainbow", "rainbow", "#f72585", 3400)
    )

    val fullBodies = listOf(
        FullBodyItem("Micro Dot 4", "dotMicro4", "#00f5d4", "#ffffff", 3.6f, 0),
        FullBodyItem("Cyber Ring", "dotRing", "#ffbe0b", "#00ffff", 4.0f, 500),
        FullBodyItem("Starlight", "smallStar", "#ff006e", "#ffffff", 4.2f, 750),
        FullBodyItem("Diamond Spark", "diamondStar", "#3a86ff", "#ffeb3b", 4.4f, 1000),
        FullBodyItem("Neon Glow", "finalGlow", "#00ff88", "#ffffff", 4.6f, 1250),
        FullBodyItem("Pulse Ring", "ring", "#8338ec", "#00f5d4", 4.1f, 1500),
        FullBodyItem("Pink Nova", "starPink", "#f72585", "#ffffff", 4.3f, 1750),
        FullBodyItem("Mega Halo", "ringBig", "#ffd166", "#ff006e", 4.8f, 2000),
        FullBodyItem("Core Beacon", "glowDot", "#06d6a0", "#ffffff", 4.2f, 2250),
        FullBodyItem("Titan Glow", "bigGlow", "#fb5607", "#ffeb3b", 4.9f, 2500),
        FullBodyItem("Aqua Quad", "dotMicro4", "#4cc9f0", "#ffffff", 4.0f, 2750),
        FullBodyItem("Prism Ring", "dotRing", "#aacc00", "#00ffff", 4.4f, 3000),
        FullBodyItem("Vortex Star", "smallStar", "#ffbe0b", "#ff006e", 4.5f, 3250),
        FullBodyItem("Crystal Shard", "diamondStar", "#00f5d4", "#ffffff", 4.6f, 3500),
        FullBodyItem("SGS Supreme", "finalGlow", "#ff006e", "#ffeb3b", 5.0f, 4000)
    )

    val heads = listOf(
        HeadItem("Classic Bot", "SGS", "#00f5d4", 0),
        HeadItem("Cool Shade", "😎", "#ffbe0b", 500),
        HeadItem("Fierce Viper", "🐍", "#00ff88", 750),
        HeadItem("Fire Blaze", "🔥", "#fb5607", 1000),
        HeadItem("Star King", "⭐", "#ffeb3b", 1250),
        HeadItem("Royal Crown", "👑", "#ffd166", 1500),
        HeadItem("Lightning", "⚡", "#3a86ff", 1750),
        HeadItem("Alien Core", "👾", "#8338ec", 2000),
        HeadItem("Dragon Eye", "🐲", "#06d6a0", 2250),
        HeadItem("Diamond Head", "💎", "#4cc9f0", 2500),
        HeadItem("Heart Pulse", "💖", "#ff006e", 2750),
        HeadItem("Rocket Dash", "🚀", "#f72585", 3000),
        HeadItem("Shadow Ninja", "🥷", "#aacc00", 3250),
        HeadItem("Cyber Skull", "🤖", "#00ffff", 3500),
        HeadItem("Omega Boss", "👑", "#ffbe0b", 4000)
    )

    val realSnakeLevels: List<RealSnakeSpecies> = listOf(
        RealSnakeSpecies(
            id = 1,
            name = "PYTHON",
            desc = "Heavy constrictor with smooth blotches",
            unlockCost = 0,
            goal = 10,
            speed = 2.6f,
            thick = 15f,
            head = "oval",
            pattern = "blotch",
            tail = "taper",
            c1 = "#6d592a",
            c2 = "#3b2f16",
            spot = "#a68a44",
            eye = "#ffd166",
            bg1 = "#141d11",
            bg2 = "#090f08",
            controlBgHex = "#243318",
            controlBorderHex = "#a68a44",
            foodHex = "#ffd166",
            specialHex = "#00ff88",
            baseToneFreq = 320,
            specialToneFreq = 680
        ),
        RealSnakeSpecies(
            id = 2,
            name = "VIPER",
            desc = "Triangular head with sharp zigzag markings",
            unlockCost = 1500,
            goal = 12,
            speed = 2.9f,
            thick = 13.5f,
            head = "viper",
            pattern = "zigzag",
            tail = "taper",
            c1 = "#7a6855",
            c2 = "#473b2f",
            spot = "#b89f82",
            eye = "#ff9e00",
            bg1 = "#1f1812",
            bg2 = "#100c09",
            controlBgHex = "#332518",
            controlBorderHex = "#ff9e00",
            foodHex = "#ff9e00",
            specialHex = "#ffeb3b",
            baseToneFreq = 390,
            specialToneFreq = 780
        ),
        RealSnakeSpecies(
            id = 3,
            name = "RATTLESNAKE",
            desc = "Vibrating rattle tail & desert diamonds",
            unlockCost = 2200,
            goal = 14,
            speed = 3.1f,
            thick = 14f,
            head = "viper",
            pattern = "diamond",
            tail = "rattle",
            c1 = "#a68a64",
            c2 = "#614e36",
            spot = "#d6bc92",
            eye = "#ffbe0b",
            bg1 = "#241b0e",
            bg2 = "#120d06",
            controlBgHex = "#382912",
            controlBorderHex = "#ffbe0b",
            foodHex = "#ffbe0b",
            specialHex = "#00ffff",
            rattleSound = true,
            baseToneFreq = 440,
            specialToneFreq = 880
        ),
        RealSnakeSpecies(
            id = 4,
            name = "KING COBRA",
            desc = "Flared hood & dark banded scales",
            unlockCost = 3000,
            goal = 16,
            speed = 3.3f,
            thick = 14.5f,
            head = "cobra",
            pattern = "band",
            tail = "taper",
            c1 = "#4a3b2c",
            c2 = "#211912",
            spot = "#c7a97b",
            eye = "#ff595e",
            bg1 = "#141914",
            bg2 = "#080b08",
            controlBgHex = "#291f16",
            controlBorderHex = "#c7a97b",
            foodHex = "#ff595e",
            specialHex = "#ffd166",
            baseToneFreq = 290,
            specialToneFreq = 620
        ),
        RealSnakeSpecies(
            id = 5,
            name = "GREEN MAMBA",
            desc = "Fast emerald forest predator",
            unlockCost = 3800,
            goal = 18,
            speed = 3.8f,
            thick = 12f,
            head = "oval",
            pattern = "gradient",
            tail = "taper",
            c1 = "#2b9348",
            c2 = "#14532d",
            spot = "#80ed99",
            eye = "#d9ed92",
            bg1 = "#0d2414",
            bg2 = "#051209",
            controlBgHex = "#144222",
            controlBorderHex = "#80ed99",
            foodHex = "#80ed99",
            specialHex = "#00f5d4",
            baseToneFreq = 580,
            specialToneFreq = 1120
        ),
        RealSnakeSpecies(
            id = 6,
            name = "CORAL SNAKE",
            desc = "Bright red, yellow & black rings",
            unlockCost = 4600,
            goal = 20,
            speed = 3.4f,
            thick = 12.5f,
            head = "oval",
            pattern = "coral",
            tail = "taper",
            c1 = "#d62828",
            c2 = "#111111",
            spot = "#fcbf49",
            eye = "#ffffff",
            bg1 = "#210c10",
            bg2 = "#100507",
            controlBgHex = "#3b1018",
            controlBorderHex = "#fcbf49",
            foodHex = "#fcbf49",
            specialHex = "#ff4d6d",
            baseToneFreq = 510,
            specialToneFreq = 990
        ),
        RealSnakeSpecies(
            id = 7,
            name = "BLUE RACER",
            desc = "Sleek slate-blue speedster",
            unlockCost = 5400,
            goal = 22,
            speed = 4.0f,
            thick = 12f,
            head = "oval",
            pattern = "stripe",
            tail = "taper",
            c1 = "#3a6ea5",
            c2 = "#1d3557",
            spot = "#90e0ef",
            eye = "#caf0f8",
            bg1 = "#0d1b2a",
            bg2 = "#060d14",
            controlBgHex = "#17324d",
            controlBorderHex = "#90e0ef",
            foodHex = "#90e0ef",
            specialHex = "#00b4d8",
            baseToneFreq = 620,
            specialToneFreq = 1240
        ),
        RealSnakeSpecies(
            id = 8,
            name = "ANACONDA",
            desc = "Massive swamp olive giant",
            unlockCost = 6200,
            goal = 24,
            speed = 2.8f,
            thick = 17f,
            head = "oval",
            pattern = "blotch",
            tail = "taper",
            c1 = "#386641",
            c2 = "#1b3620",
            spot = "#6a994e",
            eye = "#a7c957",
            bg1 = "#111f16",
            bg2 = "#070e0a",
            controlBgHex = "#1e3826",
            controlBorderHex = "#a7c957",
            foodHex = "#a7c957",
            specialHex = "#ffd166",
            baseToneFreq = 260,
            specialToneFreq = 560
        ),
        RealSnakeSpecies(
            id = 9,
            name = "SAND BOA",
            desc = "Stout dune burrower with blunt tail",
            unlockCost = 7000,
            goal = 26,
            speed = 3.0f,
            thick = 15.5f,
            head = "oval",
            pattern = "blotch",
            tail = "taper",
            c1 = "#c9975b",
            c2 = "#7d582d",
            spot = "#edd1a4",
            eye = "#ffe66d",
            bg1 = "#241a0d",
            bg2 = "#120d06",
            controlBgHex = "#3b2913",
            controlBorderHex = "#edd1a4",
            foodHex = "#edd1a4",
            specialHex = "#ffbe0b",
            baseToneFreq = 350,
            specialToneFreq = 720
        ),
        RealSnakeSpecies(
            id = 10,
            name = "GOLDEN DRAGON VIPER",
            desc = "Rare golden-scaled apex viper",
            unlockCost = 8000,
            goal = 30,
            speed = 3.7f,
            thick = 14.5f,
            head = "viper",
            pattern = "diamond",
            tail = "rattle",
            c1 = "#e09f3e",
            c2 = "#540b0e",
            spot = "#fff3b0",
            eye = "#ff2a55",
            bg1 = "#211505",
            bg2 = "#0e0902",
            controlBgHex = "#3b2407",
            controlBorderHex = "#fff3b0",
            foodHex = "#fff3b0",
            specialHex = "#ff2a55",
            rattleSound = true,
            baseToneFreq = 480,
            specialToneFreq = 1180
        )
    )

    fun safeLevel(lv: Int): LevelCfg = levels[(lv - 1).coerceIn(0, levels.lastIndex)]
    fun safeFood(idx: Int): FoodItem = foodItems[idx.coerceIn(0, foodItems.lastIndex)]
    fun safeBody(idx: Int): BodyItem = bodyItems[idx.coerceIn(0, bodyItems.lastIndex)]
    fun safeFull(idx: Int): FullBodyItem = fullBodies[idx.coerceIn(0, fullBodies.lastIndex)]
    fun safeHead(idx: Int): HeadItem = heads[idx.coerceIn(0, heads.lastIndex)]
    fun safeRealSnake(levelId: Int): RealSnakeSpecies =
        realSnakeLevels.find { it.id == levelId } ?: realSnakeLevels.first()

    fun encodeCoins(amount: Int): String {
        val safe = amount.coerceAtLeast(0)
        val raw = "${COIN_SALT}$safe"
        return Base64.encodeToString(raw.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    }

    fun decodeCoins(encoded: String?): Int {
        if (encoded.isNullOrBlank()) return START_COINS
        return try {
            val decoded = String(Base64.decode(encoded, Base64.DEFAULT), Charsets.UTF_8)
            if (!decoded.startsWith(COIN_SALT)) return START_COINS
            val numStr = decoded.removePrefix(COIN_SALT)
            numStr.toInt().coerceAtLeast(0)
        } catch (_: Exception) {
            START_COINS
        }
    }
}
