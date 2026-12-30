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
import android.view.MotionEvent
import android.view.View
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

data class GridPoint(val x: Int, val y: Int)
data class TrailPoint(val x: Int, val y: Int, val colorHex: String)

class GameView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    enum class Direction { UP, DOWN, LEFT, RIGHT }

    private val cols = 20
    private val rows = 10

    private val handler = Handler(Looper.getMainLooper())
    private var isRunning = false
    private var paused = false
    private var waiting = true
    private var isGameOver = false

    private var snake: MutableList<GridPoint> = mutableListOf()
    private var dir: Direction = Direction.RIGHT
    private var ndir: Direction = Direction.RIGHT
    private var food: GridPoint = GridPoint(14, 4)
    private var specialFood: GridPoint? = null
    private var normalFoodCount = 0
    private var score = 0
    private var trail: MutableList<TrailPoint> = mutableListOf()

    private var curLv = 1
    private var foodIdx = 0
    private var bodyIdx = 0
    private var fullIdx = 0
    private var headIdx = 0

    private var soundOn = true
    private var vibOn = true
    private var trailOn = true
    private var batterySaverOn = false
    private val toneBusy = AtomicBoolean(false)

    // Unique per-level (1..15) procedural BGM controller
    @Volatile
    private var bgmActive = false
    private var bgmThread: Thread? = null
    private var bgmTrack: AudioTrack? = null
    private var bgmLevel = -1

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }

    // Reusable drawing helpers for smooth 60fps Canvas rendering
    private val workRect = RectF()
    private val workPath = Path()
    private val subPath = Path()
    private var cachedBgW = -1f
    private var cachedBgH = -1f
    private var cachedBgLv = -1
    private var cachedBgShader: LinearGradient? = null
    private var cachedVignetteShader: RadialGradient? = null
    private val prismColors = intArrayOf(
        Color.argb(56, 255, 95, 135),
        Color.argb(56, 255, 215, 95),
        Color.argb(56, 95, 240, 185),
        Color.argb(56, 110, 195, 255)
    )

    var onHudChanged: ((score: Int, speedMs: Int, level: Int) -> Unit)? = null
    var onCoinsEarned: ((amount: Int, isSpecial: Boolean) -> Unit)? = null
    var onGameOver: ((finalScore: Int, level: Int) -> Unit)? = null
    var onBoardTap: (() -> Unit)? = null

    private val gameRunnable = object : Runnable {
        override fun run() {
            if (isRunning && !paused && !waiting && !isGameOver) {
                updateStep()
                invalidate()
                if (isRunning && !paused && !waiting && !isGameOver) {
                    handler.postDelayed(this, getSpeedMs().toLong())
                }
            }
        }
    }

    init {
        resetBoardState(startWaiting = true)
    }

    fun configureSettings(
        sound: Boolean,
        vib: Boolean,
        trailEnabled: Boolean,
        batterySaver: Boolean = batterySaverOn
    ) {
        soundOn = sound
        vibOn = vib
        trailOn = trailEnabled
        batterySaverOn = batterySaver
        if (!trailOn) {
            trail = mutableListOf()
        }
        syncClassicBgmState()
        invalidate()
    }

    fun applyTheme(level: Int, fIdx: Int, bIdx: Int, flIdx: Int, hIdx: Int) {
        curLv = level.coerceIn(1, 15)
        foodIdx = fIdx.coerceIn(0, GameData.foodItems.size - 1)
        bodyIdx = bIdx.coerceIn(0, GameData.bodyItems.size - 1)
        fullIdx = flIdx.coerceIn(0, GameData.fullBodies.size - 1)
        headIdx = hIdx.coerceIn(0, GameData.heads.size - 1)
        cachedBgLv = -1
        if (bgmActive && bgmLevel != curLv) {
            syncClassicBgmState()
        }
        notifyHud()
        invalidate()
    }

    fun getCurrentScore(): Int = score
    fun getCurrentLevel(): Int = curLv

    fun getSpeedMs(): Int {
        val cfg = GameData.safeLevel(curLv)
        val base = 200
        val levelReduce = curLv * 4
        val bonus = cfg.speedBonus
        val scoreReduce = score / 3
        return max(80, base - levelReduce - bonus - scoreReduce)
    }

    fun startNewMatch(autoBegin: Boolean = false) {
        stopLoop()
        resetBoardState(startWaiting = !autoBegin)
        if (autoBegin) {
            waiting = false
            paused = false
            isGameOver = false
            isRunning = true
            syncClassicBgmState()
            playTone(420, 90, ToneGenerator.TONE_PROP_BEEP)
            handler.postDelayed(gameRunnable, getSpeedMs().toLong())
        }
        notifyHud()
        invalidate()
    }

    fun steer(newDir: Direction) {
        val valid = when (newDir) {
            Direction.UP -> dir != Direction.DOWN
            Direction.DOWN -> dir != Direction.UP
            Direction.LEFT -> dir != Direction.RIGHT
            Direction.RIGHT -> dir != Direction.LEFT
        }
        if (!valid) return
        ndir = newDir
        invalidate()
    }

    fun togglePauseMatch() {
        if (isGameOver) {
            startNewMatch(autoBegin = true)
            return
        }
        if (waiting || paused) resumeMatch() else pauseMatch()
    }

    fun pauseMatch() {
        if (isGameOver) return
        paused = true
        handler.removeCallbacks(gameRunnable)
        isRunning = false
        stopClassicBgm()
        invalidate()
    }

    fun resumeMatch() {
        if (isGameOver) return
        waiting = false
        paused = false
        handler.removeCallbacks(gameRunnable)
        isRunning = true
        syncClassicBgmState()
        playTone(650, 70, ToneGenerator.TONE_PROP_BEEP)
        notifyHud()
        handler.postDelayed(gameRunnable, getSpeedMs().toLong())
        invalidate()
    }

    fun stopLoop() {
        isRunning = false
        handler.removeCallbacks(gameRunnable)
        stopClassicBgm()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stopLoop()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean = false

    private fun resetBoardState(startWaiting: Boolean) {
        snake = mutableListOf(
            GridPoint(8, 5),
            GridPoint(7, 5),
            GridPoint(6, 5),
            GridPoint(5, 5)
        )
        trail = mutableListOf()
        dir = Direction.RIGHT
        ndir = Direction.RIGHT
        score = 0
        normalFoodCount = 0
        specialFood = null
        isGameOver = false
        waiting = startWaiting
        paused = startWaiting
        placeNormalFood()
        notifyHud()
    }

    private fun placeNormalFood() {
        var attempts = 0
        while (attempts < 150) {
            val candidate = GridPoint(Random.nextInt(1, cols - 1), Random.nextInt(1, rows - 1))
            val onSnake = snake.any { it.x == candidate.x && it.y == candidate.y }
            val onSpecial = specialFood?.let { it.x == candidate.x && it.y == candidate.y } ?: false
            if (!onSnake && !onSpecial) {
                food = candidate
                return
            }
            attempts++
        }
    }

    private fun placeSpecialFoodSafe() {
        var attempts = 0
        while (attempts < 150) {
            val candidate = GridPoint(Random.nextInt(1, cols - 1), Random.nextInt(1, rows - 1))
            val onSnake = snake.any { it.x == candidate.x && it.y == candidate.y }
            val onFood = food.x == candidate.x && food.y == candidate.y
            val onSpecial = specialFood?.let { it.x == candidate.x && it.y == candidate.y } ?: false
            if (!onSnake && !onFood && !onSpecial) {
                specialFood = candidate
                return
            }
            attempts++
        }
    }

    private fun updateStep() {
        dir = ndir
        val currentHead = snake.first()
        val nextHead = when (dir) {
            Direction.UP -> GridPoint(currentHead.x, currentHead.y - 1)
            Direction.DOWN -> GridPoint(currentHead.x, currentHead.y + 1)
            Direction.LEFT -> GridPoint(currentHead.x - 1, currentHead.y)
            Direction.RIGHT -> GridPoint(currentHead.x + 1, currentHead.y)
        }

        val lvlCfg = GameData.safeLevel(curLv)
        if (trailOn) {
            trail.add(0, TrailPoint(nextHead.x, nextHead.y, lvlCfg.trailHex))
            while (trail.size > 8) {
                trail.removeAt(trail.lastIndex)
            }
        } else {
            trail = mutableListOf()
        }

        val hitWall = nextHead.x < 0 || nextHead.x >= cols || nextHead.y < 0 || nextHead.y >= rows
        val hitSelf = snake.any { it.x == nextHead.x && it.y == nextHead.y }
        if (hitWall || hitSelf) {
            isGameOver = true
            paused = true
            waiting = true
            stopLoop()
            playTone(180, 350, ToneGenerator.TONE_SUP_ERROR)
            vibrate(90)
            onGameOver?.invoke(score, curLv)
            return
        }

        snake.add(0, nextHead)

        val sp = specialFood
        if (sp != null && nextHead.x == sp.x && nextHead.y == sp.y) {
            score += 1
            specialFood = null
            normalFoodCount = 0
            placeNormalFood()
            playTone(1200, 180, ToneGenerator.TONE_PROP_ACK)
            vibrate(45)
            onCoinsEarned?.invoke(GameData.SPECIAL_COIN_EARN, true)
        } else if (nextHead.x == food.x && nextHead.y == food.y) {
            score += 1
            normalFoodCount += 1
            if (normalFoodCount % 10 == 0) {
                placeSpecialFoodSafe()
            }
            placeNormalFood()
            playFunnyClassicCoinSound(curLv)
            vibrate(20)
            onCoinsEarned?.invoke(GameData.FOOD_EARN, false)
        } else {
            snake.removeAt(snake.lastIndex)
        }

        notifyHud()
    }

    private fun notifyHud() {
        onHudChanged?.invoke(score, getSpeedMs(), curLv)
    }

    private fun syncClassicBgmState() {
        val shouldPlay = soundOn && !batterySaverOn && isRunning && !paused && !waiting && !isGameOver
        if (!shouldPlay) {
            stopClassicBgm()
            return
        }
        if (bgmActive && bgmLevel == curLv) return
        startClassicBgmForLevel(curLv)
    }

    private fun startClassicBgmForLevel(lv: Int) {
        stopClassicBgm()
        val safeLv = lv.coerceIn(1, 15)
        bgmLevel = safeLv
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

                val baseFreq = 146.83 * 2.0.pow((safeLv - 1) / 12.0)
                val stepSemitones = listOf(0, 3, 5, 7, 10, 12, 8, 2)
                val stepMs = (230 - (safeLv * 6)).coerceIn(135, 235)
                val stepSamples = ((sampleRate * stepMs) / 1000.0).toInt().coerceAtLeast(220)
                val buf = ShortArray(stepSamples)
                var step = 0

                while (bgmActive && soundOn && !batterySaverOn) {
                    val semi = stepSemitones[(step + safeLv * 2) % stepSemitones.size] + ((safeLv * 5 + step) % 4)
                    val noteFreq = (baseFreq * 2.0.pow(semi / 12.0)).coerceIn(110.0, 1050.0)
                    val bassFreq = (noteFreq * 0.5).coerceIn(60.0, 340.0)
                    val waveMode = safeLv % 4

                    for (i in 0 until stepSamples) {
                        val t = i.toDouble() / sampleRate.toDouble()
                        val env = sin(PI * (i.toDouble() / stepSamples.toDouble())).pow(0.6)
                        val phase = 2.0 * PI * noteFreq * t
                        val lead = when (waveMode) {
                            0 -> sin(phase) * 0.65 + sin(phase * 2.0) * 0.25
                            1 -> (2.0 * ((phase / (2.0 * PI)) % 1.0) - 1.0) * 0.35 + sin(phase) * 0.55
                            2 -> (1.0 - 4.0 * abs(((phase / (2.0 * PI)) % 1.0) - 0.5)) * 0.8
                            else -> sin(phase + sin(2.0 * PI * (noteFreq * 1.5) * t) * 1.0)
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
                    step = (step + 1) % 32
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

    private fun stopClassicBgm() {
        bgmActive = false
        bgmLevel = -1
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

    private fun playFunnyClassicCoinSound(lv: Int) {
        if (!soundOn || !toneBusy.compareAndSet(false, true)) return
        val safeLv = lv.coerceIn(1, 15)
        Thread {
            try {
                val sampleRate = 22050
                val base = 340.0 + ((safeLv * 43) % 360)
                val pulses = 3 + (safeLv % 3)
                val notes = ArrayList<Pair<Double, Int>>(pulses + 1)
                for (p in 0 until pulses) {
                    val hop = when ((safeLv + p) % 4) {
                        0 -> 1.00
                        1 -> 1.28
                        2 -> 1.52
                        else -> 1.15
                    }
                    val dur = (46 + ((safeLv * 13 + p * 19) % 34)).coerceIn(45, 92)
                    notes.add((base * hop).coerceIn(220.0, 2200.0) to dur)
                }
                val tailFreq = (base * if (safeLv % 2 == 0) 1.65 else 0.82).coerceIn(190.0, 2400.0)
                notes.add(tailFreq to 75)

                val totalMs = notes.sumOf { it.second }
                val totalSamples = ((sampleRate * totalMs) / 1000.0).toInt().coerceAtLeast(440)
                val pcm = ShortArray(totalSamples)
                var cursor = 0

                for ((noteIdx, pair) in notes.withIndex()) {
                    val (noteFreq, durMs) = pair
                    val segSamples = ((sampleRate * durMs) / 1000.0).toInt().coerceAtLeast(110)
                    for (i in 0 until segSamples) {
                        if (cursor + i >= pcm.size) break
                        val frac = i.toDouble() / segSamples.toDouble()
                        val t = i.toDouble() / sampleRate.toDouble()
                        val env = sin(PI * frac).coerceIn(0.0, 1.0)
                        val slideFreq = noteFreq * (1.0 + 0.24 * sin(PI * frac) * (if ((safeLv + noteIdx) % 2 == 0) 1.0 else -0.75))
                        val phase = 2.0 * PI * slideFreq * t
                        val formant = sin(2.0 * PI * (noteFreq * 2.3) * t) * 0.42
                        val vibrato = sin(2.0 * PI * (15.0 + (safeLv % 8)) * t) * 0.85
                        val wave = sin(phase + vibrato) * 0.75 + formant
                        pcm[cursor + i] = (wave * env * 0.42 * Short.MAX_VALUE).toInt().toShort()
                    }
                    cursor += segSamples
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
                    val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 80)
                    tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 100)
                    handler.postDelayed({ tg.release() }, 140L)
                } catch (_: Exception) {
                }
            } finally {
                toneBusy.set(false)
            }
        }.start()
    }

    private fun ensureBackgroundShaders(w: Float, h: Float, lv: Int, fallbackBg: Int) {
        if (w != cachedBgW || h != cachedBgH || lv != cachedBgLv) {
            val (topCol, botCol) = themePaletteForLevel(lv, fallbackBg)
            cachedBgShader = LinearGradient(0f, 0f, 0f, h, topCol, botCol, Shader.TileMode.CLAMP)
            cachedVignetteShader = RadialGradient(
                w * 0.5f,
                h * 0.5f,
                max(w, h) * 0.72f,
                Color.argb(8, 0, 0, 0),
                Color.argb(105, 0, 0, 0),
                Shader.TileMode.CLAMP
            )
            cachedBgW = w
            cachedBgH = h
            cachedBgLv = lv
        }
    }

    private fun themePaletteForLevel(lv: Int, fallbackBg: Int): Pair<Int, Int> = when (lv) {
        1 -> Color.parseColor("#063b4c") to Color.parseColor("#031924") // Emerald Lagoon
        2 -> Color.parseColor("#0d3c52") to Color.parseColor("#2e1a38") // Coral Reef
        3 -> Color.parseColor("#185a7d") to Color.parseColor("#7a5c32") // Golden Beach
        4 -> Color.parseColor("#144d32") to Color.parseColor("#072115") // Bamboo Grove
        5 -> Color.parseColor("#0b4a3e") to Color.parseColor("#051e1a") // Jade Temple
        6 -> Color.parseColor("#1b4f72") to Color.parseColor("#0c2438") // Frost Glacier
        7 -> Color.parseColor("#243b55") to Color.parseColor("#101a26") // Alpine Peak
        8 -> Color.parseColor("#6e2c14") to Color.parseColor("#2b1109") // Dune Sunset
        9 -> Color.parseColor("#173b22") to Color.parseColor("#08170d") // Mossy Canopy
        10 -> Color.parseColor("#0a0e2b") to Color.parseColor("#1b1038") // Starlight Void
        11 -> Color.parseColor("#4a1408") to Color.parseColor("#1c0603") // Magma Forge
        12 -> Color.parseColor("#223142") to Color.parseColor("#0e151f") // Storm Grid
        13 -> Color.parseColor("#2d4f33") to Color.parseColor("#4d3d23") // Meadow Dawn
        14 -> Color.parseColor("#382b24") to Color.parseColor("#17110e") // Basalt Canyon
        15 -> Color.parseColor("#191336") to Color.parseColor("#090717") // Aurora Prism
        else -> fallbackBg to Color.BLACK
    }

    private fun drawThemeBackground(canvas: Canvas, cellW: Float, cellH: Float, unit: Float, fallbackBg: Int) {
        val w = width.toFloat()
        val h = height.toFloat()
        val lv = curLv.coerceIn(1, 15)
        val tSec = (System.currentTimeMillis() % 600_000L) / 1000.0
        val tFloat = tSec.toFloat()
        val saver = batterySaverOn

        ensureBackgroundShaders(w, h, lv, fallbackBg)

        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL
        paint.shader = cachedBgShader
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        when (lv) {
            1 -> {
                // Emerald Lagoon: sand ripples + soft bubbles
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = max(1.5f, unit * 0.07f)
                paint.color = Color.argb(65, 90, 240, 210)
                val shift = if (saver) 0f else (sin(tSec * 1.3) * w * 0.04f).toFloat()
                for (i in 0..2) {
                    val y = h * (0.35f + i * 0.2f)
                    workPath.reset()
                    workPath.moveTo(-w * 0.1f + shift, y)
                    workPath.quadTo(w * 0.3f + shift, y - h * 0.06f, w * 0.6f + shift, y)
                    workPath.quadTo(w * 0.85f + shift, y + h * 0.06f, w * 1.15f + shift, y)
                    canvas.drawPath(workPath, paint)
                }
            }
            2 -> {
                // Coral Reef: coral silhouettes at bottom
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(72, 235, 105, 125)
                for (i in 0 until 5) {
                    val cx = w * (0.12f + i * 0.2f)
                    workRect.set(cx - unit * 0.35f, h - cellH * 1.1f, cx + unit * 0.35f, h)
                    canvas.drawRoundRect(workRect, unit * 0.2f, unit * 0.2f, paint)
                }
            }
            3 -> {
                // Golden Beach: warm shore band + horizon line
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(75, 224, 182, 112)
                canvas.drawRect(0f, h * 0.72f, w, h, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = max(2f, unit * 0.08f)
                paint.color = Color.argb(85, 190, 245, 255)
                canvas.drawLine(0f, h * 0.72f, w, h * 0.72f, paint)
            }
            4 -> {
                // Bamboo Grove: vertical stalks
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(66, 62, 168, 92)
                for (i in 0 until 7) {
                    val x = w * (0.08f + i * 0.14f)
                    canvas.drawRect(x - unit * 0.08f, 0f, x + unit * 0.08f, h, paint)
                }
            }
            5 -> {
                // Jade Temple: stepped pagoda silhouette
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(64, 24, 128, 108)
                for (tier in 0..2) {
                    val tierW = w * (0.44f - tier * 0.09f)
                    val tierH = h * 0.11f
                    val top = h * (0.76f - tier * 0.11f)
                    canvas.drawRect((w - tierW) * 0.5f, top, (w + tierW) * 0.5f, top + tierH, paint)
                }
            }
            6 -> {
                // Frost Glacier: faceted ice blocks
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(68, 130, 210, 245)
                workPath.reset()
                workPath.moveTo(0f, h)
                workPath.lineTo(w * 0.22f, h * 0.55f)
                workPath.lineTo(w * 0.45f, h * 0.85f)
                workPath.lineTo(w * 0.72f, h * 0.52f)
                workPath.lineTo(w, h)
                workPath.close()
                canvas.drawPath(workPath, paint)
            }
            7 -> {
                // Alpine Peak: sharp mountain ridges
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(75, 92, 126, 166)
                workPath.reset()
                workPath.moveTo(0f, h)
                workPath.lineTo(w * 0.28f, h * 0.36f)
                workPath.lineTo(w * 0.55f, h * 0.72f)
                workPath.lineTo(w * 0.82f, h * 0.32f)
                workPath.lineTo(w, h)
                workPath.close()
                canvas.drawPath(workPath, paint)
            }
            8 -> {
                // Dune Sunset: sun disc + sweeping dunes
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(85, 255, 165, 65)
                canvas.drawCircle(w * 0.78f, h * 0.32f, min(w, h) * 0.19f, paint)
                paint.color = Color.argb(82, 165, 78, 32)
                workPath.reset()
                workPath.moveTo(0f, h * 0.78f)
                workPath.quadTo(w * 0.45f, h * 0.54f, w, h * 0.76f)
                workPath.lineTo(w, h)
                workPath.lineTo(0f, h)
                workPath.close()
                canvas.drawPath(workPath, paint)
            }
            9 -> {
                // Mossy Canopy: arching leaf clusters
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(66, 48, 128, 66)
                for (i in 0 until 6) {
                    val x = w * (0.1f + i * 0.16f)
                    canvas.drawCircle(x, 0f, unit * 0.85f, paint)
                }
            }
            10 -> {
                // Starlight Void: crisp starfield
                paint.style = Paint.Style.FILL
                val maxW = max(1f, w)
                val maxH = max(1f, h * 0.82f)
                for (i in 0 until 20) {
                    val x = (i * 97f) % maxW
                    val y = (i * 53f) % maxH
                    val alpha = if (saver) 115 else (70 + ((sin(tSec * 2.6 + i) + 1.0) * 55)).toInt().coerceIn(35, 180)
                    paint.color = Color.argb(alpha, 240, 248, 255)
                    canvas.drawCircle(x, y, max(1.5f, unit * 0.075f), paint)
                }
            }
            11 -> {
                // Magma Forge: lava pool + rising embers
                val glow = RadialGradient(
                    w * 0.5f, h, max(1f, h * 0.72f),
                    Color.argb(95, 255, 105, 25),
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP
                )
                paint.style = Paint.Style.FILL
                paint.shader = glow
                canvas.drawRect(0f, 0f, w, h, paint)
                paint.shader = null
                if (!saver) {
                    paint.color = Color.argb(110, 255, 190, 75)
                    val spanH = h + 12f
                    for (i in 0 until 12) {
                        val x = (((i * 89f + sin(tSec + i).toFloat() * 14f) % w) + w) % w
                        val y = h - ((((tFloat * 28f + i * 37f) % spanH) + spanH) % spanH)
                        canvas.drawCircle(x, y, max(1.6f, unit * 0.09f), paint)
                    }
                }
            }
            12 -> {
                // Storm Grid: diagonal rain streaks
                if (!saver) {
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = max(1.3f, unit * 0.065f)
                    paint.color = Color.argb(72, 170, 215, 255)
                    val offset = ((tFloat * 170f) % 42f + 42f) % 42f
                    var x = -offset
                    while (x < w + 42f) {
                        canvas.drawLine(x, 0f, x - 14f, h, paint)
                        x += 36f
                    }
                }
            }
            13 -> {
                // Meadow Dawn: sunbeam + grass blades
                val sun = RadialGradient(
                    w * 0.22f, h * 0.18f, min(w, h) * 0.36f,
                    Color.argb(85, 255, 235, 145),
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP
                )
                paint.style = Paint.Style.FILL
                paint.shader = sun
                canvas.drawRect(0f, 0f, w, h, paint)
                paint.shader = null
                paint.color = Color.argb(66, 56, 148, 72)
                for (i in 0 until 10) {
                    val x = w * (i + 0.5f) / 10f
                    canvas.drawRect(x - 2f, h - cellH * 0.9f, x + 2f, h, paint)
                }
            }
            14 -> {
                // Basalt Canyon: terraced rock strata
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(72, 118, 96, 84)
                for (i in 0 until 3) {
                    val top = h * (0.58f + i * 0.14f)
                    canvas.drawRect(0f, top, w, top + h * 0.06f, paint)
                }
            }
            15 -> {
                // Aurora Prism: layered northern light arcs
                paint.style = Paint.Style.STROKE
                prismColors.forEachIndexed { idx, col ->
                    paint.color = col
                    paint.strokeWidth = max(2.5f, unit * 0.18f)
                    val inset = idx * max(4f, unit * 0.24f)
                    workRect.set(w * 0.1f + inset, h * 0.2f + inset, w * 0.9f - inset, h * 1.15f)
                    canvas.drawArc(workRect, 180f, 180f, false, paint)
                }
            }
        }

        // Subtle dark vignette mask so snake and food remain crisp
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

        val lvlCfg = GameData.safeLevel(curLv)
        val bgColor = parseColorSafe(lvlCfg.bgHex, Color.BLACK)

        val cellW = width.toFloat() / cols.toFloat()
        val cellH = height.toFloat() / rows.toFloat()
        val unit = min(cellW, cellH)

        drawThemeBackground(canvas, cellW, cellH, unit, bgColor)

        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = max(1f, unit * 0.04f)
        paint.color = Color.argb(22, 226, 232, 240)
        for (c in 1 until cols) {
            val x = c * cellW
            canvas.drawLine(x, 0f, x, height.toFloat(), paint)
        }
        for (r in 1 until rows) {
            val y = r * cellH
            canvas.drawLine(0f, y, width.toFloat(), y, paint)
        }

        val borderColor = levelAccentColor(curLv, lvlCfg.trailHex)
        val borderStroke = max(3f, unit * 0.14f)
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = borderStroke
        paint.color = borderColor
        canvas.drawRect(
            borderStroke * 0.5f,
            borderStroke * 0.5f,
            width.toFloat() - borderStroke * 0.5f,
            height.toFloat() - borderStroke * 0.5f,
            paint
        )

        if (trailOn && trail.isNotEmpty()) {
            for (tp in trail) {
                val tx = tp.x * cellW + cellW * 0.5f
                val ty = tp.y * cellH + cellH * 0.5f
                paint.reset()
                paint.isAntiAlias = true
                paint.style = Paint.Style.FILL
                paint.color = parseColorSafe(tp.colorHex, Color.MAGENTA)
                paint.alpha = 110
                canvas.drawCircle(tx, ty, unit * 0.14f, paint)
            }
        }

        if (isGameOver) {
            drawOverlay(
                canvas,
                title = "GAME OVER",
                subtitle = "SCORE: $score | ${GameData.safeFull(fullIdx).name.uppercase()}",
                accentColor = Color.CYAN
            )
            return
        }

        if (waiting) {
            drawOverlay(
                canvas,
                title = lvlCfg.name.uppercase(),
                subtitle = "PRESS OK OR PLAY TO START",
                accentColor = Color.parseColor("#00ff88")
            )
            return
        }

        if (paused) {
            drawOverlay(
                canvas,
                title = "PAUSED",
                subtitle = "PRESS OK TO RESUME",
                accentColor = Color.CYAN
            )
            return
        }

        val fItem = GameData.safeFood(foodIdx)
        val fx = food.x * cellW + cellW * 0.5f
        val fy = food.y * cellH + cellH * 0.5f
        drawFoodHalo(canvas, fx, fy, unit * 0.44f)
        drawFoodShape(canvas, fx, fy, unit * 0.36f, fItem)

        specialFood?.let { sp ->
            val sx = sp.x * cellW + cellW * 0.5f
            val sy = sp.y * cellH + cellH * 0.5f
            drawSpecialSgsCoin(canvas, sx, sy, unit * 0.44f)
        }

        val effectiveFullIdx = ((lvlCfg.full + fullIdx) % GameData.fullBodies.size)
        val effectiveBodyIdx = ((curLv - 1 + bodyIdx) % GameData.bodyItems.size)
        val bItem = GameData.safeBody(effectiveBodyIdx)
        val fbItem = GameData.safeFull(effectiveFullIdx)
        val hItem = GameData.safeHead(headIdx)

        for (i in snake.indices) {
            val seg = snake[i]
            val cx = seg.x * cellW + cellW * 0.5f
            val cy = seg.y * cellH + cellH * 0.5f

            if (i == 0) {
                drawHeadCharacter(canvas, cx, cy, unit * 0.42f, hItem, lvlCfg.trailHex)
            } else if (i % 2 == 0) {
                drawCompactBodyModel(canvas, cx, cy, unit, fbItem, curLv)
            } else {
                drawBodyPattern(canvas, cx, cy, unit * 0.32f, bItem, i, curLv)
            }
        }
    }

    private fun drawFoodHalo(canvas: Canvas, x: Float, y: Float, r: Float) {
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(46, 255, 255, 255)
        canvas.drawCircle(x, y, r, paint)
    }

    private fun drawFittedText(canvas: Canvas, text: String, centerX: Float, y: Float, maxWidth: Float, baseSize: Float) {
        textPaint.textSize = baseSize
        while (textPaint.measureText(text) > maxWidth && textPaint.textSize > 8f) {
            textPaint.textSize -= 0.6f
        }
        canvas.drawText(text, centerX, y, textPaint)
    }

    private fun drawOverlay(canvas: Canvas, title: String, subtitle: String, accentColor: Int) {
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(190, 0, 0, 0)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)

        val maxTextW = width * 0.90f
        textPaint.color = accentColor
        textPaint.isFakeBoldText = true
        drawFittedText(canvas, title, width * 0.5f, height * 0.44f, maxTextW, max(13f, min(width, height) * 0.092f))

        textPaint.color = Color.parseColor("#ffeb3b")
        drawFittedText(canvas, subtitle, width * 0.5f, height * 0.62f, maxTextW, max(9.5f, min(width, height) * 0.058f))
    }

    private fun drawFoodShape(canvas: Canvas, x: Float, y: Float, r: Float, item: FoodItem) {
        val color = parseColorSafe(item.colorHex, Color.RED)
        paint.reset()
        paint.isAntiAlias = true
        paint.color = color
        paint.style = Paint.Style.FILL

        when (item.shape) {
            "apple" -> {
                canvas.drawCircle(x, y, r, paint)
                paint.color = Color.parseColor("#00ff00")
                canvas.drawRect(x - r * 0.14f, y - r * 1.35f, x + r * 0.14f, y - r * 0.75f, paint)
            }
            "star" -> canvas.drawPath(createStarPath(x, y, r * 1.15f, r * 0.52f, 5), paint)
            "diamond" -> {
                workPath.reset()
                workPath.moveTo(x, y - r * 1.25f)
                workPath.lineTo(x + r * 1.05f, y)
                workPath.lineTo(x, y + r * 1.25f)
                workPath.lineTo(x - r * 1.05f, y)
                workPath.close()
                canvas.drawPath(workPath, paint)
            }
            "heart" -> {
                workPath.reset()
                workPath.moveTo(x, y + r * 1.1f)
                workPath.cubicTo(x - r * 1.4f, y + r * 0.1f, x - r * 1.1f, y - r * 1.0f, x, y - r * 0.35f)
                workPath.cubicTo(x + r * 1.1f, y - r * 1.0f, x + r * 1.4f, y + r * 0.1f, x, y + r * 1.1f)
                workPath.close()
                canvas.drawPath(workPath, paint)
            }
            "triangle" -> {
                workPath.reset()
                workPath.moveTo(x, y - r * 1.1f)
                workPath.lineTo(x + r * 1.1f, y + r * 0.95f)
                workPath.lineTo(x - r * 1.1f, y + r * 0.95f)
                workPath.close()
                canvas.drawPath(workPath, paint)
            }
            "square" -> canvas.drawRect(x - r * 0.9f, y - r * 0.9f, x + r * 0.9f, y + r * 0.9f, paint)
            "hexagon" -> {
                workPath.reset()
                for (i in 0 until 6) {
                    val ang = i * PI / 3.0
                    val px = x + (cos(ang) * r).toFloat()
                    val py = y + (sin(ang) * r).toFloat()
                    if (i == 0) workPath.moveTo(px, py) else workPath.lineTo(px, py)
                }
                workPath.close()
                canvas.drawPath(workPath, paint)
            }
            "moon" -> {
                canvas.drawCircle(x, y, r, paint)
                paint.color = Color.BLACK
                canvas.drawCircle(x + r * 0.42f, y - r * 0.18f, r * 0.82f, paint)
            }
            "drop" -> {
                workPath.reset()
                workPath.moveTo(x, y - r * 1.15f)
                workPath.quadTo(x + r * 1.15f, y + r * 0.4f, x, y + r * 1.1f)
                workPath.quadTo(x - r * 1.15f, y + r * 0.4f, x, y - r * 1.15f)
                workPath.close()
                canvas.drawPath(workPath, paint)
            }
            "cross" -> {
                canvas.drawRect(x - r * 0.28f, y - r, x + r * 0.28f, y + r, paint)
                canvas.drawRect(x - r, y - r * 0.28f, x + r, y + r * 0.28f, paint)
            }
            "crown" -> {
                workPath.reset()
                workPath.moveTo(x - r, y + r * 0.85f)
                workPath.lineTo(x - r, y - r * 0.35f)
                workPath.lineTo(x - r * 0.45f, y + r * 0.2f)
                workPath.lineTo(x, y - r * 0.95f)
                workPath.lineTo(x + r * 0.45f, y + r * 0.2f)
                workPath.lineTo(x + r, y - r * 0.35f)
                workPath.lineTo(x + r, y + r * 0.85f)
                workPath.close()
                canvas.drawPath(workPath, paint)
            }
            "chilli" -> {
                workRect.set(x - r, y - r * 0.5f, x + r, y + r * 0.5f)
                canvas.drawOval(workRect, paint)
            }
            "berry" -> {
                canvas.drawCircle(x - r * 0.38f, y, r * 0.55f, paint)
                canvas.drawCircle(x + r * 0.38f, y, r * 0.55f, paint)
            }
            "lemon" -> {
                workRect.set(x - r * 1.1f, y - r * 0.8f, x + r * 1.1f, y + r * 0.8f)
                canvas.drawOval(workRect, paint)
            }
            "rainbow" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = max(2f, r * 0.35f)
                paint.color = Color.MAGENTA
                workRect.set(x - r, y - r, x + r, y + r)
                canvas.drawArc(workRect, 180f, 180f, false, paint)
            }
            else -> canvas.drawCircle(x, y, r, paint)
        }
    }

    private fun drawSpecialSgsCoin(canvas: Canvas, x: Float, y: Float, r: Float) {
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#ffcc00")
        canvas.drawCircle(x, y, r, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = max(1.5f, r * 0.16f)
        paint.color = Color.WHITE
        canvas.drawCircle(x, y, r * 1.15f, paint)

        textPaint.color = Color.BLACK
        textPaint.textSize = max(7f, r * 0.72f)
        textPaint.isFakeBoldText = true
        canvas.drawText("SGS", x, y + textPaint.textSize * 0.35f, textPaint)
    }

    private fun levelAccentColor(level: Int, fallbackHex: String): Int {
        val levelPalette = listOf(
            "#00f5d4", "#ffbe0b", "#fb5607", "#ff006e", "#8338ec",
            "#3a86ff", "#06d6a0", "#ffd166", "#ef476f", "#118ab2",
            "#aacc00", "#f72585", "#4cc9f0", "#f9c74f", "#90be6d"
        )
        val idx = (level - 1).coerceIn(0, levelPalette.lastIndex)
        return parseColorSafe(levelPalette[idx], parseColorSafe(fallbackHex, Color.CYAN))
    }

    private fun drawBodyPattern(canvas: Canvas, x: Float, y: Float, r: Float, item: BodyItem, idx: Int, level: Int) {
        val baseColor = parseColorSafe(item.colorHex, Color.RED)
        val color = if (idx % 3 == 0) levelAccentColor(level, item.colorHex) else baseColor
        paint.reset()
        paint.isAntiAlias = true

        when (item.pattern) {
            "solid" -> {
                paint.style = Paint.Style.FILL
                paint.color = color
                canvas.drawCircle(x, y, r, paint)
            }
            "striped" -> {
                paint.style = Paint.Style.FILL
                paint.color = color
                canvas.drawCircle(x, y, r, paint)
                paint.color = Color.BLACK
                canvas.drawRect(x - r, y - r * 0.22f, x + r, y + r * 0.22f, paint)
            }
            "dotted" -> {
                paint.style = Paint.Style.FILL
                paint.color = color
                canvas.drawCircle(x, y, r, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(x - r * 0.25f, y - r * 0.25f, r * 0.32f, paint)
            }
            "gradient" -> {
                paint.style = Paint.Style.FILL
                paint.shader = RadialGradient(x, y, max(2f, r), Color.WHITE, color, Shader.TileMode.CLAMP)
                canvas.drawCircle(x, y, r, paint)
                paint.shader = null
            }
            "neon" -> {
                paint.style = Paint.Style.FILL
                paint.color = color
                canvas.drawCircle(x, y, r, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = max(1.5f, r * 0.35f)
                paint.color = Color.WHITE
                canvas.drawCircle(x, y, r * 1.1f, paint)
            }
            "checker" -> {
                paint.style = Paint.Style.FILL
                paint.color = color
                canvas.drawRect(x - r, y - r, x + r, y + r, paint)
                paint.color = Color.BLACK
                canvas.drawRect(x - r * 0.25f, y - r * 0.25f, x + r * 0.25f, y + r * 0.25f, paint)
            }
            "ring" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = max(1.5f, r * 0.42f)
                paint.color = color
                canvas.drawCircle(x, y, r, paint)
            }
            "wave" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = max(1.5f, r * 0.38f)
                paint.color = color
                workRect.set(x - r, y - r * 0.4f, x + r, y + r * 0.8f)
                canvas.drawArc(workRect, 180f, 180f, false, paint)
            }
            "zigzag" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = max(1.5f, r * 0.38f)
                paint.color = color
                subPath.reset()
                subPath.moveTo(x - r, y)
                subPath.lineTo(x, y - r * 0.55f)
                subPath.lineTo(x + r, y)
                canvas.drawPath(subPath, paint)
            }
            "scales" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = max(1.2f, r * 0.3f)
                paint.color = color
                workRect.set(x - r, y - r, x + r, y + r)
                canvas.drawArc(workRect, 0f, 180f, false, paint)
            }
            "camo" -> {
                paint.style = Paint.Style.FILL
                paint.color = color
                workRect.set(x - r, y - r * 0.65f, x + r, y + r * 0.65f)
                canvas.drawOval(workRect, paint)
            }
            "fire" -> {
                paint.style = Paint.Style.FILL
                paint.color = Color.parseColor("#ff3300")
                canvas.drawCircle(x, y, r, paint)
            }
            "ice" -> {
                paint.style = Paint.Style.FILL
                paint.color = Color.parseColor("#00aaff")
                canvas.drawCircle(x, y, r, paint)
            }
            "galaxy" -> {
                paint.style = Paint.Style.FILL
                paint.color = Color.parseColor("#5500ff")
                canvas.drawCircle(x, y, r, paint)
                paint.color = Color.parseColor("#ffffaa")
                canvas.drawCircle(x, y, r * 0.25f, paint)
            }
            "rainbow" -> {
                paint.style = Paint.Style.FILL
                paint.color = if (idx % 2 == 0) Color.MAGENTA else Color.CYAN
                canvas.drawCircle(x, y, r, paint)
            }
            else -> {
                paint.style = Paint.Style.FILL
                paint.color = color
                canvas.drawCircle(x, y, r, paint)
            }
        }
    }

    private fun drawCompactBodyModel(canvas: Canvas, x: Float, y: Float, unit: Float, fb: FullBodyItem, level: Int) {
        val scale = (fb.size / 4.5f).coerceIn(0.5f, 1.15f)
        val r = unit * 0.32f * scale
        val dotColor = levelAccentColor(level, fb.dotHex)
        val centerColor = parseColorSafe(fb.centerHex, Color.WHITE)

        paint.reset()
        paint.isAntiAlias = true

        when (fb.pattern) {
            "dotMicro4" -> {
                paint.style = Paint.Style.FILL
                paint.color = centerColor
                canvas.drawCircle(x, y, r * 0.85f, paint)
                paint.color = dotColor
                for (i in 0 until 4) {
                    val ang = i * PI / 2.0
                    canvas.drawCircle(x + (cos(ang) * r).toFloat(), y + (sin(ang) * r).toFloat(), max(1.5f, r * 0.32f), paint)
                }
            }
            "dotRing", "ring", "ringBig" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = max(1.5f, r * (if (fb.pattern == "ringBig") 0.55f else 0.36f))
                paint.color = dotColor
                canvas.drawCircle(x, y, r, paint)
                paint.style = Paint.Style.FILL
                paint.color = centerColor
                canvas.drawCircle(x, y, max(1.2f, r * 0.25f), paint)
            }
            "smallStar", "starPink" -> {
                paint.style = Paint.Style.FILL
                paint.color = dotColor
                canvas.drawPath(createStarPath(x, y, r * 1.1f, r * 0.5f, 5), paint)
                paint.color = centerColor
                canvas.drawCircle(x, y, max(1.2f, r * 0.25f), paint)
            }
            "diamondStar" -> {
                paint.style = Paint.Style.FILL
                paint.color = dotColor
                subPath.reset()
                subPath.moveTo(x, y - r * 1.2f)
                subPath.lineTo(x + r * 1.1f, y)
                subPath.lineTo(x, y + r * 1.2f)
                subPath.lineTo(x - r * 1.1f, y)
                subPath.close()
                canvas.drawPath(subPath, paint)
                paint.color = centerColor
                canvas.drawCircle(x, y, max(1.2f, r * 0.28f), paint)
            }
            "finalGlow", "bigGlow", "glowDot" -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = max(1.5f, r * 0.38f)
                paint.color = dotColor
                canvas.drawCircle(x, y, r * 1.05f, paint)
                paint.style = Paint.Style.FILL
                paint.color = centerColor
                canvas.drawCircle(x, y, max(1.5f, r * 0.45f), paint)
            }
            else -> {
                paint.style = Paint.Style.FILL
                paint.color = dotColor
                canvas.drawCircle(x, y, r, paint)
                paint.color = centerColor
                canvas.drawCircle(x, y, max(1.2f, r * 0.4f), paint)
            }
        }
    }

    private fun drawHeadCharacter(canvas: Canvas, x: Float, y: Float, r: Float, head: HeadItem, levelTrailHex: String) {
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.FILL
        paint.color = parseColorSafe(head.colorHex, Color.YELLOW)
        canvas.drawCircle(x, y, r, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = max(1.6f, r * 0.2f)
        paint.color = parseColorSafe(levelTrailHex, Color.WHITE)
        canvas.drawCircle(x, y, r, paint)

        textPaint.color = Color.BLACK
        textPaint.isFakeBoldText = true
        textPaint.textSize = if (head.emoji.length >= 3) max(6f, r * 0.62f) else max(8f, r * 0.85f)
        canvas.drawText(head.emoji, x, y + textPaint.textSize * 0.35f, textPaint)
    }

    private fun createStarPath(cx: Float, cy: Float, outerR: Float, innerR: Float, points: Int): Path {
        val path = Path()
        val total = points * 2
        for (i in 0 until total) {
            val rad = if (i % 2 == 0) outerR else innerR
            val ang = i * PI / total - PI / 2.0
            val px = cx + (cos(ang) * rad).toFloat()
            val py = cy + (sin(ang) * rad).toFloat()
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        return path
    }

    private fun parseColorSafe(hex: String, fallback: Int): Int = try {
        Color.parseColor(hex)
    } catch (_: Exception) {
        fallback
    }

    private fun playTone(baseFreq: Int, durationMs: Int, toneType: Int) {
        if (!soundOn || !toneBusy.compareAndSet(false, true)) return
        Thread {
            try {
                val sampleRate = 22050
                val numSamples = ((sampleRate * durationMs) / 1000.0).toInt().coerceAtLeast(220)
                val pcm = ShortArray(numSamples)

                val levelSemitoneShift = 2.0.pow((curLv - 1) / 6.0)
                val freq = (baseFreq * levelSemitoneShift).coerceIn(150.0, 2400.0)
                val useSquareWave = (curLv % 2 == 0)

                for (i in 0 until numSamples) {
                    val t = i.toDouble() / sampleRate.toDouble()
                    val envelope = when {
                        i < numSamples * 0.1 -> i.toDouble() / (numSamples * 0.1)
                        i > numSamples * 0.75 -> ((numSamples - i).toDouble() / (numSamples * 0.25)).coerceAtLeast(0.0)
                        else -> 1.0
                    }
                    val phase = 2.0 * PI * freq * t
                    val wave = if (useSquareWave) {
                        if (sin(phase) >= 0.0) 0.55 else -0.55
                    } else {
                        sin(phase) * 0.75
                    }
                    pcm[i] = (wave * envelope * Short.MAX_VALUE * 0.45).toInt().toShort()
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
                Thread.sleep(durationMs.toLong() + 40L)
                track.stop()
                track.release()
            } catch (_: Exception) {
                try {
                    val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 80)
                    tg.startTone(toneType, durationMs)
                    handler.postDelayed({ tg.release() }, durationMs.toLong() + 50L)
                } catch (_: Exception) {
                }
            } finally {
                toneBusy.set(false)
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
