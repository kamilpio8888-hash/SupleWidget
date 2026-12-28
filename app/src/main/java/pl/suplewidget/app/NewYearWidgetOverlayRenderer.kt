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
 * Renderer 6-klatkowej, sekwencyjnej choreografii fajerwerkow noworocznych dla ViewFlippera
 * widgetow 4x2 i 4x1 oraz 4-klatkowej sekwencji celebracyjnej po odhaczeniu dawki z widgetu.
 *
 * Kazdy naroznik przechodzi pelny 3-etapowy cykl zycia (Zalazek -> Pelny rozblysk -> Opadajace iskry)
 * i calkowicie gasnie na 3 kolejne klatki, dajac wrazenie prawdziwych, odpalanych po kolei fajerwerkow.
 *
 * Twardy limit pamieci IPC RemoteViews / One UI:
 * - 4x2: <= 220x110 px (6 klatek x 220 x 110 x 4 B = max 580 800 B ~ 567 KB)
 * - 4x1: <= 220x55 px  (6 klatek x 220 x 55 x 4 B  = max 290 400 B ~ 284 KB)
 */
object NewYearWidgetOverlayRenderer {

    const val LOOP_FRAME_COUNT = 6
    const val CELEBRATION_STEP_COUNT = 4

    const val MAX_FULL_FRAME_WIDTH_PX = 220
    const val MAX_FULL_FRAME_HEIGHT_PX = 110
    const val MAX_COMPACT_FRAME_WIDTH_PX = 220
    const val MAX_COMPACT_FRAME_HEIGHT_PX = 55

    enum class FireworkStage {
        SILENT,
        IGNITION,
        FULL_BURST,
        WILLOW_FALLOUT
    }

    enum class WidgetCorner {
        TOP_RIGHT,
        TOP_LEFT,
        BOTTOM_RIGHT,
        BOTTOM_LEFT
    }

    private data class BurstPalette(
        val glowColor: Int,
        val outerColor: Int,
        val innerColor: Int,
        val tipCoreColor: Int
    )

    // Fajerwerk A — prawy gorny rog: duzy zloto-szampanski (#FFF3B0 / #F5C542)
    private val PALETTE_A_GOLD_CHAMPAGNE = BurstPalette(
        glowColor = Color.parseColor("#F5C542"),
        outerColor = Color.parseColor("#FFF3B0"),
        innerColor = Color.parseColor("#F5C542"),
        tipCoreColor = Color.parseColor("#FFFBEB")
    )

    // Fajerwerk B — lewy gorny naroznik: turkusowo-zloty (#2DD4BF / #FDE68A)
    private val PALETTE_B_TEAL_GOLD = BurstPalette(
        glowColor = Color.parseColor("#2DD4BF"),
        outerColor = Color.parseColor("#2DD4BF"),
        innerColor = Color.parseColor("#FDE68A"),
        tipCoreColor = Color.parseColor("#CCFBF1")
    )

    // Fajerwerk C — prawy dolny naroznik przy „Pn”: cieply bursztynowo-zloty (#FBBF24)
    private val PALETTE_C_AMBER_GOLD = BurstPalette(
        glowColor = Color.parseColor("#FBBF24"),
        outerColor = Color.parseColor("#FBBF24"),
        innerColor = Color.parseColor("#F59E0B"),
        tipCoreColor = Color.parseColor("#FEF3C7")
    )

    // Fajerwerk D — lewy dolny naroznik przy „Wt”: mniejszy szampansko-turkusowy
    private val PALETTE_D_CHAMPAGNE_TEAL = BurstPalette(
        glowColor = Color.parseColor("#2DD4BF"),
        outerColor = Color.parseColor("#FFF3B0"),
        innerColor = Color.parseColor("#2DD4BF"),
        tipCoreColor = Color.parseColor("#ECFDF5")
    )

    // Finalowy akcent 100% dnia — zloto-szmaragdowy
    private val PALETTE_EMERALD_GOLD = BurstPalette(
        glowColor = Color.parseColor("#34D399"),
        outerColor = Color.parseColor("#FDE047"),
        innerColor = Color.parseColor("#34D399"),
        tipCoreColor = Color.parseColor("#ECFDF5")
    )

