package com.mediciplanner.app.core.util

import com.mediciplanner.app.data.local.entity.DoseSlot
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

private const val SLOT_ENABLE_LEAD_MINUTES = 30L

fun slotWindowTimes(
    slot: DoseSlot,
    customStartTime: LocalTime? = null
): Pair<LocalTime, LocalTime>? = when (slot) {
    DoseSlot.MORNING -> LocalTime.of(6, 0) to LocalTime.of(11, 0)
    DoseSlot.NOON -> LocalTime.of(12, 0) to LocalTime.of(15, 0)
    DoseSlot.NIGHT -> LocalTime.of(18, 0) to LocalTime.of(23, 0)
    DoseSlot.AFTERNOON -> (customStartTime ?: LocalTime.of(16, 0)) to LocalTime.MAX
    DoseSlot.EVENING -> (customStartTime ?: LocalTime.of(19, 0)) to LocalTime.MAX
    DoseSlot.CUSTOM -> customStartTime?.let { it to LocalTime.MAX }
}

/**
 * Pure slot enable logic with no Android or UI dependencies.
 *
 * Returns `true` when [now] is between `(windowStart - 30 min)` and `windowEnd` (inclusive):
 * - [DoseSlot.MORNING] (সকাল): 06:00–11:00 -> enabled from 05:30 to 11:00
 * - [DoseSlot.NOON] (দুপুর): 12:00–15:00 -> enabled from 11:30 to 15:00
 * - [DoseSlot.NIGHT] (রাত): 18:00–23:00 -> enabled from 17:30 to 23:00
 * - [DoseSlot.CUSTOM] (অন্যান্য): uses [customStartTime] as window start up to end of day
 */
fun isSlotEnabled(
    now: LocalTime,
    slot: DoseSlot,
    customStartTime: LocalTime? = null
): Boolean {
    val window = slotWindowTimes(slot, customStartTime) ?: return true

    val (windowStart, windowEnd) = window
    val referenceDate = LocalDate.of(2026, 1, 1)
    val startDateTime = LocalDateTime.of(referenceDate, windowStart).minusMinutes(SLOT_ENABLE_LEAD_MINUTES)
    val endDateTime = LocalDateTime.of(referenceDate, windowEnd)
    val nowDateTime = LocalDateTime.of(referenceDate, now)

    return !nowDateTime.isBefore(startDateTime) && !nowDateTime.isAfter(endDateTime)
}
