package com.mediciplanner.app

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.core.theme.NeutralThemeTokens
import com.mediciplanner.app.core.theme.accessibleSemanticAccent
import com.mediciplanner.app.core.theme.WarningAmber
import com.mediciplanner.app.core.util.DoseAmountHelper
import com.mediciplanner.app.core.util.formatTime
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.preferences.ThemePreferences
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.ui.screens.home.HomeViewModel
import com.mediciplanner.app.ui.screens.home.components.MedicineCard
import com.mediciplanner.app.ui.screens.home.components.MedicineDetailBottomSheet
import com.mediciplanner.app.ui.screens.home.toBengaliDigits
import com.mediciplanner.app.ui.screens.prescription.DraftMedicine
import com.mediciplanner.app.ui.screens.prescription.DraftPrescription
import com.mediciplanner.app.ui.screens.prescription.PrescriptionCarouselViewModel
import com.mediciplanner.app.ui.screens.prescription.computeTotalMedicineQuantity
import com.mediciplanner.app.ui.screens.prescription.getDoseSlotResId
import com.mediciplanner.app.ui.screens.prescription.getFoodRuleResId
import com.mediciplanner.app.ui.screens.prescription.components.Card4DurationNotes
import com.mediciplanner.app.ui.screens.prescription.components.MedicineFormCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class MedicineCardFixesTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: MediciDatabase
    private lateinit var prescriptionRepository: PrescriptionRepository
    private lateinit var reminderRepository: ReminderRepository
    private lateinit var themePreferences: ThemePreferences
    private lateinit var carouselViewModel: PrescriptionCarouselViewModel
    private val activeViewModels = mutableListOf<androidx.lifecycle.ViewModel>()

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prescriptionRepository = PrescriptionRepository(database.prescriptionDao())
        reminderRepository = ReminderRepository(database.reminderDao())
        themePreferences = ThemePreferences(context)
        carouselViewModel = PrescriptionCarouselViewModel(prescriptionRepository)
    }

    @After
    fun tearDown() = runBlocking {
        carouselViewModel.viewModelScope.cancel()
        activeViewModels.forEach { vm ->
            vm.viewModelScope.coroutineContext[Job]?.cancelAndJoin()
        }
        activeViewModels.clear()
        Dispatchers.resetMain()
        database.close()
    }

    // Fix 1: Medicine name wraps without ellipsis so full name is visible
    @Test
    fun medicineCard_longMedicineName_wrapsWithoutEllipsis() {
        val longName = "এমোক্সিসিলিন এবং ক্লাভুলানিক অ্যাসিড এক্সটেন্ডেড রিলিজ ট্যাবলেট"
        val medicine = MedicineEntity(
            id = "med-long-name",
            prescriptionId = "pres-long-name",
            name = longName,
            type = MedicineType.TABLET,
            strength = 625.0,
            strengthUnit = "mg",
            durationDays = 7,
            foodRule = FoodRule.AFTER,
            createdAt = "2026-12-08T08:00:00"
        )
        val schedule = DoseScheduleEntity(
            id = "sched-long-name",
            medicineId = medicine.id,
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = 1.0,
            doseUnit = "pcs",
            foodRule = FoodRule.AFTER
        )

        composeTestRule.setContent {
            MediciTheme {
                MedicineCard(
                    medicine = medicine,
                    schedule = schedule,
                    isTaken = false,
                    slotName = "MORNING",
                    isSlotActive = true
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()

        val nameNode = composeTestRule
            .onNodeWithTag("medicine_card_name_${medicine.id}", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals(longName)
            .fetchSemanticsNode()

        val textLayouts = mutableListOf<TextLayoutResult>()
        nameNode.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(textLayouts)
        assertTrue(textLayouts.isNotEmpty())
        val layout = textLayouts.first()
        assertFalse(
            "Medicine name must not truncate with ellipsis (lineCount=${layout.lineCount}, " +
                "didOverflowWidth=${layout.didOverflowWidth}, didOverflowHeight=${layout.didOverflowHeight}, " +
                "size=${layout.size}, constraints=${layout.layoutInput.constraints}, " +
                "maxLines=${layout.layoutInput.maxLines}, overflow=${layout.layoutInput.overflow})",
            layout.hasVisualOverflow
        )
        assertTrue("Long medicine name should wrap to multiple lines, was ${layout.lineCount}", layout.lineCount > 1)
    }

    // Fix 2: Dose amount starts empty, food rule is null, and dose unit auto-syncs from MedicineType
    @Test
    fun newSlot_startsWithBlankDoseAmountBlankDoseUnitAndNullFoodRule() {
        carouselViewModel.updateMedicineType(MedicineType.TABLET)
        carouselViewModel.toggleSlot(DoseSlot.MORNING)
        val carouselSlot = carouselViewModel.draftMedicine.value.schedules.single()
        assertEquals("", carouselSlot.doseAmount)
        assertEquals("টি", carouselSlot.doseUnit)
        assertNull(carouselSlot.foodRule)

        val idx = carouselViewModel.addEmptyDraftMedicine()
        carouselViewModel.updateMedicineTypeAt(idx, MedicineType.CAPSULE)
        carouselViewModel.toggleSlotAt(idx, DoseSlot.NIGHT)
        val listSlot = carouselViewModel.draftPrescription.value.medicines[idx].schedules.single()
        assertEquals("", listSlot.doseAmount)
        assertEquals("টি", listSlot.doseUnit)
        assertNull(listSlot.foodRule)

        composeTestRule.setContent {
            MediciTheme {
                val med = carouselViewModel.draftPrescription.value.medicines[idx]
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineFormCard(
                        index = 0,
                        medicine = med,
                        isExpanded = true,
                        onToggleExpand = {},
                        onDelete = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Food rule starts unselected in common ExposedDropdownMenuBox (no chips, no duplicated per-slot dropdown)
        FoodRule.entries.forEach { rule ->
            composeTestRule
                .onNodeWithTag("medicine_form_0_food_rule_night_${rule.name.lowercase()}")
                .assertDoesNotExist()
            composeTestRule
                .onNodeWithText(context.getString(getFoodRuleResId(rule)))
                .assertDoesNotExist()
        }
        composeTestRule
            .onNodeWithTag("medicine_form_0_common_food_rule_dropdown")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains(context.getString(R.string.field_food_rule_ingested))
        composeTestRule
            .onNodeWithTag("medicine_form_0_food_rule_dropdown_night")
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithTag("medicine_form_0_slots_override_all_button")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule
            .onNodeWithTag("medicine_form_0_slot_override_button_night")
            .assertDoesNotExist()
        composeTestRule
            .onNodeWithTag("medicine_form_0_slot_header_night")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule
            .onNodeWithTag("medicine_form_0_slot_override_button_night")
            .performScrollTo()
            .assertIsDisplayed()
        // Dose unit and dose amount do not pre-fill "pcs" or "1"
        composeTestRule.onNodeWithText("pcs").assertDoesNotExist()
    }

    // Fix 3: MedicineFormCard uses P0 duration label ("কত দিন সেবন করবেন?" / "কত দিন গ্রহণ করবেন?")
    // while Card4DurationNotes and MedicineDetailBottomSheet retain "কতদিন সেবন করতে হবে"
    @Test
    fun durationLabel_usesP0InMedicineFormCard_andRetainsLegacyInCard4AndDetailSheet() {
        assertEquals("কতদিন সেবন করতে হবে", context.getString(R.string.field_duration_days))
        assertEquals("কত দিন সেবন করবেন?", context.getString(R.string.field_duration_days_ingested))
        assertEquals("কত দিন গ্রহণ করবেন?", context.getString(R.string.field_duration_days_administered))
        assertEquals("যেমন: ৭", context.getString(R.string.field_duration_placeholder))
        assertEquals("যেমন: ৩০", context.getString(R.string.field_stock_placeholder))
        assertEquals("যেমন: ৬০", context.getString(R.string.field_stock_placeholder_syrup))
        assertEquals("যেমন: ৫০", context.getString(R.string.field_stock_placeholder_drops))
        assertEquals("যেমন: ২০০", context.getString(R.string.field_stock_placeholder_inhaler))
        assertEquals("যেমন: ১০০", context.getString(R.string.field_stock_placeholder_spray))
        assertEquals("যেমন: ২০", context.getString(R.string.field_stock_placeholder_ointment))
        assertEquals("যেমন: ১০", context.getString(R.string.field_stock_placeholder_injection))

        val typeState = mutableStateOf<MedicineType?>(MedicineType.TABLET)
        val sampleEntity = MedicineEntity(
            id = "med-duration-label",
            prescriptionId = "pres-duration-label",
            name = "নাপা",
            type = MedicineType.TABLET,
            durationDays = 7,
            foodRule = FoodRule.AFTER,
            createdAt = "2026-12-08T08:00:00"
        )

        composeTestRule.setContent {
            MediciTheme {
                val sampleDraft = DraftMedicine(
                    name = "নাপা",
                    type = typeState.value,
                    durationDays = ""
                )
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineFormCard(
                        index = 0,
                        medicine = sampleDraft,
                        isExpanded = true,
                        onToggleExpand = {},
                        onDelete = {}
                    )
                    Card4DurationNotes(
                        draftMedicine = sampleDraft,
                        draftPrescription = DraftPrescription(),
                        onDurationChanged = {},
                        onIncrementDuration = {},
                        onDecrementDuration = {},
                        onIntervalChanged = {},
                        onNoteChanged = {}
                    )
                    MedicineDetailBottomSheet(
                        medicine = sampleEntity,
                        schedules = emptyList(),
                        isTaken = false,
                        onDismiss = {},
                        onTakeNowClick = {},
                        isReadOnly = true
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("medicine_form_0_duration_label")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("কত দিন সেবন করবেন?")
        composeTestRule.onNodeWithTag("medicine_form_0_duration_input")
            .performScrollTo()
            .assertTextContains("যেমন: ৭")
        composeTestRule.onNodeWithTag("medicine_form_0_stock_input")
            .performScrollTo()
            .assertTextContains("যেমন: ৩০")

        composeTestRule.onAllNodes(
            androidx.compose.ui.test.hasText("কতদিন সেবন করতে হবে")
        ).fetchSemanticsNodes().let { nodes ->
            assertEquals(2, nodes.size)
        }
        composeTestRule.onNodeWithText("মেয়াদ (দিন)").assertDoesNotExist()

        // Switch to non-ingested type (INHALER) -> "কত দিন গ্রহণ করবেন?" + "যেমন: ২০০"
        typeState.value = MedicineType.INHALER
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_duration_label")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("কত দিন গ্রহণ করবেন?")
        composeTestRule.onNodeWithTag("medicine_form_0_stock_input")
            .performScrollTo()
            .assertTextContains("যেমন: ২০০")

        // Switch to null -> "কত দিন গ্রহণ করবেন?"
        typeState.value = null
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("medicine_form_0_duration_label")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("কত দিন গ্রহণ করবেন?")
    }

    // Fix 4: Stock < totalNeeded (duration * dose * slots per day) displays "মজুদ পূরণ প্রয়োজন"
    @Test
    fun medicineCard_showsRefillNeededOnlyWhenTrackedStockLessThanTotalNeeded() {
        val medShort = MedicineEntity(
            id = "med-refill-short",
            prescriptionId = "pres-1",
            name = "নাপা",
            type = MedicineType.TABLET,
            durationDays = 7,
            intervalDays = 1,
            foodRule = FoodRule.AFTER,
            createdAt = "2026-12-08T08:00:00",
            stockCount = 10,
            initialStock = 10
        )
        val schedulesShort = listOf(
            DoseScheduleEntity(
                id = "s-short-1",
                medicineId = medShort.id,
                slot = DoseSlot.MORNING,
                time = "08:00",
                doseAmount = 1.0,
                doseUnit = "pcs",
                foodRule = FoodRule.AFTER
            ),
            DoseScheduleEntity(
                id = "s-short-2",
                medicineId = medShort.id,
                slot = DoseSlot.NIGHT,
                time = "22:00",
                doseAmount = 1.0,
                doseUnit = "pcs",
                foodRule = FoodRule.AFTER
            )
        )
        // 7 * 1 * 2 = 14 needed
        assertEquals(14.0, computeTotalMedicineQuantity(medShort, schedulesShort)!!.first, 1e-6)

        val medEnough = medShort.copy(id = "med-refill-enough", stockCount = 14, initialStock = 14)
        val schedulesEnough = schedulesShort.map { it.copy(medicineId = medEnough.id) }

        val medUntracked = medShort.copy(id = "med-refill-untracked", stockCount = 0, initialStock = 0)
        val schedulesUntracked = schedulesShort.map { it.copy(medicineId = medUntracked.id) }

        val medOngoing = medShort.copy(id = "med-refill-ongoing", durationDays = null, stockCount = 2, initialStock = 2)
        val schedulesOngoing = schedulesShort.map { it.copy(medicineId = medOngoing.id) }

        composeTestRule.setContent {
            MediciTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineCard(
                        medicine = medShort,
                        schedule = schedulesShort.first(),
                        allSchedules = schedulesShort,
                        isTaken = false,
                        slotName = "MORNING",
                        isSlotActive = true
                    )
                    MedicineCard(
                        medicine = medEnough,
                        schedule = schedulesEnough.first(),
                        allSchedules = schedulesEnough,
                        isTaken = false,
                        slotName = "MORNING",
                        isSlotActive = true
                    )
                    MedicineCard(
                        medicine = medUntracked,
                        schedule = schedulesUntracked.first(),
                        allSchedules = schedulesUntracked,
                        isTaken = false,
                        slotName = "MORNING",
                        isSlotActive = true
                    )
                    MedicineCard(
                        medicine = medOngoing,
                        schedule = schedulesOngoing.first(),
                        allSchedules = schedulesOngoing,
                        isTaken = false,
                        slotName = "MORNING",
                        isSlotActive = true
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()

        val refillNode = composeTestRule
            .onNodeWithTag("medicine_card_refill_needed_${medShort.id}", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("মজুত পূরণ প্রয়োজন")
            .fetchSemanticsNode()

        val textLayouts = mutableListOf<TextLayoutResult>()
        refillNode.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(textLayouts)
        assertTrue(textLayouts.isNotEmpty())
        assertEquals(NeutralThemeTokens.accessibleSemanticAccent(WarningAmber), textLayouts.first().layoutInput.style.color)

        composeTestRule.onNodeWithTag("medicine_card_refill_needed_${medEnough.id}", useUnmergedTree = true)
            .assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_card_refill_needed_${medUntracked.id}", useUnmergedTree = true)
            .assertDoesNotExist()
        composeTestRule.onNodeWithTag("medicine_card_refill_needed_${medOngoing.id}", useUnmergedTree = true)
            .assertDoesNotExist()
    }

    // HomeViewModel populates allSchedules so multi-slot shortfall triggers refill check accurately
    @Test
    fun homeViewModel_populatesAllSchedulesForTotalNeededCalculation() = runBlocking {
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val nowIso = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        val pres = PrescriptionEntity(
            id = "pres-home-allsched",
            date = today,
            createdAt = nowIso
        )
        val med = MedicineEntity(
            id = "med-home-allsched",
            prescriptionId = pres.id,
            name = "অ্যামলোডিপিন",
            type = MedicineType.TABLET,
            durationDays = 7,
            intervalDays = 1,
            foodRule = FoodRule.AFTER,
            createdAt = nowIso,
            stockCount = 10,
            initialStock = 10
        )
        val schedMorning = DoseScheduleEntity(
            id = "sched-home-m",
            medicineId = med.id,
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = 1.0,
            doseUnit = "pcs",
            foodRule = FoodRule.AFTER
        )
        val schedNight = DoseScheduleEntity(
            id = "sched-home-n",
            medicineId = med.id,
            slot = DoseSlot.NIGHT,
            time = "22:00",
            doseAmount = 1.0,
            doseUnit = "pcs",
            foodRule = FoodRule.AFTER
        )
        prescriptionRepository.saveFullPrescription(pres, listOf(med), listOf(schedMorning, schedNight))

        val homeViewModel = HomeViewModel(prescriptionRepository, reminderRepository, themePreferences)
        activeViewModels.add(homeViewModel)

        val state = withTimeout(5_000) {
            homeViewModel.uiState.first { it.todayScheduleInfoList.size == 2 }
        }
        val info = state.todayScheduleInfoList.first()
        assertEquals(2, info.allSchedules.size)
        val totalNeeded = computeTotalMedicineQuantity(info.medicine, info.allSchedules)?.first
        assertEquals(14.0, totalNeeded!!, 1e-6)
        assertTrue(info.medicine.stockCount.toDouble() < totalNeeded)
    }

    @Test
    fun displayDoseUnit_syrupWithBlankUnit_showsMlLabel() {
        val med = MedicineEntity(
            id = "med-syrup-blank-unit",
            prescriptionId = "pres-unit-1",
            name = "নাপা সিরাপ",
            type = MedicineType.SYRUP,
            durationDays = 5,
            foodRule = FoodRule.AFTER,
            createdAt = "2026-12-08T08:00:00"
        )
        val sched = DoseScheduleEntity(
            id = "sched-syrup-blank",
            medicineId = med.id,
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = 5.0,
            doseUnit = "",
            foodRule = FoodRule.AFTER
        )

        composeTestRule.setContent {
            MediciTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineCard(
                        medicine = med,
                        schedule = sched,
                        isTaken = false,
                        slotName = "MORNING",
                        isSlotActive = true
                    )
                    MedicineDetailBottomSheet(
                        medicine = med,
                        schedules = listOf(sched),
                        isReadOnly = true,
                        onDismiss = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()

        val expectedUnit = context.getString(R.string.unit_ml)
        val expectedAmt = DoseAmountHelper.formatDoseAmount(sched.doseAmount, useBengaliDigits = true)
        composeTestRule
            .onNodeWithTag("medicine_card_dose_chip_${med.id}", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("$expectedAmt $expectedUnit")

        val expectedDetailRow = context.getString(
            R.string.medicine_detail_time_slot,
            context.getString(getDoseSlotResId(sched.slot)),
            toBengaliDigits(formatTime(sched.time, false)),
            expectedAmt,
            expectedUnit,
            context.getString(getFoodRuleResId(sched.foodRule))
        ).removePrefix("• ").trim()
        composeTestRule
            .onNodeWithText(expectedDetailRow)
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun displayDoseUnit_tabletWithTi_showsTiLabel() {
        val med = MedicineEntity(
            id = "med-tablet-ti-unit",
            prescriptionId = "pres-unit-2",
            name = "নাপা",
            type = MedicineType.TABLET,
            durationDays = 5,
            foodRule = FoodRule.AFTER,
            createdAt = "2026-12-08T08:00:00"
        )
        val sched = DoseScheduleEntity(
            id = "sched-tablet-ti",
            medicineId = med.id,
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = 1.0,
            doseUnit = context.getString(R.string.unit_ti),
            foodRule = FoodRule.AFTER
        )

        composeTestRule.setContent {
            MediciTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineCard(
                        medicine = med,
                        schedule = sched,
                        isTaken = false,
                        slotName = "MORNING",
                        isSlotActive = true
                    )
                    MedicineDetailBottomSheet(
                        medicine = med,
                        schedules = listOf(sched),
                        isReadOnly = true,
                        onDismiss = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()

        val expectedUnit = context.getString(R.string.unit_ti)
        val expectedAmt = toBengaliDigits("1")
        composeTestRule
            .onNodeWithTag("medicine_card_dose_chip_${med.id}", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("$expectedAmt $expectedUnit")

        val expectedDetailRow = context.getString(
            R.string.medicine_detail_time_slot,
            context.getString(getDoseSlotResId(sched.slot)),
            toBengaliDigits(formatTime(sched.time, false)),
            expectedAmt,
            expectedUnit,
            context.getString(getFoodRuleResId(sched.foodRule))
        ).removePrefix("• ").trim()
        composeTestRule
            .onNodeWithText(expectedDetailRow)
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun displayDoseUnit_dropsWithDrop_showsLocalizedDropLabel() {
        val med = MedicineEntity(
            id = "med-drops-drop-unit",
            prescriptionId = "pres-unit-3",
            name = "অ্যারিস্টোমক্স ড্রপ",
            type = MedicineType.DROPS,
            durationDays = 5,
            foodRule = FoodRule.ANY,
            createdAt = "2026-12-08T08:00:00"
        )
        val sched = DoseScheduleEntity(
            id = "sched-drops-drop",
            medicineId = med.id,
            slot = DoseSlot.NIGHT,
            time = "22:00",
            doseAmount = 2.0,
            doseUnit = context.getString(R.string.unit_drop),
            foodRule = FoodRule.ANY
        )

        composeTestRule.setContent {
            MediciTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    MedicineCard(
                        medicine = med,
                        schedule = sched,
                        isTaken = false,
                        slotName = "NIGHT",
                        isSlotActive = true
                    )
                    MedicineDetailBottomSheet(
                        medicine = med,
                        schedules = listOf(sched),
                        isReadOnly = true,
                        onDismiss = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()

        val expectedUnit = context.getString(R.string.unit_drop_bn)
        val expectedAmt = DoseAmountHelper.formatDoseAmount(sched.doseAmount, useBengaliDigits = true)
        composeTestRule
            .onNodeWithTag("medicine_card_dose_chip_${med.id}", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("$expectedAmt $expectedUnit")

        val expectedDetailRow = context.getString(
            R.string.medicine_detail_time_slot,
            context.getString(getDoseSlotResId(sched.slot)),
            toBengaliDigits(formatTime(sched.time, false)),
            expectedAmt,
            expectedUnit,
            context.getString(getFoodRuleResId(sched.foodRule))
        ).removePrefix("• ").trim()
        composeTestRule
            .onNodeWithText(expectedDetailRow)
            .performScrollTo()
            .assertIsDisplayed()
    }
}
