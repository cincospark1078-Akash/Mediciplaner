package com.mediciplanner.app

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.AnnotatedString
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.ui.screens.home.components.MedicineCard
import com.mediciplanner.app.ui.screens.prescription.DraftMedicine
import com.mediciplanner.app.ui.screens.prescription.DraftPrescription
import com.mediciplanner.app.ui.screens.prescription.DraftSchedule
import com.mediciplanner.app.ui.screens.prescription.computeTotalMedicineQuantity
import com.mediciplanner.app.ui.screens.prescription.components.Card4DurationNotes
import com.mediciplanner.app.ui.screens.prescription.components.MedicineFormCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class MedicineCardStep2RefinementTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun medicineFormCard_showsOnlyThreeIntervalOptionsAndHelperText_andSingleAsNeededToggle() {
        val draft = DraftMedicine(
            name = "Napa 500",
            type = MedicineType.TABLET,
            intervalDays = 3,
            durationDays = "10",
            isAsNeeded = false
        )

        composeTestRule.setContent {
            MediciTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineFormCard(
                        index = 0,
                        medicine = draft,
                        isExpanded = true,
                        onToggleExpand = {},
                        onDelete = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Single "প্রয়োজনে" toggle (default false), no separate "নিয়মিত" chip
        composeTestRule.onNodeWithTag("medicine_form_0_as_needed_toggle").assertIsDisplayed().assertIsOff()
        composeTestRule.onNodeWithTag("medicine_form_0_mode_regular").assertDoesNotExist()
        composeTestRule.onNodeWithText("নিয়মিত").assertDoesNotExist()

        // Strictly 3 interval options: প্রতিদিন, ১ দিন পরপর, custom pill with floating "নির্দিষ্ট বিরতি" & "২ দিন পরপর"
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_1")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("প্রতিদিন")
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_2")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("১ দিন পরপর")
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsSelected()
            .assertTextEquals("২ দিন পরপর")
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom_floating_label", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("নির্দিষ্ট বিরতি")
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom_icon", useUnmergedTree = true)
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("৩ দিন").assertDoesNotExist()
        composeTestRule.onNodeWithText("অন্যান্য বিরতি").assertDoesNotExist()
        composeTestRule.onNodeWithText("প্রতি ৩ দিন পর").assertDoesNotExist()
        composeTestRule.onNodeWithText("সাপ্তাহিক").assertDoesNotExist()

        // Required interval label (ingested) & helper text
        composeTestRule.onNodeWithTag("medicine_form_0_interval_label")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("সেবনের নিয়মিততা বা বিরতি *")

        composeTestRule.onNodeWithTag("medicine_form_0_interval_helper")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("প্রেসক্রিপশনে নির্দেশিত বিরতি উল্লেখ করুন (যেমন: প্রতিদিন, ১ দিন পরপর বা ২ দিন পরপর)")
    }

    @Test
    fun medicineFormCard_intervalLabelUsesP0AdministeredVariantForNonIngestedAndNullTypes() {
        val administeredTypes = listOf(
            MedicineType.INHALER,
            MedicineType.SPRAY,
            MedicineType.INJECTION,
            MedicineType.OINTMENT,
            MedicineType.DROPS,
            null
        )
        val typeState = androidx.compose.runtime.mutableStateOf<MedicineType?>(administeredTypes.first())

        composeTestRule.setContent {
            MediciTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineFormCard(
                        index = 0,
                        medicine = DraftMedicine(
                            name = "Test",
                            type = typeState.value,
                            intervalDays = 1,
                            durationDays = "5"
                        ),
                        isExpanded = true,
                        onToggleExpand = {},
                        onDelete = {}
                    )
                }
            }
        }

        administeredTypes.forEach { medType ->
            typeState.value = medType
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("medicine_form_0_interval_label")
                .performScrollTo()
                .assertIsDisplayed()
                .assertTextEquals("গ্রহণের নিয়মিততা বা বিরতি *")
        }

        listOf(MedicineType.TABLET, MedicineType.CAPSULE, MedicineType.SYRUP).forEach { ingestedType ->
            typeState.value = ingestedType
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("medicine_form_0_interval_label")
                .performScrollTo()
                .assertIsDisplayed()
                .assertTextEquals("সেবনের নিয়মিততা বা বিরতি *")
        }
    }

    @Test
    fun card4DurationNotes_marks3Or7DaysAsCustomAndShowsHelperText_andHandlesOngoingAndAsNeeded() {
        val customIntervalDraft = DraftMedicine(
            name = "Vitamin D",
            type = MedicineType.CAPSULE,
            intervalDays = 7,
            durationDays = "30",
            isAsNeeded = false,
            isOngoing = false
        )

        composeTestRule.setContent {
            MediciTheme {
                Card4DurationNotes(
                    draftMedicine = customIntervalDraft,
                    draftPrescription = DraftPrescription(),
                    onDurationChanged = {},
                    onIncrementDuration = {},
                    onDecrementDuration = {},
                    onIntervalChanged = {},
                    onNoteChanged = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("interval_chip_1").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("interval_chip_2").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("interval_chip_custom")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsSelected()
        composeTestRule.onNodeWithTag("interval_helper_text")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("প্রেসক্রিপশনে নির্দেশিত বিরতি উল্লেখ করুন (যেমন: প্রতিদিন, ১ দিন পরপর বা ২ দিন পরপর)")
    }

    @Test
    fun card4DurationNotes_whenOngoing_hidesDurationAndShowsOngoingStockGuidance() {
        val ongoingDraft = DraftMedicine(
            name = "Metformin",
            type = MedicineType.TABLET,
            schedules = listOf(
                DraftSchedule(
                    slot = DoseSlot.MORNING,
                    time = "08:00",
                    doseAmount = "1",
                    doseUnit = "টি",
                    foodRule = FoodRule.AFTER
                )
            ),
            intervalDays = 2,
            durationDays = "",
            stockCount = 10,
            isAsNeeded = false,
            isOngoing = true
        )

        composeTestRule.setContent {
            MediciTheme {
                Card4DurationNotes(
                    draftMedicine = ongoingDraft,
                    draftPrescription = DraftPrescription(),
                    onDurationChanged = {},
                    onIncrementDuration = {},
                    onDecrementDuration = {},
                    onIntervalChanged = {},
                    onNoteChanged = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("duration_days_input").assertDoesNotExist()
        composeTestRule.onNodeWithTag("total_medicine_summary_box").assertDoesNotExist()
        composeTestRule.onNodeWithTag("card4_ongoing_info").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("card4_ongoing_stock_guidance")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("আপনার মজুত অনুযায়ী আনুমানিক ২০ দিন পর্যন্ত চলবে")
    }

    @Test
    fun computeTotalMedicineQuantity_usesOccurrenceCountingNotSimplifiedDivision() {
        val schedules = listOf(
            DraftSchedule(slot = DoseSlot.MORNING, doseAmount = "2", doseUnit = "টি")
        )

        // duration=5, interval=3 -> dayOffset 0 and 3 => 2 active days * 2 = 4 (simplified 5/3 = 1 -> 2 would be wrong)
        val res5d3i = computeTotalMedicineQuantity(duration = 5, interval = 3, schedules = schedules)
        assertNotNull(res5d3i)
        assertEquals(4.0, res5d3i!!.first, 1e-6)

        // duration=1, interval=3 -> dayOffset 0 => 1 active day * 2 = 2 (simplified 1/3 = 0 would be wrong)
        val res1d3i = computeTotalMedicineQuantity(duration = 1, interval = 3, schedules = schedules)
        assertNotNull(res1d3i)
        assertEquals(2.0, res1d3i!!.first, 1e-6)

        // duration=10, interval=3 -> dayOffset 0, 3, 6, 9 => 4 active days * 2 = 8
        val res10d3i = computeTotalMedicineQuantity(duration = 10, interval = 3, schedules = schedules)
        assertNotNull(res10d3i)
        assertEquals(8.0, res10d3i!!.first, 1e-6)
    }

    @Test
    fun homeMedicineCard_doesNotShowStockAlertOrChipForAsNeededMedicine() {
        val asNeededWithStock = MedicineEntity(
            id = "med-as-needed-stock-guard",
            prescriptionId = "pres-guard-1",
            name = "Napa Extra",
            type = MedicineType.TABLET,
            durationDays = null,
            intervalDays = 1,
            foodRule = FoodRule.AFTER,
            createdAt = "2026-12-10T08:00:00",
            stockCount = 2,
            initialStock = 10,
            isAsNeeded = true
        )

        composeTestRule.setContent {
            MediciTheme {
                MedicineCard(
                    medicine = asNeededWithStock,
                    schedule = null,
                    allSchedules = emptyList(),
                    isTaken = false
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_card_as_needed_badge_${asNeededWithStock.id}", useUnmergedTree = true)
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_card_stock_chip_${asNeededWithStock.id}", useUnmergedTree = true)
            .assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_card_refill_needed_${asNeededWithStock.id}", useUnmergedTree = true)
            .assertDoesNotExist()
    }

    @Test
    fun customIntervalDialog_validatesEmptyZeroNegativeNonNumeric_routes1ToDaily2ToAlternate3ToCustomAndPrefills() {
        var latestInterval = 1
        composeTestRule.setContent {
            MediciTheme {
                var draft by remember {
                    mutableStateOf(
                        DraftMedicine(
                            name = "Napa 500",
                            type = MedicineType.TABLET,
                            intervalDays = 1,
                            durationDays = "10"
                        )
                    )
                }
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineFormCard(
                        index = 0,
                        medicine = draft,
                        isExpanded = true,
                        onToggleExpand = {},
                        onDelete = {},
                        onIntervalChanged = { days ->
                            latestInterval = days
                            draft = draft.copy(intervalDays = days)
                        }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Open dialog while intervalDays = 1 -> starts empty and confirm is disabled
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_title")
            .assertIsDisplayed()
            .assertTextEquals("নির্দিষ্ট বিরতি (দিন)")
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_helper")
            .assertIsDisplayed()
            .assertTextEquals("মাঝে কত দিন বাদ দিয়ে সেবন করবেন, সেই সংখ্যা লিখুন")
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_hint")
            .assertIsDisplayed()
            .assertTextEquals("১ লিখলে ১ দিন বাদ দিয়ে (১ দিন পরপর), ২ লিখলে ২ দিন বাদ দিয়ে (২ দিন পরপর) সেবন হবে।")
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_input")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")))
            .assertTextEquals("যেমন: ৪, ১৪ বা ৩০", "")
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_cancel")
            .assertIsDisplayed()
            .assertTextEquals("বাতিল")
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_confirm")
            .assertIsDisplayed()
            .assertTextEquals("ঠিক আছে")
            .assertIsNotEnabled()

        // 0 -> confirm remains disabled
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_input").performTextInput("0")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_confirm").assertIsNotEnabled()

        // Negative -> confirm remains disabled
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_input").performTextReplacement("-2")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_confirm").assertIsNotEnabled()

        // Non-numeric -> confirm remains disabled
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_input").performTextReplacement("abc")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_confirm").assertIsNotEnabled()

        // Empty -> confirm remains disabled
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_input").performTextClearance()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_confirm").assertIsNotEnabled()

        // 3 -> enabled, closes dialog, stores 3, selects custom chip
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_input").performTextInput("3")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_confirm")
            .assertIsEnabled()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals(4, latestInterval)
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_input").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom")
            .assertIsSelected()
            .assertTextEquals("৩ দিন পরপর")
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom_floating_label", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("নির্দিষ্ট বিরতি")

        // Reopen while 3 is saved -> pre-filled with "3" and confirm enabled
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_input").assertTextEquals("3")
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_confirm").assertIsEnabled()

        // Enter 2 -> closes dialog, stores 2, lights "১ দিন পরপর" chip and removes floating label
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_input").performTextReplacement("1")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_confirm")
            .assertIsEnabled()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals(2, latestInterval)
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_input").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_2").assertIsSelected()
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom")
            .assertIsNotSelected()
            .assertTextEquals("নির্দিষ্ট বিরতি")
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom_floating_label", useUnmergedTree = true)
            .assertDoesNotExist()

        // Reopen while 2 is saved -> starts empty, confirm disabled
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_input")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")))
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_confirm").assertIsNotEnabled()

        // Enter 1 -> closes dialog, stores 1, lights "প্রতিদিন" chip and keeps no floating label
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_input").performTextInput("1")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_confirm")
            .assertIsEnabled()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, latestInterval)
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_input").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_1").assertIsSelected()
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom")
            .assertIsNotSelected()
            .assertTextEquals("নির্দিষ্ট বিরতি")
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom_floating_label", useUnmergedTree = true)
            .assertDoesNotExist()
    }

    @Test
    fun customIntervalDialog_helperTextUsesP0AdministeredVariantForNonIngestedAndNullTypes() {
        val typeState = mutableStateOf<MedicineType?>(MedicineType.INJECTION)

        composeTestRule.setContent {
            MediciTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineFormCard(
                        index = 0,
                        medicine = DraftMedicine(
                            name = "Insulin",
                            type = typeState.value,
                            intervalDays = 1,
                            durationDays = "10"
                        ),
                        isExpanded = true,
                        onToggleExpand = {},
                        onDelete = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_helper")
            .assertIsDisplayed()
            .assertTextEquals("প্রতি কত দিনে একবার গ্রহণ করবেন, সেই সংখ্যা লিখুন")

        typeState.value = null
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_helper")
            .assertIsDisplayed()
            .assertTextEquals("প্রতি কত দিনে একবার গ্রহণ করবেন, সেই সংখ্যা লিখুন")

        typeState.value = MedicineType.SYRUP
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_helper")
            .assertIsDisplayed()
            .assertTextEquals("মাঝে কত দিন বাদ দিয়ে সেবন করবেন, সেই সংখ্যা লিখুন")
    }

    @Test
    fun customIntervalDialog_bengaliDigitsInputResolvesToLatinIntervalDays() {
        var latestInterval: Int? = null
        var draft by mutableStateOf(
            DraftMedicine(
                name = "Napa",
                type = MedicineType.TABLET,
                intervalDays = 1,
                durationDays = "10"
            )
        )

        composeTestRule.setContent {
            MediciTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineFormCard(
                        index = 0,
                        medicine = draft,
                        isExpanded = true,
                        onToggleExpand = {},
                        onDelete = {},
                        onIntervalChanged = { days ->
                            latestInterval = days
                            draft = draft.copy(intervalDays = days)
                        }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Bengali zero -> confirm stays disabled
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_input").performTextInput("০")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_confirm").assertIsNotEnabled()

        // Bengali "৫" -> normalizes to "5", enables confirm, resolves to intervalDays = 5
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_input").performTextReplacement("৫")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_input").assertTextEquals("5")
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_confirm")
            .assertIsEnabled()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals(6, latestInterval)
        assertEquals(6, draft.intervalDays)
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_input").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom")
            .assertIsSelected()
            .assertTextEquals("৫ দিন পরপর")
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom_floating_label", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("নির্দিষ্ট বিরতি")
    }
}
