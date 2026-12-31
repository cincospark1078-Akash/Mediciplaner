package com.mediciplanner.app.ui.screens.track

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.mediciplanner.app.BuildConfig
import com.mediciplanner.app.R
import com.mediciplanner.app.core.util.SlotActivationHelper
import com.mediciplanner.app.core.util.UnitHelper
import com.mediciplanner.app.core.util.SlotTimeState
import com.mediciplanner.app.core.util.slotTimeState
import com.mediciplanner.app.core.util.parsePrescriptionDateToLocalDate
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.ReminderEntity
import com.mediciplanner.app.data.local.entity.ReminderStatus
import com.mediciplanner.app.data.local.relation.PrescriptionWithMedicines
import com.mediciplanner.app.data.preferences.ThemePreferences
import com.mediciplanner.app.data.repository.ActivePatientRepository
import com.mediciplanner.app.data.repository.OngoingReminderRecalculator
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.data.util.ReminderIdGenerator
import com.mediciplanner.app.notification.ReminderScheduler
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

data class TrackToastMessage(
    val id: Long = System.nanoTime(),
    @StringRes val messageResId: Int,
    val formatArgs: List<Any> = emptyList(),
    @StringRes val secondaryMessageResId: Int? = null,
    val secondaryFormatArgs: List<Any> = emptyList()
)

data class TrackDoseItem(
    val reminderId: String?,
    val medicine: MedicineEntity,
    val schedule: DoseScheduleEntity,
    val status: ReminderStatus,
    val scheduledTime: String,
    val takenAt: String? = null,
    val patientId: Long? = null,
    val isSlotActive: Boolean = true,
    /** Today's slot whose window is already over (label: time passed, not 'not yet'). */
    val isSlotPast: Boolean = false
)

data class TrackUiState(
    val selectedDate: LocalDate = LocalDate.now(),
    val todayDate: LocalDate = LocalDate.now(),
    val dateStripDates: List<LocalDate> = buildDateStripDates(LocalDate.now()),
    val missedCount: Int = 0,
    val missedMedicinesGroupedBySlot: Map<String, List<MedicineEntity>> = emptyMap(),
    val allMedicinesForDate: List<MedicineEntity> = emptyList(),
    val missedDoseItemsGroupedBySlot: Map<String, List<TrackDoseItem>> = emptyMap(),
    val allDosesGroupedBySlot: Map<String, List<TrackDoseItem>> = emptyMap(),
    val groupedHistory: Map<DoseSlot, List<TrackDoseItem>> = emptyMap(),
    val trackedDoses: List<TrackDoseItem> = emptyList(),
    val totalDosesForDate: Int = 0,
    val completedDosesForDate: Int = 0,
    val isLoading: Boolean = false,
    val timeFormat: String = ThemePreferences.TIME_FORMAT_12H,
    val selectedSlots: Set<DoseSlot> = emptySet(),
    val selectedTypes: Set<MedicineType> = emptySet(),
    val selectedFoodRules: Set<FoodRule> = emptySet(),
    val nameQuery: String = "",
    val hasAnyScheduledMedicine: Boolean = false
) {
    val selectedSlot: DoseSlot? get() = selectedSlots.singleOrNull()
    val isFutureDate: Boolean get() = selectedDate.isAfter(todayDate)
    val isPastDate: Boolean get() = selectedDate.isBefore(todayDate)
    val pendingDosesForDate: Int get() = (totalDosesForDate - completedDosesForDate - missedCount).coerceAtLeast(0)
    val is24Hour: Boolean get() = timeFormat == ThemePreferences.TIME_FORMAT_24H
    val hasActiveFilters: Boolean
        get() = selectedSlots.isNotEmpty() ||
            selectedTypes.isNotEmpty() ||
            selectedFoodRules.isNotEmpty() ||
            nameQuery.isNotBlank()

    val filteredGroupedHistory: Map<DoseSlot, List<TrackDoseItem>>
        get() {
            val trimmedQuery = nameQuery.trim()
            val hasSlotFilter = selectedSlots.isNotEmpty()
            val hasTypeFilter = selectedTypes.isNotEmpty()
            val hasFoodRuleFilter = selectedFoodRules.isNotEmpty()
            val hasNameFilter = trimmedQuery.isNotEmpty()

            val slotFiltered = if (!hasSlotFilter) groupedHistory else groupedHistory.filterKeys { it in selectedSlots }
            if (!hasTypeFilter && !hasFoodRuleFilter && !hasNameFilter) {
                return slotFiltered
            }

            val result = LinkedHashMap<DoseSlot, List<TrackDoseItem>>()
            for ((doseSlot, items) in slotFiltered) {
                val matchedItems = items.filter { item ->
                    val typeMatches = !hasTypeFilter || item.medicine.type in selectedTypes
                    val effectiveFoodRule = item.schedule.foodRuleOverride ?: item.schedule.foodRule
                    val foodRuleMatches = !hasFoodRuleFilter || effectiveFoodRule in selectedFoodRules
                    val nameMatches = !hasNameFilter || item.medicine.name.contains(trimmedQuery, ignoreCase = true)
                    typeMatches && foodRuleMatches && nameMatches
                }
                if (matchedItems.isNotEmpty()) {
                    result[doseSlot] = matchedItems
                }
            }
            return result
        }
}

