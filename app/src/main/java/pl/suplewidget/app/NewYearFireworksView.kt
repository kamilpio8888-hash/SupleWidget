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
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Wyrazista, a jednoczesnie lekka animacja dwupierscieniowych fajerwerkow w warstwie tla
 * aplikacji (tryb Nowy Rok):
 * - duze wybuchy o promieniu ~110-190 dp (35-55% szerokosci ekranu) z 28-42 dlugimi,
 *   grubymi smugami (2.5-4.0 dp + miekka poswiata RadialGradient w centrum i na koncach iskier),
 * - dwupierscieniowe rozblyski wierzbowo-chryzantemowe (zewnetrzny zloto-szampanski
 *   #FDE047 / #F59E0B / #FFF3B0 + wewnetrzny turkusowy #2DD4BF lub bursztynowy) z opadaniem
 *   grawitacyjnym i migotaniem koncowek,
 * - 2-3 nakladajace sie wybuchy co ok. 0.9-1.5 s (szczytowa przezroczystosc ~75-90%),
 * - natychmiastowy duzy wybuch celebracyjny w gornej strefie ekranu po odhaczeniu dawki,
 * - automatyczne wstrzymywanie w tle (onPause / onStop / niewidoczne okno).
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
        val color: Int,
        val radiusScale: Float = 1f,
        val emeraldAccent: Boolean = false
    )

    private data class BurstFlash(
        val x: Float,
        val y: Float,
        val maxRadius: Float,
        val color: Int,
        val secondaryColor: Int,
        var elapsed: Float,
        val duration: Float,
        val peakAlpha: Int
    )

    private class FireworkSpark(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var life: Float,
        val maxLife: Float,
        val strokeWidth: Float,
        val tipRadius: Float,
        val color: Int,
        val coreColor: Int,
        var flickerPhase: Float,
        val flickerSpeed: Float,
        val peakAlpha: Int,
        val willowDrag: Float
    ) {
        val trailX = FloatArray(TRAIL_POINTS) { x }
        val trailY = FloatArray(TRAIL_POINTS) { y }
        var trailTimer = 0f

        fun recordTrail(dt: Float) {
            trailTimer += dt
            if (trailTimer >= TRAIL_SAMPLE_INTERVAL) {
                trailTimer = 0f
                for (i in TRAIL_POINTS - 1 downTo 1) {
                    trailX[i] = trailX[i - 1]
                    trailY[i] = trailY[i - 1]
                }
                trailX[0] = x
                trailY[0] = y
            }
        }
    }

    private val sparkles = mutableListOf<AmbientSparkle>()
    private val rockets = mutableListOf<Rocket>()
    private val flashes = mutableListOf<BurstFlash>()
    private val sparks = mutableListOf<FireworkSpark>()

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val flashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private var active = false
    private var paused = false
    private var lastFrameMs = 0L
    private var timeUntilNextLaunch = 0.15f
    private var pendingSecondaryLaunch = 0.55f

    init {
        isClickable = false
        isFocusable = false
    }

    /**
     * Natychmiast zatrzymuje animację fajerwerków, czyści wszystkie bufory cząsteczek i unieważnia widok,
     * aby przy zmianie motywu nie nakładały się efekty sezonowe.
     */
    fun stopAndClearImmediately() {
        active = false
        rockets.clear()
        flashes.clear()
        sparks.clear()
        sparkles.clear()
        lastFrameMs = 0L
        visibility = GONE
        invalidate()
    }

    fun setActive(enabled: Boolean) {
        if (!enabled) {
            stopAndClearImmediately()
            return
        }
        if (active) return
        active = true
        visibility = VISIBLE
        timeUntilNextLaunch = 0.12f
        pendingSecondaryLaunch = 0.52f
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

    /**
     * Natychmiastowy, duzy rozblysk celebracyjny w gornej strefie ekranu
     * wywolywany po odhaczeniu dawki wewnatrz aplikacji (w motywie Nowy Rok).
     */
    fun triggerCelebrationBurst(isFullDay: Boolean = false) {
        if (!active || visibility != VISIBLE) return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) {
            post { triggerCelebrationBurst(isFullDay) }
            return
        }
        if (isFullDay) {
            spawnExplosion(
                cx = w * 0.28f,
                cy = h * 0.15f,
                radiusScale = 1.15f,
                emeraldAccent = true,
                boostAlpha = true
            )
            spawnExplosion(
                cx = w * 0.74f,
                cy = h * 0.18f,
                radiusScale = 1.15f,
                emeraldAccent = false,
                boostAlpha = true
            )
            rockets.add(
                Rocket(
                    startX = w * 0.50f,
                    startY = h * 0.36f,
                    targetX = w * 0.50f,
                    targetY = h * 0.12f,
                    elapsed = 0f,
                    duration = 0.34f,
                    color = COLOR_EMERALD,
                    radiusScale = 1.22f,
                    emeraldAccent = true
                )
            )
        } else {
            val targetX = w * (0.24f + Random.nextFloat() * 0.52f)
            val targetY = h * (0.11f + Random.nextFloat() * 0.13f)
            spawnExplosion(
                cx = targetX,
                cy = targetY,
                radiusScale = 1.12f,
                emeraldAccent = false,
                boostAlpha = true
            )
        }
        lastFrameMs = 0L
        if (!paused) {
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
        repeat(30) {
            sparkles.add(
                AmbientSparkle(
                    x = Random.nextFloat() * w,
                    y = Random.nextFloat() * h,
                    radius = (0.95f + Random.nextFloat() * 1.55f) * d,
                    speedY = -(5.0f + Random.nextFloat() * 9.0f) * d,
                    swayPhase = Random.nextFloat() * 6.28f,
                    swaySpeed = 0.35f + Random.nextFloat() * 0.55f,
                    swayAmp = (4.0f + Random.nextFloat() * 9.0f) * d,
                    twinklePhase = Random.nextFloat() * 6.28f,
                    twinkleSpeed = 1.4f + Random.nextFloat() * 2.1f,
                    baseAlpha = 55 + Random.nextInt(80),
                    isTeal = Random.nextFloat() < 0.24f
                )
            )
        }
    }

    private fun launchRocket(w: Float, h: Float) {
        // Strefy maksymalnej widocznosci: gorny pas przy naglowku, boki i przeswity miedzy kartami
        val zone = Random.nextInt(5)
        val targetX = when (zone) {
            0 -> w * (0.14f + Random.nextFloat() * 0.30f) // gora-lewo
            1 -> w * (0.56f + Random.nextFloat() * 0.30f) // gora-prawo
            2 -> w * (0.06f + Random.nextFloat() * 0.16f) // lewa krawedz
            3 -> w * (0.78f + Random.nextFloat() * 0.16f) // prawa krawedz
            else -> w * (0.24f + Random.nextFloat() * 0.52f) // srodek-gora / przeswity
        }
        val targetY = when (zone) {
            0, 1 -> h * (0.07f + Random.nextFloat() * 0.16f)
            2, 3 -> h * (0.18f + Random.nextFloat() * 0.34f)
            else -> h * (0.24f + Random.nextFloat() * 0.28f)
        }
        val startX = (targetX + (Random.nextFloat() - 0.5f) * w * 0.16f).coerceIn(w * 0.04f, w * 0.96f)
        val startY = (targetY + h * (0.16f + Random.nextFloat() * 0.14f)).coerceAtMost(h * 0.88f)
        val duration = 0.38f + Random.nextFloat() * 0.18f
        val rocketColor = when (Random.nextInt(3)) {
            0 -> COLOR_GOLD_BRIGHT
            1 -> COLOR_CHAMPAGNE
            else -> COLOR_TEAL
        }
        rockets.add(Rocket(startX, startY, targetX, targetY, 0f, duration, rocketColor))
    }

    private fun spawnExplosion(
        cx: Float,
        cy: Float,
        radiusScale: Float = 1f,
        emeraldAccent: Boolean = false,
        boostAlpha: Boolean = false
    ) {
        val d = resources.displayMetrics.density
        val minDim = min(width.toFloat(), height.toFloat()).coerceAtLeast(320f * d)

        // Bezpieczny limit czasteczek — przy nadmiarze zwalniamy najstarsze iskry
        if (sparks.size > MAX_ACTIVE_SPARKS) {
            val trimCount = (sparks.size - MAX_ACTIVE_SPARKS + 42).coerceAtMost(sparks.size)
            repeat(trimCount) { sparks.removeAt(0) }
        }

        // Promien rozblysku ok. 110-190 dp (35-55% szerokosci ekranu)
        val frac = 0.35f + Random.nextFloat() * 0.20f
        val targetRadiusPx = (minDim * frac * radiusScale).coerceIn(110f * d, 195f * d)

        val outerPalette = if (emeraldAccent) {
            intArrayOf(COLOR_GOLD_BRIGHT, COLOR_EMERALD, COLOR_CHAMPAGNE, COLOR_AMBER)
        } else {
            intArrayOf(COLOR_GOLD_BRIGHT, COLOR_AMBER, COLOR_CHAMPAGNE)
        }
        val innerUseTeal = emeraldAccent || Random.nextFloat() < 0.72f
        val innerColor = when {
            emeraldAccent -> COLOR_TEAL
            innerUseTeal -> COLOR_TEAL
            else -> COLOR_AMBER
        }
        val innerCore = if (innerColor == COLOR_TEAL) COLOR_TEAL_CORE else COLOR_GOLD_CORE

        val flashPrimary = if (emeraldAccent) COLOR_EMERALD else COLOR_GOLD_BRIGHT
        val flashSecondary = if (innerUseTeal) COLOR_TEAL else COLOR_AMBER
        flashes.add(
            BurstFlash(
                x = cx,
                y = cy,
                maxRadius = targetRadiusPx * 1.05f,
                color = flashPrimary,
                secondaryColor = flashSecondary,
                elapsed = 0f,
                duration = 0.78f,
                peakAlpha = if (boostAlpha) 168 else 142
            )
        )

        // Zewnetrzny pierscien wierzby/chryzantemy (18-26 dlugich smug)
        val outerCount = 18 + Random.nextInt(9) // 18..26
        // Przy drag = exp(-1.62 * dt) i zyciu ~1.9 s: zasieg ~ v0 / 1.68
        val outerSpeedBase = targetRadiusPx * 1.72f
        val basePeakAlpha = if (boostAlpha) 232 else (196 + Random.nextInt(34)) // ~77-91%

        for (i in 0 until outerCount) {
            val angle = (2.0 * Math.PI * i / outerCount) + (Random.nextDouble() - 0.5) * 0.12
            val speed = outerSpeedBase * (0.84f + Random.nextFloat() * 0.28f)
            val col = outerPalette[i % outerPalette.size]
            val core = if (col == COLOR_EMERALD) COLOR_EMERALD_CORE else COLOR_GOLD_CORE
            val maxLife = 1.65f + Random.nextFloat() * 0.55f
            val strokeDp = 2.6f + Random.nextFloat() * 1.4f // 2.6 - 4.0 dp
            sparks.add(
                FireworkSpark(
                    x = cx,
                    y = cy,
                    vx = (cos(angle) * speed).toFloat(),
                    vy = (sin(angle) * speed).toFloat(),
                    life = maxLife,
                    maxLife = maxLife,
                    strokeWidth = strokeDp * d,
                    tipRadius = (strokeDp * 0.85f) * d,
                    color = col,
                    coreColor = core,
                    flickerPhase = Random.nextFloat() * 6.28f,
                    flickerSpeed = 10f + Random.nextFloat() * 9f,
                    peakAlpha = basePeakAlpha,
                    willowDrag = 1.58f + Random.nextFloat() * 0.14f
                )
            )
        }

        // Wewnetrzny pierscien turkusowy / bursztynowy (10-16 wyraznych smug; lacznie 28-42 smug)
        val innerCount = 10 + Random.nextInt(7) // 10..16
        val innerSpeedBase = outerSpeedBase * 0.58f
        for (i in 0 until innerCount) {
            val angle = (2.0 * Math.PI * i / innerCount) + 0.16 + (Random.nextDouble() - 0.5) * 0.14
            val speed = innerSpeedBase * (0.82f + Random.nextFloat() * 0.30f)
            val maxLife = 1.30f + Random.nextFloat() * 0.45f
            val strokeDp = 2.5f + Random.nextFloat() * 1.0f // 2.5 - 3.5 dp
            sparks.add(
                FireworkSpark(
                    x = cx,
                    y = cy,
                    vx = (cos(angle) * speed).toFloat(),
                    vy = (sin(angle) * speed).toFloat(),
                    life = maxLife,
                    maxLife = maxLife,
                    strokeWidth = strokeDp * d,
                    tipRadius = (strokeDp * 0.80f) * d,
                    color = innerColor,
                    coreColor = innerCore,
                    flickerPhase = Random.nextFloat() * 6.28f,
                    flickerSpeed = 12f + Random.nextFloat() * 8f,
                    peakAlpha = (basePeakAlpha * 0.94f).toInt(),
                    willowDrag = 1.72f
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

        // 1. Delikatne, wolno migoczace zlote i turkusowe mikro-iskierki w tle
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
            val alpha = (sp.baseAlpha * twinkle).toInt().coerceIn(10, 155)
            val rCol = if (sp.isTeal) 45 else 245
            val gCol = if (sp.isTeal) 212 else 208
            val bCol = if (sp.isTeal) 191 else 122

            fillPaint.color = Color.argb((alpha * 0.28f).toInt(), rCol, gCol, bCol)
            canvas.drawCircle(drawX, sp.y, sp.radius * 2.3f, fillPaint)
            fillPaint.color = Color.argb((alpha * 0.90f).toInt(), 255, 250, 232)
            canvas.drawCircle(drawX, sp.y, sp.radius * 0.72f, fillPaint)
        }

        // 2. Harmonogram odpalania nowych rakiet (co ok. 0.9 - 1.5 s, 2-3 nakladajace sie wybuchy)
        if (!paused) {
            if (pendingSecondaryLaunch > 0f) {
                pendingSecondaryLaunch -= dt
                if (pendingSecondaryLaunch <= 0f) {
                    launchRocket(w, h)
                }
            }
            timeUntilNextLaunch -= dt
            if (timeUntilNextLaunch <= 0f) {
                if (rockets.size < 3) {
                    launchRocket(w, h)
                }
                timeUntilNextLaunch = 0.90f + Random.nextFloat() * 0.60f
            }
        }

        // 3. Wznoszace sie rakiety ze swietlistym sladem
        val rocketIter = rockets.iterator()
        while (rocketIter.hasNext()) {
            val r = rocketIter.next()
            if (!paused) r.elapsed += dt
            val t = (r.elapsed / r.duration).coerceIn(0f, 1f)
            val ease = 1f - (1f - t) * (1f - t)
            val curX = r.startX + (r.targetX - r.startX) * ease
            val curY = r.startY + (r.targetY - r.startY) * ease
            val tailT = (t - 0.28f).coerceAtLeast(0f)
            val tailEase = 1f - (1f - tailT) * (1f - tailT)
            val tailX = r.startX + (r.targetX - r.startX) * tailEase
            val tailY = r.startY + (r.targetY - r.startY) * tailEase

            // Poswiata smugi rakiety
            trailPaint.strokeWidth = 5.2f * d
            trailPaint.color = withAlpha(r.color, 65)
            canvas.drawLine(tailX, tailY, curX, curY, trailPaint)

            // Jasny rdzen smugi rakiety
            trailPaint.strokeWidth = 2.4f * d
            trailPaint.color = withAlpha(r.color, 185)
            canvas.drawLine(tailX, tailY, curX, curY, trailPaint)

            fillPaint.color = withAlpha(r.color, 110)
            canvas.drawCircle(curX, curY, 7.5f * d, fillPaint)
            fillPaint.color = Color.argb(235, 255, 251, 235)
            canvas.drawCircle(curX, curY, 2.8f * d, fillPaint)

            if (t >= 1f) {
                rocketIter.remove()
                spawnExplosion(
                    cx = r.targetX,
                    cy = r.targetY,
                    radiusScale = r.radiusScale,
                    emeraldAccent = r.emeraldAccent,
                    boostAlpha = r.radiusScale > 1.05f
                )
            }
        }

        // 4. Szerokie, miekkie poswiaty RadialGradient wokol centrum kazdego wybuchu
        val flashIter = flashes.iterator()
        while (flashIter.hasNext()) {
            val f = flashIter.next()
            if (!paused) f.elapsed += dt
            val prog = (f.elapsed / f.duration).coerceIn(0f, 1f)
            if (prog >= 1f) {
                flashIter.remove()
                continue
            }
            val curR = (f.maxRadius * (0.24f + 0.76f * prog)).coerceAtLeast(8f)
            val fade = (1f - prog) * (1f - prog * 0.65f)
            val centerAlpha = (f.peakAlpha * fade).toInt().coerceIn(0, 185)
            flashPaint.shader = RadialGradient(
                f.x, f.y, curR,
                intArrayOf(
                    withAlpha(COLOR_GOLD_CORE, (centerAlpha * 0.95f).toInt()),
                    withAlpha(f.color, (centerAlpha * 0.72f).toInt()),
                    withAlpha(f.secondaryColor, (centerAlpha * 0.30f).toInt()),
                    withAlpha(f.color, 0)
                ),
                floatArrayOf(0f, 0.25f, 0.58f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(f.x, f.y, curR, flashPaint)
        }
        flashPaint.shader = null

        // 5. Dwupierscieniowe smugi wierzby / chryzantemy z lukowatym opadaniem i poswiata na koncach
        val gravity = 74f * d
        val sparkIter = sparks.iterator()
        while (sparkIter.hasNext()) {
            val s = sparkIter.next()
            if (!paused) {
                val drag = exp(-s.willowDrag * dt)
                s.vx *= drag
                s.vy = s.vy * drag + gravity * dt
                s.x += s.vx * dt
                s.y += s.vy * dt
                s.recordTrail(dt)
                s.life -= dt
                s.flickerPhase += s.flickerSpeed * dt
                if (s.life <= 0f) {
                    sparkIter.remove()
                    continue
                }
            }

            val normLife = (s.life / s.maxLife).coerceIn(0f, 1f)
            // Dluzszy szczyt jasnosci w pierwszej polowie wybuchu, potem miekkie wygaszanie
            val fade = if (normLife > 0.55f) {
                1f
            } else {
                val k = normLife / 0.55f
                k * k
            }
            // Wyrazniejsze migotanie koncowe (efekt opadajacych iskier wierzby)
            val flickerDepth = if (normLife < 0.45f) 0.45f else 0.18f
            val flicker = (1f - flickerDepth) + flickerDepth * (0.5f + 0.5f * sin(s.flickerPhase.toDouble()).toFloat())
            val alpha = (s.peakAlpha * fade * flicker).toInt().coerceIn(0, 238)
            if (alpha <= 5) continue

            // Rysuj zakrzywiona wielosegmentowa smuge (od najstarszego punktu do czubka)
            for (seg in TRAIL_POINTS - 1 downTo 1) {
                val x0 = s.trailX[seg]
                val y0 = s.trailY[seg]
                val x1 = if (seg == 1) s.x else s.trailX[seg - 1]
                val y1 = if (seg == 1) s.y else s.trailY[seg - 1]
                val frac = 1f - (seg.toFloat() / TRAIL_POINTS.toFloat())
                val segAlpha = (alpha * (0.16f + 0.74f * frac * frac)).toInt().coerceIn(0, 225)
                if (segAlpha <= 4) continue

                // Zewnetrzna poswiata smugi
                trailPaint.strokeWidth = s.strokeWidth * (1.25f + 0.95f * frac)
                trailPaint.color = withAlpha(s.color, (segAlpha * 0.28f).toInt())
                canvas.drawLine(x0, y0, x1, y1, trailPaint)

                // Jasny rdzen smugi (2.5 - 4.0 dp u czubka)
                trailPaint.strokeWidth = s.strokeWidth * (0.45f + 0.55f * frac)
                trailPaint.color = withAlpha(s.color, segAlpha)
                canvas.drawLine(x0, y0, x1, y1, trailPaint)
            }

            // Miekka poswiata RadialGradient + goracy rdzen na koncu kazdej iskry
            val haloR = (s.tipRadius * 3.6f).coerceAtLeast(4f)
            flashPaint.shader = RadialGradient(
                s.x, s.y, haloR,
                intArrayOf(
                    withAlpha(s.coreColor, alpha),
                    withAlpha(s.color, (alpha * 0.52f).toInt()),
                    withAlpha(s.color, 0)
                ),
                floatArrayOf(0f, 0.42f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(s.x, s.y, haloR, flashPaint)

            fillPaint.color = withAlpha(s.coreColor, alpha)
            canvas.drawCircle(s.x, s.y, s.tipRadius * 0.85f, fillPaint)
        }
        flashPaint.shader = null

        if (active && !paused && visibility == VISIBLE) {
            postInvalidateOnAnimation()
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }

    companion object {
        private const val TRAIL_POINTS = 7
        private const val TRAIL_SAMPLE_INTERVAL = 0.024f
        private const val MAX_ACTIVE_SPARKS = 300

        private val COLOR_GOLD_BRIGHT = Color.parseColor("#FDE047")
        private val COLOR_AMBER = Color.parseColor("#F59E0B")
        private val COLOR_CHAMPAGNE = Color.parseColor("#FFF3B0")
        private val COLOR_TEAL = Color.parseColor("#2DD4BF")
        private val COLOR_EMERALD = Color.parseColor("#34D399")
        private val COLOR_GOLD_CORE = Color.parseColor("#FFFBEB")
        private val COLOR_TEAL_CORE = Color.parseColor("#CCFBF1")
        private val COLOR_EMERALD_CORE = Color.parseColor("#D1FAE5")
    }
}
