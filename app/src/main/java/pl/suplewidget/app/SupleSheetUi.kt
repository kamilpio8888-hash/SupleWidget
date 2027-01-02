package pl.suplewidget.app

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.widget.AppCompatButton
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.ImageViewCompat
import androidx.core.widget.NestedScrollView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog

enum class SheetActionStyle {
    PRIMARY,
    SECONDARY,
    DANGER
}

data class SheetAction(
    val label: String,
    val style: SheetActionStyle = SheetActionStyle.SECONDARY,
    val dismissAfterClick: Boolean = true,
    val onClick: (android.app.Dialog) -> Unit = {}
)

object SupleSheetUi {

    private const val SHEET_BLUR_BEHIND_RADIUS_PX = 22
    private const val SHEET_CHROME_TAG_KEY = 0x53555053 // "SUPS"

    private class SheetChromeRef(
        val outer: LinearLayout,
        val handle: View,
        val titleIcon: ImageView?,
        val titleIconTintHex: String,
        val titleView: TextView,
        val badgeView: TextView?,
        val subtitleView: TextView?,
        val closeButton: TextView?,
        val actionButtons: List<Pair<AppCompatButton, SheetActionStyle>>
    )

    fun styleSwitch(sw: SwitchCompat) {
        val p = AppUiPalette.current
        val states = arrayOf(
            intArrayOf(android.R.attr.state_checked),
            intArrayOf()
        )
        sw.thumbTintList = ColorStateList(
            states,
            intArrayOf(
                p.switchThumbOn,
                p.switchThumbOff
            )
        )
        sw.trackTintList = ColorStateList(
            states,
            intArrayOf(
                p.switchTrackOn,
                p.switchTrackOff
            )
        )
    }

    fun styleSeekBar(context: Context, seek: SeekBar) {
        val p = AppUiPalette.current
        val trackDrawable = ContextCompat.getDrawable(context, R.drawable.bg_seekbar_emerald)?.mutate()
        if (p.isLight && trackDrawable is android.graphics.drawable.LayerDrawable) {
            val bg = trackDrawable.findDrawableByLayerId(android.R.id.background)?.mutate()
            if (bg is android.graphics.drawable.GradientDrawable) {
                bg.setColor(p.seekTrackBg)
            }
        }
        seek.progressDrawable = trackDrawable
        seek.thumb = ContextCompat.getDrawable(context, R.drawable.bg_seekbar_thumb)
        seek.splitTrack = false
    }

    internal fun styleActionButton(btn: AppCompatButton, style: SheetActionStyle, p: AppUiPalette) {
        when (style) {
            SheetActionStyle.PRIMARY -> {
                AppUiPalette.applySurface(btn, R.drawable.bg_sheet_btn_primary, p)
                btn.setTextColor(p.onPrimaryButton)
            }
            SheetActionStyle.SECONDARY -> {
                AppUiPalette.applySurface(btn, R.drawable.bg_sheet_btn_secondary, p)
                btn.setTextColor(p.onSecondaryButton)
            }
            SheetActionStyle.DANGER -> {
                AppUiPalette.applySurface(btn, R.drawable.bg_sheet_btn_danger, p)
                btn.setTextColor(p.onDangerButton)
            }
        }
    }

    fun makeActionButton(
        context: Context,
        action: SheetAction,
        dialog: android.app.Dialog,
        heightDp: Int = 44
    ): AppCompatButton {
        val p = AppUiPalette.current
        val d = context.resources.displayMetrics.density
        return AppCompatButton(context).apply {
            text = action.label
            textSize = 13f
            isAllCaps = false
            gravity = Gravity.CENTER
            maxLines = 1
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
            applyDisplayHeading(bold = true)
            setPadding((14 * d).toInt(), 0, (14 * d).toInt(), 0)
            minHeight = (heightDp * d).toInt()
            minimumHeight = (heightDp * d).toInt()
            styleActionButton(this, action.style, p)
            setOnClickListener {
                action.onClick(dialog)
                if (action.dismissAfterClick) {
                    AnchoredDialogMotion.dismissAnimated(dialog)
                }
            }
        }
    }

