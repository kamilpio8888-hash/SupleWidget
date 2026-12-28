package pl.suplewidget.app

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class SeasonalThemeModeTest {

    @Test
    fun `AUTO mode resolves exact date boundaries for New Year, Winter Frost, and Classic`() {
        val autoSettings = WidgetSettings(
            themeMode = AppThemeMode.DARK,
            seasonalThemeMode = SeasonalThemeMode.AUTO,
            autoSeasonalThemeEnabled = true
        )

        // 28 grudnia -> WINTER_FROST
        val dec28 = LocalDate.of(2026, 12, 28)
        assertEquals(SeasonalThemeMode.WINTER_FROST, SeasonalThemeMode.AUTO.resolveSeasonalCategory(dec28))
        assertEquals(AppThemeMode.WINTER, autoSettings.effectiveThemeMode(dec28))

        // 29 grudnia -> WINTER_FROST
        val dec29 = LocalDate.of(2026, 12, 29)
        assertEquals(SeasonalThemeMode.WINTER_FROST, SeasonalThemeMode.AUTO.resolveSeasonalCategory(dec29))
        assertEquals(AppThemeMode.WINTER, autoSettings.effectiveThemeMode(dec29))

        // 30 grudnia -> NEW_YEAR
        val dec30 = LocalDate.of(2026, 12, 30)
        assertEquals(SeasonalThemeMode.NEW_YEAR, SeasonalThemeMode.AUTO.resolveSeasonalCategory(dec30))
        assertEquals(AppThemeMode.NEW_YEAR, autoSettings.effectiveThemeMode(dec30))

        // 31 grudnia -> NEW_YEAR
        val dec31 = LocalDate.of(2026, 12, 31)
        assertEquals(SeasonalThemeMode.NEW_YEAR, SeasonalThemeMode.AUTO.resolveSeasonalCategory(dec31))
        assertEquals(AppThemeMode.NEW_YEAR, autoSettings.effectiveThemeMode(dec31))

        // 1 stycznia -> NEW_YEAR
        val jan1 = LocalDate.of(2027, 1, 1)
        assertEquals(SeasonalThemeMode.NEW_YEAR, SeasonalThemeMode.AUTO.resolveSeasonalCategory(jan1))
        assertEquals(AppThemeMode.NEW_YEAR, autoSettings.effectiveThemeMode(jan1))

        // 3 stycznia -> NEW_YEAR
        val jan3 = LocalDate.of(2027, 1, 3)
        assertEquals(SeasonalThemeMode.NEW_YEAR, SeasonalThemeMode.AUTO.resolveSeasonalCategory(jan3))
        assertEquals(AppThemeMode.NEW_YEAR, autoSettings.effectiveThemeMode(jan3))

        // 4 stycznia -> WINTER_FROST
        val jan4 = LocalDate.of(2027, 1, 4)
        assertEquals(SeasonalThemeMode.WINTER_FROST, SeasonalThemeMode.AUTO.resolveSeasonalCategory(jan4))
        assertEquals(AppThemeMode.WINTER, autoSettings.effectiveThemeMode(jan4))

        // Luty -> WINTER_FROST
        val feb15 = LocalDate.of(2027, 2, 15)
        assertEquals(SeasonalThemeMode.WINTER_FROST, SeasonalThemeMode.AUTO.resolveSeasonalCategory(feb15))
        assertEquals(AppThemeMode.WINTER, autoSettings.effectiveThemeMode(feb15))

        // 1 marca -> CLASSIC
        val mar1 = LocalDate.of(2027, 3, 1)
        assertEquals(SeasonalThemeMode.CLASSIC, SeasonalThemeMode.AUTO.resolveSeasonalCategory(mar1))
        assertEquals(AppThemeMode.DARK, autoSettings.effectiveThemeMode(mar1))

        // 15 maja -> CLASSIC
        val may15 = LocalDate.of(2027, 5, 15)
        assertEquals(SeasonalThemeMode.CLASSIC, SeasonalThemeMode.AUTO.resolveSeasonalCategory(may15))
        assertEquals(AppThemeMode.DARK, autoSettings.effectiveThemeMode(may15))

        // 30 listopada -> CLASSIC
        val nov30 = LocalDate.of(2026, 11, 30)
        assertEquals(SeasonalThemeMode.CLASSIC, SeasonalThemeMode.AUTO.resolveSeasonalCategory(nov30))
        assertEquals(AppThemeMode.DARK, autoSettings.effectiveThemeMode(nov30))

        // 1 grudnia -> WINTER_FROST
        val dec1 = LocalDate.of(2026, 12, 1)
        assertEquals(SeasonalThemeMode.WINTER_FROST, SeasonalThemeMode.AUTO.resolveSeasonalCategory(dec1))
        assertEquals(AppThemeMode.WINTER, autoSettings.effectiveThemeMode(dec1))
    }

    @Test
    fun `manual seasonal overrides take precedence regardless of calendar date`() {
        val may15 = LocalDate.of(2027, 5, 15)
        val jan1 = LocalDate.of(2027, 1, 1)
        val dec31 = LocalDate.of(2026, 12, 31)

        val forcedNewYear = WidgetSettings(
            themeMode = AppThemeMode.NEW_YEAR,
            seasonalThemeMode = SeasonalThemeMode.NEW_YEAR,
            autoSeasonalThemeEnabled = false
        )
        assertEquals(AppThemeMode.NEW_YEAR, forcedNewYear.effectiveThemeMode(may15))

        val forcedWinter = WidgetSettings(
            themeMode = AppThemeMode.WINTER,
            seasonalThemeMode = SeasonalThemeMode.WINTER_FROST,
            autoSeasonalThemeEnabled = false
        )
        assertEquals(AppThemeMode.WINTER, forcedWinter.effectiveThemeMode(jan1))
        assertEquals(AppThemeMode.WINTER, forcedWinter.effectiveThemeMode(may15))

        val forcedClassic = WidgetSettings(
            themeMode = AppThemeMode.DARK,
            seasonalThemeMode = SeasonalThemeMode.CLASSIC,
            autoSeasonalThemeEnabled = false
        )
        assertEquals(AppThemeMode.DARK, forcedClassic.effectiveThemeMode(dec31))
        assertEquals(AppThemeMode.DARK, forcedClassic.effectiveThemeMode(jan1))
    }

    @Test
    fun `repository defaults to AUTO and migrates legacy theme preferences cleanly`() {
        // 1. Czysta instalacja -> domyslnie AUTO
        val freshRepo = SupplementRepository(FakePrefsContext())
        assertEquals(SeasonalThemeMode.AUTO, freshRepo.getSettings().seasonalThemeMode)

        // 2. Migracja istniejacego uzytkownika z wybranym motywem zimowym -> WINTER_FROST
        val winterPrefs = InMemorySharedPreferences().apply {
            edit()
                .putString("theme_mode", AppThemeMode.WINTER.key)
                .putBoolean("auto_seasonal_theme", false)
                .apply()
        }
        val migratedWinter = SupplementRepository(FakePrefsContext(winterPrefs)).getSettings()
        assertEquals(SeasonalThemeMode.WINTER_FROST, migratedWinter.seasonalThemeMode)
        assertEquals(AppThemeMode.WINTER, migratedWinter.effectiveThemeMode(LocalDate.of(2027, 1, 1)))

        // 3. Migracja istniejacego uzytkownika z wlaczonym auto_seasonal_theme -> AUTO
        val autoPrefs = InMemorySharedPreferences().apply {
            edit()
                .putString("theme_mode", AppThemeMode.DARK.key)
                .putBoolean("auto_seasonal_theme", true)
                .apply()
        }
        val migratedAuto = SupplementRepository(FakePrefsContext(autoPrefs)).getSettings()
        assertEquals(SeasonalThemeMode.AUTO, migratedAuto.seasonalThemeMode)
        assertEquals(AppThemeMode.NEW_YEAR, migratedAuto.effectiveThemeMode(LocalDate.of(2026, 12, 31)))

        // 4. Zapis i odczyt recznego wyboru NEW_YEAR
        freshRepo.saveSettings(
            freshRepo.getSettings().copy(
                themeMode = AppThemeMode.NEW_YEAR,
                seasonalThemeMode = SeasonalThemeMode.NEW_YEAR,
                autoSeasonalThemeEnabled = false
            )
        )
        val reloaded = freshRepo.getSettings()
        assertEquals(SeasonalThemeMode.NEW_YEAR, reloaded.seasonalThemeMode)
        assertEquals(AppThemeMode.NEW_YEAR, reloaded.effectiveThemeMode(LocalDate.of(2027, 5, 15)))
    }

    @Test
    fun `NewYearWidgetOverlayRenderer defines synchronized 4400ms AVD phases with t=0 bloom for Battery Saver`() {
        assertEquals(4400, NewYearWidgetOverlayRenderer.AVD_LOOP_DURATION_MS)
        assertEquals(4, NewYearWidgetOverlayRenderer.FULL_WIDGET_AVD_CORNERS)
        assertEquals(2, NewYearWidgetOverlayRenderer.COMPACT_WIDGET_AVD_CORNERS)

        val phases = NewYearWidgetOverlayRenderer.AVD_CORNER_PHASES
        assertEquals(4, phases.size)
        assertEquals(listOf("tr", "tl", "br", "bl"), phases.map { it.id })
        // Prawy gorny rozblysk zawija sie przez t=0 (0.86..1.26), gwarantujac widoczny rozkwit w trybie oszczedzania baterii
        org.junit.Assert.assertTrue(phases[0].activeAtZero)
        assertEquals(0.86f, phases[0].startFraction, 0.0001f)
        assertEquals(1.26f, phases[0].endFraction, 0.0001f)
        org.junit.Assert.assertFalse(phases[1].activeAtZero)
        org.junit.Assert.assertFalse(phases[2].activeAtZero)
        org.junit.Assert.assertFalse(phases[3].activeAtZero)
    }

    @Test
    fun `formatNewYearFullDayHeaderText returns compact dynamic year wording without redundant 100 percent prefix`() {
        assertEquals("Szczęśliwego 2027!", WidgetUpdater.formatNewYearFullDayHeaderText(LocalDate.of(2026, 12, 30)))
        assertEquals("Szczęśliwego 2027!", WidgetUpdater.formatNewYearFullDayHeaderText(LocalDate.of(2026, 12, 31)))
        assertEquals("Szczęśliwego 2027!", WidgetUpdater.formatNewYearFullDayHeaderText(LocalDate.of(2027, 1, 1)))
        assertEquals("Mocny start 2027!", WidgetUpdater.formatNewYearFullDayHeaderText(LocalDate.of(2027, 1, 2)))
        assertEquals("Mocny start 2027!", WidgetUpdater.formatNewYearFullDayHeaderText(LocalDate.of(2027, 1, 3)))
        // Tryb NEW_YEAR wymuszony recznie poza 2-3 stycznia
        assertEquals("Szczęśliwego 2027!", WidgetUpdater.formatNewYearFullDayHeaderText(LocalDate.of(2026, 12, 28)))
        assertEquals("Szczęśliwego 2027!", WidgetUpdater.formatNewYearFullDayHeaderText(LocalDate.of(2027, 5, 15)))
        assertEquals("Szczęśliwego 2028!", WidgetUpdater.formatNewYearFullDayHeaderText(LocalDate.of(2027, 12, 31)))
    }

    @Test
    fun `flat theme picker toggles AUTO and manual themes cleanly while preserving Lampki mode`() {
        val dec28 = LocalDate.of(2026, 12, 28)
        val dec31 = LocalDate.of(2026, 12, 31)
        val may15 = LocalDate.of(2027, 5, 15)

        // Start w trybie AUTO (28.12 -> Zimowy mroz)
        val autoSettings = WidgetSettings(
            themeMode = AppThemeMode.DARK,
            seasonalThemeMode = SeasonalThemeMode.AUTO,
            autoSeasonalThemeEnabled = true
        )
        assertEquals("Auto sezonowy • Teraz: Zimowy mróz", autoSettings.formatThemeEntrySummary(dec28))
        assertEquals("Auto sezonowy • Teraz: Nowy Rok", autoSettings.formatThemeEntrySummary(dec31))
        assertEquals("Auto sezonowy • Teraz: Klasyczny", autoSettings.formatThemeEntrySummary(may15))

        // Klikniecie kafelka Nowy Rok automatycznie wylacza AUTO
        val manualNewYear = autoSettings.withManualThemeSelection(AppThemeMode.NEW_YEAR)
        assertEquals(SeasonalThemeMode.NEW_YEAR, manualNewYear.seasonalThemeMode)
        org.junit.Assert.assertFalse(manualNewYear.autoSeasonalThemeEnabled)
        assertEquals(AppThemeMode.NEW_YEAR, manualNewYear.effectiveThemeMode(may15))
        assertEquals("Ręczny • Nowy Rok", manualNewYear.formatThemeEntrySummary(may15))

        // Klikniecie kafelka Lampki (CHRISTMAS) wylacza AUTO i zachowuje motyw CHRISTMAS niezaleznie od daty
        val manualChristmas = autoSettings.withManualThemeSelection(AppThemeMode.CHRISTMAS)
        assertEquals(AppThemeMode.CHRISTMAS, manualChristmas.themeMode)
        assertEquals(SeasonalThemeMode.CLASSIC, manualChristmas.seasonalThemeMode)
        org.junit.Assert.assertFalse(manualChristmas.autoSeasonalThemeEnabled)
        assertEquals(AppThemeMode.CHRISTMAS, manualChristmas.effectiveThemeMode(dec31))
        assertEquals(AppThemeMode.CHRISTMAS, manualChristmas.effectiveThemeMode(may15))
        assertEquals("Ręczny • Lampki", manualChristmas.formatThemeEntrySummary(dec31))

        // Ponowne wlaczenie przelacznika Auto sezonowy przywraca logike kalendarzowa
        val backToAuto = manualChristmas.withAutoSeasonalEnabled(true, dec31)
        assertEquals(SeasonalThemeMode.AUTO, backToAuto.seasonalThemeMode)
        org.junit.Assert.assertTrue(backToAuto.autoSeasonalThemeEnabled)
        assertEquals(AppThemeMode.NEW_YEAR, backToAuto.effectiveThemeMode(dec31))
        assertEquals(AppThemeMode.WINTER, backToAuto.effectiveThemeMode(dec28))

        // Wylaczenie przelacznika Auto sezonowy zamraza biezacy aktywny motyw jako reczny
        val frozenFromAuto = backToAuto.withAutoSeasonalEnabled(false, dec31)
        assertEquals(SeasonalThemeMode.NEW_YEAR, frozenFromAuto.seasonalThemeMode)
        org.junit.Assert.assertFalse(frozenFromAuto.autoSeasonalThemeEnabled)
        assertEquals(AppThemeMode.NEW_YEAR, frozenFromAuto.effectiveThemeMode(may15))
    }

    @Test
    fun `formatAutoLiveStatus returns exact Polish live status for every date range in the year`() {
        assertEquals(
            "Teraz: Zimowy mróz • od 30.12: Nowy Rok",
            SeasonalThemeMode.formatAutoLiveStatus(LocalDate.of(2026, 12, 1))
        )
        assertEquals(
            "Teraz: Zimowy mróz • od 30.12: Nowy Rok",
            SeasonalThemeMode.formatAutoLiveStatus(LocalDate.of(2026, 12, 28))
        )
        assertEquals(
            "Teraz: Zimowy mróz • od 30.12: Nowy Rok",
            SeasonalThemeMode.formatAutoLiveStatus(LocalDate.of(2026, 12, 29))
        )
        assertEquals(
            "Teraz: Nowy Rok • od 04.01: Zimowy mróz",
            SeasonalThemeMode.formatAutoLiveStatus(LocalDate.of(2026, 12, 30))
        )
        assertEquals(
            "Teraz: Nowy Rok • od 04.01: Zimowy mróz",
            SeasonalThemeMode.formatAutoLiveStatus(LocalDate.of(2026, 12, 31))
        )
        assertEquals(
            "Teraz: Nowy Rok • od 04.01: Zimowy mróz",
            SeasonalThemeMode.formatAutoLiveStatus(LocalDate.of(2027, 1, 1))
        )
        assertEquals(
            "Teraz: Nowy Rok • od 04.01: Zimowy mróz",
            SeasonalThemeMode.formatAutoLiveStatus(LocalDate.of(2027, 1, 3))
        )
        assertEquals(
            "Teraz: Zimowy mróz • od 01.03: Klasyczny",
            SeasonalThemeMode.formatAutoLiveStatus(LocalDate.of(2027, 1, 4))
        )
        assertEquals(
            "Teraz: Zimowy mróz • od 01.03: Klasyczny",
            SeasonalThemeMode.formatAutoLiveStatus(LocalDate.of(2027, 2, 28))
        )
        assertEquals(
            "Teraz: Klasyczny • od 01.12: Zimowy mróz",
            SeasonalThemeMode.formatAutoLiveStatus(LocalDate.of(2027, 3, 1))
        )
        assertEquals(
            "Teraz: Klasyczny • od 01.12: Zimowy mróz",
            SeasonalThemeMode.formatAutoLiveStatus(LocalDate.of(2027, 7, 15))
        )
        assertEquals(
            "Teraz: Klasyczny • od 01.12: Zimowy mróz",
            SeasonalThemeMode.formatAutoLiveStatus(LocalDate.of(2027, 11, 30))
        )
    }

    @Test
    fun `midnight rollover switches AUTO theme cleanly on Dec 30 and Jan 4`() {
        val autoSettings = WidgetSettings(
            themeMode = AppThemeMode.DARK,
            seasonalThemeMode = SeasonalThemeMode.AUTO,
            autoSeasonalThemeEnabled = true
        )

        // Polnoc 29.12 -> 30.12: Zimowy mroz -> Nowy Rok
        val dec29 = LocalDate.of(2026, 12, 29)
        val dec30 = dec29.plusDays(1)
        assertEquals(AppThemeMode.WINTER, autoSettings.effectiveThemeMode(dec29))
        assertEquals(AppThemeMode.NEW_YEAR, autoSettings.effectiveThemeMode(dec30))
        assertEquals("Teraz: Zimowy mróz • od 30.12: Nowy Rok", autoSettings.seasonalPhaseDescription(dec29))
        assertEquals("Teraz: Nowy Rok • od 04.01: Zimowy mróz", autoSettings.seasonalPhaseDescription(dec30))

        // Polnoc 03.01 -> 04.01: Nowy Rok -> Zimowy mroz
        val jan3 = LocalDate.of(2027, 1, 3)
        val jan4 = jan3.plusDays(1)
        assertEquals(AppThemeMode.NEW_YEAR, autoSettings.effectiveThemeMode(jan3))
        assertEquals(AppThemeMode.WINTER, autoSettings.effectiveThemeMode(jan4))
        assertEquals("Teraz: Nowy Rok • od 04.01: Zimowy mróz", autoSettings.seasonalPhaseDescription(jan3))
        assertEquals("Teraz: Zimowy mróz • od 01.03: Klasyczny", autoSettings.seasonalPhaseDescription(jan4))
    }

    @Test
    fun `NewYearWidgetOverlayRenderer keeps 3-step celebration impulse bitmap ultra-light`() {
        assertEquals(3, NewYearWidgetOverlayRenderer.CELEBRATION_STEP_COUNT)

        val fullCases = listOf(340 to 210, 460 to 220, 520 to 420, 200 to 120)
        fullCases.forEach { (wDp, hDp) ->
            val (pxW, pxH) = NewYearWidgetOverlayRenderer.computeCelebrationBitmapSizePx(wDp, hDp, isCompact = false)
            org.junit.Assert.assertTrue("4x2 celebration width $pxW exceeds 180", pxW <= 180)
            org.junit.Assert.assertTrue("4x2 celebration height $pxH exceeds 90", pxH <= 90)
            val frameBytes = NewYearWidgetOverlayRenderer.computeCelebrationFrameBytes(wDp, hDp, isCompact = false)
            org.junit.Assert.assertTrue("4x2 celebration frame too large: $frameBytes", frameBytes <= 65_536L)
        }

        val compactCases = listOf(320 to 72, 420 to 80, 520 to 110, 180 to 60)
        compactCases.forEach { (wDp, hDp) ->
            val (pxW, pxH) = NewYearWidgetOverlayRenderer.computeCelebrationBitmapSizePx(wDp, hDp, isCompact = true)
            org.junit.Assert.assertTrue("4x1 celebration width $pxW exceeds 180", pxW <= 180)
            org.junit.Assert.assertTrue("4x1 celebration height $pxH exceeds 48", pxH <= 48)
            val frameBytes = NewYearWidgetOverlayRenderer.computeCelebrationFrameBytes(wDp, hDp, isCompact = true)
            org.junit.Assert.assertTrue("4x1 celebration frame too large: $frameBytes", frameBytes <= 35_000L)
        }
    }

    @Test
    fun `widget New Year celebration plays only when NEW_YEAR theme and animations are enabled`() {
        val ctx = FakePrefsContext()
        val repo = SupplementRepository(ctx)

        repo.saveSettings(
            repo.getSettings().copy(
                themeMode = AppThemeMode.NEW_YEAR,
                seasonalThemeMode = SeasonalThemeMode.NEW_YEAR,
                autoSeasonalThemeEnabled = false,
                festiveAnimationsEnabled = true
            )
        )
        org.junit.Assert.assertTrue(WidgetUpdater.shouldPlayNewYearWidgetCelebration(ctx))

        repo.saveSettings(
            repo.getSettings().copy(
                festiveAnimationsEnabled = false
            )
        )
        org.junit.Assert.assertFalse(WidgetUpdater.shouldPlayNewYearWidgetCelebration(ctx))

        repo.saveSettings(
            repo.getSettings().copy(
                themeMode = AppThemeMode.WINTER,
                seasonalThemeMode = SeasonalThemeMode.WINTER_FROST,
                autoSeasonalThemeEnabled = false,
                festiveAnimationsEnabled = true
            )
        )
        org.junit.Assert.assertFalse(WidgetUpdater.shouldPlayNewYearWidgetCelebration(ctx))
    }
}
