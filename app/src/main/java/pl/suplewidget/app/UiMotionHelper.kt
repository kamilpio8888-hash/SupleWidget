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
import android.transition.ChangeBounds
import android.transition.TransitionManager
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import java.time.YearMonth
import kotlin.math.abs

/**
 * Lekki zestaw pomocników animacji i mikrointerakcji UI oparty wyłącznie o natywne API Androida
 * (bez nowych zależności Gradle i bez statycznych referencji do Activity / View).
 * W pełni respektuje systemowe ustawienie skali animacji.
 */
object UiMotionHelper {

    const val DIRECTION_BACKWARD = -1
    const val DIRECTION_NONE = 0
    const val DIRECTION_FORWARD = 1

    const val TAB_SLIDE_DISTANCE_DP = 30f
    const val TAB_EXIT_DISTANCE_DP = 16f
    const val TAB_SLIDE_DURATION_MS = 175L
    const val TAB_EXIT_DURATION_MS = 85L
    const val TAB_ENTER_DELAY_MS = 55L

    const val MONTH_SLIDE_DISTANCE_DP = 36f
    const val MONTH_TITLE_SLIDE_DISTANCE_DP = 20f
    const val MONTH_SLIDE_DURATION_MS = 260L

    const val DOCK_PILL_DURATION_MS = 240L
    const val LAYOUT_TRANSITION_DURATION_MS = 260L
    const val BENTO_REORDER_DURATION_MS = 260L
    const val THEME_CROSSFADE_DURATION_MS = 260L

    const val RING_PROGRESS_DURATION_MS = 380L
    const val ODOMETER_DURATION_MS = 340L
    const val FULL_DAY_BURST_DURATION_MS = 420L
    const val TOGGLE_SPRING_DURATION_MS = 220L

    const val SPRING_DOWN_DURATION_MS = 85L
    const val SPRING_QUICK_TAP_DIP_MS = 55L
    const val SPRING_UP_DURATION_MS = 250L
    const val SPRING_CANCEL_DURATION_MS = 130L

    const val SPRING_SCALE_CARD = 0.94f
    const val SPRING_SCALE_ADD_FAB = 0.89f

    private const val THEME_CROSSFADE_TAG = "suple_theme_crossfade_overlay"
    private const val TAB_ENTER_ANIM_TAG_KEY = 0x53555054 // "SUPT"

    /** Główna krzywa wejścia, zakładek, przesuwania kart, zmiany miesięcy, licznika % i pierścienia. */
    val EASE_OUT_EXPO: PathInterpolator by lazy { PathInterpolator(0.22f, 1f, 0.36f, 1f) }

    /** Delikatny sprężysty powrót dla pigułki dolnego paska, kółka przełącznika O/| i morfujących przycisków. */
    val EASE_SPRING_SOFT: PathInterpolator by lazy { PathInterpolator(0.34f, 1.32f, 0.64f, 1f) }

    /** Szybkie, zdecydowane wciśnięcie (Spring Press / zwijanie przycisku). */
    val EASE_PRESS: PathInterpolator by lazy { PathInterpolator(0.4f, 0f, 1f, 1f) }

    /** Natychmiastowe wygaszanie wychodzącej zakładki (szybki spadek alpha na starcie). */
    private val EASE_TAB_FADE_OUT: PathInterpolator by lazy { PathInterpolator(0f, 0f, 0.55f, 1f) }

