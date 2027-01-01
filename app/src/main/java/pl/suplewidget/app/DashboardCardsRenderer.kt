package pl.suplewidget.app

import android.content.ClipData
import android.content.res.ColorStateList
import android.os.Build
import android.text.Layout
import android.text.TextUtils
import android.view.DragEvent
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.widget.AppCompatButton
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import java.time.LocalDate

internal class DashboardCardsRenderer(
    private val host: MainUiHost
) {
    private val activity get() = host.activity
    private val repo get() = host.repo

    fun renderGroupCheckInBar(panelGroupCheckIn: LinearLayout, groupCheckInButtonsContainer: LinearLayout, today: LocalDate) {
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
        val d = activity.resources.displayMetrics.density
        val nextPendingBlock = statuses.firstOrNull { !it.isCompleted }?.block

        statuses.forEachIndexed { idx, status ->
            val isNext = status.block == nextPendingBlock
            val bgRes = when {
                status.isCompleted -> R.drawable.bg_group_chip_done
                isNext -> R.drawable.bg_group_chip_next
                else -> R.drawable.bg_group_chip_pending
            }

            val chip = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = (6 * d).toInt()
                }
                setThemedBackgroundResource(bgRes)
                setPadding((8 * d).toInt(), (8 * d).toInt(), (8 * d).toInt(), (8 * d).toInt())
                setOnClickListener {
                    if (status.isCompleted) {
                        repo.undoTimeBlock(status.block, today)
                        AppHaptics.perform(it, HapticEvent.SUBTLE_TICK)
                        Toast.makeText(
                            activity,
                            "Cofnięto: ${status.block.label}",
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        val updatedIds = repo.checkInTimeBlock(status.block, today)
                        AppHaptics.perform(it, HapticEvent.DOSE_CHECK)
                        updatedIds.forEach {
                            NotificationHelper.cancelAllForSupplement(activity, it)
                        }
                        AlarmScheduler.scheduleAll(activity)
                        Toast.makeText(
                            activity,
                            "Zaliczono: ${status.block.label} ✓",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    host.refreshAll()
                }
            }

            val blockTintHex = when {
                status.isCompleted -> "#34D399"
                isNext -> "#F8FAFC"
                else -> "#CBD5E1"
            }
            chip.addView(TextView(activity).apply {
                text = status.block.shortLabel
                textSize = 12f
                gravity = Gravity.CENTER_VERTICAL
                applyDisplayHeading(bold = true)
                setTextColor(themedColor(blockTintHex))
                SupleSheetUi.setCompoundIconStart(
                    this,
                    timeBlockIconRes(status.block),
                    blockTintHex,
                    sizeDp = 12,
                    paddingDp = 4
                )
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })

            chip.addView(TextView(activity).apply {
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
                applyTabularNumbers(bold = false)
                setTextColor(
                    when {
                        status.isCompleted -> themedColor("#6EE7B7")
                        isNext -> themedColor("#38BDF8")
                        else -> themedColor("#94A3B8")
                    }
                )
                maxLines = 1
            })

            groupCheckInButtonsContainer.addView(chip)
        }
    }

    // =========================================================================
    // 2x2 FLUID BENTO GRID (SIATKA 2-KOLUMNOWA O RÓWNEJ WYSOKOŚCI WIERSZA)
    // =========================================================================

    fun renderBentoSupplements(bentoGridContainer: LinearLayout, today: LocalDate) {
        val previousPositions = UiMotionHelper.captureCardPositions(bentoGridContainer, CARD_TAG_PREFIX)
        bentoGridContainer.removeAllViews()
        val supplements = repo.getSupplements()
        val totalCount = supplements.size
        val d = activity.resources.displayMetrics.density

        if (supplements.isEmpty()) {
            renderOnboardingWelcomeCard(bentoGridContainer)
            return
        }

        val groupedRows = groupSupplementsIntoRows(supplements)
        var widgetDividerShown = false

        groupedRows.forEachIndexed { rowIdx, rowItems ->
            // Linia podzialu: kafelki 1-4 trafiaja na widget, reszta bez limitu ponizej
            val firstIdx = rowItems.first().index
            if (!widgetDividerShown && firstIdx >= SupplementRepository.WIDGET_MAX_SLOTS && totalCount > SupplementRepository.WIDGET_MAX_SLOTS) {
                widgetDividerShown = true
                val dividerRow = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        topMargin = (14 * d).toInt()
                        bottomMargin = (4 * d).toInt()
                    }
                }
                dividerRow.addView(View(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(0, (1 * d).toInt(), 1f)
                    setBackgroundColor(AppUiPalette.current.divider)
                })
                dividerRow.addView(TextView(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        marginStart = (8 * d).toInt()
                        marginEnd = (8 * d).toInt()
                    }
                    text = "NA WIDGECIE (1–4) ▲ / W APLIKACJI ▼"
                    textSize = 9.5f
                    applyDisplayHeading(bold = true)
                    setTextColor(themedColor("#94A3B8"))
                    setThemedBackgroundResource(R.drawable.bg_pill_neutral)
                    setPadding((9 * d).toInt(), (3 * d).toInt(), (9 * d).toInt(), (3 * d).toInt())
                })
                dividerRow.addView(View(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(0, (1 * d).toInt(), 1f)
                    setBackgroundColor(AppUiPalette.current.divider)
                })
                bentoGridContainer.addView(dividerRow)
            }

            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                isBaselineAligned = false
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (rowIdx > 0) topMargin = (10 * d).toInt()
                }
            }

            rowItems.forEachIndexed { colIdx, indexedItem ->
                val card = buildBentoCard(
                    item = indexedItem.value,
                    index = indexedItem.index,
                    totalCount = totalCount,
                    today = today,
                    isLeft = colIdx == 0
                )
                card.tag = "$CARD_TAG_PREFIX${indexedItem.value.id}"
                row.addView(card)
            }
            if (rowItems.size == 1) {
                // Pusta kolumna zachowujaca jednolita szerokosc kafelka w siatce 2-kolumnowej
                row.addView(View(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(0, 1, 1f).apply {
                        marginStart = (5 * d).toInt()
                    }
                    visibility = View.INVISIBLE
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                })
            }
            bentoGridContainer.addView(row)
        }

        if (totalCount > 1) {
            bentoGridContainer.addView(TextView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (9 * d).toInt() }
                text = "Przytrzymaj i przeciągnij kartę, aby zmienić kolejność na widgecie"
                textSize = 10.5f
                gravity = Gravity.CENTER
                setTextColor(themedColor("#64748B"))
            })
        }

        UiMotionHelper.animateCardsFromCapturedPositions(
            container = bentoGridContainer,
            previousPositions = previousPositions,
            tagPrefix = CARD_TAG_PREFIX,
            durationMs = UiMotionHelper.BENTO_REORDER_DURATION_MS
        )
    }

    private fun renderOnboardingWelcomeCard(bentoGridContainer: LinearLayout) {
        val d = activity.resources.displayMetrics.density
        val welcomeCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setThemedBackgroundResource(R.drawable.bg_obsidian_welcome_card)
            setPadding((16 * d).toInt(), (16 * d).toInt(), (16 * d).toInt(), (16 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        welcomeCard.addView(TextView(activity).apply {
            text = "SZYBKI START"
            textSize = 10f
            gravity = Gravity.CENTER_VERTICAL
            applyDisplayHeading(bold = true)
            setTextColor(themedColor("#34D399"))
            setThemedBackgroundResource(R.drawable.bg_version_badge)
            setPadding((9 * d).toInt(), (3 * d).toInt(), (9 * d).toInt(), (3 * d).toInt())
            SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_sparkles, "#34D399", sizeDp = 12, paddingDp = 4)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        })

        welcomeCard.addView(TextView(activity).apply {
            text = "Wybierz zestaw startowy"
            textSize = 19f
            applyDisplayHeading(bold = true)
            setTextColor(themedColor("#F8FAFC"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (10 * d).toInt() }
        })

        welcomeCard.addView(TextView(activity).apply {
            text = "Włącz gotowy szablon jednym kliknięciem (później możesz dowolnie edytować i usuwać pozycje) albo dodaj własny suplement ze skanerem EAN."
            textSize = 12f
            setLineSpacing(2 * d, 1.0f)
            setTextColor(themedColor("#94A3B8"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (4 * d).toInt(); bottomMargin = (12 * d).toInt() }
        })

        StarterTemplates.ALL.forEachIndexed { idx, tpl ->
            val tplCard = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setThemedBackgroundResource(R.drawable.bg_obsidian_template_card)
                setPadding((12 * d).toInt(), (11 * d).toInt(), (12 * d).toInt(), (11 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (idx > 0) topMargin = (9 * d).toInt()
                }
                setOnClickListener {
                    repo.applyStarterTemplate(tpl)
                    HapticHelper.triggerClick(activity)
                    AlarmScheduler.scheduleAll(activity)
                    host.refreshAll()
                    Toast.makeText(
                        activity,
                        "Włączono zestaw „${tpl.title}” ✓",
                        Toast.LENGTH_SHORT
                    ).show()
                    host.maybePromptNotificationPermissionAfterFirstSupplement()
                }
            }

            val (tplIconRes, tplTintHex) = when (tpl.id) {
                "health_base" -> Pair(R.drawable.ic_ui_shield, "#34D399")
                "training_pack" -> Pair(R.drawable.ic_ui_bolt, "#FBBF24")
                "sleep_recovery" -> Pair(R.drawable.ic_ui_sparkles, "#A78BFA")
                else -> Pair(R.drawable.ic_ui_pill, "#38BDF8")
            }
            tplCard.addView(FrameLayout(activity).apply {
                layoutParams = LinearLayout.LayoutParams((38 * d).toInt(), (38 * d).toInt()).apply {
                    marginEnd = (11 * d).toInt()
                }
                setThemedBackgroundResource(R.drawable.bg_bento_icon_badge)
                addView(ImageView(activity).apply {
                    layoutParams = FrameLayout.LayoutParams((20 * d).toInt(), (20 * d).toInt(), Gravity.CENTER)
                    setImageResource(tplIconRes)
                    ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(themedColor(tplTintHex)))
                })
            })

            val txtCol = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = (8 * d).toInt()
                }
            }
            txtCol.addView(TextView(activity).apply {
                text = tpl.title
                textSize = 14f
                applyDisplayHeading(bold = true)
                setTextColor(themedColor("#F8FAFC"))
            })
            txtCol.addView(TextView(activity).apply {
                text = tpl.summary
                textSize = 11f
                setLineSpacing(1.5f * d, 1.0f)
                setTextColor(themedColor("#94A3B8"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (2 * d).toInt() }
            })
            tplCard.addView(txtCol)

            tplCard.addView(TextView(activity).apply {
                text = "Włącz ›"
                textSize = 11f
                applyDisplayHeading(bold = true)
                setTextColor(themedColor("#34D399"))
                setThemedBackgroundResource(R.drawable.bg_version_badge)
                setPadding((8 * d).toInt(), (4 * d).toInt(), (8 * d).toInt(), (4 * d).toInt())
            })

            welcomeCard.addView(tplCard)
        }

        welcomeCard.addView(AppCompatButton(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (14 * d).toInt() }
            minHeight = (44 * d).toInt()
            minimumHeight = (44 * d).toInt()
            setPadding((14 * d).toInt(), (10 * d).toInt(), (14 * d).toInt(), (10 * d).toInt())
            text = "+ Dodaj własny ręcznie"
            textSize = 13f
            isAllCaps = false
            applyDisplayHeading(bold = true)
            setTextColor(themedColor("#E2E8F0"))
            setThemedBackgroundResource(R.drawable.bg_sheet_btn_secondary)
            setOnClickListener {
                host.showSupplementEditor(null, anchorView = it)
            }
        })

        bentoGridContainer.addView(welcomeCard)
    }

    private fun buildBentoCard(
        item: SupplementItem,
        index: Int,
        totalCount: Int,
        today: LocalDate,
        isLeft: Boolean
    ): View {
        val d = activity.resources.displayMetrics.density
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

        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.MATCH_PARENT,
                1f
            ).apply {
                if (isLeft) marginEnd = (5 * d).toInt() else marginStart = (5 * d).toInt()
            }
            setThemedBackgroundResource(bgRes)
            val padH = (11 * d).toInt()
            val padV = (11 * d).toInt()
            setPadding(padH, padV, padH, padV)
            alpha = if (activeToday) 1f else 0.58f
            UiMotionHelper.attachSpringPress(this, pressedScale = UiMotionHelper.SPRING_SCALE_CARD)
            setOnClickListener {
                if (!activeToday) return@setOnClickListener
                if (target > 1) {
                    if (count < target) {
                        val updated = repo.setCount(item.id, count + 1, today)
                        AppHaptics.perform(it, HapticEvent.DOSE_CHECK)
                        NotificationHelper.cancelAllForSupplement(activity, item.id)
                        AlarmScheduler.scheduleAll(activity)
                        host.refreshAll()
                        if (updated < target) {
                            Toast.makeText(
                                activity,
                                "${item.name}: potwierdzono $updated/$target (zostało ${target - updated}×)",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    } else {
                        Toast.makeText(
                            activity,
                            "${item.name}: komplet $target/$target ✓ (stuknij dawkę, aby cofnąć)",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                } else {
                    val willUndo = count >= 1
                    repo.cycleDose(item.id, today)
                    AppHaptics.perform(it, if (willUndo) HapticEvent.SUBTLE_TICK else HapticEvent.DOSE_CHECK)
                    if (!willUndo) {
                        NotificationHelper.cancelAllForSupplement(activity, item.id)
                    }
                    AlarmScheduler.scheduleAll(activity)
                    host.refreshAll()
                }
            }
            if (totalCount > 1) {
                setOnLongClickListener { v ->
                    AppHaptics.perform(v, HapticEvent.SUBTLE_TICK)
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
                                v.setThemedBackgroundResource(R.drawable.bg_tile_drop_target)
                                v.animate().scaleX(1.03f).scaleY(1.03f).setDuration(110).start()
                            }
                            true
                        }
                        DragEvent.ACTION_DRAG_EXITED -> {
                            v.setThemedBackgroundResource(bgRes)
                            v.animate().scaleX(1f).scaleY(1f).setDuration(110).start()
                            true
                        }
                        DragEvent.ACTION_DROP -> {
                            v.setThemedBackgroundResource(bgRes)
                            v.scaleX = 1f
                            v.scaleY = 1f
                            val droppedId = draggedId
                                ?: event.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
                            if (droppedId != null && droppedId != item.id) {
                                if (repo.moveSupplementToIndex(droppedId, index)) {
                                    HapticHelper.triggerClick(activity)
                                    host.refreshAll()
                                }
                            }
                            true
                        }
                        DragEvent.ACTION_DRAG_ENDED -> {
                            v.setThemedBackgroundResource(bgRes)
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

        val isMultiBundle = item.isMultiItemBundle()
        val cycleInfo = item.cyclePhaseOn(today)
        val singleSub = if (!isMultiBundle) item.bundledItems.singleOrNull() else null

        // 1. Czysty gorny wiersz: [Ikona 30dp] [Spacer] [opc. ● TERAZ] [✎ 34dp] — zero spadania olowka, zero badge'a 4w1
        val topRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        topRow.addView(ImageView(activity).apply {
            layoutParams = LinearLayout.LayoutParams((30 * d).toInt(), (30 * d).toInt())
            setImageResource(SupplementIcons.drawableForIcon(item.icon))
        })

        topRow.addView(View(activity).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        })

        if (showDueGlow) {
            val duePill = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setThemedBackgroundResource(R.drawable.bg_due_now_pill)
                setPadding((6 * d).toInt(), (3 * d).toInt(), (7 * d).toInt(), (3 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (5 * d).toInt() }
            }
            val dotAnim = ProgressBar(activity).apply {
                layoutParams = LinearLayout.LayoutParams((9 * d).toInt(), (9 * d).toInt()).apply {
                    marginEnd = (3 * d).toInt()
                }
                isIndeterminate = true
                indeterminateDrawable = ContextCompat.getDrawable(activity, R.drawable.avd_due_pulse_dot)
                background = null
            }
            duePill.addView(dotAnim)
            duePill.addView(TextView(activity).apply {
                text = "TERAZ"
                textSize = 9.5f
                applyDisplayHeading(bold = true)
                setTextColor(themedColor("#1C1003"))
                maxLines = 1
                includeFontPadding = false
            })
            topRow.addView(duePill)
        }

        val btnEdit = FrameLayout(activity).apply {
            layoutParams = LinearLayout.LayoutParams((34 * d).toInt(), (34 * d).toInt())
            setThemedBackgroundResource(R.drawable.bg_circle_btn)
            contentDescription = "Edytuj ${item.name}"
            addView(ImageView(activity).apply {
                layoutParams = FrameLayout.LayoutParams((15 * d).toInt(), (15 * d).toInt(), Gravity.CENTER)
                setImageResource(R.drawable.ic_ui_edit)
                ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(themedColor("#94A3B8")))
            })
            setOnClickListener {
                AppHaptics.perform(it, HapticEvent.SUBTLE_TICK)
                host.showSupplementEditor(item, anchorView = it)
            }
        }
        topRow.addView(btnEdit)
        card.addView(topRow)

        // 2. Tytul kafelka pod gornym paskiem
        card.addView(TextView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (7 * d).toInt() }
            text = formatCardSubtitleClean(item.name)
            textSize = 15f
            applyDisplayHeading(bold = true)
            setTextColor(themedColor("#F8FAFC"))
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                breakStrategy = Layout.BREAK_STRATEGY_SIMPLE
            }
        })

        // 3. Zwiezly podtytul: dla pakietu klikalna linia "4 składniki • Rano/Wieczór ▾" -> okno rozwijane z kafelka;
        //    dla pojedynczego suplementu pora i dawka + maks. 1–2 linie nazwy produktu
        if (isMultiBundle) {
            card.addView(TextView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (2 * d).toInt() }
                setPadding(0, (2 * d).toInt(), 0, (2 * d).toInt())
                text = formatBundleSummaryLine(item)
                textSize = 11.5f
                setTextColor(if (isDone) themedColor("#A7F3D0") else themedColor("#CBD5E1"))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setOnClickListener {
                    AppHaptics.perform(it, HapticEvent.SUBTLE_TICK)
                    host.showBundleContentsDialog(item, anchorView = card)
                }
            })
            if (!activeToday) {
                card.addView(TextView(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    text = cleanCycleOrOffDayLabel(cycleInfo)
                    textSize = 10.5f
                    setTextColor(themedColor("#94A3B8"))
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
            }
        } else {
            card.addView(TextView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (3 * d).toInt() }
                text = formatSingleSupplementSubtitle(item, activeToday, cycleInfo)
                textSize = 11.5f
                setTextColor(if (isDone) themedColor("#A7F3D0") else themedColor("#CBD5E1"))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            val productName = singleSub?.name?.trim().orEmpty()
            if (activeToday && productName.isNotBlank() && !productName.equals(item.name.trim(), ignoreCase = true)) {
                card.addView(TextView(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (2 * d).toInt() }
                    text = formatCardSubtitleClean(productName)
                    textSize = 11f
                    setTextColor(themedColor("#94A3B8"))
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        breakStrategy = Layout.BREAK_STRATEGY_SIMPLE
                    }
                })
            }
        }

        // 4. Kompaktowy wskaznik najnizszego krytycznego zapasu: "Zapas: 24 szt." z ikona ic_ui_package
        val lowStockLabel = formatCompactLowStockPill(item)
        if (lowStockLabel != null) {
            card.addView(TextView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (6 * d).toInt() }
                text = lowStockLabel
                textSize = 10.5f
                gravity = Gravity.CENTER_VERTICAL
                applyTabularNumbers(bold = true)
                setTextColor(themedColor("#FDE68A"))
                setThemedBackgroundResource(R.drawable.bg_pill_amber)
                setPadding((8 * d).toInt(), (3 * d).toInt(), (9 * d).toInt(), (3 * d).toInt())
                SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_package, "#FBBF24", sizeDp = 12, paddingDp = 4)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setOnClickListener {
                    AppHaptics.perform(it, HapticEvent.SUBTLE_TICK)
                    host.scrollToStockPanel()
                }
            })
        }

        // 5. Elastyczny spacer dopychajacy pasek postepu i pionowe przyciski dawek do samego dolu kafelka
        card.addView(View(activity).apply {
            layoutParams = LinearLayout.LayoutParams(1, 0, 1f)
        })

        // 6. Subtelny, cienki pasek postepu (3 dp)
        val pct = if (target <= 0) 100 else ((count * 100) / target).coerceIn(0, 100)
        val progBar = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (3 * d).toInt()
            ).apply { topMargin = (8 * d).toInt() }
            max = 100
            progress = pct
            progressDrawable = ContextCompat.getDrawable(
                activity,
                when {
                    isDone -> R.drawable.progress_fluid_emerald
                    isPartial -> R.drawable.progress_fluid_amber
                    else -> R.drawable.progress_fluid_cyan
                }
            )?.mutate()
        }
        card.addView(progBar)

        // 7. Pionowe przyciski dawek na cala szerokosc kafelka (min. 42 dp wysokosci)
        val dosesBox = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (6 * d).toInt() }
        }

        if (!activeToday) {
            dosesBox.addView(TextView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                minHeight = (40 * d).toInt()
                minimumHeight = (40 * d).toInt()
                gravity = Gravity.CENTER
                text = cleanCycleOrOffDayLabel(cycleInfo)
                textSize = 11f
                applyDisplayHeading(bold = true)
                setTextColor(themedColor("#94A3B8"))
                setThemedBackgroundResource(R.drawable.bg_pill_neutral)
                setPadding((8 * d).toInt(), (7 * d).toInt(), (8 * d).toInt(), (7 * d).toInt())
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
        } else if (target <= 2) {
            val safeTarget = target.coerceAtLeast(1)
            for (doseIdx in 0 until safeTarget) {
                val confirmed = doseIdx < count
                val isNextToConfirm = doseIdx == count
                val takenAt = if (confirmed) repo.getDoseTimeLabel(item.id, doseIdx, today) else null
                val resolvedReminder = if (!confirmed) repo.getResolvedReminder(item, doseIdx, today) else null

                val btnLabel = formatVerticalDoseButtonLabel(
                    item = item,
                    doseIndex = doseIdx,
                    target = safeTarget,
                    confirmed = confirmed,
                    takenAt = takenAt,
                    resolvedReminder = resolvedReminder
                )
                val btnBg = when {
                    confirmed -> R.drawable.bg_group_chip_done
                    isNextToConfirm -> R.drawable.bg_sheet_btn_secondary
                    else -> R.drawable.bg_group_chip_pending
                }
                val btnTextColor = when {
                    confirmed -> "#68C9A6"
                    isNextToConfirm -> "#F1F5F9"
                    else -> "#94A3B8"
                }

                val doseBtn = TextView(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        if (doseIdx > 0) topMargin = (6 * d).toInt()
                    }
                    minHeight = (42 * d).toInt()
                    minimumHeight = (42 * d).toInt()
                    gravity = Gravity.CENTER
                    setPadding((8 * d).toInt(), (8 * d).toInt(), (8 * d).toInt(), (8 * d).toInt())
                    text = btnLabel
                    textSize = 11.5f
                    applyTabularNumbers(bold = true)
                    setTextColor(themedColor(btnTextColor))
                    setThemedBackgroundResource(btnBg)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    UiMotionHelper.attachSpringPress(this, pressedScale = 0.96f)
                    setOnClickListener {
                        if (confirmed) {
                            repo.setCount(item.id, doseIdx, today)
                            AppHaptics.perform(it, HapticEvent.SUBTLE_TICK)
                            AlarmScheduler.scheduleAll(activity)
                            host.refreshAll()
                        } else {
                            val newCount = (count + 1).coerceAtMost(safeTarget)
                            repo.setCount(item.id, newCount, today)
                            AppHaptics.perform(it, HapticEvent.DOSE_CHECK)
                            NotificationHelper.cancelAllForSupplement(activity, item.id)
                            AlarmScheduler.scheduleAll(activity)
                            host.refreshAll()
                        }
                    }
                }
                dosesBox.addView(doseBtn)
            }
        } else {
            // Bezpieczny kompaktowy fallback dla suplementow wieloporcjowych (> 2 dawki dziennie)
            val multiRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            val nextRem = if (!isDone) repo.getResolvedReminder(item, count, today) else null
            val lastTaken = if (isDone) repo.getLastDoseTimeLabel(item.id, today) else null
            val mainLabel = if (isDone) {
                if (!lastTaken.isNullOrBlank()) "✓ $count/$target • $lastTaken" else "✓ $count/$target"
            } else {
                val timePart = nextRem?.let { " • ${if (it.isLearned) "~" else ""}${it.formattedHabitTime()}" }.orEmpty()
                "○ ${count + 1}/$target • ${resolveDoseBlockLabel(item, count)}$timePart"
            }
            multiRow.addView(TextView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                minHeight = (42 * d).toInt()
                minimumHeight = (42 * d).toInt()
                gravity = Gravity.CENTER
                setPadding((8 * d).toInt(), (8 * d).toInt(), (8 * d).toInt(), (8 * d).toInt())
                text = mainLabel
                textSize = 11f
                applyTabularNumbers(bold = true)
                setTextColor(themedColor(if (isDone) "#68C9A6" else "#F1F5F9"))
                setThemedBackgroundResource(if (isDone) R.drawable.bg_group_chip_done else R.drawable.bg_sheet_btn_secondary)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                UiMotionHelper.attachSpringPress(this, pressedScale = 0.96f)
                setOnClickListener {
                    if (isDone) {
                        repo.setCount(item.id, (count - 1).coerceAtLeast(0), today)
                        AppHaptics.perform(it, HapticEvent.SUBTLE_TICK)
                    } else {
                        repo.setCount(item.id, (count + 1).coerceAtMost(target), today)
                        AppHaptics.perform(it, HapticEvent.DOSE_CHECK)
                        NotificationHelper.cancelAllForSupplement(activity, item.id)
                    }
                    AlarmScheduler.scheduleAll(activity)
                    host.refreshAll()
                }
            })
            if (count > 0) {
                multiRow.addView(TextView(activity).apply {
                    layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (42 * d).toInt()).apply {
                        marginStart = (5 * d).toInt()
                    }
                    gravity = Gravity.CENTER
                    text = "−"
                    textSize = 16f
                    applyDisplayHeading(bold = true)
                    setTextColor(themedColor("#CBD5E1"))
                    setThemedBackgroundResource(R.drawable.bg_sheet_btn_secondary)
                    setOnClickListener {
                        repo.setCount(item.id, (count - 1).coerceAtLeast(0), today)
                        AppHaptics.perform(it, HapticEvent.SUBTLE_TICK)
                        AlarmScheduler.scheduleAll(activity)
                        host.refreshAll()
                    }
                })
            }
            dosesBox.addView(multiRow)
        }
        card.addView(dosesBox)

        if (!showDueGlow) return card

        // Opakuj karte w FrameLayout, aby nalozony OLED promien swietlny obejmowal cala ramke o pelnej wysokosci wiersza
        val cardLp = card.layoutParams
        val wrapper = FrameLayout(activity).apply {
            layoutParams = cardLp
        }
        card.layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )
        wrapper.addView(card)
        wrapper.addView(
            DueEdgeGlowView(activity).apply {
                cornerRadiusDp = activity.resources.getDimension(R.dimen.radius_card) / d
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }
        )
        return wrapper
    }

    // =========================================================================
    // KONTROLA ZAPASOW W OPAKOWANIU
    // =========================================================================

    fun renderStockPanel(panelStockCard: LinearLayout, stockGridContainer: LinearLayout, tvStockEmptyHint: TextView) {
        stockGridContainer.removeAllViews()
        val d = activity.resources.displayMetrics.density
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
                stockGridContainer.addView(SupleSheetUi.createDivider(activity))
            }

            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                setPadding(0, (7 * d).toInt(), 0, (7 * d).toInt())
                setOnClickListener { host.showQuickStockRefillDialog(entry) }
            }

            val topLine = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            topLine.addView(ImageView(activity).apply {
                layoutParams = LinearLayout.LayoutParams((18 * d).toInt(), (18 * d).toInt()).apply {
                    marginEnd = (8 * d).toInt()
                }
                setImageResource(SupplementIcons.drawableForIcon(entry.icon))
            })
            topLine.addView(TextView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = (10 * d).toInt()
                }
                text = entry.label
                textSize = 12.5f
                applyDisplayHeading(bold = true)
                setTextColor(themedColor("#F1F5F9"))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            topLine.addView(TextView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                text = "${entry.remaining}/${entry.capacity} • ${entry.percent}%"
                textSize = 11.5f
                applyTabularNumbers(bold = true)
                setTextColor(if (entry.isLow) themedColor("#F59E0B") else themedColor("#68C9A6"))
                maxLines = 1
            })
            row.addView(topLine)

            row.addView(ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (4 * d).toInt()
                ).apply { topMargin = (5 * d).toInt() }
                max = 100
                progress = entry.percent
                progressDrawable = ContextCompat.getDrawable(
                    activity,
                    if (entry.isLow) R.drawable.progress_fluid_amber else R.drawable.progress_fluid_emerald
                )?.mutate()
            })

            stockGridContainer.addView(row)
        }
    }

    companion object {
        const val CARD_TAG_PREFIX = "sup_card_"

        private val TRAILING_SINGLE_TOKEN_REGEX = Regex("(?<=\\S) (\\p{L})(?=\\s|$)")
        private val NUMBER_UNIT_REGEX = Regex("(\\d) ([a-zA-Zµμ]{1,3})(?=\\s|\\)|$)")
        private val LEADING_NON_TEXT_PREFIX_REGEX = Regex("^[^\\p{L}\\d]+")

        fun timeBlockIconRes(block: TimeOfDayBlock): Int = when (block) {
            TimeOfDayBlock.MORNING -> R.drawable.ic_ui_sun
            TimeOfDayBlock.POST_WORKOUT -> R.drawable.ic_ui_bolt
            TimeOfDayBlock.EVENING -> R.drawable.ic_ui_moon
        }

        fun formatPolishIngredientsCount(count: Int): String {
            val safe = count.coerceAtLeast(0)
            val noun = when {
                safe == 1 -> "składnik"
                safe % 10 in 2..4 && safe % 100 !in 12..14 -> "składniki"
                else -> "składników"
            }
            return "$safe $noun"
        }

        /**
         * Zwięzła, jednoliniowa etykieta podsumowania zestawu dla wąskiej karty 2-kolumnowej,
         * np. „4 składniki • Rano/Wieczór ▾”.
         */
        fun formatBundleSummaryLine(item: SupplementItem): String {
            val countPart = formatPolishIngredientsCount(item.bundledItems.size)
            val blocksPart = item.orderedTimeBlocks().joinToString("/") { it.shortLabel }
            return "$countPart • $blocksPart ▾"
        }

        /**
         * Wybiera najniższy krytyczny stan zapasu (w sztukach/porcjach) spośród suplementu głównego
         * oraz wszystkich składników zestawu, które przekroczyły próg niskiego zapasu.
         */
        fun resolveLowestCriticalStock(item: SupplementItem): Int? {
            val dailyNeed = item.targetPerDay.coerceAtLeast(1)
            val candidates = mutableListOf<Int>()
            if (item.stockEnabled && item.stockRemaining <= dailyNeed * item.lowStockDays) {
                candidates.add(item.stockRemaining.coerceAtLeast(0))
            }
            item.bundledItems.forEach { sub ->
                if (sub.isLowStock(dailyNeed, item.lowStockDays)) {
                    candidates.add(sub.stockRemaining.coerceAtLeast(0))
                }
            }
            return candidates.minOrNull()
        }

        /**
         * Krótka, jednoliniowa pigułka niskiego zapasu do karty 2-kolumnowej: „Zapas: 24 szt.”.
         */
        fun formatCompactLowStockPill(item: SupplementItem): String? {
            val lowest = resolveLowestCriticalStock(item) ?: return null
            return "Zapas: $lowest szt."
        }

        fun cleanCycleOrOffDayLabel(cycleInfo: CyclePhaseInfo): String {
            if (!cycleInfo.isOnPhase) {
                val cleaned = LEADING_NON_TEXT_PREFIX_REGEX.replace(cycleInfo.shortBadge, "").trim()
                if (cleaned.isNotEmpty()) return cleaned
            }
            return "Dzień wolny"
        }

        private val REDUNDANT_DAILY_WORD_REGEX = Regex(
            """(?i)(?:^|\s+|(?<=[(\[]))(?:dziennie|na\s+dob[eę]|na\s+dzie[nń]|/\s*dzie[nń]|daily|per\s+day)(?=\s|$|[)\],•/;])"""
        )
        private val EMPTY_PARENS_REGEX = Regex("""\(\s*\)""")
        private val SPACE_BEFORE_CLOSE_PAREN_REGEX = Regex("""\s+\)""")
        private val MULTI_SPACE_REGEX = Regex("""\s{2,}""")

        /**
         * Skraca nadmiarowe dopiski typu „dziennie” / „na dobę” w wąskiej 2-kolumnowej karcie
         * (np. „1 porcja (5 g dziennie)” -> „1 porcja (5 g)”), aby opis nie urywał się w pół słowa.
         */
        fun formatConciseCardDoseText(raw: String): String {
            if (raw.isBlank()) return ""
            var cleaned = LEADING_NON_TEXT_PREFIX_REGEX.replace(raw.trim(), "").trim().ifEmpty { raw.trim() }
            cleaned = REDUNDANT_DAILY_WORD_REGEX.replace(cleaned, "")
            cleaned = SPACE_BEFORE_CLOSE_PAREN_REGEX.replace(cleaned, ")")
            cleaned = EMPTY_PARENS_REGEX.replace(cleaned, "")
            cleaned = MULTI_SPACE_REGEX.replace(cleaned, " ").trim()
            return cleaned
        }

        fun formatSingleSupplementSubtitle(
            item: SupplementItem,
            activeToday: Boolean,
            cycleInfo: CyclePhaseInfo
        ): String {
            if (!activeToday) {
                return cleanCycleOrOffDayLabel(cycleInfo)
            }
            val singleSub = item.bundledItems.singleOrNull()
            val blocks = item.orderedTimeBlocks()
            val blockPrefix = blocks.joinToString("/") { it.shortLabel }
            val rawHintFirst = item.hints.split(",").map { it.trim() }.firstOrNull { it.isNotEmpty() }
            val rawDose = singleSub?.doseHint?.trim()?.takeIf { it.isNotEmpty() }
                ?: rawHintFirst
                ?: singleSub?.displayDose()
                ?: if (item.targetPerDay > 1) "${item.targetPerDay} porcje" else "1 porcja"
            val cleanDose = formatConciseCardDoseText(rawDose).ifEmpty {
                if (item.targetPerDay > 1) "${item.targetPerDay} porcje" else "1 porcja"
            }
            val blockAlreadyInDose = blocks.any {
                cleanDose.contains(it.label, ignoreCase = true) || cleanDose.contains(it.shortLabel, ignoreCase = true)
            }
            val combined = if (blockAlreadyInDose) cleanDose else "$blockPrefix • $cleanDose"
            return formatCardSubtitleClean(combined)
        }

        fun resolveDoseBlockLabel(item: SupplementItem, doseIndex: Int): String {
            val hintParts = item.hints.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            if (hintParts.size >= 2 && doseIndex in hintParts.indices) {
                val explicitAtHint = SupplementItem.detectExplicitTimeBlocksInText(hintParts[doseIndex])
                if (explicitAtHint.size == 1) {
                    return explicitAtHint.first().shortLabel
                }
            }

            val blocks = item.orderedTimeBlocks()
            if (blocks.size == 1) return blocks[0].shortLabel

            val safeTarget = item.targetPerDay.coerceAtLeast(1)
            if (safeTarget == blocks.size && doseIndex in blocks.indices) {
                return blocks[doseIndex].shortLabel
            }
            if (doseIndex <= 0) return blocks.first().shortLabel
            if (doseIndex >= safeTarget - 1) return blocks.last().shortLabel

            val matched = blocks.firstOrNull { block ->
                item.expectedCountAfterBlock(block, safeTarget) > doseIndex
            } ?: blocks.last()
            return matched.shortLabel
        }

        /**
         * Formatuje etykietę pionowego przycisku pojedynczej dawki:
         * - nieodhaczony: np. „○ 1. Rano • ~09:47”, „○ 2. Wieczór”, „○ 1. Wieczór • ~20:12”
         * - odhaczony: np. „✓ 1. 14:21” (dla >=2 dawek) lub „✓ 14:28” (dla 1 dawki).
         */
        fun formatVerticalDoseButtonLabel(
            item: SupplementItem,
            doseIndex: Int,
            target: Int,
            confirmed: Boolean,
            takenAt: String?,
            resolvedReminder: ResolvedReminder?
        ): String {
            if (confirmed) {
                return if (target <= 1) {
                    if (!takenAt.isNullOrBlank()) "✓ $takenAt" else "✓ Zaliczone"
                } else {
                    if (!takenAt.isNullOrBlank()) "✓ ${doseIndex + 1}. $takenAt" else "✓ ${doseIndex + 1}. Zaliczone"
                }
            }
            val blockLabel = resolveDoseBlockLabel(item, doseIndex)
            val timeSuffix = resolvedReminder?.let {
                " • ${if (it.isLearned) "~" else ""}${it.formattedHabitTime()}"
            }.orEmpty()
            return "○ ${doseIndex + 1}. $blockLabel$timeSuffix"
        }

        /**
         * Buduje osobne, jednolinijkowe wiersze podglądu pakietu (pomijając zdublowaną nazwę rodzica).
         */
        fun buildBundlePreviewLines(
            item: SupplementItem,
            subStatuses: Map<String, BundledSubStatus>,
            maxVisible: Int = 3
        ): List<String> {
            val parentTitle = item.name.trim()
            val nonDuplicate = item.bundledItems.filterNot {
                it.name.trim().equals(parentTitle, ignoreCase = true)
            }
            val effectiveSubs = if (nonDuplicate.isNotEmpty()) nonDuplicate else item.bundledItems
            val shown = effectiveSubs.take(maxVisible)
            val lines = shown.map { sub ->
                val mark = when (subStatuses[sub.id]) {
                    BundledSubStatus.TAKEN -> "✓ "
                    BundledSubStatus.SKIPPED -> "⊘ "
                    else -> "• "
                }
                val skipTag = if (subStatuses[sub.id] == BundledSubStatus.SKIPPED) " (pominięto)" else ""
                val displayName = if (sub.name.trim().equals(parentTitle, ignoreCase = true)) {
                    sub.displayDose()
                } else {
                    "${sub.name.trim()} — ${sub.displayDose()}"
                }
                formatCardSubtitleClean("$mark$displayName$skipTag")
            }.toMutableList()
            val extraCount = effectiveSubs.size - shown.size
            if (extraCount > 0) {
                lines.add("+$extraCount kolejne")
            }
            return lines
        }

        /**
         * Grupuje wszystkie karty suplementów w 2-kolumnową siatkę (pary po 2 kafelki),
         * z zachowaniem granicy slotów widgetu (0..3 nie miesza się w jednym rzędzie z 4+).
         */
        fun groupSupplementsIntoRows(
            items: List<SupplementItem>,
            widgetSlotLimit: Int = SupplementRepository.WIDGET_MAX_SLOTS
        ): List<List<IndexedValue<SupplementItem>>> {
            val rows = mutableListOf<List<IndexedValue<SupplementItem>>>()
            val currentPair = mutableListOf<IndexedValue<SupplementItem>>()
            items.forEachIndexed { idx, item ->
                if (idx == widgetSlotLimit && currentPair.isNotEmpty()) {
                    rows.add(currentPair.toList())
                    currentPair.clear()
                }
                currentPair.add(IndexedValue(idx, item))
                if (currentPair.size == 2) {
                    rows.add(currentPair.toList())
                    currentPair.clear()
                }
            }
            if (currentPair.isNotEmpty()) {
                rows.add(currentPair.toList())
            }
            return rows
        }

        /**
         * Zapobiega spadaniu pojedynczych liter/cyfr (np. samotne „K” na końcu „WK DZIK Kreatyna Truskawka K”)
         * lub krótkich jednostek („5 g”) jako wiszących znaków do nowej linii w wąskich kartach 2-kolumnowych.
         */
        fun formatCardSubtitleClean(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return trimmed
            val withUnits = NUMBER_UNIT_REGEX.replace(trimmed, "$1\u00A0$2")
            return TRAILING_SINGLE_TOKEN_REGEX.replace(withUnits, "\u00A0$1")
        }
    }
}
