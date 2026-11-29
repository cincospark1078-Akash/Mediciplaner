package com.mediciplanner.app.notification

import java.time.LocalDateTime

sealed class SlotRepeatDecision {
    data class RepeatAt(val time: LocalDateTime) : SlotRepeatDecision()
    object StopRepeating : SlotRepeatDecision()
}

fun decideNextRepeat(
    pendingCount: Int,
    now: LocalDateTime,
    boundaryTime: LocalDateTime?,   // null if no later slot exists today (e.g. after NIGHT)
    repeatIntervalMinutes: Long = 30L
): SlotRepeatDecision {
    if (pendingCount <= 0) return SlotRepeatDecision.StopRepeating
    val candidate = now.plusMinutes(repeatIntervalMinutes)
    return if (boundaryTime != null && !candidate.isBefore(boundaryTime)) {
        SlotRepeatDecision.StopRepeating
    } else {
        SlotRepeatDecision.RepeatAt(candidate)
    }
}
