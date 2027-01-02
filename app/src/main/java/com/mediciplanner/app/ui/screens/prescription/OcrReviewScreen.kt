package com.mediciplanner.app.ui.screens.prescription

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.mediciplanner.app.R
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.core.theme.accessiblePrimaryAccent
import com.mediciplanner.app.core.theme.accessibleSemanticAccent
import com.mediciplanner.app.core.util.DoseAmountHelper
import com.mediciplanner.app.core.util.OcrParser
import com.mediciplanner.app.core.util.ParsedMedicine
import com.mediciplanner.app.core.util.formatTime
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.LaunchedEffect
import com.mediciplanner.app.ui.components.AccessibleTimeInputDialog
import com.mediciplanner.app.ui.components.verticalScrollbar
import com.mediciplanner.app.ui.components.FullScreenImageDialog
import com.mediciplanner.app.ui.screens.home.toBengaliDigits
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OcrReviewScreen(
    imageUri: Uri?,
    medicines: List<ParsedMedicine>,
    onUpdateMedicine: (index: Int, name: String, dose: String?, foodRule: FoodRule?) -> Unit,
    onUpdateAsNeeded: (index: Int, isAsNeeded: Boolean) -> Unit = { _, _ -> },
    onUpdateCustomTime: (index: Int, customTime: String) -> Unit = { _, _ -> },
    onDeleteMedicine: (index: Int) -> Unit,
    onAddNewMedicine: () -> Unit,
    onAddAll: () -> Unit,
    onCancel: () -> Unit,
    errorResId: Int? = null,
    is24Hour: Boolean = false,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onCancel)

    val focusManager = LocalFocusManager.current
    var showFullScreenImage by remember { mutableStateOf(false) }
    var activeCustomTimeOriginalIndex by remember { mutableStateOf<Int?>(null) }
    var localErrorResId by remember(medicines) { mutableStateOf<Int?>(null) }
    val activeErrorResId = errorResId ?: localErrorResId

    val visibleMedicines = remember(medicines) {
        medicines.mapIndexedNotNull { originalIndex, item ->
            val isManualEntry = item.rawText.isBlank()
            if (isManualEntry || OcrParser.isValidParsedMedicine(item)) {
                originalIndex to item
            } else {
                null
            }
        }
    }

    if (showFullScreenImage && imageUri != null) {
        FullScreenImageDialog(
            imageModel = imageUri,
            onDismiss = { showFullScreenImage = false },
            title = stringResource(R.string.ocr_review_original_image)
        )
    }

    val editingCustomTimeIndex = activeCustomTimeOriginalIndex
    val editingCustomTimeMed = editingCustomTimeIndex?.let { medicines.getOrNull(it) }
    if (editingCustomTimeIndex != null && editingCustomTimeMed != null) {
        val parts = editingCustomTimeMed.customTime.split(":")
        val initialHour = parts.getOrNull(0)?.toIntOrNull() ?: 16
        val initialMinute = parts.getOrNull(1)?.toIntOrNull() ?: 0
        AccessibleTimeInputDialog(
            initialHour = initialHour,
            initialMinute = initialMinute,
            is24Hour = is24Hour,
            onConfirm = { h, m ->
                val formatted = String.format(Locale.US, "%02d:%02d", h, m)
                onUpdateCustomTime(editingCustomTimeIndex, formatted)
                localErrorResId = null
                activeCustomTimeOriginalIndex = null
            },
            onDismiss = { activeCustomTimeOriginalIndex = null }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MediciTheme.colors.surface)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .pointerInput(Unit) {
                detectTapGestures(onTap = { focusManager.clearFocus() })
            }
            .testTag("ocr_review_screen")
    ) {
        // Header Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onCancel,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("ocr_review_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.ocr_review_cancel),
                    tint = MediciTheme.colors.textPrimary
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.ocr_review_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MediciTheme.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.ocr_review_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MediciTheme.colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MediciTheme.colors.primaryContainer
            ) {
                Text(
                    text = stringResource(
                        R.string.ocr_review_medicine_count,
                        toBengaliDigits(visibleMedicines.size.toString())
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MediciTheme.colors.accessiblePrimaryAccent(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("ocr_review_count_badge")
                )
            }
        }

        // Scrollable Content: Original Image Thumbnail + Editable Medicine Cards + Add New Medicine Button
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("ocr_review_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (imageUri != null) {
                item(key = "ocr_original_image_thumbnail") {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showFullScreenImage = true }
                            .testTag("ocr_review_image_thumbnail"),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MediciTheme.colors.card
                        ),
                        border = BorderStroke(1.dp, MediciTheme.colors.outlineVariant),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .border(1.dp, MediciTheme.colors.outline, RoundedCornerShape(16.dp))
                            ) {
                                AsyncImage(
                                    model = imageUri,
                                    contentDescription = stringResource(R.string.ocr_review_original_image),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.ocr_review_original_image),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MediciTheme.colors.textPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.prescription_images_header),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MediciTheme.colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(MediciTheme.colors.primaryContainer, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ZoomIn,
                                    contentDescription = stringResource(R.string.ocr_review_original_image),
                                    tint = MediciTheme.colors.accessiblePrimaryAccent(),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (visibleMedicines.isEmpty()) {
                item(key = "ocr_review_empty_state") {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ocr_review_empty_card"),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MediciTheme.colors.card
                        ),
                        border = BorderStroke(1.dp, MediciTheme.colors.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(MediciTheme.colors.primaryContainer, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Medication,
                                    contentDescription = stringResource(R.string.ocr_review_empty_title),
                                    tint = MediciTheme.colors.accessiblePrimaryAccent(),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Text(
                                text = stringResource(R.string.ocr_review_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MediciTheme.colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.ocr_review_empty_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MediciTheme.colors.textSecondary,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            } else {
                item(key = "ocr_review_compare_note") {
                    Text(
                        text = stringResource(R.string.ocr_review_compare_note),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                        modifier = Modifier.testTag("ocr_review_compare_note")
                    )
                }
                itemsIndexed(visibleMedicines) { displayIndex, (originalIndex, item) ->
                    OcrReviewMedicineCard(
                        index = displayIndex,
                        medicine = item,
                        is24Hour = is24Hour,
                        onNameChanged = { newName ->
                            onUpdateMedicine(originalIndex, newName, item.dose, item.foodRule)
                        },
                        onDoseChanged = { newDose ->
                            onUpdateMedicine(originalIndex, item.name, newDose, item.foodRule)
                        },
                        onFoodRuleChanged = { newRule ->
                            onUpdateMedicine(originalIndex, item.name, item.dose, newRule)
                        },
                        onAsNeededChanged = { isAsNeeded ->
                            onUpdateAsNeeded(originalIndex, isAsNeeded)
                        },
                        onCustomTimeClick = {
                            activeCustomTimeOriginalIndex = originalIndex
                        },
                        onDelete = {
                            onDeleteMedicine(originalIndex)
                        }
                    )
                }
            }

            item(key = "ocr_review_add_new_medicine_btn") {
                OutlinedButton(
                    onClick = onAddNewMedicine,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .padding(top = 4.dp, bottom = 8.dp)
                        .testTag("ocr_review_add_new_button"),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MediciTheme.colors.accessiblePrimaryAccent()),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MediciTheme.colors.accessiblePrimaryAccent()
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.ocr_review_add_new_medicine),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.ocr_review_add_new_medicine),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Validation Error Banner (always visible above bottom actions)
        if (activeErrorResId != null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .semantics(mergeDescendants = true) {}
                    .testTag("ocr_review_validation_error"),
                shape = RoundedCornerShape(20.dp),
                color = MediciTheme.colors.warning.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = stringResource(activeErrorResId),
                        tint = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(activeErrorResId),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Bottom Actions: Cancel & Add All
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MediciTheme.colors.surface,
            shadowElevation = 4.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("ocr_review_cancel_button"),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MediciTheme.colors.outline),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MediciTheme.colors.textSecondary
                    )
                ) {
                    Text(
                        text = stringResource(R.string.ocr_review_cancel),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = {
                        val validNamed = visibleMedicines
                            .map { it.second }
                            .filter { it.name.trim().isNotBlank() }
                        when {
                            validNamed.isEmpty() -> {
                                localErrorResId = R.string.ocr_review_empty_error
                            }
                            validNamed.any { OcrParser.isMissingRequiredCustomTime(it) } -> {
                                localErrorResId = R.string.error_time_required
                            }
                            validNamed.any { !it.isAsNeeded && it.foodRule == null } -> {
                                localErrorResId = R.string.ocr_review_food_rule_missing_error
                            }
                            else -> {
                                localErrorResId = null
                                onAddAll()
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("ocr_review_add_all_button"),
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MediciTheme.colors.actionButtonFill,
                        contentColor = MediciTheme.colors.onActionButtonFill
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = stringResource(R.string.ocr_review_add_all),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.ocr_review_add_all),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun OcrReviewMedicineCard(
    index: Int,
    medicine: ParsedMedicine,
    is24Hour: Boolean,
    onNameChanged: (String) -> Unit,
    onDoseChanged: (String) -> Unit,
    onFoodRuleChanged: (FoodRule) -> Unit,
    onAsNeededChanged: (Boolean) -> Unit,
    onCustomTimeClick: () -> Unit,
    onDelete: () -> Unit
) {
    var foodDropdownExpanded by remember { mutableStateOf(false) }

    val parsedDoses = remember(medicine.dose, medicine.parsedDoses) {
        if (medicine.dose.isNullOrBlank()) {
            emptyList()
        } else {
            OcrParser.parseDosePattern(medicine.dose).ifEmpty { medicine.parsedDoses }
        }
    }

    val normalizedCurrentDose = remember(medicine.dose) {
        DoseAmountHelper.normalizeDigits(medicine.dose.orEmpty())
            .replace(Regex("""\s*([+\-])\s*""")) { it.groupValues[1] }
            .replace('-', '+')
            .trim()
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ocr_review_item_$index"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MediciTheme.colors.card
        ),
        border = BorderStroke(1.dp, MediciTheme.colors.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Card Header with Delete (X) IconButton
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .background(MediciTheme.colors.primaryContainer, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Medication,
                            contentDescription = null,
                            tint = MediciTheme.colors.accessiblePrimaryAccent(),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = stringResource(
                            R.string.card2_medicine_default_name,
                            toBengaliDigits((index + 1).toString())
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MediciTheme.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (!medicine.strength.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MediciTheme.colors.primaryContainer
                        ) {
                            Text(
                                text = medicine.strength,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MediciTheme.colors.accessiblePrimaryAccent(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                                    .testTag("ocr_review_strength_badge_$index")
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("ocr_review_delete_$index")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.ocr_review_delete_medicine),
                        tint = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)
                    )
                }
            }

            // Medicine Name Field
            OutlinedTextField(
                value = medicine.name,
                onValueChange = onNameChanged,
                label = {
                    Text(
                        text = stringResource(R.string.ocr_review_name_label),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                placeholder = {
                    Text(
                        text = stringResource(R.string.field_medicine_placeholder),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Medication,
                        contentDescription = stringResource(R.string.ocr_review_name_label),
                        tint = MediciTheme.colors.accessiblePrimaryAccent()
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MediciTheme.colors.accessiblePrimaryAccent(),
                    unfocusedBorderColor = MediciTheme.colors.outline,
                    focusedTextColor = MediciTheme.colors.textPrimary,
                    unfocusedTextColor = MediciTheme.colors.textPrimary,
                    focusedLabelColor = MediciTheme.colors.accessiblePrimaryAccent(),
                    unfocusedLabelColor = MediciTheme.colors.textSecondary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ocr_review_name_input_$index")
            )

            if (isIncompleteCombinationName(medicine.name)) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MediciTheme.colors.warning.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics(mergeDescendants = true) {}
                        .testTag("ocr_review_incomplete_combo_warning_$index")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = stringResource(R.string.ocr_review_incomplete_combo_warning),
                            tint = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.ocr_review_incomplete_combo_warning),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // As-Needed Toggle (প্রয়োজনে, default false)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        color = if (medicine.isAsNeeded) {
                            MediciTheme.colors.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MediciTheme.colors.surface
                        },
                        shape = RoundedCornerShape(20.dp)
                    )
                    .border(
                        width = 1.dp,
                        color = if (medicine.isAsNeeded) {
                            MediciTheme.colors.accessiblePrimaryAccent()
                        } else {
                            MediciTheme.colors.outlineVariant
                        },
                        shape = RoundedCornerShape(20.dp)
                    )
                    .toggleable(
                        value = medicine.isAsNeeded,
                        role = Role.Switch,
                        onValueChange = onAsNeededChanged
                    )
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .testTag("ocr_review_as_needed_toggle_$index"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.medicine_mode_as_needed),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (medicine.isAsNeeded) {
                        MediciTheme.colors.accessiblePrimaryAccent()
                    } else {
                        MediciTheme.colors.textPrimary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = medicine.isAsNeeded,
                    onCheckedChange = null,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MediciTheme.colors.onActionButtonFill,
                        checkedTrackColor = MediciTheme.colors.actionButtonFill,
                        uncheckedThumbColor = MediciTheme.colors.textSecondary,
                        uncheckedTrackColor = MediciTheme.colors.surface
                    )
                )
            }

            if (medicine.isAsNeeded) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            color = MediciTheme.colors.primaryContainer.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(20.dp)
                        )
                        .border(
                            width = 1.dp,
                            color = MediciTheme.colors.accessiblePrimaryAccent().copy(alpha = 0.3f),
                            shape = RoundedCornerShape(20.dp)
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .semantics(mergeDescendants = true) {}
                        .testTag("ocr_review_as_needed_info_$index")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MediciTheme.colors.accessiblePrimaryAccent(),
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.as_needed_info),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MediciTheme.colors.textPrimary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
            // Dose Field
            OutlinedTextField(
                value = medicine.dose.orEmpty(),
                onValueChange = onDoseChanged,
                label = {
                    Text(
                        text = stringResource(R.string.ocr_review_dose_label),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                placeholder = {
                    Text(
                        text = stringResource(R.string.ocr_review_dose_placeholder),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = stringResource(R.string.ocr_review_dose_label),
                        tint = MediciTheme.colors.accessiblePrimaryAccent()
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MediciTheme.colors.accessiblePrimaryAccent(),
                    unfocusedBorderColor = MediciTheme.colors.outline,
                    focusedTextColor = MediciTheme.colors.textPrimary,
                    unfocusedTextColor = MediciTheme.colors.textPrimary,
                    focusedLabelColor = MediciTheme.colors.accessiblePrimaryAccent(),
                    unfocusedLabelColor = MediciTheme.colors.textSecondary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ocr_review_dose_input_$index")
            )

            // Parsed Dose Pattern Preview (e.g., "সকাল: ১, দুপুর: ১, রাত: ১")
            if (parsedDoses.isNotEmpty()) {
                val doseBreakdownText = parsedDoses
                    .map { parsedDose ->
                        val slotLabel = stringResource(getDoseSlotResId(parsedDose.slot))
                        val amountLabel = DoseAmountHelper.formatDoseAmount(
                            amount = parsedDose.doseAmount,
                            useBengaliDigits = true
                        )
                        stringResource(R.string.ocr_review_dose_slot_entry, slotLabel, amountLabel)
                    }
                    .joinToString(separator = ", ")
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MediciTheme.colors.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MediciTheme.colors.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            tint = MediciTheme.colors.accessiblePrimaryAccent(),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = doseBreakdownText,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MediciTheme.colors.accessiblePrimaryAccent(),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ocr_review_parsed_doses_$index")
                        )
                    }
                }
            } else if (!medicine.dose.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MediciTheme.colors.warning.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = stringResource(R.string.ocr_review_dose_invalid_hint),
                            tint = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.ocr_review_dose_invalid_hint),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ocr_review_dose_invalid_$index")
                        )
                    }
                }
            }

            // Quick-select Editable Dose Pattern Chips
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.ocr_review_dose_quick_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MediciTheme.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OCR_QUICK_DOSE_PATTERNS.forEach { preset ->
                        val isSelected = normalizedCurrentDose == preset.canonical
                        FilterChip(
                            selected = isSelected,
                            onClick = { onDoseChanged(preset.canonical) },
                            label = {
                                Text(
                                    text = stringResource(preset.labelResId),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            shape = RoundedCornerShape(20.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MediciTheme.colors.primaryContainer,
                                selectedLabelColor = MediciTheme.colors.accessiblePrimaryAccent(),
                                containerColor = MediciTheme.colors.surface,
                                labelColor = MediciTheme.colors.textSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = MediciTheme.colors.outlineVariant,
                                selectedBorderColor = MediciTheme.colors.accessiblePrimaryAccent()
                            ),
                            modifier = Modifier.testTag("ocr_review_dose_chip_${index}_${preset.tagSuffix}")
                        )
                    }
                }
            }

            // Required CUSTOM slot time input when 4-dose pattern (e.g. 1+1+1+1) contains DoseSlot.CUSTOM
            val hasCustomSlot = parsedDoses.any { it.slot == DoseSlot.CUSTOM }
            if (hasCustomSlot) {
                val isCustomTimeMissing = medicine.customTime.isBlank()
                val formattedCustomTime = toBengaliDigits(formatTime(medicine.customTime, is24Hour))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.slot_custom),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isCustomTimeMissing) {
                            MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)
                        } else {
                            MediciTheme.colors.textPrimary
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .border(
                                width = 1.dp,
                                color = if (isCustomTimeMissing) {
                                    MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)
                                } else {
                                    MediciTheme.colors.outline
                                },
                                shape = RoundedCornerShape(20.dp)
                            )
                            .background(
                                color = MediciTheme.colors.surface,
                                shape = RoundedCornerShape(20.dp)
                            )
                            .clickable(onClick = onCustomTimeClick)
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("ocr_review_custom_time_row_$index"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.field_time_picker),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isCustomTimeMissing) {
                                MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)
                            } else {
                                MediciTheme.colors.textSecondary
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccessTime,
                                contentDescription = stringResource(R.string.field_time_picker),
                                tint = if (isCustomTimeMissing) {
                                    MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)
                                } else {
                                    MediciTheme.colors.accessiblePrimaryAccent()
                                },
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = formattedCustomTime.ifBlank { stringResource(R.string.field_select_time) },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (formattedCustomTime.isBlank()) {
                                    MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)
                                } else {
                                    MediciTheme.colors.textPrimary
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("ocr_review_custom_time_value_$index")
                            )
                        }
                    }

                    if (isCustomTimeMissing) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp)
                                .semantics(mergeDescendants = true) {}
                                .testTag("ocr_review_custom_time_error_$index"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = stringResource(R.string.error_time_required),
                                tint = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.error_time_required),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Warning if no dose could be read
            if (!medicine.isAsNeeded && OcrParser.parseDosePattern(medicine.dose).isEmpty()) {
                Text(
                    text = stringResource(R.string.ocr_review_dose_missing),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                    modifier = Modifier.testTag("ocr_review_dose_missing_$index")
                )
            }

            // Warning Chip if FoodRule is missing
            if (medicine.foodRule == null) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MediciTheme.colors.warning.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)),
                    modifier = Modifier
                        .semantics(mergeDescendants = true) {}
                        .testTag("ocr_review_food_rule_warning_chip_$index")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = stringResource(R.string.ocr_review_select_rule_chip),
                            tint = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.ocr_review_select_rule_chip),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Food Rule Dropdown (Mandatory, nothing pre-selected when null)
            val isFoodRuleMissing = medicine.foodRule == null
            ExposedDropdownMenuBox(
                expanded = foodDropdownExpanded,
                onExpandedChange = { foodDropdownExpanded = it },
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = medicine.foodRule?.let { stringResource(getFoodRuleResId(it)) } ?: "",
                    onValueChange = {},
                    readOnly = true,
                    singleLine = false,
                    maxLines = 2,
                    isError = isFoodRuleMissing,
                    label = {
                        Text(
                            text = stringResource(R.string.field_food_rule),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.ocr_review_select_rule_chip),
                            color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Restaurant,
                            contentDescription = stringResource(R.string.field_food_rule),
                            tint = if (isFoodRuleMissing) {
                                MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)
                            } else {
                                MediciTheme.colors.accessiblePrimaryAccent()
                            }
                        )
                    },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = foodDropdownExpanded)
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = if (isFoodRuleMissing) MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning) else MediciTheme.colors.accessiblePrimaryAccent(),
                        unfocusedBorderColor = if (isFoodRuleMissing) MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning) else MediciTheme.colors.outline,
                        errorBorderColor = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                        errorLabelColor = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                        focusedTextColor = MediciTheme.colors.textPrimary,
                        unfocusedTextColor = MediciTheme.colors.textPrimary,
                        focusedLabelColor = if (isFoodRuleMissing) MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning) else MediciTheme.colors.accessiblePrimaryAccent(),
                        unfocusedLabelColor = if (isFoodRuleMissing) MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning) else MediciTheme.colors.textSecondary
                    ),
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth()
                        .testTag("ocr_review_food_rule_dropdown_$index")
                )

                val foodMenuScrollState = rememberScrollState()
                LaunchedEffect(foodDropdownExpanded) {
                    if (foodDropdownExpanded) {
                        foodMenuScrollState.scrollTo(0)
                    }
                }
                ExposedDropdownMenu(
                    expanded = foodDropdownExpanded,
                    onDismissRequest = { foodDropdownExpanded = false },
                    scrollState = foodMenuScrollState,
                    shape = RoundedCornerShape(16.dp),
                    containerColor = MediciTheme.colors.surface,
                    tonalElevation = 2.dp,
                    shadowElevation = 4.dp,
                    border = BorderStroke(1.dp, MediciTheme.colors.outlineVariant),
                    modifier = Modifier
                        .heightIn(max = 280.dp)
                        .verticalScrollbar(foodMenuScrollState)
                        .testTag("ocr_review_food_rule_menu_$index")
                ) {
                    FoodRule.entries.forEach { rule ->
                        val isSelected = medicine.foodRule == rule
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(getFoodRuleResId(rule)),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (isSelected) {
                                        MediciTheme.colors.accessiblePrimaryAccent()
                                    } else {
                                        MediciTheme.colors.textPrimary
                                    },
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            onClick = {
                                onFoodRuleChanged(rule)
                                foodDropdownExpanded = false
                            },
                            contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                            modifier = Modifier.testTag("ocr_review_food_rule_option_${index}_${rule.name.lowercase()}")
                        )
                    }
                }
            }
            }
        }
    }
}

