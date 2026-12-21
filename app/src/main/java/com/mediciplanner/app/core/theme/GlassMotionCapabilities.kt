package com.mediciplanner.app.core.theme

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.core.content.ContextCompat

/**
 * Runtime device capability flags governing real backdrop blur and decorative motion
 * (pulse, tilt, press-scale) across MediciPlanner.
 */
@Immutable
data class GlassMotionCapabilities(
    val supportsRealBlur: Boolean,
    val isPowerSaveMode: Boolean,
    val isReducedMotion: Boolean
) {
    /** True only on API 31+ when neither Battery Saver nor reduced motion is active. */
    val useRealBlur: Boolean
        get() = supportsRealBlur && !isPowerSaveMode && !isReducedMotion

    /** True when neither Battery Saver nor reduced motion is active. */
    val allowDecorativeMotion: Boolean
        get() = !isPowerSaveMode && !isReducedMotion

    companion object {
        /** Safe conservative default when no Android Context is bound. */
        val Fallback = GlassMotionCapabilities(
            supportsRealBlur = false,
            isPowerSaveMode = false,
            isReducedMotion = false
        )

        /**
         * Pure evaluation helper for testability across API levels, Battery Saver,
         * and `Settings.Global.ANIMATOR_DURATION_SCALE` states.
         */
        fun evaluate(
            sdkInt: Int,
            isPowerSaveMode: Boolean,
            animatorDurationScale: Float
        ): GlassMotionCapabilities {
            val reducedMotion = animatorDurationScale.isFinite() && animatorDurationScale <= 0f
            return GlassMotionCapabilities(
                supportsRealBlur = sdkInt >= Build.VERSION_CODES.S,
                isPowerSaveMode = isPowerSaveMode,
                isReducedMotion = reducedMotion
            )
        }
    }
}

/**
 * Reads current API level, Battery Saver, and system animator duration scale from [context].
 */
fun readGlassMotionCapabilities(
    context: Context,
    sdkInt: Int = Build.VERSION.SDK_INT
): GlassMotionCapabilities {
    val isPowerSave = runCatching {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        powerManager?.isPowerSaveMode == true
    }.getOrDefault(false)

    val animatorScale = runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
    }.getOrDefault(1f)

    return GlassMotionCapabilities.evaluate(
        sdkInt = sdkInt,
        isPowerSaveMode = isPowerSave,
        animatorDurationScale = animatorScale
    )
}

/**
 * Observes Battery Saver and animator duration scale changes so glass/motion chrome
 * gracefully degrades and recovers without recreating the Activity.
 */
@Composable
fun rememberGlassMotionCapabilities(): GlassMotionCapabilities {
    if (LocalInspectionMode.current) {
        return GlassMotionCapabilities.Fallback
    }

    val context = LocalContext.current
    var capabilities by remember(context) {
        mutableStateOf(readGlassMotionCapabilities(context))
    }

    DisposableEffect(context) {
        val powerSaveReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                capabilities = readGlassMotionCapabilities(context)
            }
        }

        val animatorScaleUri = runCatching {
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
        }.getOrNull()

        val animatorObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                capabilities = readGlassMotionCapabilities(context)
            }
        }

        val receiverRegistered = runCatching {
            ContextCompat.registerReceiver(
                context,
                powerSaveReceiver,
                IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            true
        }.getOrDefault(false)

        val observerRegistered = if (animatorScaleUri != null) {
            runCatching {
                context.contentResolver.registerContentObserver(
                    animatorScaleUri,
                    false,
                    animatorObserver
                )
                true
            }.getOrDefault(false)
        } else {
            false
        }

        onDispose {
            if (receiverRegistered) {
                runCatching { context.unregisterReceiver(powerSaveReceiver) }
            }
            if (observerRegistered) {
                runCatching { context.contentResolver.unregisterContentObserver(animatorObserver) }
            }
        }
    }

    return capabilities
}

/**
 * CompositionLocal providing device glass/blur and motion capabilities inside [MediciTheme].
 */
val LocalGlassMotionCapabilities = staticCompositionLocalOf { GlassMotionCapabilities.Fallback }
