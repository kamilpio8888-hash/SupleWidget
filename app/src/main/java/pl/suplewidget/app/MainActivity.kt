package pl.suplewidget.app

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.DragEvent
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.material.bottomsheet.BottomSheetDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.ImageViewCompat
import java.time.LocalDate
import java.time.YearMonth
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import java.time.format.DateTimeFormatter

class MainActivity : AppCompatActivity() {

    private enum class AppTab { HOME, TOOLS, HISTORY, SETTINGS }

    private lateinit var repo: SupplementRepository

    private lateinit var appRootContainer: FrameLayout
    private lateinit var appContentColumn: FrameLayout
    private lateinit var mainScrollView: ScrollView
    private lateinit var tabScrollTools: ScrollView
    private lateinit var tabScrollHistory: ScrollView
    private lateinit var tabScrollSettings: ScrollView
    private lateinit var tabToolsContainer: LinearLayout
    private lateinit var tabHistoryContainer: LinearLayout
    private lateinit var tabSettingsContainer: LinearLayout
    private lateinit var bottomNavScrim: View
    private lateinit var bottomNavScrimFade: View
    private lateinit var bottomNavScrimSolid: View
    private lateinit var bottomNavDock: LinearLayout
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
    private var tvSettingsVersionBadge: TextView? = null

    private lateinit var heroSummaryRow: LinearLayout
    private lateinit var heroProgressCard: LinearLayout
    private lateinit var heroStreakBlock: LinearLayout
    private lateinit var panelWidgetOnboarding: LinearLayout
    private lateinit var btnWidgetOnboardingClose: TextView
    private lateinit var btnWidgetOnboardingAdd: AppCompatButton
    private lateinit var btnWidgetOnboardingLater: AppCompatButton
    private lateinit var emptyWaterSlot: FrameLayout
    private lateinit var newYearFireworksBg: NewYearFireworksView
    private lateinit var festiveSnowOverlay: FestiveSnowOverlayView
    private lateinit var tvVersionBadge: TextView
    private lateinit var ringDailyProgress: DailyProgressRingView
    private var lastKnownFullDay: Boolean? = null
    private var lastKnownCompletedDoses: Int? = null
    private lateinit var tvHeroStreak: TextView
    private lateinit var tvHeroBest: TextView
    private lateinit var tvHeroRegularity: TextView
    private lateinit var btnStreakFreeze: LinearLayout
    private lateinit var ivStreakFreezeIcon: ImageView
    private lateinit var tvStreakFreezeLabel: TextView
    private var latestAvailableUpdate: ReleaseUpdateInfo? = null

    private lateinit var panelGroupCheckIn: LinearLayout
    private lateinit var groupCheckInButtonsContainer: LinearLayout
    private lateinit var bentoGridContainer: LinearLayout
    private lateinit var panelWaterTracker: LinearLayout
    private lateinit var rowWaterHeader: LinearLayout
    private lateinit var tvWaterSubtitle: TextView
    private lateinit var tvWaterBadge: TextView
    private lateinit var pbWaterProgress: ProgressBar
    private lateinit var btnWaterMinus: AppCompatButton
    private lateinit var btnWaterAddStep: AppCompatButton

    private lateinit var panelLast7Card: LinearLayout
    private lateinit var last7Container: LinearLayout
    private lateinit var panelStockCard: LinearLayout
    private lateinit var stockGridContainer: LinearLayout
    private lateinit var tvStockEmptyHint: TextView
    private lateinit var btnBottomAdd: AppCompatButton

