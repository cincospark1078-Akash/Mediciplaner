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
        assertEquals(1, shadowNm.allNotifications.size)
        val posted = shadowNm.allNotifications.first()
        assertEquals(NotificationHelper.CHANNEL_ID, posted.channelId)
        assertEquals(
            "আপনার রাত ওষুধ সেবনের সময় হয়ে গেছে",
            posted.extras.getString(Notification.EXTRA_TEXT)
        )
        assertTrue("Expected no action buttons on notification yet", posted.actions.isNullOrEmpty())

        val shadowAlarmManager = Shadows.shadowOf(alarmManager)
        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)

        val state = withContext(Dispatchers.IO) {
            MediciDatabase.getDatabase(context).slotReminderStateDao()
                .getByPatientDateSlot(null, date, DoseSlot.NIGHT)
        }
        assertNotNull(state)
        assertEquals(1, state?.repeatCount)
    }
}
