package com.mediciplanner.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.SlotReminderState

@Dao
interface SlotReminderStateDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRaw(state: SlotReminderState): Long

    @Transaction
    suspend fun insertOrUpdate(state: SlotReminderState): Long {
        val existing = getByPatientDateSlot(state.patientId, state.date, state.slot)
        val toSave = if (existing != null && state.id == 0L) {
            state.copy(id = existing.id)
        } else {
            state
        }
        return insertRaw(toSave)
    }

    @Query("SELECT * FROM slot_reminder_states WHERE patientId IS :patientId AND date = :date AND slot = :slot LIMIT 1")
    suspend fun getByPatientDateSlot(patientId: Long?, date: String, slot: DoseSlot): SlotReminderState?

    @Query("DELETE FROM slot_reminder_states WHERE patientId IS :patientId AND date = :date AND slot = :slot")
    suspend fun deleteByPatientDateSlot(patientId: Long?, date: String, slot: DoseSlot)

    @Query("SELECT * FROM slot_reminder_states WHERE patientId = :patientId")
    suspend fun getByPatientId(patientId: Long): List<SlotReminderState>

    @Query("DELETE FROM slot_reminder_states WHERE patientId = :patientId")
    suspend fun deleteByPatientId(patientId: Long)
}
