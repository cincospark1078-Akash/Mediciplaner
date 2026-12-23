package com.mediciplanner.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.core.util.isSlotEnabled
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.ui.screens.home.components.MedicineCard
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class HomeSlotEnableUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun sampleMedicine(id: String = "med-slot-ui"): MedicineEntity = MedicineEntity(
        id = id,
        prescriptionId = "pres-slot-ui",
        name = "সেফালোস্পোরিন",
        type = MedicineType.TABLET,
        strength = 500.0,
        strengthUnit = "mg",
        durationDays = 7,
        foodRule = FoodRule.AFTER,
        createdAt = "2026-11-18T08:00:00"
    )

    private fun morningSchedule(): DoseScheduleEntity = DoseScheduleEntity(
        id = "sched-morning-ui",
        medicineId = "med-slot-ui",
        slot = DoseSlot.MORNING,
        time = "08:00",
        doseAmount = 1.0,
        doseUnit = "টি"
    )

    @Test
    fun disabledSlot_disablesTakeButton_showsNotTimeYet_andStillOpensDetailsOnCardTap() {
        val med = sampleMedicine()
        val sched = morningSchedule()
        val enabledAt0529 = isSlotEnabled(LocalTime.of(5, 29), sched.slot)
        var takenClicks = 0
        var detailCardClicks = 0

        composeTestRule.setContent {
            MediciTheme {
                MedicineCard(
                    medicine = med,
                    schedule = sched,
                    isTaken = false,
                    isSlotActive = enabledAt0529,
                    isSlotPast = false,
                    onMarkAsTaken = { takenClicks++ },
                    onClick = { detailCardClicks++ }
                )
            }
        }
        composeTestRule.mainClock.advanceTimeBy(300)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_card_take_button_med-slot-ui")
            .assertIsDisplayed()
            .assertIsNotEnabled()
            .performClick()
        assertEquals(0, takenClicks)
        assertEquals(0, detailCardClicks)

        composeTestRule.onNodeWithTag("medicine_card_not_time_yet_med-slot-ui", useUnmergedTree = true)
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("সময় হয়নি")
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_card_miss_button_med-slot-ui")
            .assertDoesNotExist()

        // Tapping the medicine card still opens details even when CTA is grey/disabled
        composeTestRule.onNodeWithTag("medicine_card_med-slot-ui")
            .performTouchInput { click(percentOffset(0.5f, 0.2f)) }
        assertEquals(1, detailCardClicks)
    }

    @Test
    fun pastSlot_staysActionable_showsTimePassed_andLateTakeNeedsConfirmation() {
        val med = sampleMedicine()
        val sched = morningSchedule()
        var takenClicks = 0

        composeTestRule.setContent {
            MediciTheme {
                MedicineCard(
                    medicine = med,
                    schedule = sched,
                    isTaken = false,
                    isSlotActive = false,
                    isSlotPast = true,
                    onMarkAsTaken = { takenClicks++ },
                    onClick = {}
                )
            }
        }
        composeTestRule.mainClock.advanceTimeBy(300)
        composeTestRule.waitForIdle()

        // Both choices stay available: the app cannot know if the dose was taken but not logged.
        composeTestRule.onNodeWithTag("medicine_card_take_button_med-slot-ui").assertIsEnabled()
        composeTestRule.onNodeWithTag("medicine_card_miss_button_med-slot-ui").assertIsDisplayed()
        composeTestRule.onNodeWithText("সময় পেরিয়ে গেছে").assertIsDisplayed()
        composeTestRule.onNodeWithText("সময় হয়নি").assertDoesNotExist()

        // Late take: nothing is recorded until the user confirms.
        composeTestRule.onNodeWithTag("medicine_card_take_button_med-slot-ui").performClick()
        composeTestRule.waitForIdle()
        assertEquals(0, takenClicks)
        composeTestRule.onNodeWithTag("late_dose_confirm_cancel").performClick()
        composeTestRule.waitForIdle()
        assertEquals(0, takenClicks)

        composeTestRule.onNodeWithTag("medicine_card_take_button_med-slot-ui").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("late_dose_confirm_action").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, takenClicks)
    }

    @Test
    fun enabledSlot_enablesTakeButton_andHidesNotTimeYet() {
        val med = sampleMedicine()
        val sched = morningSchedule()
        val enabledAt0530 = isSlotEnabled(LocalTime.of(5, 30), sched.slot)
        var takenClicks = 0

        composeTestRule.setContent {
            MediciTheme {
                MedicineCard(
                    medicine = med,
                    schedule = sched,
                    isTaken = false,
                    isSlotActive = enabledAt0530,
                    onMarkAsTaken = { takenClicks++ }
                )
            }
        }
        composeTestRule.mainClock.advanceTimeBy(300)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_card_take_button_med-slot-ui")
            .assertIsDisplayed()
            .assertIsEnabled()
            .performClick()

        assertEquals(1, takenClicks)
        composeTestRule.onNodeWithText("সময় হয়নি").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_card_miss_button_med-slot-ui")
            .assertIsDisplayed()
    }
}
