package pl.suplewidget.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WidgetRefreshV11Test {

    @Test
    fun `formatWidgetCompactLowStock returns concise single-line lowest critical stock without brand names or emojis`() {
        val healthyItem = SupplementItem(
            id = "kreatyna",
            name = "Kreatyna",
            icon = "powder",
            stockEnabled = true,
            stockRemaining = 45,
            stockCapacity = 60,
            lowStockDays = 10,
            stockUnit = "porcji"
        )
        assertNull(WidgetUpdater.formatWidgetCompactLowStock(healthyItem))

        val criticalSingle = SupplementItem(
            id = "d3",
            name = "Witamina D3 4000 IU w bardzo długim opakowaniu",
            icon = "capsule",
            stockEnabled = true,
            stockRemaining = 8,
            stockCapacity = 90,
            lowStockDays = 10,
            stockUnit = "kaps."
        )
        assertEquals("Zapas: 8 szt.", WidgetUpdater.formatWidgetCompactLowStock(criticalSingle))

        val criticalPowderGrams = SupplementItem(
            id = "cytrulina",
            name = "Jabłczan cytruliny",
            icon = "powder",
            stockEnabled = true,
            stockRemaining = 15,
            stockCapacity = 300,
            lowStockDays = 25,
            stockUnit = "g"
        )
        assertEquals("Zapas: 15 g", WidgetUpdater.formatWidgetCompactLowStock(criticalPowderGrams))

        val bundleWithLongBrandNames = SupplementItem(
            id = "witaminy",
            name = "Witaminy",
            icon = "capsule",
            lowStockDays = 25,
            bundledItems = listOf(
                BundledSupplement(
                    id = "sub1",
                    name = "Trec Testoxx ziołowy booster z długim opisem",
                    stockEnabled = true,
                    stockRemaining = 24,
                    stockCapacity = 60,
                    stockUnit = "kaps."
                ),
                BundledSupplement(
                    id = "sub2",
                    name = "Runner's Multivitamin Endurance Complex",
                    stockEnabled = true,
                    stockRemaining = 20,
                    stockCapacity = 90,
                    stockUnit = "tabl."
                ),
                BundledSupplement(
                    id = "sub3",
                    name = "Omega 3 Forte",
                    stockEnabled = true,
                    stockRemaining = 50,
                    stockCapacity = 60,
                    stockUnit = "kaps."
                )
            )
        )
        val label = WidgetUpdater.formatWidgetCompactLowStock(bundleWithLongBrandNames)
        assertEquals("Zapas: 20 szt.", label)
        assertFalse(label!!.contains("⚠"))
        assertFalse(label.contains("Trec"))
    }

    @Test
    fun `resolveWidgetTopBarContent shows 0 percent, intermediate status, and calm emerald 100 percent state`() {
        // 0% przed pierwszym kliknięciem — procent zawsze widoczny po prawej
        val atZero = WidgetUpdater.resolveWidgetTopBarContent(
            dailyPct = 0,
            streakDays = 7,
            isFrozen = false,
            isDayOff = false,
            isFullDayComplete = false,
            upcomingStatusText = "Ter.: Witaminy (~09:40)"
        )
        assertEquals("Ter.: Witaminy (~09:40)", atZero.statusText)
        assertEquals("0%", atZero.percentText)
        assertFalse(atZero.isCompleteEmerald)
        assertTrue(atZero.showStreakPill)

        // Stan pośredni (np. 50%)
        val atHalf = WidgetUpdater.resolveWidgetTopBarContent(
            dailyPct = 50,
            streakDays = 7,
            isFrozen = false,
            isDayOff = false,
            isFullDayComplete = false,
            upcomingStatusText = "Nast.: Kreatyna (20:00)"
        )
        assertEquals("Nast.: Kreatyna (20:00)", atHalf.statusText)
        assertEquals("50%", atHalf.percentText)
        assertFalse(atHalf.isCompleteEmerald)
        assertTrue(atHalf.showStreakPill)

        // 100% aktywnego dnia — spokojny stan szmaragdowy „✓ Komplet na dziś • X dni”
        val atCompleteManyDays = WidgetUpdater.resolveWidgetTopBarContent(
            dailyPct = 100,
            streakDays = 12,
            isFrozen = false,
            isDayOff = false,
            isFullDayComplete = true,
            upcomingStatusText = "Nast.: Kreatyna"
        )
        assertEquals("✓ Komplet na dziś • 12 dni", atCompleteManyDays.statusText)
        assertEquals("100%", atCompleteManyDays.percentText)
        assertTrue(atCompleteManyDays.isCompleteEmerald)
        assertFalse(atCompleteManyDays.showStreakPill)

        val atCompleteOneDay = WidgetUpdater.resolveWidgetTopBarContent(
            dailyPct = 100,
            streakDays = 1,
            isFrozen = false,
            isDayOff = false,
            isFullDayComplete = true,
            upcomingStatusText = null
        )
        assertEquals("✓ Komplet na dziś • 1 dzień", atCompleteOneDay.statusText)

        // Zamrożony dzień z ikoną płatka śniegu (bez emoji)
        val frozen = WidgetUpdater.resolveWidgetTopBarContent(
            dailyPct = 0,
            streakDays = 9,
            isFrozen = true,
            isDayOff = false,
            isFullDayComplete = false,
            upcomingStatusText = null
        )
        assertEquals("Passa zamrożona", frozen.statusText)
        assertEquals("0%", frozen.percentText)
        assertEquals(R.drawable.ic_ui_snowflake, frozen.statusIconRes)
        assertFalse(frozen.isCompleteEmerald)
    }

    @Test
    fun `opacityToAlpha maps 0 to 100 percent slider cleanly to 0 to 255 alpha and clamps bounds`() {
        assertEquals(0, WidgetUpdater.opacityToAlpha(0))
        assertEquals(128, WidgetUpdater.opacityToAlpha(50))
        assertEquals(217, WidgetUpdater.opacityToAlpha(85))
        assertEquals(255, WidgetUpdater.opacityToAlpha(100))
        assertEquals(0, WidgetUpdater.opacityToAlpha(-15))
        assertEquals(255, WidgetUpdater.opacityToAlpha(140))
    }

    @Test
    fun `WidgetBottomBarMode and effectiveWidgetThemeMode map modes and fallback safely below API 31`() {
        assertEquals(WidgetBottomBarMode.LAST_7_DAYS, WidgetBottomBarMode.fromKey(null))
        assertEquals(WidgetBottomBarMode.LAST_7_DAYS, WidgetBottomBarMode.fromKey("unknown"))
        assertEquals(WidgetBottomBarMode.HYDRATION, WidgetBottomBarMode.fromKey("HYDRATION"))
        assertEquals(WidgetBottomBarMode.HIDDEN, WidgetBottomBarMode.fromKey("hidden"))

        val last7Vis = WidgetUpdater.resolveBottomSectionVisibilities(WidgetBottomBarMode.LAST_7_DAYS)
        assertTrue(last7Vis.showDivider)
        assertTrue(last7Vis.showLast7)
        assertFalse(last7Vis.showHydration)

        val waterVis = WidgetUpdater.resolveBottomSectionVisibilities(WidgetBottomBarMode.HYDRATION)
        assertTrue(waterVis.showDivider)
        assertFalse(waterVis.showLast7)
        assertTrue(waterVis.showHydration)

        val hiddenVis = WidgetUpdater.resolveBottomSectionVisibilities(WidgetBottomBarMode.HIDDEN)
        assertFalse(hiddenVis.showDivider)
        assertFalse(hiddenVis.showLast7)
        assertFalse(hiddenVis.showHydration)

        val may15 = LocalDate.of(2027, 5, 15)
        val dynamicSettings = WidgetSettings(
            themeMode = AppThemeMode.LIGHT,
            seasonalThemeMode = SeasonalThemeMode.CLASSIC,
            autoSeasonalThemeEnabled = false,
            widgetDynamicColorsEnabled = true
        )
        // Na Androidzie 12+ (API 31+) zwraca MATERIAL_YOU
        assertEquals(AppThemeMode.MATERIAL_YOU, dynamicSettings.effectiveWidgetThemeMode(may15, sdkInt = 31))
        // Na starszym Androidzie (API 29) bezpiecznie wraca do motywu AppUiPalette (LIGHT)
        assertEquals(AppThemeMode.LIGHT, dynamicSettings.effectiveWidgetThemeMode(may15, sdkInt = 29))
    }

    @Test
    fun `recordWidgetWaterAdd writes +250 ml to current day, supports undo, and persists v11 widget settings`() {
        val repo = SupplementRepository(FakePrefsContext())
        val today = LocalDate.of(2027, 1, 2)
        val yesterday = today.minusDays(1)

        // Nawet gdy karta wody w aplikacji jest wyłączona, tryb Nawodnienie na widgecie zapisuje do bieżącego dnia
        val customSettings = repo.getSettings().copy(
            opacityPercent = 0,
            widgetBorderless = false,
            widgetDynamicColorsEnabled = true,
            widgetBottomBarMode = WidgetBottomBarMode.HYDRATION,
            waterTrackerEnabled = false,
            waterDailyGoalMl = 2500,
            waterStepMl = 250
        )
        repo.saveSettings(customSettings)

        val loaded = repo.getSettings()
        assertEquals(0, loaded.opacityPercent)
        assertFalse(loaded.widgetBorderless)
        assertTrue(loaded.widgetDynamicColorsEnabled)
        assertEquals(WidgetBottomBarMode.HYDRATION, loaded.widgetBottomBarMode)

        assertEquals(0, repo.getWaterIntakeMl(today))
        val afterFirst = WidgetUpdater.recordWidgetWaterAdd(repo, date = today)
        assertEquals(250, afterFirst)
        assertEquals(250, repo.getWaterIntakeMl(today))
        assertEquals(0, repo.getWaterIntakeMl(yesterday))

        val afterSecond = WidgetUpdater.recordWidgetWaterAdd(repo, date = today)
        assertEquals(500, afterSecond)
        assertEquals("Woda: 500 / 2500 ml", WidgetUpdater.formatWidgetHydrationLabel(afterSecond, 2500))

        // Migawka „Cofnij” cofa ostatnie +250 ml z powrotem do 250 ml
        val activeUndo = repo.getActiveWidgetUndoSnapshot(today)
        assertNotNull(activeUndo)
        assertEquals("Woda +250 ml", activeUndo?.shortTitle)
        assertTrue(repo.applyWidgetUndo(today))
        assertEquals(250, repo.getWaterIntakeMl(today))

        // Eksport i import JSON zachowuje nowe ustawienia wyglądu widgetu (w tym domyślne 85% / bez ramki)
        repo.upsertSupplement(SupplementItem(id = "kreatyna", name = "Kreatyna", icon = "powder"))
        val exportedJson = repo.exportToJson()
        val restoredRepo = SupplementRepository(FakePrefsContext())
        assertEquals(85, restoredRepo.getSettings().opacityPercent)
        assertTrue(restoredRepo.getSettings().widgetBorderless)

        assertTrue(restoredRepo.importFromJson(exportedJson))
        val restoredSettings = restoredRepo.getSettings()
        assertEquals(0, restoredSettings.opacityPercent)
        assertFalse(restoredSettings.widgetBorderless)
        assertTrue(restoredSettings.widgetDynamicColorsEnabled)
        assertEquals(WidgetBottomBarMode.HYDRATION, restoredSettings.widgetBottomBarMode)
    }
}
