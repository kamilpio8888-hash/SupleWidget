package pl.suplewidget.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DayProgressRingRendererTest {

    private val baseDate = LocalDate.of(2026, 12, 28)

    private fun makeDay(
        completed: Int,
        required: Int,
        isToday: Boolean = false,
        isFrozen: Boolean = false,
        isDayOff: Boolean = false,
        isFuture: Boolean = false,
        isBeforeHistoryStart: Boolean = false
    ) = DaySummary(
        date = baseDate,
        dayShort = "Pn",
        completedDoses = completed,
        requiredDoses = required,
        isDayOff = isDayOff,
        isToday = isToday,
        isFuture = isFuture,
        isFrozen = isFrozen,
        isBeforeHistoryStart = isBeforeHistoryStart
    )

    @Test
    fun resolveSpec_todayInProgress_usesPendingSegmentsNotMissedAndShowsFraction() {
        val zero = DayProgressRingRenderer.resolveSpec(makeDay(completed = 0, required = 3, isToday = true))
        assertEquals(DayRingStatus.TODAY_IN_PROGRESS, zero.status)
        assertEquals(DayRingRenderMode.SEGMENTED, zero.renderMode)
        assertEquals(0, zero.takenDoses)
        assertEquals(0, zero.missedDoses)
        assertEquals(3, zero.pendingDoses)
        assertEquals("0/3", zero.centerText)
        assertFalse(zero.showCheckmark)
        assertFalse(zero.showSnowflake)

        val partial = DayProgressRingRenderer.resolveSpec(makeDay(completed = 2, required = 3, isToday = true))
        assertEquals(DayRingStatus.TODAY_IN_PROGRESS, partial.status)
        assertEquals(2, partial.takenDoses)
        assertEquals(0, partial.missedDoses)
        assertEquals(1, partial.pendingDoses)
        assertEquals("2/3", partial.centerText)
    }

    @Test
    fun resolveSpec_fullDayTodayOrPast_showsCheckmarkAndZeroMissed() {
        val todayFull = DayProgressRingRenderer.resolveSpec(makeDay(completed = 3, required = 3, isToday = true))
        assertEquals(DayRingStatus.FULL, todayFull.status)
        assertEquals(DayRingRenderMode.SEGMENTED, todayFull.renderMode)
        assertEquals(3, todayFull.takenDoses)
        assertEquals(0, todayFull.missedDoses)
        assertEquals(0, todayFull.pendingDoses)
        assertTrue(todayFull.showCheckmark)
        assertFalse(todayFull.showSnowflake)

        val pastFull = DayProgressRingRenderer.resolveSpec(makeDay(completed = 4, required = 4, isToday = false))
        assertEquals(DayRingStatus.FULL, pastFull.status)
        assertTrue(pastFull.showCheckmark)
    }

    @Test
    fun resolveSpec_pastPartialDay_marksRemainingAsMissedAndShowsFraction() {
        val spec = DayProgressRingRenderer.resolveSpec(makeDay(completed = 1, required = 3, isToday = false))
        assertEquals(DayRingStatus.PAST_PARTIAL, spec.status)
        assertEquals(DayRingRenderMode.SEGMENTED, spec.renderMode)
        assertEquals(1, spec.takenDoses)
        assertEquals(2, spec.missedDoses)
        assertEquals(0, spec.pendingDoses)
        assertEquals("1/3", spec.centerText)
        assertFalse(spec.showCheckmark)
    }

    @Test
    fun resolveSpec_pastCompletelyMissedDay_marksAllAsMissedAndShowsZeroOverTotal() {
        val spec = DayProgressRingRenderer.resolveSpec(makeDay(completed = 0, required = 3, isToday = false))
        assertEquals(DayRingStatus.PAST_MISSED, spec.status)
        assertEquals(DayRingRenderMode.SEGMENTED, spec.renderMode)
        assertEquals(0, spec.takenDoses)
        assertEquals(3, spec.missedDoses)
        assertEquals(0, spec.pendingDoses)
        assertEquals("0/3", spec.centerText)
    }

    @Test
    fun resolveSpec_frozenDay_showsSnowflakeAndNeverMarksMissed() {
        val spec = DayProgressRingRenderer.resolveSpec(makeDay(completed = 0, required = 3, isToday = false, isFrozen = true))
        assertEquals(DayRingStatus.FROZEN, spec.status)
        assertEquals(0, spec.missedDoses)
        assertEquals(0, spec.pendingDoses)
        assertTrue(spec.showSnowflake)
        assertFalse(spec.showCheckmark)
    }

    @Test
    fun resolveSpec_renderModeThresholds_handleOneDoseTwoToEightAndAboveEight() {
        val oneDose = DayProgressRingRenderer.resolveSpec(makeDay(completed = 0, required = 1, isToday = true))
        assertEquals(DayRingRenderMode.SINGLE_CONTINUOUS, oneDose.renderMode)

        val twoDoses = DayProgressRingRenderer.resolveSpec(makeDay(completed = 1, required = 2, isToday = false))
        assertEquals(DayRingRenderMode.SEGMENTED, twoDoses.renderMode)

        val eightDoses = DayProgressRingRenderer.resolveSpec(makeDay(completed = 5, required = 8, isToday = false))
        assertEquals(DayRingRenderMode.SEGMENTED, eightDoses.renderMode)

        val nineDoses = DayProgressRingRenderer.resolveSpec(makeDay(completed = 5, required = 9, isToday = false))
        assertEquals(DayRingRenderMode.CONTINUOUS_DUAL, nineDoses.renderMode)
        assertEquals(5, nineDoses.takenDoses)
        assertEquals(4, nineDoses.missedDoses)
        assertEquals("5/9", nineDoses.centerText)
    }

    @Test
    fun resolveSpec_dayOffAndFutureDay_returnMutedStates() {
        val dayOff = DayProgressRingRenderer.resolveSpec(makeDay(completed = 0, required = 0, isDayOff = true))
        assertEquals(DayRingStatus.DAY_OFF, dayOff.status)
        assertEquals("–", dayOff.centerText)

        val future = DayProgressRingRenderer.resolveSpec(makeDay(completed = 0, required = 3, isFuture = true))
        assertEquals(DayRingStatus.FUTURE, future.status)

        val preStart = DayProgressRingRenderer.resolveSpec(
            makeDay(completed = 0, required = 3, isBeforeHistoryStart = true)
        )
        assertEquals(DayRingStatus.PRE_START, preStart.status)
        assertEquals(0, preStart.missedDoses)
        assertEquals(0, preStart.pendingDoses)
        assertFalse(preStart.showCheckmark)
        assertFalse(preStart.showSnowflake)
    }
}
