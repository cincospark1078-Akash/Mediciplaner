package com.mediciplanner.app

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.core.util.StockEscalationLevel
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.repository.OngoingStockEscalationTracker
import com.mediciplanner.app.ui.screens.home.components.MedicineCard
import com.mediciplanner.app.ui.screens.home.components.MedicineDetailBottomSheet
import com.mediciplanner.app.ui.screens.prescription.DraftMedicine
import com.mediciplanner.app.ui.screens.prescription.DraftSchedule
import com.mediciplanner.app.ui.screens.prescription.components.MedicineFormCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class OngoingUiGuidanceStep6Test {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        OngoingStockEscalationTracker.resetForTesting(context)
    }

    @After
    fun tearDown() {
        OngoingStockEscalationTracker.resetForTesting(context)
        Dispatchers.resetMain()
    }

    @Test
    fun ongoingMedicineWithStock_showsBengaliSupplyEstimateOnCardAndForm() {
        val medDaily = MedicineEntity(
            id = "med-ongoing-10d",
            prescriptionId = "pres-1",
            name = "মেটফরমিন",
            type = MedicineType.TABLET,
            durationDays = null,
            intervalDays = 1,
            foodRule = FoodRule.AFTER,
            createdAt = "2026-04-01T08:00:00",
            stockCount = 20,
            initialStock = 30
        )
        val dailySchedules = listOf(
            DoseScheduleEntity("s-1", medDaily.id, DoseSlot.MORNING, "08:00", 1.0, "টি"),
            DoseScheduleEntity("s-2", medDaily.id, DoseSlot.NIGHT, "22:00", 1.0, "টি")
        )

        val medAlternate = MedicineEntity(
            id = "med-ongoing-14d",
            prescriptionId = "pres-1",
            name = "ভিটামিন ডি",
            type = MedicineType.CAPSULE,
            durationDays = null,
            intervalDays = 2,
            foodRule = FoodRule.AFTER,
            createdAt = "2026-04-01T08:00:00",
            stockCount = 7,
            initialStock = 10
        )
        val altSchedule = DoseScheduleEntity("s-alt", medAlternate.id, DoseSlot.MORNING, "09:00", 1.0, "টি")

        val draftWithStock = DraftMedicine(
            name = "অ্যামলোডিপিন",
            type = MedicineType.TABLET,
            schedules = listOf(
                DraftSchedule(
                    slot = DoseSlot.NIGHT,
                    time = "22:00",
                    doseAmount = "1",
                    doseUnit = "টি",
                    foodRule = FoodRule.AFTER
                )
            ),
            durationDays = "",
            stockCount = 20,
            isAsNeeded = false,
            isOngoing = true
        )

        composeTestRule.setContent {
            MediciTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineCard(
                        medicine = medDaily,
                        schedule = dailySchedules.first(),
                        allSchedules = dailySchedules,
                        isTaken = false,
                        slotName = "MORNING",
                        isSlotActive = true
                    )
                    MedicineCard(
                        medicine = medAlternate,
                        schedule = altSchedule,
                        allSchedules = listOf(altSchedule),
                        isTaken = false,
                        slotName = "MORNING",
                        isSlotActive = true
                    )
                    MedicineFormCard(
                        index = 0,
                        medicine = draftWithStock,
                        isExpanded = true,
                        onToggleExpand = {},
                        onDelete = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()

        composeTestRule
            .onNodeWithTag("medicine_card_ongoing_estimate_${medDaily.id}", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("আপনার মজুত অনুযায়ী আনুমানিক ১০ দিন পর্যন্ত চলবে।")
        composeTestRule
            .onNodeWithTag("medicine_card_ongoing_fallback_notice_${medDaily.id}", useUnmergedTree = true)
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithTag("medicine_card_refill_needed_${medDaily.id}", useUnmergedTree = true)
            .assertDoesNotExist()

        composeTestRule
            .onNodeWithTag("medicine_card_ongoing_estimate_${medAlternate.id}", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("আপনার মজুত অনুযায়ী আনুমানিক ১৪ দিন পর্যন্ত চলবে।")

        composeTestRule
            .onNodeWithTag("medicine_form_0_ongoing_info")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals(context.getString(R.string.ongoing_info))
        composeTestRule
            .onNodeWithTag("medicine_form_0_ongoing_stock_guidance", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("আপনার মজুত অনুযায়ী আনুমানিক ২০ দিন পর্যন্ত চলবে।")
    }

    @Test
    fun ongoingMedicineWithLowStock_showsEstimateAndLowStockWarningInDetailSheet() {
        val medLowOngoing = MedicineEntity(
            id = "med-ongoing-3d",
            prescriptionId = "pres-1",
            name = "মেটফরমিন",
            type = MedicineType.TABLET,
            durationDays = null,
            intervalDays = 1,
            foodRule = FoodRule.AFTER,
            createdAt = "2026-04-01T08:00:00",
            stockCount = 6,
            initialStock = 30
        )
        val lowSchedules = listOf(
            DoseScheduleEntity("s-1", medLowOngoing.id, DoseSlot.MORNING, "08:00", 1.0, "টি"),
            DoseScheduleEntity("s-2", medLowOngoing.id, DoseSlot.NIGHT, "22:00", 1.0, "টি")
        )

        composeTestRule.setContent {
            MediciTheme {
                MedicineDetailBottomSheet(
                    medicine = medLowOngoing,
                    schedules = lowSchedules,
                    isReadOnly = true,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule
            .onNodeWithTag("medicine_detail_ongoing_estimate", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("আপনার মজুত অনুযায়ী আনুমানিক ৩ দিন পর্যন্ত চলবে।")
        composeTestRule
            .onNodeWithTag("medicine_detail_ongoing_low_stock", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("প্রায় ৩ দিনের স্টক • রিফিল করুন")
        composeTestRule
            .onNodeWithTag("medicine_detail_ongoing_fallback_notice", useUnmergedTree = true)
            .assertDoesNotExist()
    }

    @Test
    fun ongoingMedicineWithZeroOrSubDayStock_showsFallbackNoticeAndEscalationOnCardAndForm() {
        val medNoStock = MedicineEntity(
            id = "med-no-stock",
            prescriptionId = "pres-2",
            name = "অ্যাটরভাস্টেটিন",
            type = MedicineType.TABLET,
            durationDays = null,
            intervalDays = 1,
            foodRule = FoodRule.AFTER,
            createdAt = "2026-04-01T08:00:00",
            stockCount = 0,
            initialStock = 0
        )
        val noStockSched = DoseScheduleEntity("s-ns", medNoStock.id, DoseSlot.NIGHT, "22:00", 1.0, "টি")

        val medUrgentEscalated = medNoStock.copy(id = "med-urgent-fallback", name = "লসারটান")
        val urgentSched = DoseScheduleEntity("s-uf", medUrgentEscalated.id, DoseSlot.MORNING, "08:00", 1.0, "টি")
        repeat(3) {
            OngoingStockEscalationTracker.recordFallbackCycle(medUrgentEscalated.id, context)
        }
        assertEquals(
            StockEscalationLevel.URGENT_PROMPT,
            OngoingStockEscalationTracker.getEscalationLevel(medUrgentEscalated.id, context)
        )

        val medSubDay = medNoStock.copy(
            id = "med-sub-day",
            name = "প্যান্টোপ্রাজল",
            stockCount = 1,
            initialStock = 10
        )
        val subDaySched = DoseScheduleEntity("s-sd", medSubDay.id, DoseSlot.MORNING, "07:00", 2.0, "টি")

        val draftEmptyStock = DraftMedicine(
            name = "অ্যামলোডিপিন",
            type = MedicineType.TABLET,
            schedules = listOf(
                DraftSchedule(
                    slot = DoseSlot.MORNING,
                    time = "08:00",
                    doseAmount = "1",
                    doseUnit = "টি",
                    foodRule = FoodRule.AFTER
                )
            ),
            durationDays = "",
            stockCount = 0,
            isAsNeeded = false,
            isOngoing = true
        )

        composeTestRule.setContent {
            MediciTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineCard(
                        medicine = medNoStock,
                        schedule = noStockSched,
                        allSchedules = listOf(noStockSched),
                        isTaken = false,
                        slotName = "NIGHT",
                        isSlotActive = true
                    )
                    MedicineCard(
                        medicine = medUrgentEscalated,
                        schedule = urgentSched,
                        allSchedules = listOf(urgentSched),
                        isTaken = false,
                        slotName = "MORNING",
                        isSlotActive = true
                    )
                    MedicineCard(
                        medicine = medSubDay,
                        schedule = subDaySched,
                        allSchedules = listOf(subDaySched),
                        isTaken = false,
                        slotName = "MORNING",
                        isSlotActive = true
                    )
                    MedicineFormCard(
                        index = 0,
                        medicine = draftEmptyStock,
                        isExpanded = true,
                        onToggleExpand = {},
                        onDelete = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()

        composeTestRule
            .onNodeWithTag("medicine_card_ongoing_fallback_notice_${medNoStock.id}", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("স্টক যোগ করুন, নাহলে মাত্র ৭ দিনের রিমাইন্ডার পাবেন।")
        composeTestRule
            .onNodeWithTag("medicine_card_ongoing_estimate_${medNoStock.id}", useUnmergedTree = true)
            .assertDoesNotExist()

        composeTestRule
            .onNodeWithTag("medicine_card_stock_escalation_${medUrgentEscalated.id}", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals(context.getString(R.string.stock_add_nudge_urgent))
        composeTestRule
            .onNodeWithTag("medicine_card_ongoing_fallback_notice_${medUrgentEscalated.id}", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("স্টক যোগ করুন, নাহলে মাত্র ৭ দিনের রিমাইন্ডার পাবেন।")

        composeTestRule
            .onNodeWithTag("medicine_card_ongoing_fallback_notice_${medSubDay.id}", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("স্টক যোগ করুন, নাহলে মাত্র ৭ দিনের রিমাইন্ডার পাবেন।")
        composeTestRule
            .onNodeWithTag("medicine_card_ongoing_below_one_day_${medSubDay.id}", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals(context.getString(R.string.ongoing_stock_below_one_day))

        composeTestRule
            .onNodeWithTag("medicine_form_0_ongoing_stock_guidance", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("স্টক যোগ করুন, নাহলে মাত্র ৭ দিনের রিমাইন্ডার পাবেন।")
    }

    @Test
    fun ongoingMedicineWithZeroStock_showsFallbackAndEscalationInDetailSheet() {
        val medUrgentEscalated = MedicineEntity(
            id = "med-urgent-detail",
            prescriptionId = "pres-2",
            name = "লসারটান",
            type = MedicineType.TABLET,
            durationDays = null,
            intervalDays = 1,
            foodRule = FoodRule.AFTER,
            createdAt = "2026-04-01T08:00:00",
            stockCount = 0,
            initialStock = 0
        )
        val urgentSched = DoseScheduleEntity("s-uf", medUrgentEscalated.id, DoseSlot.MORNING, "08:00", 1.0, "টি")
        repeat(3) {
            OngoingStockEscalationTracker.recordFallbackCycle(medUrgentEscalated.id, context)
        }

        composeTestRule.setContent {
            MediciTheme {
                MedicineDetailBottomSheet(
                    medicine = medUrgentEscalated,
                    schedules = listOf(urgentSched),
                    isReadOnly = true,
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule
            .onNodeWithTag("medicine_detail_stock_escalation", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals(context.getString(R.string.stock_add_nudge_urgent))
        composeTestRule
            .onNodeWithTag("medicine_detail_ongoing_fallback_notice", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("স্টক যোগ করুন, নাহলে মাত্র ৭ দিনের রিমাইন্ডার পাবেন।")
    }

    @Test
    fun fixedDurationAndAsNeededMedicines_doNotShowOngoingEstimateOrFallbackNotice() {
        val fixedMed = MedicineEntity(
            id = "med-fixed-7d",
            prescriptionId = "pres-3",
            name = "অ্যামোক্সিসিলিন",
            type = MedicineType.CAPSULE,
            durationDays = 7,
            intervalDays = 1,
            foodRule = FoodRule.AFTER,
            createdAt = "2026-04-01T08:00:00",
            stockCount = 21,
            initialStock = 21
        )
        val fixedSched = DoseScheduleEntity("s-fx", fixedMed.id, DoseSlot.MORNING, "08:00", 1.0, "টি")

        val prnMed = MedicineEntity(
            id = "med-prn",
            prescriptionId = "pres-3",
            name = "নাপা এক্সট্রা",
            type = MedicineType.TABLET,
            durationDays = null,
            intervalDays = 1,
            foodRule = FoodRule.AFTER,
            createdAt = "2026-04-01T08:00:00",
            stockCount = 0,
            initialStock = 0,
            isAsNeeded = true
        )

        composeTestRule.setContent {
            MediciTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineCard(
                        medicine = fixedMed,
                        schedule = fixedSched,
                        allSchedules = listOf(fixedSched),
                        isTaken = false,
                        slotName = "MORNING",
                        isSlotActive = true
                    )
                    MedicineCard(
                        medicine = prnMed,
                        schedule = null,
                        allSchedules = emptyList(),
                        isTaken = false
                    )
                    MedicineDetailBottomSheet(
                        medicine = fixedMed,
                        schedules = listOf(fixedSched),
                        isReadOnly = true,
                        onDismiss = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()

        composeTestRule
            .onNodeWithTag("medicine_card_ongoing_estimate_${fixedMed.id}", useUnmergedTree = true)
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithTag("medicine_card_ongoing_fallback_notice_${fixedMed.id}", useUnmergedTree = true)
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithTag("medicine_card_ongoing_estimate_${prnMed.id}", useUnmergedTree = true)
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithTag("medicine_card_ongoing_fallback_notice_${prnMed.id}", useUnmergedTree = true)
            .assertDoesNotExist()

        composeTestRule.onNodeWithText("৭ দিন").performScrollTo().assertIsDisplayed()
        composeTestRule
            .onNodeWithTag("medicine_detail_ongoing_estimate", useUnmergedTree = true)
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithTag("medicine_detail_ongoing_fallback_notice", useUnmergedTree = true)
            .assertDoesNotExist()
    }

    @Test
    fun ongoingSyrupInTsp_showsConvertedMlDaysRemainingOnCardAndDetailSheet() {
        val syrupMed = MedicineEntity(
            id = "med-ongoing-syrup-tsp",
            prescriptionId = "pres-4",
            name = "নাপা সিরাপ",
            type = MedicineType.SYRUP,
            durationDays = null,
            intervalDays = 1,
            foodRule = FoodRule.AFTER,
            createdAt = "2026-04-01T08:00:00",
            stockCount = 40, // 40 mL
            initialStock = 100
        )
        // 2 tsp/day = 10 mL/day -> 40 mL / 10 mL/day = 4 days (triggers low stock too)
        val tspSchedules = listOf(
            DoseScheduleEntity("s-s1", syrupMed.id, DoseSlot.MORNING, "08:00", 1.0, "tsp"),
            DoseScheduleEntity("s-s2", syrupMed.id, DoseSlot.NIGHT, "20:00", 1.0, "tsp")
        )

        composeTestRule.setContent {
            MediciTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineCard(
                        medicine = syrupMed,
                        schedule = tspSchedules.first(),
                        allSchedules = tspSchedules,
                        isTaken = false,
                        slotName = "MORNING",
                        isSlotActive = true
                    )
                    MedicineDetailBottomSheet(
                        medicine = syrupMed,
                        schedules = tspSchedules,
                        isReadOnly = true,
                        onDismiss = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()

        composeTestRule
            .onNodeWithTag("medicine_card_ongoing_estimate_${syrupMed.id}", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("আপনার মজুত অনুযায়ী আনুমানিক ৪ দিন পর্যন্ত চলবে।")
        composeTestRule
            .onNodeWithTag("medicine_detail_ongoing_estimate", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("আপনার মজুত অনুযায়ী আনুমানিক ৪ দিন পর্যন্ত চলবে।")
        composeTestRule
            .onNodeWithTag("medicine_detail_ongoing_low_stock", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("প্রায় ৪ দিনের স্টক • রিফিল করুন")
    }
}