    private var displayedMonth: YearMonth = YearMonth.now()
    private val expandedBundleIds = mutableSetOf<String>()
    private var activeBarcodeCallback: ((String) -> Unit)? = null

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
    }

    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        try {
            val json = repo.exportToJson()
            contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
            }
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
            showConfirmImportBackupSheet(content)
        } catch (e: Exception) {
            Toast.makeText(this, "Błąd importu: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main)

        repo = SupplementRepository(this)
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
        handleLaunchIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(launchIntent: Intent?) {
        val rawDate = launchIntent?.getStringExtra(WidgetUpdater.EXTRA_OPEN_DAY_DATE) ?: return
        launchIntent.removeExtra(WidgetUpdater.EXTRA_OPEN_DAY_DATE)
        val parsed = try {
            LocalDate.parse(rawDate)
        } catch (_: Exception) {
            null
        } ?: return
        appRootContainer.post {
            showDayDetailsSheet(parsed)
        }
    }

    override fun onResume() {
        super.onResume()
        newYearFireworksBg.setPaused(false)
        festiveSnowOverlay.setPaused(false)
        refreshAll()
    }

    override fun onPause() {
        newYearFireworksBg.setPaused(true)
        festiveSnowOverlay.setPaused(true)
        super.onPause()
    }

    override fun onStop() {
        newYearFireworksBg.setPaused(true)
        festiveSnowOverlay.setPaused(true)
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
        val bottomPad = dockHeight + lastSysBottomInset + (36 * d).toInt()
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
        bottomNavDock.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            applyScrollBottomPadding()
        }
        ViewCompat.requestApplyInsets(appContentColumn)
    }

    private fun bindViews() {
        appRootContainer = findViewById(R.id.app_root_container)
        appContentColumn = findViewById(R.id.app_content_column)
        mainScrollView = findViewById(R.id.main_scroll_view)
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

        heroSummaryRow = findViewById(R.id.hero_summary_row)
        heroProgressCard = findViewById(R.id.hero_progress_card)
        heroStreakBlock = findViewById(R.id.hero_streak_block)
        panelWidgetOnboarding = findViewById(R.id.panel_widget_onboarding)
        btnWidgetOnboardingClose = findViewById(R.id.btn_widget_onboarding_close)
        btnWidgetOnboardingAdd = findViewById(R.id.btn_widget_onboarding_add)
        btnWidgetOnboardingLater = findViewById(R.id.btn_widget_onboarding_later)
        emptyWaterSlot = findViewById(R.id.empty_water_slot)
        newYearFireworksBg = findViewById(R.id.new_year_fireworks_bg)
        festiveSnowOverlay = findViewById(R.id.festive_snow_overlay)
        tvVersionBadge = findViewById(R.id.tv_version_badge)
        ringDailyProgress = findViewById(R.id.ring_daily_progress)
        tvHeroStreak = findViewById(R.id.tv_hero_streak)
        tvHeroBest = findViewById(R.id.tv_hero_best)
        tvHeroRegularity = findViewById(R.id.tv_hero_regularity)
        btnStreakFreeze = findViewById(R.id.btn_streak_freeze)
        ivStreakFreezeIcon = findViewById(R.id.iv_streak_freeze_icon)
        tvStreakFreezeLabel = findViewById(R.id.tv_streak_freeze_label)

        panelGroupCheckIn = findViewById(R.id.panel_group_checkin)
        groupCheckInButtonsContainer = findViewById(R.id.group_checkin_buttons_container)
        bentoGridContainer = findViewById(R.id.bento_grid_container)
        panelWaterTracker = findViewById(R.id.panel_water_tracker)
        rowWaterHeader = findViewById(R.id.row_water_header)
        tvWaterSubtitle = findViewById(R.id.tv_water_subtitle)
        tvWaterBadge = findViewById(R.id.tv_water_badge)
        pbWaterProgress = findViewById(R.id.pb_water_progress)
        btnWaterMinus = findViewById(R.id.btn_water_minus)
        btnWaterAddStep = findViewById(R.id.btn_water_add_step)

        panelLast7Card = findViewById(R.id.panel_last7_card)
        last7Container = findViewById(R.id.last7_container)
        panelStockCard = findViewById(R.id.panel_stock_card)
        stockGridContainer = findViewById(R.id.stock_grid_container)
        tvStockEmptyHint = findViewById(R.id.tv_stock_empty_hint)
        btnBottomAdd = findViewById(R.id.btn_bottom_add)
    }

    private fun selectTab(tab: AppTab) {
        if (activeTab == tab) {
            when (tab) {
                AppTab.HOME -> mainScrollView.smoothScrollTo(0, 0)
                AppTab.TOOLS -> tabScrollTools.smoothScrollTo(0, 0)
                AppTab.HISTORY -> tabScrollHistory.smoothScrollTo(0, 0)
                AppTab.SETTINGS -> tabScrollSettings.smoothScrollTo(0, 0)
            }
            return
        }
        activeTab = tab
        mainScrollView.visibility = if (tab == AppTab.HOME) View.VISIBLE else View.GONE
        tabScrollTools.visibility = if (tab == AppTab.TOOLS) View.VISIBLE else View.GONE
        tabScrollHistory.visibility = if (tab == AppTab.HISTORY) View.VISIBLE else View.GONE
        tabScrollSettings.visibility = if (tab == AppTab.SETTINGS) View.VISIBLE else View.GONE

        when (tab) {
            AppTab.HOME -> Unit
            AppTab.TOOLS -> renderToolsTab()
            AppTab.HISTORY -> renderHistoryTab()
            AppTab.SETTINGS -> renderSettingsTab()
        }
        updateBottomNavAppearance()
        applyScrollBottomPadding()
        HapticHelper.triggerClick(this)
    }

    private fun updateBottomNavAppearance() {
        val activeColor = Color.parseColor("#34D399")
        val inactiveColor = Color.parseColor("#94A3B8")
        val entries = listOf(
            Triple(AppTab.HOME, btnBottomHome, Pair(ivNavHome, tvNavHome)),
            Triple(AppTab.TOOLS, btnBottomTools, Pair(ivNavTools, tvNavTools)),
            Triple(AppTab.HISTORY, btnBottomCalendar, Pair(ivNavCalendar, tvNavCalendar)),
            Triple(AppTab.SETTINGS, btnBottomSettings, Pair(ivNavSettings, tvNavSettings))
        )
        entries.forEach { (tab, container, views) ->
            val isSelected = tab == activeTab
            val color = if (isSelected) activeColor else inactiveColor
            container.setBackgroundResource(if (isSelected) R.drawable.bg_obsidian_dock_tab_active else 0)
            ImageViewCompat.setImageTintList(views.first, ColorStateList.valueOf(color))
            views.second.setTextColor(color)
        }
    }

    private fun setupListeners() {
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
            HapticHelper.triggerClick(this)
            showPinWidgetsSheet()
        }
        val dismissWidgetOnboardingCard = {
            repo.setWidgetPromptDismissed(true)
            HapticHelper.triggerClick(this)
            panelWidgetOnboarding.visibility = View.GONE
        }
        btnWidgetOnboardingClose.setOnClickListener { dismissWidgetOnboardingCard() }
        btnWidgetOnboardingLater.setOnClickListener { dismissWidgetOnboardingCard() }

        btnBottomHome.setOnClickListener {
            selectTab(AppTab.HOME)
        }

        btnBottomAdd.setOnClickListener {
            if (repo.getSupplements().size >= SupplementRepository.MAX_SUPPLEMENTS) {
                Toast.makeText(this, "Osiągnięto limit ${SupplementRepository.MAX_SUPPLEMENTS} suplementów", Toast.LENGTH_SHORT).show()
            } else {
                showSupplementEditorDialog(null)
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
                HapticHelper.triggerClick(this)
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

    private fun refreshVersionBadge() {
        val currentVer = AppUpdateChecker.getCurrentVersionName(this)
        val pending = if (BuildConfig.ENABLE_SELF_UPDATE) latestAvailableUpdate else null
        val badges = listOfNotNull(tvVersionBadge, tvSettingsVersionBadge)
        badges.forEach { badge ->
            if (pending != null) {
                badge.text = "⬆ v${pending.versionName}"
                badge.setTextColor(Color.parseColor("#E0F2FE"))
                badge.setBackgroundResource(R.drawable.bg_version_badge_update)
            } else {
                badge.text = "v$currentVer ✓"
                badge.setTextColor(Color.parseColor("#34D399"))
                badge.setBackgroundResource(R.drawable.bg_version_badge)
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

    private fun checkForUpdatesInteractive() {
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

    private fun showUpdateAvailableDialog(info: ReleaseUpdateInfo) {
        if (!BuildConfig.ENABLE_SELF_UPDATE) return
        val currentVer = AppUpdateChecker.getCurrentVersionName(this)
        val sizeMb = if (info.assetSizeBytes > 0L) {
            String.format("%.1f MB", info.assetSizeBytes / (1024.0 * 1024.0))
        } else {
            ""
        }
        val notes = info.releaseNotes.take(400).ifBlank {
            "Nowa wersja jest gotowa do pobrania w przeglądarce i aktualizacji bez utraty danych."
        }
        val sub = "v$currentVer → v${info.versionName}" + (if (sizeMb.isNotBlank()) " • $sizeMb" else "")

        SupleSheetUi.showInfoSheet(
            context = this,
            title = "⬆ Nowa wersja SupleWidget",
            subtitle = sub,
            message = notes,
            actions = listOf(
                SheetAction("Pobierz APK", SheetActionStyle.PRIMARY) {
                    openExternalUrl(AppUpdateChecker.resolveDownloadUrl(info))
                },
                SheetAction("Strona wydania", SheetActionStyle.SECONDARY) {
                    openExternalUrl(AppUpdateChecker.resolveReleasePageUrl(info))
                },
                SheetAction("Później", SheetActionStyle.SECONDARY)
            )
        )
    }

    // =========================================================================
    // ZAMROZENIE PASSY (STREAK FREEZE & TRYB WYJAZDU)
    // =========================================================================

    private fun showStreakFreezeDialog() {
        val d = resources.displayMetrics.density
        val today = LocalDate.now()
        val yesterday = today.minusDays(1)
        val remaining = repo.getRemainingFreezesThisMonth(today)
        val todayFrozen = repo.isExplicitlyFrozen(today)
        val yesterdaySummary = repo.getDaySummary(yesterday, today)
        val yesterdayFrozen = repo.isExplicitlyFrozen(yesterday)
        val travelMode = repo.isTravelModeEnabled()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (6 * d).toInt())
        }

        val heroCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_bento_card_accent)
            setPadding((16 * d).toInt(), (14 * d).toInt(), (16 * d).toInt(), (14 * d).toInt())
        }
        heroCard.addView(
            SupleSheetUi.createIconBadge(this, R.drawable.ic_ui_snowflake, "#7DD3FC", sizeDp = 42)
        )
        val heroCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        heroCol.addView(TextView(this).apply {
            text = "Dostępne zamrożenia: $remaining / ${SupplementRepository.MAX_MONTHLY_FREEZES}"
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
        })
        heroCol.addView(TextView(this).apply {
            text = "Zamrożony dzień chroni Twoją passę i nie obniża miesięcznej regularności."
            textSize = 11.5f
            setTextColor(Color.parseColor("#BAE6FD"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (2 * d).toInt() }
        })
        heroCard.addView(heroCol)
        root.addView(heroCard)

        var dialogRef: BottomSheetDialog? = null

        val btnFreezeToday = AppCompatButton(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (44 * d).toInt()
            ).apply { topMargin = (12 * d).toInt() }
            text = if (todayFrozen) "Odmroź dzisiejszy dzień (zwróci zamrożenie)" else "Zamroź dzisiaj ($remaining dostępne)"
            textSize = 12.5f
            isAllCaps = false
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
            setBackgroundResource(if (todayFrozen) R.drawable.bg_btn_freeze_active else R.drawable.bg_btn_freeze)
            isEnabled = todayFrozen || remaining > 0
            alpha = if (isEnabled) 1f else 0.45f
            setOnClickListener {
                val nowFrozen = repo.toggleFreezeForDate(today)
                HapticHelper.triggerClick(this@MainActivity)
                refreshAll()
                dialogRef?.dismiss()
                Toast.makeText(
                    this@MainActivity,
                    if (nowFrozen) "Dzisiejszy dzień zamrożony — passa bezpieczna!" else "Odmrożono dzisiejszy dzień",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
        root.addView(btnFreezeToday)

        if (!yesterdaySummary.isFull && !yesterdaySummary.isDayOff) {
            val btnFreezeYesterday = AppCompatButton(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (42 * d).toInt()
                ).apply { topMargin = (8 * d).toInt() }
                text = if (yesterdayFrozen) "Odmroź wczorajszy dzień" else "Uratuj passę — zamroź wczoraj"
                textSize = 12.5f
                isAllCaps = false
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#E0F2FE"))
                setBackgroundResource(R.drawable.bg_sheet_btn_secondary)
                isEnabled = yesterdayFrozen || remaining > 0
                alpha = if (isEnabled) 1f else 0.45f
                setOnClickListener {
                    val nowFrozen = repo.toggleFreezeForDate(yesterday)
                    HapticHelper.triggerClick(this@MainActivity)
                    refreshAll()
                    dialogRef?.dismiss()
                    Toast.makeText(
                        this@MainActivity,
                        if (nowFrozen) "Wczorajszy dzień zamrożony — passa uratowana!" else "Odmrożono wczorajszy dzień",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            root.addView(btnFreezeYesterday)
        }

        val travelGroup = SupleSheetUi.createGroupCard(this, "Dłuższa przerwa").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        val (travelRow, _) = SupleSheetUi.createToggleRow(
            context = this,
            title = "Tryb wyjazdu / choroby",
            subtitle = "Automatycznie pauzuje passę aż do powrotu",
            checked = travelMode,
            iconRes = R.drawable.ic_ui_plane,
            iconTintHex = "#38BDF8"
        ) { checked ->
            repo.setTravelMode(checked, today)
            HapticHelper.triggerClick(this@MainActivity)
            refreshAll()
            Toast.makeText(
                this@MainActivity,
                if (checked) "Tryb wyjazdu włączony — passa wstrzymana" else "Tryb wyjazdu wyłączony — wracamy do passy!",
                Toast.LENGTH_SHORT
            ).show()
        }
        travelGroup.addView(travelRow)
        root.addView(travelGroup)

        val dialog = SupleSheetUi.createSheet(
            context = this,
            title = "Zamrożenie passy",
            subtitle = "Ochrona serii i tryb wyjazdu",
            bodyView = root,
            actions = listOf(SheetAction("Gotowe", SheetActionStyle.PRIMARY)),
            titleIconRes = R.drawable.ic_ui_snowflake,
            titleIconTintHex = "#7DD3FC"
        )
        dialogRef = dialog
        dialog.show()
    }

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

    private fun ensureNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission()) {
            showNotificationPermissionRationaleSheet(markOneTimePrompt = true)
        }
    }

    private fun maybePromptNotificationPermissionAfterFirstSupplement() {
        val settings = repo.getSettings()
        val shouldPrompt = DashboardOnboardingPolicy.shouldPromptNotificationPermission(
            sdkInt = Build.VERSION.SDK_INT,
            supplementCount = repo.getSupplements().size,
            notificationsEnabled = settings.notificationsEnabled,
            permissionGranted = hasNotificationPermission(),
            alreadyPrompted = repo.wasNotificationPermissionPromptShown()
        )
        if (shouldPrompt) {
            showNotificationPermissionRationaleSheet(markOneTimePrompt = true)
        }
    }

    private fun showNotificationPermissionRationaleSheet(markOneTimePrompt: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || hasNotificationPermission()) return
        if (isFinishing || isDestroyed) return
        if (markOneTimePrompt) {
            repo.setNotificationPermissionPromptShown(true)
        }
        val d = resources.displayMetrics.density
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (4 * d).toInt(), (16 * d).toInt(), (6 * d).toInt())
        }
        val infoRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_obsidian_panel)
            setPadding((12 * d).toInt(), (12 * d).toInt(), (12 * d).toInt(), (12 * d).toInt())
        }
        val iconCircle = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams((38 * d).toInt(), (38 * d).toInt()).apply {
                marginEnd = (12 * d).toInt()
            }
            setBackgroundResource(R.drawable.bg_obsidian_icon_circle)
            addView(ImageView(this@MainActivity).apply {
                layoutParams = FrameLayout.LayoutParams((19 * d).toInt(), (19 * d).toInt(), Gravity.CENTER)
                setImageResource(R.drawable.ic_ui_bell)
                ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(Color.parseColor("#38BDF8")))
            })
        }
        infoRow.addView(iconCircle)
        infoRow.addView(TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            text = "SupleWidget może wysyłać krótkie przypomnienia o dawkach suplementów z możliwością odhaczenia prosto z paska powiadomień."
            textSize = 13f
            setTextColor(Color.parseColor("#E2E8F0"))
            setLineSpacing(0f, 1.25f)
        })
        body.addView(infoRow)
        body.addView(TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (10 * d).toInt() }
            text = "Powiadomienia możesz w każdej chwili włączyć lub wyłączyć w zakładce Ustawienia."
            textSize = 11.5f
            setTextColor(Color.parseColor("#94A3B8"))
        })

        SupleSheetUi.createSheet(
            context = this,
            title = "Przypomnienia o dawkach",
            subtitle = "Pomagają nie pominąć żadnej porcji suplementów",
            bodyView = body,
            actions = listOf(
                SheetAction("Włącz", SheetActionStyle.PRIMARY) {
                    requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                },
                SheetAction("Nie teraz", SheetActionStyle.SECONDARY)
            )
        ).show()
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

    private fun startBarcodeScan(onScanned: (String) -> Unit) {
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

    private fun refreshAll(rebuildSettingsTab: Boolean = true) {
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
        updateWaterCardPlacement(placeWaterBelowWelcome, d)
        heroSummaryRow.visibility = if (hasAnySupps) View.VISIBLE else View.GONE
        heroProgressCard.visibility = if (hasAnySupps) View.VISIBLE else View.GONE

        val showWidgetOnboarding = DashboardOnboardingPolicy.shouldShowAddWidgetCard(
            supplementCount = supplementCount,
            hasActiveWidget = hasAnyActiveHomeWidget(),
            dismissed = repo.isWidgetPromptDismissed()
        )
        panelWidgetOnboarding.visibility = if (showWidgetOnboarding) View.VISIBLE else View.GONE

        val ringSub = when {
            !hasAnySupps -> "Brak pozycji"
            todaySummary.isFrozen -> "❄️ Zamrożony"
            todaySummary.isDayOff -> "Dzień wolny"
            todaySummary.isFull -> "${todaySummary.completedDoses}/${todaySummary.requiredDoses} ✓"
            else -> "${todaySummary.completedDoses}/${todaySummary.requiredDoses} porcji"
        }
        ringDailyProgress.setProgressData(
            completedDoses = todaySummary.completedDoses,
            totalDoses = todaySummary.requiredDoses,
            subtitleText = ringSub,
            hasAnySupplements = hasAnySupps
        )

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
            ).apply { topMargin = (8 * d).toInt() }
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
            ).apply { marginStart = (16 * d).toInt() }
            heroStreakBlock.gravity = Gravity.CENTER
            tvHeroStreak.text = "${PolishDateLabels.formatDays(streak).uppercase()} PASSA"
            tvHeroBest.text = "Rekord: ${PolishDateLabels.formatDays(best)} • Miesiąc: $monthlyPct%"
            tvHeroBest.visibility = View.VISIBLE
            tvHeroRegularity.visibility = View.GONE
        }

        when {
            travelOn -> {
                ivStreakFreezeIcon.setImageResource(R.drawable.ic_ui_plane)
                ImageViewCompat.setImageTintList(ivStreakFreezeIcon, ColorStateList.valueOf(Color.parseColor("#E0F2FE")))
                tvStreakFreezeLabel.text = "Wyjazd"
                btnStreakFreeze.setBackgroundResource(R.drawable.bg_btn_freeze_active)
            }
            todayFrozen -> {
                ivStreakFreezeIcon.setImageResource(R.drawable.ic_ui_snowflake)
                ImageViewCompat.setImageTintList(ivStreakFreezeIcon, ColorStateList.valueOf(Color.parseColor("#E0F2FE")))
                tvStreakFreezeLabel.text = "Zamr."
                btnStreakFreeze.setBackgroundResource(R.drawable.bg_btn_freeze_active)
            }
            else -> {
                ivStreakFreezeIcon.setImageResource(R.drawable.ic_ui_snowflake)
                ImageViewCompat.setImageTintList(ivStreakFreezeIcon, ColorStateList.valueOf(Color.parseColor("#BAE6FD")))
                tvStreakFreezeLabel.text = "Zamroź ($freezesLeft)"
                btnStreakFreeze.setBackgroundResource(R.drawable.bg_btn_freeze)
            }
        }

        applyAppFestiveAtmosphere()

        val wasFullBefore = lastKnownFullDay
        val prevCompleted = lastKnownCompletedDoses
        lastKnownFullDay = todaySummary.isFull
        lastKnownCompletedDoses = todaySummary.completedDoses
        val activeThemeNow = settings.effectiveThemeMode()
        if (prevCompleted != null && todaySummary.completedDoses > prevCompleted && hasAnySupps) {
            if (activeThemeNow == AppThemeMode.NEW_YEAR && settings.festiveAnimationsEnabled) {
                newYearFireworksBg.triggerCelebrationBurst(isFullDay = todaySummary.isFull)
            }
        }
        if (wasFullBefore == false && todaySummary.isFull && hasAnySupps) {
            if (activeThemeNow.isFestive && settings.festiveAnimationsEnabled) {
                festiveSnowOverlay.triggerCelebrationBurst()
            }
        }

        refreshVersionBadge()
        renderGroupCheckInBar(today)
        renderBentoSupplements(today)
        renderWaterTrackerCard(today)
        panelLast7Card.visibility = if (hasAnySupps) View.VISIBLE else View.GONE
        if (hasAnySupps) {
            renderLast7Days(today)
        }
        renderStockPanel()

        when (activeTab) {
            AppTab.TOOLS -> renderToolsTab()
            AppTab.HISTORY -> renderHistoryTab()
            AppTab.SETTINGS -> if (rebuildSettingsTab) renderSettingsTab()
            AppTab.HOME -> Unit
        }

        btnBottomAdd.alpha = 1f

        WidgetUpdater.updateAll(this)
    }

    private fun applyAppFestiveAtmosphere() {
        val s = repo.getSettings()
        val activeTheme = s.effectiveThemeMode()
        val bgRes = when (activeTheme) {
            AppThemeMode.WINTER -> R.drawable.bg_app_root_winter
            AppThemeMode.NEW_YEAR -> R.drawable.bg_app_root_new_year
            AppThemeMode.CHRISTMAS -> R.drawable.bg_app_root_christmas
            else -> R.drawable.bg_app_root
        }
        appRootContainer.setBackgroundResource(bgRes)
        val isNewYearTheme = activeTheme == AppThemeMode.NEW_YEAR
        heroProgressCard.setBackgroundResource(
            if (isNewYearTheme) {
                R.drawable.bg_obsidian_panel_new_year
            } else {
                R.drawable.bg_obsidian_panel
            }
        )
        val secondaryPanelRes = obsidianPanelBgRes(activeTheme)
        panelWidgetOnboarding.setBackgroundResource(secondaryPanelRes)
        panelLast7Card.setBackgroundResource(secondaryPanelRes)
        panelStockCard.setBackgroundResource(secondaryPanelRes)

        val bottomSolidColor = when (activeTheme) {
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

        val isNewYear = activeTheme == AppThemeMode.NEW_YEAR
        val animEnabled = s.festiveAnimationsEnabled
        newYearFireworksBg.setActive(isNewYear && animEnabled)

        val enableForegroundSnow = (activeTheme == AppThemeMode.WINTER || activeTheme == AppThemeMode.CHRISTMAS) && animEnabled
        val overlayStyle = when (activeTheme) {
            AppThemeMode.NEW_YEAR -> FestiveSnowOverlayView.OverlayStyle.NEW_YEAR_SPARKLES
            AppThemeMode.CHRISTMAS -> FestiveSnowOverlayView.OverlayStyle.CHRISTMAS_LIGHTS
            else -> FestiveSnowOverlayView.OverlayStyle.WINTER_SNOW
        }
        festiveSnowOverlay.configureFestiveMode(
            enabled = enableForegroundSnow,
            style = overlayStyle
        )
    }

    private fun obsidianPanelBgRes(theme: AppThemeMode = repo.getSettings().effectiveThemeMode()): Int {
        return if (theme == AppThemeMode.NEW_YEAR) {
            R.drawable.bg_obsidian_panel_new_year_glass
        } else {
            R.drawable.bg_obsidian_panel
        }
    }

    // =========================================================================
    // ODHACZANIE GRUPOWE (PORY DNIA)
    // =========================================================================

    private fun renderGroupCheckInBar(today: LocalDate) {
        val settings = repo.getSettings()
        if (!settings.groupCheckInEnabled) {
            panelGroupCheckIn.visibility = View.GONE
            return
        }

        val statuses = repo.getTimeBlockStatuses(today)
        if (statuses.isEmpty()) {
            panelGroupCheckIn.visibility = View.GONE
            return
        }

        panelGroupCheckIn.visibility = View.VISIBLE
        groupCheckInButtonsContainer.removeAllViews()
        val d = resources.displayMetrics.density
        val nextPendingBlock = statuses.firstOrNull { !it.isCompleted }?.block

        statuses.forEachIndexed { idx, status ->
            val isNext = status.block == nextPendingBlock
            val bgRes = when {
                status.isCompleted -> R.drawable.bg_group_chip_done
                isNext -> R.drawable.bg_group_chip_next
                else -> R.drawable.bg_group_chip_pending
            }

            val chip = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = (6 * d).toInt()
                }
                setBackgroundResource(bgRes)
                setPadding((8 * d).toInt(), (8 * d).toInt(), (8 * d).toInt(), (8 * d).toInt())
                setOnClickListener {
                    if (status.isCompleted) {
                        repo.undoTimeBlock(status.block, today)
                        HapticHelper.triggerClick(this@MainActivity)
                        Toast.makeText(
                            this@MainActivity,
                            "Cofnięto: ${status.block.emoji} ${status.block.label}",
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        val updatedIds = repo.checkInTimeBlock(status.block, today)
                        HapticHelper.triggerClick(this@MainActivity)
                        updatedIds.forEach {
                            NotificationHelper.cancelAllForSupplement(this@MainActivity, it)
                        }
                        AlarmScheduler.scheduleAll(this@MainActivity)
                        Toast.makeText(
                            this@MainActivity,
                            "Zaliczono: ${status.block.emoji} ${status.block.label} ✓",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    refreshAll()
                }
            }

            chip.addView(TextView(this).apply {
                text = "${status.block.emoji} ${status.block.shortLabel}"
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(
                    when {
                        status.isCompleted -> Color.parseColor("#34D399")
                        isNext -> Color.parseColor("#F8FAFC")
                        else -> Color.parseColor("#CBD5E1")
                    }
                )
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })

            chip.addView(TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (2 * d).toInt() }
                text = if (status.isCompleted) {
                    "✓ Zaliczone"
                } else {
                    "Zalicz (${status.doneCount}/${status.totalCount})"
                }
                textSize = 10f
                setTextColor(
                    when {
                        status.isCompleted -> Color.parseColor("#6EE7B7")
                        isNext -> Color.parseColor("#38BDF8")
                        else -> Color.parseColor("#94A3B8")
                    }
                )
                maxLines = 1
            })

            groupCheckInButtonsContainer.addView(chip)
        }
    }

    // =========================================================================
    // 2x2 FLUID BENTO GRID
    // =========================================================================

    private fun renderBentoSupplements(today: LocalDate) {
        bentoGridContainer.removeAllViews()
        val supplements = repo.getSupplements()
        val totalCount = supplements.size
        val d = resources.displayMetrics.density

        if (supplements.isEmpty()) {
            renderOnboardingWelcomeCard()
            return
        }

        supplements.chunked(2).forEachIndexed { rowIdx, pair ->
            // Linia podzialu: kafelki 1-4 trafiaja na widget, reszta bez limitu ponizej
            if (rowIdx == 2 && totalCount > SupplementRepository.WIDGET_MAX_SLOTS) {
                val dividerRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        topMargin = (16 * d).toInt()
                        bottomMargin = (4 * d).toInt()
                    }
                }
                dividerRow.addView(View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, (1 * d).toInt(), 1f)
                    setBackgroundColor(Color.parseColor("#3394A3B8"))
                })
                dividerRow.addView(TextView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        marginStart = (8 * d).toInt()
                        marginEnd = (8 * d).toInt()
                    }
                    text = "NA WIDGECIE (1–4) ▲ / W APLIKACJI ▼"
                    textSize = 9.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#94A3B8"))
                    setBackgroundResource(R.drawable.bg_pill_neutral)
                    setPadding((9 * d).toInt(), (3 * d).toInt(), (9 * d).toInt(), (3 * d).toInt())
                })
                dividerRow.addView(View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, (1 * d).toInt(), 1f)
                    setBackgroundColor(Color.parseColor("#3394A3B8"))
                })
                bentoGridContainer.addView(dividerRow)
            }

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                isBaselineAligned = false
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (rowIdx > 0) topMargin = (12 * d).toInt()
                }
            }

            pair.forEachIndexed { colIdx, item ->
                val globalIdx = rowIdx * 2 + colIdx
                val card = buildBentoCard(item, globalIdx, totalCount, today, pair.size == 1, colIdx == 0)
                row.addView(card)
            }
            bentoGridContainer.addView(row)
        }

        if (totalCount > 1) {
            bentoGridContainer.addView(TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (9 * d).toInt() }
                text = "Przytrzymaj i przeciągnij kartę, aby zmienić kolejność na widgecie"
                textSize = 10.5f
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#64748B"))
            })
        }
    }

    private fun renderOnboardingWelcomeCard() {
        val d = resources.displayMetrics.density
        val welcomeCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_obsidian_welcome_card)
            setPadding((16 * d).toInt(), (16 * d).toInt(), (16 * d).toInt(), (16 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        welcomeCard.addView(TextView(this).apply {
            text = "SZYBKI START"
            textSize = 10f
            gravity = Gravity.CENTER_VERTICAL
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#34D399"))
            setBackgroundResource(R.drawable.bg_version_badge)
            setPadding((9 * d).toInt(), (3 * d).toInt(), (9 * d).toInt(), (3 * d).toInt())
            SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_sparkles, "#34D399", sizeDp = 12, paddingDp = 4)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        })

        welcomeCard.addView(TextView(this).apply {
            text = "Wybierz zestaw startowy"
            textSize = 19f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (10 * d).toInt() }
        })

        welcomeCard.addView(TextView(this).apply {
            text = "Włącz gotowy szablon jednym kliknięciem (później możesz dowolnie edytować i usuwać pozycje) albo dodaj własny suplement ze skanerem EAN."
            textSize = 12f
            setLineSpacing(2 * d, 1.0f)
            setTextColor(Color.parseColor("#94A3B8"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (4 * d).toInt(); bottomMargin = (12 * d).toInt() }
        })

        StarterTemplates.ALL.forEachIndexed { idx, tpl ->
            val tplCard = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.bg_obsidian_template_card)
                setPadding((12 * d).toInt(), (11 * d).toInt(), (12 * d).toInt(), (11 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (idx > 0) topMargin = (9 * d).toInt()
                }
                setOnClickListener {
                    repo.applyStarterTemplate(tpl)
                    HapticHelper.triggerClick(this@MainActivity)
                    AlarmScheduler.scheduleAll(this@MainActivity)
                    refreshAll()
                    Toast.makeText(
                        this@MainActivity,
                        "Włączono zestaw „${tpl.title}” ✓",
                        Toast.LENGTH_SHORT
                    ).show()
                    maybePromptNotificationPermissionAfterFirstSupplement()
                }
            }

            tplCard.addView(TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams((38 * d).toInt(), (38 * d).toInt()).apply {
                    marginEnd = (11 * d).toInt()
                }
                gravity = Gravity.CENTER
                text = tpl.emoji
                textSize = 17f
                setBackgroundResource(R.drawable.bg_bento_icon_badge)
            })

            val txtCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = (8 * d).toInt()
                }
            }
            txtCol.addView(TextView(this).apply {
                text = tpl.title
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#F8FAFC"))
            })
            txtCol.addView(TextView(this).apply {
                text = tpl.summary
                textSize = 11f
                setLineSpacing(1.5f * d, 1.0f)
                setTextColor(Color.parseColor("#94A3B8"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (2 * d).toInt() }
            })
            tplCard.addView(txtCol)

            tplCard.addView(TextView(this).apply {
                text = "Włącz ›"
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#34D399"))
                setBackgroundResource(R.drawable.bg_version_badge)
                setPadding((8 * d).toInt(), (4 * d).toInt(), (8 * d).toInt(), (4 * d).toInt())
            })

            welcomeCard.addView(tplCard)
        }

        welcomeCard.addView(AppCompatButton(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (42 * d).toInt()
            ).apply { topMargin = (14 * d).toInt() }
            text = "+ Dodaj własny ręcznie"
            textSize = 13f
            isAllCaps = false
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#E2E8F0"))
            setBackgroundResource(R.drawable.bg_sheet_btn_secondary)
            setOnClickListener {
                showSupplementEditorDialog(null)
            }
        })

        bentoGridContainer.addView(welcomeCard)
    }

    private fun buildBentoCard(
        item: SupplementItem,
        index: Int,
        totalCount: Int,
        today: LocalDate,
        isSingleInRow: Boolean,
        isLeft: Boolean
    ): View {
        val d = resources.displayMetrics.density
        val settings = repo.getSettings()
        val activeToday = item.isActiveOn(today)
        val count = repo.getCount(item.id, today)
        val target = item.targetPerDay
        val isDone = activeToday && count >= target
        val isPartial = activeToday && count > 0 && !isDone
        val isDueNow = activeToday && !isDone && repo.isDoseDueNow(item, count, today)
        val showDueGlow = settings.visualDueHighlightEnabled && isDueNow

        val bgRes = when {
            !activeToday -> R.drawable.bg_obsidian_panel
            isDone -> R.drawable.bg_obsidian_card_done
            showDueGlow -> R.drawable.bg_obsidian_card_due
            isPartial -> R.drawable.bg_obsidian_card_partial
            else -> R.drawable.bg_obsidian_card_pending
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.MATCH_PARENT,
                1f
            ).apply {
                if (!isSingleInRow) {
                    if (isLeft) marginEnd = (6 * d).toInt() else marginStart = (6 * d).toInt()
                }
            }
            setBackgroundResource(bgRes)
            setPadding((15 * d).toInt(), (14 * d).toInt(), (15 * d).toInt(), (14 * d).toInt())
            alpha = if (activeToday) 1f else 0.58f
            setOnClickListener {
                if (!activeToday) return@setOnClickListener
                if (target > 1) {
                    if (count < target) {
                        val updated = repo.setCount(item.id, count + 1, today)
                        HapticHelper.triggerClick(this@MainActivity)
                        NotificationHelper.cancelAllForSupplement(this@MainActivity, item.id)
                        AlarmScheduler.scheduleAll(this@MainActivity)
                        refreshAll()
                        if (updated < target) {
                            Toast.makeText(
                                this@MainActivity,
                                "${item.name}: potwierdzono $updated/$target (zostało ${target - updated}×)",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    } else {
                        Toast.makeText(
                            this@MainActivity,
                            "${item.name}: komplet $target/$target ✓ (użyj − lub stuknij dawkę, aby cofnąć)",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                } else {
                    repo.cycleDose(item.id, today)
                    HapticHelper.triggerClick(this@MainActivity)
                    NotificationHelper.cancelAllForSupplement(this@MainActivity, item.id)
                    AlarmScheduler.scheduleAll(this@MainActivity)
                    refreshAll()
                }
            }
            if (totalCount > 1) {
                setOnLongClickListener { v ->
                    HapticHelper.triggerClick(this@MainActivity)
                    val clip = ClipData.newPlainText("supplement_id", item.id)
                    val shadow = View.DragShadowBuilder(v)
                    val started = v.startDragAndDrop(clip, shadow, item.id, 0)
                    if (started) {
                        v.alpha = 0.25f
                    }
                    true
                }

                setOnDragListener { v, event ->
                    val draggedId = event.localState as? String
                    val restAlpha = if (activeToday) 1f else 0.58f
                    when (event.action) {
                        DragEvent.ACTION_DRAG_STARTED -> true
                        DragEvent.ACTION_DRAG_ENTERED -> {
                            if (draggedId != null && draggedId != item.id) {
                                v.setBackgroundResource(R.drawable.bg_tile_drop_target)
                                v.animate().scaleX(1.03f).scaleY(1.03f).setDuration(110).start()
                            }
                            true
                        }
                        DragEvent.ACTION_DRAG_EXITED -> {
                            v.setBackgroundResource(bgRes)
                            v.animate().scaleX(1f).scaleY(1f).setDuration(110).start()
                            true
                        }
                        DragEvent.ACTION_DROP -> {
                            v.setBackgroundResource(bgRes)
                            v.scaleX = 1f
                            v.scaleY = 1f
                            val droppedId = draggedId
                                ?: event.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
                            if (droppedId != null && droppedId != item.id) {
                                if (repo.moveSupplementToIndex(droppedId, index)) {
                                    HapticHelper.triggerClick(this@MainActivity)
                                    refreshAll()
                                }
                            }
                            true
                        }
                        DragEvent.ACTION_DRAG_ENDED -> {
                            v.setBackgroundResource(bgRes)
                            v.scaleX = 1f
                            v.scaleY = 1f
                            v.alpha = restAlpha
                            true
                        }
                        else -> true
                    }
                }
            }
        }

        // Gorny wiersz: ikona 3D + edycja
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val iconView = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (36 * d).toInt())
            setImageResource(SupplementIcons.drawableForIcon(item.icon))
        }

        val spacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        }

        val btnEdit = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (36 * d).toInt())
            gravity = Gravity.CENTER
            text = "✎"
            textSize = 15f
            setTextColor(Color.parseColor("#94A3B8"))
            setBackgroundResource(R.drawable.bg_circle_btn)
            setOnClickListener { showSupplementEditorDialog(item) }
        }

        topRow.addView(iconView)
        topRow.addView(spacer)
        if (showDueGlow) {
            val duePill = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.bg_due_now_pill)
                setPadding((6 * d).toInt(), (3 * d).toInt(), (7 * d).toInt(), (3 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (5 * d).toInt() }
            }
            val dotAnim = ProgressBar(this).apply {
                layoutParams = LinearLayout.LayoutParams((10 * d).toInt(), (10 * d).toInt()).apply {
                    marginEnd = (3 * d).toInt()
                }
                isIndeterminate = true
                indeterminateDrawable = ContextCompat.getDrawable(this@MainActivity, R.drawable.avd_due_pulse_dot)
                background = null
            }
            duePill.addView(dotAnim)
            duePill.addView(TextView(this).apply {
                text = "TERAZ"
                textSize = 9.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#1C1003"))
                includeFontPadding = false
            })
            topRow.addView(duePill)
        }
        val isMultiBundle = item.isMultiItemBundle()
        if (isMultiBundle) {
            val badgeBundle = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (5 * d).toInt() }
                text = if (showDueGlow) "${item.bundledItems.size}" else "${item.bundledItems.size} w 1"
                textSize = 10f
                gravity = Gravity.CENTER_VERTICAL
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#7DD3FC"))
                setBackgroundResource(R.drawable.bg_pill_neutral)
                setPadding((7 * d).toInt(), (3 * d).toInt(), (7 * d).toInt(), (3 * d).toInt())
                SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_package, "#7DD3FC", sizeDp = 11, paddingDp = 4)
                setOnClickListener { showBundleContentsDialog(item) }
            }
            topRow.addView(badgeBundle)
        }
        topRow.addView(btnEdit)
        card.addView(topRow)



        // Nazwa
        card.addView(TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * d).toInt() }
            text = item.name
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })

        // Podpis dawki lub rozwijana lista podpietych suplementow (wylacznie dla zestawow >= 2 skladnikow)
        if (isMultiBundle) {
            val cycleInfo = item.cyclePhaseOn(today)
            if (!activeToday) {
                card.addView(TextView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (4 * d).toInt() }
                    text = if (!cycleInfo.isOnPhase) cycleInfo.shortBadge else "Dzień wolny"
                    textSize = 11f
                    setTextColor(Color.parseColor("#CBD5E1"))
                })
            } else {
                val subStatuses = repo.getBundledSubStatuses(item, today)
                val isExpanded = expandedBundleIds.contains(item.id)
                val resolvedCount = subStatuses.values.count { it == BundledSubStatus.TAKEN || it == BundledSubStatus.SKIPPED }

                if (!isExpanded) {
                    val previewSubs = item.bundledItems.take(3)
                    val linesText = buildString {
                        previewSubs.forEachIndexed { idx, sub ->
                            if (idx > 0) append("\n")
                            val mark = when (subStatuses[sub.id]) {
                                BundledSubStatus.TAKEN -> "✓ "
                                BundledSubStatus.SKIPPED -> "⊘ "
                                else -> "• "
                            }
                            val skipTag = if (subStatuses[sub.id] == BundledSubStatus.SKIPPED) " (pominięto)" else ""
                            append("$mark${sub.name} — ${sub.displayDose()}$skipTag")
                        }
                        val extraCount = item.bundledItems.size - previewSubs.size
                        if (extraCount > 0) {
                            append("\n+$extraCount kolejne")
                        }
                    }
                    card.addView(TextView(this).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = (4 * d).toInt() }
                        text = linesText
                        textSize = 11f
                        setTextColor(if (isDone) Color.parseColor("#A7F3D0") else Color.parseColor("#CBD5E1"))
                        maxLines = 4
                        ellipsize = TextUtils.TruncateAt.END
                    })
                } else {
                    val expandBox = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = (6 * d).toInt() }
                    }
                    item.bundledItems.forEachIndexed { sIdx, sub ->
                        val st = subStatuses[sub.id] ?: BundledSubStatus.PENDING
                        val subRow = LinearLayout(this).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            setBackgroundResource(
                                when (st) {
                                    BundledSubStatus.TAKEN -> R.drawable.bg_group_chip_done
                                    BundledSubStatus.SKIPPED -> R.drawable.bg_pill_neutral
                                    BundledSubStatus.PENDING -> R.drawable.bg_group_chip_pending
                                }
                            )
                            setPadding((7 * d).toInt(), (5 * d).toInt(), (6 * d).toInt(), (5 * d).toInt())
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply {
                                if (sIdx > 0) topMargin = (5 * d).toInt()
                            }
                        }

                        val subTextCol = LinearLayout(this).apply {
                            orientation = LinearLayout.VERTICAL
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                                marginEnd = (4 * d).toInt()
                            }
                        }
                        subTextCol.addView(TextView(this).apply {
                            val prefix = when (st) {
                                BundledSubStatus.TAKEN -> "✓ "
                                BundledSubStatus.SKIPPED -> "⊘ "
                                BundledSubStatus.PENDING -> "○ "
                            }
                            text = "$prefix${sub.name}"
                            textSize = 11f
                            setTypeface(null, Typeface.BOLD)
                            setTextColor(
                                when (st) {
                                    BundledSubStatus.TAKEN -> Color.parseColor("#A7F3D0")
                                    BundledSubStatus.SKIPPED -> Color.parseColor("#94A3B8")
                                    BundledSubStatus.PENDING -> Color.parseColor("#F8FAFC")
                                }
                            )
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                        })
                        val lowSubTag = if (sub.isLowStock(item.targetPerDay, item.lowStockDays)) {
                            " • ⚠ ${sub.stockRemaining}"
                        } else {
                            ""
                        }
                        subTextCol.addView(TextView(this).apply {
                            text = if (st == BundledSubStatus.SKIPPED) {
                                "Pominięto dziś$lowSubTag"
                            } else {
                                "${sub.displayDose()}$lowSubTag"
                            }
                            textSize = 9.5f
                            setTextColor(if (lowSubTag.isNotEmpty()) Color.parseColor("#FBBF24") else Color.parseColor("#94A3B8"))
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                        })
                        subRow.addView(subTextCol)

                        // Przycisk pojedynczego odhaczenia
                        subRow.addView(TextView(this).apply {
                            layoutParams = LinearLayout.LayoutParams((26 * d).toInt(), (24 * d).toInt()).apply {
                                marginEnd = (4 * d).toInt()
                            }
                            gravity = Gravity.CENTER
                            text = if (st == BundledSubStatus.TAKEN) "✓" else "○"
                            textSize = 11.5f
                            setTypeface(null, Typeface.BOLD)
                            setTextColor(if (st == BundledSubStatus.TAKEN) Color.parseColor("#34D399") else Color.parseColor("#CBD5E1"))
                            setBackgroundResource(R.drawable.bg_circle_btn)
                            setOnClickListener {
                                val nextSt = if (st == BundledSubStatus.TAKEN) BundledSubStatus.PENDING else BundledSubStatus.TAKEN
                                repo.setBundledSubStatus(item.id, sub.id, nextSt, today)
                                HapticHelper.triggerClick(this@MainActivity)
                                if (repo.getCount(item.id, today) >= target) {
                                    NotificationHelper.cancelAllForSupplement(this@MainActivity, item.id)
                                }
                                AlarmScheduler.scheduleAll(this@MainActivity)
                                refreshAll()
                            }
                        })

                        // Przycisk pominiecia pojedynczego skladnika (np. gdy sie skonczyl)
                        subRow.addView(TextView(this).apply {
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.WRAP_CONTENT,
                                (24 * d).toInt()
                            )
                            gravity = Gravity.CENTER
                            text = if (st == BundledSubStatus.SKIPPED) "Cofnij" else "Pomiń"
                            textSize = 9.5f
                            setTypeface(null, Typeface.BOLD)
                            setTextColor(if (st == BundledSubStatus.SKIPPED) Color.parseColor("#FDE68A") else Color.parseColor("#94A3B8"))
                            setBackgroundResource(R.drawable.bg_pill_neutral)
                            setPadding((6 * d).toInt(), 0, (6 * d).toInt(), 0)
                            setOnClickListener {
                                val nextSt = if (st == BundledSubStatus.SKIPPED) BundledSubStatus.PENDING else BundledSubStatus.SKIPPED
                                repo.setBundledSubStatus(item.id, sub.id, nextSt, today)
                                HapticHelper.triggerClick(this@MainActivity)
                                if (repo.getCount(item.id, today) >= target) {
                                    NotificationHelper.cancelAllForSupplement(this@MainActivity, item.id)
                                }
                                AlarmScheduler.scheduleAll(this@MainActivity)
                                refreshAll()
                            }
                        })

                        expandBox.addView(subRow)
                    }

                    // Przycisk 1 klik = caly zestaw / cofnij zestaw
                    expandBox.addView(TextView(this).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = (6 * d).toInt() }
                        gravity = Gravity.CENTER
                        text = if (isDone) "↶ Cofnij cały zestaw" else "✓ Zalicz cały zestaw"
                        textSize = 10.5f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(if (isDone) Color.parseColor("#CBD5E1") else Color.parseColor("#042F2E"))
                        setBackgroundResource(if (isDone) R.drawable.bg_pill_neutral else R.drawable.bg_day_full)
                        setPadding((8 * d).toInt(), (5 * d).toInt(), (8 * d).toInt(), (5 * d).toInt())
                        setOnClickListener {
                            val nextVal = if (isDone) 0 else target
                            repo.setCount(item.id, nextVal, today)
                            HapticHelper.triggerClick(this@MainActivity)
                            if (nextVal >= target) {
                                NotificationHelper.cancelAllForSupplement(this@MainActivity, item.id)
                            }
                            AlarmScheduler.scheduleAll(this@MainActivity)
                            refreshAll()
                        }
                    })
                    card.addView(expandBox)
                }

                // Przelacznik rozwiniecia / zwiniecia listy skladnikow zestawu
                card.addView(TextView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (6 * d).toInt() }
                    text = if (isExpanded) {
                        "▴ Zwiń składniki"
                    } else {
                        "▾ Rozwiń ($resolvedCount/${item.bundledItems.size})"
                    }
                    textSize = 10f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#7DD3FC"))
                    setBackgroundResource(R.drawable.bg_pill_neutral)
                    setPadding((8 * d).toInt(), (3 * d).toInt(), (8 * d).toInt(), (3 * d).toInt())
                    setOnClickListener {
                        if (expandedBundleIds.contains(item.id)) {
                            expandedBundleIds.remove(item.id)
                        } else {
                            expandedBundleIds.add(item.id)
                        }
                        HapticHelper.triggerClick(this@MainActivity)
                        renderBentoSupplements(today)
                    }
                })
            }
        } else {
            val cycleInfo = item.cyclePhaseOn(today)
            val blockPrefix = item.orderedTimeBlocks().joinToString(" / ") { "${it.emoji} ${it.shortLabel}" }
            val singleSub = item.bundledItems.singleOrNull()
            val primaryDose = singleSub?.displayDose() ?: item.getDoseSubtitle(count, target)
            val blockAlreadyInHint = item.orderedTimeBlocks().any {
                primaryDose.contains(it.label, ignoreCase = true) || primaryDose.contains(it.shortLabel, ignoreCase = true)
            }
            val subLine1 = when {
                !activeToday && !cycleInfo.isOnPhase -> cycleInfo.shortBadge
                !activeToday -> "Dzień wolny"
                isDone -> if (target > 1) "$blockPrefix • Komplet $count/$target" else "$blockPrefix • Zaliczone"
                blockAlreadyInHint -> if (target > 1) "$count/$target • $primaryDose" else primaryDose
                else -> if (target > 1) "$blockPrefix • $count/$target • $primaryDose" else "$blockPrefix • $primaryDose"
            }
            card.addView(TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (4 * d).toInt() }
                text = subLine1
                textSize = 11.5f
                setTextColor(if (isDone) Color.parseColor("#A7F3D0") else Color.parseColor("#CBD5E1"))
                maxLines = 4
                ellipsize = TextUtils.TruncateAt.END
            })
            val productName = singleSub?.name?.trim().orEmpty()
            if (activeToday && productName.isNotBlank() && !productName.equals(item.name.trim(), ignoreCase = true)) {
                card.addView(TextView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (3 * d).toInt() }
                    text = productName
                    textSize = 10.5f
                    setTextColor(Color.parseColor("#94A3B8"))
                    maxLines = 3
                    ellipsize = TextUtils.TruncateAt.END
                })
            }
        }

        // Dyskretny znacznik konczacego sie zapasu z szybkim uzupelnieniem (+ nowe opakowanie)
        val lowBadgeText = item.lowStockBadgeText()
        if (lowBadgeText != null) {
            val lowSub = item.lowStockBundledItem()
            val quickEntry = if (lowSub != null) {
                StockDisplayEntry(
                    parentItem = item,
                    bundledSubId = lowSub.id,
                    label = formatStockEntryLabel(lowSub.name, item.name),
                    icon = BarcodeProductLookup.inferIcon("${lowSub.name} ${lowSub.ingredientsNote}", lowSub.stockUnit),
                    remaining = lowSub.stockRemaining,
                    capacity = maxOf(lowSub.stockCapacity, lowSub.stockRemaining, 1),
                    unit = lowSub.stockUnit,
                    isLow = true,
                    percent = lowSub.stockPercent()
                )
            } else {
                StockDisplayEntry(
                    parentItem = item,
                    bundledSubId = null,
                    label = item.name,
                    icon = item.icon,
                    remaining = item.stockRemaining,
                    capacity = maxOf(item.stockCapacity, item.stockRemaining, 1),
                    unit = item.stockUnit,
                    isLow = true,
                    percent = item.stockPercent()
                )
            }

            card.addView(TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (6 * d).toInt() }
                text = "⚠ $lowBadgeText • + Nowe"
                textSize = 10f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#FDE68A"))
                setBackgroundResource(R.drawable.bg_pill_amber)
                setPadding((8 * d).toInt(), (3 * d).toInt(), (8 * d).toInt(), (3 * d).toInt())
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setOnClickListener {
                    showQuickStockRefillDialog(quickEntry)
                }
            })
        }

        // Osobne przyciski wielokrotnego zatwierdzania na kafelku (dla >= 2 dawek dziennie)
        if (activeToday && target > 1) {
            val hintParts = item.hints.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            val dosesBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (8 * d).toInt() }
            }
            val perRow = if (target == 2 || target == 4) 2 else 3
            (0 until target).toList().chunked(perRow).forEachIndexed { rIdx, doseIndices ->
                val doseRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        if (rIdx > 0) topMargin = (5 * d).toInt()
                    }
                }
                doseIndices.forEachIndexed { cIdx, doseIdx ->
                    val confirmed = doseIdx < count
                    val isNextToConfirm = doseIdx == count
                    val takenAt = if (confirmed) repo.getDoseTimeLabel(item.id, doseIdx, today) else null

                    val customShort = hintParts.getOrNull(doseIdx)
                        ?.split("•", " ")
                        ?.firstOrNull { it.isNotBlank() }
                        ?.take(8)

                    val chipLabel = when {
                        confirmed && takenAt != null -> "✓ ${doseIdx + 1}. $takenAt"
                        confirmed && !customShort.isNullOrBlank() && target == 2 -> "✓ $customShort"
                        confirmed -> "✓ ${doseIdx + 1}. OK"
                        target == 2 && !customShort.isNullOrBlank() -> "○ $customShort"
                        target == 2 -> "○ ${doseIdx + 1}. dawka"
                        else -> "○ ${doseIdx + 1}."
                    }

                    val chipBg = when {
                        confirmed -> R.drawable.bg_group_chip_done
                        isNextToConfirm -> R.drawable.bg_group_chip_next
                        else -> R.drawable.bg_group_chip_pending
                    }
                    val chipTextColor = when {
                        confirmed -> "#34D399"
                        isNextToConfirm -> "#F8FAFC"
                        else -> "#94A3B8"
                    }

                    val doseBtn = TextView(this).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            0,
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            1f
                        ).apply {
                            if (cIdx > 0) marginStart = (5 * d).toInt()
                        }
                        gravity = Gravity.CENTER
                        text = chipLabel
                        textSize = 10.5f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.parseColor(chipTextColor))
                        setBackgroundResource(chipBg)
                        setPadding((4 * d).toInt(), (6 * d).toInt(), (4 * d).toInt(), (6 * d).toInt())
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        setOnClickListener {
                            val newCount = if (confirmed) {
                                // Cofniecie tej (i ew. kolejnych) dawki
                                doseIdx
                            } else {
                                // Zawsze potwierdzamy po jednej dawce, aby wymagac pelnej liczby zatwierdzen
                                (count + 1).coerceAtMost(target)
                            }
                            repo.setCount(item.id, newCount, today)
                            HapticHelper.triggerClick(this@MainActivity)
                            if (newCount > count) {
                                NotificationHelper.cancelAllForSupplement(this@MainActivity, item.id)
                            }
                            AlarmScheduler.scheduleAll(this@MainActivity)
                            refreshAll()
                        }
                    }
                    doseRow.addView(doseBtn)
                }
                dosesBox.addView(doseRow)
            }
            card.addView(dosesBox)
        }

        // Elastyczny dystans dopycha pasek postepu i dolny pasek akcji do dolnej krawedzi karty (rowna wysokosc w wierszu)
        card.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(1, 0, 1f)
        })

        // Cienki pasek postepu wewnatrz kafelka
        val pct = if (target <= 0) 100 else ((count * 100) / target).coerceIn(0, 100)
        val progBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (4 * d).toInt()
            ).apply { topMargin = (11 * d).toInt() }
            max = 100
            progress = pct
            progressDrawable = ContextCompat.getDrawable(
                this@MainActivity,
                when {
                    isDone -> R.drawable.progress_fluid_emerald
                    isPartial -> R.drawable.progress_fluid_amber
                    else -> R.drawable.progress_fluid_cyan
                }
            )
        }
        card.addView(progBar)

        // Dolny wiersz: status pill + przyciski -/+
        val bottomRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (9 * d).toInt() }
        }

        val nextResolved = repo.getNextResolvedReminder(item, count, today)
        val lastTakenAt = if (isDone) repo.getLastDoseTimeLabel(item.id, today) else null
        val hideRedundantMultiDoseTimePill = activeToday && target > 1 && isDone
        val (pillText, pillBg, pillColor) = when {
            !activeToday -> Triple("Wolne", R.drawable.bg_pill_neutral, "#94A3B8")
            isDone && lastTakenAt != null -> Triple("✓ $lastTakenAt", R.drawable.bg_pill_done, "#34D399")
            isDone -> Triple("ZALICZONE ✓", R.drawable.bg_pill_done, "#34D399")
            isPartial && nextResolved != null -> Triple(
                "$count/$target • ${if (nextResolved.isLearned) "~" else ""}${nextResolved.formattedHabitTime()}",
                R.drawable.bg_pill_amber,
                "#FBBF24"
            )
            isPartial -> Triple("$count/$target", R.drawable.bg_pill_amber, "#FBBF24")
            nextResolved != null && nextResolved.isLearned -> Triple("~${nextResolved.formattedHabitTime()}", R.drawable.bg_pill_neutral, "#7DD3FC")
            nextResolved != null -> Triple(nextResolved.formattedHabitTime(), R.drawable.bg_pill_neutral, "#CBD5E1")
            else -> Triple("Czeka", R.drawable.bg_pill_neutral, "#94A3B8")
        }

        val tvPill = TextView(this).apply {
            text = pillText
            textSize = 10.5f
            gravity = Gravity.CENTER_VERTICAL
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(pillColor))
            setBackgroundResource(pillBg)
            setPadding((8 * d).toInt(), (3 * d).toInt(), (8 * d).toInt(), (3 * d).toInt())
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            if (activeToday && !isDone && !isPartial && nextResolved != null) {
                SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_clock, pillColor, sizeDp = 11, paddingDp = 4)
            }
            visibility = if (hideRedundantMultiDoseTimePill) View.GONE else View.VISIBLE
        }

        val bottomSpacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        }

        bottomRow.addView(tvPill)
        bottomRow.addView(bottomSpacer)

        if (count > 0) {
            bottomRow.addView(TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (36 * d).toInt()).apply {
                    marginEnd = (6 * d).toInt()
                }
                gravity = Gravity.CENTER
                text = "−"
                textSize = 17f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#CBD5E1"))
                setBackgroundResource(R.drawable.bg_circle_btn)
                setOnClickListener {
                    repo.setCount(item.id, count - 1, today)
                    HapticHelper.triggerClick(this@MainActivity)
                    refreshAll()
                }
            })
        }

        if (!isDone) {
            bottomRow.addView(TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (36 * d).toInt())
                gravity = Gravity.CENTER
                text = "+"
                textSize = 17f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#38BDF8"))
                setBackgroundResource(R.drawable.bg_circle_btn)
                setOnClickListener {
                    repo.setCount(item.id, count + 1, today)
                    HapticHelper.triggerClick(this@MainActivity)
                    NotificationHelper.cancelAllForSupplement(this@MainActivity, item.id)
                    AlarmScheduler.scheduleAll(this@MainActivity)
                    refreshAll()
                }
            })
        }

        card.addView(bottomRow)
        if (!showDueGlow) return card

        // Opakuj karte w FrameLayout, aby nalozony OLED promien swietlny obejmowal cala ramke o pelnej wysokosci wiersza
        val cardLp = card.layoutParams
        val wrapper = FrameLayout(this).apply {
            layoutParams = cardLp
        }
        card.layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )
        wrapper.addView(card)
        wrapper.addView(
            DueEdgeGlowView(this).apply {
                cornerRadiusDp = resources.getDimension(R.dimen.radius_card) / d
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }
        )
        return wrapper
    }

    // =========================================================================
    // SZYBKI LICZNIK WODY (+250 ML)
    // =========================================================================

    private fun addWaterInteractive(deltaMl: Int) {
        val today = LocalDate.now()
        val s = repo.getSettings()
        val before = repo.getWaterIntakeMl(today)
        val after = repo.addWaterMl(deltaMl, today)
        HapticHelper.triggerClick(this)
        renderWaterTrackerCard(today)
        WidgetUpdater.updateAll(this)
        if (before < s.waterDailyGoalMl && after >= s.waterDailyGoalMl) {
            if (s.effectiveThemeMode().isFestive && s.festiveAnimationsEnabled) {
                festiveSnowOverlay.triggerCelebrationBurst()
            }
            Toast.makeText(this, "💧 Cel nawodnienia (${s.waterDailyGoalMl} ml) osiągnięty! ✓", Toast.LENGTH_SHORT).show()
        }
    }

    private fun renderWaterTrackerCard(today: LocalDate) {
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
        tvWaterSubtitle.text = when {
            reached -> "Cel $goal ml • Osiągnięty ✓"
            hasCreatine -> "Cel $goal ml • $pct% (kreatyna)"
            else -> "Cel $goal ml • $pct%"
        }
        tvWaterBadge.text = if (reached) "✓ $ml ml" else "$ml ml"
        tvWaterBadge.setTextColor(if (reached) Color.parseColor("#34D399") else Color.parseColor("#F8FAFC"))

        pbWaterProgress.progress = pct
        pbWaterProgress.progressDrawable = ContextCompat.getDrawable(
            this,
            if (reached) R.drawable.progress_fluid_emerald else R.drawable.progress_fluid_cyan
        )

        btnWaterAddStep.text = "+$step ml"
        btnWaterMinus.alpha = if (ml > 0) 1f else 0.4f
        btnWaterMinus.isEnabled = ml > 0
    }

    private fun showWaterSettingsSheet(onChanged: () -> Unit = {}) {
        val d = resources.displayMetrics.density
        var s = repo.getSettings()
        val today = LocalDate.now()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (6 * d).toInt())
        }

        val goalCard = SupleSheetUi.createGroupCard(this, "Cel dzienny (ml)")
        val tvGoalVal = TextView(this).apply {
            text = "${s.waterDailyGoalMl} ml"
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#38BDF8"))
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (8 * d).toInt() }
        }
        goalCard.addView(tvGoalVal)

        val goalPresetRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundResource(R.drawable.bg_segmented_track)
            setPadding((4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt())
        }
        val goalPresets = listOf(2000, 2500, 3000, 3500)
        val goalBtns = mutableMapOf<Int, AppCompatButton>()

        val stepCard = SupleSheetUi.createGroupCard(this, "Rozmiar szklanki (szybki przycisk)").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        val stepRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundResource(R.drawable.bg_segmented_track)
            setPadding((4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt())
        }
        val stepPresets = listOf(200, 250, 300, 330)
        val stepBtns = mutableMapOf<Int, AppCompatButton>()

        fun refreshWaterSheetUi() {
            tvGoalVal.text = "${s.waterDailyGoalMl} ml"
            goalBtns.forEach { (valMl, btn) ->
                val sel = s.waterDailyGoalMl == valMl
                if (sel) {
                    btn.setBackgroundResource(R.drawable.bg_segmented_active)
                    btn.setTextColor(Color.parseColor("#041614"))
                } else {
                    btn.setBackgroundColor(Color.TRANSPARENT)
                    btn.setTextColor(Color.parseColor("#94A3B8"))
                }
            }
            stepBtns.forEach { (valStep, btn) ->
                val sel = s.waterStepMl == valStep
                if (sel) {
                    btn.setBackgroundResource(R.drawable.bg_segmented_active)
                    btn.setTextColor(Color.parseColor("#041614"))
                } else {
                    btn.setBackgroundColor(Color.TRANSPARENT)
                    btn.setTextColor(Color.parseColor("#94A3B8"))
                }
            }
        }

        goalPresets.forEach { presetMl ->
            val btn = AppCompatButton(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, (38 * d).toInt(), 1f)
                text = String.format(java.util.Locale.US, "%.1f L", presetMl / 1000.0)
                textSize = 12f
                isAllCaps = false
                setTypeface(null, Typeface.BOLD)
                setOnClickListener {
                    s = repo.getSettings().copy(waterDailyGoalMl = presetMl)
                    repo.saveSettings(s)
                    HapticHelper.triggerClick(this@MainActivity)
                    refreshWaterSheetUi()
                    renderWaterTrackerCard(today)
                    WidgetUpdater.updateAll(this@MainActivity)
                    onChanged()
                }
            }
            goalBtns[presetMl] = btn
            goalPresetRow.addView(btn)
        }
        goalCard.addView(goalPresetRow)

        val fineRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * d).toInt() }
        }
        fineRow.addView(AppCompatButton(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, (36 * d).toInt(), 1f).apply { marginEnd = (6 * d).toInt() }
            text = "−100 ml"
            textSize = 12f
            isAllCaps = false
            setTextColor(Color.parseColor("#CBD5E1"))
            setBackgroundResource(R.drawable.bg_sheet_btn_secondary)
            setOnClickListener {
                s = repo.getSettings().copy(waterDailyGoalMl = (s.waterDailyGoalMl - 100).coerceIn(1000, 5000))
                repo.saveSettings(s)
                HapticHelper.triggerClick(this@MainActivity)
                refreshWaterSheetUi()
                renderWaterTrackerCard(today)
                WidgetUpdater.updateAll(this@MainActivity)
                onChanged()
            }
        })
        fineRow.addView(AppCompatButton(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, (36 * d).toInt(), 1f).apply { marginStart = (6 * d).toInt() }
            text = "+100 ml"
            textSize = 12f
            isAllCaps = false
            setTextColor(Color.parseColor("#CBD5E1"))
            setBackgroundResource(R.drawable.bg_sheet_btn_secondary)
            setOnClickListener {
                s = repo.getSettings().copy(waterDailyGoalMl = (s.waterDailyGoalMl + 100).coerceIn(1000, 5000))
                repo.saveSettings(s)
                HapticHelper.triggerClick(this@MainActivity)
                refreshWaterSheetUi()
                renderWaterTrackerCard(today)
                WidgetUpdater.updateAll(this@MainActivity)
                onChanged()
            }
        })
        goalCard.addView(fineRow)
        root.addView(goalCard)

        stepPresets.forEach { presetStep ->
            val btn = AppCompatButton(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, (38 * d).toInt(), 1f)
                text = "$presetStep ml"
                textSize = 11.5f
                isAllCaps = false
                setTypeface(null, Typeface.BOLD)
                setOnClickListener {
                    s = repo.getSettings().copy(waterStepMl = presetStep)
                    repo.saveSettings(s)
                    HapticHelper.triggerClick(this@MainActivity)
                    refreshWaterSheetUi()
                    renderWaterTrackerCard(today)
                    WidgetUpdater.updateAll(this@MainActivity)
                    onChanged()
                }
            }
            stepBtns[presetStep] = btn
            stepRow.addView(btn)
        }
        stepCard.addView(stepRow)
        root.addView(stepCard)

        val avg7 = repo.getWeeklyWaterAverageMl(today)
        val curToday = repo.getWaterIntakeMl(today)
        val extraGroup = SupleSheetUi.createGroupCard(this, "Opcje").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        val (rowShowWater, _) = SupleSheetUi.createToggleRow(
            context = this,
            title = "Pokaż w aplikacji i na widgecie 4×2",
            subtitle = if (avg7 > 0) "Średnia z 7 dni: $avg7 ml / dzień" else "Resetuje się automatycznie o północy",
            checked = s.waterTrackerEnabled,
            iconRes = R.drawable.ic_ui_water,
            iconTintHex = "#38BDF8"
        ) { checked ->
            s = repo.getSettings().copy(waterTrackerEnabled = checked)
            repo.saveSettings(s)
            HapticHelper.triggerClick(this@MainActivity)
            renderWaterTrackerCard(today)
            WidgetUpdater.updateAll(this@MainActivity)
            onChanged()
        }
        extraGroup.addView(rowShowWater)
        root.addView(extraGroup)

        refreshWaterSheetUi()

        val actions = mutableListOf(SheetAction("Gotowe", SheetActionStyle.PRIMARY))
        if (curToday > 0) {
            actions.add(
                SheetAction("Wyzeruj dziś ($curToday ml)", SheetActionStyle.DANGER) {
                    repo.setWaterIntakeMl(0, today)
                    HapticHelper.triggerClick(this)
                    renderWaterTrackerCard(today)
                    WidgetUpdater.updateAll(this)
                    onChanged()
                }
            )
        }

        SupleSheetUi.createSheet(
            context = this,
            title = "Nawodnienie",
            subtitle = "Dziś wypito: $curToday / ${s.waterDailyGoalMl} ml",
            bodyView = root,
            actions = actions,
            titleIconRes = R.drawable.ic_ui_water,
            titleIconTintHex = "#38BDF8"
        ).show()
    }

    // =========================================================================
    // ANALIZA LACZENIA SUPLEMENTOW + SUMOWANIE SKLADNIKOW I LIMITOW
    // =========================================================================

    private fun showInteractionsDialog() {
        val d = resources.displayMetrics.density
        val today = LocalDate.now()
        val items = repo.getSupplements()
        val report = SupplementInteractionEngine.analyzeStack(items, today)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (8 * d).toInt())
        }

        fun addSectionTitle(title: String, colorHex: String, iconRes: Int? = null) {
            root.addView(TextView(this).apply {
                text = title
                textSize = 12.5f
                gravity = Gravity.CENTER_VERTICAL
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(colorHex))
                if (iconRes != null) {
                    SupleSheetUi.setCompoundIconStart(this, iconRes, colorHex, sizeDp = 14, paddingDp = 6)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (10 * d).toInt() }
            })
        }

        fun addFindingCard(finding: InteractionFinding, bgRes: Int, titleHex: String) {
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(bgRes)
                setPadding((11 * d).toInt(), (9 * d).toInt(), (11 * d).toInt(), (9 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (6 * d).toInt() }
            }
            box.addView(TextView(this).apply {
                text = finding.title
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(titleHex))
            })
            box.addView(TextView(this).apply {
                text = finding.description
                textSize = 11.5f
                setTextColor(Color.parseColor("#E2E8F0"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (3 * d).toInt() }
            })
            root.addView(box)
        }

        if (report.overlaps.isNotEmpty()) {
            addSectionTitle(
                "Sumowanie składników i limity dzienne",
                if (report.hasLimitWarnings) "#FCA5A5" else "#7DD3FC",
                R.drawable.ic_ui_chart
            )
            report.overlaps.forEach { ov ->
                val bgRes = when {
                    ov.isOverLimit -> R.drawable.bg_interaction_conflict
                    ov.isNearLimit || ov.isDuplicated -> R.drawable.bg_bento_card
                    else -> R.drawable.bg_fluid_glass_panel
                }
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setBackgroundResource(bgRes)
                    setPadding((12 * d).toInt(), (10 * d).toInt(), (12 * d).toInt(), (10 * d).toInt())
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (6 * d).toInt() }
                }
                val topLine = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                topLine.addView(TextView(this).apply {
                    text = if (ov.isDuplicated) "${ov.nutrient.displayName} (${ov.sources.size} źródła)" else ov.nutrient.displayName
                    textSize = 13f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(if (ov.isOverLimit) Color.parseColor("#FDE68A") else Color.parseColor("#F8FAFC"))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                val badgeText = when {
                    ov.isOverLimit -> "⚠ ${ov.formattedTotal()} / ${ov.formattedLimit()}"
                    ov.hasParsedAmount -> "${ov.formattedTotal()} / ${ov.formattedLimit()}"
                    else -> "Powtórzony ×${ov.sources.size}"
                }
                topLine.addView(TextView(this).apply {
                    text = badgeText
                    textSize = 10.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(
                        when {
                            ov.isOverLimit -> Color.parseColor("#FCA5A5")
                            ov.isNearLimit -> Color.parseColor("#FDE68A")
                            ov.hasParsedAmount -> Color.parseColor("#34D399")
                            else -> Color.parseColor("#7DD3FC")
                        }
                    )
                    setBackgroundResource(
                        when {
                            ov.isOverLimit -> R.drawable.bg_pill_danger
                            ov.isNearLimit -> R.drawable.bg_pill_amber
                            ov.hasParsedAmount -> R.drawable.bg_pill_done
                            else -> R.drawable.bg_pill_neutral
                        }
                    )
                    setPadding((7 * d).toInt(), (3 * d).toInt(), (7 * d).toInt(), (3 * d).toInt())
                })
                card.addView(topLine)

                if (ov.hasParsedAmount) {
                    val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            (5 * d).toInt()
                        ).apply { topMargin = (6 * d).toInt() }
                        max = 100
                        progress = ov.limitPercent().coerceIn(0, 100)
                        progressDrawable = ContextCompat.getDrawable(
                            this@MainActivity,
                            when {
                                ov.isOverLimit -> R.drawable.progress_christmas_candy
                                ov.isNearLimit -> R.drawable.progress_fluid_amber
                                else -> R.drawable.progress_fluid_emerald
                            }
                        )
                    }
                    card.addView(bar)
                }

                val srcText = ov.sources.joinToString(" + ") { src ->
                    if (src.amount != null) {
                        val fmt = if (src.amount >= 100.0 || src.amount % 1.0 == 0.0) src.amount.toInt().toString() else String.format(java.util.Locale.US, "%.1f", src.amount)
                        "${src.sourceLabel} ($fmt ${ov.nutrient.unit})"
                    } else {
                        src.sourceLabel
                    }
                }
                card.addView(TextView(this).apply {
                    text = "Źródła: $srcText"
                    textSize = 11f
                    setTextColor(Color.parseColor("#CBD5E1"))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (5 * d).toInt() }
                })

                val noteText = when {
                    ov.isOverLimit -> "⚠ ${ov.nutrient.limitNote}"
                    !ov.hasParsedAmount -> "Wpisz dawki w mg/IU/µg w nazwie lub opisie dawki, aby aplikacja policzyła dokładną sumę."
                    else -> ov.nutrient.limitNote
                }
                card.addView(TextView(this).apply {
                    text = noteText
                    textSize = 10.5f
                    setTextColor(if (ov.isOverLimit) Color.parseColor("#FDE68A") else Color.parseColor("#94A3B8"))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (3 * d).toInt() }
                })
                root.addView(card)
            }
        }

        if (report.conflicts.isNotEmpty()) {
            addSectionTitle("⚠ Konflikty w tej samej porze dnia", "#FCA5A5")
            report.conflicts.forEach { addFindingCard(it, R.drawable.bg_interaction_conflict, "#FDE68A") }
        } else {
            val okBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_interaction_synergy)
                setPadding((11 * d).toInt(), (9 * d).toInt(), (11 * d).toInt(), (9 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (8 * d).toInt() }
            }
            okBox.addView(TextView(this).apply {
                text = "✓ Brak wykrytych konfliktów w porach dnia"
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#34D399"))
            })
            okBox.addView(TextView(this).apply {
                text = "Żadne z Twoich aktywnych suplementów nie blokują się wzajemnie w jednej porze."
                textSize = 11.5f
                setTextColor(Color.parseColor("#CBD5E1"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (3 * d).toInt() }
            })
            root.addView(okBox)
        }

        if (report.synergies.isNotEmpty()) {
            addSectionTitle("Synergie (dobre połączenia)", "#34D399", R.drawable.ic_ui_sparkles)
            report.synergies.forEach { addFindingCard(it, R.drawable.bg_interaction_synergy, "#6EE7B7") }
        }

        if (report.tips.isNotEmpty()) {
            addSectionTitle("Wskazówki dla Twojego zestawu", "#7DD3FC", R.drawable.ic_ui_bulb)
            report.tips.forEach { addFindingCard(it, R.drawable.bg_fluid_glass_panel, "#F8FAFC") }
        }

        addSectionTitle("Rozpoznane składniki i pory", "#94A3B8")
        items.forEach { item ->
            val tags = report.detectedByItem[item.id].orEmpty()
            val blocksText = item.orderedTimeBlocks().joinToString(", ") { "${it.emoji} ${it.shortLabel}" }
            val tagsText = if (tags.isEmpty()) "ogólny suplement" else tags.joinToString(", ") { it.displayName }
            val bundleNote = if (item.hasBundle()) " [${item.bundledItems.size} w 1: ${item.bundleNamesList()}]" else ""
            val cycleNote = if (!item.isCycleOn(today)) " [przerwa w cyklu]" else ""
            root.addView(TextView(this).apply {
                text = "• ${item.name}$bundleNote$cycleNote ($blocksText) → $tagsText"
                textSize = 11f
                setTextColor(if (item.isCycleOn(today)) Color.parseColor("#CBD5E1") else Color.parseColor("#64748B"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (4 * d).toInt() }
            })
        }

        val fixableConflicts = report.conflicts.filter { it.secondaryItemId != null && it.suggestedMoveBlock != null }
        val sheetActions = mutableListOf<SheetAction>()
        if (fixableConflicts.isNotEmpty()) {
            sheetActions.add(
                SheetAction("Rozdziel pory automatycznie", SheetActionStyle.PRIMARY) {
                    var movedCount = 0
                    fixableConflicts.forEach { conf ->
                        val targetId = conf.secondaryItemId ?: return@forEach
                        val newBlock = conf.suggestedMoveBlock ?: return@forEach
                        val item = repo.getSupplementById(targetId) ?: return@forEach
                        val updatedBlocks = item.orderedTimeBlocks().toMutableSet()
                        if (conf.block != null) updatedBlocks.remove(conf.block)
                        updatedBlocks.add(newBlock)
                        repo.upsertSupplement(item.copy(timeBlocks = updatedBlocks))
                        movedCount++
                    }
                    HapticHelper.triggerClick(this)
                    refreshAll()
                    Toast.makeText(
                        this,
                        "Rozdzielono konfliktowe pory ($movedCount zm.) ✓",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            )
            sheetActions.add(SheetAction("Zamknij", SheetActionStyle.SECONDARY))
        } else {
            sheetActions.add(SheetAction("Zamknij", SheetActionStyle.PRIMARY))
        }

        SupleSheetUi.createSheet(
            context = this,
            title = "Składniki i łączenie",
            subtitle = "Sumy dzienne, limity (UL), konflikty i synergie",
            bodyView = root,
            actions = sheetActions,
            titleIconRes = R.drawable.ic_ui_flask,
            titleIconTintHex = "#34D399"
        ).show()
    }

    // =========================================================================
    // OSTATNIE 7 DNI (HISTORIA)
    // =========================================================================

    private fun renderLast7Days(today: LocalDate) {
        populateLast7RingRow(last7Container, today, ringSizeDp = 38)
    }

    private fun populateLast7RingRow(container: LinearLayout, today: LocalDate, ringSizeDp: Int = 38) {
        container.removeAllViews()
        val days = repo.getLast7Days(today)
        val d = resources.displayMetrics.density
        val dotSize = (ringSizeDp * d).toInt()

        days.forEach { day ->
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { showDayDetailsSheet(day.date) }
            }

            val tvDay = TextView(this).apply {
                text = day.dayShort
                textSize = 11f
                setTypeface(null, if (day.isToday) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (day.isToday) Color.parseColor("#F8FAFC") else Color.parseColor("#94A3B8"))
            }

            val ringView = ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(dotSize, dotSize).apply {
                    topMargin = (6 * d).toInt()
                }
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = "${day.dayShort}: ${day.completedDoses}/${day.requiredDoses}"
                setImageDrawable(DayProgressRingRenderer.createDrawable(day, lightSurface = false))
            }

            col.addView(tvDay)
            col.addView(ringView)
            container.addView(col)
        }
    }

    // =========================================================================
    // KONTROLA ZAPASOW W OPAKOWANIU (2-KOLUMNOWA SIATKA Z PASKAMI)
    // =========================================================================

    private data class StockDisplayEntry(
        val parentItem: SupplementItem,
        val bundledSubId: String?,
        val label: String,
        val icon: String,
        val remaining: Int,
        val capacity: Int,
        val unit: String,
        val isLow: Boolean,
        val percent: Int
    )

    private fun renderStockPanel() {
        stockGridContainer.removeAllViews()
        val d = resources.displayMetrics.density
        val entries = mutableListOf<StockDisplayEntry>()

        repo.getSupplements().forEach { item ->
            if (item.stockEnabled) {
                val cap = maxOf(item.stockCapacity, item.stockRemaining, 1)
                val dailyNeed = item.targetPerDay.coerceAtLeast(1)
                entries.add(
                    StockDisplayEntry(
                        parentItem = item,
                        bundledSubId = null,
                        label = item.name,
                        icon = item.icon,
                        remaining = item.stockRemaining,
                        capacity = cap,
                        unit = item.stockUnit,
                        isLow = item.stockRemaining <= dailyNeed * item.lowStockDays,
                        percent = item.stockPercent()
                    )
                )
            }
            item.bundledItems.filter { it.stockEnabled }.forEach { sub ->
                val cap = maxOf(sub.stockCapacity, sub.stockRemaining, 1)
                entries.add(
                    StockDisplayEntry(
                        parentItem = item,
                        bundledSubId = sub.id,
                        label = formatStockEntryLabel(sub.name, item.name),
                        icon = BarcodeProductLookup.inferIcon("${sub.name} ${sub.ingredientsNote}", sub.stockUnit),
                        remaining = sub.stockRemaining,
                        capacity = cap,
                        unit = sub.stockUnit,
                        isLow = sub.isLowStock(item.targetPerDay, item.lowStockDays),
                        percent = sub.stockPercent()
                    )
                )
            }
        }

        if (entries.isEmpty()) {
            panelStockCard.visibility = View.GONE
            tvStockEmptyHint.visibility = View.VISIBLE
            return
        }
        panelStockCard.visibility = View.VISIBLE
        tvStockEmptyHint.visibility = View.GONE

        entries.forEachIndexed { idx, entry ->
            if (idx > 0) {
                stockGridContainer.addView(SupleSheetUi.createDivider(this))
            }

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                setPadding(0, (7 * d).toInt(), 0, (7 * d).toInt())
                setOnClickListener { showQuickStockRefillDialog(entry) }
            }

            val topLine = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            topLine.addView(ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams((18 * d).toInt(), (18 * d).toInt()).apply {
                    marginEnd = (8 * d).toInt()
                }
                setImageResource(SupplementIcons.drawableForIcon(entry.icon))
            })
            topLine.addView(TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = (10 * d).toInt()
                }
                text = entry.label
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#F1F5F9"))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            topLine.addView(TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                text = if (entry.isLow) {
                    "⚠ ${entry.remaining}/${entry.capacity} • ${entry.percent}%"
                } else {
                    "${entry.remaining}/${entry.capacity} • ${entry.percent}%"
                }
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (entry.isLow) Color.parseColor("#F59E0B") else Color.parseColor("#34D399"))
                maxLines = 1
            })
            row.addView(topLine)

            row.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (5 * d).toInt()
                ).apply { topMargin = (6 * d).toInt() }
                max = 100
                progress = entry.percent
                progressDrawable = ContextCompat.getDrawable(
                    this@MainActivity,
                    if (entry.isLow) R.drawable.progress_fluid_amber else R.drawable.progress_fluid_emerald
                )
            })

            stockGridContainer.addView(row)
        }
    }

    private fun showQuickStockRefillDialog(entry: StockDisplayEntry) {
        val packSize = if (entry.bundledSubId == null) {
            entry.parentItem.stockCapacity.coerceAtLeast(1)
        } else {
            entry.parentItem.bundledItems.firstOrNull { it.id == entry.bundledSubId }
                ?.stockCapacity?.coerceAtLeast(1) ?: entry.capacity.coerceAtLeast(1)
        }

        val items = listOf(
            Pair("Otwórz nowe opakowanie", "Ustaw zapas na pełne $packSize ${entry.unit}"),
            Pair("Dodaj opakowanie do zapasu", "+$packSize → ${entry.remaining + packSize} ${entry.unit}"),
            Pair("Edytuj kafelek „${entry.parentItem.name}”", "Zmień pojemność, dawkę lub próg ostrzegania")
        )
        val itemIcons = listOf(
            Pair(R.drawable.ic_ui_cycle, "#34D399"),
            Pair(R.drawable.ic_ui_package, "#38BDF8"),
            Pair(R.drawable.ic_ui_edit, "#94A3B8")
        )

        SupleSheetUi.showActionListSheet(
            context = this,
            title = "Zapas: ${entry.label}",
            subtitle = "Pozostało ${entry.remaining}/${entry.capacity} ${entry.unit}",
            items = items,
            titleIconRes = R.drawable.ic_ui_package,
            titleIconTintHex = "#38BDF8",
            itemIcons = itemIcons
        ) { which ->
            when (which) {
                0 -> {
                    if (repo.refillStock(entry.parentItem.id, entry.bundledSubId, addToCurrent = false)) {
                        HapticHelper.triggerClick(this)
                        refreshAll()
                        Toast.makeText(
                            this,
                            "Uzupełniono zapas: ${entry.label} ($packSize ${entry.unit}) ✓",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                1 -> {
                    if (repo.refillStock(entry.parentItem.id, entry.bundledSubId, addToCurrent = true)) {
                        HapticHelper.triggerClick(this)
                        refreshAll()
                        Toast.makeText(
                            this,
                            "Dodano +$packSize ${entry.unit} do ${entry.label} ✓",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                2 -> showSupplementEditorDialog(entry.parentItem)
            }
        }
    }

    private fun showBundleContentsDialog(item: SupplementItem) {
        val d = resources.displayMetrics.density
        val today = LocalDate.now()
        val freshItem = repo.getSupplementById(item.id) ?: item
        val count = repo.getCount(freshItem.id, today)
        val target = repo.getTargetForDate(freshItem, today)
        val isDone = count >= target
        val subStatuses = repo.getBundledSubStatuses(freshItem, today)
        var dialogRef: BottomSheetDialog? = null

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (8 * d).toInt())
        }

        root.addView(TextView(this).apply {
            text = if (isDone) {
                "✓ Zestaw „${freshItem.name}” jest dziś zaliczony. Możesz poniżej zmienić status pojedynczego składnika."
            } else {
                "Zalicz cały zestaw 1 kliknięciem albo odhacz / pomiń wybrane pozycje (np. gdy konkretny składnik się skończył):"
            }
            textSize = 11.5f
            setTextColor(if (isDone) Color.parseColor("#34D399") else Color.parseColor("#CBD5E1"))
        })

        freshItem.bundledItems.forEach { sub ->
            val st = subStatuses[sub.id] ?: BundledSubStatus.PENDING
            val subCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(
                    when (st) {
                        BundledSubStatus.TAKEN -> R.drawable.bg_group_chip_done
                        BundledSubStatus.SKIPPED -> R.drawable.bg_fluid_glass_panel
                        BundledSubStatus.PENDING -> R.drawable.bg_fluid_glass_panel
                    }
                )
                setPadding((11 * d).toInt(), (8 * d).toInt(), (11 * d).toInt(), (8 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (7 * d).toInt() }
            }
            val subIconKey = BarcodeProductLookup.inferIcon("${sub.name} ${sub.ingredientsNote}", sub.stockUnit)
            val subHeaderRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            subHeaderRow.addView(ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams((22 * d).toInt(), (22 * d).toInt()).apply {
                    marginEnd = (7 * d).toInt()
                }
                setImageResource(SupplementIcons.drawableForIcon(subIconKey))
            })
            subHeaderRow.addView(TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                val statusPrefix = when (st) {
                    BundledSubStatus.TAKEN -> "✓ "
                    BundledSubStatus.SKIPPED -> "⊘ "
                    BundledSubStatus.PENDING -> ""
                }
                text = "$statusPrefix${sub.name}"
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(
                    when (st) {
                        BundledSubStatus.TAKEN -> Color.parseColor("#A7F3D0")
                        BundledSubStatus.SKIPPED -> Color.parseColor("#94A3B8")
                        BundledSubStatus.PENDING -> Color.parseColor("#F8FAFC")
                    }
                )
            })
            subCard.addView(subHeaderRow)
            subCard.addView(TextView(this).apply {
                val unitNote = if (sub.effectiveUnitsPerIntake() > 1) " (−${sub.effectiveUnitsPerIntake()} z zapasu)" else ""
                text = if (st == BundledSubStatus.SKIPPED) {
                    "Pominięto dziś (zapas bez zmian)"
                } else {
                    "Dawka: ${sub.displayDose()}$unitNote"
                }
                textSize = 11.5f
                gravity = Gravity.CENTER_VERTICAL
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (st == BundledSubStatus.SKIPPED) Color.parseColor("#FDE68A") else Color.parseColor("#7DD3FC"))
                if (st != BundledSubStatus.SKIPPED) {
                    SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_pill, "#7DD3FC", sizeDp = 13, paddingDp = 5)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (3 * d).toInt() }
            })
            val details = mutableListOf<String>()
            if (sub.stockEnabled) {
                val cap = maxOf(sub.stockCapacity, sub.stockRemaining, 1)
                val lowFlag = if (sub.isLowStock(freshItem.targetPerDay, freshItem.lowStockDays)) "Kończy się: " else "Zapas: "
                details.add("$lowFlag${sub.stockRemaining}/$cap ${sub.stockUnit}")
            }
            val tags = SupplementInteractionEngine.detectTagsForSubItem(sub)
            if (tags.isNotEmpty()) {
                details.add("Skład: " + tags.take(3).joinToString(", ") { it.displayName })
            }
            if (details.isNotEmpty()) {
                subCard.addView(TextView(this).apply {
                    text = details.joinToString(" • ")
                    textSize = 11f
                    setTextColor(
                        if (sub.isLowStock(freshItem.targetPerDay, freshItem.lowStockDays)) {
                            Color.parseColor("#FBBF24")
                        } else {
                            Color.parseColor("#94A3B8")
                        }
                    )
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (3 * d).toInt() }
                })
            }

            // Przyciski pojedynczej pozycji: Wziete / Pomin
            val subActRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (7 * d).toInt() }
            }
            subActRow.addView(AppCompatButton(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, (32 * d).toInt(), 1f).apply {
                    marginEnd = (5 * d).toInt()
                }
                text = if (st == BundledSubStatus.TAKEN) "✓ Wzięte" else "Odhacz"
                textSize = 11f
                isAllCaps = false
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (st == BundledSubStatus.TAKEN) Color.parseColor("#041614") else Color.parseColor("#E2E8F0"))
                setBackgroundResource(if (st == BundledSubStatus.TAKEN) R.drawable.bg_sheet_btn_primary else R.drawable.bg_sheet_btn_secondary)
                setOnClickListener {
                    val nextSt = if (st == BundledSubStatus.TAKEN) BundledSubStatus.PENDING else BundledSubStatus.TAKEN
                    repo.setBundledSubStatus(freshItem.id, sub.id, nextSt, today)
                    HapticHelper.triggerClick(this@MainActivity)
                    if (repo.getCount(freshItem.id, today) >= target) {
                        NotificationHelper.cancelAllForSupplement(this@MainActivity, freshItem.id)
                    }
                    AlarmScheduler.scheduleAll(this@MainActivity)
                    refreshAll()
                    dialogRef?.dismiss()
                    showBundleContentsDialog(freshItem)
                }
            })
            subActRow.addView(AppCompatButton(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, (32 * d).toInt(), 1f).apply {
                    marginStart = (5 * d).toInt()
                }
                text = if (st == BundledSubStatus.SKIPPED) "Przywróć" else "Pomiń dziś"
                textSize = 11f
                isAllCaps = false
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (st == BundledSubStatus.SKIPPED) Color.parseColor("#FDE68A") else Color.parseColor("#CBD5E1"))
                setBackgroundResource(R.drawable.bg_sheet_btn_secondary)
                setOnClickListener {
                    val nextSt = if (st == BundledSubStatus.SKIPPED) BundledSubStatus.PENDING else BundledSubStatus.SKIPPED
                    repo.setBundledSubStatus(freshItem.id, sub.id, nextSt, today)
                    HapticHelper.triggerClick(this@MainActivity)
                    if (repo.getCount(freshItem.id, today) >= target) {
                        NotificationHelper.cancelAllForSupplement(this@MainActivity, freshItem.id)
                    }
                    AlarmScheduler.scheduleAll(this@MainActivity)
                    refreshAll()
                    dialogRef?.dismiss()
                    showBundleContentsDialog(freshItem)
                }
            })
            subCard.addView(subActRow)
            root.addView(subCard)
        }

        val sheetActions = mutableListOf<SheetAction>()
        if (!isDone) {
            sheetActions.add(
                SheetAction("Zalicz cały zestaw", SheetActionStyle.PRIMARY) {
                    repo.setCount(freshItem.id, target, today)
                    HapticHelper.triggerClick(this)
                    NotificationHelper.cancelAllForSupplement(this, freshItem.id)
                    AlarmScheduler.scheduleAll(this)
                    refreshAll()
                }
            )
        }
        sheetActions.add(
            SheetAction("Edytuj zestaw", if (isDone) SheetActionStyle.PRIMARY else SheetActionStyle.SECONDARY) {
                showSupplementEditorDialog(freshItem)
            }
        )
        sheetActions.add(SheetAction("Zamknij", SheetActionStyle.SECONDARY))

        val dialog = SupleSheetUi.createSheet(
            context = this,
            title = "Zestaw: ${freshItem.name}",
            subtitle = "${freshItem.bundledItems.size} składników • zestaw lub pojedynczo",
            bodyView = root,
            actions = sheetActions,
            titleIconRes = R.drawable.ic_ui_package,
            titleIconTintHex = "#7DD3FC"
        )
        dialogRef = dialog
        dialog.show()
    }

    // =========================================================================
    // MODAL: PELNY KALENDARZ MIESIECZNY
    // =========================================================================

    private fun renderHistoryTab() {
        val d = resources.displayMetrics.density
        val today = LocalDate.now()
        val report7 = repo.getWeeklySummaryReport(today)
        val best = repo.getBestStreak(today)

        tabHistoryContainer.removeAllViews()
        val root = tabHistoryContainer

        // Czysty naglowek zakladki Historia (bez uchwytu Bottom Sheeta i przycisku X)
        root.addView(TextView(this).apply {
            text = "Historia"
            textSize = 21f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
        })
        root.addView(TextView(this).apply {
            text = "Regularność i kalendarz miesięczny • dotknij dzień, aby edytować"
            textSize = 12f
            setTextColor(Color.parseColor("#94A3B8"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (2 * d).toInt() }
        })

        val historyPanelBg = obsidianPanelBgRes()
        // Karta 1: Kompaktowe podsumowanie 7 dni + segmentowany pasek Ostatnie 7 dni
        val reportCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(historyPanelBg)
            setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (14 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (14 * d).toInt() }
        }
        val reportHeaderRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setOnClickListener { showWeeklySummaryDialog() }
        }
        reportHeaderRow.addView(MiniPercentRingView(this).apply {
            layoutParams = LinearLayout.LayoutParams((62 * d).toInt(), (62 * d).toInt()).apply {
                marginEnd = (14 * d).toInt()
            }
            setPercent(report7.regularityPercent)
        })
        val reportInfo = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        reportInfo.addView(TextView(this).apply {
            text = "Raport 7 dni"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
        })
        reportInfo.addView(TextView(this).apply {
            text = "Pełne dni: ${report7.fullDaysCount}/${report7.activeDaysCount} • passa ${PolishDateLabels.formatDays(report7.currentStreak)}"
            textSize = 11.5f
            setTextColor(Color.parseColor("#CBD5E1"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (2 * d).toInt() }
        })
        reportInfo.addView(TextView(this).apply {
            text = "Rekord: ${PolishDateLabels.formatDays(best)} • dotknij po szczegóły"
            textSize = 10.5f
            setTextColor(Color.parseColor("#94A3B8"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (2 * d).toInt() }
        })
        reportHeaderRow.addView(reportInfo)
        reportHeaderRow.addView(TextView(this).apply {
            text = "›"
            textSize = 20f
            setTextColor(Color.parseColor("#64748B"))
        })
        reportCard.addView(reportHeaderRow)

        val historyLast7Row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        populateLast7RingRow(historyLast7Row, today, ringSizeDp = 36)
        reportCard.addView(historyLast7Row)

        reportCard.addView(TextView(this).apply {
            text = "Zielone = wzięte • Czerwone = pominięte"
            textSize = 9.5f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#7C8FA6"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * d).toInt() }
        })
        root.addView(reportCard)

        // Karta 2: Kalendarz miesieczny
        val calCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(historyPanelBg)
            setPadding((14 * d).toInt(), (14 * d).toInt(), (14 * d).toInt(), (14 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }

        val navRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val tvTitle = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            gravity = Gravity.CENTER
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
        }
        val btnPrev = AppCompatButton(this).apply {
            layoutParams = LinearLayout.LayoutParams((44 * d).toInt(), (44 * d).toInt())
            text = "◀"
            textSize = 15f
            setPadding(0, 0, 0, 0)
            setTextColor(Color.parseColor("#F8FAFC"))
            setBackgroundResource(R.drawable.bg_input)
        }
        val btnNext = AppCompatButton(this).apply {
            layoutParams = LinearLayout.LayoutParams((44 * d).toInt(), (44 * d).toInt())
            text = "▶"
            textSize = 15f
            setPadding(0, 0, 0, 0)
            setTextColor(Color.parseColor("#F8FAFC"))
            setBackgroundResource(R.drawable.bg_input)
        }
        navRow.addView(btnPrev)
        navRow.addView(tvTitle)
        navRow.addView(btnNext)
        calCard.addView(navRow)

        val gridContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        calCard.addView(gridContainer)

        fun populateGrid() {
            gridContainer.removeAllViews()
            val curToday = LocalDate.now()
            val pct = repo.getMonthlyRegularityPercent(displayedMonth, curToday)
            tvTitle.text = "${PolishDateLabels.monthName(displayedMonth.monthValue)} ${displayedMonth.year} • $pct%"

            val headerRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            listOf("Pn", "Wt", "Śr", "Cz", "Pt", "So", "Nd").forEach { dayName ->
                headerRow.addView(TextView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    gravity = Gravity.CENTER
                    text = dayName
                    textSize = 11f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#94A3B8"))
                    setPadding(0, 0, 0, (6 * d).toInt())
                })
            }
            gridContainer.addView(headerRow)

            val summaries = repo.getMonthSummaries(displayedMonth, curToday)
            val leading = displayedMonth.atDay(1).dayOfWeek.value - 1
            val cells = mutableListOf<DaySummary?>()
            repeat(leading) { cells.add(null) }
            cells.addAll(summaries)
            while (cells.size % 7 != 0) cells.add(null)

            val fmt = DateTimeFormatter.ofPattern("dd.MM.yyyy")
            val dotSize = (36 * d).toInt()

            cells.chunked(7).forEach { week ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (6 * d).toInt() }
                }
                week.forEach { day ->
                    val wrap = LinearLayout(this).apply {
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        gravity = Gravity.CENTER
                    }
                    if (day != null) {
                        val ringIv = ImageView(this).apply {
                            layoutParams = LinearLayout.LayoutParams(dotSize, dotSize)
                            scaleType = ImageView.ScaleType.FIT_CENTER
                            setImageDrawable(
                                DayProgressRingRenderer.createDrawable(
                                    day = day,
                                    lightSurface = false,
                                    centerTextOverride = day.date.dayOfMonth.toString(),
                                    frozenCornerBadge = day.isFrozen
                                )
                            )
                            alpha = if (day.isFuture || day.isBeforeHistoryStart) 0.45f else 1f
                            if (!day.isFuture) {
                                setOnClickListener {
                                    showEditDayDialog(day.date, fmt.format(day.date))
                                }
                            }
                        }
                        wrap.addView(ringIv)
                    }
                    row.addView(wrap)
                }
                gridContainer.addView(row)
            }
        }

        btnPrev.setOnClickListener {
            displayedMonth = displayedMonth.minusMonths(1)
            populateGrid()
        }
        btnNext.setOnClickListener {
            displayedMonth = displayedMonth.plusMonths(1)
            populateGrid()
        }

        populateGrid()
        root.addView(calCard)
    }

    // =========================================================================
    // MODAL: USTAWIENIA WIDGETU, MOTYWY, POWIADOMIENIA I KOPIA JSON
    // =========================================================================

    private fun renderSettingsTab() {
        val d = resources.displayMetrics.density
        var currentSettings = repo.getSettings()
        val curVer = AppUpdateChecker.getCurrentVersionName(this)

        tabSettingsContainer.removeAllViews()
        val root = tabSettingsContainer

        // Naglowek zakladki Ustawienia: tytul + klikalna plakietka wersji (bez uchwytu i bez przycisku X)
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (14 * d).toInt() }
        }
        headerRow.addView(TextView(this).apply {
            text = "Ustawienia"
            textSize = 21f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val settingsVerBadge = TextView(this).apply {
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setPadding((10 * d).toInt(), (4 * d).toInt(), (10 * d).toInt(), (4 * d).toInt())
            setOnClickListener {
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
        }
        tvSettingsVersionBadge = settingsVerBadge
        headerRow.addView(settingsVerBadge)
        root.addView(headerRow)
        refreshVersionBadge()

        lateinit var ivThemeIcon: ImageView
        lateinit var tvThemeValue: TextView
        lateinit var tvThemeBadge: TextView
        lateinit var tvScaleBadge: TextView
        lateinit var tvOpacityVal: TextView
        var tvUpdateSub: TextView? = null
        var tvUpdatePill: TextView? = null

        fun themeAccentHex(mode: AppThemeMode): String = when (mode) {
            AppThemeMode.DARK -> "#38BDF8"
            AppThemeMode.LIGHT -> "#FBBF24"
            AppThemeMode.MATERIAL_YOU -> "#A78BFA"
            AppThemeMode.WINTER -> "#2DD4BF"
            AppThemeMode.NEW_YEAR -> "#F5D07A"
            AppThemeMode.CHRISTMAS -> "#F59E0B"
        }

        fun refreshBentoDashboard() {
            currentSettings = repo.getSettings()
            val activeTheme = currentSettings.effectiveThemeMode()
            val seasonalMode = currentSettings.seasonalThemeMode
            ImageViewCompat.setImageTintList(
                ivThemeIcon,
                ColorStateList.valueOf(Color.parseColor(themeAccentHex(activeTheme)))
            )
            tvThemeValue.text = currentSettings.formatThemeEntrySummary()
            tvThemeBadge.text = if (seasonalMode == SeasonalThemeMode.AUTO) "Auto sezonowy" else "Motyw ręczny"
            tvScaleBadge.text = currentSettings.widgetScaleMode.label
            tvOpacityVal.text = "${currentSettings.opacityPercent}%"

            if (BuildConfig.ENABLE_SELF_UPDATE) {
                val pending = latestAvailableUpdate
                if (pending != null) {
                    tvUpdateSub?.text = "Dostępna nowa wersja v${pending.versionName}"
                    tvUpdatePill?.text = "⬆ v${pending.versionName}"
                    tvUpdatePill?.setTextColor(Color.parseColor("#E0F2FE"))
                    tvUpdatePill?.setBackgroundResource(R.drawable.bg_version_badge_update)
                } else {
                    tvUpdateSub?.text = "Aplikacja jest aktualna"
                    tvUpdatePill?.text = "v$curVer ✓"
                    tvUpdatePill?.setTextColor(Color.parseColor("#34D399"))
                    tvUpdatePill?.setBackgroundResource(R.drawable.bg_version_badge)
                }
            }
        }

        val bentoRow1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            isBaselineAligned = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val cardTheme = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            minimumHeight = (126 * d).toInt()
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                marginEnd = (6 * d).toInt()
            }
            setBackgroundResource(R.drawable.bg_obsidian_panel)
            setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
        }
        val themeIconWrap = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (36 * d).toInt())
            setBackgroundResource(R.drawable.bg_obsidian_icon_circle)
        }
        ivThemeIcon = ImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams((19 * d).toInt(), (19 * d).toInt(), Gravity.CENTER)
            setImageResource(R.drawable.ic_ui_palette)
        }
        themeIconWrap.addView(ivThemeIcon)
        cardTheme.addView(themeIconWrap)
        cardTheme.addView(TextView(this).apply {
            text = "Wygląd i motywy"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * d).toInt() }
        })
        tvThemeValue = TextView(this).apply {
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#7DD3FC"))
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (2 * d).toInt() }
        }
        cardTheme.addView(tvThemeValue)
        tvThemeBadge = TextView(this).apply {
            textSize = 10f
            setTextColor(Color.parseColor("#94A3B8"))
            setBackgroundResource(R.drawable.bg_pill_neutral)
            setPadding((7 * d).toInt(), (2 * d).toInt(), (7 * d).toInt(), (2 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (6 * d).toInt() }
        }
        cardTheme.addView(tvThemeBadge)
        cardTheme.setOnClickListener {
            showThemePickerSheet { refreshBentoDashboard() }
        }
        bentoRow1.addView(cardTheme)

        val cardScale = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            minimumHeight = (126 * d).toInt()
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                marginStart = (6 * d).toInt()
            }
            setBackgroundResource(R.drawable.bg_obsidian_panel)
            setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
        }
        val scaleTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        scaleTop.addView(TextView(this).apply {
            text = "Skala"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        tvScaleBadge = TextView(this).apply {
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#34D399"))
            setBackgroundResource(R.drawable.bg_version_badge)
            setPadding((8 * d).toInt(), (2 * d).toInt(), (8 * d).toInt(), (2 * d).toInt())
        }
        scaleTop.addView(tvScaleBadge)
        cardScale.addView(scaleTop)

        val miniGrid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_segmented_track)
            setPadding((7 * d).toInt(), (6 * d).toInt(), (7 * d).toInt(), (6 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (44 * d).toInt()
            ).apply { topMargin = (10 * d).toInt() }
        }
        val mgTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        mgTop.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.35f).apply {
                marginEnd = (4 * d).toInt()
            }
            setBackgroundResource(R.drawable.bg_segmented_active)
        })
        mgTop.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            setBackgroundResource(R.drawable.bg_bento_icon_badge)
        })
        val mgBot = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                topMargin = (4 * d).toInt()
            }
        }
        repeat(3) { i ->
            mgBot.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    if (i > 0) marginStart = (4 * d).toInt()
                }
                setBackgroundResource(R.drawable.bg_bento_icon_badge)
            })
        }
        miniGrid.addView(mgTop)
        miniGrid.addView(mgBot)
        cardScale.addView(miniGrid)

        cardScale.addView(TextView(this).apply {
            text = "Ikony i nazwy 4×2 / 4×1"
            textSize = 10.5f
            setTextColor(Color.parseColor("#94A3B8"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * d).toInt() }
        })
        cardScale.setOnClickListener {
            showWidgetScaleSheet { refreshBentoDashboard() }
        }
        bentoRow1.addView(cardScale)
        root.addView(bentoRow1)

        val bentoRow2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (10 * d).toInt() }
        }

        val cardOpacity = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, (126 * d).toInt(), 1f).apply {
                marginEnd = (6 * d).toInt()
            }
            setBackgroundResource(R.drawable.bg_obsidian_panel)
            setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (10 * d).toInt())
        }
        cardOpacity.addView(TextView(this).apply {
            text = "Krycie tła"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
        })
        tvOpacityVal = TextView(this).apply {
            text = "${currentSettings.opacityPercent}%"
            textSize = 24f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (4 * d).toInt() }
        }
        cardOpacity.addView(tvOpacityVal)

        val seek = SeekBar(this).apply {
            max = 80
            progress = (currentSettings.opacityPercent - 20).coerceIn(0, 80)
            SupleSheetUi.styleSeekBar(this@MainActivity, this)
            setPadding((6 * d).toInt(), 0, (6 * d).toInt(), 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (26 * d).toInt()
            ).apply { topMargin = (4 * d).toInt() }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    tvOpacityVal.text = "${progress + 20}%"
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    val pct = (seekBar?.progress ?: 72) + 20
                    currentSettings = repo.getSettings().copy(opacityPercent = pct)
                    repo.saveSettings(currentSettings)
                    WidgetUpdater.updateAll(this@MainActivity)
                }
            })
        }
        cardOpacity.addView(seek)
        cardOpacity.addView(TextView(this).apply {
            text = "Przezroczystość widgetu"
            textSize = 10f
            setTextColor(Color.parseColor("#94A3B8"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        bentoRow2.addView(cardOpacity)

        val cardAddWidgetShortcut = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, (126 * d).toInt(), 1f).apply {
                marginStart = (6 * d).toInt()
            }
            setBackgroundResource(R.drawable.bg_obsidian_panel)
            setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
        }
        val widgetIconWrap = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (36 * d).toInt())
            setBackgroundResource(R.drawable.bg_obsidian_icon_circle)
            addView(ImageView(this@MainActivity).apply {
                layoutParams = FrameLayout.LayoutParams((19 * d).toInt(), (19 * d).toInt(), Gravity.CENTER)
                setImageResource(R.drawable.ic_ui_widget)
                ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(Color.parseColor("#818CF8")))
            })
        }
        cardAddWidgetShortcut.addView(widgetIconWrap)
        cardAddWidgetShortcut.addView(TextView(this).apply {
            text = "Dodaj widget"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * d).toInt() }
        })
        cardAddWidgetShortcut.addView(TextView(this).apply {
            text = "4×2 i 4×1"
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#34D399"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (2 * d).toInt() }
        })
        cardAddWidgetShortcut.addView(TextView(this).apply {
            text = "Ekran główny"
            textSize = 10f
            setTextColor(Color.parseColor("#94A3B8"))
            setBackgroundResource(R.drawable.bg_pill_neutral)
            setPadding((7 * d).toInt(), (2 * d).toInt(), (7 * d).toInt(), (2 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (6 * d).toInt() }
        })
        cardAddWidgetShortcut.setOnClickListener {
            showPinWidgetsSheet()
        }
        bentoRow2.addView(cardAddWidgetShortcut)
        root.addView(bentoRow2)

        val notifGroup = SupleSheetUi.createGroupCard(this, "Powiadomienia i widoczność").apply {
            setBackgroundResource(R.drawable.bg_obsidian_panel)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (14 * d).toInt() }
        }

        lateinit var divWaterGoal: View
        lateinit var rowWaterGoal: LinearLayout

        val (rowNotif, _) = SupleSheetUi.createToggleRow(
            context = this,
            title = "Powiadomienia przypominające",
            subtitle = "Przypomnienia z akcjami ✓ Wzięte / Za 30 min",
            checked = currentSettings.notificationsEnabled,
            iconRes = R.drawable.ic_ui_bell,
            iconTintHex = "#38BDF8"
        ) { checked ->
            currentSettings = repo.getSettings().copy(
                notificationsEnabled = checked,
                smartRemindersEnabled = true
            )
            repo.saveSettings(currentSettings)
            if (checked) ensureNotificationPermissionIfNeeded()
            HapticHelper.triggerClick(this@MainActivity)
            AlarmScheduler.scheduleAll(this@MainActivity)
            refreshBentoDashboard()
            refreshAll(rebuildSettingsTab = false)
        }
        notifGroup.addView(rowNotif)
        notifGroup.addView(SupleSheetUi.createDivider(this))

        val (rowHighlightDue, _) = SupleSheetUi.createToggleRow(
            context = this,
            title = "Podświetlaj bieżącą porę",
            subtitle = "Bursztynowa ramka i pigułka ● TERAZ dla bieżącej dawki",
            checked = currentSettings.visualDueHighlightEnabled,
            iconRes = R.drawable.ic_ui_sparkle,
            iconTintHex = "#FBBF24"
        ) { checked ->
            currentSettings = repo.getSettings().copy(
                visualDueHighlightEnabled = checked,
                smartRemindersEnabled = true
            )
            repo.saveSettings(currentSettings)
            HapticHelper.triggerClick(this@MainActivity)
            AlarmScheduler.scheduleAll(this@MainActivity)
            refreshBentoDashboard()
            refreshAll(rebuildSettingsTab = false)
        }
        notifGroup.addView(rowHighlightDue)
        notifGroup.addView(SupleSheetUi.createDivider(this))

        val (rowShowWater, _) = SupleSheetUi.createToggleRow(
            context = this,
            title = "Pokaż licznik wody",
            subtitle = "Karta wody w aplikacji oraz pigułka na widgecie",
            checked = currentSettings.waterTrackerEnabled,
            iconRes = R.drawable.ic_ui_water,
            iconTintHex = "#38BDF8"
        ) { checked ->
            currentSettings = repo.getSettings().copy(waterTrackerEnabled = checked)
            repo.saveSettings(currentSettings)
            val waterGoalVis = if (checked) View.VISIBLE else View.GONE
            divWaterGoal.visibility = waterGoalVis
            rowWaterGoal.visibility = waterGoalVis
            HapticHelper.triggerClick(this@MainActivity)
            refreshAll(rebuildSettingsTab = false)
        }
        notifGroup.addView(rowShowWater)
        notifGroup.addView(SupleSheetUi.createDivider(this))

        val (rowWidgetGroupBtn, _) = SupleSheetUi.createToggleRow(
            context = this,
            title = "Pokaż zbiorczy przycisk pory dnia na widgecie",
            subtitle = "Np. „✓ Zalicz Wieczór” (znika automatycznie przy maks. 2 kafelkach)",
            checked = currentSettings.groupCheckInEnabled,
            iconRes = R.drawable.ic_ui_sun,
            iconTintHex = "#FBBF24"
        ) { checked ->
            currentSettings = repo.getSettings().copy(groupCheckInEnabled = checked)
            repo.saveSettings(currentSettings)
            HapticHelper.triggerClick(this@MainActivity)
            refreshAll(rebuildSettingsTab = false)
        }
        notifGroup.addView(rowWidgetGroupBtn)
        notifGroup.addView(SupleSheetUi.createDivider(this))

        val (rowWeekly, _) = SupleSheetUi.createToggleRow(
            context = this,
            title = "Niedzielny raport (19:00)",
            subtitle = "Spokojne podsumowanie z ostatnich 7 dni",
            checked = currentSettings.weeklySummaryEnabled,
            iconRes = R.drawable.ic_ui_chart,
            iconTintHex = "#34D399"
        ) { checked ->
            currentSettings = repo.getSettings().copy(weeklySummaryEnabled = checked)
            repo.saveSettings(currentSettings)
            if (checked) ensureNotificationPermissionIfNeeded()
            HapticHelper.triggerClick(this@MainActivity)
            AlarmScheduler.scheduleAll(this@MainActivity)
        }
        notifGroup.addView(rowWeekly)
        notifGroup.addView(SupleSheetUi.createDivider(this))

        val (rowHaptics, _) = SupleSheetUi.createToggleRow(
            context = this,
            title = "Wibracje (haptyka)",
            subtitle = "Delikatny impuls przy odhaczaniu dawek",
            checked = currentSettings.hapticsEnabled,
            iconRes = R.drawable.ic_ui_vibrate,
            iconTintHex = "#A78BFA"
        ) { checked ->
            currentSettings = repo.getSettings().copy(hapticsEnabled = checked)
            repo.saveSettings(currentSettings)
            if (checked) HapticHelper.triggerClick(this@MainActivity)
        }
        notifGroup.addView(rowHaptics)

        val initialWaterGoalVis = if (currentSettings.waterTrackerEnabled) View.VISIBLE else View.GONE
        divWaterGoal = SupleSheetUi.createDivider(this).apply {
            visibility = initialWaterGoalVis
        }
        rowWaterGoal = SupleSheetUi.createChevronRow(
            context = this,
            title = "Cel nawodnienia",
            subtitle = "Cel: ${currentSettings.waterDailyGoalMl} ml • krok +${currentSettings.waterStepMl} ml",
            iconRes = R.drawable.ic_ui_water,
            iconTintHex = "#22D3EE"
        ) {
            showWaterSettingsSheet { renderSettingsTab() }
        }.apply {
            visibility = initialWaterGoalVis
        }
        notifGroup.addView(divWaterGoal)
        notifGroup.addView(rowWaterGoal)
        notifGroup.addView(SupleSheetUi.createDivider(this))

        val rowResetLearnedTimes = SupleSheetUi.createChevronRow(
            context = this,
            title = "Resetuj wyuczone godziny przypomnień",
            subtitle = "Czyści wyuczone godziny — historia dni, passa i suplementy zostają",
            iconRes = R.drawable.ic_ui_cycle,
            iconTintHex = "#94A3B8"
        ) {
            showResetLearnedTimesSheet()
        }
        notifGroup.addView(rowResetLearnedTimes)
        root.addView(notifGroup)

        val sysGroup = SupleSheetUi.createGroupCard(this, "System").apply {
            setBackgroundResource(R.drawable.bg_obsidian_panel)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }

        var hasSysPrevRow = false
        if (BuildConfig.ENABLE_SELF_UPDATE) {
            val updRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, (9 * d).toInt(), 0, (9 * d).toInt())
            }
            updRow.addView(SupleSheetUi.createIconBadge(this, R.drawable.ic_ui_update, "#38BDF8"))
            val updCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = (8 * d).toInt()
                }
            }
            updCol.addView(TextView(this).apply {
                text = "Aktualizacja"
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#F8FAFC"))
            })
            tvUpdateSub = TextView(this).apply {
                textSize = 11f
                setTextColor(Color.parseColor("#94A3B8"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (1 * d).toInt() }
            }
            updCol.addView(tvUpdateSub)
            updRow.addView(updCol)
            tvUpdatePill = TextView(this).apply {
                textSize = 10.5f
                setTypeface(null, Typeface.BOLD)
                setPadding((8 * d).toInt(), (3 * d).toInt(), (8 * d).toInt(), (3 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (8 * d).toInt() }
            }
            updRow.addView(tvUpdatePill)
            updRow.addView(TextView(this).apply {
                text = "›"
                textSize = 19f
                setTextColor(Color.parseColor("#64748B"))
            })
            updRow.setOnClickListener {
                showAppUpdateSheet { refreshBentoDashboard() }
            }
            sysGroup.addView(updRow)
            hasSysPrevRow = true
        }

        if (hasSysPrevRow) {
            sysGroup.addView(SupleSheetUi.createDivider(this))
        }
        sysGroup.addView(
            SupleSheetUi.createChevronRow(
                context = this,
                title = "Udostępnij aplikację",
                subtitle = "Wyślij link znajomym (Messenger, WhatsApp i inne)",
                iconRes = R.drawable.ic_ui_share,
                iconTintHex = "#34D399"
            ) {
                HapticHelper.triggerClick(this)
                AppShareHelper.shareApp(this)
            }
        )

        sysGroup.addView(SupleSheetUi.createDivider(this))
        sysGroup.addView(
            SupleSheetUi.createChevronRow(
                context = this,
                title = "O aplikacji",
                subtitle = "Polityka prywatności, regulamin i licencje",
                iconRes = R.drawable.ic_ui_info,
                iconTintHex = "#94A3B8"
            ) {
                showAboutAppSheet()
            }
        )
        root.addView(sysGroup)

        refreshBentoDashboard()
    }

    // =========================================================================
    // PODUSTAWIENIA (BENTO / FROSTED GLASS BOTTOM SHEETS)
    // =========================================================================

    private fun showReminderModeSheet(onChanged: () -> Unit) {
        val d = resources.displayMetrics.density
        var currentSettings = repo.getSettings()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (6 * d).toInt())
        }

        // Podglad efektu na zywo (OLED plynacy promien + pulsujace kolko TERAZ)
        val previewWrapper = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (12 * d).toInt() }
        }
        val previewInner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_fluid_card_cyan)
            setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        }
        previewInner.addView(ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams((34 * d).toInt(), (34 * d).toInt()).apply {
                marginEnd = (10 * d).toInt()
            }
            setImageResource(R.drawable.ic_form_powder)
        })
        val prevTextCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        prevTextCol.addView(TextView(this).apply {
            text = "Kreatyna"
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
        })
        prevTextCol.addView(TextView(this).apply {
            text = "Podgląd podświetlenia w porze dawki"
            textSize = 11f
            setTextColor(Color.parseColor("#CBD5E1"))
        })
        previewInner.addView(prevTextCol)

        val previewPill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_due_now_pill)
            setPadding((7 * d).toInt(), (3 * d).toInt(), (8 * d).toInt(), (3 * d).toInt())
        }
        previewPill.addView(ProgressBar(this).apply {
            layoutParams = LinearLayout.LayoutParams((10 * d).toInt(), (10 * d).toInt()).apply {
                marginEnd = (4 * d).toInt()
            }
            isIndeterminate = true
            indeterminateDrawable = ContextCompat.getDrawable(this@MainActivity, R.drawable.avd_due_pulse_dot)
            background = null
        })
        previewPill.addView(TextView(this).apply {
            text = "TERAZ"
            textSize = 9.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1C1003"))
        })
        previewInner.addView(previewPill)
        previewWrapper.addView(previewInner)

        val previewEdgeGlow = DueEdgeGlowView(this).apply {
            cornerRadiusDp = resources.getDimension(R.dimen.radius_card) / d
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        previewWrapper.addView(previewEdgeGlow)
        root.addView(previewWrapper)

        val optionCards = mutableMapOf<ReminderDeliveryMode, Pair<LinearLayout, TextView>>()
        lateinit var rowOnlyKnownRef: LinearLayout
        lateinit var swOnlyKnownRef: SwitchCompat
        lateinit var tvDueTimingHint: TextView

        fun refreshModeCards() {
            val activeMode = currentSettings.reminderDeliveryMode
            val glowOn = activeMode.glowEnabled
            previewEdgeGlow.visibility = if (glowOn) View.VISIBLE else View.GONE
            previewPill.visibility = if (glowOn) View.VISIBLE else View.GONE
            previewWrapper.alpha = if (glowOn) 1f else 0.55f

            optionCards.forEach { (mode, pair) ->
                val (card, check) = pair
                val sel = activeMode == mode
                card.setBackgroundResource(if (sel) R.drawable.bg_bento_card_accent else R.drawable.bg_bento_card)
                check.text = if (sel) "✓" else ""
                check.visibility = if (sel) View.VISIBLE else View.INVISIBLE
            }

            rowOnlyKnownRef.isEnabled = glowOn
            swOnlyKnownRef.isEnabled = glowOn
            rowOnlyKnownRef.alpha = if (glowOn) 1f else 0.45f

            tvDueTimingHint.text = when {
                !glowOn -> "Podświetlanie kafelków jest teraz wyłączone. Wybierz tryb z ikoną ✨, aby włączyć płynący promień i pulsujące kółko „TERAZ”."
                currentSettings.visualDueOnlyKnownTimeEnabled -> "Kafelek zaświeci 15 min przed ręczną godziną przypomnienia lub po wyuczeniu nawyku (5 dni Pn–Pt / 3 dni So–Nd) — i zgaśnie od razu po odhaczeniu. Suplementy bez ustalonej godziny nie świecą „na ślepo”."
                else -> "Kafelek zaświeci 15 min przed znaną godziną, a gdy jej brak — orientacyjnie wg pory dnia (Rano 07:00, Po treningu 13:00, Wieczór 19:00; kolejne dawki w jednej porze są automatycznie rozsuwane)."
            }
        }

        ReminderDeliveryMode.entries.forEachIndexed { idx, mode ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding((14 * d).toInt(), (11 * d).toInt(), (14 * d).toInt(), (11 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (idx > 0) topMargin = (8 * d).toInt()
                }
            }
            val txtCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = (10 * d).toInt()
                }
            }
            txtCol.addView(TextView(this).apply {
                text = mode.title
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#F8FAFC"))
            })
            txtCol.addView(TextView(this).apply {
                text = mode.description
                textSize = 11f
                setTextColor(Color.parseColor("#94A3B8"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (2 * d).toInt() }
            })
            card.addView(txtCol)

            val checkBadge = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams((22 * d).toInt(), (22 * d).toInt())
                gravity = Gravity.CENTER
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#041614"))
                setBackgroundResource(R.drawable.bg_day_full)
            }
            card.addView(checkBadge)

            card.setOnClickListener {
                currentSettings = repo.getSettings().copy(
                    notificationsEnabled = mode.pushEnabled,
                    visualDueHighlightEnabled = mode.glowEnabled
                )
                repo.saveSettings(currentSettings)
                if (mode.pushEnabled) ensureNotificationPermissionIfNeeded()
                HapticHelper.triggerClick(this@MainActivity)
                AlarmScheduler.scheduleAll(this@MainActivity)
                refreshModeCards()
                refreshAll()
                onChanged()
            }

            optionCards[mode] = Pair(card, checkBadge)
            root.addView(card)
        }

        val timingGroup = SupleSheetUi.createGroupCard(this, "Kiedy kafelek zaczyna świecić?").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        val (rowOnlyKnown, swOnlyKnown) = SupleSheetUi.createToggleRow(
            context = this,
            title = "Tylko przy znanej godzinie",
            subtitle = "Świeci po wpisaniu godziny lub wyuczeniu nawyku (bez domyślnych 07:00 / 13:00 / 19:00)",
            checked = currentSettings.visualDueOnlyKnownTimeEnabled,
            iconRes = R.drawable.ic_ui_clock,
            iconTintHex = "#38BDF8"
        ) { checked ->
            currentSettings = repo.getSettings().copy(visualDueOnlyKnownTimeEnabled = checked)
            repo.saveSettings(currentSettings)
            HapticHelper.triggerClick(this@MainActivity)
            AlarmScheduler.scheduleAll(this@MainActivity)
            refreshModeCards()
            refreshAll()
            onChanged()
        }
        rowOnlyKnownRef = rowOnlyKnown
        swOnlyKnownRef = swOnlyKnown
        timingGroup.addView(rowOnlyKnown)
        root.addView(timingGroup)

        tvDueTimingHint = TextView(this).apply {
            textSize = 10.5f
            setTextColor(Color.parseColor("#64748B"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (10 * d).toInt() }
        }
        root.addView(tvDueTimingHint)

        refreshModeCards()

        SupleSheetUi.createSheet(
            context = this,
            title = "Tryb przypomnień",
            subtitle = "Wybierz push, podświetlenie kafelka albo oba naraz",
            bodyView = root,
            actions = listOf(SheetAction("Gotowe", SheetActionStyle.PRIMARY)),
            titleIconRes = R.drawable.ic_ui_bell,
            titleIconTintHex = "#38BDF8"
        ).show()
    }

    private fun showThemePickerSheet(onChanged: () -> Unit) {
        val d = resources.displayMetrics.density
        var currentSettings = repo.getSettings()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (6 * d).toInt())
        }

        val swatchCards = mutableMapOf<AppThemeMode, Pair<LinearLayout, TextView>>()
        var autoSwitchRef: SwitchCompat? = null
        var isSyncingAutoSwitch = false

        fun swatchBgRes(mode: AppThemeMode): Int = when (mode) {
            AppThemeMode.DARK -> R.drawable.bg_theme_swatch_dark
            AppThemeMode.LIGHT -> R.drawable.bg_theme_swatch_light
            AppThemeMode.MATERIAL_YOU -> R.drawable.bg_theme_swatch_material
            AppThemeMode.WINTER -> R.drawable.bg_theme_swatch_winter
            AppThemeMode.NEW_YEAR -> R.drawable.bg_theme_swatch_new_year
            AppThemeMode.CHRISTMAS -> R.drawable.bg_theme_swatch_christmas
        }

        fun refreshSwatches() {
            currentSettings = repo.getSettings()
            val active = currentSettings.effectiveThemeMode()
            val isAuto = currentSettings.seasonalThemeMode == SeasonalThemeMode.AUTO

            autoSwitchRef?.let { sw ->
                if (sw.isChecked != isAuto) {
                    isSyncingAutoSwitch = true
                    sw.isChecked = isAuto
                    isSyncingAutoSwitch = false
                }
            }

            swatchCards.forEach { (mode, pair) ->
                val (card, badgeView) = pair
                val sel = active == mode
                card.setBackgroundResource(if (sel) R.drawable.bg_bento_card_accent else R.drawable.bg_bento_card)
                if (sel) {
                    badgeView.visibility = View.VISIBLE
                    if (isAuto) {
                        badgeView.text = "Auto"
                        badgeView.textSize = 9f
                        badgeView.setTextColor(Color.parseColor("#E0F2FE"))
                        badgeView.setBackgroundResource(R.drawable.bg_pill_neutral)
                        badgeView.setPadding((6 * d).toInt(), (1 * d).toInt(), (6 * d).toInt(), (1 * d).toInt())
                        badgeView.layoutParams = FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.WRAP_CONTENT,
                            (18 * d).toInt()
                        ).apply { gravity = Gravity.TOP or Gravity.END }
                    } else {
                        badgeView.text = "✓"
                        badgeView.textSize = 11f
                        badgeView.setTextColor(Color.parseColor("#041614"))
                        badgeView.setBackgroundResource(R.drawable.bg_day_full)
                        badgeView.setPadding(0, 0, 0, 0)
                        badgeView.layoutParams = FrameLayout.LayoutParams(
                            (20 * d).toInt(),
                            (20 * d).toInt()
                        ).apply { gravity = Gravity.TOP or Gravity.END }
                    }
                } else {
                    badgeView.visibility = View.INVISIBLE
                }
            }
        }

        // 1. Gorna sekcja: Przelacznik „Auto sezonowy” z zywym statusem dat
        val autoCard = SupleSheetUi.createGroupCard(this, "Tryb sezonowy").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val (rowAuto, swAuto) = SupleSheetUi.createToggleRow(
            context = this,
            title = "Auto sezonowy",
            subtitle = SeasonalThemeMode.formatAutoLiveStatus(),
            checked = currentSettings.seasonalThemeMode == SeasonalThemeMode.AUTO,
            iconRes = R.drawable.ic_ui_sparkles,
            iconTintHex = "#F5D07A"
        ) { checked ->
            if (isSyncingAutoSwitch) return@createToggleRow
            currentSettings = repo.getSettings().withAutoSeasonalEnabled(checked)
            repo.saveSettings(currentSettings)
            HapticHelper.triggerClick(this@MainActivity)
            refreshSwatches()
            applyAppFestiveAtmosphere()
            val activeNow = currentSettings.effectiveThemeMode()
            if (activeNow.isFestive && currentSettings.festiveAnimationsEnabled) {
                festiveSnowOverlay.triggerCelebrationBurst()
            }
            WidgetUpdater.updateAll(this@MainActivity)
            onChanged()
        }
        autoSwitchRef = swAuto
        autoCard.addView(rowAuto)
        root.addView(autoCard)

        fun makeSwatchRow(modes: List<AppThemeMode>, topDp: Int): LinearLayout {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (topDp * d).toInt() }
            }
            modes.forEachIndexed { idx, mode ->
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                        if (idx > 0) marginStart = (8 * d).toInt()
                    }
                    setPadding((8 * d).toInt(), (8 * d).toInt(), (8 * d).toInt(), (8 * d).toInt())
                }

                val preview = FrameLayout(this).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        (48 * d).toInt()
                    )
                    setBackgroundResource(swatchBgRes(mode))
                    setPadding((8 * d).toInt(), (8 * d).toInt(), (8 * d).toInt(), (8 * d).toInt())
                }
                val miniBars = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                }
                val barColorTop = when (mode) {
                    AppThemeMode.LIGHT -> Color.parseColor("#CBD5E1")
                    AppThemeMode.NEW_YEAR -> Color.parseColor("#F5D07A")
                    AppThemeMode.CHRISTMAS -> Color.parseColor("#F59E0B")
                    AppThemeMode.WINTER -> Color.parseColor("#7DD3FC")
                    else -> Color.parseColor("#334155")
                }
                val barColorBot = when (mode) {
                    AppThemeMode.LIGHT -> Color.parseColor("#94A3B8")
                    AppThemeMode.NEW_YEAR -> Color.parseColor("#2DD4BF")
                    AppThemeMode.CHRISTMAS -> Color.parseColor("#FDE68A")
                    AppThemeMode.WINTER -> Color.parseColor("#38BDF8")
                    AppThemeMode.MATERIAL_YOU -> Color.parseColor("#A78BFA")
                    else -> Color.parseColor("#10B981")
                }
                miniBars.addView(View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (8 * d).toInt())
                    setBackgroundColor(barColorTop)
                })
                miniBars.addView(View(this).apply {
                    layoutParams = LinearLayout.LayoutParams((42 * d).toInt(), (6 * d).toInt()).apply {
                        topMargin = (6 * d).toInt()
                    }
                    setBackgroundColor(barColorBot)
                })
                preview.addView(miniBars)

                val checkBadge = TextView(this).apply {
                    layoutParams = FrameLayout.LayoutParams((20 * d).toInt(), (20 * d).toInt()).apply {
                        gravity = Gravity.TOP or Gravity.END
                    }
                    gravity = Gravity.CENTER
                    text = "✓"
                    textSize = 11f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#041614"))
                    setBackgroundResource(R.drawable.bg_day_full)
                }
                preview.addView(checkBadge)
                card.addView(preview)

                card.addView(TextView(this).apply {
                    text = mode.label
                    textSize = 11.5f
                    gravity = Gravity.CENTER
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#F8FAFC"))
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (6 * d).toInt() }
                })

                if (mode == AppThemeMode.LIGHT || mode == AppThemeMode.MATERIAL_YOU) {
                    card.addView(TextView(this).apply {
                        text = "Widget"
                        textSize = 9.5f
                        gravity = Gravity.CENTER
                        setTextColor(Color.parseColor("#94A3B8"))
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = (1 * d).toInt() }
                    })
                }

                card.setOnClickListener {
                    currentSettings = repo.getSettings().withManualThemeSelection(mode)
                    repo.saveSettings(currentSettings)
                    HapticHelper.triggerClick(this@MainActivity)
                    refreshSwatches()
                    applyAppFestiveAtmosphere()
                    if (mode.isFestive && currentSettings.festiveAnimationsEnabled) {
                        festiveSnowOverlay.triggerCelebrationBurst()
                    }
                    WidgetUpdater.updateAll(this@MainActivity)
                    onChanged()
                }
                swatchCards[mode] = Pair(card, checkBadge)
                row.addView(card)
            }
            return row
        }

        fun makeThemeSectionLabel(title: String, topDp: Int): TextView {
            return TextView(this).apply {
                text = title
                textSize = 11.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#94A3B8"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = (topDp * d).toInt()
                    bottomMargin = (6 * d).toInt()
                }
            }
        }

        // 2. Wszystkie motywy reczne w jednej spojnej siatce bez zagniezdzonych okien
        root.addView(makeThemeSectionLabel("Sezonowe", 14))
        root.addView(makeSwatchRow(listOf(AppThemeMode.NEW_YEAR, AppThemeMode.WINTER, AppThemeMode.CHRISTMAS), 0))
        root.addView(makeThemeSectionLabel("Codzienne", 12))
        root.addView(makeSwatchRow(listOf(AppThemeMode.DARK, AppThemeMode.LIGHT, AppThemeMode.MATERIAL_YOU), 0))

        // 3. Efekty
        val optGroup = SupleSheetUi.createGroupCard(this, "Efekty").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (14 * d).toInt() }
        }
        val (rowAnim, _) = SupleSheetUi.createToggleRow(
            context = this,
            title = "Animacje sezonowe i konfetti",
            subtitle = "Płynny śnieg, fajerwerki i konfetti przy 100%",
            checked = currentSettings.festiveAnimationsEnabled,
            iconRes = R.drawable.ic_ui_sparkle,
            iconTintHex = "#38BDF8"
        ) { checked ->
            currentSettings = repo.getSettings().copy(festiveAnimationsEnabled = checked)
            repo.saveSettings(currentSettings)
            HapticHelper.triggerClick(this@MainActivity)
            applyAppFestiveAtmosphere()
            WidgetUpdater.updateAll(this@MainActivity)
            onChanged()
        }
        optGroup.addView(rowAnim)
        root.addView(optGroup)

        refreshSwatches()

        SupleSheetUi.createSheet(
            context = this,
            title = "Wygląd i motywy",
            subtitle = "Wybierz tryb sezonowy lub ręczny styl aplikacji i widgetów",
            bodyView = root,
            actions = listOf(SheetAction("Gotowe", SheetActionStyle.PRIMARY))
        ).show()
    }

    private fun showWidgetScaleSheet(onChanged: () -> Unit) {
        val d = resources.displayMetrics.density
        var currentSettings = repo.getSettings()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (6 * d).toInt())
        }

        val segTrack = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundResource(R.drawable.bg_segmented_track)
            setPadding((4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt())
        }
        val scaleBtns = mutableMapOf<WidgetScaleMode, AppCompatButton>()
        lateinit var tvScaleInfo: TextView

        fun refreshScaleUi() {
            scaleBtns.forEach { (smode, btn) ->
                val sel = currentSettings.widgetScaleMode == smode
                if (sel) {
                    btn.setBackgroundResource(R.drawable.bg_segmented_active)
                    btn.setTextColor(Color.parseColor("#041614"))
                } else {
                    btn.setBackgroundColor(Color.TRANSPARENT)
                    btn.setTextColor(Color.parseColor("#94A3B8"))
                }
            }
            tvScaleInfo.text = when (currentSettings.widgetScaleMode) {
                WidgetScaleMode.AUTO -> "Polecane: ikony 3D i nazwy same powiększają się przy 1–2 suplementach i dopasowują przy 3–4 kafelkach na 4×2 i 4×1."
                WidgetScaleMode.MEDIUM -> "Kompaktowy, równy rozmiar — idealny, jeśli używasz małego widgetu i dłuższych nazw suplementów."
                WidgetScaleMode.LARGE -> "Maksymalna czytelność — wyraźnie większe ikony 3D i nazwy w każdym wariancie widgetu."
            }
        }

        WidgetScaleMode.entries.forEach { smode ->
            val btn = AppCompatButton(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, (40 * d).toInt(), 1f)
                text = smode.label
                textSize = 13f
                isAllCaps = false
                setTypeface(null, Typeface.BOLD)
                setOnClickListener {
                    currentSettings = repo.getSettings().copy(widgetScaleMode = smode)
                    repo.saveSettings(currentSettings)
                    HapticHelper.triggerClick(this@MainActivity)
                    refreshScaleUi()
                    WidgetUpdater.updateAll(this@MainActivity)
                    onChanged()
                }
            }
            scaleBtns[smode] = btn
            segTrack.addView(btn)
        }
        root.addView(segTrack)

        val infoCard = SupleSheetUi.createGroupCard(this, "Jak to działa").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        tvScaleInfo = TextView(this).apply {
            textSize = 12.5f
            setLineSpacing(2 * d, 1.0f)
            setTextColor(Color.parseColor("#CBD5E1"))
        }
        infoCard.addView(tvScaleInfo)
        root.addView(infoCard)

        refreshScaleUi()

        SupleSheetUi.createSheet(
            context = this,
            title = "Skala widgetu",
            subtitle = "Rozmiar ikon 3D i nazw na ekranie głównym",
            bodyView = root,
            actions = listOf(SheetAction("Gotowe", SheetActionStyle.PRIMARY)),
            titleIconRes = R.drawable.ic_ui_scale,
            titleIconTintHex = "#34D399"
        ).show()
    }

    private fun showPinWidgetsSheet() {
        val d = resources.displayMetrics.density
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (6 * d).toInt())
        }

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        fun makeWidgetCard(icon: String, title: String, desc: String, isPrimary: Boolean, onClick: () -> Unit): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (isPrimary) marginEnd = (6 * d).toInt() else marginStart = (6 * d).toInt()
                }
                setBackgroundResource(if (isPrimary) R.drawable.bg_bento_card_accent else R.drawable.bg_bento_card)
                setPadding((14 * d).toInt(), (14 * d).toInt(), (14 * d).toInt(), (14 * d).toInt())
                addView(TextView(this@MainActivity).apply {
                    text = icon
                    textSize = 24f
                })
                addView(TextView(this@MainActivity).apply {
                    text = title
                    textSize = 14.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#F8FAFC"))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (8 * d).toInt() }
                })
                addView(TextView(this@MainActivity).apply {
                    text = desc
                    textSize = 11f
                    setTextColor(Color.parseColor("#94A3B8"))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (3 * d).toInt() }
                })
                setOnClickListener { onClick() }
            }
        }

        var dialogRef: BottomSheetDialog? = null
        row.addView(
            makeWidgetCard(
                icon = "⊞",
                title = "Pełny 4×2",
                desc = "Kafelki 3D, postęp dnia, historia 7 dni i przycisk pory dnia.",
                isPrimary = true
            ) {
                dialogRef?.dismiss()
                pinWidget(SupplementWidgetProvider::class.java, "SupleWidget (4×2)")
            }
        )
        row.addView(
            makeWidgetCard(
                icon = "▬",
                title = "Kompakt 4×1",
                desc = "Wąski pasek szybkiego odhaczania z passą obok.",
                isPrimary = false
            ) {
                dialogRef?.dismiss()
                pinWidget(CompactSupplementWidgetProvider::class.java, "SupleWidget Kompakt (4×1)")
            }
        )
        root.addView(row)

        val dialog = SupleSheetUi.createSheet(
            context = this,
            title = "Widgety na pulpit",
            subtitle = "Pokazują pierwsze 4 kafelki zgodnie z kolejnością w aplikacji",
            bodyView = root,
            actions = listOf(SheetAction("Zamknij", SheetActionStyle.SECONDARY)),
            titleIconRes = R.drawable.ic_ui_widget,
            titleIconTintHex = "#818CF8"
        )
        dialogRef = dialog
        dialog.show()
    }

    private fun showBackupSheet() {
        val d = resources.displayMetrics.density
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (6 * d).toInt())
        }

        val infoCard = SupleSheetUi.createGroupCard(this, "Przenoszenie danych")
        infoCard.addView(TextView(this).apply {
            text = "Twoje dane są zapisane lokalnie na tym telefonie. Przed zmianą telefonu lub odinstalowaniem wyeksportuj plik JSON — przywrócisz nim suplementy, całą historię, passę i ustawienia."
            textSize = 12f
            setLineSpacing(2 * d, 1.0f)
            setTextColor(Color.parseColor("#CBD5E1"))
        })
        root.addView(infoCard)

        var dialogRef: BottomSheetDialog? = null
        val actGroup = SupleSheetUi.createGroupCard(this, "Akcje").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        actGroup.addView(
            SupleSheetUi.createChevronRow(
                context = this,
                title = "Eksportuj kopię",
                subtitle = "Zapisz plik kopii zapasowej w pamięci telefonu lub na Dysku",
                iconRes = R.drawable.ic_ui_export,
                iconTintHex = "#34D399"
            ) {
                dialogRef?.dismiss()
                exportBackupLauncher.launch("SupleWidget-kopia-${LocalDate.now()}.json")
            }
        )
        actGroup.addView(SupleSheetUi.createDivider(this))
        actGroup.addView(
            SupleSheetUi.createChevronRow(
                context = this,
                title = "Importuj kopię",
                subtitle = "Przywróć zapisane suplementy, historię i ustawienia",
                iconRes = R.drawable.ic_ui_import,
                iconTintHex = "#38BDF8"
            ) {
                dialogRef?.dismiss()
                importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            }
        )
        root.addView(actGroup)

        val dialog = SupleSheetUi.createSheet(
            context = this,
            title = "Kopia zapasowa",
            subtitle = "Eksport i import lokalnego pliku kopii",
            bodyView = root,
            actions = listOf(SheetAction("Zamknij", SheetActionStyle.SECONDARY)),
            titleIconRes = R.drawable.ic_ui_backup,
            titleIconTintHex = "#38BDF8"
        )
        dialogRef = dialog
        dialog.show()
    }

    private fun showAppUpdateSheet(onChanged: () -> Unit) {
        if (!BuildConfig.ENABLE_SELF_UPDATE) {
            showAboutAppSheet()
            return
        }
        val d = resources.displayMetrics.density
        val curVer = AppUpdateChecker.getCurrentVersionName(this)
        val pending = latestAvailableUpdate

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (6 * d).toInt())
        }

        val heroCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(if (pending != null) R.drawable.bg_bento_card_accent else R.drawable.bg_bento_card)
            setPadding((16 * d).toInt(), (14 * d).toInt(), (16 * d).toInt(), (14 * d).toInt())
        }
        heroCard.addView(TextView(this).apply {
            text = if (pending != null) "⬆ Dostępna wersja v${pending.versionName}" else "✓ SupleWidget v$curVer"
            textSize = 15.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
        })
        heroCard.addView(TextView(this).apply {
            text = "Aplikacja sprawdza nowe wydania w GitHub Releases i pozwala pobrać aktualizację w przeglądarce bez utraty danych."
            textSize = 12f
            setTextColor(Color.parseColor("#CBD5E1"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (4 * d).toInt() }
        })
        root.addView(heroCard)

        val optGroup = SupleSheetUi.createGroupCard(this, "Opcje").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        optGroup.addView(
            SupleSheetUi.createChevronRow(
                context = this,
                title = "Otwórz GitHub Releases",
                subtitle = "Lista wszystkich wydań i zmian",
                iconRes = R.drawable.ic_ui_globe,
                iconTintHex = "#38BDF8"
            ) {
                openExternalUrl(AppUpdateChecker.RELEASES_URL)
            }
        )
        root.addView(optGroup)

        val primaryLabel = if (pending != null) "Pobierz APK" else "Sprawdź teraz"
        SupleSheetUi.createSheet(
            context = this,
            title = "Aktualizacja",
            subtitle = "GitHub Releases • wersja v$curVer",
            bodyView = root,
            actions = listOf(
                SheetAction(primaryLabel, SheetActionStyle.PRIMARY) {
                    if (pending != null) {
                        showUpdateAvailableDialog(pending)
                    } else {
                        checkForUpdatesInteractive()
                    }
                    onChanged()
                },
                SheetAction("Zamknij", SheetActionStyle.SECONDARY)
            ),
            titleIconRes = R.drawable.ic_ui_update,
            titleIconTintHex = "#38BDF8"
        ).show()
    }

    private fun openExternalUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "Nie znaleziono przeglądarki internetowej", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(this, "Nie udało się otworzyć linku w przeglądarce", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showAboutAppSheet() {
        val d = resources.displayMetrics.density
        val curVer = AppUpdateChecker.getCurrentVersionName(this)
        val buildCode = BuildConfig.VERSION_CODE

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (6 * d).toInt())
        }

        val heroCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_bento_card)
            setPadding((15 * d).toInt(), (13 * d).toInt(), (15 * d).toInt(), (13 * d).toInt())
        }
        heroCard.addView(TextView(this).apply {
            text = "SupleWidget v$curVer (build $buildCode)"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
        })
        heroCard.addView(TextView(this).apply {
            text = "Darmowy, prywatny tracker suplementacji z widgetami 4×2 i 4×1. Bez konta, bez reklam — Twoje dane pozostają wyłącznie na urządzeniu."
            textSize = 12f
            setLineSpacing(2 * d, 1.0f)
            setTextColor(Color.parseColor("#CBD5E1"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (5 * d).toInt() }
        })
        root.addView(heroCard)

        val disclaimerCard = SupleSheetUi.createGroupCard(this, "Zastrzeżenie informacyjne").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        disclaimerCard.addView(TextView(this).apply {
            text = "Aplikacja ma charakter wyłącznie informacyjny i organizacyjny — nie stanowi porady medycznej ani dietetycznej."
            textSize = 12f
            setLineSpacing(2 * d, 1.0f)
            setTextColor(Color.parseColor("#E2E8F0"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (4 * d).toInt() }
        })
        root.addView(disclaimerCard)

        val legalGroup = SupleSheetUi.createGroupCard(this, "Dokumenty prawne").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        legalGroup.addView(
            SupleSheetUi.createChevronRow(
                context = this,
                title = "Polityka prywatności",
                subtitle = "kamilpio8888-hash.github.io/SupleWidget/privacy.html",
                iconRes = R.drawable.ic_ui_shield,
                iconTintHex = "#34D399"
            ) {
                openExternalUrl(PRIVACY_POLICY_URL)
            }
        )
        legalGroup.addView(SupleSheetUi.createDivider(this))
        legalGroup.addView(
            SupleSheetUi.createChevronRow(
                context = this,
                title = "Regulamin",
                subtitle = "kamilpio8888-hash.github.io/SupleWidget/terms.html",
                iconRes = R.drawable.ic_ui_document,
                iconTintHex = "#94A3B8"
            ) {
                openExternalUrl(TERMS_URL)
            }
        )
        root.addView(legalGroup)

        val licensesGroup = SupleSheetUi.createGroupCard(this, "Licencje Open Source").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        licensesGroup.addView(TextView(this).apply {
            text = "• ZXing Android Embedded (skaner kodów kreskowych) — Apache License 2.0\n" +
                "• AndroidX Core / AppCompat & Material Components — Apache License 2.0\n" +
                "• Kotlin Standard Library — Apache License 2.0"
            textSize = 11.5f
            setLineSpacing(3 * d, 1.0f)
            setTextColor(Color.parseColor("#94A3B8"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (4 * d).toInt() }
        })
        root.addView(licensesGroup)

        SupleSheetUi.createSheet(
            context = this,
            title = "O aplikacji",
            badgeText = "v$curVer",
            subtitle = "Informacje, prywatność i licencje",
            bodyView = root,
            actions = listOf(SheetAction("Zamknij", SheetActionStyle.PRIMARY)),
            titleIconRes = R.drawable.ic_ui_info,
            titleIconTintHex = "#94A3B8"
        ).show()
    }

    // =========================================================================
    // NARZEDZIA (ANALIZA EFSA / INTERAKCJI + CYKLOWANIE + RAPORTY)
    // =========================================================================

    private fun renderToolsTab() {
        val d = resources.displayMetrics.density
        val today = LocalDate.now()
        val items = repo.getSupplements()
        val report = SupplementInteractionEngine.analyzeStack(items)
        val activeCyclesCount = items.count { it.cycleMode != CycleMode.NONE }

        val interactionPill = when {
            report.hasConflicts && report.hasLimitWarnings -> "⚠ ${report.conflicts.size + report.limitWarnings.size}"
            report.hasLimitWarnings -> "⚠ ${report.limitWarnings.size} limit"
            report.hasConflicts -> "⚠ ${report.conflicts.size} konfl."
            report.duplicatedNutrients.isNotEmpty() -> "${report.duplicatedNutrients.size} dupl."
            else -> "✓ OK"
        }
        val interactionSub = when {
            report.hasLimitWarnings -> "Przekroczony orientacyjny limit EFSA — dotknij po szczegóły"
            report.hasConflicts -> "Wykryto konflikt wchłaniania — rozdziel pory 1 kliknięciem"
            else -> "Sumowanie składników, limity EFSA (UL), konflikty i synergie"
        }

        tabToolsContainer.removeAllViews()

        // Czysty naglowek zakladki (bez uchwytu Bottom Sheeta i przycisku X)
        tabToolsContainer.addView(TextView(this).apply {
            text = "Narzędzia"
            textSize = 21f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
        })
        tabToolsContainer.addView(TextView(this).apply {
            text = "Analiza składników, cykle i dane"
            textSize = 12f
            setTextColor(Color.parseColor("#94A3B8"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (2 * d).toInt() }
        })

        val toolsPanelBg = obsidianPanelBgRes()
        val mainToolsGroup = SupleSheetUi.createGroupCard(this, "Analiza i harmonogramy").apply {
            setBackgroundResource(toolsPanelBg)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (14 * d).toInt() }
        }
        mainToolsGroup.addView(
            SupleSheetUi.createChevronRow(
                context = this,
                title = "Limity EFSA i interakcje",
                subtitle = interactionSub,
                trailingPill = interactionPill,
                iconRes = R.drawable.ic_ui_flask,
                iconTintHex = "#34D399"
            ) {
                showInteractionsDialog()
            }
        )
        mainToolsGroup.addView(SupleSheetUi.createDivider(this))
        mainToolsGroup.addView(
            SupleSheetUi.createChevronRow(
                context = this,
                title = "Cyklowanie (ON/OFF i sezonowe)",
                subtitle = "Planuj przerwy np. 8 tyg. ON / 2 tyg. OFF lub sezon D3",
                trailingPill = if (activeCyclesCount > 0) "$activeCyclesCount akt." else "Brak",
                iconRes = R.drawable.ic_ui_cycle,
                iconTintHex = "#2DD4BF"
            ) {
                showCyclesManagerSheet()
            }
        )
        tabToolsContainer.addView(mainToolsGroup)

        val extraToolsGroup = SupleSheetUi.createGroupCard(this, "Dane").apply {
            setBackgroundResource(toolsPanelBg)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        extraToolsGroup.addView(
            SupleSheetUi.createChevronRow(
                context = this,
                title = "Kopia zapasowa",
                subtitle = "Eksport i import suplementów, historii oraz ustawień",
                iconRes = R.drawable.ic_ui_backup,
                iconTintHex = "#38BDF8"
            ) {
                showBackupSheet()
            }
        )
        tabToolsContainer.addView(extraToolsGroup)
    }

    private fun showCyclesManagerSheet() {
        val d = resources.displayMetrics.density
        val today = LocalDate.now()
        val items = repo.getSupplements()
        var dialogRef: BottomSheetDialog? = null

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (8 * d).toInt())
        }

        val group = SupleSheetUi.createGroupCard(this, "Wybierz suplement do konfiguracji cyklu")
        items.forEachIndexed { idx, item ->
            if (idx > 0) group.addView(SupleSheetUi.createDivider(this))
            val info = item.cyclePhaseOn(today)
            val pill = when {
                !info.isEnabled -> "Stale"
                !info.isOnPhase -> "⏸ Przerwa"
                else -> info.shortBadge
            }
            group.addView(
                SupleSheetUi.createChevronRow(
                    context = this,
                    iconText = SupplementIcons.shortEmojiForIcon(item.icon),
                    title = item.name,
                    subtitle = info.detailText,
                    trailingPill = pill
                ) {
                    dialogRef?.dismiss()
                    showCycleEditorSheet(item) {
                        showCyclesManagerSheet()
                    }
                }
            )
        }
        root.addView(group)

        val dialog = SupleSheetUi.createSheet(
            context = this,
            title = "Cyklowanie suplementów",
            subtitle = "Podczas przerwy suplement znika z widgetu i nie przerywa passy",
            bodyView = root,
            actions = listOf(SheetAction("Gotowe", SheetActionStyle.PRIMARY)),
            titleIconRes = R.drawable.ic_ui_cycle,
            titleIconTintHex = "#38BDF8"
        )
        dialogRef = dialog
        dialog.show()
    }

    private fun showCycleEditorSheet(item: SupplementItem, onSaved: () -> Unit = {}) {
        val d = resources.displayMetrics.density
        var draftCycleMode = item.cycleMode
        var draftCycleOnWeeks = item.cycleOnWeeks.coerceIn(1, 52)
        var draftCycleOffWeeks = item.cycleOffWeeks.coerceIn(1, 26)
        var draftCycleStartDate = item.cycleStartDate.ifBlank { LocalDate.now().toString() }
        var draftSeasonStartMonth = item.cycleSeasonStartMonth.coerceIn(1, 12)
        var draftSeasonEndMonth = item.cycleSeasonEndMonth.coerceIn(1, 12)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (8 * d).toInt())
        }

        val cycleCard = SupleSheetUi.createGroupCard(this, "Tryb cyklu")
        val cycleSegTrack = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundResource(R.drawable.bg_segmented_track)
            setPadding((3 * d).toInt(), (3 * d).toInt(), (3 * d).toInt(), (3 * d).toInt())
        }
        val cycleModeBtns = mutableMapOf<CycleMode, AppCompatButton>()

        val cycleWeeksBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * d).toInt() }
        }
        val cycleSeasonBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * d).toInt() }
        }
        val tvCyclePreview = TextView(this).apply {
            textSize = 11.5f
            setTextColor(Color.parseColor("#7DD3FC"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * d).toInt() }
        }

        lateinit var tvOnWeeksVal: TextView
        lateinit var tvOffWeeksVal: TextView
        lateinit var tvStartMonthVal: TextView
        lateinit var tvEndMonthVal: TextView

        fun refreshCycleUi() {
            cycleModeBtns.forEach { (cm, btn) ->
                val sel = draftCycleMode == cm
                if (sel) {
                    btn.setBackgroundResource(R.drawable.bg_segmented_active)
                    btn.setTextColor(Color.parseColor("#041614"))
                } else {
                    btn.setBackgroundColor(Color.TRANSPARENT)
                    btn.setTextColor(Color.parseColor("#94A3B8"))
                }
            }
            cycleWeeksBox.visibility = if (draftCycleMode == CycleMode.WEEKS_ON_OFF) View.VISIBLE else View.GONE
            cycleSeasonBox.visibility = if (draftCycleMode == CycleMode.SEASONAL) View.VISIBLE else View.GONE
            tvOnWeeksVal.text = "$draftCycleOnWeeks tyg."
            tvOffWeeksVal.text = "$draftCycleOffWeeks tyg."
            tvStartMonthVal.text = PolishDateLabels.monthShort(draftSeasonStartMonth)
            tvEndMonthVal.text = PolishDateLabels.monthShort(draftSeasonEndMonth)

            val preview = item.copy(
                cycleMode = draftCycleMode,
                cycleOnWeeks = draftCycleOnWeeks,
                cycleOffWeeks = draftCycleOffWeeks,
                cycleStartDate = if (draftCycleMode == CycleMode.WEEKS_ON_OFF) draftCycleStartDate else "",
                cycleSeasonStartMonth = draftSeasonStartMonth,
                cycleSeasonEndMonth = draftSeasonEndMonth
            ).cyclePhaseOn(LocalDate.now())
            tvCyclePreview.text = if (draftCycleMode == CycleMode.NONE) {
                "Suplement aktywny stale według wybranych dni tygodnia."
            } else {
                "Dziś: ${preview.detailText}."
            }
        }

        CycleMode.entries.forEach { cm ->
            val btn = AppCompatButton(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, (36 * d).toInt(), 1f)
                text = cm.label
                textSize = 11.5f
                isAllCaps = false
                setTypeface(null, Typeface.BOLD)
                setOnClickListener {
                    draftCycleMode = cm
                    if (cm == CycleMode.WEEKS_ON_OFF && draftCycleStartDate.isBlank()) {
                        draftCycleStartDate = LocalDate.now().toString()
                    }
                    HapticHelper.triggerClick(this@MainActivity)
                    refreshCycleUi()
                }
            }
            cycleModeBtns[cm] = btn
            cycleSegTrack.addView(btn)
        }
        cycleCard.addView(cycleSegTrack)

        fun makeStepper(title: String, onDec: () -> Unit, onInc: () -> Unit): Pair<LinearLayout, TextView> {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (6 * d).toInt() }
            }
            row.addView(TextView(this).apply {
                text = title
                textSize = 12f
                setTextColor(Color.parseColor("#CBD5E1"))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            val tvVal = TextView(this).apply {
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#38BDF8"))
                gravity = Gravity.CENTER
                minWidth = (58 * d).toInt()
            }
            row.addView(AppCompatButton(this).apply {
                layoutParams = LinearLayout.LayoutParams((34 * d).toInt(), (32 * d).toInt())
                text = "−"
                setTextColor(Color.parseColor("#F8FAFC"))
                setBackgroundResource(R.drawable.bg_sheet_btn_secondary)
                setOnClickListener { onDec(); refreshCycleUi() }
            })
            row.addView(tvVal)
            row.addView(AppCompatButton(this).apply {
                layoutParams = LinearLayout.LayoutParams((34 * d).toInt(), (32 * d).toInt())
                text = "+"
                setTextColor(Color.parseColor("#041614"))
                setBackgroundResource(R.drawable.bg_sheet_btn_primary)
                setOnClickListener { onInc(); refreshCycleUi() }
            })
            return Pair(row, tvVal)
        }

        val wkPresetRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(Triple("8 ON / 2 OFF", 8, 2), Triple("4 ON / 1 OFF", 4, 1), Triple("12 ON / 4 OFF", 12, 4)).forEachIndexed { i, (lbl, onW, offW) ->
            wkPresetRow.addView(AppCompatButton(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, (32 * d).toInt(), 1f).apply {
                    if (i > 0) marginStart = (4 * d).toInt()
                }
                text = lbl
                textSize = 10.5f
                isAllCaps = false
                setTextColor(Color.parseColor("#CBD5E1"))
                setBackgroundResource(R.drawable.bg_sheet_btn_secondary)
                setOnClickListener {
                    draftCycleOnWeeks = onW
                    draftCycleOffWeeks = offW
                    refreshCycleUi()
                }
            })
        }
        cycleWeeksBox.addView(wkPresetRow)
        val (rOn, tOn) = makeStepper("Branie (faza ON)", { draftCycleOnWeeks = (draftCycleOnWeeks - 1).coerceAtLeast(1) }, { draftCycleOnWeeks = (draftCycleOnWeeks + 1).coerceAtMost(52) })
        tvOnWeeksVal = tOn
        cycleWeeksBox.addView(rOn)
        val (rOff, tOff) = makeStepper("Przerwa (faza OFF)", { draftCycleOffWeeks = (draftCycleOffWeeks - 1).coerceAtLeast(1) }, { draftCycleOffWeeks = (draftCycleOffWeeks + 1).coerceAtMost(26) })
        tvOffWeeksVal = tOff
        cycleWeeksBox.addView(rOff)
        cycleWeeksBox.addView(AppCompatButton(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (6 * d).toInt() }
            minHeight = (36 * d).toInt()
            text = "Zacznij cykl od dziś"
            textSize = 11.5f
            isAllCaps = false
            setTextColor(Color.parseColor("#BAE6FD"))
            setBackgroundResource(R.drawable.bg_sheet_btn_secondary)
            setPadding((12 * d).toInt(), (6 * d).toInt(), (12 * d).toInt(), (6 * d).toInt())
            setOnClickListener {
                draftCycleStartDate = LocalDate.now().toString()
                HapticHelper.triggerClick(this@MainActivity)
                refreshCycleUi()
            }
        })
        cycleCard.addView(cycleWeeksBox)

        val seasPresetRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(Triple("Zima Paź–Kwi", 10, 4), Triple("Wrz–Mar", 9, 3), Triple("Lato Maj–Wrz", 5, 9)).forEachIndexed { i, (lbl, sM, eM) ->
            seasPresetRow.addView(AppCompatButton(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, (32 * d).toInt(), 1f).apply {
                    if (i > 0) marginStart = (4 * d).toInt()
                }
                text = lbl
                textSize = 10.5f
                isAllCaps = false
                setTextColor(Color.parseColor("#CBD5E1"))
                setBackgroundResource(R.drawable.bg_sheet_btn_secondary)
                setOnClickListener {
                    draftSeasonStartMonth = sM
                    draftSeasonEndMonth = eM
                    refreshCycleUi()
                }
            })
        }
        cycleSeasonBox.addView(seasPresetRow)
        val (rSM, tSM) = makeStepper("Miesiąc startu", { draftSeasonStartMonth = if (draftSeasonStartMonth <= 1) 12 else draftSeasonStartMonth - 1 }, { draftSeasonStartMonth = if (draftSeasonStartMonth >= 12) 1 else draftSeasonStartMonth + 1 })
        tvStartMonthVal = tSM
        cycleSeasonBox.addView(rSM)
        val (rEM, tEM) = makeStepper("Miesiąc końca", { draftSeasonEndMonth = if (draftSeasonEndMonth <= 1) 12 else draftSeasonEndMonth - 1 }, { draftSeasonEndMonth = if (draftSeasonEndMonth >= 12) 1 else draftSeasonEndMonth + 1 })
        tvEndMonthVal = tEM
        cycleSeasonBox.addView(rEM)
        cycleCard.addView(cycleSeasonBox)

        cycleCard.addView(tvCyclePreview)
        root.addView(cycleCard)
        refreshCycleUi()

        SupleSheetUi.createSheet(
            context = this,
            title = "Cykl: ${item.name}",
            subtitle = "ON/OFF tygodniowy lub aktywność sezonowa",
            bodyView = root,
            actions = listOf(
                SheetAction("Zapisz cykl", SheetActionStyle.PRIMARY) {
                    val fresh = repo.getSupplementById(item.id) ?: item
                    repo.upsertSupplement(
                        fresh.copy(
                            cycleMode = draftCycleMode,
                            cycleOnWeeks = draftCycleOnWeeks,
                            cycleOffWeeks = draftCycleOffWeeks,
                            cycleStartDate = if (draftCycleMode == CycleMode.WEEKS_ON_OFF) draftCycleStartDate else "",
                            cycleSeasonStartMonth = draftSeasonStartMonth,
                            cycleSeasonEndMonth = draftSeasonEndMonth
                        )
                    )
                    HapticHelper.triggerClick(this)
                    AlarmScheduler.scheduleAll(this)
                    refreshAll()
                    Toast.makeText(this, "Zapisano cykl dla ${fresh.name} ✓", Toast.LENGTH_SHORT).show()
                    onSaved()
                },
                SheetAction("Anuluj", SheetActionStyle.SECONDARY)
            ),
            titleIconRes = R.drawable.ic_ui_cycle,
            titleIconTintHex = "#38BDF8"
        ).show()
    }

    // =========================================================================
    // SZCZEGOLY DNIA (PO KLIKNIECIU KOLKA Z PASKA 7 DNI W APLIKACJI / WIDGECIE)
    // =========================================================================

    private fun showDayDetailsSheet(date: LocalDate) {
        val d = resources.displayMetrics.density
        val today = LocalDate.now()
        val summary = repo.getDaySummary(date, today)
        val supplements = repo.getSupplements()
        val dateFmt = DateTimeFormatter.ofPattern("dd.MM.yyyy")
        val formattedDate = dateFmt.format(date)
        val dayFullName = when (date.dayOfWeek) {
            java.time.DayOfWeek.MONDAY -> "Poniedziałek"
            java.time.DayOfWeek.TUESDAY -> "Wtorek"
            java.time.DayOfWeek.WEDNESDAY -> "Środa"
            java.time.DayOfWeek.THURSDAY -> "Czwartek"
            java.time.DayOfWeek.FRIDAY -> "Piątek"
            java.time.DayOfWeek.SATURDAY -> "Sobota"
            java.time.DayOfWeek.SUNDAY -> "Niedziela"
        }
        val dayTitlePrefix = when (date) {
            today -> "Dziś"
            today.minusDays(1) -> "Wczoraj"
            else -> dayFullName
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (8 * d).toInt())
        }

        // Status zamrozenia i podsumowanie dnia
        val statusBadge = when {
            summary.isFrozen -> "❄️ Zamrożony"
            summary.isFull -> "✓ Komplet"
            summary.isDayOff -> "Dzień wolny"
            summary.isPartial -> "${summary.completedDoses}/${summary.requiredDoses}"
            else -> "0/${summary.requiredDoses}"
        }

        if (summary.isFrozen) {
            val frozenCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_btn_freeze_active)
                setPadding((12 * d).toInt(), (10 * d).toInt(), (12 * d).toInt(), (10 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (10 * d).toInt() }
            }
            val viaTravel = !repo.isExplicitlyFrozen(date) && repo.isTravelModeEnabled()
            frozenCard.addView(TextView(this).apply {
                text = if (viaTravel) {
                    "✈️ Dzień zamrożony (Tryb wyjazdu)"
                } else {
                    "❄️ Ten dzień był zamrożony"
                }
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#E0F2FE"))
            })
            frozenCard.addView(TextView(this).apply {
                text = "Seria dni została zachowana mimo niepełnych dawek."
                textSize = 11.5f
                setTextColor(Color.parseColor("#BAE6FD"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (2 * d).toInt() }
            })
            root.addView(frozenCard)
        }

        data class TakenRowData(
            val item: SupplementItem,
            val count: Int,
            val target: Int,
            val times: List<String>,
            val skippedNames: List<String>
        )
        data class MissedRowData(
            val item: SupplementItem,
            val count: Int,
            val target: Int
        )

        val takenList = mutableListOf<TakenRowData>()
        val missedList = mutableListOf<MissedRowData>()

        supplements.forEach { item ->
            val activeOnDate = item.isActiveOn(date)
            val target = repo.getTargetForDate(item, date)
            val count = repo.getCount(item.id, date)
            val times = repo.getDoseTimeLabelsForDate(item.id, date)
            val skippedSubs = if (item.hasBundle()) {
                val stMap = repo.getBundledSubStatuses(item, date)
                item.bundledItems.filter { stMap[it.id] == BundledSubStatus.SKIPPED }.map { it.name }
            } else {
                emptyList()
            }

            if (count > 0) {
                takenList.add(TakenRowData(item, count, target, times, skippedSubs))
            }
            if (activeOnDate && count < target) {
                missedList.add(MissedRowData(item, count, target))
            }
        }

        // Sekcja 1: Przyjete suplementy z godzinami
        val takenGroup = SupleSheetUi.createGroupCard(this, "✓ Przyjęte suplementy (${takenList.size})")
        if (takenList.isEmpty()) {
            takenGroup.addView(TextView(this).apply {
                text = "Brak odhaczonych suplementów w tym dniu."
                textSize = 12f
                setTextColor(Color.parseColor("#94A3B8"))
            })
        } else {
            takenList.forEachIndexed { idx, entry ->
                if (idx > 0) takenGroup.addView(SupleSheetUi.createDivider(this))
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, (6 * d).toInt(), 0, (6 * d).toInt())
                }
                row.addView(ImageView(this).apply {
                    layoutParams = LinearLayout.LayoutParams((24 * d).toInt(), (24 * d).toInt()).apply {
                        marginEnd = (10 * d).toInt()
                    }
                    setImageResource(SupplementIcons.drawableForIcon(entry.item.icon))
                })
                val col = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = (8 * d).toInt()
                    }
                }
                col.addView(TextView(this).apply {
                    text = entry.item.name
                    textSize = 13.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#F8FAFC"))
                })
                val detailParts = mutableListOf<String>()
                if (entry.times.isNotEmpty()) {
                    detailParts.add("🕒 ${entry.times.joinToString(", ")}")
                } else {
                    detailParts.add("Zaliczone")
                }
                if (entry.skippedNames.isNotEmpty()) {
                    detailParts.add("pominięto: ${entry.skippedNames.joinToString(", ")}")
                }
                col.addView(TextView(this).apply {
                    text = detailParts.joinToString(" • ")
                    textSize = 11f
                    setTextColor(Color.parseColor("#A7F3D0"))
                })
                row.addView(col)
                row.addView(TextView(this).apply {
                    text = "${entry.count}/${entry.target}"
                    textSize = 11.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(if (entry.count >= entry.target) Color.parseColor("#34D399") else Color.parseColor("#FBBF24"))
                    setBackgroundResource(if (entry.count >= entry.target) R.drawable.bg_pill_done else R.drawable.bg_pill_amber)
                    setPadding((8 * d).toInt(), (3 * d).toInt(), (8 * d).toInt(), (3 * d).toInt())
                })
                takenGroup.addView(row)
            }
        }
        root.addView(takenGroup)

        // Sekcja 2: Czego zabraklo
        val missedGroup = SupleSheetUi.createGroupCard(this, "○ Czego zabrakło (${missedList.size})").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        if (summary.isDayOff) {
            missedGroup.addView(TextView(this).apply {
                text = "Dzień wolny — brak zaplanowanych dawek."
                textSize = 12f
                setTextColor(Color.parseColor("#94A3B8"))
            })
        } else if (missedList.isEmpty()) {
            missedGroup.addView(TextView(this).apply {
                text = "✓ Komplet — niczego nie zabrakło!"
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#34D399"))
            })
        } else {
            missedList.forEachIndexed { idx, entry ->
                if (idx > 0) missedGroup.addView(SupleSheetUi.createDivider(this))
                val missing = (entry.target - entry.count).coerceAtLeast(1)
                val blocksLabel = entry.item.orderedTimeBlocks().joinToString(", ") { it.label }
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, (6 * d).toInt(), 0, (6 * d).toInt())
                }
                row.addView(ImageView(this).apply {
                    layoutParams = LinearLayout.LayoutParams((24 * d).toInt(), (24 * d).toInt()).apply {
                        marginEnd = (10 * d).toInt()
                    }
                    setImageResource(SupplementIcons.drawableForIcon(entry.item.icon))
                })
                val col = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = (8 * d).toInt()
                    }
                }
                col.addView(TextView(this).apply {
                    text = entry.item.name
                    textSize = 13.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#E2E8F0"))
                })
                col.addView(TextView(this).apply {
                    val missWord = if (missing == 1) "brakuje 1 dawki" else "brakuje $missing dawek"
                    text = "$blocksLabel • $missWord"
                    textSize = 11f
                    setTextColor(Color.parseColor("#94A3B8"))
                })
                row.addView(col)
                row.addView(TextView(this).apply {
                    text = "${entry.count}/${entry.target}"
                    textSize = 11.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#FCA5A5"))
                    setBackgroundResource(R.drawable.bg_pill_danger)
                    setPadding((8 * d).toInt(), (3 * d).toInt(), (8 * d).toInt(), (3 * d).toInt())
                })
                missedGroup.addView(row)
            }
        }
        root.addView(missedGroup)

        val waterMl = repo.getWaterIntakeMl(date)
        if (repo.getSettings().waterTrackerEnabled && waterMl > 0) {
            val goal = repo.getSettings().waterDailyGoalMl
            root.addView(TextView(this).apply {
                text = "Nawodnienie tego dnia: $waterMl / $goal ml"
                textSize = 11.5f
                gravity = Gravity.CENTER_VERTICAL
                setTextColor(Color.parseColor("#7DD3FC"))
                SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_water, "#38BDF8", sizeDp = 13, paddingDp = 5)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (10 * d).toInt() }
            })
        }

        val daySubtitle = if (summary.isFrozen) {
            "Dawki: ${summary.completedDoses}/${summary.requiredDoses} • Zamrożony"
        } else {
            "Dawki: ${summary.completedDoses}/${summary.requiredDoses}"
        }
        SupleSheetUi.createSheet(
            context = this,
            title = "$dayTitlePrefix • $formattedDate",
            badgeText = statusBadge,
            subtitle = daySubtitle,
            bodyView = root,
            actions = listOf(
                SheetAction("Zamknij", SheetActionStyle.PRIMARY),
                SheetAction("Edytuj ten dzień", SheetActionStyle.SECONDARY) {
                    showEditDayDialog(date, formattedDate)
                }
            )
        ).show()
    }

    private fun showEditDayDialog(date: LocalDate, formattedDate: String) {
        val supplements = repo.getSupplements()
        val counts = supplements.associate { it.id to repo.getCount(it.id, date) }.toMutableMap()
        val d = resources.displayMetrics.density

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (6 * d).toInt())
        }

        val group = SupleSheetUi.createGroupCard(this, "Dawki w tym dniu")
        supplements.forEachIndexed { idx, item ->
            if (idx > 0) group.addView(SupleSheetUi.createDivider(this))
            val target = repo.getTargetForDate(item, date)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, (8 * d).toInt(), 0, (8 * d).toInt())
            }
            row.addView(ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams((28 * d).toInt(), (28 * d).toInt()).apply {
                    marginEnd = (10 * d).toInt()
                }
                setImageResource(SupplementIcons.drawableForIcon(item.icon))
            })
            val tvName = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                text = item.name
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#F8FAFC"))
            }
            val tvVal = TextView(this).apply {
                text = "${counts[item.id]}/$target"
                textSize = 14.5f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                minWidth = (44 * d).toInt()
                setTextColor(Color.parseColor("#38BDF8"))
            }
            val btnSize = (36 * d).toInt()
            val btnMinus = AppCompatButton(this).apply {
                layoutParams = LinearLayout.LayoutParams(btnSize, btnSize)
                text = "−"
                setTextColor(Color.parseColor("#F8FAFC"))
                setBackgroundResource(R.drawable.bg_sheet_btn_secondary)
                setOnClickListener {
                    val cur = counts[item.id] ?: 0
                    if (cur > 0) {
                        counts[item.id] = cur - 1
                        tvVal.text = "${counts[item.id]}/$target"
                        HapticHelper.triggerClick(this@MainActivity)
                    }
                }
            }
            val btnPlus = AppCompatButton(this).apply {
                layoutParams = LinearLayout.LayoutParams(btnSize, btnSize)
                text = "+"
                setTextColor(Color.parseColor("#041614"))
                setBackgroundResource(R.drawable.bg_sheet_btn_primary)
                setOnClickListener {
                    val cur = counts[item.id] ?: 0
                    if (cur < target) {
                        counts[item.id] = cur + 1
                        tvVal.text = "${counts[item.id]}/$target"
                        HapticHelper.triggerClick(this@MainActivity)
                    }
                }
            }
            row.addView(tvName)
            row.addView(btnMinus)
            row.addView(tvVal)
            row.addView(btnPlus)
            group.addView(row)
        }
        container.addView(group)

        SupleSheetUi.createSheet(
            context = this,
            title = "Edycja dnia",
            subtitle = formattedDate,
            bodyView = container,
            actions = listOf(
                SheetAction("Zapisz zmiany", SheetActionStyle.PRIMARY) {
                    supplements.forEach { item ->
                        val v = counts[item.id] ?: 0
                        repo.setCount(item.id, v, date, adjustStock = (date == LocalDate.now()), recordLearningTime = false)
                    }
                    refreshAll()
                },
                SheetAction("Anuluj", SheetActionStyle.SECONDARY)
            ),
            titleIconRes = R.drawable.ic_ui_edit,
            titleIconTintHex = "#34D399"
        ).show()
    }

    private fun showWeeklySummaryDialog() {
        val d = resources.displayMetrics.density
        val report = repo.getWeeklySummaryReport()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (6 * d).toInt())
        }

        val ringCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_bento_card_accent)
            setPadding((16 * d).toInt(), (14 * d).toInt(), (16 * d).toInt(), (14 * d).toInt())
        }
        val bigRing = MiniPercentRingView(this).apply {
            layoutParams = LinearLayout.LayoutParams((82 * d).toInt(), (82 * d).toInt()).apply {
                marginEnd = (16 * d).toInt()
            }
            setPercent(report.regularityPercent, "7 dni")
        }
        ringCard.addView(bigRing)
        val ringTextCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        ringTextCol.addView(TextView(this).apply {
            text = when {
                report.regularityPercent >= 90 -> "Świetna regularność!"
                report.regularityPercent >= 70 -> "Dobre tempo w tym tygodniu"
                report.activeDaysCount == 0 -> "Brak aktywnych dni"
                else -> "Warto podkręcić regularność"
            }
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F8FAFC"))
        })
        val freezeNote = if (report.frozenDaysCount > 0) " • ${report.frozenDaysCount} zamr." else ""
        ringTextCol.addView(TextView(this).apply {
            text = "Pełne dni (100%): ${report.fullDaysCount}/${report.activeDaysCount}$freezeNote"
            textSize = 12f
            setTextColor(Color.parseColor("#BAE6FD"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (3 * d).toInt() }
        })
        ringCard.addView(ringTextCol)
        root.addView(ringCard)

        val statsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (10 * d).toInt() }
        }
        fun makeStatTile(
            label: String,
            value: String,
            marginStartDp: Int,
            marginEndDp: Int,
            valueIconRes: Int? = null,
            valueIconTint: String = "#FB923C"
        ): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = (marginStartDp * d).toInt()
                    marginEnd = (marginEndDp * d).toInt()
                }
                setBackgroundResource(R.drawable.bg_bento_card)
                setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
                addView(TextView(this@MainActivity).apply {
                    text = label
                    textSize = 11f
                    setTextColor(Color.parseColor("#94A3B8"))
                })
                addView(TextView(this@MainActivity).apply {
                    text = value
                    textSize = 18f
                    gravity = Gravity.CENTER_VERTICAL
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#F8FAFC"))
                    if (valueIconRes != null) {
                        SupleSheetUi.setCompoundIconStart(this, valueIconRes, valueIconTint, sizeDp = 17, paddingDp = 6)
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (3 * d).toInt() }
                })
            }
        }
        statsRow.addView(makeStatTile("Zaliczone dawki", "${report.totalCompletedDoses}/${report.totalRequiredDoses}", 0, 5))
        statsRow.addView(makeStatTile("Aktualna passa", PolishDateLabels.formatDays(report.currentStreak), 5, 0, R.drawable.ic_ui_flame, "#FB923C"))
        root.addView(statsRow)

        val missedCard = SupleSheetUi.createGroupCard(this, "Na co zwrócić uwagę").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (10 * d).toInt() }
        }
        missedCard.addView(TextView(this).apply {
            text = if (report.mostMissedName != null && report.mostMissedCount > 0) {
                "Najczęściej uciekało: ${report.mostMissedName} (${report.mostMissedCount}× w ostatnich 7 dniach)"
            } else if (report.activeDaysCount == 0) {
                "Brak aktywnych dni do oceny w tym tygodniu."
            } else {
                "Zero pominiętych dawek — kompletny tydzień! ✓"
            }
            textSize = 13f
            setTextColor(if (report.mostMissedCount > 0) Color.parseColor("#FDE68A") else Color.parseColor("#34D399"))
        })
        root.addView(missedCard)

        if (report.avgWaterMl > 0) {
            val waterCard = SupleSheetUi.createGroupCard(this, "Nawodnienie (7 dni)").apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (10 * d).toInt() }
            }
            val goalMl = repo.getSettings().waterDailyGoalMl
            waterCard.addView(TextView(this).apply {
                text = "Średnio wypijano: ${report.avgWaterMl} ml / dzień (cel: $goalMl ml)"
                textSize = 13f
                gravity = Gravity.CENTER_VERTICAL
                setTextColor(Color.parseColor("#7DD3FC"))
                SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_water, "#38BDF8", sizeDp = 14, paddingDp = 6)
            })
            root.addView(waterCard)
        }

        SupleSheetUi.createSheet(
            context = this,
            title = "Raport 7 dni",
            subtitle = "Podsumowanie regularności",
            bodyView = root,
            actions = listOf(
                SheetAction("OK", SheetActionStyle.PRIMARY),
                SheetAction("Wyślij testowy push", SheetActionStyle.SECONDARY) {
                    ensureNotificationPermissionIfNeeded()
                    val sent = NotificationHelper.showWeeklySummary(this)
                    Toast.makeText(
                        this,
                        if (sent) "Wysłano podsumowanie na pasek powiadomień ✓" else "Włącz zgodę na powiadomienia dla SupleWidget",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            ),
            titleIconRes = R.drawable.ic_ui_chart,
            titleIconTintHex = "#34D399"
        ).show()
    }

    private fun showSupplementEditorDialog(existing: SupplementItem?) {
        val d = resources.displayMetrics.density
        val isNew = existing == null
        var draftTarget = existing?.targetPerDay ?: 1
        var selectedIcon = SupplementIcons.normalizeKey(existing?.icon ?: SupplementIcons.FORM_CAPSULE)
        var userPickedIconManually = !isNew
        val draftDays = (existing?.activeDays ?: setOf(1, 2, 3, 4, 5, 6, 7)).toMutableSet()
        val draftBlocks = (existing?.orderedTimeBlocks()?.toSet() ?: setOf(TimeOfDayBlock.MORNING)).toMutableSet()
        var draftCycleMode = existing?.cycleMode ?: CycleMode.NONE
        var draftCycleOnWeeks = (existing?.cycleOnWeeks ?: 8).coerceIn(1, 52)
        var draftCycleOffWeeks = (existing?.cycleOffWeeks ?: 2).coerceIn(1, 26)
        var draftCycleStartDate = existing?.cycleStartDate?.ifBlank { LocalDate.now().toString() } ?: LocalDate.now().toString()
        var draftSeasonStartMonth = (existing?.cycleSeasonStartMonth ?: 10).coerceIn(1, 12)
        var draftSeasonEndMonth = (existing?.cycleSeasonEndMonth ?: 4).coerceIn(1, 12)
        val draftBarcode = existing?.barcode ?: ""
        val draftIngredientsNote = existing?.ingredientsNote ?: ""
        val draftBundledItems = (existing?.bundledItems ?: emptyList()).toMutableList()
        val idsToMergeOnSave = mutableSetOf<String>()
        var lastScannedSubBarcode = ""
        var onBundleChangedCallback: (() -> Unit)? = null

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((18 * d).toInt(), (4 * d).toInt(), (18 * d).toInt(), (10 * d).toInt())
        }

        fun addLabel(text: String, target: LinearLayout = root): TextView {
            val tv = TextView(this).apply {
                this.text = text
                textSize = 12f
                setTextColor(Color.parseColor("#94A3B8"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (10 * d).toInt() }
            }
            target.addView(tv)
            return tv
        }

        fun makeEditText(initial: String, hintText: String, inputType: Int = InputType.TYPE_CLASS_TEXT): EditText {
            return EditText(this).apply {
                setText(initial)
                hint = hintText
                this.inputType = inputType
                setTextColor(Color.parseColor("#F8FAFC"))
                setHintTextColor(Color.parseColor("#64748B"))
                setBackgroundResource(R.drawable.bg_input)
                setPadding((12 * d).toInt(), (10 * d).toInt(), (12 * d).toInt(), (10 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (4 * d).toInt() }
            }
        }

        // =====================================================================
        // KROK 1: NAZWA KAFELKA I IKONA 3D
        // =====================================================================
        addLabel("1. Nazwa kafelka (np. Poranne witaminy, Po treningu, Wieczór)")
        val etName = makeEditText(existing?.name ?: "", "np. Poranne witaminy, Po treningu, Kreatyna")
        root.addView(etName)

        addLabel("Krótka nazwa na widget (opcjonalnie)")
        val etWidgetShortName = makeEditText(
            existing?.widgetShortName ?: "",
            "np. Kreatyna (puste = używa pełnej nazwy powyżej)"
        )
        root.addView(etWidgetShortName)

        addLabel("Forma suplementu — ikona 3D (Styl Glossy)")
        val iconGrid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (6 * d).toInt() }
        }
        val iconWraps = mutableMapOf<String, LinearLayout>()
        fun refreshIconSelection() {
            iconWraps.forEach { (key, box) ->
                box.setBackgroundResource(
                    if (selectedIcon == key) R.drawable.bg_card_due else R.drawable.bg_card_pending
                )
            }
        }
        SupplementIcons.FORM_OPTIONS.chunked(3).forEachIndexed { rIdx, rowOpts ->
            val iconRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (rIdx > 0) topMargin = (6 * d).toInt()
                }
            }
            rowOpts.forEachIndexed { cIdx, opt ->
                val box = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, (62 * d).toInt(), 1f).apply {
                        if (cIdx > 0) marginStart = (5 * d).toInt()
                    }
                    gravity = Gravity.CENTER
                    setPadding((4 * d).toInt(), (5 * d).toInt(), (4 * d).toInt(), (4 * d).toInt())
                    setOnClickListener {
                        selectedIcon = opt.key
                        userPickedIconManually = true
                        refreshIconSelection()
                    }
                }
                box.addView(ImageView(this).apply {
                    layoutParams = LinearLayout.LayoutParams((32 * d).toInt(), (32 * d).toInt())
                    setImageResource(opt.drawableRes)
                })
                box.addView(TextView(this).apply {
                    text = opt.label
                    textSize = 10f
                    setTextColor(Color.parseColor("#CBD5E1"))
                    maxLines = 1
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (2 * d).toInt() }
                })
                iconWraps[opt.key] = box
                iconRow.addView(box)
            }
            iconGrid.addView(iconRow)
        }
        refreshIconSelection()
        root.addView(iconGrid)

        // =====================================================================
        // KROK 2: SUPLEMENTY PODPIETE POD TEN KAFELEK (1 klik = wszystkie)
        // =====================================================================
        val bundleCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (14 * d).toInt() }
            setBackgroundResource(R.drawable.bg_fluid_glass_panel)
            setPadding((12 * d).toInt(), (10 * d).toInt(), (12 * d).toInt(), (10 * d).toInt())
        }

        val tvBundleTitle = TextView(this).apply {
            text = "2. Suplementy w tym kafelku (1 klik = wszystkie)"
            textSize = 12.5f
            gravity = Gravity.CENTER_VERTICAL
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#34D399"))
            SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_package, "#34D399", sizeDp = 14, paddingDp = 6)
        }
        bundleCard.addView(tvBundleTitle)

        val tvBundleHint = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (3 * d).toInt() }
            text = "Zeskanuj opakowania lub dodaj suplementy ręcznie — po zeskanowaniu od razu zobaczysz zalecaną dawkę do przyjęcia."
            textSize = 10.5f
            setTextColor(Color.parseColor("#94A3B8"))
        }
        bundleCard.addView(tvBundleHint)

        val bundleListContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (7 * d).toInt() }
        }
        bundleCard.addView(bundleListContainer)

        val tvBundleScanProgress = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (6 * d).toInt() }
            textSize = 10.5f
            setTextColor(Color.parseColor("#38BDF8"))
            visibility = View.GONE
        }
        bundleCard.addView(tvBundleScanProgress)

        val btnReopenGoogleForSub = AppCompatButton(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                (32 * d).toInt()
            ).apply { topMargin = (5 * d).toInt() }
            text = "Auto-import z Google"
            textSize = 10.5f
            isAllCaps = false
            setPadding((10 * d).toInt(), 0, (10 * d).toInt(), 0)
            setTextColor(Color.parseColor("#F8FAFC"))
            setBackgroundResource(R.drawable.bg_card_due)
            SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_bolt, "#38BDF8", sizeDp = 13, paddingDp = 5)
            visibility = View.GONE
        }
        bundleCard.addView(btnReopenGoogleForSub)

        val bundleBtnRow1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * d).toInt() }
        }

        val btnAddSubScan = AppCompatButton(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f).apply {
                marginEnd = (5 * d).toInt()
            }
            minHeight = (40 * d).toInt()
            text = "Skanuj kod"
            textSize = 11.5f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            isAllCaps = false
            setPadding((10 * d).toInt(), 0, (10 * d).toInt(), 0)
            setTextColor(Color.parseColor("#F8FAFC"))
            setBackgroundResource(R.drawable.bg_card_due)
            SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_camera, "#38BDF8", sizeDp = 14, paddingDp = 5)
        }

        val btnAddSubEan = AppCompatButton(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f)
            minHeight = (40 * d).toInt()
            text = "Wpisz kod"
            textSize = 11.5f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            isAllCaps = false
            setPadding((10 * d).toInt(), 0, (10 * d).toInt(), 0)
            setTextColor(Color.parseColor("#E2E8F0"))
            setBackgroundResource(R.drawable.bg_card_pending)
            SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_keyboard, "#CBD5E1", sizeDp = 14, paddingDp = 5)
        }
        bundleBtnRow1.addView(btnAddSubScan)
        bundleBtnRow1.addView(btnAddSubEan)
        bundleCard.addView(bundleBtnRow1)

        val bundleBtnRow2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (6 * d).toInt() }
        }

        val btnAddSubManual = AppCompatButton(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, (35 * d).toInt(), 1f)
            text = "Dodaj ręcznie"
            textSize = 11f
            isAllCaps = false
            setPadding((10 * d).toInt(), 0, (10 * d).toInt(), 0)
            setTextColor(Color.parseColor("#CBD5E1"))
            setBackgroundResource(R.drawable.bg_card_pending)
            SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_edit, "#CBD5E1", sizeDp = 13, paddingDp = 5)
        }

        val btnMergeExistingTile = AppCompatButton(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, (35 * d).toInt(), 1.15f).apply {
                marginStart = (5 * d).toInt()
            }
            text = "Przenieś kafelek"
            textSize = 11f
            isAllCaps = false
            setPadding((10 * d).toInt(), 0, (10 * d).toInt(), 0)
            setTextColor(Color.parseColor("#7DD3FC"))
            setBackgroundResource(R.drawable.bg_card_pending)
            SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_import, "#7DD3FC", sizeDp = 13, paddingDp = 5)
        }
        bundleBtnRow2.addView(btnAddSubManual)
        bundleBtnRow2.addView(btnMergeExistingTile)
        bundleCard.addView(bundleBtnRow2)
        root.addView(bundleCard)

        /**
         * Otwiera okno podpinania lub edycji pojedynczego suplementu w kafelku.
         * Jesli przekazano scannedDraft, wyswietla na samej gorze wyrozniona karte
         * z automatycznie wykryta dawka do przyjecia!
         */
        fun showBundledSubItemDialog(
            editIndex: Int?,
            scannedDraft: ScannedSupplementDraft? = null
        ) {
            val existingSub = if (editIndex != null && editIndex in draftBundledItems.indices) {
                draftBundledItems[editIndex]
            } else {
                null
            }
            val subBarcode = scannedDraft?.barcode ?: existingSub?.barcode ?: ""
            val subIngredients = scannedDraft?.ingredientsNote ?: existingSub?.ingredientsNote ?: ""
            var subUnitsPerIntake = (scannedDraft?.unitsPerIntake ?: existingSub?.effectiveUnitsPerIntake() ?: 1).coerceIn(1, 20)

            val subRoot = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding((18 * d).toInt(), (4 * d).toInt(), (18 * d).toInt(), (8 * d).toInt())
            }

            // Wyrozniona karta dawki po zeskanowaniu
            if (scannedDraft != null) {
                val doseCallout = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    setBackgroundResource(R.drawable.bg_interaction_synergy)
                    setPadding((12 * d).toInt(), (10 * d).toInt(), (12 * d).toInt(), (10 * d).toInt())
                }
                doseCallout.addView(TextView(this@MainActivity).apply {
                    text = "Zalecana dawka do przyjęcia"
                    textSize = 11.5f
                    gravity = Gravity.CENTER_VERTICAL
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#6EE7B7"))
                    SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_pill, "#6EE7B7", sizeDp = 13, paddingDp = 5)
                })
                doseCallout.addView(TextView(this@MainActivity).apply {
                    text = scannedDraft.effectiveDoseLabel()
                    textSize = 16.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#F8FAFC"))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (3 * d).toInt() }
                })
                val sourceMeta = buildString {
                    if (scannedDraft.doseNote.isNotBlank()) {
                        append(scannedDraft.doseNote)
                    } else if (scannedDraft.doseConfirmedFromSource) {
                        append("Odczytano z opisu produktu")
                    } else {
                        append("Dawka orientacyjna — zweryfikuj na etykiecie")
                    }
                    append(" • ${scannedDraft.sourceName}")
                }
                doseCallout.addView(TextView(this@MainActivity).apply {
                    text = sourceMeta
                    textSize = 10.5f
                    setTextColor(Color.parseColor("#CBD5E1"))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (3 * d).toInt() }
                })

                val detectedTags = SupplementInteractionEngine.detectTagsFromText(
                    "${scannedDraft.displayName} ${scannedDraft.ingredientsNote}"
                )
                if (detectedTags.isNotEmpty()) {
                    doseCallout.addView(TextView(this@MainActivity).apply {
                        text = "Rozpoznany skład: " + detectedTags.joinToString(", ") { it.displayName }
                        textSize = 10.5f
                        gravity = Gravity.CENTER_VERTICAL
                        setTextColor(Color.parseColor("#7DD3FC"))
                        SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_flask, "#7DD3FC", sizeDp = 12, paddingDp = 5)
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = (4 * d).toInt() }
                    })
                }
                subRoot.addView(doseCallout)
            }

            fun subLbl(t: String) {
                subRoot.addView(TextView(this@MainActivity).apply {
                    text = t
                    textSize = 11.5f
                    setTextColor(Color.parseColor("#94A3B8"))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (9 * d).toInt() }
                })
            }

            subLbl("Nazwa suplementu")
            val etSubName = makeEditText(
                scannedDraft?.displayName ?: existingSub?.name ?: "",
                "np. Witamina D3, Omega-3, Cynk"
            )
            subRoot.addView(etSubName)

            subLbl("Dawka do przyjęcia (wyświetlana na kafelku)")
            val etSubDose = makeEditText(
                scannedDraft?.effectiveDoseLabel() ?: existingSub?.doseHint ?: "",
                "np. 1 kaps. dziennie (4000 IU), 2 tabl., 5 g"
            )
            subRoot.addView(etSubDose)

            subLbl("Ile sztuk/porcji schodzi z opakowania przy 1 kliknięciu")
            val unitsRow = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (5 * d).toInt() }
            }
            val tvUnitsVal = TextView(this@MainActivity).apply {
                text = "$subUnitsPerIntake szt./klik"
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#38BDF8"))
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            unitsRow.addView(AppCompatButton(this@MainActivity).apply {
                layoutParams = LinearLayout.LayoutParams((40 * d).toInt(), (36 * d).toInt())
                text = "−"
                setTextColor(Color.parseColor("#F8FAFC"))
                setBackgroundResource(R.drawable.bg_card_pending)
                setOnClickListener {
                    if (subUnitsPerIntake > 1) {
                        subUnitsPerIntake--
                        tvUnitsVal.text = "$subUnitsPerIntake szt./klik"
                    }
                }
            })
            unitsRow.addView(tvUnitsVal)
            unitsRow.addView(AppCompatButton(this@MainActivity).apply {
                layoutParams = LinearLayout.LayoutParams((40 * d).toInt(), (36 * d).toInt())
                text = "+"
                setTextColor(Color.parseColor("#F8FAFC"))
                setBackgroundResource(R.drawable.bg_card_pending)
                setOnClickListener {
                    if (subUnitsPerIntake < 12) {
                        subUnitsPerIntake++
                        tvUnitsVal.text = "$subUnitsPerIntake szt./klik"
                    }
                }
            })
            subRoot.addView(unitsRow)

            val swSubStock = SwitchCompat(this@MainActivity).apply {
                SupleSheetUi.styleSwitch(this)
                text = "Śledź zapas tego opakowania"
                isChecked = when {
                    scannedDraft != null -> scannedDraft.stockCapacity != null
                    existingSub != null -> existingSub.stockEnabled
                    else -> true
                }
                setTextColor(Color.parseColor("#F8FAFC"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (10 * d).toInt() }
            }
            subRoot.addView(swSubStock)

            val initCap = scannedDraft?.stockCapacity ?: existingSub?.stockCapacity ?: 60
            val initRem = scannedDraft?.stockCapacity ?: existingSub?.stockRemaining ?: 60
            val initUnit = scannedDraft?.stockUnit ?: existingSub?.stockUnit ?: "kaps."

            val stockRow = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (6 * d).toInt() }
            }
            val etSubRem = makeEditText(initRem.toString(), "Zostało", InputType.TYPE_CLASS_NUMBER).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = (5 * d).toInt() }
            }
            val etSubCap = makeEditText(initCap.toString(), "Opak.", InputType.TYPE_CLASS_NUMBER).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = (5 * d).toInt() }
            }
            val etSubUnit = makeEditText(initUnit, "kaps.").apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            stockRow.addView(etSubRem)
            stockRow.addView(etSubCap)
            stockRow.addView(etSubUnit)
            subRoot.addView(stockRow)

            subLbl("Zostało / Pełne opak. / Jednostka")

            val dialogTitle = when {
                scannedDraft != null -> "Rozpoznano suplement"
                existingSub != null -> "Edytuj: ${existingSub.name}"
                else -> "Podepnij suplement do kafelka"
            }
            val positiveLabel = if (existingSub != null) "Zapisz zmiany" else "Podepnij do kafelka"

            SupleSheetUi.createSheet(
                context = this@MainActivity,
                title = dialogTitle,
                subtitle = "Składnik podpięty pod ten kafelek",
                bodyView = subRoot,
                titleIconRes = R.drawable.ic_ui_pill,
                titleIconTintHex = "#34D399",
                actions = listOf(
                    SheetAction(positiveLabel, SheetActionStyle.PRIMARY, dismissAfterClick = false) { subDlg ->
                        val sName = etSubName.text.toString().trim()
                        if (sName.isBlank()) {
                            Toast.makeText(this@MainActivity, "Wpisz nazwę suplementu", Toast.LENGTH_SHORT).show()
                            return@SheetAction
                        }
                        val sRem = (etSubRem.text.toString().trim().toIntOrNull() ?: 60).coerceAtLeast(0)
                        val sCap = (etSubCap.text.toString().trim().toIntOrNull() ?: maxOf(sRem, 60)).coerceAtLeast(maxOf(sRem, 1))
                        val sUnit = etSubUnit.text.toString().trim().ifBlank { "kaps." }
                        val built = BundledSupplement(
                            id = existingSub?.id ?: "sub_${System.currentTimeMillis()}_${draftBundledItems.size}",
                            name = sName,
                            doseHint = etSubDose.text.toString().trim(),
                            unitsPerIntake = subUnitsPerIntake,
                            stockEnabled = swSubStock.isChecked,
                            stockRemaining = sRem,
                            stockCapacity = sCap,
                            stockUnit = sUnit,
                            barcode = subBarcode,
                            ingredientsNote = subIngredients.ifBlank { sName }
                        )
                        if (editIndex != null && editIndex in draftBundledItems.indices) {
                            draftBundledItems[editIndex] = built
                        } else if (draftBundledItems.size < SupplementRepository.MAX_BUNDLED_ITEMS) {
                            draftBundledItems.add(built)
                        }
                        if (!userPickedIconManually) {
                            val detectedForm = scannedDraft?.icon
                                ?: BarcodeProductLookup.inferIcon("${built.name} ${built.ingredientsNote}", built.stockUnit)
                            selectedIcon = SupplementIcons.normalizeKey(detectedForm)
                            refreshIconSelection()
                        }
                        tvBundleScanProgress.visibility = View.VISIBLE
                        tvBundleScanProgress.text = "✓ Podpięto: ${built.name} — ${built.displayDose()}"
                        tvBundleScanProgress.setTextColor(Color.parseColor("#34D399"))
                        btnReopenGoogleForSub.visibility = View.GONE
                        HapticHelper.triggerClick(this@MainActivity)
                        onBundleChangedCallback?.invoke()
                        subDlg.dismiss()
                    },
                    SheetAction("Anuluj", SheetActionStyle.SECONDARY)
                )
            ).show()
        }

        fun lookupBarcodeForSubItem(rawCode: String) {
            val normalized = BarcodeProductLookup.normalizeBarcode(rawCode)
            lastScannedSubBarcode = normalized
            tvBundleScanProgress.visibility = View.VISIBLE
            tvBundleScanProgress.text = "⏳ Szukam kodu $normalized i zalecanej dawki..."
            tvBundleScanProgress.setTextColor(Color.parseColor("#38BDF8"))
            btnReopenGoogleForSub.visibility = View.GONE
            btnAddSubScan.isEnabled = false
            btnAddSubEan.isEnabled = false

            BarcodeProductLookup.lookupAsync(this@MainActivity, normalized) { result ->
                btnAddSubScan.isEnabled = draftBundledItems.size < SupplementRepository.MAX_BUNDLED_ITEMS
                btnAddSubEan.isEnabled = draftBundledItems.size < SupplementRepository.MAX_BUNDLED_ITEMS
                when (result) {
                    is BarcodeLookupResult.Found -> {
                        tvBundleScanProgress.text = "✓ Znaleziono: ${result.draft.displayName} • Dawka: ${result.draft.effectiveDoseLabel()}"
                        tvBundleScanProgress.setTextColor(Color.parseColor("#34D399"))
                        HapticHelper.triggerClick(this@MainActivity)
                        showBundledSubItemDialog(editIndex = null, scannedDraft = result.draft)
                    }
                    is BarcodeLookupResult.NotFound -> {
                        tvBundleScanProgress.text = "🌐 Otwieram Auto-import z Google dla $normalized..."
                        tvBundleScanProgress.setTextColor(Color.parseColor("#7DD3FC"))
                        btnReopenGoogleForSub.visibility = View.VISIBLE
                        GoogleWebBarcodeDialog.show(this@MainActivity, result.barcode) { importedDraft ->
                            tvBundleScanProgress.text = "✓ Pobrano z Google: ${importedDraft.displayName} • Dawka: ${importedDraft.effectiveDoseLabel()}"
                            tvBundleScanProgress.setTextColor(Color.parseColor("#34D399"))
                            btnReopenGoogleForSub.visibility = View.GONE
                            showBundledSubItemDialog(editIndex = null, scannedDraft = importedDraft)
                        }
                    }
                    is BarcodeLookupResult.Error -> {
                        tvBundleScanProgress.text = "⚠ ${result.message}"
                        tvBundleScanProgress.setTextColor(Color.parseColor("#FCA5A5"))
                        btnReopenGoogleForSub.visibility = if (normalized.length >= 6 && !normalized.startsWith("http", ignoreCase = true)) {
                            View.VISIBLE
                        } else {
                            View.GONE
                        }
                    }
                }
            }
        }

        btnReopenGoogleForSub.setOnClickListener {
            if (lastScannedSubBarcode.length >= 6) {
                GoogleWebBarcodeDialog.show(this@MainActivity, lastScannedSubBarcode) { importedDraft ->
                    showBundledSubItemDialog(editIndex = null, scannedDraft = importedDraft)
                }
            }
        }

        btnAddSubManual.setOnClickListener {
            showBundledSubItemDialog(null, null)
        }

        btnAddSubScan.setOnClickListener {
            startBarcodeScan { rawCode ->
                lookupBarcodeForSubItem(rawCode)
            }
        }

        btnAddSubEan.setOnClickListener {
            val input = EditText(this@MainActivity).apply {
                hint = "np. 5902114019761"
                inputType = InputType.TYPE_CLASS_NUMBER
                setText(lastScannedSubBarcode)
                setTextColor(Color.parseColor("#F8FAFC"))
                setHintTextColor(Color.parseColor("#64748B"))
                setBackgroundResource(R.drawable.bg_input)
                setPadding((14 * d).toInt(), (10 * d).toInt(), (14 * d).toInt(), (10 * d).toInt())
            }
            val wrap = LinearLayout(this@MainActivity).apply {
                setPadding((18 * d).toInt(), (10 * d).toInt(), (18 * d).toInt(), (4 * d).toInt())
                addView(input, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ))
            }
            SupleSheetUi.createSheet(
                context = this@MainActivity,
                title = "Kod kreskowy",
                subtitle = "Wpisz numer z opakowania (min. 6 cyfr)",
                bodyView = wrap,
                actions = listOf(
                    SheetAction("Szukaj online", SheetActionStyle.PRIMARY, dismissAfterClick = false) { eanDlg ->
                        val entered = input.text.toString().trim()
                        if (entered.length >= 6) {
                            eanDlg.dismiss()
                            lookupBarcodeForSubItem(entered)
                        } else {
                            Toast.makeText(this@MainActivity, "Wpisz poprawny kod (min. 6 cyfr)", Toast.LENGTH_SHORT).show()
                        }
                    },
                    SheetAction("Anuluj", SheetActionStyle.SECONDARY)
                ),
                titleIconRes = R.drawable.ic_ui_keyboard,
                titleIconTintHex = "#38BDF8"
            ).show()
        }

        btnMergeExistingTile.setOnClickListener {
            val mergeable = repo.getSupplements().filter {
                it.id != existing?.id && !idsToMergeOnSave.contains(it.id)
            }
            if (mergeable.isEmpty()) return@setOnClickListener
            val listItems = mergeable.map {
                val lbl = "${SupplementIcons.shortEmojiForIcon(it.icon)} ${it.name}"
                val sub = if (it.hasBundle()) "Zestaw • ${it.bundledItems.size} składników" else it.hints.ifBlank { "Pojedynczy suplement" }
                Pair(lbl, sub)
            }

            SupleSheetUi.showActionListSheet(
                context = this@MainActivity,
                title = "Przenieś kafelek do zestawu",
                subtitle = "Po zapisaniu scalony kafelek zostanie połączony z tym zestawem",
                items = listItems,
                titleIconRes = R.drawable.ic_ui_package,
                titleIconTintHex = "#7DD3FC"
            ) { which ->
                val chosen = mergeable[which]
                if (chosen.hasBundle()) {
                    chosen.bundledItems.forEach { sub ->
                        if (draftBundledItems.size < SupplementRepository.MAX_BUNDLED_ITEMS) {
                            draftBundledItems.add(sub)
                        }
                    }
                } else if (draftBundledItems.size < SupplementRepository.MAX_BUNDLED_ITEMS) {
                    draftBundledItems.add(
                        BundledSupplement(
                            id = "sub_${System.currentTimeMillis()}",
                            name = chosen.name,
                            doseHint = chosen.hints,
                            unitsPerIntake = 1,
                            stockEnabled = chosen.stockEnabled,
                            stockRemaining = chosen.stockRemaining,
                            stockCapacity = chosen.stockCapacity,
                            stockUnit = chosen.stockUnit,
                            barcode = chosen.barcode,
                            ingredientsNote = chosen.ingredientsNote.ifBlank { chosen.name }
                        )
                    )
                }
                idsToMergeOnSave.add(chosen.id)
                tvBundleScanProgress.visibility = View.VISIBLE
                tvBundleScanProgress.text = "✓ Dodano „${chosen.name}” do tego kafelka (osobny kafelek zniknie po Zapisz)."
                tvBundleScanProgress.setTextColor(Color.parseColor("#34D399"))
                HapticHelper.triggerClick(this@MainActivity)
                onBundleChangedCallback?.invoke()
            }
        }

        // =====================================================================
        // KROK 3: HARMONOGRAM, PORY DNIA I POWIADOMIENIA
        // =====================================================================
        addLabel("Liczba odhaczeń dziennie (1–6)")
        val stepperRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (6 * d).toInt() }
        }
        val tvTarget = TextView(this).apply {
            text = "${draftTarget}x dziennie"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#38BDF8"))
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        stepperRow.addView(AppCompatButton(this).apply {
            layoutParams = LinearLayout.LayoutParams((44 * d).toInt(), (40 * d).toInt())
            text = "−"
            setTextColor(Color.parseColor("#F8FAFC"))
            setBackgroundResource(R.drawable.bg_card_pending)
            setOnClickListener {
                if (draftTarget > 1) {
                    draftTarget--
                    tvTarget.text = "${draftTarget}x dziennie"
                }
            }
        })
        stepperRow.addView(tvTarget)
        stepperRow.addView(AppCompatButton(this).apply {
            layoutParams = LinearLayout.LayoutParams((44 * d).toInt(), (40 * d).toInt())
            text = "+"
            setTextColor(Color.parseColor("#F8FAFC"))
            setBackgroundResource(R.drawable.bg_card_pending)
            setOnClickListener {
                if (draftTarget < SupplementRepository.MAX_TARGET) {
                    draftTarget++
                    tvTarget.text = "${draftTarget}x dziennie"
                }
            }
        })
        root.addView(stepperRow)

        val lblSingleHints = addLabel("Opis dawki (gdy kafelek jest pojedynczy, bez listy powyżej)")
        val etHints = makeEditText(existing?.hints ?: "", "np. Rano 2.5g, Po treningu 2.5g")
        root.addView(etHints)

        addLabel("Godziny przypomnień push (opcjonalne — auto-nauka zastąpi je po zebraniu prób)")
        val etReminders = makeEditText(existing?.reminderTimes ?: "", "np. 08:30, 18:00 (lub puste = tylko auto-nauka)")
        root.addView(etReminders)

        if (existing != null) {
            val learnCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (8 * d).toInt() }
                setBackgroundResource(R.drawable.bg_fluid_glass_panel)
                setPadding((11 * d).toInt(), (9 * d).toInt(), (11 * d).toInt(), (9 * d).toInt())
            }

            val tvLearnHeader = TextView(this).apply {
                val learnActive = repo.getSettings().smartRemindersEnabled
                text = if (learnActive) {
                    "Automatyczne uczenie godzin (aktywne)"
                } else {
                    "Automatyczne uczenie godzin (wyłączone w Ustawieniach)"
                }
                textSize = 11.5f
                gravity = Gravity.CENTER_VERTICAL
                setTypeface(null, Typeface.BOLD)
                val headerColor = if (learnActive) "#7DD3FC" else "#94A3B8"
                setTextColor(Color.parseColor(headerColor))
                SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_clock, headerColor, sizeDp = 13, paddingDp = 5)
            }
            learnCard.addView(tvLearnHeader)

            val tvLearnDetails = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (4 * d).toInt() }
                textSize = 11f
                setTextColor(Color.parseColor("#CBD5E1"))
            }
            learnCard.addView(tvLearnDetails)

            val btnResetLearn = AppCompatButton(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    (32 * d).toInt()
                ).apply { topMargin = (7 * d).toInt() }
                text = "Resetuj wyuczone godziny"
                textSize = 10.5f
                isAllCaps = false
                setPadding((10 * d).toInt(), 0, (10 * d).toInt(), 0)
                setTextColor(Color.parseColor("#F8FAFC"))
                setBackgroundResource(R.drawable.bg_card_pending)
                SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_cycle, "#94A3B8", sizeDp = 13, paddingDp = 5)
            }
            learnCard.addView(btnResetLearn)

            fun refreshLearnBox() {
                val statuses = repo.getDoseLearningStatuses(existing)
                val showPrefix = statuses.size > 1
                val sNow = repo.getSettings()
                val baseText = statuses.joinToString("\n") { it.formatSummaryLine(showPrefix) }
                val hasAnyKnown = (0 until existing.targetPerDay).any { idx ->
                    repo.getResolvedReminder(existing, idx) != null
                }
                tvLearnDetails.text = if (sNow.visualDueHighlightEnabled && sNow.visualDueOnlyKnownTimeEnabled && !hasAnyKnown) {
                    "$baseText\nRamka „TERAZ” odpali się po wpisaniu godziny lub wyuczeniu nawyku."
                } else {
                    baseText
                }
                btnResetLearn.visibility = if (repo.hasLearnedSamples(existing.id)) View.VISIBLE else View.GONE
            }

            btnResetLearn.setOnClickListener {
                repo.clearLearnedTimes(existing.id)
                AlarmScheduler.scheduleAll(this@MainActivity)
                refreshLearnBox()
                refreshAll()
                Toast.makeText(this@MainActivity, "Zresetowano historię godzin dla: ${existing.name}", Toast.LENGTH_SHORT).show()
            }

            refreshLearnBox()
            root.addView(learnCard)
        }

        addLabel("Pory dnia (do odhaczania grupowego — można wybrać kilka)")
        val blocksRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (6 * d).toInt() }
        }
        val blockButtons = mutableMapOf<TimeOfDayBlock, AppCompatButton>()
        fun refreshBlockButtons() {
            blockButtons.forEach { (blk, btn) ->
                val active = draftBlocks.contains(blk)
                btn.setBackgroundResource(if (active) R.drawable.bg_card_due else R.drawable.bg_card_pending)
                btn.setTextColor(if (active) Color.parseColor("#F8FAFC") else Color.parseColor("#64748B"))
            }
        }
        TimeOfDayBlock.entries.forEachIndexed { idx, blk ->
            val btn = AppCompatButton(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, (38 * d).toInt(), 1f).apply {
                    if (idx > 0) marginStart = (4 * d).toInt()
                }
                text = "${blk.emoji} ${blk.shortLabel}"
                textSize = 11f
                isAllCaps = false
            }
            blockButtons[blk] = btn
            blocksRow.addView(btn)
        }
        refreshBlockButtons()
        root.addView(blocksRow)

        val tvLiveInteraction = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * d).toInt() }
            textSize = 11f
            setPadding((10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt())
            visibility = View.GONE
        }
        root.addView(tvLiveInteraction)

        fun updateLiveInteractionPreview() {
            if (!repo.getSettings().interactionHintsEnabled) {
                tvLiveInteraction.visibility = View.GONE
                return
            }
            val draftName = etName.text.toString().trim()
            if (draftName.isBlank() && draftIngredientsNote.isBlank() && draftBundledItems.isEmpty()) {
                tvLiveInteraction.visibility = View.GONE
                return
            }
            val previewId = existing?.id ?: "__draft_preview__"
            val previewItem = SupplementItem(
                id = previewId,
                name = draftName.ifBlank { "Nowy kafelek" },
                icon = selectedIcon,
                targetPerDay = draftTarget,
                hints = etHints.text.toString().trim(),
                timeBlocks = draftBlocks.toSet(),
                ingredientsNote = draftIngredientsNote,
                bundledItems = draftBundledItems.toList()
            )
            val combinedList = repo.getSupplements().filter {
                it.id != previewId && !idsToMergeOnSave.contains(it.id)
            } + previewItem
            val report = SupplementInteractionEngine.analyzeStack(combinedList)

            val relevantConflict = report.conflicts.firstOrNull {
                it.primaryItemId == previewId || it.secondaryItemId == previewId
            }
            val relevantLimit = report.limitWarnings.firstOrNull()
            val relevantSynergy = report.synergies.firstOrNull {
                it.primaryItemId == previewId || it.title.contains(previewItem.name, ignoreCase = true)
            }
            val relevantTip = report.tips.firstOrNull {
                it.primaryItemId == previewId || it.title.contains(previewItem.name, ignoreCase = true)
            }

            when {
                relevantLimit != null -> {
                    tvLiveInteraction.visibility = View.VISIBLE
                    tvLiveInteraction.setBackgroundResource(R.drawable.bg_interaction_conflict)
                    tvLiveInteraction.setTextColor(Color.parseColor("#FDE68A"))
                    tvLiveInteraction.text = "⚠ Limit dzienny (${relevantLimit.nutrient.displayName}): ${relevantLimit.formattedTotal()} / ${relevantLimit.formattedLimit()}\n${relevantLimit.nutrient.limitNote}"
                }
                relevantConflict != null -> {
                    tvLiveInteraction.visibility = View.VISIBLE
                    tvLiveInteraction.setBackgroundResource(R.drawable.bg_interaction_conflict)
                    tvLiveInteraction.setTextColor(Color.parseColor("#FDE68A"))
                    tvLiveInteraction.text = "⚠ Konflikt: ${relevantConflict.title}\n${relevantConflict.description}"
                }
                relevantSynergy != null -> {
                    tvLiveInteraction.visibility = View.VISIBLE
                    tvLiveInteraction.setBackgroundResource(R.drawable.bg_interaction_synergy)
                    tvLiveInteraction.setTextColor(Color.parseColor("#6EE7B7"))
                    tvLiveInteraction.text = "✨ ${relevantSynergy.title}\n${relevantSynergy.description}"
                }
                relevantTip != null -> {
                    tvLiveInteraction.visibility = View.VISIBLE
                    tvLiveInteraction.setBackgroundResource(R.drawable.bg_fluid_glass_panel)
                    tvLiveInteraction.setTextColor(Color.parseColor("#7DD3FC"))
                    tvLiveInteraction.text = "💡 ${relevantTip.title}\n${relevantTip.description}"
                }
                else -> {
                    tvLiveInteraction.visibility = View.GONE
                }
            }
        }

        blockButtons.forEach { (blk, btn) ->
            btn.setOnClickListener {
                if (draftBlocks.contains(blk) && draftBlocks.size > 1) {
                    draftBlocks.remove(blk)
                } else {
                    draftBlocks.add(blk)
                }
                refreshBlockButtons()
                updateLiveInteractionPreview()
            }
        }

        etName.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                updateLiveInteractionPreview()
            }
        })

        addLabel("Dni tygodnia (np. dni treningowe)")
        val presetRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (6 * d).toInt() }
        }
        val dayButtons = mutableListOf<Pair<Int, AppCompatButton>>()
        fun refreshDayButtons() {
            dayButtons.forEach { (dayNum, btn) ->
                val active = draftDays.contains(dayNum)
                btn.setBackgroundResource(if (active) R.drawable.bg_card_due else R.drawable.bg_card_pending)
                btn.setTextColor(if (active) Color.parseColor("#F8FAFC") else Color.parseColor("#64748B"))
            }
        }
        fun makePresetBtn(label: String, days: Set<Int>) = AppCompatButton(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, (34 * d).toInt(), 1f).apply {
                marginEnd = (4 * d).toInt()
            }
            text = label
            textSize = 11f
            isAllCaps = false
            setTextColor(Color.parseColor("#CBD5E1"))
            setBackgroundResource(R.drawable.bg_card_pending)
            setOnClickListener {
                draftDays.clear()
                draftDays.addAll(days)
                refreshDayButtons()
            }
        }
        presetRow.addView(makePresetBtn("Codziennie", setOf(1, 2, 3, 4, 5, 6, 7)))
        presetRow.addView(makePresetBtn("Pn/Śr/Pt", setOf(1, 3, 5)))
        presetRow.addView(makePresetBtn("Pn–Pt", setOf(1, 2, 3, 4, 5)))
        root.addView(presetRow)

        val daysRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (6 * d).toInt() }
        }
        listOf(1 to "Pn", 2 to "Wt", 3 to "Śr", 4 to "Cz", 5 to "Pt", 6 to "So", 7 to "Nd").forEach { (num, lbl) ->
            val btn = AppCompatButton(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, (38 * d).toInt(), 1f).apply {
                    marginEnd = (2 * d).toInt()
                }
                text = lbl
                textSize = 11f
                isAllCaps = false
                setOnClickListener {
                    if (draftDays.contains(num) && draftDays.size > 1) {
                        draftDays.remove(num)
                    } else {
                        draftDays.add(num)
                    }
                    refreshDayButtons()
                }
            }
            dayButtons.add(num to btn)
            daysRow.addView(btn)
        }
        refreshDayButtons()
        root.addView(daysRow)

        // Cyklowanie przeniesione do „Narzedzia -> Cyklowanie” (tutaj tylko zwarty podglad)
        val curCyclePreview = SupplementItem(
            id = existing?.id ?: "__cycle_preview__",
            name = "preview",
            icon = selectedIcon,
            cycleMode = draftCycleMode,
            cycleOnWeeks = draftCycleOnWeeks,
            cycleOffWeeks = draftCycleOffWeeks,
            cycleStartDate = draftCycleStartDate,
            cycleSeasonStartMonth = draftSeasonStartMonth,
            cycleSeasonEndMonth = draftSeasonEndMonth
        ).cyclePhaseOn(LocalDate.now())
        val cycleLinkCard = SupleSheetUi.createGroupCard(this, "Cyklowanie").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        cycleLinkCard.addView(TextView(this).apply {
            text = if (curCyclePreview.isEnabled) {
                "${curCyclePreview.detailText} • Konfiguracja w Narzędzia → Cyklowanie."
            } else {
                "Aktywny stale. Cykle ON/OFF i sezonowe ustawisz w Narzędzia → Cyklowanie."
            }
            textSize = 11.5f
            gravity = Gravity.CENTER_VERTICAL
            setTextColor(Color.parseColor("#94A3B8"))
            SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_cycle, "#38BDF8", sizeDp = 14, paddingDp = 6)
        })
        root.addView(cycleLinkCard)

        // Sekcja zapasu pojedynczego (ukrywana automatycznie, gdy kafelek ma podpiete suplementy)
        val singleStockContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val swStock = SwitchCompat(this).apply {
            SupleSheetUi.styleSwitch(this)
            text = "Śledź zapas w opakowaniu"
            isChecked = existing?.stockEnabled ?: true
            setTextColor(Color.parseColor("#F8FAFC"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (14 * d).toInt() }
        }
        singleStockContainer.addView(swStock)

        addLabel("Zostało w opakowaniu (liczba porcji)", singleStockContainer)
        val etStockRem = makeEditText(
            (existing?.stockRemaining ?: 60).toString(),
            "np. 52",
            InputType.TYPE_CLASS_NUMBER
        )
        singleStockContainer.addView(etStockRem)

        addLabel("Pełne opakowanie (pojemność dla paska %)", singleStockContainer)
        val etStockCap = makeEditText(
            (existing?.stockCapacity ?: 60).toString(),
            "np. 60",
            InputType.TYPE_CLASS_NUMBER
        )
        singleStockContainer.addView(etStockCap)

        addLabel("Jednostka (np. szt., porcji, g)", singleStockContainer)
        val etStockUnit = makeEditText(existing?.stockUnit ?: "porcji", "szt.")
        singleStockContainer.addView(etStockUnit)
        root.addView(singleStockContainer)

        val tvBundleStockNote = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
            text = "Zapas jest śledzony osobno dla każdego podpiętego suplementu u góry (schodzi automatycznie przy odhaczeniu kafelka)."
            textSize = 11f
            gravity = Gravity.CENTER_VERTICAL
            setTextColor(Color.parseColor("#94A3B8"))
            SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_package, "#94A3B8", sizeDp = 13, paddingDp = 6)
            visibility = View.GONE
        }
        root.addView(tvBundleStockNote)

        addLabel("Ostrzegaj, gdy zapas starczy na mniej niż (dni)")
        val etLowDays = makeEditText(
            (existing?.lowStockDays ?: 7).toString(),
            "7",
            InputType.TYPE_CLASS_NUMBER
        )
        root.addView(etLowDays)

        fun refreshBundleListUI() {
            bundleListContainer.removeAllViews()
            val hasSubs = draftBundledItems.isNotEmpty()
            tvBundleTitle.text = if (!hasSubs) {
                "2. Suplementy w tym kafelku (podepnij 1 lub więcej)"
            } else {
                "2. Podpięte suplementy: ${draftBundledItems.size} (1 klik = wszystkie)"
            }
            tvBundleHint.visibility = if (!hasSubs) View.VISIBLE else View.GONE

            // Ukryj zbedne pola pojedynczego suplementu, gdy kafelek jest zestawem
            singleStockContainer.visibility = if (hasSubs) View.GONE else View.VISIBLE
            tvBundleStockNote.visibility = if (hasSubs) View.VISIBLE else View.GONE
            lblSingleHints.visibility = if (hasSubs) View.GONE else View.VISIBLE
            etHints.visibility = if (hasSubs) View.GONE else View.VISIBLE

            draftBundledItems.forEachIndexed { idx, sub ->
                val row = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setBackgroundResource(R.drawable.bg_card_pending)
                    setPadding((10 * d).toInt(), (7 * d).toInt(), (6 * d).toInt(), (7 * d).toInt())
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        if (idx > 0) topMargin = (6 * d).toInt()
                    }
                }

                val subIcon = BarcodeProductLookup.inferIcon("${sub.name} ${sub.ingredientsNote}", sub.stockUnit)
                row.addView(ImageView(this@MainActivity).apply {
                    layoutParams = LinearLayout.LayoutParams((26 * d).toInt(), (26 * d).toInt()).apply {
                        marginEnd = (8 * d).toInt()
                    }
                    setImageResource(SupplementIcons.drawableForIcon(subIcon))
                })
                val textCol = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                textCol.addView(TextView(this@MainActivity).apply {
                    text = sub.name
                    textSize = 12.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#F8FAFC"))
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
                textCol.addView(TextView(this@MainActivity).apply {
                    val unitInfo = if (sub.effectiveUnitsPerIntake() > 1) " (−${sub.effectiveUnitsPerIntake()}/klik)" else ""
                    text = "Dawka: ${sub.displayDose()}$unitInfo"
                    textSize = 11f
                    gravity = Gravity.CENTER_VERTICAL
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#7DD3FC"))
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_pill, "#7DD3FC", sizeDp = 12, paddingDp = 5)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (2 * d).toInt() }
                })
                if (sub.stockEnabled) {
                    textCol.addView(TextView(this@MainActivity).apply {
                        text = "Zapas: ${sub.stockRemaining}/${maxOf(sub.stockCapacity, sub.stockRemaining)} ${sub.stockUnit}"
                        textSize = 10f
                        gravity = Gravity.CENTER_VERTICAL
                        setTextColor(Color.parseColor("#94A3B8"))
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_package, "#94A3B8", sizeDp = 11, paddingDp = 5)
                    })
                }
                row.addView(textCol)

                row.addView(TextView(this@MainActivity).apply {
                    layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (36 * d).toInt()).apply {
                        marginEnd = (6 * d).toInt()
                    }
                    gravity = Gravity.CENTER
                    text = "✎"
                    textSize = 15f
                    setTextColor(Color.parseColor("#CBD5E1"))
                    setBackgroundResource(R.drawable.bg_circle_btn)
                    setOnClickListener { showBundledSubItemDialog(idx, null) }
                })

                row.addView(TextView(this@MainActivity).apply {
                    layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (36 * d).toInt())
                    gravity = Gravity.CENTER
                    text = "✕"
                    textSize = 14f
                    setTextColor(Color.parseColor("#FCA5A5"))
                    setBackgroundResource(R.drawable.bg_circle_btn)
                    setOnClickListener {
                        draftBundledItems.removeAt(idx)
                        onBundleChangedCallback?.invoke()
                    }
                })

                bundleListContainer.addView(row)
            }

            val canAddMore = draftBundledItems.size < SupplementRepository.MAX_BUNDLED_ITEMS
            btnAddSubScan.isEnabled = canAddMore
            btnAddSubEan.isEnabled = canAddMore
            btnAddSubManual.isEnabled = canAddMore

            val mergeable = repo.getSupplements().filter {
                it.id != existing?.id && !idsToMergeOnSave.contains(it.id)
            }
            btnMergeExistingTile.visibility = if (mergeable.isNotEmpty() && canAddMore) View.VISIBLE else View.GONE
        }

        onBundleChangedCallback = {
            refreshBundleListUI()
            updateLiveInteractionPreview()
        }
        refreshBundleListUI()
        updateLiveInteractionPreview()

        val editorActions = mutableListOf<SheetAction>(
            SheetAction("Zapisz kafelek", SheetActionStyle.PRIMARY) {
                val defaultFallbackName = draftBundledItems.firstOrNull()?.name ?: "Suplementy"
                val name = etName.text.toString().trim().ifBlank { defaultFallbackName }
                val rem = (etStockRem.text.toString().trim().toIntOrNull() ?: 60).coerceAtLeast(0)
                val cap = (etStockCap.text.toString().trim().toIntOrNull() ?: maxOf(rem, 60)).coerceAtLeast(maxOf(rem, 1))
                val unit = etStockUnit.text.toString().trim().ifBlank { "porcji" }
                val lowDays = (etLowDays.text.toString().trim().toIntOrNull() ?: 7).coerceIn(1, 30)
                val hasBundle = draftBundledItems.isNotEmpty()

                val savedItem = SupplementItem(
                    id = existing?.id ?: "sup_${System.currentTimeMillis()}",
                    name = name,
                    icon = selectedIcon,
                    targetPerDay = draftTarget,
                    hints = etHints.text.toString().trim(),
                    reminderTimes = etReminders.text.toString().trim(),
                    activeDays = draftDays.toSet(),
                    timeBlocks = draftBlocks.toSet(),
                    stockEnabled = if (hasBundle) false else swStock.isChecked,
                    stockRemaining = rem,
                    stockCapacity = cap,
                    stockUnit = unit,
                    lowStockDays = lowDays,
                    barcode = draftBarcode,
                    ingredientsNote = draftIngredientsNote,
                    bundledItems = draftBundledItems.toList(),
                    widgetShortName = etWidgetShortName.text.toString().trim(),
                    cycleMode = draftCycleMode,
                    cycleOnWeeks = draftCycleOnWeeks,
                    cycleOffWeeks = draftCycleOffWeeks,
                    cycleStartDate = if (draftCycleMode == CycleMode.WEEKS_ON_OFF) draftCycleStartDate else "",
                    cycleSeasonStartMonth = draftSeasonStartMonth,
                    cycleSeasonEndMonth = draftSeasonEndMonth
                )
                repo.upsertSupplement(savedItem)
                idsToMergeOnSave.forEach { mergedId ->
                    if (mergedId != savedItem.id) {
                        AlarmScheduler.cancelSupplementReminders(this, mergedId)
                        NotificationHelper.cancelAllForSupplement(this, mergedId)
                        repo.deleteSupplement(mergedId)
                    }
                }
                AlarmScheduler.scheduleAll(this)
                refreshAll()
                Toast.makeText(this, "Zapisano kafelek: $name", Toast.LENGTH_SHORT).show()
                maybePromptNotificationPermissionAfterFirstSupplement()
            }
        )
        if (!isNew && existing != null) {
            editorActions.add(
                SheetAction("Usuń", SheetActionStyle.DANGER) {
                    showConfirmDeleteSupplementSheet(existing)
                }
            )
        }
        editorActions.add(SheetAction("Anuluj", SheetActionStyle.SECONDARY))

        SupleSheetUi.createSheet(
            context = this,
            title = if (isNew) "Nowy suplement" else "Edytuj: ${existing?.name}",
            subtitle = if (isNew) "Dodaj pojedynczy suplement lub zestaw" else "Zmień nazwę, ikony, pory dnia lub zapas",
            bodyView = root,
            actions = editorActions
        ).show()
    }

    private fun showConfirmDeleteSupplementSheet(item: SupplementItem) {
        val d = resources.displayMetrics.density
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, (4 * d).toInt(), 0, (6 * d).toInt())
        }
        body.addView(TextView(this).apply {
            text = "Czy na pewno chcesz usunąć suplement „${item.name}” z listy i widgetu? Tej operacji nie można cofnąć."
            textSize = 13.5f
            setTextColor(Color.parseColor("#CBD5E1"))
            setLineSpacing(0f, 1.25f)
        })

        SupleSheetUi.createSheet(
            context = this,
            title = "Usunąć suplement?",
            subtitle = item.name,
            bodyView = body,
            actions = listOf(
                SheetAction("Usuń", SheetActionStyle.DANGER) {
                    AlarmScheduler.cancelSupplementReminders(this, item.id)
                    NotificationHelper.cancelAllForSupplement(this, item.id)
                    repo.deleteSupplement(item.id)
                    AlarmScheduler.scheduleAll(this)
                    refreshAll()
                    Toast.makeText(this, "Usunięto ${item.name}", Toast.LENGTH_SHORT).show()
                },
                SheetAction("Anuluj", SheetActionStyle.SECONDARY)
            )
        ).show()
    }

    private fun showConfirmImportBackupSheet(content: String) {
        val d = resources.displayMetrics.density
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, (4 * d).toInt(), 0, (6 * d).toInt())
        }
        body.addView(TextView(this).apply {
            text = "Import pliku kopii zapasowej nadpisze obecne suplementy, historię dawek, passę oraz ustawienia na tym urządzeniu.\n\nCzy chcesz kontynuować?"
            textSize = 13.5f
            setTextColor(Color.parseColor("#CBD5E1"))
            setLineSpacing(0f, 1.25f)
        })

        SupleSheetUi.createSheet(
            context = this,
            title = "Przywrócić kopię zapasową?",
            subtitle = "Obecne dane zostaną zastąpione danymi z pliku",
            bodyView = body,
            actions = listOf(
                SheetAction("Importuj", SheetActionStyle.DANGER) {
                    if (repo.importFromJson(content)) {
                        HapticHelper.triggerClick(this)
                        AlarmScheduler.scheduleAll(this)
                        refreshAll()
                        Toast.makeText(this, "Przywrócono dane z kopii zapasowej ✓", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this, "Nieprawidłowy plik kopii zapasowej", Toast.LENGTH_LONG).show()
                    }
                },
                SheetAction("Anuluj", SheetActionStyle.SECONDARY)
            )
        ).show()
    }

    private fun showResetLearnedTimesSheet() {
        val d = resources.displayMetrics.density
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, (4 * d).toInt(), 0, (6 * d).toInt())
        }
        body.addView(TextView(this).apply {
            text = "Wyczyści wyłącznie zapamiętane godziny adaptacyjne (~HH:MM) dla wszystkich suplementów i dawek.\n\nTwoje suplementy, historia zaliczonych dni, seria (passa) i ręczne przypomnienia pozostaną nietknięte."
            textSize = 13.5f
            setTextColor(Color.parseColor("#CBD5E1"))
            setLineSpacing(0f, 1.25f)
        })

        SupleSheetUi.createSheet(
            context = this,
            title = "Resetować wyuczone godziny?",
            subtitle = "Aplikacja zacznie uczyć się typowych godzin od nowa",
            bodyView = body,
            actions = listOf(
                SheetAction("Resetuj godziny", SheetActionStyle.DANGER) {
                    repo.clearAllLearnedTimes()
                    HapticHelper.triggerClick(this)
                    AlarmScheduler.scheduleAll(this)
                    refreshAll()
                    WidgetUpdater.updateAll(this)
                    Toast.makeText(this, "Wyuczone godziny przypomnień zostały wyczyszczone", Toast.LENGTH_SHORT).show()
                },
                SheetAction("Anuluj", SheetActionStyle.SECONDARY)
            )
        ).show()
    }

    private fun pinWidget(providerClass: Class<*>, label: String) {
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
        private const val PRIVACY_POLICY_URL = "https://kamilpio8888-hash.github.io/SupleWidget/privacy.html"
        private const val TERMS_URL = "https://kamilpio8888-hash.github.io/SupleWidget/terms.html"
    }
}
