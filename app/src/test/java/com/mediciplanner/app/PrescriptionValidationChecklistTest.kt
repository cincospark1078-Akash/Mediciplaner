package com.mediciplanner.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.ui.screens.prescription.DraftMedicine
import com.mediciplanner.app.ui.screens.prescription.DraftPrescription
import com.mediciplanner.app.ui.screens.prescription.DraftSchedule
import com.mediciplanner.app.ui.screens.prescription.MedicineErrorField
import com.mediciplanner.app.ui.screens.prescription.PrescriptionCarouselViewModel
import com.mediciplanner.app.ui.screens.prescription.PrescriptionValidationGroupType
import com.mediciplanner.app.ui.screens.prescription.PrescriptionValidationTarget
import com.mediciplanner.app.ui.screens.prescription.validatePrescriptionDraft
import com.mediciplanner.app.ui.screens.prescription.validatePrescriptionDraftGrouped
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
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
class PrescriptionValidationChecklistTest {

    private lateinit var database: MediciDatabase
    private lateinit var viewModel: PrescriptionCarouselViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val prescriptionRepository = PrescriptionRepository(database.prescriptionDao())
        val reminderRepository = ReminderRepository(database.reminderDao())
        viewModel = PrescriptionCarouselViewModel(prescriptionRepository, reminderRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        database.close()
    }

    private fun validSchedule(
        slot: DoseSlot = DoseSlot.MORNING,
        time: String = "08:00",
        doseAmount: String = "1",
        doseUnit: String = "টি",
        foodRule: FoodRule? = FoodRule.AFTER,
        isCustomOverride: Boolean = false,
        isExpanded: Boolean = true
    ) = DraftSchedule(
        slot = slot,
        time = time,
        doseAmount = doseAmount,
        doseUnit = doseUnit,
        foodRule = foodRule,
        isCustomOverride = isCustomOverride,
        isExpanded = isExpanded
    )

    private fun validMedicine(
        draftId: String = "med-valid",
        name: String = "Napa",
        type: MedicineType? = MedicineType.TABLET,
        strength: String = "500",
        strengthUnit: String = "mg",
        schedules: List<DraftSchedule> = listOf(validSchedule()),
        commonDoseAmount: String = "1",
        commonDoseUnit: String = "টি",
        commonFoodRule: FoodRule? = FoodRule.AFTER,
        durationDays: String = "7",
        intervalDays: Int = 1,
        isAsNeeded: Boolean = false,
        isOngoing: Boolean = false
    ) = DraftMedicine(
        draftId = draftId,
        name = name,
        type = type,
        strength = strength,
        strengthUnit = strengthUnit,
        schedules = schedules,
        commonDoseAmount = commonDoseAmount,
        commonDoseUnit = commonDoseUnit,
        commonFoodRule = commonFoodRule,
        durationDays = durationDays,
        intervalDays = intervalDays,
        isAsNeeded = isAsNeeded,
        isOngoing = isOngoing
    )

    @Test
    fun validDraft_returnsNoIssuesAndNoGroups() {
        val draft = DraftPrescription(
            date = "2026-12-18",
            medicines = listOf(validMedicine())
        )

        assertTrue(validatePrescriptionDraft(draft).isEmpty())
        assertTrue(validatePrescriptionDraftGrouped(draft).isEmpty())
    }

    @Test
    fun missingDateAndEmptyMedicines_emitBaseInfoGroupOnly() {
        val draft = DraftPrescription(
            date = "   ",
            medicines = emptyList()
        )

        val issues = validatePrescriptionDraft(draft)
        assertEquals(2, issues.size)
        assertEquals(PrescriptionValidationTarget.PrescriptionDate, issues[0].target)
        assertEquals(PrescriptionValidationTarget.EmptyMedicines, issues[1].target)

        val groups = validatePrescriptionDraftGrouped(draft)
        assertEquals(1, groups.size)
        val baseGroup = groups.single()
        assertEquals(PrescriptionValidationGroupType.BASE_INFO, baseGroup.groupType)
        assertEquals("সাধারণ তথ্য", baseGroup.groupLabel)
        assertNull(baseGroup.medicineIndex)
        assertNull(baseGroup.draftId)
        assertEquals(2, baseGroup.issues.size)
    }

