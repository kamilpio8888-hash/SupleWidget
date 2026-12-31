package pl.suplewidget.app

import android.content.ClipData
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.text.Editable
import android.text.InputType
import android.text.Layout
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

internal class DashboardCardsRenderer(
    private val host: MainUiHost
) {
    private val activity get() = host.activity
    private val repo get() = host.repo

    private val expandedBundleIds = mutableSetOf<String>()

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
    // 2x2 FLUID BENTO GRID (Z ADAPTACYJNĄ PEŁNĄ SZEROKOŚCIĄ DLA ZESTAWÓW)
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
                    bentoGridContainer = bentoGridContainer,
                    item = indexedItem.value,
                    index = indexedItem.index,
                    totalCount = totalCount,
                    today = today,
                    isSingleInRow = rowItems.size == 1,
                    isLeft = colIdx == 0
                )
                card.tag = "$CARD_TAG_PREFIX${indexedItem.value.id}"
                row.addView(card)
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
                host.showSupplementEditor(null)
            }
        })

        bentoGridContainer.addView(welcomeCard)
    }

    private fun buildBentoCard(
        bentoGridContainer: LinearLayout,
        item: SupplementItem,
        index: Int,
        totalCount: Int,
        today: LocalDate,
        isSingleInRow: Boolean,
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
                if (isSingleInRow) LinearLayout.LayoutParams.WRAP_CONTENT else LinearLayout.LayoutParams.MATCH_PARENT,
                1f
            ).apply {
                if (!isSingleInRow) {
                    if (isLeft) marginEnd = (5 * d).toInt() else marginStart = (5 * d).toInt()
                }
            }
            setThemedBackgroundResource(bgRes)
            val padH = if (isSingleInRow) (13 * d).toInt() else (12 * d).toInt()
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
                            "${item.name}: komplet $target/$target ✓ (użyj − lub stuknij dawkę, aby cofnąć)",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                } else {
                    repo.cycleDose(item.id, today)
                    AppHaptics.perform(it, HapticEvent.DOSE_CHECK)
                    NotificationHelper.cancelAllForSupplement(activity, item.id)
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
        val singleSubLine1 = if (!isMultiBundle) {
            val blockPrefix = item.orderedTimeBlocks().joinToString(" / ") { it.shortLabel }
            val primaryDose = singleSub?.displayDose() ?: item.getDoseSubtitle(count, target)
            val blockAlreadyInHint = item.orderedTimeBlocks().any {
                primaryDose.contains(it.label, ignoreCase = true) || primaryDose.contains(it.shortLabel, ignoreCase = true)
            }
            when {
                !activeToday && !cycleInfo.isOnPhase -> cycleInfo.shortBadge
                !activeToday -> "Dzień wolny"
                isDone -> if (target > 1) "$blockPrefix • Komplet $count/$target" else "$blockPrefix • Zaliczone"
                blockAlreadyInHint -> if (target > 1) "$count/$target • $primaryDose" else primaryDose
                else -> if (target > 1) "$blockPrefix • $count/$target • $primaryDose" else "$blockPrefix • $primaryDose"
            }
        } else null

        // Zwarty gorny wiersz: [Ikona 32dp] [Tytul + ew. krotki podpis] ... [TERAZ] [4 w 1] [✎ 32dp]
        val topRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val iconView = ImageView(activity).apply {
            layoutParams = LinearLayout.LayoutParams((32 * d).toInt(), (32 * d).toInt()).apply {
                marginEnd = (10 * d).toInt()
            }
            setImageResource(SupplementIcons.drawableForIcon(item.icon))
        }

        val titleCol = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = (6 * d).toInt()
            }
        }
        titleCol.addView(TextView(activity).apply {
            text = item.name
            textSize = 15.5f
            applyDisplayHeading(bold = true)
            setTextColor(themedColor("#F8FAFC"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        if (!isMultiBundle && !singleSubLine1.isNullOrBlank()) {
            titleCol.addView(TextView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (1 * d).toInt() }
                text = formatCardSubtitleClean(singleSubLine1)
                textSize = 11.5f
                setTextColor(if (isDone) themedColor("#A7F3D0") else themedColor("#CBD5E1"))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
        } else if (isMultiBundle && !activeToday) {
            titleCol.addView(TextView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (1 * d).toInt() }
                text = if (!cycleInfo.isOnPhase) cycleInfo.shortBadge else "Dzień wolny"
                textSize = 11f
                setTextColor(themedColor("#CBD5E1"))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
        }

        val btnEdit = TextView(activity).apply {
            layoutParams = LinearLayout.LayoutParams((32 * d).toInt(), (32 * d).toInt())
            gravity = Gravity.CENTER
            text = "✎"
            textSize = 14f
            setTextColor(themedColor("#94A3B8"))
            setThemedBackgroundResource(R.drawable.bg_circle_btn)
            setOnClickListener { host.showSupplementEditor(item) }
        }

        topRow.addView(iconView)
        topRow.addView(titleCol)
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
                layoutParams = LinearLayout.LayoutParams((10 * d).toInt(), (10 * d).toInt()).apply {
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
                includeFontPadding = false
            })
            topRow.addView(duePill)
        }
        if (isMultiBundle) {
            val badgeBundle = TextView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (5 * d).toInt() }
                text = if (showDueGlow) "${item.bundledItems.size}" else "${item.bundledItems.size} w 1"
                textSize = 10f
                gravity = Gravity.CENTER_VERTICAL
                applyTabularNumbers(bold = true)
                setTextColor(themedColor("#CBD5E1"))
                setThemedBackgroundResource(R.drawable.bg_pill_neutral)
                setPadding((7 * d).toInt(), (3 * d).toInt(), (7 * d).toInt(), (3 * d).toInt())
                SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_package, "#94A3B8", sizeDp = 11, paddingDp = 4)
                setOnClickListener { host.showBundleContentsDialog(item) }
            }
            topRow.addView(badgeBundle)
        }
        topRow.addView(btnEdit)
        card.addView(topRow)

        var expandToggleView: TextView? = null

        // Zawartosc karty: skladniki pakietu albo nazwa produktu dla pojedynczego suplementu
        if (isMultiBundle && activeToday) {
            val subStatuses = repo.getBundledSubStatuses(item, today)
            val isExpanded = expandedBundleIds.contains(item.id)
            val resolvedCount = subStatuses.values.count { it == BundledSubStatus.TAKEN || it == BundledSubStatus.SKIPPED }

            if (!isExpanded) {
                val previewLines = buildBundlePreviewLines(item, subStatuses)
                previewLines.forEachIndexed { lineIdx, line ->
                    card.addView(TextView(activity).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = if (lineIdx == 0) (6 * d).toInt() else (2 * d).toInt() }
                        text = line
                        textSize = 11.5f
                        setTextColor(
                            when {
                                line.startsWith("+") -> themedColor("#94A3B8")
                                isDone -> themedColor("#A7F3D0")
                                else -> themedColor("#CBD5E1")
                            }
                        )
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    })
                }
            } else {
                val expandBox = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (6 * d).toInt() }
                }
                item.bundledItems.forEachIndexed { sIdx, sub ->
                    val st = subStatuses[sub.id] ?: BundledSubStatus.PENDING
                    val subRow = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setThemedBackgroundResource(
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
                            if (sIdx > 0) topMargin = (4 * d).toInt()
                        }
                    }

                    val subTextCol = LinearLayout(activity).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                            marginEnd = (4 * d).toInt()
                        }
                    }
                    subTextCol.addView(TextView(activity).apply {
                        val prefix = when (st) {
                            BundledSubStatus.TAKEN -> "✓ "
                            BundledSubStatus.SKIPPED -> "⊘ "
                            BundledSubStatus.PENDING -> "○ "
                        }
                        text = "$prefix${sub.name}"
                        textSize = 11f
                        applyDisplayHeading(bold = true)
                        setTextColor(
                            when (st) {
                                BundledSubStatus.TAKEN -> themedColor("#A7F3D0")
                                BundledSubStatus.SKIPPED -> themedColor("#94A3B8")
                                BundledSubStatus.PENDING -> themedColor("#F8FAFC")
                            }
                        )
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    })
                    val lowSubTag = if (sub.isLowStock(item.targetPerDay, item.lowStockDays)) {
                        " • Zapas: ${sub.stockRemaining}"
                    } else {
                        ""
                    }
                    subTextCol.addView(TextView(activity).apply {
                        text = if (st == BundledSubStatus.SKIPPED) {
                            "Pominięto dziś$lowSubTag"
                        } else {
                            "${sub.displayDose()}$lowSubTag"
                        }
                        textSize = 9.5f
                        setTextColor(if (lowSubTag.isNotEmpty()) themedColor("#FBBF24") else themedColor("#94A3B8"))
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    })
                    subRow.addView(subTextCol)

                    // Przycisk pojedynczego odhaczenia
                    subRow.addView(TextView(activity).apply {
                        layoutParams = LinearLayout.LayoutParams((26 * d).toInt(), (24 * d).toInt()).apply {
                            marginEnd = (4 * d).toInt()
                        }
                        gravity = Gravity.CENTER
                        text = if (st == BundledSubStatus.TAKEN) "✓" else "○"
                        textSize = 11.5f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(if (st == BundledSubStatus.TAKEN) themedColor("#34D399") else themedColor("#CBD5E1"))
                        setThemedBackgroundResource(R.drawable.bg_circle_btn)
                        setOnClickListener {
                            val nextSt = if (st == BundledSubStatus.TAKEN) BundledSubStatus.PENDING else BundledSubStatus.TAKEN
                            repo.setBundledSubStatus(item.id, sub.id, nextSt, today)
                            HapticHelper.triggerClick(activity)
                            if (repo.getCount(item.id, today) >= target) {
                                NotificationHelper.cancelAllForSupplement(activity, item.id)
                            }
                            AlarmScheduler.scheduleAll(activity)
                            host.refreshAll()
                        }
                    })

                    // Przycisk pominiecia pojedynczego skladnika (np. gdy sie skonczyl)
                    subRow.addView(TextView(activity).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            (24 * d).toInt()
                        )
                        gravity = Gravity.CENTER
                        text = if (st == BundledSubStatus.SKIPPED) "Cofnij" else "Pomiń"
                        textSize = 9.5f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(if (st == BundledSubStatus.SKIPPED) themedColor("#FDE68A") else themedColor("#94A3B8"))
                        setThemedBackgroundResource(R.drawable.bg_pill_neutral)
                        setPadding((6 * d).toInt(), 0, (6 * d).toInt(), 0)
                        setOnClickListener {
                            val nextSt = if (st == BundledSubStatus.SKIPPED) BundledSubStatus.PENDING else BundledSubStatus.SKIPPED
                            repo.setBundledSubStatus(item.id, sub.id, nextSt, today)
                            HapticHelper.triggerClick(activity)
                            if (repo.getCount(item.id, today) >= target) {
                                NotificationHelper.cancelAllForSupplement(activity, item.id)
                            }
                            AlarmScheduler.scheduleAll(activity)
                            host.refreshAll()
                        }
                    })

                    expandBox.addView(subRow)
                }

                // Przycisk 1 klik = caly zestaw / cofnij zestaw
                expandBox.addView(TextView(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (5 * d).toInt() }
                    gravity = Gravity.CENTER
                    text = if (isDone) "↶ Cofnij cały zestaw" else "✓ Zalicz cały zestaw"
                    textSize = 10.5f
                    applyDisplayHeading(bold = true)
                    setTextColor(if (isDone) themedColor("#CBD5E1") else themedColor("#042F2E"))
                    setThemedBackgroundResource(if (isDone) R.drawable.bg_pill_neutral else R.drawable.bg_day_full)
                    setPadding((8 * d).toInt(), (5 * d).toInt(), (8 * d).toInt(), (5 * d).toInt())
                    setOnClickListener {
                        val nextVal = if (isDone) 0 else target
                        repo.setCount(item.id, nextVal, today)
                        HapticHelper.triggerClick(activity)
                        if (nextVal >= target) {
                            NotificationHelper.cancelAllForSupplement(activity, item.id)
                        }
                        AlarmScheduler.scheduleAll(activity)
                        host.refreshAll()
                    }
                })
                card.addView(expandBox)
            }

            // Stonowany, drugorzedny przelacznik rozwiniecia (bez konkurujacego blekitu)
            expandToggleView = TextView(activity).apply {
                text = if (isExpanded) {
                    "▴ Zwiń składniki"
                } else {
                    "▾ Rozwiń ($resolvedCount/${item.bundledItems.size})"
                }
                textSize = 10.5f
                applyTabularNumbers(bold = false)
                setTextColor(themedColor("#94A3B8"))
                setThemedBackgroundResource(R.drawable.bg_pill_neutral)
                setPadding((8 * d).toInt(), (3 * d).toInt(), (8 * d).toInt(), (3 * d).toInt())
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setOnClickListener {
                    if (expandedBundleIds.contains(item.id)) {
                        expandedBundleIds.remove(item.id)
                    } else {
                        expandedBundleIds.add(item.id)
                    }
                    AppHaptics.perform(it, HapticEvent.SUBTLE_TICK)
                    UiMotionHelper.beginBoundsTransition(bentoGridContainer)
                    renderBentoSupplements(bentoGridContainer, today)
                }
            }
        } else if (!isMultiBundle) {
            val productName = singleSub?.name?.trim().orEmpty()
            if (activeToday && productName.isNotBlank() && !productName.equals(item.name.trim(), ignoreCase = true)) {
                card.addView(TextView(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (4 * d).toInt() }
                    text = formatCardSubtitleClean(productName)
                    textSize = 11f
                    setTextColor(themedColor("#94A3B8"))
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
            }
        }

        // Dyskretny znacznik konczacego sie zapasu z szybkim uzupelnieniem (+ nowe opakowanie)
        val lowBadgeText = item.lowStockBadgeText()
        val lowBadgeView: TextView? = if (lowBadgeText != null) {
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

            TextView(activity).apply {
                text = "$lowBadgeText • + Nowe"
                textSize = 10f
                gravity = Gravity.CENTER_VERTICAL
                applyTabularNumbers(bold = true)
                setTextColor(themedColor("#FDE68A"))
                setThemedBackgroundResource(R.drawable.bg_pill_amber)
                setPadding((8 * d).toInt(), (3 * d).toInt(), (8 * d).toInt(), (3 * d).toInt())
                SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_package, "#FBBF24", sizeDp = 11, paddingDp = 4)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setOnClickListener {
                    host.showQuickStockRefillDialog(quickEntry)
                }
            }
        } else null

        if (expandToggleView != null && lowBadgeView != null && isSingleInRow) {
            val metaRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (6 * d).toInt() }
            }
            expandToggleView.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = (6 * d).toInt() }
            lowBadgeView.layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            )
            metaRow.addView(expandToggleView)
            metaRow.addView(lowBadgeView)
            card.addView(metaRow)
        } else {
            expandToggleView?.let {
                it.layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (6 * d).toInt() }
                card.addView(it)
            }
            lowBadgeView?.let {
                it.layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (5 * d).toInt() }
                card.addView(it)
            }
        }

        fun makeMinusButton(marginStartDp: Int = 0, marginEndDp: Int = 0): TextView {
            return TextView(activity).apply {
                layoutParams = LinearLayout.LayoutParams((32 * d).toInt(), (32 * d).toInt()).apply {
                    if (marginStartDp > 0) marginStart = (marginStartDp * d).toInt()
                    if (marginEndDp > 0) marginEnd = (marginEndDp * d).toInt()
                }
                gravity = Gravity.CENTER
                text = "−"
                textSize = 16f
                setTypeface(null, Typeface.BOLD)
                setTextColor(themedColor("#CBD5E1"))
                setThemedBackgroundResource(R.drawable.bg_circle_btn)
                setOnClickListener {
                    repo.setCount(item.id, count - 1, today)
                    AppHaptics.perform(it, HapticEvent.SUBTLE_TICK)
                    host.refreshAll()
                }
            }
        }

        fun makePlusButton(marginStartDp: Int = 0): TextView {
            return TextView(activity).apply {
                layoutParams = LinearLayout.LayoutParams((32 * d).toInt(), (32 * d).toInt()).apply {
                    if (marginStartDp > 0) marginStart = (marginStartDp * d).toInt()
                }
                gravity = Gravity.CENTER
                text = "+"
                textSize = 16f
                setTypeface(null, Typeface.BOLD)
                setTextColor(themedColor("#38BDF8"))
                setThemedBackgroundResource(R.drawable.bg_circle_btn)
                setOnClickListener {
                    repo.setCount(item.id, count + 1, today)
                    AppHaptics.perform(it, HapticEvent.DOSE_CHECK)
                    NotificationHelper.cancelAllForSupplement(activity, item.id)
                    AlarmScheduler.scheduleAll(activity)
                    host.refreshAll()
                }
            }
        }

        val hasInlineMultiDoseRow = activeToday && target > 1

        // Osobne przyciski wielokrotnego zatwierdzania na kafelku (dla >= 2 dawek dziennie)
        // Przycisk "−" / "+" siedzi na koncu TEGO SAMEGO wiersza — zero osobnego pustego wiersza pod spodem
        if (hasInlineMultiDoseRow) {
            val hintParts = item.hints.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            val dosesBox = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (7 * d).toInt() }
            }
            val perRow = if (target == 2 || target == 4) 2 else 3
            val chunkedDoses = (0 until target).toList().chunked(perRow)
            chunkedDoses.forEachIndexed { rIdx, doseIndices ->
                val isLastDoseRow = rIdx == chunkedDoses.lastIndex
                val doseRow = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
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
                        confirmed -> "#68C9A6"
                        isNextToConfirm -> "#F8FAFC"
                        else -> "#94A3B8"
                    }

                    val doseBtn = TextView(activity).apply {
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
                        applyTabularNumbers(bold = true)
                        setTextColor(themedColor(chipTextColor))
                        setThemedBackgroundResource(chipBg)
                        setPadding((6 * d).toInt(), (6 * d).toInt(), (6 * d).toInt(), (6 * d).toInt())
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
                            HapticHelper.triggerClick(activity)
                            if (newCount > count) {
                                NotificationHelper.cancelAllForSupplement(activity, item.id)
                            }
                            AlarmScheduler.scheduleAll(activity)
                            host.refreshAll()
                        }
                    }
                    doseRow.addView(doseBtn)
                }
                if (isLastDoseRow) {
                    if (count > 0) {
                        doseRow.addView(makeMinusButton(marginStartDp = 6))
                    }
                    if (!isDone) {
                        doseRow.addView(makePlusButton(marginStartDp = 5))
                    }
                }
                dosesBox.addView(doseRow)
            }
            card.addView(dosesBox)
        }

        // Dla kart 2-kolumnowych zachowaj rowna wysokosc wiersza; na pelnej szerokosci zero pustego dystansu
        if (!isSingleInRow) {
            card.addView(View(activity).apply {
                layoutParams = LinearLayout.LayoutParams(1, 0, 1f)
            })
        }

        // Subtelny, cienki pasek postepu (3 dp)
        val pct = if (target <= 0) 100 else ((count * 100) / target).coerceIn(0, 100)
        val progBar = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (3 * d).toInt()
            ).apply { topMargin = (7 * d).toInt() }
            max = 100
            progress = pct
            progressDrawable = ContextCompat.getDrawable(
                activity,
                when {
                    isDone -> R.drawable.progress_fluid_emerald
                    isPartial -> R.drawable.progress_fluid_amber
                    else -> R.drawable.progress_fluid_cyan
                }
            )
        }
        card.addView(progBar)

        val nextResolved = repo.getNextResolvedReminder(item, count, today)
        val lastTakenAt = if (isDone) repo.getLastDoseTimeLabel(item.id, today) else null

        // Dla wielodawkowych (gdzie -/+ jest juz przy pigulkach dawek) nie dokladamy pustego dolnego wiersza po zaliczeniu
        val showBottomRow = !hasInlineMultiDoseRow || (!isDone && nextResolved != null)
        if (showBottomRow) {
            val bottomRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (7 * d).toInt() }
            }

            val (pillText, pillBg, pillColor) = when {
                !activeToday -> Triple("Wolne", R.drawable.bg_pill_neutral, "#94A3B8")
                isDone && lastTakenAt != null -> Triple("✓ $lastTakenAt", R.drawable.bg_pill_done, "#68C9A6")
                isDone -> Triple("Zaliczone ✓", R.drawable.bg_pill_done, "#68C9A6")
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

            val tvPill = TextView(activity).apply {
                text = pillText
                textSize = 10.5f
                gravity = Gravity.CENTER_VERTICAL
                applyTabularNumbers(bold = true)
                setTextColor(themedColor(pillColor))
                setThemedBackgroundResource(pillBg)
                setPadding((8 * d).toInt(), (3 * d).toInt(), (8 * d).toInt(), (3 * d).toInt())
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                if (activeToday && !isDone && !isPartial && nextResolved != null) {
                    SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_clock, pillColor, sizeDp = 11, paddingDp = 4)
                }
            }

            bottomRow.addView(tvPill)
            if (!hasInlineMultiDoseRow) {
                bottomRow.addView(View(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
                })
                if (count > 0) {
                    bottomRow.addView(makeMinusButton(marginEndDp = if (!isDone) 6 else 0))
                }
                if (!isDone) {
                    bottomRow.addView(makePlusButton())
                }
            }
            card.addView(bottomRow)
        }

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
                )
            })

            stockGridContainer.addView(row)
        }
    }

    companion object {
        const val CARD_TAG_PREFIX = "sup_card_"

        private val TRAILING_SINGLE_TOKEN_REGEX = Regex("(?<=\\S) (\\p{L})(?=\\s|$)")
        private val NUMBER_UNIT_REGEX = Regex("(\\d) ([a-zA-Zµμ]{1,3})(?=\\s|\\)|$)")

        fun timeBlockIconRes(block: TimeOfDayBlock): Int = when (block) {
            TimeOfDayBlock.MORNING -> R.drawable.ic_ui_sun
            TimeOfDayBlock.POST_WORKOUT -> R.drawable.ic_ui_bolt
            TimeOfDayBlock.EVENING -> R.drawable.ic_ui_moon
        }

        /**
         * Buduje osobne, jednolinijkowe wiersze podglądu pakietu (każdy renderowany w osobnym TextView
         * z ellipsize="end"), pomijając ewentualny zdublowany składnik o nazwie identycznej z nazwą pakietu.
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
         * Złożone zestawy lub karty o długiej nazwie dostają pełną szerokość (1 kolumna),
         * aby uniknąć ściskania pigułek godzin, składników i długich opisów w wąskiej połowie ekranu.
         */
        fun shouldRenderCardFullWidth(item: SupplementItem): Boolean {
            if (item.isMultiItemBundle()) {
                if (item.bundledItems.size >= 3) return true
                if (item.targetPerDay >= 2) return true
            }
            if (item.name.trim().length >= 18) return true
            val singleSubName = item.bundledItems.singleOrNull()?.name?.trim().orEmpty()
            if (singleSubName.length >= 26) return true
            return false
        }

        /**
         * Grupuje karty suplementów z zachowaniem ścisłej kolejności (w tym granicy slotów widgetu 1–4):
         * - złożone zestawy / długie karty idą osobno w pełnej szerokości (wiersz 1-elementowy),
         * - krótkie sąsiadujące karty parują się w wiersze 2-kolumnowe,
         * - nigdy nie miesza w jednym wierszu slotów widgetu (0..3) ze slotami poza widgetem (4+).
         */
        fun groupSupplementsIntoRows(
            items: List<SupplementItem>,
            widgetSlotLimit: Int = SupplementRepository.WIDGET_MAX_SLOTS
        ): List<List<IndexedValue<SupplementItem>>> {
            val rows = mutableListOf<List<IndexedValue<SupplementItem>>>()
            val pendingHalf = mutableListOf<IndexedValue<SupplementItem>>()
            items.forEachIndexed { idx, item ->
                if (idx == widgetSlotLimit && pendingHalf.isNotEmpty()) {
                    rows.add(pendingHalf.toList())
                    pendingHalf.clear()
                }
                if (shouldRenderCardFullWidth(item)) {
                    if (pendingHalf.isNotEmpty()) {
                        rows.add(pendingHalf.toList())
                        pendingHalf.clear()
                    }
                    rows.add(listOf(IndexedValue(idx, item)))
                } else {
                    pendingHalf.add(IndexedValue(idx, item))
                    if (pendingHalf.size == 2) {
                        rows.add(pendingHalf.toList())
                        pendingHalf.clear()
                    }
                }
            }
            if (pendingHalf.isNotEmpty()) {
                rows.add(pendingHalf.toList())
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
