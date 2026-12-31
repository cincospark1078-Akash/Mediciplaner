package com.mediciplanner.app.data.repository

import android.os.SystemClock
import android.util.Log
import com.mediciplanner.app.BuildConfig
import com.mediciplanner.app.core.util.OngoingStockCalculator
import com.mediciplanner.app.notification.ReminderScheduler
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Throttled, exception-safe coordinator for the app-open / resume safety check on active
 * ongoing medicines (`!isAsNeeded && durationDays == null`).
 */
object OngoingSafetyCheck {

    private const val TAG = "OngoingSafetyCheck"
    const val DEFAULT_COOLDOWN_MS: Long = 15L * 60L * 1000L

    private val inFlight = AtomicBoolean(false)

    @Volatile
    private var lastCheckedAtMs: Long = -1L

    @Volatile
    private var lastCheckedDate: LocalDate? = null

    fun shouldRun(
        nowMs: Long,
        today: LocalDate = LocalDate.now(),
        cooldownMs: Long = DEFAULT_COOLDOWN_MS
    ): Boolean {
        if (inFlight.get()) return false
        val prevMs = lastCheckedAtMs
        val prevDate = lastCheckedDate
        if (prevMs < 0L || prevDate == null) return true
        if (today != prevDate) return true
        return (nowMs - prevMs) >= cooldownMs
    }

    /**
     * Runs extend-only ongoing reminder recalculation for all active ongoing medicines
     * (latest prescription, non-archived patient, `!isAsNeeded && durationDays == null`)
     * if not currently in-flight and outside the cooldown window.
     *
     * Also advances graduated low-stock/fallback escalation when stock remains un-updated
     * in fallback mode while keeping reminders active.
     *
     * Returns the number of newly inserted reminders, or `0` if skipped/no-op/failed.
     */
    suspend fun runIfDue(
        prescriptionRepository: PrescriptionRepository,
        reminderRepository: ReminderRepository,
        reminderScheduler: ReminderScheduler? = null,
        cooldownMs: Long = DEFAULT_COOLDOWN_MS,
        nowMs: Long = SystemClock.elapsedRealtime(),
        today: LocalDate = LocalDate.now()
    ): Int {
        if (!shouldRun(nowMs = nowMs, today = today, cooldownMs = cooldownMs)) {
            return 0
        }
        if (!inFlight.compareAndSet(false, true)) {
            return 0
        }

        return try {
            var totalInserted = 0
            val trackerContext = reminderScheduler?.appContext
            val result = runCatching {
                val activeOngoing = prescriptionRepository.getActiveOngoingMedicines()
                for (medicine in activeOngoing) {
                    val inserted = runCatching {
                        val schedules = prescriptionRepository.getDoseSchedulesByMedicineId(medicine.id)
                        val plan = OngoingStockCalculator.calculateForDoses(
                            stockCount = medicine.stockCount,
                            doses = schedules.map { it.doseAmount to it.doseUnit },
                            intervalDays = medicine.intervalDays,
                            rollingCapDays = OngoingStockCalculator.DEFAULT_ONGOING_ROLLING_CAP_DAYS
                        )

                        val newReminders = OngoingReminderRecalculator.recalculateOngoingRemindersForMedicine(
                            medicineId = medicine.id,
                            prescriptionRepository = prescriptionRepository,
                            reminderRepository = reminderRepository,
                            reminderScheduler = reminderScheduler,
                            referenceDate = today,
                            recordEscalationOnFallback = false
                        )

                        if (plan.isSchedulable && plan.usedFallback) {
                            val prescription = prescriptionRepository.getPrescriptionById(medicine.prescriptionId)
                            val escalationLevel = OngoingStockEscalationTracker.recordFallbackCycle(
                                medicineId = medicine.id,
                                context = trackerContext
                            )
                            reminderScheduler?.notifyLowStockForPatient(
                                medicineId = medicine.id,
                                medicineName = medicine.name,
                                patientId = prescription?.patientId,
                                daysRemaining = plan.daysRemaining,
                                escalationLevel = escalationLevel
                            )
                        } else if (plan.isSchedulable && medicine.stockCount >= 1) {
                            OngoingStockEscalationTracker.reset(medicine.id, trackerContext)
                        }
                        newReminders
                    }.onFailure { e ->
                        if (BuildConfig.DEBUG) {
                            runCatching {
                                Log.w(TAG, "Failed ongoing safety check for medicine", e)
                            }
                        }
                    }.getOrDefault(emptyList())
                    totalInserted += inserted.size
                }
            }

            if (result.isSuccess) {
                lastCheckedAtMs = nowMs
                lastCheckedDate = today
            } else {
                result.exceptionOrNull()?.let { e ->
                    if (BuildConfig.DEBUG) {
                        runCatching { Log.e(TAG, "Ongoing safety check failed", e) }
                    }
                }
            }
            totalInserted
        } finally {
            inFlight.set(false)
        }
    }

    internal fun resetForTesting() {
        inFlight.set(false)
        lastCheckedAtMs = -1L
        lastCheckedDate = null
    }
}
