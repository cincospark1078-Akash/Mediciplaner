package com.mediciplanner.app.data.local

import android.content.Context
import android.util.Log
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.mediciplanner.app.BuildConfig
import com.mediciplanner.app.core.util.parsePrescriptionDateToLocalDate
import com.mediciplanner.app.data.local.converter.Converters
import com.mediciplanner.app.data.local.converter.ListConverter
import com.mediciplanner.app.data.local.dao.FollowUpDao
import com.mediciplanner.app.data.local.dao.PatientDao
import com.mediciplanner.app.data.local.dao.PrescriptionDao
import com.mediciplanner.app.data.local.dao.ReminderDao
import com.mediciplanner.app.data.local.dao.SlotReminderStateDao
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.FollowUpEntity
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.PatientEntity
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.local.entity.ReminderEntity
import com.mediciplanner.app.data.local.entity.SlotReminderState
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Database(
    entities = [
        PrescriptionEntity::class,
        MedicineEntity::class,
        DoseScheduleEntity::class,
        ReminderEntity::class,
        FollowUpEntity::class,
        PatientEntity::class,
        SlotReminderState::class
    ],
    version = 24,
    exportSchema = false
)
@TypeConverters(Converters::class, ListConverter::class)
abstract class MediciDatabase : RoomDatabase() {

    abstract fun prescriptionDao(): PrescriptionDao
    abstract fun reminderDao(): ReminderDao
    abstract fun followUpDao(): FollowUpDao
    abstract fun patientDao(): PatientDao
    abstract fun slotReminderStateDao(): SlotReminderStateDao

