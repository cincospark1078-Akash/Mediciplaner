package com.mediciplanner.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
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
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.dao.PrescriptionDao
import com.mediciplanner.app.data.local.dao.ReminderDao
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.preferences.ThemePreferences
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.ui.screens.home.HomeEmptyState
import com.mediciplanner.app.ui.screens.home.HomeViewModel
import com.mediciplanner.app.ui.screens.home.formatBengaliDate
import com.mediciplanner.app.ui.screens.prescription.AddPrescriptionListScreen
import com.mediciplanner.app.ui.screens.prescription.PrescriptionCardItem
import com.mediciplanner.app.ui.screens.prescription.PrescriptionCarouselViewModel
import com.mediciplanner.app.ui.screens.track.TrackViewModel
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
class PrescriptionDateIsoStorageTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: MediciDatabase
    private lateinit var prescriptionDao: PrescriptionDao
    private lateinit var reminderDao: ReminderDao
    private lateinit var prescriptionRepository: PrescriptionRepository
    private lateinit var reminderRepository: ReminderRepository
    private lateinit var themePreferences: ThemePreferences
    private var carouselViewModel: PrescriptionCarouselViewModel? = null
    private var homeViewModel: HomeViewModel? = null
    private var trackViewModel: TrackViewModel? = null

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
        themePreferences = ThemePreferences(context)
    }

    @After
    fun tearDown() {
        carouselViewModel?.viewModelScope?.cancel()
        homeViewModel?.viewModelScope?.cancel()
        trackViewModel?.viewModelScope?.cancel()
        Dispatchers.resetMain()
        database.close()
    }

    @Test
    fun manualPrescriptionPickedViaDialogStoresIsoDateInDbAndDisplaysBengaliDate() = runTest {
        val vm = PrescriptionCarouselViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository
        ).also { carouselViewModel = it }
        var dismissed = false

        composeTestRule.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = vm,
                    onDismiss = { dismissed = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Open ManualPrescriptionDetailsDialog and pick date via DatePickerDialog
        composeTestRule.onNodeWithTag("create_manually_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("prescription_date_click_overlay").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("prescription_date_picker_confirm").performClick()
        composeTestRule.waitForIdle()

        val expectedTodayIso = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val expectedTodayBn = formatBengaliDate(LocalDate.now())
        assertEquals(expectedTodayIso, vm.draftPrescription.value.date)
        composeTestRule.onNodeWithTag("prescription_date_input")
            .assertIsDisplayed()
            .assertTextEquals("প্রেসক্রিপশনের তারিখ *", expectedTodayBn)

        composeTestRule.onNodeWithTag("manual_details_continue_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("add_prescription_add_medicine_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_name_input").performScrollTo().performTextInput("নাপা")
        composeTestRule.onNodeWithTag("medicine_form_0_type_dropdown").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_type_option_tablet").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_chip_morning").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("medicine_form_0_dose_amount_morning").performScrollTo().performTextInput("1")
        composeTestRule.onNodeWithTag("medicine_form_0_food_rule_dropdown_morning").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_food_rule_option_morning_after").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_duration_input").performScrollTo().performTextInput("5")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("add_prescription_save_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            dismissed || vm.saveError.value != null || vm.errorMessage.value != null
        }

        assertTrue("Manual save should succeed. Error: ${vm.saveError.value}", dismissed)
        val saved = prescriptionDao.getAllPrescriptionsWithMedicines().first().single()
        assertEquals(expectedTodayIso, saved.prescription.date)
        assertTrue(Regex("""^\d{4}-\d{2}-\d{2}$""").matches(saved.prescription.date))
    }

    @Test
    fun homeViewModelTreatsFuturePrescriptionAsNotActiveToday_forBothIsoAndBengaliDates() = runTest {
        val futureDate = LocalDate.now().plusDays(2)
        val futureIso = futureDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val futureBengali = formatBengaliDate(futureDate)

        // 1. Prescription saved with ISO future date
        prescriptionRepository.saveFullPrescription(
            PrescriptionEntity(
                id = "pres-future-iso",
                parentId = "pres-future-iso",
                versionNumber = 1,
                isLatest = true,
                date = futureIso,
                createdAt = "${LocalDate.now()}T08:00:00"
            ),
            listOf(
                MedicineEntity(
                    id = "med-future-iso",
                    prescriptionId = "pres-future-iso",
                    name = "FutureIsoMed",
                    type = MedicineType.TABLET,
                    durationDays = 5,
                    foodRule = FoodRule.AFTER,
                    createdAt = "${LocalDate.now()}T08:00:00"
                )
            ),
            listOf(
                DoseScheduleEntity(
                    id = "sched-future-iso",
                    medicineId = "med-future-iso",
                    slot = DoseSlot.MORNING,
                    time = "08:00",
                    doseAmount = 1.0,
                    doseUnit = "টি",
                    foodRule = FoodRule.AFTER
                )
            )
        )

        // 2. Legacy prescription saved with Bengali future date
        prescriptionRepository.saveFullPrescription(
            PrescriptionEntity(
                id = "pres-future-bn",
                parentId = "pres-future-bn",
                versionNumber = 1,
                isLatest = true,
                date = futureBengali,
                createdAt = "${LocalDate.now()}T08:00:00"
            ),
            listOf(
                MedicineEntity(
                    id = "med-future-bn",
                    prescriptionId = "pres-future-bn",
                    name = "FutureBnMed",
                    type = MedicineType.TABLET,
                    durationDays = 5,
                    foodRule = FoodRule.AFTER,
                    createdAt = "${LocalDate.now()}T08:00:00"
                )
            ),
            listOf(
                DoseScheduleEntity(
                    id = "sched-future-bn",
                    medicineId = "med-future-bn",
                    slot = DoseSlot.MORNING,
                    time = "08:00",
                    doseAmount = 1.0,
                    doseUnit = "টি",
                    foodRule = FoodRule.AFTER
                )
            )
        )

        val vm = HomeViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            themePreferences = themePreferences
        ).also { homeViewModel = it }

        val state = vm.uiState.first { it.hasPrescriptions }
        assertTrue(
            "Future-dated prescriptions must not be active today",
            state.todayMedicinesGrouped.isEmpty()
        )
        assertEquals(HomeEmptyState.NO_DOSES_TODAY, state.emptyState)
    }

    @Test
    fun trackViewModelRespectsDurationAndIntervalForManuallyCreatedPrescription() = runTest {
        val today = LocalDate.now()
        val startDate = today.minusDays(2) // Active days for duration=3, interval=2: startDate (d-2), today (d+0)

        // Save using a Bengali date string through CarouselViewModel so safeguard normalizes it to ISO too
        val cVm = PrescriptionCarouselViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository
        ).also { carouselViewModel = it }

        cVm.updateDate(formatBengaliDate(startDate))
        val idx = cVm.addEmptyDraftMedicine()
        cVm.updateMedicineNameAt(idx, "IntervalMed")
        cVm.updateMedicineTypeAt(idx, MedicineType.TABLET)
        cVm.toggleSlotAt(idx, DoseSlot.MORNING)
        cVm.updateScheduleDoseAmountAt(idx, DoseSlot.MORNING, "1")
        cVm.updateScheduleDoseUnitAt(idx, DoseSlot.MORNING, "টি")
        cVm.updateSlotFoodRuleAt(idx, DoseSlot.MORNING, FoodRule.AFTER)
        cVm.updateIntervalDaysAt(idx, 2)
        cVm.updateDurationDaysAt(idx, "3")

        var saved = false
        cVm.reviewAndSave(onSuccess = { saved = true }).join()
        assertTrue("Save should succeed. Error: ${cVm.saveError.value}", saved)

        val persistedPres = prescriptionDao.getAllPrescriptionsWithMedicines().first().single().prescription
        assertEquals(startDate.format(DateTimeFormatter.ISO_LOCAL_DATE), persistedPres.date)

        val tVm = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository
        ).also { trackViewModel = it }

        // Before startDate -> inactive
        tVm.selectDate(today.minusDays(3))
        val beforeState = tVm.uiState.first { it.selectedDate == today.minusDays(3) }
        assertEquals(0, beforeState.totalDosesForDate)

        // startDate (day 0) -> active
        tVm.selectDate(startDate)
        val day0State = tVm.uiState.first { it.selectedDate == startDate }
        assertEquals(1, day0State.totalDosesForDate)

        // startDate + 1 (off-interval day) -> inactive
        tVm.selectDate(today.minusDays(1))
        val offIntervalState = tVm.uiState.first { it.selectedDate == today.minusDays(1) }
        assertEquals(0, offIntervalState.totalDosesForDate)

        // today (startDate + 2, on interval and within duration=3) -> active
        tVm.selectDate(today)
        val todayState = tVm.uiState.first { it.selectedDate == today }
        assertEquals(1, todayState.totalDosesForDate)

        // startDate + 4 (after duration=3 ended) -> inactive
        tVm.selectDate(startDate.plusDays(4))
        val expiredState = tVm.uiState.first { it.selectedDate == startDate.plusDays(4) }
        assertEquals(0, expiredState.totalDosesForDate)
    }

    @Test
    fun prescriptionListCardStillDisplaysBengaliFormattedDateWhenStoredAsIso() = runTest {
        prescriptionRepository.saveFullPrescription(
            PrescriptionEntity(
                id = "pres-list-iso",
                parentId = "pres-list-iso",
                versionNumber = 1,
                isLatest = true,
                date = "2026-12-11",
                doctorName = "ডা. আনিস",
                createdAt = "2026-12-11T09:00:00"
            ),
            listOf(
                MedicineEntity(
                    id = "med-list-iso",
                    prescriptionId = "pres-list-iso",
                    name = "নাপা",
                    type = MedicineType.TABLET,
                    durationDays = 5,
                    foodRule = FoodRule.AFTER,
                    createdAt = "2026-12-11T09:00:00"
                )
            ),
            listOf(
                DoseScheduleEntity(
                    id = "sched-list-iso",
                    medicineId = "med-list-iso",
                    slot = DoseSlot.MORNING,
                    time = "08:00",
                    doseAmount = 1.0,
                    doseUnit = "টি",
                    foodRule = FoodRule.AFTER
                )
            )
        )

        val item = prescriptionDao.getAllPrescriptionsWithMedicines().first().single()
        composeTestRule.setContent {
            MediciTheme {
                PrescriptionCardItem(item = item, onClick = {})
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("prescription_item_date_pres-list-iso", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("১১ ডিসেম্বর, ২০২৬")
    }
}
