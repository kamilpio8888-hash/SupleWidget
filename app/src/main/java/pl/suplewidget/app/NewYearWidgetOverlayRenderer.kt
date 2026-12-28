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
 * Renderer bogatych, swietlistych fajerwerkow noworocznych oraz 2-warstwowej szampansko-zlotej
 * ramki na Canvasie (Bitmap dla RemoteViews widgetow 4x2 i 4x1).
 *
 * Kazdy rozblysk sklada sie z 4 warstw:
 * 1) Poswiata wybuchu (RadialGradient) rozswietlajaca ciemne szklo,
 * 2) 16-22 promienie z gradientem (wewnetrzny + zewnetrzny pierscien) i grawitacyjnym ugieciem,
 * 3) Swiecace iskry na koncach promieni + drobny pyl bokeh wokol wybuchu,
 * 4) Jasny blysk w centrum rozblysku.
 */
object NewYearWidgetOverlayRenderer {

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

    /**
     * Wyznacza optymalny rozmiar bitmapy (w pikselach) skalowany pod density,
     * zachowujac ostrosc i bezpieczny limit pamieci IPC RemoteViews.
     */
    internal fun computeBitmapSizePx(
        widthDp: Int,
        heightDp: Int,
        density: Float,
        isCompact: Boolean
    ): Pair<Int, Int> {
        val safeW = widthDp.coerceIn(140, 520).toFloat()
        val safeH = heightDp.coerceIn(52, 420).toFloat()
        val maxLongSide = if (isCompact) 440f else 384f
        val targetScale = density.coerceIn(1.25f, 2.5f)
        val rawW = safeW * targetScale
        val rawH = safeH * targetScale
        val fitScale = min(1f, maxLongSide / maxOf(rawW, rawH))
        val pxW = (rawW * fitScale).toInt().coerceIn(160, maxLongSide.toInt())
        val pxH = (rawH * fitScale).toInt().coerceIn(72, maxLongSide.toInt())
        return Pair(pxW, pxH)
    }

    /**
     * Warstwa tla (pod kartami widgetu): poswiaty i wyraziste 4-warstwowe rozblyski fajerwerkow
     * w naroznikach oraz rozsiane swietliste iskierki w gornym pasie i przy krawedziach bocznych.
     */
    fun renderBackgroundBitmap(
        context: Context,
        widthDp: Int,
        heightDp: Int,
        isCompact: Boolean = false
    ): Bitmap {
        val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
        val (w, h) = computeBitmapSizePx(widthDp, heightDp, density, isCompact)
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
        if (!isCompact) {
            // 1) Duzy zloto-bursztynowy rozblysk w prawym gornym narozniku i wzdluz gornej prawej krawedzi
            drawFireworkBurst(
                canvas = canvas,
                cx = w * 0.855f,
                cy = h * 0.145f,
                radius = minDim * 0.42f,
                pxPerDp = pxPerDp,
                palette = PALETTE_GOLD_AMBER,
                rayCount = 22,
                seed = 8501,
                intensity = 1.0f
            )
            // 2) Sredni zloto-turkusowy rozblysk w lewym gornym narozniku przy gornej krawedzi
            drawFireworkBurst(
                canvas = canvas,
                cx = w * 0.145f,
                cy = h * 0.135f,
                radius = minDim * 0.34f,
                pxPerDp = pxPerDp,
                palette = PALETTE_GOLD_TEAL,
                rayCount = 19,
                seed = 8502,
                intensity = 0.94f
            )
            // 3) Wyrazny akcent rozblysku i zlotych iskier w prawym dolnym narozniku
            drawFireworkBurst(
                canvas = canvas,
                cx = w * 0.895f,
                cy = h * 0.885f,
                radius = minDim * 0.28f,
                pxPerDp = pxPerDp,
                palette = PALETTE_CHAMPAGNE,
                rayCount = 17,
                seed = 8503,
                intensity = 0.86f
            )
            // 4) Subtelniejszy akcent w lewym dolnym narozniku
            drawFireworkBurst(
                canvas = canvas,
                cx = w * 0.095f,
                cy = h * 0.895f,
                radius = minDim * 0.23f,
                pxPerDp = pxPerDp,
                palette = PALETTE_GOLD_TEAL,
                rayCount = 16,
                seed = 8504,
                intensity = 0.78f
            )
            // 5) Rozrzucone swiecace zlote iskierki w gornym pasie i wzdluz krawedzi bocznych
            drawAmbientEdgeSparks(canvas, w.toFloat(), h.toFloat(), pxPerDp, isCompact = false, seed = 8505)
        } else {
            // Proporcjonalnie wyraziste rozblyski dla widgetu kompaktowego 4x1
            drawFireworkBurst(
                canvas = canvas,
                cx = w * 0.885f,
                cy = h * 0.22f,
                radius = minDim * 0.64f,
                pxPerDp = pxPerDp,
                palette = PALETTE_GOLD_AMBER,
                rayCount = 18,
                seed = 8601,
                intensity = 0.98f
            )
            drawFireworkBurst(
                canvas = canvas,
                cx = w * 0.105f,
                cy = h * 0.20f,
                radius = minDim * 0.56f,
                pxPerDp = pxPerDp,
                palette = PALETTE_GOLD_TEAL,
                rayCount = 17,
                seed = 8602,
                intensity = 0.92f
            )
            drawFireworkBurst(
                canvas = canvas,
                cx = w * 0.925f,
                cy = h * 0.85f,
                radius = minDim * 0.42f,
                pxPerDp = pxPerDp,
                palette = PALETTE_CHAMPAGNE,
                rayCount = 16,
                seed = 8603,
                intensity = 0.82f
            )
            drawAmbientEdgeSparks(canvas, w.toFloat(), h.toFloat(), pxPerDp, isCompact = true, seed = 8604)
        }

        canvas.restore()
        return bmp
    }

