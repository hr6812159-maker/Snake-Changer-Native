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

object GameData {
    const val GAME_NAME = "Snake Changer - SGS"
    const val BRAND = "SGS"
    const val STUDIO = "Sadia Studio"
    const val DEVELOPER = "HR"

    // Single source of truth for store & update URLs
    const val URL_APKPURE = "https://apkpure.com/p/com.sadiastudio.snakechanger"
    const val URL_ITCH = "https://sadia-studio.itch.io/snake-changer"
    const val URL_PLAY = ""
    const val URL_OPPO = ""

    const val RATE_US_URL = URL_APKPURE
    const val UPDATE_JSON_URL =
        "https://raw.githubusercontent.com/hr6812159-maker/snake-changer-update/refs/heads/main/version.json"

    fun storeUrlFor(storeKey: String): String {
        return when (storeKey) {
            "play" -> URL_PLAY.ifBlank { URL_APKPURE }
            "oppo" -> URL_OPPO.ifBlank { URL_APKPURE }
            "itch" -> URL_ITCH.ifBlank { URL_APKPURE }
            "apkpure" -> URL_APKPURE
            else -> URL_ITCH.ifBlank { URL_APKPURE }
        }
    }

    // Red SGS Coin economy: standard food tracks level goal only (0 balance),
    // every 10th Red SGS Power Coin adds +1 to balance.
    const val START_COINS = 25
    const val FOOD_EARN = 0
    const val SPECIAL_COIN_EARN = 1
    const val RATE_BONUS_COINS = 30
    private const val COIN_SALT = "SGS_SECURE_SALT_2026_"

    val spinRewards = listOf(10, 20, 35, 50, 75, 100, 150, 250)

    // Classic 15 levels: starts at 21, capped for balanced progression
    val levelCosts = listOf(
        0, 21, 36, 52, 70,
        88, 108, 128, 148, 168,
        188, 208, 226, 244, 260
    )

    // Real Snake 30 levels: starts at 11, capped for balanced progression
    val realSnakeLevelCosts = listOf(
        0, 11, 22, 34, 48,
        62, 78, 95, 112, 130,
        148, 166, 184, 200, 216,
        232, 246, 260, 272, 284,
        296, 308, 318, 326, 334,
        340, 344, 346, 348, 350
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
        FoodItem("Star Gem", "star", "#ffeb3b", 1),
        FoodItem("Cyan Diamond", "diamond", "#00ffff", 1),
        FoodItem("Ruby Heart", "heart", "#ff0066", 2),
        FoodItem("Neon Triangle", "triangle", "#00ff88", 2),
        FoodItem("Cyber Square", "square", "#3a86ff", 3),
        FoodItem("Hex Core", "hexagon", "#8338ec", 3),
        FoodItem("Crescent Moon", "moon", "#ffd166", 5),
        FoodItem("Aqua Drop", "drop", "#4cc9f0", 5),
        FoodItem("Plus Cross", "cross", "#06d6a0", 7),
        FoodItem("Royal Crown", "crown", "#ffbe0b", 7),
        FoodItem("Spicy Chilli", "chilli", "#fb5607", 8),
        FoodItem("Twin Berry", "berry", "#f72585", 9),
        FoodItem("Solar Lemon", "lemon", "#aacc00", 10),
        FoodItem("Prism Rainbow", "rainbow", "#ff00ff", 10)
    )

    val bodyItems = listOf(
        BodyItem("Solid Coral", "solid", "#ff4d6d", 0),
        BodyItem("Shadow Stripe", "striped", "#00f5d4", 1),
        BodyItem("Pearl Dot", "dotted", "#ffbe0b", 1),
        BodyItem("Aura Gradient", "gradient", "#3a86ff", 2),
        BodyItem("Pulse Neon", "neon", "#00ff88", 2),
        BodyItem("Grid Checker", "checker", "#fb5607", 3),
        BodyItem("Orbit Ring", "ring", "#8338ec", 3),
        BodyItem("Sine Wave", "wave", "#4cc9f0", 5),
        BodyItem("Zigzag Spark", "zigzag", "#ff006e", 5),
        BodyItem("Dragon Scale", "scales", "#06d6a0", 7),
        BodyItem("Jungle Camo", "camo", "#aacc00", 7),
        BodyItem("Magma Fire", "fire", "#ff3300", 8),
        BodyItem("Frost Ice", "ice", "#00aaff", 9),
        BodyItem("Starlight Galaxy", "galaxy", "#5500ff", 10),
        BodyItem("Hyper Rainbow", "rainbow", "#f72585", 10)
    )

