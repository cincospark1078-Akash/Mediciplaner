package com.mediciplanner.app.ui.screens.patient

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.mediciplanner.app.data.local.entity.PatientEntity
import com.mediciplanner.app.data.repository.ActivePatientRepository
import com.mediciplanner.app.data.repository.AddPatientResult
import com.mediciplanner.app.data.repository.PatientRepository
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
    val lastUpdateResult: AddPatientResult? = null
)

class PatientSwitcherViewModel(
    private val patientRepository: PatientRepository,
    private val activePatientRepository: ActivePatientRepository
) : ViewModel() {

    private val _lastAddResult = MutableStateFlow<AddPatientResult?>(null)
    private val _lastUpdateResult = MutableStateFlow<AddPatientResult?>(null)

    val uiState: StateFlow<PatientSwitcherUiState> = combine(
        patientRepository.allPatients,
        activePatientRepository.activePatientId,
        _lastAddResult,
        _lastUpdateResult
    ) { patients, activePatientId, lastAddResult, lastUpdateResult ->
        PatientSwitcherUiState(
            patients = patients,
            activePatientId = activePatientId,
            hasMultiplePatients = patients.size > 1,
            lastAddResult = lastAddResult,
            lastUpdateResult = lastUpdateResult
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
