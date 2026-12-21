package com.mediciplanner.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.core.util.OcrParser
import com.mediciplanner.app.core.util.OngoingStockCalculator
import com.mediciplanner.app.core.util.ParsedMedicine
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.ui.screens.prescription.AddPrescriptionListScreen
import com.mediciplanner.app.ui.screens.prescription.PrescriptionCarouselViewModel
import com.mediciplanner.app.ui.screens.prescription.hasPrescriptionChanged
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class CommonDefaultAndOverrideCoverageTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: MediciDatabase
    private lateinit var prescriptionRepository: PrescriptionRepository
    private lateinit var reminderRepository: ReminderRepository
    private lateinit var viewModel: PrescriptionCarouselViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prescriptionRepository = PrescriptionRepository(database.prescriptionDao())
        reminderRepository = ReminderRepository(database.reminderDao())
        viewModel = PrescriptionCarouselViewModel(prescriptionRepository, reminderRepository)
    }

    @After
    fun tearDown() {
        viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
        database.close()
    }

    @Test
    fun commonDosing_propagatesToMorningNoonNight_andMatchesHasPrescriptionChangedAndDbParity() = runTest {
        val todayIso = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        viewModel.updateDate(todayIso)
        val idx = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx, "Napa Extend")
        viewModel.updateMedicineTypeAt(idx, MedicineType.TABLET)
        viewModel.toggleSlotAt(idx, DoseSlot.MORNING)
        viewModel.toggleSlotAt(idx, DoseSlot.NOON)
        viewModel.toggleSlotAt(idx, DoseSlot.NIGHT)
        viewModel.updateCommonDoseAmountAt(idx, "1")
        viewModel.updateCommonFoodRuleAt(idx, FoodRule.AFTER)
        viewModel.updateDurationDaysAt(idx, "5")

        val draftMed = viewModel.draftPrescription.value.medicines[idx]
        assertEquals(3, draftMed.schedules.size)
        assertTrue(draftMed.schedules.all { !it.isCustomOverride })
        assertTrue(draftMed.schedules.all { it.doseAmount == "1" && it.doseUnit == "টি" && it.foodRule == FoodRule.AFTER })

        var saved = false
        viewModel.reviewAndSave(onSuccess = { saved = true }).join()
        assertTrue("Save should succeed. Error: ${viewModel.saveError.value}", saved)

        val savedRelation = database.prescriptionDao().getAllPrescriptionsWithMedicines().first().single()
        val savedSchedules = savedRelation.medicines.single().doseSchedules.map { it.doseSchedule }
        assertEquals(3, savedSchedules.size)
        assertEquals(setOf(DoseSlot.MORNING, DoseSlot.NOON, DoseSlot.NIGHT), savedSchedules.map { it.slot }.toSet())
        assertTrue(savedSchedules.all { it.doseAmount == 1.0 && it.doseUnit == "টি" && it.foodRule == FoodRule.AFTER })

        // Reload for editing -> untouched draft matches original
        viewModel.loadPrescriptionForEditing(savedRelation)
        assertFalse(hasPrescriptionChanged(savedRelation, viewModel.draftPrescription.value))

        // Change common amount & food rule -> propagates to all 3 slots and triggers hasPrescriptionChanged
        viewModel.updateCommonDoseAmountAt(0, "2")
        viewModel.updateCommonFoodRuleAt(0, FoodRule.BEFORE)
        val editedMed = viewModel.draftPrescription.value.medicines[0]
        assertTrue(editedMed.schedules.all { it.doseAmount == "2" && it.foodRule == FoodRule.BEFORE })
        assertTrue(hasPrescriptionChanged(savedRelation, viewModel.draftPrescription.value))

        // Revert common values back -> hasPrescriptionChanged returns false again
        viewModel.updateCommonDoseAmountAt(0, "1")
        viewModel.updateCommonFoodRuleAt(0, FoodRule.AFTER)
        assertFalse(hasPrescriptionChanged(savedRelation, viewModel.draftPrescription.value))

        // Change again and save v2 -> DoseScheduleEntity parity for all 3 slots
        viewModel.updateCommonDoseAmountAt(0, "1.5")
        viewModel.updateCommonFoodRuleAt(0, FoodRule.WITH)
        var savedV2 = false
        viewModel.reviewAndSave(onSuccess = { savedV2 = true }).join()
        assertTrue("V2 save should succeed. Error: ${viewModel.saveError.value}", savedV2)

        val v2Latest = database.prescriptionDao().getAllPrescriptionsWithMedicines().first()
            .first { it.prescription.isLatest }
        val v2Schedules = v2Latest.medicines.single().doseSchedules.map { it.doseSchedule }
        assertEquals(3, v2Schedules.size)
        assertTrue(v2Schedules.all { it.doseAmount == 1.5 && it.doseUnit == "টি" && it.foodRule == FoodRule.WITH })
    }

    @Test
    fun uiOverrideRoundTrip_editAndResetCommon_plusCustomSlotTimeValidation() {
        viewModel.updateDate("2026-12-20")
        var dismissed = false

        composeTestRule.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = viewModel,
                    onDismiss = { dismissed = true }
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

        composeTestRule.onNodeWithTag("medicine_form_0_slot_chip_morning").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_chip_night").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_chip_custom").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_amount").performScrollTo().performTextInput("1")
        composeTestRule.onNodeWithTag("medicine_form_0_common_food_rule_dropdown").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_common_food_rule_option_after").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_duration_input").performScrollTo().performTextInput("5")
        composeTestRule.waitForIdle()

        // Expand NIGHT, tap "আলাদা করুন", edit dose & food rule, verify MORNING remains inherited
        composeTestRule.onNodeWithTag("medicine_form_0_slot_header_night").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_override_button_night").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_dose_amount_night").performScrollTo().performTextClearance()
        composeTestRule.onNodeWithTag("medicine_form_0_dose_amount_night").performTextInput("2")
        composeTestRule.onNodeWithTag("medicine_form_0_food_rule_dropdown_night").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_food_rule_option_night_before").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        var med = viewModel.draftPrescription.value.medicines[0]
        assertTrue(med.schedules.first { it.slot == DoseSlot.NIGHT }.isCustomOverride)
        assertEquals("2", med.schedules.first { it.slot == DoseSlot.NIGHT }.doseAmount)
        assertEquals(FoodRule.BEFORE, med.schedules.first { it.slot == DoseSlot.NIGHT }.foodRule)
        assertFalse(med.schedules.first { it.slot == DoseSlot.MORNING }.isCustomOverride)
        assertEquals("1", med.schedules.first { it.slot == DoseSlot.MORNING }.doseAmount)
        assertEquals(FoodRule.AFTER, med.schedules.first { it.slot == DoseSlot.MORNING }.foodRule)

        // Tap "একই করুন" -> resets NIGHT back to common defaults
        composeTestRule.onNodeWithTag("medicine_form_0_slot_reset_common_button_night").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        med = viewModel.draftPrescription.value.medicines[0]
        val nightReset = med.schedules.first { it.slot == DoseSlot.NIGHT }
        assertFalse(nightReset.isCustomOverride)
        assertEquals("1", nightReset.doseAmount)
        assertEquals(FoodRule.AFTER, nightReset.foodRule)
        composeTestRule.onNodeWithTag("medicine_form_0_dose_amount_night").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_override_button_night")
            .performScrollTo()
            .assertIsDisplayed()

        // Saving while CUSTOM slot time is blank is blocked even when common defaults are valid
        composeTestRule.onNodeWithTag("add_prescription_save_button").performClick()
        composeTestRule.waitForIdle()
        assertFalse(dismissed)
        composeTestRule.onNodeWithTag("medicine_form_0_error_time_custom")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains(context.getString(R.string.error_time_required))
    }

    @Test
    fun ocrMixedDose_oneZeroTwo_preservesOverrideDeterministically() {
        val mixed = OcrParser.toDraftMedicine(
            ParsedMedicine(
                name = "Tab. Napa 500mg",
                dose = "1+0+2",
                foodRule = FoodRule.AFTER,
                duration = "5 days"
            )
        )
        assertEquals(2, mixed.schedules.size)
        // Tie between MORNING (1) and NIGHT (2) breaks by first appearance -> MORNING wins common default
        assertEquals("1", mixed.commonDoseAmount)
        assertEquals("টি", mixed.commonDoseUnit)
        assertEquals(FoodRule.AFTER, mixed.commonFoodRule)

        val morning = mixed.schedules.first { it.slot == DoseSlot.MORNING }
        val night = mixed.schedules.first { it.slot == DoseSlot.NIGHT }
        assertFalse(morning.isCustomOverride)
        assertEquals("1", morning.doseAmount)
        assertTrue(night.isCustomOverride)
        assertEquals("2", night.doseAmount)
        assertEquals("টি", night.doseUnit)
        assertEquals(FoodRule.AFTER, night.foodRule)
    }

    @Test
    fun savedStateHandleRestore_legacyNullFieldsAndAllMatchingSchedules_areNullSafe() {
        val legacyJson = """
            {
              "id": "p-legacy-nulls",
              "date": "2026-12-19",
              "medicines": [
                {
                  "name": "Seclo",
                  "type": "CAPSULE",
                  "strength": "20",
                  "strengthUnit": "mg",
                  "commonDoseAmount": null,
                  "commonDoseUnit": null,
                  "schedules": [
                    { "slot": "MORNING", "time": "08:00", "doseAmount": "1", "doseUnit": "টি", "isExpanded": true, "foodRule": "BEFORE", "isCustomOverride": null },
                    { "slot": "NIGHT", "time": "22:00", "doseAmount": "1", "doseUnit": "টি", "isExpanded": false, "foodRule": "BEFORE" }
                  ],
                  "durationDays": "10",
                  "intervalDays": 1,
                  "isAsNeeded": false,
                  "isOngoing": false
                }
              ]
            }
        """.trimIndent()
        val handle = SavedStateHandle(mapOf("draft_prescription_json" to legacyJson))
        val restoredVm = PrescriptionCarouselViewModel(prescriptionRepository, reminderRepository, savedStateHandle = handle)
        val med = restoredVm.draftPrescription.value.medicines.single()

        assertEquals("1", med.commonDoseAmount)
        assertEquals("টি", med.commonDoseUnit)
        assertEquals(FoodRule.BEFORE, med.commonFoodRule)
        assertTrue(med.schedules.all { !it.isCustomOverride })
        assertTrue(med.schedules.all { it.doseAmount == "1" && it.doseUnit == "টি" && it.foodRule == FoodRule.BEFORE })
    }

    @Test
    fun isAsNeededToggle_clearsStaleCommonFields_andOngoingStockCalculatorIsAccurateForMixedDoses() {
        val idx = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx, "Amlodipine")
        viewModel.updateMedicineTypeAt(idx, MedicineType.TABLET)
        viewModel.toggleSlotAt(idx, DoseSlot.MORNING)
        viewModel.toggleSlotAt(idx, DoseSlot.NOON)
        viewModel.toggleSlotAt(idx, DoseSlot.NIGHT)
        viewModel.updateCommonDoseAmountAt(idx, "1")
        viewModel.updateCommonFoodRuleAt(idx, FoodRule.AFTER)
        viewModel.updateScheduleDoseAmountAt(idx, DoseSlot.NIGHT, "2")

        // Toggle isAsNeeded true -> clears schedules and stale common fields
        viewModel.updateMedicineAsNeededAt(idx, true)
        var med = viewModel.draftPrescription.value.medicines[idx]
        assertTrue(med.isAsNeeded)
        assertTrue(med.schedules.isEmpty())
        assertEquals("", med.commonDoseAmount)
        assertEquals("", med.commonDoseUnit)
        assertNull(med.commonFoodRule)

        // Changing type while isAsNeeded keeps commonDoseUnit empty
        viewModel.updateMedicineTypeAt(idx, MedicineType.SYRUP)
        med = viewModel.draftPrescription.value.medicines[idx]
        assertEquals("", med.commonDoseUnit)

        // Toggle isAsNeeded back to false -> starts with clean common state (no stale values)
        viewModel.updateMedicineAsNeededAt(idx, false)
        med = viewModel.draftPrescription.value.medicines[idx]
        assertFalse(med.isAsNeeded)
        assertEquals("", med.commonDoseAmount)
        assertNull(med.commonFoodRule)

        // OngoingStockCalculator accuracy with mixed/overridden doses (1 + 1 + 2 = 4/day)
        val dailyPlan = OngoingStockCalculator.calculateForDoses(
            stockCount = 20,
            doses = listOf(1.0 to "টি", 1.0 to "টি", 2.0 to "টি"),
            intervalDays = 1
        )
        assertTrue(dailyPlan.isSchedulable)
        assertEquals(4.0, dailyPlan.dailyRate, 1e-6)
        assertEquals(5, dailyPlan.estimatedDays)
        assertEquals(5, dailyPlan.scheduleWindowDays)
        assertFalse(dailyPlan.usedFallback)
        assertTrue(dailyPlan.isLowStock) // 5.0 <= DEFAULT_ONGOING_LOW_STOCK_DAYS (5)

        // Interval = 2 halves daily rate (4 / 2 = 2/day), stock = 10 -> 5 days remaining
        val intervalPlan = OngoingStockCalculator.calculateForDoses(
            stockCount = 10,
            doses = listOf(1.0 to "টি", 1.0 to "টি", 2.0 to "টি"),
            intervalDays = 2
        )
        assertEquals(2.0, intervalPlan.dailyRate, 1e-6)
        assertEquals(5, intervalPlan.estimatedDays)
        assertTrue(intervalPlan.isLowStock)

        // Zero stock triggers 7-day fallback window and marks low stock
        val zeroStockPlan = OngoingStockCalculator.calculateForDoses(
            stockCount = 0,
            doses = listOf(1.0 to "টি", 2.0 to "টি"),
            intervalDays = 1
        )
        assertEquals(3.0, zeroStockPlan.dailyRate, 1e-6)
        assertTrue(zeroStockPlan.usedFallback)
        assertEquals(OngoingStockCalculator.ONGOING_FALLBACK_DAYS, zeroStockPlan.scheduleWindowDays)
        assertTrue(zeroStockPlan.isLowStock)

        // Below-one-day stock (stock = 1, dailyRate = 2) uses fallback window
        val subDayPlan = OngoingStockCalculator.calculateForDoses(
            stockCount = 1,
            doses = listOf(1.0 to "টি", 1.0 to "টি"),
            intervalDays = 1
        )
        assertEquals(0, subDayPlan.estimatedDays)
        assertTrue(subDayPlan.isBelowOneDayStock)
        assertTrue(subDayPlan.usedFallback)
        assertEquals(OngoingStockCalculator.ONGOING_FALLBACK_DAYS, subDayPlan.scheduleWindowDays)
        assertTrue(subDayPlan.isLowStock)
    }

    @Test
    fun commonDoseSection_showsDoseHelperHighDoseWarningAndUnselectedFoodRuleHelperForInheritedSlots() {
        viewModel.updateDate("2026-12-20")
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

        composeTestRule.onNodeWithTag("medicine_form_0_type_dropdown").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_type_option_tablet").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_chip_morning").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Helper texts appear for inherited slot
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_amount_helper")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains(context.getString(R.string.dose_helper_tablet_capsule))
        composeTestRule.onNodeWithTag("medicine_form_0_common_food_rule_helper")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains(context.getString(R.string.food_rule_helper_unselected))

        // Enter > 20 -> non-blocking high-dose sanity warning shown
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_amount").performScrollTo().performTextInput("25")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_warning_common_dose_amount_high")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("একবারে এত বেশি ওষুধ (25 টি)?", substring = true)

        // Select food rule -> unselected food rule helper disappears
        composeTestRule.onNodeWithTag("medicine_form_0_common_food_rule_dropdown").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_common_food_rule_option_after").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_common_food_rule_helper").assertDoesNotExist()
    }

    @Test
    fun savedStateHandleRestore_blankCommonStringsWithLegacyScheduleMetadata_infersDefaults() {
        val blankLegacyJson = """
            {
              "id": "p-blank-legacy",
              "date": "2026-12-19",
              "medicines": [
                {
                  "name": "Napa",
                  "type": "TABLET",
                  "strength": "500",
                  "strengthUnit": "mg",
                  "commonDoseAmount": "",
                  "commonDoseUnit": "",
                  "commonFoodRule": null,
                  "schedules": [
                    { "slot": "MORNING", "time": "08:00", "doseAmount": "1", "doseUnit": "টি", "isExpanded": true, "foodRule": "AFTER", "isCustomOverride": false },
                    { "slot": "NIGHT", "time": "22:00", "doseAmount": "1", "doseUnit": "টি", "isExpanded": false, "foodRule": "AFTER", "isCustomOverride": false }
                  ],
                  "durationDays": "5",
                  "intervalDays": 1,
                  "isAsNeeded": false,
                  "isOngoing": false
                }
              ]
            }
        """.trimIndent()
        val handle = SavedStateHandle(mapOf("draft_prescription_json" to blankLegacyJson))
        val restoredVm = PrescriptionCarouselViewModel(prescriptionRepository, reminderRepository, savedStateHandle = handle)
        val med = restoredVm.draftPrescription.value.medicines.single()

        assertEquals("1", med.commonDoseAmount)
        assertEquals("টি", med.commonDoseUnit)
        assertEquals(FoodRule.AFTER, med.commonFoodRule)
        assertTrue(med.schedules.all { !it.isCustomOverride && it.doseAmount == "1" && it.foodRule == FoodRule.AFTER })
    }

    @Test
    fun hasPrescriptionChanged_allOverriddenCommonFoodRuleEditDoesNotCauseFalsePositive() = runTest {
        val todayIso = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        viewModel.updateDate(todayIso)
        val idx = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx, "Seclo")
        viewModel.updateMedicineTypeAt(idx, MedicineType.CAPSULE)
        viewModel.toggleSlotAt(idx, DoseSlot.MORNING)
        viewModel.toggleSlotAt(idx, DoseSlot.NIGHT)
        viewModel.updateCommonDoseAmountAt(idx, "1")
        viewModel.updateCommonFoodRuleAt(idx, FoodRule.AFTER)
        viewModel.setSlotOverrideAt(idx, DoseSlot.MORNING, true)
        viewModel.updateSlotFoodRuleAt(idx, DoseSlot.MORNING, FoodRule.BEFORE)
        viewModel.setSlotOverrideAt(idx, DoseSlot.NIGHT, true)
        viewModel.updateSlotFoodRuleAt(idx, DoseSlot.NIGHT, FoodRule.EMPTY)
        viewModel.updateDurationDaysAt(idx, "7")

        var saved = false
        viewModel.reviewAndSave(onSuccess = { saved = true }).join()
        assertTrue("Save should succeed. Error: ${viewModel.saveError.value}", saved)

        val savedRelation = database.prescriptionDao().getAllPrescriptionsWithMedicines().first().single()
        viewModel.loadPrescriptionForEditing(savedRelation)
        assertFalse(hasPrescriptionChanged(savedRelation, viewModel.draftPrescription.value))

        // After edit reload, majority vote marks MORNING inherited; explicitly override both slots
        viewModel.setSlotOverrideAt(0, DoseSlot.MORNING, true)
        viewModel.setSlotOverrideAt(0, DoseSlot.NIGHT, true)
        assertFalse(hasPrescriptionChanged(savedRelation, viewModel.draftPrescription.value))

        // While all slots are overridden, editing commonFoodRule does not alter any persisted schedule
        viewModel.updateCommonFoodRuleAt(0, FoodRule.ANY)
        assertFalse(hasPrescriptionChanged(savedRelation, viewModel.draftPrescription.value))

        // Resetting NIGHT back to common applies FoodRule.ANY -> now dirty state is true
        viewModel.setSlotOverrideAt(0, DoseSlot.NIGHT, false)
        assertEquals(FoodRule.ANY, viewModel.draftPrescription.value.medicines[0].schedules.first { it.slot == DoseSlot.NIGHT }.foodRule)
        assertTrue(hasPrescriptionChanged(savedRelation, viewModel.draftPrescription.value))
    }
}
