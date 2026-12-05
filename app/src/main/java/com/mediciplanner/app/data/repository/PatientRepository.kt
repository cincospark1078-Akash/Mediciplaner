package com.mediciplanner.app.data.repository

import com.mediciplanner.app.data.local.dao.PatientDao
import com.mediciplanner.app.data.local.entity.PatientEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

sealed interface AddPatientResult {
    data class Success(val id: Long) : AddPatientResult
    object Blank : AddPatientResult
    object TooLong : AddPatientResult
    object Duplicate : AddPatientResult
    object NotFound : AddPatientResult
}

sealed interface ArchivePatientResult {
    object Success : ArchivePatientResult
    object IsActivePatient : ArchivePatientResult
    object LastRemainingPatient : ArchivePatientResult
    object NotFound : ArchivePatientResult
}

class PatientRepository(
    private val patientDao: PatientDao
) {
    companion object {
        const val MAX_NAME_LENGTH = 30
    }

    val allPatients: Flow<List<PatientEntity>> = patientDao.getAllPatients()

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
        return ArchivePatientResult.Success
    }
}
