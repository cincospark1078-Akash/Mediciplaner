package com.mediciplanner.app.ui.screens.patient

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mediciplanner.app.MediciApplication
import com.mediciplanner.app.R
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.core.theme.accessiblePrimaryAccentOnContainer

@Composable
fun ActivePatientLabel(
    modifier: Modifier = Modifier,
    viewModel: PatientSwitcherViewModel? = null
) {
    val resolvedViewModel: PatientSwitcherViewModel? = viewModel ?: run {
        val app = LocalContext.current.applicationContext as? MediciApplication
        if (app != null) {
            viewModel(
                factory = PatientSwitcherViewModelFactory(
                    patientRepository = app.patientRepository,
                    activePatientRepository = app.activePatientRepository
                )
            )
        } else {
            null
        }
    }
    if (resolvedViewModel == null) return

    val uiState by resolvedViewModel.uiState.collectAsStateWithLifecycle()
    val activePatient = if (uiState.hasMultiplePatients) {
        uiState.patients.firstOrNull { it.id == uiState.activePatientId }
    } else {
        null
    }

    if (activePatient != null) {
        Text(
            text = stringResource(R.string.patient_label_for, activePatient.name),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MediciTheme.colors.accessiblePrimaryAccentOnContainer(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier
                .background(
                    color = MediciTheme.colors.primaryContainer,
                    shape = RoundedCornerShape(20.dp)
                )
                .padding(horizontal = 10.dp, vertical = 4.dp)
                .testTag("active_patient_label")
        )
    }
}
