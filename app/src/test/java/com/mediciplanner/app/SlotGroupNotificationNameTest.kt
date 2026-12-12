package com.mediciplanner.app

import android.Manifest
import android.app.AlarmManager
import android.app.Application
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
import com.mediciplanner.app.data.local.entity.PatientEntity
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.local.entity.ReminderEntity
import com.mediciplanner.app.data.local.entity.ReminderStatus
import com.mediciplanner.app.notification.ReminderConstants
import com.mediciplanner.app.notification.ReminderReceiver
import com.mediciplanner.app.notification.ReminderSchedulingConfig
import com.mediciplanner.app.ui.screens.prescription.getDoseSlotResId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
class SlotGroupNotificationNameTest {

    private lateinit var context: Context
    private lateinit var alarmManager: AlarmManager
    private lateinit var notificationManager: NotificationManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        Shadows.shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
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

    private suspend fun ensureSinglePatientId(db: MediciDatabase): Long {
        val existing = db.patientDao().getAllPatients().first()
        if (existing.isNotEmpty()) {
            return existing.first().id
        }
        return db.patientDao().insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
    }

    private suspend fun ensureTwoPatients(db: MediciDatabase, secondName: String = "রহিমা বেগম"): Pair<Long, Long> {
        val firstId = ensureSinglePatientId(db)
        val all = db.patientDao().getAllPatients().first()
        if (all.size >= 2) {
            return firstId to all[1].id
        }
        val secondId = db.patientDao().insertPatient(
            PatientEntity(name = secondName, relation = "দাদি", createdAt = 2000L)
        )
        return firstId to secondId
    }

    private suspend fun seedSlotReminder(
        db: MediciDatabase,
        prescriptionId: String,
        medicineId: String,
        medicineName: String,
        scheduleId: String,
        reminderId: String,
        date: String,
        slot: DoseSlot,
        patientId: Long?,
        stockCount: Int = 10
    ) {
        db.prescriptionDao().insertPrescription(
            PrescriptionEntity(
                id = prescriptionId,
                date = date,
                createdAt = "${date}T00:00:00",
                patientId = patientId
            )
        )
        db.prescriptionDao().insertMedicine(
            MedicineEntity(
                id = medicineId,
                prescriptionId = prescriptionId,
                name = medicineName,
                type = MedicineType.TABLET,
                durationDays = 7,
                foodRule = FoodRule.AFTER,
                createdAt = "${date}T00:00:00",
                stockCount = stockCount,
                initialStock = stockCount
            )
        )
        db.prescriptionDao().insertDoseSchedule(
            DoseScheduleEntity(
                id = scheduleId,
                medicineId = medicineId,
                slot = slot,
                time = "22:00",
                doseAmount = 1.0,
                doseUnit = "টি"
            )
        )
        db.reminderDao().insertReminder(
            ReminderEntity(
                id = reminderId,
                doseScheduleId = scheduleId,
                scheduledAt = "${date}T22:00:00",
                status = ReminderStatus.PENDING,
                patientId = patientId
            )
        )
    }

    private fun awaitPostedNotifications(expectedCount: Int = 1): List<Notification> {
        val shadowNm = Shadows.shadowOf(notificationManager)
        val deadline = System.currentTimeMillis() + 5_000L
        while (System.currentTimeMillis() < deadline) {
            val current = shadowNm.allNotifications
            if (current.size >= expectedCount) {
                return current
            }
            Thread.sleep(20)
        }
        return shadowNm.allNotifications
    }

    private suspend fun awaitSlotGroupFireFinished(
        patientId: Long?,
        date: String,
        slot: DoseSlot
    ) {
        val db = MediciDatabase.getDatabase(context)
        val shadowAlarmManager = Shadows.shadowOf(alarmManager)
        val expectsAlarm = slot == DoseSlot.NIGHT && LocalTime.now().isBefore(LocalTime.of(23, 0))
        if (expectsAlarm) {
            val deadline = System.currentTimeMillis() + 5_000L
            while (System.currentTimeMillis() < deadline) {
                val state = withContext(Dispatchers.IO) {
                    db.slotReminderStateDao().getByPatientDateSlot(patientId, date, slot)
                }
                if (state != null && shadowAlarmManager.scheduledAlarms.isNotEmpty()) {
                    return
                }
                Thread.sleep(20)
            }
        } else {
            Thread.sleep(150)
        }
    }

    private suspend fun awaitMarkSlotGroupTakenFinished(
        reminderId: String,
        patientId: Long?,
        date: String,
        slot: DoseSlot
    ) {
        val db = MediciDatabase.getDatabase(context)
        val shadowNm = Shadows.shadowOf(notificationManager)
        val shadowAlarmManager = Shadows.shadowOf(alarmManager)
        val expectedLowStockTitle = context.getString(R.string.notification_low_stock_title)
        val deadline = System.currentTimeMillis() + 5_000L
        while (System.currentTimeMillis() < deadline) {
            val current = shadowNm.allNotifications
            val reminder = withContext(Dispatchers.IO) {
                db.reminderDao().getReminderById(reminderId)
            }
            val state = withContext(Dispatchers.IO) {
                db.slotReminderStateDao().getByPatientDateSlot(patientId, date, slot)
            }
            if (current.size == 1 &&
                current.first().extras.getString(Notification.EXTRA_TITLE) == expectedLowStockTitle &&
                reminder?.status == ReminderStatus.TAKEN &&
                state == null &&
                shadowAlarmManager.scheduledAlarms.isEmpty()
            ) {
                return
            }
            Thread.sleep(20)
        }
    }

