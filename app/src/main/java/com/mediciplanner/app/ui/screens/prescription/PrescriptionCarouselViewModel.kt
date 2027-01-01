package com.mediciplanner.app.ui.screens.prescription

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import com.mediciplanner.app.BuildConfig
import com.mediciplanner.app.R
import com.mediciplanner.app.core.util.AppLanguage
import com.mediciplanner.app.core.util.DoseAmountHelper
import com.mediciplanner.app.core.util.OcrHelper
import com.mediciplanner.app.core.util.OcrParser
import com.mediciplanner.app.core.util.OngoingStockCalculator
import com.mediciplanner.app.core.util.ParsedMedicine
import com.mediciplanner.app.core.util.SlotActivationHelper
import com.mediciplanner.app.core.util.UnitHelper
import com.mediciplanner.app.core.util.slotWindowTimes
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.local.entity.ReminderEntity
import com.mediciplanner.app.data.local.entity.ReminderStatus
import com.mediciplanner.app.data.local.relation.PrescriptionWithMedicines
import com.mediciplanner.app.data.preferences.ThemePreferences
import com.mediciplanner.app.data.repository.ActivePatientRepository
import com.mediciplanner.app.data.repository.OngoingReminderRecalculator
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.data.util.UnitValidator
import com.mediciplanner.app.notification.ReminderScheduler
import com.mediciplanner.app.ui.screens.home.toBengaliDigits
import com.mediciplanner.app.ui.screens.prescription.components.parsePrescriptionDateToLocalDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.abs


enum class PrescriptionSaveType {
    SAVE_NEW,
    EDIT_PRESCRIPTION,
    ADD_MEDICINE,
    EDIT_MEDICINE
}

data class DraftSchedule(
    val slot: DoseSlot,
    val time: String = "08:00",
    val doseAmount: String = "",
    val doseUnit: String = "",
    val isExpanded: Boolean = true,
    val foodRule: FoodRule? = null,
    val isCustomOverride: Boolean = false,
    val id: String = UUID.randomUUID().toString()
) {
    val parsedDoseAmount: Double?
        get() = DoseAmountHelper.parseDoseAmount(doseAmount)
}

data class DraftMedicine(
    val name: String = "",
    val type: MedicineType? = null,
    val strength: String = "",
    val strengthUnit: String = "",
    val schedules: List<DraftSchedule> = emptyList(),
    val commonDoseAmount: String = "",
    val commonDoseUnit: String = "",
    val commonFoodRule: FoodRule? = null,
    val foodRule: FoodRule = FoodRule.AFTER,
    val durationDays: String = "",
    val intervalDays: Int = 1,
    val note: String = "",
    val imagePath: String? = null,
    val lineageId: String? = null,
    val stockCount: Int = 0,
    val isAsNeeded: Boolean = false,
    val isOngoing: Boolean = false,
    val isPerSlotMode: Boolean = false,
    val draftId: String = UUID.randomUUID().toString()
)

data class DraftPrescription(
    val id: String? = null,
    val date: String? = null,
    val doctorName: String = "",
    val location: String = "",
    val medicines: List<DraftMedicine> = emptyList(),
    val prescriptionImagePaths: List<String> = emptyList(),
    val note: String = ""
)

enum class MedicineErrorField {
    NAME,
    TYPE,
    STRENGTH_UNIT,
    SLOTS,
    COMMON_DOSE_AMOUNT,
    COMMON_DOSE_UNIT,
    COMMON_FOOD_RULE,
    SLOT_TIME,
    SLOT_DOSE_AMOUNT,
    SLOT_DOSE_UNIT,
    SLOT_FOOD_RULE,
    DURATION,
    INTERVAL
}

enum class PrescriptionValidationGroupType {
    BASE_INFO,
    MEDICINE_CARD
}

sealed interface PrescriptionValidationTarget {
    data object PrescriptionDate : PrescriptionValidationTarget
    data object EmptyMedicines : PrescriptionValidationTarget
    data class MedicineField(
        val draftId: String,
        val medicineIndex: Int,
        val field: MedicineErrorField,
        val slot: DoseSlot? = null
    ) : PrescriptionValidationTarget
}

data class PrescriptionValidationIssue(
    val id: String,
    val groupType: PrescriptionValidationGroupType,
    val groupKey: String,
    val groupLabel: String,
    val target: PrescriptionValidationTarget,
    val message: String
)

data class PrescriptionValidationGroup(
    val groupType: PrescriptionValidationGroupType,
    val groupKey: String,
    val groupLabel: String,
    val medicineIndex: Int? = null,
    val draftId: String? = null,
    val issues: List<PrescriptionValidationIssue>
)

private fun resolveAppString(
    context: Context?,
    @StringRes resId: Int,
    vararg args: Any
): String {
    if (context != null) {
        return if (args.isEmpty()) {
            context.getString(resId)
        } else {
            context.getString(resId, *args)
        }
    }
    val isEn = AppLanguage.isEnglish()
    val template = when (resId) {
        R.string.slot_morning -> if (isEn) "Morning" else "সকাল"
        R.string.slot_noon -> if (isEn) "Noon" else "দুপুর"
        R.string.slot_night -> if (isEn) "Night" else "রাত"
        R.string.slot_custom -> if (isEn) "Custom" else "কাস্টম"
        R.string.card1_title -> if (isEn) "General information" else "সাধারণ তথ্য"
        R.string.error_date_required -> if (isEn) "Select a date" else "তারিখ সিলেক্ট করুন"
        R.string.error_at_least_one_medicine -> if (isEn) "At least one medicine is required" else "কমপক্ষে একটি ওষুধ যোগ করা আবশ্যক"
        R.string.validation_medicine_group_with_name -> if (isEn) "Medicine %1\$s • %2\$s" else "ওষুধ %1\$s • %2\$s"
        R.string.validation_medicine_group_unnamed -> if (isEn) "Medicine %1\$s" else "ওষুধ %1\$s"
        R.string.validation_common_prefix -> if (isEn) "Same for all slots: %1\$s" else "সব স্লটে একই: %1\$s"
        R.string.validation_slot_prefix -> if (isEn) "%1\$s: %2\$s" else "%1\$s: %2\$s"
        R.string.error_name_required -> if (isEn) "Enter the medicine name and strength" else "ওষুধের নাম ও মাত্রা লিখুন"
        R.string.error_type_required -> if (isEn) "Select the medicine type" else "ওষুধের ধরন নির্বাচন করুন"
        R.string.error_strength_unit_required -> if (isEn) "Select a unit" else "একক নির্বাচন করুন"
        R.string.validation_strength_unit_invalid -> if (isEn) "Select a valid strength unit for this medicine type" else "ওষুধের ধরন অনুযায়ী সঠিক মাত্রার একক নির্বাচন করুন"
        R.string.error_slot_required -> if (isEn) "Select when to take" else "সেবনের সময় সিলেক্ট করুন"
        R.string.error_time_required -> if (isEn) "Please set a time" else "অনুগ্রহ করে সময় নির্ধারণ করুন"
        R.string.error_dose_amount_required -> if (isEn) "Enter the dose amount" else "ডোজ পরিমাণ প্রদান করুন"
        R.string.error_dose_amount_invalid -> if (isEn) "Enter a valid dose amount (e.g. 1, 0.5, 1/2)" else "সঠিক ডোজ পরিমাণ লিখুন (যেমন: 1, 0.5, 1/2)"
        R.string.error_dose_unit_required -> if (isEn) "Select a dose unit" else "ডোজ একক নির্বাচন করুন"
        R.string.food_rule_required -> if (isEn) "Select the food rule" else "খাবারের নিয়ম বাছুন"
        R.string.error_duration_required -> if (isEn) "Enter the duration" else "মেয়াদ প্রদান করুন"
        R.string.error_interval_greater_than_duration -> if (isEn) "The interval cannot be longer than the duration" else "মেয়াদের চেয়ে বেশি বিরতি দেয়া যাবে না"
        R.string.validation_error_date_please_select -> if (isEn) "Please select a date" else "অনুগ্রহ করে তারিখ সিলেক্ট করুন"
        R.string.validation_error_name_please_enter -> if (isEn) "Please enter the medicine name" else "অনুগ্রহ করে ওষুধের নাম লিখুন"
        R.string.validation_error_type_please_select -> if (isEn) "Please select the medicine type" else "অনুগ্রহ করে ওষুধের ধরন সিলেক্ট করুন"
        R.string.validation_error_strength_unit_please_select -> if (isEn) "Please select the strength unit" else "অনুগ্রহ করে মাত্রার একক সিলেক্ট করুন"
        R.string.validation_error_slot_please_select -> if (isEn) "Please select when to take" else "অনুগ্রহ করে সেবনের সময় সিলেক্ট করুন"
        R.string.validation_error_dose_amount_please_enter -> if (isEn) "Please enter the dose amount" else "অনুগ্রহ করে ডোজের পরিমাণ লিখুন"
        R.string.validation_error_dose_unit_please_select -> if (isEn) "Please select the dose unit" else "অনুগ্রহ করে ডোজের একক সিলেক্ট করুন"
        R.string.validation_error_duration_please_enter -> if (isEn) "Please enter the duration (number of days)" else "অনুগ্রহ করে ওষুধ সেবনের মেয়াদ (কত দিন) লিখুন"
        R.string.ocr_scan_error -> if (isEn) "Could not scan text" else "টেক্সট স্ক্যান করতে সমস্যা হয়েছে"
        R.string.ocr_no_text_found -> if (isEn) "No text was found in the image" else "ছবিতে কোনো টেক্সট পাওয়া যায়নি"
        R.string.ocr_no_medicines_detected -> if (isEn) "No medicines could be detected from the text" else "টেক্সট থেকে কোনো ওষুধ শনাক্ত করা যায়নি"
        R.string.ocr_review_empty_error -> if (isEn) "Enter at least one medicine name" else "কমপক্ষে একটি ওষুধের নাম লিখুন"
        R.string.ocr_review_food_rule_missing_error -> if (isEn) "Please select the food rule for every medicine." else "অনুগ্রহ করে সব ওষুধের খাবারের নিয়ম নির্বাচন করুন।"
        R.string.prescription_no_changes -> if (isEn) "No changes were made" else "কোনো পরিবর্তন করা হয়নি"
        R.string.error_database_save -> if (isEn) "There was an error saving to the database" else "ডাটাবেজ সংরক্ষণে ত্রুটি হয়েছে"
        R.string.error_schedule_required_for_medicine -> if (isEn) "Add at least one schedule for '%1\$s'" else "'%1\$s' ওষুধের জন্য কমপক্ষে একটি সেবনের সময়সূচি যোগ করুন"
        R.string.error_schedule_required_generic -> if (isEn) "Add at least one schedule for every medicine" else "প্রতিটি ওষুধের জন্য কমপক্ষে একটি সেবনের সময়সূচি যোগ করুন"
        R.string.error_invalid_strength_unit_with_allowed -> if (isEn) "Strength unit '%2\$s' is not valid for %1\$s. Allowed units: %3\$s" else "ওষুধের ধরন %1\$s-এর জন্য মাত্রার একক '%2\$s' সঠিক নয়। অনুমোদিত একক: %3\$s"
        R.string.error_invalid_strength_unit -> if (isEn) "Strength unit '%2\$s' is not valid for %1\$s" else "ওষুধের ধরন %1\$s-এর জন্য মাত্রার একক '%2\$s' সঠিক নয়"
        R.string.error_invalid_dose_unit_with_allowed -> if (isEn) "Dose unit '%2\$s' is not valid for %1\$s. Allowed units: %3\$s" else "ওষুধের ধরন %1\$s-এর জন্য ডোজের একক '%2\$s' সঠিক নয়। অনুমোদিত একক: %3\$s"
        R.string.error_invalid_dose_unit -> if (isEn) "Dose unit '%2\$s' is not valid for %1\$s" else "ওষুধের ধরন %1\$s-এর জন্য ডোজের একক '%2\$s' সঠিক নয়"
        R.string.error_validation_generic_detail -> if (isEn) "Validation error: %1\$s" else "তথ্য যাচাইয়ে সমস্যা হয়েছে: %1\$s"
        R.string.total_summary_pcs -> if (isEn) "Total needed: %1\$s pcs" else "মোট ওষুধ লাগবে: %1\$s টি"
        R.string.total_summary_ml -> if (isEn) "Approx.: %1\$s mL" else "আনুমানিক: %1\$s mL"
        R.string.total_summary_puff -> if (isEn) "Total: %1\$s puff" else "মোট: %1\$s puff"
        R.string.total_summary_spray -> if (isEn) "Total: %1\$s spray" else "মোট: %1\$s spray"
        R.string.total_summary_drop -> if (isEn) "Approx.: %1\$s drops" else "প্রায়: %1\$s ফোঁটা"
        R.string.total_summary_unit -> if (isEn) "Total: %1\$s unit" else "মোট: %1\$s unit"
        R.string.total_summary_application -> if (isEn) "Total: %1\$s application" else "মোট: %1\$s application"
        R.string.type_tablet -> if (isEn) "Tablet" else "ট্যাবলেট"
        R.string.type_capsule -> if (isEn) "Capsule" else "ক্যাপসুল"
        R.string.type_syrup -> if (isEn) "Syrup" else "সিরাপ"
        R.string.type_drops -> if (isEn) "Drops" else "ড্রপস"
        R.string.type_inhaler -> if (isEn) "Inhaler" else "ইনহেলার"
        R.string.type_spray -> if (isEn) "Spray" else "স্প্রে"
        R.string.type_ointment -> if (isEn) "Ointment" else "মলম"
        R.string.type_injection -> if (isEn) "Injection" else "ইনজেকশন"
        R.string.unit_ti -> if (isEn) "pcs" else "টি"
        else -> ""
    }
    return if (args.isEmpty()) {
        template
    } else {
        String.format(if (isEn) Locale.US else Locale.forLanguageTag("bn"), template, *args)
    }
}

private fun doseSlotToBengaliLabel(slot: DoseSlot, context: Context? = null): String = when (slot) {
    DoseSlot.MORNING -> resolveAppString(context, R.string.slot_morning)
    DoseSlot.NOON -> resolveAppString(context, R.string.slot_noon)
    DoseSlot.NIGHT -> resolveAppString(context, R.string.slot_night)
    DoseSlot.CUSTOM -> resolveAppString(context, R.string.slot_custom)
}

/**
 * Pure validation helper returning all active blocking issues across base prescription info,
 * empty medicine list, and every medicine card / schedule slot, ordered consistently.
 */
