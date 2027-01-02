package pl.suplewidget.app

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.ContextWrapper
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Bundle
import android.os.SystemClock
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import java.lang.ref.WeakReference
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Przestrzenne rozwijanie i chowanie okien modalnych bezpośrednio z klikniętego widoku (Anchored Container Transform).
 * Wykorzystuje wyłącznie natywne API Androida, bez zewnętrznych zależności i bez statycznych referencji do View/Activity.
 *
 * v10.8 / v10.9 — wersja kuloodporna:
 *  - treść okna ustawiana dopiero w [Dialog.onCreate] (nie przed show()), motyw bez paska tytułu (AppCompat + framework),
 *  - brak FLAG_BLUR_BEHIND / blurBehindRadius (czysty, animowany scrim 0 → 0.55),
 *  - brak OnPreDrawListener z `return false` — start animacji przez jednorazowe `card.post {}` z natychmiastowym
 *    fallbackiem do stanu spoczynkowego i watchdogiem, więc karta NIGDY nie zostaje niewidoczna,
 *  - wszystkie wartości geometrii są skończone (isFinite) i skala ograniczona do 0.22–1.0,
 *  - kompensacja tymczasowego ugięcia Spring Press (scaleX/scaleY != 1) przy odczycie położenia anchorView,
 *  - przekolorowywanie otwartego okna na żywo ([rethemeDialog]) oraz ponowne odnajdywanie przebudowanego kafelka po tagu,
 *  - zamykanie przez osobne [AnchoredModalDialog.dismissWithAnimation] (flaga isDismissing), a `dismiss()`
 *    wywołuje wyłącznie `super.dismiss()` w try/catch — zero rekurencji,
 *  - blokada szybkiego podwójnego kliknięcia (jedno aktywne okno naraz).
 */
object AnchoredDialogMotion {

    const val OPEN_DURATION_MS = 280L
    const val CLOSE_DURATION_MS = 220L
    const val MIN_ANCHOR_SCALE = 0.22f
    const val MAX_ANCHOR_SCALE = 1.0f
    const val FALLBACK_SCALE = 0.90f
    const val MAX_SCALE_ASPECT_RATIO = 1.35f
    const val CARD_FADE_IN_FRACTION = 0.34f
    const val MAX_TRANSLATION_PX = 8192f
    const val WATCHDOG_EXTRA_MS = 150L
    const val REOPEN_GUARD_MS = 650L
    const val SCRIM_MAX_ALPHA_DARK = 0.55f
    const val SCRIM_MAX_ALPHA_LIGHT = 0.40f
    const val ANCHOR_TAG_PREFIX = "suple_anchor:"

    fun anchorTag(key: String): String = "$ANCHOR_TAG_PREFIX$key"

    private val EASE_COLLAPSE: PathInterpolator by lazy { PathInterpolator(0.32f, 0f, 0.18f, 1f) }

