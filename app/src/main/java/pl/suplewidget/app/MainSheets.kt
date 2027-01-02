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
import com.google.android.material.bottomsheet.BottomSheetDialog
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

internal class MainSheets(
    private val host: MainUiHost
) {
    private val activity get() = host.activity
    private val repo get() = host.repo

    private fun showDialogSafely(dialog: android.app.Dialog) {
        if (activity.isFinishing || activity.isDestroyed) return
        try {
            dialog.show()
        } catch (_: Throwable) {
            AnchoredDialogMotion.dismissAnimated(dialog)
        }
    }

    fun showUpdateAvailableDialog(info: ReleaseUpdateInfo) {
        if (!BuildConfig.ENABLE_SELF_UPDATE) return
        val currentVer = AppUpdateChecker.getCurrentVersionName(activity)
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
            context = activity,
            title = "⬆ Nowa wersja SupleWidget",
            subtitle = sub,
            message = notes,
            actions = listOf(
                SheetAction("Pobierz APK", SheetActionStyle.PRIMARY) {
                    host.openExternalUrl(AppUpdateChecker.resolveDownloadUrl(info))
                },
                SheetAction("Strona wydania", SheetActionStyle.SECONDARY) {
                    host.openExternalUrl(AppUpdateChecker.resolveReleasePageUrl(info))
                },
                SheetAction("Później", SheetActionStyle.SECONDARY)
            )
        )
    }

    // =========================================================================
    // ZAMROZENIE PASSY (STREAK FREEZE & TRYB WYJAZDU)
    // =========================================================================

    fun showStreakFreezeDialog() {
        val d = activity.resources.displayMetrics.density
        val today = LocalDate.now()
        val yesterday = today.minusDays(1)
        val remaining = repo.getRemainingFreezesThisMonth(today)
        val todayFrozen = repo.isExplicitlyFrozen(today)
        val yesterdaySummary = repo.getDaySummary(yesterday, today)
        val yesterdayFrozen = repo.isExplicitlyFrozen(yesterday)
        val travelMode = repo.isTravelModeEnabled()

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (6 * d).toInt())
        }

        val heroCard = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setThemedBackgroundResource(R.drawable.bg_bento_card_accent)
            setPadding((16 * d).toInt(), (14 * d).toInt(), (16 * d).toInt(), (14 * d).toInt())
        }
        heroCard.addView(
            SupleSheetUi.createIconBadge(activity, R.drawable.ic_ui_snowflake, "#7DD3FC", sizeDp = 42)
        )
        val heroCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        heroCol.addView(TextView(activity).apply {
            text = "Dostępne zamrożenia: $remaining / ${SupplementRepository.MAX_MONTHLY_FREEZES}"
            textSize = 14.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(themedColor("#F8FAFC"))
        })
        heroCol.addView(TextView(activity).apply {
            text = "Zamrożony dzień chroni Twoją passę i nie obniża miesięcznej regularności."
            textSize = 11.5f
            setTextColor(themedColor("#BAE6FD"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (2 * d).toInt() }
        })
        heroCard.addView(heroCol)
        root.addView(heroCard)

        var dialogRef: BottomSheetDialog? = null

        val btnFreezeToday = AppCompatButton(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (44 * d).toInt()
            ).apply { topMargin = (12 * d).toInt() }
            text = if (todayFrozen) "Odmroź dzisiejszy dzień (zwróci zamrożenie)" else "Zamroź dzisiaj ($remaining dostępne)"
            textSize = 12.5f
            isAllCaps = false
            setTypeface(null, Typeface.BOLD)
            setTextColor(themedColor("#F8FAFC"))
            setThemedBackgroundResource(if (todayFrozen) R.drawable.bg_btn_freeze_active else R.drawable.bg_btn_freeze)
            isEnabled = todayFrozen || remaining > 0
            alpha = if (isEnabled) 1f else 0.45f
            setOnClickListener {
                val nowFrozen = repo.toggleFreezeForDate(today)
                HapticHelper.triggerClick(activity)
                host.refreshAll()
                dialogRef?.dismiss()
                Toast.makeText(
                    activity,
                    if (nowFrozen) "Dzisiejszy dzień zamrożony — passa bezpieczna!" else "Odmrożono dzisiejszy dzień",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
        root.addView(btnFreezeToday)

        if (!yesterdaySummary.isFull && !yesterdaySummary.isDayOff) {
            val btnFreezeYesterday = AppCompatButton(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (42 * d).toInt()
                ).apply { topMargin = (8 * d).toInt() }
                text = if (yesterdayFrozen) "Odmroź wczorajszy dzień" else "Uratuj passę — zamroź wczoraj"
                textSize = 12.5f
                isAllCaps = false
                setTypeface(null, Typeface.BOLD)
                setTextColor(themedColor("#E0F2FE"))
                setThemedBackgroundResource(R.drawable.bg_sheet_btn_secondary)
                isEnabled = yesterdayFrozen || remaining > 0
                alpha = if (isEnabled) 1f else 0.45f
                setOnClickListener {
                    val nowFrozen = repo.toggleFreezeForDate(yesterday)
                    HapticHelper.triggerClick(activity)
                    host.refreshAll()
                    dialogRef?.dismiss()
                    Toast.makeText(
                        activity,
                        if (nowFrozen) "Wczorajszy dzień zamrożony — passa uratowana!" else "Odmrożono wczorajszy dzień",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            root.addView(btnFreezeYesterday)
        }

        val travelGroup = SupleSheetUi.createGroupCard(activity, "Dłuższa przerwa").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        val (travelRow, _) = SupleSheetUi.createToggleRow(
            context = activity,
            title = "Tryb wyjazdu / choroby",
            subtitle = "Automatycznie pauzuje passę aż do powrotu",
            checked = travelMode,
            iconRes = R.drawable.ic_ui_plane,
            iconTintHex = "#38BDF8"
        ) { checked ->
            repo.setTravelMode(checked, today)
            HapticHelper.triggerClick(activity)
            host.refreshAll()
            Toast.makeText(
                activity,
                if (checked) "Tryb wyjazdu włączony — passa wstrzymana" else "Tryb wyjazdu wyłączony — wracamy do passy!",
                Toast.LENGTH_SHORT
            ).show()
        }
        travelGroup.addView(travelRow)
        root.addView(travelGroup)

        val dialog = SupleSheetUi.createSheet(
            context = activity,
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


    fun showNotificationPermissionRationaleSheet(markOneTimePrompt: Boolean, onRequestPermission: () -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (activity.isFinishing || activity.isDestroyed) return
        if (markOneTimePrompt) {
            repo.setNotificationPermissionPromptShown(true)
        }
        val d = activity.resources.displayMetrics.density
        val body = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (4 * d).toInt(), (16 * d).toInt(), (6 * d).toInt())
        }
        val infoRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setThemedBackgroundResource(R.drawable.bg_obsidian_panel)
            setPadding((12 * d).toInt(), (12 * d).toInt(), (12 * d).toInt(), (12 * d).toInt())
        }
        val iconCircle = FrameLayout(activity).apply {
            layoutParams = LinearLayout.LayoutParams((38 * d).toInt(), (38 * d).toInt()).apply {
                marginEnd = (12 * d).toInt()
            }
            setThemedBackgroundResource(R.drawable.bg_obsidian_icon_circle)
            addView(ImageView(activity).apply {
                layoutParams = FrameLayout.LayoutParams((19 * d).toInt(), (19 * d).toInt(), Gravity.CENTER)
                setImageResource(R.drawable.ic_ui_bell)
                ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(themedColor("#38BDF8")))
            })
        }
        infoRow.addView(iconCircle)
        infoRow.addView(TextView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            text = "SupleWidget może wysyłać krótkie przypomnienia o dawkach suplementów z możliwością odhaczenia prosto z paska powiadomień."
            textSize = 13f
            setTextColor(themedColor("#E2E8F0"))
            setLineSpacing(0f, 1.25f)
        })
        body.addView(infoRow)
        body.addView(TextView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (10 * d).toInt() }
            text = "Powiadomienia możesz w każdej chwili włączyć lub wyłączyć w zakładce Ustawienia."
            textSize = 11.5f
            setTextColor(themedColor("#94A3B8"))
        })

        SupleSheetUi.createSheet(
            context = activity,
            title = "Przypomnienia o dawkach",
            subtitle = "Pomagają nie pominąć żadnej porcji suplementów",
            bodyView = body,
            titleIconRes = R.drawable.ic_ui_bell,
            titleIconTintHex = "#38BDF8",
            actions = listOf(
                SheetAction("Włącz powiadomienia", SheetActionStyle.PRIMARY) {
                    onRequestPermission()
                },
                SheetAction("Nie teraz", SheetActionStyle.SECONDARY)
            )
        ).show()
    }


    fun showWaterSettingsSheet(anchorView: View? = null, onChanged: () -> Unit = {}) {
        val d = activity.resources.displayMetrics.density
        var s = repo.getSettings()
        val today = LocalDate.now()

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (6 * d).toInt())
        }

        val goalCard = SupleSheetUi.createGroupCard(activity, "Cel dzienny (ml)")
        val tvGoalVal = TextView(activity).apply {
            text = "${s.waterDailyGoalMl} ml"
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setTextColor(themedColor("#38BDF8"))
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (8 * d).toInt() }
        }
        goalCard.addView(tvGoalVal)

        val goalPresetRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            setThemedBackgroundResource(R.drawable.bg_segmented_track)
            setPadding((4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt())
        }
        val goalPresets = listOf(2000, 2500, 3000, 3500)
        val goalBtns = mutableMapOf<Int, AppCompatButton>()

        val stepCard = SupleSheetUi.createGroupCard(activity, "Rozmiar szklanki (szybki przycisk)").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        val stepRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            setThemedBackgroundResource(R.drawable.bg_segmented_track)
            setPadding((4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt())
        }
        val stepPresets = listOf(200, 250, 300, 330)
        val stepBtns = mutableMapOf<Int, AppCompatButton>()

        fun refreshWaterSheetUi() {
            tvGoalVal.text = "${s.waterDailyGoalMl} ml"
            goalBtns.forEach { (valMl, btn) ->
                val sel = s.waterDailyGoalMl == valMl
                if (sel) {
                    btn.setThemedBackgroundResource(R.drawable.bg_segmented_active)
                    btn.setTextColor(themedColor("#041614"))
                } else {
                    btn.setBackgroundColor(Color.TRANSPARENT)
                    btn.setTextColor(themedColor("#94A3B8"))
                }
            }
            stepBtns.forEach { (valStep, btn) ->
                val sel = s.waterStepMl == valStep
                if (sel) {
                    btn.setThemedBackgroundResource(R.drawable.bg_segmented_active)
                    btn.setTextColor(themedColor("#041614"))
                } else {
                    btn.setBackgroundColor(Color.TRANSPARENT)
                    btn.setTextColor(themedColor("#94A3B8"))
                }
            }
        }

        goalPresets.forEach { presetMl ->
            val btn = AppCompatButton(activity).apply {
                layoutParams = LinearLayout.LayoutParams(0, (38 * d).toInt(), 1f)
                text = String.format(java.util.Locale.US, "%.1f L", presetMl / 1000.0)
                textSize = 12f
                isAllCaps = false
                setTypeface(null, Typeface.BOLD)
                setOnClickListener {
                    s = repo.getSettings().copy(waterDailyGoalMl = presetMl)
                    repo.saveSettings(s)
                    HapticHelper.triggerClick(activity)
                    refreshWaterSheetUi()
                    host.renderWaterTrackerCard(today)
                    WidgetUpdater.updateAll(activity)
                    onChanged()
                }
            }
            goalBtns[presetMl] = btn
            goalPresetRow.addView(btn)
        }
        goalCard.addView(goalPresetRow)

        val fineRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * d).toInt() }
        }
        fineRow.addView(AppCompatButton(activity).apply {
            layoutParams = LinearLayout.LayoutParams(0, (36 * d).toInt(), 1f).apply { marginEnd = (6 * d).toInt() }
            text = "−100 ml"
            textSize = 12f
            isAllCaps = false
            setTextColor(themedColor("#CBD5E1"))
            setThemedBackgroundResource(R.drawable.bg_sheet_btn_secondary)
            setOnClickListener {
                s = repo.getSettings().copy(waterDailyGoalMl = (s.waterDailyGoalMl - 100).coerceIn(1000, 5000))
                repo.saveSettings(s)
                HapticHelper.triggerClick(activity)
                refreshWaterSheetUi()
                host.renderWaterTrackerCard(today)
                WidgetUpdater.updateAll(activity)
                onChanged()
            }
        })
        fineRow.addView(AppCompatButton(activity).apply {
            layoutParams = LinearLayout.LayoutParams(0, (36 * d).toInt(), 1f).apply { marginStart = (6 * d).toInt() }
            text = "+100 ml"
            textSize = 12f
            isAllCaps = false
            setTextColor(themedColor("#CBD5E1"))
            setThemedBackgroundResource(R.drawable.bg_sheet_btn_secondary)
            setOnClickListener {
                s = repo.getSettings().copy(waterDailyGoalMl = (s.waterDailyGoalMl + 100).coerceIn(1000, 5000))
                repo.saveSettings(s)
                HapticHelper.triggerClick(activity)
                refreshWaterSheetUi()
                host.renderWaterTrackerCard(today)
                WidgetUpdater.updateAll(activity)
                onChanged()
            }
        })
        goalCard.addView(fineRow)
        root.addView(goalCard)

        stepPresets.forEach { presetStep ->
            val btn = AppCompatButton(activity).apply {
                layoutParams = LinearLayout.LayoutParams(0, (38 * d).toInt(), 1f)
                text = "$presetStep ml"
                textSize = 11.5f
                isAllCaps = false
                setTypeface(null, Typeface.BOLD)
                setOnClickListener {
                    s = repo.getSettings().copy(waterStepMl = presetStep)
                    repo.saveSettings(s)
                    HapticHelper.triggerClick(activity)
                    refreshWaterSheetUi()
                    host.renderWaterTrackerCard(today)
                    WidgetUpdater.updateAll(activity)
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
        val extraGroup = SupleSheetUi.createGroupCard(activity, "Opcje").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        val (rowShowWater, _) = SupleSheetUi.createToggleRow(
            context = activity,
            title = "Pokaż w aplikacji i na widgecie 4×2",
            subtitle = if (avg7 > 0) "Średnia z 7 dni: $avg7 ml / dzień" else "Resetuje się automatycznie o północy",
            checked = s.waterTrackerEnabled,
            iconRes = R.drawable.ic_ui_water,
            iconTintHex = "#38BDF8"
        ) { checked ->
            s = repo.getSettings().copy(waterTrackerEnabled = checked)
            repo.saveSettings(s)
            HapticHelper.triggerClick(activity)
            host.renderWaterTrackerCard(today)
            WidgetUpdater.updateAll(activity)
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
                    HapticHelper.triggerClick(activity)
                    host.renderWaterTrackerCard(today)
                    WidgetUpdater.updateAll(activity)
                    onChanged()
                }
            )
        }

        val dialog = SupleSheetUi.createAnchoredOrBottomSheet(
            context = activity,
            anchorView = anchorView,
            title = "Nawodnienie",
            subtitle = "Dziś wypito: $curToday / ${s.waterDailyGoalMl} ml",
            bodyView = root,
            actions = actions,
            titleIconRes = R.drawable.ic_ui_water,
            titleIconTintHex = "#38BDF8"
        )
        showDialogSafely(dialog)
    }

    // =========================================================================
    // ANALIZA LACZENIA SUPLEMENTOW + SUMOWANIE SKLADNIKOW I LIMITOW
    // =========================================================================


    fun showQuickStockRefillDialog(entry: StockDisplayEntry) {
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
            context = activity,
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
                        HapticHelper.triggerClick(activity)
                        host.refreshAll()
                        Toast.makeText(
                            activity,
                            "Uzupełniono zapas: ${entry.label} ($packSize ${entry.unit}) ✓",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                1 -> {
                    if (repo.refillStock(entry.parentItem.id, entry.bundledSubId, addToCurrent = true)) {
                        HapticHelper.triggerClick(activity)
                        host.refreshAll()
                        Toast.makeText(
                            activity,
                            "Dodano +$packSize ${entry.unit} do ${entry.label} ✓",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                2 -> host.showSupplementEditor(entry.parentItem)
            }
        }
    }

    fun showBundleContentsDialog(item: SupplementItem, anchorView: View? = null) {
        val d = activity.resources.displayMetrics.density
        val today = LocalDate.now()
        var dialogRef: android.app.Dialog? = null

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (8 * d).toInt())
        }

        fun rebuildBody() {
            root.removeAllViews()
            val freshItem = repo.getSupplementById(item.id) ?: item
            val count = repo.getCount(freshItem.id, today)
            val target = repo.getTargetForDate(freshItem, today)
            val isDone = count >= target
            val subStatuses = repo.getBundledSubStatuses(freshItem, today)

            root.addView(TextView(activity).apply {
                text = if (isDone) {
                    "✓ Zestaw „${freshItem.name}” jest dziś zaliczony ($count/$target). Możesz poniżej zmienić status pojedynczego składnika."
                } else {
                    "Zalicz cały zestaw jednym kliknięciem albo odhacz / pomiń wybrane pozycje (np. gdy konkretny składnik się skończył):"
                }
                textSize = 11.5f
                setTextColor(if (isDone) themedColor("#68C9A6") else themedColor("#CBD5E1"))
            })

            freshItem.bundledItems.forEach { sub ->
                val st = subStatuses[sub.id] ?: BundledSubStatus.PENDING
                val isSubLow = sub.isLowStock(freshItem.targetPerDay, freshItem.lowStockDays)
                val subIconKey = BarcodeProductLookup.inferIcon("${sub.name} ${sub.ingredientsNote}", sub.stockUnit)

                val subCard = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    setThemedBackgroundResource(
                        when (st) {
                            BundledSubStatus.TAKEN -> R.drawable.bg_group_chip_done
                            BundledSubStatus.SKIPPED -> R.drawable.bg_fluid_glass_panel
                            BundledSubStatus.PENDING -> R.drawable.bg_fluid_glass_panel
                        }
                    )
                    setPadding((11 * d).toInt(), (9 * d).toInt(), (11 * d).toInt(), (9 * d).toInt())
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (7 * d).toInt() }
                }

                val subHeaderRow = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                subHeaderRow.addView(ImageView(activity).apply {
                    layoutParams = LinearLayout.LayoutParams((22 * d).toInt(), (22 * d).toInt()).apply {
                        marginEnd = (8 * d).toInt()
                    }
                    setImageResource(SupplementIcons.drawableForIcon(subIconKey))
                })
                subHeaderRow.addView(TextView(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    val statusPrefix = when (st) {
                        BundledSubStatus.TAKEN -> "✓ "
                        BundledSubStatus.SKIPPED -> "⊘ "
                        BundledSubStatus.PENDING -> ""
                    }
                    text = "$statusPrefix${sub.name}"
                    textSize = 13f
                    applyDisplayHeading(bold = true)
                    setTextColor(
                        when (st) {
                            BundledSubStatus.TAKEN -> themedColor("#A7F3D0")
                            BundledSubStatus.SKIPPED -> themedColor("#94A3B8")
                            BundledSubStatus.PENDING -> themedColor("#F8FAFC")
                        }
                    )
                })
                subCard.addView(subHeaderRow)

                subCard.addView(TextView(activity).apply {
                    val unitNote = if (sub.effectiveUnitsPerIntake() > 1) " (−${sub.effectiveUnitsPerIntake()} z zapasu)" else ""
                    text = if (st == BundledSubStatus.SKIPPED) {
                        "Pominięto dziś (zapas bez zmian)"
                    } else {
                        "Dawka: ${sub.displayDose()}$unitNote"
                    }
                    textSize = 11.5f
                    gravity = Gravity.CENTER_VERTICAL
                    applyTabularNumbers(bold = true)
                    setTextColor(if (st == BundledSubStatus.SKIPPED) themedColor("#FDE68A") else themedColor("#7DD3FC"))
                    if (st != BundledSubStatus.SKIPPED) {
                        SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_pill, "#7DD3FC", sizeDp = 13, paddingDp = 5)
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (3 * d).toInt() }
                })

                if (sub.stockEnabled) {
                    val cap = maxOf(sub.stockCapacity, sub.stockRemaining, 1)
                    val stockPrefix = if (isSubLow) "Kończy się: " else "Zapas: "
                    subCard.addView(TextView(activity).apply {
                        text = "$stockPrefix${sub.stockRemaining}/$cap ${sub.stockUnit} • Uzupełnij ›"
                        textSize = 11f
                        gravity = Gravity.CENTER_VERTICAL
                        applyTabularNumbers(bold = isSubLow)
                        setTextColor(if (isSubLow) themedColor("#FBBF24") else themedColor("#94A3B8"))
                        SupleSheetUi.setCompoundIconStart(
                            this,
                            R.drawable.ic_ui_package,
                            if (isSubLow) "#FBBF24" else "#94A3B8",
                            sizeDp = 12,
                            paddingDp = 4
                        )
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = (4 * d).toInt() }
                        setOnClickListener {
                            AppHaptics.perform(it, HapticEvent.SUBTLE_TICK)
                            AnchoredDialogMotion.dismissAnimated(dialogRef)
                            host.showQuickStockRefillDialog(
                                StockDisplayEntry(
                                    parentItem = freshItem,
                                    bundledSubId = sub.id,
                                    label = formatStockEntryLabel(sub.name, freshItem.name),
                                    icon = subIconKey,
                                    remaining = sub.stockRemaining,
                                    capacity = cap,
                                    unit = sub.stockUnit,
                                    isLow = isSubLow,
                                    percent = sub.stockPercent()
                                )
                            )
                        }
                    })
                }

                val tags = SupplementInteractionEngine.detectTagsForSubItem(sub)
                if (tags.isNotEmpty()) {
                    subCard.addView(TextView(activity).apply {
                        text = "Skład: " + tags.take(3).joinToString(", ") { it.displayName }
                        textSize = 10.5f
                        setTextColor(themedColor("#94A3B8"))
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = (3 * d).toInt() }
                    })
                }

                // Przyciski pojedynczej pozycji: Wziete / Pomin (odswiezane na zywo bez migniecia arkusza)
                val subActRow = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (7 * d).toInt() }
                }
                subActRow.addView(AppCompatButton(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(0, (34 * d).toInt(), 1f).apply {
                        marginEnd = (5 * d).toInt()
                    }
                    text = if (st == BundledSubStatus.TAKEN) "✓ Wzięte" else "Odhacz"
                    textSize = 11f
                    isAllCaps = false
                    applyDisplayHeading(bold = true)
                    setTextColor(if (st == BundledSubStatus.TAKEN) themedColor("#041614") else themedColor("#E2E8F0"))
                    setThemedBackgroundResource(if (st == BundledSubStatus.TAKEN) R.drawable.bg_sheet_btn_primary else R.drawable.bg_sheet_btn_secondary)
                    setOnClickListener {
                        val nextSt = if (st == BundledSubStatus.TAKEN) BundledSubStatus.PENDING else BundledSubStatus.TAKEN
                        repo.setBundledSubStatus(freshItem.id, sub.id, nextSt, today)
                        AppHaptics.perform(
                            it,
                            if (nextSt == BundledSubStatus.TAKEN) HapticEvent.DOSE_CHECK else HapticEvent.SUBTLE_TICK
                        )
                        if (repo.getCount(freshItem.id, today) >= target) {
                            NotificationHelper.cancelAllForSupplement(activity, freshItem.id)
                        }
                        AlarmScheduler.scheduleAll(activity)
                        host.refreshAll()
                        rebuildBody()
                    }
                })
                subActRow.addView(AppCompatButton(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(0, (34 * d).toInt(), 1f).apply {
                        marginStart = (5 * d).toInt()
                    }
                    text = if (st == BundledSubStatus.SKIPPED) "Przywróć" else "Pomiń dziś"
                    textSize = 11f
                    isAllCaps = false
                    applyDisplayHeading(bold = true)
                    setTextColor(if (st == BundledSubStatus.SKIPPED) themedColor("#FDE68A") else themedColor("#CBD5E1"))
                    setThemedBackgroundResource(R.drawable.bg_sheet_btn_secondary)
                    setOnClickListener {
                        val nextSt = if (st == BundledSubStatus.SKIPPED) BundledSubStatus.PENDING else BundledSubStatus.SKIPPED
                        repo.setBundledSubStatus(freshItem.id, sub.id, nextSt, today)
                        AppHaptics.perform(it, HapticEvent.SUBTLE_TICK)
                        if (repo.getCount(freshItem.id, today) >= target) {
                            NotificationHelper.cancelAllForSupplement(activity, freshItem.id)
                        }
                        AlarmScheduler.scheduleAll(activity)
                        host.refreshAll()
                        rebuildBody()
                    }
                })
                subCard.addView(subActRow)
                root.addView(subCard)
            }

            // Dolny przycisk szybkiego zaliczenia lub cofniecia calego zestawu na zywo
            root.addView(AppCompatButton(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (10 * d).toInt() }
                minHeight = (42 * d).toInt()
                minimumHeight = (42 * d).toInt()
                text = if (isDone) "Cofnij cały zestaw" else "✓ Zalicz cały zestaw"
                textSize = 12.5f
                isAllCaps = false
                applyDisplayHeading(bold = true)
                setTextColor(if (isDone) themedColor("#E2E8F0") else themedColor("#041614"))
                setThemedBackgroundResource(if (isDone) R.drawable.bg_sheet_btn_secondary else R.drawable.bg_sheet_btn_primary)
                setOnClickListener {
                    val nextVal = if (isDone) 0 else target
                    repo.setCount(freshItem.id, nextVal, today)
                    AppHaptics.perform(it, if (isDone) HapticEvent.SUBTLE_TICK else HapticEvent.DOSE_CHECK)
                    if (nextVal >= target) {
                        NotificationHelper.cancelAllForSupplement(activity, freshItem.id)
                    }
                    AlarmScheduler.scheduleAll(activity)
                    host.refreshAll()
                    if (nextVal >= target) {
                        AnchoredDialogMotion.dismissAnimated(dialogRef)
                    } else {
                        rebuildBody()
                    }
                }
            })
        }

        rebuildBody()

        val initialFresh = repo.getSupplementById(item.id) ?: item
        val countLabel = DashboardCardsRenderer.formatPolishIngredientsCount(initialFresh.bundledItems.size)
        val blocksLabel = initialFresh.orderedTimeBlocks().joinToString("/") { it.shortLabel }
        val sheetActions = listOf(
            SheetAction("Edytuj zestaw", SheetActionStyle.SECONDARY) { dlg ->
                // Najpierw zwolnij bieżące okno (zwijanie do kafelka), dopiero potem otwórz edytor — zero nakładania okien
                AnchoredDialogMotion.dismissAnimated(dlg)
                host.showSupplementEditor(repo.getSupplementById(item.id) ?: initialFresh, anchorView = anchorView)
            },
            SheetAction("Zamknij", SheetActionStyle.SECONDARY)
        )

        val dialog = SupleSheetUi.createAnchoredOrBottomSheet(
            context = activity,
            anchorView = anchorView,
            title = "Zestaw: ${initialFresh.name}",
            subtitle = "$countLabel • $blocksLabel",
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


    fun showThemePickerSheet(anchorView: View? = null, onChanged: () -> Unit) {
        val d = activity.resources.displayMetrics.density
        var currentSettings = repo.getSettings()
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (6 * d).toInt())
        }

        val swatchCards = mutableMapOf<AppThemeMode, Pair<LinearLayout, TextView>>()
        val swatchTitleViews = mutableListOf<TextView>()
        val swatchSubViews = mutableListOf<TextView>()
        val sectionLabelViews = mutableListOf<TextView>()
        val groupCards = mutableListOf<LinearLayout>()
        val groupTitles = mutableListOf<TextView>()
        val toggleRowRefs = mutableListOf<Triple<LinearLayout, TactileToggleSwitch, String>>()
        val dividers = mutableListOf<View>()
        var autoSwitchRef: TactileToggleSwitch? = null
        var isSyncingAutoSwitch = false
        var dialogRef: android.app.Dialog? = null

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
                    sw.setChecked(isAuto, animate = true, notifyListener = false)
                    isSyncingAutoSwitch = false
                }
            }

            swatchCards.forEach { (mode, pair) ->
                val (card, badgeView) = pair
                val sel = active == mode
                card.setThemedBackgroundResource(if (sel) R.drawable.bg_bento_card_accent else R.drawable.bg_bento_card)
                if (sel) {
                    badgeView.visibility = View.VISIBLE
                    if (isAuto) {
                        badgeView.text = "Auto"
                        badgeView.textSize = 9f
                        badgeView.setTextColor(themedColor("#E0F2FE"))
                        badgeView.setThemedBackgroundResource(R.drawable.bg_pill_neutral)
                        badgeView.setPadding((6 * d).toInt(), (1 * d).toInt(), (6 * d).toInt(), (1 * d).toInt())
                        badgeView.layoutParams = FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.WRAP_CONTENT,
                            (18 * d).toInt()
                        ).apply { gravity = Gravity.TOP or Gravity.END }
                    } else {
                        badgeView.text = "✓"
                        badgeView.textSize = 11f
                        badgeView.setTextColor(themedColor("#041614"))
                        badgeView.setThemedBackgroundResource(R.drawable.bg_day_full)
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

        fun rethemeSheetInPlace() {
            val p = AppUiPalette.current
            dialogRef?.let { SupleSheetUi.rethemeSheet(it) }
            groupCards.forEach { AppUiPalette.applySurface(it, R.drawable.bg_bento_group, p) }
            groupTitles.forEach { it.setTextColor(p.textMuted) }
            sectionLabelViews.forEach { it.setTextColor(p.textSecondary) }
            swatchTitleViews.forEach { it.setTextColor(p.textPrimary) }
            swatchSubViews.forEach { it.setTextColor(p.textSecondary) }
            dividers.forEach { it.setBackgroundColor(p.divider) }
            toggleRowRefs.forEach { (row, sw, iconTintHex) ->
                val iconWrap = row.getChildAt(0) as? FrameLayout
                if (iconWrap != null) {
                    AppUiPalette.applySurface(iconWrap, R.drawable.bg_obsidian_icon_circle, p)
                    val iv = iconWrap.getChildAt(0) as? ImageView
                    if (iv != null) {
                        ImageViewCompat.setImageTintList(iv, ColorStateList.valueOf(p.adaptIconTint(iconTintHex)))
                    }
                }
                val txtCol = row.getChildAt(1) as? LinearLayout
                (txtCol?.getChildAt(0) as? TextView)?.setTextColor(p.textPrimary)
                (txtCol?.getChildAt(1) as? TextView)?.setTextColor(p.textSecondary)
                sw.refreshTheme()
            }
            refreshSwatches()
        }

        fun applyThemeSelection(newSettings: WidgetSettings) {
            currentSettings = newSettings
            repo.saveSettings(currentSettings)
            host.runThemeTransition {
                host.refreshAll(rebuildSettingsTab = true)
            }
            val activeNow = currentSettings.effectiveThemeMode()
            if (activeNow.isFestive && currentSettings.festiveAnimationsEnabled) {
                host.triggerFestiveCelebrationBurst()
            }
            rethemeSheetInPlace()
            onChanged()
        }

        // 1. Górna sekcja: Przełącznik „Auto sezonowy” z żywym statusem dat
        val autoCard = SupleSheetUi.createGroupCard(activity, "Tryb sezonowy").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        groupCards.add(autoCard)
        (autoCard.getChildAt(0) as? TextView)?.let { groupTitles.add(it) }

        val (rowAuto, swAuto) = SupleSheetUi.createToggleRow(
            context = activity,
            title = "Auto sezonowy",
            subtitle = SeasonalThemeMode.formatAutoLiveStatus(),
            checked = currentSettings.seasonalThemeMode == SeasonalThemeMode.AUTO,
            iconRes = R.drawable.ic_ui_sparkles,
            iconTintHex = "#F5D07A"
        ) { checked ->
            if (isSyncingAutoSwitch) return@createToggleRow
            applyThemeSelection(repo.getSettings().withAutoSeasonalEnabled(checked))
        }
        autoSwitchRef = swAuto
        toggleRowRefs.add(Triple(rowAuto, swAuto, "#F5D07A"))
        autoCard.addView(rowAuto)
        root.addView(autoCard)

        fun makeSwatchRow(modes: List<AppThemeMode>, topDp: Int): LinearLayout {
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (topDp * d).toInt() }
            }
            modes.forEachIndexed { idx, mode ->
                val card = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                        if (idx > 0) marginStart = (8 * d).toInt()
                    }
                    setPadding((8 * d).toInt(), (8 * d).toInt(), (8 * d).toInt(), (8 * d).toInt())
                }
                UiMotionHelper.attachSpringPress(card, pressedScale = UiMotionHelper.SPRING_SCALE_CARD)

                val preview = FrameLayout(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        (48 * d).toInt()
                    )
                    setBackgroundResource(swatchBgRes(mode))
                    setPadding((8 * d).toInt(), (8 * d).toInt(), (8 * d).toInt(), (8 * d).toInt())
                }
                val miniBars = LinearLayout(activity).apply {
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
                miniBars.addView(View(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (8 * d).toInt())
                    setBackgroundColor(barColorTop)
                })
                miniBars.addView(View(activity).apply {
                    layoutParams = LinearLayout.LayoutParams((42 * d).toInt(), (6 * d).toInt()).apply {
                        topMargin = (6 * d).toInt()
                    }
                    setBackgroundColor(barColorBot)
                })
                preview.addView(miniBars)

                val checkBadge = TextView(activity).apply {
                    layoutParams = FrameLayout.LayoutParams((20 * d).toInt(), (20 * d).toInt()).apply {
                        gravity = Gravity.TOP or Gravity.END
                    }
                    gravity = Gravity.CENTER
                    text = "✓"
                    textSize = 11f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(themedColor("#041614"))
                    setThemedBackgroundResource(R.drawable.bg_day_full)
                }
                preview.addView(checkBadge)
                card.addView(preview)

                val tvTitle = TextView(activity).apply {
                    text = mode.label
                    textSize = 11.5f
                    gravity = Gravity.CENTER
                    applyDisplayHeading(bold = true)
                    setTextColor(themedColor("#F8FAFC"))
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (6 * d).toInt() }
                }
                swatchTitleViews.add(tvTitle)
                card.addView(tvTitle)

                if (mode == AppThemeMode.MATERIAL_YOU) {
                    val tvSub = TextView(activity).apply {
                        text = "Widget"
                        textSize = 9.5f
                        gravity = Gravity.CENTER
                        setTextColor(themedColor("#94A3B8"))
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = (1 * d).toInt() }
                    }
                    swatchSubViews.add(tvSub)
                    card.addView(tvSub)
                }

                card.setOnClickListener {
                    AppHaptics.perform(it, HapticEvent.SUBTLE_TICK)
                    applyThemeSelection(repo.getSettings().withManualThemeSelection(mode))
                }
                swatchCards[mode] = Pair(card, checkBadge)
                row.addView(card)
            }
            return row
        }

        fun makeThemeSectionLabel(title: String, topDp: Int): TextView {
            val tv = TextView(activity).apply {
                text = title
                textSize = 11.5f
                applyDisplayHeading(bold = true)
                setTextColor(themedColor("#94A3B8"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = (topDp * d).toInt()
                    bottomMargin = (6 * d).toInt()
                }
            }
            sectionLabelViews.add(tv)
            return tv
        }

        // 2. Wszystkie motywy ręczne w jednej spójnej siatce bez zagnieżdżonych okien
        root.addView(makeThemeSectionLabel("Sezonowe", 14))
        root.addView(makeSwatchRow(listOf(AppThemeMode.NEW_YEAR, AppThemeMode.WINTER, AppThemeMode.CHRISTMAS), 0))
        root.addView(makeThemeSectionLabel("Codzienne", 12))
        root.addView(makeSwatchRow(listOf(AppThemeMode.DARK, AppThemeMode.LIGHT, AppThemeMode.MATERIAL_YOU), 0))

        // 3. Efekty (+ opcjonalne eksperymentalne Płynne szkło AGSL wyłącznie na Androidzie 13+)
        val optGroup = SupleSheetUi.createGroupCard(activity, "Efekty").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (14 * d).toInt() }
        }
        groupCards.add(optGroup)
        (optGroup.getChildAt(0) as? TextView)?.let { groupTitles.add(it) }

        val (rowAnim, swAnim) = SupleSheetUi.createToggleRow(
            context = activity,
            title = "Animacje sezonowe i konfetti",
            subtitle = "Płynny śnieg, fajerwerki i konfetti przy 100%",
            checked = currentSettings.festiveAnimationsEnabled,
            iconRes = R.drawable.ic_ui_sparkle,
            iconTintHex = "#38BDF8"
        ) { checked ->
            currentSettings = repo.getSettings().copy(festiveAnimationsEnabled = checked)
            repo.saveSettings(currentSettings)
            host.applyAppFestiveAtmosphere()
            WidgetUpdater.updateAll(activity)
            onChanged()
        }
        toggleRowRefs.add(Triple(rowAnim, swAnim, "#38BDF8"))
        optGroup.addView(rowAnim)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val div = SupleSheetUi.createDivider(activity)
            dividers.add(div)
            optGroup.addView(div)

            val (rowAgsl, swAgsl) = SupleSheetUi.createToggleRow(
                context = activity,
                title = "Płynne szkło (eksperymentalne)",
                subtitle = "Delikatny połysk i refrakcja AGSL na karcie postępu (Android 13+)",
                checked = currentSettings.experimentalLiquidGlassEnabled,
                iconRes = R.drawable.ic_ui_sparkles,
                iconTintHex = "#2DD4BF"
            ) { checked ->
                currentSettings = repo.getSettings().copy(experimentalLiquidGlassEnabled = checked)
                repo.saveSettings(currentSettings)
                host.applyAppFestiveAtmosphere()
                onChanged()
            }
            toggleRowRefs.add(Triple(rowAgsl, swAgsl, "#2DD4BF"))
            optGroup.addView(rowAgsl)
        }
        root.addView(optGroup)

        refreshSwatches()

        val dialog = SupleSheetUi.createAnchoredOrBottomSheet(
            context = activity,
            anchorView = anchorView,
            title = "Wygląd i motywy",
            subtitle = "Wybierz tryb sezonowy lub ręczny styl aplikacji i widgetów",
            bodyView = root,
            actions = listOf(SheetAction("Gotowe", SheetActionStyle.PRIMARY)),
            titleIconRes = R.drawable.ic_ui_palette,
            titleIconTintHex = "#7DD3FC"
        )
        dialogRef = dialog
        showDialogSafely(dialog)
    }


    fun showPinWidgetsSheet(anchorView: View? = null) {
        val d = activity.resources.displayMetrics.density
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (6 * d).toInt())
        }

        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        fun makeWidgetCard(icon: String, title: String, desc: String, isPrimary: Boolean, onClick: () -> Unit): LinearLayout {
            return LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (isPrimary) marginEnd = (6 * d).toInt() else marginStart = (6 * d).toInt()
                }
                setThemedBackgroundResource(if (isPrimary) R.drawable.bg_bento_card_accent else R.drawable.bg_bento_card)
                setPadding((14 * d).toInt(), (14 * d).toInt(), (14 * d).toInt(), (14 * d).toInt())
                UiMotionHelper.attachSpringPress(this, pressedScale = UiMotionHelper.SPRING_SCALE_CARD)
                addView(TextView(activity).apply {
                    text = icon
                    textSize = 24f
                    setTextColor(themedColor("#F8FAFC"))
                })
                addView(TextView(activity).apply {
                    text = title
                    textSize = 14.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(themedColor("#F8FAFC"))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (8 * d).toInt() }
                })
                addView(TextView(activity).apply {
                    text = desc
                    textSize = 11f
                    setTextColor(themedColor("#94A3B8"))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (3 * d).toInt() }
                })
                setOnClickListener {
                    AppHaptics.perform(it, HapticEvent.SUBTLE_TICK)
                    onClick()
                }
            }
        }

        var dialogRef: android.app.Dialog? = null
        row.addView(
            makeWidgetCard(
                icon = "⊞",
                title = "Pełny 4×2",
                desc = "Kafelki suplementów, postęp dnia oraz pasek 7 dni lub wody (+250 ml).",
                isPrimary = true
            ) {
                AnchoredDialogMotion.dismissAnimated(dialogRef)
                host.pinWidget(SupplementWidgetProvider::class.java, "SupleWidget (4×2)")
            }
        )
        row.addView(
            makeWidgetCard(
                icon = "▬",
                title = "Kompakt 4×1",
                desc = "Wąski pasek szybkiego odhaczania z passą i przejściem do Historii.",
                isPrimary = false
            ) {
                AnchoredDialogMotion.dismissAnimated(dialogRef)
                host.pinWidget(CompactSupplementWidgetProvider::class.java, "SupleWidget Kompakt (4×1)")
            }
        )
        root.addView(row)

        val appearanceShortcutGroup = SupleSheetUi.createGroupCard(activity, "Konfiguracja").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        appearanceShortcutGroup.addView(
            SupleSheetUi.createChevronRow(
                context = activity,
                title = "Wygląd i skala widgetu",
                subtitle = "Przezroczystość 0–100%, ramka, Material You i dolny pasek 4×2",
                iconRes = R.drawable.ic_ui_scale,
                iconTintHex = "#34D399"
            ) {
                AnchoredDialogMotion.dismissAnimated(dialogRef)
                host.showWidgetScaleSheet(anchorView = anchorView) {
                    host.refreshAll(rebuildSettingsTab = true)
                }
            }
        )
        root.addView(appearanceShortcutGroup)

        val dialog = SupleSheetUi.createAnchoredOrBottomSheet(
            context = activity,
            anchorView = anchorView,
            title = "Widgety na pulpit",
            subtitle = "Pokazują pierwsze 4 kafelki zgodnie z kolejnością w aplikacji",
            bodyView = root,
            actions = listOf(SheetAction("Zamknij", SheetActionStyle.SECONDARY)),
            titleIconRes = R.drawable.ic_ui_widget,
            titleIconTintHex = "#818CF8"
        )
        dialogRef = dialog
        showDialogSafely(dialog)
    }


}
