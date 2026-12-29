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

class MiniPercentRingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var percent: Int = 0
    private var subLabel: String = ""

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#21344D")
        strokeCap = Paint.Cap.ROUND
    }

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#3310B981")
        strokeCap = Paint.Cap.ROUND
    }

    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F8FAFC")
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#94A3B8")
        textAlign = Paint.Align.CENTER
    }

    private val arcRect = RectF()
    private var cachedSize = -1
    private var cachedLight = false

    fun setPercent(pct: Int, subtitle: String = "") {
        percent = pct.coerceIn(0, 100)
        subLabel = subtitle
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = minOf(width, height).toFloat()
        if (size <= 0f) return

        val palette = AppUiPalette.current
        val isLight = palette.isLight
        val strokeW = size * 0.115f
        val pad = strokeW * 1.15f
        val cx = width / 2f
        val cy = height / 2f
        val radius = (size / 2f) - pad
        arcRect.set(cx - radius, cy - radius, cx + radius, cy + radius)

        trackPaint.color = if (isLight) palette.ringTrack else Color.parseColor("#21344D")
        trackPaint.strokeWidth = strokeW
        glowPaint.color = if (isLight) 0x24059669 else Color.parseColor("#3310B981")
        glowPaint.strokeWidth = strokeW * 1.75f
        progressPaint.strokeWidth = strokeW
        valuePaint.color = palette.textPrimary
        subPaint.color = palette.textSecondary

        if (cachedSize != size.toInt() || cachedLight != isLight) {
            cachedSize = size.toInt()
            cachedLight = isLight
            val colors = if (isLight) {
                intArrayOf(
                    0xFF059669.toInt(),
                    0xFF0284C7.toInt(),
                    0xFF047857.toInt(),
                    0xFF059669.toInt()
                )
            } else {
                intArrayOf(
                    Color.parseColor("#34D399"),
                    Color.parseColor("#22D3EE"),
                    Color.parseColor("#10B981"),
                    Color.parseColor("#34D399")
                )
            }
            progressPaint.shader = SweepGradient(
                cx,
                cy,
                colors,
                floatArrayOf(0f, 0.5f, 0.85f, 1f)
            )
        }

        canvas.drawOval(arcRect, trackPaint)

        val sweep = (percent / 100f) * 360f
        if (sweep > 0f) {
            canvas.save()
            canvas.rotate(-90f, cx, cy)
            canvas.drawArc(arcRect, 0f, sweep, false, glowPaint)
            canvas.drawArc(arcRect, 0f, sweep, false, progressPaint)
            canvas.restore()
        }

        if (subLabel.isBlank()) {
            valuePaint.textSize = size * 0.24f
            val fm = valuePaint.fontMetrics
            val baseline = cy - (fm.ascent + fm.descent) / 2f
            canvas.drawText("$percent%", cx, baseline, valuePaint)
        } else {
            valuePaint.textSize = size * 0.23f
            subPaint.textSize = size * 0.11f
            canvas.drawText("$percent%", cx, cy + size * 0.03f, valuePaint)
            canvas.drawText(subLabel, cx, cy + size * 0.21f, subPaint)
        }
    }
}
