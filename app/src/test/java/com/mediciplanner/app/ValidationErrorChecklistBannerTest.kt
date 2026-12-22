package com.mediciplanner.app

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.ui.screens.prescription.AddPrescriptionListScreen
import com.mediciplanner.app.ui.screens.prescription.MedicineErrorField
import com.mediciplanner.app.ui.screens.prescription.PrescriptionCarouselViewModel
import com.mediciplanner.app.ui.screens.prescription.PrescriptionValidationIssue
import com.mediciplanner.app.ui.screens.prescription.PrescriptionValidationTarget
import com.mediciplanner.app.ui.screens.prescription.validatePrescriptionDraft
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
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class ValidationErrorChecklistBannerTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: MediciDatabase
    private lateinit var viewModel: PrescriptionCarouselViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val prescriptionRepository = PrescriptionRepository(database.prescriptionDao())
        val reminderRepository = ReminderRepository(database.reminderDao())
        viewModel = PrescriptionCarouselViewModel(prescriptionRepository, reminderRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        database.close()
    }

    private fun navigateToEmptyMedicinesStep() {
        composeTestRule.onNodeWithTag("create_manually_button").performClick()
        composeTestRule.waitForIdle()
        viewModel.updateDate("2026-12-20")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("manual_details_continue_button").performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun bannerIsCollapsedByDefault_updatesLiveOnEditsTogglesDeletes_andAutoDismissesAtZero() {
        composeTestRule.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = viewModel,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        navigateToEmptyMedicinesStep()

        // Clear date so both PrescriptionDate and EmptyMedicines trigger on Save
        viewModel.updateDate("")
        composeTestRule.waitForIdle()

        // Before Save, banner does not exist
        composeTestRule.onNodeWithTag("validation_checklist_banner").assertDoesNotExist()

        // Tap Save -> banner appears collapsed with 2 issues
        composeTestRule.onNodeWithTag("add_prescription_save_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("validation_checklist_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("validation_checklist_summary_text")
            .assertIsDisplayed()
            .assertTextEquals("২টি ত্রুটি সংশোধন বাকি")
        composeTestRule.onNodeWithTag("validation_checklist_next_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("validation_checklist_toggle_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("validation_checklist_items_container").assertDoesNotExist()

        // Fix date -> count drops live to 1
        viewModel.updateDate("2026-12-20")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("validation_checklist_summary_text")
            .assertTextEquals("১টি ত্রুটি সংশোধন বাকি")

        // Add empty medicine card -> 4 issues (NAME, TYPE, SLOTS, DURATION)
        composeTestRule.onNodeWithTag("add_prescription_add_medicine_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("validation_checklist_summary_text")
            .assertTextEquals("৪টি ত্রুটি সংশোধন বাকি")

        // Toggle isAsNeeded = true -> SLOTS and DURATION drop live -> 2 issues (NAME, TYPE)
        viewModel.updateMedicineAsNeededAt(0, true)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("validation_checklist_summary_text")
            .assertTextEquals("২টি ত্রুটি সংশোধন বাকি")

        // Toggle isOngoing = true (with empty slots) -> 3 issues (NAME, TYPE, SLOTS; DURATION omitted)
        viewModel.updateMedicineOngoingAt(0, true)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("validation_checklist_summary_text")
            .assertTextEquals("৩টি ত্রুটি সংশোধন বাকি")

        // Add a valid medicine at index 1, then delete invalid card 0 -> 0 issues -> banner auto-dismisses
        val idx1 = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx1, "Napa")
        viewModel.updateMedicineTypeAt(idx1, MedicineType.TABLET)
        viewModel.toggleSlotAt(idx1, DoseSlot.MORNING)
        viewModel.updateScheduleDoseAmountAt(idx1, DoseSlot.MORNING, "1")
        viewModel.updateSlotFoodRuleAt(idx1, DoseSlot.MORNING, FoodRule.AFTER)
        viewModel.updateDurationDaysAt(idx1, "5")
        composeTestRule.waitForIdle()

        viewModel.removeDraftMedicineAt(0)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("validation_checklist_banner").assertDoesNotExist()
    }

    @Test
    fun expandedBanner_capsHeightPreservesBottomBoundsAndDoesNotOverlapPinnedHeader() {
        composeTestRule.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = viewModel,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        navigateToEmptyMedicinesStep()

        // Create 2 invalid medicines and blank date so expanded checklist exceeds 180.dp if uncapped
        viewModel.updateDate("")
        val idx0 = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx0, "Napa")
        viewModel.toggleSlotAt(idx0, DoseSlot.MORNING)
        viewModel.toggleSlotAt(idx0, DoseSlot.NIGHT)
        val idx1 = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineTypeAt(idx1, MedicineType.CAPSULE)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("add_prescription_save_button").performClick()
        composeTestRule.waitForIdle()

        // Expand checklist banner
        composeTestRule.onNodeWithTag("validation_checklist_toggle_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("validation_checklist_items_container").assertIsDisplayed()
        composeTestRule.onNodeWithTag("validation_checklist_group_base_info").assertIsDisplayed()
        composeTestRule.onNodeWithTag("validation_checklist_group_label_base_info")
            .assertTextEquals("সাধারণ তথ্য")

        val density = context.resources.displayMetrics.density
        val containerBounds = composeTestRule
            .onNodeWithTag("validation_checklist_items_container")
            .fetchSemanticsNode()
            .boundsInRoot
        val containerHeightDp = containerBounds.height / density
        assertTrue(
            "Expected expanded checklist container height ($containerHeightDp dp) <= 180.5dp",
            containerHeightDp <= 180.5f
        )

        val listBounds = composeTestRule
            .onNodeWithTag("add_prescription_lazy_column")
            .fetchSemanticsNode()
            .boundsInRoot
        val addBtnBounds = composeTestRule
            .onNodeWithTag("add_prescription_add_medicine_button")
            .fetchSemanticsNode()
            .boundsInRoot
        assertTrue("LazyColumn must not be starved", listBounds.height > 120f)
        assertTrue(
            "Bottom button must remain cleanly below LazyColumn",
            addBtnBounds.top >= listBounds.bottom - 1f
        )

        // Card 0 is already auto-expanded on Save; scroll down to its lower section so pinned header appears below expanded banner
        composeTestRule.onNodeWithTag("medicine_form_0_duration_input").performScrollTo()
        composeTestRule.waitForIdle()

        val bannerBounds = composeTestRule
            .onNodeWithTag("validation_checklist_banner")
            .fetchSemanticsNode()
            .boundsInRoot
        val pinnedHeaderBounds = composeTestRule
            .onNodeWithTag("pinned_medicine_form_card_header_0")
            .fetchSemanticsNode()
            .boundsInRoot
        assertTrue(
            "Pinned card header (${pinnedHeaderBounds.top}) must sit at or below expanded banner (${bannerBounds.bottom})",
            pinnedHeaderBounds.top >= bannerBounds.bottom - 1f
        )

        // Collapse toggle hides expanded list
        composeTestRule.onNodeWithTag("validation_checklist_toggle_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("validation_checklist_items_container").assertDoesNotExist()
    }

    @Test
    fun strengthUnitLabeling_nextButtonAndRowTapsInvokeJumpHook_andErrorBannerRemainsIndependent() {
        val jumpedIssues = mutableListOf<PrescriptionValidationIssue>()

        composeTestRule.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = viewModel,
                    onDismiss = {},
                    onValidationIssueJump = { jumpedIssues.add(it) }
                )
            }
        }
        composeTestRule.waitForIdle()
        navigateToEmptyMedicinesStep()

        // Med 0: missing strengthUnit (strength="500", type=TABLET, strengthUnit="")
        val idx0 = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx0, "Napa")
        viewModel.updateMedicineTypeAt(idx0, MedicineType.TABLET)
        viewModel.updateStrengthAt(idx0, "500")
        viewModel.toggleSlotAt(idx0, DoseSlot.MORNING)
        viewModel.updateScheduleDoseAmountAt(idx0, DoseSlot.MORNING, "1")
        viewModel.updateSlotFoodRuleAt(idx0, DoseSlot.MORNING, FoodRule.AFTER)
        viewModel.updateDurationDaysAt(idx0, "5")

        // Med 1: mismatched strengthUnit ("mg" on SYRUP)
        val idx1 = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx1, "Histacin")
        viewModel.updateMedicineTypeAt(idx1, MedicineType.SYRUP)
        viewModel.updateStrengthAt(idx1, "100")
        viewModel.updateStrengthUnitAt(idx1, "mg")
        viewModel.toggleSlotAt(idx1, DoseSlot.NIGHT)
        viewModel.updateScheduleDoseAmountAt(idx1, DoseSlot.NIGHT, "5")
        viewModel.updateSlotFoodRuleAt(idx1, DoseSlot.NIGHT, FoodRule.AFTER)
        viewModel.updateDurationDaysAt(idx1, "5")
        composeTestRule.waitForIdle()

        // Trigger validation
        composeTestRule.onNodeWithTag("add_prescription_save_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("validation_checklist_summary_text")
            .assertTextEquals("২টি ত্রুটি সংশোধন বাকি")

        // Expand banner and verify STRENGTH_UNIT labeling for both cases
        composeTestRule.onNodeWithTag("validation_checklist_toggle_button").performClick()
        composeTestRule.waitForIdle()

        val med0DraftId = viewModel.draftPrescription.value.medicines[0].draftId
        val med1DraftId = viewModel.draftPrescription.value.medicines[1].draftId
        val missingStrengthTag = "validation_checklist_item_med_${med0DraftId}_strength_unit"
        val mismatchStrengthTag = "validation_checklist_item_med_${med1DraftId}_strength_unit"

        composeTestRule.onNodeWithTag("validation_checklist_item_text_med_${med0DraftId}_strength_unit", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextContains("মাত্রার একক:", substring = true)
            .assertTextContains("(ওষুধের নামে যেমন 500 mg লিখুন)", substring = true)
        composeTestRule.onNodeWithTag("validation_checklist_item_text_med_${med1DraftId}_strength_unit", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("মাত্রার একক: ওষুধের ধরন অনুযায়ী সঠিক মাত্রার একক নির্বাচন করুন (ওষুধের নামে যেমন 500 mg লিখুন)")

        // A failed Save now routes through the same jump hook (handleChecklistIssueJump), so the hook
        // fires once for Save itself. Reset so the assertions below count only Next/row-tap jumps.
        jumpedIssues.clear()

        // Tap "পরবর্তী" twice -> cycles Med 0 STRENGTH_UNIT then Med 1 STRENGTH_UNIT
        composeTestRule.onNodeWithTag("validation_checklist_next_button").performClick()
        composeTestRule.onNodeWithTag("validation_checklist_next_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(2, jumpedIssues.size)
        val firstJump = jumpedIssues[0].target as PrescriptionValidationTarget.MedicineField
        val secondJump = jumpedIssues[1].target as PrescriptionValidationTarget.MedicineField
        // The failed Save already jumped to Med 0's issue, so Next continues from there: Med 1, then wraps to Med 0.
        assertEquals(1, firstJump.medicineIndex)
        assertEquals(MedicineErrorField.STRENGTH_UNIT, firstJump.field)
        assertEquals(0, secondJump.medicineIndex)
        assertEquals(MedicineErrorField.STRENGTH_UNIT, secondJump.field)

        // Tap Med 0 row directly -> invokes hook with Med 0 STRENGTH_UNIT
        composeTestRule.onNodeWithTag(missingStrengthTag).performClick()
        composeTestRule.onNodeWithTag(mismatchStrengthTag).performClick()
        composeTestRule.waitForIdle()

        assertEquals(4, jumpedIssues.size)
        assertEquals(med0DraftId, (jumpedIssues[2].target as PrescriptionValidationTarget.MedicineField).draftId)
        assertEquals(med1DraftId, (jumpedIssues[3].target as PrescriptionValidationTarget.MedicineField).draftId)

        // Runtime / upload error banner works independently alongside checklist banner
        viewModel.setErrorMessage("সার্ভার বা ছবি প্রক্রিয়াকরণ ত্রুটি")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("validation_checklist_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("add_prescription_error_banner").assertIsDisplayed()
        composeTestRule.onNodeWithText("সার্ভার বা ছবি প্রক্রিয়াকরণ ত্রুটি").assertIsDisplayed()
    }

    @Test
    fun checklistRowJump_switchesSingleActiveCard_targetsNightSlotOverMorning_andClearsFocus() {
        composeTestRule.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = viewModel,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        navigateToEmptyMedicinesStep()

        // Card 0: missing NAME only (valid type, slot, duration)
        val idx0 = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineTypeAt(idx0, MedicineType.TABLET)
        viewModel.toggleSlotAt(idx0, DoseSlot.MORNING)
        viewModel.updateScheduleDoseAmountAt(idx0, DoseSlot.MORNING, "1")
        viewModel.updateSlotFoodRuleAt(idx0, DoseSlot.MORNING, FoodRule.AFTER)
        viewModel.updateDurationDaysAt(idx0, "5")

        // Card 1: valid name/type/duration, BOTH MORNING and NIGHT invalid (NIGHT missing foodRule)
        val idx1 = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx1, "Seclo")
        viewModel.updateMedicineTypeAt(idx1, MedicineType.CAPSULE)
        viewModel.toggleSlotAt(idx1, DoseSlot.MORNING)
        viewModel.toggleSlotAt(idx1, DoseSlot.NIGHT)
        viewModel.updateScheduleDoseAmountAt(idx1, DoseSlot.NIGHT, "1")
        viewModel.updateDurationDaysAt(idx1, "7")
        composeTestRule.waitForIdle()

        // Trigger validation -> Card 0 auto-expands (first invalid)
        composeTestRule.onNodeWithTag("add_prescription_save_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_card_content_0").assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_card_content_1").assertDoesNotExist()

        // Focus Card 0 name text field before jumping
        composeTestRule.onNodeWithTag("medicine_form_0_name_input").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Expand checklist banner and jump directly to Card 1's NIGHT foodRule issue
        composeTestRule.onNodeWithTag("validation_checklist_toggle_button").performClick()
        composeTestRule.waitForIdle()

        val card1DraftId = viewModel.draftPrescription.value.medicines[1].draftId
        val nightFoodRuleTag = "validation_checklist_item_med_${card1DraftId}_slot_food_rule_night"
        composeTestRule.onNodeWithTag(nightFoodRuleTag).performScrollTo().performClick()
        composeTestRule.mainClock.advanceTimeBy(500L)
        composeTestRule.waitForIdle()

        // Single-active card switched to Card 1 (Card 0 collapsed)
        composeTestRule.onNodeWithTag("medicine_form_card_content_0").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_card_content_1").assertIsDisplayed()

        // NIGHT slot expanded and MORNING collapsed even though MORNING is also invalid
        val card1Schedules = viewModel.draftPrescription.value.medicines[1].schedules
        assertTrue(card1Schedules.first { it.slot == DoseSlot.NIGHT }.isExpanded)
        assertTrue(!card1Schedules.first { it.slot == DoseSlot.MORNING }.isExpanded)

        // Exact NIGHT foodRule error is visible in viewport below banner / pinned header
        val nightErrorNode = composeTestRule
            .onNodeWithTag("medicine_form_1_error_food_rule_night")
            .assertIsDisplayed()
            .fetchSemanticsNode()
        val bannerBounds = composeTestRule
            .onNodeWithTag("validation_checklist_banner")
            .fetchSemanticsNode()
            .boundsInRoot
        val addBtnBounds = composeTestRule
            .onNodeWithTag("add_prescription_add_medicine_button")
            .fetchSemanticsNode()
            .boundsInRoot
        val listBounds = composeTestRule
            .onNodeWithTag("add_prescription_lazy_column")
            .fetchSemanticsNode()
            .boundsInRoot

        assertTrue(addBtnBounds.top >= listBounds.bottom - 1f)
        assertTrue(
            "Target NIGHT error (${nightErrorNode.boundsInRoot.top}) should be below banner (${bannerBounds.bottom})",
            nightErrorNode.boundsInRoot.top >= bannerBounds.bottom - 1f
        )
        assertTrue(
            "Target NIGHT error (${nightErrorNode.boundsInRoot.bottom}) should be above bottom action bar (${addBtnBounds.top})",
            nightErrorNode.boundsInRoot.bottom <= addBtnBounds.top + 1f
        )

        // Non-text target must not leave focus on Card 1 dose amount field
        val isNightDoseFocused = composeTestRule
            .onNodeWithTag("medicine_form_1_dose_amount_night")
            .fetchSemanticsNode()
            .config
            .getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Focused) { false }
        assertTrue(!isNightDoseFocused)
    }

    @Test
    fun nextButtonCyclesAcrossDateEmptyMedicineAndTextTargets_withPinnedHeaderClearance() {
        composeTestRule.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = viewModel,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        navigateToEmptyMedicinesStep()

        // Blank date + empty medicines
        viewModel.updateDate("")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("add_prescription_save_button").performClick()
        composeTestRule.waitForIdle()

        // First "পরবর্তী" jumps to Date error
        composeTestRule.onNodeWithTag("validation_checklist_next_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(300L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("error_date_required").assertIsDisplayed()

        // Second "পরবর্তী" jumps to EmptyMedicines error
        composeTestRule.onNodeWithTag("validation_checklist_next_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(300L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("error_at_least_one_medicine").assertIsDisplayed()

        // Now fix date and add an invalid medicine missing NAME, TYPE, SLOTS, DURATION
        viewModel.updateDate("2026-12-20")
        val idx = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineTypeAt(idx, MedicineType.TABLET)
        viewModel.toggleSlotAt(idx, DoseSlot.MORNING)
        viewModel.updateScheduleDoseAmountAt(idx, DoseSlot.MORNING, "1")
        viewModel.updateSlotFoodRuleAt(idx, DoseSlot.MORNING, FoodRule.AFTER)
        composeTestRule.waitForIdle()

        // Trigger Next -> NAME issue (text target), then Next -> DURATION issue (text target)
        composeTestRule.onNodeWithTag("validation_checklist_next_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(500L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_error_name").assertIsDisplayed()
        assertTrue(
            composeTestRule
                .onNodeWithTag("medicine_form_0_name_input")
                .fetchSemanticsNode()
                .config
                .getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Focused) { false }
        )

        composeTestRule.onNodeWithTag("validation_checklist_next_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(500L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_error_duration").assertIsDisplayed()
        assertTrue(
            composeTestRule
                .onNodeWithTag("medicine_form_0_duration_input")
                .fetchSemanticsNode()
                .config
                .getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Focused) { false }
        )

        // If pinned header is visible during DURATION jump, verify DURATION error is NOT occluded by it
        val pinnedHeaders = composeTestRule
            .onAllNodes(androidx.compose.ui.test.hasTestTag("pinned_medicine_form_card_header_0"))
            .fetchSemanticsNodes()
        if (pinnedHeaders.isNotEmpty()) {
            val durationBounds = composeTestRule
                .onNodeWithTag("medicine_form_0_duration_input")
                .fetchSemanticsNode()
                .boundsInRoot
            assertTrue(
                "DURATION input (${durationBounds.top}) must sit below pinned header (${pinnedHeaders.first().boundsInRoot.bottom})",
                durationBounds.top >= pinnedHeaders.first().boundsInRoot.bottom - 1f
            )
        }
    }

    @Test
    fun strengthUnitError_highlightsNameFieldShowsInlineError_andClearsWhenNameIncludesValidUnit() {
        composeTestRule.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = viewModel,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        navigateToEmptyMedicinesStep()

        // Med 0: missing strengthUnit (strength="500", type=TABLET, strengthUnit="")
        val idx0 = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx0, "Napa")
        viewModel.updateMedicineTypeAt(idx0, MedicineType.TABLET)
        viewModel.updateStrengthAt(idx0, "500")
        viewModel.toggleSlotAt(idx0, DoseSlot.MORNING)
        viewModel.updateScheduleDoseAmountAt(idx0, DoseSlot.MORNING, "1")
        viewModel.updateSlotFoodRuleAt(idx0, DoseSlot.MORNING, FoodRule.AFTER)
        viewModel.updateDurationDaysAt(idx0, "5")

        // Med 1: mismatched strengthUnit ("mg" on SYRUP)
        val idx1 = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx1, "Histacin")
        viewModel.updateMedicineTypeAt(idx1, MedicineType.SYRUP)
        viewModel.updateStrengthAt(idx1, "100")
        viewModel.updateStrengthUnitAt(idx1, "mg")
        viewModel.toggleSlotAt(idx1, DoseSlot.NIGHT)
        viewModel.updateScheduleDoseAmountAt(idx1, DoseSlot.NIGHT, "5")
        viewModel.updateSlotFoodRuleAt(idx1, DoseSlot.NIGHT, FoodRule.AFTER)
        viewModel.updateDurationDaysAt(idx1, "5")
        composeTestRule.waitForIdle()

        // Trigger validation -> Med 0 (first invalid card) auto-expands
        composeTestRule.onNodeWithTag("add_prescription_save_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(500L)
        composeTestRule.waitForIdle()

        // Missing STRENGTH_UNIT: name field has isError=true and separate error text is visible
        composeTestRule.onNodeWithTag("medicine_form_0_name_input")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Error))
        composeTestRule.onNodeWithTag("medicine_form_0_error_strength_unit")
            .assertIsDisplayed()
            .assertTextEquals("মাত্রার একক নামের সাথে লিখুন (যেমন: 500 mg)")

        // Switch to Med 1 (type mismatch STRENGTH_UNIT) via checklist jump
        composeTestRule.onNodeWithTag("validation_checklist_toggle_button").performClick()
        composeTestRule.waitForIdle()
        val med1DraftId = viewModel.draftPrescription.value.medicines[1].draftId
        composeTestRule.onNodeWithTag("validation_checklist_item_med_${med1DraftId}_strength_unit").performClick()
        composeTestRule.mainClock.advanceTimeBy(500L)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_1_name_input")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Error))
        composeTestRule.onNodeWithTag("medicine_form_1_error_strength_unit")
            .assertIsDisplayed()
            .assertTextEquals("ওষুধের ধরনের সাথে মেলে এমন একক লিখুন (যেমন: 500 mg)")

        // Fixing the name's strength+unit text clears the STRENGTH_UNIT issue from validatePrescriptionDraft
        viewModel.updateMedicineNameAt(idx1, "Histacin 100 mg/5mL")
        composeTestRule.waitForIdle()
        val issuesAfterMed1Fix = validatePrescriptionDraft(viewModel.draftPrescription.value)
        assertTrue(
            issuesAfterMed1Fix.none {
                val target = it.target as? PrescriptionValidationTarget.MedicineField
                target?.medicineIndex == idx1 && target.field == MedicineErrorField.STRENGTH_UNIT
            }
        )

        viewModel.updateMedicineNameAt(idx0, "Napa 500 mg")
        composeTestRule.waitForIdle()
        val issuesAfterBothFix = validatePrescriptionDraft(viewModel.draftPrescription.value)
        assertTrue(
            issuesAfterBothFix.none {
                val target = it.target as? PrescriptionValidationTarget.MedicineField
                target?.field == MedicineErrorField.STRENGTH_UNIT
            }
        )
    }
}
