package com.mediciplanner.app.ui.components

import android.os.Build
import android.view.WindowManager
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import com.mediciplanner.app.core.theme.MediciTheme
import java.util.function.Consumer

/** Subtle light blur radius applied exclusively behind modal sheets and popup dialogs on API 31+. */
val DefaultModalBlurRadius: Dp = 12.dp

/**
 * Dimmed scrim color for Compose-drawn modal backdrops (e.g. `ModalBottomSheet.scrimColor`).
 * Uses a slightly softer dark tint when real API 31+ blur is active and a firmer non-blur
 * dimmed dark scrim fallback on older APIs, Battery Saver, reduced motion, or unsupported surfaces.
 */
fun modalBackdropScrimColor(
    isDark: Boolean,
    useRealBlur: Boolean
): Color = Color.Black.copy(
    alpha = modalDialogDimAmount(isDark = isDark, useRealBlur = useRealBlur)
)

/**
 * Window dim amount paired with [modalBackdropScrimColor] for `AlertDialog` and `Dialog` popups.
 */
fun modalDialogDimAmount(
    isDark: Boolean,
    useRealBlur: Boolean
): Float = when {
    isDark && useRealBlur -> 0.56f
    isDark -> 0.66f
    useRealBlur -> 0.34f
    else -> 0.44f
}

/**
 * Applies selective hardware-accelerated backdrop separation strictly to the enclosing
 * modal `DialogWindowProvider` window (`ModalBottomSheet`, `AlertDialog`, `Dialog`).
 *
 * - On API 31+ when `GlassMotionCapabilities.useRealBlur` and `isCrossWindowBlurEnabled` are true,
 *   enables a light `FLAG_BLUR_BEHIND` RenderEffect behind the modal window without blurring any
 *   underlying list or main screen during normal scrolling.
 * - Falls back cleanly to a non-blur dimmed dark scrim on API 24–30, Battery Saver, reduced motion,
 *   or unsupported surfaces.
 * - Pass `dimAmount = 0f` inside `ModalBottomSheet` so Compose's animated `scrimColor` handles
 *   dimming and swipe-to-dismiss fade cleanly without double-dimming.
 */
@Composable
fun ApplyModalWindowBlurBehind(
    blurRadiusDp: Dp = DefaultModalBlurRadius,
    dimAmount: Float? = null,
    sdkInt: Int = Build.VERSION.SDK_INT
) {
    if (LocalInspectionMode.current) return

    val view = LocalView.current
    val isDark = MediciTheme.colors.isDark
    val useRealBlur = MediciTheme.capabilities.useRealBlur
    val blurRadiusPx = with(LocalDensity.current) { blurRadiusDp.roundToPx() }.coerceAtLeast(0)

    DisposableEffect(view, isDark, useRealBlur, blurRadiusPx, dimAmount, sdkInt) {
        val window = (view.parent as? DialogWindowProvider)?.window
            ?: return@DisposableEffect onDispose {}

        val previousFlags = window.attributes?.flags ?: 0
        val previousDimAmount = window.attributes?.dimAmount ?: 0f
        val previousBlurRadius = if (sdkInt >= Build.VERSION_CODES.S) {
            runCatching { Api31WindowBlur.getBlurBehindRadius(window.attributes) }.getOrDefault(0)
        } else {
            0
        }

        val resolvedDim = dimAmount ?: modalDialogDimAmount(isDark = isDark, useRealBlur = useRealBlur)
        var addedDimFlag = false
        runCatching {
            if (resolvedDim > 0f) {
                if ((previousFlags and WindowManager.LayoutParams.FLAG_DIM_BEHIND) == 0) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                    addedDimFlag = true
                }
            }
            window.setDimAmount(resolvedDim)
        }

        var blurListener: Consumer<Boolean>? = null
        var blurApplied = false

        if (sdkInt >= Build.VERSION_CODES.S && useRealBlur && blurRadiusPx > 0) {
            runCatching {
                val wm = window.windowManager
                fun setBlurState(enabled: Boolean) {
                    runCatching {
                        val attrs = WindowManager.LayoutParams().apply { copyFrom(window.attributes) }
                        if (enabled) {
                            attrs.flags = attrs.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                            Api31WindowBlur.setBlurBehindRadius(attrs, blurRadiusPx)
                        } else {
                            if ((previousFlags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND) == 0) {
                                attrs.flags = attrs.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                            }
                            Api31WindowBlur.setBlurBehindRadius(attrs, previousBlurRadius)
                        }
                        window.attributes = attrs
                    }
                }

                val isBlurEnabled = Api31WindowBlur.isCrossWindowBlurEnabled(wm)
                if (isBlurEnabled) {
                    setBlurState(true)
                    blurApplied = true
                }

                val listener = Consumer<Boolean> { enabled ->
                    setBlurState(enabled)
                    blurApplied = enabled
                }
                Api31WindowBlur.addCrossWindowBlurEnabledListener(wm, listener)
                blurListener = listener
            }
        }

        onDispose {
            val listener = blurListener
            if (listener != null && sdkInt >= Build.VERSION_CODES.S) {
                runCatching {
                    Api31WindowBlur.removeCrossWindowBlurEnabledListener(window.windowManager, listener)
                }
            }
            runCatching {
                val attrs = WindowManager.LayoutParams().apply { copyFrom(window.attributes) }
                if (blurApplied && sdkInt >= Build.VERSION_CODES.S) {
                    if ((previousFlags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND) == 0) {
                        attrs.flags = attrs.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                    }
                    Api31WindowBlur.setBlurBehindRadius(attrs, previousBlurRadius)
                }
                if (addedDimFlag) {
                    attrs.flags = attrs.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND.inv()
                }
                attrs.dimAmount = previousDimAmount
                window.attributes = attrs
            }
        }
    }
}

