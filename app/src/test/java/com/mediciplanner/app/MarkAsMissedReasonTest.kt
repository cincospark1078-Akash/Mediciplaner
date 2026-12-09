package com.mediciplanner.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.MissReason
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.local.entity.ReminderEntity
import com.mediciplanner.app.data.local.entity.ReminderStatus
import com.mediciplanner.app.data.repository.ReminderRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MarkAsMissedReasonTest {

    private lateinit var context: Context
    private lateinit var db: MediciDatabase
    private lateinit var repository: ReminderRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        MediciDatabase.closeDatabase()
        context.getDatabasePath(MediciDatabase.DATABASE_NAME).delete()
        db = MediciDatabase.getDatabase(context)
        repository = ReminderRepository(db.reminderDao())
    }

    @After
    fun tearDown() {
        MediciDatabase.closeDatabase()
        context.getDatabasePath(MediciDatabase.DATABASE_NAME).delete()
    }

    private suspend fun seedPendingReminder(reminderId: String) {
        withContext(Dispatchers.IO) {
            db.prescriptionDao().insertPrescription(
                PrescriptionEntity(
                    id = "pres-1",
                    date = "2026-11-29",
                    createdAt = "2026-11-29T00:00:00"
                )
            )
            db.prescriptionDao().insertMedicine(
                MedicineEntity(
                    id = "med-1",
                    prescriptionId = "pres-1",
                    name = "নাপা",
                    type = MedicineType.TABLET,
                    foodRule = FoodRule.AFTER,
                    createdAt = "2026-11-29T00:00:00"
                )
            )
            db.prescriptionDao().insertDoseSchedule(
                DoseScheduleEntity(
                    id = "sched-1",
                    medicineId = "med-1",
                    slot = DoseSlot.MORNING,
                    time = "08:00",
                    doseAmount = 1.0,
                    doseUnit = "টি"
                )
            )
            db.reminderDao().insertReminder(
                ReminderEntity(
                    id = reminderId,
                    doseScheduleId = "sched-1",
                    scheduledAt = "2026-11-29T08:00:00",
                    status = ReminderStatus.PENDING,
                    takenAt = null,
                    missReason = null
                )
            )
        }
    }

    @Test
    fun markAsMissed_withUnavailableReason_setsMissedAndPersistsReason() = runTest {
        val reminderId = "rem-unavailable"
        seedPendingReminder(reminderId)

        withContext(Dispatchers.IO) {
            repository.markAsMissed(reminderId, MissReason.UNAVAILABLE)
        }

        val updated = withContext(Dispatchers.IO) {
            db.reminderDao().getReminderById(reminderId)
        }
        assertNotNull(updated)
        assertEquals(ReminderStatus.MISSED, updated?.status)
        assertEquals(MissReason.UNAVAILABLE, updated?.missReason)
    }

    @Test
    fun markAsMissed_withForgottenReason_setsMissedAndPersistsReason() = runTest {
        val reminderId = "rem-forgotten"
        seedPendingReminder(reminderId)

        withContext(Dispatchers.IO) {
            repository.markAsMissed(reminderId, MissReason.FORGOTTEN)
        }

        val updated = withContext(Dispatchers.IO) {
            db.reminderDao().getReminderById(reminderId)
        }
        assertNotNull(updated)
        assertEquals(ReminderStatus.MISSED, updated?.status)
        assertEquals(MissReason.FORGOTTEN, updated?.missReason)
    }

    @Test
    fun markAsMissed_withIntentionalSkipReason_setsMissedAndPersistsReason() = runTest {
        val reminderId = "rem-intentional"
        seedPendingReminder(reminderId)

        withContext(Dispatchers.IO) {
            repository.markAsMissed(reminderId, MissReason.INTENTIONAL_SKIP)
        }

        val updated = withContext(Dispatchers.IO) {
            db.reminderDao().getReminderById(reminderId)
        }
        assertNotNull(updated)
        assertEquals(ReminderStatus.MISSED, updated?.status)
        assertEquals(MissReason.INTENTIONAL_SKIP, updated?.missReason)
    }

    @Test
    fun markAsMissed_withoutReason_setsMissedAndLeavesMissReasonNull() = runTest {
        val reminderId = "rem-no-reason"
        seedPendingReminder(reminderId)

        withContext(Dispatchers.IO) {
            repository.markAsMissed(reminderId)
        }

        val updated = withContext(Dispatchers.IO) {
            db.reminderDao().getReminderById(reminderId)
        }
        assertNotNull(updated)
        assertEquals(ReminderStatus.MISSED, updated?.status)
        org.junit.Assert.assertNull(updated?.missReason)
    }
}
