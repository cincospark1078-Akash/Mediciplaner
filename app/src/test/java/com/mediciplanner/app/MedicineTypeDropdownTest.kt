package com.mediciplanner.app

import android.app.AlarmManager
import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.notification.ReminderScheduler
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.ui.screens.prescription.AddPrescriptionListScreen
import com.mediciplanner.app.ui.screens.prescription.DraftMedicine
import com.mediciplanner.app.ui.screens.prescription.PrescriptionCarouselViewModel
import com.mediciplanner.app.ui.screens.prescription.components.Card2MedicineDetails
import com.mediciplanner.app.ui.screens.prescription.components.MedicineFormCard
import com.mediciplanner.app.ui.screens.prescription.getMedicineTypeResId
import com.mediciplanner.app.ui.screens.prescription.getStockLabelResId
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class MedicineTypeDropdownTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: MediciDatabase
    private lateinit var viewModel: PrescriptionCarouselViewModel

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val prescriptionRepository = PrescriptionRepository(database.prescriptionDao())
        val reminderRepository = ReminderRepository(database.reminderDao())
        val reminderScheduler = ReminderScheduler(context)
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        viewModel = PrescriptionCarouselViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            reminderScheduler = reminderScheduler
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun medicineFormCard_typeDropdownReplacesChipsListsAllBengaliTypesAndSyncsUnits() {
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

        // Chip buttons are gone; Row (type_row) holds left label + dropdown anchor
        MedicineType.entries.forEach { type ->
            composeTestRule.onNodeWithTag("medicine_form_0_type_chip_${type.name.lowercase()}")
                .assertDoesNotExist()
        }
        composeTestRule.onNodeWithTag("medicine_form_0_header_type").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_type_row")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_type_dropdown")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.field_medicine_type))
            .assertIsDisplayed()

        // Enter merged name + strength first
        composeTestRule.onNodeWithTag("medicine_form_0_name_input")
            .performScrollTo()
            .performTextInput("Napa 500 mg")
        composeTestRule.waitForIdle()
        assertEquals("500", viewModel.draftPrescription.value.medicines[0].strength)
        assertEquals("mg", viewModel.draftPrescription.value.medicines[0].strengthUnit)

        // Open dropdown and verify all 8 Bengali types are rendered as menu options
        composeTestRule.onNodeWithTag("medicine_form_0_type_dropdown")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        MedicineType.entries.forEach { type ->
            composeTestRule.onNodeWithTag("medicine_form_0_type_option_${type.name.lowercase()}")
                .performScrollTo()
                .assertIsDisplayed()
                .assertTextEquals(context.getString(getMedicineTypeResId(type)))
        }

        // Select SYRUP -> dropdown shows "সিরাপ" and dose/stock sync to mL
        composeTestRule.onNodeWithTag("medicine_form_0_type_option_syrup")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals(MedicineType.SYRUP, viewModel.draftPrescription.value.medicines[0].type)
        composeTestRule.onNodeWithTag("medicine_form_0_type_dropdown")
            .performScrollTo()
            .assertTextContains("সিরাপ")

        composeTestRule.onNodeWithTag("medicine_form_0_slot_chip_morning")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals("mL", viewModel.draftPrescription.value.medicines[0].commonDoseUnit)
        assertEquals("mL", viewModel.draftPrescription.value.medicines[0].schedules[0].doseUnit)
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_unit_badge", useUnmergedTree = true)
            .performScrollTo()
            .assertTextEquals("mL")
        composeTestRule.onNodeWithText(context.getString(getStockLabelResId(MedicineType.SYRUP)))
            .performScrollTo()
            .assertIsDisplayed()

        // Switch to DROPS via dropdown -> dose/stock sync to "drop" / "ফোঁটা", merged strength preserved
        composeTestRule.onNodeWithTag("medicine_form_0_name_input").performScrollTo()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_type_dropdown")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_type_option_drops")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals(MedicineType.DROPS, viewModel.draftPrescription.value.medicines[0].type)
        assertEquals("drop", viewModel.draftPrescription.value.medicines[0].commonDoseUnit)
        assertEquals("drop", viewModel.draftPrescription.value.medicines[0].schedules[0].doseUnit)
        assertEquals("500", viewModel.draftPrescription.value.medicines[0].strength)
        assertEquals("mg", viewModel.draftPrescription.value.medicines[0].strengthUnit)
        composeTestRule.onNodeWithTag("medicine_form_0_type_dropdown")
            .performScrollTo()
            .assertTextContains("ড্রপস")
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_unit_badge", useUnmergedTree = true)
            .performScrollTo()
            .assertTextEquals("ফোঁটা")
        composeTestRule.onNodeWithText(context.getString(getStockLabelResId(MedicineType.DROPS)))
            .performScrollTo()
            .assertIsDisplayed()

        // Switch to SPRAY via dropdown -> dose/stock sync to "spray"
        composeTestRule.onNodeWithTag("medicine_form_0_name_input").performScrollTo()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_type_dropdown")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_type_option_spray")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals(MedicineType.SPRAY, viewModel.draftPrescription.value.medicines[0].type)
        assertEquals("spray", viewModel.draftPrescription.value.medicines[0].commonDoseUnit)
        assertEquals("spray", viewModel.draftPrescription.value.medicines[0].schedules[0].doseUnit)
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_unit_badge", useUnmergedTree = true)
            .performScrollTo()
            .assertTextEquals("spray")
        composeTestRule.onNodeWithText(context.getString(getStockLabelResId(MedicineType.SPRAY)))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun card2Carousel_typeDropdownReplacesChipsShowsErrorAndSyncsUnits() {
        var showError by mutableStateOf(true)
        viewModel.updateMedicineName("Azmacort Inhaler 100 mcg")

        composeTestRule.setContent {
            MediciTheme {
                val draftMedicine by viewModel.draftMedicine.collectAsState()
                Card2MedicineDetails(
                    draftMedicine = draftMedicine,
                    onNameChanged = { viewModel.updateMedicineName(it) },
                    onTypeChanged = { viewModel.updateMedicineType(it) },
                    onStrengthChanged = { viewModel.updateStrength(it) },
                    onStrengthUnitChanged = { viewModel.updateStrengthUnit(it) },
                    showError = showError
                )
            }
        }
        composeTestRule.waitForIdle()

        // Old LazyRow & scroll arrows must not exist
        composeTestRule.onNodeWithTag("medicine_type_row").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_type_scroll_left").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_type_scroll_right").assertDoesNotExist()
        MedicineType.entries.forEach { type ->
            composeTestRule.onNodeWithTag("type_chip_${type.name.lowercase()}").assertDoesNotExist()
        }

        // Validation error visible until type is chosen
        composeTestRule.onNodeWithTag("medicine_type_dropdown").assertIsDisplayed()
        composeTestRule.onNodeWithTag("error_type_required").assertIsDisplayed()

        // Open dropdown -> verify all 8 Bengali options -> pick INHALER
        composeTestRule.onNodeWithTag("medicine_type_dropdown").performClick()
        composeTestRule.waitForIdle()

        MedicineType.entries.forEach { type ->
            composeTestRule.onNodeWithTag("type_option_${type.name.lowercase()}")
                .performScrollTo()
                .assertIsDisplayed()
                .assertTextEquals(context.getString(getMedicineTypeResId(type)))
        }

        composeTestRule.onNodeWithTag("type_option_inhaler")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals(MedicineType.INHALER, viewModel.draftMedicine.value.type)
        assertEquals("100", viewModel.draftMedicine.value.strength)
        assertEquals("mcg", viewModel.draftMedicine.value.strengthUnit)
        composeTestRule.onNodeWithTag("medicine_type_dropdown").assertTextContains("ইনহেলার")
        composeTestRule.onNodeWithTag("error_type_required").assertDoesNotExist()

        // Verify toggling slot now auto-syncs doseUnit to "puff"
        viewModel.toggleSlot(DoseSlot.MORNING)
        assertEquals("puff", viewModel.draftMedicine.value.schedules.single().doseUnit)
    }

    @Test
    fun bengaliTypeDropdownStringsMatchAcrossDefaultAndBnResources() {
        val bnConfig = Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag("bn"))
        }
        val bnContext = context.createConfigurationContext(bnConfig)

        val keys = listOf(
            R.string.field_medicine_name,
            R.string.field_medicine_type,
            R.string.field_medicine_type_placeholder,
            R.string.error_type_required,
            R.string.followup_type_label,
            R.string.followup_detail_type_label
        ) + MedicineType.entries.map { getMedicineTypeResId(it) }

        keys.forEach { resId ->
            val defaultVal = context.getString(resId)
            val bnVal = bnContext.getString(resId)
            assertTrue("String resource $resId must not be blank", defaultVal.isNotBlank())
            assertEquals("Default and values-bn must match for $resId", defaultVal, bnVal)
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w320dp-h640dp")
    fun medicineFormCard_typeRowFitsNarrowScreenWithoutClipping() {
        val draft = DraftMedicine(
            name = "Ceftriaxone 1g",
            type = MedicineType.INJECTION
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

        val rowNode = composeTestRule.onNodeWithTag("medicine_form_0_type_row").performScrollTo()
        val labelNode = composeTestRule.onNodeWithText(context.getString(R.string.field_medicine_type))
        val dropdownNode = composeTestRule.onNodeWithTag("medicine_form_0_type_dropdown")

        rowNode.assertIsDisplayed()
        labelNode.assertIsDisplayed()
        dropdownNode.assertIsDisplayed().assertTextContains("ইনজেকশন")

        val rowBounds = rowNode.getBoundsInRoot()
        val labelBounds = labelNode.getBoundsInRoot()
        val dropdownBounds = dropdownNode.getBoundsInRoot()

        assertTrue("Label must sit left of dropdown", labelBounds.right <= dropdownBounds.left)
        assertTrue("Dropdown must stay within row right edge", dropdownBounds.right <= rowBounds.right)
        assertTrue("Dropdown must keep positive width on narrow screens", (dropdownBounds.right - dropdownBounds.left).value > 100f)

        val labelCenterY = (labelBounds.top.value + labelBounds.bottom.value) / 2f
        val dropdownCenterY = (dropdownBounds.top.value + dropdownBounds.bottom.value) / 2f
        assertTrue(
            "Label and dropdown should be vertically centered (diff=${kotlin.math.abs(labelCenterY - dropdownCenterY)})",
            kotlin.math.abs(labelCenterY - dropdownCenterY) <= 2f
        )
    }
}
