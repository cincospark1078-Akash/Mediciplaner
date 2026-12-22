package com.mediciplanner.app.core.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Single source of truth for the light/dark values of the glass surfaces (FrostedCard, screen
 * backdrop, floating bottom nav). Components must read these instead of branching on `isDark`
 * with inline numbers, so a fix for one mode cannot silently regress the other.
 *
 * Light mode needs *stronger* cues than dark (pale surface, white-on-white sheen/rim), which is
 * why many light values are larger than their dark counterparts. See GlassSurfaceTokensTest.
 */

/** FrostedCard: fill, sheen, rim and the two-layer shadow. */
@Immutable
data class FrostedCardTokens(
    /** Multiplies the caller's fill alpha. <1 lets the tinted backdrop show through (acrylic). */
    val fillAlphaFactor: Float,
    val sheenAlpha: Float,
    val rimStart: Color,
    val rimEnd: Color,
    val liftSpot: Color,
    val liftAmbient: Color,
    val contactSpot: Color,
    val contactAmbient: Color
)

fun mediciFrostedCardTokens(t: MediciThemeTokens): FrostedCardTokens =
    if (t.isDark) {
        FrostedCardTokens(
            fillAlphaFactor = 1f,
            sheenAlpha = 0.07f,
            rimStart = Color.White.copy(alpha = 0.28f),
            rimEnd = Color.White.copy(alpha = 0.05f),
            liftSpot = t.primary.copy(alpha = 0.18f),
            liftAmbient = t.primary.copy(alpha = 0.08f),
            contactSpot = t.textPrimary.copy(alpha = 0.12f),
            contactAmbient = t.textPrimary.copy(alpha = 0.08f)
        )
    } else {
        FrostedCardTokens(
            fillAlphaFactor = 0.78f,
            sheenAlpha = 0.55f,
            rimStart = Color.White.copy(alpha = 0.95f),
            rimEnd = t.primary.copy(alpha = 0.38f),
            liftSpot = t.primary.copy(alpha = 0.32f),
            liftAmbient = t.primary.copy(alpha = 0.16f),
            contactSpot = t.textPrimary.copy(alpha = 0.20f),
            contactAmbient = t.textPrimary.copy(alpha = 0.12f)
        )
    }

/** Screen backdrop: top gradient colour and blob strength. */
@Immutable
data class BackdropTokens(
    val topColor: Color,
    val blobAlpha: Float
)

fun mediciBackdropTokens(t: MediciThemeTokens): BackdropTokens =
    if (t.isDark) {
        BackdropTokens(topColor = t.primaryContainer, blobAlpha = 0.16f)
    } else {
        BackdropTokens(topColor = lerp(t.primaryContainer, t.primary, 0.30f), blobAlpha = 0.40f)
    }

/** Floating bottom navigation pill and the fade scrim behind it. */
@Immutable
data class FloatingNavTokens(
    val elevation: Dp,
    val shadowAmbient: Color,
    val shadowSpot: Color,
    val pillColor: Color,
    val borderWidth: Dp,
    val borderColor: Color,
    val fadeMid: Color,
    val fadeEnd: Color
)

fun mediciFloatingNavTokens(t: MediciThemeTokens): FloatingNavTokens =
    if (t.isDark) {
        FloatingNavTokens(
            elevation = 6.dp,
            shadowAmbient = Color.Black.copy(alpha = 0.22f),
            shadowSpot = t.primary.copy(alpha = 0.18f),
            pillColor = t.card.copy(alpha = 0.94f),
            borderWidth = 0.75.dp,
            borderColor = Color.White.copy(alpha = 0.12f),
            fadeMid = t.surface.copy(alpha = 0.55f),
            fadeEnd = t.surface.copy(alpha = 0.88f)
        )
    } else {
        FloatingNavTokens(
            elevation = 14.dp,
            shadowAmbient = Color.Black.copy(alpha = 0.20f),
            shadowSpot = t.textPrimary.copy(alpha = 0.34f),
            pillColor = t.card.copy(alpha = 0.97f),
            borderWidth = 1.dp,
            borderColor = t.primary.copy(alpha = 0.55f),
            fadeMid = t.surface.copy(alpha = 0.08f),
            fadeEnd = t.surface.copy(alpha = 0.22f)
        )
    }

val MediciThemeTokens.frostedCard: FrostedCardTokens get() = mediciFrostedCardTokens(this)
val MediciThemeTokens.backdrop: BackdropTokens get() = mediciBackdropTokens(this)
val MediciThemeTokens.floatingNav: FloatingNavTokens get() = mediciFloatingNavTokens(this)
