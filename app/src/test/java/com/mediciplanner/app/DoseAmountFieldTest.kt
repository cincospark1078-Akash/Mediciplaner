package com.mediciplanner.app

import android.content.Context
import android.content.res.Configuration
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
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.core.util.UnitHelper
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.ui.screens.prescription.AddPrescriptionListScreen
import com.mediciplanner.app.ui.screens.prescription.DraftSchedule
import com.mediciplanner.app.ui.screens.prescription.PrescriptionCarouselViewModel
import com.mediciplanner.app.ui.screens.prescription.components.DoseInputRow
import com.mediciplanner.app.ui.screens.prescription.getDoseAmountHelperResId
import com.mediciplanner.app.ui.screens.prescription.getDoseAmountLabelResId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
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
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class DoseAmountFieldTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: MediciDatabase
    private lateinit var viewModel: PrescriptionCarouselViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repository = PrescriptionRepository(db.prescriptionDao())
        viewModel = PrescriptionCarouselViewModel(prescriptionRepository = repository)
    }

    @After
    fun tearDown() {
        viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
        db.close()
    }

    @Test
    fun slotItem_syrupShowsDropdownAndTypeSwitchToTabletResetsToFixedPill() {
        viewModel.updateDate("2026-12-15")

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

        // Select SYRUP and Morning slot
        composeTestRule.onNodeWithTag("medicine_form_0_type_dropdown").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_type_option_syrup").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_slot_chip_morning").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Label uses "সেবনের পরিমাণ *" and default unit is "mL" with common unit dropdown enabled
        composeTestRule.onNodeWithText("সেবনের পরিমাণ *", useUnmergedTree = true).assertExists()
        assertEquals("mL", viewModel.draftPrescription.value.medicines[0].commonDoseUnit)
        assertEquals("mL", viewModel.draftPrescription.value.medicines[0].schedules[0].doseUnit)
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_unit_badge", useUnmergedTree = true)
            .performScrollTo()
            .assertTextEquals("mL")
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_unit_dropdown", useUnmergedTree = true)
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_unit_option_ml").assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_unit_option_tsp")
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals("tsp", viewModel.draftPrescription.value.medicines[0].commonDoseUnit)
        assertEquals("tsp", viewModel.draftPrescription.value.medicines[0].schedules[0].doseUnit)
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_unit_badge", useUnmergedTree = true)
            .assertTextEquals("tsp")

        // Expand MORNING and tap "আলাদা করুন" -> strictly overrides MORNING without flipping global mode
        composeTestRule.onNodeWithTag("medicine_form_0_slot_header_morning").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_override_button_morning").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_section").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_reset_common_button_morning").performScrollTo().assertIsDisplayed()
        // Switch top mode switcher to global Mode B -> common_dose_section hidden
        composeTestRule.onNodeWithTag("medicine_form_0_slots_override_all_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_section").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_dose_amount_helper_morning")
            .performScrollTo()
            .assertTextEquals(context.getString(R.string.dose_helper_syrup))

        // Switching medicine type to TABLET resets both common and overridden slot doseUnit to "টি" and renders fixed pill (no dropdown)
        composeTestRule.onNodeWithTag("medicine_form_0_name_input").performScrollTo()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_type_dropdown").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_type_option_tablet").performClick()
        composeTestRule.waitForIdle()

        assertEquals("টি", viewModel.draftPrescription.value.medicines[0].commonDoseUnit)
        assertEquals("টি", viewModel.draftPrescription.value.medicines[0].schedules[0].doseUnit)
        composeTestRule.onAllNodes(
            androidx.compose.ui.test.hasText("সেবনের পরিমাণ *"),
            useUnmergedTree = true
        ).fetchSemanticsNodes().let { nodes ->
            assertEquals(1, nodes.size)
        }
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_section").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_dose_unit_badge_morning", useUnmergedTree = true)
            .performScrollTo()
            .assertTextEquals("টি")
        composeTestRule.onNodeWithTag("medicine_form_0_dose_unit_dropdown_morning", useUnmergedTree = true)
            .assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_dose_amount_helper_morning")
            .performScrollTo()
            .assertTextEquals(context.getString(R.string.dose_helper_tablet_capsule))
    }

    @Test
    fun slotItem_injectionUsesAdministeredLabelAndAllowsUnitDropdown() {
        viewModel.updateDate("2026-12-15")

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
        val optionCount = composeTestRule.onAllNodesWithTag("medicine_form_0_type_option_injection", useUnmergedTree = true).fetchSemanticsNodes().size
        composeTestRule.onNodeWithTag("medicine_form_0_type_option_injection").performClick()
        composeTestRule.waitForIdle()
        val typeAfterOption = viewModel.draftPrescription.value.medicines[0].type
        val menuStillThere = composeTestRule.onAllNodesWithTag("medicine_form_0_type_menu", useUnmergedTree = true).fetchSemanticsNodes().size

        composeTestRule.onNodeWithTag("medicine_form_0_slot_chip_morning").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        val typeAfterChip = viewModel.draftPrescription.value.medicines[0].type
        if (typeAfterChip == null) throw AssertionError("DIAGINJ2 optionNodes=$optionCount typeAfterOption=$typeAfterOption menuNodesAfterClick=$menuStillThere typeAfterChip=$typeAfterChip")

        composeTestRule.onNodeWithText("গ্রহণের পরিমাণ *", useUnmergedTree = true).assertExists()
        run {
            val m = viewModel.draftPrescription.value.medicines[0]
            if (m.commonDoseUnit != "mL") {
                throw AssertionError("DIAGINJ type=${m.type} commonUnit='${m.commonDoseUnit}' schedules=${m.schedules.map { it.slot.name + ":" + it.doseUnit }} perSlot=${m.isPerSlotMode} meds=${viewModel.draftPrescription.value.medicines.size}")
            }
        }
        assertEquals("mL", viewModel.draftPrescription.value.medicines[0].commonDoseUnit)
        assertEquals("mL", viewModel.draftPrescription.value.medicines[0].schedules[0].doseUnit)
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_unit_dropdown", useUnmergedTree = true)
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_unit_option_ml").assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_unit_option_unit")
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals("unit", viewModel.draftPrescription.value.medicines[0].commonDoseUnit)
        assertEquals("unit", viewModel.draftPrescription.value.medicines[0].schedules[0].doseUnit)
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_unit_badge", useUnmergedTree = true)
            .assertTextEquals("unit")

        // Expand MORNING and tap "আলাদা করুন" -> keeps global mode common section & per-slot reset visible
        composeTestRule.onNodeWithTag("medicine_form_0_slot_header_morning").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_override_button_morning").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_section").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_reset_common_button_morning").performScrollTo().assertIsDisplayed()
        // Switch top mode switcher to global Mode B -> common section hidden and per-slot helper shown
        composeTestRule.onNodeWithTag("medicine_form_0_slots_override_all_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_section").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_dose_amount_helper_morning")
            .performScrollTo()
            .assertTextEquals(context.getString(R.string.dose_helper_injection))
    }

    @Test
    fun doseInputRow_syrupAndInjectionHaveDropdownWhileTabletKeepsFixedPill() {
        var currentType by mutableStateOf(MedicineType.SYRUP)
        var currentSchedule by mutableStateOf(
            DraftSchedule(slot = DoseSlot.MORNING, doseAmount = "5", doseUnit = "mL")
        )

        composeTestRule.setContent {
            MediciTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    DoseInputRow(
                        schedule = currentSchedule,
                        availableUnits = UnitHelper.getDoseUnitsForType(currentType),
                        onAmountChanged = { amt -> currentSchedule = currentSchedule.copy(doseAmount = amt) },
                        onUnitChanged = { unit -> currentSchedule = currentSchedule.copy(doseUnit = unit) },
                        medicineType = currentType
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // SYRUP: ingested label + dropdown (mL, tsp)
        composeTestRule.onNodeWithText("সেবনের পরিমাণ *", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithTag("dose_amount_helper_morning")
            .assertTextEquals(context.getString(R.string.dose_helper_syrup))
        composeTestRule.onNodeWithTag("dose_unit_dropdown_morning", useUnmergedTree = true).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("dose_unit_option_morning_ml").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dose_unit_option_morning_tsp").performClick()
        composeTestRule.waitForIdle()
        assertEquals("tsp", currentSchedule.doseUnit)
        composeTestRule.onNodeWithTag("dose_unit_badge_morning", useUnmergedTree = true).assertTextEquals("tsp")

        // INJECTION: administered label + dropdown (mL, unit)
        currentType = MedicineType.INJECTION
        currentSchedule = currentSchedule.copy(doseUnit = UnitHelper.getDoseUnitsForType(MedicineType.INJECTION).first())
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("গ্রহণের পরিমাণ *", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithTag("dose_amount_helper_morning")
            .assertTextEquals(context.getString(R.string.dose_helper_injection))
        composeTestRule.onNodeWithTag("dose_unit_dropdown_morning", useUnmergedTree = true).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("dose_unit_option_morning_ml").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dose_unit_option_morning_unit").performClick()
        composeTestRule.waitForIdle()
        assertEquals("unit", currentSchedule.doseUnit)
        composeTestRule.onNodeWithTag("dose_unit_badge_morning", useUnmergedTree = true).assertTextEquals("unit")

        // TABLET: ingested label + fixed pill ("টি"), no dropdown
        currentType = MedicineType.TABLET
        currentSchedule = currentSchedule.copy(doseUnit = UnitHelper.getDoseUnitsForType(MedicineType.TABLET).first())
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("সেবনের পরিমাণ *", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithTag("dose_amount_helper_morning")
            .assertTextEquals(context.getString(R.string.dose_helper_tablet_capsule))
        composeTestRule.onNodeWithTag("dose_unit_badge_morning", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("টি")
        composeTestRule.onNodeWithTag("dose_unit_dropdown_morning", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun slotItem_dropsAllowsDropAndMlAndOtherTypesKeepFixedPill() {
        var currentType by mutableStateOf(MedicineType.DROPS)
        var currentSchedule by mutableStateOf(
            DraftSchedule(
                slot = DoseSlot.MORNING,
                doseAmount = "2",
                doseUnit = UnitHelper.getDoseUnitsForType(MedicineType.DROPS).first()
            )
        )

        composeTestRule.setContent {
            MediciTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    DoseInputRow(
                        schedule = currentSchedule,
                        availableUnits = UnitHelper.getDoseUnitsForType(currentType),
                        onAmountChanged = { amt -> currentSchedule = currentSchedule.copy(doseAmount = amt) },
                        onUnitChanged = { unit -> currentSchedule = currentSchedule.copy(doseUnit = unit) },
                        medicineType = currentType
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // DROPS: administered label + dropdown (drop -> ফোঁটা, mL -> mL)
        composeTestRule.onNodeWithText("গ্রহণের পরিমাণ *", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithTag("dose_amount_helper_morning")
            .assertTextEquals(context.getString(R.string.dose_helper_drops))
        composeTestRule.onNodeWithTag("dose_unit_badge_morning", useUnmergedTree = true).assertTextEquals("ফোঁটা")
        composeTestRule.onNodeWithTag("dose_unit_dropdown_morning", useUnmergedTree = true).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("dose_unit_option_morning_drop").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dose_unit_option_morning_ml").performClick()
        composeTestRule.waitForIdle()
        assertEquals("mL", currentSchedule.doseUnit)
        composeTestRule.onNodeWithTag("dose_unit_badge_morning", useUnmergedTree = true).assertTextEquals("mL")

        // All remaining fixed-pill types have no dropdown
        val fixedCases = listOf(
            Triple(MedicineType.CAPSULE, "সেবনের পরিমাণ *", "টি"),
            Triple(MedicineType.INHALER, "গ্রহণের পরিমাণ *", "puff"),
            Triple(MedicineType.SPRAY, "গ্রহণের পরিমাণ *", "spray"),
            Triple(MedicineType.OINTMENT, "গ্রহণের পরিমাণ *", "বার")
        )
        fixedCases.forEach { (type, expectedLabel, expectedPill) ->
            currentType = type
            currentSchedule = currentSchedule.copy(
                doseUnit = UnitHelper.getDoseUnitsForType(type).first()
            )
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithText(expectedLabel, useUnmergedTree = true).assertExists()
            composeTestRule.onNodeWithTag("dose_amount_helper_morning")
                .assertTextEquals(context.getString(getDoseAmountHelperResId(type)))
            composeTestRule.onNodeWithTag("dose_unit_badge_morning", useUnmergedTree = true)
                .assertTextEquals(expectedPill)
            composeTestRule.onNodeWithTag("dose_unit_dropdown_morning", useUnmergedTree = true)
                .assertDoesNotExist()
        }
    }

    @Test
    fun doseAmountStringsMatchAcrossDefaultAndBnResources() {
        val bnConfig = Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag("bn"))
        }
        val bnContext = context.createConfigurationContext(bnConfig)

        val keys = (
            listOf(
                R.string.field_dose_amount_ingested,
                R.string.field_dose_amount_administered,
                R.string.dose_unit_select_desc,
                R.string.dose_amount_helper_text
            ) + MedicineType.entries.flatMap { type ->
                listOf(getDoseAmountLabelResId(type), getDoseAmountHelperResId(type))
            }
        ).distinct()

        keys.forEach { resId ->
            val defaultVal = context.getString(resId)
            val bnVal = bnContext.getString(resId)
            assertTrue("String resource $resId must not be blank", defaultVal.isNotBlank())
            assertEquals("Default and values-bn must match for $resId", defaultVal, bnVal)
        }
    }

    @Test
    fun viewModel_preservesValidUnitWhenSameTypeReselectedAndNeverLeavesUnitBlankWhenTypeSelected() {
        val idx = viewModel.addEmptyDraftMedicine()
        viewModel.toggleSlotAt(idx, DoseSlot.MORNING)
        viewModel.updateScheduleDoseAmountAt(idx, DoseSlot.MORNING, "1")
        viewModel.updateSlotFoodRuleAt(idx, DoseSlot.MORNING, FoodRule.AFTER)

        // Without type, doseUnit is blank
        assertEquals("", viewModel.draftPrescription.value.medicines[idx].schedules[0].doseUnit)

        // Select SYRUP -> synced to default "mL"
        viewModel.updateMedicineTypeAt(idx, MedicineType.SYRUP)
        assertEquals("mL", viewModel.draftPrescription.value.medicines[idx].schedules[0].doseUnit)

        // User picks "tsp"; reselecting SYRUP keeps "tsp"
        viewModel.updateScheduleDoseUnitAt(idx, DoseSlot.MORNING, "tsp")
        assertEquals("tsp", viewModel.draftPrescription.value.medicines[idx].schedules[0].doseUnit)
        viewModel.updateMedicineTypeAt(idx, MedicineType.SYRUP)
        assertEquals("tsp", viewModel.draftPrescription.value.medicines[idx].schedules[0].doseUnit)

        // Trying to pass blank doseUnit while MedicineType is selected resolves to type default ("mL")
        viewModel.updateScheduleDoseUnitAt(idx, DoseSlot.MORNING, "")
        assertEquals("mL", viewModel.draftPrescription.value.medicines[idx].schedules[0].doseUnit)
    }
}
