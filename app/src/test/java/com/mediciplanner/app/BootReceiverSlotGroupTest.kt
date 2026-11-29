package com.mediciplanner.app

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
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
import com.mediciplanner.app.data.local.entity.SlotReminderState
import com.mediciplanner.app.notification.BootReceiver
import com.mediciplanner.app.notification.ReminderConstants
import com.mediciplanner.app.notification.ReminderSchedulingConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BootReceiverSlotGroupTest {

    private lateinit var context: Context
    private lateinit var alarmManager: AlarmManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        MediciDatabase.closeDatabase()
        context.getDatabasePath(MediciDatabase.DATABASE_NAME).delete()
        alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    }

    @After
    fun tearDown() {
        ReminderSchedulingConfig.USE_SLOT_GROUP_SCHEDULING = false
        MediciDatabase.closeDatabase()
        context.getDatabasePath(MediciDatabase.DATABASE_NAME).delete()
    }

    @Test
    fun bootCompleted_withFlagEnabled_schedulesSlotGroupAlarmOnlyForPendingNonCustomSlots() = runTest {
        assertFalse("Real default must remain false", ReminderSchedulingConfig.USE_SLOT_GROUP_SCHEDULING)

        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        withContext(Dispatchers.IO) {
            val db = MediciDatabase.getDatabase(context)
            db.prescriptionDao().insertPrescription(
                PrescriptionEntity(
                    id = "pres-1",
                    date = today,
                    createdAt = "${today}T00:00:00"
                )
            )
            db.prescriptionDao().insertMedicine(
                MedicineEntity(
                    id = "med-1",
                    prescriptionId = "pres-1",
                    name = "নাপা",
                    type = MedicineType.TABLET,
                    foodRule = FoodRule.AFTER,
                    createdAt = "${today}T00:00:00"
                )
            )
            val morningSched = DoseScheduleEntity(
                id = "sched-morning",
                medicineId = "med-1",
                slot = DoseSlot.MORNING,
                time = "08:00",
                doseAmount = 1.0,
                doseUnit = "টি"
            )
            val nightSched = DoseScheduleEntity(
                id = "sched-night",
                medicineId = "med-1",
                slot = DoseSlot.NIGHT,
                time = "22:00",
                doseAmount = 1.0,
                doseUnit = "টি"
            )
            val customSched = DoseScheduleEntity(
                id = "sched-custom",
                medicineId = "med-1",
                slot = DoseSlot.CUSTOM,
                time = "23:00",
                doseAmount = 1.0,
                doseUnit = "টি"
            )
            db.prescriptionDao().insertDoseSchedules(listOf(morningSched, nightSched, customSched))
            db.reminderDao().insertReminders(
                listOf(
                    ReminderEntity(
                        id = "rem-morning-taken",
                        doseScheduleId = "sched-morning",
                        scheduledAt = "${today}T08:00:00",
                        status = ReminderStatus.TAKEN,
                        takenAt = "${today}T08:05:00",
                        patientId = null
                    ),
                    ReminderEntity(
                        id = "rem-night-pending",
                        doseScheduleId = "sched-night",
                        scheduledAt = "${today}T22:00:00",
                        status = ReminderStatus.PENDING,
                        patientId = null
                    ),
                    ReminderEntity(
                        id = "rem-custom-pending",
                        doseScheduleId = "sched-custom",
                        scheduledAt = "${today}T23:00:00",
                        status = ReminderStatus.PENDING,
                        patientId = null
                    )
                )
            )
            // Seed stale state for MORNING to confirm non-pending slot is cleared
            db.slotReminderStateDao().insertOrUpdate(
                SlotReminderState(
                    patientId = null,
                    date = today,
                    slot = DoseSlot.MORNING,
                    repeatCount = 1
                )
            )
        }

        ReminderSchedulingConfig.USE_SLOT_GROUP_SCHEDULING = true
        BootReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))

        val shadowAlarmManager = Shadows.shadowOf(alarmManager)
        val deadline = System.currentTimeMillis() + 5_000L
        var slotGroupAlarms = emptyList<Intent>()
        while (System.currentTimeMillis() < deadline) {
            @Suppress("DEPRECATION")
            val currentAlarms = shadowAlarmManager.scheduledAlarms
                .mapNotNull { it.operation }
                .map { Shadows.shadowOf(it).savedIntent }
                .filter { it.action == ReminderConstants.ACTION_FIRE_SLOT_GROUP_REMINDER }
            val morningState = withContext(Dispatchers.IO) {
                MediciDatabase.getDatabase(context).slotReminderStateDao()
                    .getByPatientDateSlot(null, today, DoseSlot.MORNING)
            }
            val nightState = withContext(Dispatchers.IO) {
                MediciDatabase.getDatabase(context).slotReminderStateDao()
                    .getByPatientDateSlot(null, today, DoseSlot.NIGHT)
            }
            if (currentAlarms.isNotEmpty() && morningState == null && nightState != null) {
                slotGroupAlarms = currentAlarms
                break
            }
            Thread.sleep(25)
        }

        assertEquals(1, slotGroupAlarms.size)
        assertEquals(DoseSlot.NIGHT.name, slotGroupAlarms.first().getStringExtra(ReminderConstants.EXTRA_SLOT))

        withContext(Dispatchers.IO) {
            val stateDao = MediciDatabase.getDatabase(context).slotReminderStateDao()
            assertNotNull(stateDao.getByPatientDateSlot(null, today, DoseSlot.NIGHT))
            assertNull(stateDao.getByPatientDateSlot(null, today, DoseSlot.MORNING))
            assertNull(stateDao.getByPatientDateSlot(null, today, DoseSlot.CUSTOM))
        }
    }
}
