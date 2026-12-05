package com.mediciplanner.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.dao.PatientDao
import com.mediciplanner.app.data.local.dao.PrescriptionDao
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.PatientEntity
import com.mediciplanner.app.data.repository.ActivePatientRepository
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.ui.screens.prescription.PrescriptionCarouselViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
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
class PrescriptionPatientScopeTest {

    private lateinit var context: Context
    private lateinit var database: MediciDatabase
    private lateinit var prescriptionDao: PrescriptionDao
    private lateinit var patientDao: PatientDao
    private lateinit var prescriptionRepository: PrescriptionRepository
    private lateinit var activePatientRepository: ActivePatientRepository

    @Before
    fun setUp() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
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
        Dispatchers.resetMain()
        database.close()
    }

    private fun populateValidDraft(
        viewModel: PrescriptionCarouselViewModel,
        doctorName: String = "ডা. করিম",
        medicineName: String = "নাপা"
    ) {
        viewModel.updateDate("2026-12-01")
        viewModel.updateDoctorName(doctorName)
        viewModel.updateLocation("ঢাকা")
        viewModel.updateMedicineName(medicineName)
        viewModel.updateMedicineType(MedicineType.TABLET)
        viewModel.updateStrength("500")
        viewModel.updateStrengthUnit("mg")
        viewModel.toggleSlot(DoseSlot.MORNING)
        viewModel.updateScheduleDoseAmount(DoseSlot.MORNING, "1")
        viewModel.updateScheduleDoseUnit(DoseSlot.MORNING, "pcs")
        viewModel.updateSlotFoodRule(DoseSlot.MORNING, FoodRule.AFTER)
        viewModel.updateDurationDays("7")
    }

    @Test
    fun newPrescription_assignsDefaultPatientId() = runBlocking {
        val defaultPatientId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val viewModel = PrescriptionCarouselViewModel(
            prescriptionRepository = prescriptionRepository,
            activePatientRepository = activePatientRepository
        )
        populateValidDraft(viewModel, doctorName = "ডা. হাসান")

        var saved = false
        viewModel.savePrescription(onSuccess = { saved = true }).join()

        assertTrue(saved)
        val prescriptions = prescriptionRepository.allPrescriptions.first()
        assertEquals(1, prescriptions.size)
        assertEquals(defaultPatientId, prescriptions.first().patientId)
    }

    @Test
    fun newPrescription_withSecondPatientActive_assignsSecondPatientId() = runBlocking {
        patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val secondPatientId = patientDao.insertPatient(
            PatientEntity(name = "রহিমা বেগম", relation = "দাদি", createdAt = 2000L)
        )
        assertTrue(activePatientRepository.setActivePatient(secondPatientId))

        val viewModel = PrescriptionCarouselViewModel(
            prescriptionRepository = prescriptionRepository,
            activePatientRepository = activePatientRepository
        )
        populateValidDraft(viewModel, doctorName = "ডা. নাজমা")

        var saved = false
        viewModel.savePrescription(onSuccess = { saved = true }).join()

        assertTrue(saved)
        val prescriptions = prescriptionRepository.allPrescriptions.first()
        assertEquals(1, prescriptions.size)
        assertEquals(secondPatientId, prescriptions.first().patientId)
    }

    @Test
    fun editPrescriptionOfDifferentPatient_preservesOriginalPatientIdAcrossVersions() = runBlocking {
        val firstPatientId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val secondPatientId = patientDao.insertPatient(
            PatientEntity(name = "রহিমা বেগম", relation = "দাদি", createdAt = 2000L)
        )

        val viewModel = PrescriptionCarouselViewModel(
            prescriptionRepository = prescriptionRepository,
            activePatientRepository = activePatientRepository
        )

        // Save initial prescription while first patient is active
        populateValidDraft(viewModel, doctorName = "ডা. করিম")
        var initialSaved = false
        viewModel.savePrescription(onSuccess = { initialSaved = true }).join()
        assertTrue(initialSaved)

        val v1List = prescriptionRepository.allPrescriptionsWithMedicines.first()
        assertEquals(1, v1List.size)
        val v1 = v1List.first()
        assertEquals(firstPatientId, v1.prescription.patientId)

        // Switch active patient to second patient, then edit patient 1's prescription
        assertTrue(activePatientRepository.setActivePatient(secondPatientId))
        viewModel.loadPrescriptionForEditing(v1)
        viewModel.updateDoctorName("ডা. করিম (আপডেট)")

        var editSaved = false
        viewModel.savePrescription(onSuccess = { editSaved = true }).join()
        assertTrue(editSaved)

        val latest = prescriptionRepository.getLatestPrescriptionWithMedicinesByParentId(v1.prescription.parentId)
        assertNotNull(latest)
        assertEquals(2, latest?.prescription?.versionNumber)
        assertEquals(firstPatientId, latest?.prescription?.patientId)
    }

    @Test
    fun newPrescription_withoutActivePatientRepository_setsNullPatientId() = runBlocking {
        val viewModel = PrescriptionCarouselViewModel(
            prescriptionRepository = prescriptionRepository
        )
        populateValidDraft(viewModel, doctorName = "ডা. রহমান")

        var saved = false
        viewModel.savePrescription(onSuccess = { saved = true }).join()

        assertTrue(saved)
        val prescriptions = prescriptionRepository.allPrescriptions.first()
        assertEquals(1, prescriptions.size)
        assertNull(prescriptions.first().patientId)
    }
}
