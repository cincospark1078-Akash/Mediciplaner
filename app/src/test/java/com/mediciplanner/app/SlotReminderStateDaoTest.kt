package com.mediciplanner.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.dao.SlotReminderStateDao
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.SlotReminderState
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SlotReminderStateDaoTest {

    private lateinit var db: MediciDatabase
    private lateinit var dao: SlotReminderStateDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.slotReminderStateDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun insertReadReplaceAndDelete_withNullPatientId() = runTest {
        val initial = SlotReminderState(
            patientId = null,
            date = "2026-11-28",
            slot = DoseSlot.MORNING,
            repeatCount = 1,
            nextRepeatAt = 1700000900000L,
            lastNotifiedAt = 1700000000000L
        )
        val insertedId = dao.insertOrUpdate(initial)
        assertTrue(insertedId > 0L)

        val loaded = dao.getByPatientDateSlot(null, "2026-11-28", DoseSlot.MORNING)
        assertNotNull(loaded)
        assertEquals(insertedId, loaded?.id)
        assertNull(loaded?.patientId)
        assertEquals("2026-11-28", loaded?.date)
        assertEquals(DoseSlot.MORNING, loaded?.slot)
        assertEquals(1, loaded?.repeatCount)
        assertEquals(1700000900000L, loaded?.nextRepeatAt)
        assertEquals(1700000000000L, loaded?.lastNotifiedAt)

        // Insert again with the same (patientId=null, date, slot) and different repeatCount
        val replacement = SlotReminderState(
            patientId = null,
            date = "2026-11-28",
            slot = DoseSlot.MORNING,
            repeatCount = 3,
            nextRepeatAt = 1700002700000L,
            lastNotifiedAt = 1700001800000L
        )
        dao.insertOrUpdate(replacement)

        val reloaded = dao.getByPatientDateSlot(null, "2026-11-28", DoseSlot.MORNING)
        assertNotNull(reloaded)
        assertEquals(3, reloaded?.repeatCount)
        assertEquals(1700002700000L, reloaded?.nextRepeatAt)
        assertEquals(1700001800000L, reloaded?.lastNotifiedAt)

        // Confirm there is still only 1 row (replaced rather than duplicated)
        db.openHelper.writableDatabase.query("SELECT COUNT(*) FROM slot_reminder_states").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.getInt(0))
        }

        // Delete and verify null
        dao.deleteByPatientDateSlot(null, "2026-11-28", DoseSlot.MORNING)
        val afterDelete = dao.getByPatientDateSlot(null, "2026-11-28", DoseSlot.MORNING)
        assertNull(afterDelete)
    }
}