    companion object {
        const val DATABASE_NAME = "medici.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE medicines ADD COLUMN imagePath TEXT")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE prescriptions ADD COLUMN parentId TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE prescriptions SET parentId = id WHERE parentId = ''")
                db.execSQL("ALTER TABLE prescriptions ADD COLUMN versionNumber INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE prescriptions ADD COLUMN isLatest INTEGER NOT NULL DEFAULT 1")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE follow_ups ADD COLUMN location TEXT")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE follow_ups ADD COLUMN isCompleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE follow_ups ADD COLUMN reminderTime TEXT NOT NULL DEFAULT '09:00'")
                db.execSQL("ALTER TABLE follow_ups ADD COLUMN completedAt TEXT")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE medicines ADD COLUMN intervalDays INTEGER NOT NULL DEFAULT 1")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                try {
                    db.execSQL("ALTER TABLE prescriptions DROP COLUMN prescriptionImagePath")
                } catch (e: Exception) {
                    // Ignored if column did not exist
                }
                db.execSQL("ALTER TABLE prescriptions ADD COLUMN prescriptionImagePaths TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE follow_ups ADD COLUMN documentPaths TEXT NOT NULL DEFAULT '[]'")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE medicines ADD COLUMN lineageId TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE medicines SET lineageId = id WHERE lineageId = ''")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE dose_schedules ADD COLUMN foodRule TEXT NOT NULL DEFAULT 'AFTER'")
                db.execSQL(
                    """
                    UPDATE dose_schedules
                    SET foodRule = COALESCE(
                        foodRuleOverride,
                        (SELECT m.foodRule FROM medicines m WHERE m.id = dose_schedules.medicineId),
                        'AFTER'
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE medicines ADD COLUMN stockCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE medicines ADD COLUMN initialStock INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS dose_schedules_new (
                        id TEXT PRIMARY KEY NOT NULL,
                        medicineId TEXT NOT NULL,
                        slot TEXT NOT NULL,
                        time TEXT NOT NULL,
                        doseAmount REAL NOT NULL,
                        doseUnit TEXT NOT NULL,
                        foodRuleOverride TEXT,
                        foodRule TEXT NOT NULL DEFAULT 'AFTER',
                        FOREIGN KEY(medicineId) REFERENCES medicines(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO dose_schedules_new (id, medicineId, slot, time, doseAmount, doseUnit, foodRuleOverride, foodRule)
                    SELECT id, medicineId, slot, time, CAST(doseAmount AS REAL), doseUnit, foodRuleOverride, foodRule
                    FROM dose_schedules
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE dose_schedules")
                db.execSQL("ALTER TABLE dose_schedules_new RENAME TO dose_schedules")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_dose_schedules_medicineId ON dose_schedules(medicineId)")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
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
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE prescriptions ADD COLUMN patientId INTEGER DEFAULT NULL")
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE follow_ups ADD COLUMN patientId INTEGER DEFAULT NULL")
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE reminders ADD COLUMN patientId INTEGER DEFAULT NULL")
            }
        }

        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE reminders ADD COLUMN missReason TEXT DEFAULT NULL")
            }
        }

        val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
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
        }

        private fun insertDefaultPatientIfEmpty(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                INSERT INTO patients (name, relation, photoPath, createdAt)
                SELECT ?, ?, NULL, ?
                WHERE NOT EXISTS (SELECT 1 FROM patients)
                """.trimIndent(),
                arrayOf<Any>("নিজে", "নিজে", System.currentTimeMillis())
            )
        }

        val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                insertDefaultPatientIfEmpty(db)

                var defaultPatientId: Long? = null
                db.query("SELECT id FROM patients ORDER BY id ASC LIMIT 1").use { cursor ->
                    if (cursor.moveToFirst()) {
                        defaultPatientId = cursor.getLong(0)
                    }
                }
                val patientId = defaultPatientId ?: return

                db.execSQL(
                    "UPDATE prescriptions SET patientId = ? WHERE patientId IS NULL",
                    arrayOf<Any>(patientId)
                )
                db.execSQL(
                    "UPDATE follow_ups SET patientId = ? WHERE patientId IS NULL",
                    arrayOf<Any>(patientId)
                )
                db.execSQL(
                    "UPDATE reminders SET patientId = ? WHERE patientId IS NULL",
                    arrayOf<Any>(patientId)
                )
                db.execSQL(
                    """
                    DELETE FROM slot_reminder_states
                    WHERE patientId IS NULL
                      AND EXISTS (
                          SELECT 1 FROM slot_reminder_states s2
                          WHERE s2.patientId = ?
                            AND s2.date = slot_reminder_states.date
                            AND s2.slot = slot_reminder_states.slot
                      )
                    """.trimIndent(),
                    arrayOf<Any>(patientId)
                )
                db.execSQL(
                    "UPDATE slot_reminder_states SET patientId = ? WHERE patientId IS NULL",
                    arrayOf<Any>(patientId)
                )
            }
        }

        val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE medicines ADD COLUMN isAsNeeded INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_19_20 = object : Migration(19, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE patients ADD COLUMN isArchived INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_20_21 = object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // MedicineType.SPRAY enum constant added; medicines.type is TEXT so existing v20 rows stay intact.
            }
        }

        private const val MIGRATION_PREFS = "medici_migrations"
        private const val KEY_PENDING_V22_ALARM_RESCHEDULE = "pending_v22_alarm_reschedule"
        private const val KEY_DONE_V22_ALARM_RESCHEDULE = "done_v22_alarm_reschedule"
        private const val KEY_DONE_BLANK_DOSE_UNIT_REPAIR = "done_blank_dose_unit_repair"

        @Volatile
        internal var didRunMigration21To22: Boolean = false
            private set

        internal fun isV22AlarmRescheduleDone(context: Context): Boolean {
            return context.applicationContext
                .getSharedPreferences(MIGRATION_PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_DONE_V22_ALARM_RESCHEDULE, false)
        }

        internal fun shouldRescheduleAlarmsAfterV22Migration(context: Context): Boolean {
            val prefs = context.applicationContext
                .getSharedPreferences(MIGRATION_PREFS, Context.MODE_PRIVATE)
            return prefs.getBoolean(KEY_PENDING_V22_ALARM_RESCHEDULE, false) &&
                !prefs.getBoolean(KEY_DONE_V22_ALARM_RESCHEDULE, false)
        }

        internal fun markV22AlarmRescheduleCompleted(context: Context) {
            context.applicationContext
                .getSharedPreferences(MIGRATION_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_PENDING_V22_ALARM_RESCHEDULE, false)
                .putBoolean(KEY_DONE_V22_ALARM_RESCHEDULE, true)
                .apply()
        }

        internal fun isBlankDoseUnitRepairDone(context: Context): Boolean {
            return context.applicationContext
                .getSharedPreferences(MIGRATION_PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_DONE_BLANK_DOSE_UNIT_REPAIR, false)
        }

        internal fun markBlankDoseUnitRepairDone(context: Context) {
            context.applicationContext
                .getSharedPreferences(MIGRATION_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_DONE_BLANK_DOSE_UNIT_REPAIR, true)
                .apply()
        }

        internal fun resetBlankDoseUnitRepairFlag(context: Context) {
            context.applicationContext
                .getSharedPreferences(MIGRATION_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_DONE_BLANK_DOSE_UNIT_REPAIR, false)
                .apply()
        }

        val MIGRATION_21_22 = object : Migration(21, 22) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. slot_reminder_states: on collision with existing CUSTOM row on (patientId, date),
                // log and delete the AFTERNOON/EVENING row while keeping CUSTOM untouched.
                val collidingIdsWithCustom = mutableListOf<Long>()
                db.query(
                    """
                    SELECT s.id, s.patientId, s.date, s.slot
                    FROM slot_reminder_states s
                    WHERE s.slot IN ('AFTERNOON', 'EVENING')
                      AND EXISTS (
                          SELECT 1 FROM slot_reminder_states c
                          WHERE c.patientId IS s.patientId
                            AND c.date = s.date
                            AND c.slot = 'CUSTOM'
                      )
                    ORDER BY s.date ASC, s.id ASC
                    """.trimIndent()
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        val rowId = cursor.getLong(0)
                        val patientId = if (cursor.isNull(1)) "null" else cursor.getLong(1).toString()
                        val date = cursor.getString(2)
                        val slot = cursor.getString(3)
                        collidingIdsWithCustom.add(rowId)
                        if (BuildConfig.DEBUG) {
                            runCatching {
                                Log.i(
                                    "MediciDatabase",
                                    "MIGRATION_21_22 deleted colliding slot_reminder_states row (CUSTOM kept): slot=$slot"
                                )
                            }
                        }
                    }
                }
                for (rowId in collidingIdsWithCustom) {
                    db.execSQL("DELETE FROM slot_reminder_states WHERE id = ?", arrayOf<Any>(rowId))
                }

                // If both AFTERNOON and EVENING exist on the same (patientId, date) with no CUSTOM row,
                // keep AFTERNOON (which becomes CUSTOM) and delete EVENING so the unique index holds.
                val duplicateEveningIds = mutableListOf<Long>()
                db.query(
                    """
                    SELECT s.id, s.patientId, s.date, s.slot
                    FROM slot_reminder_states s
                    WHERE s.slot = 'EVENING'
                      AND EXISTS (
                          SELECT 1 FROM slot_reminder_states a
                          WHERE a.patientId IS s.patientId
                            AND a.date = s.date
                            AND a.slot = 'AFTERNOON'
                      )
                    ORDER BY s.date ASC, s.id ASC
                    """.trimIndent()
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        val rowId = cursor.getLong(0)
                        val patientId = if (cursor.isNull(1)) "null" else cursor.getLong(1).toString()
                        val date = cursor.getString(2)
                        val slot = cursor.getString(3)
                        duplicateEveningIds.add(rowId)
                        if (BuildConfig.DEBUG) {
                            runCatching {
                                Log.i(
                                    "MediciDatabase",
                                    "MIGRATION_21_22 deleted duplicate slot_reminder_states row (AFTERNOON kept as CUSTOM): slot=$slot"
                                )
                            }
                        }
                    }
                }
                for (rowId in duplicateEveningIds) {
                    db.execSQL("DELETE FROM slot_reminder_states WHERE id = ?", arrayOf<Any>(rowId))
                }

                db.execSQL(
                    """
                    UPDATE slot_reminder_states
                    SET slot = 'CUSTOM'
                    WHERE slot IN ('AFTERNOON', 'EVENING')
                    """.trimIndent()
                )

                // 2. dose_schedules: only merge duplicate CUSTOM/AFTERNOON/EVENING rows when BOTH medicineId and time match.
                val duplicateScheduleGroups = mutableListOf<Pair<String, String>>()
                db.query(
                    """
                    SELECT medicineId, time
                    FROM dose_schedules
                    WHERE slot IN ('AFTERNOON', 'EVENING', 'CUSTOM')
                    GROUP BY medicineId, time
                    HAVING COUNT(*) > 1
                    """.trimIndent()
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        duplicateScheduleGroups.add(cursor.getString(0) to cursor.getString(1))
                    }
                }

                for ((medicineId, time) in duplicateScheduleGroups) {
                    val orderedIds = mutableListOf<Pair<String, String>>()
                    db.query(
                        """
                        SELECT id, slot
                        FROM dose_schedules
                        WHERE medicineId = ? AND time = ? AND slot IN ('AFTERNOON', 'EVENING', 'CUSTOM')
                        ORDER BY CASE slot WHEN 'CUSTOM' THEN 0 WHEN 'AFTERNOON' THEN 1 ELSE 2 END, rowid ASC
                        """.trimIndent(),
                        arrayOf<Any>(medicineId, time)
                    ).use { cursor ->
                        while (cursor.moveToNext()) {
                            orderedIds.add(cursor.getString(0) to cursor.getString(1))
                        }
                    }
                    if (orderedIds.size > 1) {
                        val (survivorId, _) = orderedIds.first()
                        for ((dupId, dupSlot) in orderedIds.drop(1)) {
                            db.execSQL(
                                """
                                UPDATE reminders
                                SET doseScheduleId = ?
                                WHERE doseScheduleId = ?
                                  AND NOT EXISTS (
                                      SELECT 1 FROM reminders r2
                                      WHERE r2.doseScheduleId = ?
                                        AND substr(r2.scheduledAt, 1, 10) = substr(reminders.scheduledAt, 1, 10)
                                  )
                                """.trimIndent(),
                                arrayOf<Any>(survivorId, dupId, survivorId)
                            )
                            db.execSQL("DELETE FROM dose_schedules WHERE id = ?", arrayOf<Any>(dupId))
                            if (BuildConfig.DEBUG) {
                                runCatching {
                                    Log.i(
                                        "MediciDatabase",
                                        "MIGRATION_21_22 merged identical dose_schedules row: deletedSlot=$dupSlot"
                                    )
                                }
                            }
                        }
                    }
                }

                db.execSQL(
                    """
                    UPDATE dose_schedules
                    SET slot = 'CUSTOM'
                    WHERE slot IN ('AFTERNOON', 'EVENING')
                    """.trimIndent()
                )

                didRunMigration21To22 = true
            }
        }

        val MIGRATION_23_24 = object : Migration(23, 24) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE reminders ADD COLUMN stockDecremented INTEGER")
            }
        }

        val MIGRATION_22_23 = object : Migration(22, 23) {
            private val strictIsoDateRegex = Regex("""^\d{4}-\d{2}-\d{2}$""")

            override fun migrate(db: SupportSQLiteDatabase) {
                val updates = mutableListOf<Pair<String, String>>()
                db.query("SELECT id, date FROM prescriptions").use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getString(0)
                        val rawDate = cursor.getString(1)
                        val alreadyStrictIso = rawDate != null &&
                            strictIsoDateRegex.matches(rawDate) &&
                            runCatching { LocalDate.parse(rawDate, DateTimeFormatter.ISO_LOCAL_DATE) }.isSuccess
                        if (alreadyStrictIso) {
                            continue
                        }
                        val parsed = parsePrescriptionDateToLocalDate(rawDate)
                        if (parsed != null) {
                            updates.add(id to parsed.format(DateTimeFormatter.ISO_LOCAL_DATE))
                        } else {
                            if (BuildConfig.DEBUG) {
                                runCatching {
                                    Log.w(
                                        "MediciDatabase",
                                        "MIGRATION_22_23 could not parse prescription date; leaving untouched"
                                    )
                                }
                            }
                        }
                    }
                }
                for ((id, isoDate) in updates) {
                    db.execSQL(
                        "UPDATE prescriptions SET date = ? WHERE id = ?",
                        arrayOf<Any>(isoDate, id)
                    )
                }
            }
        }

        private val DEFAULT_PATIENT_CALLBACK = object : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                insertDefaultPatientIfEmpty(db)
            }
        }

        @Volatile
        private var INSTANCE: MediciDatabase? = null

        fun getDatabase(context: Context): MediciDatabase {
            return INSTANCE ?: synchronized(this) {
                val oldDb = context.getDatabasePath("medici_planner_db")
                val targetDb = context.getDatabasePath(DATABASE_NAME)
                if (oldDb.exists() && !targetDb.exists()) {
                    try {
                        oldDb.copyTo(targetDb, overwrite = true)
                    } catch (e: Exception) {
                        if (BuildConfig.DEBUG) {
                            Log.w("MediciDatabase", "Failed to copy legacy database", e)
                        }
                    }
                }

                val appContext = context.applicationContext
                val instance = Room.databaseBuilder(
                    appContext,
                    MediciDatabase::class.java,
                    DATABASE_NAME
                )
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8,
                    MIGRATION_8_9,
                    MIGRATION_9_10,
                    MIGRATION_10_11,
                    MIGRATION_11_12,
                    MIGRATION_12_13,
                    MIGRATION_13_14,
                    MIGRATION_14_15,
                    MIGRATION_15_16,
                    MIGRATION_16_17,
                    MIGRATION_17_18,
                    MIGRATION_18_19,
                    MIGRATION_19_20,
                    MIGRATION_20_21,
                    MIGRATION_21_22,
                    MIGRATION_22_23,
                    MIGRATION_23_24
                )
                .addCallback(DEFAULT_PATIENT_CALLBACK)
                .addCallback(object : RoomDatabase.Callback() {
                    override fun onOpen(db: SupportSQLiteDatabase) {
                        super.onOpen(db)
                        if (didRunMigration21To22) {
                            didRunMigration21To22 = false
                            appContext.getSharedPreferences(MIGRATION_PREFS, Context.MODE_PRIVATE)
                                .edit()
                                .putBoolean(KEY_PENDING_V22_ALARM_RESCHEDULE, true)
                                .putBoolean(KEY_DONE_V22_ALARM_RESCHEDULE, false)
                                .apply()
                        }
                    }
                })
                .build()
                INSTANCE = instance
                instance
            }
        }

        fun closeDatabase() {
            synchronized(this) {
                try {
                    INSTANCE?.close()
                } catch (e: Exception) {
                    if (BuildConfig.DEBUG) {
                        Log.w("MediciDatabase", "Failed to close database", e)
                    }
                }
                INSTANCE = null
            }
        }
    }
}
