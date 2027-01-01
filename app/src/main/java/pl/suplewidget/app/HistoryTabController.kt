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

internal class HistoryTabController(
    private val host: MainUiHost
) {
    private val activity get() = host.activity
    private val repo get() = host.repo

    private var displayedMonth: YearMonth = YearMonth.now()

    fun populateLast7RingRow(container: LinearLayout, today: LocalDate, ringSizeDp: Int = 38) {
        container.removeAllViews()
        container.isBaselineAligned = false
        val days = repo.getLast7Days(today)
        val d = activity.resources.displayMetrics.density
        val dotSize = (ringSizeDp * d).toInt()

        days.forEach { day ->
            val col = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { showDayDetailsSheet(day.date) }
            }

            val tvDay = TextView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                gravity = Gravity.CENTER_HORIZONTAL
                textAlignment = View.TEXT_ALIGNMENT_CENTER
                includeFontPadding = false
                maxLines = 1
                text = day.dayShort
                textSize = 11f
                applyDisplayHeading(bold = day.isToday)
                setTextColor(if (day.isToday) themedColor("#F8FAFC") else themedColor("#94A3B8"))
            }

            val ringView = ImageView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(dotSize, dotSize).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    topMargin = (6 * d).toInt()
                }
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = "${day.dayShort}: ${day.completedDoses}/${day.requiredDoses}"
                setImageDrawable(DayProgressRingRenderer.createDrawable(day, lightSurface = AppUiPalette.current.isLight))
            }

            col.addView(tvDay)
            col.addView(ringView)
            container.addView(col)
        }
    }

    // =========================================================================
    // KONTROLA ZAPASOW W OPAKOWANIU (2-KOLUMNOWA SIATKA Z PASKAMI)
    // =========================================================================


    fun render(tabHistoryContainer: LinearLayout) {
        val d = activity.resources.displayMetrics.density
        val today = LocalDate.now()
        val report7 = repo.getWeeklySummaryReport(today)
        val best = repo.getBestStreak(today)

        tabHistoryContainer.removeAllViews()
        val root = tabHistoryContainer

        // Czysty naglowek zakladki Historia (bez uchwytu Bottom Sheeta i przycisku X)
        root.addView(TextView(activity).apply {
            text = "Historia"
            textSize = 21f
            applyDisplayHeading(bold = true)
            setTextColor(themedColor("#F8FAFC"))
        })
        root.addView(TextView(activity).apply {
            text = "Regularność i kalendarz miesięczny • dotknij dzień, aby edytować"
            textSize = 12f
            setTextColor(themedColor("#94A3B8"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (2 * d).toInt() }
        })

        val historyPanelBg = host.obsidianPanelBgRes()
        // Karta 1: Kompaktowe podsumowanie 7 dni + segmentowany pasek Ostatnie 7 dni
        val reportCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setThemedBackgroundResource(historyPanelBg)
            setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (14 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (14 * d).toInt() }
        }
        val reportHeaderRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setOnClickListener { showWeeklySummaryDialog() }
        }
        reportHeaderRow.addView(MiniPercentRingView(activity).apply {
            layoutParams = LinearLayout.LayoutParams((62 * d).toInt(), (62 * d).toInt()).apply {
                marginEnd = (14 * d).toInt()
            }
            setPercent(report7.regularityPercent)
        })
        val reportInfo = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        reportInfo.addView(TextView(activity).apply {
            text = "Raport 7 dni"
            textSize = 14f
            applyDisplayHeading(bold = true)
            setTextColor(themedColor("#F8FAFC"))
        })
        reportInfo.addView(TextView(activity).apply {
            text = "Pełne dni: ${report7.fullDaysCount}/${report7.activeDaysCount} • passa ${PolishDateLabels.formatDays(report7.currentStreak)}"
            textSize = 11.5f
            setTextColor(themedColor("#CBD5E1"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (2 * d).toInt() }
        })
        reportInfo.addView(TextView(activity).apply {
            text = "Rekord: ${PolishDateLabels.formatDays(best)} • dotknij po szczegóły"
            textSize = 10.5f
            setTextColor(themedColor("#94A3B8"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (2 * d).toInt() }
        })
        reportHeaderRow.addView(reportInfo)
        reportHeaderRow.addView(TextView(activity).apply {
            text = "›"
            textSize = 20f
            setTextColor(themedColor("#64748B"))
        })
        reportCard.addView(reportHeaderRow)

        val historyLast7Row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        populateLast7RingRow(historyLast7Row, today, ringSizeDp = 36)
        reportCard.addView(historyLast7Row)

        reportCard.addView(TextView(activity).apply {
            text = "Zielone = wzięte • Czerwone = pominięte"
            textSize = 9.5f
            gravity = Gravity.CENTER
            setTextColor(themedColor("#7C8FA6"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * d).toInt() }
        })
        root.addView(reportCard)

        // Karta 2: Kalendarz miesieczny
        val calCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setThemedBackgroundResource(historyPanelBg)
            setPadding((14 * d).toInt(), (14 * d).toInt(), (14 * d).toInt(), (14 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }

        val navRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val tvTitle = TextView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            gravity = Gravity.CENTER
            textSize = 15f
            applyDisplayHeading(bold = true)
            setTextColor(themedColor("#F8FAFC"))
        }
        val btnPrev = AppCompatButton(activity).apply {
            layoutParams = LinearLayout.LayoutParams((44 * d).toInt(), (44 * d).toInt())
            text = "◀"
            textSize = 15f
            setPadding(0, 0, 0, 0)
            setTextColor(themedColor("#F8FAFC"))
            setThemedBackgroundResource(R.drawable.bg_input)
        }
        val btnNext = AppCompatButton(activity).apply {
            layoutParams = LinearLayout.LayoutParams((44 * d).toInt(), (44 * d).toInt())
            text = "▶"
            textSize = 15f
            setPadding(0, 0, 0, 0)
            setTextColor(themedColor("#F8FAFC"))
            setThemedBackgroundResource(R.drawable.bg_input)
        }
        navRow.addView(btnPrev)
        navRow.addView(tvTitle)
        navRow.addView(btnNext)
        calCard.addView(navRow)

        val gridContainer = LinearLayout(activity).apply {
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

            val headerRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
            listOf("Pn", "Wt", "Śr", "Cz", "Pt", "So", "Nd").forEach { dayName ->
                headerRow.addView(TextView(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    gravity = Gravity.CENTER
                    text = dayName
                    textSize = 11f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(themedColor("#94A3B8"))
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
                val row = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (6 * d).toInt() }
                }
                week.forEach { day ->
                    val wrap = LinearLayout(activity).apply {
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        gravity = Gravity.CENTER
                    }
                    if (day != null) {
                        val ringIv = ImageView(activity).apply {
                            layoutParams = LinearLayout.LayoutParams(dotSize, dotSize)
                            scaleType = ImageView.ScaleType.FIT_CENTER
                            setImageDrawable(
                                DayProgressRingRenderer.createDrawable(
                                    day = day,
                                    lightSurface = AppUiPalette.current.isLight,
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
            val prevMonth = displayedMonth
            displayedMonth = displayedMonth.minusMonths(1)
            val direction = UiMotionHelper.resolveMonthTransitionDirection(prevMonth, displayedMonth)
            populateGrid()
            UiMotionHelper.animateSharedAxisX(
                view = gridContainer,
                direction = direction,
                distanceDp = UiMotionHelper.MONTH_SLIDE_DISTANCE_DP,
                durationMs = UiMotionHelper.MONTH_SLIDE_DURATION_MS
            )
            UiMotionHelper.animateSharedAxisX(
                view = tvTitle,
                direction = direction,
                distanceDp = UiMotionHelper.MONTH_TITLE_SLIDE_DISTANCE_DP,
                durationMs = UiMotionHelper.MONTH_SLIDE_DURATION_MS
            )
            AppHaptics.perform(it, HapticEvent.SUBTLE_TICK)
        }
        btnNext.setOnClickListener {
            val prevMonth = displayedMonth
            displayedMonth = displayedMonth.plusMonths(1)
            val direction = UiMotionHelper.resolveMonthTransitionDirection(prevMonth, displayedMonth)
            populateGrid()
            UiMotionHelper.animateSharedAxisX(
                view = gridContainer,
                direction = direction,
                distanceDp = UiMotionHelper.MONTH_SLIDE_DISTANCE_DP,
                durationMs = UiMotionHelper.MONTH_SLIDE_DURATION_MS
            )
            UiMotionHelper.animateSharedAxisX(
                view = tvTitle,
                direction = direction,
                distanceDp = UiMotionHelper.MONTH_TITLE_SLIDE_DISTANCE_DP,
                durationMs = UiMotionHelper.MONTH_SLIDE_DURATION_MS
            )
            AppHaptics.perform(it, HapticEvent.SUBTLE_TICK)
        }

        populateGrid()
        root.addView(calCard)
    }

    // =========================================================================
    // MODAL: USTAWIENIA WIDGETU, MOTYWY, POWIADOMIENIA I KOPIA JSON
    // =========================================================================


    fun showDayDetailsSheet(date: LocalDate) {
        val d = activity.resources.displayMetrics.density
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

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (8 * d).toInt())
        }

        // Status zamrozenia i podsumowanie dnia
        val statusBadge = when {
            summary.isFrozen -> "Zamrożony"
            summary.isFull -> "✓ Komplet"
            summary.isDayOff -> "Dzień wolny"
            summary.isPartial -> "${summary.completedDoses}/${summary.requiredDoses}"
            else -> "0/${summary.requiredDoses}"
        }

        if (summary.isFrozen) {
            val frozenCard = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setThemedBackgroundResource(R.drawable.bg_btn_freeze_active)
                setPadding((12 * d).toInt(), (10 * d).toInt(), (12 * d).toInt(), (10 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (10 * d).toInt() }
            }
            val viaTravel = !repo.isExplicitlyFrozen(date) && repo.isTravelModeEnabled()
            frozenCard.addView(TextView(activity).apply {
                text = if (viaTravel) {
                    "Dzień zamrożony (Tryb wyjazdu)"
                } else {
                    "Ten dzień był zamrożony"
                }
                textSize = 13f
                applyDisplayHeading(bold = true)
                setTextColor(themedColor("#E0F2FE"))
            })
            frozenCard.addView(TextView(activity).apply {
                text = "Seria dni została zachowana mimo niepełnych dawek."
                textSize = 11.5f
                setTextColor(themedColor("#BAE6FD"))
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
        val takenGroup = SupleSheetUi.createGroupCard(activity, "✓ Przyjęte suplementy (${takenList.size})")
        if (takenList.isEmpty()) {
            takenGroup.addView(TextView(activity).apply {
                text = "Brak odhaczonych suplementów w tym dniu."
                textSize = 12f
                setTextColor(themedColor("#94A3B8"))
            })
        } else {
            takenList.forEachIndexed { idx, entry ->
                if (idx > 0) takenGroup.addView(SupleSheetUi.createDivider(activity))
                val row = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, (6 * d).toInt(), 0, (6 * d).toInt())
                }
                row.addView(ImageView(activity).apply {
                    layoutParams = LinearLayout.LayoutParams((24 * d).toInt(), (24 * d).toInt()).apply {
                        marginEnd = (10 * d).toInt()
                    }
                    setImageResource(SupplementIcons.drawableForIcon(entry.item.icon))
                })
                val col = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = (8 * d).toInt()
                    }
                }
                col.addView(TextView(activity).apply {
                    text = entry.item.name
                    textSize = 13.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(themedColor("#F8FAFC"))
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
                col.addView(TextView(activity).apply {
                    text = detailParts.joinToString(" • ")
                    textSize = 11f
                    setTextColor(themedColor("#A7F3D0"))
                })
                row.addView(col)
                row.addView(TextView(activity).apply {
                    text = "${entry.count}/${entry.target}"
                    textSize = 11.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(if (entry.count >= entry.target) themedColor("#34D399") else themedColor("#FBBF24"))
                    setThemedBackgroundResource(if (entry.count >= entry.target) R.drawable.bg_pill_done else R.drawable.bg_pill_amber)
                    setPadding((8 * d).toInt(), (3 * d).toInt(), (8 * d).toInt(), (3 * d).toInt())
                })
                takenGroup.addView(row)
            }
        }
        root.addView(takenGroup)

        // Sekcja 2: Czego zabraklo
        val missedGroup = SupleSheetUi.createGroupCard(activity, "○ Czego zabrakło (${missedList.size})").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        if (summary.isDayOff) {
            missedGroup.addView(TextView(activity).apply {
                text = "Dzień wolny — brak zaplanowanych dawek."
                textSize = 12f
                setTextColor(themedColor("#94A3B8"))
            })
        } else if (missedList.isEmpty()) {
            missedGroup.addView(TextView(activity).apply {
                text = "✓ Komplet — niczego nie zabrakło!"
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(themedColor("#34D399"))
            })
        } else {
            missedList.forEachIndexed { idx, entry ->
                if (idx > 0) missedGroup.addView(SupleSheetUi.createDivider(activity))
                val missing = (entry.target - entry.count).coerceAtLeast(1)
                val blocksLabel = entry.item.orderedTimeBlocks().joinToString(", ") { it.label }
                val row = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, (6 * d).toInt(), 0, (6 * d).toInt())
                }
                row.addView(ImageView(activity).apply {
                    layoutParams = LinearLayout.LayoutParams((24 * d).toInt(), (24 * d).toInt()).apply {
                        marginEnd = (10 * d).toInt()
                    }
                    setImageResource(SupplementIcons.drawableForIcon(entry.item.icon))
                })
                val col = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = (8 * d).toInt()
                    }
                }
                col.addView(TextView(activity).apply {
                    text = entry.item.name
                    textSize = 13.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(themedColor("#E2E8F0"))
                })
                col.addView(TextView(activity).apply {
                    val missWord = if (missing == 1) "brakuje 1 dawki" else "brakuje $missing dawek"
                    text = "$blocksLabel • $missWord"
                    textSize = 11f
                    setTextColor(themedColor("#94A3B8"))
                })
                row.addView(col)
                row.addView(TextView(activity).apply {
                    text = "${entry.count}/${entry.target}"
                    textSize = 11.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(themedColor("#FCA5A5"))
                    setThemedBackgroundResource(R.drawable.bg_pill_danger)
                    setPadding((8 * d).toInt(), (3 * d).toInt(), (8 * d).toInt(), (3 * d).toInt())
                })
                missedGroup.addView(row)
            }
        }
        root.addView(missedGroup)

        val waterMl = repo.getWaterIntakeMl(date)
        if (repo.getSettings().waterTrackerEnabled && waterMl > 0) {
            val goal = repo.getSettings().waterDailyGoalMl
            root.addView(TextView(activity).apply {
                text = "Nawodnienie tego dnia: $waterMl / $goal ml"
                textSize = 11.5f
                gravity = Gravity.CENTER_VERTICAL
                setTextColor(themedColor("#7DD3FC"))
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
            context = activity,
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
        val d = activity.resources.displayMetrics.density

        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (6 * d).toInt())
        }

        val group = SupleSheetUi.createGroupCard(activity, "Dawki w tym dniu")
        supplements.forEachIndexed { idx, item ->
            if (idx > 0) group.addView(SupleSheetUi.createDivider(activity))
            val target = repo.getTargetForDate(item, date)
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, (8 * d).toInt(), 0, (8 * d).toInt())
            }
            row.addView(ImageView(activity).apply {
                layoutParams = LinearLayout.LayoutParams((28 * d).toInt(), (28 * d).toInt()).apply {
                    marginEnd = (10 * d).toInt()
                }
                setImageResource(SupplementIcons.drawableForIcon(item.icon))
            })
            val tvName = TextView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                text = item.name
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(themedColor("#F8FAFC"))
            }
            val tvVal = TextView(activity).apply {
                text = "${counts[item.id]}/$target"
                textSize = 14.5f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                minWidth = (44 * d).toInt()
                setTextColor(themedColor("#38BDF8"))
            }
            val btnSize = (36 * d).toInt()
            val btnMinus = AppCompatButton(activity).apply {
                layoutParams = LinearLayout.LayoutParams(btnSize, btnSize)
                text = "−"
                setTextColor(themedColor("#F8FAFC"))
                setThemedBackgroundResource(R.drawable.bg_sheet_btn_secondary)
                setOnClickListener {
                    val cur = counts[item.id] ?: 0
                    if (cur > 0) {
                        counts[item.id] = cur - 1
                        tvVal.text = "${counts[item.id]}/$target"
                        HapticHelper.triggerClick(activity)
                    }
                }
            }
            val btnPlus = AppCompatButton(activity).apply {
                layoutParams = LinearLayout.LayoutParams(btnSize, btnSize)
                text = "+"
                setTextColor(themedColor("#041614"))
                setThemedBackgroundResource(R.drawable.bg_sheet_btn_primary)
                setOnClickListener {
                    val cur = counts[item.id] ?: 0
                    if (cur < target) {
                        counts[item.id] = cur + 1
                        tvVal.text = "${counts[item.id]}/$target"
                        HapticHelper.triggerClick(activity)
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
            context = activity,
            title = "Edycja dnia",
            subtitle = formattedDate,
            bodyView = container,
            actions = listOf(
                SheetAction("Zapisz zmiany", SheetActionStyle.PRIMARY) {
                    supplements.forEach { item ->
                        val v = counts[item.id] ?: 0
                        repo.setCount(item.id, v, date, adjustStock = (date == LocalDate.now()), recordLearningTime = false)
                    }
                    host.refreshAll()
                },
                SheetAction("Anuluj", SheetActionStyle.SECONDARY)
            ),
            titleIconRes = R.drawable.ic_ui_edit,
            titleIconTintHex = "#34D399"
        ).show()
    }

    fun showWeeklySummaryDialog() {
        val d = activity.resources.displayMetrics.density
        val report = repo.getWeeklySummaryReport()

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (6 * d).toInt())
        }

        val ringCard = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setThemedBackgroundResource(R.drawable.bg_bento_card_accent)
            setPadding((16 * d).toInt(), (14 * d).toInt(), (16 * d).toInt(), (14 * d).toInt())
        }
        val bigRing = MiniPercentRingView(activity).apply {
            layoutParams = LinearLayout.LayoutParams((82 * d).toInt(), (82 * d).toInt()).apply {
                marginEnd = (16 * d).toInt()
            }
            setPercent(report.regularityPercent, "7 dni")
        }
        ringCard.addView(bigRing)
        val ringTextCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        ringTextCol.addView(TextView(activity).apply {
            text = when {
                report.regularityPercent >= 90 -> "Świetna regularność!"
                report.regularityPercent >= 70 -> "Dobre tempo w tym tygodniu"
                report.activeDaysCount == 0 -> "Brak aktywnych dni"
                else -> "Warto podkręcić regularność"
            }
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(themedColor("#F8FAFC"))
        })
        val freezeNote = if (report.frozenDaysCount > 0) " • ${report.frozenDaysCount} zamr." else ""
        ringTextCol.addView(TextView(activity).apply {
            text = "Pełne dni (100%): ${report.fullDaysCount}/${report.activeDaysCount}$freezeNote"
            textSize = 12f
            setTextColor(themedColor("#BAE6FD"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (3 * d).toInt() }
        })
        ringCard.addView(ringTextCol)
        root.addView(ringCard)

        val statsRow = LinearLayout(activity).apply {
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
            return LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = (marginStartDp * d).toInt()
                    marginEnd = (marginEndDp * d).toInt()
                }
                setThemedBackgroundResource(R.drawable.bg_bento_card)
                setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
                addView(TextView(activity).apply {
                    text = label
                    textSize = 11f
                    setTextColor(themedColor("#94A3B8"))
                })
                addView(TextView(activity).apply {
                    text = value
                    textSize = 18f
                    gravity = Gravity.CENTER_VERTICAL
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(themedColor("#F8FAFC"))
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

        val missedCard = SupleSheetUi.createGroupCard(activity, "Na co zwrócić uwagę").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (10 * d).toInt() }
        }
        missedCard.addView(TextView(activity).apply {
            text = if (report.mostMissedName != null && report.mostMissedCount > 0) {
                "Najczęściej uciekało: ${report.mostMissedName} (${report.mostMissedCount}× w ostatnich 7 dniach)"
            } else if (report.activeDaysCount == 0) {
                "Brak aktywnych dni do oceny w tym tygodniu."
            } else {
                "Zero pominiętych dawek — kompletny tydzień! ✓"
            }
            textSize = 13f
            setTextColor(if (report.mostMissedCount > 0) themedColor("#FDE68A") else themedColor("#34D399"))
        })
        root.addView(missedCard)

        if (report.avgWaterMl > 0) {
            val waterCard = SupleSheetUi.createGroupCard(activity, "Nawodnienie (7 dni)").apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (10 * d).toInt() }
            }
            val goalMl = repo.getSettings().waterDailyGoalMl
            waterCard.addView(TextView(activity).apply {
                text = "Średnio wypijano: ${report.avgWaterMl} ml / dzień (cel: $goalMl ml)"
                textSize = 13f
                gravity = Gravity.CENTER_VERTICAL
                setTextColor(themedColor("#7DD3FC"))
                SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_water, "#38BDF8", sizeDp = 14, paddingDp = 6)
            })
            root.addView(waterCard)
        }

        SupleSheetUi.createSheet(
            context = activity,
            title = "Raport 7 dni",
            subtitle = "Podsumowanie regularności",
            bodyView = root,
            actions = listOf(
                SheetAction("OK", SheetActionStyle.PRIMARY),
                SheetAction("Wyślij testowy push", SheetActionStyle.SECONDARY) {
                    host.ensureNotificationPermissionIfNeeded()
                    val sent = NotificationHelper.showWeeklySummary(activity)
                    Toast.makeText(
                        activity,
                        if (sent) "Wysłano podsumowanie na pasek powiadomień ✓" else "Włącz zgodę na powiadomienia dla SupleWidget",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            ),
            titleIconRes = R.drawable.ic_ui_chart,
            titleIconTintHex = "#34D399"
        ).show()
    }


}
