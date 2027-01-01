package com.mediciplanner.app

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.core.theme.NeutralTextSecondary
import com.mediciplanner.app.core.theme.NeutralThemeTokens
import com.mediciplanner.app.core.theme.accessibleSemanticAccent
import com.mediciplanner.app.core.theme.WarningAmber
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.dao.PrescriptionDao
import com.mediciplanner.app.data.local.dao.ReminderDao
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.local.entity.ReminderEntity
import com.mediciplanner.app.data.local.entity.ReminderStatus
import com.mediciplanner.app.data.preferences.ThemePreferences
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.ui.screens.home.HomeViewModel
import com.mediciplanner.app.ui.screens.home.components.MedicineCard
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
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class StockVisibilityAndShortfallTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: MediciDatabase
    private lateinit var prescriptionDao: PrescriptionDao
    private lateinit var reminderDao: ReminderDao
    private lateinit var prescriptionRepository: PrescriptionRepository
    private lateinit var reminderRepository: ReminderRepository
    private lateinit var themePreferences: ThemePreferences
    private val activeViewModels = mutableListOf<androidx.lifecycle.ViewModel>()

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
        themePreferences = ThemePreferences(context)
    }

    @After
    fun tearDown() = runBlocking {
        activeViewModels.forEach { vm ->
            vm.viewModelScope.coroutineContext[Job]?.cancelAndJoin()
        }
        activeViewModels.clear()
        Dispatchers.resetMain()
        database.close()
    }

    private fun sampleMedicineAndSchedule(
        id: String,
        stockCount: Int,
        initialStock: Int,
        isAsNeeded: Boolean = false
    ): Pair<MedicineEntity, DoseScheduleEntity> {
        val medicine = MedicineEntity(
            id = id,
            prescriptionId = "pres-$id",
            name = "নাপা",
            type = MedicineType.TABLET,
            strength = 500.0,
            strengthUnit = "mg",
            durationDays = 7,
            foodRule = FoodRule.AFTER,
            createdAt = "2026-12-04T08:00:00",
            stockCount = stockCount,
            initialStock = initialStock,
            isAsNeeded = isAsNeeded
        )
        val schedule = DoseScheduleEntity(
            id = "sched-$id",
            medicineId = id,
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = 1.0,
            doseUnit = "টি",
            foodRule = FoodRule.AFTER
        )
        return medicine to schedule
    }

    private suspend fun seedTodayDose(
        medicineName: String,
        stockCount: Int,
        initialStock: Int,
        doseAmount: Double
    ): Triple<String, String, String> {
        val today = LocalDate.now()
        val todayIso = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val nowIso = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        val prescId = UUID.randomUUID().toString()
        val medId = UUID.randomUUID().toString()
        val schedId = UUID.randomUUID().toString()

        val prescription = PrescriptionEntity(
            id = prescId,
            date = todayIso,
            doctorName = "ডা. করিম",
            createdAt = nowIso
        )
        val medicine = MedicineEntity(
            id = medId,
            prescriptionId = prescId,
            name = medicineName,
            type = MedicineType.TABLET,
            strength = 500.0,
            strengthUnit = "mg",
            durationDays = 7,
            foodRule = FoodRule.AFTER,
            createdAt = nowIso,
            stockCount = stockCount,
            initialStock = initialStock
        )
        val schedule = DoseScheduleEntity(
            id = schedId,
            medicineId = medId,
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = doseAmount,
            doseUnit = "টি",
            foodRule = FoodRule.AFTER
        )
        prescriptionRepository.saveFullPrescription(
            prescription = prescription,
            medicines = listOf(medicine),
            schedules = listOf(schedule)
        )
        return Triple(prescId, medId, schedId)
    }

    // (ক) initialStock > 0, stockCount = ০: "স্টক শেষ" chip দেখায়, normal/low chip নয়।
    @Test
    fun medicineCard_whenInitialStockPositiveAndStockZero_showsDepletedWarningChip() {
        val (medicine, schedule) = sampleMedicineAndSchedule(
            id = "med-depleted",
            stockCount = 0,
            initialStock = 10
        )

        composeTestRule.setContent {
            MediciTheme {
                MedicineCard(
                    medicine = medicine,
                    schedule = schedule,
                    isTaken = false,
                    slotName = "MORNING",
                    isSlotActive = true
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            composeTestRule
                .onAllNodesWithTagCompat("medicine_card_stock_${medicine.id}")
                .isNotEmpty()
        }

        val depletedNode = composeTestRule
            .onNodeWithTag("medicine_card_stock_${medicine.id}", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("স্টক শেষ")
            .fetchSemanticsNode()

        val textLayouts = mutableListOf<TextLayoutResult>()
        depletedNode.config[SemanticsActions.GetTextLayoutResult].action?.invoke(textLayouts)
        assertTrue(textLayouts.isNotEmpty())
        assertEquals(NeutralThemeTokens.accessibleSemanticAccent(WarningAmber), textLayouts.first().layoutInput.style.color)

        composeTestRule.onNodeWithText("স্টক: ০ পিস").assertDoesNotExist()
    }

    // (খ) initialStock = ০: কোনো স্টক-চিপ দেখায় না (আগের আচরণ)।
    @Test
    fun medicineCard_whenInitialStockZeroAndStockZero_hidesStockChip() {
        val (medicine, schedule) = sampleMedicineAndSchedule(
            id = "med-untracked",
            stockCount = 0,
            initialStock = 0
        )

        composeTestRule.setContent {
            MediciTheme {
                MedicineCard(
                    medicine = medicine,
                    schedule = schedule,
                    isTaken = false,
                    slotName = "MORNING",
                    isSlotActive = true
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_card_stock_chip_${medicine.id}", useUnmergedTree = true)
            .assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_card_stock_${medicine.id}", useUnmergedTree = true)
            .assertDoesNotExist()
        composeTestRule.onNodeWithText("স্টক শেষ").assertDoesNotExist()
    }

    // (গ) stockCount > ৫: normal chip (আগের আচরণ অক্ষুণ্ণ)।
    @Test
    fun medicineCard_whenStockGreaterThanFive_showsNormalStockChip() {
        val (medicine, schedule) = sampleMedicineAndSchedule(
            id = "med-normal",
            stockCount = 8,
            initialStock = 10
        )

        composeTestRule.setContent {
            MediciTheme {
                MedicineCard(
                    medicine = medicine,
                    schedule = schedule,
                    isTaken = false,
                    slotName = "MORNING",
                    isSlotActive = true
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            composeTestRule
                .onAllNodesWithTagCompat("medicine_card_stock_${medicine.id}")
                .isNotEmpty()
        }

        val normalNode = composeTestRule
            .onNodeWithTag("medicine_card_stock_${medicine.id}", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("স্টক: ৮ পিস")
            .fetchSemanticsNode()

        val textLayouts = mutableListOf<TextLayoutResult>()
        normalNode.config[SemanticsActions.GetTextLayoutResult].action?.invoke(textLayouts)
        assertTrue(textLayouts.isNotEmpty())
        assertEquals(NeutralTextSecondary, textLayouts.first().layoutInput.style.color)
        composeTestRule.onNodeWithText("স্টক শেষ").assertDoesNotExist()
    }

    // (ঘ) Home থেকে markAsTaken করলে, স্টক চাহিদার চেয়ে কম থাকলে, msg_insufficient_stock_on_take বার্তা আসে।
    @Test
    fun homeMarkAsTaken_whenStockLessThanDoseAmount_emitsInsufficientStockWarning() = runBlocking {
        val (_, medId, schedId) = seedTodayDose(
            medicineName = "নাপা এক্সট্রা",
            stockCount = 1,
            initialStock = 5,
            doseAmount = 2.0
        )

        val homeViewModel = HomeViewModel(prescriptionRepository, reminderRepository, themePreferences)
        activeViewModels.add(homeViewModel)

        val state = withTimeout(5_000) {
            homeViewModel.uiState.first { ui ->
                ui.todayScheduleInfoList.any { it.schedule.id == schedId }
            }
        }
        val reminderId = state.todayScheduleInfoList.first { it.schedule.id == schedId }.reminder!!.id

        homeViewModel.clearToastMessage()
        homeViewModel.markAsTaken(reminderId)

        val toast = withTimeout(5_000) {
            homeViewModel.toastMessage.first { it != null }
        }
        assertNotNull(toast)
        val hasShortfall = toast!!.messageResId == R.string.msg_insufficient_stock_on_take ||
            toast.secondaryMessageResId == R.string.msg_insufficient_stock_on_take
        assertTrue("Expected msg_insufficient_stock_on_take on Home markAsTaken", hasShortfall)

        val args = if (toast.secondaryMessageResId == R.string.msg_insufficient_stock_on_take) {
            toast.secondaryFormatArgs
        } else {
            toast.formatArgs
        }
        assertEquals(
            "ওষুধ নাপা এক্সট্রা-এর জন্য পর্যাপ্ত স্টক ছিল না।",
            context.getString(R.string.msg_insufficient_stock_on_take, *args.toTypedArray())
        )

        composeTestRule.waitForIdle()
        withTimeout(5_000) {
            homeViewModel.uiState.first { ui ->
                ui.todayScheduleInfoList.firstOrNull { it.schedule.id == schedId }?.reminder?.status == ReminderStatus.TAKEN
            }
        }
        assertEquals(0, prescriptionDao.getMedicineById(medId)?.stockCount)
    }

    // (ঙ) Track থেকে markAsTaken করলে, স্টক চাহিদার চেয়ে কম থাকলে, msg_insufficient_stock_on_take বার্তা আসে।
    @Test
    fun trackMarkAsTaken_whenStockLessThanDoseAmount_emitsInsufficientStockWarning() = runBlocking {
        val (_, medId, schedId) = seedTodayDose(
            medicineName = "অ্যামোক্সিসিলিন",
            stockCount = 1,
            initialStock = 6,
            doseAmount = 3.0
        )

        val trackViewModel = TrackViewModel(prescriptionRepository, reminderRepository)
        activeViewModels.add(trackViewModel)

        val state = withTimeout(5_000) {
            trackViewModel.uiState.first { !it.isLoading && it.trackedDoses.any { d -> d.schedule.id == schedId } }
        }
        val doseItem = state.trackedDoses.first { it.schedule.id == schedId }

        trackViewModel.clearToastMessage()
        trackViewModel.markAsTaken(doseItem)

        val toast = withTimeout(5_000) {
            trackViewModel.toastMessage.first { it != null }
        }
        assertNotNull(toast)
        val hasShortfall = toast!!.messageResId == R.string.msg_insufficient_stock_on_take ||
            toast.secondaryMessageResId == R.string.msg_insufficient_stock_on_take
        assertTrue("Expected msg_insufficient_stock_on_take on Track markAsTaken", hasShortfall)

        val args = if (toast.secondaryMessageResId == R.string.msg_insufficient_stock_on_take) {
            toast.secondaryFormatArgs
        } else {
            toast.formatArgs
        }
        assertEquals(
            "ওষুধ অ্যামোক্সিসিলিন-এর জন্য পর্যাপ্ত স্টক ছিল না।",
            context.getString(R.string.msg_insufficient_stock_on_take, *args.toTypedArray())
        )

        composeTestRule.waitForIdle()
        withTimeout(5_000) {
            trackViewModel.uiState.first { ui ->
                ui.trackedDoses.firstOrNull { it.schedule.id == schedId }?.status == ReminderStatus.TAKEN
            }
        }
        assertEquals(0, prescriptionDao.getMedicineById(medId)?.stockCount)
    }

    // (চ) স্টক যথেষ্ট থাকলে এই বার্তা আসে না।
    @Test
    fun homeAndTrackMarkAsTaken_whenStockIsSufficient_doesNotEmitInsufficientStockWarning() = runBlocking {
        val (_, homeMedId, homeSchedId) = seedTodayDose(
            medicineName = "সার্জেল",
            stockCount = 10,
            initialStock = 10,
            doseAmount = 2.0
        )
        val (_, trackMedId, trackSchedId) = seedTodayDose(
            medicineName = "সেক্লো",
            stockCount = 8,
            initialStock = 8,
            doseAmount = 2.0
        )

        val homeViewModel = HomeViewModel(prescriptionRepository, reminderRepository, themePreferences)
        val trackViewModel = TrackViewModel(prescriptionRepository, reminderRepository)
        activeViewModels.add(homeViewModel)
        activeViewModels.add(trackViewModel)

        val homeState = withTimeout(5_000) {
            homeViewModel.uiState.first { ui ->
                ui.todayScheduleInfoList.any { it.schedule.id == homeSchedId }
            }
        }
        val homeReminderId = homeState.todayScheduleInfoList.first { it.schedule.id == homeSchedId }.reminder!!.id

        homeViewModel.clearToastMessage()
        homeViewModel.markAsTaken(homeReminderId)

        val homeToast = withTimeout(5_000) {
            homeViewModel.toastMessage.first { it != null }
        }
        assertNotNull(homeToast)
        assertNotEquals(R.string.msg_insufficient_stock_on_take, homeToast!!.messageResId)
        assertNotEquals(R.string.msg_insufficient_stock_on_take, homeToast.secondaryMessageResId)
        assertEquals(8, prescriptionDao.getMedicineById(homeMedId)?.stockCount)

        val trackState = withTimeout(5_000) {
            trackViewModel.uiState.first { !it.isLoading && it.trackedDoses.any { d -> d.schedule.id == trackSchedId } }
        }
        val trackDose = trackState.trackedDoses.first { it.schedule.id == trackSchedId }

        trackViewModel.clearToastMessage()
        trackViewModel.markAsTaken(trackDose)

        withTimeout(5_000) {
            trackViewModel.uiState.first { ui ->
                ui.trackedDoses.firstOrNull { it.schedule.id == trackSchedId }?.status == ReminderStatus.TAKEN
            }
        }
        composeTestRule.waitForIdle()
        val trackToast = trackViewModel.toastMessage.value
        if (trackToast != null) {
            assertNotEquals(R.string.msg_insufficient_stock_on_take, trackToast.messageResId)
            assertNotEquals(R.string.msg_insufficient_stock_on_take, trackToast.secondaryMessageResId)
        }
        assertEquals(6, prescriptionDao.getMedicineById(trackMedId)?.stockCount)
    }

    @Test
    fun trackMarkAllMissedAsTaken_whenStockLessThanDoseAmount_preservesPrimaryAndEmitsInsufficientStockWarning() = runBlocking {
        val today = LocalDate.now()
        val (_, medId, schedId) = seedTodayDose(
            medicineName = "অ্যাজিথ্রোমাইসিন",
            stockCount = 1,
            initialStock = 5,
            doseAmount = 2.0
        )
        reminderRepository.insertReminder(
            ReminderEntity(
                id = "rem-all-missed-shortfall",
                doseScheduleId = schedId,
                scheduledAt = "${today}T08:00:00",
                status = ReminderStatus.MISSED
            )
        )

        val trackViewModel = TrackViewModel(prescriptionRepository, reminderRepository)
        activeViewModels.add(trackViewModel)

        withTimeout(5_000) {
            trackViewModel.uiState.first { ui ->
                !ui.isLoading && ui.trackedDoses.any { d ->
                    d.schedule.id == schedId && d.status == ReminderStatus.MISSED
                }
            }
        }

        trackViewModel.clearToastMessage()
        trackViewModel.markAllMissedAsTaken()

        val toast = withTimeout(5_000) {
            trackViewModel.toastMessage.first { it != null }
        }
        assertNotNull(toast)
        assertEquals(R.string.msg_stock_finished_refill, toast!!.messageResId)
        assertEquals(R.string.msg_insufficient_stock_on_take, toast.secondaryMessageResId)
        assertEquals(
            "ওষুধ অ্যাজিথ্রোমাইসিন-এর জন্য পর্যাপ্ত স্টক ছিল না।",
            context.getString(R.string.msg_insufficient_stock_on_take, *toast.secondaryFormatArgs.toTypedArray())
        )
        assertEquals(0, prescriptionDao.getMedicineById(medId)?.stockCount)
    }

    @Test
    fun trackMarkAllMissedAsTaken_whenStockSufficient_emitsAllMissedTakenWithoutShortfallWarning() = runBlocking {
        val today = LocalDate.now()
        val (_, medId, schedId) = seedTodayDose(
            medicineName = "ডমপেরিডন",
            stockCount = 10,
            initialStock = 10,
            doseAmount = 1.0
        )
        reminderRepository.insertReminder(
            ReminderEntity(
                id = "rem-all-missed-sufficient",
                doseScheduleId = schedId,
                scheduledAt = "${today}T08:00:00",
                status = ReminderStatus.MISSED
            )
        )

        val trackViewModel = TrackViewModel(prescriptionRepository, reminderRepository)
        activeViewModels.add(trackViewModel)

        withTimeout(5_000) {
            trackViewModel.uiState.first { ui ->
                !ui.isLoading && ui.trackedDoses.any { d ->
                    d.schedule.id == schedId && d.status == ReminderStatus.MISSED
                }
            }
        }

        trackViewModel.clearToastMessage()
        trackViewModel.markAllMissedAsTaken()

        val toast = withTimeout(5_000) {
            trackViewModel.toastMessage.first { it != null }
        }
        assertNotNull(toast)
        assertEquals(R.string.msg_track_all_missed_taken, toast!!.messageResId)
        assertEquals(null, toast.secondaryMessageResId)
        assertEquals(9, prescriptionDao.getMedicineById(medId)?.stockCount)
    }

    @Test
    fun medicineCard_whenSyrupOrDrops_showsTypeAwareStockUnit() {
        val (baseMed, baseSchedule) = sampleMedicineAndSchedule(
            id = "med-syrup",
            stockCount = 60,
            initialStock = 100
        )
        val syrupMed = baseMed.copy(type = MedicineType.SYRUP, strengthUnit = "mg/5mL")
        val syrupSchedule = baseSchedule.copy(doseAmount = 5.0, doseUnit = "mL")

        val dropsMed = baseMed.copy(
            id = "med-drops",
            type = MedicineType.DROPS,
            strengthUnit = "mg/mL",
            stockCount = 50,
            initialStock = 60
        )
        val dropsSchedule = baseSchedule.copy(
            id = "sched-med-drops",
            medicineId = "med-drops",
            doseAmount = 2.0,
            doseUnit = "drop"
        )

        composeTestRule.setContent {
            MediciTheme {
                androidx.compose.foundation.layout.Column {
                    MedicineCard(
                        medicine = syrupMed,
                        schedule = syrupSchedule,
                        isTaken = false,
                        slotName = "MORNING",
                        isSlotActive = true
                    )
                    MedicineCard(
                        medicine = dropsMed,
                        schedule = dropsSchedule,
                        isTaken = false,
                        slotName = "MORNING",
                        isSlotActive = true
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            composeTestRule.onAllNodesWithTagCompat("medicine_card_stock_${syrupMed.id}").isNotEmpty() &&
                composeTestRule.onAllNodesWithTagCompat("medicine_card_stock_${dropsMed.id}").isNotEmpty()
        }

        composeTestRule
            .onNodeWithTag("medicine_card_stock_${syrupMed.id}", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("স্টক: ৬০ mL")
        composeTestRule
            .onNodeWithTag("medicine_card_stock_${dropsMed.id}", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("স্টক: ৫০ ফোঁটা")
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTagCompat(tag: String) =
        onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()
}
