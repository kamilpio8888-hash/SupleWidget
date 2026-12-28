package pl.suplewidget.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Lekka, plynna animacja prawdziwych fajerwerkow w warstwie tla aplikacji (pod kartami)
 * dla motywu Nowy Rok:
 * - co ok. 1.5-2.5 s wznosi sie krotki swietlisty slad rakiety i rozblyska w pierscien
 *   zlotych (#FDE047, #F59E0B), szampanskich (#FFF3B0) i turkusowych (#2DD4BF) iskier
 *   z grawitacyjnym opadaniem i wygaszaniem,
 * - w tle powoli migocza drobne zlote mikro-iskierki,
 * - automatycznie zatrzymuje klatki w onPause / w tle (brak drenazu baterii).
 */
class NewYearFireworksView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private data class AmbientSparkle(
        var x: Float,
        var y: Float,
        var radius: Float,
        var speedY: Float,
        var swayPhase: Float,
        var swaySpeed: Float,
        var swayAmp: Float,
        var twinklePhase: Float,
        var twinkleSpeed: Float,
        var baseAlpha: Int,
        var isTeal: Boolean
    )

    private data class Rocket(
        val startX: Float,
        val startY: Float,
        val targetX: Float,
        val targetY: Float,
        var elapsed: Float,
        val duration: Float,
        val color: Int
    )

    private data class BurstFlash(
        val x: Float,
        val y: Float,
        val maxRadius: Float,
        val color: Int,
        var elapsed: Float,
        val duration: Float
    )

    private data class FireworkSpark(
        var x: Float,
        var y: Float,
        var prevX: Float,
        var prevY: Float,
        var vx: Float,
        var vy: Float,
        var life: Float,
        val maxLife: Float,
        val radius: Float,
        val color: Int,
        val coreColor: Int,
        var flickerPhase: Float,
        val flickerSpeed: Float
    )

    private val sparkles = mutableListOf<AmbientSparkle>()
    private val rockets = mutableListOf<Rocket>()
    private val flashes = mutableListOf<BurstFlash>()
    private val sparks = mutableListOf<FireworkSpark>()

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val flashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private var active = false
    private var paused = false
    private var lastFrameMs = 0L
    private var timeUntilNextLaunch = 0.35f

    init {
        isClickable = false
        isFocusable = false
    }

    fun setActive(enabled: Boolean) {
        if (active == enabled) return
        active = enabled
        if (!active) {
            rockets.clear()
            flashes.clear()
            sparks.clear()
            lastFrameMs = 0L
            visibility = GONE
            return
        }
        visibility = VISIBLE
        timeUntilNextLaunch = 0.30f
        if (sparkles.isEmpty() && width > 0 && height > 0) {
            seedAmbientSparkles(width, height)
        }
        lastFrameMs = 0L
        if (!paused) {
            postInvalidateOnAnimation()
        }
    }

    fun setPaused(isPaused: Boolean) {
        if (paused == isPaused) return
        paused = isPaused
        if (!paused && active && visibility == VISIBLE) {
            lastFrameMs = 0L
            postInvalidateOnAnimation()
        }
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility != VISIBLE) {
            lastFrameMs = 0L
        } else if (active && !paused && this.visibility == VISIBLE) {
            lastFrameMs = 0L
            postInvalidateOnAnimation()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        lastFrameMs = 0L
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0 && active) {
            seedAmbientSparkles(w, h)
        }
    }

    private fun seedAmbientSparkles(w: Int, h: Int) {
        val d = resources.displayMetrics.density
        sparkles.clear()
        repeat(26) {
            sparkles.add(
                AmbientSparkle(
                    x = Random.nextFloat() * w,
                    y = Random.nextFloat() * h,
                    radius = (0.85f + Random.nextFloat() * 1.45f) * d,
                    speedY = -(4.5f + Random.nextFloat() * 8.5f) * d,
                    swayPhase = Random.nextFloat() * 6.28f,
                    swaySpeed = 0.35f + Random.nextFloat() * 0.55f,
                    swayAmp = (3.5f + Random.nextFloat() * 8f) * d,
                    twinklePhase = Random.nextFloat() * 6.28f,
                    twinkleSpeed = 1.2f + Random.nextFloat() * 1.9f,
                    baseAlpha = 45 + Random.nextInt(70),
                    isTeal = Random.nextFloat() < 0.20f
                )
            )
        }
    }

    private fun launchRocket(w: Float, h: Float) {
        // Celuj w gorna lub boczna czesc ekranu, aby fajerwerki pieknie obramowywaly karty
        val zone = Random.nextInt(3)
        val targetX = when (zone) {
            0 -> w * (0.08f + Random.nextFloat() * 0.22f) // lewa strona
            1 -> w * (0.70f + Random.nextFloat() * 0.22f) // prawa strona
            else -> w * (0.18f + Random.nextFloat() * 0.64f) // gorny pas
        }
        val targetY = when (zone) {
            2 -> h * (0.08f + Random.nextFloat() * 0.16f)
            else -> h * (0.10f + Random.nextFloat() * 0.34f)
        }
        val startX = (targetX + (Random.nextFloat() - 0.5f) * w * 0.14f).coerceIn(w * 0.04f, w * 0.96f)
        val startY = (targetY + h * (0.14f + Random.nextFloat() * 0.12f)).coerceAtMost(h * 0.85f)
        val duration = 0.42f + Random.nextFloat() * 0.20f
        val rocketColor = when (Random.nextInt(3)) {
            0 -> Color.parseColor("#FDE047")
            1 -> Color.parseColor("#FFF3B0")
            else -> Color.parseColor("#2DD4BF")
        }
        rockets.add(Rocket(startX, startY, targetX, targetY, 0f, duration, rocketColor))
    }

    private fun spawnExplosion(cx: Float, cy: Float) {
        val d = resources.displayMetrics.density
        // Ograniczenie liczby jednoczesnych wybuchow dla lekkosci baterii
        if (sparks.size > 150) return

        val paletteVariant = Random.nextInt(3)
        val colors = when (paletteVariant) {
            0 -> intArrayOf(
                Color.parseColor("#FDE047"),
                Color.parseColor("#F59E0B"),
                Color.parseColor("#FFF3B0")
            )
            1 -> intArrayOf(
                Color.parseColor("#2DD4BF"),
                Color.parseColor("#FDE047"),
                Color.parseColor("#FFF3B0")
            )
            else -> intArrayOf(
                Color.parseColor("#FFF3B0"),
                Color.parseColor("#F59E0B"),
                Color.parseColor("#2DD4BF")
            )
        }
        val flashColor = colors[0]
        flashes.add(
            BurstFlash(
                x = cx,
                y = cy,
                maxRadius = (58f + Random.nextFloat() * 34f) * d,
                color = flashColor,
                elapsed = 0f,
                duration = 0.50f
            )
        )

        // Zewnetrzny pierscien iskier (20-26)
        val outerCount = 20 + Random.nextInt(7)
        val outerSpeedBase = (68f + Random.nextFloat() * 36f) * d
        for (i in 0 until outerCount) {
            val angle = (2.0 * Math.PI * i / outerCount) + (Random.nextDouble() - 0.5) * 0.16
            val speed = outerSpeedBase * (0.78f + Random.nextFloat() * 0.34f)
            val col = colors[i % colors.size]
            val core = if (col == Color.parseColor("#2DD4BF")) {
                Color.parseColor("#CCFBF1")
            } else {
                Color.parseColor("#FFFBEB")
            }
            val maxLife = 1.35f + Random.nextFloat() * 0.55f
            sparks.add(
                FireworkSpark(
                    x = cx,
                    y = cy,
                    prevX = cx,
                    prevY = cy,
                    vx = (cos(angle) * speed).toFloat(),
                    vy = (sin(angle) * speed).toFloat(),
                    life = maxLife,
                    maxLife = maxLife,
                    radius = (1.35f + Random.nextFloat() * 1.0f) * d,
                    color = col,
                    coreColor = core,
                    flickerPhase = Random.nextFloat() * 6.28f,
                    flickerSpeed = 9f + Random.nextFloat() * 8f
                )
            )
        }

        // Wewnetrzny pierscien drobniejszych iskier (10-12)
        val innerCount = 10 + Random.nextInt(3)
        val innerSpeedBase = outerSpeedBase * 0.52f
        for (i in 0 until innerCount) {
            val angle = (2.0 * Math.PI * i / innerCount) + 0.18 + (Random.nextDouble() - 0.5) * 0.18
            val speed = innerSpeedBase * (0.75f + Random.nextFloat() * 0.35f)
            val col = colors[(i + 1) % colors.size]
            val core = if (col == Color.parseColor("#2DD4BF")) {
                Color.parseColor("#CCFBF1")
            } else {
                Color.parseColor("#FFFBEB")
            }
            val maxLife = 1.05f + Random.nextFloat() * 0.40f
            sparks.add(
                FireworkSpark(
                    x = cx,
                    y = cy,
                    prevX = cx,
                    prevY = cy,
                    vx = (cos(angle) * speed).toFloat(),
                    vy = (sin(angle) * speed).toFloat(),
                    life = maxLife,
                    maxLife = maxLife,
                    radius = (1.05f + Random.nextFloat() * 0.7f) * d,
                    color = col,
                    coreColor = core,
                    flickerPhase = Random.nextFloat() * 6.28f,
                    flickerSpeed = 11f + Random.nextFloat() * 8f
                )
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!active || visibility != VISIBLE) return

        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        if (sparkles.isEmpty()) seedAmbientSparkles(width, height)

        val now = System.currentTimeMillis()
        val dt = if (paused || lastFrameMs == 0L) 0.016f else ((now - lastFrameMs) / 1000f).coerceIn(0.005f, 0.05f)
        lastFrameMs = now
        val d = resources.displayMetrics.density

        // 1. Delikatne, wolno migoczace zlote mikro-iskierki w tle
        sparkles.forEach { sp ->
            if (!paused) {
                sp.y += sp.speedY * dt
                sp.swayPhase += sp.swaySpeed * dt
                sp.twinklePhase += sp.twinkleSpeed * dt
                if (sp.y < -12f * d) {
                    sp.y = h + 8f * d
                    sp.x = Random.nextFloat() * w
                }
            }
            val drawX = sp.x + sin(sp.swayPhase.toDouble()).toFloat() * sp.swayAmp
            val twinkle = 0.30f + 0.70f * (0.5f + 0.5f * sin(sp.twinklePhase.toDouble()).toFloat())
            val alpha = (sp.baseAlpha * twinkle).toInt().coerceIn(8, 140)
            val rCol = if (sp.isTeal) 45 else 245
            val gCol = if (sp.isTeal) 212 else 208
            val bCol = if (sp.isTeal) 191 else 122

            fillPaint.color = Color.argb((alpha * 0.24f).toInt(), rCol, gCol, bCol)
            canvas.drawCircle(drawX, sp.y, sp.radius * 2.1f, fillPaint)
            fillPaint.color = Color.argb((alpha * 0.85f).toInt(), 255, 250, 232)
            canvas.drawCircle(drawX, sp.y, sp.radius * 0.65f, fillPaint)
        }

        // 2. Harmonogram odpalania nowych rakiet (co ok. 1.5 - 2.5 s)
        if (!paused) {
            timeUntilNextLaunch -= dt
            if (timeUntilNextLaunch <= 0f) {
                if (rockets.size < 2) {
                    launchRocket(w, h)
                }
                timeUntilNextLaunch = 1.5f + Random.nextFloat() * 1.0f
            }
        }

        // 3. Wznoszace sie rakiety z krotkim swietlistym sladem
        val rocketIter = rockets.iterator()
        while (rocketIter.hasNext()) {
            val r = rocketIter.next()
            if (!paused) r.elapsed += dt
            val t = (r.elapsed / r.duration).coerceIn(0f, 1f)
            // Plynne wyhamowanie ku szczytowi lotu
            val ease = 1f - (1f - t) * (1f - t)
            val curX = r.startX + (r.targetX - r.startX) * ease
            val curY = r.startY + (r.targetY - r.startY) * ease
            val tailT = (t - 0.24f).coerceAtLeast(0f)
            val tailEase = 1f - (1f - tailT) * (1f - tailT)
            val tailX = r.startX + (r.targetX - r.startX) * tailEase
            val tailY = r.startY + (r.targetY - r.startY) * tailEase

            trailPaint.strokeWidth = 2.0f * d
            trailPaint.color = withAlpha(r.color, 130)
            canvas.drawLine(tailX, tailY, curX, curY, trailPaint)

            fillPaint.color = withAlpha(r.color, 70)
            canvas.drawCircle(curX, curY, 5.0f * d, fillPaint)
            fillPaint.color = Color.argb(215, 255, 251, 235)
            canvas.drawCircle(curX, curY, 2.0f * d, fillPaint)

            if (t >= 1f) {
                rocketIter.remove()
                spawnExplosion(r.targetX, r.targetY)
            }
        }

        // 4. Poswiaty rozblyskow (umiarkowana przezroczystosc pod kartami)
        val flashIter = flashes.iterator()
        while (flashIter.hasNext()) {
            val f = flashIter.next()
            if (!paused) f.elapsed += dt
            val prog = (f.elapsed / f.duration).coerceIn(0f, 1f)
            if (prog >= 1f) {
                flashIter.remove()
                continue
            }
            val curR = (f.maxRadius * (0.28f + 0.72f * prog)).coerceAtLeast(4f)
            val fade = (1f - prog) * (1f - prog)
            val alpha = (95f * fade).toInt().coerceIn(0, 110) // max ~38%
            flashPaint.shader = RadialGradient(
                f.x, f.y, curR,
                intArrayOf(
                    withAlpha(f.color, alpha),
                    withAlpha(f.color, (alpha * 0.42f).toInt()),
                    withAlpha(f.color, 0)
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(f.x, f.y, curR, flashPaint)
        }

        // 5. Rozszerzajace sie pierscienie iskier z grawitacja, ogonem i migotaniem
        val drag = exp(-1.85f * dt)
        val gravity = 66f * d
        val sparkIter = sparks.iterator()
        while (sparkIter.hasNext()) {
            val s = sparkIter.next()
            if (!paused) {
                s.prevX = s.x
                s.prevY = s.y
                s.vx *= drag
                s.vy = s.vy * drag + gravity * dt
                s.x += s.vx * dt
                s.y += s.vy * dt
                s.life -= dt
                s.flickerPhase += s.flickerSpeed * dt
                if (s.life <= 0f) {
                    sparkIter.remove()
                    continue
                }
            }
            val normLife = (s.life / s.maxLife).coerceIn(0f, 1f)
            val fade = normLife * normLife
            val flicker = 0.65f + 0.35f * sin(s.flickerPhase.toDouble()).toFloat()
            val alpha = (185f * fade * flicker).toInt().coerceIn(0, 210)
            if (alpha <= 4) continue

            // Miekki ogon iskry
            val tailX = s.x - s.vx * 0.055f
            val tailY = s.y - s.vy * 0.055f
            trailPaint.strokeWidth = s.radius * 1.15f
            trailPaint.color = withAlpha(s.color, (alpha * 0.68f).toInt())
            canvas.drawLine(tailX, tailY, s.x, s.y, trailPaint)

            // Poswiata + jasny rdzen iskry
            fillPaint.color = withAlpha(s.color, (alpha * 0.32f).toInt())
            canvas.drawCircle(s.x, s.y, s.radius * 2.4f, fillPaint)
            fillPaint.color = withAlpha(s.coreColor, alpha)
            canvas.drawCircle(s.x, s.y, s.radius * 0.85f, fillPaint)
        }

        if (active && !paused && visibility == VISIBLE) {
            postInvalidateOnAnimation()
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }
}
