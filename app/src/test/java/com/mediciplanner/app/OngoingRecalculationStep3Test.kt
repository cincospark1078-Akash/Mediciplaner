package com.mediciplanner.app

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.util.OngoingStockCalculator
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
import com.mediciplanner.app.data.repository.OngoingReminderRecalculator
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.notification.ReminderConstants
import com.mediciplanner.app.notification.ReminderReceiver
import com.mediciplanner.app.notification.ReminderScheduler
import com.mediciplanner.app.ui.screens.home.HomeViewModel
import com.mediciplanner.app.ui.screens.prescription.PrescriptionCarouselViewModel
import com.mediciplanner.app.ui.screens.track.TrackDoseItem
import com.mediciplanner.app.ui.screens.track.TrackViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OngoingRecalculationStep3Test {

    private lateinit var context: Context
    private lateinit var database: MediciDatabase
    private lateinit var prescriptionDao: PrescriptionDao
    private lateinit var reminderDao: ReminderDao
    private lateinit var patientDao: PatientDao
    private lateinit var prescriptionRepository: PrescriptionRepository
    private lateinit var reminderRepository: ReminderRepository
    private lateinit var themePreferences: ThemePreferences
    private lateinit var activePatientRepository: ActivePatientRepository
    private lateinit var shadowAlarmManager: ShadowAlarmManager
    private lateinit var reminderScheduler: ReminderScheduler

    private var homeViewModel: HomeViewModel? = null
    private var trackViewModel: TrackViewModel? = null

    @Before
    fun setup() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        MediciDatabase.closeDatabase()
        context.getDatabasePath(MediciDatabase.DATABASE_NAME).delete()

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

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        shadowAlarmManager = Shadows.shadowOf(alarmManager)
        reminderScheduler = ReminderScheduler(context, database)
    }

    @After
    fun tearDown() {
        homeViewModel?.viewModelScope?.cancel()
        trackViewModel?.viewModelScope?.cancel()
        MediciDatabase.closeDatabase()
        context.getDatabasePath(MediciDatabase.DATABASE_NAME).delete()
        Dispatchers.resetMain()
        database.close()
    }

    private suspend fun awaitCondition(timeoutMs: Long = 5_000L, predicate: suspend () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            Thread.sleep(20)
        }
    }

    private suspend fun seedOngoingMedicine(
        presId: String = "pres-ongoing",
        medId: String = "med-ongoing",
        schedId: String = "sched-ongoing",
        startDate: LocalDate = LocalDate.now(),
        stockCount: Int = 10,
        initialStock: Int = stockCount,
        doseAmount: Double = 1.0,
        intervalDays: Int = 1,
        isAsNeeded: Boolean = false,
        patientId: Long? = null,
        slot: DoseSlot = DoseSlot.NIGHT,
        time: String = "22:00"
    ): Pair<MedicineEntity, DoseScheduleEntity> {
        val med = MedicineEntity(
            id = medId,
            prescriptionId = presId,
            name = "অ্যামলোডিপিন",
            type = MedicineType.TABLET,
            durationDays = null,
            intervalDays = intervalDays,
            foodRule = FoodRule.AFTER,
            createdAt = "${startDate.format(DateTimeFormatter.ISO_LOCAL_DATE)}T08:00:00",
            stockCount = stockCount,
            initialStock = initialStock,
            isAsNeeded = isAsNeeded
        )
        val sched = DoseScheduleEntity(
            id = schedId,
            medicineId = medId,
            slot = slot,
            time = time,
            doseAmount = doseAmount,
            doseUnit = "pcs",
            foodRule = FoodRule.AFTER
        )
        prescriptionRepository.saveFullPrescription(
            prescription = PrescriptionEntity(
                id = presId,
                date = startDate.format(DateTimeFormatter.ISO_LOCAL_DATE),
                createdAt = "${startDate.format(DateTimeFormatter.ISO_LOCAL_DATE)}T08:00:00",
                patientId = patientId
            ),
            medicines = listOf(med),
            schedules = if (isAsNeeded) listOf(sched) else listOf(sched)
        )
        return med to sched
    }

    @Test
    fun homeViewModelMarkAsTaken_decrementsStockAndExtendsWithoutOverwritingExistingRows() = runTest {
        val today = LocalDate.now()
        val twoDaysAgo = today.minusDays(2)
        val day0 = twoDaysAgo.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val day1 = today.minusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE)
        val todayIso = today.format(DateTimeFormatter.ISO_LOCAL_DATE)

        val (med, sched) = seedOngoingMedicine(
            startDate = twoDaysAgo,
            stockCount = 10,
            initialStock = 10
        )

        val takenExisting = ReminderEntity.createDeterministic(
            doseScheduleId = sched.id,
            scheduledDate = day0,
            scheduledAt = "${day0}T22:00:00",
            status = ReminderStatus.TAKEN,
            takenAt = "${day0}T22:05:00"
        )
        val missedExisting = ReminderEntity.createDeterministic(
            doseScheduleId = sched.id,
            scheduledDate = day1,
            scheduledAt = "${day1}T22:00:00",
            status = ReminderStatus.MISSED
        ).copy(missReason = MissReason.FORGOTTEN)
        val todayPending = ReminderEntity.createDeterministic(
            doseScheduleId = sched.id,
            scheduledDate = todayIso,
            scheduledAt = "${todayIso}T22:00:00",
            status = ReminderStatus.PENDING
        )
        reminderRepository.insertReminders(listOf(takenExisting, missedExisting, todayPending))

        val vm = HomeViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            themePreferences = themePreferences,
            reminderScheduler = reminderScheduler
        )
        homeViewModel = vm

        vm.markAsTaken(todayPending.id)

        awaitCondition {
            val updatedToday = reminderDao.getReminderById(todayPending.id)
            val all = reminderRepository.allReminders.first()
            updatedToday?.status == ReminderStatus.TAKEN && all.size == 11
        }

        val updatedMed = prescriptionDao.getMedicineById(med.id)
        assertNotNull(updatedMed)
        assertEquals(9, updatedMed!!.stockCount)

        // Existing rows preserved: day-2 TAKEN, day-1 MISSED (with reason), today TAKEN
        val reloadedDay0 = reminderDao.getReminderById(takenExisting.id)!!
        assertEquals(ReminderStatus.TAKEN, reloadedDay0.status)
        assertEquals("${day0}T22:05:00", reloadedDay0.takenAt)

        val reloadedDay1 = reminderDao.getReminderById(missedExisting.id)!!
        assertEquals(ReminderStatus.MISSED, reloadedDay1.status)
        assertEquals(MissReason.FORGOTTEN, reloadedDay1.missReason)

        val reloadedToday = reminderDao.getReminderById(todayPending.id)!!
        assertEquals(ReminderStatus.TAKEN, reloadedToday.status)

        // Extended forward 9 days from today (today+1 .. today+8 newly inserted = 8 new rows; total = 3 + 8 = 11)
        val allReminders = reminderRepository.allReminders.first()
        assertEquals(11, allReminders.size)
        val scheduledDates = allReminders.map { it.scheduledAt.take(10) }.toSet()
        for (offset in 1..8) {
            assertTrue(today.plusDays(offset.toLong()).format(DateTimeFormatter.ISO_LOCAL_DATE) in scheduledDates)
        }
        // Only the 8 newly inserted future reminders should have alarms scheduled (slot group or exact <= 8)
        assertTrue(shadowAlarmManager.scheduledAlarms.size <= 8)
    }

    @Test
    fun trackViewModelMarkAsTakenAndUndoTaken_recalculatesAndExtendsOngoingReminders() = runTest {
        val today = LocalDate.now()
        val todayIso = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val fixedNow = LocalDateTime.of(today, LocalTime.of(10, 0))

        val (med, sched) = seedOngoingMedicine(
            startDate = today,
            stockCount = 5,
            initialStock = 5,
            slot = DoseSlot.NIGHT,
            time = "22:00"
        )

        // Seed only today & tomorrow initially (simulating truncated horizon)
        val remToday = ReminderEntity.createDeterministic(
            doseScheduleId = sched.id,
            scheduledDate = todayIso,
            scheduledAt = "${todayIso}T22:00:00",
            status = ReminderStatus.PENDING
        )
        val tomorrowIso = today.plusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE)
        val remTomorrow = ReminderEntity.createDeterministic(
            doseScheduleId = sched.id,
            scheduledDate = tomorrowIso,
            scheduledAt = "${tomorrowIso}T22:00:00",
            status = ReminderStatus.PENDING
        )
        reminderRepository.insertReminders(listOf(remToday, remTomorrow))

        val vm = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            reminderScheduler = reminderScheduler,
            themePreferences = themePreferences,
            activePatientRepository = activePatientRepository,
            nowProvider = { fixedNow }
        )
        trackViewModel = vm

        val doseItem = TrackDoseItem(
            reminderId = remToday.id,
            medicine = med,
            schedule = sched,
            status = ReminderStatus.PENDING,
            scheduledTime = "22:00"
        )
        vm.markAsTaken(doseItem)

        awaitCondition {
            reminderDao.getReminderById(remToday.id)?.status == ReminderStatus.TAKEN &&
                reminderRepository.allReminders.first().size == 4
        }

        // Stock decremented 5 -> 4; extend-only fills today..today+3 (4 days)
        assertEquals(4, prescriptionDao.getMedicineById(med.id)!!.stockCount)
        assertEquals(4, reminderRepository.allReminders.first().size)

        // Now undoTaken: restores stock 4 -> 5 and extends to today+4 (5 days total)
        val takenItem = doseItem.copy(
            status = ReminderStatus.TAKEN,
            medicine = prescriptionDao.getMedicineById(med.id)!!
        )
        vm.undoTaken(takenItem)

        awaitCondition {
            reminderDao.getReminderById(remToday.id)?.status == ReminderStatus.PENDING &&
                reminderRepository.allReminders.first().size == 5
        }

        assertEquals(5, prescriptionDao.getMedicineById(med.id)!!.stockCount)
        val allDates = reminderRepository.allReminders.first().map { it.scheduledAt.take(10) }.toSet()
        assertEquals(5, allDates.size)
        assertTrue(today.plusDays(4).format(DateTimeFormatter.ISO_LOCAL_DATE) in allDates)
    }

    @Test
    fun trackViewModelMarkAllMissedAsTaken_recalculatesOngoingRemindersOncePerMedicine() = runTest {
        val today = LocalDate.now()
        val yesterday = today.minusDays(1)
        val yesterdayIso = yesterday.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val fixedNow = LocalDateTime.of(today, LocalTime.of(10, 0))

        patientDao.insertPatient(PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L))
        val patientId = patientDao.getAllPatients().first().first().id
        activePatientRepository.setActivePatient(patientId)

        val med = MedicineEntity(
            id = "med-missed-ongoing",
            prescriptionId = "pres-missed-ongoing",
            name = "মেটফরমিন",
            type = MedicineType.TABLET,
            durationDays = null,
            intervalDays = 1,
            foodRule = FoodRule.AFTER,
            createdAt = "${yesterdayIso}T06:00:00",
            stockCount = 12,
            initialStock = 12,
            isAsNeeded = false
        )
        val schedMorning = DoseScheduleEntity(
            id = "sched-missed-m",
            medicineId = med.id,
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = 1.0,
            doseUnit = "pcs"
        )
        val schedNight = DoseScheduleEntity(
            id = "sched-missed-n",
            medicineId = med.id,
            slot = DoseSlot.NIGHT,
            time = "22:00",
            doseAmount = 1.0,
            doseUnit = "pcs"
        )
        prescriptionRepository.saveFullPrescription(
            prescription = PrescriptionEntity(
                id = med.prescriptionId,
                date = yesterdayIso,
                createdAt = "${yesterdayIso}T06:00:00",
                patientId = patientId
            ),
            medicines = listOf(med),
            schedules = listOf(schedMorning, schedNight)
        )

        val missedM = ReminderEntity.createDeterministic(
            doseScheduleId = schedMorning.id,
            scheduledDate = yesterdayIso,
            scheduledAt = "${yesterdayIso}T08:00:00",
            status = ReminderStatus.MISSED,
            patientId = patientId
        )
        val missedN = ReminderEntity.createDeterministic(
            doseScheduleId = schedNight.id,
            scheduledDate = yesterdayIso,
            scheduledAt = "${yesterdayIso}T22:00:00",
            status = ReminderStatus.MISSED,
            patientId = patientId
        )
        reminderRepository.insertReminders(listOf(missedM, missedN))

        val vm = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            reminderScheduler = reminderScheduler,
            themePreferences = themePreferences,
            activePatientRepository = activePatientRepository,
            nowProvider = { fixedNow }
        )
        trackViewModel = vm

        val collectorJob = backgroundScope.launch { vm.uiState.collect {} }
        vm.selectDate(yesterday)
        vm.uiState.first {
            it.missedCount == 2 &&
                it.trackedDoses.count { d -> d.status == ReminderStatus.MISSED } == 2
        }

        vm.markAllMissedAsTaken()

        // 12 -> 10 after 2 doses; dailyRate = 2.0 => 5 days from today (5 * 2 = 10 future reminders + 2 taken yesterday = 12)
        awaitCondition {
            prescriptionDao.getMedicineById(med.id)?.stockCount == 10 &&
                reminderRepository.allReminders.first().size == 12
        }

        assertEquals(ReminderStatus.TAKEN, reminderDao.getReminderById(missedM.id)!!.status)
        assertEquals(ReminderStatus.TAKEN, reminderDao.getReminderById(missedN.id)!!.status)
        assertEquals(12, reminderRepository.allReminders.first().size)
        collectorJob.cancel()
    }

    @Test
    fun reminderReceiverActions_extendOngoingRemindersOnMarkTakenAndSlotGroupTaken() = runBlocking {
        val db = MediciDatabase.getDatabase(context)
        val today = LocalDate.now()
        val todayIso = today.format(DateTimeFormatter.ISO_LOCAL_DATE)

        val med = MedicineEntity(
            id = "med-rx",
            prescriptionId = "pres-rx",
            name = "লসারটান",
            type = MedicineType.TABLET,
            durationDays = null,
            intervalDays = 1,
            foodRule = FoodRule.AFTER,
            createdAt = "${todayIso}T08:00:00",
            stockCount = 8,
            initialStock = 8,
            isAsNeeded = false
        )
        val schedMorning = DoseScheduleEntity(
            id = "sched-rx-m",
            medicineId = med.id,
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = 1.0,
            doseUnit = "pcs"
        )
        val schedNight = DoseScheduleEntity(
            id = "sched-rx-n",
            medicineId = med.id,
            slot = DoseSlot.NIGHT,
            time = "22:00",
            doseAmount = 1.0,
            doseUnit = "pcs"
        )
        db.prescriptionDao().insertFullPrescription(
            prescription = PrescriptionEntity(
                id = med.prescriptionId,
                date = todayIso,
                createdAt = "${todayIso}T08:00:00"
            ),
            medicines = listOf(med),
            schedules = listOf(schedMorning, schedNight)
        )

        val remMorning = ReminderEntity.createDeterministic(
            doseScheduleId = schedMorning.id,
            scheduledDate = todayIso,
            scheduledAt = "${todayIso}T08:00:00",
            status = ReminderStatus.PENDING
        )
        val remNight = ReminderEntity.createDeterministic(
            doseScheduleId = schedNight.id,
            scheduledDate = todayIso,
            scheduledAt = "${todayIso}T22:00:00",
            status = ReminderStatus.PENDING
        )
        db.reminderDao().insertReminders(listOf(remMorning, remNight))

        val receiver = ReminderReceiver()
        receiver.onReceive(
            context,
            Intent(context, ReminderReceiver::class.java).apply {
                action = ReminderConstants.ACTION_MARK_TAKEN
                putExtra(ReminderConstants.EXTRA_REMINDER_ID, remMorning.id)
            }
        )

        // Stock 8 -> 7; dailyRate = 2 => floor(7 / 2) = 3 days from today (today..today+2 = 6 reminders total)
        awaitCondition {
            db.reminderDao().getReminderById(remMorning.id)?.status == ReminderStatus.TAKEN &&
                db.prescriptionDao().getMedicineById(med.id)?.stockCount == 7 &&
                db.reminderDao().getAllReminders().first().size == 6
        }
        assertEquals(6, db.reminderDao().getAllReminders().first().size)

        // Now fire slot-group mark taken for NIGHT slot today
        receiver.onReceive(
            context,
            Intent(context, ReminderReceiver::class.java).apply {
                action = ReminderConstants.ACTION_MARK_SLOT_GROUP_TAKEN
                putExtra(ReminderConstants.EXTRA_DATE, todayIso)
                putExtra(ReminderConstants.EXTRA_SLOT, DoseSlot.NIGHT.name)
            }
        )

        awaitCondition {
            db.reminderDao().getReminderById(remNight.id)?.status == ReminderStatus.TAKEN &&
                db.prescriptionDao().getMedicineById(med.id)?.stockCount == 6
        }
        assertEquals(6, db.prescriptionDao().getMedicineById(med.id)?.stockCount)
        assertEquals(ReminderStatus.TAKEN, db.reminderDao().getReminderById(remNight.id)?.status)
    }

    @Test
    fun prescriptionRefillViaReviewAndSave_extendsOngoingRemindersFromTodayUpToRollingCap() = runTest {
        val today = LocalDate.now()
        val oldStartDate = today.minusDays(20)
        val oldStartIso = oldStartDate.format(DateTimeFormatter.ISO_LOCAL_DATE)

        val (med, sched) = seedOngoingMedicine(
            presId = "pres-old-v1",
            medId = "med-old-v1",
            schedId = "sched-old-v1",
            startDate = oldStartDate,
            stockCount = 0,
            initialStock = 0,
            slot = DoseSlot.MORNING,
            time = "08:00"
        )
        val yesterdayTaken = ReminderEntity.createDeterministic(
            doseScheduleId = sched.id,
            scheduledDate = today.minusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE),
            scheduledAt = "${today.minusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE)}T08:00:00",
            status = ReminderStatus.TAKEN,
            takenAt = "${today.minusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE)}T08:05:00"
        )
        reminderRepository.insertReminder(yesterdayTaken)

        val carouselVm = PrescriptionCarouselViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            reminderScheduler = reminderScheduler
        )
        carouselVm.loadPrescriptionByIdForEditing("pres-old-v1").join()
        awaitCondition {
            carouselVm.draftPrescription.value.medicines.isNotEmpty()
        }

        // Refill stock to 120 pills (exceeds 60-day rolling cap)
        carouselVm.updateStockCountAt(0, 120)

        var saved = false
        carouselVm.reviewAndSave(onSuccess = { saved = true }).join()
        assertTrue(saved)

        // Yesterday's TAKEN row from v1 stays preserved, while new v2 generates 60 days from TODAY
        val allReminders = reminderRepository.allReminders.first()
        val v2Pres = prescriptionDao.getAllPrescriptionsWithMedicines().first()
            .first { it.prescription.isLatest }
        val v2Med = v2Pres.medicines.first()
        assertEquals(120, v2Med.medicine.stockCount)
        assertEquals(oldStartIso, v2Pres.prescription.date)

        val v2ScheduleId = v2Med.doseSchedules.first().doseSchedule.id
        val v2Reminders = allReminders.filter { it.doseScheduleId == v2ScheduleId }
        assertEquals(OngoingStockCalculator.DEFAULT_ONGOING_ROLLING_CAP_DAYS, v2Reminders.size)
        val minV2Date = v2Reminders.minOf { it.scheduledAt.take(10) }
        val maxV2Date = v2Reminders.maxOf { it.scheduledAt.take(10) }
        assertEquals(today.format(DateTimeFormatter.ISO_LOCAL_DATE), minV2Date)
        assertEquals(
            today.plusDays((OngoingStockCalculator.DEFAULT_ONGOING_ROLLING_CAP_DAYS - 1).toLong())
                .format(DateTimeFormatter.ISO_LOCAL_DATE),
            maxV2Date
        )
        assertNotNull(reminderDao.getReminderById(yesterdayTaken.id))
    }

    @Test
    fun stockDecreaseOrTypo_neverDeletesExistingOngoingReminders() = runTest {
        val tomorrow = LocalDate.now().plusDays(1)
        val (med, _) = seedOngoingMedicine(
            startDate = tomorrow,
            stockCount = 20,
            initialStock = 20
        )

        val firstInsert = OngoingReminderRecalculator.recalculateOngoingRemindersForMedicine(
            medicineId = med.id,
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            reminderScheduler = reminderScheduler,
            referenceDate = tomorrow
        )
        assertEquals(20, firstInsert.size)
        assertEquals(20, shadowAlarmManager.scheduledAlarms.size)

        // Simulate user decreasing stock count (e.g. typo or edit 20 -> 3)
        prescriptionDao.updateMedicine(med.copy(stockCount = 3))

        val secondInsert = OngoingReminderRecalculator.recalculateOngoingRemindersForMedicine(
            medicineId = med.id,
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            reminderScheduler = reminderScheduler,
            referenceDate = tomorrow
        )
        assertTrue(secondInsert.isEmpty())
        assertEquals(20, reminderRepository.allReminders.first().size)
        assertEquals(20, shadowAlarmManager.scheduledAlarms.size)
    }

    @Test
    fun asNeededMedicineSkippedAndConcurrentRecalculationCallsSerializedSafely() = runTest {
        val tomorrow = LocalDate.now().plusDays(1)
        val (asNeededMed, _) = seedOngoingMedicine(
            presId = "pres-prn",
            medId = "med-prn",
            schedId = "sched-prn",
            startDate = tomorrow,
            stockCount = 10,
            isAsNeeded = true
        )

        val prnInserted = OngoingReminderRecalculator.recalculateOngoingRemindersForMedicine(
            medicineId = asNeededMed.id,
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            reminderScheduler = reminderScheduler,
            referenceDate = tomorrow
        )
        assertTrue(prnInserted.isEmpty())
        assertTrue(reminderRepository.allReminders.first().isEmpty())

        // Concurrent recalculation calls for the same ongoing medicine must serialize via Mutex
        val (ongoingMed, _) = seedOngoingMedicine(
            presId = "pres-concurrent",
            medId = "med-concurrent",
            schedId = "sched-concurrent",
            startDate = tomorrow,
            stockCount = 14,
            isAsNeeded = false
        )

        val results = (1..6).map {
            async(Dispatchers.IO) {
                OngoingReminderRecalculator.recalculateOngoingRemindersForMedicine(
                    medicineId = ongoingMed.id,
                    prescriptionRepository = prescriptionRepository,
                    reminderRepository = reminderRepository,
                    reminderScheduler = reminderScheduler,
                    referenceDate = tomorrow
                )
            }
        }.awaitAll()

        val totalNewlyInsertedAcrossCalls = results.sumOf { it.size }
        assertEquals(14, totalNewlyInsertedAcrossCalls)
        assertEquals(14, reminderRepository.allReminders.first().size)
        assertEquals(14, shadowAlarmManager.scheduledAlarms.size)
    }
}
