package com.mediciplanner.app.ui.screens.prescription.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.mediciplanner.app.R
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.core.theme.accessiblePrimaryAccent
import com.mediciplanner.app.core.theme.accessibleSemanticAccent
import com.mediciplanner.app.ui.components.ApplyModalWindowBlurBehind
import com.mediciplanner.app.ui.components.RegisterDropdownFocusScrim
import com.mediciplanner.app.ui.components.verticalScrollbar
import com.mediciplanner.app.core.util.DoseAmountHelper
import com.mediciplanner.app.core.util.OngoingStockCalculator
import com.mediciplanner.app.core.util.UnitHelper
import com.mediciplanner.app.core.util.slotWindowTimes
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.util.UnitValidator
import com.mediciplanner.app.ui.components.AccessibleTimeInputDialog
import com.mediciplanner.app.ui.screens.home.toBengaliDigits
import com.mediciplanner.app.ui.screens.prescription.DraftMedicine
import com.mediciplanner.app.ui.screens.prescription.MedicineErrorField
import com.mediciplanner.app.ui.screens.prescription.computeTotalMedicineQuantity
import com.mediciplanner.app.ui.screens.prescription.computeTotalMedicineSummary
import com.mediciplanner.app.ui.screens.prescription.getAsNeededHelperResId
import com.mediciplanner.app.ui.screens.prescription.getAsNeededInfoResId
import com.mediciplanner.app.ui.screens.prescription.getCustomIntervalDialogHelperResId
import com.mediciplanner.app.ui.screens.prescription.getDoseAmountHelperResId
import com.mediciplanner.app.ui.screens.prescription.getDoseAmountLabelResId
import com.mediciplanner.app.ui.screens.prescription.getDoseAmountPlaceholderResId
import com.mediciplanner.app.ui.screens.prescription.getDoseSlotResId
import com.mediciplanner.app.ui.screens.prescription.getDurationLabelResId
import com.mediciplanner.app.ui.screens.prescription.getFoodRuleFieldLabelResId
import com.mediciplanner.app.ui.screens.prescription.getFoodRuleResId
import com.mediciplanner.app.ui.screens.prescription.getIntervalLabelResId
import com.mediciplanner.app.ui.screens.prescription.getMedicineTypeResId
import com.mediciplanner.app.ui.screens.prescription.getSelectableDoseUnitsForType
import com.mediciplanner.app.ui.screens.prescription.getStockLabelResId
import com.mediciplanner.app.ui.screens.prescription.getStockPlaceholderResId
import com.mediciplanner.app.ui.screens.prescription.getStockUnitSuffixResId
import com.mediciplanner.app.ui.screens.prescription.isPieceStockType
import com.mediciplanner.app.ui.screens.prescription.matchesStockUnit
import com.mediciplanner.app.ui.screens.prescription.resolveDisplayDoseUnit
import com.mediciplanner.app.ui.screens.prescription.resolveScheduleDoseUnit
import java.io.File
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import java.util.UUID
import kotlin.math.ceil

data class ValidationFieldJumpRequest(
    val token: Long,
    val field: MedicineErrorField,
    val slot: DoseSlot? = null,
    val waitForCardExpand: Boolean = false,
    val waitForSlotExpand: Boolean = false
)

