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
 * Lekka warstwa 60 FPS rysujaca plynnie padajacy snieg oraz swiateczne konfetti (gwiazdki + platki)
 * po osiagnieciu 100% dziennego celu. Nie przechwytuje dotyku (pelna przepuszczalnosc gestow).
 */
class FestiveSnowOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private data class SnowFlake(
        var x: Float,
        var y: Float,
        var radius: Float,
        var speedY: Float,
        var swayAmp: Float,
        var swayPhase: Float,
        var swaySpeed: Float,
        var alpha: Int,
        var isGoldSparkle: Boolean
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
    private var warmChristmasPalette = false
    private var lastFrameMs = 0L

    init {
        isClickable = false
        isFocusable = false
    }

    fun configureFestiveMode(enabled: Boolean, warmLightsStyle: Boolean) {
        val changed = (snowEnabled != enabled) || (warmChristmasPalette != warmLightsStyle)
        snowEnabled = enabled
        warmChristmasPalette = warmLightsStyle
        if (!snowEnabled && confetti.isEmpty()) {
            visibility = GONE
            return
        }
        visibility = VISIBLE
        if (snowEnabled && (flakes.isEmpty() || changed) && width > 0 && height > 0) {
            seedFlakes(width, height)
        }
        if (changed) {
            lastFrameMs = 0L
            postInvalidateOnAnimation()
        }
    }

    fun triggerCelebrationBurst() {
        val w = if (width > 0) width else resources.displayMetrics.widthPixels
        val d = resources.displayMetrics.density
        val palette = if (warmChristmasPalette) {
            intArrayOf(
                Color.parseColor("#FCD34D"),
                Color.parseColor("#F59E0B"),
                Color.parseColor("#EF4444"),
                Color.parseColor("#F8FAFC"),
                Color.parseColor("#34D399")
            )
        } else {
            intArrayOf(
                Color.parseColor("#2DD4BF"),
                Color.parseColor("#34D399"),
                Color.parseColor("#7DD3FC"),
                Color.parseColor("#38BDF8"),
                Color.parseColor("#E2E8F0")
            )
        }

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
                    isStar = warmChristmasPalette && Random.nextFloat() < 0.65f,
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
        if (warmChristmasPalette) {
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
        } else {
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

        // 1. Delikatnie padajacy snieg (bokeh w WINTER, zlote iskierki wylacznie w CHRISTMAS)
        if (snowEnabled) {
            if (flakes.isEmpty()) seedFlakes(width, height)
            val d = resources.displayMetrics.density
            flakes.forEach { f ->
                f.y += f.speedY * dtSec
                f.swayPhase += f.swaySpeed * dtSec
                val drawX = f.x + sin(f.swayPhase.toDouble()).toFloat() * f.swayAmp
                if (f.y > h + 12f * d) {
                    f.y = -8f * d
                    f.x = Random.nextFloat() * w
                }
                if (warmChristmasPalette) {
                    if (f.isGoldSparkle) {
                        snowPaint.color = Color.argb((f.alpha * 0.85f).toInt(), 253, 224, 71)
                        drawStar(canvas, drawX, f.y, f.radius * 1.35f, snowPaint)
                    } else {
                        snowPaint.color = Color.argb(f.alpha, 232, 245, 255)
                        canvas.drawCircle(drawX, f.y, f.radius, snowPaint)
                    }
                } else {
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

        // 2. Swiateczne konfetti po zaliczeniu 100% dnia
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

        if (snowEnabled || confetti.isNotEmpty()) {
            postInvalidateOnAnimation()
        } else {
            visibility = GONE
        }
    }

    private fun drawStar(canvas: Canvas, cx: Float, cy: Float, outerR: Float, paint: Paint) {
        val innerR = outerR * 0.44f
        starPath.reset()
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) outerR else innerR
            val angle = Math.toRadians((i * 36.0) - 90.0)
            val px = cx + (cos(angle) * r).toFloat()
            val py = cy + (sin(angle) * r).toFloat()
            if (i == 0) starPath.moveTo(px, py) else starPath.lineTo(px, py)
        }
        starPath.close()
        canvas.drawPath(starPath, paint)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        lastFrameMs = 0L
    }
}
