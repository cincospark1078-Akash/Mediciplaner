package com.mediciplanner.app.data.repository

import android.content.Context
import com.mediciplanner.app.R
import com.mediciplanner.app.core.util.AppLanguage
import com.mediciplanner.app.data.local.dao.FollowUpDao
import com.mediciplanner.app.data.local.dao.PatientDao
import com.mediciplanner.app.data.local.dao.PatientDayCounts
import com.mediciplanner.app.data.local.dao.PrescriptionDao
import com.mediciplanner.app.data.local.dao.ReminderDao
import com.mediciplanner.app.data.local.dao.SlotReminderStateDao
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.PatientEntity
import com.mediciplanner.app.notification.ReminderScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.format.DateTimeFormatter

sealed interface AddPatientResult {
    data class Success(val id: Long) : AddPatientResult
    object Blank : AddPatientResult
    object TooLong : AddPatientResult
    object Duplicate : AddPatientResult
    object NotFound : AddPatientResult
}

sealed interface RestorePatientResult {
    object Success : RestorePatientResult
    object DuplicateName : RestorePatientResult
    object NotFound : RestorePatientResult
}

sealed interface ArchivePatientResult {
    object Success : ArchivePatientResult
    object IsActivePatient : ArchivePatientResult
    object LastRemainingPatient : ArchivePatientResult
    object NotFound : ArchivePatientResult
}

class PatientRepository(
    private val patientDao: PatientDao,
    private val reminderDao: ReminderDao? = null,
    private val followUpDao: FollowUpDao? = null,
    private val slotReminderStateDao: SlotReminderStateDao? = null,
    private val reminderScheduler: ReminderScheduler? = null,
    private val prescriptionDao: PrescriptionDao? = null,
    private val appContext: Context? = null
) {
    companion object {
        const val MAX_NAME_LENGTH = 30
    }

    val allPatients: Flow<List<PatientEntity>> = patientDao.getAllPatients()

    /** Profiles that were "removed" (archived). Their data is kept and they can be restored. */
    val archivedPatients: Flow<List<PatientEntity>> = patientDao.getArchivedPatients()

    /** Today's pending/missed/taken dose counts per patient, keyed by patientId. */
    fun dayCountsByPatient(date: String): Flow<Map<Long?, PatientDayCounts>> =
        reminderDao?.getDayCountsByPatient(date)
            ?.map { rows -> rows.associateBy { it.patientId } }
            ?: flowOf(emptyMap())

    /**
     * Brings an archived profile back. A profile cannot be restored while another active profile has
     * the same name (names are unique among active profiles). Alarms that were cancelled on archive
     * are scheduled again.
     */
    suspend fun restorePatient(id: Long): RestorePatientResult {
        val archived = patientDao.getArchivedPatients().first().firstOrNull { it.id == id }
            ?: return RestorePatientResult.NotFound
        val activeNames = patientDao.getAllPatients().first()
        if (activeNames.any { it.name.trim().equals(archived.name.trim(), ignoreCase = true) }) {
            return RestorePatientResult.DuplicateName
        }
        patientDao.unarchivePatient(id)
        rescheduleAlarmsForPatient(id)
        return RestorePatientResult.Success
    }

    private suspend fun rescheduleAlarmsForPatient(patientId: Long) {
        val scheduler = reminderScheduler ?: return
        reminderDao?.getPendingRemindersByPatientId(patientId)?.forEach { reminder ->
            val medicineName = prescriptionDao?.getMedicineNameByScheduleId(reminder.doseScheduleId)
                ?: (appContext?.getString(R.string.fallback_medicine_name)
                    ?: if (AppLanguage.isEnglish()) "Medicine" else "ওষুধ")
            scheduler.scheduleReminder(reminder, medicineName)
        }
        followUpDao?.getActiveReminderFollowUpsByPatientId(patientId)?.forEach { followUp ->
            scheduler.scheduleFollowUpReminder(followUp)
        }
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        DoseSlot.values().forEach { slot ->
            if (slot != DoseSlot.CUSTOM) {
                scheduler.scheduleSlotGroupAlarmSuspend(patientId = patientId, date = today, slot = slot)
            }
        }
    }

    suspend fun addPatient(name: String, relation: String?): AddPatientResult {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) {
            return AddPatientResult.Blank
        }
        if (trimmedName.length > MAX_NAME_LENGTH) {
            return AddPatientResult.TooLong
        }

        val existingPatients = patientDao.getAllPatients().first()
        val isDuplicate = existingPatients.any { existing ->
            existing.name.trim().equals(trimmedName, ignoreCase = true)
        }
        if (isDuplicate) {
            return AddPatientResult.Duplicate
        }

        val normalizedRelation = relation?.trim()?.takeIf { it.isNotEmpty() }
        val newId = patientDao.insertPatient(
            PatientEntity(
                name = trimmedName,
                relation = normalizedRelation
            )
        )
        return AddPatientResult.Success(newId)
    }

    suspend fun updatePatient(id: Long, name: String, relation: String?): AddPatientResult {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) {
            return AddPatientResult.Blank
        }
        if (trimmedName.length > MAX_NAME_LENGTH) {
            return AddPatientResult.TooLong
        }

        val existingPatients = patientDao.getAllPatients().first()
        val targetPatient = existingPatients.firstOrNull { it.id == id }
            ?: return AddPatientResult.NotFound

        val isDuplicate = existingPatients.any { existing ->
            existing.id != id && existing.name.trim().equals(trimmedName, ignoreCase = true)
        }
        if (isDuplicate) {
            return AddPatientResult.Duplicate
        }

        val normalizedRelation = relation?.trim()?.takeIf { it.isNotEmpty() }
        patientDao.updatePatient(
            targetPatient.copy(
                name = trimmedName,
                relation = normalizedRelation
            )
        )
        return AddPatientResult.Success(id)
    }

    suspend fun archivePatient(id: Long, activePatientId: Long?): ArchivePatientResult {
        if (id == activePatientId) {
            return ArchivePatientResult.IsActivePatient
        }

        val targetPatient = patientDao.getPatientById(id).first()
        if (targetPatient == null || targetPatient.isArchived) {
            return ArchivePatientResult.NotFound
        }

        val activeCount = patientDao.getActivePatientCount().first()
        if (activeCount <= 1) {
            return ArchivePatientResult.LastRemainingPatient
        }

        patientDao.archivePatient(id)
        cancelAlarmsForPatient(id)
        return ArchivePatientResult.Success
    }

    private suspend fun cancelAlarmsForPatient(patientId: Long) {
        val scheduler = reminderScheduler ?: return
        reminderDao?.getPendingRemindersByPatientId(patientId)?.forEach { reminder ->
            scheduler.cancelReminder(reminder.id)
        }
        followUpDao?.getActiveReminderFollowUpsByPatientId(patientId)?.forEach { followUp ->
            scheduler.cancelFollowUpReminder(followUp.id)
        }
        val storedStates = slotReminderStateDao?.getByPatientId(patientId).orEmpty()
        storedStates.forEach { state ->
            scheduler.cancelSlotGroupAlarm(
                patientId = patientId,
                date = state.date,
                slot = state.slot
            )
        }
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        DoseSlot.values().forEach { slot ->
            if (slot != DoseSlot.CUSTOM) {
                scheduler.cancelSlotGroupAlarm(
                    patientId = patientId,
                    date = today,
                    slot = slot
                )
            }
        }
        slotReminderStateDao?.deleteByPatientId(patientId)
    }
}
