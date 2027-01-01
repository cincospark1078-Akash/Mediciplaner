package com.mediciplanner.app

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MedicineAsNeededMigration18To19Test {

    private lateinit var context: Context
    private lateinit var dbFile: File
    private var migratedDb: MediciDatabase? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        dbFile = context.getDatabasePath("test_migration_18_to_19.db")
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

    private fun createV18Database(seedBlock: (SupportSQLiteDatabase) -> Unit) {
        val openHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.name)
                .callback(object : SupportSQLiteOpenHelper.Callback(18) {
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

    @Test
    fun migration18To19_setsLegacyMedicineIsAsNeededToZeroAndFalse_andSupportsNewAsNeededInsert() = runTest {
        createV18Database { v18Db ->
            v18Db.execSQL(
                """
                INSERT INTO prescriptions (
                    id, parentId, versionNumber, isLatest, date, doctorName, location, note, createdAt, prescriptionImagePaths, patientId
                ) VALUES (
                    'pres-v18-1', 'pres-v18-1', 1, 1, '2026-12-01', 'ডা. রহমান', NULL, NULL, '2026-12-01T08:00:00', '[]', 1
                )
                """.trimIndent()
            )
            v18Db.execSQL(
                """
                INSERT INTO medicines (
                    id, prescriptionId, name, type, strength, strengthUnit, durationDays, intervalDays, foodRule, note, createdAt, imagePath, lineageId, stockCount, initialStock
                ) VALUES (
                    'med-v18-1', 'pres-v18-1', 'নাপা', 'TABLET', 500.0, 'mg', 7, 1, 'AFTER', NULL, '2026-12-01T08:00:00', NULL, 'med-v18-1', 10, 10
                )
                """.trimIndent()
            )
        }

        val db = Room.databaseBuilder(context, MediciDatabase::class.java, dbFile.name)
            .addMigrations(
                MediciDatabase.MIGRATION_18_19,
                MediciDatabase.MIGRATION_19_20,
                MediciDatabase.MIGRATION_20_21,
                MediciDatabase.MIGRATION_21_22,
                MediciDatabase.MIGRATION_22_23, MediciDatabase.MIGRATION_23_24
            )
            .allowMainThreadQueries()
            .build()
            .also { migratedDb = it }

        val sqliteDb = db.openHelper.writableDatabase
        sqliteDb.query("SELECT isAsNeeded FROM medicines WHERE id = 'med-v18-1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
        }

        val dao = db.prescriptionDao()
        val legacyMedicine = dao.getMedicineById("med-v18-1")
        assertNotNull(legacyMedicine)
        assertEquals("নাপা", legacyMedicine?.name)
        assertFalse(legacyMedicine!!.isAsNeeded)

        val newAsNeeded = MedicineEntity(
            id = "med-v19-as-needed",
            prescriptionId = "pres-v18-1",
            name = "অ্যাসিডিটির ওষুধ",
            type = MedicineType.CAPSULE,
            strength = 20.0,
            strengthUnit = "mg",
            durationDays = null,
            intervalDays = 1,
            foodRule = FoodRule.BEFORE,
            note = "বুক জ্বালাপোড়া হলে",
            createdAt = "2026-12-03T08:00:00",
            isAsNeeded = true
        )
        dao.insertMedicine(newAsNeeded)

        val loadedNew = dao.getMedicineById("med-v19-as-needed")
        assertNotNull(loadedNew)
        assertTrue(loadedNew!!.isAsNeeded)
    }
}
