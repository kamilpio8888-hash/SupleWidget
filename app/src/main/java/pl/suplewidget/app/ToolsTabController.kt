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

internal class ToolsTabController(
    private val host: MainUiHost
) {
    private val activity get() = host.activity
    private val repo get() = host.repo

    fun render(tabToolsContainer: LinearLayout) {
        val d = activity.resources.displayMetrics.density
        val today = LocalDate.now()
        val items = repo.getSupplements()
        val report = SupplementInteractionEngine.analyzeStack(items)
        val activeCyclesCount = items.count { it.cycleMode != CycleMode.NONE }

        val interactionPill = when {
            report.hasConflicts && report.hasLimitWarnings -> "${report.conflicts.size + report.limitWarnings.size} uw."
            report.hasLimitWarnings -> "${report.limitWarnings.size} limit"
            report.hasConflicts -> "${report.conflicts.size} konfl."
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
        tabToolsContainer.addView(TextView(activity).apply {
            text = "Narzędzia"
            textSize = 21f
            applyDisplayHeading(bold = true)
            setTextColor(themedColor("#F8FAFC"))
        })
        tabToolsContainer.addView(TextView(activity).apply {
            text = "Analiza składników, cykle i dane"
            textSize = 12f
            setTextColor(themedColor("#94A3B8"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (2 * d).toInt() }
        })

        val toolsPanelBg = host.obsidianPanelBgRes()
        val mainToolsGroup = SupleSheetUi.createGroupCard(activity, "Analiza i harmonogramy").apply {
            setThemedBackgroundResource(toolsPanelBg)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (14 * d).toInt() }
        }
        mainToolsGroup.addView(
            SupleSheetUi.createChevronRow(
                context = activity,
                title = "Limity EFSA i interakcje",
                subtitle = interactionSub,
                trailingPill = interactionPill,
                iconRes = R.drawable.ic_ui_flask,
                iconTintHex = "#34D399"
            ) {
                showInteractionsDialog()
            }
        )
        mainToolsGroup.addView(SupleSheetUi.createDivider(activity))
        mainToolsGroup.addView(
            SupleSheetUi.createChevronRow(
                context = activity,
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

        val extraToolsGroup = SupleSheetUi.createGroupCard(activity, "Dane").apply {
            setThemedBackgroundResource(toolsPanelBg)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        lateinit var rowBackup: LinearLayout
        rowBackup = SupleSheetUi.createChevronRow(
            context = activity,
            title = "Kopia zapasowa",
            subtitle = "Eksport i import suplementów, historii oraz ustawień",
            iconRes = R.drawable.ic_ui_backup,
            iconTintHex = "#38BDF8"
        ) {
            AppHaptics.perform(rowBackup, HapticEvent.SUBTLE_TICK)
            host.showBackupSheet(anchorView = rowBackup)
        }.apply {
            tag = AnchoredDialogMotion.anchorTag("tools_backup")
        }
        extraToolsGroup.addView(rowBackup)
        tabToolsContainer.addView(extraToolsGroup)
    }

    fun showCyclesManagerSheet() {
        val d = activity.resources.displayMetrics.density
        val today = LocalDate.now()
        val items = repo.getSupplements()
        var dialogRef: BottomSheetDialog? = null

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (8 * d).toInt())
        }

        val group = SupleSheetUi.createGroupCard(activity, "Wybierz suplement do konfiguracji cyklu")
        items.forEachIndexed { idx, item ->
            if (idx > 0) group.addView(SupleSheetUi.createDivider(activity))
            val info = item.cyclePhaseOn(today)
            val pill = when {
                !info.isEnabled -> "Stale"
                !info.isOnPhase -> "⏸ Przerwa"
                else -> info.shortBadge
            }
            group.addView(
                SupleSheetUi.createChevronRow(
                    context = activity,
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
            context = activity,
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
        val d = activity.resources.displayMetrics.density
        var draftCycleMode = item.cycleMode
        var draftCycleOnWeeks = item.cycleOnWeeks.coerceIn(1, 52)
        var draftCycleOffWeeks = item.cycleOffWeeks.coerceIn(1, 26)
        var draftCycleStartDate = item.cycleStartDate.ifBlank { LocalDate.now().toString() }
        var draftSeasonStartMonth = item.cycleSeasonStartMonth.coerceIn(1, 12)
        var draftSeasonEndMonth = item.cycleSeasonEndMonth.coerceIn(1, 12)

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (8 * d).toInt())
        }

        val cycleCard = SupleSheetUi.createGroupCard(activity, "Tryb cyklu")
        val cycleSegTrack = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            setThemedBackgroundResource(R.drawable.bg_segmented_track)
            setPadding((3 * d).toInt(), (3 * d).toInt(), (3 * d).toInt(), (3 * d).toInt())
        }
        val cycleModeBtns = mutableMapOf<CycleMode, AppCompatButton>()

        val cycleWeeksBox = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * d).toInt() }
        }
        val cycleSeasonBox = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * d).toInt() }
        }
        val tvCyclePreview = TextView(activity).apply {
            textSize = 11.5f
            setTextColor(themedColor("#7DD3FC"))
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
                    btn.setThemedBackgroundResource(R.drawable.bg_segmented_active)
                    btn.setTextColor(themedColor("#041614"))
                } else {
                    btn.setBackgroundColor(Color.TRANSPARENT)
                    btn.setTextColor(themedColor("#94A3B8"))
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
            val btn = AppCompatButton(activity).apply {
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
                    HapticHelper.triggerClick(activity)
                    refreshCycleUi()
                }
            }
            cycleModeBtns[cm] = btn
            cycleSegTrack.addView(btn)
        }
        cycleCard.addView(cycleSegTrack)

        fun makeStepper(title: String, onDec: () -> Unit, onInc: () -> Unit): Pair<LinearLayout, TextView> {
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (6 * d).toInt() }
            }
            row.addView(TextView(activity).apply {
                text = title
                textSize = 12f
                setTextColor(themedColor("#CBD5E1"))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            val tvVal = TextView(activity).apply {
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(themedColor("#38BDF8"))
                gravity = Gravity.CENTER
                minWidth = (58 * d).toInt()
            }
            row.addView(AppCompatButton(activity).apply {
                layoutParams = LinearLayout.LayoutParams((34 * d).toInt(), (32 * d).toInt())
                text = "−"
                setTextColor(themedColor("#F8FAFC"))
                setThemedBackgroundResource(R.drawable.bg_sheet_btn_secondary)
                setOnClickListener { onDec(); refreshCycleUi() }
            })
            row.addView(tvVal)
            row.addView(AppCompatButton(activity).apply {
                layoutParams = LinearLayout.LayoutParams((34 * d).toInt(), (32 * d).toInt())
                text = "+"
                setTextColor(themedColor("#041614"))
                setThemedBackgroundResource(R.drawable.bg_sheet_btn_primary)
                setOnClickListener { onInc(); refreshCycleUi() }
            })
            return Pair(row, tvVal)
        }

        val wkPresetRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(Triple("8 ON / 2 OFF", 8, 2), Triple("4 ON / 1 OFF", 4, 1), Triple("12 ON / 4 OFF", 12, 4)).forEachIndexed { i, (lbl, onW, offW) ->
            wkPresetRow.addView(AppCompatButton(activity).apply {
                layoutParams = LinearLayout.LayoutParams(0, (32 * d).toInt(), 1f).apply {
                    if (i > 0) marginStart = (4 * d).toInt()
                }
                text = lbl
                textSize = 10.5f
                isAllCaps = false
                setTextColor(themedColor("#CBD5E1"))
                setThemedBackgroundResource(R.drawable.bg_sheet_btn_secondary)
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
        cycleWeeksBox.addView(AppCompatButton(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (6 * d).toInt() }
            minHeight = (36 * d).toInt()
            text = "Zacznij cykl od dziś"
            textSize = 11.5f
            isAllCaps = false
            setTextColor(themedColor("#BAE6FD"))
            setThemedBackgroundResource(R.drawable.bg_sheet_btn_secondary)
            setPadding((12 * d).toInt(), (6 * d).toInt(), (12 * d).toInt(), (6 * d).toInt())
            setOnClickListener {
                draftCycleStartDate = LocalDate.now().toString()
                HapticHelper.triggerClick(activity)
                refreshCycleUi()
            }
        })
        cycleCard.addView(cycleWeeksBox)

        val seasPresetRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(Triple("Zima Paź–Kwi", 10, 4), Triple("Wrz–Mar", 9, 3), Triple("Lato Maj–Wrz", 5, 9)).forEachIndexed { i, (lbl, sM, eM) ->
            seasPresetRow.addView(AppCompatButton(activity).apply {
                layoutParams = LinearLayout.LayoutParams(0, (32 * d).toInt(), 1f).apply {
                    if (i > 0) marginStart = (4 * d).toInt()
                }
                text = lbl
                textSize = 10.5f
                isAllCaps = false
                setTextColor(themedColor("#CBD5E1"))
                setThemedBackgroundResource(R.drawable.bg_sheet_btn_secondary)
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
            context = activity,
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
                    HapticHelper.triggerClick(activity)
                    AlarmScheduler.scheduleAll(activity)
                    host.refreshAll()
                    Toast.makeText(activity, "Zapisano cykl dla ${fresh.name} ✓", Toast.LENGTH_SHORT).show()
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


    fun showInteractionsDialog() {
        val d = activity.resources.displayMetrics.density
        val today = LocalDate.now()
        val items = repo.getSupplements()
        val report = SupplementInteractionEngine.analyzeStack(items, today)

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (8 * d).toInt())
        }

        fun addSectionTitle(title: String, colorHex: String, iconRes: Int? = null) {
            root.addView(TextView(activity).apply {
                text = title
                textSize = 12.5f
                gravity = Gravity.CENTER_VERTICAL
                setTypeface(null, Typeface.BOLD)
                setTextColor(themedColor(colorHex))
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
            val box = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setThemedBackgroundResource(bgRes)
                setPadding((11 * d).toInt(), (9 * d).toInt(), (11 * d).toInt(), (9 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (6 * d).toInt() }
            }
            box.addView(TextView(activity).apply {
                text = finding.title
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(themedColor(titleHex))
            })
            box.addView(TextView(activity).apply {
                text = finding.description
                textSize = 11.5f
                setTextColor(themedColor("#E2E8F0"))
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
                val card = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    setThemedBackgroundResource(bgRes)
                    setPadding((12 * d).toInt(), (10 * d).toInt(), (12 * d).toInt(), (10 * d).toInt())
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (6 * d).toInt() }
                }
                val topLine = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                topLine.addView(TextView(activity).apply {
                    text = if (ov.isDuplicated) "${ov.nutrient.displayName} (${ov.sources.size} źródła)" else ov.nutrient.displayName
                    textSize = 13f
                    applyDisplayHeading(bold = true)
                    setTextColor(if (ov.isOverLimit) themedColor("#FDE68A") else themedColor("#F8FAFC"))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                val badgeText = when {
                    ov.isOverLimit -> "Limit: ${ov.formattedTotal()} / ${ov.formattedLimit()}"
                    ov.hasParsedAmount -> "${ov.formattedTotal()} / ${ov.formattedLimit()}"
                    else -> "Powtórzony ×${ov.sources.size}"
                }
                topLine.addView(TextView(activity).apply {
                    text = badgeText
                    textSize = 10.5f
                    applyTabularNumbers(bold = true)
                    setTextColor(
                        when {
                            ov.isOverLimit -> themedColor("#FCA5A5")
                            ov.isNearLimit -> themedColor("#FDE68A")
                            ov.hasParsedAmount -> themedColor("#34D399")
                            else -> themedColor("#7DD3FC")
                        }
                    )
                    setThemedBackgroundResource(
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
                    val bar = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            (5 * d).toInt()
                        ).apply { topMargin = (6 * d).toInt() }
                        max = 100
                        progress = ov.limitPercent().coerceIn(0, 100)
                        progressDrawable = ContextCompat.getDrawable(
                            activity,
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
                card.addView(TextView(activity).apply {
                    text = "Źródła: $srcText"
                    textSize = 11f
                    setTextColor(themedColor("#CBD5E1"))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (5 * d).toInt() }
                })

                val noteText = when {
                    ov.isOverLimit -> "Przekroczenie: ${ov.nutrient.limitNote}"
                    !ov.hasParsedAmount -> "Wpisz dawki w mg/IU/µg w nazwie lub opisie dawki, aby aplikacja policzyła dokładną sumę."
                    else -> ov.nutrient.limitNote
                }
                card.addView(TextView(activity).apply {
                    text = noteText
                    textSize = 10.5f
                    setTextColor(if (ov.isOverLimit) themedColor("#FDE68A") else themedColor("#94A3B8"))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (3 * d).toInt() }
                })
                root.addView(card)
            }
        }

        if (report.conflicts.isNotEmpty()) {
            addSectionTitle("Konflikty w tej samej porze dnia", "#FCA5A5")
            report.conflicts.forEach { addFindingCard(it, R.drawable.bg_interaction_conflict, "#FDE68A") }
        } else {
            val okBox = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setThemedBackgroundResource(R.drawable.bg_interaction_synergy)
                setPadding((11 * d).toInt(), (9 * d).toInt(), (11 * d).toInt(), (9 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (8 * d).toInt() }
            }
            okBox.addView(TextView(activity).apply {
                text = "✓ Brak wykrytych konfliktów w porach dnia"
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(themedColor("#34D399"))
            })
            okBox.addView(TextView(activity).apply {
                text = "Żadne z Twoich aktywnych suplementów nie blokują się wzajemnie w jednej porze."
                textSize = 11.5f
                setTextColor(themedColor("#CBD5E1"))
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
            val blocksText = item.orderedTimeBlocks().joinToString(", ") { it.shortLabel }
            val tagsText = if (tags.isEmpty()) "ogólny suplement" else tags.joinToString(", ") { it.displayName }
            val bundleNote = if (item.hasBundle()) " [${item.bundledItems.size} w 1: ${item.bundleNamesList()}]" else ""
            val cycleNote = if (!item.isCycleOn(today)) " [przerwa w cyklu]" else ""
            root.addView(TextView(activity).apply {
                text = "• ${item.name}$bundleNote$cycleNote ($blocksText) → $tagsText"
                textSize = 11f
                setTextColor(if (item.isCycleOn(today)) themedColor("#CBD5E1") else themedColor("#64748B"))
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
                    HapticHelper.triggerClick(activity)
                    host.refreshAll()
                    Toast.makeText(
                        activity,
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
            context = activity,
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


}
