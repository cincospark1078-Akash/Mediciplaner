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
import com.mediciplanner.app.core.theme.frostedCard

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
    Box(
        modifier = modifier.frostedSurface(
            shape = shape,
            backgroundColor = backgroundColor,
            borderColor = borderColor,
            borderWidth = borderWidth,
            elevation = elevation
        ),
        content = content
    )
}

/**
 * The frosted look as a modifier (two-layer shadow, translucent fill, sheen, gradient rim), so rows and
 * headers can look like cards without wrapping them in another Box. Same tokens as [FrostedCard].
 */
@Composable
fun Modifier.frostedSurface(
    shape: Shape = RoundedCornerShape(20.dp),
    backgroundColor: Color = MediciTheme.colors.cardBackground.copy(alpha = 0.85f),
    borderColor: Color = Color.Unspecified,
    borderWidth: Dp = 1.dp,
    elevation: Dp = 4.dp
): Modifier {
    val t = MediciTheme.colors.frostedCard
    val fill = backgroundColor.copy(alpha = backgroundColor.alpha * t.fillAlphaFactor)
    val sheen = Brush.linearGradient(
        colors = listOf(Color.White.copy(alpha = t.sheenAlpha), Color.Transparent),
        start = Offset.Zero,
        end = Offset(600f, 600f)
    )
    val rim = if (borderColor != Color.Unspecified) {
        Brush.linearGradient(listOf(borderColor, borderColor))
    } else {
        Brush.linearGradient(
            colors = listOf(t.rimStart, t.rimEnd),
            start = Offset.Zero,
            end = Offset(600f, 600f)
        )
    }
    return this
        // Wide, soft, primary-tinted lift (depth)
        .shadow(
            elevation = elevation * 3,
            shape = shape,
            spotColor = t.liftSpot,
            ambientColor = t.liftAmbient
        )
        // Tight contact shadow
        .shadow(
            elevation = elevation,
            shape = shape,
            spotColor = t.contactSpot,
            ambientColor = t.contactAmbient
        )
        .clip(shape)
        .background(fill)
        .background(sheen)
        .border(borderWidth, rim, shape)
}
