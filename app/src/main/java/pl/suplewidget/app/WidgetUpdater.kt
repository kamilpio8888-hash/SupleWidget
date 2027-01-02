package pl.suplewidget.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

object WidgetUpdater {

    const val ACTION_TAP_SLOT = "pl.suplewidget.app.ACTION_TAP_SLOT"
    const val EXTRA_SUPPLEMENT_ID = "extra_supplement_id"
    const val ACTION_CHECK_GROUP = "pl.suplewidget.app.ACTION_CHECK_GROUP"
    const val EXTRA_TIME_BLOCK = "extra_time_block"
    const val ACTION_ADD_WATER = "pl.suplewidget.app.ACTION_ADD_WATER"
    const val ACTION_UNDO_LAST = "pl.suplewidget.app.ACTION_UNDO_LAST"
    const val ACTION_OPEN_DAY_DETAILS = "pl.suplewidget.app.ACTION_OPEN_DAY_DETAILS"
    const val EXTRA_OPEN_DAY_DATE = "extra_open_day_date"
    const val ACTION_OPEN_TAB = "pl.suplewidget.app.ACTION_OPEN_TAB"
    const val EXTRA_INITIAL_TAB = "extra_initial_tab"
    const val EXTRA_FOCUS_WATER = "extra_focus_water"

    const val TAB_HOME = "HOME"
    const val TAB_TOOLS = "TOOLS"
    const val TAB_HISTORY = "HISTORY"
    const val TAB_SETTINGS = "SETTINGS"

    private data class FullSlotViews(
        val cardId: Int,
        val iconId: Int,
        val titleId: Int,
        val hintIconId: Int,
        val hintId: Int,
        val badgeId: Int,
        val duePillId: Int,
        val dueDotId: Int,
        val dueTextId: Int,
        val dueEdgeId: Int,
        val progressId: Int,
        val metaRowId: Int,
        val metaIconId: Int,
        val metaId: Int
    )

    private data class CompactSlotViews(
        val slotId: Int,
        val iconId: Int,
        val titleId: Int,
        val dueDotId: Int,
        val dueEdgeId: Int,
        val statusId: Int
    )

    private val FULL_SLOTS = listOf(
        FullSlotViews(R.id.card_slot_0, R.id.iv_icon_0, R.id.tv_title_0, R.id.iv_hint_icon_0, R.id.tv_hint_0, R.id.tv_badge_0, R.id.pill_due_now_0, R.id.pb_due_dot_0, R.id.tv_due_now_0, R.id.pb_due_edge_0, R.id.pb_slot_0, R.id.row_meta_0, R.id.iv_meta_icon_0, R.id.tv_meta_0),
        FullSlotViews(R.id.card_slot_1, R.id.iv_icon_1, R.id.tv_title_1, R.id.iv_hint_icon_1, R.id.tv_hint_1, R.id.tv_badge_1, R.id.pill_due_now_1, R.id.pb_due_dot_1, R.id.tv_due_now_1, R.id.pb_due_edge_1, R.id.pb_slot_1, R.id.row_meta_1, R.id.iv_meta_icon_1, R.id.tv_meta_1),
        FullSlotViews(R.id.card_slot_2, R.id.iv_icon_2, R.id.tv_title_2, R.id.iv_hint_icon_2, R.id.tv_hint_2, R.id.tv_badge_2, R.id.pill_due_now_2, R.id.pb_due_dot_2, R.id.tv_due_now_2, R.id.pb_due_edge_2, R.id.pb_slot_2, R.id.row_meta_2, R.id.iv_meta_icon_2, R.id.tv_meta_2),
        FullSlotViews(R.id.card_slot_3, R.id.iv_icon_3, R.id.tv_title_3, R.id.iv_hint_icon_3, R.id.tv_hint_3, R.id.tv_badge_3, R.id.pill_due_now_3, R.id.pb_due_dot_3, R.id.tv_due_now_3, R.id.pb_due_edge_3, R.id.pb_slot_3, R.id.row_meta_3, R.id.iv_meta_icon_3, R.id.tv_meta_3)
    )

    private val COMPACT_SLOTS = listOf(
        CompactSlotViews(R.id.c_slot_0, R.id.c_icon_0, R.id.c_title_0, R.id.c_pb_due_dot_0, R.id.c_pb_due_edge_0, R.id.c_status_0),
        CompactSlotViews(R.id.c_slot_1, R.id.c_icon_1, R.id.c_title_1, R.id.c_pb_due_dot_1, R.id.c_pb_due_edge_1, R.id.c_status_1),
        CompactSlotViews(R.id.c_slot_2, R.id.c_icon_2, R.id.c_title_2, R.id.c_pb_due_dot_2, R.id.c_pb_due_edge_2, R.id.c_status_2),
        CompactSlotViews(R.id.c_slot_3, R.id.c_icon_3, R.id.c_title_3, R.id.c_pb_due_dot_3, R.id.c_pb_due_edge_3, R.id.c_status_3)
    )

    private val DAY_COL_IDS = intArrayOf(
        R.id.day_col_0, R.id.day_col_1, R.id.day_col_2,
        R.id.day_col_3, R.id.day_col_4, R.id.day_col_5, R.id.day_col_6
    )

    private val DAY_LABEL_IDS = intArrayOf(
        R.id.day_label_0, R.id.day_label_1, R.id.day_label_2,
        R.id.day_label_3, R.id.day_label_4, R.id.day_label_5, R.id.day_label_6
    )

    private val DAY_DOT_IDS = intArrayOf(
        R.id.day_dot_0, R.id.day_dot_1, R.id.day_dot_2,
        R.id.day_dot_3, R.id.day_dot_4, R.id.day_dot_5, R.id.day_dot_6
    )

    data class WidgetCheckInOutcome(
        val didCheckIn: Boolean,
        val completedFullDay: Boolean
    )

    internal data class WidgetTopBarContent(
        val statusText: String,
        val percentText: String,
        val isCompleteEmerald: Boolean,
        val showStreakPill: Boolean,
        val statusIconRes: Int? = null
    )

    internal data class WidgetBottomSectionVisibilities(
        val showDivider: Boolean,
        val showLast7: Boolean,
        val showHydration: Boolean
    )

    private val FULL_NY_AVD_IDS = intArrayOf(
        R.id.pb_widget_ny_stars,
        R.id.pb_widget_ny_tr, R.id.pb_widget_ny_tl,
        R.id.pb_widget_ny_br, R.id.pb_widget_ny_bl
    )

    private val COMPACT_NY_AVD_IDS = intArrayOf(
        R.id.pb_c_widget_ny_stars,
        R.id.pb_c_widget_ny_tr, R.id.pb_c_widget_ny_tl
    )

    private val CELEBRATION_STEP_DELAYS_MS = longArrayOf(240L, 300L, 260L)

    /**
     * Okolicznosciowy podpis noworoczny zachowany dla zgodnosci z sezonowym silnikiem i testami.
     */
    internal fun formatNewYearFullDayHeaderText(date: LocalDate): String {
        val celebrationYear = if (date.monthValue == 12) date.year + 1 else date.year
        val isJan2Or3 = date.monthValue == 1 && (date.dayOfMonth == 2 || date.dayOfMonth == 3)
        return if (isJan2Or3) {
            "Mocny start $celebrationYear!"
        } else {
            "Szczęśliwego $celebrationYear!"
        }
    }

    /**
     * Wylicza pelny stan gornego paska widgetu 4x2:
     * - prawy gorny rog ZAWSZE pokazuje procent dnia („0%”, „50%”, „100%”),
     * - po osiagnieciu 100% aktywnego dnia zmienia belke w spokojny stan szmaragdowy:
     *   „✓ Komplet na dziś • X dni”.
     */
    internal fun resolveWidgetTopBarContent(
        dailyPct: Int,
        streakDays: Int,
        isFrozen: Boolean,
        isDayOff: Boolean,
        isFullDayComplete: Boolean,
        upcomingStatusText: String?
    ): WidgetTopBarContent {
        val clampedPct = dailyPct.coerceIn(0, 100)
        val pctLabel = "${clampedPct}%"
        return when {
            isFrozen -> WidgetTopBarContent(
                statusText = "Passa zamrożona",
                percentText = pctLabel,
                isCompleteEmerald = false,
                showStreakPill = true,
                statusIconRes = R.drawable.ic_ui_snowflake
            )
            isDayOff -> WidgetTopBarContent(
                statusText = "Dzień wolny ✓",
                percentText = pctLabel,
                isCompleteEmerald = false,
                showStreakPill = true,
                statusIconRes = null
            )
            isFullDayComplete -> WidgetTopBarContent(
                statusText = "✓ Komplet na dziś • ${PolishDateLabels.formatDays(streakDays.coerceAtLeast(0))}",
                percentText = "100%",
                isCompleteEmerald = true,
                showStreakPill = false,
                statusIconRes = null
            )
            else -> WidgetTopBarContent(
                statusText = upcomingStatusText?.takeIf { it.isNotBlank() } ?: "Dziś: $pctLabel",
                percentText = pctLabel,
                isCompleteEmerald = false,
                showStreakPill = true,
                statusIconRes = null
            )
        }
    }

    /**
     * Kompaktowy, nieucinany wskaznik niskiego zapasu na kafelku widgetu („Zapas: 20 szt.”) — bez emoji i nazw marek.
     */
    internal fun formatWidgetCompactLowStock(item: SupplementItem): String? =
        item.compactWidgetLowStockLabel()

    /**
     * Mapowanie wybranego trybu dolnego paska widgetu 4x2 (7 dni / Woda / Ukryj) na widocznosc sekcji.
     */
    internal fun resolveBottomSectionVisibilities(mode: WidgetBottomBarMode): WidgetBottomSectionVisibilities {
        return when (mode) {
            WidgetBottomBarMode.LAST_7_DAYS -> WidgetBottomSectionVisibilities(
                showDivider = true,
                showLast7 = true,
                showHydration = false
            )
            WidgetBottomBarMode.HYDRATION -> WidgetBottomSectionVisibilities(
                showDivider = true,
                showLast7 = false,
                showHydration = true
            )
            WidgetBottomBarMode.HIDDEN -> WidgetBottomSectionVisibilities(
                showDivider = false,
                showLast7 = false,
                showHydration = false
            )
        }
    }

