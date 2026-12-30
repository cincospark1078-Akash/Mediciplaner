package com.mediciplanner.app.ui.screens.prescription.components

import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.mediciplanner.app.R
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.core.theme.accessiblePrimaryAccent
import com.mediciplanner.app.ui.components.ApplyModalWindowBlurBehind
import com.mediciplanner.app.ui.components.modalBackdropScrimColor
import com.mediciplanner.app.core.util.ParsedMedicine
import com.mediciplanner.app.ui.screens.patient.ActivePatientLabel
import com.mediciplanner.app.ui.screens.prescription.DraftPrescription
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID

enum class CreatePrescriptionStep {
    UPLOAD,
    MEDICINES
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatePrescriptionUploadStep(
    draftPrescription: DraftPrescription,
    extractedText: String,
    parsedMedicines: List<ParsedMedicine>,
    isScanningOcr: Boolean,
    errorMessage: String?,
    onImagesAdded: (List<String>) -> Unit,
    onImageRemoved: (String) -> Unit,
    onScanPrescriptionImage: (Uri) -> Unit,
    onScanPrescriptionImages: (List<Uri>) -> Unit,
    onOpenOcrReview: () -> Unit,
    onAddParsedMedicine: (ParsedMedicine) -> Unit,
    onCreateManuallyClick: () -> Unit,
    onRetryUploadClick: () -> Unit,
    onDismiss: () -> Unit,
    scrollToNotScannableTrigger: Long = 0L,
    onNotScannableScrolled: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onDismiss)

    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val uploadListState = rememberLazyListState()
    var showAddPrescriptionSheet by remember { mutableStateOf(false) }

    LaunchedEffect(scrollToNotScannableTrigger) {
        if (scrollToNotScannableTrigger > 0L) {
            uploadListState.animateScrollToItem(1)
            onNotScannableScrolled()
        }
    }

