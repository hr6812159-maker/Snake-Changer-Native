package com.sadiastudio.snakechanger.menu

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.widget.LinearLayout
import android.widget.TextView

class MenuController(
    private val context: Context,
    private val onOpenRealSnakes: () -> Unit,
    private val onOpenClassicLevels: () -> Unit,
    private val onOpenShop: () -> Unit,
    private val onOpenSpinWheel: () -> Unit,
    private val onOpenSettings: () -> Unit,
    private val onToggleSound: () -> Unit,
    private val onTogglePause: () -> Unit,
    private val onExitApp: () -> Unit
) {
    private var badgeAnimator: ValueAnimator? = null

    private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    private fun flatSurface(colorHex: String, radiusDp: Float = 0f): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(colorHex))
            if (radiusDp > 0f) cornerRadius = dp(radiusDp.toInt()).toFloat()
        }
    }

    private fun themeColors(themeId: String): Pair<String, String> = when (themeId) {
        "midnight" -> "#0b192c" to "#060e1a"
        "slate" -> "#1f2a44" to "#111829"
        else -> "#121826" to "#0b0f18"
    }

    private fun sectionDivider(bgHex: String): View {
        return View(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(6)
            ).apply {
                topMargin = dp(4)
                bottomMargin = dp(4)
            }
            setBackgroundColor(Color.parseColor(bgHex))
        }
    }

    private fun hairlineDivider(): View {
        return View(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(1)
            ).apply {
                leftMargin = dp(16)
                rightMargin = dp(16)
            }
            setBackgroundColor(Color.parseColor("#1f293d"))
        }
    }

    private fun sectionLabel(title: String): TextView {
        return TextView(context).apply {
            text = title
            setTextColor(Color.parseColor("#7b8aa6"))
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(16), dp(10), dp(16), dp(4))
        }
    }

    private inner class ToggleSwitchView(
        ctx: Context,
        private var checked: Boolean,
        private val activeHex: String = "#00c853"
    ) : View(ctx) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        fun setChecked(value: Boolean) {
            checked = value
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val r = h * 0.5f

            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor(if (checked) activeHex else "#3b4459")
            canvas.drawRoundRect(0f, 0f, w, h, r, r, paint)

            val knobR = h * 0.39f
            val knobX = if (checked) w - r else r
            paint.color = Color.WHITE
            canvas.drawCircle(knobX, r, knobR, paint)
        }
    }

    private inner class SgsLogoBadgeView(ctx: Context) : View(ctx) {
        var spinDeg: Float = 0f
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width * 0.5f
            val cy = height * 0.5f
            val r = minOf(width, height) * 0.44f

            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor("#18150c")
            canvas.drawCircle(cx, cy, r, paint)

            canvas.save()
            canvas.rotate(spinDeg, cx, cy)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(2).toFloat()
            paint.color = Color.parseColor("#ffd700")
            canvas.drawArc(cx - r, cy - r, cx + r, cy + r, 0f, 130f, false, paint)

            paint.color = Color.CYAN
            canvas.drawArc(cx - r, cy - r, cx + r, cy + r, 180f, 130f, false, paint)
            canvas.restore()

            textPaint.color = Color.parseColor("#ffd700")
            textPaint.textSize = dp(8).toFloat()
            canvas.drawText("SGS", cx, cy + dp(3).toFloat(), textPaint)
        }
    }

    private fun startLogoSpin(logoView: SgsLogoBadgeView) {
        badgeAnimator?.cancel()
        badgeAnimator = ValueAnimator.ofFloat(0f, 360f).apply {
            duration = 3200L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { anim ->
                logoView.spinDeg = anim.animatedValue as Float
                logoView.invalidate()
            }
            start()
        }
    }

    fun release() {
        badgeAnimator?.cancel()
        badgeAnimator = null
    }

    fun buildLeftMenuDrawer(
        coins: Int,
        activeModeLabel: String,
        themeId: String = "dark",
        onClose: () -> Unit
    ): View {
        val (surfaceHex, dividerHex) = themeColors(themeId)
        val logoBadge = SgsLogoBadgeView(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(30), dp(30)).apply {
                rightMargin = dp(10)
            }
        }
        startLogoSpin(logoBadge)

        return LinearLayout(context).apply {
            layoutParams = ViewGroup.LayoutParams(dp(256), ViewGroup.LayoutParams.WRAP_CONTENT)
            orientation = LinearLayout.VERTICAL
            background = flatSurface(surfaceHex, 16f)
            setPadding(0, dp(8), 0, dp(10))

            val header = LinearLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(10), dp(16), dp(10))
            }

            header.addView(TextView(context).apply {
                text = "←"
                setTextColor(Color.WHITE)
                textSize = 18f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(4), dp(2), dp(12), dp(2))
                setOnClickListener { onClose() }
            })

            header.addView(logoBadge)

            val brandCol = LinearLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                orientation = LinearLayout.VERTICAL
            }
            brandCol.addView(TextView(context).apply {
                text = "Game Menu"
                setTextColor(Color.WHITE)
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
            })
            brandCol.addView(TextView(context).apply {
                text = "$coins Red SGS  •  $activeModeLabel"
                setTextColor(Color.parseColor("#ff6b6b"))
                textSize = 9.5f
            })
            header.addView(brandCol)
            addView(header)

            addView(sectionDivider(dividerHex))
            addView(sectionLabel("Play modes"))

            addView(buildNavRow(
                title = "Real Snake World",
                trailingValue = "30 levels",
                onClick = {
                    onClose()
                    onOpenRealSnakes()
                }
            ))
            addView(hairlineDivider())
            addView(buildNavRow(
                title = "Classic Snake",
                trailingValue = "15 levels",
                onClick = {
                    onClose()
                    onOpenClassicLevels()
                }
            ))

            addView(sectionDivider(dividerHex))
            addView(sectionLabel("Store & rewards"))

            addView(buildNavRow(
                title = "Shop Unique",
                trailingValue = "Skins",
                onClick = {
                    onClose()
                    onOpenShop()
                }
            ))
            addView(hairlineDivider())
            addView(buildNavRow(
                title = "Spin Wheel",
                trailingValue = "Bonus",
                onClick = {
                    onClose()
                    onOpenSpinWheel()
                }
            ))

            addView(sectionDivider(dividerHex))

            addView(buildNavRow(
                title = "Exit Game",
                titleColorHex = "#ff6b6b",
                trailingValue = "",
                onClick = {
                    onClose()
                    onExitApp()
                }
            ))
        }
    }

    fun buildRightMenuDrawer(
        soundOn: Boolean,
        isPaused: Boolean,
        themeId: String = "dark",
        onClose: () -> Unit
    ): View {
        val (surfaceHex, dividerHex) = themeColors(themeId)
        return LinearLayout(context).apply {
            layoutParams = ViewGroup.LayoutParams(dp(244), ViewGroup.LayoutParams.WRAP_CONTENT)
            orientation = LinearLayout.VERTICAL
            background = flatSurface(surfaceHex, 16f)
            setPadding(0, dp(8), 0, dp(10))

            val header = LinearLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(10), dp(16), dp(10))
            }
            header.addView(TextView(context).apply {
                text = "←"
                setTextColor(Color.WHITE)
                textSize = 18f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(4), dp(2), dp(12), dp(2))
                setOnClickListener { onClose() }
            })
            header.addView(TextView(context).apply {
                text = "Quick Menu"
                setTextColor(Color.WHITE)
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
            })
            addView(header)

            addView(sectionDivider(dividerHex))
            addView(sectionLabel("Game controls"))

            addView(buildNavRow(
                title = "Settings",
                trailingValue = "",
                onClick = {
                    onClose()
                    onOpenSettings()
                }
            ))
            addView(hairlineDivider())

            addView(buildToggleRow(
                title = "Sound Effects",
                subtitle = if (soundOn) "Audio active" else "Audio muted",
                checked = soundOn,
                onClick = {
                    onClose()
                    onToggleSound()
                }
            ))
            addView(hairlineDivider())

            addView(buildNavRow(
                title = if (isPaused) "Resume Match" else "Pause Match",
                trailingValue = if (isPaused) "Play" else "Pause",
                onClick = {
                    onClose()
                    onTogglePause()
                }
            ))
        }
    }

    private fun buildNavRow(
        title: String,
        trailingValue: String,
        titleColorHex: String = "#f1f5f9",
        onClick: () -> Unit
    ): LinearLayout {
        return LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(13), dp(16), dp(13))
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }

            addView(TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                text = title
                setTextColor(Color.parseColor(titleColorHex))
                textSize = 12f
            })

            if (trailingValue.isNotEmpty()) {
                addView(TextView(context).apply {
                    text = trailingValue
                    setTextColor(Color.parseColor("#8896b0"))
                    textSize = 10.5f
                    setPadding(0, 0, dp(8), 0)
                })
            }

            addView(TextView(context).apply {
                text = "›"
                setTextColor(Color.parseColor("#6f7f9e"))
                textSize = 18f
            })
        }
    }

    private fun buildToggleRow(
        title: String,
        subtitle: String,
        checked: Boolean,
        onClick: () -> Unit
    ): LinearLayout {
        val toggle = ToggleSwitchView(context, checked, "#00c853").apply {
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(22))
        }

        return LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }

            val textCol = LinearLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                orientation = LinearLayout.VERTICAL
            }
            textCol.addView(TextView(context).apply {
                text = title
                setTextColor(Color.parseColor("#f1f5f9"))
                textSize = 12f
            })
            textCol.addView(TextView(context).apply {
                text = subtitle
                setTextColor(Color.parseColor("#8896b0"))
                textSize = 9.5f
            })
            addView(textCol)
            addView(toggle)
        }
    }
}
