package com.mediciplanner.app

import android.app.AlarmManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.notification.ReminderScheduler
import com.mediciplanner.app.notification.ReminderSchedulingConfig
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReminderSchedulingConfigStubTest {

    @Test
    fun useSlotGroupSchedulingDefaultsToFalse_andStubIsNoOp() {
        assertFalse(ReminderSchedulingConfig.USE_SLOT_GROUP_SCHEDULING)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarmManager = Shadows.shadowOf(alarmManager)

        val scheduler = ReminderScheduler(context)
        scheduler.scheduleSlotGroupAlarm(context, null, "2026-11-29", DoseSlot.MORNING)

        assertTrue(shadowAlarmManager.scheduledAlarms.isEmpty())
    }
}
