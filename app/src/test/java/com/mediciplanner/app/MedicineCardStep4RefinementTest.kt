package com.mediciplanner.app

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.repository.OngoingStockEscalationTracker
import com.mediciplanner.app.ui.screens.home.components.MedicineDetailBottomSheet
import com.mediciplanner.app.ui.screens.prescription.DraftMedicine
import com.mediciplanner.app.ui.screens.prescription.DraftPrescription
import com.mediciplanner.app.ui.screens.prescription.DraftSchedule
import com.mediciplanner.app.ui.screens.prescription.computeTotalMedicineSummary
import com.mediciplanner.app.ui.screens.prescription.components.Card4DurationNotes
import com.mediciplanner.app.ui.screens.prescription.components.MedicineFormCard
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class MedicineCardStep4RefinementTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        OngoingStockEscalationTracker.resetForTesting(context)
    }

    @After
    fun tearDown() {
        OngoingStockEscalationTracker.resetForTesting(context)
    }

    @Test
    fun fixedDurationTotalAndShortfall_usesOccurrenceCountingForSprayAndCustomIntervals() {
        // Spray with duration=5, interval=3 -> active days dayOffset 0, 3 => 2 days * 2 spray = 4 spray
        val spraySummary = computeTotalMedicineSummary(
            duration = 5,
            interval = 3,
            schedules = listOf(
                DraftSchedule(slot = DoseSlot.MORNING, doseAmount = "2", doseUnit = "spray")
            )
        )
        assertEquals("মোট: 4 spray", spraySummary)

        // Tablet with duration=5, interval=3 -> active days = 2, daily=2 => total=4 টি, stock=3 => shortfall = ১ টি
        val draft = DraftMedicine(
            name = "Vitamin D",
            type = MedicineType.TABLET,
            schedules = listOf(
                DraftSchedule(
                    slot = DoseSlot.MORNING,
                    time = "08:00",
                    doseAmount = "2",
                    doseUnit = "টি",
                    foodRule = FoodRule.AFTER
                )
            ),
            intervalDays = 3,
            durationDays = "5",
            stockCount = 3,
            isAsNeeded = false,
            isOngoing = false
        )
        var showCard4 by mutableStateOf(false)

        composeTestRule.setContent {
            MediciTheme {
                if (!showCard4) {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        MedicineFormCard(
                            index = 0,
                            medicine = draft,
                            isExpanded = true,
                            onToggleExpand = {},
                            onDelete = {}
                        )
                    }
                } else {
                    Card4DurationNotes(
                        draftMedicine = draft,
                        draftPrescription = DraftPrescription(),
                        onDurationChanged = {},
                        onIncrementDuration = {},
                        onDecrementDuration = {},
                        onIntervalChanged = {},
                        onNoteChanged = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_total_summary")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("মোট ওষুধ লাগবে: 4 টি", includeEditableText = false)
        composeTestRule.onNodeWithTag("medicine_form_0_stock_shortfall")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("আরও ১ টি দরকার")

        showCard4 = true
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("total_medicine_summary_text")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("মোট ওষুধ লাগবে: 4 টি")
        composeTestRule.onNodeWithTag("card4_stock_shortfall")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("আরও ১ টি দরকার")
    }

    @Test
    fun ongoingGuidance_distinguishesZeroStockFromPositiveSubDayStockAndLowStock() {
        val baseDraft = DraftMedicine(
            name = "প্যান্টোপ্রাজল",
            type = MedicineType.TABLET,
            schedules = listOf(
                DraftSchedule(
                    slot = DoseSlot.MORNING,
                    time = "08:00",
                    doseAmount = "2",
                    doseUnit = "টি",
                    foodRule = FoodRule.BEFORE
                )
            ),
            intervalDays = 1,
            durationDays = "",
            stockCount = 0,
            isAsNeeded = false,
            isOngoing = true
        )
        var draftState by mutableStateOf(baseDraft)
        var showCard4 by mutableStateOf(false)

        composeTestRule.setContent {
            MediciTheme {
                if (!showCard4) {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        MedicineFormCard(
                            index = 0,
                            medicine = draftState,
                            isExpanded = true,
                            onToggleExpand = {},
                            onDelete = {}
                        )
                    }
                } else {
                    Card4DurationNotes(
                        draftMedicine = draftState,
                        draftPrescription = DraftPrescription(),
                        onDurationChanged = {},
                        onIncrementDuration = {},
                        onDecrementDuration = {},
                        onIntervalChanged = {},
                        onNoteChanged = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // 1. Form editor checks across all 3 ongoing stock states
        composeTestRule.onNodeWithTag("medicine_form_0_ongoing_stock_guidance", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals(context.getString(R.string.ongoing_stock_fallback_notice))

        draftState = baseDraft.copy(stockCount = 1)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_ongoing_stock_guidance", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals(context.getString(R.string.ongoing_stock_below_one_day_refill))

        draftState = baseDraft.copy(stockCount = 6)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_ongoing_stock_guidance", useUnmergedTree = true)
            .performScrollTo()
            .assertTextEquals("আপনার মজুত অনুযায়ী আনুমানিক ৩ দিন পর্যন্ত চলবে।")
        composeTestRule.onNodeWithTag("medicine_form_0_ongoing_low_stock", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("প্রায় ৩ দিনের স্টক • রিফিল করুন")

        // 2. Carousel Card 4 checks across all 3 ongoing stock states
        draftState = baseDraft.copy(stockCount = 0)
        showCard4 = true
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("card4_ongoing_stock_guidance", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals(context.getString(R.string.ongoing_stock_fallback_notice))

        draftState = baseDraft.copy(stockCount = 1)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("card4_ongoing_stock_guidance", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals(context.getString(R.string.ongoing_stock_below_one_day_refill))

        draftState = baseDraft.copy(stockCount = 6)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("card4_ongoing_stock_guidance", useUnmergedTree = true)
            .performScrollTo()
            .assertTextEquals("আপনার মজুত অনুযায়ী আনুমানিক ৩ দিন পর্যন্ত চলবে।")
        composeTestRule.onNodeWithTag("card4_ongoing_low_stock", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("প্রায় ৩ দিনের স্টক • রিফিল করুন")
    }

    @Test
    fun ongoingSubDayStock_showsRefillAndBelowOneDayNoticeInDetailSheet() {
        val medSubDay = MedicineEntity(
            id = "med-subday-detail",
            prescriptionId = "pres-subday",
            name = "প্যান্টোপ্রাজল",
            type = MedicineType.TABLET,
            durationDays = null,
            intervalDays = 1,
            foodRule = FoodRule.BEFORE,
            createdAt = "2026-12-01T08:00:00",
            stockCount = 1,
            initialStock = 10,
            isAsNeeded = false
        )
        val sched = DoseScheduleEntity("s-sub", medSubDay.id, DoseSlot.MORNING, "08:00", 2.0, "টি")

        composeTestRule.setContent {
            MediciTheme {
                MedicineDetailBottomSheet(
                    medicine = medSubDay,
                    schedules = listOf(sched),
                    isReadOnly = true,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_detail_ongoing_low_stock", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("প্রায় ১ দিনের স্টক • রিফিল করুন")
        composeTestRule.onNodeWithTag("medicine_detail_ongoing_below_one_day", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals(context.getString(R.string.ongoing_stock_below_one_day))
    }

    @Test
    fun secondaryNoteAndPhotoControls_startCollapsedWithPresenceSummaryAndExpandOnTap() {
        var formDraft by mutableStateOf(
            DraftMedicine(
                name = "Napa 500",
                type = MedicineType.TABLET,
                note = "",
                imagePath = null
            )
        )
        var card4Draft by mutableStateOf(
            DraftMedicine(
                name = "Napa 500",
                type = MedicineType.TABLET,
                note = "খাবার পর খাবেন"
            )
        )
        var showCard4 by mutableStateOf(false)

        composeTestRule.setContent {
            MediciTheme {
                if (!showCard4) {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        MedicineFormCard(
                            index = 0,
                            medicine = formDraft,
                            isExpanded = true,
                            onToggleExpand = {},
                            onDelete = {},
                            onNoteChanged = { formDraft = formDraft.copy(note = it) },
                            onImagePathChanged = { formDraft = formDraft.copy(imagePath = it) }
                        )
                    }
                } else {
                    Card4DurationNotes(
                        draftMedicine = card4Draft,
                        draftPrescription = DraftPrescription(),
                        onDurationChanged = {},
                        onIncrementDuration = {},
                        onDecrementDuration = {},
                        onIntervalChanged = {},
                        onNoteChanged = { card4Draft = card4Draft.copy(note = it) }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Form starts collapsed with empty summary
        composeTestRule.onNodeWithTag("medicine_form_0_additional_info_header").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_additional_info_summary", useUnmergedTree = true)
            .assertTextEquals(context.getString(R.string.additional_info_summary_empty))
        composeTestRule.onNodeWithTag("medicine_form_0_note_input").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_upload_image_button").assertDoesNotExist()

        // Presence summary reflects note + photo while collapsed
        formDraft = formDraft.copy(note = "সকালে খাবেন", imagePath = "photo_1.jpg")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_additional_info_summary", useUnmergedTree = true)
            .performScrollTo()
            .assertTextEquals(context.getString(R.string.additional_info_summary_note_and_photo))

        // Tap header on Form -> expands note and image preview/actions
        composeTestRule.onNodeWithTag("medicine_form_0_additional_info_header").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_note_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_image_preview_box").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_replace_image_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_remove_image_button").performScrollTo().assertIsDisplayed()

        // Tap header again -> collapses cleanly
        composeTestRule.onNodeWithTag("medicine_form_0_additional_info_header").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_note_input").assertDoesNotExist()

        // Card4 starts collapsed even when note is populated, shows summary, expands on tap
        showCard4 = true
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("card4_additional_info_header").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("card4_additional_info_summary", useUnmergedTree = true)
            .assertTextEquals(context.getString(R.string.additional_info_summary_note_only))
        composeTestRule.onNodeWithTag("notes_input").assertDoesNotExist()

        composeTestRule.onNodeWithTag("card4_additional_info_header").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("notes_input").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun asNeededMedicine_neverShowsStockAlertOrStockPreviewOnFormOrCard4() {
        val asNeededDraft = DraftMedicine(
            name = "Napa Extra",
            type = MedicineType.TABLET,
            stockCount = 1,
            durationDays = "5",
            isAsNeeded = true,
            isOngoing = false
        )
        var showCard4 by mutableStateOf(false)

        composeTestRule.setContent {
            MediciTheme {
                if (!showCard4) {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        MedicineFormCard(
                            index = 0,
                            medicine = asNeededDraft,
                            isExpanded = true,
                            onToggleExpand = {},
                            onDelete = {}
                        )
                    }
                } else {
                    Card4DurationNotes(
                        draftMedicine = asNeededDraft,
                        draftPrescription = DraftPrescription(),
                        onDurationChanged = {},
                        onIncrementDuration = {},
                        onDecrementDuration = {},
                        onIntervalChanged = {},
                        onNoteChanged = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_total_summary").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_stock_shortfall").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_ongoing_stock_guidance").assertDoesNotExist()

        showCard4 = true
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("total_medicine_summary_box").assertDoesNotExist()
        composeTestRule.onNodeWithTag("card4_stock_shortfall").assertDoesNotExist()
        composeTestRule.onNodeWithTag("card4_ongoing_stock_guidance").assertDoesNotExist()
    }
}
