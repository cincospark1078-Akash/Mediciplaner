package com.mediciplanner.app

import android.app.AlarmManager
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.theme.MediciTheme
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
import com.mediciplanner.app.data.local.entity.ReminderEntity
import com.mediciplanner.app.data.local.entity.ReminderStatus
import com.mediciplanner.app.data.preferences.ThemePreferences
import com.mediciplanner.app.data.repository.ActivePatientRepository
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.notification.ReminderConstants
import com.mediciplanner.app.notification.ReminderScheduler
import com.mediciplanner.app.ui.screens.track.TrackScreen
import com.mediciplanner.app.ui.screens.track.TrackViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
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
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class TrackUndoTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: MediciDatabase
    private lateinit var prescriptionDao: PrescriptionDao
    private lateinit var reminderDao: ReminderDao
    private lateinit var patientDao: PatientDao
    private lateinit var prescriptionRepository: PrescriptionRepository
    private lateinit var reminderRepository: ReminderRepository
    private lateinit var themePreferences: ThemePreferences
    private lateinit var activePatientRepository: ActivePatientRepository
    private lateinit var alarmManager: AlarmManager
    private lateinit var shadowAlarmManager: ShadowAlarmManager
    private lateinit var reminderScheduler: ReminderScheduler
    private lateinit var viewModel: TrackViewModel
    private var defaultPatientId: Long = 0L

    @Before
    fun setup() = runBlocking {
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

        patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        defaultPatientId = patientDao.getAllPatients().first().minOf { it.id }

        alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        shadowAlarmManager = Shadows.shadowOf(alarmManager)
        reminderScheduler = ReminderScheduler(context, database)

        viewModel = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            reminderScheduler = reminderScheduler,
            themePreferences = themePreferences,
            activePatientRepository = activePatientRepository
        )
    }

    @After
    fun tearDown() = runBlocking {
        viewModel.viewModelScope.coroutineContext[Job]?.cancelAndJoin()
        activePatientRepository.clearStoredActivePatient()
        Dispatchers.resetMain()
        database.close()
    }

    private suspend fun seedMedicineDose(
        date: LocalDate,
        time: String,
        slot: DoseSlot = DoseSlot.MORNING,
        doseAmount: Double = 1.0,
        stockCount: Int = 0,
        initialStock: Int = 0,
        status: ReminderStatus = ReminderStatus.TAKEN,
        takenAt: String? = if (status == ReminderStatus.TAKEN) "${date.format(DateTimeFormatter.ISO_LOCAL_DATE)}T08:05:00" else null,
        medicineName: String = "নাপা",
        scheduleId: String = UUID.randomUUID().toString(),
        reminderId: String = UUID.randomUUID().toString()
    ): Triple<String, String, String> {
        val dateIso = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val createdAtIso = "${dateIso}T08:00:00"
        val prescId = UUID.randomUUID().toString()
        val medId = UUID.randomUUID().toString()

        prescriptionDao.insertPrescription(
            PrescriptionEntity(
                id = prescId,
                date = dateIso,
                doctorName = "ডা. করিম",
                createdAt = createdAtIso,
                patientId = defaultPatientId
            )
        )
        prescriptionDao.insertMedicine(
            MedicineEntity(
                id = medId,
                prescriptionId = prescId,
                name = medicineName,
                type = MedicineType.TABLET,
                strength = 500.0,
                strengthUnit = "mg",
                durationDays = 7,
                foodRule = FoodRule.AFTER,
                createdAt = createdAtIso,
                stockCount = stockCount,
                initialStock = initialStock
            )
        )
        prescriptionDao.insertDoseSchedule(
            DoseScheduleEntity(
                id = scheduleId,
                medicineId = medId,
                slot = slot,
                time = time,
                doseAmount = doseAmount,
                doseUnit = "টি"
            )
        )
        reminderDao.insertReminder(
            ReminderEntity(
                id = reminderId,
                doseScheduleId = scheduleId,
                scheduledAt = "${dateIso}T${time}:00",
                status = status,
                takenAt = takenAt,
                patientId = defaultPatientId
            )
        )
        return Triple(medId, scheduleId, reminderId)
    }

    private fun futureTimeToday(): String {
        val now = LocalTime.now()
        val target = if (now.isBefore(LocalTime.of(23, 50))) now.plusMinutes(5) else LocalTime.of(23, 59)
        return target.format(DateTimeFormatter.ofPattern("HH:mm"))
    }

    private fun pastTimeToday(): String {
        val now = LocalTime.now()
        val target = if (now.isAfter(LocalTime.of(0, 5))) now.minusMinutes(5) else LocalTime.of(0, 0)
        return target.format(DateTimeFormatter.ofPattern("HH:mm"))
    }

    // (ক) আজকের TAKEN ডোজ ফেরালে reminder-এর status PENDING ও takenAt null
    @Test
    fun undoTodayTakenDose_resetsReminderToPendingAndClearsTakenAt() = runBlocking {
        val today = LocalDate.now()
        val (_, schedId, remId) = seedMedicineDose(
            date = today,
            time = futureTimeToday(),
            status = ReminderStatus.TAKEN
        )

        val state = withTimeout(5_000) {
            viewModel.uiState.first { !it.isLoading && it.trackedDoses.any { d -> d.schedule.id == schedId } }
        }
        val doseItem = state.trackedDoses.first { it.schedule.id == schedId }
        assertEquals(ReminderStatus.TAKEN, doseItem.status)

        viewModel.undoTaken(doseItem)

        val updatedState = withTimeout(5_000) {
            viewModel.uiState.first { ui ->
                ui.trackedDoses.firstOrNull { it.schedule.id == schedId }?.status == ReminderStatus.PENDING
            }
        }
        val updatedItem = updatedState.trackedDoses.first { it.schedule.id == schedId }
        assertEquals(ReminderStatus.PENDING, updatedItem.status)
        assertNull(updatedItem.takenAt)

        val dbReminder = reminderDao.getReminderById(remId)
        assertNotNull(dbReminder)
        assertEquals(ReminderStatus.PENDING, dbReminder!!.status)
        assertNull(dbReminder.takenAt)
        assertEquals(R.string.msg_track_undo_done, viewModel.toastMessage.value?.messageResId)
    }

    // (খ) স্টক-ট্র্যাক করা ওষুধে (initialStock = ১০, বর্তমান ৮, ডোজ ১) ফেরালে স্টক ৯, আর initialStock-এর বেশি কখনো নয়
    @Test
    fun undoTaken_restoresStockAndCapsAtInitialStock() = runBlocking {
        val today = LocalDate.now()
        val timeStr = futureTimeToday()

        val (medId1, schedId1, _) = seedMedicineDose(
            date = today,
            time = timeStr,
            slot = DoseSlot.MORNING,
            doseAmount = 1.0,
            stockCount = 8,
            initialStock = 10,
            status = ReminderStatus.TAKEN,
            medicineName = "নাপা ১"
        )
        val (medId2, schedId2, _) = seedMedicineDose(
            date = today,
            time = timeStr,
            slot = DoseSlot.NIGHT,
            doseAmount = 1.0,
            stockCount = 10,
            initialStock = 10,
            status = ReminderStatus.TAKEN,
            medicineName = "নাপা ২"
        )

        val state = withTimeout(5_000) {
            viewModel.uiState.first { !it.isLoading && it.trackedDoses.size == 2 }
        }
        val item1 = state.trackedDoses.first { it.schedule.id == schedId1 }
        val item2 = state.trackedDoses.first { it.schedule.id == schedId2 }

        viewModel.undoTaken(item1)
        viewModel.undoTaken(item2)

        withTimeout(5_000) {
            viewModel.uiState.first { ui ->
                ui.trackedDoses.all { it.status == ReminderStatus.PENDING }
            }
        }

        assertEquals(9, prescriptionDao.getMedicineById(medId1)?.stockCount)
        assertEquals(10, prescriptionDao.getMedicineById(medId2)?.stockCount)
    }

    // (গ) initialStock = ০ হলে স্টক অপরিবর্তিত
    @Test
    fun undoTaken_whenInitialStockIsZero_leavesStockUnchanged() = runBlocking {
        val today = LocalDate.now()
        val (medId, schedId, _) = seedMedicineDose(
            date = today,
            time = futureTimeToday(),
            doseAmount = 1.0,
            stockCount = 0,
            initialStock = 0,
            status = ReminderStatus.TAKEN
        )

        val state = withTimeout(5_000) {
            viewModel.uiState.first { !it.isLoading && it.trackedDoses.any { d -> d.schedule.id == schedId } }
        }
        viewModel.undoTaken(state.trackedDoses.first { it.schedule.id == schedId })

        withTimeout(5_000) {
            viewModel.uiState.first { ui ->
                ui.trackedDoses.firstOrNull { it.schedule.id == schedId }?.status == ReminderStatus.PENDING
            }
        }

        val med = prescriptionDao.getMedicineById(medId)
        assertEquals(0, med?.stockCount)
        assertEquals(0, med?.initialStock)
        assertNull(prescriptionDao.restoreStockCapped(medId, 1.0))
    }

    // (ঘ) গতকালের TAKEN ডোজে undoTaken কিছু করে না
    @Test
    fun undoTaken_onYesterdayTakenDose_doesNothing() = runBlocking {
        val yesterday = LocalDate.now().minusDays(1)
        val originalTakenAt = "${yesterday.format(DateTimeFormatter.ISO_LOCAL_DATE)}T08:05:00"
        val (medId, schedId, remId) = seedMedicineDose(
            date = yesterday,
            time = "08:00",
            doseAmount = 1.0,
            stockCount = 5,
            initialStock = 10,
            status = ReminderStatus.TAKEN,
            takenAt = originalTakenAt
        )

        viewModel.selectDate(yesterday)
        val state = withTimeout(5_000) {
            viewModel.uiState.first {
                !it.isLoading &&
                    it.selectedDate == yesterday &&
                    it.trackedDoses.any { d -> d.schedule.id == schedId }
            }
        }

        viewModel.undoTaken(state.trackedDoses.first { it.schedule.id == schedId })

        val dbReminder = reminderDao.getReminderById(remId)
        assertEquals(ReminderStatus.TAKEN, dbReminder?.status)
        assertEquals(originalTakenAt, dbReminder?.takenAt)
        assertEquals(5, prescriptionDao.getMedicineById(medId)?.stockCount)
        assertTrue(shadowAlarmManager.scheduledAlarms.isEmpty())
        assertNull(viewModel.toastMessage.value)
    }

    // (ঙ) PENDING বা MISSED ডোজে undoTaken কিছু করে না
    @Test
    fun undoTaken_onPendingOrMissedDose_doesNothing() = runBlocking {
        val today = LocalDate.now()
        val (medPendingId, schedPendingId, remPendingId) = seedMedicineDose(
            date = today,
            time = futureTimeToday(),
            slot = DoseSlot.MORNING,
            stockCount = 5,
            initialStock = 10,
            status = ReminderStatus.PENDING,
            takenAt = null
        )
        val (medMissedId, schedMissedId, remMissedId) = seedMedicineDose(
            date = today,
            time = pastTimeToday(),
            slot = DoseSlot.NOON,
            stockCount = 5,
            initialStock = 10,
            status = ReminderStatus.MISSED,
            takenAt = null
        )

        val state = withTimeout(5_000) {
            viewModel.uiState.first { !it.isLoading && it.trackedDoses.size == 2 }
        }
        val pendingItem = state.trackedDoses.first { it.schedule.id == schedPendingId }
        val missedItem = state.trackedDoses.first { it.schedule.id == schedMissedId }

        viewModel.undoTaken(pendingItem)
        viewModel.undoTaken(missedItem)

        assertEquals(ReminderStatus.PENDING, reminderDao.getReminderById(remPendingId)?.status)
        assertEquals(ReminderStatus.MISSED, reminderDao.getReminderById(remMissedId)?.status)
        assertEquals(5, prescriptionDao.getMedicineById(medPendingId)?.stockCount)
        assertEquals(5, prescriptionDao.getMedicineById(medMissedId)?.stockCount)
        assertTrue(shadowAlarmManager.scheduledAlarms.isEmpty())
        assertNull(viewModel.toastMessage.value)
    }

    // (চ) নির্ধারিত সময় ভবিষ্যতে হলে alarm আবার সেট হয় (ShadowAlarmManager), অতীত হলে নয়
    @Test
    fun undoTaken_reschedulesAlarmOnlyForFutureDose() = runBlocking {
        val today = LocalDate.now()
        val futureTime = futureTimeToday()
        val pastTime = pastTimeToday()

        val (_, futureSchedId, futureRemId) = seedMedicineDose(
            date = today,
            time = futureTime,
            slot = DoseSlot.NIGHT,
            status = ReminderStatus.TAKEN,
            medicineName = "ভবিষ্যৎ ওষুধ"
        )
        val (_, pastSchedId, pastRemId) = seedMedicineDose(
            date = today,
            time = pastTime,
            slot = DoseSlot.MORNING,
            status = ReminderStatus.TAKEN,
            medicineName = "অতীত ওষুধ"
        )

        val state = withTimeout(5_000) {
            viewModel.uiState.first { !it.isLoading && it.trackedDoses.size == 2 }
        }

        // Past dose -> NO alarm scheduled
        viewModel.clearToastMessage()
        viewModel.undoTaken(state.trackedDoses.first { it.schedule.id == pastSchedId })
        withTimeout(5_000) {
            viewModel.toastMessage.first { it?.messageResId == R.string.msg_track_undo_done }
            viewModel.uiState.first { ui ->
                ui.trackedDoses.firstOrNull { it.schedule.id == pastSchedId }?.status == ReminderStatus.PENDING
            }
        }
        assertEquals(ReminderStatus.PENDING, reminderDao.getReminderById(pastRemId)?.status)
        assertEquals(0, shadowAlarmManager.scheduledAlarms.size)

        // Future dose -> Alarm scheduled via ShadowAlarmManager
        viewModel.clearToastMessage()
        viewModel.undoTaken(state.trackedDoses.first { it.schedule.id == futureSchedId })
        withTimeout(5_000) {
            viewModel.toastMessage.first { it?.messageResId == R.string.msg_track_undo_done }
            viewModel.uiState.first { ui ->
                ui.trackedDoses.firstOrNull { it.schedule.id == futureSchedId }?.status == ReminderStatus.PENDING
            }
        }
        assertEquals(ReminderStatus.PENDING, reminderDao.getReminderById(futureRemId)?.status)
        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)
        val nextAlarm = shadowAlarmManager.nextScheduledAlarm
        assertNotNull(nextAlarm)
        val scheduledIntent = Shadows.shadowOf(nextAlarm!!.operation).savedIntent
        assertEquals(ReminderConstants.ACTION_FIRE_REMINDER, scheduledIntent.action)
        assertEquals(futureRemId, scheduledIntent.getStringExtra(ReminderConstants.EXTRA_REMINDER_ID))
    }

    // (ছ) Compose: আজকের TAKEN সারিতে "ফেরান" দেখায়, PENDING সারিতে ও গতকালের তারিখে দেখায় না;
    // বোতাম চেপে নিশ্চিত করলে সারি TAKEN থেকে বদলে যায়, বাতিল করলে বদলায় না।
    @Test
    fun trackScreenUndoButtonVisibilityAndConfirmationDialogBehavior() = runBlocking {
        val today = LocalDate.now()
        val yesterday = today.minusDays(1)
        val futureTime = futureTimeToday()

        val todayTakenSchedId = "sched-today-taken"
        val todayPendingSchedId = "sched-today-pending"
        val yesterdayTakenSchedId = "sched-yesterday-taken"

        val (_, _, todayTakenRemId) = seedMedicineDose(
            date = today,
            time = futureTime,
            slot = DoseSlot.MORNING,
            stockCount = 4,
            initialStock = 5,
            status = ReminderStatus.TAKEN,
            scheduleId = todayTakenSchedId,
            medicineName = "নাপা আজ TAKEN"
        )
        seedMedicineDose(
            date = today,
            time = futureTime,
            slot = DoseSlot.NIGHT,
            status = ReminderStatus.PENDING,
            scheduleId = todayPendingSchedId,
            medicineName = "সেকলো আজ PENDING"
        )
        seedMedicineDose(
            date = yesterday,
            time = "08:00",
            slot = DoseSlot.AFTERNOON,
            status = ReminderStatus.TAKEN,
            scheduleId = yesterdayTakenSchedId,
            medicineName = "গতকাল TAKEN"
        )

        composeTestRule.setContent {
            MediciTheme {
                TrackScreen(trackViewModelOverride = viewModel)
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_undo_$todayTakenSchedId") &&
                composeTestRule.hasNodeWithTag("history_dose_$todayPendingSchedId")
        }
        composeTestRule.waitForIdle()

        // আজকের TAKEN সারিতে "ফেরান" দেখায়, PENDING সারিতে দেখায় না
        composeTestRule.onNodeWithTag("track_undo_$todayTakenSchedId").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("track_undo_$todayPendingSchedId").assertDoesNotExist()

        // গতকালের তারিখে গেলে TAKEN সারিতে "ফেরান" দেখায় না
        composeTestRule.onNodeWithTag("date_item_$yesterday").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("history_dose_$yesterdayTakenSchedId")
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("track_undo_$yesterdayTakenSchedId").assertDoesNotExist()

        // আজকের তারিখে ফিরে আসি
        composeTestRule.onNodeWithTag("date_item_$today").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_undo_$todayTakenSchedId")
        }
        composeTestRule.waitForIdle()

        // "ফেরান" চেপে dialog খুলি এবং "বাতিল" চাপি -> সারি বদলায় না
        composeTestRule.onNodeWithTag("track_undo_$todayTakenSchedId").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("track_undo_confirm").assertIsDisplayed()
        composeTestRule.onNodeWithTag("track_undo_cancel").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("track_undo_$todayTakenSchedId").performScrollTo().assertIsDisplayed()
        assertEquals(ReminderStatus.TAKEN, reminderDao.getReminderById(todayTakenRemId)?.status)

        // আবার "ফেরান" চেপে নিশ্চিত করি -> সারি TAKEN থেকে বদলে যায়
        composeTestRule.onNodeWithTag("track_undo_$todayTakenSchedId").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("track_undo_confirm").assertIsDisplayed().performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasNodeWithTag("track_undo_$todayTakenSchedId")
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("track_undo_$todayTakenSchedId").assertDoesNotExist()
        composeTestRule.onNodeWithTag("history_dose_$todayTakenSchedId").assertExists()
        val updatedReminder = reminderDao.getReminderById(todayTakenRemId)
        assertNotEquals(ReminderStatus.TAKEN, updatedReminder?.status)
        assertEquals(ReminderStatus.PENDING, updatedReminder?.status)
        assertNull(updatedReminder?.takenAt)
    }

    private fun ComposeContentTestRule.hasNodeWithTag(tag: String): Boolean {
        return try {
            onNodeWithTag(tag).assertExists()
            true
        } catch (_: AssertionError) {
            false
        }
    }
}
