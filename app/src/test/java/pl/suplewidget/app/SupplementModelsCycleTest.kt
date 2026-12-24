package pl.suplewidget.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SupplementModelsCycleTest {

    @Test
    fun cycleNone_isAlwaysOnAndDisabled() {
        val item = SupplementItem(
            id = "creatine",
            name = "Kreatyna",
            icon = "powder",
            cycleMode = CycleMode.NONE,
            activeDays = setOf(1, 3, 5) // Pn, Sr, Pt
        )
        val monday = LocalDate.of(2026, 5, 4) // Monday
        val tuesday = LocalDate.of(2026, 5, 5) // Tuesday

        val info = item.cyclePhaseOn(monday)
        assertFalse(info.isEnabled)
        assertTrue(info.isOnPhase)
        assertEquals("", info.shortBadge)
        assertTrue(item.isCycleOn(monday))
        assertTrue(item.isActiveOn(monday))
        assertFalse(item.isActiveOn(tuesday))
    }

    @Test
    fun weeksOnOff_transitionsAcrossOnOffAndNextCycle() {
        val startDate = LocalDate.of(2026, 3, 2) // Monday
        val item = SupplementItem(
            id = "ashwa",
            name = "Ashwagandha",
            icon = "capsule",
            cycleMode = CycleMode.WEEKS_ON_OFF,
            cycleOnWeeks = 2,
            cycleOffWeeks = 1,
            cycleStartDate = startDate.toString(),
            activeDays = setOf(1, 2, 3, 4, 5, 6, 7)
        )

        // Dzien 0: 1. tydzien fazy ON (zostalo 14 dni)
        val day0 = item.cyclePhaseOn(startDate)
        assertTrue(day0.isEnabled)
        assertTrue(day0.isOnPhase)
        assertEquals("🔄 Tydz. 1/2 ON", day0.shortBadge)
        assertTrue(day0.detailText.contains("14 dni"))
        assertTrue(item.isActiveOn(startDate))

        // Dzien 7: 2. tydzien fazy ON (zostalo 7 dni)
        val day7 = item.cyclePhaseOn(startDate.plusDays(7))
        assertTrue(day7.isOnPhase)
        assertEquals("🔄 Tydz. 2/2 ON", day7.shortBadge)
        assertTrue(day7.detailText.contains("7 dni"))

        // Dzien 13: ostatni dzien fazy ON (zostal 1 dzien)
        val day13 = item.cyclePhaseOn(startDate.plusDays(13))
        assertTrue(day13.isOnPhase)
        assertEquals("🔄 Tydz. 2/2 ON", day13.shortBadge)
        assertTrue(day13.detailText.contains("1 dzień"))

        // Dzien 14: pierwszy dzien przerwy OFF (zostalo 7 dni)
        val offStart = startDate.plusDays(14)
        val day14 = item.cyclePhaseOn(offStart)
        assertTrue(day14.isEnabled)
        assertFalse(day14.isOnPhase)
        assertEquals("⏸ Przerwa • za 7 dni", day14.shortBadge)
        assertFalse(item.isCycleOn(offStart))
        assertFalse(item.isActiveOn(offStart))

        // Dzien 20: ostatni dzien przerwy OFF (powrot za 1 dzien)
        val day20 = item.cyclePhaseOn(startDate.plusDays(20))
        assertFalse(day20.isOnPhase)
        assertEquals("⏸ Przerwa • za 1 dzień", day20.shortBadge)

        // Dzien 21: zawiniecie do nowego cyklu (Tydz. 1/2 ON)
        val nextCycleStart = startDate.plusDays(21)
        val day21 = item.cyclePhaseOn(nextCycleStart)
        assertTrue(day21.isOnPhase)
        assertEquals("🔄 Tydz. 1/2 ON", day21.shortBadge)
        assertTrue(item.isActiveOn(nextCycleStart))
    }

    @Test
    fun weeksOnOff_beforeStartDate_remainsOnWithUpcomingBadge() {
        val item = SupplementItem(
            id = "zinc",
            name = "Cynk",
            icon = "tablet",
            cycleMode = CycleMode.WEEKS_ON_OFF,
            cycleOnWeeks = 8,
            cycleOffWeeks = 2,
            cycleStartDate = "2026-06-15"
        )

        val beforeStart = LocalDate.of(2026, 6, 10)
        val info = item.cyclePhaseOn(beforeStart)
        assertTrue(info.isEnabled)
        assertTrue(info.isOnPhase)
        assertEquals("🔄 Cykl od 15.6", info.shortBadge)
        assertEquals("Cykl 8 tyg. ON / 2 tyg. OFF", info.detailText)
    }

    @Test
    fun weeksOnOff_invalidStartDateAndOutOfRangeWeeks_areSafelyNormalized() {
        val item = SupplementItem(
            id = "custom",
            name = "Suplement",
            icon = "capsule",
            cycleMode = CycleMode.WEEKS_ON_OFF,
            cycleOnWeeks = 0, // clamped to 1
            cycleOffWeeks = 99, // clamped to 26
            cycleStartDate = "invalid-date"
        )

        val date = LocalDate.of(2026, 4, 1)
        val info = item.cyclePhaseOn(date)
        assertTrue(info.isEnabled)
        assertTrue(info.isOnPhase)
        assertEquals("🔄 Tydz. 1/1 ON", info.shortBadge)
        assertTrue(info.detailText.contains("7 dni"))
    }

    @Test
    fun seasonal_crossYearWinterRange_octoberToApril() {
        val vitD = SupplementItem(
            id = "vit_d3",
            name = "Witamina D3",
            icon = "softgel",
            cycleMode = CycleMode.SEASONAL,
            cycleSeasonStartMonth = 10,
            cycleSeasonEndMonth = 4
        )

        val inMonths = listOf(10, 11, 12, 1, 2, 3, 4)
        val outMonths = listOf(5, 6, 7, 8, 9)

        inMonths.forEach { month ->
            val date = LocalDate.of(2026, month, 15)
            val info = vitD.cyclePhaseOn(date)
            assertTrue("Expected month $month to be IN season", info.isOnPhase)
            assertTrue(info.isEnabled)
            assertEquals("📅 Paź–Kwi", info.shortBadge)
            assertTrue(vitD.isActiveOn(date))
        }

        outMonths.forEach { month ->
            val date = LocalDate.of(2026, month, 15)
            val info = vitD.cyclePhaseOn(date)
            assertFalse("Expected month $month to be OUT of season", info.isOnPhase)
            assertTrue(info.isEnabled)
            assertEquals("⏸ Poza sezonem • od Paź", info.shortBadge)
            assertFalse(vitD.isActiveOn(date))
        }
    }

    @Test
    fun seasonal_withinSingleYearRange_mayToSeptember() {
        val electrolytes = SupplementItem(
            id = "electro",
            name = "Elektrolity",
            icon = "powder",
            cycleMode = CycleMode.SEASONAL,
            cycleSeasonStartMonth = 5,
            cycleSeasonEndMonth = 9,
            activeDays = setOf(1, 2, 3, 4, 5) // Pn-Pt
        )

        val april = LocalDate.of(2026, 4, 20) // Monday, out of season
        val mayMonday = LocalDate.of(2026, 5, 4) // Monday, in season
        val julySaturday = LocalDate.of(2026, 7, 11) // Saturday, in season but inactive weekday
        val october = LocalDate.of(2026, 10, 5) // Monday, out of season

        assertFalse(electrolytes.cyclePhaseOn(april).isOnPhase)
        assertFalse(electrolytes.isActiveOn(april))

        val mayInfo = electrolytes.cyclePhaseOn(mayMonday)
        assertTrue(mayInfo.isOnPhase)
        assertEquals("📅 Maj–Wrz", mayInfo.shortBadge)
        assertTrue(electrolytes.isActiveOn(mayMonday))

        // W sezonie, ale dzien tygodnia nieaktywny -> isCycleOn=true, isActiveOn=false
        assertTrue(electrolytes.isCycleOn(julySaturday))
        assertFalse(electrolytes.isActiveOn(julySaturday))

        assertFalse(electrolytes.cyclePhaseOn(october).isOnPhase)
        assertFalse(electrolytes.isActiveOn(october))
    }

    @Test
    fun seasonal_singleMonthSeason_matchesOnlyThatMonth() {
        val item = SupplementItem(
            id = "june_only",
            name = "Sezonowy",
            icon = "capsule",
            cycleMode = CycleMode.SEASONAL,
            cycleSeasonStartMonth = 6,
            cycleSeasonEndMonth = 6
        )

        assertFalse(item.cyclePhaseOn(LocalDate.of(2026, 5, 31)).isOnPhase)
        assertTrue(item.cyclePhaseOn(LocalDate.of(2026, 6, 1)).isOnPhase)
        assertTrue(item.cyclePhaseOn(LocalDate.of(2026, 6, 30)).isOnPhase)
        assertFalse(item.cyclePhaseOn(LocalDate.of(2026, 7, 1)).isOnPhase)
    }
}
