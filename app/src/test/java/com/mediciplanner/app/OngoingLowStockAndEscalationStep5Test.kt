package com.mediciplanner.app

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.core.theme.NeutralTextSecondary
import com.mediciplanner.app.core.theme.NeutralThemeTokens
import com.mediciplanner.app.core.theme.accessibleSemanticAccent
import com.mediciplanner.app.core.theme.WarningAmber
import com.mediciplanner.app.core.util.OngoingStockCalculator
import com.mediciplanner.app.core.util.StockEscalationLevel
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.PatientEntity
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.preferences.ThemePreferences
import com.mediciplanner.app.data.repository.OngoingReminderRecalculator
import com.mediciplanner.app.data.repository.OngoingSafetyCheck
import com.mediciplanner.app.data.repository.OngoingStockEscalationTracker
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.notification.ReminderScheduler
import com.mediciplanner.app.ui.screens.home.HomeViewModel
import com.mediciplanner.app.ui.screens.home.components.MedicineCard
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowNotificationManager
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class OngoingLowStockAndEscalationStep5Test {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: MediciDatabase
    private lateinit var prescriptionRepository: PrescriptionRepository
    private lateinit var reminderRepository: ReminderRepository
    private lateinit var themePreferences: ThemePreferences
    private lateinit var reminderScheduler: ReminderScheduler
    private lateinit var notificationManager: NotificationManager
    private lateinit var shadowNotificationManager: ShadowNotificationManager
    private lateinit var shadowAlarmManager: ShadowAlarmManager
    private val activeViewModels = mutableListOf<androidx.lifecycle.ViewModel>()

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        Shadows.shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        OngoingSafetyCheck.resetForTesting()
        OngoingStockEscalationTracker.resetForTesting(context)

        database = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prescriptionRepository = PrescriptionRepository(database.prescriptionDao())
        reminderRepository = ReminderRepository(database.reminderDao())
        themePreferences = ThemePreferences(context)
        reminderScheduler = ReminderScheduler(context, database)
        notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancelAll()
        shadowNotificationManager = Shadows.shadowOf(notificationManager)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        shadowAlarmManager = Shadows.shadowOf(alarmManager)
    }

    @After
    fun tearDown() = runBlocking {
        activeViewModels.forEach { vm ->
            vm.viewModelScope.coroutineContext[Job]?.cancelAndJoin()
        }
        activeViewModels.clear()
        notificationManager.cancelAll()
        OngoingSafetyCheck.resetForTesting()
        OngoingStockEscalationTracker.resetForTesting(context)
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun ongoingLowStock_triggersAtFiveDaysRemainingForMultiDoseAndFractionalInterval() = runBlocking {
        val today = LocalDate.now()
        val todayIso = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val patientId = database.patientDao().insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )

        // 1) Ongoing 3x/day (dailyRate = 3.0), stock starts at 16 -> 5.33 days (NOT low stock despite > 5 units)
        val pres = PrescriptionEntity(
            id = "pres-day-low",
            date = todayIso,
            createdAt = "${todayIso}T08:00:00",
            patientId = patientId
        )
        val multiMed = MedicineEntity(
            id = "med-3x-day",
            prescriptionId = pres.id,
            name = "মেটফরমিন",
            type = MedicineType.TABLET,
            durationDays = null,
            intervalDays = 1,
            foodRule = FoodRule.AFTER,
            createdAt = "${todayIso}T08:00:00",
            stockCount = 16,
            initialStock = 30
        )
        val s1 = DoseScheduleEntity("s-m", multiMed.id, DoseSlot.MORNING, "08:00", 1.0, "টি")
        val s2 = DoseScheduleEntity("s-n", multiMed.id, DoseSlot.NOON, "14:00", 1.0, "টি")
        val s3 = DoseScheduleEntity("s-e", multiMed.id, DoseSlot.NIGHT, "22:00", 1.0, "টি")

        // 2) Fractional dose every 2 days: doseAmount = 0.5, intervalDays = 2 -> dailyRate = 0.25/day
        val fractionalMed = MedicineEntity(
            id = "med-frac-interval",
            prescriptionId = pres.id,
            name = "ওয়ারফারিন",
            type = MedicineType.TABLET,
            durationDays = null,
            intervalDays = 2,
            foodRule = FoodRule.AFTER,
            createdAt = "${todayIso}T08:00:00",
            stockCount = 2, // 8 days initially -> not low stock
            initialStock = 10
        )
        val sFrac = DoseScheduleEntity("s-frac", fractionalMed.id, DoseSlot.NIGHT, "21:00", 0.5, "টি")

        prescriptionRepository.saveFullPrescription(
            prescription = pres,
            medicines = listOf(multiMed, fractionalMed),
            schedules = listOf(s1, s2, s3, sFrac)
        )

        // Generate reminders via HomeViewModel and mark one dose of multiMed taken (16 -> 15 = 5.0 days)
        val homeViewModel = HomeViewModel(prescriptionRepository, reminderRepository, themePreferences, reminderScheduler)
        activeViewModels.add(homeViewModel)

        val state = withTimeout(5_000) {
            homeViewModel.uiState.first { ui ->
                ui.todayScheduleInfoList.any { it.schedule.id == s1.id }
            }
        }
        val firstReminderId = state.todayScheduleInfoList.first { it.schedule.id == s1.id }.reminder!!.id

        notificationManager.cancelAll()
        homeViewModel.markAsTaken(firstReminderId)

        withTimeout(5_000) {
            homeViewModel.uiState.first { ui ->
                ui.todayScheduleInfoList.firstOrNull { it.schedule.id == s1.id }?.medicine?.stockCount == 15
            }
        }

        var lowStockNotif: Notification? = null
        val deadline = System.currentTimeMillis() + 5_000L
        while (System.currentTimeMillis() < deadline && lowStockNotif == null) {
            lowStockNotif = shadowNotificationManager.allNotifications.firstOrNull { notif ->
                notif.extras.getString(Notification.EXTRA_TITLE) == context.getString(R.string.notification_low_stock_title) &&
                    notif.extras.getString(Notification.EXTRA_TEXT)?.contains(multiMed.name) == true
            }
            if (lowStockNotif == null) {
                kotlinx.coroutines.delay(20)
            }
        }
        assertNotNull("Expected day-based low-stock notification at 15 units (5.0 days) for 3x/day ongoing medicine", lowStockNotif)
        val text = lowStockNotif!!.extras.getString(Notification.EXTRA_TEXT)!!
        assertTrue("Notification should mention ~5 days remaining, was: $text", text.contains("৫"))

        // Subsequent decrement (15 -> 14) must NOT re-cross threshold
        val secondDec = database.prescriptionDao().decrementStockWithResult(multiMed.id, 1.0)
        assertNotNull(secondDec)
        assertFalse(secondDec!!.crossedLowStockThreshold)
        assertTrue(secondDec.isLowStockNow)

        // Fractional interval medicine: 2 -> 1 unit => 8.0 days -> 4.0 days (<= 5.0 days) triggers crossedLowStockThreshold
        val fracPlanBefore = OngoingStockCalculator.calculate(stockCount = 2, doseAmounts = listOf(0.5), intervalDays = 2)
        assertEquals(0.25, fracPlanBefore.dailyRate, 1e-9)
        assertEquals(8.0, fracPlanBefore.daysRemaining, 1e-9)
        assertFalse(fracPlanBefore.isLowStock)

        val fracDec = database.prescriptionDao().decrementStockWithResult(fractionalMed.id, 0.5)
        assertNotNull(fracDec)
        assertTrue("Crossing 8 -> 4 days should trigger day-based low stock", fracDec!!.crossedLowStockThreshold)
        assertTrue(fracDec.isLowStockNow)
        assertEquals(4.0, fracDec.daysRemaining!!, 1e-9)
    }

    @Test
    fun safetyFloorUnderOneUnit_triggersLowStockAlertAndMedicineCardShowsDayBasedLowStock() = runBlocking {
        // 1) Pure calculator < 1.0 unit safety floor even when daysRemaining > 5.0
        val fractionalSubUnitPlan = OngoingStockCalculator.calculate(
            stockCount = 0.8,
            doseAmounts = listOf(0.1),
            intervalDays = 1
        )
        assertEquals(8.0, fractionalSubUnitPlan.daysRemaining, 1e-9)
        assertTrue("Stock < 1.0 must trigger safety floor low stock even with 8 days remaining", fractionalSubUnitPlan.isLowStock)

        // 2) DAO decrement crossing from 1 -> 0 with dailyRate = 0.1 (10 days -> < 1.0 unit)
        val todayIso = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val pres = PrescriptionEntity(id = "pres-floor", date = todayIso, createdAt = "${todayIso}T08:00:00")
        val tinyDoseMed = MedicineEntity(
            id = "med-safety-floor",
            prescriptionId = pres.id,
            name = "থাইরক্সিন",
            type = MedicineType.TABLET,
            durationDays = null,
            intervalDays = 1,
            foodRule = FoodRule.BEFORE,
            createdAt = "${todayIso}T08:00:00",
            stockCount = 1,
            initialStock = 10
        )
        val tinySched = DoseScheduleEntity("s-tiny", tinyDoseMed.id, DoseSlot.MORNING, "07:00", 0.1, "টি")
        prescriptionRepository.saveFullPrescription(pres, listOf(tinyDoseMed), listOf(tinySched))

        val dec = database.prescriptionDao().decrementStockWithResult(tinyDoseMed.id, 0.1)!!
        assertEquals(0, dec.medicine.stockCount)
        assertTrue("Dropping from 1 (10 days) to 0 (< 1 unit safety floor) must trigger crossedLowStockThreshold", dec.crossedLowStockThreshold)
        assertTrue(dec.isLowStockNow)

        // 3) MedicineCard UI: ongoing 3x/day at stockCount = 12 (4.0 days <= 5, even though > 5 units) shows WarningAmber & days badge
        val ongoingLowByDaysMed = MedicineEntity(
            id = "med-ui-days-low",
            prescriptionId = "pres-ui",
            name = "লসারটান",
            type = MedicineType.TABLET,
            durationDays = null,
            intervalDays = 1,
            foodRule = FoodRule.AFTER,
            createdAt = "${todayIso}T08:00:00",
            stockCount = 12,
            initialStock = 30
        )
        val threeSlots = listOf(
            DoseScheduleEntity("s-ui-1", ongoingLowByDaysMed.id, DoseSlot.MORNING, "08:00", 1.0, "টি"),
            DoseScheduleEntity("s-ui-2", ongoingLowByDaysMed.id, DoseSlot.NOON, "14:00", 1.0, "টি"),
            DoseScheduleEntity("s-ui-3", ongoingLowByDaysMed.id, DoseSlot.NIGHT, "22:00", 1.0, "টি")
        )

        // Alternate-day ongoing at stockCount = 4 (8.0 days > 5, even though <= 5 units) stays normal NeutralTextSecondary
        val ongoingNormalAlternateDayMed = MedicineEntity(
            id = "med-ui-alt-ok",
            prescriptionId = "pres-ui",
            name = "ক্যালসিয়াম",
            type = MedicineType.TABLET,
            durationDays = null,
            intervalDays = 2,
            foodRule = FoodRule.AFTER,
            createdAt = "${todayIso}T08:00:00",
            stockCount = 4,
            initialStock = 10
        )
        val altSched = DoseScheduleEntity("s-ui-alt", ongoingNormalAlternateDayMed.id, DoseSlot.NIGHT, "21:00", 1.0, "টি")

        composeTestRule.setContent {
            MediciTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineCard(
                        medicine = ongoingLowByDaysMed,
                        schedule = threeSlots.first(),
                        allSchedules = threeSlots,
                        isTaken = false,
                        slotName = "MORNING",
                        isSlotActive = true
                    )
                    MedicineCard(
                        medicine = ongoingNormalAlternateDayMed,
                        schedule = altSched,
                        allSchedules = listOf(altSched),
                        isTaken = false,
                        slotName = "NIGHT",
                        isSlotActive = true
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()

        val lowStockTextNode = composeTestRule
            .onNodeWithTag("medicine_card_stock_${ongoingLowByDaysMed.id}", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .fetchSemanticsNode()
        val lowLayouts = mutableListOf<TextLayoutResult>()
        lowStockTextNode.config[SemanticsActions.GetTextLayoutResult].action?.invoke(lowLayouts)
        assertEquals(NeutralThemeTokens.accessibleSemanticAccent(WarningAmber), lowLayouts.first().layoutInput.style.color)

        composeTestRule
            .onNodeWithTag("medicine_card_ongoing_low_stock_${ongoingLowByDaysMed.id}", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("প্রায় ৪ দিনের স্টক • রিফিল করুন")
        composeTestRule
            .onNodeWithTag("medicine_card_refill_needed_${ongoingLowByDaysMed.id}", useUnmergedTree = true)
            .assertDoesNotExist()

        val altStockNode = composeTestRule
            .onNodeWithTag("medicine_card_stock_${ongoingNormalAlternateDayMed.id}", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .fetchSemanticsNode()
        val altLayouts = mutableListOf<TextLayoutResult>()
        altStockNode.config[SemanticsActions.GetTextLayoutResult].action?.invoke(altLayouts)
        assertEquals(NeutralTextSecondary, altLayouts.first().layoutInput.style.color)
        composeTestRule
            .onNodeWithTag("medicine_card_ongoing_low_stock_${ongoingNormalAlternateDayMed.id}", useUnmergedTree = true)
            .assertDoesNotExist()
    }

    @Test
    fun unUpdatedFallbackStock_escalatesProgressivelyWhileKeepingRemindersActiveAndResetsOnUpdate() = runBlocking {
        val today = LocalDate.now()
        val todayIso = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val patientId = database.patientDao().insertPatient(
            PatientEntity(name = "রহিমা", relation = "মা", createdAt = 1000L)
        )

        val pres = PrescriptionEntity(
            id = "pres-escalate",
            date = todayIso,
            createdAt = "${todayIso}T08:00:00",
            patientId = patientId
        )
        val med = MedicineEntity(
            id = "med-escalate",
            prescriptionId = pres.id,
            name = "অ্যামলোডিপিন",
            type = MedicineType.TABLET,
            durationDays = null,
            intervalDays = 1,
            foodRule = FoodRule.AFTER,
            createdAt = "${todayIso}T08:00:00",
            stockCount = 0, // Unknown / empty stock -> 7-day fallback window
            initialStock = 0
        )
        val sched = DoseScheduleEntity("sched-esc", med.id, DoseSlot.NIGHT, "22:00", 1.0, "টি")
        prescriptionRepository.saveFullPrescription(pres, listOf(med), listOf(sched))

        // Cycle 1 -> GENTLE_NUDGE + 7 fallback reminders scheduled
        notificationManager.cancelAll()
        val inserted1 = OngoingSafetyCheck.runIfDue(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            reminderScheduler = reminderScheduler,
            nowMs = 1_000L,
            today = today
        )
        assertEquals(OngoingStockCalculator.ONGOING_FALLBACK_DAYS, inserted1)
        assertEquals(StockEscalationLevel.GENTLE_NUDGE, OngoingStockEscalationTracker.getEscalationLevel(med.id, context))
        assertEquals(7, reminderRepository.allReminders.first().size)
        assertTrue(shadowAlarmManager.scheduledAlarms.isNotEmpty())
        val gentleNotif = shadowNotificationManager.allNotifications.lastOrNull()
        assertNotNull(gentleNotif)
        assertEquals(
            context.getString(R.string.notification_stock_escalation_gentle_title),
            gentleNotif!!.extras.getString(Notification.EXTRA_TITLE)
        )

        // Cycle 2 (next day without updating stock) -> FIRM_REMINDER + reminders extended & kept active
        notificationManager.cancelAll()
        val inserted2 = OngoingSafetyCheck.runIfDue(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            reminderScheduler = reminderScheduler,
            nowMs = 2_000L,
            today = today.plusDays(1)
        )
        assertEquals(1, inserted2)
        assertEquals(StockEscalationLevel.FIRM_REMINDER, OngoingStockEscalationTracker.getEscalationLevel(med.id, context))
        assertEquals(8, reminderRepository.allReminders.first().size)
        val firmNotif = shadowNotificationManager.allNotifications.lastOrNull()
        assertNotNull(firmNotif)
        assertEquals(
            context.getString(R.string.notification_stock_escalation_firm_title),
            firmNotif!!.extras.getString(Notification.EXTRA_TITLE)
        )

        // Cycle 3 (day 3 without updating stock) -> URGENT_PROMPT + reminders extended & kept active
        notificationManager.cancelAll()
        val inserted3 = OngoingSafetyCheck.runIfDue(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            reminderScheduler = reminderScheduler,
            nowMs = 3_000L,
            today = today.plusDays(2)
        )
        assertEquals(1, inserted3)
        assertEquals(StockEscalationLevel.URGENT_PROMPT, OngoingStockEscalationTracker.getEscalationLevel(med.id, context))
        assertEquals(9, reminderRepository.allReminders.first().size)
        val urgentNotif = shadowNotificationManager.allNotifications.lastOrNull()
        assertNotNull(urgentNotif)
        assertEquals(
            context.getString(R.string.notification_stock_escalation_urgent_title, med.name),
            urgentNotif!!.extras.getString(Notification.EXTRA_TITLE)
        )

        // MedicineCard renders the urgent escalation prompt even when stockCount == 0 && initialStock == 0
        composeTestRule.setContent {
            MediciTheme {
                MedicineCard(
                    medicine = med,
                    schedule = sched,
                    allSchedules = listOf(sched),
                    isTaken = false,
                    slotName = "NIGHT",
                    isSlotActive = true
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()

        composeTestRule
            .onNodeWithTag("medicine_card_stock_escalation_${med.id}", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals(context.getString(R.string.stock_add_nudge_urgent))

        // Refilling / updating stock resets escalation immediately & extends reminders to full stock horizon
        val refilled = med.copy(stockCount = 20, initialStock = 20)
        database.prescriptionDao().updateMedicine(refilled)
        OngoingReminderRecalculator.recalculateOngoingRemindersForMedicine(
            medicineId = med.id,
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            reminderScheduler = reminderScheduler,
            referenceDate = today.plusDays(2)
        )
        assertEquals(StockEscalationLevel.NONE, OngoingStockEscalationTracker.getEscalationLevel(med.id, context))
        assertEquals(22, reminderRepository.allReminders.first().size)

        composeTestRule.waitForIdle()
        composeTestRule
            .onNodeWithTag("medicine_card_stock_escalation_${med.id}", useUnmergedTree = true)
            .assertDoesNotExist()
    }
}
