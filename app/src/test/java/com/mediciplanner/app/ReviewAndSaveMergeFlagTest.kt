package com.mediciplanner.app

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.ui.screens.prescription.PrescriptionCarouselViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReviewAndSaveMergeFlagTest {

    private lateinit var database: MediciDatabase
    private lateinit var prescriptionRepository: PrescriptionRepository
    private lateinit var viewModel: PrescriptionCarouselViewModel
    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prescriptionRepository = PrescriptionRepository(database.prescriptionDao())
        val reminderRepository = ReminderRepository(database.reminderDao())
        viewModel = PrescriptionCarouselViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            savedStateHandle = SavedStateHandle(),
            ioDispatcher = testDispatcher
        )
    }

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun reviewAndSave_mergeFalse_persistsEditedMedicineA_whenSelectedIndexPointsAtB() = runTest {
        viewModel.updateDate("2026-12-20")

        // Step 1: Add medicine A, then add medicine B (leaves _selectedMedicineIndex pointing at B = 1)
        val idxA = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idxA, "Napa")
        viewModel.updateMedicineTypeAt(idxA, MedicineType.TABLET)
        viewModel.updateStrengthAt(idxA, "500")
        viewModel.updateStrengthUnitAt(idxA, "mg")
        viewModel.toggleSlotAt(idxA, DoseSlot.MORNING)
        viewModel.updateScheduleDoseAmountAt(idxA, DoseSlot.MORNING, "1")
        viewModel.updateSlotFoodRuleAt(idxA, DoseSlot.MORNING, FoodRule.AFTER)
        viewModel.updateDurationDaysAt(idxA, "5")

        val idxB = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idxB, "Seclo")
        viewModel.updateMedicineTypeAt(idxB, MedicineType.CAPSULE)
        viewModel.updateStrengthAt(idxB, "20")
        viewModel.updateStrengthUnitAt(idxB, "mg")
        viewModel.toggleSlotAt(idxB, DoseSlot.NIGHT)
        viewModel.updateScheduleDoseAmountAt(idxB, DoseSlot.NIGHT, "1")
        viewModel.updateSlotFoodRuleAt(idxB, DoseSlot.NIGHT, FoodRule.BEFORE)
        viewModel.updateDurationDaysAt(idxB, "7")

        assertEquals(idxB, viewModel.selectedMedicineIndex.value)

        // Step 2: Edit medicine A directly (not B) in the draft list
        viewModel.updateMedicineNameAt(idxA, "Napa Extend")
        viewModel.updateStrengthAt(idxA, "665")
        viewModel.updateDurationDaysAt(idxA, "10")

        // Also simulate stale _draftMedicine-only state (invalid duration) without mutating _draftPrescription
        viewModel.updateDurationDays("")

        // Step 3: Save with mergeDraftMedicineState = false
        var saved = false
        viewModel.reviewAndSave(
            onSuccess = { saved = true },
            mergeDraftMedicineState = false
        ).join()

        assertTrue("Expected reviewAndSave(mergeDraftMedicineState = false) to succeed", saved)

        // Step 4: Verify persisted medicine A matches edited values and B is intact
        val prescriptions = prescriptionRepository.allPrescriptionsWithMedicines.first()
        assertEquals(1, prescriptions.size)
        val savedMeds = prescriptions.first().medicines.map { it.medicine }
        assertEquals(2, savedMeds.size)

        val savedA = savedMeds.find { it.name == "Napa Extend" }
        assertNotNull("Expected edited medicine A ('Napa Extend') to be persisted", savedA)
        assertEquals(665.0, savedA!!.strength ?: 0.0, 0.001)
        assertEquals(10, savedA.durationDays)

        val savedB = savedMeds.find { it.name == "Seclo" }
        assertNotNull("Expected medicine B ('Seclo') to be persisted intact", savedB)
        assertEquals(7, savedB!!.durationDays)
    }

    @Test
    fun reviewAndSave_mergeTrue_keepsLegacyValidationOnStaleDraftMedicine() = runTest {
        viewModel.updateDate("2026-12-20")

        val idxA = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idxA, "Napa")
        viewModel.updateMedicineTypeAt(idxA, MedicineType.TABLET)
        viewModel.updateStrengthAt(idxA, "500")
        viewModel.updateStrengthUnitAt(idxA, "mg")
        viewModel.toggleSlotAt(idxA, DoseSlot.MORNING)
        viewModel.updateScheduleDoseAmountAt(idxA, DoseSlot.MORNING, "1")
        viewModel.updateSlotFoodRuleAt(idxA, DoseSlot.MORNING, FoodRule.AFTER)
        viewModel.updateDurationDaysAt(idxA, "5")

        // Corrupt only _draftMedicine.durationDays (list entry A remains valid)
        viewModel.updateDurationDays("")

        var saved = false
        viewModel.reviewAndSave(
            onSuccess = { saved = true } // default mergeDraftMedicineState = true
        ).join()

        assertFalse("Legacy mergeDraftMedicineState = true should still validate _draftMedicine", saved)
        assertEquals("অনুগ্রহ করে ওষুধ সেবনের মেয়াদ (কত দিন) লিখুন", viewModel.saveError.value)
    }

    @Test
    fun reviewAndSave_strengthUnitTypeMismatch_blocksSaveForBothMergeModes() = runTest {
        for (merge in listOf(true, false)) {
            viewModel.updateDate("2026-12-20")
            val idx = viewModel.addEmptyDraftMedicine()
            viewModel.updateMedicineNameAt(idx, "Napa")
            viewModel.updateMedicineTypeAt(idx, MedicineType.TABLET)
            viewModel.updateStrengthAt(idx, "500")
            viewModel.updateStrengthUnitAt(idx, "ml") // invalid unit for TABLET
            viewModel.toggleSlotAt(idx, DoseSlot.MORNING)
            viewModel.updateScheduleDoseAmountAt(idx, DoseSlot.MORNING, "1")
            viewModel.updateSlotFoodRuleAt(idx, DoseSlot.MORNING, FoodRule.AFTER)
            viewModel.updateDurationDaysAt(idx, "5")

            var saved = false
            viewModel.reviewAndSave(
                onSuccess = { saved = true },
                mergeDraftMedicineState = merge
            ).join()

            assertFalse("mismatched strength unit must block save (merge=$merge)", saved)
            assertEquals(
                "ওষুধের ধরন অনুযায়ী সঠিক মাত্রার একক নির্বাচন করুন",
                viewModel.saveError.value
            )
            assertTrue(prescriptionRepository.allPrescriptionsWithMedicines.first().isEmpty())
            viewModel.removeDraftMedicineAt(idx)
        }
    }
}