    /**
     * Cienka warstwa wierzchnia (foreground overlay) przy samych krawedziach i naroznikach:
     * 2-warstwowa swiecaca szampansko-zlota ramka (miekki blask ~4.5 dp + ostry gradientowy rant
     * #FFF3B0 -> #F5C542 -> #C88A20) oraz drobne swietliste iskry przy samym obramowaniu.
     * Cale wnetrze widgetu pozostaje w 100% przezroczyste.
     */
    fun renderForegroundBitmap(
        context: Context,
        widthDp: Int,
        heightDp: Int,
        isCompact: Boolean = false
    ): Bitmap {
        val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
        val (w, h) = computeBitmapSizePx(widthDp, heightDp, density, isCompact)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val pxPerDp = w / widthDp.coerceIn(140, 520).toFloat()
        val cornerPx = 24f * pxPerDp

        val outerRect = RectF(0f, 0f, w.toFloat(), h.toFloat())
        val clipPath = Path().apply {
            addRoundRect(outerRect, cornerPx, cornerPx, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clipPath)

        // Warstwa 1 ramki: miekki zloty blask ~4.5 dp wzdluz obramowania
        val glowStrokePx = (4.6f * pxPerDp).coerceAtLeast(3.5f)
        val glowInset = glowStrokePx * 0.35f
        val glowRect = RectF(glowInset, glowInset, w - glowInset, h - glowInset)
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = glowStrokePx
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(
                    Color.argb(135, 255, 243, 176), // #FFF3B0
                    Color.argb(120, 245, 197, 66),  // #F5C542
                    Color.argb(95, 200, 138, 32)    // #C88A20
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
            maskFilter = BlurMaskFilter((3.4f * pxPerDp).coerceAtLeast(2.2f), BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawRoundRect(glowRect, (cornerPx - glowInset).coerceAtLeast(4f), (cornerPx - glowInset).coerceAtLeast(4f), glowPaint)

        // Warstwa 2 ramki: ostry, czysty gradientowy rant #FFF3B0 -> #F5C542 -> #C88A20
        val sharpStrokePx = (1.65f * pxPerDp).coerceAtLeast(1.5f)
        val sharpInset = sharpStrokePx * 0.55f
        val sharpRect = RectF(sharpInset, sharpInset, w - sharpInset, h - sharpInset)
        val sharpPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = sharpStrokePx
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(
                    Color.parseColor("#FFF3B0"),
                    Color.parseColor("#F5C542"),
                    Color.parseColor("#C88A20")
                ),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(sharpRect, (cornerPx - sharpInset).coerceAtLeast(4f), (cornerPx - sharpInset).coerceAtLeast(4f), sharpPaint)

        // Drobne swietliste iskry i mikro-gwiazdki blasku przy samej krawedzi i w naroznikach
        drawForegroundRimSparks(canvas, w.toFloat(), h.toFloat(), pxPerDp, isCompact)

        canvas.restore()
        return bmp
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
        val rng = Random(seed)

        // -----------------------------------------------------------------
        // WARSTWA 1: Miekka swietlista poswiata wybuchu (RadialGradient, 38-45% alpha)
        // -----------------------------------------------------------------
        val auraRadius = radius * 1.18f
        val auraAlpha = (112 * intensity).toInt().coerceIn(55, 122) // ~42%
        val midAlpha = (64 * intensity).toInt().coerceIn(30, 74)
        val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                cx, cy, auraRadius.coerceAtLeast(4f),
                intArrayOf(
                    withAlpha(palette.glowColor, auraAlpha),
                    withAlpha(palette.outerColor, midAlpha),
                    withAlpha(palette.glowColor, 0)
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, auraRadius, auraPaint)

        // -----------------------------------------------------------------
        // WARSTWA 2: Promienie z ogonem i grawitacyjnym ugieciem (zewnetrzny + wewnetrzny pierscien)
        // -----------------------------------------------------------------
        val outerWidthPx = (2.15f * pxPerDp).coerceAtLeast(1.9f)
        val rayBlurPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = outerWidthPx * 2.15f
            maskFilter = BlurMaskFilter((2.4f * pxPerDp).coerceAtLeast(1.8f), BlurMaskFilter.Blur.NORMAL)
        }
        val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        val sparkGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        val path = Path()

        // Zewnetrzny pierscien (16-22 dlugich promieni z lekkim opadaniem grawitacyjnym)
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
            val tipAlpha = ((218 + rng.nextInt(30)) * intensity).toInt().coerceIn(165, 245) // ~85-95%
            val startAlpha = (45 * intensity).toInt().coerceIn(22, 60)

            path.reset()
            path.moveTo(sx, sy)
            path.quadTo(ctrlX, ctrlY, ex, ey)

            // Miekki blask pod promieniem
            rayBlurPaint.shader = LinearGradient(
                sx, sy, ex, ey,
                withAlpha(rayColor, (startAlpha * 0.4f).toInt()),
                withAlpha(rayColor, (tipAlpha * 0.45f).toInt()),
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(path, rayBlurPaint)

            // Wlasciwy promien z gradientem od delikatnego srodka do jasnej koncowki
            rayPaint.strokeWidth = outerWidthPx * (0.85f + rng.nextFloat() * 0.32f)
            rayPaint.shader = LinearGradient(
                sx, sy, ex, ey,
                intArrayOf(
                    withAlpha(rayColor, startAlpha),
                    withAlpha(rayColor, (tipAlpha * 0.78f).toInt()),
                    withAlpha(palette.tipCoreColor, tipAlpha)
                ),
                floatArrayOf(0f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(path, rayPaint)

            // -----------------------------------------------------------------
            // WARSTWA 3a: Swiecaca iskra na czubku kazdego promienia (rdzen + poswiata)
            // -----------------------------------------------------------------
            val tipR = (1.85f + rng.nextFloat() * 1.05f) * pxPerDp
            val tipHaloR = tipR * 2.85f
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

        // Wewnetrzny pierscien krotszych, gestszych promieni dla glebi rozblysku
        val innerCount = (rayCount * 0.6f).toInt().coerceAtLeast(10)
        for (i in 0 until innerCount) {
            val angle = (2.0 * Math.PI * i / innerCount) + 0.16 + (rng.nextDouble() - 0.5) * 0.16
            val len = radius * (0.34f + rng.nextFloat() * 0.22f)
            val sx = cx + (cos(angle) * len * 0.22f).toFloat()
            val sy = cy + (sin(angle) * len * 0.22f).toFloat()
            val droop = radius * 0.04f
            val ex = cx + (cos(angle) * len).toFloat()
            val ey = cy + (sin(angle) * len).toFloat() + droop
            val tipAlpha = (205 * intensity).toInt().coerceIn(145, 232)

            path.reset()
            path.moveTo(sx, sy)
            path.quadTo((sx + ex) * 0.5f, (sy + ey) * 0.5f - droop * 0.3f, ex, ey)

            rayPaint.strokeWidth = (1.55f * pxPerDp).coerceAtLeast(1.3f)
            rayPaint.shader = LinearGradient(
                sx, sy, ex, ey,
                withAlpha(palette.innerColor, 35),
                withAlpha(palette.tipCoreColor, tipAlpha),
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(path, rayPaint)

            val innerTipR = (2.4f * pxPerDp).coerceAtLeast(2f)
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

        // -----------------------------------------------------------------
        // WARSTWA 3b: Kilkanascie rozsypanych iskier (bokeh / pyl) wokol wybuchu
        // -----------------------------------------------------------------
        val dustCount = 16
        for (i in 0 until dustCount) {
            val ang = rng.nextDouble() * 2.0 * Math.PI
            val dist = radius * (0.42f + rng.nextFloat() * 0.78f)
            val dx = cx + (cos(ang) * dist).toFloat()
            val dy = cy + (sin(ang) * dist).toFloat() + radius * 0.05f
            val dustR = (1.8f + rng.nextFloat() * 2.2f) * pxPerDp
            val col = if (rng.nextFloat() < 0.7f) palette.outerColor else palette.innerColor
            val da = ((125 + rng.nextInt(95)) * intensity).toInt().coerceIn(75, 220)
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

        // -----------------------------------------------------------------
        // WARSTWA 4: Jasny blysk w centrum rozblysku
        // -----------------------------------------------------------------
        val coreR = (radius * 0.23f).coerceAtLeast(6f * pxPerDp)
        val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                cx, cy, coreR,
                intArrayOf(
                    Color.argb((235 * intensity).toInt().coerceIn(180, 245), 255, 253, 240),
                    withAlpha(palette.glowColor, (155 * intensity).toInt().coerceIn(100, 175)),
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
        seed: Int
    ) {
        val rng = Random(seed)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val count = if (isCompact) 14 else 22
        for (i in 0 until count) {
            val zone = i % 4
            val sx: Float
            val sy: Float
            when (zone) {
                0, 1 -> {
                    // Gorny pas wzdluz belki naglowka
                    sx = w * (0.12f + rng.nextFloat() * 0.76f)
                    sy = h * (0.04f + rng.nextFloat() * (if (isCompact) 0.24f else 0.15f))
                }
                2 -> {
                    // Lewa krawedz boczna
                    sx = w * (0.02f + rng.nextFloat() * 0.07f)
                    sy = h * (0.20f + rng.nextFloat() * 0.65f)
                }
                else -> {
                    // Prawa krawedz boczna
                    sx = w * (0.91f + rng.nextFloat() * 0.07f)
                    sy = h * (0.20f + rng.nextFloat() * 0.65f)
                }
            }
            val isTeal = rng.nextFloat() < 0.22f
            val baseCol = if (isTeal) Color.parseColor("#2DD4BF") else Color.parseColor("#FFD166")
            val coreCol = if (isTeal) Color.parseColor("#CCFBF1") else Color.parseColor("#FFFBEB")
            val r = (1.6f + rng.nextFloat() * 2.0f) * pxPerDp
            val alpha = 120 + rng.nextInt(95)
            paint.shader = RadialGradient(
                sx, sy, r.coerceAtLeast(2f),
                intArrayOf(
                    withAlpha(coreCol, alpha),
                    withAlpha(baseCol, (alpha * 0.5f).toInt()),
                    withAlpha(baseCol, 0)
                ),
                floatArrayOf(0f, 0.42f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(sx, sy, r, paint)
        }
    }

    private fun drawForegroundRimSparks(
        canvas: Canvas,
        w: Float,
        h: Float,
        pxPerDp: Float,
        isCompact: Boolean
    ) {
        // Punkty swietlistych iskier i mikro-glintow wylacznie przy samej krawedzi (nie zakrywaja tresci)
        val glints = if (!isCompact) {
            listOf(
                Triple(w * 0.94f, h * 0.07f, 5.4f),
                Triple(w * 0.87f, h * 0.032f, 3.6f),
                Triple(w * 0.968f, h * 0.17f, 3.4f),
                Triple(w * 0.06f, h * 0.07f, 4.6f),
                Triple(w * 0.13f, h * 0.032f, 3.0f),
                Triple(w * 0.945f, h * 0.935f, 4.4f),
                Triple(w * 0.055f, h * 0.935f, 3.8f),
                Triple(w * 0.52f, h * 0.025f, 3.0f)
            )
        } else {
            listOf(
                Triple(w * 0.955f, h * 0.13f, 4.8f),
                Triple(w * 0.89f, h * 0.06f, 3.2f),
                Triple(w * 0.045f, h * 0.13f, 4.2f),
                Triple(w * 0.955f, h * 0.88f, 3.8f),
                Triple(w * 0.045f, h * 0.88f, 3.4f)
            )
        }

        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val crossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            color = Color.argb(225, 255, 251, 235)
        }

        glints.forEachIndexed { idx, (gx, gy, sizeDp) ->
            val r = sizeDp * pxPerDp
            val isTeal = idx == 3 || idx == 6
            val col = if (isTeal) Color.parseColor("#2DD4BF") else Color.parseColor("#FFD166")
            val core = if (isTeal) Color.parseColor("#CCFBF1") else Color.parseColor("#FFFBEB")

            glowPaint.shader = RadialGradient(
                gx, gy, r.coerceAtLeast(2f),
                intArrayOf(
                    withAlpha(core, 225),
                    withAlpha(col, 130),
                    withAlpha(col, 0)
                ),
                floatArrayOf(0f, 0.36f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(gx, gy, r, glowPaint)

            // Delikatny 4-ramienny blysk gwiazdkowy na najwiekszych blyskach w naroznikach
            if (sizeDp >= 4.2f) {
                crossPaint.strokeWidth = (1.1f * pxPerDp).coerceAtLeast(1f)
                val arm = r * 0.72f
                canvas.drawLine(gx - arm, gy, gx + arm, gy, crossPaint)
                canvas.drawLine(gx, gy - arm, gx, gy + arm, crossPaint)
            }
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }
}
