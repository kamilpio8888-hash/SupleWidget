package pl.suplewidget.app

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.provider.Settings
import android.transition.AutoTransition
import android.transition.TransitionManager
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import java.time.YearMonth

/**
 * Lekki zestaw pomocników animacji i mikrointerakcji UI oparty wyłącznie o natywne API Androida
 * (bez nowych zależności Gradle i bez statycznych referencji do Activity / View).
 * W pełni respektuje systemowe ustawienie skali animacji.
 */
object UiMotionHelper {

    const val DIRECTION_BACKWARD = -1
    const val DIRECTION_NONE = 0
    const val DIRECTION_FORWARD = 1

    const val TAB_SLIDE_DISTANCE_DP = 38f
    const val TAB_EXIT_DISTANCE_DP = 22f
    const val TAB_SLIDE_DURATION_MS = 270L
    const val TAB_EXIT_DURATION_MS = 160L

    const val MONTH_SLIDE_DISTANCE_DP = 36f
    const val MONTH_TITLE_SLIDE_DISTANCE_DP = 20f
    const val MONTH_SLIDE_DURATION_MS = 250L

    const val DOCK_PILL_DURATION_MS = 260L
    const val LAYOUT_TRANSITION_DURATION_MS = 220L
    const val THEME_CROSSFADE_DURATION_MS = 320L

    const val SPRING_DOWN_DURATION_MS = 75L
    const val SPRING_QUICK_TAP_DIP_MS = 55L
    const val SPRING_UP_DURATION_MS = 260L
    const val SPRING_CANCEL_DURATION_MS = 120L

    const val SPRING_SCALE_CARD = 0.94f
    const val SPRING_SCALE_ADD_FAB = 0.89f

    private const val THEME_CROSSFADE_TAG = "suple_theme_crossfade_overlay"

    private val tabEnterInterpolator by lazy { DecelerateInterpolator(1.8f) }
    private val tabExitInterpolator by lazy { DecelerateInterpolator(1.4f) }
    private val pillSlideInterpolator by lazy { OvershootInterpolator(0.8f) }
    private val pressDownInterpolator by lazy { DecelerateInterpolator(1.5f) }
    private val springUpInterpolator by lazy { OvershootInterpolator(1.65f) }
    private val crossFadeInterpolator by lazy { DecelerateInterpolator(1.4f) }

    /**
     * Czysta funkcja decyzyjna kierunku przejścia Shared Axis X między zakładkami (0..3).
     * +1 = przejście w prawo (docelowa zakładka wchodzi od prawej: +X),
     * -1 = przejście w lewo (docelowa zakładka wchodzi od lewej: -X),
     *  0 = brak zmiany zakładki.
     */
    fun resolveTabTransitionDirection(fromIndex: Int, toIndex: Int): Int {
        return when {
            toIndex > fromIndex -> DIRECTION_FORWARD
            toIndex < fromIndex -> DIRECTION_BACKWARD
            else -> DIRECTION_NONE
        }
    }

    /**
     * Czysta funkcja decyzyjna kierunku przejścia przy zmianie miesiąca w Historii.
     * +1 = nowszy miesiąc (strzałka > -> siatka wchodzi od prawej),
     * -1 = wcześniejszy miesiąc (strzałka < -> siatka wchodzi od lewej),
     *  0 = ten sam miesiąc.
     */
    fun resolveMonthTransitionDirection(fromYear: Int, fromMonth: Int, toYear: Int, toMonth: Int): Int {
        val fromKey = fromYear * 12 + fromMonth
        val toKey = toYear * 12 + toMonth
        return when {
            toKey > fromKey -> DIRECTION_FORWARD
            toKey < fromKey -> DIRECTION_BACKWARD
            else -> DIRECTION_NONE
        }
    }

    fun resolveMonthTransitionDirection(from: YearMonth, to: YearMonth): Int {
        return resolveMonthTransitionDirection(from.year, from.monthValue, to.year, to.monthValue)
    }

