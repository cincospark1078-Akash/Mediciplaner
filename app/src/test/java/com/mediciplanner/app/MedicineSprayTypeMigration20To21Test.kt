package com.mediciplanner.app

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.repository.PrescriptionRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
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
class MedicineSprayTypeMigration20To21Test {

    private lateinit var context: Context
    private lateinit var dbFile: File
    private var migratedDb: MediciDatabase? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        dbFile = context.getDatabasePath("test_migration_20_to_21.db")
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

    private fun createV20Database(seedBlock: (SupportSQLiteDatabase) -> Unit) {
        val openHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.name)
                .callback(object : SupportSQLiteOpenHelper.Callback(20) {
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
    fun migration20To21_preservesExistingData_andSupportsSavingSprayMedicine() = runTest {
        createV20Database { v20Db ->
            v20Db.execSQL(
                """
                INSERT INTO patients (id, name, relation, photoPath, createdAt, isArchived)
                VALUES (1, 'নিজে', 'নিজে', NULL, 1700000000000, 0)
                """.trimIndent()
            )
            v20Db.execSQL(
                """
                INSERT INTO prescriptions (id, parentId, versionNumber, isLatest, date, doctorName, location, note, createdAt, prescriptionImagePaths, patientId)
                VALUES ('pres-v20', 'pres-v20', 1, 1, '2026-11-20', 'ডা. রহমান', 'ঢাকা', NULL, '2026-11-20T09:00:00', '[]', 1)
                """.trimIndent()
            )
            v20Db.execSQL(
                """
                INSERT INTO medicines (id, prescriptionId, name, type, strength, strengthUnit, durationDays, intervalDays, foodRule, note, createdAt, imagePath, lineageId, stockCount, initialStock, isAsNeeded)
                VALUES ('med-inhaler', 'pres-v20', 'সালবুটামল ইনহেলার', 'INHALER', 100.0, 'mcg/puff', 30, 1, 'AFTER', NULL, '2026-11-20T09:00:00', NULL, 'med-inhaler', 200, 200, 0)
                """.trimIndent()
            )
            v20Db.execSQL(
                """
                INSERT INTO dose_schedules (id, medicineId, slot, time, doseAmount, doseUnit, foodRuleOverride, foodRule)
                VALUES ('sched-inhaler', 'med-inhaler', 'MORNING', '08:00', 2.0, 'puff', NULL, 'AFTER')
                """.trimIndent()
            )
        }

        val db = Room.databaseBuilder(context, MediciDatabase::class.java, dbFile.name)
            .addMigrations(
                MediciDatabase.MIGRATION_20_21,
                MediciDatabase.MIGRATION_21_22,
                MediciDatabase.MIGRATION_22_23, MediciDatabase.MIGRATION_23_24
            )
            .allowMainThreadQueries()
            .build()
            .also { migratedDb = it }

        val repo = PrescriptionRepository(db.prescriptionDao())
        val existingList = repo.allPrescriptionsWithMedicines.first()
        assertEquals(1, existingList.size)
        val legacyMed = existingList.single().medicines.single()
        assertEquals("সালবুটামল ইনহেলার", legacyMed.medicine.name)
        assertEquals(MedicineType.INHALER, legacyMed.medicine.type)
        assertEquals(1, legacyMed.doseSchedules.size)

        // Save new prescription with SPRAY medicine (both as-needed and regular)
        val sprayPres = PrescriptionEntity(
            id = "pres-v21-spray",
            date = "2026-12-06",
            createdAt = "2026-12-06T10:00:00",
            patientId = 1L
        )
        val gtnSpray = MedicineEntity(
            id = "med-gtn-spray",
            prescriptionId = sprayPres.id,
            name = "GTN Spray",
            type = MedicineType.SPRAY,
            strength = 400.0,
            strengthUnit = "mcg/spray",
            durationDays = null,
            foodRule = FoodRule.AFTER,
            createdAt = "2026-12-06T10:00:00",
            isAsNeeded = true
        )
        val nasalSpray = MedicineEntity(
            id = "med-nasal-spray",
            prescriptionId = sprayPres.id,
            name = "Flomist Nasal Spray",
            type = MedicineType.SPRAY,
            strength = 50.0,
            strengthUnit = "mcg/spray",
            durationDays = 14,
            foodRule = FoodRule.AFTER,
            createdAt = "2026-12-06T10:00:00",
            isAsNeeded = false
        )
        val nasalSched = DoseScheduleEntity(
            id = "sched-nasal-spray",
            medicineId = nasalSpray.id,
            slot = DoseSlot.NIGHT,
            time = "22:00",
            doseAmount = 2.0,
            doseUnit = "spray",
            foodRule = FoodRule.AFTER
        )

        repo.saveFullPrescription(
            prescription = sprayPres,
            medicines = listOf(gtnSpray, nasalSpray),
            schedules = listOf(nasalSched)
        )

        val allAfter = repo.allPrescriptionsWithMedicines.first()
        assertEquals(2, allAfter.size)
        val savedV21 = allAfter.first { it.prescription.id == "pres-v21-spray" }
        assertTrue(savedV21.medicines.all { it.medicine.type == MedicineType.SPRAY })
        val savedGtn = savedV21.medicines.first { it.medicine.id == "med-gtn-spray" }.medicine
        assertTrue(savedGtn.isAsNeeded)
        assertEquals("mcg/spray", savedGtn.strengthUnit)
    }
}
