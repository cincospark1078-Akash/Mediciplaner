package com.mediciplanner.app.core.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * Supported gender/preference-based visual theme modes for MediciPlanner.
 */
enum class AppThemeMode(val key: String) {
    MALE("male"),
    FEMALE("female"),
    NEUTRAL("neutral");

    companion object {
        fun fromKey(key: String?): AppThemeMode {
            return entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: NEUTRAL
        }
    }
}

/**
 * Immutable theme token bundle providing consistent design tokens across the application.
 */
@Immutable
data class MediciThemeTokens(
    val primary: Color,
    val primaryContainer: Color,
    val surface: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val success: Color = SuccessGreen,
    val warning: Color = WarningAmber,
    val cardBackground: Color = CardWhite,
    val onPrimary: Color = Color.White,
    val onPrimaryContainer: Color = textPrimary,
    val outline: Color = textSecondary.copy(alpha = 0.24f),
    val outlineVariant: Color = textSecondary.copy(alpha = 0.12f),
    val maleSwatch: Color = MalePreviewSwatch,
    val femaleSwatch: Color = FemalePreviewSwatch,
    val neutralSwatch: Color = NeutralPreviewSwatch,
    val isDark: Boolean = false,
    val actionFill: Color? = null
) {
    val card: Color
        get() = cardBackground

    /**
     * Dedicated theme-matched fill for primary filled CTAs and the active floating nav pill.
     * Light Mode uses a crisp icy slate-blue/accent [actionFill] (falling back to deepening
     * [primary] toward [textPrimary]) so [Color.White] labels exceed WCAG AA across all themes
     * without mutating raw pastel primaries; Dark Mode keeps soft dimmed [primary] with dark
     * [onPrimary] ink.
     */
    val actionButtonFill: Color
        get() = if (isDark) primary else (actionFill ?: lerp(primary, textPrimary, ACTION_BUTTON_FILL_LERP))

    val onActionButtonFill: Color
        get() = if (isDark) onPrimary else Color.White

    /** Filled "done/taken" state: a deeper green with white label in Light Mode (white on #22C55E was ~2.3:1). */
    val successFill: Color
        get() = if (isDark) success else Color(0xFF15803D)

    val onSuccessFill: Color
        get() = if (isDark) onPrimary else Color.White
}

private const val ACTION_BUTTON_FILL_LERP = 0.48f


// Light themes: the primaries are pastels, so text/icons on them are dark (white gave ~2:1 contrast).
val MaleThemeTokens = MediciThemeTokens(
    onPrimary = MaleTextPrimary,
    primary = MalePrimary,
    primaryContainer = MalePrimaryContainer,
    surface = MaleSurface,
    textPrimary = MaleTextPrimary,
    textSecondary = MaleTextSecondary,
    actionFill = Color(0xFF447294)
)

val FemaleThemeTokens = MediciThemeTokens(
    onPrimary = FemaleTextPrimary,
    primary = FemalePrimary,
    primaryContainer = FemalePrimaryContainer,
    surface = FemaleSurface,
    textPrimary = FemaleTextPrimary,
    textSecondary = FemaleTextSecondary,
    actionFill = Color(0xFF655896)
)

val NeutralThemeTokens = MediciThemeTokens(
    onPrimary = NeutralTextPrimary,
    primary = NeutralPrimary,
    primaryContainer = NeutralPrimaryContainer,
    surface = NeutralSurface,
    textPrimary = NeutralTextPrimary,
    textSecondary = NeutralTextSecondary,
    actionFill = Color(0xFF467185)
)

val MaleDarkThemeTokens = MediciThemeTokens(
    onPrimary = DarkOnPrimary,
    primary = MaleDarkPrimary,
    primaryContainer = MaleDarkPrimaryContainer,
    surface = DarkSurface,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    cardBackground = DarkCardBackground,
    isDark = true
)

val FemaleDarkThemeTokens = MediciThemeTokens(
    onPrimary = FemaleDarkOnPrimary,
    primary = FemaleDarkPrimary,
    primaryContainer = FemaleDarkPrimaryContainer,
    surface = DarkSurface,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    cardBackground = DarkCardBackground,
    isDark = true
)

val NeutralDarkThemeTokens = MediciThemeTokens(
    onPrimary = DarkOnPrimary,
    primary = NeutralDarkPrimary,
    primaryContainer = NeutralDarkPrimaryContainer,
    surface = DarkSurface,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    cardBackground = DarkCardBackground,
    isDark = true
)

/**
 * CompositionLocal provider for MediciThemeTokens.
 */
val LocalMediciThemeTokens = staticCompositionLocalOf { NeutralThemeTokens }

typealias MediciTokens = MediciThemeTokens
val LocalMediciTokens = LocalMediciThemeTokens