    /**
     * Sprawdza systemowe ustawienie animacji: na API 26+ używa bezpośrednio ValueAnimator.areAnimatorsEnabled(),
     * a na starszych API fallbacku Settings.Global.ANIMATOR_DURATION_SCALE != 0f.
     */
    fun areAnimationsEnabled(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ValueAnimator.areAnimatorsEnabled()
            } else {
                val scale = Settings.Global.getFloat(
                    context.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f
                )
                scale != 0f
            }
        } catch (_: Exception) {
            true
        }
    }

    /**
     * Anuluje bieżącą animację nieaktywnego kontenera zakładki i czysto go chowa.
     */
    fun resetInactiveTabView(view: View) {
        view.animate().cancel()
        view.alpha = 1f
        view.translationX = 0f
        view.visibility = View.GONE
    }

    /**
     * Dwukierunkowe przejście Material Shared Axis X dla zakładek:
     * wychodzący ekran ucieka krótko w przeciwną stronę i zanika, a wchodzący wjeżdża płynnie
     * z przesunięciem 38 dp w 270 ms.
     */
    fun animateTabSharedAxisX(
        outgoing: View?,
        incoming: View,
        direction: Int
    ) {
        incoming.animate().cancel()
        if (outgoing != null && outgoing !== incoming) {
            outgoing.animate().cancel()
        }

        if (direction == DIRECTION_NONE || !areAnimationsEnabled(incoming.context)) {
            if (outgoing != null && outgoing !== incoming) {
                resetInactiveTabView(outgoing)
            }
            incoming.visibility = View.VISIBLE
            incoming.alpha = 1f
            incoming.translationX = 0f
            return
        }

        val d = incoming.resources.displayMetrics.density
        if (outgoing != null && outgoing !== incoming && outgoing.visibility == View.VISIBLE) {
            val exitTargetX = -direction * TAB_EXIT_DISTANCE_DP * d
            outgoing.animate()
                .alpha(0f)
                .translationX(exitTargetX)
                .setDuration(TAB_EXIT_DURATION_MS)
                .setInterpolator(tabExitInterpolator)
                .withLayer()
                .withEndAction {
                    outgoing.visibility = View.GONE
                    outgoing.alpha = 1f
                    outgoing.translationX = 0f
                }
                .start()
        }

        val enterStartX = direction * TAB_SLIDE_DISTANCE_DP * d
        incoming.visibility = View.VISIBLE
        incoming.alpha = 0f
        incoming.translationX = enterStartX
        incoming.animate()
            .alpha(1f)
            .translationX(0f)
            .setDuration(TAB_SLIDE_DURATION_MS)
            .setInterpolator(tabEnterInterpolator)
            .withLayer()
            .withEndAction {
                incoming.alpha = 1f
                incoming.translationX = 0f
            }
            .start()
    }

    /**
     * Kierunkowe przejście Shared Axis X (Slide + Fade) dla pojedynczego widoku (np. zmiana miesiąca w Historii).
     */
    fun animateSharedAxisX(
        view: View,
        direction: Int,
        distanceDp: Float = MONTH_SLIDE_DISTANCE_DP,
        durationMs: Long = MONTH_SLIDE_DURATION_MS
    ) {
        view.animate().cancel()
        view.visibility = View.VISIBLE
        if (direction == DIRECTION_NONE || !areAnimationsEnabled(view.context)) {
            view.alpha = 1f
            view.translationX = 0f
            return
        }
        val d = view.resources.displayMetrics.density
        val startOffset = direction * distanceDp * d
        view.alpha = 0f
        view.translationX = startOffset
        view.animate()
            .alpha(1f)
            .translationX(0f)
            .setDuration(durationMs)
            .setInterpolator(tabEnterInterpolator)
            .withLayer()
            .withEndAction {
                view.alpha = 1f
                view.translationX = 0f
            }
            .start()
    }

    /**
     * Wyraźny, żywy podskok ikony wybranej zakładki (scale 0.86 -> 1.08 -> 1.00).
     */
    fun animateIconBounce(icon: View) {
        icon.animate().cancel()
        if (!areAnimationsEnabled(icon.context)) {
            icon.scaleX = 1f
            icon.scaleY = 1f
            return
        }
        icon.scaleX = 0.86f
        icon.scaleY = 0.86f
        icon.animate()
            .scaleX(1.08f)
            .scaleY(1.08f)
            .setDuration(115L)
            .setInterpolator(tabEnterInterpolator)
            .withEndAction {
                icon.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(145L)
                    .setInterpolator(tabEnterInterpolator)
                    .withEndAction {
                        icon.scaleX = 1f
                        icon.scaleY = 1f
                    }
                    .start()
            }
            .start()
    }

    fun isDockPillAnimating(pill: View): Boolean {
        val anim = pill.tag as? Animator ?: return false
        return anim.isRunning
    }

    /**
     * Płynnie przesuwa pigułkę aktywnej zakładki w dolnym pasku nawigacji przez translationX
     * bez wywoływania requestLayout() w trakcie animacji (260 ms, OvershootInterpolator(0.8f)).
     */
    fun moveDockPillTo(pill: View, targetTab: View, animate: Boolean) {
        val targetW = targetTab.width
        val targetH = targetTab.height
        if (targetW <= 0 || targetH <= 0) return

        (pill.tag as? ValueAnimator)?.cancel()
        pill.tag = null

        val targetX = targetTab.x
        val targetY = targetTab.y
        val lp = pill.layoutParams
        val wasPositioned = pill.visibility == View.VISIBLE && lp.width > 0

        // Ustaw szerokość/wysokość raz (wszystkie 4 zakładki mają tę samą wagę -> brak requestLayout w trakcie ruchu)
        if (lp.width != targetW || lp.height != targetH) {
            lp.width = targetW
            lp.height = targetH
            pill.layoutParams = lp
        }
        pill.translationY = targetY

        val shouldAnimate = animate &&
            wasPositioned &&
            kotlin.math.abs(targetX - pill.translationX) > 1f &&
            areAnimationsEnabled(pill.context)

        if (!shouldAnimate) {
            pill.translationX = targetX
            pill.visibility = View.VISIBLE
            return
        }

        val startX = pill.translationX
        val animator = ValueAnimator.ofFloat(startX, targetX).apply {
            duration = DOCK_PILL_DURATION_MS
            interpolator = pillSlideInterpolator
            addUpdateListener { anim ->
                pill.translationX = anim.animatedValue as Float
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (pill.tag === animation) {
                        pill.tag = null
                    }
                    pill.translationX = targetX
                }

                override fun onAnimationCancel(animation: Animator) {
                    if (pill.tag === animation) {
                        pill.tag = null
                    }
                }
            })
        }
        pill.tag = animator
        animator.start()
    }

    /**
     * Miękkie, wyraźne wciśnięcie sprężyste (Spring Press) bez przechwytywania gestów.
     * ZAWSZE zwraca false, aby nie blokować onClick, onLongClick, drag&drop, Ripple ani przewijania.
     * Przy szybkim tapnięciu gwarantuje pełny krótki dip przed sprężystym odbiciem.
     */
    fun attachSpringPress(view: View, pressedScale: Float = SPRING_SCALE_CARD) {
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate().cancel()
                    if (areAnimationsEnabled(v.context)) {
                        v.animate()
                            .scaleX(pressedScale)
                            .scaleY(pressedScale)
                            .setDuration(SPRING_DOWN_DURATION_MS)
                            .setInterpolator(pressDownInterpolator)
                            .start()
                    }
                }
                MotionEvent.ACTION_UP -> {
                    v.animate().cancel()
                    if (areAnimationsEnabled(v.context)) {
                        if (v.scaleX > pressedScale + 0.02f) {
                            v.animate()
                                .scaleX(pressedScale)
                                .scaleY(pressedScale)
                                .setDuration(SPRING_QUICK_TAP_DIP_MS)
                                .setInterpolator(pressDownInterpolator)
                                .withEndAction {
                                    v.animate()
                                        .scaleX(1f)
                                        .scaleY(1f)
                                        .setDuration(SPRING_UP_DURATION_MS)
                                        .setInterpolator(springUpInterpolator)
                                        .withEndAction {
                                            v.scaleX = 1f
                                            v.scaleY = 1f
                                        }
                                        .start()
                                }
                                .start()
                        } else {
                            v.animate()
                                .scaleX(1f)
                                .scaleY(1f)
                                .setDuration(SPRING_UP_DURATION_MS)
                                .setInterpolator(springUpInterpolator)
                                .withEndAction {
                                    v.scaleX = 1f
                                    v.scaleY = 1f
                                }
                                .start()
                        }
                    } else {
                        v.scaleX = 1f
                        v.scaleY = 1f
                    }
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.animate().cancel()
                    if (areAnimationsEnabled(v.context)) {
                        v.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(SPRING_CANCEL_DURATION_MS)
                            .setInterpolator(pressDownInterpolator)
                            .withEndAction {
                                v.scaleX = 1f
                                v.scaleY = 1f
                            }
                            .start()
                    } else {
                        v.scaleX = 1f
                        v.scaleY = 1f
                    }
                }
            }
            false
        }
    }

    /**
     * Bezpieczne przejście układu TransitionManager (kończy poprzednie przed startem nowego).
     * Pomija animację, gdy animacje systemowe są wyłączone.
     */
    fun beginLayoutTransition(sceneRoot: ViewGroup, durationMs: Long = LAYOUT_TRANSITION_DURATION_MS) {
        try {
            TransitionManager.endTransitions(sceneRoot)
            if (!sceneRoot.isLaidOut || !areAnimationsEnabled(sceneRoot.context)) return
            val transition = AutoTransition().apply {
                duration = durationMs
                interpolator = tabEnterInterpolator
            }
            TransitionManager.beginDelayedTransition(sceneRoot, transition)
        } catch (_: Exception) {
        }
    }

    /**
     * Płynny Cross-Fade przy zmianie motywu (Jasny <-> Ciemny / Sezonowy) za pomocą
     * zrzutu poprzedniego stanu (Bitmap) robionego PRZED zmianą kolorów AppUiPalette,
     * umieszczanego na wierzchu głównego kontenera na 320 ms (alpha 1 -> 0).
     */
    fun runThemeCrossFade(rootContainer: FrameLayout, applyThemeChange: () -> Unit) {
        if (!areAnimationsEnabled(rootContainer.context) ||
            rootContainer.width <= 0 ||
            rootContainer.height <= 0
        ) {
            applyThemeChange()
            return
        }

        removeExistingCrossFadeOverlay(rootContainer)

        val snapshot: Bitmap? = try {
            val bmp = Bitmap.createBitmap(rootContainer.width, rootContainer.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            rootContainer.draw(canvas)
            bmp
        } catch (_: Throwable) {
            null
        }

        if (snapshot == null) {
            applyThemeChange()
            // Awaryjny łagodny fade na zawartości, gdyby alokacja bitmapy się nie powiodła
            val content = rootContainer.getChildAt(0)
            if (content != null) {
                content.animate().cancel()
                content.alpha = 0.25f
                content.animate()
                    .alpha(1f)
                    .setDuration(260L)
                    .setInterpolator(crossFadeInterpolator)
                    .withEndAction { content.alpha = 1f }
                    .start()
            }
            return
        }

        var cleanedUp = false
        val overlay = ImageView(rootContainer.context).apply {
            tag = THEME_CROSSFADE_TAG
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            scaleType = ImageView.ScaleType.FIT_XY
            isClickable = false
            isFocusable = false
            elevation = 200f * resources.displayMetrics.density
            setImageBitmap(snapshot)
        }

        fun cleanupOverlay() {
            if (cleanedUp) return
            cleanedUp = true
            overlay.animate().cancel()
            overlay.setImageDrawable(null)
            (overlay.parent as? ViewGroup)?.removeView(overlay)
            if (!snapshot.isRecycled) {
                snapshot.recycle()
            }
        }

        overlay.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) {
                cleanupOverlay()
            }
        })

        try {
            rootContainer.addView(overlay)
            overlay.bringToFront()
            applyThemeChange()
            overlay.bringToFront()
            overlay.animate()
                .alpha(0f)
                .setDuration(THEME_CROSSFADE_DURATION_MS)
                .setInterpolator(crossFadeInterpolator)
                .withLayer()
                .withEndAction { cleanupOverlay() }
                .start()
        } catch (_: Throwable) {
            cleanupOverlay()
            applyThemeChange()
        }
    }

    private fun removeExistingCrossFadeOverlay(rootContainer: FrameLayout) {
        val existing = rootContainer.findViewWithTag<View>(THEME_CROSSFADE_TAG) ?: return
        existing.animate().cancel()
        if (existing is ImageView) {
            existing.setImageDrawable(null)
        }
        rootContainer.removeView(existing)
    }
}
