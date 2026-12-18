package com.mediciplanner.app.ui.screens.home.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.ui.components.FrostedCard
import com.mediciplanner.app.ui.screens.home.toBengaliDigits
import com.mediciplanner.app.ui.screens.prescription.getMedicineTypeResId

@Composable
fun AsNeededMedicineCard(
    medicine: MedicineEntity,
    modifier: Modifier = Modifier
) {
    val strengthText = if (medicine.strength != null && !medicine.strengthUnit.isNullOrBlank()) {
        val cleanVal = toBengaliDigits(medicine.strength.toString().removeSuffix(".0"))
        "$cleanVal ${medicine.strengthUnit}"
    } else {
        null
    }

    FrostedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("as_needed_card_${medicine.id}"),
        shape = RoundedCornerShape(20.dp),
        backgroundColor = MediciTheme.colors.card,
        elevation = 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = medicine.name,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 18.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MediciTheme.colors.textPrimary,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .testTag("as_needed_card_name_${medicine.id}")
                )
                if (!strengthText.isNullOrBlank()) {
                    Text(
                        text = strengthText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        ),
                        color = MediciTheme.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("as_needed_card_strength_${medicine.id}")
                    )
                }
            }

            Text(
                text = stringResource(getMedicineTypeResId(medicine.type)),
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                ),
                color = MediciTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("as_needed_card_type_${medicine.id}")
            )
        }
    }
}
