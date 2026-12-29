package com.mediciplanner.app.ui.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.core.theme.floatingNav

@Stable
class BottomBarScrimController {
    var isVisible by mutableStateOf(false)
    var colorStops by mutableStateOf<List<Pair<Float, Color>>>(
        listOf(
            0.00f to Color.Black.copy(alpha = 0.10f),
            0.20f to Color.Black.copy(alpha = 0.18f),
            0.50f to Color.Black.copy(alpha = 0.28f),
            1.00f to Color.Black.copy(alpha = 0.36f)
        )
    )
    var gradientStartYPx by mutableFloatStateOf(0f)
    var gradientEndYPx by mutableFloatStateOf(1f)
    var onDismiss by mutableStateOf<(() -> Unit)?>(null)
    var navBarHeightPx by mutableIntStateOf(0)
}

val LocalBottomBarScrimController = compositionLocalOf<BottomBarScrimController?> { null }

/**
 * AppShell composable that wraps the primary layout Scaffold with the Floating Pill Navigation Bar.
 */
@Composable
fun AppShell(
    currentRoute: String?,
    shouldShowBottomBar: Boolean,
    onNavigateToDestination: (BottomNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit
) {
    val bottomBarScrimController = remember { BottomBarScrimController() }

    CompositionLocalProvider(LocalBottomBarScrimController provides bottomBarScrimController) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MediciTheme.colors.surface)
        ) {
            content(PaddingValues(0.dp))

            if (shouldShowBottomBar) {
                val navFadeScrimAlpha by animateFloatAsState(
                    targetValue = if (bottomBarScrimController.isVisible) 0f else 1f,
                    animationSpec = tween(durationMillis = if (bottomBarScrimController.isVisible) 150 else 120),
                    label = "nav_fade_scrim_alpha"
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .onGloballyPositioned { bottomBarScrimController.navBarHeightPx = it.size.height }
                ) {
                    FloatingBottomNavBar(
                        currentRoute = currentRoute,
                        onNavigateToDestination = onNavigateToDestination,
                        fadeScrimAlpha = navFadeScrimAlpha
                    )

                    androidx.compose.animation.AnimatedVisibility(
                        visible = bottomBarScrimController.isVisible,
                        enter = fadeIn(tween(150)),
                        exit = fadeOut(tween(120)),
                        modifier = Modifier.matchParentSize()
                    ) {
                        val scrimInteraction = remember { MutableInteractionSource() }
                        val navScrimBrush = remember(
                            bottomBarScrimController.colorStops,
                            bottomBarScrimController.gradientStartYPx,
                            bottomBarScrimController.gradientEndYPx
                        ) {
                            Brush.verticalGradient(
                                colorStops = bottomBarScrimController.colorStops.toTypedArray(),
                                startY = bottomBarScrimController.gradientStartYPx,
                                endY = bottomBarScrimController.gradientEndYPx
                                    .coerceAtLeast(bottomBarScrimController.gradientStartYPx + 1f)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(navScrimBrush)
                                .clickable(
                                    interactionSource = scrimInteraction,
                                    indication = null
                                ) { bottomBarScrimController.onDismiss?.invoke() }
                                .testTag("bottom_nav_bar_scrim")
                        )
                    }
                }
            } else {
                bottomBarScrimController.navBarHeightPx = 0
            }
        }
    }
}

/**
 * Floating Pill Bottom Navigation Bar:
 * - Outer capsule: transparent container with a subtle vertical bottom fade scrim, no rectangular frame
 * - Inner pill: 24.dp horizontal & 16.dp vertical padding, RoundedCornerShape(50), soft shadow & hairline rim
 * - Selected item: Expands smoothly into a pill (RoundedCornerShape(50)) with primary background,
 *   horizontal = 16.dp, vertical = 8.dp padding, showing Icon + Label side-by-side
 * - Unselected items: 48.dp circular box with surface background and textSecondary icon tint (no text)
 * - Exactly 4 tabs: Home, Prescription, Track, Follow-up
 */
@Composable
fun FloatingBottomNavBar(
    currentRoute: String?,
    onNavigateToDestination: (BottomNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    fadeScrimAlpha: Float = 1f
) {
    val nav = MediciTheme.colors.floatingNav
    val clampedFadeAlpha = fadeScrimAlpha.coerceIn(0f, 1f)
    val bottomFadeScrim = remember(nav.fadeMid, nav.fadeEnd, clampedFadeAlpha) {
        Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                nav.fadeMid.copy(alpha = nav.fadeMid.alpha * clampedFadeAlpha),
                nav.fadeEnd.copy(alpha = nav.fadeEnd.alpha * clampedFadeAlpha)
            )
        )
    }
    val pillShape = RoundedCornerShape(50)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(bottomFadeScrim)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .shadow(
                    elevation = nav.elevation,
                    shape = pillShape,
                    ambientColor = nav.shadowAmbient,
                    spotColor = nav.shadowSpot
                )
                .clip(pillShape)
                .testTag("bottom_nav_bar"),
            shape = pillShape,
            color = nav.pillColor,
            border = BorderStroke(width = nav.borderWidth, color = nav.borderColor),
            tonalElevation = 0.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .animateContentSize(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                bottomNavDestinations.forEach { destination ->
                    val isSelected = currentRoute == destination.route
                    FloatingNavItem(
                        destination = destination,
                        isSelected = isSelected,
                        onClick = { onNavigateToDestination(destination) },
                        modifier = if (isSelected) {
                            Modifier.weight(1f, fill = false)
                        } else {
                            Modifier
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingNavItem(
    destination: BottomNavDestination,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = stringResource(destination.labelResId)
    val backgroundColor by animateColorAsState(
        targetValue = if (isSelected) MediciTheme.colors.actionButtonFill else MediciTheme.colors.surface,
        animationSpec = tween(durationMillis = 250),
        label = "nav_item_bg_${destination.route}"
    )

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(50))
            .background(color = backgroundColor, shape = RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {
                selected = isSelected
                role = Role.Tab
                contentDescription = label
            }
            .testTag(destination.testTag),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = isSelected,
            transitionSpec = {
                (fadeIn(animationSpec = tween(220)) +
                    expandHorizontally(
                        animationSpec = tween(240),
                        expandFrom = Alignment.Start
                    )) togetherWith
                    (fadeOut(animationSpec = tween(150)) +
                        shrinkHorizontally(
                            animationSpec = tween(200),
                            shrinkTowards = Alignment.Start
                        ))
            },
            label = "nav_item_content_${destination.route}"
        ) { selectedState ->
            if (selectedState) {
                Row(
                    modifier = Modifier
                        .height(48.dp)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = destination.selectedIcon,
                        contentDescription = null,
                        tint = MediciTheme.colors.onActionButtonFill,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MediciTheme.colors.onActionButtonFill,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("${destination.testTag}_label")
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = destination.unselectedIcon,
                        contentDescription = null,
                        tint = MediciTheme.colors.textSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}
