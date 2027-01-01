package com.mediciplanner.app.ui.screens.track

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import com.mediciplanner.app.ui.navigation.LocalBottomBarScrimController
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mediciplanner.app.MediciApplication
import com.mediciplanner.app.R
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.core.theme.accessiblePrimaryAccent
import com.mediciplanner.app.core.theme.accessibleSemanticAccent
import com.mediciplanner.app.ui.components.LateDoseConfirmDialog
import com.mediciplanner.app.ui.components.ApplyModalWindowBlurBehind
import com.mediciplanner.app.ui.components.mediciBackdrop
import com.mediciplanner.app.ui.components.modalBackdropScrimColor
import com.mediciplanner.app.ui.components.verticalScrollbar
import com.mediciplanner.app.core.util.formatTime
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.ReminderStatus
import com.mediciplanner.app.ui.components.EmptyStateIllustrationStyle
import com.mediciplanner.app.ui.components.EmptyStateView
import com.mediciplanner.app.ui.screens.home.toBengaliDigits
import com.mediciplanner.app.ui.screens.patient.ActivePatientLabel
import com.mediciplanner.app.ui.screens.prescription.getDoseSlotResId
import com.mediciplanner.app.ui.screens.prescription.getFoodRuleResId
import com.mediciplanner.app.ui.screens.prescription.getMedicineTypeResId
import com.mediciplanner.app.ui.screens.prescription.resolveDisplayDoseUnit
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale

private fun formatBengaliTime(isoDateTimeOrTime: String?, is24Hour: Boolean): String {
    if (isoDateTimeOrTime.isNullOrBlank()) return ""
    return toBengaliDigits(formatTime(isoDateTimeOrTime, is24Hour))
}

