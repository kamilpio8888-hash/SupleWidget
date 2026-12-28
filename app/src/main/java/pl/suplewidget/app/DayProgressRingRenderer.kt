package pl.suplewidget.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

enum class DayRingStatus {
    FROZEN,
    FUTURE,
    PRE_START,
    DAY_OFF,
    FULL,
    TODAY_IN_PROGRESS,
    PAST_PARTIAL,
    PAST_MISSED
}

enum class DayRingRenderMode {
    SINGLE_CONTINUOUS,
    SEGMENTED,
    CONTINUOUS_DUAL
}

data class DayRingSpec(
    val status: DayRingStatus,
    val renderMode: DayRingRenderMode,
    val totalDoses: Int,
    val takenDoses: Int,
    val missedDoses: Int,
    val pendingDoses: Int,
    val centerText: String,
    val showCheckmark: Boolean,
    val showSnowflake: Boolean
)

/**
 * Wspolny renderer segmentowanych obreczy postepu dnia (Canvas / Bitmap + Drawable),
 * uzywany zarowno przez widget 4x2 (RemoteViews.setImageViewBitmap), jak i aplikacje (Pulpit, Historia).
 */
object DayProgressRingRenderer {

    const val MAX_DISTINCT_SEGMENTS = 8

    /**
     * Czysta logika wyliczania stanu i segmentow obreczy dla danego dnia (w pelni testowalna w JUnit).
     */
    fun resolveSpec(day: DaySummary): DayRingSpec {
        val total = day.requiredDoses.coerceAtLeast(0)
        val taken = if (total > 0) day.completedDoses.coerceIn(0, total) else 0
        val remaining = (total - taken).coerceAtLeast(0)

        val renderMode = when {
            total <= 1 -> DayRingRenderMode.SINGLE_CONTINUOUS
            total <= MAX_DISTINCT_SEGMENTS -> DayRingRenderMode.SEGMENTED
            else -> DayRingRenderMode.CONTINUOUS_DUAL
        }

        if (day.isFrozen) {
            return DayRingSpec(
                status = DayRingStatus.FROZEN,
                renderMode = DayRingRenderMode.SINGLE_CONTINUOUS,
                totalDoses = total,
                takenDoses = taken,
                missedDoses = 0,
                pendingDoses = 0,
                centerText = "",
                showCheckmark = false,
                showSnowflake = true
            )
        }

        if (day.isFuture) {
            return DayRingSpec(
                status = DayRingStatus.FUTURE,
                renderMode = DayRingRenderMode.SINGLE_CONTINUOUS,
                totalDoses = total,
                takenDoses = 0,
                missedDoses = 0,
                pendingDoses = total,
                centerText = "",
                showCheckmark = false,
                showSnowflake = false
            )
        }

        if (day.isBeforeHistoryStart) {
            return DayRingSpec(
                status = DayRingStatus.PRE_START,
                renderMode = DayRingRenderMode.SINGLE_CONTINUOUS,
                totalDoses = total,
                takenDoses = 0,
                missedDoses = 0,
                pendingDoses = 0,
                centerText = "",
                showCheckmark = false,
                showSnowflake = false
            )
        }

        if (day.isDayOff || total <= 0) {
            return DayRingSpec(
                status = DayRingStatus.DAY_OFF,
                renderMode = DayRingRenderMode.SINGLE_CONTINUOUS,
                totalDoses = 0,
                takenDoses = 0,
                missedDoses = 0,
                pendingDoses = 0,
                centerText = "–",
                showCheckmark = false,
                showSnowflake = false
            )
        }

        if (taken >= total) {
            return DayRingSpec(
                status = DayRingStatus.FULL,
                renderMode = renderMode,
                totalDoses = total,
                takenDoses = total,
                missedDoses = 0,
                pendingDoses = 0,
                centerText = "✓",
                showCheckmark = true,
                showSnowflake = false
            )
        }

        if (day.isToday) {
            return DayRingSpec(
                status = DayRingStatus.TODAY_IN_PROGRESS,
                renderMode = renderMode,
                totalDoses = total,
                takenDoses = taken,
                missedDoses = 0,
                pendingDoses = remaining,
                centerText = "$taken/$total",
                showCheckmark = false,
                showSnowflake = false
            )
        }

        if (taken > 0) {
            return DayRingSpec(
                status = DayRingStatus.PAST_PARTIAL,
                renderMode = renderMode,
                totalDoses = total,
                takenDoses = taken,
                missedDoses = remaining,
                pendingDoses = 0,
                centerText = "$taken/$total",
                showCheckmark = false,
                showSnowflake = false
            )
        }

        return DayRingSpec(
            status = DayRingStatus.PAST_MISSED,
            renderMode = renderMode,
            totalDoses = total,
            takenDoses = 0,
            missedDoses = total,
            pendingDoses = 0,
            centerText = "0/$total",
            showCheckmark = false,
            showSnowflake = false
        )
    }

