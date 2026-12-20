package com.mediciplanner.app

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FollowUpEntity
import com.mediciplanner.app.data.local.entity.FollowUpType
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.PatientEntity
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.local.entity.ReminderEntity
import com.mediciplanner.app.data.local.entity.ReminderStatus
import com.mediciplanner.app.notification.NotificationHelper
import com.mediciplanner.app.notification.ReminderConstants
import com.mediciplanner.app.notification.ReminderReceiver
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
import java.time.format.DateTimeFormatter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PatientNotificationNameTest {

    private lateinit var context: Context
    private lateinit var notificationManager: NotificationManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        Shadows.shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        MediciDatabase.closeDatabase()
        context.getDatabasePath(MediciDatabase.DATABASE_NAME).delete()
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

    private suspend fun seedMedicineReminder(
        db: MediciDatabase,
        prescriptionId: String,
        medicineId: String,
        medicineName: String,
        scheduleId: String,
        reminderId: String,
        date: String,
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
                slot = DoseSlot.MORNING,
                time = "08:00",
                doseAmount = 1.0,
                doseUnit = "টি"
            )
        )
        db.reminderDao().insertReminder(
            ReminderEntity(
                id = reminderId,
                doseScheduleId = scheduleId,
                scheduledAt = "${date}T08:00:00",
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

    @Test
    fun medicineReminder_withSinglePatient_postsExactBodyWithoutPatientPrefix() = runTest {
        val date = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val scheduledAt = "${date}T08:00:00"
        withContext(Dispatchers.IO) {
            val db = MediciDatabase.getDatabase(context)
            val onlyPatientId = ensureSinglePatientId(db)
            assertEquals(1, db.patientDao().getAllPatients().first().size)
            seedMedicineReminder(
                db = db,
                prescriptionId = "pres-1",
                medicineId = "med-1",
                medicineName = "নাপা",
                scheduleId = "sched-1",
                reminderId = "rem-1",
                date = date,
                patientId = onlyPatientId
            )
        }

        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderConstants.ACTION_FIRE_REMINDER
            putExtra(ReminderConstants.EXTRA_REMINDER_ID, "rem-1")
            putExtra(ReminderConstants.EXTRA_MEDICINE_NAME, "নাপা")
            putExtra(ReminderConstants.EXTRA_SCHEDULED_AT, scheduledAt)
            putExtra(ReminderConstants.EXTRA_NOTIFICATION_TYPE, "medicine")
        }
        ReminderReceiver().onReceive(context, intent)

        val notifications = awaitPostedNotifications(1)
        assertEquals(1, notifications.size)
        val posted = notifications.first()
        val (expectedTitle, expectedBody) = NotificationHelper.buildReminderNotificationText(
            context = context,
            type = "medicine",
            itemName = "নাপা",
            scheduledAt = scheduledAt,
            is24Hour = false
        )
        assertEquals(expectedTitle, posted.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(expectedBody, posted.extras.getString(Notification.EXTRA_TEXT))
        assertFalse(expectedBody.startsWith("নিজে:"))
    }

    @Test
    fun medicineReminder_withTwoPatientsAndSecondPatient_prependsSecondPatientNameToBody() = runTest {
        val date = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val scheduledAt = "${date}T08:00:00"
        val secondPatientName = "রহিমা বেগম"
        withContext(Dispatchers.IO) {
            val db = MediciDatabase.getDatabase(context)
            val (_, secondId) = ensureTwoPatients(db, secondPatientName)
            assertEquals(2, db.patientDao().getAllPatients().first().size)
            seedMedicineReminder(
                db = db,
                prescriptionId = "pres-2",
                medicineId = "med-2",
                medicineName = "সেকলো",
                scheduleId = "sched-2",
                reminderId = "rem-2",
                date = date,
                patientId = secondId
            )
        }

        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderConstants.ACTION_FIRE_REMINDER
            putExtra(ReminderConstants.EXTRA_REMINDER_ID, "rem-2")
            putExtra(ReminderConstants.EXTRA_MEDICINE_NAME, "সেকলো")
            putExtra(ReminderConstants.EXTRA_SCHEDULED_AT, scheduledAt)
            putExtra(ReminderConstants.EXTRA_NOTIFICATION_TYPE, "medicine")
        }
        ReminderReceiver().onReceive(context, intent)

        val notifications = awaitPostedNotifications(1)
        assertEquals(1, notifications.size)
        val posted = notifications.first()
        val postedTitle = posted.extras.getString(Notification.EXTRA_TITLE)
        val postedBody = posted.extras.getString(Notification.EXTRA_TEXT) ?: ""

        val (expectedTitle, expectedBody) = NotificationHelper.buildReminderNotificationText(
            context = context,
            type = "medicine",
            itemName = "সেকলো",
            scheduledAt = scheduledAt,
            is24Hour = false,
            patientName = secondPatientName
        )
        assertEquals(expectedTitle, postedTitle)
        assertEquals(expectedBody, postedBody)
        assertTrue("Expected body to start with '$secondPatientName: ', was: $postedBody", postedBody.startsWith("$secondPatientName: "))
    }

    @Test
    fun followupReminder_withTwoPatientsAndSecondPatient_prependsSecondPatientNameToBody() = runTest {
        val date = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val scheduledAt = "${date}T09:00:00"
        val secondPatientName = "রহিমা বেগম"
        withContext(Dispatchers.IO) {
            val db = MediciDatabase.getDatabase(context)
            val (_, secondId) = ensureTwoPatients(db, secondPatientName)
            db.followUpDao().insertFollowUp(
                FollowUpEntity(
                    id = "fu-second",
                    title = "ডা. করিম",
                    type = FollowUpType.DOCTOR_VISIT,
                    date = date,
                    reminderEnabled = true,
                    isCompleted = false,
                    reminderTime = "09:00",
                    patientId = secondId
                )
            )
        }

        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderConstants.ACTION_FIRE_REMINDER
            putExtra(ReminderConstants.EXTRA_REMINDER_ID, "fu-second")
            putExtra(ReminderConstants.EXTRA_MEDICINE_NAME, "ডা. করিম")
            putExtra(ReminderConstants.EXTRA_SCHEDULED_AT, scheduledAt)
            putExtra(ReminderConstants.EXTRA_NOTIFICATION_TYPE, "followup")
        }
        ReminderReceiver().onReceive(context, intent)

        val notifications = awaitPostedNotifications(1)
        assertEquals(1, notifications.size)
        val posted = notifications.first()
        val postedTitle = posted.extras.getString(Notification.EXTRA_TITLE)
        val postedBody = posted.extras.getString(Notification.EXTRA_TEXT) ?: ""

        val (expectedTitle, expectedBody) = NotificationHelper.buildReminderNotificationText(
            context = context,
            type = "followup",
            itemName = "ডা. করিম",
            scheduledAt = scheduledAt,
            is24Hour = false,
            patientName = secondPatientName
        )
        assertEquals(expectedTitle, postedTitle)
        assertEquals(expectedBody, postedBody)
        assertTrue("Expected follow-up body to start with '$secondPatientName: ', was: $postedBody", postedBody.startsWith("$secondPatientName: "))
    }

    @Test
    fun medicineReminder_withTwoPatientsAndNullPatientId_postsBodyWithoutPrefix() = runTest {
        val date = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val scheduledAt = "${date}T08:00:00"
        val secondPatientName = "রহিমা বেগম"
        withContext(Dispatchers.IO) {
            val db = MediciDatabase.getDatabase(context)
            ensureTwoPatients(db, secondPatientName)
            seedMedicineReminder(
                db = db,
                prescriptionId = "pres-null",
                medicineId = "med-null",
                medicineName = "অ্যামোক্সিসিলিন",
                scheduleId = "sched-null",
                reminderId = "rem-null",
                date = date,
                patientId = null
            )
        }

        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderConstants.ACTION_FIRE_REMINDER
            putExtra(ReminderConstants.EXTRA_REMINDER_ID, "rem-null")
            putExtra(ReminderConstants.EXTRA_MEDICINE_NAME, "অ্যামোক্সিসিলিন")
            putExtra(ReminderConstants.EXTRA_SCHEDULED_AT, scheduledAt)
            putExtra(ReminderConstants.EXTRA_NOTIFICATION_TYPE, "medicine")
        }
        ReminderReceiver().onReceive(context, intent)

        val notifications = awaitPostedNotifications(1)
        assertEquals(1, notifications.size)
        val posted = notifications.first()
        val postedBody = posted.extras.getString(Notification.EXTRA_TEXT) ?: ""

        val (expectedTitle, expectedBody) = NotificationHelper.buildReminderNotificationText(
            context = context,
            type = "medicine",
            itemName = "অ্যামোক্সিসিলিন",
            scheduledAt = scheduledAt,
            is24Hour = false,
            patientName = null
        )
        assertEquals(expectedTitle, posted.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(expectedBody, postedBody)
        assertFalse(postedBody.startsWith("নিজে:"))
        assertFalse(postedBody.startsWith("$secondPatientName:"))
    }

    @Test
    fun buildReminderNotificationText_withAndWithoutPatientName_formatsOnlyBodyWhenProvided() {
        val scheduledAt = "2026-12-01T08:00:00"
        val (titleWithout, bodyWithout) = NotificationHelper.buildReminderNotificationText(
            context = context,
            type = "medicine",
            itemName = "নাপা",
            scheduledAt = scheduledAt,
            is24Hour = true,
            patientName = null
        )
        val expectedBase = context.getString(
            R.string.notification_reminder_body_with_time,
            "নাপা",
            NotificationHelper.formatNotificationTime(scheduledAt, is24Hour = true)
        )
        assertEquals(context.getString(R.string.notification_reminder_title), titleWithout)
        assertEquals(expectedBase, bodyWithout)

        val (titleWith, bodyWith) = NotificationHelper.buildReminderNotificationText(
            context = context,
            type = "medicine",
            itemName = "নাপা",
            scheduledAt = scheduledAt,
            is24Hour = true,
            patientName = "রহিমা বেগম"
        )
        assertEquals(titleWithout, titleWith)
        assertEquals(
            context.getString(R.string.notification_body_with_patient, "রহিমা বেগম", expectedBase),
            bodyWith
        )
        assertTrue(bodyWith.startsWith("রহিমা বেগম: "))
    }

    @Test
    fun lowStockNotification_includesPatientNameWithTwoPatientsAndOmitsWithOnePatient() = runTest {
        val date = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)

        // Part 1: Only 1 patient in DB -> no prefix in low-stock notification body
        withContext(Dispatchers.IO) {
            val db = MediciDatabase.getDatabase(context)
            val onlyPatientId = ensureSinglePatientId(db)
            assertEquals(1, db.patientDao().getAllPatients().first().size)
            seedMedicineReminder(
                db = db,
                prescriptionId = "pres-low-1",
                medicineId = "med-low-1",
                medicineName = "নাপা",
                scheduleId = "sched-low-1",
                reminderId = "rem-low-1",
                date = date,
                patientId = onlyPatientId,
                stockCount = 6
            )
        }

        val markSingleIntent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderConstants.ACTION_MARK_TAKEN
            putExtra(ReminderConstants.EXTRA_REMINDER_ID, "rem-low-1")
            putExtra(ReminderConstants.EXTRA_NOTIFICATION_ID, "rem-low-1".hashCode())
        }
        ReminderReceiver().onReceive(context, markSingleIntent)

        val singleNotifications = awaitPostedNotifications(1)
        assertEquals(1, singleNotifications.size)
        val singleLowStockBody = singleNotifications.first().extras.getString(Notification.EXTRA_TEXT)
        val expectedSingleLowStockBody = context.getString(R.string.notification_low_stock_days_body, "নাপা", "৫")
        assertEquals(expectedSingleLowStockBody, singleLowStockBody)

        // Reset notifications and add second patient
        notificationManager.cancelAll()
        val secondPatientName = "রহিমা বেগম"
        withContext(Dispatchers.IO) {
            val db = MediciDatabase.getDatabase(context)
            val (_, secondId) = ensureTwoPatients(db, secondPatientName)
            assertEquals(2, db.patientDao().getAllPatients().first().size)
            seedMedicineReminder(
                db = db,
                prescriptionId = "pres-low-2",
                medicineId = "med-low-2",
                medicineName = "সেকলো",
                scheduleId = "sched-low-2",
                reminderId = "rem-low-2",
                date = date,
                patientId = secondId,
                stockCount = 6
            )
        }

        val markSecondIntent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderConstants.ACTION_MARK_TAKEN
            putExtra(ReminderConstants.EXTRA_REMINDER_ID, "rem-low-2")
            putExtra(ReminderConstants.EXTRA_NOTIFICATION_ID, "rem-low-2".hashCode())
        }
        ReminderReceiver().onReceive(context, markSecondIntent)

        val twoPatientNotifications = awaitPostedNotifications(1)
        assertEquals(1, twoPatientNotifications.size)
        val postedTwo = twoPatientNotifications.first()
        assertNotNull(postedTwo)
        val twoPatientLowStockBody = postedTwo.extras.getString(Notification.EXTRA_TEXT) ?: ""
        val expectedBaseTwo = context.getString(R.string.notification_low_stock_days_body, "সেকলো", "৫")
        assertEquals(
            context.getString(R.string.notification_body_with_patient, secondPatientName, expectedBaseTwo),
            twoPatientLowStockBody
        )
        assertTrue(twoPatientLowStockBody.startsWith("$secondPatientName: "))
    }
}
