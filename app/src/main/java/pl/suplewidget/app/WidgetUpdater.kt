package pl.suplewidget.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

object WidgetUpdater {

    const val ACTION_TAP_SLOT = "pl.suplewidget.app.ACTION_TAP_SLOT"
    const val EXTRA_SUPPLEMENT_ID = "extra_supplement_id"
    const val ACTION_CHECK_GROUP = "pl.suplewidget.app.ACTION_CHECK_GROUP"
    const val EXTRA_TIME_BLOCK = "extra_time_block"
    const val ACTION_ADD_WATER = "pl.suplewidget.app.ACTION_ADD_WATER"
    const val ACTION_UNDO_LAST = "pl.suplewidget.app.ACTION_UNDO_LAST"
    const val ACTION_OPEN_DAY_DETAILS = "pl.suplewidget.app.ACTION_OPEN_DAY_DETAILS"
    const val EXTRA_OPEN_DAY_DATE = "extra_open_day_date"

    private data class FullSlotViews(
        val cardId: Int,
        val iconId: Int,
        val titleId: Int,
        val hintId: Int,
        val badgeId: Int,
        val duePillId: Int,
        val dueDotId: Int,
        val dueTextId: Int,
        val dueEdgeId: Int,
        val progressId: Int,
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
        FullSlotViews(R.id.card_slot_0, R.id.iv_icon_0, R.id.tv_title_0, R.id.tv_hint_0, R.id.tv_badge_0, R.id.pill_due_now_0, R.id.pb_due_dot_0, R.id.tv_due_now_0, R.id.pb_due_edge_0, R.id.pb_slot_0, R.id.tv_meta_0),
        FullSlotViews(R.id.card_slot_1, R.id.iv_icon_1, R.id.tv_title_1, R.id.tv_hint_1, R.id.tv_badge_1, R.id.pill_due_now_1, R.id.pb_due_dot_1, R.id.tv_due_now_1, R.id.pb_due_edge_1, R.id.pb_slot_1, R.id.tv_meta_1),
        FullSlotViews(R.id.card_slot_2, R.id.iv_icon_2, R.id.tv_title_2, R.id.tv_hint_2, R.id.tv_badge_2, R.id.pill_due_now_2, R.id.pb_due_dot_2, R.id.tv_due_now_2, R.id.pb_due_edge_2, R.id.pb_slot_2, R.id.tv_meta_2),
        FullSlotViews(R.id.card_slot_3, R.id.iv_icon_3, R.id.tv_title_3, R.id.tv_hint_3, R.id.tv_badge_3, R.id.pill_due_now_3, R.id.pb_due_dot_3, R.id.tv_due_now_3, R.id.pb_due_edge_3, R.id.pb_slot_3, R.id.tv_meta_3)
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
     * Okolicznosciowy podpis na gornej belce widgetu przy 100% dawek w motywie Nowy Rok
     * (prawa pigulka wyswietla juz „100%”, wiec srodkowy podpis jest zwiezly i zawsze miesci sie w calosci).
     * - W grudniu wylicza rok = biezacy rok + 1; w styczniu (i innych miesiacach) biezacy rok.
     * - 2-3 stycznia: „Mocny start <ROK>!”
     * - 30-31 grudnia, 1 stycznia oraz recznie wymuszony NEW_YEAR poza 2-3 stycznia: „Szczęśliwego <ROK>!”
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

    private val celebrationSeqToken = AtomicLong(0L)
    private val celebrationExecutor by lazy { Executors.newCachedThreadPool() }

    fun shouldPlayNewYearWidgetCelebration(context: Context): Boolean {
        val repo = SupplementRepository(context)
        val settings = repo.getSettings()
        return settings.effectiveThemeMode(LocalDate.now()) == AppThemeMode.NEW_YEAR &&
            settings.festiveAnimationsEnabled
    }

    /**
     * Uruchamia krotki, 3-stopniowy impuls celebracyjny (~0.8 s) na warstwie wierzchniej widgetow 4x2 i 4x1
     * w ramach BroadcastReceiver.goAsync(), z bezpiecznym anulowaniem przy szybkim ponownym kliknieciu.
     * Plynne fajerwerki AVD 60 FPS pod spodem pozostaja aktywne bez przerwy.
     */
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

                // Wygaszenie warstwy impulsu po zakonczeniu sekwencji (~0.8 s)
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
            // Opcja 3: 1 klik zalicza dawke + zapisuje migawke „Cofnij” na 10 sekund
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
            // Opcja 2: asymetryczna ochrona — cofniecie gotowego kafelka wymaga 2 klikniec w ciagu 4,5 s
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

        // Zapisz migawke przed grupowym zaliczeniem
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
        val today = LocalDate.now()
        val dateStr = today.format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE)
        val settings = repo.getSettings()
        val step = settings.waterStepMl.coerceIn(100, 500)
        val prevWater = repo.getWaterIntakeMl(today)
        val afterWater = repo.addWaterMl(step, today)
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

