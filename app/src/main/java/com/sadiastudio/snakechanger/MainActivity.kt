package com.sadiastudio.snakechanger

import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import java.util.Locale
import kotlin.random.Random

class MainActivity : AppCompatActivity() {

    private enum class DrawerSource { NONE, LEFT, RIGHT }
    private enum class PlayMode { CLASSIC_15, REAL_30 }

    private val prefs by lazy {
        getSharedPreferences("sgs_snake_changer_prefs", Context.MODE_PRIVATE)
    }

    private val uiHandler = Handler(Looper.getMainLooper())
    private lateinit var adManager: AdManager
    private lateinit var drawerLayout: DrawerLayout
    private lateinit var gameView: GameView
    private lateinit var realSnakeModeView: RealSnakeModeView
    private lateinit var canvasFrame: FrameLayout

    private lateinit var playerIdText: TextView
    private lateinit var unlockInfoText: TextView
    private lateinit var curLvBadgeText: TextView
    private lateinit var coinTopText: TextView
    private lateinit var scoreLvTopText: TextView
    private lateinit var speedTopText: TextView
    private lateinit var soundTopText: TextView

    private lateinit var loadingOverlay: FrameLayout
    private lateinit var stepViews: List<TextView>
    private lateinit var progressBarFill: View
    private lateinit var loadPercentText: TextView

    private lateinit var panelContainer: FrameLayout
    private var lastDrawerSource: DrawerSource = DrawerSource.NONE
    private var loadingTimer: Runnable? = null
    private var loadProgress = 0
    private var loadingFinished = false
    private var wheelAnimator: ValueAnimator? = null

    private var playMode: PlayMode = PlayMode.CLASSIC_15
    private var currentRealSpeciesIdx: Int = 0

    private var coins: Int = GameData.START_COINS
    private var highScore: Int = 0
    private var currentLevel: Int = 1
    private var selectedFood: Int = 0
    private var selectedBody: Int = 0
    private var selectedFull: Int = 0
    private var selectedHead: Int = 0

    private var soundOn: Boolean = true
    private var vibOn: Boolean = true
    private var trailOn: Boolean = true
    private var playerId: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        loadSavedState()
        adManager = AdManager(this)

        val root = buildRootLayout()
        setContentView(root)

        adManager.triggerTopBannerAd()
        syncAllUi()
        startFiveStepLoading()

