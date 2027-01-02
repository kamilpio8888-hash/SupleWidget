package pl.suplewidget.app

import android.content.ClipData
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.DragEvent
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.widget.AppCompatButton
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

internal class SettingsTabController(
    private val host: MainUiHost
) {
    private val activity get() = host.activity
    private val repo get() = host.repo

    var settingsVersionBadge: TextView? = null

    private fun showDialogSafely(dialog: android.app.Dialog) {
        if (activity.isFinishing || activity.isDestroyed) return
        try {
            dialog.show()
        } catch (_: Throwable) {
            AnchoredDialogMotion.dismissAnimated(dialog)
        }
    }

    fun render(tabSettingsContainer: LinearLayout) {
        val d = activity.resources.displayMetrics.density
        var currentSettings = repo.getSettings()
        val curVer = AppUpdateChecker.getCurrentVersionName(activity)

        tabSettingsContainer.removeAllViews()
        val root = tabSettingsContainer

        // Naglowek zakladki Ustawienia: tytul + klikalna plakietka wersji (bez uchwytu i bez przycisku X)
        val headerRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (14 * d).toInt() }
        }
        headerRow.addView(TextView(activity).apply {
            text = "Ustawienia"
            textSize = 21f
            applyDisplayHeading(bold = true)
            setTextColor(themedColor("#F8FAFC"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val settingsVerBadge = TextView(activity).apply {
            tag = AnchoredDialogMotion.anchorTag("settings_version_badge")
            textSize = 11f
            applyTabularNumbers(bold = true)
            setPadding((10 * d).toInt(), (4 * d).toInt(), (10 * d).toInt(), (4 * d).toInt())
            setOnClickListener {
                AppHaptics.perform(it, HapticEvent.SUBTLE_TICK)
                if (!BuildConfig.ENABLE_SELF_UPDATE) {
                    showAboutAppSheet(anchorView = it)
                } else {
                    val pending = host.latestAvailableUpdate
                    if (pending != null) {
                        host.showUpdateAvailableDialog(pending)
                    } else {
                        host.checkForUpdatesInteractive()
                    }
                }
            }
        }
        settingsVersionBadge = settingsVerBadge
        headerRow.addView(settingsVerBadge)
        root.addView(headerRow)
        host.refreshVersionBadge()

        lateinit var ivThemeIcon: ImageView
        lateinit var tvThemeValue: TextView
        lateinit var tvThemeBadge: TextView
        lateinit var tvScaleBadge: TextView
        lateinit var tvOpacityVal: TextView
        var seekOpacityRef: SeekBar? = null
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
                ColorStateList.valueOf(themedColor(themeAccentHex(activeTheme)))
            )
            tvThemeValue.text = currentSettings.formatThemeEntrySummary()
            tvThemeBadge.text = if (seasonalMode == SeasonalThemeMode.AUTO) "Auto sezonowy" else "Motyw ręczny"
            tvScaleBadge.text = currentSettings.widgetScaleMode.label
            val clampedOpacity = currentSettings.opacityPercent.coerceIn(0, 100)
            tvOpacityVal.text = "$clampedOpacity%"
            seekOpacityRef?.let { sb ->
                if (sb.progress != clampedOpacity) {
                    sb.progress = clampedOpacity
                }
            }

            if (BuildConfig.ENABLE_SELF_UPDATE) {
                val pending = host.latestAvailableUpdate
                if (pending != null) {
                    tvUpdateSub?.text = "Dostępna nowa wersja v${pending.versionName}"
                    tvUpdatePill?.text = "⬆ v${pending.versionName}"
                    tvUpdatePill?.setTextColor(themedColor("#E0F2FE"))
                    tvUpdatePill?.setThemedBackgroundResource(R.drawable.bg_version_badge_update)
                } else {
                    tvUpdateSub?.text = "Aplikacja jest aktualna"
                    tvUpdatePill?.text = "v$curVer ✓"
                    tvUpdatePill?.setTextColor(themedColor("#34D399"))
                    tvUpdatePill?.setThemedBackgroundResource(R.drawable.bg_version_badge)
                }
            }
        }

        val bentoRow1 = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            isBaselineAligned = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val cardTheme = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            minimumHeight = (126 * d).toInt()
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                marginEnd = (6 * d).toInt()
            }
            setThemedBackgroundResource(R.drawable.bg_obsidian_panel)
            setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
        }
        val themeIconWrap = FrameLayout(activity).apply {
            layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (36 * d).toInt())
            setThemedBackgroundResource(R.drawable.bg_obsidian_icon_circle)
        }
        ivThemeIcon = ImageView(activity).apply {
            layoutParams = FrameLayout.LayoutParams((19 * d).toInt(), (19 * d).toInt(), Gravity.CENTER)
            setImageResource(R.drawable.ic_ui_palette)
        }
        themeIconWrap.addView(ivThemeIcon)
        cardTheme.addView(themeIconWrap)
        cardTheme.addView(TextView(activity).apply {
            text = "Wygląd i motywy"
            textSize = 13f
            applyDisplayHeading(bold = true)
            setTextColor(themedColor("#F8FAFC"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * d).toInt() }
        })
        tvThemeValue = TextView(activity).apply {
            textSize = 11f
            applyDisplayHeading(bold = true)
            setTextColor(themedColor("#7DD3FC"))
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (2 * d).toInt() }
        }
        cardTheme.addView(tvThemeValue)
        tvThemeBadge = TextView(activity).apply {
            textSize = 10f
            setTextColor(themedColor("#94A3B8"))
            setThemedBackgroundResource(R.drawable.bg_pill_neutral)
            setPadding((7 * d).toInt(), (2 * d).toInt(), (7 * d).toInt(), (2 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (6 * d).toInt() }
        }
        cardTheme.addView(tvThemeBadge)
        cardTheme.tag = AnchoredDialogMotion.anchorTag("settings_theme")
        UiMotionHelper.attachSpringPress(cardTheme, pressedScale = UiMotionHelper.SPRING_SCALE_CARD)
        cardTheme.setOnClickListener {
            AppHaptics.perform(it, HapticEvent.SUBTLE_TICK)
            host.showThemePickerSheet(anchorView = it) { refreshBentoDashboard() }
        }
        bentoRow1.addView(cardTheme)

        val cardScale = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            minimumHeight = (126 * d).toInt()
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                marginStart = (6 * d).toInt()
            }
            setThemedBackgroundResource(R.drawable.bg_obsidian_panel)
            setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
        }
        cardScale.tag = AnchoredDialogMotion.anchorTag("settings_scale")
        UiMotionHelper.attachSpringPress(cardScale, pressedScale = UiMotionHelper.SPRING_SCALE_CARD)
        val scaleTop = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        scaleTop.addView(TextView(activity).apply {
            text = "Widget"
            textSize = 13.5f
            applyDisplayHeading(bold = true)
            setTextColor(themedColor("#F8FAFC"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        tvScaleBadge = TextView(activity).apply {
            textSize = 10.5f
            applyTabularNumbers(bold = true)
            setTextColor(themedColor("#34D399"))
            setThemedBackgroundResource(R.drawable.bg_version_badge)
            setPadding((8 * d).toInt(), (2 * d).toInt(), (8 * d).toInt(), (2 * d).toInt())
        }
        scaleTop.addView(tvScaleBadge)
        cardScale.addView(scaleTop)

        val miniGrid = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setThemedBackgroundResource(R.drawable.bg_segmented_track)
            setPadding((7 * d).toInt(), (6 * d).toInt(), (7 * d).toInt(), (6 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (44 * d).toInt()
            ).apply { topMargin = (10 * d).toInt() }
        }
        val mgTop = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        mgTop.addView(View(activity).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.35f).apply {
                marginEnd = (4 * d).toInt()
            }
            setThemedBackgroundResource(R.drawable.bg_segmented_active)
        })
        mgTop.addView(View(activity).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            setThemedBackgroundResource(R.drawable.bg_bento_icon_badge)
        })
        val mgBot = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                topMargin = (4 * d).toInt()
            }
        }
        repeat(3) { i ->
            mgBot.addView(View(activity).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    if (i > 0) marginStart = (4 * d).toInt()
                }
                setThemedBackgroundResource(R.drawable.bg_bento_icon_badge)
            })
        }
        miniGrid.addView(mgTop)
        miniGrid.addView(mgBot)
        cardScale.addView(miniGrid)

        cardScale.addView(TextView(activity).apply {
            text = "Styl, skala i pasek 4×2"
            textSize = 10.5f
            setTextColor(themedColor("#94A3B8"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * d).toInt() }
        })
        cardScale.setOnClickListener {
            AppHaptics.perform(it, HapticEvent.SUBTLE_TICK)
            host.showWidgetScaleSheet(anchorView = it) { refreshBentoDashboard() }
        }
        bentoRow1.addView(cardScale)
        root.addView(bentoRow1)

        val bentoRow2 = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (10 * d).toInt() }
        }

        val cardOpacity = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, (126 * d).toInt(), 1f).apply {
                marginEnd = (6 * d).toInt()
            }
            setThemedBackgroundResource(R.drawable.bg_obsidian_panel)
            setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (10 * d).toInt())
        }
        UiMotionHelper.attachSpringPress(cardOpacity, pressedScale = 0.96f)
        cardOpacity.addView(TextView(activity).apply {
            text = "Krycie tła"
            textSize = 13.5f
            applyDisplayHeading(bold = true)
            setTextColor(themedColor("#F8FAFC"))
        })
        tvOpacityVal = TextView(activity).apply {
            text = "${currentSettings.opacityPercent.coerceIn(0, 100)}%"
            textSize = 24f
            applyTabularNumbers(bold = true)
            setTextColor(themedColor("#F8FAFC"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (4 * d).toInt() }
        }
        cardOpacity.addView(tvOpacityVal)

        val seek = SeekBar(activity).apply {
            max = 100
            progress = currentSettings.opacityPercent.coerceIn(0, 100)
            SupleSheetUi.styleSeekBar(activity, this)
            setPadding((6 * d).toInt(), 0, (6 * d).toInt(), 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (26 * d).toInt()
            ).apply { topMargin = (4 * d).toInt() }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    tvOpacityVal.text = "${progress.coerceIn(0, 100)}%"
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    val pct = (seekBar?.progress ?: 85).coerceIn(0, 100)
                    currentSettings = repo.getSettings().copy(opacityPercent = pct)
                    repo.saveSettings(currentSettings)
                    AppHaptics.perform(activity, HapticEvent.SUBTLE_TICK)
                    WidgetUpdater.updateAll(activity)
                }
            })
        }
        seekOpacityRef = seek
        cardOpacity.addView(seek)
        cardOpacity.addView(TextView(activity).apply {
            text = "Przezroczystość 0–100%"
            textSize = 10f
            setTextColor(themedColor("#94A3B8"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        bentoRow2.addView(cardOpacity)

        val cardAddWidgetShortcut = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, (126 * d).toInt(), 1f).apply {
                marginStart = (6 * d).toInt()
            }
            setThemedBackgroundResource(R.drawable.bg_obsidian_panel)
            setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
        }
        cardAddWidgetShortcut.tag = AnchoredDialogMotion.anchorTag("settings_widgets")
        UiMotionHelper.attachSpringPress(cardAddWidgetShortcut, pressedScale = UiMotionHelper.SPRING_SCALE_CARD)
        val widgetIconWrap = FrameLayout(activity).apply {
            layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (36 * d).toInt())
            setThemedBackgroundResource(R.drawable.bg_obsidian_icon_circle)
            addView(ImageView(activity).apply {
                layoutParams = FrameLayout.LayoutParams((19 * d).toInt(), (19 * d).toInt(), Gravity.CENTER)
                setImageResource(R.drawable.ic_ui_widget)
                ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(themedColor("#818CF8")))
            })
        }
        cardAddWidgetShortcut.addView(widgetIconWrap)
        cardAddWidgetShortcut.addView(TextView(activity).apply {
            text = "Dodaj widget"
            textSize = 13.5f
            applyDisplayHeading(bold = true)
            setTextColor(themedColor("#F8FAFC"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * d).toInt() }
        })
        cardAddWidgetShortcut.addView(TextView(activity).apply {
            text = "4×2 i 4×1"
            textSize = 11.5f
            applyTabularNumbers(bold = true)
            setTextColor(themedColor("#34D399"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (2 * d).toInt() }
        })
        cardAddWidgetShortcut.addView(TextView(activity).apply {
            text = "Ekran główny"
            textSize = 10f
            setTextColor(themedColor("#94A3B8"))
            setThemedBackgroundResource(R.drawable.bg_pill_neutral)
            setPadding((7 * d).toInt(), (2 * d).toInt(), (7 * d).toInt(), (2 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (6 * d).toInt() }
        })
        cardAddWidgetShortcut.setOnClickListener {
            AppHaptics.perform(it, HapticEvent.SUBTLE_TICK)
            host.showPinWidgetsSheet(anchorView = it)
        }
        bentoRow2.addView(cardAddWidgetShortcut)
        root.addView(bentoRow2)

        val notifGroup = SupleSheetUi.createGroupCard(activity, "Powiadomienia i widoczność").apply {
            setThemedBackgroundResource(R.drawable.bg_obsidian_panel)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (14 * d).toInt() }
        }

        lateinit var divWaterGoal: View
        lateinit var rowWaterGoal: LinearLayout

        val (rowNotif, _) = SupleSheetUi.createToggleRow(
            context = activity,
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
            if (checked) host.ensureNotificationPermissionIfNeeded()
            AlarmScheduler.scheduleAll(activity)
            refreshBentoDashboard()
            host.refreshAll(rebuildSettingsTab = false)
        }
        notifGroup.addView(rowNotif)
        notifGroup.addView(SupleSheetUi.createDivider(activity))

        val (rowHighlightDue, _) = SupleSheetUi.createToggleRow(
            context = activity,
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
            AlarmScheduler.scheduleAll(activity)
            refreshBentoDashboard()
            host.refreshAll(rebuildSettingsTab = false)
        }
        notifGroup.addView(rowHighlightDue)
        notifGroup.addView(SupleSheetUi.createDivider(activity))

        val (rowShowWater, _) = SupleSheetUi.createToggleRow(
            context = activity,
            title = "Pokaż licznik wody",
            subtitle = "Karta wody w aplikacji oraz pigułka na widgecie",
            checked = currentSettings.waterTrackerEnabled,
            iconRes = R.drawable.ic_ui_water,
            iconTintHex = "#38BDF8"
        ) { checked ->
            currentSettings = repo.getSettings().copy(waterTrackerEnabled = checked)
            repo.saveSettings(currentSettings)
            UiMotionHelper.beginLayoutTransition(notifGroup)
            val waterGoalVis = if (checked) View.VISIBLE else View.GONE
            divWaterGoal.visibility = waterGoalVis
            rowWaterGoal.visibility = waterGoalVis
            host.refreshAll(rebuildSettingsTab = false)
        }
        notifGroup.addView(rowShowWater)
        notifGroup.addView(SupleSheetUi.createDivider(activity))

        val (rowWidgetGroupBtn, _) = SupleSheetUi.createToggleRow(
            context = activity,
            title = "Pokaż zbiorczy przycisk pory dnia na widgecie",
            subtitle = "Np. „✓ Zalicz Wieczór” (znika automatycznie przy maks. 2 kafelkach)",
            checked = currentSettings.groupCheckInEnabled,
            iconRes = R.drawable.ic_ui_sun,
            iconTintHex = "#FBBF24"
        ) { checked ->
            currentSettings = repo.getSettings().copy(groupCheckInEnabled = checked)
            repo.saveSettings(currentSettings)
            host.refreshAll(rebuildSettingsTab = false)
        }
        notifGroup.addView(rowWidgetGroupBtn)
        notifGroup.addView(SupleSheetUi.createDivider(activity))

        val (rowWeekly, _) = SupleSheetUi.createToggleRow(
            context = activity,
            title = "Niedzielny raport (19:00)",
            subtitle = "Spokojne podsumowanie z ostatnich 7 dni",
            checked = currentSettings.weeklySummaryEnabled,
            iconRes = R.drawable.ic_ui_chart,
            iconTintHex = "#34D399"
        ) { checked ->
            currentSettings = repo.getSettings().copy(weeklySummaryEnabled = checked)
            repo.saveSettings(currentSettings)
            if (checked) host.ensureNotificationPermissionIfNeeded()
            AlarmScheduler.scheduleAll(activity)
        }
        notifGroup.addView(rowWeekly)
        notifGroup.addView(SupleSheetUi.createDivider(activity))

        val (rowHaptics, _) = SupleSheetUi.createToggleRow(
            context = activity,
            title = "Wibracje (haptyka)",
            subtitle = "Delikatny impuls przy odhaczaniu dawek",
            checked = currentSettings.hapticsEnabled,
            iconRes = R.drawable.ic_ui_vibrate,
            iconTintHex = "#A78BFA",
            playHapticOnToggle = false
        ) { checked ->
            currentSettings = repo.getSettings().copy(hapticsEnabled = checked)
            repo.saveSettings(currentSettings)
            if (checked) AppHaptics.perform(activity, HapticEvent.SUBTLE_TICK)
        }
        notifGroup.addView(rowHaptics)

        val initialWaterGoalVis = if (currentSettings.waterTrackerEnabled) View.VISIBLE else View.GONE
        divWaterGoal = SupleSheetUi.createDivider(activity).apply {
            visibility = initialWaterGoalVis
        }
        rowWaterGoal = SupleSheetUi.createChevronRow(
            context = activity,
            title = "Cel nawodnienia",
            subtitle = "Cel: ${currentSettings.waterDailyGoalMl} ml • krok +${currentSettings.waterStepMl} ml",
            iconRes = R.drawable.ic_ui_water,
            iconTintHex = "#22D3EE"
        ) {
            AppHaptics.perform(rowWaterGoal, HapticEvent.SUBTLE_TICK)
            host.showWaterSettingsSheet(anchorView = rowWaterGoal) { host.renderSettingsTab() }
        }.apply {
            tag = AnchoredDialogMotion.anchorTag("settings_water_goal")
            visibility = initialWaterGoalVis
        }
        notifGroup.addView(divWaterGoal)
        notifGroup.addView(rowWaterGoal)
        notifGroup.addView(SupleSheetUi.createDivider(activity))

        val rowResetLearnedTimes = SupleSheetUi.createChevronRow(
            context = activity,
            title = "Resetuj wyuczone godziny przypomnień",
            subtitle = "Czyści wyuczone godziny — historia dni, passa i suplementy zostają",
            iconRes = R.drawable.ic_ui_cycle,
            iconTintHex = "#94A3B8"
        ) {
            showResetLearnedTimesSheet()
        }
        notifGroup.addView(rowResetLearnedTimes)
        root.addView(notifGroup)

        val sysGroup = SupleSheetUi.createGroupCard(activity, "System").apply {
            setThemedBackgroundResource(R.drawable.bg_obsidian_panel)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }

        var hasSysPrevRow = false
        if (BuildConfig.ENABLE_SELF_UPDATE) {
            val updRow = LinearLayout(activity).apply {
                tag = AnchoredDialogMotion.anchorTag("settings_update")
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = (48 * d).toInt()
                setPadding(0, (9 * d).toInt(), 0, (9 * d).toInt())
            }
            updRow.addView(SupleSheetUi.createIconBadge(activity, R.drawable.ic_ui_update, "#38BDF8"))
            val updCol = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = (8 * d).toInt()
                }
            }
            updCol.addView(TextView(activity).apply {
                text = "Aktualizacja"
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(themedColor("#F8FAFC"))
            })
            tvUpdateSub = TextView(activity).apply {
                textSize = 11f
                setTextColor(themedColor("#94A3B8"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (1 * d).toInt() }
            }
            updCol.addView(tvUpdateSub)
            updRow.addView(updCol)
            tvUpdatePill = TextView(activity).apply {
                textSize = 10.5f
                setTypeface(null, Typeface.BOLD)
                setPadding((8 * d).toInt(), (3 * d).toInt(), (8 * d).toInt(), (3 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (8 * d).toInt() }
            }
            updRow.addView(tvUpdatePill)
            updRow.addView(TextView(activity).apply {
                text = "›"
                textSize = 19f
                setTextColor(themedColor("#64748B"))
            })
            updRow.setOnClickListener {
                AppHaptics.perform(it, HapticEvent.SUBTLE_TICK)
                showAppUpdateSheet(anchorView = it) { refreshBentoDashboard() }
            }
            sysGroup.addView(updRow)
            hasSysPrevRow = true
        }

        if (hasSysPrevRow) {
            sysGroup.addView(SupleSheetUi.createDivider(activity))
        }

        // Wiersz Udostępnij z morfującym przyciskiem akcji („Wyślij → ● → ✓ Gotowe”)
        val shareRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = (48 * d).toInt()
            setPadding(0, (9 * d).toInt(), 0, (9 * d).toInt())
        }
        shareRow.addView(SupleSheetUi.createIconBadge(activity, R.drawable.ic_ui_share, "#34D399"))
        val shareCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = (10 * d).toInt()
            }
        }
        shareCol.addView(TextView(activity).apply {
            text = "Udostępnij aplikację"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(themedColor("#F8FAFC"))
        })
        shareCol.addView(TextView(activity).apply {
            text = "Wyślij link znajomym (Messenger, WhatsApp i inne)"
            textSize = 11f
            setTextColor(themedColor("#94A3B8"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (1 * d).toInt() }
        })
        shareRow.addView(shareCol)

        val btnShareMorph = AppCompatButton(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                (36 * d).toInt()
            )
            minWidth = (74 * d).toInt()
            minimumWidth = (74 * d).toInt()
            minHeight = (36 * d).toInt()
            minimumHeight = (36 * d).toInt()
            text = "Wyślij"
            textSize = 11.5f
            isAllCaps = false
            maxLines = 1
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
            includeFontPadding = false
            setTypeface(null, Typeface.BOLD)
            setPadding((12 * d).toInt(), 0, (12 * d).toInt(), 0)
            setTextColor(AppUiPalette.current.onSecondaryButton)
            setThemedBackgroundResource(R.drawable.bg_sheet_btn_secondary)
        }
        val triggerShareAction = {
            if (!MorphActionButtonHelper.isMorphing(btnShareMorph)) {
                AppHaptics.perform(activity, HapticEvent.SUBTLE_TICK)
                if (AppShareHelper.shareApp(activity)) {
                    MorphActionButtonHelper.triggerSuccess(btnShareMorph, doneLabel = "✓ Gotowe")
                }
            }
        }
        btnShareMorph.setOnClickListener { triggerShareAction() }
        shareRow.setOnClickListener { triggerShareAction() }
        shareRow.addView(btnShareMorph)
        sysGroup.addView(shareRow)

        sysGroup.addView(SupleSheetUi.createDivider(activity))
        lateinit var rowAbout: LinearLayout
        rowAbout = SupleSheetUi.createChevronRow(
            context = activity,
            title = "O aplikacji",
            subtitle = "Polityka prywatności, regulamin i licencje",
            iconRes = R.drawable.ic_ui_info,
            iconTintHex = "#94A3B8"
        ) {
            AppHaptics.perform(rowAbout, HapticEvent.SUBTLE_TICK)
            showAboutAppSheet(anchorView = rowAbout)
        }.apply {
            tag = AnchoredDialogMotion.anchorTag("settings_about")
        }
        sysGroup.addView(rowAbout)
        root.addView(sysGroup)

        refreshBentoDashboard()
    }

    // =========================================================================
    // PODUSTAWIENIA (BENTO / FROSTED GLASS BOTTOM SHEETS)
    // =========================================================================

    fun showReminderModeSheet(anchorView: View? = null, onChanged: () -> Unit) {
        val d = activity.resources.displayMetrics.density
        var currentSettings = repo.getSettings()
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (6 * d).toInt())
        }

        // Podglad efektu na zywo (OLED plynacy promien + pulsujace kolko TERAZ)
        val previewWrapper = FrameLayout(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (12 * d).toInt() }
        }
        val previewInner = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setThemedBackgroundResource(R.drawable.bg_fluid_card_cyan)
            setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        }
        previewInner.addView(ImageView(activity).apply {
            layoutParams = LinearLayout.LayoutParams((34 * d).toInt(), (34 * d).toInt()).apply {
                marginEnd = (10 * d).toInt()
            }
            setImageResource(R.drawable.ic_form_powder)
        })
        val prevTextCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        prevTextCol.addView(TextView(activity).apply {
            text = "Kreatyna"
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(themedColor("#F8FAFC"))
        })
        prevTextCol.addView(TextView(activity).apply {
            text = "Podgląd podświetlenia w porze dawki"
            textSize = 11f
            setTextColor(themedColor("#CBD5E1"))
        })
        previewInner.addView(prevTextCol)

        val previewPill = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setThemedBackgroundResource(R.drawable.bg_due_now_pill)
            setPadding((7 * d).toInt(), (3 * d).toInt(), (8 * d).toInt(), (3 * d).toInt())
        }
        previewPill.addView(ProgressBar(activity).apply {
            layoutParams = LinearLayout.LayoutParams((10 * d).toInt(), (10 * d).toInt()).apply {
                marginEnd = (4 * d).toInt()
            }
            isIndeterminate = true
            indeterminateDrawable = ContextCompat.getDrawable(activity, R.drawable.avd_due_pulse_dot)
            background = null
        })
        previewPill.addView(TextView(activity).apply {
            text = "TERAZ"
            textSize = 9.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(themedColor("#1C1003"))
        })
        previewInner.addView(previewPill)
        previewWrapper.addView(previewInner)

        val previewEdgeGlow = DueEdgeGlowView(activity).apply {
            cornerRadiusDp = activity.resources.getDimension(R.dimen.radius_card) / d
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        previewWrapper.addView(previewEdgeGlow)
        root.addView(previewWrapper)

        val optionCards = mutableMapOf<ReminderDeliveryMode, Pair<LinearLayout, TextView>>()
        lateinit var rowOnlyKnownRef: LinearLayout
        lateinit var swOnlyKnownRef: TactileToggleSwitch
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
                card.setThemedBackgroundResource(if (sel) R.drawable.bg_bento_card_accent else R.drawable.bg_bento_card)
                check.text = if (sel) "✓" else ""
                check.visibility = if (sel) View.VISIBLE else View.INVISIBLE
            }

            rowOnlyKnownRef.isEnabled = glowOn
            swOnlyKnownRef.isEnabled = glowOn
            rowOnlyKnownRef.alpha = if (glowOn) 1f else 0.45f

            tvDueTimingHint.text = when {
                !glowOn -> "Podświetlanie kafelków jest teraz wyłączone. Wybierz tryb z podświetleniem, aby włączyć płynący promień i pulsujące kółko „TERAZ”."
                currentSettings.visualDueOnlyKnownTimeEnabled -> "Kafelek zaświeci 15 min przed ręczną godziną przypomnienia lub po wyuczeniu nawyku (5 dni Pn–Pt / 3 dni So–Nd) — i zgaśnie od razu po odhaczeniu. Suplementy bez ustalonej godziny nie świecą „na ślepo”."
                else -> "Kafelek zaświeci 15 min przed znaną godziną, a gdy jej brak — orientacyjnie wg pory dnia (Rano 07:00, Po treningu 13:00, Wieczór 19:00; kolejne dawki w jednej porze są automatycznie rozsuwane)."
            }
        }

        ReminderDeliveryMode.entries.forEachIndexed { idx, mode ->
            val card = LinearLayout(activity).apply {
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
            val txtCol = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = (10 * d).toInt()
                }
            }
            txtCol.addView(TextView(activity).apply {
                text = mode.title
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(themedColor("#F8FAFC"))
            })
            txtCol.addView(TextView(activity).apply {
                text = mode.description
                textSize = 11f
                setTextColor(themedColor("#94A3B8"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (2 * d).toInt() }
            })
            card.addView(txtCol)

            val checkBadge = TextView(activity).apply {
                layoutParams = LinearLayout.LayoutParams((22 * d).toInt(), (22 * d).toInt())
                gravity = Gravity.CENTER
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(themedColor("#041614"))
                setThemedBackgroundResource(R.drawable.bg_day_full)
            }
            card.addView(checkBadge)

            card.setOnClickListener {
                currentSettings = repo.getSettings().copy(
                    notificationsEnabled = mode.pushEnabled,
                    visualDueHighlightEnabled = mode.glowEnabled
                )
                repo.saveSettings(currentSettings)
                if (mode.pushEnabled) host.ensureNotificationPermissionIfNeeded()
                AppHaptics.perform(it, HapticEvent.SUBTLE_TICK)
                AlarmScheduler.scheduleAll(activity)
                refreshModeCards()
                host.refreshAll()
                onChanged()
            }

            optionCards[mode] = Pair(card, checkBadge)
            root.addView(card)
        }

        val timingGroup = SupleSheetUi.createGroupCard(activity, "Kiedy kafelek zaczyna świecić?").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        val (rowOnlyKnown, swOnlyKnown) = SupleSheetUi.createToggleRow(
            context = activity,
            title = "Tylko przy znanej godzinie",
            subtitle = "Świeci po wpisaniu godziny lub wyuczeniu nawyku (bez domyślnych 07:00 / 13:00 / 19:00)",
            checked = currentSettings.visualDueOnlyKnownTimeEnabled,
            iconRes = R.drawable.ic_ui_clock,
            iconTintHex = "#38BDF8"
        ) { checked ->
            currentSettings = repo.getSettings().copy(visualDueOnlyKnownTimeEnabled = checked)
            repo.saveSettings(currentSettings)
            AlarmScheduler.scheduleAll(activity)
            refreshModeCards()
            host.refreshAll()
            onChanged()
        }
        rowOnlyKnownRef = rowOnlyKnown
        swOnlyKnownRef = swOnlyKnown
        timingGroup.addView(rowOnlyKnown)
        root.addView(timingGroup)

        tvDueTimingHint = TextView(activity).apply {
            textSize = 10.5f
            setTextColor(themedColor("#64748B"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (10 * d).toInt() }
        }
        root.addView(tvDueTimingHint)

        refreshModeCards()

        val dialog = SupleSheetUi.createAnchoredOrBottomSheet(
            context = activity,
            anchorView = anchorView,
            title = "Tryb przypomnień",
            subtitle = "Wybierz push, podświetlenie kafelka albo oba naraz",
            bodyView = root,
            actions = listOf(SheetAction("Gotowe", SheetActionStyle.PRIMARY)),
            titleIconRes = R.drawable.ic_ui_bell,
            titleIconTintHex = "#38BDF8"
        )
        showDialogSafely(dialog)
    }


    fun showWidgetScaleSheet(anchorView: View? = null, onChanged: () -> Unit) {
        val d = activity.resources.displayMetrics.density
        var currentSettings = repo.getSettings()
        val p = AppUiPalette.current
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (6 * d).toInt())
        }

        // 1. TŁO I STYL WIDGETÓW (4×2 ORAZ 4×1): Przezroczystość 0–100%, Bez ramki, Material You (API 31+)
        val styleGroup = SupleSheetUi.createGroupCard(activity, "Tło i styl (4×2 i 4×1)")

        val opacityHeader = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (2 * d).toInt() }
        }
        opacityHeader.addView(TextView(activity).apply {
            text = "Przezroczystość tła"
            textSize = 13.5f
            applyDisplayHeading(bold = true)
            setTextColor(p.textPrimary)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val tvSheetOpacityVal = TextView(activity).apply {
            text = "${currentSettings.opacityPercent.coerceIn(0, 100)}%"
            textSize = 13.5f
            applyTabularNumbers(bold = true)
            setTextColor(themedColor("#34D399"))
        }
        opacityHeader.addView(tvSheetOpacityVal)
        styleGroup.addView(opacityHeader)

        styleGroup.addView(TextView(activity).apply {
            text = "0% — całkowicie przezroczyste • 100% — pełne krycie"
            textSize = 11f
            setTextColor(p.textSecondary)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (1 * d).toInt() }
        })

        val sheetOpacitySeek = SeekBar(activity).apply {
            max = 100
            progress = currentSettings.opacityPercent.coerceIn(0, 100)
            SupleSheetUi.styleSeekBar(activity, this)
            setPadding((6 * d).toInt(), 0, (6 * d).toInt(), 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (30 * d).toInt()
            ).apply {
                topMargin = (6 * d).toInt()
                bottomMargin = (4 * d).toInt()
            }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val pct = progress.coerceIn(0, 100)
                    tvSheetOpacityVal.text = "$pct%"
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) {}

                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    val pct = (seekBar?.progress ?: 85).coerceIn(0, 100)
                    currentSettings = repo.getSettings().copy(opacityPercent = pct)
                    repo.saveSettings(currentSettings)
                    AppHaptics.perform(activity, HapticEvent.SUBTLE_TICK)
                    WidgetUpdater.updateAll(activity)
                    onChanged()
                }
            })
        }
        styleGroup.addView(sheetOpacitySeek)

        styleGroup.addView(SupleSheetUi.createDivider(activity))
        val (rowBorderless, _) = SupleSheetUi.createToggleRow(
            context = activity,
            title = "Bez ramki",
            subtitle = "Usuwa zewnętrzny obrys widgetu, dając czysty wygląd One UI",
            checked = currentSettings.widgetBorderless,
            iconRes = R.drawable.ic_ui_widget,
            iconTintHex = "#34D399"
        ) { checked ->
            currentSettings = repo.getSettings().copy(widgetBorderless = checked)
            repo.saveSettings(currentSettings)
            WidgetUpdater.updateAll(activity)
            onChanged()
        }
        styleGroup.addView(rowBorderless)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            styleGroup.addView(SupleSheetUi.createDivider(activity))
            val (rowDynamic, _) = SupleSheetUi.createToggleRow(
                context = activity,
                title = "Dopasuj do tapety (Material You)",
                subtitle = "Kolory Dynamic Color dopasowane do trybu jasnego i ciemnego",
                checked = currentSettings.isWidgetDynamicColorChecked(),
                iconRes = R.drawable.ic_ui_palette,
                iconTintHex = "#A78BFA"
            ) { checked ->
                val latest = repo.getSettings()
                currentSettings = if (checked) {
                    latest.copy(widgetDynamicColorsEnabled = true)
                } else {
                    latest.copy(
                        widgetDynamicColorsEnabled = false,
                        themeMode = if (latest.themeMode == AppThemeMode.MATERIAL_YOU) {
                            AppThemeMode.DARK
                        } else {
                            latest.themeMode
                        }
                    )
                }
                repo.saveSettings(currentSettings)
                WidgetUpdater.updateAll(activity)
                onChanged()
            }
            styleGroup.addView(rowDynamic)
        }
        root.addView(styleGroup)

        // 2. DOLNY PASEK WIDGETU 4×2 (3-stanowy wybór: Ostatnie 7 dni / Nawodnienie (+250 ml) / Ukryj)
        val bottomGroup = SupleSheetUi.createGroupCard(activity, "Dolny pasek widgetu 4×2").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        val bottomModeBadges = mutableMapOf<WidgetBottomBarMode, TextView>()
        val bottomModeRows = mutableMapOf<WidgetBottomBarMode, LinearLayout>()

        fun refreshBottomModeUi() {
            val active = currentSettings.widgetBottomBarMode
            bottomModeBadges.forEach { (mode, badge) ->
                val sel = mode == active
                badge.visibility = if (sel) View.VISIBLE else View.INVISIBLE
            }
            bottomModeRows.forEach { (mode, row) ->
                row.alpha = if (mode == active) 1.0f else 0.86f
            }
        }

        val stepMl = currentSettings.waterStepMl.coerceIn(50, 2000)
        val goalMl = currentSettings.waterDailyGoalMl.coerceIn(1000, 5000)
        val bottomModesSpec = listOf(
            Triple(
                WidgetBottomBarMode.LAST_7_DAYS,
                "Ostatnie 7 dni",
                "Wyśrodkowane dni tygodnia i kółka postępu • klik otwiera Historię"
            ) to Pair(R.drawable.ic_ui_chart, "#34D399"),
            Triple(
                WidgetBottomBarMode.HYDRATION,
                "Nawodnienie (+$stepMl ml)",
                "Stan wody (cel $goalMl ml), pasek postępu i przycisk +$stepMl ml"
            ) to Pair(R.drawable.ic_ui_water, "#38BDF8"),
            Triple(
                WidgetBottomBarMode.HIDDEN,
                "Ukryj (tryb kompaktowy)",
                "Całkowicie chowa dolny pasek, dając pełną wysokość kafelkom"
            ) to Pair(R.drawable.ic_ui_widget, "#94A3B8")
        )

        bottomModesSpec.forEachIndexed { idx, (meta, iconSpec) ->
            val (mode, titleText, subText) = meta
            if (idx > 0) {
                bottomGroup.addView(SupleSheetUi.createDivider(activity))
            }
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = (50 * d).toInt()
                setPadding(0, (8 * d).toInt(), 0, (8 * d).toInt())
            }
            row.addView(SupleSheetUi.createIconBadge(activity, iconSpec.first, iconSpec.second))
            val textCol = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = (10 * d).toInt()
                }
            }
            textCol.addView(TextView(activity).apply {
                text = titleText
                textSize = 13.5f
                applyDisplayHeading(bold = true)
                setTextColor(p.textPrimary)
            })
            textCol.addView(TextView(activity).apply {
                text = subText
                textSize = 11f
                setTextColor(p.textSecondary)
                breakStrategy = android.text.Layout.BREAK_STRATEGY_SIMPLE
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (1 * d).toInt() }
            })
            row.addView(textCol)

            val checkBadge = TextView(activity).apply {
                layoutParams = LinearLayout.LayoutParams((22 * d).toInt(), (22 * d).toInt())
                gravity = Gravity.CENTER
                text = "✓"
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(p.onPrimaryButton)
                setThemedBackgroundResource(R.drawable.bg_day_full)
            }
            bottomModeBadges[mode] = checkBadge
            bottomModeRows[mode] = row
            row.addView(checkBadge)

            row.setOnClickListener {
                currentSettings = repo.getSettings().copy(widgetBottomBarMode = mode)
                repo.saveSettings(currentSettings)
                AppHaptics.perform(it, HapticEvent.SUBTLE_TICK)
                refreshBottomModeUi()
                WidgetUpdater.updateAll(activity)
                onChanged()
            }
            bottomGroup.addView(row)
        }
        root.addView(bottomGroup)

        // 3. SKALA KAFELKÓW WIDGETU (4×2 I 4×1)
        val scaleGroup = SupleSheetUi.createGroupCard(activity, "Skala kafelków (4×2 i 4×1)").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }

        val segTrack = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            setThemedBackgroundResource(R.drawable.bg_segmented_track)
            setPadding((4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt())
        }
        val scaleBtns = mutableMapOf<WidgetScaleMode, AppCompatButton>()
        lateinit var tvScaleInfo: TextView

        fun refreshScaleUi() {
            scaleBtns.forEach { (smode, btn) ->
                val sel = currentSettings.widgetScaleMode == smode
                if (sel) {
                    btn.setThemedBackgroundResource(R.drawable.bg_segmented_active)
                    btn.setTextColor(p.onPrimaryButton)
                } else {
                    btn.setBackgroundColor(Color.TRANSPARENT)
                    btn.setTextColor(themedColor("#94A3B8"))
                }
            }
            tvScaleInfo.text = when (currentSettings.widgetScaleMode) {
                WidgetScaleMode.AUTO -> "Polecane: ikony i nazwy same powiększają się przy 1–2 suplementach i dopasowują przy 3–4 kafelkach."
                WidgetScaleMode.MEDIUM -> "Kompaktowy, równy rozmiar — dobry przy mniejszej siatce ekranu i dłuższych nazwach."
                WidgetScaleMode.LARGE -> "Maksymalna czytelność — wyraźnie większe ikony i nazwy na każdym widgecie."
            }
        }

        WidgetScaleMode.entries.forEach { smode ->
            val btn = AppCompatButton(activity).apply {
                layoutParams = LinearLayout.LayoutParams(0, (40 * d).toInt(), 1f)
                text = smode.label
                textSize = 13f
                isAllCaps = false
                setTypeface(null, Typeface.BOLD)
                setOnClickListener {
                    currentSettings = repo.getSettings().copy(widgetScaleMode = smode)
                    repo.saveSettings(currentSettings)
                    AppHaptics.perform(it, HapticEvent.SUBTLE_TICK)
                    refreshScaleUi()
                    WidgetUpdater.updateAll(activity)
                    onChanged()
                }
            }
            scaleBtns[smode] = btn
            segTrack.addView(btn)
        }
        scaleGroup.addView(segTrack)

        tvScaleInfo = TextView(activity).apply {
            textSize = 11.5f
            setLineSpacing(2 * d, 1.0f)
            setTextColor(p.textSecondary)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * d).toInt() }
        }
        scaleGroup.addView(tvScaleInfo)
        root.addView(scaleGroup)

        refreshBottomModeUi()
        refreshScaleUi()

        val dialog = SupleSheetUi.createAnchoredOrBottomSheet(
            context = activity,
            anchorView = anchorView,
            title = "Wygląd i skala widgetu",
            subtitle = "Styl, przezroczystość, skala i dolny pasek 4×2 / 4×1",
            bodyView = root,
            actions = listOf(SheetAction("Gotowe", SheetActionStyle.PRIMARY)),
            titleIconRes = R.drawable.ic_ui_scale,
            titleIconTintHex = "#34D399"
        )
        showDialogSafely(dialog)
    }


    fun showBackupSheet(anchorView: View? = null) {
        val d = activity.resources.displayMetrics.density
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (6 * d).toInt())
        }

        val infoCard = SupleSheetUi.createGroupCard(activity, "Przenoszenie danych")
        infoCard.addView(TextView(activity).apply {
            text = "Twoje dane są zapisane lokalnie na tym telefonie. Przed zmianą telefonu lub odinstalowaniem wyeksportuj plik JSON — przywrócisz nim suplementy, całą historię, passę i ustawienia."
            textSize = 12f
            setLineSpacing(2 * d, 1.0f)
            setTextColor(themedColor("#CBD5E1"))
        })
        root.addView(infoCard)

        var dialogRef: android.app.Dialog? = null
        val actGroup = SupleSheetUi.createGroupCard(activity, "Akcje").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }

        // Eksport kopii z morfującym przyciskiem potwierdzenia („Zapisz → ● → ✓ Gotowe”)
        val exportRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = (48 * d).toInt()
            setPadding(0, (9 * d).toInt(), 0, (9 * d).toInt())
        }
        exportRow.addView(SupleSheetUi.createIconBadge(activity, R.drawable.ic_ui_export, "#34D399"))
        val expCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = (10 * d).toInt()
            }
        }
        expCol.addView(TextView(activity).apply {
            text = "Eksportuj kopię"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(themedColor("#F8FAFC"))
        })
        expCol.addView(TextView(activity).apply {
            text = "Zapisz plik JSON w pamięci telefonu lub na Dysku"
            textSize = 11f
            setTextColor(themedColor("#94A3B8"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (1 * d).toInt() }
        })
        exportRow.addView(expCol)

        val btnExportMorph = AppCompatButton(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                (36 * d).toInt()
            )
            minWidth = (78 * d).toInt()
            minimumWidth = (78 * d).toInt()
            minHeight = (36 * d).toInt()
            minimumHeight = (36 * d).toInt()
            text = "Zapisz"
            textSize = 11.5f
            isAllCaps = false
            maxLines = 1
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
            includeFontPadding = false
            setTypeface(null, Typeface.BOLD)
            setPadding((12 * d).toInt(), 0, (12 * d).toInt(), 0)
            setTextColor(AppUiPalette.current.onPrimaryButton)
            setThemedBackgroundResource(R.drawable.bg_sheet_btn_primary)
        }
        val triggerExport = {
            if (!MorphActionButtonHelper.isMorphing(btnExportMorph)) {
                AppHaptics.perform(activity, HapticEvent.SUBTLE_TICK)
                host.launchExportBackup("SupleWidget-kopia-${LocalDate.now()}.json") {
                    AppHaptics.perform(activity, HapticEvent.DOSE_CHECK)
                    MorphActionButtonHelper.triggerSuccess(btnExportMorph, doneLabel = "✓ Gotowe")
                }
            }
        }
        btnExportMorph.setOnClickListener { triggerExport() }
        exportRow.setOnClickListener { triggerExport() }
        exportRow.addView(btnExportMorph)
        actGroup.addView(exportRow)

        actGroup.addView(SupleSheetUi.createDivider(activity))
        actGroup.addView(
            SupleSheetUi.createChevronRow(
                context = activity,
                title = "Importuj kopię",
                subtitle = "Przywróć zapisane suplementy, historię i ustawienia",
                iconRes = R.drawable.ic_ui_import,
                iconTintHex = "#38BDF8"
            ) {
                AnchoredDialogMotion.dismissAnimated(dialogRef)
                host.launchImportBackup()
            }
        )
        root.addView(actGroup)

        val dialog = SupleSheetUi.createAnchoredOrBottomSheet(
            context = activity,
            anchorView = anchorView,
            title = "Kopia zapasowa",
            subtitle = "Eksport i import lokalnego pliku kopii",
            bodyView = root,
            actions = listOf(SheetAction("Zamknij", SheetActionStyle.SECONDARY)),
            titleIconRes = R.drawable.ic_ui_backup,
            titleIconTintHex = "#38BDF8"
        )
        dialogRef = dialog
        showDialogSafely(dialog)
    }

    fun showAppUpdateSheet(anchorView: View? = null, onChanged: () -> Unit) {
        if (!BuildConfig.ENABLE_SELF_UPDATE) {
            showAboutAppSheet(anchorView = anchorView)
            return
        }
        val d = activity.resources.displayMetrics.density
        val curVer = AppUpdateChecker.getCurrentVersionName(activity)
        val pending = host.latestAvailableUpdate

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (6 * d).toInt())
        }

        val heroCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setThemedBackgroundResource(if (pending != null) R.drawable.bg_bento_card_accent else R.drawable.bg_bento_card)
            setPadding((16 * d).toInt(), (14 * d).toInt(), (16 * d).toInt(), (14 * d).toInt())
        }
        heroCard.addView(TextView(activity).apply {
            text = if (pending != null) "⬆ Dostępna wersja v${pending.versionName}" else "✓ SupleWidget v$curVer"
            textSize = 15.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(themedColor("#F8FAFC"))
        })
        heroCard.addView(TextView(activity).apply {
            text = "Aplikacja sprawdza nowe wydania w GitHub Releases i pozwala pobrać aktualizację w przeglądarce bez utraty danych."
            textSize = 12f
            setTextColor(themedColor("#CBD5E1"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (4 * d).toInt() }
        })
        root.addView(heroCard)

        val optGroup = SupleSheetUi.createGroupCard(activity, "Opcje").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        optGroup.addView(
            SupleSheetUi.createChevronRow(
                context = activity,
                title = "Otwórz GitHub Releases",
                subtitle = "Lista wszystkich wydań i zmian",
                iconRes = R.drawable.ic_ui_globe,
                iconTintHex = "#38BDF8"
            ) {
                host.openExternalUrl(AppUpdateChecker.RELEASES_URL)
            }
        )
        root.addView(optGroup)

        val primaryLabel = if (pending != null) "Pobierz APK" else "Sprawdź teraz"
        val dialog = SupleSheetUi.createAnchoredOrBottomSheet(
            context = activity,
            anchorView = anchorView,
            title = "Aktualizacja",
            subtitle = "GitHub Releases • wersja v$curVer",
            bodyView = root,
            actions = listOf(
                SheetAction(primaryLabel, SheetActionStyle.PRIMARY) {
                    if (pending != null) {
                        host.showUpdateAvailableDialog(pending)
                    } else {
                        host.checkForUpdatesInteractive()
                    }
                    onChanged()
                },
                SheetAction("Zamknij", SheetActionStyle.SECONDARY)
            ),
            titleIconRes = R.drawable.ic_ui_update,
            titleIconTintHex = "#38BDF8"
        )
        showDialogSafely(dialog)
    }


    fun showAboutAppSheet(anchorView: View? = null) {
        val d = activity.resources.displayMetrics.density
        val curVer = AppUpdateChecker.getCurrentVersionName(activity)
        val buildCode = BuildConfig.VERSION_CODE

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (6 * d).toInt())
        }

        val heroCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setThemedBackgroundResource(R.drawable.bg_bento_card)
            setPadding((15 * d).toInt(), (13 * d).toInt(), (15 * d).toInt(), (13 * d).toInt())
        }
        heroCard.addView(TextView(activity).apply {
            text = "SupleWidget v$curVer (build $buildCode)"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(themedColor("#F8FAFC"))
        })
        heroCard.addView(TextView(activity).apply {
            text = "Darmowy, prywatny tracker suplementacji z widgetami 4×2 i 4×1. Bez konta, bez reklam — Twoje dane pozostają wyłącznie na urządzeniu."
            textSize = 12f
            setLineSpacing(2 * d, 1.0f)
            setTextColor(themedColor("#CBD5E1"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (5 * d).toInt() }
        })
        root.addView(heroCard)

        val disclaimerCard = SupleSheetUi.createGroupCard(activity, "Zastrzeżenie informacyjne").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        disclaimerCard.addView(TextView(activity).apply {
            text = "Aplikacja ma charakter wyłącznie informacyjny i organizacyjny — nie stanowi porady medycznej ani dietetycznej."
            textSize = 12f
            setLineSpacing(2 * d, 1.0f)
            setTextColor(themedColor("#E2E8F0"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (4 * d).toInt() }
        })
        root.addView(disclaimerCard)

        val legalGroup = SupleSheetUi.createGroupCard(activity, "Dokumenty prawne").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        legalGroup.addView(
            SupleSheetUi.createChevronRow(
                context = activity,
                title = "Polityka prywatności",
                subtitle = "kamilpio8888-hash.github.io/SupleWidget/privacy.html",
                iconRes = R.drawable.ic_ui_shield,
                iconTintHex = "#34D399"
            ) {
                host.openExternalUrl(MainActivity.PRIVACY_POLICY_URL)
            }
        )
        legalGroup.addView(SupleSheetUi.createDivider(activity))
        legalGroup.addView(
            SupleSheetUi.createChevronRow(
                context = activity,
                title = "Regulamin",
                subtitle = "kamilpio8888-hash.github.io/SupleWidget/terms.html",
                iconRes = R.drawable.ic_ui_document,
                iconTintHex = "#94A3B8"
            ) {
                host.openExternalUrl(MainActivity.TERMS_URL)
            }
        )
        root.addView(legalGroup)

        val licensesGroup = SupleSheetUi.createGroupCard(activity, "Licencje Open Source").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        licensesGroup.addView(TextView(activity).apply {
            text = "• ZXing Android Embedded (skaner kodów kreskowych) — Apache License 2.0\n" +
                "• AndroidX Core / AppCompat & Material Components — Apache License 2.0\n" +
                "• Kotlin Standard Library — Apache License 2.0"
            textSize = 11.5f
            setLineSpacing(3 * d, 1.0f)
            setTextColor(themedColor("#94A3B8"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (4 * d).toInt() }
        })
        root.addView(licensesGroup)

        val dialog = SupleSheetUi.createAnchoredOrBottomSheet(
            context = activity,
            anchorView = anchorView,
            title = "O aplikacji",
            badgeText = "v$curVer",
            subtitle = "Informacje, prywatność i licencje",
            bodyView = root,
            actions = listOf(SheetAction("Zamknij", SheetActionStyle.PRIMARY)),
            titleIconRes = R.drawable.ic_ui_info,
            titleIconTintHex = "#94A3B8"
        )
        showDialogSafely(dialog)
    }

    // =========================================================================
    // NARZEDZIA (ANALIZA EFSA / INTERAKCJI + CYKLOWANIE + RAPORTY)
    // =========================================================================


    fun showConfirmImportBackupSheet(content: String) {
        val d = activity.resources.displayMetrics.density
        val body = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, (4 * d).toInt(), 0, (6 * d).toInt())
        }
        body.addView(TextView(activity).apply {
            text = "Import pliku kopii zapasowej nadpisze obecne suplementy, historię dawek, passę oraz ustawienia na tym urządzeniu.\n\nCzy chcesz kontynuować?"
            textSize = 13.5f
            setTextColor(themedColor("#CBD5E1"))
            setLineSpacing(0f, 1.25f)
        })

        SupleSheetUi.createSheet(
            context = activity,
            title = "Przywrócić kopię zapasową?",
            subtitle = "Obecne dane zostaną zastąpione danymi z pliku",
            bodyView = body,
            actions = listOf(
                SheetAction("Importuj", SheetActionStyle.DANGER) {
                    if (repo.importFromJson(content)) {
                        HapticHelper.triggerClick(activity)
                        AlarmScheduler.scheduleAll(activity)
                        host.refreshAll()
                        Toast.makeText(activity, "Przywrócono dane z kopii zapasowej ✓", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(activity, "Nieprawidłowy plik kopii zapasowej", Toast.LENGTH_LONG).show()
                    }
                },
                SheetAction("Anuluj", SheetActionStyle.SECONDARY)
            )
        ).show()
    }

    fun showResetLearnedTimesSheet() {
        val d = activity.resources.displayMetrics.density
        val body = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, (4 * d).toInt(), 0, (6 * d).toInt())
        }
        body.addView(TextView(activity).apply {
            text = "Wyczyści wyłącznie zapamiętane godziny adaptacyjne (~HH:MM) dla wszystkich suplementów i dawek.\n\nTwoje suplementy, historia zaliczonych dni, seria (passa) i ręczne przypomnienia pozostaną nietknięte."
            textSize = 13.5f
            setTextColor(themedColor("#CBD5E1"))
            setLineSpacing(0f, 1.25f)
        })

        SupleSheetUi.createSheet(
            context = activity,
            title = "Resetować wyuczone godziny?",
            subtitle = "Aplikacja zacznie uczyć się typowych godzin od nowa",
            bodyView = body,
            actions = listOf(
                SheetAction("Resetuj godziny", SheetActionStyle.DANGER) {
                    repo.clearAllLearnedTimes()
                    HapticHelper.triggerClick(activity)
                    AlarmScheduler.scheduleAll(activity)
                    host.refreshAll()
                    WidgetUpdater.updateAll(activity)
                    Toast.makeText(activity, "Wyuczone godziny przypomnień zostały wyczyszczone", Toast.LENGTH_SHORT).show()
                },
                SheetAction("Anuluj", SheetActionStyle.SECONDARY)
            )
        ).show()
    }


}