    val fullBodies = listOf(
        FullBodyItem("Micro Dot 4", "dotMicro4", "#00f5d4", "#ffffff", 3.6f, 0),
        FullBodyItem("Cyber Ring", "dotRing", "#ffbe0b", "#00ffff", 4.0f, 1),
        FullBodyItem("Starlight", "smallStar", "#ff006e", "#ffffff", 4.2f, 1),
        FullBodyItem("Diamond Spark", "diamondStar", "#3a86ff", "#ffeb3b", 4.4f, 2),
        FullBodyItem("Neon Glow", "finalGlow", "#00ff88", "#ffffff", 4.6f, 2),
        FullBodyItem("Pulse Ring", "ring", "#8338ec", "#00f5d4", 4.1f, 3),
        FullBodyItem("Pink Nova", "starPink", "#f72585", "#ffffff", 4.3f, 3),
        FullBodyItem("Mega Halo", "ringBig", "#ffd166", "#ff006e", 4.8f, 5),
        FullBodyItem("Core Beacon", "glowDot", "#06d6a0", "#ffffff", 4.2f, 5),
        FullBodyItem("Titan Glow", "bigGlow", "#fb5607", "#ffeb3b", 4.9f, 7),
        FullBodyItem("Aqua Quad", "dotMicro4", "#4cc9f0", "#ffffff", 4.0f, 7),
        FullBodyItem("Prism Ring", "dotRing", "#aacc00", "#00ffff", 4.4f, 8),
        FullBodyItem("Vortex Star", "smallStar", "#ffbe0b", "#ff006e", 4.5f, 9),
        FullBodyItem("Crystal Shard", "diamondStar", "#00f5d4", "#ffffff", 4.6f, 10),
        FullBodyItem("SGS Supreme", "finalGlow", "#ff006e", "#ffeb3b", 5.0f, 10)
    )

    val heads = listOf(
        HeadItem("Classic Bot", "SGS", "#00f5d4", 0),
        HeadItem("Cool Shade", "😎", "#ffbe0b", 1),
        HeadItem("Fierce Viper", "🐍", "#00ff88", 1),
        HeadItem("Fire Blaze", "🔥", "#fb5607", 2),
        HeadItem("Star King", "⭐", "#ffeb3b", 2),
        HeadItem("Royal Crown", "👑", "#ffd166", 3),
        HeadItem("Lightning", "⚡", "#3a86ff", 3),
        HeadItem("Alien Core", "👾", "#8338ec", 5),
        HeadItem("Dragon Eye", "🐲", "#06d6a0", 5),
        HeadItem("Diamond Head", "💎", "#4cc9f0", 7),
        HeadItem("Heart Pulse", "💖", "#ff006e", 7),
        HeadItem("Rocket Dash", "🚀", "#f72585", 8),
        HeadItem("Shadow Ninja", "🥷", "#aacc00", 9),
        HeadItem("Cyber Skull", "🤖", "#00ffff", 10),
        HeadItem("Omega Boss", "👑", "#ffbe0b", 10)
    )

    fun safeLevel(lv: Int): LevelCfg = levels[(lv - 1).coerceIn(0, levels.lastIndex)]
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
            val decoded = String(Base64.decode(encoded, Base64.NO_WRAP), Charsets.UTF_8)
            if (!decoded.startsWith(COIN_SALT)) return START_COINS
            val numStr = decoded.removePrefix(COIN_SALT)
            numStr.toInt().coerceAtLeast(0)
        } catch (_: Exception) {
            START_COINS
        }
    }
}
