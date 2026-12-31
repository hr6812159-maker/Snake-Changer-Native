package com.sadiastudio.snakechanger

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import com.sadiastudio.snakechanger.loading.SnakeLoadingController
import com.sadiastudio.snakechanger.menu.MenuController
import com.sadiastudio.snakechanger.settings.SettingsController
import com.sadiastudio.snakechanger.spinwheel.SpinWheelController
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class MainActivity : AppCompatActivity() {

    private enum class DrawerSource { NONE, LEFT, RIGHT }
    private enum class PlayMode { CLASSIC_15, REAL_30 }

    private val prefs by lazy {
        getSharedPreferences("sgs_snake_changer_prefs", Context.MODE_PRIVATE)
    }

    private val uiHandler = Handler(Looper.getMainLooper())
    private lateinit var drawerLayout: DrawerLayout
    private lateinit var hostFrame: FrameLayout
    private lateinit var mainColumn: LinearLayout
    private lateinit var gameView: GameView
    private lateinit var realSnakeModeView: RealSnakeModeView
    private lateinit var canvasFrame: FrameLayout

    private lateinit var coinTopText: TextView
    private lateinit var scoreLvTopText: TextView
    private lateinit var speedTopText: TextView

    private var loadingController: SnakeLoadingController? = null
    private var spinWheelController: SpinWheelController? = null
    private lateinit var menuController: MenuController
    private lateinit var settingsController: SettingsController

    private lateinit var panelContainer: FrameLayout
    private var lastDrawerSource: DrawerSource = DrawerSource.NONE
    private var returnToSettingsOnBack: Boolean = false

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
    private var batterySaverOn: Boolean = false
    private var themeId: String = "dark"
    private var playerId: String = ""

    private val apkpureUrl = "https://apkpure.com/p/com.sadiastudio.snakechanger"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadSavedState()
        initControllers()
        val root = buildRootLayout()
        setContentView(root)
        installBackHandler()
        syncAllUi()
        loadingController?.start()
    }

    private fun installBackHandler() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (panelContainer.visibility == View.VISIBLE) {
                    closePanel(returnToDrawer = true)
                    return
                }
                if (drawerLayout.isDrawerOpen(GravityCompat.START)) {
                    drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED, GravityCompat.START)
                    drawerLayout.closeDrawer(GravityCompat.START)
                    return
                }
                if (drawerLayout.isDrawerOpen(GravityCompat.END)) {
                    drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED, GravityCompat.END)
                    drawerLayout.closeDrawer(GravityCompat.END)
                    return
                }
                showExitConfirmDialog()
            }
        })
    }

    private fun initControllers() {
        menuController = MenuController(
            context = this,
            onOpenRealSnakes = {
                returnToSettingsOnBack = false
                openRealSnakesPanel(DrawerSource.LEFT)
            },
            onOpenClassicLevels = {
                returnToSettingsOnBack = false
                openLevelsPanel(DrawerSource.LEFT)
            },
            onOpenShop = {
                returnToSettingsOnBack = false
                openShopPanel(0, DrawerSource.LEFT)
            },
            onOpenSpinWheel = {
                returnToSettingsOnBack = false
                openSpinWheelPanel(DrawerSource.LEFT)
            },
            onOpenSettings = {
                returnToSettingsOnBack = false
                openSettingsPanel(DrawerSource.RIGHT)
            },
            onToggleSound = { toggleSound() },
            onTogglePause = { togglePauseActiveMode() },
            onExitApp = { showExitConfirmDialog() }
        )
        settingsController = SettingsController(
            context = this,
            onToggleSound = {
                toggleSound()
                openSettingsPanel(lastDrawerSource)
            },
            onToggleVibration = {
                vibOn = !vibOn
                prefs.edit().putBoolean("vibOn", vibOn).apply()
                gameView.configureSettings(soundOn, vibOn, trailOn && !batterySaverOn, batterySaverOn)
                realSnakeModeView.configureSettings(soundOn, vibOn, trailOn, batterySaverOn)
                openSettingsPanel(lastDrawerSource)
            },
            onToggleTrail = {
                trailOn = !trailOn
                prefs.edit().putBoolean("trailOn", trailOn).apply()
                gameView.configureSettings(soundOn, vibOn, trailOn && !batterySaverOn, batterySaverOn)
                realSnakeModeView.configureSettings(soundOn, vibOn, trailOn, batterySaverOn)
                openSettingsPanel(lastDrawerSource)
            },
            onToggleBatterySaver = {
                batterySaverOn = !batterySaverOn
                prefs.edit().putBoolean("batterySaverOn", batterySaverOn).apply()
                gameView.configureSettings(soundOn, vibOn, trailOn && !batterySaverOn, batterySaverOn)
                realSnakeModeView.configureSettings(soundOn, vibOn, trailOn, batterySaverOn)
                openSettingsPanel(lastDrawerSource)
            },
            onSelectTheme = { chosenTheme ->
                themeId = chosenTheme
                prefs.edit().putString("themeId", themeId).apply()
                applyThemeBackground()
                openSettingsPanel(lastDrawerSource)
            },
            onRateUsClick = {
                returnToSettingsOnBack = true
                openRateUsUrl()
            },
            onShareClick = {
                shareGame()
            },
            onRequestSecureReset = {
                returnToSettingsOnBack = true
                AlertDialog.Builder(this)
                    .setTitle("Secure Reset")
                    .setMessage("Reset Classic & Real Snake high scores? Red SGS coins, levels & shop items stay safe.")
                    .setPositiveButton("YES") { _, _ ->
                        highScore = 0
                        val editor = prefs.edit().putInt("h", 0)
                        for (lv in 1..15) editor.remove("hi_lv$lv")
                        for (i in realSnakeSpeciesList.indices) {
                            editor.remove("realSpBest_$i")
                            editor.remove("realSpDone_$i")
                        }
                        editor.apply()
                        syncAllUi()
                        returnToSettingsOnBack = false
                        openSettingsPanel(lastDrawerSource)
                    }
                    .setNegativeButton("NO") { _, _ ->
                        returnToSettingsOnBack = false
                    }
                    .setOnCancelListener {
                        returnToSettingsOnBack = false
                    }
                    .show()
            }
        )
    }

    private fun openRateUsUrl() {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(apkpureUrl))
            startActivity(intent)
        } catch (_: Throwable) {
            showSimpleDialog(
                "Rate ${GameData.GAME_NAME}",
                "Could not open store page:\n$apkpureUrl"
            )
        }
    }

    private fun shareGame() {
        val shareUrl = apkpureUrl

        val message = buildString {
            append("Play ${GameData.GAME_NAME}!")
            append("\n15 Classic levels with new layered themes, 30 Real Snake challenges, Spin Wheel & custom styles.")
            append("\n$shareUrl")
        }

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, GameData.GAME_NAME)
            putExtra(Intent.EXTRA_TEXT, message)
        }

        val chooser = Intent.createChooser(sendIntent, "Share ${GameData.GAME_NAME}")
        try {
            startActivity(chooser)
        } catch (_: Throwable) {
            returnToSettingsOnBack = true
            showSimpleDialog(
                "Share ${GameData.GAME_NAME}",
                "Share link: $shareUrl"
            )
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
        if (!isLevelUnlocked(currentLevel)) currentLevel = 1
        currentRealSpeciesIdx = prefs.getInt("real_sp_idx", 0).coerceIn(0, realSnakeSpeciesList.lastIndex)
        if (!isRealSpeciesUnlocked(currentRealSpeciesIdx)) currentRealSpeciesIdx = 0
        selectedFood = prefs.getInt("sel_food", 0).coerceIn(0, GameData.foodItems.size - 1)
        selectedBody = prefs.getInt("sel_body", 0).coerceIn(0, GameData.bodyItems.size - 1)
        selectedFull = prefs.getInt("sel_full", 0).coerceIn(0, GameData.fullBodies.size - 1)
        selectedHead = prefs.getInt("sel_head", 0).coerceIn(0, GameData.heads.size - 1)
        soundOn = prefs.getBoolean("soundOn", true)
        vibOn = prefs.getBoolean("vibOn", true)
        trailOn = prefs.getBoolean("trailOn", true)
        batterySaverOn = prefs.getBoolean("batterySaverOn", false)
        val savedTheme = prefs.getString("themeId", null)
        themeId = when {
            savedTheme in listOf("dark", "midnight", "slate") -> savedTheme!!
            prefs.getBoolean("darkModeOn", true) -> "dark"
            else -> "slate"
        }
    }

    private fun screenBgHex(): String = when (themeId) {
        "midnight" -> "#071221"
        "slate" -> "#141926"
        else -> "#080810"
    }

    private fun applyThemeBackground() {
        val bg = Color.parseColor(screenBgHex())
        if (::hostFrame.isInitialized) hostFrame.setBackgroundColor(bg)
        if (::mainColumn.isInitialized) mainColumn.setBackgroundColor(bg)
    }

    private fun updateCoins(newValue: Int) {
        coins = newValue.coerceAtLeast(0)
        prefs.edit().putString("sgs_secure_c", GameData.encodeCoins(coins)).apply()
        syncAllUi()
    }

    private fun isLevelUnlocked(level: Int): Boolean =
        if (level <= 1) true else prefs.getBoolean("lvUnlock_$level", false)

    private fun getHiForLevel(lv: Int): Int =
        prefs.getInt("hi_lv$lv", if (lv == 1) highScore else 0)

    private fun saveHiForLevel(lv: Int, score: Int) {
        if (score > getHiForLevel(lv)) {
            prefs.edit().putInt("hi_lv$lv", score).apply()
            if (lv == 1) highScore = score
        }
    }

    private fun highestUnlockedLevel(): Int {
        var maxLv = 1
        for (lv in 1..15) if (isLevelUnlocked(lv)) maxLv = lv
        return maxLv
    }

    private fun isRealSpeciesUnlocked(index: Int): Boolean =
        if (index <= 0) true else prefs.getBoolean("realSpUnlock_$index", false)

    private fun highestUnlockedRealSpeciesCount(): Int {
        var count = 1
        for (i in 1 until realSnakeSpeciesList.size) if (isRealSpeciesUnlocked(i)) count = i + 1
        return count
    }

    private fun isItemUnlocked(prefix: String, index: Int): Boolean =
        prefs.getBoolean("${prefix}_$index", false)

    private fun unlockItem(prefix: String, index: Int) {
        prefs.edit().putBoolean("${prefix}_$index", true).apply()
    }

    private fun updateCanvasHeightForMode() {
        val targetHeightDp = if (playMode == PlayMode.REAL_30) 294 else 164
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
        if (playMode == PlayMode.REAL_30) realSnakeModeView.pauseMatch() else gameView.pauseMatch()
    }

    private fun steerActiveMode(dir: GameView.Direction) {
        if (playMode == PlayMode.REAL_30) realSnakeModeView.steer(dir) else gameView.steer(dir)
    }

    private fun togglePauseActiveMode() {
        if (playMode == PlayMode.REAL_30) realSnakeModeView.togglePauseMatch() else gameView.togglePauseMatch()
    }

    private fun closeAllDrawersImmediate() {
        if (drawerLayout.isDrawerOpen(GravityCompat.START)) {
            drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED, GravityCompat.START)
            drawerLayout.closeDrawer(GravityCompat.START, false)
        }
        if (drawerLayout.isDrawerOpen(GravityCompat.END)) {
            drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED, GravityCompat.END)
            drawerLayout.closeDrawer(GravityCompat.END, false)
        }
    }

    private fun buildRootLayout(): FrameLayout {
        val bgHex = screenBgHex()
        hostFrame = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundColor(Color.parseColor(bgHex))
        }
        drawerLayout = DrawerLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setScrimColor(Color.argb(140, 0, 0, 0))
            setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED, GravityCompat.START)
            setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED, GravityCompat.END)
        }
        mainColumn = LinearLayout(this).apply {
            layoutParams = DrawerLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(12), dp(10), dp(12), dp(20))
            setBackgroundColor(Color.parseColor(bgHex))
        }
        val topSpaceAndNav = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(110)).apply { bottomMargin = dp(6) }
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
        val topSpacer = View(this).apply { layoutParams = LinearLayout.LayoutParams(0, dp(1), 1f) }
        val rightSetBtn = makeSmallActionBtn("SET") {
            drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED, GravityCompat.END)
            drawerLayout.openDrawer(GravityCompat.END)
        }
        topNavRow.addView(leftMenuBtn)
        topNavRow.addView(topSpacer)
        topNavRow.addView(rightSetBtn)
        topSpaceAndNav.addView(topNavRow)
        mainColumn.addView(topSpaceAndNav)
        val gameWrap = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
            orientation = LinearLayout.VERTICAL
        }
        val hudBar = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(26)).apply { bottomMargin = dp(2) }
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), 0, dp(10), 0)
            background = makeBoxDrawable("#11111e", "#00ffff", 7f, 1)
        }
        coinTopText = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f)
            setTextColor(Color.parseColor("#ff6b6b"))
            textSize = 9.5f
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
        }
        scoreLvTopText = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.45f)
            setTextColor(Color.parseColor("#ffeb3b"))
            textSize = 9.2f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
        }
        speedTopText = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f)
            setTextColor(Color.parseColor("#00ff88"))
            textSize = 9.2f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.END
            maxLines = 1
        }
        hudBar.addView(coinTopText)
        hudBar.addView(scoreLvTopText)
        hudBar.addView(speedTopText)
        gameWrap.addView(hudBar)
        canvasFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(164))
            background = makeBoxDrawable("#000000", "#00ffff", 12f, 2)
            clipToOutline = true
        }
        gameView = GameView(this).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            onHudChanged = { sc, spd, lv ->
                runOnUiThread {
                    if (playMode == PlayMode.CLASSIC_15) {
                        scoreLvTopText.text = "SCORE $sc • LV $lv • HI ${maxOf(getHiForLevel(lv), sc)}"
                        speedTopText.text = "SPEED ${spd}ms"
                    }
                }
            }
            onCoinsEarned = { amount, _ -> runOnUiThread { updateCoins(coins + amount) } }
            onGameOver = { finalScore, _ ->
                runOnUiThread {
                    saveHiForLevel(currentLevel, finalScore)
                    syncAllUi()
                }
            }
        }
        realSnakeModeView = RealSnakeModeView(this).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            visibility = View.GONE
            onHudChanged = { sc, eaten, goal, spNo, spName, spd ->
                runOnUiThread {
                    if (playMode == PlayMode.REAL_30) {
                        val savedBest = realSnakeModeView.getSavedBestForSpecies(currentRealSpeciesIdx)
                        val shownProgress = maxOf(eaten, savedBest)
                        val spdText = String.format(Locale.US, "%.1f", spd)
                        scoreLvTopText.text = "R$spNo $spName ($shownProgress/$goal) • SCORE $sc"
                        speedTopText.text = "SPD $spdText"
                    }
                }
            }
            onCoinsEarned = { amount, _ -> runOnUiThread { updateCoins(coins + amount) } }
            onGameOver = { _, _ ->
                runOnUiThread {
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

        // D-Pad Control Buttons (4 distinct neon styles around OK)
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
        rowTop.addView(
            makeStyledDirButton(
                label = "↑",
                fillHex = "#0b1c2c",
                strokeHex = "#00ffff",
                textHex = "#00ffff",
                cornerRadiusDp = 18f,
                rotationDeg = 0f
            ) { steerActiveMode(GameView.Direction.UP) }
        )
        dpadGrid.addView(rowTop)

        val rowMid = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(7))
        }
        rowMid.addView(
            makeStyledDirButton(
                label = "←",
                fillHex = "#1a102b",
                strokeHex = "#c084fc",
                textHex = "#e9d5ff",
                cornerRadiusDp = 10f,
                rotationDeg = 0f
            ) { steerActiveMode(GameView.Direction.LEFT) }
        )
        val okBtn = makeControlButton("OK", isOk = true) { togglePauseActiveMode() }.apply {
            (layoutParams as LinearLayout.LayoutParams).apply {
                leftMargin = dp(9)
                rightMargin = dp(9)
            }
        }
        rowMid.addView(okBtn)
        rowMid.addView(
            makeStyledDirButton(
                label = "→",
                fillHex = "#09241c",
                strokeHex = "#34d399",
                textHex = "#a7f3d0",
                cornerRadiusDp = 24f,
                rotationDeg = 0f
            ) { steerActiveMode(GameView.Direction.RIGHT) }
        )
        dpadGrid.addView(rowMid)

        val rowBot = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        rowBot.addView(
            makeStyledDirButton(
                label = "↓",
                fillHex = "#261b08",
                strokeHex = "#fbbf24",
                textHex = "#fde68a",
                cornerRadiusDp = 14f,
                rotationDeg = 0f
            ) { steerActiveMode(GameView.Direction.DOWN) }
        )
        dpadGrid.addView(rowBot)
        mainColumn.addView(dpadGrid)

        drawerLayout.addView(mainColumn)
        drawerLayout.addView(buildLeftDrawer())
        drawerLayout.addView(buildRightDrawer())
        drawerLayout.addDrawerListener(object : DrawerLayout.SimpleDrawerListener() {
            override fun onDrawerOpened(drawerView: View) {
                val params = drawerView.layoutParams as? DrawerLayout.LayoutParams
                if (params?.gravity == GravityCompat.START) {
                    refreshLeftDrawerView()
                    drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_OPEN, GravityCompat.START)
                } else if (params?.gravity == GravityCompat.END) {
                    refreshRightDrawerView()
                    drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_OPEN, GravityCompat.END)
                }
            }
            override fun onDrawerClosed(drawerView: View) {
                val params = drawerView.layoutParams as? DrawerLayout.LayoutParams
                if (params != null) {
                    drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED, params.gravity)
                }
            }
        })
        hostFrame.addView(drawerLayout)
        panelContainer = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundColor(Color.TRANSPARENT)
            visibility = View.GONE
            isClickable = true
            isFocusable = true
        }
        hostFrame.addView(panelContainer)
        val controller = SnakeLoadingController(this) {
            syncAllUi()
            gameView.startNewMatch(autoBegin = false)
            try {
                UpdateChecker.checkForUpdate(this)
            } catch (_: Throwable) {
            }
        }
        loadingController = controller
        hostFrame.addView(controller.view)
        return hostFrame
    }

    private fun buildLeftDrawer(): FrameLayout {
        val modeLabel = if (playMode == PlayMode.REAL_30) "REAL 30" else "CLASSIC 15"
        val drawerContent = menuController.buildLeftMenuDrawer(coins, modeLabel, themeId) {
            drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED, GravityCompat.START)
            drawerLayout.closeDrawer(GravityCompat.START)
        }
        return FrameLayout(this).apply {
            layoutParams = DrawerLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, GravityCompat.START).apply {
                topMargin = dp(110)
            }
            addView(drawerContent)
        }
    }

    private fun buildRightDrawer(): FrameLayout {
        val drawerContent = menuController.buildRightMenuDrawer(soundOn, isPaused = false, themeId = themeId) {
            drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED, GravityCompat.END)
            drawerLayout.closeDrawer(GravityCompat.END)
        }
        return FrameLayout(this).apply {
            layoutParams = DrawerLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, GravityCompat.END).apply {
                topMargin = dp(110)
            }
            addView(drawerContent)
        }
    }

    private fun refreshLeftDrawerView() {
        for (i in 0 until drawerLayout.childCount) {
            val child = drawerLayout.getChildAt(i)
            val lp = child.layoutParams as? DrawerLayout.LayoutParams
            if (lp?.gravity == GravityCompat.START && child is FrameLayout) {
                child.removeAllViews()
                val modeLabel = if (playMode == PlayMode.REAL_30) "REAL 30" else "CLASSIC 15"
                child.addView(menuController.buildLeftMenuDrawer(coins, modeLabel, themeId) {
                    drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED, GravityCompat.START)
                    drawerLayout.closeDrawer(GravityCompat.START)
                })
            }
        }
    }

    private fun refreshRightDrawerView() {
        for (i in 0 until drawerLayout.childCount) {
            val child = drawerLayout.getChildAt(i)
            val lp = child.layoutParams as? DrawerLayout.LayoutParams
            if (lp?.gravity == GravityCompat.END && child is FrameLayout) {
                child.removeAllViews()
                child.addView(menuController.buildRightMenuDrawer(soundOn, isPaused = false, themeId = themeId) {
                    drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED, GravityCompat.END)
                    drawerLayout.closeDrawer(GravityCompat.END)
                })
            }
        }
    }

    private fun showExitConfirmDialog() {
        pauseActiveMode()
        AlertDialog.Builder(this)
            .setTitle("EXIT ${GameData.GAME_NAME.uppercase()}")
            .setMessage("Are you sure you want to exit the game?")
            .setPositiveButton("YES") { _, _ -> finishAffinity() }
            .setNegativeButton("NO") { dialog, _ -> dialog.dismiss() }
            .show()
    }

    private fun openRealSnakesPanel(source: DrawerSource = DrawerSource.NONE) {
        pauseActiveMode()
        showPanel(title = "Real Snake World", source = source) { body ->
            body.addView(TextView(this).apply {
                text = "Fixed level themes & Red SGS coins"
                setTextColor(Color.parseColor("#94a3b8"))
                textSize = 10f
                setPadding(dp(4), 0, dp(4), dp(8))
            })
            val modeSwitchCard = LinearLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(10)
                }
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = makeBoxDrawable("#151d2e", "#151d2e", 10f, 0)
            }
            val activeSp = realSnakeSpeciesList[currentRealSpeciesIdx.coerceIn(0, realSnakeSpeciesList.lastIndex)]
            modeSwitchCard.addView(TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                text = if (playMode == PlayMode.REAL_30) "Active: Lv${activeSp.id} ${activeSp.name} (Real 30)" else "Mode: Classic Snake (15)"
                setTextColor(Color.parseColor("#e2e8f0"))
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
            })
            modeSwitchCard.addView(Button(this).apply {
                text = "CLASSIC"
                setTextColor(Color.BLACK)
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(14), dp(5), dp(14), dp(5))
                background = makeBoxDrawable("#facc15", "#facc15", 16f, 0)
                setOnClickListener {
                    closePanel(returnToDrawer = false)
                    switchToClassicMode(autoBegin = true)
                }
            })
            body.addView(modeSwitchCard)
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
                    pairRow.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, dp(1), 1f) })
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
        val card = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#161f33"))
                cornerRadius = dp(10).toFloat()
            }
        }
        val topRow = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(4) }
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val swatch = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(11), dp(11)).apply { rightMargin = dp(6) }
            background = GradientDrawable().apply {
                setColor(sp.c1)
                cornerRadius = dp(6).toFloat()
            }
        }
        topRow.addView(swatch)
        topRow.addView(TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            text = "LV ${sp.id}"
            setTextColor(if (isCurrentPlaying) Color.parseColor("#38bdf8") else Color.WHITE)
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
        })
        val badgeText = when {
            isCurrentPlaying -> "ACTIVE"
            completed -> "DONE"
            unlocked -> "OPEN"
            else -> "LOCK"
        }
        val badgeColor = when {
            isCurrentPlaying -> "#38bdf8"
            completed -> "#22c55e"
            unlocked -> "#facc15"
            else -> "#ef4444"
        }
        topRow.addView(TextView(this).apply {
            text = badgeText
            setTextColor(Color.BLACK)
            textSize = 7.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(6), dp(1), dp(6), dp(1))
            background = makeBoxDrawable(badgeColor, badgeColor, 6f, 0)
        })
        card.addView(topRow)
        card.addView(TextView(this).apply {
            text = sp.name
            setTextColor(Color.WHITE)
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
        })
        val startSpdStr = String.format(Locale.US, "%.1f", sp.speed)
        card.addView(TextView(this).apply {
            text = "Goal ${sp.goal} • SPD $startSpdStr"
            setTextColor(Color.parseColor("#94a3b8"))
            textSize = 8.2f
            setPadding(0, dp(1), 0, dp(4))
        })
        val statusLine = when {
            isCurrentPlaying -> "Playing Lv${sp.id}"
            completed -> "Done • Cost $coinCost SGS"
            unlocked -> "Unlocked • Goal ${sp.goal}"
            else -> "Unlock $coinCost SGS"
        }
        card.addView(TextView(this).apply {
            text = statusLine
            setTextColor(if (unlocked) Color.parseColor("#4ade80") else Color.parseColor("#fbbf24"))
            textSize = 8f
            setPadding(0, 0, 0, dp(6))
        })
        val btnLabel = when {
            isCurrentPlaying -> "PLAYING"
            unlocked -> "PLAY"
            else -> "UNLOCK $coinCost"
        }
        val btnBg = when {
            isCurrentPlaying -> "#38bdf8"
            unlocked -> "#22c55e"
            else -> "#f59e0b"
        }
        card.addView(Button(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(30))
            text = btnLabel
            setTextColor(Color.BLACK)
            textSize = 9f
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
                    returnToSettingsOnBack = false
                    showSimpleDialog(
                        "Locked Level ${sp.id} (${sp.name})",
                        "Complete previous goal or unlock with $coinCost Red SGS.\nYou have $coins Red SGS."
                    )
                }
            }
        })
        return card
    }

    private fun openSettingsPanel(source: DrawerSource = DrawerSource.NONE) {
        pauseActiveMode()
        returnToSettingsOnBack = false
        val classicMaxLv = highestUnlockedLevel()
        val realUnlockedCount = highestUnlockedRealSpeciesCount()
        val curRealNo = currentRealSpeciesIdx + 1
        val curRealSp = realSnakeSpeciesList[currentRealSpeciesIdx.coerceIn(0, realSnakeSpeciesList.lastIndex)]
        val curRealBest = realSnakeModeView.getSavedBestForSpecies(currentRealSpeciesIdx)
        showPanel(title = "Settings", source = source) { body ->
            body.addView(
                settingsController.buildSettingsContent(
                    playerId = playerId,
                    gameName = GameData.GAME_NAME,
                    brandName = GameData.BRAND,
                    studioName = GameData.STUDIO,
                    developerName = GameData.DEVELOPER,
                    coins = coins,
                    highScore = getHiForLevel(currentLevel),
                    currentLevel = currentLevel,
                    classicUnlocked = classicMaxLv,
                    realLevelNo = curRealNo,
                    realSpeciesName = curRealSp.name,
                    realBest = curRealBest,
                    realGoal = curRealSp.goal,
                    realUnlockedCount = realUnlockedCount,
                    rateBonusCoins = GameData.RATE_BONUS_COINS,
                    soundOn = soundOn,
                    vibOn = vibOn,
                    trailOn = trailOn,
                    batterySaverOn = batterySaverOn,
                    themeId = themeId
                )
            )
        }
    }

    private fun openLevelsPanel(source: DrawerSource = DrawerSource.NONE) {
        pauseActiveMode()
        showPanel(title = "Classic Snake", source = source) { body ->
            body.addView(TextView(this).apply {
                text = "Shop Unique custom styles work in Classic Snake"
                setTextColor(Color.parseColor("#94a3b8"))
                textSize = 10f
                setPadding(dp(4), 0, dp(4), dp(8))
            })
            for (lv in 1..15) {
                val cfg = GameData.safeLevel(lv)
                val fullModel = GameData.safeFull(cfg.full)
                val cost = GameData.levelCosts[lv - 1]
                val unlocked = isLevelUnlocked(lv)
                val isCurrent = playMode == PlayMode.CLASSIC_15 && currentLevel == lv
                val card = LinearLayout(this).apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(8)
                    }
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    background = makeBoxDrawable(
                        if (isCurrent) "#18263d" else "#151d2e",
                        if (isCurrent) "#38bdf8" else "#151d2e",
                        10f,
                        if (isCurrent) 1 else 0
                    )
                }
                val infoCol = LinearLayout(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    orientation = LinearLayout.VERTICAL
                }
                val costLabel = if (cost == 0) "FREE" else "$cost SGS"
                infoCol.addView(TextView(this).apply {
                    text = "Lv$lv ${fullModel.name}  •  $costLabel"
                    setTextColor(Color.WHITE)
                    textSize = 12f
                    typeface = Typeface.DEFAULT_BOLD
                })
                infoCol.addView(TextView(this).apply {
                    text = when {
                        isCurrent -> "Playing now"
                        unlocked -> "Unlocked"
                        else -> "Locked • $cost SGS"
                    }
                    setTextColor(if (isCurrent || unlocked) Color.parseColor("#4ade80") else Color.parseColor("#94a3b8"))
                    textSize = 10f
                })
                card.addView(infoCol)
                val actionBtn = Button(this).apply {
                    text = when {
                        isCurrent -> "PLAYING"
                        unlocked -> "PLAY"
                        else -> "UNLOCK"
                    }
                    setTextColor(if (unlocked) Color.BLACK else Color.WHITE)
                    textSize = 10f
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(dp(16), dp(6), dp(16), dp(6))
                    background = makeBoxDrawable(
                        when {
                            isCurrent -> "#38bdf8"
                            unlocked -> "#facc15"
                            else -> "#334155"
                        },
                        when {
                            isCurrent -> "#38bdf8"
                            unlocked -> "#facc15"
                            else -> "#334155"
                        },
                        16f,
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
                            prefs.edit().putBoolean("lvUnlock_$lv", true).putInt("curLv", lv).apply()
                            currentLevel = lv
                            closePanel(returnToDrawer = false)
                            switchToClassicMode(autoBegin = true)
                        } else {
                            showSimpleDialog("Not Enough Red SGS", "Need $cost Red SGS. You have $coins Red SGS.")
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
        showPanel(title = "Spin Wheel", source = source) { body ->
            spinWheelController?.release()
            val controller = SpinWheelController(
                context = this,
                prefs = prefs,
                getCurrentCoins = { coins },
                onAddCoins = { reward -> updateCoins(coins + reward) }
            )
            spinWheelController = controller
            body.addView(controller.buildView())
        }
    }

    private fun openShopPanel(activeTab: Int, source: DrawerSource = DrawerSource.NONE) {
        pauseActiveMode()
        showPanel(title = "Shop Unique • SGS", source = source) { body ->
            body.addView(TextView(this).apply {
                text = "SGS Branded custom styles • Classic Snake (15 levels)"
                setTextColor(Color.parseColor("#94a3b8"))
                textSize = 10f
                setPadding(dp(4), 0, dp(4), dp(8))
            })
            val tabBar = HorizontalScrollView(this).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(10)
                }
            }
            val tabRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val tabNames = listOf("Food Shape", "Body Pattern", "Full Compact", "Head Char")
            tabNames.forEachIndexed { index, label ->
                val selected = index == activeTab
                tabRow.addView(Button(this).apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34)).apply { rightMargin = dp(6) }
                    text = label
                    textSize = 10f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(if (selected) Color.BLACK else Color.parseColor("#cbd5e1"))
                    setPadding(dp(12), 0, dp(12), 0)
                    background = makeBoxDrawable(
                        if (selected) "#38bdf8" else "#182032",
                        if (selected) "#38bdf8" else "#182032",
                        16f,
                        0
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
                    body.addView(
                        makeShopRow(
                            title = "SGS ${item.name} • ${item.shape} • ${item.price} SGS",
                            colorHex = item.colorHex,
                            category = "food",
                            shapeKey = item.shape,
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
                                showSimpleDialog("Not Enough Red SGS", "Need ${item.price} Red SGS. You have $coins Red SGS.")
                            }
                        }
                    )
                }
                1 -> GameData.bodyItems.forEachIndexed { idx, item ->
                    val unlocked = isItemUnlocked("bP", idx) || idx == 0
                    val equipped = selectedBody == idx
                    body.addView(
                        makeShopRow(
                            title = "SGS ${item.name} • ${item.pattern} • ${item.price} SGS",
                            colorHex = item.colorHex,
                            category = "body",
                            shapeKey = item.pattern,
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
                                showSimpleDialog("Not Enough Red SGS", "Need ${item.price} Red SGS. You have $coins Red SGS.")
                            }
                        }
                    )
                }
                2 -> GameData.fullBodies.forEachIndexed { idx, item ->
                    val unlocked = isItemUnlocked("fbP", idx) || idx == 0
                    val equipped = selectedFull == idx
                    body.addView(
                        makeShopRow(
                            title = "SGS ${item.name} • ${item.pattern} • ${item.price} SGS",
                            colorHex = item.dotHex,
                            category = "full",
                            shapeKey = item.pattern,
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
                                showSimpleDialog("Not Enough Red SGS", "Need ${item.price} Red SGS. You have $coins Red SGS.")
                            }
                        }
                    )
                }
                else -> GameData.heads.forEachIndexed { idx, item ->
                    val unlocked = isItemUnlocked("hP", idx) || idx == 0
                    val equipped = selectedHead == idx
                    body.addView(
                        makeShopRow(
                            title = "SGS ${item.name} • ${item.price} SGS",
                            colorHex = item.colorHex,
                            category = "head",
                            shapeKey = item.emoji,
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
                                showSimpleDialog("Not Enough Red SGS", "Need ${item.price} Red SGS. You have $coins Red SGS.")
                            }
                        }
                    )
                }
            }
        }
    }

    private fun showPanel(title: String, source: DrawerSource, populate: (LinearLayout) -> Unit) {
        closeAllDrawersImmediate()
        if (source != DrawerSource.NONE) lastDrawerSource = source
        panelContainer.removeAllViews()
        panelContainer.visibility = View.VISIBLE
        panelContainer.setBackgroundColor(Color.TRANSPARENT)
        val panelBgHex = when (themeId) {
            "midnight" -> "#0b192c"
            "slate" -> "#1f2a44"
            else -> "#121826"
        }
        val sheet = LinearLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT).apply { topMargin = dp(110) }
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(14))
            setBackgroundColor(Color.parseColor(panelBgHex))
            isClickable = true
            isFocusable = true
        }
        val header = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(16), dp(12))
        }
        header.addView(TextView(this).apply {
            text = "←"
            setTextColor(Color.WHITE)
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(4), dp(2), dp(14), dp(2))
            setOnClickListener { closePanel(returnToDrawer = true) }
        })
        header.addView(TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            text = title
            setTextColor(Color.WHITE)
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
        })
        sheet.addView(header)
        sheet.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply { bottomMargin = dp(8) }
            setBackgroundColor(Color.parseColor("#1f293d"))
        })
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            setPadding(dp(10), dp(2), dp(10), dp(8))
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
        spinWheelController?.release()
        settingsController.release()
        panelContainer.visibility = View.GONE
        panelContainer.removeAllViews()
        gameView.invalidate()
        realSnakeModeView.invalidate()
        val sourceToRestore = lastDrawerSource
        lastDrawerSource = DrawerSource.NONE
        if (returnToDrawer) {
            when (sourceToRestore) {
                DrawerSource.LEFT -> {
                    drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED, GravityCompat.START)
                    drawerLayout.openDrawer(GravityCompat.START)
                }
                DrawerSource.RIGHT -> {
                    drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED, GravityCompat.END)
                    drawerLayout.openDrawer(GravityCompat.END)
                }
                DrawerSource.NONE -> Unit
            }
        }
    }

    private fun toggleSound() {
        soundOn = !soundOn
        prefs.edit().putBoolean("soundOn", soundOn).apply()
        gameView.configureSettings(soundOn, vibOn, trailOn && !batterySaverOn, batterySaverOn)
        realSnakeModeView.configureSettings(soundOn, vibOn, trailOn, batterySaverOn)
        syncAllUi()
    }

    private fun syncAllUi() {
        coinTopText.text = "RED SGS $coins"
        gameView.configureSettings(soundOn, vibOn, trailOn && !batterySaverOn, batterySaverOn)
        gameView.applyTheme(currentLevel, selectedFood, selectedBody, selectedFull, selectedHead)
        realSnakeModeView.configureSettings(soundOn, vibOn, trailOn, batterySaverOn)
        if (playMode == PlayMode.REAL_30) {
            val sp = realSnakeModeView.getCurrentSpecies()
            val savedBest = realSnakeModeView.getSavedBestForCurrentSpecies()
            val spdStr = String.format(Locale.US, "%.1f", realSnakeModeView.getActiveSpeed())
            scoreLvTopText.text = "R${sp.id} ${sp.name} ($savedBest/${sp.goal}) • SCORE 0"
            speedTopText.text = "SPD $spdStr"
            canvasFrame.background = makeBoxDrawable(formatHex(sp.bg1), formatHex(sp.c1), 12f, 2)
        } else {
            scoreLvTopText.text = "SCORE ${gameView.getCurrentScore()} • LV $currentLevel • HI ${getHiForLevel(currentLevel)}"
            speedTopText.text = "SPEED ${gameView.getSpeedMs()}ms"
            canvasFrame.background = makeBoxDrawable("#000000", "#00ffff", 12f, 2)
        }
    }

    private fun formatHex(colorInt: Int): String = String.format("#%06X", 0xFFFFFF and colorInt)

    private fun showSimpleDialog(title: String, message: String) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("OK") { _, _ ->
                if (returnToSettingsOnBack) {
                    returnToSettingsOnBack = false
                    openSettingsPanel(lastDrawerSource)
                }
            }
            .setOnCancelListener {
                if (returnToSettingsOnBack) {
                    returnToSettingsOnBack = false
                    openSettingsPanel(lastDrawerSource)
                }
            }
            .show()
    }

    override fun onResume() {
        super.onResume()
    }

    override fun onPause() {
        super.onPause()
        pauseActiveMode()
    }

    override fun onDestroy() {
        super.onDestroy()
        uiHandler.removeCallbacksAndMessages(null)
        loadingController?.release()
        spinWheelController?.release()
        menuController.release()
        settingsController.release()
        gameView.stopLoop()
        realSnakeModeView.stopLoop()
    }

    private fun makeStyledDirButton(
        label: String,
        fillHex: String,
        strokeHex: String,
        textHex: String,
        cornerRadiusDp: Float,
        rotationDeg: Float,
        onClick: () -> Unit
    ): Button {
        return Button(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(84), dp(56))
            text = label
            textSize = 21f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor(textHex))
            setPadding(0, 0, 0, 0)
            rotation = rotationDeg
            background = makeBoxDrawable(fillHex, strokeHex, cornerRadiusDp, 2)
            setOnClickListener { onClick() }
        }
    }

    private fun makeControlButton(label: String, isOk: Boolean, onClick: () -> Unit): Button {
        return Button(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(84), dp(56))
            text = label
            textSize = if (isOk) 12f else 20f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (isOk) Color.BLACK else Color.CYAN)
            setPadding(0, 0, 0, 0)
            background = makeBoxDrawable(if (isOk) "#00ffff" else "#15151f", if (isOk) "#00ffff" else "#6600ffff", 14f, 2)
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

    private fun makeSgsShapeBadgeView(
        category: String,
        shapeKey: String,
        colorHex: String,
        price: Int = 0
    ): View {
        val accent = try { Color.parseColor(colorHex) } catch (_: Exception) { Color.CYAN }
        val isPremium = price >= 7
        val isMid = price >= 3
        return object : View(this@MainActivity) {
            private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
            private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
            private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = dp(1.8f).toFloat()
                color = if (isPremium) Color.parseColor("#ffd700") else Color.WHITE
            }
            private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                typeface = Typeface.DEFAULT_BOLD
                color = Color.WHITE
                textSize = dp(8.5f).toFloat()
            }
            private val path = Path()

            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                val w = width.toFloat()
                val h = height.toFloat()
                val cx = w * 0.5f
                val cy = h * 0.5f
                val r = minOf(w, h) * 0.42f

                if (isMid) {
                    glowPaint.color = Color.argb(
                        if (isPremium) 95 else 55,
                        Color.red(accent),
                        Color.green(accent),
                        Color.blue(accent)
                    )
                    canvas.drawCircle(cx, cy, r * 1.16f, glowPaint)
                }

                fillPaint.color = accent
                path.reset()

                val key = shapeKey.lowercase(Locale.US)
                when {
                    category == "food" && (key.contains("star") || key.contains("moon")) -> {
                        for (i in 0 until 10) {
                            val rad = if (i % 2 == 0) r else r * 0.52f
                            val ang = Math.toRadians((i * 36.0) - 90.0)
                            val px = cx + (cos(ang) * rad).toFloat()
                            val py = cy + (sin(ang) * rad).toFloat()
                            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                        }
                        path.close()
                        canvas.drawPath(path, fillPaint)
                        canvas.drawPath(path, strokePaint)
                    }
                    category == "food" && key.contains("triangle") -> {
                        path.moveTo(cx, cy - r)
                        path.lineTo(cx + r, cy + r * 0.85f)
                        path.lineTo(cx - r, cy + r * 0.85f)
                        path.close()
                        canvas.drawPath(path, fillPaint)
                        canvas.drawPath(path, strokePaint)
                    }
                    category == "food" && key.contains("diamond") -> {
                        path.moveTo(cx, cy - r)
                        path.lineTo(cx + r, cy)
                        path.lineTo(cx, cy + r)
                        path.lineTo(cx - r, cy)
                        path.close()
                        canvas.drawPath(path, fillPaint)
                        canvas.drawPath(path, strokePaint)
                    }
                    category == "food" && key.contains("heart") -> {
                        path.moveTo(cx, cy + r * 0.9f)
                        path.cubicTo(cx + r * 1.4f, cy, cx + r * 0.7f, cy - r * 0.9f, cx, cy - r * 0.25f)
                        path.cubicTo(cx - r * 0.7f, cy - r * 0.9f, cx - r * 1.4f, cy, cx, cy + r * 0.9f)
                        path.close()
                        canvas.drawPath(path, fillPaint)
                        canvas.drawPath(path, strokePaint)
                    }
                    category == "body" -> {
                        canvas.drawRoundRect(cx - r, cy - r * 0.78f, cx + r, cy + r * 0.78f, dp(7).toFloat(), dp(7).toFloat(), fillPaint)
                        canvas.drawRoundRect(cx - r, cy - r * 0.78f, cx + r, cy + r * 0.78f, dp(7).toFloat(), dp(7).toFloat(), strokePaint)
                    }
                    category == "full" -> {
                        canvas.drawCircle(cx, cy, r, fillPaint)
                        canvas.drawCircle(cx, cy, r, strokePaint)
                    }
                    category == "head" -> {
                        path.moveTo(cx + r, cy)
                        path.lineTo(cx - r * 0.55f, cy - r * 0.85f)
                        path.lineTo(cx - r * 0.85f, cy)
                        path.lineTo(cx - r * 0.55f, cy + r * 0.85f)
                        path.close()
                        canvas.drawPath(path, fillPaint)
                        canvas.drawPath(path, strokePaint)
                    }
                    else -> {
                        canvas.drawCircle(cx, cy, r, fillPaint)
                        canvas.drawCircle(cx, cy, r, strokePaint)
                    }
                }
                textPaint.color = Color.BLACK
                canvas.drawText("SGS", cx + 0.8f, cy + dp(3).toFloat() + 0.8f, textPaint)
                textPaint.color = Color.WHITE
                canvas.drawText("SGS", cx, cy + dp(3).toFloat(), textPaint)
            }
        }
    }

    private fun dp(value: Float): Int = (value * resources.displayMetrics.density).toInt()

    private fun makeShopRow(
        title: String,
        colorHex: String,
        category: String = "food",
        shapeKey: String = "circle",
        unlocked: Boolean,
        equipped: Boolean,
        price: Int,
        onClick: () -> Unit
    ): LinearLayout {
        return LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) }
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor(if (equipped) "#17273b" else "#151d2e"))
                cornerRadius = dp(10).toFloat()
            }
            val badge = makeSgsShapeBadgeView(category, shapeKey, colorHex, price).apply {
                layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { rightMargin = dp(10) }
            }
            addView(badge)
            addView(TextView(this@MainActivity).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                text = title
                setTextColor(Color.WHITE)
                textSize = 10f
            })
            val btnLabel = when {
                equipped -> "EQUIPPED"
                unlocked -> "USE"
                else -> "$price SGS"
            }
            val btnBg = when {
                equipped -> "#22c55e"
                unlocked -> "#facc15"
                else -> "#38bdf8"
            }
            addView(Button(this@MainActivity).apply {
                text = btnLabel
                setTextColor(Color.BLACK)
                textSize = 9.5f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(12), dp(5), dp(12), dp(5))
                background = makeBoxDrawable(btnBg, btnBg, 16f, 0)
                setOnClickListener { onClick() }
            })
        }
    }

    private fun makeBoxDrawable(fillHex: String, strokeHex: String, radiusDp: Float, strokeDp: Int): GradientDrawable {
        return GradientDrawable().apply {
            try { setColor(Color.parseColor(fillHex)) } catch (_: Exception) { setColor(Color.BLACK) }
            cornerRadius = dp(radiusDp.toInt()).toFloat()
            if (strokeDp > 0) {
                try { setStroke(dp(strokeDp), Color.parseColor(strokeHex)) } catch (_: Exception) { setStroke(dp(strokeDp), Color.CYAN) }
            }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
