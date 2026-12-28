package pl.suplewidget.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Renderer 4-klatkowych, lekkich bitmap fajerwerkow noworocznych dla ViewFlippera widgetow 4x2 i 4x1
 * oraz 4-klatkowej sekwencji celebracyjnej po odhaczeniu dawki z widgetu.
 *
 * Kazda klatka ViewFlippera ma bezpiecznie ograniczony rozmiar (<= 300x152 dla 4x2 i <= 340x88 dla 4x1),
 * aby wszystkie 4 klatki wraz z obreczami 7 dni bezpiecznie miescily sie w limicie IPC RemoteViews/One UI.
 */
object NewYearWidgetOverlayRenderer {

    const val LOOP_FRAME_COUNT = 4
    const val CELEBRATION_STEP_COUNT = 4

    const val MAX_FULL_FRAME_WIDTH_PX = 300
    const val MAX_FULL_FRAME_HEIGHT_PX = 152
    const val MAX_COMPACT_FRAME_WIDTH_PX = 340
    const val MAX_COMPACT_FRAME_HEIGHT_PX = 88

    private data class BurstPalette(
        val glowColor: Int,
        val outerColor: Int,
        val innerColor: Int,
        val tipCoreColor: Int
    )

    private val PALETTE_GOLD_AMBER = BurstPalette(
        glowColor = Color.parseColor("#FFD166"),
        outerColor = Color.parseColor("#FFD166"),
        innerColor = Color.parseColor("#F59E0B"),
        tipCoreColor = Color.parseColor("#FFFBEB")
    )

    private val PALETTE_GOLD_TEAL = BurstPalette(
        glowColor = Color.parseColor("#2DD4BF"),
        outerColor = Color.parseColor("#2DD4BF"),
        innerColor = Color.parseColor("#FFD166"),
        tipCoreColor = Color.parseColor("#CCFBF1")
    )

    private val PALETTE_CHAMPAGNE = BurstPalette(
        glowColor = Color.parseColor("#F5C542"),
        outerColor = Color.parseColor("#FFF3B0"),
        innerColor = Color.parseColor("#F59E0B"),
        tipCoreColor = Color.parseColor("#FFFBEB")
    )

    private val PALETTE_EMERALD_GOLD = BurstPalette(
        glowColor = Color.parseColor("#34D399"),
        outerColor = Color.parseColor("#FDE047"),
        innerColor = Color.parseColor("#34D399"),
        tipCoreColor = Color.parseColor("#ECFDF5")
    )

    /**
     * Wyznacza bezpieczny rozmiar pojedynczej klatki ViewFlippera (<= ~300x152 px dla 4x2,
     * <= ~340x88 px dla 4x1), chroniac przed TransactionTooLargeException w RemoteViews.
     */
    internal fun computeLoopFrameSizePx(
        widthDp: Int,
        heightDp: Int,
        isCompact: Boolean
    ): Pair<Int, Int> {
        val safeW = widthDp.coerceIn(140, 520).toFloat()
        val safeH = heightDp.coerceIn(52, 420).toFloat()
        val maxW = if (isCompact) MAX_COMPACT_FRAME_WIDTH_PX.toFloat() else MAX_FULL_FRAME_WIDTH_PX.toFloat()
        val maxH = if (isCompact) MAX_COMPACT_FRAME_HEIGHT_PX.toFloat() else MAX_FULL_FRAME_HEIGHT_PX.toFloat()
        val scale = min(maxW / safeW, maxH / safeH)
        val pxW = (safeW * scale).toInt().coerceIn(140, maxW.toInt())
        val pxH = (safeH * scale).toInt().coerceIn(56, maxH.toInt())
        return Pair(pxW, pxH)
    }

    /**
     * Generuje dokladnie 4 rozne, plynnie przechodzace klatki fajerwerkow dla ViewFlippera (faza 0..3).
     * Kazda klatka ma lekka rozdzielczosc dopasowana do limitow RemoteViews.
     */
    fun renderLoopFrames(
        context: Context,
        widthDp: Int,
        heightDp: Int,
        isCompact: Boolean = false
    ): List<Bitmap> {
        return List(LOOP_FRAME_COUNT) { frameIdx ->
            renderLoopFrame(context, widthDp, heightDp, isCompact, frameIdx)
        }
    }

