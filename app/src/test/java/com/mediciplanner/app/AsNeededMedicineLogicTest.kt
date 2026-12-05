package com.mediciplanner.app

import android.app.AlarmManager
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.dao.PrescriptionDao
import com.mediciplanner.app.data.local.dao.ReminderDao
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.preferences.ThemePreferences
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.notification.ReminderScheduler
import com.mediciplanner.app.ui.screens.home.HomeViewModel
import com.mediciplanner.app.ui.screens.prescription.PrescriptionCarouselViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AsNeededMedicineLogicTest {

    private lateinit var context: Context
    private lateinit var database: MediciDatabase
    private lateinit var prescriptionDao: PrescriptionDao
    private lateinit var reminderDao: ReminderDao
    private lateinit var prescriptionRepository: PrescriptionRepository
    private lateinit var reminderRepository: ReminderRepository
    private lateinit var reminderScheduler: ReminderScheduler
    private lateinit var shadowAlarmManager: ShadowAlarmManager
    private lateinit var viewModel: PrescriptionCarouselViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prescriptionDao = database.prescriptionDao()
        reminderDao = database.reminderDao()
        prescriptionRepository = PrescriptionRepository(prescriptionDao)
        reminderRepository = ReminderRepository(reminderDao)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        shadowAlarmManager = Shadows.shadowOf(alarmManager)
        reminderScheduler = ReminderScheduler(context)
        viewModel = PrescriptionCarouselViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            reminderScheduler = reminderScheduler
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        database.close()
    }

    @Test
    fun savingPrescriptionWithAsNeededAndRegularMedicine_succeeds() = runTest {
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        viewModel.updateDate(today)
        viewModel.updateDoctorName("ডা. করিম")

        // Index 0: as-needed medicine without schedules, duration, or stock
        val idx0 = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx0, "নাপা এক্সট্রা")
        viewModel.updateMedicineTypeAt(idx0, MedicineType.TABLET)
        viewModel.updateStrengthAt(idx0, "500")
        viewModel.updateStrengthUnitAt(idx0, "mg")
        viewModel.updateMedicineNoteAt(idx0, "জ্বর হলে")
        viewModel.updateMedicineAsNeededAt(idx0, true)

        // Index 1: regular medicine with schedule and duration
        val idx1 = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx1, "সেকলো")
        viewModel.updateMedicineTypeAt(idx1, MedicineType.CAPSULE)
        viewModel.updateStrengthAt(idx1, "20")
        viewModel.updateStrengthUnitAt(idx1, "mg")
        viewModel.toggleSlotAt(idx1, DoseSlot.MORNING)
        viewModel.updateScheduleDoseAmountAt(idx1, DoseSlot.MORNING, "1")
        viewModel.updateScheduleDoseUnitAt(idx1, DoseSlot.MORNING, "pcs")
        viewModel.updateSlotFoodRuleAt(idx1, DoseSlot.MORNING, FoodRule.AFTER)
        viewModel.updateDurationDaysAt(idx1, "7")
        viewModel.updateStockCountAt(idx1, 14)

        var saved = false
        viewModel.reviewAndSave(onSuccess = { saved = true }).join()

        assertTrue(saved)
        assertNull(viewModel.saveError.value)

        val allPrescriptions = prescriptionRepository.allPrescriptionsWithMedicines.first()
        assertEquals(1, allPrescriptions.size)
        val meds = allPrescriptions.first().medicines
        assertEquals(2, meds.size)

        val asNeededMed = meds.first { it.medicine.name == "নাপা এক্সট্রা" }.medicine
        assertTrue(asNeededMed.isAsNeeded)
        assertNull(asNeededMed.durationDays)
        assertEquals(1, asNeededMed.intervalDays)
        assertEquals(0, asNeededMed.stockCount)
        assertEquals(0, asNeededMed.initialStock)
        assertEquals("জ্বর হলে", asNeededMed.note)

        val regularMed = meds.first { it.medicine.name == "সেকলো" }.medicine
        assertFalse(regularMed.isAsNeeded)
        assertEquals(7, regularMed.durationDays)
        assertEquals(14, regularMed.stockCount)
    }

    @Test
    fun asNeededMedicine_createsNoDoseScheduleNoReminderAndSchedulesNoAlarm() = runTest {
        val futureDate = LocalDate.now().plusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE)
        viewModel.updateDate(futureDate)

        val idx0 = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx0, "অ্যালজিট")
        viewModel.updateMedicineTypeAt(idx0, MedicineType.TABLET)
        viewModel.updateMedicineAsNeededAt(idx0, true)

        var saved = false
        viewModel.reviewAndSave(onSuccess = { saved = true }).join()
        assertTrue(saved)

        val savedMed = prescriptionRepository.allPrescriptionsWithMedicines.first()
            .first().medicines.single().medicine
        assertTrue(savedMed.isAsNeeded)
        assertTrue(prescriptionDao.getDoseSchedulesByMedicineId(savedMed.id).isEmpty())
        assertTrue(reminderDao.getAllReminders().first().isEmpty())
        assertTrue(shadowAlarmManager.scheduledAlarms.isEmpty())
    }

    @Test
    fun regularMedicineWithoutSchedules_stillFailsValidation() = runTest {
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        viewModel.updateDate(today)

        val idx0 = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx0, "নিয়মিত ওষুধ")
        viewModel.updateMedicineTypeAt(idx0, MedicineType.TABLET)
        viewModel.updateDurationDaysAt(idx0, "5")
        // isAsNeeded stays false and schedules stay empty

        var saved = false
        viewModel.reviewAndSave(onSuccess = { saved = true }).join()

        assertFalse(saved)
        assertNotNull(viewModel.saveError.value)
        assertTrue(prescriptionRepository.allPrescriptionsWithMedicines.first().isEmpty())

        // Also verify PrescriptionRepository.saveFullPrescription rejects regular medicine with 0 schedules
        val prescription = PrescriptionEntity(
            id = "pres-reg-fail",
            date = today,
            createdAt = "${today}T08:00:00"
        )
        val regularMed = MedicineEntity(
            id = "med-reg-fail",
            prescriptionId = prescription.id,
            name = "নাপা",
            type = MedicineType.TABLET,
            durationDays = 5,
            foodRule = FoodRule.AFTER,
            createdAt = "${today}T08:00:00",
            isAsNeeded = false
        )
        var threwIllegalArg = false
        try {
            prescriptionRepository.saveFullPrescription(prescription, listOf(regularMed), emptyList())
        } catch (_: IllegalArgumentException) {
            threwIllegalArg = true
        }
        assertTrue(threwIllegalArg)
    }

    @Test
    fun editingToNewVersion_preservesAsNeededAndLineageId() = runTest {
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        viewModel.updateDate(today)
        viewModel.updateDoctorName("ডা. প্রথম")

        val idx0 = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx0, "ওমিপ্রাজল")
        viewModel.updateMedicineTypeAt(idx0, MedicineType.CAPSULE)
        viewModel.updateStrengthAt(idx0, "20")
        viewModel.updateStrengthUnitAt(idx0, "mg")
        viewModel.updateMedicineAsNeededAt(idx0, true)

        var savedV1 = false
        viewModel.reviewAndSave(onSuccess = { savedV1 = true }).join()
        assertTrue(savedV1)

        val v1 = prescriptionRepository.allPrescriptionsWithMedicines.first().single()
        val v1Med = v1.medicines.single().medicine
        assertTrue(v1Med.isAsNeeded)

        viewModel.loadPrescriptionByIdForEditing(v1.prescription.id).join()
        assertTrue(viewModel.draftPrescription.value.medicines.single().isAsNeeded)

        viewModel.updateDoctorName("ডা. দ্বিতীয়")
        var savedV2 = false
        viewModel.reviewAndSave(onSuccess = { savedV2 = true }).join()
        assertTrue(savedV2)

        val latest = prescriptionRepository.getLatestPrescriptionWithMedicinesByParentId(v1.prescription.parentId)
        assertNotNull(latest)
        assertEquals(2, latest!!.prescription.versionNumber)
        assertEquals("ডা. দ্বিতীয়", latest.prescription.doctorName)

        val v2MedWithSched = latest.medicines.single()
        assertTrue(v2MedWithSched.medicine.isAsNeeded)
        assertNull(v2MedWithSched.medicine.durationDays)
        assertEquals(v1Med.lineageId, v2MedWithSched.medicine.lineageId)
        assertTrue(v2MedWithSched.doseSchedules.isEmpty())
    }

    @Test
    fun updateMedicineAsNeededAt_trueClearsScheduleDurationIntervalStock_andFalseDoesNotRestore() = runTest {
        val idx0 = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx0, "নাপা")
        viewModel.updateMedicineTypeAt(idx0, MedicineType.TABLET)
        viewModel.toggleSlotAt(idx0, DoseSlot.MORNING)
        viewModel.updateScheduleDoseAmountAt(idx0, DoseSlot.MORNING, "1")
        viewModel.updateScheduleDoseUnitAt(idx0, DoseSlot.MORNING, "pcs")
        viewModel.updateDurationDaysAt(idx0, "10")
        viewModel.updateIntervalDaysAt(idx0, 3)
        viewModel.updateStockCountAt(idx0, 12)

        assertEquals(1, viewModel.draftMedicine.value.schedules.size)
        assertEquals("10", viewModel.draftMedicine.value.durationDays)
        assertEquals(3, viewModel.draftMedicine.value.intervalDays)
        assertEquals(12, viewModel.draftMedicine.value.stockCount)

        viewModel.updateMedicineAsNeededAt(idx0, true)

        val afterTrue = viewModel.draftPrescription.value.medicines[idx0]
        assertTrue(afterTrue.isAsNeeded)
        assertTrue(afterTrue.schedules.isEmpty())
        assertEquals("", afterTrue.durationDays)
        assertEquals(1, afterTrue.intervalDays)
        assertEquals(0, afterTrue.stockCount)
        assertEquals(afterTrue, viewModel.draftMedicine.value)

        viewModel.updateMedicineAsNeededAt(idx0, false)

        val afterFalse = viewModel.draftPrescription.value.medicines[idx0]
        assertFalse(afterFalse.isAsNeeded)
        assertTrue(afterFalse.schedules.isEmpty())
        assertEquals("", afterFalse.durationDays)
        assertEquals(1, afterFalse.intervalDays)
        assertEquals(0, afterFalse.stockCount)
    }

    @Test
    fun prescriptionWithOnlyAsNeededMedicine_excludedFromHomeDosesButPresentInPrescriptionList() = runTest {
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        viewModel.updateDate(today)
        viewModel.updateDoctorName("ডা. আসিফ")

        val idx0 = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx0, "অ্যান্টাসিড")
        viewModel.updateMedicineTypeAt(idx0, MedicineType.SYRUP)
        viewModel.updateMedicineAsNeededAt(idx0, true)

        var saved = false
        viewModel.reviewAndSave(onSuccess = { saved = true }).join()
        assertTrue(saved)

        val themePreferences = ThemePreferences(context)
        val homeViewModel = HomeViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            themePreferences = themePreferences
        )

        val collector = launch { homeViewModel.uiState.collect {} }
        try {
            val homeState = homeViewModel.uiState.first { it.hasPrescriptions }
            assertTrue(homeState.todayScheduleInfoList.isEmpty())
            assertTrue(homeState.todayMedicinesGrouped.isEmpty())
            assertEquals(0, homeState.progressScheduled)
        } finally {
            collector.cancel()
        }

        val listQuery = prescriptionRepository.allPrescriptionsWithMedicines.first()
        assertEquals(1, listQuery.size)
        assertEquals("অ্যান্টাসিড", listQuery.first().medicines.single().medicine.name)
        assertTrue(listQuery.first().medicines.single().medicine.isAsNeeded)

        val patientScopedQuery = prescriptionRepository.prescriptionsWithMedicinesForPatient(null).first()
        assertEquals(1, patientScopedQuery.size)
    }
}
