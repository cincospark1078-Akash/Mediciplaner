package com.mediciplanner.app

import android.app.Application
import android.content.res.Configuration
import android.os.SystemClock
import android.util.Log
import com.mediciplanner.app.core.util.AppLanguage
import com.mediciplanner.app.core.util.OcrHelper
import com.mediciplanner.app.data.backup.BackupManager
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.preferences.ThemePreferences
import com.mediciplanner.app.data.repository.ActivePatientRepository
import com.mediciplanner.app.data.repository.FollowUpRepository
import com.mediciplanner.app.data.repository.OngoingSafetyCheck
import com.mediciplanner.app.data.repository.PatientRepository
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.notification.NotificationHelper
import com.mediciplanner.app.notification.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate

class MediciApplication : Application() {

    lateinit var themePreferences: ThemePreferences
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: MediciDatabase by lazy {
        MediciDatabase.getDatabase(this)
    }

    val prescriptionRepository: PrescriptionRepository by lazy {
        PrescriptionRepository(database.prescriptionDao())
    }

    val reminderRepository: ReminderRepository by lazy {
        ReminderRepository(database.reminderDao())
    }

    val followUpRepository: FollowUpRepository by lazy {
        FollowUpRepository(database.followUpDao())
    }

    val activePatientRepository: ActivePatientRepository by lazy {
        ActivePatientRepository(this, database.patientDao())
    }

    val patientRepository: PatientRepository by lazy {
        PatientRepository(
            patientDao = database.patientDao(),
            reminderDao = database.reminderDao(),
            followUpDao = database.followUpDao(),
            slotReminderStateDao = database.slotReminderStateDao(),
            reminderScheduler = reminderScheduler,
            prescriptionDao = database.prescriptionDao(),
            appContext = this
        )
    }

    val reminderScheduler: ReminderScheduler by lazy {
        ReminderScheduler(this)
    }

    val ocrHelper: OcrHelper by lazy {
        OcrHelper(this)
    }

    override fun onCreate() {
        super.onCreate()
        AppLanguage.migrateIfNeeded(this)
        AppLanguage.apply(this)

        themePreferences = ThemePreferences(this)
        NotificationHelper.createNotificationChannel(AppLanguage.localizedContext(this))

        schedulePostMigration22RescheduleIfNeeded()
        scheduleBlankDoseUnitRepairIfNeeded()
        scheduleOngoingSafetyCheckIfNeeded()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val wasEnglish = AppLanguage.isEnglish()
        val applied = AppLanguage.apply(this)
        if (wasEnglish != (applied == AppLanguage.ENGLISH)) {
            NotificationHelper.createNotificationChannel(AppLanguage.localizedContext(this))
        }
    }

    fun scheduleOngoingSafetyCheckIfNeeded(
        cooldownMs: Long = OngoingSafetyCheck.DEFAULT_COOLDOWN_MS,
        nowMsProvider: () -> Long = { SystemClock.elapsedRealtime() },
        todayProvider: () -> LocalDate = { LocalDate.now() }
    ) {
        val dbFileExists = getDatabasePath(MediciDatabase.DATABASE_NAME).exists() ||
            getDatabasePath("medici_planner_db").exists()
        if (!dbFileExists) return

        val nowMs = nowMsProvider()
        val today = todayProvider()
        if (!OngoingSafetyCheck.shouldRun(nowMs = nowMs, today = today, cooldownMs = cooldownMs)) {
            return
        }

        appScope.launch {
            runCatching {
                OngoingSafetyCheck.runIfDue(
                    prescriptionRepository = prescriptionRepository,
                    reminderRepository = reminderRepository,
                    reminderScheduler = reminderScheduler,
                    cooldownMs = cooldownMs,
                    nowMs = nowMsProvider(),
                    today = todayProvider()
                )
            }
        }
    }

    private fun schedulePostMigration22RescheduleIfNeeded() {
        val dbFileExists = getDatabasePath(MediciDatabase.DATABASE_NAME).exists() ||
            getDatabasePath("medici_planner_db").exists()
        val pendingAlready = MediciDatabase.shouldRescheduleAlarmsAfterV22Migration(this)
        if ((!dbFileExists && !pendingAlready) || MediciDatabase.isV22AlarmRescheduleDone(this)) {
            return
        }
        appScope.launch {
            runCatching {
                database.openHelper.writableDatabase
                if (MediciDatabase.shouldRescheduleAlarmsAfterV22Migration(this@MediciApplication)) {
                    val rescheduleResult = BackupManager.rescheduleAlarmsAfterRestore(this@MediciApplication)
                    if (rescheduleResult.isSuccess) {
                        MediciDatabase.markV22AlarmRescheduleCompleted(this@MediciApplication)
                    }
                }
            }
        }
    }

    internal fun scheduleBlankDoseUnitRepairIfNeeded() {
        if (MediciDatabase.isBlankDoseUnitRepairDone(this)) {
            return
        }
        val dbFileExists = getDatabasePath(MediciDatabase.DATABASE_NAME).exists() ||
            getDatabasePath("medici_planner_db").exists()
        if (!dbFileExists) return

        appScope.launch {
            runCatching {
                database.openHelper.writableDatabase
                prescriptionRepository.repairBlankDoseUnits()
                MediciDatabase.markBlankDoseUnitRepairDone(this@MediciApplication)
            }.onFailure { e ->
                if (BuildConfig.DEBUG) {
                    runCatching {
                        Log.e("MediciApplication", "Failed to repair blank doseUnit rows", e)
                    }
                }
            }
        }
    }
}