    val scanPrescriptionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let { onScanPrescriptionImage(it) }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            try {
                val imagesDir = File(context.filesDir, "prescription_images")
                if (!imagesDir.exists()) {
                    imagesDir.mkdirs()
                }
                val newFileNames = mutableListOf<String>()
                val savedUris = mutableListOf<Uri>()
                for (uri in uris) {
                    val fileName = "${UUID.randomUUID()}.jpg"
                    val destFile = File(imagesDir, fileName)
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        destFile.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                    newFileNames.add(fileName)
                    savedUris.add(
                        if (destFile.exists() && destFile.length() > 0L) {
                            Uri.fromFile(destFile)
                        } else {
                            uri
                        }
                    )
                }
                onImagesAdded(newFileNames)
                if (newFileNames.isNotEmpty()) {
                    Handler(Looper.getMainLooper()).post {
                        Toast.makeText(
                            context,
                            context.getString(R.string.msg_image_added_removed),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                if (savedUris.isNotEmpty()) {
                    onScanPrescriptionImages(savedUris)
                }
            } catch (_: Exception) {}
        }
    }

    if (showAddPrescriptionSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAddPrescriptionSheet = false },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            containerColor = MediciTheme.colors.card,
            scrimColor = modalBackdropScrimColor(
                isDark = MediciTheme.colors.isDark,
                useRealBlur = MediciTheme.capabilities.useRealBlur
            ),
            dragHandle = {
                BottomSheetDefaults.DragHandle(
                    color = MediciTheme.colors.textSecondary.copy(alpha = if (MediciTheme.colors.isDark) 0.48f else 0.32f)
                )
            },
            modifier = Modifier.testTag("add_prescription_options_sheet")
        ) {
            ApplyModalWindowBlurBehind(dimAmount = 0f)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = MediciTheme.spacing.medium,
                        end = MediciTheme.spacing.medium,
                        bottom = MediciTheme.spacing.large
                    ),
                verticalArrangement = Arrangement.spacedBy(MediciTheme.spacing.small)
            ) {
                Text(
                    text = stringResource(R.string.action_add_prescription_unified),
                    style = MaterialTheme.typography.titleMedium,
                    color = MediciTheme.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Button(
                    onClick = {
                        showAddPrescriptionSheet = false
                        scanPrescriptionLauncher.launch("image/*")
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("sheet_scan_prescription_option"),
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MediciTheme.colors.actionButtonFill,
                        contentColor = MediciTheme.colors.onActionButtonFill
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.DocumentScanner,
                        contentDescription = stringResource(R.string.ocr_scan_with_camera),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(MediciTheme.spacing.small))
                    Text(
                        text = stringResource(R.string.ocr_scan_with_camera),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = {
                        showAddPrescriptionSheet = false
                        galleryLauncher.launch(arrayOf("image/*"))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("sheet_upload_gallery_option"),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MediciTheme.colors.accessiblePrimaryAccent()),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MediciTheme.colors.accessiblePrimaryAccent()
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoLibrary,
                        contentDescription = stringResource(R.string.ocr_upload_from_gallery),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(MediciTheme.spacing.small))
                    Text(
                        text = stringResource(R.string.ocr_upload_from_gallery),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = stringResource(R.string.ocr_upload_drive_helper),
                    style = MaterialTheme.typography.bodySmall,
                    color = MediciTheme.colors.textSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = MediciTheme.spacing.extraSmall)
                        .testTag("sheet_upload_drive_helper")
                )
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MediciTheme.colors.surface)
                .statusBarsPadding()
                .navigationBarsPadding()
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { focusManager.clearFocus() })
                }
                .testTag("create_prescription_upload_screen")
        ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MediciTheme.colors.surface,
            shadowElevation = 2.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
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
                }

                ActivePatientLabel(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                )
            }
        }

        if (errorMessage != null) {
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
                        contentDescription = errorMessage,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = errorMessage,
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

        LazyColumn(
            state = uploadListState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("create_prescription_upload_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "upload_prescription_card") {
                // Existing Upload Prescription Card
                Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("upload_prescription_card"),
                colors = CardDefaults.cardColors(
                    containerColor = MediciTheme.colors.card
                ),
                shape = RoundedCornerShape(20.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(MediciTheme.spacing.medium),
                    verticalArrangement = Arrangement.spacedBy(MediciTheme.spacing.medium)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(MediciTheme.spacing.extraSmall)
                    ) {
                        Text(
                            text = stringResource(R.string.upload_prescription_step_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MediciTheme.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.upload_prescription_step_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MediciTheme.colors.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val primaryColor = MediciTheme.colors.accessiblePrimaryAccent()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 72.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(MediciTheme.colors.primaryContainer.copy(alpha = 0.18f))
                            .drawBehind {
                                drawRoundRect(
                                    color = primaryColor,
                                    style = Stroke(
                                        width = 1.5.dp.toPx(),
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                                    ),
                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(
                                        20.dp.toPx(),
                                        20.dp.toPx()
                                    )
                                )
                            }
                            .clickable(enabled = !isScanningOcr) {
                                showAddPrescriptionSheet = true
                            }
                            .padding(horizontal = MediciTheme.spacing.medium, vertical = 16.dp)
                            .testTag("add_prescription_unified_box"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(MediciTheme.spacing.small)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddAPhoto,
                                contentDescription = stringResource(R.string.action_add_prescription_unified),
                                tint = MediciTheme.colors.accessiblePrimaryAccent(),
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = stringResource(R.string.action_add_prescription_unified),
                                style = MaterialTheme.typography.titleSmall,
                                color = MediciTheme.colors.accessiblePrimaryAccent(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (isScanningOcr) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ocr_scanning_indicator"),
                            verticalArrangement = Arrangement.spacedBy(MediciTheme.spacing.extraSmall)
                        ) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = MediciTheme.colors.accessiblePrimaryAccent(),
                                trackColor = MediciTheme.colors.primaryContainer
                            )
                            Text(
                                text = stringResource(R.string.ocr_scanning_in_progress),
                                style = MaterialTheme.typography.labelMedium,
                                color = MediciTheme.colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("ocr_scanning_text")
                            )
                        }
                    }

                    if (extractedText.isNotBlank() || parsedMedicines.isNotEmpty()) {
                        OcrPreviewCard(
                            extractedText = extractedText,
                            parsedMedicines = parsedMedicines,
                            onAddMedicineFromText = onOpenOcrReview,
                            onAddParsedMedicine = onAddParsedMedicine
                        )
                    }

                    if (draftPrescription.prescriptionImagePaths.isNotEmpty()) {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("prescription_images_row"),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            items(draftPrescription.prescriptionImagePaths) { fileName ->
                                Box(
                                    modifier = Modifier
                                        .size(88.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .border(1.dp, MediciTheme.colors.outline, RoundedCornerShape(20.dp))
                                        .testTag("prescription_thumb_$fileName")
                                ) {
                                    val imageFile = File(File(context.filesDir, "prescription_images"), fileName)
                                    AsyncImage(
                                        model = imageFile,
                                        contentDescription = stringResource(R.string.prescription_images_header),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(28.dp)
                                            .background(MediciTheme.colors.textPrimary.copy(alpha = 0.65f), CircleShape)
                                            .clickable {
                                                onImageRemoved(fileName)
                                                Handler(Looper.getMainLooper()).post {
                                                    Toast.makeText(
                                                        context,
                                                        context.getString(R.string.msg_image_added_removed),
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            }
                                            .testTag("remove_image_$fileName"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = stringResource(R.string.action_remove_photo),
                                            tint = MediciTheme.colors.cardBackground,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }

            item(key = "not_scannable_card") {
                // Always-available "Not scan-able" Card with Create Manually and Retry Upload buttons
                Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("not_scannable_card"),
                colors = CardDefaults.cardColors(
                    containerColor = MediciTheme.colors.card
                ),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MediciTheme.colors.outlineVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(MediciTheme.spacing.medium),
                    verticalArrangement = Arrangement.spacedBy(MediciTheme.spacing.small)
                ) {
                    Text(
                        text = stringResource(R.string.upload_not_scannable_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MediciTheme.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("not_scannable_title")
                    )
                    Text(
                        text = stringResource(R.string.upload_not_scannable_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MediciTheme.colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("not_scannable_subtitle")
                    )

                    Spacer(modifier = Modifier.size(4.dp))

                    Button(
                        onClick = onCreateManuallyClick,
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MediciTheme.colors.actionButtonFill,
                            contentColor = MediciTheme.colors.onActionButtonFill
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("create_manually_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_create_manually),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            onRetryUploadClick()
                            showAddPrescriptionSheet = true
                        },
                        enabled = !isScanningOcr,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, MediciTheme.colors.accessiblePrimaryAccent()),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MediciTheme.colors.accessiblePrimaryAccent()
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("retry_upload_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_retry_upload),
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
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualPrescriptionDetailsDialog(
    draftPrescription: DraftPrescription,
    onDateChanged: (String) -> Unit,
    onDoctorNameChanged: (String) -> Unit,
    onLocationChanged: (String) -> Unit,
    onContinue: () -> Unit,
    onDismiss: () -> Unit
) {
    var showDatePicker by remember { mutableStateOf(false) }
    var showDateError by remember { mutableStateOf(false) }

    val initialSelectedMillis = remember(draftPrescription.date) {
        val localDate = parsePrescriptionDateToLocalDate(draftPrescription.date) ?: LocalDate.now()
        localDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialSelectedMillis
        )
        val datePickerColors = DatePickerDefaults.colors(
            containerColor = MediciTheme.colors.card,
            titleContentColor = MediciTheme.colors.textPrimary,
            headlineContentColor = MediciTheme.colors.textPrimary,
            weekdayContentColor = MediciTheme.colors.textSecondary,
            subheadContentColor = MediciTheme.colors.textSecondary,
            navigationContentColor = MediciTheme.colors.textPrimary,
            yearContentColor = MediciTheme.colors.textPrimary,
            currentYearContentColor = MediciTheme.colors.accessiblePrimaryAccent(),
            selectedYearContentColor = MediciTheme.colors.onActionButtonFill,
            selectedYearContainerColor = MediciTheme.colors.actionButtonFill,
            dayContentColor = MediciTheme.colors.textPrimary,
            selectedDayContainerColor = MediciTheme.colors.actionButtonFill,
            selectedDayContentColor = MediciTheme.colors.onActionButtonFill,
            todayContentColor = MediciTheme.colors.accessiblePrimaryAccent(),
            todayDateBorderColor = MediciTheme.colors.accessiblePrimaryAccent()
        )

        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            shape = RoundedCornerShape(20.dp),
            colors = datePickerColors,
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val selectedLocalDate = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            onDateChanged(selectedLocalDate.format(DateTimeFormatter.ISO_LOCAL_DATE))
                            showDateError = false
                        }
                        showDatePicker = false
                    },
                    modifier = Modifier.testTag("prescription_date_picker_confirm")
                ) {
                    Text(
                        text = stringResource(R.string.settings_ok_btn),
                        color = MediciTheme.colors.accessiblePrimaryAccent(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDatePicker = false },
                    modifier = Modifier.testTag("prescription_date_picker_cancel")
                ) {
                    Text(
                        text = stringResource(R.string.settings_cancel_btn),
                        color = MediciTheme.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        ) {
            DatePicker(
                state = datePickerState,
                colors = datePickerColors
            )
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ApplyModalWindowBlurBehind()
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .padding(horizontal = 20.dp)
                .testTag("manual_prescription_details_dialog"),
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
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.card1_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MediciTheme.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.card1_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MediciTheme.colors.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("manual_details_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.add_prescription_close_desc),
                            tint = MediciTheme.colors.textSecondary
                        )
                    }
                }

                // Date Picker Field (Required)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        val formattedDisplayDate = remember(draftPrescription.date) {
                            formatBengaliPrescriptionDate(draftPrescription.date)
                        }
                        OutlinedTextField(
                            value = formattedDisplayDate,
                            onValueChange = {},
                            readOnly = true,
                            enabled = false,
                            label = {
                                Text(
                                    text = stringResource(R.string.field_date),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.field_date_placeholder),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.CalendarMonth,
                                    contentDescription = stringResource(R.string.field_date),
                                    tint = MediciTheme.colors.accessiblePrimaryAccent()
                                )
                            },
                            isError = showDateError && draftPrescription.date.isNullOrBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("prescription_date_input"),
                            shape = RoundedCornerShape(20.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                disabledTextColor = MediciTheme.colors.textPrimary,
                                disabledBorderColor = if (showDateError && draftPrescription.date.isNullOrBlank()) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MediciTheme.colors.outline
                                },
                                disabledLabelColor = MediciTheme.colors.textSecondary,
                                disabledLeadingIconColor = MediciTheme.colors.accessiblePrimaryAccent(),
                                disabledPlaceholderColor = MediciTheme.colors.textSecondary
                            )
                        )

                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clickable(
                                    indication = null,
                                    interactionSource = remember { MutableInteractionSource() }
                                ) {
                                    showDatePicker = true
                                }
                                .testTag("prescription_date_click_overlay")
                        )
                    }

                    if (showDateError && draftPrescription.date.isNullOrBlank()) {
                        Text(
                            text = stringResource(R.string.error_date_required),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .testTag("error_date_required")
                        )
                    }
                }

                // Doctor Name Field (Optional)
                OutlinedTextField(
                    value = draftPrescription.doctorName,
                    onValueChange = onDoctorNameChanged,
                    label = {
                        Text(
                            text = stringResource(R.string.field_doctor_name),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.field_doctor_placeholder),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = stringResource(R.string.field_doctor_name),
                            tint = MediciTheme.colors.accessiblePrimaryAccent()
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("doctor_name_input"),
                    shape = RoundedCornerShape(20.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MediciTheme.colors.accessiblePrimaryAccent(),
                        unfocusedBorderColor = MediciTheme.colors.outline,
                        focusedTextColor = MediciTheme.colors.textPrimary,
                        unfocusedTextColor = MediciTheme.colors.textPrimary,
                        focusedLabelColor = MediciTheme.colors.accessiblePrimaryAccent(),
                        unfocusedLabelColor = MediciTheme.colors.textSecondary
                    )
                )

                // Location Field (Optional)
                OutlinedTextField(
                    value = draftPrescription.location,
                    onValueChange = onLocationChanged,
                    label = {
                        Text(
                            text = stringResource(R.string.field_location),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.field_location_placeholder),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.LocalHospital,
                            contentDescription = stringResource(R.string.field_location),
                            tint = MediciTheme.colors.accessiblePrimaryAccent()
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("location_input"),
                    shape = RoundedCornerShape(20.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MediciTheme.colors.accessiblePrimaryAccent(),
                        unfocusedBorderColor = MediciTheme.colors.outline,
                        focusedTextColor = MediciTheme.colors.textPrimary,
                        unfocusedTextColor = MediciTheme.colors.textPrimary,
                        focusedLabelColor = MediciTheme.colors.accessiblePrimaryAccent(),
                        unfocusedLabelColor = MediciTheme.colors.textSecondary
                    )
                )

                Button(
                    onClick = {
                        if (draftPrescription.date.isNullOrBlank()) {
                            showDateError = true
                        } else {
                            showDateError = false
                            onContinue()
                        }
                    },
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MediciTheme.colors.actionButtonFill,
                        contentColor = MediciTheme.colors.onActionButtonFill
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("manual_details_continue_button")
                ) {
                    Text(
                        text = stringResource(R.string.action_continue),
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

@Composable
fun PrescriptionDetailsSummaryCard(
    draftPrescription: DraftPrescription,
    showDateError: Boolean,
    onEditDetailsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasBlankDateError = showDateError && draftPrescription.date.isNullOrBlank()
    val formattedDate = remember(draftPrescription.date) {
        formatBengaliPrescriptionDate(draftPrescription.date)
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("prescription_details_summary_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MediciTheme.colors.card
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (hasBlankDateError) MaterialTheme.colorScheme.error else MediciTheme.colors.outlineVariant
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CalendarMonth,
                    contentDescription = stringResource(R.string.field_date),
                    tint = MediciTheme.colors.accessiblePrimaryAccent(),
                    modifier = Modifier.size(20.dp)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (formattedDate.isNotBlank()) {
                            formattedDate
                        } else {
                            stringResource(R.string.field_date_placeholder)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (formattedDate.isNotBlank()) {
                            MediciTheme.colors.textPrimary
                        } else {
                            MediciTheme.colors.textSecondary
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    val metaParts = listOfNotNull(
                        draftPrescription.doctorName.takeIf { it.isNotBlank() },
                        draftPrescription.location.takeIf { it.isNotBlank() }
                    )
                    if (metaParts.isNotEmpty()) {
                        Text(
                            text = metaParts.joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MediciTheme.colors.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (hasBlankDateError) {
                Text(
                    text = stringResource(R.string.error_date_required),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("error_date_required")
                )
            }

            OutlinedButton(
                onClick = onEditDetailsClick,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MediciTheme.colors.outline),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MediciTheme.colors.accessiblePrimaryAccent()
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("edit_prescription_details_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.action_edit_prescription_details),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
