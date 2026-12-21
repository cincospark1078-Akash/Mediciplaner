package com.mediciplanner.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.nodeExists(tag: String): Boolean {
        return try {
            onNodeWithTag(tag).assertExists()
            true
        } catch (_: AssertionError) {
            false
        }
    }
}
