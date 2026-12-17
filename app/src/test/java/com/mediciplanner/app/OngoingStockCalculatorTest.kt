package com.mediciplanner.app

import com.mediciplanner.app.core.util.OngoingStockCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OngoingStockCalculatorTest {

    @Test
    fun constants_matchExpectedDefaults() {
        assertEquals(7, OngoingStockCalculator.ONGOING_FALLBACK_DAYS)
        assertEquals(60, OngoingStockCalculator.DEFAULT_ONGOING_ROLLING_CAP_DAYS)
        assertEquals(5, OngoingStockCalculator.DEFAULT_ONGOING_LOW_STOCK_DAYS)
    }

    @Test
    fun wholeNumberStockAndDoses_computesExactDailyRateAndWindow() {
        val plan = OngoingStockCalculator.calculate(
            stockCount = 30,
            doseAmounts = listOf(1.0, 1.0),
            intervalDays = 1
        )

        assertTrue(plan.isSchedulable)
        assertEquals(2.0, plan.dailyRate, 1e-9)
        assertEquals(15, plan.estimatedDays)
        assertEquals(15, plan.scheduleWindowDays)
        assertFalse(plan.usedFallback)
        assertFalse(plan.isBelowOneDayStock)
        assertFalse(plan.isCapped)
        assertEquals(15.0, plan.daysRemaining, 1e-9)
        assertFalse(plan.isLowStock)
    }

    @Test
    fun fractionalDoses_halfAndOneAndHalf_floorsEstimatedDays() {
        val halfDosePlan = OngoingStockCalculator.calculate(
            stockCount = 10,
            doseAmounts = listOf(0.5),
            intervalDays = 1
        )
        assertTrue(halfDosePlan.isSchedulable)
        assertEquals(0.5, halfDosePlan.dailyRate, 1e-9)
        assertEquals(20, halfDosePlan.estimatedDays)
        assertEquals(20, halfDosePlan.scheduleWindowDays)
        assertEquals(20.0, halfDosePlan.daysRemaining, 1e-9)
        assertFalse(halfDosePlan.isLowStock)

        val oneAndHalfPlan = OngoingStockCalculator.calculate(
            stockCount = 10,
            doseAmounts = listOf(1.5),
            intervalDays = 1
        )
        assertTrue(oneAndHalfPlan.isSchedulable)
        assertEquals(1.5, oneAndHalfPlan.dailyRate, 1e-9)
        assertEquals(6, oneAndHalfPlan.estimatedDays)
        assertEquals(6, oneAndHalfPlan.scheduleWindowDays)
        assertEquals(10.0 / 1.5, oneAndHalfPlan.daysRemaining, 1e-9)
        assertFalse(oneAndHalfPlan.isLowStock)
    }

    @Test
    fun intervalGreaterThanOne_dividesCycleDoseByIntervalDays() {
        val plan = OngoingStockCalculator.calculate(
            stockCount = 15,
            doseAmounts = listOf(1.0, 2.0),
            intervalDays = 2
        )

        assertTrue(plan.isSchedulable)
        assertEquals(1.5, plan.dailyRate, 1e-9)
        assertEquals(10, plan.estimatedDays)
        assertEquals(10, plan.scheduleWindowDays)
        assertEquals(10.0, plan.daysRemaining, 1e-9)
        assertFalse(plan.isLowStock)
    }

    @Test
    fun zeroOrNegativeInterval_clampsIntervalToOne() {
        val plan = OngoingStockCalculator.calculate(
            stockCount = 10,
            doseAmounts = listOf(1.0),
            intervalDays = 0
        )

        assertEquals(1.0, plan.dailyRate, 1e-9)
        assertEquals(10, plan.estimatedDays)
    }

    @Test
    fun positiveStockLessThanOneDayConsumption_usesFallbackAndMarksBelowOneDay() {
        val plan = OngoingStockCalculator.calculate(
            stockCount = 1,
            doseAmounts = listOf(1.0, 1.0),
            intervalDays = 1
        )

        assertTrue(plan.isSchedulable)
        assertEquals(2.0, plan.dailyRate, 1e-9)
        assertEquals(0, plan.estimatedDays)
        assertEquals(OngoingStockCalculator.ONGOING_FALLBACK_DAYS, plan.scheduleWindowDays)
        assertTrue(plan.usedFallback)
        assertTrue(plan.isBelowOneDayStock)
        assertEquals(0.5, plan.daysRemaining, 1e-9)
        assertTrue(plan.isLowStock)
    }

    @Test
    fun zeroAndNegativeStock_fallBackToSevenDaysWithUsedFallbackTrue() {
        val zeroPlan = OngoingStockCalculator.calculate(
            stockCount = 0,
            doseAmounts = listOf(1.0),
            intervalDays = 1
        )
        assertTrue(zeroPlan.isSchedulable)
        assertEquals(1.0, zeroPlan.dailyRate, 1e-9)
        assertEquals(0, zeroPlan.estimatedDays)
        assertEquals(7, zeroPlan.scheduleWindowDays)
        assertTrue(zeroPlan.usedFallback)
        assertFalse(zeroPlan.isBelowOneDayStock)
        assertEquals(0.0, zeroPlan.daysRemaining, 1e-9)
        assertTrue(zeroPlan.isLowStock)

        val negativePlan = OngoingStockCalculator.calculate(
            stockCount = -5,
            doseAmounts = listOf(2.0),
            intervalDays = 1
        )
        assertTrue(negativePlan.isSchedulable)
        assertEquals(2.0, negativePlan.dailyRate, 1e-9)
        assertEquals(0, negativePlan.estimatedDays)
        assertEquals(7, negativePlan.scheduleWindowDays)
        assertTrue(negativePlan.usedFallback)
        assertFalse(negativePlan.isBelowOneDayStock)
        assertEquals(0.0, negativePlan.daysRemaining, 1e-9)
        assertTrue(negativePlan.isLowStock)
    }

    @Test
    fun largeStock_capsScheduleWindowAtRollingCapWhileKeepingEstimatedDaysAccurate() {
        val plan = OngoingStockCalculator.calculate(
            stockCount = 365,
            doseAmounts = listOf(1.0),
            intervalDays = 1
        )

        assertTrue(plan.isSchedulable)
        assertEquals(1.0, plan.dailyRate, 1e-9)
        assertEquals(365, plan.estimatedDays)
        assertEquals(60, plan.scheduleWindowDays)
        assertTrue(plan.isCapped)
        assertFalse(plan.usedFallback)
        assertEquals(365.0, plan.daysRemaining, 1e-9)
        assertFalse(plan.isLowStock)
    }

    @Test
    fun emptyOrNonPositiveSchedules_returnNonSchedulableZeroRateResult() {
        val emptyPlan = OngoingStockCalculator.calculate(
            stockCount = 20,
            doseAmounts = emptyList(),
            intervalDays = 1
        )
        assertFalse(emptyPlan.isSchedulable)
        assertEquals(0.0, emptyPlan.dailyRate, 1e-9)
        assertEquals(0, emptyPlan.estimatedDays)
        assertEquals(0, emptyPlan.scheduleWindowDays)
        assertFalse(emptyPlan.usedFallback)
        assertEquals(0.0, emptyPlan.daysRemaining, 1e-9)
        assertFalse(emptyPlan.isLowStock)

        val zeroDosePlan = OngoingStockCalculator.calculate(
            stockCount = 20,
            doseAmounts = listOf(0.0, -1.0, Double.NaN),
            intervalDays = 1
        )
        assertFalse(zeroDosePlan.isSchedulable)
        assertEquals(0.0, zeroDosePlan.dailyRate, 1e-9)
        assertEquals(0, zeroDosePlan.scheduleWindowDays)
        assertFalse(zeroDosePlan.isLowStock)
    }

    @Test
    fun dayBasedLowStockThreshold_triggersAtOrBelowFiveDaysAndNotAbove() {
        // 10 stock / 2.0 dailyRate = 5.0 days remaining -> low stock
        val atThreshold = OngoingStockCalculator.calculate(
            stockCount = 10,
            doseAmounts = listOf(1.0, 1.0),
            intervalDays = 1
        )
        assertEquals(5.0, atThreshold.daysRemaining, 1e-9)
        assertTrue(atThreshold.isLowStock)

        // 11 stock / 2.0 dailyRate = 5.5 days remaining -> not low stock
        val aboveThreshold = OngoingStockCalculator.calculate(
            stockCount = 11,
            doseAmounts = listOf(1.0, 1.0),
            intervalDays = 1
        )
        assertEquals(5.5, aboveThreshold.daysRemaining, 1e-9)
        assertFalse(aboveThreshold.isLowStock)

        // Fractional low stock: 7 stock / 1.5 dailyRate = 4.666... days -> low stock
        val belowThreshold = OngoingStockCalculator.calculate(
            stockCount = 7,
            doseAmounts = listOf(1.5),
            intervalDays = 1
        )
        assertEquals(7.0 / 1.5, belowThreshold.daysRemaining, 1e-9)
        assertTrue(belowThreshold.isLowStock)
    }

    @Test
    fun stockLessThanOneUnitSafetyFloor_triggersLowStockEvenWhenDaysRemainingExceedFive() {
        // 0.8 stock at 0.1 dailyRate = 8.0 days remaining, but stockCount < 1.0 safety floor
        val plan = OngoingStockCalculator.calculate(
            stockCount = 0.8,
            doseAmounts = listOf(0.1),
            intervalDays = 1
        )

        assertTrue(plan.isSchedulable)
        assertEquals(8.0, plan.daysRemaining, 1e-9)
        assertEquals(8, plan.estimatedDays)
        assertTrue(plan.isLowStock)
    }

    @Test
    fun syrupDosedInTsp_convertsToMlBeforeDailyRateAndDaysRemaining() {
        // 1 tsp Morning + 1 tsp Night = 2 tsp/day = 10 mL/day; 100 mL stock -> 10 days (not 50 days)
        val plan = OngoingStockCalculator.calculateForDoses(
            stockCount = 100,
            doses = listOf(1.0 to "tsp", 1.0 to "tsp"),
            intervalDays = 1
        )
        assertTrue(plan.isSchedulable)
        assertEquals(10.0, plan.dailyRate, 1e-9)
        assertEquals(10, plan.estimatedDays)
        assertEquals(10.0, plan.daysRemaining, 1e-9)
        assertFalse(plan.isLowStock)

        // Mixed tsp + mL with interval = 2: (1 tsp [5 mL] + 5 mL) / 2 days = 5 mL/day; 25 mL stock -> 5 days (low stock)
        val mixedPlan = OngoingStockCalculator.calculateForDoses(
            stockCount = 25,
            doses = listOf(1.0 to "tsp", 5.0 to "mL"),
            intervalDays = 2
        )
        assertEquals(5.0, mixedPlan.dailyRate, 1e-9)
        assertEquals(5, mixedPlan.estimatedDays)
        assertEquals(5.0, mixedPlan.daysRemaining, 1e-9)
        assertTrue(mixedPlan.isLowStock)
    }
}