    /**
     * Wyznacza etap cyklu zycia danego naroznika w klatce 0..5 (klatki 1..6):
     * - A (TOP_RIGHT):    1=Zalazek, 2=Rozblysk, 3=Opadanie, 4..6=Cisza
     * - B (TOP_LEFT):     3=Zalazek, 4=Rozblysk, 5=Opadanie, 6,1,2=Cisza
     * - C (BOTTOM_RIGHT): 4=Zalazek, 5=Rozblysk, 6=Opadanie, 1..3=Cisza
     * - D (BOTTOM_LEFT):  5=Zalazek, 6=Rozblysk, 1=Opadanie, 2..4=Cisza
     */
    internal fun resolveCornerStage(corner: WidgetCorner, frameIndex: Int): FireworkStage {
        val phase = frameIndex.mod(LOOP_FRAME_COUNT)
        val startPhase = when (corner) {
            WidgetCorner.TOP_RIGHT -> 0    // klatka 1
            WidgetCorner.TOP_LEFT -> 2     // klatka 3
            WidgetCorner.BOTTOM_RIGHT -> 3 // klatka 4
            WidgetCorner.BOTTOM_LEFT -> 4  // klatka 5
        }
        return when ((phase - startPhase).mod(LOOP_FRAME_COUNT)) {
            0 -> FireworkStage.IGNITION
            1 -> FireworkStage.FULL_BURST
            2 -> FireworkStage.WILLOW_FALLOUT
            else -> FireworkStage.SILENT
        }
    }

