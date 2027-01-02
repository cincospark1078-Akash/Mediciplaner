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
import org.robolectric.shadows.ShadowLog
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
        ShadowLog.clear()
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
    fun reviewAndSave_whenRepositoryThrowsUnitValidationIllegalArgument_logsAndShowsTranslatedBengaliAndPreservesDraft() = runTest {
        // The ViewModel now normalizes dose units itself, so an invalid unit can no longer be entered
        // through its API. Simulate the repository-level UnitValidator failure with a fake DAO instead.
        val fakeDao = object : com.mediciplanner.app.data.local.dao.PrescriptionDao by prescriptionDao {
            override suspend fun insertFullPrescription(
                prescription: PrescriptionEntity,
                medicines: List<com.mediciplanner.app.data.local.entity.MedicineEntity>,
                schedules: List<com.mediciplanner.app.data.local.entity.DoseScheduleEntity>
            ) {
                com.mediciplanner.app.data.util.UnitValidator.validateUnits(MedicineType.TABLET, null, "mL")
            }
        }
        val vmWithFakeRepo = PrescriptionCarouselViewModel(
            prescriptionRepository = PrescriptionRepository(fakeDao)
        )
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        vmWithFakeRepo.updateDate(today)
        vmWithFakeRepo.updateDoctorName("ডা. রহিম")

        val medIdx = vmWithFakeRepo.addEmptyDraftMedicine()
        vmWithFakeRepo.updateMedicineNameAt(medIdx, "নাপা")
        vmWithFakeRepo.updateMedicineTypeAt(medIdx, MedicineType.TABLET)
        vmWithFakeRepo.toggleSlotAt(medIdx, DoseSlot.MORNING)
        vmWithFakeRepo.updateScheduleDoseAmountAt(medIdx, DoseSlot.MORNING, "1")
        vmWithFakeRepo.updateSlotFoodRuleAt(medIdx, DoseSlot.MORNING, FoodRule.AFTER)
        vmWithFakeRepo.updateDurationDaysAt(medIdx, "7")
        vmWithFakeRepo.updateScheduleDoseUnitAt(medIdx, DoseSlot.MORNING, "pcs")

        ShadowLog.clear()
        var successCalled = false
        vmWithFakeRepo.reviewAndSave(onSuccess = { successCalled = true }).join()

        assertFalse(successCalled)
        assertFalse(vmWithFakeRepo.isSaving.value)
        val errorMsg = vmWithFakeRepo.errorMessage.value
        val saveErr = vmWithFakeRepo.saveError.value
        assertNotNull(errorMsg)
        assertEquals(errorMsg, saveErr)
        assertTrue(errorMsg!!.contains("ডোজের একক 'mL'"))
        assertTrue(errorMsg.contains("ট্যাবলেট"))
        assertFalse(errorMsg.contains("ডাটাবেজ সংরক্ষণে ত্রুটি হয়েছে"))
        assertFalse(errorMsg.contains("Invalid", ignoreCase = true))
        assertFalse(errorMsg.contains("Medicine", ignoreCase = true))
        assertFalse(errorMsg.contains("Prescription", ignoreCase = true))

        // Verify Logcat printed the original exception message and stack trace
        val logs = ShadowLog.getLogsForTag("PrescriptionCarouselVM")
        assertTrue(
            "Expected Log.e with static message and IllegalArgumentException throwable",
            logs.any {
                it.msg == "IllegalArgumentException while saving prescription" &&
                    it.throwable is IllegalArgumentException &&
                    it.throwable?.message?.contains("Invalid dose unit 'mL'") == true
            }
        )

        // Verify draft state remains completely intact
        assertEquals(today, vmWithFakeRepo.draftPrescription.value.date)
        assertEquals("ডা. রহিম", vmWithFakeRepo.draftPrescription.value.doctorName)
        assertEquals(1, vmWithFakeRepo.draftPrescription.value.medicines.size)
        assertEquals("নাপা", vmWithFakeRepo.draftPrescription.value.medicines[0].name)
        assertEquals("1", vmWithFakeRepo.draftPrescription.value.medicines[0].schedules[0].doseAmount)
    }

    @Test
    fun reviewAndSave_whenRepositoryThrowsRequireEmptySchedule_logsAndShowsMedicineSpecificBengaliMessageAndPreservesDraft() = runTest {
        val fakeDao = object : com.mediciplanner.app.data.local.dao.PrescriptionDao by prescriptionDao {
            override suspend fun insertFullPrescription(
                prescription: PrescriptionEntity,
                medicines: List<com.mediciplanner.app.data.local.entity.MedicineEntity>,
                schedules: List<com.mediciplanner.app.data.local.entity.DoseScheduleEntity>
            ) {
                require(false) { "Medicine 'সেকলো' must have at least 1 DoseSchedule to be saved." }
            }
        }
        val vmWithFakeRepo = PrescriptionCarouselViewModel(
            prescriptionRepository = PrescriptionRepository(fakeDao)
        )
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        vmWithFakeRepo.updateDate(today)
        val medIdx = vmWithFakeRepo.addEmptyDraftMedicine()
        vmWithFakeRepo.updateMedicineNameAt(medIdx, "সেকলো")
        vmWithFakeRepo.updateMedicineTypeAt(medIdx, MedicineType.CAPSULE)
        vmWithFakeRepo.toggleSlotAt(medIdx, DoseSlot.MORNING)
        vmWithFakeRepo.updateScheduleDoseAmountAt(medIdx, DoseSlot.MORNING, "1")
        vmWithFakeRepo.updateScheduleDoseUnitAt(medIdx, DoseSlot.MORNING, "pcs")
        vmWithFakeRepo.updateSlotFoodRuleAt(medIdx, DoseSlot.MORNING, FoodRule.BEFORE)
        vmWithFakeRepo.updateDurationDaysAt(medIdx, "14")

        ShadowLog.clear()
        var successCalled = false
        vmWithFakeRepo.reviewAndSave(onSuccess = { successCalled = true }).join()

        assertFalse(successCalled)
        assertFalse(vmWithFakeRepo.isSaving.value)
        val errorMsg = vmWithFakeRepo.errorMessage.value
        assertNotNull(errorMsg)
        assertTrue(errorMsg!!.contains("সেকলো"))
        assertTrue(errorMsg.contains("সময়সূচি"))
        assertFalse(errorMsg.contains("ডাটাবেজ সংরক্ষণে ত্রুটি হয়েছে"))

        val logs = ShadowLog.getLogsForTag("PrescriptionCarouselVM")
        assertTrue(
            logs.any {
                it.msg == "IllegalArgumentException while saving prescription" &&
                    it.throwable is IllegalArgumentException &&
                    it.throwable?.message?.contains("must have at least 1 DoseSchedule") == true
            }
        )

        // Draft state intact
        assertEquals("সেকলো", vmWithFakeRepo.draftPrescription.value.medicines[0].name)
        assertEquals("14", vmWithFakeRepo.draftPrescription.value.medicines[0].durationDays)

        // Also verify empty-medicines require() translation
        val emptyMedMsg = vmWithFakeRepo.translateValidationIllegalArgument(
            IllegalArgumentException("A Prescription must have at least 1 Medicine to be saved.")
        )
        assertEquals("কমপক্ষে একটি ওষুধ যোগ করা আবশ্যক", emptyMedMsg)
    }

    @Test
    fun reviewAndSave_whenInternalNonValidationIllegalArgumentThrown_logsAndShowsGenericErrorAndPreservesDraft() = runTest {
        val fakeDao = object : com.mediciplanner.app.data.local.dao.PrescriptionDao by prescriptionDao {
            override suspend fun insertFullPrescription(
                prescription: PrescriptionEntity,
                medicines: List<com.mediciplanner.app.data.local.entity.MedicineEntity>,
                schedules: List<com.mediciplanner.app.data.local.entity.DoseScheduleEntity>
            ) {
                throw IllegalArgumentException("SQLite binding failure on internal column")
            }
        }
        val vmWithFakeRepo = PrescriptionCarouselViewModel(
            prescriptionRepository = PrescriptionRepository(fakeDao)
        )
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        vmWithFakeRepo.updateDate(today)
        val medIdx = vmWithFakeRepo.addEmptyDraftMedicine()
        vmWithFakeRepo.updateMedicineNameAt(medIdx, "প্যারাসিটামল")
        vmWithFakeRepo.updateMedicineTypeAt(medIdx, MedicineType.TABLET)
        vmWithFakeRepo.toggleSlotAt(medIdx, DoseSlot.MORNING)
        vmWithFakeRepo.updateScheduleDoseAmountAt(medIdx, DoseSlot.MORNING, "1")
        vmWithFakeRepo.updateScheduleDoseUnitAt(medIdx, DoseSlot.MORNING, "pcs")
        vmWithFakeRepo.updateSlotFoodRuleAt(medIdx, DoseSlot.MORNING, FoodRule.AFTER)
        vmWithFakeRepo.updateDurationDaysAt(medIdx, "5")

        ShadowLog.clear()
        vmWithFakeRepo.reviewAndSave(onSuccess = {}).join()

        assertFalse(vmWithFakeRepo.isSaving.value)
        assertEquals("ডাটাবেজ সংরক্ষণে ত্রুটি হয়েছে", vmWithFakeRepo.errorMessage.value)
        assertEquals("প্যারাসিটামল", vmWithFakeRepo.draftPrescription.value.medicines[0].name)
        val logs = ShadowLog.getLogsForTag("PrescriptionCarouselVM")
        assertTrue(
            logs.any {
                it.msg == "IllegalArgumentException while saving prescription" &&
                    it.throwable is IllegalArgumentException &&
                    it.throwable?.message?.contains("SQLite binding failure") == true
            }
        )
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
