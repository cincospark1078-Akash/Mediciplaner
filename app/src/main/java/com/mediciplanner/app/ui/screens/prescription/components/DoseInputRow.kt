package com.mediciplanner.app.ui.screens.prescription.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.ui.screens.prescription.DraftSchedule
import com.mediciplanner.app.ui.screens.prescription.getDoseAmountHelperResId
import com.mediciplanner.app.ui.screens.prescription.getDoseAmountPlaceholderResId
import com.mediciplanner.app.ui.screens.prescription.resolveDisplayDoseUnit

/**
 * Focused Dose Input component for Card 3 with auto-synced unit badge from MedicineType.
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

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Full width OutlinedTextField for Dose Amount with auto-synced unit badge
        OutlinedTextField(
            value = schedule.doseAmount,
            onValueChange = onAmountChanged,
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
                        color = MediciTheme.tokens.primaryContainer,
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Text(
                            text = displayDoseUnit,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MediciTheme.tokens.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("dose_unit_badge_$slotTag")
                        )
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
                focusedBorderColor = MediciTheme.tokens.primary,
                unfocusedBorderColor = if (showError && hasAmountError) {
                    MediciTheme.tokens.warning
                } else {
                    MediciTheme.tokens.outline
                },
                errorBorderColor = MediciTheme.tokens.warning,
                errorLabelColor = MediciTheme.tokens.warning,
                focusedTextColor = MediciTheme.tokens.textPrimary,
                unfocusedTextColor = MediciTheme.tokens.textPrimary,
                focusedLabelColor = MediciTheme.tokens.primary,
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
                color = MediciTheme.tokens.warning,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = MediciTheme.spacing.extraSmall)
            )
        } else if (showError && isAmountInvalid) {
            Text(
                text = stringResource(R.string.error_dose_amount_invalid),
                style = MaterialTheme.typography.labelSmall,
                color = MediciTheme.tokens.warning,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = MediciTheme.spacing.extraSmall)
            )
        }
    }
}
