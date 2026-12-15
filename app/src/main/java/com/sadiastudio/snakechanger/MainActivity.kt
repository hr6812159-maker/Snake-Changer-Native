package com.sadiastudio.snakechanger

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import kotlin.math.max
import kotlin.random.Random

class MainActivity : AppCompatActivity(), GameView.Listener {

    private val prefsName = "sgs_snake_changer_prefs"
    private lateinit var prefs: SharedPreferences

    private lateinit var drawerLayout: DrawerLayout
    private lateinit var leftDrawerContainer: LinearLayout
    private lateinit var rightDrawerContainer: LinearLayout
    private lateinit var gameView: GameView
    private lateinit var arenaWrapper: FrameLayout

    private lateinit var tvIdBox: TextView
    private lateinit var tvSpeedBox: TextView
    private lateinit var tvScoreBox: TextView
    private lateinit var tvArenaBox: TextView
    private lateinit var tvCoinsPill: TextView
    private lateinit var btnPauseTop: Button
    private lateinit var controlGrid: GridLayout

    private var btnUp: Button? = null
    private var btnLeft: Button? = null
    private var btnOk: Button? = null
    private var btnRight: Button? = null
    private var btnDown: Button? = null

    private var coins = GameData.START_COINS
    private var currentLevel = 1
    private var realWorldActive = false
    private var currentRealWorldLevel = 1
    private var playerId = "SGS-1001"

    private var soundOn = true
    private var vibrationOn = true
    private var trailOn = true

    private var foodIdx = 0
    private var bodyIdx = 0
    private var fullIdx = 0
    private var headIdx = 0

    private var isPaused = false
    private var isGameOver = false

    private var adManager: AdManager? = null
    private var activeOverlay: View? = null
    private var activeDialog: View? = null

    private val notificationPermRequestCode = 3041

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        loadSavedState()
        requestNotificationPermissionIfNeeded()

        adManager = AdManager(this)
        buildRootUi()
        setupBackHandling()

        adManager?.triggerTopBannerAd()
        adManager?.preloadSpinRewardedAd()
        UpdateChecker.checkForUpdate(this)

