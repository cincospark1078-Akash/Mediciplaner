package com.mediciplanner.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.mediciplanner.app.core.util.OngoingStockCalculator
import com.mediciplanner.app.core.util.UnitHelper
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.local.entity.ReminderEntity
import com.mediciplanner.app.data.local.entity.ReminderStatus
import com.mediciplanner.app.data.local.relation.PrescriptionWithMedicines
import kotlinx.coroutines.flow.Flow

@Dao
interface PrescriptionDao {

    // --- Prescription CRUD ---

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPrescription(prescription: PrescriptionEntity)

    @Update
    suspend fun updatePrescription(prescription: PrescriptionEntity)

    @Delete
    suspend fun deletePrescription(prescription: PrescriptionEntity)

    @Query("DELETE FROM prescriptions WHERE id = :id")
    suspend fun deletePrescriptionById(id: String)

    @Query("SELECT * FROM prescriptions WHERE id = :id")
    suspend fun getPrescriptionById(id: String): PrescriptionEntity?

    @Query("SELECT * FROM prescriptions WHERE isLatest = 1 ORDER BY date DESC")
    fun getAllPrescriptions(): Flow<List<PrescriptionEntity>>

    @Query("SELECT prescriptionImagePaths FROM prescriptions")
    suspend fun getAllPrescriptionImagePathsJson(): List<String>

