package com.mediciplanner.app

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.MissReason
import com.mediciplanner.app.data.local.entity.ReminderEntity
import com.mediciplanner.app.data.local.entity.ReminderStatus
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReminderMigration15To16Test {

    private lateinit var context: Context
    private lateinit var dbFile: File
    private var migratedDb: MediciDatabase? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        dbFile = context.getDatabasePath("test_migration_15_to_16.db")
        if (dbFile.exists()) {
            dbFile.delete()
        }
        dbFile.parentFile?.mkdirs()
    }

    @After
    fun tearDown() {
        migratedDb?.close()
        migratedDb = null
        if (dbFile.exists()) {
            dbFile.delete()
        }
    }

    @Test
    fun migration15To16_preservesExistingReminderWithNullMissReason_andSupportsMissReasonInsert() = runTest {
        val openHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.name)
                .callback(object : SupportSQLiteOpenHelper.Callback(15) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS prescriptions (
                                id TEXT PRIMARY KEY NOT NULL,
                                parentId TEXT NOT NULL,
                                versionNumber INTEGER NOT NULL,
                                isLatest INTEGER NOT NULL,
                                date TEXT NOT NULL,
                                doctorName TEXT,
                                location TEXT,
                                note TEXT,
                                createdAt TEXT NOT NULL,
                                prescriptionImagePaths TEXT NOT NULL,
                                patientId INTEGER
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS medicines (
                                id TEXT PRIMARY KEY NOT NULL,
                                prescriptionId TEXT NOT NULL,
                                name TEXT NOT NULL,
                                type TEXT NOT NULL,
                                strength REAL,
                                strengthUnit TEXT,
                                durationDays INTEGER,
                                intervalDays INTEGER NOT NULL,
                                foodRule TEXT NOT NULL,
                                note TEXT,
                                createdAt TEXT NOT NULL,
                                imagePath TEXT,
                                lineageId TEXT NOT NULL,
                                stockCount INTEGER NOT NULL,
                                initialStock INTEGER NOT NULL,
                                FOREIGN KEY(prescriptionId) REFERENCES prescriptions(id) ON DELETE CASCADE
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_medicines_prescriptionId ON medicines(prescriptionId)")
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS dose_schedules (
                                id TEXT PRIMARY KEY NOT NULL,
                                medicineId TEXT NOT NULL,
                                slot TEXT NOT NULL,
                                time TEXT NOT NULL,
                                doseAmount REAL NOT NULL,
                                doseUnit TEXT NOT NULL,
                                foodRuleOverride TEXT,
                                foodRule TEXT NOT NULL,
                                FOREIGN KEY(medicineId) REFERENCES medicines(id) ON DELETE CASCADE
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_dose_schedules_medicineId ON dose_schedules(medicineId)")
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS reminders (
                                id TEXT PRIMARY KEY NOT NULL,
                                doseScheduleId TEXT NOT NULL,
                                scheduledAt TEXT NOT NULL,
                                status TEXT NOT NULL,
                                takenAt TEXT,
                                patientId INTEGER,
                                FOREIGN KEY(doseScheduleId) REFERENCES dose_schedules(id) ON DELETE CASCADE
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_reminders_doseScheduleId ON reminders(doseScheduleId)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_reminders_scheduledAt ON reminders(scheduledAt)")
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS follow_ups (
                                id TEXT PRIMARY KEY NOT NULL,
                                title TEXT NOT NULL,
                                type TEXT NOT NULL,
                                date TEXT NOT NULL,
                                note TEXT,
                                reminderEnabled INTEGER NOT NULL,
                                location TEXT,
                                isCompleted INTEGER NOT NULL,
                                reminderTime TEXT NOT NULL,
                                completedAt TEXT,
                                documentPaths TEXT NOT NULL,
                                patientId INTEGER
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS patients (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                name TEXT NOT NULL,
                                relation TEXT,
                                photoPath TEXT,
                                createdAt INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )

        openHelper.writableDatabase.use { v15Db ->
            v15Db.execSQL(
                """
                INSERT INTO prescriptions (
                    id, parentId, versionNumber, isLatest, date, doctorName, location, note, createdAt, prescriptionImagePaths, patientId
                ) VALUES (
                    'pres-1', 'pres-1', 1, 1, '2026-11-28', 'ডা. হাসান', NULL, NULL, '2026-11-28T08:00:00', '[]', NULL
                )
                """.trimIndent()
            )
            v15Db.execSQL(
                """
                INSERT INTO medicines (
                    id, prescriptionId, name, type, strength, strengthUnit, durationDays, intervalDays, foodRule, note, createdAt, imagePath, lineageId, stockCount, initialStock
                ) VALUES (
                    'med-1', 'pres-1', 'নাপা', 'TABLET', 500.0, 'mg', 7, 1, 'AFTER', NULL, '2026-11-28T08:00:00', NULL, 'med-1', 10, 10
                )
                """.trimIndent()
            )
            v15Db.execSQL(
                """
                INSERT INTO dose_schedules (
                    id, medicineId, slot, time, doseAmount, doseUnit, foodRuleOverride, foodRule
                ) VALUES (
                    'sched-1', 'med-1', 'MORNING', '08:00', 1.0, 'টি', NULL, 'AFTER'
                )
                """.trimIndent()
            )
            v15Db.execSQL(
                """
                INSERT INTO reminders (
                    id, doseScheduleId, scheduledAt, status, takenAt, patientId
                ) VALUES (
                    'rem-v15-1', 'sched-1', '2026-11-28T08:00:00', 'MISSED', NULL, 10
                )
                """.trimIndent()
            )
        }
        openHelper.close()

        val db = Room.databaseBuilder(context, MediciDatabase::class.java, dbFile.name)
            .addMigrations(
                MediciDatabase.MIGRATION_15_16,
                MediciDatabase.MIGRATION_16_17,
                MediciDatabase.MIGRATION_17_18,
                MediciDatabase.MIGRATION_18_19,
                MediciDatabase.MIGRATION_19_20,
                MediciDatabase.MIGRATION_20_21,
                MediciDatabase.MIGRATION_21_22,
                MediciDatabase.MIGRATION_22_23, MediciDatabase.MIGRATION_23_24
            )
            .allowMainThreadQueries()
            .build()
        migratedDb = db

        val dao = db.reminderDao()

        val legacy = dao.getReminderById("rem-v15-1")
        assertNotNull(legacy)
        assertEquals("sched-1", legacy?.doseScheduleId)
        assertEquals(ReminderStatus.MISSED, legacy?.status)
        assertEquals(10L, legacy?.patientId)
        assertNull(legacy?.missReason)

        val unavailableReminder = ReminderEntity(
            id = "rem-unavailable-2",
            doseScheduleId = "sched-1",
            scheduledAt = "2026-11-29T08:00:00",
            status = ReminderStatus.MISSED,
            takenAt = null,
            patientId = 10L,
            missReason = MissReason.UNAVAILABLE
        )
        val forgottenReminder = ReminderEntity(
            id = "rem-forgotten-3",
            doseScheduleId = "sched-1",
            scheduledAt = "2026-11-30T08:00:00",
            status = ReminderStatus.MISSED,
            takenAt = null,
            patientId = 10L,
            missReason = MissReason.FORGOTTEN
        )
        val intentionalReminder = ReminderEntity(
            id = "rem-intentional-4",
            doseScheduleId = "sched-1",
            scheduledAt = "2026-12-01T08:00:00",
            status = ReminderStatus.MISSED,
            takenAt = null,
            patientId = 10L,
            missReason = MissReason.INTENTIONAL_SKIP
        )
        dao.insertReminder(unavailableReminder)
        dao.insertReminder(forgottenReminder)
        dao.insertReminder(intentionalReminder)

        val loadedUnavailable = dao.getReminderById("rem-unavailable-2")
        assertNotNull(loadedUnavailable)
        assertEquals(MissReason.UNAVAILABLE, loadedUnavailable?.missReason)

        val loadedForgotten = dao.getReminderById("rem-forgotten-3")
        assertNotNull(loadedForgotten)
        assertEquals(MissReason.FORGOTTEN, loadedForgotten?.missReason)

        val loadedIntentional = dao.getReminderById("rem-intentional-4")
        assertNotNull(loadedIntentional)
        assertEquals(MissReason.INTENTIONAL_SKIP, loadedIntentional?.missReason)
    }
}
