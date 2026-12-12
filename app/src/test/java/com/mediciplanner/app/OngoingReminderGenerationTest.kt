package com.mediciplanner.app

import android.app.AlarmManager
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.util.OngoingStockCalculator
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.dao.PrescriptionDao
import com.mediciplanner.app.data.local.dao.ReminderDao
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.MissReason
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.local.entity.ReminderEntity
import com.mediciplanner.app.data.local.entity.ReminderStatus
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.notification.ReminderScheduler
import com.mediciplanner.app.ui.screens.prescription.PrescriptionCarouselViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OngoingReminderGenerationTest {

    private lateinit var context: Context
    private lateinit var database: MediciDatabase
    private lateinit var prescriptionDao: PrescriptionDao
    private lateinit var reminderDao: ReminderDao
    private lateinit var prescriptionRepository: PrescriptionRepository
    private lateinit var reminderRepository: ReminderRepository
    private lateinit var shadowAlarmManager: ShadowAlarmManager
    private lateinit var reminderScheduler: ReminderScheduler
    private lateinit var viewModel: PrescriptionCarouselViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prescriptionDao = database.prescriptionDao()
        reminderDao = database.reminderDao()
        prescriptionRepository = PrescriptionRepository(prescriptionDao)
        reminderRepository = ReminderRepository(reminderDao)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        shadowAlarmManager = Shadows.shadowOf(alarmManager)
        reminderScheduler = ReminderScheduler(context)
        viewModel = PrescriptionCarouselViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            reminderScheduler = reminderScheduler
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        database.close()
    }

    @Test
    fun ongoingMedicineWithLargeStock_capsGeneratedRemindersAt60Days() = runTest {
        val startDate = LocalDate.now().plusDays(1)
        viewModel.updateDate(startDate.format(DateTimeFormatter.ISO_LOCAL_DATE))

        val idx = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx, "মেটফরমিন")
        viewModel.updateMedicineTypeAt(idx, MedicineType.TABLET)
        viewModel.toggleSlotAt(idx, DoseSlot.MORNING)
        viewModel.updateScheduleDoseAmountAt(idx, DoseSlot.MORNING, "1")
        viewModel.updateScheduleDoseUnitAt(idx, DoseSlot.MORNING, "pcs")
        viewModel.updateSlotFoodRuleAt(idx, DoseSlot.MORNING, FoodRule.AFTER)
        viewModel.updateStockCountAt(idx, 250) // 250 days supply > 60 day rolling cap
        viewModel.updateMedicineOngoingAt(idx, true)

        var saved = false
        viewModel.reviewAndSave(onSuccess = { saved = true }).join()
        assertTrue(saved)

        val reminders = reminderRepository.allReminders.first()
        assertEquals(OngoingStockCalculator.DEFAULT_ONGOING_ROLLING_CAP_DAYS, reminders.size)
        assertEquals(OngoingStockCalculator.DEFAULT_ONGOING_ROLLING_CAP_DAYS, shadowAlarmManager.scheduledAlarms.size)
        assertTrue(reminders.all { it.status == ReminderStatus.PENDING })
    }

    @Test
    fun ongoingMedicineWithZeroStock_fallsBackTo7Days() = runTest {
        val startDate = LocalDate.now().plusDays(1)
        viewModel.updateDate(startDate.format(DateTimeFormatter.ISO_LOCAL_DATE))

        val idx = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx, "অ্যামলোডিপিন")
        viewModel.updateMedicineTypeAt(idx, MedicineType.TABLET)
        viewModel.toggleSlotAt(idx, DoseSlot.NIGHT)
        viewModel.updateScheduleDoseAmountAt(idx, DoseSlot.NIGHT, "1")
        viewModel.updateScheduleDoseUnitAt(idx, DoseSlot.NIGHT, "pcs")
        viewModel.updateSlotFoodRuleAt(idx, DoseSlot.NIGHT, FoodRule.AFTER)
        viewModel.updateStockCountAt(idx, 0)
        viewModel.updateMedicineOngoingAt(idx, true)

        var saved = false
        viewModel.reviewAndSave(onSuccess = { saved = true }).join()
        assertTrue(saved)

        val reminders = reminderRepository.allReminders.first()
        assertEquals(OngoingStockCalculator.ONGOING_FALLBACK_DAYS, reminders.size)
        assertEquals(OngoingStockCalculator.ONGOING_FALLBACK_DAYS, shadowAlarmManager.scheduledAlarms.size)
    }

    @Test
    fun ongoingMedicineWithFractionalDoseAndInterval_usesStockWindow() = runTest {
        val startDate = LocalDate.now().plusDays(1)
        viewModel.updateDate(startDate.format(DateTimeFormatter.ISO_LOCAL_DATE))

        val idx = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx, "থাইরক্সিন")
        viewModel.updateMedicineTypeAt(idx, MedicineType.TABLET)
        viewModel.toggleSlotAt(idx, DoseSlot.MORNING)
        viewModel.updateScheduleDoseAmountAt(idx, DoseSlot.MORNING, "0.5")
        viewModel.updateScheduleDoseUnitAt(idx, DoseSlot.MORNING, "pcs")
        viewModel.updateSlotFoodRuleAt(idx, DoseSlot.MORNING, FoodRule.EMPTY)
        viewModel.updateIntervalDaysAt(idx, 2)
        // dailyRate = 0.5 / 2 = 0.25 -> stock 5 gives 20 days -> interval 2 -> offsets 0,2,...,18 => 10 doses
        viewModel.updateStockCountAt(idx, 5)
        viewModel.updateMedicineOngoingAt(idx, true)

        var saved = false
        viewModel.reviewAndSave(onSuccess = { saved = true }).join()
        assertTrue(saved)

        val reminders = reminderRepository.allReminders.first()
        assertEquals(10, reminders.size)
        assertEquals(10, shadowAlarmManager.scheduledAlarms.size)
    }

    @Test
    fun fixedDurationMedicine_continuesUsingExplicitDurationDays() = runTest {
        val startDate = LocalDate.now().plusDays(1)
        viewModel.updateDate(startDate.format(DateTimeFormatter.ISO_LOCAL_DATE))

        val idx = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx, "অ্যাজিথ্রোমাইসিন")
        viewModel.updateMedicineTypeAt(idx, MedicineType.TABLET)
        viewModel.toggleSlotAt(idx, DoseSlot.MORNING)
        viewModel.updateScheduleDoseAmountAt(idx, DoseSlot.MORNING, "1")
        viewModel.updateScheduleDoseUnitAt(idx, DoseSlot.MORNING, "pcs")
        viewModel.updateSlotFoodRuleAt(idx, DoseSlot.MORNING, FoodRule.AFTER)
        viewModel.updateDurationDaysAt(idx, "10")
        viewModel.updateStockCountAt(idx, 3)

        var saved = false
        viewModel.reviewAndSave(onSuccess = { saved = true }).join()
        assertTrue(saved)

        val reminders = reminderRepository.allReminders.first()
        assertEquals(10, reminders.size)
    }

    @Test
    fun generateAndScheduleReminders_zeroDailyRateOrEmptySchedules_skipsSafely() = runTest {
        val presId = "pres-zero-rate"
        val medId = "med-zero-rate"
        val schedId = "sched-zero-rate"
        val startDate = LocalDate.now().plusDays(1)

        prescriptionRepository.saveFullPrescription(
            prescription = PrescriptionEntity(
                id = presId,
                date = startDate.format(DateTimeFormatter.ISO_LOCAL_DATE),
                createdAt = "2026-12-10T08:00:00"
            ),
            medicines = listOf(
                MedicineEntity(
                    id = medId,
                    prescriptionId = presId,
                    name = "জিরো-ডোজ",
                    type = MedicineType.TABLET,
                    durationDays = null,
                    intervalDays = 1,
                    foodRule = FoodRule.AFTER,
                    createdAt = "2026-12-10T08:00:00",
                    stockCount = 10,
                    initialStock = 10,
                    isAsNeeded = false
                )
            ),
            schedules = listOf(
                DoseScheduleEntity(
                    id = schedId,
                    medicineId = medId,
                    slot = DoseSlot.MORNING,
                    time = "08:00",
                    doseAmount = 0.0,
                    doseUnit = "pcs",
                    foodRule = FoodRule.AFTER
                )
            )
        )

        val insertedFromZeroDose = viewModel.generateAndScheduleReminders(
            startDate = startDate,
            medicineEntities = prescriptionDao.getMedicinesByPrescriptionId(presId),
            scheduleEntities = prescriptionDao.getDoseSchedulesByMedicineId(medId),
            patientId = null
        )
        assertTrue(insertedFromZeroDose.isEmpty())

        val insertedFromEmptySched = viewModel.generateAndScheduleReminders(
            startDate = startDate,
            medicineEntities = prescriptionDao.getMedicinesByPrescriptionId(presId),
            scheduleEntities = emptyList(),
            patientId = null
        )
        assertTrue(insertedFromEmptySched.isEmpty())
        assertTrue(reminderRepository.allReminders.first().isEmpty())
        assertEquals(0, shadowAlarmManager.scheduledAlarms.size)
    }

    @Test
    fun generateAndScheduleReminders_preservesExistingTakenAndMissedRowsAndOnlySchedulesNewOnes() = runTest {
        val presId = "pres-preserve-existing"
        val medId = "med-preserve-existing"
        val schedId = "sched-preserve-existing"
        val startDate = LocalDate.now().plusDays(1)
        val day0 = startDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val day1 = startDate.plusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE)
        val day2 = startDate.plusDays(2).format(DateTimeFormatter.ISO_LOCAL_DATE)

        val med = MedicineEntity(
            id = medId,
            prescriptionId = presId,
            name = "লসারটান",
            type = MedicineType.TABLET,
            durationDays = null,
            intervalDays = 1,
            foodRule = FoodRule.AFTER,
            createdAt = "2026-12-10T08:00:00",
            stockCount = 5,
            initialStock = 5,
            isAsNeeded = false
        )
        val sched = DoseScheduleEntity(
            id = schedId,
            medicineId = medId,
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = 1.0,
            doseUnit = "pcs",
            foodRule = FoodRule.AFTER
        )

        prescriptionRepository.saveFullPrescription(
            prescription = PrescriptionEntity(
                id = presId,
                date = day0,
                createdAt = "2026-12-10T08:00:00"
            ),
            medicines = listOf(med),
            schedules = listOf(sched)
        )

        val existingTaken = ReminderEntity.createDeterministic(
            doseScheduleId = schedId,
            scheduledDate = day0,
            scheduledAt = "${day0}T08:00:00",
            status = ReminderStatus.TAKEN,
            takenAt = "${day0}T08:10:00"
        )
        val existingMissed = ReminderEntity.createDeterministic(
            doseScheduleId = schedId,
            scheduledDate = day1,
            scheduledAt = "${day1}T08:00:00",
            status = ReminderStatus.MISSED
        ).copy(missReason = MissReason.FORGOTTEN)
        val existingPending = ReminderEntity.createDeterministic(
            doseScheduleId = schedId,
            scheduledDate = day2,
            scheduledAt = "${day2}T08:00:00",
            status = ReminderStatus.PENDING
        )
        reminderRepository.insertReminders(listOf(existingTaken, existingMissed, existingPending))
        assertEquals(0, shadowAlarmManager.scheduledAlarms.size)

        // Stock = 5 => generates 5 days (day0..day4); day0..day2 already exist, only day3 & day4 are new
        val newlyInserted = viewModel.generateAndScheduleReminders(
            startDate = startDate,
            medicineEntities = listOf(med),
            scheduleEntities = listOf(sched),
            patientId = null
        )

        assertEquals(2, newlyInserted.size)
        assertEquals(2, shadowAlarmManager.scheduledAlarms.size)

        val allReminders = reminderRepository.allReminders.first()
        assertEquals(5, allReminders.size)

        val reloadedDay0 = reminderDao.getReminderById(existingTaken.id)
        assertNotNull(reloadedDay0)
        assertEquals(ReminderStatus.TAKEN, reloadedDay0!!.status)
        assertEquals("${day0}T08:10:00", reloadedDay0.takenAt)

        val reloadedDay1 = reminderDao.getReminderById(existingMissed.id)
        assertNotNull(reloadedDay1)
        assertEquals(ReminderStatus.MISSED, reloadedDay1!!.status)
        assertEquals(MissReason.FORGOTTEN, reloadedDay1.missReason)

        val reloadedDay2 = reminderDao.getReminderById(existingPending.id)
        assertNotNull(reloadedDay2)
        assertEquals(ReminderStatus.PENDING, reloadedDay2!!.status)
    }
}
