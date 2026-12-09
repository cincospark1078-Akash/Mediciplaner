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
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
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

    private fun toEpochMillis(date: LocalDate, hour: Int, minute: Int): Long {
        return LocalDateTime.of(date, LocalTime.of(hour, minute))
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
    }

    @Test
    fun pendingCountZero_allDosesTaken_clearsStateAndSchedulesNoAlarm() = runTest {
        val today = LocalDate.now()
        val date = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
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

        scheduler.scheduleSlotGroupAlarm(
            context,
            null,
            date,
            DoseSlot.MORNING,
            now = LocalDateTime.of(today, LocalTime.of(8, 10))
        )

        val shadowAlarmManager = Shadows.shadowOf(alarmManager)
        assertTrue(shadowAlarmManager.scheduledAlarms.isEmpty())
        assertNull(stateDao.getByPatientDateSlot(null, date, DoseSlot.MORNING))
    }

    @Test
    fun firstAlarmTimePerSlot_firesAtFixedWindowStartOrCustomUserTime() = runTest {
        val today = LocalDate.now()
        val date = today.format(DateTimeFormatter.ISO_LOCAL_DATE)

        insertSchedule("sched-morning", DoseSlot.MORNING, "08:00")
        insertSchedule("sched-noon", DoseSlot.NOON, "13:30")
        insertSchedule("sched-night", DoseSlot.NIGHT, "22:00")
        insertSchedule("sched-custom", DoseSlot.CUSTOM, "14:30")

        reminderDao.insertReminders(
            listOf(
                ReminderEntity("rem-m", "sched-morning", "${date}T08:00:00", ReminderStatus.PENDING, patientId = null),
                ReminderEntity("rem-d", "sched-noon", "${date}T13:30:00", ReminderStatus.PENDING, patientId = null),
                ReminderEntity("rem-n", "sched-night", "${date}T22:00:00", ReminderStatus.PENDING, patientId = null),
                ReminderEntity("rem-c", "sched-custom", "${date}T14:30:00", ReminderStatus.PENDING, patientId = null)
            )
        )

        scheduler.scheduleSlotGroupAlarm(context, null, date, DoseSlot.MORNING, now = LocalDateTime.of(today, LocalTime.of(5, 0)))
        assertEquals(
            toEpochMillis(today, 6, 0),
            stateDao.getByPatientDateSlot(null, date, DoseSlot.MORNING)?.nextRepeatAt
        )

        scheduler.scheduleSlotGroupAlarm(context, null, date, DoseSlot.NOON, now = LocalDateTime.of(today, LocalTime.of(9, 0)))
        assertEquals(
            toEpochMillis(today, 12, 0),
            stateDao.getByPatientDateSlot(null, date, DoseSlot.NOON)?.nextRepeatAt
        )

        scheduler.scheduleSlotGroupAlarm(context, null, date, DoseSlot.NIGHT, now = LocalDateTime.of(today, LocalTime.of(16, 0)))
        assertEquals(
            toEpochMillis(today, 18, 0),
            stateDao.getByPatientDateSlot(null, date, DoseSlot.NIGHT)?.nextRepeatAt
        )

        scheduler.scheduleSlotGroupAlarm(context, null, date, DoseSlot.CUSTOM, now = LocalDateTime.of(today, LocalTime.of(10, 0)))
        assertEquals(
            toEpochMillis(today, 14, 30),
            stateDao.getByPatientDateSlot(null, date, DoseSlot.CUSTOM)?.nextRepeatAt
        )
    }

    @Test
    fun pendingCountPositiveInsideWindow_schedulesAlarm30MinOutWithRepeatCount1() = runTest {
        val today = LocalDate.now()
        val date = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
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

        val nowInsideWindow = LocalDateTime.of(today, LocalTime.of(19, 0))
        scheduler.scheduleSlotGroupAlarm(context, null, date, DoseSlot.NIGHT, now = nowInsideWindow)

        val shadowAlarmManager = Shadows.shadowOf(alarmManager)
        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)
        val alarm = shadowAlarmManager.scheduledAlarms.first()
        val expectedMillis = toEpochMillis(today, 19, 30)
        @Suppress("DEPRECATION")
        assertEquals(expectedMillis, alarm.triggerAtTime)

        val state = stateDao.getByPatientDateSlot(null, date, DoseSlot.NIGHT)
        assertNotNull(state)
        assertEquals(1, state?.repeatCount)
        assertEquals(expectedMillis, state?.nextRepeatAt)
    }

    @Test
    fun stopsAtWindowEnd_andDoesNotStopEarlyForNextSlotBeforeWindowEnd() = runTest {
        val today = LocalDate.now()
        val date = today.format(DateTimeFormatter.ISO_LOCAL_DATE)

        insertSchedule("sched-morning", DoseSlot.MORNING, "08:00")
        insertSchedule("sched-noon", DoseSlot.NOON, "10:15")

        reminderDao.insertReminders(
            listOf(
                ReminderEntity("rem-morning", "sched-morning", "${date}T08:00:00", ReminderStatus.PENDING, patientId = null),
                ReminderEntity("rem-noon", "sched-noon", "${date}T10:15:00", ReminderStatus.PENDING, patientId = null)
            )
        )

        // Old "stop at next slot's time" would have stopped at 10:15; now MORNING continues until 11:00
        scheduler.scheduleSlotGroupAlarm(
            context,
            null,
            date,
            DoseSlot.MORNING,
            now = LocalDateTime.of(today, LocalTime.of(10, 0))
        )
        assertEquals(
            toEpochMillis(today, 10, 30),
            stateDao.getByPatientDateSlot(null, date, DoseSlot.MORNING)?.nextRepeatAt
        )

        // At 10:45 (next repeat 11:15 >= 11:00 window end) -> stops repeating and clears state
        scheduler.scheduleSlotGroupAlarm(
            context,
            null,
            date,
            DoseSlot.MORNING,
            now = LocalDateTime.of(today, LocalTime.of(10, 45))
        )

        val shadowAlarmManager = Shadows.shadowOf(alarmManager)
        assertTrue(shadowAlarmManager.scheduledAlarms.isEmpty())
        assertNull(stateDao.getByPatientDateSlot(null, date, DoseSlot.MORNING))
    }

    @Test
    fun callingTwiceWithPendingCountPositive_incrementsRepeatCountTo2AndUpdatesAlarm() = runTest {
        val today = LocalDate.now()
        val date = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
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

        scheduler.scheduleSlotGroupAlarm(
            context,
            null,
            date,
            DoseSlot.NIGHT,
            now = LocalDateTime.of(today, LocalTime.of(19, 0))
        )
        val firstState = stateDao.getByPatientDateSlot(null, date, DoseSlot.NIGHT)
        assertEquals(1, firstState?.repeatCount)

        scheduler.scheduleSlotGroupAlarm(
            context,
            null,
            date,
            DoseSlot.NIGHT,
            now = LocalDateTime.of(today, LocalTime.of(19, 30))
        )

        val secondState = stateDao.getByPatientDateSlot(null, date, DoseSlot.NIGHT)
        assertNotNull(secondState)
        assertEquals(2, secondState?.repeatCount)
        assertTrue((secondState?.nextRepeatAt ?: 0L) > (firstState?.nextRepeatAt ?: 0L))
        assertEquals(toEpochMillis(today, 20, 0), secondState?.nextRepeatAt)

        val shadowAlarmManager = Shadows.shadowOf(alarmManager)
        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)
        @Suppress("DEPRECATION")
        assertEquals(secondState?.nextRepeatAt, shadowAlarmManager.scheduledAlarms.first().triggerAtTime)
    }
}