private fun getSlotEnum(slotName: String): DoseSlot {
    return try {
        DoseSlot.valueOf(slotName)
    } catch (e: Exception) {
        DoseSlot.CUSTOM
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackScreen(
    modifier: Modifier = Modifier,
    trackViewModelOverride: TrackViewModel? = null,
    onNavigateToPrescription: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val app = context.applicationContext as MediciApplication
    val trackViewModel: TrackViewModel = trackViewModelOverride ?: viewModel(
        factory = TrackViewModelFactory(
            prescriptionRepository = app.prescriptionRepository,
            reminderRepository = app.reminderRepository,
            reminderScheduler = app.reminderScheduler,
            themePreferences = app.themePreferences,
            activePatientRepository = app.activePatientRepository
        )
    )

    val uiState by trackViewModel.uiState.collectAsStateWithLifecycle()
    val selectedDate by trackViewModel.selectedDate.collectAsStateWithLifecycle()
    val toastMessage by trackViewModel.toastMessage.collectAsStateWithLifecycle()

    LaunchedEffect(toastMessage) {
        toastMessage?.let { msg ->
            val primaryText = if (msg.formatArgs.isEmpty()) {
                context.getString(msg.messageResId)
            } else {
                context.getString(msg.messageResId, *msg.formatArgs.toTypedArray())
            }
            Toast.makeText(
                context,
                primaryText,
                Toast.LENGTH_SHORT
            ).show()
            msg.secondaryMessageResId?.let { secondaryResId ->
                val secondaryText = if (msg.secondaryFormatArgs.isEmpty()) {
                    context.getString(secondaryResId)
                } else {
                    context.getString(secondaryResId, *msg.secondaryFormatArgs.toTypedArray())
                }
                Toast.makeText(
                    context,
                    secondaryText,
                    Toast.LENGTH_SHORT
                ).show()
            }
            trackViewModel.clearToastMessage()
        }
    }

    var showMissedSheet by remember { mutableStateOf(false) }
    var showAdvanceFilterSheet by remember { mutableStateOf(false) }
    var expandedQuickFilter by remember { mutableStateOf<QuickDropdownField?>(null) }
    var pendingUndoDose by remember { mutableStateOf<TrackDoseItem?>(null) }
    var dateStripCenterRequestToken by rememberSaveable { mutableIntStateOf(0) }
    val historyScrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()
    var historySectionOffsetY by remember { mutableIntStateOf(0) }
    var overlayRootTopY by remember { mutableFloatStateOf(0f) }
    var quickFilterRowBottomY by remember { mutableFloatStateOf(0f) }
    var quickFilterMeasuredScrollY by remember { mutableIntStateOf(0) }
    val isSelectedDateToday = selectedDate == uiState.todayDate
    val isFutureDate = uiState.isFutureDate

    BackHandler(enabled = expandedQuickFilter != null) {
        expandedQuickFilter = null
    }

    val activeSheetFilterCount = uiState.selectedSlots.size +
        uiState.selectedTypes.size +
        uiState.selectedFoodRules.size

    LifecycleResumeEffect(trackViewModel) {
        trackViewModel.refreshTime()
        onPauseOrDispose { }
    }
    LaunchedEffect(trackViewModel) {
        trackViewModel.refreshTime()
        while (true) {
            delay(15_000L)
            trackViewModel.refreshTime()
        }
    }

    val horizontalPadding = MediciTheme.spacing.medium

    val accentColor = MediciTheme.colors.accessiblePrimaryAccent()

    Column(
        modifier = modifier
            .fillMaxSize()
            .mediciBackdrop()
            .statusBarsPadding()
            .pointerInput(Unit) {
                detectTapGestures(onTap = {
                    focusManager.clearFocus()
                })
            }
            .testTag("track_screen")
    ) {
        // Pinned compact header + date strip
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .zIndex(1f)
                .padding(horizontal = horizontalPadding)
                .padding(top = 10.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.track_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MediciTheme.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.track_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MediciTheme.colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                ActivePatientLabel()
            }

            // 1. TOP SECTION: HORIZONTAL DATE STRIP (Past 7 days + Today + Next 6 days)
            DateStrip(
                dates = uiState.dateStripDates,
                selectedDate = selectedDate,
                today = uiState.todayDate,
                onSelectDate = { trackViewModel.selectDate(it) },
                centerRequestToken = dateStripCenterRequestToken,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Scrollable summary, filters, and history/empty region with anchored dropdown overlay
        val density = LocalDensity.current
        val navBarBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val navClearanceDp = 104.dp + navBarBottomInset
        val navClearancePx = with(density) { navClearanceDp.toPx() }
        val menuGapPx = with(density) { 6.dp.toPx() }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .zIndex(0f)
                .clipToBounds()
                .onGloballyPositioned { overlayRootTopY = it.positionInWindow().y }
        ) {
            val containerHeightPx = constraints.maxHeight.toFloat()

            LaunchedEffect(expandedQuickFilter) {
                if (expandedQuickFilter != null && containerHeightPx > 0f && quickFilterRowBottomY > overlayRootTopY) {
                    val currentAnchorBottom = quickFilterRowBottomY - overlayRootTopY
                    val desiredMenuSpace = with(density) { (156.dp + 6.dp).toPx() }
                    val usableBottom = containerHeightPx - navClearancePx
                    val overflow = (currentAnchorBottom + desiredMenuSpace) - usableBottom
                    if (overflow > 0f) {
                        val targetScroll = (historyScrollState.value + overflow.roundToInt())
                            .coerceAtMost(historyScrollState.maxValue)
                        historyScrollState.scrollTo(targetScroll)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(historyScrollState)
                    .padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
            // 2. PROGRESS RING (Same formula as Home: taken, missed, scheduled)
            if (uiState.totalDosesForDate > 0) {
                val progressTitle = stringResource(
                    when {
                        isFutureDate -> R.string.progress_title_future
                        uiState.isPastDate -> R.string.progress_title_past
                        else -> R.string.progress_title
                    }
                )
                Box(modifier = Modifier.padding(horizontal = horizontalPadding)) {
                    com.mediciplanner.app.ui.screens.home.components.ProgressRing(
                        progressTaken = uiState.completedDosesForDate,
                        progressMissed = uiState.missedCount,
                        progressScheduled = uiState.totalDosesForDate,
                        title = progressTitle,
                        onNavigateToTrack = { /* already on track */ }
                    )
                }
            }

            // 3. MISSED DOSE SUMMARY CARD
            if (!uiState.isLoading) {
                MissedDoseSummaryCard(
                    missedCount = uiState.missedCount,
                    totalDoses = uiState.totalDosesForDate,
                    completedDoses = uiState.completedDosesForDate,
                    hasAnyScheduledMedicine = uiState.hasAnyScheduledMedicine,
                    isFutureDate = isFutureDate,
                    isPastDate = uiState.isPastDate,
                    onClick = {
                        if (uiState.missedCount > 0 && !isFutureDate) {
                            showMissedSheet = true
                        }
                    },
                    onAddPrescription = onNavigateToPrescription,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPadding)
                )
            }

            // 4. TAKEN HISTORY LIST Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { historySectionOffsetY = it.positionInParent().y.toInt() }
                    .padding(horizontal = horizontalPadding)
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.track_history_header),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MediciTheme.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (uiState.totalDosesForDate > 0) {
                    Box(
                        modifier = Modifier
                            .background(
                                color = MediciTheme.colors.primaryContainer.copy(alpha = 0.6f),
                                shape = CircleShape
                            )
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (isFutureDate) {
                                "${toBengaliDigits(uiState.totalDosesForDate.toString())} ${stringResource(R.string.track_status_upcoming)}"
                            } else {
                                "${toBengaliDigits(uiState.completedDosesForDate.toString())}/${toBengaliDigits(uiState.totalDosesForDate.toString())} ${stringResource(R.string.status_taken_label)}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isFutureDate) {
                                MediciTheme.colors.textSecondary
                            } else {
                                MediciTheme.colors.accessiblePrimaryAccent()
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Single-row search input + external fixed Filters entry button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPadding)
                    .testTag("track_search_filter_row"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SearchBox(
                    query = uiState.nameQuery,
                    onQueryChange = { trackViewModel.updateNameQuery(it) },
                    onSubmit = {
                        coroutineScope.launch {
                            historyScrollState.animateScrollTo(historySectionOffsetY)
                        }
                    },
                    placeholder = stringResource(R.string.track_name_filter_placeholder),
                    accentColor = accentColor,
                    modifier = Modifier.weight(1f)
                )

                FiltersButton(
                    activeCount = activeSheetFilterCount,
                    onClick = {
                        focusManager.clearFocus()
                        expandedQuickFilter = null
                        showAdvanceFilterSheet = true
                    },
                    accentColor = accentColor
                )
            }

            // Compact 3-dropdown quick-filter pill row (single-select entry matching chip dimensions)
            QuickFilterDropdownRow(
                selectedSlots = uiState.selectedSlots,
                selectedTypes = uiState.selectedTypes,
                selectedFoodRules = uiState.selectedFoodRules,
                expandedField = expandedQuickFilter,
                accentColor = accentColor,
                onToggleField = { field ->
                    expandedQuickFilter = if (expandedQuickFilter == field) null else field
                },
                modifier = Modifier.onGloballyPositioned {
                    quickFilterRowBottomY = it.positionInWindow().y + it.size.height
                    quickFilterMeasuredScrollY = historyScrollState.value
                }
            )

            // History / Empty Content
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPadding)
            ) {
                when {
                    uiState.isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(MediciTheme.spacing.large),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = MediciTheme.colors.accessiblePrimaryAccent(),
                                strokeWidth = 3.dp
                            )
                        }
                    }

                    uiState.trackedDoses.isEmpty() -> {
                        val isFilteredEmpty = uiState.hasActiveFilters
                        val emptyActionLabel: String?
                        val emptyActionClick: (() -> Unit)?
                        when {
                            isFilteredEmpty -> {
                                emptyActionLabel = stringResource(R.string.track_clear_filters)
                                emptyActionClick = {
                                    expandedQuickFilter = null
                                    trackViewModel.clearAllFilters()
                                }
                            }
                            selectedDate != uiState.todayDate -> {
                                emptyActionLabel = stringResource(R.string.track_empty_action_today)
                                emptyActionClick = {
                                    trackViewModel.selectDate(uiState.todayDate)
                                    dateStripCenterRequestToken += 1
                                }
                            }
                            onNavigateToPrescription != null -> {
                                emptyActionLabel = stringResource(R.string.track_empty_action_add_prescription)
                                emptyActionClick = onNavigateToPrescription
                            }
                            else -> {
                                emptyActionLabel = null
                                emptyActionClick = null
                            }
                        }

                        EmptyStateView(
                            icon = Icons.Outlined.CheckCircle,
                            title = stringResource(
                                if (isFilteredEmpty) R.string.track_filtered_empty_title
                                else R.string.empty_track_title
                            ),
                            subtitle = stringResource(
                                when {
                                    isFilteredEmpty -> R.string.track_filtered_empty_desc
                                    !uiState.hasAnyScheduledMedicine -> R.string.empty_track_desc
                                    isFutureDate -> R.string.track_future_empty_state_desc
                                    uiState.isPastDate -> R.string.track_past_empty_state_desc
                                    else -> R.string.track_today_empty_state_desc
                                }
                            ),
                            illustrationStyle = EmptyStateIllustrationStyle.PLANT_WELLNESS,
                            actionLabel = emptyActionLabel,
                            onActionClick = emptyActionClick,
                            testTag = "track_empty_state",
                            modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
                        )
                    }

                    uiState.filteredGroupedHistory.isEmpty() -> {
                        val isDarkTheme = MediciTheme.colors.isDark
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MediciTheme.colors.card
                            ),
                            border = BorderStroke(
                                width = 1.dp,
                                color = MediciTheme.colors.actionButtonFill.copy(alpha = 0.22f)
                            ),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = if (isDarkTheme) {
                                                listOf(
                                                    MediciTheme.colors.primaryContainer.copy(alpha = 0.18f),
                                                    MediciTheme.colors.card
                                                )
                                            } else {
                                                listOf(
                                                    MediciTheme.colors.primaryContainer.copy(alpha = 0.72f),
                                                    lerp(
                                                        MediciTheme.colors.primaryContainer,
                                                        MediciTheme.colors.card,
                                                        0.48f
                                                    )
                                                )
                                            }
                                        )
                                    )
                                    .padding(horizontal = 20.dp, vertical = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.track_filtered_empty_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MediciTheme.colors.textPrimary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("track_filtered_empty_text")
                                )
                                Text(
                                    text = stringResource(R.string.track_filtered_empty_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MediciTheme.colors.textSecondary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (uiState.hasActiveFilters) {
                                    OutlinedButton(
                                        onClick = {
                                            expandedQuickFilter = null
                                            trackViewModel.clearAllFilters()
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.7f)),
                                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .padding(top = 4.dp)
                                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                            .testTag("track_filtered_empty_clear_button")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.track_clear_filters),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = accentColor,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        // Grouped History by Schedule Slot
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            uiState.filteredGroupedHistory.forEach { (slot, dosesInSlot) ->
                                SlotGroupSection(
                                    slot = slot,
                                    doses = dosesInSlot,
                                    is24Hour = uiState.is24Hour,
                                    canUndo = isSelectedDateToday,
                                    isFutureDate = isFutureDate,
                                    onMarkTaken = { trackViewModel.markAsTaken(it) },
                                    onUndoTaken = { pendingUndoDose = it }
                                )
                            }
                        }
                    }
                }
            }

            // Bottom clearance for overlaid FloatingBottomNavBar + system navigation bar
            Spacer(
                modifier = Modifier
                    .navigationBarsPadding()
                    .height(112.dp)
            )
            }

            // Soft vertical gradient backdrop scrim + anchored bounded dropdown overlay (avoids PopupWindow / BLASTBufferQueue logs)
            val isDarkOverlay = MediciTheme.colors.isDark
            val scrimColorStops = remember(isDarkOverlay) {
                if (isDarkOverlay) {
                    listOf(
                        0.00f to Color.Black.copy(alpha = 0.14f),
                        0.20f to Color.Black.copy(alpha = 0.24f),
                        0.50f to Color.Black.copy(alpha = 0.36f),
                        1.00f to Color.Black.copy(alpha = 0.44f)
                    )
                } else {
                    listOf(
                        0.00f to Color.Black.copy(alpha = 0.10f),
                        0.20f to Color.Black.copy(alpha = 0.18f),
                        0.50f to Color.Black.copy(alpha = 0.28f),
                        1.00f to Color.Black.copy(alpha = 0.36f)
                    )
                }
            }
            val bottomBarScrimController = LocalBottomBarScrimController.current

            val scrimInteraction = remember { MutableInteractionSource() }
            val allLabel = stringResource(R.string.filter_slot_all)
            var lastExpandedField by remember { mutableStateOf<QuickDropdownField?>(null) }
            if (expandedQuickFilter != null) {
                lastExpandedField = expandedQuickFilter
            }

            // Track anchor continuously against live scroll offset to avoid 1-frame lag during scrollTo adjustments.
            val containerHeightPxInt = containerHeightPx.roundToInt().coerceAtLeast(0)
            val rawScrimTopPx = if (quickFilterRowBottomY > overlayRootTopY) {
                ((quickFilterRowBottomY - overlayRootTopY) - (historyScrollState.value - quickFilterMeasuredScrollY))
                    .coerceIn(0f, containerHeightPx)
            } else {
                0f
            }
            val scrimTopPxInt = rawScrimTopPx.roundToInt().coerceIn(0, containerHeightPxInt)
            val bottomNavScrimHeightPxInt = if (bottomBarScrimController != null && bottomBarScrimController.navBarHeightPx > 0) {
                bottomBarScrimController.navBarHeightPx.coerceAtMost(containerHeightPxInt - scrimTopPxInt)
            } else {
                0
            }
            val scrimBottomPxInt = (containerHeightPxInt - bottomNavScrimHeightPxInt).coerceIn(scrimTopPxInt, containerHeightPxInt)
            val scrimHeightPxInt = (scrimBottomPxInt - scrimTopPxInt).coerceAtLeast(0)
            val safeTotalScrimHeightPx = (containerHeightPxInt - scrimTopPxInt).coerceAtLeast(1).toFloat()
            val trackScrimBrush = remember(scrimColorStops, safeTotalScrimHeightPx) {
                Brush.verticalGradient(
                    colorStops = scrimColorStops.toTypedArray(),
                    startY = 0f,
                    endY = safeTotalScrimHeightPx
                )
            }
            val navScrimStartYPx = -scrimHeightPxInt.toFloat()
            val navScrimEndYPx = (safeTotalScrimHeightPx - scrimHeightPxInt.toFloat()).coerceAtLeast(navScrimStartYPx + 1f)

            SideEffect {
                bottomBarScrimController?.let { controller ->
                    val shouldShow = expandedQuickFilter != null
                    if (controller.isVisible != shouldShow) controller.isVisible = shouldShow
                    if (controller.colorStops != scrimColorStops) controller.colorStops = scrimColorStops
                    if (controller.gradientStartYPx != navScrimStartYPx) controller.gradientStartYPx = navScrimStartYPx
                    if (controller.gradientEndYPx != navScrimEndYPx) controller.gradientEndYPx = navScrimEndYPx
                    if (controller.onDismiss == null) controller.onDismiss = { expandedQuickFilter = null }
                }
            }
            DisposableEffect(bottomBarScrimController) {
                onDispose {
                    bottomBarScrimController?.apply {
                        isVisible = false
                        onDismiss = null
                    }
                }
            }

            val rawAnchorBottomPx = scrimTopPxInt.toFloat() + menuGapPx
            val minPickerHeightPx = with(density) { 120.dp.toPx() }
            val maxTopPx = (containerHeightPx - navClearancePx - minPickerHeightPx).coerceAtLeast(0f)
            val pickerTopPx = rawAnchorBottomPx.coerceIn(0f, maxTopPx)
            val availableBelowDp = with(density) {
                (containerHeightPx - navClearancePx - pickerTopPx).coerceAtLeast(0f).toDp()
            }
            val pickerMaxHeight = minOf(260.dp, availableBelowDp.coerceAtLeast(120.dp))

            androidx.compose.animation.AnimatedVisibility(
                visible = expandedQuickFilter != null,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(120)),
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(0, scrimTopPxInt) }
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(
                            constraints.copy(
                                minHeight = scrimHeightPxInt,
                                maxHeight = scrimHeightPxInt
                            )
                        )
                        layout(placeable.width, scrimHeightPxInt) {
                            placeable.place(0, 0)
                        }
                    }
                    .zIndex(1f)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(trackScrimBrush)
                        .clickable(
                            interactionSource = scrimInteraction,
                            indication = null
                        ) { expandedQuickFilter = null }
                        .testTag("track_quick_filter_scrim")
                )
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = expandedQuickFilter != null,
                enter = expandVertically(tween(160)) + fadeIn(tween(120)),
                exit = shrinkVertically(tween(130)) + fadeOut(tween(100)),
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(0, pickerTopPx.roundToInt()) }
                    .padding(horizontal = horizontalPadding)
                    .zIndex(2f)
            ) {
                val activePickerField = expandedQuickFilter ?: lastExpandedField
                when (activePickerField) {
                    QuickDropdownField.SLOT -> {
                        val selectedSlotItems = DoseSlot.entries
                            .filter { it in uiState.selectedSlots }
                            .map { it to stringResource(getDoseSlotResId(it)) }
                        QuickSingleSelectList(
                            options = listOf(null to allLabel) + DoseSlot.entries.map { slot ->
                                slot to stringResource(getDoseSlotResId(slot))
                            },
                            selectedOption = uiState.selectedSlots.singleOrNull(),
                            isAllSelected = uiState.selectedSlots.isEmpty(),
                            optionTag = { slot ->
                                if (slot == null) "track_quick_slot_option_all"
                                else "track_quick_slot_option_${slot.name.lowercase()}"
                            },
                            accentColor = accentColor,
                            onSelect = { slot ->
                                trackViewModel.selectSlot(slot)
                                expandedQuickFilter = null
                            },
                            containerTestTag = "track_quick_slot_dropdown_list",
                            multiSelections = selectedSlotItems,
                            onRemoveSelection = { slot -> trackViewModel.toggleSlotFilter(slot) },
                            maxHeight = pickerMaxHeight,
                            resetScrollKey = expandedQuickFilter
                        )
                    }

                    QuickDropdownField.TYPE -> {
                        val selectedTypeItems = MedicineType.entries
                            .filter { it in uiState.selectedTypes }
                            .map { it to stringResource(getMedicineTypeResId(it)) }
                        QuickSingleSelectList(
                            options = listOf(null to allLabel) + MedicineType.entries.map { type ->
                                type to stringResource(getMedicineTypeResId(type))
                            },
                            selectedOption = uiState.selectedTypes.singleOrNull(),
                            isAllSelected = uiState.selectedTypes.isEmpty(),
                            optionTag = { type ->
                                if (type == null) "track_quick_type_option_all"
                                else "track_quick_type_option_${type.name.lowercase()}"
                            },
                            accentColor = accentColor,
                            onSelect = { type ->
                                trackViewModel.setSingleTypeFilter(type)
                                expandedQuickFilter = null
                            },
                            containerTestTag = "track_quick_type_dropdown_list",
                            multiSelections = selectedTypeItems,
                            onRemoveSelection = { type -> trackViewModel.toggleTypeFilter(type) },
                            maxHeight = pickerMaxHeight,
                            resetScrollKey = expandedQuickFilter
                        )
                    }

                    QuickDropdownField.FOOD_RULE -> {
                        val selectedFoodRuleItems = FoodRule.entries
                            .filter { it in uiState.selectedFoodRules }
                            .map { it to stringResource(getFoodRuleResId(it)) }
                        QuickSingleSelectList(
                            options = listOf(null to allLabel) + FoodRule.entries.map { rule ->
                                rule to stringResource(getFoodRuleResId(rule))
                            },
                            selectedOption = uiState.selectedFoodRules.singleOrNull(),
                            isAllSelected = uiState.selectedFoodRules.isEmpty(),
                            optionTag = { rule ->
                                if (rule == null) "track_quick_food_rule_option_all"
                                else "track_quick_food_rule_option_${rule.name.lowercase()}"
                            },
                            accentColor = accentColor,
                            onSelect = { rule ->
                                trackViewModel.setSingleFoodRuleFilter(rule)
                                expandedQuickFilter = null
                            },
                            containerTestTag = "track_quick_food_rule_dropdown_list",
                            multiSelections = selectedFoodRuleItems,
                            onRemoveSelection = { rule -> trackViewModel.toggleFoodRuleFilter(rule) },
                            maxHeight = pickerMaxHeight,
                            resetScrollKey = expandedQuickFilter
                        )
                    }

                    null -> Unit
                }
            }
        }
    }

    if (showAdvanceFilterSheet) {
        AdvanceFilterSheet(
            selectedSlots = uiState.selectedSlots,
            selectedTypes = uiState.selectedTypes,
            selectedFoodRules = uiState.selectedFoodRules,
            hasAnyActiveFilters = uiState.hasActiveFilters,
            accentColor = accentColor,
            onToggleSlot = { trackViewModel.toggleSlotFilter(it) },
            onClearSlots = { trackViewModel.selectSlot(null) },
            onToggleType = { trackViewModel.toggleTypeFilter(it) },
            onClearTypes = { trackViewModel.setSingleTypeFilter(null) },
            onToggleFoodRule = { trackViewModel.toggleFoodRuleFilter(it) },
            onClearFoodRules = { trackViewModel.setSingleFoodRuleFilter(null) },
            onClearAllFilters = { trackViewModel.clearAllFilters() },
            onDismiss = { showAdvanceFilterSheet = false }
        )
    }

    // 3. MODAL BOTTOM SHEET (Missed Details)
    if (showMissedSheet) {
        MissedDosesBottomSheet(
            missedGrouped = uiState.missedDoseItemsGroupedBySlot,
            is24Hour = uiState.is24Hour,
            isFutureDate = isFutureDate,
            isPastDate = uiState.isPastDate,
            onDismiss = { showMissedSheet = false },
            onMarkTaken = { trackViewModel.markAsTaken(it) },
            onMarkAllTaken = {
                trackViewModel.markAllMissedAsTaken()
                showMissedSheet = false
            }
        )
    }

    val doseToUndo = pendingUndoDose
    if (doseToUndo != null) {
        AlertDialog(
            onDismissRequest = { pendingUndoDose = null },
            shape = RoundedCornerShape(20.dp),
            containerColor = MediciTheme.colors.card,
            title = {
                ApplyModalWindowBlurBehind()
                Text(
                    text = stringResource(R.string.track_undo_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MediciTheme.colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.track_undo_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MediciTheme.colors.textSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingUndoDose = null
                        trackViewModel.undoTaken(doseToUndo)
                    },
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("track_undo_confirm")
                ) {
                    Text(
                        text = stringResource(R.string.track_undo_confirm),
                        color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingUndoDose = null },
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("track_undo_cancel")
                ) {
                    Text(
                        text = stringResource(R.string.prescription_cancel),
                        color = MediciTheme.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        )
    }
}

@Composable
private fun SearchBox(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    placeholder: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag("track_search_box"),
        shape = RoundedCornerShape(16.dp),
        color = MediciTheme.colors.card,
        border = BorderStroke(
            width = 1.dp,
            color = if (MediciTheme.colors.isDark) {
                MediciTheme.colors.outlineVariant
            } else {
                MediciTheme.colors.textSecondary.copy(alpha = 0.45f)
            }
        ),
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = if (query.isNotBlank()) 0.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    focusRequester.requestFocus()
                    keyboardController?.show()
                    onSubmit()
                },
                modifier = Modifier.testTag("track_search_submit_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = stringResource(R.string.track_search_action_desc),
                    tint = if (query.isNotBlank()) accentColor else MediciTheme.colors.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isBlank()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MediciTheme.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            onSubmit()
                            keyboardController?.hide()
                            focusManager.clearFocus()
                        }
                    ),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MediciTheme.colors.textPrimary
                    ),
                    cursorBrush = SolidColor(accentColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .testTag("track_name_filter_input")
                )
            }

            if (query.isNotBlank()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.testTag("track_clear_search_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.track_clear_search_desc),
                        tint = MediciTheme.colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FiltersButton(
    activeCount: Int,
    onClick: () -> Unit,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val hasActiveFilters = activeCount > 0
    val filtersLabel = stringResource(R.string.track_filters_button_label)
    val badgeText = toBengaliDigits(activeCount.toString())
    val contentDesc = if (hasActiveFilters) {
        "$filtersLabel ($badgeText)"
    } else {
        filtersLabel
    }

    val containerColor = if (hasActiveFilters) {
        accentColor.copy(alpha = if (MediciTheme.colors.isDark) 0.16f else 0.08f)
    } else {
        MediciTheme.colors.card
    }
    val borderColor = when {
        hasActiveFilters -> accentColor.copy(alpha = if (MediciTheme.colors.isDark) 0.7f else 0.85f)
        MediciTheme.colors.isDark -> MediciTheme.colors.outlineVariant
        else -> MediciTheme.colors.textSecondary.copy(alpha = 0.45f)
    }
    val borderWidth = if (hasActiveFilters && !MediciTheme.colors.isDark) 1.25.dp else 1.dp

    Box(modifier = modifier.size(48.dp)) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(16.dp),
            color = containerColor,
            border = BorderStroke(borderWidth, borderColor),
            tonalElevation = 0.dp,
            modifier = Modifier
                .fillMaxSize()
                .semantics {
                    role = Role.Button
                    contentDescription = contentDesc
                }
                .testTag("track_filters_button")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = if (hasActiveFilters) accentColor else MediciTheme.colors.textPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        if (hasActiveFilters) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 2.dp)
                    .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                    .background(color = accentColor, shape = CircleShape)
                    .padding(horizontal = 4.dp)
                    .testTag("track_filters_badge"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MediciTheme.colors.surface,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

private enum class QuickDropdownField {
    SLOT,
    TYPE,
    FOOD_RULE
}

@Composable
private fun QuickFilterDropdownRow(
    selectedSlots: Set<DoseSlot>,
    selectedTypes: Set<MedicineType>,
    selectedFoodRules: Set<FoodRule>,
    expandedField: QuickDropdownField?,
    accentColor: Color,
    onToggleField: (QuickDropdownField) -> Unit,
    modifier: Modifier = Modifier
) {
    val allLabel = stringResource(R.string.filter_slot_all)
    val scheduleLabel = stringResource(R.string.track_filter_schedule_label)
    val typeLabel = stringResource(R.string.track_filter_type_label)
    val ruleLabel = stringResource(R.string.track_filter_rule_label)

    val slotValue = when (selectedSlots.size) {
        0 -> allLabel
        1 -> stringResource(getDoseSlotResId(selectedSlots.first()))
        else -> stringResource(
            R.string.track_advance_filter_multiple_count,
            toBengaliDigits(selectedSlots.size.toString())
        )
    }
    val typeValue = when (selectedTypes.size) {
        0 -> allLabel
        1 -> stringResource(getMedicineTypeResId(selectedTypes.first()))
        else -> stringResource(
            R.string.track_advance_filter_multiple_count,
            toBengaliDigits(selectedTypes.size.toString())
        )
    }
    val foodRuleValue = when (selectedFoodRules.size) {
        0 -> allLabel
        1 -> stringResource(getFoodRuleResId(selectedFoodRules.first()))
        else -> stringResource(
            R.string.track_advance_filter_multiple_count,
            toBengaliDigits(selectedFoodRules.size.toString())
        )
    }

    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .testTag("track_quick_filter_row"),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item(key = "quick_slot") {
            FloatingLabelFilterDropdown(
                label = scheduleLabel,
                value = slotValue,
                isActive = selectedSlots.isNotEmpty(),
                isExpanded = expandedField == QuickDropdownField.SLOT,
                accentColor = accentColor,
                onClick = { onToggleField(QuickDropdownField.SLOT) },
                testTag = "track_quick_filter_slot",
                labelTestTag = "track_quick_filter_slot_label",
                valueTestTag = "track_quick_filter_slot_value"
            )
        }
        item(key = "quick_type") {
            FloatingLabelFilterDropdown(
                label = typeLabel,
                value = typeValue,
                isActive = selectedTypes.isNotEmpty(),
                isExpanded = expandedField == QuickDropdownField.TYPE,
                accentColor = accentColor,
                onClick = { onToggleField(QuickDropdownField.TYPE) },
                testTag = "track_quick_filter_type",
                labelTestTag = "track_quick_filter_type_label",
                valueTestTag = "track_quick_filter_type_value"
            )
        }
        item(key = "quick_food_rule") {
            FloatingLabelFilterDropdown(
                label = ruleLabel,
                value = foodRuleValue,
                isActive = selectedFoodRules.isNotEmpty(),
                isExpanded = expandedField == QuickDropdownField.FOOD_RULE,
                accentColor = accentColor,
                onClick = { onToggleField(QuickDropdownField.FOOD_RULE) },
                testTag = "track_quick_filter_food_rule",
                labelTestTag = "track_quick_filter_food_rule_label",
                valueTestTag = "track_quick_filter_food_rule_value"
            )
        }
    }
}

@Composable
private fun FloatingLabelFilterDropdown(
    label: String,
    value: String,
    isActive: Boolean,
    isExpanded: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    testTag: String,
    labelTestTag: String,
    valueTestTag: String,
    modifier: Modifier = Modifier
) {
    val arrowRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = tween(durationMillis = 150),
        label = "quick_pill_arrow"
    )
    val containerColor = when {
        isActive -> accentColor.copy(alpha = if (MediciTheme.colors.isDark) 0.18f else 0.08f)
        isExpanded -> accentColor.copy(alpha = if (MediciTheme.colors.isDark) 0.12f else 0.06f)
        else -> MediciTheme.colors.surface
    }
    val borderColor = when {
        isExpanded -> accentColor
        isActive -> accentColor.copy(alpha = 0.8f)
        else -> MediciTheme.colors.outlineVariant
    }
    val labelColor = if (isActive || isExpanded) accentColor else MediciTheme.colors.textSecondary
    val valueColor = if (isActive || isExpanded) accentColor else MediciTheme.colors.textPrimary

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = "$label: $value"
            }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    lineHeight = 12.sp
                ),
                fontWeight = if (isActive || isExpanded) FontWeight.SemiBold else FontWeight.Medium,
                color = labelColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(start = 6.dp)
                    .widthIn(max = 120.dp)
                    .testTag(labelTestTag)
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = containerColor,
                border = BorderStroke(if (isExpanded || isActive) 1.25.dp else 1.dp, borderColor),
                tonalElevation = 0.dp
            ) {
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .widthIn(min = 88.dp, max = 164.dp)
                        .padding(start = 12.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = value,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isActive || isExpanded) FontWeight.Bold else FontWeight.Medium,
                        color = valueColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .testTag(valueTestTag)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = labelColor,
                        modifier = Modifier
                            .size(18.dp)
                            .rotate(arrowRotation)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AdvanceFilterSheet(
    selectedSlots: Set<DoseSlot>,
    selectedTypes: Set<MedicineType>,
    selectedFoodRules: Set<FoodRule>,
    hasAnyActiveFilters: Boolean,
    accentColor: Color,
    onToggleSlot: (DoseSlot) -> Unit,
    onClearSlots: () -> Unit,
    onToggleType: (MedicineType) -> Unit,
    onClearTypes: () -> Unit,
    onToggleFoodRule: (FoodRule) -> Unit,
    onClearFoodRules: () -> Unit,
    onClearAllFilters: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val allLabel = stringResource(R.string.filter_slot_all)
    var hadFiltersOnOpen by remember { mutableStateOf(hasAnyActiveFilters) }
    val handleClearAllFilters: () -> Unit = {
        hadFiltersOnOpen = false
        onClearAllFilters()
    }
    val handleDismiss: () -> Unit = {
        hadFiltersOnOpen = false
        onDismiss()
    }
    LaunchedEffect(hasAnyActiveFilters) {
        if (!hasAnyActiveFilters) {
            hadFiltersOnOpen = false
        }
    }

    val slotSummaryText = when (selectedSlots.size) {
        0 -> allLabel
        1 -> stringResource(getDoseSlotResId(selectedSlots.first()))
        else -> stringResource(
            R.string.track_advance_filter_multiple_count,
            toBengaliDigits(selectedSlots.size.toString())
        )
    }
    val typeSummaryText = when (selectedTypes.size) {
        0 -> allLabel
        1 -> stringResource(getMedicineTypeResId(selectedTypes.first()))
        else -> stringResource(
            R.string.track_advance_filter_multiple_count,
            toBengaliDigits(selectedTypes.size.toString())
        )
    }
    val foodRuleSummaryText = when (selectedFoodRules.size) {
        0 -> allLabel
        1 -> stringResource(getFoodRuleResId(selectedFoodRules.first()))
        else -> stringResource(
            R.string.track_advance_filter_multiple_count,
            toBengaliDigits(selectedFoodRules.size.toString())
        )
    }

    val chipColors = FilterChipDefaults.filterChipColors(
        containerColor = MediciTheme.colors.surface,
        labelColor = MediciTheme.colors.textPrimary,
        selectedContainerColor = accentColor.copy(alpha = if (MediciTheme.colors.isDark) 0.22f else 0.12f),
        selectedLabelColor = accentColor,
        selectedLeadingIconColor = accentColor
    )
    val unselectedBorderColor = if (MediciTheme.colors.isDark) {
        MediciTheme.colors.outlineVariant
    } else {
        MediciTheme.colors.textSecondary.copy(alpha = 0.35f)
    }
    val selectedBorderColor = accentColor.copy(alpha = 0.85f)

    @Composable
    fun chipBorder(isSelected: Boolean) = FilterChipDefaults.filterChipBorder(
        enabled = true,
        selected = isSelected,
        borderColor = unselectedBorderColor,
        selectedBorderColor = selectedBorderColor,
        borderWidth = 1.dp,
        selectedBorderWidth = 1.25.dp
    )

    ModalBottomSheet(
        onDismissRequest = handleDismiss,
        sheetState = sheetState,
        containerColor = MediciTheme.colors.card,
        scrimColor = modalBackdropScrimColor(
            isDark = MediciTheme.colors.isDark,
            useRealBlur = MediciTheme.capabilities.useRealBlur
        ),
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = MediciTheme.colors.textSecondary.copy(alpha = if (MediciTheme.colors.isDark) 0.48f else 0.32f)
            )
        }
    ) {
        ApplyModalWindowBlurBehind(dimAmount = 0f)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = MediciTheme.spacing.large)
                .padding(bottom = MediciTheme.spacing.large)
                .testTag("track_advance_filter_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Sticky Header: title and close button (single reset action stays in sticky footer)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.track_advance_filter_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MediciTheme.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = handleDismiss,
                    modifier = Modifier.testTag("track_advance_filter_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.track_advance_filter_close_desc),
                        tint = MediciTheme.colors.textSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Conflict-aware notice shown when opening the sheet with existing active filters
            if (hadFiltersOnOpen && hasAnyActiveFilters) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accentColor.copy(alpha = if (MediciTheme.colors.isDark) 0.16f else 0.08f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
                    tonalElevation = 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("track_advance_filter_conflict_notice")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.track_advance_filter_conflict_notice),
                            style = MaterialTheme.typography.labelSmall,
                            color = MediciTheme.colors.textPrimary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = handleClearAllFilters,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("track_advance_filter_conflict_clear")
                        ) {
                            Text(
                                text = stringResource(R.string.track_advance_filter_quick_clear),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = accentColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // Scrollable synced filters: single-row slot chips + multi-select MedicineType & FoodRule (no duplicate dropdown summary boxes)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(MediciTheme.spacing.medium)
            ) {
                FilterGroupHeader(
                    label = stringResource(R.string.track_filter_schedule_label),
                    summary = slotSummaryText,
                    isActive = selectedSlots.isNotEmpty(),
                    accentColor = accentColor,
                    summaryTestTag = "track_sheet_filter_slot_value"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .testTag("track_sheet_slot_row"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isAllSlots = selectedSlots.isEmpty()
                    FilterChip(
                        selected = isAllSlots,
                        onClick = onClearSlots,
                        label = {
                            Text(
                                text = allLabel,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = if (isAllSlots) {
                            { Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }
                        } else null,
                        colors = chipColors,
                        border = chipBorder(isAllSlots),
                        modifier = Modifier.testTag("track_slot_filter_option_all")
                    )
                    DoseSlot.entries.forEach { slot ->
                        val isSelected = slot in selectedSlots
                        FilterChip(
                            selected = isSelected,
                            onClick = { onToggleSlot(slot) },
                            label = {
                                Text(
                                    text = stringResource(getDoseSlotResId(slot)),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = if (isSelected) {
                                { Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }
                            } else null,
                            colors = chipColors,
                            border = chipBorder(isSelected),
                            modifier = Modifier.testTag("track_slot_filter_option_${slot.name.lowercase()}")
                        )
                    }
                }

                FilterGroupHeader(
                    label = stringResource(R.string.track_filter_type_label),
                    summary = typeSummaryText,
                    isActive = selectedTypes.isNotEmpty(),
                    accentColor = accentColor,
                    summaryTestTag = "track_multi_filter_type_value"
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val isAllTypes = selectedTypes.isEmpty()
                    FilterChip(
                        selected = isAllTypes,
                        onClick = onClearTypes,
                        label = { Text(text = allLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = if (isAllTypes) {
                            { Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }
                        } else null,
                        colors = chipColors,
                        border = chipBorder(isAllTypes),
                        modifier = Modifier.testTag("track_type_filter_option_all")
                    )
                    MedicineType.entries.forEach { type ->
                        val isSelected = type in selectedTypes
                        FilterChip(
                            selected = isSelected,
                            onClick = { onToggleType(type) },
                            label = {
                                Text(
                                    text = stringResource(getMedicineTypeResId(type)),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = if (isSelected) {
                                { Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }
                            } else null,
                            colors = chipColors,
                            border = chipBorder(isSelected),
                            modifier = Modifier.testTag("track_type_filter_option_${type.name.lowercase()}")
                        )
                    }
                }

                FilterGroupHeader(
                    label = stringResource(R.string.track_filter_food_rule_label),
                    summary = foodRuleSummaryText,
                    isActive = selectedFoodRules.isNotEmpty(),
                    accentColor = accentColor,
                    summaryTestTag = "track_multi_filter_food_rule_value"
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val isAllRules = selectedFoodRules.isEmpty()
                    FilterChip(
                        selected = isAllRules,
                        onClick = onClearFoodRules,
                        label = { Text(text = allLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = if (isAllRules) {
                            { Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }
                        } else null,
                        colors = chipColors,
                        border = chipBorder(isAllRules),
                        modifier = Modifier.testTag("track_food_rule_filter_option_all")
                    )
                    FoodRule.entries.forEach { rule ->
                        val isSelected = rule in selectedFoodRules
                        FilterChip(
                            selected = isSelected,
                            onClick = { onToggleFoodRule(rule) },
                            label = {
                                Text(
                                    text = stringResource(getFoodRuleResId(rule)),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = if (isSelected) {
                                { Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }
                            } else null,
                            colors = chipColors,
                            border = chipBorder(isSelected),
                            modifier = Modifier.testTag("track_food_rule_filter_option_${rule.name.lowercase()}")
                        )
                    }
                }
            }

            HorizontalDivider(color = MediciTheme.colors.outlineVariant)

            // Sticky footer: single Reset and primary Apply actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = handleClearAllFilters,
                    enabled = hasAnyActiveFilters,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (hasAnyActiveFilters) accentColor.copy(alpha = 0.7f) else MediciTheme.colors.outlineVariant
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("track_advance_filter_reset_button")
                ) {
                    Text(
                        text = stringResource(R.string.track_clear_filters),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (hasAnyActiveFilters) accentColor else MediciTheme.colors.textSecondary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = handleDismiss,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MediciTheme.colors.actionButtonFill,
                        contentColor = MediciTheme.colors.onActionButtonFill
                    ),
                    modifier = Modifier
                        .weight(1.4f)
                        .heightIn(min = 48.dp)
                        .testTag("track_advance_filter_apply_button")
                ) {
                    Text(
                        text = stringResource(R.string.track_advance_filter_apply),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterGroupHeader(
    label: String,
    summary: String,
    isActive: Boolean,
    accentColor: Color,
    summaryTestTag: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MediciTheme.colors.textPrimary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Surface(
            shape = CircleShape,
            color = if (isActive) {
                accentColor.copy(alpha = if (MediciTheme.colors.isDark) 0.22f else 0.12f)
            } else {
                MediciTheme.colors.card
            },
            tonalElevation = 0.dp
        ) {
            Text(
                text = summary,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                color = if (isActive) accentColor else MediciTheme.colors.textSecondary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .widthIn(max = 180.dp)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag(summaryTestTag)
            )
        }
    }
}

private const val MAX_VISIBLE_DROPDOWN_TRAIL_PILLS = 3

@Composable
private fun <T> QuickSingleSelectList(
    options: List<Pair<T?, String>>,
    selectedOption: T?,
    isAllSelected: Boolean,
    optionTag: (T?) -> String,
    accentColor: Color,
    onSelect: (T?) -> Unit,
    containerTestTag: String,
    modifier: Modifier = Modifier,
    multiSelections: List<Pair<T, String>> = emptyList(),
    onRemoveSelection: ((T) -> Unit)? = null,
    maxHeight: Dp = 260.dp,
    resetScrollKey: Any? = null
) {
    val cardColor = MediciTheme.colors.card
    val isDark = MediciTheme.colors.isDark
    val scrollbarThumbColor = MediciTheme.colors.textSecondary.copy(alpha = if (isDark) 0.65f else 0.50f)
    val scrollbarTrackColor = MediciTheme.colors.outlineVariant.copy(alpha = if (isDark) 0.40f else 0.30f)
    val listState = rememberLazyListState()

    LaunchedEffect(containerTestTag, resetScrollKey) {
        listState.scrollToItem(0)
    }

    val canScrollBackward by remember { derivedStateOf { listState.canScrollBackward } }
    val canScrollForward by remember { derivedStateOf { listState.canScrollForward } }
    val showMultiTrail = multiSelections.size >= 2 && onRemoveSelection != null

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cardColor,
        border = BorderStroke(
            width = 1.25.dp,
            color = if (isDark) {
                MediciTheme.colors.outline.copy(alpha = 0.48f)
            } else {
                MediciTheme.colors.textSecondary.copy(alpha = 0.35f)
            }
        ),
        shadowElevation = 6.dp,
        tonalElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight)
            .testTag(containerTestTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(cardColor)
        ) {
            if (showMultiTrail) {
                val visibleSelections = multiSelections.take(MAX_VISIBLE_DROPDOWN_TRAIL_PILLS)
                val overflowCount = multiSelections.size - visibleSelections.size

                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("${containerTestTag}_multi_trail"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(
                        items = visibleSelections,
                        key = { (item, _) -> optionTag(item) }
                    ) { (item, label) ->
                        val removeDesc = stringResource(R.string.track_remove_filter_desc, label)
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .clip(CircleShape)
                                .clickable { onRemoveSelection?.invoke(item) }
                                .semantics {
                                    role = Role.Button
                                    contentDescription = removeDesc
                                }
                                .testTag("${optionTag(item)}_remove_pill"),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = accentColor.copy(alpha = if (isDark) 0.22f else 0.12f),
                                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f)),
                                tonalElevation = 0.dp
                            ) {
                                Row(
                                    modifier = Modifier
                                        .widthIn(max = 148.dp)
                                        .padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = accentColor,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = null,
                                        tint = accentColor,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (overflowCount > 0) {
                        item(key = "overflow") {
                            Surface(
                                shape = CircleShape,
                                color = MediciTheme.colors.surface,
                                border = BorderStroke(1.dp, MediciTheme.colors.outlineVariant),
                                tonalElevation = 0.dp,
                                modifier = Modifier.testTag("${containerTestTag}_multi_trail_overflow")
                            ) {
                                Text(
                                    text = "+${toBengaliDigits(overflowCount.toString())}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MediciTheme.colors.textSecondary,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = MediciTheme.colors.outlineVariant.copy(alpha = 0.7f))
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
            ) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawWithContent {
                            drawContent()
                            val layoutInfo = listState.layoutInfo
                            val totalItems = layoutInfo.totalItemsCount
                            val visibleItems = layoutInfo.visibleItemsInfo
                            if (totalItems > 0 && visibleItems.isNotEmpty() && (listState.canScrollForward || listState.canScrollBackward)) {
                                val viewportHeight = layoutInfo.viewportSize.height.toFloat()
                                val avgItemHeight = visibleItems.map { it.size }.average().toFloat().coerceAtLeast(1f)
                                val estimatedContentHeight = (totalItems * avgItemHeight).coerceAtLeast(viewportHeight)
                                val trackPadding = 8.dp.toPx()
                                val trackHeight = (size.height - trackPadding * 2f).coerceAtLeast(1f)
                                val minThumbHeight = 28.dp.toPx().coerceAtMost(trackHeight)
                                val thumbHeight = ((viewportHeight / estimatedContentHeight) * trackHeight)
                                    .coerceIn(minThumbHeight, trackHeight)
                                val scrollRange = (estimatedContentHeight - viewportHeight).coerceAtLeast(1f)
                                val currentScroll = (listState.firstVisibleItemIndex * avgItemHeight + listState.firstVisibleItemScrollOffset)
                                    .coerceIn(0f, scrollRange)
                                val fraction = (currentScroll / scrollRange).coerceIn(0f, 1f)
                                val thumbTop = trackPadding + fraction * (trackHeight - thumbHeight)
                                val barWidth = 4.dp.toPx()
                                val barLeft = size.width - barWidth - 4.dp.toPx()
                                val corner = CornerRadius(barWidth / 2f, barWidth / 2f)

                                drawRoundRect(
                                    color = scrollbarTrackColor,
                                    topLeft = Offset(barLeft, trackPadding),
                                    size = Size(barWidth, trackHeight),
                                    cornerRadius = corner
                                )
                                drawRoundRect(
                                    color = scrollbarThumbColor,
                                    topLeft = Offset(barLeft, thumbTop),
                                    size = Size(barWidth, thumbHeight),
                                    cornerRadius = corner
                                )
                            }
                        }
                        .testTag("${containerTestTag}_options")
                ) {
                    items(
                        items = options,
                        key = { (option, _) -> optionTag(option) }
                    ) { (option, label) ->
                        val isSelected = if (option == null) isAllSelected else option == selectedOption
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isSelected) {
                                        accentColor.copy(alpha = if (isDark) 0.22f else 0.12f)
                                    } else {
                                        Color.Transparent
                                    }
                                )
                                .clickable { onSelect(option) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag(optionTag(option)),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) accentColor else MediciTheme.colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSelected) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                if (canScrollBackward) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp)
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(cardColor.copy(alpha = 0.96f), Color.Transparent)
                                )
                            )
                    )
                }

                if (canScrollForward) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(20.dp)
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, cardColor.copy(alpha = 0.96f))
                                )
                            )
                    )
                }
            }
        }
    }
}

/**
 * 1. Horizontal Scrollable Date Strip:
 * - Past 7 days + Today + Next 6 days (from TrackUiState.dateStripDates)
 * - Format: "DayName" (e.g. সোম, মঙ্গল) and "Date" (e.g. ০৫)
 * - Selected: filled circle with MediciTheme.colors.primary and white text
 * - Today (when unselected): primary border circle and indicator dot
 * - Unselected: transparent background with MediciTheme.colors.textSecondary
 */
private data class DateStripScrollPosition(
    val index: Int,
    val offsetPx: Int
)

private fun computeCenteredDateStripPosition(
    itemCount: Int,
    targetIndex: Int,
    viewportWidthPx: Int,
    itemWidthPx: Float,
    spacingPx: Float,
    contentPaddingPx: Float
): DateStripScrollPosition {
    if (itemCount <= 0 || viewportWidthPx <= 0 || targetIndex !in 0 until itemCount) {
        return DateStripScrollPosition(index = 0, offsetPx = 0)
    }
    val stepPx = itemWidthPx + spacingPx
    val contentWidthPx = contentPaddingPx * 2f + itemCount * itemWidthPx + (itemCount - 1) * spacingPx
    val maxScrollPx = (contentWidthPx - viewportWidthPx).coerceAtLeast(0f)
    val itemCenterInContentPx = contentPaddingPx + targetIndex * stepPx + itemWidthPx / 2f
    val desiredScrollPx = (itemCenterInContentPx - viewportWidthPx / 2f).coerceIn(0f, maxScrollPx)
    if (desiredScrollPx <= 0f || stepPx <= 0f) {
        return DateStripScrollPosition(index = 0, offsetPx = 0)
    }
    val firstIndex = (desiredScrollPx / stepPx).toInt().coerceIn(0, itemCount - 1)
    val firstOffsetPx = (desiredScrollPx - firstIndex * stepPx).roundToInt().coerceAtLeast(0)
    return DateStripScrollPosition(index = firstIndex, offsetPx = firstOffsetPx)
}

@Composable
private fun DateStrip(
    dates: List<LocalDate>,
    selectedDate: LocalDate,
    today: LocalDate = LocalDate.now(),
    onSelectDate: (LocalDate) -> Unit,
    centerRequestToken: Int = 0,
    modifier: Modifier = Modifier
) {
    val selectedPillBg = MediciTheme.colors.actionButtonFill
    val selectedPillFg = MediciTheme.colors.onActionButtonFill
    val accentInk = MediciTheme.colors.accessiblePrimaryAccent()

    val isDark = MediciTheme.colors.isDark
    val cardGradient = Brush.verticalGradient(
        colors = if (isDark) {
            listOf(
                MediciTheme.colors.primaryContainer.copy(alpha = 0.22f),
                MediciTheme.colors.card
            )
        } else {
            listOf(
                MediciTheme.colors.primaryContainer.copy(alpha = 0.82f),
                lerp(
                    MediciTheme.colors.primaryContainer,
                    MediciTheme.colors.card,
                    0.45f
                )
            )
        }
    )

    val itemWidthDp = 48.dp
    val spacingDp = MediciTheme.spacing.small
    val contentPaddingDp = 8.dp
    val density = LocalDensity.current
    val itemWidthPx = with(density) { itemWidthDp.toPx() }
    val spacingPx = with(density) { spacingDp.toPx() }
    val contentPaddingPx = with(density) { contentPaddingDp.toPx() }

    BoxWithConstraints(modifier = modifier) {
        val boundedWidthPx = if (constraints.hasBoundedWidth) constraints.maxWidth else 0
        var measuredViewportWidthPx by remember { mutableIntStateOf(0) }
        val targetIndex = remember(dates, selectedDate, today) {
            dates.indexOf(selectedDate).takeIf { it >= 0 } ?: dates.indexOf(today)
        }
        val initialViewportWidthPx = measuredViewportWidthPx.takeIf { it > 0 } ?: boundedWidthPx
        val initialPosition = computeCenteredDateStripPosition(
            itemCount = dates.size,
            targetIndex = targetIndex,
            viewportWidthPx = initialViewportWidthPx,
            itemWidthPx = itemWidthPx,
            spacingPx = spacingPx,
            contentPaddingPx = contentPaddingPx
        )

        val listState = rememberLazyListState(
            initialFirstVisibleItemIndex = initialPosition.index,
            initialFirstVisibleItemScrollOffset = initialPosition.offsetPx
        )

        val datesKey = remember(dates) {
            if (dates.isEmpty()) "" else "${dates.first()}_${dates.last()}_${dates.size}"
        }
        var centeredDatesKey by rememberSaveable { mutableStateOf("") }
        var lastCenteredViewportWidthPx by rememberSaveable { mutableIntStateOf(0) }
        var lastHandledCenterToken by rememberSaveable { mutableIntStateOf(centerRequestToken) }
        var isReadyToShow by remember { mutableStateOf(initialViewportWidthPx > 0) }

        // Center target date once per date-strip range or real viewport width change (resize/rotation),
        // so returning via bottom-nav saveState/restoreState at the same width preserves scroll position.
        LaunchedEffect(datesKey, measuredViewportWidthPx) {
            val viewportPx = measuredViewportWidthPx.takeIf { it > 0 }
                ?: listState.layoutInfo.viewportSize.width
            if (dates.isNotEmpty() && viewportPx > 0 && targetIndex >= 0) {
                val rangeChanged = centeredDatesKey != datesKey
                val viewportWidthChanged = lastCenteredViewportWidthPx != viewportPx
                if (rangeChanged || viewportWidthChanged) {
                    val position = computeCenteredDateStripPosition(
                        itemCount = dates.size,
                        targetIndex = targetIndex,
                        viewportWidthPx = viewportPx,
                        itemWidthPx = itemWidthPx,
                        spacingPx = spacingPx,
                        contentPaddingPx = contentPaddingPx
                    )
                    listState.scrollToItem(
                        index = position.index,
                        scrollOffset = position.offsetPx
                    )
                    centeredDatesKey = datesKey
                    lastCenteredViewportWidthPx = viewportPx
                }
                isReadyToShow = true
            }
        }

        // Explicit user-triggered "return to today" action smoothly recenters on today.
        LaunchedEffect(centerRequestToken, measuredViewportWidthPx) {
            val viewportPx = measuredViewportWidthPx.takeIf { it > 0 }
                ?: listState.layoutInfo.viewportSize.width
            if (centerRequestToken != lastHandledCenterToken && dates.isNotEmpty() && viewportPx > 0) {
                val todayIndex = dates.indexOf(today)
                if (todayIndex >= 0) {
                    val position = computeCenteredDateStripPosition(
                        itemCount = dates.size,
                        targetIndex = todayIndex,
                        viewportWidthPx = viewportPx,
                        itemWidthPx = itemWidthPx,
                        spacingPx = spacingPx,
                        contentPaddingPx = contentPaddingPx
                    )
                    listState.animateScrollToItem(
                        index = position.index,
                        scrollOffset = position.offsetPx
                    )
                }
                lastHandledCenterToken = centerRequestToken
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("date_strip_card"),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MediciTheme.colors.card
            ),
            border = BorderStroke(
                width = 1.dp,
                color = MediciTheme.colors.actionButtonFill.copy(alpha = 0.22f)
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            LazyRow(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { size ->
                        if (size.width > 0 && size.width != measuredViewportWidthPx) {
                            measuredViewportWidthPx = size.width
                        }
                    }
                    .graphicsLayer { alpha = if (isReadyToShow) 1f else 0f }
                    .background(cardGradient)
                    .padding(vertical = MediciTheme.spacing.small)
                    .testTag("date_strip_row"),
                contentPadding = PaddingValues(horizontal = contentPaddingDp),
                horizontalArrangement = Arrangement.spacedBy(spacingDp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(
                    items = dates,
                    key = { it.toString() }
                ) { date ->
                    val isSelected = date == selectedDate
                    val isToday = date == today
                    val dayOfWeekBengali = when (date.dayOfWeek) {
                        DayOfWeek.SUNDAY -> stringResource(R.string.day_sun)
                        DayOfWeek.MONDAY -> stringResource(R.string.day_mon)
                        DayOfWeek.TUESDAY -> stringResource(R.string.day_tue)
                        DayOfWeek.WEDNESDAY -> stringResource(R.string.day_wed)
                        DayOfWeek.THURSDAY -> stringResource(R.string.day_thu)
                        DayOfWeek.FRIDAY -> stringResource(R.string.day_fri)
                        DayOfWeek.SATURDAY -> stringResource(R.string.day_sat)
                    }
                    val dayNumber = toBengaliDigits(String.format(Locale.US, "%02d", date.dayOfMonth))

                    Column(
                        modifier = Modifier
                            .width(itemWidthDp)
                            .clip(RoundedCornerShape(16.dp))
                            .then(
                                if (isSelected) {
                                    Modifier
                                        .background(
                                            color = selectedPillBg.copy(
                                                alpha = if (MediciTheme.colors.isDark) 0.18f else 0.12f
                                            ),
                                            shape = RoundedCornerShape(16.dp)
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = selectedPillBg.copy(alpha = 0.4f),
                                            shape = RoundedCornerShape(16.dp)
                                        )
                                } else {
                                    Modifier
                                }
                            )
                            .clickable { onSelectDate(date) }
                            .padding(vertical = 6.dp)
                            .testTag("date_item_${date}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                    // Day of week text
                    Text(
                        text = dayOfWeekBengali,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected || isToday) accentInk else MediciTheme.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    // Date circle
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .background(
                                color = if (isSelected) selectedPillBg else Color.Transparent,
                                shape = CircleShape
                            )
                            .then(
                                if (isToday && !isSelected) {
                                    Modifier.border(
                                        width = 1.5.dp,
                                        color = accentInk.copy(alpha = 0.75f),
                                        shape = CircleShape
                                    )
                                } else {
                                    Modifier
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = dayNumber,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.SemiBold,
                            color = when {
                                isSelected -> selectedPillFg
                                isToday -> accentInk
                                else -> MediciTheme.colors.textSecondary
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Small indicator dot for today
                    if (isToday) {
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .background(
                                    color = accentInk,
                                    shape = CircleShape
                                )
                        )
                    } else {
                        Box(modifier = Modifier.size(4.dp))
                    }
                    }
                }
            }
        }
    }
}

/**
 * 2. Missed Dose Summary Card:
 * - No scheduled medicines: Neutral info banner (`track_no_medicines_banner`); clickable when
 *   `onAddPrescription != null` (visible CTA lives in EmptyStateView to avoid duplicate copy).
 * - Scheduled medicines exist, 0 doses on selected date: Date-aware neutral status banner.
 * - Future date with scheduled doses: Neutral upcoming-date banner (`track_upcoming_date_banner`).
 * - Has missed doses (today/past): Amber warning banner; tapping opens ModalBottomSheet.
 * - All doses taken (today/past): Mint green success banner.
 * - Pending doses remaining (today/past): Neutral remaining-count banner.
 */
@Composable
private fun MissedDoseSummaryCard(
    missedCount: Int,
    totalDoses: Int = 0,
    completedDoses: Int = 0,
    hasAnyScheduledMedicine: Boolean = true,
    isFutureDate: Boolean = false,
    isPastDate: Boolean = false,
    onClick: () -> Unit,
    onAddPrescription: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val amberColor = MediciTheme.colors.warning
    val amberAccent = MediciTheme.colors.accessibleSemanticAccent(amberColor)
    val mintGreenColor = MediciTheme.colors.success
    val mintGreenAccent = MediciTheme.colors.accessibleSemanticAccent(mintGreenColor)
    val neutralColor = MediciTheme.colors.textSecondary
    val isNoMedicines = !hasAnyScheduledMedicine
    val isNoScheduledForDate = hasAnyScheduledMedicine && totalDoses == 0
    val hasMissed = !isNoMedicines && !isFutureDate && missedCount > 0
    val isAllTaken = hasAnyScheduledMedicine && !isFutureDate && !hasMissed && totalDoses > 0 && completedDoses >= totalDoses
    val remainingCount = (totalDoses - completedDoses - missedCount).coerceAtLeast(0)
    val isClickable = hasMissed || (isNoMedicines && onAddPrescription != null)

    val isDark = MediciTheme.colors.isDark
    val containerColor = when {
        hasMissed -> lerp(MediciTheme.colors.card, amberColor, if (isDark) 0.08f else 0.05f)
        isAllTaken -> lerp(MediciTheme.colors.card, mintGreenColor, if (isDark) 0.10f else 0.06f)
        else -> MediciTheme.colors.surface
    }
    val accentColor = when {
        hasMissed -> amberAccent
        isAllTaken -> mintGreenAccent
        else -> neutralColor
    }
    val iconBgColor = when {
        hasMissed -> amberColor.copy(alpha = 0.12f)
        isAllTaken -> mintGreenColor.copy(alpha = 0.14f)
        else -> MediciTheme.colors.textSecondary.copy(alpha = 0.12f)
    }
    val allGoodTextColor = mintGreenAccent
    val borderColor = when {
        hasMissed -> amberAccent.copy(alpha = 0.32f)
        isAllTaken -> mintGreenAccent.copy(alpha = 0.35f)
        else -> MediciTheme.colors.outline.copy(alpha = 0.35f)
    }
    val summaryText = when {
        isNoMedicines -> stringResource(R.string.track_no_medicines_banner)
        isNoScheduledForDate && isFutureDate -> stringResource(R.string.track_future_no_scheduled_doses)
        isNoScheduledForDate && isPastDate -> stringResource(R.string.track_past_no_scheduled_doses)
        isNoScheduledForDate -> stringResource(R.string.track_today_no_scheduled_doses)
        isFutureDate -> stringResource(R.string.track_upcoming_date_banner)
        hasMissed && isPastDate -> stringResource(R.string.track_missed_doses_count, toBengaliDigits(missedCount.toString()))
        hasMissed -> stringResource(R.string.track_missed_doses_summary, toBengaliDigits(missedCount.toString()))
        isAllTaken && isPastDate -> stringResource(R.string.track_past_all_good_message)
        isAllTaken -> stringResource(R.string.track_all_good_message)
        remainingCount > 0 && isPastDate -> stringResource(R.string.track_past_pending_summary, toBengaliDigits(remainingCount.toString()))
        remainingCount > 0 -> stringResource(R.string.track_today_pending_summary, toBengaliDigits(remainingCount.toString()))
        isPastDate -> stringResource(R.string.track_past_no_missed_doses)
        else -> stringResource(R.string.track_no_missed_doses)
    }
    val summarySubtitle = when {
        hasMissed -> stringResource(R.string.track_missed_tap_action)
        else -> null
    }
    val summaryIcon = when {
        isNoMedicines -> Icons.Rounded.Info
        hasMissed -> Icons.Default.WarningAmber
        isAllTaken -> Icons.Outlined.CheckCircle
        else -> Icons.Default.Schedule
    }

    Card(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(enabled = isClickable) {
                if (hasMissed) {
                    onClick()
                } else if (isNoMedicines) {
                    onAddPrescription?.invoke()
                }
            }
            .testTag("missed_summary_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = containerColor
        ),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Icon Container
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(
                        color = iconBgColor,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = summaryIcon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(28.dp)
                )
            }

            // Text Content
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        isAllTaken -> allGoodTextColor
                        hasMissed -> MediciTheme.colors.textPrimary
                        else -> MediciTheme.colors.textPrimary
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (summarySubtitle != null) {
                    Text(
                        text = summarySubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MediciTheme.colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Slot Group Section for History List:
 * - Displays a Slot Header (e.g. "সকাল", using getDoseSlotResId(slot))
 * - Immediately below the header, displays the MedicineCard items belonging to that slot
 */
@Composable
private fun SlotGroupSection(
    slot: DoseSlot,
    doses: List<TrackDoseItem>,
    is24Hour: Boolean = false,
    canUndo: Boolean = false,
    isFutureDate: Boolean = false,
    onMarkTaken: (TrackDoseItem) -> Unit,
    onUndoTaken: (TrackDoseItem) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val slotTitle = stringResource(getDoseSlotResId(slot))

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("slot_section_${slot.name.lowercase()}"),
        verticalArrangement = Arrangement.spacedBy(MediciTheme.spacing.small)
    ) {
        // Slot Header with Title and count badge
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp)
                .testTag("slot_header_${slot.name.lowercase()}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(MediciTheme.colors.accessiblePrimaryAccent(), CircleShape)
            )
            Text(
                text = slotTitle,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MediciTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "(${toBengaliDigits(doses.size.toString())})",
                style = MaterialTheme.typography.bodySmall,
                color = MediciTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // List of Medicine cards belonging to this slot
        doses.forEachIndexed { index, doseItem ->
            com.mediciplanner.app.ui.components.StaggeredEntryItem(index = index) {
                MedicineCard(
                    doseItem = doseItem,
                    is24Hour = is24Hour,
                    canUndo = canUndo,
                    isFutureDate = isFutureDate,
                    onMarkTaken = { onMarkTaken(doseItem) },
                    onUndoTaken = { onUndoTaken(doseItem) }
                )
            }
        }
    }
}

@Composable
private fun MedicineCard(
    doseItem: TrackDoseItem,
    is24Hour: Boolean = false,
    canUndo: Boolean = false,
    isFutureDate: Boolean = false,
    onMarkTaken: () -> Unit,
    onUndoTaken: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    HistoryDoseCard(
        doseItem = doseItem,
        is24Hour = is24Hour,
        canUndo = canUndo,
        isFutureDate = isFutureDate,
        onMarkTaken = onMarkTaken,
        onUndoTaken = onUndoTaken,
        modifier = modifier
    )
}

/**
 * 4. Taken History Item Card:
 * - Taken State: Mint Green Checkmark and the time it was taken
 * - Pending State: Grey clock icon and slot/future-date gated mark-taken action
 * - Missed State: Amber alert icon and "গ্রহণ করেছি" action
 */
@Composable
private fun HistoryDoseCard(
    doseItem: TrackDoseItem,
    is24Hour: Boolean = false,
    canUndo: Boolean = false,
    isFutureDate: Boolean = false,
    onMarkTaken: () -> Unit,
    onUndoTaken: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isTaken = doseItem.status == ReminderStatus.TAKEN
    val isMissed = doseItem.status == ReminderStatus.MISSED
    val isPending = doseItem.status == ReminderStatus.PENDING

    val mintGreen = MediciTheme.colors.success
    val softAmber = MediciTheme.colors.warning
    val greyColor = MediciTheme.colors.textSecondary

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("history_dose_${doseItem.schedule.id}"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isMissed) softAmber.copy(alpha = 0.08f) else MediciTheme.colors.card
        ),
        border = if (isMissed) BorderStroke(1.dp, softAmber.copy(alpha = 0.3f)) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = if (isMissed) 0.dp else 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(MediciTheme.spacing.medium),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MediciTheme.spacing.medium)
        ) {
            // Left Status Icon
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(
                        color = when {
                            isTaken -> mintGreen.copy(alpha = 0.15f)
                            isMissed -> softAmber.copy(alpha = 0.14f)
                            else -> MediciTheme.colors.surface
                        },
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when {
                        isTaken -> Icons.Default.Check
                        isMissed -> Icons.Default.WarningAmber
                        else -> Icons.Default.Schedule
                    },
                    contentDescription = when {
                        isTaken -> stringResource(R.string.status_taken_label)
                        isMissed -> stringResource(R.string.status_missed_label)
                        else -> null
                    },
                    tint = when {
                        isTaken -> MediciTheme.colors.accessibleSemanticAccent(mintGreen)
                        isMissed -> MediciTheme.colors.accessibleSemanticAccent(softAmber)
                        else -> greyColor
                    },
                    modifier = Modifier.size(22.dp)
                )
            }

            // Middle Info
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = doseItem.medicine.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MediciTheme.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val timeStr = toBengaliDigits(formatTime(doseItem.schedule.time, is24Hour))
                    val amountStr = com.mediciplanner.app.core.util.DoseAmountHelper.formatDoseAmount(
                        doseItem.schedule.doseAmount,
                        useBengaliDigits = true
                    )
                    val doseUnit = resolveDisplayDoseUnit(doseItem.schedule.doseUnit, doseItem.medicine.type)

                    Text(
                        text = "$timeStr · $amountStr $doseUnit",
                        style = MaterialTheme.typography.bodySmall,
                        color = MediciTheme.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isPending && isFutureDate) {
                    Text(
                        text = stringResource(R.string.track_future_date_disabled),
                        style = MaterialTheme.typography.labelMedium,
                        color = MediciTheme.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("track_future_date_disabled_${doseItem.schedule.id}")
                    )
                } else if (isMissed) {
                    Text(
                        text = stringResource(R.string.status_missed_label),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MediciTheme.colors.accessibleSemanticAccent(softAmber),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else if (isPending && (!doseItem.isSlotActive || doseItem.isSlotPast)) {
                    Text(
                        text = stringResource(
                            if (doseItem.isSlotPast) R.string.slot_time_passed else R.string.slot_not_time_yet
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MediciTheme.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("track_not_time_yet_${doseItem.schedule.id}")
                    )
                }
            }

            // Right Status Badge or Action Button
            when {
                isTaken -> {
                    val formattedTime = formatBengaliTime(doseItem.takenAt, is24Hour)
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .background(
                                    color = mintGreen.copy(alpha = 0.15f),
                                    shape = CircleShape
                                )
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = if (formattedTime.isNotBlank()) {
                                    stringResource(R.string.status_taken_time, formattedTime)
                                } else {
                                    stringResource(R.string.status_taken_label)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MediciTheme.colors.accessibleSemanticAccent(mintGreen),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (canUndo && doseItem.reminderId != null) {
                            val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
                            OutlinedButton(
                                onClick = {
                                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                    onUndoTaken()
                                },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MediciTheme.colors.accessibleSemanticAccent(softAmber)
                                ),
                                border = BorderStroke(1.dp, MediciTheme.colors.accessibleSemanticAccent(softAmber)),
                                shape = RoundedCornerShape(20.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                    .testTag("track_undo_${doseItem.schedule.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Undo,
                                    contentDescription = stringResource(R.string.track_undo_button),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.track_undo_button),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                isMissed -> {
                    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
                    OutlinedButton(
                        onClick = {
                            if (!isFutureDate) {
                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                onMarkTaken()
                            }
                        },
                        enabled = !isFutureDate,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MediciTheme.colors.accessibleSemanticAccent(softAmber)
                        ),
                        border = BorderStroke(1.dp, MediciTheme.colors.accessibleSemanticAccent(softAmber)),
                        shape = RoundedCornerShape(20.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("mark_taken_missed_${doseItem.schedule.id}")
                    ) {
                        Text(
                            text = stringResource(R.string.action_take_now),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                else -> {
                    // Pending state
                    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
                    // A passed window (today) stays actionable; late take asks for confirmation first.
                    val canMarkPending = !isFutureDate && (doseItem.isSlotActive || doseItem.isSlotPast)
                    var showLateConfirm by remember { mutableStateOf(false) }
                    if (showLateConfirm) {
                        LateDoseConfirmDialog(
                            onConfirm = {
                                showLateConfirm = false
                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                onMarkTaken()
                            },
                            onDismiss = { showLateConfirm = false }
                        )
                    }
                    IconButton(
                        onClick = {
                            if (canMarkPending) {
                                if (doseItem.isSlotPast && !doseItem.isSlotActive) {
                                    showLateConfirm = true
                                } else {
                                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                    onMarkTaken()
                                }
                            }
                        },
                        enabled = canMarkPending,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("track_mark_taken_${doseItem.schedule.id}")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(
                                    color = if (canMarkPending) {
                                        MediciTheme.colors.primaryContainer
                                    } else {
                                        MediciTheme.colors.textSecondary.copy(alpha = 0.14f)
                                    },
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = stringResource(R.string.action_mark_taken),
                                tint = if (canMarkPending) {
                                    MediciTheme.colors.accessiblePrimaryAccent()
                                } else {
                                    MediciTheme.colors.textSecondary.copy(alpha = 0.55f)
                                },
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 3. Modal Bottom Sheet (Missed Details):
 * - Grouped by slot
 * - Subheader per slot
 * - "গ্রহণ করেছি" (Take Now) button per medicine row
 * - "সবগুলো গ্রহণ সম্পন্ন" (Take All) button at bottom
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MissedDosesBottomSheet(
    missedGrouped: Map<String, List<TrackDoseItem>>,
    is24Hour: Boolean = false,
    isFutureDate: Boolean = false,
    isPastDate: Boolean = false,
    onDismiss: () -> Unit,
    onMarkTaken: (TrackDoseItem) -> Unit,
    onMarkAllTaken: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val missedScrollState = rememberScrollState()
    val missedListKey = remember(missedGrouped) {
        missedGrouped.map { (slot, items) -> slot to items.size }
    }
    LaunchedEffect(missedListKey) {
        missedScrollState.scrollTo(0)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MediciTheme.colors.card,
        scrimColor = modalBackdropScrimColor(
            isDark = MediciTheme.colors.isDark,
            useRealBlur = MediciTheme.capabilities.useRealBlur
        ),
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = MediciTheme.colors.textSecondary.copy(alpha = if (MediciTheme.colors.isDark) 0.48f else 0.32f)
            )
        }
    ) {
        ApplyModalWindowBlurBehind(dimAmount = 0f)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = MediciTheme.spacing.large)
                .padding(bottom = MediciTheme.spacing.large)
                .testTag("missed_doses_bottom_sheet"),
            verticalArrangement = Arrangement.spacedBy(MediciTheme.spacing.medium)
        ) {
            // Header
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.missed_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MediciTheme.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.missed_sheet_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MediciTheme.colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (missedGrouped.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = MediciTheme.spacing.large),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(
                            when {
                                isFutureDate -> R.string.track_upcoming_date_banner
                                isPastDate -> R.string.track_past_no_missed_doses
                                else -> R.string.track_no_missed_doses
                            }
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MediciTheme.colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScrollbar(missedScrollState)
                        .verticalScroll(missedScrollState)
                        .padding(end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(MediciTheme.spacing.medium)
                ) {
                    missedGrouped.forEach { (slotName, missedDoses) ->
                        val slotEnum = getSlotEnum(slotName)
                        val slotTitle = stringResource(getDoseSlotResId(slotEnum))

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Sub-header for slot
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        color = MediciTheme.colors.primaryContainer.copy(alpha = 0.5f),
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = slotTitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MediciTheme.colors.accessiblePrimaryAccent(),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "· ${stringResource(R.string.prescription_medicines_count, toBengaliDigits(missedDoses.size.toString()))}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MediciTheme.colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // Medicine Rows
                            missedDoses.forEach { item ->
                                MissedItemRow(
                                    item = item,
                                    is24Hour = is24Hour,
                                    enabled = !isFutureDate,
                                    onTakeNow = { onMarkTaken(item) }
                                )
                            }
                        }
                    }

                    // Bottom "সবগুলো গ্রহণ সম্পন্ন" (Take All) button
                    com.mediciplanner.app.ui.components.BouncingButton(
                        onClick = onMarkAllTaken,
                        enabled = !isFutureDate,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MediciTheme.colors.successFill,
                            contentColor = MediciTheme.colors.onSuccessFill
                        ),
                        shape = RoundedCornerShape(20.dp),
                        hapticType = androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("take_all_missed_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = stringResource(R.string.action_take_all_missed),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_take_all_missed),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Medicine row inside Modal Bottom Sheet with "গ্রহণ করেছি" button
 */
@Composable
private fun MissedItemRow(
    item: TrackDoseItem,
    is24Hour: Boolean = false,
    enabled: Boolean = true,
    onTakeNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val amberColor = MediciTheme.colors.warning

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("missed_sheet_item_${item.schedule.id}"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = amberColor.copy(alpha = 0.08f)
        ),
        border = BorderStroke(1.dp, amberColor.copy(alpha = 0.3f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(MediciTheme.spacing.medium),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MediciTheme.spacing.medium)
        ) {
            // Icon
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(
                        color = amberColor.copy(alpha = 0.14f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = stringResource(R.string.status_missed_label),
                    tint = MediciTheme.colors.accessibleSemanticAccent(amberColor),
                    modifier = Modifier.size(22.dp)
                )
            }

            // Info
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = item.medicine.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MediciTheme.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val timeStr = toBengaliDigits(formatTime(item.schedule.time, is24Hour))
                val amountStr = com.mediciplanner.app.core.util.DoseAmountHelper.formatDoseAmount(
                    item.schedule.doseAmount,
                    useBengaliDigits = true
                )
                val doseUnit = resolveDisplayDoseUnit(item.schedule.doseUnit, item.medicine.type)
                Text(
                    text = "$timeStr · $amountStr $doseUnit",
                    style = MaterialTheme.typography.bodySmall,
                    color = MediciTheme.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // "গ্রহণ করেছি" (Take Now) Outlined Button
            val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
            OutlinedButton(
                onClick = {
                    if (enabled) {
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        onTakeNow()
                    }
                },
                enabled = enabled,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MediciTheme.colors.accessibleSemanticAccent(amberColor)
                ),
                border = BorderStroke(1.dp, MediciTheme.colors.accessibleSemanticAccent(amberColor)),
                shape = RoundedCornerShape(20.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("take_now_btn_${item.schedule.id}")
            ) {
                Text(
                    text = stringResource(R.string.action_take_now),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
