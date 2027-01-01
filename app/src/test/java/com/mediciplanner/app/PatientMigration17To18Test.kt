package com.mediciplanner.app

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PatientMigration17To18Test {

    private lateinit var context: Context
    private lateinit var dbFile: File
    private var migratedDb: MediciDatabase? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        dbFile = context.getDatabasePath("test_migration_17_to_18.db")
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

    private fun createV17Database(seedBlock: (SupportSQLiteDatabase) -> Unit) {
        val openHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.name)
                .callback(object : SupportSQLiteOpenHelper.Callback(17) {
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
                                missReason TEXT,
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
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS slot_reminder_states (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                patientId INTEGER,
                                date TEXT NOT NULL,
                                slot TEXT NOT NULL,
                                repeatCount INTEGER NOT NULL DEFAULT 0,
                                nextRepeatAt INTEGER,
                                lastNotifiedAt INTEGER
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            "CREATE UNIQUE INDEX IF NOT EXISTS index_slot_reminder_states_patientId_date_slot ON slot_reminder_states(patientId, date, slot)"
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )

        openHelper.writableDatabase.use(seedBlock)
        openHelper.close()
    }

    private fun seedNullPatientIdRows(v17Db: SupportSQLiteDatabase) {
        v17Db.execSQL(
            """
            INSERT INTO prescriptions (
                id, parentId, versionNumber, isLatest, date, doctorName, location, note, createdAt, prescriptionImagePaths, patientId
            ) VALUES (
                'pres-1', 'pres-1', 1, 1, '2026-12-01', 'ডা. করিম', NULL, NULL, '2026-12-01T08:00:00', '[]', NULL
            )
            """.trimIndent()
        )
        v17Db.execSQL(
            """
            INSERT INTO medicines (
                id, prescriptionId, name, type, strength, strengthUnit, durationDays, intervalDays, foodRule, note, createdAt, imagePath, lineageId, stockCount, initialStock
            ) VALUES (
                'med-1', 'pres-1', 'নাপা', 'TABLET', 500.0, 'mg', 7, 1, 'AFTER', NULL, '2026-12-01T08:00:00', NULL, 'med-1', 10, 10
            )
            """.trimIndent()
        )
        v17Db.execSQL(
            """
            INSERT INTO dose_schedules (
                id, medicineId, slot, time, doseAmount, doseUnit, foodRuleOverride, foodRule
            ) VALUES (
                'sched-1', 'med-1', 'MORNING', '08:00', 1.0, 'টি', NULL, 'AFTER'
            )
            """.trimIndent()
        )
        v17Db.execSQL(
            """
            INSERT INTO reminders (
                id, doseScheduleId, scheduledAt, status, takenAt, patientId, missReason
            ) VALUES (
                'rem-1', 'sched-1', '2026-12-01T08:00:00', 'PENDING', NULL, NULL, NULL
            )
            """.trimIndent()
        )
        v17Db.execSQL(
            """
            INSERT INTO follow_ups (
                id, title, type, date, note, reminderEnabled, location, isCompleted, reminderTime, completedAt, documentPaths, patientId
            ) VALUES (
                'fu-1', 'ডাক্তার দেখানো', 'DOCTOR_VISIT', '2026-12-05', NULL, 1, NULL, 0, '09:00', NULL, '[]', NULL
            )
            """.trimIndent()
        )
        v17Db.execSQL(
            """
            INSERT INTO slot_reminder_states (
                patientId, date, slot, repeatCount, nextRepeatAt, lastNotifiedAt
            ) VALUES (
                NULL, '2026-12-01', 'MORNING', 0, NULL, NULL
            )
            """.trimIndent()
        )
    }

    private fun openMigratedV18Database(): MediciDatabase {
        return Room.databaseBuilder(context, MediciDatabase::class.java, dbFile.name)
            .addMigrations(
                MediciDatabase.MIGRATION_17_18,
                MediciDatabase.MIGRATION_18_19,
                MediciDatabase.MIGRATION_19_20,
                MediciDatabase.MIGRATION_20_21,
                MediciDatabase.MIGRATION_21_22,
                MediciDatabase.MIGRATION_22_23, MediciDatabase.MIGRATION_23_24
            )
            .allowMainThreadQueries()
            .build()
            .also { migratedDb = it }
    }

    @Test
    fun migration17To18_assignsDefaultPatientIdToAllNullRows() = runTest {
        createV17Database { v17Db ->
            seedNullPatientIdRows(v17Db)
        }

        val db = openMigratedV18Database()
        val sqliteDb = db.openHelper.writableDatabase

        var defaultPatientId = -1L
        sqliteDb.query("SELECT id FROM patients ORDER BY id ASC LIMIT 1").use { cursor ->
            assertTrue(cursor.moveToFirst())
            defaultPatientId = cursor.getLong(0)
        }
        assertTrue(defaultPatientId > 0L)

        sqliteDb.query("SELECT patientId FROM prescriptions WHERE id = 'pres-1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(defaultPatientId, cursor.getLong(0))
        }
        sqliteDb.query("SELECT patientId FROM follow_ups WHERE id = 'fu-1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(defaultPatientId, cursor.getLong(0))
        }
        sqliteDb.query("SELECT patientId FROM reminders WHERE id = 'rem-1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(defaultPatientId, cursor.getLong(0))
        }
        sqliteDb.query("SELECT patientId FROM slot_reminder_states WHERE date = '2026-12-01' AND slot = 'MORNING'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(defaultPatientId, cursor.getLong(0))
        }
    }

    @Test
    fun migration17To18_insertsSingleDefaultPatientNamedNije_andIsIdempotent() = runTest {
        createV17Database { }

        val db = openMigratedV18Database()
        val sqliteDb = db.openHelper.writableDatabase

        sqliteDb.query("SELECT COUNT(*), name, relation FROM patients").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.getInt(0))
            assertEquals("নিজে", cursor.getString(1))
            assertEquals("নিজে", cursor.getString(2))
        }

        // Running migration a second time must produce the exact same state
        MediciDatabase.MIGRATION_17_18.migrate(sqliteDb)

        sqliteDb.query("SELECT COUNT(*), name FROM patients").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.getInt(0))
            assertEquals("নিজে", cursor.getString(1))
        }
    }

    @Test
    fun migration17To18_withExistingPatient_doesNotInsertNewRowAndBindsNullRowsToExistingPatient() = runTest {
        createV17Database { v17Db ->
            v17Db.execSQL(
                """
                INSERT INTO patients (id, name, relation, photoPath, createdAt)
                VALUES (7, 'মা', 'মা', NULL, 1700000000000)
                """.trimIndent()
            )
            seedNullPatientIdRows(v17Db)
        }

        val db = openMigratedV18Database()
        val sqliteDb = db.openHelper.writableDatabase

        sqliteDb.query("SELECT COUNT(*), id, name FROM patients").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.getInt(0))
            assertEquals(7L, cursor.getLong(1))
            assertEquals("মা", cursor.getString(2))
        }

        sqliteDb.query("SELECT patientId FROM prescriptions WHERE id = 'pres-1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(7L, cursor.getLong(0))
        }
        sqliteDb.query("SELECT patientId FROM follow_ups WHERE id = 'fu-1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(7L, cursor.getLong(0))
        }
        sqliteDb.query("SELECT patientId FROM reminders WHERE id = 'rem-1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(7L, cursor.getLong(0))
        }
        sqliteDb.query("SELECT patientId FROM slot_reminder_states WHERE date = '2026-12-01' AND slot = 'MORNING'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(7L, cursor.getLong(0))
        }
    }

    @Test
    fun freshInstall_viaGetDatabase_createsSingleDefaultPatientNamedNije() = runTest {
        MediciDatabase.closeDatabase()
        val prodDbFile = context.getDatabasePath(MediciDatabase.DATABASE_NAME)
        if (prodDbFile.exists()) {
            prodDbFile.delete()
        }
        try {
            val patients = withContext(Dispatchers.IO) {
                val db = MediciDatabase.getDatabase(context)
                db.patientDao().getAllPatients().first()
            }
            assertEquals(1, patients.size)
            assertEquals("নিজে", patients[0].name)
            assertEquals("নিজে", patients[0].relation)
        } finally {
            MediciDatabase.closeDatabase()
            if (prodDbFile.exists()) {
                prodDbFile.delete()
            }
        }
    }
}
