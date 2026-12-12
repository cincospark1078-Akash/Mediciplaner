package com.mediciplanner.app.data.repository

import android.content.Context
import com.mediciplanner.app.core.util.StockEscalationLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Tracks consecutive un-updated fallback cycles / safety-check observations for ongoing medicines
 * (`!isAsNeeded && durationDays == null`) when `stockCount <= 0` or `< 1` full day's consumption.
 *
 * Escalates progressively (`NONE` -> `GENTLE_NUDGE` -> `FIRM_REMINDER` -> `URGENT_PROMPT`)
 * while never stopping or deleting scheduled reminders. Resets immediately once stock is updated.
 */
object OngoingStockEscalationTracker {

    private const val PREFS_NAME = "ongoing_stock_escalation_prefs"
    private const val KEY_PREFIX = "fallback_count_"

    private val counts = ConcurrentHashMap<String, Int>()
    private val _escalationLevelsFlow = MutableStateFlow<Map<String, StockEscalationLevel>>(emptyMap())
    val escalationLevelsFlow: StateFlow<Map<String, StockEscalationLevel>> = _escalationLevelsFlow.asStateFlow()

    @Synchronized
    fun recordFallbackCycle(medicineId: String, context: Context? = null): StockEscalationLevel {
        val current = getFallbackCount(medicineId, context)
        val next = current + 1
        counts[medicineId] = next
        context?.applicationContext
            ?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.putInt("$KEY_PREFIX$medicineId", next)
            ?.apply()
        val level = StockEscalationLevel.fromFallbackCount(next)
        publishLevels()
        return level
    }

    @Synchronized
    fun reset(medicineId: String, context: Context? = null) {
        val hadCount = counts.remove(medicineId) != null
        val prefs = context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val hadPref = prefs?.contains("$KEY_PREFIX$medicineId") == true
        if (hadPref) {
            prefs?.edit()?.remove("$KEY_PREFIX$medicineId")?.apply()
        }
        if (hadCount || hadPref) {
            publishLevels()
        }
    }

    @Synchronized
    fun getFallbackCount(medicineId: String, context: Context? = null): Int {
        counts[medicineId]?.let { return it }
        val persisted = context?.applicationContext
            ?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.getInt("$KEY_PREFIX$medicineId", 0)
            ?: 0
        if (persisted > 0) {
            counts[medicineId] = persisted
        }
        return persisted
    }

    fun getEscalationLevel(medicineId: String, context: Context? = null): StockEscalationLevel {
        return StockEscalationLevel.fromFallbackCount(getFallbackCount(medicineId, context))
    }

    @Synchronized
    internal fun resetForTesting(context: Context? = null) {
        counts.clear()
        context?.applicationContext
            ?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.clear()
            ?.apply()
        _escalationLevelsFlow.value = emptyMap()
    }

    private fun publishLevels() {
        _escalationLevelsFlow.value = counts.mapValues { (_, count) ->
            StockEscalationLevel.fromFallbackCount(count)
        }
    }
}
