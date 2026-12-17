package com.sadiastudio.snakechanger.loading

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import java.util.Random
import kotlin.math.exp
import kotlin.math.sin

class SnakeLoadingController(
    private val context: Context,
    private val onFinished: () -> Unit
) {
    private var loadingAnimator: ValueAnimator? = null
    private var loadingFinished = false

    private var rattleTrack: AudioTrack? = null
    private var rattleThread: Thread? = null
    @Volatile
    private var rattlePlaying = false

    val view: FrameLayout = buildLoadingOverlay()

    private class LoadingCanvasView(ctx: Context) : View(ctx) {
        var elapsedSec = 0f
        var progressPct = 0f

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        private val cyclePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val snakePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val spotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val diamondPath = Path()
        private val viperHeadPath = Path()

        private val snakeC1 = Color.parseColor("#a16207")
        private val snakeC2 = Color.parseColor("#eab308")
        private val snakeSpot = Color.parseColor("#422006")
        private val snakeEye = Color.parseColor("#fde047")
        private val bgTopColor = Color.parseColor("#291d0c")
        private val bgBottomColor = Color.parseColor("#140e05")

        private val showcaseMessages = listOf(
            "RATTLESNAKE • BUZZING RATTLE & DIAMOND SCALES" to snakeC2,
            "15 CLASSIC LEVELS • NEON ARCADE" to Color.parseColor("#00ff88"),
            "30 REAL SNAKE SPECIES • WILD WORLD" to Color.parseColor("#00e5ff"),
            "KING COBRA & BLACK MAMBA" to Color.parseColor("#ffeb3b"),
            "GABOON VIPER & BUSHMASTER" to Color.parseColor("#ff9900"),
            "SPIN WHEEL & CUSTOM SNAKE SHOP" to Color.parseColor("#ffd700")
        )

        private fun dpf(v: Float): Float = v * resources.displayMetrics.density

        private fun smoothPulseAlpha(localProgress: Float): Int {
            val a = when {
                localProgress < 0.25f -> localProgress / 0.25f
                localProgress > 0.75f -> (1f - localProgress) / 0.25f
                else -> 1f
            }
            return (a.coerceIn(0f, 1f) * 255f).toInt()
        }

        private fun easeOutCubic(x: Float): Float {
            val c = x.coerceIn(0f, 1f)
            return 1f - (1f - c) * (1f - c) * (1f - c)
        }

        private fun drawDiamondSpot(canvas: Canvas, x: Float, y: Float, rx: Float, ry: Float) {
            diamondPath.reset()
            diamondPath.moveTo(x, y - ry)
            diamondPath.lineTo(x + rx, y)
            diamondPath.lineTo(x, y + ry)
            diamondPath.lineTo(x - rx, y)
            diamondPath.close()
            canvas.drawPath(diamondPath, spotPaint)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            bgPaint.color = bgBottomColor
            canvas.drawRect(0f, 0f, w, h, bgPaint)
            bgPaint.color = bgTopColor
            canvas.drawRect(0f, 0f, w, h * 0.45f, bgPaint)

            val cx = w * 0.5f

            val titleDrop = easeOutCubic((elapsedSec / 1.0f).coerceIn(0f, 1f))
            val titleAlpha = (titleDrop * 255f).toInt().coerceIn(0, 255)
            val targetTitleY = h * 0.16f
            val currentTitleY = -dpf(45f) + (targetTitleY - (-dpf(45f))) * titleDrop

            titlePaint.color = Color.argb(titleAlpha, 0, 255, 255)
            titlePaint.textSize = dpf(19f)
            canvas.drawText("SNAKE CHANGER SGS", cx, currentTitleY, titlePaint)

            val subDrop = easeOutCubic(((elapsedSec - 0.25f) / 1.0f).coerceIn(0f, 1f))
            val subAlpha = (subDrop * 250f).toInt().coerceIn(0, 250)
            val targetSubY = targetTitleY + dpf(22f)
            val currentSubY = -dpf(25f) + (targetSubY - (-dpf(25f))) * subDrop

            subPaint.color = Color.argb(subAlpha, 255, 235, 59)
            subPaint.textSize = dpf(12.5f)
            canvas.drawText("By SADIA STUDIO", cx, currentSubY, subPaint)

            val logoDrop = easeOutCubic(((elapsedSec - 0.5f) / 1.15f).coerceIn(0f, 1f))
            val logoAlpha = (logoDrop * 255f).toInt().coerceIn(0, 255)
            val logoCenterY = h * 0.36f
            val currentLogoY = (logoCenterY - dpf(55f)) + dpf(55f) * logoDrop
            val logoRadius = dpf(38f)
            val boxSpinAngle = (elapsedSec * 125f) % 360f
            val pulseScale = 0.96f + sin((elapsedSec * 3.5f).toDouble()).toFloat() * 0.04f

            canvas.save()
            canvas.translate(cx, currentLogoY)
            canvas.scale(pulseScale * (0.75f + 0.25f * logoDrop), pulseScale * (0.75f + 0.25f * logoDrop))

            barPaint.style = Paint.Style.FILL
            barPaint.color = Color.argb((logoAlpha * 0.9f).toInt(), 31, 21, 3)
            canvas.drawCircle(0f, 0f, logoRadius - dpf(6f), barPaint)

            canvas.save()
            canvas.rotate(boxSpinAngle)
            val halfBox = logoRadius * 0.92f
            barPaint.style = Paint.Style.STROKE
            barPaint.strokeWidth = dpf(3f)
            barPaint.color = Color.argb(logoAlpha, 255, 215, 0)
            canvas.drawRoundRect(-halfBox, -halfBox, halfBox, halfBox, dpf(10f), dpf(10f), barPaint)

            barPaint.strokeWidth = dpf(2.5f)
            barPaint.color = Color.argb(logoAlpha, 0, 255, 255)
            canvas.drawArc(
                -halfBox - dpf(5f),
                -halfBox - dpf(5f),
                halfBox + dpf(5f),
                halfBox + dpf(5f),
                0f,
                120f,
                false,
                barPaint
            )
            barPaint.color = Color.argb(logoAlpha, 0, 255, 136)
            canvas.drawArc(
                -halfBox - dpf(5f),
                -halfBox - dpf(5f),
                halfBox + dpf(5f),
                halfBox + dpf(5f),
                180f,
                120f,
                false,
                barPaint
            )
            canvas.restore()

            badgePaint.color = Color.argb(logoAlpha, 255, 215, 0)
            badgePaint.textSize = dpf(19f)
            canvas.drawText("SGS", 0f, dpf(6.5f), badgePaint)
            canvas.restore()

            val textAreaY = h * 0.54f
            val slotDuration = 7f / showcaseMessages.size
            val slotIndex = (elapsedSec / slotDuration).toInt().coerceIn(0, showcaseMessages.lastIndex)
            val localPos = ((elapsedSec % slotDuration) / slotDuration).coerceIn(0f, 1f)
            val msgAlpha = smoothPulseAlpha(localPos)
            val floatOffsetY = (1f - easeOutCubic((localPos / 0.25f).coerceIn(0f, 1f))) * dpf(6f)
            val (msgText, msgCol) = showcaseMessages[slotIndex]

            val pillW = minOf(w - dpf(36f), dpf(315f))
            val pillH = dpf(28f)
            barPaint.style = Paint.Style.FILL
            barPaint.color = Color.argb((msgAlpha * 0.48f).toInt(), 24, 18, 8)
            canvas.drawRoundRect(
                cx - pillW * 0.5f,
                textAreaY + floatOffsetY - pillH * 0.68f,
                cx + pillW * 0.5f,
                textAreaY + floatOffsetY + pillH * 0.32f,
                dpf(12f),
                dpf(12f),
                barPaint
            )

            cyclePaint.color = Color.argb(
                msgAlpha,
                Color.red(msgCol),
                Color.green(msgCol),
                Color.blue(msgCol)
            )
            cyclePaint.textSize = dpf(11.5f)
            canvas.drawText(msgText, cx, textAreaY + floatOffsetY, cyclePaint)

            val barW = minOf(w - dpf(48f), dpf(270f))
            val barH = dpf(11f)
            val barLeft = (w - barW) * 0.5f
            val barTop = h * 0.72f
            val pct = (progressPct / 100f).coerceIn(0f, 1f)

            subPaint.color = Color.WHITE
            subPaint.textSize = dpf(11f)
            canvas.drawText("Loading Game... ${progressPct.toInt()}%", cx, barTop - dpf(14f), subPaint)

            barPaint.style = Paint.Style.FILL
            barPaint.color = Color.parseColor("#1c1509")
            canvas.drawRoundRect(barLeft, barTop, barLeft + barW, barTop + barH, dpf(6f), dpf(6f), barPaint)

            if (pct > 0.01f) {
                barPaint.color = Color.parseColor("#00ff88")
                canvas.drawRoundRect(barLeft, barTop, barLeft + barW * pct, barTop + barH, dpf(6f), dpf(6f), barPaint)
            }

            val midSpawnY = h * 0.45f
            val barAttachY = barTop - dpf(5f)
            val descendProgress = easeOutCubic((elapsedSec / 1.3f).coerceIn(0f, 1f))
            val baseSnakeY = midSpawnY + (barAttachY - midSpawnY) * descendProgress

            val runStartX = barLeft
            val runEndX = barLeft + barW
            val alongBarX = runStartX + (runEndX - runStartX) * pct
            val initialX = cx * (1f - descendProgress) + alongBarX * descendProgress
            val currentSnakeY = baseSnakeY + sin((pct * 18.0)).toFloat() * dpf(4.5f) * descendProgress

            val mergeFactor = ((pct - 0.84f) / 0.16f).coerceIn(0f, 1f)
            val finalHeadX = initialX * (1f - mergeFactor) + cx * mergeFactor
            val finalHeadY = currentSnakeY * (1f - mergeFactor) + currentLogoY * mergeFactor

            val bodyRadius = dpf(6.8f) * (1f - mergeFactor * 0.35f)
            val segments = 15
            spotPaint.style = Paint.Style.FILL
            spotPaint.color = snakeSpot

            for (s in segments downTo 1) {
                val fracBack = s.toFloat() / segments.toFloat()
                val segDist = fracBack * dpf(48f) * (1f - mergeFactor * 0.65f)
                val wave = sin((elapsedSec * 15.0) - s * 0.65).toFloat() * dpf(5.5f) * (1f - mergeFactor * 0.7f)
                val sx = finalHeadX - segDist
                val sy = finalHeadY + wave

                val isRattleSegment = s >= segments - 2
                val radius = when {
                    isRattleSegment -> dpf(3.4f) * (1f - mergeFactor * 0.35f)
                    else -> bodyRadius * (1f - fracBack * 0.35f)
                }

                snakePaint.style = Paint.Style.FILL
                snakePaint.color = when {
                    isRattleSegment -> snakeC2
                    s % 2 == 0 -> snakeC2
                    else -> snakeC1
                }
                canvas.drawCircle(sx, sy, radius, snakePaint)

                if (!isRattleSegment && s % 2 == 1) {
                    drawDiamondSpot(canvas, sx, sy, radius * 0.65f, radius * 0.55f)
                }
            }

            val headW = dpf(9.5f) * (1f - mergeFactor * 0.35f)
            val headH = dpf(7.5f) * (1f - mergeFactor * 0.35f)
            viperHeadPath.reset()
            viperHeadPath.moveTo(finalHeadX + headW, finalHeadY)
            viperHeadPath.lineTo(finalHeadX - headW * 0.45f, finalHeadY - headH)
            viperHeadPath.lineTo(finalHeadX - headW * 0.8f, finalHeadY)
            viperHeadPath.lineTo(finalHeadX - headW * 0.45f, finalHeadY + headH)
            viperHeadPath.close()

            snakePaint.style = Paint.Style.FILL
            snakePaint.color = snakeC2
            canvas.drawPath(viperHeadPath, snakePaint)

            drawDiamondSpot(canvas, finalHeadX - headW * 0.1f, finalHeadY, headW * 0.32f, headH * 0.35f)

            eyePaint.color = snakeEye
            canvas.drawCircle(finalHeadX + headW * 0.12f, finalHeadY - headH * 0.42f, dpf(1.7f), eyePaint)
            canvas.drawCircle(finalHeadX + headW * 0.12f, finalHeadY + headH * 0.42f, dpf(1.7f), eyePaint)

            subPaint.color = Color.argb(220, 195, 175, 130)
            subPaint.textSize = dpf(10f)
            canvas.drawText("Developer: HR", cx, h - dpf(24f), subPaint)
        }
    }

    private fun buildLoadingOverlay(): FrameLayout {
        val overlay = FrameLayout(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.parseColor("#140e05"))
            visibility = View.VISIBLE
            isClickable = true
            isFocusable = true
        }
        overlay.addView(LoadingCanvasView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            elapsedSec = 0f
            progressPct = 0f
        })
        return overlay
    }

    private fun startRattleSound() {
        stopRattleSound()
        try {
            val sampleRate = 44100
            val minBuffer = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuffer <= 0) return

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(minBuffer, 4096))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            rattleTrack = track
            rattlePlaying = true
            track.play()

            rattleThread = Thread {
                val buffer = ShortArray(512)
                val rnd = Random()
                val clickRateHz = 44.0
                val periodSec = 1.0 / clickRateHz
                var sampleIndex = 0L

                while (rattlePlaying) {
                    for (i in buffer.indices) {
                        val t = (sampleIndex + i).toDouble() / sampleRate
                        val phase = (t % periodSec) / periodSec
                        val clickEnv = if (phase < 0.35) exp(-18.0 * (phase / 0.35)) else 0.0
                        val bandNoise = rnd.nextDouble() * 2.0 - 1.0
                        val shellHarmonic = sin(2.0 * Math.PI * 4100.0 * t) * 0.35 +
                            sin(2.0 * Math.PI * 6200.0 * t) * 0.20
                        val sample = (bandNoise * 0.65 + shellHarmonic) * clickEnv
                        buffer[i] = (sample * 14000.0)
                            .coerceIn(-32767.0, 32767.0)
                            .toInt()
                            .toShort()
                    }
                    sampleIndex += buffer.size
                    try {
                        if (!rattlePlaying) break
                        track.write(buffer, 0, buffer.size)
                    } catch (_: Exception) {
                        break
                    }
                }
            }.apply {
                isDaemon = true
                start()
            }
        } catch (_: Exception) {
            stopRattleSound()
        }
    }

    private fun stopRattleSound() {
        rattlePlaying = false
        try {
            rattleThread?.interrupt()
        } catch (_: Exception) {
        }
        rattleThread = null

        val track = rattleTrack
        rattleTrack = null
        if (track != null) {
            try {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.stop()
                }
            } catch (_: Exception) {
            }
            try {
                track.release()
            } catch (_: Exception) {
            }
        }
    }

    fun start() {
        loadingFinished = false
        loadingAnimator?.cancel()
        val canvasView = view.getChildAt(0) as? LoadingCanvasView
        canvasView?.elapsedSec = 0f
        canvasView?.progressPct = 0f
        canvasView?.invalidate()
        startRattleSound()

        loadingAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 7000L
            interpolator = LinearInterpolator()
            addUpdateListener { anim ->
                if (loadingFinished) return@addUpdateListener
                val frac = anim.animatedValue as Float
                canvasView?.elapsedSec = frac * 7f
                canvasView?.progressPct = frac * 100f
                canvasView?.invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (!loadingFinished) finish()
                }
            })
            start()
        }
    }

    fun finish() {
        if (loadingFinished) return
        loadingFinished = true
        stopRattleSound()
        loadingAnimator?.cancel()
        view.animate()
            .alpha(0f)
            .setDuration(250L)
            .withEndAction {
                view.visibility = View.GONE
                view.alpha = 1f
                onFinished()
            }
            .start()
    }

    fun release() {
        loadingFinished = true
        stopRattleSound()
        loadingAnimator?.cancel()
        loadingAnimator = null
    }
}
