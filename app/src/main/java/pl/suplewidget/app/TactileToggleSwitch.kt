package pl.suplewidget.app

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Checkable

/**
 * Własny, lekki przełącznik pigułkowy „O / |”:
 * - stan WYŁ.: stonowany szary tor, białe/jasne kółko po lewej z cienkim symbolem „O” w środku,
 * - stan WŁ.: szmaragdowy tor z AppUiPalette, kółko sprężyście przesuwa się w prawo (EASE_SPRING_SOFT, ~220 ms)
 *   z cienkim pionowym symbolem „|” w środku.
 * Pełna obsługa TalkBack (Checkable + Switch), motywów Jasny/Ciemny i AppHaptics.
 * Zero alokacji w onDraw.
 */
class TactileToggleSwitch @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), Checkable {

    private var checked: Boolean = false
    private var thumbProgress: Float = 0f
    private var slideAnimator: ValueAnimator? = null

    private var onCheckedChangedListener: ((TactileToggleSwitch, Boolean) -> Unit)? = null
    var playHapticOnToggle: Boolean = true

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val trackStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val thumbShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val thumbStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val symbolPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val trackRect = RectF()
    private val symbolRect = RectF()

    init {
        isClickable = true
        isFocusable = true
        setOnClickListener {
            if (!isEnabled) return@setOnClickListener
            toggleFromUser()
        }
    }

    fun setOnCheckedChangeListener(listener: ((TactileToggleSwitch, Boolean) -> Unit)?) {
        onCheckedChangedListener = listener
    }

    fun refreshTheme() {
        invalidate()
    }

    override fun isChecked(): Boolean = checked

    override fun setChecked(value: Boolean) {
        setChecked(value, animate = isAttachedToWindow, notifyListener = true)
    }

