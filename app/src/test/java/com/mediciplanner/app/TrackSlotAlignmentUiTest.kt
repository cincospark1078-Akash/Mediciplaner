package com.mediciplanner.app

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.data.local.MediciDatabase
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
import com.mediciplanner.app.ui.screens.track.TrackScreen
import com.mediciplanner.app.ui.screens.track.TrackViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class TrackSlotAlignmentUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var database: MediciDatabase
    private lateinit var prescriptionRepository: PrescriptionRepository
    private lateinit var reminderRepository: ReminderRepository
    private val createdViewModels = mutableListOf<ViewModel>()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        createdViewModels.clear()
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prescriptionRepository = PrescriptionRepository(database.prescriptionDao())
        reminderRepository = ReminderRepository(database.reminderDao())
    }

    @After
    fun tearDown() = runBlocking {
        createdViewModels.forEach { vm ->
            vm.viewModelScope.cancel()
            vm.viewModelScope.coroutineContext[Job]?.join()
        }
        createdViewModels.clear()
        Dispatchers.resetMain()
        database.close()
    }

    private suspend fun seedSamplePrescription(
        startDate: LocalDate,
        schedules: List<DoseScheduleEntity>
    ) {
        val dateIso = startDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val createdAt = "${dateIso}T07:00:00"
        val presc = PrescriptionEntity(
            id = "pres-track-align",
            date = dateIso,
            doctorName = "ডা. কামাল",
            createdAt = createdAt
        )
        val med = MedicineEntity(
            id = "med-track-align",
            prescriptionId = presc.id,
            name = "সেফিক্সিম",
            type = MedicineType.CAPSULE,
            strength = 200.0,
            strengthUnit = "mg",
            durationDays = 10,
            foodRule = FoodRule.AFTER,
            createdAt = createdAt
        )
        prescriptionRepository.saveFullPrescription(presc, listOf(med), schedules)
    }

    @Test
    fun today_disabledSlot_disablesButtonShowsNotTimeYet_andEnabledSlotMarksTaken() = runBlocking {
        val fixedToday = LocalDate.of(2026, 12, 10)
        val schedules = listOf(
            DoseScheduleEntity(
                id = "sched-morning-gate",
                medicineId = "med-track-align",
                slot = DoseSlot.MORNING,
                time = "08:00",
                doseAmount = 1.0,
                doseUnit = "টি"
            ),
            DoseScheduleEntity(
                id = "sched-night-gate",
                medicineId = "med-track-align",
                slot = DoseSlot.NIGHT,
                time = "22:00",
                doseAmount = 1.0,
                doseUnit = "টি"
            )
        )
        seedSamplePrescription(fixedToday.minusDays(3), schedules)

        // Case 1: 05:29 -> MORNING window (05:30..11:00) is disabled
        var currentNow = LocalDateTime.of(fixedToday, LocalTime.of(5, 29))
        val vm = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            nowProvider = { currentNow }
        ).also { createdViewModels.add(it) }

        composeTestRule.setContent {
            MediciTheme {
                TrackScreen(trackViewModelOverride = vm)
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.nodeExists("track_mark_taken_sched-morning-gate")
        }

        composeTestRule.onNodeWithTag("track_mark_taken_sched-morning-gate")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsNotEnabled()
            .performClick()

        composeTestRule.onNodeWithTag("track_not_time_yet_sched-morning-gate")
            .performScrollTo()
            .assertIsDisplayed()
        assertTrue(database.reminderDao().getAllReminders().first().isEmpty())

        // Case 2: Advance clock to 05:30 -> MORNING window becomes enabled, NIGHT remains disabled
        currentNow = LocalDateTime.of(fixedToday, LocalTime.of(5, 30))
        vm.refreshTime()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.nodeExists("track_not_time_yet_sched-morning-gate")
        }

        composeTestRule.onNodeWithTag("track_not_time_yet_sched-morning-gate").assertDoesNotExist()
        composeTestRule.onNodeWithTag("track_not_time_yet_sched-night-gate")
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule.onNodeWithTag("track_mark_taken_sched-morning-gate")
            .performScrollTo()
            .assertIsEnabled()
            .performClick()

        withTimeout(3000) {
            while (database.reminderDao().getAllReminders().first().none {
                    it.doseScheduleId == "sched-morning-gate" && it.status == ReminderStatus.TAKEN
                }
            ) {
                delay(10)
            }
        }
    }

    @Test
    fun pastDate_markTakenRemainsEnabledRegardlessOfSlotWindow() = runBlocking {
        val fixedToday = LocalDate.of(2026, 12, 10)
        val pastDate = fixedToday.minusDays(2)
        val schedules = listOf(
            DoseScheduleEntity(
                id = "sched-past-morning",
                medicineId = "med-track-align",
                slot = DoseSlot.MORNING,
                time = "08:00",
                doseAmount = 1.0,
                doseUnit = "টি"
            ),
            DoseScheduleEntity(
                id = "sched-past-night",
                medicineId = "med-track-align",
                slot = DoseSlot.NIGHT,
                time = "22:00",
                doseAmount = 1.0,
                doseUnit = "টি"
            )
        )
        seedSamplePrescription(fixedToday.minusDays(5), schedules)

        // 04:00 is outside every slot window, yet past date must allow mark-taken freely
        val vm = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            nowProvider = { LocalDateTime.of(fixedToday, LocalTime.of(4, 0)) }
        ).also { createdViewModels.add(it) }
        vm.selectDate(pastDate)

        composeTestRule.setContent {
            MediciTheme {
                TrackScreen(trackViewModelOverride = vm)
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.nodeExists("track_mark_taken_sched-past-morning") &&
                composeTestRule.nodeExists("track_mark_taken_sched-past-night")
        }

        composeTestRule.onNodeWithTag("track_not_time_yet_sched-past-morning").assertDoesNotExist()
        composeTestRule.onNodeWithTag("track_future_date_disabled_sched-past-morning").assertDoesNotExist()
        composeTestRule.onNodeWithTag("track_mark_taken_sched-past-night")
            .performScrollTo()
            .assertIsEnabled()

        composeTestRule.onNodeWithTag("track_mark_taken_sched-past-morning")
            .performScrollTo()
            .assertIsEnabled()
            .performClick()

        withTimeout(3000) {
            while (database.reminderDao().getAllReminders().first().none {
                    it.doseScheduleId == "sched-past-morning" && it.status == ReminderStatus.TAKEN
                }
            ) {
                delay(10)
            }
        }
    }

    @Test
    fun futureDate_disablesMarkTakenAndShowsDistinctFutureMessage() = runBlocking {
        val fixedToday = LocalDate.of(2026, 12, 10)
        val futureDate = fixedToday.plusDays(1)
        val schedules = listOf(
            DoseScheduleEntity(
                id = "sched-future-morning",
                medicineId = "med-track-align",
                slot = DoseSlot.MORNING,
                time = "08:00",
                doseAmount = 1.0,
                doseUnit = "টি"
            )
        )
        seedSamplePrescription(fixedToday, schedules)

        // Even at 08:00 (inside MORNING window), future date must be disabled with its own message
        val vm = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            nowProvider = { LocalDateTime.of(fixedToday, LocalTime.of(8, 0)) }
        ).also { createdViewModels.add(it) }
        vm.selectDate(futureDate)

        composeTestRule.setContent {
            MediciTheme {
                TrackScreen(trackViewModelOverride = vm)
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.nodeExists("track_mark_taken_sched-future-morning")
        }

        composeTestRule.onNodeWithTag("track_mark_taken_sched-future-morning")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsNotEnabled()
            .performClick()

        composeTestRule.onNodeWithTag("track_future_date_disabled_sched-future-morning")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("তারিখ এখনো আসেনি").assertIsDisplayed()
        // Must NOT show today's "সময় হয়নি" message on future dates
        composeTestRule.onNodeWithTag("track_not_time_yet_sched-future-morning").assertDoesNotExist()
        composeTestRule.onNodeWithText("সময় হয়নি").assertDoesNotExist()

        // Also guard direct ViewModel markAsTaken on future dates
        val futureDose = vm.uiState.first {
            !it.isLoading && it.selectedDate == futureDate && it.trackedDoses.isNotEmpty()
        }.trackedDoses.first()
        vm.markAsTaken(futureDose)
        delay(200)
        assertEquals(0, database.reminderDao().getAllReminders().first().size)
    }

    @Test
    fun futureDate_hidesPositiveAllGoodBanner_andShowsNeutralUpcomingBannerAndBadge() = runBlocking<Unit> {
        val fixedToday = LocalDate.of(2026, 12, 10)
        val futureDate = fixedToday.plusDays(1)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val schedules = listOf(
            DoseScheduleEntity(
                id = "sched-future-banner",
                medicineId = "med-track-align",
                slot = DoseSlot.MORNING,
                time = "08:00",
                doseAmount = 1.0,
                doseUnit = "টি"
            )
        )
        seedSamplePrescription(fixedToday, schedules)

        val vm = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            nowProvider = { LocalDateTime.of(fixedToday, LocalTime.of(8, 0)) }
        ).also { createdViewModels.add(it) }
        vm.selectDate(futureDate)

        composeTestRule.setContent {
            MediciTheme {
                TrackScreen(trackViewModelOverride = vm)
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.nodeExists("missed_summary_card") &&
                composeTestRule.nodeExists("history_dose_sched-future-banner")
        }

        composeTestRule.onNodeWithText(context.getString(R.string.track_upcoming_date_banner))
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.track_all_good_message))
            .assertDoesNotExist()
        composeTestRule.onNodeWithText("১ ${context.getString(R.string.track_status_upcoming)}")
            .assertIsDisplayed()
    }

    @Test
    fun pastAndTodayPending_doNotShowAllGoodMessage_andNextReminderCardShowsMissedSummary() = runBlocking<Unit> {
        val fixedToday = LocalDate.of(2026, 12, 10)
        val pastDate = fixedToday.minusDays(1)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val schedules = listOf(
            DoseScheduleEntity(
                id = "sched-date-banner",
                medicineId = "med-track-align",
                slot = DoseSlot.MORNING,
                time = "08:00",
                doseAmount = 1.0,
                doseUnit = "টি"
            )
        )
        seedSamplePrescription(pastDate, schedules)

        val vm = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            nowProvider = { LocalDateTime.of(fixedToday, LocalTime.of(8, 0)) }
        ).also { createdViewModels.add(it) }

        composeTestRule.setContent {
            MediciTheme {
                TrackScreen(trackViewModelOverride = vm)
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.nodeExists("history_dose_sched-date-banner")
        }

        // Today with 1 pending dose shows neutral pending summary, not "সব খাওয়া হয়েছে"
        composeTestRule.onNodeWithText(context.getString(R.string.track_today_pending_summary, "১"))
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.track_all_good_message))
            .assertDoesNotExist()

        // Switch to yesterday with 1 pending dose: shows past pending summary without "আজ"
        vm.selectDate(pastDate)
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            try {
                composeTestRule.onNodeWithText(context.getString(R.string.track_past_pending_summary, "১"))
                    .assertExists()
                true
            } catch (_: AssertionError) {
                false
            }
        }
        composeTestRule.onNodeWithText(context.getString(R.string.track_past_pending_summary, "১"))
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.track_all_good_message))
            .assertDoesNotExist()
    }

    @Test
    fun nextReminderCard_whenNoPendingButMissedExists_showsMissedWarningInsteadOfAllCompleted() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        composeTestRule.setContent {
            MediciTheme {
                com.mediciplanner.app.ui.screens.home.components.NextReminderCard(
                    reminder = null,
                    medicine = null,
                    schedule = null,
                    hasMedicinesToday = true,
                    missedCount = 2,
                    onMarkAsTaken = {}
                )
            }
        }
        composeTestRule.onNodeWithText(context.getString(R.string.track_missed_doses_summary, "২"))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.empty_state_c_title))
            .assertDoesNotExist()
        composeTestRule.onNodeWithText(context.getString(R.string.empty_state_c_desc))
            .assertDoesNotExist()
    }

    @Test
    fun noScheduledMedicines_showsNeutralInfoBanner_andTappingNavigatesToAddPrescription() = runBlocking<Unit> {
        val fixedToday = LocalDate.of(2026, 12, 10)
        val context = ApplicationProvider.getApplicationContext<Context>()
        var navigatedToPrescription = false

        val vm = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            nowProvider = { LocalDateTime.of(fixedToday, LocalTime.of(8, 0)) }
        ).also { createdViewModels.add(it) }

        composeTestRule.setContent {
            MediciTheme {
                TrackScreen(
                    trackViewModelOverride = vm,
                    onNavigateToPrescription = { navigatedToPrescription = true }
                )
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.nodeExists("missed_summary_card") &&
                composeTestRule.nodeExists("track_empty_state")
        }

        composeTestRule.onNodeWithText(context.getString(R.string.track_no_medicines_banner))
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.track_no_missed_doses))
            .assertDoesNotExist()
        composeTestRule.onNodeWithText(context.getString(R.string.track_all_good_message))
            .assertDoesNotExist()

        composeTestRule.onNodeWithTag("missed_summary_card").performScrollTo().performClick()
        assertTrue(navigatedToPrescription)
    }

    @Test
    fun hasScheduledMedicineWithZeroDoses_showsDateRelativeNeutralCopy_withoutDuplicateFutureBanner() = runBlocking<Unit> {
        val fixedToday = LocalDate.of(2026, 12, 10)
        val pastEmptyDate = fixedToday.minusDays(2)
        val futureEmptyDate = fixedToday.plusDays(3)
        val context = ApplicationProvider.getApplicationContext<Context>()

        // Medicine is only active on fixedToday + 1 (duration 1 day)
        val activeStart = fixedToday.plusDays(1)
        val presc = PrescriptionEntity(
            id = "pres-zero-dose",
            date = activeStart.format(DateTimeFormatter.ISO_LOCAL_DATE),
            doctorName = "ডা. কামাল",
            createdAt = "${activeStart}T07:00:00"
        )
        val med = MedicineEntity(
            id = "med-zero-dose",
            prescriptionId = presc.id,
            name = "সেফিক্সিম",
            type = MedicineType.CAPSULE,
            strength = 200.0,
            strengthUnit = "mg",
            durationDays = 1,
            foodRule = FoodRule.AFTER,
            createdAt = "${activeStart}T07:00:00"
        )
        val sched = DoseScheduleEntity(
            id = "sched-zero-dose",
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
            nowProvider = { LocalDateTime.of(fixedToday, LocalTime.of(8, 0)) }
        ).also { createdViewModels.add(it) }

        composeTestRule.setContent {
            MediciTheme {
                TrackScreen(trackViewModelOverride = vm)
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.nodeExists("missed_summary_card") &&
                composeTestRule.nodeExists("track_empty_state")
        }

        // Today (0 doses, hasScheduledMedicine = true)
        composeTestRule.onNodeWithText(context.getString(R.string.track_today_no_scheduled_doses))
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.track_today_empty_state_desc))
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.empty_track_desc))
            .assertDoesNotExist()
        composeTestRule.onNodeWithText(context.getString(R.string.track_no_missed_doses))
            .assertDoesNotExist()
        composeTestRule.onNodeWithText(context.getString(R.string.track_all_good_message))
            .assertDoesNotExist()

        // Past empty date
        vm.selectDate(pastEmptyDate)
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            try {
                composeTestRule.onNodeWithText(context.getString(R.string.track_past_no_scheduled_doses))
                    .assertExists()
                true
            } catch (_: AssertionError) {
                false
            }
        }
        composeTestRule.onNodeWithText(context.getString(R.string.track_past_no_scheduled_doses))
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.track_past_empty_state_desc))
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.empty_track_desc))
            .assertDoesNotExist()
        composeTestRule.onNodeWithText(context.getString(R.string.track_past_no_missed_doses))
            .assertDoesNotExist()

        // Future empty date: top banner shows track_future_no_scheduled_doses, EmptyStateView uses consistent future empty description
        vm.selectDate(futureEmptyDate)
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            try {
                composeTestRule.onNodeWithText(context.getString(R.string.track_future_no_scheduled_doses))
                    .assertExists()
                true
            } catch (_: AssertionError) {
                false
            }
        }
        composeTestRule.onNodeWithText(context.getString(R.string.track_future_no_scheduled_doses))
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onAllNodesWithText(context.getString(R.string.track_upcoming_date_banner))
            .assertCountEquals(0)
        composeTestRule.onNodeWithText(context.getString(R.string.track_future_empty_state_desc))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun progressRing_usesDateAwareTitles_andExcludesMissedFromPendingCount() = runBlocking<Unit> {
        val fixedToday = LocalDate.of(2026, 12, 10)
        val pastDate = fixedToday.minusDays(1)
        val futureDate = fixedToday.plusDays(1)
        val context = ApplicationProvider.getApplicationContext<Context>()

        val schedules = listOf(
            DoseScheduleEntity(
                id = "sched-pr-1",
                medicineId = "med-track-align",
                slot = DoseSlot.MORNING,
                time = "08:00",
                doseAmount = 1.0,
                doseUnit = "টি"
            ),
            DoseScheduleEntity(
                id = "sched-pr-2",
                medicineId = "med-track-align",
                slot = DoseSlot.NOON,
                time = "13:00",
                doseAmount = 1.0,
                doseUnit = "টি"
            ),
            DoseScheduleEntity(
                id = "sched-pr-3",
                medicineId = "med-track-align",
                slot = DoseSlot.NIGHT,
                time = "21:00",
                doseAmount = 1.0,
                doseUnit = "টি"
            )
        )
        seedSamplePrescription(pastDate, schedules)

        // On today: 1 taken, 1 missed, 1 pending
        reminderRepository.insertReminder(
            ReminderEntity(
                id = "rem-pr-taken",
                doseScheduleId = "sched-pr-1",
                scheduledAt = "${fixedToday}T08:00:00",
                status = ReminderStatus.TAKEN,
                takenAt = "${fixedToday}T08:05:00"
            )
        )
        reminderRepository.insertReminder(
            ReminderEntity(
                id = "rem-pr-missed",
                doseScheduleId = "sched-pr-2",
                scheduledAt = "${fixedToday}T13:00:00",
                status = ReminderStatus.MISSED
            )
        )

        val vm = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            nowProvider = { LocalDateTime.of(fixedToday, LocalTime.of(16, 0)) }
        ).also { createdViewModels.add(it) }

        composeTestRule.setContent {
            MediciTheme {
                TrackScreen(trackViewModelOverride = vm)
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.nodeExists("progress_ring_missed_value", useUnmergedTree = true)
        }

        // Today keeps "আজকের অগ্রগতি"; Pending shows 1 টি (excludes 1 missed), Missed shows 1 টি
        composeTestRule.onNodeWithTag("progress_ring_title", useUnmergedTree = true)
            .assertTextEquals(context.getString(R.string.progress_title))
        composeTestRule.onNodeWithTag("progress_ring_pending_value", useUnmergedTree = true)
            .assertTextEquals("১ ${context.getString(R.string.unit_ti)}")
        composeTestRule.onNodeWithTag("progress_ring_missed_value", useUnmergedTree = true)
            .assertTextEquals("১ ${context.getString(R.string.unit_ti)}")

        // Past date shows "এই দিনের অগ্রগতি" and not "আজকের অগ্রগতি"
        vm.selectDate(pastDate)
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            try {
                composeTestRule.onNodeWithTag("progress_ring_title", useUnmergedTree = true)
                    .assertTextEquals(context.getString(R.string.progress_title_past))
                true
            } catch (_: AssertionError) {
                false
            }
        }
        composeTestRule.onNodeWithTag("progress_ring_title", useUnmergedTree = true)
            .assertTextEquals(context.getString(R.string.progress_title_past))
        composeTestRule.onNodeWithText(context.getString(R.string.progress_title), useUnmergedTree = true)
            .assertDoesNotExist()
        composeTestRule.onNodeWithTag("progress_ring_pending_value", useUnmergedTree = true)
            .assertTextEquals("৩ ${context.getString(R.string.unit_ti)}")
        composeTestRule.onNodeWithTag("progress_ring_missed_value", useUnmergedTree = true)
            .assertDoesNotExist()

        // Future date shows "আগাম দিনের অগ্রগতি" and not "আজকের অগ্রগতি"
        vm.selectDate(futureDate)
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            try {
                composeTestRule.onNodeWithTag("progress_ring_title", useUnmergedTree = true)
                    .assertTextEquals(context.getString(R.string.progress_title_future))
                true
            } catch (_: AssertionError) {
                false
            }
        }
        composeTestRule.onNodeWithTag("progress_ring_title", useUnmergedTree = true)
            .assertTextEquals(context.getString(R.string.progress_title_future))
        composeTestRule.onNodeWithText(context.getString(R.string.progress_title), useUnmergedTree = true)
            .assertDoesNotExist()
    }

    @Test
    fun missedDosesBottomSheet_singleTakeNowAndTakeAll_updateDatabaseAndCloseSheet() = runBlocking<Unit> {
        val fixedToday = LocalDate.of(2026, 12, 10)
        val schedules = listOf(
            DoseScheduleEntity(
                id = "sched-ms-1",
                medicineId = "med-track-align",
                slot = DoseSlot.MORNING,
                time = "08:00",
                doseAmount = 1.0,
                doseUnit = "টি"
            ),
            DoseScheduleEntity(
                id = "sched-ms-2",
                medicineId = "med-track-align",
                slot = DoseSlot.MORNING,
                time = "09:00",
                doseAmount = 1.0,
                doseUnit = "টি"
            ),
            DoseScheduleEntity(
                id = "sched-ms-3",
                medicineId = "med-track-align",
                slot = DoseSlot.NOON,
                time = "13:00",
                doseAmount = 1.0,
                doseUnit = "টি"
            )
        )
        seedSamplePrescription(fixedToday.minusDays(1), schedules)
        schedules.forEachIndexed { index, sched ->
            reminderRepository.insertReminder(
                ReminderEntity(
                    id = "rem-ms-${index + 1}",
                    doseScheduleId = sched.id,
                    scheduledAt = "${fixedToday}T${sched.time}:00",
                    status = ReminderStatus.MISSED
                )
            )
        }

        val vm = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            nowProvider = { LocalDateTime.of(fixedToday, LocalTime.of(16, 0)) }
        ).also { createdViewModels.add(it) }

        composeTestRule.setContent {
            MediciTheme {
                TrackScreen(trackViewModelOverride = vm)
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.nodeExists("missed_summary_card") &&
                composeTestRule.nodeExists("history_dose_sched-ms-1")
        }

        // Open MissedDosesBottomSheet from summary card
        composeTestRule.onNodeWithTag("missed_summary_card").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.nodeExists("missed_doses_bottom_sheet") &&
                composeTestRule.nodeExists("missed_sheet_item_sched-ms-1") &&
                composeTestRule.nodeExists("missed_sheet_item_sched-ms-2") &&
                composeTestRule.nodeExists("missed_sheet_item_sched-ms-3")
        }
        composeTestRule.onNodeWithTag("take_all_missed_button").performScrollTo().assertIsDisplayed()

        // Mark a single missed dose taken from inside the sheet
        composeTestRule.onNodeWithTag("take_now_btn_sched-ms-1").performScrollTo().performClick()
        withTimeout(3_000) {
            while (database.reminderDao().getAllReminders().first().none {
                    it.doseScheduleId == "sched-ms-1" && it.status == ReminderStatus.TAKEN
                }
            ) {
                delay(10)
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.nodeExists("missed_sheet_item_sched-ms-1")
        }
        // Sheet stays open with the remaining two missed doses
        composeTestRule.onNodeWithTag("missed_doses_bottom_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("missed_sheet_item_sched-ms-2").assertExists()
        composeTestRule.onNodeWithTag("missed_sheet_item_sched-ms-3").assertExists()

        // Mark all remaining missed doses taken and verify sheet closes
        composeTestRule.onNodeWithTag("take_all_missed_button").performScrollTo().performClick()
        withTimeout(3_000) {
            while (database.reminderDao().getAllReminders().first().any {
                    it.status != ReminderStatus.TAKEN
                }
            ) {
                delay(10)
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.nodeExists("missed_doses_bottom_sheet")
        }
        assertEquals(
            3,
            database.reminderDao().getAllReminders().first().count { it.status == ReminderStatus.TAKEN }
        )
    }

    @Test
    fun lateDoseConfirmDialog_cancelLeavesPending_confirmMarksTaken() = runBlocking<Unit> {
        val fixedToday = LocalDate.of(2026, 12, 10)
        val schedules = listOf(
            DoseScheduleEntity(
                id = "sched-late-morning",
                medicineId = "med-track-align",
                slot = DoseSlot.MORNING,
                time = "08:00",
                doseAmount = 1.0,
                doseUnit = "টি"
            )
        )
        seedSamplePrescription(fixedToday.minusDays(1), schedules)

        // 14:00 is past MORNING window (05:30..11:00) with no DB reminder yet -> triggers LateDoseConfirmDialog
        val vm = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            nowProvider = { LocalDateTime.of(fixedToday, LocalTime.of(14, 0)) }
        ).also { createdViewModels.add(it) }

        composeTestRule.setContent {
            MediciTheme {
                TrackScreen(trackViewModelOverride = vm)
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.nodeExists("track_mark_taken_sched-late-morning")
        }

        // First tap opens LateDoseConfirmDialog; cancelling must not record anything
        composeTestRule.onNodeWithTag("track_mark_taken_sched-late-morning")
            .performScrollTo()
            .assertIsEnabled()
            .performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.nodeExists("late_dose_confirm_action") &&
                composeTestRule.nodeExists("late_dose_confirm_cancel")
        }
        composeTestRule.onNodeWithTag("late_dose_confirm_cancel").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.nodeExists("late_dose_confirm_action")
        }
        assertTrue(database.reminderDao().getAllReminders().first().isEmpty())

        // Second tap and confirm records the dose as TAKEN
        composeTestRule.onNodeWithTag("track_mark_taken_sched-late-morning")
            .performScrollTo()
            .performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.nodeExists("late_dose_confirm_action")
        }
        composeTestRule.onNodeWithTag("late_dose_confirm_action").performClick()
        withTimeout(3_000) {
            while (database.reminderDao().getAllReminders().first().none {
                    it.doseScheduleId == "sched-late-morning" && it.status == ReminderStatus.TAKEN
                }
            ) {
                delay(10)
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.nodeExists("late_dose_confirm_action")
        }
    }

    @Test
    fun dateStrip_uiTapSwitchesBetweenEmptyAndActiveDates() = runBlocking<Unit> {
        val fixedToday = LocalDate.of(2026, 12, 10)
        val pastEmpty = fixedToday.minusDays(1)
        val futureEmpty = fixedToday.plusDays(1)
        val context = ApplicationProvider.getApplicationContext<Context>()

        // Medicine is active ONLY on fixedToday (durationDays = 1)
        val presc = PrescriptionEntity(
            id = "pres-date-switch",
            date = fixedToday.format(DateTimeFormatter.ISO_LOCAL_DATE),
            doctorName = "ডা. কামাল",
            createdAt = "${fixedToday}T07:00:00"
        )
        val med = MedicineEntity(
            id = "med-date-switch",
            prescriptionId = presc.id,
            name = "সেফিক্সিম",
            type = MedicineType.CAPSULE,
            strength = 200.0,
            strengthUnit = "mg",
            durationDays = 1,
            foodRule = FoodRule.AFTER,
            createdAt = "${fixedToday}T07:00:00"
        )
        val sched = DoseScheduleEntity(
            id = "sched-date-switch",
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
            nowProvider = { LocalDateTime.of(fixedToday, LocalTime.of(8, 0)) }
        ).also { createdViewModels.add(it) }

        composeTestRule.setContent {
            MediciTheme {
                TrackScreen(trackViewModelOverride = vm)
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.nodeExists("history_dose_sched-date-switch") &&
                composeTestRule.nodeExists("date_item_$fixedToday")
        }
        composeTestRule.waitForIdle()
        val initialRowBounds = composeTestRule.onNodeWithTag("date_strip_row")
            .fetchSemanticsNode().boundsInRoot
        val initialTodayBounds = composeTestRule.onNodeWithTag("date_item_$fixedToday")
            .fetchSemanticsNode().boundsInRoot
        val tolerancePx = with(composeTestRule.density) { 4.dp.toPx() }
        val initialRowCenterX = (initialRowBounds.left + initialRowBounds.right) / 2f
        val initialTodayCenterX = (initialTodayBounds.left + initialTodayBounds.right) / 2f
        assertTrue(
            "Expected today ($initialTodayCenterX) centered within ${tolerancePx}px of date_strip_row center ($initialRowCenterX)",
            abs(initialTodayCenterX - initialRowCenterX) <= tolerancePx
        )

        // Tap past empty date in DateStrip
        composeTestRule.onNodeWithTag("date_strip_row")
            .performScrollToNode(hasTestTag("date_item_$pastEmpty"))
        composeTestRule.onNodeWithTag("date_item_$pastEmpty").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.nodeExists("history_dose_sched-date-switch") &&
                composeTestRule.nodeExists("track_empty_state")
        }
        assertEquals(pastEmpty, vm.selectedDate.value)
        composeTestRule.onNodeWithText(context.getString(R.string.track_past_no_scheduled_doses))
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.track_past_empty_state_desc))
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.empty_track_desc))
            .assertDoesNotExist()

        // Tap future empty date in DateStrip
        composeTestRule.onNodeWithTag("date_strip_row")
            .performScrollToNode(hasTestTag("date_item_$futureEmpty"))
        composeTestRule.onNodeWithTag("date_item_$futureEmpty").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            vm.selectedDate.value == futureEmpty &&
                composeTestRule.nodeExists("track_empty_state")
        }
        composeTestRule.onNodeWithText(context.getString(R.string.track_future_no_scheduled_doses))
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onAllNodesWithText(context.getString(R.string.track_upcoming_date_banner))
            .assertCountEquals(0)
        composeTestRule.onNodeWithText(context.getString(R.string.track_future_empty_state_desc))
            .performScrollTo()
            .assertIsDisplayed()

        // Tap today in DateStrip -> active dose card returns
        composeTestRule.onNodeWithTag("date_strip_row")
            .performScrollToNode(hasTestTag("date_item_$fixedToday"))
        composeTestRule.onNodeWithTag("date_item_$fixedToday").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.nodeExists("history_dose_sched-date-switch")
        }
        assertEquals(fixedToday, vm.selectedDate.value)
    }

    @Test
    fun dateStrip_preservesScrollAndSelectionAcrossTabRestore() = runBlocking<Unit> {
        val fixedToday = LocalDate.of(2026, 12, 10)
        val pastEdge = fixedToday.minusDays(7)
        val vm = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            nowProvider = { LocalDateTime.of(fixedToday, LocalTime.of(9, 0)) }
        ).also { createdViewModels.add(it) }

        val showTrackState = mutableStateOf(true)
        composeTestRule.setContent {
            val stateHolder = rememberSaveableStateHolder()
            val showTrack by showTrackState
            MediciTheme {
                if (showTrack) {
                    stateHolder.SaveableStateProvider("track") {
                        TrackScreen(trackViewModelOverride = vm)
                    }
                }
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.nodeExists("date_item_$fixedToday")
        }
        composeTestRule.waitForIdle()

        // Scroll to the earliest date and select it
        composeTestRule.onNodeWithTag("date_strip_row")
            .performScrollToNode(hasTestTag("date_item_$pastEdge"))
        composeTestRule.onNodeWithTag("date_item_$pastEdge").performClick()
        composeTestRule.waitForIdle()
        assertEquals(pastEdge, vm.selectedDate.value)
        val boundsBeforeLeave = composeTestRule.onNodeWithTag("date_item_$pastEdge")
            .fetchSemanticsNode().boundsInRoot

        // Simulate switching away to another bottom-nav tab (saveState) and returning (restoreState)
        showTrackState.value = false
        composeTestRule.waitForIdle()
        showTrackState.value = true
        composeTestRule.waitForIdle()

        assertEquals(pastEdge, vm.selectedDate.value)
        val boundsAfterReturn = composeTestRule.onNodeWithTag("date_item_$pastEdge")
            .fetchSemanticsNode().boundsInRoot
        val tolerancePx = with(composeTestRule.density) { 4.dp.toPx() }
        assertTrue(
            "Expected scrolled position for $pastEdge to persist across tab restore (before=${boundsBeforeLeave.left}, after=${boundsAfterReturn.left})",
            abs(boundsAfterReturn.left - boundsBeforeLeave.left) <= tolerancePx
        )
    }

    @Test
    fun dateStrip_recentersSelectedDateWhenViewportWidthChanges() = runBlocking<Unit> {
        val fixedToday = LocalDate.of(2026, 12, 10)
        val pastEdge = fixedToday.minusDays(7)
        val vm = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            nowProvider = { LocalDateTime.of(fixedToday, LocalTime.of(9, 0)) }
        ).also { createdViewModels.add(it) }

        val viewportWidthState = mutableStateOf(260.dp)
        composeTestRule.setContent {
            val viewportWidth by viewportWidthState
            MediciTheme {
                Box(modifier = Modifier.width(viewportWidth)) {
                    TrackScreen(trackViewModelOverride = vm)
                }
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.nodeExists("date_item_$fixedToday")
        }
        composeTestRule.waitForIdle()

        val tolerancePx = with(composeTestRule.density) { 4.dp.toPx() }
        val narrowRowBounds = composeTestRule.onNodeWithTag("date_strip_row")
            .fetchSemanticsNode().boundsInRoot
        val narrowTodayBounds = composeTestRule.onNodeWithTag("date_item_$fixedToday")
            .fetchSemanticsNode().boundsInRoot
        val narrowRowCenterX = (narrowRowBounds.left + narrowRowBounds.right) / 2f
        val narrowTodayCenterX = (narrowTodayBounds.left + narrowTodayBounds.right) / 2f
        assertTrue(
            "Expected today ($narrowTodayCenterX) centered within ${tolerancePx}px at 260.dp (rowCenter=$narrowRowCenterX)",
            abs(narrowTodayCenterX - narrowRowCenterX) <= tolerancePx
        )

        // Scroll away without changing selection so re-centering must actively move scroll state.
        composeTestRule.onNodeWithTag("date_strip_row")
            .performScrollToNode(hasTestTag("date_item_$pastEdge"))
        composeTestRule.waitForIdle()
        assertEquals(fixedToday, vm.selectedDate.value)

        // Simulate a viewport width change (resize/rotation/fold).
        viewportWidthState.value = 400.dp
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            val currentRowBounds = composeTestRule.onNodeWithTag("date_strip_row")
                .fetchSemanticsNode().boundsInRoot
            currentRowBounds.width > narrowRowBounds.width + tolerancePx &&
                composeTestRule.nodeExists("date_item_$fixedToday")
        }
        composeTestRule.waitForIdle()

        val wideRowBounds = composeTestRule.onNodeWithTag("date_strip_row")
            .fetchSemanticsNode().boundsInRoot
        val wideTodayBounds = composeTestRule.onNodeWithTag("date_item_$fixedToday")
            .fetchSemanticsNode().boundsInRoot
        val wideRowCenterX = (wideRowBounds.left + wideRowBounds.right) / 2f
        val wideTodayCenterX = (wideTodayBounds.left + wideTodayBounds.right) / 2f
        assertTrue(
            "Expected date_strip_row to widen (narrow=${narrowRowBounds.width}, wide=${wideRowBounds.width})",
            wideRowBounds.width > narrowRowBounds.width + tolerancePx
        )
        assertTrue(
            "Expected today ($wideTodayCenterX) re-centered within ${tolerancePx}px at 400.dp (rowCenter=$wideRowCenterX)",
            abs(wideTodayCenterX - wideRowCenterX) <= tolerancePx
        )
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.nodeExists(
        tag: String,
        useUnmergedTree: Boolean = false
    ): Boolean {
        return try {
            onNodeWithTag(tag, useUnmergedTree = useUnmergedTree).assertExists()
            true
        } catch (_: AssertionError) {
            false
        }
    }
}
