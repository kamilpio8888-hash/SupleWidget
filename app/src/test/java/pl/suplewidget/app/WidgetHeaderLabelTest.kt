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
    fun `morning vitamins at 10-30 show Nast at 08-00 and 09-59 and switch to Ter from 10-00 until taken`() {
        val vitamins = makeItem(
            name = "Witaminy",
            targetPerDay = 2,
            timeBlocks = setOf(TimeOfDayBlock.MORNING, TimeOfDayBlock.EVENING)
        )
        val forecast = learnedReminder(LocalTime.of(10, 30), doseIndex = 0)

        assertEquals(
            "Nast.: Witaminy (~10:30)",
            WidgetUpdater.formatUpcomingHeaderStatus(vitamins, 0, forecast, LocalTime.of(8, 0), false)
        )
        assertEquals(
            "Nast.: Witaminy (~10:30)",
            WidgetUpdater.formatUpcomingHeaderStatus(vitamins, 0, forecast, LocalTime.of(9, 59), false)
        )
        assertEquals(
            "Ter.: Witaminy (~10:30)",
            WidgetUpdater.formatUpcomingHeaderStatus(vitamins, 0, forecast, LocalTime.of(10, 0), false)
        )
        assertEquals(
            "Ter.: Witaminy (~10:30)",
            WidgetUpdater.formatUpcomingHeaderStatus(vitamins, 0, forecast, LocalTime.of(11, 30), false)
        )
    }

    @Test
    fun `evening creatine at 20-12 viewed at 15-48 or 19-30 shows Nast and from 19-42 shows Ter`() {
        val creatine = makeItem("Kreatyna", timeBlocks = setOf(TimeOfDayBlock.EVENING))
        val forecast = learnedReminder(LocalTime.of(20, 12))

        assertEquals(
            "Nast.: Kreatyna (~20:12)",
            WidgetUpdater.formatUpcomingHeaderStatus(creatine, 0, forecast, LocalTime.of(15, 48), false)
        )
        assertEquals(
            "Nast.: Kreatyna (~20:12)",
            WidgetUpdater.formatUpcomingHeaderStatus(creatine, 0, forecast, LocalTime.of(19, 30), false)
        )
        assertEquals(
            "Ter.: Kreatyna (~20:12)",
            WidgetUpdater.formatUpcomingHeaderStatus(creatine, 0, forecast, LocalTime.of(19, 42), false)
        )
    }

    @Test
    fun `evening supplement with manual time at 18-15 shows Nast at 17-20 and Ter at 17-45`() {
        val magnesium = makeItem("Magnez", timeBlocks = setOf(TimeOfDayBlock.EVENING))
        val reminder = manualReminder(LocalTime.of(18, 15))

        assertEquals(
            "Nast.: Magnez (18:15)",
            WidgetUpdater.formatUpcomingHeaderStatus(magnesium, 0, reminder, LocalTime.of(17, 20), false)
        )
        assertEquals(
            "Ter.: Magnez (18:15)",
            WidgetUpdater.formatUpcomingHeaderStatus(magnesium, 0, reminder, LocalTime.of(17, 45), false)
        )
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
    fun `multi-dose supplement with morning taken and evening pending at 15-48 shows Nast and at 17-35 for 18-00 shows Ter`() {
        val vitamins = makeItem(
            name = "Witaminy",
            targetPerDay = 2,
            timeBlocks = setOf(TimeOfDayBlock.MORNING, TimeOfDayBlock.EVENING)
        )
        val secondDose = learnedReminder(LocalTime.of(18, 0), doseIndex = 1)
        assertEquals(
            "Nast.: Witaminy (~18:00)",
            WidgetUpdater.formatUpcomingHeaderStatus(vitamins, 1, secondDose, LocalTime.of(15, 48), false)
        )
        assertEquals(
            "Ter.: Witaminy (~18:00)",
            WidgetUpdater.formatUpcomingHeaderStatus(vitamins, 1, secondDose, LocalTime.of(17, 35), false)
        )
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
