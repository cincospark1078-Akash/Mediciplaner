package com.mediciplanner.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.dao.PatientDao
import com.mediciplanner.app.data.local.entity.PatientEntity
import com.mediciplanner.app.data.repository.ActivePatientRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class ActivePatientRepositoryTest {

    private lateinit var context: Context
    private lateinit var database: MediciDatabase
    private lateinit var patientDao: PatientDao
    private lateinit var repository: ActivePatientRepository

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        patientDao = database.patientDao()
        repository = ActivePatientRepository(context, patientDao)
        repository.clearStoredActivePatient()
    }

    @After
    fun tearDown() = runBlocking {
        repository.clearStoredActivePatient()
        database.close()
    }

    @Test
    fun whenNothingStored_activePatientDefaultsToSmallestIdPatient() = runBlocking {
        val firstId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 2000L)
        )
        val secondId = patientDao.insertPatient(
            PatientEntity(name = "মা", relation = "মা", createdAt = 1000L)
        )
        assertTrue(firstId < secondId)

        val activePatient = repository.activePatient.first()
        val activePatientId = repository.activePatientId.first()

        assertNotNull(activePatient)
        assertEquals(firstId, activePatient?.id)
        assertEquals("নিজে", activePatient?.name)
        assertEquals(firstId, activePatientId)
    }

    @Test
    fun setActivePatientToSecondPatient_updatesAndPersistsAcrossNewRepositoryInstance() = runBlocking {
        val firstId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val secondId = patientDao.insertPatient(
            PatientEntity(name = "রহিমা বেগম", relation = "দাদি", createdAt = 2000L)
        )
        assertTrue(firstId < secondId)

        val updated = repository.setActivePatient(secondId)
        assertTrue(updated)
        assertEquals(secondId, repository.activePatient.first()?.id)
        assertEquals(secondId, repository.activePatientId.first())

        val newRepositoryInstance = ActivePatientRepository(context, patientDao)
        val persistedPatient = newRepositoryInstance.activePatient.first()
        val persistedPatientId = newRepositoryInstance.activePatientId.first()

        assertNotNull(persistedPatient)
        assertEquals(secondId, persistedPatient?.id)
        assertEquals("রহিমা বেগম", persistedPatient?.name)
        assertEquals(secondId, persistedPatientId)
    }

    @Test
    fun whenStoredActivePatientDeleted_fallsBackToSmallestIdPatient() = runBlocking {
        val firstId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val secondPatient = PatientEntity(name = "বাবা", relation = "বাবা", createdAt = 2000L)
        val secondId = patientDao.insertPatient(secondPatient)

        assertTrue(repository.setActivePatient(secondId))
        assertEquals(secondId, repository.activePatient.first()?.id)

        patientDao.deletePatient(secondPatient.copy(id = secondId))

        val fallbackPatient = repository.activePatient.first()
        val fallbackPatientId = repository.activePatientId.first()

        assertNotNull(fallbackPatient)
        assertEquals(firstId, fallbackPatient?.id)
        assertEquals("নিজে", fallbackPatient?.name)
        assertEquals(firstId, fallbackPatientId)
    }

    @Test
    fun setActivePatientWithNonExistentId_returnsFalseAndDoesNotChangeActivePatient() = runBlocking {
        patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val secondId = patientDao.insertPatient(
            PatientEntity(name = "মা", relation = "মা", createdAt = 2000L)
        )

        assertTrue(repository.setActivePatient(secondId))
        assertEquals(secondId, repository.activePatientId.first())

        val result = repository.setActivePatient(99999L)

        assertFalse(result)
        assertEquals(secondId, repository.activePatient.first()?.id)
        assertEquals(secondId, repository.activePatientId.first())
    }

    @Test
    fun whenPatientsTableIsEmpty_activePatientIsNull() = runBlocking {
        assertNull(repository.activePatient.first())
        assertNull(repository.activePatientId.first())
    }
}