    /**
     * Renderuje ostra, antyaliasowana bitmape dla RemoteViews (widget 4x2).
     */
    fun renderBitmap(
        context: Context,
        day: DaySummary,
        sizeDp: Int = 28,
        lightSurface: Boolean = false,
        centerTextOverride: String? = null,
        frozenCornerBadge: Boolean = false
    ): Bitmap {
        val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
        // Renderujemy w lekkim oversamplingu (min. 2.5x) dla idealnej ostrosci na kazdym launcherze
        val effectiveScale = density.coerceAtLeast(2.5f)
        val px = (sizeDp * effectiveScale).toInt().coerceIn(64, 192)
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val spec = resolveSpec(day)
        drawRing(
            canvas = canvas,
            width = px.toFloat(),
            height = px.toFloat(),
            spec = spec,
            lightSurface = lightSurface,
            centerTextOverride = centerTextOverride,
            frozenCornerBadge = frozenCornerBadge
        )
        return bmp
    }

    /**
     * Tworzy wektorowo-rysowany Drawable do uzycia w ImageView wewnatrz aplikacji (Pulpit, Historia).
     */
    fun createDrawable(
        day: DaySummary,
        lightSurface: Boolean = false,
        centerTextOverride: String? = null,
        frozenCornerBadge: Boolean = false
    ): Drawable {
        val spec = resolveSpec(day)
        return DayProgressRingDrawable(spec, lightSurface, centerTextOverride, frozenCornerBadge)
    }