private data class TrackFilterState(
    val selectedSlots: Set<DoseSlot>,
    val selectedTypes: Set<MedicineType>,
    val selectedFoodRules: Set<FoodRule>,
    val nameQuery: String
)

fun buildDateStripDates(today: LocalDate = LocalDate.now()): List<LocalDate> {
    // Past 7 days + today + next 6 days (total 7 days from today forward, 14 days total)
    return (-7L..6L).map { offset -> today.plusDays(offset) }
}

class TrackViewModel(
    private val prescriptionRepository: PrescriptionRepository,
    private val reminderRepository: ReminderRepository,
    private val reminderScheduler: ReminderScheduler? = null,
    private val themePreferences: ThemePreferences? = null,
    private val activePatientRepository: ActivePatientRepository? = null,
    private val nowProvider: () -> LocalDateTime = { LocalDateTime.now() }
) : ViewModel() {

    private val _selectedDate = MutableStateFlow(nowProvider().toLocalDate())
    val selectedDate: StateFlow<LocalDate> = _selectedDate

    private val _nowDateTime = MutableStateFlow(nowProvider())
    val nowDateTime: StateFlow<LocalDateTime> = _nowDateTime.asStateFlow()

    fun refreshTime(now: LocalDateTime = nowProvider()) {
        _nowDateTime.value = now
    }

    private val _selectedSlots = MutableStateFlow<Set<DoseSlot>>(emptySet())
    val selectedSlots: StateFlow<Set<DoseSlot>> = _selectedSlots.asStateFlow()

    val selectedSlot: StateFlow<DoseSlot?> = _selectedSlots
        .map { it.singleOrNull() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = null
        )

    private val _selectedTypes = MutableStateFlow<Set<MedicineType>>(emptySet())
    val selectedTypes: StateFlow<Set<MedicineType>> = _selectedTypes.asStateFlow()

    private val _selectedFoodRules = MutableStateFlow<Set<FoodRule>>(emptySet())
    val selectedFoodRules: StateFlow<Set<FoodRule>> = _selectedFoodRules.asStateFlow()

    private val _nameQuery = MutableStateFlow("")
    val nameQuery: StateFlow<String> = _nameQuery.asStateFlow()

    private val _toastMessage = MutableStateFlow<TrackToastMessage?>(null)
    val toastMessage: StateFlow<TrackToastMessage?> = _toastMessage.asStateFlow()

    private val inFlightDoseKeys = ConcurrentHashMap.newKeySet<String>()
    private val isMarkingAllMissed = AtomicBoolean(false)

    private fun doseActionKey(scheduleId: String, dateIso: String): String =
        "$scheduleId::$dateIso"

    fun clearToastMessage() {
        _toastMessage.value = null
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val scopedPrescriptionsWithMedicines: Flow<List<PrescriptionWithMedicines>> =
        activePatientRepository?.activePatientId?.flatMapLatest { patientId ->
            prescriptionRepository.prescriptionsWithMedicinesForPatient(patientId)
        } ?: prescriptionRepository.allPrescriptionsWithMedicines

    private val filterStateFlow: Flow<TrackFilterState> = combine(
        _selectedSlots,
        _selectedTypes,
        _selectedFoodRules,
        _nameQuery
    ) { selectedSlots, selectedTypes, selectedFoodRules, nameQuery ->
        TrackFilterState(
            selectedSlots = selectedSlots,
            selectedTypes = selectedTypes,
            selectedFoodRules = selectedFoodRules,
            nameQuery = nameQuery
        )
    }

    val uiState: StateFlow<TrackUiState> = combine(
        combine(_selectedDate, _nowDateTime) { date, now -> date to now },
        scopedPrescriptionsWithMedicines,
        reminderRepository.allReminders,
        themePreferences?.timeFormatFlow ?: flowOf(ThemePreferences.TIME_FORMAT_12H),
        filterStateFlow
    ) { (date, now), prescriptions, allReminders, timeFormat, filterState ->
        val dateIso = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val today = now.toLocalDate()
        val dateStripDates = buildDateStripDates(today)

        // Find medicines active on selected date
        var hasAnyScheduledMedicine = false
        val activeDoseItems = mutableListOf<TrackDoseItem>()

        for (prescWithMeds in prescriptions) {
            val prescDate = parsePrescriptionDateToLocalDate(prescWithMeds.prescription.date)
                ?: parsePrescriptionDateToLocalDate(prescWithMeds.prescription.createdAt)
            if (prescDate == null) {
                if (BuildConfig.DEBUG) {
                    android.util.Log.w(
                        "TrackViewModel",
                        "Skipping prescription with unparseable date"
                    )
                }
                continue
            }

            for (medWithSched in prescWithMeds.medicines) {
                val med = medWithSched.medicine
                if (med.isAsNeeded) continue
                if (medWithSched.doseSchedules.isNotEmpty()) {
                    hasAnyScheduledMedicine = true
                }
                val duration = med.durationDays

                val daysBetween = java.time.temporal.ChronoUnit.DAYS.between(prescDate, date)
                val interval = maxOf(1, med.intervalDays)
                val isIntervalDay = daysBetween >= 0 && (daysBetween % interval == 0L)

                // Check if selected date falls within prescription duration (null/<=0 = ongoing) and matches interval
                val isActiveOnDate = if (duration == null || duration <= 0) {
                    !date.isBefore(prescDate) && isIntervalDay
                } else {
                    val endDate = prescDate.plusDays((duration - 1).toLong())
                    !date.isBefore(prescDate) && !date.isAfter(endDate) && isIntervalDay
                }

                if (isActiveOnDate) {
                    for (schedWithRem in medWithSched.doseSchedules) {
                        val sched = schedWithRem.doseSchedule

                        // Find matching reminder in database
                        val matchingReminder = allReminders.find { rem ->
                            rem.doseScheduleId == sched.id && rem.scheduledAt.startsWith(dateIso)
                        }

                        val resolvedStatus = if (date.isAfter(today)) {
                            ReminderStatus.PENDING
                        } else {
                            when {
                                matchingReminder?.status == ReminderStatus.TAKEN -> ReminderStatus.TAKEN
                                matchingReminder?.status == ReminderStatus.MISSED -> ReminderStatus.MISSED
                                else -> ReminderStatus.PENDING
                            }
                        }

                        val timeState = if (date == today) {
                            slotTimeState(
                                now = now.toLocalTime(),
                                slot = sched.slot,
                                customStartTime = SlotActivationHelper.parseScheduledTime(sched.time)
                            )
                        } else {
                            null
                        }
                        val isSlotActive = when {
                            date.isBefore(today) -> true
                            date.isAfter(today) -> false
                            else -> timeState == SlotTimeState.ACTIVE
                        }

                        activeDoseItems.add(
                            TrackDoseItem(
                                reminderId = matchingReminder?.id,
                                medicine = med,
                                schedule = sched,
                                status = resolvedStatus,
                                scheduledTime = sched.time,
                                takenAt = matchingReminder?.takenAt,
                                patientId = prescWithMeds.prescription.patientId,
                                isSlotActive = isSlotActive,
                                isSlotPast = timeState == SlotTimeState.PAST
                            )
                        )
                    }
                }
            }
        }

        // Sort dose items by parsed scheduled time (fallback to raw string)
        activeDoseItems.sortWith(
            compareBy<TrackDoseItem>(
                { SlotActivationHelper.parseScheduledTime(it.scheduledTime) ?: LocalTime.MAX },
                { it.scheduledTime }
            )
        )

        val completed = activeDoseItems.count { it.status == ReminderStatus.TAKEN }
        val missedItems = activeDoseItems.filter { it.status == ReminderStatus.MISSED }
        val missedCount = missedItems.size

        val slotOrder = listOf(
            DoseSlot.MORNING,
            DoseSlot.NOON,
            DoseSlot.NIGHT,
            DoseSlot.CUSTOM
        )

        // Group missed items by slot
        val missedDosesGrouped = LinkedHashMap<String, MutableList<TrackDoseItem>>()
        val missedMedsGrouped = LinkedHashMap<String, MutableList<MedicineEntity>>()

        for (slot in slotOrder) {
            val slotMissed = missedItems.filter { it.schedule.slot == slot }
            if (slotMissed.isNotEmpty()) {
                missedDosesGrouped[slot.name] = slotMissed.toMutableList()
                val distinctMeds = slotMissed.map { it.medicine }.distinctBy { it.id }.toMutableList()
                missedMedsGrouped[slot.name] = distinctMeds
            }
        }

        // Group all doses for date by slot in strict order: MORNING, NOON, NIGHT, CUSTOM
        val groupedHistory = LinkedHashMap<DoseSlot, List<TrackDoseItem>>()
        val allDosesGrouped = LinkedHashMap<String, MutableList<TrackDoseItem>>()
        for (slot in slotOrder) {
            val slotDoses = activeDoseItems.filter { it.schedule.slot == slot }
            if (slotDoses.isNotEmpty()) {
                groupedHistory[slot] = slotDoses
                allDosesGrouped[slot.name] = slotDoses.toMutableList()
            }
        }

        val allMedsDistinct = activeDoseItems.map { it.medicine }.distinctBy { it.id }

        TrackUiState(
            selectedDate = date,
            todayDate = today,
            dateStripDates = dateStripDates,
            missedCount = missedCount,
            missedMedicinesGroupedBySlot = missedMedsGrouped,
            allMedicinesForDate = allMedsDistinct,
            missedDoseItemsGroupedBySlot = missedDosesGrouped,
            allDosesGroupedBySlot = allDosesGrouped,
            groupedHistory = groupedHistory,
            trackedDoses = activeDoseItems,
            totalDosesForDate = activeDoseItems.size,
            completedDosesForDate = completed,
            isLoading = false,
            timeFormat = timeFormat,
            selectedSlots = filterState.selectedSlots,
            selectedTypes = filterState.selectedTypes,
            selectedFoodRules = filterState.selectedFoodRules,
            nameQuery = filterState.nameQuery,
            hasAnyScheduledMedicine = hasAnyScheduledMedicine
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = TrackUiState(isLoading = true)
    )

    fun selectDate(date: LocalDate) {
        _selectedDate.value = date
    }

    fun selectSlot(slot: DoseSlot?) {
        _selectedSlots.value = if (slot == null) emptySet() else setOf(slot)
    }

    fun toggleSlotFilter(slot: DoseSlot) {
        _selectedSlots.update { current ->
            if (slot in current) current - slot else current + slot
        }
    }

    fun toggleTypeFilter(type: MedicineType) {
        _selectedTypes.update { current ->
            if (type in current) current - type else current + type
        }
    }

    fun toggleFoodRuleFilter(rule: FoodRule) {
        _selectedFoodRules.update { current ->
            if (rule in current) current - rule else current + rule
        }
    }

    fun setSingleTypeFilter(type: MedicineType?) {
        _selectedTypes.value = if (type == null) emptySet() else setOf(type)
    }

    fun setSingleFoodRuleFilter(rule: FoodRule?) {
        _selectedFoodRules.value = if (rule == null) emptySet() else setOf(rule)
    }

    fun updateNameQuery(query: String) {
        _nameQuery.value = query
    }

    fun clearAllFilters() {
        _selectedSlots.value = emptySet()
        _selectedTypes.value = emptySet()
        _selectedFoodRules.value = emptySet()
        _nameQuery.value = ""
    }

    private fun buildScheduledAt(date: LocalDate, rawTime: String): String {
        val dateIso = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val parsedTime = SlotActivationHelper.parseScheduledTime(rawTime)
        return if (parsedTime != null) {
            LocalDateTime.of(date, parsedTime).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        } else {
            "${dateIso}T${rawTime}:00"
        }
    }

    fun markAsTaken(doseItem: TrackDoseItem) {
        val now = nowProvider()
        val selected = _selectedDate.value
        if (selected.isAfter(now.toLocalDate())) return

        val dateIso = selected.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val actionKey = doseActionKey(doseItem.schedule.id, dateIso)
        if (!inFlightDoseKeys.add(actionKey)) return

        viewModelScope.launch {
            try {
                val deterministicId = ReminderIdGenerator.generate(doseItem.schedule.id, dateIso)
                val lookupId = doseItem.reminderId ?: deterministicId
                val existing = reminderRepository.getReminderById(lookupId)
                val wasAlreadyTaken = doseItem.status == ReminderStatus.TAKEN ||
                    existing?.status == ReminderStatus.TAKEN
                if (existing?.status == ReminderStatus.TAKEN) {
                    reminderScheduler?.cancelReminder(existing.id)
                    return@launch
                }

                val isMissedInDb = existing?.status == ReminderStatus.MISSED ||
                    doseItem.status == ReminderStatus.MISSED
                val isPastSlotWindow = selected == now.toLocalDate() && slotTimeState(
                    now = now.toLocalTime(),
                    slot = doseItem.schedule.slot,
                    customStartTime = SlotActivationHelper.parseScheduledTime(doseItem.schedule.time)
                ) == SlotTimeState.PAST
                val wasMissed = isMissedInDb || isPastSlotWindow
                val nowIso = now.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)

                val resolvedReminderId = if (existing != null) {
                    reminderRepository.markAsTaken(existing.id, nowIso)
                    existing.id
                } else {
                    val reminder = reminderRepository.createDeterministicReminder(
                        doseScheduleId = doseItem.schedule.id,
                        scheduledDate = dateIso,
                        scheduledAt = buildScheduledAt(selected, doseItem.schedule.time),
                        status = ReminderStatus.TAKEN,
                        patientId = doseItem.patientId
                    )
                    reminderRepository.markAsTaken(reminder.id, nowIso)
                    reminder.id
                }

                var stockOut = false
                var insufficientStockMedicineName: String? = null
                if (!wasAlreadyTaken) {
                    val stockResult = prescriptionRepository.decrementStockWithResult(
                        medicineId = doseItem.medicine.id,
                        doseAmount = UnitHelper.toStockQuantity(
                            doseItem.schedule.doseAmount,
                            doseItem.schedule.doseUnit
                        )
                    )
                    if (stockResult != null) {
                        if (stockResult.crossedLowStockThreshold) {
                            reminderScheduler?.notifyLowStockForPatient(
                                medicineId = stockResult.medicine.id,
                                medicineName = stockResult.medicine.name,
                                patientId = doseItem.patientId,
                                daysRemaining = stockResult.daysRemaining
                            )
                        }
                        if (stockResult.isOutOfStock) {
                            stockOut = true
                        }
                        if (stockResult.wasInsufficientStock) {
                            insufficientStockMedicineName = stockResult.medicine.name
                        }
                    }
                    if (!doseItem.medicine.isAsNeeded && doseItem.medicine.durationDays == null) {
                        OngoingReminderRecalculator.recalculateOngoingRemindersForMedicine(
                            medicineId = doseItem.medicine.id,
                            prescriptionRepository = prescriptionRepository,
                            reminderRepository = reminderRepository,
                            reminderScheduler = reminderScheduler,
                            referenceDate = now.toLocalDate()
                        )
                    }
                }

                reminderScheduler?.cancelReminder(resolvedReminderId)

                val primaryRes = when {
                    stockOut -> R.string.msg_stock_finished_refill
                    wasMissed -> R.string.msg_track_missed_taken
                    else -> null
                }
                if (primaryRes != null) {
                    _toastMessage.value = TrackToastMessage(
                        messageResId = primaryRes,
                        secondaryMessageResId = if (insufficientStockMedicineName != null) {
                            R.string.msg_insufficient_stock_on_take
                        } else {
                            null
                        },
                        secondaryFormatArgs = if (insufficientStockMedicineName != null) {
                            listOf(insufficientStockMedicineName)
                        } else {
                            emptyList()
                        }
                    )
                } else if (insufficientStockMedicineName != null) {
                    _toastMessage.value = TrackToastMessage(
                        messageResId = R.string.msg_insufficient_stock_on_take,
                        formatArgs = listOf(insufficientStockMedicineName)
                    )
                }
            } finally {
                inFlightDoseKeys.remove(actionKey)
            }
        }
    }

    fun undoTaken(doseItem: TrackDoseItem) {
        val now = nowProvider()
        val today = now.toLocalDate()
        if (_selectedDate.value != today) return
        if (doseItem.status != ReminderStatus.TAKEN) return
        val reminderId = doseItem.reminderId ?: return
        val todayIso = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val actionKey = doseActionKey(doseItem.schedule.id, todayIso)
        if (!inFlightDoseKeys.add(actionKey)) return

        viewModelScope.launch {
            try {
                val reminder = reminderRepository.getReminderById(reminderId) ?: return@launch
                if (reminder.status != ReminderStatus.TAKEN) return@launch
                if (!reminder.scheduledAt.startsWith(todayIso)) return@launch

                prescriptionRepository.restoreStockCapped(
                    medicineId = doseItem.medicine.id,
                    doseAmount = UnitHelper.toStockQuantity(
                        doseItem.schedule.doseAmount,
                        doseItem.schedule.doseUnit
                    )
                )

            reminderRepository.updateReminderStatus(
                id = reminderId,
                status = ReminderStatus.PENDING,
                takenAt = null
            )

            val normalizedScheduledAt = reminder.scheduledAt.trim().replace(" ", "T")
            val scheduledDateTime = try {
                when {
                    normalizedScheduledAt.length == 16 ->
                        LocalDateTime.parse(normalizedScheduledAt, DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"))
                    normalizedScheduledAt.length == 19 ->
                        LocalDateTime.parse(normalizedScheduledAt, DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"))
                    else -> LocalDateTime.parse(normalizedScheduledAt, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                }
            } catch (_: Exception) {
                SlotActivationHelper.parseScheduledTime(reminder.scheduledAt)
                    ?.let { LocalDateTime.of(today, it) }
                    ?: SlotActivationHelper.parseScheduledTime(doseItem.schedule.time)
                        ?.let { LocalDateTime.of(today, it) }
            }

            if (scheduledDateTime != null && scheduledDateTime.isAfter(now)) {
                val updatedReminder = reminder.copy(
                    status = ReminderStatus.PENDING,
                    takenAt = null
                )
                reminderScheduler?.scheduleReminder(updatedReminder, doseItem.medicine.name)
            }

            if (!doseItem.medicine.isAsNeeded && doseItem.medicine.durationDays == null) {
                OngoingReminderRecalculator.recalculateOngoingRemindersForMedicine(
                    medicineId = doseItem.medicine.id,
                    prescriptionRepository = prescriptionRepository,
                    reminderRepository = reminderRepository,
                    reminderScheduler = reminderScheduler,
                    referenceDate = today
                )
            }

            _toastMessage.value = TrackToastMessage(messageResId = R.string.msg_track_undo_done)
            } finally {
                inFlightDoseKeys.remove(actionKey)
            }
        }
    }

    fun markAllMissedAsTaken() {
        if (!isMarkingAllMissed.compareAndSet(false, true)) return

        viewModelScope.launch {
            try {
                val now = nowProvider()
                val currentState = uiState.value
                if (currentState.selectedDate.isAfter(now.toLocalDate())) return@launch
                val missedItems = currentState.trackedDoses.filter { it.status == ReminderStatus.MISSED }
                val dateIso = currentState.selectedDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
                val nowIso = now.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                var anyStockOut = false
                var newlyTakenCount = 0
                val insufficientStockNames = linkedSetOf<String>()
                val affectedMedicineIds = mutableSetOf<String>()

                for (doseItem in missedItems) {
                    val actionKey = doseActionKey(doseItem.schedule.id, dateIso)
                    if (!inFlightDoseKeys.add(actionKey)) continue
                    try {
                        val deterministicId = ReminderIdGenerator.generate(doseItem.schedule.id, dateIso)
                        val lookupId = doseItem.reminderId ?: deterministicId
                        val existing = reminderRepository.getReminderById(lookupId)
                        if (existing?.status == ReminderStatus.TAKEN) {
                            reminderScheduler?.cancelReminder(existing.id)
                            continue
                        }

                        val resolvedReminderId = if (existing != null) {
                            reminderRepository.markAsTaken(existing.id, nowIso)
                            existing.id
                        } else {
                            val reminder = reminderRepository.createDeterministicReminder(
                                doseScheduleId = doseItem.schedule.id,
                                scheduledDate = dateIso,
                                scheduledAt = buildScheduledAt(currentState.selectedDate, doseItem.schedule.time),
                                status = ReminderStatus.TAKEN,
                                patientId = doseItem.patientId
                            )
                            reminderRepository.markAsTaken(reminder.id, nowIso)
                            reminder.id
                        }
                        newlyTakenCount++

                        val stockResult = prescriptionRepository.decrementStockWithResult(
                            medicineId = doseItem.medicine.id,
                            doseAmount = UnitHelper.toStockQuantity(
                                doseItem.schedule.doseAmount,
                                doseItem.schedule.doseUnit
                            )
                        )
                        if (stockResult != null) {
                            if (stockResult.crossedLowStockThreshold) {
                                reminderScheduler?.notifyLowStockForPatient(
                                    medicineId = stockResult.medicine.id,
                                    medicineName = stockResult.medicine.name,
                                    patientId = doseItem.patientId,
                                    daysRemaining = stockResult.daysRemaining
                                )
                            }
                            if (stockResult.isOutOfStock) {
                                anyStockOut = true
                            }
                            if (stockResult.wasInsufficientStock) {
                                insufficientStockNames.add(stockResult.medicine.name)
                            }
                        }
                        if (!doseItem.medicine.isAsNeeded && doseItem.medicine.durationDays == null) {
                            affectedMedicineIds.add(doseItem.medicine.id)
                        }
                        reminderScheduler?.cancelReminder(resolvedReminderId)
                    } finally {
                        inFlightDoseKeys.remove(actionKey)
                    }
                }

                for (medicineId in affectedMedicineIds) {
                    OngoingReminderRecalculator.recalculateOngoingRemindersForMedicine(
                        medicineId = medicineId,
                        prescriptionRepository = prescriptionRepository,
                        reminderRepository = reminderRepository,
                        reminderScheduler = reminderScheduler,
                        referenceDate = now.toLocalDate()
                    )
                }

                if (newlyTakenCount > 0) {
                    _toastMessage.value = TrackToastMessage(
                        messageResId = if (anyStockOut) {
                            R.string.msg_stock_finished_refill
                        } else {
                            R.string.msg_track_all_missed_taken
                        },
                        secondaryMessageResId = if (insufficientStockNames.isNotEmpty()) {
                            R.string.msg_insufficient_stock_on_take
                        } else {
                            null
                        },
                        secondaryFormatArgs = if (insufficientStockNames.isNotEmpty()) {
                            listOf(insufficientStockNames.joinToString(", "))
                        } else {
                            emptyList()
                        }
                    )
                }
            } finally {
                isMarkingAllMissed.set(false)
            }
        }
    }
}

class TrackViewModelFactory(
    private val prescriptionRepository: PrescriptionRepository,
    private val reminderRepository: ReminderRepository,
    private val reminderScheduler: ReminderScheduler? = null,
    private val themePreferences: ThemePreferences? = null,
    private val activePatientRepository: ActivePatientRepository? = null
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return TrackViewModel(
            prescriptionRepository,
            reminderRepository,
            reminderScheduler,
            themePreferences,
            activePatientRepository
        ) as T
    }
}