    /** Łagodny start widoczności wchodzącej zakładki, eliminujący nakładanie dużych nagłówków. */
    private val EASE_TAB_FADE_IN: PathInterpolator by lazy { PathInterpolator(0.30f, 0f, 0.35f, 1f) }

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
     * Czysta funkcja koloru ARGB (liniowa interpolacja kanałów bez alokacji obiektów).
     */
    fun blendArgb(fromColor: Int, toColor: Int, fraction: Float): Int {
        val t = fraction.coerceIn(0f, 1f)
        val a = ((fromColor ushr 24) and 0xFF) + (((toColor ushr 24) and 0xFF) - ((fromColor ushr 24) and 0xFF)) * t
        val r = ((fromColor ushr 16) and 0xFF) + (((toColor ushr 16) and 0xFF) - ((fromColor ushr 16) and 0xFF)) * t
        val g = ((fromColor ushr 8) and 0xFF) + (((toColor ushr 8) and 0xFF) - ((fromColor ushr 8) and 0xFF)) * t
        val b = (fromColor and 0xFF) + ((toColor and 0xFF) - (fromColor and 0xFF)) * t
        return ((a.toInt() and 0xFF) shl 24) or
            ((r.toInt() and 0xFF) shl 16) or
            ((g.toInt() and 0xFF) shl 8) or
            (b.toInt() and 0xFF)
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

    private fun cancelTabEnterAnimator(view: View) {
        (view.getTag(TAB_ENTER_ANIM_TAG_KEY) as? Animator)?.cancel()
        view.setTag(TAB_ENTER_ANIM_TAG_KEY, null)
    }

    /**
     * Anuluje bieżącą animację nieaktywnego kontenera zakładki i czysto go chowa.
     */
    fun resetInactiveTabView(view: View) {
        cancelTabEnterAnimator(view)
        view.animate().cancel()
        view.alpha = 1f
        view.translationX = 0f
        view.visibility = View.GONE
    }

    /**
     * Dwukierunkowe przejście Material Shared Axis X dla zakładek (~230 ms łącznie):
     * wychodzący ekran szybko wygasa w 85 ms z krótkim przesunięciem, a wchodzący startuje
     * z opóźnieniem 55 ms (ruch przestrzenny na EASE_OUT_EXPO + łagodne narastanie alpha),
     * dzięki czemu duże nagłówki zakładek nigdy nie nakładają się czytelnie (także w motywie Jasny).
     */
    fun animateTabSharedAxisX(
        outgoing: View?,
        incoming: View,
        direction: Int
    ) {
        cancelTabEnterAnimator(incoming)
        incoming.animate().cancel()
        if (outgoing != null && outgoing !== incoming) {
            cancelTabEnterAnimator(outgoing)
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
        val hasOutgoing = outgoing != null && outgoing !== incoming && outgoing.visibility == View.VISIBLE
        if (hasOutgoing && outgoing != null) {
            val exitTargetX = -direction * TAB_EXIT_DISTANCE_DP * d
            outgoing.animate()
                .alpha(0f)
                .translationX(exitTargetX)
                .setStartDelay(0L)
                .setDuration(TAB_EXIT_DURATION_MS)
                .setInterpolator(EASE_TAB_FADE_OUT)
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

        val enterAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            startDelay = if (hasOutgoing) TAB_ENTER_DELAY_MS else 0L
            duration = TAB_SLIDE_DURATION_MS
            addUpdateListener { anim ->
                val rawT = anim.animatedFraction.coerceIn(0f, 1f)
                val slideT = EASE_OUT_EXPO.getInterpolation(rawT)
                val alphaT = EASE_TAB_FADE_IN.getInterpolation(rawT)
                incoming.translationX = enterStartX * (1f - slideT)
                incoming.alpha = alphaT
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (incoming.getTag(TAB_ENTER_ANIM_TAG_KEY) === animation) {
                        incoming.setTag(TAB_ENTER_ANIM_TAG_KEY, null)
                        incoming.alpha = 1f
                        incoming.translationX = 0f
                    }
                }

                override fun onAnimationCancel(animation: Animator) {
                    if (incoming.getTag(TAB_ENTER_ANIM_TAG_KEY) === animation) {
                        incoming.setTag(TAB_ENTER_ANIM_TAG_KEY, null)
                    }
                }
            })
        }
        incoming.setTag(TAB_ENTER_ANIM_TAG_KEY, enterAnimator)
        enterAnimator.start()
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
            .setInterpolator(EASE_OUT_EXPO)
            .withLayer()
            .withEndAction {
                view.alpha = 1f
                view.translationX = 0f
            }
            .start()
    }

