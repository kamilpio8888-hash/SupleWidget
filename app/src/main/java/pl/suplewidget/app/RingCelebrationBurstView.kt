package pl.suplewidget.app

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

/**
 * Dyskretny, szybki mikro-wybuch 14 punktów/iskier w kolorach akcentowych szmaragdu i złota
 * wokół głównego pierścienia dnia (~420 ms, EASE_OUT_EXPO).
 * Wyzwalany WYŁĄCZNIE przy przejściu postępu dnia z wartości < 100% na 100%.
 * Zero alokacji w onDraw.
 */
class RingCelebrationBurstView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val sparkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val sparkCos = FloatArray(SPARK_COUNT)
    private val sparkSin = FloatArray(SPARK_COUNT)
    private val sparkReach = FloatArray(SPARK_COUNT)
    private val sparkSizeFactor = FloatArray(SPARK_COUNT)
    private val sparkColorIndex = IntArray(SPARK_COUNT)

    private val darkColors = intArrayOf(
        0xFF34D399.toInt(),
        0xFFFBBF24.toInt(),
        0xFF2DD4BF.toInt(),
        0xFFFDE68A.toInt(),
        0xFF10B981.toInt()
    )
    private val lightColors = intArrayOf(
        0xFF047857.toInt(),
        0xFFD97706.toInt(),
        0xFF0D9488.toInt(),
        0xFFF59E0B.toInt(),
        0xFF059669.toInt()
    )

    private var burstProgress: Float = 0f
    private var isBurstActive: Boolean = false
    private var isLightTheme: Boolean = false
    private var burstAnimator: ValueAnimator? = null

    init {
        isClickable = false
        isFocusable = false
        visibility = GONE
        val step = (Math.PI * 2.0) / SPARK_COUNT
        for (i in 0 until SPARK_COUNT) {
            val jitter = if (i % 2 == 0) 0.08 else -0.07
            val angle = i * step + jitter - Math.PI / 2.0
            sparkCos[i] = cos(angle).toFloat()
            sparkSin[i] = sin(angle).toFloat()
            sparkReach[i] = if (i % 3 == 0) 1.0f else if (i % 2 == 0) 0.86f else 0.72f
            sparkSizeFactor[i] = if (i % 3 == 0) 1.15f else if (i % 2 == 0) 0.92f else 0.75f
            sparkColorIndex[i] = i % darkColors.size
        }
    }

    fun setLightTheme(light: Boolean) {
        isLightTheme = light
    }

    fun triggerBurst() {
        burstAnimator?.cancel()
        burstAnimator = null
        if (!UiMotionHelper.areAnimationsEnabled(context)) {
            isBurstActive = false
            visibility = GONE
            return
        }
        isBurstActive = true
        burstProgress = 0f
        visibility = VISIBLE
        burstAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = UiMotionHelper.FULL_DAY_BURST_DURATION_MS
            interpolator = UiMotionHelper.EASE_OUT_EXPO
            addUpdateListener { anim ->
                burstProgress = anim.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    isBurstActive = false
                    burstProgress = 0f
                    visibility = GONE
                    if (burstAnimator === animation) burstAnimator = null
                }

                override fun onAnimationCancel(animation: Animator) {
                    isBurstActive = false
                    visibility = GONE
                    if (burstAnimator === animation) burstAnimator = null
                }
            })
            start()
        }
    }

    override fun onDetachedFromWindow() {
        burstAnimator?.cancel()
        burstAnimator = null
        isBurstActive = false
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!isBurstActive) return
        val size = minOf(width, height).toFloat()
        if (size <= 0f) return

        val cx = width * 0.5f
        val cy = height * 0.5f
        val d = resources.displayMetrics.density
        val startRadius = size * 0.34f
        val maxExtra = size * 0.145f
        val t = burstProgress.coerceIn(0f, 1f)
        // Szybki rozbłysk, a następnie miękkie wygaśnięcie
        val alphaFactor = when {
            t < 0.18f -> t / 0.18f
            else -> ((1f - t) / 0.82f).coerceIn(0f, 1f)
        }
        val radiusScale = 1f - 0.45f * t
        val palette = if (isLightTheme) lightColors else darkColors

        for (i in 0 until SPARK_COUNT) {
            val dist = startRadius + maxExtra * sparkReach[i] * t
            val px = cx + sparkCos[i] * dist
            val py = cy + sparkSin[i] * dist
            val dotR = (2.7f * d) * sparkSizeFactor[i] * radiusScale
            val color = palette[sparkColorIndex[i]]
            val coreAlpha = (245f * alphaFactor).toInt().coerceIn(0, 255)
            val haloAlpha = (72f * alphaFactor).toInt().coerceIn(0, 255)

            glowPaint.color = (color and 0x00FFFFFF) or (haloAlpha shl 24)
            canvas.drawCircle(px, py, dotR * 2.0f, glowPaint)

            sparkPaint.color = (color and 0x00FFFFFF) or (coreAlpha shl 24)
            canvas.drawCircle(px, py, dotR, sparkPaint)
        }
    }

    companion object {
        const val SPARK_COUNT = 14

        /**
         * Czysta reguła wyzwalania mikro-wybuchu 100% dnia:
         * zwraca true WYŁĄCZNIE przy rzeczywistym przejściu z < 100% na 100% (nigdy na starcie aplikacji
         * ani przy ponownym odświeżeniu już ukończonego 100% dnia).
         */
        fun shouldTriggerFullDayBurst(
            previousPercent: Int?,
            currentPercent: Int,
            hasSupplements: Boolean
        ): Boolean {
            if (!hasSupplements) return false
            if (previousPercent == null) return false
            return previousPercent < 100 && currentPercent >= 100
        }
    }
}
