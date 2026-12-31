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

    @Test
    fun odometerPercentView_computesChangedDigitColumnsOnly() {
        val cols45to60 = OdometerPercentView.computeDigitTransitions(45, 60)
        assertEquals(3, cols45to60.size)
        assertTrue(cols45to60[0].changed)
        assertEquals('4', cols45to60[0].prevChar)
        assertEquals('6', cols45to60[0].nextChar)
        assertEquals(1, cols45to60[0].direction)
        assertTrue(cols45to60[1].changed)
        assertEquals('5', cols45to60[1].prevChar)
        assertEquals('0', cols45to60[1].nextChar)
        assertFalse(cols45to60[2].changed)
        assertEquals('%', cols45to60[2].nextChar)

        val cols45to48 = OdometerPercentView.computeDigitTransitions(45, 48)
        assertFalse(cols45to48[0].changed)
        assertTrue(cols45to48[1].changed)
        assertFalse(cols45to48[2].changed)

        val cols80to100 = OdometerPercentView.computeDigitTransitions(80, 100)
        assertEquals(4, cols80to100.size)
        assertEquals(null, cols80to100[0].prevChar)
        assertEquals('1', cols80to100[0].nextChar)
        assertTrue(cols80to100[0].changed)
        assertTrue(cols80to100[1].changed)
        assertFalse(cols80to100[2].changed) // '0' -> '0' zostaje nieruchome
        assertFalse(cols80to100[3].changed)

        val cols100to75 = OdometerPercentView.computeDigitTransitions(100, 75)
        assertEquals(-1, cols100to75[0].direction)
        assertEquals('1', cols100to75[0].prevChar)
        assertEquals(null, cols100to75[0].nextChar)

        val colsSame = OdometerPercentView.computeDigitTransitions(50, 50)
        assertTrue(colsSame.none { it.changed })
    }

    @Test
    fun ringCelebrationBurst_triggersOnlyOnTransitionBelow100To100() {
        assertFalse(RingCelebrationBurstView.shouldTriggerFullDayBurst(null, 100, hasSupplements = true))
        assertFalse(RingCelebrationBurstView.shouldTriggerFullDayBurst(100, 100, hasSupplements = true))
        assertFalse(RingCelebrationBurstView.shouldTriggerFullDayBurst(100, 67, hasSupplements = true))
        assertFalse(RingCelebrationBurstView.shouldTriggerFullDayBurst(50, 75, hasSupplements = true))
        assertFalse(RingCelebrationBurstView.shouldTriggerFullDayBurst(50, 100, hasSupplements = false))

        assertTrue(RingCelebrationBurstView.shouldTriggerFullDayBurst(0, 100, hasSupplements = true))
        assertTrue(RingCelebrationBurstView.shouldTriggerFullDayBurst(67, 100, hasSupplements = true))
        assertTrue(RingCelebrationBurstView.shouldTriggerFullDayBurst(99, 100, hasSupplements = true))
    }

    @Test
    fun agslLiquidGlassGuard_enforcesApi33OptInAnimationsAndNoPowerSave() {
        assertFalse(
            LiquidGlassShaderOverlayView.shouldRunAgslLiquidGlass(
                sdkInt = 32,
                featureEnabled = true,
                animationsEnabled = true,
                powerSaveMode = false
            )
        )
        assertFalse(
            LiquidGlassShaderOverlayView.shouldRunAgslLiquidGlass(
                sdkInt = 33,
                featureEnabled = false,
                animationsEnabled = true,
                powerSaveMode = false
            )
        )
        assertFalse(
            LiquidGlassShaderOverlayView.shouldRunAgslLiquidGlass(
                sdkInt = 34,
                featureEnabled = true,
                animationsEnabled = false,
                powerSaveMode = false
            )
        )
        assertFalse(
            LiquidGlassShaderOverlayView.shouldRunAgslLiquidGlass(
                sdkInt = 35,
                featureEnabled = true,
                animationsEnabled = true,
                powerSaveMode = true
            )
        )
        assertTrue(
            LiquidGlassShaderOverlayView.shouldRunAgslLiquidGlass(
                sdkInt = 33,
                featureEnabled = true,
                animationsEnabled = true,
                powerSaveMode = false
            )
        )
        assertTrue(
            LiquidGlassShaderOverlayView.shouldRunAgslLiquidGlass(
                sdkInt = 36,
                featureEnabled = true,
                animationsEnabled = true,
                powerSaveMode = false
            )
        )
    }

    @Test
    fun seasonalOverlayPolicy_enforcesMutualExclusionAndResetsOnSwitch() {
        val ny = FestiveSnowOverlayView.resolveOverlayState(AppThemeMode.NEW_YEAR, animationsEnabled = true)
        assertTrue(ny.showNewYearFireworks)
        assertFalse(ny.showSnowOverlay)

        val christmas = FestiveSnowOverlayView.resolveOverlayState(AppThemeMode.CHRISTMAS, animationsEnabled = true)
        assertFalse(christmas.showNewYearFireworks)
        assertTrue(christmas.showSnowOverlay)
        assertEquals(FestiveSnowOverlayView.OverlayStyle.CHRISTMAS_LIGHTS, christmas.snowStyle)

        val winter = FestiveSnowOverlayView.resolveOverlayState(AppThemeMode.WINTER, animationsEnabled = true)
        assertFalse(winter.showNewYearFireworks)
        assertTrue(winter.showSnowOverlay)
        assertEquals(FestiveSnowOverlayView.OverlayStyle.WINTER_SNOW, winter.snowStyle)

        val disabled = FestiveSnowOverlayView.resolveOverlayState(AppThemeMode.NEW_YEAR, animationsEnabled = false)
        assertFalse(disabled.showNewYearFireworks)
        assertFalse(disabled.showSnowOverlay)

        assertFalse(
            FestiveSnowOverlayView.shouldResetPreviousOverlays(
                previousTheme = null,
                previousAnimationsEnabled = null,
                newTheme = AppThemeMode.NEW_YEAR,
                newAnimationsEnabled = true
            )
        )
        assertTrue(
            FestiveSnowOverlayView.shouldResetPreviousOverlays(
                previousTheme = AppThemeMode.CHRISTMAS,
                previousAnimationsEnabled = true,
                newTheme = AppThemeMode.NEW_YEAR,
                newAnimationsEnabled = true
            )
        )
        assertTrue(
            FestiveSnowOverlayView.shouldResetPreviousOverlays(
                previousTheme = AppThemeMode.NEW_YEAR,
                previousAnimationsEnabled = true,
                newTheme = AppThemeMode.NEW_YEAR,
                newAnimationsEnabled = false
            )
        )
        assertFalse(
            FestiveSnowOverlayView.shouldResetPreviousOverlays(
                previousTheme = AppThemeMode.NEW_YEAR,
                previousAnimationsEnabled = true,
                newTheme = AppThemeMode.NEW_YEAR,
                newAnimationsEnabled = true
            )
        )
    }

    @Test
    fun morphActionButtonHelper_preventsDoubleTapWhileMorphing() {
        assertTrue(MorphActionButtonHelper.canStartMorph(MorphButtonState.IDLE))
        assertFalse(MorphActionButtonHelper.canStartMorph(MorphButtonState.COLLAPSING))
        assertFalse(MorphActionButtonHelper.canStartMorph(MorphButtonState.EXPANDING_DONE))
        assertFalse(MorphActionButtonHelper.canStartMorph(MorphButtonState.HOLDING_DONE))
        assertFalse(MorphActionButtonHelper.canStartMorph(MorphButtonState.RESTORING))
    }

    @Test
    fun cardSubtitleFormatter_bindsTrailingSingleLettersAndShortUnitsWithNbsp() {
        assertEquals(
            "WK DZIK Kreatyna Truskawka\u00A0K",
            DashboardCardsRenderer.formatCardSubtitleClean("WK DZIK Kreatyna Truskawka K")
        )
        assertEquals(
            "🌙 Wieczór • 1 porcja (5\u00A0g)",
            DashboardCardsRenderer.formatCardSubtitleClean("🌙 Wieczór • 1 porcja (5 g)")
        )
        assertEquals(
            "Witamina\u00A0D +\u00A0K",
            DashboardCardsRenderer.formatCardSubtitleClean("Witamina D + K")
        )
        assertEquals(
            "Witamina D3 +\u00A0K",
            DashboardCardsRenderer.formatCardSubtitleClean("Witamina D3 + K")
        )
    }

    @Test
    fun blendArgb_interpolatesEndpointsAndMidpointCleanly() {
        val c0 = 0xFF000000.toInt()
        val c1 = 0xFFFFFFFF.toInt()
        assertEquals(c0, UiMotionHelper.blendArgb(c0, c1, 0f))
        assertEquals(c1, UiMotionHelper.blendArgb(c0, c1, 1f))
        val mid = UiMotionHelper.blendArgb(c0, c1, 0.5f)
        val r = (mid ushr 16) and 0xFF
        assertTrue(r in 127..128)
    }

    @Test
    fun adaptiveBentoLayout_givesFullWidthToComplexBundlesAndPairsShortSingles() {
        val bundle4 = SupplementItem(
            id = "b1",
            name = "Witaminy",
            icon = "pill",
            targetPerDay = 2,
            bundledItems = listOf(
                BundledSupplement(id = "s1", name = "Witamina D3"),
                BundledSupplement(id = "s2", name = "Omega-3"),
                BundledSupplement(id = "s3", name = "Magnez"),
                BundledSupplement(id = "s4", name = "Cynk")
            )
        )
        val short1 = SupplementItem(id = "c1", name = "Kreatyna", icon = "powder", targetPerDay = 1)
        val short2 = SupplementItem(id = "c2", name = "Magnez", icon = "pill", targetPerDay = 1)
        val short3 = SupplementItem(id = "c3", name = "Witamina D3", icon = "drop", targetPerDay = 1)
        val short4 = SupplementItem(id = "c4", name = "Omega-3", icon = "omega", targetPerDay = 1)
        val longName = SupplementItem(id = "l1", name = "Kompleks Elektrolitów B", icon = "powder", targetPerDay = 1)

        assertTrue(DashboardCardsRenderer.shouldRenderCardFullWidth(bundle4))
        assertTrue(DashboardCardsRenderer.shouldRenderCardFullWidth(longName))
        assertFalse(DashboardCardsRenderer.shouldRenderCardFullWidth(short1))
        assertFalse(DashboardCardsRenderer.shouldRenderCardFullWidth(short2))

        // Granica slotow widgetu (0..3) nie moze mieszac sie ze slotem 4+ w jednym wierszu
        val rows = DashboardCardsRenderer.groupSupplementsIntoRows(
            listOf(bundle4, short1, short2, short3, short4),
            widgetSlotLimit = 4
        )
        assertEquals(4, rows.size)
        assertEquals(listOf("b1"), rows[0].map { it.value.id })
        assertEquals(listOf("c1", "c2"), rows[1].map { it.value.id })
        assertEquals(listOf("c3"), rows[2].map { it.value.id })
        assertEquals(listOf("c4"), rows[3].map { it.value.id })
        assertEquals(4, rows[3].first().index)
    }

    @Test
    fun tabSharedAxisTiming_staggersIncomingToPreventHeaderGhosting() {
        assertTrue(UiMotionHelper.TAB_EXIT_DURATION_MS < UiMotionHelper.TAB_SLIDE_DURATION_MS)
        assertTrue(UiMotionHelper.TAB_ENTER_DELAY_MS > 0L)
        assertTrue(UiMotionHelper.TAB_ENTER_DELAY_MS < UiMotionHelper.TAB_EXIT_DURATION_MS)
    }

    @Test
    fun bundlePreviewLines_skipsDuplicateParentNameAndFormatsExtraCount() {
        val bundle = SupplementItem(
            id = "vit",
            name = "Witaminy",
            icon = "pill",
            targetPerDay = 2,
            bundledItems = listOf(
                BundledSupplement(id = "s0", name = "Witaminy", doseHint = "1 porcja"),
                BundledSupplement(id = "s1", name = "Trec Endurance Runner's Multivitamin", doseHint = "1 kapsułka"),
                BundledSupplement(id = "s2", name = "Witamina D3 4000 IU", doseHint = "1 kapsułka"),
                BundledSupplement(id = "s3", name = "Omega-3 Gold", doseHint = "1 kapsułka"),
                BundledSupplement(id = "s4", name = "Magnez B6", doseHint = "2 tabletki")
            )
        )
        val statuses = mapOf(
            "s1" to BundledSubStatus.TAKEN,
            "s2" to BundledSubStatus.TAKEN,
            "s3" to BundledSubStatus.SKIPPED,
            "s4" to BundledSubStatus.PENDING
        )
        val lines = DashboardCardsRenderer.buildBundlePreviewLines(bundle, statuses, maxVisible = 3)
        assertEquals(4, lines.size)
        assertFalse("Duplicate parent bundle name should be skipped", lines.any { it.contains("Witaminy —") })
        assertTrue(lines[0].startsWith("✓ Trec Endurance"))
        assertTrue(lines[1].startsWith("✓ Witamina D3"))
        assertTrue(lines[2].startsWith("⊘ Omega-3 Gold") && lines[2].endsWith("(pominięto)"))
        assertEquals("+1 kolejne", lines[3])
    }
}
