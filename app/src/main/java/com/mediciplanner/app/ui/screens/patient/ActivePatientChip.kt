package com.mediciplanner.app.ui.screens.patient

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mediciplanner.app.R
import com.mediciplanner.app.core.theme.MediciTheme

@Composable
fun ActivePatientChip(
    patientName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chipDescription = stringResource(R.string.patient_chip_desc)

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MediciTheme.colors.card,
        border = BorderStroke(1.dp, MediciTheme.colors.outline),
        shadowElevation = 1.dp,
        modifier = modifier
            .heightIn(min = 48.dp)
            .semantics {
                contentDescription = chipDescription
            }
            .testTag("active_patient_chip")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Person,
                contentDescription = null,
                tint = MediciTheme.colors.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = patientName,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MediciTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = MediciTheme.colors.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
