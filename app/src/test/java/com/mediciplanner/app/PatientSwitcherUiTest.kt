package com.mediciplanner.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.PatientEntity
import com.mediciplanner.app.ui.screens.home.HomeScreen
import com.mediciplanner.app.ui.screens.prescription.PrescriptionListScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class PatientSwitcherUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var app: MediciApplication

    @Before
    fun setUp() {
        runBlocking {
            Dispatchers.setMain(UnconfinedTestDispatcher())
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

    @Test
    fun homeScreen_doesNotShowStandaloneChipAndShowsDefaultPatientInAvatarSheet() {
        val defaultPatient = ensureSingleDefaultPatient()

        composeTestRule.setContent {
            MediciTheme {
                HomeScreen(onNavigateToThemePicker = {})
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("active_patient_badge")
        }
        composeTestRule.onNodeWithTag("active_patient_chip").assertDoesNotExist()
        composeTestRule.onNodeWithTag("user_avatar_button").assertIsDisplayed().performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("patient_row_${defaultPatient.id}")
        }
        composeTestRule.onNodeWithTag("patient_row_${defaultPatient.id}")
            .assertIsDisplayed()
            .assertTextContains("নিজে", substring = true)
    }

    @Test
    fun tappingAvatarButton_opensSheetAndDisplaysPatientRow() {
        val defaultPatient = ensureSingleDefaultPatient()

        composeTestRule.setContent {
            MediciTheme {
                HomeScreen(onNavigateToThemePicker = {})
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("active_patient_badge")
        }
        composeTestRule.onNodeWithTag("user_avatar_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("patient_switcher_sheet") &&
                composeTestRule.hasTag("patient_row_${defaultPatient.id}")
        }
        composeTestRule.onNodeWithTag("patient_switcher_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("profile_dropdown_menu").assertIsDisplayed()
        composeTestRule.onNodeWithTag("patient_row_${defaultPatient.id}").assertIsDisplayed()
    }

    @Test
    fun addingPatientViaDialog_updatesActivePatientBadgeAndSheet() {
        ensureSingleDefaultPatient()

        composeTestRule.setContent {
            MediciTheme {
                HomeScreen(onNavigateToThemePicker = {})
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("active_patient_badge")
        }
        composeTestRule.onNodeWithTag("user_avatar_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("add_patient_button")
        }
        composeTestRule.onNodeWithTag("add_patient_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("add_patient_name_input")
        }
        composeTestRule.onNodeWithTag("add_patient_name_input").performTextInput("রহিমা বেগম")
        composeTestRule.onNodeWithTag("relation_chip_4").performClick()
        composeTestRule.onNodeWithTag("add_patient_save").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasTag("patient_switcher_sheet") &&
                composeTestRule.hasTag("active_patient_badge")
        }
        composeTestRule.onNodeWithTag("user_avatar_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("patient_switcher_sheet")
        }
        val activeId = runBlocking { app.activePatientRepository.activePatientId.first() }
        composeTestRule.onNodeWithTag("patient_row_$activeId")
            .assertIsDisplayed()
            .assertTextContains("রহিমা বেগম", substring = true)
    }

    @Test
    fun savingBlankNameInDialog_showsErrorAndDoesNotInsertPatient() {
        ensureSingleDefaultPatient()

        composeTestRule.setContent {
            MediciTheme {
                HomeScreen(onNavigateToThemePicker = {})
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("active_patient_badge")
        }
        composeTestRule.onNodeWithTag("user_avatar_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("add_patient_button")
        }
        composeTestRule.onNodeWithTag("add_patient_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("add_patient_save")
        }
        composeTestRule.onNodeWithTag("add_patient_save").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("add_patient_error_text")
        }
        composeTestRule.onNodeWithTag("add_patient_error_text")
            .assertIsDisplayed()
            .assertTextEquals(context.getString(R.string.patient_error_blank))

        val count = runBlocking { app.database.patientDao().getAllPatients().first().size }
        assertEquals(1, count)
    }

    @Test
    fun savingDuplicateNameInDialog_showsDuplicateError() {
        ensureSingleDefaultPatient()

        composeTestRule.setContent {
            MediciTheme {
                HomeScreen(onNavigateToThemePicker = {})
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("active_patient_badge")
        }
        composeTestRule.onNodeWithTag("user_avatar_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("add_patient_button")
        }
        composeTestRule.onNodeWithTag("add_patient_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("add_patient_name_input")
        }
        composeTestRule.onNodeWithTag("add_patient_name_input").performTextInput("নিজে")
        composeTestRule.onNodeWithTag("add_patient_save").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("add_patient_error_text")
        }
        composeTestRule.onNodeWithTag("add_patient_error_text")
            .assertIsDisplayed()
            .assertTextEquals(context.getString(R.string.patient_error_duplicate))
    }

    @Test
    fun tappingSecondPatientRow_switchesActivePatient() {
        ensureSingleDefaultPatient()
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
            composeTestRule.hasTag("active_patient_badge")
        }
        composeTestRule.onNodeWithTag("user_avatar_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("patient_row_$secondId")
        }
        composeTestRule.onNodeWithTag("patient_row_$secondId").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasTag("patient_switcher_sheet") &&
                runBlocking { app.activePatientRepository.activePatientId.first() == secondId }
        }
        assertEquals(secondId, runBlocking { app.activePatientRepository.activePatientId.first() })
    }

    @Test
    fun activePatientLabel_hiddenWithSinglePatientAndShownWithMultiplePatientsOnPrescriptionList() {
        ensureSingleDefaultPatient()

        composeTestRule.setContent {
            MediciTheme {
                PrescriptionListScreen()
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("active_patient_label").assertDoesNotExist()

        runBlocking {
            val secondId = app.database.patientDao().insertPatient(
                PatientEntity(name = "রহিমা বেগম", relation = "দাদি", createdAt = 2000L)
            )
            app.activePatientRepository.setActivePatient(secondId)
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.tagHasText("active_patient_label", "রহিমা বেগম-এর জন্য")
        }
        composeTestRule.onNodeWithTag("active_patient_label")
            .assertIsDisplayed()
            .assertTextEquals("রহিমা বেগম-এর জন্য")
    }

    @Test
    fun tappingEditIcon_opensDialogPrefilledWithPatientNameAndRelation() {
        ensureSingleDefaultPatient()
        val targetPatient = runBlocking {
            val id = app.database.patientDao().insertPatient(
                PatientEntity(name = "করিম উদ্দিন", relation = "বাবা", createdAt = 2000L)
            )
            app.database.patientDao().getPatientById(id).first()!!
        }

        composeTestRule.setContent {
            MediciTheme {
                HomeScreen(onNavigateToThemePicker = {})
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("active_patient_badge")
        }
        composeTestRule.onNodeWithTag("user_avatar_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("patient_edit_${targetPatient.id}")
        }
        composeTestRule.onNodeWithTag("patient_edit_${targetPatient.id}").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("add_patient_name_input")
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("add_patient_name_input")
            .assertIsDisplayed()
            .assertTextContains("করিম উদ্দিন")
        composeTestRule.onNodeWithTag("relation_chip_2").assertIsSelected()
    }

    @Test
    fun editingActivePatientName_updatesSheetRow() {
        val activePatient = ensureSingleDefaultPatient()

        composeTestRule.setContent {
            MediciTheme {
                HomeScreen(onNavigateToThemePicker = {})
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("active_patient_badge")
        }
        composeTestRule.onNodeWithTag("user_avatar_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("patient_edit_${activePatient.id}")
        }
        composeTestRule.onNodeWithTag("patient_edit_${activePatient.id}").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("add_patient_name_input")
        }
        composeTestRule.onNodeWithTag("add_patient_name_input").performTextClearance()
        composeTestRule.onNodeWithTag("add_patient_name_input").performTextInput("রহিমা বেগম")
        composeTestRule.onNodeWithTag("add_patient_save").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.hasTag("add_patient_name_input") &&
                composeTestRule.tagHasText("patient_row_${activePatient.id}", "রহিমা বেগম")
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("patient_row_${activePatient.id}")
            .assertIsDisplayed()
            .assertTextContains("রহিমা বেগম", substring = true)
    }

    @Test
    fun editingPatientWithBlankName_showsErrorAndPreservesOriginalName() {
        val activePatient = ensureSingleDefaultPatient()

        composeTestRule.setContent {
            MediciTheme {
                HomeScreen(onNavigateToThemePicker = {})
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("active_patient_badge")
        }
        composeTestRule.onNodeWithTag("user_avatar_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("patient_edit_${activePatient.id}")
        }
        composeTestRule.onNodeWithTag("patient_edit_${activePatient.id}").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("add_patient_name_input")
        }
        composeTestRule.onNodeWithTag("add_patient_name_input").performTextClearance()
        composeTestRule.onNodeWithTag("add_patient_save").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.hasTag("add_patient_error_text")
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("add_patient_error_text")
            .assertIsDisplayed()
            .assertTextEquals(context.getString(R.string.patient_error_blank))

        val storedPatient = runBlocking { app.database.patientDao().getPatientById(activePatient.id).first()!! }
        assertEquals("নিজে", storedPatient.name)
    }
}
