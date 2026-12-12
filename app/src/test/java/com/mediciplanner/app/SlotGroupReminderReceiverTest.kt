package com.mediciplanner.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.local.entity.ReminderEntity
import com.mediciplanner.app.data.local.entity.ReminderStatus
import com.mediciplanner.app.data.local.entity.SlotReminderState
import com.mediciplanner.app.notification.NotificationHelper
import com.mediciplanner.app.notification.ReminderConstants
import com.mediciplanner.app.notification.ReminderReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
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
import java.time.format.DateTimeFormatter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SlotGroupReminderReceiverTest {

    private lateinit var context: Context
    private lateinit var alarmManager: AlarmManager
    private lateinit var notificationManager: NotificationManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        MediciDatabase.closeDatabase()
        context.getDatabasePath(MediciDatabase.DATABASE_NAME).delete()
        alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancelAll()
    }

    @After
    fun tearDown() {
        notificationManager.cancelAll()
        MediciDatabase.closeDatabase()
        context.getDatabasePath(MediciDatabase.DATABASE_NAME).delete()
    }

    private suspend fun seedSchedule(date: String, slot: DoseSlot, reminderStatus: ReminderStatus) {
        withContext(Dispatchers.IO) {
            val db = MediciDatabase.getDatabase(context)
            db.prescriptionDao().insertPrescription(
                PrescriptionEntity(
                    id = "pres-1",
                    date = date,
                    createdAt = "${date}T00:00:00"
                )
            )
            db.prescriptionDao().insertMedicine(
                MedicineEntity(
                    id = "med-1",
                    prescriptionId = "pres-1",
                    name = "নাপা",
                    type = MedicineType.TABLET,
                    foodRule = FoodRule.AFTER,
                    createdAt = "${date}T00:00:00"
                )
            )
            db.prescriptionDao().insertDoseSchedule(
                DoseScheduleEntity(
                    id = "sched-1",
                    medicineId = "med-1",
                    slot = slot,
                    time = "22:00",
                    doseAmount = 1.0,
                    doseUnit = "টি"
                )
            )
            db.reminderDao().insertReminder(
                ReminderEntity(
                    id = "rem-1",
                    doseScheduleId = "sched-1",
                    scheduledAt = "${date}T22:00:00",
                    status = reminderStatus,
                    takenAt = if (reminderStatus == ReminderStatus.TAKEN) "${date}T22:05:00" else null,
                    patientId = null
                )
            )
        }
    }

    private suspend fun awaitCondition(timeoutMs: Long = 5_000L, predicate: suspend () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            Thread.sleep(20)
        }
    }

    @Test
    fun pendingCountZero_showsNoNotificationAndClearsStateViaScheduler() = runTest {
        val date = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        seedSchedule(date, DoseSlot.NIGHT, ReminderStatus.TAKEN)
        withContext(Dispatchers.IO) {
            MediciDatabase.getDatabase(context).slotReminderStateDao().insertOrUpdate(
                SlotReminderState(
                    patientId = null,
                    date = date,
                    slot = DoseSlot.NIGHT,
                    repeatCount = 1
                )
            )
        }

        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderConstants.ACTION_FIRE_SLOT_GROUP_REMINDER
            putExtra(ReminderConstants.EXTRA_DATE, date)
            putExtra(ReminderConstants.EXTRA_SLOT, DoseSlot.NIGHT.name)
            putExtra(ReminderConstants.EXTRA_NOTIFICATION_TYPE, ReminderConstants.TYPE_SLOT_GROUP)
        }

        ReminderReceiver().onReceive(context, intent)
        awaitCondition {
            withContext(Dispatchers.IO) {
                MediciDatabase.getDatabase(context).slotReminderStateDao()
                    .getByPatientDateSlot(null, date, DoseSlot.NIGHT) == null
            }
        }

        val shadowNm = Shadows.shadowOf(notificationManager)
        assertTrue("Expected no notification when pendingCount == 0", shadowNm.allNotifications.isEmpty())

        val shadowAlarmManager = Shadows.shadowOf(alarmManager)
        assertTrue("Expected no repeat alarm scheduled when pendingCount == 0", shadowAlarmManager.scheduledAlarms.isEmpty())

        val remainingState = withContext(Dispatchers.IO) {
            MediciDatabase.getDatabase(context).slotReminderStateDao()
                .getByPatientDateSlot(null, date, DoseSlot.NIGHT)
        }
        assertNull("Expected SlotReminderState to be cleared", remainingState)
    }

    @Test
    fun pendingCountPositive_showsBengaliSlotNotificationAndReschedules() = runTest {
        val date = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        seedSchedule(date, DoseSlot.NIGHT, ReminderStatus.PENDING)

        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderConstants.ACTION_FIRE_SLOT_GROUP_REMINDER
            putExtra(ReminderConstants.EXTRA_DATE, date)
            putExtra(ReminderConstants.EXTRA_SLOT, DoseSlot.NIGHT.name)
            putExtra(ReminderConstants.EXTRA_NOTIFICATION_TYPE, ReminderConstants.TYPE_SLOT_GROUP)
        }

        ReminderReceiver().onReceive(context, intent)

        val shadowNm = Shadows.shadowOf(notificationManager)
        val shadowAlarmManager = Shadows.shadowOf(alarmManager)
        awaitCondition {
            val state = withContext(Dispatchers.IO) {
                MediciDatabase.getDatabase(context).slotReminderStateDao()
                    .getByPatientDateSlot(null, date, DoseSlot.NIGHT)
            }
            shadowNm.allNotifications.isNotEmpty() &&
                shadowAlarmManager.scheduledAlarms.isNotEmpty() &&
                state != null
        }
        assertEquals(1, shadowNm.allNotifications.size)
        val posted = shadowNm.allNotifications.first()
        assertEquals(NotificationHelper.CHANNEL_ID, posted.channelId)
        assertEquals(
            "আপনার রাত ওষুধ সেবনের সময় হয়ে গেছে",
            posted.extras.getString(Notification.EXTRA_TEXT)
        )
        assertEquals(1, posted.actions?.size ?: 0)
        val action = posted.actions!!.first()
        assertEquals("সব নিলাম", action.title.toString())
        val shadowPi = Shadows.shadowOf(action.actionIntent)
        assertTrue(shadowPi.isBroadcastIntent)
        assertEquals(ReminderConstants.ACTION_MARK_SLOT_GROUP_TAKEN, shadowPi.savedIntent.action)
        assertEquals(date, shadowPi.savedIntent.getStringExtra(ReminderConstants.EXTRA_DATE))
        assertEquals(DoseSlot.NIGHT.name, shadowPi.savedIntent.getStringExtra(ReminderConstants.EXTRA_SLOT))

        val shadowAlarmManager2 = Shadows.shadowOf(alarmManager)
        assertEquals(1, shadowAlarmManager2.scheduledAlarms.size)

        val state = withContext(Dispatchers.IO) {
            MediciDatabase.getDatabase(context).slotReminderStateDao()
                .getByPatientDateSlot(null, date, DoseSlot.NIGHT)
        }
        assertNotNull(state)
        assertEquals(1, state?.repeatCount)
    }

    @Test
    fun markSlotGroupTakenAction_marksAllPendingInSlot_cancelsNotification_andStopsRepeating() = runTest {
        val date = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        withContext(Dispatchers.IO) {
            val db = MediciDatabase.getDatabase(context)
            db.prescriptionDao().insertPrescription(
                PrescriptionEntity(
                    id = "pres-1",
                    date = date,
                    createdAt = "${date}T00:00:00"
                )
            )
            db.prescriptionDao().insertMedicine(
                MedicineEntity(
                    id = "med-1",
                    prescriptionId = "pres-1",
                    name = "নাপা",
                    type = MedicineType.TABLET,
                    durationDays = 5,
                    foodRule = FoodRule.AFTER,
                    createdAt = "${date}T00:00:00"
                )
            )
            db.prescriptionDao().insertMedicine(
                MedicineEntity(
                    id = "med-2",
                    prescriptionId = "pres-1",
                    name = "সেকলো",
                    type = MedicineType.CAPSULE,
                    durationDays = 5,
                    foodRule = FoodRule.BEFORE,
                    createdAt = "${date}T00:00:00"
                )
            )
            db.prescriptionDao().insertDoseSchedule(
                DoseScheduleEntity(
                    id = "sched-night-1",
                    medicineId = "med-1",
                    slot = DoseSlot.NIGHT,
                    time = "22:00",
                    doseAmount = 1.0,
                    doseUnit = "টি"
                )
            )
            db.prescriptionDao().insertDoseSchedule(
                DoseScheduleEntity(
                    id = "sched-night-2",
                    medicineId = "med-2",
                    slot = DoseSlot.NIGHT,
                    time = "22:15",
                    doseAmount = 1.0,
                    doseUnit = "টি"
                )
            )
            db.prescriptionDao().insertDoseSchedule(
                DoseScheduleEntity(
                    id = "sched-morning-other",
                    medicineId = "med-1",
                    slot = DoseSlot.MORNING,
                    time = "08:00",
                    doseAmount = 1.0,
                    doseUnit = "টি"
                )
            )
            db.reminderDao().insertReminders(
                listOf(
                    ReminderEntity(
                        id = "rem-night-1",
                        doseScheduleId = "sched-night-1",
                        scheduledAt = "${date}T22:00:00",
                        status = ReminderStatus.PENDING,
                        patientId = null
                    ),
                    ReminderEntity(
                        id = "rem-night-2",
                        doseScheduleId = "sched-night-2",
                        scheduledAt = "${date}T22:15:00",
                        status = ReminderStatus.PENDING,
                        patientId = null
                    ),
                    ReminderEntity(
                        id = "rem-morning-other",
                        doseScheduleId = "sched-morning-other",
                        scheduledAt = "${date}T08:00:00",
                        status = ReminderStatus.PENDING,
                        patientId = null
                    )
                )
            )
        }

        // First fire the slot-group reminder to display notification and schedule repeat alarm
        val fireIntent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderConstants.ACTION_FIRE_SLOT_GROUP_REMINDER
            putExtra(ReminderConstants.EXTRA_DATE, date)
            putExtra(ReminderConstants.EXTRA_SLOT, DoseSlot.NIGHT.name)
            putExtra(ReminderConstants.EXTRA_NOTIFICATION_TYPE, ReminderConstants.TYPE_SLOT_GROUP)
        }
        ReminderReceiver().onReceive(context, fireIntent)

        val shadowNm = Shadows.shadowOf(notificationManager)
        val shadowAlarmManager = Shadows.shadowOf(alarmManager)
        awaitCondition {
            shadowNm.allNotifications.isNotEmpty() && shadowAlarmManager.scheduledAlarms.isNotEmpty()
        }
        assertEquals(1, shadowNm.allNotifications.size)
        val actionIntent = Shadows.shadowOf(shadowNm.allNotifications.first().actions.first().actionIntent).savedIntent

        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)

        // Tap "সব নিলাম" action
        ReminderReceiver().onReceive(context, actionIntent)
        val db = MediciDatabase.getDatabase(context)
        awaitCondition {
            val rem1 = withContext(Dispatchers.IO) { db.reminderDao().getReminderById("rem-night-1") }
            val state = withContext(Dispatchers.IO) {
                db.slotReminderStateDao().getByPatientDateSlot(null, date, DoseSlot.NIGHT)
            }
            rem1?.status == ReminderStatus.TAKEN &&
                shadowNm.allNotifications.isEmpty() &&
                shadowAlarmManager.scheduledAlarms.isEmpty() &&
                state == null
        }
        val rem1 = withContext(Dispatchers.IO) { db.reminderDao().getReminderById("rem-night-1") }
        val rem2 = withContext(Dispatchers.IO) { db.reminderDao().getReminderById("rem-night-2") }
        val otherRem = withContext(Dispatchers.IO) { db.reminderDao().getReminderById("rem-morning-other") }

        assertEquals(ReminderStatus.TAKEN, rem1?.status)
        assertNotNull(rem1?.takenAt)
        assertEquals(ReminderStatus.TAKEN, rem2?.status)
        assertNotNull(rem2?.takenAt)
        assertEquals(ReminderStatus.PENDING, otherRem?.status)

        assertTrue("Expected slot-group notification to be cancelled", shadowNm.allNotifications.isEmpty())
        assertTrue("Expected repeat alarm to be cancelled", shadowAlarmManager.scheduledAlarms.isEmpty())

        val remainingState = withContext(Dispatchers.IO) {
            db.slotReminderStateDao().getByPatientDateSlot(null, date, DoseSlot.NIGHT)
        }
        assertNull("Expected SlotReminderState to be cleared", remainingState)
    }

    @Test
    fun getPendingReminderIdsInSlot_filtersByPatientDateAndSlot() = runTest {
        val date = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        withContext(Dispatchers.IO) {
            val db = MediciDatabase.getDatabase(context)
            db.prescriptionDao().insertPrescription(
                PrescriptionEntity(id = "pres-q", date = date, createdAt = "${date}T00:00:00")
            )
            db.prescriptionDao().insertMedicine(
                MedicineEntity(
                    id = "med-q",
                    prescriptionId = "pres-q",
                    name = "নাপা",
                    type = MedicineType.TABLET,
                    foodRule = FoodRule.AFTER,
                    createdAt = "${date}T00:00:00"
                )
            )
            db.prescriptionDao().insertDoseSchedule(
                DoseScheduleEntity(
                    id = "sched-q1",
                    medicineId = "med-q",
                    slot = DoseSlot.MORNING,
                    time = "08:00",
                    doseAmount = 1.0,
                    doseUnit = "টি"
                )
            )
            db.prescriptionDao().insertDoseSchedule(
                DoseScheduleEntity(
                    id = "sched-q2",
                    medicineId = "med-q",
                    slot = DoseSlot.NIGHT,
                    time = "22:00",
                    doseAmount = 1.0,
                    doseUnit = "টি"
                )
            )
            db.reminderDao().insertReminders(
                listOf(
                    ReminderEntity(
                        id = "rem-match",
                        doseScheduleId = "sched-q1",
                        scheduledAt = "${date}T08:00:00",
                        status = ReminderStatus.PENDING,
                        patientId = 42L
                    ),
                    ReminderEntity(
                        id = "rem-already-taken",
                        doseScheduleId = "sched-q1",
                        scheduledAt = "${date}T08:30:00",
                        status = ReminderStatus.TAKEN,
                        takenAt = "${date}T08:35:00",
                        patientId = 42L
                    ),
                    ReminderEntity(
                        id = "rem-other-patient",
                        doseScheduleId = "sched-q1",
                        scheduledAt = "${date}T08:00:00",
                        status = ReminderStatus.PENDING,
                        patientId = null
                    ),
                    ReminderEntity(
                        id = "rem-other-slot",
                        doseScheduleId = "sched-q2",
                        scheduledAt = "${date}T22:00:00",
                        status = ReminderStatus.PENDING,
                        patientId = 42L
                    )
                )
            )

            val ids = db.reminderDao().getPendingReminderIdsInSlot(42L, date, DoseSlot.MORNING)
            assertEquals(listOf("rem-match"), ids)
        }
    }
}
