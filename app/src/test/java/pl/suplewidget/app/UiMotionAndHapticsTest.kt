package pl.suplewidget.app

import android.view.HapticFeedbackConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

class UiMotionAndHapticsTest {

    @Test
    fun resolveTabTransitionDirection_returnsForwardBackwardOrNone() {
        assertEquals(UiMotionHelper.DIRECTION_FORWARD, UiMotionHelper.resolveTabTransitionDirection(0, 1))
        assertEquals(UiMotionHelper.DIRECTION_FORWARD, UiMotionHelper.resolveTabTransitionDirection(0, 3))
        assertEquals(UiMotionHelper.DIRECTION_FORWARD, UiMotionHelper.resolveTabTransitionDirection(1, 2))

        assertEquals(UiMotionHelper.DIRECTION_BACKWARD, UiMotionHelper.resolveTabTransitionDirection(3, 2))
        assertEquals(UiMotionHelper.DIRECTION_BACKWARD, UiMotionHelper.resolveTabTransitionDirection(3, 0))
        assertEquals(UiMotionHelper.DIRECTION_BACKWARD, UiMotionHelper.resolveTabTransitionDirection(2, 1))

        assertEquals(UiMotionHelper.DIRECTION_NONE, UiMotionHelper.resolveTabTransitionDirection(0, 0))
        assertEquals(UiMotionHelper.DIRECTION_NONE, UiMotionHelper.resolveTabTransitionDirection(2, 2))
    }

    @Test
    fun resolveMonthTransitionDirection_handlesSameYearAndYearBoundary() {
        assertEquals(
            UiMotionHelper.DIRECTION_FORWARD,
            UiMotionHelper.resolveMonthTransitionDirection(YearMonth.of(2026, 5), YearMonth.of(2026, 6))
        )
        assertEquals(
            UiMotionHelper.DIRECTION_BACKWARD,
            UiMotionHelper.resolveMonthTransitionDirection(YearMonth.of(2026, 5), YearMonth.of(2026, 4))
        )
        assertEquals(
            UiMotionHelper.DIRECTION_FORWARD,
            UiMotionHelper.resolveMonthTransitionDirection(YearMonth.of(2026, 12), YearMonth.of(2027, 1))
        )
        assertEquals(
            UiMotionHelper.DIRECTION_BACKWARD,
            UiMotionHelper.resolveMonthTransitionDirection(YearMonth.of(2027, 1), YearMonth.of(2026, 12))
        )
        assertEquals(
            UiMotionHelper.DIRECTION_NONE,
            UiMotionHelper.resolveMonthTransitionDirection(YearMonth.of(2026, 12), YearMonth.of(2026, 12))
        )
    }

    @Test
    fun appHaptics_resolvesSubtleTickAcrossApiLevels() {
        assertEquals(
            HapticFeedbackConstants.SEGMENT_TICK,
            AppHaptics.resolveFeedbackConstant(HapticEvent.SUBTLE_TICK, sdkInt = 34)
        )
        assertEquals(
            HapticFeedbackConstants.SEGMENT_TICK,
            AppHaptics.resolveFeedbackConstant(HapticEvent.SUBTLE_TICK, sdkInt = 36)
        )
        assertEquals(
            HapticFeedbackConstants.CLOCK_TICK,
            AppHaptics.resolveFeedbackConstant(HapticEvent.SUBTLE_TICK, sdkInt = 33)
        )
        assertEquals(
            HapticFeedbackConstants.CLOCK_TICK,
            AppHaptics.resolveFeedbackConstant(HapticEvent.SUBTLE_TICK, sdkInt = 26)
        )
        assertFalse(AppHaptics.shouldPerformDoublePulse(HapticEvent.SUBTLE_TICK))
    }

    @Test
    fun appHaptics_resolvesDoseCheckAndFullDayAcrossApiLevels() {
        assertEquals(
            HapticFeedbackConstants.CONFIRM,
            AppHaptics.resolveFeedbackConstant(HapticEvent.DOSE_CHECK, sdkInt = 30)
        )
        assertEquals(
            HapticFeedbackConstants.CONFIRM,
            AppHaptics.resolveFeedbackConstant(HapticEvent.DOSE_CHECK, sdkInt = 36)
        )
        assertEquals(
            HapticFeedbackConstants.CONTEXT_CLICK,
            AppHaptics.resolveFeedbackConstant(HapticEvent.DOSE_CHECK, sdkInt = 29)
        )
        assertEquals(
            HapticFeedbackConstants.CONTEXT_CLICK,
            AppHaptics.resolveFeedbackConstant(HapticEvent.DOSE_CHECK, sdkInt = 23)
        )
        assertEquals(
            HapticFeedbackConstants.VIRTUAL_KEY,
            AppHaptics.resolveFeedbackConstant(HapticEvent.DOSE_CHECK, sdkInt = 22)
        )
        assertFalse(AppHaptics.shouldPerformDoublePulse(HapticEvent.DOSE_CHECK))

        assertEquals(
            HapticFeedbackConstants.CONFIRM,
            AppHaptics.resolveFeedbackConstant(HapticEvent.FULL_DAY_CELEBRATION, sdkInt = 34)
        )
        assertEquals(
            HapticFeedbackConstants.CONTEXT_CLICK,
            AppHaptics.resolveFeedbackConstant(HapticEvent.FULL_DAY_CELEBRATION, sdkInt = 28)
        )
        assertTrue(AppHaptics.shouldPerformDoublePulse(HapticEvent.FULL_DAY_CELEBRATION))
    }

    @Test
    fun appHaptics_resolvesDistinctHardwareVibrationSpecsPerEvent() {
        val tick = AppHaptics.resolveVibrationSpec(HapticEvent.SUBTLE_TICK)
        val dose = AppHaptics.resolveVibrationSpec(HapticEvent.DOSE_CHECK)
        val full = AppHaptics.resolveVibrationSpec(HapticEvent.FULL_DAY_CELEBRATION)

        assertEquals(android.os.VibrationEffect.EFFECT_TICK, tick.predefinedEffectId)
        assertFalse(tick.isDoubleWaveform)

        assertEquals(android.os.VibrationEffect.EFFECT_CLICK, dose.predefinedEffectId)
        assertFalse(dose.isDoubleWaveform)
        assertTrue(dose.fallbackDurationMs > tick.fallbackDurationMs)
        assertTrue(dose.fallbackAmplitude > tick.fallbackAmplitude)

        assertTrue(full.isDoubleWaveform)
        assertEquals(4, AppHaptics.CELEBRATION_TIMINGS.size)
        assertEquals(4, AppHaptics.CELEBRATION_AMPLITUDES.size)
    }
}
