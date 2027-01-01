package com.mediciplanner.app

import android.app.AlarmManager
import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.backup.BackupManager
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseSlot
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SlotRemovalMigration21To22Test {

    private lateinit var context: Context
    private lateinit var dbFile: File
    private var migratedDb: MediciDatabase? = null

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        MediciDatabase.closeDatabase()
        context.getSharedPreferences("medici_migrations", Context.MODE_PRIVATE).edit().clear().commit()
        context.getDatabasePath(MediciDatabase.DATABASE_NAME).delete()
        dbFile = context.getDatabasePath("test_migration_21_to_22.db")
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
        context.getSharedPreferences("medici_migrations", Context.MODE_PRIVATE).edit().clear().commit()
        context.getDatabasePath(MediciDatabase.DATABASE_NAME).delete()
        if (dbFile.exists()) {
            dbFile.delete()
        }
    }

    private fun createV21Database(
        dbName: String = dbFile.name,
        seedBlock: (SupportSQLiteDatabase) -> Unit
    ) {
        val openHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(21) {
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
    fun migration21To22_mapsAfternoonAndEveningToCustom_preservingTimesAndRowCounts() = runTest {
        createV21Database { v21Db ->
            v21Db.execSQL(
                """
                INSERT INTO patients (id, name, relation, photoPath, createdAt, isArchived)
                VALUES (1, 'নিজে', 'নিজে', NULL, 1700000000000, 0)
                """.trimIndent()
            )
            v21Db.execSQL(
                """
                INSERT INTO prescriptions (id, parentId, versionNumber, isLatest, date, doctorName, location, note, createdAt, prescriptionImagePaths, patientId)
                VALUES ('pres-v21', 'pres-v21', 1, 1, '2026-12-01', 'ডা. করিম', 'ঢাকা', NULL, '2026-12-01T08:00:00', '[]', 1)
                """.trimIndent()
            )
            v21Db.execSQL(
                """
                INSERT INTO medicines (id, prescriptionId, name, type, strength, strengthUnit, durationDays, intervalDays, foodRule, note, createdAt, imagePath, lineageId, stockCount, initialStock, isAsNeeded)
                VALUES ('med-1', 'pres-v21', 'নাপা', 'TABLET', 500.0, 'mg', 7, 1, 'AFTER', NULL, '2026-12-01T08:00:00', NULL, 'med-1', 20, 20, 0)
                """.trimIndent()
            )
            v21Db.execSQL(
                """
                INSERT INTO dose_schedules (id, medicineId, slot, time, doseAmount, doseUnit, foodRuleOverride, foodRule)
                VALUES
                    ('s-morning', 'med-1', 'MORNING', '08:00', 1.0, 'টি', NULL, 'AFTER'),
                    ('s-noon', 'med-1', 'NOON', '13:00', 1.0, 'টি', NULL, 'AFTER'),
                    ('s-afternoon', 'med-1', 'AFTERNOON', '16:15', 1.0, 'টি', NULL, 'AFTER'),
                    ('s-evening', 'med-1', 'EVENING', '19:45', 2.0, 'টি', NULL, 'BEFORE'),
                    ('s-night', 'med-1', 'NIGHT', '22:00', 1.0, 'টি', NULL, 'AFTER')
                """.trimIndent()
            )
            v21Db.execSQL(
                """
                INSERT INTO slot_reminder_states (id, patientId, date, slot, repeatCount, nextRepeatAt, lastNotifiedAt)
                VALUES
                    (1, 1, '2026-12-01', 'MORNING', 1, 1000, 900),
                    (2, 1, '2026-12-01', 'AFTERNOON', 2, 2000, 1900),
                    (3, 1, '2026-12-02', 'EVENING', 1, 3000, 2900),
                    (4, NULL, '2026-12-03', 'CUSTOM', 1, 4000, 3900)
                """.trimIndent()
            )
        }

        val db = Room.databaseBuilder(context, MediciDatabase::class.java, dbFile.name)
            .addMigrations(MediciDatabase.MIGRATION_21_22, MediciDatabase.MIGRATION_22_23, MediciDatabase.MIGRATION_23_24)
            .allowMainThreadQueries()
            .build()
            .also { migratedDb = it }

        val schedules = db.prescriptionDao().getDoseSchedulesByMedicineId("med-1")
        assertEquals(5, schedules.size)
        val byId = schedules.associateBy { it.id }
        assertEquals(DoseSlot.MORNING, byId.getValue("s-morning").slot)
        assertEquals(DoseSlot.NOON, byId.getValue("s-noon").slot)
        assertEquals(DoseSlot.CUSTOM, byId.getValue("s-afternoon").slot)
        assertEquals("16:15", byId.getValue("s-afternoon").time)
        assertEquals(DoseSlot.CUSTOM, byId.getValue("s-evening").slot)
        assertEquals("19:45", byId.getValue("s-evening").time)
        assertEquals(2.0, byId.getValue("s-evening").doseAmount, 1e-6)
        assertEquals(DoseSlot.NIGHT, byId.getValue("s-night").slot)

        val stateDao = db.slotReminderStateDao()
        assertEquals(DoseSlot.CUSTOM, stateDao.getByPatientDateSlot(1L, "2026-12-01", DoseSlot.CUSTOM)?.slot)
        assertEquals(2, stateDao.getByPatientDateSlot(1L, "2026-12-01", DoseSlot.CUSTOM)?.repeatCount)
        assertEquals(DoseSlot.CUSTOM, stateDao.getByPatientDateSlot(1L, "2026-12-02", DoseSlot.CUSTOM)?.slot)
        assertEquals(DoseSlot.CUSTOM, stateDao.getByPatientDateSlot(null, "2026-12-03", DoseSlot.CUSTOM)?.slot)
    }

    @Test
    fun migration21To22_deletesCollidingSlotReminderStates_keepingExistingCustomUntouched() = runTest {
        createV21Database { v21Db ->
            v21Db.execSQL(
                """
                INSERT INTO prescriptions (id, parentId, versionNumber, isLatest, date, doctorName, location, note, createdAt, prescriptionImagePaths, patientId)
                VALUES ('pres-c', 'pres-c', 1, 1, '2026-12-01', NULL, NULL, NULL, '2026-12-01T08:00:00', '[]', 1)
                """.trimIndent()
            )
            v21Db.execSQL(
                """
                INSERT INTO medicines (id, prescriptionId, name, type, strength, strengthUnit, durationDays, intervalDays, foodRule, note, createdAt, imagePath, lineageId, stockCount, initialStock, isAsNeeded)
                VALUES ('med-c', 'pres-c', 'Ace', 'TABLET', 500.0, 'mg', 5, 1, 'AFTER', NULL, '2026-12-01T08:00:00', NULL, 'med-c', 10, 10, 0)
                """.trimIndent()
            )
            v21Db.execSQL(
                """
                INSERT INTO dose_schedules (id, medicineId, slot, time, doseAmount, doseUnit, foodRuleOverride, foodRule)
                VALUES ('sched-aft', 'med-c', 'AFTERNOON', '16:00', 1.0, 'টি', NULL, 'AFTER')
                """.trimIndent()
            )
            v21Db.execSQL(
                """
                INSERT INTO slot_reminder_states (id, patientId, date, slot, repeatCount, nextRepeatAt, lastNotifiedAt)
                VALUES
                    (10, 1, '2026-12-01', 'AFTERNOON', 1, 1000, 900),
                    (11, 1, '2026-12-01', 'CUSTOM', 5, 2500, 2400),
                    (12, 1, '2026-12-02', 'EVENING', 3, 3000, 2900),
                    (13, 1, '2026-12-02', 'CUSTOM', 7, 3500, 3400),
                    (14, 1, '2026-12-03', 'AFTERNOON', 2, 4000, 3900),
                    (15, 1, '2026-12-03', 'EVENING', 4, 4500, 4400)
                """.trimIndent()
            )
        }

        val db = Room.databaseBuilder(context, MediciDatabase::class.java, dbFile.name)
            .addMigrations(MediciDatabase.MIGRATION_21_22, MediciDatabase.MIGRATION_22_23, MediciDatabase.MIGRATION_23_24)
            .allowMainThreadQueries()
            .build()
            .also { migratedDb = it }

        // Should migrate cleanly without throwing IllegalStateException
        val writableDb = db.openHelper.writableDatabase

        writableDb.query("SELECT id, slot, repeatCount, nextRepeatAt, lastNotifiedAt FROM slot_reminder_states ORDER BY id ASC").use { cursor ->
            val rows = mutableListOf<Long>()
            while (cursor.moveToNext()) {
                rows.add(cursor.getLong(0))
            }
            assertEquals(listOf(11L, 13L, 14L), rows)
        }

        val stateDao = db.slotReminderStateDao()
        val dec1 = stateDao.getByPatientDateSlot(1L, "2026-12-01", DoseSlot.CUSTOM)
        assertEquals(11L, dec1?.id)
        assertEquals(5, dec1?.repeatCount)
        assertEquals(2500L, dec1?.nextRepeatAt)
        assertEquals(2400L, dec1?.lastNotifiedAt)

        val dec2 = stateDao.getByPatientDateSlot(1L, "2026-12-02", DoseSlot.CUSTOM)
        assertEquals(13L, dec2?.id)
        assertEquals(7, dec2?.repeatCount)

        val dec3 = stateDao.getByPatientDateSlot(1L, "2026-12-03", DoseSlot.CUSTOM)
        assertEquals(14L, dec3?.id)
        assertEquals(2, dec3?.repeatCount)
    }

    @Test
    fun migration21To22_mergesDoseSchedulesOnlyWhenMedicineIdAndTimeMatch() = runTest {
        createV21Database { v21Db ->
            v21Db.execSQL(
                """
                INSERT INTO prescriptions (id, parentId, versionNumber, isLatest, date, doctorName, location, note, createdAt, prescriptionImagePaths, patientId)
                VALUES ('pres-m', 'pres-m', 1, 1, '2026-12-01', NULL, NULL, NULL, '2026-12-01T08:00:00', '[]', 1)
                """.trimIndent()
            )
            v21Db.execSQL(
                """
                INSERT INTO medicines (id, prescriptionId, name, type, strength, strengthUnit, durationDays, intervalDays, foodRule, note, createdAt, imagePath, lineageId, stockCount, initialStock, isAsNeeded)
                VALUES ('med-m', 'pres-m', 'Napa Extra', 'TABLET', 500.0, 'mg', 5, 1, 'AFTER', NULL, '2026-12-01T08:00:00', NULL, 'med-m', 10, 10, 0)
                """.trimIndent()
            )
            v21Db.execSQL(
                """
                INSERT INTO dose_schedules (id, medicineId, slot, time, doseAmount, doseUnit, foodRuleOverride, foodRule)
                VALUES
                    ('sched-custom', 'med-m', 'CUSTOM', '16:00', 1.0, 'টি', NULL, 'AFTER'),
                    ('sched-aft-same', 'med-m', 'AFTERNOON', '16:00', 1.0, 'টি', NULL, 'AFTER'),
                    ('sched-eve-diff', 'med-m', 'EVENING', '19:30', 1.0, 'টি', NULL, 'AFTER')
                """.trimIndent()
            )
            v21Db.execSQL(
                """
                INSERT INTO reminders (id, doseScheduleId, scheduledAt, status, takenAt, patientId, missReason)
                VALUES
                    ('rem-1', 'sched-custom', '2026-12-01T16:00:00', 'TAKEN', '2026-12-01T16:05:00', 1, NULL),
                    ('rem-2', 'sched-aft-same', '2026-12-02T16:00:00', 'PENDING', NULL, 1, NULL),
                    ('rem-3', 'sched-eve-diff', '2026-12-02T19:30:00', 'PENDING', NULL, 1, NULL)
                """.trimIndent()
            )
        }

        val db = Room.databaseBuilder(context, MediciDatabase::class.java, dbFile.name)
            .addMigrations(MediciDatabase.MIGRATION_21_22, MediciDatabase.MIGRATION_22_23, MediciDatabase.MIGRATION_23_24)
            .allowMainThreadQueries()
            .build()
            .also { migratedDb = it }

        val schedules = db.prescriptionDao().getDoseSchedulesByMedicineId("med-m")
        assertEquals(2, schedules.size)
        val byId = schedules.associateBy { it.id }
        assertTrue(byId.containsKey("sched-custom"))
        assertNull(byId["sched-aft-same"])
        assertTrue(byId.containsKey("sched-eve-diff"))
        assertEquals(DoseSlot.CUSTOM, byId.getValue("sched-custom").slot)
        assertEquals("16:00", byId.getValue("sched-custom").time)
        assertEquals(DoseSlot.CUSTOM, byId.getValue("sched-eve-diff").slot)
        assertEquals("19:30", byId.getValue("sched-eve-diff").time)

        val reminders = db.reminderDao().getAllPendingReminders().associateBy { it.id }
        assertEquals("sched-custom", reminders.getValue("rem-2").doseScheduleId)
        assertEquals("sched-eve-diff", reminders.getValue("rem-3").doseScheduleId)
    }

    @Test
    fun migration21To22_marksPendingRescheduleAndReschedulesAlarms() = runTest {
        val tomorrow = LocalDate.now().plusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE)
        createV21Database(dbName = MediciDatabase.DATABASE_NAME) { v21Db ->
            v21Db.execSQL(
                """
                INSERT INTO patients (id, name, relation, photoPath, createdAt, isArchived)
                VALUES (1, 'নিজে', 'নিজে', NULL, 1700000000000, 0)
                """.trimIndent()
            )
            v21Db.execSQL(
                """
                INSERT INTO prescriptions (id, parentId, versionNumber, isLatest, date, doctorName, location, note, createdAt, prescriptionImagePaths, patientId)
                VALUES ('pres-r', 'pres-r', 1, 1, '$tomorrow', NULL, NULL, NULL, '${tomorrow}T08:00:00', '[]', 1)
                """.trimIndent()
            )
            v21Db.execSQL(
                """
                INSERT INTO medicines (id, prescriptionId, name, type, strength, strengthUnit, durationDays, intervalDays, foodRule, note, createdAt, imagePath, lineageId, stockCount, initialStock, isAsNeeded)
                VALUES ('med-r', 'pres-r', 'Seclo', 'CAPSULE', 20.0, 'mg', 7, 1, 'BEFORE', NULL, '${tomorrow}T08:00:00', NULL, 'med-r', 14, 14, 0)
                """.trimIndent()
            )
            v21Db.execSQL(
                """
                INSERT INTO dose_schedules (id, medicineId, slot, time, doseAmount, doseUnit, foodRuleOverride, foodRule)
                VALUES ('sched-aft-r', 'med-r', 'AFTERNOON', '16:30', 1.0, 'টি', NULL, 'BEFORE')
                """.trimIndent()
            )
            v21Db.execSQL(
                """
                INSERT INTO reminders (id, doseScheduleId, scheduledAt, status, takenAt, patientId, missReason)
                VALUES ('rem-future', 'sched-aft-r', '${tomorrow}T16:30:00', 'PENDING', NULL, 1, NULL)
                """.trimIndent()
            )
        }

        val db = MediciDatabase.getDatabase(context)
        db.openHelper.writableDatabase
        assertTrue(MediciDatabase.shouldRescheduleAlarmsAfterV22Migration(context))
        assertFalse(MediciDatabase.isV22AlarmRescheduleDone(context))

        BackupManager.rescheduleAlarmsAfterRestore(context)
        MediciDatabase.markV22AlarmRescheduleCompleted(context)

        assertFalse(MediciDatabase.shouldRescheduleAlarmsAfterV22Migration(context))
        assertTrue(MediciDatabase.isV22AlarmRescheduleDone(context))

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarmManager = Shadows.shadowOf(alarmManager)
        @Suppress("DEPRECATION")
        val scheduledAlarms = shadowAlarmManager.scheduledAlarms
        assertTrue("Expected pending migrated CUSTOM reminder to be rescheduled", scheduledAlarms.isNotEmpty())
    }
}
