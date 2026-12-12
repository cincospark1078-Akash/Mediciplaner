package com.mediciplanner.app

import android.app.AlarmManager
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.MissReason
import com.mediciplanner.app.data.local.entity.PatientEntity
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.local.entity.ReminderEntity
import com.mediciplanner.app.data.local.entity.ReminderStatus
import com.mediciplanner.app.data.repository.OngoingSafetyCheck
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.notification.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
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
import org.robolectric.shadows.ShadowAlarmManager
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OngoingSafetyCheckStep4Test {

    private lateinit var app: MediciApplication
    private lateinit var shadowAlarmManager: ShadowAlarmManager

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        app = ApplicationProvider.getApplicationContext()
        OngoingSafetyCheck.resetForTesting()
        MediciDatabase.closeDatabase()
        app.getDatabasePath(MediciDatabase.DATABASE_NAME).delete()
        app.getDatabasePath("medici_planner_db").delete()
        val alarmManager = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        shadowAlarmManager = Shadows.shadowOf(alarmManager)
    }

    @After
    fun tearDown() {
        OngoingSafetyCheck.resetForTesting()
        MediciDatabase.closeDatabase()
        app.getDatabasePath(MediciDatabase.DATABASE_NAME).delete()
        app.getDatabasePath("medici_planner_db").delete()
        Dispatchers.resetMain()
    }

    private suspend fun awaitCondition(timeoutMs: Long = 5_000L, predicate: suspend () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            Thread.sleep(20)
        }
    }

    @Test
    fun appOpenSafetyCheck_extendsActiveOngoingWithoutOverwritingAndSkipsArchivedOldAndPrn() = runBlocking {
        val db = MediciDatabase.getDatabase(app)
        val today = LocalDate.now()
        val twoDaysAgo = today.minusDays(2)
        val day0 = twoDaysAgo.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val day1 = today.minusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE)

        val archivedPatientId = db.patientDao().insertPatient(
            PatientEntity(name = "আর্কাইভড", isArchived = true, createdAt = 1000L)
        )
        val activePatientId = db.patientDao().insertPatient(
            PatientEntity(name = "নিজে", isArchived = false, createdAt = 2000L)
        )

        // 1. Active ongoing medicine on latest prescription
        val activePres = PrescriptionEntity(
            id = "pres-active",
            date = day0,
            createdAt = "${day0}T08:00:00",
            isLatest = true,
            patientId = activePatientId
        )
        val activeMed = MedicineEntity(
            id = "med-active-ongoing",
            prescriptionId = activePres.id,
            name = "অ্যামলোডিপিন",
            type = MedicineType.TABLET,
            durationDays = null,
            intervalDays = 1,
            foodRule = FoodRule.AFTER,
            createdAt = "${day0}T08:00:00",
            stockCount = 10,
            initialStock = 10,
            isAsNeeded = false
        )
        val activeSched = DoseScheduleEntity(
            id = "sched-active",
            medicineId = activeMed.id,
            slot = DoseSlot.NIGHT,
            time = "22:00",
            doseAmount = 1.0,
            doseUnit = "pcs"
        )

        // 2. PRN (isAsNeeded = true) medicine -> must be skipped
        val prnMed = MedicineEntity(
            id = "med-prn",
            prescriptionId = activePres.id,
            name = "নাপা",
            type = MedicineType.TABLET,
            durationDays = null,
            intervalDays = 1,
            foodRule = FoodRule.AFTER,
            createdAt = "${day0}T08:00:00",
            stockCount = 10,
            initialStock = 10,
            isAsNeeded = true
        )
        val prnSched = DoseScheduleEntity(
            id = "sched-prn",
            medicineId = prnMed.id,
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = 1.0,
            doseUnit = "pcs"
        )

        // 3. Ongoing medicine with empty schedules -> must be skipped safely
        val noSchedMed = MedicineEntity(
            id = "med-no-sched",
            prescriptionId = activePres.id,
            name = "অসম্পূর্ণ",
            type = MedicineType.TABLET,
            durationDays = null,
            intervalDays = 1,
            foodRule = FoodRule.AFTER,
            createdAt = "${day0}T08:00:00",
            stockCount = 10,
            initialStock = 10,
            isAsNeeded = false
        )

        db.prescriptionDao().insertFullPrescription(
            prescription = activePres,
            medicines = listOf(activeMed, prnMed, noSchedMed),
            schedules = listOf(activeSched, prnSched)
        )

        // 4. Superseded prescription (isLatest = false) -> must be skipped
        val oldPres = PrescriptionEntity(
            id = "pres-old",
            parentId = "pres-old",
            versionNumber = 1,
            isLatest = false,
            date = day0,
            createdAt = "${day0}T07:00:00",
            patientId = activePatientId
        )
        val oldMed = activeMed.copy(id = "med-old", prescriptionId = oldPres.id)
        val oldSched = activeSched.copy(id = "sched-old", medicineId = oldMed.id)
        db.prescriptionDao().insertFullPrescription(oldPres, listOf(oldMed), listOf(oldSched))

        // 5. Archived patient's ongoing medicine -> must be skipped
        val archivedPres = PrescriptionEntity(
            id = "pres-archived",
            date = day0,
            createdAt = "${day0}T07:00:00",
            isLatest = true,
            patientId = archivedPatientId
        )
        val archivedMed = activeMed.copy(id = "med-archived", prescriptionId = archivedPres.id)
        val archivedSched = activeSched.copy(id = "sched-archived", medicineId = archivedMed.id)
        db.prescriptionDao().insertFullPrescription(archivedPres, listOf(archivedMed), listOf(archivedSched))

        // Seed existing TAKEN & MISSED rows on active ongoing medicine
        val takenExisting = ReminderEntity.createDeterministic(
            doseScheduleId = activeSched.id,
            scheduledDate = day0,
            scheduledAt = "${day0}T22:00:00",
            status = ReminderStatus.TAKEN,
            takenAt = "${day0}T22:05:00",
            patientId = activePatientId
        )
        val missedExisting = ReminderEntity.createDeterministic(
            doseScheduleId = activeSched.id,
            scheduledDate = day1,
            scheduledAt = "${day1}T22:00:00",
            status = ReminderStatus.MISSED,
            patientId = activePatientId
        ).copy(missReason = MissReason.FORGOTTEN)
        db.reminderDao().insertReminders(listOf(takenExisting, missedExisting))

        assertTrue(app.getDatabasePath(MediciDatabase.DATABASE_NAME).exists())

        // Trigger the exact MediciApplication app-open hook on background appScope
        app.scheduleOngoingSafetyCheckIfNeeded(nowMsProvider = { 1_000L }, todayProvider = { today })

        // Stock 10 => 10 days from today (today..today+9) + 2 historical rows = 12 total
        awaitCondition {
            db.reminderDao().getAllReminders().first().size == 12
        }

        val allReminders = db.reminderDao().getAllReminders().first()
        assertEquals(12, allReminders.size)
        assertTrue(allReminders.all { it.doseScheduleId == activeSched.id })

        val reloadedDay0 = db.reminderDao().getReminderById(takenExisting.id)
        assertNotNull(reloadedDay0)
        assertEquals(ReminderStatus.TAKEN, reloadedDay0!!.status)
        assertEquals("${day0}T22:05:00", reloadedDay0.takenAt)

        val reloadedDay1 = db.reminderDao().getReminderById(missedExisting.id)
        assertNotNull(reloadedDay1)
        assertEquals(ReminderStatus.MISSED, reloadedDay1!!.status)
        assertEquals(MissReason.FORGOTTEN, reloadedDay1.missReason)

        assertTrue(shadowAlarmManager.scheduledAlarms.isNotEmpty())
        assertTrue(shadowAlarmManager.scheduledAlarms.size <= 10)
    }

    @Test
    fun safetyCheck_skipsWhenNoDbExists_andRespectsCooldownAndDateRollover() = runTest {
        // 1. Pre-check when no DB file exists on disk must not initialize/create DB
        assertFalse(app.getDatabasePath(MediciDatabase.DATABASE_NAME).exists())
        app.scheduleOngoingSafetyCheckIfNeeded()
        assertFalse(app.getDatabasePath(MediciDatabase.DATABASE_NAME).exists())

        // 2. Test cooldown throttling & date rollover with in-memory DB
        val db = Room.inMemoryDatabaseBuilder(app, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val presRepo = PrescriptionRepository(db.prescriptionDao())
            val remRepo = ReminderRepository(db.reminderDao())
            val scheduler = ReminderScheduler(app, db)
            val today = LocalDate.now()
            val todayIso = today.format(DateTimeFormatter.ISO_LOCAL_DATE)

            // Initially no ongoing medicines -> no-op returns 0
            val emptyRun = OngoingSafetyCheck.runIfDue(
                prescriptionRepository = presRepo,
                reminderRepository = remRepo,
                reminderScheduler = scheduler,
                nowMs = 1_000L,
                today = today
            )
            assertEquals(0, emptyRun)

            // Same timestamp within cooldown window: even if an ongoing medicine is added, throttled
            val med1 = MedicineEntity(
                id = "med-cool-1",
                prescriptionId = "pres-cool-1",
                name = "লসারটান",
                type = MedicineType.TABLET,
                durationDays = null,
                foodRule = FoodRule.AFTER,
                createdAt = "${todayIso}T08:00:00",
                stockCount = 5,
                initialStock = 5
            )
            val sched1 = DoseScheduleEntity(
                id = "sched-cool-1",
                medicineId = med1.id,
                slot = DoseSlot.MORNING,
                time = "08:00",
                doseAmount = 1.0,
                doseUnit = "pcs"
            )
            presRepo.saveFullPrescription(
                PrescriptionEntity(id = "pres-cool-1", date = todayIso, createdAt = "${todayIso}T08:00:00"),
                listOf(med1),
                listOf(sched1)
            )

            val throttled = OngoingSafetyCheck.runIfDue(
                prescriptionRepository = presRepo,
                reminderRepository = remRepo,
                reminderScheduler = scheduler,
                nowMs = 2_000L,
                today = today
            )
            assertEquals(0, throttled)
            assertEquals(0, remRepo.allReminders.first().size)

            // After 15-minute cooldown expires on same day -> runs and inserts 5 reminders
            val afterCooldownMs = 1_000L + OngoingSafetyCheck.DEFAULT_COOLDOWN_MS
            val ranAfterCooldown = OngoingSafetyCheck.runIfDue(
                prescriptionRepository = presRepo,
                reminderRepository = remRepo,
                reminderScheduler = scheduler,
                nowMs = afterCooldownMs,
                today = today
            )
            assertEquals(5, ranAfterCooldown)
            assertEquals(5, remRepo.allReminders.first().size)

            // Date rollover bypasses cooldown even 5 seconds later and extends 1 more day (today+5)
            val nextDay = OngoingSafetyCheck.runIfDue(
                prescriptionRepository = presRepo,
                reminderRepository = remRepo,
                reminderScheduler = scheduler,
                nowMs = afterCooldownMs + 5_000L,
                today = today.plusDays(1)
            )
            assertEquals(1, nextDay)
            assertEquals(6, remRepo.allReminders.first().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun safetyCheck_catchesDatabaseExceptionsWithoutCrashingAndReleasesInFlightLock() = runTest {
        val brokenDb = Room.inMemoryDatabaseBuilder(app, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val brokenPresRepo = PrescriptionRepository(brokenDb.prescriptionDao())
        val brokenRemRepo = ReminderRepository(brokenDb.reminderDao())
        // Close DB prematurely so queries throw IllegalStateException
        brokenDb.close()

        val today = LocalDate.now()
        val failedResult = OngoingSafetyCheck.runIfDue(
            prescriptionRepository = brokenPresRepo,
            reminderRepository = brokenRemRepo,
            reminderScheduler = null,
            nowMs = 10_000L,
            today = today
        )
        assertEquals(0, failedResult)

        // Lock must be released and failed run must not poison next healthy run
        val healthyDb = Room.inMemoryDatabaseBuilder(app, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val presRepo = PrescriptionRepository(healthyDb.prescriptionDao())
            val remRepo = ReminderRepository(healthyDb.reminderDao())
            val todayIso = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
            val med = MedicineEntity(
                id = "med-recover",
                prescriptionId = "pres-recover",
                name = "মেটফরমিন",
                type = MedicineType.TABLET,
                durationDays = null,
                foodRule = FoodRule.AFTER,
                createdAt = "${todayIso}T08:00:00",
                stockCount = 4,
                initialStock = 4
            )
            val sched = DoseScheduleEntity(
                id = "sched-recover",
                medicineId = med.id,
                slot = DoseSlot.MORNING,
                time = "08:00",
                doseAmount = 1.0,
                doseUnit = "pcs"
            )
            presRepo.saveFullPrescription(
                PrescriptionEntity(id = "pres-recover", date = todayIso, createdAt = "${todayIso}T08:00:00"),
                listOf(med),
                listOf(sched)
            )

            val recoveredCount = OngoingSafetyCheck.runIfDue(
                prescriptionRepository = presRepo,
                reminderRepository = remRepo,
                reminderScheduler = null,
                nowMs = 10_500L,
                today = today
            )
            assertEquals(4, recoveredCount)
        } finally {
            healthyDb.close()
        }
    }
}
