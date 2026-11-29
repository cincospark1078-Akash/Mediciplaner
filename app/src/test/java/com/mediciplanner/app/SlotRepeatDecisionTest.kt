package com.mediciplanner.app

import com.mediciplanner.app.notification.SlotRepeatDecision
import com.mediciplanner.app.notification.decideNextRepeat
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class SlotRepeatDecisionTest {

    private val now: LocalDateTime = LocalDateTime.of(2026, 11, 29, 8, 0, 0)

    @Test
    fun pendingCountZero_alwaysReturnsStopRepeating() {
        assertEquals(
            SlotRepeatDecision.StopRepeating,
            decideNextRepeat(pendingCount = 0, now = now, boundaryTime = null)
        )
        assertEquals(
            SlotRepeatDecision.StopRepeating,
            decideNextRepeat(pendingCount = 0, now = now, boundaryTime = now.plusHours(3))
        )
    }

    @Test
    fun pendingCountPositiveAndNullBoundary_returnsRepeatAtPlus30Min() {
        assertEquals(
            SlotRepeatDecision.RepeatAt(now.plusMinutes(30)),
            decideNextRepeat(pendingCount = 2, now = now, boundaryTime = null)
        )
    }

    @Test
    fun pendingCountPositiveAndFarBoundary_returnsRepeatAtPlus30Min() {
        assertEquals(
            SlotRepeatDecision.RepeatAt(now.plusMinutes(30)),
            decideNextRepeat(pendingCount = 2, now = now, boundaryTime = now.plusHours(3))
        )
    }

    @Test
    fun pendingCountPositiveAndNearBoundary_returnsStopRepeating() {
        assertEquals(
            SlotRepeatDecision.StopRepeating,
            decideNextRepeat(pendingCount = 2, now = now, boundaryTime = now.plusMinutes(10))
        )
    }
}
