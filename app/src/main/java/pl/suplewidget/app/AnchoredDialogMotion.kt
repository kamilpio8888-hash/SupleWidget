package pl.suplewidget.app

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatDialog
import androidx.appcompat.widget.AppCompatButton
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.ImageViewCompat
import androidx.core.widget.NestedScrollView
import java.lang.ref.WeakReference
import kotlin.math.roundToInt

/**
 * Przestrzenne rozwijanie i chowanie okien modalnych bezpośrednio z klikniętego widoku (Anchored Container Transform).
 * Wykorzystuje wyłącznie natywne API Androida, bez zewnętrznych zależności i bez statycznych referencji do View/Activity.
 */
object AnchoredDialogMotion {

    const val OPEN_DURATION_MS = 290L
    const val CLOSE_DURATION_MS = 230L
    const val MIN_ANCHOR_SCALE = 0.18f
    const val MAX_ANCHOR_SCALE = 0.86f
    const val MAX_SCALE_ASPECT_RATIO = 1.35f
    const val CARD_FADE_IN_FRACTION = 0.34f
    private const val BLUR_BEHIND_RADIUS_PX = 22

    private val EASE_COLLAPSE: PathInterpolator by lazy { PathInterpolator(0.32f, 0f, 0.18f, 1f) }

    data class AnchorRect(
        val left: Int,
        val top: Int,
        val width: Int,
        val height: Int
    ) {
        val isValid: Boolean get() = width > 0 && height > 0
        val centerX: Float get() = left + width * 0.5f
        val centerY: Float get() = top + height * 0.5f
    }

    data class AnchoredTransformParams(
        val translationX: Float,
        val translationY: Float,
        val scaleX: Float,
        val scaleY: Float
    )

    /**
     * Wybiera aktualne położenie anchorView (jeśli widok nadal jest przypięty i ma dodatni rozmiar),
     * z bezpiecznym fallbackiem do współrzędnych zapamiętanych przed otwarciem okna.
     */
    fun resolveActiveAnchorRect(
        liveAnchor: AnchorRect?,
        fallbackAnchor: AnchorRect?
    ): AnchorRect? {
        if (liveAnchor != null && liveAnchor.isValid) return liveAnchor
        if (fallbackAnchor != null && fallbackAnchor.isValid) return fallbackAnchor
        return null
    }

    /**
     * Czysta funkcja wyliczająca parametry geometryczne (translationX, translationY, scaleX, scaleY)
     * od środka pływającej karty do środka klikniętego widoku źródłowego, z bezpiecznym ograniczeniem
     * skali minimalnej/maksymalnej oraz proporcji boków, aby uniknąć deformacji układu.
     */
    fun computeTransformParams(
        anchor: AnchorRect?,
        card: AnchorRect,
        minScale: Float = MIN_ANCHOR_SCALE,
        maxScale: Float = MAX_ANCHOR_SCALE
    ): AnchoredTransformParams {
        if (!card.isValid || anchor == null || !anchor.isValid) {
            return AnchoredTransformParams(
                translationX = 0f,
                translationY = 0f,
                scaleX = 0.90f,
                scaleY = 0.90f
            )
        }
        val dx = anchor.centerX - card.centerX
        val dy = anchor.centerY - card.centerY
        val rawX = (anchor.width.toFloat() / card.width.toFloat()).coerceIn(minScale, maxScale)
        val rawY = (anchor.height.toFloat() / card.height.toFloat()).coerceIn(minScale, maxScale)
        val safeX = rawX.coerceAtMost((rawY * MAX_SCALE_ASPECT_RATIO).coerceAtMost(maxScale))
        val safeY = rawY.coerceAtMost((rawX * MAX_SCALE_ASPECT_RATIO).coerceAtMost(maxScale))
        return AnchoredTransformParams(
            translationX = dx,
            translationY = dy,
            scaleX = safeX,
            scaleY = safeY
        )
    }

    /**
     * Szybkie osiągnięcie pełnej nieprzezroczystości karty w pierwszych ~34% ruchu otwierającego,
     * aby treść okna nie mieszała się z ostrym tekstem spod spodu.
     */
    fun computeOpenCardAlpha(linearFraction: Float): Float {
        return (linearFraction.coerceIn(0f, 1f) / CARD_FADE_IN_FRACTION).coerceIn(0f, 1f)
    }

