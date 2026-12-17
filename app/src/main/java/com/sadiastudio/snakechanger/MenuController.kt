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
import android.widget.Button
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

    private fun flatSurface(
        topHex: String,
        botHex: String,
        radiusDp: Float = 14f
    ): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor(topHex), Color.parseColor(botHex))
        ).apply {
            cornerRadius = dp(radiusDp.toInt()).toFloat()
        }
    }

    private fun softPill(fillHex: String, radiusDp: Float = 18f): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(fillHex))
            cornerRadius = dp(radiusDp.toInt()).toFloat()
        }
    }

    private fun hairlineDivider(): View {
        return View(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(1)
            ).apply {
                topMargin = dp(2)
                bottomMargin = dp(2)
            }
            setBackgroundColor(Color.parseColor("#232d42"))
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
            textPaint.textSize = dp(9).toFloat()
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
        onClose: () -> Unit
    ): View {
        val logoBadge = SgsLogoBadgeView(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply {
                rightMargin = dp(8)
            }
        }
        startLogoSpin(logoBadge)

        return LinearLayout(context).apply {
            layoutParams = ViewGroup.LayoutParams(dp(234), ViewGroup.LayoutParams.WRAP_CONTENT)
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(14))
            background = flatSurface("#0b101d", "#121a2e", 18f)

            val topBanner = LinearLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), dp(10), dp(10), dp(10))
                background = flatSurface("#142036", "#10192b", 12f)
            }

            val titleRow = LinearLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(6) }
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            titleRow.addView(logoBadge)

            val brandCol = LinearLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                orientation = LinearLayout.VERTICAL
            }
            brandCol.addView(TextView(context).apply {
                text = "GAME MENU"
                setTextColor(Color.CYAN)
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
            })
            brandCol.addView(TextView(context).apply {
                text = "ARCADE & WILD MODES"
                setTextColor(Color.parseColor("#8fa4c4"))
                textSize = 8f
                typeface = Typeface.DEFAULT_BOLD
            })
            titleRow.addView(brandCol)

            titleRow.addView(Button(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(28), dp(28))
                text = "X"
                setTextColor(Color.WHITE)
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, 0, 0, 0)
                background = softPill("#261724", 14f)
                setOnClickListener { onClose() }
            })
            topBanner.addView(titleRow)

            topBanner.addView(TextView(context).apply {
                text = "COINS: $coins  •  $activeModeLabel"
                setTextColor(Color.parseColor("#ffeb3b"))
                textSize = 9.2f
                typeface = Typeface.DEFAULT_BOLD
            })
            addView(topBanner)

            addView(makeMenuItemRow(
                badge = "30 LV",
                title = "REAL SNAKE WORLD",
                subtitle = "Species & survival goals",
                accentHex = "#00ff88",
                onClick = {
                    onClose()
                    onOpenRealSnakes()
                }
            ))
            addView(hairlineDivider())

            addView(makeMenuItemRow(
                badge = "15 LV",
                title = "CLASSIC SNAKE",
                subtitle = "Arcade levels & speed",
                accentHex = "#00ffff",
                onClick = {
                    onClose()
                    onOpenClassicLevels()
                }
            ))
            addView(hairlineDivider())

            addView(makeMenuItemRow(
                badge = "SKIN",
                title = "SHOP UNIQUE",
                subtitle = "Food, body, full & head",
                accentHex = "#ffeb3b",
                onClick = {
                    onClose()
                    onOpenShop()
                }
            ))
            addView(hairlineDivider())

            addView(makeMenuItemRow(
                badge = "WIN",
                title = "SPIN WHEEL",
                subtitle = "500 / 700 / 1000 coins",
                accentHex = "#ff9900",
                onClick = {
                    onClose()
                    onOpenSpinWheel()
                }
            ))

            addView(Button(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(38)
                ).apply { topMargin = dp(8) }
                text = "EXIT GAME"
                setTextColor(Color.WHITE)
                textSize = 10.5f
                typeface = Typeface.DEFAULT_BOLD
                background = softPill("#36141b", 12f)
                setOnClickListener {
                    onClose()
                    onExitApp()
                }
            })
        }
    }

    fun buildRightMenuDrawer(
        soundOn: Boolean,
        isPaused: Boolean,
        onClose: () -> Unit
    ): View {
        return LinearLayout(context).apply {
            layoutParams = ViewGroup.LayoutParams(dp(218), ViewGroup.LayoutParams.WRAP_CONTENT)
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(14))
            background = flatSurface("#0b101d", "#121a2e", 18f)

            val headRow = LinearLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            headRow.addView(TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                text = "QUICK MENU"
                setTextColor(Color.parseColor("#00ff88"))
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
            })

            headRow.addView(Button(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(28), dp(28))
                text = "X"
                setTextColor(Color.WHITE)
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, 0, 0, 0)
                background = softPill("#261724", 14f)
                setOnClickListener { onClose() }
            })
            addView(headRow)

            addView(makeMenuItemRow(
                badge = "GEAR",
                title = "SETTINGS",
                subtitle = "Audio, vibe, trail & info",
                accentHex = "#00ff88",
                onClick = {
                    onClose()
                    onOpenSettings()
                }
            ))
            addView(hairlineDivider())

            addView(makeMenuItemRow(
                badge = if (soundOn) "ON" else "OFF",
                title = if (soundOn) "SOUND: ACTIVE" else "SOUND: MUTED",
                subtitle = "Tap to switch audio",
                accentHex = if (soundOn) "#00ffff" else "#ff5555",
                onClick = {
                    onClose()
                    onToggleSound()
                }
            ))
            addView(hairlineDivider())

            addView(makeMenuItemRow(
                badge = if (isPaused) "PLAY" else "PAUSE",
                title = if (isPaused) "RESUME MATCH" else "PAUSE MATCH",
                subtitle = "Same as OK button",
                accentHex = "#ffeb3b",
                onClick = {
                    onClose()
                    onTogglePause()
                }
            ))
        }
    }

    private fun makeMenuItemRow(
        badge: String,
        title: String,
        subtitle: String,
        accentHex: String,
        onClick: () -> Unit
    ): LinearLayout {
        val accent = Color.parseColor(accentHex)
        return LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(10), dp(8), dp(10))
            background = flatSurface("#11192b", "#162138", 11f)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }

            addView(TextView(context).apply {
                text = badge
                setTextColor(Color.BLACK)
                textSize = 8.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(dp(6), dp(4), dp(6), dp(4))
                background = softPill(accentHex, 8f)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { rightMargin = dp(9) }
            })

            val textCol = LinearLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                orientation = LinearLayout.VERTICAL
            }
            textCol.addView(TextView(context).apply {
                text = title
                setTextColor(Color.WHITE)
                textSize = 10.5f
                typeface = Typeface.DEFAULT_BOLD
            })
            textCol.addView(TextView(context).apply {
                text = subtitle
                setTextColor(Color.parseColor("#9fb0cc"))
                textSize = 8.5f
            })
            addView(textCol)

            addView(TextView(context).apply {
                text = ">"
                setTextColor(accent)
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
            })
        }
    }
}
