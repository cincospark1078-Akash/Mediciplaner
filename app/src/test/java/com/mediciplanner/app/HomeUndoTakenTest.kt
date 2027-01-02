package com.mediciplanner.app

import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.room.Room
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
import com.mediciplanner.app.data.preferences.ThemePreferences
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.ui.screens.home.HomeViewModel
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HomeUndoTakenTest {

    private lateinit var database: MediciDatabase
    private lateinit var viewModel: HomeViewModel

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        viewModel = HomeViewModel(
            PrescriptionRepository(database.prescriptionDao()),
            ReminderRepository(database.reminderDao()),
            ThemePreferences(context)
        )
    }

    @After
    fun tearDown() {
        viewModel.viewModelScope.cancel()
        database.close()
    }

    @Test
    fun undoRestoresStockAndPendingStatus() = runBlocking {
        val dao = database.prescriptionDao()
        dao.insertPrescription(PrescriptionEntity(id = "p", date = "2027-01-01", createdAt = "2027-01-01T00:00:00"))
        dao.insertMedicine(
            MedicineEntity(
                id = "m", prescriptionId = "p", name = "Napa", type = MedicineType.TABLET,
                strength = 500.0, strengthUnit = "mg", durationDays = 5, foodRule = FoodRule.AFTER,
                stockCount = 10, initialStock = 30, createdAt = "2027-01-01T00:00:00"
            )
        )
        dao.insertDoseSchedule(
            DoseScheduleEntity(id = "s", medicineId = "m", slot = DoseSlot.MORNING, time = "08:00", doseAmount = 1.0, doseUnit = "টি")
        )
        database.reminderDao().insertReminder(
            ReminderEntity(id = "r", doseScheduleId = "s", scheduledAt = "2027-01-01T08:00:00")
        )
        dao.takeDose("r", "2027-01-01T08:05:00")

        viewModel.undoTaken("r")

        // The ViewModel works on Dispatchers.IO; wait for its final message.
        repeat(100) { if (viewModel.toastMessage.value == null) Thread.sleep(50) }
        assertEquals(R.string.msg_track_undo_done, viewModel.toastMessage.value?.messageResId)
        assertEquals(10, dao.getMedicineById("m")!!.stockCount)
        assertEquals(ReminderStatus.PENDING, database.reminderDao().getReminderById("r")!!.status)
    }
}
