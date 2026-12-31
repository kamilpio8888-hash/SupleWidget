package pl.suplewidget.app

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import kotlin.math.abs

/**
 * Opis pojedynczej kolumny znaków w liczniku odometer (np. dla 45% -> 60%).
 * Czysty model danych testowalny w czystym JUnit.
 */
data class OdometerDigitColumn(
    val prevChar: Char?,
    val nextChar: Char?,
    val changed: Boolean,
    val direction: Int
)

/**
 * Lekki komponent Canvas dla głównego procentu dnia (odometer):
 * każda cyfra przewija się pionowo niezależnie wyłącznie wtedy, gdy faktycznie uległa zmianie,
 * z miękkim przycięciem u góry i dołu oraz krzywą EASE_OUT_EXPO (~340 ms).
 * Zero alokacji obiektów Paint/Path/Rect w onDraw.
 */
class OdometerPercentView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = AppTypography.monoSemiBold(context)
        fontFeatureSettings = "tnum"
        textAlign = Paint.Align.CENTER
        color = AppUiPalette.DARK.textPrimary
    }

    private var currentPercent: Int = 0
    private var hasInitialValue: Boolean = false
    private var baseTextColor: Int = AppUiPalette.DARK.textPrimary
    private var preferredTextSizePx: Float = 0f

    private var animColumns: List<OdometerDigitColumn> = emptyList()
    private var animProgress: Float = 1f
    private var rollAnimator: ValueAnimator? = null

    private val colWidths = FloatArray(5)
    private val singleCharBuf = CharArray(1)

    fun setTextColor(color: Int) {
        if (baseTextColor == color) return
        baseTextColor = color
        drawPaint.color = color
        invalidate()
    }

    fun setPreferredTextSizePx(sizePx: Float) {
        if (abs(preferredTextSizePx - sizePx) < 0.5f) return
        preferredTextSizePx = sizePx
        invalidate()
    }

    fun setPercent(targetPercent: Int, animate: Boolean = true) {
        val clamped = targetPercent.coerceIn(0, 100)
        if (!hasInitialValue) {
            hasInitialValue = true
            currentPercent = clamped
            animColumns = emptyList()
            animProgress = 1f
            contentDescription = "$clamped%"
            invalidate()
            return
        }
        if (clamped == currentPercent && animProgress >= 1f) {
            contentDescription = "$clamped%"
            return
        }

        val previous = currentPercent
        currentPercent = clamped
        contentDescription = "$clamped%"

        rollAnimator?.cancel()
        rollAnimator = null

        val cols = computeDigitTransitions(previous, clamped)
        val anyChanged = cols.any { it.changed }
        if (!animate || !anyChanged || !UiMotionHelper.areAnimationsEnabled(context)) {
            animColumns = emptyList()
            animProgress = 1f
            invalidate()
            return
        }

        animColumns = cols
        animProgress = 0f
        rollAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = UiMotionHelper.ODOMETER_DURATION_MS
            interpolator = UiMotionHelper.EASE_OUT_EXPO
            addUpdateListener { a ->
                animProgress = a.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    animProgress = 1f
                    animColumns = emptyList()
                    if (rollAnimator === animation) rollAnimator = null
                    invalidate()
                }

                override fun onAnimationCancel(animation: Animator) {
                    if (rollAnimator === animation) rollAnimator = null
                }
            })
            start()
        }
    }

    override fun onDetachedFromWindow() {
        rollAnimator?.cancel()
        rollAnimator = null
        animColumns = emptyList()
        animProgress = 1f
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val fontScale = resources.configuration.fontScale.coerceIn(0.9f, 1.35f)
        val targetSize = if (preferredTextSizePx > 0f) {
            preferredTextSizePx * (1f + (fontScale - 1f) * 0.45f)
        } else {
            h * 0.68f
        }
        drawPaint.textSize = targetSize

        val activeCols = animColumns
        val isAnimating = activeCols.isNotEmpty() && animProgress < 1f

        val maxW = w * 0.94f
        if (!isAnimating) {
            val text = "$currentPercent%"
            val measured = drawPaint.measureText(text)
            if (measured > maxW && measured > 0f) {
                drawPaint.textSize = targetSize * (maxW / measured)
            }
            val fm = drawPaint.fontMetrics
            val baseline = h * 0.5f - (fm.ascent + fm.descent) * 0.5f
            drawPaint.color = baseTextColor
            drawPaint.alpha = (baseTextColor ushr 24) and 0xFF
            canvas.drawText(text, w * 0.5f, baseline, drawPaint)
            return
        }

        // Oblicz szerokość kolumn bez alokacji
        val count = activeCols.size.coerceAtMost(colWidths.size)
        var totalWidth = 0f
        for (i in 0 until count) {
            val col = activeCols[i]
            val prevW = col.prevChar?.let { measureSingleChar(it) } ?: 0f
            val nextW = col.nextChar?.let { measureSingleChar(it) } ?: 0f
            val cw = prevW + (nextW - prevW) * animProgress
            colWidths[i] = cw
            totalWidth += cw
        }
        if (totalWidth > maxW && totalWidth > 0f) {
            val scale = maxW / totalWidth
            drawPaint.textSize = drawPaint.textSize * scale
            totalWidth = 0f
            for (i in 0 until count) {
                val col = activeCols[i]
                val prevW = col.prevChar?.let { measureSingleChar(it) } ?: 0f
                val nextW = col.nextChar?.let { measureSingleChar(it) } ?: 0f
                val cw = prevW + (nextW - prevW) * animProgress
                colWidths[i] = cw
                totalWidth += cw
            }
        }

        val fm = drawPaint.fontMetrics
        val lineHeight = (fm.descent - fm.ascent).coerceAtLeast(1f)
        val baseline = h * 0.5f - (fm.ascent + fm.descent) * 0.5f
        val clipTop = (baseline + fm.ascent - lineHeight * 0.08f).coerceAtLeast(0f)
        val clipBottom = (baseline + fm.descent + lineHeight * 0.08f).coerceAtMost(h)
        val travel = lineHeight * 0.96f
        val baseAlpha = ((baseTextColor ushr 24) and 0xFF).coerceAtLeast(1)

        canvas.save()
        canvas.clipRect(0f, clipTop, w, clipBottom)
        drawPaint.color = baseTextColor

        var cursorX = (w - totalWidth) * 0.5f
        for (i in 0 until count) {
            val col = activeCols[i]
            val cw = colWidths[i]
            val cx = cursorX + cw * 0.5f
            if (!col.changed) {
                val ch = col.nextChar ?: col.prevChar
                if (ch != null) {
                    drawPaint.alpha = baseAlpha
                    singleCharBuf[0] = ch
                    canvas.drawText(singleCharBuf, 0, 1, cx, baseline, drawPaint)
                }
            } else {
                val dir = if (col.direction >= 0) 1f else -1f
                // Wychodząca cyfra (przewija się w górę przy wzroście i miękko zanika)
                col.prevChar?.let { prev ->
                    val outOffset = -dir * travel * animProgress
                    val outAlpha = ((1f - animProgress).coerceIn(0f, 1f) * baseAlpha).toInt()
                    if (outAlpha > 4) {
                        drawPaint.alpha = outAlpha
                        singleCharBuf[0] = prev
                        canvas.drawText(singleCharBuf, 0, 1, cx, baseline + outOffset, drawPaint)
                    }
                }
                // Wchodząca cyfra (wjeżdża od dołu przy wzroście i wyostrza się)
                col.nextChar?.let { next ->
                    val inOffset = dir * travel * (1f - animProgress)
                    val inAlpha = (animProgress.coerceIn(0f, 1f) * baseAlpha).toInt()
                    if (inAlpha > 4) {
                        drawPaint.alpha = inAlpha
                        singleCharBuf[0] = next
                        canvas.drawText(singleCharBuf, 0, 1, cx, baseline + inOffset, drawPaint)
                    }
                }
            }
            cursorX += cw
        }
        canvas.restore()
    }

    private fun measureSingleChar(ch: Char): Float {
        singleCharBuf[0] = ch
        return drawPaint.measureText(singleCharBuf, 0, 1)
    }

    companion object {
        /**
         * Wyznacza listę kolumn znaków do animacji odometer przy zmianie procentu (wyrównanie do jedności).
         * Tylko kolumny, w których cyfra faktycznie się zmieniła, mają changed = true.
         */
        fun computeDigitTransitions(previousPercent: Int, targetPercent: Int): List<OdometerDigitColumn> {
            val prevStr = previousPercent.coerceIn(0, 100).toString()
            val nextStr = targetPercent.coerceIn(0, 100).toString()
            val direction = when {
                targetPercent > previousPercent -> 1
                targetPercent < previousPercent -> -1
                else -> 0
            }
            val maxDigits = maxOf(prevStr.length, nextStr.length)
            val result = ArrayList<OdometerDigitColumn>(maxDigits + 1)
            for (i in 0 until maxDigits) {
                val pIdx = i - (maxDigits - prevStr.length)
                val nIdx = i - (maxDigits - nextStr.length)
                val pChar = if (pIdx >= 0) prevStr[pIdx] else null
                val nChar = if (nIdx >= 0) nextStr[nIdx] else null
                result.add(
                    OdometerDigitColumn(
                        prevChar = pChar,
                        nextChar = nChar,
                        changed = pChar != nChar,
                        direction = direction
                    )
                )
            }
            result.add(
                OdometerDigitColumn(
                    prevChar = '%',
                    nextChar = '%',
                    changed = false,
                    direction = 0
                )
            )
            return result
        }
    }
}
