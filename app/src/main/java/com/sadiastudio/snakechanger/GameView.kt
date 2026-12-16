package com.sadiastudio.snakechanger

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.media.AudioAttributes
import android.media.AudioFormat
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
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class RealSnakeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    enum class Direction { UP, DOWN, LEFT, RIGHT }

    private data class PathPt(var x: Float, var y: Float)
    private data class FoodNode(var x: Float, var y: Float, val isSpecial: Boolean)

    private val handler = Handler(Looper.getMainLooper())
    private var isRunning = false
    private var paused = false
    private var waiting = true
    private var isGameOver = false

    private var species: RealSnakeSpecies = GameData.safeRealSnake(1)
    private var score: Int = 0
    private var normalCount: Int = 0

    private var headX: Float = 200f
    private var headY: Float = 200f
    private var angle: Float = 0f
    private var targetAngle: Float = 0f
    private var segCount: Int = 18
    private var path: MutableList<PathPt> = mutableListOf()
    private var food: FoodNode = FoodNode(360f, 200f, isSpecial = false)
    private var specialFood: FoodNode? = null

    private var soundOn: Boolean = true
    private var vibOn: Boolean = true
    private var tickCounter: Int = 0

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }

    var onHudChanged: ((score: Int, levelId: Int, speciesName: String) -> Unit)? = null
    var onCoinsEarned: ((amount: Int, isSpecial: Boolean) -> Unit)? = null
    var onGameOver: ((finalScore: Int, levelId: Int) -> Unit)? = null

    private val frameRunnable = object : Runnable {
        override fun run() {
            if (isRunning && !paused && !waiting && !isGameOver) {
                stepFrame()
                invalidate()
                if (isRunning && !paused && !waiting && !isGameOver) {
                    handler.postDelayed(this, 16L)
                }
            }
        }
    }

    fun configureSettings(sound: Boolean, vib: Boolean) {
        soundOn = sound
        vibOn = vib
    }

    fun setSpeciesLevel(levelId: Int, autoBegin: Boolean = false) {
        species = GameData.safeRealSnake(levelId)
        startNewMatch(autoBegin)
    }

    fun getCurrentScore(): Int = score
    fun getCurrentLevelId(): Int = species.id
    fun getCurrentSpecies(): RealSnakeSpecies = species

    fun startNewMatch(autoBegin: Boolean = false) {
        stopLoop()
        resetArenaState(startWaiting = !autoBegin)
        if (autoBegin) {
            waiting = false
            paused = false
            isGameOver = false
            isRunning = true
            playSpeciesTone(species.baseToneFreq, 80, isSpecial = false)
            handler.postDelayed(frameRunnable, 16L)
        }
        notifyHud()
        invalidate()
    }

    fun steer(newDir: Direction) {
        val desired = when (newDir) {
            Direction.RIGHT -> 0f
            Direction.DOWN -> (PI / 2.0).toFloat()
            Direction.LEFT -> PI.toFloat()
            Direction.UP -> (-PI / 2.0).toFloat()
        }
        val diff = normalizeAngle(desired - angle)
        if (kotlin.math.abs(diff) < (PI * 0.85).toFloat()) {
            targetAngle = angle + diff
        }
        invalidate()
    }

    fun togglePauseMatch() {
        if (isGameOver) {
            startNewMatch(autoBegin = true)
            return
        }
        if (waiting || paused) {
            resumeMatch()
        } else {
            pauseMatch()
        }
    }

    fun pauseMatch() {
        if (isGameOver) return
        paused = true
        isRunning = false
        handler.removeCallbacks(frameRunnable)
        invalidate()
    }

    fun resumeMatch() {
        if (isGameOver) return
        waiting = false
        paused = false
        isRunning = true
        handler.removeCallbacks(frameRunnable)
        playSpeciesTone(species.baseToneFreq + 110, 70, isSpecial = false)
        notifyHud()
        handler.postDelayed(frameRunnable, 16L)
        invalidate()
    }

    fun stopLoop() {
        isRunning = false
        handler.removeCallbacks(frameRunnable)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stopLoop()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0 && path.isEmpty()) {
            resetArenaState(startWaiting = waiting)
        }
    }

    private fun resetArenaState(startWaiting: Boolean) {
        val w = max(240f, width.toFloat())
        val h = max(240f, height.toFloat())
        headX = w * 0.35f
        headY = h * 0.5f
        angle = 0f
        targetAngle = 0f
        segCount = 18
        score = 0
        normalCount = 0
        specialFood = null
        isGameOver = false
        waiting = startWaiting
        paused = startWaiting
        tickCounter = 0

        path = MutableList(360) { idx ->
            PathPt(headX - idx * 3.5f, headY)
        }
        spawnFood(isSpecial = false)
        notifyHud()
    }

    private fun spawnFood(isSpecial: Boolean) {
        val w = max(220f, width.toFloat())
        val h = max(220f, height.toFloat())
        val margin = max(28f, species.thick * 2.2f)
        val fx = Random.nextFloat() * max(40f, w - margin * 2f) + margin
        val fy = Random.nextFloat() * max(40f, h - margin * 2f) + margin
        if (isSpecial) {
            specialFood = FoodNode(fx, fy, isSpecial = true)
        } else {
            food = FoodNode(fx, fy, isSpecial = false)
        }
    }

    private fun stepFrame() {
        val w = max(220f, width.toFloat())
        val h = max(220f, height.toFloat())
        tickCounter++

        val diff = normalizeAngle(targetAngle - angle)
        angle += diff * 0.16f

        val stepSpeed = species.speed * 1.15f
        headX += cos(angle.toDouble()).toFloat() * stepSpeed
        headY += sin(angle.toDouble()).toFloat() * stepSpeed

        if (headX < 0f) headX += w
        if (headX > w) headX -= w
        if (headY < 0f) headY += h
        if (headY > h) headY -= h

        path.add(0, PathPt(headX, headY))
        if (path.size > 520) {
            path.removeAt(path.lastIndex)
        }

        if (species.rattleSound && tickCounter % 26 == 0) {
            playRattlePulse()
        }

        val eatRadius = max(22f, species.thick * 1.45f)
        spCheck@ {
            val sp = specialFood ?: return@spCheck
            if (hypot((headX - sp.x).toDouble(), (headY - sp.y).toDouble()) <= eatRadius) {
                score += 1
                segCount = min(56, segCount + 2)
                specialFood = null
                normalCount = 0
                playSpeciesTone(species.specialToneFreq, 150, isSpecial = true)
                vibrate(45)
                onCoinsEarned?.invoke(GameData.SPECIAL_COIN_EARN, true)
                notifyHud()
            }
        }

        if (hypot((headX - food.x).toDouble(), (headY - food.y).toDouble()) <= eatRadius) {
            score += 1
            segCount = min(56, segCount + 1)
            normalCount += 1
            if (normalCount % 8 == 0 && specialFood == null) {
                spawnFood(isSpecial = true)
            }
            spawnFood(isSpecial = false)
            playSpeciesTone(species.baseToneFreq, 90, isSpecial = false)
            vibrate(20)
            onCoinsEarned?.invoke(GameData.FOOD_EARN, false)
            notifyHud()
        }
    }

    private fun normalizeAngle(a: Float): Float {
        var res = a
        while (res > PI) res -= (2.0 * PI).toFloat()
        while (res < -PI) res += (2.0 * PI).toFloat()
        return res
    }

    private fun notifyHud() {
        onHudChanged?.invoke(score, species.id, species.name)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return

        val w = width.toFloat()
        val h = height.toFloat()
        val bg1 = parseColorSafe(species.bg1, Color.parseColor("#101810"))
        val bg2 = parseColorSafe(species.bg2, Color.BLACK)

        paint.reset()
        paint.isAntiAlias = true
        paint.shader = LinearGradient(0f, 0f, 0f, h, bg1, bg2, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        // Subtle terrain rings in large arena
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f
        paint.color = parseColorSafe(species.controlBorderHex, Color.GREEN)
        paint.alpha = 32
        val stepGrid = max(44f, min(w, h) / 7f)
        var gx = stepGrid
        while (gx < w) {
            canvas.drawLine(gx, 0f, gx, h, paint)
            gx += stepGrid
        }
        var gy = stepGrid
        while (gy < h) {
            canvas.drawLine(0f, gy, w, gy, paint)
            gy += stepGrid
        }

        // Arena border tinted to species color
        paint.alpha = 220
        paint.strokeWidth = 4f
        canvas.drawRect(2f, 2f, w - 2f, h - 2f, paint)

        // Draw species-colored food & special coin
        drawFoodItem(canvas, food.x, food.y, max(9f, species.thick * 0.65f), parseColorSafe(species.foodHex, Color.YELLOW), isSpecial = false)
        specialFood?.let { sp ->
            drawFoodItem(canvas, sp.x, sp.y, max(12f, species.thick * 0.85f), parseColorSafe(species.specialHex, Color.CYAN), isSpecial = true)
        }

        if (path.isNotEmpty()) {
            drawRealisticSnake(canvas)
        }

        if (isGameOver) {
            drawOverlay(canvas, "${species.name} OVER", "SCORE: $score | PRESS OK TO RETRY")
        } else if (waiting) {
            drawOverlay(canvas, "LV ${species.id}: ${species.name}", "PRESS OK OR PLAY TO START")
        } else if (paused) {
            drawOverlay(canvas, "PAUSED - ${species.name}", "PRESS OK TO RESUME")
        }
    }

    private fun drawFoodItem(canvas: Canvas, x: Float, y: Float, r: Float, color: Int, isSpecial: Boolean) {
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(x, y, max(4f, r * 1.3f), Color.WHITE, color, Shader.TileMode.CLAMP)
        canvas.drawCircle(x, y, r, paint)
        paint.shader = null

        if (isSpecial) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2.5f
            paint.color = Color.WHITE
            canvas.drawCircle(x, y, r * 1.25f, paint)

            textPaint.color = Color.BLACK
            textPaint.textSize = max(8f, r * 0.72f)
            textPaint.isFakeBoldText = true
            canvas.drawText("SGS", x, y + textPaint.textSize * 0.35f, textPaint)
        }
    }

    private fun drawRealisticSnake(canvas: Canvas) {
        val c1 = parseColorSafe(species.c1, Color.GREEN)
        val c2 = parseColorSafe(species.c2, Color.DKGRAY)
        val spotColor = parseColorSafe(species.spot, Color.YELLOW)
        val eyeColor = parseColorSafe(species.eye, Color.YELLOW)

        val segSpacing = max(3.2f, species.thick * 0.34f)
        val sampledPts = mutableListOf<PathPt>()
        var accum = 0f
        var prev = path.first()
        sampledPts.add(PathPt(prev.x, prev.y))

        for (i in 1 until path.size) {
            val cur = path[i]
            val d = hypot((cur.x - prev.x).toDouble(), (cur.y - prev.y).toDouble()).toFloat()
            if (d > 45f) break // wrap boundary jump guard
            accum += d
            if (accum >= segSpacing) {
                sampledPts.add(PathPt(cur.x, cur.y))
                accum = 0f
                if (sampledPts.size >= segCount) break
            }
            prev = cur
        }

        // Draw from tail to neck
        for (idx in sampledPts.lastIndex downTo 1) {
            val pt = sampledPts[idx]
            val prevPt = sampledPts[idx - 1]
            val segAngle = atan2((prevPt.y - pt.y).toDouble(), (prevPt.x - pt.x).toDouble()).toFloat()
            val nx = -sin(segAngle.toDouble()).toFloat()
            val ny = cos(segAngle.toDouble()).toFloat()

            val ratio = idx.toFloat() / max(1, sampledPts.size).toFloat()
            val taper = (1.0f - ratio * 0.68f).coerceAtLeast(0.28f)
            val hoodBoost = if (species.head == "cobra" && idx in 1..5) 1.38f else 1.0f
            val waveOffset = sin((tickCounter * 0.25f + idx * 0.55f).toDouble()).toFloat() * (species.thick * 0.14f)

            val sx = pt.x + nx * waveOffset
            val sy = pt.y + ny * waveOffset
            val rad = max(3.5f, species.thick * 0.58f * taper * hoodBoost)

            paint.reset()
            paint.isAntiAlias = true
            paint.style = Paint.Style.FILL
            paint.color = if (idx % 2 == 0) c1 else c2
            canvas.drawCircle(sx, sy, rad, paint)

            // Species body patterns
            when (species.pattern) {
                "blotch" -> {
                    if (idx % 3 == 0) {
                        paint.color = spotColor
                        canvas.drawOval(
                            RectF(sx - rad * 0.65f, sy - rad * 0.45f, sx + rad * 0.65f, sy + rad * 0.45f),
                            paint
                        )
                    }
                }
                "zigzag" -> {
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = max(1.5f, rad * 0.28f)
                    paint.color = spotColor
                    val zOff = if (idx % 2 == 0) rad * 0.55f else -rad * 0.55f
                    canvas.drawLine(sx - nx * zOff, sy - ny * zOff, sx + nx * zOff, sy + ny * zOff, paint)
                }
                "diamond" -> {
                    if (idx % 2 == 0) {
                        paint.color = spotColor
                        val dPath = Path().apply {
                            moveTo(sx, sy - rad * 0.65f)
                            lineTo(sx + rad * 0.65f, sy)
                            lineTo(sx, sy + rad * 0.65f)
                            lineTo(sx - rad * 0.65f, sy)
                            close()
                        }
                        canvas.drawPath(dPath, paint)
                    }
                }
                "band", "coral" -> {
                    if (idx % 2 == 0) {
                        paint.color = spotColor
                        canvas.drawCircle(sx, sy, rad * 0.72f, paint)
                    }
                }
                "stripe" -> {
                    paint.color = spotColor
                    canvas.drawCircle(sx, sy, rad * 0.35f, paint)
                }
                "gradient" -> {
                    paint.shader = RadialGradient(sx, sy, max(2f, rad), spotColor, c1, Shader.TileMode.CLAMP)
                    canvas.drawCircle(sx, sy, rad * 0.9f, paint)
                    paint.shader = null
                }
            }

            // Rattle tail vibration
            if (species.tail == "rattle" && idx >= sampledPts.size - 3) {
                val vib = sin((tickCounter * 1.4f).toDouble()).toFloat() * 3.5f
                paint.style = Paint.Style.FILL
                paint.color = Color.parseColor("#d8c39e")
                canvas.drawCircle(sx + nx * vib, sy + ny * vib, max(2.5f, rad * 0.75f), paint)
            }
        }

        // Flickering forked tongue
        if (tickCounter % 18 < 9) {
            val tongueLen = species.thick * 1.15f
            val txStart = headX + cos(angle.toDouble()).toFloat() * (species.thick * 0.65f)
            val tyStart = headY + sin(angle.toDouble()).toFloat() * (species.thick * 0.65f)
            val txTip = txStart + cos(angle.toDouble()).toFloat() * tongueLen
            val tyTip = tyStart + sin(angle.toDouble()).toFloat() * tongueLen

            paint.reset()
            paint.isAntiAlias = true
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f
            paint.color = Color.parseColor("#ff2a55")
            canvas.drawLine(txStart, tyStart, txTip, tyTip, paint)
            canvas.drawLine(
                txTip,
                tyTip,
                txTip + cos((angle - 0.45f).toDouble()).toFloat() * (tongueLen * 0.45f),
                tyTip + sin((angle - 0.45f).toDouble()).toFloat() * (tongueLen * 0.45f),
                paint
            )
            canvas.drawLine(
                txTip,
                tyTip,
                txTip + cos((angle + 0.45f).toDouble()).toFloat() * (tongueLen * 0.45f),
                tyTip + sin((angle + 0.45f).toDouble()).toFloat() * (tongueLen * 0.45f),
                paint
            )
        }

        // Realistic Head (oval, viper, cobra) + slit eyes
        canvas.save()
        canvas.translate(headX, headY)
        canvas.rotate(Math.toDegrees(angle.toDouble()).toFloat())

        val hr = max(8f, species.thick * 0.72f)
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL
        paint.color = c1

        when (species.head) {
            "viper" -> {
                val hPath = Path().apply {
                    moveTo(-hr * 0.8f, -hr * 1.15f)
                    lineTo(hr * 1.25f, 0f)
                    lineTo(-hr * 0.8f, hr * 1.15f)
                    close()
                }
                canvas.drawPath(hPath, paint)
            }
            "cobra" -> {
                canvas.drawOval(RectF(-hr * 1.1f, -hr * 1.35f, hr * 1.15f, hr * 1.35f), paint)
            }
            else -> {
                canvas.drawOval(RectF(-hr * 0.95f, -hr * 0.85f, hr * 1.15f, hr * 0.85f), paint)
            }
        }

        // Slit eyes
        val eyeX = hr * 0.28f
        val eyeY = hr * 0.48f
        val eyeR = max(2.2f, hr * 0.24f)
        paint.color = eyeColor
        canvas.drawCircle(eyeX, -eyeY, eyeR, paint)
        canvas.drawCircle(eyeX, eyeY, eyeR, paint)

        paint.color = Color.BLACK
        canvas.drawOval(RectF(eyeX - eyeR * 0.3f, -eyeY - eyeR * 0.75f, eyeX + eyeR * 0.3f, -eyeY + eyeR * 0.75f), paint)
        canvas.drawOval(RectF(eyeX - eyeR * 0.3f, eyeY - eyeR * 0.75f, eyeX + eyeR * 0.3f, eyeY + eyeR * 0.75f), paint)

        canvas.restore()
    }

    private fun drawOverlay(canvas: Canvas, title: String, subtitle: String) {
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(175, 0, 0, 0)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)

        textPaint.color = parseColorSafe(species.foodHex, Color.GREEN)
        textPaint.textSize = max(15f, min(width, height) * 0.065f)
        textPaint.isFakeBoldText = true
        canvas.drawText(title, width * 0.5f, height * 0.46f, textPaint)

        textPaint.color = Color.WHITE
        textPaint.textSize = max(11f, min(width, height) * 0.042f)
        canvas.drawText(subtitle, width * 0.5f, height * 0.56f, textPaint)
    }

    private fun parseColorSafe(hex: String, fallback: Int): Int {
        return try {
            Color.parseColor(hex)
        } catch (_: Exception) {
            fallback
        }
    }

    private fun playRattlePulse() {
        if (!soundOn) return
        playSpeciesTone(2100, 35, isSpecial = false)
    }

    private fun playSpeciesTone(freqHz: Int, durationMs: Int, isSpecial: Boolean) {
        if (!soundOn) return
        Thread {
            try {
                val sampleRate = 22050
                val numSamples = ((sampleRate * durationMs) / 1000.0).toInt().coerceAtLeast(220)
                val pcm = ShortArray(numSamples)
                val freq = freqHz.toDouble().coerceIn(140.0, 2600.0)

                for (i in 0 until numSamples) {
                    val t = i.toDouble() / sampleRate.toDouble()
                    val env = when {
                        i < numSamples * 0.12 -> i.toDouble() / (numSamples * 0.12)
                        i > numSamples * 0.7 -> ((numSamples - i).toDouble() / (numSamples * 0.3)).coerceAtLeast(0.0)
                        else -> 1.0
                    }
                    val phase = 2.0 * PI * freq * t
                    val wave = if (isSpecial) {
                        sin(phase) * 0.55 + sin(phase * 1.5) * 0.25
                    } else {
                        sin(phase) * 0.7
                    }
                    pcm[i] = (wave * env * Short.MAX_VALUE * 0.4).toInt().toShort()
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
                Thread.sleep(durationMs.toLong() + 30L)
                track.stop()
                track.release()
            } catch (_: Exception) {
                try {
                    val tg = ToneGenerator(
                        AudioManager.STREAM_MUSIC,
                        75
                    )
                    tg.startTone(if (isSpecial) ToneGenerator.TONE_PROP_ACK else ToneGenerator.TONE_PROP_BEEP, durationMs)
                    handler.postDelayed({ tg.release() }, durationMs.toLong() + 40L)
                } catch (_: Exception) {
                }
            }
        }.start()
    }

    private fun vibrate(ms: Long) {
        if (!vibOn) return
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