        try {
            UpdateChecker.checkForUpdate(this)
        } catch (_: Throwable) {
        }
    }

    private fun loadSavedState() {
        val savedPid = prefs.getString("sgs_player_id", null)
        playerId = if (!savedPid.isNullOrBlank() && savedPid.startsWith("SGS-")) {
            savedPid
        } else {
            val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
            val randomPart = buildString {
                repeat(6) { append(chars[Random.nextInt(chars.length)]) }
            }
            "SGS-$randomPart".also { prefs.edit().putString("sgs_player_id", it).apply() }
        }

        val encCoins = prefs.getString("sgs_secure_c", null)
        coins = if (encCoins == null) {
            val legacy = prefs.getInt("c", GameData.START_COINS).coerceAtLeast(0)
            GameData.encodeCoins(legacy).also { prefs.edit().putString("sgs_secure_c", it).apply() }
            legacy
        } else {
            GameData.decodeCoins(encCoins)
        }

        highScore = prefs.getInt("h", 0).coerceAtLeast(0)
        currentLevel = prefs.getInt("curLv", 1).coerceIn(1, 15)
        if (!isLevelUnlocked(currentLevel)) {
            currentLevel = 1
        }

        currentRealSpeciesIdx = prefs.getInt("real_sp_idx", 0).coerceIn(0, realSnakeSpeciesList.lastIndex)
        if (!isRealSpeciesUnlocked(currentRealSpeciesIdx)) {
            currentRealSpeciesIdx = 0
        }

        selectedFood = prefs.getInt("sel_food", 0).coerceIn(0, GameData.foodItems.size - 1)
        selectedBody = prefs.getInt("sel_body", 0).coerceIn(0, GameData.bodyItems.size - 1)
        selectedFull = prefs.getInt("sel_full", 0).coerceIn(0, GameData.fullBodies.size - 1)
        selectedHead = prefs.getInt("sel_head", 0).coerceIn(0, GameData.heads.size - 1)

        soundOn = prefs.getBoolean("soundOn", true)
        vibOn = prefs.getBoolean("vibOn", true)
        trailOn = prefs.getBoolean("trailOn", true)
    }

    private fun updateCoins(newValue: Int) {
        coins = newValue.coerceAtLeast(0)
        prefs.edit().putString("sgs_secure_c", GameData.encodeCoins(coins)).apply()
        syncAllUi()
    }

    private fun isLevelUnlocked(level: Int): Boolean {
        if (level <= 1) return true
        return prefs.getBoolean("lvUnlock_$level", false)
    }

    private fun highestUnlockedLevel(): Int {
        var maxLv = 1
        for (lv in 1..15) {
            if (isLevelUnlocked(lv)) maxLv = lv
        }
        return maxLv
    }

    private fun isRealSpeciesUnlocked(index: Int): Boolean {
        if (index <= 0) return true
        return prefs.getBoolean("realSpUnlock_$index", false)
    }

    private fun highestUnlockedRealSpeciesCount(): Int {
        var count = 1
        for (i in 1 until realSnakeSpeciesList.size) {
            if (isRealSpeciesUnlocked(i)) count = i + 1
        }
        return count
    }

    private fun isItemUnlocked(prefix: String, index: Int): Boolean {
        return prefs.getBoolean("${prefix}_$index", false)
    }

    private fun unlockItem(prefix: String, index: Int) {
        prefs.edit().putBoolean("${prefix}_$index", true).apply()
    }

    private fun updateCanvasHeightForMode() {
        // +20dp taller than 224dp for REAL_30 mode
        val targetHeightDp = if (playMode == PlayMode.REAL_30) 244 else 164
        val lp = canvasFrame.layoutParams
        if (lp != null && lp.height != dp(targetHeightDp)) {
            lp.height = dp(targetHeightDp)
            canvasFrame.layoutParams = lp
        }
    }

    private fun switchToClassicMode(autoBegin: Boolean = false) {
        realSnakeModeView.stopLoop()
        playMode = PlayMode.CLASSIC_15
        updateCanvasHeightForMode()
        gameView.visibility = View.VISIBLE
        realSnakeModeView.visibility = View.GONE
        syncAllUi()
        gameView.startNewMatch(autoBegin = autoBegin)
    }

    private fun switchToRealSnakeMode(speciesIdx: Int = currentRealSpeciesIdx, autoBegin: Boolean = false) {
        val safeIdx = speciesIdx.coerceIn(0, realSnakeSpeciesList.lastIndex)
        if (!isRealSpeciesUnlocked(safeIdx)) return
        gameView.stopLoop()
        playMode = PlayMode.REAL_30
        updateCanvasHeightForMode()
        currentRealSpeciesIdx = safeIdx
        prefs.edit().putInt("real_sp_idx", currentRealSpeciesIdx).apply()
        gameView.visibility = View.GONE
        realSnakeModeView.visibility = View.VISIBLE
        realSnakeModeView.selectSpecies(currentRealSpeciesIdx, autoBegin = autoBegin)
        syncAllUi()
    }

    private fun pauseActiveMode() {
        if (playMode == PlayMode.REAL_30) {
            realSnakeModeView.pauseMatch()
        } else {
            gameView.pauseMatch()
        }
    }

    private fun steerActiveMode(dir: GameView.Direction) {
        if (playMode == PlayMode.REAL_30) {
            realSnakeModeView.steer(dir)
        } else {
            gameView.steer(dir)
        }
    }

    private fun togglePauseActiveMode() {
        if (playMode == PlayMode.REAL_30) {
            realSnakeModeView.togglePauseMatch()
        } else {
            gameView.togglePauseMatch()
        }
    }

    private fun buildRootLayout(): FrameLayout {
        val hostFrame = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.parseColor("#080810"))
        }

        drawerLayout = DrawerLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setScrimColor(Color.argb(170, 0, 0, 0))
            setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED, GravityCompat.START)
            setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED, GravityCompat.END)
        }

        val mainColumn = LinearLayout(this).apply {
            layoutParams = DrawerLayout.LayoutParams(
                DrawerLayout.LayoutParams.MATCH_PARENT,
                DrawerLayout.LayoutParams.MATCH_PARENT
            )
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(12), dp(10), dp(12), dp(20))
            setBackgroundColor(Color.parseColor("#080810"))
        }

        val topSpaceAndNav = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(110)).apply {
                bottomMargin = dp(6)
            }
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.BOTTOM
        }

        val topNavRow = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val leftMenuBtn = makeSmallActionBtn("MENU") {
            drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED, GravityCompat.START)
            drawerLayout.openDrawer(GravityCompat.START)
        }
        val topSpacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(1), 1f)
        }
        val rightSetBtn = makeSmallActionBtn("SET") {
            drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED, GravityCompat.END)
            drawerLayout.openDrawer(GravityCompat.END)
        }
        topNavRow.addView(leftMenuBtn)
        topNavRow.addView(topSpacer)
        topNavRow.addView(rightSetBtn)
        topSpaceAndNav.addView(topNavRow)
        mainColumn.addView(topSpaceAndNav)

        val playerBox = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(5)
            }
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(3), dp(8), dp(3))
            background = makeBoxDrawable("#111111", "#00ffff", 8f, 1)
            setOnClickListener { openProfilePanel() }
        }

        val avatarView = object : View(this) {
            private val p = Paint(Paint.ANTI_ALIAS_FLAG)
            private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                p.color = Color.parseColor("#0a0a1a")
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
                p.color = Color.CYAN
                canvas.drawCircle(width * 0.5f, height * 0.5f, width * 0.36f, p)
                tp.color = Color.BLACK
                tp.typeface = Typeface.DEFAULT_BOLD
                tp.textSize = width * 0.32f
                canvas.drawText("SGS", width * 0.5f, height * 0.62f, tp)
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(dp(24), dp(24)).apply {
                rightMargin = dp(6)
            }
            background = makeBoxDrawable("#0a0a1a", "#ffffff", 5f, 1)
        }
        playerBox.addView(avatarView)

        val idColumn = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            orientation = LinearLayout.VERTICAL
        }
        playerIdText = TextView(this).apply {
            setTextColor(Color.CYAN)
            textSize = 9.5f
            typeface = Typeface.DEFAULT_BOLD
        }
        unlockInfoText = TextView(this).apply {
            setTextColor(Color.parseColor("#aaaaaa"))
            textSize = 8f
        }
        idColumn.addView(playerIdText)
        idColumn.addView(unlockInfoText)
        playerBox.addView(idColumn)

        curLvBadgeText = TextView(this).apply {
            setTextColor(Color.BLACK)
            textSize = 8.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(7), dp(2), dp(7), dp(2))
            background = makeBoxDrawable("#00ffff", "#00ffff", 9f, 0)
        }
        playerBox.addView(curLvBadgeText)
        mainColumn.addView(playerBox)

        val gameWrap = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(8)
            }
            orientation = LinearLayout.VERTICAL
        }

        val hudBar = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(24)).apply {
                bottomMargin = dp(2)
            }
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, dp(8), 0)
            background = makeBoxDrawable("#11111e", "#00ffff", 7f, 1)
        }

        coinTopText = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.95f)
            setTextColor(Color.CYAN)
            textSize = 9f
            typeface = Typeface.DEFAULT_BOLD
        }
        scoreLvTopText = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.35f)
            setTextColor(Color.parseColor("#ffeb3b"))
            textSize = 8.8f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        speedTopText = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f)
            setTextColor(Color.CYAN)
            textSize = 8.8f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.END
        }
        soundTopText = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                leftMargin = dp(6)
            }
            setTextColor(Color.parseColor("#00ff88"))
            textSize = 9f
            typeface = Typeface.DEFAULT_BOLD
            setOnClickListener { toggleSound() }
        }

        hudBar.addView(coinTopText)
        hudBar.addView(scoreLvTopText)
        hudBar.addView(speedTopText)
        hudBar.addView(soundTopText)
        gameWrap.addView(hudBar)

        canvasFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(164))
            background = makeBoxDrawable("#000000", "#00ffff", 12f, 2)
            clipToOutline = true
        }
        gameView = GameView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            onHudChanged = { sc, spd, lv ->
                runOnUiThread {
                    if (playMode == PlayMode.CLASSIC_15) {
                        scoreLvTopText.text = "SC $sc | Lv $lv"
                        speedTopText.text = "SPD ${spd}ms"
                    }
                }
            }
            onCoinsEarned = { amount, _ ->
                runOnUiThread {
                    updateCoins(coins + amount)
                }
            }
            onGameOver = { finalScore, _ ->
                runOnUiThread {
                    if (finalScore > highScore) {
                        highScore = finalScore
                        prefs.edit().putInt("h", highScore).apply()
                    }
                    syncAllUi()
                }
            }
        }
        realSnakeModeView = RealSnakeModeView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            visibility = View.GONE
            onHudChanged = { sc, eaten, goal, spNo, spName, spd ->
                runOnUiThread {
                    if (playMode == PlayMode.REAL_30) {
                        val spdText = String.format(Locale.US, "%.1f", spd)
                        scoreLvTopText.text = "R$spNo $spName ($eaten/$goal)"
                        speedTopText.text = "SPD $spdText | S:$sc"
                    }
                }
            }
            onCoinsEarned = { amount, _ ->
                runOnUiThread {
                    updateCoins(coins + amount)
                }
            }
            onGameOver = { finalScore, _ ->
                runOnUiThread {
                    if (finalScore > highScore) {
                        highScore = finalScore
                        prefs.edit().putInt("h", highScore).apply()
                    }
                    syncAllUi()
                }
            }
            onLevelCompleted = { spNo, _, _ ->
                runOnUiThread {
                    val completedIdx = (spNo - 1).coerceIn(0, realSnakeSpeciesList.lastIndex)
                    prefs.edit().putBoolean("realSpDone_$completedIdx", true).apply()
                    syncAllUi()
                }
            }
        }

        canvasFrame.addView(gameView)
        canvasFrame.addView(realSnakeModeView)
        gameWrap.addView(canvasFrame)
        mainColumn.addView(gameWrap)

        val dpadGrid = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }

        val rowTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(7))
        }
        rowTop.addView(makeControlButton("↑", isOk = false) { steerActiveMode(GameView.Direction.UP) })
        dpadGrid.addView(rowTop)

        val rowMid = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(7))
        }
        rowMid.addView(makeControlButton("←", isOk = false) { steerActiveMode(GameView.Direction.LEFT) })
        val okBtn = makeControlButton("OK", isOk = true) { togglePauseActiveMode() }.apply {
            (layoutParams as LinearLayout.LayoutParams).apply {
                leftMargin = dp(9)
                rightMargin = dp(9)
            }
        }
        rowMid.addView(okBtn)
        rowMid.addView(makeControlButton("→", isOk = false) { steerActiveMode(GameView.Direction.RIGHT) })
        dpadGrid.addView(rowMid)

        val rowBot = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        rowBot.addView(makeControlButton("↓", isOk = false) { steerActiveMode(GameView.Direction.DOWN) })
        dpadGrid.addView(rowBot)
        mainColumn.addView(dpadGrid)

        drawerLayout.addView(mainColumn)
        drawerLayout.addView(buildLeftDrawer())
        drawerLayout.addView(buildRightDrawer())
        drawerLayout.addDrawerListener(object : DrawerLayout.SimpleDrawerListener() {
            override fun onDrawerClosed(drawerView: View) {
                val params = drawerView.layoutParams as? DrawerLayout.LayoutParams
                if (params != null) {
                    drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED, params.gravity)
                }
            }
        })
        hostFrame.addView(drawerLayout)

        panelContainer = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.argb(245, 0, 0, 0))
            visibility = View.GONE
            isClickable = true
            isFocusable = true
        }
        hostFrame.addView(panelContainer)

        loadingOverlay = buildLoadingOverlay()
        hostFrame.addView(loadingOverlay)

        return hostFrame
    }

    private fun buildLeftDrawer(): LinearLayout {
        return LinearLayout(this).apply {
            layoutParams = DrawerLayout.LayoutParams(dp(180), DrawerLayout.LayoutParams.MATCH_PARENT, GravityCompat.START)
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(112), dp(12), dp(20))
            setBackgroundColor(Color.parseColor("#0c0c16"))

            val headerRow = LinearLayout(this@MainActivity).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(10)
                }
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            headerRow.addView(TextView(this@MainActivity).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                text = "LEFT MENU"
                setTextColor(Color.CYAN)
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
            })
            headerRow.addView(Button(this@MainActivity).apply {
                layoutParams = LinearLayout.LayoutParams(dp(28), dp(28))
                text = "X"
                setTextColor(Color.BLACK)
                textSize = 10.5f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, 0, 0, 0)
                background = makeBoxDrawable("#00ffff", "#ffffff", 14f, 1)
                setOnClickListener { drawerLayout.closeDrawer(GravityCompat.START) }
            })
            addView(headerRow)

            addView(makeDrawerBtn("REAL SNAKE WORLD", "#15151f", "#00ff88") {
                drawerLayout.closeDrawer(GravityCompat.START)
                openRealSnakesPanel(DrawerSource.LEFT)
            })
            addView(makeDrawerBtn("CLASSIC SNAKE", "#15151f", "#00ffff") {
                drawerLayout.closeDrawer(GravityCompat.START)
                openLevelsPanel(DrawerSource.LEFT)
            })
            addView(makeDrawerBtn("SHOP UNIQUE", "#15151f", "#00ffff") {
                drawerLayout.closeDrawer(GravityCompat.START)
                openShopPanel(0, DrawerSource.LEFT)
            })
            addView(makeDrawerBtn("SPIN WHEEL", "#15151f", "#00ff88") {
                drawerLayout.closeDrawer(GravityCompat.START)
                openSpinWheelPanel(DrawerSource.LEFT)
            })
            addView(makeDrawerBtn("EXIT APP", "#ff4444", "#ffffff") {
                drawerLayout.closeDrawer(GravityCompat.START)
                showExitConfirmDialog()
            })
        }
    }

    private fun buildRightDrawer(): LinearLayout {
        return LinearLayout(this).apply {
            layoutParams = DrawerLayout.LayoutParams(dp(180), DrawerLayout.LayoutParams.MATCH_PARENT, GravityCompat.END)
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(112), dp(12), dp(20))
            setBackgroundColor(Color.parseColor("#0c0c16"))

            val headerRow = LinearLayout(this@MainActivity).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(10)
                }
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            headerRow.addView(TextView(this@MainActivity).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                text = "RIGHT MENU"
                setTextColor(Color.parseColor("#00ff88"))
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
            })
            headerRow.addView(Button(this@MainActivity).apply {
                layoutParams = LinearLayout.LayoutParams(dp(28), dp(28))
                text = "X"
                setTextColor(Color.BLACK)
                textSize = 10.5f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, 0, 0, 0)
                background = makeBoxDrawable("#00ff88", "#ffffff", 14f, 1)
                setOnClickListener { drawerLayout.closeDrawer(GravityCompat.END) }
            })
            addView(headerRow)

            addView(makeDrawerBtn("SETTINGS", "#00ff88", "#000000") {
                drawerLayout.closeDrawer(GravityCompat.END)
                openSettingsPanel(DrawerSource.RIGHT)
            })
            addView(makeDrawerBtn("SOUND ON/OFF", "#15151f", "#00ffff") {
                drawerLayout.closeDrawer(GravityCompat.END)
                toggleSound()
            })
            addView(makeDrawerBtn("OK PAUSE/PLAY", "#00ffff", "#000000") {
                drawerLayout.closeDrawer(GravityCompat.END)
                togglePauseActiveMode()
            })
        }
    }

    private fun showExitConfirmDialog() {
        pauseActiveMode()
        AlertDialog.Builder(this)
            .setTitle("EXIT ${GameData.GAME_NAME.uppercase()}")
            .setMessage("Are you sure you want to exit the game?")
            .setPositiveButton("YES") { _, _ ->
                finishAffinity()
            }
            .setNegativeButton("NO") { dialog, _ ->
                dialog.dismiss()
            }
            .show()
    }

    private fun buildLoadingOverlay(): FrameLayout {
        val overlay = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.BLACK)
            visibility = View.VISIBLE
            isClickable = true
            isFocusable = true
        }

        val centerCol = LinearLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
        }

        val logoBox = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(84), dp(84)).apply {
                bottomMargin = dp(18)
            }
            text = "SGS"
            gravity = Gravity.CENTER
            setTextColor(Color.BLACK)
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#00ff88"), Color.CYAN)
            ).apply {
                cornerRadius = dp(18).toFloat()
                setStroke(dp(2), Color.WHITE)
            }
        }
        centerCol.addView(logoBox)

        val stepsCol = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(270), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(14)
            }
            orientation = LinearLayout.VERTICAL
        }

        val initialLabels = listOf(
            "☐ Engine Starting...",
            "☐ Levels Checking...",
            "☐ Skins Checking...",
            "☐ Coins & Local Sync...",
            "☐ Player Ready..."
        )
        stepViews = initialLabels.map { label ->
            TextView(this).apply {
                text = label
                setTextColor(Color.parseColor("#666666"))
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, dp(3), 0, dp(3))
                stepsCol.addView(this)
            }
        }
        centerCol.addView(stepsCol)

        val barBg = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(260), dp(8)).apply {
                bottomMargin = dp(6)
            }
            background = makeBoxDrawable("#1a1a1a", "#1a1a1a", 10f, 0)
            clipToOutline = true
        }
        progressBarFill = View(this).apply {
            layoutParams = FrameLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundColor(Color.parseColor("#00ff88"))
        }
        barBg.addView(progressBarFill)
        centerCol.addView(barBg)

        loadPercentText = TextView(this).apply {
            text = "0%"
            setTextColor(Color.parseColor("#00ff88"))
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
        }
        centerCol.addView(loadPercentText)

        overlay.addView(centerCol)
        return overlay
    }

    private fun startFiveStepLoading() {
        loadProgress = 0
        loadingFinished = false

        val completedSteps = listOf(
            "☑ Engine Hissing Active - SGS Core",
            "☑ 15 Classic & 30 Real Snakes Ready",
            "☑ Skins OK - Food Body Head Ready",
            "☑ Coins Encrypted & Local Secure",
            "☑ Player Ready - Snake Changer SGS"
        )
        val thresholds = listOf(5, 28, 48, 70, 88)
        val maxFillWidth = dp(260)

        progressBarFill.pivotX = 0f
        progressBarFill.pivotY = dp(4).toFloat()
        progressBarFill.scaleX = 0f
        progressBarFill.layoutParams = FrameLayout.LayoutParams(
            maxFillWidth,
            ViewGroup.LayoutParams.MATCH_PARENT
        )

        val anim = ValueAnimator.ofFloat(0f, 100f).apply {
            duration = 1150L
            interpolator = android.view.animation.LinearInterpolator()
            addUpdateListener { valueAnimator ->
                if (loadingFinished) return@addUpdateListener
                val exactPct = valueAnimator.animatedValue as Float
                val displayPct = exactPct.toInt().coerceIn(0, 100)
                if (displayPct != loadProgress) {
                    loadProgress = displayPct
                    loadPercentText.text = "$loadProgress%"
                    for (i in thresholds.indices) {
                        if (loadProgress >= thresholds[i] && stepViews[i].currentTextColor != Color.parseColor("#00ff88")) {
                            stepViews[i].text = completedSteps[i]
                            stepViews[i].setTextColor(Color.parseColor("#00ff88"))
                        }
                    }
                }
                progressBarFill.scaleX = (exactPct / 100f).coerceIn(0f, 1f)
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (!loadingFinished) {
                        loadProgress = 100
                        loadPercentText.text = "100%"
                        progressBarFill.scaleX = 1f
                        for (i in completedSteps.indices) {
                            stepViews[i].text = completedSteps[i]
                            stepViews[i].setTextColor(Color.parseColor("#00ff88"))
                        }
                        finishLoadingAndEnterGame()
                    }
                }
            })
        }

        loadingTimer = Runnable { anim.cancel() }
        anim.start()
    }

    private fun finishLoadingAndEnterGame() {
        if (loadingFinished) return
        loadingFinished = true
        loadingTimer?.let { uiHandler.removeCallbacks(it) }
        loadingOverlay.animate()
            .alpha(0f)
            .setDuration(180L)
            .withEndAction {
                loadingOverlay.visibility = View.GONE
                loadingOverlay.alpha = 1f
                progressBarFill.scaleX = 1f
                syncAllUi()
                gameView.startNewMatch(autoBegin = false)
            }
            .start()
    }

    private fun openRealSnakesPanel(source: DrawerSource = DrawerSource.NONE) {
        pauseActiveMode()
        showPanel(title = "REAL SNAKE WORLD - 30 Level Cards", source = source) { body ->
            val modeSwitchCard = LinearLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(10)
                }
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(8), dp(10), dp(8))
                background = makeBoxDrawable("#11111e", "#00ffff", 12f, 1)
            }
            val activeSp = realSnakeSpeciesList[currentRealSpeciesIdx.coerceIn(0, realSnakeSpeciesList.lastIndex)]
            modeSwitchCard.addView(TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                text = if (playMode == PlayMode.REAL_30) {
                    "Active: Lv${activeSp.id} ${activeSp.name} (Real 30)"
                } else {
                    "Mode: Classic Snake (15)"
                }
                setTextColor(Color.CYAN)
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
            })
            modeSwitchCard.addView(Button(this).apply {
                text = "CLASSIC SNAKE"
                setTextColor(Color.BLACK)
                textSize = 9f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(10), dp(4), dp(10), dp(4))
                background = makeBoxDrawable("#ffeb3b", "#ffeb3b", 16f, 0)
                setOnClickListener {
                    closePanel(returnToDrawer = false)
                    switchToClassicMode(autoBegin = true)
                }
            })
            body.addView(modeSwitchCard)

            // 2-column box card layout for all 30 levels
            var i = 0
            while (i < realSnakeSpeciesList.size) {
                val pairRow = LinearLayout(this).apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(8)
                    }
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.TOP
                }

                val leftCard = buildRealLevelBoxCard(i)
                (leftCard.layoutParams as LinearLayout.LayoutParams).rightMargin = dp(4)
                pairRow.addView(leftCard)

                if (i + 1 < realSnakeSpeciesList.size) {
                    val rightCard = buildRealLevelBoxCard(i + 1)
                    (rightCard.layoutParams as LinearLayout.LayoutParams).leftMargin = dp(4)
                    pairRow.addView(rightCard)
                } else {
                    pairRow.addView(View(this).apply {
                        layoutParams = LinearLayout.LayoutParams(0, dp(1), 1f)
                    })
                }

                body.addView(pairRow)
                i += 2
            }
        }
    }

    private fun buildRealLevelBoxCard(idx: Int): LinearLayout {
        val sp = realSnakeSpeciesList[idx]
        val unlocked = isRealSpeciesUnlocked(idx)
        val completed = prefs.getBoolean("realSpDone_$idx", false)
        val isCurrentPlaying = playMode == PlayMode.REAL_30 && currentRealSpeciesIdx == idx
        val coinCost = realSnakeUnlockCoinCost(sp.id)

        val borderHex = when {
            isCurrentPlaying -> "#00ffff"
            unlocked -> "#00ff88"
            else -> "#ff5555"
        }

        val card = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            orientation = LinearLayout.VERTICAL
            setPadding(dp(9), dp(8), dp(9), dp(8))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#141422"), Color.parseColor("#1d1d33"))
            ).apply {
                cornerRadius = dp(12).toFloat()
                setStroke(dp(if (isCurrentPlaying) 3 else 2), Color.parseColor(borderHex))
            }
        }

        val topRow = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(4)
            }
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val swatch = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(11), dp(11)).apply {
                rightMargin = dp(6)
            }
            background = GradientDrawable().apply {
                setColor(sp.c1)
                cornerRadius = dp(6).toFloat()
                setStroke(dp(1), sp.c2)
            }
        }
        topRow.addView(swatch)

        topRow.addView(TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            text = "LV ${sp.id}"
            setTextColor(if (isCurrentPlaying) Color.CYAN else Color.WHITE)
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
        })

        val badgeText = when {
            isCurrentPlaying -> "ACTIVE"
            completed -> "DONE"
            unlocked -> "OPEN"
            else -> "LOCK"
        }
        val badgeColor = when {
            isCurrentPlaying -> "#00ffff"
            completed -> "#00ff88"
            unlocked -> "#ffeb3b"
            else -> "#ff5555"
        }
        topRow.addView(TextView(this).apply {
            text = badgeText
            setTextColor(Color.BLACK)
            textSize = 7.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(5), dp(1), dp(5), dp(1))
            background = makeBoxDrawable(badgeColor, badgeColor, 6f, 0)
        })
        card.addView(topRow)

        card.addView(TextView(this).apply {
            text = sp.name
            setTextColor(Color.WHITE)
            textSize = 9.5f
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
        })

        val startSpdStr = String.format(Locale.US, "%.1f", sp.speed)
        card.addView(TextView(this).apply {
            text = "Goal ${sp.goal} • SPD $startSpdStr"
            setTextColor(Color.parseColor("#cbd5e1"))
            textSize = 8f
            setPadding(0, dp(1), 0, dp(4))
        })

        val statusLine = when {
            isCurrentPlaying -> "Currently Playing Lv${sp.id}"
            completed -> "Goal Done • Buy Next ($coinCost)"
            unlocked -> "Unlocked • Goal ${sp.goal}"
            else -> "Locked • Buy $coinCost Coins"
        }
        card.addView(TextView(this).apply {
            text = statusLine
            setTextColor(if (unlocked) Color.parseColor("#00ff88") else Color.parseColor("#ffaa44"))
            textSize = 7.8f
            setPadding(0, 0, 0, dp(5))
        })

        val btnLabel = when {
            isCurrentPlaying -> "PLAYING"
            unlocked -> "PLAY"
            else -> "UNLOCK $coinCost"
        }
        val btnBg = when {
            isCurrentPlaying -> "#00ffff"
            unlocked -> "#00ff88"
            else -> "#ff9900"
        }

        card.addView(Button(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(28))
            text = btnLabel
            setTextColor(Color.BLACK)
            textSize = 8.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, 0)
            background = makeBoxDrawable(btnBg, btnBg, 8f, 0)
            setOnClickListener {
                if (unlocked) {
                    closePanel(returnToDrawer = false)
                    switchToRealSnakeMode(idx, autoBegin = true)
                } else if (coins >= coinCost) {
                    updateCoins(coins - coinCost)
                    prefs.edit().putBoolean("realSpUnlock_$idx", true).apply()
                    closePanel(returnToDrawer = false)
                    switchToRealSnakeMode(idx, autoBegin = true)
                } else {
                    showSimpleDialog(
                        "Locked Level ${sp.id} (${sp.name})",
                        "Complete previous goal or unlock with $coinCost Coins.\nYou have $coins Coins."
                    )
                }
            }
        })

        return card
    }

    private fun openSettingsPanel(source: DrawerSource = DrawerSource.NONE) {
        pauseActiveMode()
        showPanel(title = "SETTINGS & GAME INFO - ${GameData.GAME_NAME}", source = source) { body ->
            val realUnlockedCount = highestUnlockedRealSpeciesCount()
            val curRealNo = currentRealSpeciesIdx + 1
            body.addView(makeInfoCard(
                title = "${GameData.GAME_NAME.uppercase()} - ${GameData.BRAND}",
                lines = listOf(
                    "ID: $playerId",
                    "Classic: Lv $currentLevel / 15 | Real World: Lv $curRealNo / 30 (Unlocked $realUnlockedCount/30)",
                    "Coin: $coins | Best: $highScore"
                ),
                borderHex = "#00ffff",
                titleHex = "#00ffff"
            ))

            val rateCard = LinearLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(8)
                }
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(10), dp(10), dp(10), dp(10))
                background = makeBoxDrawable("#111111", "#ffeb3b", 12f, 2)
            }
            rateCard.addView(TextView(this).apply {
                text = "Rating 3+"
                setTextColor(Color.parseColor("#ffeb3b"))
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
            })
            rateCard.addView(TextView(this).apply {
                text = "Tap to Rate & Write Message (+${GameData.RATE_BONUS_COINS} Bonus Coins)"
                setTextColor(Color.parseColor("#aaaaaa"))
                textSize = 9.5f
                setPadding(0, dp(3), 0, dp(6))
            })
            rateCard.addView(Button(this).apply {
                text = "RATE US"
                setTextColor(Color.BLACK)
                textSize = 10.5f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(18), dp(5), dp(18), dp(5))
                background = makeBoxDrawable("#ffeb3b", "#ffeb3b", 20f, 0)
                setOnClickListener {
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GameData.RATE_US_URL)))
                    } catch (_: Exception) {
                    }
                    if (!prefs.getBoolean("rated", false)) {
                        prefs.edit().putBoolean("rated", true).apply()
                        updateCoins(coins + GameData.RATE_BONUS_COINS)
                        showSimpleDialog("Rating Recorded", "+${GameData.RATE_BONUS_COINS} Bonus Coins Added!")
                    }
                }
            })
            body.addView(rateCard)

            body.addView(makeToggleRow("Sound Effects", soundOn) {
                toggleSound()
                openSettingsPanel(source)
            })
            body.addView(makeToggleRow("Vibration", vibOn) {
                vibOn = !vibOn
                prefs.edit().putBoolean("vibOn", vibOn).apply()
                gameView.configureSettings(soundOn, vibOn, trailOn)
                realSnakeModeView.configureSettings(soundOn, vibOn, trailOn)
                openSettingsPanel(source)
            })
            body.addView(makeToggleRow("Trail Effect", trailOn) {
                trailOn = !trailOn
                prefs.edit().putBoolean("trailOn", trailOn).apply()
                gameView.configureSettings(soundOn, vibOn, trailOn)
                realSnakeModeView.configureSettings(soundOn, vibOn, trailOn)
                openSettingsPanel(source)
            })

            val resetRow = LinearLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(2)
                    bottomMargin = dp(8)
                }
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(8), dp(10), dp(8))
                background = makeBoxDrawable("#111111", "#222222", 10f, 1)
            }
            resetRow.addView(TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                text = "Secure Data Reset (Clears Score Only)"
                setTextColor(Color.WHITE)
                textSize = 10.5f
            })
            resetRow.addView(Button(this).apply {
                text = "SECURE RESET"
                setTextColor(Color.WHITE)
                textSize = 9.5f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(10), dp(5), dp(10), dp(5))
                background = makeBoxDrawable("#ff4444", "#ff4444", 18f, 0)
                setOnClickListener {
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("Secure Reset")
                        .setMessage("Reset your high score only? Coins, Levels & Shop items stay safe.")
                        .setPositiveButton("YES") { _, _ ->
                            highScore = 0
                            prefs.edit().putInt("h", 0).apply()
                            syncAllUi()
                            openSettingsPanel(source)
                        }
                        .setNegativeButton("NO", null)
                        .show()
                }
            })
            body.addView(resetRow)

            body.addView(makeInfoCard(
                title = "Game Info & Privacy Policy",
                lines = listOf(
                    "• Game: ${GameData.GAME_NAME} (${GameData.BRAND})",
                    "• Studio: ${GameData.STUDIO} | Developer: ${GameData.DEVELOPER}",
                    "• Age Rating: Everyone (3+)",
                    "• Modes: 15 Classic Snake levels + 30 Real Snake World species levels with custom skins, shop items & spin wheel.",
                    "• Local Storage: Coins, high scores, unlocked levels, shop items, and settings stay saved locally on your device.",
                    "• Permissions: Network access is used for online features/updates, and vibrate/notifications are used only for gameplay feedback."
                ),
                borderHex = "#00ff88",
                titleHex = "#00ff88"
            ))
        }
    }

    private fun openLevelsPanel(source: DrawerSource = DrawerSource.NONE) {
        pauseActiveMode()
        showPanel(title = "CLASSIC SNAKE - 15 Levels", source = source) { body ->
            for (lv in 1..15) {
                val cfg = GameData.safeLevel(lv)
                val fullModel = GameData.safeFull(cfg.full)
                val cost = GameData.levelCosts[lv - 1]
                val unlocked = isLevelUnlocked(lv)
                val isCurrent = playMode == PlayMode.CLASSIC_15 && currentLevel == lv

                val borderHex = when {
                    isCurrent -> "#00ffff"
                    unlocked -> "#00ff88"
                    else -> "#ff4444"
                }

                val card = LinearLayout(this).apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(8)
                    }
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                    background = makeBoxDrawable("#15151f", borderHex, 12f, 2)
                }

                val infoCol = LinearLayout(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    orientation = LinearLayout.VERTICAL
                }
                val costLabel = if (cost == 0) "FREE" else "${cost} Coin"
                infoCol.addView(TextView(this).apply {
                    text = "Lv$lv ${fullModel.name} - $costLabel"
                    setTextColor(Color.WHITE)
                    textSize = 11f
                    typeface = Typeface.DEFAULT_BOLD
                })
                infoCol.addView(TextView(this).apply {
                    text = if (unlocked) "UNLOCKED - 15 Snakes Unique" else "LOCK ${cost} Coin"
                    setTextColor(if (unlocked) Color.parseColor("#00ff88") else Color.parseColor("#ff4444"))
                    textSize = 9f
                })
                card.addView(infoCol)

                val actionBtn = Button(this).apply {
                    text = if (unlocked) "PLAY" else "UNLOCK $cost"
                    setTextColor(if (unlocked) Color.BLACK else Color.WHITE)
                    textSize = 10f
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(dp(12), dp(6), dp(12), dp(6))
                    background = makeBoxDrawable(
                        if (unlocked) "#ffeb3b" else "#444444",
                        if (unlocked) "#ffeb3b" else "#444444",
                        18f,
                        0
                    )
                    setOnClickListener {
                        if (unlocked) {
                            currentLevel = lv
                            prefs.edit().putInt("curLv", currentLevel).apply()
                            closePanel(returnToDrawer = false)
                            switchToClassicMode(autoBegin = true)
                        } else if (coins >= cost) {
                            updateCoins(coins - cost)
                            prefs.edit()
                                .putBoolean("lvUnlock_$lv", true)
                                .putInt("curLv", lv)
                                .apply()
                            currentLevel = lv
                            closePanel(returnToDrawer = false)
                            switchToClassicMode(autoBegin = true)
                        } else {
                            showSimpleDialog("Not Enough Coins", "Need $cost Coins. You have $coins Coins.")
                        }
                    }
                }
                card.addView(actionBtn)
                body.addView(card)
            }
        }
    }

    private fun openSpinWheelPanel(source: DrawerSource = DrawerSource.NONE) {
        pauseActiveMode()
        adManager.preloadSpinRewardedAd()
        showPanel(title = "SPIN WHEEL - Reward 1500/2000/3000 Coins", source = source) { body ->
            val wrap = LinearLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(12), dp(12), dp(12), dp(12))
            }

            val wheelView = object : View(this) {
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
                private val labels = listOf("1500", "2000", "3000", "1500", "2000", "3000")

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
                    bottomMargin = dp(12)
                }
            }
            wrap.addView(wheelView)

            val resultText = TextView(this).apply {
                text = "Current Coins: $coins"
                setTextColor(Color.parseColor("#00ff88"))
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, 0, 0, dp(10))
            }
            wrap.addView(resultText)

            val spinBtn = Button(this).apply {
                text = "SPIN WHEEL (+1500 / 2000 / 3000)"
                setTextColor(Color.BLACK)
                textSize = 10.5f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(18), dp(8), dp(18), dp(8))
                background = GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(Color.CYAN, Color.MAGENTA)
                ).apply { cornerRadius = dp(24).toFloat() }
            }

            fun startWheelSpin() {
                resultText.text = "Spinning..."
                val reward = GameData.spinRewards[Random.nextInt(GameData.spinRewards.size)]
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
                    addListener(object : android.animation.AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: android.animation.Animator) {
                            updateCoins(coins + reward)
                            resultText.text = "Won +$reward Coins! Total: $coins"
                            spinBtn.isEnabled = true
                        }
                    })
                    start()
                }
            }

            spinBtn.setOnClickListener {
                spinBtn.isEnabled = false
                resultText.text = "Preparing Spin..."
                adManager.showSpinRewardedAd(
                    onProceedToSpin = {
                        startWheelSpin()
                    }
                )
            }
            wrap.addView(spinBtn)
            body.addView(wrap)
        }
    }

    private fun openShopPanel(activeTab: Int, source: DrawerSource = DrawerSource.NONE) {
        pauseActiveMode()
        showPanel(title = "SHOP UNIQUE - 4 Types", source = source) { body ->
            val tabBar = HorizontalScrollView(this).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(8)
                }
            }
            val tabRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            val tabNames = listOf("Food Shape", "Body Pattern", "Full Compact", "Head Char")
            tabNames.forEachIndexed { index, label ->
                val selected = index == activeTab
                tabRow.addView(Button(this).apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(32)).apply {
                        rightMargin = dp(6)
                    }
                    text = label
                    textSize = 9.5f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(if (selected) Color.BLACK else Color.WHITE)
                    setPadding(dp(11), 0, dp(11), 0)
                    background = makeBoxDrawable(
                        if (selected) "#00ffff" else "#111111",
                        if (selected) "#00ffff" else "#333333",
                        18f,
                        1
                    )
                    setOnClickListener { openShopPanel(index, source) }
                })
            }
            tabBar.addView(tabRow)
            body.addView(tabBar)

            when (activeTab) {
                0 -> GameData.foodItems.forEachIndexed { idx, item ->
                    val unlocked = isItemUnlocked("fP", idx) || idx == 0
                    val equipped = selectedFood == idx
                    body.addView(makeShopRow(
                        title = "${item.name} - ${item.shape} - ${item.price} Coin",
                        colorHex = item.colorHex,
                        unlocked = unlocked,
                        equipped = equipped,
                        price = item.price
                    ) {
                        if (unlocked) {
                            selectedFood = idx
                            prefs.edit().putInt("sel_food", idx).apply()
                            syncAllUi()
                            openShopPanel(0, source)
                        } else if (coins >= item.price) {
                            updateCoins(coins - item.price)
                            unlockItem("fP", idx)
                            selectedFood = idx
                            prefs.edit().putInt("sel_food", idx).apply()
                            syncAllUi()
                            openShopPanel(0, source)
                        } else {
                            showSimpleDialog("Not Enough Coins", "Need ${item.price} Coins. You have $coins Coins.")
                        }
                    })
                }

                1 -> GameData.bodyItems.forEachIndexed { idx, item ->
                    val unlocked = isItemUnlocked("bP", idx) || idx == 0
                    val equipped = selectedBody == idx
                    body.addView(makeShopRow(
                        title = "${item.name} - ${item.pattern} - ${item.price} Coin",
                        colorHex = item.colorHex,
                        unlocked = unlocked,
                        equipped = equipped,
                        price = item.price
                    ) {
                        if (unlocked) {
                            selectedBody = idx
                            prefs.edit().putInt("sel_body", idx).apply()
                            syncAllUi()
                            openShopPanel(1, source)
                        } else if (coins >= item.price) {
                            updateCoins(coins - item.price)
                            unlockItem("bP", idx)
                            selectedBody = idx
                            prefs.edit().putInt("sel_body", idx).apply()
                            syncAllUi()
                            openShopPanel(1, source)
                        } else {
                            showSimpleDialog("Not Enough Coins", "Need ${item.price} Coins. You have $coins Coins.")
                        }
                    })
                }

                2 -> GameData.fullBodies.forEachIndexed { idx, item ->
                    val unlocked = isItemUnlocked("fbP", idx) || idx == 0
                    val equipped = selectedFull == idx
                    body.addView(makeShopRow(
                        title = "${item.name} - ${item.pattern} - ${item.price} Coin",
                        colorHex = item.dotHex,
                        unlocked = unlocked,
                        equipped = equipped,
                        price = item.price
                    ) {
                        if (unlocked) {
                            selectedFull = idx
                            prefs.edit().putInt("sel_full", idx).apply()
                            syncAllUi()
                            openShopPanel(2, source)
                        } else if (coins >= item.price) {
                            updateCoins(coins - item.price)
                            unlockItem("fbP", idx)
                            selectedFull = idx
                            prefs.edit().putInt("sel_full", idx).apply()
                            syncAllUi()
                            openShopPanel(2, source)
                        } else {
                            showSimpleDialog("Not Enough Coins", "Need ${item.price} Coins. You have $coins Coins.")
                        }
                    })
                }

                else -> GameData.heads.forEachIndexed { idx, item ->
                    val unlocked = isItemUnlocked("hP", idx) || idx == 0
                    val equipped = selectedHead == idx
                    body.addView(makeShopRow(
                        title = "Head ${item.name} ${item.emoji} - ${item.price} Coin",
                        colorHex = item.colorHex,
                        unlocked = unlocked,
                        equipped = equipped,
                        price = item.price
                    ) {
                        if (unlocked) {
                            selectedHead = idx
                            prefs.edit().putInt("sel_head", idx).apply()
                            syncAllUi()
                            openShopPanel(3, source)
                        } else if (coins >= item.price) {
                            updateCoins(coins - item.price)
                            unlockItem("hP", idx)
                            selectedHead = idx
                            prefs.edit().putInt("sel_head", idx).apply()
                            syncAllUi()
                            openShopPanel(3, source)
                        } else {
                            showSimpleDialog("Not Enough Coins", "Need ${item.price} Coins. You have $coins Coins.")
                        }
                    })
                }
            }
        }
    }

    private fun openProfilePanel() {
        pauseActiveMode()
        showPanel(title = "PLAYER PROFILE & SGS ID", source = DrawerSource.NONE) { body ->
            val realUnlockedCount = highestUnlockedRealSpeciesCount()
            val curRealNo = currentRealSpeciesIdx + 1
            body.addView(makeInfoCard(
                title = "SGS PLAYER ID: $playerId",
                lines = listOf(
                    "Classic Snake: Lv $currentLevel / 15",
                    "Real Snake World: Lv $curRealNo / 30 (Unlocked $realUnlockedCount/30 | Left ${30 - realUnlockedCount})",
                    "Coins: $coins | High Score: $highScore",
                    "Status: Secure ID - Locked & Protected"
                ),
                borderHex = "#00ffff",
                titleHex = "#00ffff"
            ))
        }
    }

    private fun showPanel(title: String, source: DrawerSource, populate: (LinearLayout) -> Unit) {
        if (source != DrawerSource.NONE) {
            lastDrawerSource = source
        }
        panelContainer.removeAllViews()
        panelContainer.visibility = View.VISIBLE
        panelContainer.setBackgroundColor(Color.argb(215, 5, 8, 16))

        val sheet = LinearLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(116), dp(10), dp(18))
            setBackgroundColor(Color.TRANSPARENT)
        }

        val header = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setBackgroundColor(Color.BLACK)
        }
        header.addView(TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            text = title
            setTextColor(Color.CYAN)
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
        })
        header.addView(Button(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
            text = "X"
            setTextColor(Color.BLACK)
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, 0)
            background = makeBoxDrawable("#00ffff", "#ffffff", 17f, 2)
            setOnClickListener { closePanel(returnToDrawer = true) }
        })
        sheet.addView(header)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            setPadding(dp(12), dp(8), dp(12), dp(12))
        }
        val contentCol = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            orientation = LinearLayout.VERTICAL
        }
        populate(contentCol)
        scroll.addView(contentCol)
        sheet.addView(scroll)

        panelContainer.addView(sheet)
    }

    private fun closePanel(returnToDrawer: Boolean = true) {
        wheelAnimator?.cancel()
        panelContainer.visibility = View.GONE
        panelContainer.removeAllViews()
        gameView.invalidate()
        realSnakeModeView.invalidate()

        val sourceToRestore = lastDrawerSource
        lastDrawerSource = DrawerSource.NONE
        if (returnToDrawer) {
            when (sourceToRestore) {
                DrawerSource.LEFT -> drawerLayout.openDrawer(GravityCompat.START)
                DrawerSource.RIGHT -> drawerLayout.openDrawer(GravityCompat.END)
                DrawerSource.NONE -> Unit
            }
        }
    }

    private fun toggleSound() {
        soundOn = !soundOn
        prefs.edit().putBoolean("soundOn", soundOn).apply()
        gameView.configureSettings(soundOn, vibOn, trailOn)
        realSnakeModeView.configureSettings(soundOn, vibOn, trailOn)
        syncAllUi()
    }

    private fun syncAllUi() {
        val maxLv = highestUnlockedLevel()
        playerIdText.text = "ID: $playerId"
        unlockInfoText.text = "Unlock: Lv $maxLv/15 | Left: ${15 - maxLv}"
        coinTopText.text = "COIN $coins"
        soundTopText.text = if (soundOn) "SOUND" else "MUTE"

        gameView.configureSettings(soundOn, vibOn, trailOn)
        gameView.applyTheme(currentLevel, selectedFood, selectedBody, selectedFull, selectedHead)
        realSnakeModeView.configureSettings(soundOn, vibOn, trailOn)

        if (playMode == PlayMode.REAL_30) {
            val sp = realSnakeModeView.getCurrentSpecies()
            val spdStr = String.format(Locale.US, "%.1f", realSnakeModeView.getActiveSpeed())
            curLvBadgeText.text = "R${sp.id}"
            scoreLvTopText.text = "R${sp.id} ${sp.name} (0/${sp.goal})"
            speedTopText.text = "SPD $spdStr | S:0"
            canvasFrame.background = makeBoxDrawable(formatHex(sp.bg1), formatHex(sp.c1), 12f, 2)
        } else {
            curLvBadgeText.text = "Lv $currentLevel"
            scoreLvTopText.text = "SC ${gameView.getCurrentScore()} | Lv $currentLevel"
            speedTopText.text = "SPD ${gameView.getSpeedMs()}ms"
            canvasFrame.background = makeBoxDrawable("#000000", "#00ffff", 12f, 2)
        }
    }

    private fun formatHex(colorInt: Int): String = String.format("#%06X", 0xFFFFFF and colorInt)

    private fun showSimpleDialog(title: String, message: String) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("OK", null)
            .show()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (panelContainer.visibility == View.VISIBLE) {
            closePanel(returnToDrawer = true)
            return
        }
        if (drawerLayout.isDrawerOpen(GravityCompat.START) || drawerLayout.isDrawerOpen(GravityCompat.END)) {
            drawerLayout.closeDrawers()
            return
        }
        showExitConfirmDialog()
    }

    override fun onResume() {
        super.onResume()
        adManager.onResume()
    }

    override fun onPause() {
        super.onPause()
        adManager.onPause()
        pauseActiveMode()
    }

    override fun onDestroy() {
        super.onDestroy()
        wheelAnimator?.cancel()
        loadingTimer?.let { uiHandler.removeCallbacks(it) }
        gameView.stopLoop()
        realSnakeModeView.stopLoop()
        adManager.onDestroy()
    }

    private fun makeControlButton(label: String, isOk: Boolean, onClick: () -> Unit): Button {
        return Button(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(84), dp(56))
            text = label
            textSize = if (isOk) 12f else 20f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (isOk) Color.BLACK else Color.CYAN)
            setPadding(0, 0, 0, 0)
            background = makeBoxDrawable(
                if (isOk) "#00ffff" else "#15151f",
                if (isOk) "#00ffff" else "#6600ffff",
                14f,
                2
            )
            setOnClickListener { onClick() }
        }
    }

    private fun makeSmallActionBtn(label: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(26))
            text = label
            textSize = 8.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.CYAN)
            setPadding(dp(9), 0, dp(9), 0)
            background = makeBoxDrawable("#15151f", "#6600ffff", 8f, 1)
            setOnClickListener { onClick() }
        }
    }

    private fun makeDrawerBtn(label: String, bgHex: String, textHex: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(38)).apply {
                bottomMargin = dp(7)
            }
            text = label
            textSize = 9.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor(textHex))
            background = makeBoxDrawable(bgHex, "#4400ffff", 9f, 1)
            setOnClickListener { onClick() }
        }
    }

    private fun makeToggleRow(label: String, enabled: Boolean, onClick: () -> Unit): LinearLayout {
        val accentHex = when (label) {
            "Sound Effects" -> "#00ffff"
            "Vibration" -> "#00ff88"
            "Trail Effect" -> "#ff9900"
            else -> "#ffeb3b"
        }
        return LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(3)
                bottomMargin = dp(10)
            }
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = makeBoxDrawable("#141926", accentHex, 12f, 1)

            addView(TextView(this@MainActivity).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                text = label
                setTextColor(Color.parseColor(accentHex))
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
            })
            addView(Button(this@MainActivity).apply {
                text = if (enabled) "ON" else "OFF"
                setTextColor(if (enabled) Color.BLACK else Color.WHITE)
                textSize = 9.5f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(14), dp(5), dp(14), dp(5))
                background = makeBoxDrawable(
                    if (enabled) accentHex else "#333846",
                    if (enabled) accentHex else "#555b6e",
                    18f,
                    1
                )
                setOnClickListener { onClick() }
            })
        }
    }

    private fun makeShopRow(
        title: String,
        colorHex: String,
        unlocked: Boolean,
        equipped: Boolean,
        price: Int,
        onClick: () -> Unit
    ): LinearLayout {
        return LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            }
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#15151f"), Color.parseColor("#1a1a2e"))
            ).apply {
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), Color.parseColor(if (equipped) "#00ff88" else "#222222"))
            }

            val dot = View(this@MainActivity).apply {
                layoutParams = LinearLayout.LayoutParams(dp(11), dp(11)).apply {
                    rightMargin = dp(8)
                }
                background = makeBoxDrawable(colorHex, "#ffffff", 6f, 1)
            }
            addView(dot)

            addView(TextView(this@MainActivity).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                text = title
                setTextColor(Color.WHITE)
                textSize = 9.5f
            })

            val btnLabel = when {
                equipped -> "EQUIPPED"
                unlocked -> "USE"
                else -> "$price COIN"
            }
            val btnBg = when {
                equipped -> "#00ff88"
                unlocked -> "#ffeb3b"
                else -> "#00ffff"
            }

            addView(Button(this@MainActivity).apply {
                text = btnLabel
                setTextColor(Color.BLACK)
                textSize = 9.5f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(11), dp(5), dp(11), dp(5))
                background = makeBoxDrawable(btnBg, btnBg, 18f, 0)
                setOnClickListener { onClick() }
            })
        }
    }

    private fun makeInfoCard(
        title: String,
        lines: List<String>,
        borderHex: String,
        titleHex: String
    ): LinearLayout {
        return LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = makeBoxDrawable("#111111", borderHex, 12f, 2)

            addView(TextView(this@MainActivity).apply {
                text = title
                setTextColor(Color.parseColor(titleHex))
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, 0, 0, dp(3))
            })
            lines.forEach { line ->
                addView(TextView(this@MainActivity).apply {
                    text = line
                    setTextColor(Color.parseColor("#cccccc"))
                    textSize = 9.5f
                    setPadding(0, dp(2), 0, dp(2))
                })
            }
        }
    }

    private fun makeBoxDrawable(fillHex: String, strokeHex: String, radiusDp: Float, strokeDp: Int): GradientDrawable {
        return GradientDrawable().apply {
            try {
                setColor(Color.parseColor(fillHex))
            } catch (_: Exception) {
                setColor(Color.BLACK)
            }
            cornerRadius = dp(radiusDp.toInt()).toFloat()
            if (strokeDp > 0) {
                try {
                    setStroke(dp(strokeDp), Color.parseColor(strokeHex))
                } catch (_: Exception) {
                    setStroke(dp(strokeDp), Color.CYAN)
                }
            }
        }
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }
}
