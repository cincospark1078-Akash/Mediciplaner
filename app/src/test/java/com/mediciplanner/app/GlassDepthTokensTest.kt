package com.mediciplanner.app

import android.os.Build
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.mediciplanner.app.core.theme.CardWhite
import com.mediciplanner.app.core.theme.DarkCardBackground
import com.mediciplanner.app.core.theme.FemaleDarkThemeTokens
import com.mediciplanner.app.core.theme.FemalePrimary
import com.mediciplanner.app.core.theme.FemaleThemeTokens
import com.mediciplanner.app.core.theme.GlassMotionCapabilities
import com.mediciplanner.app.core.theme.MaleDarkThemeTokens
import com.mediciplanner.app.core.theme.MalePrimary
import com.mediciplanner.app.core.theme.MaleThemeTokens
import com.mediciplanner.app.core.theme.MediaOverlayBackdrop
import com.mediciplanner.app.core.theme.MediaOverlayControlContainer
import com.mediciplanner.app.core.theme.MediaOverlayControlContent
import com.mediciplanner.app.core.theme.MediaOverlayScrim
import com.mediciplanner.app.core.theme.NeutralDarkThemeTokens
import com.mediciplanner.app.core.theme.NeutralPrimary
import com.mediciplanner.app.core.theme.NeutralTextSecondary
import com.mediciplanner.app.core.theme.NeutralThemeTokens
import com.mediciplanner.app.core.theme.SuccessGreen
import com.mediciplanner.app.core.theme.WarningAmber
import com.mediciplanner.app.core.theme.accessiblePrimaryAccent
import com.mediciplanner.app.core.theme.accessibleSemanticAccent
import com.mediciplanner.app.core.theme.glass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

class GlassDepthTokensTest {

