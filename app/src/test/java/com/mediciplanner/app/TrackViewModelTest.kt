package com.mediciplanner.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.dao.PrescriptionDao
import com.mediciplanner.app.data.local.dao.ReminderDao
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.local.entity.ReminderEntity
import com.mediciplanner.app.data.local.entity.ReminderStatus
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.data.util.ReminderIdGenerator
import com.mediciplanner.app.ui.screens.track.TrackViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TrackViewModelTest {

    private lateinit var database: MediciDatabase
    private lateinit var prescriptionDao: PrescriptionDao
    private lateinit var reminderDao: ReminderDao
    private lateinit var prescriptionRepository: PrescriptionRepository
    private lateinit var reminderRepository: ReminderRepository
    private lateinit var viewModel: TrackViewModel
    private val createdViewModels = mutableListOf<ViewModel>()

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        createdViewModels.clear()
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        prescriptionDao = database.prescriptionDao()
        reminderDao = database.reminderDao()
        prescriptionRepository = PrescriptionRepository(prescriptionDao)
        reminderRepository = ReminderRepository(reminderDao)
        viewModel = TrackViewModel(prescriptionRepository, reminderRepository)
        createdViewModels.add(viewModel)
    }

    @After
    fun tearDown() = kotlinx.coroutines.runBlocking {
        createdViewModels.forEach { vm ->
            vm.viewModelScope.cancel()
            vm.viewModelScope.coroutineContext[Job]?.join()
        }
        createdViewModels.clear()
        Dispatchers.resetMain()
        database.close()
    }

    @Test
    fun testSelectDateUpdatesState() = runTest {
        val targetDate = LocalDate.now().minusDays(2)
        viewModel.selectDate(targetDate)

        assertEquals(targetDate, viewModel.selectedDate.value)
    }

    @Test
    fun testTrackScreenMissedAndTakenFlow() = runTest {
        val today = LocalDate.now()
        val todayIso = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val nowIso = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        val prescId = UUID.randomUUID().toString()

        val prescription = PrescriptionEntity(
            id = prescId,
            date = todayIso,
            doctorName = "ডা. জামান",
            location = "ঢাকা",
            createdAt = nowIso
        )
        prescriptionDao.insertPrescription(prescription)

        val medId = UUID.randomUUID().toString()
        val medicine = MedicineEntity(
            id = medId,
            prescriptionId = prescId,
            name = "প্যারাসিটামল",
            type = MedicineType.TABLET,
            strength = 500.0,
            strengthUnit = "mg",
            durationDays = 7,
            foodRule = FoodRule.AFTER,
            createdAt = nowIso
        )
        prescriptionDao.insertMedicine(medicine)

        val schedId1 = UUID.randomUUID().toString()
        val sched1 = DoseScheduleEntity(
            id = schedId1,
            medicineId = medId,
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = 1.0,
            doseUnit = "টি"
        )
        val schedId2 = UUID.randomUUID().toString()
        val sched2 = DoseScheduleEntity(
            id = schedId2,
            medicineId = medId,
            slot = DoseSlot.NIGHT,
            time = "22:00",
            doseAmount = 1.0,
            doseUnit = "টি"
        )
        prescriptionDao.insertDoseSchedule(sched1)
        prescriptionDao.insertDoseSchedule(sched2)

        // Add a reminder with MISSED status for morning
        val remId1 = UUID.randomUUID().toString()
        reminderDao.insertReminder(
            ReminderEntity(
                id = remId1,
                doseScheduleId = schedId1,
                scheduledAt = "${todayIso}T08:00:00",
                status = ReminderStatus.MISSED
            )
        )

        // Add a reminder with TAKEN status for night
        val remId2 = UUID.randomUUID().toString()
        reminderDao.insertReminder(
            ReminderEntity(
                id = remId2,
                doseScheduleId = schedId2,
                scheduledAt = "${todayIso}T22:00:00",
                status = ReminderStatus.TAKEN,
                takenAt = "${todayIso}T22:05:00"
            )
        )

        val state = viewModel.uiState.first { !it.isLoading && it.trackedDoses.isNotEmpty() }

        assertEquals(2, state.totalDosesForDate)
        assertEquals(1, state.completedDosesForDate)
        assertEquals(1, state.missedCount)
        assertTrue(state.missedMedicinesGroupedBySlot.containsKey(DoseSlot.MORNING.name))
        assertEquals("প্যারাসিটামল", state.missedMedicinesGroupedBySlot[DoseSlot.MORNING.name]?.first()?.name)

        // Verify groupedHistory contains MORNING and NIGHT in proper order
        assertTrue(state.groupedHistory.containsKey(DoseSlot.MORNING))
        assertTrue(state.groupedHistory.containsKey(DoseSlot.NIGHT))
        val keysList = state.groupedHistory.keys.toList()
        assertEquals(listOf(DoseSlot.MORNING, DoseSlot.NIGHT), keysList)
        assertEquals(1, state.groupedHistory[DoseSlot.MORNING]?.size)
        assertEquals(1, state.groupedHistory[DoseSlot.NIGHT]?.size)

        // Test markAllMissedAsTaken()
        viewModel.markAllMissedAsTaken()

        val updatedState = viewModel.uiState.first { it.missedCount == 0 }
        assertEquals(0, updatedState.missedCount)
        assertEquals(2, updatedState.completedDosesForDate)
    }

    @Test
    fun testDateStripIncludesPastAndFutureDates() = runTest {
        val today = LocalDate.now()
        val state = viewModel.uiState.first { !it.isLoading }

        assertEquals(14, state.dateStripDates.size)
        assertEquals(today.minusDays(7), state.dateStripDates.first())
        assertEquals(today.plusDays(6), state.dateStripDates.last())
        assertTrue(state.dateStripDates.contains(today))
        assertTrue(state.dateStripDates.contains(today.plusDays(1)))
        assertTrue(state.dateStripDates.contains(today.plusDays(6)))
    }

    @Test
    fun testSelectFutureDateLoadsScheduledMedicines() = runTest {
        val today = LocalDate.now()
        val todayIso = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val nowIso = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        val prescId = UUID.randomUUID().toString()

        prescriptionDao.insertPrescription(
            PrescriptionEntity(
                id = prescId,
                date = todayIso,
                doctorName = "ডা. করিম",
                location = "ঢাকা",
                createdAt = nowIso
            )
        )

        val medId = UUID.randomUUID().toString()
        prescriptionDao.insertMedicine(
            MedicineEntity(
                id = medId,
                prescriptionId = prescId,
                name = "নাপা এক্সট্রা",
                type = MedicineType.TABLET,
                strength = 500.0,
                strengthUnit = "mg",
                durationDays = 5,
                foodRule = FoodRule.AFTER,
                createdAt = nowIso
            )
        )

        prescriptionDao.insertDoseSchedule(
            DoseScheduleEntity(
                id = UUID.randomUUID().toString(),
                medicineId = medId,
                slot = DoseSlot.MORNING,
                time = "08:00",
                doseAmount = 1.0,
                doseUnit = "টি"
            )
        )

        val futureDate = today.plusDays(3)
        viewModel.selectDate(futureDate)

        val futureState = viewModel.uiState.first {
            !it.isLoading && it.selectedDate == futureDate && it.trackedDoses.isNotEmpty()
        }
        assertEquals(1, futureState.totalDosesForDate)
        assertEquals(0, futureState.missedCount)
        assertEquals(ReminderStatus.PENDING, futureState.trackedDoses.first().status)
        assertEquals("নাপা এক্সট্রা", futureState.trackedDoses.first().medicine.name)
    }

    @Test
    fun resolvedStatus_neverBecomesMissedWithoutDbRow_onTodayPastAndFuture() = runTest {
        val fixedToday = LocalDate.of(2026, 12, 10)
        // Late at night: well past 08:00 + 30 min, yet no DB MISSED row exists
        val fixedNow = LocalDateTime.of(fixedToday, LocalTime.of(23, 30))
        val pastPrescDate = fixedToday.minusDays(5)
        val pastPrescIso = pastPrescDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val prescId = UUID.randomUUID().toString()
        val medId = UUID.randomUUID().toString()
        val schedId = UUID.randomUUID().toString()

        prescriptionDao.insertPrescription(
            PrescriptionEntity(
                id = prescId,
                date = pastPrescIso,
                doctorName = "ডা. রহমান",
                createdAt = "${pastPrescIso}T08:00:00"
            )
        )
        prescriptionDao.insertMedicine(
            MedicineEntity(
                id = medId,
                prescriptionId = prescId,
                name = "অ্যামোক্সিসিলিন",
                type = MedicineType.CAPSULE,
                strength = 500.0,
                strengthUnit = "mg",
                durationDays = 14,
                foodRule = FoodRule.AFTER,
                createdAt = "${pastPrescIso}T08:00:00"
            )
        )
        prescriptionDao.insertDoseSchedule(
            DoseScheduleEntity(
                id = schedId,
                medicineId = medId,
                slot = DoseSlot.MORNING,
                time = "08:00",
                doseAmount = 1.0,
                doseUnit = "টি"
            )
        )

        val vm = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            nowProvider = { fixedNow }
        ).also { createdViewModels.add(it) }

        // Today (without DB MISSED row) -> PENDING, missedCount = 0
        val todayState = vm.uiState.first {
            !it.isLoading && it.selectedDate == fixedToday && it.trackedDoses.size == 1
        }
        assertEquals(ReminderStatus.PENDING, todayState.trackedDoses.first().status)
        assertEquals(0, todayState.missedCount)
        assertTrue(todayState.missedDoseItemsGroupedBySlot.isEmpty())

        // Past date (without DB MISSED row) -> PENDING, missedCount = 0
        val pastTarget = fixedToday.minusDays(2)
        vm.selectDate(pastTarget)
        val pastState = vm.uiState.first {
            !it.isLoading && it.selectedDate == pastTarget && it.trackedDoses.size == 1
        }
        assertEquals(ReminderStatus.PENDING, pastState.trackedDoses.first().status)
        assertEquals(0, pastState.missedCount)

        // Future date -> PENDING, missedCount = 0
        val futureTarget = fixedToday.plusDays(2)
        vm.selectDate(futureTarget)
        val futureState = vm.uiState.first {
            !it.isLoading && it.selectedDate == futureTarget && it.trackedDoses.size == 1
        }
        assertEquals(ReminderStatus.PENDING, futureState.trackedDoses.first().status)
        assertEquals(0, futureState.missedCount)
    }

    @Test
    fun nullDurationDays_isTreatedAsOngoingWithNo30DayCutoff() = runTest {
        val fixedToday = LocalDate.of(2026, 12, 10)
        val oldPrescDate = fixedToday.minusDays(45)
        val oldPrescIso = oldPrescDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val prescId = UUID.randomUUID().toString()
        val ongoingMedId = UUID.randomUUID().toString()
        val finiteMedId = UUID.randomUUID().toString()

        prescriptionDao.insertPrescription(
            PrescriptionEntity(
                id = prescId,
                date = oldPrescIso,
                doctorName = "ডা. নাসরিন",
                createdAt = "${oldPrescIso}T09:00:00"
            )
        )
        prescriptionDao.insertMedicine(
            MedicineEntity(
                id = ongoingMedId,
                prescriptionId = prescId,
                name = "মেটফরমিন",
                type = MedicineType.TABLET,
                strength = 500.0,
                strengthUnit = "mg",
                durationDays = null,
                foodRule = FoodRule.AFTER,
                createdAt = "${oldPrescIso}T09:00:00"
            )
        )
        prescriptionDao.insertMedicine(
            MedicineEntity(
                id = finiteMedId,
                prescriptionId = prescId,
                name = "এজিথ্রোমাইসিন",
                type = MedicineType.TABLET,
                strength = 500.0,
                strengthUnit = "mg",
                durationDays = 30,
                foodRule = FoodRule.AFTER,
                createdAt = "${oldPrescIso}T09:00:00"
            )
        )
        prescriptionDao.insertDoseSchedule(
            DoseScheduleEntity(
                id = "ongoing-sched",
                medicineId = ongoingMedId,
                slot = DoseSlot.MORNING,
                time = "08:00",
                doseAmount = 1.0,
                doseUnit = "টি"
            )
        )
        prescriptionDao.insertDoseSchedule(
            DoseScheduleEntity(
                id = "finite-sched",
                medicineId = finiteMedId,
                slot = DoseSlot.MORNING,
                time = "08:00",
                doseAmount = 1.0,
                doseUnit = "টি"
            )
        )

        val vm = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            nowProvider = { LocalDateTime.of(fixedToday, LocalTime.of(8, 0)) }
        ).also { createdViewModels.add(it) }

        val todayState = vm.uiState.first {
            !it.isLoading && it.selectedDate == fixedToday && it.trackedDoses.isNotEmpty()
        }
        assertEquals(listOf("মেটফরমিন"), todayState.trackedDoses.map { it.medicine.name })

        val futureDate = fixedToday.plusDays(4)
        vm.selectDate(futureDate)
        val futureState = vm.uiState.first {
            !it.isLoading && it.selectedDate == futureDate && it.trackedDoses.isNotEmpty()
        }
        assertEquals(listOf("মেটফরমিন"), futureState.trackedDoses.map { it.medicine.name })
    }

    @Test
    fun nonHHmmTimeFormats_parseSameAsHomeForSlotEnableSortingAndMarkAsTaken() = kotlinx.coroutines.runBlocking {
        val fixedToday = LocalDate.of(2026, 12, 10)
        val todayIso = fixedToday.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val prescId = UUID.randomUUID().toString()
        val medId = UUID.randomUUID().toString()

        prescriptionDao.insertPrescription(
            PrescriptionEntity(
                id = prescId,
                date = todayIso,
                doctorName = "ডা. ফাহিম",
                createdAt = "${todayIso}T07:00:00"
            )
        )
        prescriptionDao.insertMedicine(
            MedicineEntity(
                id = medId,
                prescriptionId = prescId,
                name = "লসারটান",
                type = MedicineType.TABLET,
                strength = 50.0,
                strengthUnit = "mg",
                durationDays = 10,
                foodRule = FoodRule.AFTER,
                createdAt = "${todayIso}T07:00:00"
            )
        )
        // Non-HH:mm formats: 12-hour AM/PM and HH:mm:ss
        prescriptionDao.insertDoseSchedule(
            DoseScheduleEntity(
                id = "sched-seconds",
                medicineId = medId,
                slot = DoseSlot.CUSTOM,
                time = "19:30:00",
                doseAmount = 1.0,
                doseUnit = "টি"
            )
        )
        prescriptionDao.insertDoseSchedule(
            DoseScheduleEntity(
                id = "sched-pm",
                medicineId = medId,
                slot = DoseSlot.CUSTOM,
                time = "02:30 PM",
                doseAmount = 1.0,
                doseUnit = "টি"
            )
        )
        prescriptionDao.insertDoseSchedule(
            DoseScheduleEntity(
                id = "sched-am",
                medicineId = medId,
                slot = DoseSlot.MORNING,
                time = "08:00 AM",
                doseAmount = 1.0,
                doseUnit = "টি"
            )
        )

        // At 14:00 (2:00 PM):
        // - MORNING ("08:00 AM"): disabled (outside 05:30-11:00)
        // - CUSTOM ("02:30 PM"): enabled (from 14:00 = 14:30 - 30 min)
        // - CUSTOM ("19:30:00"): disabled (before 19:00)
        val vm = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            nowProvider = { LocalDateTime.of(fixedToday, LocalTime.of(14, 0)) }
        ).also { createdViewModels.add(it) }

        val state = withTimeout(5000) {
            vm.uiState.first { !it.isLoading && it.trackedDoses.size == 3 }
        }

        // Sorted chronologically: 08:00 AM -> 02:30 PM -> 19:30:00
        assertEquals(
            listOf("sched-am", "sched-pm", "sched-seconds"),
            state.trackedDoses.map { it.schedule.id }
        )

        val byId = state.trackedDoses.associateBy { it.schedule.id }
        assertFalse(byId.getValue("sched-am").isSlotActive)
        assertTrue(byId.getValue("sched-pm").isSlotActive)
        assertFalse(byId.getValue("sched-seconds").isSlotActive)

        // Marking "02:30 PM" as taken produces valid ISO scheduledAt (2026-12-10T14:30:00), not malformed "...T02:30 PM:00"
        val pmDose = byId.getValue("sched-pm")
        vm.markAsTaken(pmDose)
        val savedPmReminder = withTimeout(5000) {
            reminderDao.getAllReminders().first { list ->
                list.any { it.doseScheduleId == "sched-pm" && it.status == ReminderStatus.TAKEN && it.takenAt != null }
            }.first { it.doseScheduleId == "sched-pm" }
        }
        assertEquals("${todayIso}T14:30:00", savedPmReminder.scheduledAt)

        // takenAt is the real clock time of the tap (injected "now" = 14:00), never the scheduled time.
        val clockNow = LocalDateTime.of(fixedToday, LocalTime.of(14, 0))
        assertEquals(clockNow, LocalDateTime.parse(savedPmReminder.takenAt))

        // A slot whose window already passed (08:00 AM at 14:00) is "past" (not "not yet") and can still be
        // logged late: the record keeps the 08:00 schedule and stores the real tap time as takenAt.
        val amDose = byId.getValue("sched-am")
        assertTrue(amDose.isSlotPast)
        assertFalse(byId.getValue("sched-pm").isSlotPast)
        assertFalse(byId.getValue("sched-seconds").isSlotPast)
        vm.markAsTaken(amDose)
        val savedAmReminder = withTimeout(5000) {
            reminderDao.getAllReminders().first { list ->
                list.any { it.doseScheduleId == "sched-am" && it.status == ReminderStatus.TAKEN && it.takenAt != null }
            }.first { it.doseScheduleId == "sched-am" }
        }
        assertEquals("${todayIso}T08:00:00", savedAmReminder.scheduledAt)
        assertEquals(clockNow, LocalDateTime.parse(savedAmReminder.takenAt))
    }

    @Test
    fun futureDate_forcesPendingEvenWithStaleDbStatus_andComputesDateFlags() = kotlinx.coroutines.runBlocking {
        val fixedToday = LocalDate.of(2026, 12, 10)
        val pastDate = fixedToday.minusDays(1)
        val futureDate = fixedToday.plusDays(1)
        val prescId = UUID.randomUUID().toString()
        val medId = UUID.randomUUID().toString()
        val schedId = "sched-date-flags"

        prescriptionDao.insertPrescription(
            PrescriptionEntity(
                id = prescId,
                date = pastDate.format(DateTimeFormatter.ISO_LOCAL_DATE),
                doctorName = "ডা. নাফিসা",
                createdAt = "${pastDate}T08:00:00"
            )
        )
        prescriptionDao.insertMedicine(
            MedicineEntity(
                id = medId,
                prescriptionId = prescId,
                name = "নাপা",
                type = MedicineType.TABLET,
                durationDays = 5,
                foodRule = FoodRule.AFTER,
                createdAt = "${pastDate}T08:00:00"
            )
        )
        prescriptionDao.insertDoseSchedule(
            DoseScheduleEntity(
                id = schedId,
                medicineId = medId,
                slot = DoseSlot.MORNING,
                time = "08:00",
                doseAmount = 1.0,
                doseUnit = "টি"
            )
        )
        // Stale MISSED row on future date and MISSED row on past date
        reminderDao.insertReminder(
            ReminderEntity(
                id = "rem-future-stale",
                doseScheduleId = schedId,
                scheduledAt = "${futureDate}T08:00:00",
                status = ReminderStatus.MISSED
            )
        )
        reminderDao.insertReminder(
            ReminderEntity(
                id = "rem-past-missed",
                doseScheduleId = schedId,
                scheduledAt = "${pastDate}T08:00:00",
                status = ReminderStatus.MISSED
            )
        )

        val vm = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            nowProvider = { LocalDateTime.of(fixedToday, LocalTime.of(9, 0)) }
        ).also { createdViewModels.add(it) }

        val todayState = vm.uiState.first {
            !it.isLoading && it.selectedDate == fixedToday && it.trackedDoses.size == 1
        }
        assertFalse(todayState.isFutureDate)
        assertFalse(todayState.isPastDate)
        assertEquals(1, todayState.pendingDosesForDate)

        vm.selectDate(pastDate)
        val pastState = vm.uiState.first {
            !it.isLoading && it.selectedDate == pastDate && it.trackedDoses.size == 1
        }
        assertTrue(pastState.isPastDate)
        assertFalse(pastState.isFutureDate)
        assertEquals(1, pastState.missedCount)
        assertEquals(0, pastState.pendingDosesForDate)

        vm.selectDate(futureDate)
        val futureState = vm.uiState.first {
            !it.isLoading && it.selectedDate == futureDate && it.trackedDoses.size == 1
        }
        assertTrue(futureState.isFutureDate)
        assertFalse(futureState.isPastDate)
        assertEquals(0, futureState.missedCount)
        assertEquals(1, futureState.pendingDosesForDate)
        assertEquals(ReminderStatus.PENDING, futureState.trackedDoses.first().status)
    }

    @Test
    fun hasAnyScheduledMedicine_excludesAsNeeded_andIgnoresSelectedDate() = kotlinx.coroutines.runBlocking {
        val fixedToday = LocalDate.of(2026, 12, 10)
        val pastEmptyDate = fixedToday.minusDays(5)
        val vm = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            nowProvider = { LocalDateTime.of(fixedToday, LocalTime.of(9, 0)) }
        ).also { createdViewModels.add(it) }

        val initial = vm.uiState.first { !it.isLoading }
        assertFalse(initial.hasAnyScheduledMedicine)

        // Add only an as-needed medicine -> hasAnyScheduledMedicine must stay false
        val asNeededPresc = PrescriptionEntity(
            id = "pres-prn-only",
            date = fixedToday.toString(),
            doctorName = "ডা. করিম",
            createdAt = "${fixedToday}T07:00:00"
        )
        val asNeededMed = MedicineEntity(
            id = "med-prn-only",
            prescriptionId = asNeededPresc.id,
            name = "প্যারাসিটামল",
            type = MedicineType.TABLET,
            strength = 500.0,
            strengthUnit = "mg",
            durationDays = null,
            foodRule = FoodRule.AFTER,
            isAsNeeded = true,
            createdAt = "${fixedToday}T07:00:00"
        )
        prescriptionDao.insertPrescription(asNeededPresc)
        prescriptionDao.insertMedicine(asNeededMed)

        val prnOnlyState = vm.uiState.first { !it.isLoading && it.selectedDate == fixedToday }
        assertFalse(prnOnlyState.hasAnyScheduledMedicine)
        assertEquals(0, prnOnlyState.totalDosesForDate)

        // Non-PRN medicine without doseSchedules -> hasAnyScheduledMedicine must stay false
        val schedPresc = PrescriptionEntity(
            id = "pres-sched-today",
            date = fixedToday.toString(),
            doctorName = "ডা. রহমান",
            createdAt = "${fixedToday}T08:00:00"
        )
        val schedMedNoSchedules = MedicineEntity(
            id = "med-sched-no-schedules",
            prescriptionId = schedPresc.id,
            name = "সেফিক্সিম",
            type = MedicineType.CAPSULE,
            strength = 200.0,
            strengthUnit = "mg",
            durationDays = 5,
            foodRule = FoodRule.AFTER,
            isAsNeeded = false,
            createdAt = "${fixedToday}T08:00:00"
        )
        prescriptionDao.insertPrescription(schedPresc)
        prescriptionDao.insertMedicine(schedMedNoSchedules)

        val noSchedulesState = vm.uiState.first { !it.isLoading && it.selectedDate == fixedToday }
        assertFalse(noSchedulesState.hasAnyScheduledMedicine)

        // Non-PRN medicine with doseSchedule but unparseable prescription date/createdAt -> still false
        val unparseablePresc = PrescriptionEntity(
            id = "pres-unparseable-sched",
            date = "not-a-date",
            doctorName = "ডা. পরীক্ষা",
            createdAt = "also-invalid"
        )
        val unparseableMed = MedicineEntity(
            id = "med-unparseable-sched",
            prescriptionId = unparseablePresc.id,
            name = "অবৈধ তারিখ ওষুধ",
            type = MedicineType.TABLET,
            strength = 500.0,
            strengthUnit = "mg",
            durationDays = 5,
            foodRule = FoodRule.AFTER,
            isAsNeeded = false,
            createdAt = "also-invalid"
        )
        val unparseableSched = DoseScheduleEntity(
            id = "sched-unparseable",
            medicineId = unparseableMed.id,
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = 1.0,
            doseUnit = "টি"
        )
        prescriptionRepository.saveFullPrescription(unparseablePresc, listOf(unparseableMed), listOf(unparseableSched))

        val unparseableState = vm.uiState.first { !it.isLoading && it.selectedDate == fixedToday }
        assertFalse(unparseableState.hasAnyScheduledMedicine)

        // Add a scheduled medicine with a doseSchedule and parseable date, then select an empty past date -> true
        val schedMed = MedicineEntity(
            id = "med-sched-today",
            prescriptionId = schedPresc.id,
            name = "ওমিপ্রাজল",
            type = MedicineType.CAPSULE,
            strength = 20.0,
            strengthUnit = "mg",
            durationDays = 5,
            foodRule = FoodRule.AFTER,
            isAsNeeded = false,
            createdAt = "${fixedToday}T08:00:00"
        )
        val sched = DoseScheduleEntity(
            id = "sched-today",
            medicineId = schedMed.id,
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = 1.0,
            doseUnit = "টি"
        )
        prescriptionDao.insertMedicine(schedMed)
        prescriptionDao.insertDoseSchedule(sched)

        vm.selectDate(pastEmptyDate)
        val pastEmptyState = vm.uiState.first {
            !it.isLoading && it.selectedDate == pastEmptyDate && it.hasAnyScheduledMedicine
        }
        assertTrue(pastEmptyState.hasAnyScheduledMedicine)
        assertEquals(0, pastEmptyState.totalDosesForDate)
    }

    @Test
    fun unparseablePrescriptionDate_fallsBackToCreatedAt_andSkipsWhenBothUnparseable() = kotlinx.coroutines.runBlocking {
        val fixedToday = LocalDate.of(2026, 12, 10)
        val otherDate = fixedToday.plusDays(4)

        // Both date and createdAt unparseable -> skipped instead of active on every date
        val badPresc = PrescriptionEntity(
            id = "pres-bad-date",
            date = "not-a-date",
            doctorName = "ডা. পরীক্ষা",
            createdAt = "also-invalid"
        )
        val badMed = MedicineEntity(
            id = "med-bad-date",
            prescriptionId = badPresc.id,
            name = "অবৈধ তারিখ ওষুধ",
            type = MedicineType.TABLET,
            strength = 500.0,
            strengthUnit = "mg",
            durationDays = 5,
            foodRule = FoodRule.AFTER,
            createdAt = "also-invalid"
        )
        val badSched = DoseScheduleEntity(
            id = "sched-bad-date",
            medicineId = badMed.id,
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = 1.0,
            doseUnit = "টি"
        )
        prescriptionRepository.saveFullPrescription(badPresc, listOf(badMed), listOf(badSched))

        // date unparseable, createdAt valid -> falls back to createdAt
        val fallbackPresc = PrescriptionEntity(
            id = "pres-fallback-date",
            date = "garbage-date",
            doctorName = "ডা. ফলব্যাক",
            createdAt = "${fixedToday}T07:00:00"
        )
        val fallbackMed = MedicineEntity(
            id = "med-fallback-date",
            prescriptionId = fallbackPresc.id,
            name = "ফলব্যাক ওষুধ",
            type = MedicineType.CAPSULE,
            strength = 20.0,
            strengthUnit = "mg",
            durationDays = 1,
            foodRule = FoodRule.AFTER,
            createdAt = "${fixedToday}T07:00:00"
        )
        val fallbackSched = DoseScheduleEntity(
            id = "sched-fallback-date",
            medicineId = fallbackMed.id,
            slot = DoseSlot.NIGHT,
            time = "21:00",
            doseAmount = 1.0,
            doseUnit = "টি"
        )
        prescriptionRepository.saveFullPrescription(fallbackPresc, listOf(fallbackMed), listOf(fallbackSched))

        val vm = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            nowProvider = { LocalDateTime.of(fixedToday, LocalTime.of(9, 0)) }
        ).also { createdViewModels.add(it) }

        val todayState = vm.uiState.first { !it.isLoading && it.selectedDate == fixedToday && it.trackedDoses.isNotEmpty() }
        assertEquals(listOf("sched-fallback-date"), todayState.trackedDoses.map { it.schedule.id })

        vm.selectDate(otherDate)
        val otherState = vm.uiState.first { !it.isLoading && it.selectedDate == otherDate }
        assertTrue(otherState.trackedDoses.isEmpty())
    }

    @Test
    fun markAsTaken_doubleTapAndStalePendingItem_decrementsStockOnlyOnce() = kotlinx.coroutines.runBlocking {
        val fixedToday = LocalDate.of(2026, 12, 10)
        val todayIso = fixedToday.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val presc = PrescriptionEntity(
            id = "pres-bug06-take",
            date = todayIso,
            doctorName = "ডা. হাসান",
            createdAt = "${todayIso}T07:00:00"
        )
        val med = MedicineEntity(
            id = "med-bug06-take",
            prescriptionId = presc.id,
            name = "প্যারাসিটামল",
            type = MedicineType.TABLET,
            strength = 500.0,
            strengthUnit = "mg",
            durationDays = 5,
            foodRule = FoodRule.AFTER,
            stockCount = 10,
            initialStock = 10,
            createdAt = "${todayIso}T07:00:00"
        )
        val sched = DoseScheduleEntity(
            id = "sched-bug06-take",
            medicineId = med.id,
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = 1.0,
            doseUnit = "টি"
        )
        prescriptionRepository.saveFullPrescription(presc, listOf(med), listOf(sched))

        val vm = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            nowProvider = { LocalDateTime.of(fixedToday, LocalTime.of(8, 15)) }
        ).also { createdViewModels.add(it) }

        val state = withTimeout(5_000) {
            vm.uiState.first { !it.isLoading && it.trackedDoses.size == 1 }
        }
        val stalePendingDose = state.trackedDoses.first()
        assertEquals(ReminderStatus.PENDING, stalePendingDose.status)

        // Rapid double-tap on the same stale PENDING item
        vm.markAsTaken(stalePendingDose)
        vm.markAsTaken(stalePendingDose)

        val expectedRemId = ReminderIdGenerator.generate(sched.id, todayIso)
        withTimeout(5_000) {
            reminderDao.getAllReminders().first { list ->
                list.any { it.id == expectedRemId && it.status == ReminderStatus.TAKEN }
            }
        }
        // Stock is written after the status, so wait for it instead of reading immediately.
        withTimeout(5_000) {
            while (prescriptionDao.getMedicineById(med.id)?.stockCount != 9) kotlinx.coroutines.delay(10)
        }
        // Read takenAt only after the whole save has finished.
        val firstSaved = reminderDao.getReminderById(expectedRemId)!!
        assertTrue(firstSaved.takenAt != null)

        // Simulate a stale UI item (reminderId = null, status = PENDING) after DB is already TAKEN
        vm.markAsTaken(stalePendingDose)
        withTimeout(5_000) {
            kotlinx.coroutines.delay(50)
        }
        assertEquals(9, prescriptionDao.getMedicineById(med.id)?.stockCount)
        assertEquals(firstSaved.takenAt, reminderDao.getReminderById(expectedRemId)?.takenAt)
    }

    @Test
    fun markAllMissedAsTaken_doubleTapAndAlreadyTakenInDb_decrementsStockOnlyOnce() = kotlinx.coroutines.runBlocking {
        val fixedToday = LocalDate.of(2026, 12, 10)
        val todayIso = fixedToday.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val presc = PrescriptionEntity(
            id = "pres-bug06-all",
            date = todayIso,
            doctorName = "ডা. করিম",
            createdAt = "${todayIso}T06:00:00"
        )
        val med = MedicineEntity(
            id = "med-bug06-all",
            prescriptionId = presc.id,
            name = "ওমিপ্রাজল",
            type = MedicineType.CAPSULE,
            strength = 20.0,
            strengthUnit = "mg",
            durationDays = 5,
            foodRule = FoodRule.BEFORE,
            stockCount = 10,
            initialStock = 10,
            createdAt = "${todayIso}T06:00:00"
        )
        val sched1 = DoseScheduleEntity(
            id = "sched-bug06-all-1",
            medicineId = med.id,
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = 1.0,
            doseUnit = "টি"
        )
        val sched2 = DoseScheduleEntity(
            id = "sched-bug06-all-2",
            medicineId = med.id,
            slot = DoseSlot.NOON,
            time = "13:00",
            doseAmount = 1.0,
            doseUnit = "টি"
        )
        prescriptionRepository.saveFullPrescription(presc, listOf(med), listOf(sched1, sched2))

        val rem1Id = ReminderIdGenerator.generate(sched1.id, todayIso)
        val rem2Id = ReminderIdGenerator.generate(sched2.id, todayIso)
        reminderDao.insertReminder(
            ReminderEntity(
                id = rem1Id,
                doseScheduleId = sched1.id,
                scheduledAt = "${todayIso}T08:00:00",
                status = ReminderStatus.MISSED,
                takenAt = null
            )
        )
        reminderDao.insertReminder(
            ReminderEntity(
                id = rem2Id,
                doseScheduleId = sched2.id,
                scheduledAt = "${todayIso}T13:00:00",
                status = ReminderStatus.MISSED,
                takenAt = null
            )
        )

        val vm = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            nowProvider = { LocalDateTime.of(fixedToday, LocalTime.of(20, 0)) }
        ).also { createdViewModels.add(it) }

        // Wait until UI state holds both MISSED items
        withTimeout(5_000) {
            vm.uiState.first { !it.isLoading && it.missedCount == 2 }
        }

        // Externally mark rem1 as TAKEN before markAllMissedAsTaken runs
        reminderDao.updateReminderStatus(rem1Id, ReminderStatus.TAKEN, "${todayIso}T19:00:00")

        // Rapid double-tap on markAllMissedAsTaken
        vm.markAllMissedAsTaken()
        vm.markAllMissedAsTaken()

        withTimeout(5_000) {
            reminderDao.getAllReminders().first { list ->
                list.any { it.id == rem2Id && it.status == ReminderStatus.TAKEN }
            }
        }
        // Stock is written after the status, so wait for it instead of reading immediately.
        withTimeout(5_000) {
            while (prescriptionDao.getMedicineById(med.id)?.stockCount != 9) kotlinx.coroutines.delay(10)
        }
        // Only rem2 should decrement stock (10 -> 9), rem1 was already TAKEN in DB
        assertEquals(9, prescriptionDao.getMedicineById(med.id)?.stockCount)
        assertEquals("${todayIso}T19:00:00", reminderDao.getReminderById(rem1Id)?.takenAt)
    }
}

