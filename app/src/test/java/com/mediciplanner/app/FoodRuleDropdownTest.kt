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
import com.mediciplanner.app.data.local.converter.Converters
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.ui.screens.prescription.AddPrescriptionListScreen
import com.mediciplanner.app.ui.screens.prescription.DraftSchedule
import com.mediciplanner.app.ui.screens.prescription.PrescriptionCarouselViewModel
import com.mediciplanner.app.ui.screens.prescription.components.MedicineFormSlotItem
import com.mediciplanner.app.ui.screens.prescription.getFoodRuleResId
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
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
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
class FoodRuleDropdownTest {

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
    fun slotItem_foodRuleDropdownShowsIntakeBasedLabelsUnselectedHelperAndAllFiveOptions() {
        var currentType by mutableStateOf<MedicineType?>(MedicineType.TABLET)
        var currentSchedule by mutableStateOf(
            DraftSchedule(
                slot = DoseSlot.MORNING,
                doseAmount = "1",
                doseUnit = "টি",
                foodRule = null,
                isCustomOverride = true
            )
        )

        composeTestRule.setContent {
            MediciTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineFormSlotItem(
                        medicineIndex = 0,
                        schedule = currentSchedule,
                        medicineType = currentType,
                        availableDoseUnits = listOf("টি"),
                        is24Hour = false,
                        showError = false,
                        onTimeClick = {},
                        onDoseAmountChanged = {},
                        onDoseUnitChanged = {},
                        onFoodRuleChanged = { rule ->
                            currentSchedule = currentSchedule.copy(foodRule = rule)
                        }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Old chip row & chips must not exist
        composeTestRule.onNodeWithTag("medicine_form_0_food_rule_row_morning").assertDoesNotExist()
        FoodRule.entries.forEach { rule ->
            composeTestRule.onNodeWithTag("medicine_form_0_food_rule_morning_${rule.name.lowercase()}")
                .assertDoesNotExist()
        }

        // Unselected ingested label ("সেবনের নিয়ম *") and helper text
        composeTestRule.onNodeWithTag("medicine_form_0_food_rule_dropdown_morning")
            .assertIsDisplayed()
            .assertTextContains("সেবনের নিয়ম *")
        composeTestRule.onNodeWithTag("medicine_form_0_food_rule_helper_morning")
            .assertIsDisplayed()
            .assertTextEquals("ড্রপ ডাউন থেকে নির্দেশিত নিয়ম নির্বাচন করুন")

        // Switch to administered type -> label updates to "গ্রহণের নিয়ম *"
        currentType = MedicineType.INHALER
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_food_rule_dropdown_morning")
            .assertTextContains("গ্রহণের নিয়ম *")

        // Open dropdown and verify all 5 Bengali options
        composeTestRule.onNodeWithTag("medicine_form_0_food_rule_dropdown_morning").performClick()
        composeTestRule.waitForIdle()

        val expectedOptions = listOf(
            FoodRule.BEFORE to "খাবারের আগে",
            FoodRule.AFTER to "খাবারের পরে",
            FoodRule.WITH to "খাবারের সাথে",
            FoodRule.EMPTY to "খালি পেটে",
            FoodRule.ANY to "খাবারের আগে বা পরে যেকোনো সময়"
        )
        expectedOptions.forEach { (rule, expectedText) ->
            composeTestRule.onNodeWithTag("medicine_form_0_food_rule_option_morning_${rule.name.lowercase()}")
                .performScrollTo()
                .assertIsDisplayed()
                .assertTextEquals(expectedText)
        }

        // Select FoodRule.ANY -> chosen option appears in box, helper text disappears
        composeTestRule.onNodeWithTag("medicine_form_0_food_rule_option_morning_any")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals(FoodRule.ANY, currentSchedule.foodRule)
        composeTestRule.onNodeWithTag("medicine_form_0_food_rule_dropdown_morning")
            .assertTextContains("খাবারের আগে বা পরে যেকোনো সময়")
        composeTestRule.onNodeWithTag("medicine_form_0_food_rule_helper_morning").assertDoesNotExist()
    }

    @Test
    fun addPrescription_selectFoodRuleAnyPersistsToRoomAndNullStillBlocksSave() = runTest {
        viewModel.updateDate("2026-12-15")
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
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_amount").performScrollTo().performTextInput("1")
        composeTestRule.onNodeWithTag("medicine_form_0_duration_input").performScrollTo().performTextInput("5")
        composeTestRule.waitForIdle()

        // Saving while commonFoodRule == null is blocked and shows error
        composeTestRule.onNodeWithTag("add_prescription_save_button").performClick()
        composeTestRule.waitForIdle()
        assertFalse(dismissed)
        composeTestRule.onNodeWithTag("medicine_form_0_error_common_food_rule")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals(context.getString(R.string.food_rule_required))

        // Select FoodRule.ANY and save -> persists FoodRule.ANY by enum name
        composeTestRule.onNodeWithTag("medicine_form_0_common_food_rule_dropdown").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_common_food_rule_option_any").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("add_prescription_save_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            dismissed || viewModel.saveError.value != null || viewModel.errorMessage.value != null
        }
        assertTrue(dismissed)

        val savedSchedule = db.prescriptionDao().getAllPrescriptionsWithMedicines().first()
            .single().medicines.single().doseSchedules.single().doseSchedule
        assertEquals(FoodRule.ANY, savedSchedule.foodRule)
        assertEquals("ANY", Converters().fromFoodRule(FoodRule.ANY))
        assertEquals(FoodRule.ANY, Converters().toFoodRule("ANY"))
    }

    @Test
    fun ocrParser_neverAssignsFoodRuleAnyAutomatically() {
        val sampleLines = listOf(
            "Tab. Napa 500mg 1+0+1 5 days",
            "Tab. Seclo 20mg 1+0+0 before meal 7 days",
            "Cap. Maxpro 20mg 1+0+1 empty stomach",
            "Syp. Napa 5ml 1+1+1 after meal",
            "Tab. Zinc 20mg 0+0+1 with meal",
            "Tab. Vitamin D 1+0+0 anytime before or after meal",
            "Tab. Calcium 500mg খাবারের আগে বা পরে যেকোনো সময় 1+0+0",
            "Tab. Iron 100mg যেকোনো সময় 1+0+0"
        )
        val parsed = OcrParser.parseMedicines(sampleLines.joinToString("\n"))
        assertEquals(sampleLines.size, parsed.size)
        parsed.forEach { med ->
            assertNotEquals("OcrParser must never assign FoodRule.ANY", FoodRule.ANY, med.foodRule)
            val draft = OcrParser.toDraftMedicine(med)
            assertNotEquals("toDraftMedicine must never assign FoodRule.ANY", FoodRule.ANY, draft.foodRule)
            draft.schedules.forEach { sched ->
                assertNotEquals("DraftSchedule must never assign FoodRule.ANY", FoodRule.ANY, sched.foodRule)
            }
        }
        assertNull(parsed.first().foodRule)
        assertNull(parsed.last().foodRule)
    }

    @Test
    fun foodRuleStringsMatchAcrossDefaultAndBnResources() {
        val bnConfig = Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag("bn"))
        }
        val bnContext = context.createConfigurationContext(bnConfig)

        val keys = listOf(
            R.string.field_food_rule_ingested,
            R.string.field_food_rule_administered,
            R.string.food_rule_helper_unselected,
            R.string.food_rule_required
        ) + FoodRule.entries.map { getFoodRuleResId(it) }

        keys.forEach { resId ->
            val defaultVal = context.getString(resId)
            val bnVal = bnContext.getString(resId)
            assertTrue("String resource $resId must not be blank", defaultVal.isNotBlank())
            assertEquals("Default and values-bn must match for $resId", defaultVal, bnVal)
        }
    }
}
