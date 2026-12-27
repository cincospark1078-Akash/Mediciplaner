package com.mediciplanner.app.ui.screens.patient

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.mediciplanner.app.R
import com.mediciplanner.app.core.theme.MediciTheme
import java.io.File

@Composable
fun ActivePatientChip(
    patientName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    userName: String = "",
    userProfilePicPath: String = ""
) {
    val chipDescription = stringResource(R.string.patient_chip_desc)
    val avatarDesc = stringResource(R.string.profile_avatar_desc)
    val trimmedName = userName.trim()
    val avatarInitial = trimmedName.firstOrNull()?.let { ch ->
        if (ch.isLowerCase()) ch.uppercaseChar() else ch
    }?.toString()
    val profileFile = if (userProfilePicPath.isNotBlank()) File(userProfilePicPath) else null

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
            modifier = Modifier.padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(MediciTheme.colors.actionButtonFill, CircleShape)
                    .clickable(onClick = onClick)
                    .semantics {
                        role = Role.Button
                        contentDescription = avatarDesc
                    }
                    .testTag("user_avatar_button"),
                contentAlignment = Alignment.Center
            ) {
                if (profileFile != null && profileFile.exists()) {
                    AsyncImage(
                        model = profileFile,
                        contentDescription = avatarDesc,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .matchParentSize()
                            .clip(CircleShape)
                            .testTag("user_avatar_image")
                    )
                } else if (!avatarInitial.isNullOrEmpty()) {
                    Text(
                        text = avatarInitial,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MediciTheme.colors.onActionButtonFill,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("user_avatar_initial")
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = avatarDesc,
                        tint = MediciTheme.colors.onActionButtonFill,
                        modifier = Modifier
                            .size(18.dp)
                            .testTag("user_avatar_icon")
                    )
                }
            }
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
