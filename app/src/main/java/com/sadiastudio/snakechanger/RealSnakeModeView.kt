package com.sadiastudio.snakechanger

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.AttributeSet
import android.view.View
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

class RealSnakeModeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private enum class HabitatType {
        RAINFOREST,
        DESERT,
        WETLAND,
        ROCKY_HIGHLAND,
        NOCTURNAL_SCRUB
    }

    private val handler = Handler(Looper.getMainLooper())
    private var isRunning = false
    private var paused = false
    private var waiting = true
    private var isGameOver = false
    private var levelCompleted = false

    private var speciesIndex = 0
    private var eatenCount = 0
    private val realPrefs by lazy {
        context.getSharedPreferences("sgs_snake_changer_prefs", Context.MODE_PRIVATE)
    }

    fun getSavedBestForSpecies(idx: Int): Int {
        val safeIdx = idx.coerceIn(0, realSnakeSpeciesList.lastIndex)
        return realPrefs.getInt("realSpBest_$safeIdx", 0)
    }

    fun getSavedBestForCurrentSpecies(): Int = getSavedBestForSpecies(speciesIndex)

    private fun recordProgressIfHigher() {
        val safeIdx = speciesIndex.coerceIn(0, realSnakeSpeciesList.lastIndex)
        val prevBest = realPrefs.getInt("realSpBest_$safeIdx", 0)
        if (eatenCount > prevBest) {
            realPrefs.edit().putInt("realSpBest_$safeIdx", eatenCount).apply()
        }
    }

    private var score = 0
    private var normalFoodCount = 0
    private var snakeLen = 18
    private var wavePhase = 0f
    private val tongueTickRef = floatArrayOf(0f)

    private var dirX = 1f
    private var dirY = 0f
    private var targetDirX = 1f
    private var targetDirY = 0f

    private var path: MutableList<PointF> = mutableListOf()
    private var foodPos: PointF = PointF(260f, 120f)
    private var specialFoodPos: PointF? = null

    private var soundOn = true
    private var vibOn = true
    private var trailOn = true
    private var batterySaverOn = false
    private var trailPoints: MutableList<PointF> = mutableListOf()
    private val soundBusy = AtomicBoolean(false)

    // Unique per-species procedural BGM controller
    @Volatile
    private var bgmActive = false
    private var bgmThread: Thread? = null
    private var bgmTrack: AudioTrack? = null
    private var bgmSpeciesIdx = -1

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }

    // Reusable habitat cache for smooth rendering
    private val workPath = Path()
    private val workRect = RectF()
    private var cachedBgW = -1f
    private var cachedBgH = -1f
    private var cachedBgIdx = -1
    private var cachedBgShader: LinearGradient? = null
    private var cachedVignetteShader: RadialGradient? = null

    var onHudChanged: ((score: Int, eaten: Int, goal: Int, speciesNo: Int, speciesName: String, currentSpeed: Float) -> Unit)? = null
    var onCoinsEarned: ((amount: Int, isSpecial: Boolean) -> Unit)? = null
    var onGameOver: ((finalScore: Int, speciesNo: Int) -> Unit)? = null
    var onLevelCompleted: ((speciesNo: Int, speciesName: String, unlockedNextIndex: Int?) -> Unit)? = null

    private fun frameDelayMs(): Long = if (batterySaverOn) 28L else 16L

    private val loopRunnable = object : Runnable {
        override fun run() {
            if (isRunning && !paused && !waiting && !isGameOver && !levelCompleted) {
                stepFrame()
                invalidate()
                if (isRunning && !paused && !waiting && !isGameOver && !levelCompleted) {
                    handler.postDelayed(this, frameDelayMs())
                }
            }
        }
    }

    init {
        resetSpeciesState(startWaiting = true)
    }

    fun getCurrentSpecies(): Species =
        realSnakeSpeciesList[speciesIndex.coerceIn(0, realSnakeSpeciesList.lastIndex)]

    fun getCurrentSpeciesIndex(): Int = speciesIndex

    fun getCurrentScore(): Int = score

    fun getActiveSpeed(): Float {
        val sp = getCurrentSpecies()
        return sp.speed + (eatenCount * 0.03f)
    }

    fun configureSettings(
        sound: Boolean,
        vib: Boolean,
        trailEnabled: Boolean,
        batterySaver: Boolean = false
    ) {
        soundOn = sound
        vibOn = vib
        batterySaverOn = batterySaver
        trailOn = trailEnabled && !batterySaverOn
        if (!trailOn) {
            trailPoints.clear()
        }
        syncBgmState()
        invalidate()
    }

    fun selectSpecies(index: Int, autoBegin: Boolean = false) {
        speciesIndex = index.coerceIn(0, realSnakeSpeciesList.lastIndex)
        cachedBgIdx = -1
        startNewMatch(autoBegin = autoBegin)
    }

    fun startNewMatch(autoBegin: Boolean = false) {
        stopLoop()
        resetSpeciesState(startWaiting = !autoBegin)
        if (autoBegin) {
            waiting = false
            paused = false
            isGameOver = false
            levelCompleted = false
            isRunning = true
            syncBgmState()
            playSpeciesEventSound("start")
            handler.postDelayed(loopRunnable, frameDelayMs())
        }
        notifyHud()
        invalidate()
    }

    fun steer(dir: GameView.Direction) {
        val (nx, ny) = when (dir) {
            GameView.Direction.UP -> 0f to -1f
            GameView.Direction.DOWN -> 0f to 1f
            GameView.Direction.LEFT -> -1f to 0f
            GameView.Direction.RIGHT -> 1f to 0f
        }
        if (nx + dirX == 0f && ny + dirY == 0f) return
        targetDirX = nx
        targetDirY = ny
    }

    fun togglePauseMatch() {
        when {
            levelCompleted -> startNewMatch(autoBegin = true)
            isGameOver -> startNewMatch(autoBegin = true)
            waiting || paused -> resumeMatch()
            else -> pauseMatch()
        }
    }

    fun pauseMatch() {
        if (isGameOver || levelCompleted) return
        paused = true
        isRunning = false
        handler.removeCallbacks(loopRunnable)
        stopBgm()
        invalidate()
    }

    fun resumeMatch() {
        if (isGameOver || levelCompleted) return
        waiting = false
        paused = false
        isRunning = true
        handler.removeCallbacks(loopRunnable)
        syncBgmState()
        playSpeciesEventSound("resume")
        notifyHud()
        handler.postDelayed(loopRunnable, frameDelayMs())
        invalidate()
    }

    fun stopLoop() {
        isRunning = false
        handler.removeCallbacks(loopRunnable)
        stopBgm()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            resetSpeciesState(startWaiting = waiting || !isRunning)
            invalidate()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stopLoop()
    }

    private fun resetSpeciesState(startWaiting: Boolean) {
        val sp = getCurrentSpecies()
        val w = if (width > 0) width.toFloat() else 600f
        val h = if (height > 0) height.toFloat() else 360f
        val pad = max(24f, sp.thick * 2f)

        val startX = (w * 0.28f).coerceIn(pad, w - pad)
        val startY = (h * 0.5f).coerceIn(pad, h - pad)

        dirX = 1f
        dirY = 0f
        targetDirX = 1f
        targetDirY = 0f

        snakeLen = 18
        eatenCount = 0
        score = 0
        normalFoodCount = 0
        wavePhase = 0f
        specialFoodPos = null
        trailPoints.clear()
        isGameOver = false
        levelCompleted = false
        waiting = startWaiting
        paused = startWaiting

        path = MutableList(max(80, snakeLen * 8)) { idx ->
            PointF((startX - idx * 3f).coerceAtLeast(pad * 0.5f), startY)
        }
        placeNormalFood(w, h)
        notifyHud()
    }

    private fun placeNormalFood(w: Float, h: Float) {
        val pad = max(28f, getCurrentSpecies().thick * 2.3f)
        val minX = pad
        val maxX = max(minX + 20f, w - pad)
        val minY = pad
        val maxY = max(minY + 20f, h - pad)
        foodPos = PointF(
            Random.nextFloat() * (maxX - minX) + minX,
            Random.nextFloat() * (maxY - minY) + minY
        )
    }

    private fun placeSpecialFood(w: Float, h: Float) {
        val pad = max(32f, getCurrentSpecies().thick * 2.5f)
        val minX = pad
        val maxX = max(minX + 20f, w - pad)
        val minY = pad
        val maxY = max(minY + 20f, h - pad)
        specialFoodPos = PointF(
            Random.nextFloat() * (maxX - minX) + minX,
            Random.nextFloat() * (maxY - minY) + minY
        )
    }

    private fun stepFrame() {
        if (width <= 0 || height <= 0) return
        val sp = getCurrentSpecies()
        val w = width.toFloat()
        val h = height.toFloat()

        val timeScale = frameDelayMs().toFloat() / 16f
        val activeSpd = getActiveSpeed() * timeScale

        val turnLerp = (0.22f * timeScale).coerceIn(0.18f, 0.45f)
        dirX += (targetDirX - dirX) * turnLerp
        dirY += (targetDirY - dirY) * turnLerp
        val norm = hypot(dirX, dirY).coerceAtLeast(0.001f)
        dirX /= norm
        dirY /= norm

        val head = path.first()
        val nextX = head.x + dirX * activeSpd
        val nextY = head.y + dirY * activeSpd
        wavePhase += (0.22f + getActiveSpeed() * 0.03f) * timeScale

        if (trailOn) {
            trailPoints.add(0, PointF(nextX, nextY))
            val maxTrail = if (batterySaverOn) 6 else 14
            while (trailPoints.size > maxTrail) {
                trailPoints.removeAt(trailPoints.lastIndex)
            }
        }

        val margin = max(8f, sp.thick * 0.85f)
        if (nextX < margin || nextX > w - margin || nextY < margin || nextY > h - margin) {
            isGameOver = true
            paused = true
            waiting = true
            stopLoop()
            playSpeciesEventSound("over")
            vibrate(85)
            onGameOver?.invoke(score, sp.id)
            return
        }

        path.add(0, PointF(nextX, nextY))
        val maxPathPts = minOf(2400, max(220, snakeLen * 10))
        while (path.size > maxPathPts) {
            path.removeAt(path.lastIndex)
        }

        val hitRadius = max(19f, sp.thick * 1.4f)

        specialFoodPos?.let { spFood ->
            if (hypot(nextX - spFood.x, nextY - spFood.y) <= hitRadius + 6f) {
                score += 1
                eatenCount += 1
                recordProgressIfHigher()
                snakeLen += 5
                normalFoodCount = 0
                specialFoodPos = null
                playSpeciesEventSound("special")
                vibrate(45)
                onCoinsEarned?.invoke(GameData.SPECIAL_COIN_EARN, true)
                checkGoalOrContinue(w, h, sp)
                notifyHud()
                return
            }
        }

        if (hypot(nextX - foodPos.x, nextY - foodPos.y) <= hitRadius) {
            score += 1
            eatenCount += 1
            recordProgressIfHigher()
            snakeLen += 3
            normalFoodCount += 1
            if (normalFoodCount % 10 == 0) {
                placeSpecialFood(w, h)
            }
            placeNormalFood(w, h)
            playSpeciesEventSound("eat")
            vibrate(20)
            onCoinsEarned?.invoke(GameData.FOOD_EARN, false)
            checkGoalOrContinue(w, h, sp)
        }

        notifyHud()
    }

    private fun checkGoalOrContinue(w: Float, h: Float, sp: Species) {
        if (eatenCount >= sp.goal) {
            levelCompleted = true
            paused = true
            stopLoop()
            playSpeciesEventSound("done")
            vibrate(60)
            val nextIdx = if (speciesIndex < realSnakeSpeciesList.lastIndex) speciesIndex + 1 else null
            onLevelCompleted?.invoke(sp.id, sp.name, nextIdx)
        } else if (foodPos.x <= 0f || foodPos.x >= w || foodPos.y <= 0f || foodPos.y >= h) {
            placeNormalFood(w, h)
        }
    }

    private fun notifyHud() {
        val sp = getCurrentSpecies()
        val bestProgress = maxOf(eatenCount, getSavedBestForCurrentSpecies())
        onHudChanged?.invoke(score, bestProgress, sp.goal, sp.id, sp.name, getActiveSpeed())
    }

    private fun habitatForSpecies(idx: Int, sp: Species): HabitatType {
        val lower = sp.name.lowercase(Locale.US)
        return when {
            lower.contains("sea") || lower.contains("water") || lower.contains("anaconda") || lower.contains("moccasin") ->
                HabitatType.WETLAND
            lower.contains("sand") || lower.contains("rattle") || lower.contains("horned") || lower.contains("sidewinder") || lower.contains("sahara") ->
                HabitatType.DESERT
            lower.contains("viper") || lower.contains("bushmaster") || lower.contains("rock") || lower.contains("mountain") ->
                HabitatType.ROCKY_HIGHLAND
            lower.contains("mamba") || lower.contains("krait") || lower.contains("night") || lower.contains("taipan") ->
                HabitatType.NOCTURNAL_SCRUB
            else -> when (idx % 5) {
                0 -> HabitatType.RAINFOREST
                1 -> HabitatType.DESERT
                2 -> HabitatType.WETLAND
                3 -> HabitatType.ROCKY_HIGHLAND
                else -> HabitatType.NOCTURNAL_SCRUB
            }
        }
    }

    private fun habitatPalette(habitat: HabitatType, sp: Species): Pair<Int, Int> = when (habitat) {
        HabitatType.RAINFOREST -> Color.parseColor("#182c1d") to Color.parseColor("#0c170f")
        HabitatType.DESERT -> Color.parseColor("#4a351d") to Color.parseColor("#26190c")
        HabitatType.WETLAND -> Color.parseColor("#132e33") to Color.parseColor("#08161a")
        HabitatType.ROCKY_HIGHLAND -> Color.parseColor("#2c2a29") to Color.parseColor("#151414")
        HabitatType.NOCTURNAL_SCRUB -> Color.parseColor("#151d2b") to Color.parseColor("#090d14")
    }

    private fun ensureHabitatShaders(w: Float, h: Float, idx: Int, habitat: HabitatType, sp: Species) {
        if (w != cachedBgW || h != cachedBgH || idx != cachedBgIdx) {
            val (topCol, botCol) = habitatPalette(habitat, sp)
            cachedBgShader = LinearGradient(0f, 0f, 0f, h, topCol, botCol, Shader.TileMode.CLAMP)
            cachedVignetteShader = RadialGradient(
                w * 0.5f,
                h * 0.5f,
                max(w, h) * 0.72f,
                Color.argb(6, 0, 0, 0),
                Color.argb(115, 0, 0, 0),
                Shader.TileMode.CLAMP
            )
            cachedBgW = w
            cachedBgH = h
            cachedBgIdx = idx
        }
    }

    private fun drawNaturalHabitat(canvas: Canvas, w: Float, h: Float, idx: Int, sp: Species) {
        val habitat = habitatForSpecies(idx, sp)
        ensureHabitatShaders(w, h, idx, habitat, sp)

        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL
        paint.shader = cachedBgShader
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        val tSec = (System.currentTimeMillis() % 600_000L) / 1000.0
        val tFloat = tSec.toFloat()
        val saver = batterySaverOn

        when (habitat) {
            HabitatType.RAINFOREST -> {
                // Damp leaf litter & root shadows
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(46, 48, 86, 46)
                for (i in 0 until 10) {
                    val lx = ((i * 83f + idx * 19f) % max(1f, w))
                    val ly = ((i * 59f + idx * 13f) % max(1f, h))
                    workRect.set(lx - 18f, ly - 5f, lx + 18f, ly + 5f)
                    canvas.drawOval(workRect, paint)
                }
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2f
                paint.color = Color.argb(38, 22, 42, 24)
                for (i in 0 until 4) {
                    val ry = h * (0.2f + i * 0.22f)
                    canvas.drawLine(0f, ry, w, ry + 6f, paint)
                }
            }
            HabitatType.DESERT -> {
                // Wind-blown sand ripples & dry stones
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1.6f
                paint.color = Color.argb(58, 214, 168, 108)
                val shift = if (saver) 0f else (sin(tSec * 0.7) * 10f).toFloat()
                for (i in 0 until 5) {
                    val y = h * (0.18f + i * 0.18f)
                    workPath.reset()
                    workPath.moveTo(-20f + shift, y)
                    workPath.quadTo(w * 0.5f + shift, y - 10f, w + 20f + shift, y)
                    canvas.drawPath(workPath, paint)
                }
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(52, 92, 62, 34)
                for (i in 0 until 7) {
                    val sx = ((i * 97f + idx * 23f) % max(1f, w))
                    val sy = ((i * 47f + idx * 17f) % max(1f, h))
                    canvas.drawCircle(sx, sy, 4f + (i % 3) * 2f, paint)
                }
            }
            HabitatType.WETLAND -> {
                // Muddy water ripples & mangrove root silhouettes
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1.6f
                paint.color = Color.argb(52, 118, 198, 190)
                val shift = if (saver) 0f else (cos(tSec * 1.1) * 12f).toFloat()
                for (i in 0 until 4) {
                    val y = h * (0.24f + i * 0.2f)
                    workPath.reset()
                    workPath.moveTo(0f, y)
                    workPath.quadTo(w * 0.5f + shift, y + 9f, w, y)
                    canvas.drawPath(workPath, paint)
                }
            }
            HabitatType.ROCKY_HIGHLAND -> {
                // Layered granite strata & rock crevices
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(54, 88, 84, 80)
                for (i in 0 until 4) {
                    val top = h * (0.16f + i * 0.22f)
                    canvas.drawRect(0f, top, w, top + 9f, paint)
                }
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1.5f
                paint.color = Color.argb(45, 22, 20, 20)
                for (i in 0 until 6) {
                    val x = ((i * 103f + idx * 29f) % max(1f, w))
                    canvas.drawLine(x, 0f, x + 26f, h * 0.45f, paint)
                }
            }
            HabitatType.NOCTURNAL_SCRUB -> {
                // Cool moonlit scrub & subtle drifting dust
                val moon = RadialGradient(
                    w * 0.82f, h * 0.2f, min(w, h) * 0.34f,
                    Color.argb(48, 180, 205, 240),
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP
                )
                paint.style = Paint.Style.FILL
                paint.shader = moon
                canvas.drawRect(0f, 0f, w, h, paint)
                paint.shader = null
                if (!saver) {
                    paint.color = Color.argb(48, 200, 220, 240)
                    for (i in 0 until 9) {
                        val x = (((i * 79f + tFloat * 8f) % (w + 10f)) + (w + 10f)) % (w + 10f) - 5f
                        val y = ((i * 43f + idx * 11f) % max(1f, h))
                        canvas.drawCircle(x, y, 2f, paint)
                    }
                }
            }
        }

        // Subtle vignette so real snake & coins stay high-contrast
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL
        paint.shader = cachedVignetteShader
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return

        val sp = getCurrentSpecies()
        val w = width.toFloat()
        val h = height.toFloat()

        drawNaturalHabitat(canvas, w, h, speciesIndex, sp)

        // Subtle terrain grid
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = Color.argb(18, 226, 232, 240)
        val gridStep = max(24f, min(w, h) / 8f)
        var gx = gridStep
        while (gx < w) {
            canvas.drawLine(gx, 0f, gx, h, paint)
            gx += gridStep
        }
        var gy = gridStep
        while (gy < h) {
            canvas.drawLine(0f, gy, w, gy, paint)
            gy += gridStep
        }

        // Natural border
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = sp.c1
        canvas.drawRect(1.5f, 1.5f, w - 1.5f, h - 1.5f, paint)

        if (trailOn && trailPoints.isNotEmpty()) {
            trailPoints.forEachIndexed { idx, pt ->
                paint.reset()
                paint.isAntiAlias = true
                paint.style = Paint.Style.FILL
                paint.color = sp.c2
                paint.alpha = max(18, 85 - idx * 6)
                canvas.drawCircle(pt.x, pt.y, max(2f, sp.thick * 0.2f), paint)
            }
        }

        // Normal food coin with high-contrast rim
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(65, 255, 255, 255)
        canvas.drawCircle(foodPos.x, foodPos.y, 14f, paint)
        paint.color = sp.eye
        canvas.drawCircle(foodPos.x, foodPos.y, 10.5f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = Color.WHITE
        canvas.drawCircle(foodPos.x, foodPos.y, 10.5f, paint)
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        canvas.drawCircle(foodPos.x - 3f, foodPos.y - 3f, 2.8f, paint)

        // Special power coin
        specialFoodPos?.let { spt ->
            paint.reset()
            paint.isAntiAlias = true
            paint.style = Paint.Style.FILL
            paint.color = Color.argb(75, 255, 220, 80)
            canvas.drawCircle(spt.x, spt.y, 19f, paint)
            paint.color = Color.parseColor("#ffcc00")
            canvas.drawCircle(spt.x, spt.y, 14f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2.4f
            paint.color = Color.WHITE
            canvas.drawCircle(spt.x, spt.y, 15.8f, paint)

            textPaint.color = Color.BLACK
            textPaint.textSize = 9.5f
            textPaint.isFakeBoldText = true
            canvas.drawText("SGS", spt.x, spt.y + 3.2f, textPaint)
        }

        drawRealSnake(
            canvas = canvas,
            sp = sp,
            path = path,
            snakeLen = snakeLen,
            wavePhase = wavePhase,
            tongueTickRef = tongueTickRef,
            dirX = dirX,
            dirY = dirY
        )

        val spdFormatted = String.format(Locale.US, "%.1f", getActiveSpeed())
        if (levelCompleted) {
            drawStatusBox(
                canvas = canvas,
                title = "${sp.name} GOAL ${sp.goal}/${sp.goal} DONE!",
                subtitle = if (speciesIndex < realSnakeSpeciesList.lastIndex) "GOAL DONE! UNLOCK NEXT WITH COINS" else "ALL 30 SNAKES DONE!",
                accent = Color.parseColor("#00ff88")
            )
        } else if (isGameOver) {
            drawStatusBox(
                canvas = canvas,
                title = "GAME OVER - ${sp.name}",
                subtitle = "SPD $spdFormatted | GOAL $eatenCount/${sp.goal} | OK TO RETRY",
                accent = Color.parseColor("#ff5555")
            )
        } else if (waiting) {
            drawStatusBox(
                canvas = canvas,
                title = "LV${sp.id}: ${sp.name}",
                subtitle = "SPD $spdFormatted | GOAL ${sp.goal} | PRESS OK",
                accent = sp.c2
            )
        } else if (paused) {
            drawStatusBox(
                canvas = canvas,
                title = "PAUSED - ${sp.name}",
                subtitle = "SPD $spdFormatted | GOAL $eatenCount/${sp.goal}",
                accent = Color.CYAN
            )
        }
    }

    private fun drawFittedText(canvas: Canvas, text: String, centerX: Float, y: Float, maxWidth: Float, baseSize: Float) {
        textPaint.textSize = baseSize
        while (textPaint.measureText(text) > maxWidth && textPaint.textSize > 8f) {
            textPaint.textSize -= 0.6f
        }
        canvas.drawText(text, centerX, y, textPaint)
    }

    private fun drawStatusBox(canvas: Canvas, title: String, subtitle: String, accent: Int) {
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(195, 5, 10, 20)
        val boxW = width * 0.90f
        val boxH = min(height * 0.56f, 118f)
        val left = (width - boxW) * 0.5f
        val top = (height - boxH) * 0.5f
        canvas.drawRoundRect(RectF(left, top, left + boxW, top + boxH), 14f, 14f, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = accent
        canvas.drawRoundRect(RectF(left, top, left + boxW, top + boxH), 14f, 14f, paint)

        val innerW = boxW - 24f
        textPaint.color = accent
        textPaint.isFakeBoldText = true
        drawFittedText(canvas, title, width * 0.5f, top + boxH * 0.41f, innerW, max(11.5f, min(width, height) * 0.072f))

        textPaint.color = Color.parseColor("#ffeb3b")
        drawFittedText(canvas, subtitle, width * 0.5f, top + boxH * 0.73f, innerW, max(9.5f, min(width, height) * 0.056f))
    }

    private fun syncBgmState() {
        val shouldPlay = soundOn && !batterySaverOn && isRunning && !paused && !waiting && !isGameOver && !levelCompleted
        if (!shouldPlay) {
            stopBgm()
            return
        }
        if (bgmActive && bgmSpeciesIdx == speciesIndex) return
        startBgmForSpecies(speciesIndex)
    }

    private fun startBgmForSpecies(idx: Int) {
        stopBgm()
        val safeIdx = idx.coerceIn(0, realSnakeSpeciesList.lastIndex)
        bgmSpeciesIdx = safeIdx
        bgmActive = true

        bgmThread = Thread {
            try {
                val sampleRate = 22050
                val minBuf = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                if (minBuf <= 0) return@Thread

                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(max(minBuf, 4096))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                bgmTrack = track
                track.play()

                val baseFreq = 130.81 * 2.0.pow((safeIdx % 12) / 12.0) * (1.0 + (safeIdx / 12) * 0.25)
                val stepSemitones = listOf(0, 2, 4, 7, 9, 12, 5, 11)
                val patternLen = 8
                val stepMs = (240 - (safeIdx * 4) % 90).coerceIn(145, 250)
                val stepSamples = ((sampleRate * stepMs) / 1000.0).toInt().coerceAtLeast(220)
                val buf = ShortArray(stepSamples)
                var step = 0

                while (bgmActive && soundOn && !batterySaverOn) {
                    val semi = stepSemitones[(step + safeIdx * 3) % stepSemitones.size] + ((safeIdx * 7 + step) % 5)
                    val noteFreq = (baseFreq * 2.0.pow(semi / 12.0)).coerceIn(95.0, 980.0)
                    val bassFreq = (noteFreq * 0.5).coerceIn(55.0, 320.0)
                    val waveMode = safeIdx % 4

                    for (i in 0 until stepSamples) {
                        val t = i.toDouble() / sampleRate.toDouble()
                        val env = sin(PI * (i.toDouble() / stepSamples.toDouble())).pow(0.65)
                        val phase = 2.0 * PI * noteFreq * t
                        val lead = when (waveMode) {
                            0 -> sin(phase) * 0.7 + sin(phase * 2.0) * 0.2
                            1 -> (2.0 * ((phase / (2.0 * PI)) % 1.0) - 1.0) * 0.35 + sin(phase) * 0.5
                            2 -> (1.0 - 4.0 * abs(((phase / (2.0 * PI)) % 1.0) - 0.5)) * 0.8
                            else -> sin(phase + sin(2.0 * PI * (noteFreq * 1.5) * t) * 1.1)
                        }
                        val bass = sin(2.0 * PI * bassFreq * t) * 0.35
                        val sample = (lead * 0.55 + bass * 0.45) * env * 0.085
                        buf[i] = (sample * Short.MAX_VALUE).toInt().toShort()
                    }

                    if (!bgmActive) break
                    try {
                        track.write(buf, 0, buf.size)
                    } catch (_: Exception) {
                        break
                    }
                    step = (step + 1) % (patternLen * 4)
                }
            } catch (_: Exception) {
            } finally {
                val t = bgmTrack
                bgmTrack = null
                if (t != null) {
                    try {
                        if (t.playState == AudioTrack.PLAYSTATE_PLAYING) t.stop()
                    } catch (_: Exception) {
                    }
                    try {
                        t.release()
                    } catch (_: Exception) {
                    }
                }
            }
        }.apply {
            isDaemon = true
            start()
        }
    }

    private fun stopBgm() {
        bgmActive = false
        bgmSpeciesIdx = -1
        try {
            bgmThread?.interrupt()
        } catch (_: Exception) {
        }
        bgmThread = null

        val track = bgmTrack
        bgmTrack = null
        if (track != null) {
            try {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.stop()
            } catch (_: Exception) {
            }
            try {
                track.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun buildFunnyLaughCoinNotes(idx: Int): List<Pair<Double, Int>> {
        val base = 360.0 + ((idx * 37) % 340)
        val pulses = 3 + (idx % 3)
        val notes = ArrayList<Pair<Double, Int>>(pulses + 1)
        for (p in 0 until pulses) {
            val hop = when ((idx + p) % 4) {
                0 -> 1.00
                1 -> 1.26
                2 -> 1.48
                else -> 1.12
            }
            val dur = (48 + ((idx * 11 + p * 17) % 36)).coerceIn(45, 95)
            notes.add((base * hop).coerceIn(220.0, 2200.0) to dur)
        }
        val tailFreq = (base * if (idx % 2 == 0) 1.62 else 0.85).coerceIn(190.0, 2400.0)
        notes.add(tailFreq to 75)
        return notes
    }

    private fun playSpeciesEventSound(event: String) {
        if (!soundOn || !soundBusy.compareAndSet(false, true)) return
        val sp = getCurrentSpecies()
        val idx = speciesIndex
        Thread {
            try {
                val sampleRate = 22050
                val speciesSemitone = (idx % 12) * 1.15 + (idx / 12) * 3.5
                val pitchMul = 2.0.pow(speciesSemitone / 12.0)

                val isFunnyCoin = event == "eat"
                val notes: List<Pair<Double, Int>> = when (event) {
                    "eat" -> buildFunnyLaughCoinNotes(idx)
                    "special" -> listOf(
                        (520.0 * pitchMul).coerceIn(220.0, 2100.0) to 70,
                        (780.0 * pitchMul).coerceIn(280.0, 2500.0) to 70,
                        (1040.0 * pitchMul).coerceIn(340.0, 2900.0) to 110
                    )
                    "done" -> listOf(
                        (440.0 * pitchMul).coerceIn(200.0, 2000.0) to 85,
                        (554.0 * pitchMul).coerceIn(240.0, 2300.0) to 85,
                        (659.0 * pitchMul).coerceIn(280.0, 2600.0) to 95,
                        (880.0 * pitchMul).coerceIn(350.0, 3000.0) to 140
                    )
                    "over" -> listOf(
                        (310.0 * pitchMul).coerceIn(150.0, 1400.0) to 130,
                        (195.0 * pitchMul).coerceIn(110.0, 950.0) to 210
                    )
                    "resume" -> listOf(
                        (360.0 * pitchMul).coerceIn(180.0, 1800.0) to 60,
                        (540.0 * pitchMul).coerceIn(240.0, 2300.0) to 70
                    )
                    else -> listOf(
                        (330.0 * pitchMul).coerceIn(170.0, 1700.0) to 70,
                        (495.0 * pitchMul).coerceIn(220.0, 2200.0) to 80
                    )
                }

                val rattleTailMs = if (sp.rattle && !isFunnyCoin) 140 else 0
                val totalMs = notes.sumOf { it.second } + rattleTailMs
                val totalSamples = ((sampleRate * totalMs) / 1000.0).toInt().coerceAtLeast(440)
                val pcm = ShortArray(totalSamples)
                var cursor = 0

                val waveformStyle = when {
                    isFunnyCoin -> "giggle"
                    sp.rattle -> "rattle"
                    sp.headType == "viper" -> "saw"
                    sp.headType == "cobra" -> "FM"
                    idx % 3 == 0 -> "triangle"
                    idx % 3 == 1 -> "square"
                    else -> "sine"
                }

                for ((noteIdx, pair) in notes.withIndex()) {
                    val (noteFreq, durMs) = pair
                    val segSamples = ((sampleRate * durMs) / 1000.0).toInt().coerceAtLeast(110)
                    for (i in 0 until segSamples) {
                        if (cursor + i >= pcm.size) break
                        val frac = i.toDouble() / segSamples.toDouble()
                        val t = i.toDouble() / sampleRate.toDouble()
                        val env = sin(PI * frac).coerceIn(0.0, 1.0)
                        val slideFreq = if (isFunnyCoin) {
                            noteFreq * (1.0 + 0.22 * sin(PI * frac) * (if ((idx + noteIdx) % 2 == 0) 1.0 else -0.7))
                        } else {
                            noteFreq
                        }
                        val phase = 2.0 * PI * slideFreq * t
                        val rawWave = when (waveformStyle) {
                            "giggle" -> {
                                val formant = sin(2.0 * PI * (noteFreq * 2.35) * t) * 0.45
                                val vibrato = sin(2.0 * PI * (16.0 + (idx % 9)) * t) * 0.85
                                sin(phase + vibrato) * 0.75 + formant
                            }
                            "rattle" -> {
                                val clickPhase = ((t * 42.0) % 1.0)
                                val clickEnv = if (clickPhase < 0.35) exp(-16.0 * (clickPhase / 0.35)) else 0.0
                                val noise = Random.nextDouble() * 2.0 - 1.0
                                (noise * 0.7 + sin(phase) * 0.3) * clickEnv
                            }
                            "saw" -> {
                                val f = (phase / (2.0 * PI)) % 1.0
                                2.0 * f - 1.0
                            }
                            "FM" -> {
                                val mod = sin(2.0 * PI * (noteFreq * 2.0) * t) * 2.2
                                sin(phase + mod)
                            }
                            "triangle" -> {
                                val f = (phase / (2.0 * PI)) % 1.0
                                1.0 - 4.0 * abs(f - 0.5)
                            }
                            "square" -> if (sin(phase) >= 0.0) 0.65 else -0.65
                            else -> sin(phase)
                        }
                        pcm[cursor + i] = (rawWave * env * 0.42 * Short.MAX_VALUE).toInt().toShort()
                    }
                    cursor += segSamples
                }

                if (rattleTailMs > 0) {
                    val tailSamples = ((sampleRate * rattleTailMs) / 1000.0).toInt()
                    for (i in 0 until tailSamples) {
                        if (cursor + i >= pcm.size) break
                        val t = i.toDouble() / sampleRate.toDouble()
                        val clickPhase = ((t * 44.0) % 1.0)
                        val clickEnv = if (clickPhase < 0.35) exp(-18.0 * (clickPhase / 0.35)) else 0.0
                        val fade = 1.0 - (i.toDouble() / tailSamples.toDouble())
                        val noise = Random.nextDouble() * 2.0 - 1.0
                        val shell = sin(2.0 * PI * 4100.0 * t) * 0.3
                        pcm[cursor + i] = ((noise * 0.7 + shell) * clickEnv * fade * 0.45 * Short.MAX_VALUE).toInt().toShort()
                    }
                }

                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep(totalMs.toLong() + 40L)
                track.stop()
                track.release()
            } catch (_: Exception) {
                try {
                    val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 75)
                    val toneType = if (event == "over") ToneGenerator.TONE_SUP_ERROR else ToneGenerator.TONE_PROP_BEEP
                    tg.startTone(toneType, 120)
                    handler.postDelayed({ tg.release() }, 160L)
                } catch (_: Exception) {
                }
            } finally {
                soundBusy.set(false)
            }
        }.start()
    }

    private fun vibrate(ms: Long) {
        if (!vibOn || batterySaverOn) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    v?.vibrate(ms)
                }
            }
        } catch (_: Exception) {
        }
    }
}
