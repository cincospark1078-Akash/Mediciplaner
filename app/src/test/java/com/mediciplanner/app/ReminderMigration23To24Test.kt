package com.mediciplanner.app

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.local.entity.ReminderEntity
import com.mediciplanner.app.data.local.entity.ReminderStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReminderMigration23To24Test {
    private val name = "migration-23-24.db"
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun open() = Room.databaseBuilder(context, MediciDatabase::class.java, name)
        .addMigrations(MediciDatabase.MIGRATION_23_24)
        .build()

    /** Rebuilds the reminders table without the v24 column and stamps the file as v23. */
    private fun downgradeToV23(db: SupportSQLiteDatabase) {
        fun strings(sql: String) = db.query(sql).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0)) }
        }
        val create = strings("SELECT sql FROM sqlite_master WHERE type = 'table' AND name = 'reminders'").single()
        val indices = strings("SELECT sql FROM sqlite_master WHERE type = 'index' AND tbl_name = 'reminders' AND sql IS NOT NULL")
        val oldCreate = create.replace("`stockDecremented` INTEGER, ", "")
        check(oldCreate != create) { "column not found in: $create" }
        val columns = "id, doseScheduleId, scheduledAt, status, takenAt, patientId, missReason"

        db.execSQL("ALTER TABLE reminders RENAME TO reminders_new")
        db.execSQL(oldCreate)
        db.execSQL("INSERT INTO reminders ($columns) SELECT $columns FROM reminders_new")
        db.execSQL("DROP TABLE reminders_new")
        indices.forEach { db.execSQL(it) }
        db.execSQL("PRAGMA user_version = 23")
    }

    @Test
    fun migration_keepsTakenRows_andLegacyUndoRestoresScheduledDose() = runBlocking {
        context.deleteDatabase(name)
        val old = open()
        old.prescriptionDao().insertPrescription(
            PrescriptionEntity(id = "p", date = "2027-01-01", createdAt = "2027-01-01T00:00:00")
        )
        old.prescriptionDao().insertMedicine(
            MedicineEntity(
                id = "m", prescriptionId = "p", name = "Napa", type = MedicineType.TABLET,
                strength = 500.0, strengthUnit = "mg", durationDays = 5, foodRule = FoodRule.AFTER,
                stockCount = 8, initialStock = 30, createdAt = "2027-01-01T00:00:00"
            )
        )
        old.prescriptionDao().insertDoseSchedule(
            DoseScheduleEntity(id = "s", medicineId = "m", slot = DoseSlot.MORNING, time = "08:00", doseAmount = 2.0, doseUnit = "টি")
        )
        old.reminderDao().insertReminder(
            ReminderEntity(
                id = "r", doseScheduleId = "s", scheduledAt = "2027-01-01T08:00:00",
                status = ReminderStatus.TAKEN, takenAt = "2027-01-01T08:05:00"
            )
        )
        downgradeToV23(old.openHelper.writableDatabase)
        old.close()

        val migrated = open()
        val row = migrated.reminderDao().getReminderById("r")!!
        assertEquals(ReminderStatus.TAKEN, row.status)
        assertEquals("2027-01-01T08:05:00", row.takenAt)
        assertNull(row.stockDecremented)
        migrated.prescriptionDao().undoTakenDose("r")
        assertEquals(10, migrated.prescriptionDao().getMedicineById("m")!!.stockCount)
        migrated.close()
    }
}
