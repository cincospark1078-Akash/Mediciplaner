package com.mediciplanner.app.ui.screens.prescription.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mediciplanner.app.R
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.core.theme.accessiblePrimaryAccent
import com.mediciplanner.app.core.theme.accessiblePrimaryAccentOnContainer
import com.mediciplanner.app.core.theme.accessibleSemanticAccent
import com.mediciplanner.app.ui.components.ApplyModalWindowBlurBehind
import com.mediciplanner.app.core.util.DoseAmountHelper
import com.mediciplanner.app.core.util.OngoingStockCalculator
import com.mediciplanner.app.ui.components.BouncingButton
import com.mediciplanner.app.ui.components.BouncingOutlinedButton
import com.mediciplanner.app.ui.screens.home.toBengaliDigits
import com.mediciplanner.app.ui.screens.prescription.DraftMedicine
import com.mediciplanner.app.ui.screens.prescription.DraftPrescription
import com.mediciplanner.app.ui.screens.prescription.computeTotalMedicineQuantity
import com.mediciplanner.app.ui.screens.prescription.computeTotalMedicineSummary
import com.mediciplanner.app.ui.screens.prescription.getAsNeededInfoResId
import com.mediciplanner.app.ui.screens.prescription.getStockLabelResId
import com.mediciplanner.app.ui.screens.prescription.getStockPlaceholderResId
import com.mediciplanner.app.ui.screens.prescription.getStockUnitSuffixResId
import com.mediciplanner.app.ui.screens.prescription.isPieceStockType
import com.mediciplanner.app.ui.screens.prescription.matchesStockUnit
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.ceil

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Card4DurationNotes(
    draftMedicine: DraftMedicine,
    draftPrescription: DraftPrescription,
    onDurationChanged: (String) -> Unit,
    onIncrementDuration: () -> Unit,
    onDecrementDuration: () -> Unit,
    onIntervalChanged: (Int) -> Unit,
    onNoteChanged: (String) -> Unit,
    onStockCountChanged: (Int) -> Unit = {},
    onIncrementStock: () -> Unit = {},
    onDecrementStock: () -> Unit = {},
    selectedMedicineIndex: Int? = null,
    onSelectMedicine: (Int) -> Unit = {},
    totalMedicineSummary: String? = null,
    showError: Boolean = false,
    durationError: String? = null,
    intervalError: String? = null,
    modifier: Modifier = Modifier
) {
    var showCustomIntervalDialog by remember { mutableStateOf(false) }
    var customIntervalInput by remember { mutableStateOf("") }
    // Distinguishes visual selection between "প্রতিদিন" (0, default) and "প্রতি ১ দিন পর" (1) while both map to intervalDays = 1
    var selectedDailyVariant by remember(selectedMedicineIndex) { mutableStateOf(0) }

    Card(
        modifier = modifier
            .fillMaxSize()
            .testTag("carousel_card_4"),
        colors = CardDefaults.cardColors(
            containerColor = MediciTheme.colors.card
        ),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = MediciTheme.spacing.medium,
                    top = MediciTheme.spacing.medium,
                    end = MediciTheme.spacing.medium,
                    bottom = 16.dp
                ),
            verticalArrangement = Arrangement.spacedBy(MediciTheme.spacing.small)
        ) {
            // Header
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(MediciTheme.spacing.extraSmall)
            ) {
                Text(
                    text = stringResource(R.string.card4_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MediciTheme.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.card4_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MediciTheme.colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Medicine Switcher across added medicines (pinned at top)
            MedicineSwitcher(
                addedMedicines = draftPrescription.medicines,
                selectedMedicineIndex = selectedMedicineIndex,
                currentDraftMedicine = draftMedicine,
                onSelectMedicine = onSelectMedicine
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(MediciTheme.spacing.medium)
            ) {

            // Already added medicines counter badge if > 0
            if (draftPrescription.medicines.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            color = MediciTheme.colors.primaryContainer,
                            shape = RoundedCornerShape(20.dp)
                        )
                        .padding(
                            horizontal = MediciTheme.spacing.medium,
                            vertical = MediciTheme.spacing.small
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MediciTheme.spacing.small)
                ) {
                    Icon(
                        imageVector = Icons.Default.Medication,
                        contentDescription = null,
                        tint = MediciTheme.colors.accessiblePrimaryAccentOnContainer()
                    )
                    Text(
                        text = stringResource(
                            R.string.medicines_added_count,
                            draftPrescription.medicines.size
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = MediciTheme.colors.accessiblePrimaryAccentOnContainer(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (draftMedicine.isAsNeeded) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            color = MediciTheme.colors.primaryContainer.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(20.dp)
                        )
                        .border(
                            width = 1.dp,
                            color = MediciTheme.colors.accessiblePrimaryAccent().copy(alpha = 0.35f),
                            shape = RoundedCornerShape(20.dp)
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .semantics(mergeDescendants = true) {}
                        .testTag("card4_as_needed_info")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MediciTheme.colors.accessiblePrimaryAccentOnContainer(),
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(getAsNeededInfoResId(draftMedicine.type)),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MediciTheme.colors.textPrimary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
            // === INTERVAL / FREQUENCY SECTION ===
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("interval_section"),
                verticalArrangement = Arrangement.spacedBy(MediciTheme.spacing.small)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Repeat,
                        contentDescription = null,
                        tint = MediciTheme.colors.accessiblePrimaryAccent(),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.field_interval_label),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MediciTheme.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val currentInterval = maxOf(1, draftMedicine.intervalDays)
                val standardIntervals = listOf(1, 2)
                val isCustomActive = currentInterval !in standardIntervals

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 1: প্রতিদিন (Every day - intervalDays = 1, default selected)
                    FilterChip(
                        selected = currentInterval == 1,
                        onClick = { onIntervalChanged(1) },
                        label = {
                            Text(
                                text = stringResource(R.string.interval_everyday),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MediciTheme.colors.actionButtonFill,
                            selectedLabelColor = MediciTheme.colors.onActionButtonFill,
                            containerColor = MediciTheme.colors.card,
                            labelColor = MediciTheme.colors.textPrimary
                        ),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.testTag("interval_chip_1")
                    )

                    // 2: ২ দিন পরপর (every 2 days - intervalDays = 2)
                    FilterChip(
                        selected = currentInterval == 2,
                        onClick = { onIntervalChanged(2) },
                        label = {
                            Text(
                                text = stringResource(R.string.interval_alternate),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MediciTheme.colors.actionButtonFill,
                            selectedLabelColor = MediciTheme.colors.onActionButtonFill,
                            containerColor = MediciTheme.colors.card,
                            labelColor = MediciTheme.colors.textPrimary
                        ),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.testTag("interval_chip_2")
                    )

                    // 3: অন্যান্য বিরতি (Custom Interval Chip)
                    val customLabel = if (isCustomActive) {
                        stringResource(R.string.interval_custom_every_n_days, toBengaliDigits(currentInterval.toString()))
                    } else {
                        stringResource(R.string.interval_custom)
                    }

                    FilterChip(
                        selected = isCustomActive,
                        onClick = {
                            customIntervalInput = if (isCustomActive) currentInterval.toString() else ""
                            showCustomIntervalDialog = true
                        },
                        label = {
                            Text(
                                text = customLabel,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MediciTheme.colors.actionButtonFill,
                            selectedLabelColor = MediciTheme.colors.onActionButtonFill,
                            containerColor = MediciTheme.colors.card,
                            labelColor = MediciTheme.colors.textPrimary
                        ),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.testTag("interval_chip_custom")
                    )
                }

                Text(
                    text = stringResource(R.string.interval_helper_text),
                    style = MaterialTheme.typography.labelSmall,
                    color = MediciTheme.colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .testTag("interval_helper_text")
                )

                // Interval > Duration Warning validation
                val parsedDurationForInterval = draftMedicine.durationDays.toIntOrNull()
                val isIntervalExceeded = !draftMedicine.isOngoing &&
                    parsedDurationForInterval != null &&
                    currentInterval > parsedDurationForInterval
                if (isIntervalExceeded || intervalError != null) {
                    Text(
                        text = intervalError ?: stringResource(R.string.error_interval_greater_than_duration),
                        style = MaterialTheme.typography.labelMedium,
                        color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(start = MediciTheme.spacing.small)
                            .testTag("error_interval_warning")
                    )
                }
            }

            if (draftMedicine.isOngoing) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            color = MediciTheme.colors.primaryContainer.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(20.dp)
                        )
                        .border(
                            width = 1.dp,
                            color = MediciTheme.colors.accessiblePrimaryAccent().copy(alpha = 0.35f),
                            shape = RoundedCornerShape(20.dp)
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .semantics(mergeDescendants = true) {}
                        .testTag("card4_ongoing_info")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MediciTheme.colors.accessiblePrimaryAccentOnContainer(),
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.ongoing_info),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MediciTheme.colors.textPrimary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
            // Duration in Days (with +/- buttons)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(MediciTheme.spacing.small)
            ) {
                Text(
                    text = stringResource(R.string.field_duration_days),
                    style = MaterialTheme.typography.labelLarge,
                    color = MediciTheme.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val parsedDuration = draftMedicine.durationDays.toIntOrNull()
                val isDurationInvalid = draftMedicine.durationDays.isBlank() || parsedDuration == null || parsedDuration < 1

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MediciTheme.spacing.small)
                ) {
                    FilledIconButton(
                        onClick = onDecrementDuration,
                        shape = RoundedCornerShape(20.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MediciTheme.colors.primaryContainer,
                            contentColor = MediciTheme.colors.accessiblePrimaryAccentOnContainer()
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("duration_decrement_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Remove,
                            contentDescription = stringResource(R.string.duration_decrement)
                        )
                    }

                    OutlinedTextField(
                        value = draftMedicine.durationDays,
                        onValueChange = { input ->
                            val digitsOnly = input.filter { it.isDigit() }
                            onDurationChanged(digitsOnly)
                        },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.field_duration_placeholder),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.DateRange,
                                contentDescription = stringResource(R.string.field_duration_days),
                                tint = if (showError && isDurationInvalid) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MediciTheme.colors.accessiblePrimaryAccent()
                                }
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        isError = showError && isDurationInvalid,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("duration_days_input"),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MediciTheme.colors.accessiblePrimaryAccent(),
                            unfocusedBorderColor = if (showError && isDurationInvalid) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MediciTheme.colors.outlineVariant
                            },
                            errorBorderColor = MaterialTheme.colorScheme.error,
                            errorLabelColor = MaterialTheme.colorScheme.error,
                            focusedTextColor = MediciTheme.colors.textPrimary,
                            unfocusedTextColor = MediciTheme.colors.textPrimary,
                            focusedLabelColor = MediciTheme.colors.accessiblePrimaryAccent(),
                            unfocusedLabelColor = MediciTheme.colors.textSecondary
                        )
                    )

                    FilledIconButton(
                        onClick = onIncrementDuration,
                        shape = RoundedCornerShape(20.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MediciTheme.colors.primaryContainer,
                            contentColor = MediciTheme.colors.accessiblePrimaryAccentOnContainer()
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("duration_increment_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.duration_increment)
                        )
                    }
                }

                if (showError && isDurationInvalid) {
                    Text(
                        text = durationError ?: stringResource(R.string.error_duration_required),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(start = MediciTheme.spacing.small)
                            .testTag("error_duration_required")
                    )
                }
            }
            }

            // Stock Quantity (with +/- buttons)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("stock_quantity_section"),
                verticalArrangement = Arrangement.spacedBy(MediciTheme.spacing.small)
            ) {
                Text(
                    text = stringResource(getStockLabelResId(draftMedicine.type)),
                    style = MaterialTheme.typography.labelLarge,
                    color = MediciTheme.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MediciTheme.spacing.small)
                ) {
                    FilledIconButton(
                        onClick = onDecrementStock,
                        shape = RoundedCornerShape(20.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MediciTheme.colors.primaryContainer,
                            contentColor = MediciTheme.colors.accessiblePrimaryAccentOnContainer()
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("stock_decrement_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Remove,
                            contentDescription = stringResource(R.string.stock_decrement)
                        )
                    }

                    OutlinedTextField(
                        value = if (draftMedicine.stockCount > 0) draftMedicine.stockCount.toString() else "",
                        onValueChange = { input ->
                            val digitsOnly = input.filter { it.isDigit() }
                            val parsed = digitsOnly.toIntOrNull() ?: 0
                            onStockCountChanged(parsed)
                        },
                        placeholder = {
                            Text(
                                text = stringResource(getStockPlaceholderResId(draftMedicine.type)),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Inventory2,
                                contentDescription = stringResource(R.string.field_stock_quantity),
                                tint = MediciTheme.colors.accessiblePrimaryAccent()
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stock_count_input"),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MediciTheme.colors.accessiblePrimaryAccent(),
                            unfocusedBorderColor = MediciTheme.colors.outlineVariant,
                            focusedTextColor = MediciTheme.colors.textPrimary,
                            unfocusedTextColor = MediciTheme.colors.textPrimary,
                            focusedLabelColor = MediciTheme.colors.accessiblePrimaryAccent(),
                            unfocusedLabelColor = MediciTheme.colors.textSecondary
                        )
                    )

                    FilledIconButton(
                        onClick = onIncrementStock,
                        shape = RoundedCornerShape(20.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MediciTheme.colors.primaryContainer,
                            contentColor = MediciTheme.colors.accessiblePrimaryAccentOnContainer()
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("stock_increment_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.stock_increment)
                        )
                    }
                }
                val hasSingleDoseStockMismatch = !draftMedicine.isAsNeeded &&
                    draftMedicine.stockCount > 0 &&
                    draftMedicine.schedules.any { sched ->
                        val doseAmt = DoseAmountHelper.parseDoseAmount(sched.doseAmount)
                        val isPieceLikeUnit = sched.doseUnit.trim().let { unit ->
                            unit.isBlank() ||
                                unit.equals("pcs", ignoreCase = true) ||
                                unit == "টি" ||
                                unit.equals("tablet", ignoreCase = true) ||
                                unit.equals("tablets", ignoreCase = true) ||
                                unit.equals("capsule", ignoreCase = true) ||
                                unit.equals("capsules", ignoreCase = true)
                        }
                        isPieceLikeUnit && doseAmt != null && draftMedicine.stockCount.toDouble() < doseAmt
                    }

                if (hasSingleDoseStockMismatch) {
                    Text(
                        text = stringResource(R.string.warning_stock_less_than_single_dose),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .testTag("card4_stock_dose_mismatch_warning")
                    )
                }
            }

            if (draftMedicine.isOngoing) {
                val parsedDosesWithUnits = draftMedicine.schedules.mapNotNull { sched ->
                    DoseAmountHelper.parseDoseAmount(sched.doseAmount)?.let { amount ->
                        amount to sched.doseUnit
                    }
                }
                val ongoingPlan = remember(
                    draftMedicine.stockCount,
                    draftMedicine.intervalDays,
                    parsedDosesWithUnits
                ) {
                    OngoingStockCalculator.calculateForDoses(
                        stockCount = draftMedicine.stockCount,
                        doses = parsedDosesWithUnits,
                        intervalDays = draftMedicine.intervalDays
                    ).takeIf { it.isSchedulable }
                }
                if (ongoingPlan != null) {
                    val showEstimate = draftMedicine.stockCount > 0 && ongoingPlan.estimatedDays > 0
                    val isSubDayPositive = draftMedicine.stockCount > 0 && ongoingPlan.isBelowOneDayStock
                    val isWarningState = !showEstimate || ongoingPlan.isLowStock || isSubDayPositive
                    val accentColor = if (isWarningState) {
                        MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)
                    } else {
                        MediciTheme.colors.accessiblePrimaryAccentOnContainer()
                    }
                    val containerColor = if (isWarningState) {
                        MediciTheme.colors.warning.copy(alpha = 0.10f)
                    } else {
                        MediciTheme.colors.primaryContainer.copy(alpha = 0.55f)
                    }
                    val borderColor = if (isWarningState) {
                        MediciTheme.colors.warning.copy(alpha = 0.35f)
                    } else {
                        MediciTheme.colors.accessiblePrimaryAccent().copy(alpha = 0.35f)
                    }
                    val guidanceText = when {
                        showEstimate -> stringResource(
                            R.string.ongoing_stock_estimate_days,
                            toBengaliDigits(ongoingPlan.estimatedDays.toString())
                        )
                        isSubDayPositive -> stringResource(R.string.ongoing_stock_below_one_day_refill)
                        else -> stringResource(R.string.ongoing_stock_fallback_notice)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                color = containerColor,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .border(
                                width = 1.dp,
                                color = borderColor,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = guidanceText,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = if (!showEstimate) MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning) else MediciTheme.colors.textPrimary,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("card4_ongoing_stock_guidance")
                                )
                            }
                            if (showEstimate && ongoingPlan.isLowStock) {
                                val approxDays = ceil(ongoingPlan.daysRemaining).toInt().coerceAtLeast(1)
                                Text(
                                    text = stringResource(
                                        R.string.stock_low_days_badge,
                                        toBengaliDigits(approxDays.toString())
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .padding(start = 26.dp)
                                        .testTag("card4_ongoing_low_stock")
                                )
                            }
                        }
                    }
                }
            } else {
                // Total Medicine Calculation Summary (displayed only when Duration > 0)
                val durationInt = draftMedicine.durationDays.toIntOrNull() ?: 0
                val totalQuantityPair = computeTotalMedicineQuantity(
                    duration = durationInt,
                    interval = draftMedicine.intervalDays,
                    schedules = draftMedicine.schedules
                )
                val calculatedSummary = totalMedicineSummary ?: computeTotalMedicineSummary(
                    duration = durationInt,
                    interval = draftMedicine.intervalDays,
                    schedules = draftMedicine.schedules,
                    context = LocalContext.current
                )
                if (durationInt > 0 && calculatedSummary.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                color = MediciTheme.colors.primaryContainer,
                                shape = RoundedCornerShape(20.dp)
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("total_medicine_summary_box")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Medication,
                                contentDescription = null,
                                tint = MediciTheme.colors.accessiblePrimaryAccentOnContainer(),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = calculatedSummary,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MediciTheme.colors.accessiblePrimaryAccentOnContainer(),
                                modifier = Modifier.testTag("total_medicine_summary_text")
                            )
                        }
                    }

                    if (draftMedicine.stockCount > 0 && totalQuantityPair != null) {
                        val (totalQuantity, primaryUnit) = totalQuantityPair
                        if (matchesStockUnit(draftMedicine.type, primaryUnit)) {
                            val shortfallBd = BigDecimal.valueOf(totalQuantity)
                                .subtract(BigDecimal.valueOf(draftMedicine.stockCount.toLong()))
                            if (shortfallBd > BigDecimal.ZERO) {
                                val normalizedShortfall = shortfallBd
                                    .setScale(2, RoundingMode.HALF_UP)
                                    .stripTrailingZeros()
                                if (normalizedShortfall > BigDecimal.ZERO) {
                                    val formattedShortfall = if (normalizedShortfall.scale() <= 0) {
                                        normalizedShortfall.toLong().toString()
                                    } else {
                                        normalizedShortfall.toPlainString()
                                    }
                                    val bengaliShortfall = toBengaliDigits(formattedShortfall)
                                    Text(
                                        text = if (isPieceStockType(draftMedicine.type)) {
                                            stringResource(R.string.stock_shortfall, bengaliShortfall)
                                        } else {
                                            stringResource(
                                                R.string.stock_shortfall_with_unit,
                                                bengaliShortfall,
                                                stringResource(getStockUnitSuffixResId(draftMedicine.type))
                                            )
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .padding(start = 4.dp)
                                            .testTag("card4_stock_shortfall")
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }

            // অতিরিক্ত তথ্য (ঐচ্ছিক): নোট (প্রাথমিকভাবে সংকুচিত)
            var isAdditionalInfoExpanded by rememberSaveable(selectedMedicineIndex) {
                mutableStateOf(false)
            }
            val hasNote = draftMedicine.note.isNotBlank()
            val additionalInfoSummary = stringResource(
                if (hasNote) R.string.additional_info_summary_note_only
                else R.string.additional_info_summary_note_empty
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        color = MediciTheme.colors.surface,
                        shape = RoundedCornerShape(16.dp)
                    )
                    .border(
                        width = 1.dp,
                        color = if (isAdditionalInfoExpanded || hasNote) {
                            MediciTheme.colors.accessiblePrimaryAccent().copy(alpha = 0.45f)
                        } else {
                            MediciTheme.colors.outlineVariant
                        },
                        shape = RoundedCornerShape(16.dp)
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { isAdditionalInfoExpanded = !isAdditionalInfoExpanded }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("card4_additional_info_header"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.EditNote,
                        contentDescription = null,
                        tint = MediciTheme.colors.accessiblePrimaryAccent(),
                        modifier = Modifier.size(20.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.section_header_additional_info),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MediciTheme.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = additionalInfoSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (hasNote) MediciTheme.colors.accessiblePrimaryAccent() else MediciTheme.colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("card4_additional_info_summary")
                        )
                    }
                    Icon(
                        imageVector = if (isAdditionalInfoExpanded) {
                            Icons.Default.ExpandLess
                        } else {
                            Icons.Default.ExpandMore
                        },
                        contentDescription = stringResource(
                            if (isAdditionalInfoExpanded) {
                                R.string.additional_info_collapse_desc
                            } else {
                                R.string.additional_info_expand_desc
                            }
                        ),
                        tint = MediciTheme.colors.accessiblePrimaryAccent(),
                        modifier = Modifier
                            .size(22.dp)
                            .testTag("card4_additional_info_toggle")
                    )
                }

                AnimatedVisibility(
                    visible = isAdditionalInfoExpanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                            .testTag("card4_additional_info_content"),
                        verticalArrangement = Arrangement.spacedBy(MediciTheme.spacing.small)
                    ) {
                        HorizontalDivider(color = MediciTheme.colors.outlineVariant)

                        Text(
                            text = stringResource(R.string.field_notes),
                            style = MaterialTheme.typography.labelLarge,
                            color = MediciTheme.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        OutlinedTextField(
                            value = draftMedicine.note,
                            onValueChange = onNoteChanged,
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.field_notes_placeholder),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.EditNote,
                                    contentDescription = stringResource(R.string.field_notes),
                                    tint = MediciTheme.colors.accessiblePrimaryAccent()
                                )
                            },
                            minLines = 3,
                            maxLines = 5,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("notes_input"),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MediciTheme.colors.accessiblePrimaryAccent(),
                                unfocusedBorderColor = MediciTheme.colors.outlineVariant,
                                focusedTextColor = MediciTheme.colors.textPrimary,
                                unfocusedTextColor = MediciTheme.colors.textPrimary
                            )
                        )
                    }
                }
            }
            }
        }
    }

    // Custom Interval Input Dialog
    if (showCustomIntervalDialog) {
        var localInput by remember { mutableStateOf(customIntervalInput) }
        var inputError by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showCustomIntervalDialog = false },
            title = {
                ApplyModalWindowBlurBehind()
                Text(
                    text = stringResource(R.string.interval_custom_dialog_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MediciTheme.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = localInput,
                        onValueChange = {
                            val digits = DoseAmountHelper.normalizeDigits(it).filter { ch -> ch in '0'..'9' }
                            localInput = digits
                            inputError = false
                        },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.interval_custom_placeholder),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        isError = inputError,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_interval_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MediciTheme.colors.accessiblePrimaryAccent(),
                            unfocusedBorderColor = if (inputError) MaterialTheme.colorScheme.error else MediciTheme.colors.outlineVariant,
                            errorBorderColor = MaterialTheme.colorScheme.error
                        )
                    )
                }
            },
            confirmButton = {
                BouncingButton(
                    onClick = {
                        val parsed = localInput.toIntOrNull()
                        if (parsed != null && parsed >= 1) {
                            onIntervalChanged(parsed)
                            showCustomIntervalDialog = false
                        } else {
                            inputError = true
                        }
                    },
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MediciTheme.colors.actionButtonFill,
                        contentColor = MediciTheme.colors.onActionButtonFill
                    ),
                    modifier = Modifier.testTag("custom_interval_confirm_btn")
                ) {
                    Text(
                        text = stringResource(R.string.interval_custom_confirm),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            dismissButton = {
                BouncingOutlinedButton(
                    onClick = { showCustomIntervalDialog = false },
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MediciTheme.colors.textSecondary
                    ),
                    modifier = Modifier.testTag("custom_interval_cancel_btn")
                ) {
                    Text(
                        text = stringResource(R.string.interval_custom_cancel),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            shape = RoundedCornerShape(20.dp),
            containerColor = MediciTheme.colors.surface
        )
    }
}
