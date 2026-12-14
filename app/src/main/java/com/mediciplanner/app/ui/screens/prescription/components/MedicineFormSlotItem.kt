package com.mediciplanner.app.ui.screens.prescription.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mediciplanner.app.R
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.core.util.DoseAmountHelper
import com.mediciplanner.app.core.util.formatTime
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.ui.screens.prescription.DraftSchedule
import com.mediciplanner.app.ui.screens.prescription.buildSlotCollapsedSummary
import com.mediciplanner.app.ui.screens.prescription.getDoseAmountHelperResId
import com.mediciplanner.app.ui.screens.prescription.getDoseAmountPlaceholderResId
import com.mediciplanner.app.ui.screens.prescription.getDoseSlotResId
import com.mediciplanner.app.ui.screens.prescription.getFoodRuleLabelResId
import com.mediciplanner.app.ui.screens.prescription.getFoodRuleResId
import com.mediciplanner.app.ui.screens.prescription.isDraftScheduleIncomplete
import com.mediciplanner.app.ui.screens.prescription.resolveDisplayDoseUnit

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MedicineFormSlotItem(
    medicineIndex: Int,
    schedule: DraftSchedule,
    medicineType: MedicineType?,
    availableDoseUnits: List<String>,
    is24Hour: Boolean,
    showError: Boolean,
    onTimeClick: () -> Unit,
    onDoseAmountChanged: (String) -> Unit,
    onDoseUnitChanged: (String) -> Unit,
    onFoodRuleChanged: (FoodRule) -> Unit,
    isExpanded: Boolean = schedule.isExpanded,
    onToggleExpanded: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val slotTag = schedule.slot.name.lowercase()
    val slotTitle = stringResource(getDoseSlotResId(schedule.slot))

    val isTimeMissing = showError && schedule.time.isBlank()
    val isAmountEmpty = schedule.doseAmount.isBlank()
    val isAmountInvalid = !isAmountEmpty && DoseAmountHelper.parseDoseAmount(schedule.doseAmount) == null
    val hasAmountError = showError && (isAmountEmpty || isAmountInvalid)
    val isUnitEmpty = showError && schedule.doseUnit.isBlank()
    val isFoodRuleMissing = showError && schedule.foodRule == null
    val isIncomplete = isDraftScheduleIncomplete(schedule)
    val displayDoseUnit = resolveDisplayDoseUnit(schedule.doseUnit, medicineType)
    val fieldShape = RoundedCornerShape(16.dp)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("medicine_form_${medicineIndex}_slot_section_$slotTag"),
        shape = fieldShape,
        color = MediciTheme.colors.primaryContainer.copy(alpha = 0.18f),
        border = BorderStroke(
            width = 1.dp,
            color = if (!isExpanded && isIncomplete) {
                MediciTheme.colors.warning.copy(alpha = 0.7f)
            } else {
                MediciTheme.colors.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onToggleExpanded)
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .testTag("medicine_form_${medicineIndex}_slot_header_$slotTag"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = slotTitle,
                    tint = if (!isExpanded && isIncomplete) {
                        MediciTheme.colors.warning
                    } else {
                        MediciTheme.colors.primary
                    },
                    modifier = Modifier.size(18.dp)
                )
                if (isExpanded) {
                    Text(
                        text = slotTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MediciTheme.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    val summaryText = buildSlotCollapsedSummary(
                        schedule = schedule,
                        medicineType = medicineType,
                        is24Hour = is24Hour
                    )
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MediciTheme.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("medicine_form_${medicineIndex}_slot_summary_$slotTag")
                    )
                    if (isIncomplete) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MediciTheme.colors.warning.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, MediciTheme.colors.warning)
                        ) {
                            Text(
                                text = stringResource(R.string.slot_incomplete_badge),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MediciTheme.colors.warning,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                                    .testTag("medicine_form_${medicineIndex}_slot_incomplete_$slotTag")
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onToggleExpanded,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("medicine_form_${medicineIndex}_slot_toggle_$slotTag")
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = stringResource(
                            if (isExpanded) R.string.slot_collapse else R.string.slot_expand
                        ),
                        tint = MediciTheme.colors.primary
                    )
                }
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 4.dp)
                ) {
                    // Time Picker Row
                    val formattedTime = formatTime(schedule.time, is24Hour)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(fieldShape)
                            .border(
                                width = 1.dp,
                                color = if (isTimeMissing) MediciTheme.colors.warning else MediciTheme.colors.outline,
                                shape = fieldShape
                            )
                            .background(
                                color = MediciTheme.colors.surface,
                                shape = fieldShape
                            )
                            .clickable(onClick = onTimeClick)
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("medicine_form_${medicineIndex}_slot_time_$slotTag"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.field_time_picker),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isTimeMissing) MediciTheme.colors.warning else MediciTheme.colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccessTime,
                                contentDescription = stringResource(R.string.field_time_picker),
                                tint = if (isTimeMissing) MediciTheme.colors.warning else MediciTheme.colors.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = formattedTime.ifBlank { stringResource(R.string.field_select_time) },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (formattedTime.isBlank()) {
                                    if (isTimeMissing) MediciTheme.colors.warning else MediciTheme.colors.textSecondary
                                } else {
                                    MediciTheme.colors.textPrimary
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (isTimeMissing) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.error_time_required),
                            style = MaterialTheme.typography.labelSmall,
                            color = MediciTheme.colors.warning,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(start = 4.dp)
                                .testTag("medicine_form_${medicineIndex}_error_time_$slotTag")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Dose Amount (Decimal / Fraction) + Auto-synced unit badge
                    OutlinedTextField(
                        value = schedule.doseAmount,
                        onValueChange = onDoseAmountChanged,
                        label = {
                            Text(
                                text = stringResource(R.string.field_dose_amount),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        placeholder = {
                            Text(
                                text = stringResource(getDoseAmountPlaceholderResId(medicineType)),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        trailingIcon = if (displayDoseUnit.isNotBlank()) {
                            {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MediciTheme.colors.primaryContainer,
                                    modifier = Modifier.padding(end = 8.dp)
                                ) {
                                    Text(
                                        text = displayDoseUnit,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MediciTheme.colors.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                            .testTag("medicine_form_${medicineIndex}_dose_unit_badge_$slotTag")
                                    )
                                }
                            }
                        } else {
                            null
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        isError = hasAmountError,
                        shape = fieldShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MediciTheme.colors.primary,
                            unfocusedBorderColor = if (hasAmountError) {
                                MediciTheme.colors.warning
                            } else {
                                MediciTheme.colors.outline
                            },
                            errorBorderColor = MediciTheme.colors.warning,
                            errorLabelColor = MediciTheme.colors.warning,
                            focusedTextColor = MediciTheme.colors.textPrimary,
                            unfocusedTextColor = MediciTheme.colors.textPrimary,
                            focusedLabelColor = MediciTheme.colors.primary,
                            unfocusedLabelColor = MediciTheme.colors.textSecondary,
                            focusedContainerColor = MediciTheme.colors.surface,
                            unfocusedContainerColor = MediciTheme.colors.surface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("medicine_form_${medicineIndex}_dose_amount_$slotTag")
                    )

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(getDoseAmountHelperResId(medicineType)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MediciTheme.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .testTag("medicine_form_${medicineIndex}_dose_amount_helper_$slotTag")
                    )

                    val parsedDoseAmount = DoseAmountHelper.parseDoseAmount(schedule.doseAmount)
                    if (parsedDoseAmount != null && parsedDoseAmount > 20.0) {
                        val formattedAmount = DoseAmountHelper.formatDoseAmount(parsedDoseAmount, useBengaliDigits = false)
                        val unitLabel = schedule.doseUnit.trim().ifBlank { "pcs" }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.warning_dose_amount_high, formattedAmount, unitLabel),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MediciTheme.colors.warning,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(start = 4.dp)
                                .testTag("medicine_form_${medicineIndex}_warning_dose_amount_high_$slotTag")
                        )
                    }

                    if (showError && isAmountEmpty) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.error_dose_amount_required),
                            style = MaterialTheme.typography.labelSmall,
                            color = MediciTheme.colors.warning,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("medicine_form_${medicineIndex}_error_dose_amount_$slotTag")
                        )
                    } else if (showError && isAmountInvalid) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.error_dose_amount_invalid),
                            style = MaterialTheme.typography.labelSmall,
                            color = MediciTheme.colors.warning,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("medicine_form_${medicineIndex}_error_dose_amount_$slotTag")
                        )
                    }

                    if (isUnitEmpty) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.error_dose_unit_required),
                            style = MaterialTheme.typography.labelSmall,
                            color = MediciTheme.colors.warning,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("medicine_form_${medicineIndex}_error_dose_unit_$slotTag")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Food Rule Chips (আগে / পরে / সাথে / খালি পেটে)
                    Text(
                        text = stringResource(getFoodRuleLabelResId(medicineType)),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MediciTheme.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("medicine_form_${medicineIndex}_food_rule_row_$slotTag"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FoodRule.entries.forEach { rule ->
                            val isSelected = schedule.foodRule == rule
                            FilterChip(
                                selected = isSelected,
                                onClick = { onFoodRuleChanged(rule) },
                                label = {
                                    Text(
                                        text = stringResource(getFoodRuleResId(rule)),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                shape = fieldShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MediciTheme.colors.primaryContainer,
                                    selectedLabelColor = MediciTheme.colors.primary,
                                    containerColor = MediciTheme.colors.surface,
                                    labelColor = MediciTheme.colors.textPrimary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    borderColor = MediciTheme.colors.outline,
                                    selectedBorderColor = MediciTheme.colors.primary,
                                    borderWidth = 1.dp,
                                    selectedBorderWidth = 1.5.dp
                                ),
                                modifier = Modifier.testTag("medicine_form_${medicineIndex}_food_rule_${slotTag}_${rule.name.lowercase()}")
                            )
                        }
                    }

                    if (isFoodRuleMissing) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.food_rule_required),
                            style = MaterialTheme.typography.labelSmall,
                            color = MediciTheme.colors.warning,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("medicine_form_${medicineIndex}_error_food_rule_$slotTag")
                        )
                    }
                }
            }
        }
    }
}
