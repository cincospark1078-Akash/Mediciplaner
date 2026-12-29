package com.mediciplanner.app.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mediciplanner.app.core.theme.MediciTheme

/**
 * Draws a crisp vertical scrollbar track + thumb synced to [scrollState] using
 * the same visual tokens as TrackScreen's QuickSingleSelectList scrollbar.
 *
 * Place this modifier **before** `Modifier.verticalScroll(scrollState)` so the
 * scrollbar stays pinned to the bounded viewport rather than scrolling with content.
 */
@Composable
fun Modifier.verticalScrollbar(
    scrollState: ScrollState,
    thumbColor: Color = MediciTheme.colors.textSecondary.copy(alpha = if (MediciTheme.colors.isDark) 0.65f else 0.50f),
    trackColor: Color = MediciTheme.colors.outlineVariant.copy(alpha = if (MediciTheme.colors.isDark) 0.40f else 0.30f),
    barWidth: Dp = 4.dp,
    endInset: Dp = 4.dp,
    trackPadding: Dp = 8.dp,
    minThumbHeight: Dp = 28.dp
): Modifier = drawWithContent {
    drawContent()
    val maxScroll = scrollState.maxValue
    if (maxScroll > 0 && size.height > 0f) {
        val paddingPx = trackPadding.toPx().coerceAtMost(size.height / 2f)
        val trackHeight = (size.height - paddingPx * 2f).coerceAtLeast(1f)
        val viewportHeight = size.height
        val estimatedContentHeight = (viewportHeight + maxScroll).coerceAtLeast(viewportHeight)
        val minThumbPx = minThumbHeight.toPx().coerceAtMost(trackHeight)
        val thumbHeight = ((viewportHeight / estimatedContentHeight) * trackHeight)
            .coerceIn(minThumbPx, trackHeight)
        val fraction = (scrollState.value.toFloat() / maxScroll.toFloat()).coerceIn(0f, 1f)
        val thumbTop = paddingPx + fraction * (trackHeight - thumbHeight)
        val barWidthPx = barWidth.toPx()
        val barLeft = size.width - barWidthPx - endInset.toPx()
        val corner = CornerRadius(barWidthPx / 2f, barWidthPx / 2f)

        drawRoundRect(
            color = trackColor,
            topLeft = Offset(barLeft, paddingPx),
            size = Size(barWidthPx, trackHeight),
            cornerRadius = corner
        )
        drawRoundRect(
            color = thumbColor,
            topLeft = Offset(barLeft, thumbTop),
            size = Size(barWidthPx, thumbHeight),
            cornerRadius = corner
        )
    }
}

/**
 * Draws a crisp vertical scrollbar track + thumb synced to [listState] using
 * the same visual tokens as TrackScreen's QuickSingleSelectList scrollbar.
 */
@Composable
fun Modifier.verticalScrollbar(
    listState: LazyListState,
    thumbColor: Color = MediciTheme.colors.textSecondary.copy(alpha = if (MediciTheme.colors.isDark) 0.65f else 0.50f),
    trackColor: Color = MediciTheme.colors.outlineVariant.copy(alpha = if (MediciTheme.colors.isDark) 0.40f else 0.30f),
    barWidth: Dp = 4.dp,
    endInset: Dp = 4.dp,
    trackPadding: Dp = 8.dp,
    minThumbHeight: Dp = 28.dp
): Modifier = drawWithContent {
    drawContent()
    val layoutInfo = listState.layoutInfo
    val totalItems = layoutInfo.totalItemsCount
    val visibleItems = layoutInfo.visibleItemsInfo
    if (totalItems > 0 && visibleItems.isNotEmpty() && (listState.canScrollForward || listState.canScrollBackward)) {
        val viewportHeight = layoutInfo.viewportSize.height.toFloat()
        val avgItemHeight = visibleItems.map { it.size }.average().toFloat().coerceAtLeast(1f)
        val estimatedContentHeight = (totalItems * avgItemHeight).coerceAtLeast(viewportHeight)
        val paddingPx = trackPadding.toPx().coerceAtMost(size.height / 2f)
        val trackHeight = (size.height - paddingPx * 2f).coerceAtLeast(1f)
        val minThumbPx = minThumbHeight.toPx().coerceAtMost(trackHeight)
        val thumbHeight = ((viewportHeight / estimatedContentHeight) * trackHeight)
            .coerceIn(minThumbPx, trackHeight)
        val scrollRange = (estimatedContentHeight - viewportHeight).coerceAtLeast(1f)
        val currentScroll = (listState.firstVisibleItemIndex * avgItemHeight + listState.firstVisibleItemScrollOffset)
            .coerceIn(0f, scrollRange)
        val fraction = (currentScroll / scrollRange).coerceIn(0f, 1f)
        val thumbTop = paddingPx + fraction * (trackHeight - thumbHeight)
        val barWidthPx = barWidth.toPx()
        val barLeft = size.width - barWidthPx - endInset.toPx()
        val corner = CornerRadius(barWidthPx / 2f, barWidthPx / 2f)

        drawRoundRect(
            color = trackColor,
            topLeft = Offset(barLeft, paddingPx),
            size = Size(barWidthPx, trackHeight),
            cornerRadius = corner
        )
        drawRoundRect(
            color = thumbColor,
            topLeft = Offset(barLeft, thumbTop),
            size = Size(barWidthPx, thumbHeight),
            cornerRadius = corner
        )
    }
}
