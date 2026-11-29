package com.mediciplanner.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "slot_reminder_states",
    indices = [Index(value = ["patientId", "date", "slot"], unique = true)]
)
data class SlotReminderState(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val patientId: Long? = null,
    val date: String,
    val slot: DoseSlot,   // reuse existing DoseSlot enum from DoseScheduleEntity.kt
    val repeatCount: Int = 0,
    val nextRepeatAt: Long? = null,
    val lastNotifiedAt: Long? = null
)
