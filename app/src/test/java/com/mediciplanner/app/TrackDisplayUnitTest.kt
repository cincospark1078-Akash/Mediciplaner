package com.mediciplanner.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.core.util.DoseAmountHelper
import com.mediciplanner.app.core.util.formatTime
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.ui.screens.home.toBengaliDigits
import com.mediciplanner.app.ui.screens.track.TrackScreen
import com.mediciplanner.app.ui.screens.track.TrackViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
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
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class TrackDisplayUnitTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: MediciDatabase
    private lateinit var prescriptionRepository: PrescriptionRepository
    private lateinit var reminderRepository: ReminderRepository
    private val createdViewModels = mutableListOf<ViewModel>()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        createdViewModels.clear()
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prescriptionRepository = PrescriptionRepository(database.prescriptionDao())
        reminderRepository = ReminderRepository(database.reminderDao())
    }

    @After
    fun tearDown() = runBlocking {
        createdViewModels.forEach { vm ->
            vm.viewModelScope.cancel()
            vm.viewModelScope.coroutineContext[Job]?.join()
        }
        createdViewModels.clear()
        Dispatchers.resetMain()
        database.close()
    }

    private suspend fun seedSingleMedicine(
        medicineId: String,
        medicineName: String,
        medicineType: MedicineType,
        scheduleId: String,
        doseAmount: Double,
        doseUnit: String,
        today: LocalDate
    ) {
        val dateIso = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val createdAt = "${dateIso}T06:00:00"
        val presc = PrescriptionEntity(
            id = "pres-$medicineId",
            parentId = "pres-$medicineId",
            versionNumber = 1,
            isLatest = true,
            date = dateIso,
            doctorName = "ডা. হাসান",
            createdAt = createdAt
        )
        val med = MedicineEntity(
            id = medicineId,
            prescriptionId = presc.id,
            name = medicineName,
            type = medicineType,
            durationDays = 5,
            foodRule = FoodRule.AFTER,
            createdAt = createdAt
        )
        val sched = DoseScheduleEntity(
            id = scheduleId,
            medicineId = med.id,
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = doseAmount,
            doseUnit = doseUnit
        )
        database.prescriptionDao().insertFullPrescription(
            prescription = presc,
            medicines = listOf(med),
            schedules = listOf(sched)
        )
    }

    @Test
    fun historyDoseCard_syrupWithBlankDoseUnit_displaysMlLabel(): Unit = runBlocking {
        val fixedToday = LocalDate.of(2026, 12, 10)
        val scheduleId = "sched-track-syrup-blank"
        val doseAmount = 5.0

        seedSingleMedicine(
            medicineId = "med-track-syrup",
            medicineName = "নাপা সিরাপ",
            medicineType = MedicineType.SYRUP,
            scheduleId = scheduleId,
            doseAmount = doseAmount,
            doseUnit = "",
            today = fixedToday
        )

        val vm = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            nowProvider = { LocalDateTime.of(fixedToday, LocalTime.of(8, 30)) }
        ).also { createdViewModels.add(it) }

        composeTestRule.setContent {
            MediciTheme {
                TrackScreen(trackViewModelOverride = vm)
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.nodeExists("history_dose_$scheduleId")
        }
        composeTestRule.waitForIdle()

        val expectedTime = toBengaliDigits(formatTime("08:00", false))
        val expectedAmt = DoseAmountHelper.formatDoseAmount(doseAmount, useBengaliDigits = true)
        val expectedMlUnit = context.getString(R.string.unit_ml)
        val wrongTiUnit = context.getString(R.string.unit_ti)

        composeTestRule.onNodeWithTag("history_dose_$scheduleId")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("$expectedTime · $expectedAmt $expectedMlUnit")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("$expectedTime · $expectedAmt $wrongTiUnit")
            .assertDoesNotExist()
    }

    @Test
    fun historyDoseCard_tabletWithTiDoseUnit_displaysTiLabel(): Unit = runBlocking {
        val fixedToday = LocalDate.of(2026, 12, 10)
        val scheduleId = "sched-track-tablet-ti"
        val doseAmount = 1.0

        seedSingleMedicine(
            medicineId = "med-track-tablet",
            medicineName = "নাপা ট্যাবলেট",
            medicineType = MedicineType.TABLET,
            scheduleId = scheduleId,
            doseAmount = doseAmount,
            doseUnit = "টি",
            today = fixedToday
        )

        val vm = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            nowProvider = { LocalDateTime.of(fixedToday, LocalTime.of(8, 30)) }
        ).also { createdViewModels.add(it) }

        composeTestRule.setContent {
            MediciTheme {
                TrackScreen(trackViewModelOverride = vm)
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.nodeExists("history_dose_$scheduleId")
        }
        composeTestRule.waitForIdle()

        val expectedTime = toBengaliDigits(formatTime("08:00", false))
        val expectedAmt = DoseAmountHelper.formatDoseAmount(doseAmount, useBengaliDigits = true)
        val expectedTiUnit = context.getString(R.string.unit_ti)

        composeTestRule.onNodeWithTag("history_dose_$scheduleId")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("$expectedTime · $expectedAmt $expectedTiUnit")
            .performScrollTo()
            .assertIsDisplayed()
    }

    private fun ComposeContentTestRule.nodeExists(tag: String): Boolean {
        return try {
            onNodeWithTag(tag).assertExists()
            true
        } catch (_: AssertionError) {
            false
        }
    }
}