    private fun contrastRatio(foreground: Color, background: Color): Float {
        val l1 = foreground.luminance()
        val l2 = background.luminance()
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05f) / (darker + 0.05f)
    }

    @Test
    fun capabilities_api31PlusNormalMode_enablesBlurAndMotion() {
        val caps = GlassMotionCapabilities.evaluate(
            sdkInt = Build.VERSION_CODES.S,
            isPowerSaveMode = false,
            animatorDurationScale = 1f
        )
        assertTrue(caps.supportsRealBlur)
        assertFalse(caps.isPowerSaveMode)
        assertFalse(caps.isReducedMotion)
        assertTrue(caps.useRealBlur)
        assertTrue(caps.allowDecorativeMotion)
    }

    @Test
    fun capabilities_belowApi31_disablesRealBlurButKeepsMotion() {
        val caps = GlassMotionCapabilities.evaluate(
            sdkInt = Build.VERSION_CODES.R,
            isPowerSaveMode = false,
            animatorDurationScale = 1f
        )
        assertFalse(caps.supportsRealBlur)
        assertFalse(caps.useRealBlur)
        assertTrue(caps.allowDecorativeMotion)
    }

    @Test
    fun capabilities_powerSaveMode_disablesBlurAndDecorativeMotion() {
        val caps = GlassMotionCapabilities.evaluate(
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            isPowerSaveMode = true,
            animatorDurationScale = 1f
        )
        assertTrue(caps.supportsRealBlur)
        assertTrue(caps.isPowerSaveMode)
        assertFalse(caps.useRealBlur)
        assertFalse(caps.allowDecorativeMotion)
    }

    @Test
    fun capabilities_reducedMotion_disablesBlurAndDecorativeMotion() {
        val caps = GlassMotionCapabilities.evaluate(
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            isPowerSaveMode = false,
            animatorDurationScale = 0f
        )
        assertTrue(caps.supportsRealBlur)
        assertTrue(caps.isReducedMotion)
        assertFalse(caps.useRealBlur)
        assertFalse(caps.allowDecorativeMotion)
    }

    @Test
    fun capabilities_partialOrNanScale_doesNotTriggerReducedMotion() {
        val half = GlassMotionCapabilities.evaluate(Build.VERSION_CODES.S, false, 0.5f)
        val nan = GlassMotionCapabilities.evaluate(Build.VERSION_CODES.S, false, Float.NaN)
        assertTrue(half.useRealBlur)
        assertTrue(half.allowDecorativeMotion)
        assertTrue(nan.useRealBlur)
        assertTrue(nan.allowDecorativeMotion)
    }

    @Test
    fun glassTokens_effectiveScrimSwitchesBetweenBlurAndHighOpacityFallback() {
        val allThemes = listOf(
            MaleThemeTokens,
            FemaleThemeTokens,
            NeutralThemeTokens,
            MaleDarkThemeTokens,
            FemaleDarkThemeTokens,
            NeutralDarkThemeTokens
        )

        allThemes.forEach { tokens ->
            val glass = tokens.glass
            assertEquals(glass.glassScrim, glass.effectiveScrim(useRealBlur = true))
            assertEquals(glass.fallbackScrim, glass.effectiveScrim(useRealBlur = false))
            assertTrue("Fallback scrim must be high opacity", glass.fallbackScrim.alpha >= 0.95f)
            assertTrue("Glass scrim should be translucent", glass.glassScrim.alpha in 0.70f..0.85f)
            assertTrue("Specular rim width should be positive", glass.specularRimWidth.value > 0f)
        }
    }

    @Test
    fun rawColorTokens_remainUnchanged() {
        assertEquals(Color(0xFF8BB8D6), MalePrimary)
        assertEquals(Color(0xFFA99CD5), FemalePrimary)
        assertEquals(Color(0xFF9BBCC7), NeutralPrimary)
        assertEquals(Color(0xFF64748B), NeutralTextSecondary)
        assertEquals(Color(0xFFF59E0B), WarningAmber)
    }

    @Test
    fun accessiblePrimaryAccent_improvesContrastOnLightAndDarkCards() {
        val lightThemes = listOf(MaleThemeTokens, FemaleThemeTokens, NeutralThemeTokens)
        lightThemes.forEach { tokens ->
            val rawContrast = contrastRatio(tokens.primary, CardWhite)
            val accessible = tokens.accessiblePrimaryAccent()
            val accessibleContrast = contrastRatio(accessible, CardWhite)
            assertTrue(
                "Accessible accent should improve contrast ($accessibleContrast vs $rawContrast)",
                accessibleContrast > rawContrast
            )
            assertTrue(
                "Accessible accent should meet AA 4.5:1 on white (was $accessibleContrast)",
                accessibleContrast >= 4.5f
            )
            // Verify clamping keeps out-of-range inputs within 0.38f..0.45f
            assertEquals(
                tokens.accessiblePrimaryAccent(0.38f),
                tokens.accessiblePrimaryAccent(0.0f)
            )
            assertEquals(
                tokens.accessiblePrimaryAccent(0.45f),
                tokens.accessiblePrimaryAccent(1.0f)
            )
        }

        val darkThemes = listOf(MaleDarkThemeTokens, FemaleDarkThemeTokens, NeutralDarkThemeTokens)
        darkThemes.forEach { tokens ->
            val rawContrast = contrastRatio(tokens.primary, DarkCardBackground)
            val accessibleContrast = contrastRatio(tokens.accessiblePrimaryAccent(), DarkCardBackground)
            assertTrue(
                "Dark accessible accent should meet/exceed raw contrast ($accessibleContrast vs $rawContrast)",
                accessibleContrast >= rawContrast
            )
            assertTrue(accessibleContrast >= 4.5f)
        }
    }

    @Test
    fun accessibleSemanticAccent_darkensOnLightAndPreservesDarkMode() {
        val lightWarningRaw = contrastRatio(WarningAmber, CardWhite)
        val lightWarningAccessible = contrastRatio(
            NeutralThemeTokens.accessibleSemanticAccent(WarningAmber),
            CardWhite
        )
        assertTrue(lightWarningAccessible > lightWarningRaw)
        assertTrue(lightWarningAccessible >= 4.5f)

        val lightSuccessRaw = contrastRatio(SuccessGreen, CardWhite)
        val lightSuccessAccessible = contrastRatio(
            NeutralThemeTokens.accessibleSemanticAccent(SuccessGreen),
            CardWhite
        )
        assertTrue(lightSuccessAccessible > lightSuccessRaw)
        assertTrue(lightSuccessAccessible >= 4.5f)

        assertEquals(WarningAmber, NeutralDarkThemeTokens.accessibleSemanticAccent(WarningAmber))
        assertEquals(SuccessGreen, NeutralDarkThemeTokens.accessibleSemanticAccent(SuccessGreen))
    }

    @Test
    fun mediaOverlayPalette_staysDarkWithHighContrastWhiteControls() {
        assertEquals(Color(0xFF0B1120), MediaOverlayBackdrop)
        assertTrue("Media overlay scrim must remain dark", MediaOverlayScrim.luminance() < 0.05f)
        assertEquals(0.96f, MediaOverlayScrim.alpha, 0.001f)
        assertTrue("Control container must remain dark", MediaOverlayControlContainer.luminance() < 0.05f)
        assertEquals(Color.White, MediaOverlayControlContent)
        assertTrue(contrastRatio(MediaOverlayControlContent, MediaOverlayBackdrop) >= 15f)
    }
}
