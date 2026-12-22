package com.mediciplanner.app.core.util

import com.mediciplanner.app.data.local.entity.DoseSlot
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

private const val SLOT_ENABLE_LEAD_MINUTES = 30L
private const val CUSTOM_WINDOW_DURATION_HOURS = 2L

fun slotWindowTimes(
    slot: DoseSlot,
    customStartTime: LocalTime? = null
): Pair<LocalTime, LocalTime>? = when (slot) {
    DoseSlot.MORNING -> LocalTime.of(6, 0) to LocalTime.of(11, 0)
    DoseSlot.NOON -> LocalTime.of(12, 0) to LocalTime.of(15, 0)
    DoseSlot.NIGHT -> LocalTime.of(18, 0) to LocalTime.of(23, 0)
    DoseSlot.CUSTOM -> customStartTime?.let { start ->
        val referenceDate = LocalDate.of(2026, 1, 1)
        val candidateEnd = LocalDateTime.of(referenceDate, start).plusHours(CUSTOM_WINDOW_DURATION_HOURS)
        val boundedEnd = if (candidateEnd.toLocalDate().isAfter(referenceDate)) {
            LocalTime.MAX
        } else {
            candidateEnd.toLocalTime()
        }
        start to boundedEnd
    }
}

/**
 * Pure slot enable logic with no Android or UI dependencies.
 *
 * Returns `true` when [now] is between `(windowStart - 30 min)` and `windowEnd` (inclusive):
 * - [DoseSlot.MORNING] (সকাল): 06:00–11:00 -> enabled from 05:30 to 11:00
 * - [DoseSlot.NOON] (দুপুর): 12:00–15:00 -> enabled from 11:30 to 15:00
 * - [DoseSlot.NIGHT] (রাত): 18:00–23:00 -> enabled from 17:30 to 23:00
 * - [DoseSlot.CUSTOM] (অন্যান্য): uses [customStartTime] to `[customStartTime + 2h]` (capped at end of day)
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

/** Where [now] sits relative to a slot's enable window. */
enum class SlotTimeState { NOT_YET, ACTIVE, PAST }

/**
 * Same window as [isSlotEnabled], but distinguishes "not started yet" from "window already over",
 * so the UI does not tell the user "time has not come" for a slot that has already passed.
 */
fun slotTimeState(
    now: LocalTime,
    slot: DoseSlot,
    customStartTime: LocalTime? = null
): SlotTimeState {
    if (isSlotEnabled(now, slot, customStartTime)) return SlotTimeState.ACTIVE
    val (windowStart, windowEnd) = slotWindowTimes(slot, customStartTime) ?: return SlotTimeState.ACTIVE
    val referenceDate = LocalDate.of(2026, 1, 1)
    val nowDateTime = LocalDateTime.of(referenceDate, now)
    val startDateTime = LocalDateTime.of(referenceDate, windowStart).minusMinutes(SLOT_ENABLE_LEAD_MINUTES)
    val endDateTime = LocalDateTime.of(referenceDate, windowEnd)
    return when {
        nowDateTime.isBefore(startDateTime) -> SlotTimeState.NOT_YET
        nowDateTime.isAfter(endDateTime) -> SlotTimeState.PAST
        else -> SlotTimeState.ACTIVE
    }
}
