package com.mediciplanner.app.data.repository

import com.mediciplanner.app.core.util.OngoingStockCalculator
import com.mediciplanner.app.core.util.parsePrescriptionDateToLocalDate
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.ReminderEntity
import com.mediciplanner.app.data.local.entity.ReminderStatus
import com.mediciplanner.app.notification.ReminderScheduler
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.concurrent.ConcurrentHashMap

/**
 * Centralized, extend-only, non-destructive reminder recalculator for ongoing medicines
 * (`!medicine.isAsNeeded && medicine.durationDays == null`).
 */
object OngoingReminderRecalculator {

    private val medicineMutexes = ConcurrentHashMap<String, Mutex>()

    private fun mutexFor(medicineId: String): Mutex {
        return medicineMutexes.computeIfAbsent(medicineId) { Mutex() }
    }

    suspend fun recalculateOngoingRemindersForMedicine(
        medicineId: String,
        prescriptionRepository: PrescriptionRepository,
        reminderRepository: ReminderRepository,
        reminderScheduler: ReminderScheduler? = null,
        referenceDate: LocalDate = LocalDate.now(),
        recordEscalationOnFallback: Boolean = false
    ): List<ReminderEntity> {
        return mutexFor(medicineId).withLock {
            val medicine = prescriptionRepository.getMedicineById(medicineId) ?: return@withLock emptyList()
            if (medicine.isAsNeeded || medicine.durationDays != null) return@withLock emptyList()

            val prescription = prescriptionRepository.getPrescriptionById(medicine.prescriptionId)
            if (prescription != null && !prescription.isLatest) return@withLock emptyList()

            val schedules = prescriptionRepository.getDoseSchedulesByMedicineId(medicineId)
            if (schedules.isEmpty()) return@withLock emptyList()

            val prescriptionStartDate = prescription?.date
                ?.takeIf { it.isNotBlank() }
                ?.let { parsePrescriptionDateToLocalDate(it) }
                ?: referenceDate

            recalculateOngoingLocked(
                medicine = medicine,
                schedules = schedules,
                prescriptionStartDate = prescriptionStartDate,
                patientId = prescription?.patientId,
                reminderRepository = reminderRepository,
                reminderScheduler = reminderScheduler,
                referenceDate = referenceDate,
                recordEscalationOnFallback = recordEscalationOnFallback
            )
        }
    }

    suspend fun recalculateOngoingMedicine(
        medicine: MedicineEntity,
        schedules: List<DoseScheduleEntity>,
        prescriptionStartDate: LocalDate,
        patientId: Long?,
        reminderRepository: ReminderRepository,
        reminderScheduler: ReminderScheduler? = null,
        referenceDate: LocalDate = LocalDate.now(),
        recordEscalationOnFallback: Boolean = false
    ): List<ReminderEntity> {
        if (medicine.isAsNeeded || medicine.durationDays != null || schedules.isEmpty()) {
            return emptyList()
        }
        return mutexFor(medicine.id).withLock {
            recalculateOngoingLocked(
                medicine = medicine,
                schedules = schedules,
                prescriptionStartDate = prescriptionStartDate,
                patientId = patientId,
                reminderRepository = reminderRepository,
                reminderScheduler = reminderScheduler,
                referenceDate = referenceDate,
                recordEscalationOnFallback = recordEscalationOnFallback
            )
        }
    }

    private suspend fun recalculateOngoingLocked(
        medicine: MedicineEntity,
        schedules: List<DoseScheduleEntity>,
        prescriptionStartDate: LocalDate,
        patientId: Long?,
        reminderRepository: ReminderRepository,
        reminderScheduler: ReminderScheduler?,
        referenceDate: LocalDate,
        recordEscalationOnFallback: Boolean
    ): List<ReminderEntity> {
        if (medicine.isAsNeeded || medicine.durationDays != null || schedules.isEmpty()) {
            return emptyList()
        }

        val plan = OngoingStockCalculator.calculateForDoses(
            stockCount = medicine.stockCount,
            doses = schedules.map { it.doseAmount to it.doseUnit },
            intervalDays = medicine.intervalDays,
            rollingCapDays = OngoingStockCalculator.DEFAULT_ONGOING_ROLLING_CAP_DAYS
        )
        if (!plan.isSchedulable || plan.dailyRate <= 0.0 || plan.scheduleWindowDays <= 0) {
            return emptyList()
        }

        val trackerContext = reminderScheduler?.appContext
        if (!plan.usedFallback && medicine.stockCount >= 1) {
            OngoingStockEscalationTracker.reset(medicine.id, trackerContext)
        }

        val interval = maxOf(1, medicine.intervalDays)
        val windowStart = if (prescriptionStartDate.isAfter(referenceDate)) {
            prescriptionStartDate
        } else {
            referenceDate
        }

        val candidateReminders = mutableListOf<ReminderEntity>()
        for (dayOffset in 0 until plan.scheduleWindowDays) {
            val targetDate = windowStart.plusDays(dayOffset.toLong())
            val daysFromPrescriptionStart = ChronoUnit.DAYS.between(prescriptionStartDate, targetDate)
            if (daysFromPrescriptionStart < 0 || daysFromPrescriptionStart % interval != 0L) continue

            val scheduledDate = targetDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
            for (sched in schedules) {
                val scheduledAt = "${scheduledDate}T${sched.time}:00"
                candidateReminders.add(
                    ReminderEntity.createDeterministic(
                        doseScheduleId = sched.id,
                        scheduledDate = scheduledDate,
                        scheduledAt = scheduledAt,
                        status = ReminderStatus.PENDING,
                        patientId = patientId
                    )
                )
            }
        }

        val insertedReminders = if (candidateReminders.isNotEmpty()) {
            reminderRepository.insertNewRemindersIfAbsent(candidateReminders)
        } else {
            emptyList()
        }

        if (reminderScheduler != null && insertedReminders.isNotEmpty()) {
            for (reminder in insertedReminders) {
                reminderScheduler.scheduleReminder(reminder, medicine.name)
            }
        }

        if (recordEscalationOnFallback && plan.usedFallback) {
            val escalationLevel = OngoingStockEscalationTracker.recordFallbackCycle(medicine.id, trackerContext)
            reminderScheduler?.notifyLowStockForPatient(
                medicineId = medicine.id,
                medicineName = medicine.name,
                patientId = patientId,
                daysRemaining = plan.daysRemaining,
                escalationLevel = escalationLevel
            )
        }

        return insertedReminders
    }
}