fun validatePrescriptionDraft(
    draft: DraftPrescription,
    context: Context? = null
): List<PrescriptionValidationIssue> {
    val issues = mutableListOf<PrescriptionValidationIssue>()
    val baseGroupKey = "base_info"
    val baseGroupLabel = resolveAppString(context, R.string.card1_title)

    if (draft.date.isNullOrBlank()) {
        issues += PrescriptionValidationIssue(
            id = "prescription_date",
            groupType = PrescriptionValidationGroupType.BASE_INFO,
            groupKey = baseGroupKey,
            groupLabel = baseGroupLabel,
            target = PrescriptionValidationTarget.PrescriptionDate,
            message = resolveAppString(context, R.string.error_date_required)
        )
    }

    if (draft.medicines.isEmpty()) {
        issues += PrescriptionValidationIssue(
            id = "empty_medicines",
            groupType = PrescriptionValidationGroupType.BASE_INFO,
            groupKey = baseGroupKey,
            groupLabel = baseGroupLabel,
            target = PrescriptionValidationTarget.EmptyMedicines,
            message = resolveAppString(context, R.string.error_at_least_one_medicine)
        )
        return issues
    }

    draft.medicines.forEachIndexed { index, med ->
        val cardNumberLabel = toBengaliDigits((index + 1).toString())
        val trimmedName = med.name.trim()
        val groupKey = "medicine_${med.draftId}"
        val groupLabel = if (trimmedName.isNotBlank()) {
            resolveAppString(context, R.string.validation_medicine_group_with_name, cardNumberLabel, trimmedName)
        } else {
            resolveAppString(context, R.string.validation_medicine_group_unnamed, cardNumberLabel)
        }

        fun addMedIssue(
            field: MedicineErrorField,
            message: String,
            slot: DoseSlot? = null
        ) {
            val slotSuffix = slot?.let { "_${it.name.lowercase()}" }.orEmpty()
            issues += PrescriptionValidationIssue(
                id = "med_${med.draftId}_${field.name.lowercase()}$slotSuffix",
                groupType = PrescriptionValidationGroupType.MEDICINE_CARD,
                groupKey = groupKey,
                groupLabel = groupLabel,
                target = PrescriptionValidationTarget.MedicineField(
                    draftId = med.draftId,
                    medicineIndex = index,
                    field = field,
                    slot = slot
                ),
                message = message
            )
        }

        if (med.name.isBlank()) {
            addMedIssue(MedicineErrorField.NAME, resolveAppString(context, R.string.error_name_required))
        }
        if (med.type == null) {
            addMedIssue(MedicineErrorField.TYPE, resolveAppString(context, R.string.error_type_required))
        }

        val availableStrengthUnits = UnitHelper.getStrengthUnitsForType(med.type)
        val isStrengthUnitMissing = med.strength.isNotBlank() &&
            availableStrengthUnits.isNotEmpty() &&
            med.strengthUnit.isBlank()
        val isStrengthUnitInvalid = med.type != null &&
            med.strengthUnit.isNotBlank() &&
            !UnitValidator.isStrengthUnitValid(med.type, med.strengthUnit)

        if (isStrengthUnitMissing) {
            addMedIssue(MedicineErrorField.STRENGTH_UNIT, resolveAppString(context, R.string.error_strength_unit_required))
        } else if (isStrengthUnitInvalid) {
            addMedIssue(MedicineErrorField.STRENGTH_UNIT, resolveAppString(context, R.string.validation_strength_unit_invalid))
        }

        if (!med.isAsNeeded) {
            if (med.schedules.isEmpty()) {
                addMedIssue(MedicineErrorField.SLOTS, resolveAppString(context, R.string.error_slot_required))
            } else {
                val hasInheritedSchedules = med.schedules.any { !it.isCustomOverride }
                if (hasInheritedSchedules) {
                    if (med.commonDoseAmount.isBlank()) {
                        addMedIssue(
                            field = MedicineErrorField.COMMON_DOSE_AMOUNT,
                            message = resolveAppString(
                                context,
                                R.string.validation_common_prefix,
                                resolveAppString(context, R.string.error_dose_amount_required)
                            )
                        )
                    } else if (DoseAmountHelper.parseDoseAmount(med.commonDoseAmount) == null) {
                        addMedIssue(
                            field = MedicineErrorField.COMMON_DOSE_AMOUNT,
                            message = resolveAppString(
                                context,
                                R.string.validation_common_prefix,
                                resolveAppString(context, R.string.error_dose_amount_invalid)
                            )
                        )
                    }
                    if (resolveScheduleDoseUnit(med.commonDoseUnit, med.type).isBlank()) {
                        addMedIssue(
                            field = MedicineErrorField.COMMON_DOSE_UNIT,
                            message = resolveAppString(
                                context,
                                R.string.validation_common_prefix,
                                resolveAppString(context, R.string.error_dose_unit_required)
                            )
                        )
                    }
                    if (med.commonFoodRule == null) {
                        addMedIssue(
                            field = MedicineErrorField.COMMON_FOOD_RULE,
                            message = resolveAppString(
                                context,
                                R.string.validation_common_prefix,
                                resolveAppString(context, R.string.food_rule_required)
                            )
                        )
                    }
                }

                med.schedules.forEach { sched ->
                    val slotLabel = doseSlotToBengaliLabel(sched.slot, context)
                    if (sched.time.isBlank()) {
                        addMedIssue(
                            field = MedicineErrorField.SLOT_TIME,
                            message = resolveAppString(
                                context,
                                R.string.validation_slot_prefix,
                                slotLabel,
                                resolveAppString(context, R.string.error_time_required)
                            ),
                            slot = sched.slot
                        )
                    }
                    if (sched.isCustomOverride) {
                        if (sched.doseAmount.isBlank()) {
                            addMedIssue(
                                field = MedicineErrorField.SLOT_DOSE_AMOUNT,
                                message = resolveAppString(
                                    context,
                                    R.string.validation_slot_prefix,
                                    slotLabel,
                                    resolveAppString(context, R.string.error_dose_amount_required)
                                ),
                                slot = sched.slot
                            )
                        } else if (DoseAmountHelper.parseDoseAmount(sched.doseAmount) == null) {
                            addMedIssue(
                                field = MedicineErrorField.SLOT_DOSE_AMOUNT,
                                message = resolveAppString(
                                    context,
                                    R.string.validation_slot_prefix,
                                    slotLabel,
                                    resolveAppString(context, R.string.error_dose_amount_invalid)
                                ),
                                slot = sched.slot
                            )
                        }
                        if (resolveScheduleDoseUnit(sched.doseUnit, med.type).isBlank()) {
                            addMedIssue(
                                field = MedicineErrorField.SLOT_DOSE_UNIT,
                                message = resolveAppString(
                                    context,
                                    R.string.validation_slot_prefix,
                                    slotLabel,
                                    resolveAppString(context, R.string.error_dose_unit_required)
                                ),
                                slot = sched.slot
                            )
                        }
                        if (sched.foodRule == null) {
                            addMedIssue(
                                field = MedicineErrorField.SLOT_FOOD_RULE,
                                message = resolveAppString(
                                    context,
                                    R.string.validation_slot_prefix,
                                    slotLabel,
                                    resolveAppString(context, R.string.food_rule_required)
                                ),
                                slot = sched.slot
                            )
                        }
                    }
                }
            }

            if (!med.isOngoing) {
                val parsedDuration = med.durationDays.toIntOrNull()
                if (parsedDuration == null || parsedDuration < 1) {
                    addMedIssue(MedicineErrorField.DURATION, resolveAppString(context, R.string.error_duration_required))
                } else if (maxOf(1, med.intervalDays) > parsedDuration) {
                    addMedIssue(MedicineErrorField.INTERVAL, resolveAppString(context, R.string.error_interval_greater_than_duration))
                }
            }
        }
    }

    return issues
}

fun groupPrescriptionValidationIssues(
    issues: List<PrescriptionValidationIssue>
): List<PrescriptionValidationGroup> {
    if (issues.isEmpty()) return emptyList()
    return issues.groupBy { it.groupKey }.values.map { groupIssues ->
        val first = groupIssues.first()
        val firstMedTarget = first.target as? PrescriptionValidationTarget.MedicineField
        PrescriptionValidationGroup(
            groupType = first.groupType,
            groupKey = first.groupKey,
            groupLabel = first.groupLabel,
            medicineIndex = firstMedTarget?.medicineIndex,
            draftId = firstMedTarget?.draftId,
            issues = groupIssues
        )
    }
}

fun validatePrescriptionDraftGrouped(
    draft: DraftPrescription,
    context: Context? = null
): List<PrescriptionValidationGroup> {
    return groupPrescriptionValidationIssues(validatePrescriptionDraft(draft, context))
}

/**
 * Pure helper mirroring common dosing fields onto every non-overridden schedule while
 * keeping overridden schedules independent (only ensuring their doseUnit stays synced to med.type).
 */
fun syncCommonDosing(med: DraftMedicine): DraftMedicine {
    if (med.isAsNeeded) return med
    val effectiveCommonUnit = resolveScheduleDoseUnit(med.commonDoseUnit, med.type)
    val updatedSchedules = med.schedules.map { sched ->
        if (sched.isCustomOverride) {
            val resolvedSlotUnit = resolveScheduleDoseUnit(sched.doseUnit, med.type)
            if (resolvedSlotUnit == sched.doseUnit) sched else sched.copy(doseUnit = resolvedSlotUnit)
        } else {
            if (
                sched.doseAmount == med.commonDoseAmount &&
                sched.doseUnit == effectiveCommonUnit &&
                sched.foodRule == med.commonFoodRule
            ) {
                sched
            } else {
                sched.copy(
                    doseAmount = med.commonDoseAmount,
                    doseUnit = effectiveCommonUnit,
                    foodRule = med.commonFoodRule
                )
            }
        }
    }
    return if (effectiveCommonUnit == med.commonDoseUnit && updatedSchedules == med.schedules) {
        med
    } else {
        med.copy(
            commonDoseUnit = effectiveCommonUnit,
            schedules = updatedSchedules
        )
    }
}

/**
 * Pure helper populating common dosing defaults from a medicine's schedules using majority
 * voting (ties broken by first appearance). Schedules whose dosing differs from the winning
 * tuple are marked with isCustomOverride = true. Preserves isExpanded flags and null foodRule.
 */
fun deriveCommonDosingFromSchedules(med: DraftMedicine): DraftMedicine {
    if (med.isAsNeeded) {
        return med.copy(
            commonDoseAmount = "",
            commonDoseUnit = "",
            commonFoodRule = null
        )
    }
    if (med.schedules.isEmpty()) {
        val resolvedCommonUnit = resolveScheduleDoseUnit(med.commonDoseUnit, med.type)
        return if (resolvedCommonUnit == med.commonDoseUnit) med else med.copy(commonDoseUnit = resolvedCommonUnit)
    }

    val tuples = med.schedules.map { sched ->
        Triple(
            sched.doseAmount.trim(),
            resolveScheduleDoseUnit(sched.doseUnit, med.type),
            sched.foodRule
        )
    }
    val counts = LinkedHashMap<Triple<String, String, FoodRule?>, Int>()
    for (tuple in tuples) {
        counts[tuple] = (counts[tuple] ?: 0) + 1
    }
    val winningTuple = counts.entries.maxByOrNull { it.value }!!.key

    val updatedSchedules = med.schedules.mapIndexed { idx, sched ->
        val tuple = tuples[idx]
        sched.copy(
            doseAmount = tuple.first,
            doseUnit = tuple.second,
            isCustomOverride = tuple != winningTuple
        )
    }

    return med.copy(
        commonDoseAmount = winningTuple.first,
        commonDoseUnit = winningTuple.second,
        commonFoodRule = winningTuple.third,
        schedules = updatedSchedules
    )
}

fun computeTotalMedicineQuantity(
    duration: Int,
    interval: Int,
    schedules: List<DraftSchedule>
): Pair<Double, String>? {
    return computeTotalMedicineQuantityFromPairs(
        duration = duration,
        interval = interval,
        amountsWithUnits = schedules.map { sched ->
            (DoseAmountHelper.parseDoseAmount(sched.doseAmount) ?: 0.0) to sched.doseUnit
        }
    )
}

fun computeTotalMedicineQuantity(
    medicine: MedicineEntity,
    schedules: List<DoseScheduleEntity>
): Pair<Double, String>? {
    if (medicine.isAsNeeded) return null
    val duration = medicine.durationDays ?: return null
    return computeTotalMedicineQuantityFromPairs(
        duration = duration,
        interval = medicine.intervalDays,
        amountsWithUnits = schedules.map { sched ->
            sched.doseAmount to sched.doseUnit
        }
    )
}

private fun computeTotalMedicineQuantityFromPairs(
    duration: Int,
    interval: Int,
    amountsWithUnits: List<Pair<Double, String>>
): Pair<Double, String>? {
    if (duration <= 0 || amountsWithUnits.isEmpty()) return null
    val safeInterval = maxOf(1, interval)
    val activeDays = (0 until duration).count { dayOffset -> dayOffset % safeInterval == 0 }
    if (activeDays <= 0) return null

    val primaryUnit = amountsWithUnits.firstOrNull { it.second.isNotBlank() }?.second?.trim() ?: return null

    val perDayTotal = when (primaryUnit) {
        "mL", "tsp" -> amountsWithUnits.sumOf { (amt, unit) ->
            UnitHelper.toStockQuantity(amt, unit)
        }
        else -> amountsWithUnits.sumOf { (amt, _) -> amt }
    }
    val resolvedUnit = if (primaryUnit == "tsp") "mL" else primaryUnit

    val totalQuantity = activeDays * perDayTotal
    if (totalQuantity <= 0.0) return null

    return totalQuantity to resolvedUnit
}

fun computeRemainingMedicineQuantity(
    medicine: MedicineEntity,
    schedules: List<DoseScheduleEntity>,
    prescriptionDate: LocalDate,
    referenceDate: LocalDate = LocalDate.now(),
    alreadyTakenTodayQuantity: Double = 0.0
): Pair<Double, String>? {
    if (medicine.isAsNeeded) return null
    val duration = medicine.durationDays ?: return null
    if (duration <= 0 || schedules.isEmpty()) return null
    val safeInterval = maxOf(1, medicine.intervalDays)
    val endDate = prescriptionDate.plusDays((duration - 1).toLong())
    val startDate = if (referenceDate.isAfter(prescriptionDate)) referenceDate else prescriptionDate
    if (startDate.isAfter(endDate)) return null

    val remainingActiveDays = generateSequence(startDate) { it.plusDays(1) }
        .takeWhile { !it.isAfter(endDate) }
        .count { date ->
            val offset = java.time.temporal.ChronoUnit.DAYS.between(prescriptionDate, date)
            offset >= 0 && offset % safeInterval == 0L
        }
    if (remainingActiveDays <= 0) return null

    val totalRemaining = computeTotalMedicineQuantityFromPairs(
        duration = remainingActiveDays,
        interval = 1,
        amountsWithUnits = schedules.map { it.doseAmount to it.doseUnit }
    ) ?: return null

    val netRemaining = (totalRemaining.first - alreadyTakenTodayQuantity).coerceAtLeast(0.0)
    return netRemaining to totalRemaining.second
}

fun computeTotalMedicineSummary(
    duration: Int,
    interval: Int,
    schedules: List<DraftSchedule>,
    context: Context? = null
): String {
    val (totalQuantity, primaryUnit) = computeTotalMedicineQuantity(duration, interval, schedules)
        ?: return ""

    val formattedQuantity = if (totalQuantity % 1.0 == 0.0) {
        totalQuantity.toLong().toString()
    } else {
        BigDecimal.valueOf(totalQuantity)
            .setScale(2, RoundingMode.HALF_UP)
            .stripTrailingZeros()
            .toPlainString()
    }

    return when (primaryUnit) {
        "pcs", "টি" -> resolveAppString(context, R.string.total_summary_pcs, formattedQuantity)
        "mL", "tsp" -> resolveAppString(context, R.string.total_summary_ml, formattedQuantity)
        "puff" -> resolveAppString(context, R.string.total_summary_puff, formattedQuantity)
        "spray" -> resolveAppString(context, R.string.total_summary_spray, formattedQuantity)
        "drop" -> resolveAppString(context, R.string.total_summary_drop, formattedQuantity)
        "unit" -> resolveAppString(context, R.string.total_summary_unit, formattedQuantity)
        "application" -> resolveAppString(context, R.string.total_summary_application, formattedQuantity)
        else -> ""
    }
}

/**
 * Compares the original prescription (and its medicines and schedules) from the database
 * with the DraftPrescription to determine if any changes were made.
 * Returns true if changes exist, false if identical.
 */
fun hasPrescriptionChanged(
    original: PrescriptionWithMedicines,
    draft: DraftPrescription
): Boolean {
    val origPres = original.prescription

    // 1. Compare Date (normalize ISO & Bengali dates consistently)
    fun normalizeDate(raw: String?): String {
        val trimmed = raw.orEmpty().trim()
        val parsed = parsePrescriptionDateToLocalDate(trimmed)
        if (parsed != null) {
            return parsed.format(DateTimeFormatter.ISO_LOCAL_DATE)
        }
        return if (trimmed.length >= 10 && trimmed[4] == '-' && trimmed[7] == '-') {
            trimmed.take(10)
        } else {
            trimmed
        }
    }
    val origDate = normalizeDate(origPres.date)
    val draftDate = normalizeDate(draft.date)
    if (origDate != draftDate) return true

    // 2. Compare Doctor Name
    val origDoctor = origPres.doctorName.orEmpty().trim()
    val draftDoctor = draft.doctorName.trim()
    if (origDoctor != draftDoctor) return true

    // 3. Compare Location
    val origLocation = origPres.location.orEmpty().trim()
    val draftLocation = draft.location.trim()
    if (origLocation != draftLocation) return true

    // 4. Compare Prescription Note
    val origPresNote = origPres.note.orEmpty().trim()
    val draftPresNote = draft.note.trim()
    if (origPresNote != draftPresNote) return true

    // 5. Compare Prescription Image Paths
    if (origPres.prescriptionImagePaths != draft.prescriptionImagePaths) return true

    // 5. Compare Medicines
    val origMeds = original.medicines
    val draftMeds = draft.medicines

    if (origMeds.size != draftMeds.size) return true

    for (i in origMeds.indices) {
        val origMedWithSched = origMeds[i]
        val origMed = origMedWithSched.medicine
        val draftMed = draftMeds[i]

        // As-needed flag
        if (origMed.isAsNeeded != draftMed.isAsNeeded) return true

        // Ongoing flag (ongoing = durationDays == null && !isAsNeeded)
        val origOngoing = !origMed.isAsNeeded && origMed.durationDays == null
        val draftOngoing = !draftMed.isAsNeeded && draftMed.isOngoing
        if (origOngoing != draftOngoing) return true

        // Name
        if (origMed.name.trim() != draftMed.name.trim()) return true

        // Type
        if (origMed.type != draftMed.type) return true

        // Strength
        val origStrength = origMed.strength
        val draftStrength = draftMed.strength.toDoubleOrNull()
        if (origStrength != draftStrength) return true

        // Strength Unit
        val origStrengthUnit = origMed.strengthUnit.orEmpty().trim()
        val draftStrengthUnit = draftMed.strengthUnit.trim()
        if (origStrengthUnit != draftStrengthUnit) return true

        // Food Rule: ignore stale foodRule on PRN medicines; otherwise compare medicine-level
        // foodRule (updateCommonFoodRuleAt only updates draftMed.foodRule when at least one slot
        // inherits common defaults, so all-overridden commonFoodRule edits stay clean).
        if (!draftMed.isAsNeeded) {
            if (origMed.foodRule != draftMed.foodRule) return true
        }

        // Duration Days
        val origDuration = origMed.durationDays
        val draftDuration = if (draftMed.isAsNeeded || draftMed.isOngoing) null else draftMed.durationDays.toIntOrNull()
        if (origDuration != draftDuration) return true

        // Interval Days
        val origInterval = maxOf(1, origMed.intervalDays)
        val draftInterval = maxOf(1, draftMed.intervalDays)
        if (origInterval != draftInterval) return true

        // Note
        val origNote = origMed.note.orEmpty().trim()
        val draftNote = draftMed.note.trim()
        if (origNote != draftNote) return true

        // Medicine Image Path
        val origImg = origMed.imagePath.orEmpty().trim()
        val draftImg = draftMed.imagePath.orEmpty().trim()
        if (origImg != draftImg) return true

        // Stock Count
        if (origMed.stockCount != draftMed.stockCount) return true

        // Dose Schedules
        val origScheds = origMedWithSched.doseSchedules.map { it.doseSchedule }
            .sortedWith(compareBy({ it.slot.name }, { it.time }))
        val draftScheds = draftMed.schedules
            .sortedWith(compareBy({ it.slot.name }, { it.time }))

        if (origScheds.size != draftScheds.size) return true

        for (j in origScheds.indices) {
            val os = origScheds[j]
            val ds = draftScheds[j]

            if (os.slot != ds.slot) return true
            if (os.time.trim() != ds.time.trim()) return true

            val osAmt = os.doseAmount
            val dsAmt = DoseAmountHelper.parseDoseAmount(ds.doseAmount)
            if (dsAmt == null || abs(osAmt - dsAmt) > 1e-6) return true

            if (os.doseUnit.trim() != ds.doseUnit.trim()) return true
            if ((os.foodRuleOverride ?: os.foodRule) != ds.foodRule) return true
        }
    }

    return false
}

