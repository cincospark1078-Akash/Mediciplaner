package com.mediciplanner.app

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.util.OcrParser
import com.mediciplanner.app.core.util.ParsedMedicine
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.local.relation.DoseScheduleWithReminders
import com.mediciplanner.app.data.local.relation.MedicineWithSchedules
import com.mediciplanner.app.data.local.relation.PrescriptionWithMedicines
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.ui.screens.prescription.DraftMedicine
import com.mediciplanner.app.ui.screens.prescription.DraftPrescription
import com.mediciplanner.app.ui.screens.prescription.DraftSchedule
import com.mediciplanner.app.ui.screens.prescription.MedicineErrorField
import com.mediciplanner.app.ui.screens.prescription.PrescriptionCarouselViewModel
import com.mediciplanner.app.ui.screens.prescription.PrescriptionValidationTarget
import com.mediciplanner.app.ui.screens.prescription.syncCommonDosing
import com.mediciplanner.app.ui.screens.prescription.validatePrescriptionDraft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CommonDefaultSlotDosingTest {

    private lateinit var database: MediciDatabase
    private lateinit var prescriptionRepository: PrescriptionRepository
    private lateinit var reminderRepository: ReminderRepository
    private lateinit var viewModel: PrescriptionCarouselViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prescriptionRepository = PrescriptionRepository(database.prescriptionDao())
        reminderRepository = ReminderRepository(database.reminderDao())
        viewModel = PrescriptionCarouselViewModel(prescriptionRepository, reminderRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        database.close()
    }

    @Test
    fun syncCommonDosing_mirrorsToInheritedSlotsAndPreservesOverriddenSlot() {
        val med = DraftMedicine(
            name = "Napa",
            type = MedicineType.TABLET,
            commonDoseAmount = "1",
            commonDoseUnit = "",
            commonFoodRule = FoodRule.AFTER,
            schedules = listOf(
                DraftSchedule(slot = DoseSlot.MORNING, isCustomOverride = false),
                DraftSchedule(
                    slot = DoseSlot.NIGHT,
                    doseAmount = "2",
                    doseUnit = "টি",
                    foodRule = FoodRule.BEFORE,
                    isCustomOverride = true
                )
            )
        )

        val synced = syncCommonDosing(med)
        assertEquals("টি", synced.commonDoseUnit)

        val morning = synced.schedules.first { it.slot == DoseSlot.MORNING }
        assertEquals("1", morning.doseAmount)
        assertEquals("টি", morning.doseUnit)
        assertEquals(FoodRule.AFTER, morning.foodRule)

        val night = synced.schedules.first { it.slot == DoseSlot.NIGHT }
        assertEquals("2", night.doseAmount)
        assertEquals("টি", night.doseUnit)
        assertEquals(FoodRule.BEFORE, night.foodRule)
        assertTrue(night.isCustomOverride)
    }

    @Test
    fun updateCommonActions_andSetSlotOverrideAt_manageInheritanceAndReset() {
        val idx = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx, "Napa")
        viewModel.updateMedicineTypeAt(idx, MedicineType.TABLET)
        viewModel.toggleSlotAt(idx, DoseSlot.MORNING)
        viewModel.toggleSlotAt(idx, DoseSlot.NIGHT)

        viewModel.updateCommonDoseAmountAt(idx, "1")
        viewModel.updateCommonFoodRuleAt(idx, FoodRule.AFTER)

        var med = viewModel.draftPrescription.value.medicines[idx]
        assertEquals("1", med.commonDoseAmount)
        assertEquals("টি", med.commonDoseUnit)
        assertEquals(FoodRule.AFTER, med.commonFoodRule)
        assertTrue(med.schedules.all { !it.isCustomOverride && it.doseAmount == "1" && it.doseUnit == "টি" && it.foodRule == FoodRule.AFTER })

        // Per-slot override ("আলাদা করুন" inside NIGHT): ONLY NIGHT becomes overridden; MORNING stays inherited
        viewModel.setSlotOverrideAt(idx, DoseSlot.NIGHT, true)
        med = viewModel.draftPrescription.value.medicines[idx]
        val nightAfterOverride = med.schedules.first { it.slot == DoseSlot.NIGHT }
        val morningAfterOverride = med.schedules.first { it.slot == DoseSlot.MORNING }
        assertTrue(nightAfterOverride.isCustomOverride)
        assertFalse(morningAfterOverride.isCustomOverride)
        assertEquals("1", nightAfterOverride.doseAmount)
        assertEquals(FoodRule.AFTER, nightAfterOverride.foodRule)

        // Adding another slot while at least one slot is inherited keeps new slot inherited
        viewModel.toggleSlotAt(idx, DoseSlot.NOON)
        med = viewModel.draftPrescription.value.medicines[idx]
        assertFalse(med.schedules.first { it.slot == DoseSlot.NOON }.isCustomOverride)
        assertTrue(med.schedules.first { it.slot == DoseSlot.NIGHT }.isCustomOverride)

        // Edit NIGHT override and NOON override independently; common update affects only inherited MORNING
        viewModel.updateScheduleDoseAmountAt(idx, DoseSlot.NIGHT, "2")
        viewModel.updateSlotFoodRuleAt(idx, DoseSlot.NIGHT, FoodRule.BEFORE)
        viewModel.setSlotOverrideAt(idx, DoseSlot.NOON, true)
        viewModel.updateScheduleDoseAmountAt(idx, DoseSlot.NOON, "3")
        viewModel.updateCommonDoseAmountAt(idx, "0.5")
        viewModel.updateCommonFoodRuleAt(idx, FoodRule.WITH)

        med = viewModel.draftPrescription.value.medicines[idx]
        assertEquals("0.5", med.schedules.first { it.slot == DoseSlot.MORNING }.doseAmount)
        assertEquals(FoodRule.WITH, med.schedules.first { it.slot == DoseSlot.MORNING }.foodRule)
        assertEquals("2", med.schedules.first { it.slot == DoseSlot.NIGHT }.doseAmount)
        assertEquals(FoodRule.BEFORE, med.schedules.first { it.slot == DoseSlot.NIGHT }.foodRule)
        assertEquals("3", med.schedules.first { it.slot == DoseSlot.NOON }.doseAmount)

        // Resetting ONLY NIGHT ("একই করুন") restores NIGHT to common defaults while leaving NOON overridden
        viewModel.setSlotOverrideAt(idx, DoseSlot.NIGHT, false)
        med = viewModel.draftPrescription.value.medicines[idx]
        val nightReset = med.schedules.first { it.slot == DoseSlot.NIGHT }
        val noonStillOverridden = med.schedules.first { it.slot == DoseSlot.NOON }
        assertFalse(nightReset.isCustomOverride)
        assertEquals("0.5", nightReset.doseAmount)
        assertEquals(FoodRule.WITH, nightReset.foodRule)
        assertTrue(noonStillOverridden.isCustomOverride)
        assertEquals("3", noonStillOverridden.doseAmount)

        // Bulk top mode switcher: setAllSlotsOverrideAt(true) switches all slots to Mode B; toggleSlotAt preserves Mode B
        viewModel.setAllSlotsOverrideAt(idx, true)
        med = viewModel.draftPrescription.value.medicines[idx]
        assertTrue(med.schedules.all { it.isCustomOverride })

        // Bulk top mode switcher: setAllSlotsOverrideAt(false) resets all slots to common values and collapses non-CUSTOM
        viewModel.setAllSlotsOverrideAt(idx, false)
        med = viewModel.draftPrescription.value.medicines[idx]
        assertTrue(med.schedules.all { !it.isCustomOverride && !it.isExpanded })
        assertTrue(med.schedules.all { it.doseAmount == "0.5" && it.doseUnit == "টি" && it.foodRule == FoodRule.WITH })
    }

    @Test
    fun updateMedicineTypeAt_preservesMultiUnitOnSameTypeAndResetsOnSwitch() {
        val idx = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx, "Maxpro Syrup")
        viewModel.updateMedicineTypeAt(idx, MedicineType.SYRUP)
        viewModel.toggleSlotAt(idx, DoseSlot.MORNING)
        viewModel.toggleSlotAt(idx, DoseSlot.NIGHT)
        viewModel.updateCommonDoseUnitAt(idx, "tsp")

        // Re-selecting SYRUP preserves tsp
        viewModel.updateMedicineTypeAt(idx, MedicineType.SYRUP)
        var med = viewModel.draftPrescription.value.medicines[idx]
        assertEquals("tsp", med.commonDoseUnit)
        assertTrue(med.schedules.all { it.doseUnit == "tsp" })

        // Switching to TABLET resets common and slot units to default "টি"
        viewModel.updateMedicineTypeAt(idx, MedicineType.TABLET)
        med = viewModel.draftPrescription.value.medicines[idx]
        assertEquals("টি", med.commonDoseUnit)
        assertTrue(med.schedules.all { it.doseUnit == "টি" })
    }

    @Test
    fun updateMedicineAsNeededAt_trueClearsCommonDosingFields() {
        val idx = viewModel.addEmptyDraftMedicine()
        viewModel.updateMedicineNameAt(idx, "Napa")
        viewModel.updateMedicineTypeAt(idx, MedicineType.TABLET)
        viewModel.toggleSlotAt(idx, DoseSlot.MORNING)
        viewModel.updateCommonDoseAmountAt(idx, "1")
        viewModel.updateCommonFoodRuleAt(idx, FoodRule.AFTER)

        viewModel.updateMedicineAsNeededAt(idx, true)
        val med = viewModel.draftPrescription.value.medicines[idx]
        assertTrue(med.isAsNeeded)
        assertTrue(med.schedules.isEmpty())
        assertEquals("", med.commonDoseAmount)
        assertEquals("", med.commonDoseUnit)
        assertNull(med.commonFoodRule)
    }

    @Test
    fun ocrParser_populatesCommonFieldsForMatchingAndMixedDoses() {
        val matching = OcrParser.toDraftMedicine(
            ParsedMedicine(name = "Tab. Napa 500mg", dose = "1+0+1", foodRule = null, duration = "5 days")
        )
        assertEquals("1", matching.commonDoseAmount)
        assertEquals("টি", matching.commonDoseUnit)
        assertNull(matching.commonFoodRule)
        assertEquals(2, matching.schedules.size)
        assertTrue(matching.schedules.all { !it.isCustomOverride })
        assertTrue(matching.schedules[0].isExpanded)
        assertFalse(matching.schedules[1].isExpanded)

        val mixed = OcrParser.toDraftMedicine(
            ParsedMedicine(name = "Tab. Napa 500mg", dose = "1+1+2", foodRule = FoodRule.AFTER, duration = "5 days")
        )
        assertEquals("1", mixed.commonDoseAmount)
        assertEquals("টি", mixed.commonDoseUnit)
        assertEquals(FoodRule.AFTER, mixed.commonFoodRule)
        assertFalse(mixed.schedules.first { it.slot == DoseSlot.MORNING }.isCustomOverride)
        assertFalse(mixed.schedules.first { it.slot == DoseSlot.NOON }.isCustomOverride)
        assertTrue(mixed.schedules.first { it.slot == DoseSlot.NIGHT }.isCustomOverride)
        assertEquals("2", mixed.schedules.first { it.slot == DoseSlot.NIGHT }.doseAmount)
        assertTrue(mixed.schedules[0].isExpanded)
        assertFalse(mixed.schedules[1].isExpanded)
        assertFalse(mixed.schedules[2].isExpanded)
    }

    @Test
    fun loadPrescriptionForEditing_derivesCommonDefaultsAndOutlierOverrides() {
        val pres = PrescriptionEntity(
            id = "p1",
            parentId = "p1",
            date = "2026-12-20",
            createdAt = "2026-12-20T00:00:00Z"
        )
        val med = MedicineEntity(
            id = "m1",
            prescriptionId = "p1",
            name = "Napa",
            type = MedicineType.TABLET,
            strength = 500.0,
            strengthUnit = "mg",
            foodRule = FoodRule.AFTER,
            durationDays = 7,
            createdAt = "2026-12-20T00:00:00Z"
        )
        val scheds = listOf(
            DoseScheduleEntity(id = "s1", medicineId = "m1", slot = DoseSlot.MORNING, time = "08:00", doseAmount = 1.0, doseUnit = "টি", foodRule = FoodRule.AFTER),
            DoseScheduleEntity(id = "s2", medicineId = "m1", slot = DoseSlot.NOON, time = "13:00", doseAmount = 1.0, doseUnit = "টি", foodRule = FoodRule.AFTER),
            DoseScheduleEntity(id = "s3", medicineId = "m1", slot = DoseSlot.NIGHT, time = "22:00", doseAmount = 2.0, doseUnit = "টি", foodRule = FoodRule.AFTER, foodRuleOverride = FoodRule.BEFORE)
        )
        val relation = PrescriptionWithMedicines(
            prescription = pres,
            medicines = listOf(
                MedicineWithSchedules(
                    medicine = med,
                    doseSchedules = scheds.map { DoseScheduleWithReminders(it, emptyList()) }
                )
            )
        )

        viewModel.loadPrescriptionForEditing(relation)
        val draftMed = viewModel.draftPrescription.value.medicines.single()
        assertEquals("1", draftMed.commonDoseAmount)
        assertEquals("টি", draftMed.commonDoseUnit)
        assertEquals(FoodRule.AFTER, draftMed.commonFoodRule)
        assertFalse(draftMed.schedules[0].isCustomOverride)
        assertFalse(draftMed.schedules[1].isCustomOverride)
        assertTrue(draftMed.schedules[2].isCustomOverride)
        assertEquals("2", draftMed.schedules[2].doseAmount)
        assertEquals(FoodRule.BEFORE, draftMed.schedules[2].foodRule)
        assertTrue(draftMed.schedules[0].isExpanded)
        assertFalse(draftMed.schedules[1].isExpanded)
        assertFalse(draftMed.schedules[2].isExpanded)
    }

    @Test
    fun savedStateHandleRestore_legacyJsonWithoutNewFields_isNullSafeAndInfersOverrides() {
        val legacyJson = """
            {
              "id": "p-legacy",
              "date": "2026-12-19",
              "medicines": [
                {
                  "name": "Napa",
                  "type": "TABLET",
                  "strength": "500",
                  "strengthUnit": "mg",
                  "schedules": [
                    { "slot": "MORNING", "time": "08:00", "doseAmount": "1", "doseUnit": "টি", "isExpanded": true, "foodRule": "AFTER" },
                    { "slot": "NIGHT", "time": "22:00", "doseAmount": "2", "doseUnit": "টি", "isExpanded": false, "foodRule": "BEFORE" }
                  ],
                  "durationDays": "5",
                  "intervalDays": 1,
                  "isAsNeeded": false,
                  "isOngoing": false
                }
              ]
            }
        """.trimIndent()
        val handle = SavedStateHandle(mapOf("draft_prescription_json" to legacyJson))
        val restoredVm = PrescriptionCarouselViewModel(prescriptionRepository, reminderRepository, savedStateHandle = handle)
        val restoredMed = restoredVm.draftPrescription.value.medicines.single()

        assertNotNull(restoredMed.commonDoseAmount)
        assertNotNull(restoredMed.commonDoseUnit)
        assertEquals("1", restoredMed.commonDoseAmount)
        assertEquals("টি", restoredMed.commonDoseUnit)
        assertEquals(FoodRule.AFTER, restoredMed.commonFoodRule)
        assertFalse(restoredMed.schedules[0].isCustomOverride)
        assertTrue(restoredMed.schedules[1].isCustomOverride)
        assertEquals("2", restoredMed.schedules[1].doseAmount)
        assertEquals(FoodRule.BEFORE, restoredMed.schedules[1].foodRule)
        assertTrue(restoredMed.note.isEmpty())
    }

    @Test
    fun savedStateHandleRestore_newJsonWithBlankCommonFields_preservesBlankState() {
        val newJson = """
            {
              "id": "p-new",
              "date": "2026-12-20",
              "medicines": [
                {
                  "name": "Napa",
                  "type": "TABLET",
                  "strength": "500",
                  "strengthUnit": "mg",
                  "commonDoseAmount": "",
                  "commonDoseUnit": "টি",
                  "commonFoodRule": null,
                  "schedules": [
                    { "slot": "MORNING", "time": "08:00", "doseAmount": "1", "doseUnit": "টি", "isExpanded": true, "foodRule": "AFTER", "isCustomOverride": false }
                  ],
                  "durationDays": "5",
                  "intervalDays": 1,
                  "isAsNeeded": false,
                  "isOngoing": false
                }
              ]
            }
        """.trimIndent()
        val handle = SavedStateHandle(mapOf("draft_prescription_json" to newJson))
        val restoredVm = PrescriptionCarouselViewModel(prescriptionRepository, reminderRepository, savedStateHandle = handle)
        val restoredMed = restoredVm.draftPrescription.value.medicines.single()

        assertEquals("", restoredMed.commonDoseAmount)
        assertEquals("টি", restoredMed.commonDoseUnit)
        assertNull(restoredMed.commonFoodRule)
        assertEquals("", restoredMed.schedules[0].doseAmount)
    }

    @Test
    fun validatePrescriptionDraft_emitsCommonErrorsOncePlusCustomTimeAndOverriddenErrors() {
        val med = DraftMedicine(
            draftId = "m-combo",
            name = "Napa",
            type = MedicineType.TABLET,
            strength = "500",
            strengthUnit = "mg",
            commonDoseAmount = "",
            commonDoseUnit = "টি",
            commonFoodRule = null,
            durationDays = "5",
            schedules = listOf(
                DraftSchedule(slot = DoseSlot.MORNING, time = "08:00", isCustomOverride = false),
                DraftSchedule(slot = DoseSlot.CUSTOM, time = "", isCustomOverride = false),
                DraftSchedule(
                    slot = DoseSlot.NIGHT,
                    time = "22:00",
                    doseAmount = "0",
                    doseUnit = "টি",
                    foodRule = null,
                    isCustomOverride = true
                )
            )
        )

        val issues = validatePrescriptionDraft(DraftPrescription(date = "2026-12-20", medicines = listOf(med)))
        val targets = issues.map { it.target as PrescriptionValidationTarget.MedicineField }
        assertEquals(
            listOf(
                MedicineErrorField.COMMON_DOSE_AMOUNT to null,
                MedicineErrorField.COMMON_FOOD_RULE to null,
                MedicineErrorField.SLOT_TIME to DoseSlot.CUSTOM,
                MedicineErrorField.SLOT_DOSE_AMOUNT to DoseSlot.NIGHT,
                MedicineErrorField.SLOT_FOOD_RULE to DoseSlot.NIGHT
            ),
            targets.map { it.field to it.slot }
        )
    }

    @Test
    fun validatePrescriptionDraft_allSlotsOverridden_skipsCommonValidation() {
        val med = DraftMedicine(
            draftId = "m-all-override",
            name = "Napa",
            type = MedicineType.TABLET,
            strength = "500",
            strengthUnit = "mg",
            commonDoseAmount = "",
            commonDoseUnit = "",
            commonFoodRule = null,
            durationDays = "5",
            schedules = listOf(
                DraftSchedule(
                    slot = DoseSlot.MORNING,
                    time = "08:00",
                    doseAmount = "1",
                    doseUnit = "টি",
                    foodRule = FoodRule.AFTER,
                    isCustomOverride = true
                ),
                DraftSchedule(
                    slot = DoseSlot.NIGHT,
                    time = "22:00",
                    doseAmount = "2",
                    doseUnit = "টি",
                    foodRule = FoodRule.BEFORE,
                    isCustomOverride = true
                )
            )
        )

        val issues = validatePrescriptionDraft(DraftPrescription(date = "2026-12-20", medicines = listOf(med)))
        assertTrue(issues.isEmpty())
    }
}
