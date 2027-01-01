package pl.suplewidget.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class SupplementRepositoryTest {

    private lateinit var prefs: InMemorySharedPreferences
    private lateinit var repo: SupplementRepository

    private val isoDate = DateTimeFormatter.ISO_LOCAL_DATE

    @Before
    fun setUp() {
        prefs = InMemorySharedPreferences()
        repo = SupplementRepository(FakePrefsContext(prefs))
    }

    private fun bucketFor(date: LocalDate): String {
        return if (date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY) "we" else "wd"
    }

    private fun seedLearnedSamples(
        supplementId: String,
        doseIndex: Int,
        bucket: String,
        samples: List<Pair<LocalDate, Int>>
    ) {
        val arr = JSONArray()
        samples.forEach { (date, minuteOfDay) ->
            arr.put(JSONObject().apply {
                put("d", date.format(isoDate))
                put("m", minuteOfDay)
            })
        }
        prefs.edit().putString("learn_${supplementId}_${doseIndex}_$bucket", arr.toString()).apply()
    }

    private fun readLearnedDates(supplementId: String, doseIndex: Int, bucket: String): List<Pair<String, Int>> {
        val raw = prefs.getString("learn_${supplementId}_${doseIndex}_$bucket", null) ?: return emptyList()
        val arr = JSONArray(raw)
        return (0 until arr.length()).map { idx ->
            val obj = arr.getJSONObject(idx)
            Pair(obj.getString("d"), obj.getInt("m"))
        }
    }

    // =========================================================================
    // REGUŁY PODŚWIETLANIA „TYLKO PRZY ZNANEJ GODZINIE” (getDueWindowStartTime)
    // =========================================================================

    @Test
    fun getDueWindowStartTime_onlyKnownTimeEnabledByDefault_returnsNullWithoutManualOrLearnedTime() {
        val item = SupplementItem(
            id = "no_time",
            name = "Omega-3",
            icon = "softgel",
            targetPerDay = 1,
            reminderTimes = "",
            timeBlocks = setOf(TimeOfDayBlock.MORNING)
        )
        repo.saveSupplements(listOf(item))

        val weekday = LocalDate.of(2026, 5, 6) // Wednesday
        assertTrue(repo.getSettings().visualDueOnlyKnownTimeEnabled)
        assertNull(repo.getDueWindowStartTime(item, 0, weekday))
        assertFalse(repo.isDoseDueNow(item, currentCount = 0, date = weekday, now = LocalTime.of(10, 0)))
    }

    @Test
    fun getDueWindowStartTime_withManualReminder_starts15MinutesEarlierAndClampsAtMidnight() {
        val morningItem = SupplementItem(
            id = "manual_morning",
            name = "Witaminy",
            icon = "capsule",
            targetPerDay = 1,
            reminderTimes = "08:30"
        )
        val midnightItem = SupplementItem(
            id = "manual_midnight",
            name = "Nocny",
            icon = "tablet",
            targetPerDay = 1,
            reminderTimes = "00:10"
        )
        repo.saveSupplements(listOf(morningItem, midnightItem))

        val date = LocalDate.of(2026, 5, 6)
        assertEquals(LocalTime.of(8, 15), repo.getDueWindowStartTime(morningItem, 0, date))
        assertFalse(repo.isDoseDueNow(morningItem, 0, date, LocalTime.of(8, 14)))
        assertTrue(repo.isDoseDueNow(morningItem, 0, date, LocalTime.of(8, 15)))

        assertEquals(LocalTime.MIDNIGHT, repo.getDueWindowStartTime(midnightItem, 0, date))
    }

    @Test
    fun getDueWindowStartTime_onlyKnownTimeEnabled_usesLearnedMedianOnceThresholdMet() {
        val item = SupplementItem(
            id = "learned_sup",
            name = "Magnez",
            icon = "capsule",
            targetPerDay = 1,
            reminderTimes = "",
            timeBlocks = setOf(TimeOfDayBlock.EVENING)
        )
        repo.saveSupplements(listOf(item))

        val wednesday = LocalDate.of(2026, 5, 6)
        val saturday = LocalDate.of(2026, 5, 9)

        // 4 probki robocze (< 5) -> nadal brak znanej godziny
        seedLearnedSamples(
            supplementId = item.id,
            doseIndex = 0,
            bucket = "wd",
            samples = listOf(
                LocalDate.of(2026, 4, 27) to 21 * 60,
                LocalDate.of(2026, 4, 28) to 21 * 60 + 10,
                LocalDate.of(2026, 4, 29) to 21 * 60 + 20,
                LocalDate.of(2026, 4, 30) to 21 * 60 + 30
            )
        )
        assertNull(repo.getDueWindowStartTime(item, 0, wednesday))

        // 5 probek roboczych -> mediana 21:20 -> okno od 21:05
        seedLearnedSamples(
            supplementId = item.id,
            doseIndex = 0,
            bucket = "wd",
            samples = listOf(
                LocalDate.of(2026, 4, 27) to 21 * 60,
                LocalDate.of(2026, 4, 28) to 21 * 60 + 10,
                LocalDate.of(2026, 4, 29) to 21 * 60 + 20,
                LocalDate.of(2026, 4, 30) to 21 * 60 + 30,
                LocalDate.of(2026, 5, 1) to 21 * 60 + 40
            )
        )
        assertEquals(LocalTime.of(21, 5), repo.getDueWindowStartTime(item, 0, wednesday))

        // 3 probki weekendowe -> mediana 22:30 -> okno w sobote od 22:15
        seedLearnedSamples(
            supplementId = item.id,
            doseIndex = 0,
            bucket = "we",
            samples = listOf(
                LocalDate.of(2026, 4, 18) to 22 * 60 + 15,
                LocalDate.of(2026, 4, 25) to 22 * 60 + 30,
                LocalDate.of(2026, 5, 2) to 22 * 60 + 45
            )
        )
        assertEquals(LocalTime.of(22, 15), repo.getDueWindowStartTime(item, 0, saturday))
    }

    @Test
    fun getDueWindowStartTime_whenOnlyKnownTimeDisabled_fallsBackToTimeOfDayBlocks() {
        val morning = SupplementItem(
            id = "m1",
            name = "Rano",
            icon = "capsule",
            targetPerDay = 1,
            timeBlocks = setOf(TimeOfDayBlock.MORNING)
        )
        val postWorkout = SupplementItem(
            id = "p1",
            name = "Po treningu",
            icon = "powder",
            targetPerDay = 1,
            timeBlocks = setOf(TimeOfDayBlock.POST_WORKOUT)
        )
        val evening = SupplementItem(
            id = "e1",
            name = "Wieczor",
            icon = "tablet",
            targetPerDay = 1,
            timeBlocks = setOf(TimeOfDayBlock.EVENING)
        )
        val multiSameBlock = SupplementItem(
            id = "m3",
            name = "Trzy dawki rano",
            icon = "capsule",
            targetPerDay = 3,
            timeBlocks = setOf(TimeOfDayBlock.MORNING)
        )
        val splitTwoBlocks = SupplementItem(
            id = "me2",
            name = "Rano i wieczor",
            icon = "capsule",
            targetPerDay = 2,
            timeBlocks = setOf(TimeOfDayBlock.MORNING, TimeOfDayBlock.EVENING)
        )
        repo.saveSupplements(listOf(morning, postWorkout, evening, multiSameBlock, splitTwoBlocks))
        repo.saveSettings(repo.getSettings().copy(visualDueOnlyKnownTimeEnabled = false))

        val date = LocalDate.of(2026, 5, 6)
        assertEquals(LocalTime.of(7, 0), repo.getDueWindowStartTime(morning, 0, date))
        assertEquals(LocalTime.of(13, 0), repo.getDueWindowStartTime(postWorkout, 0, date))
        assertEquals(LocalTime.of(19, 0), repo.getDueWindowStartTime(evening, 0, date))

        // 3 dawki w samym bloku MORNING (07:00..19:00, krok 6h -> 07:00, 13:00, 19:00)
        assertEquals(LocalTime.of(7, 0), repo.getDueWindowStartTime(multiSameBlock, 0, date))
        assertEquals(LocalTime.of(13, 0), repo.getDueWindowStartTime(multiSameBlock, 1, date))
        assertEquals(LocalTime.of(19, 0), repo.getDueWindowStartTime(multiSameBlock, 2, date))

        // 2 dawki rozdzielone na MORNING i EVENING
        assertEquals(LocalTime.of(7, 0), repo.getDueWindowStartTime(splitTwoBlocks, 0, date))
        assertEquals(LocalTime.of(19, 0), repo.getDueWindowStartTime(splitTwoBlocks, 1, date))
    }

    @Test
    fun getDueWindowStartTime_inactiveOrInvalidDoseIndex_returnsNull() {
        val offCycleItem = SupplementItem(
            id = "off_cycle",
            name = "D3",
            icon = "softgel",
            targetPerDay = 1,
            reminderTimes = "08:00",
            cycleMode = CycleMode.SEASONAL,
            cycleSeasonStartMonth = 10,
            cycleSeasonEndMonth = 4
        )
        repo.saveSupplements(listOf(offCycleItem))

        val july = LocalDate.of(2026, 7, 15)
        val january = LocalDate.of(2026, 1, 15)

        assertNull(repo.getDueWindowStartTime(offCycleItem, 0, july))
        assertNull(repo.getDueWindowStartTime(offCycleItem, -1, january))
        assertNull(repo.getDueWindowStartTime(offCycleItem, 1, january))
    }

    // =========================================================================
    // CZYSZCZENIE PRÓBEK UCZENIA PRZY COFANIU DAWKI
    // =========================================================================

    @Test
    fun setCount_decrementToday_removesTodaySampleAndDeletesEmptyLearnKey() {
        val today = LocalDate.now()
        val bucket = bucketFor(today)
        val item = SupplementItem(
            id = "vit_test",
            name = "Witaminy",
            icon = "capsule",
            targetPerDay = 1
        )
        repo.saveSupplements(listOf(item))

        // Odhaczenie dzis zapisuje probke uczenia
        assertEquals(1, repo.setCount(item.id, 1, today))
        assertTrue(repo.hasLearnedSamples(item.id))
        assertEquals(1, readLearnedDates(item.id, 0, bucket).size)
        assertEquals(today.format(isoDate), readLearnedDates(item.id, 0, bucket).first().first)
        assertNotNull(repo.getDoseTimeLabel(item.id, 0, today))

        // Cofniecie dawki z 1 na 0 usuwa dzisiejsza probke i pusty klucz learn_...
        assertEquals(0, repo.setCount(item.id, 0, today))
        assertFalse(repo.hasLearnedSamples(item.id))
        assertFalse(prefs.contains("learn_${item.id}_0_$bucket"))
        assertNull(repo.getDoseTimeLabel(item.id, 0, today))
    }

    @Test
    fun setCount_decrementToday_preservesHistoricalSamplesAndLearnedMedian() {
        val today = LocalDate.now()
        val bucket = bucketFor(today)
        val item = SupplementItem(
            id = "hist_sup",
            name = "Kreatyna",
            icon = "powder",
            targetPerDay = 1
        )
        repo.saveSupplements(listOf(item))

        // 5 historycznych probek z tym samym dniem tygodnia (ten sam bucket wd/we) o 08:00
        val historical = (5 downTo 1).map { weeksAgo ->
            today.minusWeeks(weeksAgo.toLong()) to (8 * 60)
        }
        seedLearnedSamples(item.id, 0, bucket, historical)

        // Odhaczenie dzis dopisuje 6. probke (dla today)
        repo.setCount(item.id, 1, today)
        assertEquals(6, readLearnedDates(item.id, 0, bucket).size)

        // Cofniecie dzisiejszej dawki usuwa TYLKO dzisiejsza probke, zostawia 5 historycznych
        repo.setCount(item.id, 0, today)
        val remaining = readLearnedDates(item.id, 0, bucket)
        assertEquals(5, remaining.size)
        assertTrue(remaining.none { it.first == today.format(isoDate) })

        val resolved = repo.getResolvedReminder(item, 0, today)
        assertNotNull(resolved)
        assertEquals(LocalTime.of(8, 0), resolved!!.habitTime)
        assertEquals(LocalTime.of(8, 15), resolved.triggerTime)
    }

    @Test
    fun setCount_andCycleDose_multiDose_clearsOnlyRevertedDoseIndices() {
        val today = LocalDate.now()
        val bucket = bucketFor(today)
        val item = SupplementItem(
            id = "multi_dose",
            name = "Magnez",
            icon = "capsule",
            targetPerDay = 2
        )
        repo.saveSupplements(listOf(item))

        // Odhaczenie 2 dawek zapisuje probki dla doseIndex 0 i 1
        repo.setCount(item.id, 2, today)
        assertEquals(1, readLearnedDates(item.id, 0, bucket).size)
        assertEquals(1, readLearnedDates(item.id, 1, bucket).size)

        // Cofniecie z 2 na 1 czysci TYLKO doseIndex 1, zachowuje doseIndex 0
        repo.setCount(item.id, 1, today)
        assertEquals(1, readLearnedDates(item.id, 0, bucket).size)
        assertTrue(readLearnedDates(item.id, 1, bucket).isEmpty())

        // Ponowne dobicie do 2 i reset przez cycleDose (2 -> 0) czysci obie dzisiejsze probki
        repo.setCount(item.id, 2, today)
        assertEquals(0, repo.cycleDose(item.id, today))
        assertTrue(readLearnedDates(item.id, 0, bucket).isEmpty())
        assertTrue(readLearnedDates(item.id, 1, bucket).isEmpty())
        assertFalse(repo.hasLearnedSamples(item.id))
    }

    @Test
    fun undoTimeBlock_clearsTodayLearnedSamplesForUndoneSupplements() {
        val today = LocalDate.now()
        val bucket = bucketFor(today)
        val item = SupplementItem(
            id = "morning_vit",
            name = "Witamina D3",
            icon = "softgel",
            targetPerDay = 1,
            timeBlocks = setOf(TimeOfDayBlock.MORNING)
        )
        repo.saveSupplements(listOf(item))

        val checked = repo.checkInTimeBlock(TimeOfDayBlock.MORNING, today)
        assertEquals(listOf(item.id), checked)
        assertEquals(1, readLearnedDates(item.id, 0, bucket).size)

        val undone = repo.undoTimeBlock(TimeOfDayBlock.MORNING, today)
        assertEquals(listOf(item.id), undone)
        assertEquals(0, repo.getCount(item.id, today))
        assertTrue(readLearnedDates(item.id, 0, bucket).isEmpty())
        assertFalse(repo.hasLearnedSamples(item.id))
    }

    @Test
    fun applyWidgetUndo_removesNewSampleWhenUndoingIncrement_andRestoresOriginalSampleWhenUndoingReset() {
        val today = LocalDate.now()
        val bucket = bucketFor(today)
        val item = SupplementItem(
            id = "undo_sup",
            name = "Omega-3",
            icon = "softgel",
            targetPerDay = 1,
            stockEnabled = true,
            stockRemaining = 30,
            stockCapacity = 30
        )
        repo.saveSupplements(listOf(item))

        // Scenariusz 1: przypadkowe odhaczenie 0 -> 1, a potem "Cofnij" na widgecie
        val incEntry = repo.captureItemUndoBeforeChange(item.id, plannedAfterCount = 1, date = today)!!
        repo.setCount(item.id, 1, today)
        repo.saveWidgetUndoSnapshot(
            WidgetUndoSnapshot(
                type = "dose",
                dateStr = today.format(isoDate),
                shortTitle = "Omega-3",
                expiresAtMillis = System.currentTimeMillis() + 10_000L,
                items = listOf(incEntry)
            )
        )
        assertTrue(repo.hasLearnedSamples(item.id))

        assertTrue(repo.applyWidgetUndo(today))
        assertEquals(0, repo.getCount(item.id, today))
        assertEquals(30, repo.getSupplementById(item.id)!!.stockRemaining)
        assertFalse(repo.hasLearnedSamples(item.id))

        // Scenariusz 2: dawka wzieta o 08:12, potem reset 1 -> 0, a potem "Cofnij" przywraca probke 08:12
        repo.setCount(item.id, 1, today, adjustStock = true, recordLearningTime = false)
        prefs.edit().putString("dtime_${item.id}_${today.format(isoDate)}_0", "08:12").apply()
        seedLearnedSamples(item.id, 0, bucket, listOf(today to (8 * 60 + 12)))

        val resetEntry = repo.captureItemUndoBeforeChange(item.id, plannedAfterCount = 0, date = today)!!
        repo.setCount(item.id, 0, today)
        assertFalse(repo.hasLearnedSamples(item.id))
        repo.saveWidgetUndoSnapshot(
            WidgetUndoSnapshot(
                type = "dose",
                dateStr = today.format(isoDate),
                shortTitle = "Reset",
                expiresAtMillis = System.currentTimeMillis() + 10_000L,
                items = listOf(resetEntry)
            )
        )

        assertTrue(repo.applyWidgetUndo(today))
        assertEquals(1, repo.getCount(item.id, today))
        assertEquals("08:12", repo.getDoseTimeLabel(item.id, 0, today))
        assertEquals(listOf(Pair(today.format(isoDate), 8 * 60 + 12)), readLearnedDates(item.id, 0, bucket))
    }

    // =========================================================================
    // WIDGET WORKING SUBTITLE, LOW-STOCK BADGE I POJEDYNCZE SKLADNIKI ZESTAWU
    // =========================================================================

    @Test
    fun getWidgetWorkingSubtitle_formatsConciseCountDoseAndBlockWithoutBrandNames() {
        val creatine = SupplementItem(
            id = "cr",
            name = "Kreatyna",
            icon = "powder",
            targetPerDay = 1,
            hints = "5 g • Po treningu",
            timeBlocks = setOf(TimeOfDayBlock.POST_WORKOUT)
        )
        assertEquals("0/1 • 5 g • Po treningu", creatine.getWidgetWorkingSubtitle(0, 1))
        assertEquals("1/1 ✓ • 5 g • Po treningu", creatine.getWidgetWorkingSubtitle(1, 1))

        val bundle = SupplementItem(
            id = "stack",
            name = "Poranne",
            icon = "capsule",
            targetPerDay = 1,
            timeBlocks = setOf(TimeOfDayBlock.MORNING),
            bundledItems = listOf(
                BundledSupplement("b1", "Olimp Vita-Min Multiple Sport Mega Caps", "1 kaps."),
                BundledSupplement("b2", "Swanson Vitamin D3 4000 IU", "1 softgel")
            )
        )
        assertEquals("0/1 • 2 skł. • Rano", bundle.getWidgetWorkingSubtitle(0, 1))
    }

    @Test
    fun lowStockBadgeText_triggersAtOrBelowThresholdAndNullWhenDisabled() {
        val disabled = SupplementItem(id = "s1", name = "D3", icon = "softgel", stockEnabled = false, stockRemaining = 2, lowStockDays = 7)
        assertNull(disabled.lowStockBadgeText())

        val ok = SupplementItem(id = "s2", name = "D3", icon = "softgel", stockEnabled = true, stockRemaining = 12, lowStockDays = 7)
        assertNull(ok.lowStockBadgeText())

        val low = SupplementItem(id = "s3", name = "D3", icon = "softgel", stockEnabled = true, stockRemaining = 7, lowStockDays = 7)
        assertEquals("Kończy się (7)", low.lowStockBadgeText())
    }

    @Test
    fun setBundledSubStatus_handlesIndividualTakeSkipStockAndParentCompletion() {
        val today = LocalDate.now()
        val stack = SupplementItem(
            id = "morning_stack",
            name = "Poranne",
            icon = "capsule",
            targetPerDay = 1,
            bundledItems = listOf(
                BundledSupplement("d3", "Witamina D3", "1 kaps.", unitsPerIntake = 1, stockEnabled = true, stockRemaining = 30, stockCapacity = 60),
                BundledSupplement("zn", "Cynk", "1 tabl.", unitsPerIntake = 1, stockEnabled = true, stockRemaining = 10, stockCapacity = 60)
            )
        )
        repo.saveSupplements(listOf(stack))

        // Pominiecie Cynku (np. skonczyl sie) nie zmniejsza zapasu i nie konczy jeszcze calego zestawu
        assertTrue(repo.setBundledSubStatus(stack.id, "zn", BundledSubStatus.SKIPPED, today))
        assertEquals(0, repo.getCount(stack.id, today))
        assertEquals(10, repo.getSupplementById(stack.id)!!.bundledItems.first { it.id == "zn" }.stockRemaining)

        // Odhaczenie D3 zmniejsza zapas D3 o 1 i automatycznie zalicza zestaw (wszystkie pozycje rozliczone)
        assertTrue(repo.setBundledSubStatus(stack.id, "d3", BundledSubStatus.TAKEN, today))
        assertEquals(1, repo.getCount(stack.id, today))
        assertEquals(29, repo.getSupplementById(stack.id)!!.bundledItems.first { it.id == "d3" }.stockRemaining)
        assertEquals(10, repo.getSupplementById(stack.id)!!.bundledItems.first { it.id == "zn" }.stockRemaining)

        // Cofniecie D3 przywraca zapas D3 (+1) i zdejmuje zaliczenie zestawu, ale zachowuje SKIPPED dla Cynku
        assertTrue(repo.setBundledSubStatus(stack.id, "d3", BundledSubStatus.PENDING, today))
        assertEquals(0, repo.getCount(stack.id, today))
        assertEquals(30, repo.getSupplementById(stack.id)!!.bundledItems.first { it.id == "d3" }.stockRemaining)
        val statuses = repo.getBundledSubStatuses(repo.getSupplementById(stack.id)!!, today)
        assertEquals(BundledSubStatus.PENDING, statuses["d3"])
        assertEquals(BundledSubStatus.SKIPPED, statuses["zn"])

        // Export i import JSON zachowuje stany zestawu oraz wsteczna kompatybilnosc
        val backupJson = repo.exportToJson()
        assertTrue(repo.importFromJson(backupJson))
        val restoredStatuses = repo.getBundledSubStatuses(repo.getSupplementById(stack.id)!!, today)
        assertEquals(BundledSubStatus.SKIPPED, restoredStatuses["zn"])
    }

    // =========================================================================
    // ONBOARDING (PUSTA LISTA NA START) I SZABLONY STARTOWE v7.4
    // =========================================================================

    @Test
    fun getSupplements_freshInstallReturnsEmptyList_whileLegacyV1StillMigrates() {
        // Czysta instalacja bez zapisanych danych zwraca pusta liste (ekran szablonow startowych)
        assertTrue(repo.getSupplements().isEmpty())

        // Symulacja starszej instalacji v1 (klucze legacy bez supplements_json_v2)
        val legacyPrefs = InMemorySharedPreferences()
        legacyPrefs.edit().putString("hint_vitamins", "Rano po śniadaniu").apply()
        val legacyRepo = SupplementRepository(FakePrefsContext(legacyPrefs))
        val migrated = legacyRepo.getSupplements()
        assertEquals(2, migrated.size)
        assertTrue(migrated.any { it.id == "vitamins" && it.hints == "Rano po śniadaniu" })
        assertTrue(migrated.any { it.id == "creatine" })
    }

    @Test
    fun applyStarterTemplate_populatesAllThreeTemplatesAndAllowsDeletingToEmpty() {
        assertEquals(3, StarterTemplates.ALL.size)

        StarterTemplates.ALL.forEach { template ->
            val freshRepo = SupplementRepository(FakePrefsContext(InMemorySharedPreferences()))
            val applied = freshRepo.applyStarterTemplate(template)
            assertEquals(template.items.size, applied.size)
            assertEquals(applied.size, applied.map { it.id }.toSet().size)
            assertEquals(applied.size, freshRepo.getSupplements().size)
            assertTrue(applied.all { it.name.isNotBlank() && it.targetPerDay >= 1 })

            // Usuwanie dziala az do pustej listy (zeby moc wrocic do ekranu szablonow)
            applied.forEach { item ->
                assertTrue(freshRepo.deleteSupplement(item.id))
            }
            assertTrue(freshRepo.getSupplements().isEmpty())
        }
    }

    @Test
    fun formatStockEntryLabel_returnsCleanProductNameWithoutParenthesizedGroup() {
        assertEquals("Witaminy", formatStockEntryLabel("Witaminy", "Witaminy"))
        assertEquals(
            "WK DZIK Kreatyna Truskawka",
            formatStockEntryLabel("WK DZIK Kreatyna Truskawka", "Kreatyna")
        )
        assertEquals(
            "Trec Endurance Runner's Mult",
            formatStockEntryLabel("Trec Endurance Runner's Mult", "Witaminy")
        )
        assertEquals("Omega-3", formatStockEntryLabel("Omega-3", null))
    }

    @Test
    fun getWidgetWorkingSubtitle_extractsExplicitDoseAndFormatsFullPolishPorcjaWithoutClipping() {
        // Skanowana kreatyna z opisem "1 porcja (5 g dziennie)" -> pokazuje konkretne "5 g", nie "1 porcji"
        val bundledCreatine = SupplementItem(
            id = "cr_bundle",
            name = "Kreatyna",
            icon = "powder",
            targetPerDay = 1,
            timeBlocks = setOf(TimeOfDayBlock.EVENING),
            bundledItems = listOf(
                BundledSupplement(
                    id = "wk_cr",
                    name = "WK DZIK Kreatyna",
                    doseHint = "1 porcja (5 g dziennie)",
                    unitsPerIntake = 1,
                    stockUnit = "porcji"
                )
            )
        )
        assertEquals("1/1 ✓ • 5 g • Wieczór", bundledCreatine.getWidgetWorkingSubtitle(1, 1))

        // Suplement bez konkretnej gramatury i ze stockUnit="porcji" -> pelne "1 porcja" (nigdy "1 porcj" ani "1 porcji")
        val genericPowder = SupplementItem(
            id = "gen_powder",
            name = "Elektrolity",
            icon = "powder",
            targetPerDay = 1,
            timeBlocks = setOf(TimeOfDayBlock.EVENING),
            bundledItems = listOf(
                BundledSupplement(
                    id = "el_1",
                    name = "Elektrolity Mix",
                    doseHint = "",
                    unitsPerIntake = 1,
                    stockUnit = "porcji"
                )
            )
        )
        assertEquals("1/1 ✓ • 1 porcja • Wieczór", genericPowder.getWidgetWorkingSubtitle(1, 1))
        assertEquals("1 porcja", genericPowder.bundledItems.first().displayDose())
    }

    @Test
    fun isMultiItemBundle_returnsTrueOnlyForTwoOrMoreBundledItems() {
        val plain = SupplementItem(id = "p0", name = "Magnez", icon = "capsule")
        assertFalse(plain.isMultiItemBundle())

        val singleScanned = SupplementItem(
            id = "p1",
            name = "Kreatyna",
            icon = "powder",
            bundledItems = listOf(BundledSupplement("b1", "WK DZIK Kreatyna", "5 g"))
        )
        assertTrue(singleScanned.hasBundle())
        assertFalse(singleScanned.isMultiItemBundle())

        val multiStack = SupplementItem(
            id = "p2",
            name = "Witaminy",
            icon = "capsule",
            bundledItems = listOf(
                BundledSupplement("b1", "Witamina D3", "2000 IU"),
                BundledSupplement("b2", "Omega-3", "1 kaps.")
            )
        )
        assertTrue(multiStack.isMultiItemBundle())
    }

    // =========================================================================
    // ADAPTACYJNE GODZINY PER DOSE_INDEX, MEDIANA ODPORNA NA ODCHYLENIA, MIGRACJA I RESET (v9.1)
    // =========================================================================

    @Test
    fun adaptivePrediction_multiDose_predictsDose1AndDose2SeparatelyWithoutAveraging() {
        val vitamins = SupplementItem(
            id = "vitamins_multi",
            name = "Witaminy",
            icon = "capsule",
            targetPerDay = 2,
            timeBlocks = setOf(TimeOfDayBlock.MORNING, TimeOfDayBlock.EVENING)
        )
        repo.saveSupplements(listOf(vitamins))

        val weekdays = listOf(
            LocalDate.of(2026, 5, 4), // Mon
            LocalDate.of(2026, 5, 5), // Tue
            LocalDate.of(2026, 5, 6), // Wed
            LocalDate.of(2026, 5, 7), // Thu
            LocalDate.of(2026, 5, 8)  // Fri
        )
        val dose1Times = listOf(
            LocalTime.of(10, 15),
            LocalTime.of(10, 25),
            LocalTime.of(10, 30),
            LocalTime.of(10, 35),
            LocalTime.of(10, 45)
        )
        val dose2Times = listOf(
            LocalTime.of(17, 45),
            LocalTime.of(17, 55),
            LocalTime.of(18, 0),
            LocalTime.of(18, 10),
            LocalTime.of(18, 15)
        )

        weekdays.indices.forEach { i ->
            repo.recordIntakeSampleForDate(vitamins.id, doseIndex = 0, date = weekdays[i], time = dose1Times[i])
            repo.recordIntakeSampleForDate(vitamins.id, doseIndex = 1, date = weekdays[i], time = dose2Times[i])
        }

        val testDay = LocalDate.of(2026, 5, 11) // Mon
        val nextAtZero = repo.getNextResolvedReminder(vitamins, currentCount = 0, date = testDay)
        val nextAtOne = repo.getNextResolvedReminder(vitamins, currentCount = 1, date = testDay)

        assertNotNull(nextAtZero)
        assertNotNull(nextAtOne)
        assertEquals(0, nextAtZero!!.doseIndex)
        assertEquals(LocalTime.of(10, 30), nextAtZero.habitTime)
        assertEquals(1, nextAtOne!!.doseIndex)
        assertEquals(LocalTime.of(18, 0), nextAtOne.habitTime)
    }

    @Test
    fun computeRobustTypicalMinute_resistsSingleLateOutlierAndAvoidsBimodalMidpoint() {
        val vitamins = SupplementItem(
            id = "vit_outlier",
            name = "Witaminy",
            icon = "capsule",
            targetPerDay = 2
        )
        repo.saveSupplements(listOf(vitamins))

        val weekdays = listOf(
            LocalDate.of(2026, 5, 4),
            LocalDate.of(2026, 5, 5),
            LocalDate.of(2026, 5, 6),
            LocalDate.of(2026, 5, 7),
            LocalDate.of(2026, 5, 8),
            LocalDate.of(2026, 5, 11)
        )
        // 5 porannych przyjec (10:15..10:45) + 1 pojedyncze skrajne wieczorne odchylenie (22:30)
        val samples = listOf(
            weekdays[0] to (10 * 60 + 15),
            weekdays[1] to (10 * 60 + 20),
            weekdays[2] to (10 * 60 + 30),
            weekdays[3] to (10 * 60 + 40),
            weekdays[4] to (10 * 60 + 45),
            weekdays[5] to (22 * 60 + 30)
        )
        seedLearnedSamples(vitamins.id, 0, "wd", samples)

        val resolved = repo.getResolvedReminder(vitamins, doseIndex = 0, date = LocalDate.of(2026, 5, 12))
        assertNotNull(resolved)
        // Odrzucenie 22:30 (> +3h od mediany) -> mediana inlierow pozostaje dokladnie 10:30
        assertEquals(LocalTime.of(10, 30), resolved!!.habitTime)

        // Nawet przy rownym podziale bimodalnym [10:15, 10:30, 18:00, 18:15] nigdy nie zwraca sztucznego srodka ~14:15
        val bimodal = repo.computeRobustTypicalMinute(
            listOf(10 * 60 + 15, 10 * 60 + 30, 18 * 60, 18 * 60 + 15)
        )
        assertNotNull(bimodal)
        assertTrue(
            "Expected bimodal typical minute to stay in a real cluster instead of midpoint ~14:15, got $bimodal",
            bimodal!! <= 11 * 60 || bimodal >= 17 * 60
        )
    }

    @Test
    fun setCount_decrementSameDay_removesLearningSampleForRevertedDose() {
        val today = LocalDate.now()
        val bucket = bucketFor(today)
        val todayStr = today.format(isoDate)
        val vitamins = SupplementItem(
            id = "vit_undo_day",
            name = "Witaminy",
            icon = "capsule",
            targetPerDay = 2
        )
        repo.saveSupplements(listOf(vitamins))

        // Odhaczenie dawki #1 o 10:20, potem przypadkowe klikniecie dawki #2 o 10:21 i cofniecie tego samego dnia
        repo.setCount(vitamins.id, 1, today, adjustStock = false, recordLearningTime = true, intakeTime = LocalTime.of(10, 20))
        repo.setCount(vitamins.id, 2, today, adjustStock = false, recordLearningTime = true, intakeTime = LocalTime.of(10, 21))
        assertEquals(listOf(Pair(todayStr, 10 * 60 + 21)), readLearnedDates(vitamins.id, 1, bucket))

        repo.setCount(vitamins.id, 1, today, adjustStock = false, recordLearningTime = true)
        assertTrue(readLearnedDates(vitamins.id, 1, bucket).isEmpty())
        assertEquals(listOf(Pair(todayStr, 10 * 60 + 20)), readLearnedDates(vitamins.id, 0, bucket))
    }

    @Test
    fun migrateLearningProfiles_rebuildsPerDoseProfilesFromCleanDtimeLogs_andClearsLegacyKeys() {
        val legacyPrefs = InMemorySharedPreferences()
        val vitamins = SupplementItem(
            id = "vitamins",
            name = "Witaminy",
            icon = "capsule",
            targetPerDay = 2,
            timeBlocks = setOf(TimeOfDayBlock.MORNING, TimeOfDayBlock.EVENING)
        )
        // Zapisz suplement i stare nieindeksowane / zanieczyszczone klucze learn_* + czyste logi dtime_*
        val editor = legacyPrefs.edit()
        editor.putString(
            "supplements_json_v3",
            """[{"id":"vitamins","name":"Witaminy","icon":"capsule","targetPerDay":2,"timeBlocks":["morning","evening"]}]"""
        )
        editor.putString("learn_vitamins_wd", """[{"d":"2026-05-04","m":630},{"d":"2026-05-05","m":1090}]""")
        editor.putString(
            "learn_vitamins_0_wd",
            """[{"d":"2026-05-04","m":630},{"d":"2026-05-05","m":1090},{"d":"2026-05-06","m":625},{"d":"2026-05-07","m":1085},{"d":"2026-05-08","m":635}]"""
        )
        val days = listOf(
            "2026-05-04" to ("10:20" to "17:55"),
            "2026-05-05" to ("10:30" to "18:00"),
            "2026-05-06" to ("10:25" to "18:05"),
            "2026-05-07" to ("10:35" to "18:10"),
            "2026-05-08" to ("10:40" to "17:50")
        )
        days.forEach { (dStr, times) ->
            editor.putInt("dose_vitamins_$dStr", 2)
            editor.putString("dtime_vitamins_${dStr}_0", times.first)
            editor.putString("dtime_vitamins_${dStr}_1", times.second)
        }
        editor.apply()

        val migratedRepo = SupplementRepository(FakePrefsContext(legacyPrefs))
        assertNull(legacyPrefs.getString("learn_vitamins_wd", null))
        assertTrue(legacyPrefs.getBoolean("learning_schema_v2_migrated", false))

        val testDay = LocalDate.of(2026, 5, 11)
        val dose1 = migratedRepo.getNextResolvedReminder(vitamins, currentCount = 0, date = testDay)
        val dose2 = migratedRepo.getNextResolvedReminder(vitamins, currentCount = 1, date = testDay)
        assertNotNull(dose1)
        assertNotNull(dose2)
        assertEquals(LocalTime.of(10, 30), dose1!!.habitTime)
        assertEquals(LocalTime.of(18, 0), dose2!!.habitTime)
    }

    @Test
    fun clearAllLearnedTimes_removesOnlyAdaptiveProfiles_preservingHistoryStreakAndSupplements() {
        val today = LocalDate.now()
        val item = SupplementItem(
            id = "vit_reset",
            name = "Witaminy",
            icon = "capsule",
            targetPerDay = 2
        )
        repo.saveSupplements(listOf(item))
        repo.setCount(item.id, 2, today, adjustStock = false, recordLearningTime = true, intakeTime = LocalTime.of(10, 30))
        seedLearnedSamples(
            item.id,
            0,
            "wd",
            listOf(
                LocalDate.of(2026, 5, 4) to (10 * 60 + 30),
                LocalDate.of(2026, 5, 5) to (10 * 60 + 30),
                LocalDate.of(2026, 5, 6) to (10 * 60 + 30),
                LocalDate.of(2026, 5, 7) to (10 * 60 + 30),
                LocalDate.of(2026, 5, 8) to (10 * 60 + 30)
            )
        )
        assertTrue(repo.hasLearnedSamples(item.id))

        val removedKeys = repo.clearAllLearnedTimes()
        assertTrue(removedKeys >= 1)
        assertFalse(repo.hasLearnedSamples(item.id))
        // Suplementy, dzisiejsza historia dawek, dtime oraz passa sa nietkniete
        assertEquals(1, repo.getSupplements().size)
        assertEquals(2, repo.getCount(item.id, today))
        assertEquals(1, repo.getCurrentStreak())
        // Ponowne utworzenie repozytorium nie uruchamia ponownie migracji na wyczyszczonym profilu
        val reloadedRepo = SupplementRepository(FakePrefsContext(prefs))
        assertFalse(reloadedRepo.hasLearnedSamples(item.id))
    }

    @Test
    fun onboardingFlags_persistAcrossRepositoryReload() {
        assertFalse(repo.isWidgetPromptDismissed())
        assertFalse(repo.wasNotificationPermissionPromptShown())

        repo.setWidgetPromptDismissed(true)
        repo.setNotificationPermissionPromptShown(true)

        val reloadedRepo = SupplementRepository(FakePrefsContext(prefs))
        assertTrue(reloadedRepo.isWidgetPromptDismissed())
        assertTrue(reloadedRepo.wasNotificationPermissionPromptShown())
    }

    @Test
    fun getTimeBlockStatuses_marksMorningCompletedAfterFirstBundleDoseAndLeavesEveningPending() {
        val today = LocalDate.now()
        val vitamins = SupplementItem(
            id = "vit_bundle",
            name = "Witaminy",
            icon = "capsule",
            targetPerDay = 2,
            timeBlocks = setOf(TimeOfDayBlock.MORNING),
            bundledItems = listOf(
                BundledSupplement(id = "s1", name = "Multivitamin", doseHint = "Rano • Wieczór"),
                BundledSupplement(id = "s2", name = "Witamina D3", doseHint = "1 kaps.")
            )
        )
        val creatine = SupplementItem(
            id = "cre_eve",
            name = "Kreatyna",
            icon = "powder",
            targetPerDay = 1,
            timeBlocks = setOf(TimeOfDayBlock.EVENING)
        )
        repo.saveSupplements(listOf(vitamins, creatine))

        // Przed zaliczeniem: Rano 0/1, Wieczór 0/2
        val before = repo.getTimeBlockStatuses(today)
        assertEquals(2, before.size)
        assertEquals(TimeOfDayBlock.MORNING, before[0].block)
        assertEquals(0, before[0].doneCount)
        assertEquals(1, before[0].totalCount)
        assertEquals(TimeOfDayBlock.EVENING, before[1].block)
        assertEquals(0, before[1].doneCount)
        assertEquals(2, before[1].totalCount)

        // Po odhaczeniu 1. dawki Witamin: Rano 1/1 (zaliczone), Wieczór nadal 0/2
        repo.setCount("vit_bundle", 1, today)
        val afterFirst = repo.getTimeBlockStatuses(today)
        assertTrue(afterFirst[0].isCompleted)
        assertEquals(1, afterFirst[0].doneCount)
        assertEquals(1, afterFirst[0].totalCount)
        assertFalse(afterFirst[1].isCompleted)
        assertEquals(0, afterFirst[1].doneCount)
        assertEquals(2, afterFirst[1].totalCount)
    }
}
