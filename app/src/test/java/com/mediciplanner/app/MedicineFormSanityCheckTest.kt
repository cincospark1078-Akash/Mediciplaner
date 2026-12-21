package com.mediciplanner.app

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.ui.screens.prescription.DraftMedicine
import com.mediciplanner.app.ui.screens.prescription.DraftSchedule
import com.mediciplanner.app.ui.screens.prescription.PrescriptionCarouselViewModel
import com.mediciplanner.app.ui.screens.prescription.components.MedicineFormCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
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
class MedicineFormSanityCheckTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun medicineFormCard_showsOneLineHelperTextsForStrengthAndDoseAmount() {
        val med = DraftMedicine(
            name = "Napa",
            type = MedicineType.TABLET,
            schedules = listOf(
                DraftSchedule(
                    slot = DoseSlot.MORNING,
                    doseAmount = "1",
                    doseUnit = "pcs",
                    foodRule = FoodRule.AFTER,
                    isCustomOverride = true
                )
            ),
            durationDays = "7"
        )

        composeTestRule.setContent {
            MediciTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineFormCard(
                        index = 0,
                        medicine = med,
                        isExpanded = true,
                        onToggleExpand = {},
                        onDelete = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_header_name").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_header_type").assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_form_0_name_helper").assertDoesNotExist()

        composeTestRule.onNodeWithTag("medicine_form_0_dose_amount_helper_morning")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals(context.getString(R.string.dose_helper_tablet_capsule))
    }

    @Test
    fun medicineFormCard_showsNonBlockingHighDoseWarningWhenAmountExceeds20AndStillSaves() = runTest {
        val stateHolder = mutableStateOf(
            DraftMedicine(
                name = "Napa",
                type = MedicineType.TABLET,
                schedules = listOf(
                    DraftSchedule(
                        slot = DoseSlot.MORNING,
                        doseAmount = "25",
                        doseUnit = "pcs",
                        foodRule = FoodRule.AFTER,
                        isCustomOverride = true
                    )
                ),
                durationDays = "3"
            )
        )

        composeTestRule.setContent {
            MediciTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineFormCard(
                        index = 0,
                        medicine = stateHolder.value,
                        isExpanded = true,
                        onToggleExpand = {},
                        onDelete = {},
                        showErrors = false
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // High dose warning (>20) is displayed immediately without blocking
        composeTestRule.onNodeWithTag("medicine_form_0_warning_dose_amount_high_morning")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("একবারে এত বেশি ওষুধ (25 pcs)? দয়া করে যাচাই করুন।")

        // Boundary <= 20 hides warning
        stateHolder.value = stateHolder.value.copy(
            schedules = listOf(
                DraftSchedule(
                    slot = DoseSlot.MORNING,
                    doseAmount = "20",
                    doseUnit = "pcs",
                    foodRule = FoodRule.AFTER,
                    isCustomOverride = true
                )
            )
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_warning_dose_amount_high_morning").assertDoesNotExist()

        // Verify saving with >20 pcs is NOT blocked in ViewModel
        val db = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = PrescriptionRepository(db.prescriptionDao())
            val vm = PrescriptionCarouselViewModel(prescriptionRepository = repo)
            vm.updateDate(LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE))
            val idx = vm.addEmptyDraftMedicine()
            vm.updateMedicineNameAt(idx, "Napa")
            vm.updateMedicineTypeAt(idx, MedicineType.TABLET)
            vm.toggleSlotAt(idx, DoseSlot.MORNING)
            vm.updateScheduleDoseAmountAt(idx, DoseSlot.MORNING, "25")
            vm.updateScheduleDoseUnitAt(idx, DoseSlot.MORNING, "pcs")
            vm.updateSlotFoodRuleAt(idx, DoseSlot.MORNING, FoodRule.AFTER)
            vm.updateDurationDaysAt(idx, "3")

            var saved = false
            vm.reviewAndSave(onSuccess = { saved = true }).join()
            assertTrue("High dose sanity warning must remain non-blocking on save", saved)
        } finally {
            db.close()
        }
    }

    @Test
    fun medicineFormCard_showsStockLessThanSingleDoseWarningOnlyWhenStockEnteredAndLessThanDose() {
        val stateHolder = mutableStateOf(
            DraftMedicine(
                name = "Napa",
                type = MedicineType.TABLET,
                schedules = listOf(
                    DraftSchedule(slot = DoseSlot.MORNING, doseAmount = "5", doseUnit = "pcs", foodRule = FoodRule.AFTER)
                ),
                durationDays = "7",
                stockCount = 2
            )
        )

        composeTestRule.setContent {
            MediciTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineFormCard(
                        index = 0,
                        medicine = stateHolder.value,
                        isExpanded = true,
                        onToggleExpand = {},
                        onDelete = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // stock = 2 < single dose = 5 -> shows warning
        composeTestRule.onNodeWithTag("medicine_form_0_stock_dose_mismatch_warning")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("আপনার মজুদ (স্টক) এক ডোজের চেয়ে কম, আবার চেক করুন।")

        // stock = 5 == dose -> warning disappears
        stateHolder.value = stateHolder.value.copy(stockCount = 5)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_stock_dose_mismatch_warning").assertDoesNotExist()

        // stock = 0 (not entered) -> warning disappears
        stateHolder.value = stateHolder.value.copy(stockCount = 0)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_stock_dose_mismatch_warning").assertDoesNotExist()
    }
}