    fun updateFullWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int
    ) {
        val repo = SupplementRepository(context)
        val settings = repo.getSettings()
        val today = LocalDate.now()
        val activeTheme = settings.effectiveThemeMode(today)
        val palette = resolvePalette(context, activeTheme)
        val views = RemoteViews(context.packageName, R.layout.widget_supplements)

        // Odczytaj realna szerokosc i wysokosc widgetu na pulpicie dla auto-skalowania
        val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
        val widgetWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 320)
        val widgetHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 180)

        views.setImageViewResource(R.id.widget_bg_layer, palette.widgetBgDrawable)
        views.setInt(R.id.widget_bg_layer, "setImageAlpha", opacityToAlpha(settings.opacityPercent))

        val isWinter = activeTheme == AppThemeMode.WINTER
        val isNewYear = activeTheme == AppThemeMode.NEW_YEAR
        val isChristmas = activeTheme == AppThemeMode.CHRISTMAS
        val animOn = settings.festiveAnimationsEnabled
        views.setViewVisibility(R.id.pb_widget_winter_snow, if (isWinter && animOn) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.pb_widget_christmas_snow, if (isChristmas && animOn) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.iv_widget_snow_cap, if (isWinter) View.VISIBLE else View.GONE)
        // Warstwy motywu NEW_YEAR: 0 B bitmap w normalnym odswiezaniu (stala oprawa + 4 AVD 60 FPS)
        views.setViewVisibility(R.id.iv_widget_new_year_fg, if (isNewYear) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.iv_widget_new_year_ambient, if (isNewYear) View.VISIBLE else View.GONE)
        val showFullNyAvd = if (isNewYear && animOn) View.VISIBLE else View.GONE
        FULL_NY_AVD_IDS.forEach { avdId ->
            views.setViewVisibility(avdId, showFullNyAvd)
        }
        views.setViewVisibility(R.id.iv_widget_new_year_burst, View.GONE)
        views.setViewVisibility(R.id.pb_widget_christmas_lights, if (isChristmas && animOn) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.iv_widget_lights_static, if (isChristmas && !animOn) View.VISIBLE else View.GONE)
        val activeToday = repo.getWidgetSupplements(today)
        val todaySummary = repo.getDaySummary(today, today)
        val streak = repo.getCurrentStreak(today)
        val best = repo.getBestStreak(today)

        val dailyPct = if (todaySummary.isDayOff || todaySummary.requiredDoses == 0) {
            100
        } else {
            ((todaySummary.completedDoses * 100) / todaySummary.requiredDoses).coerceIn(0, 100)
        }

        // Naglowek: po lewej obecna passa, po prawej procent dnia (rekord tylko gdy scisle > passa)
        val streakPrefix = when {
            todaySummary.isFrozen -> "❄️"
            isNewYear -> "✨"
            isChristmas -> "🎄"
            isWinter -> "❄️"
            else -> "🔥"
        }
        views.setTextViewText(R.id.tv_streak, "$streakPrefix ${PolishDateLabels.formatDays(streak)}")
        views.setInt(
            R.id.tv_streak,
            "setBackgroundResource",
            resolveStreakBadgeBackgroundRes(activeTheme)
        )
        views.setTextColor(
            R.id.tv_streak,
            resolveStreakTextColor(activeTheme)
        )
        views.setTextColor(R.id.tv_header_status, palette.textPrimary)
        val density = context.resources.displayMetrics.density
        views.setInt(
            R.id.tv_header_status,
            "setBackgroundResource",
            if (isNewYear) R.drawable.bg_header_status_pill_new_year else 0
        )
        views.setViewPadding(
            R.id.tv_header_status,
            if (isNewYear) (7f * density).toInt() else 0,
            if (isNewYear) (2f * density).toInt() else 0,
            if (isNewYear) (7f * density).toInt() else 0,
            if (isNewYear) (2f * density).toInt() else 0
        )
        val rightHeaderStats = if (best > streak) {
            "🏆 ${best}d • ${dailyPct}%"
        } else {
            "${dailyPct}%"
        }
        views.setTextViewText(R.id.tv_header_stats, rightHeaderStats)
        views.setTextColor(
            R.id.tv_header_stats,
            when {
                isNewYear -> Color.parseColor("#F8FAFC")
                isChristmas -> Color.parseColor("#FEF3C7")
                else -> palette.textSecondary
            }
        )
        views.setInt(R.id.tv_header_stats, "setBackgroundResource", palette.headerStatPillBg)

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
        val isNewYearFinale = isNewYear && activeToday.isNotEmpty() && !todaySummary.isFrozen && (nextPending == null || todaySummary.isFull)
        val statusText = when {
            todaySummary.isFrozen -> "❄️ Passa zamrożona"
            activeToday.isEmpty() -> "Dzień wolny ✓"
            isNewYearFinale -> formatNewYearFullDayHeaderText(today)
            nextPending == null -> "Komplet na dziś ✓"
            else -> {
                val c = repo.getCount(nextPending.id, today)
                val nextResolved = repo.getNextResolvedReminder(nextPending, c, today)
                val isDueNow = repo.isDoseDueNow(nextPending, c, today, nowTime)
                formatUpcomingHeaderStatus(
                    item = nextPending,
                    currentCount = c,
                    nextResolved = nextResolved,
                    now = nowTime,
                    isDoseDueNow = isDueNow
                )
            }
        }
        views.setTextViewText(R.id.tv_header_status, statusText)
        views.setTextColor(
            R.id.tv_header_status,
            if (isNewYearFinale) Color.parseColor("#FDE68A") else palette.textPrimary
        )

        // Pasek dziennego postepu (z finalowym gradientem szmaragd-zloto przy 100% w Nowy Rok)
        views.setViewVisibility(R.id.pb_widget_daily, if (!isWinter && !isChristmas && !isNewYearFinale) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.pb_widget_daily_winter, if (isWinter) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.pb_widget_daily_christmas, if (isChristmas) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.pb_widget_daily_new_year_finale, if (isNewYearFinale) View.VISIBLE else View.GONE)
        val activePbId = when {
            isWinter -> R.id.pb_widget_daily_winter
            isChristmas -> R.id.pb_widget_daily_christmas
            isNewYearFinale -> R.id.pb_widget_daily_new_year_finale
            else -> R.id.pb_widget_daily
        }
        views.setProgressBar(activePbId, 100, dailyPct, false)

        // Responsywne dopasowanie rozmiaru ikon, czcionek i zawartosci kart
        val slotCount = activeToday.size
        val hasTwoRows = slotCount > 2
        val showSlotProgress = if (hasTwoRows) widgetHeightDp >= 245 else widgetHeightDp >= 165
        val showSlotMeta = if (hasTwoRows) widgetHeightDp >= 300 else widgetHeightDp >= 225

        // Poziom skali: 0 = ciasny 2x2, 1 = sredni 2x2, 2 = duzy (2 kafelki / wysoki), 3 = hero (1 kafelek)
        val autoLevel = when {
            slotCount <= 1 -> 3
            !hasTwoRows -> if (widgetWidthDp >= 285 || widgetHeightDp >= 150) 2 else 1
            widgetHeightDp >= 260 && widgetWidthDp >= 310 -> 2
            widgetHeightDp < 155 || widgetWidthDp < 245 -> 0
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
            2 -> if (isLargeBias || widgetHeightDp >= 195) 44f else 40f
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
            3 -> 5f
            2 -> 4f
            else -> 3.5f
        }

        if (activeToday.isEmpty()) {
            views.setViewVisibility(R.id.row_slots_top, View.GONE)
            views.setViewVisibility(R.id.row_slots_bottom, View.GONE)
            views.setViewVisibility(R.id.tv_day_off_banner, View.VISIBLE)
            views.setTextColor(R.id.tv_day_off_banner, palette.textSecondary)
        } else {
            views.setViewVisibility(R.id.tv_day_off_banner, View.GONE)
            views.setViewVisibility(R.id.row_slots_top, View.VISIBLE)
            views.setViewVisibility(
                R.id.row_slots_bottom,
                if (hasTwoRows) View.VISIBLE else View.GONE
            )

            val armedResetId = repo.getActivePendingResetSupplementId(today)

            FULL_SLOTS.forEachIndexed { idx, slot ->
                if (idx < activeToday.size) {
                    val item = activeToday[idx]
                    val count = repo.getCount(item.id, today)
                    val target = item.targetPerDay
                    val isDone = count >= target
                    val isPartial = count > 0 && !isDone
                    val isDue = repo.isDoseDueNow(item, count, today)
                    val accent = SupplementIcons.accentForIcon(item.icon, idx)
                    val slotPct = if (target <= 0) 100 else ((count * 100) / target).coerceIn(0, 100)

                    val displayName = item.displayWidgetName()
                    views.setViewVisibility(slot.cardId, View.VISIBLE)
                    views.setImageViewResource(slot.iconId, SupplementIcons.drawableForIcon(item.icon))
                    views.setTextViewText(slot.titleId, displayName)
                    views.setTextColor(slot.titleId, palette.textPrimary)

                    val showResetConfirm = isDone && armedResetId == item.id
                    val lowSummary = item.lowStockSummary()
                    val subtitle = when {
                        showResetConfirm -> "Stuknij znów (4 s)"
                        !showSlotMeta && lowSummary != null -> lowSummary
                        else -> item.getWidgetWorkingSubtitle(count, target)
                    }
                    views.setTextViewText(slot.hintId, subtitle)
                    views.setTextColor(
                        slot.hintId,
                        when {
                            showResetConfirm -> if (activeTheme == AppThemeMode.LIGHT) Color.parseColor("#9F1239") else Color.parseColor("#FECDD3")
                            !showSlotMeta && item.isLowStock() -> resolveLowStockTextColor(activeTheme)
                            else -> palette.textSecondary
                        }
                    )

                    val showDueGlow = !showResetConfirm && settings.visualDueHighlightEnabled && !isDone && isDue

                    val bgRes = if (showResetConfirm) {
                        if (activeTheme == AppThemeMode.LIGHT) R.drawable.bg_widget_card_confirm_reset_light else R.drawable.bg_widget_card_confirm_reset
                    } else {
                        resolveCardBackground(activeTheme, accent, isDone, isPartial, showDueGlow)
                    }
                    views.setInt(slot.cardId, "setBackgroundResource", bgRes)

                    val (badgeText, badgeColor) = resolveFullCardBadgeStyle(
                        mode = activeTheme,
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
                            if (activeTheme == AppThemeMode.LIGHT) R.drawable.bg_reset_confirm_pill_light else R.drawable.bg_reset_confirm_pill
                        )
                        views.setTextViewText(slot.dueTextId, "Cofnąć?")
                        views.setTextColor(
                            slot.dueTextId,
                            if (activeTheme == AppThemeMode.LIGHT) Color.parseColor("#BE123C") else Color.parseColor("#FFFFFF")
                        )
                    } else if (showDueGlow) {
                        views.setViewVisibility(slot.badgeId, View.GONE)
                        views.setViewVisibility(slot.duePillId, View.VISIBLE)
                        views.setViewVisibility(slot.dueDotId, View.VISIBLE)
                        views.setViewVisibility(slot.dueEdgeId, View.VISIBLE)
                        views.setInt(
                            slot.duePillId,
                            "setBackgroundResource",
                            if (activeTheme == AppThemeMode.LIGHT) R.drawable.bg_due_now_pill_light else R.drawable.bg_due_now_pill
                        )
                        views.setTextViewText(slot.dueTextId, "TERAZ")
                        views.setTextColor(
                            slot.dueTextId,
                            if (activeTheme == AppThemeMode.LIGHT) Color.parseColor("#FFFFFF") else Color.parseColor("#1C1003")
                        )
                    } else {
                        views.setViewVisibility(slot.badgeId, View.VISIBLE)
                        views.setViewVisibility(slot.duePillId, View.GONE)
                        views.setViewVisibility(slot.dueEdgeId, View.GONE)
                    }

                    // Inteligentne dopasowanie czcionki tytulu przy dluzszych nazwach obok kropek / pigulki TERAZ / Cofnac?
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
                            if (it.isLearned) "🧠 ~${it.formattedHabitTime()}" else "⏰ ${it.formattedHabitTime()}"
                        }
                        val lastTakenTime = repo.getLastDoseTimeLabel(item.id, today)
                        val metaText = when {
                            showResetConfirm -> "Ponowny klik wyzeruje do 0/$target"
                            lowSummary != null -> lowSummary
                            isDone && lastTakenTime != null && item.hasBundle() -> "✓ Zestaw (${item.bundledItems.size}) wzięty o $lastTakenTime"
                            isDone && lastTakenTime != null -> "✓ Wzięte o $lastTakenTime"
                            target > 1 && isPartial && nextTimeLabel != null -> "Pozostało ${target - count}× • $nextTimeLabel"
                            target > 1 && isPartial -> "Zatwierdź jeszcze ${target - count}× (wzięto $count/$target)"
                            item.hasBundle() && nextTimeLabel != null -> "📦 Zestaw (${item.bundledItems.size} skł.) • $nextTimeLabel"
                            item.hasBundle() -> if (isDone) "✓ Wszystkie (${item.bundledItems.size}) zaliczone" else "📦 Zestaw (${item.bundledItems.size} skł.) • 1 klik = wszystkie"
                            item.stockEnabled && nextTimeLabel != null -> "📦 ${item.stockRemaining} ${item.stockUnit} • $nextTimeLabel"
                            item.stockEnabled -> "📦 Zapas: ${item.stockRemaining}/${maxOf(item.stockCapacity, item.stockRemaining)} ${item.stockUnit}"
                            nextResolved != null && nextResolved.isLearned -> "🧠 Zwykle ok. ${nextResolved.formattedHabitTime()} (alert ${nextResolved.formattedTriggerTime()})"
                            nextResolved != null -> "⏰ Przypomnienie: ${nextResolved.formattedHabitTime()}"
                            else -> if (isDone) "✓ Dawka zapisana" else if (target > 1) "Wymaga ${target}× potwierdzenia" else "Dotknij, aby odhaczyć"
                        }
                        views.setViewVisibility(slot.metaId, View.VISIBLE)
                        views.setTextViewText(slot.metaId, metaText)
                        views.setTextColor(
                            slot.metaId,
                            if (item.isLowStock()) resolveLowStockTextColor(activeTheme) else palette.textMuted
                        )
                    } else {
                        views.setViewVisibility(slot.metaId, View.GONE)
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

        // Dolny panel szklany: Ostatnie 7 dni + opcjonalny przycisk odhaczania grupowego
        views.setInt(R.id.panel_last7, "setBackgroundResource", palette.innerPanelBg)
        views.setTextColor(R.id.tv_last7_title, palette.textSecondary)

        val nextGroup = if (settings.groupCheckInEnabled && activeToday.size > 2 && !todaySummary.isDayOff) {
            repo.getNextPendingTimeBlock(today)
        } else {
            null
        }

        val activeUndo = repo.getActiveWidgetUndoSnapshot(today)
        val waterOn = settings.waterTrackerEnabled
        if (waterOn) {
            val waterMl = repo.getWaterIntakeMl(today)
            val waterGoal = settings.waterDailyGoalMl.coerceAtLeast(1000)
            val waterReached = waterMl >= waterGoal
            val compactWater = nextGroup != null || activeUndo != null
            val waterLabel = when {
                waterReached -> "💧 ${formatCompactLiters(waterMl)} ✓"
                compactWater -> "💧 ${formatCompactLiters(waterMl)} +"
                else -> "💧 ${formatCompactLiters(waterMl)}/${formatCompactLiters(waterGoal)} +"
            }
            val waterBg = if (activeTheme == AppThemeMode.LIGHT) {
                if (waterReached) R.drawable.bg_widget_water_pill_done_light else R.drawable.bg_widget_water_pill_light
            } else {
                if (waterReached) R.drawable.bg_widget_water_pill_done else R.drawable.bg_widget_water_pill
            }
            val waterTextColor = if (activeTheme == AppThemeMode.LIGHT) {
                if (waterReached) Color.parseColor("#065F46") else Color.parseColor("#0369A1")
            } else {
                if (waterReached) Color.parseColor("#A7F3D0") else Color.parseColor("#BAE6FD")
            }
            views.setViewVisibility(R.id.btn_widget_water, View.VISIBLE)
            views.setTextViewText(R.id.btn_widget_water, waterLabel)
            views.setInt(R.id.btn_widget_water, "setBackgroundResource", waterBg)
            views.setTextColor(R.id.btn_widget_water, waterTextColor)

            val waterIntent = Intent(context, SupplementWidgetProvider::class.java).apply {
                action = ACTION_ADD_WATER
            }
            val waterPending = PendingIntent.getBroadcast(
                context,
                450,
                waterIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_widget_water, waterPending)
        } else {
            views.setViewVisibility(R.id.btn_widget_water, View.GONE)
        }

        if (activeUndo != null) {
            views.setTextViewText(R.id.tv_last7_title, activeUndo.shortTitle)
            views.setTextColor(
                R.id.tv_last7_title,
                if (activeTheme == AppThemeMode.LIGHT) Color.parseColor("#92400E") else Color.parseColor("#FDE68A")
            )
            views.setViewVisibility(R.id.tv_last7_summary, View.GONE)
            views.setViewVisibility(R.id.btn_widget_group_action, View.GONE)
            views.setViewVisibility(R.id.btn_widget_undo, View.VISIBLE)
            views.setTextViewText(R.id.btn_widget_undo, "↶ Cofnij")
            views.setInt(
                R.id.btn_widget_undo,
                "setBackgroundResource",
                if (activeTheme == AppThemeMode.LIGHT) R.drawable.bg_widget_undo_pill_light else R.drawable.bg_widget_undo_pill
            )
            views.setTextColor(
                R.id.btn_widget_undo,
                if (activeTheme == AppThemeMode.LIGHT) Color.parseColor("#92400E") else Color.parseColor("#FEF3C7")
            )
            val undoIntent = Intent(context, SupplementWidgetProvider::class.java).apply {
                action = ACTION_UNDO_LAST
            }
            val undoPending = PendingIntent.getBroadcast(
                context,
                460,
                undoIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_widget_undo, undoPending)
        } else if (nextGroup != null) {
            val titlePrefix = if (waterOn) "7 dni" else "Ostatnie 7 dni"
            views.setTextViewText(
                R.id.tv_last7_title,
                "$titlePrefix • ${todaySummary.completedDoses}/${todaySummary.requiredDoses}"
            )
            views.setViewVisibility(R.id.tv_last7_summary, View.GONE)
            views.setViewVisibility(R.id.btn_widget_undo, View.GONE)
            views.setViewVisibility(R.id.btn_widget_group_action, View.VISIBLE)
            views.setTextViewText(
                R.id.btn_widget_group_action,
                "✓ Zalicz ${nextGroup.block.shortLabel}"
            )
            views.setInt(
                R.id.btn_widget_group_action,
                "setBackgroundResource",
                if (activeTheme == AppThemeMode.LIGHT) R.drawable.bg_widget_group_pill_light else R.drawable.bg_widget_group_pill
            )
            views.setTextColor(
                R.id.btn_widget_group_action,
                if (activeTheme == AppThemeMode.LIGHT) Color.parseColor("#0369A1") else Color.parseColor("#E0F2FE")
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
                waterOn -> "${todaySummary.completedDoses}/${todaySummary.requiredDoses} ($dailyPct%)"
                else -> "Dziś: ${todaySummary.completedDoses}/${todaySummary.requiredDoses} ($dailyPct%)"
            }
            views.setTextViewText(R.id.tv_last7_summary, summaryLabel)
            views.setTextColor(
                R.id.tv_last7_summary,
                when {
                    isNewYearFinale -> Color.parseColor("#FDE68A")
                    dailyPct >= 100 -> Color.parseColor("#34D399")
                    else -> Color.parseColor("#38BDF8")
                }
            )
        }

        val last7 = repo.getLast7Days(today)
        val isLightWidget = activeTheme == AppThemeMode.LIGHT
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
                lightSurface = isLightWidget
            )
            views.setImageViewBitmap(DAY_DOT_IDS[index], ringBitmap)
            views.setOnClickPendingIntent(
                DAY_COL_IDS[index],
                buildOpenDayDetailsIntent(context, day.date, 500 + index)
            )
        }

        val openApp = buildOpenAppIntent(context, 103)
        views.setOnClickPendingIntent(R.id.widget_header, openApp)
        views.setOnClickPendingIntent(R.id.tv_last7_title, openApp)
        views.setOnClickPendingIntent(R.id.tv_last7_summary, openApp)

        appWidgetManager.updateAppWidget(appWidgetId, views)
    }

    fun updateCompactWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int
    ) {
        val repo = SupplementRepository(context)
        val settings = repo.getSettings()
        val today = LocalDate.now()
        val activeTheme = settings.effectiveThemeMode(today)
        val palette = resolvePalette(context, activeTheme)
        val views = RemoteViews(context.packageName, R.layout.widget_supplements_compact)

        val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
        val widgetWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 280)

        views.setImageViewResource(R.id.c_bg_layer, palette.widgetBgDrawable)
        views.setInt(R.id.c_bg_layer, "setImageAlpha", opacityToAlpha(settings.opacityPercent))

        val isWinter = activeTheme == AppThemeMode.WINTER
        val isNewYear = activeTheme == AppThemeMode.NEW_YEAR
        val isChristmas = activeTheme == AppThemeMode.CHRISTMAS
        val animOn = settings.festiveAnimationsEnabled
        views.setViewVisibility(R.id.pb_c_winter_snow, if (isWinter && animOn) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.pb_c_christmas_snow, if (isChristmas && animOn) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.c_iv_snow_cap, if (isWinter) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.c_iv_new_year_fg, if (isNewYear) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.c_iv_new_year_ambient, if (isNewYear) View.VISIBLE else View.GONE)
        val showCompactNyAvd = if (isNewYear && animOn) View.VISIBLE else View.GONE
        COMPACT_NY_AVD_IDS.forEach { avdId ->
            views.setViewVisibility(avdId, showCompactNyAvd)
        }
        views.setViewVisibility(R.id.c_iv_new_year_burst, View.GONE)
        views.setViewVisibility(R.id.pb_c_christmas_lights, if (isChristmas && animOn) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.c_iv_lights_static, if (isChristmas && !animOn) View.VISIBLE else View.GONE)

        val activeToday = repo.getWidgetSupplements(today)
        val todaySummary = repo.getDaySummary(today, today)
        val streak = repo.getCurrentStreak(today)
        val isCompactNewYearFinale = isNewYear && activeToday.isNotEmpty() && !todaySummary.isFrozen && todaySummary.isFull
        views.setViewVisibility(R.id.pb_c_widget_ny_finale, if (isCompactNewYearFinale) View.VISIBLE else View.GONE)

        val cStreakIcon = when {
            isNewYear -> "✨"
            isChristmas -> "🎄"
            isWinter -> "❄️"
            else -> "🔥"
        }
        views.setTextViewText(R.id.c_tv_streak, "$cStreakIcon ${PolishDateLabels.formatDays(streak)}")
        views.setInt(
            R.id.c_tv_streak,
            "setBackgroundResource",
            resolveStreakBadgeBackgroundRes(activeTheme)
        )
        views.setTextColor(
            R.id.c_tv_streak,
            resolveStreakTextColor(activeTheme)
        )
        views.setOnClickPendingIntent(R.id.c_tv_streak, buildOpenAppIntent(context, 104))

        if (activeToday.isEmpty()) {
            views.setViewVisibility(R.id.c_slots_row, View.GONE)
            views.setViewVisibility(R.id.c_tv_day_off, View.VISIBLE)
            views.setTextColor(R.id.c_tv_day_off, palette.textSecondary)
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
                        mode = activeTheme,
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

                    val slotBg = when {
                        showResetConfirm -> if (activeTheme == AppThemeMode.LIGHT) R.drawable.bg_widget_card_confirm_reset_light else R.drawable.bg_widget_card_confirm_reset
                        isDone -> when (activeTheme) {
                            AppThemeMode.LIGHT -> R.drawable.bg_card_done_light
                            AppThemeMode.WINTER -> R.drawable.bg_fluid_card_winter_done
                            AppThemeMode.CHRISTMAS -> R.drawable.bg_fluid_card_christmas_done
                            else -> R.drawable.bg_card_done
                        }
                        showDueGlow -> when (activeTheme) {
                            AppThemeMode.LIGHT -> R.drawable.bg_card_due_light
                            AppThemeMode.WINTER -> R.drawable.bg_fluid_card_winter_due
                            else -> R.drawable.bg_fluid_card_dark_due
                        }
                        isPartial -> when (activeTheme) {
                            AppThemeMode.LIGHT -> R.drawable.bg_card_partial_light
                            AppThemeMode.WINTER -> R.drawable.bg_fluid_card_winter_partial
                            AppThemeMode.CHRISTMAS -> R.drawable.bg_fluid_card_christmas_pending
                            else -> R.drawable.bg_card_partial
                        }
                        else -> palette.cardPendingBg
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

    private fun resolveCardBackground(
        mode: AppThemeMode,
        accent: AccentStyle,
        isDone: Boolean,
        isPartial: Boolean,
        isDue: Boolean
    ): Int {
        if (mode == AppThemeMode.LIGHT) {
            return when {
                isDone -> R.drawable.bg_card_done_light
                isDue -> R.drawable.bg_card_due_light
                isPartial -> R.drawable.bg_card_partial_light
                else -> R.drawable.bg_card_pending_light
            }
        }
        if (mode == AppThemeMode.MATERIAL_YOU) {
            return when {
                isDone -> R.drawable.bg_card_done
                isDue -> R.drawable.bg_fluid_card_dark_due
                isPartial -> R.drawable.bg_card_partial
                else -> R.drawable.bg_card_pending_dynamic
            }
        }
        if (mode == AppThemeMode.WINTER) {
            return when {
                isDone -> R.drawable.bg_fluid_card_winter_done
                isDue -> R.drawable.bg_fluid_card_winter_due
                isPartial -> R.drawable.bg_fluid_card_winter_partial
                else -> R.drawable.bg_fluid_card_winter_pending
            }
        }
        if (mode == AppThemeMode.CHRISTMAS) {
            return when {
                isDone -> R.drawable.bg_fluid_card_christmas_done
                isDue -> R.drawable.bg_fluid_card_dark_due
                else -> R.drawable.bg_fluid_card_christmas_pending
            }
        }
        return when {
            isDone -> R.drawable.bg_fluid_card_done
            isDue -> R.drawable.bg_fluid_card_dark_due
            isPartial -> R.drawable.bg_fluid_card_partial
            else -> when (accent) {
                AccentStyle.EMERALD -> R.drawable.bg_fluid_card_emerald
                AccentStyle.CYAN -> R.drawable.bg_fluid_card_cyan
                AccentStyle.AMBER -> R.drawable.bg_fluid_card_amber
                AccentStyle.VIOLET -> R.drawable.bg_fluid_card_violet
            }
        }
    }

    private fun buildOpenAppIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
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
        val intent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_DAY_DETAILS
            putExtra(EXTRA_OPEN_DAY_DATE, date.format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE))
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun opacityToAlpha(percent: Int): Int {
        return ((percent.coerceIn(20, 100) / 100.0) * 255.0).toInt().coerceIn(51, 255)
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
        val innerPanelBg: Int,
        val headerStatPillBg: Int,
        val cardPendingBg: Int,
        val dayEmptyBg: Int,
        val dayTodayBg: Int,
        val textPrimary: Int,
        val textSecondary: Int,
        val textMuted: Int
    )

    private fun resolvePalette(context: Context, mode: AppThemeMode): ThemePalette {
        return when (mode) {
            AppThemeMode.LIGHT -> ThemePalette(
                widgetBgDrawable = R.drawable.bg_widget_light,
                innerPanelBg = R.drawable.bg_widget_inner_panel_light,
                headerStatPillBg = R.drawable.bg_header_stat_pill_light,
                cardPendingBg = R.drawable.bg_card_pending_light,
                dayEmptyBg = R.drawable.bg_day_empty_light,
                dayTodayBg = R.drawable.bg_day_today_light,
                textPrimary = Color.parseColor("#0F172A"),
                textSecondary = Color.parseColor("#475569"),
                textMuted = Color.parseColor("#64748B")
            )
            AppThemeMode.MATERIAL_YOU -> ThemePalette(
                widgetBgDrawable = R.drawable.bg_widget_dynamic,
                innerPanelBg = R.drawable.bg_widget_inner_panel_dynamic,
                headerStatPillBg = R.drawable.bg_header_stat_pill,
                cardPendingBg = R.drawable.bg_card_pending_dynamic,
                dayEmptyBg = R.drawable.bg_day_empty_dynamic,
                dayTodayBg = R.drawable.bg_day_today_dynamic,
                textPrimary = ContextCompat.getColor(context, R.color.dynamic_text_primary),
                textSecondary = ContextCompat.getColor(context, R.color.dynamic_text_secondary),
                textMuted = ContextCompat.getColor(context, R.color.dynamic_text_secondary)
            )
            AppThemeMode.WINTER -> ThemePalette(
                widgetBgDrawable = R.drawable.bg_widget_winter,
                innerPanelBg = R.drawable.bg_widget_inner_panel_winter,
                headerStatPillBg = R.drawable.bg_header_stat_pill_winter,
                cardPendingBg = R.drawable.bg_fluid_card_winter_pending,
                dayEmptyBg = R.drawable.bg_day_empty,
                dayTodayBg = R.drawable.bg_day_today,
                textPrimary = Color.parseColor("#F8FAFC"),
                textSecondary = Color.parseColor("#CBD5E1"),
                textMuted = Color.parseColor("#94A3B8")
            )
            AppThemeMode.NEW_YEAR -> ThemePalette(
                widgetBgDrawable = R.drawable.bg_widget_new_year,
                innerPanelBg = R.drawable.bg_widget_inner_panel_new_year,
                headerStatPillBg = R.drawable.bg_header_stat_pill_new_year,
                cardPendingBg = R.drawable.bg_card_pending,
                dayEmptyBg = R.drawable.bg_day_empty,
                dayTodayBg = R.drawable.bg_day_today,
                textPrimary = Color.parseColor("#F8FAFC"),
                textSecondary = Color.parseColor("#CBD5E1"),
                textMuted = Color.parseColor("#94A3B8")
            )
            AppThemeMode.CHRISTMAS -> ThemePalette(
                widgetBgDrawable = R.drawable.bg_widget_christmas,
                innerPanelBg = R.drawable.bg_widget_inner_panel_christmas,
                headerStatPillBg = R.drawable.bg_header_stat_pill_christmas,
                cardPendingBg = R.drawable.bg_fluid_card_christmas_pending,
                dayEmptyBg = R.drawable.bg_day_empty,
                dayTodayBg = R.drawable.bg_day_today,
                textPrimary = Color.parseColor("#FEF3C7"),
                textSecondary = Color.parseColor("#FCD34D"),
                textMuted = Color.parseColor("#FDE68A")
            )
            AppThemeMode.DARK -> ThemePalette(
                widgetBgDrawable = R.drawable.bg_widget,
                innerPanelBg = R.drawable.bg_widget_inner_panel,
                headerStatPillBg = R.drawable.bg_header_stat_pill,
                cardPendingBg = R.drawable.bg_card_pending,
                dayEmptyBg = R.drawable.bg_day_empty,
                dayTodayBg = R.drawable.bg_day_today,
                textPrimary = Color.parseColor("#F8FAFC"),
                textSecondary = Color.parseColor("#94A3B8"),
                textMuted = Color.parseColor("#94A3B8")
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
