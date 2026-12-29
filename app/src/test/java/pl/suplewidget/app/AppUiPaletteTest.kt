package pl.suplewidget.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUiPaletteTest {

    @Test
    fun forTheme_returnsLightOnlyForLightMode_andDarkForAllOtherModes() {
        assertTrue(AppUiPalette.forTheme(AppThemeMode.LIGHT).isLight)
        assertEquals(AppUiPalette.LIGHT, AppUiPalette.forTheme(AppThemeMode.LIGHT))

        val darkModes = listOf(
            AppThemeMode.DARK,
            AppThemeMode.WINTER,
            AppThemeMode.NEW_YEAR,
            AppThemeMode.CHRISTMAS,
            AppThemeMode.MATERIAL_YOU
        )
        darkModes.forEach { mode ->
            val palette = AppUiPalette.forTheme(mode)
            assertFalse("Expected dark palette for $mode", palette.isLight)
            assertEquals(AppUiPalette.DARK, palette)
        }
    }

    @Test
    fun contrastRatio_matchesWcagReferenceValues() {
        val bw = AppUiPalette.contrastRatio(0xFF000000.toInt(), 0xFFFFFFFF.toInt())
        assertEquals(21.0, bw, 0.05)

        val same = AppUiPalette.contrastRatio(0xFF123456.toInt(), 0xFF123456.toInt())
        assertEquals(1.0, same, 0.001)
    }

    @Test
    fun lightPalette_meetsWcagAA_forAllPrimarySecondaryAndAccentTextPairs() {
        val p = AppUiPalette.LIGHT

        val pairs = listOf(
            "textPrimary on screenBgTop" to (p.textPrimary to p.screenBgTop),
            "textPrimary on screenBgBottom" to (p.textPrimary to p.screenBgBottom),
            "textPrimary on panelBg" to (p.textPrimary to p.panelBg),
            "textPrimary on cardBg" to (p.textPrimary to p.cardBg),
            "textPrimary on cardElevatedBg" to (p.textPrimary to p.cardElevatedBg),
            "textPrimary on controlBg" to (p.textPrimary to p.controlBg),
            "textPrimary on inputBg" to (p.textPrimary to p.inputBg),
            "textPrimary on sheetBg" to (p.textPrimary to p.sheetBg),
            "textPrimary on waterCardBg" to (p.textPrimary to p.waterCardBg),
            "textPrimary on cardDoneBg" to (p.textPrimary to p.cardDoneBg),
            "textPrimary on cardDueBg" to (p.textPrimary to p.cardDueBg),
            "textPrimary on cardPartialBg" to (p.textPrimary to p.cardPartialBg),
            "textPrimary on cardAccentBg" to (p.textPrimary to p.cardAccentBg),
            "textSecondary on screenBgTop" to (p.textSecondary to p.screenBgTop),
            "textSecondary on panelBg" to (p.textSecondary to p.panelBg),
            "textSecondary on cardBg" to (p.textSecondary to p.cardBg),
            "textSecondary on cardElevatedBg" to (p.textSecondary to p.cardElevatedBg),
            "textSecondary on controlBg" to (p.textSecondary to p.controlBg),
            "textSecondary on sheetBg" to (p.textSecondary to p.sheetBg),
            "textSecondary on waterCardBg" to (p.textSecondary to p.waterCardBg),
            "textMuted on panelBg" to (p.textMuted to p.panelBg),
            "textMuted on cardBg" to (p.textMuted to p.cardBg),
            "textMuted on sheetBg" to (p.textMuted to p.sheetBg),
            "accentEmerald on cardBg" to (p.accentEmerald to p.cardBg),
            "accentEmerald on panelBg" to (p.accentEmerald to p.panelBg),
            "accentEmerald on cardDoneBg" to (p.accentEmerald to p.cardDoneBg),
            "accentEmerald on dockTabActiveBg" to (p.accentEmerald to p.dockTabActiveBg),
            "accentAmber on cardBg" to (p.accentAmber to p.cardBg),
            "accentAmber on panelBg" to (p.accentAmber to p.panelBg),
            "accentAmber on cardDueBg" to (p.accentAmber to p.cardDueBg),
            "accentBlue on cardBg" to (p.accentBlue to p.cardBg),
            "accentBlue on panelBg" to (p.accentBlue to p.panelBg),
            "accentBlue on waterCardBg" to (p.accentBlue to p.waterCardBg),
            "accentBlue on cardAccentBg" to (p.accentBlue to p.cardAccentBg),
            "accentDanger on cardBg" to (p.accentDanger to p.cardBg),
            "accentDanger on panelBg" to (p.accentDanger to p.panelBg),
            "accentPurple on cardBg" to (p.accentPurple to p.cardBg),
            "onPrimaryButton on primaryButtonBg" to (p.onPrimaryButton to p.primaryButtonBg),
            "onSecondaryButton on secondaryButtonBg" to (p.onSecondaryButton to p.secondaryButtonBg),
            "onDangerButton on dangerButtonBg" to (p.onDangerButton to p.dangerButtonBg),
            "pillNeutralText on pillNeutralBg" to (p.pillNeutralText to p.pillNeutralBg),
            "pillDoneText on pillDoneBg" to (p.pillDoneText to p.pillDoneBg),
            "pillAmberText on pillAmberBg" to (p.pillAmberText to p.pillAmberBg),
            "pillInfoText on pillInfoBg" to (p.pillInfoText to p.pillInfoBg),
            "pillDangerText on pillDangerBg" to (p.pillDangerText to p.pillDangerBg),
            "streakBadgeText on streakBadgeBg" to (p.streakBadgeText to p.streakBadgeBg),
            "freezeBtnText on freezeBtnBg" to (p.freezeBtnText to p.freezeBtnBg),
            "freezeBtnActiveText on freezeBtnActiveBg" to (p.freezeBtnActiveText to p.freezeBtnActiveBg)
        )

        pairs.forEach { (label, pair) ->
            val ratio = AppUiPalette.contrastRatio(pair.first, pair.second)
            assertTrue(
                "WCAG AA failed for $label: ratio=${"%.2f".format(ratio)} < 4.5",
                ratio >= 4.5
            )
        }
    }

    @Test
    fun lightPalette_maintainsSurfaceSeparation_betweenScreenAndCards() {
        val p = AppUiPalette.LIGHT
        assertTrue(p.screenBgTop != p.cardBg)
        assertTrue(p.screenBgTop != p.panelBg)
        assertTrue(p.panelBg != p.panelStroke)
        assertTrue(p.cardBg != p.cardStroke)
        assertTrue(p.panelBg != p.cardElevatedBg)
    }

    @Test
    fun darkPalette_preservesOriginalObsidianTokens() {
        val d = AppUiPalette.DARK
        assertFalse(d.isLight)
        assertEquals(0xFFF8FAFC.toInt(), d.textPrimary)
        assertEquals(0xFF94A3B8.toInt(), d.textSecondary)
        assertEquals(0xFF34D399.toInt(), d.accentEmerald)
        assertEquals(0xFF041614.toInt(), d.onPrimaryButton)
    }
}
