package com.mediciplanner.app.core.theme

import androidx.compose.ui.graphics.Color

val SuccessGreen = Color(0xFF22C55E)
val WarningAmber = Color(0xFFF59E0B)
val CardWhite = Color(0xFFFFFFFF)
val TextPrimary = Color(0xFF1E293B) // Slightly softer black
val TextSecondary = Color(0xFF64748B)

// Semantic Error / Danger Tokens (Light)
val LightError = Color(0xFFB91C1C)
val LightOnError = Color(0xFFFFFFFF)
val LightErrorContainer = Color(0xFFFEE2E2)
val LightOnErrorContainer = Color(0xFF7F1D1D)

// Male Theme (Soft Sky Blue)
val MalePrimary = Color(0xFF8BB8D6) // Soft sky blue
val MalePrimaryContainer = Color(0xFFE3F0F9) // Very pale blue
val MaleSurface = Color(0xFFF4F9FC) // Ice white-blue
val MaleTextPrimary = TextPrimary
val MaleTextSecondary = TextSecondary

// Female Theme (Soft Pastel Lavender/Blush)
val FemalePrimary = Color(0xFFA99CD5) // Soft muted lavender
val FemalePrimaryContainer = Color(0xFFF0EDF9) // Very pale lavender
val FemaleSurface = Color(0xFFFBF9FC) // Soft warm white
val FemaleTextPrimary = Color(0xFF2E273D)
val FemaleTextSecondary = Color(0xFF6C678C)

// Neutral Theme (Muted Teal/Blue)
val NeutralPrimary = Color(0xFF9BBCC7) // Muted grayish teal
val NeutralPrimaryContainer = Color(0xFFEBF2F4) // Very pale teal
val NeutralSurface = Color(0xFFF6F9FA) // Muted white
val NeutralTextPrimary = TextPrimary
val NeutralTextSecondary = TextSecondary

// Dose Slot Card Pastel Background Colors (Light)
val SlotMorningColor = Color(0xFFFEF3C7)   // Soft Amber
val SlotNoonColor = Color(0xFFE0F2FE)      // Soft Sky Blue
val SlotNightColor = Color(0xFFE2E8F0)     // Soft Slate
val SlotCustomColor = Color(0xFFD1FAE5)    // Soft Mint

// Dose Slot Card Background Colors (Dark: >= 11.4:1 primary ink, >= 6.5:1 secondary ink)
val SlotMorningDarkColor = Color(0xFF332C1E) // Warm Amber Charcoal
val SlotNoonDarkColor = Color(0xFF1E2E3B)    // Cool Sky Slate
val SlotNightDarkColor = Color(0xFF242B34)   // Deep Muted Slate
val SlotCustomDarkColor = Color(0xFF1D322B)  // Soft Mint Charcoal

// Dark Mode Tokens
// Softer dark palette: tinted charcoal instead of near-black, off-white text instead of pure white
// (less glare/halation), and dimmed primaries so button fills are not light-mode pastels on black.
// Intentional sharing: DarkSurface, DarkCardBackground, DarkTextPrimary, and DarkTextSecondary
// are shared across Male/Female/Neutral dark modes to keep contrast consistent and prevent hue
// drift between low-luminance surfaces; per-theme identity is carried by primary & primaryContainer.
val DarkSurface = Color(0xFF182126)
val DarkCardBackground = Color(0xFF222D33)
val DarkTextPrimary = Color(0xFFE6EDF0)
val DarkTextSecondary = Color(0xFFA9B6BC)

val MaleDarkPrimary = Color(0xFF7DA5C6)
val FemaleDarkPrimary = Color(0xFF9D90C8)
val NeutralDarkPrimary = Color(0xFF7FA3B0)
val DarkOnPrimary = Color(0xFF0F1B20)
val FemaleDarkOnPrimary = Color(0xFF1A1426)
val MaleDarkPrimaryContainer = Color(0xFF1E3A5F)
val FemaleDarkPrimaryContainer = Color(0xFF33294D)
val NeutralDarkPrimaryContainer = Color(0xFF1F3840)

// Semantic Error / Danger Tokens (Dark)
val DarkError = Color(0xFFF87171)
val DarkOnError = Color(0xFF2B0A0A)
val DarkErrorContainer = Color(0xFF5C1B1B)
val DarkOnErrorContainer = Color(0xFFFECACA)

// Theme Selection Dialog Swatch Colors (distinct, hue-faithful previews for light & dark cards)
val MalePreviewSwatch = Color(0xFF3E86B8)    // Sky blue
val FemalePreviewSwatch = Color(0xFF8570C2)  // Soft lavender/violet
val NeutralPreviewSwatch = Color(0xFF4B8E9E) // Muted teal
