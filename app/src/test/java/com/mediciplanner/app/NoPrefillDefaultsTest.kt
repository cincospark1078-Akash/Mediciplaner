package com.mediciplanner.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.core.util.OcrParser
import com.mediciplanner.app.core.util.ParsedMedicine
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.dao.PrescriptionDao
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.ui.screens.prescription.AddPrescriptionListScreen
import com.mediciplanner.app.ui.screens.prescription.DraftSchedule
import com.mediciplanner.app.ui.screens.prescription.PrescriptionCarouselViewModel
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
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class NoPrefillDefaultsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: MediciDatabase
    private lateinit var prescriptionDao: PrescriptionDao
    private lateinit var prescriptionRepository: PrescriptionRepository
    private lateinit var viewModel: PrescriptionCarouselViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prescriptionDao = database.prescriptionDao()
        prescriptionRepository = PrescriptionRepository(prescriptionDao)
        viewModel = PrescriptionCarouselViewModel(prescriptionRepository)
    }

    @After
    fun tearDown() {
        viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
        database.close()
    }

    // (ক) নতুন slot যোগ হলে ডোজের পরিমাণ খালি এবং খাবারের নিয়ম null থাকে
    @Test
    fun newSlotHasBlankDoseAmountAndNullFoodRule() {
        val directDraft = DraftSchedule(slot = DoseSlot.MORNING)
        assertEquals("", directDraft.doseAmount)
        assertNull(directDraft.foodRule)

        viewModel.updateMedicineType(MedicineType.TABLET)
        viewModel.toggleSlot(DoseSlot.MORNING)
        val carouselSlot = viewModel.draftMedicine.value.schedules.single()
        assertEquals("", carouselSlot.doseAmount)
        assertEquals("", carouselSlot.doseUnit)
        assertNull(carouselSlot.foodRule)

        val idx = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineTypeAt(idx, MedicineType.CAPSULE)
        viewModel.toggleSlotAt(idx, DoseSlot.NIGHT)
        val listSlot = viewModel.draftPrescription.value.medicines[idx].schedules.single()
        assertEquals("", listSlot.doseAmount)
        assertEquals("", listSlot.doseUnit)
        assertNull(listSlot.foodRule)

        val ocrDraft = OcrParser.toDraftMedicine(
            ParsedMedicine(
                name = "Tab. Napa 500 mg",
                dose = "1+0+1",
                foodRule = null,
                rawText = "Tab. Napa 500 mg 1+0+1"
            )
        )
        assertEquals(2, ocrDraft.schedules.size)
        assertTrue(ocrDraft.schedules.all { it.foodRule == null })
    }

    // (খ) ডোজের পরিমাণ খালি রেখে সংরক্ষণ করলে তা আটকাবে এবং error দেখাবে
    @Test
    fun blankDoseAmountBlocksSaveAndSetsError() = runTest {
        viewModel.updateDate("2026-12-04")
        val idx = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx, "নাপা")
        viewModel.updateMedicineTypeAt(idx, MedicineType.TABLET)
        viewModel.toggleSlotAt(idx, DoseSlot.MORNING)
        viewModel.updateSlotFoodRuleAt(idx, DoseSlot.MORNING, FoodRule.AFTER)
        viewModel.updateDurationDaysAt(idx, "7")

        var saved = false
        viewModel.reviewAndSave(onSuccess = { saved = true }).join()

        assertFalse("Save must be blocked when doseAmount is blank", saved)
        assertEquals("অনুগ্রহ করে ডোজের পরিমাণ লিখুন", viewModel.errorMessage.value)
        assertEquals("অনুগ্রহ করে ডোজের পরিমাণ লিখুন", viewModel.saveError.value)
        assertTrue(prescriptionDao.getAllPrescriptionsWithMedicines().first().isEmpty())
    }

    // (গ) ডোজ দিয়েও খাবারের নিয়ম না বাছলে সংরক্ষণ আটকাবে ও "খাবারের নিয়ম বাছুন" দেখাবে
    @Test
    fun missingFoodRuleWithValidDoseBlocksSaveAndShowsFoodRuleRequiredError() = runTest {
        viewModel.updateDate("2026-12-04")
        val idx = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx, "সেকলো")
        viewModel.updateMedicineTypeAt(idx, MedicineType.CAPSULE)
        viewModel.toggleSlotAt(idx, DoseSlot.MORNING)
        viewModel.updateScheduleDoseAmountAt(idx, DoseSlot.MORNING, "1")
        viewModel.updateScheduleDoseUnitAt(idx, DoseSlot.MORNING, "টি")
        viewModel.updateDurationDaysAt(idx, "7")

        var saved = false
        viewModel.reviewAndSave(onSuccess = { saved = true }).join()

        assertFalse("Save must be blocked when foodRule is null", saved)
        assertEquals(context.getString(R.string.food_rule_required), viewModel.errorMessage.value)
        assertEquals(context.getString(R.string.food_rule_required), viewModel.saveError.value)
        assertTrue(prescriptionDao.getAllPrescriptionsWithMedicines().first().isEmpty())
    }

    // (ঘ) বাংলা ভগ্নাংশ ডোজ "১/২" ও খাবারের নিয়ম বাছলে DoseScheduleEntity-তে 0.5 এবং নির্বাচিত নিয়ম সেভ হয়
    @Test
    fun bengaliFractionDoseAndSelectedFoodRulePersistCorrectly() = runTest {
        viewModel.updateDate("2026-12-04")
        val idx = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx, "রিভোট্রিল")
        viewModel.updateMedicineTypeAt(idx, MedicineType.TABLET)
        viewModel.toggleSlotAt(idx, DoseSlot.NIGHT)
        viewModel.updateScheduleDoseAmountAt(idx, DoseSlot.NIGHT, "১/২")
        viewModel.updateScheduleDoseUnitAt(idx, DoseSlot.NIGHT, "টি")
        viewModel.updateSlotFoodRuleAt(idx, DoseSlot.NIGHT, FoodRule.BEFORE)
        viewModel.updateDurationDaysAt(idx, "5")

        var saved = false
        viewModel.reviewAndSave(onSuccess = { saved = true }).join()

        assertTrue("Save should succeed. Error: ${viewModel.saveError.value}", saved)
        val savedSchedule = prescriptionDao.getAllPrescriptionsWithMedicines().first()
            .single().medicines.single().doseSchedules.single().doseSchedule
        assertEquals(0.5, savedSchedule.doseAmount, 1e-6)
        assertEquals(FoodRule.BEFORE, savedSchedule.foodRule)
    }

    // (ঙ) আগে সংরক্ষিত প্রেসক্রিপশন edit করলে আসল ডোজ ও খাবারের নিয়ম অপরিবর্তিত লোড হয় এবং নতুন ভার্সন সেভ হয়
    @Test
    fun editingSavedPrescriptionPreservesOriginalDoseAndFoodRuleAndSavesNewVersion() = runTest {
        val presId = UUID.randomUUID().toString()
        val medId = UUID.randomUUID().toString()
        val schedId = UUID.randomUUID().toString()
        val prescription = PrescriptionEntity(
            id = presId,
            parentId = presId,
            versionNumber = 1,
            isLatest = true,
            date = "2026-12-04",
            doctorName = "ডা. করিম",
            createdAt = "2026-12-04T08:00:00"
        )
        val medicine = MedicineEntity(
            id = medId,
            prescriptionId = presId,
            name = "ম্যাক্সপ্রো",
            type = MedicineType.CAPSULE,
            strength = 20.0,
            strengthUnit = "mg",
            durationDays = 10,
            foodRule = FoodRule.AFTER,
            lineageId = medId,
            createdAt = "2026-12-04T08:00:00"
        )
        val schedule = DoseScheduleEntity(
            id = schedId,
            medicineId = medId,
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = 2.0,
            doseUnit = "টি",
            foodRule = FoodRule.EMPTY
        )
        prescriptionRepository.saveFullPrescription(prescription, listOf(medicine), listOf(schedule))

        viewModel.loadPrescriptionByIdForEditing(presId).join()

        val loadedSchedule = viewModel.draftPrescription.value.medicines.single().schedules.single()
        assertEquals("2", loadedSchedule.doseAmount)
        assertEquals(FoodRule.EMPTY, loadedSchedule.foodRule)

        // Update duration and save V2
        viewModel.updateDurationDaysAt(0, "14")
        var saved = false
        viewModel.reviewAndSave(onSuccess = { saved = true }).join()

        assertTrue("Edit save should succeed. Error: ${viewModel.saveError.value}", saved)
        val versions = prescriptionDao.getPrescriptionVersions(presId).first()
        assertEquals(2, versions.size)
        val latestFull = prescriptionDao.getPrescriptionWithMedicinesById(versions.first { it.isLatest }.id)!!
        val v2Sched = latestFull.medicines.single().doseSchedules.single().doseSchedule
        assertEquals(2.0, v2Sched.doseAmount, 1e-6)
        assertEquals(FoodRule.EMPTY, v2Sched.foodRule)
    }

    // (চ) "প্রয়োজনে" (as-needed) ওষুধ ডোজ বা খাবারের নিয়ম ছাড়াও নির্বিঘ্নে সেভ হয়
    @Test
    fun asNeededMedicineRemainsUnaffectedAndSavesWithoutScheduleOrFoodRule() = runTest {
        viewModel.updateDate("2026-12-04")
        val idx = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx, "নাপা এক্সট্রা")
        viewModel.updateMedicineTypeAt(idx, MedicineType.TABLET)
        viewModel.updateMedicineAsNeededAt(idx, true)

        var saved = false
        viewModel.reviewAndSave(onSuccess = { saved = true }).join()

        assertTrue("As-needed medicine should save cleanly. Error: ${viewModel.saveError.value}", saved)
        val savedMed = prescriptionDao.getAllPrescriptionsWithMedicines().first().single().medicines.single()
        assertTrue(savedMed.medicine.isAsNeeded)
        assertTrue(savedMed.doseSchedules.isEmpty())
    }

    // (ছ) UI টেস্ট: ফর্মে নতুন slot যোগ করলে ডোজ খালি থাকে, কোনো food-rule chip selected থাকে না, এবং সেভ চাপলে inline error দেখায়
    @Test
    fun formUiShowsUnselectedFoodRuleChipsAndInlineErrorUntilSelected() {
        viewModel.updateDate("2026-12-04")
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

        composeTestRule.onNodeWithTag("medicine_form_0_name_input").performScrollTo().performTextInput("নাপা")
        composeTestRule.onNodeWithTag("medicine_form_0_type_chip_tablet").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_chip_morning").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("medicine_form_0_duration_input").performScrollTo().performTextInput("7")
        composeTestRule.waitForIdle()

        // New slot must start with blank doseAmount and NO food-rule chip selected
        val createdSlot = viewModel.draftPrescription.value.medicines.single().schedules.single()
        assertEquals("", createdSlot.doseAmount)
        assertNull(createdSlot.foodRule)

        FoodRule.entries.forEach { rule ->
            composeTestRule.onNodeWithTag("medicine_form_0_food_rule_morning_${rule.name.lowercase()}")
                .performScrollTo()
                .assertIsNotSelected()
        }

        // Fill dose only, leave foodRule unselected, tap Save -> blocked & inline error shown
        composeTestRule.onNodeWithTag("medicine_form_0_dose_amount_morning").performScrollTo().performTextInput("১/২")
        composeTestRule.onNodeWithTag("add_prescription_save_button").performClick()
        composeTestRule.waitForIdle()

        assertFalse(dismissed)
        composeTestRule.onNodeWithTag("medicine_form_0_error_food_rule_morning")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals(context.getString(R.string.food_rule_required))

        // Select FoodRule -> inline error disappears and Save succeeds
        composeTestRule.onNodeWithTag("medicine_form_0_food_rule_morning_after").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_food_rule_morning_after").assertIsSelected()
        composeTestRule.onNodeWithTag("medicine_form_0_error_food_rule_morning").assertDoesNotExist()
    }
}