    fun renderLoopFrame(
        @Suppress("UNUSED_PARAMETER") context: Context,
        widthDp: Int,
        heightDp: Int,
        isCompact: Boolean = false,
        frameIndex: Int = 0
    ): Bitmap {
        val phase = frameIndex.mod(LOOP_FRAME_COUNT)
        val (w, h) = computeLoopFrameSizePx(widthDp, heightDp, isCompact)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val pxPerDp = w / widthDp.coerceIn(140, 520).toFloat()
        val cornerPx = 24f * pxPerDp

        val clipPath = Path().apply {
            addRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), cornerPx, cornerPx, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)

        val minDim = min(w.toFloat(), h.toFloat())
        // Fazy naprzemiennego rozblysku, rozszerzania i przygasania w 4 naroznikach
        // Lewy gorny turkusowy rozblysk jest przesuniety wysoko i ciasno w sam naroznik (0.055w, 0.055h),
        // aby jego najjasniejsze jadro nie wpadalo za napis „Ter.:” / „Nast.:”.
        val trScale = floatArrayOf(1.00f, 1.12f, 0.66f, 0.88f)[phase]
        val trInt   = floatArrayOf(1.00f, 0.58f, 0.80f, 0.94f)[phase]

        val tlScale = floatArrayOf(1.06f, 0.92f, 1.04f, 0.64f)[phase]
        val tlInt   = floatArrayOf(0.42f, 0.98f, 0.68f, 0.76f)[phase]

        val brScale = floatArrayOf(0.62f, 0.80f, 1.02f, 1.10f)[phase]
        val brInt   = floatArrayOf(0.55f, 0.82f, 0.96f, 0.48f)[phase]

        val blScale = floatArrayOf(0.76f, 1.06f, 0.60f, 0.98f)[phase]
        val blInt   = floatArrayOf(0.76f, 0.44f, 0.68f, 0.90f)[phase]

        if (!isCompact) {
            // 1) Prawy gorny naroznik — duzy zloto-bursztynowy rozblysk
            drawFireworkBurst(
                canvas = canvas,
                cx = w * 0.885f,
                cy = h * 0.125f,
                radius = minDim * 0.43f * trScale,
                pxPerDp = pxPerDp,
                palette = PALETTE_GOLD_AMBER,
                rayCount = 20,
                seed = 8601 + phase * 17,
                intensity = trInt
            )
            // 2) Lewy gorny naroznik — turkusowo-zloty, przesuniety wysoko w sam rog (z dala od „Ter.:”/„Nast.:”)
            drawFireworkBurst(
                canvas = canvas,
                cx = w * 0.055f,
                cy = h * 0.055f,
                radius = minDim * 0.34f * tlScale,
                pxPerDp = pxPerDp,
                palette = PALETTE_GOLD_TEAL,
                rayCount = 18,
                seed = 8602 + phase * 19,
                intensity = tlInt
            )
            // 3) Prawy dolny naroznik — szampansko-zloty akcent
            drawFireworkBurst(
                canvas = canvas,
                cx = w * 0.915f,
                cy = h * 0.90f,
                radius = minDim * 0.29f * brScale,
                pxPerDp = pxPerDp,
                palette = PALETTE_CHAMPAGNE,
                rayCount = 17,
                seed = 8603 + phase * 23,
                intensity = brInt
            )
            // 4) Lewy dolny naroznik — turkusowo-zloty akcent
            drawFireworkBurst(
                canvas = canvas,
                cx = w * 0.075f,
                cy = h * 0.905f,
                radius = minDim * 0.24f * blScale,
                pxPerDp = pxPerDp,
                palette = PALETTE_GOLD_TEAL,
                rayCount = 16,
                seed = 8604 + phase * 29,
                intensity = blInt
            )
            drawAmbientEdgeSparks(canvas, w.toFloat(), h.toFloat(), pxPerDp, isCompact = false, seed = 8610 + phase * 31)
        } else {
            // Widget 4x1 kompaktowy
            drawFireworkBurst(
                canvas = canvas,
                cx = w * 0.91f,
                cy = h * 0.18f,
                radius = minDim * 0.64f * trScale,
                pxPerDp = pxPerDp,
                palette = PALETTE_GOLD_AMBER,
                rayCount = 18,
                seed = 8701 + phase * 17,
                intensity = trInt
            )
            drawFireworkBurst(
                canvas = canvas,
                cx = w * 0.045f,
                cy = h * 0.11f,
                radius = minDim * 0.56f * tlScale,
                pxPerDp = pxPerDp,
                palette = PALETTE_GOLD_TEAL,
                rayCount = 17,
                seed = 8702 + phase * 19,
                intensity = tlInt
            )
            drawFireworkBurst(
                canvas = canvas,
                cx = w * 0.93f,
                cy = h * 0.87f,
                radius = minDim * 0.44f * brScale,
                pxPerDp = pxPerDp,
                palette = PALETTE_CHAMPAGNE,
                rayCount = 16,
                seed = 8703 + phase * 23,
                intensity = brInt
            )
            drawAmbientEdgeSparks(canvas, w.toFloat(), h.toFloat(), pxPerDp, isCompact = true, seed = 8710 + phase * 31)
        }

