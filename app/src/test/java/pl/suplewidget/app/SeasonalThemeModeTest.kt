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
    fun `NewYearWidgetOverlayRenderer keeps bitmap dimensions scaled and within safe RemoteViews memory bounds`() {
        val (fullW, fullH) = NewYearWidgetOverlayRenderer.computeBitmapSizePx(340, 210, density = 3.0f, isCompact = false)
        assertEquals(384, fullW)
        assertEquals(237, fullH)

        val (compW, compH) = NewYearWidgetOverlayRenderer.computeBitmapSizePx(320, 72, density = 3.0f, isCompact = true)
        assertEquals(440, compW)
        assertEquals(99, compH)
    }
}
