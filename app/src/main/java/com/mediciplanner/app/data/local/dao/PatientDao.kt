package com.mediciplanner.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.mediciplanner.app.data.local.entity.PatientEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PatientDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPatient(patient: PatientEntity): Long

    @Query("SELECT * FROM patients WHERE isArchived = 0 ORDER BY createdAt ASC")
    fun getAllPatients(): Flow<List<PatientEntity>>

    @Query("SELECT * FROM patients WHERE id = :id AND isArchived = 0")
    fun getPatientById(id: Long): Flow<PatientEntity?>

    @Query("SELECT COUNT(*) FROM patients WHERE isArchived = 0")
    fun getActivePatientCount(): Flow<Int>

    @Query("UPDATE patients SET isArchived = 1 WHERE id = :id")
    suspend fun archivePatient(id: Long)

    @Update
    suspend fun updatePatient(patient: PatientEntity)

    @Delete
    suspend fun deletePatient(patient: PatientEntity)
}