    @Test
    fun multipleMedicines_groupedWithBengaliOrdinalLabelsAndTargets() {
        val draft = DraftPrescription(
            date = null,
            medicines = listOf(
                DraftMedicine(
                    draftId = "d-1",
                    name = "Napa",
                    type = MedicineType.TABLET,
                    strength = "500",
                    strengthUnit = "",
                    schedules = emptyList(),
                    durationDays = ""
                ),
                DraftMedicine(
                    draftId = "d-2",
                    name = "",
                    type = null,
                    strength = "500",
                    strengthUnit = "",
                    schedules = listOf(
                        DraftSchedule(
                            slot = DoseSlot.MORNING,
                            time = "",
                            doseAmount = "",
                            doseUnit = "",
                            foodRule = null
                        )
                    ),
                    durationDays = "3",
                    intervalDays = 5
                )
            )
        )

        val groups = validatePrescriptionDraftGrouped(draft)
        assertEquals(3, groups.size)

        // Group 0: Base info
        assertEquals(PrescriptionValidationGroupType.BASE_INFO, groups[0].groupType)
        assertEquals(
            listOf(PrescriptionValidationTarget.PrescriptionDate),
            groups[0].issues.map { it.target }
        )

        // Group 1: Medicine 1 ("ওষুধ ১ • Napa")
        val med1Group = groups[1]
        assertEquals(PrescriptionValidationGroupType.MEDICINE_CARD, med1Group.groupType)
        assertEquals("ওষুধ ১ • Napa", med1Group.groupLabel)
        assertEquals(0, med1Group.medicineIndex)
        assertEquals("d-1", med1Group.draftId)
        assertEquals(
            listOf(
                MedicineErrorField.STRENGTH_UNIT,
                MedicineErrorField.SLOTS,
                MedicineErrorField.DURATION
            ),
            med1Group.issues.map { (it.target as PrescriptionValidationTarget.MedicineField).field }
        )

        // Group 2: Medicine 2 ("ওষুধ ২", type==null skips STRENGTH_UNIT, emits COMMON_*, SLOT_TIME and INTERVAL)
        val med2Group = groups[2]
        assertEquals(PrescriptionValidationGroupType.MEDICINE_CARD, med2Group.groupType)
        assertEquals("ওষুধ ২", med2Group.groupLabel)
        assertEquals(1, med2Group.medicineIndex)
        assertEquals("d-2", med2Group.draftId)
        assertEquals(
            listOf(
                MedicineErrorField.NAME,
                MedicineErrorField.TYPE,
                MedicineErrorField.COMMON_DOSE_AMOUNT,
                MedicineErrorField.COMMON_DOSE_UNIT,
                MedicineErrorField.COMMON_FOOD_RULE,
                MedicineErrorField.SLOT_TIME,
                MedicineErrorField.INTERVAL
            ),
            med2Group.issues.map { (it.target as PrescriptionValidationTarget.MedicineField).field }
        )
    }

    @Test
    fun strengthUnit_flagsMissingAndTypeMismatchedUnits() {
        val missingUnit = validMedicine(
            draftId = "m1",
            type = MedicineType.TABLET,
            strength = "500",
            strengthUnit = ""
        )
        val mismatchedUnit = validMedicine(
            draftId = "m2",
            type = MedicineType.SYRUP,
            strength = "100",
            strengthUnit = "mg",
            schedules = listOf(validSchedule(doseUnit = "mL")),
            commonDoseUnit = "mL"
        )
        val validSyrup = validMedicine(
            draftId = "m3",
            type = MedicineType.SYRUP,
            strength = "100",
            strengthUnit = "mg/5mL",
            schedules = listOf(validSchedule(doseUnit = "mL")),
            commonDoseUnit = "mL"
        )

        val issues = validatePrescriptionDraft(
            DraftPrescription(
                date = "2026-12-18",
                medicines = listOf(missingUnit, mismatchedUnit, validSyrup)
            )
        )

        assertEquals(2, issues.size)
        val firstTarget = issues[0].target as PrescriptionValidationTarget.MedicineField
        assertEquals("m1", firstTarget.draftId)
        assertEquals(0, firstTarget.medicineIndex)
        assertEquals(MedicineErrorField.STRENGTH_UNIT, firstTarget.field)

        val secondTarget = issues[1].target as PrescriptionValidationTarget.MedicineField
        assertEquals("m2", secondTarget.draftId)
        assertEquals(1, secondTarget.medicineIndex)
        assertEquals(MedicineErrorField.STRENGTH_UNIT, secondTarget.field)
    }

