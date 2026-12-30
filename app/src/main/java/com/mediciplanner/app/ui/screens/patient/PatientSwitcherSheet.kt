package com.mediciplanner.app.ui.screens.patient

import androidx.compose.material.icons.filled.Archive
import com.mediciplanner.app.core.util.PatientDisplay
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mediciplanner.app.R
import com.mediciplanner.app.core.theme.accessiblePrimaryAccent
import com.mediciplanner.app.core.theme.accessibleSemanticAccent
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.ui.components.ApplyModalWindowBlurBehind
import com.mediciplanner.app.ui.components.modalBackdropScrimColor
import com.mediciplanner.app.data.local.dao.PatientDayCounts
import com.mediciplanner.app.data.local.entity.PatientEntity
import com.mediciplanner.app.ui.screens.home.toBengaliDigits

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PatientSwitcherSheet(
    patients: List<PatientEntity>,
    activePatientId: Long?,
    onSelectPatient: (Long) -> Unit,
    onAddPatientClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onEditPatientClick: (PatientEntity) -> Unit = {},
    onArchivePatientClick: (Long) -> Unit = {},
    onMyProfileClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onNotificationsClick: () -> Unit = {},
    onAboutClick: () -> Unit = {},
    dayCounts: Map<Long?, PatientDayCounts> = emptyMap(),
    archivedPatients: List<PatientEntity> = emptyList(),
    onRestorePatientClick: (Long) -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var pendingDeletePatient by remember { mutableStateOf<PatientEntity?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MediciTheme.colors.card,
        scrimColor = modalBackdropScrimColor(
            isDark = MediciTheme.colors.isDark,
            useRealBlur = MediciTheme.capabilities.useRealBlur
        ),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = MediciTheme.colors.textSecondary.copy(alpha = if (MediciTheme.colors.isDark) 0.48f else 0.32f)
            )
        },
        modifier = modifier.testTag("patient_switcher_sheet")
    ) {
        ApplyModalWindowBlurBehind(dimAmount = 0f)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_dropdown_menu"),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SheetProfileMenuItem(
                    label = stringResource(R.string.menu_my_profile),
                    icon = Icons.Default.Person,
                    onClick = {
                        onDismiss()
                        onMyProfileClick()
                    },
                    modifier = Modifier.testTag("menu_item_my_profile")
                )
                SheetProfileMenuItem(
                    label = stringResource(R.string.menu_settings),
                    icon = Icons.Default.Settings,
                    onClick = {
                        onDismiss()
                        onSettingsClick()
                    },
                    modifier = Modifier.testTag("menu_item_settings")
                )
                SheetProfileMenuItem(
                    label = stringResource(R.string.menu_notifications),
                    icon = Icons.Default.Notifications,
                    onClick = {
                        onDismiss()
                        onNotificationsClick()
                    },
                    modifier = Modifier.testTag("menu_item_notifications")
                )
                SheetProfileMenuItem(
                    label = stringResource(R.string.menu_about_app),
                    icon = Icons.Default.Info,
                    onClick = {
                        onDismiss()
                        onAboutClick()
                    },
                    modifier = Modifier.testTag("menu_item_about")
                )
            }

            HorizontalDivider(
                color = MediciTheme.colors.outlineVariant.copy(alpha = 0.6f)
            )

            Text(
                text = stringResource(R.string.patient_sheet_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MediciTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            patients.forEach { patient ->
                val isSelected = patient.id == activePatientId
                val initial = PatientDisplay.name(patient.name).trim().firstOrNull()?.let { ch ->
                    if (ch.isLowerCase()) ch.uppercaseChar() else ch
                }?.toString().orEmpty()

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (isSelected) {
                        MediciTheme.colors.primaryContainer.copy(alpha = 0.65f)
                    } else {
                        MediciTheme.colors.surface
                    },
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isSelected) {
                            MediciTheme.colors.accessiblePrimaryAccent()
                        } else {
                            MediciTheme.colors.outlineVariant
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { onSelectPatient(patient.id) }
                        .testTag("patient_row_${patient.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(
                                    color = if (isSelected) {
                                        MediciTheme.colors.actionButtonFill
                                    } else {
                                        MediciTheme.colors.primaryContainer
                                    },
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = initial,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) {
                                    MediciTheme.colors.onActionButtonFill
                                } else {
                                    MediciTheme.colors.accessiblePrimaryAccent()
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = PatientDisplay.name(patient.name),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MediciTheme.colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val relation = PatientDisplay.relationLine(patient.name, patient.relation)
                            if (!relation.isNullOrEmpty()) {
                                Text(
                                    text = relation,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MediciTheme.colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            // Caregiver glance: today's remaining / missed doses for this person.
                            val todayCounts = dayCounts[patient.id]
                            val todayText = patientTodayStatusText(todayCounts)
                            if (todayText != null) {
                                Text(
                                    text = todayText,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = if ((todayCounts?.missed ?: 0) > 0) {
                                        MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)
                                    } else {
                                        MediciTheme.colors.textSecondary
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("patient_today_status_${patient.id}")
                                )
                            }
                        }

                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = stringResource(R.string.patient_selected_desc),
                                tint = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.success),
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        IconButton(
                            onClick = { onEditPatientClick(patient) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("patient_edit_${patient.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = stringResource(R.string.patient_edit_desc, patient.name),
                                tint = MediciTheme.colors.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        IconButton(
                            onClick = { pendingDeletePatient = patient },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("patient_delete_${patient.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Archive,
                                contentDescription = stringResource(R.string.patient_delete_desc, patient.name),
                                tint = MediciTheme.colors.textSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            Button(
                onClick = onAddPatientClick,
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MediciTheme.colors.actionButtonFill,
                    contentColor = MediciTheme.colors.onActionButtonFill
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("add_patient_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.patient_add_button),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (archivedPatients.isNotEmpty()) {
                HorizontalDivider(
                    color = MediciTheme.colors.outlineVariant.copy(alpha = 0.6f)
                )
                Text(
                    text = stringResource(R.string.patient_archived_section_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MediciTheme.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("patient_archived_section")
                )
                archivedPatients.forEach { archived ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MediciTheme.colors.surface,
                        border = BorderStroke(1.dp, MediciTheme.colors.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("patient_archived_row_${archived.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = PatientDisplay.name(archived.name),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MediciTheme.colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val archivedRelation = PatientDisplay.relationLine(archived.name, archived.relation)
                                if (!archivedRelation.isNullOrEmpty()) {
                                    Text(
                                        text = archivedRelation,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MediciTheme.colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            TextButton(
                                onClick = { onRestorePatientClick(archived.id) },
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    .testTag("patient_restore_${archived.id}")
                            ) {
                                Text(
                                    text = stringResource(R.string.patient_restore_button),
                                    color = MediciTheme.colors.accessiblePrimaryAccent(),
                                    fontWeight = FontWeight.Bold,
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

    val patientToDelete = pendingDeletePatient
    if (patientToDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDeletePatient = null },
            shape = RoundedCornerShape(20.dp),
            containerColor = MediciTheme.colors.card,
            title = {
                ApplyModalWindowBlurBehind()
                Text(
                    text = stringResource(R.string.patient_delete_title, patientToDelete.name),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MediciTheme.colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.patient_delete_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MediciTheme.colors.textSecondary,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeletePatient = null
                        onArchivePatientClick(patientToDelete.id)
                    },
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("patient_delete_confirm")
                ) {
                    Text(
                        text = stringResource(R.string.patient_delete_confirm),
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeletePatient = null },
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("patient_delete_cancel")
                ) {
                    Text(
                        text = stringResource(R.string.patient_delete_cancel),
                        color = MediciTheme.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        )
    }
}

@Composable
private fun patientTodayStatusText(counts: PatientDayCounts?): String? {
    if (counts == null) return null
    val parts = mutableListOf<String>()
    if (counts.pending > 0) {
        parts += stringResource(R.string.patient_today_pending, toBengaliDigits(counts.pending.toString()))
    }
    if (counts.missed > 0) {
        parts += stringResource(R.string.patient_today_missed, toBengaliDigits(counts.missed.toString()))
    }
    if (parts.isEmpty()) {
        return if (counts.taken > 0) stringResource(R.string.patient_today_all_done) else null
    }
    return parts.joinToString(" · ")
}

@Composable
private fun SheetProfileMenuItem(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MediciTheme.colors.surface,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MediciTheme.colors.accessiblePrimaryAccent(),
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MediciTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
