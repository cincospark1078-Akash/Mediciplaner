package com.mediciplanner.app

import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.ui.screens.prescription.DraftSchedule
import com.mediciplanner.app.ui.screens.prescription.getAsNeededHelperResId
import com.mediciplanner.app.ui.screens.prescription.getAsNeededInfoResId
import com.mediciplanner.app.ui.screens.prescription.getCustomIntervalDialogHelperResId
import com.mediciplanner.app.ui.screens.prescription.getDoseAmountHelperResId
import com.mediciplanner.app.ui.screens.prescription.getDoseAmountLabelResId
import com.mediciplanner.app.ui.screens.prescription.getDurationLabelResId
import com.mediciplanner.app.ui.screens.prescription.getFoodRuleLabelResId
import com.mediciplanner.app.ui.screens.prescription.getIntakeVariantResId
import com.mediciplanner.app.ui.screens.prescription.getIntervalLabelResId
import com.mediciplanner.app.ui.screens.prescription.getSelectableDoseUnitsForType
import com.mediciplanner.app.ui.screens.prescription.isDraftScheduleIncomplete
import com.mediciplanner.app.ui.screens.prescription.isIngestedType
import com.mediciplanner.app.ui.screens.prescription.resolveScheduleDoseUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrescriptionUiMappersIntakeGroupingTest {

    private val ingestedTypes = setOf(
        MedicineType.TABLET,
        MedicineType.CAPSULE,
        MedicineType.SYRUP
    )

    private val administeredTypes = setOf(
        MedicineType.DROPS,
        MedicineType.INHALER,
        MedicineType.SPRAY,
        MedicineType.OINTMENT,
        MedicineType.INJECTION
    )

    @Test
    fun isIngestedType_coversEveryMedicineTypeAndNull() {
        assertEquals(MedicineType.entries.toSet(), ingestedTypes + administeredTypes)

        MedicineType.entries.forEach { type ->
            val expected = type in ingestedTypes
            assertEquals("Unexpected isIngestedType for $type", expected, isIngestedType(type))
        }

        assertTrue(isIngestedType(MedicineType.TABLET))
        assertTrue(isIngestedType(MedicineType.CAPSULE))
        assertTrue(isIngestedType(MedicineType.SYRUP))

        assertFalse(isIngestedType(MedicineType.DROPS))
        assertFalse(isIngestedType(MedicineType.INHALER))
        assertFalse(isIngestedType(MedicineType.SPRAY))
        assertFalse(isIngestedType(MedicineType.OINTMENT))
        assertFalse(isIngestedType(MedicineType.INJECTION))
        assertFalse(isIngestedType(null))
    }

    @Test
    fun getFoodRuleLabelResId_coversEveryMedicineTypeAndNull() {
        MedicineType.entries.forEach { type ->
            val expectedResId = if (type in ingestedTypes) {
                R.string.rule_consumption
            } else {
                R.string.rule_administration
            }
            assertEquals("Unexpected food rule label for $type", expectedResId, getFoodRuleLabelResId(type))
        }
        assertEquals(R.string.rule_administration, getFoodRuleLabelResId(null))
    }

    @Test
    fun getIntakeVariantResId_selectsIngestedOrAdministeredResourceForEveryTypeAndNull() {
        val ingestedVariant = R.string.field_duration_days
        val administeredVariant = R.string.field_interval_label

        MedicineType.entries.forEach { type ->
            val expectedResId = if (type in ingestedTypes) ingestedVariant else administeredVariant
            assertEquals(
                "Unexpected variant resource for $type",
                expectedResId,
                getIntakeVariantResId(
                    type = type,
                    ingestedResId = ingestedVariant,
                    administeredResId = administeredVariant
                )
            )
        }

        assertEquals(
            administeredVariant,
            getIntakeVariantResId(
                type = null,
                ingestedResId = ingestedVariant,
                administeredResId = administeredVariant
            )
        )
    }

    @Test
    fun getDoseAmountLabelResId_coversEveryMedicineTypeAndNull() {
        MedicineType.entries.forEach { type ->
            val expectedResId = if (type in ingestedTypes) {
                R.string.field_dose_amount_ingested
            } else {
                R.string.field_dose_amount_administered
            }
            assertEquals("Unexpected dose amount label for $type", expectedResId, getDoseAmountLabelResId(type))
        }
        assertEquals(R.string.field_dose_amount_administered, getDoseAmountLabelResId(null))
    }

    @Test
    fun getSelectableDoseUnitsForType_enablesOnlySyrupInjectionAndDrops() {
        assertEquals(listOf("mL", "tsp"), getSelectableDoseUnitsForType(MedicineType.SYRUP))
        assertEquals(listOf("mL", "unit"), getSelectableDoseUnitsForType(MedicineType.INJECTION))
        assertEquals(listOf("drop", "mL"), getSelectableDoseUnitsForType(MedicineType.DROPS))

        listOf(
            MedicineType.TABLET,
            MedicineType.CAPSULE,
            MedicineType.INHALER,
            MedicineType.SPRAY,
            MedicineType.OINTMENT,
            null
        ).forEach { type ->
            assertEquals(
                "Expected fixed pill (no selectable choices) for $type",
                emptyList<String>(),
                getSelectableDoseUnitsForType(type)
            )
        }
    }

    @Test
    fun getDoseAmountHelperResId_mapsEveryMedicineTypeToMatchedHelper() {
        assertEquals(R.string.dose_helper_tablet_capsule, getDoseAmountHelperResId(MedicineType.TABLET))
        assertEquals(R.string.dose_helper_tablet_capsule, getDoseAmountHelperResId(MedicineType.CAPSULE))
        assertEquals(R.string.dose_helper_syrup, getDoseAmountHelperResId(MedicineType.SYRUP))
        assertEquals(R.string.dose_helper_drops, getDoseAmountHelperResId(MedicineType.DROPS))
        assertEquals(R.string.dose_helper_inhaler, getDoseAmountHelperResId(MedicineType.INHALER))
        assertEquals(R.string.dose_helper_spray, getDoseAmountHelperResId(MedicineType.SPRAY))
        assertEquals(R.string.dose_helper_ointment, getDoseAmountHelperResId(MedicineType.OINTMENT))
        assertEquals(R.string.dose_helper_injection, getDoseAmountHelperResId(MedicineType.INJECTION))
        assertEquals(R.string.dose_amount_helper_text, getDoseAmountHelperResId(null))
    }

    @Test
    fun getFoodRuleFieldLabelResId_coversEveryMedicineTypeAndNull() {
        MedicineType.entries.forEach { type ->
            val expectedResId = if (type in ingestedTypes) {
                R.string.field_food_rule_ingested
            } else {
                R.string.field_food_rule_administered
            }
            assertEquals(
                "Unexpected food rule field label for $type",
                expectedResId,
                com.mediciplanner.app.ui.screens.prescription.getFoodRuleFieldLabelResId(type)
            )
        }
        assertEquals(
            R.string.field_food_rule_administered,
            com.mediciplanner.app.ui.screens.prescription.getFoodRuleFieldLabelResId(null)
        )
    }

    @Test
    fun getFoodRuleResId_coversAllFiveFoodRules() {
        assertEquals(5, com.mediciplanner.app.data.local.entity.FoodRule.entries.size)
        assertEquals(
            R.string.food_before,
            com.mediciplanner.app.ui.screens.prescription.getFoodRuleResId(com.mediciplanner.app.data.local.entity.FoodRule.BEFORE)
        )
        assertEquals(
            R.string.food_after,
            com.mediciplanner.app.ui.screens.prescription.getFoodRuleResId(com.mediciplanner.app.data.local.entity.FoodRule.AFTER)
        )
        assertEquals(
            R.string.food_with,
            com.mediciplanner.app.ui.screens.prescription.getFoodRuleResId(com.mediciplanner.app.data.local.entity.FoodRule.WITH)
        )
        assertEquals(
            R.string.food_empty,
            com.mediciplanner.app.ui.screens.prescription.getFoodRuleResId(com.mediciplanner.app.data.local.entity.FoodRule.EMPTY)
        )
        assertEquals(
            R.string.food_any,
            com.mediciplanner.app.ui.screens.prescription.getFoodRuleResId(com.mediciplanner.app.data.local.entity.FoodRule.ANY)
        )
    }

    @Test
    fun getIntervalLabelResId_coversEveryMedicineTypeAndNull() {
        MedicineType.entries.forEach { type ->
            val expectedResId = if (type in ingestedTypes) {
                R.string.field_interval_ingested
            } else {
                R.string.field_interval_administered
            }
            assertEquals("Unexpected interval label for $type", expectedResId, getIntervalLabelResId(type))
        }
        assertEquals(R.string.field_interval_administered, getIntervalLabelResId(null))
    }

    @Test
    fun getCustomIntervalDialogHelperResId_coversEveryMedicineTypeAndNull() {
        MedicineType.entries.forEach { type ->
            val expectedResId = if (type in ingestedTypes) {
                R.string.interval_custom_dialog_helper_ingested
            } else {
                R.string.interval_custom_dialog_helper_administered
            }
            assertEquals(
                "Unexpected custom interval dialog helper for $type",
                expectedResId,
                getCustomIntervalDialogHelperResId(type)
            )
        }
        assertEquals(R.string.interval_custom_dialog_helper_administered, getCustomIntervalDialogHelperResId(null))
    }

    @Test
    fun getDurationLabelResId_coversEveryMedicineTypeAndNull() {
        MedicineType.entries.forEach { type ->
            val expectedResId = if (type in ingestedTypes) {
                R.string.field_duration_days_ingested
            } else {
                R.string.field_duration_days_administered
            }
            assertEquals(
                "Unexpected duration label for $type",
                expectedResId,
                getDurationLabelResId(type)
            )
        }
        assertEquals(R.string.field_duration_days_administered, getDurationLabelResId(null))
    }

    @Test
    fun getAsNeededHelperResId_coversEveryMedicineTypeAndNull() {
        MedicineType.entries.forEach { type ->
            val expectedResId = if (type in ingestedTypes) {
                R.string.medicine_mode_as_needed_helper_ingested
            } else {
                R.string.medicine_mode_as_needed_helper_administered
            }
            assertEquals(
                "Unexpected as-needed helper for $type",
                expectedResId,
                getAsNeededHelperResId(type)
            )
        }
        assertEquals(R.string.medicine_mode_as_needed_helper_administered, getAsNeededHelperResId(null))
    }

    @Test
    fun getAsNeededInfoResId_coversEveryMedicineTypeAndNull() {
        MedicineType.entries.forEach { type ->
            val expectedResId = if (type in ingestedTypes) {
                R.string.as_needed_info_ingested
            } else {
                R.string.as_needed_info_administered
            }
            assertEquals(
                "Unexpected as-needed info for $type",
                expectedResId,
                getAsNeededInfoResId(type)
            )
        }
        assertEquals(R.string.as_needed_info_administered, getAsNeededInfoResId(null))
    }

    @Test
    fun resolveScheduleDoseUnit_syncsBlankOrInvalidUnitWhenMedicineTypeSelected() {
        assertEquals("", resolveScheduleDoseUnit("", null))
        assertEquals("টি", resolveScheduleDoseUnit("", MedicineType.TABLET))
        assertEquals("pcs", resolveScheduleDoseUnit("pcs", MedicineType.TABLET))
        assertEquals("টি", resolveScheduleDoseUnit("mL", MedicineType.TABLET))
        assertEquals("mL", resolveScheduleDoseUnit("", MedicineType.SYRUP))
        assertEquals("tsp", resolveScheduleDoseUnit("tsp", MedicineType.SYRUP))
        assertEquals("mL", resolveScheduleDoseUnit("টি", MedicineType.SYRUP))
        assertEquals("drop", resolveScheduleDoseUnit("", MedicineType.DROPS))
        assertEquals("mL", resolveScheduleDoseUnit("mL", MedicineType.DROPS))
        assertEquals("puff", resolveScheduleDoseUnit("", MedicineType.INHALER))
        assertEquals("spray", resolveScheduleDoseUnit("", MedicineType.SPRAY))
        assertEquals("mL", resolveScheduleDoseUnit("", MedicineType.INJECTION))
        assertEquals("unit", resolveScheduleDoseUnit("unit", MedicineType.INJECTION))
        assertEquals("application", resolveScheduleDoseUnit("", MedicineType.OINTMENT))
    }

    @Test
    fun isDraftScheduleIncomplete_checksEffectiveUnitTimeDoseAndFoodRule() {
        val completeWithoutExplicitUnit = DraftSchedule(
            slot = DoseSlot.MORNING,
            time = "08:00",
            doseAmount = "1",
            doseUnit = "",
            foodRule = FoodRule.AFTER
        )

        // With no MedicineType, blank doseUnit means genuinely incomplete
        assertTrue(isDraftScheduleIncomplete(completeWithoutExplicitUnit, null))
        // Once MedicineType is selected, blank doseUnit resolves to that type's default -> complete
        assertFalse(isDraftScheduleIncomplete(completeWithoutExplicitUnit, MedicineType.TABLET))
        assertFalse(isDraftScheduleIncomplete(completeWithoutExplicitUnit, MedicineType.SYRUP))

        val validSyrupTsp = completeWithoutExplicitUnit.copy(doseAmount = "2", doseUnit = "tsp")
        assertFalse(isDraftScheduleIncomplete(validSyrupTsp, MedicineType.SYRUP))

        // Missing time, invalid/zero dose amount, or missing food rule remain incomplete
        assertTrue(isDraftScheduleIncomplete(validSyrupTsp.copy(time = ""), MedicineType.SYRUP))
        assertTrue(isDraftScheduleIncomplete(validSyrupTsp.copy(doseAmount = ""), MedicineType.SYRUP))
        assertTrue(isDraftScheduleIncomplete(validSyrupTsp.copy(doseAmount = "0"), MedicineType.SYRUP))
        assertTrue(isDraftScheduleIncomplete(validSyrupTsp.copy(foodRule = null), MedicineType.SYRUP))
    }
}
