package com.mediciplanner.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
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
import com.mediciplanner.app.notification.nextSlotsAfter
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SlotOrderingAndEarliestQueryTest {

    private lateinit var db: MediciDatabase
    private lateinit var prescriptionDao: PrescriptionDao
    private lateinit var reminderDao: ReminderDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prescriptionDao = db.prescriptionDao()
        reminderDao = db.reminderDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun nextSlotsAfter_returnsExpectedSlotsForMorningNightAndCustom() {
        assertEquals(
            listOf(DoseSlot.NOON, DoseSlot.AFTERNOON, DoseSlot.EVENING, DoseSlot.NIGHT),
            nextSlotsAfter(DoseSlot.MORNING)
        )
        assertEquals(emptyList<DoseSlot>(), nextSlotsAfter(DoseSlot.NIGHT))
        assertEquals(emptyList<DoseSlot>(), nextSlotsAfter(DoseSlot.CUSTOM))
    }

    @Test
    fun earliestScheduledAtForSlots_returnsEarliestMatchingSlotTimestamp() = runTest {
        val date = "2026-11-29"
        val prescription = PrescriptionEntity(
            id = "pres-1",
            date = date,
            createdAt = "${date}T08:00:00",
            patientId = 7L
        )
        val med = MedicineEntity(
            id = "med-1",
            prescriptionId = "pres-1",
            name = "নাপা",
            type = MedicineType.TABLET,
            foodRule = FoodRule.AFTER,
            createdAt = "${date}T08:00:00"
        )
        val noonSchedule = DoseScheduleEntity(
            id = "sched-noon",
            medicineId = "med-1",
            slot = DoseSlot.NOON,
            time = "13:00",
            doseAmount = 1.0,
            doseUnit = "টি"
        )
        val eveningSchedule = DoseScheduleEntity(
            id = "sched-evening",
            medicineId = "med-1",
            slot = DoseSlot.EVENING,
            time = "20:00",
            doseAmount = 1.0,
            doseUnit = "টি"
        )
        prescriptionDao.insertPrescription(prescription)
        prescriptionDao.insertMedicines(listOf(med))
        prescriptionDao.insertDoseSchedules(listOf(noonSchedule, eveningSchedule))

        val noonReminder = ReminderEntity(
            id = "rem-noon",
            doseScheduleId = "sched-noon",
            scheduledAt = "${date}T13:00:00",
            status = ReminderStatus.PENDING,
            patientId = 7L
        )
        val eveningReminder = ReminderEntity(
            id = "rem-evening",
            doseScheduleId = "sched-evening",
            scheduledAt = "${date}T20:00:00",
            status = ReminderStatus.PENDING,
            patientId = 7L
        )
        // Insert evening first to ensure ORDER BY scheduledAt ASC selects NOON rather than insertion order
        reminderDao.insertReminders(listOf(eveningReminder, noonReminder))

        val earliest = reminderDao.earliestScheduledAtForSlots(
            patientId = 7L,
            date = date,
            candidateSlots = listOf(DoseSlot.NOON, DoseSlot.AFTERNOON, DoseSlot.EVENING)
        )
        assertEquals("${date}T13:00:00", earliest)
    }
}
