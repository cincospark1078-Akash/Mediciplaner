package com.mediciplanner.app.notification

import com.mediciplanner.app.core.util.slotWindowTimes
import com.mediciplanner.app.data.local.entity.DoseSlot
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

sealed class SlotRepeatDecision {
    data class RepeatAt(val time: LocalDateTime) : SlotRepeatDecision()
    object StopRepeating : SlotRepeatDecision()
}

fun decideNextRepeat(
    pendingCount: Int,
    now: LocalDateTime,
    boundaryTime: LocalDateTime?,   // window end (null if unbounded)
    repeatIntervalMinutes: Long = 30L,
    windowStart: LocalDateTime? = null
): SlotRepeatDecision {
    if (pendingCount <= 0) return SlotRepeatDecision.StopRepeating
    if (boundaryTime != null && !now.isBefore(boundaryTime)) {
        return SlotRepeatDecision.StopRepeating
    }
    if (windowStart != null && now.isBefore(windowStart)) {
        return if (boundaryTime != null && !windowStart.isBefore(boundaryTime)) {
            SlotRepeatDecision.StopRepeating
        } else {
            SlotRepeatDecision.RepeatAt(windowStart)
        }
    }
    val candidate = now.plusMinutes(repeatIntervalMinutes)
    return if (boundaryTime != null && !candidate.isBefore(boundaryTime)) {
        SlotRepeatDecision.StopRepeating
    } else {
        SlotRepeatDecision.RepeatAt(candidate)
    }
}

fun decideSlotGroupAlarm(
    slot: DoseSlot,
    date: LocalDate,
    pendingCount: Int,
    now: LocalDateTime,
    customStartTime: LocalTime? = null,
    repeatIntervalMinutes: Long = 30L
): SlotRepeatDecision {
    if (pendingCount <= 0) return SlotRepeatDecision.StopRepeating
    val window = slotWindowTimes(slot, customStartTime)
    val windowStart = window?.first?.let { LocalDateTime.of(date, it) }
    val windowEnd = window?.second?.let { LocalDateTime.of(date, it) }
    return decideNextRepeat(
        pendingCount = pendingCount,
        now = now,
        boundaryTime = windowEnd,
        repeatIntervalMinutes = repeatIntervalMinutes,
        windowStart = windowStart
    )
}
