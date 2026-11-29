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
class ReminderDaoCountPendingInSlotTest {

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
    fun countPendingInSlot_tracksPendingCountAsRemindersAreMarkedTaken() = runTest {
        val date = "2026-11-28"
        val prescription = PrescriptionEntity(
            id = "pres-1",
            date = date,
            createdAt = "${date}T08:00:00"
        )
        val med1 = MedicineEntity(
            id = "med-1",
            prescriptionId = "pres-1",
            name = "নাপা",
            type = MedicineType.TABLET,
            foodRule = FoodRule.AFTER,
            createdAt = "${date}T08:00:00"
        )
        val med2 = MedicineEntity(
            id = "med-2",
            prescriptionId = "pres-1",
            name = "সেকলো",
            type = MedicineType.CAPSULE,
            foodRule = FoodRule.BEFORE,
            createdAt = "${date}T08:00:00"
        )
        val med3 = MedicineEntity(
            id = "med-3",
            prescriptionId = "pres-1",
            name = "ভিটামিন সি",
            type = MedicineType.TABLET,
            foodRule = FoodRule.AFTER,
            createdAt = "${date}T08:00:00"
        )
        val sched1 = DoseScheduleEntity(
            id = "sched-1",
            medicineId = "med-1",
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = 1.0,
            doseUnit = "টি"
        )
        val sched2 = DoseScheduleEntity(
            id = "sched-2",
            medicineId = "med-2",
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = 1.0,
            doseUnit = "টি"
        )
        val sched3 = DoseScheduleEntity(
            id = "sched-3",
            medicineId = "med-3",
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = 1.0,
            doseUnit = "টি"
        )
        prescriptionDao.insertPrescription(prescription)
        prescriptionDao.insertMedicines(listOf(med1, med2, med3))
        prescriptionDao.insertDoseSchedules(listOf(sched1, sched2, sched3))

        val rem1 = ReminderEntity.createDeterministic(
            doseScheduleId = "sched-1",
            scheduledDate = date,
            scheduledAt = "${date}T08:00:00",
            status = ReminderStatus.PENDING
        )
        val rem2 = ReminderEntity.createDeterministic(
            doseScheduleId = "sched-2",
            scheduledDate = date,
            scheduledAt = "${date}T08:00:00",
            status = ReminderStatus.PENDING
        )
        val rem3 = ReminderEntity.createDeterministic(
            doseScheduleId = "sched-3",
            scheduledDate = date,
            scheduledAt = "${date}T08:00:00",
            status = ReminderStatus.TAKEN,
            takenAt = "${date}T08:05:00"
        )
        reminderDao.insertReminders(listOf(rem1, rem2, rem3))

        assertEquals(2, reminderDao.countPendingInSlot(null, date, DoseSlot.MORNING))

        reminderDao.updateReminderStatus(rem1.id, ReminderStatus.TAKEN, "${date}T08:10:00")
        assertEquals(1, reminderDao.countPendingInSlot(null, date, DoseSlot.MORNING))

        reminderDao.updateReminderStatus(rem2.id, ReminderStatus.TAKEN, "${date}T08:15:00")
        assertEquals(0, reminderDao.countPendingInSlot(null, date, DoseSlot.MORNING))
    }
}
