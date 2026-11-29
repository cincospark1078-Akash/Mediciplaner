package com.mediciplanner.app

import android.app.AlarmManager
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.dao.PrescriptionDao
import com.mediciplanner.app.data.local.dao.ReminderDao
import com.mediciplanner.app.data.local.dao.SlotReminderStateDao
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.local.entity.ReminderEntity
import com.mediciplanner.app.data.local.entity.ReminderStatus
import com.mediciplanner.app.data.local.entity.SlotReminderState
import com.mediciplanner.app.notification.ReminderScheduler
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SlotGroupAlarmSchedulerTest {

    private lateinit var context: Context
    private lateinit var db: MediciDatabase
    private lateinit var prescriptionDao: PrescriptionDao
    private lateinit var reminderDao: ReminderDao
    private lateinit var stateDao: SlotReminderStateDao
    private lateinit var scheduler: ReminderScheduler
    private lateinit var alarmManager: AlarmManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        db = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prescriptionDao = db.prescriptionDao()
        reminderDao = db.reminderDao()
        stateDao = db.slotReminderStateDao()
        scheduler = ReminderScheduler(context, db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun insertSchedule(scheduleId: String, slot: DoseSlot, time: String) {
        val date = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        if (prescriptionDao.getPrescriptionById("pres-1") == null) {
            prescriptionDao.insertPrescription(
                PrescriptionEntity(
                    id = "pres-1",
                    date = date,
                    createdAt = "${date}T00:00:00"
                )
            )
            prescriptionDao.insertMedicine(
                MedicineEntity(
                    id = "med-1",
                    prescriptionId = "pres-1",
                    name = "নাপা",
                    type = MedicineType.TABLET,
                    foodRule = FoodRule.AFTER,
                    createdAt = "${date}T00:00:00"
                )
            )
        }
        prescriptionDao.insertDoseSchedule(
            DoseScheduleEntity(
                id = scheduleId,
                medicineId = "med-1",
                slot = slot,
                time = time,
                doseAmount = 1.0,
                doseUnit = "টি"
            )
        )
    }

    @Test
    fun pendingCountZero_clearsStateAndSchedulesNoAlarm() = runTest {
        val date = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        insertSchedule("sched-morning", DoseSlot.MORNING, "08:00")
        reminderDao.insertReminder(
            ReminderEntity(
                id = "rem-taken",
                doseScheduleId = "sched-morning",
                scheduledAt = "${date}T08:00:00",
                status = ReminderStatus.TAKEN,
                takenAt = "${date}T08:05:00",
                patientId = null
            )
        )
        stateDao.insertOrUpdate(
            SlotReminderState(
                patientId = null,
                date = date,
                slot = DoseSlot.MORNING,
                repeatCount = 1
            )
        )

        scheduler.scheduleSlotGroupAlarm(context, null, date, DoseSlot.MORNING)

        val shadowAlarmManager = Shadows.shadowOf(alarmManager)
        assertTrue(shadowAlarmManager.scheduledAlarms.isEmpty())
        assertNull(stateDao.getByPatientDateSlot(null, date, DoseSlot.MORNING))
    }

    @Test
    fun pendingCountPositiveAndNoBoundary_schedulesAlarmAbout30MinOutWithRepeatCount1() = runTest {
        val date = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        insertSchedule("sched-night", DoseSlot.NIGHT, "22:00")
        reminderDao.insertReminder(
            ReminderEntity(
                id = "rem-pending",
                doseScheduleId = "sched-night",
                scheduledAt = "${date}T22:00:00",
                status = ReminderStatus.PENDING,
                patientId = null
            )
        )

        val beforeMillis = System.currentTimeMillis()
        scheduler.scheduleSlotGroupAlarm(context, null, date, DoseSlot.NIGHT)
        val afterMillis = System.currentTimeMillis()

        val shadowAlarmManager = Shadows.shadowOf(alarmManager)
        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)
        val alarm = shadowAlarmManager.scheduledAlarms.first()
        val expectedMin = beforeMillis + 29 * 60_000L
        val expectedMax = afterMillis + 31 * 60_000L
        @Suppress("DEPRECATION")
        assertTrue(
            "Expected alarm ~30m out, got ${alarm.triggerAtTime} (now=$beforeMillis)",
            alarm.triggerAtTime in expectedMin..expectedMax
        )

        val state = stateDao.getByPatientDateSlot(null, date, DoseSlot.NIGHT)
        assertNotNull(state)
        assertEquals(1, state?.repeatCount)
        assertNotNull(state?.nextRepeatAt)
    }

    @Test
    fun pendingCountPositiveAndNearBoundary_stopsRepeatingAndDeletesState() = runTest {
        // Ensure now + 10 min stays on the same calendar date (avoid midnight edge in tests)
        val today = LocalDate.now()
        val nowTime = LocalTime.now()
        val nearBoundaryTime = if (nowTime.isAfter(LocalTime.of(23, 45))) {
            LocalTime.of(23, 59)
        } else {
            nowTime.plusMinutes(10)
        }
        val date = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val boundaryTimeStr = nearBoundaryTime.format(DateTimeFormatter.ofPattern("HH:mm"))

        insertSchedule("sched-morning", DoseSlot.MORNING, "08:00")
        insertSchedule("sched-noon", DoseSlot.NOON, boundaryTimeStr)

        reminderDao.insertReminders(
            listOf(
                ReminderEntity(
                    id = "rem-morning",
                    doseScheduleId = "sched-morning",
                    scheduledAt = "${date}T08:00:00",
                    status = ReminderStatus.PENDING,
                    patientId = null
                ),
                ReminderEntity(
                    id = "rem-noon",
                    doseScheduleId = "sched-noon",
                    scheduledAt = "${date}T${boundaryTimeStr}:00",
                    status = ReminderStatus.PENDING,
                    patientId = null
                )
            )
        )
        stateDao.insertOrUpdate(
            SlotReminderState(
                patientId = null,
                date = date,
                slot = DoseSlot.MORNING,
                repeatCount = 1
            )
        )

        scheduler.scheduleSlotGroupAlarm(context, null, date, DoseSlot.MORNING)

        val shadowAlarmManager = Shadows.shadowOf(alarmManager)
        assertTrue(shadowAlarmManager.scheduledAlarms.isEmpty())
        assertNull(stateDao.getByPatientDateSlot(null, date, DoseSlot.MORNING))
    }

    @Test
    fun callingTwiceWithPendingCountPositive_incrementsRepeatCountTo2AndUpdatesAlarm() = runTest {
        val date = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        insertSchedule("sched-night", DoseSlot.NIGHT, "22:00")
        reminderDao.insertReminder(
            ReminderEntity(
                id = "rem-pending",
                doseScheduleId = "sched-night",
                scheduledAt = "${date}T22:00:00",
                status = ReminderStatus.PENDING,
                patientId = null
            )
        )

        scheduler.scheduleSlotGroupAlarm(context, null, date, DoseSlot.NIGHT)
        val firstState = stateDao.getByPatientDateSlot(null, date, DoseSlot.NIGHT)
        assertEquals(1, firstState?.repeatCount)

        Thread.sleep(5)
        scheduler.scheduleSlotGroupAlarm(context, null, date, DoseSlot.NIGHT)

        val secondState = stateDao.getByPatientDateSlot(null, date, DoseSlot.NIGHT)
        assertNotNull(secondState)
        assertEquals(2, secondState?.repeatCount)
        assertTrue((secondState?.nextRepeatAt ?: 0L) > (firstState?.nextRepeatAt ?: 0L))

        val shadowAlarmManager = Shadows.shadowOf(alarmManager)
        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)
        @Suppress("DEPRECATION")
        assertEquals(secondState?.nextRepeatAt, shadowAlarmManager.scheduledAlarms.first().triggerAtTime)
    }
}