    /**
     * Sprężysty podskok ikony wybranej zakładki (scale 0.86 -> 1.00 na EASE_SPRING_SOFT).
     */
    fun animateIconBounce(icon: View) {
        icon.animate().cancel()
        if (!areAnimationsEnabled(icon.context)) {
            icon.scaleX = 1f
            icon.scaleY = 1f
            return
        }
        icon.scaleX = 0.84f
        icon.scaleY = 0.84f
        icon.animate()
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(240L)
            .setInterpolator(EASE_SPRING_SOFT)
            .withEndAction {
                icon.scaleX = 1f
                icon.scaleY = 1f
            }
            .start()
    }

    fun isDockPillAnimating(pill: View): Boolean {
        val anim = pill.tag as? Animator ?: return false
        return anim.isRunning
    }

    /**
     * Płynnie przesuwa pigułkę aktywnej zakładki w dolnym pasku nawigacji przez translationX
     * bez wywoływania requestLayout() w trakcie animacji (240 ms, EASE_SPRING_SOFT).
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

        if (lp.width != targetW || lp.height != targetH) {
            lp.width = targetW
            lp.height = targetH
            pill.layoutParams = lp
        }
        pill.translationY = targetY

        val shouldAnimate = animate &&
            wasPositioned &&
            abs(targetX - pill.translationX) > 1f &&
            areAnimationsEnabled(pill.context)

        if (!shouldAnimate) {
            pill.translationX = targetX
            pill.visibility = View.VISIBLE
            return
        }

        val startX = pill.translationX
        val animator = ValueAnimator.ofFloat(startX, targetX).apply {
            duration = DOCK_PILL_DURATION_MS
            interpolator = EASE_SPRING_SOFT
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
     * Wciśnięcie: EASE_PRESS (~85 ms), sprężysty powrót: EASE_SPRING_SOFT (~250 ms).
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
                            .setInterpolator(EASE_PRESS)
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
                                .setInterpolator(EASE_PRESS)
                                .withEndAction {
                                    v.animate()
                                        .scaleX(1f)
                                        .scaleY(1f)
                                        .setDuration(SPRING_UP_DURATION_MS)
                                        .setInterpolator(EASE_SPRING_SOFT)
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
                                .setInterpolator(EASE_SPRING_SOFT)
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
                            .setInterpolator(EASE_OUT_EXPO)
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
                interpolator = EASE_OUT_EXPO
            }
            TransitionManager.beginDelayedTransition(sceneRoot, transition)
        } catch (_: Exception) {
        }
    }

    /**
     * Płynna animacja zmiany granic/wysokości kontenera kart (ChangeBounds na EASE_OUT_EXPO).
     * Przed uruchomieniem zawsze kończy poprzednie przejście, aby zapobiec nakładaniu.
     */
    fun beginBoundsTransition(sceneRoot: ViewGroup, durationMs: Long = BENTO_REORDER_DURATION_MS) {
        try {
            TransitionManager.endTransitions(sceneRoot)
            if (!sceneRoot.isLaidOut || !areAnimationsEnabled(sceneRoot.context)) return
            val transition = ChangeBounds().apply {
                duration = durationMs
                interpolator = EASE_OUT_EXPO
            }
            TransitionManager.beginDelayedTransition(sceneRoot, transition)
        } catch (_: Exception) {
        }
    }

