package com.mediciplanner.app

import com.mediciplanner.app.core.util.isSlotEnabled
import com.mediciplanner.app.core.util.slotWindowTimes
import com.mediciplanner.app.data.local.entity.DoseSlot
import org.junit.Assert.assertEquals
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
    fun otherCustomSlot_usesBoundedTwoHourWindow() {
        val customTime = LocalTime.of(14, 0)
        assertEquals(customTime to LocalTime.of(16, 0), slotWindowTimes(DoseSlot.CUSTOM, customTime))

        // 31 minutes before 14:00 -> disabled
        assertFalse(isSlotEnabled(LocalTime.of(13, 29), DoseSlot.CUSTOM, customTime))
        // Exactly 30 minutes before 14:00 -> enabled
        assertTrue(isSlotEnabled(LocalTime.of(13, 30), DoseSlot.CUSTOM, customTime))
        // At user-set window start -> enabled
        assertTrue(isSlotEnabled(LocalTime.of(14, 0), DoseSlot.CUSTOM, customTime))
        // 1 minute before window end (14:00 + 2h - 1m = 15:59) -> enabled
        assertTrue(isSlotEnabled(LocalTime.of(15, 59), DoseSlot.CUSTOM, customTime))
        // Exactly at window end (14:00 + 2h = 16:00) -> enabled
        assertTrue(isSlotEnabled(LocalTime.of(16, 0), DoseSlot.CUSTOM, customTime))
        // 1 minute after window end (14:00 + 2h + 1m = 16:01) -> disabled
        assertFalse(isSlotEnabled(LocalTime.of(16, 1), DoseSlot.CUSTOM, customTime))
        // Later in the day -> disabled
        assertFalse(isSlotEnabled(LocalTime.of(23, 59), DoseSlot.CUSTOM, customTime))
    }

    @Test
    fun otherCustomSlot_at2300_capsWindowEndAtMidnightInsteadOfWrapping() {
        val customTime = LocalTime.of(23, 0)
        assertEquals(customTime to LocalTime.MAX, slotWindowTimes(DoseSlot.CUSTOM, customTime))

        // Enabled from 22:30 up to 23:59:59.999999999
        assertFalse(isSlotEnabled(LocalTime.of(22, 29), DoseSlot.CUSTOM, customTime))
        assertTrue(isSlotEnabled(LocalTime.of(22, 30), DoseSlot.CUSTOM, customTime))
        assertTrue(isSlotEnabled(LocalTime.of(23, 0), DoseSlot.CUSTOM, customTime))
        assertTrue(isSlotEnabled(LocalTime.of(23, 59), DoseSlot.CUSTOM, customTime))
        assertTrue(isSlotEnabled(LocalTime.MAX, DoseSlot.CUSTOM, customTime))

        // Must not wrap to 01:00 the next day
        assertFalse(isSlotEnabled(LocalTime.of(0, 0), DoseSlot.CUSTOM, customTime))
        assertFalse(isSlotEnabled(LocalTime.of(0, 30), DoseSlot.CUSTOM, customTime))
        assertFalse(isSlotEnabled(LocalTime.of(1, 0), DoseSlot.CUSTOM, customTime))
    }

    @Test
    fun otherCustomSlot_at2200_capsWindowEndAtMidnightInsteadOf0000() {
        val customTime = LocalTime.of(22, 0)
        assertEquals(customTime to LocalTime.MAX, slotWindowTimes(DoseSlot.CUSTOM, customTime))
        assertTrue(isSlotEnabled(LocalTime.of(23, 59), DoseSlot.CUSTOM, customTime))
        assertFalse(isSlotEnabled(LocalTime.of(0, 0), DoseSlot.CUSTOM, customTime))
    }
}