    fun setChecked(value: Boolean, animate: Boolean, notifyListener: Boolean = true) {
        val target = if (value) 1f else 0f
        if (checked == value) {
            if (slideAnimator == null && thumbProgress != target) {
                thumbProgress = target
                invalidate()
            }
            return
        }
        checked = value
        sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_CLICKED)
        animateThumbTo(target, animate)
        if (notifyListener) {
            onCheckedChangedListener?.invoke(this, checked)
        }
    }

    override fun toggle() {
        toggleFromUser()
    }

    fun toggleFromUser() {
        val next = !checked
        if (playHapticOnToggle) {
            AppHaptics.perform(this, HapticEvent.SUBTLE_TICK)
        }
        setChecked(next, animate = true, notifyListener = true)
    }

    private fun animateThumbTo(target: Float, animate: Boolean) {
        slideAnimator?.cancel()
        slideAnimator = null
        if (!animate || !UiMotionHelper.areAnimationsEnabled(context)) {
            thumbProgress = target
            invalidate()
            return
        }
        val start = thumbProgress
        slideAnimator = ValueAnimator.ofFloat(start, target).apply {
            duration = UiMotionHelper.TOGGLE_SPRING_DURATION_MS
            interpolator = UiMotionHelper.EASE_SPRING_SOFT
            addUpdateListener { anim ->
                thumbProgress = anim.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    thumbProgress = target
                    if (slideAnimator === animation) slideAnimator = null
                    invalidate()
                }

                override fun onAnimationCancel(animation: Animator) {
                    if (slideAnimator === animation) slideAnimator = null
                }
            })
            start()
        }
    }

    override fun onDetachedFromWindow() {
        slideAnimator?.cancel()
        slideAnimator = null
        thumbProgress = if (checked) 1f else 0f
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val d = resources.displayMetrics.density
        val desiredW = (52f * d).toInt()
        val desiredH = (32f * d).toInt()
        val w = resolveSize(desiredW, widthMeasureSpec)
        val h = resolveSize(desiredH, heightMeasureSpec)
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val d = resources.displayMetrics.density
        val p = AppUiPalette.current
        val trackW = minOf(width.toFloat(), 52f * d)
        val trackH = minOf(height.toFloat(), 30f * d)
        if (trackW <= 0f || trackH <= 0f) return

        val left = (width - trackW) * 0.5f
        val top = (height - trackH) * 0.5f
        val corner = trackH * 0.5f

        val colorProgress = thumbProgress.coerceIn(0f, 1f)
        val offTrackColor = if (p.isLight) 0xFFCBD5E1.toInt() else 0xFF334155.toInt()
        val onTrackColor = p.switchTrackOn
        trackPaint.color = UiMotionHelper.blendArgb(offTrackColor, onTrackColor, colorProgress)

        val strokeW = 1f * d
        trackRect.set(
            left + strokeW * 0.5f,
            top + strokeW * 0.5f,
            left + trackW - strokeW * 0.5f,
            top + trackH - strokeW * 0.5f
        )
        canvas.drawRoundRect(trackRect, corner, corner, trackPaint)

        // Subtelna ramka toru poprawiająca definicję na jasnym i ciemnym tle
        val offStroke = if (p.isLight) 0xFF94A3B8.toInt() else 0x38CBD5E1.toInt()
        val onStroke = if (p.isLight) 0xFF047857.toInt() else 0x666EE7B7.toInt()
        trackStrokePaint.strokeWidth = strokeW
        trackStrokePaint.color = UiMotionHelper.blendArgb(offStroke, onStroke, colorProgress)
        canvas.drawRoundRect(trackRect, corner, corner, trackStrokePaint)

        // Kółko (thumb) przesuwające się płynnie ze sprężystym minimalnym overshootem
        val inset = 3f * d
        val thumbRadius = (trackH * 0.5f) - inset
        val minCx = left + inset + thumbRadius
        val maxCx = left + trackW - inset - thumbRadius
        val travel = maxCx - minCx
        val rawCx = minCx + travel * thumbProgress
        val clampedCx = rawCx.coerceIn(left + 1.5f * d + thumbRadius, left + trackW - 1.5f * d - thumbRadius)
        val cy = top + trackH * 0.5f

        // Delikatny cień pod kółkiem
        thumbShadowPaint.color = if (p.isLight) 0x220F172A.toInt() else 0x40000000.toInt()
        canvas.drawCircle(clampedCx, cy + 1f * d, thumbRadius, thumbShadowPaint)

        // Jasne/białe kółko
        val thumbColor = if (p.isLight) 0xFFFFFFFF.toInt() else UiMotionHelper.blendArgb(0xFFE2E8F0.toInt(), 0xFFFFFFFF.toInt(), colorProgress)
        thumbPaint.color = thumbColor
        canvas.drawCircle(clampedCx, cy, thumbRadius, thumbPaint)

        if (p.isLight) {
            thumbStrokePaint.strokeWidth = 0.75f * d
            thumbStrokePaint.color = 0x1F0F172A.toInt()
            canvas.drawCircle(clampedCx, cy, thumbRadius - 0.35f * d, thumbStrokePaint)
        }

        // Morfujący symbol „O” (WYŁ.) <-> „|” (WŁ.) wewnątrz kółka
        val symbolHalfH = thumbRadius * 0.42f
        val symbolHalfW = symbolHalfH * (1f - colorProgress)
        val offSymColor = if (p.isLight) 0xFF64748B.toInt() else 0xFF475569.toInt()
        val onSymColor = if (p.isLight) p.accentEmerald else 0xFF059669.toInt()
        symbolPaint.color = UiMotionHelper.blendArgb(offSymColor, onSymColor, colorProgress)
        symbolPaint.strokeWidth = (1.65f + 0.25f * colorProgress) * d

        if (symbolHalfW <= 0.4f * d) {
            canvas.drawLine(
                clampedCx,
                cy - symbolHalfH,
                clampedCx,
                cy + symbolHalfH,
                symbolPaint
            )
        } else {
            symbolRect.set(
                clampedCx - symbolHalfW,
                cy - symbolHalfH,
                clampedCx + symbolHalfW,
                cy + symbolHalfH
            )
            canvas.drawRoundRect(symbolRect, symbolHalfW, symbolHalfW, symbolPaint)
        }
    }

    override fun getAccessibilityClassName(): CharSequence = "android.widget.Switch"

    override fun onInitializeAccessibilityEvent(event: AccessibilityEvent) {
        super.onInitializeAccessibilityEvent(event)
        event.isChecked = checked
        event.className = "android.widget.Switch"
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.isCheckable = true
        @Suppress("DEPRECATION")
        info.isChecked = checked
        info.className = "android.widget.Switch"
    }
}
