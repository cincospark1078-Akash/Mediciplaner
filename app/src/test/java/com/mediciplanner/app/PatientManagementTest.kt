package com.mediciplanner.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.dao.PatientDao
import com.mediciplanner.app.data.local.entity.PatientEntity
import com.mediciplanner.app.data.repository.ActivePatientRepository
import com.mediciplanner.app.data.repository.AddPatientResult
import com.mediciplanner.app.data.repository.PatientRepository
import com.mediciplanner.app.ui.screens.patient.PatientSwitcherUiState
import com.mediciplanner.app.ui.screens.patient.PatientSwitcherViewModel
import com.mediciplanner.app.ui.screens.patient.PatientSwitcherViewModelFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PatientManagementTest {

    private lateinit var context: Context
    private lateinit var database: MediciDatabase
    private lateinit var patientDao: PatientDao
    private lateinit var patientRepository: PatientRepository
    private lateinit var activePatientRepository: ActivePatientRepository

    @Before
    fun setUp() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        patientDao = database.patientDao()
        patientRepository = PatientRepository(patientDao)
        activePatientRepository = ActivePatientRepository(context, patientDao)
        activePatientRepository.clearStoredActivePatient()
    }

    @After
    fun tearDown() = runBlocking {
        activePatientRepository.clearStoredActivePatient()
        Dispatchers.resetMain()
        database.close()
    }

    private suspend fun awaitUiState(
        viewModel: PatientSwitcherViewModel,
        predicate: (PatientSwitcherUiState) -> Boolean
    ): PatientSwitcherUiState = withTimeout(3000) {
        viewModel.uiState.first(predicate)
    }

    @Test
    fun addPatient_trimsNameAndNormalizesBlankRelationToNull() = runBlocking {
        val resultWithBlankRelation = patientRepository.addPatient(
            name = "  রহিমা বেগম  ",
            relation = "   "
        )
        assertTrue(resultWithBlankRelation is AddPatientResult.Success)
        val firstId = (resultWithBlankRelation as AddPatientResult.Success).id

        val resultWithTrimmedRelation = patientRepository.addPatient(
            name = "করিম উদ্দিন",
            relation = " বাবা "
        )
        assertTrue(resultWithTrimmedRelation is AddPatientResult.Success)
        val secondId = (resultWithTrimmedRelation as AddPatientResult.Success).id

        val patients = patientDao.getAllPatients().first()
        assertEquals(2, patients.size)

        val firstPatient = patients.first { it.id == firstId }
        assertEquals("রহিমা বেগম", firstPatient.name)
        assertNull(firstPatient.relation)

        val secondPatient = patients.first { it.id == secondId }
        assertEquals("করিম উদ্দিন", secondPatient.name)
        assertEquals("বাবা", secondPatient.relation)
    }

    @Test
    fun addPatient_emptyOrWhitespaceName_returnsBlankWithoutInserting() = runBlocking {
        val emptyResult = patientRepository.addPatient("", "মা")
        val whitespaceResult = patientRepository.addPatient("   \t\n ", "দাদি")

        assertEquals(AddPatientResult.Blank, emptyResult)
        assertEquals(AddPatientResult.Blank, whitespaceResult)
        assertTrue(patientDao.getAllPatients().first().isEmpty())
    }

    @Test
    fun addPatient_nameLengthBoundaries_31TooLongAnd30Success() = runBlocking {
        val name31 = "a".repeat(31)
        val name30 = "b".repeat(30)

        val tooLongResult = patientRepository.addPatient(name31, null)
        assertEquals(AddPatientResult.TooLong, tooLongResult)
        assertTrue(patientDao.getAllPatients().first().isEmpty())

        val successResult = patientRepository.addPatient(name30, null)
        assertTrue(successResult is AddPatientResult.Success)
        val patients = patientDao.getAllPatients().first()
        assertEquals(1, patients.size)
        assertEquals(name30, patients.first().name)
    }

    @Test
    fun addPatient_duplicateDetection_handlesTrimmedBanglaAndCaseInsensitiveEnglish() = runBlocking {
        patientRepository.addPatient("দাদি", null)
        patientRepository.addPatient("Rina", null)

        val exactBanglaDup = patientRepository.addPatient("দাদি", "নানি")
        val spacedBanglaDup = patientRepository.addPatient(" দাদি ", "ফুপু")
        val caseInsensitiveEnglishDup = patientRepository.addPatient("rina", "বোন")

        assertEquals(AddPatientResult.Duplicate, exactBanglaDup)
        assertEquals(AddPatientResult.Duplicate, spacedBanglaDup)
        assertEquals(AddPatientResult.Duplicate, caseInsensitiveEnglishDup)
        assertEquals(2, patientDao.getAllPatients().first().size)
    }

    @Test
    fun viewModel_addPatientSuccess_activatesNewPatientAndSetsHasMultiplePatientsTrue() = runBlocking {
        val defaultId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val factory = PatientSwitcherViewModelFactory(patientRepository, activePatientRepository)
        val viewModel = factory.create(PatientSwitcherViewModel::class.java)

        val collectorJob = launch { viewModel.uiState.collect {} }
        try {
            val initialState = awaitUiState(viewModel) { it.activePatientId == defaultId }
            assertFalse(initialState.hasMultiplePatients)

            viewModel.addPatient("রহিমা বেগম", "দাদি")

            val updatedState = awaitUiState(viewModel) {
                it.lastAddResult is AddPatientResult.Success &&
                    it.patients.size == 2 &&
                    it.activePatientId != defaultId
            }
            val newId = (updatedState.lastAddResult as AddPatientResult.Success).id
            assertEquals(newId, updatedState.activePatientId)
            assertTrue(updatedState.hasMultiplePatients)
        } finally {
            collectorJob.cancel()
        }
    }

    @Test
    fun viewModel_selectPatient_updatesActivePatientId() = runBlocking {
        val firstId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val secondId = patientDao.insertPatient(
            PatientEntity(name = "করিম", relation = "ভাই", createdAt = 2000L)
        )
        val viewModel = PatientSwitcherViewModel(patientRepository, activePatientRepository)

        val collectorJob = launch { viewModel.uiState.collect {} }
        try {
            val initialState = awaitUiState(viewModel) { it.activePatientId == firstId }
            assertTrue(initialState.hasMultiplePatients)

            viewModel.selectPatient(secondId)

            val updatedState = awaitUiState(viewModel) { it.activePatientId == secondId }
            assertEquals(secondId, updatedState.activePatientId)
        } finally {
            collectorJob.cancel()
        }
    }

    @Test
    fun viewModel_withOnlyDefaultPatient_hasMultiplePatientsIsFalse() = runBlocking {
        val defaultId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val viewModel = PatientSwitcherViewModel(patientRepository, activePatientRepository)

        val collectorJob = launch { viewModel.uiState.collect {} }
        try {
            val state = awaitUiState(viewModel) { it.patients.size == 1 && it.activePatientId == defaultId }
            assertEquals(1, state.patients.size)
            assertFalse(state.hasMultiplePatients)
            assertNull(state.lastAddResult)
        } finally {
            collectorJob.cancel()
        }
    }

    @Test
    fun viewModel_onDuplicate_keepsActivePatientUnchangedAndExposesDuplicateResult() = runBlocking {
        val defaultId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        patientDao.insertPatient(
            PatientEntity(name = "দাদি", relation = "দাদি", createdAt = 2000L)
        )
        val viewModel = PatientSwitcherViewModel(patientRepository, activePatientRepository)

        val collectorJob = launch { viewModel.uiState.collect {} }
        try {
            awaitUiState(viewModel) { it.activePatientId == defaultId && it.patients.size == 2 }

            viewModel.addPatient(" দাদি ", "নানি")

            val dupState = awaitUiState(viewModel) { it.lastAddResult == AddPatientResult.Duplicate }
            assertEquals(defaultId, dupState.activePatientId)
            assertEquals(AddPatientResult.Duplicate, dupState.lastAddResult)

            viewModel.consumeAddResult()
            val consumedState = awaitUiState(viewModel) { it.lastAddResult == null }
            assertNull(consumedState.lastAddResult)
            assertEquals(defaultId, consumedState.activePatientId)
        } finally {
            collectorJob.cancel()
        }
    }

    @Test
    fun updatePatient_success_trimsNameAndRelation() = runBlocking {
        val id = patientDao.insertPatient(
            PatientEntity(name = "রহিমা", relation = "মা", createdAt = 1500L)
        )

        val result = patientRepository.updatePatient(
            id = id,
            name = "  রহিমা বেগম  ",
            relation = " দাদি "
        )

        assertEquals(AddPatientResult.Success(id), result)
        val updated = patientDao.getPatientById(id).first()!!
        assertEquals("রহিমা বেগম", updated.name)
        assertEquals("দাদি", updated.relation)
    }

    @Test
    fun updatePatient_sameNameChangedRelationOnly_returnsSuccess() = runBlocking {
        val id = patientDao.insertPatient(
            PatientEntity(name = "করিম উদ্দিন", relation = "বাবা", createdAt = 1500L)
        )

        val result = patientRepository.updatePatient(
            id = id,
            name = "করিম উদ্দিন",
            relation = "সন্তান"
        )

        assertEquals(AddPatientResult.Success(id), result)
        val updated = patientDao.getPatientById(id).first()!!
        assertEquals("করিম উদ্দিন", updated.name)
        assertEquals("সন্তান", updated.relation)
    }

    @Test
    fun updatePatient_otherPatientNameCaseInsensitive_returnsDuplicate() = runBlocking {
        val firstId = patientDao.insertPatient(
            PatientEntity(name = "Rina", relation = "মা", createdAt = 1000L)
        )
        val secondId = patientDao.insertPatient(
            PatientEntity(name = "করিম", relation = "বাবা", createdAt = 2000L)
        )

        val result = patientRepository.updatePatient(
            id = secondId,
            name = "  rina ",
            relation = "বোন"
        )

        assertEquals(AddPatientResult.Duplicate, result)
        val second = patientDao.getPatientById(secondId).first()!!
        assertEquals("করিম", second.name)
        assertEquals("বাবা", second.relation)
        assertEquals("Rina", patientDao.getPatientById(firstId).first()!!.name)
    }

    @Test
    fun updatePatient_blankOrOver30Chars_returnsBlankOrTooLong() = runBlocking {
        val id = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )

        val blankResult = patientRepository.updatePatient(id, "   \t ", "মা")
        val tooLongResult = patientRepository.updatePatient(id, "x".repeat(31), "মা")

        assertEquals(AddPatientResult.Blank, blankResult)
        assertEquals(AddPatientResult.TooLong, tooLongResult)
        val unchanged = patientDao.getPatientById(id).first()!!
        assertEquals("নিজে", unchanged.name)
        assertEquals("নিজে", unchanged.relation)
    }

    @Test
    fun updatePatient_nonExistentId_returnsNotFound() = runBlocking {
        patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )

        val result = patientRepository.updatePatient(
            id = 99999L,
            name = "নতুন নাম",
            relation = "বাবা"
        )

        assertEquals(AddPatientResult.NotFound, result)
    }

    @Test
    fun updatePatient_preservesCreatedAtAndPhotoPath() = runBlocking {
        val originalCreatedAt = 123456789L
        val originalPhotoPath = "patient_photo.jpg"
        val id = patientDao.insertPatient(
            PatientEntity(
                name = "আনোয়ার",
                relation = "দাদা",
                photoPath = originalPhotoPath,
                createdAt = originalCreatedAt
            )
        )

        val result = patientRepository.updatePatient(
            id = id,
            name = "আনোয়ার হোসেন",
            relation = "নানা"
        )

        assertEquals(AddPatientResult.Success(id), result)
        val updated = patientDao.getPatientById(id).first()!!
        assertEquals(originalCreatedAt, updated.createdAt)
        assertEquals(originalPhotoPath, updated.photoPath)
        assertEquals("আনোয়ার হোসেন", updated.name)
        assertEquals("নানা", updated.relation)
    }

    @Test
    fun viewModel_updatePatient_updatesPatientsListWithoutChangingActivePatientId() = runBlocking {
        val firstId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val secondId = patientDao.insertPatient(
            PatientEntity(name = "করিম", relation = "বাবা", createdAt = 2000L)
        )
        val viewModel = PatientSwitcherViewModel(patientRepository, activePatientRepository)

        val collectorJob = launch { viewModel.uiState.collect {} }
        try {
            awaitUiState(viewModel) { it.activePatientId == firstId && it.patients.size == 2 }

            viewModel.updatePatient(secondId, "করিম উদ্দিন", "দাদা")

            val updatedState = awaitUiState(viewModel) { state ->
                state.lastUpdateResult == AddPatientResult.Success(secondId) &&
                    state.patients.any { it.id == secondId && it.name == "করিম উদ্দিন" }
            }
            assertEquals(firstId, updatedState.activePatientId)
            val updatedSecond = updatedState.patients.first { it.id == secondId }
            assertEquals("করিম উদ্দিন", updatedSecond.name)
            assertEquals("দাদা", updatedSecond.relation)

            viewModel.consumeUpdateResult()
            val consumed = awaitUiState(viewModel) { it.lastUpdateResult == null }
            assertNull(consumed.lastUpdateResult)
            assertEquals(firstId, consumed.activePatientId)
        } finally {
            collectorJob.cancel()
        }
    }
}
