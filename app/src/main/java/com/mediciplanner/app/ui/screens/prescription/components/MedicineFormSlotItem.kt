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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mediciplanner.app.R
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.core.theme.accessiblePrimaryAccent
import com.mediciplanner.app.core.theme.accessibleSemanticAccent
import com.mediciplanner.app.core.util.DoseAmountHelper
import androidx.compose.foundation.rememberScrollState
import com.mediciplanner.app.ui.components.RegisterDropdownFocusScrim
import com.mediciplanner.app.ui.components.verticalScrollbar
import com.mediciplanner.app.core.util.UnitHelper
import com.mediciplanner.app.core.util.formatTime
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.ui.screens.prescription.DraftSchedule
import com.mediciplanner.app.ui.screens.prescription.MedicineErrorField
import com.mediciplanner.app.ui.screens.prescription.buildSlotCollapsedSummary
import com.mediciplanner.app.ui.screens.prescription.getDoseAmountHelperResId
import com.mediciplanner.app.ui.screens.prescription.getDoseAmountLabelResId
import com.mediciplanner.app.ui.screens.prescription.getDoseAmountPlaceholderResId
import com.mediciplanner.app.ui.screens.prescription.getDoseSlotResId
import com.mediciplanner.app.ui.screens.prescription.getFoodRuleFieldLabelResId
import com.mediciplanner.app.ui.screens.prescription.getFoodRuleResId
import com.mediciplanner.app.ui.screens.prescription.getSelectableDoseUnitsForType
import com.mediciplanner.app.ui.screens.prescription.isDraftScheduleIncomplete
import com.mediciplanner.app.ui.screens.prescription.resolveDisplayDoseUnit
import com.mediciplanner.app.ui.screens.prescription.resolveScheduleDoseUnit

