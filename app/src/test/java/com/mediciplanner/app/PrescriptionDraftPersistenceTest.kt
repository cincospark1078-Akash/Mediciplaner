package com.mediciplanner.app

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Parcel
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.core.util.OcrHelper
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.notification.ReminderScheduler
import com.mediciplanner.app.ui.screens.home.HomeScreen
import com.mediciplanner.app.ui.screens.prescription.AddPrescriptionListScreen
import com.mediciplanner.app.ui.screens.prescription.PrescriptionCarouselViewModel
import com.mediciplanner.app.ui.screens.prescription.PrescriptionListScreen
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
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class PrescriptionDraftPersistenceTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: MediciDatabase
    private lateinit var prescriptionRepository: PrescriptionRepository
    private lateinit var reminderRepository: ReminderRepository
    private lateinit var reminderScheduler: ReminderScheduler
    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prescriptionRepository = PrescriptionRepository(database.prescriptionDao())
        reminderRepository = ReminderRepository(database.reminderDao())
        reminderScheduler = ReminderScheduler(context)
        File(context.filesDir, "prescription_images").deleteRecursively()
    }

    @After
    fun tearDown() {
        File(context.filesDir, "prescription_images").deleteRecursively()
        Dispatchers.resetMain()
        database.close()
    }

    private fun parcelRoundTrip(handle: SavedStateHandle): SavedStateHandle {
        val rawMap = handle.keys().associateWith { key -> handle.get<Any?>(key) }
        val sourceBundle = Bundle().apply {
            for ((k, v) in rawMap) {
                when (v) {
                    is String -> putString(k, v)
                    is Int -> putInt(k, v)
                    is Boolean -> putBoolean(k, v)
                    is Long -> putLong(k, v)
                }
            }
        }
        val parcel = Parcel.obtain()
        return try {
            parcel.writeBundle(sourceBundle)
            parcel.setDataPosition(0)
            val unparceled = parcel.readBundle(javaClass.classLoader)
            SavedStateHandle.createHandle(unparceled, null)
        } finally {
            parcel.recycle()
        }
    }

    @Test
    fun processDeathMidManualEntryRestoresPartialMedicineDraftAndCurrentScreenStep() {
        val initialHandle = SavedStateHandle()
        val vm1 = PrescriptionCarouselViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            reminderScheduler = reminderScheduler,
            savedStateHandle = initialHandle,
            filesDir = context.filesDir,
            ioDispatcher = testDispatcher
        )

        var activeVm = vm1
        val restorationTester = StateRestorationTester(composeTestRule)
        restorationTester.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = activeVm,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Navigate: Upload -> Manual details popup -> Medicines step
        composeTestRule.onNodeWithTag("create_manually_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("prescription_date_click_overlay").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("prescription_date_picker_confirm").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("doctor_name_input").performTextInput("ডা. আহমেদ")
        composeTestRule.onNodeWithTag("manual_details_continue_button").performClick()
        composeTestRule.waitForIdle()

        // Add first medicine and partially fill name + strength + type
        composeTestRule.onNodeWithTag("add_prescription_add_medicine_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_name_input").performTextInput("Napa")
        composeTestRule.waitForIdle()
        activeVm.updateMedicineTypeAt(0, MedicineType.TABLET)
        activeVm.updateStrengthAt(0, "500")
        composeTestRule.waitForIdle()

        assertTrue(initialHandle.contains(PrescriptionCarouselViewModel.KEY_DRAFT_PRESCRIPTION))
        assertTrue(initialHandle.contains(PrescriptionCarouselViewModel.KEY_DRAFT_MEDICINE))
        assertEquals(0, initialHandle.get<Int>(PrescriptionCarouselViewModel.KEY_SELECTED_MEDICINE_INDEX))

        // Simulate process death: parcel SavedStateHandle and recreate ViewModel + Compose state
        val restoredHandle = parcelRoundTrip(initialHandle)
        val vm2 = PrescriptionCarouselViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            reminderScheduler = reminderScheduler,
            savedStateHandle = restoredHandle,
            filesDir = context.filesDir,
            ioDispatcher = testDispatcher
        )
        activeVm = vm2

        restorationTester.emulateSavedInstanceStateRestore()
        composeTestRule.waitForIdle()

        // Screen returns directly to Medicines step (not Upload step) with partially filled medicine restored
        composeTestRule.onNodeWithTag("create_prescription_upload_screen").assertDoesNotExist()
        composeTestRule.onNodeWithTag("prescription_details_summary_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_card_0").assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_card_content_0").assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_name_input").assertIsDisplayed()

        assertEquals("ডা. আহমেদ", vm2.draftPrescription.value.doctorName)
        assertEquals(1, vm2.draftPrescription.value.medicines.size)
        assertEquals("Napa", vm2.draftPrescription.value.medicines[0].name)
        assertEquals(MedicineType.TABLET, vm2.draftPrescription.value.medicines[0].type)
        assertEquals("500", vm2.draftPrescription.value.medicines[0].strength)
        assertEquals(0, vm2.selectedMedicineIndex.value)
        assertEquals("Napa", vm2.draftMedicine.value.name)
    }

    @Test
    fun processDeathMidOcrReviewReopensOcrReviewScreenWithReviewedMedicines() {
        Dispatchers.resetMain()
        val fakeOcrHelper = object : OcrHelper(context) {
            override fun recognizeText(
                imageUri: Uri,
                onSuccess: (String) -> Unit,
                onFailure: (Exception) -> Unit
            ) {
                onSuccess("1. Napa 500 mg - 1+1+1+1 - 7 days")
            }
        }
        val initialHandle = SavedStateHandle()
        val vm1 = PrescriptionCarouselViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            reminderScheduler = reminderScheduler,
            ocrHelper = fakeOcrHelper,
            savedStateHandle = initialHandle,
            filesDir = context.filesDir,
            ioDispatcher = testDispatcher
        )

        var activeVm = vm1
        val restorationTester = StateRestorationTester(composeTestRule)
        restorationTester.setContent {
            MediciTheme {
                AddPrescriptionListScreen(
                    viewModel = activeVm,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        val scanUri = Uri.parse("file:///tmp/scan_page_1.jpg")
        composeTestRule.runOnUiThread {
            vm1.processOcrImage(scanUri)
        }
        composeTestRule.waitForIdle()

        // User edits food rule and custom time on the OCR review screen before process death
        vm1.updateReviewMedicine(0, "Napa 500 mg", "1+1+1+1", FoodRule.AFTER)
        vm1.updateReviewMedicineCustomTime(0, "16:30")
        composeTestRule.waitForIdle()

        assertTrue(vm1.showOcrReview.value)
        assertEquals(1, vm1.reviewMedicines.value.size)
        assertEquals(true, initialHandle.get<Boolean>(PrescriptionCarouselViewModel.KEY_SHOW_OCR_REVIEW))
        assertEquals(scanUri.toString(), initialHandle.get<String>(PrescriptionCarouselViewModel.KEY_PENDING_OCR_IMAGE_URI))

        // Simulate process death
        val restoredHandle = parcelRoundTrip(initialHandle)
        val vm2 = PrescriptionCarouselViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            reminderScheduler = reminderScheduler,
            ocrHelper = fakeOcrHelper,
            savedStateHandle = restoredHandle,
            filesDir = context.filesDir,
            ioDispatcher = testDispatcher
        )
        activeVm = vm2

        restorationTester.emulateSavedInstanceStateRestore()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("ocr_review_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ocr_review_item_0").assertIsDisplayed()

        assertTrue(vm2.showOcrReview.value)
        assertEquals(scanUri, vm2.pendingOcrImageUri.value)
        assertTrue(vm2.extractedText.value.contains("Napa 500 mg"))
        assertEquals(1, vm2.parsedMedicines.value.size)
        assertEquals(1, vm2.reviewMedicines.value.size)
        assertEquals("Napa 500 mg", vm2.reviewMedicines.value[0].name)
        assertEquals(FoodRule.AFTER, vm2.reviewMedicines.value[0].foodRule)
        assertEquals("16:30", vm2.reviewMedicines.value[0].customTime)
    }

    @Test
    fun prescriptionListAndHomeScreensPreserveInProgressAddScreenFlagAcrossStateRestoration() {
        Dispatchers.resetMain()
        val restorationTester = StateRestorationTester(composeTestRule)

        restorationTester.setContent {
            MediciTheme {
                PrescriptionListScreen()
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("prescription_empty_state_action_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("create_prescription_upload_screen").assertIsDisplayed()

        restorationTester.emulateSavedInstanceStateRestore()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("create_prescription_upload_screen").assertIsDisplayed()
    }

    @Test
    fun homeScreenPreservesNewPrescriptionScreenFlagAcrossStateRestoration() {
        Dispatchers.resetMain()
        val app = context.applicationContext as MediciApplication
        kotlinx.coroutines.runBlocking(Dispatchers.IO) {
            app.database.clearAllTables()
        }
        val restorationTester = StateRestorationTester(composeTestRule)

        restorationTester.setContent {
            MediciTheme {
                HomeScreen(onNavigateToThemePicker = {})
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("empty_state_a_cta", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithTag("empty_state_a_cta").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("create_prescription_upload_screen").assertIsDisplayed()

        restorationTester.emulateSavedInstanceStateRestore()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("create_prescription_upload_screen").assertIsDisplayed()
    }

    @Test
    fun orphanedGalleryImageDeletedOnRestoreAndCancelWhileKeepingReferencedAndSavedImages() = runTest {
        val imagesDir = File(context.filesDir, "prescription_images").apply { mkdirs() }
        val savedRxImage = File(imagesDir, "saved_rx.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }

        // Persist an existing prescription referencing saved_rx.jpg in Room
        val presId = UUID.randomUUID().toString()
        val medId = UUID.randomUUID().toString()
        prescriptionRepository.saveFullPrescription(
            prescription = PrescriptionEntity(
                id = presId,
                parentId = presId,
                versionNumber = 1,
                isLatest = true,
                date = "2026-12-01",
                prescriptionImagePaths = listOf(savedRxImage.name),
                createdAt = "2026-12-01T08:00:00"
            ),
            medicines = listOf(
                MedicineEntity(
                    id = medId,
                    prescriptionId = presId,
                    name = "Napa",
                    type = MedicineType.TABLET,
                    durationDays = 5,
                    foodRule = FoodRule.AFTER,
                    createdAt = "2026-12-01T08:00:00"
                )
            ),
            schedules = listOf(
                DoseScheduleEntity(
                    id = UUID.randomUUID().toString(),
                    medicineId = medId,
                    slot = DoseSlot.MORNING,
                    time = "08:00",
                    doseAmount = 1.0,
                    doseUnit = "টি",
                    foodRule = FoodRule.AFTER
                )
            )
        )

        val initialHandle = SavedStateHandle()
        val vm1 = PrescriptionCarouselViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            reminderScheduler = reminderScheduler,
            savedStateHandle = initialHandle,
            filesDir = context.filesDir,
            ioDispatcher = testDispatcher
        )
        vm1.lastCleanupJob?.join()
        // Simulate gallery upload during active draft + an unreferenced orphan file left on disk
        val draftRxImage = File(imagesDir, "draft_rx.jpg").apply { writeBytes(byteArrayOf(4, 5, 6)) }
        val orphanImage = File(imagesDir, "orphan_abandoned.jpg").apply { writeBytes(byteArrayOf(7, 8, 9)) }
        vm1.addPrescriptionImagePaths(listOf(draftRxImage.name))

        // Simulate process death & ViewModel recreation -> init cleanup runs
        val restoredHandle = parcelRoundTrip(initialHandle)
        val vm2 = PrescriptionCarouselViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            reminderScheduler = reminderScheduler,
            savedStateHandle = restoredHandle,
            filesDir = context.filesDir,
            ioDispatcher = testDispatcher
        )
        vm2.lastCleanupJob?.join()

        assertNotNull(vm2.draftPrescription.value)
        assertFalse("Orphaned image should be deleted on restore", orphanImage.exists())
        assertTrue("Restored draft image should be preserved", draftRxImage.exists())
        assertTrue("Saved prescription image should be preserved", savedRxImage.exists())

        // Explicit cancel abandons draft -> draft_rx.jpg becomes orphaned and is deleted, while saved_rx.jpg remains
        vm2.resetDraft()
        vm2.lastCleanupJob?.join()
        assertFalse("Abandoned draft image should be deleted on cancel", draftRxImage.exists())
        assertTrue("Saved prescription image must still be preserved after cancel", savedRxImage.exists())
    }
}
