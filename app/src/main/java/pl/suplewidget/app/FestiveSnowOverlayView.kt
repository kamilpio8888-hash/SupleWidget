package pl.suplewidget.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Lekka warstwa 60 FPS rysujaca plynnie padajacy snieg (WINTER / CHRISTMAS), delikatne migoczace
 * zlote mikro-iskierki (NEW_YEAR) oraz konfetti po osiagnieciu 100% dziennego celu.
 * Nie przechwytuje dotyku (pelna przepuszczalnosc gestow).
 */
class FestiveSnowOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    enum class OverlayStyle {
        WINTER_SNOW,
        CHRISTMAS_LIGHTS,
        NEW_YEAR_SPARKLES
    }

    private data class SnowFlake(
        var x: Float,
        var y: Float,
        var radius: Float,
        var speedY: Float,
        var swayAmp: Float,
        var swayPhase: Float,
        var swaySpeed: Float,
        var alpha: Int,
        var isGoldSparkle: Boolean,
        var twinklePhase: Float = 0f,
        var twinkleSpeed: Float = 0f,
        var isTealAccent: Boolean = false
    )

    private data class ConfettiPiece(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var size: Float,
        var rotation: Float,
        var rotSpeed: Float,
        var color: Int,
        var isStar: Boolean,
        var life: Float
    )

    private val snowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val confettiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val starPath = Path()

    private val flakes = mutableListOf<SnowFlake>()
    private val confetti = mutableListOf<ConfettiPiece>()

    private var snowEnabled = false
    private var paused = false
    private var lightBackground = false
    private var overlayStyle: OverlayStyle = OverlayStyle.WINTER_SNOW
    private var lastFrameMs = 0L

    init {
        isClickable = false
        isFocusable = false
    }

    fun setLightBackgroundMode(isLight: Boolean) {
        lightBackground = isLight
    }

    /**
     * Natychmiast zatrzymuje warstwę sezonową, czyści wszystkie listy cząsteczek i unieważnia widok,
     * aby przy zmianie motywu nigdy nie dochodziło do chwilowego nałożenia dwóch efektów.
     */
    fun stopAndClearImmediately() {
        snowEnabled = false
        flakes.clear()
        confetti.clear()
        lastFrameMs = 0L
        visibility = GONE
        invalidate()
    }

    fun configureFestiveMode(enabled: Boolean, style: OverlayStyle) {
        val styleChanged = overlayStyle != style
        val changed = (snowEnabled != enabled) || styleChanged
        snowEnabled = enabled
        overlayStyle = style
        if (!snowEnabled) {
            flakes.clear()
            if (styleChanged) {
                confetti.clear()
            }
            if (confetti.isEmpty()) {
                lastFrameMs = 0L
                visibility = GONE
                invalidate()
                return
            }
        }
        visibility = VISIBLE
        if (snowEnabled && (flakes.isEmpty() || changed) && width > 0 && height > 0) {
            seedFlakes(width, height)
        }
        if (changed && !paused) {
            lastFrameMs = 0L
            postInvalidateOnAnimation()
        }
    }

    fun setPaused(isPaused: Boolean) {
        if (paused == isPaused) return
        paused = isPaused
        if (!paused && (snowEnabled || confetti.isNotEmpty()) && visibility == VISIBLE) {
            lastFrameMs = 0L
            postInvalidateOnAnimation()
        }
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility != VISIBLE) {
            lastFrameMs = 0L
        } else if (!paused && (snowEnabled || confetti.isNotEmpty()) && this.visibility == VISIBLE) {
            lastFrameMs = 0L
            postInvalidateOnAnimation()
        }
    }

    fun triggerCelebrationBurst() {
        val w = if (width > 0) width else resources.displayMetrics.widthPixels
        val d = resources.displayMetrics.density
        val palette = if (lightBackground) {
            intArrayOf(
                0xFF059669.toInt(),
                0xFF0284C7.toInt(),
                0xFFD97706.toInt(),
                0xFF0D9488.toInt(),
                0xFF6D28D9.toInt()
            )
        } else {
            when (overlayStyle) {
                OverlayStyle.CHRISTMAS_LIGHTS -> intArrayOf(
                    Color.parseColor("#FCD34D"),
                    Color.parseColor("#F59E0B"),
                    Color.parseColor("#EF4444"),
                    Color.parseColor("#F8FAFC"),
                    Color.parseColor("#34D399")
                )
                OverlayStyle.NEW_YEAR_SPARKLES -> intArrayOf(
                    Color.parseColor("#FDE68A"),
                    Color.parseColor("#F5D07A"),
                    Color.parseColor("#D4AF37"),
                    Color.parseColor("#2DD4BF"),
                    Color.parseColor("#FFFBEB")
                )
                OverlayStyle.WINTER_SNOW -> intArrayOf(
                    Color.parseColor("#2DD4BF"),
                    Color.parseColor("#34D399"),
                    Color.parseColor("#7DD3FC"),
                    Color.parseColor("#38BDF8"),
                    Color.parseColor("#E2E8F0")
                )
            }
        }

        val useStars = overlayStyle == OverlayStyle.CHRISTMAS_LIGHTS || overlayStyle == OverlayStyle.NEW_YEAR_SPARKLES
        confetti.clear()
        repeat(42) {
            val angleSpread = (Random.nextFloat() - 0.5f) * 2.2f
            confetti.add(
                ConfettiPiece(
                    x = Random.nextFloat() * w,
                    y = -Random.nextFloat() * 90f * d,
                    vx = angleSpread * 55f * d,
                    vy = (130f + Random.nextFloat() * 190f) * d,
                    size = (4.5f + Random.nextFloat() * 5.0f) * d,
                    rotation = Random.nextFloat() * 360f,
                    rotSpeed = (Random.nextFloat() - 0.5f) * 260f,
                    color = palette[Random.nextInt(palette.size)],
                    isStar = useStars && Random.nextFloat() < 0.65f,
                    life = 1f
                )
            )
        }
        visibility = VISIBLE
        lastFrameMs = 0L
        postInvalidateOnAnimation()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0 && snowEnabled) {
            seedFlakes(w, h)
        }
    }

    private fun seedFlakes(w: Int, h: Int) {
        val d = resources.displayMetrics.density
        flakes.clear()
        when (overlayStyle) {
            OverlayStyle.CHRISTMAS_LIGHTS -> {
                val count = 34
                repeat(count) {
                    val isGold = Random.nextFloat() < 0.35f
                    flakes.add(
                        SnowFlake(
                            x = Random.nextFloat() * w,
                            y = Random.nextFloat() * h,
                            radius = (1.3f + Random.nextFloat() * 2.6f) * d,
                            speedY = (20f + Random.nextFloat() * 36f) * d,
                            swayAmp = (8f + Random.nextFloat() * 16f) * d,
                            swayPhase = Random.nextFloat() * 6.28f,
                            swaySpeed = 0.7f + Random.nextFloat() * 1.1f,
                            alpha = 85 + Random.nextInt(135),
                            isGoldSparkle = isGold
                        )
                    )
                }
            }
            OverlayStyle.NEW_YEAR_SPARKLES -> {
                // Powolne, delikatne, lekko migoczace zlote mikro-iskierki (z odrobina turkusu)
                val count = 28
                repeat(count) {
                    val isTeal = Random.nextFloat() < 0.18f
                    flakes.add(
                        SnowFlake(
                            x = Random.nextFloat() * w,
                            y = Random.nextFloat() * h,
                            radius = (0.85f + Random.nextFloat() * 1.55f) * d,
                            // Delikatny powolny dryf w gore (jak unoszace sie mikro-iskierki szampana)
                            speedY = -(5.5f + Random.nextFloat() * 9.5f) * d,
                            swayAmp = (4f + Random.nextFloat() * 9f) * d,
                            swayPhase = Random.nextFloat() * 6.28f,
                            swaySpeed = 0.35f + Random.nextFloat() * 0.55f,
                            alpha = 46 + Random.nextInt(76),
                            isGoldSparkle = true,
                            twinklePhase = Random.nextFloat() * 6.28f,
                            twinkleSpeed = 1.1f + Random.nextFloat() * 1.8f,
                            isTealAccent = isTeal
                        )
                    )
                }
            }
            OverlayStyle.WINTER_SNOW -> {
                // Tryb WINTER: mniejsze, stonowane platki z miekkim efektem bokeh, bez zlotych gwiazdek
                val count = 28
                repeat(count) {
                    flakes.add(
                        SnowFlake(
                            x = Random.nextFloat() * w,
                            y = Random.nextFloat() * h,
                            radius = (0.85f + Random.nextFloat() * 1.85f) * d,
                            speedY = (14f + Random.nextFloat() * 22f) * d,
                            swayAmp = (6f + Random.nextFloat() * 12f) * d,
                            swayPhase = Random.nextFloat() * 6.28f,
                            swaySpeed = 0.5f + Random.nextFloat() * 0.85f,
                            alpha = 40 + Random.nextInt(68),
                            isGoldSparkle = false
                        )
                    )
                }
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!snowEnabled && confetti.isEmpty()) {
            visibility = GONE
            return
        }

        val now = System.currentTimeMillis()
        val dtSec = if (lastFrameMs == 0L) 0.016f else ((now - lastFrameMs) / 1000f).coerceIn(0.005f, 0.05f)
        lastFrameMs = now

        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        // 1. Delikatne tlo sezonowe (snieg bokeh w WINTER, iskierki w NEW_YEAR, gwiazdki w CHRISTMAS)
        if (snowEnabled) {
            if (flakes.isEmpty()) seedFlakes(width, height)
            val d = resources.displayMetrics.density
            flakes.forEach { f ->
                f.y += f.speedY * dtSec
                f.swayPhase += f.swaySpeed * dtSec
                val drawX = f.x + sin(f.swayPhase.toDouble()).toFloat() * f.swayAmp
                if (f.speedY >= 0f && f.y > h + 12f * d) {
                    f.y = -8f * d
                    f.x = Random.nextFloat() * w
                } else if (f.speedY < 0f && f.y < -12f * d) {
                    f.y = h + 8f * d
                    f.x = Random.nextFloat() * w
                }
                when (overlayStyle) {
                    OverlayStyle.CHRISTMAS_LIGHTS -> {
                        if (f.isGoldSparkle) {
                            snowPaint.color = Color.argb((f.alpha * 0.85f).toInt(), 253, 224, 71)
                            drawStar(canvas, drawX, f.y, f.radius * 1.35f, snowPaint)
                        } else {
                            snowPaint.color = Color.argb(f.alpha, 232, 245, 255)
                            canvas.drawCircle(drawX, f.y, f.radius, snowPaint)
                        }
                    }
                    OverlayStyle.NEW_YEAR_SPARKLES -> {
                        f.twinklePhase += f.twinkleSpeed * dtSec
                        val twinkle = 0.35f + 0.65f * (0.5f + 0.5f * sin(f.twinklePhase.toDouble()).toFloat())
                        val effAlpha = (f.alpha * twinkle).toInt().coerceIn(8, 165)
                        val rCol = if (f.isTealAccent) 45 else 245
                        val gCol = if (f.isTealAccent) 212 else 208
                        val bCol = if (f.isTealAccent) 191 else 122
                        // Miekka poswiata + drobny jasny rdzen iskierki
                        snowPaint.color = Color.argb((effAlpha * 0.22f).toInt(), rCol, gCol, bCol)
                        canvas.drawCircle(drawX, f.y, f.radius * 2.15f, snowPaint)
                        snowPaint.color = Color.argb((effAlpha * 0.58f).toInt(), rCol, gCol, bCol)
                        canvas.drawCircle(drawX, f.y, f.radius * 1.15f, snowPaint)
                        snowPaint.color = Color.argb(effAlpha, 255, 250, 232)
                        canvas.drawCircle(drawX, f.y, f.radius * 0.55f, snowPaint)
                    }
                    OverlayStyle.WINTER_SNOW -> {
                        // Miekki wielowarstwowy bokeh sniegu dla trybu WINTER
                        snowPaint.color = Color.argb((f.alpha * 0.20f).toInt(), 205, 236, 250)
                        canvas.drawCircle(drawX, f.y, f.radius * 1.95f, snowPaint)
                        snowPaint.color = Color.argb((f.alpha * 0.45f).toInt(), 224, 244, 255)
                        canvas.drawCircle(drawX, f.y, f.radius * 1.25f, snowPaint)
                        snowPaint.color = Color.argb((f.alpha * 0.85f).toInt(), 238, 248, 255)
                        canvas.drawCircle(drawX, f.y, f.radius * 0.72f, snowPaint)
                    }
                }
            }
        }

        // 2. Konfetti po zaliczeniu 100% dnia
        if (confetti.isNotEmpty()) {
            val d = resources.displayMetrics.density
            val iter = confetti.iterator()
            while (iter.hasNext()) {
                val c = iter.next()
                c.x += c.vx * dtSec
                c.y += c.vy * dtSec
                c.vy += 155f * d * dtSec
                c.rotation += c.rotSpeed * dtSec
                c.life -= 0.27f * dtSec
                if (c.life <= 0f || c.y > h + 30f * d) {
                    iter.remove()
                    continue
                }
                val a = (c.life.coerceIn(0f, 1f) * 255f).toInt()
                confettiPaint.color = Color.argb(a, Color.red(c.color), Color.green(c.color), Color.blue(c.color))
                canvas.save()
                canvas.translate(c.x, c.y)
                canvas.rotate(c.rotation)
                if (c.isStar) {
                    drawStar(canvas, 0f, 0f, c.size, confettiPaint)
                } else {
                    canvas.drawCircle(0f, 0f, c.size * 0.6f, confettiPaint)
                }
                canvas.restore()
            }
        }

        if (!paused && (snowEnabled || confetti.isNotEmpty())) {
            postInvalidateOnAnimation()
        }
    }

    private fun drawStar(canvas: Canvas, cx: Float, cy: Float, radius: Float, paint: Paint) {
        starPath.reset()
        val inner = radius * 0.45f
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) radius else inner
            val angle = Math.toRadians((i * 36 - 90).toDouble())
            val px = cx + (r * cos(angle)).toFloat()
            val py = cy + (r * sin(angle)).toFloat()
            if (i == 0) starPath.moveTo(px, py) else starPath.lineTo(px, py)
        }
        starPath.close()
        canvas.drawPath(starPath, paint)
    }

    data class SeasonalOverlayState(
        val showNewYearFireworks: Boolean,
        val showSnowOverlay: Boolean,
        val snowStyle: OverlayStyle
    )

    companion object {
        /**
         * Czysta funkcja wyznaczająca dokładnie JEDNĄ aktywną warstwę efektu sezonowego
         * (nigdy jednocześnie fajerwerki i śnieg/gwiazdki).
         */
        fun resolveOverlayState(
            theme: AppThemeMode,
            animationsEnabled: Boolean
        ): SeasonalOverlayState {
            if (!animationsEnabled) {
                return SeasonalOverlayState(
                    showNewYearFireworks = false,
                    showSnowOverlay = false,
                    snowStyle = OverlayStyle.WINTER_SNOW
                )
            }
            return when (theme) {
                AppThemeMode.NEW_YEAR -> SeasonalOverlayState(
                    showNewYearFireworks = true,
                    showSnowOverlay = false,
                    snowStyle = OverlayStyle.NEW_YEAR_SPARKLES
                )
                AppThemeMode.WINTER -> SeasonalOverlayState(
                    showNewYearFireworks = false,
                    showSnowOverlay = true,
                    snowStyle = OverlayStyle.WINTER_SNOW
                )
                AppThemeMode.CHRISTMAS -> SeasonalOverlayState(
                    showNewYearFireworks = false,
                    showSnowOverlay = true,
                    snowStyle = OverlayStyle.CHRISTMAS_LIGHTS
                )
                else -> SeasonalOverlayState(
                    showNewYearFireworks = false,
                    showSnowOverlay = false,
                    snowStyle = OverlayStyle.WINTER_SNOW
                )
            }
        }

        /**
         * Zwraca true, gdy przed uruchomieniem nowego efektu sezonowego należy natychmiast
         * zatrzymać i wyczyścić bufory poprzednich nakładek (zmiana motywu lub wyłączenie animacji).
         */
        fun shouldResetPreviousOverlays(
            previousTheme: AppThemeMode?,
            previousAnimationsEnabled: Boolean?,
            newTheme: AppThemeMode,
            newAnimationsEnabled: Boolean
        ): Boolean {
            if (previousTheme == null || previousAnimationsEnabled == null) return false
            if (!newAnimationsEnabled) return true
            return previousTheme != newTheme || previousAnimationsEnabled != newAnimationsEnabled
        }
    }
}
