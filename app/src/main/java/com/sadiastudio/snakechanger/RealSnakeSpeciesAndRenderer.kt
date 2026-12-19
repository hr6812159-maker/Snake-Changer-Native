package com.sadiastudio.snakechanger

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

data class Species(
    val id: Int,
    val name: String,
    val desc: String,
    val goal: Int,
    val speed: Float,
    val thick: Float,
    val headType: String,
    val pattern: String,
    val tailType: String,
    val c1: Int,
    val c2: Int,
    val spot: Int,
    val eye: Int,
    val bg1: Int,
    val bg2: Int,
    val rattle: Boolean
)

private fun parseHexColor(hex: String, fallback: Int = Color.WHITE): Int = try {
    Color.parseColor(hex)
} catch (_: Exception) {
    fallback
}

private fun realSnakeGoalForIndex(index: Int): Int = 51 + (index * 10)

val realSnakeSpeciesList: List<Species> = listOf(
    Species(1, "PYTHON", "Classic heavy constrictor python", realSnakeGoalForIndex(0), 2.5f, 14f, "oval", "blotch", "taper", parseHexColor("#b45309"), parseHexColor("#fde047"), parseHexColor("#451a03"), parseHexColor("#facc15"), parseHexColor("#060b14"), parseHexColor("#03060c"), false),
    Species(2, "VIPER", "Agile pit viper with sharp pattern", realSnakeGoalForIndex(1), 2.8f, 12f, "viper", "zigzag", "taper", parseHexColor("#64748b"), parseHexColor("#cbd5e1"), parseHexColor("#0f172a"), parseHexColor("#ef4444"), parseHexColor("#060b14"), parseHexColor("#03060c"), false),
    Species(3, "RATTLESNAKE", "Diamond-marked rattler with buzz tail", realSnakeGoalForIndex(2), 2.9f, 12f, "viper", "diamond", "rattle", parseHexColor("#a16207"), parseHexColor("#eab308"), parseHexColor("#422006"), parseHexColor("#fde047"), parseHexColor("#060b14"), parseHexColor("#03060c"), true),
    Species(4, "KING COBRA", "Hooded giant cobra with banded body", realSnakeGoalForIndex(3), 3.1f, 13f, "cobra", "band", "taper", parseHexColor("#1e293b"), parseHexColor("#475569"), parseHexColor("#facc15"), parseHexColor("#f97316"), parseHexColor("#060b14"), parseHexColor("#03060c"), false),
    Species(5, "GREEN MAMBA", "Fast arboreal emerald mamba", realSnakeGoalForIndex(4), 3.4f, 10f, "oval", "gradient", "taper", parseHexColor("#16a34a"), parseHexColor("#86efac"), parseHexColor("#052e16"), parseHexColor("#fef08a"), parseHexColor("#060b14"), parseHexColor("#03060c"), false),
    Species(6, "CORAL SNAKE", "Bright tri-color coral warning rings", realSnakeGoalForIndex(5), 3.2f, 10f, "oval", "coral", "taper", parseHexColor("#ef4444"), parseHexColor("#facc15"), parseHexColor("#090d16"), parseHexColor("#ffffff"), parseHexColor("#060b14"), parseHexColor("#03060c"), false),
    Species(7, "BLUE RACER", "Swift sky-blue striped racer", realSnakeGoalForIndex(6), 3.6f, 10f, "oval", "stripe", "taper", parseHexColor("#0284c7"), parseHexColor("#7dd3fc"), parseHexColor("#e0f2fe"), parseHexColor("#facc15"), parseHexColor("#060b14"), parseHexColor("#03060c"), false),
    Species(8, "ANACONDA", "Massive olive anaconda constrictor", realSnakeGoalForIndex(7), 2.7f, 16f, "oval", "blotch", "taper", parseHexColor("#3f6212"), parseHexColor("#a3e635"), parseHexColor("#1a2e05"), parseHexColor("#fb923c"), parseHexColor("#060b14"), parseHexColor("#03060c"), false),
    Species(9, "SAND BOA", "Warm dune sand boa with blotches", realSnakeGoalForIndex(8), 3.3f, 13f, "oval", "blotch", "taper", parseHexColor("#ea580c"), parseHexColor("#fed7aa"), parseHexColor("#7c2d12"), parseHexColor("#fef08a"), parseHexColor("#060b14"), parseHexColor("#03060c"), false),
    Species(10, "GOLDEN DRAGON VIPER", "Legendary golden viper with rattle", realSnakeGoalForIndex(9), 3.7f, 13f, "viper", "diamond", "rattle", parseHexColor("#eab308"), parseHexColor("#fef08a"), parseHexColor("#dc2626"), parseHexColor("#38bdf8"), parseHexColor("#060b14"), parseHexColor("#03060c"), true),
    Species(11, "BLACK MAMBA", "Sleek dark slate speed snake", realSnakeGoalForIndex(10), 3.0f, 11.2f, "oval", "gradient", "taper", parseHexColor("#1f2937"), parseHexColor("#4b5563"), parseHexColor("#030712"), parseHexColor("#facc15"), parseHexColor("#18181b"), parseHexColor("#09090b"), false),
    Species(12, "MILK SNAKE", "Crimson, cream & dark ring pattern", realSnakeGoalForIndex(11), 2.8f, 11.5f, "oval", "coral", "taper", parseHexColor("#e11d48"), parseHexColor("#fef3c7"), parseHexColor("#111827"), parseHexColor("#fde047"), parseHexColor("#260f19"), parseHexColor("#11050a"), false),
    Species(13, "GABOON VIPER", "Velvety earth-tone blotched viper", realSnakeGoalForIndex(12), 2.7f, 13.8f, "viper", "blotch", "taper", parseHexColor("#78350f"), parseHexColor("#d6d3d1"), parseHexColor("#292524"), parseHexColor("#fbbf24"), parseHexColor("#221a14"), parseHexColor("#0f0b08"), false),
    Species(14, "BUSHMASTER", "Warm amber & dark diamond scales", realSnakeGoalForIndex(13), 3.0f, 12.6f, "viper", "diamond", "taper", parseHexColor("#b45309"), parseHexColor("#fcd34d"), parseHexColor("#271204"), parseHexColor("#fde047"), parseHexColor("#1e2212"), parseHexColor("#0c0f07"), false),
    Species(15, "EMERALD BOA", "Lush emerald & bright white lines", realSnakeGoalForIndex(14), 2.9f, 12.2f, "oval", "stripe", "taper", parseHexColor("#059669"), parseHexColor("#6ee7b7"), parseHexColor("#ecfdf5"), parseHexColor("#fef08a"), parseHexColor("#07261d"), parseHexColor("#03110d"), false),
    Species(16, "GARTER SNAKE", "Striped meadow garter snake", realSnakeGoalForIndex(15), 2.8f, 11.0f, "oval", "stripe", "taper", parseHexColor("#15803d"), parseHexColor("#fde047"), parseHexColor("#fef9c3"), parseHexColor("#facc15"), parseHexColor("#112416"), parseHexColor("#061009"), false),
    Species(17, "BOOMSLANG", "Leaf-green & dark-spotted tree snake", realSnakeGoalForIndex(16), 3.0f, 11.4f, "oval", "blotch", "taper", parseHexColor("#22c55e"), parseHexColor("#bbf7d0"), parseHexColor("#14532d"), parseHexColor("#facc15"), parseHexColor("#0b2814"), parseHexColor("#041208"), false),
    Species(18, "HORNED VIPER", "Desert sandy viper with sharp zigzag", realSnakeGoalForIndex(17), 2.9f, 12.0f, "viper", "zigzag", "taper", parseHexColor("#ca8a04"), parseHexColor("#fef08a"), parseHexColor("#713f12"), parseHexColor("#ef4444"), parseHexColor("#261d0b"), parseHexColor("#120d04"), false),
    Species(19, "SEA KRAIT", "Ocean blue-grey banded swimmer", realSnakeGoalForIndex(18), 3.1f, 11.6f, "oval", "band", "taper", parseHexColor("#0369a1"), parseHexColor("#bae6fd"), parseHexColor("#0c4a6e"), parseHexColor("#fde047"), parseHexColor("#081f30"), parseHexColor("#030e17"), false),
    Species(20, "SUNBEAM SNAKE", "Iridescent bronze & violet sheen", realSnakeGoalForIndex(19), 3.0f, 11.8f, "oval", "gradient", "taper", parseHexColor("#9333ea"), parseHexColor("#f5d0fe"), parseHexColor("#3b0764"), parseHexColor("#fde047"), parseHexColor("#1e0e2e"), parseHexColor("#0d0514"), false),
    Species(21, "BALL PYTHON", "Round-spotted warm chocolate python", realSnakeGoalForIndex(20), 2.7f, 13.0f, "oval", "blotch", "taper", parseHexColor("#7c2d12"), parseHexColor("#fdba74"), parseHexColor("#270c04"), parseHexColor("#fde047"), parseHexColor("#22120b"), parseHexColor("#0f0704"), false),
    Species(22, "TIGER PYTHON", "Bold tiger-striped python", realSnakeGoalForIndex(21), 2.9f, 13.4f, "oval", "band", "taper", parseHexColor("#d97706"), parseHexColor("#fde68a"), parseHexColor("#1c1917"), parseHexColor("#f97316"), parseHexColor("#23190d"), parseHexColor("#0f0a05"), false),
    Species(23, "MOJAVE RATTLER", "Olive-green rattle snake with buzz tail", realSnakeGoalForIndex(22), 3.2f, 12.0f, "viper", "diamond", "rattle", parseHexColor("#4d7c0f"), parseHexColor("#bef264"), parseHexColor("#1a2e05"), parseHexColor("#fde047"), parseHexColor("#1b2610"), parseHexColor("#0b1106"), true),
    Species(24, "COPPERHEAD", "Copper-bronze hourglass pattern viper", realSnakeGoalForIndex(23), 3.0f, 12.2f, "viper", "zigzag", "taper", parseHexColor("#c2410c"), parseHexColor("#fdba74"), parseHexColor("#431407"), parseHexColor("#fbbf24"), parseHexColor("#26130a"), parseHexColor("#110804"), false),
    Species(25, "INDIGO SNAKE", "Deep glossy indigo-blue snake", realSnakeGoalForIndex(24), 3.1f, 12.4f, "oval", "gradient", "taper", parseHexColor("#3730a3"), parseHexColor("#a5b4fc"), parseHexColor("#1e1b4b"), parseHexColor("#fde047"), parseHexColor("#11132e"), parseHexColor("#070817"), false),
    Species(26, "COTTONMOUTH", "Dark olive-brown swamp snake", realSnakeGoalForIndex(25), 2.9f, 13.0f, "viper", "band", "taper", parseHexColor("#365314"), parseHexColor("#a3e635"), parseHexColor("#1a2e05"), parseHexColor("#facc15"), parseHexColor("#14210c"), parseHexColor("#080e04"), false),
    Species(27, "CORN SNAKE", "Bright orange & crimson blotch snake", realSnakeGoalForIndex(26), 3.0f, 11.4f, "oval", "blotch", "taper", parseHexColor("#ea580c"), parseHexColor("#fca5a5"), parseHexColor("#7f1d1d"), parseHexColor("#fde047"), parseHexColor("#26120c"), parseHexColor("#110705"), false),
    Species(28, "HOGNOSE SNAKE", "Upturned snout & spotted pattern", realSnakeGoalForIndex(27), 2.8f, 12.8f, "viper", "blotch", "taper", parseHexColor("#854d0e"), parseHexColor("#fde047"), parseHexColor("#422006"), parseHexColor("#ef4444"), parseHexColor("#211b0c"), parseHexColor("#0e0b04"), false),
    Species(29, "BULLSNAKE", "Bold dark & gold patterned snake", realSnakeGoalForIndex(28), 3.0f, 13.2f, "oval", "diamond", "taper", parseHexColor("#a16207"), parseHexColor("#fef08a"), parseHexColor("#1c1917"), parseHexColor("#fde047"), parseHexColor("#231c0d"), parseHexColor("#0f0c05"), false),
    Species(30, "COACHWHIP", "Long slender pink-tan whip snake", realSnakeGoalForIndex(29), 3.3f, 10.6f, "oval", "stripe", "taper", parseHexColor("#db2777"), parseHexColor("#fbcfe8"), parseHexColor("#831843"), parseHexColor("#fde047"), parseHexColor("#260f1d"), parseHexColor("#11050c"), false)
)

