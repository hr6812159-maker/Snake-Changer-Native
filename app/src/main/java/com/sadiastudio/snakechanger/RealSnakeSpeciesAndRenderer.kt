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
    val rattle: Boolean
)

private fun parseHexColor(hex: String): Int = Color.parseColor(hex)

val realSnakeSpeciesList: List<Species> = listOf(
    Species(1, "PYTHON", 15, 2.5f, 14f, "oval", "blotch", "taper", parseHexColor("#b45309"), parseHexColor("#fde047"), parseHexColor("#451a03"), parseHexColor("#facc15"), false),
    Species(2, "VIPER", 18, 2.8f, 12f, "viper", "zigzag", "taper", parseHexColor("#64748b"), parseHexColor("#cbd5e1"), parseHexColor("#0f172a"), parseHexColor("#ef4444"), false),
    Species(3, "RATTLESNAKE", 20, 2.9f, 12f, "viper", "diamond", "rattle", parseHexColor("#a16207"), parseHexColor("#eab308"), parseHexColor("#422006"), parseHexColor("#fde047"), true),
    Species(4, "KING COBRA", 22, 3.1f, 13f, "cobra", "band", "taper", parseHexColor("#1e293b"), parseHexColor("#475569"), parseHexColor("#facc15"), parseHexColor("#f97316"), false),
    Species(5, "GREEN MAMBA", 24, 3.4f, 10f, "oval", "gradient", "taper", parseHexColor("#16a34a"), parseHexColor("#86efac"), parseHexColor("#052e16"), parseHexColor("#fef08a"), false),
    Species(6, "CORAL SNAKE", 26, 3.2f, 10f, "oval", "coral", "taper", parseHexColor("#ef4444"), parseHexColor("#facc15"), parseHexColor("#090d16"), parseHexColor("#ffffff"), false),
    Species(7, "BLUE RACER", 28, 3.6f, 10f, "oval", "stripe", "taper", parseHexColor("#0284c7"), parseHexColor("#7dd3fc"), parseHexColor("#e0f2fe"), parseHexColor("#facc15"), false),
    Species(8, "ANACONDA", 30, 2.7f, 16f, "oval", "blotch", "taper", parseHexColor("#3f6212"), parseHexColor("#a3e635"), parseHexColor("#1a2e05"), parseHexColor("#fb923c"), false),
    Species(9, "SAND BOA", 32, 3.3f, 13f, "oval", "blotch", "taper", parseHexColor("#ea580c"), parseHexColor("#fed7aa"), parseHexColor("#7c2d12"), parseHexColor("#fef08a"), false),
    Species(10, "GOLDEN DRAGON VIPER", 35, 3.7f, 13f, "viper", "diamond", "rattle", parseHexColor("#eab308"), parseHexColor("#fef08a"), parseHexColor("#dc2626"), parseHexColor("#38bdf8"), true)
)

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