private class SavedMutableStateFlow<T>(
    private val backing: MutableStateFlow<T>,
    private val onPersist: (T) -> Unit
) {
    var value: T
        get() = backing.value
        set(newValue) {
            synchronized(this) {
                backing.value = newValue
                onPersist(newValue)
            }
        }

    fun update(transform: (T) -> T) {
        synchronized(this) {
            val newValue = transform(backing.value)
            backing.value = newValue
            onPersist(newValue)
        }
    }

    fun restoreWithoutPersist(restored: T) {
        synchronized(this) {
            backing.value = restored
        }
    }

    fun asStateFlow(): StateFlow<T> = backing.asStateFlow()
}

class PrescriptionCarouselViewModel(
    private val prescriptionRepository: PrescriptionRepository,
    private val reminderRepository: ReminderRepository? = null,
    private val reminderScheduler: ReminderScheduler? = null,
    private val themePreferences: ThemePreferences? = null,
    private val ocrHelper: OcrHelper? = null,
    private val activePatientRepository: ActivePatientRepository? = null,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
    private val filesDir: File? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val appContext: Context? = null
) : ViewModel() {

    private fun str(@StringRes resId: Int, vararg args: Any): String =
        resolveAppString(appContext, resId, *args)

    companion object {
        const val KEY_DRAFT_PRESCRIPTION = "draft_prescription_json"
        const val KEY_DRAFT_MEDICINE = "draft_medicine_json"
        const val KEY_SELECTED_MEDICINE_INDEX = "selected_medicine_index"
        const val KEY_EXTRACTED_TEXT = "extracted_text"
        const val KEY_PARSED_MEDICINES = "parsed_medicines_json"
        const val KEY_REVIEW_MEDICINES = "review_medicines_json"
        const val KEY_SHOW_OCR_REVIEW = "show_ocr_review"
        const val KEY_PENDING_OCR_IMAGE_URI = "pending_ocr_image_uri"
    }

    private val gson = Gson()
    private val parsedMedicineListType = object : TypeToken<List<ParsedMedicine>>() {}.type

    val timeFormat: StateFlow<String> = (themePreferences?.timeFormatFlow ?: flowOf(ThemePreferences.TIME_FORMAT_12H))
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = ThemePreferences.TIME_FORMAT_12H
        )

    private val _editingPrescription = MutableStateFlow<PrescriptionEntity?>(null)
    val editingPrescription: StateFlow<PrescriptionEntity?> = _editingPrescription.asStateFlow()

    private val _editingPrescriptionId = MutableStateFlow<String?>(null)
    val editingPrescriptionId: StateFlow<String?> = _editingPrescriptionId.asStateFlow()

    private val _editingParentId = MutableStateFlow<String?>(null)
    val editingParentId: StateFlow<String?> = _editingParentId.asStateFlow()

    private val _editingMedicineId = MutableStateFlow<String?>(null)
    val editingMedicineId: StateFlow<String?> = _editingMedicineId.asStateFlow()

    private val _initialPage = MutableStateFlow(0)
    val initialPage: StateFlow<Int> = _initialPage.asStateFlow()

    private val _draftPrescription = SavedMutableStateFlow(
        MutableStateFlow(DraftPrescription())
    ) { draft ->
        savedStateHandle[KEY_DRAFT_PRESCRIPTION] = gson.toJson(draft)
    }
    val draftPrescription: StateFlow<DraftPrescription> = _draftPrescription.asStateFlow()

    private val _draftMedicine = SavedMutableStateFlow(
        MutableStateFlow(DraftMedicine())
    ) { med ->
        savedStateHandle[KEY_DRAFT_MEDICINE] = gson.toJson(med)
    }
    val draftMedicine: StateFlow<DraftMedicine> = _draftMedicine.asStateFlow()

    private val _selectedMedicineIndex = SavedMutableStateFlow(
        MutableStateFlow<Int?>(null)
    ) { idx ->
        if (idx == null) {
            savedStateHandle.remove<Int>(KEY_SELECTED_MEDICINE_INDEX)
        } else {
            savedStateHandle[KEY_SELECTED_MEDICINE_INDEX] = idx
        }
    }
    val selectedMedicineIndex: StateFlow<Int?> = _selectedMedicineIndex.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _saveError = MutableStateFlow<String?>(null)
    val saveError: StateFlow<String?> = _saveError.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _intervalError = MutableStateFlow<String?>(null)
    val intervalError: StateFlow<String?> = _intervalError.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _saveMode = MutableStateFlow(PrescriptionSaveType.SAVE_NEW)
    val saveMode: StateFlow<PrescriptionSaveType> = _saveMode.asStateFlow()

    private val _pendingOcrImageUri = SavedMutableStateFlow(
        MutableStateFlow<Uri?>(null)
    ) { uri ->
        if (uri == null) {
            savedStateHandle.remove<String>(KEY_PENDING_OCR_IMAGE_URI)
        } else {
            savedStateHandle[KEY_PENDING_OCR_IMAGE_URI] = uri.toString()
        }
    }
    val pendingOcrImageUri: StateFlow<Uri?> = _pendingOcrImageUri.asStateFlow()

    private val _extractedText = SavedMutableStateFlow(
        MutableStateFlow("")
    ) { text ->
        savedStateHandle[KEY_EXTRACTED_TEXT] = text
    }
    val extractedText: StateFlow<String> = _extractedText.asStateFlow()

    private val _isScanningOcr = MutableStateFlow(false)
    val isScanningOcr: StateFlow<Boolean> = _isScanningOcr.asStateFlow()

    private val _parsedMedicines = SavedMutableStateFlow(
        MutableStateFlow<List<ParsedMedicine>>(emptyList())
    ) { list ->
        savedStateHandle[KEY_PARSED_MEDICINES] = gson.toJson(list)
    }
    val parsedMedicines: StateFlow<List<ParsedMedicine>> = _parsedMedicines.asStateFlow()

    private val _showOcrReview = SavedMutableStateFlow(
        MutableStateFlow(false)
    ) { show ->
        savedStateHandle[KEY_SHOW_OCR_REVIEW] = show
    }
    val showOcrReview: StateFlow<Boolean> = _showOcrReview.asStateFlow()

    private val _reviewMedicines = SavedMutableStateFlow(
        MutableStateFlow<List<ParsedMedicine>>(emptyList())
    ) { list ->
        savedStateHandle[KEY_REVIEW_MEDICINES] = gson.toJson(list)
    }
    val reviewMedicines: StateFlow<List<ParsedMedicine>> = _reviewMedicines.asStateFlow()

    private val _ocrReviewErrorRes = MutableStateFlow<Int?>(null)
    val ocrReviewErrorRes: StateFlow<Int?> = _ocrReviewErrorRes.asStateFlow()

    private val _ocrNotScannableScrollEvent = MutableStateFlow(0L)
    val ocrNotScannableScrollEvent: StateFlow<Long> = _ocrNotScannableScrollEvent.asStateFlow()

    init {
        restoreDraftFromSavedStateHandle()
        cleanupOrphanedPrescriptionImages()
    }

    private fun restoreDraftFromSavedStateHandle() {
        val rawPrescriptionJson = savedStateHandle.get<String>(KEY_DRAFT_PRESCRIPTION)
            ?.takeIf { it.isNotBlank() }
        val rawPrescriptionObj = rawPrescriptionJson?.let { json ->
            runCatching { JsonParser.parseString(json).takeIf { it.isJsonObject }?.asJsonObject }.getOrNull()
        }
        val restoredPrescription = rawPrescriptionJson
            ?.let { json -> runCatching { gson.fromJson(json, DraftPrescription::class.java) }.getOrNull() }
            ?: DraftPrescription()

        val rawMedicineJson = savedStateHandle.get<String>(KEY_DRAFT_MEDICINE)
            ?.takeIf { it.isNotBlank() }
        val rawMedicineObj = rawMedicineJson?.let { json ->
            runCatching { JsonParser.parseString(json).takeIf { it.isJsonObject }?.asJsonObject }.getOrNull()
        }
        val restoredMedicine = rawMedicineJson
            ?.let { json -> runCatching { gson.fromJson(json, DraftMedicine::class.java) }.getOrNull() }
            ?: DraftMedicine()

        val restoredSelectedIndex = savedStateHandle.get<Int>(KEY_SELECTED_MEDICINE_INDEX)
        val restoredExtractedText = savedStateHandle.get<String>(KEY_EXTRACTED_TEXT) ?: ""
        val restoredParsedMedicines = savedStateHandle.get<String>(KEY_PARSED_MEDICINES)
            ?.takeIf { it.isNotBlank() }
            ?.let { json ->
                runCatching { gson.fromJson<List<ParsedMedicine>>(json, parsedMedicineListType) }.getOrNull()
            }
            ?: emptyList()
        val restoredReviewMedicines = savedStateHandle.get<String>(KEY_REVIEW_MEDICINES)
            ?.takeIf { it.isNotBlank() }
            ?.let { json ->
                runCatching { gson.fromJson<List<ParsedMedicine>>(json, parsedMedicineListType) }.getOrNull()
            }
            ?: emptyList()
        val restoredShowOcrReview = savedStateHandle.get<Boolean>(KEY_SHOW_OCR_REVIEW) ?: false
        val restoredPendingUri = savedStateHandle.get<String>(KEY_PENDING_OCR_IMAGE_URI)
            ?.takeIf { it.isNotBlank() }
            ?.let { raw -> runCatching { Uri.parse(raw) }.getOrNull() }

        val syncedPrescription = normalizeRestoredPrescription(restoredPrescription, rawPrescriptionObj)
        val syncedMedicine = normalizeRestoredMedicine(restoredMedicine, rawMedicineObj)

        _draftPrescription.restoreWithoutPersist(syncedPrescription)
        _draftMedicine.restoreWithoutPersist(syncedMedicine)
        _selectedMedicineIndex.restoreWithoutPersist(restoredSelectedIndex)
        _extractedText.restoreWithoutPersist(restoredExtractedText)
        _parsedMedicines.restoreWithoutPersist(restoredParsedMedicines)
        _reviewMedicines.restoreWithoutPersist(restoredReviewMedicines)
        _showOcrReview.restoreWithoutPersist(restoredShowOcrReview)
        _pendingOcrImageUri.restoreWithoutPersist(restoredPendingUri)
    }

    private fun JsonObject.isMissingOrNull(key: String): Boolean {
        return !has(key) || get(key).isJsonNull
    }

    @Suppress("USELESS_CAST")
    private fun normalizeRestoredPrescription(
        pres: DraftPrescription,
        rawJson: JsonObject?
    ): DraftPrescription {
        val rawMedicines = pres.medicines as List<DraftMedicine>? ?: emptyList()
        val rawMedicinesArray = rawJson
            ?.get("medicines")
            ?.takeIf { it.isJsonArray }
            ?.asJsonArray
        return pres.copy(
            doctorName = (pres.doctorName as String?).orEmpty(),
            location = (pres.location as String?).orEmpty(),
            note = (pres.note as String?).orEmpty(),
            prescriptionImagePaths = pres.prescriptionImagePaths as List<String>? ?: emptyList(),
            medicines = rawMedicines.mapIndexed { idx, med ->
                val medJson = rawMedicinesArray
                    ?.takeIf { idx < it.size() && it[idx].isJsonObject }
                    ?.get(idx)
                    ?.asJsonObject
                normalizeRestoredMedicine(med, medJson)
            }
        )
    }

    @Suppress("USELESS_CAST")
    private fun normalizeRestoredMedicine(
        med: DraftMedicine,
        rawJson: JsonObject?
    ): DraftMedicine {
        val rawCommonAmount = med.commonDoseAmount as String?
        val rawCommonUnit = med.commonDoseUnit as String?
        val rawSchedules = med.schedules as List<DraftSchedule>? ?: emptyList()

        val normalizedSchedules = rawSchedules.map { sched ->
            val rawTime = sched.time as String?
            val rawDoseAmount = sched.doseAmount as String?
            val rawDoseUnit = sched.doseUnit as String?
            val rawId = sched.id as String?
            sched.copy(
                time = rawTime.orEmpty(),
                doseAmount = rawDoseAmount.orEmpty(),
                doseUnit = rawDoseUnit.orEmpty(),
                id = rawId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
            )
        }

        val inferredIsPerSlotMode = if (rawJson != null && rawJson.isMissingOrNull("isPerSlotMode")) {
            normalizedSchedules.isNotEmpty() && normalizedSchedules.all { it.isCustomOverride }
        } else {
            med.isPerSlotMode
        }

        val normalized = med.copy(
            name = (med.name as String?).orEmpty(),
            strength = (med.strength as String?).orEmpty(),
            strengthUnit = (med.strengthUnit as String?).orEmpty(),
            schedules = normalizedSchedules,
            commonDoseAmount = rawCommonAmount.orEmpty(),
            commonDoseUnit = rawCommonUnit.orEmpty(),
            foodRule = (med.foodRule as FoodRule?) ?: FoodRule.AFTER,
            durationDays = (med.durationDays as String?).orEmpty(),
            note = (med.note as String?).orEmpty(),
            isPerSlotMode = inferredIsPerSlotMode,
            draftId = (med.draftId as String?)?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        )

        if (normalized.isAsNeeded) {
            return normalized.copy(
                schedules = emptyList(),
                commonDoseAmount = "",
                commonDoseUnit = "",
                commonFoodRule = null,
                foodRule = FoodRule.AFTER,
                isPerSlotMode = false
            )
        }

        val hasMissingCommonKeys = if (rawJson != null) {
            rawJson.isMissingOrNull("commonDoseAmount") || rawJson.isMissingOrNull("commonDoseUnit")
        } else {
            rawCommonAmount == null || rawCommonUnit == null
        }
        val hasLegacyBlankCommonWithScheduleData =
            normalized.commonDoseAmount.isBlank() &&
                normalized.commonDoseUnit.isBlank() &&
                normalized.commonFoodRule == null &&
                normalizedSchedules.any {
                    !it.isCustomOverride && (it.doseAmount.isNotBlank() || it.doseUnit.isNotBlank() || it.foodRule != null)
                }

        return if ((hasMissingCommonKeys || hasLegacyBlankCommonWithScheduleData) && normalizedSchedules.isNotEmpty()) {
            syncCommonDosing(deriveCommonDosingFromSchedules(normalized))
        } else {
            syncCommonDosing(syncMedicineScheduleUnits(normalized))
        }
    }

    private fun syncMedicineScheduleUnits(medicine: DraftMedicine): DraftMedicine {
        if (medicine.isAsNeeded) return medicine
        val medType = medicine.type ?: return syncCommonDosing(medicine)
        val resolvedCommonUnit = resolveScheduleDoseUnit(medicine.commonDoseUnit, medType)
        val updatedSchedules = medicine.schedules.map { sched ->
            val resolvedUnit = resolveScheduleDoseUnit(sched.doseUnit, medType)
            if (resolvedUnit == sched.doseUnit) sched else sched.copy(doseUnit = resolvedUnit)
        }
        val unitSynced = if (
            resolvedCommonUnit == medicine.commonDoseUnit &&
            updatedSchedules == medicine.schedules
        ) {
            medicine
        } else {
            medicine.copy(
                commonDoseUnit = resolvedCommonUnit,
                schedules = updatedSchedules
            )
        }
        return syncCommonDosing(unitSynced)
    }

    internal var lastCleanupJob: kotlinx.coroutines.Job? = null

    fun cleanupOrphanedPrescriptionImages(): kotlinx.coroutines.Job? {
        val baseDir = filesDir ?: return null
        val imagesDir = File(baseDir, "prescription_images")
        val job = viewModelScope.launch {
            val savedNames = runCatching {
                prescriptionRepository.getAllSavedPrescriptionImagePaths()
            }.getOrDefault(emptySet())
            val draftNames = _draftPrescription.value.prescriptionImagePaths
                .mapNotNull { path -> File(path).name.takeIf { it.isNotBlank() } }
                .toSet()
            val referencedNames = draftNames + savedNames

            withContext(ioDispatcher) {
                if (imagesDir.exists() && imagesDir.isDirectory) {
                    imagesDir.listFiles()?.forEach { file ->
                        if (file.isFile && file.name !in referencedNames) {
                            file.delete()
                        }
                    }
                }
            }
        }
        lastCleanupJob = job
        return job
    }

    private fun clearSavedDraftState() {
        savedStateHandle.remove<String>(KEY_DRAFT_PRESCRIPTION)
        savedStateHandle.remove<String>(KEY_DRAFT_MEDICINE)
        savedStateHandle.remove<Int>(KEY_SELECTED_MEDICINE_INDEX)
        savedStateHandle.remove<String>(KEY_EXTRACTED_TEXT)
        savedStateHandle.remove<String>(KEY_PARSED_MEDICINES)
        savedStateHandle.remove<String>(KEY_REVIEW_MEDICINES)
        savedStateHandle.remove<Boolean>(KEY_SHOW_OCR_REVIEW)
        savedStateHandle.remove<String>(KEY_PENDING_OCR_IMAGE_URI)

        _selectedMedicineIndex.restoreWithoutPersist(null)
        _draftPrescription.restoreWithoutPersist(DraftPrescription())
        _draftMedicine.restoreWithoutPersist(DraftMedicine())
        _pendingOcrImageUri.restoreWithoutPersist(null)
        _extractedText.restoreWithoutPersist("")
        _parsedMedicines.restoreWithoutPersist(emptyList())
        _showOcrReview.restoreWithoutPersist(false)
        _reviewMedicines.restoreWithoutPersist(emptyList())
    }

    fun consumeOcrNotScannableScrollEvent() {
        _ocrNotScannableScrollEvent.value = 0L
    }

    fun clearToastMessage() {
        _toastMessage.value = null
    }

    fun hasPrescriptionChanged(original: PrescriptionWithMedicines, draft: DraftPrescription): Boolean {
        return com.mediciplanner.app.ui.screens.prescription.hasPrescriptionChanged(original, draft)
    }

    fun resetDraft() {
        _saveMode.value = PrescriptionSaveType.SAVE_NEW
        _editingPrescription.value = null
        _editingPrescriptionId.value = null
        _editingParentId.value = null
        _editingMedicineId.value = null
        _initialPage.value = 0
        clearSavedDraftState()
        _errorMessage.value = null
        _saveError.value = null
        _durationError.value = null
        _intervalError.value = null
        _isScanningOcr.value = false
        _ocrNotScannableScrollEvent.value = 0L
        cleanupOrphanedPrescriptionImages()
    }

    fun setErrorMessage(msg: String?) {
        _errorMessage.value = msg
    }

    fun clearErrorMessage() {
        _errorMessage.value = null
        _saveError.value = null
    }

    // Validation State Flows
    fun isCard1Valid(): Boolean {
        val date = _draftPrescription.value.date
        return date != null && date.isNotBlank()
    }

    fun isCard2Valid(): Boolean {
        val med = _draftMedicine.value
        return med.name.isNotBlank() && med.type != null
    }

    fun isCard3Valid(): Boolean {
        val med = _draftMedicine.value
        if (med.isAsNeeded) return true
        val schedules = med.schedules
        return schedules.isNotEmpty() && schedules.none { isDraftScheduleIncomplete(it, med.type) }
    }

    fun isCard4Valid(): Boolean {
        val med = _draftMedicine.value
        if (med.isAsNeeded || med.isOngoing) return true
        val duration = med.durationDays
        val parsed = duration.toIntOrNull()
        val interval = med.intervalDays
        return parsed != null && parsed >= 1 && interval <= parsed
    }

    val isNextEnabled: Boolean
        get() {
            val med = _draftMedicine.value
            if (med.name.isBlank() || med.type == null) return false
            if (med.isAsNeeded) return true
            return med.schedules.isNotEmpty() &&
                med.schedules.none { isDraftScheduleIncomplete(it, med.type) }
        }

    fun isCurrentMedicineComplete(): Boolean {
        return isCard2Valid() && isCard3Valid() && isCard4Valid()
    }

    private val _durationError = MutableStateFlow<String?>(null)
    val durationError: StateFlow<String?> = _durationError.asStateFlow()

    /**
     * Validates the card at [cardIndex] and sets [errorMessage] dynamically if invalid.
     * Returns true if valid, false otherwise.
     */
    fun validateCard(cardIndex: Int): Boolean {
        when (cardIndex) {
            0 -> {
                val date = _draftPrescription.value.date
                if (date.isNullOrBlank()) {
                    _errorMessage.value = str(R.string.validation_error_date_please_select)
                    return false
                }
            }
            1 -> {
                val med = _draftMedicine.value
                if (med.name.isBlank()) {
                    _errorMessage.value = str(R.string.validation_error_name_please_enter)
                    return false
                }
                if (med.type == null) {
                    _errorMessage.value = str(R.string.validation_error_type_please_select)
                    return false
                }
                // Strength (মাত্রা) is optional. Only if strength is entered, validate unit if available.
                if (med.strength.isNotBlank()) {
                    val availableStrengthUnits = getUnitsForType(med.type)
                    if (availableStrengthUnits.isNotEmpty() && med.strengthUnit.isBlank()) {
                        _errorMessage.value = str(R.string.validation_error_strength_unit_please_select)
                        return false
                    }
                }
            }
            2 -> {
                val med = _draftMedicine.value
                if (!med.isAsNeeded) {
                    if (med.schedules.isEmpty()) {
                        _errorMessage.value = str(R.string.validation_error_slot_please_select)
                        return false
                    }
                    val firstInvalidSlotIdx = med.schedules.indexOfFirst { isDraftScheduleIncomplete(it, med.type) }
                    if (firstInvalidSlotIdx >= 0) {
                        _draftMedicine.update { current ->
                            current.copy(
                                schedules = current.schedules.mapIndexed { idx, sched ->
                                    sched.copy(isExpanded = idx == firstInvalidSlotIdx)
                                }
                            )
                        }
                    }
                    if (med.schedules.any { it.time.isBlank() }) {
                        _errorMessage.value = str(R.string.error_time_required)
                        return false
                    }
                    if (med.schedules.any { it.doseAmount.isBlank() }) {
                        _errorMessage.value = str(R.string.validation_error_dose_amount_please_enter)
                        return false
                    }
                    if (med.schedules.any { DoseAmountHelper.parseDoseAmount(it.doseAmount) == null }) {
                        _errorMessage.value = str(R.string.error_dose_amount_invalid)
                        return false
                    }
                    if (med.schedules.any { resolveScheduleDoseUnit(it.doseUnit, med.type).isBlank() }) {
                        _errorMessage.value = str(R.string.validation_error_dose_unit_please_select)
                        return false
                    }
                    if (med.schedules.any { it.foodRule == null }) {
                        _errorMessage.value = str(R.string.food_rule_required)
                        return false
                    }
                }
            }
            3 -> {
                val med = _draftMedicine.value
                if (!med.isAsNeeded && !med.isOngoing) {
                    val duration = med.durationDays
                    val parsed = duration.toIntOrNull()
                    if (duration.isBlank() || parsed == null || parsed < 1) {
                        val msg = str(R.string.validation_error_duration_please_enter)
                        _durationError.value = msg
                        _errorMessage.value = msg
                        return false
                    }
                    val interval = med.intervalDays
                    if (interval > parsed) {
                        val msg = str(R.string.error_interval_greater_than_duration)
                        _intervalError.value = msg
                        _errorMessage.value = msg
                        return false
                    }
                }
            }
        }
        _durationError.value = null
        _intervalError.value = null
        _errorMessage.value = null
        return true
    }

    // Card 1 updates
    fun updateDate(newDate: String) {
        _errorMessage.value = null
        _saveError.value = null
        _draftPrescription.update { it.copy(date = newDate) }
    }

    fun updateDoctorName(name: String) {
        _draftPrescription.update { it.copy(doctorName = name) }
    }

    fun updateLocation(location: String) {
        _draftPrescription.update { it.copy(location = location) }
    }

    fun updatePrescriptionImagePaths(paths: List<String>) {
        _draftPrescription.update { it.copy(prescriptionImagePaths = paths) }
    }

    fun addPrescriptionImagePaths(paths: List<String>) {
        _draftPrescription.update { it.copy(prescriptionImagePaths = it.prescriptionImagePaths + paths) }
    }

    fun removePrescriptionImagePath(path: String) {
        _draftPrescription.update { it.copy(prescriptionImagePaths = it.prescriptionImagePaths - path) }
    }

    fun onScanPrescriptionImageSelected(uri: Uri) {
        processOcrImage(uri)
    }

    fun processOcrImage(uri: Uri) {
        processOcrImages(listOf(uri))
    }

    fun processOcrImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        _pendingOcrImageUri.value = uris.first()
        val helper = ocrHelper ?: return
        _isScanningOcr.value = true
        _errorMessage.value = null

        val collectedTexts = mutableListOf<String>()
        val perImageParsed = mutableListOf<ParsedMedicine>()
        var lastError: Exception? = null

        fun scanNext(index: Int) {
            if (index >= uris.size) {
                _isScanningOcr.value = false
                val combinedText = collectedTexts.joinToString("\n\n")
                _extractedText.value = combinedText
                val mergedParsed = perImageParsed
                    .filter { OcrParser.isValidParsedMedicine(it) }
                    .distinctBy {
                        Triple(
                            it.name.trim().lowercase(),
                            it.dose?.trim().orEmpty(),
                            it.duration?.trim().orEmpty()
                        )
                    }
                _parsedMedicines.value = mergedParsed
                if (combinedText.isBlank()) {
                    if (lastError != null) {
                        _errorMessage.value = lastError?.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: str(R.string.ocr_scan_error)
                    } else {
                        _toastMessage.value = str(R.string.ocr_no_text_found)
                    }
                    _ocrNotScannableScrollEvent.update { it + 1L }
                } else {
                    _reviewMedicines.value = mergedParsed
                    _showOcrReview.value = true
                }
                return
            }

            helper.recognizeText(
                imageUri = uris[index],
                onSuccess = { text ->
                    val trimmed = text.trim()
                    if (trimmed.isNotEmpty()) {
                        collectedTexts.add(trimmed)
                        perImageParsed.addAll(OcrParser.parseMedicines(trimmed))
                    }
                    scanNext(index + 1)
                },
                onFailure = { exception ->
                    lastError = exception
                    scanNext(index + 1)
                }
            )
        }

        scanNext(0)
    }

    fun parseMedicinesFromExtractedText(): List<ParsedMedicine> {
        val parsed = OcrParser.parseMedicines(_extractedText.value)
        _parsedMedicines.value = parsed
        if (parsed.isEmpty()) {
            _toastMessage.value = str(R.string.ocr_no_medicines_detected)
        }
        return parsed
    }

    fun openOcrReview() {
        val source = _parsedMedicines.value.ifEmpty {
            OcrParser.parseMedicines(_extractedText.value)
        }.filter { OcrParser.isValidParsedMedicine(it) }
        _parsedMedicines.value = source
        _reviewMedicines.value = source
        _ocrReviewErrorRes.value = null
        _showOcrReview.value = true
    }

    fun updateReviewMedicine(
        index: Int,
        name: String,
        dose: String?,
        foodRule: FoodRule?
    ) {
        _ocrReviewErrorRes.value = null
        _reviewMedicines.update { list ->
            if (index !in list.indices) return@update list
            list.toMutableList().apply {
                this[index] = this[index].copy(
                    name = name,
                    dose = dose,
                    foodRule = foodRule,
                    parsedDoses = OcrParser.parseDosePattern(dose)
                )
            }
        }
    }

    fun updateReviewMedicineAsNeeded(index: Int, isAsNeeded: Boolean) {
        _ocrReviewErrorRes.value = null
        _reviewMedicines.update { list ->
            if (index !in list.indices) return@update list
            list.toMutableList().apply {
                this[index] = this[index].copy(isAsNeeded = isAsNeeded)
            }
        }
    }

    fun updateReviewMedicineCustomTime(index: Int, customTime: String) {
        _ocrReviewErrorRes.value = null
        _reviewMedicines.update { list ->
            if (index !in list.indices) return@update list
            list.toMutableList().apply {
                this[index] = this[index].copy(customTime = customTime.trim())
            }
        }
    }

    fun removeReviewMedicine(index: Int) {
        _ocrReviewErrorRes.value = null
        _reviewMedicines.update { list ->
            if (index !in list.indices) return@update list
            list.toMutableList().apply { removeAt(index) }
        }
    }

    fun addEmptyReviewMedicine() {
        _ocrReviewErrorRes.value = null
        _reviewMedicines.update { list ->
            list + ParsedMedicine(
                name = "",
                dose = "",
                foodRule = null,
                rawText = "",
                parsedDoses = emptyList()
            )
        }
    }

    fun cancelOcrReview() {
        _ocrReviewErrorRes.value = null
        _reviewMedicines.value = emptyList()
        _showOcrReview.value = false
    }

    fun confirmAddAllReviewedMedicines(onNavigateToCard2: () -> Unit) {
        val validMedicines = _reviewMedicines.value
            .map {
                val cleanDose = it.dose?.trim()?.ifBlank { null }
                it.copy(
                    name = it.name.trim(),
                    dose = cleanDose,
                    parsedDoses = OcrParser.parseDosePattern(cleanDose)
                )
            }
            .filter { it.name.isNotBlank() }

        if (validMedicines.isEmpty()) {
            _ocrReviewErrorRes.value = R.string.ocr_review_empty_error
            _toastMessage.value = str(R.string.ocr_review_empty_error)
            return
        }

        if (validMedicines.any { OcrParser.isMissingRequiredCustomTime(it) }) {
            _ocrReviewErrorRes.value = R.string.error_time_required
            _toastMessage.value = str(R.string.error_time_required)
            return
        }

        if (validMedicines.any { !it.isAsNeeded && it.foodRule == null }) {
            _ocrReviewErrorRes.value = R.string.ocr_review_food_rule_missing_error
            _toastMessage.value = str(R.string.ocr_review_food_rule_missing_error)
            return
        }

        _ocrReviewErrorRes.value = null
        addAllParsedMedicinesToDraft(validMedicines)
        _reviewMedicines.value = emptyList()
        _showOcrReview.value = false
        onNavigateToCard2()
    }

    fun addAllParsedMedicinesToDraft(medicines: List<ParsedMedicine>) {
        if (medicines.isEmpty()) return
        val newDraftMeds = medicines.map { syncMedicineScheduleUnits(OcrParser.toDraftMedicine(it)) }
        val currentMed = _draftMedicine.value
        val selIdx = _selectedMedicineIndex.value
        val currentList = _draftPrescription.value.medicines.toMutableList()

        if (selIdx != null && selIdx in currentList.indices && currentMed.name.isNotBlank()) {
            currentList[selIdx] = currentMed
        } else if (selIdx == null && isCurrentMedicineComplete()) {
            currentList.add(currentMed)
        }

        val firstNewIndex = currentList.size
        currentList.addAll(newDraftMeds)

        _draftPrescription.update { it.copy(medicines = currentList) }
        _selectedMedicineIndex.value = firstNewIndex
        _draftMedicine.value = currentList[firstNewIndex]
        _errorMessage.value = null
        _saveError.value = null
        _durationError.value = null
        _intervalError.value = null
    }

    fun addParsedMedicineToDraft(parsed: ParsedMedicine) {
        val newDraftMed = syncMedicineScheduleUnits(OcrParser.toDraftMedicine(parsed))
        val currentMed = _draftMedicine.value
        val selIdx = _selectedMedicineIndex.value
        val currentList = _draftPrescription.value.medicines.toMutableList()

        if (selIdx != null && selIdx in currentList.indices && currentMed.name.isNotBlank()) {
            currentList[selIdx] = currentMed
        } else if (selIdx == null && isCurrentMedicineComplete()) {
            currentList.add(currentMed)
        }

        currentList.add(newDraftMed)
        val newIndex = currentList.lastIndex

        _draftPrescription.update { it.copy(medicines = currentList) }
        _selectedMedicineIndex.value = newIndex
        _draftMedicine.value = newDraftMed
        _errorMessage.value = null
        _saveError.value = null
        _durationError.value = null
        _intervalError.value = null
    }

    // Card 2 updates
    fun updateMedicineName(name: String) {
        _errorMessage.value = null
        val parsed = OcrParser.toDraftMedicine(ParsedMedicine(name = name))
        _draftMedicine.update { current ->
            current.copy(
                name = name,
                strength = parsed.strength,
                strengthUnit = parsed.strengthUnit
            )
        }
        val selIdx = _selectedMedicineIndex.value
        if (selIdx != null && selIdx in _draftPrescription.value.medicines.indices) {
            _draftPrescription.update { pres ->
                val updated = pres.medicines.toMutableList()
                val currentDraft = _draftMedicine.value
                updated[selIdx] = currentDraft
                pres.copy(medicines = updated)
            }
        }
    }

    fun updateMedicineType(newType: MedicineType) {
        _errorMessage.value = null
        val defaultDoseUnit = UnitHelper.getDoseUnitsForType(newType).firstOrNull() ?: ""
        _draftMedicine.update { current ->
            val parsed = OcrParser.toDraftMedicine(ParsedMedicine(name = current.name))
            val newStrength = if (parsed.strength.isNotBlank()) parsed.strength else current.strength
            val newStrengthUnit = when {
                parsed.strengthUnit.isNotBlank() -> parsed.strengthUnit
                current.type == newType -> current.strengthUnit
                else -> ""
            }
            val newCommonDoseUnit = when {
                current.isAsNeeded -> ""
                current.type == newType -> resolveScheduleDoseUnit(current.commonDoseUnit, newType)
                else -> defaultDoseUnit
            }
            val updatedSchedules = current.schedules.map { schedule ->
                val syncedUnit = if (current.type == newType) {
                    resolveScheduleDoseUnit(schedule.doseUnit, newType)
                } else {
                    defaultDoseUnit
                }
                schedule.copy(doseUnit = syncedUnit)
            }

            syncCommonDosing(
                current.copy(
                    type = newType,
                    strength = newStrength,
                    strengthUnit = newStrengthUnit,
                    commonDoseUnit = newCommonDoseUnit,
                    schedules = updatedSchedules
                )
            )
        }
    }

    fun clearStrengthUnit() {
        _draftMedicine.update { it.copy(strengthUnit = "") }
    }

    fun updateStrength(strength: String) {
        _errorMessage.value = null
        val filtered = strength.filter { it.isDigit() || it == '.' }
        _draftMedicine.update { it.copy(strength = filtered) }
    }

    fun updateStrengthUnit(unit: String) {
        _errorMessage.value = null
        _draftMedicine.update { it.copy(strengthUnit = unit) }
    }

    fun updateMedicineImagePath(imagePath: String?) {
        _draftMedicine.update { it.copy(imagePath = imagePath) }
    }

    private fun toggleExpandedSingleActive(
        schedules: List<DraftSchedule>,
        slot: DoseSlot
    ): List<DraftSchedule> {
        val target = schedules.firstOrNull { it.slot == slot } ?: return schedules
        val shouldExpand = !target.isExpanded
        return schedules.map { sched ->
            when {
                sched.slot == slot -> sched.copy(isExpanded = shouldExpand)
                shouldExpand -> sched.copy(isExpanded = false)
                else -> sched
            }
        }
    }

    // Card 3 updates
    fun toggleSlot(slot: DoseSlot) {
        _errorMessage.value = null
        _draftMedicine.update { current ->
            val existing = current.schedules.find { it.slot == slot }
            val updatedSchedules = if (existing != null) {
                val remaining = current.schedules.filterNot { it.slot == slot }
                if (remaining.isNotEmpty() && remaining.none { it.isExpanded }) {
                    remaining.mapIndexed { idx, sched ->
                        if (idx == 0) sched.copy(isExpanded = true) else sched
                    }
                } else {
                    remaining
                }
            } else {
                val defaultTime = when (slot) {
                    DoseSlot.MORNING -> "08:00"
                    DoseSlot.NOON -> "13:00"
                    DoseSlot.NIGHT -> "22:00"
                    DoseSlot.CUSTOM -> ""
                }
                val defaultDoseUnit = UnitHelper.getDoseUnitsForType(current.type).firstOrNull() ?: ""
                current.schedules.map { it.copy(isExpanded = false) } + DraftSchedule(
                    slot = slot,
                    time = defaultTime,
                    doseUnit = defaultDoseUnit,
                    isExpanded = true
                )
            }
            syncCommonDosing(current.copy(schedules = updatedSchedules))
        }
    }

    fun toggleScheduleExpanded(slot: DoseSlot) {
        _draftMedicine.update { current ->
            current.copy(schedules = toggleExpandedSingleActive(current.schedules, slot))
        }
    }

    fun updateScheduleTime(slot: DoseSlot, newTime: String) {
        _draftMedicine.update { current ->
            val updated = current.schedules.map {
                if (it.slot == slot) it.copy(time = newTime) else it
            }
            current.copy(schedules = updated)
        }
    }

    fun updateScheduleDoseAmount(slot: DoseSlot, amount: String) {
        _errorMessage.value = null
        val filtered = DoseAmountHelper.sanitizeDoseInput(amount)
        _draftMedicine.update { current ->
            val updated = current.schedules.map {
                if (it.slot == slot) it.copy(doseAmount = filtered, isCustomOverride = true) else it
            }
            syncCommonDosing(current.copy(schedules = updated))
        }
    }

    fun updateScheduleDoseUnit(slot: DoseSlot, unit: String) {
        _errorMessage.value = null
        _draftMedicine.update { current ->
            val resolvedUnit = resolveScheduleDoseUnit(unit, current.type)
            val updated = current.schedules.map {
                if (it.slot == slot) it.copy(doseUnit = resolvedUnit, isCustomOverride = true) else it
            }
            syncCommonDosing(current.copy(schedules = updated))
        }
    }

    fun updateSlotFoodRule(slotId: String, rule: FoodRule) {
        _errorMessage.value = null
        _saveError.value = null
        _draftMedicine.update { current ->
            val updated = current.schedules.map {
                if (it.id == slotId) it.copy(foodRule = rule, isCustomOverride = true) else it
            }
            syncCommonDosing(current.copy(schedules = updated))
        }
    }

    fun updateSlotFoodRule(slot: DoseSlot, rule: FoodRule) {
        _errorMessage.value = null
        _saveError.value = null
        _draftMedicine.update { current ->
            val updated = current.schedules.map {
                if (it.slot == slot) it.copy(foodRule = rule, isCustomOverride = true) else it
            }
            syncCommonDosing(current.copy(schedules = updated))
        }
    }

    fun updateFoodRule(foodRule: FoodRule) {
        _draftMedicine.update { it.copy(foodRule = foodRule) }
    }

    // Card 4 updates
    fun updateDurationDays(days: String) {
        _durationError.value = null
        _errorMessage.value = null
        val filtered = days.filter { it.isDigit() }
        _draftMedicine.update { it.copy(durationDays = filtered) }
        validateIntervalAgainstDuration()
    }

    fun updateIntervalDays(interval: Int) {
        val clean = maxOf(1, interval)
        _draftMedicine.update { it.copy(intervalDays = clean) }
        validateIntervalAgainstDuration()
    }

    fun validateIntervalAgainstDuration(): Boolean {
        if (_draftMedicine.value.isAsNeeded || _draftMedicine.value.isOngoing) {
            _intervalError.value = null
            return true
        }
        val interval = _draftMedicine.value.intervalDays
        val parsedDuration = _draftMedicine.value.durationDays.toIntOrNull()
        if (parsedDuration != null && interval > parsedDuration) {
            val msg = str(R.string.error_interval_greater_than_duration)
            _intervalError.value = msg
            _errorMessage.value = msg
            return false
        }
        _intervalError.value = null
        return true
    }

    fun incrementDuration() {
        val currentDays = _draftMedicine.value.durationDays.toIntOrNull() ?: 0
        updateDurationDays((currentDays + 1).toString())
    }

    fun decrementDuration() {
        val currentDays = _draftMedicine.value.durationDays.toIntOrNull() ?: 1
        if (currentDays > 1) {
            updateDurationDays((currentDays - 1).toString())
        } else {
            updateDurationDays("1")
        }
    }

    fun updateMedicineNote(note: String) {
        _draftMedicine.update { it.copy(note = note) }
    }

    fun updateStockCount(count: Int) {
        val clean = maxOf(0, count)
        _draftMedicine.update { it.copy(stockCount = clean) }
    }

    fun incrementStockCount() {
        updateStockCount(_draftMedicine.value.stockCount + 1)
    }

    fun decrementStockCount() {
        val current = _draftMedicine.value.stockCount
        if (current > 0) {
            updateStockCount(current - 1)
        }
    }

    fun calculateTotalMedicine(
        duration: Int,
        interval: Int,
        schedules: List<DraftSchedule>
    ): String = computeTotalMedicineSummary(duration, interval, schedules, appContext)

    fun selectMedicineForEditing(index: Int) {
        val currentMeds = _draftPrescription.value.medicines
        if (index !in currentMeds.indices) return
        val currentIdx = _selectedMedicineIndex.value
        if (currentIdx == index) return

        val currentMed = _draftMedicine.value
        if (currentIdx != null && currentIdx in currentMeds.indices && currentMed.name.isNotBlank()) {
            val updated = currentMeds.toMutableList()
            updated[currentIdx] = currentMed
            _draftPrescription.update { it.copy(medicines = updated) }
        } else if (currentIdx == null && isCurrentMedicineComplete()) {
            _draftPrescription.update { it.copy(medicines = it.medicines + currentMed) }
        }
        _selectedMedicineIndex.value = index
        _draftMedicine.value = _draftPrescription.value.medicines[index]
        _errorMessage.value = null
        _saveError.value = null
        _durationError.value = null
        _intervalError.value = null
    }

    fun hasNextMedicine(): Boolean {
        val currentIdx = _selectedMedicineIndex.value ?: return false
        val total = _draftPrescription.value.medicines.size
        return total > 1 && currentIdx in 0 until (total - 1)
    }

    fun goToNextMedicine(): Boolean {
        val currentIdx = _selectedMedicineIndex.value ?: return false
        val total = _draftPrescription.value.medicines.size
        if (total <= 1 || currentIdx >= total - 1) return false
        selectMedicineForEditing(currentIdx + 1)
        return true
    }

    fun removeDraftMedicineAt(index: Int) {
        val currentMeds = _draftPrescription.value.medicines
        if (index !in currentMeds.indices) return

        val updatedList = currentMeds.toMutableList().apply { removeAt(index) }
        _draftPrescription.update { it.copy(medicines = updatedList) }

        val currentIdx = _selectedMedicineIndex.value
        when {
            updatedList.isEmpty() -> {
                _selectedMedicineIndex.value = null
                _draftMedicine.value = DraftMedicine()
            }
            currentIdx == index -> {
                val nextIndex = index.coerceAtMost(updatedList.lastIndex)
                _selectedMedicineIndex.value = nextIndex
                _draftMedicine.value = updatedList[nextIndex]
            }
            currentIdx != null && currentIdx > index -> {
                _selectedMedicineIndex.value = currentIdx - 1
            }
        }
        _errorMessage.value = null
        _saveError.value = null
        _durationError.value = null
        _intervalError.value = null
    }

    fun addEmptyDraftMedicine(): Int {
        val currentMeds = _draftPrescription.value.medicines
        val updatedList = currentMeds + DraftMedicine()
        val newIndex = updatedList.lastIndex
        _draftPrescription.update { it.copy(medicines = updatedList) }
        _selectedMedicineIndex.value = newIndex
        _draftMedicine.value = updatedList[newIndex]
        _errorMessage.value = null
        _saveError.value = null
        _durationError.value = null
        _intervalError.value = null
        return newIndex
    }

    private fun updateMedicineAt(index: Int, transform: (DraftMedicine) -> DraftMedicine) {
        val currentMeds = _draftPrescription.value.medicines
        if (index !in currentMeds.indices) return
        val updatedMed = syncCommonDosing(syncMedicineScheduleUnits(transform(currentMeds[index])))
        val updatedList = currentMeds.toMutableList().apply { this[index] = updatedMed }
        _draftPrescription.update { it.copy(medicines = updatedList) }
        if (_selectedMedicineIndex.value == index) {
            _draftMedicine.value = updatedMed
        }
        _errorMessage.value = null
        _saveError.value = null
    }

    fun updateMedicineNameAt(index: Int, name: String) {
        val parsed = OcrParser.toDraftMedicine(ParsedMedicine(name = name))
        updateMedicineAt(index) { current ->
            current.copy(
                name = name,
                strength = if (parsed.strength.isNotBlank()) parsed.strength else current.strength,
                strengthUnit = if (parsed.strengthUnit.isNotBlank()) parsed.strengthUnit else current.strengthUnit
            )
        }
    }

    fun updateMedicineTypeAt(index: Int, newType: MedicineType) {
        val defaultDoseUnit = UnitHelper.getDoseUnitsForType(newType).firstOrNull() ?: ""
        updateMedicineAt(index) { current ->
            val parsed = OcrParser.toDraftMedicine(ParsedMedicine(name = current.name))
            val newStrength = if (parsed.strength.isNotBlank()) parsed.strength else current.strength
            val newStrengthUnit = when {
                parsed.strengthUnit.isNotBlank() -> parsed.strengthUnit
                current.type == newType -> current.strengthUnit
                else -> ""
            }
            val newCommonDoseUnit = when {
                current.isAsNeeded -> ""
                current.type == newType -> resolveScheduleDoseUnit(current.commonDoseUnit, newType)
                else -> defaultDoseUnit
            }
            val updatedSchedules = current.schedules.map { schedule ->
                val syncedUnit = if (current.type == newType) {
                    resolveScheduleDoseUnit(schedule.doseUnit, newType)
                } else {
                    defaultDoseUnit
                }
                schedule.copy(doseUnit = syncedUnit)
            }
            current.copy(
                type = newType,
                strength = newStrength,
                strengthUnit = newStrengthUnit,
                commonDoseUnit = newCommonDoseUnit,
                schedules = updatedSchedules
            )
        }
    }

    fun updateStrengthAt(index: Int, strength: String) {
        val filtered = strength.filter { it.isDigit() || it == '.' }
        updateMedicineAt(index) { it.copy(strength = filtered) }
    }

    fun updateStrengthUnitAt(index: Int, unit: String) {
        updateMedicineAt(index) { it.copy(strengthUnit = unit) }
    }

    fun toggleSlotAt(index: Int, slot: DoseSlot) {
        updateMedicineAt(index) { current ->
            val existing = current.schedules.find { it.slot == slot }
            val isPerSlotMode = current.isPerSlotMode
            val updatedSchedules = if (existing != null) {
                val remaining = current.schedules.filterNot { it.slot == slot }
                if (isPerSlotMode && remaining.isNotEmpty() && remaining.none { it.isExpanded }) {
                    remaining.mapIndexed { idx, sched ->
                        if (idx == 0) sched.copy(isExpanded = true) else sched
                    }
                } else {
                    remaining
                }
            } else {
                val defaultTime = when (slot) {
                    DoseSlot.MORNING -> "08:00"
                    DoseSlot.NOON -> "13:00"
                    DoseSlot.NIGHT -> "22:00"
                    DoseSlot.CUSTOM -> ""
                }
                val defaultDoseUnit = UnitHelper.getDoseUnitsForType(current.type).firstOrNull() ?: ""
                val shouldExpand = isPerSlotMode || slot == DoseSlot.CUSTOM
                val existingUpdated = if (shouldExpand) {
                    current.schedules.map { it.copy(isExpanded = false) }
                } else {
                    current.schedules
                }
                existingUpdated + DraftSchedule(
                    slot = slot,
                    time = defaultTime,
                    doseUnit = defaultDoseUnit,
                    isExpanded = shouldExpand,
                    isCustomOverride = isPerSlotMode
                )
            }
            current.copy(
                schedules = updatedSchedules,
                isPerSlotMode = if (updatedSchedules.isEmpty()) false else current.isPerSlotMode
            )
        }
    }

    fun toggleScheduleExpandedAt(index: Int, slot: DoseSlot) {
        updateMedicineAt(index) { current ->
            current.copy(schedules = toggleExpandedSingleActive(current.schedules, slot))
        }
    }

    fun expandFirstInvalidSlotAt(index: Int) {
        updateMedicineAt(index) { current ->
            val firstInvalidIndex = current.schedules.indexOfFirst { isDraftScheduleIncomplete(it, current.type) }
            if (firstInvalidIndex < 0) {
                current
            } else {
                current.copy(
                    schedules = current.schedules.mapIndexed { idx, sched ->
                        sched.copy(isExpanded = idx == firstInvalidIndex)
                    }
                )
            }
        }
    }

    fun expandSlotAt(index: Int, slot: DoseSlot) {
        updateMedicineAt(index) { current ->
            if (current.schedules.none { it.slot == slot }) {
                current
            } else {
                current.copy(
                    schedules = current.schedules.map { sched ->
                        sched.copy(isExpanded = sched.slot == slot)
                    }
                )
            }
        }
    }

    fun updateScheduleTimeAt(index: Int, slot: DoseSlot, newTime: String) {
        val clampedTime = clampTimeForSlot(slot, newTime)
        updateMedicineAt(index) { current ->
            current.copy(
                schedules = current.schedules.map {
                    if (it.slot == slot) it.copy(time = clampedTime) else it
                }
            )
        }
    }

    private fun clampTimeForSlot(slot: DoseSlot, rawTime: String): String {
        if (slot == DoseSlot.CUSTOM || rawTime.isBlank()) return rawTime
        val parsed = SlotActivationHelper.parseScheduledTime(rawTime) ?: return rawTime
        val (minTime, maxTime) = slotWindowTimes(slot) ?: return rawTime
        val clamped = when {
            parsed.isBefore(minTime) -> minTime
            parsed.isAfter(maxTime) -> maxTime
            else -> parsed
        }
        return String.format(Locale.US, "%02d:%02d", clamped.hour, clamped.minute)
    }

    fun updateCommonDoseAmountAt(index: Int, amount: String) {
        val filtered = DoseAmountHelper.sanitizeDoseInput(amount)
        updateMedicineAt(index) { current ->
            current.copy(commonDoseAmount = filtered)
        }
    }

    fun updateCommonDoseUnitAt(index: Int, unit: String) {
        updateMedicineAt(index) { current ->
            val resolvedUnit = resolveScheduleDoseUnit(unit, current.type)
            current.copy(commonDoseUnit = resolvedUnit)
        }
    }

    fun updateCommonFoodRuleAt(index: Int, rule: FoodRule) {
        updateMedicineAt(index) { current ->
            val hasInherited = current.schedules.any { !it.isCustomOverride }
            current.copy(
                commonFoodRule = rule,
                foodRule = if (hasInherited) rule else current.foodRule
            )
        }
    }

    fun setSlotOverrideAt(index: Int, slot: DoseSlot, isOverride: Boolean) {
        updateMedicineAt(index) { current ->
            if (current.schedules.none { it.slot == slot }) {
                current
            } else {
                val resolvedCommonUnit = resolveScheduleDoseUnit(current.commonDoseUnit, current.type)
                val updatedSchedules = current.schedules.map { sched ->
                    if (sched.slot != slot) {
                        sched
                    } else if (isOverride) {
                        sched.copy(isCustomOverride = true)
                    } else {
                        sched.copy(
                            isCustomOverride = false,
                            doseAmount = current.commonDoseAmount,
                            doseUnit = resolvedCommonUnit,
                            foodRule = current.commonFoodRule
                        )
                    }
                }
                val updatedFoodRule = if (!isOverride && current.commonFoodRule != null) {
                    current.commonFoodRule
                } else {
                    current.foodRule
                }
                current.copy(
                    schedules = updatedSchedules,
                    foodRule = updatedFoodRule
                )
            }
        }
    }

    fun setAllSlotsOverrideAt(index: Int, isOverride: Boolean) {
        updateMedicineAt(index) { current ->
            if (current.schedules.isEmpty()) {
                current
            } else {
                val resolvedCommonUnit = resolveScheduleDoseUnit(current.commonDoseUnit, current.type)
                val hasExpandedSlot = current.schedules.any { it.isExpanded }
                val updatedSchedules = if (isOverride) {
                    current.schedules.mapIndexed { idx, sched ->
                        sched.copy(
                            isCustomOverride = true,
                            isExpanded = if (hasExpandedSlot) sched.isExpanded else idx == 0
                        )
                    }
                } else {
                    current.schedules.map { sched ->
                        sched.copy(
                            isCustomOverride = false,
                            doseAmount = current.commonDoseAmount,
                            doseUnit = resolvedCommonUnit,
                            foodRule = current.commonFoodRule,
                            isExpanded = sched.slot == DoseSlot.CUSTOM
                        )
                    }
                }
                val updatedFoodRule = if (!isOverride && current.commonFoodRule != null) {
                    current.commonFoodRule
                } else {
                    current.foodRule
                }
                current.copy(
                    schedules = updatedSchedules,
                    foodRule = updatedFoodRule,
                    isPerSlotMode = isOverride
                )
            }
        }
    }

    fun updateScheduleDoseAmountAt(index: Int, slot: DoseSlot, amount: String) {
        val filtered = DoseAmountHelper.sanitizeDoseInput(amount)
        updateMedicineAt(index) { current ->
            current.copy(
                schedules = current.schedules.map {
                    if (it.slot == slot) it.copy(doseAmount = filtered, isCustomOverride = true) else it
                }
            )
        }
    }

    fun updateScheduleDoseUnitAt(index: Int, slot: DoseSlot, unit: String) {
        updateMedicineAt(index) { current ->
            val resolvedUnit = resolveScheduleDoseUnit(unit, current.type)
            current.copy(
                schedules = current.schedules.map {
                    if (it.slot == slot) it.copy(doseUnit = resolvedUnit, isCustomOverride = true) else it
                }
            )
        }
    }

    fun updateSlotFoodRuleAt(index: Int, slot: DoseSlot, rule: FoodRule) {
        updateMedicineAt(index) { current ->
            current.copy(
                schedules = current.schedules.map {
                    if (it.slot == slot) it.copy(foodRule = rule, isCustomOverride = true) else it
                }
            )
        }
    }

    fun updateIntervalDaysAt(index: Int, interval: Int) {
        val clean = maxOf(1, interval)
        updateMedicineAt(index) { it.copy(intervalDays = clean) }
        _intervalError.value = null
    }

    fun updateDurationDaysAt(index: Int, days: String) {
        val filtered = days.filter { it.isDigit() }
        _durationError.value = null
        _intervalError.value = null
        updateMedicineAt(index) { it.copy(durationDays = filtered) }
    }

    fun updateStockCountAt(index: Int, count: Int) {
        val clean = maxOf(0, count)
        updateMedicineAt(index) { it.copy(stockCount = clean) }
    }

    fun updateMedicineNoteAt(index: Int, note: String) {
        updateMedicineAt(index) { it.copy(note = note) }
    }

    fun updateMedicineImagePathAt(index: Int, imagePath: String?) {
        updateMedicineAt(index) { it.copy(imagePath = imagePath) }
    }

    fun updateMedicineAsNeededAt(index: Int, value: Boolean) {
        if (value) {
            _durationError.value = null
            _intervalError.value = null
        }
        updateMedicineAt(index) { current ->
            if (value) {
                current.copy(
                    isAsNeeded = true,
                    isOngoing = false,
                    isPerSlotMode = false,
                    schedules = emptyList(),
                    commonDoseAmount = "",
                    commonDoseUnit = "",
                    commonFoodRule = null,
                    foodRule = FoodRule.AFTER,
                    durationDays = "",
                    intervalDays = 1,
                    stockCount = 0
                )
            } else {
                current.copy(isAsNeeded = false)
            }
        }
    }

    fun updateMedicineOngoingAt(index: Int, value: Boolean) {
        if (value) {
            _durationError.value = null
            _intervalError.value = null
        }
        updateMedicineAt(index) { current ->
            if (value) {
                current.copy(
                    isOngoing = true,
                    isAsNeeded = false,
                    durationDays = ""
                )
            } else {
                current.copy(isOngoing = false)
            }
        }
    }

    /**
     * LOCKED LOGIC:
     * Do NOT reset the DraftPrescription state when 'Add More' is clicked.
     * Only clear the DraftMedicine fields (name, type, strength, schedules, etc.)
     * and move the pager index back to 1 (Card 2).
     * The Date, Doctor Name, and Location must remain intact.
     */
    fun onAddMoreClicked(onNavigateToCard2: () -> Unit) {
        val currentMed = _draftMedicine.value
        val selIdx = _selectedMedicineIndex.value
        val currentList = _draftPrescription.value.medicines
        if (isCurrentMedicineComplete()) {
            if (selIdx != null && selIdx in currentList.indices) {
                val updated = currentList.toMutableList()
                updated[selIdx] = currentMed
                _draftPrescription.update { it.copy(medicines = updated) }
            } else {
                _draftPrescription.update { prescription ->
                    prescription.copy(medicines = prescription.medicines + currentMed)
                }
            }
        }
        _selectedMedicineIndex.value = null
        _draftMedicine.value = DraftMedicine()
        _saveError.value = null
        onNavigateToCard2()
    }

    /**
     * Review & Save:
     * Validates and persists the prescription, medicines, and schedules to Room.
     * Generates reminders for the next 7 days and schedules alarms via ReminderScheduler.
     */
    fun reviewAndSave(
        onSuccess: () -> Unit,
        onNoChanges: (() -> Unit)? = null,
        onSuccessWithType: ((PrescriptionSaveType) -> Unit)? = null,
        mergeDraftMedicineState: Boolean = true
    ): kotlinx.coroutines.Job {
        return viewModelScope.launch {
            _isSaving.value = true
            _saveError.value = null

            try {
                val currentMed = _draftMedicine.value
                val selIdx = _selectedMedicineIndex.value
                val currentList = _draftPrescription.value.medicines
                val allMedicines = if (!mergeDraftMedicineState) {
                    currentList
                } else if (selIdx != null && selIdx in currentList.indices) {
                    val updated = currentList.toMutableList()
                    if (isCurrentMedicineComplete()) {
                        updated[selIdx] = currentMed
                    }
                    updated
                } else {
                    buildList {
                        addAll(currentList)
                        if (isCurrentMedicineComplete()) {
                            add(currentMed)
                        }
                    }
                }

                val dateStr = _draftPrescription.value.date
                if (dateStr.isNullOrBlank()) {
                    val msg = str(R.string.validation_error_date_please_select)
                    _errorMessage.value = msg
                    _saveError.value = msg
                    _isSaving.value = false
                    return@launch
                }

                if (mergeDraftMedicineState) {
                    // If currently editing a medicine, ensure duration is valid (unless as-needed or ongoing)
                    val currentDuration = currentMed.durationDays.toIntOrNull()
                    if (!currentMed.isAsNeeded &&
                        !currentMed.isOngoing &&
                        currentMed.name.isNotBlank() &&
                        (currentDuration == null || currentDuration < 1)
                    ) {
                        val msg = str(R.string.validation_error_duration_please_enter)
                        _durationError.value = msg
                        _errorMessage.value = msg
                        _saveError.value = msg
                        _isSaving.value = false
                        return@launch
                    }

                    if (!currentMed.isAsNeeded &&
                        currentMed.name.isNotBlank() &&
                        currentMed.schedules.isNotEmpty() &&
                        currentMed.schedules.any { it.time.isBlank() }
                    ) {
                        val msg = str(R.string.error_time_required)
                        _errorMessage.value = msg
                        _saveError.value = msg
                        _isSaving.value = false
                        return@launch
                    }

                    if (!currentMed.isAsNeeded &&
                        currentMed.name.isNotBlank() &&
                        currentMed.schedules.isNotEmpty() &&
                        currentMed.schedules.any { DoseAmountHelper.parseDoseAmount(it.doseAmount) == null }
                    ) {
                        val msg = if (currentMed.schedules.any { it.doseAmount.isBlank() }) {
                            str(R.string.validation_error_dose_amount_please_enter)
                        } else {
                            str(R.string.error_dose_amount_invalid)
                        }
                        _errorMessage.value = msg
                        _saveError.value = msg
                        _isSaving.value = false
                        return@launch
                    }

                    if (!currentMed.isAsNeeded &&
                        currentMed.name.isNotBlank() &&
                        currentMed.schedules.isNotEmpty() &&
                        currentMed.schedules.any { resolveScheduleDoseUnit(it.doseUnit, currentMed.type).isBlank() }
                    ) {
                        val msg = str(R.string.validation_error_dose_unit_please_select)
                        _errorMessage.value = msg
                        _saveError.value = msg
                        _isSaving.value = false
                        return@launch
                    }

                    if (!currentMed.isAsNeeded &&
                        currentMed.name.isNotBlank() &&
                        currentMed.schedules.isNotEmpty() &&
                        currentMed.schedules.any { it.foodRule == null }
                    ) {
                        val msg = str(R.string.food_rule_required)
                        _errorMessage.value = msg
                        _saveError.value = msg
                        _isSaving.value = false
                        return@launch
                    }
                }

                if (allMedicines.isEmpty()) {
                    val msg = if (!mergeDraftMedicineState) {
                        str(R.string.error_at_least_one_medicine)
                    } else {
                        when {
                            currentMed.name.isBlank() -> str(R.string.error_at_least_one_medicine)
                            (currentMed.isAsNeeded || currentMed.isOngoing) && currentMed.type == null -> str(R.string.validation_error_type_please_select)
                            currentMed.isOngoing && currentMed.schedules.isEmpty() -> str(R.string.validation_error_slot_please_select)
                            else -> str(R.string.validation_error_duration_please_enter)
                        }
                    }
                    _errorMessage.value = msg
                    _saveError.value = msg
                    _isSaving.value = false
                    return@launch
                }

                // Ensure every saved medicine has valid required fields, and for regular medicines: schedules, duration, and interval
                for (med in allMedicines) {
                    if (med.name.isBlank()) {
                        val msg = str(R.string.validation_error_name_please_enter)
                        _errorMessage.value = msg
                        _saveError.value = msg
                        _isSaving.value = false
                        return@launch
                    }
                    if (med.type == null) {
                        val msg = str(R.string.validation_error_type_please_select)
                        _errorMessage.value = msg
                        _saveError.value = msg
                        _isSaving.value = false
                        return@launch
                    }
                    if (med.strength.isNotBlank() &&
                        getUnitsForType(med.type).isNotEmpty() &&
                        med.strengthUnit.isBlank()
                    ) {
                        val msg = str(R.string.validation_error_strength_unit_please_select)
                        _errorMessage.value = msg
                        _saveError.value = msg
                        _isSaving.value = false
                        return@launch
                    }
                    if (med.strengthUnit.isNotBlank() &&
                        !UnitValidator.isStrengthUnitValid(med.type, med.strengthUnit)
                    ) {
                        val msg = str(R.string.validation_strength_unit_invalid)
                        _errorMessage.value = msg
                        _saveError.value = msg
                        _isSaving.value = false
                        return@launch
                    }
                    if (!med.isAsNeeded) {
                        if (med.schedules.isEmpty()) {
                            val msg = str(R.string.validation_error_slot_please_select)
                            _errorMessage.value = msg
                            _saveError.value = msg
                            _isSaving.value = false
                            return@launch
                        }
                        if (med.schedules.any { it.time.isBlank() }) {
                            val msg = str(R.string.error_time_required)
                            _errorMessage.value = msg
                            _saveError.value = msg
                            _isSaving.value = false
                            return@launch
                        }
                        if (med.schedules.any { it.doseAmount.isBlank() }) {
                            val msg = str(R.string.validation_error_dose_amount_please_enter)
                            _errorMessage.value = msg
                            _saveError.value = msg
                            _isSaving.value = false
                            return@launch
                        }
                        if (med.schedules.any { DoseAmountHelper.parseDoseAmount(it.doseAmount) == null }) {
                            val msg = str(R.string.error_dose_amount_invalid)
                            _errorMessage.value = msg
                            _saveError.value = msg
                            _isSaving.value = false
                            return@launch
                        }
                        if (med.schedules.any { resolveScheduleDoseUnit(it.doseUnit, med.type).isBlank() }) {
                            val msg = str(R.string.validation_error_dose_unit_please_select)
                            _errorMessage.value = msg
                            _saveError.value = msg
                            _isSaving.value = false
                            return@launch
                        }
                        if (med.schedules.any { it.foodRule == null }) {
                            val msg = str(R.string.food_rule_required)
                            _errorMessage.value = msg
                            _saveError.value = msg
                            _isSaving.value = false
                            return@launch
                        }
                        if (!med.isOngoing) {
                            val parsedDuration = med.durationDays.toIntOrNull()
                            if (parsedDuration == null || parsedDuration < 1) {
                                val msg = str(R.string.validation_error_duration_please_enter)
                                _durationError.value = msg
                                _errorMessage.value = msg
                                _saveError.value = msg
                                _isSaving.value = false
                                return@launch
                            }
                            if (maxOf(1, med.intervalDays) > parsedDuration) {
                                val msg = str(R.string.error_interval_greater_than_duration)
                                _intervalError.value = msg
                                _errorMessage.value = msg
                                _saveError.value = msg
                                _isSaving.value = false
                                return@launch
                            }
                        }
                    }
                }

                val activeEditingPresId = _editingPrescription.value?.id
                    ?: _editingPrescriptionId.value
                    ?: _draftPrescription.value.id
                val activeEditingParentId = _editingPrescription.value?.parentId
                    ?: _editingParentId.value
                val isEditMode = (_saveMode.value != PrescriptionSaveType.SAVE_NEW &&
                    (activeEditingPresId != null || activeEditingParentId != null || _editingMedicineId.value != null)) ||
                    (activeEditingPresId != null && activeEditingParentId != null)

                val effectiveDraft = _draftPrescription.value.copy(medicines = allMedicines)

                // Resolve the original latest prescription when in Edit Mode
                val original = if (isEditMode) {
                    activeEditingParentId?.let {
                        prescriptionRepository.getLatestPrescriptionWithMedicinesByParentId(it)
                    } ?: activeEditingPresId?.let { presId ->
                        val byId = prescriptionRepository.getPrescriptionWithMedicinesById(presId)
                        if (byId != null && !byId.prescription.isLatest) {
                            prescriptionRepository.getLatestPrescriptionWithMedicinesByParentId(byId.prescription.parentId) ?: byId
                        } else {
                            byId
                        }
                    } ?: _editingMedicineId.value?.let { medId ->
                        prescriptionRepository.getMedicineById(medId)?.let { med ->
                            val byId = prescriptionRepository.getPrescriptionWithMedicinesById(med.prescriptionId)
                            if (byId != null && !byId.prescription.isLatest) {
                                prescriptionRepository.getLatestPrescriptionWithMedicinesByParentId(byId.prescription.parentId) ?: byId
                            } else {
                                byId
                            }
                        }
                    }
                } else {
                    null
                }

                // Bug #19 Part 2: If editing an existing prescription, check if anything actually changed
                if (original != null) {
                    val hasChanged = hasPrescriptionChanged(original, effectiveDraft)
                    if (!hasChanged) {
                        // If NO CHANGES detected:
                        // 1. Do NOT insert a new version into the database.
                        // 2. Show Toast/Snackbar: no changes
                        _toastMessage.value = str(R.string.prescription_no_changes)
                        _editingPrescription.value = null
                        _editingPrescriptionId.value = null
                        _editingParentId.value = null
                        _editingMedicineId.value = null
                        _initialPage.value = 0
                        clearSavedDraftState()
                        cleanupOrphanedPrescriptionImages()
                        _isSaving.value = false
                        if (onNoChanges != null) {
                            onNoChanges()
                        } else {
                            onSuccess()
                        }
                        return@launch
                    }
                }

                val nowIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date())
                val newPrescriptionId = UUID.randomUUID().toString()
                val existingPres = original?.prescription ?: _editingPrescription.value

                val (parentId, versionNumber) = if (isEditMode && existingPres != null) {
                    // Edit Mode: New version of the EXISTING prescription (same parentId, versionNumber + 1, isLatest = true)
                    existingPres.parentId to (existingPres.versionNumber + 1)
                } else {
                    // New Mode: Brand new prescription with a new UUID parentId
                    newPrescriptionId to 1
                }

                val resolvedPatientId = if (isEditMode && existingPres != null) {
                    existingPres.patientId
                } else {
                    activePatientRepository?.activePatientId?.first()
                }

                val normalizedDate = parsePrescriptionDateToLocalDate(dateStr)
                    ?.format(DateTimeFormatter.ISO_LOCAL_DATE) ?: dateStr

                val prescriptionEntity = PrescriptionEntity(
                    id = newPrescriptionId,
                    parentId = parentId,
                    versionNumber = versionNumber,
                    isLatest = true,
                    date = normalizedDate,
                    doctorName = _draftPrescription.value.doctorName.ifBlank { null },
                    location = _draftPrescription.value.location.ifBlank { null },
                    note = _draftPrescription.value.note.ifBlank { null },
                    createdAt = nowIso,
                    prescriptionImagePaths = _draftPrescription.value.prescriptionImagePaths,
                    patientId = resolvedPatientId
                )

                val medicineEntities = mutableListOf<MedicineEntity>()
                val scheduleEntities = mutableListOf<DoseScheduleEntity>()

                for (draftMed in allMedicines) {
                    val medId = UUID.randomUUID().toString()
                    val medLineageId = draftMed.lineageId?.takeIf { it.isNotBlank() } ?: medId
                    val medType = draftMed.type ?: MedicineType.TABLET
                    val isAsNeeded = draftMed.isAsNeeded

                    val medEntity = MedicineEntity(
                        id = medId,
                        prescriptionId = newPrescriptionId,
                        name = draftMed.name.trim(),
                        type = medType,
                        strength = draftMed.strength.toDoubleOrNull(),
                        strengthUnit = draftMed.strengthUnit.ifBlank { null },
                        durationDays = if (isAsNeeded || draftMed.isOngoing) null else draftMed.durationDays.toIntOrNull(),
                        intervalDays = if (isAsNeeded) 1 else maxOf(1, draftMed.intervalDays),
                        foodRule = draftMed.schedules.firstOrNull()?.foodRule ?: draftMed.foodRule,
                        note = draftMed.note.ifBlank { null },
                        createdAt = nowIso,
                        imagePath = draftMed.imagePath,
                        lineageId = medLineageId,
                        stockCount = if (isAsNeeded) 0 else maxOf(0, draftMed.stockCount),
                        initialStock = if (isAsNeeded) 0 else maxOf(0, draftMed.stockCount),
                        isAsNeeded = isAsNeeded
                    )
                    medicineEntities.add(medEntity)

                    if (!isAsNeeded) {
                        for (sched in draftMed.schedules) {
                            val schedEntity = DoseScheduleEntity(
                                id = UUID.randomUUID().toString(),
                                medicineId = medId,
                                slot = sched.slot,
                                time = sched.time,
                                doseAmount = DoseAmountHelper.parseDoseAmount(sched.doseAmount) ?: 1.0,
                                doseUnit = resolveScheduleDoseUnit(sched.doseUnit, medType),
                                foodRuleOverride = null,
                                foodRule = sched.foodRule ?: draftMed.foodRule
                            )
                            scheduleEntities.add(schedEntity)
                        }
                    }
                }

                val stalePendingReminderIds = if (isEditMode && existingPres != null && reminderRepository != null) {
                    reminderRepository.getFuturePendingReminderIdsByParentId(
                        parentId = existingPres.parentId,
                        now = nowIso
                    )
                } else {
                    emptyList()
                }

                if (isEditMode && existingPres != null) {
                    prescriptionRepository.saveNewPrescriptionVersion(
                        oldPrescriptionId = existingPres.id,
                        newPrescription = prescriptionEntity,
                        medicines = medicineEntities,
                        schedules = scheduleEntities
                    )
                } else {
                    prescriptionRepository.saveFullPrescription(
                        prescription = prescriptionEntity,
                        medicines = medicineEntities,
                        schedules = scheduleEntities
                    )
                }

                if (stalePendingReminderIds.isNotEmpty()) {
                    if (reminderScheduler != null) {
                        for (reminderId in stalePendingReminderIds) {
                            reminderScheduler.cancelReminder(reminderId)
                        }
                    } else {
                        if (BuildConfig.DEBUG) {
                            Log.d(
                                "PrescriptionCarouselVM",
                                "reminderScheduler is null; skipping alarm cancellation for ${stalePendingReminderIds.size} stale reminders"
                            )
                        }
                    }
                    reminderRepository?.deleteRemindersByIds(stalePendingReminderIds)
                }

                // 4. INTEGRATION: Generate Reminders for the duration (or stock-based rolling window if ongoing)
                // and schedule alarms only for genuinely new reminders.
                if (reminderRepository != null) {
                    val startDate = parsePrescriptionDateToLocalDate(dateStr) ?: LocalDate.now()
                    generateAndScheduleReminders(
                        startDate = startDate,
                        medicineEntities = medicineEntities,
                        scheduleEntities = scheduleEntities,
                        patientId = resolvedPatientId
                    )
                }

                val completedSaveType = _saveMode.value
                _editingPrescription.value = null
                _editingPrescriptionId.value = null
                _editingParentId.value = null
                _editingMedicineId.value = null
                _initialPage.value = 0
                clearSavedDraftState()
                cleanupOrphanedPrescriptionImages()
                _saveMode.value = PrescriptionSaveType.SAVE_NEW
                _isSaving.value = false
                onSuccessWithType?.invoke(completedSaveType)
                onSuccess()
            } catch (e: IllegalArgumentException) {
                if (BuildConfig.DEBUG) {
                    runCatching {
                        Log.e(
                            "PrescriptionCarouselVM",
                            "IllegalArgumentException while saving prescription: ${e.message}",
                            e
                        )
                    }
                }
                val userError = translateValidationIllegalArgument(e)
                _errorMessage.value = userError
                _saveError.value = userError
                _isSaving.value = false
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) {
                    runCatching {
                        Log.e(
                            "PrescriptionCarouselVM",
                            "Unexpected exception while saving prescription: ${e.message}",
                            e
                        )
                    }
                }
                val detail = e.localizedMessage?.takeIf { it.isNotBlank() } ?: str(R.string.error_database_save)
                _errorMessage.value = detail
                _saveError.value = detail
                _isSaving.value = false
            }
        }
    }

    internal suspend fun generateAndScheduleReminders(
        startDate: LocalDate,
        medicineEntities: List<MedicineEntity>,
        scheduleEntities: List<DoseScheduleEntity>,
        patientId: Long?,
        referenceDate: LocalDate = LocalDate.now()
    ): List<ReminderEntity> {
        val repo = reminderRepository ?: return emptyList()
        val fixedDurationReminders = mutableListOf<Pair<ReminderEntity, String>>()
        val newlyInserted = mutableListOf<ReminderEntity>()
        val schedulesByMedicine = scheduleEntities.groupBy { it.medicineId }

        for (medEntity in medicineEntities) {
            if (medEntity.isAsNeeded) continue
            val medSchedules = schedulesByMedicine[medEntity.id] ?: emptyList()
            if (medSchedules.isEmpty()) continue

            val isOngoing = !medEntity.isAsNeeded && medEntity.durationDays == null
            if (isOngoing) {
                newlyInserted.addAll(
                    OngoingReminderRecalculator.recalculateOngoingMedicine(
                        medicine = medEntity,
                        schedules = medSchedules,
                        prescriptionStartDate = startDate,
                        patientId = patientId,
                        reminderRepository = repo,
                        reminderScheduler = reminderScheduler,
                        referenceDate = referenceDate
                    )
                )
                continue
            }

            val duration = maxOf(1, requireNotNull(medEntity.durationDays) {
                "Non-ongoing medicine must have durationDays: ${medEntity.id}"
            })
            val interval = maxOf(1, medEntity.intervalDays)

            for (dayOffset in 0 until duration) {
                if (dayOffset % interval != 0) continue

                val targetDate = startDate.plusDays(dayOffset.toLong())
                val scheduledDate = targetDate.format(DateTimeFormatter.ISO_LOCAL_DATE)

                for (sched in medSchedules) {
                    val scheduledAt = "${scheduledDate}T${sched.time}:00"
                    val reminder = ReminderEntity.createDeterministic(
                        doseScheduleId = sched.id,
                        scheduledDate = scheduledDate,
                        scheduledAt = scheduledAt,
                        status = ReminderStatus.PENDING,
                        patientId = patientId
                    )
                    fixedDurationReminders.add(reminder to medEntity.name)
                }
            }
        }

        if (fixedDurationReminders.isNotEmpty()) {
            val insertedFixed = repo.insertNewRemindersIfAbsent(fixedDurationReminders.map { it.first })
            val insertedIds = insertedFixed.map { it.id }.toSet()

            if (reminderScheduler != null && insertedIds.isNotEmpty()) {
                for ((reminder, medicineName) in fixedDurationReminders) {
                    if (reminder.id in insertedIds) {
                        reminderScheduler.scheduleReminder(reminder, medicineName)
                    }
                }
            }
            newlyInserted.addAll(insertedFixed)
        }

        return newlyInserted
    }

    internal fun translateValidationIllegalArgument(e: IllegalArgumentException): String {
        val raw = e.message?.trim().orEmpty()
        if (raw.isBlank()) return str(R.string.error_database_save)

        if (raw.contains("at least 1 Medicine", ignoreCase = true)) {
            return str(R.string.error_at_least_one_medicine)
        }

        val medScheduleMatch = Regex(
            "Medicine '(.+?)' must have at least 1 DoseSchedule",
            RegexOption.IGNORE_CASE
        ).find(raw)
        if (medScheduleMatch != null) {
            val medName = medScheduleMatch.groupValues[1].trim()
            return if (medName.isNotBlank()) {
                str(R.string.error_schedule_required_for_medicine, medName)
            } else {
                str(R.string.error_schedule_required_generic)
            }
        }
        if (raw.contains("DoseSchedule", ignoreCase = true)) {
            return str(R.string.error_schedule_required_generic)
        }

        val allowedUnitsRegex = Regex("(?:অনুমোদিত একক|Allowed units):\\s*(.+)$", RegexOption.IGNORE_CASE)

        val strengthUnitMatch = Regex(
            "Invalid strength unit '(.*?)' for medicine type (\\w+)",
            RegexOption.IGNORE_CASE
        ).find(raw)
        if (strengthUnitMatch != null) {
            val unit = strengthUnitMatch.groupValues[1]
            val typeLabel = medicineTypeLabel(strengthUnitMatch.groupValues[2])
            val allowed = allowedUnitsRegex.find(raw)?.groupValues?.getOrNull(1)?.trim()
            return if (!allowed.isNullOrBlank()) {
                str(R.string.error_invalid_strength_unit_with_allowed, typeLabel, unit, allowed)
            } else {
                str(R.string.error_invalid_strength_unit, typeLabel, unit)
            }
        }

        val doseUnitMatch = Regex(
            "Invalid dose unit '(.*?)' for medicine type (\\w+)",
            RegexOption.IGNORE_CASE
        ).find(raw)
        if (doseUnitMatch != null) {
            val unit = doseUnitMatch.groupValues[1]
            val typeLabel = medicineTypeLabel(doseUnitMatch.groupValues[2])
            val allowed = allowedUnitsRegex.find(raw)?.groupValues?.getOrNull(1)?.trim()
            return if (!allowed.isNullOrBlank()) {
                str(R.string.error_invalid_dose_unit_with_allowed, typeLabel, unit, allowed)
            } else {
                str(R.string.error_invalid_dose_unit, typeLabel, unit)
            }
        }

        if (raw.any { it in '\u0980'..'\u09FF' }) {
            return raw
        }

        val topFrameClass = e.stackTrace.firstOrNull()?.className.orEmpty()
        val isKnownValidationSource = topFrameClass.contains("PrescriptionRepository") ||
            topFrameClass.contains("UnitValidator") ||
            topFrameClass.contains("DoseAmountHelper")
        return if (isKnownValidationSource) {
            str(R.string.error_validation_generic_detail, raw)
        } else {
            str(R.string.error_database_save)
        }
    }

    private fun medicineTypeLabel(rawType: String): String {
        return when (rawType.trim().uppercase(Locale.US)) {
            MedicineType.TABLET.name -> str(R.string.type_tablet)
            MedicineType.CAPSULE.name -> str(R.string.type_capsule)
            MedicineType.SYRUP.name -> str(R.string.type_syrup)
            MedicineType.DROPS.name -> str(R.string.type_drops)
            MedicineType.INHALER.name -> str(R.string.type_inhaler)
            MedicineType.SPRAY.name -> str(R.string.type_spray)
            MedicineType.OINTMENT.name -> str(R.string.type_ointment)
            MedicineType.INJECTION.name -> str(R.string.type_injection)
            else -> rawType
        }
    }

    /**
     * Alias for reviewAndSave to match naming conventions.
     */
    fun savePrescription(
        onSuccess: () -> Unit,
        onNoChanges: (() -> Unit)? = null,
        onSuccessWithType: ((PrescriptionSaveType) -> Unit)? = null
    ): kotlinx.coroutines.Job = reviewAndSave(onSuccess, onNoChanges, onSuccessWithType)

    fun loadPrescriptionForEditing(
        prescriptionWithMedicines: com.mediciplanner.app.data.local.relation.PrescriptionWithMedicines
    ) {
        _saveMode.value = PrescriptionSaveType.EDIT_PRESCRIPTION
        val pres = prescriptionWithMedicines.prescription
        _editingPrescription.value = pres
        _editingPrescriptionId.value = pres.id
        _editingParentId.value = pres.parentId
        _editingMedicineId.value = null
        _initialPage.value = 0
        val draftMeds = prescriptionWithMedicines.medicines.map { medWithSched ->
            val draftScheds = medWithSched.doseSchedules.mapIndexed { schedIdx, sWithRem ->
                val sched = sWithRem.doseSchedule
                DraftSchedule(
                    slot = sched.slot,
                    time = sched.time,
                    doseAmount = DoseAmountHelper.formatDoseAmount(sched.doseAmount, useBengaliDigits = false),
                    doseUnit = resolveScheduleDoseUnit(sched.doseUnit, medWithSched.medicine.type),
                    isExpanded = schedIdx == 0,
                    foodRule = sched.foodRuleOverride ?: sched.foodRule,
                    id = sched.id
                )
            }
            val isAsNeeded = medWithSched.medicine.isAsNeeded
            val isOngoing = !isAsNeeded && medWithSched.medicine.durationDays == null
            deriveCommonDosingFromSchedules(
                DraftMedicine(
                    name = medWithSched.medicine.name,
                    type = medWithSched.medicine.type,
                    strength = medWithSched.medicine.strength?.toString()?.removeSuffix(".0") ?: "",
                    strengthUnit = medWithSched.medicine.strengthUnit ?: "",
                    schedules = if (isAsNeeded) emptyList() else draftScheds,
                    foodRule = medWithSched.medicine.foodRule,
                    durationDays = if (isAsNeeded || isOngoing) "" else (medWithSched.medicine.durationDays?.toString() ?: "7"),
                    intervalDays = if (isAsNeeded) 1 else medWithSched.medicine.intervalDays,
                    note = medWithSched.medicine.note ?: "",
                    imagePath = medWithSched.medicine.imagePath,
                    lineageId = medWithSched.medicine.lineageId,
                    stockCount = if (isAsNeeded) 0 else medWithSched.medicine.stockCount,
                    isAsNeeded = isAsNeeded,
                    isOngoing = isOngoing
                )
            )
        }

        if (draftMeds.isNotEmpty()) {
            _selectedMedicineIndex.value = 0
            _draftMedicine.value = draftMeds.first()
            _draftPrescription.value = DraftPrescription(
                id = pres.id,
                date = pres.date,
                doctorName = pres.doctorName ?: "",
                location = pres.location ?: "",
                medicines = draftMeds,
                prescriptionImagePaths = pres.prescriptionImagePaths,
                note = pres.note ?: ""
            )
        } else {
            _selectedMedicineIndex.value = null
            _draftMedicine.value = DraftMedicine()
            _draftPrescription.value = DraftPrescription(
                id = pres.id,
                date = pres.date,
                doctorName = pres.doctorName ?: "",
                location = pres.location ?: "",
                medicines = emptyList(),
                prescriptionImagePaths = pres.prescriptionImagePaths,
                note = pres.note ?: ""
            )
        }
        _errorMessage.value = null
        _saveError.value = null
        _durationError.value = null
    }

    fun loadPrescriptionForAddingMedicine(
        prescriptionWithMedicines: com.mediciplanner.app.data.local.relation.PrescriptionWithMedicines
    ) {
        _saveMode.value = PrescriptionSaveType.ADD_MEDICINE
        val pres = prescriptionWithMedicines.prescription
        _editingPrescription.value = pres
        _editingPrescriptionId.value = pres.id
        _editingParentId.value = pres.parentId
        _editingMedicineId.value = null
        _initialPage.value = 1
        val draftMeds = prescriptionWithMedicines.medicines.map { medWithSched ->
            val draftScheds = medWithSched.doseSchedules.mapIndexed { schedIdx, sWithRem ->
                val sched = sWithRem.doseSchedule
                DraftSchedule(
                    slot = sched.slot,
                    time = sched.time,
                    doseAmount = DoseAmountHelper.formatDoseAmount(sched.doseAmount, useBengaliDigits = false),
                    doseUnit = resolveScheduleDoseUnit(sched.doseUnit, medWithSched.medicine.type),
                    isExpanded = schedIdx == 0,
                    foodRule = sched.foodRuleOverride ?: sched.foodRule,
                    id = sched.id
                )
            }
            val isAsNeeded = medWithSched.medicine.isAsNeeded
            val isOngoing = !isAsNeeded && medWithSched.medicine.durationDays == null
            deriveCommonDosingFromSchedules(
                DraftMedicine(
                    name = medWithSched.medicine.name,
                    type = medWithSched.medicine.type,
                    strength = medWithSched.medicine.strength?.toString()?.removeSuffix(".0") ?: "",
                    strengthUnit = medWithSched.medicine.strengthUnit ?: "",
                    schedules = if (isAsNeeded) emptyList() else draftScheds,
                    foodRule = medWithSched.medicine.foodRule,
                    durationDays = if (isAsNeeded || isOngoing) "" else (medWithSched.medicine.durationDays?.toString() ?: "7"),
                    intervalDays = if (isAsNeeded) 1 else medWithSched.medicine.intervalDays,
                    note = medWithSched.medicine.note ?: "",
                    imagePath = medWithSched.medicine.imagePath,
                    lineageId = medWithSched.medicine.lineageId,
                    stockCount = if (isAsNeeded) 0 else medWithSched.medicine.stockCount,
                    isAsNeeded = isAsNeeded,
                    isOngoing = isOngoing
                )
            )
        }

        // Fresh medicine for Card 2, all existing medicines preserved in draftPrescription
        _selectedMedicineIndex.value = null
        _draftMedicine.value = DraftMedicine()
        _draftPrescription.value = DraftPrescription(
            id = pres.id,
            date = pres.date,
            doctorName = pres.doctorName ?: "",
            location = pres.location ?: "",
            medicines = draftMeds,
            prescriptionImagePaths = pres.prescriptionImagePaths,
            note = pres.note ?: ""
        )
        _errorMessage.value = null
        _saveError.value = null
        _durationError.value = null
    }

    fun loadPrescriptionForEditingMedicine(
        prescriptionWithMedicines: com.mediciplanner.app.data.local.relation.PrescriptionWithMedicines,
        medicineId: String
    ) {
        _saveMode.value = PrescriptionSaveType.EDIT_MEDICINE
        val pres = prescriptionWithMedicines.prescription
        _editingPrescription.value = pres
        _editingPrescriptionId.value = pres.id
        _editingParentId.value = pres.parentId
        _editingMedicineId.value = medicineId
        _initialPage.value = 1
        val draftMeds = prescriptionWithMedicines.medicines.map { medWithSched ->
            val draftScheds = medWithSched.doseSchedules.mapIndexed { schedIdx, sWithRem ->
                val sched = sWithRem.doseSchedule
                DraftSchedule(
                    slot = sched.slot,
                    time = sched.time,
                    doseAmount = DoseAmountHelper.formatDoseAmount(sched.doseAmount, useBengaliDigits = false),
                    doseUnit = resolveScheduleDoseUnit(sched.doseUnit, medWithSched.medicine.type),
                    isExpanded = schedIdx == 0,
                    foodRule = sched.foodRuleOverride ?: sched.foodRule,
                    id = sched.id
                )
            }
            val isAsNeeded = medWithSched.medicine.isAsNeeded
            val isOngoing = !isAsNeeded && medWithSched.medicine.durationDays == null
            deriveCommonDosingFromSchedules(
                DraftMedicine(
                    name = medWithSched.medicine.name,
                    type = medWithSched.medicine.type,
                    strength = medWithSched.medicine.strength?.toString()?.removeSuffix(".0") ?: "",
                    strengthUnit = medWithSched.medicine.strengthUnit ?: "",
                    schedules = if (isAsNeeded) emptyList() else draftScheds,
                    foodRule = medWithSched.medicine.foodRule,
                    durationDays = if (isAsNeeded || isOngoing) "" else (medWithSched.medicine.durationDays?.toString() ?: "7"),
                    intervalDays = if (isAsNeeded) 1 else medWithSched.medicine.intervalDays,
                    note = medWithSched.medicine.note ?: "",
                    imagePath = medWithSched.medicine.imagePath,
                    lineageId = medWithSched.medicine.lineageId,
                    stockCount = if (isAsNeeded) 0 else medWithSched.medicine.stockCount,
                    isAsNeeded = isAsNeeded,
                    isOngoing = isOngoing
                )
            )
        }

        val targetIndex = prescriptionWithMedicines.medicines.indexOfFirst { it.medicine.id == medicineId }.coerceAtLeast(0)
        _selectedMedicineIndex.value = targetIndex
        _draftMedicine.value = draftMeds.getOrElse(targetIndex) { DraftMedicine() }
        _draftPrescription.value = DraftPrescription(
            id = pres.id,
            date = pres.date,
            doctorName = pres.doctorName ?: "",
            location = pres.location ?: "",
            medicines = draftMeds,
            prescriptionImagePaths = pres.prescriptionImagePaths,
            note = pres.note ?: ""
        )
        _errorMessage.value = null
        _saveError.value = null
        _durationError.value = null
        _intervalError.value = null
    }

    fun loadPrescriptionByIdForEditing(prescriptionId: String): kotlinx.coroutines.Job {
        _saveMode.value = PrescriptionSaveType.EDIT_PRESCRIPTION
        _editingPrescriptionId.value = prescriptionId
        _editingMedicineId.value = null
        _errorMessage.value = null
        _saveError.value = null
        _durationError.value = null
        _intervalError.value = null

        return viewModelScope.launch {
            val presWithMeds = prescriptionRepository.getPrescriptionWithMedicinesById(prescriptionId)
                ?: return@launch
            val targetPresWithMeds = if (presWithMeds.prescription.isLatest) {
                presWithMeds
            } else {
                prescriptionRepository.getLatestPrescriptionWithMedicinesByParentId(presWithMeds.prescription.parentId)
                    ?: presWithMeds
            }
            loadPrescriptionForEditing(targetPresWithMeds)
        }
    }

    fun loadMedicineForEdit(medicineId: String): kotlinx.coroutines.Job {
        _saveMode.value = PrescriptionSaveType.EDIT_MEDICINE
        _editingMedicineId.value = medicineId
        _initialPage.value = 1
        _errorMessage.value = null
        _saveError.value = null
        _durationError.value = null
        _intervalError.value = null

        return viewModelScope.launch {
            val medicine = prescriptionRepository.getMedicineById(medicineId) ?: return@launch
            val presWithMeds = prescriptionRepository.getPrescriptionWithMedicinesById(medicine.prescriptionId)
                ?: return@launch
            val targetPresWithMeds = if (presWithMeds.prescription.isLatest) {
                presWithMeds
            } else {
                prescriptionRepository.getLatestPrescriptionWithMedicinesByParentId(presWithMeds.prescription.parentId)
                    ?: presWithMeds
            }
            val resolvedMedicineId = if (targetPresWithMeds.medicines.any { it.medicine.id == medicineId }) {
                medicineId
            } else {
                targetPresWithMeds.medicines.firstOrNull {
                    medicine.lineageId != null && it.medicine.lineageId == medicine.lineageId
                }?.medicine?.id ?: medicineId
            }
            loadPrescriptionForEditingMedicine(targetPresWithMeds, resolvedMedicineId)
        }
    }

    fun deletePrescription(prescriptionId: String, onDeleted: () -> Unit = {}): kotlinx.coroutines.Job {
        return viewModelScope.launch {
            try {
                val pendingReminderIds = reminderRepository?.getPendingReminderIdsByPrescriptionId(prescriptionId).orEmpty()
                prescriptionRepository.deletePrescriptionById(prescriptionId)
                if (pendingReminderIds.isNotEmpty()) {
                    if (reminderScheduler != null) {
                        for (reminderId in pendingReminderIds) {
                            reminderScheduler.cancelReminder(reminderId)
                        }
                    } else {
                        if (BuildConfig.DEBUG) {
                            Log.d(
                                "PrescriptionCarouselVM",
                                "reminderScheduler is null; skipping alarm cancellation for deleted prescription"
                            )
                        }
                    }
                }
                if (_editingPrescriptionId.value == prescriptionId) {
                    resetDraft()
                }
                onDeleted()
            } catch (e: Exception) {
                _errorMessage.value = e.localizedMessage
            }
        }
    }

    fun deleteMedicine(medicine: MedicineEntity, onDeleted: () -> Unit = {}): kotlinx.coroutines.Job {
        return viewModelScope.launch {
            try {
                val pendingReminderIds = reminderRepository?.getPendingReminderIdsByMedicineId(medicine.id).orEmpty()
                prescriptionRepository.deleteMedicine(medicine)
                if (pendingReminderIds.isNotEmpty()) {
                    if (reminderScheduler != null) {
                        for (reminderId in pendingReminderIds) {
                            reminderScheduler.cancelReminder(reminderId)
                        }
                    } else {
                        if (BuildConfig.DEBUG) {
                            Log.d(
                                "PrescriptionCarouselVM",
                                "reminderScheduler is null; skipping alarm cancellation for deleted medicine"
                            )
                        }
                    }
                }
                onDeleted()
            } catch (e: Exception) {
                _errorMessage.value = e.localizedMessage
            }
        }
    }

    fun loadForEditing(
        medicine: MedicineEntity,
        schedules: List<DoseScheduleEntity>,
        prescription: PrescriptionEntity? = null
    ) {
        _saveMode.value = PrescriptionSaveType.EDIT_MEDICINE
        _editingPrescription.value = prescription
        _editingPrescriptionId.value = prescription?.id ?: medicine.prescriptionId
        _editingParentId.value = prescription?.parentId
        _editingMedicineId.value = medicine.id
        _initialPage.value = 1
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        _draftPrescription.value = DraftPrescription(
            id = prescription?.id,
            date = prescription?.date ?: todayStr,
            doctorName = prescription?.doctorName ?: "",
            location = prescription?.location ?: "",
            medicines = emptyList(),
            prescriptionImagePaths = prescription?.prescriptionImagePaths ?: emptyList(),
            note = prescription?.note ?: ""
        )
        val draftSchedules = schedules.mapIndexed { schedIdx, sched ->
            DraftSchedule(
                slot = sched.slot,
                time = sched.time,
                doseAmount = DoseAmountHelper.formatDoseAmount(sched.doseAmount, useBengaliDigits = false),
                doseUnit = resolveScheduleDoseUnit(sched.doseUnit, medicine.type),
                isExpanded = schedIdx == 0,
                foodRule = sched.foodRuleOverride ?: sched.foodRule,
                id = sched.id
            )
        }
        val defaultDoseUnit = getDoseUnitsForType(medicine.type).firstOrNull() ?: str(R.string.unit_ti)
            val isOngoing = !medicine.isAsNeeded && medicine.durationDays == null
        _draftMedicine.value = deriveCommonDosingFromSchedules(
            DraftMedicine(
                name = medicine.name,
                type = medicine.type,
                strength = medicine.strength?.toString()?.removeSuffix(".0") ?: "",
                strengthUnit = medicine.strengthUnit ?: "",
                schedules = if (medicine.isAsNeeded) {
                    emptyList()
                } else if (draftSchedules.isNotEmpty()) {
                    draftSchedules
                } else {
                    listOf(
                        DraftSchedule(
                            slot = DoseSlot.MORNING,
                            time = "08:00",
                            doseAmount = "1",
                            doseUnit = defaultDoseUnit,
                            isExpanded = true,
                            foodRule = medicine.foodRule
                        )
                    )
                },
                foodRule = medicine.foodRule,
                durationDays = if (medicine.isAsNeeded || isOngoing) "" else (medicine.durationDays?.toString() ?: "7"),
                intervalDays = if (medicine.isAsNeeded) 1 else medicine.intervalDays,
                note = medicine.note ?: "",
                imagePath = medicine.imagePath,
                lineageId = medicine.lineageId,
                stockCount = if (medicine.isAsNeeded) 0 else medicine.stockCount,
                isAsNeeded = medicine.isAsNeeded,
                isOngoing = isOngoing
            )
        )
        _errorMessage.value = null
        _saveError.value = null
    }
}