fun realSnakeUnlockCoinCost(levelId: Int): Int {
    val safeId = levelId.coerceIn(1, 30)
    return when (safeId) {
        1 -> 0
        in 2..10 -> 1000 + (safeId - 1) * 10
        in 11..20 -> 2000 + (safeId - 10) * 10
        else -> 3000 + (safeId - 20) * 10
    }
}

private data class SlitherPoint(val x: Float, val y: Float, val ang: Float)

private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
private val spotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
private val tonguePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    strokeWidth = 2f
    style = Paint.Style.STROKE
}

fun drawRealSnake(
    canvas: Canvas,
    sp: Species,
    path: List<PointF>,
    snakeLen: Int,
    wavePhase: Float,
    tongueTickRef: FloatArray,
    dirX: Float,
    dirY: Float
) {
    if (path.isEmpty()) return

    val pts = mutableListOf<SlitherPoint>()
    pts.add(SlitherPoint(path[0].x, path[0].y, atan2(dirY, dirX)))
    var distAcc = 0f

    for (i in 1 until path.size) {
        if (pts.size >= snakeLen) break
        val dx = path[i - 1].x - path[i].x
        val dy = path[i - 1].y - path[i].y
        distAcc += hypot(dx, dy)
        if (distAcc >= 7f) {
            distAcc = 0f
            val ang = atan2(dy, dx)
            val wave = sin(wavePhase - pts.size * 0.55f) * if (pts.size > 1) 2.4f else 0f
            pts.add(
                SlitherPoint(
                    x = path[i].x - sin(ang) * wave,
                    y = path[i].y + cos(ang) * wave,
                    ang = ang
                )
            )
        }
    }
    if (pts.size < 2) return

    for (i in pts.size - 1 downTo 1) {
        val p = pts[i]
        val ratio = 1f - i.toFloat() / pts.size
        var rad = sp.thick * (0.28f + 0.72f * ratio.toDouble().pow(0.65).toFloat())
        if (sp.headType == "cobra" && i in 1..4) {
            rad *= 1.38f
        }

        canvas.save()
        canvas.translate(p.x, p.y)
        canvas.rotate(Math.toDegrees(p.ang.toDouble()).toFloat())

        if (sp.tailType == "rattle" && i >= pts.size - 3) {
            val vib = (if (i % 2 == 0) 1f else -1f) * sin(wavePhase * 4f) * 2f
            bodyPaint.shader = null
            bodyPaint.color = Color.parseColor("#fde047")
            canvas.drawOval(RectF(-5.5f, vib - 4f, 5.5f, vib + 4f), bodyPaint)
            canvas.restore()
            continue
        }

        var segColor = if (i % 2 == 0) sp.c1 else sp.c2
        if (sp.pattern == "coral") {
            segColor = when (i % 4) {
                0, 1 -> sp.c1
                2 -> sp.c2
                else -> sp.spot
            }
        } else if (sp.pattern == "band" && i % 3 == 0) {
            segColor = sp.spot
        }

        bodyPaint.shader = RadialGradient(0f, 0f, rad.coerceAtLeast(1f), segColor, Color.parseColor("#090d16"), Shader.TileMode.CLAMP)
        canvas.drawCircle(0f, 0f, rad, bodyPaint)

        if (i % 2 == 0 && i < pts.size - 2) {
            spotPaint.shader = null
            spotPaint.color = sp.spot
            when (sp.pattern) {
                "diamond", "zigzag" -> {
                    val ph = Path().apply {
                        moveTo(rad * 0.55f, 0f)
                        lineTo(0f, rad * 0.55f)
                        lineTo(-rad * 0.55f, 0f)
                        lineTo(0f, -rad * 0.55f)
                        close()
                    }
                    canvas.drawPath(ph, spotPaint)
                }
                "blotch" -> canvas.drawOval(RectF(-rad * 0.55f, -rad * 0.38f, rad * 0.55f, rad * 0.38f), spotPaint)
                "stripe" -> canvas.drawRect(RectF(-rad * 0.6f, -1.8f, rad * 0.6f, 1.8f), spotPaint)
            }
        }
        canvas.restore()
    }

    val h = pts[0]
    canvas.save()
    canvas.translate(h.x, h.y)
    canvas.rotate(Math.toDegrees(h.ang.toDouble()).toFloat())

    tongueTickRef[0] += 0.14f
    val tTick = tongueTickRef[0]
    if (sin(tTick) > 0.15f) {
        val tLen = 11f + sin(tTick * 2f) * 4f
        tonguePaint.color = Color.parseColor("#f43f5e")
        val tp = Path().apply {
            moveTo(sp.thick, 0f)
            lineTo(sp.thick + tLen, 0f)
            lineTo(sp.thick + tLen + 4f, -3f)
            moveTo(sp.thick + tLen, 0f)
            lineTo(sp.thick + tLen + 4f, 3f)
        }
        canvas.drawPath(tp, tonguePaint)
    }

    val headRadius = (sp.thick + 4f).coerceAtLeast(1f)
    bodyPaint.shader = RadialGradient(0f, -3f, headRadius, sp.c2, sp.c1, Shader.TileMode.CLAMP)
    if (sp.headType == "viper") {
        val tri = Path().apply {
            moveTo(sp.thick + 7f, 0f)
            lineTo(-sp.thick + 2f, -sp.thick - 3f)
            lineTo(-sp.thick + 5f, 0f)
            lineTo(-sp.thick + 2f, sp.thick + 3f)
            close()
        }
        canvas.drawPath(tri, bodyPaint)
    } else {
        canvas.drawOval(RectF(-sp.thick, -sp.thick * 0.9f, sp.thick + 4f, sp.thick * 0.9f), bodyPaint)
    }

    bodyPaint.shader = null
    bodyPaint.color = sp.eye
    canvas.drawCircle(4f, -sp.thick * 0.45f, 3.2f, bodyPaint)
    canvas.drawCircle(4f, sp.thick * 0.45f, 3.2f, bodyPaint)

    bodyPaint.color = Color.parseColor("#050811")
    canvas.drawRect(RectF(3.3f, -sp.thick * 0.45f - 2.2f, 4.7f, -sp.thick * 0.45f + 2.2f), bodyPaint)
    canvas.drawRect(RectF(3.3f, sp.thick * 0.45f - 2.2f, 4.7f, sp.thick * 0.45f + 2.2f), bodyPaint)

    canvas.restore()
}