    // --- Medicines & Schedules Inserts / Queries ---

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMedicines(medicines: List<MedicineEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMedicine(medicine: MedicineEntity)

    @Update
    suspend fun updateMedicine(medicine: MedicineEntity)

    @Delete
    suspend fun deleteMedicine(medicine: MedicineEntity)

    @Query("SELECT * FROM medicines WHERE id = :id")
    suspend fun getMedicineById(id: String): MedicineEntity?

    @Query("SELECT * FROM medicines WHERE prescriptionId = :prescriptionId")
    suspend fun getMedicinesByPrescriptionId(prescriptionId: String): List<MedicineEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDoseSchedules(schedules: List<DoseScheduleEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDoseSchedule(schedule: DoseScheduleEntity)

    @Update
    suspend fun updateDoseSchedule(schedule: DoseScheduleEntity)

    @Delete
    suspend fun deleteDoseSchedule(schedule: DoseScheduleEntity)

    @Query("SELECT * FROM dose_schedules WHERE id = :id")
    suspend fun getDoseScheduleById(id: String): DoseScheduleEntity?

    @Query("SELECT * FROM dose_schedules WHERE medicineId = :medicineId")
    suspend fun getDoseSchedulesByMedicineId(medicineId: String): List<DoseScheduleEntity>

    @Query("""
        SELECT ds.id AS scheduleId, m.type AS medicineType
        FROM dose_schedules ds
        INNER JOIN medicines m ON ds.medicineId = m.id
        WHERE TRIM(ds.doseUnit) = ''
    """)
    suspend fun getSchedulesWithBlankDoseUnit(): List<BlankDoseUnitScheduleRow>

    @Query("UPDATE dose_schedules SET doseUnit = :doseUnit WHERE id = :scheduleId")
    suspend fun updateDoseScheduleUnitById(scheduleId: String, doseUnit: String)

    @Transaction
    suspend fun repairBlankDoseUnits(updates: List<Pair<String, String>>): Int {
        for ((scheduleId, doseUnit) in updates) {
            updateDoseScheduleUnitById(scheduleId, doseUnit)
        }
        return updates.size
    }

    @Query("""
        SELECT m.* FROM medicines m
        INNER JOIN prescriptions p ON m.prescriptionId = p.id
        LEFT JOIN patients pat ON p.patientId = pat.id
        WHERE p.isLatest = 1
          AND m.isAsNeeded = 0
          AND m.durationDays IS NULL
          AND (p.patientId IS NULL OR COALESCE(pat.isArchived, 0) = 0)
    """)
    suspend fun getActiveOngoingMedicines(): List<MedicineEntity>

    // --- Full Relations ---

    @Transaction
    @Query("SELECT * FROM prescriptions WHERE id = :id")
    suspend fun getPrescriptionWithMedicinesById(id: String): PrescriptionWithMedicines?

    @Transaction
    @Query("SELECT * FROM prescriptions WHERE parentId = :parentId AND isLatest = 1 LIMIT 1")
    suspend fun getLatestPrescriptionWithMedicinesByParentId(parentId: String): PrescriptionWithMedicines?

    @Transaction
    @Query("SELECT * FROM prescriptions WHERE parentId = :parentId AND versionNumber = :versionNumber LIMIT 1")
    suspend fun getPrescriptionWithMedicinesByVersion(parentId: String, versionNumber: Int): PrescriptionWithMedicines?

    @Transaction
    @Query("SELECT * FROM prescriptions WHERE isLatest = 1 ORDER BY date DESC")
    fun getAllPrescriptionsWithMedicines(): Flow<List<PrescriptionWithMedicines>>

    @Transaction
    @Query("SELECT * FROM prescriptions WHERE isLatest = 1 AND patientId IS :patientId ORDER BY date DESC")
    fun getPrescriptionsWithMedicinesForPatient(patientId: Long?): Flow<List<PrescriptionWithMedicines>>

    @Transaction
    @Query("SELECT * FROM prescriptions WHERE parentId = :parentId ORDER BY versionNumber DESC")
    fun getPrescriptionVersionsWithMedicines(parentId: String): Flow<List<PrescriptionWithMedicines>>

    @Query("SELECT * FROM prescriptions WHERE parentId = :parentId ORDER BY versionNumber DESC")
    fun getPrescriptionVersions(parentId: String): Flow<List<PrescriptionEntity>>

    @Query("UPDATE prescriptions SET isLatest = 0 WHERE id = :id")
    suspend fun markPrescriptionAsOldVersion(id: String)

    @Query("UPDATE prescriptions SET isLatest = 0 WHERE parentId = :parentId")
    suspend fun markAllVersionsAsOld(parentId: String)

    @Query("DELETE FROM prescriptions WHERE parentId = :parentId")
    suspend fun deletePrescriptionsByParentId(parentId: String)

    @Query("""
        SELECT p.id, p.parentId, p.versionNumber, p.isLatest, p.date, p.doctorName, p.location, p.note, p.createdAt, p.prescriptionImagePaths, p.patientId, COUNT(m.id) AS medicineCount
        FROM prescriptions p
        LEFT JOIN medicines m ON p.id = m.prescriptionId
        WHERE p.isLatest = 1
        GROUP BY p.id
        ORDER BY p.date DESC
    """)
    fun getAllPrescriptionsWithMedicineCount(): Flow<List<com.mediciplanner.app.data.local.relation.PrescriptionWithMedicineCount>>

    @Query("""
        SELECT p.id, p.parentId, p.versionNumber, p.isLatest, p.date, p.doctorName, p.location, p.note, p.createdAt, p.prescriptionImagePaths, p.patientId, COUNT(m.id) AS medicineCount
        FROM prescriptions p
        LEFT JOIN medicines m ON p.id = m.prescriptionId
        WHERE p.isLatest = 1 AND p.patientId IS :patientId
        GROUP BY p.id
        ORDER BY p.date DESC
    """)
    fun getPrescriptionsWithMedicineCountForPatient(patientId: Long?): Flow<List<com.mediciplanner.app.data.local.relation.PrescriptionWithMedicineCount>>

    @Query("DELETE FROM medicines WHERE prescriptionId = :prescriptionId")
    suspend fun deleteMedicinesByPrescriptionId(prescriptionId: String)

    // --- Transactional Saving ---

    @Transaction
    suspend fun insertFullPrescription(
        prescription: PrescriptionEntity,
        medicines: List<MedicineEntity>,
        schedules: List<DoseScheduleEntity>
    ) {
        insertPrescription(prescription)
        insertMedicines(medicines)
        insertDoseSchedules(schedules)
    }

    @Transaction
    suspend fun insertNewPrescriptionVersion(
        parentId: String,
        prescription: PrescriptionEntity,
        medicines: List<MedicineEntity>,
        schedules: List<DoseScheduleEntity>
    ) {
        markAllVersionsAsOld(parentId)
        insertPrescription(prescription)
        insertMedicines(medicines)
        insertDoseSchedules(schedules)
    }

    @Query("SELECT m.name FROM medicines m INNER JOIN dose_schedules s ON m.id = s.medicineId WHERE s.id = :scheduleId LIMIT 1")
    suspend fun getMedicineNameByScheduleId(scheduleId: String): String?

    @Query("SELECT m.* FROM medicines m INNER JOIN dose_schedules s ON m.id = s.medicineId WHERE s.id = :scheduleId LIMIT 1")
    suspend fun getMedicineByScheduleId(scheduleId: String): MedicineEntity?

    @Transaction
    suspend fun decrementStockIfAvailable(medicineId: String, doseAmount: Double = 1.0): MedicineEntity? {
        return decrementStockWithResult(medicineId, doseAmount)?.takeIf { it.decrementedBy > 0 }?.medicine
    }

    @Transaction
    suspend fun decrementStockWithResult(medicineId: String, doseAmount: Double = 1.0): StockDecrementResult? {
        val med = getMedicineById(medicineId) ?: return null
        if (med.stockCount <= 0) {
            // initialStock 0 means stock is not tracked for this medicine, so stay silent.
            if (med.initialStock <= 0) return null
            return StockDecrementResult(
                medicine = med,
                previousStock = med.stockCount,
                decrementedBy = 0,
                crossedLowStockThreshold = false,
                isOutOfStock = true,
                wasInsufficientStock = true
            )
        }
        val previousStock = med.stockCount
        val decrementBy = kotlin.math.round(doseAmount).toInt().coerceAtLeast(1)
        val wasInsufficientStock = previousStock < decrementBy
        val newStock = (previousStock - decrementBy).coerceAtLeast(0)
        val updated = med.copy(stockCount = newStock)
        updateMedicine(updated)

        val isOngoing = !med.isAsNeeded && med.durationDays == null
        var daysRemaining: Double? = null
        var isLowStockNow = newStock <= LOW_STOCK_THRESHOLD
        var crossedLowStock = previousStock > LOW_STOCK_THRESHOLD && newStock <= LOW_STOCK_THRESHOLD

        if (isOngoing) {
            val schedules = getDoseSchedulesByMedicineId(medicineId)
            val doses = schedules.map { it.doseAmount to it.doseUnit }
            val prevPlan = OngoingStockCalculator.calculateForDoses(
                stockCount = previousStock,
                doses = doses,
                intervalDays = med.intervalDays
            )
            val newPlan = OngoingStockCalculator.calculateForDoses(
                stockCount = newStock,
                doses = doses,
                intervalDays = med.intervalDays
            )
            if (newPlan.dailyRate > 0.0) {
                daysRemaining = newPlan.daysRemaining
                isLowStockNow = newPlan.isLowStock
                crossedLowStock = !prevPlan.isLowStock && newPlan.isLowStock
            }
        }

        return StockDecrementResult(
            medicine = updated,
            previousStock = previousStock,
            decrementedBy = previousStock - newStock,
            crossedLowStockThreshold = crossedLowStock,
            isOutOfStock = newStock == 0,
            wasInsufficientStock = wasInsufficientStock,
            isLowStockNow = isLowStockNow,
            daysRemaining = daysRemaining
        )
    }

    @Transaction
    suspend fun decrementStockForSchedule(doseScheduleId: String): StockDecrementResult? {
        val schedule = getDoseScheduleById(doseScheduleId) ?: return null
        val stockDoseAmount = UnitHelper.toStockQuantity(schedule.doseAmount, schedule.doseUnit)
        return decrementStockWithResult(schedule.medicineId, stockDoseAmount)
    }

    @Transaction
    suspend fun restoreStockCapped(medicineId: String, doseAmount: Double): Int? {
        val med = getMedicineById(medicineId) ?: return null
        if (med.initialStock <= 0) return null
        val incrementBy = kotlin.math.round(doseAmount).toInt().coerceAtLeast(1)
        val newStock = maxOf(med.stockCount, minOf(med.initialStock, med.stockCount + incrementBy))
        if (newStock != med.stockCount) {
            updateMedicine(med.copy(stockCount = newStock))
        }
        return newStock
    }

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertReminderIfAbsent(reminder: ReminderEntity): Long

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun getReminderForStock(id: String): ReminderEntity?

    @Query("UPDATE reminders SET status = 'TAKEN', takenAt = :takenAt, stockDecremented = 0 WHERE id = :id AND status != 'TAKEN'")
    suspend fun markReminderTakenIfNotTaken(id: String, takenAt: String): Int

    @Query("UPDATE reminders SET stockDecremented = :amount WHERE id = :id")
    suspend fun setStockDecremented(id: String, amount: Int)

    @Query("UPDATE reminders SET status = 'PENDING', takenAt = NULL, stockDecremented = NULL WHERE id = :id AND status = 'TAKEN'")
    suspend fun markReminderPendingIfTaken(id: String): Int

    /**
     * The only way a dose becomes TAKEN: status change and stock decrement commit together,
     * and a dose that is already TAKEN is left untouched.
     *
     * @param newReminder inserted first when the dose has no reminder row yet.
     * @param onlyPending notification actions must not overwrite a MISSED dose.
     */
    @Transaction
    suspend fun takeDose(
        reminderId: String,
        takenAt: String,
        newReminder: ReminderEntity? = null,
        onlyPending: Boolean = false
    ): TakeDoseResult {
        if (newReminder != null) {
            insertReminderIfAbsent(newReminder.copy(status = ReminderStatus.PENDING, takenAt = null))
        }
        val reminder = getReminderForStock(reminderId) ?: return TakeDoseResult(newlyTaken = false)
        if (onlyPending && reminder.status != ReminderStatus.PENDING) return TakeDoseResult(newlyTaken = false)
        if (markReminderTakenIfNotTaken(reminderId, takenAt) == 0) return TakeDoseResult(newlyTaken = false)

        val stock = decrementStockForSchedule(reminder.doseScheduleId)
        setStockDecremented(reminderId, stock?.decrementedBy ?: 0)
        return TakeDoseResult(newlyTaken = true, stock = stock)
    }

    /** Reverses [takeDose], returning only the units that were really removed. */
    @Transaction
    suspend fun undoTakenDose(reminderId: String): Boolean {
        val reminder = getReminderForStock(reminderId) ?: return false
        if (markReminderPendingIfTaken(reminderId) == 0) return false
        val schedule = getDoseScheduleById(reminder.doseScheduleId) ?: return true
        // Rows taken before v24 have no record, so they fall back to the scheduled dose.
        val amount = reminder.stockDecremented?.toDouble()
            ?: UnitHelper.toStockQuantity(schedule.doseAmount, schedule.doseUnit)
        if (reminder.stockDecremented != 0) restoreStockCapped(schedule.medicineId, amount)
        return true
    }

    companion object {
        const val LOW_STOCK_THRESHOLD = 5
    }
}

data class TakeDoseResult(
    val newlyTaken: Boolean,
    val stock: StockDecrementResult? = null
)

data class BlankDoseUnitScheduleRow(
    val scheduleId: String,
    val medicineType: MedicineType
)

data class StockDecrementResult(
    val medicine: MedicineEntity,
    val previousStock: Int,
    val decrementedBy: Int,
    val crossedLowStockThreshold: Boolean,
    val isOutOfStock: Boolean,
    val wasInsufficientStock: Boolean,
    val isLowStockNow: Boolean = medicine.stockCount <= PrescriptionDao.LOW_STOCK_THRESHOLD,
    val daysRemaining: Double? = null
)
