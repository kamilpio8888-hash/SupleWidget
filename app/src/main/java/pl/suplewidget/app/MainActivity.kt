package pl.suplewidget.app

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.ImageViewCompat
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import java.time.LocalDate
import java.time.YearMonth

class MainActivity : AppCompatActivity(), MainUiHost {

    private enum class AppTab { HOME, TOOLS, HISTORY, SETTINGS }

    override val activity: AppCompatActivity get() = this
    override lateinit var repo: SupplementRepository
        private set

    override var latestAvailableUpdate: ReleaseUpdateInfo? = null
        private set

    private lateinit var dashboardCardsRenderer: DashboardCardsRenderer
    private lateinit var settingsTabController: SettingsTabController
    private lateinit var historyTabController: HistoryTabController
    private lateinit var toolsTabController: ToolsTabController
    private lateinit var supplementEditorSheet: SupplementEditorSheet
    private lateinit var mainSheets: MainSheets

    private lateinit var appRootContainer: FrameLayout
    private lateinit var appContentColumn: FrameLayout
    private lateinit var mainScrollView: ScrollView
    private lateinit var homeContentContainer: LinearLayout
    private lateinit var tabScrollTools: ScrollView
    private lateinit var tabScrollHistory: ScrollView
    private lateinit var tabScrollSettings: ScrollView
    private lateinit var tabToolsContainer: LinearLayout
    private lateinit var tabHistoryContainer: LinearLayout
    private lateinit var tabSettingsContainer: LinearLayout
    private lateinit var bottomNavScrim: View
    private lateinit var bottomNavScrimFade: View
    private lateinit var bottomNavScrimSolid: View
    private lateinit var bottomNavDock: FrameLayout
    private lateinit var bottomNavActivePill: View
    private lateinit var btnBottomHome: LinearLayout
    private lateinit var btnBottomTools: LinearLayout
    private lateinit var btnBottomCalendar: LinearLayout
    private lateinit var btnBottomSettings: LinearLayout
    private lateinit var ivNavHome: ImageView
    private lateinit var tvNavHome: TextView
    private lateinit var ivNavTools: ImageView
    private lateinit var tvNavTools: TextView
    private lateinit var ivNavCalendar: ImageView
    private lateinit var tvNavCalendar: TextView
    private lateinit var ivNavSettings: ImageView
    private lateinit var tvNavSettings: TextView
    private var activeTab: AppTab = AppTab.HOME
    private var lastSysBottomInset: Int = 0
    private var lastHasAnySupps: Boolean? = null
    private var lastWaterVisible: Boolean? = null
    private var lastWidgetOnboardingVisible: Boolean? = null
    private var lastNotifOnboardingVisible: Boolean? = null

    private lateinit var tvBrandSuple: TextView
    private lateinit var tvBrandWidget: TextView
    private lateinit var heroSummaryRow: LinearLayout
    private lateinit var heroProgressCardFrame: FrameLayout
    private lateinit var heroProgressCard: LinearLayout
    private lateinit var liquidGlassHeroOverlay: LiquidGlassShaderOverlayView
    private lateinit var heroStreakBlock: LinearLayout
    private lateinit var panelWidgetOnboarding: LinearLayout
    private lateinit var flWidgetOnboardingIconWrap: FrameLayout
    private lateinit var ivWidgetOnboardingIcon: ImageView
    private lateinit var tvWidgetOnboardingTitle: TextView
    private lateinit var tvWidgetOnboardingDesc: TextView
    private lateinit var btnWidgetOnboardingClose: TextView
    private lateinit var btnWidgetOnboardingAdd: AppCompatButton
    private lateinit var btnWidgetOnboardingLater: AppCompatButton
    private lateinit var panelNotifOnboarding: LinearLayout
    private lateinit var flNotifOnboardingIconWrap: FrameLayout
    private lateinit var ivNotifOnboardingIcon: ImageView
    private lateinit var tvNotifOnboardingTitle: TextView
    private lateinit var tvNotifOnboardingDesc: TextView
    private lateinit var btnNotifOnboardingClose: TextView
    private lateinit var btnNotifOnboardingEnable: AppCompatButton
    private lateinit var btnNotifOnboardingLater: AppCompatButton
    private lateinit var emptyWaterSlot: FrameLayout
    private lateinit var newYearFireworksBg: NewYearFireworksView
    private lateinit var festiveSnowOverlay: FestiveSnowOverlayView
    private lateinit var tvVersionBadge: TextView
    private lateinit var ringDailyProgress: DailyProgressRingView
    private lateinit var odometerDailyPercent: OdometerPercentView
    private lateinit var ringCelebrationBurst: RingCelebrationBurstView
    private var lastKnownDailyPercent: Int? = null
    private var lastKnownCompletedDoses: Int? = null
    private var lastAppliedOverlayTheme: AppThemeMode? = null
    private var lastAppliedOverlayAnimEnabled: Boolean? = null
    private var navColorAnimator: android.animation.ValueAnimator? = null
    private var lastActiveNavTab: AppTab = AppTab.HOME
    private lateinit var tvHeroStreak: TextView
    private lateinit var tvHeroBest: TextView
    private lateinit var tvHeroRegularity: TextView
    private lateinit var btnStreakFreeze: LinearLayout
    private lateinit var ivStreakFreezeIcon: ImageView
    private lateinit var tvStreakFreezeLabel: TextView

    private lateinit var panelGroupCheckIn: LinearLayout
    private lateinit var tvGroupCheckinTitle: TextView
    private lateinit var tvGroupCheckinHint: TextView
    private lateinit var groupCheckInButtonsContainer: LinearLayout
    private lateinit var bentoGridContainer: LinearLayout
    private lateinit var panelWaterTracker: LinearLayout
    private lateinit var rowWaterHeader: LinearLayout
    private lateinit var ivWaterIcon: ImageView
    private lateinit var tvWaterTitle: TextView
    private lateinit var tvWaterGoalLink: TextView
    private lateinit var tvWaterSubtitle: TextView
    private lateinit var tvWaterCreatineNote: TextView
    private lateinit var tvWaterBadge: TextView
    private lateinit var pbWaterProgress: ProgressBar
    private lateinit var btnWaterMinus: AppCompatButton
    private lateinit var btnWaterAddStep: AppCompatButton

    private lateinit var panelLast7Card: LinearLayout
    private lateinit var tvLast7Title: TextView
    private lateinit var tvLast7Legend: TextView
    private lateinit var last7Container: LinearLayout
    private lateinit var panelStockCard: LinearLayout
    private lateinit var tvStockTitle: TextView
    private lateinit var stockGridContainer: LinearLayout
    private lateinit var tvStockEmptyHint: TextView
    private lateinit var btnBottomAdd: AppCompatButton

    private var activeBarcodeCallback: ((String) -> Unit)? = null
    private var pendingExportSuccessCallback: (() -> Unit)? = null

    private val barcodeScannerLauncher = registerForActivityResult(ScanContract()) { result ->
        val code = result.contents?.trim()
        if (!code.isNullOrEmpty()) {
            activeBarcodeCallback?.invoke(code)
        }
    }

