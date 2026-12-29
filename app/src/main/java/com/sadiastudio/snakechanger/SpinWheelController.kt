package com.sadiastudio.snakechanger.spinwheel

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

class SpinWheelController(
    private val context: Context,
    private val prefs: SharedPreferences,
    private val getCurrentCoins: () -> Int,
    private val onAddCoins: (Int) -> Unit
) {
    private val uiHandler = Handler(Looper.getMainLooper())
    private var wheelAnimator: ValueAnimator? = null
    private var countdownRunnable: Runnable? = null
    private var preSpinRunnable: Runnable? = null
    private var sparkRunnable: Runnable? = null
    private var adDialog: Dialog? = null
    private var adWebView: WebView? = null
    private var resultTextRef: TextView? = null
    private var spinStarted = false
    private var isBusy = false
    private val maxSpinsPerHour = 3
    private val oneHourMs = 60L * 60L * 1000L

    private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    private fun formatRemaining(remMs: Long): String {
        val s = remMs.coerceAtLeast(0) / 1000
        return String.format(Locale.US, "%02d:%02d", s / 60, s % 60)
    }

    fun stopTimersAndAnimations() {
        wheelAnimator?.cancel()
        wheelAnimator = null
        countdownRunnable?.let { uiHandler.removeCallbacks(it) }
        countdownRunnable = null
        preSpinRunnable?.let { uiHandler.removeCallbacks(it) }
        preSpinRunnable = null
        sparkRunnable?.let { uiHandler.removeCallbacks(it) }
        sparkRunnable = null
        uiHandler.removeCallbacksAndMessages(null)
        try {
            adWebView?.stopLoading()
            adWebView?.destroy()
        } catch (_: Throwable) {
        }
        adWebView = null
        try {
            if (adDialog?.isShowing == true) adDialog?.dismiss()
        } catch (_: Throwable) {
        }
        adDialog = null
        resultTextRef?.textSize = 12.5f
        spinStarted = false
        isBusy = false
    }

    fun release() = stopTimersAndAnimations()

    private fun playRattleSound() {
        if (!prefs.getBoolean("soundOn", true)) return
        Thread {
            var track: AudioTrack? = null
            try {
                val rate = 44100
                val dur = 0.85
                val total = (rate * dur).toInt()
                val buf = ShortArray(total)
                val rnd = java.util.Random()
                val pulseRateHz = 36.0
                val pulsePeriod = 1.0 / pulseRateHz
                for (i in 0 until total) {
                    val t = i.toDouble() / rate
                    val phaseInPulse = (t % pulsePeriod) / pulsePeriod
                    val grainEnv = exp(-14.0 * phaseInPulse)
                    val overallFade = exp(-2.2 * t)
                    val metallicTone = sin(2.0 * Math.PI * (3400.0 + 700.0 * sin(2.0 * Math.PI * 55.0 * t)) * t)
                    val dryNoise = (rnd.nextDouble() * 2.0 - 1.0)
                    val sample = (dryNoise * 0.72 + metallicTone * 0.28) * grainEnv * overallFade
                    buf[i] = (sample * 24000.0).coerceIn(-32767.0, 32767.0).toInt().toShort()
                }
                track = AudioTrack(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                    AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
                    buf.size * 2, AudioTrack.MODE_STATIC, 0
                )
                track.write(buf, 0, buf.size)
                track.play()
                Thread.sleep((dur * 1000).toLong() + 80L)
            } catch (_: Throwable) {
            } finally {
                try { track?.stop(); track?.release() } catch (_: Throwable) {}
            }
        }.start()
    }

    fun buildView(): View {
        stopTimersAndAnimations()
        val wrap = LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(12), dp(10), dp(12), dp(12))
        }
        val promo = TextView(context).apply {
            text = "Spin Free to Win Lucky Coins! (500 / 700 / 1000)"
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
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        }
        wrap.addView(promo)
        val timerText = TextView(context).apply {
            setTextColor(Color.parseColor("#ff5555"))
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(6))
            visibility = View.GONE
        }
        wrap.addView(timerText)
        val limitInfo = TextView(context).apply {
            setTextColor(Color.CYAN)
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(8))
        }
        wrap.addView(limitInfo)
        val pointer = TextView(context).apply {
            text = "▼"
            setTextColor(Color.parseColor("#ff2d55"))
            textSize = 22f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(-6) }
        }
        wrap.addView(pointer)

        data class Particle(var x: Float, var y: Float, var vx: Float, var vy: Float, var life: Int, var color: Int, var size: Float)
        val particles = mutableListOf<Particle>()

        val wheelView = object : View(context) {
            var angleDeg = 0f
            private val slicePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
            private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4f; color = Color.WHITE }
            private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
            private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = dp(6).toFloat(); color = Color.parseColor("#FFD700") }
            private val colors = listOf(Color.CYAN, Color.MAGENTA, Color.WHITE, Color.YELLOW, Color.parseColor("#00ff88"), Color.parseColor("#ff9900"))
            private val labels = listOf("500", "700", "1000", "500", "700", "1000")
            override fun onDraw(c: Canvas) {
                super.onDraw(c)
                val cx = width * 0.5f
                val cy = height * 0.5f
                val r = minOf(width, height) * 0.46f
                c.save()
                c.rotate(angleDeg, cx, cy)
                for (i in 0 until 6) {
                    slicePaint.color = colors[i]
                    c.drawArc(cx - r, cy - r, cx + r, cy + r, i * 60f, 60f, true, slicePaint)
                    c.drawArc(cx - r, cy - r, cx + r, cy + r, i * 60f, 60f, true, strokePaint)
                    val rad = Math.toRadians((i * 60 + 30).toDouble())
                    labelPaint.color = Color.BLACK
                    labelPaint.textSize = dp(16).toFloat()
                    c.drawText(labels[i], cx + (cos(rad) * r * 0.62f).toFloat(), cy + (sin(rad) * r * 0.62f).toFloat() + dp(5), labelPaint)
                }
                c.restore()
                c.drawCircle(cx, cy, r + dp(4), ringPaint)
                slicePaint.color = Color.parseColor("#120a24")
                c.drawCircle(cx, cy, r * 0.24f, slicePaint)
                c.drawCircle(cx, cy, r * 0.24f, strokePaint)
                labelPaint.color = Color.CYAN
                labelPaint.textSize = dp(15).toFloat()
                c.drawText("SGS", cx, cy + dp(5), labelPaint)
            }
        }

        val sparkView = object : View(context) {
            private val p = Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(c: Canvas) {
                super.onDraw(c)
                for (pt in particles) {
                    p.color = pt.color
                    p.alpha = (pt.life * 255 / 60).coerceIn(0, 255)
                    c.drawCircle(pt.x, pt.y, pt.size, p)
                }
            }
        }

        val wheelBox = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(210), dp(210)).apply { bottomMargin = dp(10) }
            addView(wheelView, FrameLayout.LayoutParams(dp(210), dp(210)))
            addView(sparkView, FrameLayout.LayoutParams(dp(210), dp(210)))
        }
        wrap.addView(wheelBox)

        fun startSparkBurst() {
            particles.clear()
            val cols = listOf(Color.YELLOW, Color.CYAN, Color.MAGENTA, Color.parseColor("#00ff88"), Color.parseColor("#ff9900"), Color.WHITE)
            val cx = dp(105).toFloat()
            val cy = dp(105).toFloat()
            for (i in 0 until 50) {
                val ang = Random.nextDouble(0.0, Math.PI * 2)
                val sp = Random.nextFloat() * 6f + 2f
                particles.add(Particle(cx, cy, (cos(ang) * sp).toFloat(), (sin(ang) * sp).toFloat() - 3f, 60, cols.random(), dp(3).toFloat()))
            }
            sparkRunnable?.let { uiHandler.removeCallbacks(it) }
            val tick = object : Runnable {
                override fun run() {
                    if (particles.isEmpty()) { sparkView.invalidate(); return }
                    val it = particles.iterator()
                    while (it.hasNext()) {
                        val pt = it.next()
                        pt.x += pt.vx; pt.y += pt.vy; pt.vy += 0.25f; pt.vx *= 0.98f; pt.life--
                        if (pt.life <= 0) it.remove()
                    }
                    sparkView.invalidate()
                    sparkRunnable = this
                    uiHandler.postDelayed(this, 16L)
                }
            }
            sparkRunnable = tick
            uiHandler.post(tick)
        }

        val resultText = TextView(context).apply {
            text = "Current Coins: ${getCurrentCoins()}"
            setTextColor(Color.parseColor("#00ff88"))
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(10))
        }
        resultTextRef = resultText
        wrap.addView(resultText)

        val spinBtn = Button(context).apply {
            text = "SPIN WHEEL (+500 / 700 / 1000)"
            setTextColor(Color.BLACK)
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(18), dp(8), dp(18), dp(8))
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Color.CYAN, Color.MAGENTA)).apply { cornerRadius = dp(24).toFloat() }
        }

        fun refreshUi(notice: Boolean = false) {
            val now = System.currentTimeMillis()
            var used = prefs.getInt("spin_ad_count", 0)
            val end = prefs.getLong("spin_cooldown_end_ms", 0L)
            if (end > 0 && now >= end) {
                used = 0
                prefs.edit().putInt("spin_ad_count", 0).putLong("spin_cooldown_end_ms", 0L).apply()
            }
            if (used >= maxSpinsPerHour && end > now) {
                timerText.visibility = View.VISIBLE
                timerText.text = "Next Spin In: ${formatRemaining(end - now)}"
                limitInfo.text = "Spin Limit Reached: $maxSpinsPerHour/$maxSpinsPerHour Used"
                spinBtn.isEnabled = false
                spinBtn.alpha = 0.55f
                if (notice) {
                    resultText.setTextColor(Color.parseColor("#ff5555"))
                    resultText.text = "Spin limit reached! Try again after 1 hour."
                }
            } else {
                timerText.visibility = View.GONE
                limitInfo.text = "Spins Left: ${(maxSpinsPerHour - used).coerceAtLeast(0)}/$maxSpinsPerHour (1 Hour Limit)"
                if (!isBusy) { spinBtn.isEnabled = true; spinBtn.alpha = 1f }
            }
        }

        fun startCountdown() {
            countdownRunnable?.let { uiHandler.removeCallbacks(it) }
            val tick = object : Runnable {
                override fun run() {
                    val end = prefs.getLong("spin_cooldown_end_ms", 0L)
                    val now = System.currentTimeMillis()
                    if (end > now) {
                        timerText.visibility = View.VISIBLE
                        timerText.text = "Next Spin In: ${formatRemaining(end - now)}"
                        spinBtn.isEnabled = false
                        spinBtn.alpha = 0.55f
                        uiHandler.postDelayed(this, 1000L)
                    } else {
                        prefs.edit().putInt("spin_ad_count", 0).putLong("spin_cooldown_end_ms", 0L).apply()
                        timerText.visibility = View.GONE
                        resultText.setTextColor(Color.parseColor("#00ff88"))
                        resultText.text = "Current Coins: ${getCurrentCoins()}"
                        refreshUi()
                    }
                }
            }
            countdownRunnable = tick
            uiHandler.post(tick)
        }

        fun actuallySpin() {
            resultText.setTextColor(Color.parseColor("#00ff88"))
            resultText.text = "Spinning..."
            resultText.textSize = 12.5f
            val newCount = prefs.getInt("spin_ad_count", 0) + 1
            prefs.edit().putInt("spin_ad_count", newCount).apply()
            val idx = Random.nextInt(6)
            val reward = listOf(500, 700, 1000, 500, 700, 1000)[idx]
            val desired = ((270f - (idx * 60f + 30f)) % 360f + 360f) % 360f
            var delta = desired - (wheelView.angleDeg % 360f)
            if (delta < 0) delta += 360f
            val target = wheelView.angleDeg + 1440f + delta
            wheelAnimator?.cancel()
            wheelAnimator = ValueAnimator.ofFloat(wheelView.angleDeg, target).apply {
                duration = 2200L
                interpolator = DecelerateInterpolator()
                addUpdateListener { wheelView.angleDeg = it.animatedValue as Float; wheelView.invalidate() }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(a: Animator) {
                        onAddCoins(reward)
                        isBusy = false
                        spinStarted = false
                        startSparkBurst()
                        playRattleSound()
                        if (newCount >= maxSpinsPerHour) {
                            prefs.edit().putLong("spin_cooldown_end_ms", System.currentTimeMillis() + oneHourMs).apply()
                            resultText.setTextColor(Color.parseColor("#ffeb3b"))
                            resultText.text = "Won +$reward Coins! 3 spins used - 1 hour timer started."
                            refreshUi(); startCountdown()
                        } else {
                            resultText.text = "Won +$reward Coins! Total: ${getCurrentCoins()}"
                            refreshUi()
                        }
                    }
                    override fun onAnimationCancel(a: Animator) { isBusy = false; spinStarted = false; refreshUi() }
                })
                start()
            }
        }

        fun start123() {
            if (spinStarted) return
            spinStarted = true
            preSpinRunnable?.let { uiHandler.removeCallbacks(it) }
            val counts = listOf("1...", "2...", "3...")
            var i = 0
            resultText.setTextColor(Color.CYAN)
            resultText.textSize = 16f
            val runn = object : Runnable {
                override fun run() {
                    if (i < counts.size) {
                        resultText.text = counts[i]; i++; preSpinRunnable = this; uiHandler.postDelayed(this, 550L)
                    } else {
                        preSpinRunnable = null; resultText.textSize = 12.5f; actuallySpin()
                    }
                }
            }
            runn.run()
        }

        fun showMonetagAdThenSpin() {
            val act = context as? Activity
            if (act == null || act.isFinishing || act.isDestroyed) { start123(); return }
            var proceeded = false
            fun proceedOnce() {
                if (proceeded) return
                proceeded = true
                uiHandler.post { start123() }
            }
            val dialog = Dialog(act)
            adDialog = dialog
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
            val container = FrameLayout(context).apply { setBackgroundColor(Color.BLACK) }
            val webView = WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.javaScriptCanOpenWindowsAutomatically = true
                settings.setSupportMultipleWindows(true)
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                webChromeClient = WebChromeClient()
                webViewClient = object : WebViewClient() {
                    override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?
                    ) {
                        super.onReceivedError(view, request, error)
                        if (request?.isForMainFrame == true) {
                            dialog.dismiss()
                            proceedOnce()
                        }
                    }
                }
                val html = "<!DOCTYPE html><html><head><meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\"><style>html,body{margin:0;padding:0;background:#000;height:100%;}</style></head><body><script>(function(s){s.dataset.zone='12205081',s.src='https://n6wxm.com/vignette.min.js'})([document.documentElement, document.body].filter(Boolean).pop().appendChild(document.createElement('script')))</script></body></html>"
                loadDataWithBaseURL("https://n6wxm.com/", html, "text/html", "UTF-8", null)
            }
            adWebView = webView
            val closeBtn = TextView(context).apply {
                text = "✕"; textSize = 22f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
                setBackgroundColor(Color.parseColor("#DD000000")); setPadding(28, 14, 28, 14); visibility = View.GONE
                setOnClickListener {
                    try { webView.stopLoading(); webView.destroy() } catch (_: Exception) {}
                    dialog.dismiss(); proceedOnce()
                }
            }
            container.addView(webView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            container.addView(closeBtn, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END).apply { topMargin = 24; rightMargin = 16 })
            dialog.setContentView(container)
            dialog.setCancelable(false)
            dialog.window?.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            dialog.setOnDismissListener {
                try { webView.destroy() } catch (_: Exception) {}
                if (adWebView === webView) adWebView = null
                if (adDialog === dialog) adDialog = null
            }
            dialog.show()
            uiHandler.postDelayed({ closeBtn.visibility = View.VISIBLE }, 3000L)
            uiHandler.postDelayed({ if (dialog.isShowing) { dialog.dismiss(); proceedOnce() } }, 15000L)
        }

        spinBtn.setOnClickListener {
            val now = System.currentTimeMillis()
            val used = prefs.getInt("spin_ad_count", 0)
            val end = prefs.getLong("spin_cooldown_end_ms", 0L)
            if (used >= maxSpinsPerHour && end > now) { refreshUi(true); startCountdown(); return@setOnClickListener }
            isBusy = true
            spinBtn.isEnabled = false
            spinBtn.alpha = 0.6f
            showMonetagAdThenSpin()
        }

        refreshUi()
        if (prefs.getLong("spin_cooldown_end_ms", 0L) > System.currentTimeMillis()) startCountdown()
        wrap.addView(spinBtn)
        return wrap
    }
}
