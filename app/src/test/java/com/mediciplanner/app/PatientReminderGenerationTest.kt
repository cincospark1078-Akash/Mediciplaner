package com.mediciplanner.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.dao.PatientDao
import com.mediciplanner.app.data.local.dao.PrescriptionDao
import com.mediciplanner.app.data.local.dao.ReminderDao
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.PatientEntity
import com.mediciplanner.app.data.local.entity.ReminderStatus
import com.mediciplanner.app.data.preferences.ThemePreferences
import com.mediciplanner.app.data.repository.ActivePatientRepository
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.ui.screens.home.HomeViewModel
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
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PatientReminderGenerationTest {

    private lateinit var context: Context
    private lateinit var database: MediciDatabase
    private lateinit var prescriptionDao: PrescriptionDao
    private lateinit var reminderDao: ReminderDao
    private lateinit var patientDao: PatientDao
    private lateinit var prescriptionRepository: PrescriptionRepository
    private lateinit var reminderRepository: ReminderRepository
    private lateinit var themePreferences: ThemePreferences
    private lateinit var activePatientRepository: ActivePatientRepository

    @Before
    fun setUp() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prescriptionDao = database.prescriptionDao()
        reminderDao = database.reminderDao()
        patientDao = database.patientDao()
        prescriptionRepository = PrescriptionRepository(prescriptionDao)
        reminderRepository = ReminderRepository(reminderDao)
        themePreferences = ThemePreferences(context)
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
        date: LocalDate = LocalDate.now(),
        doctorName: String = "ডা. করিম",
        medicineName: String = "নাপা",
        durationDays: String = "3"
    ) {
        viewModel.updateDate(date.format(DateTimeFormatter.ISO_LOCAL_DATE))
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
        viewModel.updateDurationDays(durationDays)
    }

    @Test
    fun newPrescription_withSecondPatientActive_setsSecondPatientIdOnAllGeneratedPendingReminders() = runBlocking {
        patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val secondPatientId = patientDao.insertPatient(
            PatientEntity(name = "রহিমা বেগম", relation = "দাদি", createdAt = 2000L)
        )
        assertTrue(activePatientRepository.setActivePatient(secondPatientId))

        val viewModel = PrescriptionCarouselViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            activePatientRepository = activePatientRepository
        )
        populateValidDraft(viewModel, doctorName = "ডা. নাজমা", durationDays = "3")

        var saved = false
        viewModel.savePrescription(onSuccess = { saved = true }).join()
        assertTrue(saved)

        val reminders = reminderRepository.allReminders.first()
        assertTrue("Expected at least one generated reminder", reminders.isNotEmpty())
        assertTrue(reminders.all { it.status == ReminderStatus.PENDING })
        assertTrue(reminders.all { it.patientId == secondPatientId })
    }

    @Test
    fun editSecondPatientPrescription_whileFirstPatientActive_keepsSecondPatientIdOnRegeneratedReminders() = runBlocking {
        val firstPatientId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val secondPatientId = patientDao.insertPatient(
            PatientEntity(name = "রহিমা বেগম", relation = "দাদি", createdAt = 2000L)
        )
        assertTrue(activePatientRepository.setActivePatient(secondPatientId))

        val viewModel = PrescriptionCarouselViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            activePatientRepository = activePatientRepository
        )
        val futureStartDate = LocalDate.now().plusDays(1)
        populateValidDraft(
            viewModel = viewModel,
            date = futureStartDate,
            doctorName = "ডা. নাজমা",
            durationDays = "2"
        )

        var initialSaved = false
        viewModel.savePrescription(onSuccess = { initialSaved = true }).join()
        assertTrue(initialSaved)

        val v1List = prescriptionRepository.allPrescriptionsWithMedicines.first()
        assertEquals(1, v1List.size)
        val v1 = v1List.first()
        assertEquals(secondPatientId, v1.prescription.patientId)

        val v1Reminders = reminderRepository.allReminders.first()
        assertTrue("Expected at least one initial reminder", v1Reminders.isNotEmpty())
        assertTrue(v1Reminders.all { it.patientId == secondPatientId })

        // Switch active patient to first patient, then edit second patient's prescription
        assertTrue(activePatientRepository.setActivePatient(firstPatientId))
        viewModel.loadPrescriptionForEditing(v1)
        viewModel.updateDoctorName("ডা. নাজমা (আপডেট)")

        var editSaved = false
        viewModel.savePrescription(onSuccess = { editSaved = true }).join()
        assertTrue(editSaved)

        val latest = prescriptionRepository.getLatestPrescriptionWithMedicinesByParentId(v1.prescription.parentId)
        assertNotNull(latest)
        assertEquals(secondPatientId, latest?.prescription?.patientId)

        val latestScheduleIds = latest!!.medicines
            .flatMap { it.doseSchedules }
            .map { it.doseSchedule.id }
            .toSet()

        val allRemindersAfterEdit = reminderRepository.allReminders.first()
        val regeneratedReminders = allRemindersAfterEdit.filter { it.doseScheduleId in latestScheduleIds }
        assertTrue("Expected at least one regenerated reminder", regeneratedReminders.isNotEmpty())
        assertTrue(regeneratedReminders.all { it.status == ReminderStatus.PENDING })
        assertTrue(regeneratedReminders.all { it.patientId == secondPatientId })
        assertTrue(allRemindersAfterEdit.all { it.patientId == secondPatientId })
    }

    @Test
    fun newPrescription_withoutActivePatientRepository_setsNullPatientIdOnAllGeneratedReminders() = runBlocking {
        val viewModel = PrescriptionCarouselViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            activePatientRepository = null
        )
        populateValidDraft(viewModel, doctorName = "ডা. রহমান", durationDays = "3")

        var saved = false
        viewModel.savePrescription(onSuccess = { saved = true }).join()
        assertTrue(saved)

        val reminders = reminderRepository.allReminders.first()
        assertTrue("Expected at least one generated reminder", reminders.isNotEmpty())
        assertTrue(reminders.all { it.status == ReminderStatus.PENDING })
        assertTrue(reminders.all { it.patientId == null })
    }

    @Test
    fun home_syntheticPendingReminderCarriesPrescriptionPatientId() = runBlocking {
        patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val secondPatientId = patientDao.insertPatient(
            PatientEntity(name = "রহিমা বেগম", relation = "দাদি", createdAt = 2000L)
        )
        assertTrue(activePatientRepository.setActivePatient(secondPatientId))

        // Save prescription WITHOUT reminderRepository so HomeViewModel builds synthetic PENDING reminders
        val carouselViewModel = PrescriptionCarouselViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = null,
            activePatientRepository = activePatientRepository
        )
        populateValidDraft(carouselViewModel, date = LocalDate.now(), doctorName = "ডা. করিম", durationDays = "3")

        var saved = false
        carouselViewModel.savePrescription(onSuccess = { saved = true }).join()
        assertTrue(saved)
        assertTrue(reminderRepository.allReminders.first().isEmpty())

        val homeViewModel = HomeViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            themePreferences = themePreferences,
            activePatientRepository = activePatientRepository
        )
        val homeState = homeViewModel.uiState.first { it.todayScheduleInfoList.isNotEmpty() }
        val syntheticReminders = homeState.todayScheduleInfoList.mapNotNull { it.reminder }
        assertTrue("Expected at least one synthetic reminder", syntheticReminders.isNotEmpty())
        assertTrue(syntheticReminders.all { it.status == ReminderStatus.PENDING })
        assertTrue(syntheticReminders.all { it.patientId == secondPatientId })
        assertNull(reminderDao.getReminderById(syntheticReminders.first().id))
    }
}
