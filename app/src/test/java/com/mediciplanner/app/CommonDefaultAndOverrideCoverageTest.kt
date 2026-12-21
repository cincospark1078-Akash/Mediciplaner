package com.mediciplanner.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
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

        // Expand NIGHT, tap "আলাদা করুন" -> strictly overrides ONLY NIGHT; MORNING & CUSTOM stay inherited and common_dose_section stays visible
        composeTestRule.onNodeWithTag("medicine_form_0_slot_header_night").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_override_button_night").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_section").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_per_slot_mode_bar").assertDoesNotExist()

        composeTestRule.onNodeWithTag("medicine_form_0_dose_amount_night").performScrollTo().performTextClearance()
        composeTestRule.onNodeWithTag("medicine_form_0_dose_amount_night").performTextInput("2")
        composeTestRule.onNodeWithTag("medicine_form_0_food_rule_dropdown_night").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_food_rule_option_night_before").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        var med = viewModel.draftPrescription.value.medicines[0]
        assertTrue(med.schedules.first { it.slot == DoseSlot.NIGHT }.isCustomOverride)
        assertFalse(med.schedules.first { it.slot == DoseSlot.MORNING }.isCustomOverride)
        assertFalse(med.schedules.first { it.slot == DoseSlot.CUSTOM }.isCustomOverride)
        assertEquals("2", med.schedules.first { it.slot == DoseSlot.NIGHT }.doseAmount)
        assertEquals(FoodRule.BEFORE, med.schedules.first { it.slot == DoseSlot.NIGHT }.foodRule)
        assertEquals("1", med.schedules.first { it.slot == DoseSlot.MORNING }.doseAmount)
        assertEquals(FoodRule.AFTER, med.schedules.first { it.slot == DoseSlot.MORNING }.foodRule)

        // Tap "একই করুন" inside NIGHT -> resets ONLY NIGHT back to common defaults without changing expansion or siblings
        composeTestRule.onNodeWithTag("medicine_form_0_slot_reset_common_button_night").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        med = viewModel.draftPrescription.value.medicines[0]
        assertTrue(med.schedules.all { !it.isCustomOverride })
        val nightReset = med.schedules.first { it.slot == DoseSlot.NIGHT }
        assertEquals("1", nightReset.doseAmount)
        assertEquals(FoodRule.AFTER, nightReset.foodRule)
        assertTrue(nightReset.isExpanded)
        composeTestRule.onNodeWithTag("medicine_form_0_per_slot_mode_bar").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_section").performScrollTo().assertIsDisplayed()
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

    @Test
    fun segmentedModeSwitcher_togglesCommonAndPerSlotModesCleanly() {
        val todayIso = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        viewModel.updateDate(todayIso)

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
        composeTestRule.onNodeWithTag("medicine_form_0_slot_chip_morning").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_chip_night").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Default Mode A: switcher visible, common option selected, separate option unselected & tappable
        composeTestRule.onNodeWithTag("medicine_form_0_dose_mode_switcher")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_slots_reset_common_all_button")
            .assertIsDisplayed()
            .assertIsSelected()
        composeTestRule.onNodeWithTag("medicine_form_0_slots_override_all_button")
            .assertIsDisplayed()
            .assertIsNotSelected()
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_section")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_per_slot_mode_bar").assertDoesNotExist()

        // Tap "আলাদা করুন" -> Mode B: common_dose_section hidden, separate option selected
        composeTestRule.onNodeWithTag("medicine_form_0_slots_override_all_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_slots_override_all_button").assertIsSelected()
        composeTestRule.onNodeWithTag("medicine_form_0_slots_reset_common_all_button").assertIsNotSelected()
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_section").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_per_slot_mode_bar")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_dose_amount_morning")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_override_button_morning").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_reset_common_button_morning").assertDoesNotExist()

        // Tap "সব স্লটে একই নিয়ম" -> back to Mode A: common_dose_section shown again
        composeTestRule.onNodeWithTag("medicine_form_0_slots_reset_common_all_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_slots_reset_common_all_button").assertIsSelected()
        composeTestRule.onNodeWithTag("medicine_form_0_slots_override_all_button").assertIsNotSelected()
        composeTestRule.onNodeWithTag("medicine_form_0_per_slot_mode_bar").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_section")
            .performScrollTo()
            .assertIsDisplayed()

        // Override only NIGHT via per-slot control -> mixed state keeps common_dose_section visible
        viewModel.setSlotOverrideAt(0, DoseSlot.NIGHT, true)
        composeTestRule.waitForIdle()
        assertFalse(viewModel.draftPrescription.value.medicines[0].schedules.first { it.slot == DoseSlot.MORNING }.isCustomOverride)
        assertTrue(viewModel.draftPrescription.value.medicines[0].schedules.first { it.slot == DoseSlot.NIGHT }.isCustomOverride)
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_section").performScrollTo().assertIsDisplayed()

        // Bulk "সব স্লটে একই নিয়ম" button also resets the remaining overridden NIGHT slot in mixed state
        composeTestRule.onNodeWithTag("medicine_form_0_slots_reset_common_all_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertTrue(viewModel.draftPrescription.value.medicines[0].schedules.all { !it.isCustomOverride })
    }

    @Test
    fun decoupledPerSlotMode_overridingSoleOrLastSlot_keepsCommonModeAndResetVisible() {
        val todayIso = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        viewModel.updateDate(todayIso)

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
        composeTestRule.onNodeWithTag("medicine_form_0_slot_chip_morning").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Expand sole MORNING slot and override it per-slot -> global mode switcher MUST remain common
        composeTestRule.onNodeWithTag("medicine_form_0_slot_header_morning").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_override_button_morning").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        val med = viewModel.draftPrescription.value.medicines[0]
        assertFalse(med.isPerSlotMode)
        assertTrue(med.schedules.single().isCustomOverride)
        composeTestRule.onNodeWithTag("medicine_form_0_slots_reset_common_all_button")
            .performScrollTo()
            .assertIsSelected()
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_section")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_per_slot_mode_bar").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_reset_common_button_morning")
            .performScrollTo()
            .assertIsDisplayed()

        // Resetting sole slot via per-slot "একই করুন" brings it cleanly back to inherited
        composeTestRule.onNodeWithTag("medicine_form_0_slot_reset_common_button_morning").performClick()
        composeTestRule.waitForIdle()
        assertFalse(viewModel.draftPrescription.value.medicines[0].schedules.single().isCustomOverride)
    }

    @Test
    fun savedStateHandleRestore_isPerSlotModeInferenceAndExplicitFalsePreserved() {
        val legacyAllOverrideJson = """
            {
              "id": "p-legacy-mode",
              "date": "2026-12-20",
              "medicines": [
                {
                  "name": "Napa",
                  "type": "TABLET",
                  "commonDoseAmount": "1",
                  "commonDoseUnit": "টি",
                  "schedules": [
                    { "slot": "MORNING", "time": "08:00", "doseAmount": "1", "doseUnit": "টি", "isExpanded": true, "foodRule": "AFTER", "isCustomOverride": true },
                    { "slot": "NIGHT", "time": "22:00", "doseAmount": "2", "doseUnit": "টি", "isExpanded": false, "foodRule": "BEFORE", "isCustomOverride": true }
                  ],
                  "durationDays": "5",
                  "intervalDays": 1,
                  "isAsNeeded": false,
                  "isOngoing": false
                }
              ]
            }
        """.trimIndent()
        val legacyVm = PrescriptionCarouselViewModel(
            prescriptionRepository,
            reminderRepository,
            savedStateHandle = SavedStateHandle(mapOf("draft_prescription_json" to legacyAllOverrideJson))
        )
        assertTrue(legacyVm.draftPrescription.value.medicines.single().isPerSlotMode)

        val explicitCommonJson = legacyAllOverrideJson.replace(
            """"isOngoing": false""",
            """"isOngoing": false, "isPerSlotMode": false"""
        )
        val explicitVm = PrescriptionCarouselViewModel(
            prescriptionRepository,
            reminderRepository,
            savedStateHandle = SavedStateHandle(mapOf("draft_prescription_json" to explicitCommonJson))
        )
        val restored = explicitVm.draftPrescription.value.medicines.single()
        assertFalse(restored.isPerSlotMode)
        assertTrue(restored.schedules.all { it.isCustomOverride })
    }

    @Test
    fun updateScheduleTimeAt_clampsStandardSlotsAndLeavesCustomUnclamped() {
        val idx = viewModel.addEmptyDraftMedicine()
        viewModel.toggleSlotAt(idx, DoseSlot.MORNING)
        viewModel.toggleSlotAt(idx, DoseSlot.NOON)
        viewModel.toggleSlotAt(idx, DoseSlot.NIGHT)
        viewModel.toggleSlotAt(idx, DoseSlot.CUSTOM)

        viewModel.updateScheduleTimeAt(idx, DoseSlot.MORNING, "04:15")
        viewModel.updateScheduleTimeAt(idx, DoseSlot.NOON, "16:45")
        viewModel.updateScheduleTimeAt(idx, DoseSlot.NIGHT, "23:55")
        viewModel.updateScheduleTimeAt(idx, DoseSlot.CUSTOM, "03:30")

        val scheds = viewModel.draftPrescription.value.medicines[idx].schedules.associateBy { it.slot }
        assertEquals("06:00", scheds[DoseSlot.MORNING]?.time)
        assertEquals("15:00", scheds[DoseSlot.NOON]?.time)
        assertEquals("23:00", scheds[DoseSlot.NIGHT]?.time)
        assertEquals("03:30", scheds[DoseSlot.CUSTOM]?.time)
    }

    @Test
    fun prnStaleFoodRule_doesNotTriggerFalseDirtyState_andDurationBoundaryMatchesReminders() = runTest {
        val today = LocalDate.now()
        val presDate = today.minusDays(3) // duration=3 -> active days: -3, -2, -1; NOT active on today!
        val prnPres = com.mediciplanner.app.data.local.entity.PrescriptionEntity(
            id = "p-prn-dirty",
            parentId = "p-prn-dirty",
            date = presDate.format(DateTimeFormatter.ISO_LOCAL_DATE),
            createdAt = "${presDate}T08:00:00"
        )
        val prnMed = com.mediciplanner.app.data.local.entity.MedicineEntity(
            id = "m-prn-dirty",
            prescriptionId = prnPres.id,
            name = "Alatrol",
            type = MedicineType.TABLET,
            foodRule = FoodRule.BEFORE,
            durationDays = null,
            createdAt = "${presDate}T08:00:00",
            isAsNeeded = true
        )
        val fixedExpiredPresMed = com.mediciplanner.app.data.local.entity.MedicineEntity(
            id = "m-dur-3",
            prescriptionId = prnPres.id,
            name = "Napa",
            type = MedicineType.TABLET,
            foodRule = FoodRule.AFTER,
            durationDays = 3,
            createdAt = "${presDate}T08:00:00",
            stockCount = 10,
            initialStock = 10,
            isAsNeeded = false
        )
        val sched = com.mediciplanner.app.data.local.entity.DoseScheduleEntity(
            id = "s-dur-3",
            medicineId = fixedExpiredPresMed.id,
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = 1.0,
            doseUnit = "টি",
            foodRule = FoodRule.AFTER
        )
        prescriptionRepository.saveFullPrescription(
            prnPres,
            listOf(prnMed, fixedExpiredPresMed),
            listOf(sched)
        )

        val savedRelation = database.prescriptionDao().getAllPrescriptionsWithMedicines().first().single()
        viewModel.loadPrescriptionForEditing(savedRelation)
        // Simulate stale foodRule on PRN draft medicine
        val staleDraft = viewModel.draftPrescription.value.copy(
            medicines = viewModel.draftPrescription.value.medicines.map { m ->
                if (m.isAsNeeded) m.copy(foodRule = FoodRule.AFTER) else m
            }
        )
        assertFalse(hasPrescriptionChanged(savedRelation, staleDraft))

        // Remaining quantity: day 0 of 10-day course (1/day), after taking 1 today -> 9 remaining
        val activeMed = fixedExpiredPresMed.copy(durationDays = 10)
        val remaining = com.mediciplanner.app.ui.screens.prescription.computeRemainingMedicineQuantity(
            medicine = activeMed,
            schedules = listOf(sched),
            prescriptionDate = today,
            referenceDate = today,
            alreadyTakenTodayQuantity = 1.0
        )
        assertEquals(9.0, remaining!!.first, 1e-6)
        assertEquals("টি", remaining.second)

        // Duration=3 starting 3 days ago -> day 3 (today) MUST be inactive on Home & Track
        val homeVm = com.mediciplanner.app.ui.screens.home.HomeViewModel(
            prescriptionRepository,
            reminderRepository,
            com.mediciplanner.app.data.preferences.ThemePreferences(context)
        )
        val homeState = homeVm.uiState.first { !it.isLoading && it.hasPrescriptions }
        assertTrue(homeState.todayScheduleInfoList.isEmpty())
        homeVm.viewModelScope.cancel()

        val trackVm = com.mediciplanner.app.ui.screens.track.TrackViewModel(prescriptionRepository, reminderRepository)
        val trackState = trackVm.uiState.first { !it.isLoading && it.selectedDate == today }
        assertTrue(trackState.trackedDoses.isEmpty())
        trackVm.viewModelScope.cancel()
    }
}
