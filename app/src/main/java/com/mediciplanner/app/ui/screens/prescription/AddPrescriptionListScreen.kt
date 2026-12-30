package com.mediciplanner.app.ui.screens.prescription

import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.scrollBy
import androidx.compose.ui.semantics.semantics
import com.mediciplanner.app.ui.screens.patient.ActivePatientLabel
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mediciplanner.app.R
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.core.theme.accessiblePrimaryAccent
import com.mediciplanner.app.core.theme.accessiblePrimaryAccentOnContainer
import com.mediciplanner.app.core.theme.accessibleSemanticAccent
import com.mediciplanner.app.core.util.DoseAmountHelper
import com.mediciplanner.app.core.util.UnitHelper
import com.mediciplanner.app.core.util.slotWindowTimes
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.preferences.ThemePreferences
import com.mediciplanner.app.ui.components.AccessibleTimeInputDialog
import com.mediciplanner.app.ui.components.DropdownFocusScrimOverlay
import com.mediciplanner.app.ui.components.LocalDropdownFocusScrim
import com.mediciplanner.app.ui.components.verticalScrollbar
import com.mediciplanner.app.ui.screens.home.toBengaliDigits
import com.mediciplanner.app.ui.screens.prescription.components.Card1BaseInfo
import com.mediciplanner.app.ui.screens.prescription.components.CreatePrescriptionStep
import com.mediciplanner.app.ui.screens.prescription.components.CreatePrescriptionUploadStep
import com.mediciplanner.app.ui.screens.prescription.components.ManualPrescriptionDetailsDialog
import com.mediciplanner.app.ui.screens.prescription.components.CustomIntervalDialog
import com.mediciplanner.app.ui.screens.prescription.components.MedicineFormCard
import com.mediciplanner.app.ui.screens.prescription.components.MedicineFormCardHeader
import com.mediciplanner.app.ui.screens.prescription.components.PrescriptionDetailsSummaryCard
import com.mediciplanner.app.ui.screens.prescription.components.ValidationFieldJumpRequest
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun AddPrescriptionListScreen(
    viewModel: PrescriptionCarouselViewModel,
    onDismiss: () -> Unit,
    medicineId: String? = null,
    prescriptionId: String? = null,
    modifier: Modifier = Modifier,
    onValidationIssueJump: ((PrescriptionValidationIssue) -> Unit)? = null
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val draftPrescription by viewModel.draftPrescription.collectAsStateWithLifecycle()
    val selectedMedicineIndex by viewModel.selectedMedicineIndex.collectAsStateWithLifecycle()
    val editingPrescriptionId by viewModel.editingPrescriptionId.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val saveError by viewModel.saveError.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val extractedText by viewModel.extractedText.collectAsStateWithLifecycle()
    val parsedMedicines by viewModel.parsedMedicines.collectAsStateWithLifecycle()
    val isScanningOcr by viewModel.isScanningOcr.collectAsStateWithLifecycle()
    val showOcrReview by viewModel.showOcrReview.collectAsStateWithLifecycle()
    val reviewMedicines by viewModel.reviewMedicines.collectAsStateWithLifecycle()
    val ocrReviewErrorRes by viewModel.ocrReviewErrorRes.collectAsStateWithLifecycle()
    val pendingOcrImageUri by viewModel.pendingOcrImageUri.collectAsStateWithLifecycle()
    val ocrNotScannableScrollEvent by viewModel.ocrNotScannableScrollEvent.collectAsStateWithLifecycle()

    val saveMode by viewModel.saveMode.collectAsStateWithLifecycle()
    val timeFormat by viewModel.timeFormat.collectAsStateWithLifecycle()
    val is24Hour = timeFormat == ThemePreferences.TIME_FORMAT_24H

    val isEditMode = editingPrescriptionId != null ||
        prescriptionId != null ||
        medicineId != null ||
        saveMode != PrescriptionSaveType.SAVE_NEW

    var createStep by rememberSaveable {
        mutableStateOf(
            if (isEditMode || draftPrescription.medicines.isNotEmpty()) {
                CreatePrescriptionStep.MEDICINES
            } else {
                CreatePrescriptionStep.UPLOAD
            }
        )
    }
    var showManualDetailsPopup by rememberSaveable { mutableStateOf(false) }

    var showDateError by remember { mutableStateOf(false) }
    var showFormErrors by remember { mutableStateOf(false) }
    var isChecklistExpanded by rememberSaveable { mutableStateOf(false) }
    var lastJumpedIssueId by rememberSaveable { mutableStateOf<String?>(null) }
    var timePickerTarget by remember { mutableStateOf<Pair<Int, DoseSlot>?>(null) }
    var customIntervalTargetIndex by remember { mutableStateOf<Int?>(null) }
    var expandedMedicineDraftId by rememberSaveable { mutableStateOf<String?>(null) }
    var lastAutoSelectedDraftId by rememberSaveable { mutableStateOf<String?>(null) }
    var jumpCounter by remember { mutableLongStateOf(0L) }
    var activeCardJump by remember { mutableStateOf<Pair<String, ValidationFieldJumpRequest>?>(null) }
    var activeScreenJump by remember { mutableStateOf<Pair<Long, PrescriptionValidationTarget>?>(null) }
    val baseInfoDateRequester = remember { BringIntoViewRequester() }
    val emptyMedicinesRequester = remember { BringIntoViewRequester() }

    val validationGroups by remember {
        derivedStateOf {
            if (showFormErrors) {
                validatePrescriptionDraftGrouped(draftPrescription, context)
            } else {
                emptyList()
            }
        }
    }
    val validationIssues by remember {
        derivedStateOf {
            validationGroups.flatMap { it.issues }
        }
    }

    LaunchedEffect(draftPrescription.date) {
        if (!draftPrescription.date.isNullOrBlank()) {
            showDateError = false
        }
    }

    LaunchedEffect(showFormErrors, validationIssues.size) {
        if (showFormErrors && validationIssues.isEmpty()) {
            showFormErrors = false
            showDateError = false
            isChecklistExpanded = false
            lastJumpedIssueId = null
            activeCardJump = null
            activeScreenJump = null
        }
    }

    LaunchedEffect(activeScreenJump) {
        val (token, target) = activeScreenJump ?: return@LaunchedEffect
        when (target) {
            is PrescriptionValidationTarget.PrescriptionDate -> {
                listState.animateScrollToItem(0)
                withFrameNanos { }
                baseInfoDateRequester.bringIntoView()
                if (activeScreenJump?.first == token) {
                    activeScreenJump = null
                }
            }
            is PrescriptionValidationTarget.EmptyMedicines -> {
                listState.animateScrollToItem(2)
                withFrameNanos { }
                emptyMedicinesRequester.bringIntoView()
                if (activeScreenJump?.first == token) {
                    activeScreenJump = null
                }
            }
            is PrescriptionValidationTarget.MedicineField -> {
                val lazyIndex = target.medicineIndex + 2
                val isItemVisible = listState.layoutInfo.visibleItemsInfo.any { it.index == lazyIndex }
                if (!isItemVisible) {
                    listState.animateScrollToItem(lazyIndex)
                    withFrameNanos { }
                }
                if (activeScreenJump?.first == token) {
                    activeScreenJump = null
                }
            }
        }
    }

    val handleChecklistIssueJump: (PrescriptionValidationIssue) -> Unit = { issue ->
        lastJumpedIssueId = issue.id
        val nextToken = ++jumpCounter
        // Clear any stale focus before switching card/slot or scrolling to a non-text target;
        // text field targets (NAME, SLOT_DOSE_AMOUNT, DURATION) safely re-request focus after BringIntoView.
        focusManager.clearFocus()
        when (val target = issue.target) {
            is PrescriptionValidationTarget.PrescriptionDate -> {
                activeCardJump = null
                activeScreenJump = nextToken to target
            }
            is PrescriptionValidationTarget.EmptyMedicines -> {
                activeCardJump = null
                activeScreenJump = nextToken to target
            }
            is PrescriptionValidationTarget.MedicineField -> {
                val medicines = viewModel.draftPrescription.value.medicines
                val resolvedIndex = medicines.indexOfFirst { it.draftId == target.draftId }
                    .takeIf { it >= 0 }
                    ?: target.medicineIndex.takeIf { it in medicines.indices }
                    ?: -1
                val targetMed = medicines.getOrNull(resolvedIndex)
                if (targetMed != null && resolvedIndex >= 0) {
                    val waitForCardExpand = expandedMedicineDraftId != targetMed.draftId
                    val isCommonField = target.field in setOf(
                        MedicineErrorField.COMMON_DOSE_AMOUNT,
                        MedicineErrorField.COMMON_DOSE_UNIT,
                        MedicineErrorField.COMMON_FOOD_RULE
                    )
                    val resolvedSlot = if (isCommonField) null else target.slot
                    val waitForSlotExpand = resolvedSlot != null &&
                        targetMed.schedules.firstOrNull { it.slot == resolvedSlot }?.isExpanded != true
                    expandedMedicineDraftId = targetMed.draftId
                    lastAutoSelectedDraftId = targetMed.draftId
                    if (resolvedSlot != null) {
                        viewModel.expandSlotAt(resolvedIndex, resolvedSlot)
                    }
                    activeScreenJump = nextToken to target.copy(
                        draftId = targetMed.draftId,
                        medicineIndex = resolvedIndex,
                        slot = resolvedSlot
                    )
                    activeCardJump = targetMed.draftId to ValidationFieldJumpRequest(
                        token = nextToken,
                        field = target.field,
                        slot = resolvedSlot,
                        waitForCardExpand = waitForCardExpand,
                        waitForSlotExpand = waitForSlotExpand
                    )
                }
            }
        }
        onValidationIssueJump?.invoke(issue)
    }
    val handleNextValidationIssue: () -> Unit = {
        if (validationIssues.isNotEmpty()) {
            val currentIdx = lastJumpedIssueId?.let { lastId ->
                validationIssues.indexOfFirst { it.id == lastId }
            } ?: -1
            val nextIdx = if (currentIdx >= 0) (currentIdx + 1) % validationIssues.size else 0
            handleChecklistIssueJump(validationIssues[nextIdx])
        }
    }

    BackHandler(enabled = !showOcrReview) {
        if (!isEditMode && createStep == CreatePrescriptionStep.MEDICINES) {
            createStep = CreatePrescriptionStep.UPLOAD
        } else {
            onDismiss()
        }
    }

    LaunchedEffect(medicineId, prescriptionId) {
        if (medicineId != null && viewModel.editingMedicineId.value != medicineId) {
            viewModel.loadMedicineForEdit(medicineId)
        } else if (medicineId == null && prescriptionId != null && viewModel.editingPrescriptionId.value != prescriptionId) {
            viewModel.loadPrescriptionByIdForEditing(prescriptionId)
        }
    }

    LaunchedEffect(selectedMedicineIndex, draftPrescription.medicines) {
        val sel = selectedMedicineIndex
        val selectedDraftId = sel?.let { draftPrescription.medicines.getOrNull(it)?.draftId }
        if (selectedDraftId == null) {
            if (draftPrescription.medicines.isEmpty()) {
                expandedMedicineDraftId = null
                lastAutoSelectedDraftId = null
            }
        } else if (selectedDraftId != lastAutoSelectedDraftId) {
            expandedMedicineDraftId = selectedDraftId
            lastAutoSelectedDraftId = selectedDraftId
        }
    }

    LaunchedEffect(Unit) {
        viewModel.clearErrorMessage()
    }

    LaunchedEffect(toastMessage) {
        toastMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearToastMessage()
        }
    }

    if (showOcrReview) {
        OcrReviewScreen(
            imageUri = pendingOcrImageUri,
            medicines = reviewMedicines,
            onUpdateMedicine = { index, name, dose, foodRule ->
                viewModel.updateReviewMedicine(index, name, dose, foodRule)
            },
            onUpdateAsNeeded = { index, isAsNeeded ->
                viewModel.updateReviewMedicineAsNeeded(index, isAsNeeded)
            },
            onUpdateCustomTime = { index, customTime ->
                viewModel.updateReviewMedicineCustomTime(index, customTime)
            },
            onDeleteMedicine = { index ->
                viewModel.removeReviewMedicine(index)
            },
            onAddNewMedicine = {
                viewModel.addEmptyReviewMedicine()
            },
            onAddAll = {
                val prevCount = viewModel.draftPrescription.value.medicines.size
                viewModel.confirmAddAllReviewedMedicines {
                    val meds = viewModel.draftPrescription.value.medicines
                    val targetIndex = viewModel.selectedMedicineIndex.value ?: prevCount
                    val firstNewMed = meds.getOrNull(targetIndex)
                    if (firstNewMed != null) {
                        focusManager.clearFocus()
                        expandedMedicineDraftId = firstNewMed.draftId
                        lastAutoSelectedDraftId = firstNewMed.draftId
                    }
                    if (!isEditMode) {
                        createStep = CreatePrescriptionStep.MEDICINES
                    }
                    if (meds.size > prevCount && targetIndex in meds.indices) {
                        scope.launch {
                            listState.animateScrollToItem(targetIndex + 2)
                        }
                    }
                }
            },
            onCancel = {
                viewModel.cancelOcrReview()
            },
            errorResId = ocrReviewErrorRes,
            is24Hour = is24Hour,
            modifier = modifier
        )
        return
    }

    if (!isEditMode && showManualDetailsPopup) {
        ManualPrescriptionDetailsDialog(
            draftPrescription = draftPrescription,
            onDateChanged = {
                showDateError = false
                viewModel.updateDate(it)
            },
            onDoctorNameChanged = { viewModel.updateDoctorName(it) },
            onLocationChanged = { viewModel.updateLocation(it) },
            onContinue = {
                showDateError = false
                showManualDetailsPopup = false
                createStep = CreatePrescriptionStep.MEDICINES
            },
            onDismiss = { showManualDetailsPopup = false }
        )
    }

    if (!isEditMode && createStep == CreatePrescriptionStep.UPLOAD) {
        CreatePrescriptionUploadStep(
            draftPrescription = draftPrescription,
            extractedText = extractedText,
            parsedMedicines = parsedMedicines,
            isScanningOcr = isScanningOcr,
            errorMessage = errorMessage ?: saveError,
            onImagesAdded = { paths -> viewModel.addPrescriptionImagePaths(paths) },
            onImageRemoved = { path -> viewModel.removePrescriptionImagePath(path) },
            onScanPrescriptionImage = { uri -> viewModel.processOcrImage(uri) },
            onScanPrescriptionImages = { uris -> viewModel.processOcrImages(uris) },
            onOpenOcrReview = {
                viewModel.parseMedicinesFromExtractedText()
                viewModel.openOcrReview()
            },
            onAddParsedMedicine = { parsed ->
                viewModel.addParsedMedicineToDraft(parsed)
                val addedMed = viewModel.draftPrescription.value.medicines.lastOrNull()
                if (addedMed != null) {
                    focusManager.clearFocus()
                    expandedMedicineDraftId = addedMed.draftId
                    lastAutoSelectedDraftId = addedMed.draftId
                }
                createStep = CreatePrescriptionStep.MEDICINES
            },
            onCreateManuallyClick = {
                viewModel.clearErrorMessage()
                showManualDetailsPopup = true
            },
            onRetryUploadClick = {
                viewModel.clearErrorMessage()
            },
            onDismiss = onDismiss,
            scrollToNotScannableTrigger = ocrNotScannableScrollEvent,
            onNotScannableScrolled = { viewModel.consumeOcrNotScannableScrollEvent() },
            modifier = modifier.testTag("add_prescription_list_screen")
        )
        return
    }

    val activeTimeTarget = timePickerTarget
    if (activeTimeTarget != null) {
        val (targetIdx, targetSlot) = activeTimeTarget
        val targetMedicine = draftPrescription.medicines.getOrNull(targetIdx)
        val targetSchedule = targetMedicine?.schedules?.firstOrNull { it.slot == targetSlot }
        if (targetSchedule != null) {
            val parts = targetSchedule.time.split(":")
            val hour = parts.getOrNull(0)?.toIntOrNull() ?: 8
            val minute = parts.getOrNull(1)?.toIntOrNull() ?: 0
            val slotWindow = if (targetSlot != DoseSlot.CUSTOM) {
                slotWindowTimes(targetSlot)
            } else {
                null
            }
            AccessibleTimeInputDialog(
                initialHour = hour,
                initialMinute = minute,
                is24Hour = is24Hour,
                minTime = slotWindow?.first,
                maxTime = slotWindow?.second,
                slotLabel = if (slotWindow != null) stringResource(getDoseSlotResId(targetSlot)) else null,
                onConfirm = { h, m ->
                    val formatted = String.format(Locale.US, "%02d:%02d", h, m)
                    viewModel.updateScheduleTimeAt(targetIdx, targetSlot, formatted)
                    timePickerTarget = null
                },
                onDismiss = { timePickerTarget = null }
            )
        } else {
            timePickerTarget = null
        }
    }

    val activeIntervalIdx = customIntervalTargetIndex
    if (activeIntervalIdx != null) {
        val targetMedicine = draftPrescription.medicines.getOrNull(activeIntervalIdx)
        if (targetMedicine != null) {
            val currentInterval = maxOf(1, targetMedicine.intervalDays)
            val initialInput = if (currentInterval >= 3) currentInterval.toString() else ""
            CustomIntervalDialog(
                index = activeIntervalIdx,
                medicineType = targetMedicine.type,
                initialInput = initialInput,
                onDismiss = { customIntervalTargetIndex = null },
                onConfirm = { parsed ->
                    viewModel.updateIntervalDaysAt(activeIntervalIdx, parsed)
                    customIntervalTargetIndex = null
                }
            )
        } else {
            customIntervalTargetIndex = null
        }
    }

    val expandedIndex = remember(draftPrescription.medicines, expandedMedicineDraftId) {
        expandedMedicineDraftId?.let { id ->
            draftPrescription.medicines.indexOfFirst { it.draftId == id }.takeIf { it >= 0 }
        }
    }
    val expandedMedicine = expandedIndex?.let { draftPrescription.medicines.getOrNull(it) }
    var pinnedHeaderHeightPx by remember { mutableIntStateOf(0) }
    val pinnedHeaderTranslationY by remember(expandedIndex, pinnedHeaderHeightPx) {
        derivedStateOf {
            val idx = expandedIndex ?: return@derivedStateOf null
            val targetLazyIndex = idx + 2
            val layoutInfo = listState.layoutInfo
            val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetLazyIndex }
                ?: return@derivedStateOf null
            val visualOffset = itemInfo.offset - layoutInfo.viewportStartOffset
            val remainingHeight = visualOffset + itemInfo.size
            if (visualOffset < 0 && remainingHeight > 0) {
                if (pinnedHeaderHeightPx > 0 && remainingHeight < pinnedHeaderHeightPx) {
                    (remainingHeight - pinnedHeaderHeightPx).toFloat()
                } else {
                    0f
                }
            } else {
                null
            }
        }
    }
    val isListScrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
        }
    }
    val isPinnedHeaderVisible = pinnedHeaderTranslationY != null
    val isHeaderElevated = isListScrolled || isPinnedHeaderVisible
    val pageHeaderShadowElevation by animateDpAsState(
        targetValue = if (isHeaderElevated) 8.dp else 2.dp,
        label = "add_prescription_header_shadow_elevation"
    )

    var activeDropdownCount by remember { mutableIntStateOf(0) }
    val onDropdownFocusScrimChange = remember {
        { opened: Boolean ->
            activeDropdownCount = (activeDropdownCount + if (opened) 1 else -1).coerceAtLeast(0)
        }
    }

    CompositionLocalProvider(LocalDropdownFocusScrim provides onDropdownFocusScrimChange) {
    Box(modifier = modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MediciTheme.colors.surface)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .pointerInput(Unit) {
                detectTapGestures(onTap = { focusManager.clearFocus() })
            }
            .testTag("add_prescription_list_screen")
    ) {
        // Fixed Top Bar: Close (X) icon, Title "প্রেস্ক্রিপশন তৈরি করুন", optional Edit badge
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MediciTheme.colors.surface,
            shadowElevation = pageHeaderShadowElevation
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isEditMode) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("add_prescription_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.add_prescription_close_desc),
                                tint = MediciTheme.colors.textPrimary
                            )
                        }
                    } else {
                        IconButton(
                            onClick = { createStep = CreatePrescriptionStep.UPLOAD },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("create_prescription_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.create_prescription_back_desc),
                                tint = MediciTheme.colors.textPrimary
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.add_prescription_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MediciTheme.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("add_prescription_title")
                    )

                    if (isEditMode) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MediciTheme.colors.warning.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning)),
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .testTag("add_prescription_edit_badge")
                        ) {
                            Text(
                                text = stringResource(R.string.carousel_edit_mode_badge),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MediciTheme.colors.accessibleSemanticAccent(MediciTheme.colors.warning),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    } else {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("add_prescription_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.add_prescription_close_desc),
                                tint = MediciTheme.colors.textPrimary
                            )
                        }
                    }
                }

                ActivePatientLabel(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                )
                if (isHeaderElevated) {
                    HorizontalDivider(color = MediciTheme.colors.outlineVariant)
                }
            }
        }

        AnimatedVisibility(
            visible = showFormErrors && validationIssues.isNotEmpty(),
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            ValidationErrorChecklistBanner(
                groups = validationGroups,
                issues = validationIssues,
                isExpanded = isChecklistExpanded,
                onToggleExpand = { isChecklistExpanded = !isChecklistExpanded },
                onNextClick = handleNextValidationIssue,
                onIssueClick = handleChecklistIssueJump
            )
        }

        val activeError = errorMessage ?: saveError
        if (activeError != null) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("add_prescription_error_banner")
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
                        contentDescription = activeError,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = activeError,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Scrollable Content: Card1BaseInfo (Date/Doctor/Location + Photos & Scan OCR) + Expandable Medicine Cards
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clipToBounds()
        ) {
            val hasOcrOrImages = extractedText.isNotBlank() ||
                parsedMedicines.isNotEmpty() ||
                draftPrescription.prescriptionImagePaths.isNotEmpty() ||
                isScanningOcr
            val baseCardHeight = if (hasOcrOrImages) {
                minOf(620.dp, (maxHeight * 0.92f).coerceAtLeast(420.dp))
            } else {
                minOf(460.dp, (maxHeight * 0.85f).coerceAtLeast(360.dp))
            }

            val pinnedBringIntoViewSpec = remember {
                object : BringIntoViewSpec {
                    override fun calculateScrollDistance(
                        offset: Float,
                        size: Float,
                        containerSize: Float
                    ): Float {
                        val leadingEdge = if (pinnedHeaderTranslationY != null && pinnedHeaderHeightPx > 0) {
                            pinnedHeaderHeightPx.toFloat()
                        } else {
                            0f
                        }
                        val trailingEdge = offset + size
                        return when {
                            offset >= leadingEdge && trailingEdge <= containerSize -> 0f
                            offset < leadingEdge && trailingEdge > containerSize -> 0f
                            offset < leadingEdge -> offset - leadingEdge
                            else -> minOf(trailingEdge - containerSize, (offset - leadingEdge).coerceAtLeast(0f))
                        }
                    }
                }
            }

            CompositionLocalProvider(LocalBringIntoViewSpec provides pinnedBringIntoViewSpec) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .semantics {
                        scrollBy { _, y ->
                            val currentOffset = expandedIndex?.let { idx ->
                                val layoutInfo = listState.layoutInfo
                                layoutInfo.visibleItemsInfo
                                    .firstOrNull { it.index == idx + 2 }
                                    ?.let { it.offset - layoutInfo.viewportStartOffset }
                            }
                            val adjustedY = if (
                                y < 0f &&
                                pinnedHeaderTranslationY != null &&
                                pinnedHeaderHeightPx > 0 &&
                                currentOffset != null &&
                                (currentOffset - y) < 0f
                            ) {
                                y - pinnedHeaderHeightPx.toFloat()
                            } else {
                                y
                            }
                            scope.launch {
                                listState.animateScrollBy(adjustedY)
                            }
                            true
                        }
                    }
                    .testTag("add_prescription_lazy_column"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Prescription Base Info Section
                item(key = "prescription_base_info") {
                    if (isEditMode) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(baseCardHeight)
                                .bringIntoViewRequester(baseInfoDateRequester)
                                .testTag("add_prescription_base_info_card")
                        ) {
                            Card1BaseInfo(
                                draftPrescription = draftPrescription,
                                onDateChanged = {
                                    showDateError = false
                                    viewModel.updateDate(it)
                                },
                                onDoctorNameChanged = { viewModel.updateDoctorName(it) },
                                onLocationChanged = { viewModel.updateLocation(it) },
                                onImagesAdded = { paths ->
                                    viewModel.addPrescriptionImagePaths(paths)
                                    if (paths.isNotEmpty()) {
                                        Handler(Looper.getMainLooper()).post {
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.msg_image_added_removed),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                },
                                onImageRemoved = { path ->
                                    viewModel.removePrescriptionImagePath(path)
                                    Handler(Looper.getMainLooper()).post {
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.msg_image_added_removed),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                onScanPrescriptionImage = { uri ->
                                    viewModel.processOcrImage(uri)
                                },
                                onScanPrescriptionImages = { uris ->
                                    viewModel.processOcrImages(uris)
                                },
                                extractedText = extractedText,
                                parsedMedicines = parsedMedicines,
                                isScanningOcr = isScanningOcr,
                                onAddMedicineFromText = {
                                    viewModel.parseMedicinesFromExtractedText()
                                    viewModel.openOcrReview()
                                },
                                onAddParsedMedicine = { parsed ->
                                    viewModel.addParsedMedicineToDraft(parsed)
                                    val meds = viewModel.draftPrescription.value.medicines
                                    val addedIdx = meds.lastIndex
                                    val addedMed = meds.getOrNull(addedIdx)
                                    if (addedMed != null) {
                                        focusManager.clearFocus()
                                        expandedMedicineDraftId = addedMed.draftId
                                        lastAutoSelectedDraftId = addedMed.draftId
                                        scope.launch {
                                            listState.animateScrollToItem(addedIdx + 2)
                                        }
                                    }
                                },
                                showError = showDateError || showFormErrors
                            )
                        }
                    } else {
                        PrescriptionDetailsSummaryCard(
                            draftPrescription = draftPrescription,
                            showDateError = showDateError || (showFormErrors && draftPrescription.date.isNullOrBlank()),
                            onEditDetailsClick = { showManualDetailsPopup = true },
                            modifier = Modifier.bringIntoViewRequester(baseInfoDateRequester)
                        )
                    }
                }

            // Section Header for Medicines List
            item(key = "medicines_section_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.add_prescription_medicines_header),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MediciTheme.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MediciTheme.colors.primaryContainer
                    ) {
                        Text(
                            text = stringResource(
                                R.string.prescription_medicines_count,
                                toBengaliDigits(draftPrescription.medicines.size.toString())
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MediciTheme.colors.accessiblePrimaryAccentOnContainer(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("add_prescription_medicines_count_badge")
                        )
                    }
                }
            }

            if (draftPrescription.medicines.isEmpty()) {
                item(key = "empty_medicines_hint") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .bringIntoViewRequester(emptyMedicinesRequester),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("add_prescription_empty_medicines_card"),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MediciTheme.colors.card
                            ),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (showFormErrors) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MediciTheme.colors.outlineVariant
                                }
                            )
                        ) {
                            Text(
                                text = stringResource(R.string.add_prescription_empty_medicines_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MediciTheme.colors.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                            )
                        }

                        if (showFormErrors) {
                            Text(
                                text = stringResource(R.string.error_at_least_one_medicine),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .padding(start = 4.dp)
                                    .testTag("error_at_least_one_medicine")
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = draftPrescription.medicines,
                    key = { _, med -> med.draftId }
                ) { index, medicine ->
                    val isExpanded = expandedMedicineDraftId == medicine.draftId
                    MedicineFormCard(
                        index = index,
                        medicine = medicine,
                        isExpanded = isExpanded,
                        onToggleExpand = {
                            focusManager.clearFocus()
                            expandedMedicineDraftId = if (isExpanded) {
                                null
                            } else {
                                medicine.draftId
                            }
                        },
                        onDelete = {
                            focusManager.clearFocus()
                            if (expandedMedicineDraftId == medicine.draftId) {
                                expandedMedicineDraftId = null
                            }
                            viewModel.removeDraftMedicineAt(index)
                            if (activeCardJump?.first == medicine.draftId) {
                                activeCardJump = null
                            }
                            if ((activeScreenJump?.second as? PrescriptionValidationTarget.MedicineField)?.draftId == medicine.draftId) {
                                activeScreenJump = null
                            }
                            val nextSel = viewModel.selectedMedicineIndex.value
                            lastAutoSelectedDraftId = nextSel?.let {
                                viewModel.draftPrescription.value.medicines.getOrNull(it)?.draftId
                            }
                        },
                        onNameChanged = { viewModel.updateMedicineNameAt(index, it) },
                        onTypeChanged = { viewModel.updateMedicineTypeAt(index, it) },
                        onAsNeededChanged = { viewModel.updateMedicineAsNeededAt(index, it) },
                        onOngoingChanged = { viewModel.updateMedicineOngoingAt(index, it) },
                        onStrengthChanged = { viewModel.updateStrengthAt(index, it) },
                        onStrengthUnitChanged = { viewModel.updateStrengthUnitAt(index, it) },
                        onToggleSlot = {
                            focusManager.clearFocus()
                            viewModel.toggleSlotAt(index, it)
                        },
                        onToggleSlotExpanded = {
                            focusManager.clearFocus()
                            viewModel.toggleScheduleExpandedAt(index, it)
                        },
                        onCommonDoseAmountChanged = { viewModel.updateCommonDoseAmountAt(index, it) },
                        onCommonDoseUnitChanged = { viewModel.updateCommonDoseUnitAt(index, it) },
                        onCommonFoodRuleChanged = { viewModel.updateCommonFoodRuleAt(index, it) },
                        onSlotOverrideChanged = { slot, isOverride ->
                            focusManager.clearFocus()
                            viewModel.setSlotOverrideAt(index, slot, isOverride)
                        },
                        onSetAllSlotsOverride = { isOverride ->
                            focusManager.clearFocus()
                            viewModel.setAllSlotsOverrideAt(index, isOverride)
                        },
                        onSlotTimeChanged = { slot, time -> viewModel.updateScheduleTimeAt(index, slot, time) },
                        onSlotDoseAmountChanged = { slot, amt -> viewModel.updateScheduleDoseAmountAt(index, slot, amt) },
                        onSlotDoseUnitChanged = { slot, unit -> viewModel.updateScheduleDoseUnitAt(index, slot, unit) },
                        onSlotFoodRuleChanged = { slot, rule -> viewModel.updateSlotFoodRuleAt(index, slot, rule) },
                        onIntervalChanged = { viewModel.updateIntervalDaysAt(index, it) },
                        onDurationChanged = { viewModel.updateDurationDaysAt(index, it) },
                        onStockChanged = { viewModel.updateStockCountAt(index, it) },
                        onNoteChanged = { viewModel.updateMedicineNoteAt(index, it) },
                        onImagePathChanged = { viewModel.updateMedicineImagePathAt(index, it) },
                        is24Hour = is24Hour,
                        showErrors = showFormErrors,
                        onRequestTimePicker = { slot ->
                            focusManager.clearFocus()
                            timePickerTarget = index to slot
                        },
                        onRequestCustomInterval = {
                            focusManager.clearFocus()
                            customIntervalTargetIndex = index
                        },
                        jumpRequest = activeCardJump
                            ?.takeIf { it.first == medicine.draftId }
                            ?.second,
                        onJumpRequestConsumed = { consumedToken ->
                            if (activeCardJump?.second?.token == consumedToken) {
                                activeCardJump = null
                            }
                        }
                    )
                }
            }
        }
            }

            val activeTranslationY = pinnedHeaderTranslationY
            if (activeTranslationY != null && expandedIndex != null && expandedMedicine != null) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .onSizeChanged { pinnedHeaderHeightPx = it.height }
                        .graphicsLayer { translationY = activeTranslationY },
                    shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
                    color = MediciTheme.colors.card,
                    border = BorderStroke(
                        width = 1.dp,
                        color = MediciTheme.colors.accessiblePrimaryAccent().copy(alpha = 0.5f)
                    ),
                    shadowElevation = 4.dp
                ) {
                    MedicineFormCardHeader(
                        index = expandedIndex,
                        medicine = expandedMedicine,
                        isExpanded = true,
                        onToggleExpand = {
                            focusManager.clearFocus()
                            expandedMedicineDraftId = null
                        },
                        onDelete = {
                            focusManager.clearFocus()
                            expandedMedicineDraftId = null
                            viewModel.removeDraftMedicineAt(expandedIndex)
                            val nextSel = viewModel.selectedMedicineIndex.value
                            lastAutoSelectedDraftId = nextSel?.let {
                                viewModel.draftPrescription.value.medicines.getOrNull(it)?.draftId
                            }
                        },
                        tagPrefix = "pinned_medicine_form_card"
                    )
                }
            }
        }

        // Fixed Bottom Action Buttons: "নতুন ওষুধ যোগ করুন" and "সংরক্ষণ করুন"
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MediciTheme.colors.surface,
            shadowElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        focusManager.clearFocus()
                        val newIndex = viewModel.addEmptyDraftMedicine()
                        val addedMed = viewModel.draftPrescription.value.medicines.getOrNull(newIndex)
                        if (addedMed != null) {
                            expandedMedicineDraftId = addedMed.draftId
                            lastAutoSelectedDraftId = addedMed.draftId
                        }
                        if (isEditMode || newIndex > 0) {
                            scope.launch {
                                listState.animateScrollToItem(newIndex + 2)
                            }
                        }
                    },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MediciTheme.colors.accessiblePrimaryAccent()),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MediciTheme.colors.accessiblePrimaryAccent()
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("add_prescription_add_medicine_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.add_prescription_add_medicine),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.add_prescription_add_medicine),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = {
                        focusManager.clearFocus()
                        showFormErrors = true
                        val issues = validatePrescriptionDraft(draftPrescription, context)
                        val isDateBlank = issues.any {
                            it.target is PrescriptionValidationTarget.PrescriptionDate
                        }
                        showDateError = isDateBlank

                        val isMedicinesEmpty = issues.any {
                            it.target is PrescriptionValidationTarget.EmptyMedicines
                        }
                        if (issues.isNotEmpty()) {
                            val firstMedIssue = issues.firstOrNull {
                                it.target is PrescriptionValidationTarget.MedicineField
                            }
                            val targetIssue = when {
                                isDateBlank -> issues.first { it.target is PrescriptionValidationTarget.PrescriptionDate }
                                isMedicinesEmpty -> issues.first { it.target is PrescriptionValidationTarget.EmptyMedicines }
                                firstMedIssue != null -> firstMedIssue
                                else -> issues.first()
                            }
                            handleChecklistIssueJump(targetIssue)

                            // Restore pre-remix behaviour that the jump alone dropped: on a failed Save the
                            // first invalid medicine card must expand, and its collapsed incomplete slot must
                            // auto-expand (also for common-mode errors where the issue carries no slot, and
                            // when a blank date made the date the jump target).
                            val firstMedTarget = firstMedIssue?.target as? PrescriptionValidationTarget.MedicineField
                            if (firstMedTarget != null) {
                                val med = draftPrescription.medicines.getOrNull(firstMedTarget.medicineIndex)
                                if (med != null && targetIssue !== firstMedIssue) {
                                    expandedMedicineDraftId = med.draftId
                                    lastAutoSelectedDraftId = med.draftId
                                }
                                val isSlotIssue = firstMedTarget.field in setOf(
                                    MedicineErrorField.SLOTS,
                                    MedicineErrorField.COMMON_DOSE_AMOUNT,
                                    MedicineErrorField.COMMON_DOSE_UNIT,
                                    MedicineErrorField.COMMON_FOOD_RULE,
                                    MedicineErrorField.SLOT_TIME,
                                    MedicineErrorField.SLOT_DOSE_AMOUNT,
                                    MedicineErrorField.SLOT_DOSE_UNIT,
                                    MedicineErrorField.SLOT_FOOD_RULE
                                )
                                if (isSlotIssue) {
                                    val slot = firstMedTarget.slot
                                    val isCommon = firstMedTarget.field in setOf(
                                        MedicineErrorField.COMMON_DOSE_AMOUNT,
                                        MedicineErrorField.COMMON_DOSE_UNIT,
                                        MedicineErrorField.COMMON_FOOD_RULE
                                    )
                                    if (slot != null && !isCommon) {
                                        viewModel.expandSlotAt(firstMedTarget.medicineIndex, slot)
                                    } else {
                                        viewModel.expandFirstInvalidSlotAt(firstMedTarget.medicineIndex)
                                    }
                                }
                            }
                            return@Button
                        }

                        viewModel.reviewAndSave(
                            onSuccess = onDismiss,
                            onNoChanges = {
                                viewModel.clearToastMessage()
                                Handler(Looper.getMainLooper()).post {
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.prescription_no_changes),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                                onDismiss()
                            },
                            onSuccessWithType = { saveType ->
                                val msgRes = when (saveType) {
                                    PrescriptionSaveType.SAVE_NEW -> R.string.msg_prescription_saved_with_dest
                                    PrescriptionSaveType.EDIT_PRESCRIPTION -> R.string.msg_prescription_updated_with_dest
                                    PrescriptionSaveType.ADD_MEDICINE -> R.string.msg_medicine_added_with_dest
                                    PrescriptionSaveType.EDIT_MEDICINE -> R.string.msg_medicine_updated_with_dest
                                }
                                Handler(Looper.getMainLooper()).post {
                                    Toast.makeText(
                                        context,
                                        context.getString(msgRes),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            mergeDraftMedicineState = false
                        )
                    },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MediciTheme.colors.actionButtonFill,
                        contentColor = MediciTheme.colors.onActionButtonFill
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("add_prescription_save_button")
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            color = MediciTheme.colors.onActionButtonFill,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_saving),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = stringResource(R.string.add_prescription_save),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.add_prescription_save),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
    DropdownFocusScrimOverlay(
        visible = activeDropdownCount > 0,
        modifier = Modifier.fillMaxSize()
    )
    }
    }
}