    private inline fun withSlotGroupFlagEnabled(block: () -> Unit) {
        val previousFlag = ReminderSchedulingConfig.USE_SLOT_GROUP_SCHEDULING
        try {
            ReminderSchedulingConfig.USE_SLOT_GROUP_SCHEDULING = true
            block()
        } finally {
            ReminderSchedulingConfig.USE_SLOT_GROUP_SCHEDULING = previousFlag
        }
    }

    @Test
    fun slotGroupNotification_singlePatient_postsExactBodyWithoutPrefix() = runTest {
        val date = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val slot = DoseSlot.NIGHT
        var singlePatientId = -1L

        withContext(Dispatchers.IO) {
            val db = MediciDatabase.getDatabase(context)
            singlePatientId = ensureSinglePatientId(db)
            assertEquals(1, db.patientDao().getAllPatients().first().size)
            seedSlotReminder(
                db = db,
                prescriptionId = "pres-sg-1",
                medicineId = "med-sg-1",
                medicineName = "নাপা",
                scheduleId = "sched-sg-1",
                reminderId = "rem-sg-1",
                date = date,
                slot = slot,
                patientId = singlePatientId
            )
        }

        withSlotGroupFlagEnabled {
            val intent = Intent(context, ReminderReceiver::class.java).apply {
                action = ReminderConstants.ACTION_FIRE_SLOT_GROUP_REMINDER
                putExtra(ReminderConstants.EXTRA_PATIENT_ID, singlePatientId)
                putExtra(ReminderConstants.EXTRA_DATE, date)
                putExtra(ReminderConstants.EXTRA_SLOT, slot.name)
                putExtra(ReminderConstants.EXTRA_NOTIFICATION_TYPE, ReminderConstants.TYPE_SLOT_GROUP)
            }
            ReminderReceiver().onReceive(context, intent)

            val postedList = awaitPostedNotifications(1)
            awaitSlotGroupFireFinished(singlePatientId, date, slot)
            assertEquals(1, postedList.size)
            val posted = postedList.first()
            val slotLabel = context.getString(getDoseSlotResId(slot))
            val expectedBody = context.getString(R.string.notification_slot_group_body, slotLabel)
            val postedBody = posted.extras.getString(Notification.EXTRA_TEXT)
            assertEquals(expectedBody, postedBody)
            assertFalse((postedBody ?: "").startsWith("নিজে:"))
        }
    }

    @Test
    fun slotGroupNotification_twoPatientsAndSecondPatient_prependsSecondPatientName() = runTest {
        val date = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val slot = DoseSlot.NIGHT
        val secondPatientName = "রহিমা বেগম"
        var secondId = -1L

        withContext(Dispatchers.IO) {
            val db = MediciDatabase.getDatabase(context)
            val pair = ensureTwoPatients(db, secondPatientName)
            secondId = pair.second
            assertEquals(2, db.patientDao().getAllPatients().first().size)
            seedSlotReminder(
                db = db,
                prescriptionId = "pres-sg-2",
                medicineId = "med-sg-2",
                medicineName = "সেকলো",
                scheduleId = "sched-sg-2",
                reminderId = "rem-sg-2",
                date = date,
                slot = slot,
                patientId = secondId
            )
        }

        withSlotGroupFlagEnabled {
            val intent = Intent(context, ReminderReceiver::class.java).apply {
                action = ReminderConstants.ACTION_FIRE_SLOT_GROUP_REMINDER
                putExtra(ReminderConstants.EXTRA_PATIENT_ID, secondId)
                putExtra(ReminderConstants.EXTRA_DATE, date)
                putExtra(ReminderConstants.EXTRA_SLOT, slot.name)
                putExtra(ReminderConstants.EXTRA_NOTIFICATION_TYPE, ReminderConstants.TYPE_SLOT_GROUP)
            }
            ReminderReceiver().onReceive(context, intent)

            val postedList = awaitPostedNotifications(1)
            awaitSlotGroupFireFinished(secondId, date, slot)
            assertEquals(1, postedList.size)
            val posted = postedList.first()
            val slotLabel = context.getString(getDoseSlotResId(slot))
            val baseBody = context.getString(R.string.notification_slot_group_body, slotLabel)
            val expectedBody = context.getString(
                R.string.notification_body_with_patient,
                secondPatientName,
                baseBody
            )
            val postedBody = posted.extras.getString(Notification.EXTRA_TEXT) ?: ""
            assertEquals(expectedBody, postedBody)
            assertTrue(
                "Expected body to start with '$secondPatientName: ', was: $postedBody",
                postedBody.startsWith("$secondPatientName: ")
            )
        }
    }

