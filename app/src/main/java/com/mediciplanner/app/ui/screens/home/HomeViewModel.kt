package com.mediciplanner.app.ui.screens.home

import com.mediciplanner.app.core.util.AppLanguage
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.mediciplanner.app.core.theme.AppThemeMode
import com.mediciplanner.app.core.util.SlotActivationHelper
import com.mediciplanner.app.core.util.SlotTimeState
import com.mediciplanner.app.core.util.UnitHelper
import com.mediciplanner.app.core.util.isSlotEnabled
import com.mediciplanner.app.core.util.parsePrescriptionDateToLocalDate
import com.mediciplanner.app.core.util.slotTimeState
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MissReason
import com.mediciplanner.app.data.local.entity.ReminderEntity
import com.mediciplanner.app.data.local.entity.ReminderStatus
import com.mediciplanner.app.data.local.relation.PrescriptionWithMedicines
import com.mediciplanner.app.data.preferences.ThemePreferences
import com.mediciplanner.app.data.repository.ActivePatientRepository
import com.mediciplanner.app.data.repository.OngoingReminderRecalculator
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.notification.ReminderScheduler
import androidx.annotation.StringRes
import com.mediciplanner.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class HomeToastMessage(
    val id: Long = System.nanoTime(),
    @StringRes val messageResId: Int,
    val formatArgs: List<Any> = emptyList(),
    @StringRes val secondaryMessageResId: Int? = null,
    val secondaryFormatArgs: List<Any> = emptyList(),
    val undoReminderId: String? = null
)

data class MedicineScheduleInfo(
    val medicine: MedicineEntity,
    val schedule: DoseScheduleEntity,
    val reminder: ReminderEntity?,
    val isSlotActive: Boolean = isSlotEnabled(
        now = LocalTime.now(),
        slot = schedule.slot,
        customStartTime = SlotActivationHelper.parseScheduledTime(schedule.time)
    ),
    val isSlotPast: Boolean = slotTimeState(
        now = LocalTime.now(),
        slot = schedule.slot,
        customStartTime = SlotActivationHelper.parseScheduledTime(schedule.time)
    ) == SlotTimeState.PAST,
    val patientId: Long? = null,
    val allSchedules: List<DoseScheduleEntity> = listOf(schedule),
    val remainingNeededQuantity: Double? = null
)

enum class HomeEmptyState {
    NONE,
    NO_PRESCRIPTIONS,
    NO_DOSES_TODAY,
    ALL_DOSES_COMPLETED
}

data class HomeUiState(
    val nextReminder: ReminderEntity? = null,
    val nextReminderMedicine: MedicineEntity? = null,
    val nextReminderSchedule: DoseScheduleEntity? = null,
    val todayMedicinesGrouped: Map<String, List<MedicineEntity>> = emptyMap(),
    val todayScheduleInfoList: List<MedicineScheduleInfo> = emptyList(),
    val asNeededMedicines: List<MedicineEntity> = emptyList(),
    val progressTaken: Int = 0,
    val progressMissed: Int = 0,
    val progressTotal: Int = 0,
    val progressScheduled: Int = 0,
    val themeMode: AppThemeMode = AppThemeMode.NEUTRAL,
    val userName: String = "",
    val userProfilePicPath: String = "",
    val greetingPreference: String = "universal",
    val customGreeting: String = "",
    val finalGreeting: String = "",
    val todayDateFormatted: String = "",
    val isLoading: Boolean = false,
    val hasPrescriptions: Boolean = false,
    val nextDoseDateFormatted: String? = null,
    val emptyState: HomeEmptyState = HomeEmptyState.NONE,
    val timeFormat: String = ThemePreferences.TIME_FORMAT_12H
) {
    val is24Hour: Boolean get() = timeFormat == ThemePreferences.TIME_FORMAT_24H
    val totalDoses: Int get() = progressScheduled
    val groupedMedicines: Map<String, List<MedicineEntity>> get() = todayMedicinesGrouped
    val personalizedGreeting: String
        get() = if (finalGreeting.isNotBlank()) {
            finalGreeting
        } else {
            buildGreetingString(greetingPreference, userName, customGreeting = customGreeting)
        }
}

