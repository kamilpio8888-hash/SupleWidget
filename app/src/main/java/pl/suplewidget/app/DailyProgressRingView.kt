package pl.suplewidget.app

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import kotlin.math.abs

class DailyProgressRingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var completed = 0
    private var total = 0
    private var subtitle = "0/0 porcji"
    private var hasSupplements = true
    private var isLightTheme = false
    private var drawCenterPercentText = true

    private var hasInitialFraction = false
    private var targetFraction = 0f
    private var displayedFraction = 0f
    private var progressAnimator: ValueAnimator? = null

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#1A273B")
        strokeCap = Paint.Cap.ROUND
    }

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#382DD4BF")
        strokeCap = Paint.Cap.ROUND
    }

    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F8FAFC")
        textAlign = Paint.Align.CENTER
        typeface = AppTypography.numericBold(context)
        fontFeatureSettings = "tnum"
    }

    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#94A3B8")
        textAlign = Paint.Align.CENTER
        typeface = AppTypography.numericMedium(context)
        fontFeatureSettings = "tnum"
    }

    private val arcRect = RectF()
    private var cachedShaderSize = -1
    private var cachedShaderLight = false

    fun setDrawCenterPercentText(draw: Boolean) {
        if (drawCenterPercentText == draw) return
        drawCenterPercentText = draw
        invalidate()
    }

    fun setLightTheme(light: Boolean) {
        if (isLightTheme == light) return
        isLightTheme = light
        cachedShaderSize = -1
        invalidate()
    }

    fun setProgressData(
        completedDoses: Int,
        totalDoses: Int,
        subtitleText: String,
        hasAnySupplements: Boolean = true,
        animate: Boolean = true
    ) {
        completed = completedDoses.coerceAtLeast(0)
        total = totalDoses.coerceAtLeast(0)
        subtitle = subtitleText
        hasSupplements = hasAnySupplements

        val newFraction = when {
            !hasSupplements -> 0f
            total == 0 -> 1f
            else -> (completed.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        }
        targetFraction = newFraction

        if (!hasInitialFraction || !animate || !UiMotionHelper.areAnimationsEnabled(context)) {
            hasInitialFraction = true
            progressAnimator?.cancel()
            progressAnimator = null
            displayedFraction = newFraction
            invalidate()
            return
        }

        if (abs(displayedFraction - newFraction) < 0.002f) {
            displayedFraction = newFraction
            invalidate()
            return
        }

        progressAnimator?.cancel()
        val startFraction = displayedFraction
        progressAnimator = ValueAnimator.ofFloat(startFraction, newFraction).apply {
            duration = UiMotionHelper.RING_PROGRESS_DURATION_MS
            interpolator = UiMotionHelper.EASE_OUT_EXPO
            addUpdateListener { anim ->
                displayedFraction = anim.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    displayedFraction = newFraction
                    if (progressAnimator === animation) progressAnimator = null
                    invalidate()
                }

                override fun onAnimationCancel(animation: Animator) {
                    if (progressAnimator === animation) progressAnimator = null
                }
            })
            start()
        }
    }

    override fun onDetachedFromWindow() {
        progressAnimator?.cancel()
        progressAnimator = null
        displayedFraction = targetFraction
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = minOf(width, height).toFloat()
        if (size <= 0f) return

        val palette = if (isLightTheme) AppUiPalette.LIGHT else AppUiPalette.DARK
        val strokeW = size * 0.095f
        val pad = strokeW * 1.15f
        val cx = width / 2f
        val cy = height / 2f
        val radius = (size / 2f) - pad

        arcRect.set(cx - radius, cy - radius, cx + radius, cy + radius)

        trackPaint.color = palette.ringTrack
        trackPaint.strokeWidth = strokeW
        glowPaint.color = if (isLightTheme) 0x18047857 else 0x1E10B981
        glowPaint.strokeWidth = strokeW * 1.45f
        progressPaint.strokeWidth = strokeW
        valuePaint.color = palette.textPrimary

        if (cachedShaderSize != size.toInt() || cachedShaderLight != isLightTheme) {
            cachedShaderSize = size.toInt()
            cachedShaderLight = isLightTheme
            val colors = if (isLightTheme) {
                intArrayOf(
                    0xFF047857.toInt(),
                    0xFF059669.toInt(),
                    0xFF10B981.toInt(),
                    0xFF047857.toInt()
                )
            } else {
                intArrayOf(
                    Color.parseColor("#10B981"),
                    Color.parseColor("#22C58B"),
                    Color.parseColor("#34D399"),
                    Color.parseColor("#10B981")
                )
            }
            progressPaint.shader = SweepGradient(
                cx,
                cy,
                colors,
                floatArrayOf(0f, 0.45f, 0.8f, 1f)
            )
        }

        // Tło pierścienia
        canvas.drawOval(arcRect, trackPaint)

        // Płynnie animowany łuk postępu
        val sweep = displayedFraction.coerceIn(0f, 1f) * 360f
        if (sweep > 0f) {
            canvas.save()
            canvas.rotate(-90f, cx, cy)
            canvas.drawArc(arcRect, 0f, sweep, false, glowPaint)
            canvas.drawArc(arcRect, 0f, sweep, false, progressPaint)
            canvas.restore()
        }

        if (drawCenterPercentText) {
            val pct = (displayedFraction.coerceIn(0f, 1f) * 100f).toInt().coerceIn(0, 100)
            valuePaint.textSize = size * 0.255f
            val mainText = if (!hasSupplements) "0%" else "$pct%"
            canvas.drawText(mainText, cx, cy + size * 0.05f, valuePaint)
        }

        subPaint.textSize = size * 0.098f
        subPaint.color = when {
            !hasSupplements -> palette.textMuted
            total == 0 || completed >= total -> palette.accentEmerald
            else -> palette.textSecondary
        }
        canvas.drawText(subtitle, cx, cy + size * 0.21f, subPaint)
    }
}