    @Test
    fun slotGroupNotification_twoPatientsAndNullPatientId_hasNoPrefix() = runTest {
        val date = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val slot = DoseSlot.NIGHT

        withContext(Dispatchers.IO) {
            val db = MediciDatabase.getDatabase(context)
            ensureTwoPatients(db, "রহিমা বেগম")
            assertEquals(2, db.patientDao().getAllPatients().first().size)
            seedSlotReminder(
                db = db,
                prescriptionId = "pres-sg-null",
                medicineId = "med-sg-null",
                medicineName = "নাপা",
                scheduleId = "sched-sg-null",
                reminderId = "rem-sg-null",
                date = date,
                slot = slot,
                patientId = null
            )
        }

        withSlotGroupFlagEnabled {
            val intent = Intent(context, ReminderReceiver::class.java).apply {
                action = ReminderConstants.ACTION_FIRE_SLOT_GROUP_REMINDER
                putExtra(ReminderConstants.EXTRA_DATE, date)
                putExtra(ReminderConstants.EXTRA_SLOT, slot.name)
                putExtra(ReminderConstants.EXTRA_NOTIFICATION_TYPE, ReminderConstants.TYPE_SLOT_GROUP)
            }
            ReminderReceiver().onReceive(context, intent)

            val postedList = awaitPostedNotifications(1)
            awaitSlotGroupFireFinished(null, date, slot)
            assertEquals(1, postedList.size)
            val posted = postedList.first()
            val slotLabel = context.getString(getDoseSlotResId(slot))
            val expectedBody = context.getString(R.string.notification_slot_group_body, slotLabel)
            val postedBody = posted.extras.getString(Notification.EXTRA_TEXT) ?: ""
            assertEquals(expectedBody, postedBody)
            assertFalse(postedBody.startsWith("নিজে:"))
            assertFalse(postedBody.startsWith("রহিমা বেগম:"))
        }
    }

    @Test
    fun markSlotGroupTakenAction_twoPatients_postsLowStockNotificationWithPatientName() = runTest {
        val date = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val slot = DoseSlot.NIGHT
        val secondPatientName = "রহিমা বেগম"
        var secondId = -1L

        withContext(Dispatchers.IO) {
            val db = MediciDatabase.getDatabase(context)
            val pair = ensureTwoPatients(db, secondPatientName)
            secondId = pair.second
            assertEquals(2, db.patientDao().getAllPatients().first().size)
            seedSlotReminder(
                db = db,
                prescriptionId = "pres-sg-low",
                medicineId = "med-sg-low",
                medicineName = "সেকলো",
                scheduleId = "sched-sg-low",
                reminderId = "rem-sg-low",
                date = date,
                slot = slot,
                patientId = secondId,
                stockCount = 6
            )
        }

        withSlotGroupFlagEnabled {
            // Fire notification first, then trigger "সব নিলাম" action intent
            val fireIntent = Intent(context, ReminderReceiver::class.java).apply {
                action = ReminderConstants.ACTION_FIRE_SLOT_GROUP_REMINDER
                putExtra(ReminderConstants.EXTRA_PATIENT_ID, secondId)
                putExtra(ReminderConstants.EXTRA_DATE, date)
                putExtra(ReminderConstants.EXTRA_SLOT, slot.name)
                putExtra(ReminderConstants.EXTRA_NOTIFICATION_TYPE, ReminderConstants.TYPE_SLOT_GROUP)
            }
            ReminderReceiver().onReceive(context, fireIntent)

            val initialPosted = awaitPostedNotifications(1)
            awaitSlotGroupFireFinished(secondId, date, slot)
            assertEquals(1, initialPosted.size)
            val actionIntent = Shadows.shadowOf(initialPosted.first().actions.first().actionIntent).savedIntent

            ReminderReceiver().onReceive(context, actionIntent)

            awaitMarkSlotGroupTakenFinished("rem-sg-low", secondId, date, slot)
            val shadowNm = Shadows.shadowOf(notificationManager)
            assertEquals(1, shadowNm.allNotifications.size)
            val lowStockNotif = shadowNm.allNotifications.first()
            assertNotNull(lowStockNotif)
            val expectedTitle = context.getString(R.string.notification_low_stock_title)
            val baseLowStockBody = context.getString(R.string.notification_low_stock_body, "সেকলো")
            val expectedLowStockBody = context.getString(
                R.string.notification_body_with_patient,
                secondPatientName,
                baseLowStockBody
            )
            assertEquals(expectedTitle, lowStockNotif.extras.getString(Notification.EXTRA_TITLE))
            val postedBody = lowStockNotif.extras.getString(Notification.EXTRA_TEXT) ?: ""
            assertEquals(expectedLowStockBody, postedBody)
            assertTrue(
                "Expected low-stock body to start with '$secondPatientName: ', was: $postedBody",
                postedBody.startsWith("$secondPatientName: ")
            )
        }
    }
}
