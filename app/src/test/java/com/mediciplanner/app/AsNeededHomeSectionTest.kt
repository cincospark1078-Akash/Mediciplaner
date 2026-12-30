package com.mediciplanner.app

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.PatientEntity
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.preferences.ThemePreferences
import com.mediciplanner.app.data.repository.ActivePatientRepository
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.ui.screens.home.HomeEmptyState
import com.mediciplanner.app.ui.screens.home.HomeScreen
import com.mediciplanner.app.ui.screens.home.HomeViewModel
import com.mediciplanner.app.ui.screens.home.components.AsNeededMedicineCard
import com.mediciplanner.app.ui.screens.prescription.getMedicineTypeResId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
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
class AsNeededHomeSectionTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var app: MediciApplication
    private lateinit var inMemoryDb: MediciDatabase
    private lateinit var prescriptionRepository: PrescriptionRepository
    private lateinit var reminderRepository: ReminderRepository
    private lateinit var themePreferences: ThemePreferences
    private lateinit var activePatientRepository: ActivePatientRepository
    private val createdViewModels = mutableListOf<ViewModel>()
    private var hostedViewModelStoreOwner: ViewModelStoreOwner? = null

    @Before
    fun setUp() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        createdViewModels.clear()
        hostedViewModelStoreOwner = null
        context = ApplicationProvider.getApplicationContext()
        app = context.applicationContext as MediciApplication
        MediciDatabase.closeDatabase()
        context.getDatabasePath(MediciDatabase.DATABASE_NAME).delete()
        app.activePatientRepository.clearStoredActivePatient()

        inMemoryDb = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prescriptionRepository = PrescriptionRepository(inMemoryDb.prescriptionDao())
        reminderRepository = ReminderRepository(inMemoryDb.reminderDao())
        themePreferences = ThemePreferences(context)
        activePatientRepository = ActivePatientRepository(context, inMemoryDb.patientDao())
        activePatientRepository.clearStoredActivePatient()
    }

    @After
    fun tearDown() = runBlocking {
        composeTestRule.runOnIdle {
            hostedViewModelStoreOwner?.viewModelStore?.clear()
            hostedViewModelStoreOwner = null
        }
        createdViewModels.forEach { vm ->
            vm.viewModelScope.cancel()
            vm.viewModelScope.coroutineContext[Job]?.join()
        }
        createdViewModels.clear()
        activePatientRepository.clearStoredActivePatient()
        app.activePatientRepository.clearStoredActivePatient()
        inMemoryDb.close()
        MediciDatabase.closeDatabase()
        Dispatchers.resetMain()
    }

    private fun createHomeViewModel(): HomeViewModel {
        return HomeViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            themePreferences = themePreferences,
            activePatientRepository = activePatientRepository
        ).also { createdViewModels.add(it) }
    }

    private fun ComposeContentTestRule.hasTag(tag: String): Boolean {
        return onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun prnMedicineForActivePatient_appearsInAsNeededMedicines() = runBlocking {
        val patientId = inMemoryDb.patientDao().insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        activePatientRepository.setActivePatient(patientId)

        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val pres = PrescriptionEntity(
            id = "pres-prn-active",
            date = today,
            createdAt = "${today}T08:00:00",
            patientId = patientId
        )
        val prnMed = MedicineEntity(
            id = "med-prn-active",
            prescriptionId = pres.id,
            name = "নাপা এক্সট্রা",
            type = MedicineType.TABLET,
            strength = 500.0,
            strengthUnit = "mg",
            durationDays = null,
            foodRule = FoodRule.AFTER,
            createdAt = "${today}T08:00:00",
            isAsNeeded = true
        )
        prescriptionRepository.saveFullPrescription(pres, listOf(prnMed), emptyList())

        val vm = createHomeViewModel()
        val collector = launch { vm.uiState.collect {} }
        try {
            val state = vm.uiState.first { it.hasPrescriptions }
            assertEquals(listOf("med-prn-active"), state.asNeededMedicines.map { it.id })
        } finally {
            collector.cancel()
        }
    }

    @Test
    fun prnMedicineForOtherPatient_doesNotAppear() = runBlocking {
        val activeId = inMemoryDb.patientDao().insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val otherId = inMemoryDb.patientDao().insertPatient(
            PatientEntity(name = "রহিমা", relation = "মা", createdAt = 2000L)
        )
        activePatientRepository.setActivePatient(activeId)

        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val activePres = PrescriptionEntity(
            id = "pres-active-only",
            date = today,
            createdAt = "${today}T08:00:00",
            patientId = activeId
        )
        val activeMed = MedicineEntity(
            id = "med-active-reg",
            prescriptionId = activePres.id,
            name = "সেকলো",
            type = MedicineType.CAPSULE,
            durationDays = 7,
            foodRule = FoodRule.BEFORE,
            createdAt = "${today}T08:00:00",
            isAsNeeded = false
        )
        val activeSched = DoseScheduleEntity(
            id = "sched-active-reg",
            medicineId = activeMed.id,
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = 1.0,
            doseUnit = "টি",
            foodRule = FoodRule.BEFORE
        )
        prescriptionRepository.saveFullPrescription(activePres, listOf(activeMed), listOf(activeSched))

        val otherPres = PrescriptionEntity(
            id = "pres-other-prn",
            date = today,
            createdAt = "${today}T08:05:00",
            patientId = otherId
        )
        val otherPrn = MedicineEntity(
            id = "med-other-prn",
            prescriptionId = otherPres.id,
            name = "অ্যালজিট",
            type = MedicineType.TABLET,
            durationDays = null,
            foodRule = FoodRule.AFTER,
            createdAt = "${today}T08:05:00",
            isAsNeeded = true
        )
        prescriptionRepository.saveFullPrescription(otherPres, listOf(otherPrn), emptyList())

        val vm = createHomeViewModel()
        val collector = launch { vm.uiState.collect {} }
        try {
            val state = vm.uiState.first { it.hasPrescriptions && it.todayScheduleInfoList.isNotEmpty() }
            assertTrue(state.asNeededMedicines.isEmpty())
            assertFalse(state.asNeededMedicines.any { it.id == "med-other-prn" })
        } finally {
            collector.cancel()
        }
    }

    @Test
    fun prnMedicineDatedTomorrow_doesNotAppear() = runBlocking {
        val patientId = inMemoryDb.patientDao().insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        activePatientRepository.setActivePatient(patientId)

        val tomorrow = LocalDate.now().plusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE)
        val pres = PrescriptionEntity(
            id = "pres-prn-tomorrow",
            date = tomorrow,
            createdAt = "${tomorrow}T08:00:00",
            patientId = patientId
        )
        val tomorrowPrn = MedicineEntity(
            id = "med-prn-tomorrow",
            prescriptionId = pres.id,
            name = "নাপা",
            type = MedicineType.TABLET,
            durationDays = null,
            foodRule = FoodRule.AFTER,
            createdAt = "${tomorrow}T08:00:00",
            isAsNeeded = true
        )
        prescriptionRepository.saveFullPrescription(pres, listOf(tomorrowPrn), emptyList())

        val vm = createHomeViewModel()
        val collector = launch { vm.uiState.collect {} }
        try {
            val state = vm.uiState.first { it.hasPrescriptions }
            assertTrue(state.asNeededMedicines.isEmpty())
        } finally {
            collector.cancel()
        }
    }

    @Test
    fun prnMedicineAppearsEvenWhenIntervalDoesNotMatchToday() = runBlocking {
        val patientId = inMemoryDb.patientDao().insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        activePatientRepository.setActivePatient(patientId)

        val yesterday = LocalDate.now().minusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE)
        val pres = PrescriptionEntity(
            id = "pres-prn-interval",
            date = yesterday,
            createdAt = "${yesterday}T08:00:00",
            patientId = patientId
        )
        // daysBetween = 1, intervalDays = 3 -> 1 % 3 != 0, yet PRN must still appear
        val prnMed = MedicineEntity(
            id = "med-prn-interval",
            prescriptionId = pres.id,
            name = "অ্যান্টাসিড",
            type = MedicineType.SYRUP,
            durationDays = null,
            intervalDays = 3,
            foodRule = FoodRule.AFTER,
            createdAt = "${yesterday}T08:00:00",
            isAsNeeded = true
        )
        prescriptionRepository.saveFullPrescription(pres, listOf(prnMed), emptyList())

        val vm = createHomeViewModel()
        val collector = launch { vm.uiState.collect {} }
        try {
            val state = vm.uiState.first { it.hasPrescriptions }
            assertEquals(listOf("med-prn-interval"), state.asNeededMedicines.map { it.id })
        } finally {
            collector.cancel()
        }
    }

    @Test
    fun scheduledListRemainsUnchangedWhenPrnMedicineExists() = runBlocking {
        val patientId = inMemoryDb.patientDao().insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        activePatientRepository.setActivePatient(patientId)

        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val pres = PrescriptionEntity(
            id = "pres-mixed",
            date = today,
            createdAt = "${today}T08:00:00",
            patientId = patientId
        )
        val scheduledMed = MedicineEntity(
            id = "med-scheduled-1",
            prescriptionId = pres.id,
            name = "মেটফরমিন",
            type = MedicineType.TABLET,
            durationDays = 7,
            foodRule = FoodRule.AFTER,
            createdAt = "${today}T08:00:00",
            isAsNeeded = false
        )
        val prnMed = MedicineEntity(
            id = "med-prn-1",
            prescriptionId = pres.id,
            name = "নাপা এক্সট্রা",
            type = MedicineType.TABLET,
            durationDays = null,
            foodRule = FoodRule.AFTER,
            createdAt = "${today}T08:01:00",
            isAsNeeded = true
        )
        val sched = DoseScheduleEntity(
            id = "sched-1",
            medicineId = scheduledMed.id,
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = 1.0,
            doseUnit = "টি",
            foodRule = FoodRule.AFTER
        )
        prescriptionRepository.saveFullPrescription(pres, listOf(scheduledMed, prnMed), listOf(sched))

        val vm = createHomeViewModel()
        val collector = launch { vm.uiState.collect {} }
        try {
            val state = vm.uiState.first { it.hasPrescriptions && it.todayScheduleInfoList.isNotEmpty() }
            assertEquals(1, state.todayScheduleInfoList.size)
            assertEquals("med-scheduled-1", state.todayScheduleInfoList.single().medicine.id)
            assertEquals(listOf("med-scheduled-1"), state.todayMedicinesGrouped[DoseSlot.MORNING.name]?.map { it.id })
            assertEquals(1, state.progressScheduled)
            assertEquals(listOf("med-prn-1"), state.asNeededMedicines.map { it.id })
            assertEquals(HomeEmptyState.NONE, state.emptyState)
        } finally {
            collector.cancel()
        }
    }

    @Test
    fun homeScreen_rendersAsNeededSectionInNoDosesTodayStateOnlyOnce() {
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val prnMedId = "med-ui-prn-only"
        runBlocking {
            val patientId = app.database.patientDao().insertPatient(
                PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
            )
            app.activePatientRepository.setActivePatient(patientId)

            val pres = PrescriptionEntity(
                id = "pres-ui-prn-only",
                date = today,
                createdAt = "${today}T08:00:00",
                patientId = patientId
            )
            val prnMed = MedicineEntity(
                id = prnMedId,
                prescriptionId = pres.id,
                name = "নাপা র‍্যাপিড",
                type = MedicineType.TABLET,
                strength = 500.0,
                strengthUnit = "mg",
                durationDays = null,
                foodRule = FoodRule.AFTER,
                createdAt = "${today}T08:00:00",
                isAsNeeded = true
            )
            app.prescriptionRepository.saveFullPrescription(pres, listOf(prnMed), emptyList())
        }

        composeTestRule.setContent {
            hostedViewModelStoreOwner = LocalViewModelStoreOwner.current
            MediciTheme {
                HomeScreen(onNavigateToThemePicker = {})
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 20_000) {
            composeTestRule.hasTag("empty_state_b_card") &&
                composeTestRule.hasTag("as_needed_card_$prnMedId")
        }

        composeTestRule.onNodeWithTag("empty_state_b_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("home_as_needed_section").assertCountEquals(1)
        composeTestRule.onNodeWithTag("home_as_needed_section_header")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals(context.getString(R.string.home_as_needed_section_header))
        composeTestRule.onNodeWithTag("as_needed_card_$prnMedId")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("as_needed_card_name_$prnMedId", useUnmergedTree = true)
            .assertTextEquals("নাপা র‍্যাপিড")
        composeTestRule.onNodeWithTag("as_needed_card_strength_$prnMedId", useUnmergedTree = true)
            .assertTextEquals("৫০০ mg")
        composeTestRule.onNodeWithTag("as_needed_card_type_$prnMedId", useUnmergedTree = true)
            .assertTextEquals(context.getString(getMedicineTypeResId(MedicineType.TABLET)))
    }

    @Test
    fun asNeededMedicineCard_hasNoClickActionAndNoEditDeleteMenu() {
        val prnMed = MedicineEntity(
            id = "med-prn-noclick",
            prescriptionId = "pres-noclick",
            name = "অ্যালজিট",
            type = MedicineType.TABLET,
            strength = 50.0,
            strengthUnit = "mg",
            durationDays = null,
            foodRule = FoodRule.AFTER,
            createdAt = "2026-12-17T08:00:00",
            isAsNeeded = true
        )

        composeTestRule.setContent {
            MediciTheme {
                AsNeededMedicineCard(medicine = prnMed)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("as_needed_card_${prnMed.id}")
            .assertIsDisplayed()
            .assertHasNoClickAction()
            .performClick()

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_more_button_${prnMed.id}").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_dropdown_menu_${prnMed.id}").assertDoesNotExist()
        composeTestRule.onNodeWithTag("menu_edit_medicine_${prnMed.id}").assertDoesNotExist()
        composeTestRule.onNodeWithTag("menu_delete_medicine_${prnMed.id}").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_card_take_button_${prnMed.id}").assertDoesNotExist()
        composeTestRule.onNodeWithText(context.getString(R.string.medicine_menu_edit)).assertDoesNotExist()
        composeTestRule.onNodeWithText(context.getString(R.string.medicine_menu_delete)).assertDoesNotExist()
        composeTestRule.onNodeWithText(context.getString(R.string.action_mark_taken)).assertDoesNotExist()
    }

    @Test
    fun prnMedicine89DaysAgo_appearsInAsNeededMedicines() = runBlocking {
        val patientId = inMemoryDb.patientDao().insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        activePatientRepository.setActivePatient(patientId)

        val date89DaysAgo = LocalDate.now().minusDays(89).format(DateTimeFormatter.ISO_LOCAL_DATE)
        val pres = PrescriptionEntity(
            id = "pres-prn-89",
            date = date89DaysAgo,
            createdAt = "${date89DaysAgo}T08:00:00",
            patientId = patientId
        )
        val prnMed = MedicineEntity(
            id = "med-prn-89",
            prescriptionId = pres.id,
            name = "নাপা এক্সট্রা",
            type = MedicineType.TABLET,
            durationDays = null,
            foodRule = FoodRule.AFTER,
            createdAt = "${date89DaysAgo}T08:00:00",
            isAsNeeded = true
        )
        prescriptionRepository.saveFullPrescription(pres, listOf(prnMed), emptyList())

        val vm = createHomeViewModel()
        val collector = launch { vm.uiState.collect {} }
        try {
            val state = vm.uiState.first { it.hasPrescriptions }
            assertEquals(listOf("med-prn-89"), state.asNeededMedicines.map { it.id })
        } finally {
            collector.cancel()
        }
    }

    @Test
    fun prnMedicine90DaysAgo_appearsInAsNeededMedicinesBoundaryInclusive() = runBlocking {
        val patientId = inMemoryDb.patientDao().insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        activePatientRepository.setActivePatient(patientId)

        val date90DaysAgo = LocalDate.now().minusDays(90).format(DateTimeFormatter.ISO_LOCAL_DATE)
        val pres = PrescriptionEntity(
            id = "pres-prn-90",
            date = date90DaysAgo,
            createdAt = "${date90DaysAgo}T08:00:00",
            patientId = patientId
        )
        val prnMed = MedicineEntity(
            id = "med-prn-90",
            prescriptionId = pres.id,
            name = "অ্যালজিট",
            type = MedicineType.TABLET,
            durationDays = null,
            foodRule = FoodRule.AFTER,
            createdAt = "${date90DaysAgo}T08:00:00",
            isAsNeeded = true
        )
        prescriptionRepository.saveFullPrescription(pres, listOf(prnMed), emptyList())

        val vm = createHomeViewModel()
        val collector = launch { vm.uiState.collect {} }
        try {
            val state = vm.uiState.first { it.hasPrescriptions }
            assertEquals(listOf("med-prn-90"), state.asNeededMedicines.map { it.id })
        } finally {
            collector.cancel()
        }
    }

    @Test
    fun prnMedicine91DaysAgo_hiddenFromHomeButRemainsInPrescriptionRepository() = runBlocking {
        val patientId = inMemoryDb.patientDao().insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        activePatientRepository.setActivePatient(patientId)

        val date91DaysAgo = LocalDate.now().minusDays(91).format(DateTimeFormatter.ISO_LOCAL_DATE)
        val pres = PrescriptionEntity(
            id = "pres-prn-91",
            date = date91DaysAgo,
            createdAt = "${date91DaysAgo}T08:00:00",
            patientId = patientId
        )
        val prnMed = MedicineEntity(
            id = "med-prn-91",
            prescriptionId = pres.id,
            name = "অ্যান্টাসিড",
            type = MedicineType.SYRUP,
            durationDays = null,
            foodRule = FoodRule.AFTER,
            createdAt = "${date91DaysAgo}T08:00:00",
            isAsNeeded = true
        )
        prescriptionRepository.saveFullPrescription(pres, listOf(prnMed), emptyList())

        val vm = createHomeViewModel()
        val collector = launch { vm.uiState.collect {} }
        try {
            val state = vm.uiState.first { it.hasPrescriptions }
            assertTrue(state.asNeededMedicines.isEmpty())
            assertFalse(state.asNeededMedicines.any { it.id == "med-prn-91" })
        } finally {
            collector.cancel()
        }

        val repoPrescriptions = prescriptionRepository.allPrescriptionsWithMedicines.first()
        assertTrue(
            repoPrescriptions.any { pwm ->
                pwm.prescription.id == "pres-prn-91" &&
                    pwm.medicines.any { it.medicine.id == "med-prn-91" && it.medicine.isAsNeeded }
            }
        )
        val storedMed = prescriptionRepository.getPrescriptionWithMedicinesById("pres-prn-91")
            ?.medicines?.firstOrNull { it.medicine.id == "med-prn-91" }
        assertTrue(storedMed != null && storedMed.medicine.isAsNeeded)
    }
}
