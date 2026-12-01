package com.mediciplanner.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.dao.FollowUpDao
import com.mediciplanner.app.data.local.dao.PatientDao
import com.mediciplanner.app.data.local.entity.FollowUpType
import com.mediciplanner.app.data.local.entity.PatientEntity
import com.mediciplanner.app.data.repository.ActivePatientRepository
import com.mediciplanner.app.data.repository.FollowUpRepository
import com.mediciplanner.app.ui.screens.followup.FollowUpDraftField
import com.mediciplanner.app.ui.screens.followup.FollowUpViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FollowUpPatientScopeTest {

    private lateinit var context: Context
    private lateinit var database: MediciDatabase
    private lateinit var followUpDao: FollowUpDao
    private lateinit var patientDao: PatientDao
    private lateinit var followUpRepository: FollowUpRepository
    private lateinit var activePatientRepository: ActivePatientRepository

    @Before
    fun setUp() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        followUpDao = database.followUpDao()
        patientDao = database.patientDao()
        followUpRepository = FollowUpRepository(followUpDao)
        activePatientRepository = ActivePatientRepository(context, patientDao)
        activePatientRepository.clearStoredActivePatient()
    }

    @After
    fun tearDown() = runBlocking {
        activePatientRepository.clearStoredActivePatient()
        Dispatchers.resetMain()
        database.close()
    }

    private fun populateDraft(
        viewModel: FollowUpViewModel,
        title: String,
        date: String = "2026-12-10"
    ) {
        viewModel.updateDraft(FollowUpDraftField.TYPE, FollowUpType.DOCTOR_VISIT)
        viewModel.updateDraft(FollowUpDraftField.TITLE, title)
        viewModel.updateDraft(FollowUpDraftField.DATE, date)
        viewModel.updateDraft(FollowUpDraftField.LOCATION, "ঢাকা")
    }

    @Test
    fun newFollowUp_withDefaultPatientActive_assignsDefaultPatientId() = runBlocking {
        val defaultPatientId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val viewModel = FollowUpViewModel(
            followUpRepository = followUpRepository,
            activePatientRepository = activePatientRepository
        )

        populateDraft(viewModel, title = "ডা. হাসান ভিজিট")
        var saved = false
        viewModel.saveFollowUp(onSaved = { saved = true })

        withTimeout(2000) {
            while (!saved) delay(10)
        }

        val all = followUpRepository.allFollowUps.first()
        assertEquals(1, all.size)
        assertEquals(defaultPatientId, all.first().patientId)
    }

    @Test
    fun newFollowUp_withSecondPatientActive_assignsSecondPatientId() = runBlocking {
        patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val secondPatientId = patientDao.insertPatient(
            PatientEntity(name = "রহিমা বেগম", relation = "দাদি", createdAt = 2000L)
        )
        assertTrue(activePatientRepository.setActivePatient(secondPatientId))

        val viewModel = FollowUpViewModel(
            followUpRepository = followUpRepository,
            activePatientRepository = activePatientRepository
        )

        populateDraft(viewModel, title = "কার্ডিওলজি ফলোআপ")
        var saved = false
        viewModel.saveFollowUp(onSaved = { saved = true })

        withTimeout(2000) {
            while (!saved) delay(10)
        }

        val all = followUpRepository.allFollowUps.first()
        assertEquals(1, all.size)
        assertEquals(secondPatientId, all.first().patientId)
    }

    @Test
    fun editSecondPatientsFollowUp_whileFirstPatientActive_preservesSecondPatientId() = runBlocking {
        val firstPatientId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val secondPatientId = patientDao.insertPatient(
            PatientEntity(name = "রহিমা বেগম", relation = "দাদি", createdAt = 2000L)
        )

        assertTrue(activePatientRepository.setActivePatient(secondPatientId))
        val viewModel = FollowUpViewModel(
            followUpRepository = followUpRepository,
            activePatientRepository = activePatientRepository
        )

        populateDraft(viewModel, title = "রক্ত পরীক্ষা")
        var saved = false
        viewModel.saveFollowUp(onSaved = { saved = true })
        withTimeout(2000) {
            while (!saved) delay(10)
        }

        val created = followUpRepository.allFollowUps.first().single()
        assertEquals(secondPatientId, created.patientId)

        // Switch active patient back to first patient, then edit second patient's follow-up
        assertTrue(activePatientRepository.setActivePatient(firstPatientId))
        viewModel.loadFollowUpForEdit(created)
        viewModel.updateDraft(FollowUpDraftField.TITLE, "রক্ত পরীক্ষা (আপডেট)")

        var editSaved = false
        viewModel.saveFollowUp(onSaved = { editSaved = true })
        withTimeout(2000) {
            while (!editSaved) delay(10)
        }

        val updated = followUpDao.getFollowUpById(created.id)
        assertNotNull(updated)
        assertEquals("রক্ত পরীক্ষা (আপডেট)", updated?.title)
        assertEquals(secondPatientId, updated?.patientId)
    }

    @Test
    fun uiStateFollowUps_filtersByActivePatientAndUpdatesOnSwitch() = runBlocking {
        val firstPatientId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val secondPatientId = patientDao.insertPatient(
            PatientEntity(name = "রহিমা বেগম", relation = "দাদি", createdAt = 2000L)
        )

        val viewModel = FollowUpViewModel(
            followUpRepository = followUpRepository,
            activePatientRepository = activePatientRepository
        )

        // Add follow-up for first patient
        assertTrue(activePatientRepository.setActivePatient(firstPatientId))
        populateDraft(viewModel, title = "প্রথম জনের ভিজিট", date = "2026-12-10")
        var saved1 = false
        viewModel.saveFollowUp(onSaved = { saved1 = true })
        withTimeout(2000) { while (!saved1) delay(10) }

        // Add follow-up for second patient
        assertTrue(activePatientRepository.setActivePatient(secondPatientId))
        populateDraft(viewModel, title = "দ্বিতীয় জনের টেস্ট", date = "2026-12-11")
        var saved2 = false
        viewModel.saveFollowUp(onSaved = { saved2 = true })
        withTimeout(2000) { while (!saved2) delay(10) }

        // Start with first patient active
        assertTrue(activePatientRepository.setActivePatient(firstPatientId))

        val emissions = mutableListOf<List<String>>()
        val collectorJob = launch {
            viewModel.uiState
                .map { state -> state.followUps.map { it.title } }
                .distinctUntilChanged()
                .collect { titles -> emissions.add(titles) }
        }

        withTimeout(2000) {
            while (emissions.lastOrNull() != listOf("প্রথম জনের ভিজিট")) {
                delay(10)
            }
        }
        assertEquals(listOf("প্রথম জনের ভিজিট"), emissions.last())

        // Switch active patient to second patient
        assertTrue(activePatientRepository.setActivePatient(secondPatientId))

        withTimeout(2000) {
            while (emissions.lastOrNull() != listOf("দ্বিতীয় জনের টেস্ট")) {
                delay(10)
            }
        }
        assertEquals(listOf("দ্বিতীয় জনের টেস্ট"), emissions.last())

        collectorJob.cancel()
    }

    @Test
    fun withoutActivePatientRepository_setsNullPatientIdAndShowsAllFollowUps() = runBlocking {
        val firstPatientId = patientDao.insertPatient(
            PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L)
        )
        val secondPatientId = patientDao.insertPatient(
            PatientEntity(name = "রহিমা বেগম", relation = "দাদি", createdAt = 2000L)
        )

        // Seed follow-ups belonging to different patients
        followUpDao.insertFollowUp(
            com.mediciplanner.app.data.local.entity.FollowUpEntity(
                id = "fu-p1",
                title = "রোগী ১ ভিজিট",
                type = FollowUpType.DOCTOR_VISIT,
                date = "2026-12-10",
                patientId = firstPatientId
            )
        )
        followUpDao.insertFollowUp(
            com.mediciplanner.app.data.local.entity.FollowUpEntity(
                id = "fu-p2",
                title = "রোগী ২ ভিজিট",
                type = FollowUpType.TEST,
                date = "2026-12-11",
                patientId = secondPatientId
            )
        )

        val viewModel = FollowUpViewModel(followUpRepository = followUpRepository)

        populateDraft(viewModel, title = "রেপো ছাড়া ফলোআপ", date = "2026-12-12")
        var saved = false
        viewModel.saveFollowUp(onSaved = { saved = true })
        withTimeout(2000) { while (!saved) delay(10) }

        val created = followUpRepository.allFollowUps.first().first { it.title == "রেপো ছাড়া ফলোআপ" }
        assertNull(created.patientId)

        val state = viewModel.uiState.first { it.followUps.size == 3 }
        assertEquals(3, state.followUps.size)
        assertTrue(state.followUps.any { it.id == "fu-p1" })
        assertTrue(state.followUps.any { it.id == "fu-p2" })
        assertTrue(state.followUps.any { it.id == created.id })
    }
}
