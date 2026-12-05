package com.mediciplanner.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.PatientEntity
import com.mediciplanner.app.ui.screens.home.HomeScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class PatientArchiveUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var app: MediciApplication

    @Before
    fun setUp() {
        runBlocking {
            Dispatchers.setMain(UnconfinedTestDispatcher())
            ShadowToast.reset()
            context = ApplicationProvider.getApplicationContext()
            app = context.applicationContext as MediciApplication
            MediciDatabase.closeDatabase()
            context.getDatabasePath(MediciDatabase.DATABASE_NAME).delete()
            app.activePatientRepository.clearStoredActivePatient()
        }
    }

    @After
    fun tearDown() {
        runBlocking {
            app.activePatientRepository.clearStoredActivePatient()
            ShadowToast.reset()
            Dispatchers.resetMain()
        }
    }

    private fun ensureSingleDefaultPatient(): PatientEntity = runBlocking {
        val dao = app.database.patientDao()
        val existing = dao.getAllPatients().first()
        if (existing.isNotEmpty()) {
            existing.first()
        } else {
            val id = dao.insertPatient(PatientEntity(name = "নিজে", relation = "নিজে", createdAt = 1000L))
            dao.getPatientById(id).first()!!
        }
    }

    private fun ComposeContentTestRule.hasTag(tag: String): Boolean {
        return onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    }

    private fun ComposeContentTestRule.tagHasText(tag: String, substring: String): Boolean {
        return try {
            onNodeWithTag(tag).assertTextContains(substring, substring = true)
            true
        } catch (_: AssertionError) {
            false
        }
    }

    // (ক) delete আইকন ট্যাপ করলে নিশ্চিতকরণ dialog খোলে এবং নাম + বার্তা দেখায়
    @Test
    fun tappingDeleteIcon_opensConfirmationDialogWithPatientNameAndMessage() {
        val defaultPatient = ensureSingleDefaultPatient()
        val secondId = runBlocking {
            app.database.patientDao().insertPatient(
                PatientEntity(name = "রহিমা বেগম", relation = "দাদি", createdAt = 2000L)
            )
        }

        composeTestRule.setContent {
            MediciTheme {
                HomeScreen(onNavigateToThemePicker = {})
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.tagHasText("active_patient_chip", defaultPatient.name)
        }
        composeTestRule.onNodeWithTag("active_patient_chip").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("patient_delete_$secondId")
        }
        composeTestRule.onNodeWithTag("patient_delete_$secondId").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("patient_delete_confirm") &&
                composeTestRule.hasTag("patient_delete_cancel")
        }
        composeTestRule.onNodeWithText(context.getString(R.string.patient_delete_title, "রহিমা বেগম"))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.patient_delete_message))
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("patient_delete_confirm").assertIsDisplayed()
        composeTestRule.onNodeWithTag("patient_delete_cancel").assertIsDisplayed()
    }

    // (খ) dialog-এ "বাতিল" চাপলে dialog বন্ধ হয়, patient থেকে যায়
    @Test
    fun cancellingDeleteDialog_closesDialogAndKeepsPatientInSheetAndDb() {
        val defaultPatient = ensureSingleDefaultPatient()
        val secondId = runBlocking {
            app.database.patientDao().insertPatient(
                PatientEntity(name = "রহিমা বেগম", relation = "দাদি", createdAt = 2000L)
            )
        }

        composeTestRule.setContent {
            MediciTheme {
                HomeScreen(onNavigateToThemePicker = {})
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.tagHasText("active_patient_chip", defaultPatient.name)
        }
        composeTestRule.onNodeWithTag("active_patient_chip").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("patient_delete_$secondId")
        }
        composeTestRule.onNodeWithTag("patient_delete_$secondId").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("patient_delete_cancel")
        }
        composeTestRule.onNodeWithTag("patient_delete_cancel").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasTag("patient_delete_confirm")
        }
        composeTestRule.onNodeWithTag("patient_row_$secondId").assertIsDisplayed()
        val activePatients = runBlocking { app.database.patientDao().getAllPatients().first() }
        assertEquals(2, activePatients.size)
    }

    // (গ) অ-সক্রিয় patient-এ "মুছুন" নিশ্চিত করলে sheet থেকে সরে যায়, sheet খোলা থাকে, ও Toast দেখায়
    @Test
    fun confirmingNonActivePatientDelete_removesRowFromSheetKeepsSheetOpenAndShowsToast() {
        val defaultPatient = ensureSingleDefaultPatient()
        val secondId = runBlocking {
            app.database.patientDao().insertPatient(
                PatientEntity(name = "রহিমা বেগম", relation = "দাদি", createdAt = 2000L)
            )
        }

        composeTestRule.setContent {
            MediciTheme {
                HomeScreen(onNavigateToThemePicker = {})
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.tagHasText("active_patient_chip", defaultPatient.name)
        }
        composeTestRule.onNodeWithTag("active_patient_chip").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("patient_delete_$secondId")
        }
        composeTestRule.onNodeWithTag("patient_delete_$secondId").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("patient_delete_confirm")
        }
        composeTestRule.onNodeWithTag("patient_delete_confirm").performClick()

        val expectedToast = context.getString(R.string.msg_patient_archived, "রহিমা বেগম")
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasTag("patient_delete_confirm") &&
                !composeTestRule.hasTag("patient_row_$secondId") &&
                ShadowToast.getTextOfLatestToast() == expectedToast
        }
        composeTestRule.onNodeWithTag("patient_switcher_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("patient_row_${defaultPatient.id}").assertIsDisplayed()
        assertEquals(expectedToast, ShadowToast.getTextOfLatestToast())
        val activePatients = runBlocking { app.database.patientDao().getAllPatients().first() }
        assertEquals(listOf(defaultPatient.id), activePatients.map { it.id })
    }

    // (ঘ) সক্রিয় patient মুছতে চাইলে (২ জন থাকলেও) মুছবে না এবং সক্রিয়-ত্রুটির Toast দেখাবে
    @Test
    fun confirmingActivePatientDeleteWithTwoPatients_showsActiveErrorToastAndKeepsPatient() {
        val defaultPatient = ensureSingleDefaultPatient()
        val secondId = runBlocking {
            app.database.patientDao().insertPatient(
                PatientEntity(name = "করিম উদ্দিন", relation = "বাবা", createdAt = 2000L)
            )
        }

        composeTestRule.setContent {
            MediciTheme {
                HomeScreen(onNavigateToThemePicker = {})
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.tagHasText("active_patient_chip", defaultPatient.name)
        }
        composeTestRule.onNodeWithTag("active_patient_chip").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("patient_delete_${defaultPatient.id}")
        }
        composeTestRule.onNodeWithTag("patient_delete_${defaultPatient.id}").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("patient_delete_confirm")
        }
        composeTestRule.onNodeWithTag("patient_delete_confirm").performClick()

        val expectedError = context.getString(R.string.error_cannot_delete_active_patient)
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasTag("patient_delete_confirm") &&
                ShadowToast.getTextOfLatestToast() == expectedError
        }
        composeTestRule.onNodeWithTag("patient_row_${defaultPatient.id}").assertIsDisplayed()
        composeTestRule.onNodeWithTag("patient_row_$secondId").assertIsDisplayed()
        val activePatients = runBlocking { app.database.patientDao().getAllPatients().first() }
        assertEquals(2, activePatients.size)
    }

    // (ঙ) শুধু একজন patient থাকলে (সক্রিয় ও একমাত্র) মুছতে চাইলে মুছবে না ও ত্রুটি Toast দেখাবে
    @Test
    fun confirmingDeleteWhenSinglePatientExists_showsErrorToastAndDoesNotDeletePatient() {
        val defaultPatient = ensureSingleDefaultPatient()

        composeTestRule.setContent {
            MediciTheme {
                HomeScreen(onNavigateToThemePicker = {})
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.tagHasText("active_patient_chip", defaultPatient.name)
        }
        composeTestRule.onNodeWithTag("active_patient_chip").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("patient_delete_${defaultPatient.id}")
        }
        composeTestRule.onNodeWithTag("patient_delete_${defaultPatient.id}").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("patient_delete_confirm")
        }
        composeTestRule.onNodeWithTag("patient_delete_confirm").performClick()

        val activeError = context.getString(R.string.error_cannot_delete_active_patient)
        val lastPatientError = context.getString(R.string.error_cannot_delete_last_patient)
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasTag("patient_delete_confirm") &&
                !ShadowToast.getTextOfLatestToast().isNullOrEmpty()
        }
        val shownToast = ShadowToast.getTextOfLatestToast()
        assertTrue(shownToast == activeError || shownToast == lastPatientError)
        composeTestRule.onNodeWithTag("patient_row_${defaultPatient.id}").assertIsDisplayed()
        val activePatients = runBlocking { app.database.patientDao().getAllPatients().first() }
        assertEquals(1, activePatients.size)
    }
}
