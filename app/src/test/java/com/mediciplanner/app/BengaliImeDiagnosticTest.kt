package com.mediciplanner.app

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.theme.AppThemeMode
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.preferences.ThemePreferences
import com.mediciplanner.app.data.repository.FollowUpRepository
import com.mediciplanner.app.notification.ReminderScheduler
import com.mediciplanner.app.core.util.ParsedMedicine
import com.mediciplanner.app.ui.screens.followup.FollowUpAddEditSheet
import com.mediciplanner.app.ui.screens.followup.FollowUpViewModel
import com.mediciplanner.app.ui.screens.onboarding.PersonalizationScreen
import com.mediciplanner.app.ui.screens.onboarding.PersonalizationViewModel
import com.mediciplanner.app.ui.screens.prescription.DraftMedicine
import com.mediciplanner.app.ui.screens.prescription.OcrReviewScreen
import com.mediciplanner.app.ui.screens.prescription.components.MedicineFormCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class BengaliImeDiagnosticTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var context: Context
    private lateinit var database: MediciDatabase
    private lateinit var themePreferences: ThemePreferences

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        themePreferences = ThemePreferences(context)
    }

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    private fun findComposeHostView(root: View): View? {
        if (root.javaClass.name.contains("AndroidComposeView")) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                val found = findComposeHostView(root.getChildAt(i))
                if (found != null) return found
            }
        }
        return null
    }

    private fun obtainActiveInputConnection(): Pair<EditorInfo, InputConnection> {
        composeTestRule.waitForIdle()
        val windowViews = if (android.os.Build.VERSION.SDK_INT >= 29) {
            android.view.inspector.WindowInspector.getGlobalWindowViews()
        } else {
            listOf(composeTestRule.activity.window.decorView)
        }
        var focused: View? = null
        for (root in windowViews.asReversed()) {
            val f = root.findFocus()
            if (f != null) {
                focused = f
                break
            }
        }
        val targetView = focused
            ?: windowViews.asReversed().firstNotNullOfOrNull { findComposeHostView(it) }
            ?: composeTestRule.activity.window.decorView
        val editorInfo = EditorInfo()
        val ic = composeTestRule.runOnUiThread {
            targetView.onCreateInputConnection(editorInfo)
        }
        assertNotNull("InputConnection should be created when TextField is focused", ic)
        return editorInfo to ic!!
    }

    /**
     * Simulates Gboard / Samsung Bengali IME typing:
     * 1) Simple characters: "কখগ"
     * 2) Conjuncts & Matras (composing batches across recompositions):
     *    "ক্ত" (ক -> ক্ -> ক্ত), "স্ব" (স -> স্ -> স্ব), "কি" (ক -> কি), "ং"
     * 3) Mid-string cursor positioning + setComposingRegion + vowel matra edit
     * 4) Rapid multi-step composing batch (without waitForIdle between keystrokes)
     */
    private fun simulateGboardBengaliSequence(
        fieldLabel: String,
        getCurrentText: () -> String
    ) {
        val (editorInfo, ic) = obtainActiveInputConnection()

        // Part A: Simple Bengali letters (ক, খ, গ)
        composeTestRule.runOnUiThread {
            ic.beginBatchEdit()
            ic.setComposingText("ক", 1)
            ic.endBatchEdit()
        }
        composeTestRule.waitForIdle()
        composeTestRule.runOnUiThread {
            ic.beginBatchEdit()
            ic.commitText("ক", 1)
            ic.setComposingText("খ", 1)
            ic.endBatchEdit()
        }
        composeTestRule.waitForIdle()
        composeTestRule.runOnUiThread {
            ic.beginBatchEdit()
            ic.commitText("খ", 1)
            ic.setComposingText("গ", 1)
            ic.endBatchEdit()
        }
        composeTestRule.waitForIdle()
        composeTestRule.runOnUiThread {
            ic.finishComposingText()
        }
        composeTestRule.waitForIdle()
        val afterSimple = getCurrentText()
        val extractedSimple = composeTestRule.runOnUiThread {
            ic.getExtractedText(ExtractedTextRequest(), 0)
        }
        println("IME_DIAG [$fieldLabel] simple='কখগ' actual='$afterSimple' cursor=${extractedSimple?.selectionStart}..${extractedSimple?.selectionEnd} inputType=${editorInfo.inputType}")
        assertEquals("[$fieldLabel] Simple Bengali letters failed", "কখগ", afterSimple)

        // Part B: Conjuncts and Matras (রক্ত স্বর সংকি)
        val steps = listOf(
            { c: InputConnection -> c.commitText(" ", 1) },
            { c: InputConnection -> c.setComposingText("র", 1) },
            { c: InputConnection -> c.commitText("র", 1); c.setComposingText("ক", 1) },
            { c: InputConnection -> c.setComposingText("ক্", 1) },
            { c: InputConnection -> c.setComposingText("ক্ত", 1) },
            { c: InputConnection -> c.commitText("ক্ত", 1) },
            { c: InputConnection -> c.commitText(" ", 1) },
            { c: InputConnection -> c.setComposingText("স", 1) },
            { c: InputConnection -> c.setComposingText("স্", 1) },
            { c: InputConnection -> c.setComposingText("স্ব", 1) },
            { c: InputConnection -> c.commitText("স্ব", 1); c.setComposingText("র", 1) },
            { c: InputConnection -> c.commitText("র", 1) },
            { c: InputConnection -> c.commitText(" ", 1) },
            { c: InputConnection -> c.setComposingText("স", 1) },
            { c: InputConnection -> c.setComposingText("সং", 1) },
            { c: InputConnection -> c.commitText("সং", 1) },
            { c: InputConnection -> c.setComposingText("ক", 1) },
            { c: InputConnection -> c.setComposingText("কি", 1) },
            { c: InputConnection -> c.finishComposingText() }
        )

        steps.forEach { step ->
            composeTestRule.runOnUiThread {
                ic.beginBatchEdit()
                step(ic)
                ic.endBatchEdit()
            }
            composeTestRule.waitForIdle()
        }

        val expectedFinal = "কখগ রক্ত স্বর সংকি"
        val actualFinal = getCurrentText()
        val extractedFinal = composeTestRule.runOnUiThread {
            ic.getExtractedText(ExtractedTextRequest(), 0)
        }
        println("IME_DIAG [$fieldLabel] complex expected='$expectedFinal' actual='$actualFinal' cursor=${extractedFinal?.selectionStart}..${extractedFinal?.selectionEnd}")
        assertEquals("[$fieldLabel] Conjunct/Matra sequence failed", expectedFinal, actualFinal)
        assertEquals(
            "[$fieldLabel] Cursor position drifted after Bengali composing",
            expectedFinal.length,
            extractedFinal?.selectionEnd
        )

        // Part C: Mid-string cursor & setComposingRegion + vowel matra edit
        val targetCursor = actualFinal.indexOf("সংকি")
        composeTestRule.runOnUiThread {
            ic.setSelection(targetCursor, targetCursor)
            ic.beginBatchEdit()
            ic.setComposingText("ন", 1)
            ic.endBatchEdit()
        }
        composeTestRule.waitForIdle()
        composeTestRule.runOnUiThread {
            ic.beginBatchEdit()
            ic.setComposingText("না", 1)
            ic.endBatchEdit()
        }
        composeTestRule.waitForIdle()
        composeTestRule.runOnUiThread {
            ic.finishComposingText()
        }
        composeTestRule.waitForIdle()
        val afterMidInsert = getCurrentText()
        val extractedMid = composeTestRule.runOnUiThread {
            ic.getExtractedText(ExtractedTextRequest(), 0)
        }
        println("IME_DIAG [$fieldLabel] midInsert actual='$afterMidInsert' cursor=${extractedMid?.selectionStart}..${extractedMid?.selectionEnd}")
        assertEquals("কখগ রক্ত স্বর নাসংকি", afterMidInsert)
        assertEquals(targetCursor + 2, extractedMid?.selectionEnd)

        // Part D: Rapid Gboard phonetic composing with setComposingRegion before recomposition settles
        val endPos = afterMidInsert.length
        composeTestRule.runOnUiThread {
            ic.setSelection(endPos, endPos)
            ic.beginBatchEdit()
            ic.commitText(" ", 1)
            ic.setComposingText("প", 1)
            ic.endBatchEdit()
            ic.beginBatchEdit()
            ic.setComposingText("প্", 1)
            ic.endBatchEdit()
            ic.beginBatchEdit()
            ic.setComposingText("প্র", 1)
            ic.endBatchEdit()
            ic.beginBatchEdit()
            ic.finishComposingText()
            ic.endBatchEdit()
        }
        composeTestRule.waitForIdle()
        val afterRapid = getCurrentText()
        println("IME_DIAG [$fieldLabel] rapidConjunct actual='$afterRapid'")
        assertEquals("কখগ রক্ত স্বর নাসংকি প্র", afterRapid)

        // Part E: Real Gboard phonetic composing with setComposingRegion & un-flushed recompositions
        // Simulates user typing "স্বাস্থ্য" fast while recomposition lags by 1 keystroke
        val baseLen = afterRapid.length
        composeTestRule.mainClock.autoAdvance = false
        try {
            composeTestRule.runOnUiThread {
                ic.beginBatchEdit()
                ic.setSelection(baseLen, baseLen)
                ic.commitText(" ", 1)
                ic.setComposingText("স", 1)
                ic.endBatchEdit()
            }
            // Keystroke 2 arrives BEFORE recomposition completes
            composeTestRule.runOnUiThread {
                ic.beginBatchEdit()
                ic.setComposingText("স্", 1)
                ic.endBatchEdit()
            }
            // One frame passes while keystroke 3 ("স্ব") arrives
            composeTestRule.mainClock.advanceTimeByFrame()
            composeTestRule.runOnUiThread {
                ic.beginBatchEdit()
                ic.setComposingText("স্বা", 1)
                ic.endBatchEdit()
            }
            composeTestRule.mainClock.advanceTimeByFrame()
            composeTestRule.runOnUiThread {
                ic.beginBatchEdit()
                ic.setComposingText("স্বাস্", 1)
                ic.endBatchEdit()
            }
            composeTestRule.runOnUiThread {
                ic.beginBatchEdit()
                ic.setComposingText("স্বাস্থ্য", 1)
                ic.finishComposingText()
                ic.endBatchEdit()
            }
        } finally {
            composeTestRule.mainClock.autoAdvance = true
        }
        composeTestRule.waitForIdle()
        val afterAsync = getCurrentText()
        val extractedAsync = composeTestRule.runOnUiThread {
            ic.getExtractedText(ExtractedTextRequest(), 0)
        }
        println("IME_DIAG [$fieldLabel] asyncRace actual='$afterAsync' cursor=${extractedAsync?.selectionStart}..${extractedAsync?.selectionEnd}")
        assertEquals("[$fieldLabel] Async IME composing race failed", "কখগ রক্ত স্বর নাসংকি প্র স্বাস্থ্য", afterAsync)
    }

    @Test
    fun diagnostic_personalizationNameField_bengaliIme() {
        val vm = PersonalizationViewModel(themePreferences, AppThemeMode.NEUTRAL)
        composeTestRule.setContent {
            MediciTheme {
                PersonalizationScreen(
                    currentTheme = AppThemeMode.NEUTRAL,
                    onThemeSelected = {},
                    onSaveAndContinue = { _, _, _ -> },
                    onSkip = {},
                    viewModel = vm
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("personalization_name_input").performScrollTo().performClick()
        simulateGboardBengaliSequence("Personalization: আপনার নাম") {
            vm.uiState.value.userName
        }
    }

    @Test
    fun diagnostic_prescriptionMedicineNameField_bengaliIme() {
        val draftFlow = MutableStateFlow(DraftMedicine())
        composeTestRule.setContent {
            val med by draftFlow.collectAsStateWithLifecycle()
            MediciTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineFormCard(
                        index = 0,
                        medicine = med,
                        isExpanded = true,
                        onToggleExpand = {},
                        onDelete = {},
                        onNameChanged = { newName ->
                            draftFlow.update { it.copy(name = newName) }
                        },
                        onNoteChanged = { newNote ->
                            draftFlow.update { it.copy(note = newNote) }
                        }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_name_input").performScrollTo().performClick()
        simulateGboardBengaliSequence("Prescription: ওষুধের নাম") {
            draftFlow.value.name
        }
    }

    @Test
    fun diagnostic_prescriptionNoteField_bengaliIme() {
        val draftFlow = MutableStateFlow(DraftMedicine())
        composeTestRule.setContent {
            val med by draftFlow.collectAsStateWithLifecycle()
            MediciTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineFormCard(
                        index = 0,
                        medicine = med,
                        isExpanded = true,
                        onToggleExpand = {},
                        onDelete = {},
                        onNameChanged = { newName ->
                            draftFlow.update { it.copy(name = newName) }
                        },
                        onNoteChanged = { newNote ->
                            draftFlow.update { it.copy(note = newNote) }
                        }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_additional_info_header").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_note_input").performScrollTo().performClick()
        simulateGboardBengaliSequence("Prescription: নোট") {
            draftFlow.value.note
        }
    }

    @Test
    fun diagnostic_ocrReviewMedicineNameField_bengaliIme() {
        val medsFlow = MutableStateFlow(
            listOf(ParsedMedicine(name = "", dose = "১+০+১", rawText = ""))
        )
        composeTestRule.setContent {
            val meds by medsFlow.collectAsStateWithLifecycle()
            MediciTheme {
                OcrReviewScreen(
                    imageUri = null,
                    medicines = meds,
                    onUpdateMedicine = { idx, name, dose, rule ->
                        medsFlow.update { list ->
                            list.toMutableList().apply {
                                this[idx] = this[idx].copy(name = name, dose = dose, foodRule = rule)
                            }
                        }
                    },
                    onDeleteMedicine = {},
                    onAddNewMedicine = {},
                    onAddAll = {},
                    onCancel = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ocr_review_name_input_0").performScrollTo().performClick()
        simulateGboardBengaliSequence("OCR Review: ওষুধের নাম") {
            medsFlow.value.first().name
        }
    }

    @Test
    fun diagnostic_followUpDoctorNameField_bengaliIme() {
        val followUpVm = FollowUpViewModel(
            FollowUpRepository(database.followUpDao()),
            ReminderScheduler(context),
            themePreferences = themePreferences
        )
        var showSheet by mutableStateOf(true)
        composeTestRule.setContent {
            MediciTheme {
                if (showSheet) {
                    FollowUpAddEditSheet(
                        viewModel = followUpVm,
                        onDismiss = { showSheet = false },
                        onDelete = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(300)
        composeTestRule.onNodeWithTag("doctor_name_input").performScrollTo().performClick()
        simulateGboardBengaliSequence("FollowUp: ডাক্তারের নাম") {
            followUpVm.draftFollowUp.value.title
        }
    }
}
