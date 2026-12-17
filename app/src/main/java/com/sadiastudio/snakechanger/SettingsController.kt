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

        val profileSurface = LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = flatSurface("#0f192b", "#16243d", 15f)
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
        profileSurface.addView(topIdentityRow)

        profileSurface.addView(TextView(context).apply {
            text = "COINS: $coins   |   BEST SCORE: $highScore"
            setTextColor(Color.parseColor("#ffeb3b"))
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(4), 0, dp(6))
        })

        profileSurface.addView(TextView(context).apply {
            text = "Classic 15: Lv $currentLevel/15 (Unlocked $classicUnlocked/15)"
            setTextColor(Color.parseColor("#d8e6f8"))
            textSize = 9.5f
        })

        profileSurface.addView(TextView(context).apply {
            text = "Real 30: Lv $realLevelNo $realSpeciesName ($realBest/$realGoal) • Unlocked $realUnlockedCount/30"
            setTextColor(Color.parseColor("#00ff88"))
            textSize = 9.5f
            setPadding(0, dp(2), 0, 0)
        })
        root.addView(profileSurface)

        root.addView(sectionHeader("GAMEPLAY PREFERENCES", "#00ff88"))

        val prefsGroup = LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = flatSurface("#0d1320", "#131c2e", 14f)
        }

        prefsGroup.addView(buildSwitchRow(
            title = "Sound Effects",
            subtitle = "In-game audio & rattle effects",
            enabled = soundOn,
            accentHex = "#00ffff",
            onClick = onToggleSound
        ))
        prefsGroup.addView(hairlineDivider())

        prefsGroup.addView(buildSwitchRow(
            title = "Haptic Vibration",
            subtitle = "Touch & collision feedback",
            enabled = vibOn,
            accentHex = "#00ff88",
            onClick = onToggleVibration
        ))
        prefsGroup.addView(hairlineDivider())

        prefsGroup.addView(buildSwitchRow(
            title = "Snake Trail Effect",
            subtitle = "Dynamic motion trail while moving",
            enabled = trailOn,
            accentHex = "#ff9900",
            onClick = onToggleTrail
        ))
        root.addView(prefsGroup)

        val rateSurface = LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(11), dp(12), dp(11))
            background = flatSurface("#211c0b", "#171307", 14f)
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
        rateSurface.addView(rateTextCol)

        rateSurface.addView(Button(context).apply {
            text = "RATE US"
            setTextColor(Color.BLACK)
            textSize = 9.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(14), dp(6), dp(14), dp(6))
            background = softPill("#ffeb3b", 16f)
            setOnClickListener { onRateUsClick() }
        })
        root.addView(rateSurface)

        val resetSurface = LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(11), dp(12), dp(11))
            background = flatSurface("#211016", "#150a0e", 14f)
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
        resetSurface.addView(resetCol)

        resetSurface.addView(Button(context).apply {
            text = "RESET"
            setTextColor(Color.WHITE)
            textSize = 9.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = softPill("#9e1b32", 16f)
            setOnClickListener { onRequestSecureReset() }
        })
        root.addView(resetSurface)

        root.addView(sectionHeader("ABOUT & PRIVACY", "#00ffff"))

        val infoSurface = LinearLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(12))
            background = flatSurface("#0d1320", "#131b2e", 14f)
        }

        val infoLines = listOf(
            "Game: $gameName ($brandName) • Rated 3+",
            "Studio: $studioName • Dev: $developerName",
            "Modes: 15 Classic levels + 30 Real Snake species",
            "Save Data: Stored locally on device (coins, skins, progress)",
            "Permissions: Network for updates/features, vibrate & alerts for play"
        )
        infoLines.forEachIndexed { index, line ->
            infoSurface.addView(TextView(context).apply {
                text = line
                setTextColor(if (index < 2) Color.WHITE else Color.parseColor("#a6b8d4"))
                textSize = 9.2f
                if (index < 2) typeface = Typeface.DEFAULT_BOLD
                setPadding(0, if (index == 0) 0 else dp(3), 0, dp(2))
            })
        }
        root.addView(infoSurface)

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
            )
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(9), dp(6), dp(9))
            background = flatSurface(
                if (enabled) "#101c30" else "#0f1422",
                if (enabled) "#152540" else "#131929",
                11f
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
                background = softPill(
                    if (enabled) accentHex else "#282e3d",
                    16f
                )
                setOnClickListener { onClick() }
            })
        }
    }
}
