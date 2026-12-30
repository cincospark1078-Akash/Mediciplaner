package com.mediciplanner.app.core.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Dedicated dark media-viewer palette used by full-screen image overlays so Dark Mode
 * never inverts the backdrop to white when [MediciThemeTokens.textPrimary] is #E6EDF0.
 */
val MediaOverlayBackdrop = Color(0xFF0B1120)
val MediaOverlayScrim = MediaOverlayBackdrop.copy(alpha = 0.96f)
val MediaOverlayControlContainer = MediaOverlayBackdrop.copy(alpha = 0.68f)
val MediaOverlayControlContent = Color.White

private const val MIN_ACCENT_LERP_FRACTION = 0.38f
private const val DEFAULT_ACCENT_LERP_FRACTION = 0.45f
private const val MAX_ACCENT_LERP_FRACTION = 0.45f
private const val DEFAULT_SEMANTIC_LERP_FRACTION = 0.45f
private const val LIGHT_CONTAINER_ACCENT_LERP_FRACTION = 0.52f

/**
 * Design tokens for acrylic/glass chrome and subtle 3D depth cues.
 * Raw palette constants in Color.kt remain untouched.
 */
@Immutable
data class GlassChromeTokens(
    val glassScrim: Color,
    val fallbackScrim: Color,
    val specularRimTop: Color,
    val specularRimBottom: Color,
    val shadowAmbient: Color,
    val shadowSpot: Color,
    val specularRimWidth: Dp = 1.dp,
    val depthElevation: Dp = 4.dp,
    val floatingChromeElevation: Dp = 8.dp,
    val pressScale: Float = 0.97f
) {
    /**
     * Picks the translucent scrim when real backdrop blur is active, or the high-opacity
     * solid/tinted fallback on API 24-30, Battery Saver, or reduced-motion states.
     */
    fun effectiveScrim(useRealBlur: Boolean): Color =
        if (useRealBlur) glassScrim else fallbackScrim

    /** Top-to-bottom 1.dp specular rim gradient brush for subtle glass/3D edge separation. */
    fun specularBorderBrush(): Brush =
        Brush.verticalGradient(colors = listOf(specularRimTop, specularRimBottom))
}

/**
 * Builds [GlassChromeTokens] tuned for the current light/dark [MediciThemeTokens].
 */
fun mediciGlassChromeTokens(tokens: MediciThemeTokens): GlassChromeTokens {
    return if (tokens.isDark) {
        GlassChromeTokens(
            glassScrim = tokens.surface.copy(alpha = 0.80f),
            fallbackScrim = tokens.cardBackground.copy(alpha = 0.96f),
            specularRimTop = Color.White.copy(alpha = 0.18f),
            specularRimBottom = Color.White.copy(alpha = 0.04f),
            shadowAmbient = Color.Black.copy(alpha = 0.32f),
            shadowSpot = Color.Black.copy(alpha = 0.44f),
            depthElevation = 6.dp,
            floatingChromeElevation = 10.dp
        )
    } else {
        GlassChromeTokens(
            glassScrim = tokens.surface.copy(alpha = 0.78f),
            fallbackScrim = tokens.cardBackground.copy(alpha = 0.96f),
            specularRimTop = Color.White.copy(alpha = 0.55f),
            specularRimBottom = tokens.outlineVariant,
            shadowAmbient = tokens.textPrimary.copy(alpha = 0.06f),
            shadowSpot = tokens.textPrimary.copy(alpha = 0.12f),
            depthElevation = 4.dp,
            floatingChromeElevation = 8.dp
        )
    }
}

/** Convenience accessor derived from the active [MediciThemeTokens]. */
val MediciThemeTokens.glass: GlassChromeTokens
    get() = mediciGlassChromeTokens(this)

/**
 * High-contrast foreground accent derived via the TrackScreen `lerp(primary, textPrimary, f)`
 * pattern (`f` clamped to 0.38f..0.45f) without mutating raw primary token constants.
 */
