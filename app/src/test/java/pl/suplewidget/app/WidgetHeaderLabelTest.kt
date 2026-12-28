package pl.suplewidget.app

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime

class WidgetHeaderLabelTest {

    private fun makeItem(
        name: String,
        targetPerDay: Int = 1,
        timeBlocks: Set<TimeOfDayBlock>
    ): SupplementItem = SupplementItem(
        id = name.lowercase(),
        name = name,
        icon = "capsule",
        targetPerDay = targetPerDay,
        timeBlocks = timeBlocks
    )

    private fun learnedReminder(time: LocalTime, doseIndex: Int = 0): ResolvedReminder =
        ResolvedReminder(
            doseIndex = doseIndex,
            habitTime = time,
            triggerTime = time,
            source = ReminderSource.LEARNED_WEEKDAY,
            sampleCount = 4
        )

    private fun manualReminder(time: LocalTime, doseIndex: Int = 0): ResolvedReminder =
        ResolvedReminder(
            doseIndex = doseIndex,
            habitTime = time,
            triggerTime = time,
            source = ReminderSource.MANUAL,
            sampleCount = 0
        )

    @Test
    fun `evening creatine at 20-12 viewed at 15-48 shows Nast prefix`() {
        val creatine = makeItem("Kreatyna", timeBlocks = setOf(TimeOfDayBlock.EVENING))
        val status = WidgetUpdater.formatUpcomingHeaderStatus(
            item = creatine,
            currentCount = 0,
            nextResolved = learnedReminder(LocalTime.of(20, 12)),
            now = LocalTime.of(15, 48),
            isDoseDueNow = false
        )
        assertEquals("Nast.: Kreatyna (~20:12)", status)
    }

    @Test
    fun `evening creatine at 20-12 viewed at 19-30 inside evening and near window shows Ter prefix`() {
        val creatine = makeItem("Kreatyna", timeBlocks = setOf(TimeOfDayBlock.EVENING))
        val status = WidgetUpdater.formatUpcomingHeaderStatus(
            item = creatine,
            currentCount = 0,
            nextResolved = learnedReminder(LocalTime.of(20, 12)),
            now = LocalTime.of(19, 30),
            isDoseDueNow = false
        )
        assertEquals("Ter.: Kreatyna (~20:12)", status)
    }

    @Test
    fun `evening supplement with expected time at 18-15 viewed at 17-20 within 60 minutes shows Ter prefix`() {
        val magnesium = makeItem("Magnez", timeBlocks = setOf(TimeOfDayBlock.EVENING))
        val status = WidgetUpdater.formatUpcomingHeaderStatus(
            item = magnesium,
            currentCount = 0,
            nextResolved = manualReminder(LocalTime.of(18, 15)),
            now = LocalTime.of(17, 20),
            isDoseDueNow = false
        )
        assertEquals("Ter.: Magnez (18:15)", status)
    }

    @Test
    fun `evening supplement without known time viewed at 15-48 shows Nast and at 19-00 shows Ter`() {
        val ashwa = makeItem("Ashwagandha", timeBlocks = setOf(TimeOfDayBlock.EVENING))
        val afternoon = WidgetUpdater.formatUpcomingHeaderStatus(
            item = ashwa,
            currentCount = 0,
            nextResolved = null,
            now = LocalTime.of(15, 48),
            isDoseDueNow = false
        )
        val evening = WidgetUpdater.formatUpcomingHeaderStatus(
            item = ashwa,
            currentCount = 0,
            nextResolved = null,
            now = LocalTime.of(19, 0),
            isDoseDueNow = false
        )
        assertEquals("Nast.: Ashwagandha", afternoon)
        assertEquals("Ter.: Ashwagandha", evening)
    }

    @Test
    fun `multi-dose supplement with morning taken and evening pending at 15-48 shows Nast`() {
        val vitamins = makeItem(
            name = "Witaminy",
            targetPerDay = 2,
            timeBlocks = setOf(TimeOfDayBlock.MORNING, TimeOfDayBlock.EVENING)
        )
        val status = WidgetUpdater.formatUpcomingHeaderStatus(
            item = vitamins,
            currentCount = 1,
            nextResolved = learnedReminder(LocalTime.of(20, 0), doseIndex = 1),
            now = LocalTime.of(15, 48),
            isDoseDueNow = false
        )
        assertEquals("Nast.: Witaminy (~20:00)", status)
    }

    @Test
    fun `overdue morning supplement flagged as due now still shows Ter prefix`() {
        val vitD = makeItem("Witamina D3", timeBlocks = setOf(TimeOfDayBlock.MORNING))
        val status = WidgetUpdater.formatUpcomingHeaderStatus(
            item = vitD,
            currentCount = 0,
            nextResolved = manualReminder(LocalTime.of(8, 30)),
            now = LocalTime.of(14, 0),
            isDoseDueNow = true
        )
        assertEquals("Ter.: Witamina D3 (08:30)", status)
    }

    @Test
    fun `post-workout supplement without known time viewed in morning shows Nast and in afternoon shows Ter`() {
        val bcaa = makeItem("BCAA", timeBlocks = setOf(TimeOfDayBlock.POST_WORKOUT))
        val morning = WidgetUpdater.formatUpcomingHeaderStatus(
            item = bcaa,
            currentCount = 0,
            nextResolved = null,
            now = LocalTime.of(9, 15),
            isDoseDueNow = false
        )
        val afternoon = WidgetUpdater.formatUpcomingHeaderStatus(
            item = bcaa,
            currentCount = 0,
            nextResolved = null,
            now = LocalTime.of(14, 30),
            isDoseDueNow = false
        )
        assertEquals("Nast.: BCAA", morning)
        assertEquals("Ter.: BCAA", afternoon)
    }
}