@Composable
private fun formatChecklistIssueMessage(issue: PrescriptionValidationIssue): String {
    val medTarget = issue.target as? PrescriptionValidationTarget.MedicineField
    return if (medTarget?.field == MedicineErrorField.STRENGTH_UNIT) {
        stringResource(R.string.validation_banner_strength_unit_hint, issue.message)
    } else {
        issue.message
    }
}

@Composable
private fun ValidationErrorChecklistBanner(
    groups: List<PrescriptionValidationGroup>,
    issues: List<PrescriptionValidationIssue>,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onNextClick: () -> Unit,
    onIssueClick: (PrescriptionValidationIssue) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("validation_checklist_banner")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.validation_banner_summary, toBengaliDigits(issues.size.toString())),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("validation_checklist_summary_text")
                )
                TextButton(
                    onClick = onNextClick,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("validation_checklist_next_button")
                ) {
                    Text(
                        text = stringResource(R.string.action_next),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onToggleExpand,
                    modifier = Modifier.testTag("validation_checklist_toggle_button")
                ) {
                    Icon(
                        imageVector = if (isExpanded) {
                            Icons.Default.KeyboardArrowUp
                        } else {
                            Icons.Default.KeyboardArrowDown
                        },
                        contentDescription = stringResource(
                            if (isExpanded) R.string.validation_banner_hide_desc else R.string.validation_banner_show_desc
                        ),
                        tint = MediciTheme.colors.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                val itemsScrollState = rememberScrollState()
                val issueKeys = remember(issues) { issues.map { it.id } }
                LaunchedEffect(isExpanded, issueKeys) {
                    itemsScrollState.scrollTo(0)
                }
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.error.copy(alpha = 0.25f))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                            .verticalScrollbar(itemsScrollState)
                            .verticalScroll(itemsScrollState)
                            .padding(start = 12.dp, end = 14.dp, top = 8.dp, bottom = 8.dp)
                            .testTag("validation_checklist_items_container"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        groups.forEach { group ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("validation_checklist_group_${group.groupKey}"),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = group.groupLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MediciTheme.colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("validation_checklist_group_label_${group.groupKey}")
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.validation_banner_count_badge,
                                            toBengaliDigits(group.issues.size.toString())
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        maxLines = 1
                                    )
                                }

                                group.issues.forEach { issue ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .minimumInteractiveComponentSize()
                                            .clickable { onIssueClick(issue) }
                                            .padding(horizontal = 6.dp, vertical = 6.dp)
                                            .testTag("validation_checklist_item_${issue.id}"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .background(MaterialTheme.colorScheme.error, CircleShape)
                                        )
                                        Text(
                                            text = formatChecklistIssueMessage(issue),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MediciTheme.colors.textPrimary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("validation_checklist_item_text_${issue.id}")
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

