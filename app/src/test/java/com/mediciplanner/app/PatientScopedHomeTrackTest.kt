package com.mediciplanner.app

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.dao.PatientDao
import com.mediciplanner.app.data.local.dao.PrescriptionDao
import com.mediciplanner.app.data.local.dao.ReminderDao
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.PatientEntity
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.preferences.ThemePreferences
import com.mediciplanner.app.data.repository.ActivePatientRepository
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.ui.screens.home.HomeViewModel
import com.mediciplanner.app.ui.screens.track.TrackViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PatientScopedHomeTrackTest {

    private lateinit var context: Context
    private lateinit var database: MediciDatabase
    private lateinit var prescriptionDao: PrescriptionDao
    private lateinit var reminderDao: ReminderDao
    private lateinit var patientDao: PatientDao
    private lateinit var prescriptionRepository: PrescriptionRepository
    private lateinit var reminderRepository: ReminderRepository
    private lateinit var themePreferences: ThemePreferences
    private lateinit var activePatientRepository: ActivePatientRepository
    private val createdViewModels = mutableListOf<ViewModel>()

    @Before
    fun setUp() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        createdViewModels.clear()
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
        createdViewModels.forEach { vm ->
            vm.viewModelScope.cancel()
            vm.viewModelScope.coroutineContext[Job]?.join()
        }
        createdViewModels.clear()
        activePatientRepository.clearStoredActivePatient()
        Dispatchers.resetMain()
        database.close()
    }

    private suspend fun seedPrescriptionWithMedicine(
        patientId: Long?,
        doctorName: String,
        medicineName: String,
        date: LocalDate
    ) {
        val dateIso = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val createdAtIso = "${dateIso}T08:00:00"
        val prescriptionId = UUID.randomUUID().toString()
        val medicineId = UUID.randomUUID().toString()
        val scheduleId = UUID.randomUUID().toString()

        val prescription = PrescriptionEntity(
            id = prescriptionId,
            date = dateIso,
            doctorName = doctorName,
            createdAt = createdAtIso,
            patientId = patientId
        )
        val medicine = MedicineEntity(
            id = medicineId,
            prescriptionId = prescriptionId,
            name = medicineName,
            type = MedicineType.TABLET,
            strength = 500.0,
            strengthUnit = "mg",
            durationDays = 7,
            foodRule = FoodRule.AFTER,
            createdAt = createdAtIso
        )
        val schedule = DoseScheduleEntity(
            id = scheduleId,
            medicineId = medicineId,
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = 1.0,
            doseUnit = "টি"
        )

        prescriptionRepository.saveFullPrescription(
            prescription = prescription,
            medicines = listOf(medicine),
            schedules = listOf(schedule)
        )
    }

    @Test
    fun home_withFirstPatientActive_showsOnlyFirstPatientsMedicines() = runBlocking {
        val firstPatientId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val secondPatientId = patientDao.insertPatient(
            PatientEntity(name = "রহিমা বেগম", relation = "দাদি", createdAt = 2000L)
        )

        val today = LocalDate.now()
        seedPrescriptionWithMedicine(firstPatientId, "ডা. করিম", "নাপা", today)
        seedPrescriptionWithMedicine(secondPatientId, "ডা. নাজমা", "সেকলো", today)

        assertTrue(activePatientRepository.setActivePatient(firstPatientId))

        val homeViewModel = HomeViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            themePreferences = themePreferences,
            activePatientRepository = activePatientRepository
        ).also { createdViewModels.add(it) }

        val state = homeViewModel.uiState.first { ui ->
            !ui.isLoading && ui.todayScheduleInfoList.map { it.medicine.name } == listOf("নাপা")
        }

        assertEquals(listOf("নাপা"), state.todayScheduleInfoList.map { it.medicine.name })
    }

    @Test
    fun home_whenActivePatientSwitchesToSecond_updatesDoseListToSecondPatientsMedicines() = runBlocking {
        val firstPatientId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val secondPatientId = patientDao.insertPatient(
            PatientEntity(name = "রহিমা বেগম", relation = "দাদি", createdAt = 2000L)
        )

        val today = LocalDate.now()
        seedPrescriptionWithMedicine(firstPatientId, "ডা. করিম", "নাপা", today)
        seedPrescriptionWithMedicine(secondPatientId, "ডা. নাজমা", "সেকলো", today)

        assertTrue(activePatientRepository.setActivePatient(firstPatientId))

        val homeViewModel = HomeViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            themePreferences = themePreferences,
            activePatientRepository = activePatientRepository
        ).also { createdViewModels.add(it) }

        val emissions = mutableListOf<List<String>>()
        val collectorJob = launch {
            homeViewModel.uiState
                .map { ui -> ui.todayScheduleInfoList.map { it.medicine.name } }
                .distinctUntilChanged()
                .collect { names -> emissions.add(names) }
        }

        withTimeout(3000) {
            while (emissions.lastOrNull() != listOf("নাপা")) delay(10)
        }
        assertEquals(listOf("নাপা"), emissions.last())

        assertTrue(activePatientRepository.setActivePatient(secondPatientId))

        withTimeout(3000) {
            while (emissions.lastOrNull() != listOf("সেকলো")) delay(10)
        }
        assertEquals(listOf("সেকলো"), emissions.last())

        collectorJob.cancel()
    }

    @Test
    fun track_filtersByActivePatientForSelectedDateAndUpdatesOnSwitch() = runBlocking {
        val firstPatientId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val secondPatientId = patientDao.insertPatient(
            PatientEntity(name = "রহিমা বেগম", relation = "দাদি", createdAt = 2000L)
        )

        val targetDate = LocalDate.now().minusDays(1)
        seedPrescriptionWithMedicine(firstPatientId, "ডা. করিম", "নাপা", targetDate)
        seedPrescriptionWithMedicine(secondPatientId, "ডা. নাজমা", "সেকলো", targetDate)

        assertTrue(activePatientRepository.setActivePatient(firstPatientId))

        val trackViewModel = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            themePreferences = themePreferences,
            activePatientRepository = activePatientRepository
        ).also { createdViewModels.add(it) }
        trackViewModel.selectDate(targetDate)

        val emissions = mutableListOf<List<String>>()
        val collectorJob = launch {
            trackViewModel.uiState
                .map { ui -> ui.trackedDoses.map { it.medicine.name } }
                .distinctUntilChanged()
                .collect { names -> emissions.add(names) }
        }

        withTimeout(3000) {
            while (emissions.lastOrNull() != listOf("নাপা")) delay(10)
        }
        assertEquals(listOf("নাপা"), emissions.last())

        assertTrue(activePatientRepository.setActivePatient(secondPatientId))

        withTimeout(3000) {
            while (emissions.lastOrNull() != listOf("সেকলো")) delay(10)
        }
        assertEquals(listOf("সেকলো"), emissions.last())

        collectorJob.cancel()
    }

    @Test
    fun homeAndTrack_withoutActivePatientRepository_showAllPatientsMedicines() = runBlocking {
        val firstPatientId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val secondPatientId = patientDao.insertPatient(
            PatientEntity(name = "রহিমা বেগম", relation = "দাদি", createdAt = 2000L)
        )

        val today = LocalDate.now()
        seedPrescriptionWithMedicine(firstPatientId, "ডা. করিম", "নাপা", today)
        seedPrescriptionWithMedicine(secondPatientId, "ডা. নাজমা", "সেকলো", today)

        val homeViewModel = HomeViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            themePreferences = themePreferences
        ).also { createdViewModels.add(it) }
        val trackViewModel = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            themePreferences = themePreferences
        ).also { createdViewModels.add(it) }
        trackViewModel.selectDate(today)

        val homeState = homeViewModel.uiState.first { ui ->
            !ui.isLoading && ui.todayScheduleInfoList.size == 2
        }
        assertEquals(
            setOf("নাপা", "সেকলো"),
            homeState.todayScheduleInfoList.map { it.medicine.name }.toSet()
        )

        val trackState = trackViewModel.uiState.first { ui ->
            !ui.isLoading && ui.trackedDoses.size == 2
        }
        assertEquals(
            setOf("নাপা", "সেকলো"),
            trackState.trackedDoses.map { it.medicine.name }.toSet()
        )
    }
}
