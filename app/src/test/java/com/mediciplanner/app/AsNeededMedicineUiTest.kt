package com.mediciplanner.app

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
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
import com.mediciplanner.app.data.local.relation.DoseScheduleWithReminders
import com.mediciplanner.app.data.local.relation.MedicineWithSchedules
import com.mediciplanner.app.data.local.relation.PrescriptionWithMedicines
import com.mediciplanner.app.ui.screens.prescription.AddPrescriptionListScreen
import com.mediciplanner.app.ui.screens.prescription.DraftMedicine
import com.mediciplanner.app.ui.screens.prescription.PrescriptionCarouselViewModel
import com.mediciplanner.app.ui.screens.prescription.PrescriptionListScreen
import com.mediciplanner.app.ui.screens.prescription.components.MedicineFormCard
import com.mediciplanner.app.ui.screens.prescription.components.PrescriptionDetailBottomSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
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
class AsNeededMedicineUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var app: MediciApplication

    @Before
    fun setUp() {
        runBlocking {
            Dispatchers.setMain(UnconfinedTestDispatcher())
            context = ApplicationProvider.getApplicationContext()
            app = context.applicationContext as MediciApplication
            MediciDatabase.closeDatabase()
            context.getDatabasePath(MediciDatabase.DATABASE_NAME).delete()
            app.activePatientRepository.clearStoredActivePatient()
        }
    }

    @After
    fun tearDown() {
        runBlocking {
            app.activePatientRepository.clearStoredActivePatient()
            Dispatchers.resetMain()
        }
    }

    private fun ensureSmallestPatientId(): Long = runBlocking {
        val patientDao = app.database.patientDao()
        val existing = patientDao.getAllPatients().first()
        if (existing.isEmpty()) {
            patientDao.insertPatient(
                PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
            )
        }
        val patients = patientDao.getAllPatients().first()
        val smallestId = patients.minOf { it.id }
        app.activePatientRepository.setActivePatient(smallestId)
        smallestId
    }

    private fun ComposeContentTestRule.hasTag(tag: String): Boolean {
        return onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    }

    // (ক) "প্রয়োজনে" বাছাই করলে সময়সূচি, মেয়াদ ও স্টক লুকিয়ে যাবে এবং info দেখাবে
    @Test
    fun selectingAsNeededMode_hidesScheduleDurationStockAndShowsInfo() {
        composeTestRule.setContent {
            MediciTheme {
                var draft by remember {
                    mutableStateOf(
                        DraftMedicine(
                            name = "নাপা এক্সট্রা",
                            type = MedicineType.TABLET,
                            isAsNeeded = false
                        )
                    )
                }
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineFormCard(
                        index = 0,
                        medicine = draft,
                        isExpanded = true,
                        onToggleExpand = {},
                        onDelete = {},
                        onAsNeededChanged = { asNeeded ->
                            draft = draft.copy(isAsNeeded = asNeeded)
                        }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Initially regular mode (toggle OFF, no "নিয়মিত" chip): helper sub-labels, schedule, interval, duration, stock visible; info hidden
        composeTestRule.onNodeWithTag("medicine_form_0_mode_regular").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_as_needed_toggle").assertIsOff()
        composeTestRule.onNodeWithTag("medicine_form_0_as_needed_helper")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("নির্দিষ্ট সময় নেই, প্রয়োজন হলে সেবন করবেন")
        composeTestRule.onNodeWithTag("medicine_form_0_ongoing_toggle").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_ongoing_helper")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("নির্দিষ্ট শেষ দিন নেই; নিয়মিত চলতে থাকবে")
        composeTestRule.onNodeWithTag("medicine_form_0_slots_row").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_interval_row").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_duration_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_stock_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_as_needed_info").assertDoesNotExist()

        // Tap "প্রয়োজনে" toggle
        composeTestRule.onNodeWithTag("medicine_form_0_as_needed_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_as_needed_toggle").assertIsOn()
        composeTestRule.onNodeWithTag("medicine_form_0_as_needed_helper").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_ongoing_helper").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_as_needed_info")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals(context.getString(R.string.as_needed_info))
        composeTestRule.onNodeWithTag("medicine_form_0_ongoing_toggle").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_header_schedule_dose").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_slots_row").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_interval_row").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_duration_input").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_stock_input").assertDoesNotExist()
    }

    // (খ) আবার "প্রয়োজনে" টগল বন্ধ করলে সময়সূচি, বিরতি, মেয়াদ ও স্টক ফিরে আসবে
    @Test
    fun switchingBackToRegularMode_restoresScheduleDurationAndStock() {
        composeTestRule.setContent {
            MediciTheme {
                var draft by remember {
                    mutableStateOf(
                        DraftMedicine(
                            name = "নাপা এক্সট্রা",
                            type = MedicineType.TABLET,
                            isAsNeeded = true
                        )
                    )
                }
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineFormCard(
                        index = 0,
                        medicine = draft,
                        isExpanded = true,
                        onToggleExpand = {},
                        onDelete = {},
                        onAsNeededChanged = { asNeeded ->
                            draft = draft.copy(isAsNeeded = asNeeded)
                        }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_as_needed_toggle").assertIsOn()
        composeTestRule.onNodeWithTag("medicine_form_0_as_needed_helper").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_as_needed_info").performScrollTo().assertIsDisplayed()

        // Turn OFF "প্রয়োজনে" toggle
        composeTestRule.onNodeWithTag("medicine_form_0_as_needed_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_as_needed_toggle").assertIsOff()
        composeTestRule.onNodeWithTag("medicine_form_0_as_needed_info").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_as_needed_helper")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("নির্দিষ্ট সময় নেই, প্রয়োজন হলে সেবন করবেন")
        composeTestRule.onNodeWithTag("medicine_form_0_ongoing_toggle").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_ongoing_helper")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("নির্দিষ্ট শেষ দিন নেই; নিয়মিত চলতে থাকবে")
        composeTestRule.onNodeWithTag("medicine_form_0_header_schedule_dose").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_slots_row").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_interval_row").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_duration_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_stock_input").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun asNeededHelperSubLabel_usesP0AdministeredVariantAndDisappearsWhenToggledOn() {
        var draftState by mutableStateOf(
            DraftMedicine(
                name = "অ্যাসিথ্রো ড্রপস",
                type = MedicineType.DROPS,
                isAsNeeded = false
            )
        )

        composeTestRule.setContent {
            MediciTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineFormCard(
                        index = 0,
                        medicine = draftState,
                        isExpanded = true,
                        onToggleExpand = {},
                        onDelete = {},
                        onAsNeededChanged = { asNeeded ->
                            draftState = draftState.copy(isAsNeeded = asNeeded)
                        }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_as_needed_helper")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("নির্দিষ্ট সময় নেই, প্রয়োজন হলে গ্রহণ করবেন")

        draftState = draftState.copy(type = null)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_as_needed_helper")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("নির্দিষ্ট সময় নেই, প্রয়োজন হলে গ্রহণ করবেন")

        composeTestRule.onNodeWithTag("medicine_form_0_as_needed_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_as_needed_helper").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_as_needed_info").performScrollTo().assertIsDisplayed()
    }

    // (গ) showErrors = true অবস্থায় প্রয়োজনে ওষুধে slot/মেয়াদ ত্রুটি দেখায় না, নিয়মিত ওষুধে দেখায়
    @Test
    fun showErrors_suppressesSlotAndDurationErrorsForAsNeededButShowsForRegular() {
        val viewModel = PrescriptionCarouselViewModel(
            prescriptionRepository = app.prescriptionRepository,
            reminderRepository = app.reminderRepository,
            reminderScheduler = app.reminderScheduler,
            themePreferences = app.themePreferences,
            ocrHelper = app.ocrHelper,
            activePatientRepository = app.activePatientRepository
        )
        viewModel.updateDate(LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE))

        val asNeededIdx = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(asNeededIdx, "নাপা এক্সট্রা")
        viewModel.updateMedicineTypeAt(asNeededIdx, MedicineType.TABLET)
        viewModel.updateMedicineAsNeededAt(asNeededIdx, true)

        val regularIdx = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(regularIdx, "সেকলো")
        viewModel.updateMedicineTypeAt(regularIdx, MedicineType.CAPSULE)
        viewModel.updateDurationDaysAt(regularIdx, "")

        composeTestRule.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = viewModel,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Trigger validation (showFormErrors = true)
        composeTestRule.onNodeWithTag("add_prescription_save_button").performClick()
        composeTestRule.waitForIdle()

        // As-needed card (index 0 -> LazyColumn item 2): not auto-expanded by errors, shows badge, and when expanded shows info & no slot/duration errors
        composeTestRule.onNodeWithTag("add_prescription_lazy_column").performScrollToIndex(2)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_card_content_0").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_card_as_needed_badge_0", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_card_toggle_0").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_as_needed_info").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_error_slots").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_error_duration").assertDoesNotExist()

        // Regular card (index 1 -> LazyColumn item 3): slot and duration errors shown
        composeTestRule.onNodeWithTag("add_prescription_lazy_column").performScrollToIndex(3)
        composeTestRule.waitForIdle()
        // Only one card is expanded at a time; card 0 was expanded above, so expand card 1 first
        if (composeTestRule.onAllNodesWithTag("medicine_form_1_error_slots").fetchSemanticsNodes().isEmpty()) {
            composeTestRule.onNodeWithTag("medicine_form_card_toggle_1").performClick()
            composeTestRule.waitForIdle()
        }
        composeTestRule.onNodeWithTag("medicine_form_1_error_slots").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_1_error_duration").performScrollTo().assertIsDisplayed()
    }

    // (ঘ) ১টি প্রয়োজনে ও ১টি নিয়মিত ওষুধসহ প্রেসক্রিপশন তালিকা থেকে detail sheet খুললে crash হয় না এবং "প্রয়োজনে" ব্যাজ দেখায়
    @Test
    fun prescriptionListAndDetailSheet_rendersAsNeededMedicineWithBadgeAndNoCrash() {
        val patientId = ensureSmallestPatientId()
        // The list only shows the active patient's prescriptions; make that explicit so the test
        // does not depend on active-patient state left over from other tests in the same JVM.
        runBlocking { app.activePatientRepository.setActivePatient(patientId) }
        val presId = "pres-as-needed-ui-1"
        val asNeededMedId = "med-as-needed-ui-1"
        val regularMedId = "med-regular-ui-1"
        val nowIso = "2026-12-01T09:00:00"

        runBlocking {
            app.prescriptionRepository.saveFullPrescription(
                prescription = PrescriptionEntity(
                    id = presId,
                    parentId = presId,
                    versionNumber = 1,
                    isLatest = true,
                    date = "2026-12-01",
                    doctorName = "ডা. আনোয়ার",
                    createdAt = nowIso,
                    patientId = patientId
                ),
                medicines = listOf(
                    MedicineEntity(
                        id = asNeededMedId,
                        prescriptionId = presId,
                        name = "নাপা এক্সট্রা",
                        type = MedicineType.TABLET,
                        strength = 500.0,
                        strengthUnit = "mg",
                        durationDays = null,
                        foodRule = FoodRule.AFTER,
                        note = "জ্বর হলে",
                        lineageId = asNeededMedId,
                        createdAt = nowIso,
                        isAsNeeded = true
                    ),
                    MedicineEntity(
                        id = regularMedId,
                        prescriptionId = presId,
                        name = "সেকলো",
                        type = MedicineType.CAPSULE,
                        strength = 20.0,
                        strengthUnit = "mg",
                        durationDays = 7,
                        foodRule = FoodRule.BEFORE,
                        lineageId = regularMedId,
                        createdAt = "2026-12-01T09:01:00",
                        isAsNeeded = false
                    )
                ),
                schedules = listOf(
                    DoseScheduleEntity(
                        id = "sched-regular-ui-1",
                        medicineId = regularMedId,
                        slot = DoseSlot.MORNING,
                        time = "08:00",
                        doseAmount = 1.0,
                        doseUnit = "টি",
                        foodRule = FoodRule.BEFORE
                    )
                )
            )
        }

        composeTestRule.setContent {
            MediciTheme {
                PrescriptionListScreen()
            }
        }

        try {
            composeTestRule.waitUntil(timeoutMillis = 20_000) {
                composeTestRule.hasTag("prescription_card_$presId")
            }
        } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
            // DIAGNOSTIC: explain why the list is empty.
            val dbInfo = runBlocking {
                val dao = app.database.prescriptionDao()
                val all = dao.getAllPrescriptionsWithMedicines().first()
                val forPatient = dao.getPrescriptionsWithMedicinesForPatient(patientId).first()
                val active = app.activePatientRepository.activePatientId.first()
                val patients = app.database.patientDao().getAllPatients().first().map { it.id }
                "patientId=$patientId activeFlow=$active patients=$patients allLatest=${all.map { it.prescription.id + '/' + it.prescription.patientId }} forPatient=${forPatient.size}"
            }
            val lifecycleState = "n/a"
            val chainResult = runBlocking {
                try {
                    kotlinx.coroutines.withTimeout(5_000) {
                        app.activePatientRepository.activePatientId
                            .flatMapLatest { id -> app.prescriptionRepository.prescriptionsWithMedicinesForPatient(id) }
                            .first { it.isNotEmpty() }.size.toString()
                    }
                } catch (t: Throwable) { "chain-failed:" + t::class.simpleName }
            }
            val merged = composeTestRule.onAllNodesWithTag("prescription_card_$presId").fetchSemanticsNodes().size
            val unmerged = composeTestRule.onAllNodesWithTag("prescription_card_$presId", useUnmergedTree = true).fetchSemanticsNodes().size
            val listNodes = composeTestRule.onAllNodesWithTag("prescriptions_list", useUnmergedTree = true).fetchSemanticsNodes().size
            val tree = composeTestRule.onRoot(useUnmergedTree = true).printToString(maxDepth = 14)
            val texts = tree.lines().filter { it.contains("Text =") || it.contains("Tag:") }.joinToString(" || ") { it.trim().take(90) }
            throw AssertionError("DIAG3: lifecycle=$lifecycleState chain=$chainResult $dbInfo merged=$merged unmerged=$unmerged listNodes=$listNodes\nTEXTS: " + texts.take(2200), e)
        }
        composeTestRule.onNodeWithTag("prescription_card_$presId").performClick()

        composeTestRule.waitUntil(timeoutMillis = 20_000) {
            composeTestRule.hasTag("medicine_card_as_needed_badge_$asNeededMedId") &&
                composeTestRule.hasTag("medicine_card_$regularMedId")
        }

        composeTestRule.onNodeWithTag("medicine_card_as_needed_badge_$asNeededMedId", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals(context.getString(R.string.as_needed_badge))
        composeTestRule.onNodeWithTag("medicine_card_dose_chip_$asNeededMedId").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_card_food_chip_$asNeededMedId").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_card_stock_chip_$asNeededMedId").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_card_take_button_$asNeededMedId").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_card_$regularMedId").performScrollTo().assertIsDisplayed()

        // Open MedicineDetailBottomSheet for the as-needed medicine to verify no crash
        composeTestRule.onNodeWithTag("medicine_card_$asNeededMedId").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 20_000) {
            composeTestRule.hasTag("medicine_detail_as_needed_badge")
        }
        composeTestRule.mainClock.advanceTimeBy(400)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_detail_as_needed_badge", useUnmergedTree = true)
            .assertExists()
            .assertTextEquals(context.getString(R.string.as_needed_badge))
        composeTestRule.onNodeWithTag("medicine_detail_as_needed_info").assertExists()
        composeTestRule.onNodeWithTag("medicine_detail_food_rule").assertDoesNotExist()
    }

    // (ঙ) Detail sheet-এ slot filter বাছাই করলে প্রয়োজনে ওষুধ বাদ পড়ে
    @Test
    fun detailSheetSlotFilter_excludesAsNeededMedicineWhenSlotSelected() {
        val presId = "pres-as-needed-filter-1"
        val asNeededMed = MedicineEntity(
            id = "med-filter-as-needed",
            prescriptionId = presId,
            name = "নাপা এক্সট্রা",
            type = MedicineType.TABLET,
            strength = 500.0,
            strengthUnit = "mg",
            durationDays = null,
            foodRule = FoodRule.AFTER,
            createdAt = "2026-12-01T09:00:00",
            isAsNeeded = true
        )
        val morningMed = MedicineEntity(
            id = "med-filter-morning",
            prescriptionId = presId,
            name = "সেকলো",
            type = MedicineType.CAPSULE,
            strength = 20.0,
            strengthUnit = "mg",
            durationDays = 7,
            foodRule = FoodRule.BEFORE,
            createdAt = "2026-12-01T09:01:00",
            isAsNeeded = false
        )
        val prescriptionWithMedicines = PrescriptionWithMedicines(
            prescription = PrescriptionEntity(
                id = presId,
                parentId = presId,
                versionNumber = 1,
                isLatest = true,
                date = "2026-12-01",
                doctorName = "ডা. করিম",
                createdAt = "2026-12-01T09:00:00"
            ),
            medicines = listOf(
                MedicineWithSchedules(
                    medicine = asNeededMed,
                    doseSchedules = emptyList()
                ),
                MedicineWithSchedules(
                    medicine = morningMed,
                    doseSchedules = listOf(
                        DoseScheduleWithReminders(
                            doseSchedule = DoseScheduleEntity(
                                id = "sched-filter-morning",
                                medicineId = morningMed.id,
                                slot = DoseSlot.MORNING,
                                time = "08:00",
                                doseAmount = 1.0,
                                doseUnit = "টি"
                            )
                        )
                    )
                )
            )
        )

        composeTestRule.setContent {
            MediciTheme {
                PrescriptionDetailBottomSheet(
                    prescriptionWithMedicines = prescriptionWithMedicines,
                    onDismiss = {},
                    onEditClick = {},
                    onDeleteClick = {}
                )
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 20_000) {
            composeTestRule.hasTag("medicine_card_${asNeededMed.id}") &&
                composeTestRule.hasTag("medicine_card_${morningMed.id}")
        }

        // Default "সব" includes both as-needed and regular medicines
        composeTestRule.onNodeWithTag("slot_filter_row").performScrollTo()
        composeTestRule.onNodeWithTag("slot_filter_chip_all").assertIsSelected()
        composeTestRule.onNodeWithTag("medicine_card_${asNeededMed.id}").assertExists()
        composeTestRule.onNodeWithTag("medicine_card_${morningMed.id}").assertExists()

        // Selecting সকাল excludes the as-needed medicine and keeps only the morning medicine
        composeTestRule.onNodeWithTag("slot_filter_chip_morning").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("slot_filter_chip_morning").assertIsSelected()
        composeTestRule.onNodeWithTag("medicine_card_${morningMed.id}").assertExists()
        composeTestRule.onNodeWithTag("medicine_card_${asNeededMed.id}").assertDoesNotExist()

        // Resetting to সব includes the as-needed medicine again
        composeTestRule.onNodeWithTag("slot_filter_chip_all").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 20_000) {
            composeTestRule.hasTag("medicine_card_${asNeededMed.id}")
        }
        composeTestRule.onNodeWithTag("medicine_card_${asNeededMed.id}").assertExists()
    }
}
