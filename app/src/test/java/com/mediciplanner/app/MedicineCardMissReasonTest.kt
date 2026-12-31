package com.mediciplanner.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.data.preferences.ThemePreferences
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.data.local.MediciDatabase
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
import com.mediciplanner.app.ui.screens.home.HomeViewModel
import com.mediciplanner.app.ui.screens.home.components.MedicineCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class MedicineCardMissReasonTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun sampleMedicine(id: String = "med-miss-1"): MedicineEntity = MedicineEntity(
        id = id,
        prescriptionId = "pres-1",
        name = "নাপা",
        type = MedicineType.TABLET,
        strength = 500.0,
        strengthUnit = "mg",
        durationDays = 7,
        foodRule = FoodRule.AFTER,
        createdAt = "2026-11-29T08:00:00"
    )

    private fun sampleSchedule(medicineId: String = "med-miss-1"): DoseScheduleEntity = DoseScheduleEntity(
        id = "sched-1",
        medicineId = medicineId,
        slot = DoseSlot.MORNING,
        time = "08:00",
        doseAmount = 1.0,
        doseUnit = "টি"
    )

    @Test
    fun tappingNotTakenButton_marksMissedDirectlyWithoutShowingReasonMenu() {
        val med = sampleMedicine()
        val sched = sampleSchedule(med.id)
        var missClicked = 0
        var takeClicked = 0

        composeTestRule.setContent {
            MediciTheme {
                MedicineCard(
                    medicine = med,
                    schedule = sched,
                    isTaken = false,
                    isSlotActive = true,
                    onMarkAsTaken = { takeClicked++ },
                    onMarkAsMissed = { missClicked++ }
                )
            }
        }
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_card_take_button_${med.id}")
            .assertIsDisplayed()
            .assertTextContains("গ্রহণ করেছি")

        val missButton = composeTestRule.onNodeWithTag("medicine_card_miss_button_${med.id}")
        missButton.assertIsDisplayed().assertTextContains("নিইনি")

        missButton.performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, missClicked)
        assertEquals(0, takeClicked)
        composeTestRule.onNodeWithTag("medicine_miss_reason_menu_${med.id}").assertDoesNotExist()
        composeTestRule.onNodeWithText("ওষুধ নেই").assertDoesNotExist()
        composeTestRule.onNodeWithText("ভুলে গিয়েছিলাম").assertDoesNotExist()
        composeTestRule.onNodeWithText("ইচ্ছাকৃতভাবে নিইনি").assertDoesNotExist()
    }

    @Test
    fun tappingNotTakenCta_savesMissedStatusInRoomWithoutAskingForReason() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val todayIso = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
            val prescriptionDao = db.prescriptionDao()
            val reminderDao = db.reminderDao()
            val med = sampleMedicine(id = "med-miss-db-1").copy(createdAt = "${todayIso}T08:00:00")
            val sched = sampleSchedule(medicineId = med.id).copy(id = "sched-miss-db-1")
            val reminderId = ReminderIdGenerator.generate(sched.id, todayIso)

            runBlocking(Dispatchers.IO) {
                prescriptionDao.insertPrescription(
                    PrescriptionEntity(
                        id = "pres-1",
                        date = todayIso,
                        createdAt = "${todayIso}T00:00:00"
                    )
                )
                prescriptionDao.insertMedicine(med)
                prescriptionDao.insertDoseSchedule(sched)
                reminderDao.insertReminder(
                    ReminderEntity(
                        id = reminderId,
                        doseScheduleId = sched.id,
                        scheduledAt = "${todayIso}T08:00:00",
                        status = ReminderStatus.PENDING,
                        takenAt = null,
                        missReason = null
                    )
                )
            }

            val homeViewModel = HomeViewModel(
                prescriptionRepository = PrescriptionRepository(prescriptionDao),
                reminderRepository = ReminderRepository(reminderDao),
                themePreferences = ThemePreferences(context)
            )

            composeTestRule.setContent {
                val uiState by homeViewModel.uiState.collectAsStateWithLifecycle()
                val info = uiState.todayScheduleInfoList.find { it.reminder?.id == reminderId }
                MediciTheme {
                    MedicineCard(
                        medicine = info?.medicine ?: med,
                        schedule = info?.schedule ?: sched,
                        isTaken = info?.reminder?.status == ReminderStatus.TAKEN,
                        isSlotActive = true,
                        onMarkAsMissed = { homeViewModel.markAsMissed(reminderId) }
                    )
                }
            }
            composeTestRule.mainClock.advanceTimeBy(500)
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("medicine_card_miss_button_${med.id}")
                .assertIsDisplayed()
                .performClick()
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("medicine_miss_reason_menu_${med.id}").assertDoesNotExist()
            composeTestRule.onNodeWithText("ওষুধ নেই").assertDoesNotExist()
            composeTestRule.onNodeWithText("ভুলে গিয়েছিলাম").assertDoesNotExist()
            composeTestRule.onNodeWithText("ইচ্ছাকৃতভাবে নিইনি").assertDoesNotExist()

            composeTestRule.waitUntil(timeoutMillis = 5_000) {
                runBlocking(Dispatchers.IO) {
                    reminderDao.getReminderById(reminderId)?.status == ReminderStatus.MISSED
                }
            }

            val saved = runBlocking(Dispatchers.IO) {
                reminderDao.getReminderById(reminderId)
            }
            assertNotNull(saved)
            assertEquals(ReminderStatus.MISSED, saved?.status)
            assertNull(saved?.missReason)
        } finally {
            db.close()
        }
    }

    @Test
    fun homeViewModel_markAsMissed_doesNotOverwriteAlreadyTakenReminder() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val todayIso = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
            val prescriptionDao = db.prescriptionDao()
            val reminderDao = db.reminderDao()
            val med = sampleMedicine(id = "med-miss-taken-guard")
                .copy(prescriptionId = "pres-taken-guard", stockCount = 9, initialStock = 10, createdAt = "${todayIso}T08:00:00")
            val sched = sampleSchedule(medicineId = med.id).copy(id = "sched-miss-taken-guard")
            val reminderId = ReminderIdGenerator.generate(sched.id, todayIso)
            val takenTimestamp = "${todayIso}T08:05:00"

            runBlocking(Dispatchers.IO) {
                prescriptionDao.insertPrescription(
                    PrescriptionEntity(
                        id = "pres-taken-guard",
                        date = todayIso,
                        createdAt = "${todayIso}T00:00:00"
                    )
                )
                prescriptionDao.insertMedicine(med)
                prescriptionDao.insertDoseSchedule(sched)
                reminderDao.insertReminder(
                    ReminderEntity(
                        id = reminderId,
                        doseScheduleId = sched.id,
                        scheduledAt = "${todayIso}T08:00:00",
                        status = ReminderStatus.TAKEN,
                        takenAt = takenTimestamp,
                        missReason = null
                    )
                )
            }

            val homeViewModel = HomeViewModel(
                prescriptionRepository = PrescriptionRepository(prescriptionDao),
                reminderRepository = ReminderRepository(reminderDao),
                themePreferences = ThemePreferences(context)
            )

            homeViewModel.markAsMissed(reminderId, com.mediciplanner.app.data.local.entity.MissReason.FORGOTTEN)
            homeViewModel.markAsMissed(reminderId)
            composeTestRule.mainClock.advanceTimeBy(300)
            composeTestRule.waitForIdle()
            runBlocking(Dispatchers.IO) { kotlinx.coroutines.delay(150) }

            val saved = runBlocking(Dispatchers.IO) { reminderDao.getReminderById(reminderId) }
            assertNotNull(saved)
            assertEquals(ReminderStatus.TAKEN, saved?.status)
            assertEquals(takenTimestamp, saved?.takenAt)
            assertNull(saved?.missReason)
            assertEquals(9, runBlocking(Dispatchers.IO) { prescriptionDao.getMedicineById(med.id)?.stockCount })
        } finally {
            db.close()
        }
    }
}
