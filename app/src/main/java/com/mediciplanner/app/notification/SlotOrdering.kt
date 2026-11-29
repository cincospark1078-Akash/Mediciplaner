package com.mediciplanner.app.notification

import com.mediciplanner.app.data.local.entity.DoseSlot

fun nextSlotsAfter(slot: DoseSlot): List<DoseSlot> {
    val order = listOf(DoseSlot.MORNING, DoseSlot.NOON, DoseSlot.AFTERNOON, DoseSlot.EVENING, DoseSlot.NIGHT)
    val idx = order.indexOf(slot)
    return if (idx == -1 || idx == order.lastIndex) emptyList() else order.subList(idx + 1, order.size)
    // DoseSlot.CUSTOM intentionally excluded — returns emptyList() for CUSTOM and for NIGHT (last slot of day)
}
