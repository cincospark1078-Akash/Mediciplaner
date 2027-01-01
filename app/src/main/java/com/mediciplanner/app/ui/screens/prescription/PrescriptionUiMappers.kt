package com.mediciplanner.app.ui.screens.prescription

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.mediciplanner.app.R
import com.mediciplanner.app.core.util.DoseAmountHelper
import com.mediciplanner.app.core.util.UnitHelper
import com.mediciplanner.app.core.util.formatTime
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.util.UnitValidator
import com.mediciplanner.app.ui.screens.home.toBengaliDigits

@StringRes
fun getMedicineTypeResId(type: MedicineType): Int {
    return when (type) {
        MedicineType.TABLET -> R.string.type_tablet
        MedicineType.CAPSULE -> R.string.type_capsule
        MedicineType.SYRUP -> R.string.type_syrup
        MedicineType.DROPS -> R.string.type_drops
        MedicineType.INHALER -> R.string.type_inhaler
        MedicineType.SPRAY -> R.string.type_spray
        MedicineType.OINTMENT -> R.string.type_ointment
        MedicineType.INJECTION -> R.string.type_injection
    }
}

@StringRes
fun getDoseSlotResId(slot: DoseSlot): Int {
    return when (slot) {
        DoseSlot.MORNING -> R.string.slot_morning
        DoseSlot.NOON -> R.string.slot_noon
        DoseSlot.NIGHT -> R.string.slot_night
        DoseSlot.CUSTOM -> R.string.slot_custom
    }
}

@StringRes
fun getDoseSlotEmojiResId(slot: DoseSlot): Int {
    return when (slot) {
        DoseSlot.MORNING -> R.string.slot_emoji_morning
        DoseSlot.NOON -> R.string.slot_emoji_noon
        DoseSlot.NIGHT -> R.string.slot_emoji_night
        DoseSlot.CUSTOM -> R.string.slot_emoji_custom
    }
}

@StringRes
fun getSlotMedicinesHeaderResId(slot: DoseSlot): Int {
    return when (slot) {
        DoseSlot.MORNING -> R.string.slot_medicines_morning
        DoseSlot.NOON -> R.string.slot_medicines_noon
        DoseSlot.NIGHT -> R.string.slot_medicines_night
        DoseSlot.CUSTOM -> R.string.slot_medicines_custom
    }
}

@StringRes
fun getSlotSwitchedMessageResId(slot: DoseSlot): Int {
    return when (slot) {
        DoseSlot.MORNING -> R.string.msg_slot_switched_morning
        DoseSlot.NOON -> R.string.msg_slot_switched_noon
        DoseSlot.NIGHT -> R.string.msg_slot_switched_night
        DoseSlot.CUSTOM -> R.string.msg_slot_switched_custom
    }
}

@StringRes
fun getFoodRuleResId(rule: FoodRule): Int {
    return when (rule) {
        FoodRule.BEFORE -> R.string.food_before
        FoodRule.AFTER -> R.string.food_after
        FoodRule.WITH -> R.string.food_with
        FoodRule.EMPTY -> R.string.food_empty
        FoodRule.ANY -> R.string.food_any
    }
}

fun isIngestedType(type: MedicineType?): Boolean {
    return when (type) {
        MedicineType.TABLET,
        MedicineType.CAPSULE,
        MedicineType.SYRUP -> true
        MedicineType.INHALER,
        MedicineType.SPRAY,
        MedicineType.INJECTION,
        MedicineType.OINTMENT,
        MedicineType.DROPS,
        null -> false
    }
}

@StringRes
fun getIntakeVariantResId(
    type: MedicineType?,
    @StringRes ingestedResId: Int,
    @StringRes administeredResId: Int
): Int {
    return if (isIngestedType(type)) ingestedResId else administeredResId
}

@StringRes
fun getFoodRuleLabelResId(type: MedicineType?): Int {
    return if (isIngestedType(type)) R.string.rule_consumption else R.string.rule_administration
}

@StringRes
fun getFoodRuleFieldLabelResId(type: MedicineType?): Int {
    return when (getFoodRuleLabelResId(type)) {
        R.string.rule_consumption -> R.string.field_food_rule_ingested
        else -> R.string.field_food_rule_administered
    }
}

@StringRes
fun getDoseAmountLabelResId(type: MedicineType?): Int {
    return getIntakeVariantResId(
        type = type,
        ingestedResId = R.string.field_dose_amount_ingested,
        administeredResId = R.string.field_dose_amount_administered
    )
}

@StringRes
fun getIntervalLabelResId(type: MedicineType?): Int {
    return getIntakeVariantResId(
        type = type,
        ingestedResId = R.string.field_interval_ingested,
        administeredResId = R.string.field_interval_administered
    )
}

@StringRes
fun getCustomIntervalDialogHelperResId(type: MedicineType?): Int {
    return getIntakeVariantResId(
        type = type,
        ingestedResId = R.string.interval_custom_dialog_helper_ingested,
        administeredResId = R.string.interval_custom_dialog_helper_administered
    )
}

