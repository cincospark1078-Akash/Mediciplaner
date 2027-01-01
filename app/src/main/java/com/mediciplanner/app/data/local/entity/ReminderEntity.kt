package com.mediciplanner.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.mediciplanner.app.data.util.ReminderIdGenerator

enum class ReminderStatus {
    PENDING,
    TAKEN,
    MISSED
}

enum class MissReason {
    UNAVAILABLE,       // ওষুধ নেই
    FORGOTTEN,         // ভুলে গিয়েছিলাম (involuntary)
    INTENTIONAL_SKIP   // ইচ্ছাকৃতভাবে নিইনি (voluntary)
}

@Entity(
    tableName = "reminders",
    foreignKeys = [
        ForeignKey(
            entity = DoseScheduleEntity::class,
            parentColumns = ["id"],
            childColumns = ["doseScheduleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["doseScheduleId"]),
        Index(value = ["scheduledAt"])
    ]
)
data class ReminderEntity(
    @PrimaryKey
    val id: String,
    val doseScheduleId: String,
    val scheduledAt: String,
    val status: ReminderStatus = ReminderStatus.PENDING,
    val takenAt: String? = null,
    val patientId: Long? = null,   // nullable for now — existing rows will have null
    val missReason: MissReason? = null,
    // Units actually removed from stock when this dose was taken. Null for doses taken before v24.
    val stockDecremented: Int? = null
) {
    companion object {
        /**
         * Helper to construct a ReminderEntity with a deterministic ID.
         */
        fun createDeterministic(
            doseScheduleId: String,
            scheduledDate: String,
            scheduledAt: String,
            status: ReminderStatus = ReminderStatus.PENDING,
            takenAt: String? = null,
            patientId: Long? = null
        ): ReminderEntity {
            val id = ReminderIdGenerator.generate(doseScheduleId, scheduledDate)
            return ReminderEntity(
                id = id,
                doseScheduleId = doseScheduleId,
                scheduledAt = scheduledAt,
                status = status,
                takenAt = takenAt,
                patientId = patientId
            )
        }
    }
}
