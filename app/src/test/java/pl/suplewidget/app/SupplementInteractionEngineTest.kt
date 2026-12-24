package pl.suplewidget.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SupplementInteractionEngineTest {

    @Test
    fun analyzeIngredientOverlaps_sumsVitaminD3AcrossStandaloneAndBundle_atExactEfsaLimit() {
        val standaloneD3 = SupplementItem(
            id = "d3",
            name = "Witamina D3",
            icon = "softgel",
            hints = "2000 IU",
            targetPerDay = 1
        )
        val morningBundle = SupplementItem(
            id = "bundle_morning",
            name = "Pakiet Rano",
            widgetShortName = "Rano",
            icon = "capsule",
            targetPerDay = 1,
            bundledItems = listOf(
                BundledSupplement(
                    id = "sub_d3",
                    name = "Witamina D3 + K2",
                    doseHint = "2000 IU"
                ),
                BundledSupplement(
                    id = "sub_omega",
                    name = "Omega-3",
                    doseHint = "1000 mg"
                )
            )
        )

        val overlaps = SupplementInteractionEngine.analyzeIngredientOverlaps(listOf(standaloneD3, morningBundle))
        val vitD = overlaps.firstOrNull { it.nutrient == TrackedNutrient.VIT_D }

        assertNotNull(vitD)
        assertEquals(4000.0, vitD!!.totalAmount, 0.001)
        assertTrue(vitD.hasParsedAmount)
        assertTrue(vitD.isDuplicated)
        assertFalse(vitD.isOverLimit) // 4000 IU == EFSA limit (overLimit jest dla > 4000)
        assertTrue(vitD.isNearLimit) // 100% >= 85%
        assertEquals(100, vitD.limitPercent())
        assertEquals(listOf("Witamina D3", "Witamina D3 + K2 (Rano)"), vitD.sources.map { it.sourceLabel })
    }

    @Test
    fun analyzeIngredientOverlaps_convertsMicrogramsToIU_andFlagsVitaminD3OverEfsaLimit() {
        val d3Mcg = SupplementItem(
            id = "d3_mcg",
            name = "Witamina D3",
            icon = "drops",
            ingredientsNote = "Witamina D3 125 µg" // 125 * 40 = 5000 IU > 4000 IU
        )

        val overlaps = SupplementInteractionEngine.analyzeIngredientOverlaps(listOf(d3Mcg))
        val vitD = overlaps.first { it.nutrient == TrackedNutrient.VIT_D }

        assertEquals(5000.0, vitD.totalAmount, 0.001)
        assertTrue(vitD.isOverLimit)
        assertFalse(vitD.isNearLimit)
        assertEquals(125, vitD.limitPercent())
    }

    @Test
    fun analyzeIngredientOverlaps_multipliesByTargetPerDay_andFlagsZincOverEfsaLimit() {
        val zinc = SupplementItem(
            id = "zinc",
            name = "Cynk",
            icon = "tablet",
            hints = "15 mg",
            targetPerDay = 2 // 2 * 15 mg = 30 mg > 25 mg EFSA
        )

        val overlaps = SupplementInteractionEngine.analyzeIngredientOverlaps(listOf(zinc))
        val zincSummary = overlaps.first { it.nutrient == TrackedNutrient.ZINC }

        assertEquals(30.0, zincSummary.totalAmount, 0.001)
        assertTrue(zincSummary.isOverLimit)
        assertEquals(120, zincSummary.limitPercent())
        assertFalse(zincSummary.isDuplicated)
    }

    @Test
    fun analyzeIngredientOverlaps_sumsVitaminB6AcrossMultipleSources_exceeding12mgEfsaLimit() {
        val magB6 = SupplementItem(
            id = "mag_b6",
            name = "Magnez",
            icon = "capsule",
            ingredientsNote = "Magnez 200 mg, Witamina B6 6 mg",
            targetPerDay = 1
        )
        val zma = SupplementItem(
            id = "zma",
            name = "ZMA",
            icon = "capsule",
            ingredientsNote = "Cynk 15 mg, Magnez 250 mg, B6 10 mg",
            targetPerDay = 1
        )

        val overlaps = SupplementInteractionEngine.analyzeIngredientOverlaps(listOf(magB6, zma))
        val b6 = overlaps.first { it.nutrient == TrackedNutrient.VIT_B6 }
        val mag = overlaps.first { it.nutrient == TrackedNutrient.MAGNESIUM }

        assertEquals(16.0, b6.totalAmount, 0.001)
        assertTrue(b6.isOverLimit) // 16 mg > 12 mg EFSA
        assertTrue(b6.isDuplicated)

        assertEquals(450.0, mag.totalAmount, 0.001)
        assertTrue(mag.isOverLimit) // 450 mg > 350 mg
        assertTrue(mag.isDuplicated)
    }

    @Test
    fun analyzeIngredientOverlaps_convertsVitCGramsAndVitAIU_againstEfsaLimits() {
        val vitC1 = SupplementItem(
            id = "vit_c_1",
            name = "Witamina C",
            icon = "powder",
            hints = "Witamina C 1,5 g"
        )
        val vitC2 = SupplementItem(
            id = "vit_c_2",
            name = "Witamina C kaps.",
            icon = "capsule",
            hints = "1000 mg"
        )
        val vitA = SupplementItem(
            id = "vit_a",
            name = "Witamina A",
            icon = "softgel",
            ingredientsNote = "Witamina A 12000 IU" // 12000 * 0.3 = 3600 ug > 3000 ug EFSA
        )

        val overlaps = SupplementInteractionEngine.analyzeIngredientOverlaps(listOf(vitC1, vitC2, vitA))
        val vitC = overlaps.first { it.nutrient == TrackedNutrient.VIT_C }
        val vitASummary = overlaps.first { it.nutrient == TrackedNutrient.VIT_A }

        assertEquals(2500.0, vitC.totalAmount, 0.001)
        assertTrue(vitC.isOverLimit) // > 2000 mg
        assertTrue(vitC.isDuplicated)

        assertEquals(3600.0, vitASummary.totalAmount, 0.001)
        assertTrue(vitASummary.isOverLimit) // > 3000 ug
    }

    @Test
    fun analyzeIngredientOverlaps_reportsUnparsedDuplicateWithoutFalseOverLimit() {
        val multi = SupplementItem(
            id = "multi",
            name = "Multiwitamina",
            icon = "tablet",
            ingredientsNote = "Zawiera cynk i selen"
        )
        val zinc = SupplementItem(
            id = "zinc_plain",
            name = "Cynk chelat",
            icon = "capsule",
            hints = "1 kapsułka dziennie"
        )

        val overlaps = SupplementInteractionEngine.analyzeIngredientOverlaps(listOf(multi, zinc))
        val zincSummary = overlaps.firstOrNull { it.nutrient == TrackedNutrient.ZINC }

        assertNotNull(zincSummary)
        assertTrue(zincSummary!!.isDuplicated)
        assertFalse(zincSummary.hasParsedAmount)
        assertEquals(0.0, zincSummary.totalAmount, 0.001)
        assertFalse(zincSummary.isOverLimit)
        assertFalse(zincSummary.isNearLimit)
    }

    @Test
    fun analyzeIngredientOverlaps_sortsOverLimitBeforeNearLimitBeforeSafe() {
        val safeIron = SupplementItem(
            id = "iron",
            name = "Żelazo",
            icon = "tablet",
            hints = "14 mg" // 31% of 45 mg
        )
        val nearLimitCaffeine = SupplementItem(
            id = "caf",
            name = "Kofeina",
            icon = "capsule",
            hints = "360 mg" // 90% of 400 mg -> nearLimit
        )
        val overLimitSelenium = SupplementItem(
            id = "sel",
            name = "Selen",
            icon = "tablet",
            hints = "300 µg" // 117% of 255 ug -> overLimit
        )

        val overlaps = SupplementInteractionEngine.analyzeIngredientOverlaps(
            listOf(safeIron, nearLimitCaffeine, overLimitSelenium)
        )

        assertEquals(
            listOf(TrackedNutrient.SELENIUM, TrackedNutrient.CAFFEINE, TrackedNutrient.IRON),
            overlaps.map { it.nutrient }
        )
    }

    @Test
    fun analyzeStack_excludesOffCycleSupplementsFromOverlapsAndLimitWarnings() {
        val activeVitD = SupplementItem(
            id = "d3_active",
            name = "Witamina D3",
            icon = "softgel",
            hints = "3000 IU",
            cycleMode = CycleMode.NONE
        )
        val offSeasonVitD = SupplementItem(
            id = "d3_winter",
            name = "Witamina D3 zimowa",
            icon = "drops",
            hints = "3000 IU",
            cycleMode = CycleMode.SEASONAL,
            cycleSeasonStartMonth = 10,
            cycleSeasonEndMonth = 4
        )

        // Lipiec: zimowa D3 jest poza sezonem -> suma 3000 IU (brak przekroczenia)
        val summerReport = SupplementInteractionEngine.analyzeStack(
            listOf(activeVitD, offSeasonVitD),
            date = LocalDate.of(2026, 7, 15)
        )
        assertFalse(summerReport.hasLimitWarnings)
        assertEquals(3000.0, summerReport.overlaps.first { it.nutrient == TrackedNutrient.VIT_D }.totalAmount, 0.001)

        // Styczen: obie aktywne -> suma 6000 IU > 4000 IU EFSA
        val winterReport = SupplementInteractionEngine.analyzeStack(
            listOf(activeVitD, offSeasonVitD),
            date = LocalDate.of(2026, 1, 15)
        )
        assertTrue(winterReport.hasLimitWarnings)
        assertEquals(6000.0, winterReport.overlaps.first { it.nutrient == TrackedNutrient.VIT_D }.totalAmount, 0.001)
    }
}
