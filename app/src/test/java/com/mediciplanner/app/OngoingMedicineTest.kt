package com.mediciplanner.app

import android.app.AlarmManager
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
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.notification.ReminderScheduler
import com.mediciplanner.app.ui.screens.prescription.DraftMedicine
import com.mediciplanner.app.ui.screens.prescription.DraftSchedule
import com.mediciplanner.app.ui.screens.prescription.PrescriptionCarouselViewModel
import com.mediciplanner.app.ui.screens.prescription.components.MedicineFormCard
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class OngoingMedicineTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: MediciDatabase
    private lateinit var prescriptionDao: PrescriptionDao
    private lateinit var reminderDao: ReminderDao
    private lateinit var prescriptionRepository: PrescriptionRepository
    private lateinit var reminderRepository: ReminderRepository
    private lateinit var reminderScheduler: ReminderScheduler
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
        Shadows.shadowOf(alarmManager)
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

    // (ক) "চলবে" চালু করে মেয়াদ ফাঁকা রেখে সংরক্ষণ সফল, entity-তে durationDays null
    @Test
    fun savingOngoingMedicineWithBlankDuration_succeedsAndPersistsNullDurationDays() = runTest {
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        viewModel.updateDate(today)
        viewModel.updateDoctorName("ডা. রহমান")

        val idx = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx, "মেটফরমিন")
        viewModel.updateMedicineTypeAt(idx, MedicineType.TABLET)
        viewModel.updateStrengthAt(idx, "500")
        viewModel.updateStrengthUnitAt(idx, "mg")
        viewModel.toggleSlotAt(idx, DoseSlot.MORNING)
        viewModel.updateScheduleDoseAmountAt(idx, DoseSlot.MORNING, "1")
        viewModel.updateScheduleDoseUnitAt(idx, DoseSlot.MORNING, "pcs")
        viewModel.updateSlotFoodRuleAt(idx, DoseSlot.MORNING, FoodRule.AFTER)
        viewModel.updateStockCountAt(idx, 20)
        viewModel.updateMedicineOngoingAt(idx, true)

        var saved = false
        viewModel.reviewAndSave(onSuccess = { saved = true }).join()

        assertTrue(saved)
        assertNull(viewModel.saveError.value)
        assertNull(viewModel.durationError.value)

        val savedPrescriptions = prescriptionRepository.allPrescriptionsWithMedicines.first()
        assertEquals(1, savedPrescriptions.size)
        val savedMedWithSched = savedPrescriptions.first().medicines.single()
        assertFalse(savedMedWithSched.medicine.isAsNeeded)
        assertNull(savedMedWithSched.medicine.durationDays)
        assertEquals(20, savedMedWithSched.medicine.stockCount)
        assertEquals(20, savedMedWithSched.medicine.initialStock)
        assertEquals(1, savedMedWithSched.doseSchedules.size)
    }

    // (খ) "চলবে" চালু করলে schedules এখনো আবশ্যক (খালি রাখলে আগের মতোই error)
    @Test
    fun ongoingMedicineWithoutSchedules_failsValidationWithScheduleError() = runTest {
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        viewModel.updateDate(today)

        val idx = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx, "অ্যামলোডিপিন")
        viewModel.updateMedicineTypeAt(idx, MedicineType.TABLET)
        viewModel.updateMedicineOngoingAt(idx, true)
        // schedules intentionally empty

        var saved = false
        viewModel.reviewAndSave(onSuccess = { saved = true }).join()

        assertFalse(saved)
        assertNotNull(viewModel.saveError.value)
        assertTrue(prescriptionRepository.allPrescriptionsWithMedicines.first().isEmpty())
    }

    // (গ) "চলবে" ও "প্রয়োজনে" যুগপৎ চালু করা যায় না (একটিতে টগল করলে অন্যটি বন্ধ হয়)
    @Test
    fun ongoingAndAsNeededModes_areMutuallyExclusiveWhenToggled() {
        val idx = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx, "ওমিপ্রাজল")
        viewModel.updateMedicineTypeAt(idx, MedicineType.CAPSULE)

        viewModel.updateMedicineOngoingAt(idx, true)
        assertTrue(viewModel.draftPrescription.value.medicines[idx].isOngoing)
        assertFalse(viewModel.draftPrescription.value.medicines[idx].isAsNeeded)

        viewModel.updateMedicineAsNeededAt(idx, true)
        assertTrue(viewModel.draftPrescription.value.medicines[idx].isAsNeeded)
        assertFalse(viewModel.draftPrescription.value.medicines[idx].isOngoing)

        viewModel.updateMedicineOngoingAt(idx, true)
        assertTrue(viewModel.draftPrescription.value.medicines[idx].isOngoing)
        assertFalse(viewModel.draftPrescription.value.medicines[idx].isAsNeeded)
    }

    // (ঘ) edit লোডে durationDays = null, isAsNeeded = false এমন প্রেসক্রিপশন খুললে draft.isOngoing = true হয়
    @Test
    fun editLoadWithNullDurationAndNotAsNeeded_setsDraftIsOngoingTrueAndAllowsSwitchingBackToFinite() = runTest {
        val presId = "pres-ongoing-edit-1"
        val medId = "med-ongoing-edit-1"
        val nowIso = "2026-12-01T08:00:00"
        prescriptionRepository.saveFullPrescription(
            prescription = PrescriptionEntity(
                id = presId,
                parentId = presId,
                versionNumber = 1,
                isLatest = true,
                date = "2026-12-01",
                doctorName = "ডা. সেন",
                createdAt = nowIso
            ),
            medicines = listOf(
                MedicineEntity(
                    id = medId,
                    prescriptionId = presId,
                    name = "লসারটান",
                    type = MedicineType.TABLET,
                    durationDays = null,
                    intervalDays = 1,
                    foodRule = FoodRule.AFTER,
                    createdAt = nowIso,
                    lineageId = medId,
                    stockCount = 15,
                    initialStock = 15,
                    isAsNeeded = false
                )
            ),
            schedules = listOf(
                DoseScheduleEntity(
                    id = "sched-ongoing-edit-1",
                    medicineId = medId,
                    slot = DoseSlot.MORNING,
                    time = "08:00",
                    doseAmount = 1.0,
                    doseUnit = "pcs",
                    foodRule = FoodRule.AFTER
                )
            )
        )

        viewModel.loadPrescriptionByIdForEditing(presId).join()

        val loadedDraft = viewModel.draftPrescription.value.medicines.single()
        assertTrue(loadedDraft.isOngoing)
        assertFalse(loadedDraft.isAsNeeded)
        assertEquals("", loadedDraft.durationDays)
        assertEquals(15, loadedDraft.stockCount)

        // Switching from ongoing -> finite duration (14 days) and saving new version succeeds
        viewModel.updateMedicineOngoingAt(0, false)
        viewModel.updateDurationDaysAt(0, "14")
        var savedV2 = false
        viewModel.reviewAndSave(onSuccess = { savedV2 = true }).join()

        assertTrue(savedV2)
        val latest = prescriptionRepository.getLatestPrescriptionWithMedicinesByParentId(presId)
        assertNotNull(latest)
        assertEquals(2, latest!!.prescription.versionNumber)
        assertEquals(14, latest.medicines.single().medicine.durationDays)
        assertFalse(latest.medicines.single().medicine.isAsNeeded)
    }

    // (ঙ) "চলবে" থেকে নির্দিষ্ট মেয়াদে ফেরালে (টগল বন্ধ) আবার মেয়াদ-যাচাই প্রযোজ্য হয়
    @Test
    fun disablingOngoingToggle_reEnablesDurationValidation() = runTest {
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        viewModel.updateDate(today)

        val idx = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx, "সিটাগ্লিপটিন")
        viewModel.updateMedicineTypeAt(idx, MedicineType.TABLET)
        viewModel.toggleSlotAt(idx, DoseSlot.NIGHT)
        viewModel.updateScheduleDoseAmountAt(idx, DoseSlot.NIGHT, "1")
        viewModel.updateScheduleDoseUnitAt(idx, DoseSlot.NIGHT, "pcs")
        viewModel.updateSlotFoodRuleAt(idx, DoseSlot.NIGHT, FoodRule.AFTER)

        viewModel.updateMedicineOngoingAt(idx, true)
        assertTrue(viewModel.isCard4Valid())
        assertTrue(viewModel.validateCard(3))

        // Turn ongoing OFF while durationDays is still blank
        viewModel.updateMedicineOngoingAt(idx, false)
        assertFalse(viewModel.isCard4Valid())
        assertFalse(viewModel.validateCard(3))
        assertNotNull(viewModel.durationError.value)

        var savedWhenBlank = false
        viewModel.reviewAndSave(onSuccess = { savedWhenBlank = true }).join()
        assertFalse(savedWhenBlank)
        assertNotNull(viewModel.saveError.value)

        // Provide finite duration -> save succeeds
        viewModel.updateDurationDaysAt(idx, "10")
        var savedWithDuration = false
        viewModel.reviewAndSave(onSuccess = { savedWithDuration = true }).join()
        assertTrue(savedWithDuration)
        val savedMed = prescriptionRepository.allPrescriptionsWithMedicines.first()
            .single().medicines.single().medicine
        assertEquals(10, savedMed.durationDays)
    }

    // (চ) Compose: "চলবে" চালু করলে মেয়াদ/stepper/মোট/ঘাটতি section লুকায় এবং তথ্য-লাইন দেখায়, বন্ধ করলে ফিরে আসে
    @Test
    fun ongoingToggleInMedicineFormCard_hidesDurationTotalShortfallAndRestoresOnToggleOff() {
        composeTestRule.setContent {
            MediciTheme {
                var draft by remember {
                    mutableStateOf(
                        DraftMedicine(
                            name = "মেটফরমিন",
                            type = MedicineType.TABLET,
                            schedules = listOf(
                                DraftSchedule(
                                    slot = DoseSlot.MORNING,
                                    time = "08:00",
                                    doseAmount = "1",
                                    doseUnit = "pcs",
                                    foodRule = FoodRule.AFTER
                                )
                            ),
                            durationDays = "10",
                            stockCount = 3,
                            isAsNeeded = false,
                            isOngoing = false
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
                        onOngoingChanged = { ongoing ->
                            draft = if (ongoing) {
                                draft.copy(isOngoing = true, isAsNeeded = false, durationDays = "")
                            } else {
                                draft.copy(isOngoing = false)
                            }
                        }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Initially finite duration: duration stepper, stock stepper, total summary, shortfall all visible; ongoing info hidden
        composeTestRule.onNodeWithTag("medicine_form_0_ongoing_toggle").performScrollTo().assertIsOff()
        composeTestRule.onNodeWithTag("medicine_form_0_ongoing_helper")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("নির্দিষ্ট শেষ দিন নেই; নিয়মিত চলতে থাকবে")
        composeTestRule.onNodeWithTag("medicine_form_0_ongoing_info").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_duration_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_duration_increment").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_duration_decrement").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_stock_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_total_summary").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_stock_shortfall").performScrollTo().assertIsDisplayed()

        // Turn ongoing ON
        composeTestRule.onNodeWithTag("medicine_form_0_ongoing_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_ongoing_toggle").performScrollTo().assertIsOn()
        composeTestRule.onNodeWithTag("medicine_form_0_ongoing_helper")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("নির্দিষ্ট শেষ দিন নেই; নিয়মিত চলতে থাকবে")
        composeTestRule.onNodeWithTag("medicine_form_0_ongoing_info")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals(context.getString(R.string.ongoing_info))
        composeTestRule.onNodeWithTag("medicine_form_0_duration_input").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_duration_increment").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_duration_decrement").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_total_summary").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_stock_shortfall").assertDoesNotExist()
        // Stock stepper & schedule section remain visible
        composeTestRule.onNodeWithTag("medicine_form_0_slots_row").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_stock_input").performScrollTo().assertIsDisplayed()

        // Turn ongoing OFF again -> duration input & steppers return; ongoing helper remains visible
        composeTestRule.onNodeWithTag("medicine_form_0_ongoing_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_ongoing_toggle").performScrollTo().assertIsOff()
        composeTestRule.onNodeWithTag("medicine_form_0_ongoing_helper")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("নির্দিষ্ট শেষ দিন নেই; নিয়মিত চলতে থাকবে")
        composeTestRule.onNodeWithTag("medicine_form_0_ongoing_info").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_duration_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_duration_increment").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_duration_decrement").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_stock_input").performScrollTo().assertIsDisplayed()
    }
}