@StringRes
fun getDurationLabelResId(type: MedicineType?): Int {
    return getIntakeVariantResId(
        type = type,
        ingestedResId = R.string.field_duration_days_ingested,
        administeredResId = R.string.field_duration_days_administered
    )
}

@StringRes
fun getAsNeededHelperResId(type: MedicineType?): Int {
    return getIntakeVariantResId(
        type = type,
        ingestedResId = R.string.medicine_mode_as_needed_helper_ingested,
        administeredResId = R.string.medicine_mode_as_needed_helper_administered
    )
}

@StringRes
fun getAsNeededInfoResId(type: MedicineType?): Int {
    return getIntakeVariantResId(
        type = type,
        ingestedResId = R.string.as_needed_info_ingested,
        administeredResId = R.string.as_needed_info_administered
    )
}

fun getSelectableDoseUnitsForType(
    type: MedicineType?,
    availableUnits: List<String> = UnitHelper.getDoseUnitsForType(type)
): List<String> {
    return when (type) {
        MedicineType.SYRUP,
        MedicineType.INJECTION,
        MedicineType.DROPS -> availableUnits.distinct()
        MedicineType.TABLET,
        MedicineType.CAPSULE,
        MedicineType.INHALER,
        MedicineType.SPRAY,
        MedicineType.OINTMENT,
        null -> emptyList()
    }
}

@StringRes
fun getUnitResId(unit: String): Int {
    return when (unit) {
        "mg" -> R.string.unit_mg
        "mcg" -> R.string.unit_mcg
        "mg/5mL" -> R.string.unit_mg_5ml
        "mg/mL" -> R.string.unit_mg_ml
        "mcg/puff" -> R.string.unit_mcg_puff
        "mcg/spray" -> R.string.unit_mcg_spray
        "IU/mL" -> R.string.unit_iu_ml
        "%" -> R.string.unit_percent
        "mg/g" -> R.string.unit_mg_g
        "pcs" -> R.string.unit_pcs
        "টি" -> R.string.unit_ti
        "mL" -> R.string.unit_ml
        "tsp" -> R.string.unit_tsp
        "drop" -> R.string.unit_drop
        "puff" -> R.string.unit_puff
        "spray" -> R.string.unit_spray
        "unit" -> R.string.unit_unit
        "application" -> R.string.unit_application
        else -> R.string.unit_mg
    }
}

@StringRes
fun getDoseUnitDisplayResId(type: MedicineType?): Int {
    return when (type) {
        MedicineType.TABLET, MedicineType.CAPSULE -> R.string.unit_ti
        MedicineType.SYRUP, MedicineType.INJECTION -> R.string.unit_ml
        MedicineType.DROPS -> R.string.unit_drop_bn
        MedicineType.INHALER -> R.string.unit_puff
        MedicineType.SPRAY -> R.string.unit_spray
        MedicineType.OINTMENT -> R.string.unit_application_bn
        null -> R.string.unit_ti
    }
}

@StringRes
fun getDoseAmountPlaceholderResId(type: MedicineType?): Int {
    return when (type) {
        MedicineType.TABLET, MedicineType.CAPSULE -> R.string.dose_hint_tablet_capsule
        MedicineType.SYRUP -> R.string.dose_hint_syrup
        MedicineType.DROPS -> R.string.dose_hint_drops
        MedicineType.INHALER -> R.string.dose_hint_inhaler
        MedicineType.SPRAY -> R.string.dose_hint_spray
        MedicineType.OINTMENT -> R.string.dose_hint_ointment
        MedicineType.INJECTION -> R.string.dose_hint_injection
        null -> R.string.dose_hint_example
    }
}

@StringRes
fun getDoseAmountHelperResId(type: MedicineType?): Int {
    return when (type) {
        MedicineType.TABLET, MedicineType.CAPSULE -> R.string.dose_helper_tablet_capsule
        MedicineType.SYRUP -> R.string.dose_helper_syrup
        MedicineType.DROPS -> R.string.dose_helper_drops
        MedicineType.INHALER -> R.string.dose_helper_inhaler
        MedicineType.SPRAY -> R.string.dose_helper_spray
        MedicineType.OINTMENT -> R.string.dose_helper_ointment
        MedicineType.INJECTION -> R.string.dose_helper_injection
        null -> R.string.dose_amount_helper_text
    }
}

@StringRes
fun getStockLabelResId(type: MedicineType?): Int {
    return when (type) {
        MedicineType.TABLET, MedicineType.CAPSULE -> R.string.field_stock_quantity
        MedicineType.SYRUP -> R.string.field_stock_quantity_syrup
        MedicineType.DROPS -> R.string.field_stock_quantity_drops
        MedicineType.INHALER -> R.string.field_stock_quantity_inhaler
        MedicineType.SPRAY -> R.string.field_stock_quantity_spray
        MedicineType.OINTMENT -> R.string.field_stock_quantity_ointment
        MedicineType.INJECTION -> R.string.field_stock_quantity_injection
        null -> R.string.field_stock_quantity
    }
}