    @Test
    fun asNeededAndOngoingMedicines_applyExpectedExemptions() {
        val asNeededMed = DraftMedicine(
            draftId = "prn-1",
            name = "Napa",
            type = MedicineType.TABLET,
            schedules = emptyList(),
            durationDays = "",
            intervalDays = 10,
            isAsNeeded = true
        )
        val ongoingMed = DraftMedicine(
            draftId = "ong-1",
            name = "Losartan",
            type = MedicineType.TABLET,
            schedules = listOf(validSchedule(slot = DoseSlot.MORNING)),
            commonDoseAmount = "1",
            commonDoseUnit = "টি",
            commonFoodRule = FoodRule.AFTER,
            durationDays = "",
            intervalDays = 5,
            isOngoing = true
        )
        val ongoingMissingSlot = ongoingMed.copy(
            draftId = "ong-2",
            schedules = emptyList()
        )

        val issues = validatePrescriptionDraft(
            DraftPrescription(
                date = "2026-12-18",
                medicines = listOf(asNeededMed, ongoingMed, ongoingMissingSlot)
            )
        )

        assertEquals(1, issues.size)
        val target = issues.single().target as PrescriptionValidationTarget.MedicineField
        assertEquals("ong-2", target.draftId)
        assertEquals(MedicineErrorField.SLOTS, target.field)
    }

    @Test
    fun multiSlotInvalidSchedules_emitDistinctSlotTargetsAndInvalidDoseFormat() {
        val med = validMedicine(
            draftId = "multi",
            schedules = listOf(
                DraftSchedule(
                    slot = DoseSlot.MORNING,
                    time = "",
                    doseAmount = "0",
                    doseUnit = "টি",
                    foodRule = FoodRule.AFTER,
                    isCustomOverride = true
                ),
                DraftSchedule(
                    slot = DoseSlot.NIGHT,
                    time = "22:00",
                    doseAmount = "1",
                    doseUnit = "টি",
                    foodRule = null,
                    isCustomOverride = true
                )
            )
        )

        val issues = validatePrescriptionDraft(
            DraftPrescription(
                date = "2026-12-18",
                medicines = listOf(med)
            )
        )

        assertEquals(3, issues.size)
        assertEquals(3, issues.map { it.id }.toSet().size)

        val targets = issues.map { it.target as PrescriptionValidationTarget.MedicineField }
        assertEquals(MedicineErrorField.SLOT_TIME, targets[0].field)
        assertEquals(DoseSlot.MORNING, targets[0].slot)

        assertEquals(MedicineErrorField.SLOT_DOSE_AMOUNT, targets[1].field)
        assertEquals(DoseSlot.MORNING, targets[1].slot)

        assertEquals(MedicineErrorField.SLOT_FOOD_RULE, targets[2].field)
        assertEquals(DoseSlot.NIGHT, targets[2].slot)
    }

    @Test
    fun expandSlotAt_targetsSpecificSlotEvenWhenEarlierSlotIsAlsoInvalid() {
        val index = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(index, "Seclo")
        viewModel.updateMedicineTypeAt(index, MedicineType.CAPSULE)
        viewModel.toggleSlotAt(index, DoseSlot.MORNING)
        viewModel.toggleSlotAt(index, DoseSlot.NIGHT)

        // Make both MORNING and NIGHT incomplete (no doseAmount, no foodRule)
        // First confirm expandFirstInvalidSlotAt still picks MORNING (first invalid)
        viewModel.toggleScheduleExpandedAt(index, DoseSlot.NIGHT) // collapse or keep NIGHT expanded
        viewModel.expandFirstInvalidSlotAt(index)

        var schedules = viewModel.draftPrescription.value.medicines[index].schedules
        assertTrue(schedules.first { it.slot == DoseSlot.MORNING }.isExpanded)
        assertFalse(schedules.first { it.slot == DoseSlot.NIGHT }.isExpanded)

        // Now jump directly to NIGHT via expandSlotAt
        viewModel.expandSlotAt(index, DoseSlot.NIGHT)

        schedules = viewModel.draftPrescription.value.medicines[index].schedules
        assertFalse(schedules.first { it.slot == DoseSlot.MORNING }.isExpanded)
        assertTrue(schedules.first { it.slot == DoseSlot.NIGHT }.isExpanded)
        assertTrue(viewModel.draftMedicine.value.schedules.first { it.slot == DoseSlot.NIGHT }.isExpanded)
        assertFalse(viewModel.draftMedicine.value.schedules.first { it.slot == DoseSlot.MORNING }.isExpanded)

        // Non-present slot (NOON) leaves current expansion intact
        viewModel.expandSlotAt(index, DoseSlot.NOON)
        schedules = viewModel.draftPrescription.value.medicines[index].schedules
        assertTrue(schedules.first { it.slot == DoseSlot.NIGHT }.isExpanded)
        assertFalse(schedules.first { it.slot == DoseSlot.MORNING }.isExpanded)
    }
}