    /**
     * Wyznacza twardo ograniczony rozmiar pojedynczej klatki ViewFlippera:
     * - 4x2: <= 220x110 px
     * - 4x1: <= 220x55 px
     * Chroni przed TransactionTooLargeException / „Blad ladowania widgetu” w RemoteViews / One UI.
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
        val pxW = (safeW * scale).toInt().coerceIn(96, maxW.toInt())
        val pxH = (safeH * scale).toInt().coerceIn(36, maxH.toInt())
        return Pair(pxW, pxH)
    }

    internal fun computeTotalLoopFramesBytes(
        widthDp: Int,
        heightDp: Int,
        isCompact: Boolean
    ): Long {
        val (w, h) = computeLoopFrameSizePx(widthDp, heightDp, isCompact)
        return LOOP_FRAME_COUNT.toLong() * w.toLong() * h.toLong() * 4L
    }

    /**
     * Generuje dokladnie 6 sekwencyjnych klatek fajerwerkow dla ViewFlippera (faza 0..5).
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

        val stageA = resolveCornerStage(WidgetCorner.TOP_RIGHT, phase)
        val stageB = resolveCornerStage(WidgetCorner.TOP_LEFT, phase)
        val stageC = resolveCornerStage(WidgetCorner.BOTTOM_RIGHT, phase)
        val stageD = resolveCornerStage(WidgetCorner.BOTTOM_LEFT, phase)

        if (!isCompact) {
            // Fajerwerk A — prawy gorny rog (duzy zloto-szampanski)
            drawStageForCorner(
                canvas = canvas,
                stage = stageA,
                cx = w * 0.885f,
                cy = h * 0.135f,
                radius = minDim * 0.45f,
                pxPerDp = pxPerDp,
                palette = PALETTE_A_GOLD_CHAMPAGNE,
                rayCount = 22,
                seed = 8701,
                intensity = 1.05f
            )
            // Fajerwerk B — lewy gorny naroznik (turkusowo-zloty, ciasno w rogu z dala od „Ter.:”/„Nast.:”)
            drawStageForCorner(
                canvas = canvas,
                stage = stageB,
                cx = w * 0.048f,
                cy = h * 0.052f,
                radius = minDim * 0.36f,
                pxPerDp = pxPerDp,
                palette = PALETTE_B_TEAL_GOLD,
                rayCount = 20,
                seed = 8702,
                intensity = 0.98f
            )
            // Fajerwerk C — prawy dolny naroznik przy „Pn” (cieply bursztynowo-zloty)
            drawStageForCorner(
                canvas = canvas,
                stage = stageC,
                cx = w * 0.915f,
                cy = h * 0.895f,
                radius = minDim * 0.33f,
                pxPerDp = pxPerDp,
                palette = PALETTE_C_AMBER_GOLD,
                rayCount = 19,
                seed = 8703,
                intensity = 0.96f
            )
            // Fajerwerk D — lewy dolny naroznik przy „Wt” (mniejszy szampansko-turkusowy)
            drawStageForCorner(
                canvas = canvas,
                stage = stageD,
                cx = w * 0.072f,
                cy = h * 0.900f,
                radius = minDim * 0.27f,
                pxPerDp = pxPerDp,
                palette = PALETTE_D_CHAMPAGNE_TEAL,
                rayCount = 18,
                seed = 8704,
                intensity = 0.90f
            )
            drawAmbientEdgeSparks(canvas, w.toFloat(), h.toFloat(), pxPerDp, isCompact = false, seed = 8720 + phase * 53)
        } else {
            // Widget 4x1 kompaktowy — ta sama 6-klatkowa sekwencyjna choreografia
            drawStageForCorner(
                canvas = canvas,
                stage = stageA,
                cx = w * 0.91f,
                cy = h * 0.17f,
                radius = minDim * 0.68f,
                pxPerDp = pxPerDp,
                palette = PALETTE_A_GOLD_CHAMPAGNE,
                rayCount = 20,
                seed = 8801,
                intensity = 1.05f
            )
            drawStageForCorner(
                canvas = canvas,
                stage = stageB,
                cx = w * 0.045f,
                cy = h * 0.10f,
                radius = minDim * 0.58f,
                pxPerDp = pxPerDp,
                palette = PALETTE_B_TEAL_GOLD,
                rayCount = 18,
                seed = 8802,
                intensity = 0.96f
            )
            drawStageForCorner(
                canvas = canvas,
                stage = stageC,
                cx = w * 0.92f,
                cy = h * 0.88f,
                radius = minDim * 0.50f,
                pxPerDp = pxPerDp,
                palette = PALETTE_C_AMBER_GOLD,
                rayCount = 18,
                seed = 8803,
                intensity = 0.92f
            )
            drawStageForCorner(
                canvas = canvas,
                stage = stageD,
                cx = w * 0.065f,
                cy = h * 0.88f,
                radius = minDim * 0.44f,
                pxPerDp = pxPerDp,
                palette = PALETTE_D_CHAMPAGNE_TEAL,
                rayCount = 18,
                seed = 8804,
                intensity = 0.86f
            )
            drawAmbientEdgeSparks(canvas, w.toFloat(), h.toFloat(), pxPerDp, isCompact = true, seed = 8820 + phase * 53)
        }

        canvas.restore()
        return bmp
    }

    /**
     * Dynamiczna 4-klatkowa sekwencja celebracyjna (~1.1 s, krok co ~280 ms) po odhaczeniu dawki z widgetu:
     * - step 0 (klatka 1): jasny blysk zaplonu w obu gornych naroznikach
     * - step 1 (klatka 2): duzy rownoczesny zloto-turkusowy rozblysk w obu gornych rogach (+ akcent 100% na gornej krawedzi)
     * - step 2 (klatka 3): opadajacy deszcz iskier wierzby
     * - step 3 (klatka 4): lagodne wygaszanie pylowego blasku przed powrotem do petli ViewFlipper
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
        val rightPal = if (isFullDay) PALETTE_EMERALD_GOLD else PALETTE_A_GOLD_CHAMPAGNE
        val leftPal = if (isFullDay) PALETTE_EMERALD_GOLD else PALETTE_B_TEAL_GOLD

        val trX = if (isCompact) w * 0.90f else w * 0.875f
        val trY = if (isCompact) h * 0.16f else h * 0.125f
        val trR = if (isCompact) minDim * 0.74f else minDim * 0.50f

        val tlX = if (isCompact) w * 0.050f else w * 0.052f
        val tlY = if (isCompact) h * 0.11f else h * 0.055f
        val tlR = if (isCompact) minDim * 0.66f else minDim * 0.43f

        when (step) {
            0 -> {
                // Klatka 1: jasny blysk zaplonu w obu gornych rogach
                drawIgnitionStage(canvas, trX, trY, trR * 1.18f, pxPerDp, rightPal, seed = 9301, intensity = 1.24f)
                drawIgnitionStage(canvas, tlX, tlY, tlR * 1.18f, pxPerDp, leftPal, seed = 9302, intensity = 1.20f)
                if (isFullDay) {
                    drawTopCrestGlow(canvas, w.toFloat(), h.toFloat(), power = 0.72f)
                    drawIgnitionStage(
                        canvas, w * 0.50f, if (isCompact) h * 0.12f else h * 0.075f,
                        trR * 1.05f, pxPerDp, PALETTE_EMERALD_GOLD, seed = 9303, intensity = 1.18f
                    )
                }
                drawAmbientEdgeSparks(canvas, w.toFloat(), h.toFloat(), pxPerDp, isCompact, seed = 9350, extraCount = 8)
            }
            1 -> {
                // Klatka 2: duzy rownoczesny zloto-turkusowy rozblysk w obu gornych rogach
                drawFullBurstStage(canvas, trX, trY, trR * 1.12f, pxPerDp, rightPal, rayCount = 24, seed = 9311, intensity = 1.24f)
                drawFullBurstStage(canvas, tlX, tlY, tlR * 1.12f, pxPerDp, leftPal, rayCount = 22, seed = 9312, intensity = 1.18f)
                if (isFullDay) {
                    drawTopCrestGlow(canvas, w.toFloat(), h.toFloat(), power = 1.20f)
                    drawFullBurstStage(
                        canvas, w * 0.50f, if (isCompact) h * 0.12f else h * 0.075f,
                        trR * 1.04f, pxPerDp, PALETTE_EMERALD_GOLD, rayCount = 22, seed = 9313, intensity = 1.16f
                    )
                }
                drawIgnitionStage(
                    canvas, w * 0.91f, h * 0.89f,
                    (if (isCompact) minDim * 0.46f else minDim * 0.30f),
                    pxPerDp, PALETTE_C_AMBER_GOLD, seed = 9314, intensity = 0.95f
                )
                drawAmbientEdgeSparks(canvas, w.toFloat(), h.toFloat(), pxPerDp, isCompact, seed = 9360, extraCount = 14)
            }
            2 -> {
                // Klatka 3: opadajacy deszcz iskier wierzby
                drawWillowFalloutStage(canvas, trX, trY, trR * 1.16f, pxPerDp, rightPal, rayCount = 22, seed = 9311, intensity = 1.16f)
                drawWillowFalloutStage(canvas, tlX, tlY, tlR * 1.14f, pxPerDp, leftPal, rayCount = 20, seed = 9312, intensity = 1.10f)
                if (isFullDay) {
                    drawTopCrestGlow(canvas, w.toFloat(), h.toFloat(), power = 0.88f)
                    drawWillowFalloutStage(
                        canvas, w * 0.50f, if (isCompact) h * 0.12f else h * 0.075f,
                        trR * 1.06f, pxPerDp, PALETTE_EMERALD_GOLD, rayCount = 20, seed = 9313, intensity = 1.08f
                    )
                }
                drawFullBurstStage(
                    canvas, w * 0.91f, h * 0.89f,
                    (if (isCompact) minDim * 0.46f else minDim * 0.30f),
                    pxPerDp, PALETTE_C_AMBER_GOLD, rayCount = 18, seed = 9314, intensity = 0.88f
                )
                drawAmbientEdgeSparks(canvas, w.toFloat(), h.toFloat(), pxPerDp, isCompact, seed = 9370, extraCount = 16)
            }
            else -> {
                // Klatka 4: delikatne wygaszanie przed powrotem do petli ViewFlipper
                drawWillowFalloutStage(canvas, trX, trY + trR * 0.08f, trR * 1.18f, pxPerDp, rightPal, rayCount = 18, seed = 9311, intensity = 0.48f)
                drawWillowFalloutStage(canvas, tlX, tlY + tlR * 0.08f, tlR * 1.16f, pxPerDp, leftPal, rayCount = 16, seed = 9312, intensity = 0.44f)
                if (isFullDay) {
                    drawTopCrestGlow(canvas, w.toFloat(), h.toFloat(), power = 0.42f)
                }
                drawAmbientEdgeSparks(canvas, w.toFloat(), h.toFloat(), pxPerDp, isCompact, seed = 9380, extraCount = 6)
            }
        }

        canvas.restore()
        return bmp
    }

    private fun drawStageForCorner(
        canvas: Canvas,
        stage: FireworkStage,
        cx: Float,
        cy: Float,
        radius: Float,
        pxPerDp: Float,
        palette: BurstPalette,
        rayCount: Int,
        seed: Int,
        intensity: Float
    ) {
        when (stage) {
            FireworkStage.SILENT -> return
            FireworkStage.IGNITION -> drawIgnitionStage(canvas, cx, cy, radius, pxPerDp, palette, seed, intensity)
            FireworkStage.FULL_BURST -> drawFullBurstStage(canvas, cx, cy, radius, pxPerDp, palette, rayCount, seed, intensity)
            FireworkStage.WILLOW_FALLOUT -> drawWillowFalloutStage(canvas, cx, cy, radius, pxPerDp, palette, rayCount, seed, intensity)
        }
    }

    /**
     * Etap 1 (Zalazek): maly, bardzo jasny punkt zaplonu z kilkoma krotkimi iskrami.
     */
    private fun drawIgnitionStage(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        pxPerDp: Float,
        palette: BurstPalette,
        seed: Int,
        intensity: Float
    ) {
        val rng = Random(seed + 101)

        // Zwarta, intensywna aureola zaplonu
        val haloR = (radius * 0.46f).coerceAtLeast(6f)
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                cx, cy, haloR,
                intArrayOf(
                    Color.argb((245 * intensity).toInt().coerceIn(130, 255), 255, 253, 242),
                    withAlpha(palette.glowColor, (168 * intensity).toInt().coerceIn(85, 210)),
                    withAlpha(palette.outerColor, (78 * intensity).toInt().coerceIn(30, 120)),
                    withAlpha(palette.glowColor, 0)
                ),
                floatArrayOf(0f, 0.28f, 0.62f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, haloR, haloPaint)

        // 7-9 krotkich, ostrych iskier zaplonowych
        val sparkCount = 8
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = (1.65f * pxPerDp).coerceAtLeast(1.25f)
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        for (i in 0 until sparkCount) {
            val ang = (2.0 * Math.PI * i / sparkCount) + (rng.nextDouble() - 0.5) * 0.28
            val len = radius * (0.18f + rng.nextFloat() * 0.16f)
            val sx = cx + (cos(ang) * len * 0.18f).toFloat()
            val sy = cy + (sin(ang) * len * 0.18f).toFloat()
            val ex = cx + (cos(ang) * len).toFloat()
            val ey = cy + (sin(ang) * len).toFloat()
            val col = if (i % 2 == 0) palette.outerColor else palette.innerColor
            val alpha = (232 * intensity).toInt().coerceIn(120, 252)

            strokePaint.shader = LinearGradient(
                sx, sy, ex, ey,
                withAlpha(palette.tipCoreColor, alpha),
                withAlpha(col, (alpha * 0.55f).toInt()),
                Shader.TileMode.CLAMP
            )
            canvas.drawLine(sx, sy, ex, ey, strokePaint)

            val tipR = (2.0f * pxPerDp).coerceAtLeast(1.6f)
            dotPaint.shader = RadialGradient(
                ex, ey, tipR,
                intArrayOf(withAlpha(palette.tipCoreColor, alpha), withAlpha(col, 0)),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(ex, ey, tipR, dotPaint)
        }

        // Gorace, biale jadro zaplonu
        val coreR = (radius * 0.14f).coerceAtLeast(2.4f)
        dotPaint.shader = null
        dotPaint.color = Color.argb((248 * intensity).toInt().coerceIn(150, 255), 255, 254, 245)
        canvas.drawCircle(cx, cy, coreR, dotPaint)
    }

    /**
     * Etap 2 (Pelny rozblysk): szeroka poswiata RadialGradient + 18-24 promieni (zewnetrzny i wewnetrzny
     * pierscien) o zroznicowanej dlugosci z jasnymi koncowkami i centralnym blyskiem.
     */
    private fun drawFullBurstStage(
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

        // 1) Szeroka poswiata RadialGradient rozswietlajaca ciemne szklo
        val auraRadius = radius * 1.22f
        val auraAlpha = (128 * intensity).toInt().coerceIn(45, 165)
        val midAlpha = (72 * intensity).toInt().coerceIn(24, 102)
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

        // 2) Zewnetrzny pierscien 18-24 promieni z lekkim ugieciem grawitacyjnym
        val outerWidthPx = (2.10f * pxPerDp).coerceAtLeast(1.35f)
        val rayBlurPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = outerWidthPx * 2.15f
            maskFilter = BlurMaskFilter((2.1f * pxPerDp).coerceAtLeast(1.3f), BlurMaskFilter.Blur.NORMAL)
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
            val tipAlpha = ((222 + rng.nextInt(28)) * intensity).toInt().coerceIn(95, 252)
            val startAlpha = (48 * intensity).toInt().coerceIn(18, 72)

            path.reset()
            path.moveTo(sx, sy)
            path.quadTo(ctrlX, ctrlY, ex, ey)

            rayBlurPaint.shader = LinearGradient(
                sx, sy, ex, ey,
                withAlpha(rayColor, (startAlpha * 0.42f).toInt()),
                withAlpha(rayColor, (tipAlpha * 0.48f).toInt()),
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(path, rayBlurPaint)

            rayPaint.strokeWidth = outerWidthPx * (0.85f + rng.nextFloat() * 0.30f)
            rayPaint.shader = LinearGradient(
                sx, sy, ex, ey,
                intArrayOf(
                    withAlpha(rayColor, startAlpha),
                    withAlpha(rayColor, (tipAlpha * 0.82f).toInt()),
                    withAlpha(palette.tipCoreColor, tipAlpha)
                ),
                floatArrayOf(0f, 0.70f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(path, rayPaint)

            // Jasna swiecaca iskra na koncu kazdego promienia
            val tipHaloR = ((1.9f + rng.nextFloat() * 0.9f) * pxPerDp * 2.5f).coerceAtLeast(2.4f)
            sparkGlowPaint.shader = RadialGradient(
                ex, ey, tipHaloR,
                intArrayOf(
                    withAlpha(palette.tipCoreColor, tipAlpha),
                    withAlpha(rayColor, (tipAlpha * 0.62f).toInt()),
                    withAlpha(rayColor, 0)
                ),
                floatArrayOf(0f, 0.40f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(ex, ey, tipHaloR, sparkGlowPaint)
        }

        // 3) Wewnetrzny pierscien krotszych promieni
        val innerCount = (rayCount * 0.58f).toInt().coerceAtLeast(10)
        for (i in 0 until innerCount) {
            val angle = (2.0 * Math.PI * i / innerCount) + 0.16 + (rng.nextDouble() - 0.5) * 0.16
            val len = radius * (0.34f + rng.nextFloat() * 0.22f)
            val sx = cx + (cos(angle) * len * 0.22f).toFloat()
            val sy = cy + (sin(angle) * len * 0.22f).toFloat()
            val droop = radius * 0.04f
            val ex = cx + (cos(angle) * len).toFloat()
            val ey = cy + (sin(angle) * len).toFloat() + droop
            val tipAlpha = (210 * intensity).toInt().coerceIn(85, 245)

            path.reset()
            path.moveTo(sx, sy)
            path.quadTo((sx + ex) * 0.5f, (sy + ey) * 0.5f - droop * 0.3f, ex, ey)

            rayPaint.strokeWidth = (1.45f * pxPerDp).coerceAtLeast(1.05f)
            rayPaint.shader = LinearGradient(
                sx, sy, ex, ey,
                withAlpha(palette.innerColor, (36 * intensity).toInt().coerceIn(14, 58)),
                withAlpha(palette.tipCoreColor, tipAlpha),
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(path, rayPaint)

            val innerTipR = (2.3f * pxPerDp).coerceAtLeast(2.0f)
            sparkGlowPaint.shader = RadialGradient(
                ex, ey, innerTipR,
                intArrayOf(
                    withAlpha(palette.tipCoreColor, tipAlpha),
                    withAlpha(palette.innerColor, (tipAlpha * 0.56f).toInt()),
                    withAlpha(palette.innerColor, 0)
                ),
                floatArrayOf(0f, 0.42f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(ex, ey, innerTipR, sparkGlowPaint)
        }

        // 4) Jasny blysk w centrum wybuchu
        val coreR = (radius * 0.22f).coerceAtLeast(4.0f)
        val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                cx, cy, coreR,
                intArrayOf(
                    Color.argb((240 * intensity).toInt().coerceIn(100, 255), 255, 253, 240),
                    withAlpha(palette.glowColor, (160 * intensity).toInt().coerceIn(60, 195)),
                    withAlpha(palette.glowColor, 0)
                ),
                floatArrayOf(0f, 0.38f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, coreR, corePaint)
    }

    /**
     * Etap 3 (Opadajace iskry / efekt wierzby): przygasajace zewnetrzne koncowki promieni
     * oraz rozsypany, migoczacy zloto-turkusowy pyl iskier opadajacy na zewnatrz i nizej (grawitacja).
     */
    private fun drawWillowFalloutStage(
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

        // 1) Miekka, wygasajaca poswiata przesunieta lekko w dol
        val afterglowR = radius * 1.15f
        val afterglowY = cy + radius * 0.14f
        val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                cx, afterglowY, afterglowR.coerceAtLeast(4f),
                intArrayOf(
                    withAlpha(palette.glowColor, (54 * intensity).toInt().coerceIn(16, 78)),
                    withAlpha(palette.outerColor, (26 * intensity).toInt().coerceIn(8, 42)),
                    withAlpha(palette.glowColor, 0)
                ),
                floatArrayOf(0f, 0.50f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, afterglowY, afterglowR, auraPaint)

        // 2) Przygasajace, wygiete ku dolowi zewnetrzne koncowki wierzby (od 0.48R do 1.18R)
        val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = (1.55f * pxPerDp).coerceAtLeast(1.05f)
        }
        val sparkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val path = Path()

        for (i in 0 until rayCount) {
            val angle = (2.0 * Math.PI * i / rayCount) + (rng.nextDouble() - 0.5) * 0.14
            val baseLen = radius * (0.64f + rng.nextFloat() * 0.40f)
            // Zachowujemy zgodnosc ziaren z etapem FULL_BURST, wydluzajac tor na zewnatrz i w dol
            val startFrac = 0.52f + rng.nextFloat() * 0.10f
            val endLen = baseLen * 1.18f
            val startDroop = radius * 0.10f
            val endDroop = radius * (0.24f + rng.nextFloat() * 0.14f)

            val sx = cx + (cos(angle) * endLen * startFrac).toFloat()
            val sy = cy + (sin(angle) * endLen * startFrac).toFloat() + startDroop
            val ex = cx + (cos(angle) * endLen).toFloat()
            val ey = cy + (sin(angle) * endLen).toFloat() + endDroop
            val ctrlX = (sx + ex) * 0.5f + (cos(angle) * radius * 0.04f).toFloat()
            val ctrlY = (sy + ey) * 0.5f - (endDroop - startDroop) * 0.25f

            val rayColor = if (i % 3 == 1) palette.innerColor else palette.outerColor
            val fadeAlpha = ((105 + rng.nextInt(45)) * intensity).toInt().coerceIn(32, 165)

            path.reset()
            path.moveTo(sx, sy)
            path.quadTo(ctrlX, ctrlY, ex, ey)
            rayPaint.shader = LinearGradient(
                sx, sy, ex, ey,
                withAlpha(rayColor, 0),
                withAlpha(rayColor, fadeAlpha),
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(path, rayPaint)

            // Migoczacy zar na opadajacym koncu wierzby
            val emberAlpha = ((165 + rng.nextInt(65)) * intensity).toInt().coerceIn(55, 232)
            val emberR = ((1.8f + rng.nextFloat() * 1.1f) * pxPerDp * 2.2f).coerceAtLeast(2.2f)
            sparkPaint.shader = RadialGradient(
                ex, ey, emberR,
                intArrayOf(
                    withAlpha(palette.tipCoreColor, emberAlpha),
                    withAlpha(rayColor, (emberAlpha * 0.55f).toInt()),
                    withAlpha(rayColor, 0)
                ),
                floatArrayOf(0f, 0.42f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(ex, ey, emberR, sparkPaint)
        }

        // 3) Rozsypany, migoczacy zloto-turkusowy pyl iskier opadajacy na zewnatrz i nizej
        val dustRng = Random(seed + 777)
        val dustCount = 24
        for (i in 0 until dustCount) {
            val ang = dustRng.nextDouble() * 2.0 * Math.PI
            val dist = radius * (0.50f + dustRng.nextFloat() * 0.78f)
            val gravityShift = radius * (0.14f + dustRng.nextFloat() * 0.26f)
            val dx = cx + (cos(ang) * dist).toFloat()
            val dy = cy + (sin(ang) * dist).toFloat() + gravityShift
            val dustR = ((1.6f + dustRng.nextFloat() * 1.9f) * pxPerDp * 1.7f).coerceAtLeast(1.8f)

            val roll = dustRng.nextFloat()
            val dustCol = when {
                roll < 0.50f -> palette.outerColor
                roll < 0.80f -> palette.innerColor
                else -> Color.parseColor("#2DD4BF")
            }
            val dustCore = if (dustCol == Color.parseColor("#2DD4BF")) {
                Color.parseColor("#CCFBF1")
            } else {
                palette.tipCoreColor
            }
            val da = ((120 + dustRng.nextInt(105)) * intensity).toInt().coerceIn(40, 228)
            sparkPaint.shader = RadialGradient(
                dx, dy, dustR,
                intArrayOf(
                    withAlpha(dustCore, da),
                    withAlpha(dustCol, (da * 0.56f).toInt()),
                    withAlpha(dustCol, 0)
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(dx, dy, dustR, sparkPaint)
        }
    }

    private fun drawTopCrestGlow(canvas: Canvas, w: Float, h: Float, power: Float) {
        val alphaTop = (130 * power).toInt().coerceIn(36, 155)
        val alphaMid = (78 * power).toInt().coerceIn(18, 100)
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
            maskFilter = BlurMaskFilter((h * 0.14f).coerceAtLeast(5f), BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawRect(0f, 0f, w, h * 0.19f, paint)
    }

    /**
     * Drobne migoczace mikro-iskierki przy gornej i dolnej krawedzi (inne pozycje w kazdej z 6 klatek).
     */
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
        val count = (if (isCompact) 10 else 14) + extraCount
        for (i in 0 until count) {
            val zone = i % 5
            val sx: Float
            val sy: Float
            when (zone) {
                0, 1 -> {
                    // Gorna krawedz
                    sx = w * (0.14f + rng.nextFloat() * 0.74f)
                    sy = h * (0.025f + rng.nextFloat() * (if (isCompact) 0.22f else 0.11f))
                }
                2, 3 -> {
                    // Dolna krawedz
                    sx = w * (0.14f + rng.nextFloat() * 0.74f)
                    sy = h * (1f - (0.025f + rng.nextFloat() * (if (isCompact) 0.22f else 0.10f)))
                }
                else -> {
                    // Skrajne boczne krawedzie
                    sx = if (rng.nextBoolean()) w * (0.018f + rng.nextFloat() * 0.045f) else w * (0.935f + rng.nextFloat() * 0.045f)
                    sy = h * (0.20f + rng.nextFloat() * 0.60f)
                }
            }
            val isTeal = rng.nextFloat() < 0.28f
            val baseCol = if (isTeal) Color.parseColor("#2DD4BF") else Color.parseColor("#F5C542")
            val coreCol = if (isTeal) Color.parseColor("#CCFBF1") else Color.parseColor("#FFFBEB")
            val r = ((1.7f + rng.nextFloat() * 1.9f) * pxPerDp * 1.5f).coerceAtLeast(1.7f)
            val alpha = 120 + rng.nextInt(110)
            paint.shader = RadialGradient(
                sx, sy, r,
                intArrayOf(
                    withAlpha(coreCol, alpha),
                    withAlpha(baseCol, (alpha * 0.54f).toInt()),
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