@OptIn(ExperimentalMaterial3Api::class)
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
    onOverrideChanged: (Boolean) -> Unit = {},
    showPerSlotOverrideControls: Boolean = true,
    jumpRequest: ValidationFieldJumpRequest? = null,
    onJumpRequestConsumed: (Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val slotTag = schedule.slot.name.lowercase()
    val slotTitle = stringResource(getDoseSlotResId(schedule.slot))
    val timeBringIntoView = remember { BringIntoViewRequester() }
    val doseBringIntoView = remember { BringIntoViewRequester() }
    val foodRuleBringIntoView = remember { BringIntoViewRequester() }
    val doseFocusRequester = remember { FocusRequester() }
    var lastHandledJumpToken by remember { mutableLongStateOf(-1L) }

    val isTimeMissing = showError && schedule.time.isBlank()
    val isAmountEmpty = schedule.doseAmount.isBlank()
    val isAmountInvalid = !isAmountEmpty && DoseAmountHelper.parseDoseAmount(schedule.doseAmount) == null
    val hasAmountError = showError && (isAmountEmpty || isAmountInvalid)
    val effectiveDoseUnit = resolveScheduleDoseUnit(schedule.doseUnit, medicineType)
    val isUnitEmpty = showError && effectiveDoseUnit.isBlank()
    val isFoodRuleMissing = showError && schedule.foodRule == null
    val isIncomplete = schedule.isCustomOverride &&
        isDraftScheduleIncomplete(schedule, medicineType)
    val displayDoseUnit = resolveDisplayDoseUnit(effectiveDoseUnit, medicineType)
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
                MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning).copy(alpha = 0.7f)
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
                    .clickable {
                        focusManager.clearFocus()
                        onToggleExpanded()
                    }
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .testTag("medicine_form_${medicineIndex}_slot_header_$slotTag"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = slotTitle,
                    tint = if (!isExpanded && isIncomplete) {
                        MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)
                    } else {
                        MediciTheme.colors.accessiblePrimaryAccent()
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
                            border = BorderStroke(1.dp, MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning))
                        ) {
                            Text(
                                text = stringResource(R.string.slot_incomplete_badge),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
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
                    onClick = {
                        focusManager.clearFocus()
                        onToggleExpanded()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("medicine_form_${medicineIndex}_slot_toggle_$slotTag")
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = stringResource(
                            if (isExpanded) R.string.slot_collapse else R.string.slot_expand
                        ),
                        tint = MediciTheme.colors.accessiblePrimaryAccent()
                    )
                }
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                LaunchedEffect(jumpRequest?.token, isExpanded) {
                    val req = jumpRequest ?: return@LaunchedEffect
                    if (!isExpanded || req.slot != schedule.slot || req.token == lastHandledJumpToken) {
                        return@LaunchedEffect
                    }
                    lastHandledJumpToken = req.token
                    if (req.waitForCardExpand || req.waitForSlotExpand) {
                        awaitFrameDelay(360L)
                    }
                    withFrameNanos { }
                    when (req.field) {
                        MedicineErrorField.SLOT_TIME -> {
                            timeBringIntoView.bringIntoView()
                        }
                        MedicineErrorField.SLOT_DOSE_AMOUNT -> {
                            if (schedule.isCustomOverride) {
                                doseBringIntoView.bringIntoView()
                                runCatching { doseFocusRequester.requestFocus() }
                            }
                        }
                        MedicineErrorField.SLOT_DOSE_UNIT -> {
                            if (schedule.isCustomOverride) {
                                doseBringIntoView.bringIntoView()
                            }
                        }
                        MedicineErrorField.SLOT_FOOD_RULE -> {
                            if (schedule.isCustomOverride) {
                                foodRuleBringIntoView.bringIntoView()
                            }
                        }
                        else -> Unit
                    }
                    onJumpRequestConsumed(req.token)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 4.dp)
                ) {
                    // Time Picker Row
                    val formattedTime = formatTime(schedule.time, is24Hour)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .bringIntoViewRequester(timeBringIntoView)
                    ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(fieldShape)
                            .border(
                                width = 1.dp,
                                color = if (isTimeMissing) {
                                    MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)
                                } else {
                                    MediciTheme.colors.outline
                                },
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AccessTime,
                                contentDescription = null,
                                tint = if (isTimeMissing) {
                                    MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.field_time_picker),
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isTimeMissing) {
                                    MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)
                                } else {
                                    MediciTheme.colors.textSecondary
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = formattedTime.ifBlank { stringResource(R.string.field_select_time) },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (formattedTime.isBlank()) {
                                if (isTimeMissing) {
                                    MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)
                                } else {
                                    MediciTheme.colors.textSecondary
                                }
                            } else {
                                MediciTheme.colors.textPrimary
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (isTimeMissing) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.error_time_required),
                            style = MaterialTheme.typography.labelSmall,
                            color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(start = 4.dp)
                                .testTag("medicine_form_${medicineIndex}_error_time_$slotTag")
                        )
                    }
                    }

                    if (!schedule.isCustomOverride) {
                        if (showPerSlotOverrideControls) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        focusManager.clearFocus()
                                        onOverrideChanged(true)
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(
                                        width = 1.dp,
                                        color = MediciTheme.colors.accessiblePrimaryAccent().copy(alpha = 0.55f)
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("medicine_form_${medicineIndex}_slot_override_button_$slotTag")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Tune,
                                        contentDescription = null,
                                        tint = MediciTheme.colors.accessiblePrimaryAccent(),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text(
                                        text = stringResource(R.string.slot_override_button),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MediciTheme.colors.accessiblePrimaryAccent(),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    } else {
                    Spacer(modifier = Modifier.height(10.dp))

                    // Dose Amount (Decimal / Fraction) + Auto-synced unit pill (or dropdown for SYRUP/INJECTION/DROPS)
                    val unitChoices = getSelectableDoseUnitsForType(
                        type = medicineType,
                        availableUnits = availableDoseUnits.ifEmpty { UnitHelper.getDoseUnitsForType(medicineType) }
                    )
                    val isUnitDropdownEnabled = unitChoices.size > 1
                    var unitMenuExpanded by remember(medicineType, schedule.slot) { mutableStateOf(false) }
                    RegisterDropdownFocusScrim(unitMenuExpanded)
                    LaunchedEffect(isExpanded) {
                        if (!isExpanded) {
                            unitMenuExpanded = false
                        }
                    }
                    LaunchedEffect(unitMenuExpanded) {
                        if (unitMenuExpanded) {
                            withFrameNanos {}
                            doseBringIntoView.bringIntoView()
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .bringIntoViewRequester(doseBringIntoView)
                    ) {
                    OutlinedTextField(
                        value = schedule.doseAmount,
                        onValueChange = onDoseAmountChanged,
                        label = {
                            Text(
                                text = stringResource(getDoseAmountLabelResId(medicineType)),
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
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Medication,
                                contentDescription = null,
                                tint = if (hasAmountError) {
                                    MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = if (displayDoseUnit.isNotBlank()) {
                            {
                                if (isUnitDropdownEnabled) {
                                    Box(modifier = Modifier.padding(end = 8.dp)) {
                                        Surface(
                                            onClick = { unitMenuExpanded = true },
                                            shape = RoundedCornerShape(12.dp),
                                            color = MediciTheme.colors.primaryContainer,
                                            border = BorderStroke(1.dp, MediciTheme.colors.accessiblePrimaryAccent().copy(alpha = 0.35f)),
                                            modifier = Modifier.testTag(
                                                "medicine_form_${medicineIndex}_dose_unit_dropdown_$slotTag"
                                            )
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
                                            ) {
                                                Text(
                                                    text = displayDoseUnit,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MediciTheme.colors.accessiblePrimaryAccent(),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.testTag(
                                                        "medicine_form_${medicineIndex}_dose_unit_badge_$slotTag"
                                                    )
                                                )
                                                Icon(
                                                    imageVector = Icons.Default.ArrowDropDown,
                                                    contentDescription = stringResource(R.string.dose_unit_select_desc),
                                                    tint = MediciTheme.colors.accessiblePrimaryAccent(),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }

                                        DropdownMenu(
                                            expanded = unitMenuExpanded,
                                            onDismissRequest = { unitMenuExpanded = false }
                                        ) {
                                            unitChoices.forEach { unit ->
                                                val isSelected = effectiveDoseUnit == unit
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            text = resolveDisplayDoseUnit(unit, medicineType),
                                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                            color = if (isSelected) {
                                                                MediciTheme.colors.accessiblePrimaryAccent()
                                                            } else {
                                                                MediciTheme.colors.textPrimary
                                                            }
                                                        )
                                                    },
                                                    onClick = {
                                                        unitMenuExpanded = false
                                                        onDoseUnitChanged(unit)
                                                    },
                                                    modifier = Modifier.testTag(
                                                        "medicine_form_${medicineIndex}_dose_unit_option_${slotTag}_${unit.lowercase()}"
                                                    )
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MediciTheme.colors.primaryContainer,
                                        modifier = Modifier.padding(end = 8.dp)
                                    ) {
                                        Text(
                                            text = displayDoseUnit,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MediciTheme.colors.accessiblePrimaryAccent(),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                                .testTag("medicine_form_${medicineIndex}_dose_unit_badge_$slotTag")
                                        )
                                    }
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
                            focusedBorderColor = MediciTheme.colors.accessiblePrimaryAccent(),
                            unfocusedBorderColor = if (hasAmountError) {
                                MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)
                            } else {
                                MediciTheme.colors.outline
                            },
                            errorBorderColor = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                            errorLabelColor = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                            focusedTextColor = MediciTheme.colors.textPrimary,
                            unfocusedTextColor = MediciTheme.colors.textPrimary,
                            focusedLabelColor = MediciTheme.colors.accessiblePrimaryAccent(),
                            unfocusedLabelColor = MediciTheme.colors.textSecondary,
                            focusedContainerColor = MediciTheme.colors.surface,
                            unfocusedContainerColor = MediciTheme.colors.surface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(doseFocusRequester)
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
                        val unitLabel = effectiveDoseUnit.ifBlank { "pcs" }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.warning_dose_amount_high, formattedAmount, unitLabel),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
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
                            color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("medicine_form_${medicineIndex}_error_dose_amount_$slotTag")
                        )
                    } else if (showError && isAmountInvalid) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.error_dose_amount_invalid),
                            style = MaterialTheme.typography.labelSmall,
                            color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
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
                            color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("medicine_form_${medicineIndex}_error_dose_unit_$slotTag")
                        )
                    }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Food Rule ExposedDropdownMenuBox (আগে / পরে / সাথে / খালি পেটে / যেকোনো সময়)
                    var foodRuleDropdownExpanded by remember(schedule.slot) { mutableStateOf(false) }
                    RegisterDropdownFocusScrim(foodRuleDropdownExpanded)
                    LaunchedEffect(isExpanded) {
                        if (!isExpanded) {
                            foodRuleDropdownExpanded = false
                        }
                    }
                    LaunchedEffect(foodRuleDropdownExpanded) {
                        if (foodRuleDropdownExpanded) {
                            withFrameNanos {}
                            foodRuleBringIntoView.bringIntoView()
                        }
                    }
                    val selectedFoodRuleText = schedule.foodRule?.let {
                        stringResource(getFoodRuleResId(it))
                    } ?: ""

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .bringIntoViewRequester(foodRuleBringIntoView)
                    ) {
                    ExposedDropdownMenuBox(
                        expanded = foodRuleDropdownExpanded,
                        onExpandedChange = { foodRuleDropdownExpanded = it },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = selectedFoodRuleText,
                            onValueChange = {},
                            readOnly = true,
                            singleLine = false,
                            maxLines = 2,
                            isError = isFoodRuleMissing,
                            label = {
                                Text(
                                    text = stringResource(getFoodRuleFieldLabelResId(medicineType)),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Restaurant,
                                    contentDescription = null,
                                    tint = if (isFoodRuleMissing) {
                                        MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = foodRuleDropdownExpanded)
                            },
                            shape = fieldShape,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MediciTheme.colors.accessiblePrimaryAccent(),
                                unfocusedBorderColor = if (isFoodRuleMissing) {
                                    MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)
                                } else {
                                    MediciTheme.colors.outline
                                },
                                errorBorderColor = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                                errorLabelColor = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                                focusedTextColor = MediciTheme.colors.textPrimary,
                                unfocusedTextColor = MediciTheme.colors.textPrimary,
                                focusedLabelColor = MediciTheme.colors.accessiblePrimaryAccent(),
                                unfocusedLabelColor = if (isFoodRuleMissing) {
                                    MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)
                                } else {
                                    MediciTheme.colors.textSecondary
                                },
                                focusedContainerColor = MediciTheme.colors.surface,
                                unfocusedContainerColor = MediciTheme.colors.surface
                            ),
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("medicine_form_${medicineIndex}_food_rule_dropdown_$slotTag")
                        )

                        val foodRuleMenuScrollState = rememberScrollState()
                        LaunchedEffect(foodRuleDropdownExpanded) {
                            if (foodRuleDropdownExpanded) {
                                foodRuleMenuScrollState.scrollTo(0)
                            }
                        }
                        ExposedDropdownMenu(
                            expanded = foodRuleDropdownExpanded,
                            onDismissRequest = { foodRuleDropdownExpanded = false },
                            scrollState = foodRuleMenuScrollState,
                            shape = RoundedCornerShape(16.dp),
                            containerColor = MediciTheme.colors.surface,
                            tonalElevation = 2.dp,
                            shadowElevation = 4.dp,
                            border = BorderStroke(1.dp, MediciTheme.colors.outlineVariant),
                            modifier = Modifier
                                .heightIn(max = 280.dp)
                                .verticalScrollbar(foodRuleMenuScrollState)
                                .testTag("medicine_form_${medicineIndex}_food_rule_menu_$slotTag")
                        ) {
                            FoodRule.entries.forEach { rule ->
                                val isSelected = schedule.foodRule == rule
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(getFoodRuleResId(rule)),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = if (isSelected) {
                                                MediciTheme.colors.accessiblePrimaryAccent()
                                            } else {
                                                MediciTheme.colors.textPrimary
                                            },
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    trailingIcon = if (isSelected) {
                                        {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                tint = MediciTheme.colors.accessiblePrimaryAccent()
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        foodRuleDropdownExpanded = false
                                        onFoodRuleChanged(rule)
                                    },
                                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                                    modifier = Modifier
                                        .background(
                                            if (isSelected) {
                                                MediciTheme.colors.primaryContainer.copy(alpha = 0.4f)
                                            } else {
                                                MediciTheme.colors.surface
                                            }
                                        )
                                        .testTag("medicine_form_${medicineIndex}_food_rule_option_${slotTag}_${rule.name.lowercase()}")
                                )
                            }
                        }
                    }

                    if (schedule.foodRule == null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.food_rule_helper_unselected),
                            style = MaterialTheme.typography.labelSmall,
                            color = MediciTheme.colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(start = 4.dp)
                                .testTag("medicine_form_${medicineIndex}_food_rule_helper_$slotTag")
                        )
                    }

                    if (isFoodRuleMissing) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.food_rule_required),
                            style = MaterialTheme.typography.labelSmall,
                            color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("medicine_form_${medicineIndex}_error_food_rule_$slotTag")
                        )
                    }
                    }

                    if (showPerSlotOverrideControls) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = {
                                    focusManager.clearFocus()
                                    onOverrideChanged(false)
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("medicine_form_${medicineIndex}_slot_reset_common_button_$slotTag")
                            ) {
                                Text(
                                    text = stringResource(R.string.slot_reset_common_button),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MediciTheme.colors.accessiblePrimaryAccent(),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    }
                }
            }
        }
    }
}