private data class HomePrefsSnapshot(
    val themeMode: AppThemeMode,
    val userName: String,
    val userProfilePicPath: String,
    val greetingPreference: String,
    val timeFormat: String,
    val customGreeting: String
)

private fun timeOfDayGreeting(hour: Int): String =
    if (AppLanguage.isEnglish()) {
        when (hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            else -> "Good evening"
        }
    } else {
        when (hour) {
            in 5..11 -> "শুভ সকাল"
            in 12..16 -> "শুভ দুপুর"
            else -> "শুভ সন্ধ্যা"
        }
    }

fun buildGreetingString(
    greetingPreference: String,
    userName: String,
    hour: Int = java.time.LocalTime.now().hour,
    customGreeting: String = ""
): String {
    val cleanName = userName.trim()
    val cleanCustom = customGreeting.trim()
    val baseGreeting = when (greetingPreference.trim().lowercase()) {
        "islamic", "salam", "আসসালামু আলাইকুম" ->
            if (AppLanguage.isEnglish()) "As-salamu alaykum" else "আসসালামু আলাইকুম"
        "hindu", "namaskar", "নমস্কার" ->
            if (AppLanguage.isEnglish()) "Namaskar" else "নমস্কার"
        "english", "hello" -> "Hello"
        "custom", "কাস্টম" -> {
            if (cleanCustom.isNotEmpty()) {
                cleanCustom
            } else {
                timeOfDayGreeting(hour)
            }
        }
        "universal", "সাধারণ" -> {
            timeOfDayGreeting(hour)
        }
        else -> {
            timeOfDayGreeting(hour)
        }
    }

    return if (cleanName.isNotEmpty()) {
        "$baseGreeting, $cleanName"
    } else {
        baseGreeting
    }
}

fun formatPersonalizedGreeting(
    greetingPreference: String,
    userName: String,
    hour: Int = java.time.LocalTime.now().hour,
    customGreeting: String = ""
): String = buildGreetingString(greetingPreference, userName, hour, customGreeting)

fun toBengaliDigits(input: String): String {
    // In English mode numbers stay as ASCII digits.
    if (AppLanguage.isEnglish()) return input
    val bengaliDigits = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')
    return input.map { char ->
        if (char in '0'..'9') {
            bengaliDigits[char - '0']
        } else {
            char
        }
    }.joinToString("")
}

fun formatBengaliDate(date: LocalDate): String {
    if (AppLanguage.isEnglish()) {
        val monthName = java.time.Month.of(date.monthValue)
            .getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH)
        return "${date.dayOfMonth} $monthName, ${date.year}"
    }
    val day = toBengaliDigits(String.format(Locale.US, "%02d", date.dayOfMonth))
    val month = when (date.monthValue) {
        1 -> "জানুয়ারি"
        2 -> "ফেব্রুয়ারি"
        3 -> "মার্চ"
        4 -> "এপ্রিল"
        5 -> "মে"
        6 -> "জুন"
        7 -> "জুলাই"
        8 -> "আগস্ট"
        9 -> "সেপ্টেম্বর"
        10 -> "অক্টোবর"
        11 -> "নভেম্বর"
        12 -> "ডিসেম্বর"
        else -> ""
    }
    val year = toBengaliDigits(date.year.toString())
    return "$day $month, $year"
}

