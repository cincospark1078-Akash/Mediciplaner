package com.mediciplanner.app

import android.content.Context
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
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

        // শুরুতে কোনো filter সক্রিয় নেই -> "সব মুছুন" নেই, ডুপ্লিকেট slot_filter_row নেই, ৩টি ড্রপডাউন একই সারিতে দেখাচ্ছে
        composeTestRule.onNodeWithTag("slot_filter_row").assertDoesNotExist()
        composeTestRule.onNodeWithTag("track_clear_filters").assertDoesNotExist()
        composeTestRule.onNodeWithTag("track_dropdown_filter_bar").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("track_slot_filter_dropdown").assertIsDisplayed()
        composeTestRule.onNodeWithTag("track_type_filter_dropdown").assertIsDisplayed()
        composeTestRule.onNodeWithTag("track_food_rule_filter_dropdown").assertIsDisplayed()

        val slotBounds = composeTestRule.onNodeWithTag("track_slot_filter_dropdown").getUnclippedBoundsInRoot()
        val typeBounds = composeTestRule.onNodeWithTag("track_type_filter_dropdown").getUnclippedBoundsInRoot()
        val ruleBounds = composeTestRule.onNodeWithTag("track_food_rule_filter_dropdown").getUnclippedBoundsInRoot()
        assertEquals(slotBounds.top, typeBounds.top)
        assertEquals(slotBounds.top, ruleBounds.top)
        assertEquals(slotBounds.bottom, typeBounds.bottom)
        assertEquals(slotBounds.bottom, ruleBounds.bottom)
        assertTrue(slotBounds.right <= typeBounds.left)
        assertTrue(typeBounds.right <= ruleBounds.left)

        // "সময়সূচী" ড্রপডাউন থেকে NIGHT সিলেক্ট -> শুধু সেকলো দেখাবে, তারপর "সব" দিয়ে রিসেট
        composeTestRule.onNodeWithTag("track_slot_filter_dropdown").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_slot_filter_option_night")
        }
        composeTestRule.onNodeWithTag("track_slot_filter_option_night").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasNodeWithTag("history_dose_$napaSchedId") &&
                composeTestRule.hasNodeWithTag("history_dose_$secloSchedId") &&
                composeTestRule.hasNodeWithTag("track_clear_filters")
        }
        composeTestRule.onNodeWithTag("track_slot_filter_dropdown")
            .assertContentDescriptionEquals("সময়সূচী: রাত")
        composeTestRule.onNodeWithTag("track_slot_filter_dropdown").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_slot_filter_option_all")
        }
        composeTestRule.onNodeWithTag("track_slot_filter_option_all").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("history_dose_$napaSchedId") &&
                composeTestRule.hasNodeWithTag("history_dose_$secloSchedId") &&
                !composeTestRule.hasNodeWithTag("track_clear_filters")
        }

        // "ধরন" ড্রপডাউন থেকে TABLET সিলেক্ট -> শুধু নাপা দেখাবে, সেকলো লুকাবে, "সব মুছুন" দেখাবে
        composeTestRule.onNodeWithTag("track_type_filter_dropdown").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_type_filter_option_tablet")
        }
        composeTestRule.onNodeWithTag("track_type_filter_option_tablet").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasNodeWithTag("history_dose_$secloSchedId") &&
                composeTestRule.hasNodeWithTag("track_clear_filters")
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("track_type_filter_dropdown")
            .assertContentDescriptionEquals("ধরন: ট্যাবলেট")
        composeTestRule.onNodeWithTag("history_dose_$napaSchedId").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_dose_$secloSchedId").assertDoesNotExist()
        composeTestRule.onNodeWithTag("track_clear_filters").performScrollTo().assertIsDisplayed()

        // নামের ঘরে না-মেলা লেখা দিলে track_filtered_empty_text দেখাবে
        composeTestRule.onNodeWithTag("track_name_filter_input")
            .performScrollTo()
            .performTextInput("অস্তিত্বহীন")
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_filtered_empty_text")
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("track_filtered_empty_text").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_dose_$napaSchedId").assertDoesNotExist()

        // "সব মুছুন" চাপলে আবার সব ডোজ ফিরে আসবে ও বোতাম লুকাবে
        composeTestRule.onNodeWithTag("track_clear_filters").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("history_dose_$napaSchedId") &&
                composeTestRule.hasNodeWithTag("history_dose_$secloSchedId") &&
                !composeTestRule.hasNodeWithTag("track_clear_filters")
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("track_filtered_empty_text").assertDoesNotExist()
        composeTestRule.onNodeWithTag("track_clear_filters").assertDoesNotExist()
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

        val initialRuleBounds = composeTestRule.onNodeWithTag("track_food_rule_filter_dropdown")
            .getUnclippedBoundsInRoot()

        // "নিয়ম" ড্রপডাউন খুলে সব খাবারের নিয়ম অপশন যাচাই
        composeTestRule.onNodeWithTag("track_food_rule_filter_dropdown").performScrollTo().performClick()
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
                .assertIsDisplayed()
                .assertTextEquals(expectedLabel)
        }

        composeTestRule.onNodeWithTag("track_food_rule_filter_option_any").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasNodeWithTag("history_dose_$afterSchedId") &&
                composeTestRule.hasNodeWithTag("history_dose_$anySchedId")
        }
        composeTestRule.waitForIdle()

        val selectedRuleBounds = composeTestRule.onNodeWithTag("track_food_rule_filter_dropdown")
            .getUnclippedBoundsInRoot()
        val initialWidth = initialRuleBounds.right - initialRuleBounds.left
        val selectedWidth = selectedRuleBounds.right - selectedRuleBounds.left
        val initialHeight = initialRuleBounds.bottom - initialRuleBounds.top
        val selectedHeight = selectedRuleBounds.bottom - selectedRuleBounds.top
        // Fixed height prevents vertical jump; width stays within [96.dp, 200.dp] auto-size bounds
        assertEquals(
            "Expected fixed height (initial=$initialHeight, selected=$selectedHeight)",
            initialHeight,
            selectedHeight
        )
        assertTrue(
            "Expected initial width ($initialWidth) in 96.dp..200.dp",
            initialWidth >= androidx.compose.ui.unit.Dp(96f) &&
                initialWidth <= androidx.compose.ui.unit.Dp(200f)
        )
        assertTrue(
            "Expected selected width ($selectedWidth) in 96.dp..200.dp and >= initial ($initialWidth)",
            selectedWidth >= initialWidth &&
                selectedWidth <= androidx.compose.ui.unit.Dp(200f)
        )

        composeTestRule.onNodeWithTag("history_dose_$anySchedId").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_dose_$afterSchedId").assertDoesNotExist()

        // "সব" অপশন দিয়ে খাবারের নিয়ম ফিল্টার ক্লিয়ার
        composeTestRule.onNodeWithTag("track_food_rule_filter_dropdown").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("track_food_rule_filter_option_all")
        }
        composeTestRule.onNodeWithTag("track_food_rule_filter_option_all").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasNodeWithTag("history_dose_$afterSchedId") &&
                composeTestRule.hasNodeWithTag("history_dose_$anySchedId")
        }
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