class PrescriptionCarouselViewModelFactory(
    private val repository: PrescriptionRepository,
    private val reminderRepository: ReminderRepository? = null,
    private val reminderScheduler: ReminderScheduler? = null,
    private val themePreferences: ThemePreferences? = null,
    private val ocrHelper: OcrHelper? = null,
    private val activePatientRepository: ActivePatientRepository? = null,
    private val filesDir: File? = null,
    private val appContext: Context? = null
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
        val savedStateHandle = runCatching { extras.createSavedStateHandle() }
            .getOrElse { SavedStateHandle() }
        return PrescriptionCarouselViewModel(
            prescriptionRepository = repository,
            reminderRepository = reminderRepository,
            reminderScheduler = reminderScheduler,
            themePreferences = themePreferences,
            ocrHelper = ocrHelper,
            activePatientRepository = activePatientRepository,
            savedStateHandle = savedStateHandle,
            filesDir = filesDir,
            appContext = appContext
        ) as T
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return PrescriptionCarouselViewModel(
            prescriptionRepository = repository,
            reminderRepository = reminderRepository,
            reminderScheduler = reminderScheduler,
            themePreferences = themePreferences,
            ocrHelper = ocrHelper,
            activePatientRepository = activePatientRepository,
            savedStateHandle = SavedStateHandle(),
            filesDir = filesDir,
            appContext = appContext
        ) as T
    }
}
