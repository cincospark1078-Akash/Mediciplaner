package com.mediciplanner.app.ui.screens.home.components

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.mediciplanner.app.R
import com.mediciplanner.app.core.theme.AppThemeMode
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.ui.screens.home.buildGreetingString
import java.io.File

/**
 * App Bar Branding & Dynamic Greeting Header for Home Screen:
 * - Top Row (App Name & User Avatar):
 *   - Left: Small App Logo icon (20.dp) and App Name (14.sp, Medium, textSecondary)
 *   - Right: Circular User Avatar (48.dp) with optional active patient badge, opening unified sheet
 * - 16.dp Spacing between Top Bar and Greeting
 * - Greeting text: 24.sp, Bold, textPrimary (Main Focus)
 * - 4.dp Spacing between Greeting and Date
 * - Date text: 12.sp, Normal, textSecondary (Subtle)
 */
@Composable
fun GreetingHeader(
    themeMode: AppThemeMode,
    formattedDate: String,
    greetingText: String? = null,
    userName: String = "",
    userProfilePicPath: String = "",
    activePatientName: String = "",
    greetingPreference: String = "universal",
    customGreeting: String = "",
    onAvatarClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val finalGreeting = greetingText ?: buildGreetingString(greetingPreference, userName, customGreeting = customGreeting)

    val trimmedName = userName.trim()
    val avatarInitial = trimmedName.firstOrNull()?.let { ch ->
        if (ch.isLowerCase()) ch.uppercaseChar() else ch
    }?.toString()
    val avatarDesc = stringResource(R.string.profile_avatar_desc)
    val activePatientInitial = activePatientName.trim().firstOrNull()?.let { ch ->
        if (ch.isLowerCase()) ch.uppercaseChar() else ch
    }?.toString()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp)
            .testTag("greeting_header")
    ) {
        // 1. Top Row: App Logo + Name (Left) & User Avatar Trigger (Right)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.MedicalServices,
                    contentDescription = stringResource(R.string.app_name_bengali),
                    tint = MediciTheme.colors.textSecondary,
                    modifier = Modifier
                        .size(20.dp)
                        .testTag("app_logo_icon")
                )
                Text(
                    text = stringResource(R.string.app_name_bengali),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = MediciTheme.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("app_name_text")
                )
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clickable(onClick = onAvatarClick)
                    .semantics {
                        role = Role.Button
                        contentDescription = avatarDesc
                    }
                    .testTag("user_avatar_button"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MediciTheme.colors.primary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    val profileFile = if (userProfilePicPath.isNotBlank()) File(userProfilePicPath) else null
                    val avatarForeground = if (MediciTheme.colors.isDark) {
                        MediciTheme.colors.surface
                    } else {
                        MediciTheme.colors.onPrimary
                    }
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
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = avatarForeground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("user_avatar_initial")
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = avatarDesc,
                            tint = avatarForeground,
                            modifier = Modifier
                                .size(24.dp)
                                .testTag("user_avatar_icon")
                        )
                    }
                }

                if (!activePatientInitial.isNullOrEmpty()) {
                    val isDark = MediciTheme.colors.isDark
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(MediciTheme.colors.primaryContainer, CircleShape)
                            .border(
                                width = 1.5.dp,
                                color = if (isDark) MediciTheme.colors.surface else MediciTheme.colors.card,
                                shape = CircleShape
                            )
                            .testTag("active_patient_badge"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = activePatientInitial,
                            style = TextStyle(
                                fontSize = 10.sp,
                                lineHeight = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isDark) MediciTheme.colors.textPrimary else MediciTheme.colors.primary,
                                platformStyle = PlatformTextStyle(includeFontPadding = false)
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Spacing: 16.dp between Top Bar (App Name) and Greeting
        Spacer(modifier = Modifier.height(16.dp))

        // 2. Greeting (Main Focus)
        Text(
            text = finalGreeting,
            fontSize = 24.sp,
            lineHeight = 32.sp,
            fontWeight = FontWeight.Bold,
            color = MediciTheme.colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home_greeting_text")
        )

        // Spacing: 4.dp between Greeting and Date
        Spacer(modifier = Modifier.height(4.dp))

        // 3. Date (Subtle)
        Text(
            text = formattedDate,
            fontSize = 12.sp,
            fontWeight = FontWeight.Normal,
            color = MediciTheme.colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("home_date_text")
        )
    }
}
