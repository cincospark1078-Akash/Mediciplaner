package com.mediciplanner.app

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.ReminderEntity
import com.mediciplanner.app.data.local.entity.ReminderStatus
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReminderMigration14To15Test {

    private lateinit var context: Context
    private lateinit var dbFile: File
    private var migratedDb: MediciDatabase? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        dbFile = context.getDatabasePath("test_migration_14_to_15.db")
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
    fun migration14To15_preservesExistingReminderWithNullPatientId_andSupportsNonNullPatientIdInsert() = runTest {
        val openHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.name)
                .callback(object : SupportSQLiteOpenHelper.Callback(14) {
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

        openHelper.writableDatabase.use { v14Db ->
            v14Db.execSQL(
                """
                INSERT INTO prescriptions (
                    id, parentId, versionNumber, isLatest, date, doctorName, location, note, createdAt, prescriptionImagePaths, patientId
                ) VALUES (
                    'pres-1', 'pres-1', 1, 1, '2026-11-28', 'ডা. হাসান', NULL, NULL, '2026-11-28T08:00:00', '[]', NULL
                )
                """.trimIndent()
            )
            v14Db.execSQL(
                """
                INSERT INTO medicines (
                    id, prescriptionId, name, type, strength, strengthUnit, durationDays, intervalDays, foodRule, note, createdAt, imagePath, lineageId, stockCount, initialStock
                ) VALUES (
                    'med-1', 'pres-1', 'নাপা', 'TABLET', 500.0, 'mg', 7, 1, 'AFTER', NULL, '2026-11-28T08:00:00', NULL, 'med-1', 10, 10
                )
                """.trimIndent()
            )
            v14Db.execSQL(
                """
                INSERT INTO dose_schedules (
                    id, medicineId, slot, time, doseAmount, doseUnit, foodRuleOverride, foodRule
                ) VALUES (
                    'sched-1', 'med-1', 'MORNING', '08:00', 1.0, 'টি', NULL, 'AFTER'
                )
                """.trimIndent()
            )
            v14Db.execSQL(
                """
                INSERT INTO reminders (
                    id, doseScheduleId, scheduledAt, status, takenAt
                ) VALUES (
                    'rem-legacy-1', 'sched-1', '2026-11-28T08:00:00', 'PENDING', NULL
                )
                """.trimIndent()
            )
        }
        openHelper.close()

        val db = Room.databaseBuilder(context, MediciDatabase::class.java, dbFile.name)
            .addMigrations(
                MediciDatabase.MIGRATION_14_15,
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

        val legacy = dao.getReminderById("rem-legacy-1")
        assertNotNull(legacy)
        assertEquals("sched-1", legacy?.doseScheduleId)

        val sqliteDb = db.openHelper.writableDatabase
        val smallestPatientId = sqliteDb.query("SELECT id FROM patients ORDER BY id ASC LIMIT 1").use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) else null
        }
        assertNotNull(smallestPatientId)
        val nijeCount = sqliteDb.query("SELECT COUNT(*) FROM patients WHERE name = 'নিজে'").use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
        assertEquals(1, nijeCount)
        assertEquals(smallestPatientId, legacy?.patientId)

        val newReminder = ReminderEntity(
            id = "rem-patient-2",
            doseScheduleId = "sched-1",
            scheduledAt = "2026-11-29T08:00:00",
            status = ReminderStatus.PENDING,
            takenAt = null,
            patientId = 99L
        )
        dao.insertReminder(newReminder)

        val loadedNew = dao.getReminderById("rem-patient-2")
        assertNotNull(loadedNew)
        assertEquals(99L, loadedNew?.patientId)
        assertEquals("2026-11-29T08:00:00", loadedNew?.scheduledAt)
    }
}
