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

internal class SupplementEditorSheet(
    private val host: MainUiHost
) {
    private val activity get() = host.activity
    private val repo get() = host.repo

    fun show(existing: SupplementItem?, anchorView: View? = null) {
        val d = activity.resources.displayMetrics.density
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

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((18 * d).toInt(), (4 * d).toInt(), (18 * d).toInt(), (10 * d).toInt())
        }
        // v10.8: animacje układu tylko, gdy korzeń jest już przypięty i zmierzony w oknie (bezpieczne przy budowie okna)
        fun animateRootLayout() {
            if (root.isAttachedToWindow && root.isLaidOut) UiMotionHelper.beginLayoutTransition(root)
        }

        fun addLabel(text: String, target: LinearLayout = root): TextView {
            val tv = TextView(activity).apply {
                this.text = text
                textSize = 12f
                setTextColor(themedColor("#94A3B8"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (10 * d).toInt() }
            }
            target.addView(tv)
            return tv
        }

        fun makeEditText(initial: String, hintText: String, inputType: Int = InputType.TYPE_CLASS_TEXT): EditText {
            return EditText(activity).apply {
                setText(initial)
                hint = hintText
                this.inputType = inputType
                setTextColor(themedColor("#F8FAFC"))
                setHintTextColor(themedColor("#64748B"))
                setThemedBackgroundResource(R.drawable.bg_input)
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
        val iconGrid = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (6 * d).toInt() }
        }
        val iconWraps = mutableMapOf<String, LinearLayout>()
        fun refreshIconSelection() {
            iconWraps.forEach { (key, box) ->
                box.setThemedBackgroundResource(
                    if (selectedIcon == key) R.drawable.bg_card_due else R.drawable.bg_card_pending
                )
            }
        }
        SupplementIcons.FORM_OPTIONS.chunked(3).forEachIndexed { rIdx, rowOpts ->
            val iconRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (rIdx > 0) topMargin = (6 * d).toInt()
                }
            }
            rowOpts.forEachIndexed { cIdx, opt ->
                val box = LinearLayout(activity).apply {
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
                box.addView(ImageView(activity).apply {
                    layoutParams = LinearLayout.LayoutParams((32 * d).toInt(), (32 * d).toInt())
                    setImageResource(opt.drawableRes)
                })
                box.addView(TextView(activity).apply {
                    text = opt.label
                    textSize = 10f
                    setTextColor(themedColor("#CBD5E1"))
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
        val bundleCard = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (14 * d).toInt() }
            setThemedBackgroundResource(R.drawable.bg_fluid_glass_panel)
            setPadding((12 * d).toInt(), (10 * d).toInt(), (12 * d).toInt(), (10 * d).toInt())
        }

        val tvBundleTitle = TextView(activity).apply {
            text = "2. Suplementy w tym kafelku (1 klik = wszystkie)"
            textSize = 12.5f
            gravity = Gravity.CENTER_VERTICAL
            setTypeface(null, Typeface.BOLD)
            setTextColor(themedColor("#34D399"))
            SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_package, "#34D399", sizeDp = 14, paddingDp = 6)
        }
        bundleCard.addView(tvBundleTitle)

        val tvBundleHint = TextView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (3 * d).toInt() }
            text = "Zeskanuj opakowania lub dodaj suplementy ręcznie — po zeskanowaniu od razu zobaczysz zalecaną dawkę do przyjęcia."
            textSize = 10.5f
            setTextColor(themedColor("#94A3B8"))
        }
        bundleCard.addView(tvBundleHint)

        val bundleListContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (7 * d).toInt() }
        }
        bundleCard.addView(bundleListContainer)

        val tvBundleScanProgress = TextView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (6 * d).toInt() }
            textSize = 10.5f
            setTextColor(themedColor("#38BDF8"))
            visibility = View.GONE
        }
        bundleCard.addView(tvBundleScanProgress)

        val btnReopenGoogleForSub = AppCompatButton(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                (32 * d).toInt()
            ).apply { topMargin = (5 * d).toInt() }
            text = "Auto-import z Google"
            textSize = 10.5f
            isAllCaps = false
            setPadding((10 * d).toInt(), 0, (10 * d).toInt(), 0)
            setTextColor(themedColor("#F8FAFC"))
            setThemedBackgroundResource(R.drawable.bg_card_due)
            SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_bolt, "#38BDF8", sizeDp = 13, paddingDp = 5)
            visibility = View.GONE
        }
        bundleCard.addView(btnReopenGoogleForSub)

        val bundleBtnRow1 = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * d).toInt() }
        }

        val btnAddSubScan = AppCompatButton(activity).apply {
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
            setTextColor(themedColor("#F8FAFC"))
            setThemedBackgroundResource(R.drawable.bg_card_due)
            SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_camera, "#38BDF8", sizeDp = 14, paddingDp = 5)
        }

        val btnAddSubEan = AppCompatButton(activity).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f)
            minHeight = (40 * d).toInt()
            text = "Wpisz kod"
            textSize = 11.5f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            isAllCaps = false
            setPadding((10 * d).toInt(), 0, (10 * d).toInt(), 0)
            setTextColor(themedColor("#E2E8F0"))
            setThemedBackgroundResource(R.drawable.bg_card_pending)
            SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_keyboard, "#CBD5E1", sizeDp = 14, paddingDp = 5)
        }
        bundleBtnRow1.addView(btnAddSubScan)
        bundleBtnRow1.addView(btnAddSubEan)
        bundleCard.addView(bundleBtnRow1)

        val bundleBtnRow2 = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (6 * d).toInt() }
        }

        val btnAddSubManual = AppCompatButton(activity).apply {
            layoutParams = LinearLayout.LayoutParams(0, (35 * d).toInt(), 1f)
            text = "Dodaj ręcznie"
            textSize = 11f
            isAllCaps = false
            setPadding((10 * d).toInt(), 0, (10 * d).toInt(), 0)
            setTextColor(themedColor("#CBD5E1"))
            setThemedBackgroundResource(R.drawable.bg_card_pending)
            SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_edit, "#CBD5E1", sizeDp = 13, paddingDp = 5)
        }

        val btnMergeExistingTile = AppCompatButton(activity).apply {
            layoutParams = LinearLayout.LayoutParams(0, (35 * d).toInt(), 1.15f).apply {
                marginStart = (5 * d).toInt()
            }
            text = "Przenieś kafelek"
            textSize = 11f
            isAllCaps = false
            setPadding((10 * d).toInt(), 0, (10 * d).toInt(), 0)
            setTextColor(themedColor("#7DD3FC"))
            setThemedBackgroundResource(R.drawable.bg_card_pending)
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

            val subRoot = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding((18 * d).toInt(), (4 * d).toInt(), (18 * d).toInt(), (8 * d).toInt())
            }

            // Wyrozniona karta dawki po zeskanowaniu
            if (scannedDraft != null) {
                val doseCallout = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    setThemedBackgroundResource(R.drawable.bg_interaction_synergy)
                    setPadding((12 * d).toInt(), (10 * d).toInt(), (12 * d).toInt(), (10 * d).toInt())
                }
                doseCallout.addView(TextView(activity).apply {
                    text = "Zalecana dawka do przyjęcia"
                    textSize = 11.5f
                    gravity = Gravity.CENTER_VERTICAL
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(themedColor("#6EE7B7"))
                    SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_pill, "#6EE7B7", sizeDp = 13, paddingDp = 5)
                })
                doseCallout.addView(TextView(activity).apply {
                    text = scannedDraft.effectiveDoseLabel()
                    textSize = 16.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(themedColor("#F8FAFC"))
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
                doseCallout.addView(TextView(activity).apply {
                    text = sourceMeta
                    textSize = 10.5f
                    setTextColor(themedColor("#CBD5E1"))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (3 * d).toInt() }
                })

                val detectedTags = SupplementInteractionEngine.detectTagsFromText(
                    "${scannedDraft.displayName} ${scannedDraft.ingredientsNote}"
                )
                if (detectedTags.isNotEmpty()) {
                    doseCallout.addView(TextView(activity).apply {
                        text = "Rozpoznany skład: " + detectedTags.joinToString(", ") { it.displayName }
                        textSize = 10.5f
                        gravity = Gravity.CENTER_VERTICAL
                        setTextColor(themedColor("#7DD3FC"))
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
                subRoot.addView(TextView(activity).apply {
                    text = t
                    textSize = 11.5f
                    setTextColor(themedColor("#94A3B8"))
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
            val unitsRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (5 * d).toInt() }
            }
            val tvUnitsVal = TextView(activity).apply {
                text = "$subUnitsPerIntake szt./klik"
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(themedColor("#38BDF8"))
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            unitsRow.addView(AppCompatButton(activity).apply {
                layoutParams = LinearLayout.LayoutParams((40 * d).toInt(), (36 * d).toInt())
                text = "−"
                setTextColor(themedColor("#F8FAFC"))
                setThemedBackgroundResource(R.drawable.bg_card_pending)
                setOnClickListener {
                    if (subUnitsPerIntake > 1) {
                        subUnitsPerIntake--
                        tvUnitsVal.text = "$subUnitsPerIntake szt./klik"
                    }
                }
            })
            unitsRow.addView(tvUnitsVal)
            unitsRow.addView(AppCompatButton(activity).apply {
                layoutParams = LinearLayout.LayoutParams((40 * d).toInt(), (36 * d).toInt())
                text = "+"
                setTextColor(themedColor("#F8FAFC"))
                setThemedBackgroundResource(R.drawable.bg_card_pending)
                setOnClickListener {
                    if (subUnitsPerIntake < 12) {
                        subUnitsPerIntake++
                        tvUnitsVal.text = "$subUnitsPerIntake szt./klik"
                    }
                }
            })
            subRoot.addView(unitsRow)

            val swSubStock = TactileToggleSwitch(activity).apply {
                contentDescription = "Śledź zapas tego opakowania"
                val initialChecked = when {
                    scannedDraft != null -> scannedDraft.stockCapacity != null
                    existingSub != null -> existingSub.stockEnabled
                    else -> true
                }
                setChecked(initialChecked, animate = false, notifyListener = false)
            }
            val subStockToggleRow = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = (44 * d).toInt()
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (10 * d).toInt() }
                addView(TextView(activity).apply {
                    text = "Śledź zapas tego opakowania"
                    textSize = 13f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(themedColor("#F8FAFC"))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = (10 * d).toInt()
                    }
                })
                addView(swSubStock)
                setOnClickListener { swSubStock.toggleFromUser() }
            }
            subRoot.addView(subStockToggleRow)

            val initCap = scannedDraft?.stockCapacity ?: existingSub?.stockCapacity ?: 60
            val initRem = scannedDraft?.stockCapacity ?: existingSub?.stockRemaining ?: 60
            val initUnit = scannedDraft?.stockUnit ?: existingSub?.stockUnit ?: "kaps."

            val stockRow = LinearLayout(activity).apply {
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
                context = activity,
                title = dialogTitle,
                subtitle = "Składnik podpięty pod ten kafelek",
                bodyView = subRoot,
                titleIconRes = R.drawable.ic_ui_pill,
                titleIconTintHex = "#34D399",
                actions = listOf(
                    SheetAction(positiveLabel, SheetActionStyle.PRIMARY, dismissAfterClick = false) { subDlg ->
                        val sName = etSubName.text.toString().trim()
                        if (sName.isBlank()) {
                            Toast.makeText(activity, "Wpisz nazwę suplementu", Toast.LENGTH_SHORT).show()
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
                        draftBlocks.addAll(
                            SupplementItem.detectExplicitTimeBlocksInText("${built.name} ${built.doseHint}")
                        )
                        if (!userPickedIconManually) {
                            val detectedForm = scannedDraft?.icon
                                ?: BarcodeProductLookup.inferIcon("${built.name} ${built.ingredientsNote}", built.stockUnit)
                            selectedIcon = SupplementIcons.normalizeKey(detectedForm)
                            refreshIconSelection()
                        }
                        tvBundleScanProgress.visibility = View.VISIBLE
                        tvBundleScanProgress.text = "✓ Podpięto: ${built.name} — ${built.displayDose()}"
                        tvBundleScanProgress.setTextColor(themedColor("#34D399"))
                        btnReopenGoogleForSub.visibility = View.GONE
                        HapticHelper.triggerClick(activity)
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
            tvBundleScanProgress.setTextColor(themedColor("#38BDF8"))
            btnReopenGoogleForSub.visibility = View.GONE
            btnAddSubScan.isEnabled = false
            btnAddSubEan.isEnabled = false

            BarcodeProductLookup.lookupAsync(activity, normalized) { result ->
                btnAddSubScan.isEnabled = draftBundledItems.size < SupplementRepository.MAX_BUNDLED_ITEMS
                btnAddSubEan.isEnabled = draftBundledItems.size < SupplementRepository.MAX_BUNDLED_ITEMS
                when (result) {
                    is BarcodeLookupResult.Found -> {
                        tvBundleScanProgress.text = "✓ Znaleziono: ${result.draft.displayName} • Dawka: ${result.draft.effectiveDoseLabel()}"
                        tvBundleScanProgress.setTextColor(themedColor("#34D399"))
                        HapticHelper.triggerClick(activity)
                        showBundledSubItemDialog(editIndex = null, scannedDraft = result.draft)
                    }
                    is BarcodeLookupResult.NotFound -> {
                        tvBundleScanProgress.text = "🌐 Otwieram Auto-import z Google dla $normalized..."
                        tvBundleScanProgress.setTextColor(themedColor("#7DD3FC"))
                        btnReopenGoogleForSub.visibility = View.VISIBLE
                        GoogleWebBarcodeDialog.show(activity, result.barcode) { importedDraft ->
                            tvBundleScanProgress.text = "✓ Pobrano z Google: ${importedDraft.displayName} • Dawka: ${importedDraft.effectiveDoseLabel()}"
                            tvBundleScanProgress.setTextColor(themedColor("#34D399"))
                            btnReopenGoogleForSub.visibility = View.GONE
                            showBundledSubItemDialog(editIndex = null, scannedDraft = importedDraft)
                        }
                    }
                    is BarcodeLookupResult.Error -> {
                        tvBundleScanProgress.text = result.message
                        tvBundleScanProgress.setTextColor(themedColor("#FCA5A5"))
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
                GoogleWebBarcodeDialog.show(activity, lastScannedSubBarcode) { importedDraft ->
                    showBundledSubItemDialog(editIndex = null, scannedDraft = importedDraft)
                }
            }
        }

        btnAddSubManual.setOnClickListener {
            showBundledSubItemDialog(null, null)
        }

        btnAddSubScan.setOnClickListener {
            host.startBarcodeScan { rawCode ->
                lookupBarcodeForSubItem(rawCode)
            }
        }

        btnAddSubEan.setOnClickListener {
            val input = EditText(activity).apply {
                hint = "np. 5902114019761"
                inputType = InputType.TYPE_CLASS_NUMBER
                setText(lastScannedSubBarcode)
                setTextColor(themedColor("#F8FAFC"))
                setHintTextColor(themedColor("#64748B"))
                setThemedBackgroundResource(R.drawable.bg_input)
                setPadding((14 * d).toInt(), (10 * d).toInt(), (14 * d).toInt(), (10 * d).toInt())
            }
            val wrap = LinearLayout(activity).apply {
                setPadding((18 * d).toInt(), (10 * d).toInt(), (18 * d).toInt(), (4 * d).toInt())
                addView(input, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ))
            }
            SupleSheetUi.createSheet(
                context = activity,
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
                            Toast.makeText(activity, "Wpisz poprawny kod (min. 6 cyfr)", Toast.LENGTH_SHORT).show()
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
                context = activity,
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
                draftBlocks.addAll(chosen.orderedTimeBlocks())
                idsToMergeOnSave.add(chosen.id)
                tvBundleScanProgress.visibility = View.VISIBLE
                tvBundleScanProgress.text = "✓ Dodano „${chosen.name}” do tego kafelka (osobny kafelek zniknie po Zapisz)."
                tvBundleScanProgress.setTextColor(themedColor("#34D399"))
                HapticHelper.triggerClick(activity)
                onBundleChangedCallback?.invoke()
            }
        }

        // =====================================================================
        // KROK 3: HARMONOGRAM, PORY DNIA I POWIADOMIENIA
        // =====================================================================
        addLabel("Liczba odhaczeń dziennie (1–6)")
        val stepperRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (6 * d).toInt() }
        }
        val tvTarget = TextView(activity).apply {
            text = "${draftTarget}x dziennie"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(themedColor("#38BDF8"))
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        stepperRow.addView(AppCompatButton(activity).apply {
            layoutParams = LinearLayout.LayoutParams((44 * d).toInt(), (40 * d).toInt())
            text = "−"
            setTextColor(themedColor("#F8FAFC"))
            setThemedBackgroundResource(R.drawable.bg_card_pending)
            setOnClickListener {
                if (draftTarget > 1) {
                    draftTarget--
                    tvTarget.text = "${draftTarget}x dziennie"
                }
            }
        })
        stepperRow.addView(tvTarget)
        stepperRow.addView(AppCompatButton(activity).apply {
            layoutParams = LinearLayout.LayoutParams((44 * d).toInt(), (40 * d).toInt())
            text = "+"
            setTextColor(themedColor("#F8FAFC"))
            setThemedBackgroundResource(R.drawable.bg_card_pending)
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
            val learnCard = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (8 * d).toInt() }
                setThemedBackgroundResource(R.drawable.bg_fluid_glass_panel)
                setPadding((11 * d).toInt(), (9 * d).toInt(), (11 * d).toInt(), (9 * d).toInt())
            }

            val tvLearnHeader = TextView(activity).apply {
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
                setTextColor(themedColor(headerColor))
                SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_clock, headerColor, sizeDp = 13, paddingDp = 5)
            }
            learnCard.addView(tvLearnHeader)

            val tvLearnDetails = TextView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (4 * d).toInt() }
                textSize = 11f
                setTextColor(themedColor("#CBD5E1"))
            }
            learnCard.addView(tvLearnDetails)

            val btnResetLearn = AppCompatButton(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    (32 * d).toInt()
                ).apply { topMargin = (7 * d).toInt() }
                text = "Resetuj wyuczone godziny"
                textSize = 10.5f
                isAllCaps = false
                setPadding((10 * d).toInt(), 0, (10 * d).toInt(), 0)
                setTextColor(themedColor("#F8FAFC"))
                setThemedBackgroundResource(R.drawable.bg_card_pending)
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
                AlarmScheduler.scheduleAll(activity)
                refreshLearnBox()
                host.refreshAll()
                Toast.makeText(activity, "Zresetowano historię godzin dla: ${existing.name}", Toast.LENGTH_SHORT).show()
            }

            refreshLearnBox()
            root.addView(learnCard)
        }

        addLabel("Pory dnia (do odhaczania grupowego — można wybrać kilka)")
        val blocksRow = LinearLayout(activity).apply {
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
                val tintHex = if (active) "#F8FAFC" else "#64748B"
                btn.setThemedBackgroundResource(if (active) R.drawable.bg_card_due else R.drawable.bg_card_pending)
                btn.setTextColor(themedColor(tintHex))
                SupleSheetUi.setCompoundIconStart(
                    btn,
                    DashboardCardsRenderer.timeBlockIconRes(blk),
                    tintHex,
                    sizeDp = 12,
                    paddingDp = 4
                )
            }
        }
        TimeOfDayBlock.entries.forEachIndexed { idx, blk ->
            val btn = AppCompatButton(activity).apply {
                layoutParams = LinearLayout.LayoutParams(0, (38 * d).toInt(), 1f).apply {
                    if (idx > 0) marginStart = (4 * d).toInt()
                }
                text = blk.shortLabel
                textSize = 11f
                isAllCaps = false
                applyDisplayHeading(bold = true)
                gravity = Gravity.CENTER
            }
            blockButtons[blk] = btn
            blocksRow.addView(btn)
        }
        refreshBlockButtons()
        root.addView(blocksRow)

        val tvLiveInteraction = TextView(activity).apply {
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
            val prevVis = tvLiveInteraction.visibility
            if (!repo.getSettings().interactionHintsEnabled) {
                if (prevVis != View.GONE) animateRootLayout()
                tvLiveInteraction.visibility = View.GONE
                return
            }
            val draftName = etName.text.toString().trim()
            if (draftName.isBlank() && draftIngredientsNote.isBlank() && draftBundledItems.isEmpty()) {
                if (prevVis != View.GONE) animateRootLayout()
                tvLiveInteraction.visibility = View.GONE
                return
            }
            if (prevVis != View.VISIBLE) animateRootLayout()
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
                    tvLiveInteraction.setThemedBackgroundResource(R.drawable.bg_interaction_conflict)
                    tvLiveInteraction.setTextColor(themedColor("#FDE68A"))
                    tvLiveInteraction.text = "Limit dzienny (${relevantLimit.nutrient.displayName}): ${relevantLimit.formattedTotal()} / ${relevantLimit.formattedLimit()}\n${relevantLimit.nutrient.limitNote}"
                }
                relevantConflict != null -> {
                    tvLiveInteraction.visibility = View.VISIBLE
                    tvLiveInteraction.setThemedBackgroundResource(R.drawable.bg_interaction_conflict)
                    tvLiveInteraction.setTextColor(themedColor("#FDE68A"))
                    tvLiveInteraction.text = "Konflikt: ${relevantConflict.title}\n${relevantConflict.description}"
                }
                relevantSynergy != null -> {
                    tvLiveInteraction.visibility = View.VISIBLE
                    tvLiveInteraction.setThemedBackgroundResource(R.drawable.bg_interaction_synergy)
                    tvLiveInteraction.setTextColor(themedColor("#6EE7B7"))
                    tvLiveInteraction.text = "Synergia: ${relevantSynergy.title}\n${relevantSynergy.description}"
                }
                relevantTip != null -> {
                    tvLiveInteraction.visibility = View.VISIBLE
                    tvLiveInteraction.setThemedBackgroundResource(R.drawable.bg_fluid_glass_panel)
                    tvLiveInteraction.setTextColor(themedColor("#7DD3FC"))
                    tvLiveInteraction.text = "Wskazówka: ${relevantTip.title}\n${relevantTip.description}"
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
        val presetRow = LinearLayout(activity).apply {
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
                btn.setThemedBackgroundResource(if (active) R.drawable.bg_card_due else R.drawable.bg_card_pending)
                btn.setTextColor(if (active) themedColor("#F8FAFC") else themedColor("#64748B"))
            }
        }
        fun makePresetBtn(label: String, days: Set<Int>) = AppCompatButton(activity).apply {
            layoutParams = LinearLayout.LayoutParams(0, (34 * d).toInt(), 1f).apply {
                marginEnd = (4 * d).toInt()
            }
            text = label
            textSize = 11f
            isAllCaps = false
            setTextColor(themedColor("#CBD5E1"))
            setThemedBackgroundResource(R.drawable.bg_card_pending)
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

        val daysRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (6 * d).toInt() }
        }
        listOf(1 to "Pn", 2 to "Wt", 3 to "Śr", 4 to "Cz", 5 to "Pt", 6 to "So", 7 to "Nd").forEach { (num, lbl) ->
            val btn = AppCompatButton(activity).apply {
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
        val cycleLinkCard = SupleSheetUi.createGroupCard(activity, "Cyklowanie").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        cycleLinkCard.addView(TextView(activity).apply {
            text = if (curCyclePreview.isEnabled) {
                "${curCyclePreview.detailText} • Konfiguracja w Narzędzia → Cyklowanie."
            } else {
                "Aktywny stale. Cykle ON/OFF i sezonowe ustawisz w Narzędzia → Cyklowanie."
            }
            textSize = 11.5f
            gravity = Gravity.CENTER_VERTICAL
            setTextColor(themedColor("#94A3B8"))
            SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_cycle, "#38BDF8", sizeDp = 14, paddingDp = 6)
        })
        root.addView(cycleLinkCard)

        // Sekcja zapasu pojedynczego (ukrywana automatycznie, gdy kafelek ma podpiete suplementy)
        val singleStockContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val swStock = TactileToggleSwitch(activity).apply {
            contentDescription = "Śledź zapas w opakowaniu"
            setChecked(existing?.stockEnabled ?: true, animate = false, notifyListener = false)
        }
        val stockToggleRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = (44 * d).toInt()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (14 * d).toInt() }
            addView(TextView(activity).apply {
                text = "Śledź zapas w opakowaniu"
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(themedColor("#F8FAFC"))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = (10 * d).toInt()
                }
            })
            addView(swStock)
            setOnClickListener { swStock.toggleFromUser() }
        }
        singleStockContainer.addView(stockToggleRow)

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

        val tvBundleStockNote = TextView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
            text = "Zapas jest śledzony osobno dla każdego podpiętego suplementu u góry (schodzi automatycznie przy odhaczeniu kafelka)."
            textSize = 11f
            gravity = Gravity.CENTER_VERTICAL
            setTextColor(themedColor("#94A3B8"))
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
            animateRootLayout()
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
                val row = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setThemedBackgroundResource(R.drawable.bg_card_pending)
                    setPadding((10 * d).toInt(), (7 * d).toInt(), (6 * d).toInt(), (7 * d).toInt())
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        if (idx > 0) topMargin = (6 * d).toInt()
                    }
                }

                val subIcon = BarcodeProductLookup.inferIcon("${sub.name} ${sub.ingredientsNote}", sub.stockUnit)
                row.addView(ImageView(activity).apply {
                    layoutParams = LinearLayout.LayoutParams((26 * d).toInt(), (26 * d).toInt()).apply {
                        marginEnd = (8 * d).toInt()
                    }
                    setImageResource(SupplementIcons.drawableForIcon(subIcon))
                })
                val textCol = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                textCol.addView(TextView(activity).apply {
                    text = sub.name
                    textSize = 12.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(themedColor("#F8FAFC"))
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
                textCol.addView(TextView(activity).apply {
                    val unitInfo = if (sub.effectiveUnitsPerIntake() > 1) " (−${sub.effectiveUnitsPerIntake()}/klik)" else ""
                    text = "Dawka: ${sub.displayDose()}$unitInfo"
                    textSize = 11f
                    gravity = Gravity.CENTER_VERTICAL
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(themedColor("#7DD3FC"))
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_pill, "#7DD3FC", sizeDp = 12, paddingDp = 5)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (2 * d).toInt() }
                })
                if (sub.stockEnabled) {
                    textCol.addView(TextView(activity).apply {
                        text = "Zapas: ${sub.stockRemaining}/${maxOf(sub.stockCapacity, sub.stockRemaining)} ${sub.stockUnit}"
                        textSize = 10f
                        gravity = Gravity.CENTER_VERTICAL
                        setTextColor(themedColor("#94A3B8"))
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        SupleSheetUi.setCompoundIconStart(this, R.drawable.ic_ui_package, "#94A3B8", sizeDp = 11, paddingDp = 5)
                    })
                }
                row.addView(textCol)

                row.addView(TextView(activity).apply {
                    layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (36 * d).toInt()).apply {
                        marginEnd = (6 * d).toInt()
                    }
                    gravity = Gravity.CENTER
                    text = "✎"
                    textSize = 15f
                    setTextColor(themedColor("#CBD5E1"))
                    setThemedBackgroundResource(R.drawable.bg_circle_btn)
                    setOnClickListener { showBundledSubItemDialog(idx, null) }
                })

                row.addView(TextView(activity).apply {
                    layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (36 * d).toInt())
                    gravity = Gravity.CENTER
                    text = "✕"
                    textSize = 14f
                    setTextColor(themedColor("#FCA5A5"))
                    setThemedBackgroundResource(R.drawable.bg_circle_btn)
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
            refreshBlockButtons()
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
                        AlarmScheduler.cancelSupplementReminders(activity, mergedId)
                        NotificationHelper.cancelAllForSupplement(activity, mergedId)
                        repo.deleteSupplement(mergedId)
                    }
                }
                AlarmScheduler.scheduleAll(activity)
                host.refreshAll()
                Toast.makeText(activity, "Zapisano kafelek: $name", Toast.LENGTH_SHORT).show()
                host.maybePromptNotificationPermissionAfterFirstSupplement()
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

        if (activity.isFinishing || activity.isDestroyed) return
        val editorDialog = SupleSheetUi.createAnchoredOrBottomSheet(
            context = activity,
            anchorView = anchorView,
            title = if (isNew) "Nowy suplement" else "Edytuj: ${existing?.name}",
            subtitle = if (isNew) "Dodaj pojedynczy suplement lub zestaw" else "Zmień nazwę, ikony, pory dnia lub zapas",
            bodyView = root,
            actions = editorActions
        )
        try {
            editorDialog.show()
        } catch (_: Throwable) {
            AnchoredDialogMotion.dismissAnimated(editorDialog)
        }
    }

    private fun showConfirmDeleteSupplementSheet(item: SupplementItem) {
        val d = activity.resources.displayMetrics.density
        val body = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, (4 * d).toInt(), 0, (6 * d).toInt())
        }
        body.addView(TextView(activity).apply {
            text = "Czy na pewno chcesz usunąć suplement „${item.name}” z listy i widgetu? Tej operacji nie można cofnąć."
            textSize = 13.5f
            setTextColor(themedColor("#CBD5E1"))
            setLineSpacing(0f, 1.25f)
        })

        SupleSheetUi.createSheet(
            context = activity,
            title = "Usunąć suplement?",
            subtitle = item.name,
            bodyView = body,
            actions = listOf(
                SheetAction("Usuń", SheetActionStyle.DANGER) {
                    AlarmScheduler.cancelSupplementReminders(activity, item.id)
                    NotificationHelper.cancelAllForSupplement(activity, item.id)
                    repo.deleteSupplement(item.id)
                    AlarmScheduler.scheduleAll(activity)
                    host.refreshAll()
                    Toast.makeText(activity, "Usunięto ${item.name}", Toast.LENGTH_SHORT).show()
                },
                SheetAction("Anuluj", SheetActionStyle.SECONDARY)
            )
        ).show()
    }


}