class HomeViewModel(
    private val prescriptionRepository: PrescriptionRepository,
    private val reminderRepository: ReminderRepository,
    private val themePreferences: ThemePreferences,
    private val reminderScheduler: ReminderScheduler? = null,
    private val activePatientRepository: ActivePatientRepository? = null
) : ViewModel() {

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing

    private val _nowDateTime = MutableStateFlow(LocalDateTime.now())
    val nowDateTime: StateFlow<LocalDateTime> = _nowDateTime.asStateFlow()

    fun refreshTime(now: LocalDateTime = LocalDateTime.now()) {
        _nowDateTime.value = now
    }

    private val _toastMessage = MutableStateFlow<HomeToastMessage?>(null)
    val toastMessage: StateFlow<HomeToastMessage?> = _toastMessage.asStateFlow()

    private val inFlightReminderIds = ConcurrentHashMap.newKeySet<String>()

    fun clearToastMessage() {
        _toastMessage.value = null
    }

    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            _isRefreshing.value = true
            kotlinx.coroutines.delay(650)
            _isRefreshing.value = false
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val scopedPrescriptionsWithMedicines: Flow<List<PrescriptionWithMedicines>> =
        activePatientRepository?.activePatientId?.flatMapLatest { patientId ->
            prescriptionRepository.prescriptionsWithMedicinesForPatient(patientId)
        } ?: prescriptionRepository.allPrescriptionsWithMedicines

    val uiState: StateFlow<HomeUiState> = combine(
        scopedPrescriptionsWithMedicines,
        reminderRepository.allReminders,
        combine(
            combine(
                themePreferences.themeModeFlow,
                themePreferences.userNameFlow,
                themePreferences.userProfilePicPathFlow
            ) { themeMode, userName, profilePicPath ->
                Triple(themeMode, userName, profilePicPath)
            },
            themePreferences.greetingPreferenceFlow,
            themePreferences.timeFormatFlow,
            themePreferences.customGreetingFlow
        ) { identityTriple, greetingPref, timeFormat, customGreeting ->
            HomePrefsSnapshot(
                themeMode = identityTriple.first,
                userName = identityTriple.second,
                userProfilePicPath = identityTriple.third,
                greetingPreference = greetingPref,
                timeFormat = timeFormat,
                customGreeting = customGreeting
            )
        },
        _nowDateTime
    ) { prescriptionsWithMeds, allReminders, prefs, nowDateTime ->
        val today = nowDateTime.toLocalDate()
        val todayPrefix = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val nowTime = nowDateTime.toLocalTime()
        val themeMode = prefs.themeMode
        val userName = prefs.userName
        val userProfilePicPath = prefs.userProfilePicPath
        val greetingPref = prefs.greetingPreference
        val timeFormat = prefs.timeFormat
        val customGreeting = prefs.customGreeting
        val formattedTodayBengali = formatBengaliDate(today)

        // Filter active prescriptions & medicines strictly for TODAY using java.time.LocalDate
        val activeMedicinesWithSchedules = mutableListOf<Triple<MedicineEntity, List<DoseScheduleEntity>, Long?>>()
        val prescriptionDateByMedicineId = mutableMapOf<String, LocalDate>()
        val asNeededMedicinesList = mutableListOf<MedicineEntity>()
        val seenAsNeededMedicineIds = mutableSetOf<String>()

        for (presWithMeds in prescriptionsWithMeds) {
            val presPatientId = presWithMeds.prescription.patientId
            val dateStr = presWithMeds.prescription.date.ifBlank { presWithMeds.prescription.createdAt }
            // Intentional fallback: a medicine must never be hidden because a date failed to parse.
            val prescriptionDate = parsePrescriptionDateToLocalDate(dateStr) ?: today

            for (medWithScheds in presWithMeds.medicines) {
                val med = medWithScheds.medicine
                if (med.isAsNeeded) {
                    if (!prescriptionDate.isAfter(today) &&
                        ChronoUnit.DAYS.between(prescriptionDate, today) <= AS_NEEDED_HOME_WINDOW_DAYS &&
                        seenAsNeededMedicineIds.add(med.id)
                    ) {
                        asNeededMedicinesList.add(med)
                    }
                    continue
                }

                val duration = med.durationDays

                // Check if active for TODAY respecting intervalDays
                val daysBetween = java.time.temporal.ChronoUnit.DAYS.between(prescriptionDate, today)
                val interval = maxOf(1, med.intervalDays)
                val isIntervalDay = daysBetween >= 0 && (daysBetween % interval == 0L)

                val isActiveToday = if (duration == null || duration <= 0) {
                    !today.isBefore(prescriptionDate) && isIntervalDay
                } else {
                    val endDate = prescriptionDate.plusDays((duration - 1).toLong())
                    !today.isBefore(prescriptionDate) && !today.isAfter(endDate) && isIntervalDay
                }

                if (isActiveToday) {
                    val schedules = medWithScheds.doseSchedules.map { it.doseSchedule }
                    if (schedules.isNotEmpty()) {
                        activeMedicinesWithSchedules.add(Triple(med, schedules, presPatientId))
                        prescriptionDateByMedicineId[med.id] = prescriptionDate
                    }
                }
            }
        }

        val schedulesByMedicineId = activeMedicinesWithSchedules.associate { (med, schedules, _) ->
            med.id to schedules
        }
        val activeSchedulesWithMeds = mutableListOf<Triple<MedicineEntity, DoseScheduleEntity, Long?>>()
        for ((med, schedules, presPatientId) in activeMedicinesWithSchedules) {
            for (schedule in schedules) {
                activeSchedulesWithMeds.add(Triple(med, schedule, presPatientId))
            }
        }

        val todayRemindersByScheduleId = allReminders
            .filter { it.scheduledAt.startsWith(todayPrefix) }
            .associateBy { it.doseScheduleId }

        val scheduleInfoList = mutableListOf<MedicineScheduleInfo>()
        val groupedMap = mutableMapOf<String, MutableList<MedicineEntity>>()

        for ((med, schedule, presPatientId) in activeSchedulesWithMeds) {
            val slotKey = schedule.slot.name
            val list = groupedMap.getOrPut(slotKey) { mutableListOf() }
            if (!list.any { it.id == med.id }) {
                list.add(med)
            }

            val reminder = todayRemindersByScheduleId[schedule.id] ?: run {
                val scheduledAt = "${todayPrefix}T${schedule.time}:00"
                ReminderEntity.createDeterministic(
                    doseScheduleId = schedule.id,
                    scheduledDate = todayPrefix,
                    scheduledAt = scheduledAt,
                    status = ReminderStatus.PENDING,
                    patientId = presPatientId
                )
            }

            val medAllSchedules = schedulesByMedicineId[med.id] ?: listOf(schedule)
            val medPresDate = prescriptionDateByMedicineId[med.id]
            val alreadyTakenTodayQty = medAllSchedules.sumOf { sched ->
                if (todayRemindersByScheduleId[sched.id]?.status == ReminderStatus.TAKEN) {
                    UnitHelper.toStockQuantity(sched.doseAmount, sched.doseUnit)
                } else {
                    0.0
                }
            }
            val remainingQty = medPresDate?.let { pDate ->
                com.mediciplanner.app.ui.screens.prescription.computeRemainingMedicineQuantity(
                    medicine = med,
                    schedules = medAllSchedules,
                    prescriptionDate = pDate,
                    referenceDate = today,
                    alreadyTakenTodayQuantity = alreadyTakenTodayQty
                )?.first
            }

            val timeState = slotTimeState(
                now = nowTime,
                slot = schedule.slot,
                customStartTime = SlotActivationHelper.parseScheduledTime(schedule.time)
            )
            scheduleInfoList.add(
                MedicineScheduleInfo(
                    medicine = med,
                    schedule = schedule,
                    reminder = reminder,
                    isSlotActive = timeState == SlotTimeState.ACTIVE,
                    isSlotPast = timeState == SlotTimeState.PAST,
                    patientId = presPatientId,
                    allSchedules = medAllSchedules,
                    remainingNeededQuantity = remainingQty
                )
            )
        }

        val slotOrder = listOf(
            DoseSlot.MORNING.name,
            DoseSlot.NOON.name,
            DoseSlot.NIGHT.name,
            DoseSlot.CUSTOM.name
        )

        val sortedGroupedMap = LinkedHashMap<String, List<MedicineEntity>>()
        for (slotName in slotOrder) {
            if (groupedMap.containsKey(slotName)) {
                sortedGroupedMap[slotName] = groupedMap[slotName] ?: emptyList()
            }
        }

        val takenCount = scheduleInfoList.count { it.reminder?.status == ReminderStatus.TAKEN }
        val missedCount = scheduleInfoList.count { it.reminder?.status == ReminderStatus.MISSED }
        val evaluatedTotal = takenCount + missedCount
        val scheduledTotal = scheduleInfoList.size

        val pendingList = scheduleInfoList
            .filter { it.reminder?.status == ReminderStatus.PENDING }
            .sortedBy { it.schedule.time }

        val nextScheduleInfo = pendingList.firstOrNull()

        val hasPrescriptions = prescriptionsWithMeds.isNotEmpty()
        var calculatedNextDoseDate: String? = null

        val emptyState = when {
            !hasPrescriptions -> HomeEmptyState.NO_PRESCRIPTIONS
            scheduleInfoList.isEmpty() -> {
                // Prescriptions exist, but no doses today. Calculate next dose date.
                val futureReminders = allReminders
                    .filter { it.scheduledAt.take(10) > todayPrefix }
                    .sortedBy { it.scheduledAt }

                val earliestReminderDate = futureReminders.firstOrNull()?.let {
                    try {
                        LocalDate.parse(it.scheduledAt.take(10))
                    } catch (_: Exception) { null }
                }

                var nextMedicineDate: LocalDate? = null
                if (earliestReminderDate == null) {
                    for (offset in 1L..90L) {
                        val candidate = today.plusDays(offset)
                        var foundForDate = false
                        for (pwm in prescriptionsWithMeds) {
                            val cAt = pwm.prescription.date.ifBlank { pwm.prescription.createdAt }
                            val pDate = parsePrescriptionDateToLocalDate(cAt) ?: today

                            for (m in pwm.medicines) {
                                val med = m.medicine
                                if (med.isAsNeeded) continue
                                val dur = med.durationDays
                                val db = java.time.temporal.ChronoUnit.DAYS.between(pDate, candidate)
                                val intv = maxOf(1, med.intervalDays)
                                val isIntv = db >= 0 && (db % intv == 0L)
                                val isAct = if (dur == null || dur <= 0) {
                                    !candidate.isBefore(pDate) && isIntv
                                } else {
                                    val endD = pDate.plusDays((dur - 1).toLong())
                                    !candidate.isBefore(pDate) && !candidate.isAfter(endD) && isIntv
                                }
                                if (isAct && m.doseSchedules.isNotEmpty()) {
                                    foundForDate = true
                                    break
                                }
                            }
                            if (foundForDate) break
                        }
                        if (foundForDate) {
                            nextMedicineDate = candidate
                            break
                        }
                    }
                }

                val resolvedNextDate = earliestReminderDate ?: nextMedicineDate ?: today.plusDays(1)
                calculatedNextDoseDate = formatBengaliDate(resolvedNextDate)
                HomeEmptyState.NO_DOSES_TODAY
            }
            scheduledTotal > 0 && takenCount == scheduledTotal -> HomeEmptyState.ALL_DOSES_COMPLETED
            else -> HomeEmptyState.NONE
        }

        val computedFinalGreeting = buildGreetingString(
            greetingPreference = greetingPref,
            userName = userName,
            hour = nowDateTime.hour,
            customGreeting = customGreeting
        )

        HomeUiState(
            nextReminder = nextScheduleInfo?.reminder,
            nextReminderMedicine = nextScheduleInfo?.medicine,
            nextReminderSchedule = nextScheduleInfo?.schedule,
            todayMedicinesGrouped = sortedGroupedMap,
            todayScheduleInfoList = scheduleInfoList,
            asNeededMedicines = asNeededMedicinesList,
            progressTaken = takenCount,
            progressMissed = missedCount,
            progressTotal = evaluatedTotal,
            progressScheduled = scheduledTotal,
            themeMode = themeMode,
            userName = userName,
            userProfilePicPath = userProfilePicPath,
            greetingPreference = greetingPref,
            customGreeting = customGreeting,
            finalGreeting = computedFinalGreeting,
            todayDateFormatted = formattedTodayBengali,
            isLoading = false,
            hasPrescriptions = hasPrescriptions,
            nextDoseDateFormatted = calculatedNextDoseDate,
            emptyState = emptyState,
            timeFormat = timeFormat
        )
    }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = _nowDateTime.value.let { initNow ->
                HomeUiState(
                    isLoading = false,
                    finalGreeting = buildGreetingString(
                        greetingPreference = "universal",
                        userName = "",
                        hour = initNow.hour
                    ),
                    todayDateFormatted = formatBengaliDate(initNow.toLocalDate())
                )
            }
        )

    fun markAsTaken(reminderId: String) {
        if (!inFlightReminderIds.add(reminderId)) return

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val nowDateTime = LocalDateTime.now()
                val nowIso = nowDateTime.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                val currentScheduleInfos = uiState.value.todayScheduleInfoList
                val targetInfo = currentScheduleInfos.find { it.reminder?.id == reminderId }
                val existing = reminderRepository.getReminderById(reminderId)

                val isMissedInDb = existing?.status == ReminderStatus.MISSED ||
                    targetInfo?.reminder?.status == ReminderStatus.MISSED
                val isPastSlotWindow = if (targetInfo != null) {
                    slotTimeState(
                        now = nowDateTime.toLocalTime(),
                        slot = targetInfo.schedule.slot,
                        customStartTime = SlotActivationHelper.parseScheduledTime(targetInfo.schedule.time)
                    ) == SlotTimeState.PAST
                } else {
                    false
                }
                val wasMissed = isMissedInDb || isPastSlotWindow

                val slot = targetInfo?.schedule?.slot
                val remainingInSlot = if (slot != null) {
                    currentScheduleInfos.count { info ->
                        info.schedule.slot == slot &&
                            info.reminder?.id != reminderId &&
                            info.reminder?.status != ReminderStatus.TAKEN
                    }
                } else {
                    1
                }
                val isSlotNowComplete = slot != null && remainingInSlot == 0

                val newReminder = if (existing == null && targetInfo != null) {
                    val actionDatePrefix = nowDateTime.toLocalDate().format(DateTimeFormatter.ISO_LOCAL_DATE)
                    ReminderEntity(
                        id = reminderId,
                        doseScheduleId = targetInfo.schedule.id,
                        scheduledAt = "${actionDatePrefix}T${targetInfo.schedule.time}:00",
                        patientId = targetInfo.patientId
                    )
                } else {
                    null
                }
                val take = prescriptionRepository.takeDose(reminderId, nowIso, newReminder)

                var stockOut = false
                var insufficientStockMedicineName: String? = null
                if (take.newlyTaken) {
                    val stockResult = take.stock
                    if (stockResult != null && stockResult.crossedLowStockThreshold) {
                        reminderScheduler?.notifyLowStockForPatient(
                            medicineId = stockResult.medicine.id,
                            medicineName = stockResult.medicine.name,
                            patientId = existing?.patientId ?: targetInfo?.patientId,
                            daysRemaining = stockResult.daysRemaining
                        )
                    }
                    stockOut = stockResult?.isOutOfStock == true
                    if (stockResult?.wasInsufficientStock == true) {
                        insufficientStockMedicineName = stockResult.medicine.name
                    }
                    val knownMedicine = targetInfo?.medicine ?: stockResult?.medicine
                    if (knownMedicine == null || (!knownMedicine.isAsNeeded && knownMedicine.durationDays == null)) {
                        val affectedMedicineId = knownMedicine?.id
                            ?: existing?.doseScheduleId?.let { scheduleId ->
                                prescriptionRepository.getDoseScheduleById(scheduleId)?.medicineId
                            }
                        if (affectedMedicineId != null) {
                            OngoingReminderRecalculator.recalculateOngoingRemindersForMedicine(
                                medicineId = affectedMedicineId,
                                prescriptionRepository = prescriptionRepository,
                                reminderRepository = reminderRepository,
                                reminderScheduler = reminderScheduler
                            )
                        }
                    }
                }

                // Cancel exact alarm when marked as taken
                reminderScheduler?.cancelReminder(reminderId)

                val msgRes = when {
                    stockOut -> R.string.msg_stock_finished_refill
                    isSlotNowComplete -> getSlotCompletedMessageResId(slot!!)
                    wasMissed -> R.string.msg_home_missed_taken
                    else -> R.string.msg_home_dose_taken
                }
                _toastMessage.value = HomeToastMessage(
                    messageResId = msgRes,
                    undoReminderId = reminderId.takeIf { take.newlyTaken },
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
            } finally {
                inFlightReminderIds.remove(reminderId)
            }
        }
    }

    /** Reverses a dose just taken from Home: stock is restored and a still-future alarm is set again. */
    fun undoTaken(reminderId: String) {
        if (!inFlightReminderIds.add(reminderId)) return

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val reminder = reminderRepository.getReminderById(reminderId) ?: return@launch
                if (reminder.status != ReminderStatus.TAKEN) return@launch
                val schedule = prescriptionRepository.getDoseScheduleById(reminder.doseScheduleId)
                val medicine = uiState.value.todayScheduleInfoList
                    .find { it.schedule.id == reminder.doseScheduleId }?.medicine

                if (!prescriptionRepository.undoTakenDose(reminderId)) return@launch

                val scheduledAt = try {
                    LocalDateTime.parse(reminder.scheduledAt.trim().replace(" ", "T"))
                } catch (_: Exception) {
                    null
                }
                if (medicine != null && scheduledAt?.isAfter(LocalDateTime.now()) == true) {
                    reminderScheduler?.scheduleReminder(
                        reminder.copy(status = ReminderStatus.PENDING, takenAt = null),
                        medicine.name
                    )
                }
                if (schedule != null && medicine != null &&
                    !medicine.isAsNeeded && medicine.durationDays == null
                ) {
                    OngoingReminderRecalculator.recalculateOngoingRemindersForMedicine(
                        medicineId = medicine.id,
                        prescriptionRepository = prescriptionRepository,
                        reminderRepository = reminderRepository,
                        reminderScheduler = reminderScheduler
                    )
                }
                _toastMessage.value = HomeToastMessage(messageResId = R.string.msg_track_undo_done)
            } finally {
                inFlightReminderIds.remove(reminderId)
            }
        }
    }

    private fun getSlotCompletedMessageResId(slot: DoseSlot): Int {
        return when (slot) {
            DoseSlot.MORNING -> R.string.msg_slot_completed_morning
            DoseSlot.NOON -> R.string.msg_slot_completed_noon
            DoseSlot.NIGHT -> R.string.msg_slot_completed_night
            DoseSlot.CUSTOM -> R.string.msg_slot_completed_custom
        }
    }

    fun markAsMissed(reminderId: String, reason: MissReason? = null) {
        if (!inFlightReminderIds.add(reminderId)) return

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val existing = reminderRepository.getReminderById(reminderId)
                val targetInfo = uiState.value.todayScheduleInfoList.find { it.reminder?.id == reminderId }
                if (existing?.status == ReminderStatus.TAKEN ||
                    targetInfo?.reminder?.status == ReminderStatus.TAKEN
                ) {
                    return@launch
                }
                if (existing != null) {
                    if (reason != null) {
                        reminderRepository.markAsMissed(reminderId, reason)
                    } else {
                        reminderRepository.markAsMissed(reminderId)
                    }
                } else if (targetInfo != null) {
                    val actionDatePrefix = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
                    val scheduledAt = "${actionDatePrefix}T${targetInfo.schedule.time}:00"
                    reminderRepository.insertReminder(
                        ReminderEntity(
                            id = reminderId,
                            doseScheduleId = targetInfo.schedule.id,
                            scheduledAt = scheduledAt,
                            status = ReminderStatus.MISSED,
                            takenAt = null,
                            patientId = targetInfo.patientId,
                            missReason = reason
                        )
                    )
                }
                reminderScheduler?.cancelReminder(reminderId)
            } finally {
                inFlightReminderIds.remove(reminderId)
            }
        }
    }

    fun deleteMedicine(medicine: MedicineEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            prescriptionRepository.deleteMedicine(medicine)
            _toastMessage.value = HomeToastMessage(messageResId = R.string.msg_medicine_deleted)
        }
    }

    fun markMedicineAsTaken(medicineId: String) {
        val pending = uiState.value.todayScheduleInfoList.find {
            it.medicine.id == medicineId && it.reminder?.status != ReminderStatus.TAKEN
        } ?: uiState.value.todayScheduleInfoList.find { it.medicine.id == medicineId }

        pending?.reminder?.id?.let { reminderId ->
            markAsTaken(reminderId)
        }
    }

    companion object {
        const val AS_NEEDED_HOME_WINDOW_DAYS = 90L
    }
}

class HomeViewModelFactory(
    private val prescriptionRepository: PrescriptionRepository,
    private val reminderRepository: ReminderRepository,
    private val themePreferences: ThemePreferences,
    private val reminderScheduler: ReminderScheduler? = null,
    private val activePatientRepository: ActivePatientRepository? = null
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return HomeViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            themePreferences = themePreferences,
            reminderScheduler = reminderScheduler,
            activePatientRepository = activePatientRepository
        ) as T
    }
}
