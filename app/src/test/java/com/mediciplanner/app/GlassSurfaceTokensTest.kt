package com.mediciplanner.app

import com.mediciplanner.app.core.theme.NeutralDarkThemeTokens
import com.mediciplanner.app.core.theme.NeutralThemeTokens
import com.mediciplanner.app.core.theme.backdrop
import com.mediciplanner.app.core.theme.floatingNav
import com.mediciplanner.app.core.theme.frostedCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression guard for the light/dark glass balance. Dark-mode tuning once flattened the light
 * mode (white sheen/rim on a near-white surface, weak primary-tinted shadows). These assertions
 * pin the relationships that keep BOTH modes visibly separated.
 */
class GlassSurfaceTokensTest {
    private val light = NeutralThemeTokens
    private val dark = NeutralDarkThemeTokens

    @Test
    fun frostedCard_lightFillIsTranslucent_darkKeepsCallerAlpha() {
        assertEquals(1f, dark.frostedCard.fillAlphaFactor, 0f)
        assertTrue(light.frostedCard.fillAlphaFactor < 1f)
    }

    @Test
    fun frostedCard_lightShadowsAreAtLeastAsStrongAsDark() {
        val l = light.frostedCard
        val d = dark.frostedCard
        assertTrue(l.liftSpot.alpha >= d.liftSpot.alpha)
        assertTrue(l.liftAmbient.alpha >= d.liftAmbient.alpha)
        assertTrue(l.contactSpot.alpha >= d.contactSpot.alpha)
        assertTrue(l.contactAmbient.alpha >= d.contactAmbient.alpha)
    }

    @Test
    fun frostedCard_lightRimEndIsNotWhite_soEdgeIsVisibleOnPaleSurface() {
        val end = light.frostedCard.rimEnd
        assertTrue(end.red < 0.95f || end.green < 0.95f || end.blue < 0.95f)
        assertTrue(end.alpha >= 0.3f)
    }

    @Test
    fun backdrop_lightBlobsAreStrongerThanDark() {
        assertTrue(light.backdrop.blobAlpha > dark.backdrop.blobAlpha)
        assertEquals(dark.primaryContainer, dark.backdrop.topColor)
    }

    @Test
    fun floatingNav_lightLiftsHigherWithVisibleRim_darkUnchanged() {
        val l = light.floatingNav
        val d = dark.floatingNav
        assertTrue(l.elevation > d.elevation)
        assertTrue(l.borderWidth >= d.borderWidth)
        assertTrue(l.borderColor.alpha >= 0.4f)
        assertTrue(l.pillColor.alpha >= 0.95f)
        assertEquals(6f, d.elevation.value, 0f)
        assertEquals(0.94f, d.pillColor.alpha, 0.001f)
    }

    @Test
    fun floatingNav_lightFadeScrimDoesNotWashOutPill() {
        assertTrue(light.floatingNav.fadeEnd.alpha <= 0.30f)
        assertTrue(light.floatingNav.fadeMid.alpha <= light.floatingNav.fadeEnd.alpha)
    }
}
