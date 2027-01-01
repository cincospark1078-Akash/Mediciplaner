package com.mediciplanner.app.notification

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.mediciplanner.app.BuildConfig
import com.mediciplanner.app.MainActivity
import com.mediciplanner.app.R
import com.mediciplanner.app.core.data.preferences.ThemePreferences
import com.mediciplanner.app.core.util.AppLanguage
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.ReminderStatus
import com.mediciplanner.app.data.repository.OngoingReminderRecalculator
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.ui.screens.prescription.getDoseSlotResId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap

class ReminderReceiver : BroadcastReceiver() {

    companion object {
        internal val inFlightReminderIds: MutableSet<String> = ConcurrentHashMap.newKeySet()
        private val ISO_DATE_REGEX = Regex("""^\d{4}-\d{2}-\d{2}$""")

        internal fun isValidIsoDate(date: String?): Boolean {
            if (date == null || !ISO_DATE_REGEX.matches(date)) return false
            return runCatching { LocalDate.parse(date, DateTimeFormatter.ISO_LOCAL_DATE) }.isSuccess
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (BuildConfig.DEBUG) {
            Log.d("ReminderReceiver", "onReceive action=$action")
        }

        when (action) {
            ReminderConstants.ACTION_MARK_TAKEN -> {
                handleMarkTakenAction(context, intent)
            }
            ReminderConstants.ACTION_MARK_SLOT_GROUP_TAKEN -> {
                handleMarkSlotGroupTakenAction(context, intent)
            }
            ReminderConstants.ACTION_FIRE_SLOT_GROUP_REMINDER -> {
                handleFireSlotGroupReminder(context, intent)
            }
            ReminderConstants.ACTION_FIRE_REMINDER -> {
                handleFireReminder(context, intent)
            }
        }
    }

    private fun handleFireReminder(context: Context, intent: Intent) {
        val localizedContext = AppLanguage.localizedContext(context)
        val reminderId = intent.getStringExtra(ReminderConstants.EXTRA_REMINDER_ID)
            ?.takeIf { it.isNotBlank() } ?: return
        val medicineName = intent.getStringExtra(ReminderConstants.EXTRA_MEDICINE_NAME) ?: localizedContext.getString(R.string.today_medicines_header)
        val scheduledAt = intent.getStringExtra(ReminderConstants.EXTRA_SCHEDULED_AT)
        val notificationId = reminderId.hashCode()

        val type = intent.getStringExtra(ReminderConstants.EXTRA_NOTIFICATION_TYPE) ?: ReminderConstants.TYPE_MEDICINE
        if (type != ReminderConstants.TYPE_MEDICINE && type != ReminderConstants.TYPE_FOLLOWUP) {
            return
        }

        // Ensure notification channel is initialized
        NotificationHelper.createNotificationChannel(localizedContext)

        // 1. Content Intent: When user taps the main body of the notification, open directly to Home Screen
        val contentIntent = Intent(context, MainActivity::class.java).apply {
            this.action = ReminderConstants.ACTION_NOTIFICATION_TAP
            putExtra(ReminderConstants.EXTRA_REMINDER_ID, reminderId)
            putExtra(ReminderConstants.EXTRA_NOTIFICATION_ID, notificationId)
            putExtra("notification_type", type)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // 2. Action Button Intent: "গ্রহণ করেছি" (Mark as Taken) directly from the notification (for medicine)
        val markTakenIntent = Intent(context, ReminderReceiver::class.java).apply {
            this.action = ReminderConstants.ACTION_MARK_TAKEN
            putExtra(ReminderConstants.EXTRA_REMINDER_ID, reminderId)
            putExtra(ReminderConstants.EXTRA_NOTIFICATION_ID, notificationId)
            putExtra("notification_type", type)
        }

        val markTakenPendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 1,
            markTakenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val markTakenLabel = localizedContext.getString(R.string.action_mark_taken)
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = MediciDatabase.getDatabase(context)
                val patientId: Long? = if (type == ReminderConstants.TYPE_FOLLOWUP) {
                    val followUp = db.followUpDao().getFollowUpById(reminderId)
                    if (followUp == null || followUp.isCompleted || !followUp.reminderEnabled) {
                        if (BuildConfig.DEBUG) {
                            Log.d("ReminderReceiver", "skipping notification: follow-up inactive or missing")
                        }
                        return@launch
                    }
                    followUp.patientId
                } else {
                    val reminder = db.reminderDao().getReminderById(reminderId)
                    if (reminder == null || reminder.status != ReminderStatus.PENDING) {
                        if (BuildConfig.DEBUG) {
                            Log.d("ReminderReceiver", "skipping notification: reminder no longer pending")
                        }
                        return@launch
                    }
                    reminder.patientId
                }

                if (patientId != null && db.patientDao().isPatientArchived(patientId) == true) {
                    if (BuildConfig.DEBUG) {
                        Log.d("ReminderReceiver", "skipping notification: patient is archived")
                    }
                    return@launch
                }

                val prefs = ThemePreferences(context)
                val isEnabled = if (type == ReminderConstants.TYPE_MEDICINE) {
                    prefs.medicineRemindersEnabledFlow.first()
                } else {
                    prefs.followupRemindersEnabledFlow.first()
                }
                if (!isEnabled) {
                    if (BuildConfig.DEBUG) {
                        Log.d("ReminderReceiver", "Skipped $type notification because user disabled it in settings")
                    }
                    return@launch
                }

                val soundEnabled = prefs.notificationSoundEnabledFlow.first()
                val is24Hour = NotificationHelper.is24HourPreferred(context)
                val patientName = PatientNotificationLabel.resolve(context, patientId)
                val (notificationTitle, notificationBody) = NotificationHelper.buildReminderNotificationText(
                    context = localizedContext,
                    type = type,
                    itemName = medicineName,
                    scheduledAt = scheduledAt,
                    is24Hour = is24Hour,
                    patientName = patientName
                )

                val accentColor = NotificationHelper.resolveNotificationAccentColor(context)
                val publicNotification = NotificationHelper.buildPublicNotification(localizedContext, accentColor)
                val builder = NotificationCompat.Builder(context, NotificationHelper.CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_launcher_foreground)
                    .setContentTitle(notificationTitle)
                    .setContentText(notificationBody)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(notificationBody))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_ALARM)
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setPublicVersion(publicNotification)
                    .setDefaults(if (soundEnabled) NotificationCompat.DEFAULT_ALL else NotificationCompat.DEFAULT_VIBRATE)
                    .setSilent(!soundEnabled)
                    .setAutoCancel(true)
                    .setColor(accentColor)
                    .setContentIntent(contentPendingIntent)

                if (type == ReminderConstants.TYPE_MEDICINE) {
                    builder.addAction(
                        R.drawable.ic_launcher_foreground,
                        markTakenLabel,
                        markTakenPendingIntent
                    )
                }

                val notificationManager = NotificationManagerCompat.from(context)
                try {
                    notificationManager.notify(notificationId, builder.build())
                    if (BuildConfig.DEBUG) {
                        Log.d("ReminderReceiver", "Displayed reminder notification ($type)")
                    }
                } catch (e: SecurityException) {
                    if (BuildConfig.DEBUG) {
                        Log.e("ReminderReceiver", "SecurityException posting notification", e)
                    }
                }
            } finally {
                pendingResult?.finish()
            }
        }
    }

    private fun handleMarkTakenAction(context: Context, intent: Intent) {
        val reminderId = intent.getStringExtra(ReminderConstants.EXTRA_REMINDER_ID)
            ?.takeIf { it.isNotBlank() } ?: return
        // Recompute notification ID from reminderId rather than trusting intent extra
        val notificationId = reminderId.hashCode()

        // 1. Dismiss notification
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancel(notificationId)

        // 2. Cancel scheduled alarm
        val scheduler = ReminderScheduler(context)
        scheduler.cancelReminder(reminderId)

        // 3. Update Room Database status to TAKEN and takenAt = currentTime (idempotent, PENDING only)
        if (!inFlightReminderIds.add(reminderId)) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = MediciDatabase.getDatabase(context)
                val existing = db.reminderDao().getReminderById(reminderId)
                if (existing == null || existing.status != ReminderStatus.PENDING) {
                    if (BuildConfig.DEBUG) {
                        Log.d("ReminderReceiver", "Skipped mark-taken (missing or not PENDING)")
                    }
                    return@launch
                }
                if (existing.patientId != null && db.patientDao().isPatientArchived(existing.patientId) == true) {
                    if (BuildConfig.DEBUG) {
                        Log.d("ReminderReceiver", "Skipped mark-taken (patient is archived)")
                    }
                    return@launch
                }
                val nowIso = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                val take = db.prescriptionDao().takeDose(reminderId, nowIso, onlyPending = true)
                if (!take.newlyTaken) return@launch
                val stockResult = take.stock
                if (stockResult != null && (stockResult.crossedLowStockThreshold || stockResult.wasInsufficientStock)) {
                    val patientName = PatientNotificationLabel.resolve(context, existing.patientId)
                    val accentColor = NotificationHelper.resolveNotificationAccentColor(context)
                    NotificationHelper.showLowStockNotification(
                        context = AppLanguage.localizedContext(context),
                        medicineId = stockResult.medicine.id,
                        medicineName = stockResult.medicine.name,
                        patientName = patientName,
                        daysRemaining = stockResult.daysRemaining,
                        accentColor = accentColor
                    )
                }
                val knownMedicine = stockResult?.medicine
                if (knownMedicine == null || (!knownMedicine.isAsNeeded && knownMedicine.durationDays == null)) {
                    val affectedMedicineId = knownMedicine?.id
                        ?: db.prescriptionDao().getDoseScheduleById(existing.doseScheduleId)?.medicineId
                    if (affectedMedicineId != null) {
                        OngoingReminderRecalculator.recalculateOngoingRemindersForMedicine(
                            medicineId = affectedMedicineId,
                            prescriptionRepository = PrescriptionRepository(db.prescriptionDao()),
                            reminderRepository = ReminderRepository(db.reminderDao()),
                            reminderScheduler = scheduler
                        )
                    }
                }
                if (BuildConfig.DEBUG) {
                    Log.d("ReminderReceiver", "Marked reminder as TAKEN in database")
                }
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) {
                    Log.e("ReminderReceiver", "Error updating reminder status in database", e)
                }
            } finally {
                inFlightReminderIds.remove(reminderId)
                pendingResult?.finish()
            }
        }
    }

    private fun handleFireSlotGroupReminder(context: Context, intent: Intent) {
        val patientId = if (intent.hasExtra(ReminderConstants.EXTRA_PATIENT_ID)) {
            val rawId = intent.getLongExtra(ReminderConstants.EXTRA_PATIENT_ID, -1L)
            if (rawId < 0L) return
            rawId
        } else {
            null
        }
        val date = intent.getStringExtra(ReminderConstants.EXTRA_DATE)
            ?.takeIf { isValidIsoDate(it) } ?: return
        val slotName = intent.getStringExtra(ReminderConstants.EXTRA_SLOT) ?: return
        val slot = runCatching { DoseSlot.valueOf(slotName) }.getOrNull() ?: return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = MediciDatabase.getDatabase(context)
                val scheduler = ReminderScheduler(context)

                if (patientId != null && db.patientDao().isPatientArchived(patientId) == true) {
                    db.slotReminderStateDao().deleteByPatientDateSlot(patientId, date, slot)
                    scheduler.cancelSlotGroupAlarm(context, patientId, date, slot)
                    if (BuildConfig.DEBUG) {
                        Log.d("ReminderReceiver", "skipping slot-group notification: patient is archived")
                    }
                    return@launch
                }

                val pendingCount = db.reminderDao().countPendingInSlot(patientId, date, slot)
                if (pendingCount <= 0) {
                    scheduler.scheduleSlotGroupAlarmSuspend(context, patientId, date, slot)
                    return@launch
                }

                val prefs = ThemePreferences(context)
                val isEnabled = prefs.medicineRemindersEnabledFlow.first()
                val soundEnabled = prefs.notificationSoundEnabledFlow.first()

                if (isEnabled) {
                    val patientName = PatientNotificationLabel.resolve(context, patientId)
                    val localizedContext = AppLanguage.localizedContext(context)
                    NotificationHelper.createNotificationChannel(localizedContext)

                    val notificationId = "slot_group_${patientId ?: "null"}_${date}_${slot.name}".hashCode()
                    val contentIntent = Intent(context, MainActivity::class.java).apply {
                        this.action = ReminderConstants.ACTION_NOTIFICATION_TAP
                        putExtra(ReminderConstants.EXTRA_NOTIFICATION_ID, notificationId)
                        putExtra(ReminderConstants.EXTRA_NOTIFICATION_TYPE, ReminderConstants.TYPE_SLOT_GROUP)
                        if (patientId != null) {
                            putExtra(ReminderConstants.EXTRA_PATIENT_ID, patientId)
                        }
                        putExtra(ReminderConstants.EXTRA_DATE, date)
                        putExtra(ReminderConstants.EXTRA_SLOT, slot.name)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }

                    val contentPendingIntent = PendingIntent.getActivity(
                        context,
                        notificationId,
                        contentIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )

                    val markAllTakenIntent = Intent(context, ReminderReceiver::class.java).apply {
                        this.action = ReminderConstants.ACTION_MARK_SLOT_GROUP_TAKEN
                        putExtra(ReminderConstants.EXTRA_NOTIFICATION_ID, notificationId)
                        putExtra(ReminderConstants.EXTRA_NOTIFICATION_TYPE, ReminderConstants.TYPE_SLOT_GROUP)
                        if (patientId != null) {
                            putExtra(ReminderConstants.EXTRA_PATIENT_ID, patientId)
                        }
                        putExtra(ReminderConstants.EXTRA_DATE, date)
                        putExtra(ReminderConstants.EXTRA_SLOT, slot.name)
                    }

                    val markAllTakenPendingIntent = PendingIntent.getBroadcast(
                        context,
                        notificationId + 1,
                        markAllTakenIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )

                    val markAllTakenLabel = localizedContext.getString(R.string.action_mark_all_taken)

                    val slotLabel = localizedContext.getString(getDoseSlotResId(slot))
                    val notificationTitle = localizedContext.getString(R.string.notification_reminder_title)
                    val baseBody = localizedContext.getString(R.string.notification_slot_group_body, slotLabel)
                    val notificationBody = if (!patientName.isNullOrBlank()) {
                        localizedContext.getString(R.string.notification_body_with_patient, patientName, baseBody)
                    } else {
                        baseBody
                    }

                    val accentColor = NotificationHelper.resolveNotificationAccentColor(context)
                    val publicNotification = NotificationHelper.buildPublicNotification(localizedContext, accentColor)
                    val builder = NotificationCompat.Builder(context, NotificationHelper.CHANNEL_ID)
                        .setSmallIcon(R.drawable.ic_launcher_foreground)
                        .setContentTitle(notificationTitle)
                        .setContentText(notificationBody)
                        .setStyle(NotificationCompat.BigTextStyle().bigText(notificationBody))
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setCategory(NotificationCompat.CATEGORY_ALARM)
                        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                        .setPublicVersion(publicNotification)
                        .setDefaults(if (soundEnabled) NotificationCompat.DEFAULT_ALL else NotificationCompat.DEFAULT_VIBRATE)
                        .setSilent(!soundEnabled)
                        .setAutoCancel(true)
                        .setColor(accentColor)
                        .setContentIntent(contentPendingIntent)
                        .addAction(
                            R.drawable.ic_launcher_foreground,
                            markAllTakenLabel,
                            markAllTakenPendingIntent
                        )

                    val notificationManager = NotificationManagerCompat.from(context)
                    try {
                        notificationManager.notify(notificationId, builder.build())
                        if (BuildConfig.DEBUG) {
                            Log.d("ReminderReceiver", "Displayed slot-group notification for slot=${slot.name}")
                        }
                    } catch (e: SecurityException) {
                        if (BuildConfig.DEBUG) {
                            Log.e("ReminderReceiver", "SecurityException posting slot-group notification", e)
                        }
                    }
                }

                scheduler.scheduleSlotGroupAlarmSuspend(context, patientId, date, slot)
            } finally {
                pendingResult?.finish()
            }
        }
    }

    private fun handleMarkSlotGroupTakenAction(context: Context, intent: Intent) {
        val patientId = if (intent.hasExtra(ReminderConstants.EXTRA_PATIENT_ID)) {
            val rawId = intent.getLongExtra(ReminderConstants.EXTRA_PATIENT_ID, -1L)
            if (rawId < 0L) return
            rawId
        } else {
            null
        }
        val date = intent.getStringExtra(ReminderConstants.EXTRA_DATE)
            ?.takeIf { isValidIsoDate(it) } ?: return
        val slotName = intent.getStringExtra(ReminderConstants.EXTRA_SLOT) ?: return
        val slot = runCatching { DoseSlot.valueOf(slotName) }.getOrNull() ?: return
        // Recompute notification ID from validated slot-group key rather than trusting intent extra
        val notificationId = "slot_group_${patientId ?: "null"}_${date}_${slot.name}".hashCode()

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancel(notificationId)

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            val scheduler = ReminderScheduler(context)
            try {
                try {
                    val db = MediciDatabase.getDatabase(context)
                    if (patientId != null && db.patientDao().isPatientArchived(patientId) == true) {
                        db.slotReminderStateDao().deleteByPatientDateSlot(patientId, date, slot)
                        scheduler.cancelSlotGroupAlarm(context, patientId, date, slot)
                        if (BuildConfig.DEBUG) {
                            Log.d("ReminderReceiver", "Skipping slot-group mark-taken: patient is archived")
                        }
                        return@launch
                    }
                    val reminderDao = db.reminderDao()
                    val prescriptionDao = db.prescriptionDao()
                    val pendingIds = reminderDao.getPendingReminderIdsInSlot(patientId, date, slot)
                    val nowIso = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                    val patientName = PatientNotificationLabel.resolve(context, patientId)
                    val affectedMedicineIds = mutableSetOf<String>()
                    for (reminderId in pendingIds) {
                        if (!inFlightReminderIds.add(reminderId)) continue
                        try {
                            val existing = reminderDao.getReminderById(reminderId)
                            if (existing == null || existing.status != ReminderStatus.PENDING) {
                                continue
                            }
                            if (existing.patientId != null && db.patientDao().isPatientArchived(existing.patientId) == true) {
                                continue
                            }
                            val take = prescriptionDao.takeDose(reminderId, nowIso, onlyPending = true)
                            if (!take.newlyTaken) continue
                            val stockResult = take.stock
                            if (stockResult != null && (stockResult.crossedLowStockThreshold || stockResult.wasInsufficientStock)) {
                                val accentColor = NotificationHelper.resolveNotificationAccentColor(context)
                                NotificationHelper.showLowStockNotification(
                                    context = AppLanguage.localizedContext(context),
                                    medicineId = stockResult.medicine.id,
                                    medicineName = stockResult.medicine.name,
                                    patientName = patientName,
                                    daysRemaining = stockResult.daysRemaining,
                                    accentColor = accentColor
                                )
                            }
                            val knownMedicine = stockResult?.medicine
                            if (knownMedicine == null || (!knownMedicine.isAsNeeded && knownMedicine.durationDays == null)) {
                                val medId = knownMedicine?.id
                                    ?: prescriptionDao.getDoseScheduleById(existing.doseScheduleId)?.medicineId
                                if (medId != null) {
                                    affectedMedicineIds.add(medId)
                                }
                            }
                        } finally {
                            inFlightReminderIds.remove(reminderId)
                        }
                    }
                    if (affectedMedicineIds.isNotEmpty()) {
                        val prescriptionRepository = PrescriptionRepository(prescriptionDao)
                        val reminderRepository = ReminderRepository(reminderDao)
                        for (medId in affectedMedicineIds) {
                            OngoingReminderRecalculator.recalculateOngoingRemindersForMedicine(
                                medicineId = medId,
                                prescriptionRepository = prescriptionRepository,
                                reminderRepository = reminderRepository,
                                reminderScheduler = scheduler
                            )
                        }
                    }
                    if (BuildConfig.DEBUG) {
                        Log.d("ReminderReceiver", "Marked ${pendingIds.size} reminders as TAKEN in slot=${slot.name}")
                    }
                } catch (e: Exception) {
                    if (BuildConfig.DEBUG) {
                        Log.e("ReminderReceiver", "Error updating slot-group reminder statuses in database", e)
                    }
                }

                scheduler.scheduleSlotGroupAlarmSuspend(context, patientId, date, slot)
            } finally {
                pendingResult?.finish()
            }
        }
    }
}
