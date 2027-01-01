package com.mediciplanner.app

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PrescriptionDateMigration22To23Test {

    private lateinit var context: Context
    private lateinit var dbFile: File
    private var migratedDb: MediciDatabase? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        MediciDatabase.closeDatabase()
        context.getDatabasePath(MediciDatabase.DATABASE_NAME).delete()
        dbFile = context.getDatabasePath("test_migration_22_to_23.db")
        if (dbFile.exists()) {
            dbFile.delete()
        }
        dbFile.parentFile?.mkdirs()
    }

    @After
    fun tearDown() {
        migratedDb?.close()
        migratedDb = null
        MediciDatabase.closeDatabase()
        context.getDatabasePath(MediciDatabase.DATABASE_NAME).delete()
        if (dbFile.exists()) {
            dbFile.delete()
        }
    }

    private fun createV22Database(seedBlock: (SupportSQLiteDatabase) -> Unit) {
        val openHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.name)
                .callback(object : SupportSQLiteOpenHelper.Callback(22) {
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
                                isAsNeeded INTEGER NOT NULL DEFAULT 0,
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
                                createdAt INTEGER NOT NULL,
                                isArchived INTEGER NOT NULL DEFAULT 0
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

    @Test
    fun migration22To23_normalizesBengaliDatesToIso_keepsIsoAndLeavesGarbageUntouched() = runTest {
        createV22Database { v22Db ->
            v22Db.execSQL(
                """
                INSERT INTO prescriptions (id, parentId, versionNumber, isLatest, date, doctorName, location, note, createdAt, prescriptionImagePaths, patientId)
                VALUES
                    ('pres-bn-full', 'pres-bn-full', 1, 1, '১১ ডিসেম্বর, ২০২৬', 'ডা. করিম', NULL, NULL, '2026-12-11T08:00:00', '[]', 1),
                    ('pres-bn-abbr', 'pres-bn-abbr', 1, 1, '১৯ নভে., ২০২৬', 'ডা. হাসান', NULL, NULL, '2026-11-19T08:00:00', '[]', 1),
                    ('pres-iso-1', 'pres-iso-1', 1, 1, '2026-11-25', 'ডা. রহিম', NULL, NULL, '2026-11-25T08:00:00', '[]', 1),
                    ('pres-iso-2', 'pres-iso-2', 1, 1, '2026-12-01', NULL, NULL, NULL, '2026-12-01T08:00:00', '[]', 1),
                    ('pres-garbage', 'pres-garbage', 1, 1, 'not-a-valid-date-@@@', NULL, NULL, NULL, '2026-12-02T08:00:00', '[]', 1)
                """.trimIndent()
            )
        }

        val db = Room.databaseBuilder(context, MediciDatabase::class.java, dbFile.name)
            .addMigrations(MediciDatabase.MIGRATION_22_23, MediciDatabase.MIGRATION_23_24)
            .allowMainThreadQueries()
            .build()
            .also { migratedDb = it }

        val dao = db.prescriptionDao()
        assertEquals("2026-12-11", dao.getPrescriptionById("pres-bn-full")?.date)
        assertEquals("2026-11-19", dao.getPrescriptionById("pres-bn-abbr")?.date)
        assertEquals("2026-11-25", dao.getPrescriptionById("pres-iso-1")?.date)
        assertEquals("2026-12-01", dao.getPrescriptionById("pres-iso-2")?.date)
        assertEquals("not-a-valid-date-@@@", dao.getPrescriptionById("pres-garbage")?.date)
    }
}
