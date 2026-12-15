package com.mediciplanner.app

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.core.util.OcrParser
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.ui.screens.prescription.AddPrescriptionListScreen
import com.mediciplanner.app.ui.screens.prescription.PrescriptionCarouselViewModel
import com.mediciplanner.app.ui.screens.prescription.components.Card3ScheduleDose
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class MedicineCardStep3RefinementTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: MediciDatabase
    private lateinit var repository: PrescriptionRepository
    private lateinit var viewModel: PrescriptionCarouselViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PrescriptionRepository(db.prescriptionDao())
        viewModel = PrescriptionCarouselViewModel(prescriptionRepository = repository)
    }

    @After
    fun tearDown() {
        viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
        db.close()
    }

    @Test
    fun formSlots_autoCollapseWithBengaliSummaryIncompleteBadgeAndReExpandOnTap() {
        viewModel.updateDate("2026-12-14")

        composeTestRule.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = viewModel,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("create_manually_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("manual_details_continue_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("add_prescription_add_medicine_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_name_input").performScrollTo().performTextInput("Napa 500")
        composeTestRule.onNodeWithTag("medicine_form_0_type_dropdown").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_type_option_tablet").performClick()
        composeTestRule.waitForIdle()

        // 1. Select Morning -> expanded with auto-synced unit badge "টি" (no unit dropdown)
        composeTestRule.onNodeWithTag("medicine_form_0_slot_chip_morning").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_dose_amount_morning").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_dose_unit_badge_morning", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("টি")
        composeTestRule.onNodeWithText("ডোজের একক *").assertDoesNotExist()

        composeTestRule.onNodeWithTag("medicine_form_0_dose_amount_morning").performTextInput("1")
        composeTestRule.onNodeWithTag("medicine_form_0_food_rule_morning_after").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // 2. Select Night -> Morning auto-collapses with concise Bengali summary, Night is expanded
        composeTestRule.onNodeWithTag("medicine_form_0_slot_chip_night").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_dose_amount_morning").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_incomplete_morning").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_summary_morning", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("সকাল", substring = true)
            .assertTextContains("১ টি", substring = true)
            .assertTextContains("খাবারের পরে", substring = true)
        composeTestRule.onNodeWithTag("medicine_form_0_dose_amount_night").performScrollTo().assertIsDisplayed()

        // 3. Tap Morning collapsed header without filling Night -> Morning re-expands, Night auto-collapses with "অসম্পূর্ণ"
        composeTestRule.onNodeWithTag("medicine_form_0_slot_header_morning").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_dose_amount_morning").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_dose_amount_night").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_incomplete_night", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("অসম্পূর্ণ")
    }

    @Test
    fun formSave_autoExpandsCollapsedIncompleteSlotToRevealValidationError() {
        viewModel.updateDate("2026-12-14")

        composeTestRule.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = viewModel,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("create_manually_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("manual_details_continue_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("add_prescription_add_medicine_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_name_input").performScrollTo().performTextInput("Napa")
        composeTestRule.onNodeWithTag("medicine_form_0_type_dropdown").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_type_option_tablet").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_duration_input").performScrollTo().performTextInput("5")

        // Leave Morning incomplete (blank dose & food rule) and move to Night (complete)
        composeTestRule.onNodeWithTag("medicine_form_0_slot_chip_morning").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_chip_night").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_dose_amount_night").performScrollTo().performTextInput("1")
        composeTestRule.onNodeWithTag("medicine_form_0_food_rule_night_after").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Morning is currently collapsed and incomplete
        composeTestRule.onNodeWithTag("medicine_form_0_dose_amount_morning").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_incomplete_morning", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()

        // Click Save -> Morning automatically expands and displays inline error, Night collapses
        composeTestRule.onNodeWithTag("add_prescription_save_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_error_dose_amount_morning")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_dose_amount_night").assertDoesNotExist()
    }

    @Test
    fun carouselCard3_autoCollapsesSlotsShowsBengaliSummaryIncompleteBadgeAndTypeSyncedUnit() {
        viewModel.updateMedicineName("Eye Drop")
        viewModel.updateMedicineType(MedicineType.DROPS)
        viewModel.toggleSlot(DoseSlot.MORNING)
        viewModel.updateScheduleDoseAmount(DoseSlot.MORNING, "2")
        viewModel.updateSlotFoodRule(DoseSlot.MORNING, FoodRule.EMPTY)

        // Adding Night collapses Morning
        viewModel.toggleSlot(DoseSlot.NIGHT)

        composeTestRule.setContent {
            MediciTheme {
                val draftMedicine by viewModel.draftMedicine.collectAsState()
                Card3ScheduleDose(
                    draftMedicine = draftMedicine,
                    onToggleSlot = { viewModel.toggleSlot(it) },
                    onToggleExpanded = { viewModel.toggleScheduleExpanded(it) },
                    onTimeChanged = { slot, time -> viewModel.updateScheduleTime(slot, time) },
                    onAmountChanged = { slot, amt -> viewModel.updateScheduleDoseAmount(slot, amt) },
                    onUnitChanged = { slot, unit -> viewModel.updateScheduleDoseUnit(slot, unit) },
                    onSlotFoodRuleChanged = { slotId, rule -> viewModel.updateSlotFoodRule(slotId, rule) }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Night is expanded with "ফোঁটা" badge synced from DROPS; Morning is collapsed with Bengali summary
        composeTestRule.onNodeWithTag("dose_amount_input_night").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("dose_unit_badge_night", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("ফোঁটা")
        composeTestRule.onNodeWithTag("dose_amount_input_morning").assertDoesNotExist()
        composeTestRule.onNodeWithTag("schedule_incomplete_morning").assertDoesNotExist()
        composeTestRule.onNodeWithTag("schedule_summary_morning", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("সকাল", substring = true)
            .assertTextContains("২ ফোঁটা", substring = true)
            .assertTextContains("খালি পেটে", substring = true)

        // Tap Morning header while Night has invalid dose "0" -> Morning opens, Night shows "অসম্পূর্ণ"
        composeTestRule.onNodeWithTag("dose_amount_input_night").performScrollTo().performTextInput("0")
        composeTestRule.onNodeWithTag("schedule_header_morning").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("dose_amount_input_morning").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("dose_amount_input_night").assertDoesNotExist()
        composeTestRule.onNodeWithTag("schedule_incomplete_night", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("অসম্পূর্ণ")
    }

    @Test
    fun ocrAndEditLoad_keepOnlyFirstScheduleExpandedAtATime() = runTest {
        val parsed = OcrParser.parseMedicines("Tab. Napa 500mg 1+1+1 after meal 5 days")
        assertEquals(1, parsed.size)
        val ocrSchedules = OcrParser.toDraftMedicine(parsed.first()).schedules
        assertEquals(3, ocrSchedules.size)
        assertTrue(ocrSchedules[0].isExpanded)
        assertFalse(ocrSchedules[1].isExpanded)
        assertFalse(ocrSchedules[2].isExpanded)

        val pres = PrescriptionEntity(
            id = "pres-edit-collapse",
            parentId = "pres-edit-collapse",
            versionNumber = 1,
            isLatest = true,
            date = "2026-12-14",
            createdAt = "2026-12-14T08:00:00"
        )
        val med = MedicineEntity(
            id = "med-edit-collapse",
            prescriptionId = pres.id,
            name = "Maxpro 20",
            type = MedicineType.CAPSULE,
            durationDays = 7,
            foodRule = FoodRule.BEFORE,
            createdAt = "2026-12-14T08:00:00"
        )
        val schedMorning = DoseScheduleEntity(
            id = "sched-m",
            medicineId = med.id,
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = 1.0,
            doseUnit = "টি",
            foodRule = FoodRule.BEFORE
        )
        val schedNight = DoseScheduleEntity(
            id = "sched-n",
            medicineId = med.id,
            slot = DoseSlot.NIGHT,
            time = "22:00",
            doseAmount = 1.0,
            doseUnit = "টি",
            foodRule = FoodRule.BEFORE
        )
        repository.saveFullPrescription(pres, listOf(med), listOf(schedMorning, schedNight))
        val loaded = repository.getPrescriptionWithMedicinesById(pres.id)!!

        viewModel.loadPrescriptionForEditing(loaded)
        val loadedSchedules = viewModel.draftMedicine.value.schedules
        assertEquals(2, loadedSchedules.size)
        assertTrue(loadedSchedules[0].isExpanded)
        assertFalse(loadedSchedules[1].isExpanded)
    }
}
