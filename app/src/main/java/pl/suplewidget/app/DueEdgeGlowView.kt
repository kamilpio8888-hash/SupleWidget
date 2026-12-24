package pl.suplewidget.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.cos

/**
 * Spokojny, plynny promien swietlny (5.2 s) z lekkim miganiem / oddychaniem ramki i wnetrza (60/120 FPS).
 * Nie przechwytuje dotyku (tylko warstwa wizualna).
 */
class DueEdgeGlowView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var cornerRadiusDp: Float = 20f
        set(value) {
            field = value
            invalidate()
        }

    private var phase: Float = 0f
    private var shader: SweepGradient? = null
    private val shaderMatrix = Matrix()
    private val rect = RectF()

    private val interiorTintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#FBBF24")
    }

    private val baseBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#38BDF8")
    }

    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val animator: ValueAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 5200L
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.RESTART
        interpolator = LinearInterpolator()
        addUpdateListener {
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    init {
        isClickable = false
        isFocusable = false
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        val cx = w / 2f
        val cy = h / 2f
        val haloShader = SweepGradient(
            cx,
            cy,
            intArrayOf(
                Color.parseColor("#0022D3EE"),
                Color.parseColor("#AA22D3EE"),
                Color.parseColor("#FFE0F2FE"),
                Color.parseColor("#0022D3EE"),
                Color.parseColor("#00FBBF24"),
                Color.parseColor("#AAFBBF24"),
                Color.parseColor("#FFFEF3C7"),
                Color.parseColor("#00FBBF24")
            ),
            floatArrayOf(0.0f, 0.14f, 0.23f, 0.30f, 0.50f, 0.64f, 0.73f, 0.80f)
        )
        shader = haloShader
        haloPaint.shader = haloShader
        corePaint.shader = haloShader
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (visibility == VISIBLE && !animator.isRunning) {
            animator.start()
        }
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE && isAttachedToWindow) {
            if (!animator.isRunning) animator.start()
        } else {
            animator.cancel()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val d = resources.displayMetrics.density
        val strokeHalo = 4.4f * d
        val strokeCore = 2.0f * d
        val inset = strokeHalo * 0.52f
        val r = cornerRadiusDp * d

        // 2 spokojne cykle migania / oddychania na 1 pelny obieg promienia (co 2.6 s)
        val breath = (0.5f - 0.5f * cos(phase * 4.0 * PI).toFloat()).coerceIn(0f, 1f)

        rect.set(inset, inset, w - inset, h - inset)

        // Delikatne migajace rozswietlenie wnetrza kafelka
        interiorTintPaint.alpha = ((0.02f + 0.10f * breath) * 255f).toInt().coerceIn(0, 255)
        canvas.drawRoundRect(rect, r, r, interiorTintPaint)

        // Oddychajaca ramka wokol calego kafelka
        baseBorderPaint.strokeWidth = (1.6f + 0.8f * breath) * d
        baseBorderPaint.alpha = ((0.18f + 0.60f * breath) * 255f).toInt().coerceIn(0, 255)
        canvas.drawRoundRect(rect, r, r, baseBorderPaint)

        val s = shader ?: return
        shaderMatrix.reset()
        shaderMatrix.setRotate(phase * 360f, w / 2f, h / 2f)
        s.setLocalMatrix(shaderMatrix)

        haloPaint.strokeWidth = strokeHalo
        haloPaint.alpha = ((0.38f + 0.44f * breath) * 255f).toInt().coerceIn(0, 255)
        canvas.drawRoundRect(rect, r, r, haloPaint)

        corePaint.strokeWidth = strokeCore
        corePaint.alpha = 250
        canvas.drawRoundRect(rect, r, r, corePaint)
    }
}
