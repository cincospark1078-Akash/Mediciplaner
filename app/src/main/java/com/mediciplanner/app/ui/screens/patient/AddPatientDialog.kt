package com.mediciplanner.app.ui.screens.patient

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mediciplanner.app.R
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.core.theme.accessiblePrimaryAccent
import com.mediciplanner.app.core.theme.accessiblePrimaryAccentOnContainer
import com.mediciplanner.app.ui.components.ApplyModalWindowBlurBehind
import com.mediciplanner.app.data.repository.AddPatientResult
import com.mediciplanner.app.data.repository.PatientRepository

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddPatientDialog(
    addResult: AddPatientResult?,
    onSave: (name: String, relation: String?) -> Unit,
    onClearError: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = stringResource(R.string.patient_add_title),
    initialName: String = "",
    initialRelation: String? = null
) {
    var name by remember(initialName) {
        mutableStateOf(initialName.take(PatientRepository.MAX_NAME_LENGTH))
    }
    var selectedRelation by remember(initialRelation) {
        mutableStateOf(initialRelation?.trim()?.takeIf { it.isNotEmpty() })
    }
    val relationOptions = stringArrayResource(R.array.patient_relation_options)

    val errorText = when (addResult) {
        AddPatientResult.Blank -> stringResource(R.string.patient_error_blank)
        AddPatientResult.TooLong -> stringResource(R.string.patient_error_too_long)
        AddPatientResult.Duplicate -> stringResource(R.string.patient_error_duplicate)
        else -> null
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ApplyModalWindowBlurBehind()
        Card(
            modifier = modifier
                .fillMaxWidth()
                .widthIn(max = 400.dp)
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MediciTheme.colors.card
            ),
            border = BorderStroke(1.dp, MediciTheme.colors.outlineVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MediciTheme.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { incoming ->
                            name = incoming.take(PatientRepository.MAX_NAME_LENGTH)
                            if (errorText != null) {
                                onClearError()
                            }
                        },
                        label = {
                            Text(
                                text = stringResource(R.string.patient_name_label),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        singleLine = true,
                        isError = errorText != null,
                        shape = RoundedCornerShape(20.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MediciTheme.colors.accessiblePrimaryAccent(),
                            unfocusedBorderColor = if (errorText != null) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MediciTheme.colors.outline
                            },
                            errorBorderColor = MaterialTheme.colorScheme.error,
                            focusedLabelColor = MediciTheme.colors.accessiblePrimaryAccent(),
                            unfocusedLabelColor = MediciTheme.colors.textSecondary,
                            errorLabelColor = MaterialTheme.colorScheme.error,
                            focusedTextColor = MediciTheme.colors.textPrimary,
                            unfocusedTextColor = MediciTheme.colors.textPrimary,
                            focusedContainerColor = MediciTheme.colors.surface,
                            unfocusedContainerColor = MediciTheme.colors.surface,
                            errorContainerColor = MediciTheme.colors.surface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_patient_name_input")
                    )

                    if (errorText != null) {
                        Text(
                            text = errorText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("add_patient_error_text")
                        )
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.patient_relation_label),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                        color = MediciTheme.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        relationOptions.forEachIndexed { index, option ->
                            val isSelected = selectedRelation == option
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedRelation = if (isSelected) null else option
                                },
                                label = {
                                    Text(
                                        text = option,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                shape = RoundedCornerShape(20.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MediciTheme.colors.primaryContainer,
                                    selectedLabelColor = MediciTheme.colors.accessiblePrimaryAccentOnContainer(),
                                    containerColor = MediciTheme.colors.surface,
                                    labelColor = MediciTheme.colors.textPrimary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    borderColor = MediciTheme.colors.outlineVariant,
                                    selectedBorderColor = MediciTheme.colors.accessiblePrimaryAccentOnContainer()
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("relation_chip_$index")
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, MediciTheme.colors.outline),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MediciTheme.colors.textSecondary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("add_patient_cancel")
                    ) {
                        Text(
                            text = stringResource(R.string.patient_cancel),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = { onSave(name, selectedRelation) },
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MediciTheme.colors.actionButtonFill,
                            contentColor = MediciTheme.colors.onActionButtonFill
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("add_patient_save")
                    ) {
                        Text(
                            text = stringResource(R.string.patient_save),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
