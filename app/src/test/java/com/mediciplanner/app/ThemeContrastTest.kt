package com.mediciplanner.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.mediciplanner.app.core.theme.FemaleDarkThemeTokens
import com.mediciplanner.app.core.theme.FemaleThemeTokens
import com.mediciplanner.app.core.theme.MaleDarkThemeTokens
import com.mediciplanner.app.core.theme.MaleThemeTokens
import com.mediciplanner.app.core.theme.MediciThemeTokens
import com.mediciplanner.app.core.theme.NeutralDarkThemeTokens
import com.mediciplanner.app.core.theme.NeutralThemeTokens
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Accessibility/comfort guards for the colour tokens (plain JVM).
 * - Text on every primary fill (buttons, active pills, selected chips) must reach WCAG AA (4.5:1);
 *   the light pastels with white text only reached ~2:1 and looked disabled.
 * - Dark mode must stay soft: no pure white text, not near-black, and fills dimmer than the light pastels.
 */
class ThemeContrastTest {

    private fun contrast(a: Color, b: Color): Double {
        val la = a.luminance() + 0.05
        val lb = b.luminance() + 0.05
        return if (la > lb) la / lb else lb / la
    }

    private val all = mapOf(
        "male" to MaleThemeTokens,
        "female" to FemaleThemeTokens,
        "neutral" to NeutralThemeTokens,
        "male-dark" to MaleDarkThemeTokens,
        "female-dark" to FemaleDarkThemeTokens,
        "neutral-dark" to NeutralDarkThemeTokens
    )

    @Test
    fun textOnPrimaryFill_reachesWcagAA_inEveryTheme() {
        all.forEach { (name, t) ->
            val ratio = contrast(t.onPrimary, t.primary)
            assertTrue("$name: onPrimary on primary is $ratio:1 (needs >= 4.5)", ratio >= 4.5)
        }
    }

    @Test
    fun bodyAndSecondaryText_reachWcagAA_onCards_inEveryTheme() {
        all.forEach { (name, t) ->
            val primaryText = contrast(t.textPrimary, t.cardBackground)
            val secondaryText = contrast(t.textSecondary, t.cardBackground)
            assertTrue("$name: textPrimary on card $primaryText:1", primaryText >= 7.0)
            assertTrue("$name: textSecondary on card $secondaryText:1", secondaryText >= 4.5)
        }
    }

    @Test
    fun darkMode_isSoft_notPureWhiteNotNearBlack_andFillsAreDimmerThanLightPastels() {
        listOf(
            Triple("male", MaleThemeTokens, MaleDarkThemeTokens),
            Triple("female", FemaleThemeTokens, FemaleDarkThemeTokens),
            Triple("neutral", NeutralThemeTokens, NeutralDarkThemeTokens)
        ).forEach { (name, light, dark) ->
            assertTrue("$name: dark text must not be pure white", dark.textPrimary != Color.White)
            assertTrue("$name: dark surface is near-black", dark.surface.luminance() >= 0.01f)
            assertTrue(
                "$name: dark fill is not dimmer than the light pastel",
                dark.primary.luminance() < light.primary.luminance()
            )
            val accentOnCard = contrast(dark.primary, dark.cardBackground)
            assertTrue("$name: dark accent on card $accentOnCard:1", accentOnCard >= 4.5)
        }
    }

    @Test
    fun lightPrimaries_areUnchanged_soTheLightLookIsPreserved() {
        assertTrue(NeutralThemeTokens.primary == Color(0xFF9BBCC7))
        assertTrue(MaleThemeTokens.primary == Color(0xFF8BB8D6))
        assertTrue(FemaleThemeTokens.primary == Color(0xFFA99CD5))
    }

    @Test
    fun actionButtonFill_reachesWcagAA_inEveryTheme() {
        all.forEach { (name, t) ->
            if (!t.isDark) {
                assertTrue(
                    "$name: light onActionButtonFill must be Color.White",
                    t.onActionButtonFill == Color.White
                )
            }
            val ratio = contrast(t.onActionButtonFill, t.actionButtonFill)
            assertTrue("$name: onActionButtonFill on actionButtonFill is $ratio:1 (needs >= 4.5)", ratio >= 4.5)
            if (t.isDark) {
                val gradientEnd = lerp(t.primary, t.primaryContainer, 0.20f)
                val tailContrast = contrast(t.onPrimary, gradientEnd)
                assertTrue("$name: dark NextReminderCard gradient tail contrast is $tailContrast:1 (needs >= 4.5)", tailContrast >= 4.5)
            }
        }
    }

    @Suppress("unused")
    private fun ignore(t: MediciThemeTokens) = t
}
