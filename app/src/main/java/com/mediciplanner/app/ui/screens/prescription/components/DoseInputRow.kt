package com.mediciplanner.app.ui.screens.prescription.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mediciplanner.app.R
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.core.theme.accessiblePrimaryAccent
import com.mediciplanner.app.core.theme.accessiblePrimaryAccentOnContainer
import com.mediciplanner.app.core.util.DoseAmountHelper
import com.mediciplanner.app.core.util.UnitHelper
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.ui.screens.prescription.DraftSchedule
import com.mediciplanner.app.ui.screens.prescription.getDoseAmountHelperResId
import com.mediciplanner.app.ui.screens.prescription.getDoseAmountLabelResId
import com.mediciplanner.app.ui.screens.prescription.getDoseAmountPlaceholderResId
import com.mediciplanner.app.ui.screens.prescription.getSelectableDoseUnitsForType
import com.mediciplanner.app.ui.screens.prescription.resolveDisplayDoseUnit

/**
 * Focused Dose Input component for Card 3 with auto-synced unit badge (or dropdown for SYRUP/INJECTION/DROPS).
 */
@Composable
fun DoseInputRow(
    schedule: DraftSchedule,
    availableUnits: List<String>,
    onAmountChanged: (String) -> Unit,
    onUnitChanged: (String) -> Unit,
    medicineType: MedicineType? = null,
    showError: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isAmountEmpty = schedule.doseAmount.isBlank()
    val isAmountInvalid = !isAmountEmpty && DoseAmountHelper.parseDoseAmount(schedule.doseAmount) == null
    val hasAmountError = isAmountEmpty || isAmountInvalid
    val slotTag = schedule.slot.name.lowercase()
    val displayDoseUnit = resolveDisplayDoseUnit(schedule.doseUnit, medicineType)
    val unitChoices = getSelectableDoseUnitsForType(
        type = medicineType,
        availableUnits = availableUnits.ifEmpty { UnitHelper.getDoseUnitsForType(medicineType) }
    )
    val isUnitDropdownEnabled = unitChoices.size > 1
    var unitMenuExpanded by remember(medicineType, schedule.slot) { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Full width OutlinedTextField for Dose Amount with auto-synced unit pill/dropdown
        OutlinedTextField(
            value = schedule.doseAmount,
            onValueChange = onAmountChanged,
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
            trailingIcon = if (displayDoseUnit.isNotBlank()) {
                {
                    if (isUnitDropdownEnabled) {
                        Box(modifier = Modifier.padding(end = 8.dp)) {
                            Surface(
                                onClick = { unitMenuExpanded = true },
                                shape = RoundedCornerShape(12.dp),
                                color = MediciTheme.tokens.primaryContainer,
                                border = BorderStroke(1.dp, MediciTheme.tokens.accessiblePrimaryAccentOnContainer().copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("dose_unit_dropdown_$slotTag")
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
                                        color = MediciTheme.tokens.accessiblePrimaryAccentOnContainer(),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("dose_unit_badge_$slotTag")
                                    )
                                    Icon(
                                        imageVector = Icons.Default.ArrowDropDown,
                                        contentDescription = stringResource(R.string.dose_unit_select_desc),
                                        tint = MediciTheme.tokens.accessiblePrimaryAccentOnContainer(),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = unitMenuExpanded,
                                onDismissRequest = { unitMenuExpanded = false },
                                shape = RoundedCornerShape(16.dp),
                                containerColor = MediciTheme.tokens.surface,
                                tonalElevation = 2.dp,
                                shadowElevation = 4.dp,
                                border = BorderStroke(1.dp, MediciTheme.tokens.outlineVariant)
                            ) {
                                unitChoices.forEach { unit ->
                                    val isSelected = schedule.doseUnit == unit ||
                                        (schedule.doseUnit.isBlank() && unit == unitChoices.first())
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = resolveDisplayDoseUnit(unit, medicineType),
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isSelected) {
                                                    MediciTheme.tokens.accessiblePrimaryAccent()
                                                } else {
                                                    MediciTheme.tokens.textPrimary
                                                }
                                            )
                                        },
                                        onClick = {
                                            onUnitChanged(unit)
                                            unitMenuExpanded = false
                                        },
                                        modifier = Modifier.testTag("dose_unit_option_${slotTag}_${unit.lowercase()}")
                                    )
                                }
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MediciTheme.tokens.primaryContainer,
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Text(
                                text = displayDoseUnit,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MediciTheme.tokens.accessiblePrimaryAccentOnContainer(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                                    .testTag("dose_unit_badge_$slotTag")
                            )
                        }
                    }
                }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            isError = showError && hasAmountError,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dose_amount_input_$slotTag"),
            shape = RoundedCornerShape(8.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MediciTheme.tokens.accessiblePrimaryAccent(),
                unfocusedBorderColor = if (showError && hasAmountError) {
                    MaterialTheme.colorScheme.error
                } else {
                    MediciTheme.tokens.outline
                },
                errorBorderColor = MaterialTheme.colorScheme.error,
                errorLabelColor = MaterialTheme.colorScheme.error,
                focusedTextColor = MediciTheme.tokens.textPrimary,
                unfocusedTextColor = MediciTheme.tokens.textPrimary,
                focusedLabelColor = MediciTheme.tokens.accessiblePrimaryAccent(),
                unfocusedLabelColor = MediciTheme.tokens.textSecondary
            )
        )

        // Helper text below the field synced to MedicineType
        Text(
            text = stringResource(getDoseAmountHelperResId(medicineType)),
            style = MaterialTheme.typography.bodySmall,
            color = MediciTheme.tokens.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(start = MediciTheme.spacing.extraSmall)
                .testTag("dose_amount_helper_$slotTag")
        )

        // Error message if amount is empty or invalid
        if (showError && isAmountEmpty) {
            Text(
                text = stringResource(R.string.error_dose_amount_required),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = MediciTheme.spacing.extraSmall)
            )
        } else if (showError && isAmountInvalid) {
            Text(
                text = stringResource(R.string.error_dose_amount_invalid),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = MediciTheme.spacing.extraSmall)
            )
        }
    }
}
