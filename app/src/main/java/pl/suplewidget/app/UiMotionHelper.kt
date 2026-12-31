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
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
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

    const val TAB_SLIDE_DURATION_MS = 220L
    const val MONTH_SLIDE_DURATION_MS = 200L
    const val DOCK_PILL_DURATION_MS = 220L
    const val LAYOUT_TRANSITION_DURATION_MS = 200L
    const val THEME_CROSSFADE_DURATION_MS = 250L
    const val SPRING_DOWN_DURATION_MS = 90L
    const val SPRING_UP_DURATION_MS = 220L
    const val SPRING_CANCEL_DURATION_MS = 120L

    private const val THEME_CROSSFADE_TAG = "suple_theme_crossfade_overlay"

    private val sharedAxisInterpolator by lazy { PathInterpolator(0.2f, 0f, 0f, 1f) }
    private val pressDownInterpolator by lazy { PathInterpolator(0.2f, 0f, 0.2f, 1f) }
    private val springUpInterpolator by lazy { OvershootInterpolator(1.55f) }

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
     * Sprawdza systemowe ustawienie animacji (ValueAnimator.areAnimatorsEnabled na API 26+,
     * z bezpiecznym fallbackiem przez Settings.Global.ANIMATOR_DURATION_SCALE).
     */
    fun areAnimationsEnabled(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (!ValueAnimator.areAnimatorsEnabled()) return false
            }
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            scale != 0f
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
     * Kierunkowe przejście Shared Axis X (Slide + Fade) dla zakładki lub kalendarza.
     * Bezpiecznie anuluje poprzednią animację i natychmiast przeskakuje do celu przy wyłączonych animacjach.
     */
    fun animateSharedAxisX(
        view: View,
        direction: Int,
        distanceDp: Float = 20f,
        durationMs: Long = TAB_SLIDE_DURATION_MS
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
            .setInterpolator(sharedAxisInterpolator)
            .withEndAction {
                view.alpha = 1f
                view.translationX = 0f
            }
            .start()
    }

    /**
     * Delikatny podskok ikony wybranej zakładki (scale 0.90 -> 1.05 -> 1.00).
     */
    fun animateIconBounce(icon: View) {
        icon.animate().cancel()
        if (!areAnimationsEnabled(icon.context)) {
            icon.scaleX = 1f
            icon.scaleY = 1f
            return
        }
        icon.scaleX = 0.90f
        icon.scaleY = 0.90f
        icon.animate()
            .scaleX(1.05f)
            .scaleY(1.05f)
            .setDuration(105L)
            .setInterpolator(sharedAxisInterpolator)
            .withEndAction {
                icon.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(115L)
                    .setInterpolator(sharedAxisInterpolator)
                    .withEndAction {
                        icon.scaleX = 1f
                        icon.scaleY = 1f
                    }
                    .start()
            }
            .start()
    }

    /**
     * Płynnie przesuwa pigułkę aktywnej zakładki w dolnym pasku nawigacji (translationX + width).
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

        val shouldAnimate = animate &&
            pill.visibility == View.VISIBLE &&
            lp.width > 0 &&
            areAnimationsEnabled(pill.context)

        if (!shouldAnimate) {
            if (lp.width != targetW || lp.height != targetH) {
                lp.width = targetW
                lp.height = targetH
                pill.layoutParams = lp
            }
            pill.translationX = targetX
            pill.translationY = targetY
            pill.visibility = View.VISIBLE
            return
        }

        val startX = pill.translationX
        val startW = lp.width
        pill.translationY = targetY
        if (lp.height != targetH) {
            lp.height = targetH
            pill.layoutParams = lp
        }

        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = DOCK_PILL_DURATION_MS
            interpolator = sharedAxisInterpolator
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                pill.translationX = startX + (targetX - startX) * f
                val curW = (startW + (targetW - startW) * f).toInt().coerceAtLeast(1)
                val curLp = pill.layoutParams
                if (curLp.width != curW) {
                    curLp.width = curW
                    pill.layoutParams = curLp
                }
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (pill.tag === animation) {
                        pill.tag = null
                    }
                    pill.translationX = targetX
                    val endLp = pill.layoutParams
                    if (endLp.width != targetW) {
                        endLp.width = targetW
                        pill.layoutParams = endLp
                    }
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
     * Miękkie wciśnięcie sprężyste (Spring Press) bez przechwytywania gestów.
     * ZAWSZE zwraca false, aby nie blokować onClick, onLongClick, drag&drop, Ripple ani przewijania.
     */
    fun attachSpringPress(view: View, pressedScale: Float = 0.97f) {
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
                interpolator = sharedAxisInterpolator
            }
            TransitionManager.beginDelayedTransition(sceneRoot, transition)
        } catch (_: Exception) {
        }
    }

    /**
     * Płynny Cross-Fade przy zmianie motywu (np. Jasny <-> Ciemny / Sezonowy) za pomocą
     * tymczasowego zrzutu poprzedniego stanu na wierzchu głównego kontenera.
     * Natychmiast usuwa widok nakładki i zwalnia Bitmap po zakończeniu (lub przy błędzie).
     */
    fun runThemeCrossFade(rootContainer: FrameLayout, applyThemeChange: () -> Unit) {
        if (!areAnimationsEnabled(rootContainer.context) ||
            rootContainer.width <= 0 ||
            rootContainer.height <= 0
        ) {
            applyThemeChange()
            return
        }

        // Usuń ewentualną poprzednią trwającą nakładkę przed zrobieniem nowego zrzutu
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
            elevation = 100f * resources.displayMetrics.density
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
            applyThemeChange()
            overlay.animate()
                .alpha(0f)
                .setDuration(THEME_CROSSFADE_DURATION_MS)
                .setInterpolator(sharedAxisInterpolator)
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
