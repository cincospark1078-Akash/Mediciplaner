package com.mediciplanner.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.MissReason
import com.mediciplanner.app.ui.screens.home.components.MedicineCard
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class MedicineCardMissReasonTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun sampleMedicine(id: String = "med-miss-1"): MedicineEntity = MedicineEntity(
        id = id,
        prescriptionId = "pres-1",
        name = "নাপা",
        type = MedicineType.TABLET,
        strength = 500.0,
        strengthUnit = "mg",
        durationDays = 7,
        foodRule = FoodRule.AFTER,
        createdAt = "2026-11-29T08:00:00"
    )

    private fun sampleSchedule(medicineId: String = "med-miss-1"): DoseScheduleEntity = DoseScheduleEntity(
        id = "sched-1",
        medicineId = medicineId,
        slot = DoseSlot.MORNING,
        time = "08:00",
        doseAmount = 1.0,
        doseUnit = "টি"
    )

    @Test
    fun tappingNotTakenButton_opensMenuWithThreeReasons_andInvokesOnMarkAsMissed() {
        val med = sampleMedicine()
        val sched = sampleSchedule(med.id)
        val recordedReasons = mutableListOf<MissReason>()
        var takeClicked = 0

        composeTestRule.setContent {
            MediciTheme {
                MedicineCard(
                    medicine = med,
                    schedule = sched,
                    isTaken = false,
                    isSlotActive = true,
                    onMarkAsTaken = { takeClicked++ },
                    onMarkAsMissed = { reason -> recordedReasons.add(reason) }
                )
            }
        }
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()

        // Existing take button remains intact
        composeTestRule.onNodeWithTag("medicine_card_take_button_${med.id}")
            .assertIsDisplayed()
            .assertTextContains("গ্রহণ করেছি")

        val missButton = composeTestRule.onNodeWithTag("medicine_card_miss_button_${med.id}")
        missButton.assertIsDisplayed().assertTextContains("নিইনি")

        // 1. Open menu -> verify all three options displayed -> tap "ওষুধ নেই"
        missButton.performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_miss_reason_menu_${med.id}").assertIsDisplayed()
        composeTestRule.onNodeWithText("ওষুধ নেই").assertIsDisplayed()
        composeTestRule.onNodeWithText("ভুলে গিয়েছিলাম").assertIsDisplayed()
        composeTestRule.onNodeWithText("ইচ্ছাকৃতভাবে নিইনি").assertIsDisplayed()
        composeTestRule.onNodeWithTag("miss_reason_unavailable_${med.id}").performClick()
        composeTestRule.waitForIdle()

        // 2. Reopen menu -> tap "ভুলে গিয়েছিলাম"
        missButton.performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("miss_reason_forgotten_${med.id}").performClick()
        composeTestRule.waitForIdle()

        // 3. Reopen menu -> tap "ইচ্ছাকৃতভাবে নিইনি"
        missButton.performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("miss_reason_intentional_${med.id}").performClick()
        composeTestRule.waitForIdle()

        assertEquals(
            listOf(
                MissReason.UNAVAILABLE,
                MissReason.FORGOTTEN,
                MissReason.INTENTIONAL_SKIP
            ),
            recordedReasons
        )
        assertEquals(0, takeClicked)
    }
}