        refreshAllUi()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    notificationPermRequestCode
                )
            }
        }
    }

    private fun loadSavedState() {
        coins = GameData.decodeCoins(prefs.getString("sgs_secure_c", null))
        if (!prefs.contains("sgs_secure_c")) {
            prefs.edit().putString("sgs_secure_c", GameData.encodeCoins(coins)).apply()
        }

        currentLevel = prefs.getInt("curLv", 1).coerceIn(1, GameData.levels.size)
        realWorldActive = prefs.getBoolean("rswActive", false)
        currentRealWorldLevel = prefs.getInt("rswCurLv", 1).coerceIn(1, GameData.realWorldSpecies.size)

        val savedId = prefs.getString("playerId", null)
        if (savedId.isNullOrBlank()) {
            playerId = "SGS-${Random.nextInt(1000, 9999)}"
            prefs.edit().putString("playerId", playerId).apply()
        } else {
            playerId = savedId
        }

        soundOn = prefs.getBoolean("s", true)
        vibrationOn = prefs.getBoolean("v", true)
        trailOn = prefs.getBoolean("tr", true)

        foodIdx = prefs.getInt("fEq", 0).coerceIn(0, GameData.foodItems.lastIndex)
        bodyIdx = prefs.getInt("bEq", 0).coerceIn(0, GameData.bodyItems.lastIndex)
        fullIdx = prefs.getInt("fbEq", 0).coerceIn(0, GameData.fullBodies.lastIndex)
        headIdx = prefs.getInt("hEq", 0).coerceIn(0, GameData.heads.lastIndex)

        prefs.edit().putBoolean("lvUnlock_1", true).apply()
        prefs.edit().putBoolean("rswUnlock_1", true).apply()
        prefs.edit().putBoolean("fP_0", true).apply()
        prefs.edit().putBoolean("bP_0", true).apply()
        prefs.edit().putBoolean("fbP_0", true).apply()
        prefs.edit().putBoolean("hP_0", true).apply()
    }

    private fun persistCoins() {
        coins = max(0, coins)
        prefs.edit().putString("sgs_secure_c", GameData.encodeCoins(coins)).apply()
        gameView.syncCoins(coins)
        updateCoinsBadge()
    }

    private fun getActiveBestScore(): Int {
        return if (realWorldActive) {
            prefs.getInt("rswBest_$currentRealWorldLevel", 0)
        } else {
            prefs.getInt("h", 0)
        }
    }

    private fun saveActiveBestScore(best: Int) {
        val safeBest = max(0, best)
        if (realWorldActive) {
            val prev = prefs.getInt("rswBest_$currentRealWorldLevel", 0)
            if (safeBest > prev) {
                prefs.edit().putInt("rswBest_$currentRealWorldLevel", safeBest).apply()
            }
        } else {
            val prev = prefs.getInt("h", 0)
            if (safeBest > prev) {
                prefs.edit().putInt("h", safeBest).apply()
            }
        }
    }

    private fun getRealWorldBestForLevel(lv: Int): Int {
        return prefs.getInt("rswBest_$lv", 0)
    }

    private fun buildRootUi() {
        drawerLayout = DrawerLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setScrimColor(Color.parseColor("#99000000"))
        }

        val mainColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.parseColor("#050811"))
        }

        val topBannerGap = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(50)
            )
            setBackgroundColor(Color.parseColor("#000000"))
        }
        mainColumn.addView(topBannerGap)

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(dp(8), dp(2), dp(8), dp(2))
            }
        }

        val btnLeftDrawer = Button(this).apply {
            text = "MENU"
            textSize = 11f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = pillBg("#141c2f", "#00f5d4", 8f)
            layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply {
                rightMargin = dp(4)
            }
            setOnClickListener {
                pauseGameForPanel()
                drawerLayout.openDrawer(GravityCompat.START)
            }
        }

        tvCoinsPill = TextView(this).apply {
            text = "COIN: $coins"
            textSize = 11.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#ffbe0b"))
            gravity = Gravity.CENTER
            background = pillBg("#141c2f", "#ffbe0b", 8f)
            layoutParams = LinearLayout.LayoutParams(0, dp(36), 1.25f).apply {
                leftMargin = dp(2)
                rightMargin = dp(2)
            }
        }

        btnPauseTop = Button(this).apply {
            text = "PAUSE"
            textSize = 11f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#050811"))
            background = pillBg("#00f5d4", "#00f5d4", 8f)
            layoutParams = LinearLayout.LayoutParams(0, dp(36), 0.95f).apply {
                leftMargin = dp(2)
                rightMargin = dp(4)
            }
            setOnClickListener { togglePauseResume() }
        }

        val btnRightDrawer = Button(this).apply {
            text = "SET"
            textSize = 11f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = pillBg("#141c2f", "#ff00ff", 8f)
            layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply {
                leftMargin = dp(4)
            }
            setOnClickListener {
                pauseGameForPanel()
                drawerLayout.openDrawer(GravityCompat.END)
            }
        }

        topBar.addView(btnLeftDrawer)
        topBar.addView(tvCoinsPill)
        topBar.addView(btnPauseTop)
        topBar.addView(btnRightDrawer)
        mainColumn.addView(topBar)

        tvIdBox = TextView(this).apply {
            text = "ID: $playerId"
            textSize = 11f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#00f5d4"))
            gravity = Gravity.CENTER
            background = pillBg("#0d1526", "#233554", 7f)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(26)
            ).apply {
                setMargins(dp(8), dp(2), dp(8), dp(2))
            }
        }
        mainColumn.addView(tvIdBox)

        val infoRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(26)
            ).apply {
                setMargins(dp(8), dp(1), dp(8), dp(3))
            }
        }

        tvSpeedBox = TextView(this).apply {
            text = "SPD: 100%"
            textSize = 10.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = pillBg("#0d1526", "#233554", 7f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.9f).apply {
                rightMargin = dp(3)
            }
        }

        tvScoreBox = TextView(this).apply {
            text = "SCORE: 0 | BEST: 0"
            textSize = 10.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#ffbe0b"))
            gravity = Gravity.CENTER
            background = pillBg("#0d1526", "#233554", 7f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.3f).apply {
                leftMargin = dp(2)
                rightMargin = dp(2)
            }
        }

        tvArenaBox = TextView(this).apply {
            text = "LV1"
            textSize = 10.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#86efac"))
            gravity = Gravity.CENTER
            background = pillBg("#0d1526", "#233554", 7f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.0f).apply {
                leftMargin = dp(3)
            }
        }

        infoRow.addView(tvSpeedBox)
        infoRow.addView(tvScoreBox)
        infoRow.addView(tvArenaBox)
        mainColumn.addView(infoRow)

        arenaWrapper = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                setMargins(dp(8), dp(2), dp(8), dp(4))
            }
            background = pillBg("#080d1a", "#00f5d4", 12f)
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }

        gameView = GameView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setListener(this@MainActivity)
        }
        arenaWrapper.addView(gameView)
        mainColumn.addView(arenaWrapper)

        controlGrid = GridLayout(this).apply {
            rowCount = 3
            columnCount = 3
            layoutParams = LinearLayout.LayoutParams(
                dp(236),
                dp(136)
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(6)
            }
        }

        fun makePadBtn(label: String, row: Int, col: Int, isOk: Boolean, onClick: () -> Unit): Button {
            return Button(this).apply {
                text = label
                textSize = if (isOk) 12f else 15f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(if (isOk) Color.parseColor("#050811") else Color.WHITE)
                background = pillBg(
                    if (isOk) "#00f5d4" else "#141c2f",
                    if (isOk) "#00f5d4" else "#334155",
                    9f
                )
                val lp = GridLayout.LayoutParams().apply {
                    rowSpec = GridLayout.spec(row, 1f)
                    columnSpec = GridLayout.spec(col, 1f)
                    width = 0
                    height = 0
                    setMargins(dp(3), dp(3), dp(3), dp(3))
                }
                layoutParams = lp
                setOnClickListener { onClick() }
            }
        }

        val empty00 = View(this).apply {
            layoutParams = GridLayout.LayoutParams().apply {
                rowSpec = GridLayout.spec(0, 1f)
                columnSpec = GridLayout.spec(0, 1f)
                width = 0; height = 0
            }
        }
        btnUp = makePadBtn("▲", 0, 1, false) { gameView.setDirection(0, -1) }
        val empty02 = View(this).apply {
            layoutParams = GridLayout.LayoutParams().apply {
                rowSpec = GridLayout.spec(0, 1f)
                columnSpec = GridLayout.spec(2, 1f)
                width = 0; height = 0
            }
        }

        btnLeft = makePadBtn("◄", 1, 0, false) { gameView.setDirection(-1, 0) }
        btnOk = makePadBtn("OK", 1, 1, true) { togglePauseResume() }
        btnRight = makePadBtn("►", 1, 2, false) { gameView.setDirection(1, 0) }

        val empty20 = View(this).apply {
            layoutParams = GridLayout.LayoutParams().apply {
                rowSpec = GridLayout.spec(2, 1f)
                columnSpec = GridLayout.spec(0, 1f)
                width = 0; height = 0
            }
        }
        btnDown = makePadBtn("▼", 2, 1, false) { gameView.setDirection(0, 1) }
        val empty22 = View(this).apply {
            layoutParams = GridLayout.LayoutParams().apply {
                rowSpec = GridLayout.spec(2, 1f)
                columnSpec = GridLayout.spec(2, 1f)
                width = 0; height = 0
            }
        }

        controlGrid.addView(empty00)
        controlGrid.addView(btnUp)
        controlGrid.addView(empty02)
        controlGrid.addView(btnLeft)
        controlGrid.addView(btnOk)
        controlGrid.addView(btnRight)
        controlGrid.addView(empty20)
        controlGrid.addView(btnDown)
        controlGrid.addView(empty22)
        mainColumn.addView(controlGrid)

        drawerLayout.addView(mainColumn)

        leftDrawerContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = DrawerLayout.LayoutParams(
                dp(275),
                ViewGroup.LayoutParams.MATCH_PARENT,
                GravityCompat.START
            )
            setBackgroundColor(Color.parseColor("#0a101d"))
            setPadding(dp(12), dp(56), dp(12), dp(16))
        }
        drawerLayout.addView(leftDrawerContainer)

        rightDrawerContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = DrawerLayout.LayoutParams(
                dp(275),
                ViewGroup.LayoutParams.MATCH_PARENT,
                GravityCompat.END
            )
            setBackgroundColor(Color.parseColor("#0a101d"))
            setPadding(dp(12), dp(56), dp(12), dp(16))
        }
        drawerLayout.addView(rightDrawerContainer)

        setContentView(drawerLayout)
    }

    private fun refreshAllUi() {
        updateCoinsBadge()
        updateIdAndSpeedBoxes()
        applyThemeColorsToScreen()
        rebuildLeftDrawer()
        rebuildRightDrawer()

        val best = getActiveBestScore()
        val lvToLoad = if (realWorldActive) currentRealWorldLevel else currentLevel

        gameView.configureSession(
            level = lvToLoad,
            realWorld = realWorldActive,
            coinsAmount = coins,
            bestForLevel = best,
            sound = soundOn,
            vibration = vibrationOn,
            trail = trailOn,
            food = foodIdx,
            body = bodyIdx,
            full = fullIdx,
            head = headIdx
        )
        isPaused = false
        isGameOver = false
        updatePauseButtons()
    }

    private fun applyThemeColorsToScreen() {
        if (realWorldActive) {
            val sp = GameData.safeRealSnakeSpecies(currentRealWorldLevel)
            arenaWrapper.background = pillBg(sp.arenaBgHex, sp.borderHex, 12f)
            tvIdBox.setTextColor(Color.parseColor(sp.themeHex))
            tvIdBox.background = pillBg("#0c1424", sp.borderHex, 7f)
            tvSpeedBox.background = pillBg("#0c1424", sp.borderHex, 7f)
            tvScoreBox.setTextColor(Color.parseColor(sp.foodHex))
            tvScoreBox.background = pillBg("#0c1424", sp.borderHex, 7f)
            tvArenaBox.setTextColor(Color.parseColor(sp.powerHex))
            tvArenaBox.background = pillBg("#0c1424", sp.borderHex, 7f)

            val padButtons = listOfNotNull(btnUp, btnLeft, btnRight, btnDown)
            for (b in padButtons) {
                b.setTextColor(Color.parseColor(sp.btnTextHex))
                b.background = pillBg(sp.btnBgHex, sp.btnBorderHex, 9f)
            }
            btnOk?.setTextColor(Color.parseColor("#050811"))
            btnOk?.background = pillBg(sp.themeHex, sp.btnTextHex, 9f)
        } else {
            val cfg = GameData.safeLevel(currentLevel)
            arenaWrapper.background = pillBg("#080d1a", cfg.trailHex, 12f)
            tvIdBox.setTextColor(Color.parseColor("#00f5d4"))
            tvIdBox.background = pillBg("#0d1526", "#233554", 7f)
            tvSpeedBox.background = pillBg("#0d1526", "#233554", 7f)
            tvScoreBox.setTextColor(Color.parseColor("#ffbe0b"))
            tvScoreBox.background = pillBg("#0d1526", "#233554", 7f)
            tvArenaBox.setTextColor(Color.parseColor("#86efac"))
            tvArenaBox.background = pillBg("#0d1526", "#233554", 7f)

            val padButtons = listOfNotNull(btnUp, btnLeft, btnRight, btnDown)
            for (b in padButtons) {
                b.setTextColor(Color.WHITE)
                b.background = pillBg("#141c2f", "#334155", 9f)
            }
            btnOk?.setTextColor(Color.parseColor("#050811"))
            btnOk?.background = pillBg("#00f5d4", "#00f5d4", 9f)
        }
    }

    private fun updateIdAndSpeedBoxes() {
        tvIdBox.text = "ID: $playerId"
        if (realWorldActive) {
            val sp = GameData.safeRealSnakeSpecies(currentRealWorldLevel)
            val spdPct = max(80, 200 - sp.speed)
            tvSpeedBox.text = "SPD: ${spdPct}%"
            tvArenaBox.text = "RW${sp.levelNum}: ${sp.name}"
        } else {
            val cfg = GameData.safeLevel(currentLevel)
            tvSpeedBox.text = "SPD: +${cfg.speedBonus}"
            tvArenaBox.text = cfg.name
        }
    }

    private fun updateCoinsBadge() {
        tvCoinsPill.text = "COIN: $coins"
    }

    private fun updatePauseButtons() {
        val label = if (isPaused) "PLAY" else "PAUSE"
        btnPauseTop.text = label
        btnOk?.text = if (isPaused) "PLAY" else "OK"
    }

    private fun togglePauseResume() {
        if (isGameOver) {
            gameView.restartGame()
            isPaused = false
            updatePauseButtons()
            return
        }
        if (isPaused) {
            isPaused = false
            gameView.resumeGame()
        } else {
            isPaused = true
            gameView.pauseGame()
        }
        updatePauseButtons()
    }

    private fun pauseGameForPanel() {
        if (!isGameOver) {
            isPaused = true
            gameView.stopLoopForMenu()
            updatePauseButtons()
        }
    }

    private fun rebuildLeftDrawer() {
        leftDrawerContainer.removeAllViews()

        val title = TextView(this).apply {
            text = "${GameData.BRAND} MENU"
            textSize = 18f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#00f5d4"))
            setPadding(0, 0, 0, dp(10))
        }
        leftDrawerContainer.addView(title)

        fun addMenuBtn(label: String, accentHex: String, action: () -> Unit) {
            val b = Button(this).apply {
                text = label
                textSize = 13f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.WHITE)
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setPadding(dp(14), 0, dp(10), 0)
                background = pillBg("#121b2e", accentHex, 10f)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(44)
                ).apply {
                    bottomMargin = dp(8)
                }
                setOnClickListener {
                    drawerLayout.closeDrawer(GravityCompat.START)
                    action()
                }
            }
            leftDrawerContainer.addView(b)
        }

        addMenuBtn("RESTART", "#00f5d4") {
            isGameOver = false
            isPaused = false
            gameView.restartGame()
            updatePauseButtons()
        }

        addMenuBtn("LEVELS LOCK", "#ffbe0b") {
            openClassicLevelsDialog()
        }

        addMenuBtn("REAL SNAKE WORLD", "#22c55e") {
            openRealSnakeWorldDialog()
        }

        addMenuBtn("SHOP UNIQUE", "#ff00ff") {
            openShopDialog()
        }

        addMenuBtn("SPIN WHEEL", "#3a86ff") {
            openSpinWheelDialog()
        }
    }

    private fun rebuildRightDrawer() {
        rightDrawerContainer.removeAllViews()

        val title = TextView(this).apply {
            text = "SETTINGS"
            textSize = 18f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#ff00ff"))
            setPadding(0, 0, 0, dp(10))
        }
        rightDrawerContainer.addView(title)

        fun addToggleRow(label: String, state: Boolean, onToggle: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = pillBg("#121b2e", "#263859", 10f)
                setPadding(dp(12), dp(8), dp(12), dp(8))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(46)
                ).apply {
                    bottomMargin = dp(8)
                }
            }
            val tv = TextView(this).apply {
                text = label
                textSize = 13f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val pill = Button(this).apply {
                text = if (state) "ON" else "OFF"
                textSize = 11.5f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(if (state) Color.parseColor("#050811") else Color.WHITE)
                background = pillBg(if (state) "#00f5d4" else "#334155", if (state) "#00f5d4" else "#475569", 8f)
                layoutParams = LinearLayout.LayoutParams(dp(64), dp(32))
                setOnClickListener { onToggle() }
            }
            row.addView(tv)
            row.addView(pill)
            rightDrawerContainer.addView(row)
        }

        addToggleRow("SOUND", soundOn) {
            soundOn = !soundOn
            prefs.edit().putBoolean("s", soundOn).apply()
            gameView.updateVisualSettings(soundOn, vibrationOn, trailOn, foodIdx, bodyIdx, fullIdx, headIdx)
            rebuildRightDrawer()
        }

        addToggleRow("VIBRATION", vibrationOn) {
            vibrationOn = !vibrationOn
            prefs.edit().putBoolean("v", vibrationOn).apply()
            gameView.updateVisualSettings(soundOn, vibrationOn, trailOn, foodIdx, bodyIdx, fullIdx, headIdx)
            rebuildRightDrawer()
        }

        addToggleRow("TRAIL", trailOn) {
            trailOn = !trailOn
            prefs.edit().putBoolean("tr", trailOn).apply()
            gameView.updateVisualSettings(soundOn, vibrationOn, trailOn, foodIdx, bodyIdx, fullIdx, headIdx)
            rebuildRightDrawer()
        }

        val btnId = Button(this).apply {
            text = "PLAYER ID ($playerId)"
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = pillBg("#121b2e", "#00f5d4", 10f)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(44)
            ).apply {
                bottomMargin = dp(8)
            }
            setOnClickListener {
                drawerLayout.closeDrawer(GravityCompat.END)
                openPlayerIdDialog()
            }
        }
        rightDrawerContainer.addView(btnId)

        val btnInfo = Button(this).apply {
            text = "GAME INFO"
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = pillBg("#121b2e", "#ffbe0b", 10f)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(44)
            )
            setOnClickListener {
                drawerLayout.closeDrawer(GravityCompat.END)
                openGameInfoDialog()
            }
        }
        rightDrawerContainer.addView(btnInfo)
    }

    private fun showCustomDialog(titleText: String, accentHex: String, buildBody: (LinearLayout) -> Unit) {
        dismissActiveDialog()
        pauseGameForPanel()

        val root = this.findViewById<ViewGroup>(android.R.id.content)
        val overlay = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.parseColor("#B8000000"))
            isClickable = true
            isFocusable = true
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = pillBg("#0d1526", accentHex, 16f)
            setPadding(dp(14), dp(14), dp(14), dp(14))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            ).apply {
                setMargins(dp(16), dp(36), dp(16), dp(36))
            }
        }

        val tvTitle = TextView(this).apply {
            text = titleText
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor(accentHex))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(8))
        }
        card.addView(tvTitle)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(400)
            )
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        buildBody(body)
        scroll.addView(body)
        card.addView(scroll)

        val btnClose = Button(this).apply {
            text = "CLOSE"
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#050811"))
            background = pillBg(accentHex, accentHex, 10f)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(40)
            ).apply {
                topMargin = dp(10)
            }
            setOnClickListener {
                dismissActiveDialog()
                if (!isGameOver) {
                    isPaused = false
                    gameView.resumeGame()
                    updatePauseButtons()
                }
            }
        }
        card.addView(btnClose)

        overlay.addView(card)
        root.addView(overlay)
        activeOverlay = overlay
        activeDialog = card
    }

    private fun dismissActiveDialog() {
        activeOverlay?.let { ov ->
            (ov.parent as? ViewGroup)?.removeView(ov)
        }
        activeOverlay = null
        activeDialog = null
    }

    private fun openClassicLevelsDialog() {
        showCustomDialog("LEVELS (1-15)", "#ffbe0b") { body ->
            for (i in GameData.levels.indices) {
                val lv = i + 1
                val cfg = GameData.levels[i]
                val unlocked = prefs.getBoolean("lvUnlock_$lv", lv == 1)
                val cost = GameData.levelCosts.getOrElse(i) { 0 }

                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = pillBg("#121c30", "#273b5e", 10f)
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply {
                        bottomMargin = dp(6)
                    }
                }

                val tv = TextView(this).apply {
                    text = "${cfg.name}\n${if (unlocked) "UNLOCKED" else "COST: $cost COIN"}"
                    textSize = 12f
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }

                val act = Button(this).apply {
                    text = if (unlocked) "PLAY" else "UNLOCK"
                    textSize = 11f
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(Color.parseColor("#050811"))
                    background = pillBg(if (unlocked) "#00f5d4" else "#ffbe0b", "#ffffff", 8f)
                    layoutParams = LinearLayout.LayoutParams(dp(78), dp(34))
                    setOnClickListener {
                        if (unlocked) {
                            realWorldActive = false
                            currentLevel = lv
                            prefs.edit()
                                .putBoolean("rswActive", false)
                                .putInt("curLv", currentLevel)
                                .apply()
                            dismissActiveDialog()
                            refreshAllUi()
                        } else if (coins >= cost) {
                            coins -= cost
                            persistCoins()
                            prefs.edit().putBoolean("lvUnlock_$lv", true).apply()
                            openClassicLevelsDialog()
                        } else {
                            openSimpleAlert("NOT ENOUGH COIN", "Need $cost coins to unlock ${cfg.name}.")
                        }
                    }
                }

                row.addView(tv)
                row.addView(act)
                body.addView(row)
            }
        }
    }

    private fun openRealSnakeWorldDialog() {
        showCustomDialog("REAL SNAKE WORLD (1-10)", "#22c55e") { body ->
            for (i in GameData.realWorldSpecies.indices) {
                val sp = GameData.realWorldSpecies[i]
                val lv = sp.levelNum
                val unlocked = prefs.getBoolean("rswUnlock_$lv", lv == 1)
                val cost = GameData.realWorldLevelCosts.getOrElse(i) { 0 }
                val bestForThis = getRealWorldBestForLevel(lv)

                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = pillBg("#121c30", sp.borderHex, 10f)
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply {
                        bottomMargin = dp(6)
                    }
                }

                val tv = TextView(this).apply {
                    text = "LV$lv: ${sp.name}\n${sp.desc} | BEST: $bestForThis"
                    textSize = 11.5f
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(Color.parseColor(sp.themeHex))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        rightMargin = dp(6)
                    }
                }

                val act = Button(this).apply {
                    text = if (unlocked) "PLAY" else "$cost"
                    textSize = 11f
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(Color.parseColor("#050811"))
                    background = pillBg(if (unlocked) sp.themeHex else "#ffbe0b", "#ffffff", 8f)
                    layoutParams = LinearLayout.LayoutParams(dp(74), dp(34))
                    setOnClickListener {
                        if (unlocked) {
                            realWorldActive = true
                            currentRealWorldLevel = lv
                            prefs.edit()
                                .putBoolean("rswActive", true)
                                .putInt("rswCurLv", lv)
                                .apply()
                            dismissActiveDialog()
                            refreshAllUi()
                        } else if (coins >= cost) {
                            coins -= cost
                            persistCoins()
                            prefs.edit().putBoolean("rswUnlock_$lv", true).apply()
                            openRealSnakeWorldDialog()
                        } else {
                            openSimpleAlert("NOT ENOUGH COIN", "Need $cost coins to unlock LV$lv ${sp.name}.")
                        }
                    }
                }

                row.addView(tv)
                row.addView(act)
                body.addView(row)
            }
        }
    }

    private fun addShopCategoryHeader(parent: LinearLayout, title: String, colorHex: String) {
        val tv = TextView(this).apply {
            text = title
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor(colorHex))
            setPadding(0, dp(8), 0, dp(4))
        }
        parent.addView(tv)
    }

    private fun openShopDialog() {
        showCustomDialog("SHOP UNIQUE", "#ff00ff") { body ->
            val hdr = TextView(this).apply {
                text = "Your Coins: $coins"
                textSize = 13f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.parseColor("#ffbe0b"))
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, dp(6))
            }
            body.addView(hdr)

            addShopCategoryHeader(body, "FOOD SHAPE", "#ff3b30")
            GameData.foodItems.forEachIndexed { idx, item ->
                val owned = prefs.getBoolean("fP_$idx", idx == 0)
                val eq = foodIdx == idx
                addShopRow(body, item.name, item.price, owned, eq, item.colorHex) {
                    if (owned) {
                        foodIdx = idx
                        prefs.edit().putInt("fEq", idx).apply()
                    } else if (coins >= item.price) {
                        coins -= item.price
                        persistCoins()
                        prefs.edit().putBoolean("fP_$idx", true).putInt("fEq", idx).apply()
                        foodIdx = idx
                    } else {
                        openSimpleAlert("LOW COINS", "Need ${item.price} coins.")
                    }
                    gameView.updateVisualSettings(soundOn, vibrationOn, trailOn, foodIdx, bodyIdx, fullIdx, headIdx)
                    openShopDialog()
                }
            }

            addShopCategoryHeader(body, "BODY PATTERN", "#00f5d4")
            GameData.bodyItems.forEachIndexed { idx, item ->
                val owned = prefs.getBoolean("bP_$idx", idx == 0)
                val eq = bodyIdx == idx
                addShopRow(body, item.name, item.price, owned, eq, item.colorHex) {
                    if (owned) {
                        bodyIdx = idx
                        prefs.edit().putInt("bEq", idx).apply()
                    } else if (coins >= item.price) {
                        coins -= item.price
                        persistCoins()
                        prefs.edit().putBoolean("bP_$idx", true).putInt("bEq", idx).apply()
                        bodyIdx = idx
                    } else {
                        openSimpleAlert("LOW COINS", "Need ${item.price} coins.")
                    }
                    gameView.updateVisualSettings(soundOn, vibrationOn, trailOn, foodIdx, bodyIdx, fullIdx, headIdx)
                    openShopDialog()
                }
            }

            addShopCategoryHeader(body, "FULL COMPACT", "#ffbe0b")
            GameData.fullBodies.forEachIndexed { idx, item ->
                val owned = prefs.getBoolean("fbP_$idx", idx == 0)
                val eq = fullIdx == idx
                addShopRow(body, item.name, item.price, owned, eq, item.dotHex) {
                    if (owned) {
                        fullIdx = idx
                        prefs.edit().putInt("fbEq", idx).apply()
                    } else if (coins >= item.price) {
                        coins -= item.price
                        persistCoins()
                        prefs.edit().putBoolean("fbP_$idx", true).putInt("fbEq", idx).apply()
                        fullIdx = idx
                    } else {
                        openSimpleAlert("LOW COINS", "Need ${item.price} coins.")
                    }
                    gameView.updateVisualSettings(soundOn, vibrationOn, trailOn, foodIdx, bodyIdx, fullIdx, headIdx)
                    openShopDialog()
                }
            }

            addShopCategoryHeader(body, "HEAD CHARACTER", "#00ff88")
            GameData.heads.forEachIndexed { idx, item ->
                val owned = prefs.getBoolean("hP_$idx", idx == 0)
                val eq = headIdx == idx
                addShopRow(body, "${item.emoji} ${item.name}", item.price, owned, eq, item.colorHex) {
                    if (owned) {
                        headIdx = idx
                        prefs.edit().putInt("hEq", idx).apply()
                    } else if (coins >= item.price) {
                        coins -= item.price
                        persistCoins()
                        prefs.edit().putBoolean("hP_$idx", true).putInt("hEq", idx).apply()
                        headIdx = idx
                    } else {
                        openSimpleAlert("LOW COINS", "Need ${item.price} coins.")
                    }
                    gameView.updateVisualSettings(soundOn, vibrationOn, trailOn, foodIdx, bodyIdx, fullIdx, headIdx)
                    openShopDialog()
                }
            }
        }
    }

    private fun addShopRow(
        parent: LinearLayout,
        title: String,
        price: Int,
        owned: Boolean,
        equipped: Boolean,
        accentHex: String,
        onClick: () -> Unit
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = pillBg("#121c30", "#273b5e", 10f)
            setPadding(dp(10), dp(7), dp(10), dp(7))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(6)
            }
        }
        val tv = TextView(this).apply {
            text = "$title (${if (owned) "OWNED" else "$price C"})"
            textSize = 11.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btn = Button(this).apply {
            text = if (equipped) "USING" else if (owned) "USE" else "BUY"
            textSize = 10.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#050811"))
            background = pillBg(if (equipped) "#00f5d4" else accentHex, "#ffffff", 8f)
            layoutParams = LinearLayout.LayoutParams(dp(72), dp(32))
            setOnClickListener { onClick() }
        }
        row.addView(tv)
        row.addView(btn)
        parent.addView(row)
    }

    private fun openSpinWheelDialog() {
        showCustomDialog("SPIN WHEEL", "#3a86ff") { body ->
            val info = TextView(this).apply {
                text = "Spin to win 1500, 2000, or 3000 coins!"
                textSize = 13f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(0, dp(8), 0, dp(12))
            }
            body.addView(info)

            val btnSpin = Button(this).apply {
                text = "SPIN NOW"
                textSize = 14f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.parseColor("#050811"))
                background = pillBg("#ffbe0b", "#ffffff", 10f)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44))
                setOnClickListener {
                    isEnabled = false
                    adManager?.showSpinRewardedAd {
                        val reward = GameData.spinRewards[Random.nextInt(GameData.spinRewards.size)]
                        coins += reward
                        persistCoins()
                        dismissActiveDialog()
                        openSimpleAlert("SPIN REWARD", "You won +$reward coins! Total: $coins")
                    }
                }
            }
            body.addView(btnSpin)
        }
    }

    private fun openPlayerIdDialog() {
        showCustomDialog("PLAYER ID", "#00f5d4") { body ->
            val input = EditText(this).apply {
                setText(playerId)
                inputType = InputType.TYPE_CLASS_TEXT
                setTextColor(Color.WHITE)
                setHintTextColor(Color.GRAY)
                background = pillBg("#121c30", "#00f5d4", 8f)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(10)
                }
            }
            body.addView(input)

            val btnSave = Button(this).apply {
                text = "SAVE ID"
                textSize = 13f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.parseColor("#050811"))
                background = pillBg("#00f5d4", "#ffffff", 8f)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40))
                setOnClickListener {
                    val cleaned = input.text.toString().trim().take(18)
                    if (cleaned.isNotEmpty()) {
                        playerId = cleaned
                        prefs.edit().putString("playerId", playerId).apply()
                        updateIdAndSpeedBoxes()
                        dismissActiveDialog()
                    }
                }
            }
            body.addView(btnSave)
        }
    }

    private fun openGameInfoDialog() {
        showCustomDialog("GAME INFO", "#ffbe0b") { body ->
            val tv = TextView(this).apply {
                text = "${GameData.GAME_NAME} - ${GameData.BRAND}\n" +
                    "Studio: ${GameData.STUDIO}\n" +
                    "Developer: ${GameData.DEVELOPER}\n\n" +
                    "• Classic 15 Levels + Real Snake World (10 Species)\n" +
                    "• Per-level independent best score saving\n" +
                    "• Wrap-around smooth slither in Real Snake World"
                textSize = 12.5f
                setTextColor(Color.WHITE)
                setPadding(dp(6), dp(6), dp(6), dp(6))
            }
            body.addView(tv)
        }
    }

    private fun openSimpleAlert(title: String, message: String) {
        showCustomDialog(title, "#ffbe0b") { body ->
            val tv = TextView(this).apply {
                text = message
                textSize = 13.5f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(16), dp(8), dp(16))
            }
            body.addView(tv)
        }
    }

    override fun onScoreChanged(score: Int, best: Int) {
        saveActiveBestScore(best)
        val shownBest = max(best, getActiveBestScore())
        tvScoreBox.text = "SCORE: $score | BEST: $shownBest"
    }

    override fun onCoinsChanged(coins: Int) {
        this.coins = max(0, coins)
        prefs.edit().putString("sgs_secure_c", GameData.encodeCoins(this.coins)).apply()
        updateCoinsBadge()
    }

    override fun onGameOver(finalScore: Int, isNewBest: Boolean) {
        saveActiveBestScore(finalScore)
        isGameOver = true
        isPaused = true
        updatePauseButtons()
        val best = getActiveBestScore()
        val modeLabel = if (realWorldActive) {
            "RW$currentRealWorldLevel (${GameData.safeRealSnakeSpecies(currentRealWorldLevel).name})"
        } else {
            GameData.safeLevel(currentLevel).name
        }
        openSimpleAlert(
            "GAME OVER",
            "Mode: $modeLabel\nScore: $finalScore\nBest: $best${if (isNewBest) " (NEW BEST!)" else ""}"
        )
    }

    override fun onFirstMove() {
        isPaused = false
        isGameOver = false
        updatePauseButtons()
    }

    private fun setupBackHandling() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (activeDialog != null) {
                    dismissActiveDialog()
                    if (!isGameOver) {
                        isPaused = false
                        gameView.resumeGame()
                        updatePauseButtons()
                    }
                    return
                }
                if (drawerLayout.isDrawerOpen(GravityCompat.START)) {
                    drawerLayout.closeDrawer(GravityCompat.START)
                    return
                }
                if (drawerLayout.isDrawerOpen(GravityCompat.END)) {
                    drawerLayout.closeDrawer(GravityCompat.END)
                    return
                }
                finish()
            }
        })
    }

    override fun onResume() {
        super.onResume()
        adManager?.onResume()
        if (!isPaused && !isGameOver) {
            gameView.resumeGame()
        }
    }

    override fun onPause() {
        super.onPause()
        adManager?.onPause()
        gameView.stopLoopForMenu()
    }

    override fun onDestroy() {
        adManager?.onDestroy()
        gameView.destroyView()
        super.onDestroy()
    }

    private fun pillBg(fillHex: String, strokeHex: String, radiusDp: Float): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(Color.parseColor(fillHex))
            setStroke(dp(1.5f), Color.parseColor(strokeHex))
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun dp(value: Float): Int = (value * resources.displayMetrics.density).toInt()
}
