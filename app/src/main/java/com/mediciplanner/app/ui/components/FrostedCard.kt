package com.mediciplanner.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

import com.mediciplanner.app.core.theme.MediciTheme

/**
 * Premium Frosted Glass Card for Glassmorphic medical UI:
 * - RoundedCornerShape(20.dp)
 * - Semi-transparent background from theme (alpha kept high so text contrast stays safe)
 * - Soft diagonal light "sheen" over the fill (top-left lighter)
 * - Gradient edge: bright top-left, faint bottom-right (glass rim light)
 * - Two-layer shadow: tight contact shadow + wide primary-tinted lift (depth)
 *
 * Pass an explicit [borderColor] to get the old solid border.
 */
@Composable
fun FrostedCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    backgroundColor: Color = MediciTheme.colors.cardBackground.copy(alpha = 0.85f),
    borderColor: Color = Color.Unspecified,
    borderWidth: Dp = 1.dp,
    elevation: Dp = 4.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = MediciTheme.colors
    // Light mode: let the tinted backdrop show through (acrylic). Callers often pass an opaque
    // card colour, which flattened the glass; dark mode keeps the caller's alpha unchanged.
    val fill = if (colors.isDark) backgroundColor else backgroundColor.copy(alpha = backgroundColor.alpha * 0.78f)
    val sheen = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = if (colors.isDark) 0.07f else 0.55f),
            Color.Transparent
        ),
        start = Offset.Zero,
        end = Offset(600f, 600f)
    )
    val rim = if (borderColor != Color.Unspecified) {
        Brush.linearGradient(listOf(borderColor, borderColor))
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = if (colors.isDark) 0.28f else 0.95f),
                if (colors.isDark) Color.White.copy(alpha = 0.05f) else colors.primary.copy(alpha = 0.38f)
            ),
            start = Offset.Zero,
            end = Offset(600f, 600f)
        )
    }
    Box(
        modifier = modifier
            // Wide, soft, primary-tinted lift (depth)
            .shadow(
                elevation = elevation * 3,
                shape = shape,
                spotColor = colors.primary.copy(alpha = if (colors.isDark) 0.18f else 0.32f),
                ambientColor = colors.primary.copy(alpha = if (colors.isDark) 0.08f else 0.16f)
            )
            // Tight contact shadow
            .shadow(
                elevation = elevation,
                shape = shape,
                spotColor = colors.textPrimary.copy(alpha = if (colors.isDark) 0.12f else 0.20f),
                ambientColor = colors.textPrimary.copy(alpha = if (colors.isDark) 0.08f else 0.12f)
            )
            .clip(shape)
            .background(fill)
            .background(sheen)
            .border(borderWidth, rim, shape),
        content = content
    )
}
