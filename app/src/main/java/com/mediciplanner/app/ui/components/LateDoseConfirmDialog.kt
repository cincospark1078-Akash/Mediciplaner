package com.mediciplanner.app.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.mediciplanner.app.R
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.core.theme.accessiblePrimaryAccent

/**
 * Shown before recording a dose whose slot window has already passed. The app cannot know whether
 * the user really took it, so it asks once, records the real clock time (takenAt = now) and reminds
 * them to check with a doctor/pharmacist when unsure. Never auto-marks anything.
 */
@Composable
fun LateDoseConfirmDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            ApplyModalWindowBlurBehind()
            Text(
                text = stringResource(R.string.late_dose_confirm_title),
                style = MaterialTheme.typography.titleMedium,
                color = MediciTheme.colors.textPrimary
            )
        },
        text = {
            Text(
                text = stringResource(R.string.late_dose_confirm_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MediciTheme.colors.textSecondary
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag("late_dose_confirm_action")) {
                Text(stringResource(R.string.late_dose_confirm_action), color = MediciTheme.colors.accessiblePrimaryAccent())
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("late_dose_confirm_cancel")) {
                Text(stringResource(R.string.prescription_cancel), color = MediciTheme.colors.textSecondary)
            }
        },
        containerColor = MediciTheme.colors.card
    )
}
