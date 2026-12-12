package com.mediciplanner.app.data.repository

import com.mediciplanner.app.data.local.dao.ReminderDao
import com.mediciplanner.app.data.local.entity.MissReason
import com.mediciplanner.app.data.local.entity.ReminderEntity
import com.mediciplanner.app.data.local.entity.ReminderStatus
import com.mediciplanner.app.data.util.ReminderIdGenerator
import kotlinx.coroutines.flow.Flow

class ReminderRepository(
    private val reminderDao: ReminderDao
) {

    val allReminders: Flow<List<ReminderEntity>> = reminderDao.getAllReminders()

    suspend fun getReminderById(id: String): ReminderEntity? {
        return reminderDao.getReminderById(id)
    }

    fun getRemindersForDate(datePrefix: String): Flow<List<ReminderEntity>> {
        return reminderDao.getRemindersForDate(datePrefix)
    }

    fun getRemindersByDoseScheduleId(doseScheduleId: String): Flow<List<ReminderEntity>> {
        return reminderDao.getRemindersByDoseScheduleId(doseScheduleId)
    }

    suspend fun insertReminder(reminder: ReminderEntity) {
        reminderDao.insertReminder(reminder)
    }

    suspend fun insertReminders(reminders: List<ReminderEntity>) {
        reminderDao.insertReminders(reminders)
    }

    suspend fun getExistingReminderIds(ids: List<String>): Set<String> {
        if (ids.isEmpty()) return emptySet()
        val existingIds = mutableSetOf<String>()
        ids.distinct().chunked(500).forEach { chunk ->
            existingIds.addAll(reminderDao.getExistingReminderIds(chunk))
        }
        return existingIds
    }

    /**
     * Checks for existing deterministic reminder IDs first and inserts only genuinely new rows
     * using IGNORE conflict strategy so existing TAKEN/MISSED statuses are never overwritten.
     * Returns only the newly inserted reminders.
     */
    suspend fun insertNewRemindersIfAbsent(reminders: List<ReminderEntity>): List<ReminderEntity> {
        if (reminders.isEmpty()) return emptyList()
        val distinctReminders = reminders.distinctBy { it.id }
        val existingIds = getExistingReminderIds(distinctReminders.map { it.id })
        val newReminders = distinctReminders.filterNot { it.id in existingIds }
        if (newReminders.isEmpty()) return emptyList()

        val rowIds = reminderDao.insertRemindersIgnore(newReminders)
        return newReminders.filterIndexed { index, _ ->
            rowIds.getOrNull(index)?.let { it != -1L } ?: true
        }
    }

    /**
     * Creates and saves a reminder with a deterministic ID.
     */
    suspend fun createDeterministicReminder(
        doseScheduleId: String,
        scheduledDate: String,
        scheduledAt: String,
        status: ReminderStatus = ReminderStatus.PENDING,
        patientId: Long? = null
    ): ReminderEntity {
        val reminderId = ReminderIdGenerator.generate(doseScheduleId, scheduledDate)
        val reminder = ReminderEntity(
            id = reminderId,
            doseScheduleId = doseScheduleId,
            scheduledAt = scheduledAt,
            status = status,
            takenAt = null,
            patientId = patientId
        )
        reminderDao.insertReminder(reminder)
        return reminder
    }

    suspend fun updateReminderStatus(id: String, status: ReminderStatus, takenAt: String? = null) {
        reminderDao.updateReminderStatus(id, status, takenAt)
    }

    suspend fun markAsTaken(id: String, takenAt: String) {
        reminderDao.updateReminderStatus(id, ReminderStatus.TAKEN, takenAt)
    }

    suspend fun markAsMissed(id: String) {
        reminderDao.updateReminderStatus(id, ReminderStatus.MISSED, null)
    }

    suspend fun markAsMissed(id: String, reason: MissReason) {
        reminderDao.updateReminderStatusWithMissReason(id, ReminderStatus.MISSED, reason)
    }

    suspend fun deleteReminder(reminder: ReminderEntity) {
        reminderDao.deleteReminder(reminder)
    }

    suspend fun deleteReminderById(id: String) {
        reminderDao.deleteReminderById(id)
    }

    suspend fun getAllPendingReminders(): List<ReminderEntity> {
        return reminderDao.getAllPendingReminders()
    }

    suspend fun getFuturePendingReminderIdsByParentId(parentId: String, now: String): List<String> {
        return reminderDao.getFuturePendingReminderIdsByParentId(parentId, now)
    }

    suspend fun getPendingReminderIdsByPrescriptionId(prescriptionId: String): List<String> {
        return reminderDao.getPendingReminderIdsByPrescriptionId(prescriptionId)
    }

    suspend fun getPendingReminderIdsByMedicineId(medicineId: String): List<String> {
        return reminderDao.getPendingReminderIdsByMedicineId(medicineId)
    }

    suspend fun deleteRemindersByIds(ids: List<String>) {
        if (ids.isEmpty()) return
        ids.chunked(500).forEach { chunk ->
            reminderDao.deleteRemindersByIds(chunk)
        }
    }
}
