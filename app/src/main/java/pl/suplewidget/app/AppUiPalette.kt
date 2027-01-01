package pl.suplewidget.app

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.View
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Centralna paleta kolorow interfejsu aplikacji (wewnatrz Activity, zakladek i Bottom Sheetow).
 * Wszystkie tokeny sa czystymi wartosciami ARGB Int (bez android.graphics.Color.parseColor),
 * dzieki czemu paleta i obliczenia kontrastu WCAG AA sa w pelni testowalne w czystym JUnit.
 */
data class AppUiPalette(
    val isLight: Boolean,
    // Powierzchnie glowne i tla
    val screenBgTop: Int,
    val screenBgBottom: Int,
    val panelBg: Int,
    val panelStroke: Int,
    val cardBg: Int,
    val cardStroke: Int,
    val cardElevatedBg: Int,
    val cardElevatedStroke: Int,
    val cardDoneBg: Int,
    val cardDoneStroke: Int,
    val cardDueBg: Int,
    val cardDueStroke: Int,
    val cardPartialBg: Int,
    val cardPartialStroke: Int,
    val cardAccentBg: Int,
    val cardAccentStroke: Int,
    val waterCardBg: Int,
    val waterCardStroke: Int,
    val controlBg: Int,
    val controlStroke: Int,
    val inputBg: Int,
    val inputStroke: Int,
    val dockBg: Int,
    val dockStroke: Int,
    val dockTabActiveBg: Int,
    val dockTabActiveStroke: Int,
    val sheetBg: Int,
    val sheetStroke: Int,
    val sheetHandle: Int,
    val iconCircleBg: Int,
    val iconCircleStroke: Int,
    val divider: Int,
    // Typografia i ikony neutralne
    val textPrimary: Int,
    val textSecondary: Int,
    val textMuted: Int,
    val iconNeutral: Int,
    // Akcenty o zweryfikowanym kontrascie
    val accentEmerald: Int,
    val accentAmber: Int,
    val accentBlue: Int,
    val accentDanger: Int,
    val accentPurple: Int,
    // Przyciski
    val primaryButtonBg: Int,
    val primaryButtonEndBg: Int,
    val onPrimaryButton: Int,
    val secondaryButtonBg: Int,
    val secondaryButtonStroke: Int,
    val onSecondaryButton: Int,
    val dangerButtonBg: Int,
    val dangerButtonStroke: Int,
    val onDangerButton: Int,
    // Pigulki i odznaki
    val pillNeutralBg: Int,
    val pillNeutralStroke: Int,
    val pillNeutralText: Int,
    val pillDoneBg: Int,
    val pillDoneStroke: Int,
    val pillDoneText: Int,
    val pillAmberBg: Int,
    val pillAmberStroke: Int,
    val pillAmberText: Int,
    val pillInfoBg: Int,
    val pillInfoStroke: Int,
    val pillInfoText: Int,
    val pillDangerBg: Int,
    val pillDangerStroke: Int,
    val pillDangerText: Int,
    val streakBadgeBg: Int,
    val streakBadgeStroke: Int,
    val streakBadgeText: Int,
    val freezeBtnBg: Int,
    val freezeBtnStroke: Int,
    val freezeBtnText: Int,
    val freezeBtnActiveBg: Int,
    val freezeBtnActiveStroke: Int,
    val freezeBtnActiveText: Int,
    // Przelaczniki i kontrolki
    val switchThumbOn: Int,
    val switchThumbOff: Int,
    val switchTrackOn: Int,
    val switchTrackOff: Int,
    val seekTrackBg: Int,
    val ringTrack: Int
) {

    /**
     * Mapuje dowolny kolor zapisany dotychczas pod motyw ciemny na kontrastowy odpowiednik
     * dla trybu LIGHT; w motywach ciemnych i sezonowych zwraca dokladnie wejsciowy kolor.
     */
    fun adaptTextColor(darkHex: String): Int {
        val parsed = Color.parseColor(darkHex)
        if (!isLight) return parsed
        return when (darkHex.uppercase()) {
            "#F8FAFC", "#FFFFFF", "#F1F5F9" -> textPrimary
            "#E2E8F0", "#CBD5E1" -> textPrimary
            "#94A3B8", "#7C8FA6", "#64748B" -> textSecondary
            "#34D399", "#6EE7B7", "#A7F3D0", "#2DD4BF", "#10B981", "#68C9A6", "#2B9E78" -> accentEmerald
            "#38BDF8", "#7DD3FC", "#BAE6FD", "#E0F2FE", "#22D3EE" -> accentBlue
            "#FBBF24", "#FDE68A", "#F59E0B", "#FB923C", "#F5D07A" -> accentAmber
            "#FDBA74" -> streakBadgeText
            "#FCA5A5", "#FDA4AF" -> accentDanger
            "#A78BFA", "#818CF8" -> accentPurple
            "#041614", "#042F2E" -> onPrimaryButton
            "#1C1003" -> pillAmberText
            else -> parsed
        }
    }

    /**
     * Mapuje kolor tintu ikony na kontrastowy odpowiednik dla trybu LIGHT.
     */
    fun adaptIconTint(darkHex: String): Int {
        return adaptTextColor(darkHex)
    }

    companion object {
        val DARK = AppUiPalette(
            isLight = false,
            screenBgTop = 0xFF070D19.toInt(),
            screenBgBottom = 0xFF04070E.toInt(),
            panelBg = 0xEB0F192B.toInt(),
            panelStroke = 0x18CBD5E1.toInt(),
            cardBg = 0xEE0F192B.toInt(),
            cardStroke = 0x16CBD5E1.toInt(),
            cardElevatedBg = 0xEE111C2E.toInt(),
            cardElevatedStroke = 0x1ACBD5E1.toInt(),
            cardDoneBg = 0xEE0C1D1F.toInt(),
            cardDoneStroke = 0x332B9E78.toInt(),
            cardDueBg = 0xEE201609.toInt(),
            cardDueStroke = 0x80F59E0B.toInt(),
            cardPartialBg = 0xEE101F25.toInt(),
            cardPartialStroke = 0x332DD4BF.toInt(),
            cardAccentBg = 0xEE0C1C2E.toInt(),
            cardAccentStroke = 0x4438BDF8.toInt(),
            waterCardBg = 0xEC0C1728.toInt(),
            waterCardStroke = 0x1E38BDF8.toInt(),
            controlBg = 0xFF132238.toInt(),
            controlStroke = 0xFF284162.toInt(),
            inputBg = 0xFF0B1424.toInt(),
            inputStroke = 0xFF243B59.toInt(),
            dockBg = 0xF20B131E.toInt(),
            dockStroke = 0x33CBD5E1.toInt(),
            dockTabActiveBg = 0x1B2B9E78.toInt(),
            dockTabActiveStroke = 0x00000000,
            sheetBg = 0xFF0B1320.toInt(),
            sheetStroke = 0xFF1E324B.toInt(),
            sheetHandle = 0xFF334155.toInt(),
            iconCircleBg = 0xFF1A2940.toInt(),
            iconCircleStroke = 0x00000000,
            divider = 0x1F94A3B8.toInt(),
            textPrimary = 0xFFF8FAFC.toInt(),
            textSecondary = 0xFF94A3B8.toInt(),
            textMuted = 0xFF64748B.toInt(),
            iconNeutral = 0xFF94A3B8.toInt(),
            accentEmerald = 0xFF34D399.toInt(),
            accentAmber = 0xFFFBBF24.toInt(),
            accentBlue = 0xFF38BDF8.toInt(),
            accentDanger = 0xFFFCA5A5.toInt(),
            accentPurple = 0xFFA78BFA.toInt(),
            primaryButtonBg = 0xFF2B9E78.toInt(),
            primaryButtonEndBg = 0xFF2B9E78.toInt(),
            onPrimaryButton = 0xFF041614.toInt(),
            secondaryButtonBg = 0xFF1A2A40.toInt(),
            secondaryButtonStroke = 0x00000000,
            onSecondaryButton = 0xFFE2E8F0.toInt(),
            dangerButtonBg = 0x2AEF4444.toInt(),
            dangerButtonStroke = 0x00000000,
            onDangerButton = 0xFFFDA4AF.toInt(),
            pillNeutralBg = 0xFF1C2C42.toInt(),
            pillNeutralStroke = 0x00000000,
            pillNeutralText = 0xFFCBD5E1.toInt(),
            pillDoneBg = 0x2610B981.toInt(),
            pillDoneStroke = 0x00000000,
            pillDoneText = 0xFF6EE7B7.toInt(),
            pillAmberBg = 0x28F59E0B.toInt(),
            pillAmberStroke = 0x00000000,
            pillAmberText = 0xFFFDE68A.toInt(),
            pillInfoBg = 0x2B38BDF8.toInt(),
            pillInfoStroke = 0x00000000,
            pillInfoText = 0xFFE0F2FE.toInt(),
            pillDangerBg = 0x2AEF4444.toInt(),
            pillDangerStroke = 0x00000000,
            pillDangerText = 0xFFFCA5A5.toInt(),
            streakBadgeBg = 0x26F97316.toInt(),
            streakBadgeStroke = 0x00000000,
            streakBadgeText = 0xFFFDBA74.toInt(),
            freezeBtnBg = 0x2438BDF8.toInt(),
            freezeBtnStroke = 0x00000000,
            freezeBtnText = 0xFFE0F2FE.toInt(),
            freezeBtnActiveBg = 0xCC0284C7.toInt(),
            freezeBtnActiveStroke = 0x00000000,
            freezeBtnActiveText = 0xFFE0F2FE.toInt(),
            switchThumbOn = 0xFFFFFFFF.toInt(),
            switchThumbOff = 0xFF94A3B8.toInt(),
            switchTrackOn = 0xFF10B981.toInt(),
            switchTrackOff = 0xFF24364E.toInt(),
            seekTrackBg = 0xFF1E324B.toInt(),
            ringTrack = 0xFF1A273B.toInt()
        )

        val LIGHT = AppUiPalette(
            isLight = true,
            screenBgTop = 0xFFEFF4F9.toInt(),
            screenBgBottom = 0xFFE6EEF6.toInt(),
            panelBg = 0xFFFFFFFF.toInt(),
            panelStroke = 0xFFDCE5F0.toInt(),
            cardBg = 0xFFFFFFFF.toInt(),
            cardStroke = 0xFFD8E2EE.toInt(),
            cardElevatedBg = 0xFFF5F8FC.toInt(),
            cardElevatedStroke = 0xFFDCE5F0.toInt(),
            cardDoneBg = 0xFFECFDF5.toInt(),
            cardDoneStroke = 0xFFA7F3D0.toInt(),
            cardDueBg = 0xFFFFFBEB.toInt(),
            cardDueStroke = 0xFFF59E0B.toInt(),
            cardPartialBg = 0xFFF0FDF4.toInt(),
            cardPartialStroke = 0xFFBBF7D0.toInt(),
            cardAccentBg = 0xFFF0F9FF.toInt(),
            cardAccentStroke = 0xFFBAE6FD.toInt(),
            waterCardBg = 0xFFF0F9FF.toInt(),
            waterCardStroke = 0xFFCEE8FA.toInt(),
            controlBg = 0xFFF1F5F9.toInt(),
            controlStroke = 0xFFD8E2EE.toInt(),
            inputBg = 0xFFFFFFFF.toInt(),
            inputStroke = 0xFFCBD5E1.toInt(),
            dockBg = 0xF5FFFFFF.toInt(),
            dockStroke = 0xFFD5E0EC.toInt(),
            dockTabActiveBg = 0xFFE6F7F1.toInt(),
            dockTabActiveStroke = 0x00000000,
            sheetBg = 0xFFFFFFFF.toInt(),
            sheetStroke = 0xFFD5E0EC.toInt(),
            sheetHandle = 0xFFCBD5E1.toInt(),
            iconCircleBg = 0xFFF1F5F9.toInt(),
            iconCircleStroke = 0x00000000,
            divider = 0x1A0F172A.toInt(),
            textPrimary = 0xFF0F172A.toInt(),
            textSecondary = 0xFF475569.toInt(),
            textMuted = 0xFF4B5563.toInt(),
            iconNeutral = 0xFF475569.toInt(),
            accentEmerald = 0xFF047857.toInt(),
            accentAmber = 0xFFB45309.toInt(),
            accentBlue = 0xFF0369A1.toInt(),
            accentDanger = 0xFFBE123C.toInt(),
            accentPurple = 0xFF6D28D9.toInt(),
            primaryButtonBg = 0xFF047857.toInt(),
            primaryButtonEndBg = 0xFF047857.toInt(),
            onPrimaryButton = 0xFFFFFFFF.toInt(),
            secondaryButtonBg = 0xFFF1F5F9.toInt(),
            secondaryButtonStroke = 0x00000000,
            onSecondaryButton = 0xFF0F172A.toInt(),
            dangerButtonBg = 0xFFFFE4E6.toInt(),
            dangerButtonStroke = 0x00000000,
            onDangerButton = 0xFF9F1239.toInt(),
            pillNeutralBg = 0xFFF1F5F9.toInt(),
            pillNeutralStroke = 0x00000000,
            pillNeutralText = 0xFF334155.toInt(),
            pillDoneBg = 0xFFD1FAE5.toInt(),
            pillDoneStroke = 0x00000000,
            pillDoneText = 0xFF065F46.toInt(),
            pillAmberBg = 0xFFFEF3C7.toInt(),
            pillAmberStroke = 0x00000000,
            pillAmberText = 0xFF92400E.toInt(),
            pillInfoBg = 0xFFE0F2FE.toInt(),
            pillInfoStroke = 0x00000000,
            pillInfoText = 0xFF075985.toInt(),
            pillDangerBg = 0xFFFFE4E6.toInt(),
            pillDangerStroke = 0x00000000,
            pillDangerText = 0xFF9F1239.toInt(),
            streakBadgeBg = 0xFFFFEDD5.toInt(),
            streakBadgeStroke = 0x00000000,
            streakBadgeText = 0xFF9A3412.toInt(),
            freezeBtnBg = 0xFFE0F2FE.toInt(),
            freezeBtnStroke = 0x00000000,
            freezeBtnText = 0xFF075985.toInt(),
            freezeBtnActiveBg = 0xFFBAE6FD.toInt(),
            freezeBtnActiveStroke = 0x00000000,
            freezeBtnActiveText = 0xFF0C4A6E.toInt(),
            switchThumbOn = 0xFFFFFFFF.toInt(),
            switchThumbOff = 0xFFFFFFFF.toInt(),
            switchTrackOn = 0xFF047857.toInt(),
            switchTrackOff = 0xFFCBD5E1.toInt(),
            seekTrackBg = 0xFFCBD5E1.toInt(),
            ringTrack = 0xFFE2E8F0.toInt()
        )

        /**
         * Aktualna niemutowalna paleta danych (nie przechowuje zadnego Context ani View).
         * Odswiezana natychmiast w MainActivity.applyAppFestiveAtmosphere().
         */
        @Volatile
        var current: AppUiPalette = DARK

        fun forTheme(mode: AppThemeMode): AppUiPalette {
            return if (mode == AppThemeMode.LIGHT) LIGHT else DARK
        }

        /**
         * Wspolczynnik kontrastu WCAG 2.1 (1.0 .. 21.0) dla dwoch nieprzezroczystych kolorow ARGB.
         */
        fun contrastRatio(foregroundArgb: Int, backgroundArgb: Int): Double {
            val l1 = relativeLuminance(foregroundArgb)
            val l2 = relativeLuminance(backgroundArgb)
            val lighter = max(l1, l2)
            val darker = min(l1, l2)
            return (lighter + 0.05) / (darker + 0.05)
        }

        fun relativeLuminance(argb: Int): Double {
            val r = linearizeChannel(((argb ushr 16) and 0xFF) / 255.0)
            val g = linearizeChannel(((argb ushr 8) and 0xFF) / 255.0)
            val b = linearizeChannel((argb and 0xFF) / 255.0)
            return 0.2126 * r + 0.7152 * g + 0.0722 * b
        }

        private fun linearizeChannel(c: Double): Double {
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }

        /**
         * Ustawia tlo widoku: w motywach ciemnych i sezonowych uzywa dokladnie dotychczasowego
         * zasobu XML (zero zmian wizualnych), a w trybie LIGHT buduje lekki, spojny GradientDrawable
         * z tokenow palety LIGHT oraz zaokraglen z res/values/dimens.xml.
         */
        fun applySurface(view: View, darkDrawableRes: Int, palette: AppUiPalette = current) {
            if (!palette.isLight) {
                view.setBackgroundResource(darkDrawableRes)
                return
            }
            view.background = buildLightDrawable(view.context, darkDrawableRes, palette)
        }

        fun buildLightScreenBackground(palette: AppUiPalette = current): Drawable {
            return GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(palette.screenBgTop, palette.screenBgBottom)
            )
        }

        /**
         * Buduje zaokrąglony pasek postępu karty „Woda” z zawsze widocznym, stonowanym neutralnym torem
         * (również przy 0% / 0 ml) dopasowanym do aktualnej palety (Jasny vs ciemne i sezonowe).
         */
        fun buildWaterProgressDrawable(
            context: Context,
            reached: Boolean,
            palette: AppUiPalette = current
        ): LayerDrawable {
            val radius = context.resources.getDimension(R.dimen.radius_pill)
            val trackColor = if (palette.isLight) 0xFFD5E3F0.toInt() else palette.seekTrackBg
            val fillColor = when {
                reached -> palette.primaryButtonBg
                palette.isLight -> 0xFF0284C7.toInt()
                else -> palette.accentBlue
            }

            val trackShape = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radius
                setColor(trackColor)
            }
            val fillShape = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radius
                setColor(fillColor)
            }
            val clipProgress = android.graphics.drawable.ClipDrawable(
                fillShape,
                android.view.Gravity.START,
                android.graphics.drawable.ClipDrawable.HORIZONTAL
            )
            return LayerDrawable(arrayOf(trackShape, clipProgress)).apply {
                setId(0, android.R.id.background)
                setId(1, android.R.id.progress)
            }
        }

        private fun makeRounded(
            context: Context,
            fillColor: Int,
            strokeColor: Int? = null,
            strokeDp: Float = 1f,
            radiusDimen: Int = R.dimen.radius_card,
            topOnly: Boolean = false
        ): GradientDrawable {
            val d = context.resources.displayMetrics.density
            val radius = context.resources.getDimension(radiusDimen)
            return GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(fillColor)
                if (topOnly) {
                    cornerRadii = floatArrayOf(radius, radius, radius, radius, 0f, 0f, 0f, 0f)
                } else {
                    cornerRadius = radius
                }
                if (strokeColor != null && (strokeColor ushr 24) != 0) {
                    setStroke((strokeDp * d).toInt().coerceAtLeast(1), strokeColor)
                }
            }
        }

        private fun makeGradientRounded(
            context: Context,
            startColor: Int,
            endColor: Int,
            strokeColor: Int? = null,
            strokeDp: Float = 1f,
            radiusDimen: Int = R.dimen.radius_control,
            isOval: Boolean = false
        ): GradientDrawable {
            val d = context.resources.displayMetrics.density
            return GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(startColor, endColor)
            ).apply {
                shape = if (isOval) GradientDrawable.OVAL else GradientDrawable.RECTANGLE
                if (!isOval) {
                    cornerRadius = context.resources.getDimension(radiusDimen)
                }
                if (strokeColor != null && (strokeColor ushr 24) != 0) {
                    setStroke((strokeDp * d).toInt().coerceAtLeast(1), strokeColor)
                }
            }
        }

        private fun makeLightGlassSurface(
            context: Context,
            fillColor: Int,
            strokeColor: Int,
            sheenTopColor: Int,
            radiusDimen: Int,
            topOnly: Boolean
        ): Drawable {
            val d = context.resources.displayMetrics.density
            val insetPx = (1 * d).toInt().coerceAtLeast(1)
            val outerRadius = context.resources.getDimension(radiusDimen)
            val innerRadius = (outerRadius - insetPx).coerceAtLeast(0f)

            val base = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(fillColor)
                setStroke(insetPx, strokeColor)
                if (topOnly) {
                    cornerRadii = floatArrayOf(outerRadius, outerRadius, outerRadius, outerRadius, 0f, 0f, 0f, 0f)
                } else {
                    cornerRadius = outerRadius
                }
            }
            val topRimSheen = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(sheenTopColor, 0x18FFFFFF, 0x00FFFFFF)
            ).apply {
                shape = GradientDrawable.RECTANGLE
                if (topOnly) {
                    cornerRadii = floatArrayOf(innerRadius, innerRadius, innerRadius, innerRadius, 0f, 0f, 0f, 0f)
                } else {
                    cornerRadius = innerRadius
                }
            }
            return LayerDrawable(arrayOf(base, topRimSheen)).apply {
                setLayerInset(1, insetPx, insetPx, insetPx, insetPx)
            }
        }

        fun buildLightDrawable(context: Context, darkDrawableRes: Int, p: AppUiPalette = LIGHT): Drawable {
            return when (darkDrawableRes) {
                R.drawable.bg_obsidian_panel,
                R.drawable.bg_obsidian_panel_new_year,
                R.drawable.bg_obsidian_panel_new_year_glass,
                R.drawable.bg_bento_group,
                R.drawable.bg_obsidian_welcome_card -> makeRounded(
                    context, p.panelBg, p.panelStroke, strokeDp = 1f, radiusDimen = R.dimen.radius_panel
                )

                R.drawable.bg_fluid_glass_panel -> makeRounded(
                    context, p.cardElevatedBg, null, radiusDimen = R.dimen.radius_card
                )

                R.drawable.bg_bento_card,
                R.drawable.bg_obsidian_card_pending,
                R.drawable.bg_obsidian_template_card -> makeRounded(
                    context, p.cardBg, p.cardStroke, strokeDp = 1f, radiusDimen = R.dimen.radius_card
                )

                R.drawable.bg_card_pending -> makeRounded(
                    context, p.cardElevatedBg, p.cardElevatedStroke, strokeDp = 1f, radiusDimen = R.dimen.radius_card
                )

                R.drawable.bg_bento_card_accent,
                R.drawable.bg_fluid_card_cyan -> makeRounded(
                    context, p.cardAccentBg, p.cardAccentStroke, strokeDp = 1.1f, radiusDimen = R.dimen.radius_card
                )

                R.drawable.bg_obsidian_water_card -> makeRounded(
                    context, p.waterCardBg, p.waterCardStroke, strokeDp = 1f, radiusDimen = R.dimen.radius_panel
                )

                R.drawable.bg_obsidian_card_done,
                R.drawable.bg_interaction_synergy -> makeRounded(
                    context, p.cardDoneBg, p.cardDoneStroke, strokeDp = 1f, radiusDimen = R.dimen.radius_card
                )

                R.drawable.bg_day_full -> makeRounded(
                    context, p.primaryButtonBg, null, radiusDimen = R.dimen.radius_pill
                )

                R.drawable.bg_obsidian_card_due,
                R.drawable.bg_card_due -> makeRounded(
                    context, p.cardDueBg, p.cardDueStroke, strokeDp = 1.4f, radiusDimen = R.dimen.radius_card
                )

                R.drawable.bg_obsidian_card_partial -> makeRounded(
                    context, p.cardPartialBg, p.cardPartialStroke, strokeDp = 1f, radiusDimen = R.dimen.radius_card
                )

                R.drawable.bg_interaction_conflict -> makeRounded(
                    context, p.pillDangerBg, null, radiusDimen = R.dimen.radius_card
                )

                R.drawable.bg_tile_drop_target -> makeRounded(
                    context, p.cardAccentBg, p.accentEmerald, strokeDp = 2f, radiusDimen = R.dimen.radius_card
                )

                R.drawable.bg_obsidian_dock -> makeLightGlassSurface(
                    context = context,
                    fillColor = 0xF2FFFFFF.toInt(),
                    strokeColor = p.dockStroke,
                    sheenTopColor = 0xCCFFFFFF.toInt(),
                    radiusDimen = R.dimen.radius_panel,
                    topOnly = false
                )

                R.drawable.bg_obsidian_dock_tab_active -> makeRounded(
                    context, p.dockTabActiveBg, null, radiusDimen = R.dimen.radius_card
                )

                R.drawable.bg_obsidian_dock_add -> makeGradientRounded(
                    context, p.primaryButtonBg, p.primaryButtonBg, strokeColor = null, isOval = true
                )

                R.drawable.bg_sheet_container -> makeLightGlassSurface(
                    context = context,
                    fillColor = 0xFCFFFFFF.toInt(),
                    strokeColor = p.sheetStroke,
                    sheenTopColor = 0xD9FFFFFF.toInt(),
                    radiusDimen = R.dimen.radius_panel,
                    topOnly = true
                )

                R.drawable.bg_sheet_handle -> makeRounded(
                    context, p.sheetHandle, null, radiusDimen = R.dimen.radius_pill
                )

                R.drawable.bg_sheet_close_btn,
                R.drawable.bg_obsidian_icon_circle,
                R.drawable.bg_circle_btn -> makeRounded(
                    context, p.iconCircleBg, p.iconCircleStroke, strokeDp = 1f, radiusDimen = R.dimen.radius_pill
                )

                R.drawable.bg_bento_icon_badge -> makeRounded(
                    context, p.iconCircleBg, p.iconCircleStroke, strokeDp = 1f, radiusDimen = R.dimen.radius_control
                )

                R.drawable.bg_sheet_btn_primary -> makeGradientRounded(
                    context, p.primaryButtonEndBg, p.primaryButtonBg, strokeColor = null, radiusDimen = R.dimen.radius_control
                )

                R.drawable.bg_sheet_btn_secondary -> makeRounded(
                    context, p.secondaryButtonBg, p.secondaryButtonStroke, strokeDp = 1f, radiusDimen = R.dimen.radius_control
                )

                R.drawable.bg_sheet_btn_danger -> makeRounded(
                    context, p.dangerButtonBg, p.dangerButtonStroke, strokeDp = 1f, radiusDimen = R.dimen.radius_control
                )

                R.drawable.bg_input -> makeRounded(
                    context, p.inputBg, p.inputStroke, strokeDp = 1.2f, radiusDimen = R.dimen.radius_control
                )

                R.drawable.bg_segmented_track -> makeRounded(
                    context, p.controlBg, p.controlStroke, strokeDp = 1f, radiusDimen = R.dimen.radius_control
                )

                R.drawable.bg_segmented_active -> makeGradientRounded(
                    context, p.primaryButtonEndBg, p.primaryButtonBg, strokeColor = null, radiusDimen = R.dimen.radius_control
                )

                R.drawable.bg_pill_neutral,
                R.drawable.bg_group_chip_pending -> makeRounded(
                    context, p.pillNeutralBg, p.pillNeutralStroke, strokeDp = 1f, radiusDimen = R.dimen.radius_pill
                )

                R.drawable.bg_pill_done,
                R.drawable.bg_version_badge,
                R.drawable.bg_group_chip_done -> makeRounded(
                    context, p.pillDoneBg, p.pillDoneStroke, strokeDp = 1f, radiusDimen = R.dimen.radius_pill
                )

                R.drawable.bg_pill_amber,
                R.drawable.bg_due_now_pill -> makeRounded(
                    context, p.pillAmberBg, p.pillAmberStroke, strokeDp = 1f, radiusDimen = R.dimen.radius_pill
                )

                R.drawable.bg_pill_danger -> makeRounded(
                    context, p.pillDangerBg, p.pillDangerStroke, strokeDp = 1f, radiusDimen = R.dimen.radius_pill
                )

                R.drawable.bg_version_badge_update,
                R.drawable.bg_group_chip_next -> makeRounded(
                    context, p.pillInfoBg, p.pillInfoStroke, strokeDp = 1f, radiusDimen = R.dimen.radius_pill
                )

                R.drawable.bg_streak_badge -> makeRounded(
                    context, p.streakBadgeBg, p.streakBadgeStroke, strokeDp = 1f, radiusDimen = R.dimen.radius_pill
                )

                R.drawable.bg_btn_freeze -> makeRounded(
                    context, p.freezeBtnBg, p.freezeBtnStroke, strokeDp = 1f, radiusDimen = R.dimen.radius_control
                )

                R.drawable.bg_btn_freeze_active -> makeRounded(
                    context, p.freezeBtnActiveBg, p.freezeBtnActiveStroke, strokeDp = 1f, radiusDimen = R.dimen.radius_control
                )

                else -> makeRounded(
                    context, p.cardBg, p.cardStroke, strokeDp = 1f, radiusDimen = R.dimen.radius_card
                )
            }
        }
    }
}

fun View.setThemedBackgroundResource(darkDrawableRes: Int) {
    AppUiPalette.applySurface(this, darkDrawableRes)
}

fun themedColor(darkHex: String): Int {
    return AppUiPalette.current.adaptTextColor(darkHex)
}
