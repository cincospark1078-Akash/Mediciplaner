package com.mediciplanner.app.notification

import android.content.Context
import com.mediciplanner.app.data.local.MediciDatabase
import kotlinx.coroutines.flow.first

object PatientNotificationLabel {
    suspend fun resolve(context: Context, patientId: Long?): String? {
        if (patientId == null) return null
        val patients = MediciDatabase.getDatabase(context).patientDao().getAllPatients().first()
        if (patients.size <= 1) return null
        val name = patients.firstOrNull { it.id == patientId }?.name?.trim()
        return name?.takeIf { it.isNotEmpty() }
    }
}
