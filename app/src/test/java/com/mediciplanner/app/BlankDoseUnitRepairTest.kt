package com.mediciplanner.app

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.util.UnitHelper
import com.mediciplanner.app.data.backup.BackupManager
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.local.entity.ReminderEntity
import com.mediciplanner.app.data.local.entity.ReminderStatus
import com.mediciplanner.app.data.repository.PrescriptionRepository
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BlankDoseUnitRepairTest {

    private lateinit var context: Context
    private lateinit var db: MediciDatabase
    private lateinit var repository: PrescriptionRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        MediciDatabase.closeDatabase()
        context.getSharedPreferences("medici_migrations", Context.MODE_PRIVATE).edit().clear().commit()
        context.getDatabasePath(MediciDatabase.DATABASE_NAME).delete()
        db = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PrescriptionRepository(db.prescriptionDao())
    }

    @After
    fun tearDown() {
        db.close()
        MediciDatabase.closeDatabase()
        context.getSharedPreferences("medici_migrations", Context.MODE_PRIVATE).edit().clear().commit()
        context.getDatabasePath(MediciDatabase.DATABASE_NAME).delete()
    }

    @Test
    fun repairsSyrupBlankDoseUnitToMl() = runTest {
        assertEquals("mL", UnitHelper.getDoseUnitsForType(MedicineType.SYRUP).first())

        val prescription = PrescriptionEntity(
            id = "pres-syrup",
            parentId = "pres-syrup",
            versionNumber = 1,
            isLatest = true,
            date = "2026-12-17",
            createdAt = "2026-12-17T08:00:00"
        )
        val syrupMed = MedicineEntity(
            id = "med-syrup",
            prescriptionId = prescription.id,
            name = "Napa Syrup",
            type = MedicineType.SYRUP,
            durationDays = 5,
            foodRule = FoodRule.AFTER,
            createdAt = "2026-12-17T08:00:00",
            stockCount = 100,
            initialStock = 100
        )
        val syrupSchedule = DoseScheduleEntity(
            id = "sched-syrup",
            medicineId = syrupMed.id,
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = 5.0,
            doseUnit = "",
            foodRule = FoodRule.AFTER
        )

        db.prescriptionDao().insertFullPrescription(
            prescription = prescription,
            medicines = listOf(syrupMed),
            schedules = listOf(syrupSchedule)
        )

        val updatedCount = repository.repairBlankDoseUnits()
        assertEquals(1, updatedCount)
        assertEquals("mL", db.prescriptionDao().getDoseScheduleById(syrupSchedule.id)?.doseUnit)
    }

    @Test
    fun repairsInjectionBlankDoseUnitToMl() = runTest {
        assertEquals("mL", UnitHelper.getDoseUnitsForType(MedicineType.INJECTION).first())

        val prescription = PrescriptionEntity(
            id = "pres-injection",
            parentId = "pres-injection",
            versionNumber = 1,
            isLatest = true,
            date = "2026-12-17",
            createdAt = "2026-12-17T08:00:00"
        )
        val injectionMed = MedicineEntity(
            id = "med-injection",
            prescriptionId = prescription.id,
            name = "Insulin",
            type = MedicineType.INJECTION,
            durationDays = 10,
            foodRule = FoodRule.BEFORE,
            createdAt = "2026-12-17T08:00:00",
            stockCount = 20,
            initialStock = 20
        )
        val injectionSchedule = DoseScheduleEntity(
            id = "sched-injection",
            medicineId = injectionMed.id,
            slot = DoseSlot.NIGHT,
            time = "22:00",
            doseAmount = 2.0,
            doseUnit = "",
            foodRule = FoodRule.BEFORE
        )

        db.prescriptionDao().insertFullPrescription(
            prescription = prescription,
            medicines = listOf(injectionMed),
            schedules = listOf(injectionSchedule)
        )

        val updatedCount = repository.repairBlankDoseUnits()
        assertEquals(1, updatedCount)
        assertEquals("mL", db.prescriptionDao().getDoseScheduleById(injectionSchedule.id)?.doseUnit)
    }

    @Test
    fun leavesValidTabletUnitUntouched() = runTest {
        val prescription = PrescriptionEntity(
            id = "pres-tablet",
            parentId = "pres-tablet",
            versionNumber = 1,
            isLatest = true,
            date = "2026-12-17",
            createdAt = "2026-12-17T08:00:00"
        )
        val tabletMed = MedicineEntity(
            id = "med-tablet",
            prescriptionId = prescription.id,
            name = "Seclo",
            type = MedicineType.TABLET,
            durationDays = 14,
            foodRule = FoodRule.BEFORE,
            createdAt = "2026-12-17T08:00:00",
            stockCount = 14,
            initialStock = 14
        )
        val tabletSchedule = DoseScheduleEntity(
            id = "sched-tablet",
            medicineId = tabletMed.id,
            slot = DoseSlot.MORNING,
            time = "07:30",
            doseAmount = 1.0,
            doseUnit = "টি",
            foodRule = FoodRule.BEFORE
        )

        db.prescriptionDao().insertFullPrescription(
            prescription = prescription,
            medicines = listOf(tabletMed),
            schedules = listOf(tabletSchedule)
        )

        val updatedCount = repository.repairBlankDoseUnits()
        assertEquals(0, updatedCount)
        assertEquals("টি", db.prescriptionDao().getDoseScheduleById(tabletSchedule.id)?.doseUnit)
    }

    @Test
    fun repairIsNoOpOnSecondRun() = runTest {
        val prescription = PrescriptionEntity(
            id = "pres-second-run",
            parentId = "pres-second-run",
            versionNumber = 1,
            isLatest = true,
            date = "2026-12-17",
            createdAt = "2026-12-17T08:00:00"
        )
        val syrupMed = MedicineEntity(
            id = "med-second-run",
            prescriptionId = prescription.id,
            name = "Cough Syrup",
            type = MedicineType.SYRUP,
            durationDays = 7,
            foodRule = FoodRule.AFTER,
            createdAt = "2026-12-17T08:00:00"
        )
        val syrupSchedule = DoseScheduleEntity(
            id = "sched-second-run",
            medicineId = syrupMed.id,
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = 5.0,
            doseUnit = "",
            foodRule = FoodRule.AFTER
        )

        db.prescriptionDao().insertFullPrescription(
            prescription = prescription,
            medicines = listOf(syrupMed),
            schedules = listOf(syrupSchedule)
        )

        assertEquals(1, repository.repairBlankDoseUnits())
        val afterFirstRun = db.prescriptionDao().getDoseScheduleById(syrupSchedule.id)
        assertEquals("mL", afterFirstRun?.doseUnit)

        assertEquals(0, repository.repairBlankDoseUnits())
        assertEquals(afterFirstRun, db.prescriptionDao().getDoseScheduleById(syrupSchedule.id))
    }

    @Test
    fun repairDoesNotTouchRemindersStockOrDuration() = runTest {
        val prescription = PrescriptionEntity(
            id = "pres-untouched",
            parentId = "pres-untouched",
            versionNumber = 1,
            isLatest = true,
            date = "2026-12-17",
            createdAt = "2026-12-17T08:00:00"
        )
        val syrupMed = MedicineEntity(
            id = "med-untouched-syrup",
            prescriptionId = prescription.id,
            name = "Syrup A",
            type = MedicineType.SYRUP,
            durationDays = 5,
            intervalDays = 2,
            foodRule = FoodRule.AFTER,
            createdAt = "2026-12-17T08:00:00",
            stockCount = 120,
            initialStock = 120
        )
        val syrupSchedule = DoseScheduleEntity(
            id = "sched-untouched-syrup",
            medicineId = syrupMed.id,
            slot = DoseSlot.MORNING,
            time = "09:00",
            doseAmount = 5.0,
            doseUnit = "",
            foodRule = FoodRule.AFTER
        )
        val reminder = ReminderEntity(
            id = "rem-untouched",
            doseScheduleId = syrupSchedule.id,
            scheduledAt = "2026-12-17T09:00:00",
            status = ReminderStatus.PENDING
        )

        db.prescriptionDao().insertFullPrescription(
            prescription = prescription,
            medicines = listOf(syrupMed),
            schedules = listOf(syrupSchedule)
        )
        db.reminderDao().insertReminders(listOf(reminder))

        assertEquals(1, repository.repairBlankDoseUnits())
        assertEquals("mL", db.prescriptionDao().getDoseScheduleById(syrupSchedule.id)?.doseUnit)

        assertEquals(reminder, db.reminderDao().getReminderById(reminder.id))
        val updatedMed = db.prescriptionDao().getMedicineById(syrupMed.id)
        assertEquals(120, updatedMed?.stockCount)
        assertEquals(5, updatedMed?.durationDays)
        assertEquals(2, updatedMed?.intervalDays)
    }

    @Test
    fun restoreResetsRepairFlag() = runTest {
        MediciDatabase.markBlankDoseUnitRepairDone(context)
        assertTrue(MediciDatabase.isBlankDoseUnitRepairDone(context))

        MediciDatabase.resetBlankDoseUnitRepairFlag(context)
        assertFalse(MediciDatabase.isBlankDoseUnitRepairDone(context))

        MediciDatabase.markBlankDoseUnitRepairDone(context)
        assertTrue(MediciDatabase.isBlankDoseUnitRepairDone(context))

        val sourceDbFile = File(context.cacheDir, "test_blank_unit_source.db").apply { delete() }
        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(sourceDbFile, null).use { sqlite ->
            BackupManager.REQUIRED_DB_TABLES.forEach { table ->
                sqlite.execSQL("CREATE TABLE IF NOT EXISTS $table (id TEXT PRIMARY KEY)")
            }
        }
        val restoreSourceZip = File(context.cacheDir, "test_blank_unit_restore.zip")
        ZipOutputStream(FileOutputStream(restoreSourceZip)).use { zos ->
            zos.putNextEntry(ZipEntry(BackupManager.BACKUP_DB_ENTRY_NAME))
            zos.write(sourceDbFile.readBytes())
            zos.closeEntry()
        }
        sourceDbFile.delete()

        val restoreResult = BackupManager.restoreData(context, Uri.fromFile(restoreSourceZip))
        assertTrue(restoreResult.isSuccess)
        assertFalse(MediciDatabase.isBlankDoseUnitRepairDone(context))
    }
}
