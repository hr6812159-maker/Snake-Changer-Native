package com.sadiastudio.snakechanger.settings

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
import com.sadiastudio.snakechanger.StoreHelper
import kotlin.math.cos
import kotlin.math.sin

class SettingsController(
    private val context: Context,
    private val onToggleSound: () -> Unit,
    private val onToggleVibration: () -> Unit,
    private val onToggleTrail: () -> Unit,
    private val onToggleBatterySaver: () -> Unit = {},
    private val onSelectTheme: (String) -> Unit = {},
    private val onRateUsClick: () -> Unit,
    private val onShareClick: () -> Unit = {},
    private val onRequestSecureReset: () -> Unit
) {
    private var gearAnimator: ValueAnimator? = null

    private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    private fun flatSurface(colorHex: String, radiusDp: Float = 0f): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(colorHex))
            if (radiusDp > 0f) cornerRadius = dp(radiusDp.toInt()).toFloat()
        }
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
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(16), dp(12), dp(16), dp(4))
        }
    }

    private inner class ToggleSwitchView(
        ctx: Context,
        private val checked: Boolean,
        private val activeHex: String = "#1a73e8"
    ) : View(ctx) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val r = h * 0.5f

            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor(if (checked) activeHex else "#434c5e")
            canvas.drawRoundRect(0f, 0f, w, h, r, r, paint)

            val knobR = h * 0.40f
            val knobX = if (checked) w - r else r
            paint.color = Color.WHITE
            canvas.drawCircle(knobX, r, knobR, paint)
        }
    }

    private inner class GearWheelView(
        ctx: Context,
        private val gearColorHex: String = "#8fa4c4",
        private val centerHoleBgHex: String = "#121826"
    ) : View(ctx) {
        var angleDeg: Float = 0f
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width * 0.5f
            val cy = height * 0.5f
            val outerR = minOf(width, height) * 0.45f
            val innerR = outerR * 0.64f
            val holeR = outerR * 0.25f
            val teeth = 8
            val gearCol = Color.parseColor(gearColorHex)

            canvas.save()
            canvas.rotate(angleDeg, cx, cy)

            paint.style = Paint.Style.FILL
            paint.color = gearCol
            for (i in 0 until teeth) {
                val rad = Math.toRadians((i * (360.0 / teeth)))
                val tx = cx + (outerR * 0.86f * cos(rad)).toFloat()
                val ty = cy + (outerR * 0.86f * sin(rad)).toFloat()
                canvas.save()
                canvas.rotate((i * (360f / teeth)), tx, ty)
                canvas.drawRoundRect(
                    tx - dp(3).toFloat(),
                    ty - dp(3).toFloat(),
                    tx + dp(3).toFloat(),
                    ty + dp(3).toFloat(),
                    dp(1).toFloat(),
                    dp(1).toFloat(),
                    paint
                )
                canvas.restore()
            }

            paint.color = gearCol
            canvas.drawCircle(cx, cy, innerR, paint)

            paint.color = Color.parseColor(centerHoleBgHex)
            canvas.drawCircle(cx, cy, holeR, paint)

            canvas.restore()
        }
    }

    private fun startGearSpin(gearView: GearWheelView) {
        gearAnimator?.cancel()
        gearAnimator = ValueAnimator.ofFloat(0f, 360f).apply {
            duration = 4800L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { anim ->
                gearView.angleDeg = anim.animatedValue as Float
                gearView.invalidate()
            }
            start()
        }
    }

    fun release() {
        gearAnimator?.cancel()
        gearAnimator = null
    }

    fun buildSettingsContent(
        playerId: String,
        gameName: String,
        brandName: String,
        studioName: String,
        developerName: String,
        coins: Int,
        highScore: Int,
        currentLevel: Int,
        classicUnlocked: Int,
        realLevelNo: Int,
        realSpeciesName: String,
        realBest: Int,
        realGoal: Int,
        realUnlockedCount: Int,
        rateBonusCoins: Int,
        soundOn: Boolean,
        vibOn: Boolean,
        trailOn: Boolean,
        batterySaverOn: Boolean = false,
        themeId: String = "dark"
    ): View {
        val (bgHex, dividerHex) = when (themeId) {
            "midnight" -> "#0b192c" to "#060e1a"
            "slate" -> "#1f2a44" to "#111829"
            else -> "#121826" to "#0b0f18"
        }

        val root = LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            orientation = LinearLayout.VERTICAL
            background = flatSurface(bgHex, 14f)
            setPadding(0, dp(4), 0, dp(12))
        }

        val headerGear = GearWheelView(context, "#38bdf8", bgHex).apply {
            layoutParams = LinearLayout.LayoutParams(dp(28), dp(28)).apply {
                rightMargin = dp(12)
            }
        }
        startGearSpin(headerGear)

        val accountRow = LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        accountRow.addView(headerGear)

        val accountCol = LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            orientation = LinearLayout.VERTICAL
        }
        accountCol.addView(TextView(context).apply {
            text = "$gameName  •  $playerId"
            setTextColor(Color.WHITE)
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
        })
        accountCol.addView(TextView(context).apply {
            text = "$coins Red SGS  •  Best score $highScore"
            setTextColor(Color.parseColor("#94a3b8"))
            textSize = 10f
            setPadding(0, dp(2), 0, 0)
        })
        accountRow.addView(accountCol)
        root.addView(accountRow)

        root.addView(sectionDivider(dividerHex))
        root.addView(sectionLabel("General"))

        root.addView(buildToggleRow(
            title = "Sound effects",
            subtitle = "Play sound and rattle audio during gameplay",
            checked = soundOn,
            onClick = onToggleSound
        ))
        root.addView(hairlineDivider())

        root.addView(buildToggleRow(
            title = "Haptic vibration",
            subtitle = "Vibrate on turns, rewards and collisions",
            checked = vibOn,
            onClick = onToggleVibration
        ))
        root.addView(hairlineDivider())

        root.addView(buildToggleRow(
            title = "Snake trail effect",
            subtitle = "Show smooth motion trail behind the snake",
            checked = trailOn,
            onClick = onToggleTrail
        ))
        root.addView(hairlineDivider())

        root.addView(buildToggleRow(
            title = "Battery saver",
            subtitle = "Save battery while keeping movement speed fair",
            checked = batterySaverOn,
            onClick = onToggleBatterySaver
        ))
        root.addView(hairlineDivider())

        root.addView(sectionLabel("Color theme"))
        val themeRow = LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                leftMargin = dp(16)
                rightMargin = dp(16)
                bottomMargin = dp(8)
            }
            orientation = LinearLayout.HORIZONTAL
        }
        val themes = listOf(
            "dark" to "Dark",
            "midnight" to "Midnight",
            "slate" to "Slate"
        )
        themes.forEachIndexed { i, (id, label) ->
            val selected = themeId == id
            themeRow.addView(Button(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, dp(32), 1f).apply {
                    if (i < themes.lastIndex) rightMargin = dp(6)
                }
                text = label
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (selected) Color.BLACK else Color.parseColor("#cbd5e1"))
                background = flatSurface(if (selected) "#38bdf8" else "#1e293b", 8f)
                setPadding(0, 0, 0, 0)
                setOnClickListener { onSelectTheme(id) }
            })
        }
        root.addView(themeRow)

        root.addView(sectionDivider(dividerHex))
        root.addView(sectionLabel("Progress & support"))

        root.addView(buildNavRow(
            title = "Classic & Real Snake progress",
            subtitle = "C $currentLevel/15 ($classicUnlocked)  •  R$realLevelNo $realSpeciesName ($realBest/$realGoal, $realUnlockedCount/30)",
            trailingText = "",
            onClick = {}
        ))
        root.addView(hairlineDivider())

        root.addView(buildNavRow(
            title = "Rate $gameName",
            subtitle = "Tap to rate (+$rateBonusCoins Red SGS)",
            trailingText = "",
            onClick = onRateUsClick
        ))
        root.addView(hairlineDivider())

        root.addView(buildNavRow(
            title = "Share $gameName",
            subtitle = StoreHelper.getMyLink(context),
            trailingText = "Share",
            trailingColorHex = "#38bdf8",
            onClick = onShareClick
        ))
        root.addView(hairlineDivider())

        root.addView(buildNavRow(
            title = "Reset high score",
            subtitle = "Resets Classic & Real Snake scores (Red SGS & unlocks safe)",
            trailingText = "Reset",
            trailingColorHex = "#f87171",
            onClick = onRequestSecureReset
        ))

        root.addView(sectionDivider(dividerHex))
        root.addView(sectionLabel("About"))

        val infoLines = listOf(
            "App: $gameName ($brandName) • Rated 3+",
            "Studio: $studioName • Developer: $developerName",
            "Saved locally on device (Red SGS, skins, levels)",
            "Permissions: Network, vibrate & notifications"
        )
        infoLines.forEachIndexed { idx, line ->
            root.addView(TextView(context).apply {
                text = line
                setTextColor(if (idx == 0) Color.parseColor("#e2e8f0") else Color.parseColor("#8896b0"))
                textSize = 10f
                setPadding(dp(16), if (idx == 0) dp(8) else dp(3), dp(16), if (idx == infoLines.lastIndex) dp(8) else dp(3))
            })
        }

        return root
    }

    private fun buildToggleRow(
        title: String,
        subtitle: String,
        checked: Boolean,
        onClick: () -> Unit
    ): LinearLayout {
        val toggle = ToggleSwitchView(context, checked, "#1a73e8").apply {
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(24))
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
                textSize = 12.5f
            })
            textCol.addView(TextView(context).apply {
                text = subtitle
                setTextColor(Color.parseColor("#8896b0"))
                textSize = 9.8f
                setPadding(0, dp(2), dp(8), 0)
            })
            addView(textCol)
            addView(toggle)
        }
    }

    private fun buildNavRow(
        title: String,
        subtitle: String,
        trailingText: String,
        trailingColorHex: String = "#8896b0",
        onClick: () -> Unit
    ): LinearLayout {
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
                textSize = 12.5f
            })
            textCol.addView(TextView(context).apply {
                text = subtitle
                setTextColor(Color.parseColor("#8896b0"))
                textSize = 9.8f
                setPadding(0, dp(2), dp(8), 0)
            })
            addView(textCol)

            if (trailingText.isNotEmpty()) {
                addView(TextView(context).apply {
                    text = trailingText
                    setTextColor(Color.parseColor(trailingColorHex))
                    textSize = 11f
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(0, 0, dp(6), 0)
                })
                addView(TextView(context).apply {
                    text = "›"
                    setTextColor(Color.parseColor("#6f7f9e"))
                    textSize = 18f
                })
            }
        }
    }
}