    /**
     * Zapamiętuje aktualne pozycje (X, Y) wszystkich otagowanych kart wewnątrz kontenera siatki
     * przed przebudową — do płynnego przejścia FLIP przy zmianie kolejności lub układu kart.
     */
    fun captureCardPositions(container: ViewGroup, tagPrefix: String): Map<String, Pair<Float, Float>> {
        val result = HashMap<String, Pair<Float, Float>>()
        if (!container.isLaidOut) return result

        fun walk(group: ViewGroup, offsetX: Float, offsetY: Float) {
            for (i in 0 until group.childCount) {
                val child = group.getChildAt(i)
                val cx = offsetX + child.left + child.translationX
                val cy = offsetY + child.top + child.translationY
                val tag = child.tag as? String
                if (tag != null && tag.startsWith(tagPrefix)) {
                    result[tag] = Pair(cx, cy)
                } else if (child is ViewGroup) {
                    walk(child, cx, cy)
                }
            }
        }
        walk(container, 0f, 0f)
        return result
    }

    /**
     * Po przebudowaniu kontenera kart animuje płynnie pozycje kart, które zmieniły położenie (FLIP),
     * z użyciem krzywej EASE_OUT_EXPO (~260 ms). Gdy animacje są wyłączone — nie robi nic.
     */
    fun animateCardsFromCapturedPositions(
        container: ViewGroup,
        previousPositions: Map<String, Pair<Float, Float>>,
        tagPrefix: String,
        durationMs: Long = BENTO_REORDER_DURATION_MS
    ) {
        if (previousPositions.isEmpty() || !areAnimationsEnabled(container.context)) return
        val vto = container.viewTreeObserver
        if (!vto.isAlive) return
        vto.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (container.viewTreeObserver.isAlive) {
                    container.viewTreeObserver.removeOnPreDrawListener(this)
                }
                fun walkAndAnimate(group: ViewGroup, offsetX: Float, offsetY: Float) {
                    for (i in 0 until group.childCount) {
                        val child = group.getChildAt(i)
                        val cx = offsetX + child.left
                        val cy = offsetY + child.top
                        val tag = child.tag as? String
                        if (tag != null && tag.startsWith(tagPrefix)) {
                            val prev = previousPositions[tag]
                            if (prev != null) {
                                val dx = prev.first - cx
                                val dy = prev.second - cy
                                if (abs(dx) > 1f || abs(dy) > 1f) {
                                    child.animate().cancel()
                                    child.translationX = dx
                                    child.translationY = dy
                                    child.animate()
                                        .translationX(0f)
                                        .translationY(0f)
                                        .setDuration(durationMs)
                                        .setInterpolator(EASE_OUT_EXPO)
                                        .withLayer()
                                        .withEndAction {
                                            child.translationX = 0f
                                            child.translationY = 0f
                                        }
                                        .start()
                                }
                            }
                        } else if (child is ViewGroup) {
                            walkAndAnimate(child, cx, cy)
                        }
                    }
                }
                walkAndAnimate(container, 0f, 0f)
                return true
            }
        })
    }

    /**
     * Płynny Cross-Fade przy zmianie motywu (Jasny <-> Ciemny / Sezonowy) za pomocą
     * nieprzezroczystego zrzutu poprzedniego stanu (Bitmap) robionego PRZED zmianą kolorów AppUiPalette,
     * umieszczanego na wierzchu głównego kontenera (EASE_OUT_EXPO, 260 ms).
     * Natychmiast usuwa wcześniejszą nakładkę przed zrobieniem zrzutu, aby stara jasna klatka
     * nigdy nie prześwitywała półprzezroczyście pod nową ciemną wersją.
     */
    fun runThemeCrossFade(rootContainer: FrameLayout, applyThemeChange: () -> Unit) {
        removeExistingCrossFadeOverlay(rootContainer)
        if (!areAnimationsEnabled(rootContainer.context) ||
            rootContainer.width <= 0 ||
            rootContainer.height <= 0
        ) {
            applyThemeChange()
            return
        }

        val prevOpaqueBase = AppUiPalette.current.screenBgTop or (0xFF shl 24)
        val snapshot: Bitmap? = try {
            val bmp = Bitmap.createBitmap(rootContainer.width, rootContainer.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(prevOpaqueBase)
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
                .setInterpolator(EASE_OUT_EXPO)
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
