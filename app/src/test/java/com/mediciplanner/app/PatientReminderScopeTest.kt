package com.mediciplanner.app

import android.content.Context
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
import com.mediciplanner.app.data.local.entity.MissReason
import com.mediciplanner.app.data.local.entity.PatientEntity
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.local.entity.ReminderEntity
import com.mediciplanner.app.data.local.entity.ReminderStatus
import com.mediciplanner.app.data.preferences.ThemePreferences
import com.mediciplanner.app.data.repository.ActivePatientRepository
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.data.util.ReminderIdGenerator
import com.mediciplanner.app.ui.screens.home.HomeViewModel
import com.mediciplanner.app.ui.screens.track.TrackViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PatientReminderScopeTest {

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

    private suspend fun seedPrescription(
        patientId: Long?,
        medicineName: String,
        date: LocalDate,
        durationDays: Int = 7,
        slot: DoseSlot = DoseSlot.MORNING,
        time: String = "08:00"
    ): String {
        val dateIso = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val createdAtIso = "${dateIso}T08:00:00"
        val prescriptionId = UUID.randomUUID().toString()
        val medicineId = UUID.randomUUID().toString()
        val scheduleId = UUID.randomUUID().toString()

        val prescription = PrescriptionEntity(
            id = prescriptionId,
            date = dateIso,
            doctorName = "ডা. হাসান",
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
            durationDays = durationDays,
            foodRule = FoodRule.AFTER,
            createdAt = createdAtIso
        )
        val schedule = DoseScheduleEntity(
            id = scheduleId,
            medicineId = medicineId,
            slot = slot,
            time = time,
            doseAmount = 1.0,
            doseUnit = "টি"
        )

        prescriptionRepository.saveFullPrescription(
            prescription = prescription,
            medicines = listOf(medicine),
            schedules = listOf(schedule)
        )
        return scheduleId
    }

    @Test
    fun home_markAsTakenWithSecondPatientActive_setsSecondPatientsIdOnNewReminder() = runBlocking {
        val firstPatientId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val secondPatientId = patientDao.insertPatient(
            PatientEntity(name = "রহিমা বেগম", relation = "দাদি", createdAt = 2000L)
        )

        val today = LocalDate.now()
        val todayIso = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
        seedPrescription(firstPatientId, "নাপা", today)
        val secondScheduleId = seedPrescription(secondPatientId, "সেকলো", today)

        assertTrue(activePatientRepository.setActivePatient(secondPatientId))

        val homeViewModel = HomeViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            themePreferences = themePreferences,
            activePatientRepository = activePatientRepository
        )

        val initialState = homeViewModel.uiState.first { ui ->
            ui.todayScheduleInfoList.any { it.schedule.id == secondScheduleId }
        }
        val targetInfo = initialState.todayScheduleInfoList.first { it.schedule.id == secondScheduleId }
        val reminderId = targetInfo.reminder!!.id
        assertEquals(ReminderIdGenerator.generate(secondScheduleId, todayIso), reminderId)
        assertNull(reminderDao.getReminderById(reminderId))

        homeViewModel.markAsTaken(reminderId)

        withTimeout(3000) {
            while (reminderDao.getReminderById(reminderId)?.status != ReminderStatus.TAKEN) {
                delay(10)
            }
        }
        val savedReminder = reminderDao.getReminderById(reminderId)
        assertNotNull(savedReminder)
        assertEquals(secondPatientId, savedReminder?.patientId)

        // Switching back to the first patient does not alter the persisted reminder's patientId
        assertTrue(activePatientRepository.setActivePatient(firstPatientId))
        assertEquals(secondPatientId, reminderDao.getReminderById(reminderId)?.patientId)
    }

    @Test
    fun home_whenFirstPatientIsActive_markAsTakenStillUsesPrescriptionsSecondPatientId() = runBlocking {
        val firstPatientId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val secondPatientId = patientDao.insertPatient(
            PatientEntity(name = "রহিমা বেগম", relation = "দাদি", createdAt = 2000L)
        )

        assertTrue(activePatientRepository.setActivePatient(firstPatientId))

        val today = LocalDate.now()
        val secondScheduleId = seedPrescription(secondPatientId, "সেকলো", today)

        // Unfiltered HomeViewModel while first patient is active in preferences
        val homeViewModel = HomeViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            themePreferences = themePreferences,
            activePatientRepository = null
        )

        val initialState = homeViewModel.uiState.first { ui ->
            ui.todayScheduleInfoList.any { it.schedule.id == secondScheduleId }
        }
        val reminderId = initialState.todayScheduleInfoList
            .first { it.schedule.id == secondScheduleId }
            .reminder!!.id
        assertNull(reminderDao.getReminderById(reminderId))

        homeViewModel.markAsTaken(reminderId)

        withTimeout(3000) {
            while (reminderDao.getReminderById(reminderId)?.status != ReminderStatus.TAKEN) {
                delay(10)
            }
        }
        val savedReminder = reminderDao.getReminderById(reminderId)
        assertNotNull(savedReminder)
        assertEquals(secondPatientId, savedReminder?.patientId)
        assertNotEquals(firstPatientId, savedReminder?.patientId)
    }

    @Test
    fun track_markAsTakenOnSpecificDate_setsSecondPatientsIdOnNewReminder() = runBlocking {
        val firstPatientId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val secondPatientId = patientDao.insertPatient(
            PatientEntity(name = "রহিমা বেগম", relation = "দাদি", createdAt = 2000L)
        )

        val targetDate = LocalDate.now().minusDays(2)
        val targetDateIso = targetDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        seedPrescription(firstPatientId, "নাপা", targetDate)
        val secondScheduleId = seedPrescription(secondPatientId, "সেকলো", targetDate)

        assertTrue(activePatientRepository.setActivePatient(secondPatientId))

        val trackViewModel = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            themePreferences = themePreferences,
            activePatientRepository = activePatientRepository
        )
        trackViewModel.selectDate(targetDate)

        val state = trackViewModel.uiState.first { ui ->
            !ui.isLoading && ui.selectedDate == targetDate &&
                ui.trackedDoses.any { it.schedule.id == secondScheduleId }
        }
        val doseItem = state.trackedDoses.first { it.schedule.id == secondScheduleId }
        assertNull(doseItem.reminderId)

        val expectedReminderId = ReminderIdGenerator.generate(secondScheduleId, targetDateIso)
        assertNull(reminderDao.getReminderById(expectedReminderId))

        trackViewModel.markAsTaken(doseItem)

        withTimeout(3000) {
            while (reminderDao.getReminderById(expectedReminderId)?.status != ReminderStatus.TAKEN) {
                delay(10)
            }
        }
        val savedReminder = reminderDao.getReminderById(expectedReminderId)
        assertNotNull(savedReminder)
        assertEquals(secondPatientId, savedReminder?.patientId)

        assertTrue(activePatientRepository.setActivePatient(firstPatientId))
        assertEquals(secondPatientId, reminderDao.getReminderById(expectedReminderId)?.patientId)
    }

    @Test
    fun track_markAllMissedAsTakenOnSpecificDate_setsPrescriptionsPatientIdEvenWhenFirstPatientActive() = runBlocking {
        val firstPatientId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val secondPatientId = patientDao.insertPatient(
            PatientEntity(name = "রহিমা বেগম", relation = "দাদি", createdAt = 2000L)
        )

        assertTrue(activePatientRepository.setActivePatient(firstPatientId))

        val targetDate = LocalDate.now().minusDays(2)
        val targetDateIso = targetDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val secondScheduleId = seedPrescription(secondPatientId, "সেকলো", targetDate)
        val expectedReminderId = ReminderIdGenerator.generate(secondScheduleId, targetDateIso)

        // Track now relies strictly on persisted DB MISSED reminders (no auto-computed MISSED)
        reminderDao.insertReminder(
            ReminderEntity(
                id = expectedReminderId,
                doseScheduleId = secondScheduleId,
                scheduledAt = "${targetDateIso}T08:00:00",
                status = ReminderStatus.MISSED,
                patientId = secondPatientId
            )
        )

        val trackViewModel = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            themePreferences = themePreferences,
            activePatientRepository = null
        )
        trackViewModel.selectDate(targetDate)

        val state = withTimeout(5000) {
            trackViewModel.uiState.first { ui ->
                !ui.isLoading && ui.selectedDate == targetDate && ui.missedCount == 1
            }
        }
        assertEquals(expectedReminderId, state.trackedDoses.first().reminderId)

        trackViewModel.markAllMissedAsTaken()

        withTimeout(3000) {
            while (reminderDao.getReminderById(expectedReminderId)?.status != ReminderStatus.TAKEN) {
                delay(10)
            }
        }
        val savedReminder = reminderDao.getReminderById(expectedReminderId)
        assertNotNull(savedReminder)
        assertEquals(ReminderStatus.TAKEN, savedReminder?.status)
        assertEquals(secondPatientId, savedReminder?.patientId)
        assertNotEquals(firstPatientId, savedReminder?.patientId)
    }

    @Test
    fun homeAndTrack_whenPrescriptionPatientIdIsNull_createdRemindersHaveNullPatientId() = runBlocking {
        val today = LocalDate.now()
        val todayIso = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val pastDate = today.minusDays(1)
        val pastDateIso = pastDate.format(DateTimeFormatter.ISO_LOCAL_DATE)

        val homeScheduleId = seedPrescription(
            patientId = null,
            medicineName = "ভিটামিন সি",
            date = today,
            durationDays = 5
        )
        val trackScheduleId = seedPrescription(
            patientId = null,
            medicineName = "জিন্ট",
            date = pastDate,
            durationDays = 0
        )

        val homeViewModel = HomeViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            themePreferences = themePreferences,
            activePatientRepository = null
        )

        val homeState = homeViewModel.uiState.first { ui ->
            ui.todayScheduleInfoList.any { it.schedule.id == homeScheduleId }
        }
        val homeReminderId = homeState.todayScheduleInfoList
            .first { it.schedule.id == homeScheduleId }
            .reminder!!.id
        assertEquals(ReminderIdGenerator.generate(homeScheduleId, todayIso), homeReminderId)
        assertNull(reminderDao.getReminderById(homeReminderId))

        homeViewModel.markAsTaken(homeReminderId)
        withTimeout(3000) {
            while (reminderDao.getReminderById(homeReminderId)?.status != ReminderStatus.TAKEN) {
                delay(10)
            }
        }
        val homeSaved = reminderDao.getReminderById(homeReminderId)
        assertNotNull(homeSaved)
        assertNull(homeSaved?.patientId)

        val trackViewModel = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            themePreferences = themePreferences,
            activePatientRepository = null
        )
        trackViewModel.selectDate(pastDate)

        val trackState = trackViewModel.uiState.first { ui ->
            !ui.isLoading && ui.selectedDate == pastDate &&
                ui.trackedDoses.any { it.schedule.id == trackScheduleId }
        }
        val trackDoseItem = trackState.trackedDoses.first { it.schedule.id == trackScheduleId }
        assertNull(trackDoseItem.reminderId)

        val trackReminderId = ReminderIdGenerator.generate(trackScheduleId, pastDateIso)
        assertNull(reminderDao.getReminderById(trackReminderId))

        trackViewModel.markAsTaken(trackDoseItem)
        withTimeout(3000) {
            while (reminderDao.getReminderById(trackReminderId)?.status != ReminderStatus.TAKEN) {
                delay(10)
            }
        }
        val trackSaved = reminderDao.getReminderById(trackReminderId)
        assertNotNull(trackSaved)
        assertNull(trackSaved?.patientId)
    }

    @Test
    fun homeAndTrack_whenReminderRowAlreadyExists_markAsTakenAndMissedPreserveExistingPatientId() = runBlocking {
        val firstPatientId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val secondPatientId = patientDao.insertPatient(
            PatientEntity(name = "রহিমা বেগম", relation = "দাদি", createdAt = 2000L)
        )

        val today = LocalDate.now()
        val todayIso = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val pastDate = today.minusDays(2)
        val pastDateIso = pastDate.format(DateTimeFormatter.ISO_LOCAL_DATE)

        val homeTakeScheduleId = seedPrescription(
            patientId = secondPatientId,
            medicineName = "নাপা",
            date = today,
            slot = DoseSlot.MORNING,
            time = "08:00"
        )
        val homeMissScheduleId = seedPrescription(
            patientId = secondPatientId,
            medicineName = "ফ্লুক্লক্স",
            date = today,
            slot = DoseSlot.NOON,
            time = "14:00"
        )
        val trackScheduleId = seedPrescription(
            patientId = secondPatientId,
            medicineName = "সেকলো",
            date = pastDate,
            durationDays = 1,
            slot = DoseSlot.MORNING,
            time = "08:00"
        )

        // Pre-existing DB rows deliberately carry firstPatientId (different from prescription's secondPatientId)
        val homeTakeReminderId = ReminderIdGenerator.generate(homeTakeScheduleId, todayIso)
        reminderDao.insertReminder(
            ReminderEntity(
                id = homeTakeReminderId,
                doseScheduleId = homeTakeScheduleId,
                scheduledAt = "${todayIso}T08:00:00",
                status = ReminderStatus.PENDING,
                patientId = firstPatientId
            )
        )

        val homeMissReminderId = ReminderIdGenerator.generate(homeMissScheduleId, todayIso)
        reminderDao.insertReminder(
            ReminderEntity(
                id = homeMissReminderId,
                doseScheduleId = homeMissScheduleId,
                scheduledAt = "${todayIso}T14:00:00",
                status = ReminderStatus.PENDING,
                patientId = firstPatientId
            )
        )

        val trackReminderId = ReminderIdGenerator.generate(trackScheduleId, pastDateIso)
        reminderDao.insertReminder(
            ReminderEntity(
                id = trackReminderId,
                doseScheduleId = trackScheduleId,
                scheduledAt = "${pastDateIso}T08:00:00",
                status = ReminderStatus.MISSED,
                patientId = firstPatientId
            )
        )

        assertTrue(activePatientRepository.setActivePatient(secondPatientId))

        val homeViewModel = HomeViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            themePreferences = themePreferences,
            activePatientRepository = activePatientRepository
        )
        homeViewModel.uiState.first { ui ->
            ui.todayScheduleInfoList.any { it.schedule.id == homeTakeScheduleId } &&
                ui.todayScheduleInfoList.any { it.schedule.id == homeMissScheduleId }
        }

        homeViewModel.markAsTaken(homeTakeReminderId)
        homeViewModel.markAsMissed(homeMissReminderId, MissReason.FORGOTTEN)

        withTimeout(3000) {
            while (
                reminderDao.getReminderById(homeTakeReminderId)?.status != ReminderStatus.TAKEN ||
                reminderDao.getReminderById(homeMissReminderId)?.status != ReminderStatus.MISSED
            ) {
                delay(10)
            }
        }
        assertEquals(firstPatientId, reminderDao.getReminderById(homeTakeReminderId)?.patientId)
        assertEquals(firstPatientId, reminderDao.getReminderById(homeMissReminderId)?.patientId)

        val trackViewModel = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            themePreferences = themePreferences,
            activePatientRepository = activePatientRepository
        )
        trackViewModel.selectDate(pastDate)

        val trackState = trackViewModel.uiState.first { ui ->
            !ui.isLoading && ui.selectedDate == pastDate &&
                ui.trackedDoses.any { it.schedule.id == trackScheduleId }
        }
        val trackDoseItem = trackState.trackedDoses.first { it.schedule.id == trackScheduleId }
        assertEquals(trackReminderId, trackDoseItem.reminderId)

        trackViewModel.markAsTaken(trackDoseItem)
        withTimeout(3000) {
            while (reminderDao.getReminderById(trackReminderId)?.status != ReminderStatus.TAKEN) {
                delay(10)
            }
        }
        assertEquals(firstPatientId, reminderDao.getReminderById(trackReminderId)?.patientId)
    }
}
