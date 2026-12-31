package com.mediciplanner.app.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import com.mediciplanner.app.BuildConfig
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.mediciplanner.app.MainActivity
import com.mediciplanner.app.MediciApplication
import com.mediciplanner.app.R
import androidx.compose.ui.graphics.toArgb
import com.mediciplanner.app.core.data.preferences.ThemePreferences
import com.mediciplanner.app.core.theme.AppThemeMode
import com.mediciplanner.app.core.theme.FemaleDarkThemeTokens
import com.mediciplanner.app.core.theme.FemaleThemeTokens
import com.mediciplanner.app.core.theme.MaleDarkThemeTokens
import com.mediciplanner.app.core.theme.MaleThemeTokens
import com.mediciplanner.app.core.theme.NeutralDarkThemeTokens
import com.mediciplanner.app.core.theme.NeutralThemeTokens
import com.mediciplanner.app.core.util.StockEscalationLevel
import com.mediciplanner.app.core.util.formatTime
import com.mediciplanner.app.ui.screens.home.toBengaliDigits
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.math.ceil

object NotificationHelper {
    const val CHANNEL_ID = "medici_reminder_channel_v2"

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channelName = context.getString(R.string.notification_channel_name)
            val channelDescription = context.getString(R.string.notification_channel_desc)
            val importance = NotificationManager.IMPORTANCE_HIGH

            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttributes = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .build()

            val channel = NotificationChannel(CHANNEL_ID, channelName, importance).apply {
                description = channelDescription
                enableLights(true)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 200, 500)
                setSound(soundUri, audioAttributes)
            }

            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    suspend fun resolveNotificationAccentColor(context: Context): Int {
        val prefs = (context.applicationContext as? MediciApplication)?.themePreferences
            ?: ThemePreferences(context.applicationContext)
        val themeMode = runCatching { prefs.themeModeFlow.first() }.getOrDefault(AppThemeMode.NEUTRAL)
        val isDark = runCatching { prefs.isDarkModeFlow.first() }.getOrDefault(false)
        val tokens = when (themeMode) {
            AppThemeMode.MALE -> if (isDark) MaleDarkThemeTokens else MaleThemeTokens
            AppThemeMode.FEMALE -> if (isDark) FemaleDarkThemeTokens else FemaleThemeTokens
            AppThemeMode.NEUTRAL -> if (isDark) NeutralDarkThemeTokens else NeutralThemeTokens
        }
        return tokens.actionButtonFill.toArgb()
    }

    private fun resolveFallbackNotificationAccentColor(): Int =
        NeutralThemeTokens.actionButtonFill.toArgb()

    suspend fun is24HourPreferred(context: Context): Boolean {
        val prefs = (context.applicationContext as? MediciApplication)?.themePreferences
            ?: ThemePreferences(context.applicationContext)
        return runCatching {
            prefs.timeFormatFlow.first() == ThemePreferences.TIME_FORMAT_24H
        }.getOrDefault(false)
    }

    fun formatNotificationTime(scheduledAt: String?, is24Hour: Boolean): String {
        if (scheduledAt.isNullOrBlank()) return ""
        return formatTime(scheduledAt, is24Hour)
    }

    fun buildReminderNotificationText(
        context: Context,
        type: String,
        itemName: String,
        scheduledAt: String?,
        is24Hour: Boolean,
        patientName: String? = null
    ): Pair<String, String> {
        val formattedTime = formatNotificationTime(scheduledAt, is24Hour)
        val title = if (type == "followup") {
            context.getString(R.string.notification_followup_title)
        } else {
            context.getString(R.string.notification_reminder_title)
        }
        val baseBody = if (formattedTime.isNotBlank()) {
            if (type == "followup") {
                context.getString(R.string.notification_followup_body_with_time, itemName, formattedTime)
            } else {
                context.getString(R.string.notification_reminder_body_with_time, itemName, formattedTime)
            }
        } else {
            if (type == "followup") {
                context.getString(R.string.notification_followup_body, itemName)
            } else {
                context.getString(R.string.notification_reminder_body, itemName)
            }
        }
        val body = if (!patientName.isNullOrBlank()) {
            context.getString(R.string.notification_body_with_patient, patientName, baseBody)
        } else {
            baseBody
        }
        return title to body
    }

    fun showLowStockNotification(
        context: Context,
        medicineId: String,
        medicineName: String,
        patientName: String? = null,
        daysRemaining: Double? = null,
        escalationLevel: StockEscalationLevel = StockEscalationLevel.NONE,
        accentColor: Int? = null
    ) {
        createNotificationChannel(context)
        val notificationId = "low_stock_$medicineId".hashCode()
        val contentIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val (title, baseBody) = when (escalationLevel) {
            StockEscalationLevel.GENTLE_NUDGE -> {
                context.getString(R.string.notification_stock_escalation_gentle_title) to
                    context.getString(R.string.notification_stock_escalation_gentle_body, medicineName)
            }
            StockEscalationLevel.FIRM_REMINDER -> {
                context.getString(R.string.notification_stock_escalation_firm_title) to
                    context.getString(R.string.notification_stock_escalation_firm_body, medicineName)
            }
            StockEscalationLevel.URGENT_PROMPT -> {
                context.getString(R.string.notification_stock_escalation_urgent_title, medicineName) to
                    context.getString(R.string.notification_stock_escalation_urgent_body, medicineName)
            }
            StockEscalationLevel.NONE -> {
                val stdTitle = context.getString(R.string.notification_low_stock_title)
                val stdBody = if (daysRemaining != null && daysRemaining > 0.0) {
                    val approxDays = ceil(daysRemaining).toInt().coerceAtLeast(1)
                    context.getString(
                        R.string.notification_low_stock_days_body,
                        medicineName,
                        toBengaliDigits(approxDays.toString())
                    )
                } else {
                    context.getString(R.string.notification_low_stock_body, medicineName)
                }
                stdTitle to stdBody
            }
        }
        val body = if (!patientName.isNullOrBlank()) {
            context.getString(R.string.notification_body_with_patient, patientName, baseBody)
        } else {
            baseBody
        }

        val resolvedAccentColor = accentColor ?: runCatching {
            runBlocking { resolveNotificationAccentColor(context) }
        }.getOrElse { resolveFallbackNotificationAccentColor() }

        val publicNotification = buildPublicNotification(context, resolvedAccentColor)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicNotification)
            .setAutoCancel(true)
            .setColor(resolvedAccentColor)
            .setContentIntent(contentPendingIntent)

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (e: SecurityException) {
            if (BuildConfig.DEBUG) {
                Log.w("NotificationHelper", "Skipped low stock notification due to missing permission", e)
            }
        }
    }

    fun buildPublicNotification(context: Context, accentColor: Int): Notification {
        val publicTitle = context.getString(R.string.notification_public_title)
        val publicBody = context.getString(R.string.notification_public_body)
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(publicTitle)
            .setContentText(publicBody)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setColor(accentColor)
            .build()
    }
}
