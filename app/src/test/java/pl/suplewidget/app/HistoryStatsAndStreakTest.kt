package pl.suplewidget.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class HistoryStatsAndStreakTest {

    private fun createRepoWithSingleDailySupplement(
        prefs: InMemorySharedPreferences = InMemorySharedPreferences(),
        targetPerDay: Int = 2
    ): Pair<SupplementRepository, String> {
        val repo = SupplementRepository(FakePrefsContext(prefs))
        val item = SupplementItem(
            id = "vit_test",
            name = "Witaminy",
            icon = "capsule",
            targetPerDay = targetPerDay,
            activeDays = setOf(1, 2, 3, 4, 5, 6, 7),
            timeBlocks = setOf(TimeOfDayBlock.MORNING)
        )
        repo.saveSupplements(listOf(item))
        return repo to item.id
    }

    @Test
    fun `empty history returns today as firstActiveDate and marks earlier month days as pre-start`() {
        val today = LocalDate.of(2026, 12, 28)
        val (repo, _) = createRepoWithSingleDailySupplement()

        assertEquals(today, repo.getFirstActiveDate(today))

        val summaries = repo.getMonthSummaries(YearMonth.of(2026, 12), today)
        assertEquals(31, summaries.size)

        // Dni 1..27 przed startem historii musza byc oznaczone jako pre-start (bez czerwonych segmentow)
        for (day in 1..27) {
            val s = summaries[day - 1]
            assertTrue("Day $day should be marked isBeforeHistoryStart", s.isBeforeHistoryStart)
            val spec = DayProgressRingRenderer.resolveSpec(s)
            assertEquals(DayRingStatus.PRE_START, spec.status)
            assertEquals(0, spec.missedDoses)
        }

        // Dzis (28) nie jest pre-start — to aktywny dzien w trakcie
        val todaySummary = summaries[27]
        assertFalse(todaySummary.isBeforeHistoryStart)
        assertEquals(DayRingStatus.TODAY_IN_PROGRESS, DayProgressRingRenderer.resolveSpec(todaySummary).status)

        // Dni przyszle (29..31) maja status FUTURE
        for (day in 29..31) {
            assertFalse(summaries[day - 1].isBeforeHistoryStart)
            assertEquals(DayRingStatus.FUTURE, DayProgressRingRenderer.resolveSpec(summaries[day - 1]).status)
        }
    }

    @Test
    fun `pre-start days stay muted while missed days from firstActiveDate to yesterday render as red`() {
        val today = LocalDate.of(2026, 12, 28)
        val (repo, supId) = createRepoWithSingleDailySupplement(targetPerDay = 2)

        // Uzytkownik zaczal korzystac z aplikacji 20 grudnia
        repo.setCount(supId, 2, LocalDate.of(2026, 12, 20), adjustStock = false, recordLearningTime = false)
        // 21 grudnia pominiety (0/2), 22 grudnia czesciowy (1/2)
        repo.setCount(supId, 1, LocalDate.of(2026, 12, 22), adjustStock = false, recordLearningTime = false)

        assertEquals(LocalDate.of(2026, 12, 20), repo.getFirstActiveDate(today))

        val summaries = repo.getMonthSummaries(YearMonth.of(2026, 12), today)
        // 19 grudnia (przed startem) -> PRE_START, bez czerwonych segmentow
        assertTrue(summaries[18].isBeforeHistoryStart)
        assertEquals(DayRingStatus.PRE_START, DayProgressRingRenderer.resolveSpec(summaries[18]).status)

        // 20 grudnia (dzien startu, pelny) -> FULL
        assertFalse(summaries[19].isBeforeHistoryStart)
        assertEquals(DayRingStatus.FULL, DayProgressRingRenderer.resolveSpec(summaries[19]).status)

        // 21 grudnia (po starcie, 0/2) -> PAST_MISSED (czerwona obrecz)
        assertFalse(summaries[20].isBeforeHistoryStart)
        assertEquals(DayRingStatus.PAST_MISSED, DayProgressRingRenderer.resolveSpec(summaries[20]).status)

        // 22 grudnia (po starcie, 1/2) -> PAST_PARTIAL (zielono-czerwone segmenty)
        assertFalse(summaries[21].isBeforeHistoryStart)
        assertEquals(DayRingStatus.PAST_PARTIAL, DayProgressRingRenderer.resolveSpec(summaries[21]).status)
    }

    @Test
    fun `firstActiveDate ignores undone zero entries and includes frozen dates`() {
        val today = LocalDate.of(2026, 12, 28)
        val (repo, supId) = createRepoWithSingleDailySupplement()

        // Dodajemy i cofamy wpis z 15 grudnia -> nie powinien przesuwac startu
        repo.setCount(supId, 2, LocalDate.of(2026, 12, 15), adjustStock = false, recordLearningTime = false)
        repo.setCount(supId, 0, LocalDate.of(2026, 12, 15), adjustStock = false, recordLearningTime = false)

        // Zamrozenie 19 grudnia oraz dawka 20 grudnia -> start = 19 grudnia
        repo.toggleFreezeForDate(LocalDate.of(2026, 12, 19))
        repo.setCount(supId, 2, LocalDate.of(2026, 12, 20), adjustStock = false, recordLearningTime = false)

        assertEquals(LocalDate.of(2026, 12, 19), repo.getFirstActiveDate(today))
    }

    @Test
    fun `monthly regularity calculates only from firstActiveDate to today and excludes frozen days`() {
        val today = LocalDate.of(2026, 12, 28)
        val (repo, supId) = createRepoWithSingleDailySupplement(targetPerDay = 2)

        // Start 20 grudnia: 20..23 pelne, 24..25 zamrozone, 26..28 pelne -> 100% (bez zanizania przez 1..19 grudnia!)
        listOf(20, 21, 22, 23, 26, 27, 28).forEach { d ->
            repo.setCount(supId, 2, LocalDate.of(2026, 12, d), adjustStock = false, recordLearningTime = false)
        }
        repo.toggleFreezeForDate(LocalDate.of(2026, 12, 24))
        repo.toggleFreezeForDate(LocalDate.of(2026, 12, 25))

        assertEquals(100, repo.getMonthlyRegularityPercent(YearMonth.of(2026, 12), today))
        // Miesiac sprzed startu (listopad) oraz miesiac przyszly (styczen) -> 0%
        assertEquals(0, repo.getMonthlyRegularityPercent(YearMonth.of(2026, 11), today))
        assertEquals(0, repo.getMonthlyRegularityPercent(YearMonth.of(2027, 1), today))

        // Po zmniejszeniu 26 grudnia do 1/2: 13 wzietych / 14 wymaganych (7 aktywnych dni x 2 dawki) = 92%
        repo.setCount(supId, 1, LocalDate.of(2026, 12, 26), adjustStock = false, recordLearningTime = false)
        assertEquals(92, repo.getMonthlyRegularityPercent(YearMonth.of(2026, 12), today))
    }

    @Test
    fun `bestStreak is recomputed live from saved history and drops after undoing doses or stale cache`() {
        val today = LocalDate.of(2026, 12, 28)
        val prefs = InMemorySharedPreferences()
        // Symulujemy zawyzony, nieaktualny rekord zapisany w SharedPreferences po testach
        prefs.edit().putInt("best_streak", 42).apply()

        val (repo, supId) = createRepoWithSingleDailySupplement(prefs = prefs, targetPerDay = 1)

        // 20..22 pelne (3 dni), 23..24 zamrozone (podtrzymuja serie), 25..26 pelne (+2 = 5 dni), 27 przerwa, 28 pelny (1 dzien)
        listOf(20, 21, 22, 25, 26, 28).forEach { d ->
            repo.setCount(supId, 1, LocalDate.of(2026, 12, d), adjustStock = false, recordLearningTime = false)
        }
        repo.toggleFreezeForDate(LocalDate.of(2026, 12, 23))
        repo.toggleFreezeForDate(LocalDate.of(2026, 12, 24))

        assertEquals(1, repo.getCurrentStreak(today))
        assertEquals(5, repo.getBestStreak(today))

        // Cofamy dawke z 25 grudnia -> seria 5-dniowa rozpada sie na 3 dni (20..22) i 1 dzien (26)
        repo.setCount(supId, 0, LocalDate.of(2026, 12, 25), adjustStock = false, recordLearningTime = false)
        assertEquals(3, repo.getBestStreak(today))

        // Cofamy wszystkie wpisy -> rekord spada do 0 (zadnej przestarzalej wartosci)
        listOf(20, 21, 22, 26, 28).forEach { d ->
            repo.setCount(supId, 0, LocalDate.of(2026, 12, d), adjustStock = false, recordLearningTime = false)
        }
        assertEquals(0, repo.getBestStreak(today))
    }
}
