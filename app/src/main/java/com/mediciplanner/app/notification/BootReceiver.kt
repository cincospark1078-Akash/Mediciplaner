package com.mediciplanner.app.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.mediciplanner.app.BuildConfig
import com.mediciplanner.app.R
import com.mediciplanner.app.core.util.AppLanguage
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseSlot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action == Intent.ACTION_BOOT_COMPLETED || action == "android.intent.action.QUICKBOOT_POWERON") {
            if (BuildConfig.DEBUG) {
                Log.d("BootReceiver", "Boot completed received. Re-scheduling pending reminders.")
            }

            val localizedContext = AppLanguage.localizedContext(context)
            NotificationHelper.createNotificationChannel(localizedContext)

            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val db = MediciDatabase.getDatabase(context)
                    val archivedPatientIds = db.patientDao().getArchivedPatientIds().toSet()
                    val pendingReminders = db.reminderDao().getAllPendingReminders()
                        .filter { it.patientId == null || it.patientId !in archivedPatientIds }
                    val scheduler = ReminderScheduler(context)

                    for (reminder in pendingReminders) {
                        val medicineName = db.prescriptionDao().getMedicineNameByScheduleId(reminder.doseScheduleId)
                            ?: localizedContext.getString(R.string.today_medicines_header)

                        scheduler.scheduleReminder(reminder, medicineName)
                    }

                    val activeFollowUps = db.followUpDao().getActiveReminderFollowUps()
                        .filter { it.patientId == null || it.patientId !in archivedPatientIds }
                    for (followUp in activeFollowUps) {
                        scheduler.scheduleFollowUpReminder(followUp)
                    }
                    if (BuildConfig.DEBUG) {
                        Log.d("BootReceiver", "Re-scheduled ${pendingReminders.size} pending reminders and ${activeFollowUps.size} follow-ups after reboot.")
                    }

                    if (ReminderSchedulingConfig.USE_SLOT_GROUP_SCHEDULING) {
                        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
                        val activePatients = db.patientDao().getAllPatients().first()
                        val targetPatientIds = buildSet<Long?> {
                            activePatients.forEach { add(it.id) }
                            pendingReminders.forEach { add(it.patientId) }
                            if (isEmpty()) {
                                add(null)
                            }
                        }
                        for (pid in targetPatientIds) {
                            for (slot in DoseSlot.values()) {
                                if (slot == DoseSlot.CUSTOM) continue
                                scheduler.scheduleSlotGroupAlarmSuspend(context, patientId = pid, date = today, slot = slot)
                            }
                        }
                        if (BuildConfig.DEBUG) {
                            Log.d("BootReceiver", "Slot-group alarms refreshed for $today across ${targetPatientIds.size} patient scope(s)")
                        }
                    }
                } catch (e: Exception) {
                    if (BuildConfig.DEBUG) {
                        Log.e("BootReceiver", "Error re-scheduling reminders after reboot", e)
                    }
                } finally {
                    pendingResult?.finish()
                }
            }
        }
    }
}
