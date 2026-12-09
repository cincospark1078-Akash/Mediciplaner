package com.mediciplanner.app

import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.notification.SlotRepeatDecision
import com.mediciplanner.app.notification.decideNextRepeat
import com.mediciplanner.app.notification.decideSlotGroupAlarm
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class SlotRepeatDecisionTest {

    private val date: LocalDate = LocalDate.of(2026, 11, 29)
    private val now: LocalDateTime = LocalDateTime.of(date, LocalTime.of(8, 0))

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
        assertEquals(
            SlotRepeatDecision.StopRepeating,
            decideSlotGroupAlarm(
                slot = DoseSlot.MORNING,
                date = date,
                pendingCount = 0,
                now = LocalDateTime.of(date, LocalTime.of(7, 0))
            )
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

    @Test
    fun firstAlarmTimePerSlot_firesAtFixedWindowStartOrCustomUserTime() {
        assertEquals(
            SlotRepeatDecision.RepeatAt(LocalDateTime.of(date, LocalTime.of(6, 0))),
            decideSlotGroupAlarm(
                slot = DoseSlot.MORNING,
                date = date,
                pendingCount = 1,
                now = LocalDateTime.of(date, LocalTime.of(5, 0))
            )
        )
        assertEquals(
            SlotRepeatDecision.RepeatAt(LocalDateTime.of(date, LocalTime.of(12, 0))),
            decideSlotGroupAlarm(
                slot = DoseSlot.NOON,
                date = date,
                pendingCount = 1,
                now = LocalDateTime.of(date, LocalTime.of(10, 0))
            )
        )
        assertEquals(
            SlotRepeatDecision.RepeatAt(LocalDateTime.of(date, LocalTime.of(18, 0))),
            decideSlotGroupAlarm(
                slot = DoseSlot.NIGHT,
                date = date,
                pendingCount = 1,
                now = LocalDateTime.of(date, LocalTime.of(16, 0))
            )
        )
        assertEquals(
            SlotRepeatDecision.RepeatAt(LocalDateTime.of(date, LocalTime.of(14, 30))),
            decideSlotGroupAlarm(
                slot = DoseSlot.CUSTOM,
                date = date,
                pendingCount = 1,
                now = LocalDateTime.of(date, LocalTime.of(10, 0)),
                customStartTime = LocalTime.of(14, 30)
            )
        )
    }

    @Test
    fun insideWindow_repeatsEvery30Minutes_andStopsAtWindowEnd() {
        // Morning (06:00 - 11:00)
        assertEquals(
            SlotRepeatDecision.RepeatAt(LocalDateTime.of(date, LocalTime.of(6, 30))),
            decideSlotGroupAlarm(
                slot = DoseSlot.MORNING,
                date = date,
                pendingCount = 2,
                now = LocalDateTime.of(date, LocalTime.of(6, 0))
            )
        )
        assertEquals(
            SlotRepeatDecision.StopRepeating,
            decideSlotGroupAlarm(
                slot = DoseSlot.MORNING,
                date = date,
                pendingCount = 2,
                now = LocalDateTime.of(date, LocalTime.of(10, 45))
            )
        )
        assertEquals(
            SlotRepeatDecision.StopRepeating,
            decideSlotGroupAlarm(
                slot = DoseSlot.MORNING,
                date = date,
                pendingCount = 2,
                now = LocalDateTime.of(date, LocalTime.of(11, 0))
            )
        )

        // Noon (12:00 - 15:00)
        assertEquals(
            SlotRepeatDecision.StopRepeating,
            decideSlotGroupAlarm(
                slot = DoseSlot.NOON,
                date = date,
                pendingCount = 1,
                now = LocalDateTime.of(date, LocalTime.of(14, 40))
            )
        )
        assertEquals(
            SlotRepeatDecision.StopRepeating,
            decideSlotGroupAlarm(
                slot = DoseSlot.NOON,
                date = date,
                pendingCount = 1,
                now = LocalDateTime.of(date, LocalTime.of(15, 0))
            )
        )

        // Night (18:00 - 23:00)
        assertEquals(
            SlotRepeatDecision.StopRepeating,
            decideSlotGroupAlarm(
                slot = DoseSlot.NIGHT,
                date = date,
                pendingCount = 1,
                now = LocalDateTime.of(date, LocalTime.of(22, 45))
            )
        )
        assertEquals(
            SlotRepeatDecision.StopRepeating,
            decideSlotGroupAlarm(
                slot = DoseSlot.NIGHT,
                date = date,
                pendingCount = 1,
                now = LocalDateTime.of(date, LocalTime.of(23, 0))
            )
        )
    }
}