    private class DayProgressRingDrawable(
        private val spec: DayRingSpec,
        private val lightSurface: Boolean,
        private val centerTextOverride: String?,
        private val frozenCornerBadge: Boolean
    ) : Drawable() {

        override fun draw(canvas: Canvas) {
            val b = bounds
            if (b.width() <= 0 || b.height() <= 0) return
            canvas.save()
            canvas.translate(b.left.toFloat(), b.top.toFloat())
            drawRing(
                canvas = canvas,
                width = b.width().toFloat(),
                height = b.height().toFloat(),
                spec = spec,
                lightSurface = lightSurface,
                centerTextOverride = centerTextOverride,
                frozenCornerBadge = frozenCornerBadge
            )
            canvas.restore()
        }

        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(colorFilter: ColorFilter?) = Unit

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    fun drawRing(
        canvas: Canvas,
        width: Float,
        height: Float,
        spec: DayRingSpec,
        lightSurface: Boolean = false,
        centerTextOverride: String? = null,
        frozenCornerBadge: Boolean = false
    ) {
        val size = min(width, height)
        if (size <= 2f) return
        val cx = width / 2f
        val cy = height / 2f

        val strokeWidth = (size * 0.115f).coerceAtLeast(2.2f)
        val outerPad = strokeWidth * 0.92f
        val radius = (size / 2f) - outerPad
        if (radius <= 1f) return
        val oval = RectF(cx - radius, cy - radius, cx + radius, cy + radius)

        // Kolory dopasowane do ciemnego szkla aplikacji (lub jasnego motywu widgetu)
        val innerFillColor = when (spec.status) {
            DayRingStatus.FROZEN -> if (lightSurface) Color.parseColor("#E0F2FE") else Color.parseColor("#D9102A43")
            DayRingStatus.FULL -> if (lightSurface) Color.parseColor("#ECFDF5") else Color.parseColor("#E00A191A")
            DayRingStatus.PAST_MISSED -> if (lightSurface) Color.parseColor("#FEF2F2") else Color.parseColor("#DE170C14")
            DayRingStatus.FUTURE, DayRingStatus.PRE_START -> if (lightSurface) Color.parseColor("#80F1F5F9") else Color.parseColor("#590B131E")
            else -> if (lightSurface) Color.parseColor("#F1F5F9") else Color.parseColor("#D90B1422")
        }

        val takenColor = when (spec.status) {
            DayRingStatus.TODAY_IN_PROGRESS -> if (lightSurface) Color.parseColor("#0D9488") else Color.parseColor("#2DD4BF")
            else -> if (lightSurface) Color.parseColor("#059669") else Color.parseColor("#10B981")
        }
        val takenGlowColor = when (spec.status) {
            DayRingStatus.TODAY_IN_PROGRESS -> Color.parseColor("#3D2DD4BF")
            else -> Color.parseColor("#4010B981")
        }
        val missedColor = if (lightSurface) Color.parseColor("#DC2626") else Color.parseColor("#FF4D6D")
        val missedGlowColor = Color.parseColor("#59F43F5E")
        val pendingColor = if (lightSurface) Color.parseColor("#CBD5E1") else Color.parseColor("#475569")
        val frozenRingColor = if (lightSurface) Color.parseColor("#0284C7") else Color.parseColor("#38BDF8")
        val mutedRingColor = if (lightSurface) Color.parseColor("#CBD5E1") else Color.parseColor("#3B4D63")

        // 1. Subtelne ciemne wnetrze kolka
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = innerFillColor
        }
        canvas.drawCircle(cx, cy, radius, fillPaint)

        // 2. Obrecz postepu (start od 12:00 = -90 st., zgodnie z ruchem wskazowek zegara)
        val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            this.strokeWidth = strokeWidth
            strokeCap = Paint.Cap.ROUND
        }
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            this.strokeWidth = strokeWidth * 1.9f
            strokeCap = Paint.Cap.ROUND
        }

        when (spec.status) {
            DayRingStatus.FROZEN -> {
                if (!lightSurface) {
                    glowPaint.color = Color.parseColor("#3338BDF8")
                    canvas.drawCircle(cx, cy, radius, glowPaint)
                }
                arcPaint.color = frozenRingColor
                canvas.drawCircle(cx, cy, radius, arcPaint)
            }
            DayRingStatus.FUTURE, DayRingStatus.PRE_START -> {
                arcPaint.color = mutedRingColor
                arcPaint.alpha = 110
                canvas.drawCircle(cx, cy, radius, arcPaint)
            }
            DayRingStatus.DAY_OFF -> {
                arcPaint.color = mutedRingColor
                arcPaint.alpha = 175
                canvas.drawCircle(cx, cy, radius, arcPaint)
            }
            DayRingStatus.FULL -> {
                if (spec.renderMode == DayRingRenderMode.SEGMENTED && spec.totalDoses in 2..MAX_DISTINCT_SEGMENTS) {
                    drawSegmentedArcs(
                        canvas = canvas,
                        oval = oval,
                        radius = radius,
                        strokeWidth = strokeWidth,
                        total = spec.totalDoses,
                        arcPaint = arcPaint,
                        glowPaint = if (lightSurface) null else glowPaint
                    ) { _, _ ->
                        Pair(takenColor, takenGlowColor)
                    }
                } else {
                    if (!lightSurface) {
                        glowPaint.color = takenGlowColor
                        canvas.drawCircle(cx, cy, radius, glowPaint)
                    }
                    arcPaint.color = takenColor
                    canvas.drawCircle(cx, cy, radius, arcPaint)
                }
            }
            DayRingStatus.TODAY_IN_PROGRESS -> {
                drawProgressDistribution(
                    canvas = canvas,
                    oval = oval,
                    radius = radius,
                    strokeWidth = strokeWidth,
                    spec = spec,
                    arcPaint = arcPaint,
                    glowPaint = if (lightSurface) null else glowPaint,
                    takenColor = takenColor,
                    takenGlowColor = takenGlowColor,
                    unfilledColor = pendingColor,
                    unfilledGlowColor = null
                )
            }
            DayRingStatus.PAST_PARTIAL -> {
                drawProgressDistribution(
                    canvas = canvas,
                    oval = oval,
                    radius = radius,
                    strokeWidth = strokeWidth,
                    spec = spec,
                    arcPaint = arcPaint,
                    glowPaint = if (lightSurface) null else glowPaint,
                    takenColor = takenColor,
                    takenGlowColor = takenGlowColor,
                    unfilledColor = missedColor,
                    unfilledGlowColor = missedGlowColor
                )
            }
            DayRingStatus.PAST_MISSED -> {
                if (spec.renderMode == DayRingRenderMode.SEGMENTED && spec.totalDoses in 2..MAX_DISTINCT_SEGMENTS) {
                    drawSegmentedArcs(
                        canvas = canvas,
                        oval = oval,
                        radius = radius,
                        strokeWidth = strokeWidth,
                        total = spec.totalDoses,
                        arcPaint = arcPaint,
                        glowPaint = if (lightSurface) null else glowPaint
                    ) { _, _ ->
                        Pair(missedColor, missedGlowColor)
                    }
                } else {
                    if (!lightSurface) {
                        glowPaint.color = missedGlowColor
                        canvas.drawCircle(cx, cy, radius, glowPaint)
                    }
                    arcPaint.color = missedColor
                    canvas.drawCircle(cx, cy, radius, arcPaint)
                }
            }
        }

        // 3. Zawartosc srodka kolka
        val showCornerSnowBadge = spec.showSnowflake && frozenCornerBadge && !centerTextOverride.isNullOrBlank()
        val useOverrideText = !centerTextOverride.isNullOrBlank() && (!spec.showSnowflake || showCornerSnowBadge)
        when {
            spec.showSnowflake && !showCornerSnowBadge -> drawSnowflake(
                canvas = canvas,
                cx = cx,
                cy = cy,
                radius = radius * 0.48f,
                color = if (lightSurface) Color.parseColor("#0284C7") else Color.parseColor("#E0F2FE")
            )
            useOverrideText -> {
                val txtColor = when (spec.status) {
                    DayRingStatus.FUTURE, DayRingStatus.PRE_START -> if (lightSurface) Color.parseColor("#94A3B8") else Color.parseColor("#64748B")
                    DayRingStatus.FROZEN -> if (lightSurface) Color.parseColor("#0369A1") else Color.parseColor("#E0F2FE")
                    DayRingStatus.DAY_OFF -> Color.parseColor("#94A3B8")
                    DayRingStatus.FULL -> if (lightSurface) Color.parseColor("#059669") else Color.parseColor("#34D399")
                    DayRingStatus.PAST_MISSED -> if (lightSurface) Color.parseColor("#DC2626") else Color.parseColor("#FECDD3")
                    else -> if (lightSurface) Color.parseColor("#0F172A") else Color.parseColor("#F8FAFC")
                }
                drawCenteredText(canvas, cx, cy, size, centerTextOverride!!, txtColor)
            }
            spec.showCheckmark -> drawCheckmark(
                canvas = canvas,
                cx = cx,
                cy = cy,
                radius = radius * 0.44f,
                color = if (lightSurface) Color.parseColor("#059669") else Color.parseColor("#34D399")
            )
            spec.centerText.isNotEmpty() -> {
                val txtColor = when (spec.status) {
                    DayRingStatus.DAY_OFF -> Color.parseColor("#94A3B8")
                    DayRingStatus.PAST_MISSED -> if (lightSurface) Color.parseColor("#DC2626") else Color.parseColor("#FECDD3")
                    else -> if (lightSurface) Color.parseColor("#0F172A") else Color.parseColor("#F8FAFC")
                }
                drawCenteredText(canvas, cx, cy, size, spec.centerText, txtColor)
            }
        }

        // 4. Mini-odznaka platka sniegu w prawym gornym narozniku (np. w kalendarzu miesiecznym, aby numer dnia pozostal widoczny)
        if (showCornerSnowBadge) {
            drawFrozenCornerBadge(
                canvas = canvas,
                cx = cx,
                cy = cy,
                radius = radius,
                size = size,
                width = width,
                lightSurface = lightSurface
            )
        }
    }

    private fun drawProgressDistribution(
        canvas: Canvas,
        oval: RectF,
        radius: Float,
        strokeWidth: Float,
        spec: DayRingSpec,
        arcPaint: Paint,
        glowPaint: Paint?,
        takenColor: Int,
        takenGlowColor: Int,
        unfilledColor: Int,
        unfilledGlowColor: Int?
    ) {
        val total = spec.totalDoses.coerceAtLeast(1)
        val taken = spec.takenDoses.coerceIn(0, total)

        when (spec.renderMode) {
            DayRingRenderMode.SINGLE_CONTINUOUS -> {
                val color = if (taken >= total) takenColor else unfilledColor
                val gColor = if (taken >= total) takenGlowColor else unfilledGlowColor
                if (glowPaint != null && gColor != null) {
                    glowPaint.color = gColor
                    canvas.drawCircle(oval.centerX(), oval.centerY(), radius, glowPaint)
                }
                arcPaint.color = color
                canvas.drawCircle(oval.centerX(), oval.centerY(), radius, arcPaint)
            }
            DayRingRenderMode.SEGMENTED -> {
                drawSegmentedArcs(
                    canvas = canvas,
                    oval = oval,
                    radius = radius,
                    strokeWidth = strokeWidth,
                    total = total,
                    arcPaint = arcPaint,
                    glowPaint = glowPaint
                ) { idx, _ ->
                    if (idx < taken) {
                        Pair(takenColor, takenGlowColor)
                    } else {
                        Pair(unfilledColor, unfilledGlowColor)
                    }
                }
            }
            DayRingRenderMode.CONTINUOUS_DUAL -> {
                // Plynny ciagly pierscien dwukolorowy bez przerw dla > 8 dawek
                val prevCap = arcPaint.strokeCap
                arcPaint.strokeCap = Paint.Cap.BUTT
                val takenSweep = (360f * taken.toFloat() / total.toFloat()).coerceIn(0f, 360f)
                val remSweep = (360f - takenSweep).coerceAtLeast(0f)

                if (remSweep > 0.5f) {
                    if (glowPaint != null && unfilledGlowColor != null) {
                        val prevGlowCap = glowPaint.strokeCap
                        glowPaint.strokeCap = Paint.Cap.BUTT
                        glowPaint.color = unfilledGlowColor
                        canvas.drawArc(oval, -90f + takenSweep, remSweep, false, glowPaint)
                        glowPaint.strokeCap = prevGlowCap
                    }
                    arcPaint.color = unfilledColor
                    canvas.drawArc(oval, -90f + takenSweep, remSweep, false, arcPaint)
                }
                if (takenSweep > 0.5f) {
                    if (glowPaint != null) {
                        val prevGlowCap = glowPaint.strokeCap
                        glowPaint.strokeCap = Paint.Cap.BUTT
                        glowPaint.color = takenGlowColor
                        canvas.drawArc(oval, -90f, takenSweep, false, glowPaint)
                        glowPaint.strokeCap = prevGlowCap
                    }
                    arcPaint.color = takenColor
                    canvas.drawArc(oval, -90f, takenSweep, false, arcPaint)
                }
                arcPaint.strokeCap = prevCap
            }
        }
    }

    private fun drawSegmentedArcs(
        canvas: Canvas,
        oval: RectF,
        radius: Float,
        strokeWidth: Float,
        total: Int,
        arcPaint: Paint,
        glowPaint: Paint?,
        colorProvider: (index: Int, total: Int) -> Pair<Int, Int?>
    ) {
        val slotDeg = 360f / total.toFloat()
        val desiredVisualGapDeg = when {
            total <= 3 -> 15f
            total <= 5 -> 14f
            else -> 12f
        }
        // Kompensacja zaokraglonych koncow luku (Cap.ROUND doklada po pol grubosci linii z obu stron)
        val capDeg = Math.toDegrees((strokeWidth * 0.5) / radius.toDouble()).toFloat()
        val roundDrawnSweep = slotDeg - desiredVisualGapDeg - (2f * capDeg)

        val useRoundCap = roundDrawnSweep >= 6f
        val effectiveCapDeg = if (useRoundCap) capDeg else 0f
        val drawnSweep = if (useRoundCap) {
            roundDrawnSweep
        } else {
            (slotDeg - desiredVisualGapDeg).coerceAtLeast(4f)
        }
        val prevCap = arcPaint.strokeCap
        arcPaint.strokeCap = if (useRoundCap) Paint.Cap.ROUND else Paint.Cap.BUTT

        val startOffset = (desiredVisualGapDeg / 2f) + effectiveCapDeg

        for (i in 0 until total) {
            val startAngle = -90f + (i * slotDeg) + startOffset
            val (segColor, segGlow) = colorProvider(i, total)
            if (glowPaint != null && segGlow != null) {
                val prevGlowCap = glowPaint.strokeCap
                glowPaint.strokeCap = arcPaint.strokeCap
                glowPaint.color = segGlow
                canvas.drawArc(oval, startAngle, drawnSweep, false, glowPaint)
                glowPaint.strokeCap = prevGlowCap
            }
            arcPaint.color = segColor
            canvas.drawArc(oval, startAngle, drawnSweep, false, arcPaint)
        }

        arcPaint.strokeCap = prevCap
    }

    private fun drawCheckmark(canvas: Canvas, cx: Float, cy: Float, radius: Float, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            this.color = color
            strokeWidth = (radius * 0.34f).coerceAtLeast(2.2f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val path = Path().apply {
            moveTo(cx - radius * 0.62f, cy + radius * 0.04f)
            lineTo(cx - radius * 0.14f, cy + radius * 0.52f)
            lineTo(cx + radius * 0.68f, cy - radius * 0.44f)
        }
        canvas.drawPath(path, p)
    }

    private fun drawFrozenCornerBadge(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        size: Float,
        width: Float,
        lightSurface: Boolean
    ) {
        val badgeR = (size * 0.195f).coerceAtLeast(5.5f)
        val borderWidth = (badgeR * 0.18f).coerceAtLeast(1.2f)
        val margin = borderWidth * 0.7f + 0.5f
        val badgeCx = (cx + radius * 0.72f).coerceAtMost(width - badgeR - margin)
        val badgeCy = (cy - radius * 0.72f).coerceAtLeast(badgeR + margin)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = if (lightSurface) Color.parseColor("#E0F2FE") else Color.parseColor("#FF0B2239")
        }
        canvas.drawCircle(badgeCx, badgeCy, badgeR, bgPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = borderWidth
            color = if (lightSurface) Color.parseColor("#0284C7") else Color.parseColor("#FF38BDF8")
        }
        canvas.drawCircle(badgeCx, badgeCy, badgeR - borderWidth * 0.5f, borderPaint)

        drawSnowflake(
            canvas = canvas,
            cx = badgeCx,
            cy = badgeCy,
            radius = badgeR * 0.62f,
            color = if (lightSurface) Color.parseColor("#0284C7") else Color.parseColor("#FFE0F2FE"),
            minStroke = 1.15f
        )
    }

    private fun drawSnowflake(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        color: Int,
        minStroke: Float = 1.8f
    ) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            this.color = color
            strokeWidth = (radius * 0.22f).coerceAtLeast(minStroke)
            strokeCap = Paint.Cap.ROUND
        }
        val branchLen = radius * 0.32f
        for (i in 0 until 6) {
            val angleRad = Math.toRadians((i * 60 - 90).toDouble())
            val cosA = cos(angleRad).toFloat()
            val sinA = sin(angleRad).toFloat()
            val ex = cx + radius * cosA
            val ey = cy + radius * sinA
            canvas.drawLine(cx, cy, ex, ey, p)

            val bx = cx + radius * 0.62f * cosA
            val by = cy + radius * 0.62f * sinA
            val leftRad = angleRad + Math.toRadians(42.0)
            val rightRad = angleRad - Math.toRadians(42.0)
            canvas.drawLine(bx, by, bx + branchLen * cos(leftRad).toFloat(), by + branchLen * sin(leftRad).toFloat(), p)
            canvas.drawLine(bx, by, bx + branchLen * cos(rightRad).toFloat(), by + branchLen * sin(rightRad).toFloat(), p)
        }
    }

    private fun drawCenteredText(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        text: String,
        color: Int
    ) {
        val factor = when {
            text.length <= 2 -> 0.34f
            text.length == 3 -> 0.285f
            text.length == 4 -> 0.24f
            else -> 0.205f
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            this.color = color
            textAlign = Paint.Align.CENTER
            textSize = size * factor
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val fm = textPaint.fontMetrics
        val baselineY = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(text, cx, baselineY, textPaint)
    }
}