    /** Słaba referencja do aktualnie otwartego okna — blokuje nakładanie dwóch okien przy szybkim podwójnym kliknięciu. */
    private var activeDialogRef: WeakReference<AnchoredModalDialog>? = null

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
    ) {
        /** Wszystkie wartości skończone, a skala w bezpiecznym zakresie — można je bezpiecznie ustawić na widoku. */
        fun isSafe(minScale: Float = MIN_ANCHOR_SCALE, maxScale: Float = MAX_ANCHOR_SCALE): Boolean {
            return translationX.isFinite() && translationY.isFinite() &&
                scaleX.isFinite() && scaleY.isFinite() &&
                scaleX in minScale..maxScale && scaleY in minScale..maxScale &&
                abs(translationX) <= MAX_TRANSLATION_PX && abs(translationY) <= MAX_TRANSLATION_PX
        }
    }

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
     * Zastępuje każdą wartość NaN / ±Infinity bezpiecznym domyślnym odpowiednikiem, ogranicza skalę do
     * [minScale]..[maxScale] i przesunięcie do ±[MAX_TRANSLATION_PX]. Wynik zawsze spełnia [AnchoredTransformParams.isSafe].
     */
    fun sanitizeTransformParams(
        params: AnchoredTransformParams,
        minScale: Float = MIN_ANCHOR_SCALE,
        maxScale: Float = MAX_ANCHOR_SCALE
    ): AnchoredTransformParams {
        val lo = if (minScale.isFinite() && minScale > 0f) minScale else MIN_ANCHOR_SCALE
        val hi = if (maxScale.isFinite() && maxScale >= lo) maxScale else maxOf(lo, MAX_ANCHOR_SCALE)
        val fallbackScale = FALLBACK_SCALE.coerceIn(lo, hi)
        fun safeScale(v: Float): Float = if (v.isFinite()) v.coerceIn(lo, hi) else fallbackScale
        fun safeTranslation(v: Float): Float =
            if (v.isFinite()) v.coerceIn(-MAX_TRANSLATION_PX, MAX_TRANSLATION_PX) else 0f
        return AnchoredTransformParams(
            translationX = safeTranslation(params.translationX),
            translationY = safeTranslation(params.translationY),
            scaleX = safeScale(params.scaleX),
            scaleY = safeScale(params.scaleY)
        )
    }

    /**
     * Czysta funkcja wyliczająca parametry geometryczne (translationX, translationY, scaleX, scaleY)
     * od środka pływającej karty do środka klikniętego widoku źródłowego, z bezpiecznym ograniczeniem
     * skali minimalnej/maksymalnej oraz proporcji boków, aby uniknąć deformacji układu.
     * Przy wymiarach 0 / ujemnych / braku anchora zwraca centralny fallback — nigdy nie dzieli przez 0.
     */
    fun computeTransformParams(
        anchor: AnchorRect?,
        card: AnchorRect,
        minScale: Float = MIN_ANCHOR_SCALE,
        maxScale: Float = MAX_ANCHOR_SCALE
    ): AnchoredTransformParams {
        if (!card.isValid || anchor == null || !anchor.isValid) {
            return sanitizeTransformParams(
                AnchoredTransformParams(
                    translationX = 0f,
                    translationY = 0f,
                    scaleX = FALLBACK_SCALE,
                    scaleY = FALLBACK_SCALE
                ),
                minScale,
                maxScale
            )
        }
        val dx = anchor.centerX - card.centerX
        val dy = anchor.centerY - card.centerY
        val rawX = (anchor.width.toFloat() / card.width.toFloat()).coerceIn(minScale, maxScale)
        val rawY = (anchor.height.toFloat() / card.height.toFloat()).coerceIn(minScale, maxScale)
        val safeX = rawX.coerceAtMost((rawY * MAX_SCALE_ASPECT_RATIO).coerceAtMost(maxScale))
        val safeY = rawY.coerceAtMost((rawX * MAX_SCALE_ASPECT_RATIO).coerceAtMost(maxScale))
        return sanitizeTransformParams(
            AnchoredTransformParams(
                translationX = dx,
                translationY = dy,
                scaleX = safeX,
                scaleY = safeY
            ),
            minScale,
            maxScale
        )
    }

    /**
     * Czy nowe okno powinno zostać zablokowane, bo inne okno zostało otwarte przed chwilą
     * (szybkie podwójne kliknięcie [✎] / [+] / linii pakietu).
     */
    fun shouldBlockReopen(
        activeIsShowing: Boolean,
        activeIsDismissing: Boolean,
        elapsedSinceActiveShownMs: Long
    ): Boolean {
        if (!activeIsShowing || activeIsDismissing) return false
        return elapsedSinceActiveShownMs in 0 until REOPEN_GUARD_MS
    }

    /**
     * Szybkie osiągnięcie pełnej nieprzezroczystości karty w pierwszych ~34% ruchu otwierającego,
     * aby treść okna nie mieszała się z ostrym tekstem spod spodu.
     */
    fun computeOpenCardAlpha(linearFraction: Float): Float {
        val t = if (linearFraction.isFinite()) linearFraction else 1f
        return (t.coerceIn(0f, 1f) / CARD_FADE_IN_FRACTION).coerceIn(0f, 1f)
    }

    /**
     * Krycie karty podczas zwijania do ikony: karta pozostaje pełna na samym początku ruchu,
     * a następnie płynnie wygasa do 0 wraz ze zbliżaniem się do punktu źródłowego.
     */
    fun computeCloseCardAlpha(linearFraction: Float): Float {
        val t = (if (linearFraction.isFinite()) linearFraction else 1f).coerceIn(0f, 1f)
        if (t <= 0.14f) return 1f
        return (1f - ((t - 0.14f) / 0.86f)).coerceIn(0f, 1f)
    }

    /**
     * Czysta funkcja odzyskująca spoczynkowy (nieskalowany) prostokąt widoku na ekranie
     * z surowego wyniku `View.getLocationOnScreen` (który przesuwa lewy-górny róg o `pivot * (1 - scale)`,
     * gdy na kafelku działa animacja wciśnięcia Spring Press).
     */
    fun computeUnscaledRestAnchorRect(
        rawScreenX: Int,
        rawScreenY: Int,
        width: Int,
        height: Int,
        scaleX: Float = 1f,
        scaleY: Float = 1f,
        pivotX: Float = width * 0.5f,
        pivotY: Float = height * 0.5f
    ): AnchorRect? {
        if (width <= 0 || height <= 0) return null
        val sx = if (scaleX.isFinite() && scaleX > 0.05f) scaleX else 1f
        val sy = if (scaleY.isFinite() && scaleY > 0.05f) scaleY else 1f
        val px = if (pivotX.isFinite()) pivotX else width * 0.5f
        val py = if (pivotY.isFinite()) pivotY else height * 0.5f
        val restLeft = (rawScreenX - px * (1f - sx)).roundToInt()
        val restTop = (rawScreenY - py * (1f - sy)).roundToInt()
        return AnchorRect(
            left = restLeft,
            top = restTop,
            width = width,
            height = height
        )
    }

    fun captureViewRectOnScreen(view: View?): AnchorRect? {
        val v = view ?: return null
        return try {
            if (!v.isAttachedToWindow || !v.isShown || v.width <= 0 || v.height <= 0) return null
            val loc = IntArray(2)
            v.getLocationOnScreen(loc)
            computeUnscaledRestAnchorRect(
                rawScreenX = loc[0],
                rawScreenY = loc[1],
                width = v.width,
                height = v.height,
                scaleX = v.scaleX,
                scaleY = v.scaleY,
                pivotX = v.pivotX,
                pivotY = v.pivotY
            )
        } catch (_: Throwable) {
            null
        }
    }

    /** Bezpieczne zamknięcie dowolnego okna: okna zakotwiczone zwijają się do ikony, pozostałe zamykają się zwykle. */
    fun dismissAnimated(dialog: Dialog?) {
        when (dialog) {
            null -> Unit
            is AnchoredModalDialog -> dialog.dismissWithAnimation()
            else -> try {
                dialog.dismiss()
            } catch (_: Throwable) {
            }
        }
    }

    /**
     * Przekolorowuje otwarte okno zakotwiczone na żywo wg bieżącego [AppUiPalette.current]
     * (tło karty 97–98%, scrim, ikony pasków systemowych, nagłówek, przycisk ✕ oraz przyciski akcji),
     * bez zamykania i otwierania okna od nowa.
     */
    fun rethemeDialog(dialog: Dialog?) {
        if (dialog is AnchoredModalDialog) {
            dialog.rethemeInPlace()
        }
    }

    internal fun findActivity(context: Context?): Activity? {
        var ctx = context
        var depth = 0
        while (ctx != null && depth < 16) {
            if (ctx is Activity) return ctx
            ctx = (ctx as? ContextWrapper)?.baseContext
            depth++
        }
        return null
    }

    internal fun isActivityAlive(context: Context?): Boolean {
        val activity = findActivity(context) ?: return true
        return !activity.isFinishing && !activity.isDestroyed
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
     * NestedScrollView z górnym limitem wysokości. Limit jest nakładany wyłącznie przez przycięcie
     * heightMeasureSpec, a pomiar zawsze przechodzi przez standardowe `super.onMeasure`.
     */
    private class MaxHeightNestedScrollView(context: Context) : NestedScrollView(context) {
        var maxHeightPx: Int = 0

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val limit = maxHeightPx
            if (limit <= 0) {
                super.onMeasure(widthMeasureSpec, heightMeasureSpec)
                return
            }
            val mode = MeasureSpec.getMode(heightMeasureSpec)
            val size = MeasureSpec.getSize(heightMeasureSpec)
            val capped = if (mode == MeasureSpec.UNSPECIFIED || size <= 0) limit else minOf(size, limit)
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(capped, MeasureSpec.AT_MOST))
        }
    }

    /**
     * Pływająca karta: standardowy pionowy LinearLayout. Przed `super.onMeasure` wylicza jedynie maksymalną wysokość
     * środkowej przewijanej sekcji (nagłówek i przyciski zawsze widoczne, także przy klawiaturze).
     */
    private class FloatingCardLayout(context: Context) : LinearLayout(context) {
        var headerChild: View? = null
        var scrollChild: MaxHeightNestedScrollView? = null
        var footerChild: View? = null

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val scroll = scrollChild
            val hMode = MeasureSpec.getMode(heightMeasureSpec)
            val hSize = MeasureSpec.getSize(heightMeasureSpec)
            if (scroll != null) {
                if (hMode == MeasureSpec.UNSPECIFIED || hSize <= 0) {
                    scroll.maxHeightPx = 0
                } else {
                    var fixed = paddingTop + paddingBottom
                    val probeSpec = MeasureSpec.makeMeasureSpec(hSize, MeasureSpec.AT_MOST)
                    listOf(headerChild, footerChild).forEach { child ->
                        if (child != null && child.visibility != View.GONE) {
                            try {
                                measureChildWithMargins(child, widthMeasureSpec, 0, probeSpec, 0)
                                val lp = child.layoutParams as? MarginLayoutParams
                                fixed += child.measuredHeight + (lp?.topMargin ?: 0) + (lp?.bottomMargin ?: 0)
                            } catch (_: Throwable) {
                            }
                        }
                    }
                    val minScrollPx = (110 * resources.displayMetrics.density).toInt()
                    scroll.maxHeightPx = (hSize - fixed).coerceAtLeast(minScrollPx)
                }
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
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
                setOnClickListener { dialog.dismissWithAnimation() }
            }
        }

        val maxCardWidthPx = (520 * d).toInt()
        val screenWidthPx = context.resources.displayMetrics.widthPixels
        val sideMarginPx = (14 * d).toInt()
        val cardWidthPx = (screenWidthPx - sideMarginPx * 2).coerceAtLeast((260 * d).toInt()).coerceAtMost(maxCardWidthPx)

        val card = FloatingCardLayout(context).apply {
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
        var titleIconView: ImageView? = null
        if (titleIconRes != null) {
            titleIconView = ImageView(context).apply {
                layoutParams = LinearLayout.LayoutParams((20 * d).toInt(), (20 * d).toInt()).apply {
                    marginEnd = (8 * d).toInt()
                }
                setImageResource(titleIconRes)
                ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(p.adaptIconTint(titleIconTintHex)))
            }
            titleLine.addView(titleIconView)
        }
        val titleView = TextView(context).apply {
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
                contentDescription = "Zamknij"
                setOnClickListener { dialog.dismissWithAnimation() }
            }
            header.addView(closeBtnRef)
        }
        card.addView(header)
        card.headerChild = header

        // Zabezpieczenie przed IllegalStateException „The specified child already has a parent”
        (bodyView.parent as? ViewGroup)?.removeView(bodyView)

        if (wrapInScroll) {
            val scroll = MaxHeightNestedScrollView(context).apply {
                isFillViewport = false
                overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
                isVerticalScrollBarEnabled = false
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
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

        val actionButtonRefs = mutableListOf<Pair<AppCompatButton, SheetActionStyle>>()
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
                    actionButtonRefs.add(btn to act.style)
                    val lp = LinearLayout.LayoutParams(0, (44 * d).toInt(), 1f).apply {
                        if (idx > 0) marginStart = (8 * d).toInt()
                    }
                    footer.addView(btn, lp)
                }
            } else {
                val primaryBtn = SupleSheetUi.makeActionButton(context, actions[0], dialog)
                actionButtonRefs.add(primaryBtn to actions[0].style)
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
                    actionButtonRefs.add(btn to act.style)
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
        val chromeRefs = AnchoredChromeRefs(
            card = card,
            titleIcon = titleIconView,
            titleIconTintHex = titleIconTintHex,
            titleView = titleView,
            badgeView = badgeViewRef,
            subtitleView = subtitleViewRef,
            closeButton = closeBtnRef,
            actionButtons = actionButtonRefs
        )
        // Treść zostanie ustawiona dopiero w onCreate() (po super.onCreate) — NIE przed show()
        dialog.attachPendingContent(scrimContainer, card, chromeRefs)
        return dialog
    }

    private class AnchoredChromeRefs(
        val card: View,
        val titleIcon: ImageView?,
        val titleIconTintHex: String,
        val titleView: TextView,
        val badgeView: TextView?,
        val subtitleView: TextView?,
        val closeButton: TextView?,
        val actionButtons: List<Pair<AppCompatButton, SheetActionStyle>>
    )

    private class AnchoredModalDialog(
        context: Context,
        private val anchorRef: WeakReference<View>,
        private var initialAnchorBounds: AnchorRect?,
        private val isCancelableModal: Boolean
    ) : AppCompatDialog(context, R.style.Theme_SupleWidget_AnchoredDialog) {

        private val anchorRebindTag: String? =
            (anchorRef.get()?.tag as? String)?.takeIf { it.startsWith(ANCHOR_TAG_PREFIX) }

        private var scrimView: FrameLayout? = null
        private var cardView: View? = null
        private var chromeRefs: AnchoredChromeRefs? = null
        private var activeAnimator: ValueAnimator? = null
        private var shownAtUptimeMs: Long = 0L
        private var lastScrimFraction: Float = 1f
        private var hostLifecycleObserver: LifecycleEventObserver? = null
        private var hostLifecycle: WeakReference<Lifecycle>? = null

        var isDismissing: Boolean = false
            private set

        private val maxScrimFraction: Float
            get() = if (AppUiPalette.current.isLight) SCRIM_MAX_ALPHA_LIGHT else SCRIM_MAX_ALPHA_DARK

        private val openWatchdog = Runnable {
            val card = cardView ?: return@Runnable
            if (isShowing && !isDismissing && activeAnimator?.isRunning != true && card.alpha < 0.99f) {
                resetCardToVisibleRestState(card)
            }
        }

        fun attachPendingContent(scrim: FrameLayout, card: View, chrome: AnchoredChromeRefs) {
            this.scrimView = scrim
            this.cardView = card
            this.chromeRefs = chrome
        }

        /**
         * Przekolorowuje otwartą pływającą kartę, scrim oraz paski systemowe na żywo wg [AppUiPalette.current]
         * — zero mignięcia przy zmianie motywu w „Wygląd i motywy”.
         */
        fun rethemeInPlace() {
            val p = AppUiPalette.current
            applyScrimFraction(lastScrimFraction)
            window?.let { win ->
                try {
                    WindowCompat.getInsetsController(win, win.decorView).apply {
                        isAppearanceLightStatusBars = p.isLight
                        isAppearanceLightNavigationBars = p.isLight
                    }
                } catch (_: Throwable) {
                }
            }
            val chrome = chromeRefs ?: return
            chrome.card.background = buildFloatingCardBackground(context, p)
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
                SupleSheetUi.styleActionButton(btn, style, p)
            }
        }

        /**
         * Odczytuje aktualne położenie kafelka źródłowego na ekranie; jeśli oryginalny widok został przebudowany
         * podczas otwarcia okna (np. zmiana motywu w „Wygląd i motywy”), odnajduje jego świeży odpowiednik po tagu.
         */
        private fun resolveLiveAnchorRect(): AnchorRect? {
            captureViewRectOnScreen(anchorRef.get())?.let { return it }
            val tag = anchorRebindTag ?: return null
            val activity = findActivity(context)?.takeIf { !it.isFinishing && !it.isDestroyed } ?: return null
            val rebound = try {
                activity.window?.decorView?.findViewWithTag<View>(tag)
            } catch (_: Throwable) {
                null
            }
            return captureViewRectOnScreen(rebound)
        }

        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            setCancelable(isCancelableModal)
            setCanceledOnTouchOutside(false) // dotknięcie scrimu obsługujemy sami (animowane zwinięcie)

            scrimView?.let { scrim ->
                (scrim.parent as? ViewGroup)?.removeView(scrim)
                setContentView(scrim)
            }

            onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(isCancelableModal) {
                override fun handleOnBackPressed() {
                    dismissWithAnimation()
                }
            })

            window?.let { win ->
                try {
                    win.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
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
                } catch (_: Throwable) {
                }
            }
        }

        override fun show() {
            if (!isActivityAlive(context)) return

            val active = activeDialogRef?.get()
            if (active != null && active !== this && shouldBlockReopen(
                    activeIsShowing = active.isShowing,
                    activeIsDismissing = active.isDismissing,
                    elapsedSinceActiveShownMs = SystemClock.uptimeMillis() - active.shownAtUptimeMs
                )
            ) {
                return
            }

            // Najświeższe współrzędne anchorView tuż przed pokazaniem okna
            resolveLiveAnchorRect()?.let { fresh -> initialAnchorBounds = fresh }

            val card = cardView
            val animate = card != null && UiMotionHelper.areAnimationsEnabled(context)
            if (card != null) {
                if (animate) {
                    card.alpha = 0f
                    applyScrimFraction(0f)
                } else {
                    resetCardToVisibleRestState(card)
                }
            }

            try {
                super.show()
            } catch (_: Throwable) {
                releaseActiveSlot()
                cleanupReferences()
                return
            }

            shownAtUptimeMs = SystemClock.uptimeMillis()
            activeDialogRef = WeakReference(this)
            observeHostLifecycle()

            val scrim = scrimView
            if (scrim != null) ViewCompat.requestApplyInsets(scrim)
            if (card == null || !animate) return

            // Jednorazowy start po pierwszym pomiarze — bez blokowania rysowania (zero return false)
            card.post { startOpenAnimationSafely(card) }
            card.postDelayed(openWatchdog, OPEN_DURATION_MS + WATCHDOG_EXTRA_MS)
        }

        private fun startOpenAnimationSafely(card: View) {
            try {
                if (!isShowing || isDismissing) return
                if (!card.isAttachedToWindow || card.width <= 0 || card.height <= 0) {
                    resetCardToVisibleRestState(card)
                    return
                }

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
                    liveAnchor = resolveLiveAnchorRect(),
                    fallbackAnchor = initialAnchorBounds
                )
                val startParams = sanitizeTransformParams(computeTransformParams(activeAnchor, cardRect))
                if (!startParams.isSafe()) {
                    resetCardToVisibleRestState(card)
                    return
                }

                card.translationX = startParams.translationX
                card.translationY = startParams.translationY
                card.scaleX = startParams.scaleX
                card.scaleY = startParams.scaleY
                card.alpha = 0f

                activeAnimator?.removeAllListeners()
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
                        override fun onAnimationCancel(animation: Animator) {
                            if (!isDismissing) resetCardToVisibleRestState(card)
                        }

                        override fun onAnimationEnd(animation: Animator) {
                            if (!isDismissing) resetCardToVisibleRestState(card)
                        }
                    })
                    start()
                }
            } catch (_: Throwable) {
                activeAnimator?.removeAllListeners()
                activeAnimator?.cancel()
                activeAnimator = null
                resetCardToVisibleRestState(card)
            }
        }

        /** Karta ZAWSZE widoczna i klikalna — używane jako fallback przy każdym nietypowym stanie. */
        private fun resetCardToVisibleRestState(card: View) {
            card.alpha = 1f
            card.scaleX = 1f
            card.scaleY = 1f
            card.translationX = 0f
            card.translationY = 0f
            applyScrimFraction(1f)
        }

        override fun cancel() {
            dismissWithAnimation()
        }

        /** Animowane zwinięcie karty do ikony źródłowej. Kończy się wyłącznie wywołaniem [dismiss] (super.dismiss()). */
        fun dismissWithAnimation() {
            if (isDismissing) return
            if (!isShowing || !isActivityAlive(context)) {
                dismiss()
                return
            }
            isDismissing = true
            releaseActiveSlot() // pozwala natychmiast otworzyć kolejne okno (np. „Edytuj zestaw”)
            cardView?.removeCallbacks(openWatchdog)
            activeAnimator?.removeAllListeners()
            activeAnimator?.cancel()
            activeAnimator = null

            try {
                currentFocus?.let { focused ->
                    val imm = context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                    imm?.hideSoftInputFromWindow(focused.windowToken, 0)
                }
            } catch (_: Throwable) {
            }

            val card = cardView
            val scrim = scrimView
            if (card == null || scrim == null || !card.isAttachedToWindow || card.width <= 0 || card.height <= 0 ||
                !UiMotionHelper.areAnimationsEnabled(context)
            ) {
                dismiss()
                return
            }

            try {
                val startTx = card.translationX.takeIf { it.isFinite() } ?: 0f
                val startTy = card.translationY.takeIf { it.isFinite() } ?: 0f
                val startSx = card.scaleX.takeIf { it.isFinite() && it > 0f } ?: 1f
                val startSy = card.scaleY.takeIf { it.isFinite() && it > 0f } ?: 1f
                val startAlpha = card.alpha.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f

                card.pivotX = card.width * 0.5f
                card.pivotY = card.height * 0.5f

                // Pozycja spoczynkowa karty = położenie scrimu (bez transformacji) + left/top karty w scrimie
                val scrimLoc = IntArray(2)
                scrim.getLocationOnScreen(scrimLoc)
                val restCardRect = AnchorRect(
                    left = scrimLoc[0] + card.left,
                    top = scrimLoc[1] + card.top,
                    width = card.width,
                    height = card.height
                )
                val targetAnchor = resolveActiveAnchorRect(
                    liveAnchor = resolveLiveAnchorRect(),
                    fallbackAnchor = initialAnchorBounds
                )
                val endParams = sanitizeTransformParams(computeTransformParams(targetAnchor, restCardRect))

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
                        private var finished = false
                        override fun onAnimationCancel(animation: Animator) {
                            if (!finished) {
                                finished = true
                                dismiss()
                            }
                        }

                        override fun onAnimationEnd(animation: Animator) {
                            if (!finished) {
                                finished = true
                                dismiss()
                            }
                        }
                    })
                    start()
                }
                // Watchdog zamykania: okno nigdy nie zostanie „zawieszone” w połowie zwijania
                card.postDelayed({ if (isShowing) dismiss() }, CLOSE_DURATION_MS + WATCHDOG_EXTRA_MS)
            } catch (_: Throwable) {
                dismiss()
            }
        }

        /**
         * Natychmiastowe zamknięcie. NIE zawiera logiki animacji i NIE wywołuje samego siebie —
         * wyłącznie sprząta i woła super.dismiss() w try/catch (bezpieczne przy zamykanej Activity).
         */
        override fun dismiss() {
            isDismissing = true
            cardView?.removeCallbacks(openWatchdog)
            activeAnimator?.removeAllListeners()
            activeAnimator?.cancel()
            activeAnimator = null
            releaseActiveSlot()
            removeHostLifecycleObserver()
            cleanupReferences()
            try {
                super.dismiss()
            } catch (_: Throwable) {
            }
        }

        override fun onStop() {
            cardView?.removeCallbacks(openWatchdog)
            activeAnimator?.removeAllListeners()
            activeAnimator?.cancel()
            activeAnimator = null
            releaseActiveSlot()
            removeHostLifecycleObserver()
            cleanupReferences()
            super.onStop()
        }

        private fun observeHostLifecycle() {
            val owner = findActivity(context) as? LifecycleOwner ?: return
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_DESTROY) dismiss()
            }
            try {
                owner.lifecycle.addObserver(observer)
                hostLifecycleObserver = observer
                hostLifecycle = WeakReference(owner.lifecycle)
            } catch (_: Throwable) {
            }
        }

        private fun removeHostLifecycleObserver() {
            val observer = hostLifecycleObserver ?: return
            hostLifecycleObserver = null
            try {
                hostLifecycle?.get()?.removeObserver(observer)
            } catch (_: Throwable) {
            }
            hostLifecycle = null
        }

        private fun releaseActiveSlot() {
            if (activeDialogRef?.get() === this) activeDialogRef = null
        }

        private fun cleanupReferences() {
            anchorRef.clear()
            chromeRefs = null
        }

        private fun applyScrimFraction(fraction: Float) {
            val scrim = scrimView ?: return
            val f = if (fraction.isFinite()) fraction.coerceIn(0f, 1f) else 1f
            lastScrimFraction = f
            val a = (255f * maxScrimFraction * f).roundToInt().coerceIn(0, 255)
            scrim.setBackgroundColor(Color.argb(a, 3, 7, 16))
        }
    }
}