@StringRes
fun getStockPlaceholderResId(type: MedicineType?): Int {
    return when (type) {
        MedicineType.TABLET, MedicineType.CAPSULE -> R.string.field_stock_placeholder
        MedicineType.SYRUP -> R.string.field_stock_placeholder_syrup
        MedicineType.DROPS -> R.string.field_stock_placeholder_drops
        MedicineType.INHALER -> R.string.field_stock_placeholder_inhaler
        MedicineType.SPRAY -> R.string.field_stock_placeholder_spray
        MedicineType.OINTMENT -> R.string.field_stock_placeholder_ointment
        MedicineType.INJECTION -> R.string.field_stock_placeholder_injection
        null -> R.string.field_stock_placeholder
    }
}

@StringRes
fun getStockUnitSuffixResId(type: MedicineType?): Int {
    return when (type) {
        MedicineType.TABLET, MedicineType.CAPSULE -> R.string.stock_unit_ti
        MedicineType.SYRUP, MedicineType.INJECTION -> R.string.stock_unit_ml
        MedicineType.DROPS -> R.string.stock_unit_drop
        MedicineType.INHALER -> R.string.stock_unit_puff
        MedicineType.SPRAY -> R.string.stock_unit_spray
        MedicineType.OINTMENT -> R.string.stock_unit_application
        null -> R.string.stock_unit_ti
    }
}

fun isPieceStockType(type: MedicineType?): Boolean {
    return type == null || type == MedicineType.TABLET || type == MedicineType.CAPSULE
}

fun matchesStockUnit(type: MedicineType?, doseUnit: String): Boolean {
    val clean = doseUnit.trim()
    return when (type) {
        null, MedicineType.TABLET, MedicineType.CAPSULE -> clean.equals("pcs", ignoreCase = true) || clean == "টি"
        MedicineType.SYRUP, MedicineType.INJECTION -> clean.equals("mL", ignoreCase = true)
        MedicineType.DROPS -> clean.equals("drop", ignoreCase = true) || clean == "ফোঁটা"
        MedicineType.INHALER -> clean.equals("puff", ignoreCase = true)
        MedicineType.SPRAY -> clean.equals("spray", ignoreCase = true)
        MedicineType.OINTMENT -> clean.equals("application", ignoreCase = true)
    }
}

fun resolveScheduleDoseUnit(
    doseUnit: String,
    medicineType: MedicineType?
): String {
    val clean = doseUnit.trim()
    if (medicineType == null) {
        return clean
    }
    val allowedUnits = UnitHelper.getDoseUnitsForType(medicineType)
    if (clean.isBlank()) {
        return allowedUnits.firstOrNull() ?: ""
    }
    val canonicalMatch = allowedUnits.firstOrNull { it.equals(clean, ignoreCase = true) }
    if (canonicalMatch != null) {
        return canonicalMatch
    }
    if (UnitValidator.isDoseUnitValid(medicineType, clean)) {
        return clean
    }
    return allowedUnits.firstOrNull() ?: clean
}

fun isDraftScheduleIncomplete(
    schedule: DraftSchedule,
    medicineType: MedicineType? = null
): Boolean {
    val effectiveDoseUnit = resolveScheduleDoseUnit(schedule.doseUnit, medicineType)
    return schedule.time.isBlank() ||
        DoseAmountHelper.parseDoseAmount(schedule.doseAmount) == null ||
        effectiveDoseUnit.isBlank() ||
        schedule.foodRule == null
}

@Composable
fun resolveDisplayDoseUnit(
    doseUnit: String,
    medicineType: MedicineType?
): String {
    val clean = resolveScheduleDoseUnit(doseUnit, medicineType)
    return when (clean) {
        "pcs", "টি" -> stringResource(R.string.unit_ti)
        "mL" -> stringResource(R.string.unit_ml)
        "drop" -> stringResource(R.string.unit_drop_bn)
        "puff" -> stringResource(R.string.unit_puff)
        "spray" -> stringResource(R.string.unit_spray)
        "application" -> stringResource(R.string.unit_application_bn)
        "tsp" -> stringResource(R.string.unit_tsp)
        "unit" -> stringResource(R.string.unit_unit)
        "" -> ""
        else -> clean
    }
}

@Composable
fun buildSlotCollapsedSummary(
    schedule: DraftSchedule,
    medicineType: MedicineType?,
    is24Hour: Boolean
): String {
    val slotTitle = stringResource(getDoseSlotResId(schedule.slot))
    val timePart = schedule.time.takeIf { it.isNotBlank() }?.let { rawTime ->
        toBengaliDigits(formatTime(rawTime, is24Hour))
    }
    val parsedAmount = DoseAmountHelper.parseDoseAmount(schedule.doseAmount)
    val unitLabel = resolveDisplayDoseUnit(schedule.doseUnit, medicineType)
    val dosePart = parsedAmount?.let { amount ->
        val amountText = DoseAmountHelper.formatDoseAmount(amount, useBengaliDigits = true)
        if (unitLabel.isNotBlank()) "$amountText $unitLabel" else amountText
    }
    val foodRulePart = schedule.foodRule?.let { rule ->
        stringResource(getFoodRuleResId(rule))
    }

    return listOfNotNull(slotTitle, timePart, dosePart, foodRulePart).joinToString(separator = " • ")
}
