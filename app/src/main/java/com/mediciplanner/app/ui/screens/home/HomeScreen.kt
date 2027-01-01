package com.mediciplanner.app.ui.screens.home

import com.mediciplanner.app.core.util.PatientDisplay
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mediciplanner.app.MediciApplication
import com.mediciplanner.app.R
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.core.theme.accessiblePrimaryAccent
import com.mediciplanner.app.ui.components.mediciBackdrop
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.mediciplanner.app.core.util.SlotActivationHelper
import com.mediciplanner.app.core.util.SlotTimeState
import com.mediciplanner.app.core.util.slotTimeState
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.PatientEntity
import com.mediciplanner.app.data.local.entity.ReminderStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.mediciplanner.app.ui.components.AboutAppDialog
import com.mediciplanner.app.ui.components.BouncingButton
import com.mediciplanner.app.ui.components.FrostedCard
import com.mediciplanner.app.ui.screens.home.components.GreetingHeader
import com.mediciplanner.app.ui.screens.prescription.AddPrescriptionListScreen
import com.mediciplanner.app.ui.screens.prescription.PrescriptionCarouselViewModel
import com.mediciplanner.app.ui.screens.prescription.PrescriptionCarouselViewModelFactory
import com.mediciplanner.app.ui.screens.home.components.AsNeededMedicineCard
import com.mediciplanner.app.ui.screens.home.components.MedicineCard
import com.mediciplanner.app.ui.screens.home.components.NextReminderCard
import com.mediciplanner.app.ui.screens.home.components.ProgressRing
import com.mediciplanner.app.ui.screens.home.components.SlotHeader
import com.mediciplanner.app.data.repository.AddPatientResult
import com.mediciplanner.app.data.repository.ArchivePatientResult
import com.mediciplanner.app.data.repository.RestorePatientResult
import com.mediciplanner.app.ui.screens.patient.AddPatientDialog
import com.mediciplanner.app.ui.screens.patient.PatientSwitcherSheet
import com.mediciplanner.app.ui.screens.patient.PatientSwitcherViewModel
import com.mediciplanner.app.ui.screens.patient.PatientSwitcherViewModelFactory

