package com.mediciplanner.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.PatientEntity
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.local.entity.ReminderEntity
import com.mediciplanner.app.data.local.entity.ReminderStatus
import com.mediciplanner.app.data.repository.ArchivePatientResult
import com.mediciplanner.app.data.repository.PatientRepository
import com.mediciplanner.app.data.repository.RestorePatientResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PatientRestoreAndDayCountsTest {

    private lateinit var database: MediciDatabase
    private lateinit var repository: PatientRepository

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PatientRepository(
            patientDao = database.patientDao(),
            reminderDao = database.reminderDao(),
            followUpDao = database.followUpDao()
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun restore_bringsArchivedPatientBack_andRemovesItFromArchivedList() = runBlocking {
        val patientDao = database.patientDao()
        val firstId = patientDao.insertPatient(PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L))
        val secondId = patientDao.insertPatient(PatientEntity(name = "করিম উদ্দিন", relation = "বাবা", createdAt = 2000L))
        assertEquals(ArchivePatientResult.Success, repository.archivePatient(secondId, activePatientId = firstId))
        assertEquals(listOf(secondId), repository.archivedPatients.first().map { it.id })
        assertEquals(listOf(firstId), repository.allPatients.first().map { it.id })

        assertEquals(RestorePatientResult.Success, repository.restorePatient(secondId))

        assertTrue(repository.archivedPatients.first().isEmpty())
        assertEquals(listOf(firstId, secondId), repository.allPatients.first().map { it.id })
    }

    @Test
    fun restore_isBlockedWhileAnActivePatientHasTheSameName() = runBlocking {
        val patientDao = database.patientDao()
        val firstId = patientDao.insertPatient(PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L))
        val secondId = patientDao.insertPatient(PatientEntity(name = "রহিমা", relation = "মা", createdAt = 2000L))
        repository.archivePatient(secondId, activePatientId = firstId)
        // A new active profile takes the freed name.
        patientDao.insertPatient(PatientEntity(name = "রহিমা", relation = "দাদি", createdAt = 3000L))

        assertEquals(RestorePatientResult.DuplicateName, repository.restorePatient(secondId))
        assertEquals(listOf(secondId), repository.archivedPatients.first().map { it.id })
    }

    @Test
    fun restore_returnsNotFoundForActiveOrUnknownPatient() = runBlocking {
        val firstId = database.patientDao().insertPatient(PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L))
        assertEquals(RestorePatientResult.NotFound, repository.restorePatient(firstId))
        assertEquals(RestorePatientResult.NotFound, repository.restorePatient(9999L))
    }

    @Test
    fun dayCounts_areGroupedPerPatient_forTheRequestedDateOnly() = runBlocking {
        val patientDao = database.patientDao()
        val prescriptionDao = database.prescriptionDao()
        val reminderDao = database.reminderDao()
        val aId = patientDao.insertPatient(PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L))
        val bId = patientDao.insertPatient(PatientEntity(name = "দাদি", relation = "দাদি", createdAt = 2000L))
        prescriptionDao.insertPrescription(
            PrescriptionEntity(id = "p1", date = "2026-12-23", doctorName = "ডা. হাসান", createdAt = "2026-12-23T08:00:00", patientId = aId)
        )
        prescriptionDao.insertMedicine(
            MedicineEntity(
                id = "m1", prescriptionId = "p1", name = "নাপা", type = MedicineType.TABLET,
                strength = 500.0, strengthUnit = "mg", durationDays = 7, foodRule = FoodRule.AFTER,
                createdAt = "2026-12-23T08:00:00"
            )
        )
        prescriptionDao.insertDoseSchedule(
            DoseScheduleEntity(id = "s1", medicineId = "m1", slot = DoseSlot.MORNING, time = "08:00", doseAmount = 1.0, doseUnit = "টি")
        )
        fun reminder(id: String, at: String, status: ReminderStatus, patient: Long) = ReminderEntity(
            id = id, doseScheduleId = "s1", scheduledAt = at, status = status, patientId = patient
        )
        reminderDao.insertReminder(reminder("r1", "2026-12-23T08:00:00", ReminderStatus.PENDING, aId))
        reminderDao.insertReminder(reminder("r2", "2026-12-23T14:00:00", ReminderStatus.PENDING, aId))
        reminderDao.insertReminder(reminder("r3", "2026-12-23T20:00:00", ReminderStatus.MISSED, aId))
        reminderDao.insertReminder(reminder("r4", "2026-12-23T08:00:00", ReminderStatus.TAKEN, bId))
        reminderDao.insertReminder(reminder("r5", "2026-12-24T08:00:00", ReminderStatus.PENDING, bId)) // other day

        val counts = repository.dayCountsByPatient("2026-12-23").first()

        val a = counts.getValue(aId)
        assertEquals(2, a.pending)
        assertEquals(1, a.missed)
        assertEquals(0, a.taken)
        val b = counts.getValue(bId)
        assertEquals(0, b.pending)
        assertEquals(0, b.missed)
        assertEquals(1, b.taken)
        assertNull(counts[12345L])
    }
}