    /**
     * Krycie karty podczas zwijania do ikony: karta pozostaje pełna na samym początku ruchu,
     * a następnie płynnie wygasa do 0 wraz ze zbliżaniem się do punktu źródłowego.
     */
    fun computeCloseCardAlpha(linearFraction: Float): Float {
        val t = linearFraction.coerceIn(0f, 1f)
        if (t <= 0.14f) return 1f
        return (1f - ((t - 0.14f) / 0.86f)).coerceIn(0f, 1f)
    }

    fun captureViewRectOnScreen(view: View?): AnchorRect? {
        val v = view ?: return null
        if (!v.isAttachedToWindow || !v.isShown || v.width <= 0 || v.height <= 0) return null
        val loc = IntArray(2)
        v.getLocationOnScreen(loc)
        return AnchorRect(
            left = loc[0],
            top = loc[1],
            width = v.width,
            height = v.height
        )
    }

    private fun buildFloatingCardBackground(context: Context, p: AppUiPalette): Drawable {
        val d = context.resources.displayMetrics.density
        val insetPx = (1 * d).toInt().coerceAtLeast(1)
        val outerRadius = context.resources.getDimension(R.dimen.radius_panel)
        val innerRadius = (outerRadius - insetPx).coerceAtLeast(0f)

        // Wysokie krycie 97–98% gwarantuje zero prześwitywania tekstu spod karty w trakcie ruchu
        val fillColor = if (p.isLight) 0xFCFFFFFF.toInt() else 0xFA0B1320.toInt()
        val sheenTopColor = if (p.isLight) 0xD9FFFFFF.toInt() else 0x24FFFFFF

        val base = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fillColor)
            cornerRadius = outerRadius
            setStroke(insetPx, p.sheetStroke)
        }
        val topSheen = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(sheenTopColor, 0x08FFFFFF, 0x00FFFFFF)
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = innerRadius
        }
        return LayerDrawable(arrayOf(base, topSheen)).apply {
            setLayerInset(1, insetPx, insetPx, insetPx, insetPx)
        }
    }

    /**
     * Kontener pływającej karty, który przy krótkiej zawartości dopasowuje wysokość do treści (WRAP_CONTENT),
     * a przy długich formularzach lub wysuniętej klawiaturze (SOFT_INPUT_ADJUST_RESIZE / IME insets)
     * utrzymuje widoczny nagłówek i dolne przyciski, przewijając środek w NestedScrollView.
     */
    private class AdaptiveFloatingCardLayout(context: Context) : LinearLayout(context) {
        var headerChild: View? = null
        var scrollChild: NestedScrollView? = null
        var footerChild: View? = null

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val hMode = MeasureSpec.getMode(heightMeasureSpec)
            val hSize = MeasureSpec.getSize(heightMeasureSpec)
            val scroll = scrollChild
            if (hMode == MeasureSpec.UNSPECIFIED || hSize <= 0 || scroll == null) {
                super.onMeasure(widthMeasureSpec, heightMeasureSpec)
                return
            }

            val padV = paddingTop + paddingBottom
            var fixedHeight = padV
            headerChild?.takeIf { it.visibility != View.GONE }?.let { hdr ->
                measureChildWithMargins(hdr, widthMeasureSpec, 0, MeasureSpec.makeMeasureSpec(hSize, MeasureSpec.AT_MOST), 0)
                val lp = hdr.layoutParams as MarginLayoutParams
                fixedHeight += hdr.measuredHeight + lp.topMargin + lp.bottomMargin
            }
            footerChild?.takeIf { it.visibility != View.GONE }?.let { ftr ->
                measureChildWithMargins(ftr, widthMeasureSpec, 0, MeasureSpec.makeMeasureSpec(hSize, MeasureSpec.AT_MOST), 0)
                val lp = ftr.layoutParams as MarginLayoutParams
                fixedHeight += ftr.measuredHeight + lp.topMargin + lp.bottomMargin
            }

            val minScrollPx = (84 * resources.displayMetrics.density).toInt()
            val maxScrollH = (hSize - fixedHeight).coerceAtLeast(minScrollPx)
            val childWidthSpec = getChildMeasureSpec(
                widthMeasureSpec,
                paddingLeft + paddingRight,
                scroll.layoutParams.width
            )
            scroll.measure(
                childWidthSpec,
                MeasureSpec.makeMeasureSpec(maxScrollH, MeasureSpec.AT_MOST)
            )
            val scrollLp = scroll.layoutParams as MarginLayoutParams
            val totalHeight = (fixedHeight + scroll.measuredHeight + scrollLp.topMargin + scrollLp.bottomMargin)
                .coerceAtMost(hSize)

            val resolvedW = resolveSize(MeasureSpec.getSize(widthMeasureSpec), widthMeasureSpec)
            val resolvedH = if (hMode == MeasureSpec.EXACTLY) hSize else totalHeight
            setMeasuredDimension(resolvedW, resolvedH)
        }
    }

    fun createAnchoredDialog(
        context: Context,
        anchorView: View,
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
    ): Dialog {
        val p = AppUiPalette.current
        val d = context.resources.displayMetrics.density
        val initialAnchorBounds = captureViewRectOnScreen(anchorView)
        val anchorRef = WeakReference(anchorView)

        val dialog = AnchoredModalDialog(
            context = context,
            anchorRef = anchorRef,
            initialAnchorBounds = initialAnchorBounds,
            isCancelableModal = cancelable
        )

        val scrimContainer = FrameLayout(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            if (cancelable) {
                setOnClickListener { dialog.dismiss() }
            }
        }

        val maxCardWidthPx = (520 * d).toInt()
        val screenWidthPx = context.resources.displayMetrics.widthPixels
        val sideMarginPx = (14 * d).toInt()
        val cardWidthPx = (screenWidthPx - sideMarginPx * 2).coerceAtLeast((260 * d).toInt()).coerceAtMost(maxCardWidthPx)

        val card = AdaptiveFloatingCardLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                cardWidthPx,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
            background = buildFloatingCardBackground(context, p)
            outlineProvider = ViewOutlineProvider.BACKGROUND
            clipToOutline = true
            elevation = 16f * d
            setPadding(0, (14 * d).toInt(), 0, (14 * d).toInt())
            isClickable = true
            isFocusable = false
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((18 * d).toInt(), 0, (16 * d).toInt(), (10 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val titleLine = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        if (titleIconRes != null) {
            titleLine.addView(ImageView(context).apply {
                layoutParams = LinearLayout.LayoutParams((20 * d).toInt(), (20 * d).toInt()).apply {
                    marginEnd = (8 * d).toInt()
                }
                setImageResource(titleIconRes)
                ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(p.adaptIconTint(titleIconTintHex)))
            })
        }
        titleLine.addView(TextView(context).apply {
            text = title
            textSize = 18f
            applyDisplayHeading(bold = true)
            setTextColor(p.textPrimary)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        })
        if (!badgeText.isNullOrBlank()) {
            titleLine.addView(TextView(context).apply {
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
            })
        }
        titleCol.addView(titleLine)

        if (!subtitle.isNullOrBlank()) {
            titleCol.addView(TextView(context).apply {
                text = subtitle
                textSize = 11.5f
                applyDisplayHeading(bold = false)
                setTextColor(p.textSecondary)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (2 * d).toInt() }
            })
        }
        header.addView(titleCol)

        if (showCloseButton && cancelable) {
            header.addView(TextView(context).apply {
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
            })
        }
        card.addView(header)
        card.headerChild = header

        val scroll = NestedScrollView(context).apply {
            isFillViewport = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        if (wrapInScroll) {
            scroll.addView(
                bodyView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                )
            )
            card.addView(scroll)
            card.scrollChild = scroll
        } else {
            card.addView(
                bodyView,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }

        if (actions.isNotEmpty()) {
            val footer = LinearLayout(context).apply {
                orientation = if (actions.size >= 3) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
                setPadding((16 * d).toInt(), (12 * d).toInt(), (16 * d).toInt(), (2 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            if (actions.size <= 2) {
                actions.forEachIndexed { idx, act ->
                    val btn = SupleSheetUi.makeActionButton(context, act, dialog)
                    val lp = LinearLayout.LayoutParams(0, (44 * d).toInt(), 1f).apply {
                        if (idx > 0) marginStart = (8 * d).toInt()
                    }
                    footer.addView(btn, lp)
                }
            } else {
                val primaryBtn = SupleSheetUi.makeActionButton(context, actions[0], dialog)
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
                    val btn = SupleSheetUi.makeActionButton(context, act, dialog, heightDp = 40)
                    val lp = LinearLayout.LayoutParams(0, (40 * d).toInt(), 1f).apply {
                        if (idx > 0) marginStart = (8 * d).toInt()
                    }
                    secRow.addView(btn, lp)
                }
                footer.addView(secRow)
            }
            card.addView(footer)
            card.footerChild = footer
        }

        val vMarginPx = (14 * d).toInt()
        ViewCompat.setOnApplyWindowInsetsListener(scrimContainer) { v, insets ->
            val sys = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val bottomInset = maxOf(sys.bottom, ime.bottom)
            v.setPadding(
                sys.left + sideMarginPx,
                sys.top + vMarginPx,
                sys.right + sideMarginPx,
                bottomInset + vMarginPx
            )
            insets
        }

        scrimContainer.addView(card)
        dialog.bindViews(scrimContainer, card)
        return dialog
    }

    private class AnchoredModalDialog(
        context: Context,
        private val anchorRef: WeakReference<View>,
        private var initialAnchorBounds: AnchorRect?,
        private val isCancelableModal: Boolean
    ) : AppCompatDialog(context, R.style.Theme_SupleWidget_AnchoredDialog) {

        private var scrimView: FrameLayout? = null
        private var cardView: View? = null
        private var activeAnimator: ValueAnimator? = null
        private var isDismissing: Boolean = false
        private var forceImmediateDismiss: Boolean = false

        private val maxScrimAlpha: Int
            get() = if (AppUiPalette.current.isLight) 108 else 164 // ~0.42f Jasny, ~0.64f Ciemny

        fun bindViews(scrim: FrameLayout, card: View) {
            this.scrimView = scrim
            this.cardView = card
            setContentView(scrim)
        }

        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            setCancelable(isCancelableModal)
            setCanceledOnTouchOutside(isCancelableModal)

            onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(isCancelableModal) {
                override fun handleOnBackPressed() {
                    if (isCancelableModal) {
                        dismiss()
                    }
                }
            })

            window?.let { win ->
                win.setWindowAnimations(0)
                WindowCompat.setDecorFitsSystemWindows(win, false)
                win.setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT
                )
                win.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                @Suppress("DEPRECATION")
                win.setSoftInputMode(
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                        WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
                )
                @Suppress("DEPRECATION")
                win.statusBarColor = Color.TRANSPARENT
                @Suppress("DEPRECATION")
                win.navigationBarColor = Color.TRANSPARENT
                val isLight = AppUiPalette.current.isLight
                WindowCompat.getInsetsController(win, win.decorView).apply {
                    isAppearanceLightStatusBars = isLight
                    isAppearanceLightNavigationBars = isLight
                }
            }
        }

        override fun show() {
            // Odczytaj najświeższe współrzędne anchorView tuż przed pokazaniem okna
            captureViewRectOnScreen(anchorRef.get())?.let { fresh ->
                initialAnchorBounds = fresh
            }
            super.show()

            val scrim = scrimView ?: return
            val card = cardView ?: return
            ViewCompat.requestApplyInsets(scrim)

            if (!UiMotionHelper.areAnimationsEnabled(context)) {
                applyScrimFraction(1f)
                applyBehindBlurRadius(BLUR_BEHIND_RADIUS_PX)
                card.alpha = 1f
                card.scaleX = 1f
                card.scaleY = 1f
                card.translationX = 0f
                card.translationY = 0f
                return
            }

            applyScrimFraction(0f)
            card.alpha = 0f

            card.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    if (card.viewTreeObserver.isAlive) {
                        card.viewTreeObserver.removeOnPreDrawListener(this)
                    }
                    if (isDismissing) return true

                    card.translationX = 0f
                    card.translationY = 0f
                    card.scaleX = 1f
                    card.scaleY = 1f
                    card.pivotX = card.width * 0.5f
                    card.pivotY = card.height * 0.5f

                    val cardLoc = IntArray(2)
                    card.getLocationOnScreen(cardLoc)
                    val cardRect = AnchorRect(cardLoc[0], cardLoc[1], card.width, card.height)
                    val activeAnchor = resolveActiveAnchorRect(
                        liveAnchor = captureViewRectOnScreen(anchorRef.get()),
                        fallbackAnchor = initialAnchorBounds
                    )
                    val startParams = computeTransformParams(activeAnchor, cardRect)

                    card.translationX = startParams.translationX
                    card.translationY = startParams.translationY
                    card.scaleX = startParams.scaleX
                    card.scaleY = startParams.scaleY
                    card.alpha = 0f

                    applyBehindBlurRadius(BLUR_BEHIND_RADIUS_PX)

                    activeAnimator?.cancel()
                    activeAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                        duration = OPEN_DURATION_MS
                        addUpdateListener { anim ->
                            val linearT = anim.animatedFraction.coerceIn(0f, 1f)
                            val geomT = UiMotionHelper.EASE_OUT_EXPO.getInterpolation(linearT)
                            val inv = 1f - geomT

                            card.translationX = startParams.translationX * inv
                            card.translationY = startParams.translationY * inv
                            card.scaleX = startParams.scaleX + (1f - startParams.scaleX) * geomT
                            card.scaleY = startParams.scaleY + (1f - startParams.scaleY) * geomT
                            card.alpha = computeOpenCardAlpha(linearT)
                            applyScrimFraction(geomT)
                        }
                        addListener(object : AnimatorListenerAdapter() {
                            override fun onAnimationEnd(animation: Animator) {
                                if (!isDismissing) {
                                    card.translationX = 0f
                                    card.translationY = 0f
                                    card.scaleX = 1f
                                    card.scaleY = 1f
                                    card.alpha = 1f
                                    applyScrimFraction(1f)
                                }
                            }
                        })
                        start()
                    }
                    return false
                }
            })
        }

        override fun cancel() {
            dismiss()
        }

        override fun dismiss() {
            if (forceImmediateDismiss || !isShowing) {
                cleanupReferences()
                super.dismiss()
                return
            }
            if (isDismissing) return

            val card = cardView
            if (card == null || card.width <= 0 || card.height <= 0 || !UiMotionHelper.areAnimationsEnabled(context)) {
                forceImmediateDismiss = true
                cleanupReferences()
                super.dismiss()
                return
            }

            isDismissing = true
            activeAnimator?.cancel()

            // Ukryj klawiaturę przed zwinięciem karty z powrotem do ikony
            currentFocus?.let { focused ->
                val imm = context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                imm?.hideSoftInputFromWindow(focused.windowToken, 0)
            }

            val startTx = card.translationX
            val startTy = card.translationY
            val startSx = card.scaleX
            val startSy = card.scaleY
            val startAlpha = card.alpha.coerceIn(0f, 1f)

            card.pivotX = card.width * 0.5f
            card.pivotY = card.height * 0.5f

            val cardLoc = IntArray(2)
            card.getLocationOnScreen(cardLoc)
            // getLocationOnScreen uwzględnia bieżące translation i scale wokół pivotu — wyznacz bazowy środek spoczynkowy
            val restCenterX = cardLoc[0] - startTx + (card.width * startSx) * 0.5f
            val restCenterY = cardLoc[1] - startTy + (card.height * startSy) * 0.5f
            val restCardRect = AnchorRect(
                left = (restCenterX - card.width * 0.5f).roundToInt(),
                top = (restCenterY - card.height * 0.5f).roundToInt(),
                width = card.width,
                height = card.height
            )

            val targetAnchor = resolveActiveAnchorRect(
                liveAnchor = captureViewRectOnScreen(anchorRef.get()),
                fallbackAnchor = initialAnchorBounds
            )
            val endParams = computeTransformParams(targetAnchor, restCardRect)

            activeAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = CLOSE_DURATION_MS
                addUpdateListener { anim ->
                    val linearT = anim.animatedFraction.coerceIn(0f, 1f)
                    val geomT = EASE_COLLAPSE.getInterpolation(linearT)

                    card.translationX = startTx + (endParams.translationX - startTx) * geomT
                    card.translationY = startTy + (endParams.translationY - startTy) * geomT
                    card.scaleX = startSx + (endParams.scaleX - startSx) * geomT
                    card.scaleY = startSy + (endParams.scaleY - startSy) * geomT
                    card.alpha = startAlpha * computeCloseCardAlpha(linearT)
                    applyScrimFraction(1f - geomT)
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        applyBehindBlurRadius(0)
                        forceImmediateDismiss = true
                        cleanupReferences()
                        try {
                            super@AnchoredModalDialog.dismiss()
                        } catch (_: Throwable) {
                        }
                    }
                })
                start()
            }
        }

        override fun onStop() {
            activeAnimator?.cancel()
            activeAnimator = null
            cleanupReferences()
            super.onStop()
        }

        private fun cleanupReferences() {
            anchorRef.clear()
        }

        private fun applyScrimFraction(fraction: Float) {
            val scrim = scrimView ?: return
            val a = (maxScrimAlpha * fraction.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 255)
            scrim.setBackgroundColor(Color.argb(a, 3, 7, 16))
        }

        private fun applyBehindBlurRadius(radiusPx: Int) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
            try {
                val wm = context.getSystemService(WindowManager::class.java) ?: return
                if (!wm.isCrossWindowBlurEnabled) return
                val win = window ?: return
                if (radiusPx > 0) {
                    win.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                } else {
                    win.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                }
                win.attributes = win.attributes.apply {
                    blurBehindRadius = radiusPx.coerceAtLeast(0)
                }
            } catch (_: Throwable) {
            }
        }
    }
}
