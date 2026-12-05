package com.mediciplanner.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.dao.PrescriptionDao
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.ui.screens.prescription.PrescriptionCarouselViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PrescriptionSaveCrashSafetyTest {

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
        viewModel = PrescriptionCarouselViewModel(prescriptionRepository = prescriptionRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        database.close()
    }

    @Test
    fun saveFullPrescription_withEmptyMedicines_throwsIllegalArgumentDirectlyOnRepository() = runTest {
        val prescription = PrescriptionEntity(
            id = "pres-empty-test",
            date = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE),
            createdAt = "2026-12-04T10:00:00"
        )

        try {
            prescriptionRepository.saveFullPrescription(
                prescription = prescription,
                medicines = emptyList(),
                schedules = emptyList()
            )
            fail("Expected IllegalArgumentException for empty medicines list")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message?.contains("at least 1 Medicine") == true)
        }
    }

    @Test
    fun reviewAndSave_whenRepositoryThrowsIllegalArgumentException_setsBengaliGenericErrorInsteadOfEnglish() = runTest {
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        viewModel.updateDate(today)

        val medIdx = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(medIdx, "নাপা")
        viewModel.updateMedicineTypeAt(medIdx, MedicineType.TABLET)
        viewModel.toggleSlotAt(medIdx, DoseSlot.MORNING)
        viewModel.updateScheduleDoseAmountAt(medIdx, DoseSlot.MORNING, "1")
        viewModel.updateSlotFoodRuleAt(medIdx, DoseSlot.MORNING, FoodRule.AFTER)
        viewModel.updateDurationDaysAt(medIdx, "7")
        // TABLET + "mL" passes ViewModel's non-blank validation and triggers UnitValidator IllegalArgumentException inside saveFullPrescription
        viewModel.updateScheduleDoseUnitAt(medIdx, DoseSlot.MORNING, "mL")

        var successCalled = false
        viewModel.reviewAndSave(onSuccess = { successCalled = true }).join()

        assertFalse(successCalled)
        assertFalse(viewModel.isSaving.value)
        val errorMsg = viewModel.errorMessage.value
        val saveErr = viewModel.saveError.value
        assertNotNull(errorMsg)
        assertEquals("ডাটাবেজ সংরক্ষণে ত্রুটি হয়েছে", errorMsg)
        assertEquals(errorMsg, saveErr)
        assertFalse(errorMsg!!.contains("Invalid", ignoreCase = true))
        assertFalse(errorMsg.contains("Medicine", ignoreCase = true))
        assertFalse(errorMsg.contains("Prescription", ignoreCase = true))
    }

    @Test
    fun reviewAndSave_withEmptyMedicinesList_stopsAtViewModelValidationWithBengaliMessage() = runTest {
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        viewModel.updateDate(today)

        var successCalled = false
        viewModel.reviewAndSave(onSuccess = { successCalled = true }).join()

        assertFalse(successCalled)
        assertFalse(viewModel.isSaving.value)
        val errorMsg = viewModel.errorMessage.value
        assertNotNull(errorMsg)
        assertEquals("কমপক্ষে একটি ওষুধ যোগ করা আবশ্যক", errorMsg)
        assertEquals(errorMsg, viewModel.saveError.value)
        assertFalse(errorMsg!!.any { it in 'A'..'Z' || it in 'a'..'z' })
    }
}
