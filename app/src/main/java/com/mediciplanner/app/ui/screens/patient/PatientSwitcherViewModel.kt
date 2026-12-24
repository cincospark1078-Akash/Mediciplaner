package com.mediciplanner.app.ui.screens.patient

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.mediciplanner.app.data.local.entity.PatientEntity
import com.mediciplanner.app.data.repository.ActivePatientRepository
import com.mediciplanner.app.data.repository.AddPatientResult
import com.mediciplanner.app.data.repository.ArchivePatientResult
import com.mediciplanner.app.data.local.dao.PatientDayCounts
import com.mediciplanner.app.data.repository.PatientRepository
import com.mediciplanner.app.data.repository.RestorePatientResult
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PatientSwitcherUiState(
    val patients: List<PatientEntity> = emptyList(),
    val activePatientId: Long? = null,
    val hasMultiplePatients: Boolean = false,
    val lastAddResult: AddPatientResult? = null,
    val lastUpdateResult: AddPatientResult? = null,
    val lastArchiveResult: ArchivePatientResult? = null,
    /** Removed (archived) profiles that can be brought back. */
    val archivedPatients: List<PatientEntity> = emptyList(),
    /** Today's dose counts per patient id (pending / missed / taken). */
    val dayCounts: Map<Long?, PatientDayCounts> = emptyMap(),
    val lastRestoreResult: RestorePatientResult? = null
)

class PatientSwitcherViewModel(
    private val patientRepository: PatientRepository,
    private val activePatientRepository: ActivePatientRepository,
    private val todayProvider: () -> LocalDate = { LocalDate.now() }
) : ViewModel() {

    private val _lastAddResult = MutableStateFlow<AddPatientResult?>(null)
    private val _lastUpdateResult = MutableStateFlow<AddPatientResult?>(null)
    private val _lastArchiveResult = MutableStateFlow<ArchivePatientResult?>(null)
    private val _lastRestoreResult = MutableStateFlow<RestorePatientResult?>(null)

    // The date is read each time the flow (re)starts, i.e. whenever the sheet is opened again.
    @OptIn(ExperimentalCoroutinesApi::class)
    private val dayCountsFlow: Flow<Map<Long?, PatientDayCounts>> =
        flow { emit(todayProvider().format(DateTimeFormatter.ISO_LOCAL_DATE)) }
            .flatMapLatest { date -> patientRepository.dayCountsByPatient(date) }

    private val baseState: Flow<PatientSwitcherUiState> = combine(
        patientRepository.allPatients,
        activePatientRepository.activePatientId,
        _lastAddResult,
        _lastUpdateResult,
        _lastArchiveResult
    ) { patients, activePatientId, lastAddResult, lastUpdateResult, lastArchiveResult ->
        PatientSwitcherUiState(
            patients = patients,
            activePatientId = activePatientId,
            hasMultiplePatients = patients.size > 1,
            lastAddResult = lastAddResult,
            lastUpdateResult = lastUpdateResult,
            lastArchiveResult = lastArchiveResult
        )
    }

    val uiState: StateFlow<PatientSwitcherUiState> = combine(
        baseState,
        patientRepository.archivedPatients,
        dayCountsFlow,
        _lastRestoreResult
    ) { base, archived, dayCounts, lastRestoreResult ->
        base.copy(
            archivedPatients = archived,
            dayCounts = dayCounts,
            lastRestoreResult = lastRestoreResult
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PatientSwitcherUiState()
    )

    fun selectPatient(id: Long) {
        viewModelScope.launch {
            activePatientRepository.setActivePatient(id)
        }
    }

    fun addPatient(name: String, relation: String?) {
        viewModelScope.launch {
            val result = patientRepository.addPatient(name, relation)
            if (result is AddPatientResult.Success) {
                activePatientRepository.setActivePatient(result.id)
            }
            _lastAddResult.value = result
        }
    }

    fun updatePatient(id: Long, name: String, relation: String?) {
        viewModelScope.launch {
            val result = patientRepository.updatePatient(id, name, relation)
            _lastUpdateResult.value = result
        }
    }

    fun consumeAddResult() {
        _lastAddResult.value = null
    }

    fun consumeUpdateResult() {
        _lastUpdateResult.value = null
    }

    fun archivePatient(id: Long) {
        viewModelScope.launch {
            val result = patientRepository.archivePatient(id, uiState.value.activePatientId)
            _lastArchiveResult.value = result
        }
    }

    fun consumeArchiveResult() {
        _lastArchiveResult.value = null
    }

    fun restorePatient(id: Long) {
        viewModelScope.launch {
            _lastRestoreResult.value = patientRepository.restorePatient(id)
        }
    }

    fun consumeRestoreResult() {
        _lastRestoreResult.value = null
    }
}

class PatientSwitcherViewModelFactory(
    private val patientRepository: PatientRepository,
    private val activePatientRepository: ActivePatientRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(PatientSwitcherViewModel::class.java)) {
            return PatientSwitcherViewModel(
                patientRepository = patientRepository,
                activePatientRepository = activePatientRepository
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
