package com.mediciplanner.app.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mediciplanner.app.data.local.dao.PatientDao
import com.mediciplanner.app.data.local.entity.PatientEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.activePatientDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "active_patient_prefs"
)

class ActivePatientRepository(
    context: Context,
    private val patientDao: PatientDao
) {
    private val appContext = context.applicationContext

    companion object {
        private val KEY_ACTIVE_PATIENT_ID = longPreferencesKey("active_patient_id")
    }

    private val storedActivePatientIdFlow: Flow<Long?> = appContext.activePatientDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            preferences[KEY_ACTIVE_PATIENT_ID]
        }

    val activePatient: Flow<PatientEntity?> = combine(
        storedActivePatientIdFlow,
        patientDao.getAllPatients()
    ) { storedId, patients ->
        if (patients.isEmpty()) {
            null
        } else {
            patients.firstOrNull { it.id == storedId } ?: patients.minByOrNull { it.id }
        }
    }.distinctUntilChanged()

    val activePatientId: Flow<Long?> = activePatient
        .map { it?.id }
        .distinctUntilChanged()

    suspend fun setActivePatient(id: Long): Boolean {
        val patient = patientDao.getPatientById(id).first() ?: return false
        appContext.activePatientDataStore.edit { preferences ->
            preferences[KEY_ACTIVE_PATIENT_ID] = patient.id
        }
        return true
    }

    internal suspend fun clearStoredActivePatient() {
        appContext.activePatientDataStore.edit { preferences ->
            preferences.remove(KEY_ACTIVE_PATIENT_ID)
        }
    }
}
