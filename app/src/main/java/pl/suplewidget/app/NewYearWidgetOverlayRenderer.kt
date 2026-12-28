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
 * Lekki renderer warstwy 3 (krotkiego, 3-stopniowego impulsu celebracyjnego po odhaczeniu dawki
 * bezposrednio z widgetu 4x2 / 4x1 w motywie Nowy Rok).
 *
 * Ciagla animacja fajerwerkow 60 FPS na widgecie dziala bez bitmap — poprzez kwadratowe 1:1
 * ProgressBar + AnimatedVectorDrawable (cykl 4400 ms z kluczami keyframe) oraz stala oprawe XML.
 * Dzieki temu normalne odswiezanie widgetu przesyla 0 B bitmap noworocznych przez IPC RemoteViews,
 * a pojedyncza klatka impulsu celebracyjnego miesci sie ponizej ~65 KB (<= 180x90 px / <= 180x48 px).
 */
object NewYearWidgetOverlayRenderer {

    const val AVD_LOOP_DURATION_MS = 4400
    const val FULL_WIDGET_AVD_CORNERS = 4
    const val COMPACT_WIDGET_AVD_CORNERS = 2

    const val CELEBRATION_STEP_COUNT = 3
    const val MAX_CELEBRATION_FULL_WIDTH_PX = 180
    const val MAX_CELEBRATION_FULL_HEIGHT_PX = 90
    const val MAX_CELEBRATION_COMPACT_WIDTH_PX = 180
    const val MAX_CELEBRATION_COMPACT_HEIGHT_PX = 48

    data class CornerPhaseWindow(
        val id: String,
        val startFraction: Float,
        val endFraction: Float,
        val activeAtZero: Boolean = false
    )

    val AVD_CORNER_PHASES: List<CornerPhaseWindow> = listOf(
        CornerPhaseWindow("tr", 0.86f, 1.26f, activeAtZero = true),
        CornerPhaseWindow("tl", 0.15f, 0.55f, activeAtZero = false),
        CornerPhaseWindow("br", 0.40f, 0.80f, activeAtZero = false),
        CornerPhaseWindow("bl", 0.60f, 0.90f, activeAtZero = false)
    )

    private data class BurstPalette(
        val glowColor: Int,
        val outerColor: Int,
        val innerColor: Int,
        val tipCoreColor: Int
    )

    private val PALETTE_GOLD_CHAMPAGNE = BurstPalette(
        glowColor = Color.parseColor("#F5C542"),
        outerColor = Color.parseColor("#FFF3B0"),
        innerColor = Color.parseColor("#F5C542"),
        tipCoreColor = Color.parseColor("#FFFBEB")
    )

    private val PALETTE_TEAL_GOLD = BurstPalette(
        glowColor = Color.parseColor("#2DD4BF"),
        outerColor = Color.parseColor("#2DD4BF"),
        innerColor = Color.parseColor("#FDE68A"),
        tipCoreColor = Color.parseColor("#CCFBF1")
    )

    private val PALETTE_EMERALD_GOLD = BurstPalette(
        glowColor = Color.parseColor("#34D399"),
        outerColor = Color.parseColor("#FDE047"),
        innerColor = Color.parseColor("#34D399"),
        tipCoreColor = Color.parseColor("#ECFDF5")
    )

    /**
     * Minimalny rozmiar pojedynczej klatki impulsu celebracyjnego (<= 180x90 px dla 4x2, <= 180x48 px dla 4x1).
     */
    internal fun computeCelebrationBitmapSizePx(
        widthDp: Int,
        heightDp: Int,
        isCompact: Boolean
    ): Pair<Int, Int> {
        val safeW = widthDp.coerceIn(140, 520).toFloat()
        val safeH = heightDp.coerceIn(52, 420).toFloat()
        val maxW = if (isCompact) MAX_CELEBRATION_COMPACT_WIDTH_PX.toFloat() else MAX_CELEBRATION_FULL_WIDTH_PX.toFloat()
        val maxH = if (isCompact) MAX_CELEBRATION_COMPACT_HEIGHT_PX.toFloat() else MAX_CELEBRATION_FULL_HEIGHT_PX.toFloat()
        val scale = min(maxW / safeW, maxH / safeH)
        val pxW = (safeW * scale).toInt().coerceIn(84, maxW.toInt())
        val pxH = (safeH * scale).toInt().coerceIn(32, maxH.toInt())
        return Pair(pxW, pxH)
    }