@Composable
fun HomeScreen(
    onNavigateToThemePicker: () -> Unit,
    onNavigateToTrack: () -> Unit = {},
    onNavigateToPrescription: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onNavigateToNotificationSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
    onOverlayVisibilityChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val app = context.applicationContext as MediciApplication
    val homeViewModel: HomeViewModel = viewModel(
        factory = HomeViewModelFactory(
            prescriptionRepository = app.prescriptionRepository,
            reminderRepository = app.reminderRepository,
            themePreferences = app.themePreferences,
            reminderScheduler = app.reminderScheduler,
            activePatientRepository = app.activePatientRepository
        )
    )

    val carouselViewModel: PrescriptionCarouselViewModel = viewModel(
        factory = PrescriptionCarouselViewModelFactory(
            repository = app.prescriptionRepository,
            reminderRepository = app.reminderRepository,
            reminderScheduler = app.reminderScheduler,
            themePreferences = app.themePreferences,
            ocrHelper = app.ocrHelper,
            activePatientRepository = app.activePatientRepository,
            filesDir = app.filesDir,
            appContext = app
        )
    )

    val uiState by homeViewModel.uiState.collectAsStateWithLifecycle()
    val isRefreshing by homeViewModel.isRefreshing.collectAsStateWithLifecycle()
    val homeToastMessage by homeViewModel.toastMessage.collectAsStateWithLifecycle()

    val patientSwitcherViewModel: PatientSwitcherViewModel = viewModel(
        factory = PatientSwitcherViewModelFactory(
            patientRepository = app.patientRepository,
            activePatientRepository = app.activePatientRepository
        )
    )
    val patientUiState by patientSwitcherViewModel.uiState.collectAsStateWithLifecycle()
    var showPatientSwitcherSheet by remember { mutableStateOf(false) }
    var showAddPatientDialog by remember { mutableStateOf(false) }
    var pendingAddedPatientName by remember { mutableStateOf("") }
    var editingPatient by remember { mutableStateOf<PatientEntity?>(null) }
    var pendingUpdatedPatientName by remember { mutableStateOf("") }
    var pendingArchivedPatientName by remember { mutableStateOf("") }
    var pendingRestoredPatientName by remember { mutableStateOf("") }

    LaunchedEffect(patientUiState.lastAddResult, patientUiState.patients) {
        val result = patientUiState.lastAddResult
        if (result is AddPatientResult.Success) {
            val addedName = patientUiState.patients.firstOrNull { it.id == result.id }?.name
                ?: pendingAddedPatientName
            Toast.makeText(
                context,
                context.getString(R.string.msg_patient_added, addedName),
                Toast.LENGTH_SHORT
            ).show()
            pendingAddedPatientName = ""
            showAddPatientDialog = false
            showPatientSwitcherSheet = false
            patientSwitcherViewModel.consumeAddResult()
        }
    }

    LaunchedEffect(patientUiState.lastUpdateResult, patientUiState.patients) {
        val result = patientUiState.lastUpdateResult
        if (result is AddPatientResult.Success) {
            val updatedName = patientUiState.patients.firstOrNull { it.id == result.id }?.name
                ?: pendingUpdatedPatientName
            Toast.makeText(
                context,
                context.getString(R.string.msg_patient_updated, updatedName),
                Toast.LENGTH_SHORT
            ).show()
            pendingUpdatedPatientName = ""
            editingPatient = null
            patientSwitcherViewModel.consumeUpdateResult()
        }
    }

    LaunchedEffect(patientUiState.lastArchiveResult) {
        when (patientUiState.lastArchiveResult) {
            ArchivePatientResult.Success -> {
                Toast.makeText(
                    context,
                    context.getString(R.string.msg_patient_archived, pendingArchivedPatientName),
                    Toast.LENGTH_SHORT
                ).show()
                pendingArchivedPatientName = ""
                patientSwitcherViewModel.consumeArchiveResult()
            }
            ArchivePatientResult.IsActivePatient -> {
                Toast.makeText(
                    context,
                    context.getString(R.string.error_cannot_delete_active_patient),
                    Toast.LENGTH_SHORT
                ).show()
                pendingArchivedPatientName = ""
                patientSwitcherViewModel.consumeArchiveResult()
            }
            ArchivePatientResult.LastRemainingPatient -> {
                Toast.makeText(
                    context,
                    context.getString(R.string.error_cannot_delete_last_patient),
                    Toast.LENGTH_SHORT
                ).show()
                pendingArchivedPatientName = ""
                patientSwitcherViewModel.consumeArchiveResult()
            }
            ArchivePatientResult.NotFound -> {
                pendingArchivedPatientName = ""
                patientSwitcherViewModel.consumeArchiveResult()
            }
            null -> Unit
        }
    }

    LaunchedEffect(patientUiState.lastRestoreResult) {
        when (patientUiState.lastRestoreResult) {
            RestorePatientResult.Success -> {
                Toast.makeText(
                    context,
                    context.getString(R.string.msg_patient_restored, pendingRestoredPatientName),
                    Toast.LENGTH_SHORT
                ).show()
                pendingRestoredPatientName = ""
                patientSwitcherViewModel.consumeRestoreResult()
            }
            RestorePatientResult.DuplicateName -> {
                Toast.makeText(
                    context,
                    context.getString(R.string.error_patient_restore_duplicate),
                    Toast.LENGTH_LONG
                ).show()
                pendingRestoredPatientName = ""
                patientSwitcherViewModel.consumeRestoreResult()
            }
            RestorePatientResult.NotFound -> {
                pendingRestoredPatientName = ""
                patientSwitcherViewModel.consumeRestoreResult()
            }
            null -> Unit
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()

    LaunchedEffect(homeToastMessage) {
        homeToastMessage?.let { msg ->
            val primaryText = if (msg.formatArgs.isEmpty()) {
                context.getString(msg.messageResId)
            } else {
                context.getString(msg.messageResId, *msg.formatArgs.toTypedArray())
            }
            val undoId = msg.undoReminderId
            if (undoId == null) {
                Toast.makeText(
                    context,
                    primaryText,
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                // Launched separately: clearing the message below must not cancel the snackbar.
                snackbarScope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    val result = snackbarHostState.showSnackbar(
                        message = primaryText,
                        actionLabel = context.getString(R.string.track_undo_button),
                        duration = SnackbarDuration.Long
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        homeViewModel.undoTaken(undoId)
                    }
                }
            }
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
            homeViewModel.clearToastMessage()
        }
    }

    val currentTime by homeViewModel.nowDateTime.collectAsStateWithLifecycle()
    LifecycleResumeEffect(homeViewModel) {
        homeViewModel.refreshTime()
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) {
        homeViewModel.refreshTime()
        while (true) {
            delay(15_000L)
            homeViewModel.refreshTime()
        }
    }
    var selectedMedicineForDetail by remember { mutableStateOf<MedicineEntity?>(null) }
    var selectedScheduleForDetail by remember { mutableStateOf<DoseScheduleEntity?>(null) }
    var editingMedicineId by remember { mutableStateOf<String?>(null) }
    var editingPrescriptionId by remember { mutableStateOf<String?>(null) }
    var showNewPrescriptionList by rememberSaveable { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var expandedSlots by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }

    val isPrescriptionOverlayVisible = editingMedicineId != null || showNewPrescriptionList
    LaunchedEffect(isPrescriptionOverlayVisible) {
        onOverlayVisibilityChanged(isPrescriptionOverlayVisible)
    }
    DisposableEffect(Unit) {
        onDispose {
            onOverlayVisibilityChanged(false)
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("home_screen"),
        containerColor = MediciTheme.colors.surface.copy(alpha = 0f),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            // Lifted above the floating bottom navigation bar.
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 96.dp)
                    .testTag("home_undo_snackbar")
            )
        }
    ) { scaffoldPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .mediciBackdrop()
                .padding(scaffoldPadding)
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { focusManager.clearFocus() })
                }
        ) {
            @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
            androidx.compose.material3.pulltorefresh.PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = { homeViewModel.refresh() },
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(top = 8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                ) {
                    val activePatient = patientUiState.patients.firstOrNull {
                        it.id == patientUiState.activePatientId
                    } ?: patientUiState.patients.firstOrNull()

                    // 1. Top Bar / Greeting Area
                    GreetingHeader(
                        themeMode = uiState.themeMode,
                        formattedDate = uiState.todayDateFormatted,
                        greetingText = uiState.finalGreeting,
                        userName = uiState.userName,
                        userProfilePicPath = uiState.userProfilePicPath,
                        activePatientName = activePatient?.name?.let { PatientDisplay.name(it) }.orEmpty(),
                        greetingPreference = uiState.greetingPreference,
                        customGreeting = uiState.customGreeting,
                        onAvatarClick = { showPatientSwitcherSheet = true }
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = MediciTheme.spacing.medium),
                        verticalArrangement = Arrangement.spacedBy(MediciTheme.spacing.medium)
                    ) {

                    if (uiState.isLoading) {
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
                    } else {
                        when (uiState.emptyState) {
                            com.mediciplanner.app.ui.screens.home.HomeEmptyState.NO_PRESCRIPTIONS -> {
                                // === State A (No Prescriptions at all) ===
                                FrostedCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = MediciTheme.spacing.small)
                                        .testTag("empty_state_a_card"),
                                    shape = RoundedCornerShape(20.dp),
                                    backgroundColor = MediciTheme.colors.card.copy(alpha = 0.92f),
                                    borderColor = MediciTheme.colors.actionButtonFill.copy(
                                        alpha = if (MediciTheme.colors.isDark) 0.28f else 0.26f
                                    ),
                                    elevation = 4.dp
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(
                                                Brush.verticalGradient(
                                                    colors = if (MediciTheme.colors.isDark) {
                                                        listOf(
                                                            MediciTheme.colors.primaryContainer.copy(alpha = 0.44f),
                                                            MediciTheme.colors.card.copy(alpha = 0.96f)
                                                        )
                                                    } else {
                                                        listOf(
                                                            MediciTheme.colors.primaryContainer.copy(alpha = 0.85f),
                                                            lerp(
                                                                MediciTheme.colors.primaryContainer,
                                                                MediciTheme.colors.card,
                                                                0.40f
                                                            )
                                                        )
                                                    }
                                                )
                                            )
                                            .padding(MediciTheme.spacing.large),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(MediciTheme.spacing.medium)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(72.dp)
                                                .background(
                                                    color = MediciTheme.colors.primaryContainer.copy(alpha = 0.72f),
                                                    shape = CircleShape
                                                )
                                                .border(
                                                    width = 1.dp,
                                                    color = MediciTheme.colors.primary.copy(alpha = 0.24f),
                                                    shape = CircleShape
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Medication,
                                                contentDescription = null,
                                                tint = MediciTheme.colors.accessiblePrimaryAccent(),
                                                modifier = Modifier.size(40.dp)
                                            )
                                        }

                                        Text(
                                            text = stringResource(R.string.empty_state_a_title),
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MediciTheme.colors.textPrimary,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.testTag("empty_state_a_title")
                                        )

                                        Text(
                                            text = stringResource(R.string.empty_state_a_desc),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MediciTheme.colors.textSecondary,
                                            textAlign = TextAlign.Center,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.testTag("empty_state_a_desc")
                                        )

                                        BouncingButton(
                                            onClick = {
                                                carouselViewModel.resetDraft()
                                                showNewPrescriptionList = true
                                            },
                                            shape = RoundedCornerShape(20.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MediciTheme.colors.actionButtonFill,
                                                contentColor = MediciTheme.colors.onActionButtonFill
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("empty_state_a_cta")
                                        ) {
                                            Text(
                                                text = stringResource(R.string.empty_state_a_cta),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                            com.mediciplanner.app.ui.screens.home.HomeEmptyState.NO_DOSES_TODAY -> {
                                // === State B (Prescriptions exist, but no doses TODAY) ===
                                FrostedCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = MediciTheme.spacing.small)
                                        .testTag("empty_state_b_card"),
                                    shape = RoundedCornerShape(20.dp),
                                    backgroundColor = MediciTheme.colors.card.copy(alpha = 0.92f),
                                    borderColor = MediciTheme.colors.actionButtonFill.copy(
                                        alpha = if (MediciTheme.colors.isDark) 0.28f else 0.26f
                                    ),
                                    elevation = 4.dp
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(
                                                Brush.verticalGradient(
                                                    colors = if (MediciTheme.colors.isDark) {
                                                        listOf(
                                                            MediciTheme.colors.primaryContainer.copy(alpha = 0.44f),
                                                            MediciTheme.colors.card.copy(alpha = 0.96f)
                                                        )
                                                    } else {
                                                        listOf(
                                                            MediciTheme.colors.primaryContainer.copy(alpha = 0.85f),
                                                            lerp(
                                                                MediciTheme.colors.primaryContainer,
                                                                MediciTheme.colors.card,
                                                                0.40f
                                                            )
                                                        )
                                                    }
                                                )
                                            )
                                            .padding(MediciTheme.spacing.large),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(MediciTheme.spacing.medium)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(72.dp)
                                                .background(
                                                    color = MediciTheme.colors.primaryContainer.copy(alpha = 0.72f),
                                                    shape = CircleShape
                                                )
                                                .border(
                                                    width = 1.dp,
                                                    color = MediciTheme.colors.primary.copy(alpha = 0.24f),
                                                    shape = CircleShape
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Schedule,
                                                contentDescription = null,
                                                tint = MediciTheme.colors.accessiblePrimaryAccent(),
                                                modifier = Modifier.size(40.dp)
                                            )
                                        }

                                        Text(
                                            text = stringResource(R.string.empty_state_b_title),
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MediciTheme.colors.textPrimary,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.testTag("empty_state_b_title")
                                        )

                                        val nextDateStr = uiState.nextDoseDateFormatted ?: ""
                                        Text(
                                            text = stringResource(R.string.empty_state_b_desc, nextDateStr),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MediciTheme.colors.textSecondary,
                                            textAlign = TextAlign.Center,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.testTag("empty_state_b_desc")
                                        )

                                        BouncingButton(
                                            onClick = onNavigateToPrescription,
                                            shape = RoundedCornerShape(50),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MediciTheme.colors.actionButtonFill,
                                                contentColor = MediciTheme.colors.onActionButtonFill
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("empty_state_b_cta")
                                        ) {
                                            Text(
                                                text = stringResource(R.string.empty_state_b_cta),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                if (uiState.asNeededMedicines.isNotEmpty()) {
                                    AsNeededMedicinesSection(medicines = uiState.asNeededMedicines)
                                }
                            }
                            else -> {
                                // 2. Next Reminder Card (Shows Next Dose or Mint Success when all completed)
                                val nextTimeState = uiState.nextReminderSchedule?.let { nextSched ->
                                    val matchedInfo = uiState.todayScheduleInfoList.find { it.schedule.id == nextSched.id }
                                    if (matchedInfo != null) {
                                        when {
                                            matchedInfo.isSlotActive -> SlotTimeState.ACTIVE
                                            matchedInfo.isSlotPast -> SlotTimeState.PAST
                                            else -> SlotTimeState.NOT_YET
                                        }
                                    } else {
                                        slotTimeState(
                                            now = currentTime.toLocalTime(),
                                            slot = nextSched.slot,
                                            customStartTime = SlotActivationHelper.parseScheduledTime(nextSched.time)
                                        )
                                    }
                                }
                                val isNextReminderActive = nextTimeState?.let { it == SlotTimeState.ACTIVE } ?: true
                                val isNextReminderPast = nextTimeState == SlotTimeState.PAST
                                NextReminderCard(
                                    reminder = uiState.nextReminder,
                                    medicine = uiState.nextReminderMedicine,
                                    schedule = uiState.nextReminderSchedule,
                                    hasMedicinesToday = uiState.todayScheduleInfoList.isNotEmpty(),
                                    missedCount = uiState.progressMissed,
                                    onMarkAsTaken = { reminderId ->
                                        homeViewModel.markAsTaken(reminderId)
                                    },
                                    onNavigateToTrack = onNavigateToTrack,
                                    is24Hour = uiState.is24Hour,
                                    isSlotActive = isNextReminderActive,
                                    isSlotPast = isNextReminderPast
                                )

                                // 3. Progress Ring Section (FrostedCard + Canvas 12.dp stroke)
                                ProgressRing(
                                    progressTaken = uiState.progressTaken,
                                    progressMissed = uiState.progressMissed,
                                    progressScheduled = uiState.progressScheduled,
                                    onNavigateToTrack = onNavigateToTrack
                                )

                                // 4. Today's Medicines (Grouped by Slot)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = MediciTheme.spacing.medium),
                                    verticalArrangement = Arrangement.spacedBy(MediciTheme.spacing.small)
                                ) {
                                    Text(
                                        text = stringResource(R.string.today_medicines_header),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MediciTheme.colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    val currentTimeSlotName = when (currentTime.hour) {
                                        in 5..11 -> DoseSlot.MORNING.name
                                        in 12..15 -> DoseSlot.NOON.name
                                        else -> DoseSlot.NIGHT.name
                                    }
                                    val defaultExpandedSlot = uiState.nextReminderSchedule?.slot?.name
                                        ?.takeIf { uiState.todayMedicinesGrouped.containsKey(it) }
                                        ?: currentTimeSlotName.takeIf { uiState.todayMedicinesGrouped.containsKey(it) }
                                        ?: uiState.todayMedicinesGrouped.keys.firstOrNull()

                                    uiState.todayMedicinesGrouped.forEach { (slotName, medicines) ->
                                        val count = uiState.groupedMedicines[slotName]?.size ?: medicines.size
                                        val isExpanded = expandedSlots[slotName] ?: (slotName == defaultExpandedSlot)

                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("slot_section_${slotName.lowercase()}")
                                        ) {
                                            SlotHeader(
                                                slotName = slotName,
                                                medicineCount = count,
                                                isExpanded = isExpanded,
                                                onClick = {
                                                    expandedSlots = expandedSlots + (slotName to !isExpanded)
                                                }
                                            )

                                            AnimatedVisibility(
                                                visible = isExpanded,
                                                enter = fadeIn(animationSpec = tween(durationMillis = 250)) +
                                                    expandVertically(
                                                         animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
                                                         // clip = false: the default clips the cards' drop shadows at the container edge
                                                         clip = false
                                                     ),
                                                exit = fadeOut(animationSpec = tween(durationMillis = 200)) +
                                                    shrinkVertically(
                                                         animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
                                                         clip = false
                                                     )
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 8.dp),
                                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                                ) {
                                                    medicines.forEachIndexed { slotIndex, medicine ->
                                                        val scheduleInfo = uiState.todayScheduleInfoList.find {
                                                            it.medicine.id == medicine.id && it.schedule.slot.name == slotName
                                                        }
                                                        val isTaken = scheduleInfo?.reminder?.status == ReminderStatus.TAKEN
                                                        val isCardSlotActive = scheduleInfo?.isSlotActive ?: true
                                                        val isCardSlotPast = scheduleInfo?.isSlotPast ?: false

                                                        MedicineCard(
                                                            medicine = medicine,
                                                            schedule = scheduleInfo?.schedule,
                                                            isTaken = isTaken,
                                                            slotName = slotName,
                                                            staggerIndex = slotIndex,
                                                            isSlotActive = isCardSlotActive,
                                                            isSlotPast = isCardSlotPast,
                                                            allSchedules = scheduleInfo?.allSchedules ?: listOfNotNull(scheduleInfo?.schedule),
                                                            remainingNeededQuantity = scheduleInfo?.remainingNeededQuantity,
                                                            onMarkAsTaken = {
                                                                val reminderId = scheduleInfo?.reminder?.id
                                                                if (reminderId != null) {
                                                                    homeViewModel.markAsTaken(reminderId)
                                                                } else {
                                                                    homeViewModel.markMedicineAsTaken(medicine.id)
                                                                }
                                                            },
                                                            onMarkAsMissed = {
                                                                val reminderId = scheduleInfo?.reminder?.id
                                                                    ?: uiState.todayScheduleInfoList.find {
                                                                        it.medicine.id == medicine.id && it.reminder?.status != ReminderStatus.TAKEN
                                                                    }?.reminder?.id
                                                                    ?: uiState.todayScheduleInfoList.find {
                                                                        it.medicine.id == medicine.id
                                                                    }?.reminder?.id
                                                                if (reminderId != null) {
                                                                    homeViewModel.markAsMissed(reminderId)
                                                                }
                                                            },
                                                            onClick = {
                                                                selectedMedicineForDetail = medicine
                                                                selectedScheduleForDetail = scheduleInfo?.schedule
                                                            },
                                                            onEditClick = {
                                                                carouselViewModel.loadMedicineForEdit(medicine.id)
                                                                editingMedicineId = medicine.id
                                                                editingPrescriptionId = medicine.prescriptionId
                                                            },
                                                            onDeleteClick = {
                                                                homeViewModel.deleteMedicine(medicine)
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                if (uiState.asNeededMedicines.isNotEmpty()) {
                                    AsNeededMedicinesSection(medicines = uiState.asNeededMedicines)
                                }
                            }
                        }
                    }

                    // Bottom padding to clear floating bottom navigation bar + system navigation bar
                    Spacer(
                        modifier = Modifier
                            .navigationBarsPadding()
                            .height(112.dp)
                    )
                }
            }
            }

            // Medicine Detail BottomSheet (Swipeable across all today's medicines & slots)
            val currentSelectedMed = selectedMedicineForDetail
            if (currentSelectedMed != null) {
                val detailPages = remember(
                    uiState.todayMedicinesGrouped,
                    uiState.todayScheduleInfoList
                ) {
                    uiState.todayMedicinesGrouped.flatMap { (slotName, medicines) ->
                        val parsedSlot = try {
                            DoseSlot.valueOf(slotName)
                        } catch (_: Exception) {
                            DoseSlot.CUSTOM
                        }
                        medicines.map { med ->
                            val slotSchedInfo = uiState.todayScheduleInfoList.find {
                                it.medicine.id == med.id && it.schedule.slot.name == slotName
                            }
                            val medSchedules = uiState.todayScheduleInfoList
                                .filter { it.medicine.id == med.id }
                                .map { it.schedule }
                                .distinctBy { it.id }
                            val isPageTaken = slotSchedInfo?.reminder?.status == ReminderStatus.TAKEN
                            val isPageMissed = slotSchedInfo?.reminder?.status == ReminderStatus.MISSED
                            val isPageSlotActive = if (isPageTaken || isPageMissed || slotSchedInfo == null) {
                                true
                            } else {
                                slotSchedInfo.isSlotActive
                            }
                            val isPageSlotPast = if (isPageTaken || isPageMissed || slotSchedInfo == null) {
                                false
                            } else {
                                slotSchedInfo.isSlotPast
                            }
                            com.mediciplanner.app.ui.screens.home.components.MedicineDetailPage(
                                medicine = med,
                                schedules = medSchedules,
                                slot = slotSchedInfo?.schedule?.slot ?: parsedSlot,
                                reminderId = slotSchedInfo?.reminder?.id,
                                isTaken = isPageTaken,
                                isSlotActive = isPageSlotActive,
                                isSlotPast = isPageSlotPast
                            )
                        }
                    }
                }

                val fallbackPages = if (detailPages.isEmpty()) {
                    val matchingScheduleInfos = uiState.todayScheduleInfoList.filter { it.medicine.id == currentSelectedMed.id }
                    val targetScheduleInfo = selectedScheduleForDetail?.let { targetSched ->
                        matchingScheduleInfos.find { it.schedule.id == targetSched.id }
                    } ?: matchingScheduleInfos.firstOrNull()
                    val isTaken = targetScheduleInfo?.reminder?.status == ReminderStatus.TAKEN
                    val isMissed = targetScheduleInfo?.reminder?.status == ReminderStatus.MISSED
                    val isSlotActive = if (isTaken || isMissed || targetScheduleInfo == null) {
                        true
                    } else {
                        targetScheduleInfo.isSlotActive
                    }
                    val isSlotPast = if (isTaken || isMissed || targetScheduleInfo == null) {
                        false
                    } else {
                        targetScheduleInfo.isSlotPast
                    }
                    listOf(
                        com.mediciplanner.app.ui.screens.home.components.MedicineDetailPage(
                            medicine = currentSelectedMed,
                            schedules = matchingScheduleInfos.map { it.schedule }.distinctBy { it.id },
                            slot = selectedScheduleForDetail?.slot ?: targetScheduleInfo?.schedule?.slot,
                            reminderId = targetScheduleInfo?.reminder?.id,
                            isTaken = isTaken,
                            isSlotActive = isSlotActive,
                            isSlotPast = isSlotPast
                        )
                    )
                } else {
                    detailPages
                }

                val clickedSlot = selectedScheduleForDetail?.slot
                val initialPageIndex = fallbackPages.indexOfFirst { page ->
                    page.medicine.id == currentSelectedMed.id &&
                        (clickedSlot == null || page.slot == clickedSlot)
                }.coerceAtLeast(0)

                com.mediciplanner.app.ui.screens.home.components.MedicineDetailBottomSheet(
                    pages = fallbackPages,
                    initialIndex = initialPageIndex,
                    is24Hour = uiState.is24Hour,
                    dismissOnTake = false,
                    onTakeNowClick = { page ->
                        val targetReminderId = page.reminderId
                        if (targetReminderId != null) {
                            homeViewModel.markAsTaken(targetReminderId)
                        } else {
                            homeViewModel.markMedicineAsTaken(page.medicine.id)
                        }
                    },
                    onDismiss = {
                        selectedMedicineForDetail = null
                        selectedScheduleForDetail = null
                    }
                )
            }

            // Edit Prescription List Screen
            val currentEditingMedId = editingMedicineId
            if (currentEditingMedId != null) {
                AddPrescriptionListScreen(
                    viewModel = carouselViewModel,
                    medicineId = currentEditingMedId,
                    prescriptionId = editingPrescriptionId,
                    onDismiss = {
                        editingMedicineId = null
                        editingPrescriptionId = null
                        carouselViewModel.resetDraft()
                    }
                )
            }

            // New Prescription List Screen (from State A CTA)
            if (showNewPrescriptionList) {
                AddPrescriptionListScreen(
                    viewModel = carouselViewModel,
                    onDismiss = {
                        showNewPrescriptionList = false
                        carouselViewModel.resetDraft()
                    }
                )
            }

            // About App Dialog (from Profile Dropdown Menu)
            if (showAboutDialog) {
                AboutAppDialog(
                    onDismiss = { showAboutDialog = false }
                )
            }

            if (showPatientSwitcherSheet) {
                PatientSwitcherSheet(
                    patients = patientUiState.patients,
                    activePatientId = patientUiState.activePatientId,
                    onSelectPatient = { patientId ->
                        patientSwitcherViewModel.selectPatient(patientId)
                        showPatientSwitcherSheet = false
                    },
                    onAddPatientClick = {
                        patientSwitcherViewModel.consumeAddResult()
                        showAddPatientDialog = true
                    },
                    onEditPatientClick = { patient ->
                        patientSwitcherViewModel.consumeUpdateResult()
                        editingPatient = patient
                    },
                    onArchivePatientClick = { patientId ->
                        pendingArchivedPatientName = patientUiState.patients
                            .firstOrNull { it.id == patientId }
                            ?.name
                            .orEmpty()
                        patientSwitcherViewModel.archivePatient(patientId)
                    },
                    onMyProfileClick = onNavigateToProfile,
                    onSettingsClick = onNavigateToSettings,
                    onNotificationsClick = onNavigateToNotificationSettings,
                    onAboutClick = { showAboutDialog = true },
                    dayCounts = patientUiState.dayCounts,
                    archivedPatients = patientUiState.archivedPatients,
                    onRestorePatientClick = { patientId ->
                        pendingRestoredPatientName = patientUiState.archivedPatients
                            .firstOrNull { it.id == patientId }
                            ?.name
                            .orEmpty()
                        patientSwitcherViewModel.consumeRestoreResult()
                        patientSwitcherViewModel.restorePatient(patientId)
                    },
                    onDismiss = { showPatientSwitcherSheet = false }
                )
            }

            if (showAddPatientDialog) {
                AddPatientDialog(
                    addResult = patientUiState.lastAddResult,
                    onSave = { name, relation ->
                        pendingAddedPatientName = name.trim()
                        patientSwitcherViewModel.addPatient(name, relation)
                    },
                    onClearError = {
                        patientSwitcherViewModel.consumeAddResult()
                    },
                    onDismiss = {
                        pendingAddedPatientName = ""
                        patientSwitcherViewModel.consumeAddResult()
                        showAddPatientDialog = false
                    }
                )
            }

            val currentEditingPatient = editingPatient
            if (currentEditingPatient != null) {
                key(currentEditingPatient.id) {
                    AddPatientDialog(
                        addResult = patientUiState.lastUpdateResult,
                        onSave = { name, relation ->
                            pendingUpdatedPatientName = name.trim()
                            patientSwitcherViewModel.updatePatient(
                                id = currentEditingPatient.id,
                                name = name,
                                relation = relation
                            )
                        },
                        onClearError = {
                            patientSwitcherViewModel.consumeUpdateResult()
                        },
                        onDismiss = {
                            pendingUpdatedPatientName = ""
                            patientSwitcherViewModel.consumeUpdateResult()
                            editingPatient = null
                        },
                        title = stringResource(R.string.patient_edit_title),
                        initialName = currentEditingPatient.name,
                        initialRelation = currentEditingPatient.relation
                    )
                }
            }
        }
    }
}

@Composable
private fun AsNeededMedicinesSection(
    medicines: List<MedicineEntity>,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = MediciTheme.spacing.medium)
            .testTag("home_as_needed_section"),
        verticalArrangement = Arrangement.spacedBy(MediciTheme.spacing.small)
    ) {
        Text(
            text = stringResource(R.string.home_as_needed_section_header),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MediciTheme.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("home_as_needed_section_header")
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            medicines.forEach { medicine ->
                AsNeededMedicineCard(medicine = medicine)
            }
        }
    }
}
