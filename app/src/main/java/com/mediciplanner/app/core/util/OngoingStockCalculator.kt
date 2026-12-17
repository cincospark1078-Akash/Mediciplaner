package com.mediciplanner.app.core.util

import kotlin.math.floor

data class OngoingStockPlan(
    val isSchedulable: Boolean,
    val dailyRate: Double,
    val estimatedDays: Int,
    val scheduleWindowDays: Int,
    val usedFallback: Boolean,
    val isBelowOneDayStock: Boolean,
    val isCapped: Boolean,
    val daysRemaining: Double,
    val isLowStock: Boolean
)

enum class StockEscalationLevel(val tier: Int) {
    NONE(0),
    GENTLE_NUDGE(1),
    FIRM_REMINDER(2),
    URGENT_PROMPT(3);

    companion object {
        fun fromFallbackCount(count: Int): StockEscalationLevel = when {
            count <= 0 -> NONE
            count == 1 -> GENTLE_NUDGE
            count == 2 -> FIRM_REMINDER
            else -> URGENT_PROMPT
        }
    }
}

/**
 * Pure, self-contained calculator for ongoing medicine (`durationDays == null && !isAsNeeded`)
 * stock-based reminder window sizing and day-based low-stock evaluation.
 */
object OngoingStockCalculator {

    const val ONGOING_FALLBACK_DAYS = 7
    const val DEFAULT_ONGOING_ROLLING_CAP_DAYS = 60
    const val DEFAULT_ONGOING_LOW_STOCK_DAYS = 5

    private const val FLOOR_EPSILON = 1e-9

    fun computeDailyRate(
        doseAmounts: List<Double>,
        intervalDays: Int = 1
    ): Double {
        val safeInterval = maxOf(1, intervalDays)
        val totalDosePerCycle = doseAmounts
            .filter { it.isFinite() && it > 0.0 }
            .sum()
        if (totalDosePerCycle <= 0.0) return 0.0
        return totalDosePerCycle / safeInterval.toDouble()
    }

    fun computeDailyRateFromDoses(
        doses: List<Pair<Double, String>>,
        intervalDays: Int = 1
    ): Double {
        return computeDailyRate(
            doseAmounts = doses.map { (amount, unit) ->
                if (amount.isFinite() && amount > 0.0) {
                    UnitHelper.toStockQuantity(amount, unit)
                } else {
                    amount
                }
            },
            intervalDays = intervalDays
        )
    }

    fun calculateDaysRemaining(
        stockCount: Double,
        dailyRate: Double
    ): Double {
        return if (dailyRate.isFinite() && dailyRate > 0.0 && stockCount.isFinite() && stockCount > 0.0) {
            stockCount / dailyRate
        } else {
            0.0
        }
    }

    fun isLowStock(
        stockCount: Double,
        dailyRate: Double,
        lowStockDays: Double = DEFAULT_ONGOING_LOW_STOCK_DAYS.toDouble()
    ): Boolean {
        if (!dailyRate.isFinite() || dailyRate <= 0.0) return false
        if (!stockCount.isFinite() || stockCount < 1.0) return true
        val daysRemaining = calculateDaysRemaining(stockCount, dailyRate)
        return daysRemaining <= lowStockDays
    }

    fun calculateForDoses(
        stockCount: Int,
        doses: List<Pair<Double, String>>,
        intervalDays: Int = 1,
        rollingCapDays: Int = DEFAULT_ONGOING_ROLLING_CAP_DAYS,
        lowStockDays: Double = DEFAULT_ONGOING_LOW_STOCK_DAYS.toDouble()
    ): OngoingStockPlan {
        return calculate(
            stockCount = stockCount.toDouble(),
            doseAmounts = doses.map { (amount, unit) ->
                if (amount.isFinite() && amount > 0.0) {
                    UnitHelper.toStockQuantity(amount, unit)
                } else {
                    amount
                }
            },
            intervalDays = intervalDays,
            rollingCapDays = rollingCapDays,
            lowStockDays = lowStockDays
        )
    }

    fun calculate(
        stockCount: Int,
        doseAmounts: List<Double>,
        intervalDays: Int = 1,
        rollingCapDays: Int = DEFAULT_ONGOING_ROLLING_CAP_DAYS,
        lowStockDays: Double = DEFAULT_ONGOING_LOW_STOCK_DAYS.toDouble()
    ): OngoingStockPlan {
        return calculate(
            stockCount = stockCount.toDouble(),
            doseAmounts = doseAmounts,
            intervalDays = intervalDays,
            rollingCapDays = rollingCapDays,
            lowStockDays = lowStockDays
        )
    }

    fun calculate(
        stockCount: Double,
        doseAmounts: List<Double>,
        intervalDays: Int = 1,
        rollingCapDays: Int = DEFAULT_ONGOING_ROLLING_CAP_DAYS,
        lowStockDays: Double = DEFAULT_ONGOING_LOW_STOCK_DAYS.toDouble()
    ): OngoingStockPlan {
        val dailyRate = computeDailyRate(doseAmounts = doseAmounts, intervalDays = intervalDays)
        if (dailyRate <= 0.0) {
            return OngoingStockPlan(
                isSchedulable = false,
                dailyRate = 0.0,
                estimatedDays = 0,
                scheduleWindowDays = 0,
                usedFallback = false,
                isBelowOneDayStock = false,
                isCapped = false,
                daysRemaining = 0.0,
                isLowStock = false
            )
        }

        val safeCap = maxOf(1, rollingCapDays)
        val hasPositiveStock = stockCount.isFinite() && stockCount > 0.0
        val daysRemaining = calculateDaysRemaining(stockCount = stockCount, dailyRate = dailyRate)

        if (!hasPositiveStock) {
            val fallbackWindow = minOf(ONGOING_FALLBACK_DAYS, safeCap)
            return OngoingStockPlan(
                isSchedulable = true,
                dailyRate = dailyRate,
                estimatedDays = 0,
                scheduleWindowDays = fallbackWindow,
                usedFallback = true,
                isBelowOneDayStock = false,
                isCapped = ONGOING_FALLBACK_DAYS > safeCap,
                daysRemaining = 0.0,
                isLowStock = isLowStock(stockCount = stockCount, dailyRate = dailyRate, lowStockDays = lowStockDays)
            )
        }

        val estimatedDays = floor(daysRemaining + FLOOR_EPSILON).toInt()
        val isBelowOneDayStock = estimatedDays <= 0
        val effectiveDays = if (isBelowOneDayStock) ONGOING_FALLBACK_DAYS else estimatedDays
        val scheduleWindowDays = minOf(effectiveDays, safeCap)

        return OngoingStockPlan(
            isSchedulable = true,
            dailyRate = dailyRate,
            estimatedDays = estimatedDays,
            scheduleWindowDays = scheduleWindowDays,
            usedFallback = isBelowOneDayStock,
            isBelowOneDayStock = isBelowOneDayStock,
            isCapped = effectiveDays > safeCap,
            daysRemaining = daysRemaining,
            isLowStock = isLowStock(stockCount = stockCount, dailyRate = dailyRate, lowStockDays = lowStockDays)
        )
    }
}