    fun setCompoundIconStart(
        textView: TextView,
        iconRes: Int?,
        tintHex: String,
        sizeDp: Int = 15,
        paddingDp: Int = 6
    ) {
        if (iconRes == null) {
            textView.setCompoundDrawablesRelative(null, null, null, null)
            return
        }
        val d = textView.resources.displayMetrics.density
        val px = (sizeDp * d).toInt().coerceAtLeast(1)
        val drawable = ContextCompat.getDrawable(textView.context, iconRes)?.mutate() ?: return
        val wrapped = DrawableCompat.wrap(drawable)
        DrawableCompat.setTint(wrapped, AppUiPalette.current.adaptIconTint(tintHex))
        wrapped.setBounds(0, 0, px, px)
        textView.compoundDrawablePadding = (paddingDp * d).toInt()
        textView.setCompoundDrawablesRelative(wrapped, null, null, null)
    }

    /**
     * Włącza delikatne systemowe rozmycie tła za oknem arkusza na Androidzie 12+ (API 31+),
     * wyłącznie gdy urządzenie wspiera cross-window blur (bez rozmywania treści samego arkusza).
     */
    fun applySheetBehindWindowBlur(context: Context, dialog: BottomSheetDialog) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        try {
            val wm = context.getSystemService(WindowManager::class.java) ?: return
            if (!wm.isCrossWindowBlurEnabled) return
            val win = dialog.window ?: return
            win.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            win.attributes = win.attributes.apply {
                blurBehindRadius = SHEET_BLUR_BEHIND_RADIUS_PX
            }
        } catch (_: Throwable) {
            // Bezpieczny fallback do zwykłego dimu na urządzeniach bez wsparcia bluru
        }
    }

    /**
     * Przekolorowuje otwarte okno (zarówno AnchoredModalDialog, jak i BottomSheetDialog) na żywo
     * na podstawie aktualnego AppUiPalette — bez zamykania i tworzenia okna od nowa.
     */
    fun rethemeSheet(dialog: android.app.Dialog) {
        if (dialog !is BottomSheetDialog) {
            AnchoredDialogMotion.rethemeDialog(dialog)
            return
        }
        val p = AppUiPalette.current
        dialog.window?.let { win ->
            win.setDimAmount(if (p.isLight) 0.40f else 0.62f)
            @Suppress("DEPRECATION")
            win.navigationBarColor = if (p.isLight) p.sheetBg else Color.parseColor("#070D19")
            WindowCompat.getInsetsController(win, win.decorView).apply {
                isAppearanceLightNavigationBars = p.isLight
                isAppearanceLightStatusBars = p.isLight
            }
        }
        val chrome = dialog.window?.decorView?.getTag(SHEET_CHROME_TAG_KEY) as? SheetChromeRef ?: return
        AppUiPalette.applySurface(chrome.outer, R.drawable.bg_sheet_container, p)
        AppUiPalette.applySurface(chrome.handle, R.drawable.bg_sheet_handle, p)
        chrome.titleIcon?.let { iv ->
            ImageViewCompat.setImageTintList(iv, ColorStateList.valueOf(p.adaptIconTint(chrome.titleIconTintHex)))
        }
        chrome.titleView.setTextColor(p.textPrimary)
        chrome.badgeView?.let { badge ->
            badge.setTextColor(if (p.isLight) p.pillDoneText else Color.parseColor("#34D399"))
            AppUiPalette.applySurface(badge, R.drawable.bg_version_badge, p)
        }
        chrome.subtitleView?.setTextColor(p.textSecondary)
        chrome.closeButton?.let { btnClose ->
            btnClose.setTextColor(if (p.isLight) p.textSecondary else Color.parseColor("#CBD5E1"))
            AppUiPalette.applySurface(btnClose, R.drawable.bg_sheet_close_btn, p)
        }
        chrome.actionButtons.forEach { (btn, style) ->
            styleActionButton(btn, style, p)
        }
    }

    fun createAnchoredOrBottomSheet(
        context: Context,
        anchorView: View?,
        title: String,
        subtitle: String? = null,
        badgeText: String? = null,
        bodyView: View,
        actions: List<SheetAction> = emptyList(),
        cancelable: Boolean = true,
        wrapInScroll: Boolean = true,
        showCloseButton: Boolean = true,
        titleIconRes: Int? = null,
        titleIconTintHex: String = "#34D399"
    ): android.app.Dialog {
        if (anchorView != null) {
            return AnchoredDialogMotion.createAnchoredDialog(
                context = context,
                anchorView = anchorView,
                title = title,
                subtitle = subtitle,
                badgeText = badgeText,
                bodyView = bodyView,
                actions = actions,
                cancelable = cancelable,
                wrapInScroll = wrapInScroll,
                showCloseButton = showCloseButton,
                titleIconRes = titleIconRes,
                titleIconTintHex = titleIconTintHex
            )
        }
        return createSheet(
            context = context,
            title = title,
            subtitle = subtitle,
            badgeText = badgeText,
            bodyView = bodyView,
            actions = actions,
            cancelable = cancelable,
            wrapInScroll = wrapInScroll,
            showCloseButton = showCloseButton,
            titleIconRes = titleIconRes,
            titleIconTintHex = titleIconTintHex
        )
    }

    fun createSheet(
        context: Context,
        title: String,
        subtitle: String? = null,
        badgeText: String? = null,
        bodyView: View,
        actions: List<SheetAction> = emptyList(),
        cancelable: Boolean = true,
        wrapInScroll: Boolean = true,
        showCloseButton: Boolean = true,
        titleIconRes: Int? = null,
        titleIconTintHex: String = "#34D399"
    ): BottomSheetDialog {
        val p = AppUiPalette.current
        val d = context.resources.displayMetrics.density
        val dialog = BottomSheetDialog(context, R.style.Theme_SupleWidget_BottomSheet)
        dialog.setCancelable(cancelable)
        dialog.setCanceledOnTouchOutside(cancelable)
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        val outer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            AppUiPalette.applySurface(this, R.drawable.bg_sheet_container, p)
            setPadding(0, (10 * d).toInt(), 0, (14 * d).toInt())
        }

        val handle = View(context).apply {
            layoutParams = LinearLayout.LayoutParams((42 * d).toInt(), (4 * d).toInt()).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = (12 * d).toInt()
            }
            AppUiPalette.applySurface(this, R.drawable.bg_sheet_handle, p)
        }
        outer.addView(handle)

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((18 * d).toInt(), 0, (16 * d).toInt(), (10 * d).toInt())
        }

        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val titleLine = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        var titleIconRef: ImageView? = null
        if (titleIconRes != null) {
            titleIconRef = ImageView(context).apply {
                layoutParams = LinearLayout.LayoutParams((20 * d).toInt(), (20 * d).toInt()).apply {
                    marginEnd = (8 * d).toInt()
                }
                setImageResource(titleIconRes)
                ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(p.adaptIconTint(titleIconTintHex)))
            }
            titleLine.addView(titleIconRef)
        }
        val titleView = TextView(context).apply {
            text = title
            textSize = 18.5f
            applyDisplayHeading(bold = true)
            setTextColor(p.textPrimary)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        titleLine.addView(titleView)

        var badgeViewRef: TextView? = null
        if (!badgeText.isNullOrBlank()) {
            badgeViewRef = TextView(context).apply {
                text = badgeText
                textSize = 10.5f
                applyTabularNumbers(bold = true)
                setTextColor(if (p.isLight) p.pillDoneText else Color.parseColor("#34D399"))
                AppUiPalette.applySurface(this, R.drawable.bg_version_badge, p)
                setPadding((8 * d).toInt(), (3 * d).toInt(), (8 * d).toInt(), (3 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = (8 * d).toInt() }
            }
            titleLine.addView(badgeViewRef)
        }
        titleCol.addView(titleLine)

        var subtitleViewRef: TextView? = null
        if (!subtitle.isNullOrBlank()) {
            subtitleViewRef = TextView(context).apply {
                text = subtitle
                textSize = 11.5f
                applyDisplayHeading(bold = false)
                setTextColor(p.textSecondary)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (2 * d).toInt() }
            }
            titleCol.addView(subtitleViewRef)
        }
        header.addView(titleCol)

        var closeBtnRef: TextView? = null
        if (showCloseButton && cancelable) {
            closeBtnRef = TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (36 * d).toInt()).apply {
                    marginStart = (10 * d).toInt()
                }
                gravity = Gravity.CENTER
                text = "✕"
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (p.isLight) p.textSecondary else Color.parseColor("#CBD5E1"))
                AppUiPalette.applySurface(this, R.drawable.bg_sheet_close_btn, p)
                setOnClickListener { dialog.dismiss() }
            }
            header.addView(closeBtnRef)
        }
        outer.addView(header)

        val maxBodyHeight = (context.resources.displayMetrics.heightPixels * 0.72f).toInt()
        if (wrapInScroll) {
            val scroll = NestedScrollView(context).apply {
                isFillViewport = false
                overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            }
            scroll.addView(bodyView)
            val bodyFrame = FrameLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            bodyFrame.addView(
                scroll,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                )
            )
            scroll.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                if (v.height > maxBodyHeight) {
                    val lp = v.layoutParams
                    lp.height = maxBodyHeight
                    v.layoutParams = lp
                }
            }
            outer.addView(bodyFrame)
        } else {
            outer.addView(
                bodyView,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }

        val actionButtonRefs = mutableListOf<Pair<AppCompatButton, SheetActionStyle>>()
        if (actions.isNotEmpty()) {
            val footer = LinearLayout(context).apply {
                orientation = if (actions.size >= 3) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
                setPadding((16 * d).toInt(), (12 * d).toInt(), (16 * d).toInt(), (2 * d).toInt())
            }
            if (actions.size <= 2) {
                actions.forEachIndexed { idx, act ->
                    val btn = makeActionButton(context, act, dialog)
                    actionButtonRefs.add(Pair(btn, act.style))
                    val lp = LinearLayout.LayoutParams(0, (44 * d).toInt(), 1f).apply {
                        if (idx > 0) marginStart = (8 * d).toInt()
                    }
                    footer.addView(btn, lp)
                }
            } else {
                val primaryBtn = makeActionButton(context, actions[0], dialog)
                actionButtonRefs.add(Pair(primaryBtn, actions[0].style))
                footer.addView(
                    primaryBtn,
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (44 * d).toInt())
                )
                val secRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (8 * d).toInt() }
                }
                actions.drop(1).forEachIndexed { idx, act ->
                    val btn = makeActionButton(context, act, dialog, heightDp = 40)
                    actionButtonRefs.add(Pair(btn, act.style))
                    val lp = LinearLayout.LayoutParams(0, (40 * d).toInt(), 1f).apply {
                        if (idx > 0) marginStart = (8 * d).toInt()
                    }
                    secRow.addView(btn, lp)
                }
                footer.addView(secRow)
            }
            outer.addView(footer)
        }

        val baseTopPad = (10 * d).toInt()
        val baseBottomPad = (14 * d).toInt()
        ViewCompat.setOnApplyWindowInsetsListener(outer) { v, insets ->
            val sys = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(
                sys.left,
                baseTopPad,
                sys.right,
                baseBottomPad + maxOf(sys.bottom, ime.bottom)
            )
            insets
        }

        dialog.setContentView(outer)
        val chromeRef = SheetChromeRef(
            outer = outer,
            handle = handle,
            titleIcon = titleIconRef,
            titleIconTintHex = titleIconTintHex,
            titleView = titleView,
            badgeView = badgeViewRef,
            subtitleView = subtitleViewRef,
            closeButton = closeBtnRef,
            actionButtons = actionButtonRefs
        )
        dialog.window?.decorView?.setTag(SHEET_CHROME_TAG_KEY, chromeRef)

        dialog.setOnShowListener {
            val activePalette = AppUiPalette.current
            applySheetBehindWindowBlur(context, dialog)
            dialog.window?.let { win ->
                win.setDimAmount(if (activePalette.isLight) 0.40f else 0.62f)
                @Suppress("DEPRECATION")
                win.navigationBarColor = if (activePalette.isLight) activePalette.sheetBg else Color.parseColor("#070D19")
                WindowCompat.getInsetsController(win, win.decorView).apply {
                    isAppearanceLightNavigationBars = activePalette.isLight
                    isAppearanceLightStatusBars = activePalette.isLight
                }
            }
            val sheet = dialog.findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)
            if (sheet != null) {
                sheet.setBackgroundColor(Color.TRANSPARENT)
                sheet.alpha = 1f
                val behavior = BottomSheetBehavior.from(sheet)
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
                behavior.skipCollapsed = true
                behavior.isDraggable = cancelable
            }
            ViewCompat.requestApplyInsets(outer)
        }
        return dialog
    }

    fun showInfoSheet(
        context: Context,
        title: String,
        message: String,
        subtitle: String? = null,
        actions: List<SheetAction> = listOf(SheetAction("OK", SheetActionStyle.PRIMARY)),
        titleIconRes: Int? = null,
        titleIconTintHex: String = "#34D399"
    ): BottomSheetDialog {
        val p = AppUiPalette.current
        val d = context.resources.displayMetrics.density
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((18 * d).toInt(), (2 * d).toInt(), (18 * d).toInt(), (4 * d).toInt())
        }
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            AppUiPalette.applySurface(this, R.drawable.bg_bento_group, p)
            setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
        }
        card.addView(TextView(context).apply {
            text = message
            textSize = 13f
            setLineSpacing(3 * d, 1.0f)
            setTextColor(if (p.isLight) p.textPrimary else Color.parseColor("#CBD5E1"))
        })
        box.addView(card)
        val dialog = createSheet(
            context = context,
            title = title,
            subtitle = subtitle,
            bodyView = box,
            actions = actions,
            titleIconRes = titleIconRes,
            titleIconTintHex = titleIconTintHex
        )
        dialog.show()
        return dialog
    }

    fun showActionListSheet(
        context: Context,
        title: String,
        subtitle: String? = null,
        items: List<Pair<String, String>>,
        titleIconRes: Int? = null,
        titleIconTintHex: String = "#34D399",
        itemIcons: List<Pair<Int, String>?>? = null,
        onSelect: (Int) -> Unit
    ): BottomSheetDialog {
        val d = context.resources.displayMetrics.density
        var dialogRef: BottomSheetDialog? = null
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (2 * d).toInt(), (16 * d).toInt(), (6 * d).toInt())
        }
        val group = createGroupCard(context, null)
        items.forEachIndexed { idx, (label, sub) ->
            if (idx > 0) group.addView(createDivider(context))
            val iconSpec = itemIcons?.getOrNull(idx)
            group.addView(
                createChevronRow(
                    context = context,
                    iconText = null,
                    title = label,
                    subtitle = sub.ifBlank { null },
                    iconRes = iconSpec?.first,
                    iconTintHex = iconSpec?.second ?: "#38BDF8"
                ) {
                    dialogRef?.dismiss()
                    onSelect(idx)
                }
            )
        }
        box.addView(group)
        val dialog = createSheet(
            context = context,
            title = title,
            subtitle = subtitle,
            bodyView = box,
            actions = listOf(SheetAction("Anuluj", SheetActionStyle.SECONDARY)),
            titleIconRes = titleIconRes,
            titleIconTintHex = titleIconTintHex
        )
        dialogRef = dialog
        dialog.show()
        return dialog
    }

    fun createGroupCard(context: Context, sectionTitle: String?): LinearLayout {
        val p = AppUiPalette.current
        val d = context.resources.displayMetrics.density
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            AppUiPalette.applySurface(this, R.drawable.bg_bento_group, p)
            setPadding((14 * d).toInt(), (10 * d).toInt(), (14 * d).toInt(), (8 * d).toInt())
            if (!sectionTitle.isNullOrBlank()) {
                addView(TextView(context).apply {
                    text = sectionTitle.uppercase()
                    textSize = 10.5f
                    letterSpacing = 0.08f
                    applyDisplayHeading(bold = true)
                    setTextColor(p.textMuted)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = (6 * d).toInt() }
                })
            }
        }
    }

    fun createDivider(context: Context): View {
        val p = AppUiPalette.current
        val d = context.resources.displayMetrics.density
        return View(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (1 * d).toInt().coerceAtLeast(1)
            ).apply {
                topMargin = (2 * d).toInt()
                bottomMargin = (2 * d).toInt()
            }
            setBackgroundColor(p.divider)
        }
    }

    fun createIconBadge(
        context: Context,
        iconRes: Int,
        tintHex: String = "#38BDF8",
        sizeDp: Int = 34
    ): FrameLayout {
        val p = AppUiPalette.current
        val d = context.resources.displayMetrics.density
        val px = (sizeDp * d).toInt()
        val iconPx = ((sizeDp * 0.54f) * d).toInt()
        return FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(px, px).apply {
                marginEnd = (12 * d).toInt()
            }
            AppUiPalette.applySurface(this, R.drawable.bg_obsidian_icon_circle, p)
            addView(ImageView(context).apply {
                layoutParams = FrameLayout.LayoutParams(iconPx, iconPx, Gravity.CENTER)
                setImageResource(iconRes)
                ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(p.adaptIconTint(tintHex)))
            })
        }
    }

    fun createToggleRow(
        context: Context,
        iconText: String = "",
        title: String,
        subtitle: String,
        checked: Boolean,
        iconRes: Int? = null,
        iconTintHex: String = "#38BDF8",
        playHapticOnToggle: Boolean = true,
        onToggle: (Boolean) -> Unit
    ): Pair<LinearLayout, TactileToggleSwitch> {
        val p = AppUiPalette.current
        val d = context.resources.displayMetrics.density
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = (48 * d).toInt()
            setPadding(0, (8 * d).toInt(), 0, (8 * d).toInt())
        }

        if (iconRes != null) {
            row.addView(createIconBadge(context, iconRes, iconTintHex))
        } else if (iconText.isNotBlank()) {
            val iconBadge = TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams((34 * d).toInt(), (34 * d).toInt()).apply {
                    marginEnd = (12 * d).toInt()
                }
                gravity = Gravity.CENTER
                text = iconText
                textSize = 15f
                setTextColor(p.textPrimary)
                AppUiPalette.applySurface(this, R.drawable.bg_obsidian_icon_circle, p)
            }
            row.addView(iconBadge)
        }

        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = (10 * d).toInt()
            }
        }
        textCol.addView(TextView(context).apply {
            text = title
            textSize = 13.5f
            applyDisplayHeading(bold = true)
            setTextColor(p.textPrimary)
        })
        textCol.addView(TextView(context).apply {
            text = subtitle
            textSize = 11f
            setTextColor(p.textSecondary)
            breakStrategy = android.text.Layout.BREAK_STRATEGY_SIMPLE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (1 * d).toInt() }
        })
        row.addView(textCol)

        val sw = TactileToggleSwitch(context).apply {
            contentDescription = title
            this.playHapticOnToggle = playHapticOnToggle
            setChecked(checked, animate = false, notifyListener = false)
            setOnCheckedChangeListener { _, isNowChecked ->
                onToggle(isNowChecked)
            }
        }
        row.addView(sw)

        row.setOnClickListener {
            if (!sw.isEnabled) return@setOnClickListener
            sw.toggleFromUser()
        }

        return Pair(row, sw)
    }

    fun createChevronRow(
        context: Context,
        iconText: String? = null,
        title: String,
        subtitle: String? = null,
        trailingPill: String? = null,
        trailingPillHighlight: Boolean = false,
        iconRes: Int? = null,
        iconTintHex: String = "#38BDF8",
        onClick: () -> Unit
    ): LinearLayout {
        val p = AppUiPalette.current
        val d = context.resources.displayMetrics.density
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = (48 * d).toInt()
            setPadding(0, (9 * d).toInt(), 0, (9 * d).toInt())
            setOnClickListener { onClick() }
        }

        if (iconRes != null) {
            row.addView(createIconBadge(context, iconRes, iconTintHex))
        } else if (!iconText.isNullOrBlank()) {
            row.addView(TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams((34 * d).toInt(), (34 * d).toInt()).apply {
                    marginEnd = (12 * d).toInt()
                }
                gravity = Gravity.CENTER
                text = iconText
                textSize = 15f
                setTextColor(p.textPrimary)
                AppUiPalette.applySurface(this, R.drawable.bg_obsidian_icon_circle, p)
            })
        }

        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = (8 * d).toInt()
            }
        }
        textCol.addView(TextView(context).apply {
            text = title
            textSize = 13.5f
            applyDisplayHeading(bold = true)
            setTextColor(p.textPrimary)
        })
        if (!subtitle.isNullOrBlank()) {
            textCol.addView(TextView(context).apply {
                text = subtitle
                textSize = 11f
                setTextColor(p.textSecondary)
                breakStrategy = android.text.Layout.BREAK_STRATEGY_SIMPLE
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (1 * d).toInt() }
            })
        }
        row.addView(textCol)

        if (!trailingPill.isNullOrBlank()) {
            row.addView(TextView(context).apply {
                text = trailingPill
                textSize = 10.5f
                applyTabularNumbers(bold = true)
                setTextColor(
                    if (trailingPillHighlight) {
                        if (p.isLight) p.pillInfoText else Color.parseColor("#E0F2FE")
                    } else {
                        if (p.isLight) p.pillDoneText else Color.parseColor("#34D399")
                    }
                )
                AppUiPalette.applySurface(
                    this,
                    if (trailingPillHighlight) R.drawable.bg_version_badge_update else R.drawable.bg_version_badge,
                    p
                )
                setPadding((8 * d).toInt(), (3 * d).toInt(), (8 * d).toInt(), (3 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (8 * d).toInt() }
            })
        }

        row.addView(TextView(context).apply {
            text = "›"
            textSize = 19f
            setTextColor(p.iconNeutral)
        })

        return row
    }
}
