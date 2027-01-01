package com.mediciplanner.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.MissReason
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.local.entity.ReminderEntity
import com.mediciplanner.app.data.local.entity.ReminderStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AtomicTakeDoseTest {
    private lateinit var db: MediciDatabase
    private val dao get() = db.prescriptionDao()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java).build()
    }

    @After
    fun tearDown() = db.close()

    private suspend fun seed(stock: Int, dose: Double, status: ReminderStatus = ReminderStatus.PENDING) {
        dao.insertPrescription(PrescriptionEntity(id = "p", date = "2027-01-01", createdAt = "2027-01-01T00:00:00"))
        dao.insertMedicine(
            MedicineEntity(
                id = "m", prescriptionId = "p", name = "Napa", type = MedicineType.TABLET,
                strength = 500.0, strengthUnit = "mg", durationDays = 5, foodRule = FoodRule.AFTER,
                stockCount = stock, initialStock = 30, createdAt = "2027-01-01T00:00:00"
            )
        )
        dao.insertDoseSchedule(
            DoseScheduleEntity(id = "s", medicineId = "m", slot = DoseSlot.MORNING, time = "08:00", doseAmount = dose, doseUnit = "টি")
        )
        db.reminderDao().insertReminder(
            ReminderEntity(id = "r", doseScheduleId = "s", scheduledAt = "2027-01-01T08:00:00", status = status)
        )
    }

    private suspend fun stock() = dao.getMedicineById("m")!!.stockCount
    private suspend fun reminder() = db.reminderDao().getReminderById("r")!!

    @Test
    fun zeroStock_warns_andUndoAddsNothing() = runBlocking {
        seed(stock = 0, dose = 2.0)
        val take = dao.takeDose("r", "2027-01-01T08:05:00")
        assertTrue(take.stock!!.wasInsufficientStock)
        assertEquals(0, reminder().stockDecremented)
        assertTrue(dao.undoTakenDose("r"))
        assertEquals(0, stock())
    }

    @Test
    fun partialStock_undoRestoresOnlyWhatWasRemoved() = runBlocking {
        seed(stock = 1, dose = 2.0)
        dao.takeDose("r", "2027-01-01T08:05:00")
        assertEquals(0, stock())
        dao.undoTakenDose("r")
        assertEquals(1, stock())
        assertEquals(ReminderStatus.PENDING, reminder().status)
        assertNull(reminder().takenAt)
    }

    @Test
    fun concurrentTakes_decrementOnce_andKeepFirstTakenAt() = runBlocking {
        seed(stock = 10, dose = 1.0)
        val results = (1..8).map { i ->
            async(Dispatchers.IO) { dao.takeDose("r", "2027-01-01T08:0$i:00") to i }
        }.awaitAll()
        val winner = results.single { it.first.newlyTaken }.second
        assertEquals(9, stock())
        assertEquals("2027-01-01T08:0$winner:00", reminder().takenAt)
    }

    @Test
    fun notificationPath_doesNotOverwriteMissed() = runBlocking {
        seed(stock = 10, dose = 1.0, status = ReminderStatus.MISSED)
        assertTrue(!dao.takeDose("r", "2027-01-01T08:05:00", onlyPending = true).newlyTaken)
        assertEquals(10, stock())
    }

    @Test
    fun markingMissed_clearsTakenAt() = runBlocking {
        seed(stock = 10, dose = 1.0)
        dao.takeDose("r", "2027-01-01T08:05:00")
        db.reminderDao().updateReminderStatusWithMissReason("r", ReminderStatus.MISSED, MissReason.FORGOTTEN)
        assertNull(reminder().takenAt)
    }
}
