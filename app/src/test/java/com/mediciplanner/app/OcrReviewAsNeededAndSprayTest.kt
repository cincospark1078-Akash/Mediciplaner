package com.mediciplanner.app

import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.core.util.OcrHelper
import com.mediciplanner.app.core.util.OcrParser
import com.mediciplanner.app.core.util.ParsedMedicine
import com.mediciplanner.app.core.util.UnitHelper
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.util.UnitValidator
import com.mediciplanner.app.ui.screens.prescription.AddPrescriptionListScreen
import com.mediciplanner.app.ui.screens.prescription.OcrReviewScreen
import com.mediciplanner.app.ui.screens.prescription.PrescriptionCarouselViewModel
import com.mediciplanner.app.ui.screens.prescription.getMedicineTypeResId
import com.mediciplanner.app.ui.screens.prescription.isIncompleteCombinationName
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OcrReviewAsNeededAndSprayTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun ocrParser_infersSprayTypeDistinctFromInhaler_andParsesAsNeededSos() {
        val sampleText = """
            GTN Spray 400 mcg/spray SOS
            Salbutamol Inhaler 100 mcg/puff 1+0+1
            Tab. Rivo 0.5 mg প্রয়োজনে
        """.trimIndent()

        val parsed = OcrParser.parseMedicines(sampleText)
        assertEquals(3, parsed.size)

        val gtnParsed = parsed[0]
        assertTrue(gtnParsed.isAsNeeded)
        val gtnDraft = OcrParser.toDraftMedicine(gtnParsed)
        assertEquals(MedicineType.SPRAY, gtnDraft.type)
        assertEquals("400", gtnDraft.strength)
        assertEquals("mcg/spray", gtnDraft.strengthUnit)
        assertTrue(gtnDraft.isAsNeeded)
        assertTrue(gtnDraft.schedules.isEmpty())
        assertEquals("", gtnDraft.durationDays)

        val inhalerDraft = OcrParser.toDraftMedicine(parsed[1])
        assertEquals(MedicineType.INHALER, inhalerDraft.type)
        assertFalse(inhalerDraft.isAsNeeded)

        val rivoDraft = OcrParser.toDraftMedicine(parsed[2])
        assertEquals(MedicineType.TABLET, rivoDraft.type)
        assertTrue(rivoDraft.isAsNeeded)
        assertTrue(rivoDraft.schedules.isEmpty())
    }

    @Test
    fun sprayType_hasBengaliLabelAndValidUnits() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("স্প্রে", context.getString(getMedicineTypeResId(MedicineType.SPRAY)))
        assertTrue(UnitHelper.getStrengthUnitsForType(MedicineType.SPRAY).contains("mcg/spray"))
        assertTrue(UnitHelper.getDoseUnitsForType(MedicineType.SPRAY).contains("spray"))
        UnitValidator.validateUnits(MedicineType.SPRAY, "mcg/spray", "spray")
        UnitValidator.validateUnits(MedicineType.SPRAY, "mcg", "puff")
    }

    @Test
    fun ocrReviewScreen_asNeededToggle_hidesDoseAndFoodRule_andCarriesForwardToAddPrescriptionListAndSaves() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val fakeOcrHelper = object : OcrHelper(context) {
                override fun recognizeText(
                    imageUri: Uri,
                    onSuccess: (String) -> Unit,
                    onFailure: (Exception) -> Unit
                ) {
                    onSuccess("GTN Spray 400 mcg\nTab. Napa 500 mg 1+0+1 খাওয়ার পরে")
                }
            }

            val repo = PrescriptionRepository(db.prescriptionDao())
            val viewModel = PrescriptionCarouselViewModel(
                prescriptionRepository = repo,
                ocrHelper = fakeOcrHelper
            )
            viewModel.updateDate("2026-12-06")
            viewModel.processOcrImage(Uri.parse("file:///tmp/rx_gtn_spray.jpg"))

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

            // Review screen displays single প্রয়োজনে toggle (default OFF); no "নিয়মিত" chip
            composeTestRule.onNodeWithTag("ocr_review_screen").assertIsDisplayed()
            composeTestRule.onNodeWithTag("ocr_review_mode_regular_0").assertDoesNotExist()
            composeTestRule.onNodeWithTag("ocr_review_as_needed_toggle_0").assertIsDisplayed().assertIsOff()

            // While regular (toggle OFF), missing foodRule on GTN Spray blocks "সব যোগ করুন"
            composeTestRule.onNodeWithTag("ocr_review_add_all_button").performClick()
            composeTestRule.waitForIdle()
            assertTrue(viewModel.showOcrReview.value)
            composeTestRule.onNodeWithTag("ocr_review_validation_error").assertIsDisplayed()

            // Switch GTN Spray card to "প্রয়োজনে" (as-needed)
            composeTestRule.onNodeWithTag("ocr_review_as_needed_toggle_0")
                .performScrollTo()
                .performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("ocr_review_as_needed_toggle_0").assertIsOn()

            // Dose & food rule fields are hidden and as-needed info banner appears
            composeTestRule.onNodeWithTag("ocr_review_as_needed_info_0")
                .performScrollTo()
                .assertIsDisplayed()
            composeTestRule.onNodeWithTag("ocr_review_dose_input_0").assertDoesNotExist()
            composeTestRule.onNodeWithTag("ocr_review_food_rule_dropdown_0").assertDoesNotExist()
            composeTestRule.onNodeWithTag("ocr_review_food_rule_warning_chip_0").assertDoesNotExist()

            // Clicking "সব যোগ করুন" now succeeds and carries isAsNeeded + SPRAY type into AddPrescriptionListScreen
            composeTestRule.onNodeWithTag("ocr_review_add_all_button").performClick()
            composeTestRule.waitForIdle()

            assertFalse(viewModel.showOcrReview.value)
            val draftedMeds = viewModel.draftPrescription.value.medicines
            assertEquals(2, draftedMeds.size)

            val draftedSpray = draftedMeds[0]
            assertEquals(MedicineType.SPRAY, draftedSpray.type)
            assertTrue(draftedSpray.isAsNeeded)
            assertTrue(draftedSpray.schedules.isEmpty())
            assertEquals("", draftedSpray.durationDays)

            val draftedNapa = draftedMeds[1]
            assertEquals(MedicineType.TABLET, draftedNapa.type)
            assertFalse(draftedNapa.isAsNeeded)
            assertEquals(2, draftedNapa.schedules.size)

            // Verify MedicineFormCard 0 shows SPRAY in type dropdown & "প্রয়োজনে" toggle ON
            composeTestRule.onNodeWithTag("medicine_form_0_type_dropdown")
                .performScrollTo()
                .assertIsDisplayed()
                .assertTextContains("স্প্রে")
            composeTestRule.onNodeWithTag("medicine_form_0_as_needed_toggle")
                .performScrollTo()
                .assertIsDisplayed()
                .assertIsOn()

            // Scroll LazyColumn to medicine card 1 and fill duration for regular medicine (index 1), then save end-to-end
            composeTestRule.onNodeWithTag("add_prescription_lazy_column")
                .performScrollToIndex(3)
            composeTestRule.waitForIdle()
            if (composeTestRule.onAllNodesWithTag("medicine_form_1_duration_input").fetchSemanticsNodes().isEmpty()) {
                composeTestRule.onNodeWithTag("medicine_form_card_toggle_1").performClick()
                composeTestRule.waitForIdle()
            }
            composeTestRule.onNodeWithTag("medicine_form_1_duration_input")
                .performScrollTo()
                .performTextReplacement("7")
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("add_prescription_save_button").performClick()
            composeTestRule.waitForIdle()

            // Wait briefly for coroutine save completion
            val savedPrescriptions = repo.allPrescriptionsWithMedicines.first { it.isNotEmpty() }
            assertEquals(1, savedPrescriptions.size)
            val savedSprayEntity = savedPrescriptions.single().medicines
                .first { it.medicine.type == MedicineType.SPRAY }.medicine
            assertTrue(savedSprayEntity.isAsNeeded)
            assertNull(savedSprayEntity.durationDays)
        } finally {
            db.close()
        }
    }

    @Test
    fun ocrParser_preservesCombinationStrengthFollowedByParentheticalGeneric_withoutDroppingFirstNumber() {
        val sampleText = """
            Tab. Preclot AS 75 mg + 75 mg (Clopidogrel + Aspirin) 0+1+0 খাওয়ার পরে
            Tab. RTV Eze 10mg+10mg (Rosuvastatin) 0+0+1
        """.trimIndent()

        val parsed = OcrParser.parseMedicines(sampleText)
        assertEquals(2, parsed.size)

        assertEquals("Tab. Preclot AS (Clopidogrel + Aspirin)", parsed[0].name)
        assertEquals("75 mg + 75 mg", parsed[0].strength)
        val draft0 = OcrParser.toDraftMedicine(parsed[0])
        assertEquals("Preclot AS (Clopidogrel + Aspirin)", draft0.name)
        assertEquals("75", draft0.strength)
        assertEquals("mg", draft0.strengthUnit)

        assertEquals("Tab. RTV Eze (Rosuvastatin)", parsed[1].name)
        assertEquals("10mg + 10mg", parsed[1].strength)
        val draft1 = OcrParser.toDraftMedicine(parsed[1])
        assertEquals("RTV Eze (Rosuvastatin)", draft1.name)
        assertEquals("10", draft1.strength)
        assertEquals("mg", draft1.strengthUnit)

        // Even if toDraftMedicine receives raw combined name directly (without prior split),
        // it must not slice only the first number and leave "+ 75 mg" / "+10mg".
        val directDraft = OcrParser.toDraftMedicine(
            ParsedMedicine(
                name = "Tab. Preclot AS 75 mg + 75 mg (Clopidogrel + Aspirin)",
                dose = "0+1+0",
                foodRule = FoodRule.AFTER
            )
        )
        assertEquals("Preclot AS (Clopidogrel + Aspirin)", directDraft.name)
        assertEquals("75", directDraft.strength)
        assertEquals("mg", directDraft.strengthUnit)
    }

    @Test
    fun ocrReviewScreen_showsWarningForIncompleteCombinationNameAndClearsWhenFixed() {
        assertTrue(isIncompleteCombinationName("Preclot AS + 75 mg"))
        assertTrue(isIncompleteCombinationName("RTV Eze +10mg"))
        assertTrue(isIncompleteCombinationName("Tab. Preclot AS + 75 mg (Clopidogrel + Aspirin)"))
        assertFalse(isIncompleteCombinationName("Tab. Preclot AS 75 mg + 75 mg"))
        assertFalse(isIncompleteCombinationName("Tab. RTV Eze 10mg+10mg (Rosuvastatin)"))
        assertFalse(isIncompleteCombinationName("Tab. Preclot AS (Clopidogrel + Aspirin)"))
        assertFalse(isIncompleteCombinationName("Tab. Napa 500 mg"))

        var medicines = listOf(
            ParsedMedicine(
                name = "Preclot AS + 75 mg",
                dose = "0+1+0",
                foodRule = FoodRule.AFTER,
                rawText = "Tab. Preclot AS + 75 mg 0+1+0"
            ),
            ParsedMedicine(
                name = "Tab. Napa 500 mg",
                dose = "1+0+1",
                foodRule = FoodRule.AFTER,
                rawText = "Tab. Napa 500 mg 1+0+1"
            )
        )

        composeTestRule.setContent {
            MediciTheme {
                OcrReviewScreen(
                    imageUri = null,
                    medicines = medicines,
                    onUpdateMedicine = { idx, name, dose, rule ->
                        medicines = medicines.toMutableList().also { list ->
                            list[idx] = list[idx].copy(name = name, dose = dose, foodRule = rule)
                        }
                    },
                    onDeleteMedicine = {},
                    onAddNewMedicine = {},
                    onAddAll = {},
                    onCancel = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // First card has "<text> + <number><unit>" -> warning banner displayed
        composeTestRule.onNodeWithTag("ocr_review_incomplete_combo_warning_0")
            .performScrollTo()
            .assertIsDisplayed()

        // Second card is complete -> no warning banner
        composeTestRule.onNodeWithTag("ocr_review_incomplete_combo_warning_1")
            .assertDoesNotExist()
    }
}
