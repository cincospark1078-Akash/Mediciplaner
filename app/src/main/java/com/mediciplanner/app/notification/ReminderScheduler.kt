package com.mediciplanner.app.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.mediciplanner.app.BuildConfig
import com.mediciplanner.app.core.util.AppLanguage
import com.mediciplanner.app.core.util.SlotActivationHelper
import com.mediciplanner.app.core.util.StockEscalationLevel
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.ReminderEntity
import com.mediciplanner.app.data.local.entity.SlotReminderState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class ReminderScheduler(
    private val context: Context,
    private val databaseOverride: MediciDatabase? = null
) {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    internal val appContext: Context get() = context.applicationContext

    /**
     * Schedules an exact alarm that survives Doze / Sleep mode using setExactAndAllowWhileIdle.
     */
    fun scheduleReminder(reminder: ReminderEntity, medicineName: String) {
        val triggerTimeMillis = parseScheduledAtToMillis(reminder.scheduledAt) ?: return
        val now = System.currentTimeMillis()

        // Do not schedule alarms for timestamps that are more than 1 minute in the past
        if (triggerTimeMillis < now - 60_000L) {
            if (BuildConfig.DEBUG) {
                Log.d("ReminderScheduler", "Skipping past reminder")
            }
            return
        }

        val triggerTime = if (triggerTimeMillis <= now) now + 1_000L else triggerTimeMillis

        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderConstants.ACTION_FIRE_REMINDER
            putExtra(ReminderConstants.EXTRA_REMINDER_ID, reminder.id)
            putExtra(ReminderConstants.EXTRA_MEDICINE_NAME, medicineName)
            putExtra(ReminderConstants.EXTRA_SCHEDULED_AT, reminder.scheduledAt)
            putExtra("notification_type", "medicine")
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            reminder.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerTime,
                        pendingIntent
                    )
                } else {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerTime,
                        pendingIntent
                    )
                }
            } else {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerTime,
                    pendingIntent
                )
            }
            if (BuildConfig.DEBUG) {
                Log.d("ReminderScheduler", "Scheduled reminder alarm at $triggerTime")
            }
        } catch (e: SecurityException) {
            if (BuildConfig.DEBUG) {
                Log.w("ReminderScheduler", "SecurityException scheduling exact alarm, falling back to inexact alarm")
            }
            try {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerTime,
                    pendingIntent
                )
            } catch (fallbackEx: Exception) {
                if (BuildConfig.DEBUG) {
                    Log.e("ReminderScheduler", "Failed to schedule reminder alarm fallback", fallbackEx)
                }
            }
        }
    }

    /**
     * Schedules a follow-up reminder using the entity's custom reminderTime on the follow-up date.
     * Cancels existing reminder if follow-up is already completed.
     */
    fun scheduleFollowUpReminder(followUp: com.mediciplanner.app.data.local.entity.FollowUpEntity) {
        if (followUp.isCompleted) {
            cancelFollowUpReminder(followUp.id)
            return
        }

        val dateClean = followUp.date.trim().take(10)
        val timeClean = when {
            followUp.reminderTime.isBlank() -> "09:00:00"
            followUp.reminderTime.length == 5 -> "${followUp.reminderTime}:00"
            followUp.reminderTime.length >= 8 -> followUp.reminderTime.take(8)
            else -> "09:00:00"
        }
        val scheduledAt = "${dateClean}T$timeClean"
        val triggerTimeMillis = parseScheduledAtToMillis(scheduledAt) ?: return
        val now = System.currentTimeMillis()

        if (triggerTimeMillis < now - 60_000L) {
            if (BuildConfig.DEBUG) {
                Log.d("ReminderScheduler", "Skipping past follow-up reminder")
            }
            return
        }

        val triggerTime = if (triggerTimeMillis <= now) now + 1_000L else triggerTimeMillis

        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderConstants.ACTION_FIRE_REMINDER
            putExtra(ReminderConstants.EXTRA_REMINDER_ID, followUp.id)
            putExtra(ReminderConstants.EXTRA_MEDICINE_NAME, followUp.title)
            putExtra(ReminderConstants.EXTRA_SCHEDULED_AT, scheduledAt)
            putExtra("notification_type", "followup")
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            followUp.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                try {
                    if (alarmManager.canScheduleExactAlarms()) {
                        alarmManager.setExactAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            triggerTime,
                            pendingIntent
                        )
                    } else {
                        alarmManager.setAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            triggerTime,
                            pendingIntent
                        )
                    }
                } catch (secEx: SecurityException) {
                    if (BuildConfig.DEBUG) {
                        Log.w("ReminderScheduler", "SecurityException scheduling exact follow-up alarm, falling back to inexact")
                    }
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerTime,
                        pendingIntent
                    )
                }
            } else {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerTime,
                    pendingIntent
                )
            }
            if (BuildConfig.DEBUG) {
                Log.d("ReminderScheduler", "Scheduled follow-up alarm at $triggerTime")
            }
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.w("ReminderScheduler", "Could not schedule follow-up alarm", e)
            }
        }
    }

    /**
     * Cancels an existing follow-up alarm.
     */
    fun cancelFollowUpReminder(followUpId: String) {
        cancelReminder(followUpId)
    }

    /**
     * Cancels an existing scheduled alarm PendingIntent for the given reminderId.
     */
    fun cancelReminder(reminderId: String) {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderConstants.ACTION_FIRE_REMINDER
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            reminderId.hashCode(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )

        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
            if (BuildConfig.DEBUG) {
                Log.d("ReminderScheduler", "Cancelled reminder alarm")
            }
        }
    }

    fun notifyLowStock(
        medicineId: String,
        medicineName: String,
        patientName: String? = null,
        daysRemaining: Double? = null,
        escalationLevel: StockEscalationLevel = StockEscalationLevel.NONE,
        accentColor: Int? = null
    ) {
        NotificationHelper.showLowStockNotification(
            context = AppLanguage.localizedContext(context),
            medicineId = medicineId,
            medicineName = medicineName,
            patientName = patientName,
            daysRemaining = daysRemaining,
            escalationLevel = escalationLevel,
            accentColor = accentColor
        )
    }

    suspend fun notifyLowStockForPatient(
        medicineId: String,
        medicineName: String,
        patientId: Long?,
        daysRemaining: Double? = null,
        escalationLevel: StockEscalationLevel = StockEscalationLevel.NONE
    ) {
        val patientName = PatientNotificationLabel.resolve(context, patientId)
        val accentColor = NotificationHelper.resolveNotificationAccentColor(context)
        notifyLowStock(
            medicineId = medicineId,
            medicineName = medicineName,
            patientName = patientName,
            daysRemaining = daysRemaining,
            escalationLevel = escalationLevel,
            accentColor = accentColor
        )
    }

    fun scheduleSlotGroupAlarm(
        context: Context,
        patientId: Long?,
        date: String,
        slot: DoseSlot,
        now: LocalDateTime = LocalDateTime.now()
    ) {
        runBlocking(Dispatchers.IO) {
            scheduleSlotGroupAlarmSuspend(context, patientId, date, slot, now)
        }
    }

    suspend fun scheduleSlotGroupAlarmSuspend(
        context: Context = this.context,
        patientId: Long?,
        date: String,
        slot: DoseSlot,
        now: LocalDateTime = LocalDateTime.now()
    ) {
        val db = databaseOverride ?: MediciDatabase.getDatabase(context)
        val reminderDao = db.reminderDao()
        val slotReminderStateDao = db.slotReminderStateDao()

        if (patientId != null && db.patientDao().isPatientArchived(patientId) == true) {
            slotReminderStateDao.deleteByPatientDateSlot(patientId, date, slot)
            cancelSlotGroupAlarm(context, patientId, date, slot)
            return
        }

        val pendingCount = reminderDao.countPendingInSlot(patientId, date, slot)
        if (pendingCount <= 0) {
            slotReminderStateDao.deleteByPatientDateSlot(patientId, date, slot)
            cancelSlotGroupAlarm(context, patientId, date, slot)
            return
        }

        val customStartTime = if (slot == DoseSlot.CUSTOM) {
            reminderDao.earliestPendingScheduledAtInSlot(patientId, date, slot)
                ?.let { SlotActivationHelper.parseScheduledTime(it) }
        } else {
            null
        }

        val decision = decideSlotGroupAlarm(
            slot = slot,
            date = LocalDate.parse(date),
            pendingCount = pendingCount,
            now = now,
            customStartTime = customStartTime
        )

        when (decision) {
            is SlotRepeatDecision.StopRepeating -> {
                slotReminderStateDao.deleteByPatientDateSlot(patientId, date, slot)
                cancelSlotGroupAlarm(context, patientId, date, slot)
            }
            is SlotRepeatDecision.RepeatAt -> {
                val triggerTime = decision.time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                val state = slotReminderStateDao.getByPatientDateSlot(patientId, date, slot)
                val newState = SlotReminderState(
                    id = state?.id ?: 0,
                    patientId = patientId,
                    date = date,
                    slot = slot,
                    repeatCount = (state?.repeatCount ?: 0) + 1,
                    nextRepeatAt = triggerTime,
                    lastNotifiedAt = System.currentTimeMillis()
                )
                slotReminderStateDao.insertOrUpdate(newState)

                val intent = Intent(context, ReminderReceiver::class.java).apply {
                    action = ReminderConstants.ACTION_FIRE_SLOT_GROUP_REMINDER
                    if (patientId != null) {
                        putExtra(ReminderConstants.EXTRA_PATIENT_ID, patientId)
                    }
                    putExtra(ReminderConstants.EXTRA_DATE, date)
                    putExtra(ReminderConstants.EXTRA_SLOT, slot.name)
                    putExtra(ReminderConstants.EXTRA_NOTIFICATION_TYPE, ReminderConstants.TYPE_SLOT_GROUP)
                }

                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    slotGroupRequestCode(patientId, date, slot),
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        if (alarmManager.canScheduleExactAlarms()) {
                            alarmManager.setExactAndAllowWhileIdle(
                                AlarmManager.RTC_WAKEUP,
                                triggerTime,
                                pendingIntent
                            )
                        } else {
                            alarmManager.setAndAllowWhileIdle(
                                AlarmManager.RTC_WAKEUP,
                                triggerTime,
                                pendingIntent
                            )
                        }
                    } else {
                        alarmManager.setExactAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            triggerTime,
                            pendingIntent
                        )
                    }
                    if (BuildConfig.DEBUG) {
                        Log.d(
                            "ReminderScheduler",
                            "Scheduled slot-group alarm for slot=${slot.name} at $triggerTime (repeatCount=${newState.repeatCount})"
                        )
                    }
                } catch (e: SecurityException) {
                    if (BuildConfig.DEBUG) {
                        Log.w(
                            "ReminderScheduler",
                            "SecurityException scheduling exact slot-group alarm, falling back to inexact alarm"
                        )
                    }
                    try {
                        alarmManager.setAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            triggerTime,
                            pendingIntent
                        )
                    } catch (fallbackEx: Exception) {
                        if (BuildConfig.DEBUG) {
                            Log.e("ReminderScheduler", "Failed to schedule slot-group alarm fallback", fallbackEx)
                        }
                    }
                }
            }
        }
    }

    fun cancelSlotGroupAlarm(
        context: Context = this.context,
        patientId: Long?,
        date: String,
        slot: DoseSlot
    ) {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderConstants.ACTION_FIRE_SLOT_GROUP_REMINDER
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            slotGroupRequestCode(patientId, date, slot),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    private fun slotGroupRequestCode(patientId: Long?, date: String, slot: DoseSlot): Int {
        val key = "slot_group|${patientId ?: "null"}|$date|${slot.name}"
        return key.hashCode() + SLOT_GROUP_REQUEST_CODE_OFFSET
    }

    companion object {
        const val ACTION_FIRE_SLOT_GROUP_REMINDER = ReminderConstants.ACTION_FIRE_SLOT_GROUP_REMINDER
        const val EXTRA_PATIENT_ID = ReminderConstants.EXTRA_PATIENT_ID
        const val EXTRA_DATE = ReminderConstants.EXTRA_DATE
        const val EXTRA_SLOT = ReminderConstants.EXTRA_SLOT
        private const val SLOT_GROUP_REQUEST_CODE_OFFSET = 1_000_000
    }

    private fun parseScheduledAtToMillis(scheduledAt: String): Long? {
        val clean = scheduledAt.trim().replace(" ", "T")
        return try {
            val ldt = when {
                clean.length == 16 -> LocalDateTime.parse(clean, DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"))
                clean.length == 19 -> LocalDateTime.parse(clean, DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"))
                else -> LocalDateTime.parse(clean, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
            }
            ldt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        } catch (_: Exception) {
            try {
                val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
                format.parse(clean)?.time
            } catch (_: Exception) {
                null
            }
        }
    }
}
