package pl.suplewidget.app

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

enum class MorphButtonState {
    IDLE,
    COLLAPSING,
    EXPANDING_DONE,
    HOLDING_DONE,
    RESTORING
}

/**
 * Lekki pomocnik morfingu przycisków jednorazowych akcji potwierdzających:
 * „akcja → zwężenie do kółka (~140 ms) → szmaragdowa pigułka ✓ Gotowe (~180 ms, EASE_SPRING_SOFT)
 * → utrzymanie ~1.3 s → płynny powrót do oryginalnego tekstu i kształtu”.
 * Zabezpiecza przed wielokrotnym tapnięciem w trakcie animacji i czysto resetuje stan w onViewDetachedFromWindow.
 */
object MorphActionButtonHelper {

    const val COLLAPSE_DURATION_MS = 140L
    const val EXPAND_DURATION_MS = 180L
    const val HOLD_DONE_DURATION_MS = 1300L
    const val RESTORE_DURATION_MS = 220L

    private const val CONTROLLER_TAG_KEY = 0x5355504D // "SUPM"

    /** Czysta reguła blokady wielokrotnego tapnięcia w trakcie trwającego morfingu. */
    fun canStartMorph(state: MorphButtonState): Boolean = state == MorphButtonState.IDLE

    /**
     * Wylicza docelową szerokość pigułki potwierdzenia („✓ Gotowe”) tak, aby nawet wąski przycisk
     * (np. „Wyślij”) rozszerzył się do pełnej szerokości tekstu wraz z paddingiem bez ucinania do „✓ Got...”.
     */
    fun computeDoneTargetWidthPx(
        originalWidthPx: Int,
        circleSizePx: Int,
        measuredTextWidthPx: Float,
        horizontalPaddingPx: Int,
        extraSafetyPx: Float
    ): Int {
        val requiredForText = kotlin.math.ceil(
            (measuredTextWidthPx + horizontalPaddingPx + extraSafetyPx).toDouble()
        ).toInt()
        return maxOf(originalWidthPx, circleSizePx * 2, requiredForText)
    }

    fun isMorphing(button: TextView): Boolean {
        val controller = button.getTag(CONTROLLER_TAG_KEY) as? MorphController ?: return false
        return !canStartMorph(controller.state)
    }

    /**
     * Uruchamia sekwencję potwierdzenia na przycisku/pigułce akcji.
     * Zwraca false, jeśli morfing już trwa (ochrona przed wielokrotnym kliknięciem).
     */
    fun triggerSuccess(
        button: TextView,
        doneLabel: String = "✓ Gotowe",
        holdMs: Long = HOLD_DONE_DURATION_MS
    ): Boolean {
        val existing = button.getTag(CONTROLLER_TAG_KEY) as? MorphController
        if (existing != null && !canStartMorph(existing.state)) {
            return false
        }
        val controller = MorphController(button, doneLabel, holdMs)
        button.setTag(CONTROLLER_TAG_KEY, controller)
        controller.start()
        return true
    }

    private class MorphController(
        private val button: TextView,
        private val doneLabel: String,
        private val holdMs: Long
    ) : View.OnAttachStateChangeListener {

        var state: MorphButtonState = MorphButtonState.IDLE
            private set

        private val originalText: CharSequence = button.text
        private val originalTextColor: Int = button.currentTextColor
        private val originalBackground: Drawable? = button.background
        private val originalLpWidth: Int = button.layoutParams?.width ?: LinearLayout.LayoutParams.WRAP_CONTENT
        private val originalWeight: Float = (button.layoutParams as? LinearLayout.LayoutParams)?.weight ?: 0f
        private val originalWidthPx: Int = button.width
        private val originalHeightPx: Int = button.height
        private val originalMinWidth: Int = button.minWidth
        private val originalMinimumWidth: Int = button.minimumWidth
        private val originalEllipsize = button.ellipsize

        private var activeAnimator: ValueAnimator? = null
        private var pendingRunnable: Runnable? = null
        private var cleanedUp: Boolean = false

        fun start() {
            if (!button.isAttachedToWindow) return
            button.addOnAttachStateChangeListener(this)

            val p = AppUiPalette.current
            val d = button.resources.displayMetrics.density
            val doneDrawable = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(p.primaryButtonEndBg, p.primaryButtonBg)
            ).apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 999f * d
            }

