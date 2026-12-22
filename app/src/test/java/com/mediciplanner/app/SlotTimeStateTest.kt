package com.mediciplanner.app

import com.mediciplanner.app.core.util.SlotTimeState
import com.mediciplanner.app.core.util.slotTimeState
import com.mediciplanner.app.data.local.entity.DoseSlot
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

class SlotTimeStateTest {
    @Test
    fun morning_beforeEnable_isNotYet() =
        assertEquals(SlotTimeState.NOT_YET, slotTimeState(LocalTime.of(5, 29), DoseSlot.MORNING))

    @Test
    fun morning_atEnableAndEndOfWindow_isActive() {
        assertEquals(SlotTimeState.ACTIVE, slotTimeState(LocalTime.of(5, 30), DoseSlot.MORNING))
        assertEquals(SlotTimeState.ACTIVE, slotTimeState(LocalTime.of(11, 0), DoseSlot.MORNING))
    }

    @Test
    fun morning_afterWindow_isPast_notNotYet() {
        assertEquals(SlotTimeState.PAST, slotTimeState(LocalTime.of(11, 1), DoseSlot.MORNING))
        assertEquals(SlotTimeState.PAST, slotTimeState(LocalTime.of(12, 37), DoseSlot.MORNING))
    }

    @Test
    fun night_justAfterMidnight_isPastForNightButNotYetForMorning() {
        assertEquals(SlotTimeState.NOT_YET, slotTimeState(LocalTime.of(0, 37), DoseSlot.NIGHT))
        assertEquals(SlotTimeState.NOT_YET, slotTimeState(LocalTime.of(0, 37), DoseSlot.MORNING))
    }

    @Test
    fun custom_usesScheduledTimeWindow() {
        val start = LocalTime.of(9, 0)
        assertEquals(SlotTimeState.NOT_YET, slotTimeState(LocalTime.of(8, 0), DoseSlot.CUSTOM, start))
        assertEquals(SlotTimeState.ACTIVE, slotTimeState(LocalTime.of(10, 0), DoseSlot.CUSTOM, start))
        assertEquals(SlotTimeState.PAST, slotTimeState(LocalTime.of(11, 1), DoseSlot.CUSTOM, start))
    }
}