fun MediciThemeTokens.accessiblePrimaryAccent(
    fraction: Float = DEFAULT_ACCENT_LERP_FRACTION
): Color {
    val clamped = fraction.coerceIn(MIN_ACCENT_LERP_FRACTION, MAX_ACCENT_LERP_FRACTION)
    return lerp(primary, textPrimary, clamped)
}

/**
 * High-contrast primary foreground accent specifically tuned for tinted [primaryContainer]
 * surfaces where [accessiblePrimaryAccent] (clamped to `0.38f..0.45f` for card parity) falls
 * under 4.5:1 on Light Male (4.01:1), Light Female (4.47:1), and Light Neutral (3.98:1).
 * Dark mode uses the standard `0.45f` blend (6.45:1–7.16:1 against dark containers).
 */
fun MediciThemeTokens.accessiblePrimaryAccentOnContainer(): Color {
    val fraction = if (isDark) DEFAULT_ACCENT_LERP_FRACTION else LIGHT_CONTAINER_ACCENT_LERP_FRACTION
    return lerp(primary, textPrimary, fraction)
}

/**
 * High-contrast semantic foreground accent helper for light surfaces (e.g., warning/success
 * badges over cards or glass). Uses `0.45f` by default so [WarningAmber] clears WCAG AA
 * on all 3 light themes (Female 4.75:1, Male/Neutral 4.86:1). Dark mode keeps raw semantic
 * accents intact since they already exceed 6:1 contrast against DarkCardBackground (#222D33).
 */
fun MediciThemeTokens.accessibleSemanticAccent(
    accent: Color,
    fraction: Float = DEFAULT_SEMANTIC_LERP_FRACTION
): Color {
    if (isDark) return accent
    val clamped = fraction.coerceIn(MIN_ACCENT_LERP_FRACTION, MAX_ACCENT_LERP_FRACTION)
    return lerp(accent, textPrimary, clamped)
}

/**
 * Applies acrylic/glass chrome surface styling (soft shadow, scrim, and 1.dp specular rim).
 * Note: On API 31+ with [GlassMotionCapabilities.useRealBlur], apply `RenderEffect` blur to
 * the underlying content layer rather than this modifier so child text/icons stay razor sharp.
 */
fun Modifier.mediciGlassChrome(
    shape: Shape,
    tokens: MediciThemeTokens,
    capabilities: GlassMotionCapabilities = GlassMotionCapabilities.Fallback,
    elevation: Dp? = null
): Modifier {
    val glassTokens = tokens.glass
    val resolvedElevation = elevation ?: glassTokens.floatingChromeElevation
    return this
        .shadow(
            elevation = resolvedElevation,
            shape = shape,
            clip = false,
            ambientColor = glassTokens.shadowAmbient,
            spotColor = glassTokens.shadowSpot
        )
        .clip(shape)
        .background(glassTokens.effectiveScrim(capabilities.useRealBlur))
        .border(
            width = glassTokens.specularRimWidth,
            brush = glassTokens.specularBorderBrush(),
            shape = shape
        )
}

/**
 * Applies subtle 3D depth cues (layered soft elevation + 1.dp specular rim stroke)
 * while letting callers keep their own opaque background for high Bengali text contrast.
 */
fun Modifier.mediciSubtle3DDepth(
    shape: Shape,
    tokens: MediciThemeTokens,
    elevation: Dp? = null,
    rimWidth: Dp? = null
): Modifier {
    val glassTokens = tokens.glass
    return this
        .shadow(
            elevation = elevation ?: glassTokens.depthElevation,
            shape = shape,
            clip = false,
            ambientColor = glassTokens.shadowAmbient,
            spotColor = glassTokens.shadowSpot
        )
        .clip(shape)
        .border(
            width = rimWidth ?: glassTokens.specularRimWidth,
            brush = glassTokens.specularBorderBrush(),
            shape = shape
        )
}
