package com.mediciplanner.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.MissReason
import com.mediciplanner.app.data.local.entity.ReminderEntity
import com.mediciplanner.app.data.local.entity.ReminderStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface ReminderDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReminder(reminder: ReminderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReminders(reminders: List<ReminderEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRemindersIgnore(reminders: List<ReminderEntity>): List<Long>

    @Query("SELECT id FROM reminders WHERE id IN (:ids)")
    suspend fun getExistingReminderIds(ids: List<String>): List<String>

    @Update
    suspend fun updateReminder(reminder: ReminderEntity)

    @Delete
    suspend fun deleteReminder(reminder: ReminderEntity)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteReminderById(id: String)

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun getReminderById(id: String): ReminderEntity?

    @Query("SELECT * FROM reminders ORDER BY scheduledAt ASC")
    fun getAllReminders(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE doseScheduleId = :doseScheduleId ORDER BY scheduledAt ASC")
    fun getRemindersByDoseScheduleId(doseScheduleId: String): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE scheduledAt LIKE :datePrefix || '%' ORDER BY scheduledAt ASC")
    fun getRemindersForDate(datePrefix: String): Flow<List<ReminderEntity>>

    @Query("UPDATE reminders SET status = :status, takenAt = :takenAt WHERE id = :id")
    suspend fun updateReminderStatus(id: String, status: ReminderStatus, takenAt: String?)

    @Query("UPDATE reminders SET status = :status, missReason = :reason, takenAt = NULL WHERE id = :id")
    suspend fun updateReminderStatusWithMissReason(id: String, status: ReminderStatus, reason: MissReason)

    @Query("SELECT * FROM reminders WHERE status = 'PENDING'")
    suspend fun getAllPendingReminders(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE status = 'PENDING' AND patientId = :patientId")
    suspend fun getPendingRemindersByPatientId(patientId: Long): List<ReminderEntity>

    @Query("""
        SELECT r.id
        FROM reminders r
        INNER JOIN dose_schedules ds ON r.doseScheduleId = ds.id
        INNER JOIN medicines m ON ds.medicineId = m.id
        INNER JOIN prescriptions p ON m.prescriptionId = p.id
        WHERE p.parentId = :parentId
          AND r.status = 'PENDING'
          AND r.scheduledAt > :now
    """)
    suspend fun getFuturePendingReminderIdsByParentId(parentId: String, now: String): List<String>

    @Query("""
        SELECT r.id
        FROM reminders r
        INNER JOIN dose_schedules ds ON r.doseScheduleId = ds.id
        INNER JOIN medicines m ON ds.medicineId = m.id
        INNER JOIN prescriptions p ON m.prescriptionId = p.id
        WHERE p.id = :prescriptionId
          AND r.status = 'PENDING'
    """)
    suspend fun getPendingReminderIdsByPrescriptionId(prescriptionId: String): List<String>

    @Query("""
        SELECT r.id
        FROM reminders r
        INNER JOIN dose_schedules ds ON r.doseScheduleId = ds.id
        INNER JOIN medicines m ON ds.medicineId = m.id
        INNER JOIN prescriptions p ON m.prescriptionId = p.id
        WHERE m.id = :medicineId
          AND r.status = 'PENDING'
    """)
    suspend fun getPendingReminderIdsByMedicineId(medicineId: String): List<String>

    @Query("DELETE FROM reminders WHERE id IN (:ids)")
    suspend fun deleteRemindersByIds(ids: List<String>)

    @Query("""
        SELECT COUNT(*) FROM reminders
        INNER JOIN dose_schedules ON reminders.doseScheduleId = dose_schedules.id
        WHERE reminders.patientId IS :patientId
        AND substr(reminders.scheduledAt, 1, 10) = :date
        AND dose_schedules.slot = :slot
        AND reminders.status = 'PENDING'
    """)
    suspend fun countPendingInSlot(patientId: Long?, date: String, slot: DoseSlot): Int

    @Query("""
        SELECT reminders.scheduledAt FROM reminders
        INNER JOIN dose_schedules ON reminders.doseScheduleId = dose_schedules.id
        WHERE reminders.patientId IS :patientId
        AND substr(reminders.scheduledAt, 1, 10) = :date
        AND dose_schedules.slot IN (:candidateSlots)
        ORDER BY reminders.scheduledAt ASC
        LIMIT 1
    """)
    suspend fun earliestScheduledAtForSlots(patientId: Long?, date: String, candidateSlots: List<DoseSlot>): String?

    @Query("""
        SELECT reminders.id FROM reminders
        INNER JOIN dose_schedules ON reminders.doseScheduleId = dose_schedules.id
        WHERE reminders.patientId IS :patientId
        AND substr(reminders.scheduledAt, 1, 10) = :date
        AND dose_schedules.slot = :slot
        AND reminders.status = 'PENDING'
    """)
    suspend fun getPendingReminderIdsInSlot(patientId: Long?, date: String, slot: DoseSlot): List<String>

    @Query("""
        SELECT reminders.scheduledAt FROM reminders
        INNER JOIN dose_schedules ON reminders.doseScheduleId = dose_schedules.id
        WHERE reminders.patientId IS :patientId
        AND substr(reminders.scheduledAt, 1, 10) = :date
        AND dose_schedules.slot = :slot
        AND reminders.status = 'PENDING'
        ORDER BY reminders.scheduledAt ASC
        LIMIT 1
    """)
    suspend fun earliestPendingScheduledAtInSlot(patientId: Long?, date: String, slot: DoseSlot): String?

    @Query(
        """
        SELECT patientId AS patientId,
               SUM(CASE WHEN status = 'PENDING' THEN 1 ELSE 0 END) AS pending,
               SUM(CASE WHEN status = 'MISSED' THEN 1 ELSE 0 END) AS missed,
               SUM(CASE WHEN status = 'TAKEN' THEN 1 ELSE 0 END) AS taken
        FROM reminders
        WHERE substr(scheduledAt, 1, 10) = :date
        GROUP BY patientId
        """
    )
    fun getDayCountsByPatient(date: String): Flow<List<PatientDayCounts>>
}

/** One patient's dose counts for a single day (used by the patient switcher). */
data class PatientDayCounts(
    val patientId: Long?,
    val pending: Int,
    val missed: Int,
    val taken: Int
)
