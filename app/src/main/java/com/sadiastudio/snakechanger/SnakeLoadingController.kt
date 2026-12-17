package com.sadiastudio.snakechanger.loading

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import java.util.Random
import kotlin.math.sin

class SnakeLoadingController(
    private val context: Context,
    private val onFinished: () -> Unit
) {
    private var loadingAnimator: ValueAnimator? = null
    private var loadingFinished = false

    // --- Rattle Sound (Procedural AudioTrack, No External MP3) ---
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
        }
        private val midPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        private val cyclePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val snakePaint = Paint(Paint.ANTI_ALIAS_FLAG)

        private val dotColors = intArrayOf(
            Color.parseColor("#00ff88"),
            Color.CYAN,
            Color.parseColor("#ff3366"),
            Color.parseColor("#ffeb3b"),
            Color.parseColor("#ff9900")
        )
        private val sevenDeadlySnakes = listOf(
            "KING COBRA",
            "BLACK MAMBA",
            "GABOON VIPER",
            "BUSHMASTER",
            "MOJAVE RATTLER",
            "HORNED VIPER",
            "COPPERHEAD"
        )

        private fun dpf(v: Float): Float = v * resources.displayMetrics.density

        private fun fadeAlpha(elapsed: Float, start: Float, end: Float, fadeSec: Float = 0.2f): Int {
            val a = when {
                elapsed < start + fadeSec -> (elapsed - start) / fadeSec
                elapsed > end - fadeSec -> (end - elapsed) / fadeSec
                else -> 1f
            }
            return (a.coerceIn(0f, 1f) * 255f).toInt()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            bgPaint.color = Color.BLACK
            canvas.drawRect(0f, 0f, w, h, bgPaint)
            if (elapsedSec < 1f) return

            val cx = w * 0.5f
            val topAlpha = ((elapsedSec - 1f).coerceIn(0f, 1f) * 255f).toInt()

            // TOP HEADER
            titlePaint.color = Color.argb(topAlpha, 0, 255, 255)
            titlePaint.textSize = dpf(12f)
            canvas.drawText("SNAKE CHANGER SGS", cx, dpf(42f), titlePaint)

            subPaint.color = Color.argb(topAlpha, 160, 175, 195)
            subPaint.textSize = dpf(9.5f)
            canvas.drawText("By SATHIYA STUDIO", cx, dpf(57f), subPaint)

            val centerY = h * 0.36f

            // 2-3s CLASSIC SNAKE
            if (elapsedSec >= 2f && elapsedSec < 3f) {
                val alpha = fadeAlpha(elapsedSec, 2f, 3f)
                midPaint.color = Color.argb(alpha, 0, 255, 136)
                midPaint.textSize = dpf(18f)
                canvas.drawText("CLASSIC SNAKE", cx, centerY - dpf(16f), midPaint)

                val colorIdx = ((elapsedSec - 2f) * 10f).toInt() % dotColors.size
                for (i in -2..2) {
                    val dx = cx + i * dpf(18f)
                    val dy = centerY + dpf(12f) + sin((elapsedSec * 12f + i).toDouble()).toFloat() * dpf(5f)
                    snakePaint.color = dotColors[(colorIdx + i + dotColors.size) % dotColors.size]
                    snakePaint.alpha = alpha
                    canvas.drawCircle(dx, dy, if (i == 2) dpf(6.5f) else dpf(5f), snakePaint)
                }
                snakePaint.alpha = 255
            }
            // 3-5s REAL SNAKE WORLD
            else if (elapsedSec >= 3f && elapsedSec < 5f) {
                val alpha = fadeAlpha(elapsedSec, 3f, 5f)
                midPaint.color = Color.argb(alpha, 0, 229, 255)
                midPaint.textSize = dpf(17f)
                canvas.drawText("REAL SNAKE WORLD", cx, centerY - dpf(10f), midPaint)
            }
            // 5-7s GOLDEN SGS LOGO
            else if (elapsedSec >= 5f) {
                val logoBoxSize = dpf(74f)
                val logoLeft = cx - logoBoxSize * 0.5f
                val logoTop = centerY - logoBoxSize * 0.5f - dpf(8f)

                barPaint.style = Paint.Style.FILL
                barPaint.color = Color.parseColor("#241904")
                canvas.drawRoundRect(
                    logoLeft,
                    logoTop,
                    logoLeft + logoBoxSize,
                    logoTop + logoBoxSize,
                    dpf(16f),
                    dpf(16f),
                    barPaint
                )

                val pulse = 0.9f + sin((elapsedSec * 4f).toDouble()).toFloat() * 0.1f
                barPaint.style = Paint.Style.STROKE
                barPaint.strokeWidth = dpf(2.5f) * pulse
                barPaint.color = Color.parseColor("#ffd700")
                canvas.drawRoundRect(
                    logoLeft,
                    logoTop,
                    logoLeft + logoBoxSize,
                    logoTop + logoBoxSize,
                    dpf(16f),
                    dpf(16f),
                    barPaint
                )

                midPaint.color = Color.parseColor("#ffd700")
                midPaint.textSize = dpf(20f)
                canvas.drawText("SGS", cx, logoTop + logoBoxSize * 0.62f, midPaint)
            }

            // BOTTOM ROTATING TEXT
            val cycleY = h * 0.63f
            if (elapsedSec >= 2f && elapsedSec < 3f) {
                val colors = listOf(
                    "RED COLOR" to Color.parseColor("#ff3b5c"),
                    "GREEN COLOR" to Color.parseColor("#22ff66"),
                    "YELLOW COLOR" to Color.parseColor("#ffeb3b"),
                    "BLUE COLOR" to Color.CYAN
                )
                val progress = (elapsedSec - 2f) * 2f
                val idx = progress.toInt() % colors.size
                val local = progress % 1f
                val (label, col) = colors[idx]
                val a = when {
                    local < 0.2f -> (local / 0.2f * 255).toInt()
                    local > 0.8f -> ((1f - local) / 0.2f * 255).toInt()
                    else -> 255
                }.coerceIn(0, 255)
                cyclePaint.color = Color.argb(a, Color.red(col), Color.green(col), Color.blue(col))
                cyclePaint.textSize = dpf(13f)
                canvas.drawText(label, cx, cycleY, cyclePaint)
            } else if (elapsedSec >= 3f && elapsedSec < 5f) {
                val progress = ((elapsedSec - 3f) / 2f) * sevenDeadlySnakes.size
                val idx = progress.toInt().coerceIn(0, sevenDeadlySnakes.lastIndex)
                val local = progress % 1f
                val a = when {
                    local < 0.25f -> (local / 0.25f * 255).toInt()
                    local > 0.75f -> ((1f - local) / 0.25f * 255).toInt()
                    else -> 255
                }.coerceIn(0, 255)
                cyclePaint.color = Color.argb(a, 255, 235, 59)
                cyclePaint.textSize = dpf(14f)
                canvas.drawText(sevenDeadlySnakes[idx], cx, cycleY, cyclePaint)
            } else if (elapsedSec >= 5f) {
                val pulse = 0.75f + (sin((elapsedSec * 5f).toDouble()).toFloat() * 0.5f + 0.5f) * 0.25f
                val a = (pulse * 255).toInt().coerceIn(140, 255)
                cyclePaint.color = Color.argb(a, 255, 215, 0)
                cyclePaint.textSize = dpf(13f)
                canvas.drawText("GET READY", cx, cycleY, cyclePaint)
            }

            // PROGRESS BAR
            val barW = minOf(w - dpf(48f), dpf(260f))
            val barH = dpf(10f)
            val barLeft = (w - barW) * 0.5f
            val barTop = cycleY + dpf(26f)
            val pct = (progressPct / 100f).coerceIn(0f, 1f)

            subPaint.color = Color.WHITE
            subPaint.textSize = dpf(10f)
            canvas.drawText("Starting... ${progressPct.toInt()}%", cx, barTop - dpf(8f), subPaint)

            barPaint.style = Paint.Style.FILL
            barPaint.color = Color.parseColor("#1c2230")
            canvas.drawRoundRect(barLeft, barTop, barLeft + barW, barTop + barH, dpf(5f), dpf(5f), barPaint)
            if (pct > 0.01f) {
                barPaint.color = Color.parseColor("#00ff88")
                canvas.drawRoundRect(barLeft, barTop, barLeft + barW * pct, barTop + barH, dpf(5f), dpf(5f), barPaint)
            }

            // FLYING RATTLESNAKE
            val logoTargetX = cx + dpf(28f)
            val logoTargetY = centerY - dpf(8f)
            val barRunX = barLeft + barW * pct
            val barRunY = barTop - dpf(8f)
            val blendToLogo = ((pct - 0.82f) / 0.18f).coerceIn(0f, 1f)
            val liftArc = if (pct in 0.25f..0.85f) {
                sin(((pct - 0.25f) / 0.60f) * Math.PI).toFloat() * dpf(26f)
            } else {
                0f
            }

            val snakeX = barRunX * (1f - blendToLogo) + logoTargetX * blendToLogo
            val snakeY = (barRunY - liftArc) * (1f - blendToLogo) + logoTargetY * blendToLogo

            for (t in 1..6) {
                val tPct = (pct - t * 0.022f).coerceIn(0f, 1f)
                val tLift = if (tPct in 0.25f..0.85f) {
                    sin(((tPct - 0.25f) / 0.60f) * Math.PI).toFloat() * dpf(26f)
                } else {
                    0f
                }
                val shake = sin((elapsedSec * 40f + t * 1.5).toDouble()).toFloat() * dpf(1.2f)
                val tx = (barLeft + barW * tPct) * (1f - blendToLogo) + (logoTargetX - t * dpf(4f)) * blendToLogo
                val ty = (barTop - dpf(8f) - tLift + shake) * (1f - blendToLogo) +
                    (logoTargetY + t * dpf(2f) + shake * 0.5f) * blendToLogo
                snakePaint.color = if (t % 2 == 0) {
                    Color.parseColor("#eab308")
                } else {
                    Color.parseColor("#a16207")
                }
                canvas.drawCircle(tx, ty, maxOf(dpf(1.8f), dpf(5f) - t * dpf(0.6f)), snakePaint)
            }

            snakePaint.color = Color.parseColor("#eab308")
            canvas.drawCircle(snakeX, snakeY, dpf(6f), snakePaint)
            snakePaint.color = Color.parseColor("#422006")
            canvas.drawCircle(snakeX + dpf(2f), snakeY - dpf(1.5f), dpf(1.2f), snakePaint)

            // BOTTOM CREDIT
            subPaint.color = Color.argb(topAlpha, 130, 145, 165)
            subPaint.textSize = dpf(9f)
            canvas.drawText("Developer: HABIBUR RAHMAN", cx, h - dpf(22f), subPaint)
        }
    }

    private fun buildLoadingOverlay(): FrameLayout {
        val overlay = FrameLayout(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.BLACK)
            visibility = View.VISIBLE
            isClickable = true
            isFocusable = true
        }
        overlay.addView(LoadingCanvasView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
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
                .setBufferSizeInBytes(maxOf(minBuffer, 2048))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            rattleTrack = track
            rattlePlaying = true
            track.play()

            rattleThread = Thread {
                val buffer = ShortArray(512)
                val rnd = Random()
                var tick = 0
                while (rattlePlaying) {
                    tick++
                    val burstActive = (tick % 6) < 4
                    for (i in buffer.indices) {
                        buffer[i] = if (burstActive) {
                            ((rnd.nextFloat() * 2f - 1f) * 6500f).toInt().toShort()
                        } else {
                            0
                        }
                    }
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
            .setDuration(200L)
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