private data class DosePatternPreset(
    val canonical: String,
    val labelResId: Int,
    val tagSuffix: String
)

private val OCR_QUICK_DOSE_PATTERNS = listOf(
    DosePatternPreset("1+0+1", R.string.ocr_dose_pattern_1_0_1, "1_0_1"),
    DosePatternPreset("1+1+1", R.string.ocr_dose_pattern_1_1_1, "1_1_1"),
    DosePatternPreset("0+1+0", R.string.ocr_dose_pattern_0_1_0, "0_1_0"),
    DosePatternPreset("1+0+0", R.string.ocr_dose_pattern_1_0_0, "1_0_0"),
    DosePatternPreset("1+1+1+1", R.string.ocr_dose_pattern_1_1_1_1, "1_1_1_1"),
    DosePatternPreset("1/2+0+1/2", R.string.ocr_dose_pattern_half_0_half, "half_0_half"),
    DosePatternPreset("1/2+1/2+1/2", R.string.ocr_dose_pattern_half_half_half, "half_half_half")
)

private val plusWithStrengthRegex = Regex(
    """\+\s*\d+(?:\.\d+)?\s*(?:mg/5\s*ml|mg/ml|mcg/spray|mcg/puff|iu/ml|mg/g|mg|mcg|ml|gm|g|iu|%)(?![a-zA-Z0-9])""",
    RegexOption.IGNORE_CASE
)

private val precedingNumberBeforePlusRegex = Regex(
    """\b\d+(?:\.\d+)?\s*(?:mg/5\s*ml|mg/ml|mcg/spray|mcg/puff|iu/ml|mg/g|mg|mcg|ml|gm|g|iu|%)?\s*$""",
    RegexOption.IGNORE_CASE
)

internal fun isIncompleteCombinationName(name: String): Boolean {
    val normalized = DoseAmountHelper.normalizeDigits(name).trim()
    if (normalized.isEmpty()) return false
    return plusWithStrengthRegex.findAll(normalized).any { match ->
        val prefix = normalized.substring(0, match.range.first)
        prefix.any { it.isLetter() } && !precedingNumberBeforePlusRegex.containsMatchIn(prefix)
    }
}
