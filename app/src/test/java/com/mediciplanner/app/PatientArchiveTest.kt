package com.mediciplanner.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.dao.FollowUpDao
import com.mediciplanner.app.data.local.dao.PatientDao
import com.mediciplanner.app.data.local.dao.PrescriptionDao
import com.mediciplanner.app.data.local.dao.ReminderDao
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FollowUpEntity
import com.mediciplanner.app.data.local.entity.FollowUpType
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.PatientEntity
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.local.entity.ReminderEntity
import com.mediciplanner.app.data.local.entity.ReminderStatus
import com.mediciplanner.app.data.repository.ActivePatientRepository
import com.mediciplanner.app.data.repository.ArchivePatientResult
import com.mediciplanner.app.data.repository.PatientRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PatientArchiveTest {

    private lateinit var context: Context
    private lateinit var database: MediciDatabase
    private lateinit var patientDao: PatientDao
    private lateinit var prescriptionDao: PrescriptionDao
    private lateinit var followUpDao: FollowUpDao
    private lateinit var reminderDao: ReminderDao
    private lateinit var patientRepository: PatientRepository
    private lateinit var activePatientRepository: ActivePatientRepository

    @Before
    fun setUp() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        patientDao = database.patientDao()
        prescriptionDao = database.prescriptionDao()
        followUpDao = database.followUpDao()
        reminderDao = database.reminderDao()
        patientRepository = PatientRepository(patientDao)
        activePatientRepository = ActivePatientRepository(context, patientDao)
        activePatientRepository.clearStoredActivePatient()
    }

    @After
    fun tearDown() = runBlocking {
        activePatientRepository.clearStoredActivePatient()
        Dispatchers.resetMain()
        database.close()
    }

    // (ক) দ্বিতীয় (non-active) patient আর্কাইভ করলে Success, getAllPatients()-এ আর আসে না
    @Test
    fun archiveNonActivePatient_returnsSuccessAndExcludesFromGetAllPatients() = runBlocking {
        val firstId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val secondId = patientDao.insertPatient(
            PatientEntity(name = "বাবা", relation = "বাবা", createdAt = 2000L)
        )

        val result = patientRepository.archivePatient(id = secondId, activePatientId = firstId)

        assertEquals(ArchivePatientResult.Success, result)
        val activePatients = patientDao.getAllPatients().first()
        assertEquals(listOf(firstId), activePatients.map { it.id })
        assertEquals(1, patientDao.getActivePatientCount().first())
        assertNull(patientDao.getPatientById(secondId).first())
    }

    // (খ) সক্রিয় patient আর্কাইভ করতে চাইলে IsActivePatient, কিছু বদলায় না
    @Test
    fun archiveActivePatient_returnsIsActivePatientAndLeavesUnchanged() = runBlocking {
        val firstId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val secondId = patientDao.insertPatient(
            PatientEntity(name = "রহিমা বেগম", relation = "দাদি", createdAt = 2000L)
        )

        val result = patientRepository.archivePatient(id = firstId, activePatientId = firstId)

        assertEquals(ArchivePatientResult.IsActivePatient, result)
        assertEquals(listOf(firstId, secondId), patientDao.getAllPatients().first().map { it.id })
        assertEquals(2, patientDao.getActivePatientCount().first())
    }

    // (গ) শুধু একজন patient থাকলে (ডিফল্ট) আর্কাইভ করতে চাইলে LastRemainingPatient, কিছু বদলায় না
    @Test
    fun archiveLastRemainingPatient_returnsLastRemainingPatientAndLeavesUnchanged() = runBlocking {
        val onlyId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )

        val result = patientRepository.archivePatient(id = onlyId, activePatientId = null)

        assertEquals(ArchivePatientResult.LastRemainingPatient, result)
        assertEquals(listOf(onlyId), patientDao.getAllPatients().first().map { it.id })
        assertEquals(1, patientDao.getActivePatientCount().first())
    }

    // (ঘ) অস্তিত্বহীন বা আগে থেকে আর্কাইভড id-তে NotFound
    @Test
    fun archiveNonExistentOrAlreadyArchivedPatient_returnsNotFound() = runBlocking {
        val firstId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val secondId = patientDao.insertPatient(
            PatientEntity(name = "বাবা", relation = "বাবা", createdAt = 2000L)
        )
        patientDao.insertPatient(
            PatientEntity(name = "রহিমা বেগম", relation = "দাদি", createdAt = 3000L)
        )

        val nonExistentResult = patientRepository.archivePatient(id = 99999L, activePatientId = firstId)
        assertEquals(ArchivePatientResult.NotFound, nonExistentResult)

        val firstArchiveResult = patientRepository.archivePatient(id = secondId, activePatientId = firstId)
        assertEquals(ArchivePatientResult.Success, firstArchiveResult)

        val secondArchiveResult = patientRepository.archivePatient(id = secondId, activePatientId = firstId)
        assertEquals(ArchivePatientResult.NotFound, secondArchiveResult)
    }

    // (ঙ) আর্কাইভ হলেও প্রেসক্রিপশন/follow-up/reminder row-গুলো ডেটাবেসে অক্ষুণ্ণ থাকে
    @Test
    fun archivePatient_preservesPrescriptionsFollowUpsAndRemindersInDatabase() = runBlocking {
        val firstId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val secondId = patientDao.insertPatient(
            PatientEntity(name = "করিম উদ্দিন", relation = "বাবা", createdAt = 2000L)
        )

        prescriptionDao.insertPrescription(
            PrescriptionEntity(
                id = "pres-archived",
                date = "2026-12-05",
                doctorName = "ডা. হাসান",
                createdAt = "2026-12-05T08:00:00",
                patientId = secondId
            )
        )
        prescriptionDao.insertMedicine(
            MedicineEntity(
                id = "med-archived",
                prescriptionId = "pres-archived",
                name = "নাপা",
                type = MedicineType.TABLET,
                strength = 500.0,
                strengthUnit = "mg",
                durationDays = 7,
                foodRule = FoodRule.AFTER,
                createdAt = "2026-12-05T08:00:00"
            )
        )
        prescriptionDao.insertDoseSchedule(
            DoseScheduleEntity(
                id = "sched-archived",
                medicineId = "med-archived",
                slot = DoseSlot.MORNING,
                time = "08:00",
                doseAmount = 1.0,
                doseUnit = "টি"
            )
        )
        followUpDao.insertFollowUp(
            FollowUpEntity(
                id = "fu-archived",
                title = "রক্ত পরীক্ষা",
                type = FollowUpType.TEST,
                date = "2026-12-10",
                patientId = secondId
            )
        )
        reminderDao.insertReminder(
            ReminderEntity(
                id = "rem-archived",
                doseScheduleId = "sched-archived",
                scheduledAt = "2026-12-05T08:00:00",
                status = ReminderStatus.PENDING,
                patientId = secondId
            )
        )

        val result = patientRepository.archivePatient(id = secondId, activePatientId = firstId)
        assertEquals(ArchivePatientResult.Success, result)

        val visiblePatients = patientDao.getAllPatients().first()
        assertTrue(visiblePatients.none { it.id == secondId })

        val preservedPrescriptions = prescriptionDao.getPrescriptionsWithMedicinesForPatient(secondId).first()
        assertEquals(1, preservedPrescriptions.size)
        assertEquals("pres-archived", preservedPrescriptions[0].prescription.id)
        assertEquals("med-archived", preservedPrescriptions[0].medicines[0].medicine.id)
        assertEquals("sched-archived", preservedPrescriptions[0].medicines[0].doseSchedules[0].doseSchedule.id)

        val preservedFollowUps = followUpDao.getFollowUpsForPatient(secondId).first()
        assertEquals(1, preservedFollowUps.size)
        assertEquals("fu-archived", preservedFollowUps[0].id)

        val preservedReminder = reminderDao.getReminderById("rem-archived")
        assertNotNull(preservedReminder)
        assertEquals(secondId, preservedReminder?.patientId)
    }

    // (চ) আর্কাইভড patient-এর জন্য activePatientRepository.setActivePatient(id) false দেয়
    @Test
    fun setActivePatient_forArchivedPatient_returnsFalseAndPreservesCurrentActivePatient() = runBlocking {
        val firstId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val secondId = patientDao.insertPatient(
            PatientEntity(name = "রহিমা বেগম", relation = "দাদি", createdAt = 2000L)
        )

        assertTrue(activePatientRepository.setActivePatient(firstId))
        assertEquals(ArchivePatientResult.Success, patientRepository.archivePatient(secondId, firstId))

        val switched = activePatientRepository.setActivePatient(secondId)
        assertFalse(switched)
        assertEquals(firstId, activePatientRepository.activePatient.first()?.id)
        assertEquals(firstId, activePatientRepository.activePatientId.first())
    }
}