        canvas.restore()
        return bmp
    }

    /**
     * Generuje pojedyncza klatke (step 0..3) wzmocnionej sekwencji celebracyjnej po odhaczeniu dawki
     * na widgecie. Przy isFullDay == true dodaje finalowy zloto-szmaragdowy rozblysk wzdluz calej gornej ramki.
     */
    fun renderCelebrationFrame(
        @Suppress("UNUSED_PARAMETER") context: Context,
        widthDp: Int,
        heightDp: Int,
        isCompact: Boolean,
        stepIndex: Int,
        isFullDay: Boolean
    ): Bitmap {
        val step = stepIndex.coerceIn(0, CELEBRATION_STEP_COUNT - 1)
        val (w, h) = computeLoopFrameSizePx(widthDp, heightDp, isCompact)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val pxPerDp = w / widthDp.coerceIn(140, 520).toFloat()
        val cornerPx = 24f * pxPerDp

        val clipPath = Path().apply {
            addRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), cornerPx, cornerPx, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)

        val minDim = min(w.toFloat(), h.toFloat())
        // Fazy celebracji: 0 = zaplon, 1 = szczytowy rozblysk, 2 = kaskada iskier, 3 = lagodne wygaszanie
        val expand = floatArrayOf(0.72f, 1.14f, 1.24f, 1.30f)[step]
        val power  = floatArrayOf(0.95f, 1.18f, 0.92f, 0.52f)[step]
        val mainPalette = if (isFullDay) PALETTE_EMERALD_GOLD else PALETTE_GOLD_AMBER

        if (!isCompact) {
            // Wzmocnione rozblyski w obu gornych naroznikach
            drawFireworkBurst(
                canvas = canvas,
                cx = w * 0.875f,
                cy = h * 0.12f,
                radius = minDim * 0.48f * expand,
                pxPerDp = pxPerDp,
                palette = mainPalette,
                rayCount = 22,
                seed = 9101 + step * 13,
                intensity = power
            )
            drawFireworkBurst(
                canvas = canvas,
                cx = w * 0.06f,
                cy = h * 0.06f,
                radius = minDim * 0.42f * expand,
                pxPerDp = pxPerDp,
                palette = if (isFullDay) PALETTE_EMERALD_GOLD else PALETTE_GOLD_TEAL,
                rayCount = 20,
                seed = 9102 + step * 17,
                intensity = power * 0.96f
            )
            if (isFullDay) {
                // Finalowy zloto-szmaragdowy rozblysk na calej szerokosci gornej ramki!
                drawTopCrestGlow(canvas, w.toFloat(), h.toFloat(), power)
                drawFireworkBurst(
                    canvas = canvas,
                    cx = w * 0.50f,
                    cy = h * 0.075f,
                    radius = minDim * 0.44f * expand,
                    pxPerDp = pxPerDp,
                    palette = PALETTE_EMERALD_GOLD,
                    rayCount = 22,
                    seed = 9103 + step * 23,
                    intensity = power * 0.95f
                )
            }
            // Wiecej swietlistych iskier celebracyjnych
            drawFireworkBurst(
                canvas = canvas,
                cx = w * 0.91f,
                cy = h * 0.89f,
                radius = minDim * 0.30f * expand,
                pxPerDp = pxPerDp,
                palette = PALETTE_CHAMPAGNE,
                rayCount = 16,
                seed = 9104 + step * 29,
                intensity = power * 0.82f
            )
            drawAmbientEdgeSparks(canvas, w.toFloat(), h.toFloat(), pxPerDp, isCompact = false, seed = 9150 + step * 37, extraCount = 14)
        } else {
            drawFireworkBurst(
                canvas = canvas,
                cx = w * 0.90f,
                cy = h * 0.18f,
                radius = minDim * 0.70f * expand,
                pxPerDp = pxPerDp,
                palette = mainPalette,
                rayCount = 20,
                seed = 9201 + step * 13,
                intensity = power
            )
            drawFireworkBurst(
                canvas = canvas,
                cx = w * 0.05f,
                cy = h * 0.12f,
                radius = minDim * 0.64f * expand,
                pxPerDp = pxPerDp,
                palette = if (isFullDay) PALETTE_EMERALD_GOLD else PALETTE_GOLD_TEAL,
                rayCount = 18,
                seed = 9202 + step * 17,
                intensity = power * 0.96f
            )
            if (isFullDay) {
                drawTopCrestGlow(canvas, w.toFloat(), h.toFloat(), power)
                drawFireworkBurst(
                    canvas = canvas,
                    cx = w * 0.50f,
                    cy = h * 0.12f,
                    radius = minDim * 0.62f * expand,
                    pxPerDp = pxPerDp,
                    palette = PALETTE_EMERALD_GOLD,
                    rayCount = 20,
                    seed = 9203 + step * 23,
                    intensity = power * 0.92f
                )
            }
            drawAmbientEdgeSparks(canvas, w.toFloat(), h.toFloat(), pxPerDp, isCompact = true, seed = 9250 + step * 37, extraCount = 10)
        }

        canvas.restore()
        return bmp
    }

    private fun drawTopCrestGlow(canvas: Canvas, w: Float, h: Float, power: Float) {
        val alphaTop = (125 * power).toInt().coerceIn(40, 145)
        val alphaMid = (75 * power).toInt().coerceIn(20, 95)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                0f, 0f, w, 0f,
                intArrayOf(
                    Color.argb(alphaMid, 52, 211, 153),   // #34D399
                    Color.argb(alphaTop, 253, 224, 71),   // #FDE047
                    Color.argb(alphaTop, 52, 211, 153),   // #34D399
                    Color.argb(alphaMid, 253, 224, 71)    // #FDE047
                ),
                floatArrayOf(0f, 0.35f, 0.68f, 1f),
                Shader.TileMode.CLAMP
            )
            maskFilter = BlurMaskFilter((h * 0.14f).coerceAtLeast(6f), BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawRect(0f, 0f, w, h * 0.19f, paint)
    }

    private fun drawFireworkBurst(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        pxPerDp: Float,
        palette: BurstPalette,
        rayCount: Int,
        seed: Int,
        intensity: Float
    ) {
        if (radius <= 2f || intensity <= 0.05f) return
        val rng = Random(seed)

        // 1) Poswiata wybuchu (RadialGradient, 35-45% alpha w szczycie)
        val auraRadius = radius * 1.18f
        val auraAlpha = (115 * intensity).toInt().coerceIn(40, 138)
        val midAlpha = (64 * intensity).toInt().coerceIn(22, 82)
        val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                cx, cy, auraRadius.coerceAtLeast(4f),
                intArrayOf(
                    withAlpha(palette.glowColor, auraAlpha),
                    withAlpha(palette.outerColor, midAlpha),
                    withAlpha(palette.glowColor, 0)
                ),
                floatArrayOf(0f, 0.46f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, auraRadius, auraPaint)

        // 2) Promienie z ogonem i lekkim opadaniem grawitacyjnym (zewnetrzny + wewnetrzny pierscien)
        val outerWidthPx = (2.15f * pxPerDp).coerceAtLeast(1.7f)
        val rayBlurPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = outerWidthPx * 2.1f
            maskFilter = BlurMaskFilter((2.3f * pxPerDp).coerceAtLeast(1.6f), BlurMaskFilter.Blur.NORMAL)
        }
        val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        val sparkGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        val path = Path()

        for (i in 0 until rayCount) {
            val angle = (2.0 * Math.PI * i / rayCount) + (rng.nextDouble() - 0.5) * 0.14
            val len = radius * (0.64f + rng.nextFloat() * 0.40f)
            val startFrac = 0.14f + rng.nextFloat() * 0.08f
            val sx = cx + (cos(angle) * len * startFrac).toFloat()
            val sy = cy + (sin(angle) * len * startFrac).toFloat()
            val droop = radius * (0.08f + rng.nextFloat() * 0.09f)
            val ex = cx + (cos(angle) * len).toFloat()
            val ey = cy + (sin(angle) * len).toFloat() + droop
            val ctrlX = (sx + ex) * 0.5f
            val ctrlY = (sy + ey) * 0.5f - droop * 0.35f

            val isAlt = (i % 3 == 1)
            val rayColor = if (isAlt) palette.innerColor else palette.outerColor
            val tipAlpha = ((218 + rng.nextInt(30)) * intensity).toInt().coerceIn(85, 248)
            val startAlpha = (45 * intensity).toInt().coerceIn(18, 66)

            path.reset()
            path.moveTo(sx, sy)
            path.quadTo(ctrlX, ctrlY, ex, ey)

            rayBlurPaint.shader = LinearGradient(
                sx, sy, ex, ey,
                withAlpha(rayColor, (startAlpha * 0.4f).toInt()),
                withAlpha(rayColor, (tipAlpha * 0.46f).toInt()),
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(path, rayBlurPaint)

            rayPaint.strokeWidth = outerWidthPx * (0.85f + rng.nextFloat() * 0.30f)
            rayPaint.shader = LinearGradient(
                sx, sy, ex, ey,
                intArrayOf(
                    withAlpha(rayColor, startAlpha),
                    withAlpha(rayColor, (tipAlpha * 0.80f).toInt()),
                    withAlpha(palette.tipCoreColor, tipAlpha)
                ),
                floatArrayOf(0f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(path, rayPaint)

            // 3a) Swiecaca iskra na czubku kazdego promienia
            val tipR = (1.85f + rng.nextFloat() * 1.0f) * pxPerDp
            val tipHaloR = tipR * 2.8f
            sparkGlowPaint.shader = RadialGradient(
                ex, ey, tipHaloR.coerceAtLeast(2f),
                intArrayOf(
                    withAlpha(palette.tipCoreColor, tipAlpha),
                    withAlpha(rayColor, (tipAlpha * 0.62f).toInt()),
                    withAlpha(rayColor, 0)
                ),
                floatArrayOf(0f, 0.38f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(ex, ey, tipHaloR, sparkGlowPaint)
        }

        // Wewnetrzny pierscien krotszych promieni
        val innerCount = (rayCount * 0.58f).toInt().coerceAtLeast(10)
        for (i in 0 until innerCount) {
            val angle = (2.0 * Math.PI * i / innerCount) + 0.16 + (rng.nextDouble() - 0.5) * 0.16
            val len = radius * (0.34f + rng.nextFloat() * 0.22f)
            val sx = cx + (cos(angle) * len * 0.22f).toFloat()
            val sy = cy + (sin(angle) * len * 0.22f).toFloat()
            val droop = radius * 0.04f
            val ex = cx + (cos(angle) * len).toFloat()
            val ey = cy + (sin(angle) * len).toFloat() + droop
            val tipAlpha = (205 * intensity).toInt().coerceIn(75, 238)

            path.reset()
            path.moveTo(sx, sy)
            path.quadTo((sx + ex) * 0.5f, (sy + ey) * 0.5f - droop * 0.3f, ex, ey)

            rayPaint.strokeWidth = (1.5f * pxPerDp).coerceAtLeast(1.2f)
            rayPaint.shader = LinearGradient(
                sx, sy, ex, ey,
                withAlpha(palette.innerColor, (34 * intensity).toInt().coerceIn(12, 55)),
                withAlpha(palette.tipCoreColor, tipAlpha),
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(path, rayPaint)

            val innerTipR = (2.3f * pxPerDp).coerceAtLeast(2f)
            sparkGlowPaint.shader = RadialGradient(
                ex, ey, innerTipR,
                intArrayOf(
                    withAlpha(palette.tipCoreColor, tipAlpha),
                    withAlpha(palette.innerColor, (tipAlpha * 0.55f).toInt()),
                    withAlpha(palette.innerColor, 0)
                ),
                floatArrayOf(0f, 0.42f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(ex, ey, innerTipR, sparkGlowPaint)
        }

        // 3b) Rozsypany pyl iskier (bokeh) wokol rozblysku
        for (i in 0 until 14) {
            val ang = rng.nextDouble() * 2.0 * Math.PI
            val dist = radius * (0.42f + rng.nextFloat() * 0.78f)
            val dx = cx + (cos(ang) * dist).toFloat()
            val dy = cy + (sin(ang) * dist).toFloat() + radius * 0.05f
            val dustR = (1.7f + rng.nextFloat() * 2.0f) * pxPerDp
            val col = if (rng.nextFloat() < 0.7f) palette.outerColor else palette.innerColor
            val da = ((125 + rng.nextInt(95)) * intensity).toInt().coerceIn(45, 230)
            sparkGlowPaint.shader = RadialGradient(
                dx, dy, dustR.coerceAtLeast(2f),
                intArrayOf(
                    withAlpha(palette.tipCoreColor, da),
                    withAlpha(col, (da * 0.55f).toInt()),
                    withAlpha(col, 0)
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(dx, dy, dustR, sparkGlowPaint)
        }

        // 4) Jasny blysk w centrum rozblysku
        val coreR = (radius * 0.22f).coerceAtLeast(5f * pxPerDp)
        val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                cx, cy, coreR,
                intArrayOf(
                    Color.argb((235 * intensity).toInt().coerceIn(95, 250), 255, 253, 240),
                    withAlpha(palette.glowColor, (155 * intensity).toInt().coerceIn(55, 185)),
                    withAlpha(palette.glowColor, 0)
                ),
                floatArrayOf(0f, 0.38f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, coreR, corePaint)
    }

    private fun drawAmbientEdgeSparks(
        canvas: Canvas,
        w: Float,
        h: Float,
        pxPerDp: Float,
        isCompact: Boolean,
        seed: Int,
        extraCount: Int = 0
    ) {
        val rng = Random(seed)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val count = (if (isCompact) 14 else 20) + extraCount
        for (i in 0 until count) {
            val zone = i % 4
            val sx: Float
            val sy: Float
            when (zone) {
                0, 1 -> {
                    sx = w * (0.12f + rng.nextFloat() * 0.78f)
                    sy = h * (0.03f + rng.nextFloat() * (if (isCompact) 0.24f else 0.14f))
                }
                2 -> {
                    sx = w * (0.015f + rng.nextFloat() * 0.06f)
                    sy = h * (0.18f + rng.nextFloat() * 0.68f)
                }
                else -> {
                    sx = w * (0.925f + rng.nextFloat() * 0.06f)
                    sy = h * (0.18f + rng.nextFloat() * 0.68f)
                }
            }
            val isTeal = rng.nextFloat() < 0.24f
            val baseCol = if (isTeal) Color.parseColor("#2DD4BF") else Color.parseColor("#FFD166")
            val coreCol = if (isTeal) Color.parseColor("#CCFBF1") else Color.parseColor("#FFFBEB")
            val r = (1.6f + rng.nextFloat() * 2.0f) * pxPerDp
            val alpha = 125 + rng.nextInt(105)
            paint.shader = RadialGradient(
                sx, sy, r.coerceAtLeast(2f),
                intArrayOf(
                    withAlpha(coreCol, alpha),
                    withAlpha(baseCol, (alpha * 0.52f).toInt()),
                    withAlpha(baseCol, 0)
                ),
                floatArrayOf(0f, 0.42f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(sx, sy, r, paint)
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }
}
