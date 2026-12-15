package com.sadiastudio.snakechanger

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class GameView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    interface Listener {
        fun onScoreChanged(score: Int, best: Int)
        fun onCoinsChanged(coins: Int)
        fun onGameOver(finalScore: Int, isNewBest: Boolean)
        fun onFirstMove()
    }

    private var listener: Listener? = null
    fun setListener(l: Listener?) {
        listener = l
    }

    var realSnakeWorldMode: Boolean = false
        private set

    var cols = 10
        private set
    var rows = 20
        private set
    private var cellSize = 36f
    private var padX = 0f
    private var padY = 0f

    private var currentLevel = 1
    private var score = 0
    private var bestScore = 0
    private var coins = GameData.START_COINS

    var soundOn = true
    var vibrationOn = true
    var trailOn = true

    var foodIdx = 0
    var bodyIdx = 0
    var fullIdx = 0
    var headIdx = 0

    private val snake = ArrayList<Point>()
    private val trail = ArrayList<Point>()
    private var dirX = 1
    private var dirY = 0
    private var nextDirX = 1
    private var nextDirY = 0

    private var food = Point(6, 8)
    private var specialCoin: Point? = null
    private var specialCoinStepsLeft = 0
    private var foodCountForSpecial = 0

    private var isRunning = false
    private var isPaused = false
    private var isGameOver = false
    private var isDestroyed = false
    private var hasMovedOnce = false
    private var animPhase = 0f

    private val handler = Handler(Looper.getMainLooper())
    private var tickRunnable: Runnable? = null

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pathObj = Path()

    private var touchStartX = 0f
    private var touchStartY = 0f
    private var swipeTriggered = false

    private val vibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    init {
        textPaint.textAlign = Paint.Align.CENTER
    }

    fun setLevelBestScore(best: Int) {
        bestScore = max(0, best)
        listener?.onScoreChanged(score, bestScore)
    }

    fun configureSession(
        level: Int,
        realWorld: Boolean,
        coinsAmount: Int,
        bestForLevel: Int,
        sound: Boolean,
        vibration: Boolean,
        trail: Boolean,
        food: Int,
        body: Int,
        full: Int,
        head: Int
    ) {
        realSnakeWorldMode = realWorld
        cols = 10
        rows = if (realWorld) 26 else 20
        currentLevel = if (realWorld) level.coerceIn(1, GameData.realWorldSpecies.size)
        else level.coerceIn(1, GameData.levels.size)
        coins = max(0, coinsAmount)
        bestScore = max(0, bestForLevel)
        soundOn = sound
        vibrationOn = vibration
        trailOn = trail
        foodIdx = food
        bodyIdx = body
        fullIdx = full
        headIdx = head
        recomputeGridMetrics()
        resetGameState(keepRunning = true)
        invalidate()
    }

    fun updateVisualSettings(
        sound: Boolean,
        vibration: Boolean,
        trail: Boolean,
        food: Int,
        body: Int,
        full: Int,
        head: Int
    ) {
        soundOn = sound
        vibrationOn = vibration
        trailOn = trail
        foodIdx = food
        bodyIdx = body
        fullIdx = full
        headIdx = head
        invalidate()
    }

    fun syncCoins(newCoins: Int) {
        coins = max(0, newCoins)
        listener?.onCoinsChanged(coins)
    }

    fun startPlay() {
        if (isDestroyed) return
        if (isGameOver) {
            resetGameState(keepRunning = true)
        }
        isRunning = true
        isPaused = false
        scheduleNextTick()
        invalidate()
    }

    fun pauseGame() {
        isPaused = true
        removeTick()
        invalidate()
    }

    fun resumeGame() {
        if (isDestroyed || isGameOver) return
        isPaused = false
        isRunning = true
        scheduleNextTick()
        invalidate()
    }

    fun restartGame() {
        resetGameState(keepRunning = true)
        scheduleNextTick()
        invalidate()
    }

    fun stopLoopForMenu() {
        isPaused = true
        removeTick()
    }

    fun destroyView() {
        isDestroyed = true
        isRunning = false
        removeTick()
        handler.removeCallbacksAndMessages(null)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        recomputeGridMetrics()
        clampEntitiesToGrid()
    }

    private fun recomputeGridMetrics() {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val usableW = max(1f, w - 16f)
        val usableH = max(1f, h - 16f)
        cellSize = min(usableW / cols, usableH / rows)
        padX = (w - cellSize * cols) / 2f
        padY = (h - cellSize * rows) / 2f
    }

    private fun clampEntitiesToGrid() {
        for (p in snake) {
            p.x = p.x.coerceIn(0, cols - 1)
            p.y = p.y.coerceIn(0, rows - 1)
        }
        food.x = food.x.coerceIn(0, cols - 1)
        food.y = food.y.coerceIn(0, rows - 1)
        specialCoin?.let {
            it.x = it.x.coerceIn(0, cols - 1)
            it.y = it.y.coerceIn(0, rows - 1)
        }
    }

    private fun resetGameState(keepRunning: Boolean) {
        removeTick()
        score = 0
        isGameOver = false
        hasMovedOnce = false
        foodCountForSpecial = 0
        specialCoin = null
        specialCoinStepsLeft = 0
        trail.clear()
        snake.clear()

        val startX = (cols / 2).coerceIn(3, cols - 2)
        val startY = (rows / 2).coerceIn(2, rows - 2)
        dirX = 1
        dirY = 0
        nextDirX = 1
        nextDirY = 0

        snake.add(Point(startX, startY))
        snake.add(Point((startX - 1).coerceAtLeast(0), startY))
        snake.add(Point((startX - 2).coerceAtLeast(0), startY))

        spawnFood()
        isRunning = keepRunning
        isPaused = false
        listener?.onScoreChanged(score, bestScore)
        listener?.onCoinsChanged(coins)
    }

    fun setDirection(dx: Int, dy: Int) {
        if (isDestroyed || isGameOver) return
        if (dx == 0 && dy == 0) return
        if (snake.size > 1 && dx == -dirX && dy == -dirY) return
        nextDirX = dx
        nextDirY = dy

        if (!hasMovedOnce) {
            hasMovedOnce = true
            listener?.onFirstMove()
        }
        if (!isRunning || isPaused) {
            startPlay()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (isDestroyed) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchStartX = event.x
                touchStartY = event.y
                swipeTriggered = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!swipeTriggered) {
                    val dx = event.x - touchStartX
                    val dy = event.y - touchStartY
                    val threshold = cellSize * 0.65f
                    if (kotlin.math.abs(dx) > threshold || kotlin.math.abs(dy) > threshold) {
                        swipeTriggered = true
                        if (kotlin.math.abs(dx) > kotlin.math.abs(dy)) {
                            setDirection(if (dx > 0f) 1 else -1, 0)
                        } else {
                            setDirection(0, if (dy > 0f) 1 else -1)
                        }
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!swipeTriggered) {
                    val head = snake.firstOrNull()
                    if (head != null) {
                        val hx = padX + (head.x + 0.5f) * cellSize
                        val hy = padY + (head.y + 0.5f) * cellSize
                        val dx = event.x - hx
                        val dy = event.y - hy
                        if (kotlin.math.abs(dx) > kotlin.math.abs(dy)) {
                            setDirection(if (dx > 0f) 1 else -1, 0)
                        } else {
                            setDirection(0, if (dy > 0f) 1 else -1)
                        }
                    }
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun currentStepDelayMs(): Long {
        return if (realSnakeWorldMode) {
            val sp = GameData.safeRealSnakeSpecies(currentLevel)
            sp.speed.toLong().coerceIn(72L, 140L)
        } else {
            val cfg = GameData.safeLevel(currentLevel)
            max(75L, 165L - cfg.speedBonus.toLong() - (score / 150L) * 4L)
        }
    }

    private fun scheduleNextTick() {
        removeTick()
        if (isDestroyed || !isRunning || isPaused || isGameOver) return
        val r = Runnable {
            if (!isDestroyed && isRunning && !isPaused && !isGameOver) {
                stepGame()
                scheduleNextTick()
            }
        }
        tickRunnable = r
        handler.postDelayed(r, currentStepDelayMs())
    }

    private fun removeTick() {
        tickRunnable?.let { handler.removeCallbacks(it) }
        tickRunnable = null
    }

    private fun stepGame() {
        if (snake.isEmpty()) return
        animPhase += 0.35f

        dirX = nextDirX
        dirY = nextDirY

        val head = snake.first()
        var nx = head.x + dirX
        var ny = head.y + dirY

        if (realSnakeWorldMode) {
            // Nokia-style wrap-around walls: no wall death
            if (nx < 0) nx = cols - 1 else if (nx >= cols) nx = 0
            if (ny < 0) ny = rows - 1 else if (ny >= rows) ny = 0
        } else {
            if (nx < 0 || nx >= cols || ny < 0 || ny >= rows) {
                triggerGameOver()
                return
            }
        }

        val willEatFood = (nx == food.x && ny == food.y)
        val willEatSpecial = (specialCoin != null && nx == specialCoin!!.x && ny == specialCoin!!.y)

        val checkLimit = if (willEatFood || willEatSpecial) snake.size else snake.size - 1
        for (i in 0 until checkLimit) {
            if (snake[i].x == nx && snake[i].y == ny) {
                triggerGameOver()
                return
            }
        }

        val prevTail = Point(snake.last().x, snake.last().y)
        snake.add(0, Point(nx, ny))
        if (!willEatFood && !willEatSpecial) {
            snake.removeAt(snake.lastIndex)
        }

        if (trailOn) {
            trail.add(0, prevTail)
            if (trail.size > 14) {
                trail.removeAt(trail.lastIndex)
            }
        } else {
            trail.clear()
        }

        if (specialCoin != null) {
            specialCoinStepsLeft--
            if (specialCoinStepsLeft <= 0) {
                specialCoin = null
            }
        }

        if (willEatFood) {
            score += GameData.FOOD_EARN
            coins += GameData.FOOD_EARN
            foodCountForSpecial++
            if (realSnakeWorldMode) {
                playRealSpeciesEatSound(GameData.safeRealSnakeSpecies(currentLevel))
            } else {
                playTone(680.0, 75, "sine")
            }
            vibrateShort(25)

            if (foodCountForSpecial >= 4 && specialCoin == null) {
                foodCountForSpecial = 0
                spawnSpecialCoin()
            }
            spawnFood()
            notifyProgress()
        }

        if (willEatSpecial) {
            specialCoin = null
            specialCoinStepsLeft = 0
            score += GameData.SPECIAL_COIN_EARN
            coins += GameData.SPECIAL_COIN_EARN
            if (realSnakeWorldMode) {
                playRealSpeciesPowerSound(GameData.safeRealSnakeSpecies(currentLevel))
            } else {
                playTone(980.0, 110, "triangle")
            }
            vibrateShort(45)
            notifyProgress()
        }

        invalidate()
    }

    private fun notifyProgress() {
        val isNewBest = score > bestScore
        if (isNewBest) {
            bestScore = score
        }
        listener?.onScoreChanged(score, bestScore)
        listener?.onCoinsChanged(coins)
    }

    private fun triggerGameOver() {
        isGameOver = true
        isRunning = false
        removeTick()
        playTone(190.0, 180, "sawtooth")
        vibrateShort(90)
        val isNewBest = score > bestScore
        if (isNewBest) {
            bestScore = score
        }
        listener?.onScoreChanged(score, bestScore)
        listener?.onGameOver(score, isNewBest)
        invalidate()
    }

    private fun spawnFood() {
        val occupied = HashSet<Long>()
        for (p in snake) occupied.add(packCell(p.x, p.y))
        specialCoin?.let { occupied.add(packCell(it.x, it.y)) }

        val free = ArrayList<Point>()
        for (x in 0 until cols) {
            for (y in 0 until rows) {
                if (!occupied.contains(packCell(x, y))) {
                    free.add(Point(x, y))
                }
            }
        }
        if (free.isNotEmpty()) {
            val pick = free[Random.nextInt(free.size)]
            food = Point(pick.x, pick.y)
        }
    }

    private fun spawnSpecialCoin() {
        val occupied = HashSet<Long>()
        for (p in snake) occupied.add(packCell(p.x, p.y))
        occupied.add(packCell(food.x, food.y))

        val free = ArrayList<Point>()
        for (x in 0 until cols) {
            for (y in 0 until rows) {
                if (!occupied.contains(packCell(x, y))) {
                    free.add(Point(x, y))
                }
            }
        }
        if (free.isNotEmpty()) {
            val pick = free[Random.nextInt(free.size)]
            specialCoin = Point(pick.x, pick.y)
            specialCoinStepsLeft = 55
        }
    }

    private fun packCell(x: Int, y: Int): Long = (x.toLong() shl 32) or (y.toLong() and 0xffffffffL)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return

        if (realSnakeWorldMode) {
            drawRealSnakeWorld(canvas)
        } else {
            drawClassicWorld(canvas)
        }
    }

    // ==================== LEGACY 15-LEVEL SYSTEM (UNTOUCHED) ====================
    private fun drawClassicWorld(canvas: Canvas) {
        val cfg = GameData.safeLevel(currentLevel)
        canvas.drawColor(Color.parseColor(cfg.bgHex))

        val left = padX
        val top = padY
        val right = padX + cols * cellSize
        val bottom = padY + rows * cellSize

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = max(2f, cellSize * 0.06f)
        paint.color = Color.parseColor(cfg.trailHex)
        canvas.drawRect(left, top, right, bottom, paint)

        paint.strokeWidth = 1f
        paint.color = Color.argb(28, 255, 255, 255)
        for (c in 0..cols) {
            val x = left + c * cellSize
            canvas.drawLine(x, top, x, bottom, paint)
        }
        for (r in 0..rows) {
            val y = top + r * cellSize
            canvas.drawLine(left, y, right, y, paint)
        }

        if (trailOn) {
            val fullCfg = GameData.safeFull(fullIdx)
            paint.style = Paint.Style.FILL
            for (i in trail.indices) {
                val tp = trail[i]
                val cx = left + (tp.x + 0.5f) * cellSize
                val cy = top + (tp.y + 0.5f) * cellSize
                val alpha = max(35, 170 - i * 11)
                paint.color = Color.parseColor(fullCfg.dotHex)
                paint.alpha = alpha
                canvas.drawCircle(cx, cy, cellSize * 0.16f, paint)
            }
            paint.alpha = 255
        }

        drawClassicFood(canvas, left + (food.x + 0.5f) * cellSize, top + (food.y + 0.5f) * cellSize)

        specialCoin?.let { sc ->
            val scx = left + (sc.x + 0.5f) * cellSize
            val scy = top + (sc.y + 0.5f) * cellSize
            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor("#ffbe0b")
            canvas.drawCircle(scx, scy, cellSize * 0.36f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f
            paint.color = Color.WHITE
            canvas.drawCircle(scx, scy, cellSize * 0.36f, paint)
            textPaint.color = Color.BLACK
            textPaint.textSize = cellSize * 0.32f
            textPaint.isFakeBoldText = true
            canvas.drawText("SGS", scx, scy + cellSize * 0.11f, textPaint)
        }

        val bodyCfg = GameData.safeBody(bodyIdx)
        val headCfg = GameData.safeHead(headIdx)
        for (i in snake.indices.reversed()) {
            val seg = snake[i]
            val cx = left + (seg.x + 0.5f) * cellSize
            val cy = top + (seg.y + 0.5f) * cellSize

            if (i == 0) {
                paint.style = Paint.Style.FILL
                paint.color = Color.parseColor(headCfg.colorHex)
                canvas.drawCircle(cx, cy, cellSize * 0.44f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2f
                paint.color = Color.WHITE
                canvas.drawCircle(cx, cy, cellSize * 0.44f, paint)

                textPaint.color = Color.WHITE
                textPaint.textSize = if (headCfg.emoji == "SGS") cellSize * 0.28f else cellSize * 0.48f
                textPaint.isFakeBoldText = true
                canvas.drawText(headCfg.emoji, cx, cy + cellSize * 0.14f, textPaint)
            } else {
                paint.style = Paint.Style.FILL
                paint.color = Color.parseColor(bodyCfg.colorHex)
                canvas.drawCircle(cx, cy, cellSize * 0.38f, paint)
            }
        }
    }

    private fun drawClassicFood(canvas: Canvas, cx: Float, cy: Float) {
        val fCfg = GameData.safeFood(foodIdx)
        val r = cellSize * 0.34f
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor(fCfg.colorHex)
        when (fCfg.shape) {
            "square" -> canvas.drawRect(cx - r, cy - r, cx + r, cy + r, paint)
            "triangle" -> {
                pathObj.reset()
                pathObj.moveTo(cx, cy - r * 1.1f)
                pathObj.lineTo(cx + r, cy + r * 0.9f)
                pathObj.lineTo(cx - r, cy + r * 0.9f)
                pathObj.close()
                canvas.drawPath(pathObj, paint)
            }
            "diamond" -> {
                pathObj.reset()
                pathObj.moveTo(cx, cy - r * 1.15f)
                pathObj.lineTo(cx + r, cy)
                pathObj.lineTo(cx, cy + r * 1.15f)
                pathObj.lineTo(cx - r, cy)
                pathObj.close()
                canvas.drawPath(pathObj, paint)
            }
            else -> canvas.drawCircle(cx, cy, r, paint)
        }
    }

    // ==================== DEDICATED REAL SNAKE WORLD RENDERER ====================
    private fun drawRealSnakeWorld(canvas: Canvas) {
        val sp = GameData.safeRealSnakeSpecies(currentLevel)
        canvas.drawColor(Color.parseColor(sp.arenaBgHex))

        val left = padX
        val top = padY
        val right = padX + cols * cellSize
        val bottom = padY + rows * cellSize

        // Subtle arena grid
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = Color.parseColor(sp.arenaGridHex)
        paint.alpha = 110
        for (c in 0..cols) {
            val x = left + c * cellSize
            canvas.drawLine(x, top, x, bottom, paint)
        }
        for (r in 0..rows) {
            val y = top + r * cellSize
            canvas.drawLine(left, y, right, y, paint)
        }
        paint.alpha = 255

        // Level-matched border (wrap-around portal style)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = max(3f, cellSize * 0.09f)
        paint.color = Color.parseColor(sp.borderHex)
        canvas.drawRect(left, top, right, bottom, paint)

        // Trail
        if (trailOn) {
            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor(sp.trailHex)
            for (i in trail.indices) {
                val tp = trail[i]
                val cx = left + (tp.x + 0.5f) * cellSize
                val cy = top + (tp.y + 0.5f) * cellSize
                paint.alpha = max(30, 150 - i * 10)
                canvas.drawCircle(cx, cy, cellSize * 0.14f, paint)
            }
            paint.alpha = 255
        }

        // Level-matched Food Coin
        val fcx = left + (food.x + 0.5f) * cellSize
        val fcy = top + (food.y + 0.5f) * cellSize
        val pulse = 1f + 0.12f * sin(animPhase * 0.8f)
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor(sp.foodHex)
        canvas.drawCircle(fcx, fcy, cellSize * 0.35f * pulse, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = Color.WHITE
        canvas.drawCircle(fcx, fcy, cellSize * 0.35f * pulse, paint)
        textPaint.color = Color.BLACK
        textPaint.textSize = cellSize * 0.30f
        textPaint.isFakeBoldText = true
        canvas.drawText("$", fcx, fcy + cellSize * 0.10f, textPaint)

        // Level-matched Power (SGS) Coin
        specialCoin?.let { sc ->
            val scx = left + (sc.x + 0.5f) * cellSize
            val scy = top + (sc.y + 0.5f) * cellSize
            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor(sp.powerHex)
            canvas.drawCircle(scx, scy, cellSize * 0.40f * pulse, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2.5f
            paint.color = Color.WHITE
            canvas.drawCircle(scx, scy, cellSize * 0.40f * pulse, paint)
            textPaint.color = Color.BLACK
            textPaint.textSize = cellSize * 0.28f
            textPaint.isFakeBoldText = true
            canvas.drawText("SGS", scx, scy + cellSize * 0.10f, textPaint)
        }

        if (snake.isEmpty()) return

        val baseThick = (sp.thickDp * resources.displayMetrics.density).coerceAtMost(cellSize * 0.48f)

        // Draw from Tail to Neck with natural slither wave
        for (i in snake.indices.reversed()) {
            if (i == 0) continue
            val seg = snake[i]
            val prev = snake[i - 1]
            val ang = atan2Wrap(seg.y - prev.y, seg.x - prev.x)
            val wave = sin(animPhase - i * 0.65f) * (cellSize * 0.07f)

            val cx = left + (seg.x + 0.5f) * cellSize - sin(ang) * wave
            val cy = top + (seg.y + 0.5f) * cellSize + cos(ang) * wave

            val ratio = 1f - (i.toFloat() / max(1, snake.size).toFloat())
            var rad = baseThick * (0.30f + 0.70f * ratio)
            if (sp.headType == "cobra" && i in 1..3) {
                rad *= 1.32f
            }

            canvas.save()
            canvas.translate(cx, cy)
            canvas.rotate((ang * 180.0 / PI).toFloat())

            if (sp.tailType == "rattle" && i >= snake.size - 2) {
                val vib = (if (i % 2 == 0) 1f else -1f) * sin(animPhase * 4f) * 2.5f
                paint.style = Paint.Style.FILL
                paint.color = Color.parseColor("#fde047")
                canvas.drawOval(-rad * 0.6f, -rad * 0.45f + vib, rad * 0.6f, rad * 0.45f + vib, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1.5f
                paint.color = Color.parseColor("#78350f")
                canvas.drawOval(-rad * 0.6f, -rad * 0.45f + vib, rad * 0.6f, rad * 0.45f + vib, paint)
                canvas.restore()
                continue
            }

            var segCol = if (i % 2 == 0) sp.snakeC1Hex else sp.snakeC2Hex
            if (sp.pattern == "coral") {
                val m = i % 4
                segCol = when (m) {
                    0, 1 -> sp.snakeC1Hex
                    2 -> sp.snakeC2Hex
                    else -> sp.spotHex
                }
            } else if (sp.pattern == "band" && i % 3 == 0) {
                segCol = sp.spotHex
            }

            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor(segCol)
            canvas.drawCircle(0f, 0f, rad, paint)

            if (i % 2 == 0 && i < snake.size - 1) {
                paint.color = Color.parseColor(sp.spotHex)
                when (sp.pattern) {
                    "diamond", "zigzag" -> {
                        pathObj.reset()
                        pathObj.moveTo(rad * 0.55f, 0f)
                        pathObj.lineTo(0f, rad * 0.55f)
                        pathObj.lineTo(-rad * 0.55f, 0f)
                        pathObj.lineTo(0f, -rad * 0.55f)
                        pathObj.close()
                        canvas.drawPath(pathObj, paint)
                    }
                    "blotch" -> {
                        canvas.drawOval(-rad * 0.5f, -rad * 0.35f, rad * 0.5f, rad * 0.35f, paint)
                    }
                    "stripe" -> {
                        canvas.drawRect(-rad * 0.55f, -1.8f, rad * 0.55f, 1.8f, paint)
                    }
                }
            }
            canvas.restore()
        }

        // Draw Authentic Head
        val hSeg = snake.first()
        val hcx = left + (hSeg.x + 0.5f) * cellSize
        val hcy = top + (hSeg.y + 0.5f) * cellSize
        val headAng = kotlin.math.atan2(dirY.toDouble(), dirX.toDouble()).toFloat()

        canvas.save()
        canvas.translate(hcx, hcy)
        canvas.rotate((headAng * 180.0 / PI).toFloat())

        // Forked tongue flick
        if (sin(animPhase * 0.6f) > 0.2f) {
            val tLen = baseThick * 0.95f
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f
            paint.color = Color.parseColor("#f43f5e")
            canvas.drawLine(baseThick * 0.8f, 0f, baseThick * 0.8f + tLen, 0f, paint)
            canvas.drawLine(baseThick * 0.8f + tLen, 0f, baseThick * 0.8f + tLen + 4f, -3.5f, paint)
            canvas.drawLine(baseThick * 0.8f + tLen, 0f, baseThick * 0.8f + tLen + 4f, 3.5f, paint)
        }

        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor(sp.snakeC2Hex)
        if (sp.headType == "viper") {
            pathObj.reset()
            pathObj.moveTo(baseThick * 1.15f, 0f)
            pathObj.lineTo(-baseThick * 0.8f, -baseThick * 1.15f)
            pathObj.lineTo(-baseThick * 0.55f, 0f)
            pathObj.lineTo(-baseThick * 0.8f, baseThick * 1.15f)
            pathObj.close()
            canvas.drawPath(pathObj, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f
            paint.color = Color.parseColor(sp.spotHex)
            canvas.drawPath(pathObj, paint)
        } else {
            canvas.drawOval(-baseThick * 0.9f, -baseThick * 0.92f, baseThick * 1.1f, baseThick * 0.92f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f
            paint.color = Color.parseColor(sp.spotHex)
            canvas.drawOval(-baseThick * 0.9f, -baseThick * 0.92f, baseThick * 1.1f, baseThick * 0.92f, paint)
        }

        // Eyes with slit pupils
        val eyeY = baseThick * 0.45f
        val eyeX = baseThick * 0.25f
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor(sp.eyeHex)
        canvas.drawCircle(eyeX, -eyeY, 3.2f, paint)
        canvas.drawCircle(eyeX, eyeY, 3.2f, paint)

        paint.color = Color.BLACK
        canvas.drawRect(eyeX - 0.8f, -eyeY - 2.3f, eyeX + 0.8f, -eyeY + 2.3f, paint)
        canvas.drawRect(eyeX - 0.8f, eyeY - 2.3f, eyeX + 0.8f, eyeY + 2.3f, paint)

        canvas.restore()
    }

    private fun atan2Wrap(dy: Int, dx: Int): Double {
        val adjDx = when {
            dx > 1 -> dx - cols
            dx < -1 -> dx + cols
            else -> dx
        }
        val adjDy = when {
            dy > 1 -> dy - rows
            dy < -1 -> dy + rows
            else -> dy
        }
        return kotlin.math.atan2(adjDy.toDouble(), adjDx.toDouble())
    }

    private fun playRealSpeciesEatSound(sp: RealSnakeSpeciesCfg) {
        playTone(sp.soundFreq, 80, sp.soundWave)
        handler.postDelayed({
            if (!isDestroyed) playTone(sp.soundFreq * 1.25, 75, sp.soundWave)
        }, 65)
        if (sp.hasRattle) {
            handler.postDelayed({
                if (!isDestroyed) playTone(1450.0, 45, "square")
            }, 130)
        }
    }

    private fun playRealSpeciesPowerSound(sp: RealSnakeSpeciesCfg) {
        playTone(sp.soundFreq * 1.5, 110, "sine")
    }

    private fun playTone(freq: Double, durationMs: Int, wave: String) {
        if (!soundOn || isDestroyed) return
        Thread {
            try {
                val sampleRate = 22050
                val count = max(1, (sampleRate * durationMs) / 1000)
                val pcm = ShortArray(count)
                for (i in 0 until count) {
                    val t = i.toDouble() / sampleRate.toDouble()
                    val phase = 2.0 * PI * freq * t
                    val raw = when (wave) {
                        "square" -> if (sin(phase) >= 0.0) 1.0 else -1.0
                        "triangle" -> 2.0 / PI * kotlin.math.asin(sin(phase))
                        "sawtooth" -> 2.0 * ((freq * t) - kotlin.math.floor(0.5 + freq * t))
                        else -> sin(phase)
                    }
                    val env = 1.0 - (i.toDouble() / count.toDouble())
                    pcm[i] = (raw * env * Short.MAX_VALUE * 0.25).toInt().toShort()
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
                Thread.sleep((durationMs + 25).toLong())
                track.release()
            } catch (_: Throwable) {
            }
        }.start()
    }

    private fun vibrateShort(ms: Long) {
        if (!vibrationOn || isDestroyed) return
        try {
            val v = vibrator ?: return
            if (!v.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(ms)
            }
        } catch (_: Throwable) {
        }
    }
}
