package com.mediciplanner.app

import android.content.Context
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onChild
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.dao.PatientDao
import com.mediciplanner.app.data.local.dao.PrescriptionDao
import com.mediciplanner.app.data.local.dao.ReminderDao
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
import com.mediciplanner.app.ui.screens.track.TrackScreen
import com.mediciplanner.app.ui.screens.track.TrackViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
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
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class TrackFilterTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: MediciDatabase
    private lateinit var prescriptionDao: PrescriptionDao
    private lateinit var reminderDao: ReminderDao
    private lateinit var patientDao: PatientDao
    private lateinit var prescriptionRepository: PrescriptionRepository
    private lateinit var reminderRepository: ReminderRepository
    private lateinit var themePreferences: ThemePreferences
    private lateinit var activePatientRepository: ActivePatientRepository
    private lateinit var viewModel: TrackViewModel
    private var defaultPatientId: Long = 0L

    @Before
    fun setup() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        prescriptionDao = database.prescriptionDao()
        reminderDao = database.reminderDao()
        patientDao = database.patientDao()
        prescriptionRepository = PrescriptionRepository(prescriptionDao)
        reminderRepository = ReminderRepository(reminderDao)
        themePreferences = ThemePreferences(context)
        activePatientRepository = ActivePatientRepository(context, patientDao)
        activePatientRepository.clearStoredActivePatient()

        patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        defaultPatientId = patientDao.getAllPatients().first().minOf { it.id }

        viewModel = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            reminderScheduler = null,
            themePreferences = themePreferences,
            activePatientRepository = activePatientRepository
        )
    }

    @After
    fun tearDown() = runBlocking {
        viewModel.viewModelScope.coroutineContext[Job]?.cancelAndJoin()
        activePatientRepository.clearStoredActivePatient()
        Dispatchers.resetMain()
        database.close()
    }

    private suspend fun seedDose(
        medicineName: String,
        type: MedicineType,
        foodRule: FoodRule,
        slot: DoseSlot,
        time: String,
        foodRuleOverride: FoodRule? = null,
        scheduleId: String = UUID.randomUUID().toString()
    ): String {
        val todayIso = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val createdAtIso = "${todayIso}T08:00:00"
        val prescId = UUID.randomUUID().toString()
        val medId = UUID.randomUUID().toString()

        prescriptionDao.insertPrescription(
            PrescriptionEntity(
                id = prescId,
                date = todayIso,
                doctorName = "ডা. হাসান",
                createdAt = createdAtIso,
                patientId = defaultPatientId
            )
        )
        prescriptionDao.insertMedicine(
            MedicineEntity(
                id = medId,
                prescriptionId = prescId,
                name = medicineName,
                type = type,
                strength = 500.0,
                strengthUnit = "mg",
                durationDays = 7,
                foodRule = foodRule,
                createdAt = createdAtIso
            )
        )
        prescriptionDao.insertDoseSchedule(
            DoseScheduleEntity(
                id = scheduleId,
                medicineId = medId,
                slot = slot,
                time = time,
                doseAmount = 1.0,
                doseUnit = "টি",
                foodRuleOverride = foodRuleOverride,
                foodRule = foodRule
            )
        )
        return scheduleId
    }

    // (ক) MedicineType multi-select ও toggle-off
    @Test
    fun medicineTypeFilter_multiSelectAndToggleOff_filtersCorrectly() = runBlocking {
        seedDose(
            medicineName = "নাপা",
            type = MedicineType.TABLET,
            foodRule = FoodRule.AFTER,
            slot = DoseSlot.MORNING,
            time = "08:00"
        )
        seedDose(
            medicineName = "সেকলো",
            type = MedicineType.CAPSULE,
            foodRule = FoodRule.BEFORE,
            slot = DoseSlot.NOON,
            time = "13:00"
        )
        seedDose(
            medicineName = "তুলসী সিরাপ",
            type = MedicineType.SYRUP,
            foodRule = FoodRule.AFTER,
            slot = DoseSlot.NIGHT,
            time = "21:00"
        )

        val initial = withTimeout(5_000) {
            viewModel.uiState.first { !it.isLoading && it.trackedDoses.size == 3 }
        }
        assertEquals(3, initial.filteredGroupedHistory.values.flatten().size)

        viewModel.toggleTypeFilter(MedicineType.TABLET)
        val tabletOnly = withTimeout(5_000) {
            viewModel.uiState.first { it.selectedTypes == setOf(MedicineType.TABLET) }
        }
        assertEquals(listOf("নাপা"), tabletOnly.filteredGroupedHistory.values.flatten().map { it.medicine.name })

        viewModel.toggleTypeFilter(MedicineType.CAPSULE)
        val tabletAndCapsule = withTimeout(5_000) {
            viewModel.uiState.first { it.selectedTypes == setOf(MedicineType.TABLET, MedicineType.CAPSULE) }
        }
        assertEquals(
            setOf("নাপা", "সেকলো"),
            tabletAndCapsule.filteredGroupedHistory.values.flatten().map { it.medicine.name }.toSet()
        )

        viewModel.toggleTypeFilter(MedicineType.TABLET)
        val capsuleOnly = withTimeout(5_000) {
            viewModel.uiState.first { it.selectedTypes == setOf(MedicineType.CAPSULE) }
        }
        assertEquals(listOf("সেকলো"), capsuleOnly.filteredGroupedHistory.values.flatten().map { it.medicine.name })

        viewModel.toggleTypeFilter(MedicineType.CAPSULE)
        val cleared = withTimeout(5_000) {
            viewModel.uiState.first { it.selectedTypes.isEmpty() }
        }
        assertEquals(3, cleared.filteredGroupedHistory.values.flatten().size)
    }

    // (খ) FoodRule filter — schedule.foodRuleOverride প্রাধান্য পায় medicine.foodRule-এর ওপর
    @Test
    fun foodRuleFilter_usesFoodRuleOverrideOverMedicineDefault() = runBlocking {
        seedDose(
            medicineName = "ওভাররাইড ওষুধ",
            type = MedicineType.TABLET,
            foodRule = FoodRule.AFTER,
            foodRuleOverride = FoodRule.BEFORE,
            slot = DoseSlot.MORNING,
            time = "08:00"
        )
        seedDose(
            medicineName = "সাধারণ খাওয়ার পর",
            type = MedicineType.TABLET,
            foodRule = FoodRule.AFTER,
            foodRuleOverride = null,
            slot = DoseSlot.NOON,
            time = "13:00"
        )
        seedDose(
            medicineName = "খালি পেটের ওষুধ",
            type = MedicineType.CAPSULE,
            foodRule = FoodRule.EMPTY,
            foodRuleOverride = null,
            slot = DoseSlot.NIGHT,
            time = "21:00"
        )

        withTimeout(5_000) {
            viewModel.uiState.first { !it.isLoading && it.trackedDoses.size == 3 }
        }

        viewModel.toggleFoodRuleFilter(FoodRule.BEFORE)
        val beforeFiltered = withTimeout(5_000) {
            viewModel.uiState.first { it.selectedFoodRules == setOf(FoodRule.BEFORE) }
        }
        assertEquals(
            listOf("ওভাররাইড ওষুধ"),
            beforeFiltered.filteredGroupedHistory.values.flatten().map { it.medicine.name }
        )

        viewModel.toggleFoodRuleFilter(FoodRule.BEFORE)
        viewModel.toggleFoodRuleFilter(FoodRule.AFTER)
        val afterFiltered = withTimeout(5_000) {
            viewModel.uiState.first { it.selectedFoodRules == setOf(FoodRule.AFTER) }
        }
        assertEquals(
            listOf("সাধারণ খাওয়ার পর"),
            afterFiltered.filteredGroupedHistory.values.flatten().map { it.medicine.name }
        )

        viewModel.toggleFoodRuleFilter(FoodRule.EMPTY)
        val afterAndEmpty = withTimeout(5_000) {
            viewModel.uiState.first { it.selectedFoodRules == setOf(FoodRule.AFTER, FoodRule.EMPTY) }
        }
        assertEquals(
            setOf("সাধারণ খাওয়ার পর", "খালি পেটের ওষুধ"),
            afterAndEmpty.filteredGroupedHistory.values.flatten().map { it.medicine.name }.toSet()
        )
    }

    // (গ) নাম-খোঁজার আংশিক ও case-insensitive মিল (বাংলা ও ইংরেজি)
    @Test
    fun nameQueryFilter_partialCaseInsensitiveMatch_worksForBengaliAndEnglish() = runBlocking {
        seedDose(
            medicineName = "প্যারাসিটামল ৫০০",
            type = MedicineType.TABLET,
            foodRule = FoodRule.AFTER,
            slot = DoseSlot.MORNING,
            time = "08:00"
        )
        seedDose(
            medicineName = "এসিটামিনোফেন",
            type = MedicineType.CAPSULE,
            foodRule = FoodRule.AFTER,
            slot = DoseSlot.NOON,
            time = "13:00"
        )
        seedDose(
            medicineName = "Napa Extra",
            type = MedicineType.TABLET,
            foodRule = FoodRule.AFTER,
            slot = DoseSlot.NIGHT,
            time = "21:00"
        )

        withTimeout(5_000) {
            viewModel.uiState.first { !it.isLoading && it.trackedDoses.size == 3 }
        }

        viewModel.updateNameQuery("প্যারা")
        val bengaliSinglePartial = withTimeout(5_000) {
            viewModel.uiState.first { it.nameQuery == "প্যারা" }
        }
        assertEquals(
            listOf("প্যারাসিটামল ৫০০"),
            bengaliSinglePartial.filteredGroupedHistory.values.flatten().map { it.medicine.name }
        )

        viewModel.updateNameQuery("সিটা")
        val bengaliMultiPartial = withTimeout(5_000) {
            viewModel.uiState.first { it.nameQuery == "সিটা" }
        }
        assertEquals(
            setOf("প্যারাসিটামল ৫০০", "এসিটামিনোফেন"),
            bengaliMultiPartial.filteredGroupedHistory.values.flatten().map { it.medicine.name }.toSet()
        )

        viewModel.updateNameQuery("napa")
        val englishCaseInsensitive = withTimeout(5_000) {
            viewModel.uiState.first { it.nameQuery == "napa" }
        }
        assertEquals(
            listOf("Napa Extra"),
            englishCaseInsensitive.filteredGroupedHistory.values.flatten().map { it.medicine.name }
        )

        viewModel.updateNameQuery("")
        val cleared = withTimeout(5_000) {
            viewModel.uiState.first { it.nameQuery == "" }
        }
        assertEquals(3, cleared.filteredGroupedHistory.values.flatten().size)
    }

    // (ঘ) Slot + ধরন + খাবারের নিয়ম + নাম একসাথে AND হিসেবে কাজ করে এবং clearAllFilters সব রিসেট করে
    @Test
    fun combinedFilters_useAndSemantics_andClearAllFiltersResetsAllFilters() = runBlocking {
        seedDose(
            medicineName = "নাপা এক্সটেন্ড",
            type = MedicineType.TABLET,
            foodRule = FoodRule.BEFORE,
            slot = DoseSlot.MORNING,
            time = "08:00"
        )
        seedDose(
            medicineName = "নাপা ক্যাপ",
            type = MedicineType.CAPSULE,
            foodRule = FoodRule.BEFORE,
            slot = DoseSlot.MORNING,
            time = "08:15"
        )
        seedDose(
            medicineName = "নাপা রাত",
            type = MedicineType.TABLET,
            foodRule = FoodRule.BEFORE,
            slot = DoseSlot.NIGHT,
            time = "21:00"
        )
        seedDose(
            medicineName = "অ্যামোক্সি",
            type = MedicineType.TABLET,
            foodRule = FoodRule.AFTER,
            slot = DoseSlot.MORNING,
            time = "08:30"
        )

        withTimeout(5_000) {
            viewModel.uiState.first { !it.isLoading && it.trackedDoses.size == 4 }
        }

        viewModel.selectSlot(DoseSlot.MORNING)
        viewModel.toggleTypeFilter(MedicineType.TABLET)
        viewModel.toggleFoodRuleFilter(FoodRule.BEFORE)
        viewModel.updateNameQuery("নাপা")

        val combined = withTimeout(5_000) {
            viewModel.uiState.first {
                it.selectedSlot == DoseSlot.MORNING &&
                    it.selectedTypes == setOf(MedicineType.TABLET) &&
                    it.selectedFoodRules == setOf(FoodRule.BEFORE) &&
                    it.nameQuery == "নাপা"
            }
        }
        assertTrue(combined.hasActiveFilters)
        assertEquals(setOf(DoseSlot.MORNING), combined.filteredGroupedHistory.keys)
        assertEquals(
            listOf("নাপা এক্সটেন্ড"),
            combined.filteredGroupedHistory[DoseSlot.MORNING]?.map { it.medicine.name }
        )

        viewModel.clearAllFilters()
        val reset = withTimeout(5_000) {
            viewModel.uiState.first { !it.hasActiveFilters }
        }
        assertNull(reset.selectedSlot)
        assertTrue(reset.selectedTypes.isEmpty())
        assertTrue(reset.selectedFoodRules.isEmpty())
        assertEquals("", reset.nameQuery)
        assertFalse(reset.hasActiveFilters)
        assertEquals(4, reset.filteredGroupedHistory.values.flatten().size)
    }

    // (ঙ) কোনো মিল না থাকলে filteredGroupedHistory খালি হয় (ফাঁকা slot key বাদ পড়ে)
    @Test
    fun nonMatchingFilterCombination_returnsEmptyFilteredGroupedHistory() = runBlocking {
        seedDose(
            medicineName = "নাপা",
            type = MedicineType.TABLET,
            foodRule = FoodRule.AFTER,
            slot = DoseSlot.MORNING,
            time = "08:00"
        )

        val initial = withTimeout(5_000) {
            viewModel.uiState.first { !it.isLoading && it.trackedDoses.size == 1 }
        }
        assertFalse(initial.groupedHistory.isEmpty())

        viewModel.updateNameQuery("অস্তিত্বহীন")
        val filtered = withTimeout(5_000) {
            viewModel.uiState.first { it.nameQuery == "অস্তিত্বহীন" }
        }
        assertFalse(filtered.groupedHistory.isEmpty())
        assertTrue(filtered.filteredGroupedHistory.isEmpty())
    }

    // (চ) Compose UI: ধরন chip, নাম input, খালি অবস্থায় track_filtered_empty_text ও "সব মুছুন" কাজ করে
    @Test
    fun trackScreenCompose_filtersByTypeAndName_showsEmptyMessageAndClearButton(): Unit = runBlocking {
        val napaSchedId = "sched-napa"
        val secloSchedId = "sched-seclo"

        seedDose(
            medicineName = "নাপা",
            type = MedicineType.TABLET,
            foodRule = FoodRule.AFTER,
            slot = DoseSlot.MORNING,
            time = "08:00",
            scheduleId = napaSchedId
        )
        seedDose(
            medicineName = "সেকলো",
            type = MedicineType.CAPSULE,
            foodRule = FoodRule.BEFORE,
            slot = DoseSlot.NIGHT,
            time = "21:00",
            scheduleId = secloSchedId
        )

        composeTestRule.setContent {
            MediciTheme {
                TrackScreen(trackViewModelOverride = viewModel)
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("history_dose_$napaSchedId") &&
                composeTestRule.hasNodeWithTag("history_dose_$secloSchedId")
        }
        composeTestRule.waitForIdle()

        // শুরুতে কোনো filter সক্রিয় নেই -> ব্যাজ নেই, ডুপ্লিকেট slot_filter_row নেই, SearchBox ও Filters বোতাম একই সারিতে এবং ৩-ড্রপডাউন quick-filter row দৃশ্যমান
        composeTestRule.onNodeWithTag("slot_filter_row").assertDoesNotExist()
        composeTestRule.onNodeWithTag("track_filters_badge").assertDoesNotExist()
        composeTestRule.onNodeWithTag("track_clear_search_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("track_search_filter_row").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("track_search_box").assertIsDisplayed()
        composeTestRule.onNodeWithTag("track_search_submit_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("track_name_filter_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("track_quick_filter_row").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("track_quick_filter_slot").assertIsDisplayed()
        composeTestRule.onNodeWithTag("track_quick_filter_type").assertIsDisplayed()
        composeTestRule.onNodeWithTag("track_quick_filter_food_rule").assertIsDisplayed()
        composeTestRule.onNodeWithTag("track_filters_button")
            .assertIsDisplayed()
            .assertContentDescriptionEquals("ফিল্টার")

        val searchBoxBoundsBefore = composeTestRule.onNodeWithTag("track_search_box").getUnclippedBoundsInRoot()
        val filtersBtnBoundsBefore = composeTestRule.onNodeWithTag("track_filters_button").getUnclippedBoundsInRoot()
        assertTrue(searchBoxBoundsBefore.right <= filtersBtnBoundsBefore.left)

        // AdvanceFilterSheet খুলে: header-এ ডুপ্লিকেট "সব মুছুন" নেই, synced slot ও multi-select চিপ সরাসরি দেখা যায়
        composeTestRule.onNodeWithTag("track_filters_button").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_advance_filter_sheet")
        }
        composeTestRule.onNodeWithTag("track_filter_sheet_tabs").assertDoesNotExist()
        composeTestRule.onNodeWithTag("track_clear_filters").assertDoesNotExist()
        composeTestRule.onNodeWithTag("track_type_filter_option_tablet").assertExists()
        composeTestRule.onNodeWithTag("track_advance_filter_reset_button").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("track_slot_filter_option_night").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("track_advance_filter_apply_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasNodeWithTag("track_advance_filter_sheet") &&
                !composeTestRule.hasNodeWithTag("history_dose_$napaSchedId") &&
                composeTestRule.hasNodeWithTag("history_dose_$secloSchedId") &&
                composeTestRule.hasNodeWithTag("track_filters_badge")
        }
        composeTestRule.onNodeWithTag("track_filters_button")
            .assertContentDescriptionEquals("ফিল্টার (১)")

        // "সব" দিয়ে সময়সূচী রিসেট -> ব্যাজ সরে যাবে ও দুটি ডোজই ফিরবে
        composeTestRule.onNodeWithTag("track_filters_button").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_slot_filter_option_all")
        }
        composeTestRule.onNodeWithTag("track_slot_filter_option_all").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("track_advance_filter_apply_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasNodeWithTag("track_advance_filter_sheet") &&
                composeTestRule.hasNodeWithTag("history_dose_$napaSchedId") &&
                composeTestRule.hasNodeWithTag("history_dose_$secloSchedId") &&
                !composeTestRule.hasNodeWithTag("track_filters_badge")
        }

        // Sheet খুলে "ধরন" থেকে TABLET সিলেক্ট -> ব্যাজ ১, footer-এর একক "সব মুছুন" সক্রিয় হবে
        composeTestRule.onNodeWithTag("track_filters_button").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_type_filter_option_tablet")
        }
        composeTestRule.onNodeWithTag("track_type_filter_option_tablet").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("track_clear_filters").assertDoesNotExist()
        composeTestRule.onNodeWithTag("track_advance_filter_reset_button").assertIsEnabled()
        composeTestRule.onNodeWithTag("track_advance_filter_apply_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasNodeWithTag("track_advance_filter_sheet") &&
                !composeTestRule.hasNodeWithTag("history_dose_$secloSchedId") &&
                composeTestRule.hasNodeWithTag("track_filters_badge")
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("track_filters_button")
            .assertContentDescriptionEquals("ফিল্টার (১)")
        composeTestRule.onNodeWithTag("history_dose_$napaSchedId").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_dose_$secloSchedId").assertDoesNotExist()

        // নামের ঘরে টাইপ করলে clear button দেখাবে কিন্তু Filters বোতামের অবস্থান সরবে না
        composeTestRule.onNodeWithTag("track_name_filter_input")
            .performScrollTo()
            .performTextInput("অস্তিত্বহীন")
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_filtered_empty_text") &&
                composeTestRule.hasNodeWithTag("track_clear_search_button")
        }
        composeTestRule.waitForIdle()

        val filtersBtnBoundsAfterTyping = composeTestRule.onNodeWithTag("track_filters_button").getUnclippedBoundsInRoot()
        val searchBoxBoundsAfterTyping = composeTestRule.onNodeWithTag("track_search_box").getUnclippedBoundsInRoot()
        assertEquals(filtersBtnBoundsBefore.left, filtersBtnBoundsAfterTyping.left)
        assertEquals(filtersBtnBoundsBefore.right, filtersBtnBoundsAfterTyping.right)
        assertEquals(searchBoxBoundsAfterTyping.top, filtersBtnBoundsAfterTyping.top)
        assertEquals(searchBoxBoundsAfterTyping.bottom, filtersBtnBoundsAfterTyping.bottom)

        composeTestRule.onNodeWithTag("track_filtered_empty_text")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("নির্বাচিত ফিল্টারে কোনো ডোজ নেই")
        composeTestRule.onNodeWithTag("track_filtered_empty_clear_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_dose_$napaSchedId").assertDoesNotExist()

        // Search clear button চাপলে query মুছবে কিন্তু type filter (TABLET) সক্রিয় থাকবে
        composeTestRule.onNodeWithTag("track_clear_search_button").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasNodeWithTag("track_clear_search_button") &&
                composeTestRule.hasNodeWithTag("history_dose_$napaSchedId")
        }
        composeTestRule.onNodeWithTag("history_dose_$secloSchedId").assertDoesNotExist()

        // Sheet-এর sticky footer "সব মুছুন" চাপলে সব ফিল্টার রিসেট হয়ে দুটি ডোজই ফিরে আসবে ও ব্যাজ লুকাবে
        composeTestRule.onNodeWithTag("track_filters_button").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_advance_filter_reset_button")
        }
        composeTestRule.onNodeWithTag("track_advance_filter_reset_button").assertIsEnabled().performClick()
        composeTestRule.onNodeWithTag("track_advance_filter_apply_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasNodeWithTag("track_advance_filter_sheet") &&
                composeTestRule.hasNodeWithTag("history_dose_$napaSchedId") &&
                composeTestRule.hasNodeWithTag("history_dose_$secloSchedId") &&
                !composeTestRule.hasNodeWithTag("track_filters_badge")
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("track_filtered_empty_text").assertDoesNotExist()
        composeTestRule.onNodeWithTag("history_dose_$napaSchedId").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_dose_$secloSchedId").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun trackScreenCompose_foodRuleFilterIncludesAnyAndFiltersCorrectly(): Unit = runBlocking {
        val afterSchedId = "sched-after"
        val anySchedId = "sched-any"

        seedDose(
            medicineName = "অ্যামোক্সি",
            type = MedicineType.CAPSULE,
            foodRule = FoodRule.AFTER,
            slot = DoseSlot.MORNING,
            time = "08:00",
            scheduleId = afterSchedId
        )
        seedDose(
            medicineName = "ভিটামিন সি",
            type = MedicineType.TABLET,
            foodRule = FoodRule.ANY,
            slot = DoseSlot.NIGHT,
            time = "21:00",
            scheduleId = anySchedId
        )

        composeTestRule.setContent {
            MediciTheme {
                TrackScreen(trackViewModelOverride = viewModel)
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("history_dose_$afterSchedId") &&
                composeTestRule.hasNodeWithTag("history_dose_$anySchedId")
        }
        composeTestRule.waitForIdle()

        // AdvanceFilterSheet খুলে সব খাবারের নিয়ম চিপ যাচাই ও ANY সিলেক্ট করে ফিল্টারিং যাচাই
        composeTestRule.onNodeWithTag("track_filters_button").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_food_rule_filter_option_all")
        }
        composeTestRule.waitForIdle()

        FoodRule.entries.forEach { rule ->
            val expectedLabel = when (rule) {
                FoodRule.BEFORE -> "খাবারের আগে"
                FoodRule.AFTER -> "খাবারের পরে"
                FoodRule.WITH -> "খাবারের সাথে"
                FoodRule.EMPTY -> "খালি পেটে"
                FoodRule.ANY -> "খাবারের আগে বা পরে যেকোনো সময়"
            }
            composeTestRule.onNodeWithTag("track_food_rule_filter_option_${rule.name.lowercase()}")
                .performScrollTo()
                .assertIsDisplayed()
                .assertTextEquals(expectedLabel)
        }

        composeTestRule.onNodeWithTag("track_food_rule_filter_option_any").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("track_advance_filter_apply_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasNodeWithTag("track_advance_filter_sheet") &&
                !composeTestRule.hasNodeWithTag("history_dose_$afterSchedId") &&
                composeTestRule.hasNodeWithTag("history_dose_$anySchedId") &&
                composeTestRule.hasNodeWithTag("track_filters_badge")
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("track_filters_button")
            .assertContentDescriptionEquals("ফিল্টার (১)")
        composeTestRule.onNodeWithTag("history_dose_$anySchedId").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_dose_$afterSchedId").assertDoesNotExist()

        // "সব" অপশন দিয়ে খাবারের নিয়ম ফিল্টার ক্লিয়ার
        composeTestRule.onNodeWithTag("track_filters_button").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_food_rule_filter_option_all")
        }
        composeTestRule.onNodeWithTag("track_food_rule_filter_option_all").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("track_advance_filter_apply_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasNodeWithTag("track_advance_filter_sheet") &&
                composeTestRule.hasNodeWithTag("history_dose_$afterSchedId") &&
                composeTestRule.hasNodeWithTag("history_dose_$anySchedId") &&
                !composeTestRule.hasNodeWithTag("track_filters_badge")
        }
    }

    @Test
    fun viewModel_singleSelectReplacesMultiSelectAndClearAllResetsEverything(): Unit = runBlocking {
        seedDose("নাপা", MedicineType.TABLET, FoodRule.AFTER, DoseSlot.MORNING, "08:00", scheduleId = "s1")
        seedDose("সেকলো", MedicineType.CAPSULE, FoodRule.BEFORE, DoseSlot.NIGHT, "21:00", scheduleId = "s2")
        seedDose("সিরাপ", MedicineType.SYRUP, FoodRule.ANY, DoseSlot.NOON, "13:00", scheduleId = "s3")

        viewModel.toggleTypeFilter(MedicineType.TABLET)
        viewModel.toggleTypeFilter(MedicineType.CAPSULE)
        viewModel.toggleFoodRuleFilter(FoodRule.AFTER)
        viewModel.toggleFoodRuleFilter(FoodRule.BEFORE)
        viewModel.selectSlot(DoseSlot.MORNING)
        viewModel.updateNameQuery("না")

        var state = viewModel.uiState.first {
            it.selectedTypes == setOf(MedicineType.TABLET, MedicineType.CAPSULE) &&
                it.selectedFoodRules == setOf(FoodRule.AFTER, FoodRule.BEFORE)
        }
        assertEquals(setOf(MedicineType.TABLET, MedicineType.CAPSULE), state.selectedTypes)
        assertEquals(setOf(FoodRule.AFTER, FoodRule.BEFORE), state.selectedFoodRules)

        // Single-select replaces existing multi-select sets with setOf(value)
        viewModel.setSingleTypeFilter(MedicineType.SYRUP)
        viewModel.setSingleFoodRuleFilter(FoodRule.ANY)
        state = viewModel.uiState.first {
            it.selectedTypes == setOf(MedicineType.SYRUP) &&
                it.selectedFoodRules == setOf(FoodRule.ANY)
        }
        assertEquals(setOf(MedicineType.SYRUP), state.selectedTypes)
        assertEquals(setOf(FoodRule.ANY), state.selectedFoodRules)
        assertEquals(DoseSlot.MORNING, state.selectedSlot)
        assertEquals("না", state.nameQuery)

        // clearAllFilters clears slot, types, foodRules, and search query together
        viewModel.clearAllFilters()
        state = viewModel.uiState.first { !it.hasActiveFilters }
        assertNull(state.selectedSlot)
        assertTrue(state.selectedTypes.isEmpty())
        assertTrue(state.selectedFoodRules.isEmpty())
        assertEquals("", state.nameQuery)
    }

    @Test
    fun advanceFilterSheet_conflictNoticeQuickFilterSyncMultiSummaryAndStickyFooterReset(): Unit = runBlocking {
        seedDose("নাপা", MedicineType.TABLET, FoodRule.AFTER, DoseSlot.MORNING, "08:00", scheduleId = "sched-napa")
        seedDose("সেকলো", MedicineType.CAPSULE, FoodRule.BEFORE, DoseSlot.NIGHT, "21:00", scheduleId = "sched-seclo")
        seedDose("তুসকা", MedicineType.SYRUP, FoodRule.ANY, DoseSlot.NOON, "13:00", scheduleId = "sched-tusca")

        // Pre-seed multi-select + slot + search before opening sheet
        viewModel.selectSlot(DoseSlot.MORNING)
        viewModel.toggleTypeFilter(MedicineType.TABLET)
        viewModel.toggleTypeFilter(MedicineType.CAPSULE)
        viewModel.updateNameQuery("না")

        composeTestRule.setContent {
            MediciTheme {
                TrackScreen(trackViewModelOverride = viewModel)
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_quick_filter_row") &&
                composeTestRule.hasNodeWithTag("track_filters_button")
        }

        // TrackScreen 3-dropdown floating-label quick-filter row reflects pre-seeded ViewModel state concisely ("একাধিক (২)")
        composeTestRule.onNodeWithTag("track_active_filter_trail").assertDoesNotExist()
        composeTestRule.onNodeWithTag("track_quick_filter_row").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("track_quick_filter_slot_label", useUnmergedTree = true).assertTextEquals("সময়সূচি")
        composeTestRule.onNodeWithTag("track_quick_filter_slot_value", useUnmergedTree = true).assertTextEquals("সকাল")
        composeTestRule.onNodeWithTag("track_quick_filter_type_label", useUnmergedTree = true).assertTextEquals("ধরন")
        composeTestRule.onNodeWithTag("track_quick_filter_type_value", useUnmergedTree = true).assertTextEquals("একাধিক (২)")
        composeTestRule.onNodeWithTag("track_quick_filter_food_rule_label", useUnmergedTree = true).assertTextEquals("নিয়ম")
        composeTestRule.onNodeWithTag("track_quick_filter_food_rule_value", useUnmergedTree = true).assertTextEquals("সব")

        // Tap main-screen "ধরন" dropdown pill -> pick single value (SYRUP) -> replaces setOf(TABLET, CAPSULE) and auto-collapses
        composeTestRule.onNodeWithTag("track_quick_filter_type").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_quick_type_dropdown_list_options")
        }
        composeTestRule.onNodeWithTag("track_quick_type_dropdown_list_options")
            .performScrollToNode(hasTestTag("track_quick_type_option_syrup"))
        composeTestRule.onNodeWithTag("track_quick_type_option_syrup").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasNodeWithTag("track_quick_type_dropdown_list")
        }
        assertEquals(setOf(MedicineType.SYRUP), viewModel.selectedTypes.value)
        composeTestRule.onNodeWithTag("track_quick_filter_type_value", useUnmergedTree = true).assertTextEquals("সিরাপ")

        // Tap main-screen "নিয়ম" dropdown pill -> pick BEFORE -> updates immediately and auto-collapses
        composeTestRule.onNodeWithTag("track_quick_filter_food_rule").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_quick_food_rule_dropdown_list_options")
        }
        composeTestRule.onNodeWithTag("track_quick_food_rule_dropdown_list_options")
            .performScrollToNode(hasTestTag("track_quick_food_rule_option_before"))
        composeTestRule.onNodeWithTag("track_quick_food_rule_option_before").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasNodeWithTag("track_quick_food_rule_dropdown_list")
        }
        assertEquals(setOf(FoodRule.BEFORE), viewModel.selectedFoodRules.value)
        composeTestRule.onNodeWithTag("track_quick_filter_food_rule_value", useUnmergedTree = true).assertTextEquals("খাবারের আগে")

        // Open Filters sheet -> reflects quick-filter selections pre-checked & synced, conflict notice, single footer reset
        composeTestRule.onNodeWithTag("track_filters_button").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_advance_filter_sheet")
        }
        composeTestRule.onNodeWithTag("track_advance_filter_close_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("track_advance_filter_conflict_notice").assertIsDisplayed()
        composeTestRule.onNodeWithTag("track_clear_filters").assertDoesNotExist()
        composeTestRule.onNodeWithTag("track_filter_sheet_tabs").assertDoesNotExist()
        composeTestRule.onNodeWithTag("track_sheet_filter_slot_value").assertTextEquals("সকাল")
        composeTestRule.onNodeWithTag("track_type_filter_option_tablet").performScrollTo().assertIsNotSelected()
        composeTestRule.onNodeWithTag("track_type_filter_option_capsule").performScrollTo().assertIsNotSelected()
        composeTestRule.onNodeWithTag("track_type_filter_option_syrup").performScrollTo().assertIsSelected()
        composeTestRule.onNodeWithTag("track_food_rule_filter_option_before").performScrollTo().assertIsSelected()
        composeTestRule.onNodeWithTag("track_advance_filter_reset_button").assertIsEnabled()

        // Conflict notice quick-clear clears slot, types, foodRules, and search query together
        composeTestRule.onNodeWithTag("track_advance_filter_conflict_clear").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasNodeWithTag("track_advance_filter_conflict_notice")
        }
        assertNull(viewModel.selectedSlot.value)
        assertTrue(viewModel.selectedTypes.value.isEmpty())
        assertTrue(viewModel.selectedFoodRules.value.isEmpty())
        assertEquals("", viewModel.nameQuery.value)
        composeTestRule.onNodeWithTag("track_advance_filter_reset_button").assertIsNotEnabled()

        // Select FoodRule via multi-select in the same session -> stale conflict notice must NOT reappear
        composeTestRule.onNodeWithTag("track_food_rule_filter_option_before").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("track_food_rule_filter_option_after").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("track_advance_filter_conflict_notice").assertDoesNotExist()
        composeTestRule.onNodeWithTag("track_multi_filter_food_rule_value").assertTextEquals("একাধিক (২)")
        composeTestRule.onNodeWithTag("track_advance_filter_reset_button").assertIsEnabled().performClick()
        composeTestRule.waitForIdle()
        assertTrue(viewModel.selectedFoodRules.value.isEmpty())
        composeTestRule.onNodeWithTag("track_advance_filter_conflict_notice").assertDoesNotExist()
        composeTestRule.onNodeWithTag("track_food_rule_filter_option_before").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("track_advance_filter_conflict_notice").assertDoesNotExist()
        composeTestRule.onNodeWithTag("track_advance_filter_reset_button").assertIsEnabled().performClick()
        composeTestRule.waitForIdle()
        assertTrue(viewModel.selectedFoodRules.value.isEmpty())
        composeTestRule.onNodeWithTag("track_advance_filter_close_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasNodeWithTag("track_advance_filter_sheet")
        }
    }

    @Test
    fun noDuplicateActiveFilterTrail_andFilteredEmptyStateClearsAll(): Unit = runBlocking {
        val napaSchedId = seedDose(
            medicineName = "নাপা",
            type = MedicineType.TABLET,
            foodRule = FoodRule.AFTER,
            slot = DoseSlot.MORNING,
            time = "08:00"
        )
        val secloSchedId = seedDose(
            medicineName = "সেকলো",
            type = MedicineType.CAPSULE,
            foodRule = FoodRule.BEFORE,
            slot = DoseSlot.NIGHT,
            time = "21:00"
        )

        composeTestRule.setContent {
            MediciTheme {
                TrackScreen(trackViewModelOverride = viewModel)
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("history_dose_$napaSchedId") &&
                composeTestRule.hasNodeWithTag("history_dose_$secloSchedId")
        }

        composeTestRule.onNodeWithTag("track_active_filter_trail").assertDoesNotExist()

        // কনফ্লিক্টিং ফিল্টার (MORNING + CAPSULE + BEFORE) দিলে ডুপ্লিকেট trail দেখাবে না; floating-label dropdown-এ সক্রিয় মান ও খালি অবস্থায় সঠিক মেসেজ দেখাবে
        viewModel.selectSlot(DoseSlot.MORNING)
        viewModel.toggleTypeFilter(MedicineType.CAPSULE)
        viewModel.toggleFoodRuleFilter(FoodRule.BEFORE)
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_filtered_empty_text")
        }
        composeTestRule.onNodeWithTag("track_active_filter_trail").assertDoesNotExist()
        composeTestRule.onNodeWithTag("track_quick_filter_slot_value", useUnmergedTree = true).assertTextEquals("সকাল")
        composeTestRule.onNodeWithTag("track_quick_filter_type_value", useUnmergedTree = true).assertTextEquals("ক্যাপসুল")
        composeTestRule.onNodeWithTag("track_quick_filter_food_rule_value", useUnmergedTree = true).assertTextEquals("খাবারের আগে")

        // খালি অবস্থার মেসেজ ও সরাসরি "সব মুছুন" বোতাম যাচাই
        composeTestRule.onNodeWithTag("track_filtered_empty_text")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("নির্বাচিত ফিল্টারে কোনো ডোজ নেই")
        composeTestRule.onNodeWithTag("track_filtered_empty_clear_button")
            .performScrollTo()
            .assertIsDisplayed()

        // সময়সূচী dropdown থেকে "সব" বাছলে শুধু slot ক্লিয়ার হবে, CAPSULE + BEFORE সক্রিয় থাকবে ও সেকলো ফিরবে
        composeTestRule.onNodeWithTag("track_quick_filter_slot").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_quick_slot_dropdown_list_options")
        }
        composeTestRule.onNodeWithTag("track_quick_slot_dropdown_list_options")
            .performScrollToNode(hasTestTag("track_quick_slot_option_all"))
        composeTestRule.onNodeWithTag("track_quick_slot_option_all").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasNodeWithTag("track_quick_slot_dropdown_list") &&
                composeTestRule.hasNodeWithTag("history_dose_$secloSchedId")
        }
        assertNull(viewModel.selectedSlot.value)
        assertEquals(setOf(MedicineType.CAPSULE), viewModel.selectedTypes.value)
        assertEquals(setOf(FoodRule.BEFORE), viewModel.selectedFoodRules.value)

        // কনফ্লিক্টিং ফিল্টার আবার দিয়ে খালি অবস্থার সরাসরি "সব মুছুন" বোতাম যাচাই
        viewModel.clearAllFilters()
        viewModel.selectSlot(DoseSlot.NIGHT)
        viewModel.toggleTypeFilter(MedicineType.TABLET)
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_filtered_empty_clear_button")
        }
        composeTestRule.onNodeWithTag("track_filtered_empty_clear_button").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasNodeWithTag("track_filters_badge") &&
                composeTestRule.hasNodeWithTag("history_dose_$napaSchedId") &&
                composeTestRule.hasNodeWithTag("history_dose_$secloSchedId")
        }
        assertNull(viewModel.selectedSlot.value)
        assertTrue(viewModel.selectedTypes.value.isEmpty())
        assertTrue(viewModel.selectedFoodRules.value.isEmpty())
    }

    @Test
    fun emptyDay_showsFilterSpecificCopyWhenFilteredAndGeneralCopyAfterReset(): Unit = runBlocking {
        composeTestRule.setContent {
            MediciTheme {
                TrackScreen(trackViewModelOverride = viewModel)
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_empty_state")
        }
        // No filters -> general empty-day copy
        composeTestRule.onNodeWithTag("track_empty_state").assertExists()
        composeTestRule.onNodeWithTag("track_empty_state_title")
            .assertTextEquals("এই দিনের জন্য কোনো ডোজ নেই")

        // With active filter -> filter-specific copy with clear action, no duplicate trail
        viewModel.toggleTypeFilter(MedicineType.TABLET)
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_filters_badge")
        }
        composeTestRule.onNodeWithTag("track_active_filter_trail").assertDoesNotExist()
        composeTestRule.onNodeWithTag("track_empty_state_title")
            .assertTextEquals("নির্বাচিত ফিল্টারে কোনো ডোজ নেই")
        composeTestRule.onNodeWithTag("track_empty_state_action_button").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasNodeWithTag("track_filters_badge")
        }
        composeTestRule.onNodeWithTag("track_empty_state_title")
            .assertTextEquals("এই দিনের জন্য কোনো ডোজ নেই")
    }

    @Test
    fun quickFilterDropdown_multiSelectionTrail_showsOnlyForMultiCapsAt3AndSyncsOnRemove(): Unit = runBlocking {
        seedDose("নাপা", MedicineType.TABLET, FoodRule.AFTER, DoseSlot.MORNING, "08:00")
        seedDose("সেকলো", MedicineType.CAPSULE, FoodRule.BEFORE, DoseSlot.NIGHT, "21:00")

        composeTestRule.setContent {
            MediciTheme {
                TrackScreen(trackViewModelOverride = viewModel)
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_quick_filter_type")
        }

        // 0 selection -> trail absent
        composeTestRule.onNodeWithTag("track_quick_filter_type").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_quick_type_dropdown_list")
        }
        composeTestRule.onNodeWithTag("track_quick_type_dropdown_list_multi_trail").assertDoesNotExist()
        composeTestRule.onNodeWithTag("track_quick_filter_type").performScrollTo().performClick()

        // 1 selection -> trail absent
        viewModel.toggleTypeFilter(MedicineType.TABLET)
        composeTestRule.onNodeWithTag("track_quick_filter_type").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_quick_type_dropdown_list")
        }
        composeTestRule.onNodeWithTag("track_quick_type_dropdown_list_multi_trail").assertDoesNotExist()
        composeTestRule.onNodeWithTag("track_quick_filter_type").performScrollTo().performClick()

        // 2 selections -> trail visible with both pills, no overflow badge
        viewModel.toggleTypeFilter(MedicineType.CAPSULE)
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.selectedTypes.value.size == 2
        }
        composeTestRule.onNodeWithTag("track_filters_button").assertContentDescriptionEquals("ফিল্টার (২)")
        composeTestRule.onNodeWithTag("track_quick_filter_type").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_quick_type_dropdown_list_multi_trail")
        }
        composeTestRule.onNodeWithTag("track_quick_type_option_tablet_remove_pill").assertExists()
        composeTestRule.onNodeWithTag("track_quick_type_option_capsule_remove_pill").assertExists()
        composeTestRule.onNodeWithTag("track_quick_type_dropdown_list_multi_trail_overflow").assertDoesNotExist()

        // Remove 1 pill -> drops to 1 selection, trail hides, summary shows "ক্যাপসুল", badge drops to (১)
        composeTestRule.onNodeWithTag("track_quick_type_option_tablet_remove_pill").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasNodeWithTag("track_quick_type_dropdown_list_multi_trail")
        }
        assertEquals(setOf(MedicineType.CAPSULE), viewModel.selectedTypes.value)
        composeTestRule.onNodeWithTag("track_quick_filter_type_value", useUnmergedTree = true).assertTextEquals("ক্যাপসুল")
        composeTestRule.onNodeWithTag("track_filters_button").assertContentDescriptionEquals("ফিল্টার (১)")

        // 5 selections -> capped at 3 visible pills + "+২" overflow badge
        viewModel.toggleTypeFilter(MedicineType.TABLET)
        viewModel.toggleTypeFilter(MedicineType.SYRUP)
        viewModel.toggleTypeFilter(MedicineType.INJECTION)
        viewModel.toggleTypeFilter(MedicineType.DROPS)
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_quick_type_dropdown_list_multi_trail_overflow")
        }
        composeTestRule.onNodeWithTag("track_quick_type_dropdown_list_multi_trail_overflow", useUnmergedTree = true)
            .assertExists()
            .onChild()
            .assertTextEquals("+২")
        composeTestRule.onNodeWithTag("track_filters_button").assertContentDescriptionEquals("ফিল্টার (৫)")
        composeTestRule.onNodeWithTag("track_quick_filter_type_value", useUnmergedTree = true).assertTextEquals("একাধিক (৫)")
    }

    @Test
    fun multiSlotFilter_dropdownTrailBadgeSheetSyncAndAndFiltering(): Unit = runBlocking {
        val morningNapa = seedDose("নাপা সকাল", MedicineType.TABLET, FoodRule.AFTER, DoseSlot.MORNING, "08:00")
        val noonNapa = seedDose("নাপা দুপুর", MedicineType.CAPSULE, FoodRule.AFTER, DoseSlot.NOON, "13:00")
        val nightNapa = seedDose("নাপা রাত", MedicineType.TABLET, FoodRule.AFTER, DoseSlot.NIGHT, "21:00")
        val customNapa = seedDose("নাপা কাস্টম", MedicineType.SYRUP, FoodRule.BEFORE, DoseSlot.CUSTOM, "17:00")

        composeTestRule.setContent {
            MediciTheme {
                TrackScreen(trackViewModelOverride = viewModel)
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("history_dose_$morningNapa") &&
                composeTestRule.hasNodeWithTag("history_dose_$nightNapa")
        }

        // Open Filters sheet and multi-select MORNING + NIGHT
        composeTestRule.onNodeWithTag("track_filters_button").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_slot_filter_option_morning")
        }
        composeTestRule.onNodeWithTag("track_slot_filter_option_morning").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("track_slot_filter_option_night").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals(setOf(DoseSlot.MORNING, DoseSlot.NIGHT), viewModel.selectedSlots.value)
        assertNull(viewModel.selectedSlot.value)
        composeTestRule.onNodeWithTag("track_sheet_filter_slot_value").assertTextEquals("একাধিক (২)")
        composeTestRule.onNodeWithTag("track_slot_filter_option_morning").performScrollTo().assertIsSelected()
        composeTestRule.onNodeWithTag("track_slot_filter_option_night").performScrollTo().assertIsSelected()
        composeTestRule.onNodeWithTag("track_slot_filter_option_noon").performScrollTo().assertIsNotSelected()

        composeTestRule.onNodeWithTag("track_advance_filter_apply_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasNodeWithTag("track_advance_filter_sheet") &&
                !composeTestRule.hasNodeWithTag("history_dose_$noonNapa") &&
                !composeTestRule.hasNodeWithTag("history_dose_$customNapa")
        }
        composeTestRule.onNodeWithTag("history_dose_$morningNapa").assertExists()
        composeTestRule.onNodeWithTag("history_dose_$nightNapa").assertExists()
        composeTestRule.onNodeWithTag("track_quick_filter_slot_value", useUnmergedTree = true).assertTextEquals("একাধিক (২)")
        composeTestRule.onNodeWithTag("track_filters_button").assertContentDescriptionEquals("ফিল্টার (২)")

        // Open সময়সূচী quick dropdown -> shows removable trail with সকাল × and রাত ×
        composeTestRule.onNodeWithTag("track_quick_filter_slot").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_quick_slot_dropdown_list_multi_trail")
        }
        composeTestRule.onNodeWithTag("track_quick_slot_option_morning_remove_pill").assertExists()
        composeTestRule.onNodeWithTag("track_quick_slot_option_night_remove_pill").assertExists()
        composeTestRule.onNodeWithTag("track_quick_slot_dropdown_list_multi_trail_overflow").assertDoesNotExist()

        // Removing সকাল updates trail (hides), summary (রাত), Filters badge (১), and filtered items immediately
        composeTestRule.onNodeWithTag("track_quick_slot_option_morning_remove_pill").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasNodeWithTag("track_quick_slot_dropdown_list_multi_trail") &&
                !composeTestRule.hasNodeWithTag("history_dose_$morningNapa")
        }
        assertEquals(setOf(DoseSlot.NIGHT), viewModel.selectedSlots.value)
        assertEquals(DoseSlot.NIGHT, viewModel.selectedSlot.value)
        composeTestRule.onNodeWithTag("track_quick_filter_slot_value", useUnmergedTree = true).assertTextEquals("রাত")
        composeTestRule.onNodeWithTag("track_filters_button").assertContentDescriptionEquals("ফিল্টার (১)")

        // Reopen AdvanceFilterSheet after removing pill via × and verify synced slot state
        composeTestRule.onNodeWithTag("track_filters_button").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_advance_filter_sheet")
        }
        composeTestRule.onNodeWithTag("track_sheet_filter_slot_value").assertTextEquals("রাত")
        composeTestRule.onNodeWithTag("track_slot_filter_option_morning").performScrollTo().assertIsNotSelected()
        composeTestRule.onNodeWithTag("track_slot_filter_option_night").performScrollTo().assertIsSelected()
        composeTestRule.onNodeWithTag("track_advance_filter_close_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasNodeWithTag("track_advance_filter_sheet")
        }

        // 4 slots -> capped at 3 pills + "+১" overflow badge
        viewModel.toggleSlotFilter(DoseSlot.MORNING)
        viewModel.toggleSlotFilter(DoseSlot.NOON)
        viewModel.toggleSlotFilter(DoseSlot.CUSTOM)
        composeTestRule.onNodeWithTag("track_quick_filter_slot").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_quick_slot_dropdown_list_multi_trail_overflow")
        }
        composeTestRule.onNodeWithTag("track_quick_slot_dropdown_list_multi_trail_overflow", useUnmergedTree = true)
            .assertExists()
            .onChild()
            .assertTextEquals("+১")
        composeTestRule.onNodeWithTag("track_quick_filter_slot_value", useUnmergedTree = true).assertTextEquals("একাধিক (৪)")
        composeTestRule.onNodeWithTag("track_filters_button").assertContentDescriptionEquals("ফিল্টার (৪)")

        // clearAllFilters resets slots, types, foodRules, and search query together
        viewModel.toggleTypeFilter(MedicineType.TABLET)
        viewModel.toggleFoodRuleFilter(FoodRule.AFTER)
        viewModel.updateNameQuery("নাপা")
        viewModel.clearAllFilters()
        val cleared = withTimeout(5_000) {
            viewModel.uiState.first { !it.hasActiveFilters }
        }
        assertTrue(cleared.selectedSlots.isEmpty())
        assertNull(cleared.selectedSlot)
        assertTrue(cleared.selectedTypes.isEmpty())
        assertTrue(cleared.selectedFoodRules.isEmpty())
        assertEquals("", cleared.nameQuery)
    }

    @Test
    fun foodRuleQuickDropdown_multiSelectionTrailOverflowAndSheetSync(): Unit = runBlocking {
        seedDose("নাপা", MedicineType.TABLET, FoodRule.BEFORE, DoseSlot.MORNING, "08:00")
        seedDose("সেকলো", MedicineType.CAPSULE, FoodRule.AFTER, DoseSlot.NIGHT, "21:00")

        composeTestRule.setContent {
            MediciTheme {
                TrackScreen(trackViewModelOverride = viewModel)
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_quick_filter_food_rule")
        }

        // 0 selection -> trail absent
        composeTestRule.onNodeWithTag("track_quick_filter_food_rule").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_quick_food_rule_dropdown_list")
        }
        composeTestRule.onNodeWithTag("track_quick_food_rule_dropdown_list_multi_trail").assertDoesNotExist()
        composeTestRule.onNodeWithTag("track_quick_filter_food_rule").performScrollTo().performClick()

        // 1 selection -> trail absent
        viewModel.toggleFoodRuleFilter(FoodRule.BEFORE)
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.selectedFoodRules.value == setOf(FoodRule.BEFORE)
        }
        composeTestRule.onNodeWithTag("track_quick_filter_food_rule_value", useUnmergedTree = true)
            .assertTextEquals("খাবারের আগে")
        composeTestRule.onNodeWithTag("track_quick_filter_food_rule").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_quick_food_rule_dropdown_list")
        }
        composeTestRule.onNodeWithTag("track_quick_food_rule_dropdown_list_multi_trail").assertDoesNotExist()

        // 2 selections -> summary "একাধিক (২)" and removable trail visible without overflow badge
        viewModel.toggleFoodRuleFilter(FoodRule.AFTER)
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_quick_food_rule_dropdown_list_multi_trail")
        }
        composeTestRule.onNodeWithTag("track_quick_filter_food_rule_value", useUnmergedTree = true)
            .assertTextEquals("একাধিক (২)")
        composeTestRule.onNodeWithTag("track_filters_button").assertContentDescriptionEquals("ফিল্টার (২)")
        composeTestRule.onNodeWithTag("track_quick_food_rule_option_before_remove_pill").assertExists()
        composeTestRule.onNodeWithTag("track_quick_food_rule_option_after_remove_pill").assertExists()
        composeTestRule.onNodeWithTag("track_quick_food_rule_dropdown_list_multi_trail_overflow").assertDoesNotExist()

        // Remove 1 pill via × -> trail hides, summary updates, badge drops to (১), sheet reflects update
        composeTestRule.onNodeWithTag("track_quick_food_rule_option_before_remove_pill").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasNodeWithTag("track_quick_food_rule_dropdown_list_multi_trail")
        }
        assertEquals(setOf(FoodRule.AFTER), viewModel.selectedFoodRules.value)
        composeTestRule.onNodeWithTag("track_quick_filter_food_rule_value", useUnmergedTree = true)
            .assertTextEquals("খাবারের পরে")
        composeTestRule.onNodeWithTag("track_filters_button").assertContentDescriptionEquals("ফিল্টার (১)")

        composeTestRule.onNodeWithTag("track_filters_button").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_advance_filter_sheet")
        }
        composeTestRule.onNodeWithTag("track_multi_filter_food_rule_value").assertTextEquals("খাবারের পরে")
        composeTestRule.onNodeWithTag("track_food_rule_filter_option_before").performScrollTo().assertIsNotSelected()
        composeTestRule.onNodeWithTag("track_food_rule_filter_option_after").performScrollTo().assertIsSelected()
        composeTestRule.onNodeWithTag("track_advance_filter_close_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasNodeWithTag("track_advance_filter_sheet")
        }

        // 5 selections -> capped at 3 visible pills + "+২" overflow badge
        FoodRule.entries.forEach { rule ->
            if (rule != FoodRule.AFTER) viewModel.toggleFoodRuleFilter(rule)
        }
        composeTestRule.onNodeWithTag("track_quick_filter_food_rule").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_quick_food_rule_dropdown_list_multi_trail_overflow")
        }
        composeTestRule.onNodeWithTag("track_quick_food_rule_dropdown_list_multi_trail_overflow", useUnmergedTree = true)
            .assertExists()
            .onChild()
            .assertTextEquals("+২")
        composeTestRule.onNodeWithTag("track_quick_filter_food_rule_value", useUnmergedTree = true)
            .assertTextEquals("একাধিক (৫)")
        composeTestRule.onNodeWithTag("track_filters_button").assertContentDescriptionEquals("ফিল্টার (৫)")
    }

    @Test
    fun whitespaceOnlyNameQuery_doesNotTriggerFilteredEmptyOrConflictNotice(): Unit = runBlocking {
        composeTestRule.setContent {
            MediciTheme {
                TrackScreen(trackViewModelOverride = viewModel)
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_empty_state")
        }

        viewModel.updateNameQuery("   ")
        val state = withTimeout(5_000) {
            viewModel.uiState.first { it.nameQuery == "   " }
        }
        assertFalse(state.hasActiveFilters)
        composeTestRule.waitForIdle()

        // SearchBox must keep placeholder visible and hide clear button for whitespace-only input
        val context = ApplicationProvider.getApplicationContext<Context>()
        composeTestRule.onNodeWithText(context.getString(R.string.track_name_filter_placeholder))
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("track_clear_search_button").assertDoesNotExist()

        // Empty day must keep general empty-day copy, not filtered-empty copy
        composeTestRule.onNodeWithTag("track_empty_state_title")
            .assertTextEquals("এই দিনের জন্য কোনো ডোজ নেই")

        // Opening AdvanceFilterSheet must NOT show conflict notice or enable Reset
        composeTestRule.onNodeWithTag("track_filters_button").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_advance_filter_sheet")
        }
        composeTestRule.onNodeWithTag("track_advance_filter_conflict_notice").assertDoesNotExist()
        composeTestRule.onNodeWithTag("track_advance_filter_reset_button").assertIsNotEnabled()
    }

    @Test
    fun searchBox_whitespaceOnlyKeepsPlaceholder_thenNonBlankShowsAndClearsWithX(): Unit = runBlocking {
        val napaSchedId = seedDose(
            medicineName = "নাপা",
            type = MedicineType.TABLET,
            foodRule = FoodRule.AFTER,
            slot = DoseSlot.MORNING,
            time = "08:00"
        )
        val secloSchedId = seedDose(
            medicineName = "সেকলো",
            type = MedicineType.CAPSULE,
            foodRule = FoodRule.BEFORE,
            slot = DoseSlot.NIGHT,
            time = "21:00"
        )

        composeTestRule.setContent {
            MediciTheme {
                TrackScreen(trackViewModelOverride = viewModel)
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("history_dose_$napaSchedId") &&
                composeTestRule.hasNodeWithTag("history_dose_$secloSchedId")
        }

        val placeholder = context.getString(R.string.track_name_filter_placeholder)

        // Whitespace-only input keeps placeholder visible, hides clear (X) button, and keeps all doses
        composeTestRule.onNodeWithTag("track_name_filter_input")
            .performScrollTo()
            .performTextInput("   ")
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.nameQuery.value == "   "
        }
        composeTestRule.onNodeWithText(placeholder).assertIsDisplayed()
        composeTestRule.onNodeWithTag("track_clear_search_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("history_dose_$napaSchedId").assertExists()
        composeTestRule.onNodeWithTag("history_dose_$secloSchedId").assertExists()

        // Replacing with non-blank query hides placeholder, shows clear (X) button, and filters doses
        composeTestRule.onNodeWithTag("track_name_filter_input")
            .performScrollTo()
            .performTextReplacement("নাপা")
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_clear_search_button") &&
                !composeTestRule.hasNodeWithTag("history_dose_$secloSchedId")
        }
        composeTestRule.onNodeWithText(placeholder).assertDoesNotExist()
        composeTestRule.onNodeWithTag("history_dose_$napaSchedId").assertExists()

        // Clicking X resets query, restores placeholder, hides X, and restores all doses
        composeTestRule.onNodeWithTag("track_clear_search_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.nameQuery.value == "" &&
                !composeTestRule.hasNodeWithTag("track_clear_search_button") &&
                composeTestRule.hasNodeWithTag("history_dose_$secloSchedId")
        }
        composeTestRule.onNodeWithText(placeholder).assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_dose_$napaSchedId").assertExists()
        composeTestRule.onNodeWithTag("history_dose_$secloSchedId").assertExists()
    }

    @Test
    fun futureEmptyDate_filteredEmptyAndPostResetKeepsGeneralFutureEmptyState(): Unit = runBlocking {
        val today = LocalDate.now()
        val todayIso = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val createdAtIso = "${todayIso}T08:00:00"
        val prescId = UUID.randomUUID().toString()
        val medId = UUID.randomUUID().toString()

        // Active ONLY today (durationDays = 1) so tomorrow is a future empty date with hasAnyScheduledMedicine = true
        prescriptionDao.insertPrescription(
            PrescriptionEntity(
                id = prescId,
                date = todayIso,
                doctorName = "ডা. হাসান",
                createdAt = createdAtIso,
                patientId = defaultPatientId
            )
        )
        prescriptionDao.insertMedicine(
            MedicineEntity(
                id = medId,
                prescriptionId = prescId,
                name = "নাপা",
                type = MedicineType.TABLET,
                strength = 500.0,
                strengthUnit = "mg",
                durationDays = 1,
                foodRule = FoodRule.AFTER,
                createdAt = createdAtIso
            )
        )
        prescriptionDao.insertDoseSchedule(
            DoseScheduleEntity(
                id = "sched-future-empty-reset",
                medicineId = medId,
                slot = DoseSlot.MORNING,
                time = "08:00",
                doseAmount = 1.0,
                doseUnit = "টি",
                foodRule = FoodRule.AFTER
            )
        )

        val tomorrow = today.plusDays(1)
        viewModel.selectDate(tomorrow)

        composeTestRule.setContent {
            MediciTheme {
                TrackScreen(trackViewModelOverride = viewModel)
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_empty_state") &&
                viewModel.uiState.value.selectedDate == tomorrow &&
                viewModel.uiState.value.hasAnyScheduledMedicine
        }

        // Unfiltered future empty date
        composeTestRule.onNodeWithTag("track_empty_state_title")
            .assertTextEquals(context.getString(R.string.empty_track_title))
        composeTestRule.onNodeWithText(context.getString(R.string.track_future_no_scheduled_doses))
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onAllNodesWithText(context.getString(R.string.track_upcoming_date_banner))
            .assertCountEquals(0)
        composeTestRule.onNodeWithText(context.getString(R.string.track_future_empty_state_desc))
            .performScrollTo()
            .assertIsDisplayed()

        // Apply filter -> filter-specific empty copy
        viewModel.toggleTypeFilter(MedicineType.TABLET)
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_filters_badge")
        }
        composeTestRule.onNodeWithTag("track_empty_state_title")
            .assertTextEquals(context.getString(R.string.track_filtered_empty_title))

        // Reset via empty-state action button -> returns to general future empty state without duplicate banner
        composeTestRule.onNodeWithTag("track_empty_state_action_button").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasNodeWithTag("track_filters_badge")
        }
        composeTestRule.onNodeWithTag("track_empty_state_title")
            .assertTextEquals(context.getString(R.string.empty_track_title))
        composeTestRule.onNodeWithText(context.getString(R.string.track_future_no_scheduled_doses))
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onAllNodesWithText(context.getString(R.string.track_upcoming_date_banner))
            .assertCountEquals(0)
        composeTestRule.onNodeWithText(context.getString(R.string.track_future_empty_state_desc))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun quickFilterOverlay_boundedHeightScrimDismissBackHandlerAndPreservedTags(): Unit = runBlocking {
        seedDose("নাপা", MedicineType.TABLET, FoodRule.AFTER, DoseSlot.MORNING, "08:00")
        seedDose("সেকলো", MedicineType.CAPSULE, FoodRule.BEFORE, DoseSlot.NIGHT, "21:00")

        var backDispatcher: OnBackPressedDispatcher? = null
        composeTestRule.setContent {
            backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            MediciTheme {
                TrackScreen(trackViewModelOverride = viewModel)
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_quick_filter_type")
        }

        // Open ধরন overlay -> dimmed scrim appears, picker height is capped <= 260.dp, last item scrolls into view
        composeTestRule.onNodeWithTag("track_quick_filter_type").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_quick_filter_scrim") &&
                composeTestRule.hasNodeWithTag("track_quick_type_dropdown_list")
        }
        composeTestRule.waitForIdle()
        val typeBounds = composeTestRule.onNodeWithTag("track_quick_type_dropdown_list").getUnclippedBoundsInRoot()
        val typeHeight = typeBounds.bottom - typeBounds.top
        assertTrue("Expected ধরন picker height ($typeHeight) <= 261.dp", typeHeight <= 261.dp)
        composeTestRule.onNodeWithTag("track_quick_type_option_all").assertIsDisplayed()
        composeTestRule.onNodeWithTag("track_quick_type_dropdown_list_options")
            .performScrollToNode(hasTestTag("track_quick_type_option_injection"))
        composeTestRule.onNodeWithTag("track_quick_type_option_injection").assertIsDisplayed()

        // Switch directly to নিয়ম while ধরন is scrolled to the bottom -> scroll resets to top
        composeTestRule.onNodeWithTag("track_quick_filter_food_rule").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_quick_food_rule_dropdown_list_options")
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("track_quick_food_rule_option_all").assertIsDisplayed()
        composeTestRule.onNodeWithTag("track_quick_food_rule_dropdown_list_options")
            .performScrollToNode(hasTestTag("track_quick_food_rule_option_any"))
        composeTestRule.onNodeWithTag("track_quick_food_rule_option_any").assertIsDisplayed()

        // Switch back to ধরন -> scroll must reset to index 0 (track_quick_type_option_all visible)
        composeTestRule.onNodeWithTag("track_quick_filter_type").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_quick_type_dropdown_list_options")
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("track_quick_type_option_all").assertIsDisplayed()

        // Tap outside scrim (below picker menu) -> dismisses overlay without changing active filters
        composeTestRule.onRoot().performTouchInput {
            click(Offset(centerX, (typeBounds.bottom + 24.dp).toPx().coerceAtMost(height - 16f)))
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasNodeWithTag("track_quick_type_dropdown_list") &&
                !composeTestRule.hasNodeWithTag("track_quick_filter_scrim")
        }
        assertFalse(viewModel.uiState.value.hasActiveFilters)

        // Open নিয়ম overlay -> bounded height, last option reachable, BackHandler dismisses overlay
        composeTestRule.onNodeWithTag("track_quick_filter_food_rule").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_quick_filter_scrim") &&
                composeTestRule.hasNodeWithTag("track_quick_food_rule_dropdown_list_options")
        }
        composeTestRule.waitForIdle()
        val ruleBounds = composeTestRule.onNodeWithTag("track_quick_food_rule_dropdown_list").getUnclippedBoundsInRoot()
        val ruleHeight = ruleBounds.bottom - ruleBounds.top
        assertTrue("Expected নিয়ম picker height ($ruleHeight) <= 261.dp", ruleHeight <= 261.dp)
        composeTestRule.onNodeWithTag("track_quick_food_rule_dropdown_list_options")
            .performScrollToNode(hasTestTag("track_quick_food_rule_option_any"))
        composeTestRule.onNodeWithTag("track_quick_food_rule_option_any").assertIsDisplayed()

        composeTestRule.runOnUiThread {
            backDispatcher?.onBackPressed()
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasNodeWithTag("track_quick_food_rule_dropdown_list") &&
                !composeTestRule.hasNodeWithTag("track_quick_filter_scrim")
        }
        assertFalse(viewModel.uiState.value.hasActiveFilters)
    }

    @Test
    fun quickFilterOverlay_emptyDay_doesNotShiftAddPrescriptionButton(): Unit = runBlocking {
        var addPrescriptionClicked = false
        composeTestRule.setContent {
            MediciTheme {
                TrackScreen(
                    trackViewModelOverride = viewModel,
                    onNavigateToPrescription = { addPrescriptionClicked = true }
                )
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_empty_state_action_button") &&
                composeTestRule.hasNodeWithTag("track_quick_filter_type")
        }
        composeTestRule.waitForIdle()

        val ctaBefore = composeTestRule.onNodeWithTag("track_empty_state_action_button").getUnclippedBoundsInRoot()

        // Open ধরন picker -> must float as overlay without shifting EmptyStateView CTA downward
        composeTestRule.onNodeWithTag("track_quick_filter_type").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_quick_type_dropdown_list") &&
                composeTestRule.hasNodeWithTag("track_quick_filter_scrim")
        }
        composeTestRule.waitForIdle()

        val typeBounds = composeTestRule.onNodeWithTag("track_quick_type_dropdown_list").getUnclippedBoundsInRoot()
        assertTrue("Expected ধরন picker height <= 261.dp", (typeBounds.bottom - typeBounds.top) <= 261.dp)

        val ctaWhileOpen = composeTestRule.onNodeWithTag("track_empty_state_action_button").getUnclippedBoundsInRoot()
        assertEquals(ctaBefore.top, ctaWhileOpen.top)
        assertEquals(ctaBefore.bottom, ctaWhileOpen.bottom)

        // Dismiss via scrim -> CTA remains unclipped and clickable
        composeTestRule.onRoot().performTouchInput {
            click(Offset(centerX, (typeBounds.bottom + 24.dp).toPx().coerceAtMost(height - 16f)))
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasNodeWithTag("track_quick_filter_scrim")
        }
        composeTestRule.onNodeWithTag("track_empty_state_action_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertTrue(addPrescriptionClicked)
    }

    private fun ComposeContentTestRule.hasNodeWithTag(tag: String): Boolean {
        return try {
            onNodeWithTag(tag).assertExists()
            true
        } catch (_: AssertionError) {
            false
        }
    }
}
