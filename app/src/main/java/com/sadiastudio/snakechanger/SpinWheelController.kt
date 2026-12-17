package com.sadiastudio.snakechanger.spinwheel

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale
import kotlin.random.Random

class SpinWheelController(
    private val context: Context,
    private val prefs: SharedPreferences,
    private val getCurrentCoins: () -> Int,
    private val onAddCoins: (Int) -> Unit,
    private val onShowAdThenRun: (() -> Unit) -> Unit
) {
    private val uiHandler = Handler(Looper.getMainLooper())
    private var wheelAnimator: ValueAnimator? = null
    private var countdownRunnable: Runnable? = null
    private var preSpinRunnable: Runnable? = null

    private val maxSpinsPerHour = 3
    private val oneHourMs = 60L * 60L * 1000L
    private val wheelRewardChoices = listOf(500, 700, 1000)

    private var isBusy = false

    private fun dp(value: Int): Int {
        return (value * context.resources.displayMetrics.density).toInt()
    }

    private fun formatRemainingDuration(remainingMs: Long): String {
        val totalSec = (remainingMs.coerceAtLeast(0L)) / 1000L
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        return String.format(Locale.US, "%02d:%02d", mins, secs)
    }

    fun stopTimersAndAnimations() {
        wheelAnimator?.cancel()
        wheelAnimator = null

        countdownRunnable?.let { uiHandler.removeCallbacks(it) }
        countdownRunnable = null

        preSpinRunnable?.let { uiHandler.removeCallbacks(it) }
        preSpinRunnable = null

        isBusy = false
    }

    fun release() {
        stopTimersAndAnimations()
    }

    fun buildView(): View {
        stopTimersAndAnimations()

        val wrap = LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(12), dp(10), dp(12), dp(12))
        }

        // আকর্ষণীয় নতুন লাইন
        val promoLineText = TextView(context).apply {
            text = "⚡ Watch Ad & Spin to Win Lucky Coins! (500 / 700 / 1000) ⚡"
            setTextColor(Color.parseColor("#ffeb3b"))
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(6), dp(8), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1a132b"))
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), Color.parseColor("#ff00ff"))
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(8)
            }
        }
        wrap.addView(promoLineText)

        // ১ ঘণ্টার কাউন্টডাউন টাইমার
        val timerText = TextView(context).apply {
            text = ""
            setTextColor(Color.parseColor("#ff5555"))
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(6))
            visibility = View.GONE
        }
        wrap.addView(timerText)

        // অবশিষ্ট স্পিনের তথ্য
        val limitInfoText = TextView(context).apply {
            text = ""
            setTextColor(Color.CYAN)
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(8))
        }
        wrap.addView(limitInfoText)

        // স্পিন হুইল ক্যানভাস
        val wheelView = object : View(context) {
            var angleDeg = 0f
            private val slicePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
            private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                typeface = Typeface.DEFAULT_BOLD
            }
            private val colors = listOf(
                Color.CYAN,
                Color.MAGENTA,
                Color.WHITE,
                Color.YELLOW,
                Color.parseColor("#00ff88"),
                Color.parseColor("#ff9900")
            )
            private val labels = listOf("500", "700", "1000", "500", "700", "1000")

            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                val cx = width * 0.5f
                val cy = height * 0.5f
                val radius = minOf(width, height) * 0.45f

                canvas.save()
                canvas.rotate(angleDeg, cx, cy)
                for (i in 0 until 6) {
                    slicePaint.color = colors[i]
                    canvas.drawArc(
                        cx - radius, cy - radius, cx + radius, cy + radius,
                        i * 60f, 60f, true, slicePaint
                    )
                    val midRad = Math.toRadians((i * 60 + 30).toDouble())
                    val lx = cx + (Math.cos(midRad) * radius * 0.62f).toFloat()
                    val ly = cy + (Math.sin(midRad) * radius * 0.62f).toFloat()
                    labelPaint.color = Color.BLACK
                    labelPaint.textSize = 24f
                    canvas.drawText(labels[i], lx, ly + 8f, labelPaint)
                }
                canvas.restore()

                slicePaint.color = Color.BLACK
                canvas.drawCircle(cx, cy, radius * 0.22f, slicePaint)
                labelPaint.color = Color.CYAN
                labelPaint.textSize = 22f
                canvas.drawText("SGS", cx, cy + 7f, labelPaint)
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(dp(180), dp(180)).apply {
                bottomMargin = dp(10)
            }
        }
        wrap.addView(wheelView)

        // ১-২-৩ কাউন্টডাউন ও ফলাফলের লেখা
        val resultText = TextView(context).apply {
            text = "Current Coins: ${getCurrentCoins()}"
            setTextColor(Color.parseColor("#00ff88"))
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(10))
        }
        wrap.addView(resultText)

        val spinBtn = Button(context).apply {
            text = "SPIN WHEEL (+500 / 700 / 1000)"
            setTextColor(Color.BLACK)
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(18), dp(8), dp(18), dp(8))
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.CYAN, Color.MAGENTA)
            ).apply { cornerRadius = dp(24).toFloat() }
        }

        fun refreshSpinLimitUi(showExpiredNoticeOnClick: Boolean = false) {
            val now = System.currentTimeMillis()
            var spinsUsed = prefs.getInt("spin_ad_count", 0)
            var cooldownEnd = prefs.getLong("spin_cooldown_end_ms", 0L)

            if (cooldownEnd > 0L && now >= cooldownEnd) {
                spinsUsed = 0
                cooldownEnd = 0L
                prefs.edit()
                    .putInt("spin_ad_count", 0)
                    .putLong("spin_cooldown_end_ms", 0L)
                    .apply()
            }

            val isLocked = spinsUsed >= maxSpinsPerHour && cooldownEnd > now
            if (isLocked) {
                val rem = cooldownEnd - now
                timerText.visibility = View.VISIBLE
                timerText.text = "Next Spin In: ${formatRemainingDuration(rem)}"
                limitInfoText.text = "Ad Limit Reached: $maxSpinsPerHour/$maxSpinsPerHour Used"
                spinBtn.isEnabled = false
                spinBtn.alpha = 0.55f
                if (showExpiredNoticeOnClick) {
                    resultText.setTextColor(Color.parseColor("#ff5555"))
                    resultText.text = "Spin limit reached! Try again after 1 hour."
                }
            } else {
                countdownRunnable?.let { uiHandler.removeCallbacks(it) }
                countdownRunnable = null
                timerText.visibility = View.GONE
                val left = (maxSpinsPerHour - spinsUsed).coerceAtLeast(0)
                limitInfoText.text = "Spins Left: $left/$maxSpinsPerHour (1 Hour Limit)"
                if (!isBusy) {
                    spinBtn.isEnabled = true
                    spinBtn.alpha = 1f
                }
            }
        }

        fun startCountdownLoop() {
            countdownRunnable?.let { uiHandler.removeCallbacks(it) }
            val tick = object : Runnable {
                override fun run() {
                    val now = System.currentTimeMillis()
                    val cooldownEnd = prefs.getLong("spin_cooldown_end_ms", 0L)
                    if (cooldownEnd > now) {
                        timerText.visibility = View.VISIBLE
                        timerText.text = "Next Spin In: ${formatRemainingDuration(cooldownEnd - now)}"
                        spinBtn.isEnabled = false
                        spinBtn.alpha = 0.55f
                        uiHandler.postDelayed(this, 1000L)
                    } else {
                        prefs.edit()
                            .putInt("spin_ad_count", 0)
                            .putLong("spin_cooldown_end_ms", 0L)
                            .apply()
                        timerText.visibility = View.GONE
                        resultText.setTextColor(Color.parseColor("#00ff88"))
                        resultText.text = "Current Coins: ${getCurrentCoins()}"
                        refreshSpinLimitUi(showExpiredNoticeOnClick = false)
                    }
                }
            }
            countdownRunnable = tick
            uiHandler.post(tick)
        }

        fun actuallySpinWheel() {
            resultText.setTextColor(Color.parseColor("#00ff88"))
            resultText.text = "Spinning..."
            val reward = wheelRewardChoices[Random.nextInt(wheelRewardChoices.size)]
            val startAngle = wheelView.angleDeg % 360f
            val targetAngle = startAngle + 1440f + Random.nextInt(360).toFloat()

            wheelAnimator?.cancel()
            wheelAnimator = ValueAnimator.ofFloat(startAngle, targetAngle).apply {
                duration = 2200L
                interpolator = DecelerateInterpolator()
                addUpdateListener { anim ->
                    wheelView.angleDeg = anim.animatedValue as Float
                    wheelView.invalidate()
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        onAddCoins(reward)
                        isBusy = false

                        val currentUsed = prefs.getInt("spin_ad_count", 0) + 1
                        if (currentUsed >= maxSpinsPerHour) {
                            val endTime = System.currentTimeMillis() + oneHourMs
                            prefs.edit()
                                .putInt("spin_ad_count", maxSpinsPerHour)
                                .putLong("spin_cooldown_end_ms", endTime)
                                .apply()
                            resultText.setTextColor(Color.parseColor("#ffeb3b"))
                            resultText.text = "Won +$reward Coins! 3 spins used - 1 hour timer started."
                            refreshSpinLimitUi(showExpiredNoticeOnClick = false)
                            startCountdownLoop()
                        } else {
                            prefs.edit().putInt("spin_ad_count", currentUsed).apply()
                            resultText.text = "Won +$reward Coins! Total: ${getCurrentCoins()}"
                            refreshSpinLimitUi(showExpiredNoticeOnClick = false)
                        }
                    }
                })
                start()
            }
        }

        // বাটন চাপার সাথে সাথেই 1 -> 2 -> 3 কাউন্ট, তারপর হুইল ঘোরা
        fun startOneTwoThreeThenSpin() {
            preSpinRunnable?.let { uiHandler.removeCallbacks(it) }
            val counts = listOf("1...", "2...", "3...")
            var idx = 0

            resultText.setTextColor(Color.CYAN)
            resultText.textSize = 16f

            val stepRunner = object : Runnable {
                override fun run() {
                    if (idx < counts.size) {
                        resultText.text = counts[idx]
                        idx++
                        preSpinRunnable = this
                        uiHandler.postDelayed(this, 550L)
                    } else {
                        preSpinRunnable = null
                        resultText.textSize = 12.5f
                        actuallySpinWheel()
                    }
                }
            }
            stepRunner.run()
        }

        spinBtn.setOnClickListener {
            val now = System.currentTimeMillis()
            val spinsUsed = prefs.getInt("spin_ad_count", 0)
            val cooldownEnd = prefs.getLong("spin_cooldown_end_ms", 0L)

            if (spinsUsed >= maxSpinsPerHour && cooldownEnd > now) {
                refreshSpinLimitUi(showExpiredNoticeOnClick = true)
                startCountdownLoop()
                return@setOnClickListener
            }

            isBusy = true
            spinBtn.isEnabled = false
            spinBtn.alpha = 0.6f

            onShowAdThenRun {
                startOneTwoThreeThenSpin()
            }
        }

        refreshSpinLimitUi(showExpiredNoticeOnClick = false)
        if (prefs.getLong("spin_cooldown_end_ms", 0L) > System.currentTimeMillis()) {
            startCountdownLoop()
        }

        wrap.addView(spinBtn)
        return wrap
    }
}