            val circleSize = originalHeightPx.coerceAtLeast((34 * d).toInt()).coerceAtMost((48 * d).toInt())
            val desiredLayoutW = android.text.Layout.getDesiredWidth(doneLabel, button.paint)
            val measuredDoneText = maxOf(button.paint.measureText(doneLabel), desiredLayoutW)
            val horizontalPad = maxOf(
                button.paddingLeft + button.paddingRight,
                button.compoundPaddingLeft + button.compoundPaddingRight
            )
            val doneTargetW = computeDoneTargetWidthPx(
                originalWidthPx = originalWidthPx,
                circleSizePx = circleSize,
                measuredTextWidthPx = measuredDoneText,
                horizontalPaddingPx = horizontalPad,
                extraSafetyPx = 18f * d
            )

            if (!UiMotionHelper.areAnimationsEnabled(button.context) || originalWidthPx <= 0 || originalHeightPx <= 0) {
                state = MorphButtonState.HOLDING_DONE
                button.ellipsize = null
                setButtonWidth(doneTargetW)
                button.text = doneLabel
                button.setTextColor(p.onPrimaryButton)
                button.background = doneDrawable
                scheduleHoldAndRestore(animateRestore = false)
                return
            }

            state = MorphButtonState.COLLAPSING
            button.minWidth = 0
            button.minimumWidth = 0
            (button.layoutParams as? LinearLayout.LayoutParams)?.let { lp ->
                if (lp.weight > 0f) {
                    lp.weight = 0f
                    lp.width = originalWidthPx
                    button.layoutParams = lp
                }
            }

