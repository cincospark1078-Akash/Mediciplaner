package com.mediciplanner.app

import android.Manifest
import android.app.AlarmManager
import android.app.Application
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
import com.mediciplanner.app.data.repository.ArchivePatientResult
import com.mediciplanner.app.data.repository.PatientRepository
import com.mediciplanner.app.notification.BootReceiver
import com.mediciplanner.app.notification.ReminderConstants
import com.mediciplanner.app.notification.ReminderReceiver
import com.mediciplanner.app.notification.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ArchivedPatientReminderTest {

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

    @Test
    fun archivePatient_cancelsScheduledMedicineAndFollowUpAlarms() = runTest {
        val futureDateTime = LocalDateTime.now().plusHours(4)
        val futureIso = futureDateTime.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        val futureDate = futureDateTime.toLocalDate().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val futureTime = futureDateTime.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm"))

        lateinit var db: MediciDatabase
        var activeId = 0L
        var archivedId = 0L
        val scheduler = ReminderScheduler(context)

        withContext(Dispatchers.IO) {
            db = MediciDatabase.getDatabase(context)
            activeId = db.patientDao().insertPatient(PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L))
            archivedId = db.patientDao().insertPatient(PatientEntity(name = "বাবা", relation = "বাবা", createdAt = 2000L))

            db.prescriptionDao().insertPrescription(
                PrescriptionEntity(id = "p-arch", date = futureDate, createdAt = futureIso, patientId = archivedId)
            )
            db.prescriptionDao().insertMedicine(
                MedicineEntity(
                    id = "m-arch",
                    prescriptionId = "p-arch",
                    name = "নাপা",
                    type = MedicineType.TABLET,
                    foodRule = FoodRule.AFTER,
                    createdAt = futureIso
                )
            )
            db.prescriptionDao().insertDoseSchedule(
                DoseScheduleEntity(
                    id = "s-arch",
                    medicineId = "m-arch",
                    slot = DoseSlot.MORNING,
                    time = "08:00",
                    doseAmount = 1.0,
                    doseUnit = "টি"
                )
            )
            val reminder = ReminderEntity(
                id = "r-arch",
                doseScheduleId = "s-arch",
                scheduledAt = futureIso,
                status = ReminderStatus.PENDING,
                patientId = archivedId
            )
            db.reminderDao().insertReminder(reminder)
            scheduler.scheduleReminder(reminder, "নাপা")

            val followUp = FollowUpEntity(
                id = "f-arch",
                type = FollowUpType.DOCTOR_VISIT,
                title = "ডাক্তার দেখানো",
                date = futureDate,
                reminderTime = futureTime,
                reminderEnabled = true,
                patientId = archivedId
            )
            db.followUpDao().insertFollowUp(followUp)
            scheduler.scheduleFollowUpReminder(followUp)
        }

        val shadowAlarmManager = Shadows.shadowOf(alarmManager)
        assertEquals(2, shadowAlarmManager.scheduledAlarms.size)

        val repo = PatientRepository(
            patientDao = db.patientDao(),
            reminderDao = db.reminderDao(),
            followUpDao = db.followUpDao(),
            slotReminderStateDao = db.slotReminderStateDao(),
            reminderScheduler = scheduler
        )
        val result = repo.archivePatient(archivedId, activeId)
        assertEquals(ArchivePatientResult.Success, result)
        assertTrue(shadowAlarmManager.scheduledAlarms.isEmpty())
    }

    @Test
    fun reminderReceiver_skipsNotificationForArchivedPatient() = runTest {
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        withContext(Dispatchers.IO) {
            val db = MediciDatabase.getDatabase(context)
            val archivedId = db.patientDao().insertPatient(
                PatientEntity(name = "বাবা", relation = "বাবা", createdAt = 2000L, isArchived = true)
            )
            db.prescriptionDao().insertPrescription(
                PrescriptionEntity(id = "p-skip", date = today, createdAt = "${today}T00:00:00", patientId = archivedId)
            )
            db.prescriptionDao().insertMedicine(
                MedicineEntity(
                    id = "m-skip",
                    prescriptionId = "p-skip",
                    name = "নাপা",
                    type = MedicineType.TABLET,
                    foodRule = FoodRule.AFTER,
                    createdAt = "${today}T00:00:00"
                )
            )
            db.prescriptionDao().insertDoseSchedule(
                DoseScheduleEntity(
                    id = "s-skip",
                    medicineId = "m-skip",
                    slot = DoseSlot.MORNING,
                    time = "08:00",
                    doseAmount = 1.0,
                    doseUnit = "টি"
                )
            )
            db.reminderDao().insertReminder(
                ReminderEntity(
                    id = "r-skip",
                    doseScheduleId = "s-skip",
                    scheduledAt = "${today}T08:00:00",
                    status = ReminderStatus.PENDING,
                    patientId = archivedId
                )
            )
        }

        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderConstants.ACTION_FIRE_REMINDER
            putExtra(ReminderConstants.EXTRA_REMINDER_ID, "r-skip")
            putExtra(ReminderConstants.EXTRA_MEDICINE_NAME, "নাপা")
            putExtra(ReminderConstants.EXTRA_SCHEDULED_AT, "${today}T08:00:00")
            putExtra("notification_type", "medicine")
        }
        ReminderReceiver().onReceive(context, intent)
        Thread.sleep(250)

        val shadowNm = Shadows.shadowOf(notificationManager)
        assertTrue(shadowNm.allNotifications.isEmpty())
    }

    @Test
    fun bootReceiver_skipsArchivedPatientRemindersAndFollowUps() = runTest {
        val futureDateTime = LocalDateTime.now().plusHours(4)
        val futureIso = futureDateTime.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        val futureDate = futureDateTime.toLocalDate().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val futureTime = futureDateTime.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm"))

        withContext(Dispatchers.IO) {
            val db = MediciDatabase.getDatabase(context)
            val activeId = db.patientDao().insertPatient(
                PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L, isArchived = false)
            )
            val archivedId = db.patientDao().insertPatient(
                PatientEntity(name = "বাবা", relation = "বাবা", createdAt = 2000L, isArchived = true)
            )

            db.prescriptionDao().insertPrescription(
                PrescriptionEntity(id = "p-act", date = futureDate, createdAt = futureIso, patientId = activeId)
            )
            db.prescriptionDao().insertPrescription(
                PrescriptionEntity(id = "p-arc", date = futureDate, createdAt = futureIso, patientId = archivedId)
            )
            db.prescriptionDao().insertMedicine(
                MedicineEntity(id = "m-act", prescriptionId = "p-act", name = "সক্রিয় ওষুধ", type = MedicineType.TABLET, foodRule = FoodRule.AFTER, createdAt = futureIso)
            )
            db.prescriptionDao().insertMedicine(
                MedicineEntity(id = "m-arc", prescriptionId = "p-arc", name = "আর্কাইভ ওষুধ", type = MedicineType.TABLET, foodRule = FoodRule.AFTER, createdAt = futureIso)
            )
            db.prescriptionDao().insertDoseSchedule(
                DoseScheduleEntity(id = "s-act", medicineId = "m-act", slot = DoseSlot.MORNING, time = "08:00", doseAmount = 1.0, doseUnit = "টি")
            )
            db.prescriptionDao().insertDoseSchedule(
                DoseScheduleEntity(id = "s-arc", medicineId = "m-arc", slot = DoseSlot.MORNING, time = "08:00", doseAmount = 1.0, doseUnit = "টি")
            )
            db.reminderDao().insertReminders(
                listOf(
                    ReminderEntity(id = "r-act", doseScheduleId = "s-act", scheduledAt = futureIso, status = ReminderStatus.PENDING, patientId = activeId),
                    ReminderEntity(id = "r-arc", doseScheduleId = "s-arc", scheduledAt = futureIso, status = ReminderStatus.PENDING, patientId = archivedId)
                )
            )
            db.followUpDao().insertFollowUp(
                FollowUpEntity(
                    id = "f-arc",
                    type = FollowUpType.DOCTOR_VISIT,
                    title = "আর্কাইভ ফলোআপ",
                    date = futureDate,
                    reminderTime = futureTime,
                    reminderEnabled = true,
                    patientId = archivedId
                )
            )
        }

        BootReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
        val shadowAlarmManager = Shadows.shadowOf(alarmManager)
        val deadline = System.currentTimeMillis() + 5_000L
        while (System.currentTimeMillis() < deadline && shadowAlarmManager.scheduledAlarms.isEmpty()) {
            Thread.sleep(20)
        }

        @Suppress("DEPRECATION")
        val scheduledIds = shadowAlarmManager.scheduledAlarms
            .mapNotNull { it.operation }
            .mapNotNull { Shadows.shadowOf(it).savedIntent.getStringExtra(ReminderConstants.EXTRA_REMINDER_ID) }
        assertEquals(listOf("r-act"), scheduledIds)
    }
}