@RequiresApi(Build.VERSION_CODES.S)
private object Api31WindowBlur {
    fun isCrossWindowBlurEnabled(wm: WindowManager): Boolean =
        wm.isCrossWindowBlurEnabled

    fun addCrossWindowBlurEnabledListener(wm: WindowManager, listener: Consumer<Boolean>) {
        wm.addCrossWindowBlurEnabledListener(listener)
    }

    fun removeCrossWindowBlurEnabledListener(wm: WindowManager, listener: Consumer<Boolean>) {
        wm.removeCrossWindowBlurEnabledListener(listener)
    }

    fun getBlurBehindRadius(attrs: WindowManager.LayoutParams?): Int =
        attrs?.blurBehindRadius ?: 0

    fun setBlurBehindRadius(attrs: WindowManager.LayoutParams, radiusPx: Int) {
        attrs.blurBehindRadius = radiusPx
    }
}

/**
 * Callback provided by a screen root to track how many in-screen dropdown menus are open
 * so a subtle focus scrim can dim underlying form chrome and bottom CTAs without stealing focus
 * from the active `ExposedDropdownMenu` popup window.
 */
val LocalDropdownFocusScrim = compositionLocalOf<(Boolean) -> Unit> { {} }

@Composable
fun RegisterDropdownFocusScrim(expanded: Boolean) {
    val onExpandedChange = LocalDropdownFocusScrim.current
    DisposableEffect(expanded, onExpandedChange) {
        if (expanded) {
            onExpandedChange(true)
        }
        onDispose {
            if (expanded) {
                onExpandedChange(false)
            }
        }
    }
}

@Composable
fun DropdownFocusScrimOverlay(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    val isDark = MediciTheme.colors.isDark
    val useRealBlur = MediciTheme.capabilities.useRealBlur
    val baseScrim = modalBackdropScrimColor(isDark = isDark, useRealBlur = useRealBlur)
    val scrimColor = baseScrim.copy(
        alpha = when {
            isDark && useRealBlur -> 0.34f
            isDark -> 0.42f
            useRealBlur -> 0.18f
            else -> 0.24f
        }
    )
    val allowMotion = MediciTheme.capabilities.allowDecorativeMotion
    if (allowMotion) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = modifier
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(scrimColor)
            )
        }
    } else if (visible) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(scrimColor)
        )
    }
}
