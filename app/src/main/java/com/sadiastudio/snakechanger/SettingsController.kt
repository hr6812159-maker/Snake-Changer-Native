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
import kotlin.math.cos
import kotlin.math.sin

class SettingsController(
    private val context: Context,
    private val onToggleSound: () -> Unit,
    private val onToggleVibration: () -> Unit,
    private val onToggleTrail: () -> Unit,
    private val onRateUsClick: () -> Unit,
    private val onRequestSecureReset: () -> Unit
) {
    private var gearAnimator: ValueAnimator? = null

    private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    private fun gradientCard(
        topHex: String,
        botHex: String,
        strokeHex: String,
        radiusDp: Float = 14f,
        strokeDp: Int = 2
    ): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor(topHex), Color.parseColor(botHex))
        ).apply {
            cornerRadius = dp(radiusDp.toInt()).toFloat()
            setStroke(dp(strokeDp), Color.parseColor(strokeHex))
        }
    }

    private fun pillBg(fillHex: String, strokeHex: String, radiusDp: Float = 18f): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(fillHex))
            cornerRadius = dp(radiusDp.toInt()).toFloat()
            setStroke(dp(1), Color.parseColor(strokeHex))
        }
    }

    private inner class GearWheelView(
        ctx: Context,
        private val gearColorHex: String = "#00ff88",
        private val centerHoleBgHex: String = "#0e1829"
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
        trailOn: Boolean
    ): View {
        val root = LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            orientation = LinearLayout.VERTICAL
        }

        val headerGear = GearWheelView(context, "#00ff88", "#0e1829").apply {
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply {
                rightMargin = dp(10)
            }
        }
        startGearSpin(headerGear)

        val profileCard = LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = gradientCard("#0e1829", "#17263d", "#00ffff", 15f, 2)
        }

        val topIdentityRow = LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(4) }
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topIdentityRow.addView(headerGear)

        val idTextCol = LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            orientation = LinearLayout.VERTICAL
        }
        idTextCol.addView(TextView(context).apply {
            text = "SYSTEM SETTINGS  •  $gameName"
            setTextColor(Color.CYAN)
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
        })
        idTextCol.addView(TextView(context).apply {
            text = "ID: $playerId"
            setTextColor(Color.parseColor("#9fb4d4"))
            textSize = 9f
            typeface = Typeface.DEFAULT_BOLD
        })
        topIdentityRow.addView(idTextCol)
        profileCard.addView(topIdentityRow)

        profileCard.addView(TextView(context).apply {
            text = "COINS: $coins   |   BEST SCORE: $highScore"
            setTextColor(Color.parseColor("#ffeb3b"))
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(4), 0, dp(6))
        })

        profileCard.addView(TextView(context).apply {
            text = "Classic 15: Lv $currentLevel/15 (Unlocked $classicUnlocked/15)"
            setTextColor(Color.parseColor("#d8e6f8"))
            textSize = 9.5f
        })

        profileCard.addView(TextView(context).apply {
            text = "Real 30: Lv $realLevelNo $realSpeciesName ($realBest/$realGoal) • Unlocked $realUnlockedCount/30"
            setTextColor(Color.parseColor("#00ff88"))
            textSize = 9.5f
            setPadding(0, dp(2), 0, 0)
        })
        root.addView(profileCard)

        root.addView(sectionHeader("GAMEPLAY PREFERENCES", "#00ff88"))

        root.addView(buildSwitchRow(
            title = "Sound Effects",
            subtitle = "In-game audio & rattle effects",
            enabled = soundOn,
            accentHex = "#00ffff",
            onClick = onToggleSound
        ))

        root.addView(buildSwitchRow(
            title = "Haptic Vibration",
            subtitle = "Touch & collision feedback",
            enabled = vibOn,
            accentHex = "#00ff88",
            onClick = onToggleVibration
        ))

        root.addView(buildSwitchRow(
            title = "Snake Trail Effect",
            subtitle = "Dynamic motion trail while moving",
            enabled = trailOn,
            accentHex = "#ff9900",
            onClick = onToggleTrail
        ))

        val rateCard = LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(2)
                bottomMargin = dp(10)
            }
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(11), dp(12), dp(11))
            background = gradientCard("#241f0b", "#171407", "#ffeb3b", 14f, 2)
        }

        val rateTextCol = LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            orientation = LinearLayout.VERTICAL
        }
        rateTextCol.addView(TextView(context).apply {
            text = "RATE 3+ & SUPPORT"
            setTextColor(Color.parseColor("#ffeb3b"))
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
        })
        rateTextCol.addView(TextView(context).apply {
            text = "Claim +$rateBonusCoins bonus coins once"
            setTextColor(Color.parseColor("#e2d7a7"))
            textSize = 9f
        })
        rateCard.addView(rateTextCol)

        rateCard.addView(Button(context).apply {
            text = "RATE US"
            setTextColor(Color.BLACK)
            textSize = 9.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(14), dp(6), dp(14), dp(6))
            background = pillBg("#ffeb3b", "#ffeb3b", 16f)
            setOnClickListener { onRateUsClick() }
        })
        root.addView(rateCard)

        val resetCard = LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(11), dp(12), dp(11))
            background = gradientCard("#241016", "#150a0e", "#ff4d79", 14f, 1)
        }

        val resetCol = LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            orientation = LinearLayout.VERTICAL
        }
        resetCol.addView(TextView(context).apply {
            text = "Reset High Score"
            setTextColor(Color.WHITE)
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
        })
        resetCol.addView(TextView(context).apply {
            text = "Coins, levels & shop items stay safe"
            setTextColor(Color.parseColor("#cfa3b0"))
            textSize = 8.8f
        })
        resetCard.addView(resetCol)

        resetCard.addView(Button(context).apply {
            text = "RESET"
            setTextColor(Color.WHITE)
            textSize = 9.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = pillBg("#9e1b32", "#ff4d79", 16f)
            setOnClickListener { onRequestSecureReset() }
        })
        root.addView(resetCard)

        root.addView(sectionHeader("ABOUT & PRIVACY", "#00ffff"))

        val infoCard = LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(12))
            background = gradientCard("#0d1320", "#131b2e", "#2b3a55", 14f, 1)
        }

        val infoLines = listOf(
            "Game: $gameName ($brandName) • Rated 3+",
            "Studio: $studioName • Dev: $developerName",
            "Modes: 15 Classic levels + 30 Real Snake species",
            "Save Data: Stored locally on device (coins, skins, progress)",
            "Permissions: Network for updates/features, vibrate & alerts for play"
        )
        infoLines.forEachIndexed { index, line ->
            infoCard.addView(TextView(context).apply {
                text = line
                setTextColor(if (index < 2) Color.WHITE else Color.parseColor("#a6b8d4"))
                textSize = 9.2f
                if (index < 2) typeface = Typeface.DEFAULT_BOLD
                setPadding(0, if (index == 0) 0 else dp(3), 0, dp(2))
            })
        }
        root.addView(infoCard)

        return root
    }

    private fun sectionHeader(label: String, hex: String): TextView {
        return TextView(context).apply {
            text = label
            setTextColor(Color.parseColor(hex))
            textSize = 9.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(2), dp(4), 0, dp(6))
        }
    }

    private fun buildSwitchRow(
        title: String,
        subtitle: String,
        enabled: Boolean,
        accentHex: String,
        onClick: () -> Unit
    ): LinearLayout {
        val accent = Color.parseColor(accentHex)
        val rowGear = GearWheelView(
            context,
            if (enabled) accentHex else "#525b70",
            if (enabled) "#101b2d" else "#12151f"
        ).apply {
            layoutParams = LinearLayout.LayoutParams(dp(24), dp(24)).apply {
                rightMargin = dp(8)
            }
            angleDeg = if (enabled) 22f else 0f
        }

        return LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = gradientCard(
                if (enabled) "#101b2d" else "#12151f",
                if (enabled) "#16263f" else "#181c29",
                if (enabled) accentHex else "#2a3142",
                13f,
                1
            )

            addView(rowGear)

            val labelCol = LinearLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                orientation = LinearLayout.VERTICAL
            }
            labelCol.addView(TextView(context).apply {
                text = title
                setTextColor(if (enabled) accent else Color.WHITE)
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
            })
            labelCol.addView(TextView(context).apply {
                text = subtitle
                setTextColor(Color.parseColor("#97a6c2"))
                textSize = 8.8f
            })
            addView(labelCol)

            addView(Button(context).apply {
                text = if (enabled) "ON" else "OFF"
                setTextColor(if (enabled) Color.BLACK else Color.parseColor("#cbd5e1"))
                textSize = 9.5f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(14), dp(5), dp(14), dp(5))
                background = pillBg(
                    if (enabled) accentHex else "#282e3d",
                    if (enabled) accentHex else "#465066",
                    16f
                )
                setOnClickListener { onClick() }
            })
        }
    }
}
