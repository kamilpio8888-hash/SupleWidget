package pl.suplewidget.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View

class DailyProgressRingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var completed = 0
    private var total = 2
    private var subtitle = "Zostały 2 dawki"

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#243347")
        strokeCap = Paint.Cap.ROUND
    }

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#3322D3EE")
        strokeCap = Paint.Cap.ROUND
    }

    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val labelTopPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#94A3B8")
        textAlign = Paint.Align.CENTER
    }

    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F8FAFC")
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#67E8F9")
        textAlign = Paint.Align.CENTER
    }

    private val arcRect = RectF()
    private var cachedShaderSize = -1

    fun setProgressData(completedDoses: Int, totalDoses: Int, subtitleText: String) {
        completed = completedDoses.coerceAtLeast(0)
        total = totalDoses.coerceAtLeast(0)
        subtitle = subtitleText
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = minOf(width, height).toFloat()
        if (size <= 0f) return

        val strokeW = size * 0.095f
        val pad = strokeW * 1.15f
        val cx = width / 2f
        val cy = height / 2f
        val radius = (size / 2f) - pad

        arcRect.set(cx - radius, cy - radius, cx + radius, cy + radius)

        trackPaint.strokeWidth = strokeW
        glowPaint.strokeWidth = strokeW * 1.75f
        progressPaint.strokeWidth = strokeW

        if (cachedShaderSize != size.toInt()) {
            cachedShaderSize = size.toInt()
            progressPaint.shader = SweepGradient(
                cx,
                cy,
                intArrayOf(
                    Color.parseColor("#34D399"),
                    Color.parseColor("#22D3EE"),
                    Color.parseColor("#38BDF8"),
                    Color.parseColor("#34D399")
                ),
                floatArrayOf(0f, 0.45f, 0.8f, 1f)
            )
        }

        // Tlo pierscienia
        canvas.drawOval(arcRect, trackPaint)

        // Postep
        val fraction = if (total == 0) 1f else (completed.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        val sweep = fraction * 360f
        if (sweep > 0f) {
            canvas.save()
            canvas.rotate(-90f, cx, cy)
            canvas.drawArc(arcRect, 0f, sweep, false, glowPaint)
            canvas.drawArc(arcRect, 0f, sweep, false, progressPaint)
            canvas.restore()
        }

        // Tekst w srodku
        labelTopPaint.textSize = size * 0.105f
        valuePaint.textSize = size * 0.22f
        subPaint.textSize = size * 0.088f

        canvas.drawText("Dziś:", cx, cy - size * 0.14f, labelTopPaint)
        val mainText = if (total == 0) "✓" else "$completed/$total"
        canvas.drawText(mainText, cx, cy + size * 0.08f, valuePaint)

        subPaint.color = if (total == 0 || completed >= total) {
            Color.parseColor("#34D399")
        } else {
            Color.parseColor("#94A3B8")
        }
        canvas.drawText(subtitle, cx, cy + size * 0.23f, subPaint)
    }
}