    internal fun formatWidgetHydrationLabel(
        waterMl: Int,
        goalMl: Int,
        activeUndoTitle: String? = null
    ): String {
        val safeWater = waterMl.coerceAtLeast(0)
        val safeGoal = goalMl.coerceAtLeast(1000)
        if (!activeUndoTitle.isNullOrBlank()) {
            return "$activeUndoTitle • $safeWater / $safeGoal ml"
        }
        val suffix = if (safeWater >= safeGoal) " ✓" else ""
        return "Woda: $safeWater / $safeGoal ml$suffix"
    }

    /**
     * Przelicza suwak przezroczystosci/krycia tla (0–100%) na kanal alfa 0–255 dla RemoteViews.
     */
    internal fun opacityToAlpha(percent: Int): Int {
        return ((percent.coerceIn(0, 100) * 255f) / 100f).roundToInt().coerceIn(0, 255)
    }

    /**
     * Zapisuje dodanie porcji wody (np. +250 ml) z akcji widgetu do tego samego dziennego rejestru co aplikacja
     * wraz z migawka „Cofnij” na 10 s.
     */
    internal fun recordWidgetWaterAdd(
        repo: SupplementRepository,
        date: LocalDate = LocalDate.now(),
        customStepMl: Int? = null
    ): Int {
        val dateStr = date.format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE)
        val settings = repo.getSettings()
        val step = (customStepMl ?: settings.waterStepMl).coerceIn(100, 500)
        val prevWater = repo.getWaterIntakeMl(date)
        val afterWater = repo.addWaterMl(step, date)
        repo.clearPendingWidgetReset()
        repo.saveWidgetUndoSnapshot(
            WidgetUndoSnapshot(
                type = "water",
                dateStr = dateStr,
                shortTitle = "Woda +$step ml",
                expiresAtMillis = System.currentTimeMillis() + SupplementRepository.WIDGET_UNDO_WINDOW_MS,
                prevWaterMl = prevWater,
                afterWaterMl = afterWater
            )
        )
        return afterWater
    }

    private val celebrationSeqToken = AtomicLong(0L)
    private val celebrationExecutor by lazy { Executors.newCachedThreadPool() }

    fun shouldPlayNewYearWidgetCelebration(context: Context): Boolean {
        val repo = SupplementRepository(context)
        val settings = repo.getSettings()
        return settings.effectiveWidgetThemeMode(LocalDate.now()) == AppThemeMode.NEW_YEAR &&
            settings.festiveAnimationsEnabled
    }

    fun playNewYearWidgetCelebration(
        context: Context,
        pendingResult: BroadcastReceiver.PendingResult,
        isFullDay: Boolean
    ) {
        val appCtx = context.applicationContext
        val myToken = celebrationSeqToken.incrementAndGet()
        celebrationExecutor.execute {
            try {
                val manager = AppWidgetManager.getInstance(appCtx)
                val fullIds = manager.getAppWidgetIds(
                    ComponentName(appCtx, SupplementWidgetProvider::class.java)
                )
                val compactIds = manager.getAppWidgetIds(
                    ComponentName(appCtx, CompactSupplementWidgetProvider::class.java)
                )
                if (fullIds.isEmpty() && compactIds.isEmpty()) return@execute

                for (step in 0 until NewYearWidgetOverlayRenderer.CELEBRATION_STEP_COUNT) {
                    if (celebrationSeqToken.get() != myToken) return@execute

                    fullIds.forEach { id ->
                        val opts = manager.getAppWidgetOptions(id)
                        val wDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 320)
                        val hDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 180)
                        val bmp = NewYearWidgetOverlayRenderer.renderCelebrationFrame(
                            context = appCtx,
                            widthDp = wDp,
                            heightDp = hDp,
                            isCompact = false,
                            stepIndex = step,
                            isFullDay = isFullDay
                        )
                        val partial = RemoteViews(appCtx.packageName, R.layout.widget_supplements).apply {
                            setImageViewBitmap(R.id.iv_widget_new_year_burst, bmp)
                            setViewVisibility(R.id.iv_widget_new_year_burst, View.VISIBLE)
                        }
                        manager.partiallyUpdateAppWidget(id, partial)
                    }

                    compactIds.forEach { id ->
                        val opts = manager.getAppWidgetOptions(id)
                        val wDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 280)
                        val hDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 72)
                        val bmp = NewYearWidgetOverlayRenderer.renderCelebrationFrame(
                            context = appCtx,
                            widthDp = wDp,
                            heightDp = hDp,
                            isCompact = true,
                            stepIndex = step,
                            isFullDay = isFullDay
                        )
                        val partial = RemoteViews(appCtx.packageName, R.layout.widget_supplements_compact).apply {
                            setImageViewBitmap(R.id.c_iv_new_year_burst, bmp)
                            setViewVisibility(R.id.c_iv_new_year_burst, View.VISIBLE)
                        }
                        manager.partiallyUpdateAppWidget(id, partial)
                    }

                    try {
                        Thread.sleep(CELEBRATION_STEP_DELAYS_MS.getOrElse(step) { 260L })
                    } catch (_: InterruptedException) {
                        return@execute
                    }
                }

                if (celebrationSeqToken.get() == myToken) {
                    fullIds.forEach { id ->
                        val restore = RemoteViews(appCtx.packageName, R.layout.widget_supplements).apply {
                            setViewVisibility(R.id.iv_widget_new_year_burst, View.GONE)
                        }
                        manager.partiallyUpdateAppWidget(id, restore)
                    }
                    compactIds.forEach { id ->
                        val restore = RemoteViews(appCtx.packageName, R.layout.widget_supplements_compact).apply {
                            setViewVisibility(R.id.c_iv_new_year_burst, View.GONE)
                        }
                        manager.partiallyUpdateAppWidget(id, restore)
                    }
                }
            } catch (_: Exception) {
            } finally {
                try {
                    pendingResult.finish()
                } catch (_: Exception) {
                }
            }
        }
    }

    fun handleSlotTap(context: Context, supplementId: String): WidgetCheckInOutcome {
        celebrationSeqToken.incrementAndGet()
        val repo = SupplementRepository(context)
        val today = LocalDate.now()
        val item = repo.getSupplementById(supplementId) ?: return WidgetCheckInOutcome(false, false)
        val target = repo.getTargetForDate(item, today)
        val current = repo.getCount(supplementId, today)
        val dateStr = today.format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE)

        if (current < target) {
            repo.clearPendingWidgetReset()
            val itemSnap = repo.captureItemUndoBeforeChange(supplementId, current + 1, today)
            repo.setCount(supplementId, current + 1, today, adjustStock = true, recordLearningTime = true)
            if (itemSnap != null) {
                val shortLabel = "Dod.: ${item.displayWidgetName()}"
                repo.saveWidgetUndoSnapshot(
                    WidgetUndoSnapshot(
                        type = "dose",
                        dateStr = dateStr,
                        shortTitle = shortLabel,
                        expiresAtMillis = System.currentTimeMillis() + SupplementRepository.WIDGET_UNDO_WINDOW_MS,
                        items = listOf(itemSnap)
                    )
                )
            }
            val completedFullDay = repo.getDaySummary(today, today).isFull
            HapticHelper.triggerClick(context)
            NotificationHelper.cancelAllForSupplement(context, supplementId)
            AlarmScheduler.scheduleAll(context)
            updateAll(context)
            return WidgetCheckInOutcome(didCheckIn = true, completedFullDay = completedFullDay)
        } else {
            val armedId = repo.getActivePendingResetSupplementId(today)
            if (armedId == supplementId) {
                repo.clearPendingWidgetReset()
                val itemSnap = repo.captureItemUndoBeforeChange(supplementId, 0, today)
                repo.setCount(supplementId, 0, today, adjustStock = true, recordLearningTime = false)
                if (itemSnap != null) {
                    repo.saveWidgetUndoSnapshot(
                        WidgetUndoSnapshot(
                            type = "reset",
                            dateStr = dateStr,
                            shortTitle = "Wyzer.: ${item.displayWidgetName()}",
                            expiresAtMillis = System.currentTimeMillis() + SupplementRepository.WIDGET_UNDO_WINDOW_MS,
                            items = listOf(itemSnap)
                        )
                    )
                }
                HapticHelper.triggerClick(context)
                AlarmScheduler.scheduleAll(context)
                updateAll(context)
            } else {
                repo.armPendingWidgetReset(supplementId, today)
                HapticHelper.triggerClick(context)
                AlarmScheduler.scheduleNextWidgetTransientClear(context, repo)
                updateAll(context)
            }
            return WidgetCheckInOutcome(false, false)
        }
    }

    fun handleGroupTap(context: Context, blockKey: String): WidgetCheckInOutcome {
        celebrationSeqToken.incrementAndGet()
        val block = TimeOfDayBlock.fromKey(blockKey) ?: return WidgetCheckInOutcome(false, false)
        val repo = SupplementRepository(context)
        val today = LocalDate.now()
        val dateStr = today.format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE)
        repo.clearPendingWidgetReset()

        val pendingSnaps = repo.getActiveSupplements(today)
            .filter { it.orderedTimeBlocks().contains(block) }
            .mapNotNull { item ->
                val target = repo.getTargetForDate(item, today)
                val current = repo.getCount(item.id, today)
                val required = item.expectedCountAfterBlock(block, target)
                if (current < required) {
                    repo.captureItemUndoBeforeChange(item.id, required, today)
                } else {
                    null
                }
            }

        val updatedIds = repo.checkInTimeBlock(block, today)
        if (updatedIds.isNotEmpty() && pendingSnaps.isNotEmpty()) {
            repo.saveWidgetUndoSnapshot(
                WidgetUndoSnapshot(
                    type = "group",
                    dateStr = dateStr,
                    shortTitle = "Dod.: ${block.shortLabel}",
                    expiresAtMillis = System.currentTimeMillis() + SupplementRepository.WIDGET_UNDO_WINDOW_MS,
                    items = pendingSnaps
                )
            )
        }
        val completedFullDay = updatedIds.isNotEmpty() && repo.getDaySummary(today, today).isFull
        HapticHelper.triggerClick(context)
        updatedIds.forEach { NotificationHelper.cancelAllForSupplement(context, it) }
        AlarmScheduler.scheduleAll(context)
        updateAll(context)
        return WidgetCheckInOutcome(didCheckIn = updatedIds.isNotEmpty(), completedFullDay = completedFullDay)
    }

    fun handleWaterTap(context: Context) {
        val repo = SupplementRepository(context)
        recordWidgetWaterAdd(repo, LocalDate.now())
        HapticHelper.triggerClick(context)
        AlarmScheduler.scheduleNextWidgetTransientClear(context, repo)
        updateAll(context)
    }

    fun handleUndoTap(context: Context) {
        celebrationSeqToken.incrementAndGet()
        val repo = SupplementRepository(context)
        val restored = repo.applyWidgetUndo(LocalDate.now())
        if (restored) {
            HapticHelper.triggerClick(context)
        }
        AlarmScheduler.scheduleAll(context)
        updateAll(context)
    }

    fun updateAll(context: Context) {
        try {
            AlarmScheduler.scheduleMidnightReset(context)
        } catch (_: Exception) {
        }
        val manager = AppWidgetManager.getInstance(context)

        val fullIds = manager.getAppWidgetIds(
            ComponentName(context, SupplementWidgetProvider::class.java)
        )
        fullIds.forEach { updateFullWidget(context, manager, it) }

        val compactIds = manager.getAppWidgetIds(
            ComponentName(context, CompactSupplementWidgetProvider::class.java)
        )
        compactIds.forEach { updateCompactWidget(context, manager, it) }
    }

    private fun isSystemNightMode(context: Context): Boolean {
        val mask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return mask == Configuration.UI_MODE_NIGHT_YES
    }

    private fun resolveStreakVectorIconRes(mode: AppThemeMode, isFrozen: Boolean): Int = when {
        isFrozen || mode == AppThemeMode.WINTER -> R.drawable.ic_ui_snowflake
        mode == AppThemeMode.NEW_YEAR || mode == AppThemeMode.CHRISTMAS -> R.drawable.ic_ui_sparkles
        else -> R.drawable.ic_ui_flame
    }

    fun updateFullWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int
    ) {
        val repo = SupplementRepository(context)
        val settings = repo.getSettings()
        val today = LocalDate.now()
        val activeTheme = settings.effectiveWidgetThemeMode(today)
        val isLightSurface = activeTheme == AppThemeMode.LIGHT ||
            (activeTheme == AppThemeMode.MATERIAL_YOU && !isSystemNightMode(context))
        val effectiveContrastMode = if (activeTheme == AppThemeMode.MATERIAL_YOU && isLightSurface) {
            AppThemeMode.LIGHT
        } else {
            activeTheme
        }
        val palette = resolvePalette(context, activeTheme, isLightSurface)
        val views = RemoteViews(context.packageName, R.layout.widget_supplements)

        val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
        val widgetWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 320)
        val widgetHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 180)

        // Tlo z zaokraglonymi rogami i plynna przezroczystoscia 0–100% -> alfa 0–255
        views.setImageViewResource(R.id.widget_bg_layer, palette.widgetBgDrawable)
        views.setInt(R.id.widget_bg_layer, "setImageAlpha", opacityToAlpha(settings.opacityPercent))

        val isWinter = activeTheme == AppThemeMode.WINTER
        val isNewYear = activeTheme == AppThemeMode.NEW_YEAR
        val isChristmas = activeTheme == AppThemeMode.CHRISTMAS
        val animOn = settings.festiveAnimationsEnabled
        val showBorder = !settings.widgetBorderless

        views.setViewVisibility(R.id.pb_widget_winter_snow, if (isWinter && animOn) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.pb_widget_christmas_snow, if (isChristmas && animOn) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.iv_widget_snow_cap, if (isWinter) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.iv_widget_new_year_ambient, if (isNewYear) View.VISIBLE else View.GONE)
        val showFullNyAvd = if (isNewYear && animOn) View.VISIBLE else View.GONE
        FULL_NY_AVD_IDS.forEach { avdId -> views.setViewVisibility(avdId, showFullNyAvd) }
        views.setViewVisibility(R.id.iv_widget_new_year_burst, View.GONE)
        views.setViewVisibility(R.id.pb_widget_christmas_lights, if (isChristmas && animOn) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.iv_widget_lights_static, if (isChristmas && !animOn) View.VISIBLE else View.GONE)

        // Opcja „Bez ramki” (domyslnie wlaczona — czysty wyglad One UI)
        if (!showBorder) {
            views.setViewVisibility(R.id.widget_border_layer, View.GONE)
            views.setViewVisibility(R.id.iv_widget_new_year_fg, View.GONE)
        } else if (isNewYear) {
            views.setViewVisibility(R.id.widget_border_layer, View.GONE)
            views.setViewVisibility(R.id.iv_widget_new_year_fg, View.VISIBLE)
        } else {
            views.setImageViewResource(R.id.widget_border_layer, palette.widgetBorderDrawable)
            views.setViewVisibility(R.id.widget_border_layer, View.VISIBLE)
            views.setViewVisibility(R.id.iv_widget_new_year_fg, View.GONE)
        }

        val activeToday = repo.getWidgetSupplements(today)
        val todaySummary = repo.getDaySummary(today, today)
        val streak = repo.getCurrentStreak(today)

        val dailyPct = if (todaySummary.isDayOff || todaySummary.requiredDoses == 0) {
            100
        } else {
            ((todaySummary.completedDoses * 100) / todaySummary.requiredDoses).coerceIn(0, 100)
        }

        val nowTime = LocalTime.now()
        val pendingItems = activeToday.filter { repo.getCount(it.id, today) < it.targetPerDay }
        val nextPending = pendingItems.minByOrNull { item ->
            val c = repo.getCount(item.id, today)
            val resolved = repo.getNextResolvedReminder(item, c, today)
            resolved?.habitTime?.let { it.hour * 60 + it.minute } ?: when (resolveTargetBlockForDose(item, c)) {
                TimeOfDayBlock.MORNING -> 8 * 60
                TimeOfDayBlock.POST_WORKOUT -> 14 * 60
                TimeOfDayBlock.EVENING -> 20 * 60
                null -> 23 * 60 + 59
            }
        }
        val isFullDayComplete = activeToday.isNotEmpty() && !todaySummary.isFrozen && (nextPending == null || todaySummary.isFull)
        val isNewYearFinale = isNewYear && isFullDayComplete
        val upcomingText = nextPending?.let { item ->
            val c = repo.getCount(item.id, today)
            val nextResolved = repo.getNextResolvedReminder(item, c, today)
            val isDueNow = repo.isDoseDueNow(item, c, today, nowTime)
            formatUpcomingHeaderStatus(
                item = item,
                currentCount = c,
                nextResolved = nextResolved,
                now = nowTime,
                isDoseDueNow = isDueNow
            )
        }

        val topBar = resolveWidgetTopBarContent(
            dailyPct = dailyPct,
            streakDays = streak,
            isFrozen = todaySummary.isFrozen,
            isDayOff = activeToday.isEmpty(),
            isFullDayComplete = isFullDayComplete,
            upcomingStatusText = upcomingText
        )

        // Pigulka passy z wektorem ic_ui_* (zero kolorowych emoji)
        if (topBar.showStreakPill) {
            views.setViewVisibility(R.id.pill_streak, View.VISIBLE)
            val streakColor = if (activeTheme == AppThemeMode.MATERIAL_YOU) {
                ContextCompat.getColor(context, R.color.dynamic_streak_text)
            } else {
                resolveStreakTextColor(activeTheme)
            }
            val streakIconRes = resolveStreakVectorIconRes(activeTheme, todaySummary.isFrozen)
            views.setImageViewResource(R.id.iv_streak_icon, streakIconRes)
            views.setInt(R.id.iv_streak_icon, "setColorFilter", streakColor)
            views.setTextViewText(R.id.tv_streak, PolishDateLabels.formatDays(streak))
            views.setTextColor(R.id.tv_streak, streakColor)
            views.setInt(
                R.id.pill_streak,
                "setBackgroundResource",
                if (activeTheme == AppThemeMode.MATERIAL_YOU) R.drawable.bg_streak_badge_dynamic else resolveStreakBadgeBackgroundRes(activeTheme)
            )
        } else {
            views.setViewVisibility(R.id.pill_streak, View.GONE)
        }

        if (topBar.statusIconRes != null) {
            views.setViewVisibility(R.id.iv_header_status_icon, View.VISIBLE)
            views.setImageViewResource(R.id.iv_header_status_icon, topBar.statusIconRes)
            views.setInt(R.id.iv_header_status_icon, "setColorFilter", palette.textSecondary)
        } else {
            views.setViewVisibility(R.id.iv_header_status_icon, View.GONE)
        }

        val density = context.resources.displayMetrics.density
        val emeraldCompleteColor = if (isLightSurface) Color.parseColor("#047857") else Color.parseColor("#6EE7B7")
        if (topBar.isCompleteEmerald) {
            views.setInt(
                R.id.row_header_status,
                "setBackgroundResource",
                if (isLightSurface) R.drawable.bg_widget_header_complete_light else R.drawable.bg_widget_header_complete
            )
            val padH = (9f * density).toInt()
            val padV = (3f * density).toInt()
            views.setViewPadding(R.id.row_header_status, padH, padV, padH, padV)
            views.setTextColor(R.id.tv_header_status, emeraldCompleteColor)
        } else {
            views.setInt(R.id.row_header_status, "setBackgroundResource", 0)
            views.setViewPadding(R.id.row_header_status, 0, 0, 0, 0)
            views.setTextColor(R.id.tv_header_status, palette.textPrimary)
        }
        views.setTextViewText(R.id.tv_header_status, topBar.statusText)

        // Procent dnia ZAWSZE widoczny w prawym gornym rogu (rowniez przy „0%”), bez wewnetrznej ramki
        views.setTextViewText(R.id.tv_header_stats, topBar.percentText)
        views.setTextColor(
            R.id.tv_header_stats,
            if (topBar.isCompleteEmerald) emeraldCompleteColor else palette.accentColor
        )

        // Pasek dziennego postepu
        val isDynamicTheme = activeTheme == AppThemeMode.MATERIAL_YOU
        views.setViewVisibility(R.id.pb_widget_daily, if (!isDynamicTheme && !isWinter && !isChristmas && !isNewYearFinale) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.pb_widget_daily_dynamic, if (isDynamicTheme) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.pb_widget_daily_winter, if (isWinter) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.pb_widget_daily_christmas, if (isChristmas) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.pb_widget_daily_new_year_finale, if (isNewYearFinale) View.VISIBLE else View.GONE)
        val activePbId = when {
            isDynamicTheme -> R.id.pb_widget_daily_dynamic
            isWinter -> R.id.pb_widget_daily_winter
            isChristmas -> R.id.pb_widget_daily_christmas
            isNewYearFinale -> R.id.pb_widget_daily_new_year_finale
            else -> R.id.pb_widget_daily
        }
        views.setProgressBar(activePbId, 100, dailyPct, false)

        // Tryb dolnej sekcji dodaje zapas wysokosci dla kafelkow suplementow (zwlaszcza w trybie kompaktowym Ukryj)
        val bottomMode = settings.widgetBottomBarMode
        val heightBonusDp = when (bottomMode) {
            WidgetBottomBarMode.HIDDEN -> 56
            WidgetBottomBarMode.HYDRATION -> 22
            WidgetBottomBarMode.LAST_7_DAYS -> 0
        }
        val effectiveSlotsHeightDp = widgetHeightDp + heightBonusDp

        val slotCount = activeToday.size
        val hasTwoRows = slotCount > 2
        val showSlotProgress = if (hasTwoRows) effectiveSlotsHeightDp >= 240 else effectiveSlotsHeightDp >= 165
        val showSlotMeta = if (hasTwoRows) effectiveSlotsHeightDp >= 295 else effectiveSlotsHeightDp >= 220

        val autoLevel = when {
            slotCount <= 1 -> 3
            !hasTwoRows -> if (widgetWidthDp >= 285 || effectiveSlotsHeightDp >= 150) 2 else 1
            effectiveSlotsHeightDp >= 255 && widgetWidthDp >= 305 -> 2
            effectiveSlotsHeightDp < 155 || widgetWidthDp < 245 -> 0
            else -> 1
        }
        val effectiveLevel = when (settings.widgetScaleMode) {
            WidgetScaleMode.AUTO -> autoLevel
            WidgetScaleMode.MEDIUM -> if (slotCount <= 1) 2 else minOf(autoLevel, 1)
            WidgetScaleMode.LARGE -> when {
                slotCount <= 1 -> 3
                !hasTwoRows -> 2
                else -> maxOf(autoLevel, 1)
            }
        }
        val isLargeBias = settings.widgetScaleMode == WidgetScaleMode.LARGE
        val baseIconDp = when (effectiveLevel) {
            3 -> if (isLargeBias) 50f else 46f
            2 -> if (isLargeBias || effectiveSlotsHeightDp >= 195) 44f else 40f
            1 -> if (isLargeBias) 35f else 32f
            else -> 28f
        }
        val baseTitleSp = when (effectiveLevel) {
            3 -> if (isLargeBias) 19f else 18f
            2 -> if (isLargeBias) 16.5f else 16f
            1 -> if (isLargeBias) 14.5f else 14f
            else -> 13f
        }
        val baseHintSp = when (effectiveLevel) {
            3 -> 11.5f
            2 -> if (isLargeBias) 11f else 10.5f
            1 -> 10f
            else -> 9.5f
        }
        val baseBadgeSp = when (effectiveLevel) {
            3 -> 18f
            2 -> if (isLargeBias) 17f else 16f
            1 -> 14.5f
            else -> 13.5f
        }
        val baseBarDp = when (effectiveLevel) {
            3 -> 4f
            2 -> 3.5f
            else -> 3f
        }

        if (activeToday.isEmpty()) {
            views.setViewVisibility(R.id.row_slots_top, View.GONE)
            views.setViewVisibility(R.id.row_slots_bottom, View.GONE)
            views.setViewVisibility(R.id.tv_day_off_banner, View.VISIBLE)
            views.setTextColor(R.id.tv_day_off_banner, palette.textSecondary)
            views.setOnClickPendingIntent(R.id.tv_day_off_banner, buildOpenTabIntent(context, TAB_HOME, 105))
        } else {
            views.setViewVisibility(R.id.tv_day_off_banner, View.GONE)
            views.setViewVisibility(R.id.row_slots_top, View.VISIBLE)
            views.setViewVisibility(R.id.row_slots_bottom, if (hasTwoRows) View.VISIBLE else View.GONE)

            val armedResetId = repo.getActivePendingResetSupplementId(today)
            val lowStockColor = resolveLowStockTextColor(effectiveContrastMode)

            FULL_SLOTS.forEachIndexed { idx, slot ->
                if (idx < activeToday.size) {
                    val item = activeToday[idx]
                    val count = repo.getCount(item.id, today)
                    val target = item.targetPerDay
                    val isDone = count >= target
                    val isPartial = count > 0 && !isDone
                    val isDue = repo.isDoseDueNow(item, count, today)
                    val slotPct = if (target <= 0) 100 else ((count * 100) / target).coerceIn(0, 100)

                    val displayName = item.displayWidgetName()
                    views.setViewVisibility(slot.cardId, View.VISIBLE)
                    views.setImageViewResource(slot.iconId, SupplementIcons.drawableForIcon(item.icon))
                    views.setTextViewText(slot.titleId, displayName)
                    views.setTextColor(slot.titleId, palette.textPrimary)

                    val showResetConfirm = isDone && armedResetId == item.id
                    val compactLowStock = formatWidgetCompactLowStock(item)
                    val showLowInHint = !showResetConfirm && !showSlotMeta && compactLowStock != null

                    val subtitle = when {
                        showResetConfirm -> "Stuknij znów (4 s)"
                        showLowInHint -> compactLowStock!!
                        else -> item.getWidgetWorkingSubtitle(count, target)
                    }
                    views.setTextViewText(slot.hintId, subtitle)
                    if (showLowInHint) {
                        views.setViewVisibility(slot.hintIconId, View.VISIBLE)
                        views.setImageViewResource(slot.hintIconId, R.drawable.ic_ui_package)
                        views.setInt(slot.hintIconId, "setColorFilter", lowStockColor)
                    } else {
                        views.setViewVisibility(slot.hintIconId, View.GONE)
                    }
                    views.setTextColor(
                        slot.hintId,
                        when {
                            showResetConfirm -> if (isLightSurface) Color.parseColor("#9F1239") else Color.parseColor("#FECDD3")
                            showLowInHint -> lowStockColor
                            else -> palette.textSecondary
                        }
                    )

                    val showDueGlow = !showResetConfirm && settings.visualDueHighlightEnabled && !isDone && isDue

                    val bgRes = if (showResetConfirm) {
                        if (isLightSurface) R.drawable.bg_widget_card_confirm_reset_light else R.drawable.bg_widget_card_confirm_reset
                    } else {
                        resolveCardBackground(activeTheme, isDone, isPartial, showDueGlow)
                    }
                    views.setInt(slot.cardId, "setBackgroundResource", bgRes)

                    val (badgeText, badgeColor) = resolveFullCardBadgeStyle(
                        mode = effectiveContrastMode,
                        isDone = isDone,
                        isPartial = isPartial,
                        count = count,
                        target = target,
                        fallbackPendingColor = palette.textSecondary
                    )
                    views.setTextViewText(slot.badgeId, badgeText)
                    views.setTextColor(slot.badgeId, badgeColor)

                    if (showResetConfirm) {
                        views.setViewVisibility(slot.badgeId, View.GONE)
                        views.setViewVisibility(slot.duePillId, View.VISIBLE)
                        views.setViewVisibility(slot.dueDotId, View.GONE)
                        views.setViewVisibility(slot.dueEdgeId, View.GONE)
                        views.setInt(
                            slot.duePillId,
                            "setBackgroundResource",
                            if (isLightSurface) R.drawable.bg_reset_confirm_pill_light else R.drawable.bg_reset_confirm_pill
                        )
                        views.setTextViewText(slot.dueTextId, "Cofnąć?")
                        views.setTextColor(
                            slot.dueTextId,
                            if (isLightSurface) Color.parseColor("#BE123C") else Color.parseColor("#FFFFFF")
                        )
                    } else if (showDueGlow) {
                        views.setViewVisibility(slot.badgeId, View.GONE)
                        views.setViewVisibility(slot.duePillId, View.VISIBLE)
                        views.setViewVisibility(slot.dueDotId, View.VISIBLE)
                        views.setViewVisibility(slot.dueEdgeId, View.VISIBLE)
                        views.setInt(
                            slot.duePillId,
                            "setBackgroundResource",
                            if (isLightSurface) R.drawable.bg_due_now_pill_light else R.drawable.bg_due_now_pill
                        )
                        views.setTextViewText(slot.dueTextId, "TERAZ")
                        views.setTextColor(
                            slot.dueTextId,
                            if (isLightSurface) Color.parseColor("#FFFFFF") else Color.parseColor("#1C1003")
                        )
                    } else {
                        views.setViewVisibility(slot.badgeId, View.VISIBLE)
                        views.setViewVisibility(slot.duePillId, View.GONE)
                        views.setViewVisibility(slot.dueEdgeId, View.GONE)
                    }

                    val hasWideBadge = showResetConfirm || showDueGlow || (!isDone && target >= 2)
                    val titleAdjust = when {
                        slotCount <= 1 -> 0f
                        displayName.length >= 12 || (showResetConfirm && displayName.length >= 9) || (showDueGlow && displayName.length >= 10) -> -2f
                        displayName.length >= 9 || (hasWideBadge && displayName.length >= 7) -> -1f
                        else -> 0f
                    }
                    val finalTitleSp = (baseTitleSp + titleAdjust).coerceAtLeast(12f)
                    views.setTextViewTextSize(slot.titleId, TypedValue.COMPLEX_UNIT_SP, finalTitleSp)
                    views.setTextViewTextSize(slot.hintId, TypedValue.COMPLEX_UNIT_SP, baseHintSp)
                    views.setTextViewTextSize(slot.badgeId, TypedValue.COMPLEX_UNIT_SP, baseBadgeSp)
                    views.setTextViewTextSize(slot.metaId, TypedValue.COMPLEX_UNIT_SP, (baseHintSp - 0.5f).coerceAtLeast(9.5f))
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        views.setViewLayoutWidth(slot.iconId, baseIconDp, TypedValue.COMPLEX_UNIT_DIP)
                        views.setViewLayoutHeight(slot.iconId, baseIconDp, TypedValue.COMPLEX_UNIT_DIP)
                        views.setViewLayoutHeight(slot.progressId, baseBarDp, TypedValue.COMPLEX_UNIT_DIP)
                    }

                    if (showSlotProgress) {
                        views.setViewVisibility(slot.progressId, View.VISIBLE)
                        views.setProgressBar(slot.progressId, 100, slotPct, false)
                    } else {
                        views.setViewVisibility(slot.progressId, View.GONE)
                    }

                    if (showSlotMeta) {
                        val nextResolved = repo.getNextResolvedReminder(item, count, today)
                        val nextTimeLabel = nextResolved?.let {
                            if (it.isLearned) "~${it.formattedHabitTime()}" else it.formattedHabitTime()
                        }
                        val lastTakenTime = repo.getLastDoseTimeLabel(item.id, today)
                        val metaIconRes: Int? = when {
                            showResetConfirm -> null
                            compactLowStock != null -> R.drawable.ic_ui_package
                            !isDone && nextTimeLabel != null -> R.drawable.ic_ui_clock
                            item.hasBundle() || item.stockEnabled -> R.drawable.ic_ui_package
                            else -> null
                        }
                        val metaText = when {
                            showResetConfirm -> "Ponowny klik wyzeruje do 0/$target"
                            compactLowStock != null -> if (nextTimeLabel != null && !isDone) "$compactLowStock • $nextTimeLabel" else compactLowStock
                            isDone && lastTakenTime != null && item.hasBundle() -> "✓ Zestaw (${item.bundledItems.size}) • $lastTakenTime"
                            isDone && lastTakenTime != null -> "✓ Wzięte o $lastTakenTime"
                            target > 1 && isPartial && nextTimeLabel != null -> "Pozostało ${target - count}× • $nextTimeLabel"
                            target > 1 && isPartial -> "Pozostało ${target - count}× ($count/$target)"
                            item.hasBundle() && nextTimeLabel != null -> "Zestaw (${item.bundledItems.size} skł.) • $nextTimeLabel"
                            item.hasBundle() -> if (isDone) "✓ Wszystkie (${item.bundledItems.size}) zaliczone" else "Zestaw (${item.bundledItems.size} skł.)"
                            item.stockEnabled && nextTimeLabel != null -> "Zapas: ${item.stockRemaining} ${item.stockUnit} • $nextTimeLabel"
                            item.stockEnabled -> "Zapas: ${item.stockRemaining}/${maxOf(item.stockCapacity, item.stockRemaining)} ${item.stockUnit}"
                            nextTimeLabel != null -> "Pora: $nextTimeLabel"
                            else -> if (isDone) "✓ Dawka zapisana" else "Dotknij, aby odhaczyć"
                        }
                        val metaColor = if (compactLowStock != null) lowStockColor else palette.textMuted
                        views.setViewVisibility(slot.metaRowId, View.VISIBLE)
                        if (metaIconRes != null) {
                            views.setViewVisibility(slot.metaIconId, View.VISIBLE)
                            views.setImageViewResource(slot.metaIconId, metaIconRes)
                            views.setInt(slot.metaIconId, "setColorFilter", metaColor)
                        } else {
                            views.setViewVisibility(slot.metaIconId, View.GONE)
                        }
                        views.setTextViewText(slot.metaId, metaText)
                        views.setTextColor(slot.metaId, metaColor)
                    } else {
                        views.setViewVisibility(slot.metaRowId, View.GONE)
                    }

                    val tapIntent = Intent(context, SupplementWidgetProvider::class.java).apply {
                        action = ACTION_TAP_SLOT
                        putExtra(EXTRA_SUPPLEMENT_ID, item.id)
                    }
                    val tapPending = PendingIntent.getBroadcast(
                        context,
                        200 + idx,
                        tapIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(slot.cardId, tapPending)
                } else {
                    views.setViewVisibility(slot.cardId, View.GONE)
                }
            }
        }

        // Dolna sekcja widgetu 4x2 (3 tryby: Ostatnie 7 dni / Nawodnienie / Ukryj)
        val activeUndo = repo.getActiveWidgetUndoSnapshot(today)
        val bottomVis = resolveBottomSectionVisibilities(bottomMode)
        views.setViewVisibility(R.id.div_widget_bottom, if (bottomVis.showDivider) View.VISIBLE else View.GONE)
        views.setInt(R.id.div_widget_bottom, "setBackgroundColor", palette.dividerColor)
        views.setViewVisibility(R.id.panel_last7, if (bottomVis.showLast7) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.panel_bottom_water, if (bottomVis.showHydration) View.VISIBLE else View.GONE)

        // W trybie kompaktowym (Ukryj) krotka pigulka „↶ Cofnij” pojawia sie w naglowku, nie zmieniajac wysokosci kafelkow
        if (bottomMode == WidgetBottomBarMode.HIDDEN && activeUndo != null) {
            views.setViewVisibility(R.id.btn_header_undo, View.VISIBLE)
            styleUndoButton(views, R.id.btn_header_undo, isLightSurface)
            views.setOnClickPendingIntent(R.id.btn_header_undo, buildUndoBroadcast(context, 462))
        } else {
            views.setViewVisibility(R.id.btn_header_undo, View.GONE)
        }

        if (bottomVis.showLast7) {
            renderLast7BottomSection(
                context = context,
                views = views,
                repo = repo,
                settings = settings,
                today = today,
                activeToday = activeToday,
                todaySummary = todaySummary,
                dailyPct = dailyPct,
                activeUndo = activeUndo,
                palette = palette,
                isLightSurface = isLightSurface,
                isNewYearFinale = isNewYearFinale
            )
        } else if (bottomVis.showHydration) {
            renderHydrationBottomSection(
                context = context,
                views = views,
                repo = repo,
                settings = settings,
                today = today,
                activeUndo = activeUndo,
                palette = palette,
                isLightSurface = isLightSurface
            )
        }

        // Klikniecie pigulki passy / gornego paska statystyk otwiera bezposrednio zakladke „Historia”
        val openHistoryHeader = buildOpenTabIntent(context, TAB_HISTORY, 101)
        views.setOnClickPendingIntent(R.id.widget_header, openHistoryHeader)
        views.setOnClickPendingIntent(R.id.pill_streak, openHistoryHeader)
        views.setOnClickPendingIntent(R.id.row_header_status, openHistoryHeader)
        views.setOnClickPendingIntent(R.id.tv_header_stats, openHistoryHeader)

        appWidgetManager.updateAppWidget(appWidgetId, views)
    }

    private fun renderLast7BottomSection(
        context: Context,
        views: RemoteViews,
        repo: SupplementRepository,
        settings: WidgetSettings,
        today: LocalDate,
        activeToday: List<SupplementItem>,
        todaySummary: DaySummary,
        dailyPct: Int,
        activeUndo: WidgetUndoSnapshot?,
        palette: ThemePalette,
        isLightSurface: Boolean,
        isNewYearFinale: Boolean
    ) {
        views.setTextColor(R.id.tv_last7_title, palette.textSecondary)

        val nextGroup = if (settings.groupCheckInEnabled && activeToday.size > 2 && !todaySummary.isDayOff) {
            repo.getNextPendingTimeBlock(today)
        } else {
            null
        }

        val waterOn = settings.waterTrackerEnabled
        if (waterOn) {
            val waterMl = repo.getWaterIntakeMl(today)
            val waterGoal = settings.waterDailyGoalMl.coerceAtLeast(1000)
            val waterReached = waterMl >= waterGoal
            val compactWater = nextGroup != null || activeUndo != null
            val waterLabel = when {
                waterReached -> "${formatCompactLiters(waterMl)} ✓"
                compactWater -> "${formatCompactLiters(waterMl)} +"
                else -> "${formatCompactLiters(waterMl)}/${formatCompactLiters(waterGoal)} +"
            }
            val waterBg = if (isLightSurface) {
                if (waterReached) R.drawable.bg_widget_water_pill_done_light else R.drawable.bg_widget_water_pill_light
            } else {
                if (waterReached) R.drawable.bg_widget_water_pill_done else R.drawable.bg_widget_water_pill
            }
            val waterTextColor = if (isLightSurface) {
                if (waterReached) Color.parseColor("#065F46") else Color.parseColor("#0369A1")
            } else {
                if (waterReached) Color.parseColor("#A7F3D0") else Color.parseColor("#BAE6FD")
            }
            views.setViewVisibility(R.id.pill_widget_water_mini, View.VISIBLE)
            views.setInt(R.id.pill_widget_water_mini, "setBackgroundResource", waterBg)
            views.setInt(R.id.iv_widget_water_mini, "setColorFilter", waterTextColor)
            views.setTextViewText(R.id.btn_widget_water, waterLabel)
            views.setTextColor(R.id.btn_widget_water, waterTextColor)
            views.setOnClickPendingIntent(R.id.pill_widget_water_mini, buildAddWaterBroadcast(context, 450))
        } else {
            views.setViewVisibility(R.id.pill_widget_water_mini, View.GONE)
        }

        if (activeUndo != null) {
            views.setTextViewText(R.id.tv_last7_title, activeUndo.shortTitle)
            views.setTextColor(
                R.id.tv_last7_title,
                if (isLightSurface) Color.parseColor("#92400E") else Color.parseColor("#FDE68A")
            )
            views.setViewVisibility(R.id.tv_last7_summary, View.GONE)
            views.setViewVisibility(R.id.btn_widget_group_action, View.GONE)
            views.setViewVisibility(R.id.btn_widget_undo, View.VISIBLE)
            styleUndoButton(views, R.id.btn_widget_undo, isLightSurface)
            views.setOnClickPendingIntent(R.id.btn_widget_undo, buildUndoBroadcast(context, 460))
        } else if (nextGroup != null) {
            val titlePrefix = if (waterOn) "7 dni" else "Ostatnie 7 dni"
            views.setTextViewText(
                R.id.tv_last7_title,
                "$titlePrefix • ${todaySummary.completedDoses}/${todaySummary.requiredDoses}"
            )
            views.setViewVisibility(R.id.tv_last7_summary, View.GONE)
            views.setViewVisibility(R.id.btn_widget_undo, View.GONE)
            views.setViewVisibility(R.id.btn_widget_group_action, View.VISIBLE)
            views.setTextViewText(R.id.btn_widget_group_action, "✓ Zalicz ${nextGroup.block.shortLabel}")
            views.setInt(
                R.id.btn_widget_group_action,
                "setBackgroundResource",
                if (isLightSurface) R.drawable.bg_widget_group_pill_light else R.drawable.bg_widget_group_pill
            )
            views.setTextColor(
                R.id.btn_widget_group_action,
                if (isLightSurface) Color.parseColor("#065F46") else Color.parseColor("#A7F3D0")
            )
            val groupIntent = Intent(context, SupplementWidgetProvider::class.java).apply {
                action = ACTION_CHECK_GROUP
                putExtra(EXTRA_TIME_BLOCK, nextGroup.block.key)
            }
            val groupPending = PendingIntent.getBroadcast(
                context,
                400 + nextGroup.block.ordinal,
                groupIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_widget_group_action, groupPending)
        } else {
            views.setTextViewText(R.id.tv_last7_title, "Ostatnie 7 dni")
            views.setViewVisibility(R.id.btn_widget_undo, View.GONE)
            views.setViewVisibility(R.id.btn_widget_group_action, View.GONE)
            views.setViewVisibility(R.id.tv_last7_summary, View.VISIBLE)
            val summaryLabel = when {
                todaySummary.isDayOff && waterOn -> "Wolny"
                todaySummary.isDayOff -> "Dzień wolny"
                waterOn -> "${todaySummary.completedDoses}/${todaySummary.requiredDoses}"
                else -> "Dziś: ${todaySummary.completedDoses}/${todaySummary.requiredDoses}"
            }
            views.setTextViewText(R.id.tv_last7_summary, summaryLabel)
            views.setTextColor(
                R.id.tv_last7_summary,
                when {
                    isNewYearFinale -> Color.parseColor("#6EE7B7")
                    dailyPct >= 100 -> if (isLightSurface) Color.parseColor("#047857") else Color.parseColor("#34D399")
                    else -> palette.accentColor
                }
            )
        }

        val last7 = repo.getLast7Days(today)
        last7.forEachIndexed { index, day ->
            views.setTextViewText(DAY_LABEL_IDS[index], day.dayShort)
            views.setTextColor(
                DAY_LABEL_IDS[index],
                if (day.isToday) palette.textPrimary else palette.textSecondary
            )

            val ringBitmap = DayProgressRingRenderer.renderBitmap(
                context = context,
                day = day,
                sizeDp = 28,
                lightSurface = isLightSurface
            )
            views.setImageViewBitmap(DAY_DOT_IDS[index], ringBitmap)
            views.setOnClickPendingIntent(
                DAY_COL_IDS[index],
                buildOpenDayDetailsIntent(context, day.date, 500 + index)
            )
        }

        val openHistory = buildOpenTabIntent(context, TAB_HISTORY, 102)
        views.setOnClickPendingIntent(R.id.panel_last7, openHistory)
        views.setOnClickPendingIntent(R.id.tv_last7_title, openHistory)
        views.setOnClickPendingIntent(R.id.tv_last7_summary, openHistory)
    }

    private fun renderHydrationBottomSection(
        context: Context,
        views: RemoteViews,
        repo: SupplementRepository,
        settings: WidgetSettings,
        today: LocalDate,
        activeUndo: WidgetUndoSnapshot?,
        palette: ThemePalette,
        isLightSurface: Boolean
    ) {
        val waterMl = repo.getWaterIntakeMl(today)
        val waterGoal = settings.waterDailyGoalMl.coerceAtLeast(1000)
        val stepMl = settings.waterStepMl.coerceIn(100, 500)
        val waterPct = ((waterMl * 100) / waterGoal).coerceIn(0, 100)
        val waterReached = waterMl >= waterGoal

        val iconTint = when {
            waterReached -> if (isLightSurface) Color.parseColor("#047857") else Color.parseColor("#34D399")
            isLightSurface -> Color.parseColor("#0284C7")
            else -> Color.parseColor("#38BDF8")
        }
        views.setInt(R.id.iv_bottom_water_icon, "setColorFilter", iconTint)

        val labelText = formatWidgetHydrationLabel(
            waterMl = waterMl,
            goalMl = waterGoal,
            activeUndoTitle = activeUndo?.shortTitle
        )
        views.setTextViewText(R.id.tv_bottom_water_label, labelText)
        views.setTextColor(
            R.id.tv_bottom_water_label,
            if (activeUndo != null) {
                if (isLightSurface) Color.parseColor("#92400E") else Color.parseColor("#FDE68A")
            } else {
                palette.textPrimary
            }
        )

        views.setViewVisibility(R.id.pb_bottom_water, if (isLightSurface) View.GONE else View.VISIBLE)
        views.setViewVisibility(R.id.pb_bottom_water_light, if (isLightSurface) View.VISIBLE else View.GONE)
        val activeWaterPbId = if (isLightSurface) R.id.pb_bottom_water_light else R.id.pb_bottom_water
        views.setProgressBar(activeWaterPbId, 100, waterPct, false)

        // Bezposredni przycisk „+250 ml” (zgodnie z ustawionym krokiem szklanki, domyslnie 250 ml)
        views.setTextViewText(R.id.btn_bottom_water_add, "+$stepMl ml")
        val addBg = when {
            waterReached -> if (isLightSurface) R.drawable.bg_widget_water_pill_done_light else R.drawable.bg_widget_water_pill_done
            isLightSurface -> R.drawable.bg_widget_water_add_btn_light
            else -> R.drawable.bg_widget_water_add_btn
        }
        val addTextCol = when {
            waterReached -> if (isLightSurface) Color.parseColor("#065F46") else Color.parseColor("#A7F3D0")
            isLightSurface -> Color.parseColor("#0369A1")
            else -> Color.parseColor("#BAE6FD")
        }
        views.setInt(R.id.btn_bottom_water_add, "setBackgroundResource", addBg)
        views.setTextColor(R.id.btn_bottom_water_add, addTextCol)
        views.setOnClickPendingIntent(R.id.btn_bottom_water_add, buildAddWaterBroadcast(context, 451))

        if (activeUndo != null) {
            views.setViewVisibility(R.id.btn_bottom_water_undo, View.VISIBLE)
            styleUndoButton(views, R.id.btn_bottom_water_undo, isLightSurface)
            views.setOnClickPendingIntent(R.id.btn_bottom_water_undo, buildUndoBroadcast(context, 461))
        } else {
            views.setViewVisibility(R.id.btn_bottom_water_undo, View.GONE)
        }

        // Klikniecie strefy paska wody (poza przyciskiem +250 ml) otwiera aplikacje na Pulpicie
        views.setOnClickPendingIntent(
            R.id.zone_widget_water_info,
            buildOpenTabIntent(context, TAB_HOME, 112, focusWater = true)
        )
    }

    private fun styleUndoButton(views: RemoteViews, viewId: Int, isLightSurface: Boolean) {
        views.setTextViewText(viewId, "↶ Cofnij")
        views.setInt(
            viewId,
            "setBackgroundResource",
            if (isLightSurface) R.drawable.bg_widget_undo_pill_light else R.drawable.bg_widget_undo_pill
        )
        views.setTextColor(
            viewId,
            if (isLightSurface) Color.parseColor("#92400E") else Color.parseColor("#FEF3C7")
        )
    }

    fun updateCompactWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int
    ) {
        val repo = SupplementRepository(context)
        val settings = repo.getSettings()
        val today = LocalDate.now()
        val activeTheme = settings.effectiveWidgetThemeMode(today)
        val isLightSurface = activeTheme == AppThemeMode.LIGHT ||
            (activeTheme == AppThemeMode.MATERIAL_YOU && !isSystemNightMode(context))
        val effectiveContrastMode = if (activeTheme == AppThemeMode.MATERIAL_YOU && isLightSurface) {
            AppThemeMode.LIGHT
        } else {
            activeTheme
        }
        val palette = resolvePalette(context, activeTheme, isLightSurface)
        val views = RemoteViews(context.packageName, R.layout.widget_supplements_compact)

        val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
        val widgetWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 280)

        views.setImageViewResource(R.id.c_bg_layer, palette.widgetBgDrawable)
        views.setInt(R.id.c_bg_layer, "setImageAlpha", opacityToAlpha(settings.opacityPercent))

        val isWinter = activeTheme == AppThemeMode.WINTER
        val isNewYear = activeTheme == AppThemeMode.NEW_YEAR
        val isChristmas = activeTheme == AppThemeMode.CHRISTMAS
        val animOn = settings.festiveAnimationsEnabled
        val showBorder = !settings.widgetBorderless

        views.setViewVisibility(R.id.pb_c_winter_snow, if (isWinter && animOn) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.pb_c_christmas_snow, if (isChristmas && animOn) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.c_iv_snow_cap, if (isWinter) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.c_iv_new_year_ambient, if (isNewYear) View.VISIBLE else View.GONE)
        val showCompactNyAvd = if (isNewYear && animOn) View.VISIBLE else View.GONE
        COMPACT_NY_AVD_IDS.forEach { avdId -> views.setViewVisibility(avdId, showCompactNyAvd) }
        views.setViewVisibility(R.id.c_iv_new_year_burst, View.GONE)
        views.setViewVisibility(R.id.pb_c_christmas_lights, if (isChristmas && animOn) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.c_iv_lights_static, if (isChristmas && !animOn) View.VISIBLE else View.GONE)

        if (!showBorder) {
            views.setViewVisibility(R.id.c_border_layer, View.GONE)
            views.setViewVisibility(R.id.c_iv_new_year_fg, View.GONE)
        } else if (isNewYear) {
            views.setViewVisibility(R.id.c_border_layer, View.GONE)
            views.setViewVisibility(R.id.c_iv_new_year_fg, View.VISIBLE)
        } else {
            views.setImageViewResource(R.id.c_border_layer, palette.widgetBorderDrawable)
            views.setViewVisibility(R.id.c_border_layer, View.VISIBLE)
            views.setViewVisibility(R.id.c_iv_new_year_fg, View.GONE)
        }

        val activeToday = repo.getWidgetSupplements(today)
        val todaySummary = repo.getDaySummary(today, today)
        val streak = repo.getCurrentStreak(today)
        val isCompactNewYearFinale = isNewYear && activeToday.isNotEmpty() && !todaySummary.isFrozen && todaySummary.isFull
        views.setViewVisibility(R.id.pb_c_widget_ny_finale, if (isCompactNewYearFinale) View.VISIBLE else View.GONE)

        val streakColor = if (activeTheme == AppThemeMode.MATERIAL_YOU) {
            ContextCompat.getColor(context, R.color.dynamic_streak_text)
        } else {
            resolveStreakTextColor(activeTheme)
        }
        val cStreakIconRes = resolveStreakVectorIconRes(activeTheme, todaySummary.isFrozen)
        views.setImageViewResource(R.id.c_iv_streak_icon, cStreakIconRes)
        views.setInt(R.id.c_iv_streak_icon, "setColorFilter", streakColor)
        views.setTextViewText(R.id.c_tv_streak, PolishDateLabels.formatDays(streak))
        views.setInt(
            R.id.c_pill_streak,
            "setBackgroundResource",
            if (activeTheme == AppThemeMode.MATERIAL_YOU) R.drawable.bg_streak_badge_dynamic else resolveStreakBadgeBackgroundRes(activeTheme)
        )
        views.setTextColor(R.id.c_tv_streak, streakColor)
        views.setOnClickPendingIntent(R.id.c_pill_streak, buildOpenTabIntent(context, TAB_HISTORY, 104))

        if (activeToday.isEmpty()) {
            views.setViewVisibility(R.id.c_slots_row, View.GONE)
            views.setViewVisibility(R.id.c_tv_day_off, View.VISIBLE)
            views.setTextColor(R.id.c_tv_day_off, palette.textSecondary)
            views.setOnClickPendingIntent(R.id.c_tv_day_off, buildOpenTabIntent(context, TAB_HOME, 106))
        } else {
            views.setViewVisibility(R.id.c_tv_day_off, View.GONE)
            views.setViewVisibility(R.id.c_slots_row, View.VISIBLE)

            val slotCount = activeToday.size
            val showCompactNames = slotCount <= 2 && widgetWidthDp >= 210
            val isLargeBias = settings.widgetScaleMode == WidgetScaleMode.LARGE
            val isMediumBias = settings.widgetScaleMode == WidgetScaleMode.MEDIUM

            val cIconDp = when {
                slotCount <= 1 -> if (isLargeBias) 34f else if (isMediumBias) 28f else 31f
                slotCount == 2 -> if (isLargeBias) 31f else if (isMediumBias) 25f else 28f
                else -> if (isLargeBias) 26f else 23f
            }
            val cTitleBaseSp = when {
                slotCount <= 1 -> if (isLargeBias) 15f else 14f
                else -> if (isLargeBias) 13.5f else 12.5f
            }
            val cStatusSp = when {
                slotCount <= 2 -> if (isLargeBias) 13.5f else 12.5f
                else -> 11.5f
            }

            val armedResetId = repo.getActivePendingResetSupplementId(today)

            COMPACT_SLOTS.forEachIndexed { idx, slot ->
                if (idx < activeToday.size) {
                    val item = activeToday[idx]
                    val count = repo.getCount(item.id, today)
                    val target = item.targetPerDay
                    val isDone = count >= target
                    val isPartial = count > 0 && !isDone
                    val isDue = repo.isDoseDueNow(item, count, today)
                    val showResetConfirm = isDone && armedResetId == item.id
                    val showDueGlow = !showResetConfirm && settings.visualDueHighlightEnabled && !isDone && isDue
                    val displayName = item.displayWidgetName()

                    views.setViewVisibility(slot.slotId, View.VISIBLE)
                    views.setImageViewResource(slot.iconId, SupplementIcons.drawableForIcon(item.icon))
                    views.setViewVisibility(slot.dueEdgeId, if (showDueGlow) View.VISIBLE else View.GONE)
                    views.setViewVisibility(slot.dueDotId, if (showDueGlow) View.VISIBLE else View.GONE)

                    if (showCompactNames) {
                        views.setViewVisibility(slot.titleId, View.VISIBLE)
                        views.setTextViewText(slot.titleId, displayName)
                        views.setTextColor(slot.titleId, palette.textPrimary)
                        val adjTitleSp = if (slotCount == 2 && (displayName.length >= 9 || showDueGlow || showResetConfirm)) cTitleBaseSp - 1f else cTitleBaseSp
                        views.setTextViewTextSize(slot.titleId, TypedValue.COMPLEX_UNIT_SP, adjTitleSp.coerceAtLeast(10.5f))
                    } else {
                        views.setViewVisibility(slot.titleId, View.GONE)
                    }

                    val (stText, stColor) = resolveCompactStatusStyle(
                        mode = effectiveContrastMode,
                        showResetConfirm = showResetConfirm,
                        isDone = isDone,
                        showDueGlow = showDueGlow,
                        isPartial = isPartial,
                        count = count,
                        target = target,
                        slotCount = slotCount,
                        fallbackSecondaryColor = palette.textSecondary
                    )
                    views.setTextViewText(slot.statusId, stText)
                    views.setTextColor(slot.statusId, stColor)
                    views.setTextViewTextSize(
                        slot.statusId,
                        TypedValue.COMPLEX_UNIT_SP,
                        if (stText == "TERAZ" || stText == "Reset?") (cStatusSp - 1.5f).coerceAtLeast(9.5f) else cStatusSp
                    )

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        views.setViewLayoutWidth(slot.iconId, cIconDp, TypedValue.COMPLEX_UNIT_DIP)
                        views.setViewLayoutHeight(slot.iconId, cIconDp, TypedValue.COMPLEX_UNIT_DIP)
                    }

                    val slotBg = if (showResetConfirm) {
                        if (isLightSurface) R.drawable.bg_widget_card_confirm_reset_light else R.drawable.bg_widget_card_confirm_reset
                    } else {
                        resolveCardBackground(activeTheme, isDone, isPartial, showDueGlow)
                    }
                    views.setInt(slot.slotId, "setBackgroundResource", slotBg)

                    val tapIntent = Intent(context, CompactSupplementWidgetProvider::class.java).apply {
                        action = ACTION_TAP_SLOT
                        putExtra(EXTRA_SUPPLEMENT_ID, item.id)
                    }
                    val tapPending = PendingIntent.getBroadcast(
                        context,
                        300 + idx,
                        tapIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(slot.slotId, tapPending)
                } else {
                    views.setViewVisibility(slot.slotId, View.GONE)
                }
            }
        }

        appWidgetManager.updateAppWidget(appWidgetId, views)
    }

    /**
     * Tonalne, bezramkowe powierzchnie kafelkow suplementow na widgecie 4x2 i 4x1
     * — delikatny bursztynowy akcent obrysu WYLACZNIE dla aktywnego stanu TERAZ (isDue).
     */
    private fun resolveCardBackground(
        mode: AppThemeMode,
        isDone: Boolean,
        isPartial: Boolean,
        isDue: Boolean
    ): Int {
        return when (mode) {
            AppThemeMode.LIGHT -> when {
                isDone -> R.drawable.bg_widget_tile_done_light
                isDue -> R.drawable.bg_widget_tile_due_light
                isPartial -> R.drawable.bg_widget_tile_partial_light
                else -> R.drawable.bg_widget_tile_pending_light
            }
            AppThemeMode.MATERIAL_YOU -> when {
                isDone -> R.drawable.bg_widget_tile_done_dynamic
                isDue -> R.drawable.bg_widget_tile_due_dynamic
                isPartial -> R.drawable.bg_widget_tile_partial_dynamic
                else -> R.drawable.bg_widget_tile_pending_dynamic
            }
            AppThemeMode.WINTER -> when {
                isDone -> R.drawable.bg_widget_tile_done_winter
                isDue -> R.drawable.bg_widget_tile_due
                isPartial -> R.drawable.bg_widget_tile_partial_winter
                else -> R.drawable.bg_widget_tile_pending_winter
            }
            AppThemeMode.CHRISTMAS -> when {
                isDone -> R.drawable.bg_widget_tile_done_christmas
                isDue -> R.drawable.bg_widget_tile_due
                else -> R.drawable.bg_widget_tile_pending_christmas
            }
            else -> when {
                isDone -> R.drawable.bg_widget_tile_done
                isDue -> R.drawable.bg_widget_tile_due
                isPartial -> R.drawable.bg_widget_tile_partial
                else -> R.drawable.bg_widget_tile_pending
            }
        }
    }

    private fun buildAddWaterBroadcast(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, SupplementWidgetProvider::class.java).apply {
            action = ACTION_ADD_WATER
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildUndoBroadcast(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, SupplementWidgetProvider::class.java).apply {
            action = ACTION_UNDO_LAST
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildOpenTabIntent(
        context: Context,
        initialTab: String,
        requestCode: Int,
        focusWater: Boolean = false
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = "$ACTION_OPEN_TAB.$initialTab.$requestCode"
            putExtra(EXTRA_INITIAL_TAB, initialTab)
            if (focusWater) putExtra(EXTRA_FOCUS_WATER, true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildOpenDayDetailsIntent(
        context: Context,
        date: LocalDate,
        requestCode: Int
    ): PendingIntent {
        val isoDate = date.format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE)
        val intent = Intent(context, MainActivity::class.java).apply {
            action = "$ACTION_OPEN_DAY_DETAILS.$isoDate"
            putExtra(EXTRA_INITIAL_TAB, TAB_HISTORY)
            putExtra(EXTRA_OPEN_DAY_DATE, isoDate)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun formatCompactLiters(ml: Int): String {
        val safe = ml.coerceAtLeast(0)
        if (safe == 0) return "0L"
        val liters = safe / 1000.0
        val clean = String.format(java.util.Locale.US, "%.2f", liters)
            .trimEnd('0')
            .trimEnd('.')
            .replace('.', ',')
        return "${clean}L"
    }

    private data class ThemePalette(
        val widgetBgDrawable: Int,
        val widgetBorderDrawable: Int,
        val textPrimary: Int,
        val textSecondary: Int,
        val textMuted: Int,
        val accentColor: Int,
        val dividerColor: Int
    )

    private fun resolvePalette(context: Context, mode: AppThemeMode, isLightSurface: Boolean): ThemePalette {
        return when (mode) {
            AppThemeMode.LIGHT -> ThemePalette(
                widgetBgDrawable = R.drawable.bg_widget_light,
                widgetBorderDrawable = R.drawable.fg_widget_border_light,
                textPrimary = Color.parseColor("#0F172A"),
                textSecondary = Color.parseColor("#475569"),
                textMuted = Color.parseColor("#64748B"),
                accentColor = Color.parseColor("#047857"),
                dividerColor = Color.parseColor("#2264748B")
            )
            AppThemeMode.MATERIAL_YOU -> ThemePalette(
                widgetBgDrawable = R.drawable.bg_widget_dynamic,
                widgetBorderDrawable = R.drawable.fg_widget_border_dynamic,
                textPrimary = ContextCompat.getColor(context, R.color.dynamic_text_primary),
                textSecondary = ContextCompat.getColor(context, R.color.dynamic_text_secondary),
                textMuted = ContextCompat.getColor(context, R.color.dynamic_text_secondary),
                accentColor = ContextCompat.getColor(context, R.color.dynamic_accent),
                dividerColor = if (isLightSurface) Color.parseColor("#200F172A") else Color.parseColor("#2494A3B8")
            )
            AppThemeMode.WINTER -> ThemePalette(
                widgetBgDrawable = R.drawable.bg_widget_winter,
                widgetBorderDrawable = R.drawable.fg_widget_border_winter,
                textPrimary = Color.parseColor("#F8FAFC"),
                textSecondary = Color.parseColor("#CBD5E1"),
                textMuted = Color.parseColor("#94A3B8"),
                accentColor = Color.parseColor("#2DD4BF"),
                dividerColor = Color.parseColor("#2494A3B8")
            )
            AppThemeMode.NEW_YEAR -> ThemePalette(
                widgetBgDrawable = R.drawable.bg_widget_new_year,
                widgetBorderDrawable = R.drawable.fg_widget_new_year_frame,
                textPrimary = Color.parseColor("#F8FAFC"),
                textSecondary = Color.parseColor("#CBD5E1"),
                textMuted = Color.parseColor("#94A3B8"),
                accentColor = Color.parseColor("#F5D07A"),
                dividerColor = Color.parseColor("#26F5D07A")
            )
            AppThemeMode.CHRISTMAS -> ThemePalette(
                widgetBgDrawable = R.drawable.bg_widget_christmas,
                widgetBorderDrawable = R.drawable.fg_widget_border_christmas,
                textPrimary = Color.parseColor("#FEF3C7"),
                textSecondary = Color.parseColor("#FCD34D"),
                textMuted = Color.parseColor("#FDE68A"),
                accentColor = Color.parseColor("#FCD34D"),
                dividerColor = Color.parseColor("#28FCD34D")
            )
            AppThemeMode.DARK -> ThemePalette(
                widgetBgDrawable = R.drawable.bg_widget,
                widgetBorderDrawable = R.drawable.fg_widget_border_dark,
                textPrimary = Color.parseColor("#F8FAFC"),
                textSecondary = Color.parseColor("#94A3B8"),
                textMuted = Color.parseColor("#94A3B8"),
                accentColor = Color.parseColor("#34D399"),
                dividerColor = Color.parseColor("#2264748B")
            )
        }
    }

    internal fun resolveStreakBadgeBackgroundRes(mode: AppThemeMode): Int = when (mode) {
        AppThemeMode.LIGHT -> R.drawable.bg_streak_badge_light
        AppThemeMode.WINTER -> R.drawable.bg_streak_badge_winter
        AppThemeMode.NEW_YEAR -> R.drawable.bg_streak_badge_new_year
        AppThemeMode.CHRISTMAS -> R.drawable.bg_streak_badge_christmas
        else -> R.drawable.bg_streak_badge
    }

    internal fun resolveStreakTextColor(mode: AppThemeMode): Int = when (mode) {
        AppThemeMode.LIGHT -> 0xFF9A3412.toInt()
        AppThemeMode.WINTER -> 0xFFCCFBF1.toInt()
        AppThemeMode.NEW_YEAR -> 0xFFFDE68A.toInt()
        AppThemeMode.CHRISTMAS -> 0xFFFEF3C7.toInt()
        else -> 0xFFFDBA74.toInt()
    }

    internal fun resolveLowStockTextColor(mode: AppThemeMode): Int =
        if (mode == AppThemeMode.LIGHT) 0xFFB45309.toInt() else 0xFFF59E0B.toInt()

    internal fun resolveFullCardBadgeStyle(
        mode: AppThemeMode,
        isDone: Boolean,
        isPartial: Boolean,
        count: Int,
        target: Int,
        fallbackPendingColor: Int
    ): Pair<String, Int> {
        val isLight = mode == AppThemeMode.LIGHT
        val isChristmas = mode == AppThemeMode.CHRISTMAS
        val doneColor = when {
            isChristmas -> 0xFFFDE68A.toInt()
            isLight -> 0xFF047857.toInt()
            else -> 0xFF34D399.toInt()
        }
        val partialColor = if (isLight) 0xFF92400E.toInt() else 0xFFFBBF24.toInt()
        return when {
            isDone -> if (isChristmas) Pair("★", doneColor) else Pair("✓", doneColor)
            target == 2 && isPartial -> Pair("● ○", partialColor)
            target == 2 -> Pair("○ ○", fallbackPendingColor)
            target > 2 && isPartial -> Pair("$count/$target", partialColor)
            target > 2 -> Pair("0/$target", fallbackPendingColor)
            else -> Pair("○", fallbackPendingColor)
        }
    }

    internal fun resolveCompactStatusStyle(
        mode: AppThemeMode,
        showResetConfirm: Boolean,
        isDone: Boolean,
        showDueGlow: Boolean,
        isPartial: Boolean,
        count: Int,
        target: Int,
        slotCount: Int,
        fallbackSecondaryColor: Int
    ): Pair<String, Int> {
        val isLight = mode == AppThemeMode.LIGHT
        val isChristmas = mode == AppThemeMode.CHRISTMAS
        val dueColor = if (isLight) 0xFF92400E.toInt() else 0xFFFDE68A.toInt()
        val partialColor = if (isLight) 0xFFB45309.toInt() else 0xFFFBBF24.toInt()
        val doneColor = when {
            isChristmas -> 0xFFFDE68A.toInt()
            isLight -> 0xFF047857.toInt()
            else -> 0xFF34D399.toInt()
        }
        return when {
            showResetConfirm -> Pair("Reset?", if (isLight) 0xFFBE123C.toInt() else 0xFFFDA4AF.toInt())
            isDone -> if (isChristmas) Pair("★", doneColor) else Pair("✓", doneColor)
            showDueGlow && target == 1 && slotCount <= 2 -> Pair("TERAZ", dueColor)
            showDueGlow -> Pair("$count/$target", dueColor)
            isPartial -> Pair("$count/$target", partialColor)
            target > 1 -> Pair("0/$target", fallbackSecondaryColor)
            else -> Pair("0/1", fallbackSecondaryColor)
        }
    }

    internal const val UPCOMING_TER_LEAD_MINUTES = 30L

    internal fun isTimeInBlock(now: LocalTime, block: TimeOfDayBlock): Boolean {
        val hour = now.hour
        return when (block) {
            TimeOfDayBlock.MORNING -> hour in 5..11
            TimeOfDayBlock.POST_WORKOUT -> hour in 12..17
            TimeOfDayBlock.EVENING -> hour in 18..23
        }
    }

    internal fun resolveTargetBlockForDose(item: SupplementItem, currentCount: Int): TimeOfDayBlock? {
        val orderedBlocks = item.orderedTimeBlocks()
        if (orderedBlocks.isEmpty()) return null
        val target = item.targetPerDay.coerceAtLeast(1)
        return orderedBlocks.firstOrNull { block ->
            item.expectedCountAfterBlock(block, target) > currentCount
        } ?: orderedBlocks.lastOrNull()
    }

    internal fun resolveUpcomingHeaderPrefix(
        item: SupplementItem,
        currentCount: Int,
        expectedTime: LocalTime?,
        now: LocalTime,
        isDoseDueNow: Boolean = false
    ): String {
        if (isDoseDueNow) return "Ter.:"
        if (expectedTime != null) {
            val activeWindowStart = if (expectedTime.isBefore(LocalTime.of(0, UPCOMING_TER_LEAD_MINUTES.toInt()))) {
                LocalTime.MIDNIGHT
            } else {
                expectedTime.minusMinutes(UPCOMING_TER_LEAD_MINUTES)
            }
            return if (!now.isBefore(activeWindowStart)) "Ter.:" else "Nast.:"
        }
        val targetBlock = resolveTargetBlockForDose(item, currentCount)
        if (targetBlock != null && isTimeInBlock(now, targetBlock)) {
            return "Ter.:"
        }
        return "Nast.:"
    }

    internal fun formatUpcomingHeaderStatus(
        item: SupplementItem,
        currentCount: Int,
        nextResolved: ResolvedReminder?,
        now: LocalTime,
        isDoseDueNow: Boolean = false
    ): String {
        val prefix = resolveUpcomingHeaderPrefix(
            item = item,
            currentCount = currentCount,
            expectedTime = nextResolved?.habitTime,
            now = now,
            isDoseDueNow = isDoseDueNow
        )
        val nextTime = nextResolved?.let {
            if (it.isLearned) "~${it.formattedHabitTime()}" else it.formattedHabitTime()
        }
        return when {
            nextTime != null -> "$prefix ${item.displayWidgetName()} ($nextTime)"
            item.targetPerDay > 1 -> "$prefix ${item.displayWidgetName()} ($currentCount/${item.targetPerDay})"
            else -> "$prefix ${item.displayWidgetName()}"
        }
    }
}
