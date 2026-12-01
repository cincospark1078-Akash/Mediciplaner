package com.mediciplanner.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.dao.PatientDao
import com.mediciplanner.app.data.local.dao.PrescriptionDao
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.PatientEntity
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.repository.ActivePatientRepository
import com.mediciplanner.app.data.repository.PrescriptionRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PrescriptionPatientListTest {

    private lateinit var context: Context
    private lateinit var database: MediciDatabase
    private lateinit var prescriptionDao: PrescriptionDao
    private lateinit var patientDao: PatientDao
    private lateinit var prescriptionRepository: PrescriptionRepository
    private lateinit var activePatientRepository: ActivePatientRepository

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prescriptionDao = database.prescriptionDao()
        patientDao = database.patientDao()
        prescriptionRepository = PrescriptionRepository(prescriptionDao)
        activePatientRepository = ActivePatientRepository(context, patientDao)
        activePatientRepository.clearStoredActivePatient()
    }

    @After
    fun tearDown() = runBlocking {
        activePatientRepository.clearStoredActivePatient()
        database.close()
    }

    private suspend fun saveSamplePrescription(
        prescriptionId: String,
        patientId: Long?,
        doctorName: String,
        date: String = "2026-12-01"
    ) {
        val medId = "med-$prescriptionId"
        val schedId = "sched-$prescriptionId"
        prescriptionRepository.saveFullPrescription(
            prescription = PrescriptionEntity(
                id = prescriptionId,
                parentId = prescriptionId,
                versionNumber = 1,
                isLatest = true,
                date = date,
                doctorName = doctorName,
                createdAt = "${date}T09:00:00",
                patientId = patientId
            ),
            medicines = listOf(
                MedicineEntity(
                    id = medId,
                    prescriptionId = prescriptionId,
                    name = "নাপা",
                    type = MedicineType.TABLET,
                    foodRule = FoodRule.AFTER,
                    durationDays = 7,
                    createdAt = "${date}T09:00:00",
                    lineageId = medId
                )
            ),
            schedules = listOf(
                DoseScheduleEntity(
                    id = schedId,
                    medicineId = medId,
                    slot = DoseSlot.MORNING,
                    time = "08:00",
                    doseAmount = 1.0,
                    doseUnit = "pcs"
                )
            )
        )
    }

    @Test
    fun forTwoPatients_queryReturnsOnlyEachPatientsPrescriptions() = runBlocking {
        val patient1Id = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val patient2Id = patientDao.insertPatient(
            PatientEntity(name = "রহিমা বেগম", relation = "দাদি", createdAt = 2000L)
        )

        saveSamplePrescription("pres-p1", patient1Id, "ডা. প্রথম")
        saveSamplePrescription("pres-p2", patient2Id, "ডা. দ্বিতীয়")

        val p1List = prescriptionRepository.prescriptionsWithMedicinesForPatient(patient1Id).first()
        val p2List = prescriptionRepository.prescriptionsWithMedicinesForPatient(patient2Id).first()

        assertEquals(1, p1List.size)
        assertEquals("pres-p1", p1List.first().prescription.id)
        assertFalse(p1List.any { it.prescription.id == "pres-p2" })

        assertEquals(1, p2List.size)
        assertEquals("pres-p2", p2List.first().prescription.id)
        assertFalse(p2List.any { it.prescription.id == "pres-p1" })
    }

    @Test
    fun oldVersionsWithIsLatestZero_areNotIncludedInPatientList() = runBlocking {
        val patient1Id = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )

        saveSamplePrescription("pres-v1", patient1Id, "ডা. করিম")

        prescriptionRepository.saveNewPrescriptionVersion(
            oldPrescriptionId = "pres-v1",
            newPrescription = PrescriptionEntity(
                id = "pres-v2",
                parentId = "pres-v1",
                versionNumber = 2,
                isLatest = true,
                date = "2026-12-01",
                doctorName = "ডা. করিম (নতুন)",
                createdAt = "2026-12-01T10:00:00",
                patientId = patient1Id
            ),
            medicines = listOf(
                MedicineEntity(
                    id = "med-v2",
                    prescriptionId = "pres-v2",
                    name = "নাপা এক্সট্রা",
                    type = MedicineType.TABLET,
                    foodRule = FoodRule.AFTER,
                    durationDays = 7,
                    createdAt = "2026-12-01T10:00:00",
                    lineageId = "med-pres-v1"
                )
            ),
            schedules = listOf(
                DoseScheduleEntity(
                    id = "sched-v2",
                    medicineId = "med-v2",
                    slot = DoseSlot.MORNING,
                    time = "08:00",
                    doseAmount = 1.0,
                    doseUnit = "pcs"
                )
            )
        )

        val p1List = prescriptionRepository.prescriptionsWithMedicinesForPatient(patient1Id).first()
        assertEquals(1, p1List.size)
        assertEquals("pres-v2", p1List.first().prescription.id)
        assertEquals(2, p1List.first().prescription.versionNumber)
        assertTrue(p1List.first().prescription.isLatest)
    }

    @Test
    fun savingNewPrescriptionForFirstPatient_updatesFirstFlowAndDoesNotChangeSecondFlow() = runBlocking {
        val patient1Id = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val patient2Id = patientDao.insertPatient(
            PatientEntity(name = "রহিমা বেগম", relation = "দাদি", createdAt = 2000L)
        )

        saveSamplePrescription("pres-p2-initial", patient2Id, "ডা. দ্বিতীয়")

        val p1Emissions = mutableListOf<List<String>>()
        val p2Emissions = mutableListOf<List<String>>()

        val job1 = launch {
            prescriptionRepository.prescriptionsWithMedicinesForPatient(patient1Id)
                .distinctUntilChanged()
                .collect { list -> p1Emissions.add(list.map { it.prescription.id }) }
        }
        val job2 = launch {
            prescriptionRepository.prescriptionsWithMedicinesForPatient(patient2Id)
                .distinctUntilChanged()
                .collect { list -> p2Emissions.add(list.map { it.prescription.id }) }
        }

        withTimeout(2000) {
            while (p1Emissions.isEmpty() || p2Emissions.isEmpty()) {
                delay(10)
            }
        }
        assertEquals(emptyList<String>(), p1Emissions.last())
        assertEquals(listOf("pres-p2-initial"), p2Emissions.last())
        val p2EmissionsCountBeforeSave = p2Emissions.size

        saveSamplePrescription("pres-p1-new", patient1Id, "ডা. প্রথম")

        withTimeout(2000) {
            while (p1Emissions.lastOrNull() != listOf("pres-p1-new")) {
                delay(10)
            }
        }
        delay(100)

        assertEquals(listOf("pres-p1-new"), p1Emissions.last())
        assertEquals(p2EmissionsCountBeforeSave, p2Emissions.size)
        assertEquals(listOf("pres-p2-initial"), p2Emissions.last())

        job1.cancel()
        job2.cancel()
    }

    @Test
    fun switchingActivePatient_updatesFlatMapLatestListImmediately() = runBlocking {
        val patient1Id = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val patient2Id = patientDao.insertPatient(
            PatientEntity(name = "রহিমা বেগম", relation = "দাদি", createdAt = 2000L)
        )

        saveSamplePrescription("pres-p1", patient1Id, "ডা. প্রথম")
        saveSamplePrescription("pres-p2", patient2Id, "ডা. দ্বিতীয়")

        val emissions = mutableListOf<List<String>>()
        val collectorJob = launch {
            activePatientRepository.activePatientId
                .flatMapLatest { patientId ->
                    prescriptionRepository.prescriptionsWithMedicinesForPatient(patientId)
                }
                .distinctUntilChanged()
                .collect { list ->
                    emissions.add(list.map { it.prescription.id })
                }
        }

        withTimeout(2000) {
            while (emissions.lastOrNull() != listOf("pres-p1")) {
                delay(10)
            }
        }
        assertEquals(listOf("pres-p1"), emissions.last())

        assertTrue(activePatientRepository.setActivePatient(patient2Id))

        withTimeout(2000) {
            while (emissions.lastOrNull() != listOf("pres-p2")) {
                delay(10)
            }
        }
        assertEquals(listOf("pres-p2"), emissions.last())

        collectorJob.cancel()
    }
}
