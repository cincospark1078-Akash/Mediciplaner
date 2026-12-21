package com.mediciplanner.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.mediciplanner.app.core.theme.MediciTheme

/**
 * Screen backdrop for the glass look: the existing primaryContainer -> surface vertical gradient,
 * plus a few soft, STATIC colour blobs. The blobs give the translucent [FrostedCard]s something
 * to "sit on", which is what makes them read as glass without any real (expensive) blur.
 *
 * Cheap on purpose: one gradient + three radial gradients drawn once, no animation, no blur,
 * works on every API level (minSdk 24).
 */
@Composable
fun Modifier.mediciBackdrop(): Modifier {
    val colors = MediciTheme.colors
    // Light mode: pale container/surface are almost identical, so tint the top with primary and
    // use stronger blobs; otherwise translucent cards have nothing to "sit on".
    val top = if (colors.isDark) colors.primaryContainer else lerp(colors.primaryContainer, colors.primary, 0.30f)
    val base = Brush.verticalGradient(listOf(top, colors.surface))
    val blobAlpha = if (colors.isDark) 0.16f else 0.40f
    val primary = colors.primary
    return this
        .background(brush = base)
        .drawBehind {
            val w = size.width
            val h = size.height
            drawBlob(primary.copy(alpha = blobAlpha), Offset(w * 0.88f, h * 0.10f), w * 0.60f)
            drawBlob(primary.copy(alpha = blobAlpha * 0.75f), Offset(w * 0.05f, h * 0.48f), w * 0.55f)
            drawBlob(primary.copy(alpha = blobAlpha * 0.60f), Offset(w * 0.80f, h * 0.92f), w * 0.65f)
        }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBlob(
    color: Color,
    center: Offset,
    radius: Float
) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color, Color.Transparent),
            center = center,
            radius = radius
        ),
        radius = radius,
        center = center
    )
}