    private val requestCameraPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchBarcodeScannerDirect()
        } else {
            Toast.makeText(
                this,
                "Brak zgody na aparat — możesz wpisać kod EAN ręcznie",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private val requestNotifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            AlarmScheduler.scheduleAll(this)
            Toast.makeText(this, "Powiadomienia włączone", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Brak zgody na powiadomienia w systemie", Toast.LENGTH_LONG).show()
        }
        panelNotifOnboarding.visibility = View.GONE
    }

    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val onSuccess = pendingExportSuccessCallback
        pendingExportSuccessCallback = null
        if (uri == null) return@registerForActivityResult
        try {
            val json = repo.exportToJson()
            contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
            }
            onSuccess?.invoke()
            Toast.makeText(this, "Zapisano kopię zapasową JSON ✓", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Błąd eksportu: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private val importBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        try {
            val content = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            if (content.isNullOrBlank()) {
                Toast.makeText(this, "Nieprawidłowy plik kopii zapasowej", Toast.LENGTH_LONG).show()
                return@registerForActivityResult
            }
            settingsTabController.showConfirmImportBackupSheet(content)
        } catch (e: Exception) {
            Toast.makeText(this, "Błąd importu: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main)

        repo = SupplementRepository(this)
        dashboardCardsRenderer = DashboardCardsRenderer(this)
        settingsTabController = SettingsTabController(this)
        historyTabController = HistoryTabController(this)
        toolsTabController = ToolsTabController(this)
        supplementEditorSheet = SupplementEditorSheet(this)
        mainSheets = MainSheets(this)

        NotificationHelper.ensureChannel(this)
        AlarmScheduler.scheduleAll(this)

        bindViews()
        setupEdgeToEdgeInsets()
        setupBackNavigation()
        setupListeners()
        updateBottomNavAppearance()
        refreshAll()
        if (BuildConfig.ENABLE_SELF_UPDATE) {
            checkUpdatesOnStartupIfNeeded()
        } else {
            refreshVersionBadge()
        }
        if (savedInstanceState != null) {
            val savedTabName = savedInstanceState.getString(STATE_ACTIVE_TAB)
            val savedTab = savedTabName?.let { runCatching { AppTab.valueOf(it) }.getOrNull() }
            if (savedTab != null && savedTab != activeTab) {
                selectTab(savedTab, animate = false, playHaptic = false)
            }
        } else {
            handleLaunchIntent(intent, fromNewIntent = false)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_ACTIVE_TAB, activeTab.name)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        refreshAll()
        handleLaunchIntent(intent, fromNewIntent = true)
    }

    private fun handleLaunchIntent(launchIntent: Intent?, fromNewIntent: Boolean) {
        if (launchIntent == null) return

        val rawTab = launchIntent.getStringExtra(WidgetUpdater.EXTRA_INITIAL_TAB)
        val focusWater = launchIntent.getBooleanExtra(WidgetUpdater.EXTRA_FOCUS_WATER, false)
        val rawDate = launchIntent.getStringExtra(WidgetUpdater.EXTRA_OPEN_DAY_DATE)

        launchIntent.removeExtra(WidgetUpdater.EXTRA_INITIAL_TAB)
        launchIntent.removeExtra(WidgetUpdater.EXTRA_FOCUS_WATER)
        launchIntent.removeExtra(WidgetUpdater.EXTRA_OPEN_DAY_DATE)

        val targetTab = when (rawTab) {
            WidgetUpdater.TAB_HOME -> AppTab.HOME
            WidgetUpdater.TAB_TOOLS -> AppTab.TOOLS
            WidgetUpdater.TAB_HISTORY -> AppTab.HISTORY
            WidgetUpdater.TAB_SETTINGS -> AppTab.SETTINGS
            else -> if (!rawDate.isNullOrBlank()) AppTab.HISTORY else null
        }

        if (targetTab != null) {
            selectTab(targetTab, animate = fromNewIntent, playHaptic = false)
        }

        if (focusWater) {
            appRootContainer.post {
                if (repo.getSettings().waterTrackerEnabled && panelWaterTracker.visibility == View.VISIBLE) {
                    mainScrollView.smoothScrollTo(0, 0)
                } else {
                    showWaterSettingsSheet()
                }
            }
        }

        if (!rawDate.isNullOrBlank()) {
            val parsed = try {
                LocalDate.parse(rawDate)
            } catch (_: Exception) {
                null
            }
            if (parsed != null) {
                appRootContainer.post {
                    showDayDetailsSheet(parsed)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        newYearFireworksBg.setPaused(false)
        festiveSnowOverlay.setPaused(false)
        liquidGlassHeroOverlay.setPaused(false)
        refreshAll()
    }

    override fun onPause() {
        newYearFireworksBg.setPaused(true)
        festiveSnowOverlay.setPaused(true)
        liquidGlassHeroOverlay.setPaused(true)
        super.onPause()
    }

    override fun onStop() {
        newYearFireworksBg.setPaused(true)
        festiveSnowOverlay.setPaused(true)
        liquidGlassHeroOverlay.setPaused(true)
        super.onStop()
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (activeTab != AppTab.HOME) {
                    selectTab(AppTab.HOME)
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }

    private fun applyScrollBottomPadding() {
        val d = resources.displayMetrics.density
        val dockHeight = bottomNavDock.height.takeIf { it > 0 } ?: (62 * d).toInt()
        val scrimHeight = dockHeight + lastSysBottomInset + (34 * d).toInt()
        val scrimLp = bottomNavScrim.layoutParams
        if (scrimLp.height != scrimHeight) {
            scrimLp.height = scrimHeight
            bottomNavScrim.layoutParams = scrimLp
        }
        val bottomPad = dockHeight + lastSysBottomInset + (52 * d).toInt()
        listOf(mainScrollView, tabScrollTools, tabScrollHistory, tabScrollSettings).forEach { sv ->
            if (sv.paddingBottom != bottomPad) {
                sv.setPadding(sv.paddingLeft, sv.paddingTop, sv.paddingRight, bottomPad)
            }
        }
    }

    private fun setupEdgeToEdgeInsets() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        val d = resources.displayMetrics.density
        val baseDockBottom = (10 * d).toInt()
        ViewCompat.setOnApplyWindowInsetsListener(appContentColumn) { v, insets ->
            val sys = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            lastSysBottomInset = sys.bottom
            v.setPadding(sys.left, sys.top, sys.right, 0)
            val dockLp = bottomNavDock.layoutParams as FrameLayout.LayoutParams
            dockLp.bottomMargin = baseDockBottom + sys.bottom
            bottomNavDock.layoutParams = dockLp
            applyScrollBottomPadding()
            insets
        }
        bottomNavDock.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
            applyScrollBottomPadding()
            val widthChanged = (right - left) != (oldRight - oldLeft)
            if (bottomNavActivePill.visibility != View.VISIBLE || (widthChanged && !UiMotionHelper.isDockPillAnimating(bottomNavActivePill))) {
                positionDockPill(animate = false)
            }
        }
        ViewCompat.requestApplyInsets(appContentColumn)
    }

    private fun bindViews() {
        appRootContainer = findViewById(R.id.app_root_container)
        appContentColumn = findViewById(R.id.app_content_column)
        mainScrollView = findViewById(R.id.main_scroll_view)
        homeContentContainer = findViewById(R.id.home_content_container)
        tabScrollTools = findViewById(R.id.tab_scroll_tools)
        tabScrollHistory = findViewById(R.id.tab_scroll_history)
        tabScrollSettings = findViewById(R.id.tab_scroll_settings)
        tabToolsContainer = findViewById(R.id.tab_tools_container)
        tabHistoryContainer = findViewById(R.id.tab_history_container)
        tabSettingsContainer = findViewById(R.id.tab_settings_container)
        bottomNavScrim = findViewById(R.id.bottom_nav_scrim)
        bottomNavScrimFade = findViewById(R.id.bottom_nav_scrim_fade)
        bottomNavScrimSolid = findViewById(R.id.bottom_nav_scrim_solid)
        bottomNavDock = findViewById(R.id.bottom_nav_dock)
        bottomNavActivePill = findViewById(R.id.bottom_nav_active_pill)
        btnBottomHome = findViewById(R.id.btn_bottom_home)
        btnBottomTools = findViewById(R.id.btn_bottom_tools)
        btnBottomCalendar = findViewById(R.id.btn_bottom_calendar)
        btnBottomSettings = findViewById(R.id.btn_bottom_settings)
        ivNavHome = findViewById(R.id.iv_nav_home)
        tvNavHome = findViewById(R.id.tv_nav_home)
        ivNavTools = findViewById(R.id.iv_nav_tools)
        tvNavTools = findViewById(R.id.tv_nav_tools)
        ivNavCalendar = findViewById(R.id.iv_nav_calendar)
        tvNavCalendar = findViewById(R.id.tv_nav_calendar)
        ivNavSettings = findViewById(R.id.iv_nav_settings)
        tvNavSettings = findViewById(R.id.tv_nav_settings)

        tvBrandSuple = findViewById(R.id.tv_brand_suple)
        tvBrandWidget = findViewById(R.id.tv_brand_widget)
        heroSummaryRow = findViewById(R.id.hero_summary_row)
        heroProgressCardFrame = findViewById(R.id.hero_progress_card_frame)
        heroProgressCard = findViewById(R.id.hero_progress_card)
        liquidGlassHeroOverlay = findViewById(R.id.liquid_glass_hero_overlay)
        heroStreakBlock = findViewById(R.id.hero_streak_block)
        panelWidgetOnboarding = findViewById(R.id.panel_widget_onboarding)
        flWidgetOnboardingIconWrap = findViewById(R.id.fl_widget_onboarding_icon_wrap)
        ivWidgetOnboardingIcon = findViewById(R.id.iv_widget_onboarding_icon)
        tvWidgetOnboardingTitle = findViewById(R.id.tv_widget_onboarding_title)
        tvWidgetOnboardingDesc = findViewById(R.id.tv_widget_onboarding_desc)
        btnWidgetOnboardingClose = findViewById(R.id.btn_widget_onboarding_close)
        btnWidgetOnboardingAdd = findViewById(R.id.btn_widget_onboarding_add)
        btnWidgetOnboardingLater = findViewById(R.id.btn_widget_onboarding_later)
        panelNotifOnboarding = findViewById(R.id.panel_notif_onboarding)
        flNotifOnboardingIconWrap = findViewById(R.id.fl_notif_onboarding_icon_wrap)
        ivNotifOnboardingIcon = findViewById(R.id.iv_notif_onboarding_icon)
        tvNotifOnboardingTitle = findViewById(R.id.tv_notif_onboarding_title)
        tvNotifOnboardingDesc = findViewById(R.id.tv_notif_onboarding_desc)
        btnNotifOnboardingClose = findViewById(R.id.btn_notif_onboarding_close)
        btnNotifOnboardingEnable = findViewById(R.id.btn_notif_onboarding_enable)
        btnNotifOnboardingLater = findViewById(R.id.btn_notif_onboarding_later)
        emptyWaterSlot = findViewById(R.id.empty_water_slot)
        newYearFireworksBg = findViewById(R.id.new_year_fireworks_bg)
        festiveSnowOverlay = findViewById(R.id.festive_snow_overlay)
        tvVersionBadge = findViewById(R.id.tv_version_badge)
        ringDailyProgress = findViewById(R.id.ring_daily_progress)
        odometerDailyPercent = findViewById(R.id.odometer_daily_percent)
        ringCelebrationBurst = findViewById(R.id.ring_celebration_burst)
        ringDailyProgress.setDrawCenterPercentText(false)
        odometerDailyPercent.setPreferredTextSizePx(104f * resources.displayMetrics.density * 0.255f)
        tvHeroStreak = findViewById(R.id.tv_hero_streak)
        tvHeroBest = findViewById(R.id.tv_hero_best)
        tvHeroRegularity = findViewById(R.id.tv_hero_regularity)
        btnStreakFreeze = findViewById(R.id.btn_streak_freeze)
        ivStreakFreezeIcon = findViewById(R.id.iv_streak_freeze_icon)
        tvStreakFreezeLabel = findViewById(R.id.tv_streak_freeze_label)

        panelGroupCheckIn = findViewById(R.id.panel_group_checkin)
        tvGroupCheckinTitle = findViewById(R.id.tv_group_checkin_title)
        tvGroupCheckinHint = findViewById(R.id.tv_group_checkin_hint)
        groupCheckInButtonsContainer = findViewById(R.id.group_checkin_buttons_container)
        bentoGridContainer = findViewById(R.id.bento_grid_container)
        panelWaterTracker = findViewById(R.id.panel_water_tracker)
        rowWaterHeader = findViewById(R.id.row_water_header)
        ivWaterIcon = findViewById(R.id.iv_water_icon)
        tvWaterTitle = findViewById(R.id.tv_water_title)
        tvWaterGoalLink = findViewById(R.id.tv_water_goal_link)
        tvWaterSubtitle = findViewById(R.id.tv_water_subtitle)
        tvWaterCreatineNote = findViewById(R.id.tv_water_creatine_note)
        tvWaterBadge = findViewById(R.id.tv_water_badge)
        pbWaterProgress = findViewById(R.id.pb_water_progress)
        btnWaterMinus = findViewById(R.id.btn_water_minus)
        btnWaterAddStep = findViewById(R.id.btn_water_add_step)

        panelLast7Card = findViewById(R.id.panel_last7_card)
        tvLast7Title = findViewById(R.id.tv_last7_title)
        tvLast7Legend = findViewById(R.id.tv_last7_legend)
        last7Container = findViewById(R.id.last7_container)
        panelStockCard = findViewById(R.id.panel_stock_card)
        tvStockTitle = findViewById(R.id.tv_stock_title)
        stockGridContainer = findViewById(R.id.stock_grid_container)
        tvStockEmptyHint = findViewById(R.id.tv_stock_empty_hint)
        btnBottomAdd = findViewById(R.id.btn_bottom_add)
    }

    private fun scrollViewForTab(tab: AppTab): ScrollView {
        return when (tab) {
            AppTab.HOME -> mainScrollView
            AppTab.TOOLS -> tabScrollTools
            AppTab.HISTORY -> tabScrollHistory
            AppTab.SETTINGS -> tabScrollSettings
        }
    }

    private fun tabButtonFor(tab: AppTab): LinearLayout {
        return when (tab) {
            AppTab.HOME -> btnBottomHome
            AppTab.TOOLS -> btnBottomTools
            AppTab.HISTORY -> btnBottomCalendar
            AppTab.SETTINGS -> btnBottomSettings
        }
    }

    private fun positionDockPill(animate: Boolean) {
        if (!animate && UiMotionHelper.isDockPillAnimating(bottomNavActivePill)) return
        UiMotionHelper.moveDockPillTo(bottomNavActivePill, tabButtonFor(activeTab), animate = animate)
    }

    private fun selectTab(
        tab: AppTab,
        animate: Boolean = true,
        playHaptic: Boolean = true
    ) {
        if (activeTab == tab) {
            scrollViewForTab(tab).smoothScrollTo(0, 0)
            return
        }
        val prevTab = activeTab
        val direction = UiMotionHelper.resolveTabTransitionDirection(prevTab.ordinal, tab.ordinal)
        activeTab = tab

        val allTabs = listOf(AppTab.HOME, AppTab.TOOLS, AppTab.HISTORY, AppTab.SETTINGS)
        when (tab) {
            AppTab.HOME -> Unit
            AppTab.TOOLS -> toolsTabController.render(tabToolsContainer)
            AppTab.HISTORY -> historyTabController.render(tabHistoryContainer)
            AppTab.SETTINGS -> renderSettingsTab()
        }

        if (animate) {
            allTabs.forEach { t ->
                if (t != tab && t != prevTab) {
                    UiMotionHelper.resetInactiveTabView(scrollViewForTab(t))
                }
            }
            UiMotionHelper.animateTabSharedAxisX(
                outgoing = scrollViewForTab(prevTab),
                incoming = scrollViewForTab(tab),
                direction = direction
            )
            updateBottomNavAppearance(animatePill = true, bounceActiveIcon = true)
        } else {
            allTabs.forEach { t ->
                val sv = scrollViewForTab(t)
                if (t == tab) {
                    sv.animate().cancel()
                    sv.translationX = 0f
                    sv.alpha = 1f
                    sv.visibility = View.VISIBLE
                } else {
                    UiMotionHelper.resetInactiveTabView(sv)
                }
            }
            updateBottomNavAppearance(animatePill = false, bounceActiveIcon = false)
            bottomNavDock.post { positionDockPill(animate = false) }
        }

        applyScrollBottomPadding()
        if (playHaptic) {
            AppHaptics.perform(this, HapticEvent.SUBTLE_TICK)
        }
    }

    private fun updateBottomNavAppearance(
        animatePill: Boolean = false,
        bounceActiveIcon: Boolean = false
    ) {
        val p = AppUiPalette.current
        val activeColor = if (p.isLight) p.accentEmerald else Color.parseColor("#68C9A6")
        val inactiveColor = p.iconNeutral
        val prevTab = lastActiveNavTab
        lastActiveNavTab = activeTab

        val entries = listOf(
            Triple(AppTab.HOME, btnBottomHome, Pair(ivNavHome, tvNavHome)),
            Triple(AppTab.TOOLS, btnBottomTools, Pair(ivNavTools, tvNavTools)),
            Triple(AppTab.HISTORY, btnBottomCalendar, Pair(ivNavCalendar, tvNavCalendar)),
            Triple(AppTab.SETTINGS, btnBottomSettings, Pair(ivNavSettings, tvNavSettings))
        )

        navColorAnimator?.cancel()
        navColorAnimator = null

        val shouldAnimateColor = animatePill && prevTab != activeTab && UiMotionHelper.areAnimationsEnabled(this)
        if (!shouldAnimateColor) {
            entries.forEach { (tab, container, views) ->
                val isSelected = tab == activeTab
                val color = if (isSelected) activeColor else inactiveColor
                container.background = null
                ImageViewCompat.setImageTintList(views.first, ColorStateList.valueOf(color))
                views.second.setTextColor(color)
                if (isSelected && bounceActiveIcon) {
                    UiMotionHelper.animateIconBounce(views.first)
                }
            }
        } else {
            val prevViews = entries.first { it.first == prevTab }.third
            val nextViews = entries.first { it.first == activeTab }.third
            entries.forEach { (tab, container, views) ->
                container.background = null
                if (tab != prevTab && tab != activeTab) {
                    ImageViewCompat.setImageTintList(views.first, ColorStateList.valueOf(inactiveColor))
                    views.second.setTextColor(inactiveColor)
                }
            }
            if (bounceActiveIcon) {
                UiMotionHelper.animateIconBounce(nextViews.first)
            }
            navColorAnimator = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                duration = UiMotionHelper.DOCK_PILL_DURATION_MS
                interpolator = UiMotionHelper.EASE_OUT_EXPO
                addUpdateListener { anim ->
                    val t = anim.animatedValue as Float
                    val outgoingCol = UiMotionHelper.blendArgb(activeColor, inactiveColor, t)
                    val incomingCol = UiMotionHelper.blendArgb(inactiveColor, activeColor, t)
                    ImageViewCompat.setImageTintList(prevViews.first, ColorStateList.valueOf(outgoingCol))
                    prevViews.second.setTextColor(outgoingCol)
                    ImageViewCompat.setImageTintList(nextViews.first, ColorStateList.valueOf(incomingCol))
                    nextViews.second.setTextColor(incomingCol)
                }
                start()
            }
        }
        positionDockPill(animate = animatePill)
    }

    private fun setupListeners() {
        UiMotionHelper.attachSpringPress(btnBottomAdd, pressedScale = UiMotionHelper.SPRING_SCALE_ADD_FAB)
        UiMotionHelper.attachSpringPress(panelWidgetOnboarding, pressedScale = UiMotionHelper.SPRING_SCALE_CARD)
        UiMotionHelper.attachSpringPress(panelNotifOnboarding, pressedScale = UiMotionHelper.SPRING_SCALE_CARD)

        tvVersionBadge.setOnClickListener {
            if (!BuildConfig.ENABLE_SELF_UPDATE) {
                showAboutAppSheet()
            } else {
                val pending = latestAvailableUpdate
                if (pending != null) {
                    showUpdateAvailableDialog(pending)
                } else {
                    checkForUpdatesInteractive()
                }
            }
        }

        btnStreakFreeze.setOnClickListener {
            showStreakFreezeDialog()
        }

        btnWidgetOnboardingAdd.setOnClickListener {
            AppHaptics.perform(it, HapticEvent.SUBTLE_TICK)
            showPinWidgetsSheet()
        }
        val dismissWidgetOnboardingCard = {
            repo.setWidgetPromptDismissed(true)
            AppHaptics.perform(this, HapticEvent.SUBTLE_TICK)
            UiMotionHelper.beginLayoutTransition(homeContentContainer)
            panelWidgetOnboarding.visibility = View.GONE
            lastWidgetOnboardingVisible = false
        }
        btnWidgetOnboardingClose.setOnClickListener { dismissWidgetOnboardingCard() }
        btnWidgetOnboardingLater.setOnClickListener { dismissWidgetOnboardingCard() }

        btnNotifOnboardingEnable.setOnClickListener {
            repo.setNotificationPermissionPromptShown(true)
            AppHaptics.perform(it, HapticEvent.SUBTLE_TICK)
            UiMotionHelper.beginLayoutTransition(homeContentContainer)
            panelNotifOnboarding.visibility = View.GONE
            lastNotifOnboardingVisible = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        val dismissNotifOnboardingCard = {
            repo.setNotificationPermissionPromptShown(true)
            AppHaptics.perform(this, HapticEvent.SUBTLE_TICK)
            UiMotionHelper.beginLayoutTransition(homeContentContainer)
            panelNotifOnboarding.visibility = View.GONE
            lastNotifOnboardingVisible = false
        }
        btnNotifOnboardingClose.setOnClickListener { dismissNotifOnboardingCard() }
        btnNotifOnboardingLater.setOnClickListener { dismissNotifOnboardingCard() }

        btnBottomHome.setOnClickListener {
            selectTab(AppTab.HOME)
        }

        btnBottomAdd.setOnClickListener {
            AppHaptics.perform(it, HapticEvent.SUBTLE_TICK)
            if (repo.getSupplements().size >= SupplementRepository.MAX_SUPPLEMENTS) {
                Toast.makeText(this, "Osiągnięto limit ${SupplementRepository.MAX_SUPPLEMENTS} suplementów", Toast.LENGTH_SHORT).show()
            } else {
                showSupplementEditor(null, anchorView = it)
            }
        }

        rowWaterHeader.setOnClickListener {
            showWaterSettingsSheet()
        }

        btnWaterMinus.setOnClickListener {
            val s = repo.getSettings()
            val prev = repo.getWaterIntakeMl()
            if (prev > 0) {
                repo.addWaterMl(-s.waterStepMl)
                AppHaptics.perform(it, HapticEvent.SUBTLE_TICK)
                renderWaterTrackerCard(LocalDate.now())
                WidgetUpdater.updateAll(this)
            }
        }

        btnWaterAddStep.setOnClickListener {
            val s = repo.getSettings()
            addWaterInteractive(s.waterStepMl)
        }

        btnBottomTools.setOnClickListener {
            selectTab(AppTab.TOOLS)
        }

        btnBottomCalendar.setOnClickListener {
            selectTab(AppTab.HISTORY)
        }

        btnBottomSettings.setOnClickListener {
            selectTab(AppTab.SETTINGS)
        }
    }

    // =========================================================================
    // AUTOMATYCZNA AKTUALIZACJA Z GITHUB RELEASES
    // =========================================================================

    override fun refreshVersionBadge() {
        val p = AppUiPalette.current
        val currentVer = AppUpdateChecker.getCurrentVersionName(this)
        val pending = if (BuildConfig.ENABLE_SELF_UPDATE) latestAvailableUpdate else null
        val badges = listOfNotNull(tvVersionBadge, settingsTabController.settingsVersionBadge)
        badges.forEach { badge ->
            if (pending != null) {
                badge.text = "⬆ v${pending.versionName}"
                badge.setTextColor(if (p.isLight) p.pillInfoText else Color.parseColor("#E0F2FE"))
                AppUiPalette.applySurface(badge, R.drawable.bg_version_badge_update, p)
            } else {
                badge.text = "v$currentVer ✓"
                badge.setTextColor(if (p.isLight) p.pillDoneText else Color.parseColor("#68C9A6"))
                AppUiPalette.applySurface(badge, R.drawable.bg_version_badge, p)
            }
        }
    }

    private fun checkUpdatesOnStartupIfNeeded() {
        refreshVersionBadge()
        if (!BuildConfig.ENABLE_SELF_UPDATE) return
        if (!AppUpdateChecker.shouldRunSilentAutoCheck(this)) return
        AppUpdateChecker.checkForUpdateAsync(this, markChecked = true) { result ->
            if (result is UpdateCheckResult.UpdateAvailable) {
                latestAvailableUpdate = result.info
                refreshVersionBadge()
            }
        }
    }

    override fun checkForUpdatesInteractive() {
        if (!BuildConfig.ENABLE_SELF_UPDATE) {
            showAboutAppSheet()
            return
        }
        val currentVer = AppUpdateChecker.getCurrentVersionName(this)
        tvVersionBadge.text = "⏳ ..."
        AppUpdateChecker.checkForUpdateAsync(this, markChecked = true) { result ->
            when (result) {
                is UpdateCheckResult.UpdateAvailable -> {
                    latestAvailableUpdate = result.info
                    refreshVersionBadge()
                    showUpdateAvailableDialog(result.info)
                }
                is UpdateCheckResult.UpToDate -> {
                    latestAvailableUpdate = null
                    refreshVersionBadge()
                    val latestInfo = if (result.latestTag.isNotBlank()) " (${result.latestTag})" else ""
                    SupleSheetUi.showInfoSheet(
                        context = this,
                        title = "Aplikacja jest aktualna",
                        subtitle = "SupleWidget v$currentVer$latestInfo",
                        message = "Korzystasz z najnowszej opublikowanej wersji SupleWidget z GitHub Releases.",
                        titleIconRes = R.drawable.ic_ui_update,
                        titleIconTintHex = "#34D399"
                    )
                }
                is UpdateCheckResult.NoReleaseAvailable -> {
                    latestAvailableUpdate = null
                    refreshVersionBadge()
                    val msg = "Nie znaleziono jeszcze opublikowanego wydania w GitHub Releases (HTTP 404). Sprawdź zakładkę Releases lub poczekaj na zakończenie budowania w GitHub Actions."
                    SupleSheetUi.showInfoSheet(
                        context = this,
                        title = "Brak wydania do pobrania",
                        subtitle = "GitHub Releases • HTTP 404",
                        message = msg,
                        actions = listOf(
                            SheetAction("Otwórz Actions", SheetActionStyle.PRIMARY) {
                                openExternalUrl(AppUpdateChecker.ACTIONS_URL)
                            },
                            SheetAction("Zamknij", SheetActionStyle.SECONDARY)
                        )
                    )
                }
                is UpdateCheckResult.AccessError -> {
                    refreshVersionBadge()
                    SupleSheetUi.showInfoSheet(
                        context = this,
                        title = "Brak dostępu do GitHub",
                        subtitle = "Błąd połączenia",
                        message = result.message,
                        actions = listOf(
                            SheetAction("Otwórz Releases", SheetActionStyle.PRIMARY) {
                                openExternalUrl(AppUpdateChecker.RELEASES_URL)
                            },
                            SheetAction("Zamknij", SheetActionStyle.SECONDARY)
                        )
                    )
                }
                is UpdateCheckResult.Error -> {
                    refreshVersionBadge()
                    Toast.makeText(this, result.message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // =========================================================================
    // UPRAWNIENIA, WIDGETY I SKANER
    // =========================================================================

    private fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun hasAnyActiveHomeWidget(): Boolean {
        return try {
            val manager = AppWidgetManager.getInstance(this)
            val fullIds = manager.getAppWidgetIds(ComponentName(this, SupplementWidgetProvider::class.java))
            val compactIds = manager.getAppWidgetIds(ComponentName(this, CompactSupplementWidgetProvider::class.java))
            fullIds.isNotEmpty() || compactIds.isNotEmpty()
        } catch (_: Exception) {
            false
        }
    }

    override fun ensureNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission()) {
            mainSheets.showNotificationPermissionRationaleSheet(markOneTimePrompt = true) {
                requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    override fun maybePromptNotificationPermissionAfterFirstSupplement() {
        val settings = repo.getSettings()
        val shouldPrompt = DashboardOnboardingPolicy.shouldPromptNotificationPermission(
            sdkInt = Build.VERSION.SDK_INT,
            supplementCount = repo.getSupplements().size,
            notificationsEnabled = settings.notificationsEnabled,
            permissionGranted = hasNotificationPermission(),
            alreadyPrompted = repo.wasNotificationPermissionPromptShown()
        )
        if (shouldPrompt) {
            panelNotifOnboarding.visibility = View.GONE
            mainSheets.showNotificationPermissionRationaleSheet(markOneTimePrompt = true) {
                requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun updateWaterCardPlacement(placeBelowWelcome: Boolean, density: Float) {
        val targetParent: ViewGroup = if (placeBelowWelcome) emptyWaterSlot else heroSummaryRow
        if (panelWaterTracker.parent !== targetParent) {
            (panelWaterTracker.parent as? ViewGroup)?.removeView(panelWaterTracker)
            if (placeBelowWelcome) {
                panelWaterTracker.layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                )
                emptyWaterSlot.addView(panelWaterTracker)
            } else {
                panelWaterTracker.layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    1f
                ).apply {
                    marginStart = (10 * density).toInt()
                }
                heroSummaryRow.addView(panelWaterTracker)
            }
        }
        emptyWaterSlot.visibility = if (placeBelowWelcome) View.VISIBLE else View.GONE
    }

    override fun startBarcodeScan(onScanned: (String) -> Unit) {
        activeBarcodeCallback = onScanned
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            launchBarcodeScannerDirect()
        } else {
            requestCameraPermission.launch(Manifest.permission.CAMERA)
        }
    }

    private fun launchBarcodeScannerDirect() {
        val options = ScanOptions().apply {
            setDesiredBarcodeFormats(
                ScanOptions.EAN_13,
                ScanOptions.EAN_8,
                ScanOptions.UPC_A,
                ScanOptions.UPC_E,
                ScanOptions.CODE_128,
                ScanOptions.DATA_MATRIX
            )
            setPrompt("Nakieruj aparat na kod kreskowy z opakowania (głośność = latarka)")
            setBeepEnabled(true)
            setBarcodeImageEnabled(false)
            setOrientationLocked(true)
            setCaptureActivity(PortraitCaptureActivity::class.java)
        }
        barcodeScannerLauncher.launch(options)
    }

    // =========================================================================
    // ODSWIEZANIE PULPITU, MOTYWU I WIDGETOW
    // =========================================================================

    override fun refreshAll(rebuildSettingsTab: Boolean) {
        applyAppFestiveAtmosphere()
        val p = AppUiPalette.current

        val today = LocalDate.now()
        val settings = repo.getSettings()
        val supplements = repo.getSupplements()
        val supplementCount = supplements.size
        val hasAnySupps = DashboardOnboardingPolicy.shouldShowDashboardStats(supplementCount)
        val todaySummary = repo.getDaySummary(today, today)
        val streak = repo.getCurrentStreak(today)
        val best = repo.getBestStreak(today)
        val monthlyPct = repo.getMonthlyRegularityPercent(YearMonth.now(), today)
        val d = resources.displayMetrics.density

        val placeWaterBelowWelcome = DashboardOnboardingPolicy.shouldPlaceWaterBelowWelcome(
            supplementCount = supplementCount,
            waterTrackerEnabled = settings.waterTrackerEnabled
        )
        val showWidgetOnboarding = DashboardOnboardingPolicy.shouldShowAddWidgetCard(
            supplementCount = supplementCount,
            hasActiveWidget = hasAnyActiveHomeWidget(),
            dismissed = repo.isWidgetPromptDismissed()
        )
        val showNotifOnboarding = DashboardOnboardingPolicy.shouldShowNotificationPermissionCard(
            sdkInt = Build.VERSION.SDK_INT,
            supplementCount = supplementCount,
            notificationsEnabled = settings.notificationsEnabled,
            permissionGranted = hasNotificationPermission(),
            alreadyPrompted = repo.wasNotificationPermissionPromptShown()
        )

        val structureChanged = lastHasAnySupps != null && (
            lastHasAnySupps != hasAnySupps ||
                lastWaterVisible != settings.waterTrackerEnabled ||
                lastWidgetOnboardingVisible != showWidgetOnboarding ||
                lastNotifOnboardingVisible != showNotifOnboarding
            )
        if (structureChanged && activeTab == AppTab.HOME) {
            UiMotionHelper.beginLayoutTransition(homeContentContainer)
        }
        lastHasAnySupps = hasAnySupps
        lastWaterVisible = settings.waterTrackerEnabled
        lastWidgetOnboardingVisible = showWidgetOnboarding
        lastNotifOnboardingVisible = showNotifOnboarding

        updateWaterCardPlacement(placeWaterBelowWelcome, d)
        heroSummaryRow.visibility = if (hasAnySupps) View.VISIBLE else View.GONE
        heroProgressCardFrame.visibility = if (hasAnySupps) View.VISIBLE else View.GONE
        heroProgressCard.visibility = if (hasAnySupps) View.VISIBLE else View.GONE
        panelWidgetOnboarding.visibility = if (showWidgetOnboarding) View.VISIBLE else View.GONE
        panelNotifOnboarding.visibility = if (showNotifOnboarding) View.VISIBLE else View.GONE

        val ringSub = when {
            !hasAnySupps -> "Brak pozycji"
            todaySummary.isFrozen -> "Zamrożony"
            todaySummary.isDayOff -> "Dzień wolny"
            todaySummary.isFull -> "${todaySummary.completedDoses}/${todaySummary.requiredDoses} ✓"
            else -> "${todaySummary.completedDoses}/${todaySummary.requiredDoses} porcji"
        }
        val todayFraction = when {
            !hasAnySupps -> 0f
            todaySummary.requiredDoses <= 0 -> 1f
            else -> (todaySummary.completedDoses.toFloat() / todaySummary.requiredDoses.toFloat()).coerceIn(0f, 1f)
        }
        val todayPercent = (todayFraction * 100f).toInt().coerceIn(0, 100)

        ringDailyProgress.setProgressData(
            completedDoses = todaySummary.completedDoses,
            totalDoses = todaySummary.requiredDoses,
            subtitleText = ringSub,
            hasAnySupplements = hasAnySupps
        )
        odometerDailyPercent.setTextColor(p.textPrimary)
        odometerDailyPercent.setPercent(todayPercent)

        val freezesLeft = repo.getRemainingFreezesThisMonth(today)
        val travelOn = repo.isTravelModeEnabled()
        val todayFrozen = todaySummary.isFrozen || repo.isExplicitlyFrozen(today)
        val waterVisible = settings.waterTrackerEnabled

        val streakIconRes = if (todayFrozen || travelOn) R.drawable.ic_ui_snowflake else R.drawable.ic_ui_flame
        val streakIconTint = if (todayFrozen || travelOn) "#7DD3FC" else "#FB923C"
        SupleSheetUi.setCompoundIconStart(tvHeroStreak, streakIconRes, streakIconTint, sizeDp = 13, paddingDp = 5)
        SupleSheetUi.setCompoundIconStart(tvHeroBest, R.drawable.ic_ui_trophy, "#FBBF24", sizeDp = 13, paddingDp = 5)

        // Adaptacyjny układ górnego bloku: 2 kolumny z wodą lub pełna szerokość ze wyśrodkowaną kolumną statystyk
        if (waterVisible) {
            heroProgressCard.orientation = LinearLayout.VERTICAL
            heroProgressCard.gravity = Gravity.CENTER
            heroStreakBlock.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (4 * d).toInt() }
            heroStreakBlock.gravity = Gravity.CENTER
            tvHeroStreak.text = PolishDateLabels.formatDays(streak)
            tvHeroBest.text = "Rekord: ${PolishDateLabels.formatDays(best)}"
            tvHeroBest.visibility = View.VISIBLE
            tvHeroRegularity.text = "Miesiąc: $monthlyPct%"
            tvHeroRegularity.visibility = View.VISIBLE
        } else {
            heroProgressCard.orientation = LinearLayout.HORIZONTAL
            heroProgressCard.gravity = Gravity.CENTER_VERTICAL
            heroStreakBlock.layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            ).apply { marginStart = (14 * d).toInt() }
            heroStreakBlock.gravity = Gravity.CENTER
            tvHeroStreak.text = "${PolishDateLabels.formatDays(streak).uppercase()} PASSA"
            tvHeroBest.text = "Rekord: ${PolishDateLabels.formatDays(best)} • Miesiąc: $monthlyPct%"
            tvHeroBest.visibility = View.VISIBLE
            tvHeroRegularity.visibility = View.GONE
        }

        when {
            travelOn -> {
                ivStreakFreezeIcon.setImageResource(R.drawable.ic_ui_plane)
                ImageViewCompat.setImageTintList(ivStreakFreezeIcon, ColorStateList.valueOf(p.freezeBtnActiveText))
                tvStreakFreezeLabel.text = "Wyjazd"
                tvStreakFreezeLabel.setTextColor(p.freezeBtnActiveText)
                AppUiPalette.applySurface(btnStreakFreeze, R.drawable.bg_btn_freeze_active, p)
            }
            todayFrozen -> {
                ivStreakFreezeIcon.setImageResource(R.drawable.ic_ui_snowflake)
                ImageViewCompat.setImageTintList(ivStreakFreezeIcon, ColorStateList.valueOf(p.freezeBtnActiveText))
                tvStreakFreezeLabel.text = "Zamr."
                tvStreakFreezeLabel.setTextColor(p.freezeBtnActiveText)
                AppUiPalette.applySurface(btnStreakFreeze, R.drawable.bg_btn_freeze_active, p)
            }
            else -> {
                ivStreakFreezeIcon.setImageResource(R.drawable.ic_ui_snowflake)
                val idleTint = if (p.isLight) p.freezeBtnText else Color.parseColor("#BAE6FD")
                ImageViewCompat.setImageTintList(ivStreakFreezeIcon, ColorStateList.valueOf(idleTint))
                tvStreakFreezeLabel.text = "Zamroź ($freezesLeft)"
                tvStreakFreezeLabel.setTextColor(p.freezeBtnText)
                AppUiPalette.applySurface(btnStreakFreeze, R.drawable.bg_btn_freeze, p)
            }
        }

        val prevPct = lastKnownDailyPercent
        val prevCompleted = lastKnownCompletedDoses
        lastKnownDailyPercent = todayPercent
        lastKnownCompletedDoses = todaySummary.completedDoses
        val activeThemeNow = settings.effectiveThemeMode()
        if (prevCompleted != null && todaySummary.completedDoses > prevCompleted && hasAnySupps) {
            if (activeThemeNow == AppThemeMode.NEW_YEAR && settings.festiveAnimationsEnabled) {
                newYearFireworksBg.triggerCelebrationBurst(isFullDay = todaySummary.isFull)
            }
        }
        if (RingCelebrationBurstView.shouldTriggerFullDayBurst(prevPct, todayPercent, hasAnySupps)) {
            AppHaptics.perform(this, HapticEvent.FULL_DAY_CELEBRATION)
            ringCelebrationBurst.triggerBurst()
            if (activeThemeNow.isFestive && settings.festiveAnimationsEnabled) {
                if (activeThemeNow == AppThemeMode.NEW_YEAR) {
                    newYearFireworksBg.triggerCelebrationBurst(isFullDay = true)
                } else {
                    festiveSnowOverlay.triggerCelebrationBurst()
                }
            }
        }

        refreshVersionBadge()
        dashboardCardsRenderer.renderGroupCheckInBar(panelGroupCheckIn, groupCheckInButtonsContainer, today)
        dashboardCardsRenderer.renderBentoSupplements(bentoGridContainer, today)
        renderWaterTrackerCard(today)
        panelLast7Card.visibility = if (hasAnySupps) View.VISIBLE else View.GONE
        if (hasAnySupps) {
            historyTabController.populateLast7RingRow(last7Container, today)
        }
        dashboardCardsRenderer.renderStockPanel(panelStockCard, stockGridContainer, tvStockEmptyHint)

        when (activeTab) {
            AppTab.TOOLS -> toolsTabController.render(tabToolsContainer)
            AppTab.HISTORY -> historyTabController.render(tabHistoryContainer)
            AppTab.SETTINGS -> if (rebuildSettingsTab) renderSettingsTab()
            AppTab.HOME -> Unit
        }

        btnBottomAdd.alpha = 1f

        WidgetUpdater.updateAll(this)
    }

    override fun runThemeTransition(applyChange: () -> Unit) {
        UiMotionHelper.runThemeCrossFade(appRootContainer, applyChange)
    }

    override fun applyAppFestiveAtmosphere() {
        val s = repo.getSettings()
        val activeTheme = s.effectiveThemeMode()
        val p = AppUiPalette.forTheme(activeTheme)
        AppUiPalette.current = p

        // Paski systemowe (jasne z ciemnymi ikonami w trybie LIGHT, ciemne z jasnymi ikonami w pozostałych)
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = Color.TRANSPARENT
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = p.isLight
            isAppearanceLightNavigationBars = p.isLight
        }

        if (p.isLight) {
            appRootContainer.background = AppUiPalette.buildLightScreenBackground(p)
        } else {
            val bgRes = when (activeTheme) {
                AppThemeMode.WINTER -> R.drawable.bg_app_root_winter
                AppThemeMode.NEW_YEAR -> R.drawable.bg_app_root_new_year
                AppThemeMode.CHRISTMAS -> R.drawable.bg_app_root_christmas
                else -> R.drawable.bg_app_root
            }
            appRootContainer.setBackgroundResource(bgRes)
        }

        val isNewYearTheme = activeTheme == AppThemeMode.NEW_YEAR
        val heroBgRes = if (isNewYearTheme) R.drawable.bg_obsidian_panel_new_year else R.drawable.bg_obsidian_panel
        AppUiPalette.applySurface(heroProgressCard, heroBgRes, p)

        val secondaryPanelRes = obsidianPanelBgRes(activeTheme)
        AppUiPalette.applySurface(panelWidgetOnboarding, secondaryPanelRes, p)
        AppUiPalette.applySurface(panelNotifOnboarding, secondaryPanelRes, p)
        AppUiPalette.applySurface(panelGroupCheckIn, secondaryPanelRes, p)
        AppUiPalette.applySurface(panelLast7Card, secondaryPanelRes, p)
        AppUiPalette.applySurface(panelStockCard, secondaryPanelRes, p)
        AppUiPalette.applySurface(panelWaterTracker, R.drawable.bg_obsidian_water_card, p)

        // Nagłówek marki i teksty statyczne Pulpitu
        tvBrandSuple.setTextColor(p.textPrimary)
        tvBrandWidget.setTextColor(p.accentEmerald)

        AppUiPalette.applySurface(tvHeroStreak, R.drawable.bg_streak_badge, p)
        tvHeroStreak.setTextColor(p.streakBadgeText)
        tvHeroBest.setTextColor(if (p.isLight) p.textSecondary else Color.parseColor("#E2E8F0"))
        tvHeroRegularity.setTextColor(if (p.isLight) p.accentEmerald else Color.parseColor("#68C9A6"))

        ImageViewCompat.setImageTintList(ivWaterIcon, ColorStateList.valueOf(p.accentBlue))
        tvWaterTitle.setTextColor(if (p.isLight) p.textPrimary else Color.parseColor("#E0F2FE"))
        tvWaterGoalLink.setTextColor(if (p.isLight) p.accentBlue else Color.parseColor("#7DD3FC"))
        tvWaterSubtitle.setTextColor(p.textSecondary)
        tvWaterCreatineNote.setTextColor(if (p.isLight) p.accentBlue else Color.parseColor("#7DD3FC"))
        AppUiPalette.applySurface(btnWaterMinus, R.drawable.bg_sheet_btn_secondary, p)
        btnWaterMinus.setTextColor(if (p.isLight) p.onSecondaryButton else Color.parseColor("#CBD5E1"))
        AppUiPalette.applySurface(btnWaterAddStep, R.drawable.bg_sheet_btn_primary, p)
        btnWaterAddStep.setTextColor(p.onPrimaryButton)

        AppUiPalette.applySurface(flWidgetOnboardingIconWrap, R.drawable.bg_obsidian_icon_circle, p)
        ImageViewCompat.setImageTintList(ivWidgetOnboardingIcon, ColorStateList.valueOf(p.accentEmerald))
        tvWidgetOnboardingTitle.setTextColor(p.textPrimary)
        tvWidgetOnboardingDesc.setTextColor(p.textSecondary)
        AppUiPalette.applySurface(btnWidgetOnboardingClose, R.drawable.bg_sheet_close_btn, p)
        btnWidgetOnboardingClose.setTextColor(if (p.isLight) p.textSecondary else Color.parseColor("#CBD5E1"))
        AppUiPalette.applySurface(btnWidgetOnboardingAdd, R.drawable.bg_sheet_btn_primary, p)
        btnWidgetOnboardingAdd.setTextColor(p.onPrimaryButton)
        AppUiPalette.applySurface(btnWidgetOnboardingLater, R.drawable.bg_sheet_btn_secondary, p)
        btnWidgetOnboardingLater.setTextColor(if (p.isLight) p.onSecondaryButton else Color.parseColor("#CBD5E1"))

        AppUiPalette.applySurface(flNotifOnboardingIconWrap, R.drawable.bg_obsidian_icon_circle, p)
        ImageViewCompat.setImageTintList(ivNotifOnboardingIcon, ColorStateList.valueOf(p.accentBlue))
        tvNotifOnboardingTitle.setTextColor(p.textPrimary)
        tvNotifOnboardingDesc.setTextColor(p.textSecondary)
        AppUiPalette.applySurface(btnNotifOnboardingClose, R.drawable.bg_sheet_close_btn, p)
        btnNotifOnboardingClose.setTextColor(if (p.isLight) p.textSecondary else Color.parseColor("#CBD5E1"))
        AppUiPalette.applySurface(btnNotifOnboardingEnable, R.drawable.bg_sheet_btn_primary, p)
        btnNotifOnboardingEnable.setTextColor(p.onPrimaryButton)
        AppUiPalette.applySurface(btnNotifOnboardingLater, R.drawable.bg_sheet_btn_secondary, p)
        btnNotifOnboardingLater.setTextColor(if (p.isLight) p.onSecondaryButton else Color.parseColor("#CBD5E1"))

        tvGroupCheckinTitle.setTextColor(p.textPrimary)
        tvGroupCheckinHint.setTextColor(p.textSecondary)
        tvLast7Title.setTextColor(p.textPrimary)
        tvLast7Legend.setTextColor(if (p.isLight) p.textSecondary else Color.parseColor("#7C8FA6"))
        tvStockTitle.setTextColor(p.textPrimary)
        tvStockEmptyHint.setTextColor(p.textSecondary)

        // Dolny pasek nawigacji, przesuwna pigułka i okrągły przycisk +
        AppUiPalette.applySurface(bottomNavDock, R.drawable.bg_obsidian_dock, p)
        AppUiPalette.applySurface(bottomNavActivePill, R.drawable.bg_obsidian_dock_tab_active, p)
        AppUiPalette.applySurface(btnBottomAdd, R.drawable.bg_obsidian_dock_add, p)
        btnBottomAdd.setTextColor(p.onPrimaryButton)
        updateBottomNavAppearance(animatePill = false, bounceActiveIcon = false)

        val bottomSolidColor = when (activeTheme) {
            AppThemeMode.LIGHT -> p.screenBgBottom
            AppThemeMode.WINTER -> Color.parseColor("#FF060C15")
            AppThemeMode.NEW_YEAR -> Color.parseColor("#FF050811")
            AppThemeMode.CHRISTMAS -> Color.parseColor("#FF160910")
            else -> Color.parseColor("#FF04070E")
        }
        val bottomTransparentColor = bottomSolidColor and 0x00FFFFFF
        bottomNavScrimFade.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(bottomTransparentColor, bottomSolidColor)
        )
        bottomNavScrimSolid.setBackgroundColor(bottomSolidColor)

        ringDailyProgress.setLightTheme(p.isLight)
        odometerDailyPercent.setTextColor(p.textPrimary)
        ringCelebrationBurst.setLightTheme(p.isLight)
        festiveSnowOverlay.setLightBackgroundMode(p.isLight)
        liquidGlassHeroOverlay.configure(
            enabled = s.experimentalLiquidGlassEnabled,
            isLight = p.isLight
        )

        val animEnabled = s.festiveAnimationsEnabled
        if (FestiveSnowOverlayView.shouldResetPreviousOverlays(
                previousTheme = lastAppliedOverlayTheme,
                previousAnimationsEnabled = lastAppliedOverlayAnimEnabled,
                newTheme = activeTheme,
                newAnimationsEnabled = animEnabled
            )
        ) {
            festiveSnowOverlay.stopAndClearImmediately()
            newYearFireworksBg.stopAndClearImmediately()
        }
        lastAppliedOverlayTheme = activeTheme
        lastAppliedOverlayAnimEnabled = animEnabled

        val overlayState = FestiveSnowOverlayView.resolveOverlayState(activeTheme, animEnabled)
        newYearFireworksBg.setActive(overlayState.showNewYearFireworks)
        festiveSnowOverlay.configureFestiveMode(
            enabled = overlayState.showSnowOverlay,
            style = overlayState.snowStyle
        )
    }

    override fun triggerFestiveCelebrationBurst() {
        val s = repo.getSettings()
        if (!s.festiveAnimationsEnabled) return
        val activeTheme = s.effectiveThemeMode()
        if (activeTheme == AppThemeMode.NEW_YEAR) {
            newYearFireworksBg.triggerCelebrationBurst(isFullDay = false)
        } else if (activeTheme.isFestive) {
            festiveSnowOverlay.triggerCelebrationBurst()
        }
    }

    override fun obsidianPanelBgRes(theme: AppThemeMode): Int {
        return if (theme == AppThemeMode.NEW_YEAR) {
            R.drawable.bg_obsidian_panel_new_year_glass
        } else {
            R.drawable.bg_obsidian_panel
        }
    }

    private fun addWaterInteractive(deltaMl: Int) {
        val today = LocalDate.now()
        val s = repo.getSettings()
        val before = repo.getWaterIntakeMl(today)
        val after = repo.addWaterMl(deltaMl, today)
        if (before < s.waterDailyGoalMl && after >= s.waterDailyGoalMl) {
            AppHaptics.perform(this, HapticEvent.FULL_DAY_CELEBRATION)
            if (s.effectiveThemeMode().isFestive && s.festiveAnimationsEnabled) {
                triggerFestiveCelebrationBurst()
            }
            Toast.makeText(this, "Cel nawodnienia (${s.waterDailyGoalMl} ml) osiągnięty! ✓", Toast.LENGTH_SHORT).show()
        } else {
            AppHaptics.perform(this, HapticEvent.DOSE_CHECK)
        }
        renderWaterTrackerCard(today)
        WidgetUpdater.updateAll(this)
    }

    override fun renderWaterTrackerCard(today: LocalDate) {
        val p = AppUiPalette.current
        val s = repo.getSettings()
        if (!s.waterTrackerEnabled) {
            panelWaterTracker.visibility = View.GONE
            return
        }
        panelWaterTracker.visibility = View.VISIBLE

        val ml = repo.getWaterIntakeMl(today)
        val goal = s.waterDailyGoalMl.coerceAtLeast(1000)
        val step = s.waterStepMl.coerceIn(100, 500)
        val pct = ((ml * 100.0) / goal).toInt().coerceIn(0, 100)
        val reached = ml >= goal

        val hasCreatine = repo.getSupplements().any {
            it.isActiveOn(today) && SupplementInteractionEngine.detectTags(it).contains(IngredientTag.CREATINE)
        }
        tvWaterSubtitle.text = if (reached) {
            "Cel $goal ml • Osiągnięty ✓"
        } else {
            "Cel $goal ml • $pct%"
        }
        tvWaterCreatineNote.text = "+kreatyna"
        tvWaterCreatineNote.visibility = if (hasCreatine && !reached) View.VISIBLE else View.GONE
        tvWaterBadge.text = if (reached) "✓ $ml ml" else "$ml ml"
        tvWaterBadge.setTextColor(if (reached) p.accentEmerald else p.textPrimary)

        val waterDrawable = AppUiPalette.buildWaterProgressDrawable(this, reached, p)
        val availW = pbWaterProgress.width - pbWaterProgress.paddingLeft - pbWaterProgress.paddingRight
        val availH = pbWaterProgress.height - pbWaterProgress.paddingTop - pbWaterProgress.paddingBottom
        if (availW > 0 && availH > 0) {
            waterDrawable.setBounds(0, 0, availW, availH)
        }
        waterDrawable.level = (pct * 100).coerceIn(0, 10_000)
        pbWaterProgress.max = 100
        pbWaterProgress.progressDrawable = waterDrawable
        pbWaterProgress.progress = 0
        pbWaterProgress.progress = pct
        pbWaterProgress.invalidate()

        btnWaterAddStep.text = "+$step ml"
        btnWaterMinus.alpha = if (ml > 0) 1f else 0.4f
        btnWaterMinus.isEnabled = ml > 0
    }

    // =========================================================================
    // DELEGACJA DO WYDZIELONYCH KONTROLEROW I ARKUSZY
    // =========================================================================

    override fun renderSettingsTab() = settingsTabController.render(tabSettingsContainer)

    override fun populateLast7RingRow(container: LinearLayout, today: LocalDate) =
        historyTabController.populateLast7RingRow(container, today)

    override fun scrollToStockPanel() {
        if (activeTab != AppTab.HOME) {
            selectTab(AppTab.HOME)
        }
        mainScrollView.post {
            val targetView = if (panelStockCard.visibility == View.VISIBLE) panelStockCard else tvStockEmptyHint
            if (targetView.visibility == View.VISIBLE) {
                val d = resources.displayMetrics.density
                val targetY = (targetView.top - (12 * d).toInt()).coerceAtLeast(0)
                mainScrollView.smoothScrollTo(0, targetY)
                if (targetView === panelStockCard && UiMotionHelper.areAnimationsEnabled(this)) {
                    panelStockCard.animate().cancel()
                    panelStockCard.animate()
                        .scaleX(1.015f)
                        .scaleY(1.015f)
                        .setDuration(120L)
                        .setInterpolator(UiMotionHelper.EASE_OUT_EXPO)
                        .withEndAction {
                            panelStockCard.animate()
                                .scaleX(1f)
                                .scaleY(1f)
                                .setDuration(220L)
                                .setInterpolator(UiMotionHelper.EASE_SPRING_SOFT)
                                .start()
                        }
                        .start()
                }
            }
        }
    }

    override fun launchExportBackup(suggestedFilename: String, onSuccess: (() -> Unit)?) {
        pendingExportSuccessCallback = onSuccess
        exportBackupLauncher.launch(suggestedFilename)
    }

    override fun launchImportBackup() {
        importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
    }

    override fun showSupplementEditor(existing: SupplementItem?, anchorView: View?) =
        supplementEditorSheet.show(existing, anchorView)

    override fun showPinWidgetsSheet(anchorView: View?) = mainSheets.showPinWidgetsSheet(anchorView)

    override fun showWaterSettingsSheet(anchorView: View?, onChanged: () -> Unit) =
        mainSheets.showWaterSettingsSheet(anchorView, onChanged)

    override fun showBackupSheet(anchorView: View?) = settingsTabController.showBackupSheet(anchorView)

    override fun showInteractionsDialog() = toolsTabController.showInteractionsDialog()

    override fun showCyclesManagerSheet() = toolsTabController.showCyclesManagerSheet()

    override fun showWeeklySummaryDialog() = historyTabController.showWeeklySummaryDialog()

    override fun showDayDetailsSheet(date: LocalDate) = historyTabController.showDayDetailsSheet(date)

    override fun showAboutAppSheet(anchorView: View?) = settingsTabController.showAboutAppSheet(anchorView)

    override fun showAppUpdateSheet(anchorView: View?, onChanged: () -> Unit) =
        settingsTabController.showAppUpdateSheet(anchorView, onChanged)

    override fun showUpdateAvailableDialog(info: ReleaseUpdateInfo) = mainSheets.showUpdateAvailableDialog(info)

    override fun showResetLearnedTimesSheet() = settingsTabController.showResetLearnedTimesSheet()

    override fun showBundleContentsDialog(item: SupplementItem, anchorView: View?) =
        mainSheets.showBundleContentsDialog(item, anchorView)

    override fun showQuickStockRefillDialog(entry: StockDisplayEntry) = mainSheets.showQuickStockRefillDialog(entry)

    override fun showStreakFreezeDialog() = mainSheets.showStreakFreezeDialog()

    override fun showThemePickerSheet(anchorView: View?, onChanged: () -> Unit) =
        mainSheets.showThemePickerSheet(anchorView, onChanged)

    override fun showWidgetScaleSheet(anchorView: View?, onChanged: () -> Unit) =
        settingsTabController.showWidgetScaleSheet(anchorView, onChanged)

    override fun showReminderModeSheet(anchorView: View?, onChanged: () -> Unit) =
        settingsTabController.showReminderModeSheet(anchorView, onChanged)

    override fun openExternalUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "Nie znaleziono przeglądarki internetowej", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(this, "Nie udało się otworzyć linku w przeglądarce", Toast.LENGTH_SHORT).show()
        }
    }

    override fun pinWidget(providerClass: Class<*>, label: String) {
        val manager = AppWidgetManager.getInstance(this)
        val provider = ComponentName(this, providerClass)
        if (manager.isRequestPinAppWidgetSupported) {
            manager.requestPinAppWidget(provider, null, null)
        } else {
            Toast.makeText(
                this,
                "Przytrzymaj puste miejsce na pulpicie -> Widgety -> $label",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    companion object {
        private const val STATE_ACTIVE_TAB = "state_active_tab"
        internal const val PRIVACY_POLICY_URL = "https://kamilpio8888-hash.github.io/SupleWidget/privacy.html"
        internal const val TERMS_URL = "https://kamilpio8888-hash.github.io/SupleWidget/terms.html"
    }
}