internal suspend fun awaitFrameDelay(durationMs: Long) {
    val startNanos = withFrameNanos { it }
    val targetNanos = startNanos + durationMs * 1_000_000L
    var now = startNanos
    while (now < targetNanos) {
        now = withFrameNanos { it }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MedicineFormCard(
    index: Int,
    medicine: DraftMedicine,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onDelete: () -> Unit,
    onNameChanged: (String) -> Unit = {},
    onTypeChanged: (MedicineType) -> Unit = {},
    onAsNeededChanged: (Boolean) -> Unit = {},
    onOngoingChanged: (Boolean) -> Unit = {},
    onStrengthChanged: (String) -> Unit = {},
    onStrengthUnitChanged: (String) -> Unit = {},
    onToggleSlot: (DoseSlot) -> Unit = {},
    onToggleSlotExpanded: ((DoseSlot) -> Unit)? = null,
    onCommonDoseAmountChanged: (String) -> Unit = {},
    onCommonDoseUnitChanged: (String) -> Unit = {},
    onCommonFoodRuleChanged: (FoodRule) -> Unit = {},
    onSlotOverrideChanged: (DoseSlot, Boolean) -> Unit = { _, _ -> },
    onSetAllSlotsOverride: ((Boolean) -> Unit)? = null,
    onSlotTimeChanged: (DoseSlot, String) -> Unit = { _, _ -> },
    onSlotDoseAmountChanged: (DoseSlot, String) -> Unit = { _, _ -> },
    onSlotDoseUnitChanged: (DoseSlot, String) -> Unit = { _, _ -> },
    onSlotFoodRuleChanged: (DoseSlot, FoodRule) -> Unit = { _, _ -> },
    onIntervalChanged: (Int) -> Unit = {},
    onDurationChanged: (String) -> Unit = {},
    onStockChanged: (Int) -> Unit = {},
    onNoteChanged: (String) -> Unit = {},
    onImagePathChanged: (String?) -> Unit = {},
    is24Hour: Boolean = false,
    showErrors: Boolean = false,
    onRequestTimePicker: ((DoseSlot) -> Unit)? = null,
    onRequestCustomInterval: (() -> Unit)? = null,
    jumpRequest: ValidationFieldJumpRequest? = null,
    onJumpRequestConsumed: (Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val imageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val imagesDir = File(context.filesDir, "medicine_images")
                if (!imagesDir.exists()) {
                    imagesDir.mkdirs()
                }
                val fileName = "${UUID.randomUUID()}.jpg"
                val destFile = File(imagesDir, fileName)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    destFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                onImagePathChanged(fileName)
            } catch (_: Exception) {}
        }
    }

    val fieldShape = RoundedCornerShape(16.dp)
    val availableStrengthUnits = UnitHelper.getStrengthUnitsForType(medicine.type)
    val availableDoseUnits = UnitHelper.getDoseUnitsForType(medicine.type)

    var strengthUnitDropdownExpanded by remember { mutableStateOf(false) }
    var activeTimePickerSlot by remember { mutableStateOf<DoseSlot?>(null) }
    var showCustomIntervalDialog by remember { mutableStateOf(false) }
    var customIntervalInitial by remember { mutableStateOf("") }

    val nameBringIntoView = remember { BringIntoViewRequester() }
    val typeBringIntoView = remember { BringIntoViewRequester() }
    val slotsBringIntoView = remember { BringIntoViewRequester() }
    val commonDoseAmountBringIntoView = remember { BringIntoViewRequester() }
    val commonFoodRuleBringIntoView = remember { BringIntoViewRequester() }
    val intervalBringIntoView = remember { BringIntoViewRequester() }
    val durationBringIntoView = remember { BringIntoViewRequester() }
    val nameFocusRequester = remember { FocusRequester() }
    val commonDoseAmountFocusRequester = remember { FocusRequester() }
    val durationFocusRequester = remember { FocusRequester() }
    var lastHandledJumpToken by remember { mutableLongStateOf(-1L) }

    val isNameMissing = showErrors && medicine.name.isBlank()
    val isTypeMissing = showErrors && medicine.type == null
    val isStrengthUnitMissing = showErrors &&
        medicine.strength.isNotBlank() &&
        availableStrengthUnits.isNotEmpty() &&
        medicine.strengthUnit.isBlank()
    val isStrengthUnitInvalid = showErrors &&
        medicine.type != null &&
        medicine.strengthUnit.isNotBlank() &&
        !UnitValidator.isStrengthUnitValid(medicine.type, medicine.strengthUnit)
    val hasStrengthUnitIssue = isStrengthUnitMissing || isStrengthUnitInvalid
    val isSlotsMissing = showErrors && !medicine.isAsNeeded && medicine.schedules.isEmpty()
    val parsedDuration = medicine.durationDays.toIntOrNull()
    val isDurationInvalid = showErrors && !medicine.isAsNeeded && !medicine.isOngoing && (parsedDuration == null || parsedDuration < 1)
    val isIntervalExceeded = !medicine.isAsNeeded && !medicine.isOngoing && parsedDuration != null && medicine.intervalDays > parsedDuration

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("medicine_form_card_$index"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MediciTheme.colors.card
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (isExpanded) {
                MediciTheme.colors.accessiblePrimaryAccent().copy(alpha = 0.5f)
            } else {
                MediciTheme.colors.outlineVariant
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
        ) {
            MedicineFormCardHeader(
                index = index,
                medicine = medicine,
                isExpanded = isExpanded,
                onToggleExpand = onToggleExpand,
                onDelete = onDelete
            )

            // Expanded Content with all required medicine input fields
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                LaunchedEffect(jumpRequest?.token, isExpanded) {
                    val req = jumpRequest ?: return@LaunchedEffect
                    if (!isExpanded || req.token == lastHandledJumpToken) return@LaunchedEffect
                    val isSlotTarget = req.field in setOf(
                        MedicineErrorField.SLOT_TIME,
                        MedicineErrorField.SLOT_DOSE_AMOUNT,
                        MedicineErrorField.SLOT_DOSE_UNIT,
                        MedicineErrorField.SLOT_FOOD_RULE
                    )
                    if (isSlotTarget && req.slot != null) {
                        return@LaunchedEffect
                    }
                    lastHandledJumpToken = req.token
                    if (req.waitForCardExpand) {
                        awaitFrameDelay(360L)
                    }
                    withFrameNanos { }
                    when (req.field) {
                        MedicineErrorField.NAME -> {
                            nameBringIntoView.bringIntoView()
                            runCatching { nameFocusRequester.requestFocus() }
                        }
                        MedicineErrorField.STRENGTH_UNIT -> {
                            nameBringIntoView.bringIntoView()
                        }
                        MedicineErrorField.TYPE -> {
                            typeBringIntoView.bringIntoView()
                        }
                        MedicineErrorField.SLOTS -> {
                            slotsBringIntoView.bringIntoView()
                        }
                        MedicineErrorField.COMMON_DOSE_AMOUNT -> {
                            commonDoseAmountBringIntoView.bringIntoView()
                            runCatching { commonDoseAmountFocusRequester.requestFocus() }
                        }
                        MedicineErrorField.COMMON_DOSE_UNIT -> {
                            commonDoseAmountBringIntoView.bringIntoView()
                        }
                        MedicineErrorField.COMMON_FOOD_RULE -> {
                            commonFoodRuleBringIntoView.bringIntoView()
                        }
                        MedicineErrorField.INTERVAL -> {
                            intervalBringIntoView.bringIntoView()
                        }
                        MedicineErrorField.DURATION -> {
                            durationBringIntoView.bringIntoView()
                            runCatching { durationFocusRequester.requestFocus() }
                        }
                        else -> Unit
                    }
                    onJumpRequestConsumed(req.token)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                        .testTag("medicine_form_card_content_$index")
                ) {
                    HorizontalDivider(color = MediciTheme.colors.outlineVariant)

                    Spacer(modifier = Modifier.height(14.dp))

                    // 1. ওষুধের নাম ও মাত্রা (Required, maxLines = 3 for full visibility of long names)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .bringIntoViewRequester(nameBringIntoView)
                    ) {
                    OutlinedTextField(
                        value = medicine.name,
                        onValueChange = onNameChanged,
                        label = {
                            Text(
                                text = stringResource(R.string.field_medicine_name),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.field_medicine_placeholder),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Medication,
                                contentDescription = stringResource(R.string.field_medicine_name),
                                tint = if (isNameMissing || hasStrengthUnitIssue) {
                                    MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)
                                } else {
                                    MediciTheme.colors.accessiblePrimaryAccent()
                                }
                            )
                        },
                        singleLine = false,
                        maxLines = 3,
                        isError = isNameMissing || hasStrengthUnitIssue,
                        shape = fieldShape,
                        colors = medicineOutlinedFieldColors(isError = isNameMissing || hasStrengthUnitIssue),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp, max = 120.dp)
                            .focusRequester(nameFocusRequester)
                            .testTag("medicine_form_${index}_name_input")
                    )

                    if (isNameMissing) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.error_name_required),
                            style = MaterialTheme.typography.labelMedium,
                            color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("medicine_form_${index}_error_name")
                        )
                    }
                    if (hasStrengthUnitIssue) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isStrengthUnitMissing) {
                                stringResource(R.string.error_strength_unit_include_with_name)
                            } else {
                                stringResource(R.string.error_strength_unit_match_type)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("medicine_form_${index}_error_strength_unit")
                        )
                    }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // 2. ওষুধের ধরন (ExposedDropdownMenuBox on the same Row as label)
                    var typeDropdownExpanded by remember { mutableStateOf(false) }
                    RegisterDropdownFocusScrim(typeDropdownExpanded)
                    LaunchedEffect(isExpanded) {
                        if (!isExpanded) {
                            typeDropdownExpanded = false
                        }
                    }
                    LaunchedEffect(typeDropdownExpanded) {
                        if (typeDropdownExpanded) {
                            withFrameNanos {}
                            typeBringIntoView.bringIntoView()
                        }
                    }
                    val selectedTypeText = medicine.type?.let {
                        stringResource(getMedicineTypeResId(it))
                    } ?: ""

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .bringIntoViewRequester(typeBringIntoView)
                    ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("medicine_form_${index}_type_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.field_medicine_type),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isTypeMissing) {
                                MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)
                            } else {
                                MediciTheme.colors.textPrimary
                            },
                            maxLines = 1,
                            softWrap = false
                        )

                        ExposedDropdownMenuBox(
                            expanded = typeDropdownExpanded,
                            onExpandedChange = { typeDropdownExpanded = it },
                            modifier = Modifier.weight(1f)
                        ) {
                            OutlinedTextField(
                                value = selectedTypeText,
                                onValueChange = {},
                                readOnly = true,
                                singleLine = true,
                                isError = isTypeMissing,
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeDropdownExpanded)
                                },
                                shape = fieldShape,
                                colors = medicineOutlinedFieldColors(isError = isTypeMissing),
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("medicine_form_${index}_type_dropdown")
                            )

                            val typeMenuScrollState = rememberScrollState()
                            LaunchedEffect(typeDropdownExpanded) {
                                if (typeDropdownExpanded) {
                                    typeMenuScrollState.scrollTo(0)
                                }
                            }
                            ExposedDropdownMenu(
                                expanded = typeDropdownExpanded,
                                onDismissRequest = { typeDropdownExpanded = false },
                                scrollState = typeMenuScrollState,
                                shape = RoundedCornerShape(16.dp),
                                containerColor = MediciTheme.colors.surface,
                                tonalElevation = 2.dp,
                                shadowElevation = 4.dp,
                                border = BorderStroke(1.dp, MediciTheme.colors.outlineVariant),
                                modifier = Modifier
                                    .heightIn(max = 280.dp)
                                    .verticalScrollbar(typeMenuScrollState)
                                    .testTag("medicine_form_${index}_type_menu")
                            ) {
                                MedicineType.entries.forEach { type ->
                                    val isSelected = medicine.type == type
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = stringResource(getMedicineTypeResId(type)),
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = if (isSelected) {
                                                    MediciTheme.colors.accessiblePrimaryAccent()
                                                } else {
                                                    MediciTheme.colors.textPrimary
                                                },
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        trailingIcon = if (isSelected) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = null,
                                                    tint = MediciTheme.colors.accessiblePrimaryAccent()
                                                )
                                            }
                                        } else {
                                            null
                                        },
                                        onClick = {
                                            typeDropdownExpanded = false
                                            onTypeChanged(type)
                                        },
                                        contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                                        modifier = Modifier
                                            .background(
                                                if (isSelected) {
                                                    MediciTheme.colors.primaryContainer.copy(alpha = 0.4f)
                                                } else {
                                                    MediciTheme.colors.surface
                                                }
                                            )
                                            .testTag("medicine_form_${index}_type_option_${type.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }

                    if (isTypeMissing) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.error_type_required),
                            style = MaterialTheme.typography.labelMedium,
                            color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("medicine_form_${index}_error_type")
                        )
                    }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // ২খ. প্রয়োজনে (As-Needed toggle, default false)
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
                            .testTag("medicine_form_${index}_as_needed_toggle"),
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

                    if (!medicine.isAsNeeded) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(getAsNeededHelperResId(medicine.type)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MediciTheme.colors.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(start = 4.dp)
                                .testTag("medicine_form_${index}_as_needed_helper")
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    color = if (medicine.isOngoing) {
                                        MediciTheme.colors.primaryContainer.copy(alpha = 0.55f)
                                    } else {
                                        MediciTheme.colors.surface
                                    },
                                    shape = RoundedCornerShape(20.dp)
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (medicine.isOngoing) {
                                        MediciTheme.colors.accessiblePrimaryAccent()
                                    } else {
                                        MediciTheme.colors.outlineVariant
                                    },
                                    shape = RoundedCornerShape(20.dp)
                                )
                                .toggleable(
                                    value = medicine.isOngoing,
                                    role = Role.Switch,
                                    onValueChange = onOngoingChanged
                                )
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                                .testTag("medicine_form_${index}_ongoing_toggle"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.medicine_ongoing_toggle_label),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (medicine.isOngoing) {
                                    MediciTheme.colors.accessiblePrimaryAccent()
                                } else {
                                    MediciTheme.colors.textPrimary
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = medicine.isOngoing,
                                onCheckedChange = null,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MediciTheme.colors.onActionButtonFill,
                                    checkedTrackColor = MediciTheme.colors.actionButtonFill,
                                    uncheckedThumbColor = MediciTheme.colors.textSecondary,
                                    uncheckedTrackColor = MediciTheme.colors.surface
                                )
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.medicine_ongoing_toggle_helper),
                            style = MaterialTheme.typography.labelSmall,
                            color = MediciTheme.colors.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(start = 4.dp)
                                .testTag("medicine_form_${index}_ongoing_helper")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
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
                                .testTag("medicine_form_${index}_as_needed_info")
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
                                    text = stringResource(getAsNeededInfoResId(medicine.type)),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MediciTheme.colors.textPrimary,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else {
                        // 4. সময়সূচি ও ডোজ (Slot FilterChips + Time + Dose Amount + Dose Unit + Food Rule Chips)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .bringIntoViewRequester(slotsBringIntoView)
                        ) {
                        FormSectionHeader(
                            text = stringResource(R.string.section_header_schedule_dose),
                            modifier = Modifier.testTag("medicine_form_${index}_header_schedule_dose")
                        )

                    Spacer(modifier = Modifier.height(8.dp))

                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("medicine_form_${index}_slots_row"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DoseSlot.entries.forEach { slot ->
                            val isSelected = medicine.schedules.any { it.slot == slot }
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    focusManager.clearFocus()
                                    onToggleSlot(slot)
                                },
                                label = {
                                    Text(
                                        text = stringResource(getDoseSlotResId(slot)),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                shape = fieldShape,
                                colors = medicineFilterChipColors(),
                                border = medicineFilterChipBorder(isSelected),
                                modifier = Modifier.testTag("medicine_form_${index}_slot_chip_${slot.name.lowercase()}")
                            )
                        }
                    }

                    if (isSlotsMissing) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.error_slot_required),
                            style = MaterialTheme.typography.labelMedium,
                            color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("medicine_form_${index}_error_slots")
                        )
                    }
                    }

                    if (medicine.schedules.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        val isPerSlotMode = medicine.isPerSlotMode
                        val hasInheritedSchedules = !isPerSlotMode && medicine.schedules.any { !it.isCustomOverride }
                        val isCommonAmountEmpty = medicine.commonDoseAmount.isBlank()
                        val isCommonAmountInvalid = !isCommonAmountEmpty &&
                            DoseAmountHelper.parseDoseAmount(medicine.commonDoseAmount) == null
                        val hasCommonAmountError = showErrors && hasInheritedSchedules &&
                            (isCommonAmountEmpty || isCommonAmountInvalid)
                        val effectiveCommonDoseUnit = resolveScheduleDoseUnit(medicine.commonDoseUnit, medicine.type)
                        val displayCommonDoseUnit = resolveDisplayDoseUnit(effectiveCommonDoseUnit, medicine.type)
                        val isCommonUnitEmpty = showErrors && hasInheritedSchedules && effectiveCommonDoseUnit.isBlank()
                        val isCommonFoodRuleMissing = showErrors && hasInheritedSchedules && medicine.commonFoodRule == null
                        val hasCommonError = hasCommonAmountError || isCommonUnitEmpty || isCommonFoodRuleMissing

                        val commonUnitChoices = getSelectableDoseUnitsForType(
                            type = medicine.type,
                            availableUnits = availableDoseUnits.ifEmpty { UnitHelper.getDoseUnitsForType(medicine.type) }
                        )
                        val isCommonUnitDropdownEnabled = commonUnitChoices.size > 1
                        var commonUnitMenuExpanded by remember(medicine.type) { mutableStateOf(false) }
                        var commonFoodRuleDropdownExpanded by remember { mutableStateOf(false) }
                        RegisterDropdownFocusScrim(commonUnitMenuExpanded)
                        RegisterDropdownFocusScrim(commonFoodRuleDropdownExpanded)
                        LaunchedEffect(isExpanded, isPerSlotMode) {
                            if (!isExpanded || isPerSlotMode) {
                                commonUnitMenuExpanded = false
                                commonFoodRuleDropdownExpanded = false
                            }
                        }
                        LaunchedEffect(commonUnitMenuExpanded) {
                            if (commonUnitMenuExpanded) {
                                withFrameNanos {}
                                commonDoseAmountBringIntoView.bringIntoView()
                            }
                        }
                        LaunchedEffect(commonFoodRuleDropdownExpanded) {
                            if (commonFoodRuleDropdownExpanded) {
                                withFrameNanos {}
                                commonFoodRuleBringIntoView.bringIntoView()
                            }
                        }

                        val commonModeBg by animateColorAsState(
                            targetValue = if (!isPerSlotMode) {
                                MediciTheme.colors.primaryContainer
                            } else {
                                Color.Transparent
                            },
                            animationSpec = tween(durationMillis = 180),
                            label = "common_mode_bg"
                        )
                        val commonModeBorder by animateColorAsState(
                            targetValue = if (!isPerSlotMode) {
                                MediciTheme.colors.accessiblePrimaryAccent().copy(alpha = 0.5f)
                            } else {
                                Color.Transparent
                            },
                            animationSpec = tween(durationMillis = 180),
                            label = "common_mode_border"
                        )
                        val commonModeContentColor by animateColorAsState(
                            targetValue = if (!isPerSlotMode) {
                                MediciTheme.colors.accessiblePrimaryAccent()
                            } else {
                                MediciTheme.colors.textSecondary.copy(alpha = 0.72f)
                            },
                            animationSpec = tween(durationMillis = 180),
                            label = "common_mode_content"
                        )
                        val perSlotModeBg by animateColorAsState(
                            targetValue = if (isPerSlotMode) {
                                MediciTheme.colors.primaryContainer
                            } else {
                                Color.Transparent
                            },
                            animationSpec = tween(durationMillis = 180),
                            label = "per_slot_mode_bg"
                        )
                        val perSlotModeBorder by animateColorAsState(
                            targetValue = if (isPerSlotMode) {
                                MediciTheme.colors.accessiblePrimaryAccent().copy(alpha = 0.5f)
                            } else {
                                Color.Transparent
                            },
                            animationSpec = tween(durationMillis = 180),
                            label = "per_slot_mode_border"
                        )
                        val perSlotModeContentColor by animateColorAsState(
                            targetValue = if (isPerSlotMode) {
                                MediciTheme.colors.accessiblePrimaryAccent()
                            } else {
                                MediciTheme.colors.textSecondary.copy(alpha = 0.72f)
                            },
                            animationSpec = tween(durationMillis = 180),
                            label = "per_slot_mode_content"
                        )

                        // Compact 2-option segmented mode switcher right below slot chips
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("medicine_form_${index}_dose_mode_switcher"),
                            shape = fieldShape,
                            color = MediciTheme.colors.surface,
                            border = BorderStroke(
                                width = 1.dp,
                                color = MediciTheme.colors.outlineVariant
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    onClick = {
                                        if (isPerSlotMode || medicine.schedules.any { it.isCustomOverride }) {
                                            focusManager.clearFocus()
                                            if (onSetAllSlotsOverride != null) {
                                                onSetAllSlotsOverride(false)
                                            } else {
                                                medicine.schedules.forEach { onSlotOverrideChanged(it.slot, false) }
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(13.dp),
                                    color = commonModeBg,
                                    border = BorderStroke(width = 1.dp, color = commonModeBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .semantics {
                                            role = Role.Tab
                                            selected = !isPerSlotMode
                                        }
                                        .testTag("medicine_form_${index}_slots_reset_common_all_button")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = stringResource(R.string.common_dose_header),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (!isPerSlotMode) FontWeight.Bold else FontWeight.Medium,
                                            color = commonModeContentColor,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Surface(
                                    onClick = {
                                        if (!isPerSlotMode) {
                                            focusManager.clearFocus()
                                            if (onSetAllSlotsOverride != null) {
                                                onSetAllSlotsOverride(true)
                                            } else {
                                                medicine.schedules.forEach { onSlotOverrideChanged(it.slot, true) }
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(13.dp),
                                    color = perSlotModeBg,
                                    border = BorderStroke(width = 1.dp, color = perSlotModeBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .semantics {
                                            role = Role.Tab
                                            selected = isPerSlotMode
                                        }
                                        .testTag("medicine_form_${index}_slots_override_all_button")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = stringResource(R.string.slot_override_button),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (isPerSlotMode) FontWeight.Bold else FontWeight.Medium,
                                            color = perSlotModeContentColor,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        if (isPerSlotMode) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("medicine_form_${index}_per_slot_mode_bar"),
                                shape = fieldShape,
                                color = MediciTheme.colors.primaryContainer.copy(alpha = 0.14f),
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = MediciTheme.colors.outlineVariant
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Tune,
                                        contentDescription = null,
                                        tint = MediciTheme.colors.accessiblePrimaryAccent(),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.per_slot_mode_header),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MediciTheme.colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        } else {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("medicine_form_${index}_common_dose_section"),
                            shape = fieldShape,
                            color = MediciTheme.colors.primaryContainer.copy(alpha = 0.14f),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (hasCommonError) {
                                    MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning).copy(alpha = 0.7f)
                                } else {
                                    MediciTheme.colors.outlineVariant
                                }
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Tune,
                                        contentDescription = stringResource(R.string.common_dose_header),
                                        tint = if (hasCommonError) {
                                            MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)
                                        } else {
                                            MediciTheme.colors.accessiblePrimaryAccent()
                                        },
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.common_dose_header),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MediciTheme.colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .bringIntoViewRequester(commonDoseAmountBringIntoView)
                                ) {
                                    OutlinedTextField(
                                        value = medicine.commonDoseAmount,
                                        onValueChange = onCommonDoseAmountChanged,
                                        label = {
                                            Text(
                                                text = stringResource(getDoseAmountLabelResId(medicine.type)),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        placeholder = {
                                            Text(
                                                text = stringResource(getDoseAmountPlaceholderResId(medicine.type)),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.Medication,
                                                contentDescription = null,
                                                tint = if (hasCommonAmountError) {
                                                    MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        trailingIcon = if (displayCommonDoseUnit.isNotBlank()) {
                                            {
                                                if (isCommonUnitDropdownEnabled) {
                                                    Box(modifier = Modifier.padding(end = 8.dp)) {
                                                        Surface(
                                                            onClick = { commonUnitMenuExpanded = true },
                                                            shape = RoundedCornerShape(12.dp),
                                                            color = MediciTheme.colors.primaryContainer,
                                                            border = BorderStroke(
                                                                1.dp,
                                                                MediciTheme.colors.accessiblePrimaryAccent().copy(alpha = 0.35f)
                                                            ),
                                                            modifier = Modifier
                                                                .minimumInteractiveComponentSize()
                                                                .testTag("medicine_form_${index}_common_dose_unit_dropdown")
                                                        ) {
                                                            Row(
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                                modifier = Modifier.padding(
                                                                    start = 10.dp,
                                                                    end = 6.dp,
                                                                    top = 4.dp,
                                                                    bottom = 4.dp
                                                                )
                                                            ) {
                                                                Text(
                                                                    text = displayCommonDoseUnit,
                                                                    style = MaterialTheme.typography.labelMedium,
                                                                    fontWeight = FontWeight.SemiBold,
                                                                    color = MediciTheme.colors.accessiblePrimaryAccent(),
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                    modifier = Modifier.testTag(
                                                                        "medicine_form_${index}_common_dose_unit_badge"
                                                                    )
                                                                )
                                                                Icon(
                                                                    imageVector = Icons.Default.ArrowDropDown,
                                                                    contentDescription = stringResource(R.string.dose_unit_select_desc),
                                                                    tint = MediciTheme.colors.accessiblePrimaryAccent(),
                                                                    modifier = Modifier.size(18.dp)
                                                                )
                                                            }
                                                        }

                                                        DropdownMenu(
                                                            expanded = commonUnitMenuExpanded,
                                                            onDismissRequest = { commonUnitMenuExpanded = false }
                                                        ) {
                                                            commonUnitChoices.forEach { unit ->
                                                                val isSelected = effectiveCommonDoseUnit == unit
                                                                DropdownMenuItem(
                                                                    text = {
                                                                        Text(
                                                                            text = resolveDisplayDoseUnit(unit, medicine.type),
                                                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                                            color = if (isSelected) {
                                                                                MediciTheme.colors.accessiblePrimaryAccent()
                                                                            } else {
                                                                                MediciTheme.colors.textPrimary
                                                                            }
                                                                        )
                                                                    },
                                                                    onClick = {
                                                                        commonUnitMenuExpanded = false
                                                                        onCommonDoseUnitChanged(unit)
                                                                    },
                                                                    modifier = Modifier.testTag(
                                                                        "medicine_form_${index}_common_dose_unit_option_${unit.lowercase()}"
                                                                    )
                                                                )
                                                            }
                                                        }
                                                    }
                                                } else {
                                                    Surface(
                                                        shape = RoundedCornerShape(12.dp),
                                                        color = MediciTheme.colors.primaryContainer,
                                                        modifier = Modifier.padding(end = 8.dp)
                                                    ) {
                                                        Text(
                                                            text = displayCommonDoseUnit,
                                                            style = MaterialTheme.typography.labelMedium,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = MediciTheme.colors.accessiblePrimaryAccent(),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier
                                                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                                                .testTag("medicine_form_${index}_common_dose_unit_badge")
                                                        )
                                                    }
                                                }
                                            }
                                        } else {
                                            null
                                        },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        isError = hasCommonAmountError,
                                        shape = fieldShape,
                                        colors = medicineOutlinedFieldColors(isError = hasCommonAmountError),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(commonDoseAmountFocusRequester)
                                            .testTag("medicine_form_${index}_common_dose_amount")
                                    )

                                    if (hasInheritedSchedules) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = stringResource(getDoseAmountHelperResId(medicine.type)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MediciTheme.colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .padding(start = 4.dp)
                                                .testTag("medicine_form_${index}_common_dose_amount_helper")
                                        )

                                        val parsedCommonDoseAmount = DoseAmountHelper.parseDoseAmount(medicine.commonDoseAmount)
                                        if (parsedCommonDoseAmount != null && parsedCommonDoseAmount > 20.0) {
                                            val formattedAmount = DoseAmountHelper.formatDoseAmount(parsedCommonDoseAmount, useBengaliDigits = false)
                                            val unitLabel = effectiveCommonDoseUnit.ifBlank { "pcs" }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = stringResource(R.string.warning_dose_amount_high, formattedAmount, unitLabel),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .padding(start = 4.dp)
                                                    .testTag("medicine_form_${index}_warning_common_dose_amount_high")
                                            )
                                        }
                                    }

                                    if (showErrors && hasInheritedSchedules && isCommonAmountEmpty) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = stringResource(R.string.error_dose_amount_required),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.testTag("medicine_form_${index}_error_common_dose_amount")
                                        )
                                    } else if (showErrors && hasInheritedSchedules && isCommonAmountInvalid) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = stringResource(R.string.error_dose_amount_invalid),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.testTag("medicine_form_${index}_error_common_dose_amount")
                                        )
                                    }

                                    if (isCommonUnitEmpty) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = stringResource(R.string.error_dose_unit_required),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.testTag("medicine_form_${index}_error_common_dose_unit")
                                        )
                                    }
                                }

                                val selectedCommonFoodRuleText = medicine.commonFoodRule?.let {
                                    stringResource(getFoodRuleResId(it))
                                } ?: ""

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .bringIntoViewRequester(commonFoodRuleBringIntoView)
                                ) {
                                    ExposedDropdownMenuBox(
                                        expanded = commonFoodRuleDropdownExpanded,
                                        onExpandedChange = {
                                            focusManager.clearFocus()
                                            commonFoodRuleDropdownExpanded = it
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        OutlinedTextField(
                                            value = selectedCommonFoodRuleText,
                                            onValueChange = {},
                                            readOnly = true,
                                            singleLine = false,
                                            maxLines = 2,
                                            isError = isCommonFoodRuleMissing,
                                            label = {
                                                Text(
                                                    text = stringResource(getFoodRuleFieldLabelResId(medicine.type)),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Outlined.Restaurant,
                                                    contentDescription = null,
                                                    tint = if (isCommonFoodRuleMissing) {
                                                        MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            trailingIcon = {
                                                ExposedDropdownMenuDefaults.TrailingIcon(
                                                    expanded = commonFoodRuleDropdownExpanded
                                                )
                                            },
                                            shape = fieldShape,
                                            colors = medicineOutlinedFieldColors(isError = isCommonFoodRuleMissing),
                                            modifier = Modifier
                                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                                .fillMaxWidth()
                                                .heightIn(min = 52.dp)
                                                .testTag("medicine_form_${index}_common_food_rule_dropdown")
                                        )

                                        val commonFoodRuleMenuScrollState = rememberScrollState()
                                        LaunchedEffect(commonFoodRuleDropdownExpanded) {
                                            if (commonFoodRuleDropdownExpanded) {
                                                commonFoodRuleMenuScrollState.scrollTo(0)
                                            }
                                        }
                                        ExposedDropdownMenu(
                                            expanded = commonFoodRuleDropdownExpanded,
                                            onDismissRequest = { commonFoodRuleDropdownExpanded = false },
                                            scrollState = commonFoodRuleMenuScrollState,
                                            shape = RoundedCornerShape(16.dp),
                                            containerColor = MediciTheme.colors.surface,
                                            tonalElevation = 2.dp,
                                            shadowElevation = 4.dp,
                                            border = BorderStroke(1.dp, MediciTheme.colors.outlineVariant),
                                            modifier = Modifier
                                                .heightIn(max = 280.dp)
                                                .verticalScrollbar(commonFoodRuleMenuScrollState)
                                                .testTag("medicine_form_${index}_common_food_rule_menu")
                                        ) {
                                            FoodRule.entries.forEach { rule ->
                                                val isSelected = medicine.commonFoodRule == rule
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
                                                    trailingIcon = if (isSelected) {
                                                        {
                                                            Icon(
                                                                imageVector = Icons.Default.Check,
                                                                contentDescription = null,
                                                                tint = MediciTheme.colors.accessiblePrimaryAccent()
                                                            )
                                                        }
                                                    } else {
                                                        null
                                                    },
                                                    onClick = {
                                                        commonFoodRuleDropdownExpanded = false
                                                        onCommonFoodRuleChanged(rule)
                                                    },
                                                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                                                    modifier = Modifier
                                                        .background(
                                                            if (isSelected) {
                                                                MediciTheme.colors.primaryContainer.copy(alpha = 0.4f)
                                                            } else {
                                                                MediciTheme.colors.surface
                                                            }
                                                        )
                                                        .testTag("medicine_form_${index}_common_food_rule_option_${rule.name.lowercase()}")
                                                )
                                            }
                                        }
                                    }

                                    if (hasInheritedSchedules && medicine.commonFoodRule == null) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = stringResource(R.string.food_rule_helper_unselected),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MediciTheme.colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .padding(start = 4.dp)
                                                .testTag("medicine_form_${index}_common_food_rule_helper")
                                        )
                                    }

                                    if (isCommonFoodRuleMissing) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = stringResource(R.string.food_rule_required),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.testTag("medicine_form_${index}_error_common_food_rule")
                                        )
                                    }
                                }
                            }
                        }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        var localHasOverride by remember(medicine.schedules.map { it.slot }) {
                            mutableStateOf(false)
                        }
                        var localExpandedSlot by remember(medicine.schedules.map { it.slot }) {
                            mutableStateOf<DoseSlot?>(null)
                        }
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            medicine.schedules.forEach { schedule ->
                                val slotExpanded = if (onToggleSlotExpanded != null || !localHasOverride) {
                                    schedule.isExpanded
                                } else {
                                    schedule.slot == localExpandedSlot
                                }
                                key(schedule.id) {
                                    MedicineFormSlotItem(
                                        medicineIndex = index,
                                        schedule = schedule,
                                        medicineType = medicine.type,
                                        availableDoseUnits = availableDoseUnits,
                                        is24Hour = is24Hour,
                                        showError = showErrors,
                                        isExpanded = slotExpanded,
                                        onToggleExpanded = {
                                            focusManager.clearFocus()
                                            if (onToggleSlotExpanded != null) {
                                                onToggleSlotExpanded(schedule.slot)
                                            } else {
                                                localHasOverride = true
                                                localExpandedSlot = if (slotExpanded) null else schedule.slot
                                            }
                                        },
                                        onTimeClick = {
                                            focusManager.clearFocus()
                                            if (onRequestTimePicker != null) {
                                                onRequestTimePicker(schedule.slot)
                                            } else {
                                                activeTimePickerSlot = schedule.slot
                                            }
                                        },
                                        onOverrideChanged = { isOverride ->
                                            focusManager.clearFocus()
                                            onSlotOverrideChanged(schedule.slot, isOverride)
                                        },
                                        showPerSlotOverrideControls = !isPerSlotMode,
                                        onDoseAmountChanged = { amt -> onSlotDoseAmountChanged(schedule.slot, amt) },
                                        onDoseUnitChanged = { unit -> onSlotDoseUnitChanged(schedule.slot, unit) },
                                        onFoodRuleChanged = { rule -> onSlotFoodRuleChanged(schedule.slot, rule) },
                                        jumpRequest = jumpRequest?.takeIf { it.slot == schedule.slot },
                                        onJumpRequestConsumed = onJumpRequestConsumed
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // 5. Interval FilterChips (প্রতিদিন, প্রতি ২ দিন, প্রতি ৩ দিন, সাপ্তাহিক, কাস্টম)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .bringIntoViewRequester(intervalBringIntoView)
                    ) {
                    Text(
                        text = stringResource(getIntervalLabelResId(medicine.type)),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MediciTheme.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("medicine_form_${index}_interval_label")
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    val currentInterval = maxOf(1, medicine.intervalDays)
                    val standardIntervals = listOf(1, 2)
                    val isCustomIntervalActive = currentInterval !in standardIntervals
                    val customIntervalLabel = if (isCustomIntervalActive) {
                        stringResource(
                            R.string.interval_custom_every_n_days,
                            toBengaliDigits(currentInterval.toString())
                        )
                    } else {
                        stringResource(R.string.interval_custom)
                    }

                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("medicine_form_${index}_interval_row"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // 1. প্রতিদিন
                        val is1Selected = currentInterval == 1
                        FilterChip(
                            selected = is1Selected,
                            onClick = { onIntervalChanged(1) },
                            label = {
                                Text(
                                    text = stringResource(R.string.interval_everyday),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            shape = fieldShape,
                            colors = medicineFilterChipColors(),
                            border = medicineFilterChipBorder(is1Selected),
                            modifier = Modifier.testTag("medicine_form_${index}_interval_chip_1")
                        )

                        // 2. ২ দিন পরপর (intervalDays = 2)
                        val is2Selected = currentInterval == 2
                        FilterChip(
                            selected = is2Selected,
                            onClick = { onIntervalChanged(2) },
                            label = {
                                Text(
                                    text = stringResource(R.string.interval_alternate),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            shape = fieldShape,
                            colors = medicineFilterChipColors(),
                            border = medicineFilterChipBorder(is2Selected),
                            modifier = Modifier.testTag("medicine_form_${index}_interval_chip_2")
                        )

                        // 3. নির্দিষ্ট বিরতি (or floating label + "N দিন পরপর" when custom active)
                        Box {
                            FilterChip(
                                selected = isCustomIntervalActive,
                                onClick = {
                                    if (onRequestCustomInterval != null) {
                                        onRequestCustomInterval()
                                    } else {
                                        customIntervalInitial = if (isCustomIntervalActive) {
                                            currentInterval.toString()
                                        } else {
                                            ""
                                        }
                                        showCustomIntervalDialog = true
                                    }
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Tune,
                                        contentDescription = null,
                                        tint = if (isCustomIntervalActive) {
                                            MediciTheme.colors.accessiblePrimaryAccent()
                                        } else {
                                            MediciTheme.colors.textPrimary
                                        },
                                        modifier = Modifier
                                            .size(16.dp)
                                            .testTag("medicine_form_${index}_interval_chip_custom_icon")
                                    )
                                },
                                label = {
                                    Text(
                                        text = customIntervalLabel,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                shape = fieldShape,
                                colors = medicineFilterChipColors(),
                                border = medicineFilterChipBorder(isCustomIntervalActive),
                                modifier = Modifier
                                    .padding(top = if (isCustomIntervalActive) 4.dp else 0.dp)
                                    .testTag("medicine_form_${index}_interval_chip_custom")
                            )

                            if (isCustomIntervalActive) {
                                Text(
                                    text = stringResource(R.string.interval_custom),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        lineHeight = 12.sp
                                    ),
                                    color = MediciTheme.colors.accessiblePrimaryAccent(),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(start = 12.dp)
                                        .background(
                                            color = MediciTheme.colors.card,
                                            shape = RoundedCornerShape(4.dp)
                                        )
                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                        .testTag("medicine_form_${index}_interval_chip_custom_floating_label")
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.interval_helper_text),
                        style = MaterialTheme.typography.labelSmall,
                        color = MediciTheme.colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .testTag("medicine_form_${index}_interval_helper")
                    )

                    if (isIntervalExceeded) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.error_interval_greater_than_duration),
                            style = MaterialTheme.typography.labelMedium,
                            color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("medicine_form_${index}_error_interval")
                        )
                    }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // 6 & 7. মেয়াদ ও স্টক (Duration & Stock)
                    FormSectionHeader(
                        text = stringResource(R.string.section_header_duration_stock),
                        modifier = Modifier.testTag("medicine_form_${index}_header_duration_stock")
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    if (medicine.isOngoing) {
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
                                .testTag("medicine_form_${index}_ongoing_info")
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
                                    text = stringResource(R.string.ongoing_info),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MediciTheme.colors.textPrimary,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else {
                        // মেয়াদ (দিন) stepper
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .bringIntoViewRequester(durationBringIntoView)
                        ) {
                        val durationLabelText = stringResource(getDurationLabelResId(medicine.type))
                        Text(
                            text = durationLabelText,
                            style = MaterialTheme.typography.labelLarge,
                            color = MediciTheme.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("medicine_form_${index}_duration_label")
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledIconButton(
                                onClick = {
                                    val currentDays = medicine.durationDays.toIntOrNull() ?: 1
                                    val nextDays = if (currentDays > 1) currentDays - 1 else 1
                                    onDurationChanged(nextDays.toString())
                                },
                                shape = RoundedCornerShape(20.dp),
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MediciTheme.colors.primaryContainer,
                                    contentColor = MediciTheme.colors.accessiblePrimaryAccent()
                                ),
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("medicine_form_${index}_duration_decrement")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Remove,
                                    contentDescription = stringResource(R.string.duration_decrement)
                                )
                            }

                            OutlinedTextField(
                                value = medicine.durationDays,
                                onValueChange = { input ->
                                    onDurationChanged(input.filter { it.isDigit() })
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
                                        contentDescription = durationLabelText,
                                        tint = if (isDurationInvalid) {
                                            MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)
                                        } else {
                                            MediciTheme.colors.accessiblePrimaryAccent()
                                        }
                                    )
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                isError = isDurationInvalid,
                                shape = fieldShape,
                                colors = medicineOutlinedFieldColors(isError = isDurationInvalid),
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(durationFocusRequester)
                                    .testTag("medicine_form_${index}_duration_input")
                            )

                            FilledIconButton(
                                onClick = {
                                    val currentDays = medicine.durationDays.toIntOrNull() ?: 0
                                    onDurationChanged((currentDays + 1).toString())
                                },
                                shape = RoundedCornerShape(20.dp),
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MediciTheme.colors.primaryContainer,
                                    contentColor = MediciTheme.colors.accessiblePrimaryAccent()
                                ),
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("medicine_form_${index}_duration_increment")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = stringResource(R.string.duration_increment)
                                )
                            }
                        }

                        if (isDurationInvalid) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.error_duration_required),
                                style = MaterialTheme.typography.labelMedium,
                                color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("medicine_form_${index}_error_duration")
                            )
                        }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // স্টক (Stock Quantity) stepper
                    Text(
                        text = stringResource(getStockLabelResId(medicine.type)),
                        style = MaterialTheme.typography.labelLarge,
                        color = MediciTheme.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledIconButton(
                            onClick = {
                                val currentStock = maxOf(0, medicine.stockCount)
                                onStockChanged(if (currentStock > 0) currentStock - 1 else 0)
                            },
                            shape = RoundedCornerShape(20.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MediciTheme.colors.primaryContainer,
                                contentColor = MediciTheme.colors.accessiblePrimaryAccent()
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("medicine_form_${index}_stock_decrement")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Remove,
                                contentDescription = stringResource(R.string.stock_decrement)
                            )
                        }

                        OutlinedTextField(
                            value = if (medicine.stockCount > 0) medicine.stockCount.toString() else "",
                            onValueChange = { input ->
                                val digits = input.filter { it.isDigit() }
                                onStockChanged(digits.toIntOrNull() ?: 0)
                            },
                            placeholder = {
                                Text(
                                    text = stringResource(getStockPlaceholderResId(medicine.type)),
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
                            shape = fieldShape,
                            colors = medicineOutlinedFieldColors(isError = false),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("medicine_form_${index}_stock_input")
                        )

                        FilledIconButton(
                            onClick = {
                                onStockChanged(maxOf(0, medicine.stockCount) + 1)
                            },
                            shape = RoundedCornerShape(20.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MediciTheme.colors.primaryContainer,
                                contentColor = MediciTheme.colors.accessiblePrimaryAccent()
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("medicine_form_${index}_stock_increment")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = stringResource(R.string.stock_increment)
                            )
                        }
                    }

                    val resolvedSchedules = remember(medicine.schedules, medicine.type) {
                        medicine.schedules.map { sched ->
                            val resolvedUnit = resolveScheduleDoseUnit(sched.doseUnit, medicine.type)
                            if (resolvedUnit == sched.doseUnit) sched else sched.copy(doseUnit = resolvedUnit)
                        }
                    }

                    val hasSingleDoseStockMismatch = !medicine.isAsNeeded &&
                        medicine.stockCount > 0 &&
                        resolvedSchedules.any { sched ->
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
                            isPieceLikeUnit && doseAmt != null && medicine.stockCount.toDouble() < doseAmt
                        }

                    if (hasSingleDoseStockMismatch) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.warning_stock_less_than_single_dose),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(start = 4.dp)
                                .testTag("medicine_form_${index}_stock_dose_mismatch_warning")
                        )
                    }

                    if (medicine.isOngoing) {
                        val parsedDosesWithUnits = resolvedSchedules.mapNotNull { sched ->
                            DoseAmountHelper.parseDoseAmount(sched.doseAmount)?.let { amount ->
                                amount to sched.doseUnit
                            }
                        }
                        val ongoingPlan = remember(
                            medicine.stockCount,
                            medicine.intervalDays,
                            parsedDosesWithUnits
                        ) {
                            OngoingStockCalculator.calculateForDoses(
                                stockCount = medicine.stockCount,
                                doses = parsedDosesWithUnits,
                                intervalDays = medicine.intervalDays
                            ).takeIf { it.isSchedulable }
                        }
                        if (ongoingPlan != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            val showEstimate = medicine.stockCount > 0 && ongoingPlan.estimatedDays > 0
                            val isSubDayPositive = medicine.stockCount > 0 && ongoingPlan.isBelowOneDayStock
                            val isWarningState = !showEstimate || ongoingPlan.isLowStock || isSubDayPositive
                            val accentColor = if (isWarningState) {
                                MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)
                            } else {
                                MediciTheme.colors.accessiblePrimaryAccent()
                            }
                            val containerColor = if (isWarningState) {
                                MediciTheme.colors.warning.copy(alpha = 0.10f)
                            } else {
                                MediciTheme.colors.primaryContainer.copy(alpha = 0.55f)
                            }
                            val borderColor = if (isWarningState) {
                                MediciTheme.colors.warning.copy(alpha = 0.35f)
                            } else {
                                MediciTheme.colors.accessiblePrimaryAccent().copy(alpha = 0.30f)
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
                                            modifier = Modifier.testTag("medicine_form_${index}_ongoing_stock_guidance")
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
                                                .testTag("medicine_form_${index}_ongoing_low_stock")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Total Medicine Calculation Summary & Stock Shortfall (never computed or shown when ongoing)
                    if (!medicine.isOngoing) {
                        val durationInt = parsedDuration ?: 0
                        val totalQuantityPair = computeTotalMedicineQuantity(
                            duration = durationInt,
                            interval = medicine.intervalDays,
                            schedules = resolvedSchedules
                        )
                        val calculatedSummary = computeTotalMedicineSummary(
                            duration = durationInt,
                            interval = medicine.intervalDays,
                            schedules = resolvedSchedules,
                            context = context
                        )

                        if (durationInt > 0 && calculatedSummary.isNotBlank()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        color = MediciTheme.colors.primaryContainer,
                                        shape = RoundedCornerShape(20.dp)
                                    )
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                                    .semantics(mergeDescendants = true) {}
                                    .testTag("medicine_form_${index}_total_summary")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Medication,
                                        contentDescription = null,
                                        tint = MediciTheme.colors.accessiblePrimaryAccent(),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = calculatedSummary,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MediciTheme.colors.accessiblePrimaryAccent(),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (medicine.stockCount > 0 && totalQuantityPair != null) {
                                val (totalQuantity, primaryUnit) = totalQuantityPair
                                if (matchesStockUnit(medicine.type, primaryUnit)) {
                                    val shortfallBd = BigDecimal.valueOf(totalQuantity)
                                        .subtract(BigDecimal.valueOf(medicine.stockCount.toLong()))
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
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = if (isPieceStockType(medicine.type)) {
                                                    stringResource(R.string.stock_shortfall, bengaliShortfall)
                                                } else {
                                                    stringResource(
                                                        R.string.stock_shortfall_with_unit,
                                                        bengaliShortfall,
                                                        stringResource(getStockUnitSuffixResId(medicine.type))
                                                    )
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .padding(start = 4.dp)
                                                    .testTag("medicine_form_${index}_stock_shortfall")
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // 8 & 9. অতিরিক্ত তথ্য (ঐচ্ছিক): নোট ও ছবি (প্রাথমিকভাবে সংকুচিত)
                    var isAdditionalInfoExpanded by rememberSaveable { mutableStateOf(false) }
                    val hasNote = medicine.note.isNotBlank()
                    val hasImage = !medicine.imagePath.isNullOrBlank()
                    val additionalInfoSummary = when {
                        hasNote && hasImage -> stringResource(R.string.additional_info_summary_note_and_photo)
                        hasNote -> stringResource(R.string.additional_info_summary_note_only)
                        hasImage -> stringResource(R.string.additional_info_summary_photo_only)
                        else -> stringResource(R.string.additional_info_summary_empty)
                    }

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
                                color = if (isAdditionalInfoExpanded || hasNote || hasImage) {
                                    MediciTheme.colors.primary.copy(alpha = 0.35f)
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
                                .testTag("medicine_form_${index}_additional_info_header"),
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
                                    color = if (hasNote || hasImage) {
                                        MediciTheme.colors.accessiblePrimaryAccent()
                                    } else {
                                        MediciTheme.colors.textSecondary
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("medicine_form_${index}_additional_info_summary")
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
                                    .testTag("medicine_form_${index}_additional_info_toggle")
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
                                    .testTag("medicine_form_${index}_additional_info_content")
                            ) {
                                HorizontalDivider(color = MediciTheme.colors.outlineVariant)
                                Spacer(modifier = Modifier.height(12.dp))

                                // নোট (Multiline Note)
                                FormSectionHeader(
                                    text = stringResource(R.string.section_header_note),
                                    modifier = Modifier.testTag("medicine_form_${index}_header_note")
                                )

                                Spacer(modifier = Modifier.height(6.dp))

                                OutlinedTextField(
                                    value = medicine.note,
                                    onValueChange = onNoteChanged,
                                    label = {
                                        Text(
                                            text = stringResource(R.string.field_notes),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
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
                                    shape = fieldShape,
                                    colors = medicineOutlinedFieldColors(isError = false),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("medicine_form_${index}_note_input")
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                // ওষুধের ছবি (ঐচ্ছিক)
                                FormSectionHeader(
                                    text = stringResource(R.string.field_medicine_image),
                                    modifier = Modifier.testTag("medicine_form_${index}_header_image")
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                val currentImagePath = medicine.imagePath
                                if (currentImagePath.isNullOrBlank()) {
                                    val outlineColor = MediciTheme.colors.outline
                                    val stroke = Stroke(
                                        width = 3f,
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 12f), 0f)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(110.dp)
                                            .clip(RoundedCornerShape(20.dp))
                                            .drawBehind {
                                                drawRoundRect(
                                                    color = outlineColor,
                                                    style = stroke,
                                                    cornerRadius = CornerRadius(20.dp.toPx())
                                                )
                                            }
                                            .clickable { imageLauncher.launch("image/*") }
                                            .testTag("medicine_form_${index}_upload_image_button"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.padding(horizontal = 16.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .background(
                                                        color = MediciTheme.colors.primaryContainer,
                                                        shape = CircleShape
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.AddPhotoAlternate,
                                                    contentDescription = stringResource(R.string.action_upload_image),
                                                    tint = MediciTheme.colors.accessiblePrimaryAccent(),
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                            Text(
                                                text = stringResource(R.string.action_upload_image),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Medium,
                                                color = MediciTheme.colors.accessiblePrimaryAccent(),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                } else {
                                    val imageFile = File(File(context.filesDir, "medicine_images"), currentImagePath)
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(150.dp)
                                                .clip(RoundedCornerShape(20.dp))
                                                .border(1.dp, MediciTheme.colors.outline, RoundedCornerShape(20.dp))
                                                .background(MediciTheme.colors.surface)
                                                .testTag("medicine_form_${index}_image_preview_box")
                                        ) {
                                            AsyncImage(
                                                model = imageFile,
                                                contentDescription = stringResource(R.string.medicine_image_preview),
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .testTag("medicine_form_${index}_image_preview"),
                                                contentScale = ContentScale.Crop
                                            )
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = { imageLauncher.launch("image/*") },
                                                shape = RoundedCornerShape(20.dp),
                                                border = BorderStroke(1.dp, MediciTheme.colors.accessiblePrimaryAccent()),
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    contentColor = MediciTheme.colors.accessiblePrimaryAccent()
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("medicine_form_${index}_replace_image_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.AddPhotoAlternate,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = stringResource(R.string.action_replace_photo),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }

                                            OutlinedButton(
                                                onClick = { onImagePathChanged(null) },
                                                shape = RoundedCornerShape(20.dp),
                                                border = BorderStroke(1.dp, MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)),
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    contentColor = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("medicine_form_${index}_remove_image_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Close,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = stringResource(R.string.action_remove_photo),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val editingSchedule = activeTimePickerSlot?.let { slot ->
        medicine.schedules.firstOrNull { it.slot == slot }
    }
    if (editingSchedule != null) {
        val parts = editingSchedule.time.split(":")
        val hour = parts.getOrNull(0)?.toIntOrNull() ?: 8
        val minute = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val slotWindow = if (editingSchedule.slot != DoseSlot.CUSTOM) {
            slotWindowTimes(editingSchedule.slot)
        } else {
            null
        }
        AccessibleTimeInputDialog(
            initialHour = hour,
            initialMinute = minute,
            is24Hour = is24Hour,
            minTime = slotWindow?.first,
            maxTime = slotWindow?.second,
            slotLabel = if (slotWindow != null) stringResource(getDoseSlotResId(editingSchedule.slot)) else null,
            onConfirm = { h, m ->
                val formatted = String.format(Locale.US, "%02d:%02d", h, m)
                onSlotTimeChanged(editingSchedule.slot, formatted)
                activeTimePickerSlot = null
            },
            onDismiss = { activeTimePickerSlot = null }
        )
    }

    if (showCustomIntervalDialog) {
        CustomIntervalDialog(
            index = index,
            medicineType = medicine.type,
            initialInput = customIntervalInitial,
            onDismiss = { showCustomIntervalDialog = false },
            onConfirm = { parsed ->
                onIntervalChanged(parsed)
                showCustomIntervalDialog = false
            }
        )
    }
}

@Composable
fun MedicineFormCardHeader(
    index: Int,
    medicine: DraftMedicine,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    tagPrefix: String = "medicine_form_card"
) {
    val cardTitle = stringResource(
        R.string.card2_medicine_default_name,
        toBengaliDigits((index + 1).toString())
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onToggleExpand)
            .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
            .testTag("${tagPrefix}_header_$index"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(
                    color = MediciTheme.colors.primaryContainer,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Medication,
                contentDescription = null,
                tint = MediciTheme.colors.accessiblePrimaryAccent(),
                modifier = Modifier.size(20.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = cardTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MediciTheme.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .testTag("${tagPrefix}_title_$index")
                )
                if (!isExpanded && medicine.isAsNeeded) {
                    Box(
                        modifier = Modifier
                            .background(
                                color = MediciTheme.colors.primaryContainer,
                                shape = RoundedCornerShape(20.dp)
                            )
                            .border(
                                width = 1.dp,
                                color = MediciTheme.colors.accessiblePrimaryAccent().copy(alpha = 0.3f),
                                shape = RoundedCornerShape(20.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                            .semantics(mergeDescendants = true) {}
                            .testTag("${tagPrefix}_as_needed_badge_$index")
                    ) {
                        Text(
                            text = stringResource(R.string.as_needed_badge),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MediciTheme.colors.accessiblePrimaryAccent(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (medicine.name.isNotBlank()) {
                Text(
                    text = medicine.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = MediciTheme.colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("${tagPrefix}_subtitle_$index")
                )
            }
        }

        IconButton(
            onClick = onToggleExpand,
            modifier = Modifier
                .size(48.dp)
                .testTag("${tagPrefix}_toggle_$index")
        ) {
            Icon(
                imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = stringResource(
                    if (isExpanded) R.string.medicine_card_collapse_desc
                    else R.string.medicine_card_expand_desc
                ),
                tint = MediciTheme.colors.accessiblePrimaryAccent()
            )
        }

        IconButton(
            onClick = onDelete,
            modifier = Modifier
                .size(48.dp)
                .testTag("${tagPrefix}_delete_$index")
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.card2_delete_medicine_desc),
                tint = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)
            )
        }
    }
}

internal fun parseValidCustomInterval(input: String): Int? {
    val trimmed = DoseAmountHelper.normalizeDigits(input).trim()
    if (trimmed.isEmpty() || !trimmed.all { ch -> ch in '0'..'9' }) return null
    val parsed = trimmed.toIntOrNull() ?: return null
    return parsed.takeIf { it >= 1 }
}

@Composable
internal fun CustomIntervalDialog(
    index: Int,
    medicineType: MedicineType?,
    initialInput: String,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val fieldShape = RoundedCornerShape(16.dp)
    var localInput by remember(initialInput) { mutableStateOf(initialInput) }
    val parsedInterval = parseValidCustomInterval(localInput)
    val isInputValid = parsedInterval != null
    val showFieldError = localInput.isNotEmpty() && !isInputValid

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ApplyModalWindowBlurBehind()
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 400.dp)
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MediciTheme.colors.card
            ),
            border = BorderStroke(1.dp, MediciTheme.colors.outlineVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.interval_custom_dialog_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MediciTheme.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("medicine_form_${index}_custom_interval_title")
                    )

                    Text(
                        text = stringResource(getCustomIntervalDialogHelperResId(medicineType)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MediciTheme.colors.textSecondary,
                        modifier = Modifier.testTag("medicine_form_${index}_custom_interval_helper")
                    )

                    Text(
                        text = stringResource(R.string.interval_custom_dialog_rule_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MediciTheme.colors.textSecondary,
                        modifier = Modifier.testTag("medicine_form_${index}_custom_interval_hint")
                    )
                }

                OutlinedTextField(
                    value = localInput,
                    onValueChange = { localInput = DoseAmountHelper.normalizeDigits(it) },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.interval_custom_placeholder),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    isError = showFieldError,
                    shape = fieldShape,
                    colors = medicineOutlinedFieldColors(isError = showFieldError),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("medicine_form_${index}_custom_interval_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, MediciTheme.colors.outline),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MediciTheme.colors.textSecondary
                        ),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("medicine_form_${index}_custom_interval_cancel")
                    ) {
                        Text(
                            text = stringResource(R.string.interval_custom_cancel),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = {
                            if (parsedInterval != null) {
                                onConfirm(parsedInterval)
                            }
                        },
                        enabled = isInputValid,
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MediciTheme.colors.actionButtonFill,
                            contentColor = MediciTheme.colors.onActionButtonFill
                        ),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("medicine_form_${index}_custom_interval_confirm")
                    ) {
                        Text(
                            text = stringResource(R.string.interval_custom_confirm),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FormSectionHeader(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MediciTheme.colors.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

@Composable
private fun medicineOutlinedFieldColors(isError: Boolean) = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MediciTheme.colors.accessiblePrimaryAccent(),
    unfocusedBorderColor = if (isError) {
        MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)
    } else {
        MediciTheme.colors.outline
    },
    errorBorderColor = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
    errorLabelColor = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
    focusedTextColor = MediciTheme.colors.textPrimary,
    unfocusedTextColor = MediciTheme.colors.textPrimary,
    focusedLabelColor = MediciTheme.colors.accessiblePrimaryAccent(),
    unfocusedLabelColor = MediciTheme.colors.textSecondary,
    focusedContainerColor = MediciTheme.colors.surface,
    unfocusedContainerColor = MediciTheme.colors.surface
)

@Composable
private fun medicineFilterChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = MediciTheme.colors.primaryContainer,
    selectedLabelColor = MediciTheme.colors.accessiblePrimaryAccent(),
    containerColor = MediciTheme.colors.surface,
    labelColor = MediciTheme.colors.textPrimary
)

@Composable
private fun medicineFilterChipBorder(isSelected: Boolean) = FilterChipDefaults.filterChipBorder(
    enabled = true,
    selected = isSelected,
    borderColor = MediciTheme.colors.outline,
    selectedBorderColor = MediciTheme.colors.accessiblePrimaryAccent(),
    borderWidth = 1.dp,
    selectedBorderWidth = 1.5.dp
)