            val morphBg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(p.primaryButtonBg)
                cornerRadius = button.resources.getDimension(R.dimen.radius_control)
            }
            button.background = morphBg

            val startRadius = button.resources.getDimension(R.dimen.radius_control)
            val circleRadius = circleSize * 0.5f

            // Faza 1: Zwężenie do kółka (~140 ms) + krótki impuls
            activeAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = COLLAPSE_DURATION_MS
                interpolator = UiMotionHelper.EASE_PRESS
                addUpdateListener { anim ->
                    val t = anim.animatedValue as Float
                    val curW = (originalWidthPx + (circleSize - originalWidthPx) * t).roundToInt()
                    setButtonWidth(curW)
                    morphBg.cornerRadius = startRadius + (circleRadius - startRadius) * t
                    val textAlpha = ((1f - t * 1.4f).coerceIn(0f, 1f) * 255f).toInt()
                    button.setTextColor((originalTextColor and 0x00FFFFFF) or (textAlpha shl 24))
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        if (cleanedUp) return
                        button.text = ""
                        button.animate()
                            .scaleX(1.06f)
                            .scaleY(1.06f)
                            .setDuration(65L)
                            .setInterpolator(UiMotionHelper.EASE_OUT_EXPO)
                            .withEndAction {
                                if (cleanedUp) return@withEndAction
                                button.scaleX = 1f
                                button.scaleY = 1f
                                startExpandToDone(circleSize, doneTargetW, doneDrawable, p.onPrimaryButton)
                            }
                            .start()
                    }
                })
                start()
            }
        }

        private fun startExpandToDone(
            circleSize: Int,
            doneTargetW: Int,
            doneDrawable: GradientDrawable,
            doneTextColor: Int
        ) {
            state = MorphButtonState.EXPANDING_DONE
            button.ellipsize = null
            button.background = doneDrawable
            button.text = doneLabel
            button.setTextColor(doneTextColor and 0x00FFFFFF)

            // Faza 2: Rozciągnięcie na szmaragdową pigułkę „✓ Gotowe” (~180 ms, EASE_SPRING_SOFT)
            activeAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = EXPAND_DURATION_MS
                interpolator = UiMotionHelper.EASE_SPRING_SOFT
                addUpdateListener { anim ->
                    val t = anim.animatedValue as Float
                    val curW = (circleSize + (doneTargetW - circleSize) * t).roundToInt().coerceAtLeast(circleSize)
                    setButtonWidth(curW)
                    val textAlpha = (t.coerceIn(0f, 1f) * 255f).toInt()
                    button.setTextColor((doneTextColor and 0x00FFFFFF) or (textAlpha shl 24))
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        if (cleanedUp) return
                        setButtonWidth(doneTargetW)
                        button.setTextColor(doneTextColor)
                        state = MorphButtonState.HOLDING_DONE
                        scheduleHoldAndRestore(animateRestore = true)
                    }
                })
                start()
            }
        }

        private fun scheduleHoldAndRestore(animateRestore: Boolean) {
            val runnable = Runnable {
                if (cleanedUp) return@Runnable
                if (!animateRestore || !UiMotionHelper.areAnimationsEnabled(button.context)) {
                    restoreAndCleanup()
                    return@Runnable
                }
                state = MorphButtonState.RESTORING
                val startW = button.width.coerceAtLeast(doneTargetWidthFallback())
                activeAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                    duration = RESTORE_DURATION_MS
                    interpolator = UiMotionHelper.EASE_OUT_EXPO
                    addUpdateListener { anim ->
                        val t = anim.animatedValue as Float
                        val curW = (startW + (originalWidthPx - startW) * t).roundToInt()
                        setButtonWidth(curW)
                        if (t > 0.55f && button.text != originalText) {
                            button.ellipsize = originalEllipsize
                            button.text = originalText
                            button.background = originalBackground
                        }
                        val targetColor = if (t > 0.55f) originalTextColor else AppUiPalette.current.onPrimaryButton
                        val alphaFactor = if (t <= 0.55f) (1f - t / 0.55f) else ((t - 0.55f) / 0.45f)
                        val a = (alphaFactor.coerceIn(0f, 1f) * 255f).toInt()
                        button.setTextColor((targetColor and 0x00FFFFFF) or (a shl 24))
                    }
                    addListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            restoreAndCleanup()
                        }
                    })
                    start()
                }
            }
            pendingRunnable = runnable
            button.postDelayed(runnable, holdMs)
        }

        private fun doneTargetWidthFallback(): Int = maxOf(button.width, 1)

        private fun setButtonWidth(widthPx: Int) {
            val lp = button.layoutParams ?: return
            if (lp.width != widthPx) {
                lp.width = widthPx
                button.layoutParams = lp
            }
        }

        private fun restoreAndCleanup() {
            if (cleanedUp) return
            cleanedUp = true
            state = MorphButtonState.IDLE
            activeAnimator?.cancel()
            activeAnimator = null
            pendingRunnable?.let { button.removeCallbacks(it) }
            pendingRunnable = null
            button.animate().cancel()
            button.scaleX = 1f
            button.scaleY = 1f
            button.minWidth = originalMinWidth
            button.minimumWidth = originalMinimumWidth
            button.ellipsize = originalEllipsize
            button.text = originalText
            button.setTextColor(originalTextColor)
            button.background = originalBackground
            button.layoutParams?.let { lp ->
                lp.width = originalLpWidth
                if (lp is LinearLayout.LayoutParams) {
                    lp.weight = originalWeight
                }
                button.layoutParams = lp
            }
            button.removeOnAttachStateChangeListener(this)
            if (button.getTag(CONTROLLER_TAG_KEY) === this) {
                button.setTag(CONTROLLER_TAG_KEY, null)
            }
        }

        override fun onViewAttachedToWindow(v: View) = Unit

        override fun onViewDetachedFromWindow(v: View) {
            restoreAndCleanup()
        }
    }
}
