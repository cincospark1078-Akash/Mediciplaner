package com.mediciplanner.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.core.util.slotWindowTimes
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.repository.FollowUpRepository
import com.mediciplanner.app.notification.ReminderScheduler
import com.mediciplanner.app.ui.components.AccessibleTimeInputDialog
import com.mediciplanner.app.ui.screens.followup.FollowUpAddEditSheet
import com.mediciplanner.app.ui.screens.followup.FollowUpViewModel
import com.mediciplanner.app.ui.screens.prescription.DraftMedicine
import com.mediciplanner.app.ui.screens.prescription.DraftSchedule
import com.mediciplanner.app.ui.screens.prescription.components.Card3ScheduleDose
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TimeInputDialogTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var database: MediciDatabase

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        database.close()
    }

    @Test
    fun testAccessibleTimeInputDialogConfirmAndDismiss() {
        var confirmedHour = -1
        var confirmedMinute = -1
        var dismissed = false

        composeTestRule.setContent {
            MediciTheme {
                AccessibleTimeInputDialog(
                    initialHour = 14,
                    initialMinute = 35,
                    is24Hour = true,
                    onConfirm = { h, m ->
                        confirmedHour = h
                        confirmedMinute = m
                    },
                    onDismiss = { dismissed = true }
                )
            }
        }

        composeTestRule.onNodeWithTag("time_input_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("time_input_field").assertIsDisplayed()
        composeTestRule.onNodeWithTag("time_input_confirm_button").assertIsDisplayed().performClick()

        assertEquals(14, confirmedHour)
        assertEquals(35, confirmedMinute)

        composeTestRule.onNodeWithTag("time_input_cancel_button").assertIsDisplayed().performClick()
        assertTrue(dismissed)
    }

    @Test
    fun testCard3ScheduleDoseOpensTimeInputDialog() {
        var updatedSlot: DoseSlot? = null
        var updatedTime: String? = null
        val draftMedicine = DraftMedicine(
            name = "Napa",
            type = MedicineType.TABLET,
            schedules = listOf(
                DraftSchedule(
                    slot = DoseSlot.MORNING,
                    time = "08:30",
                    doseAmount = "1",
                    doseUnit = "টি",
                    isExpanded = true
                )
            )
        )

        composeTestRule.setContent {
            MediciTheme {
                Card3ScheduleDose(
                    draftMedicine = draftMedicine,
                    onToggleSlot = {},
                    onToggleExpanded = {},
                    onTimeChanged = { slot, time ->
                        updatedSlot = slot
                        updatedTime = time
                    },
                    onAmountChanged = { _, _ -> },
                    onUnitChanged = { _, _ -> },
                    onSlotFoodRuleChanged = { _, _ -> }
                )
            }
        }

        composeTestRule.onNodeWithTag("slot_time_row_morning").performClick()
        composeTestRule.onNodeWithTag("time_input_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("time_input_field").assertIsDisplayed()
        composeTestRule.onNodeWithTag("time_input_confirm_button").performClick()

        assertEquals(DoseSlot.MORNING, updatedSlot)
        assertEquals("08:30", updatedTime)
        composeTestRule.onNodeWithTag("time_input_dialog").assertDoesNotExist()
    }

    @Test
    fun testFollowUpAddEditSheetOpensTimeInputDialog() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val followUpViewModel = FollowUpViewModel(
            FollowUpRepository(database.followUpDao()),
            ReminderScheduler(context)
        )

        composeTestRule.setContent {
            MediciTheme {
                FollowUpAddEditSheet(
                    viewModel = followUpViewModel,
                    onDismiss = {},
                    onDelete = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(300)

        composeTestRule.onNodeWithTag("doctor_visit_time_clickable")
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag("time_input_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("time_input_field").assertIsDisplayed()
        composeTestRule.onNodeWithTag("time_input_cancel_button").performClick()
        composeTestRule.onNodeWithTag("time_input_dialog").assertDoesNotExist()
    }

    @Test
    fun testAccessibleTimeInputDialogClampsAboveMaxAndShowsRangeHelper() {
        val window = requireNotNull(slotWindowTimes(DoseSlot.MORNING))
        var confirmedHour = -1
        var confirmedMinute = -1

        composeTestRule.setContent {
            MediciTheme {
                AccessibleTimeInputDialog(
                    initialHour = 23,
                    initialMinute = 0,
                    is24Hour = false,
                    minTime = window.first,
                    maxTime = window.second,
                    slotLabel = "সকাল",
                    onConfirm = { h, m ->
                        confirmedHour = h
                        confirmedMinute = m
                    },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("time_input_allowed_range")
            .assertIsDisplayed()
            .assertTextEquals("সকাল: ০৬:০০ AM – ১১:০০ AM এর মধ্যে সময় নির্বাচন করুন")
        composeTestRule.onNodeWithTag("time_input_confirm_button").performClick()

        assertEquals(11, confirmedHour)
        assertEquals(0, confirmedMinute)
    }

    @Test
    fun testAccessibleTimeInputDialogClampsBelowMinForMorning() {
        val window = requireNotNull(slotWindowTimes(DoseSlot.MORNING))
        var confirmedHour = -1
        var confirmedMinute = -1

        composeTestRule.setContent {
            MediciTheme {
                AccessibleTimeInputDialog(
                    initialHour = 3,
                    initialMinute = 15,
                    is24Hour = true,
                    minTime = window.first,
                    maxTime = window.second,
                    slotLabel = "সকাল",
                    onConfirm = { h, m ->
                        confirmedHour = h
                        confirmedMinute = m
                    },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("time_input_allowed_range")
            .assertIsDisplayed()
            .assertTextEquals("সকাল: ০৬:০০ – ১১:০০ এর মধ্যে সময় নির্বাচন করুন")
        composeTestRule.onNodeWithTag("time_input_confirm_button").performClick()

        assertEquals(6, confirmedHour)
        assertEquals(0, confirmedMinute)
    }

    @Test
    fun testCard3ScheduleDoseClampsMorningAndLeavesCustomUnclamped() {
        val updatedTimes = mutableMapOf<DoseSlot, String>()
        val draftMedicine = DraftMedicine(
            name = "Napa",
            type = MedicineType.TABLET,
            schedules = listOf(
                DraftSchedule(
                    slot = DoseSlot.MORNING,
                    time = "23:00",
                    doseAmount = "1",
                    doseUnit = "টি",
                    isExpanded = true
                ),
                DraftSchedule(
                    slot = DoseSlot.CUSTOM,
                    time = "23:45",
                    doseAmount = "1",
                    doseUnit = "টি",
                    isExpanded = true
                )
            )
        )

        composeTestRule.setContent {
            MediciTheme {
                Card3ScheduleDose(
                    draftMedicine = draftMedicine,
                    onToggleSlot = {},
                    onToggleExpanded = {},
                    onTimeChanged = { slot, time ->
                        updatedTimes[slot] = time
                    },
                    onAmountChanged = { _, _ -> },
                    onUnitChanged = { _, _ -> },
                    onSlotFoodRuleChanged = { _, _ -> }
                )
            }
        }

        // Fixed MORNING slot clamps 23:00 -> 11:00 and displays range helper
        composeTestRule.onNodeWithTag("slot_time_row_morning").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("time_input_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("time_input_allowed_range").assertIsDisplayed()
        composeTestRule.onNodeWithTag("time_input_confirm_button").performClick()
        assertEquals("11:00", updatedTimes[DoseSlot.MORNING])

        // CUSTOM slot stays unrestricted and hides range helper
        composeTestRule.onNodeWithTag("slot_time_row_custom").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("time_input_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("time_input_allowed_range").assertDoesNotExist()
        composeTestRule.onNodeWithTag("time_input_confirm_button").performClick()
        assertEquals("23:45", updatedTimes[DoseSlot.CUSTOM])
    }
}
