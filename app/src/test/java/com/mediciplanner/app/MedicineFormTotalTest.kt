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
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.ui.screens.prescription.DraftMedicine
import com.mediciplanner.app.ui.screens.prescription.DraftSchedule
import com.mediciplanner.app.ui.screens.prescription.computeTotalMedicineQuantity
import com.mediciplanner.app.ui.screens.prescription.computeTotalMedicineSummary
import com.mediciplanner.app.ui.screens.prescription.components.MedicineFormCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class MedicineFormTotalTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
    }

    // (ক) computeTotalMedicineQuantity unit tests
    @Test
    fun testComputeTotalMedicineQuantityDailyAndIntervalAndFractionAndTspAndNulls() {
        // 1+0+1 (1 pcs each), 7 days -> (14.0, "pcs")
        val dailySchedules = listOf(
            DraftSchedule(slot = DoseSlot.MORNING, doseAmount = "1", doseUnit = "pcs"),
            DraftSchedule(slot = DoseSlot.NIGHT, doseAmount = "1", doseUnit = "pcs")
        )
        val dailyResult = computeTotalMedicineQuantity(duration = 7, interval = 1, schedules = dailySchedules)
        assertNotNull(dailyResult)
        assertEquals(14.0, dailyResult!!.first, 1e-6)
        assertEquals("pcs", dailyResult.second)

        // Every 2 days for 10 days -> ceil(10 / 2) = 5 active days -> 5 * 2 = 10.0
        val intervalResult = computeTotalMedicineQuantity(duration = 10, interval = 2, schedules = dailySchedules)
        assertNotNull(intervalResult)
        assertEquals(10.0, intervalResult!!.first, 1e-6)
        assertEquals("pcs", intervalResult.second)

        // Fractional 0.5 dose, 7 days -> 3.5
        val fractionalSchedules = listOf(
            DraftSchedule(slot = DoseSlot.MORNING, doseAmount = "0.5", doseUnit = "টি")
        )
        val fractionalResult = computeTotalMedicineQuantity(duration = 7, interval = 1, schedules = fractionalSchedules)
        assertNotNull(fractionalResult)
        assertEquals(3.5, fractionalResult!!.first, 1e-6)
        assertEquals("টি", fractionalResult.second)

        // tsp -> mL conversion (2 tsp * 5 mL = 10 mL per dose, 2 doses/day, 5 days = 100.0)
        val tspSchedules = listOf(
            DraftSchedule(slot = DoseSlot.MORNING, doseAmount = "2", doseUnit = "tsp"),
            DraftSchedule(slot = DoseSlot.NIGHT, doseAmount = "2", doseUnit = "tsp")
        )
        val tspResult = computeTotalMedicineQuantity(duration = 5, interval = 1, schedules = tspSchedules)
        assertNotNull(tspResult)
        assertEquals(100.0, tspResult!!.first, 1e-6)
        assertEquals("mL", tspResult.second)

        // Empty schedules or duration 0 -> null
        assertNull(computeTotalMedicineQuantity(duration = 7, interval = 1, schedules = emptyList()))
        assertNull(computeTotalMedicineQuantity(duration = 0, interval = 1, schedules = dailySchedules))
        assertNull(computeTotalMedicineQuantity(duration = -3, interval = 1, schedules = dailySchedules))
    }

    // (খ) computeTotalMedicineSummary preserves exact previous string outputs
    @Test
    fun testComputeTotalMedicineSummaryPreservesLegacyFormatting() {
        val pcsSchedules = listOf(
            DraftSchedule(slot = DoseSlot.MORNING, doseAmount = "1", doseUnit = "pcs"),
            DraftSchedule(slot = DoseSlot.NIGHT, doseAmount = "1", doseUnit = "pcs")
        )
        assertEquals(
            "মোট ওষুধ লাগবে: 14 টি",
            computeTotalMedicineSummary(duration = 7, interval = 1, schedules = pcsSchedules)
        )

        val mlSchedules = listOf(
            DraftSchedule(slot = DoseSlot.MORNING, doseAmount = "1", doseUnit = "tsp"),
            DraftSchedule(slot = DoseSlot.NIGHT, doseAmount = "5", doseUnit = "mL")
        )
        assertEquals(
            "আনুমানিক: 50 mL",
            computeTotalMedicineSummary(duration = 5, interval = 1, schedules = mlSchedules)
        )

        val puffSchedules = listOf(
            DraftSchedule(slot = DoseSlot.MORNING, doseAmount = "2", doseUnit = "puff")
        )
        assertEquals(
            "মোট: 14 puff",
            computeTotalMedicineSummary(duration = 7, interval = 1, schedules = puffSchedules)
        )
    }

    // (গ) Compose: total box shown when duration & slots provided, hidden otherwise
    @Test
    fun testTotalSummaryBoxVisibilityDependsOnDurationAndSchedules() {
        val medWithoutDuration = DraftMedicine(
            name = "Napa",
            type = MedicineType.TABLET,
            schedules = listOf(
                DraftSchedule(slot = DoseSlot.MORNING, doseAmount = "1", doseUnit = "pcs")
            ),
            durationDays = ""
        )

        composeTestRule.setContent {
            MediciTheme {
                var medicine by remember { mutableStateOf(medWithoutDuration) }
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineFormCard(
                        index = 0,
                        medicine = medicine,
                        isExpanded = true,
                        onToggleExpand = {},
                        onDelete = {},
                        onDurationChanged = { medicine = medicine.copy(durationDays = it) },
                        onStockChanged = { medicine = medicine.copy(stockCount = it) }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // No duration -> total summary does not exist
        composeTestRule.onNodeWithTag("medicine_form_0_total_summary").assertDoesNotExist()

        // Click increment duration -> duration becomes "1" -> total summary appears
        composeTestRule.onNodeWithTag("medicine_form_0_duration_increment")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_total_summary")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("মোট ওষুধ লাগবে: 1 টি", includeEditableText = false)
    }

    @Test
    fun testTotalSummaryBoxHiddenWhenSchedulesEmpty() {
        val medWithoutSlots = DraftMedicine(
            name = "Napa",
            type = MedicineType.TABLET,
            schedules = emptyList(),
            durationDays = "7"
        )

        composeTestRule.setContent {
            MediciTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineFormCard(
                        index = 0,
                        medicine = medWithoutSlots,
                        isExpanded = true,
                        onToggleExpand = {},
                        onDelete = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_total_summary").assertDoesNotExist()
    }

    // (ঘ) Compose: shortfall shown when 0 < stock < total for pcs/টি; hidden when stock >= total, stock == 0, or mL/drop
    @Test
    fun testStockShortfallVisibilityAndFormatting() {
        val baseSchedules = listOf(
            DraftSchedule(slot = DoseSlot.MORNING, doseAmount = "1", doseUnit = "pcs"),
            DraftSchedule(slot = DoseSlot.NIGHT, doseAmount = "1", doseUnit = "pcs")
        )
        val initialMed = DraftMedicine(
            name = "Napa",
            type = MedicineType.TABLET,
            schedules = baseSchedules,
            durationDays = "7", // total = 14 pcs
            stockCount = 10
        )

        val stateHolder = mutableStateOf(initialMed)

        composeTestRule.setContent {
            MediciTheme {
                val medicine = stateHolder.value
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineFormCard(
                        index = 0,
                        medicine = medicine,
                        isExpanded = true,
                        onToggleExpand = {},
                        onDelete = {},
                        onDurationChanged = { stateHolder.value = medicine.copy(durationDays = it) },
                        onStockChanged = { stateHolder.value = medicine.copy(stockCount = it) }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // stock = 10 < 14 -> "আরও ৪ টি দরকার"
        composeTestRule.onNodeWithTag("medicine_form_0_stock_shortfall")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("আরও ৪ টি দরকার")

        // stock == total (14) -> hidden
        stateHolder.value = initialMed.copy(stockCount = 14)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_stock_shortfall").assertDoesNotExist()

        // stock > total (20) -> hidden
        stateHolder.value = initialMed.copy(stockCount = 20)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_stock_shortfall").assertDoesNotExist()

        // stock == 0 -> hidden
        stateHolder.value = initialMed.copy(stockCount = 0)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_stock_shortfall").assertDoesNotExist()

        // Fractional shortfall: 0.5 * 7 = 3.5, stock = 1 -> "আরও ২.৫ টি দরকার"
        stateHolder.value = initialMed.copy(
            schedules = listOf(DraftSchedule(slot = DoseSlot.MORNING, doseAmount = "0.5", doseUnit = "টি")),
            durationDays = "7",
            stockCount = 1
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_stock_shortfall")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("আরও ২.৫ টি দরকার")

        // Matching non-pcs unit (SYRUP + mL): 35 mL - 10 mL -> "আরও ২৫ mL দরকার"
        stateHolder.value = initialMed.copy(
            type = MedicineType.SYRUP,
            schedules = listOf(DraftSchedule(slot = DoseSlot.MORNING, doseAmount = "5", doseUnit = "mL")),
            durationDays = "7", // 35 mL
            stockCount = 10
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_total_summary").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_stock_shortfall")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("আরও ২৫ mL দরকার")

        // Mismatched non-pcs unit (DROPS stock is in drops, dose entered in mL): hidden
        stateHolder.value = initialMed.copy(
            type = MedicineType.DROPS,
            schedules = listOf(DraftSchedule(slot = DoseSlot.MORNING, doseAmount = "1", doseUnit = "mL")),
            durationDays = "7",
            stockCount = 2
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_total_summary").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("medicine_form_0_stock_shortfall").assertDoesNotExist()
    }

    // (ঙ) Compose: duration and stock increment/decrement buttons change values and clamp properly
    @Test
    fun testDurationAndStockSteppersUpdateValuesAndClampAtMinimums() {
        val stateHolder = mutableStateOf(
            DraftMedicine(
                name = "Seclo",
                type = MedicineType.CAPSULE,
                schedules = listOf(DraftSchedule(slot = DoseSlot.MORNING, doseAmount = "1", doseUnit = "pcs")),
                durationDays = "2",
                stockCount = 1
            )
        )

        composeTestRule.setContent {
            MediciTheme {
                val medicine = stateHolder.value
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineFormCard(
                        index = 0,
                        medicine = medicine,
                        isExpanded = true,
                        onToggleExpand = {},
                        onDelete = {},
                        onDurationChanged = { stateHolder.value = medicine.copy(durationDays = it) },
                        onStockChanged = { stateHolder.value = medicine.copy(stockCount = it) }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Duration increment: 2 -> 3
        composeTestRule.onNodeWithTag("medicine_form_0_duration_increment")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals("3", stateHolder.value.durationDays)

        // Duration decrement: 3 -> 2 -> 1 -> stays 1
        composeTestRule.onNodeWithTag("medicine_form_0_duration_decrement")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals("2", stateHolder.value.durationDays)

        composeTestRule.onNodeWithTag("medicine_form_0_duration_decrement").performClick()
        composeTestRule.waitForIdle()
        assertEquals("1", stateHolder.value.durationDays)

        composeTestRule.onNodeWithTag("medicine_form_0_duration_decrement").performClick()
        composeTestRule.waitForIdle()
        assertEquals("1", stateHolder.value.durationDays)

        // Stock increment: 1 -> 2
        composeTestRule.onNodeWithTag("medicine_form_0_stock_increment")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals(2, stateHolder.value.stockCount)

        // Stock decrement: 2 -> 1 -> 0 -> never goes below 0
        composeTestRule.onNodeWithTag("medicine_form_0_stock_decrement")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, stateHolder.value.stockCount)

        composeTestRule.onNodeWithTag("medicine_form_0_stock_decrement").performClick()
        composeTestRule.waitForIdle()
        assertEquals(0, stateHolder.value.stockCount)

        composeTestRule.onNodeWithTag("medicine_form_0_stock_decrement").performClick()
        composeTestRule.waitForIdle()
        assertEquals(0, stateHolder.value.stockCount)

        // Verify contentDescriptions exist
        assertEquals(2, composeTestRule.onAllNodes(
            androidx.compose.ui.test.hasContentDescription(context.getString(R.string.duration_increment))
        ).fetchSemanticsNodes().size)
        assertEquals(2, composeTestRule.onAllNodes(
            androidx.compose.ui.test.hasContentDescription(context.getString(R.string.duration_decrement))
        ).fetchSemanticsNodes().size)
    }

    @Test
    fun syrupDosedInTsp_totalNeedAndOngoingDaysRemainingConvertTspToMl() {
        val tspSchedules = listOf(
            DraftSchedule(slot = DoseSlot.MORNING, time = "08:00", doseAmount = "1", doseUnit = "tsp"),
            DraftSchedule(slot = DoseSlot.NIGHT, time = "20:00", doseAmount = "1", doseUnit = "tsp")
        )

        // 1) Finite duration total-need: 2 tsp/day * 5 mL/tsp * 7 days = 70 mL
        val totalPair = computeTotalMedicineQuantity(duration = 7, interval = 1, schedules = tspSchedules)
        assertNotNull(totalPair)
        assertEquals(70.0, totalPair!!.first, 1e-6)
        assertEquals("আনুমানিক: 70 mL", computeTotalMedicineSummary(duration = 7, interval = 1, schedules = tspSchedules))

        // 2) UI check on MedicineFormCard: fixed duration -> 70 mL summary; ongoing with 100 mL stock -> 10 days (not 50)
        val stateHolder = mutableStateOf(
            DraftMedicine(
                name = "নাপা সিরাপ",
                type = MedicineType.SYRUP,
                schedules = tspSchedules,
                durationDays = "7",
                stockCount = 100,
                isOngoing = false
            )
        )

        composeTestRule.setContent {
            MediciTheme {
                val medicine = stateHolder.value
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineFormCard(
                        index = 0,
                        medicine = medicine,
                        isExpanded = true,
                        onToggleExpand = {},
                        onDelete = {},
                        onDurationChanged = { stateHolder.value = medicine.copy(durationDays = it) },
                        onStockChanged = { stateHolder.value = medicine.copy(stockCount = it) }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_total_summary")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("আনুমানিক: 70 mL", includeEditableText = false)

        // Switch to ongoing with 100 mL stock and 2 tsp/day (= 10 mL/day) -> 10 days remaining
        stateHolder.value = stateHolder.value.copy(durationDays = "", isOngoing = true)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_ongoing_stock_guidance", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("আপনার মজুত অনুযায়ী আনুমানিক ১০ দিন পর্যন্ত চলবে।")
    }
}
