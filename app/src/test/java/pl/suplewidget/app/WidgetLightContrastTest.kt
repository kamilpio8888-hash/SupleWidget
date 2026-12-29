package pl.suplewidget.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class WidgetLightContrastTest {

    private fun relativeLuminance(argb: Int): Double {
        fun channel(c: Int): Double {
            val s = c / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b)
    }

    private fun contrastRatio(fgArgb: Int, bgArgb: Int): Double {
        val l1 = relativeLuminance(fgArgb)
        val l2 = relativeLuminance(bgArgb)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    @Test
    fun `LIGHT theme uses dedicated light streak pill and high-contrast amber-brown text`() {
        assertEquals(R.drawable.bg_streak_badge_light, WidgetUpdater.resolveStreakBadgeBackgroundRes(AppThemeMode.LIGHT))
        val streakText = WidgetUpdater.resolveStreakTextColor(AppThemeMode.LIGHT)
        // Przyblizony jasny kolor pigułki passy na jasnym tle widgetu (#F5FFFFFF + #33F59E0B)
        val lightPillApproxBg = 0xFFFBF0D9.toInt()
        val ratio = contrastRatio(streakText, lightPillApproxBg)
        assertTrue("Expected LIGHT streak contrast >= 4.5, got $ratio", ratio >= 4.5)
    }

    @Test
    fun `LIGHT theme full widget badges and low-stock text have WCAG AA contrast on light cards`() {
        val lightPendingText = 0xFF475569.toInt()
        val (doneTxt, doneCol) = WidgetUpdater.resolveFullCardBadgeStyle(
            mode = AppThemeMode.LIGHT,
            isDone = true,
            isPartial = false,
            count = 1,
            target = 1,
            fallbackPendingColor = lightPendingText
        )
        assertEquals("✓", doneTxt)
        assertTrue(
            "Expected LIGHT done badge contrast >= 4.5 on bg_card_done_light (#DCFCE7)",
            contrastRatio(doneCol, 0xFFDCFCE7.toInt()) >= 4.5
        )

        val (partialTxt, partialCol) = WidgetUpdater.resolveFullCardBadgeStyle(
            mode = AppThemeMode.LIGHT,
            isDone = false,
            isPartial = true,
            count = 1,
            target = 2,
            fallbackPendingColor = lightPendingText
        )
        assertEquals("● ○", partialTxt)
        assertTrue(
            "Expected LIGHT partial badge contrast >= 4.5 on bg_card_partial_light (#FEF3C7)",
            contrastRatio(partialCol, 0xFFFEF3C7.toInt()) >= 4.5
        )

        val lowStockCol = WidgetUpdater.resolveLowStockTextColor(AppThemeMode.LIGHT)
        assertTrue(
            "Expected LIGHT low-stock contrast >= 4.5 on light card (#F8FAFC)",
            contrastRatio(lowStockCol, 0xFFF8FAFC.toInt()) >= 4.5
        )
    }

    @Test
    fun `LIGHT theme compact widget status colors have WCAG AA contrast for due partial and done states`() {
        val lightSecondary = 0xFF475569.toInt()

        val (dueTxt, dueCol) = WidgetUpdater.resolveCompactStatusStyle(
            mode = AppThemeMode.LIGHT,
            showResetConfirm = false,
            isDone = false,
            showDueGlow = true,
            isPartial = false,
            count = 0,
            target = 1,
            slotCount = 2,
            fallbackSecondaryColor = lightSecondary
        )
        assertEquals("TERAZ", dueTxt)
        assertTrue(
            "Expected LIGHT compact TERAZ contrast >= 4.5 on bg_card_due_light (#E0F2FE)",
            contrastRatio(dueCol, 0xFFE0F2FE.toInt()) >= 4.5
        )

        val (partialTxt, partialCol) = WidgetUpdater.resolveCompactStatusStyle(
            mode = AppThemeMode.LIGHT,
            showResetConfirm = false,
            isDone = false,
            showDueGlow = false,
            isPartial = true,
            count = 1,
            target = 2,
            slotCount = 2,
            fallbackSecondaryColor = lightSecondary
        )
        assertEquals("1/2", partialTxt)
        assertTrue(
            "Expected LIGHT compact partial contrast >= 4.5 on bg_card_partial_light (#FEF3C7)",
            contrastRatio(partialCol, 0xFFFEF3C7.toInt()) >= 4.5
        )

        val (doneTxt, doneCol) = WidgetUpdater.resolveCompactStatusStyle(
            mode = AppThemeMode.LIGHT,
            showResetConfirm = false,
            isDone = true,
            showDueGlow = false,
            isPartial = false,
            count = 1,
            target = 1,
            slotCount = 2,
            fallbackSecondaryColor = lightSecondary
        )
        assertEquals("✓", doneTxt)
        assertTrue(
            "Expected LIGHT compact done contrast >= 4.5 on bg_card_done_light (#DCFCE7)",
            contrastRatio(doneCol, 0xFFDCFCE7.toInt()) >= 4.5
        )
    }

    @Test
    fun `seasonal and dark themes keep their existing widget accent colors unchanged`() {
        assertEquals(R.drawable.bg_streak_badge_new_year, WidgetUpdater.resolveStreakBadgeBackgroundRes(AppThemeMode.NEW_YEAR))
        assertEquals(0xFFFDE68A.toInt(), WidgetUpdater.resolveStreakTextColor(AppThemeMode.NEW_YEAR))
        assertEquals(R.drawable.bg_streak_badge_winter, WidgetUpdater.resolveStreakBadgeBackgroundRes(AppThemeMode.WINTER))
        assertEquals(0xFFCCFBF1.toInt(), WidgetUpdater.resolveStreakTextColor(AppThemeMode.WINTER))
        assertEquals(R.drawable.bg_streak_badge_christmas, WidgetUpdater.resolveStreakBadgeBackgroundRes(AppThemeMode.CHRISTMAS))
        assertEquals(0xFFFEF3C7.toInt(), WidgetUpdater.resolveStreakTextColor(AppThemeMode.CHRISTMAS))
        assertEquals(R.drawable.bg_streak_badge, WidgetUpdater.resolveStreakBadgeBackgroundRes(AppThemeMode.DARK))
        assertEquals(0xFFFDBA74.toInt(), WidgetUpdater.resolveStreakTextColor(AppThemeMode.DARK))

        val (nyCompactDueTxt, nyCompactDueCol) = WidgetUpdater.resolveCompactStatusStyle(
            mode = AppThemeMode.NEW_YEAR,
            showResetConfirm = false,
            isDone = false,
            showDueGlow = true,
            isPartial = false,
            count = 0,
            target = 1,
            slotCount = 2,
            fallbackSecondaryColor = 0xFFCBD5E1.toInt()
        )
        assertEquals("TERAZ", nyCompactDueTxt)
        assertEquals(0xFFFDE68A.toInt(), nyCompactDueCol)

        val (xmasDoneTxt, xmasDoneCol) = WidgetUpdater.resolveFullCardBadgeStyle(
            mode = AppThemeMode.CHRISTMAS,
            isDone = true,
            isPartial = false,
            count = 1,
            target = 1,
            fallbackPendingColor = 0xFFFCD34D.toInt()
        )
        assertEquals("★", xmasDoneTxt)
        assertEquals(0xFFFDE68A.toInt(), xmasDoneCol)
    }
}
