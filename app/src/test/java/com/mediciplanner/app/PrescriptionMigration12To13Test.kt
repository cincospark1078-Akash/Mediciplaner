package com.mediciplanner.app

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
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
class PrescriptionMigration12To13Test {

    private lateinit var context: Context
    private lateinit var dbFile: File
    private var migratedDb: MediciDatabase? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        dbFile = context.getDatabasePath("test_migration_12_to_13.db")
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
    fun migration12To13_preservesExistingPrescriptionWithNullPatientId_andSupportsNonNullPatientIdInsert() = runTest {
        val openHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.name)
                .callback(object : SupportSQLiteOpenHelper.Callback(12) {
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
                                prescriptionImagePaths TEXT NOT NULL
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
                                documentPaths TEXT NOT NULL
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

        openHelper.writableDatabase.use { v12Db ->
            v12Db.execSQL(
                """
                INSERT INTO prescriptions (
                    id, parentId, versionNumber, isLatest, date, doctorName, location, note, createdAt, prescriptionImagePaths
                ) VALUES (
                    'pres-legacy-1', 'pres-legacy-1', 1, 1, '2026-11-01', 'ডা. করিম', 'ঢাকা', 'নোট', '2026-11-01T10:00:00', '[]'
                )
                """.trimIndent()
            )
        }
        openHelper.close()

        val db = Room.databaseBuilder(context, MediciDatabase::class.java, dbFile.name)
            .addMigrations(
                MediciDatabase.MIGRATION_12_13,
                MediciDatabase.MIGRATION_13_14,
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

        val dao = db.prescriptionDao()

        val legacy = dao.getPrescriptionById("pres-legacy-1")
        assertNotNull(legacy)
        assertEquals("ডা. করিম", legacy?.doctorName)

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

        val newPrescription = PrescriptionEntity(
            id = "pres-patient-2",
            parentId = "pres-patient-2",
            versionNumber = 1,
            isLatest = true,
            date = "2026-11-28",
            doctorName = "ডা. নাজমা",
            location = "চট্টগ্রাম",
            note = null,
            createdAt = "2026-11-28T20:00:00",
            prescriptionImagePaths = emptyList(),
            patientId = 42L
        )
        dao.insertPrescription(newPrescription)

        val loadedNew = dao.getPrescriptionById("pres-patient-2")
        assertNotNull(loadedNew)
        assertEquals(42L, loadedNew?.patientId)
        assertEquals("ডা. নাজমা", loadedNew?.doctorName)
    }
}
