package com.mediciplanner.app

import android.app.AlarmManager
import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.core.util.OcrHelper
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.dao.PrescriptionDao
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.local.entity.ReminderEntity
import com.mediciplanner.app.data.local.entity.ReminderStatus
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.data.util.ReminderIdGenerator
import com.mediciplanner.app.notification.ReminderConstants
import com.mediciplanner.app.notification.ReminderScheduler
import com.mediciplanner.app.ui.screens.prescription.AddPrescriptionListScreen
import com.mediciplanner.app.ui.screens.prescription.PrescriptionCarouselViewModel
import com.mediciplanner.app.ui.screens.prescription.PrescriptionListScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowToast
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class AddPrescriptionListScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: MediciDatabase
    private lateinit var prescriptionDao: PrescriptionDao
    private lateinit var prescriptionRepository: PrescriptionRepository
    private lateinit var reminderRepository: ReminderRepository
    private lateinit var reminderScheduler: ReminderScheduler
    private lateinit var alarmManager: AlarmManager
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
        prescriptionRepository = PrescriptionRepository(prescriptionDao)
        reminderRepository = ReminderRepository(database.reminderDao())
        alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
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
    fun testNewListScreenShowsTopBarBaseInfoAndFixedBottomButtons() {
        var dismissed = false

        composeTestRule.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = viewModel,
                    onDismiss = { dismissed = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Step 1: Upload screen with Top Bar and Not Scan-able options
        composeTestRule.onNodeWithTag("add_prescription_list_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("create_prescription_upload_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("add_prescription_close_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("add_prescription_title")
            .assertIsDisplayed()
            .assertTextEquals("প্রেসক্রিপশন তৈরি করুন")
        composeTestRule.onNodeWithTag("add_prescription_edit_badge").assertDoesNotExist()
        composeTestRule.onNodeWithTag("not_scannable_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("create_manually_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("retry_upload_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("add_prescription_add_medicine_button").assertDoesNotExist()

        // Step 2: Tap "হাতে তৈরি করুন" -> shows details popup with Date/Doctor/Location & Continue
        composeTestRule.onNodeWithTag("create_manually_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("manual_prescription_details_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("prescription_date_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("doctor_name_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("location_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("manual_details_continue_button").assertIsDisplayed()

        // Continuing without date shows inline required error and stays on popup
        composeTestRule.onNodeWithTag("manual_details_continue_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("error_date_required").assertIsDisplayed()
        composeTestRule.onNodeWithTag("manual_prescription_details_dialog").assertIsDisplayed()

        // Fill details + date and tap Continue -> moves to Step 3 (Medicines page)
        composeTestRule.onNodeWithTag("doctor_name_input").performTextInput("ডা. আনিস")
        composeTestRule.onNodeWithTag("location_input").performTextInput("ঢাকা মেডিকেল")
        viewModel.updateDate("2026-11-25")
        composeTestRule.waitForIdle()
        assertEquals("ডা. আনিস", viewModel.draftPrescription.value.doctorName)
        assertEquals("ঢাকা মেডিকেল", viewModel.draftPrescription.value.location)

        composeTestRule.onNodeWithTag("manual_details_continue_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("manual_prescription_details_dialog").assertDoesNotExist()
        composeTestRule.onNodeWithTag("prescription_details_summary_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("create_prescription_back_button").assertIsDisplayed()

        // Fixed Bottom Buttons on Step 3
        composeTestRule.onNodeWithTag("add_prescription_add_medicine_button")
            .assertIsDisplayed()
            .assertTextContains("নতুন ওষুধ যোগ করুন")
        composeTestRule.onNodeWithTag("add_prescription_save_button")
            .assertIsDisplayed()
            .assertTextContains("সংরক্ষণ করুন")

        // Verify fixed bottom buttons stay below scrollable lazy column
        val listBounds = composeTestRule.onNodeWithTag("add_prescription_lazy_column").fetchSemanticsNode().boundsInRoot
        val addBtnBounds = composeTestRule.onNodeWithTag("add_prescription_add_medicine_button").fetchSemanticsNode().boundsInRoot
        val saveBtnBounds = composeTestRule.onNodeWithTag("add_prescription_save_button").fetchSemanticsNode().boundsInRoot
        assertTrue(addBtnBounds.top >= listBounds.bottom - 1f)
        assertTrue(saveBtnBounds.top > addBtnBounds.top)

        // Close button dismisses screen
        composeTestRule.onNodeWithTag("add_prescription_close_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(dismissed)
    }

    @Test
    fun testExpandableMedicineCardAddToggleExpandAndDelete() {
        viewModel.updateDate("2026-11-25")
        composeTestRule.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = viewModel,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Advance Step 1 -> Step 2 (popup) -> Step 3 (Medicines page)
        composeTestRule.onNodeWithTag("create_manually_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("manual_details_continue_button").performClick()
        composeTestRule.waitForIdle()

        // Initially empty hint shown
        composeTestRule.onNodeWithTag("add_prescription_empty_medicines_card").assertIsDisplayed()

        // Add first medicine -> Card "ওষুধ ১" added & expanded
        composeTestRule.onNodeWithTag("add_prescription_add_medicine_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_card_0").assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_card_title_0", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("ওষুধ ১")
        composeTestRule.onNodeWithTag("medicine_form_card_content_0").assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_name_input").assertIsDisplayed()

        // Collapse first card
        composeTestRule.onNodeWithTag("medicine_form_card_toggle_0").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_card_content_0").assertDoesNotExist()

        // Expand again
        composeTestRule.onNodeWithTag("medicine_form_card_toggle_0").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_card_content_0").assertIsDisplayed()

        // Add second medicine -> "ওষুধ ২"
        composeTestRule.onNodeWithTag("add_prescription_add_medicine_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_card_1").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_card_title_1", useUnmergedTree = true)
            .assertTextEquals("ওষুধ ২")
        assertEquals(2, viewModel.draftPrescription.value.medicines.size)

        // Scroll back to first medicine in LazyColumn and delete it -> remaining shifts to "ওষুধ ১"
        composeTestRule.onNodeWithTag("add_prescription_lazy_column").performScrollToIndex(2)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_card_delete_0").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, viewModel.draftPrescription.value.medicines.size)
        composeTestRule.onNodeWithTag("medicine_form_card_0").assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_card_1").assertDoesNotExist()
    }

    @Test
    fun testEditModeLoadsPrescriptionAndSelectedMedicine() = runTest {
        val presId = UUID.randomUUID().toString()
        val prescription = PrescriptionEntity(
            id = presId,
            parentId = presId,
            versionNumber = 1,
            isLatest = true,
            date = "2026-11-21",
            doctorName = "ডা. হাসান",
            location = "স্কয়ার হাসপাতাল",
            createdAt = "2026-11-21T09:00:00"
        )
        val med1 = MedicineEntity(
            id = UUID.randomUUID().toString(),
            prescriptionId = presId,
            name = "Maxpro",
            type = MedicineType.CAPSULE,
            strength = 20.0,
            strengthUnit = "mg",
            durationDays = 14,
            foodRule = FoodRule.BEFORE,
            createdAt = "2026-11-21T09:00:00"
        )
        val med2 = MedicineEntity(
            id = UUID.randomUUID().toString(),
            prescriptionId = presId,
            name = "Napa",
            type = MedicineType.TABLET,
            strength = 500.0,
            strengthUnit = "mg",
            durationDays = 7,
            foodRule = FoodRule.AFTER,
            createdAt = "2026-11-21T09:05:00"
        )
        val sched1 = DoseScheduleEntity(
            id = UUID.randomUUID().toString(),
            medicineId = med1.id,
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = 1.0,
            doseUnit = "টি"
        )
        val sched2 = DoseScheduleEntity(
            id = UUID.randomUUID().toString(),
            medicineId = med2.id,
            slot = DoseSlot.NIGHT,
            time = "22:00",
            doseAmount = 1.0,
            doseUnit = "টি"
        )
        prescriptionRepository.saveFullPrescription(
            prescription = prescription,
            medicines = listOf(med1, med2),
            schedules = listOf(sched1, sched2)
        )

        // Load before composing: the screen does not reliably receive state that arrives from a
        // background thread under Robolectric. The screen skips reloading an already-loaded medicine.
        viewModel.loadMedicineForEdit(med2.id).join()

        composeTestRule.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = viewModel,
                    medicineId = med2.id,
                    prescriptionId = presId,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        // The ViewModel gets the data before the screen has recomposed with it, so wait on the UI:
        // drain the main looper and retry the scroll until the selected card can be reached.
        composeTestRule.waitUntil(timeoutMillis = 20_000) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            runCatching {
                composeTestRule.onNodeWithTag("add_prescription_lazy_column")
                    .performScrollToNode(hasTestTag("medicine_form_card_content_1"))
            }.isSuccess
        }
        composeTestRule.onNodeWithTag("add_prescription_lazy_column").performScrollToIndex(0)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("add_prescription_edit_badge").assertIsDisplayed()
        composeTestRule.onNodeWithTag("doctor_name_input").assertTextContains("ডা. হাসান")
        composeTestRule.onNodeWithTag("location_input").assertTextContains("স্কয়ার হাসপাতাল")
        composeTestRule.onNodeWithTag("prescription_date_input").assertTextContains("২১ নভেম্বর, ২০২৬")

        // Existing medicines shown in expandable cards, and selected medicine (index 1) is auto-expanded
        composeTestRule.onNodeWithTag("add_prescription_lazy_column")
            .performScrollToNode(hasTestTag("medicine_form_card_0"))
        composeTestRule.onNodeWithTag("medicine_form_card_0").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_card_subtitle_0", useUnmergedTree = true)
            .assertTextEquals("Maxpro")
        composeTestRule.onNodeWithTag("medicine_form_card_1").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_card_subtitle_1", useUnmergedTree = true)
            .assertTextEquals("Napa")
        composeTestRule.onNodeWithTag("medicine_form_card_content_1").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun testPrescriptionListScreenFabNavigatesToAddPrescriptionListScreen() {
        composeTestRule.setContent {
            MediciTheme {
                PrescriptionListScreen()
            }
        }
        composeTestRule.waitForIdle()

        // Tap FAB on PrescriptionListScreen
        composeTestRule.onNodeWithTag("add_prescription_fab").performClick()
        composeTestRule.waitForIdle()

        // Navigates to AddPrescriptionListScreen instead of old PrescriptionCarouselScreen
        composeTestRule.onNodeWithTag("add_prescription_list_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("prescription_carousel_screen").assertDoesNotExist()

        // Tapping Close returns to PrescriptionListScreen
        composeTestRule.onNodeWithTag("add_prescription_close_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("prescription_list_screen").assertIsDisplayed()
    }

    @Test
    fun testMedicineFormCardAllSectionsTypeUnitSyncAndSlotInputs() {
        viewModel.updateDate("2026-11-25")

        composeTestRule.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = viewModel,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("create_manually_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("manual_details_continue_button").performClick()
        composeTestRule.waitForIdle()

        // Add one medicine card
        composeTestRule.onNodeWithTag("add_prescription_add_medicine_button").performClick()
        composeTestRule.waitForIdle()

        // Verify redundant name/type section headers are removed and remaining headers exist
        composeTestRule.onNodeWithTag("medicine_form_0_header_name").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_header_type").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_name_helper").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_name_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_type_dropdown").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_header_schedule_dose").performScrollTo().assertTextEquals("সময়সূচি ও ডোজ")
        composeTestRule.onNodeWithTag("medicine_form_0_header_duration_stock").performScrollTo().assertTextEquals("মেয়াদ ও স্টক")
        composeTestRule.onNodeWithTag("medicine_form_0_additional_info_header").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_note_input").assertDoesNotExist()

        // 1. Merged Name + Strength input
        composeTestRule.onNodeWithTag("medicine_form_0_name_input").performScrollTo().performTextInput("ন্যাপা এক্সটেন্ড 500 mg")
        composeTestRule.waitForIdle()
        assertEquals("ন্যাপা এক্সটেন্ড 500 mg", viewModel.draftPrescription.value.medicines[0].name)
        assertEquals("500", viewModel.draftPrescription.value.medicines[0].strength)
        assertEquals("mg", viewModel.draftPrescription.value.medicines[0].strengthUnit)

        // 2. Type Dropdown: pick TABLET -> doseUnit auto-syncs to "টি"
        composeTestRule.onNodeWithTag("medicine_form_0_type_dropdown").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_type_option_tablet").performClick()
        composeTestRule.waitForIdle()
        assertEquals(MedicineType.TABLET, viewModel.draftPrescription.value.medicines[0].type)

        // 3. Slot Chips (MORNING) -> collapsed to summary by default in Mode A; tap header to expand
        composeTestRule.onNodeWithTag("medicine_form_0_slot_chip_morning").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_section_morning").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_time_morning").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_header_morning").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_time_morning").performScrollTo().assertIsDisplayed()

        // Fractional / decimal common dose amount
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_amount").performScrollTo().performTextClearance()
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_amount").performTextInput("1/2")
        composeTestRule.waitForIdle()
        assertEquals("1/2", viewModel.draftPrescription.value.medicines[0].commonDoseAmount)
        assertEquals("1/2", viewModel.draftPrescription.value.medicines[0].schedules[0].doseAmount)
        assertEquals(0.5, viewModel.draftPrescription.value.medicines[0].schedules[0].parsedDoseAmount!!, 1e-6)

        // Dose Unit is auto-synced from TABLET
        assertEquals("টি", viewModel.draftPrescription.value.medicines[0].commonDoseUnit)
        assertEquals("টি", viewModel.draftPrescription.value.medicines[0].schedules[0].doseUnit)

        // Common Food Rule ExposedDropdownMenuBox
        composeTestRule.onNodeWithTag("medicine_form_0_common_food_rule_dropdown").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_common_food_rule_option_empty").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_common_food_rule_dropdown")
            .assertTextContains(context.getString(R.string.food_empty))
        assertEquals(FoodRule.EMPTY, viewModel.draftPrescription.value.medicines[0].commonFoodRule)
        assertEquals(FoodRule.EMPTY, viewModel.draftPrescription.value.medicines[0].schedules[0].foodRule)

        // Inherited expanded slot shows override button instead of duplicated dose/food inputs
        composeTestRule.onNodeWithTag("medicine_form_0_slot_override_button_morning").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_dose_amount_morning").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_food_rule_dropdown_morning").assertDoesNotExist()

        // 5. Interval Chips + Custom Interval Dialog
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_2").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(2, viewModel.draftPrescription.value.medicines[0].intervalDays)

        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom")
            .performScrollTo()
            .assertTextEquals("নির্দিষ্ট বিরতি")
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom_floating_label", useUnmergedTree = true)
            .assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom_icon", useUnmergedTree = true)
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_input").performTextInput("5")
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_confirm").performClick()
        composeTestRule.waitForIdle()
        assertEquals(5, viewModel.draftPrescription.value.medicines[0].intervalDays)
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom")
            .assertIsSelected()
            .assertTextEquals("৫ দিন পরপর")
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom_floating_label", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("নির্দিষ্ট বিরতি")

        // 6 & 7. Duration & Stock
        composeTestRule.onNodeWithTag("medicine_form_0_duration_input").performScrollTo().performTextInput("15")
        composeTestRule.onNodeWithTag("medicine_form_0_stock_input").performScrollTo().performTextInput("24")
        composeTestRule.waitForIdle()
        assertEquals("15", viewModel.draftPrescription.value.medicines[0].durationDays)
        assertEquals(24, viewModel.draftPrescription.value.medicines[0].stockCount)

        // 8. Additional Info (collapsed initially -> tap header to expand Note)
        composeTestRule.onNodeWithTag("medicine_form_0_additional_info_header").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_header_note").performScrollTo().assertTextEquals("নোট")
        composeTestRule.onNodeWithTag("medicine_form_0_note_input").performScrollTo().performTextInput("গ্যাসের সমস্যার জন্য")
        composeTestRule.waitForIdle()
        assertEquals("গ্যাসের সমস্যার জন্য", viewModel.draftPrescription.value.medicines[0].note)
    }

    @Test
    fun testAddPrescriptionListScreenEndToEndSavePersistsAllFieldsToRoom() = runTest {
        viewModel.updateDate("2026-11-25")
        var savedAndDismissed = false

        composeTestRule.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = viewModel,
                    onDismiss = { savedAndDismissed = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("create_manually_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("doctor_name_input").performTextInput("ডা. করিম")
        composeTestRule.onNodeWithTag("manual_details_continue_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("add_prescription_add_medicine_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_name_input").performScrollTo().performTextInput("Seclo 20 mg")
        composeTestRule.onNodeWithTag("medicine_form_0_type_dropdown").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_type_option_capsule").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_chip_morning").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_amount").performScrollTo().performTextClearance()
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_amount").performTextInput("0.5")
        composeTestRule.onNodeWithTag("medicine_form_0_common_food_rule_dropdown").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_common_food_rule_option_before").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_1").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("medicine_form_0_duration_input").performScrollTo().performTextInput("14")
        composeTestRule.onNodeWithTag("medicine_form_0_stock_input").performScrollTo().performTextInput("30")
        composeTestRule.onNodeWithTag("medicine_form_0_additional_info_header").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_note_input").performScrollTo().performTextInput("সকালে খালি পেটে")
        composeTestRule.waitForIdle()

        // Tap fixed Save button and wait for async Room persistence
        composeTestRule.onNodeWithTag("add_prescription_save_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 20_000) {
            savedAndDismissed || viewModel.saveError.value != null || viewModel.errorMessage.value != null
        }

        assertTrue(
            "Save should succeed and dismiss screen. Error: ${viewModel.errorMessage.value ?: viewModel.saveError.value}",
            savedAndDismissed
        )

        val persisted = prescriptionDao.getAllPrescriptionsWithMedicines().first()
        assertEquals(1, persisted.size)
        val savedPres = persisted.first()
        assertEquals("ডা. করিম", savedPres.prescription.doctorName)
        assertEquals(1, savedPres.medicines.size)
        val savedMed = savedPres.medicines.first()
        assertEquals("Seclo 20 mg", savedMed.medicine.name)
        assertEquals(MedicineType.CAPSULE, savedMed.medicine.type)
        assertEquals(20.0, savedMed.medicine.strength!!, 1e-6)
        assertEquals("mg", savedMed.medicine.strengthUnit)
        assertEquals(14, savedMed.medicine.durationDays)
        assertEquals(1, savedMed.medicine.intervalDays)
        assertEquals(30, savedMed.medicine.stockCount)
        assertEquals("সকালে খালি পেটে", savedMed.medicine.note)
        assertEquals(1, savedMed.doseSchedules.size)
        val savedSched = savedMed.doseSchedules.first().doseSchedule
        assertEquals(DoseSlot.MORNING, savedSched.slot)
        assertEquals(0.5, savedSched.doseAmount, 1e-6)
        assertEquals(FoodRule.BEFORE, savedSched.foodRule)
    }

    @Test
    fun testValidationShowsInlineErrorsAndAutoExpandsInvalidMedicine() = runTest {
        composeTestRule.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = viewModel,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // 1. In Manual Details popup, Continue without Date shows inline Bengali error & blocks navigation
        composeTestRule.onNodeWithTag("create_manually_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("manual_details_continue_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("error_date_required")
            .assertIsDisplayed()
            .assertTextEquals("তারিখ সিলেক্ট করুন")
        composeTestRule.onNodeWithTag("manual_prescription_details_dialog").assertIsDisplayed()

        // 2. Enter Date -> Continue -> on Medicines page, clearing date & saving with 0 medicines shows both inline errors
        viewModel.updateDate(LocalDate.now().plusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("manual_details_continue_button").performClick()
        composeTestRule.waitForIdle()

        viewModel.updateDate("")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("add_prescription_save_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("error_date_required").assertIsDisplayed()
        composeTestRule.onNodeWithTag("add_prescription_lazy_column").performScrollToIndex(2)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("error_at_least_one_medicine")
            .assertIsDisplayed()
            .assertTextEquals("কমপক্ষে একটি ওষুধ যোগ করা আবশ্যক")
        assertTrue(prescriptionDao.getAllPrescriptionsWithMedicines().first().isEmpty())

        // 3. Set Date, add medicine, collapse it, then click Save -> auto-expands and shows Name, Type, Slots, Duration errors
        viewModel.updateDate(LocalDate.now().plusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE))
        composeTestRule.onNodeWithTag("add_prescription_add_medicine_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_card_toggle_0").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_card_content_0").assertDoesNotExist()

        composeTestRule.onNodeWithTag("add_prescription_save_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_card_content_0").assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_error_name").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_error_type").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_error_slots").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_error_duration").performScrollTo().assertIsDisplayed()

        // 3. Select Morning slot without Type (so doseUnit is blank) & clear common doseAmount -> shows BOTH common doseAmount and doseUnit errors
        composeTestRule.onNodeWithTag("medicine_form_0_slot_chip_morning").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_amount").performScrollTo().performTextClearance()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("add_prescription_save_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_error_common_dose_amount").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_error_common_dose_unit").performScrollTo().assertIsDisplayed()
        assertTrue(prescriptionDao.getAllPrescriptionsWithMedicines().first().isEmpty())
    }

    @Test
    fun testNewModeSaveSchedulesAlarmsDeterministicIdsShowsToastAndDismisses() = runTest {
        val futureStartDate = LocalDate.now().plusDays(2)
        val futureDateIso = futureStartDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        viewModel.updateDate(futureDateIso)
        var dismissed = false

        composeTestRule.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = viewModel,
                    onDismiss = { dismissed = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("create_manually_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("doctor_name_input").performTextInput("ডা. সাদিয়া")
        composeTestRule.onNodeWithTag("manual_details_continue_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("add_prescription_add_medicine_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_name_input").performScrollTo().performTextInput("Napa Extra")
        composeTestRule.onNodeWithTag("medicine_form_0_type_dropdown").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_type_option_tablet").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_chip_morning").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_chip_night").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_common_dose_amount").performScrollTo().performTextInput("1")
        composeTestRule.onNodeWithTag("medicine_form_0_common_food_rule_dropdown").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_common_food_rule_option_after").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_duration_input").performScrollTo().performTextInput("3")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("add_prescription_save_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 20_000) {
            dismissed || viewModel.saveError.value != null || viewModel.errorMessage.value != null
        }
        ShadowLooper.idleMainLooper()

        assertTrue(dismissed)
        assertEquals(
            "প্রেসক্রিপশন সেভ হয়েছে। 'প্রেসক্রিপশন' ট্যাবে দেখুন।",
            ShadowToast.getTextOfLatestToast()
        )

        val persisted = prescriptionDao.getAllPrescriptionsWithMedicines().first()
        assertEquals(1, persisted.size)
        val savedPres = persisted.first()
        assertEquals(1, savedPres.prescription.versionNumber)
        assertTrue(savedPres.prescription.isLatest)
        assertEquals(savedPres.prescription.id, savedPres.prescription.parentId)

        val schedules = savedPres.medicines.first().doseSchedules.map { it.doseSchedule }
        assertEquals(2, schedules.size)

        // 3 days x 2 slots = 6 reminders & 6 scheduled alarms with deterministic IDs
        val allReminders = reminderRepository.allReminders.first()
        assertEquals(6, allReminders.size)
        val expectedIds = buildSet {
            for (dayOffset in 0 until 3) {
                val dateStr = futureStartDate.plusDays(dayOffset.toLong()).format(DateTimeFormatter.ISO_LOCAL_DATE)
                for (sched in schedules) {
                    add(ReminderIdGenerator.generate(sched.id, dateStr))
                }
            }
        }
        assertEquals(expectedIds, allReminders.map { it.id }.toSet())

        val scheduledAlarmReminderIds = shadowAlarmManager.scheduledAlarms.mapNotNull { alarm ->
            Shadows.shadowOf(alarm.operation).savedIntent.getStringExtra(ReminderConstants.EXTRA_REMINDER_ID)
        }.toSet()
        assertEquals(expectedIds, scheduledAlarmReminderIds)
    }

    @Test
    fun testEditModeCreatesNewVersionCancelsOldAlarmsAndSchedulesNewAlarms() = runTest {
        val futureStartDate = LocalDate.now().plusDays(3)
        val futureDateIso = futureStartDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val v1Id = UUID.randomUUID().toString()
        val v1MedId = UUID.randomUUID().toString()
        val v1SchedId = UUID.randomUUID().toString()

        val v1Pres = PrescriptionEntity(
            id = v1Id,
            parentId = v1Id,
            versionNumber = 1,
            isLatest = true,
            date = futureDateIso,
            doctorName = "ডা. আনোয়ার",
            location = "ঢাকা",
            createdAt = "2026-11-20T08:00:00"
        )
        val v1Med = MedicineEntity(
            id = v1MedId,
            prescriptionId = v1Id,
            name = "Maxpro",
            type = MedicineType.CAPSULE,
            strength = 20.0,
            strengthUnit = "mg",
            durationDays = 2,
            intervalDays = 1,
            foodRule = FoodRule.BEFORE,
            lineageId = v1MedId,
            createdAt = "2026-11-20T08:00:00"
        )
        val v1Sched = DoseScheduleEntity(
            id = v1SchedId,
            medicineId = v1MedId,
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = 1.0,
            doseUnit = "টি",
            foodRule = FoodRule.BEFORE
        )
        prescriptionRepository.saveFullPrescription(v1Pres, listOf(v1Med), listOf(v1Sched))

        val oldReminderIds = (0 until 2).map { dayOffset ->
            val dateStr = futureStartDate.plusDays(dayOffset.toLong()).format(DateTimeFormatter.ISO_LOCAL_DATE)
            val rem = ReminderEntity.createDeterministic(
                doseScheduleId = v1SchedId,
                scheduledDate = dateStr,
                scheduledAt = "${dateStr}T08:00:00",
                status = ReminderStatus.PENDING
            )
            reminderRepository.insertReminder(rem)
            reminderScheduler.scheduleReminder(rem, v1Med.name)
            rem.id
        }
        assertEquals(2, shadowAlarmManager.scheduledAlarms.size)

        var dismissed = false
        composeTestRule.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = viewModel,
                    prescriptionId = v1Id,
                    onDismiss = { dismissed = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Card 0 is auto-expanded on edit load; add NIGHT slot & change duration to 3
        composeTestRule.waitUntil(timeoutMillis = 20_000) {
            composeTestRule.onAllNodesWithTag("medicine_form_card_content_0").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("medicine_form_card_content_0").assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_chip_night").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        // Newly added NIGHT slot inherits v1 common dose (1 টি) & food rule (BEFORE)
        val nightDraft = viewModel.draftPrescription.value.medicines[0].schedules.first { it.slot == DoseSlot.NIGHT }
        assertEquals("1", nightDraft.doseAmount)
        assertEquals("টি", nightDraft.doseUnit)
        assertEquals(FoodRule.BEFORE, nightDraft.foodRule)
        assertFalse(nightDraft.isCustomOverride)
        composeTestRule.onNodeWithTag("medicine_form_0_duration_input").performScrollTo().performTextClearance()
        composeTestRule.onNodeWithTag("medicine_form_0_duration_input").performTextInput("3")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("add_prescription_save_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 20_000) {
            dismissed || viewModel.saveError.value != null || viewModel.errorMessage.value != null
        }
        ShadowLooper.idleMainLooper()

        assertTrue(dismissed)
        assertEquals(
            "প্রেসক্রিপশন আপডেট হয়েছে। 'প্রেসক্রিপশন' ট্যাবে দেখুন।",
            ShadowToast.getTextOfLatestToast()
        )

        val allVersions = prescriptionDao.getPrescriptionVersions(v1Id).first()
        assertEquals(2, allVersions.size)
        val oldV1 = allVersions.first { it.id == v1Id }
        val newV2 = allVersions.first { it.id != v1Id }
        assertFalse(oldV1.isLatest)
        assertTrue(newV2.isLatest)
        assertEquals(2, newV2.versionNumber)
        assertEquals(v1Id, newV2.parentId)

        // Verify stale v1 pending reminders deleted & old alarms cancelled, while new v2 alarms (3 days x 2 slots = 6) are active
        val currentReminders = reminderRepository.allReminders.first()
        assertEquals(6, currentReminders.size)
        assertTrue(oldReminderIds.none { oldId -> currentReminders.any { it.id == oldId } })

        val activeAlarmReminderIds = shadowAlarmManager.scheduledAlarms.mapNotNull { alarm ->
            Shadows.shadowOf(alarm.operation).savedIntent.getStringExtra(ReminderConstants.EXTRA_REMINDER_ID)
        }.toSet()
        assertTrue(oldReminderIds.none { it in activeAlarmReminderIds })
        assertEquals(currentReminders.map { it.id }.toSet(), activeAlarmReminderIds)
    }

    @Test
    fun testLongMedicineNameWrapsAcrossMultipleLinesWithoutTruncation() {
        val longName = "Tab. Preclot AS 75 mg + 75 mg (Clopidogrel Aspirin)"
        viewModel.updateDate("2026-11-25")
        composeTestRule.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = viewModel,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("create_manually_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("manual_details_continue_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("add_prescription_add_medicine_button").performClick()
        composeTestRule.waitForIdle()

        val initialHeight = composeTestRule.onNodeWithTag("medicine_form_0_name_input")
            .fetchSemanticsNode().size.height

        composeTestRule.onNodeWithTag("medicine_form_0_name_input")
            .performScrollTo()
            .performTextInput(longName)
        composeTestRule.waitForIdle()

        val expandedNode = composeTestRule.onNodeWithTag("medicine_form_0_name_input").fetchSemanticsNode()
        val expandedHeight = expandedNode.size.height
        val density = context.resources.displayMetrics.density
        val expandedHeightDp = expandedHeight / density

        assertEquals(longName, viewModel.draftPrescription.value.medicines[0].name)
        composeTestRule.onNodeWithTag("medicine_form_0_name_input")
            .assertIsDisplayed()
            .assertTextContains(longName)
        assertTrue(
            "Expected multi-line name field height ($expandedHeight px) to exceed single-line height ($initialHeight px)",
            expandedHeight > initialHeight
        )
        assertTrue(
            "Expected name field height ($expandedHeightDp dp) to stay within 120.dp",
            expandedHeightDp <= 120.5f
        )

        // Header subtitle also preserves full long medicine name without 1-line ellipsis cutoff
        composeTestRule.onNodeWithTag("medicine_form_card_subtitle_0", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals(longName)
    }

    @Test
    fun testScanAndUploadEntryIsVisibleInListScreen() {
        composeTestRule.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = viewModel,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Scan/upload dashed entry box AND always-available Not Scan-able options are visible on Upload step
        composeTestRule.onNodeWithTag("add_prescription_unified_box")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("not_scannable_card")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("create_manually_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("retry_upload_button").assertIsDisplayed()

        // Tapping Retry Upload opens the sheet with both Camera Scan and Gallery Upload options
        composeTestRule.onNodeWithTag("retry_upload_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("add_prescription_options_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sheet_scan_prescription_option").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sheet_upload_gallery_option").assertIsDisplayed()
    }

    @Test
    fun testPhotoSectionVisibleInExpandedCardAndExistingImagePathKeptAfterEditSave() = runTest {
        Dispatchers.resetMain()
        val futureDateIso = LocalDate.now().plusDays(2).format(DateTimeFormatter.ISO_LOCAL_DATE)
        val v1Id = UUID.randomUUID().toString()
        val v1MedId = UUID.randomUUID().toString()
        val v1SchedId = UUID.randomUUID().toString()
        val existingImageFileName = "existing_med_photo.jpg"

        val v1Pres = PrescriptionEntity(
            id = v1Id,
            parentId = v1Id,
            versionNumber = 1,
            isLatest = true,
            date = futureDateIso,
            doctorName = "ডা. রহমান",
            location = "ঢাকা",
            createdAt = "2026-11-20T08:00:00"
        )
        val v1Med = MedicineEntity(
            id = v1MedId,
            prescriptionId = v1Id,
            name = "Napa",
            type = MedicineType.TABLET,
            strength = 500.0,
            strengthUnit = "mg",
            durationDays = 5,
            intervalDays = 1,
            foodRule = FoodRule.AFTER,
            imagePath = existingImageFileName,
            lineageId = v1MedId,
            createdAt = "2026-11-20T08:00:00"
        )
        val v1Sched = DoseScheduleEntity(
            id = v1SchedId,
            medicineId = v1MedId,
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = 1.0,
            doseUnit = "টি",
            foodRule = FoodRule.AFTER
        )
        prescriptionRepository.saveFullPrescription(v1Pres, listOf(v1Med), listOf(v1Sched))

        var dismissed = false
        composeTestRule.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = viewModel,
                    prescriptionId = v1Id,
                    onDismiss = { dismissed = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.waitUntil(timeoutMillis = 20_000) {
            composeTestRule.onAllNodesWithTag("medicine_form_card_content_0").fetchSemanticsNodes().isNotEmpty()
        }
        // Expanded card with existing imagePath keeps additional info collapsed initially with presence summary
        composeTestRule.onNodeWithTag("medicine_form_card_content_0").assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_additional_info_summary", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("ছবি যোগ করা আছে")
        composeTestRule.onNodeWithTag("medicine_form_0_image_preview_box").assertDoesNotExist()

        // Tap additional info header -> reveals photo header, preview, replace, and remove actions
        composeTestRule.onNodeWithTag("medicine_form_0_additional_info_header")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_header_image")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("ওষুধের ছবি (ঐচ্ছিক)")
        composeTestRule.onNodeWithTag("medicine_form_0_image_preview_box")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_replace_image_button")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_remove_image_button")
            .performScrollTo()
            .assertIsDisplayed()

        // Newly added expanded card without photo keeps additional info collapsed initially; expanding reveals upload action, then delete it
        composeTestRule.onNodeWithTag("add_prescription_add_medicine_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_1_additional_info_header")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_1_header_image")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("ওষুধের ছবি (ঐচ্ছিক)")
        composeTestRule.onNodeWithTag("medicine_form_1_upload_image_button")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_card_delete_1")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        // Re-expand card 0 (additional info remains open via rememberSaveable + draftId), modify note and save in edit mode -> existing imagePath must be kept in V2
        composeTestRule.onNodeWithTag("add_prescription_lazy_column").performScrollToIndex(2)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_card_header_0").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_note_input")
            .performScrollTo()
            .performTextInput("খাবার পরে")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("add_prescription_save_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 20_000) {
            ShadowLooper.idleMainLooper()
            dismissed || viewModel.saveError.value != null || viewModel.errorMessage.value != null
        }

        assertTrue(
            "Save should succeed in edit mode. Error: ${viewModel.errorMessage.value ?: viewModel.saveError.value}",
            dismissed
        )

        val versions = prescriptionDao.getPrescriptionVersions(v1Id).first()
        assertEquals(2, versions.size)
        val latestVersion = versions.first { it.isLatest }
        val latestFull = prescriptionDao.getPrescriptionWithMedicinesById(latestVersion.id)!!
        assertEquals(1, latestFull.medicines.size)
        assertEquals(existingImageFileName, latestFull.medicines.first().medicine.imagePath)
    }

    @Test
    fun testCreateFlowOrderUploadToPopupContinueToAddMedicine() {
        composeTestRule.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = viewModel,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Step 1: Upload step with Not Scan-able options always visible; no popup or Add Medicine button yet
        composeTestRule.onNodeWithTag("create_prescription_upload_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("not_scannable_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("create_manually_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("retry_upload_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("manual_prescription_details_dialog").assertDoesNotExist()
        composeTestRule.onNodeWithTag("add_prescription_add_medicine_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_card_0").assertDoesNotExist()

        // Step 2: Tap Create Manually -> opens popup with Date/Doctor/Location and Continue button
        composeTestRule.onNodeWithTag("create_manually_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("manual_prescription_details_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("manual_details_continue_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("add_prescription_add_medicine_button").assertDoesNotExist()

        // Tapping Continue without Date is blocked with inline Bengali error
        composeTestRule.onNodeWithTag("manual_details_continue_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("error_date_required")
            .assertIsDisplayed()
            .assertTextEquals("তারিখ সিলেক্ট করুন")
        composeTestRule.onNodeWithTag("manual_prescription_details_dialog").assertIsDisplayed()

        // Select date via DatePickerDialog & tap Continue -> moves to Step 3 (Medicines page)
        composeTestRule.onNodeWithTag("prescription_date_click_overlay").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("prescription_date_picker_confirm").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("doctor_name_input").performTextInput("ডা. মাহবুব")
        composeTestRule.onNodeWithTag("manual_details_continue_button").performClick()
        composeTestRule.waitForIdle()

        // Step 3: Popup closed, Add Medicine button visible, 0 medicine cards until user taps Add Medicine
        composeTestRule.onNodeWithTag("manual_prescription_details_dialog").assertDoesNotExist()
        composeTestRule.onNodeWithTag("prescription_details_summary_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("add_prescription_add_medicine_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("add_prescription_empty_medicines_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_card_0").assertDoesNotExist()
        assertEquals(0, viewModel.draftPrescription.value.medicines.size)

        // Tap Add Medicine -> creates first medicine card ("ওষুধ ১")
        composeTestRule.onNodeWithTag("add_prescription_add_medicine_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_card_0").assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_card_title_0", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("ওষুধ ১")
        assertEquals(1, viewModel.draftPrescription.value.medicines.size)

        // Back button returns from Medicines page to Upload step
        composeTestRule.onNodeWithTag("create_prescription_back_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("create_prescription_upload_screen").assertIsDisplayed()
    }

    @Test
    fun blankOcrTextShowsToastAndScrollsNotScannableCardIntoView() {
        val fakeOcrHelper = object : OcrHelper(context) {
            override fun recognizeText(
                imageUri: Uri,
                onSuccess: (String) -> Unit,
                onFailure: (Exception) -> Unit
            ) {
                onSuccess("   ")
            }
        }
        val ocrViewModel = PrescriptionCarouselViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            reminderScheduler = reminderScheduler,
            ocrHelper = fakeOcrHelper
        )

        composeTestRule.setContent {
            MediciTheme {
                Box(modifier = Modifier.size(width = 411.dp, height = 260.dp)) {
                    AddPrescriptionListScreen(
                        viewModel = ocrViewModel,
                        onDismiss = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // On a short viewport, not_scannable_card starts below the fold
        composeTestRule.onNodeWithTag("not_scannable_card").assertIsNotDisplayed()

        // Trigger OCR yielding blank text
        composeTestRule.runOnUiThread {
            ocrViewModel.processOcrImage(Uri.parse("file:///tmp/blank_rx.jpg"))
        }
        composeTestRule.waitUntil(timeoutMillis = 20_000) {
            ShadowLooper.idleMainLooper()
            ocrViewModel.ocrNotScannableScrollEvent.value == 0L
        }
        composeTestRule.waitForIdle()

        assertEquals("ছবিতে কোনো টেক্সট পাওয়া যায়নি", ShadowToast.getTextOfLatestToast())
        assertFalse(ocrViewModel.showOcrReview.value)
        composeTestRule.onNodeWithTag("not_scannable_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("create_manually_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("retry_upload_button").assertIsDisplayed()
    }

    @Test
    fun mlKitExceptionShowsErrorAndScrollsNotScannableCardIntoView() {
        val fakeOcrHelper = object : OcrHelper(context) {
            override fun recognizeText(
                imageUri: Uri,
                onSuccess: (String) -> Unit,
                onFailure: (Exception) -> Unit
            ) {
                onFailure(RuntimeException("ML Kit failed"))
            }
        }
        val ocrViewModel = PrescriptionCarouselViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            reminderScheduler = reminderScheduler,
            ocrHelper = fakeOcrHelper
        )

        composeTestRule.setContent {
            MediciTheme {
                Box(modifier = Modifier.size(width = 411.dp, height = 260.dp)) {
                    AddPrescriptionListScreen(
                        viewModel = ocrViewModel,
                        onDismiss = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("not_scannable_card").assertIsNotDisplayed()

        composeTestRule.runOnUiThread {
            ocrViewModel.processOcrImage(Uri.parse("file:///tmp/error_rx.jpg"))
        }
        composeTestRule.waitUntil(timeoutMillis = 20_000) {
            ShadowLooper.idleMainLooper()
            ocrViewModel.ocrNotScannableScrollEvent.value == 0L && ocrViewModel.errorMessage.value != null
        }
        composeTestRule.waitForIdle()

        assertFalse(ocrViewModel.showOcrReview.value)
        composeTestRule.onNodeWithTag("add_prescription_error_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("not_scannable_card").assertIsDisplayed()
    }

    @Test
    fun nonBlankUnparsedOcrTextStillOpensOcrReviewScreen() {
        val fakeOcrHelper = object : OcrHelper(context) {
            override fun recognizeText(
                imageUri: Uri,
                onSuccess: (String) -> Unit,
                onFailure: (Exception) -> Unit
            ) {
                onSuccess("Chamber header without medicines")
            }
        }
        val ocrViewModel = PrescriptionCarouselViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            reminderScheduler = reminderScheduler,
            ocrHelper = fakeOcrHelper
        )

        composeTestRule.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = ocrViewModel,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.runOnUiThread {
            ocrViewModel.processOcrImage(Uri.parse("file:///tmp/header_only.jpg"))
        }
        composeTestRule.waitForIdle()

        assertTrue(ocrViewModel.showOcrReview.value)
        assertEquals(0L, ocrViewModel.ocrNotScannableScrollEvent.value)
        composeTestRule.onNodeWithTag("ocr_review_empty_card").assertIsDisplayed()
    }

    @Test
    fun addPrescriptionListScreen_customIntervalDialog_handles123ZeroEmptyAndPrefill() {
        viewModel.updateDate("2026-11-25")
        composeTestRule.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = viewModel,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("create_manually_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("manual_details_continue_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("add_prescription_add_medicine_button").performClick()
        composeTestRule.waitForIdle()

        // Default interval is 1 -> dialog starts empty with confirm disabled (medicine.type is null -> administered variant)
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_title")
            .assertIsDisplayed()
            .assertTextEquals("নির্দিষ্ট বিরতি (দিন)")
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_helper")
            .assertIsDisplayed()
            .assertTextEquals("প্রতি কত দিনে একবার গ্রহণ করবেন, সেই সংখ্যা লিখুন")
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_hint")
            .assertIsDisplayed()
            .assertTextEquals("১ = প্রতিদিন, ২ = ২ দিন পরপর, ৩ = ৩ দিন পরপর।")
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_input")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")))
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_confirm").assertIsNotEnabled()

        // 0 -> confirm disabled
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_input").performTextInput("0")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_confirm").assertIsNotEnabled()

        // 3 -> enabled, saves 3, selects custom chip
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_input").performTextReplacement("3")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_confirm")
            .assertIsEnabled()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals(3, viewModel.draftPrescription.value.medicines[0].intervalDays)
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom")
            .assertIsSelected()
            .assertTextEquals("৩ দিন পরপর")
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom_floating_label", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("নির্দিষ্ট বিরতি")

        // Reopen while 3 is saved -> pre-fills "3"
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_input").assertTextEquals("3")

        // Enter 2 -> saves 2, lights "২ দিন পরপর" chip
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_input").performTextReplacement("2")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_confirm").performClick()
        composeTestRule.waitForIdle()
        assertEquals(2, viewModel.draftPrescription.value.medicines[0].intervalDays)
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_2").assertIsSelected()
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom")
            .assertIsNotSelected()
            .assertTextEquals("নির্দিষ্ট বিরতি")
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom_floating_label", useUnmergedTree = true)
            .assertDoesNotExist()

        // Reopen while 2 is saved -> starts empty; enter 1 -> lights "প্রতিদিন" chip
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_input")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")))
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_confirm").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_input").performTextInput("1")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_confirm").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, viewModel.draftPrescription.value.medicines[0].intervalDays)
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_1").assertIsSelected()
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom")
            .assertIsNotSelected()
            .assertTextEquals("নির্দিষ্ট বিরতি")
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom_floating_label", useUnmergedTree = true)
            .assertDoesNotExist()

        // Enter Bengali digit "৫" -> normalizes to 5, saves intervalDays = 5
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_input").performTextInput("৫")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_custom_interval_confirm")
            .assertIsEnabled()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals(5, viewModel.draftPrescription.value.medicines[0].intervalDays)
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom")
            .assertIsSelected()
            .assertTextEquals("৫ দিন পরপর")
        composeTestRule.onNodeWithTag("medicine_form_0_interval_chip_custom_floating_label", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("নির্দিষ্ট বিরতি")
    }

    @Test
    fun testSingleExpandedCardOnAddSwitchCollapseAndDelete() {
        viewModel.updateDate("2026-11-25")
        composeTestRule.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = viewModel,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("create_manually_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("manual_details_continue_button").performClick()
        composeTestRule.waitForIdle()

        // Add Card 0 -> Card 0 expanded
        composeTestRule.onNodeWithTag("add_prescription_add_medicine_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_name_input").performScrollTo().performTextInput("Napa")
        composeTestRule.onNodeWithTag("medicine_form_card_content_0").assertIsDisplayed()

        // Add Card 1 -> Card 1 expanded and Card 0 auto-collapsed
        composeTestRule.onNodeWithTag("add_prescription_add_medicine_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_card_content_1").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_card_content_0").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_1_name_input").performScrollTo().performTextInput("Maxpro")

        // Tap Card 0 header -> Card 0 expands and Card 1 auto-collapses
        composeTestRule.onNodeWithTag("add_prescription_lazy_column").performScrollToIndex(2)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_card_header_0").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_card_content_0").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_card_content_1").assertDoesNotExist()

        // Tap Card 0 header again -> collapses Card 0 (none expanded)
        composeTestRule.onNodeWithTag("add_prescription_lazy_column").performScrollToIndex(2)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_card_header_0").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_card_content_0").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_card_content_1").assertDoesNotExist()

        // Expand Card 1, then delete Card 0 -> Card 1 shifts to index 0 and stays expanded via draftId
        composeTestRule.onNodeWithTag("add_prescription_lazy_column").performScrollToIndex(3)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_card_header_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_card_content_1").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("add_prescription_lazy_column").performScrollToIndex(2)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_card_delete_0").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, viewModel.draftPrescription.value.medicines.size)
        assertEquals("Maxpro", viewModel.draftPrescription.value.medicines[0].name)
        composeTestRule.onNodeWithTag("medicine_form_card_content_0").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun testBatchOcrAddExpandsOnlyFirstNewCard() {
        viewModel.updateDate("2026-11-25")
        composeTestRule.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = viewModel,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Open OCR review with 2 reviewed medicines
        viewModel.openOcrReview()
        viewModel.addEmptyReviewMedicine()
        viewModel.updateReviewMedicine(0, "Napa 500", "1+0+1", FoodRule.AFTER)
        viewModel.addEmptyReviewMedicine()
        viewModel.updateReviewMedicine(1, "Maxpro 20", "1+0+0", FoodRule.BEFORE)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("ocr_review_add_all_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(2, viewModel.draftPrescription.value.medicines.size)
        composeTestRule.onNodeWithTag("medicine_form_card_content_0").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_card_content_1").assertDoesNotExist()
    }

    @Test
    fun testSaveValidationExpandsOnlyFirstInvalidMedicineCard() {
        viewModel.updateDate("2026-11-25")
        composeTestRule.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = viewModel,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("create_manually_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("manual_details_continue_button").performClick()
        composeTestRule.waitForIdle()

        // Add two invalid cards, collapse the active one
        composeTestRule.onNodeWithTag("add_prescription_add_medicine_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("add_prescription_add_medicine_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_card_header_1").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_card_content_0").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_card_content_1").assertDoesNotExist()

        // Save -> only first invalid card (index 0) expands
        composeTestRule.onNodeWithTag("add_prescription_save_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_card_content_0").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_card_content_1").assertDoesNotExist()
    }

    @Test
    fun testSlotTimePickerClampsMorningAndLeavesCustomUnclamped() {
        viewModel.updateDate("2026-11-25")
        composeTestRule.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = viewModel,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("create_manually_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("manual_details_continue_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("add_prescription_add_medicine_button").performClick()
        composeTestRule.waitForIdle()

        // Toggle MORNING slot (collapsed by default in Mode A), expand it, and set an out-of-range time (23:00)
        composeTestRule.onNodeWithTag("medicine_form_0_slot_chip_morning").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_slot_header_morning").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        viewModel.updateScheduleTimeAt(0, DoseSlot.MORNING, "23:00")
        composeTestRule.waitForIdle()

        // Confirming MORNING at 23:00 clamps to 11:00 and displays allowed-range helper
        composeTestRule.onNodeWithTag("medicine_form_0_slot_time_morning").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("time_input_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("time_input_allowed_range").assertIsDisplayed()
        composeTestRule.onNodeWithTag("time_input_confirm_button").performClick()
        composeTestRule.waitForIdle()

        val morningTime = viewModel.draftPrescription.value.medicines[0].schedules
            .first { it.slot == DoseSlot.MORNING }.time
        assertEquals("11:00", morningTime)

        // Toggle CUSTOM slot and confirm an unrestricted late-night time (23:45)
        composeTestRule.onNodeWithTag("medicine_form_0_slot_chip_custom").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        viewModel.updateScheduleTimeAt(0, DoseSlot.CUSTOM, "23:45")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_slot_time_custom").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("time_input_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("time_input_allowed_range").assertDoesNotExist()
        composeTestRule.onNodeWithTag("time_input_confirm_button").performClick()
        composeTestRule.waitForIdle()

        val customTime = viewModel.draftPrescription.value.medicines[0].schedules
            .first { it.slot == DoseSlot.CUSTOM }.time
        assertEquals("23:45", customTime)
    }
}
