package com.sadiastudio.snakechanger

import android.util.Base64

data class LevelCfg(
    val name: String,
    val bgHex: String,
    val trailHex: String,
    val speedBonus: Int,
    val full: Int
)

data class RealSnakeSpeciesCfg(
    val levelNum: Int,
    val name: String,
    val desc: String,
    val speed: Int,
    val thickDp: Float,
    val headType: String,
    val pattern: String,
    val tailType: String,
    val themeHex: String,
    val snakeC1Hex: String,
    val snakeC2Hex: String,
    val spotHex: String,
    val eyeHex: String,
    val foodHex: String,
    val powerHex: String,
    val arenaBgHex: String,
    val arenaGridHex: String,
    val borderHex: String,
    val trailHex: String,
    val btnBgHex: String,
    val btnBorderHex: String,
    val btnTextHex: String,
    val soundFreq: Double,
    val soundWave: String,
    val hasRattle: Boolean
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

    val realWorldLevelCosts = listOf(
        0, 1500, 2200, 3000, 3800,
        4600, 5500, 6400, 7400, 8400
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

    val realWorldSpecies = listOf(
        RealSnakeSpeciesCfg(
            1, "PYTHON", "Thick body, brown-gold blotches",
            106, 13.5f, "oval", "blotch", "taper",
            "#eab308", "#b45309", "#fde047", "#451a03", "#facc15",
            "#fde047", "#f59e0b", "#0d1f11", "#183820", "#eab308", "#fde047",
            "#1a2e12", "#eab308", "#fef08a", 520.0, "sine", false
        ),
        RealSnakeSpeciesCfg(
            2, "VIPER", "Triangular head, dark zigzag back",
            100, 12.0f, "viper", "zigzag", "taper",
            "#ef4444", "#64748b", "#cbd5e1", "#0f172a", "#ef4444",
            "#fca5a5", "#ef4444", "#1d1416", "#382227", "#ef4444", "#fca5a5",
            "#2c171b", "#ef4444", "#fecaca", 410.0, "triangle", false
        ),
        RealSnakeSpeciesCfg(
            3, "RATTLESNAKE", "Buzzing rattle tail, diamond scales",
            96, 12.0f, "viper", "diamond", "rattle",
            "#f59e0b", "#a16207", "#eab308", "#422006", "#fde047",
            "#fde68a", "#f59e0b", "#24190a", "#422e12", "#f59e0b", "#fde68a",
            "#2e200b", "#f59e0b", "#fef3c7", 640.0, "square", true
        ),
        RealSnakeSpeciesCfg(
            4, "KING COBRA", "Wide hood neck, golden bands",
            92, 13.0f, "cobra", "band", "taper",
            "#38bdf8", "#1e293b", "#475569", "#facc15", "#f97316",
            "#7dd3fc", "#38bdf8", "#0b1929", "#152f4d", "#38bdf8", "#7dd3fc",
            "#10243b", "#38bdf8", "#e0f2fe", 470.0, "sawtooth", false
        ),
        RealSnakeSpeciesCfg(
            5, "GREEN MAMBA", "Sleek neon emerald tree hunter",
            86, 10.5f, "oval", "gradient", "taper",
            "#22c55e", "#16a34a", "#86efac", "#052e16", "#fef08a",
            "#86efac", "#22c55e", "#082415", "#104529", "#22c55e", "#86efac",
            "#0b331e", "#22c55e", "#dcfce7", 780.0, "sine", false
        ),
        RealSnakeSpeciesCfg(
            6, "CORAL SNAKE", "Red, yellow & black warning rings",
            90, 10.5f, "oval", "coral", "taper",
            "#f43f5e", "#ef4444", "#facc15", "#090d16", "#ffffff",
            "#fda4af", "#f43f5e", "#260d15", "#471726", "#f43f5e", "#fda4af",
            "#33101b", "#f43f5e", "#ffe4e6", 860.0, "triangle", false
        ),
        RealSnakeSpeciesCfg(
            7, "BLUE RACER", "Fast cobalt-blue desert sprinter",
            82, 10.5f, "oval", "stripe", "taper",
            "#06b6d4", "#0284c7", "#7dd3fc", "#e0f2fe", "#facc15",
            "#67e8f9", "#06b6d4", "#081f2e", "#103c59", "#06b6d4", "#67e8f9",
            "#0c2c40", "#06b6d4", "#cffafe", 940.0, "sine", false
        ),
        RealSnakeSpeciesCfg(
            8, "ANACONDA", "Massive olive-green river giant",
            98, 15.0f, "oval", "blotch", "taper",
            "#84cc16", "#3f6212", "#a3e635", "#1a2e05", "#fb923c",
            "#bef264", "#84cc16", "#132109", "#243d11", "#84cc16", "#bef264",
            "#1b2e0c", "#84cc16", "#ecfccb", 350.0, "triangle", false
        ),
        RealSnakeSpeciesCfg(
            9, "SAND BOA", "Burrowing orange-tan desert snake",
            88, 12.5f, "oval", "blotch", "taper",
            "#fb923c", "#ea580c", "#fed7aa", "#7c2d12", "#fef08a",
            "#fdba74", "#fb923c", "#261509", "#472711", "#fb923c", "#fdba74",
            "#331b0b", "#fb923c", "#ffedd5", 590.0, "sawtooth", false
        ),
        RealSnakeSpeciesCfg(
            10, "GOLDEN DRAGON VIPER", "Royal gold & ruby scales, rattle tail",
            78, 13.0f, "viper", "diamond", "rattle",
            "#facc15", "#eab308", "#fef08a", "#dc2626", "#38bdf8",
            "#fef08a", "#facc15", "#241b06", "#45340c", "#facc15", "#fef08a",
            "#302408", "#facc15", "#fef9c3", 1040.0, "sine", true
        )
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

    fun safeLevel(lv: Int): LevelCfg = levels[(lv - 1).coerceIn(0, levels.lastIndex)]
    fun safeRealSnakeSpecies(lv: Int): RealSnakeSpeciesCfg =
        realWorldSpecies[(lv - 1).coerceIn(0, realWorldSpecies.lastIndex)]

    fun safeFood(idx: Int): FoodItem = foodItems[idx.coerceIn(0, foodItems.lastIndex)]
    fun safeBody(idx: Int): BodyItem = bodyItems[idx.coerceIn(0, bodyItems.lastIndex)]
    fun safeFull(idx: Int): FullBodyItem = fullBodies[idx.coerceIn(0, fullBodies.lastIndex)]
    fun safeHead(idx: Int): HeadItem = heads[idx.coerceIn(0, heads.lastIndex)]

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
