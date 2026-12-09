package com.mediciplanner.app

import com.mediciplanner.app.core.util.isSlotEnabled
import com.mediciplanner.app.data.local.entity.DoseSlot
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class SlotEnableLogicTest {

    @Test
    fun morningSlot_isDisabledAt0529() {
        assertFalse(isSlotEnabled(LocalTime.of(5, 29), DoseSlot.MORNING))
    }

    @Test
    fun morningSlot_isEnabledAt0530() {
        assertTrue(isSlotEnabled(LocalTime.of(5, 30), DoseSlot.MORNING))
    }

    @Test
    fun morningSlot_isEnabledAtWindowStart_0600() {
        assertTrue(isSlotEnabled(LocalTime.of(6, 0), DoseSlot.MORNING))
    }

    @Test
    fun morningSlot_isEnabledAtWindowEnd_1100_andDisabledAfter() {
        assertTrue(isSlotEnabled(LocalTime.of(11, 0), DoseSlot.MORNING))
        assertFalse(isSlotEnabled(LocalTime.of(11, 1), DoseSlot.MORNING))
    }

    @Test
    fun noonSlot_respectsWindowStartMinus30AndWindowEnd() {
        assertFalse(isSlotEnabled(LocalTime.of(11, 29), DoseSlot.NOON))
        assertTrue(isSlotEnabled(LocalTime.of(11, 30), DoseSlot.NOON))
        assertTrue(isSlotEnabled(LocalTime.of(12, 0), DoseSlot.NOON))
        assertTrue(isSlotEnabled(LocalTime.of(15, 0), DoseSlot.NOON))
        assertFalse(isSlotEnabled(LocalTime.of(15, 1), DoseSlot.NOON))
    }

    @Test
    fun nightSlot_respectsWindowStartMinus30AndWindowEnd() {
        assertFalse(isSlotEnabled(LocalTime.of(17, 29), DoseSlot.NIGHT))
        assertTrue(isSlotEnabled(LocalTime.of(17, 30), DoseSlot.NIGHT))
        assertTrue(isSlotEnabled(LocalTime.of(18, 0), DoseSlot.NIGHT))
        assertTrue(isSlotEnabled(LocalTime.of(23, 0), DoseSlot.NIGHT))
        assertFalse(isSlotEnabled(LocalTime.of(23, 1), DoseSlot.NIGHT))
    }

    @Test
    fun fixedWindowSlots_ignoreLegacyScheduleTime() {
        // Even if a stored MORNING schedule has "08:00", MORNING still follows 06:00–11:00
        assertFalse(isSlotEnabled(LocalTime.of(5, 29), DoseSlot.MORNING, LocalTime.of(8, 0)))
        assertTrue(isSlotEnabled(LocalTime.of(5, 30), DoseSlot.MORNING, LocalTime.of(8, 0)))
        assertTrue(isSlotEnabled(LocalTime.of(11, 0), DoseSlot.MORNING, LocalTime.of(8, 0)))
        assertFalse(isSlotEnabled(LocalTime.of(11, 1), DoseSlot.MORNING, LocalTime.of(8, 0)))
    }

    @Test
    fun otherCustomSlot_usesUserSetTimeAsWindowStart() {
        val customTime = LocalTime.of(14, 0)

        // 31 minutes before 14:00 -> disabled
        assertFalse(isSlotEnabled(LocalTime.of(13, 29), DoseSlot.CUSTOM, customTime))
        // Exactly 30 minutes before 14:00 -> enabled
        assertTrue(isSlotEnabled(LocalTime.of(13, 30), DoseSlot.CUSTOM, customTime))
        // At user-set window start -> enabled
        assertTrue(isSlotEnabled(LocalTime.of(14, 0), DoseSlot.CUSTOM, customTime))
        // Later in the day -> enabled
        assertTrue(isSlotEnabled(LocalTime.of(23, 59), DoseSlot.CUSTOM, customTime))
    }
}