    internal fun computeCelebrationFrameBytes(
        widthDp: Int,
        heightDp: Int,
        isCompact: Boolean
    ): Long {
        val (w, h) = computeCelebrationBitmapSizePx(widthDp, heightDp, isCompact)
        return w.toLong() * h.toLong() * 4L
    }

    /**
     * Renderuje pojedynczy krok (0..2) lekkiego impulsu celebracyjnego po kliknieciu dawki na widgecie:
     * - step 0: blysk zaplonu + pierwsze zlote iskry w obu gornych rogach
     * - step 1: szczytowy rozblysk zloto-turkusowy (+ pelny zloto-szmaragdowy blysk gornej krawedzi dla 100% dnia)
     * - step 2: opadajacy pyl iskier wygasajacy przed ukryciem warstwy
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
        val (w, h) = computeCelebrationBitmapSizePx(widthDp, heightDp, isCompact)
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
        val rightPal = if (isFullDay) PALETTE_EMERALD_GOLD else PALETTE_GOLD_CHAMPAGNE
        val leftPal = if (isFullDay) PALETTE_EMERALD_GOLD else PALETTE_TEAL_GOLD

        val trX = if (isCompact) w * 0.90f else w * 0.875f
        val trY = if (isCompact) h * 0.18f else h * 0.135f
        val trR = if (isCompact) minDim * 0.72f else minDim * 0.48f

        val tlX = if (isCompact) w * 0.055f else w * 0.055f
        val tlY = if (isCompact) h * 0.12f else h * 0.060f
        val tlR = if (isCompact) minDim * 0.62f else minDim * 0.40f

        when (step) {
            0 -> {
                drawFlashCore(canvas, trX, trY, trR * 0.85f, rightPal, power = 1.15f)
                drawFlashCore(canvas, tlX, tlY, tlR * 0.85f, leftPal, power = 1.08f)
                if (isFullDay) {
                    drawTopCrestGlow(canvas, w.toFloat(), h.toFloat(), power = 0.80f)
                }
                drawBurstSparks(canvas, trX, trY, trR * 0.65f, pxPerDp, rightPal, seed = 9501, count = 12, droopFrac = 0.04f, power = 1.10f)
                drawBurstSparks(canvas, tlX, tlY, tlR * 0.65f, pxPerDp, leftPal, seed = 9502, count = 10, droopFrac = 0.04f, power = 1.02f)
            }
            1 -> {
                drawFlashCore(canvas, trX, trY, trR * 1.18f, rightPal, power = 1.22f)
                drawFlashCore(canvas, tlX, tlY, tlR * 1.15f, leftPal, power = 1.15f)
                drawCelebrationRays(canvas, trX, trY, trR * 1.05f, pxPerDp, rightPal, rayCount = 16, seed = 9511, power = 1.18f)
                drawCelebrationRays(canvas, tlX, tlY, tlR * 1.02f, pxPerDp, leftPal, rayCount = 14, seed = 9512, power = 1.10f)
                if (isFullDay) {
                    drawTopCrestGlow(canvas, w.toFloat(), h.toFloat(), power = 1.25f)
                    val cx = w * 0.50f
                    val cy = if (isCompact) h * 0.14f else h * 0.085f
                    drawFlashCore(canvas, cx, cy, trR * 1.05f, PALETTE_EMERALD_GOLD, power = 1.15f)
                    drawCelebrationRays(canvas, cx, cy, trR * 0.96f, pxPerDp, PALETTE_EMERALD_GOLD, rayCount = 14, seed = 9513, power = 1.12f)
                }
                drawBurstSparks(canvas, trX, trY, trR * 1.05f, pxPerDp, rightPal, seed = 9521, count = 18, droopFrac = 0.10f, power = 1.15f)
                drawBurstSparks(canvas, tlX, tlY, tlR * 1.02f, pxPerDp, leftPal, seed = 9522, count = 16, droopFrac = 0.10f, power = 1.08f)
            }
            else -> {
                drawFlashCore(canvas, trX, trY + trR * 0.08f, trR * 1.05f, rightPal, power = 0.45f)
                drawFlashCore(canvas, tlX, tlY + tlR * 0.08f, tlR * 1.02f, leftPal, power = 0.42f)
                if (isFullDay) {
                    drawTopCrestGlow(canvas, w.toFloat(), h.toFloat(), power = 0.52f)
                }
                drawBurstSparks(canvas, trX, trY, trR * 1.20f, pxPerDp, rightPal, seed = 9521, count = 20, droopFrac = 0.28f, power = 0.68f)
                drawBurstSparks(canvas, tlX, tlY, tlR * 1.18f, pxPerDp, leftPal, seed = 9522, count = 16, droopFrac = 0.28f, power = 0.62f)
            }
        }

        canvas.restore()
        return bmp
    }

    private fun drawFlashCore(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        palette: BurstPalette,
        power: Float
    ) {
        val r = radius.coerceAtLeast(6f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = RadialGradient(
                cx, cy, r,
                intArrayOf(
                    Color.argb((220 * power).toInt().coerceIn(40, 245), 255, 253, 240),
                    withAlpha(palette.glowColor, (135 * power).toInt().coerceIn(25, 175)),
                    withAlpha(palette.outerColor, (55 * power).toInt().coerceIn(10, 90)),
                    withAlpha(palette.glowColor, 0)
                ),
                floatArrayOf(0f, 0.26f, 0.58f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, r, paint)
    }

    private fun drawCelebrationRays(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        pxPerDp: Float,
        palette: BurstPalette,
        rayCount: Int,
        seed: Int,
        power: Float
    ) {
        val rng = Random(seed)
        val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = (1.8f * pxPerDp).coerceAtLeast(1.25f)
        }
        val path = Path()
        for (i in 0 until rayCount) {
            val ang = (2.0 * Math.PI * i / rayCount) + (rng.nextDouble() - 0.5) * 0.16
            val len = radius * (0.62f + rng.nextFloat() * 0.38f)
            val sx = cx + (cos(ang) * len * 0.16f).toFloat()
            val sy = cy + (sin(ang) * len * 0.16f).toFloat()
            val droop = radius * (0.08f + rng.nextFloat() * 0.08f)
            val ex = cx + (cos(ang) * len).toFloat()
            val ey = cy + (sin(ang) * len).toFloat() + droop
            val col = if (i % 3 == 1) palette.innerColor else palette.outerColor
            val alpha = (215 * power).toInt().coerceIn(75, 248)

            path.reset()
            path.moveTo(sx, sy)
            path.quadTo((sx + ex) * 0.5f, (sy + ey) * 0.5f - droop * 0.35f, ex, ey)
            rayPaint.shader = LinearGradient(
                sx, sy, ex, ey,
                withAlpha(col, (42 * power).toInt().coerceIn(15, 75)),
                withAlpha(palette.tipCoreColor, alpha),
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(path, rayPaint)
        }
    }

    private fun drawBurstSparks(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        pxPerDp: Float,
        palette: BurstPalette,
        seed: Int,
        count: Int,
        droopFrac: Float,
        power: Float
    ) {
        val rng = Random(seed)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        for (i in 0 until count) {
            val ang = rng.nextDouble() * 2.0 * Math.PI
            val dist = radius * (0.42f + rng.nextFloat() * 0.68f)
            val dx = cx + (cos(ang) * dist).toFloat()
            val dy = cy + (sin(ang) * dist).toFloat() + radius * (droopFrac + rng.nextFloat() * 0.12f)
            val r = ((1.9f + rng.nextFloat() * 1.6f) * pxPerDp * 1.7f).coerceAtLeast(1.8f)
            val col = if (i % 3 == 0) palette.innerColor else palette.outerColor
            val alpha = ((150 + rng.nextInt(80)) * power).toInt().coerceIn(38, 240)
            paint.shader = RadialGradient(
                dx, dy, r,
                intArrayOf(
                    withAlpha(palette.tipCoreColor, alpha),
                    withAlpha(col, (alpha * 0.55f).toInt()),
                    withAlpha(col, 0)
                ),
                floatArrayOf(0f, 0.42f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(dx, dy, r, paint)
        }
    }

    private fun drawTopCrestGlow(canvas: Canvas, w: Float, h: Float, power: Float) {
        val alphaTop = (135 * power).toInt().coerceIn(35, 165)
        val alphaMid = (82 * power).toInt().coerceIn(18, 105)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                0f, 0f, w, 0f,
                intArrayOf(
                    Color.argb(alphaMid, 52, 211, 153),
                    Color.argb(alphaTop, 253, 224, 71),
                    Color.argb(alphaTop, 52, 211, 153),
                    Color.argb(alphaMid, 253, 224, 71)
                ),
                floatArrayOf(0f, 0.35f, 0.68f, 1f),
                Shader.TileMode.CLAMP
            )
            maskFilter = BlurMaskFilter((h * 0.16f).coerceAtLeast(4f), BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawRect(0f, 0f, w, h * 0.22f, paint)
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }
}
