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
    fun twoColumnBentoLayout_pairsAllCardsInTwoColumnsRespectingWidgetSlotBoundary() {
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
        val longName = SupplementItem(id = "l1", name = "Kompleks Elektrolitów B", icon = "powder", targetPerDay = 1)
        val short4 = SupplementItem(id = "c4", name = "Omega-3", icon = "omega", targetPerDay = 1)

        val rows = DashboardCardsRenderer.groupSupplementsIntoRows(
            listOf(bundle4, short1, short2, longName, short4),
            widgetSlotLimit = 4
        )
        assertEquals(3, rows.size)
        assertEquals(listOf("b1", "c1"), rows[0].map { it.value.id })
        assertEquals(listOf("c2", "l1"), rows[1].map { it.value.id })
        assertEquals(listOf("c4"), rows[2].map { it.value.id })
        assertEquals(4, rows[2].first().index)

        // Przy nieparzystym limicie granica slotow widgetu nadal nie miesza sie w jednym wierszu
        val oddBoundaryRows = DashboardCardsRenderer.groupSupplementsIntoRows(
            listOf(bundle4, short1, short2, longName),
            widgetSlotLimit = 3
        )
        assertEquals(3, oddBoundaryRows.size)
        assertEquals(listOf("b1", "c1"), oddBoundaryRows[0].map { it.value.id })
        assertEquals(listOf("c2"), oddBoundaryRows[1].map { it.value.id })
        assertEquals(listOf("l1"), oddBoundaryRows[2].map { it.value.id })
    }

    @Test
    fun bundleSummaryLine_formatsPolishPluralsAndOrderedTimeBlocks() {
        assertEquals("1 składnik", DashboardCardsRenderer.formatPolishIngredientsCount(1))
        assertEquals("2 składniki", DashboardCardsRenderer.formatPolishIngredientsCount(2))
        assertEquals("4 składniki", DashboardCardsRenderer.formatPolishIngredientsCount(4))
        assertEquals("5 składników", DashboardCardsRenderer.formatPolishIngredientsCount(5))
        assertEquals("12 składników", DashboardCardsRenderer.formatPolishIngredientsCount(12))
        assertEquals("22 składniki", DashboardCardsRenderer.formatPolishIngredientsCount(22))

        val bundle4 = SupplementItem(
            id = "vit",
            name = "Witaminy",
            icon = "capsule",
            targetPerDay = 2,
            timeBlocks = setOf(TimeOfDayBlock.EVENING, TimeOfDayBlock.MORNING),
            bundledItems = listOf(
                BundledSupplement(id = "s1", name = "Multivitamin"),
                BundledSupplement(id = "s2", name = "Witamina D3"),
                BundledSupplement(id = "s3", name = "Omega-3"),
                BundledSupplement(id = "s4", name = "Testoxx")
            )
        )
        assertEquals("4 składniki • Rano/Wieczór ▾", DashboardCardsRenderer.formatBundleSummaryLine(bundle4))

        val bundle5 = bundle4.copy(
            timeBlocks = setOf(TimeOfDayBlock.MORNING, TimeOfDayBlock.POST_WORKOUT, TimeOfDayBlock.EVENING),
            bundledItems = bundle4.bundledItems + BundledSupplement(id = "s5", name = "Magnez")
        )
        assertEquals("5 składników • Rano/Po tren./Wieczór ▾", DashboardCardsRenderer.formatBundleSummaryLine(bundle5))
    }

    @Test
    fun compactLowStockPill_selectsLowestCriticalStockAcrossParentAndBundledSubs() {
        val healthyBundle = SupplementItem(
            id = "b_ok",
            name = "Witaminy",
            icon = "capsule",
            targetPerDay = 1,
            lowStockDays = 7,
            bundledItems = listOf(
                BundledSupplement(id = "s1", name = "Witamina D3", stockEnabled = true, stockRemaining = 45),
                BundledSupplement(id = "s2", name = "Omega-3", stockEnabled = false, stockRemaining = 2)
            )
        )
        org.junit.Assert.assertNull(DashboardCardsRenderer.resolveLowestCriticalStock(healthyBundle))
        org.junit.Assert.assertNull(DashboardCardsRenderer.formatCompactLowStockPill(healthyBundle))

        val oneCriticalBundle = SupplementItem(
            id = "b_24",
            name = "Witaminy",
            icon = "capsule",
            targetPerDay = 1,
            lowStockDays = 7,
            bundledItems = listOf(
                BundledSupplement(id = "s1", name = "Multivitamin", stockEnabled = true, stockRemaining = 50, unitsPerIntake = 1),
                BundledSupplement(id = "s2", name = "Trec Testoxx ziołowy booster", stockEnabled = true, stockRemaining = 24, unitsPerIntake = 4, stockUnit = "kaps.")
            )
        )
        assertEquals(24, DashboardCardsRenderer.resolveLowestCriticalStock(oneCriticalBundle))
        assertEquals("Zapas: 24 szt.", DashboardCardsRenderer.formatCompactLowStockPill(oneCriticalBundle))

        val multiCriticalBundle = oneCriticalBundle.copy(
            bundledItems = oneCriticalBundle.bundledItems + BundledSupplement(
                id = "s3",
                name = "Magnez B6",
                stockEnabled = true,
                stockRemaining = 9,
                unitsPerIntake = 2,
                stockUnit = "tabl."
            )
        )
        assertEquals(9, DashboardCardsRenderer.resolveLowestCriticalStock(multiCriticalBundle))
        assertEquals("Zapas: 9 szt.", DashboardCardsRenderer.formatCompactLowStockPill(multiCriticalBundle))
        assertEquals("s3", multiCriticalBundle.lowStockBundledItem()?.id)

        val singleLow = SupplementItem(
            id = "c1",
            name = "Kreatyna",
            icon = "powder",
            targetPerDay = 1,
            lowStockDays = 7,
            stockEnabled = true,
            stockRemaining = 6,
            stockUnit = "porcji"
        )
        assertEquals("Zapas: 6 szt.", DashboardCardsRenderer.formatCompactLowStockPill(singleLow))
    }

    @Test
    fun verticalDoseButtonLabel_formatsPendingLearnedManualAndConfirmedTimes() {
        val vitamins = SupplementItem(
            id = "vit",
            name = "Witaminy",
            icon = "capsule",
            targetPerDay = 2,
            timeBlocks = setOf(TimeOfDayBlock.MORNING, TimeOfDayBlock.EVENING)
        )
        val learnedMorning = ResolvedReminder(
            doseIndex = 0,
            habitTime = java.time.LocalTime.of(9, 47),
            triggerTime = java.time.LocalTime.of(10, 17),
            source = ReminderSource.LEARNED_WEEKDAY,
            sampleCount = 6
        )
        assertEquals(
            "○ 1. Rano • ~09:47",
            DashboardCardsRenderer.formatVerticalDoseButtonLabel(
                item = vitamins,
                doseIndex = 0,
                target = 2,
                confirmed = false,
                takenAt = null,
                resolvedReminder = learnedMorning
            )
        )
        assertEquals(
            "○ 2. Wieczór",
            DashboardCardsRenderer.formatVerticalDoseButtonLabel(
                item = vitamins,
                doseIndex = 1,
                target = 2,
                confirmed = false,
                takenAt = null,
                resolvedReminder = null
            )
        )
        assertEquals(
            "✓ 1. 14:21",
            DashboardCardsRenderer.formatVerticalDoseButtonLabel(
                item = vitamins,
                doseIndex = 0,
                target = 2,
                confirmed = true,
                takenAt = "14:21",
                resolvedReminder = null
            )
        )

        val creatine = SupplementItem(
            id = "cre",
            name = "Kreatyna",
            icon = "powder",
            targetPerDay = 1,
            timeBlocks = setOf(TimeOfDayBlock.EVENING)
        )
        val learnedEvening = ResolvedReminder(
            doseIndex = 0,
            habitTime = java.time.LocalTime.of(20, 12),
            triggerTime = java.time.LocalTime.of(20, 42),
            source = ReminderSource.LEARNED_OVERALL,
            sampleCount = 5
        )
        assertEquals(
            "○ 1. Wieczór • ~20:12",
            DashboardCardsRenderer.formatVerticalDoseButtonLabel(
                item = creatine,
                doseIndex = 0,
                target = 1,
                confirmed = false,
                takenAt = null,
                resolvedReminder = learnedEvening
            )
        )
        assertEquals(
            "✓ 14:28",
            DashboardCardsRenderer.formatVerticalDoseButtonLabel(
                item = creatine,
                doseIndex = 0,
                target = 1,
                confirmed = true,
                takenAt = "14:28",
                resolvedReminder = null
            )
        )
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

    @Test
    fun bundleTimeBlocksAndDoseSlotLabels_collectUniqueBlocksFromBundledItemsAndReminders() {
        val vitaminsBundle = SupplementItem(
            id = "vit",
            name = "Witaminy",
            icon = "capsule",
            targetPerDay = 2,
            // Domyslny pojedynczy blok z edytora, gdy pory dnia wynikaja ze skladnikow zestawu
            timeBlocks = setOf(TimeOfDayBlock.MORNING),
            bundledItems = listOf(
                BundledSupplement(id = "s1", name = "Multivitamin", doseHint = "1 kaps. Rano"),
                BundledSupplement(id = "s2", name = "Witamina D3", doseHint = "1 kaps."),
                BundledSupplement(id = "s3", name = "Omega-3", doseHint = "Rano • Wieczór"),
                BundledSupplement(id = "s4", name = "Magnez B6", doseHint = "2 tabl. przed snem")
            )
        )
        assertEquals(
            listOf(TimeOfDayBlock.MORNING, TimeOfDayBlock.EVENING),
            vitaminsBundle.orderedTimeBlocks()
        )
        assertEquals("4 składniki • Rano/Wieczór ▾", DashboardCardsRenderer.formatBundleSummaryLine(vitaminsBundle))
        assertEquals("Rano", DashboardCardsRenderer.resolveDoseBlockLabel(vitaminsBundle, 0))
        assertEquals("Wieczór", DashboardCardsRenderer.resolveDoseBlockLabel(vitaminsBundle, 1))

        val manualAfternoon = ResolvedReminder(
            doseIndex = 1,
            habitTime = java.time.LocalTime.of(15, 38),
            triggerTime = java.time.LocalTime.of(15, 38),
            source = ReminderSource.MANUAL,
            sampleCount = 0
        )
        assertEquals(
            "○ 2. Wieczór • 15:38",
            DashboardCardsRenderer.formatVerticalDoseButtonLabel(
                item = vitaminsBundle,
                doseIndex = 1,
                target = 2,
                confirmed = false,
                takenAt = null,
                resolvedReminder = manualAfternoon
            )
        )

        val reminderOnlyMulti = SupplementItem(
            id = "rem_multi",
            name = "Zestaw dzienny",
            icon = "capsule",
            targetPerDay = 2,
            reminderTimes = "08:30, 15:38",
            timeBlocks = setOf(TimeOfDayBlock.MORNING)
        )
        assertEquals(
            listOf(TimeOfDayBlock.MORNING, TimeOfDayBlock.EVENING),
            reminderOnlyMulti.orderedTimeBlocks()
        )
        assertEquals("Rano", DashboardCardsRenderer.resolveDoseBlockLabel(reminderOnlyMulti, 0))
        assertEquals("Wieczór", DashboardCardsRenderer.resolveDoseBlockLabel(reminderOnlyMulti, 1))
    }

    @Test
    fun conciseCardDoseFormatter_stripsRedundantDailyWordsWithoutBreakingUnits() {
        assertEquals(
            "1 porcja (5 g)",
            DashboardCardsRenderer.formatConciseCardDoseText("1 porcja (5 g dziennie)")
        )
        assertEquals(
            "1 kaps. (4000 IU)",
            DashboardCardsRenderer.formatConciseCardDoseText("1 kaps. dziennie (4000 IU)")
        )
        assertEquals(
            "1 porcja",
            DashboardCardsRenderer.formatConciseCardDoseText("1 porcja (dziennie)")
        )
        assertEquals(
            "2 tabl.",
            DashboardCardsRenderer.formatConciseCardDoseText("2 tabl. na dobę")
        )

        val creatine = SupplementItem(
            id = "cre",
            name = "Kreatyna",
            icon = "powder",
            targetPerDay = 1,
            timeBlocks = setOf(TimeOfDayBlock.EVENING),
            bundledItems = listOf(
                BundledSupplement(
                    id = "c_sub",
                    name = "WK DZIK Kreatyna",
                    doseHint = "1 porcja (5 g dziennie)"
                )
            )
        )
        val cycleInfo = creatine.cyclePhaseOn(java.time.LocalDate.of(2027, 1, 1))
        assertEquals(
            "Wieczór • 1 porcja (5\u00A0g)",
            DashboardCardsRenderer.formatSingleSupplementSubtitle(creatine, activeToday = true, cycleInfo = cycleInfo)
        )
    }

    @Test
    fun morphButtonDoneWidth_expandsNarrowSendButtonToFitFullDoneLabel() {
        // Waski przycisk "Wyślij" (74px) rozszerza sie do pelnego wymiaru "✓ Gotowe" (np. 82 + 24 + 18 = 124px)
        val expanded = MorphActionButtonHelper.computeDoneTargetWidthPx(
            originalWidthPx = 74,
            circleSizePx = 36,
            measuredTextWidthPx = 81.4f,
            horizontalPaddingPx = 24,
            extraSafetyPx = 18f
        )
        assertEquals(124, expanded)
        assertTrue(expanded > 74)

        // Szeroki przycisk nie kurczy sie ponizej swojej oryginalnej szerokosci
        val widePreserved = MorphActionButtonHelper.computeDoneTargetWidthPx(
            originalWidthPx = 210,
            circleSizePx = 40,
            measuredTextWidthPx = 82f,
            horizontalPaddingPx = 28,
            extraSafetyPx = 18f
        )
        assertEquals(210, widePreserved)
    }

    @Test
    fun anchoredDialogMotion_computesCenterOffsetClampedScaleAndDetachedFallback() {
        val editIconRect = AnchoredDialogMotion.AnchorRect(left = 280, top = 420, width = 34, height = 34)
        val modalCardRect = AnchoredDialogMotion.AnchorRect(left = 20, top = 180, width = 340, height = 520)

        val params = AnchoredDialogMotion.computeTransformParams(editIconRect, modalCardRect)
        // Srodek ikony: (297, 437), srodek karty: (190, 440) -> delta = (+107, -3)
        assertEquals(107f, params.translationX, 0.01f)
        assertEquals(-3f, params.translationY, 0.01f)
        // Surowa skala (0.10, 0.065) zostaje bezpiecznie ograniczona do MIN_ANCHOR_SCALE (0.22f)
        assertEquals(AnchoredDialogMotion.MIN_ANCHOR_SCALE, params.scaleX, 0.001f)
        assertEquals(AnchoredDialogMotion.MIN_ANCHOR_SCALE, params.scaleY, 0.001f)

        // Szeroki, niski element zrodlowy nie deformuje przesadnie proporcji karty
        val thinWideAnchor = AnchoredDialogMotion.AnchorRect(left = 30, top = 300, width = 220, height = 22)
        val thinParams = AnchoredDialogMotion.computeTransformParams(thinWideAnchor, modalCardRect)
        assertTrue(thinParams.scaleX / thinParams.scaleY <= AnchoredDialogMotion.MAX_SCALE_ASPECT_RATIO + 0.001f)

        // Gdy widok zrodlowy zostal odpiety (np. po Zapisz i przebudowie siatki), uzywamy zapamietanych wspolrzednych
        val detachedRect = AnchoredDialogMotion.AnchorRect(left = 0, top = 0, width = 0, height = 0)
        assertEquals(
            editIconRect,
            AnchoredDialogMotion.resolveActiveAnchorRect(liveAnchor = detachedRect, fallbackAnchor = editIconRect)
        )
        assertEquals(
            editIconRect,
            AnchoredDialogMotion.resolveActiveAnchorRect(liveAnchor = null, fallbackAnchor = editIconRect)
        )

        // Brak jakiegokolwiek punktu zakotwiczenia daje bezpieczny centralny fallback bez NaN/Infinity
        val fallbackParams = AnchoredDialogMotion.computeTransformParams(null, modalCardRect)
        assertEquals(0f, fallbackParams.translationX, 0.001f)
        assertEquals(0f, fallbackParams.translationY, 0.001f)
        assertEquals(AnchoredDialogMotion.FALLBACK_SCALE, fallbackParams.scaleX, 0.001f)

        // Karta osiaga pelna nieprzezroczystosc w pierwszych ~34% ruchu
        assertEquals(0f, AnchoredDialogMotion.computeOpenCardAlpha(0f), 0.001f)
        assertEquals(1f, AnchoredDialogMotion.computeOpenCardAlpha(AnchoredDialogMotion.CARD_FADE_IN_FRACTION), 0.001f)
        assertEquals(1f, AnchoredDialogMotion.computeOpenCardAlpha(0.8f), 0.001f)
    }
    private fun assertSafeParams(params: AnchoredDialogMotion.AnchoredTransformParams) {
        assertTrue(params.translationX.isFinite())
        assertTrue(params.translationY.isFinite())
        assertTrue(params.scaleX.isFinite())
        assertTrue(params.scaleY.isFinite())
        assertTrue(params.scaleX in 0.22f..1.0f)
        assertTrue(params.scaleY in 0.22f..1.0f)
        assertTrue(params.isSafe())
    }

    @Test
    fun anchoredDialogMotion_handlesZeroNegativeAndDetachedDimensionsWithoutNaNOrInfinity() {
        assertEquals(0.22f, AnchoredDialogMotion.MIN_ANCHOR_SCALE, 0.0001f)
        assertEquals(1.0f, AnchoredDialogMotion.MAX_ANCHOR_SCALE, 0.0001f)
        val anchor = AnchoredDialogMotion.AnchorRect(left = 280, top = 420, width = 34, height = 34)

        // Karta o wymiarach 0 lub ujemnych (jeszcze niezmierzona) -> centralny, skonczony fallback bez dzielenia przez 0
        listOf(
            AnchoredDialogMotion.AnchorRect(0, 0, 0, 0),
            AnchoredDialogMotion.AnchorRect(10, 10, -10, -10),
            AnchoredDialogMotion.AnchorRect(10, 10, 340, 0),
            AnchoredDialogMotion.AnchorRect(10, 10, 0, 520)
        ).forEach { badCard ->
            val p = AnchoredDialogMotion.computeTransformParams(anchor, badCard)
            assertSafeParams(p)
            assertEquals(0f, p.translationX, 0.0001f)
            assertEquals(0f, p.translationY, 0.0001f)
        }

        // Odpiety anchor / wymiary 0 albo ujemne -> fallback bez NaN i Infinity
        val card = AnchoredDialogMotion.AnchorRect(left = 20, top = 180, width = 340, height = 500)
        listOf(
            null,
            AnchoredDialogMotion.AnchorRect(0, 0, 0, 0),
            AnchoredDialogMotion.AnchorRect(50, 50, -5, -5),
            AnchoredDialogMotion.AnchorRect(50, 50, 40, 0)
        ).forEach { badAnchor ->
            val p = AnchoredDialogMotion.computeTransformParams(badAnchor, card)
            assertSafeParams(p)
            assertEquals(0f, p.translationX, 0.0001f)
            assertEquals(0f, p.translationY, 0.0001f)
        }
        assertEquals(null, AnchoredDialogMotion.resolveActiveAnchorRect(null, AnchoredDialogMotion.AnchorRect(0, 0, -1, 0)))
        assertEquals(null, AnchoredDialogMotion.captureViewRectOnScreen(null))

        // Anchor wiekszy od karty -> skala ograniczona do <= 1.0
        val huge = AnchoredDialogMotion.computeTransformParams(AnchoredDialogMotion.AnchorRect(0, 0, 800, 1200), card)
        assertSafeParams(huge)
        assertTrue(huge.scaleX <= 1.0f && huge.scaleY <= 1.0f)

        // Malenki anchor 1x1 przy karcie 1000x1000 -> skala ograniczona do >= 0.22
        val tiny = AnchoredDialogMotion.computeTransformParams(
            AnchoredDialogMotion.AnchorRect(5, 5, 1, 1),
            AnchoredDialogMotion.AnchorRect(0, 0, 1000, 1000)
        )
        assertSafeParams(tiny)
        assertEquals(0.22f, tiny.scaleX, 0.0001f)
        assertEquals(0.22f, tiny.scaleY, 0.0001f)

        // Ekstremalne wspolrzedne nie daja nieskonczonych przesuniec
        val far = AnchoredDialogMotion.computeTransformParams(
            AnchoredDialogMotion.AnchorRect(Int.MAX_VALUE / 2, Int.MIN_VALUE / 2, 40, 40),
            card
        )
        assertSafeParams(far)

        // Sanityzacja zastepuje NaN / +-Infinity i skale spoza zakresu bezpiecznymi wartosciami
        val sanitized = AnchoredDialogMotion.sanitizeTransformParams(
            AnchoredDialogMotion.AnchoredTransformParams(
                translationX = Float.NaN,
                translationY = Float.POSITIVE_INFINITY,
                scaleX = Float.NEGATIVE_INFINITY,
                scaleY = Float.NaN
            )
        )
        assertSafeParams(sanitized)
        assertEquals(0f, sanitized.translationX, 0.0001f)
        assertEquals(0f, sanitized.translationY, 0.0001f)
        assertEquals(AnchoredDialogMotion.FALLBACK_SCALE, sanitized.scaleX, 0.0001f)
        assertEquals(AnchoredDialogMotion.FALLBACK_SCALE, sanitized.scaleY, 0.0001f)

        val outOfRange = AnchoredDialogMotion.sanitizeTransformParams(
            AnchoredDialogMotion.AnchoredTransformParams(12f, -8f, 0f, 7.5f)
        )
        assertSafeParams(outOfRange)
        assertEquals(0.22f, outOfRange.scaleX, 0.0001f)
        assertEquals(1.0f, outOfRange.scaleY, 0.0001f)
        assertEquals(12f, outOfRange.translationX, 0.0001f)
        assertEquals(-8f, outOfRange.translationY, 0.0001f)
        assertTrue(!AnchoredDialogMotion.AnchoredTransformParams(Float.NaN, 0f, 1f, 1f).isSafe())

        // Krycie karty zawsze w 0..1, rowniez dla NaN
        assertEquals(1f, AnchoredDialogMotion.computeOpenCardAlpha(Float.NaN), 0.0001f)
        assertEquals(0f, AnchoredDialogMotion.computeCloseCardAlpha(Float.NaN), 0.0001f)
        assertEquals(1f, AnchoredDialogMotion.computeCloseCardAlpha(0f), 0.0001f)
    }

    @Test
    fun anchoredDialogMotion_blocksOnlyRapidDoubleOpenWhileActiveDialogIsShowing() {
        // Szybkie podwojne klikniecie [✎] / [+] / linii pakietu -> drugie okno zablokowane
        assertTrue(AnchoredDialogMotion.shouldBlockReopen(activeIsShowing = true, activeIsDismissing = false, elapsedSinceActiveShownMs = 80L))
        // Aktywne okno jest juz zamykane (np. „Edytuj zestaw”) -> kolejne okno moze sie otworzyc
        assertTrue(!AnchoredDialogMotion.shouldBlockReopen(activeIsShowing = true, activeIsDismissing = true, elapsedSinceActiveShownMs = 80L))
        // Brak aktywnego okna lub uplynal czas blokady -> brak blokady
        assertTrue(!AnchoredDialogMotion.shouldBlockReopen(activeIsShowing = false, activeIsDismissing = false, elapsedSinceActiveShownMs = 10L))
        assertTrue(!AnchoredDialogMotion.shouldBlockReopen(activeIsShowing = true, activeIsDismissing = false, elapsedSinceActiveShownMs = AnchoredDialogMotion.REOPEN_GUARD_MS))
        // Cofniety zegar (ujemny czas) nigdy nie blokuje na stale
        assertTrue(!AnchoredDialogMotion.shouldBlockReopen(activeIsShowing = true, activeIsDismissing = false, elapsedSinceActiveShownMs = -5L))
    }

    @Test
    fun anchoredDialogMotion_compensatesSpringPressScaleAndPreservesSettingsTileAnchor() {
        // Kafelek Ustawień (np. „Wygląd i motywy”) w spoczynku: left=48, top=260, width=480, height=378, pivot=(240, 189)
        // Podczas kliknięcia ze Spring Press (scale=0.94f) getLocationOnScreen przesuwa (0,0) o +pivot*(1-0.94) = (+14.4, +11.34) -> (62, 271)
        val pressedRect = AnchoredDialogMotion.computeUnscaledRestAnchorRect(
            rawScreenX = 62,
            rawScreenY = 271,
            width = 480,
            height = 378,
            scaleX = 0.94f,
            scaleY = 0.94f,
            pivotX = 240f,
            pivotY = 189f
        )
        assertEquals(AnchoredDialogMotion.AnchorRect(left = 48, top = 260, width = 480, height = 378), pressedRect)

        // Przy lekkim odbiciu sprężystym (scale=1.02f) również odzyskuje dokładny prostokąt spoczynkowy
        val overshootRect = AnchoredDialogMotion.computeUnscaledRestAnchorRect(
            rawScreenX = 43,
            rawScreenY = 256,
            width = 480,
            height = 378,
            scaleX = 1.02f,
            scaleY = 1.02f,
            pivotX = 240f,
            pivotY = 189f
        )
        assertEquals(AnchoredDialogMotion.AnchorRect(left = 48, top = 260, width = 480, height = 378), overshootRect)

        // Wymiary <= 0 zwracają null, a NaN w skali/pivocie bezpiecznie przechodzi na wartości domyślne
        assertEquals(null, AnchoredDialogMotion.computeUnscaledRestAnchorRect(40, 80, 0, 120))
        assertEquals(null, AnchoredDialogMotion.computeUnscaledRestAnchorRect(40, 80, 200, -5))
        val nanScaleRect = AnchoredDialogMotion.computeUnscaledRestAnchorRect(
            rawScreenX = 48,
            rawScreenY = 260,
            width = 480,
            height = 378,
            scaleX = Float.NaN,
            scaleY = 0f,
            pivotX = Float.NaN,
            pivotY = Float.POSITIVE_INFINITY
        )
        assertEquals(AnchoredDialogMotion.AnchorRect(left = 48, top = 260, width = 480, height = 378), nanScaleRect)

        // Tagi kafelków Ustawień mają spójny prefiks do ponownego odnajdywania widoku po zmianie motywu na żywo
        val themeTag = AnchoredDialogMotion.anchorTag("settings_theme")
        assertTrue(themeTag.startsWith(AnchoredDialogMotion.ANCHOR_TAG_PREFIX))
        assertEquals("suple_anchor:settings_theme", themeTag)
    }
}
